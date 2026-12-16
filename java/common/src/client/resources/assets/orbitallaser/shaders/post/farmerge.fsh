#version 330
#extension GL_ARB_separate_shader_objects : require
// The depth the strike passes read, with the far land past the render distance (client/farland, off by default) and the ground
// past that (StrikeDepth.mergeGround): groundmerge.fsh with the far land's distance picture. Written by hand, not generated. The passes were written for Horizon, whose far terrain fills every pixel below the horizon with land; here the game
// draws nothing past its render distance, so its depth there is sky, and the passes' dust, smoke and land drawn "on the ground"
// lie on nothing and hang in the sky. Where the game's depth is sky and the pixel's ray goes down, this gives it the ground the
// far terrain would: the flat plane at the strike's ground (`plane.x`, from the camera). Everything goes into one projection
// whose far plane reaches past that ground, which the passes are handed in place of the game's.
struct GroundMerge {
    mat4x4 inverse_level_projection;
    mat4x4 projection;
    mat4x4 inverse_view;  // the camera's turn (view space to world axes; the passes' inverse_view)
    vec4 plane;           // the ground's height from the camera (negative: below it), the farthest it is put, unused, unused
};
uniform sampler2D McDepth;
uniform sampler2D FarDist;  // the far land's distance in front of the camera (view space), 0 where it drew none
layout(std140) uniform GroundMerge_block { GroundMerge m; };
layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 o;

// The game's depth is reversed (near 1, far and sky 0, zero-to-one clip space), and so is what this writes: the passes take
// depth 0 as sky.
void main() {
    vec2 size = vec2(textureSize(McDepth, 0));
    vec2 ndc = gl_FragCoord.xy / size * 2.0 - 1.0;
    float d = texelFetch(McDepth, ivec2(gl_FragCoord.xy), 0).r;
    vec3 v;
    if (d > 0.0) {
        // (the game's own land, sky-box and clouds: where it is)
        vec4 p = m.inverse_level_projection * vec4(ndc, d, 1.0);
        v = p.xyz / p.w;
    } else {
        // (the game's sky: the ground, if the ray goes down to it; else still sky)
        // (a far point on the pixel's ray, as the passes' RAY_DEPTH: the level's projection holds the walking bob, whose small
        // shift of the eye swings the direction to a point near it (depth 0.5 is a tenth of a block away) with every step)
        vec4 r = m.inverse_level_projection * vec4(ndc, 2.0e-5, 1.0);
        vec3 ray = r.xyz / r.w;
        float fd = texelFetch(FarDist, ivec2(gl_FragCoord.xy), 0).r;
        if (fd > 0.0 && ray.z < 0.0) {
            // (the far land: where its picture has land)
            v = ray * (fd / -ray.z);
            vec4 cf = m.projection * vec4(v, 1.0);
            o = vec4(clamp(cf.z / cf.w, 1e-9, 1.0), 0.0, 0.0, 1.0);
            return;
        }
        float down = (m.inverse_view * vec4(ray, 0.0)).y;
        if (m.plane.x >= 0.0 || down >= 0.0) {
            o = vec4(0.0, 0.0, 0.0, 1.0);
            return;
        }
        // (how far along `ray` the plane is, kept short of the far plane: near the horizon it is a very long way off)
        float s = m.plane.x / down;
        s = min(s, m.plane.y / length(ray));
        v = ray * s;
    }
    vec4 c = m.projection * vec4(v, 1.0);
    // (never 0 for land: that is sky to the passes)
    o = vec4(clamp(c.z / c.w, 1e-9, 1.0), 0.0, 0.0, 1.0);
}
