#version 330
#extension GL_ARB_separate_shader_objects : require

// The Orrery's boxes (ORBOX) and rubble (ORPIECE), the fragments (the fork's gfx/mod_blocks.wgsl, fs_box and fs_debris): the block's
// own texture from the game's block atlas, tiled once a block across a side, lit as the world's blocks under the open sky (the
// lightmap's top row: night darkens them), shaded by the way the side faces, darkened by what stands before it in its group (a box's
// smooth ambient occlusion), lit by what gives light in its group, and fogged as the terrain is.

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler2;
uniform usamplerBuffer OrFaces;
#ifdef ORBOX
uniform usamplerBuffer OrShading;
#endif

layout(location = 0) in vec2 at;
layout(location = 1) flat in vec2 extent;
layout(location = 2) flat in int face;
layout(location = 3) flat in vec3 light;
layout(location = 4) flat in float glow;
layout(location = 5) in float sphericalVertexDistance;
layout(location = 6) in float cylindricalVertexDistance;
layout(location = 7) flat in float shade;
layout(location = 8) flat in uint word;

layout(location = 0) out vec4 fragColor;

const uint FACE_TRANSLUCENT = 1u;
const uint FACE_NONE = 2u;

// The lightmap at full sky light and this much block light (0 to 15): the time of day's, as the terrain's.
vec3 open_sky(float block) {
    return texture(Sampler2, vec2((clamp(block, 0.0, 15.0) + 0.5) / 16.0, 15.5 / 16.0)).rgb;
}

// One face's texel, tinted: its texture across the side (origin + a * map.xy + b * map.zw, of the sprite's own 0 to 1), at the
// sprite's rectangle in the atlas, sampled at the gradient of that so the texture's mip level is the pixel's (the tiling breaks the
// coordinate's derivatives at each block's edge, so they are given, not found).
vec4 face_texel(int f, vec2 a, vec2 dx, vec2 dy) {
    vec4 map = uintBitsToFloat(texelFetch(OrFaces, f * 3));
    uvec4 w1 = texelFetch(OrFaces, f * 3 + 1);
    vec4 rect = uintBitsToFloat(texelFetch(OrFaces, f * 3 + 2));
    vec2 uv = uintBitsToFloat(w1.xy) + a.x * map.xy + a.y * map.zw;
    vec2 ux = dx.x * map.xy + dx.y * map.zw;
    vec2 uy = dy.x * map.xy + dy.y * map.zw;
    vec4 color = textureGrad(Sampler0, rect.xy + uv * rect.zw, ux * rect.zw, uy * rect.zw);
    uint tint = w1.z;
    vec3 t = vec3(float((tint >> 16u) & 255u), float((tint >> 8u) & 255u), float(tint & 255u)) / 255.0;
    return vec4(color.rgb * t, color.a);
}

// The palette's face at `f` (with the one laid over it) at a on a side, cut out as the terrain is (leaves); a translucent block
// (water, stained glass) is drawn solid.
vec3 block_color(int f, vec2 a, vec2 dx, vec2 dy) {
    vec4 color = face_texel(f, a, dx, dy);
    uint flags = texelFetch(OrFaces, f * 3 + 1).w;
    if ((texelFetch(OrFaces, (f + 1) * 3 + 1).w & FACE_NONE) == 0u) {
        vec4 top = face_texel(f + 1, a, dx, dy);
        if (top.a >= 0.5) {
            color = top;
        }
    }
    float cut = (flags & FACE_TRANSLUCENT) != 0u ? 0.01 : 0.5;
    if (color.a < cut) {
        discard;
    }
    return color.rgb;
}

#ifdef ORBOX

vec4 shading_at(int i) {
    return uintBitsToFloat(texelFetch(OrShading, i));
}

// A side's word: where its entries start (bits 0 to 20), how many rectangles (21 to 25) and lights (26 to 29).
int side_first(uint w) { return int(w & 0x1fffffu); }
int side_rectangles(uint w) { return int((w >> 21u) & 31u); }
int side_lights(uint w) { return int((w >> 26u) & 15u); }

// The world's smooth ambient occlusion at a on a side: from how much of the two blocks by two about it, before the side, is filled.
// 1 with nothing there, 0.4 at the darkest.
float side_occlusion(uint w, vec2 a) {
    float filled = 0.0;
    int first = side_first(w);
    int n = side_rectangles(w);
    for (int i = 0; i < n; i++) {
        vec4 rect = shading_at(first + 2 * i);
        vec2 over = max(min(rect.zw, a + 1.0) - max(rect.xy, a - 1.0), vec2(0.0));
        filled += over.x * over.y * shading_at(first + 2 * i + 1).x;
    }
    return 1.0 - 0.8 * min(0.25 * filled, 0.75);
}

// The block light at a on a side from the boxes that give it: a level less each block, along the side's axes, to the block before the side.
float side_light(uint w, vec2 a) {
    float level = 0.0;
    int first = side_first(w) + 2 * side_rectangles(w);
    int n = side_lights(w);
    for (int i = 0; i < n; i++) {
        vec4 rect = shading_at(first + 2 * i);
        vec4 lt = shading_at(first + 2 * i + 1);
        vec2 gap = max(max(rect.xy - a, a - rect.zw), vec2(0.0));
        float out_from = max(max(lt.x - 0.5, 0.5 - lt.y), 0.0);
        level = max(level, lt.z - gap.x - gap.y - out_from);
    }
    return level;
}

void main() {
    vec2 dx = dFdx(at);
    vec2 dy = dFdy(at);
    // the texture once a block from the box's corner (kept just inside the side, so its far edge does not wrap round)
    vec2 a = fract(max(min(at, extent - 1.0 / 1024.0), vec2(0.0)));
    vec3 color = block_color(face, a, dx, dy);
    float open = side_occlusion(word, at);
    vec3 lit = light;
    float block_light = side_light(word, at);
    if (block_light > 0.0) {
        lit = open_sky(block_light) * shade;
    }
    // a glowing side adds its own colour, and shows through the fog the better (by up to half)
    vec3 c = color * (lit * open + glow);
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd,
            FogRenderDistanceStart, FogRenderDistanceEnd) * FogColor.a * (1.0 - 0.5 * min(glow, 1.0));
    fragColor = vec4(mix(c, FogColor.rgb, fog), 1.0);
}

#else

void main() {
    vec2 dx = dFdx(at);
    vec2 dy = dFdy(at);
    // (a piece's window of the texture is within a block; one bigger than a block repeats it)
    vec2 a = min(at - max(ceil(at) - 1.0, 0.0), vec2(1.0 - 1.0 / 1024.0));
    vec3 color = block_color(face, a, dx, dy);
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd,
            FogRenderDistanceStart, FogRenderDistanceEnd) * FogColor.a;
    fragColor = vec4(mix(color * light, FogColor.rgb, fog), 1.0);
}

#endif
