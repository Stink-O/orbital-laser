#version 330
#extension GL_ARB_separate_shader_objects : require
// The depth the strike passes read, with Distant Horizons' far terrain in it (StrikeShader.mergeDh): where the game's depth is
// sky, Distant Horizons' depth; everything put into one projection that reaches as far as its land (the passes are handed it).
struct DhMerge {
    mat4x4 inverse_level_projection;
    mat4x4 projection;
    vec4 dh; // its depth terms A and B (a view distance d = B / (ndc depth + A)), the depth its far clears to, 1 if its picture
             // holds a -1..1 depth (mapped to 0..1)
    mat4x4 inverse_view; // the camera's turn (view space to world axes)
    vec4 hz;  // the Fold's horizon (fold review 2026-12-13, FoldFar.horizonForDh): how far above the horizon (the sine of the angle) and
              // how far below it the sky pixels past Distant Horizons' land are given the strike's ground as land, the camera's height
              // over that ground, the farthest it is put (blocks); hz.y <= 0: none
};
uniform sampler2D McDepth;
uniform sampler2D DhDepth;
layout(std140) uniform DhMerge_block { DhMerge m; };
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
        // (the game's sky: Distant Horizons' land if it drew any there, else still sky)
        ivec2 q = ivec2(gl_FragCoord.xy * vec2(textureSize(DhDepth, 0)) / size);
        float e = texelFetch(DhDepth, q, 0).r;
        // (a far point on the pixel's ray, as the passes' RAY_DEPTH: the level's projection holds the walking bob, whose small
        // shift of the eye swings the direction to a point near it (depth 0.5 is a tenth of a block away) with every step)
        vec4 r = m.inverse_level_projection * vec4(ndc, 2.0e-5, 1.0);
        vec3 ray = r.xyz / r.w;
        if (abs(e - m.dh.z) < 1e-7) {
            // (still sky: but while the Fold's void is on, the sky just under the horizon and a little over it, past where Distant
            // Horizons' land ends, is land that was never drawn to the Fold's pass, which paints its void there (a dark band along
            // the whole horizon, 19 to 48 s): the strike's ground along the ray, as FoldFar's horizon gives it without Distant Horizons)
            if (m.hz.y > 0.0) {
                float len = length(ray);
                float up = (m.inverse_view * vec4(ray, 0.0)).y / len;
                if (up < m.hz.x && up > -m.hz.y) {
                    v = ray * (clamp(m.hz.z / max(-up, 1e-4), 2000.0, m.hz.w) / len);
                    vec4 c = m.projection * vec4(v, 1.0);
                    o = vec4(clamp(c.z / c.w, 1e-9, 1.0), 0.0, 0.0, 1.0);
                    return;
                }
            }
            o = vec4(0.0, 0.0, 0.0, 1.0);
            return;
        }
        float en = m.dh.w > 0.5 ? e * 2.0 - 1.0 : e;
        float dist = m.dh.y / (en + m.dh.x);
        v = ray * (-dist / ray.z);
    }
    vec4 c = m.projection * vec4(v, 1.0);
    // (never 0 for land: that is sky to the passes)
    o = vec4(clamp(c.z / c.w, 1e-9, 1.0), 0.0, 0.0, 1.0);
}
