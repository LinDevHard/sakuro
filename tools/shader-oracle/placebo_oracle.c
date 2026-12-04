// placebo_oracle — runs an mpv user shader through libplacebo's own renderer
// (pl_mpv_user_shader_parse + pl_render_image), the code mpv's vo=gpu-next uses,
// and writes the result. The output is the reference the Media3 runtime in
// lib/media3-usershader is held to (UserShaderOracleTest).
//
//   placebo_oracle <in.ppm> <shader.glsl|-> <out.ppm> <width> <height> [yuv]
//
// <in.ppm> is a binary RGB PPM (P6, maxval 255). "-" as the shader runs no hook
// (plain bilinear scaling, a sanity baseline). With [yuv] the picture is handed
// over as full-range BT.709 YCbCr planes (as a decoded video frame is), so LUMA
// and CHROMA hooks fire; without it, as one sRGB RGB plane.
//
// Everything that would make libplacebo deviate from "hooks, then a bilinear
// resize" is switched off: no dithering, no linear-light or sigmoid scaling,
// no anti-aliasing, no colour mapping (source and target share one colour space);
// sub-pixel //!OFFSET shifts are always corrected (see correct_subpixel_offsets).

#include <libplacebo/log.h>
#include <libplacebo/renderer.h>
#include <libplacebo/shaders/custom.h>
#include <libplacebo/vulkan.h>
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static void fail(const char *message) {
    fprintf(stderr, "placebo_oracle: %s\n", message);
    exit(1);
}

typedef struct {
    int width, height;
    uint8_t *rgb;
} Picture;

static Picture read_ppm(const char *path) {
    FILE *f = fopen(path, "rb");
    if (!f) fail("cannot open the input picture");
    Picture p = {0};
    int maxval = 0;
    if (fscanf(f, "P6 %d %d %d", &p.width, &p.height, &maxval) != 3 || maxval != 255) {
        fail("the input is not a binary 8-bit PPM (P6)");
    }
    fgetc(f);
    size_t size = (size_t) p.width * p.height * 3;
    p.rgb = malloc(size);
    if (fread(p.rgb, 1, size, f) != size) fail("the input PPM is truncated");
    fclose(f);
    return p;
}

static char *read_file(const char *path, size_t *length) {
    FILE *f = fopen(path, "rb");
    if (!f) fail("cannot open the shader");
    fseek(f, 0, SEEK_END);
    *length = (size_t) ftell(f);
    fseek(f, 0, SEEK_SET);
    char *data = malloc(*length + 1);
    if (fread(data, 1, *length, f) != *length) fail("cannot read the shader");
    data[*length] = 0;
    fclose(f);
    return data;
}

static pl_tex upload(pl_gpu gpu, const char *format, int width, int height, const void *data) {
    pl_fmt fmt = pl_find_named_fmt(gpu, format);
    if (!fmt) fail("the GPU lacks a needed texture format");
    pl_tex tex = pl_tex_create(gpu, pl_tex_params(
        .w = width, .h = height, .format = fmt,
        .sampleable = true, .initial_data = data,
    ));
    if (!tex) fail("cannot create an input texture");
    return tex;
}

int main(int argc, char **argv) {
    if (argc < 6) {
        fail("usage: placebo_oracle <in.ppm> <shader.glsl|-> <out.ppm> <width> <height> [yuv]");
    }
    const int yuv = argc > 6 && strcmp(argv[6], "yuv") == 0;
    const int width = atoi(argv[4]);
    const int height = atoi(argv[5]);
    Picture in = read_ppm(argv[1]);

    pl_log log = pl_log_create(PL_API_VER, pl_log_params(
        .log_cb = pl_log_color, .log_level = PL_LOG_WARN,
    ));
    pl_vulkan vk = pl_vulkan_create(log, pl_vulkan_params(.allow_software = true));
    if (!vk) fail("no Vulkan device (on macOS: brew install molten-vk vulkan-loader)");
    pl_gpu gpu = vk->gpu;

    const struct pl_hook *hook = NULL;
    if (strcmp(argv[2], "-") != 0) {
        size_t length = 0;
        char *shader = read_file(argv[2], &length);
        hook = pl_mpv_user_shader_parse(gpu, shader, length);
        if (!hook) fail("libplacebo cannot parse the shader");
        free(shader);
    }

    const size_t pixels = (size_t) in.width * in.height;
    struct pl_frame image = {
        .color = pl_color_space_srgb,
        .crop = {0, 0, (float) in.width, (float) in.height},
    };
    pl_tex textures[3] = {0};
    uint8_t *rgba = NULL;
    uint8_t *planes[3] = {0};
    if (yuv) {
        for (int c = 0; c < 3; c++) planes[c] = malloc(pixels);
        for (size_t i = 0; i < pixels; i++) {
            const double r = in.rgb[i * 3], g = in.rgb[i * 3 + 1], b = in.rgb[i * 3 + 2];
            const double y = 0.2126 * r + 0.7152 * g + 0.0722 * b;
            const double values[3] = {y, (b - y) / 1.8556 + 128.0, (r - y) / 1.5748 + 128.0};
            for (int c = 0; c < 3; c++) {
                planes[c][i] = (uint8_t) lround(fmin(255.0, fmax(0.0, values[c])));
            }
        }
        image.num_planes = 3;
        for (int c = 0; c < 3; c++) {
            textures[c] = upload(gpu, "r8", in.width, in.height, planes[c]);
            image.planes[c] = (struct pl_plane) {
                .texture = textures[c], .components = 1, .component_mapping = {c},
            };
        }
        image.repr = (struct pl_color_repr) {
            .sys = PL_COLOR_SYSTEM_BT_709, .levels = PL_COLOR_LEVELS_FULL,
            .bits = {.sample_depth = 8, .color_depth = 8},
        };
    } else {
        rgba = malloc(pixels * 4);
        for (size_t i = 0; i < pixels; i++) {
            memcpy(rgba + i * 4, in.rgb + i * 3, 3);
            rgba[i * 4 + 3] = 255;
        }
        textures[0] = upload(gpu, "rgba8", in.width, in.height, rgba);
        image.num_planes = 1;
        image.planes[0] = (struct pl_plane) {
            .texture = textures[0], .components = 4, .component_mapping = {0, 1, 2, 3},
        };
        image.repr = pl_color_repr_rgb;
    }

    pl_fmt out_fmt = pl_find_named_fmt(gpu, "rgba8");
    pl_tex out = pl_tex_create(gpu, pl_tex_params(
        .w = width, .h = height, .format = out_fmt,
        .renderable = true, .host_readable = true,
    ));
    if (!out) fail("cannot create the output texture");
    struct pl_frame target = {
        .num_planes = 1,
        .planes = {{.texture = out, .components = 4, .component_mapping = {0, 1, 2, 3}}},
        .repr = pl_color_repr_rgb,
        .color = pl_color_space_srgb,
        .crop = {0, 0, (float) width, (float) height},
    };

    const struct pl_hook *hooks[1] = {hook};
    struct pl_render_params params = {
        .upscaler = &pl_filter_bilinear,
        .downscaler = &pl_filter_bilinear,
        .plane_upscaler = &pl_filter_bilinear,
        .plane_downscaler = &pl_filter_bilinear,
        .hooks = hook ? hooks : NULL,
        .num_hooks = hook ? 1 : 0,
        .disable_linear_scaling = true,
        .skip_anti_aliasing = true,
        // Undo sub-pixel offsets even at an exact 1:1 final scale, as the
        // Media3 runtime always undoes //!OFFSET (mpv's default
        // --scaler-resizes-only leaves this off, skipping the scaler at 1:1).
        .correct_subpixel_offsets = true,
    };
    pl_renderer renderer = pl_renderer_create(log, gpu);
    if (!pl_render_image(renderer, &image, &target, &params)) fail("libplacebo failed to render");

    uint8_t *result = malloc((size_t) width * height * 4);
    if (!pl_tex_download(gpu, pl_tex_transfer_params(.tex = out, .ptr = result))) {
        fail("cannot read the result back");
    }
    FILE *f = fopen(argv[3], "wb");
    if (!f) fail("cannot write the output");
    fprintf(f, "P6\n%d %d\n255\n", width, height);
    for (size_t i = 0; i < (size_t) width * height; i++) fwrite(result + i * 4, 1, 3, f);
    fclose(f);

    pl_renderer_destroy(&renderer);
    pl_tex_destroy(gpu, &out);
    for (int c = 0; c < 3; c++) pl_tex_destroy(gpu, &textures[c]);
    pl_mpv_user_shader_destroy(&hook);
    pl_vulkan_destroy(&vk);
    pl_log_destroy(&log);
    free(result);
    free(rgba);
    for (int c = 0; c < 3; c++) free(planes[c]);
    free(in.rgb);
    return 0;
}
