#version 330
#extension GL_ARB_separate_shader_objects : require

// The instanced debris (dev.orbital.client.debris.DebrisRender): one instance a thrown block, one quad of its model a group of four
// vertices. Nothing comes from a vertex buffer: the model's quads and the instance's place, tint and light are read from two texel
// buffers (DebrisModels: a header texel with the quad count, then six texels a quad; DebrisInstances: three texels an instance).
// Lit and fogged as the game's block shader (core/block.vsh) lights a moving block.

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

uniform sampler2D Sampler2;
uniform usamplerBuffer DebrisModels;
uniform usamplerBuffer DebrisInstances;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;
layout(location = 4) flat out int cutout;

const int MAX_QUADS = 32;
const int MODEL_TEXELS = 1 + MAX_QUADS * 6;

void main() {
    int inst = gl_InstanceIndex;
    uvec4 i0 = texelFetch(DebrisInstances, inst * 3);
    uvec4 i1 = texelFetch(DebrisInstances, inst * 3 + 1);
    uvec4 i2 = texelFetch(DebrisInstances, inst * 3 + 2);
    int base = int(i0.w) * MODEL_TEXELS;
    int quad = gl_VertexIndex / 4;
    int corner = gl_VertexIndex - quad * 4;
    sphericalVertexDistance = 0.0;
    cylindricalVertexDistance = 0.0;
    vertexColor = vec4(0.0);
    texCoord0 = vec2(0.0);
    cutout = 0;
    if (quad >= int(texelFetch(DebrisModels, base).x)) {
        // (past the model's quads: all four corners at one point, nothing drawn)
        gl_Position = vec4(0.0, 0.0, -2.0, 1.0);
        return;
    }
    int q = base + 1 + quad * 6;
    uvec4 v = texelFetch(DebrisModels, q + corner);
    uvec4 vs = texelFetch(DebrisModels, q + 4);
    uvec4 flags = texelFetch(DebrisModels, q + 5);
    // (between last tick's place and this tick's, by the frame's partial tick, which rides in TextureMat[0][0])
    vec3 at = mix(uintBitsToFloat(i0.xyz), uintBitsToFloat(i1.xyz), TextureMat[0][0]);
    vec3 pos = at + uintBitsToFloat(v.xyz) + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);

    uint f = flags.x;
    int slot = int((f >> 4u) & 7u);
    uint lights = slot < 4 ? i2.x : i2.y;
    uint l = (lights >> uint((slot & 3) * 8)) & 255u;
    ivec2 uv2 = ivec2(int(l & 15u) * 16, int(l >> 4u) * 16);
    vec3 tint = (f & 1u) != 0u ? vec3(float((i1.w >> 16u) & 255u), float((i1.w >> 8u) & 255u), float(i1.w & 255u)) / 255.0 : vec3(1.0);
    vertexColor = vec4(tint * uintBitsToFloat(flags.y), 1.0) * sample_lightmap(Sampler2, uv2);
    texCoord0 = vec2(uintBitsToFloat(v.w), uintBitsToFloat(vs[corner]));
    cutout = int((f >> 1u) & 1u);
}
