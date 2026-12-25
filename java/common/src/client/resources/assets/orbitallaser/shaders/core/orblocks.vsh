#version 330
#extension GL_ARB_separate_shader_objects : require

// The Orrery's boxes (ORBOX) and rubble (ORPIECE): geometry made of the game's own block textures, drawn in the solid pass
// (dev.orbital.client.render.OrGpuRender; the fork's gfx/mod_blocks.wgsl, vs_box and vs_debris, are the reference). Nothing comes from
// a vertex buffer: each instance, its group's pose, the palette's faces and what the sides take from their neighbours are read from
// texel buffers, and a box's sides or a piece's three quads are put together from them.
//
// ORBOX: one instance a box, four texels (the middle in its group's space and the group; the half sizes and the palette index, bit 31
//   set for a block with holes; the six sides' words of the shading data), 24 vertices: a quad for each side (down, up, north, south,
//   west, east). Where the group is comes from OrPoses each frame (two texels a group: its position and glow; its turn, a unit
//   quaternion, all zeros for a group not drawn). A side that faces away is left out, unless the block has holes.
// ORPIECE: one instance a piece, five texels (OrFlight.pack), 12 vertices: a quad for each of its axes, the side the eye is in front of.
//   Its flight is worked out here from the clock (DynamicTransforms' TextureMat[0].x) alone.
//
// DynamicTransforms: ModelOffset is where the anchor is from the camera, TextureMat[0] the clock and the pieces' glow, TextureMat[1] the level's side
// shades (down, up, north and south, west and east: its CardinalLighting). Boxes may be lit by lights of their own too (OrGpuRender.Lights:
// the rest of TextureMat and ColorModulator, read by the fragment shader). The eye is at the origin: everything is from the camera.

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

uniform sampler2D Sampler2;
uniform usamplerBuffer OrInstances;
#ifdef ORBOX
uniform usamplerBuffer OrPoses;
#endif

layout(location = 0) out vec2 at;
layout(location = 1) flat out vec2 extent;
layout(location = 2) flat out int face;
layout(location = 3) flat out vec3 light;
layout(location = 4) flat out float glow;
layout(location = 5) out float sphericalVertexDistance;
layout(location = 6) out float cylindricalVertexDistance;
layout(location = 7) flat out float shade;
layout(location = 8) flat out uint word;
#ifdef ORBOX
layout(location = 9) out vec3 place;
layout(location = 10) flat out vec3 facing;
#endif

// The world's face shade by the way a face faces (n, a unit vector), between the sides for a turned one.
float face_shade(vec3 n) {
    float vertical = n.y > 0.0 ? TextureMat[1].y : TextureMat[1].x;
    vec3 n2 = n * n;
    return n2.x * TextureMat[1].w + n2.y * vertical + n2.z * TextureMat[1].z;
}

vec4 floats(int texel) {
    return uintBitsToFloat(texelFetch(OrInstances, texel));
}

void hide() {
    at = vec2(0.0);
    extent = vec2(0.0);
    face = 0;
    light = vec3(0.0);
    glow = 0.0;
    sphericalVertexDistance = 0.0;
    cylindricalVertexDistance = 0.0;
    shade = 0.0;
    word = 0u;
#ifdef ORBOX
    place = vec3(0.0);
    facing = vec3(0.0, 1.0, 0.0);
#endif
    // (every corner at one point, off the screen: nothing drawn)
    gl_Position = vec4(0.0, 0.0, -2.0, 1.0);
}

#ifdef ORBOX

// v turned by the unit quaternion q.
vec3 turned_by(vec4 q, vec3 v) {
    return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v);
}

void main() {
    int inst = gl_InstanceIndex;
    uvec4 i0 = texelFetch(OrInstances, inst * 4);
    uvec4 i1 = texelFetch(OrInstances, inst * 4 + 1);
    uvec4 i2 = texelFetch(OrInstances, inst * 4 + 2);
    uvec4 i3 = texelFetch(OrInstances, inst * 4 + 3);
    vec3 centre = uintBitsToFloat(i0.xyz);
    vec3 hs = uintBitsToFloat(i1.xyz);
    uint block = i1.w;
    int group = int(i0.w);
    vec4 pose = uintBitsToFloat(texelFetch(OrPoses, group * 2));
    vec4 q = uintBitsToFloat(texelFetch(OrPoses, group * 2 + 1));

    // (a turn 2 to 3 long, NlClient's: the group is up in the sky, clear of the fog at the render distance's end, and as big as what its
    // length has over 2)
    float len = length(q);
    bool aloft = len > 1.5;
    float size = 1.0;
    if (aloft) {
        size = len - 2.0;
        q /= len;
        centre *= size;
        hs *= size;
    }

    int direction = gl_VertexIndex / 4;
    int k = gl_VertexIndex - direction * 4;
    float side = (direction & 1) == 1 ? 1.0 : -1.0;
    // (0,0), (1,0), (1,1), (0,1) across the side's two axes
    vec2 corner = vec2(float(((k + 1) >> 1) & 1), float(k >> 1));
    vec2 c = corner * 2.0 - 1.0;
    // the way the side faces and the corner from the box's middle in half sizes, both in the group's space
    vec3 normal;
    vec3 local;
    vec2 ext;
    if (direction < 2) {
        normal = vec3(0.0, side, 0.0);
        local = vec3(c.x, side, c.y);
        ext = 2.0 * hs.xz;
    } else if (direction < 4) {
        normal = vec3(0.0, 0.0, side);
        local = vec3(c.x, c.y, side);
        ext = 2.0 * hs.xy;
    } else {
        normal = vec3(side, 0.0, 0.0);
        local = vec3(side, c.y, c.x);
        ext = 2.0 * hs.zy;
    }
    vec3 middle = ModelOffset + pose.xyz + turned_by(q, centre);
    vec3 n = turned_by(q, normal);
    // whether the eye (the origin) is in front of the side's plane (asked at its middle: all four corners get the one answer)
    bool front = dot(n, -(middle + n * dot(abs(normal), hs))) > 0.0;
    if (dot(q, q) == 0.0 || size <= 0.0 || !(front || block >= 0x80000000u)) {
        hide();
        return;
    }
    // (a side seen from inside, a hair in: it does not fight the side of a box laid against it)
    vec3 pos = middle + turned_by(q, local * hs - normal * (front ? 0.0 : 1.0 / 512.0));
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    at = corner * ext / max(size, 1.0e-4);
    extent = ext / max(size, 1.0e-4);
    face = int(((block & 0x7fffffffu) * 6u + uint(direction)) * 2u);
    // (seen from inside, it is lit as the way it is seen to face, and takes nothing from the boxes outside it)
    facing = front ? n : -n;
    place = pos;
    shade = face_shade(facing);
    light = sample_lightmap(Sampler2, ivec2(0, 240)).rgb * shade;
    uvec3 words = direction >= 3 ? uvec3(i2.w, i3.x, i3.y) : uvec3(i2.x, i2.y, i2.z);
    int which = direction % 3;
    uint w = which == 0 ? words.x : which == 1 ? words.y : words.z;
    word = front ? w : 0u;
    glow = pose.w;
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = aloft ? 0.0 : fog_cylindrical_distance(pos);
}

#else

// How far a piece thrown at v has gone after t seconds, falling at g and slowed by drag k. With little drag the closed form loses
// everything to rounding: its series there.
vec3 travelled(vec3 v, float g, float k, float t) {
    float x = k * t;
    float e;
    float f;
    if (x < 0.1) {
        e = t * (1.0 - x * (0.5 - x * (1.0 / 6.0 - x / 24.0)));
        f = t * t * (0.5 - x * (1.0 / 6.0 - x * (1.0 / 24.0 - x / 120.0)));
    } else {
        e = (1.0 - exp(-x)) / k;
        f = (t - e) / k;
    }
    vec3 p = v * e;
    p.y -= g * f;
    return p;
}

mat3 rotation(vec3 axis, float angle) {
    float c = cos(angle);
    float s = sin(angle);
    vec3 t = axis * (1.0 - c);
    return mat3(
        vec3(t.x * axis.x + c, t.x * axis.y + s * axis.z, t.x * axis.z - s * axis.y),
        vec3(t.y * axis.x - s * axis.z, t.y * axis.y + c, t.y * axis.z + s * axis.x),
        vec3(t.z * axis.x + s * axis.y, t.z * axis.y - s * axis.x, t.z * axis.z + c));
}

void main() {
    int inst = gl_InstanceIndex;
    vec4 start = floats(inst * 5);
    vec4 velocity = floats(inst * 5 + 1);
    vec4 spin_axis = floats(inst * 5 + 2);
    vec4 shp = floats(inst * 5 + 3);
    vec4 more = floats(inst * 5 + 4);
    float size = shp.x;
    float stop = shp.z;
    float life = shp.w;
    float age = TextureMat[0].x - start.w;
    if (!(age >= 0.0 && age < life)) {
        // not there
        hide();
        return;
    }
    float moving = min(age, stop);
    // over the last 0.6 s it shrinks to nothing
    float hlf = 0.5 * size * clamp((life - age) / 0.6, 0.0, 1.0);
    vec3 centre = ModelOffset + start.xyz + travelled(velocity.xyz, velocity.w, more.x, moving);
    // (one lying still shrinks onto what it lies on)
    if (age >= stop) {
        centre.y -= 0.5 * size - hlf;
    }
    // (one flying right by the eye is drawn smaller the nearer it comes, or it would fill the picture for a frame; OrGpuRender.clearOfEye)
    if (TextureMat[0].z > 0.0) {
        // (whole again as it comes to rest: what lies by them is as big as the rest)
        hlf *= mix(1.0, smoothstep(1.2, TextureMat[0].z, length(centre)), clamp((stop - age) / 0.35, 0.0, 1.0));
    }
    mat3 turned = rotation(spin_axis.xyz, spin_axis.w + shp.y * moving);

    int axis = gl_VertexIndex / 4;
    vec3 along = turned[axis];
    float side = dot(along, -centre) >= 0.0 ? 1.0 : -1.0;
    int k = gl_VertexIndex - axis * 4;
    // (0,0), (1,0), (1,1), (0,1): counter-clockwise seen from the positive side, mirrored for the other
    vec2 corner = vec2(float(((k + 1) >> 1) & 1), float(k >> 1));
    if (side < 0.0) {
        corner = corner.yx;
    }
    // the corner in the block (0 to 1), where it lies on the side's two axes, and the side (block_sprites.rs's order); the quad runs
    // along the two axes after this one, in turn
    float face_at = 0.5 + 0.5 * side;
    bool positive = side > 0.0;
    vec3 qd;
    vec2 on_side;
    int direction;
    if (axis == 0) {
        qd = vec3(face_at, corner.x, corner.y);
        on_side = qd.zy;
        direction = positive ? 5 : 4;
    } else if (axis == 1) {
        qd = vec3(corner.y, face_at, corner.x);
        on_side = qd.xz;
        direction = positive ? 1 : 0;
    } else {
        qd = vec3(corner.x, corner.y, face_at);
        on_side = qd.xy;
        direction = positive ? 3 : 2;
    }
    vec3 pos = centre + turned * ((qd - 0.5) * (2.0 * hlf));
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    // (the window is of its full size: shrinking, it keeps its picture)
    at = more.yz + on_side * size;
    extent = vec2(0.0);
    face = int((uint(more.w) * 6u + uint(direction)) * 2u);
    shade = face_shade(along * side);
    light = sample_lightmap(Sampler2, ivec2(0, 240)).rgb * shade;
    glow = TextureMat[0].y;
    word = 0u;
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
}

#endif
