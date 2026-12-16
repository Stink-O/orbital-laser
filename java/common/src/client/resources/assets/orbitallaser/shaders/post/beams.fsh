#version 330
#extension GL_ARB_separate_shader_objects : require
struct Frame {
    mat4x4 view;
    mat4x4 projection;
    mat4x4 inverse_view;
    mat4x4 inverse_projection;
    vec4 camera_position;
    vec4 resolution;
    vec4 time;
    vec4 sun;
    vec4 sky_color;
    vec4 fog_color;
    vec4 view_params;
    vec4 mod_params[4];
    vec4 camera_rest;
    mat4x4 previous_view;
    mat4x4 previous_projection;
    vec4 previous_camera_position;
};
struct StageIn {
    vec4 position;
    vec2 uv;
};
struct Piece {
    vec3 c;
    vec3 u;
    float k;
    float glow;
    float alive;
    vec4 tide;
    float r;
};
struct BhLens {
    bool on;
    bool captured;
    bool hit;
    vec3 bent;
    float trans;
    vec3 acc;
    float rmin;
    vec3 p;
    vec3 v;
    float w;
};
const float RAY_DEPTH = 2e-5;
const uint TUNE_SLOTS = 16u;
const float TAU = 6.2831855;
const float T_FIRE = 4.0;
const float PILLAR_R = 40.0;
const float PILLAR_A0_ = 0.5235988;
const float SIGIL_R1_ = 31.0;
const float HOLE_H = 28.0;
const float BH_END = 10.0;
const float BH_RS = 3.6;
const float DISK_IN = 2.6;
const float DISK_OUT = 9.0;
const float LENS_R = 12.0;
const int DEBRIS = 160;
const int MET_N = 72;
const float MET_SPAN = 120.0;
const float BIG_T = 13.5;
const float BIG_R = 16.0;
const float MET_V = 150.0;
const float MET_A = 45.0;
const float MET_ENTRY = 5.0;
const float BIG_V = 260.0;
const float MET_END = 34.0;
const float CLOUD_Y = 192.0;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

float depth_at(vec2 uv) {
    float _e4 = textureLod(_group_0_binding_1_fs, orbTopDown(uv), 0.0).r;
    return _e4;
}

bool is_sky(float depth) {
    return (depth <= 0.0);
}

float linear_depth(float depth_1) {
    float n_2 = _group_0_binding_4_fs.view_params.x;
    float f = _group_0_binding_4_fs.view_params.y;
    return ((n_2 * f) / ((depth_1 * (f - n_2)) + n_2));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_19 = (_e16 * ndc);
    return (p_19.xyz / vec3(p_19.w));
}

vec3 world_offset(vec2 uv_2, float depth_3) {
    mat4x4 _e4 = _group_0_binding_4_fs.inverse_view;
    vec3 _e5 = view_position(uv_2, depth_3);
    return (_e4 * vec4(_e5, 1.0)).xyz;
}

float luminance(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

vec3 srgb_to_linear(vec3 c_1) {
    vec3 lo = (c_1 / vec3(12.92));
    vec3 hi = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi, lo, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_1 = (c_2 * 12.92);
    vec3 hi_1 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_1, lo_1, lessThanEqual(c_2, vec3(0.0031308)));
}

float target_x() {
    float _e4 = _group_0_binding_4_fs.mod_params[0].x;
    return _e4;
}

float target_y() {
    float _e4 = _group_0_binding_4_fs.mod_params[0].y;
    return _e4;
}

float target_z() {
    float _e4 = _group_0_binding_4_fs.mod_params[0].z;
    return _e4;
}

float anchor_x() {
    float _e4 = _group_0_binding_4_fs.mod_params[1].x;
    return _e4;
}

float anchor_z() {
    float _e4 = _group_0_binding_4_fs.mod_params[1].y;
    return _e4;
}

float wing_a() {
    float _e4 = _group_0_binding_4_fs.mod_params[1].z;
    return _e4;
}

float laser() {
    float _e4 = _group_0_binding_4_fs.mod_params[1].w;
    return _e4;
}

float seed_v() {
    float _e4 = _group_0_binding_4_fs.mod_params[2].x;
    return _e4;
}

float intensity_v() {
    float _e4 = _group_0_binding_4_fs.mod_params[2].y;
    return max(_e4, 0.05);
}

float capture() {
    float _e4 = _group_0_binding_4_fs.mod_params[2].z;
    return _e4;
}

float block_y() {
    float _e4 = _group_0_binding_4_fs.mod_params[2].w;
    return _e4;
}

int approach() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].x;
    return int((_e4 + 0.5));
}

vec3 ship_tint(vec3 c_3) {
    mat3x3 m = mat3x3(vec3(0.25, 0.25, 0.25), vec3(0.62, 0.65, 0.68), vec3(0.1, 0.1, 0.1));
    float _e5 = _group_0_binding_4_fs.mod_params[3].w;
    int i_14 = int((_e5 + 0.5));
    if ((i_14 <= 0)) {
        return c_3;
    }
    switch(i_14) {
        case 1: {
            m = mat3x3(vec3(0.2, 0.35, 0.0), vec3(1.0, 0.1, 0.03), vec3(0.0, 0.0, 0.2));
            break;
        }
        case 2: {
            m = mat3x3(vec3(0.2, 0.3, 0.0), vec3(1.0, 0.55, 0.05), vec3(0.0, 0.0, 0.15));
            break;
        }
        case 3: {
            m = mat3x3(vec3(0.1, 0.1, 0.2), vec3(0.12, 0.45, 1.0), vec3(0.0, 0.1, 0.3));
            break;
        }
        case 4: {
            m = mat3x3(vec3(0.2, 0.2, 0.1), vec3(0.7, 0.12, 1.0), vec3(0.0, 0.0, 0.3));
            break;
        }
        default: {
            break;
        }
    }
    mat3x3 _e77 = m;
    return (_e77 * c_3);
}

int arrival_style() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].y;
    return int((_e4 + 0.5));
}

float hash21_(vec2 p) {
    return fract((sin(dot(p, vec2(127.1, 311.7))) * 43758.547));
}

float hash31_(vec3 p_1) {
    return fract((sin(dot(p_1, vec3(127.1, 311.7, 74.7))) * 43758.547));
}

float vnoise(vec2 p_2) {
    vec2 i_15 = floor(p_2);
    vec2 f_1 = fract(p_2);
    vec2 u_6 = ((f_1 * f_1) * (vec2(3.0) - (2.0 * f_1)));
    float _e10 = hash21_(i_15);
    float _e15 = hash21_((i_15 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_15 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_15 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_6.x), mix(_e20, _e25, u_6.x), u_6.y);
}

float fbm(vec2 p_3) {
    vec2 o_1 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_1);
    vec2 q2_ = ((q1_ * 2.03) + o_1);
    vec2 q3_ = ((q2_ * 2.03) + o_1);
    vec2 q4_ = ((q3_ * 2.03) + o_1);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_16 = floor(p_4);
    vec3 f_2 = fract(p_4);
    vec3 u_7 = ((f_2 * f_2) * (vec3(3.0) - (2.0 * f_2)));
    float _e10 = hash31_(i_16);
    float _e16 = hash31_((i_16 + vec3(1.0, 0.0, 0.0)));
    float a_6 = mix(_e10, _e16, u_7.x);
    float _e24 = hash31_((i_16 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_16 + vec3(1.0, 1.0, 0.0)));
    float b_6 = mix(_e24, _e30, u_7.x);
    float _e38 = hash31_((i_16 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_16 + vec3(1.0, 0.0, 1.0)));
    float c_11 = mix(_e38, _e44, u_7.x);
    float _e52 = hash31_((i_16 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_16 + vec3(1.0, 1.0, 1.0)));
    float d_3 = mix(_e52, _e58, u_7.x);
    return mix(mix(a_6, b_6, u_7.y), mix(c_11, d_3, u_7.y), u_7.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_2 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_4 = ((q_2 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_2);
    float _e22 = vnoise3_(r_4);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_2 = ((x * 747796405u) + 2891336453u);
    uint w_3 = (((s_2 >> ((s_2 >> 28u) + 4u)) ^ s_2) * 277803737u);
    return ((w_3 >> 22u) ^ w_3);
}

float fh21_(vec2 p_6) {
    uvec2 q_3 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_3.y);
    uint _e8 = pcg((q_3.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_4 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_4.z);
    uint _e9 = pcg((q_4.y ^ _e7));
    uint _e11 = pcg((q_4.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_17 = floor(p_8);
    vec2 f_3 = fract(p_8);
    vec2 u_8 = ((f_3 * f_3) * (vec2(3.0) - (2.0 * f_3)));
    float _e10 = fh21_(i_17);
    float _e15 = fh21_((i_17 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_17 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_17 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_8.x), mix(_e22, _e27, u_8.x), u_8.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_18 = floor(p_10);
    vec3 f_4 = fract(p_10);
    vec3 u_9 = ((f_4 * f_4) * (vec3(3.0) - (2.0 * f_4)));
    float _e10 = fh31_(i_18);
    float _e16 = fh31_((i_18 + vec3(1.0, 0.0, 0.0)));
    float a_7 = mix(_e10, _e16, u_9.x);
    float _e24 = fh31_((i_18 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_18 + vec3(1.0, 1.0, 0.0)));
    float b_7 = mix(_e24, _e30, u_9.x);
    float _e38 = fh31_((i_18 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_18 + vec3(1.0, 0.0, 1.0)));
    float c_12 = mix(_e38, _e44, u_9.x);
    float _e52 = fh31_((i_18 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_18 + vec3(1.0, 1.0, 1.0)));
    float d_4 = mix(_e52, _e58, u_9.x);
    return mix(mix(a_7, b_7, u_9.y), mix(c_12, d_4, u_9.y), u_9.z);
}

float ffbm3_(vec3 p_11) {
    float _e1 = fvnoise3_(p_11);
    float _e11 = fvnoise3_(((p_11 * 2.07) + vec3(5.1, 1.3, 7.7)));
    return ((0.62 * _e1) + (0.38 * _e11));
}

vec3 lava_ramp(float x_1) {
    vec3 c_4 = vec3(0.0);
    float h = clamp(x_1, 0.0, 1.0);
    c_4 = mix(vec3(0.02, 0.0, 0.0), vec3(0.7, 0.05, 0.0), smoothstep(0.0, 0.3, h));
    vec3 _e15 = c_4;
    c_4 = mix(_e15, vec3(1.0, 0.38, 0.02), smoothstep(0.25, 0.55, h));
    vec3 _e24 = c_4;
    c_4 = mix(_e24, vec3(1.0, 0.85, 0.35), smoothstep(0.5, 0.8, h));
    vec3 _e33 = c_4;
    c_4 = mix(_e33, vec3(1.0, 1.0, 1.0), smoothstep(0.8, 1.0, h));
    vec3 _e42 = c_4;
    return _e42;
}

vec3 gold_ramp(float x_2) {
    vec3 c_5 = vec3(0.0);
    float h_1 = clamp(x_2, 0.0, 1.0);
    c_5 = mix(vec3(0.12, 0.05, 0.0), vec3(0.85, 0.45, 0.05), smoothstep(0.0, 0.3, h_1));
    vec3 _e15 = c_5;
    c_5 = mix(_e15, vec3(1.0, 0.82, 0.3), smoothstep(0.25, 0.6, h_1));
    vec3 _e24 = c_5;
    c_5 = mix(_e24, vec3(1.0, 0.98, 0.9), smoothstep(0.6, 1.0, h_1));
    vec3 _e33 = c_5;
    return _e33;
}

vec3 plasma_ramp(float x_3) {
    vec3 c_6 = vec3(0.0);
    float h_2 = clamp(x_3, 0.0, 1.0);
    c_6 = mix(vec3(0.0), vec3(0.35, 0.08, 0.6), smoothstep(0.05, 0.3, h_2));
    vec3 _e13 = c_6;
    c_6 = mix(_e13, vec3(0.3, 0.6, 2.2), smoothstep(0.25, 0.55, h_2));
    vec3 _e22 = c_6;
    c_6 = mix(_e22, vec3(1.2, 2.0, 3.0), smoothstep(0.5, 0.8, h_2));
    vec3 _e31 = c_6;
    c_6 = mix(_e31, vec3(4.0, 4.0, 4.2), smoothstep(0.8, 1.0, h_2));
    vec3 _e40 = c_6;
    return _e40;
}

float th_is(float i_8) {
    float _e1 = laser();
    return (1.0 - step(0.5, abs((_e1 - i_8))));
}

vec3 pick2_(vec3 a, vec3 b_2) {
    float _e3 = th_is(0.0);
    float _e6 = th_is(1.0);
    return ((a * _e3) + (b_2 * _e6));
}

vec3 aces(vec3 x_4) {
    return clamp(((x_4 * ((2.51 * x_4) + vec3(0.03))) / ((x_4 * ((2.43 * x_4) + vec3(0.59))) + vec3(0.14))), vec3(0.0), vec3(1.0));
}

vec3 target_pos() {
    vec3 v_2 = vec3(0.0);
    float _e4 = target_x();
    v_2.x = _e4;
    float _e6 = target_y();
    v_2.y = _e6;
    float _e8 = target_z();
    v_2.z = _e8;
    vec3 _e9 = v_2;
    return _e9;
}

vec2 anchor_xz() {
    vec2 v_3 = vec2(0.0);
    float _e4 = anchor_x();
    v_3.x = _e4;
    float _e6 = anchor_z();
    v_3.y = _e6;
    vec2 _e7 = v_3;
    return _e7;
}

vec4 wing_dirs() {
    float _e0 = wing_a();
    float c_13 = cos(_e0);
    float s_3 = sin(_e0);
    return vec4(c_13, s_3, -(s_3), c_13);
}

float now() {
    float _e4 = _group_0_binding_4_fs.mod_params[0].w;
    float _e8 = _group_0_binding_4_fs.time.w;
    return (_e4 + (_e8 * 0.05));
}

vec3 camera_rest() {
    vec4 _e2 = _group_0_binding_4_fs.camera_rest;
    return _e2.xyz;
}

float phase_time() {
    float _e0 = now();
    return _e0;
}

vec3 project_rel(vec3 p_12) {
    mat4x4 _e3 = _group_0_binding_4_fs.projection;
    mat4x4 _e6 = _group_0_binding_4_fs.view;
    vec4 clip = (_e3 * (_e6 * vec4(p_12, 1.0)));
    vec2 ndc_1 = (clip.xy / vec2(max(abs(clip.w), 0.0001)));
    return vec3(((ndc_1.x * 0.5) + 0.5), (0.5 - (ndc_1.y * 0.5)), ((clip.w > 0.0) ? 1.0 : -1.0));
}

float bolt_disp(float len, float u, float seed, float tq) {
    float amp = (len * 0.2);
    float _e10 = vnoise(vec2(((u * 4.0) + seed), tq));
    float n1_ = ((_e10 - 0.5) * 2.0);
    float _e23 = vnoise(vec2(((u * 13.0) + (seed * 3.1)), (tq * 1.7)));
    float n2_ = ((_e23 - 0.5) * 2.0);
    float _e36 = vnoise(vec2(((u * 41.0) + (seed * 5.3)), (tq * 2.3)));
    float n3_ = ((_e36 - 0.5) * 2.0);
    return ((((n1_ * amp) + ((n2_ * amp) * 0.38)) + ((n3_ * amp) * 0.12)) * smoothstep(0.0, 0.1, u));
}

vec3 bolt_line(vec2 p_13, vec2 a_1, vec2 b_3, float seed_1, float tq_1, float wid) {
    vec2 ab = (b_3 - a_1);
    float len_1 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_1));
    vec2 nrm = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_10 = clamp((dot(ap, dir_1) / len_1), 0.0, 1.0);
    float _e23 = bolt_disp(len_1, u_10, seed_1, tq_1);
    float off = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_10 * len_1));
    float d_5 = length(vec2(off, along));
    float w_4 = (wid * (1.0 - (0.75 * u_10)));
    float core = exp(-(pow((d_5 / w_4), 2.0)));
    float g = (1.0 / (1.0 + pow((d_5 / (w_4 * 3.0)), 2.0)));
    return vec3(core, (g * g), u_10);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_4, float w) {
    vec2 ab_1 = (b_4 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_11 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_6 = length((p_14 - (a_2 + (ab_1 * u_11))));
    float ww = (w * (1.0 - (0.65 * u_11)));
    return vec2(exp(-(pow((d_6 / ww), 2.0))), (1.0 / (1.0 + pow((d_6 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_8 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_7 = ((r * cos(a_8)) - (R * 0.5));
    return (exp(-(pow((d_7 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
}

vec3 axis_hit(vec2 c_7, vec2 v2_, float vv, float cam_y, float rdy) {
    float t = 0.0;
    float d_1 = 0.0;
    t = length(c_7);
    d_1 = length(c_7);
    if ((vv > 1e-5)) {
        t = (dot(c_7, v2_) / vv);
        float _e13 = t;
        d_1 = length((c_7 - (v2_ * _e13)));
    }
    float _e17 = t;
    float _e18 = d_1;
    float _e19 = t;
    return vec3(_e17, _e18, (cam_y + (rdy * _e19)));
}

vec3 bh_sky(vec3 d_2, float seed_2) {
    vec3 q_5 = (d_2 * 140.0);
    vec3 f_5 = (fract(q_5) - vec3(0.5));
    float _e11 = fh31_((floor(q_5) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_5, f_5)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze);
}

vec3 disk_ramp(float x_5) {
    vec3 c_8 = vec3(0.0);
    float h_3 = clamp(x_5, 0.0, 1.0);
    c_8 = mix(vec3(0.0), vec3(0.7, 0.07, 0.02), smoothstep(0.0, 0.25, h_3));
    vec3 _e13 = c_8;
    c_8 = mix(_e13, vec3(2.4, 0.75, 0.12), smoothstep(0.2, 0.5, h_3));
    vec3 _e22 = c_8;
    c_8 = mix(_e22, vec3(3.4, 2.5, 1.35), smoothstep(0.45, 0.75, h_3));
    vec3 _e31 = c_8;
    c_8 = mix(_e31, vec3(3.2, 3.6, 5.0), smoothstep(0.75, 1.0, h_3));
    vec3 _e40 = c_8;
    return _e40;
}

vec3 bh_scene(vec2 uvs, vec3 dir, float seed_3, float sky_env, float dim) {
    vec4 _e8 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uvs)), 0.0);
    vec3 _e10 = srgb_to_linear(_e8.xyz);
    vec3 c_14 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_14, _e14, (sky_env * 0.94));
    }
    return c_14;
}

float debris_angle(float fi, float seed_4) {
    return (fract(((fi * 0.381966) + (seed_4 * 0.1137))) * TAU);
}

float debris_r0_(float fi_1, float seed_5) {
    return (35.0 + (15.0 * fract(((fi_1 * 0.618034) + (seed_5 * 0.1234)))));
}

float debris_t(float fi_2) {
    return ((0.4 + ((6.0 * fi_2) / 160.0)) + (0.3 * fract((fi_2 * 0.7548777))));
}

bool debris_big(float fi_3, float seed_6) {
    return (fract(((fi_3 * 0.2763932) + (seed_6 * 0.0517))) > 0.78);
}

vec3 rot_axis(vec3 v_4, vec3 a_3, float ang_1) {
    float c_15 = cos(ang_1);
    float s_4 = sin(ang_1);
    return (((v_4 * c_15) + (cross(a_3, v_4) * s_4)) + ((a_3 * dot(a_3, v_4)) * (1.0 - c_15)));
}

float bh_fall(float r0_, float u_1) {
    return (r0_ * pow(max((1.0 - (u_1 * u_1)), 0.0), 0.6667));
}

float bh_tide(float r0_1, float l0_, float r_1, float u_2, float lag) {
    float _e7 = bh_fall((r0_1 + l0_), (u_2 / lag));
    return clamp(((_e7 - r_1) / l0_), 1.0, 6.0);
}

float bh_tide_max(float r0_2, float l0_1, float r_2, float u_3, float lag_1) {
    float rt = ((((r0_2 + l0_1) / r0_2) * r_2) * (1.0 + ((((1.3333 * u_3) * u_3) * (1.0 - (1.0 / lag_1))) / max((1.0 - (u_3 * u_3)), 0.0001))));
    return ((u_3 > 0.97) ? 6.0 : clamp(((rt - r_2) / l0_1), 1.0, 6.0));
}

vec3 bh_redshift(float r_3, float rs) {
    float z = sqrt(clamp((1.0 - (rs / max(r_3, 0.001))), 0.0, 1.0));
    return vec3(pow(z, 0.7), pow(z, 1.6), pow(z, 2.6));
}

vec4 bh_chunk(vec3 c_9, vec3 rd, vec3 u_4, float k, float hs, vec3 ax, float ang_2, vec3 H, float rs_1) {
    bool local_16 = false;
    bool local_17 = false;
    float sk = sqrt(k);
    vec3 ro = -(c_9);
    vec3 ro_s = (((ro - (u_4 * dot(u_4, ro))) * sk) + ((u_4 * dot(u_4, ro)) / vec3(k)));
    vec3 rd_s = (((rd - (u_4 * dot(u_4, rd))) * sk) + ((u_4 * dot(u_4, rd)) / vec3(k)));
    vec3 _e30 = rot_axis(ro_s, ax, -(ang_2));
    vec3 ro_l = (_e30 / vec3(hs));
    vec3 _e34 = rot_axis(rd_s, ax, -(ang_2));
    vec3 rd_l = (_e34 / vec3(hs));
    vec3 inv = (vec3(1.0) / mix(rd_l, vec3(1e-6), lessThan(abs(rd_l), vec3(1e-6))));
    vec3 ta = ((vec3(-1.0) - ro_l) * inv);
    vec3 tb = ((vec3(1.0) - ro_l) * inv);
    vec3 tlo = min(ta, tb);
    vec3 thi = max(ta, tb);
    float tn = max(max(tlo.x, tlo.y), tlo.z);
    float tf = min(min(thi.x, thi.y), thi.z);
    if (!((tf < tn))) {
        local_16 = (tn < 0.0);
    } else {
        local_16 = true;
    }
    bool _e74 = local_16;
    if (!(_e74)) {
        local_17 = (length(((rd * tn) - H)) < rs_1);
    } else {
        local_17 = true;
    }
    bool _e83 = local_17;
    if (_e83) {
        return vec4(-1.0);
    }
    return vec4(tn, (ro_l + (rd_l * tn)));
}

vec3 bh_chunk_n(vec3 lp, vec3 u_5, float k_1, vec3 ax_1, float ang_3) {
    vec3 nl = vec3(0.0);
    bool local_18 = false;
    vec3 al = abs(lp);
    nl = vec3(0.0, sign(lp.y), 0.0);
    if ((al.x >= al.y)) {
        local_18 = (al.x >= al.z);
    } else {
        local_18 = false;
    }
    bool _e21 = local_18;
    if (_e21) {
        nl = vec3(sign(lp.x), 0.0, 0.0);
    } else {
        if ((al.z >= al.y)) {
            nl = vec3(0.0, 0.0, sign(lp.z));
        }
    }
    vec3 _e35 = nl;
    vec3 _e36 = rot_axis(_e35, ax_1, ang_3);
    return normalize((((_e36 - (u_5 * dot(u_5, _e36))) * sqrt(k_1)) + ((u_5 * dot(u_5, _e36)) / vec3(k_1))));
}

Piece debris_piece(int i_9, float ft, float seed_7, vec3 cam, vec3 tgt, vec3 H_1, vec3 n, float rs_2) {
    Piece pc = Piece(vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec4(0.0), 0.0);
    vec3 c_10 = vec3(0.0);
    float alive = 0.0;
    bool local_19 = false;
    float stretch = 0.0;
    bool local_20 = false;
    bool local_21 = false;
    pc.alive = 0.0;
    pc.k = 1.0;
    pc.glow = 0.0;
    pc.u = vec3(0.0, 1.0, 0.0);
    pc.c = vec3(0.0);
    float fi_9 = float(i_9);
    float _e24 = debris_t(fi_9);
    float s_5 = (min(ft, BH_END) - _e24);
    if ((s_5 <= 0.0)) {
        Piece _e30 = pc;
        return _e30;
    }
    float _e31 = debris_angle(fi_9, seed_7);
    float _e32 = debris_r0_(fi_9, seed_7);
    bool _e33 = debris_big(fi_9, seed_7);
    float _e37 = fh21_(vec2(fi_9, (seed_7 + 5.0)));
    float _e41 = fh21_(vec2(fi_9, (seed_7 + 9.0)));
    float T_in = (2.6 + (1.4 * _e41));
    bool flung = (_e37 < 0.28);
    float u_f = (0.5 + (0.2 * _e41));
    float ub = (s_5 / T_in);
    float l0_2 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_2) / _e32) * sqrt(((_e32 + l0_2) / _e32)));
    float u_12 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_12);
    float th = (_e31 - (((3.0 + (3.0 * _e37)) * u_12) * u_12));
    float lift = smoothstep(0.0, 0.45, u_12);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th), 0.0, sin(th)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_12));
    vec3 dp = (H_1 + (((E1_ * cos(th)) + (E2_ * sin(th))) * _e89));
    c_10 = (mix(gp, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_5);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_12, lag_2);
    if (!(!(flung))) {
        local_19 = (ub < u_f);
    } else {
        local_19 = true;
    }
    bool _e171 = local_19;
    stretch = (_e171 ? -(_e163) : 1.0);
    if (flung) {
        local_20 = (ub > u_f);
    } else {
        local_20 = false;
    }
    bool _e179 = local_20;
    if (_e179) {
        float dt = ((ub - u_f) * T_in);
        vec3 tdir = ((E1_ * sin(th)) - (E2_ * cos(th)));
        vec3 _e187 = c_10;
        c_10 = (_e187 + (((tdir * 65.0) + (n * 16.0)) * dt));
        float _e195 = alive;
        alive = (_e195 * (1.0 - smoothstep(2.5, 4.0, dt)));
        stretch = 1.0;
    } else {
        if (!(flung)) {
            float _e204 = alive;
            alive = (_e204 * (1.0 - step(lag_2, ub)));
        }
    }
    if ((ft > BH_END)) {
        float ef = (ft - BH_END);
        vec3 _e213 = c_10;
        vec3 _e214 = c_10;
        c_10 = (_e213 + ((normalize((_e214 - H_1)) * ef) * 70.0));
        float _e221 = alive;
        alive = (_e221 * (1.0 - smoothstep(1.0, 2.5, ef)));
        stretch = 1.0;
    }
    vec3 _e230 = c_10;
    pc.u = normalize(((_e230 - H_1) + vec3(0.0001)));
    vec3 _e237 = c_10;
    pc.c = _e237;
    float _e239 = stretch;
    pc.k = _e239;
    pc.tide = vec4(_e32, l0_2, u_12, lag_2);
    pc.r = _e89;
    if (flung) {
        local_21 = (ub > u_f);
    } else {
        local_21 = false;
    }
    bool _e253 = local_21;
    pc.glow = ((_e253 ? 0.0 : smoothstep((rsn * 4.0), (rsn * 1.2), _e89)) * float((ft <= BH_END)));
    float _e261 = alive;
    pc.alive = _e261;
    Piece _e262 = pc;
    return _e262;
}

vec3 debris_tex(int kind, vec2 px, bool top, float side_y, float seed_8) {
    bool local_22 = false;
    float _e12 = fh21_((px + vec2((seed_8 * 3.1), (float(kind) * 17.0))));
    float _e18 = fh21_(((px * 1.7) + vec2(5.0, seed_8)));
    switch(kind) {
        case 0: {
            if (!(top)) {
                local_22 = (side_y > 0.8);
            } else {
                local_22 = true;
            }
            bool _e25 = local_22;
            if (_e25) {
                return (vec3(0.33, 0.55, 0.2) * (0.75 + (0.45 * _e12)));
            }
            return (vec3(0.52, 0.36, 0.24) * (0.75 + (0.45 * _e12)));
        }
        case 1: {
            return (vec3(0.52, 0.36, 0.24) * (0.75 + (0.45 * _e12)));
        }
        case 2: {
            return ((vec3(0.5, 0.5, 0.5) * (0.78 + (0.35 * _e12))) * (0.9 + (0.1 * _e18)));
        }
        case 3: {
            return (vec3(0.27, 0.27, 0.3) * (0.75 + (0.4 * _e12)));
        }
        case 4: {
            if (top) {
                float ring = fract((length((px - vec2(7.5))) * 0.35));
                return (mix(vec3(0.68, 0.55, 0.34), vec3(0.5, 0.38, 0.22), step(0.5, ring)) * (0.9 + (0.2 * _e12)));
            }
            float _e105 = hash21_(vec2(px.x, seed_8));
            return ((vec3(0.4, 0.31, 0.19) * (0.7 + (0.5 * _e105))) * (0.9 + (0.2 * _e12)));
        }
        default: {
            return ((vec3(0.2, 0.42, 0.13) * (0.5 + (0.8 * _e12))) * (0.6 + (0.4 * step(0.25, _e18))));
        }
    }
}

BhLens bh_lens(vec3 H_2, float rs_l, vec3 rd_1, vec2 uv2_1, float scene_len, bool sky, vec3 n_1, vec3 e1_, vec3 e2_, float disk_env, float hot, float seed_9, float time, float sky_env_1, float dim_1) {
    BhLens L = BhLens(false, false, false, vec3(0.0), 0.0, vec3(0.0), 0.0, vec3(0.0), vec3(0.0), 0.0);
    bool local_23 = false;
    bool local_24 = false;
    vec3 pp = vec3(0.0);
    vec3 v_5 = vec3(0.0);
    float travel = 0.0;
    float trans_1 = 1.0;
    vec3 acc_1 = vec3(0.0);
    bool captured = false;
    bool hit = false;
    float rmin = 1000000000.0;
    int i_10 = 0;
    bool local_25 = false;
    bool local_26 = false;
    bool local_27 = false;
    bool local_28 = false;
    vec3 bent = vec3(0.0);
    vec3 far = vec3(0.0);
    bool local_29 = false;
    bool local_30 = false;
    bool local_31 = false;
    L.on = false;
    L.captured = false;
    L.hit = false;
    L.bent = vec3(0.0);
    L.trans = 1.0;
    L.acc = vec3(0.0);
    L.rmin = 1000000000.0;
    L.p = vec3(0.0);
    L.v = rd_1;
    L.w = 0.0;
    float infl = (LENS_R * rs_l);
    float tc = dot(H_2, rd_1);
    float b_8 = length((H_2 - (rd_1 * tc)));
    float t0_ = max((tc - infl), 0.0);
    if ((b_8 < infl)) {
        local_23 = ((tc + infl) > 0.0);
    } else {
        local_23 = false;
    }
    bool _e54 = local_23;
    if (_e54) {
        local_24 = (scene_len > t0_);
    } else {
        local_24 = false;
    }
    bool _e59 = local_24;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_) - H_2) / vec3(rs_l));
        v_5 = rd_1;
        travel = t0_;
        vec3 _e69 = pp;
        vec3 _e70 = v_5;
        vec3 hv = cross(_e69, _e70);
        float h2_ = dot(hv, hv);
        bool loop_init = true;
        while(true) {
            if (!loop_init) {
                int _e281 = i_10;
                i_10 = (_e281 + 1);
            }
            loop_init = false;
            int _e86 = i_10;
            if ((_e86 < 96)) {
            } else {
                break;
            }
            {
                vec3 _e89 = pp;
                float r_5 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_5);
                if ((r_5 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_5 > 12.5)) {
                    vec3 _e100 = pp;
                    vec3 _e101 = v_5;
                    local_25 = (dot(_e100, _e101) > 0.0);
                } else {
                    local_25 = false;
                }
                bool _e106 = local_25;
                if (_e106) {
                    break;
                }
                float dt_1 = clamp(((r_5 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev_1 = pp;
                float r2_ = (r_5 * r_5);
                vec3 _e116 = v_5;
                vec3 _e119 = pp;
                v_5 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_5))) * dt_1)));
                vec3 _e128 = pp;
                vec3 _e129 = v_5;
                pp = (_e128 + (_e129 * dt_1));
                float _e132 = travel;
                travel = (_e132 + (dt_1 * rs_l));
                if (!(sky)) {
                    float _e138 = travel;
                    local_26 = (_e138 > scene_len);
                } else {
                    local_26 = false;
                }
                bool _e141 = local_26;
                if (_e141) {
                    hit = true;
                    break;
                }
                float s0_ = dot(prev_1, n_1);
                vec3 _e144 = pp;
                float s1_ = dot(_e144, n_1);
                if ((disk_env > 0.001)) {
                    local_27 = ((s0_ * s1_) < 0.0);
                } else {
                    local_27 = false;
                }
                bool _e154 = local_27;
                if (_e154) {
                    vec3 _e155 = pp;
                    vec3 x_6 = mix(prev_1, _e155, (s0_ / (s0_ - s1_)));
                    float dr = length(x_6);
                    if ((dr > 2.34)) {
                        local_28 = (dr < DISK_OUT);
                    } else {
                        local_28 = false;
                    }
                    bool _e167 = local_28;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_6, e1_), dot(x_6, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_6 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_6 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_6));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_5;
                        float g_1 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_1) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc_1;
                        float _e260 = trans_1;
                        vec3 _e262 = disk_ramp(temp);
                        acc_1 = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_1 * g_1) * g_1), 4.0)) * 1.6));
                        float _e272 = trans_1;
                        trans_1 = (_e272 * (1.0 - (a_d * 0.92)));
                    }
                }
                float _e278 = trans_1;
                if ((_e278 < 0.02)) {
                    break;
                }
            }
        }
        float _e286 = rmin;
        float w_5 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_5;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_5));
            vec3 _e298 = pp;
            vec3 _e301 = v_5;
            far = ((H_2 + (_e298 * rs_l)) + (_e301 * 4000.0));
            bool _e306 = hit;
            if (_e306) {
                vec3 _e307 = pp;
                far = (H_2 + (_e307 * rs_l));
            }
            vec3 _e310 = far;
            vec3 _e311 = project_rel(_e310);
            vec2 uvb = mix(uv2_1, _e311.xy, w_5);
            if ((_e311.z > 0.0)) {
                local_29 = all(greaterThan(uvb, vec2(0.001)));
            } else {
                local_29 = false;
            }
            bool _e324 = local_29;
            if (_e324) {
                local_30 = all(lessThan(uvb, vec2(0.999)));
            } else {
                local_30 = false;
            }
            bool on = local_30;
            if (!(on)) {
                local_31 = (w_5 < 0.01);
            } else {
                local_31 = true;
            }
            bool _e339 = local_31;
            if (_e339) {
                vec3 _e345 = bh_scene(clamp(uvb, vec2(0.001), vec2(0.999)), dir_b, seed_9, sky_env_1, dim_1);
                bent = _e345;
            } else {
                if ((dir_b.y > -0.03)) {
                    vec3 _e349 = bh_sky(dir_b, seed_9);
                    bent = ((_e349 * sky_env_1) + (vec3(0.03, 0.025, 0.04) * (1.0 - sky_env_1)));
                } else {
                    bent = (vec3(0.02, 0.016, 0.022) * dim_1);
                }
            }
        }
        bool _e365 = captured;
        L.captured = _e365;
        bool _e367 = hit;
        L.hit = _e367;
        vec3 _e369 = bent;
        L.bent = _e369;
        float _e371 = trans_1;
        L.trans = _e371;
        vec3 _e373 = acc_1;
        L.acc = _e373;
        float _e375 = rmin;
        L.rmin = _e375;
        vec3 _e377 = pp;
        L.p = (H_2 + (_e377 * rs_l));
        vec3 _e381 = v_5;
        L.v = _e381;
        L.w = w_5;
    }
    BhLens _e383 = L;
    return _e383;
}

uvec3 pcg3d(uvec3 v0_) {
    uvec3 v_6 = uvec3(0u);
    v_6 = ((v0_ * 1664525u) + uvec3(1013904223u));
    uint _e9 = v_6.x;
    uint _e11 = v_6.y;
    uint _e13 = v_6.z;
    v_6.x = (_e9 + (_e11 * _e13));
    uint _e18 = v_6.y;
    uint _e20 = v_6.z;
    uint _e22 = v_6.x;
    v_6.y = (_e18 + (_e20 * _e22));
    uint _e27 = v_6.z;
    uint _e29 = v_6.x;
    uint _e31 = v_6.y;
    v_6.z = (_e27 + (_e29 * _e31));
    uvec3 _e34 = v_6;
    uvec3 _e35 = v_6;
    v_6 = (_e34 ^ (_e35 >> uvec3(16u)));
    uint _e42 = v_6.x;
    uint _e44 = v_6.y;
    uint _e46 = v_6.z;
    v_6.x = (_e42 + (_e44 * _e46));
    uint _e51 = v_6.y;
    uint _e53 = v_6.z;
    uint _e55 = v_6.x;
    v_6.y = (_e51 + (_e53 * _e55));
    uint _e60 = v_6.z;
    uint _e62 = v_6.x;
    uint _e64 = v_6.y;
    v_6.z = (_e60 + (_e62 * _e64));
    uvec3 _e67 = v_6;
    return _e67;
}

vec3 grad3_(vec3 i_11) {
    uvec3 _e3 = pcg3d(uvec3(ivec3(i_11)));
    return ((vec3(_e3) * 4.656613e-10) - vec3(1.0));
}

float gnoise3_(vec3 p_15) {
    vec3 i_19 = floor(p_15);
    vec3 f_6 = (p_15 - i_19);
    vec3 u_13 = (((f_6 * f_6) * f_6) * ((f_6 * ((f_6 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_19);
    float n000_ = dot(_e15, f_6);
    vec3 _e22 = grad3_((i_19 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_6 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_19 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_6 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_19 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_6 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_19 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_6 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_19 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_6 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_19 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_6 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_19 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_6 - vec3(1.0, 1.0, 1.0)));
    float x0_ = mix(mix(n000_, n100_, u_13.x), mix(n010_, n110_, u_13.x), u_13.y);
    float x1_ = mix(mix(n001_, n101_, u_13.x), mix(n011_, n111_, u_13.x), u_13.y);
    return ((mix(x0_, x1_, u_13.z) * 0.75) + 0.5);
}

float gfbm3_(vec3 p_16, int octaves) {
    vec3 q_1 = vec3(0.0);
    float a_4 = 0.5;
    float s = 0.0;
    float w_2 = 0.0;
    int o = 0;
    mat3x3 m_1 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
    q_1 = p_16;
    bool loop_init_1 = true;
    while(true) {
        if (!loop_init_1) {
            int _e47 = o;
            o = (_e47 + 1);
        }
        loop_init_1 = false;
        int _e24 = o;
        if ((_e24 < octaves)) {
        } else {
            break;
        }
        {
            float _e26 = s;
            float _e27 = a_4;
            vec3 _e28 = q_1;
            float _e29 = gnoise3_(_e28);
            s = (_e26 + (_e27 * _e29));
            float _e32 = w_2;
            float _e33 = a_4;
            w_2 = (_e32 + _e33);
            vec3 _e35 = q_1;
            q_1 = (((m_1 * _e35) * 2.03) + vec3(1.7, 9.2, 5.3));
            float _e44 = a_4;
            a_4 = (_e44 * 0.5);
        }
    }
    float _e50 = s;
    float _e51 = w_2;
    return (_e50 / _e51);
}

vec2 grad2_(vec2 i_12) {
    uvec3 _e5 = pcg3d(uvec3(ivec3(ivec2(i_12), 7)));
    return ((vec2(_e5.xy) * 4.656613e-10) - vec2(1.0));
}

float gnoise2_(vec2 p_17) {
    vec2 i_20 = floor(p_17);
    vec2 f_7 = (p_17 - i_20);
    vec2 u_14 = (((f_7 * f_7) * f_7) * ((f_7 * ((f_7 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_20);
    float a_9 = dot(_e15, f_7);
    vec2 _e21 = grad2_((i_20 + vec2(1.0, 0.0)));
    float b_9 = dot(_e21, (f_7 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_20 + vec2(0.0, 1.0)));
    float c_16 = dot(_e31, (f_7 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_20 + vec2(1.0, 1.0)));
    float d_8 = dot(_e41, (f_7 - vec2(1.0, 1.0)));
    return ((mix(mix(a_9, b_9, u_14.x), mix(c_16, d_8, u_14.x), u_14.y) * 0.9) + 0.5);
}

float gfbm2_(vec2 p_18) {
    mat2x2 m_2 = mat2x2(vec2(0.8, 0.6), vec2(-0.6, 0.8));
    vec2 q1_1 = (((m_2 * p_18) * 2.03) + vec2(1.7, 9.2));
    vec2 q2_1 = (((m_2 * q1_1) * 2.01) + vec2(5.3, 2.8));
    float _e22 = gnoise2_(p_18);
    float _e25 = gnoise2_(q1_1);
    float _e29 = gnoise2_(q2_1);
    return ((((0.5 * _e22) + (0.25 * _e25)) + (0.125 * _e29)) / 0.875);
}

float ign(vec2 px_1) {
    return fract((52.982918 * fract(dot(px_1, vec2(0.06711056, 0.00583715)))));
}

float mh(uint i_13, uint seed_10, uint k_2) {
    uint _e3 = pcg(k_2);
    uint _e5 = pcg((seed_10 ^ _e3));
    uint _e7 = pcg((i_13 ^ _e5));
    return (float(_e7) * 2.3283064e-10);
}

vec3 met_where(float fi_4, float seed_11) {
    uint i_21 = uint(fi_4);
    uint s_6 = uint(seed_11);
    float _e5 = mh(i_21, s_6, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_21, s_6, 6u);
        uint c_17 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_17, s_6, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_17, s_6, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_21, s_6, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_21, s_6, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_17, s_6, 3u);
        float _e54 = mh(i_21, s_6, 9u);
        return vec3(pos, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_21, s_6, 1u);
    float a_10 = (_e60 * TAU);
    float _e65 = mh(i_21, s_6, 2u);
    float r_6 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_21, s_6, 3u);
    return vec3((cos(a_10) * r_6), (sin(a_10) * r_6), (2.5 + (9.5 * _e75)));
}

float met_t(float fi_5, float seed_12) {
    vec3 _e2 = met_where(fi_5, seed_12);
    return _e2.z;
}

float met_path(float tau) {
    return ((MET_V * tau) + ((MET_A * tau) * tau));
}

float met_when(float l) {
    return ((sqrt((22500.0 + (180.0 * l))) - MET_V) / 90.0);
}

vec2 met_off(float fi_6, float seed_13) {
    vec3 _e2 = met_where(fi_6, seed_13);
    return _e2.xy;
}

int met_class(float fi_7, float seed_14) {
    float _e5 = mh(uint(fi_7), uint(seed_14), 4u);
    return ((_e5 < 0.6) ? 0 : ((_e5 < 0.87) ? 1 : 2));
}

vec3 met_dir(float fi_8, float seed_15, float elev, float spread) {
    float _e11 = fh21_(vec2(fi_8, 31.0));
    float phi = ((fract((seed_15 * 0.0911)) * TAU) + (((_e11 - 0.5) * 0.45) * spread));
    float _e20 = fh21_(vec2(fi_8, 37.0));
    float e = (elev + (((_e20 - 0.5) * 0.3) * spread));
    return vec3((cos(e) * cos(phi)), sin(e), (cos(e) * sin(phi)));
}

vec3 ray_seg(vec3 rd_2, vec3 a_5, vec3 b_5) {
    float s_1 = 0.0;
    vec3 ab_2 = (b_5 - a_5);
    float l2_1 = max(dot(ab_2, ab_2), 1e-6);
    float rab = dot(rd_2, ab_2);
    float den = (l2_1 - (rab * rab));
    s_1 = clamp(((den > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_1 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_1) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_1) - (a_5 + (ab_2 * _e37)))), t_1, _e42);
}

void main() {
    StageIn in_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    bool local = false;
    vec2 shock_dir = vec2(0.0);
    vec2 uv2_ = vec2(0.0);
    vec3 col = vec3(0.0);
    bool local_1 = false;
    vec3 add = vec3(0.0);
    bool local_2 = false;
    float ret = 0.0;
    float sig = 0.0;
    float heat = 0.0;
    int q = 0;
    vec3 b = vec3(0.0);
    vec3 b_1 = vec3(0.0);
    bool local_3 = false;
    float trans = 1.0;
    vec3 acc = vec3(0.0);
    int i_1 = 0;
    float body = 0.0;
    bool local_4 = false;
    bool local_5 = false;
    vec3 lit = vec3(0.0);
    int i_2 = 0;
    bool local_6 = false;
    vec3 v_1 = vec3(0.0);
    int j = 0;
    vec3 holy = vec3(0.0);
    int i_3 = 0;
    bool local_7 = false;
    bool local_8 = false;
    float ringv = 0.0;
    bool local_9 = false;
    bool local_10 = false;
    bool local_11 = false;
    vec2 wing = vec2(0.0);
    int i_4 = 0;
    int i_5 = 0;
    int i_6 = 0;
    bool local_12 = false;
    int rb = 0;
    vec3 prev = vec3(0.0);
    int j_1 = 0;
    bool local_13 = false;
    vec3 outc = vec3(0.0);
    vec2 uv_3 = in_.uv;
    float _e5 = _group_0_binding_4_fs.resolution.x;
    float _e9 = _group_0_binding_4_fs.resolution.y;
    float aspect = (_e5 / _e9);
    float _e11 = now();
    float _e12 = phase_time();
    vec4 _e15 = _group_0_binding_4_fs.camera_position;
    vec3 cam_1 = _e15.xyz;
    vec3 _e17 = target_pos();
    vec2 _e18 = anchor_xz();
    vec3 crel = (_e17 - cam_1);
    float _e21 = th_is(0.0);
    float _e23 = th_is(1.0);
    float _e24 = seed_v();
    float charging = ((_e12 < T_FIRE) ? clamp((_e12 / T_FIRE), 0.0, 1.0) : 0.0);
    float fire_t = (_e12 - T_FIRE);
    bool fired = (fire_t > 0.0);
    float fire_b = (fire_t + (0.6 * _e23));
    float beam_env = (smoothstep(0.0, 0.1, fire_b) * (1.0 - smoothstep(9.0, 11.0, fire_t)));
    float crater_env = (smoothstep(0.0, 0.8, fire_t) * (1.0 - smoothstep(10.0, 20.0, fire_t)));
    float flash = (fired ? exp((-(fire_t) * 9.0)) : 0.0);
    float reticle_env = max(charging, (fired ? exp((-(fire_t) * 2.5)) : 0.0));
    float after = (1.0 - (smoothstep(13.0, 21.0, fire_t) * float(fired)));
    float _e77 = intensity_v();
    float _e80 = hash21_(vec2(_e24, 3.7));
    float _e83 = hash21_(vec2(_e24, 11.3));
    float _e86 = hash21_(vec2(_e24, 23.9));
    float _e92 = vnoise(vec2((_e11 * 1.9), (_e24 * 13.0)));
    float surge = ((pow(_e92, 2.5) * 2.2) * _e21);
    float _e103 = vnoise(vec2((_e11 * 9.0), (_e24 * 5.0)));
    float stutter = (1.0 - ((0.4 * step(0.8, _e103)) * _e21));
    float _e114 = vnoise(vec2((_e11 * 2.3), _e24));
    float _e120 = vnoise(vec2((_e11 * 2.1), (_e24 * 2.0)));
    vec2 wobble = (((vec2(_e114, _e120) - vec2(0.5)) * 1.6) * surge);
    vec3 tint_pal = mix(vec3(0.25, 1.1, 3.8), vec3(3.4, 0.5, 2.6), step(0.34, _e80));
    vec3 tint_p = mix(tint_pal, vec3(0.5, 3.2, 0.9), step(0.67, _e80));
    vec3 _e150 = pick2_(tint_p, vec3(3.4, 2.6, 1.0));
    vec3 _e156 = pick2_(tint_p.zxy, vec3(3.0, 2.8, 1.8));
    vec3 _e165 = pick2_(vec3(1.0, 0.75, 0.45), vec3(1.6, 1.3, 0.7));
    vec3 tint_l = mix(mix(vec3(0.4, 0.45, 1.8), vec3(1.8, 0.4, 1.2), step(0.34, _e80)), vec3(0.3, 1.8, 0.5), step(0.67, _e80));
    vec3 gold = vec3(1.6, 1.2, 0.55);
    vec3 white = vec3(1.6, 1.55, 1.3);
    vec3 _e192 = project_rel(crel);
    vec2 uvT = _e192.xy;
    float _e194 = depth_at(uv_3);
    bool _e195 = is_sky(_e194);
    vec3 _e198 = world_offset(uv_3, (_e195 ? 0.5 : _e194));
    vec3 p0_ = (cam_1 + _e198);
    float r0_3 = length((p0_.xz - _e17.xz));
    float rs_3 = (fire_t * 62.0);
    float shock_fade = (fired ? exp((-(fire_t) * 0.55)) : 0.0);
    if (fired) {
        local = !(_e195);
    } else {
        local = false;
    }
    bool _e223 = local;
    float shock_mask = ((_e223 ? exp(-(pow(((r0_3 - rs_3) / 3.5), 2.0))) : 0.0) * shock_fade);
    shock_dir = (uv_3 - uvT);
    vec2 _e229 = shock_dir;
    vec2 _e230 = shock_dir;
    shock_dir = (_e229 / vec2(max(length(_e230), 0.0001)));
    vec2 _e236 = shock_dir;
    uv2_ = (uv_3 + ((((_e236 * shock_mask) * 0.08) * _e77) * _e192.z));
    float haze_1 = (((((beam_env + (crater_env * 0.6)) * _e77) * exp((-(length(((uv_3 - uvT) * vec2(aspect, 1.0)))) * 4.0))) * _e192.z) * _e21);
    vec2 _e262 = uv2_;
    uv2_ = (_e262 + ((vec2(sin(((uv_3.y * 90.0) + (_e11 * 14.0))), cos(((uv_3.x * 70.0) - (_e11 * 11.0)))) * 0.0025) * haze_1));
    vec2 _e282 = uv2_;
    uv2_ = clamp(_e282, vec2(0.002), vec2(0.998));
    float ca_1 = (((flash * 0.012) + (shock_mask * 0.008)) * _e77);
    vec2 _e294 = uv2_;
    vec2 ca_dir = ((_e294 - vec2(0.5)) * ca_1);
    vec2 _e301 = uv2_;
    vec4 _e304 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e301 + ca_dir))), 0.0);
    float sr = _e304.x;
    vec2 _e308 = uv2_;
    vec4 _e310 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e308)), 0.0);
    float sg = _e310.y;
    vec2 _e314 = uv2_;
    vec4 _e317 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e314 - ca_dir))), 0.0);
    float sb = _e317.z;
    vec3 _e320 = srgb_to_linear(vec3(sr, sg, sb));
    col = _e320;
    vec2 _e322 = uv2_;
    float _e323 = depth_at(_e322);
    bool _e324 = is_sky(_e323);
    vec2 _e325 = uv2_;
    vec3 _e328 = world_offset(_e325, (_e324 ? 0.5 : _e323));
    float scene_len_1 = (!(_e324) ? length(_e328) : 1000000000.0);
    vec2 _e333 = uv2_;
    vec3 _e335 = world_offset(_e333, RAY_DEPTH);
    vec3 rd_3 = normalize(_e335);
    vec3 P = (cam_1 + _e328);
    vec2 v2_1 = rd_3.xz;
    float vv_1 = dot(v2_1, v2_1);
    float dim_2 = (1.0 - ((((((0.45 * charging) * charging) + (0.4 * beam_env)) + (0.2 * crater_env)) * _e77) * mix(1.0, 0.75, _e23)));
    vec3 _e356 = col;
    col = (_e356 * clamp(dim_2, 0.2, 1.0));
    if (_e324) {
        float st = (beam_env * _e77);
        float _e363 = uv2_.y;
        float grad = pow((1.0 - _e363), 2.0);
        if ((_e21 > 0.5)) {
            vec3 _e370 = col;
            col = mix(_e370, (vec3(0.04, 0.0, 0.1) + (vec3(0.25, 0.0, 0.35) * grad)), (st * 0.7));
            vec3 _e384 = col;
            float _e395 = uv2_.y;
            col = (_e384 + (((((vec3(0.5, 0.02, 0.02) * charging) * charging) * _e77) * 0.35) * (1.0 - _e395)));
        } else {
            float cover_env = (smoothstep(0.0, 2.5, _e12) * after);
            if ((rd_3.y > 0.015)) {
                local_1 = (cover_env > 0.001);
            } else {
                local_1 = false;
            }
            bool _e412 = local_1;
            if (_e412) {
                float H_3 = (_e17.y + 150.0);
                float th_1 = ((H_3 - cam_1.y) / rd_3.y);
                vec3 hit_1 = (cam_1 + (rd_3 * max(th_1, 0.0)));
                vec2 q_7 = (hit_1.xz - _e18);
                float rq = length(q_7);
                float aq = atan(q_7.y, q_7.x);
                float Ra = (58.0 * smoothstep(0.6, 4.2, _e12));
                float swirl = (aq + ((9.0 / (1.0 + (rq * 0.04))) * (0.2 + (0.05 * _e11))));
                vec2 qs = (vec2(cos(swirl), sin(swirl)) * rq);
                float _e457 = fbm(((qs * 0.012) + vec2((_e11 * 0.03), _e24)));
                float _e465 = fbm(((qs * 0.035) - vec2((_e11 * 0.05), 0.0)));
                float dens_1 = (smoothstep(0.32, 0.7, ((_e457 * 0.8) + (_e465 * 0.35))) * smoothstep((Ra * 0.85), (Ra * 1.25), rq));
                float horizon = smoothstep(0.015, 0.14, rd_3.y);
                float lit_1 = exp((-(max((rq - Ra), 0.0)) / 70.0));
                vec3 deck = (mix(vec3(0.1, 0.09, 0.09), vec3(1.25, 0.85, 0.42), lit_1) * (0.55 + (0.6 * _e465)));
                float cover = (((0.55 + (0.45 * dens_1)) * cover_env) * horizon);
                vec3 _e511 = col;
                col = mix(_e511, deck, cover);
                float open = (((1.0 - smoothstep((Ra * 0.55), (Ra * 1.05), rq)) * cover_env) * horizon);
                float _e527 = fbm(vec2((aq * 7.0), (_e11 * 0.25)));
                float rays = ((pow(_e527, 2.0) * exp((-(max((rq - (Ra * 0.8)), 0.0)) / 45.0))) * (1.0 - dens_1));
                vec3 _e543 = col;
                col = (_e543 + (((vec3(2.6, 2.2, 1.5) * open) + (((vec3(1.4, 1.0, 0.45) * rays) * cover_env) * horizon)) * _e77));
            } else {
                vec3 _e559 = col;
                col = mix(_e559, (vec3(0.16, 0.08, 0.03) + (vec3(0.6, 0.32, 0.1) * grad)), (0.6 * cover_env));
            }
        }
    }
    if (!(_e324)) {
        vec2 dxg = (P.xz - _e17.xz);
        float r_7 = length(dxg);
        float ang_4 = atan(dxg.y, dxg.x);
        float dy = (P.y - _e17.y);
        float near_y = (1.0 / (1.0 + ((dy * dy) / 40.0)));
        vec3 _e602 = pick2_(vec3(1.0, 0.05, 0.03), vec3(1.0, 0.75, 0.2));
        vec3 _e611 = pick2_(vec3(1.0, 0.9, 0.8), vec3(1.0, 1.0, 0.9));
        vec3 rc = mix(_e602, _e611, (charging * charging));
        if ((_e21 > 0.5)) {
            local_2 = (reticle_env > 0.001);
        } else {
            local_2 = false;
        }
        bool _e621 = local_2;
        if (_e621) {
            float conv = mix(30.0, 5.0, (1.0 - pow((1.0 - charging), 3.0)));
            float _e633 = ret;
            ret = (_e633 + (exp(-(pow(((r_7 - conv) / 0.35), 2.0))) * 1.3));
            float spin1_ = step(0.5, fract((((ang_4 / TAU) * 24.0) + (_e11 * 0.35))));
            float _e654 = ret;
            ret = (_e654 + (exp(-(pow(((r_7 - 9.0) / 0.22), 2.0))) * spin1_));
            float spin2_ = step(0.35, fract((((ang_4 / TAU) * 12.0) - (_e11 * 0.6))));
            float _e675 = ret;
            ret = (_e675 + ((exp(-(pow(((r_7 - 14.0) / 0.2), 2.0))) * spin2_) * 0.9));
            float _e688 = ret;
            ret = (_e688 + exp(-(pow(((r_7 - 3.0) / 0.2), 2.0))));
            float spokes = (1.0 - smoothstep(0.0, 0.06, ((abs((fract((((ang_4 / TAU) * 8.0) + (_e11 * 0.12))) - 0.5)) * r_7) * 0.05)));
            float _e717 = ret;
            ret = (_e717 + (((spokes * (1.0 - smoothstep((conv - 2.0), conv, r_7))) * smoothstep(1.0, 2.0, r_7)) * 0.45));
            float scan = (exp(-(pow(((r_7 - (fract((_e11 * 0.7)) * 30.0)) / 0.5), 2.0))) * 0.7);
            float _e745 = ret;
            ret = (_e745 + (scan * ((charging > 0.0) ? 1.0 : 0.0)));
            vec3 _e753 = add;
            float _e754 = ret;
            add = (_e753 + (((((rc * _e754) * reticle_env) * near_y) * 2.2) * _e77));
        }
        if ((_e23 > 0.5)) {
            float sg_env = (max(reticle_env, crater_env) * after);
            if ((sg_env > 0.001)) {
                vec2 qa = (P.xz - _e18);
                float ra = length(qa);
                float aa = atan(qa.y, qa.x);
                float draw = smoothstep(0.0, 3.6, _e12);
                float sweep = step(fract((((aa - PILLAR_A0_) / TAU) + 1.0)), draw);
                sig = ((exp(-(pow(((ra - SIGIL_R1_) / 0.45), 2.0))) + exp(-(pow(((ra - PILLAR_R) / 0.45), 2.0)))) * sweep);
                float _e810 = tri_line(ra, ((aa - PILLAR_A0_) - 1.0471976), PILLAR_R, 0.45);
                float _e815 = tri_line(ra, (aa - PILLAR_A0_), PILLAR_R, 0.45);
                float hexa = (_e810 + _e815);
                float _e817 = sig;
                sig = (_e817 + (hexa * smoothstep(1.2, 3.8, _e12)));
                float rune_a = (aa - (_e11 * 0.05));
                float rf = fract(((rune_a / TAU) * 48.0));
                float _e838 = hash21_(vec2(floor(((rune_a / TAU) * 48.0)), 3.0));
                float rune = ((step(0.4, _e838) * step(0.2, rf)) * step(rf, 0.8));
                float _e847 = sig;
                sig = (_e847 + ((((rune * step(34.0, ra)) * (1.0 - step(37.0, ra))) * 0.8) * sweep));
                float pulse = (0.75 + (0.25 * sin(((_e11 * 2.0) - (ra * 0.15)))));
                vec3 _e870 = add;
                float _e871 = sig;
                add = (_e870 + ((((((rc * _e871) * sg_env) * near_y) * 2.6) * pulse) * _e77));
            }
        }
        if (fired) {
            float Rc = (1.2 + (7.5 * (1.0 - exp((-(fire_t) * 0.45)))));
            float reach = (Rc * 1.8);
            if ((r_7 < (reach * 1.4))) {
                float deep = clamp(((_e17.y - P.y) / 14.0), 0.0, 1.0);
                float _e915 = fbm((((dxg * 0.85) + vec2((_e11 * 0.12), (-(_e11) * 0.09))) + vec2((P.y * 0.6))));
                heat = ((((1.0 - (r_7 / reach)) * 0.9) + ((_e915 - 0.5) * 0.9)) + (deep * 0.7));
                float _e938 = fbm(((dxg * 1.7) + vec2(3.7, (P.y * 0.8))));
                float crust = smoothstep(0.35, 0.65, _e938);
                float _e942 = heat;
                heat = (_e942 - (crust * 0.25));
                float mask = ((1.0 - smoothstep((reach * 0.7), (reach * 1.4), r_7)) * exp((-(max(dy, 0.0)) / 4.0)));
                vec3 _e960 = add;
                float _e961 = heat;
                vec3 _e962 = lava_ramp(_e961);
                float _e964 = heat;
                vec3 _e965 = gold_ramp(_e964);
                add = (_e960 + ((((((_e962 * _e21) + (_e965 * _e23)) * mask) * crater_env) * 4.5) * _e77));
                float bore = (((1.0 - smoothstep((Rc * 0.15), (Rc * 0.65), r_7)) * smoothstep(-2.0, 0.0, (dy + 1.5))) * (1.0 - smoothstep(0.0, 8.0, dy)));
                vec3 _e993 = col;
                col = (_e993 * (1.0 - ((bore * crater_env) * 0.92)));
                vec3 _e1000 = add;
                vec3 _e1009 = pick2_(vec3(1.0, 0.8, 0.5), vec3(1.0, 0.95, 0.7));
                add = (_e1000 + (((((_e1009 * bore) * bore) * crater_env) * 2.2) * _e77));
            }
            if ((_e23 > 0.5)) {
                float reach_c = (3.0 + (fire_t * 6.5));
                if ((r_7 < reach_c)) {
                    float _e1033 = fbm(vec2(((ang_4 * 3.0) + (r_7 * 0.12)), ((r_7 * 0.18) + _e24)));
                    float cang = fract((((ang_4 / TAU) * 11.0) + ((_e1033 - 0.5) * 1.3)));
                    float cdist = (0.5 - abs((cang - 0.5)));
                    float thr = (1.76 / (TAU * max(r_7, 1.5)));
                    float crack = (((1.0 - smoothstep((thr * 0.4), thr, cdist)) * (1.0 - smoothstep((reach_c * 0.55), reach_c, r_7))) * smoothstep(1.5, 4.0, r_7));
                    vec3 _e1070 = add;
                    add = (_e1070 + (((((vec3(1.3, 1.0, 0.45) * crack) * crater_env) * near_y) * 3.0) * _e77));
                }
            }
            bool loop_init_2 = true;
            while(true) {
                if (!loop_init_2) {
                    int _e1138 = q;
                    q = (_e1138 + 1);
                }
                loop_init_2 = false;
                int _e1084 = q;
                if ((_e1084 < 4)) {
                } else {
                    break;
                }
                {
                    int _e1087 = q;
                    float fq = float(_e1087);
                    float _e1096 = hash21_(vec2(_e24, (fq + 41.0)));
                    float tq0_ = ((1.3 + (fq * 2.2)) + (1.5 * _e1096));
                    float dtq = (fire_t - tq0_);
                    float _e1106 = hash21_(vec2(_e24, (fq + 7.0)));
                    float rq_1 = (max(dtq, 0.0) * (24.0 + (20.0 * _e1106)));
                    float ringq = ((exp(-(pow(((r_7 - rq_1) / 1.2), 2.0))) * exp((-(max(dtq, 0.0)) * 0.8))) * step(0.0, dtq));
                    vec3 _e1129 = add;
                    add = (_e1129 + (((((_e165 * 0.9) * ringq) * near_y) * 2.5) * _e77));
                }
            }
            float rs_eff = (rs_3 * (1.0 + ((0.07 * _e23) * sin(((12.0 * ang_4) + (_e11 * 0.6))))));
            float edge_1 = ((exp(-(pow(((r_7 - rs_eff) / 2.8), 2.0))) * shock_fade) * near_y);
            vec3 _e1162 = add;
            add = (_e1162 + (((_e165 * edge_1) * 7.0) * _e77));
            vec3 _e1168 = col;
            col = (_e1168 * (1.0 - ((((exp(-(pow((((r_7 - rs_eff) + 4.0) / 3.0), 2.0))) * shock_fade) * near_y) * 0.5) * _e21)));
            float rs_in = ((rs_3 * 0.62) * (1.0 + (0.07 * sin((((12.0 * ang_4) + 3.1416) - (_e11 * 0.6))))));
            vec3 _e1201 = add;
            add = (_e1201 + ((((((_e165 * exp(-(pow(((r_7 - rs_in) / 1.2), 2.0)))) * shock_fade) * near_y) * 3.0) * _e77) * _e23));
        }
    }
    vec3 _e1221 = axis_hit((crel.xz + wobble), v2_1, vv_1, cam_1.y, rd_3.y);
    float t_ray = _e1221.x;
    float dist = _e1221.y;
    float y_p = _e1221.z;
    if ((t_ray > 0.0)) {
        vec2 c2_ = (crel.xz + wobble);
        vec2 off_1 = ((v2_1 * t_ray) - c2_);
        float ang_b = atan(off_1.y, off_1.x);
        float vis = (!(_e324) ? (1.0 - smoothstep((scene_len_1 - 0.6), (scene_len_1 + 0.6), t_ray)) : 1.0);
        float vis_mix = mix(0.22, 1.0, vis);
        float head = (_e17.y + (800.0 * pow((1.0 - clamp((fire_b / mix(0.16, 0.6, _e23)), 0.0, 1.0)), 2.0)));
        float above = (smoothstep((_e17.y - 1.5), (_e17.y + 0.5), y_p) * ((fire_b > 0.0) ? smoothstep((head - 3.0), (head + 3.0), y_p) : 1.0));
        float _e1285 = fbm(vec2((ang_b * 2.5), ((y_p * 0.07) - (_e11 * 9.0))));
        float _e1299 = fbm(vec2((((ang_b * 2.2) + 11.0) + (_e11 * 0.8)), ((y_p * 0.11) - (_e11 * 9.0))));
        float des = (((exp(-(pow((dist / 0.07), 2.0))) * charging) * (1.0 - step(0.0, fire_b))) * smoothstep((_e17.y - 1.0), (_e17.y + 0.5), y_p));
        vec3 _e1320 = add;
        vec3 _e1329 = pick2_(vec3(1.0, 0.08, 0.04), vec3(1.0, 0.8, 0.3));
        add = (_e1320 + ((((_e1329 * des) * vis) * 2.5) * (0.7 + (0.3 * sin(((_e11 * 40.0) * _e21))))));
        if ((beam_env > 0.001)) {
            float hgt = max((y_p - _e17.y), 0.0);
            if ((_e21 > 0.5)) {
                float plume = (1.0 + (3.2 * exp((-(hgt) / 9.0))));
                float rcb = ((((((0.9 + (1.1 * exp((-(fire_t) * 1.3)))) + (0.2 * sin((_e11 * 23.0)))) + (0.7 * surge)) * (0.85 + (0.45 * _e1285))) * _e77) * plume);
                float lat = (dist * sign((dot(off_1, vec2(-(c2_.y), c2_.x)) + 1e-5)));
                float core_1 = exp(-(pow((dist / (rcb * 0.5)), 2.0)));
                float sheath = exp(-(pow((dist / (rcb * 2.0)), 2.0)));
                float halo = (1.0 / (1.0 + pow((dist / (rcb * 6.0)), 2.0)));
                float _e1428 = fbm(vec2((((y_p * 0.06) - (_e11 * 7.0)) + _e24), ((ang_b * 0.9) + (_e11 * 0.7))));
                float pulse_1 = (pow(smoothstep(0.38, 0.82, _e1428), 2.0) * (0.7 + (1.1 * surge)));
                vec3 plasma = ((_e150 * (0.55 + (0.9 * _e1299))) * (1.0 + (3.0 * pulse_1)));
                b = ((((((core_1 * vec3(8.0, 8.0, 9.0)) * (0.85 + (0.5 * surge))) + (sheath * plasma)) + ((halo * _e156) * 0.3)) * above) * stutter);
                float spin = ((6.0 + (10.0 * _e83)) * ((_e86 > 0.5) ? 1.0 : -1.0));
                float strand = (pow((0.5 + (0.5 * sin((((ang_b * 3.0) + (y_p * 0.35)) - (_e11 * spin))))), 10.0) + pow((0.5 + (0.5 * sin((((ang_b * 2.0) - (y_p * 0.5)) + (_e11 * 9.0))))), 10.0));
                float band = exp(-(pow(((dist - (rcb * 1.5)) / (rcb * 0.45)), 2.0)));
                vec3 _e1518 = b;
                b = (_e1518 + ((((_e156 * 0.8) * strand) * band) * above));
                vec3 _e1525 = add;
                vec3 _e1526 = b;
                add = (_e1525 + ((_e1526 * beam_env) * vis_mix));
                vec2 cell = vec2((lat * 1.4), ((y_p * 0.9) - (_e11 * 14.0)));
                vec2 id = floor(cell);
                vec2 f_8 = (fract(cell) - vec2(0.5));
                float _e1543 = hash21_(id);
                float spark = ((step(0.92, _e1543) * exp((-(dot(f_8, f_8)) * 26.0))) * (1.0 - smoothstep((rcb * 1.2), (rcb * 9.0), abs(lat))));
                vec3 _e1561 = add;
                add = (_e1561 + ((((((vec3(1.0, 0.75, 0.4) * spark) * 3.5) * beam_env) * above) * vis_mix) * _e77));
            } else {
                float rcg = ((2.2 + (1.6 * exp((-(max(fire_t, 0.0)) * 1.5)))) * _e77);
                float core_2 = exp(-(pow((dist / (rcg * 0.55)), 2.0)));
                float sheath_1 = exp(-(pow((dist / (rcg * 2.2)), 2.0)));
                float halo_1 = (1.0 / (1.0 + pow((dist / (rcg * 7.0)), 2.0)));
                float _e1616 = fbm(vec2((ang_b * 3.0), ((y_p * 0.05) + (_e11 * 2.5))));
                float stream = (0.75 + (0.5 * _e1616));
                float slide = fract((((y_p - _e17.y) + (_e11 * 26.0)) / 24.0));
                float rings = (exp(-(pow(((slide - 0.5) / 0.03), 2.0))) * exp(-(pow(((dist - (rcg * 1.3)) / (rcg * 0.9)), 2.0))));
                b_1 = (((core_2 * vec3(9.0, 8.2, 6.2)) + ((sheath_1 * vec3(3.0, 2.3, 1.0)) * stream)) + ((halo_1 * vec3(1.4, 1.1, 0.6)) * 0.25));
                vec3 _e1669 = b_1;
                b_1 = (_e1669 + ((vec3(3.2, 2.6, 1.3) * rings) * 1.5));
                vec3 _e1678 = add;
                vec3 _e1679 = b_1;
                add = (_e1678 + (((_e1679 * above) * beam_env) * vis_mix));
                float lat_1 = (dist * sign((dot(off_1, vec2(-(c2_.y), c2_.x)) + 1e-5)));
                vec2 cell_1 = vec2((lat_1 * 0.9), ((y_p * 0.5) - (_e11 * 3.0)));
                vec2 id_1 = floor(cell_1);
                vec2 f_9 = (fract(cell_1) - vec2(0.5));
                float _e1706 = hash21_(id_1);
                float mote = ((step(0.9, _e1706) * exp((-(dot(f_9, f_9)) * 30.0))) * (1.0 - smoothstep((rcg * 0.8), (rcg * 3.0), abs(lat_1))));
                vec3 _e1724 = add;
                add = (_e1724 + ((((((vec3(1.6, 1.4, 0.9) * mote) * 1.6) * beam_env) * above) * vis_mix) * _e77));
            }
        }
        float ember = (((((crater_env * (1.0 - beam_env)) * exp(-(pow((dist / 4.0), 2.0)))) * smoothstep(_e17.y, (_e17.y + 3.0), y_p)) * exp((-((y_p - _e17.y)) / 30.0))) * _e21);
        vec2 ecell = floor(vec2((ang_b * 3.0), ((y_p * 0.7) - (_e11 * 5.0))));
        vec3 _e1770 = add;
        float _e1775 = hash21_(ecell);
        add = (_e1770 + (((((vec3(1.0, 0.4, 0.08) * step(0.82, _e1775)) * ember) * vis) * 0.35) * _e77));
    }
    float smoke_env = ((smoothstep(1.2, 4.5, fire_t) * (1.0 - smoothstep(15.0, 26.0, fire_t))) * float(fired));
    if ((smoke_env > 0.001)) {
        vec3 _e1801 = axis_hit(crel.xz, v2_1, vv_1, cam_1.y, rd_3.y);
        float t_s = _e1801.x;
        float dist_s = _e1801.y;
        float y_s = _e1801.z;
        vec2 off_s = ((v2_1 * t_s) - crel.xz);
        float vis_s = (!(_e324) ? (1.0 - smoothstep((scene_len_1 - 0.6), (scene_len_1 + 0.6), t_s)) : 1.0);
        float h_4 = max((y_s - _e17.y), 0.0);
        float top_1 = ((fire_t - 1.0) * 11.0);
        float crown = (smoothstep((top_1 - 30.0), (top_1 - 4.0), h_4) * (1.0 - smoothstep((top_1 - 6.0), (top_1 + 4.0), h_4)));
        float R_1 = ((3.5 + (0.2 * h_4)) + (13.0 * crown));
        float lat_s = (dist_s * sign((dot(off_s, vec2(-(crel.z), crel.x)) + 1e-5)));
        float _e1866 = fbm(vec2(((lat_s * 0.16) + 3.0), (((h_4 * 0.16) - (_e11 * 0.5)) + _e24)));
        float _e1877 = fbm(vec2(((lat_s * 0.34) - 4.0), ((h_4 * 0.34) - (_e11 * 0.9))));
        float dens_2 = (((exp(-(pow((dist_s / (R_1 * (0.75 + (0.5 * _e1866)))), 2.0))) * (0.35 + (0.9 * _e1877))) * (1.0 - smoothstep((top_1 - 5.0), (top_1 + 3.0), h_4))) * smoothstep(-1.0, 3.0, (y_s - _e17.y)));
        float a_s = ((((smoothstep(0.16, 0.7, (dens_2 * 1.7)) * mix(0.96, 0.35, _e23)) * smoke_env) * vis_s) * ((t_s > 0.0) ? 1.0 : 0.0));
        float under = ((exp((-(h_4) / 9.0)) * crater_env) * (0.4 + (0.9 * _e1866)));
        float rim = pow(clamp((1.0 - (dist_s / (R_1 * 1.1))), 0.0, 1.0), 0.6);
        vec3 _e1950 = pick2_(vec3(0.025, 0.024, 0.027), vec3(1.0, 0.9, 0.7));
        vec3 _e1959 = pick2_(vec3(0.44, 0.42, 0.43), vec3(1.6, 1.45, 1.1));
        vec3 _e1968 = pick2_(vec3(1.0, 0.33, 0.05), vec3(1.4, 1.0, 0.4));
        vec3 smoke_col = (mix(_e1950, _e1959, (clamp((0.1 + ((0.8 * _e1877) * (0.35 + (h_4 / 80.0)))), 0.0, 1.0) * (1.0 - (0.5 * rim)))) + ((_e1968 * under) * 1.5));
        vec3 _e1989 = col;
        col = mix(_e1989, smoke_col, a_s);
    }
    if (fired) {
        local_3 = (fire_t < 9.0);
    } else {
        local_3 = false;
    }
    bool _e1996 = local_3;
    if (_e1996) {
        float Rv = (mix(36.0, 46.0, _e23) * (1.0 - exp((-(fire_t) * 1.6))));
        float top_s = ((14.0 + (fire_t * 13.0)) * _e21);
        float capr = ((9.0 + (fire_t * 2.6)) * _e21);
        float Rb = (max(Rv, (top_s + capr)) + 2.0);
        vec3 oc = (cam_1 - _e17);
        float bq = dot(oc, rd_3);
        float cq = (dot(oc, oc) - (Rb * Rb));
        float hq = ((bq * bq) - cq);
        if ((hq > 0.0)) {
            float sq = sqrt(hq);
            float ta_1 = max((-(bq) - sq), 0.0);
            float tb_1 = min((-(bq) + sq), scene_len_1);
            if ((tb_1 > ta_1)) {
                float dt_2 = ((tb_1 - ta_1) / float(26));
                float fade = exp((-(fire_t) * 0.55));
                bool loop_init_3 = true;
                while(true) {
                    if (!loop_init_3) {
                        int _e2242 = i_1;
                        i_1 = (_e2242 + 1);
                    }
                    loop_init_3 = false;
                    int _e2054 = i_1;
                    if ((_e2054 < 26)) {
                    } else {
                        break;
                    }
                    {
                        int _e2056 = i_1;
                        int _e2060 = i_1;
                        float _e2064 = hash21_(((uv_3 * 913.0) + vec2(float(_e2060))));
                        float ts = (ta_1 + ((float(_e2056) + _e2064) * dt_2));
                        vec3 lp_1 = (oc + (rd_3 * ts));
                        float rl = length(lp_1);
                        float _e2079 = fbm3_(((lp_1 * 0.07) + vec3(0.0, (-(fire_t) * 1.6), _e24)));
                        float up = smoothstep(-2.0, 1.0, lp_1.y);
                        if ((_e21 > 0.5)) {
                            float s_7 = (rl / max(Rv, 0.5));
                            float rr = length(lp_1.xz);
                            body = ((((1.0 - s_7) * 1.5) + ((_e2079 - 0.5) * 2.4)) - 0.2);
                            float stem = (((1.0 - (rr / (3.5 + (max(lp_1.y, 0.0) * 0.08)))) * 1.3) * (1.0 - smoothstep((top_s - 4.0), top_s, lp_1.y)));
                            float capq = length(vec2((rr / max(capr, 1.0)), ((lp_1.y - top_s) / max((capr * 0.5), 1.0))));
                            float _e2134 = body;
                            body = max(_e2134, ((max(stem, ((1.0 - capq) * 1.6)) + ((_e2079 - 0.5) * 2.0)) * smoothstep(0.4, 1.6, fire_t)));
                            float _e2150 = body;
                            float dens_3 = ((clamp(_e2150, 0.0, 1.0) * smoothstep(-6.0, 2.0, lp_1.y)) * (1.0 - smoothstep(5.0, 9.0, fire_t)));
                            float _e2163 = body;
                            float temp_1 = clamp(((((_e2163 * 0.7) + 0.2) - (fire_t * 0.12)) - (max(lp_1.y, 0.0) / 90.0)), 0.0, 1.0);
                            vec3 _e2178 = plasma_ramp(temp_1);
                            vec3 emit = (_e2178 * 2.4);
                            vec3 smoke = (vec3(0.12, 0.11, 0.12) * (0.4 + _e2079));
                            float a_11 = (1.0 - exp(((-(dens_3) * dt_2) * 0.15)));
                            vec3 _e2195 = acc;
                            float _e2196 = trans;
                            acc = (_e2195 + ((_e2196 * a_11) * (emit + smoke)));
                            float _e2201 = trans;
                            trans = (_e2201 * (1.0 - a_11));
                        } else {
                            float shell = ((exp(-(pow(((rl - Rv) / (1.5 + (Rv * 0.04))), 2.0))) * (0.5 + (0.9 * _e2079))) * up);
                            vec3 _e2221 = acc;
                            float _e2222 = trans;
                            vec3 _e2227 = gold_ramp((0.6 + (0.4 * _e2079)));
                            acc = (_e2221 + (((((_e2222 * _e2227) * shell) * exp((-(fire_t) * 0.9))) * dt_2) * 0.05));
                        }
                        float _e2239 = trans;
                        if ((_e2239 < 0.02)) {
                            break;
                        }
                    }
                }
                vec3 _e2245 = col;
                float _e2246 = trans;
                vec3 _e2248 = acc;
                col = ((_e2245 * _e2246) + (_e2248 * _e77));
            }
        }
        vec3 _e2251 = add;
        add = (_e2251 + (((((_e165 * 0.4) + vec3(1.2)) * exp((-(fire_t) * 7.0))) * mix(1.6, 0.9, _e23)) * _e77));
    }
    if ((_e21 > 0.5)) {
        local_4 = (beam_env > 0.001);
    } else {
        local_4 = false;
    }
    bool _e2275 = local_4;
    if (_e2275) {
        local_5 = (_e192.z > 0.0);
    } else {
        local_5 = false;
    }
    bool _e2282 = local_5;
    if (_e2282) {
        vec2 pa = vec2((uv_3.x * aspect), uv_3.y);
        bool loop_init_4 = true;
        while(true) {
            if (!loop_init_4) {
                int _e2524 = i_2;
                i_2 = (_e2524 + 1);
            }
            loop_init_4 = false;
            int _e2292 = i_2;
            if ((_e2292 < 6)) {
            } else {
                break;
            }
            {
                int _e2295 = i_2;
                float fi_10 = float(_e2295);
                float slot_1 = floor(((_e11 * (9.0 + (8.0 * _e83))) + (fi_10 * 3.7)));
                float _e2309 = hash21_(vec2(slot_1, (fi_10 * 5.3)));
                float _e2315 = hash21_(vec2((fi_10 * 9.1), (slot_1 + 4.0)));
                float _e2321 = hash21_(vec2((slot_1 * 1.3), (fi_10 + 8.0)));
                float _e2327 = hash21_(vec2((slot_1 + 7.0), (fi_10 * 2.2)));
                if ((_e2321 < (0.22 + (0.35 * _e86)))) {
                    continue;
                }
                float ang_5 = (_e2315 * TAU);
                float reach_1 = ((9.0 + (17.0 * _e2327)) * (0.8 + (0.7 * _e83)));
                vec3 a3_ = vec3((_e17.x - cam_1.x), (((_e17.y + 3.0) + (_e2309 * 55.0)) - cam_1.y), (_e17.z - cam_1.z));
                vec3 b3_ = (a3_ + vec3((cos(ang_5) * reach_1), ((_e2327 - 0.65) * 12.0), (sin(ang_5) * reach_1)));
                vec3 _e2369 = project_rel(a3_);
                vec3 _e2370 = project_rel(b3_);
                if (!((_e2369.z < 0.0))) {
                    local_6 = (_e2370.z < 0.0);
                } else {
                    local_6 = true;
                }
                bool _e2381 = local_6;
                if (_e2381) {
                    continue;
                }
                vec2 a2_ = vec2((_e2369.x * aspect), _e2369.y);
                vec2 b2_ = vec2((_e2370.x * aspect), _e2370.y);
                float wid_1 = (0.0026 * _e77);
                vec3 _e2395 = bolt_line(pa, a2_, b2_, (slot_1 + (fi_10 * 11.0)), slot_1, wid_1);
                v_1 = _e2395;
                vec2 ab_3 = (b2_ - a2_);
                float len_2 = length(ab_3);
                vec2 dir_2 = (ab_3 / vec2(max(len_2, 0.0001)));
                vec2 nrm_1 = vec2(-(dir_2.y), dir_2.x);
                j = 0;
                bool loop_init_5 = true;
                while(true) {
                    if (!loop_init_5) {
                        int _e2476 = j;
                        j = (_e2476 + 1);
                    }
                    loop_init_5 = false;
                    int _e2409 = j;
                    if ((_e2409 < 2)) {
                    } else {
                        break;
                    }
                    {
                        int _e2412 = j;
                        float fj = float(_e2412);
                        float u0_ = ((0.3 + (0.32 * fj)) + (0.08 * _e2309));
                        float _e2427 = bolt_disp(len_2, u0_, (slot_1 + (fi_10 * 11.0)), slot_1);
                        vec2 root = ((a2_ + (dir_2 * (u0_ * len_2))) + (nrm_1 * _e2427));
                        float sgn = ((fract(((_e2315 * 7.0) + fj)) > 0.5) ? 1.0 : -1.0);
                        float c_18 = cos((0.7 * sgn));
                        float sn = sin((0.7 * sgn));
                        vec2 bd = vec2(((dir_2.x * c_18) - (dir_2.y * sn)), ((dir_2.x * sn) + (dir_2.y * c_18)));
                        vec3 _e2471 = bolt_line(pa, root, (root + (bd * (len_2 * (0.45 - (0.1 * fj))))), (((slot_1 + (fi_10 * 11.0)) + 5.0) + fj), slot_1, (wid_1 * 0.7));
                        vec3 _e2472 = v_1;
                        v_1 = max(_e2472, (_e2471 * 0.8));
                    }
                }
                float bolt_d = mix(length(a3_), length(b3_), _e2395.z);
                float vis_b = (!(_e324) ? smoothstep((bolt_d - 2.0), (bolt_d + 0.5), scene_len_1) : 1.0);
                float _e2495 = hash21_(vec2(floor((_e11 * 60.0)), fi_10));
                float flick = (0.65 + (0.35 * _e2495));
                vec3 _e2500 = lit;
                float _e2506 = v_1.x;
                float _e2511 = v_1.y;
                lit = (_e2500 + ((((((vec3(0.85, 0.95, 1.0) * _e2506) * 7.0) + ((tint_l * _e2511) * 0.9)) * vis_b) * flick) * (0.7 + (0.6 * surge))));
            }
        }
        vec3 _e2527 = add;
        vec3 _e2528 = lit;
        add = (_e2527 + (_e2528 * beam_env));
    }
    if ((_e23 > 0.5)) {
        bool loop_init_6 = true;
        while(true) {
            if (!loop_init_6) {
                int _e2701 = i_3;
                i_3 = (_e2701 + 1);
            }
            loop_init_6 = false;
            int _e2538 = i_3;
            if ((_e2538 < 3)) {
            } else {
                break;
            }
            {
                int _e2541 = i_3;
                float fi_11 = float(_e2541);
                float hh = (((_e17.y + 24.0) + (24.0 * fi_11)) + ((3.0 * fi_11) * fi_11));
                float rw = (10.0 + (7.0 * fi_11));
                float env_h = (smoothstep((0.6 + (0.8 * fi_11)), (1.8 + (0.8 * fi_11)), _e12) * after);
                if ((env_h > 0.001)) {
                    local_7 = (abs(rd_3.y) > 0.0001);
                } else {
                    local_7 = false;
                }
                bool _e2576 = local_7;
                if (_e2576) {
                    float th_2 = ((hh - cam_1.y) / rd_3.y);
                    if ((th_2 > 0.0)) {
                        local_8 = (th_2 < scene_len_1);
                    } else {
                        local_8 = false;
                    }
                    bool _e2587 = local_8;
                    if (_e2587) {
                        vec2 q_8 = ((cam_1.xz + (rd_3.xz * th_2)) - _e17.xz);
                        float rr_1 = length(q_8);
                        int _e2595 = i_3;
                        float dirn = (((_e2595 & 1) == 0) ? 1.0 : -1.0);
                        float an = (atan(q_8.y, q_8.x) + ((_e11 * 0.12) * dirn));
                        float wpx = max((th_2 * 0.0018), 0.0001);
                        float w_6 = max(0.3, wpx);
                        float wn = (0.3 / w_6);
                        ringv = (exp(-(pow(((rr_1 - rw) / w_6), 2.0))) * (0.55 + (0.45 * step(0.5, fract(((an / TAU) * 36.0))))));
                        float _e2637 = ringv;
                        ringv = (_e2637 + (exp(-(pow((((rr_1 - rw) + 1.3) / (w_6 * 0.7)), 2.0))) * 0.8));
                        float _e2657 = hash21_(vec2(floor(((an / TAU) * 40.0)), fi_11));
                        float runes = (step(0.45, _e2657) * step(0.15, fract(((an / TAU) * 40.0))));
                        float _e2668 = ringv;
                        ringv = (_e2668 + ((runes * (1.0 - smoothstep(0.45, (0.5 + w_6), abs(((rr_1 - rw) - 1.6))))) * 0.7));
                        float glowr = (exp(-(pow(((rr_1 - rw) / 2.8), 2.0))) * 0.08);
                        vec3 _e2692 = holy;
                        float _e2693 = ringv;
                        holy = (_e2692 + (((gold * ((_e2693 * wn) + glowr)) * env_h) * 1.6));
                    }
                }
            }
        }
        float wing_env = ((smoothstep(0.2, 2.6, fire_t) * (1.0 - smoothstep(12.0, 20.0, fire_t))) * float(fired));
        if ((wing_env > 0.001)) {
            vec4 _e2717 = wing_dirs();
            vec3 nrm_2 = vec3(_e2717.x, 0.0, _e2717.y);
            vec3 span = vec3(_e2717.z, 0.0, _e2717.w);
            vec3 root_1 = (crel + vec3(0.0, 36.0, 0.0));
            float den_1 = dot(rd_3, nrm_2);
            if ((abs(den_1) > 0.001)) {
                float th_3 = (dot(root_1, nrm_2) / den_1);
                if ((th_3 > 0.0)) {
                    local_9 = (th_3 < scene_len_1);
                } else {
                    local_9 = false;
                }
                bool _e2743 = local_9;
                if (_e2743) {
                    vec3 lp_2 = ((rd_3 * th_3) - root_1);
                    vec2 w2_ = vec2(dot(lp_2, span), lp_2.y);
                    if ((abs(w2_.x) < 70.0)) {
                        local_10 = (w2_.y > -40.0);
                    } else {
                        local_10 = false;
                    }
                    bool _e2759 = local_10;
                    if (_e2759) {
                        local_11 = (w2_.y < 40.0);
                    } else {
                        local_11 = false;
                    }
                    bool _e2766 = local_11;
                    if (_e2766) {
                        float sp = (0.35 + (0.65 * smoothstep(0.2, 2.8, fire_t)));
                        float ww_1 = max(0.7, (th_3 * 0.002));
                        float wn_1 = (0.7 / ww_1);
                        float sgn_1 = ((w2_.x > 0.0) ? 1.0 : -1.0);
                        vec2 q_9 = vec2((w2_.x * sgn_1), w2_.y);
                        float flap = (0.06 * sin((_e11 * 1.1)));
                        vec2 elbow = (vec2(17.0, (11.0 + (4.0 * flap))) * sp);
                        vec2 wrist = (vec2(36.0, (17.0 + (8.0 * flap))) * sp);
                        vec2 _e2816 = seg_soft(q_9, vec2(0.0), elbow, (ww_1 * 1.3));
                        vec2 _e2819 = seg_soft(q_9, elbow, wrist, (ww_1 * 1.1));
                        vec2 _e2820 = wing;
                        wing = (_e2820 + ((_e2816 + _e2819) * 0.8));
                        bool loop_init_7 = true;
                        while(true) {
                            if (!loop_init_7) {
                                int _e2897 = i_4;
                                i_4 = (_e2897 + 1);
                            }
                            loop_init_7 = false;
                            int _e2827 = i_4;
                            if ((_e2827 < 14)) {
                            } else {
                                break;
                            }
                            {
                                int _e2830 = i_4;
                                float u_15 = ((float(_e2830) + 0.5) / 14.0);
                                vec2 base = (((((1.0 - u_15) * (1.0 - u_15)) * vec2(0.0)) + (((2.0 * u_15) * (1.0 - u_15)) * elbow)) + ((u_15 * u_15) * wrist));
                                float fa = (mix(-1.75, -0.55, pow(u_15, 1.3)) + (0.04 * sin(((_e11 * 1.3) + (u_15 * 9.0)))));
                                vec2 fd = vec2(cos(fa), sin(fa));
                                float fl = (mix(11.0, 30.0, pow(u_15, 0.8)) * sp);
                                vec2 _e2877 = wing;
                                vec2 _e2880 = seg_soft(q_9, base, (base + (fd * fl)), ww_1);
                                wing = (_e2877 + _e2880);
                                vec2 _e2882 = wing;
                                vec2 _e2893 = seg_soft(q_9, (base + vec2(0.0, 0.8)), (base + ((fd * fl) * 0.42)), (ww_1 * 1.15));
                                wing = (_e2882 + (_e2893 * 0.7));
                            }
                        }
                        bool loop_init_8 = true;
                        while(true) {
                            if (!loop_init_8) {
                                int _e2924 = i_5;
                                i_5 = (_e2924 + 1);
                            }
                            loop_init_8 = false;
                            int _e2902 = i_5;
                            if ((_e2902 < 5)) {
                            } else {
                                break;
                            }
                            {
                                int _e2905 = i_5;
                                float fi_12 = (float(_e2905) / 4.0);
                                float fa_1 = mix(-0.5, 0.35, fi_12);
                                float fl_1 = (mix(30.0, 17.0, fi_12) * sp);
                                vec2 _e2916 = wing;
                                vec2 _e2922 = seg_soft(q_9, wrist, (wrist + (vec2(cos(fa_1), sin(fa_1)) * fl_1)), ww_1);
                                wing = (_e2916 + _e2922);
                            }
                        }
                        vec3 _e2927 = holy;
                        float _e2929 = wing.x;
                        float _e2937 = wing.y;
                        holy = (_e2927 + (((((white * min(_e2929, 1.4)) * wn_1) * 0.75) + ((gold * min(_e2937, 2.0)) * 0.06)) * wing_env));
                    }
                }
            }
        }
        bool loop_init_9 = true;
        while(true) {
            if (!loop_init_9) {
                int _e3064 = i_6;
                i_6 = (_e3064 + 1);
            }
            loop_init_9 = false;
            int _e2948 = i_6;
            if ((_e2948 < 6)) {
            } else {
                break;
            }
            {
                int _e2951 = i_6;
                float fi_13 = float(_e2951);
                float pa_1 = (PILLAR_A0_ + ((fi_13 * TAU) / 6.0));
                vec2 pc_1 = (floor((_e18 + (vec2(cos(pa_1), sin(pa_1)) * PILLAR_R))) + vec2(0.5));
                vec3 _e2973 = axis_hit((pc_1 - cam_1.xz), v2_1, vv_1, cam_1.y, rd_3.y);
                if ((_e2973.x > 0.0)) {
                    float envp = ((smoothstep(((0.25 * fi_13) + 0.1), ((0.25 * fi_13) + 0.5), fire_t) * (1.0 - smoothstep(9.0, 12.0, fire_t))) * float(fired));
                    float visp = (!(_e324) ? (1.0 - smoothstep((scene_len_1 - 0.6), (scene_len_1 + 0.6), _e2973.x)) : 1.0);
                    float landed = smoothstep((_e17.y - 3.0), (_e17.y - 1.0), _e2973.z);
                    float dropping = smoothstep(-2.0, 2.0, (_e2973.z - (_e17.y + (300.0 * pow((1.0 - clamp((((fire_t - (0.25 * fi_13)) - 0.1) / 0.35), 0.0, 1.0)), 2.0)))));
                    float prof = ((exp(-(pow((_e2973.y / 0.55), 2.0))) * 3.0) + (exp(-(pow((_e2973.y / 2.0), 2.0))) * 0.6));
                    vec3 _e3053 = holy;
                    holy = (_e3053 + (((((vec3(1.5, 1.35, 0.9) * prof) * envp) * visp) * landed) * dropping));
                }
            }
        }
        float hx_env = ((smoothstep(0.5, 2.5, fire_t) * (1.0 - smoothstep(10.0, 13.0, fire_t))) * float(fired));
        if ((hx_env > 0.001)) {
            local_12 = (_e192.z > 0.0);
        } else {
            local_12 = false;
        }
        bool _e3086 = local_12;
        if (_e3086) {
            vec2 pa_2 = vec2((uv_3.x * aspect), uv_3.y);
            bool loop_init_10 = true;
            while(true) {
                if (!loop_init_10) {
                    int _e3210 = rb;
                    rb = (_e3210 + 1);
                }
                loop_init_10 = false;
                int _e3093 = rb;
                if ((_e3093 < 2)) {
                } else {
                    break;
                }
                {
                    int _e3096 = rb;
                    float ph0_ = (float(_e3096) * 3.14159);
                    vec3 _e3115 = project_rel((crel + vec3((cos((ph0_ + (_e11 * 1.6))) * 5.0), 0.5, (sin((ph0_ + (_e11 * 1.6))) * 5.0))));
                    prev = _e3115;
                    j_1 = 1;
                    bool loop_init_11 = true;
                    while(true) {
                        if (!loop_init_11) {
                            int _e3207 = j_1;
                            j_1 = (_e3207 + 1);
                        }
                        loop_init_11 = false;
                        int _e3119 = j_1;
                        if ((_e3119 < 30)) {
                        } else {
                            break;
                        }
                        {
                            int _e3122 = j_1;
                            float hgt_1 = (float(_e3122) * 3.0);
                            float a_12 = ((ph0_ + (hgt_1 * 0.22)) + (_e11 * 1.6));
                            float rad = (5.0 + (hgt_1 * 0.06));
                            vec3 p3_ = (crel + vec3((cos(a_12) * rad), hgt_1, (sin(a_12) * rad)));
                            vec3 _e3142 = project_rel(p3_);
                            float _e3144 = prev.z;
                            if ((_e3144 > 0.0)) {
                                local_13 = (_e3142.z > 0.0);
                            } else {
                                local_13 = false;
                            }
                            bool _e3153 = local_13;
                            if (_e3153) {
                                float _e3155 = prev.x;
                                float _e3158 = prev.y;
                                vec2 _e3169 = seg_soft(pa_2, vec2((_e3155 * aspect), _e3158), vec2((_e3142.x * aspect), _e3142.y), (0.112 / max(length(p3_), 10.0)));
                                float vis_r = (!(_e324) ? step((length(p3_) - 1.0), scene_len_1) : 1.0);
                                int _e3177 = j_1;
                                float fade_1 = (1.0 - (float(_e3177) / 30.0));
                                vec3 _e3183 = holy;
                                holy = (_e3183 + (((((vec3(1.7, 1.3, 0.5) * _e3169.x) + ((vec3(1.2, 0.8, 0.3) * _e3169.y) * 0.3)) * hx_env) * (0.4 + (0.6 * fade_1))) * vis_r));
                            }
                            prev = _e3142;
                        }
                    }
                }
            }
        }
        vec3 _e3213 = add;
        vec3 _e3214 = holy;
        add = (_e3213 + (_e3214 * _e77));
    }
    if ((_e192.z > 0.0)) {
        vec2 dd = ((uv_3 - uvT) * vec2(aspect, 1.0));
        float bloom = (1.0 / (1.0 + (dot(dd, dd) * 220.0)));
        vec3 _e3231 = add;
        vec3 _e3240 = pick2_(vec3(1.0, 0.7, 0.5), vec3(1.0, 0.9, 0.6));
        add = (_e3231 + ((((_e3240 * bloom) * ((beam_env * 0.6) + (flash * 0.8))) * _e77) * mix(1.0, 0.45, _e23)));
        float streak = (exp((-(abs(dd.y)) * 260.0)) * exp((-(abs(dd.x)) * 3.2)));
        vec3 _e3267 = add;
        add = (_e3267 + (((((vec3(0.3, 0.8, 2.6) * streak) * beam_env) * 0.9) * _e77) * _e21));
    }
    vec3 _e3279 = add;
    vec3 _e3288 = pick2_(vec3(0.9, 0.95, 1.0), vec3(1.0, 0.95, 0.75));
    add = (_e3279 + ((((_e3288 * flash) * flash) * 0.9) * _e77));
    vec3 _e3295 = col;
    vec3 _e3296 = add;
    outc = (_e3295 + _e3296);
    float vg = length(((uv_3 - vec2(0.5)) * vec2(aspect, 1.0)));
    vec3 _e3314 = pick2_(vec3(1.0, 0.45, 0.35), vec3(1.0, 0.8, 0.3));
    vec3 _e3326 = pick2_(vec3(0.5, 0.2, 1.0), vec3(1.0, 0.85, 0.4));
    vec3 tint_1 = (((_e3314 * charging) * 0.12) + ((_e3326 * beam_env) * 0.07));
    vec3 _e3331 = outc;
    outc = ((_e3331 * (1.0 - (((smoothstep(0.35, 1.0, vg) * (0.15 + ((0.35 * (charging + beam_env)) * 0.5))) * _e77) * mix(1.0, 0.4, _e23)))) + ((tint_1 * smoothstep(0.3, 1.0, vg)) * _e77));
    vec3 _e3357 = outc;
    vec3 _e3360 = aces((_e3357 * 0.9));
    outc = _e3360;
    vec3 _e3361 = outc;
    vec3 _e3362 = linear_to_srgb(_e3361);
    float _e3363 = capture();
    if ((_e3363 > 2.5)) {
        vec2 sp_1 = floor(in_.position.xy);
        float chk = fract(((sp_1.x + sp_1.y) * 0.5));
        float ycc_y = ((_e3362.y * 0.5) + ((_e3362.x + _e3362.z) * 0.25));
        float ycc_co = (_e3362.x - _e3362.z);
        float ycc_cg = (_e3362.y - ((_e3362.x + _e3362.z) * 0.5));
        _fs2p_location0 = vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0);
        return;
    }
    _fs2p_location0 = vec4(_e3362, 1.0);
    return;
}

