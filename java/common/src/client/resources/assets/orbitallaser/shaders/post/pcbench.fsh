#version 330
#extension GL_ARB_separate_shader_objects : require
// The PC test's pass (client/PcCheck), written by hand, not generated: a smoke march like the strike passes' half-size stages
// (value noise in three dimensions, four octaves, at a fixed 48 steps a pixel, no early way out, so every pixel costs the same
// on every card). Drawn offscreen into a target of the mod's own, never shown; what is timed is the card's time over it, per
// pixel. Change it and the reference's time a pixel (PcCheck.REF_NS_PER_PIXEL) must be measured again.
struct PcBench {
    vec4 seed;   // the draw's count, unused, unused, unused (so no two draws are the same work to the driver)
};
layout(std140) uniform PcBench_block { PcBench b; };
layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 o;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.11, 0.17, 0.13));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(hash(i), hash(i + vec3(1.0, 0.0, 0.0)), f.x);
    float c = mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x);
    float d = mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x);
    float e = mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x);
    return mix(mix(a, c, f.y), mix(d, e, f.y), f.z);
}

float fbm(vec3 p) {
    float v = 0.0, a = 0.5;
    for (int k = 0; k < 4; k++) {
        v += a * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec2 uv = gl_FragCoord.xy / 256.0;
    vec3 ro = vec3(uv * 3.0, b.seed.x * 0.013);
    vec3 rd = normalize(vec3(fract(uv) - 0.5, 1.0));
    vec3 col = vec3(0.0);
    float t = 1.0;
    for (int i = 0; i < 48; i++) {
        vec3 p = ro + rd * (float(i) * 0.37);
        float d = fbm(p) - 0.42;
        if (d > 0.0) {
            float a = clamp(d * 0.6, 0.0, 1.0);
            col += t * a * vec3(0.82, 0.74, 0.66);
            t *= 1.0 - a;
        }
    }
    o = vec4(col, t);
}
