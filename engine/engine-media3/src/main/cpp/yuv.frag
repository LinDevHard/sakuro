#version 450
layout(binding = 0, std430) readonly buffer Frame { uint words[]; };
layout(push_constant) uniform Layout {
    ivec4 offsets; // Y, U, V byte offsets and bytes per sample
    ivec4 strides;
    ivec4 geometry; // chroma dimensions and subsampling factors
    vec4 range; // luma black, luma gain, chroma midpoint, chroma gain
    vec2 krkb;
} frame;
layout(location = 0) out vec4 color;

float readSample(int plane, ivec2 p) {
    int addr = frame.offsets[plane] + p.y * frame.strides[plane] + p.x * frame.offsets.w;
    uint value = words[addr >> 2] >> ((addr & 3) * 8);
    return float(value & (frame.offsets.w == 1 ? 255u : 65535u));
}

float chroma(int plane) {
    vec2 pos = gl_FragCoord.xy / vec2(frame.geometry.zw) - 0.5;
    ivec2 lo = ivec2(floor(pos));
    ivec2 hi = min(lo + 1, frame.geometry.xy - 1);
    lo = max(lo, ivec2(0));
    vec2 a = fract(pos);
    float top = mix(readSample(plane, lo), readSample(plane, ivec2(hi.x, lo.y)), a.x);
    float bottom = mix(readSample(plane, ivec2(lo.x, hi.y)), readSample(plane, hi), a.x);
    return (mix(top, bottom, a.y) - frame.range.z) * frame.range.w;
}

void main() {
    float y = (readSample(0, ivec2(gl_FragCoord.xy)) - frame.range.x) * frame.range.y;
    float r = y + 2.0 * (1.0 - frame.krkb.x) * chroma(2);
    float b = y + 2.0 * (1.0 - frame.krkb.y) * chroma(1);
    float g = (y - frame.krkb.x * r - frame.krkb.y * b) / (1.0 - frame.krkb.x - frame.krkb.y);
    color = vec4(r, g, b, 1.0);
}
