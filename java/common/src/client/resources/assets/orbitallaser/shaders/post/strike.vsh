#version 330
#extension GL_ARB_separate_shader_objects : require

// The strike passes' vertex shader: one triangle over the whole target, from three vertices and no buffer (as the game's own
// screen passes draw), handing each fragment its uv, 0,0 at the picture's top left and 1,1 at its bottom right, as the original's
// prelude has it. The passes turn their reads of the game's textures (bottom row first) over themselves (build_shader.py's 5b).
layout(location = 0) out vec2 _vs2fs_location0;

void main() {
    vec2 corner = vec2(float((gl_VertexIndex << 1) & 2), float(gl_VertexIndex & 2));
    gl_Position = vec4(corner * 2.0 - 1.0, 0.0, 1.0);
    _vs2fs_location0 = vec2(corner.x, 1.0 - corner.y);
}
