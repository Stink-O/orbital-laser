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
uniform sampler2D FarDepth;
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
#ifdef ORBOX
layout(location = 9) in vec3 place;
layout(location = 10) flat in vec3 facing;
#endif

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

// Whether Distant Horizons' land, which the game's depth knows nothing of, lies before this (dev.orbital.client.FarCover): past the render
// distance, where that land is what is seen (`level`: how far off this is, along the ground). ColorModulator.yz: a view distance is b / (its depth + a);
// .w: from how far off, less than 0 where its depth is a -1..1 one, 0 for none. A little of what stands in it shows, as its land is coarser far off.
bool behind_far_land(float level) {
    if (ColorModulator.w == 0.0 || level < abs(ColorModulator.w)) {
        return false;
    }
    ivec2 size = textureSize(FarDepth, 0);
    float d = texelFetch(FarDepth, clamp(ivec2(gl_FragCoord.xy), ivec2(0), size - 1), 0).r;
    float land = ColorModulator.z / ((ColorModulator.w < 0.0 ? d * 2.0 - 1.0 : d) + ColorModulator.y);
    return land > 0.0 && 1.0 / gl_FragCoord.w > land + 1.5;
}

// Fogged as the terrain is. Under a shader pack (ColorModulator.x less than 0) the land goes into the pack's own fog, whose colour is not the
// game's: there it goes grain by grain into the pack's picture instead, or it would stand on it as a flat shape in the game's sky colour.
vec4 fogged(vec3 c, float fog) {
    if (ColorModulator.x < 0.0) {
        if (fog > fract(52.9829189 * fract(dot(floor(gl_FragCoord.xy), vec2(0.06711056, 0.00583715)))) * 0.996 + 0.002) {
            discard;
        }
        return vec4(c, 1.0);
    }
    return vec4(mix(c, FogColor.rgb, fog), 1.0);
}

#ifdef ORBOX

// Lights of its own on something in the sky (OrGpuRender.Lights; TextureMat[0].w how much of them, 0: none, lit as the world's blocks are).
// The world's shades go by which way a side faces alone: turned about in the air, at night, that lit all of it much the same. Here the moon
// (or the sun) has a place, the sky's light comes from above and the land's from under, a soft light from the side of whoever looks keeps its dark side
// read, a fire on it (TextureMat[3]: where from the camera, how strong) lights what is near and turned to it, and a burst on the ground
// (12 over the anchor, ColorModulator.x) lights it from there.
vec3 own_lights(float open) {
    vec3 n = facing;
    float day = TextureMat[0].z;
    vec3 L = TextureMat[2].xyz;
    vec3 back = normalize(0.85 * normalize(vec3(L.z, 0.45, -L.x)) - normalize(place));
    vec3 sky = mix(vec3(0.36, 0.40, 0.48), vec3(0.62, 0.65, 0.70), day);
    vec3 land = mix(vec3(0.25, 0.26, 0.31), vec3(0.42, 0.40, 0.37), day);
    vec3 key = mix(vec3(0.84, 0.79, 0.69), vec3(0.54, 0.50, 0.43), day);
    vec3 fill = mix(vec3(0.42, 0.43, 0.47), vec3(0.16, 0.16, 0.17), day);
    vec3 lit = mix(land, sky, 0.5 + 0.5 * n.y) * open;
    lit += key * max(dot(n, L), 0.0) * (0.35 + 0.65 * open);
    lit += fill * max(dot(n, back), 0.0) * open;
    vec3 to = TextureMat[3].xyz - place;
    float d = max(length(to) / max(TextureMat[2].w, 1.0e-3), 0.5);
    lit += vec3(1.0, 0.47, 0.15) * (TextureMat[3].w * max(0.8 * dot(n, normalize(to)) + 0.2, 0.0) / (1.0 + d * d / 220.0) * (0.35 + 0.65 * open));
    lit += vec3(1.0, 0.82, 0.60) * ((ColorModulator.x < 0.0 ? -1.0 - ColorModulator.x : ColorModulator.x) * max(dot(n, normalize(ModelOffset + vec3(0.0, 12.0, 0.0) - place)), 0.0));
    return lit;
}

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
    if (behind_far_land(length(place.xz))) {
        discard;
    }
    // the texture once a block from the box's corner (kept just inside the side, so its far edge does not wrap round)
    vec2 a = fract(max(min(at, extent - 1.0 / 1024.0), vec2(0.0)));
    vec3 color = block_color(face, a, dx, dy);
    float open = side_occlusion(word, at);
    vec3 lit = light;
    float block_light = side_light(word, at);
    if (block_light > 0.0) {
        lit = open_sky(block_light) * shade;
    }
    float ours = TextureMat[0].w;
    if (ours > 0.0) {
        lit = mix(lit * open, own_lights(open) + max(open_sky(block_light) - open_sky(0.0), vec3(0.0)) * vec3(1.0, 0.85, 0.6), ours);
        open = 1.0;
    }
    // a glowing side adds its own colour, and shows through the fog the better (by up to half)
    float shines = glow;
    float hazed = 0.0;
    if (TextureMat[0].x > 0.0) {
        // (FarCover.pack: the far land's haze over it, in 255ths, four times over, and the glow under that)
        hazed = floor(glow * 0.25);
        shines = glow - 4.0 * hazed;
        hazed /= 255.0;
    }
    vec3 c = color * (lit * open + shines);
    if (hazed > 0.0) {
        uint rgb = uint(TextureMat[0].x) - 1u;
        c = mix(c, vec3(float((rgb >> 16u) & 255u), float((rgb >> 8u) & 255u), float(rgb & 255u)) / 255.0, hazed);
    }
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd,
            FogRenderDistanceStart, FogRenderDistanceEnd) * FogColor.a * (1.0 - 0.5 * min(shines, 1.0));
    fragColor = fogged(c, fog);
}

#else

void main() {
    vec2 dx = dFdx(at);
    vec2 dy = dFdy(at);
    if (behind_far_land(cylindricalVertexDistance)) {
        discard;
    }
    // (a piece's window of the texture is within a block; one bigger than a block repeats it)
    vec2 a = min(at - max(ceil(at) - 1.0, 0.0), vec2(1.0 - 1.0 / 1024.0));
    vec3 color = block_color(face, a, dx, dy);
    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd,
            FogRenderDistanceStart, FogRenderDistanceEnd) * FogColor.a;
    fragColor = fogged(color * (light + glow), fog);
}

#endif
