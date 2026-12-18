// The playback thread owns this EGL producer. Media3 consumes its Surface on a
// different GL thread and continues with the application's existing effects.
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <stdio.h>
#include <libavutil/pixdesc.h>

typedef struct {
    EGLDisplay display;
    EGLContext context;
    EGLSurface surface;
    ANativeWindow *window;
    PFNEGLPRESENTATIONTIMEANDROIDPROC timestamp;
    GLuint program, planes[3];
    GLint krkb, weights, range_y, range_c;
    int width, height, format;
} YuvGpu;

static void release_gpu(YuvGpu *g) {
    if (g->surface) eglDestroySurface(g->display, g->surface);
    // No shared contexts. Destroying this context also frees all GL objects.
    if (g->context) eglDestroyContext(g->display, g->context);
    if (g->window) ANativeWindow_release(g->window);
    if (g->display) eglTerminate(g->display);
    *g = (YuvGpu){0};
}

static const char vertex[] =
    "#version 300 es\n"
    "out highp vec2 uv;\n"
    "void main() {\n"
    "  vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);\n"
    "  gl_Position = vec4(2.0*p - 1.0, 0.0, 1.0);\n"
    "  uv = vec2(p.x, 1.0-p.y);\n"
    "}";

// R8 for 8 bit, RG8 for little-endian 16-bit storage. Reconstructing the
// sample is linear, so hardware bilinear filtering works across byte carries.
static const char fragment[] =
    "#version 300 es\n"
    "precision highp float;\n"
    "uniform highp sampler2D texY, texU, texV;\n"
    "uniform vec2 weights, rangeY, rangeC, krkb;\n"
    "in vec2 uv; out vec4 color;\n"
    "void main() {\n"
    "  float y = (dot(texture(texY,uv).rg,weights)-rangeY.x)*rangeY.y;\n"
    "  float u = (dot(texture(texU,uv).rg,weights)-rangeC.x)*rangeC.y;\n"
    "  float v = (dot(texture(texV,uv).rg,weights)-rangeC.x)*rangeC.y;\n"
    "  float r = y + 2.0*(1.0-krkb.x)*v;\n"
    "  float b = y + 2.0*(1.0-krkb.y)*u;\n"
    "  float g = (y-krkb.x*r-krkb.y*b)/(1.0-krkb.x-krkb.y);\n"
    "  color = vec4(r,g,b,1.0);\n"
    "}";

static int init_program(YuvGpu *g) {
    GLuint program = glCreateProgram();
    const char *sources[] = {vertex, fragment};
    GLint ok = 0;
    for (int i = 0; i < 2; ++i) {
        GLuint shader = glCreateShader(i ? GL_FRAGMENT_SHADER : GL_VERTEX_SHADER);
        glShaderSource(shader, 1, &sources[i], NULL);
        glCompileShader(shader);
        glGetShaderiv(shader, GL_COMPILE_STATUS, &ok);
        if (!ok) {
            char log[512] = {0};
            glGetShaderInfoLog(shader, sizeof(log), NULL, log);
            fprintf(stderr, "SakuroYuv: %s\n", log);
            return 0;
        }
        glAttachShader(program, shader);
        glDeleteShader(shader);
    }
    glLinkProgram(program);
    glGetProgramiv(program, GL_LINK_STATUS, &ok);
    if (!ok) return 0;
    glUseProgram(program);
    g->krkb = glGetUniformLocation(program, "krkb");
    g->weights = glGetUniformLocation(program, "weights");
    g->range_y = glGetUniformLocation(program, "rangeY");
    g->range_c = glGetUniformLocation(program, "rangeC");
    glGenTextures(3, g->planes);
    const char *names[] = {"texY", "texU", "texV"};
    for (int i = 0; i < 3; ++i) {
        glUniform1i(glGetUniformLocation(program, names[i]), i);
        glActiveTexture(GL_TEXTURE0 + i);
        glBindTexture(GL_TEXTURE_2D, g->planes[i]);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
    glViewport(0, 0, g->width, g->height);
    g->program = program;
    return glGetError() == GL_NO_ERROR;
}

static int init_gpu(YuvGpu *g, ANativeWindow *window, const AVFrame *f) {
    g->window = window;
    g->width = f->width;
    g->height = f->height;
    g->format = AV_PIX_FMT_NONE;
    EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (!eglInitialize(display, NULL, NULL)) return 0;
    g->display = display;
    EGLint attrs[] = {
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR, EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8, EGL_NONE
    };
    EGLConfig config;
    EGLint count, visual;
    if (!eglChooseConfig(display, attrs, &config, 1, &count) || !count ||
        !eglGetConfigAttrib(display, config, EGL_NATIVE_VISUAL_ID, &visual) ||
        ANativeWindow_setBuffersGeometry(window, f->width, f->height, visual) != 0) return 0;
    EGLint version[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    g->context = eglCreateContext(display, config, EGL_NO_CONTEXT, version);
    if (!g->context) return 0;
    g->surface = eglCreateWindowSurface(display, config, window, NULL);
    g->timestamp = (PFNEGLPRESENTATIONTIMEANDROIDPROC)eglGetProcAddress("eglPresentationTimeANDROID");
    return g->surface != EGL_NO_SURFACE;
}

static int upload_yuv(YuvGpu *g, const AVFrame *f) {
    const AVPixFmtDescriptor *desc = av_pix_fmt_desc_get(f->format);
    if (!desc || desc->nb_components != 3 || !(desc->flags & AV_PIX_FMT_FLAG_PLANAR) ||
        (desc->flags & (AV_PIX_FMT_FLAG_RGB | AV_PIX_FMT_FLAG_BE | AV_PIX_FMT_FLAG_HWACCEL))) return 0;
    int depth = desc->comp[0].depth;
    if (depth < 8 || depth > 16) return 0;
    int bytes = depth > 8 ? 2 : 1;
    GLenum channels = bytes == 2 ? GL_RG : GL_RED;
    for (int i = 0; i < 3; ++i) {
        int w = i ? AV_CEIL_RSHIFT(f->width, desc->log2_chroma_w) : f->width;
        int h = i ? AV_CEIL_RSHIFT(f->height, desc->log2_chroma_h) : f->height;
        if (!f->data[i] || desc->comp[i].plane != i || desc->comp[i].step != bytes ||
            f->linesize[i] < w * bytes || f->linesize[i] % bytes) return 0;
        glActiveTexture(GL_TEXTURE0 + i);
        glPixelStorei(GL_UNPACK_ROW_LENGTH, f->linesize[i] / bytes);
        if (g->format != f->format)
            glTexImage2D(GL_TEXTURE_2D, 0, bytes == 2 ? GL_RG8 : GL_R8, w, h, 0,
                         channels, GL_UNSIGNED_BYTE, NULL);
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, channels, GL_UNSIGNED_BYTE, f->data[i]);
    }
    g->format = f->format;
    int full = f->color_range == AVCOL_RANGE_JPEG;
    float scale = 1 << (depth - 8);
    float max = (1 << depth) - 1;
    float kr = 0.299f, kb = 0.114f;
    if (f->colorspace == AVCOL_SPC_BT709 ||
        (f->colorspace == AVCOL_SPC_UNSPECIFIED && f->height >= 720)) {
        kr = 0.2126f;
        kb = 0.0722f;
    } else if (f->colorspace == AVCOL_SPC_BT2020_NCL) {
        kr = 0.2627f;
        kb = 0.0593f;
    }
    glUniform2f(g->krkb, kr, kb);
    glUniform2f(g->weights, 255, bytes == 2 ? 65280 : 0);
    glUniform2f(g->range_y, full ? 0 : 16 * scale,
                1.f / (full ? max : 219 * scale));
    glUniform2f(g->range_c, 128 * scale,
                1.f / (full ? max : 224 * scale));
    glDrawArrays(GL_TRIANGLES, 0, 3);
    return glGetError() == GL_NO_ERROR;
}
