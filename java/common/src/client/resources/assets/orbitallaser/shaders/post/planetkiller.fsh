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
struct MsFrame {
    vec2 c;
    vec2 ax;
    vec2 sd;
    float y0_;
    float shift;
    float sx;
    float sz;
    float sy;
    float px;
};
struct MsHit {
    float t;
    vec2 q;
    float h;
    int kind;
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
const float MS_H = 420.0;
const float MS_ARRIVE = 3.0;
const float MS_SNAP = 0.167;
const float MS_IN = 0.28;
const float MS_WARP = 0.45;
const float MS_BEAM = 8.0;
const float MS_HIT = 8.2;
const float MS_SWEEP0_ = 10.0;
const float MS_SWEEP1_ = 19.0;
const float MS_CUT = 20.0;
const float MS_LEAVE = 23.0;
const float MS_OUT = 0.3;
const float MS_END = 32.0;
const float MS_FAR = 24000.0;
const float MS_COAST = 14.0;
const float MS_SHUTTER = 0.0417;
const float TRENCH_L = 100.0;
const float MS_HL = 560.0;
const float MS_HW = 250.0;
const float MS_CHAMFER = 50.0;
const float MS_TAPER = 220.0;
const float MS_TIP = 70.0;
const float MS_EM_X = 70.0;
const float MS_EYE_R = 46.0;
const float MS_EYE_UP = 18.0;
const float MS_FOCUS = 70.0;
const float MS_TIER_B = 28.0;
const float MS_TIER_C = 56.0;
const float MS_TOP = 150.0;
const vec4 MS_HANGAR = vec4(-290.0, 0.0, 90.0, 100.0);
const float MS_HANGAR_UP = 115.0;
const int PK_N = 7;
const float PK_H = 300.0;
const float PK_RING_R = 220.0;
const float PK_RING_T = 150.0;
const float PK_RING_TILT = 0.22;
const float PK_RING_V = 2.6;
const float PK_SRC_R = 1100.0;
const float PK_TOWER_H = 420.0;
const float PK_TOWER_R = 62.0;
const float PK_BULGE = 0.7;
const float PK_STRUGGLE = 1.1;
const float PK_THRUST = 0.8;
const float PK_RAISE = 2.25;
const float PK_IGN0_ = 3.05;
const float PK_IGN1_ = 5.45;
const float PK_CREEP = 1.0;
const float PK_SHOOT = 1.14;
const float PK_SHAKE = 6.9;
const float PK_MERGE = 7.6;
const float PK_DROP = 8.4;
const float PK_HIT = 8.5;
const float PK_BURST = 9.0;
const float PK_CUT = 17.65;
const float PK_DRAIN = 0.4;
const float PK_FALL = 18.15;
const float PK_POP = 18.55;
const float PK_END = 28.15;
const float PK_BLAST = 340.0;
const float PK_ABOVE = 24.0;
const float PK_BOWL = 240.0;
const float PK_FLOOR = 145.0;
const float PK_WALL_D = 60.0;
const float PK_SAG = 20.0;
const float PK_SHAFT = 40.0;
const float PK_SHAFT_D = 123.0;
const float PK_CORE = 64.0;
const float PK_DIG0_ = 2.0;
const float PK_RATE = 1500000.0;
const float PK_LAND = 268.0;
const int PK_CRACKS = 12;
const float PK_RIM = 236.0;
const float PK_SEG = 12.0;
const float PK_CRACK_V = 90.0;
const float PK_CRACK_T = 0.9;
const vec3 PK_WHITE = vec3(7.0, 8.0, 10.0);
const vec3 PK_HOT = vec3(0.9, 2.2, 6.0);
const vec3 PK_DEEP = vec3(0.08, 0.22, 1.8);
const vec3 PK_ARC = vec3(0.55, 0.75, 2.4);
const float PK_T0_ = 64.0;
const float PK_T1_ = 336.0;
const float PK_TIER = 45.333;
const float PK_TB = 136.0;
const float PK_CORE_Y = 397.0;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

float pk_lift_g = 0.0;

float pk_heap_g = 0.0;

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
    float n_5 = _group_0_binding_4_fs.view_params.x;
    float f_10 = _group_0_binding_4_fs.view_params.y;
    return ((n_5 * f_10) / ((depth_1 * (f_10 - n_5)) + n_5));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_24 = (_e16 * ndc);
    return (p_24.xyz / vec3(p_24.w));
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
    int i_24 = int((_e5 + 0.5));
    if ((i_24 <= 0)) {
        return c_3;
    }
    switch(i_24) {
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
    vec2 i_25 = floor(p_2);
    vec2 f_11 = fract(p_2);
    vec2 u_8 = ((f_11 * f_11) * (vec2(3.0) - (2.0 * f_11)));
    float _e10 = hash21_(i_25);
    float _e15 = hash21_((i_25 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_25 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_25 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_8.x), mix(_e20, _e25, u_8.x), u_8.y);
}

float fbm(vec2 p_3) {
    vec2 o_3 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_3);
    vec2 q2_ = ((q1_ * 2.03) + o_3);
    vec2 q3_ = ((q2_ * 2.03) + o_3);
    vec2 q4_ = ((q3_ * 2.03) + o_3);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_26 = floor(p_4);
    vec3 f_12 = fract(p_4);
    vec3 u_9 = ((f_12 * f_12) * (vec3(3.0) - (2.0 * f_12)));
    float _e10 = hash31_(i_26);
    float _e16 = hash31_((i_26 + vec3(1.0, 0.0, 0.0)));
    float a_11 = mix(_e10, _e16, u_9.x);
    float _e24 = hash31_((i_26 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_26 + vec3(1.0, 1.0, 0.0)));
    float b_9 = mix(_e24, _e30, u_9.x);
    float _e38 = hash31_((i_26 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_26 + vec3(1.0, 0.0, 1.0)));
    float c_17 = mix(_e38, _e44, u_9.x);
    float _e52 = hash31_((i_26 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_26 + vec3(1.0, 1.0, 1.0)));
    float d_10 = mix(_e52, _e58, u_9.x);
    return mix(mix(a_11, b_9, u_9.y), mix(c_17, d_10, u_9.y), u_9.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_9 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_9 = ((q_9 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_9);
    float _e22 = vnoise3_(r_9);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_10 = ((x * 747796405u) + 2891336453u);
    uint w_5 = (((s_10 >> ((s_10 >> 28u) + 4u)) ^ s_10) * 277803737u);
    return ((w_5 >> 22u) ^ w_5);
}

float fh21_(vec2 p_6) {
    uvec2 q_10 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_10.y);
    uint _e8 = pcg((q_10.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_11 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_11.z);
    uint _e9 = pcg((q_11.y ^ _e7));
    uint _e11 = pcg((q_11.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_27 = floor(p_8);
    vec2 f_13 = fract(p_8);
    vec2 u_10 = ((f_13 * f_13) * (vec2(3.0) - (2.0 * f_13)));
    float _e10 = fh21_(i_27);
    float _e15 = fh21_((i_27 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_27 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_27 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_10.x), mix(_e22, _e27, u_10.x), u_10.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_28 = floor(p_10);
    vec3 f_14 = fract(p_10);
    vec3 u_11 = ((f_14 * f_14) * (vec3(3.0) - (2.0 * f_14)));
    float _e10 = fh31_(i_28);
    float _e16 = fh31_((i_28 + vec3(1.0, 0.0, 0.0)));
    float a_12 = mix(_e10, _e16, u_11.x);
    float _e24 = fh31_((i_28 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_28 + vec3(1.0, 1.0, 0.0)));
    float b_10 = mix(_e24, _e30, u_11.x);
    float _e38 = fh31_((i_28 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_28 + vec3(1.0, 0.0, 1.0)));
    float c_18 = mix(_e38, _e44, u_11.x);
    float _e52 = fh31_((i_28 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_28 + vec3(1.0, 1.0, 1.0)));
    float d_11 = mix(_e52, _e58, u_11.x);
    return mix(mix(a_12, b_10, u_11.y), mix(c_18, d_11, u_11.y), u_11.z);
}

float ffbm3_(vec3 p_11) {
    float _e1 = fvnoise3_(p_11);
    float _e11 = fvnoise3_(((p_11 * 2.07) + vec3(5.1, 1.3, 7.7)));
    return ((0.62 * _e1) + (0.38 * _e11));
}

vec3 lava_ramp(float x_1) {
    vec3 c_4 = vec3(0.0);
    float h_3 = clamp(x_1, 0.0, 1.0);
    c_4 = mix(vec3(0.02, 0.0, 0.0), vec3(0.7, 0.05, 0.0), smoothstep(0.0, 0.3, h_3));
    vec3 _e15 = c_4;
    c_4 = mix(_e15, vec3(1.0, 0.38, 0.02), smoothstep(0.25, 0.55, h_3));
    vec3 _e24 = c_4;
    c_4 = mix(_e24, vec3(1.0, 0.85, 0.35), smoothstep(0.5, 0.8, h_3));
    vec3 _e33 = c_4;
    c_4 = mix(_e33, vec3(1.0, 1.0, 1.0), smoothstep(0.8, 1.0, h_3));
    vec3 _e42 = c_4;
    return _e42;
}

vec3 gold_ramp(float x_2) {
    vec3 c_5 = vec3(0.0);
    float h_4 = clamp(x_2, 0.0, 1.0);
    c_5 = mix(vec3(0.12, 0.05, 0.0), vec3(0.85, 0.45, 0.05), smoothstep(0.0, 0.3, h_4));
    vec3 _e15 = c_5;
    c_5 = mix(_e15, vec3(1.0, 0.82, 0.3), smoothstep(0.25, 0.6, h_4));
    vec3 _e24 = c_5;
    c_5 = mix(_e24, vec3(1.0, 0.98, 0.9), smoothstep(0.6, 1.0, h_4));
    vec3 _e33 = c_5;
    return _e33;
}

vec3 plasma_ramp(float x_3) {
    vec3 c_6 = vec3(0.0);
    float h_5 = clamp(x_3, 0.0, 1.0);
    c_6 = mix(vec3(0.0), vec3(0.35, 0.08, 0.6), smoothstep(0.05, 0.3, h_5));
    vec3 _e13 = c_6;
    c_6 = mix(_e13, vec3(0.3, 0.6, 2.2), smoothstep(0.25, 0.55, h_5));
    vec3 _e22 = c_6;
    c_6 = mix(_e22, vec3(1.2, 2.0, 3.0), smoothstep(0.5, 0.8, h_5));
    vec3 _e31 = c_6;
    c_6 = mix(_e31, vec3(4.0, 4.0, 4.2), smoothstep(0.8, 1.0, h_5));
    vec3 _e40 = c_6;
    return _e40;
}

float th_is(float i_2) {
    float _e1 = laser();
    return (1.0 - step(0.5, abs((_e1 - i_2))));
}

vec3 pick2_(vec3 a, vec3 b) {
    float _e3 = th_is(0.0);
    float _e6 = th_is(1.0);
    return ((a * _e3) + (b * _e6));
}

vec3 aces(vec3 x_4) {
    return clamp(((x_4 * ((2.51 * x_4) + vec3(0.03))) / ((x_4 * ((2.43 * x_4) + vec3(0.59))) + vec3(0.14))), vec3(0.0), vec3(1.0));
}

vec3 target_pos() {
    vec3 v_1 = vec3(0.0);
    float _e4 = target_x();
    v_1.x = _e4;
    float _e6 = target_y();
    v_1.y = _e6;
    float _e8 = target_z();
    v_1.z = _e8;
    vec3 _e9 = v_1;
    return _e9;
}

vec2 anchor_xz() {
    vec2 v_2 = vec2(0.0);
    float _e4 = anchor_x();
    v_2.x = _e4;
    float _e6 = anchor_z();
    v_2.y = _e6;
    vec2 _e7 = v_2;
    return _e7;
}

vec4 wing_dirs() {
    float _e0 = wing_a();
    float c_19 = cos(_e0);
    float s_11 = sin(_e0);
    return vec4(c_19, s_11, -(s_11), c_19);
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
    float amp_2 = (len * 0.2);
    float _e10 = vnoise(vec2(((u * 4.0) + seed), tq));
    float n1_ = ((_e10 - 0.5) * 2.0);
    float _e23 = vnoise(vec2(((u * 13.0) + (seed * 3.1)), (tq * 1.7)));
    float n2_1 = ((_e23 - 0.5) * 2.0);
    float _e36 = vnoise(vec2(((u * 41.0) + (seed * 5.3)), (tq * 2.3)));
    float n3_ = ((_e36 - 0.5) * 2.0);
    return ((((n1_ * amp_2) + ((n2_1 * amp_2) * 0.38)) + ((n3_ * amp_2) * 0.12)) * smoothstep(0.0, 0.1, u));
}

vec3 bolt_line(vec2 p_13, vec2 a_1, vec2 b_1, float seed_1, float tq_1, float wid) {
    vec2 ab = (b_1 - a_1);
    float len_1 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_1));
    vec2 nrm = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_12 = clamp((dot(ap, dir_1) / len_1), 0.0, 1.0);
    float _e23 = bolt_disp(len_1, u_12, seed_1, tq_1);
    float off_3 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_12 * len_1));
    float d_12 = length(vec2(off_3, along));
    float w_6 = (wid * (1.0 - (0.75 * u_12)));
    float core_1 = exp(-(pow((d_12 / w_6), 2.0)));
    float g = (1.0 / (1.0 + pow((d_12 / (w_6 * 3.0)), 2.0)));
    return vec3(core_1, (g * g), u_12);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_13 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_13 = length((p_14 - (a_2 + (ab_1 * u_13))));
    float ww = (w * (1.0 - (0.65 * u_13)));
    return vec2(exp(-(pow((d_13 / ww), 2.0))), (1.0 / (1.0 + pow((d_13 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_13 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_14 = ((r * cos(a_13)) - (R * 0.5));
    return (exp(-(pow((d_14 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_12 = (d_2 * 140.0);
    vec3 f_15 = (fract(q_12) - vec3(0.5));
    float _e11 = fh31_((floor(q_12) + vec3(seed_2)));
    float star_1 = ((step(0.975, _e11) * exp((-(dot(f_15, f_15)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_2 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star_1) + haze_2);
}

vec3 disk_ramp(float x_5) {
    vec3 c_8 = vec3(0.0);
    float h_6 = clamp(x_5, 0.0, 1.0);
    c_8 = mix(vec3(0.0), vec3(0.7, 0.07, 0.02), smoothstep(0.0, 0.25, h_6));
    vec3 _e13 = c_8;
    c_8 = mix(_e13, vec3(2.4, 0.75, 0.12), smoothstep(0.2, 0.5, h_6));
    vec3 _e22 = c_8;
    c_8 = mix(_e22, vec3(3.4, 2.5, 1.35), smoothstep(0.45, 0.75, h_6));
    vec3 _e31 = c_8;
    c_8 = mix(_e31, vec3(3.2, 3.6, 5.0), smoothstep(0.75, 1.0, h_6));
    vec3 _e40 = c_8;
    return _e40;
}

vec3 bh_scene(vec2 uvs, vec3 dir, float seed_3, float sky_env, float dim) {
    vec4 _e8 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uvs)), 0.0);
    vec3 _e10 = srgb_to_linear(_e8.xyz);
    vec3 c_20 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_20, _e14, (sky_env * 0.94));
    }
    return c_20;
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

vec3 rot_axis(vec3 v_3, vec3 a_3, float ang_1) {
    float c_21 = cos(ang_1);
    float s_12 = sin(ang_1);
    return (((v_3 * c_21) + (cross(a_3, v_3) * s_12)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_21)));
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
    bool local_2 = false;
    bool local_3 = false;
    float sk = sqrt(k);
    vec3 ro = -(c_9);
    vec3 ro_s = (((ro - (u_4 * dot(u_4, ro))) * sk) + ((u_4 * dot(u_4, ro)) / vec3(k)));
    vec3 rd_s = (((rd - (u_4 * dot(u_4, rd))) * sk) + ((u_4 * dot(u_4, rd)) / vec3(k)));
    vec3 _e30 = rot_axis(ro_s, ax, -(ang_2));
    vec3 ro_l = (_e30 / vec3(hs));
    vec3 _e34 = rot_axis(rd_s, ax, -(ang_2));
    vec3 rd_l = (_e34 / vec3(hs));
    vec3 inv = (vec3(1.0) / mix(rd_l, vec3(1e-6), lessThan(abs(rd_l), vec3(1e-6))));
    vec3 ta_1 = ((vec3(-1.0) - ro_l) * inv);
    vec3 tb = ((vec3(1.0) - ro_l) * inv);
    vec3 tlo = min(ta_1, tb);
    vec3 thi = max(ta_1, tb);
    float tn = max(max(tlo.x, tlo.y), tlo.z);
    float tf = min(min(thi.x, thi.y), thi.z);
    if (!((tf < tn))) {
        local_2 = (tn < 0.0);
    } else {
        local_2 = true;
    }
    bool _e74 = local_2;
    if (!(_e74)) {
        local_3 = (length(((rd * tn) - H)) < rs_1);
    } else {
        local_3 = true;
    }
    bool _e83 = local_3;
    if (_e83) {
        return vec4(-1.0);
    }
    return vec4(tn, (ro_l + (rd_l * tn)));
}

vec3 bh_chunk_n(vec3 lp, vec3 u_5, float k_1, vec3 ax_1, float ang_3) {
    vec3 nl = vec3(0.0);
    bool local_4 = false;
    vec3 al = abs(lp);
    nl = vec3(0.0, sign(lp.y), 0.0);
    if ((al.x >= al.y)) {
        local_4 = (al.x >= al.z);
    } else {
        local_4 = false;
    }
    bool _e21 = local_4;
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

Piece debris_piece(int i_3, float ft, float seed_7, vec3 cam, vec3 tgt, vec3 H_1, vec3 n, float rs_2) {
    Piece pc = Piece(vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec4(0.0), 0.0);
    vec3 c_10 = vec3(0.0);
    float alive = 0.0;
    bool local_5 = false;
    float stretch = 0.0;
    bool local_6 = false;
    bool local_7 = false;
    pc.alive = 0.0;
    pc.k = 1.0;
    pc.glow = 0.0;
    pc.u = vec3(0.0, 1.0, 0.0);
    pc.c = vec3(0.0);
    float fi_11 = float(i_3);
    float _e24 = debris_t(fi_11);
    float s_13 = (min(ft, BH_END) - _e24);
    if ((s_13 <= 0.0)) {
        Piece _e30 = pc;
        return _e30;
    }
    float _e31 = debris_angle(fi_11, seed_7);
    float _e32 = debris_r0_(fi_11, seed_7);
    bool _e33 = debris_big(fi_11, seed_7);
    float _e37 = fh21_(vec2(fi_11, (seed_7 + 5.0)));
    float _e41 = fh21_(vec2(fi_11, (seed_7 + 9.0)));
    float T_in = (2.6 + (1.4 * _e41));
    bool flung = (_e37 < 0.28);
    float u_f = (0.5 + (0.2 * _e41));
    float ub = (s_13 / T_in);
    float l0_2 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_2) / _e32) * sqrt(((_e32 + l0_2) / _e32)));
    float u_14 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_14);
    float th = (_e31 - (((3.0 + (3.0 * _e37)) * u_14) * u_14));
    float lift_2 = smoothstep(0.0, 0.45, u_14);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th), 0.0, sin(th)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_14));
    vec3 dp = (H_1 + (((E1_ * cos(th)) + (E2_ * sin(th))) * _e89));
    c_10 = (mix(gp, dp, lift_2) + vec3(0.0, (sin((lift_2 * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_13);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_14, lag_2);
    if (!(!(flung))) {
        local_5 = (ub < u_f);
    } else {
        local_5 = true;
    }
    bool _e171 = local_5;
    stretch = (_e171 ? -(_e163) : 1.0);
    if (flung) {
        local_6 = (ub > u_f);
    } else {
        local_6 = false;
    }
    bool _e179 = local_6;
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
    pc.tide = vec4(_e32, l0_2, u_14, lag_2);
    pc.r = _e89;
    if (flung) {
        local_7 = (ub > u_f);
    } else {
        local_7 = false;
    }
    bool _e253 = local_7;
    pc.glow = ((_e253 ? 0.0 : smoothstep((rsn * 4.0), (rsn * 1.2), _e89)) * float((ft <= BH_END)));
    float _e261 = alive;
    pc.alive = _e261;
    Piece _e262 = pc;
    return _e262;
}

vec3 debris_tex(int kind, vec2 px, bool top, float side_y, float seed_8) {
    bool local_8 = false;
    float _e12 = fh21_((px + vec2((seed_8 * 3.1), (float(kind) * 17.0))));
    float _e18 = fh21_(((px * 1.7) + vec2(5.0, seed_8)));
    switch(kind) {
        case 0: {
            if (!(top)) {
                local_8 = (side_y > 0.8);
            } else {
                local_8 = true;
            }
            bool _e25 = local_8;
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
                float ring_1 = fract((length((px - vec2(7.5))) * 0.35));
                return (mix(vec3(0.68, 0.55, 0.34), vec3(0.5, 0.38, 0.22), step(0.5, ring_1)) * (0.9 + (0.2 * _e12)));
            }
            float _e105 = hash21_(vec2(px.x, seed_8));
            return ((vec3(0.4, 0.31, 0.19) * (0.7 + (0.5 * _e105))) * (0.9 + (0.2 * _e12)));
        }
        default: {
            return ((vec3(0.2, 0.42, 0.13) * (0.5 + (0.8 * _e12))) * (0.6 + (0.4 * step(0.25, _e18))));
        }
    }
}

BhLens bh_lens(vec3 H_2, float rs_l, vec3 rd_1, vec2 uv2_, float scene_len, bool sky, vec3 n_1, vec3 e1_, vec3 e2_, float disk_env, float hot, float seed_9, float time, float sky_env_1, float dim_1) {
    BhLens L = BhLens(false, false, false, vec3(0.0), 0.0, vec3(0.0), 0.0, vec3(0.0), vec3(0.0), 0.0);
    bool local_9 = false;
    bool local_10 = false;
    vec3 pp = vec3(0.0);
    vec3 v_4 = vec3(0.0);
    float travel = 0.0;
    float trans = 1.0;
    vec3 acc = vec3(0.0);
    bool captured = false;
    bool hit = false;
    float rmin = 1000000000.0;
    int i_4 = 0;
    bool local_11 = false;
    bool local_12 = false;
    bool local_13 = false;
    bool local_14 = false;
    vec3 bent = vec3(0.0);
    vec3 far = vec3(0.0);
    bool local_15 = false;
    bool local_16 = false;
    bool local_17 = false;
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
    float tc_1 = dot(H_2, rd_1);
    float b_11 = length((H_2 - (rd_1 * tc_1)));
    float t0_3 = max((tc_1 - infl), 0.0);
    if ((b_11 < infl)) {
        local_9 = ((tc_1 + infl) > 0.0);
    } else {
        local_9 = false;
    }
    bool _e54 = local_9;
    if (_e54) {
        local_10 = (scene_len > t0_3);
    } else {
        local_10 = false;
    }
    bool _e59 = local_10;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_3) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_3;
        vec3 _e69 = pp;
        vec3 _e70 = v_4;
        vec3 hv = cross(_e69, _e70);
        float h2_ = dot(hv, hv);
        bool loop_init = true;
        while(true) {
            if (!loop_init) {
                int _e281 = i_4;
                i_4 = (_e281 + 1);
            }
            loop_init = false;
            int _e86 = i_4;
            if ((_e86 < 96)) {
            } else {
                break;
            }
            {
                vec3 _e89 = pp;
                float r_10 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_10);
                if ((r_10 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_10 > 12.5)) {
                    vec3 _e100 = pp;
                    vec3 _e101 = v_4;
                    local_11 = (dot(_e100, _e101) > 0.0);
                } else {
                    local_11 = false;
                }
                bool _e106 = local_11;
                if (_e106) {
                    break;
                }
                float dt_1 = clamp(((r_10 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev_1 = pp;
                float r2_ = (r_10 * r_10);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_10))) * dt_1)));
                vec3 _e128 = pp;
                vec3 _e129 = v_4;
                pp = (_e128 + (_e129 * dt_1));
                float _e132 = travel;
                travel = (_e132 + (dt_1 * rs_l));
                if (!(sky)) {
                    float _e138 = travel;
                    local_12 = (_e138 > scene_len);
                } else {
                    local_12 = false;
                }
                bool _e141 = local_12;
                if (_e141) {
                    hit = true;
                    break;
                }
                float s0_ = dot(prev_1, n_1);
                vec3 _e144 = pp;
                float s1_ = dot(_e144, n_1);
                if ((disk_env > 0.001)) {
                    local_13 = ((s0_ * s1_) < 0.0);
                } else {
                    local_13 = false;
                }
                bool _e154 = local_13;
                if (_e154) {
                    vec3 _e155 = pp;
                    vec3 x_10 = mix(prev_1, _e155, (s0_ / (s0_ - s1_)));
                    float dr = length(x_10);
                    if ((dr > 2.34)) {
                        local_14 = (dr < DISK_OUT);
                    } else {
                        local_14 = false;
                    }
                    bool _e167 = local_14;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_10, e1_), dot(x_10, e2_));
                        float rot_2 = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_13 = vec2(((dx.x * cos(rot_2)) - (dx.y * sin(rot_2))), ((dx.x * sin(rot_2)) + (dx.y * cos(rot_2))));
                        float _e197 = fbm(((q_13 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_10));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_1 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_1) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_1 * g_1) * g_1), 4.0)) * 1.6));
                        float _e272 = trans;
                        trans = (_e272 * (1.0 - (a_d * 0.92)));
                    }
                }
                float _e278 = trans;
                if ((_e278 < 0.02)) {
                    break;
                }
            }
        }
        float _e286 = rmin;
        float w_7 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_4;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_7));
            vec3 _e298 = pp;
            vec3 _e301 = v_4;
            far = ((H_2 + (_e298 * rs_l)) + (_e301 * 4000.0));
            bool _e306 = hit;
            if (_e306) {
                vec3 _e307 = pp;
                far = (H_2 + (_e307 * rs_l));
            }
            vec3 _e310 = far;
            vec3 _e311 = project_rel(_e310);
            vec2 uvb = mix(uv2_, _e311.xy, w_7);
            if ((_e311.z > 0.0)) {
                local_15 = all(greaterThan(uvb, vec2(0.001)));
            } else {
                local_15 = false;
            }
            bool _e324 = local_15;
            if (_e324) {
                local_16 = all(lessThan(uvb, vec2(0.999)));
            } else {
                local_16 = false;
            }
            bool on = local_16;
            if (!(on)) {
                local_17 = (w_7 < 0.01);
            } else {
                local_17 = true;
            }
            bool _e339 = local_17;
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
        float _e371 = trans;
        L.trans = _e371;
        vec3 _e373 = acc;
        L.acc = _e373;
        float _e375 = rmin;
        L.rmin = _e375;
        vec3 _e377 = pp;
        L.p = (H_2 + (_e377 * rs_l));
        vec3 _e381 = v_4;
        L.v = _e381;
        L.w = w_7;
    }
    BhLens _e383 = L;
    return _e383;
}

uvec3 pcg3d(uvec3 v0_) {
    uvec3 v_5 = uvec3(0u);
    v_5 = ((v0_ * 1664525u) + uvec3(1013904223u));
    uint _e9 = v_5.x;
    uint _e11 = v_5.y;
    uint _e13 = v_5.z;
    v_5.x = (_e9 + (_e11 * _e13));
    uint _e18 = v_5.y;
    uint _e20 = v_5.z;
    uint _e22 = v_5.x;
    v_5.y = (_e18 + (_e20 * _e22));
    uint _e27 = v_5.z;
    uint _e29 = v_5.x;
    uint _e31 = v_5.y;
    v_5.z = (_e27 + (_e29 * _e31));
    uvec3 _e34 = v_5;
    uvec3 _e35 = v_5;
    v_5 = (_e34 ^ (_e35 >> uvec3(16u)));
    uint _e42 = v_5.x;
    uint _e44 = v_5.y;
    uint _e46 = v_5.z;
    v_5.x = (_e42 + (_e44 * _e46));
    uint _e51 = v_5.y;
    uint _e53 = v_5.z;
    uint _e55 = v_5.x;
    v_5.y = (_e51 + (_e53 * _e55));
    uint _e60 = v_5.z;
    uint _e62 = v_5.x;
    uint _e64 = v_5.y;
    v_5.z = (_e60 + (_e62 * _e64));
    uvec3 _e67 = v_5;
    return _e67;
}

vec3 grad3_(vec3 i_5) {
    uvec3 _e3 = pcg3d(uvec3(ivec3(i_5)));
    return ((vec3(_e3) * 4.656613e-10) - vec3(1.0));
}

float gnoise3_(vec3 p_15) {
    vec3 i_29 = floor(p_15);
    vec3 f_16 = (p_15 - i_29);
    vec3 u_15 = (((f_16 * f_16) * f_16) * ((f_16 * ((f_16 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_29);
    float n000_ = dot(_e15, f_16);
    vec3 _e22 = grad3_((i_29 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_16 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_29 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_16 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_29 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_16 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_29 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_16 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_29 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_16 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_29 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_16 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_29 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_16 - vec3(1.0, 1.0, 1.0)));
    float x0_ = mix(mix(n000_, n100_, u_15.x), mix(n010_, n110_, u_15.x), u_15.y);
    float x1_ = mix(mix(n001_, n101_, u_15.x), mix(n011_, n111_, u_15.x), u_15.y);
    return ((mix(x0_, x1_, u_15.z) * 0.75) + 0.5);
}

float gfbm3_(vec3 p_16, int octaves) {
    vec3 q = vec3(0.0);
    float a_4 = 0.5;
    float s = 0.0;
    float w_2 = 0.0;
    int o = 0;
    mat3x3 m_2 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
    q = p_16;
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
            vec3 _e28 = q;
            float _e29 = gnoise3_(_e28);
            s = (_e26 + (_e27 * _e29));
            float _e32 = w_2;
            float _e33 = a_4;
            w_2 = (_e32 + _e33);
            vec3 _e35 = q;
            q = (((m_2 * _e35) * 2.03) + vec3(1.7, 9.2, 5.3));
            float _e44 = a_4;
            a_4 = (_e44 * 0.5);
        }
    }
    float _e50 = s;
    float _e51 = w_2;
    return (_e50 / _e51);
}

vec2 grad2_(vec2 i_6) {
    uvec3 _e5 = pcg3d(uvec3(ivec3(ivec2(i_6), 7)));
    return ((vec2(_e5.xy) * 4.656613e-10) - vec2(1.0));
}

float gnoise2_(vec2 p_17) {
    vec2 i_30 = floor(p_17);
    vec2 f_17 = (p_17 - i_30);
    vec2 u_16 = (((f_17 * f_17) * f_17) * ((f_17 * ((f_17 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_30);
    float a_14 = dot(_e15, f_17);
    vec2 _e21 = grad2_((i_30 + vec2(1.0, 0.0)));
    float b_12 = dot(_e21, (f_17 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_30 + vec2(0.0, 1.0)));
    float c_22 = dot(_e31, (f_17 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_30 + vec2(1.0, 1.0)));
    float d_15 = dot(_e41, (f_17 - vec2(1.0, 1.0)));
    return ((mix(mix(a_14, b_12, u_16.x), mix(c_22, d_15, u_16.x), u_16.y) * 0.9) + 0.5);
}

float gfbm2_(vec2 p_18) {
    mat2x2 m_3 = mat2x2(vec2(0.8, 0.6), vec2(-0.6, 0.8));
    vec2 q1_1 = (((m_3 * p_18) * 2.03) + vec2(1.7, 9.2));
    vec2 q2_1 = (((m_3 * q1_1) * 2.01) + vec2(5.3, 2.8));
    float _e22 = gnoise2_(p_18);
    float _e25 = gnoise2_(q1_1);
    float _e29 = gnoise2_(q2_1);
    return ((((0.5 * _e22) + (0.25 * _e25)) + (0.125 * _e29)) / 0.875);
}

float ign(vec2 px_1) {
    return fract((52.982918 * fract(dot(px_1, vec2(0.06711056, 0.00583715)))));
}

float mh(uint i_7, uint seed_10, uint k_2) {
    uint _e3 = pcg(k_2);
    uint _e5 = pcg((seed_10 ^ _e3));
    uint _e7 = pcg((i_7 ^ _e5));
    return (float(_e7) * 2.3283064e-10);
}

vec3 met_where(float fi_4, float seed_11) {
    uint i_31 = uint(fi_4);
    uint s_14 = uint(seed_11);
    float _e5 = mh(i_31, s_14, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_31, s_14, 6u);
        uint c_23 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_23, s_14, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_23, s_14, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_31, s_14, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_31, s_14, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_23, s_14, 3u);
        float _e54 = mh(i_31, s_14, 9u);
        return vec3(pos, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_31, s_14, 1u);
    float a_15 = (_e60 * TAU);
    float _e65 = mh(i_31, s_14, 2u);
    float r_11 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_31, s_14, 3u);
    return vec3((cos(a_15) * r_11), (sin(a_15) * r_11), (2.5 + (9.5 * _e75)));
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
    float e_1 = (elev + (((_e20 - 0.5) * 0.3) * spread));
    return vec3((cos(e_1) * cos(phi)), sin(e_1), (cos(e_1) * sin(phi)));
}

vec3 ray_seg(vec3 rd_2, vec3 a_5, vec3 b_3) {
    float s_1 = 0.0;
    vec3 ab_2 = (b_3 - a_5);
    float l2_1 = max(dot(ab_2, ab_2), 1e-6);
    float rab = dot(rd_2, ab_2);
    float den = (l2_1 - (rab * rab));
    s_1 = clamp(((den > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_9 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_9) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_9) - (a_5 + (ab_2 * _e37)))), t_9, _e42);
}

float ms_sweep(float t_1) {
    float s_15 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_15 * s_15) * (3.0 - (2.0 * s_15)));
}

float ms_when(float u_6) {
    return (MS_SWEEP0_ + (9.0 * (0.5 - sin((asin((1.0 - (2.0 * clamp(u_6, 0.0, 1.0)))) / 3.0)))));
}

vec2 ms_axis() {
    float _e0 = wing_a();
    return -(vec2(cos(_e0), sin(_e0)));
}

float ms_stop(int style) {
    return ((style == 0) ? MS_SNAP : ((style == 1) ? MS_IN : MS_WARP));
}

MsFrame ms_frame(MsFrame base, float t_2, int mode, int style_1) {
    MsFrame f = MsFrame(vec2(0.0), vec2(0.0), vec2(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    float far_1 = 0.0;
    f = base;
    bool up_1 = (mode == 4);
    float td = (t_2 - MS_LEAVE);
    if ((td > 0.0)) {
        float u_17 = (td / MS_OUT);
        float lead_1 = (((MS_FAR * u_17) * u_17) * u_17);
        float lag_3 = (MS_FAR * pow(u_17, 4.5));
        if (up_1) {
            float _e23 = f.y0_;
            f.y0_ = (_e23 + lag_3);
            f.sy = (1.0 + ((lead_1 - lag_3) / MS_TOP));
        } else {
            f.shift = lag_3;
            f.px = -560.0;
            f.sx = (1.0 + ((lead_1 - lag_3) / 1120.0));
        }
        MsFrame _e40 = f;
        return _e40;
    }
    float ta_2 = max((t_2 - MS_ARRIVE), 0.0);
    far_1 = (MS_COAST * exp((-(ta_2) / 1.3)));
    if ((style_1 == 2)) {
        float s_16 = (1.0 + (70.0 * exp((-(ta_2) * 13.0))));
        if (up_1) {
            f.sy = s_16;
        } else {
            f.sx = s_16;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_16 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_18 = clamp((ta_2 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_18), 4.0)));
            float s_17 = max((1.0 - pow((1.0 - u_18), 2.2)), 0.002);
            f.sx = s_17;
            f.sz = s_17;
            f.sy = s_17;
        } else {
            float _e99 = far_1;
            far_1 = (_e99 + (MS_FAR * pow((1.0 - clamp((ta_2 / MS_SNAP), 0.0, 1.0)), 5.0)));
        }
    }
    if (up_1) {
        float _e112 = f.y0_;
        float _e113 = far_1;
        f.y0_ = (_e112 + _e113);
    } else {
        float _e116 = far_1;
        f.shift = -(_e116);
    }
    MsFrame _e118 = f;
    return _e118;
}

bool ms_here(float t_3) {
    bool local_18 = false;
    if ((t_3 >= MS_ARRIVE)) {
        local_18 = (t_3 < 23.3);
    } else {
        local_18 = false;
    }
    bool _e8 = local_18;
    return _e8;
}

vec2 ms_local(MsFrame f_1, vec2 p_19) {
    vec2 r_12 = (p_19 - f_1.c);
    return vec2(((((dot(r_12, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_12, f_1.sd) / f_1.sz));
}

vec2 ms_world(MsFrame f_2, vec2 q_1) {
    return ((f_2.c + (f_2.ax * ((f_2.shift + f_2.px) + ((q_1.x - f_2.px) * f_2.sx)))) + (f_2.sd * (q_1.y * f_2.sz)));
}

float ms_sponson(float x_6) {
    return (32.0 * (step(abs((x_6 + 150.0)), 70.0) + step(abs((x_6 - 130.0)), 70.0)));
}

float ms_half_w(float x_7) {
    float _e2 = ms_sponson(x_7);
    return min((MS_HW + _e2), (MS_HW - ((180.0 * (x_7 - 340.0)) / MS_TAPER)));
}

float ms_outline(vec2 q_2, float inset) {
    float d_3 = 0.0;
    vec2 a_16 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_16.x - MS_HL) + inset), (((a_16.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_16.x + a_16.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_16.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
}

float ms_hangar(vec2 q_3) {
    return max((abs((q_3.x - -290.0)) - 90.0), (abs((q_3.y - 0.0)) - 100.0));
}

float ms_tier(vec2 q_4, int k_3) {
    float d_4 = 0.0;
    if ((k_3 == 0)) {
        float _e9 = ms_outline(q_4, 30.0);
        float ridge = max((abs(q_4.y) - 70.0), _e9);
        float _e20 = ms_outline(q_4, 42.0);
        float engines = max(max((abs(q_4.y) - 170.0), (q_4.x + 430.0)), _e20);
        float _e23 = ms_hangar(q_4);
        return max(min(ridge, engines), -(_e23));
    }
    if ((k_3 == 1)) {
        float _e29 = ms_outline(q_4, 40.0);
        d_4 = _e29;
        float cell = floor((q_4.x / 140.0));
        float bay = max((abs((q_4.x - ((cell + 0.5) * 140.0))) - 36.0), (176.0 - abs(q_4.y)));
        float _e49 = d_4;
        float _e58 = fh21_(vec2(cell, ((sign(q_4.y) * 3.0) + 11.0)));
        d_4 = max(_e49, ((_e58 > 0.35) ? -(bay) : -1000000000.0));
        float trench = max((abs((abs(q_4.y) - 119.0)) - 7.0), (abs((q_4.x + 60.0)) - 360.0));
        float _e78 = d_4;
        float _e81 = ms_hangar(q_4);
        return max(max(_e78, -(trench)), -(_e81));
    }
    float _e93 = fh21_(vec2(floor((q_4.x / 100.0)), (sign(q_4.y) + 3.0)));
    float step_in = (step(0.5, _e93) * step(abs(q_4.x), 500.0));
    float _e102 = ms_outline(q_4, 0.0);
    return (_e102 + (8.0 * step_in));
}

float ms_eye(vec2 q_5) {
    return (length((q_5 - vec2(70.0, 0.0))) - MS_EYE_R);
}

float ms_tier_h(int k_4) {
    return ((k_4 < 2) ? ((k_4 == 0) ? 0.0 : MS_TIER_B) : ((k_4 == 2) ? MS_TIER_C : MS_TOP));
}

MsHit ms_recess(MsFrame f_3, vec3 cam_1, vec3 rd_3, float t_lo, float up, int which) {
    MsHit hit_1 = MsHit(0.0, vec2(0.0), 0.0, 0);
    float a_6 = 0.0;
    float b_4 = 0.0;
    int i_8 = 0;
    float t_c = (((f_3.y0_ + (up * f_3.sy)) - cam_1.y) / rd_3.y);
    vec2 _e19 = ms_local(f_3, (cam_1.xz + (rd_3.xz * t_c)));
    float _e20 = ms_hangar(_e19);
    float _e21 = ms_eye(_e19);
    if ((((which == 0) ? _e21 : _e20) < 0.0)) {
        hit_1.t = t_c;
        hit_1.q = _e19;
        hit_1.h = up;
        hit_1.kind = ((which == 0) ? 4 : 6);
        MsHit _e36 = hit_1;
        return _e36;
    }
    a_6 = t_lo;
    b_4 = t_c;
    bool loop_init_2 = true;
    while(true) {
        if (!loop_init_2) {
            int _e61 = i_8;
            i_8 = (_e61 + 1);
        }
        loop_init_2 = false;
        int _e41 = i_8;
        if ((_e41 < 5)) {
        } else {
            break;
        }
        {
            float _e44 = a_6;
            float _e45 = b_4;
            float m_4 = (0.5 * (_e44 + _e45));
            vec2 _e53 = ms_local(f_3, (cam_1.xz + (rd_3.xz * m_4)));
            float _e54 = ms_hangar(_e53);
            float _e55 = ms_eye(_e53);
            if ((((which == 0) ? _e55 : _e54) < 0.0)) {
                a_6 = m_4;
            } else {
                b_4 = m_4;
            }
        }
    }
    float _e65 = b_4;
    hit_1.t = _e65;
    float _e69 = b_4;
    vec2 _e72 = ms_local(f_3, (cam_1.xz + (rd_3.xz * _e69)));
    hit_1.q = _e72;
    float _e76 = b_4;
    hit_1.h = (((cam_1.y + (rd_3.y * _e76)) - f_3.y0_) / f_3.sy);
    hit_1.kind = ((which == 0) ? 5 : 7);
    MsHit _e89 = hit_1;
    return _e89;
}

MsHit ms_trace(MsFrame f_4, vec3 cam_2, vec3 rd_4) {
    MsHit hit_2 = MsHit(0.0, vec2(0.0), 0.0, 0);
    bool local_19 = false;
    int k_5 = 0;
    bool local_20 = false;
    bool local_21 = false;
    bool local_22 = false;
    float a_7 = 0.0;
    float b_5 = 0.0;
    int i_9 = 0;
    hit_2.t = 1000000000.0;
    hit_2.q = vec2(0.0);
    hit_2.h = 0.0;
    hit_2.kind = -1;
    if (!((rd_4.y < 0.001))) {
        local_19 = (cam_2.y > f_4.y0_);
    } else {
        local_19 = true;
    }
    bool _e23 = local_19;
    if (_e23) {
        MsHit _e24 = hit_2;
        return _e24;
    }
    vec2 pa_1 = (cam_2.xz + (rd_4.xz * ((f_4.y0_ - cam_2.y) / rd_4.y)));
    vec2 pb_1 = (cam_2.xz + (rd_4.xz * (((f_4.y0_ + (MS_TOP * f_4.sy)) - cam_2.y) / rd_4.y)));
    vec2 ab_3 = (pb_1 - pa_1);
    vec2 _e50 = ms_world(f_4, vec2(0.0));
    float u_19 = clamp((dot((_e50 - pa_1), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa_1 + (ab_3 * u_19)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
        MsHit _e68 = hit_2;
        return _e68;
    }
    bool loop_init_3 = true;
    while(true) {
        if (!loop_init_3) {
            int _e202 = k_5;
            k_5 = (_e202 + 1);
        }
        loop_init_3 = false;
        int _e71 = k_5;
        if ((_e71 < 3)) {
        } else {
            break;
        }
        {
            int _e75 = k_5;
            float _e76 = ms_tier_h(_e75);
            float t_lo_1 = (((f_4.y0_ + (_e76 * f_4.sy)) - cam_2.y) / rd_4.y);
            int _e85 = k_5;
            float _e88 = ms_tier_h((_e85 + 1));
            float t_hi = (((f_4.y0_ + (_e88 * f_4.sy)) - cam_2.y) / rd_4.y);
            vec2 _e100 = ms_local(f_4, (cam_2.xz + (rd_4.xz * t_lo_1)));
            int _e101 = k_5;
            if ((_e101 == 1)) {
                float _e106 = ms_hangar(_e100);
                local_20 = (_e106 < 0.0);
            } else {
                local_20 = false;
            }
            bool _e110 = local_20;
            if (_e110) {
                float _e114 = ms_outline(_e100, 40.0);
                local_21 = (_e114 < 0.0);
            } else {
                local_21 = false;
            }
            bool _e118 = local_21;
            if (_e118) {
                MsHit _e121 = ms_recess(f_4, cam_2, rd_4, t_lo_1, MS_HANGAR_UP, 1);
                return _e121;
            }
            int _e122 = k_5;
            float _e123 = ms_tier(_e100, _e122);
            if ((_e123 < 0.0)) {
                int _e126 = k_5;
                if ((_e126 == 0)) {
                    float _e131 = ms_eye(_e100);
                    local_22 = (_e131 < 0.0);
                } else {
                    local_22 = false;
                }
                bool _e135 = local_22;
                if (_e135) {
                    MsHit _e138 = ms_recess(f_4, cam_2, rd_4, t_lo_1, MS_EYE_UP, 0);
                    return _e138;
                }
                hit_2.t = t_lo_1;
                hit_2.q = _e100;
                int _e142 = k_5;
                float _e143 = ms_tier_h(_e142);
                hit_2.h = _e143;
                int _e145 = k_5;
                hit_2.kind = _e145;
                MsHit _e146 = hit_2;
                return _e146;
            }
            vec2 _e151 = ms_local(f_4, (cam_2.xz + (rd_4.xz * t_hi)));
            int _e152 = k_5;
            float _e153 = ms_tier(_e151, _e152);
            if ((_e153 < 0.0)) {
                a_7 = t_lo_1;
                b_5 = t_hi;
                i_9 = 0;
                bool loop_init_4 = true;
                while(true) {
                    if (!loop_init_4) {
                        int _e177 = i_9;
                        i_9 = (_e177 + 1);
                    }
                    loop_init_4 = false;
                    int _e160 = i_9;
                    if ((_e160 < 5)) {
                    } else {
                        break;
                    }
                    {
                        float _e163 = a_7;
                        float _e164 = b_5;
                        float m_5 = (0.5 * (_e163 + _e164));
                        vec2 _e172 = ms_local(f_4, (cam_2.xz + (rd_4.xz * m_5)));
                        int _e173 = k_5;
                        float _e174 = ms_tier(_e172, _e173);
                        if ((_e174 < 0.0)) {
                            b_5 = m_5;
                        } else {
                            a_7 = m_5;
                        }
                    }
                }
                float _e181 = b_5;
                hit_2.t = _e181;
                float _e185 = b_5;
                vec2 _e188 = ms_local(f_4, (cam_2.xz + (rd_4.xz * _e185)));
                hit_2.q = _e188;
                float _e192 = b_5;
                hit_2.h = (((cam_2.y + (rd_4.y * _e192)) - f_4.y0_) / f_4.sy);
                hit_2.kind = 3;
                MsHit _e201 = hit_2;
                return _e201;
            }
        }
    }
    MsHit _e205 = hit_2;
    return _e205;
}

vec4 ms_plates(vec2 q_6, float fp) {
    float _e10 = fh21_((floor((q_6 / vec2(48.0))) + vec2(17.0, 3.0)));
    vec2 size = vec2(((_e10 > 0.45) ? 24.0 : 48.0), ((_e10 > 0.75) ? 24.0 : 48.0));
    vec2 c_24 = floor((q_6 / size));
    vec2 fr = (q_6 - (c_24 * size));
    float e_2 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_2)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_24 * vec2(1.0, 1.7)) + (size * 0.37)));
    return vec4(seam, _e59, size);
}

float ms_line(float d_5, float w_3, float fp_1) {
    float ww_1 = max(w_3, fp_1);
    return (exp(-(pow((d_5 / ww_1), 2.0))) * (w_3 / ww_1));
}

vec3 ms_env(vec3 r_4, vec3 haze, vec3 sun, float day) {
    float _e4 = luminance(haze);
    vec3 grey = mix(haze, vec3(_e4), 0.65);
    vec3 ground_1 = ((vec3(0.16, 0.17, 0.13) * (0.08 + (0.92 * day))) * mix(0.35, 1.0, smoothstep(-0.75, -0.3, r_4.y)));
    vec3 e_3 = mix(ground_1, (grey * 1.1), smoothstep(-0.28, 0.0, r_4.y));
    vec3 glare = (((vec3(1.0, 0.88, 0.7) * pow(max(dot(r_4, normalize(vec3(sun.x, -(abs(sun.y)), sun.z))), 0.0), 24.0)) * 1.1) * day);
    return (mix(e_3, (grey * 0.9), smoothstep(0.0, 0.5, r_4.y)) + glare);
}

vec3 ms_hull(MsHit h, MsFrame f_5, vec3 rd_5, float time_1, float lit, float chase_on, float core, float beam, vec3 focus, vec3 haze_1, float day_1, vec3 sun_1, float boost, float wake, float eng) {
    bool local_23 = false;
    bool local_24 = false;
    float tone = 1.0;
    float rough = 0.35;
    vec3 nl_1 = vec3(0.0, -1.0, 0.0);
    vec3 emit = vec3(0.0);
    bool local_25 = false;
    bool local_26 = false;
    bool local_27 = false;
    bool local_28 = false;
    bool local_29 = false;
    bool local_30 = false;
    bool local_31 = false;
    float s_2 = 0.0;
    bool local_32 = false;
    vec2 n2_ = vec2(0.0);
    bool local_33 = false;
    bool local_34 = false;
    bool local_35 = false;
    bool local_36 = false;
    vec3 c_11 = vec3(0.0);
    vec2 q_14 = h.q;
    float _e20 = _group_0_binding_4_fs.projection[1][1];
    float _e24 = _group_0_binding_4_fs.resolution.y;
    float pix = (2.0 / (_e20 * _e24));
    if (!((h.kind == 3))) {
        local_23 = (h.kind == 5);
    } else {
        local_23 = true;
    }
    bool _e38 = local_23;
    if (!(_e38)) {
        local_24 = (h.kind == 7);
    } else {
        local_24 = true;
    }
    bool wall = local_24;
    float fp_2 = ((h.t * pix) / (wall ? 0.6 : max(rd_5.y, 0.12)));
    vec3 X_2 = (rd_5 * h.t);
    vec3 green = vec3(0.12, 1.5, 0.3);
    float _e78 = fh21_((floor((q_14 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_14.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_14.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_2 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_14, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_14 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_14 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_14 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_14.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_14.x * 0.015), (q_14.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_14 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_14 / _e123.zw))))) {
                float _e277 = tone;
                tone = (_e277 * 0.3);
            } else {
                vec2 gd = (abs((fract((qd / vec2(3.0))) - vec2(0.5))) * 3.0);
                float _e290 = tone;
                tone = (_e290 * mix(0.45, 0.7, clamp((min(gd.x, gd.y) / max(fp_2, 0.4)), 0.0, 1.0)));
                rough = 0.8;
            }
        } else {
            if ((_e123.y > 0.6)) {
                local_25 = (_e123.y < 0.7);
            } else {
                local_25 = false;
            }
            bool _e312 = local_25;
            if (_e312) {
                float _e313 = tone;
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_14.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_14.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_14.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_26 = (abs(q_14.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_14.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_14 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_14.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_14.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_14.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc = floor((q_14 / vec2(16.0)));
            float _e490 = fh21_((sc + vec2(5.0, 83.0)));
            vec2 dv = (q_14 - ((sc + vec2(0.5)) * 16.0));
            float dd = length(dv);
            if ((_e490 > 0.45)) {
                local_29 = (dd < 5.0);
            } else {
                local_29 = false;
            }
            bool _e505 = local_29;
            if (_e505) {
                nl_1 = normalize(vec3((dv.x / 5.0), -(sqrt(max((1.0 - ((dd * dd) / 25.0)), 0.05))), (dv.y / 5.0)));
                tone = 1.3;
                rough = 0.1;
                vec3 _e525 = emit;
                float _e531 = ms_line(dd, 0.6, fp_2);
                emit = (_e525 + (((vec3(0.4, 2.6, 0.5) * _e531) * step(0.75, _e490)) * step(0.6, fract(((time_1 * 0.7) + (_e490 * 9.0))))));
            } else {
                if ((_e490 > 0.3)) {
                    local_30 = (dd < 6.0);
                } else {
                    local_30 = false;
                }
                bool _e553 = local_30;
                if (_e553) {
                    float _e554 = tone;
                    tone = (_e554 * (0.4 + (0.6 * smoothstep(0.5, 1.0, (abs((fract((dd / 2.0)) - 0.5)) * 2.0)))));
                }
            }
        }
        if ((h.h >= MS_TOP)) {
            float _e576 = nl_1.y;
            nl_1.y = -(_e576);
        }
        float _e579 = ms_tier(q_14, h.kind);
        float edge_1 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_14);
            local_31 = (_e592 < 2.0);
        } else {
            local_31 = false;
        }
        bool _e596 = local_31;
        float bevel = ((1.0 - smoothstep(0.0, (2.5 + fp_2), edge_1)) * (_e596 ? 0.0 : 1.0));
        float _e601 = tone;
        tone = (_e601 + (1.2 * bevel));
        float _e605 = rough;
        rough = mix(_e605, 0.1, bevel);
        float _e620 = ms_line((abs((fract(((q_14.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_14.x / 120.0) + 0.5)), (floor((q_14.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_14.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_14, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_2));
        if ((h.kind > 0)) {
            float row = floor((q_14.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_14.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_14.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_16 = length((q_14 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_16, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_14.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_17 = length((q_14 - vec2(lx, (sign(q_14.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc_2 = ((q_14.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_17, 1.3, fp_2);
            emit = (_e787 + (((mix(rc_2, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_4 = (q_14 - vec2(70.0, 0.0));
            float re = length(e_4);
            float ae = atan(e_4.y, e_4.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_4 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
            float ribs = smoothstep(0.2, 0.6, (abs((fract(((ae / 1.0471976) * 4.0)) - 0.5)) * 2.0));
            tone = (0.45 + (0.4 * ribs));
            rough = 0.5;
            vec3 hot_1 = mix(vec3(0.15, 1.8, 0.35), vec3(3.5, 5.0, 3.6), core);
            vec3 _e854 = emit;
            emit = (_e854 + (hot_1 * (((1.0 - smoothstep(5.0, (5.0 + fp_2), de)) * (((0.3 * on_1) + (7.0 * core)) + (6.0 * beam))) + (exp((-(de) / 6.0)) * ((0.2 * on_1) + (2.5 * core))))));
            vec3 _e883 = emit;
            emit = (_e883 + ((vec3(4.5, 6.0, 4.5) * (1.0 - smoothstep(9.0, (9.0 + fp_2), re))) * (((0.2 * on_1) + (10.0 * core)) + (10.0 * beam))));
            vec3 _e905 = emit;
            float _e909 = ms_line((re - 18.0), 0.6, fp_2);
            float _e913 = ms_line((re - 42.0), 0.8, fp_2);
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_2));
        } else {
            if ((h.kind == 6)) {
                vec2 hq = (q_14 - vec2(-290.0, 0.0));
                float _e937 = ms_line((abs((fract(((hq.y / 16.0) + 0.5)) - 0.5)) * 16.0), 1.2, fp_2);
                float docked = max(((abs((fract((hq.x / 30.0)) - 0.5)) * 30.0) - 9.0), ((abs((fract((hq.y / 16.0)) - 0.5)) * 16.0) - 4.0));
                float _e965 = fh21_(floor((hq / vec2(30.0))));
                tone = (0.35 * (0.8 + (0.4 * _e965)));
                rough = 0.7;
                vec3 inner = ((vec3(0.8, 1.6, 0.9) * (0.25 + (1.2 * _e937))) * on_1);
                vec3 _e983 = emit;
                emit = (_e983 + (inner * ((docked < 0.0) ? 0.1 : 1.0)));
            } else {
                if ((h.kind == 3)) {
                    int k_13 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_14 + vec2(1.0, 0.0)), k_13);
                    float _e1017 = ms_tier((q_14 - vec2(1.0, 0.0)), k_13);
                    float _e1023 = ms_tier((q_14 + vec2(0.0, 1.0)), k_13);
                    float _e1028 = ms_tier((q_14 - vec2(0.0, 1.0)), k_13);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_14);
                    } else {
                        vec2 hq_1 = (q_14 - vec2(-290.0, 0.0));
                        n2_ = (((abs(hq_1.x) - 90.0) > (abs(hq_1.y) - 100.0)) ? vec2(-(sign(hq_1.x)), 0.0) : vec2(0.0, -(sign(hq_1.y))));
                    }
                }
                vec2 _e1062 = n2_;
                vec2 _e1063 = n2_;
                n2_ = (_e1062 / vec2(max(length(_e1063), 0.0001)));
                float _e1070 = n2_.x;
                float _e1072 = n2_.y;
                nl_1 = vec3(_e1070, 0.0, _e1072);
                float _e1076 = n2_.y;
                float _e1079 = n2_.x;
                float u_20 = ((h.kind == 5) ? (atan(q_14.y, (q_14.x - MS_EM_X)) * MS_EYE_R) : dot(q_14, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_2 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_2));
                float _e1125 = fh21_(vec2(floor((u_20 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_20 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_20 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_20 / 3.5)) - 0.5)), 0.3));
                vec3 _e1173 = emit;
                emit = (_e1173 + (((((vec3(0.45, 1.5, 0.5) * win) * clamp((1.6 - (fp_2 / 2.5)), 0.0, 1.0)) * boost) * on_1) * ((h.kind == 7) ? 2.0 : 1.0)));
                vec3 _e1195 = emit;
                float _e1200 = ms_line((MS_TOP - h.h), 0.8, fp_2);
                emit = (_e1195 + (((green * _e1200) * glow_2) * ((h.kind == 3) ? 1.0 : 0.0)));
                if ((h.kind == 3)) {
                    float _e1217 = n2_.x;
                    local_33 = (_e1217 > 0.8);
                } else {
                    local_33 = false;
                }
                bool _e1221 = local_33;
                if (_e1221) {
                    local_34 = (q_14.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_14.y / 14.0)) - 0.5)) * 14.0);
                    float _e1238 = tone;
                    tone = (_e1238 * mix(1.0, (0.5 + (0.6 * smoothstep(1.0, 3.0, rib))), clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0)));
                    vec3 _e1254 = emit;
                    float _e1260 = ms_line(abs((h.h - 75.0)), 1.2, fp_2);
                    emit = (_e1254 + (((green * _e1260) * (0.4 + glow_2)) * 1.5));
                }
                if ((h.kind == 3)) {
                    float _e1274 = n2_.x;
                    local_35 = (_e1274 < -0.8);
                } else {
                    local_35 = false;
                }
                bool _e1278 = local_35;
                if (_e1278) {
                    bool big = (h.h > MS_TIER_C);
                    float pitch = (big ? 90.0 : 50.0);
                    float r_13 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_14.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_18 = length(vec2((q_14.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_36 = (d_18 < (r_13 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_18, r_13)));
                        float _e1323 = ms_line((d_18 - r_13), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_13 * 0.2), r_13, d_18)) * 1.2));
                        vec3 _e1334 = emit;
                        emit = (_e1334 + ((mix(vec3(0.2, 1.8, 0.4), vec3(3.0, 5.0, 3.2), clamp((eng - 1.0), 0.0, 1.0)) * bell) * eng));
                    }
                }
            }
        }
    }
    float _e1357 = nl_1.x;
    float _e1360 = nl_1.y;
    float _e1372 = nl_1.z;
    vec3 n_6 = normalize((((vec3(f_5.ax.x, 0.0, f_5.ax.y) * _e1357) + vec3(0.0, _e1360, 0.0)) + (vec3(f_5.sd.x, 0.0, f_5.sd.y) * _e1372)));
    vec3 r_14 = reflect(rd_5, n_6);
    float cosv = max(dot(-(rd_5), n_6), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_14, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_14, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_6, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_6, sun_1), 0.0)));
    vec3 lf = (X_2 - focus);
    vec3 _e1459 = c_11;
    vec3 _e1464 = ship_tint(vec3(0.4, 2.0, 0.6));
    c_11 = (_e1459 + (((((metal * _e1464) * ((core * 0.8) + (beam * 1.6))) * 4000.0) / vec3((dot(lf, lf) + 2500.0))) * 0.3));
    float hz = (1.0 - exp((-(h.t) / 3000.0)));
    vec3 _e1489 = c_11;
    vec3 _e1495 = emit;
    vec3 _e1496 = ship_tint(_e1495);
    return (mix(_e1489, (haze_1 * 0.6), (hz * 0.35)) + (_e1496 * exp((-(h.t) / 3000.0))));
}

vec2 ms_air(vec2 uv_3, vec3 cam_3, vec3 p0_, bool sky0_, float stir, float tr, float wake_1, MsFrame base_1, MsFrame f_6, float time_2, float seed_16, float k_6) {
    vec2 off = vec2(0.0);
    bool local_37 = false;
    bool local_38 = false;
    bool local_39 = false;
    bool local_40 = false;
    bool local_41 = false;
    bool local_42 = false;
    bool local_43 = false;
    bool local_44 = false;
    bool local_45 = false;
    if ((stir > 0.001)) {
        local_37 = !(sky0_);
    } else {
        local_37 = false;
    }
    bool _e21 = local_37;
    if (_e21) {
        local_38 = (abs(((p0_.y - CLOUD_Y) - 2.0)) < 6.0);
    } else {
        local_38 = false;
    }
    bool _e33 = local_38;
    if (_e33) {
        float _e41 = gnoise2_(((p0_.xz * 0.012) + vec2((time_2 * 0.35), seed_16)));
        float _e50 = gnoise2_(((p0_.xz * 0.012) + vec2(7.0, (time_2 * 0.3))));
        vec2 sw = (vec2(_e41, _e50) - vec2(0.5));
        vec2 _e55 = off;
        off = (_e55 + ((((sw * 0.014) * stir) * stir) * k_6));
    }
    vec3 _e63 = world_offset(uv_3, RAY_DEPTH);
    vec3 rd0_ = normalize(_e63);
    if ((tr > 0.0)) {
        local_39 = (tr < 6.0);
    } else {
        local_39 = false;
    }
    bool _e72 = local_39;
    if (_e72) {
        local_40 = (abs(rd0_.y) > 0.001);
    } else {
        local_40 = false;
    }
    bool _e80 = local_40;
    if (_e80) {
        float t_cl = ((CLOUD_Y - cam_3.y) / rd0_.y);
        if ((t_cl > 0.0)) {
            if (!(sky0_)) {
                local_42 = (t_cl < (length((p0_ - cam_3)) + 40.0));
            } else {
                local_42 = true;
            }
            bool _e99 = local_42;
            local_41 = _e99;
        } else {
            local_41 = false;
        }
        bool _e101 = local_41;
        if (_e101) {
            float rr = length(((cam_3.xz + (rd0_.xz * t_cl)) - base_1.c));
            float ripple = (exp(-(pow(((rr - (tr * 650.0)) / (40.0 + (tr * 15.0))), 2.0))) * exp((-(tr) * 0.8)));
            vec3 _e133 = project_rel((vec3(base_1.c.x, CLOUD_Y, base_1.c.y) - cam_3));
            vec2 rdir = (uv_3 - _e133.xy);
            vec2 _e136 = off;
            off = (_e136 + (((((rdir / vec2(max(length(rdir), 0.0001))) * ripple) * 0.012) * _e133.z) * k_6));
        }
    }
    if ((wake_1 > 0.0)) {
        local_43 = (wake_1 < 1.2);
    } else {
        local_43 = false;
    }
    bool _e156 = local_43;
    if (_e156) {
        local_44 = (rd0_.y > 0.001);
    } else {
        local_44 = false;
    }
    bool _e163 = local_44;
    if (_e163) {
        local_45 = (cam_3.y < base_1.y0_);
    } else {
        local_45 = false;
    }
    bool _e170 = local_45;
    if (_e170) {
        vec2 _e182 = ms_local(f_6, (cam_3.xz + (rd0_.xz * (((base_1.y0_ + 20.0) - cam_3.y) / rd0_.y))));
        float _e184 = ms_tier(_e182, 2);
        float m_6 = (exp(-(pow((_e184 / 18.0), 2.0))) * (1.0 - (wake_1 / 1.2)));
        if ((m_6 > 0.01)) {
            float _e207 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(0.0, (time_2 * 6.0))));
            float _e217 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(17.0, (time_2 * 5.0))));
            vec2 hw = (vec2(_e207, _e217) - vec2(0.5));
            vec2 _e222 = off;
            off = (_e222 + (((hw * 0.006) * m_6) * k_6));
        }
    }
    vec2 _e228 = off;
    return _e228;
}

vec3 ms_arrival_fx(MsFrame f_7, MsFrame base_2, vec3 cam_4, vec3 rd_6, bool sky_1, float scene_len_1, float ta, int mode_1, int style_2, bool blurring, bool present, float k_7) {
    vec3 add = vec3(0.0);
    bool local_46 = false;
    bool local_47 = false;
    bool local_48 = false;
    bool local_49 = false;
    bool local_50 = false;
    bool local_51 = false;
    bool local_52 = false;
    bool local_53 = false;
    int j = 0;
    bool local_54 = false;
    if ((style_2 == 1)) {
        local_46 = (ta >= 0.0);
    } else {
        local_46 = false;
    }
    bool _e22 = local_46;
    if (_e22) {
        local_47 = (ta < MS_IN);
    } else {
        local_47 = false;
    }
    bool _e28 = local_47;
    if (_e28) {
        vec2 _e31 = ms_world(f_7, vec2(0.0));
        vec2 _e40 = ms_world(f_7, vec2(0.0));
        vec3 pc_1 = (vec3(_e31.x, (f_7.y0_ + (40.0 * f_7.sy)), _e40.y) - cam_4);
        float tp = dot(pc_1, rd_6);
        if ((tp > 0.0)) {
            if (!(sky_1)) {
                local_49 = (tp < scene_len_1);
            } else {
                local_49 = true;
            }
            bool _e54 = local_49;
            local_48 = _e54;
        } else {
            local_48 = false;
        }
        bool _e56 = local_48;
        if (_e56) {
            float ang_4 = (length((pc_1 - (rd_6 * tp))) / tp);
            float born = pow((1.0 - f_7.sx), 1.5);
            vec3 _e66 = add;
            add = (_e66 + ((((vec3(4.0, 6.0, 4.0) * exp(-(pow((ang_4 / 0.0025), 2.0)))) + ((vec3(0.4, 1.6, 0.5) * exp((-(ang_4) / 0.012))) * 0.5)) * born) * k_7));
        }
    }
    if ((style_2 == 2)) {
        local_50 = (ta > -0.3);
    } else {
        local_50 = false;
    }
    bool _e100 = local_50;
    if (_e100) {
        local_51 = (ta < 0.06);
    } else {
        local_51 = false;
    }
    bool _e106 = local_51;
    if (_e106) {
        bool up_2 = (mode_1 == 4);
        float head_1 = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_2 ? 0.0 : head_1), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_2 ? 0.0 : (head_1 - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_2 ? ((MS_TOP - head_1) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_2 ? 30000.0 : 0.0)), _e130.y) - cam_4));
        float w_8 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_52 = (_e151.y > scene_len_1);
        } else {
            local_52 = false;
        }
        bool _e163 = local_52;
        float vis = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_8), 2.0)))) * (3.0 / w_8)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis) * k_7));
    }
    if (blurring) {
        local_53 = present;
    } else {
        local_53 = false;
    }
    bool _e200 = local_53;
    if (_e200) {
        bool loop_init_5 = true;
        while(true) {
            if (!loop_init_5) {
                int _e280 = j;
                j = (_e280 + 1);
            }
            loop_init_5 = false;
            int _e203 = j;
            if ((_e203 < 5)) {
            } else {
                break;
            }
            {
                int _e206 = j;
                float zc_1 = ((float(_e206) - 2.0) * 90.0);
                vec2 _e214 = ms_world(f_7, vec2(-560.0, zc_1));
                vec2 _e217 = ms_world(f_7, vec2(-820.0, zc_1));
                vec3 _e236 = ray_seg(rd_6, (vec3(_e214.x, (f_7.y0_ + (103.0 * f_7.sy)), _e214.y) - cam_4), (vec3(_e217.x, (f_7.y0_ + (103.0 * f_7.sy)), _e217.y) - cam_4));
                float w_9 = max((16.0 + (30.0 * _e236.z)), (_e236.y * 0.0015));
                if (!(sky_1)) {
                    local_54 = (_e236.y > scene_len_1);
                } else {
                    local_54 = false;
                }
                bool _e252 = local_54;
                float vis_1 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_9), 2.0)))) * (16.0 / w_9)) * (1.0 - _e236.z)) * 0.8) * vis_1) * k_7));
            }
        }
    }
    vec3 _e283 = add;
    vec3 _e284 = ship_tint(_e283);
    return _e284;
}

vec3 ms_charge_fx(MsFrame f_8, vec3 cam_5, vec3 rdb, vec3 focus_1, bool sky_2, float scene_len_2, float ship_t, float conv_env, float core_env, bool present_1, float time_3, float k_8) {
    vec3 add_1 = vec3(0.0);
    bool local_55 = false;
    int i_10 = 0;
    bool local_56 = false;
    bool local_57 = false;
    bool local_58 = false;
    bool local_59 = false;
    if ((conv_env > 0.001)) {
        local_55 = present_1;
    } else {
        local_55 = false;
    }
    bool _e20 = local_55;
    if (_e20) {
        bool loop_init_6 = true;
        while(true) {
            if (!loop_init_6) {
                int _e124 = i_10;
                i_10 = (_e124 + 1);
            }
            loop_init_6 = false;
            int _e24 = i_10;
            if ((_e24 < 6)) {
            } else {
                break;
            }
            {
                int _e27 = i_10;
                float a_17 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_17) * 30.0)), (sin(a_17) * 30.0)));
                vec3 e3_ = (vec3(_e40.x, (f_8.y0_ + MS_EYE_UP), _e40.y) - cam_5);
                vec3 _e48 = ray_seg(rdb, e3_, focus_1);
                float w_10 = max((1.2 + (0.8 * core_env)), (_e48.y * 0.0012));
                if (!(sky_2)) {
                    local_56 = (_e48.y > scene_len_2);
                } else {
                    local_56 = false;
                }
                bool _e63 = local_56;
                if (!(_e63)) {
                    local_57 = (_e48.y > (ship_t + 1.0));
                } else {
                    local_57 = true;
                }
                bool _e72 = local_57;
                float vis_2 = (_e72 ? 0.0 : 1.0);
                int _e78 = i_10;
                float flick_1 = (0.8 + (0.2 * sin(((time_3 * 40.0) + (float(_e78) * 2.1)))));
                vec3 _e88 = add_1;
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_10 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_10 * 2.5)), 2.0))))) * (1.2 / w_10)) * conv_env) * flick_1) * vis_2) * k_8));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_2 = dot(focus_1, rdb);
        if ((tc_2 > 0.0)) {
            float dc = length((focus_1 - (rdb * tc_2)));
            float R_3 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
            if (!(sky_2)) {
                local_58 = (tc_2 > scene_len_2);
            } else {
                local_58 = false;
            }
            bool _e152 = local_58;
            if (!(_e152)) {
                local_59 = (tc_2 > (ship_t + 2.0));
            } else {
                local_59 = true;
            }
            bool _e160 = local_59;
            float vis_3 = (_e160 ? 0.2 : 1.0);
            vec3 _e164 = add_1;
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_3), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_3))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_3 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

vec4 pk_emitter(int i_11, float seed_17) {
    uint s_18 = uint(seed_17);
    float side = (((i_11 % 2) == 1) ? 1.0 : -1.0);
    float _e10 = wing_a();
    float _e26 = mh(uint(i_11), s_18, 31u);
    float a_18 = (((_e10 + 3.1415927) + (((side * float(((i_11 + 1) / 2))) * TAU) / 7.0)) + ((_e26 - 0.5) * 0.5));
    float _e35 = mh(uint(i_11), s_18, 32u);
    float r_15 = (PK_SRC_R * (0.8 + (0.4 * _e35)));
    float _e50 = mh(uint(i_11), s_18, 33u);
    float t_10 = ((PK_IGN0_ + ((2.3999999 * float(i_11)) / 6.0)) + ((_e50 - 0.5) * 0.12));
    vec3 _e56 = target_pos();
    return vec4((_e56.x + (cos(a_18) * r_15)), (_e56.y - 2.0), (_e56.z + (sin(a_18) * r_15)), t_10);
}

vec2 pk_crack(int i_12, float seed_18) {
    uint s_19 = uint(seed_18);
    float _e6 = mh(uint(i_12), s_19, 21u);
    float _e16 = mh(99u, s_19, 22u);
    float a_19 = ((((float(i_12) + (0.7 * _e6)) * TAU) / 12.0) + (_e16 * TAU));
    float _e22 = mh(uint(i_12), s_19, 23u);
    return vec2(a_19, (110.0 + (50.0 * _e22)));
}

float pk_crack_off(int i_13, int j_1, float seed_19) {
    float _e9 = mh(uint(((i_13 * 32) + j_1)), uint(seed_19), 24u);
    return ((j_1 == 0) ? 0.0 : ((_e9 - 0.5) * 0.12));
}

float pk_depth0_(float r_5) {
    if ((r_5 < PK_SHAFT)) {
        return PK_SHAFT_D;
    }
    if ((r_5 < PK_FLOOR)) {
        return (PK_WALL_D + ((PK_SAG * (PK_FLOOR - r_5)) / 105.0));
    }
    float u_21 = clamp(((r_5 - PK_FLOOR) / 95.0), 0.0, 1.0);
    return (PK_WALL_D * (1.0 - (u_21 * u_21)));
}

float pk_vol(float r_6) {
    float v_6 = 0.0;
    float rs_3 = min(r_6, PK_SHAFT);
    v_6 = (((3.1415927 * rs_3) * rs_3) * PK_SHAFT_D);
    if ((r_6 > PK_SHAFT)) {
        float rf = min(r_6, PK_FLOOR);
        float _e15 = v_6;
        v_6 = (_e15 + (TAU * ((((PK_WALL_D + (0.1904762 * PK_FLOOR)) * ((rf * rf) - 1600.0)) * 0.5) - ((0.1904762 * (((rf * rf) * rf) - 64000.0)) / 3.0))));
    }
    if ((r_6 > PK_FLOOR)) {
        float u_22 = min(((r_6 - PK_FLOOR) / 95.0), 1.0);
        float _e44 = v_6;
        v_6 = (_e44 + ((376.99112 * 95.0) * ((PK_FLOOR * (u_22 - (((u_22 * u_22) * u_22) / 3.0))) + (95.0 * (((u_22 * u_22) * 0.5) - ((((u_22 * u_22) * u_22) * u_22) * 0.25))))));
    }
    float _e67 = v_6;
    return _e67;
}

float pk_dig_t(float r_7) {
    float rc_3 = min(r_7, PK_CORE);
    float _e9 = pk_vol(rc_3);
    float core_2 = (11.0 + (((((3.1415927 * rc_3) * rc_3) * PK_ABOVE) + _e9) / PK_RATE));
    if ((r_7 <= PK_CORE)) {
        return core_2;
    }
    float _e18 = pk_vol(r_7);
    float _e20 = pk_vol(PK_CORE);
    return ((core_2 + 3.4043806) + ((_e18 - _e20) / PK_RATE));
}

float pk_open(vec2 rel2_, float r_8, float time_4, float seed_20) {
    float ang_5 = atan(rel2_.y, rel2_.x);
    float _e17 = gnoise2_(((vec2(cos(ang_5), sin(ang_5)) * 4.4) + vec2((seed_20 * 0.37), 11.0)));
    float w_11 = (_e17 - 0.5);
    float _e25 = gnoise2_(((rel2_ * 0.06) + vec2(seed_20, 3.0)));
    float rag = (_e25 - 0.5);
    float edge_2 = ((PK_BOWL * (1.0 + (0.14 * w_11))) + (10.0 * rag));
    float inside = (1.0 - smoothstep((edge_2 - 8.0), (edge_2 + 2.0), r_8));
    float _e49 = pk_dig_t(max((r_8 + (14.0 * rag)), 0.0));
    float front = (time_4 - _e49);
    return (inside * smoothstep(0.0, 0.8, front));
}

float pk_shock_r(float t_4) {
    return (90.0 + (820.0 * (1.0 - exp((-(t_4) * 0.55)))));
}

float pk_pop_r(float t_5) {
    return (30.0 + (540.0 * (1.0 - exp((-(t_5) * 0.6)))));
}

float pk_crack_front(float t_6) {
    float q_15 = (max((t_6 - PK_CRACK_T), 0.0) * 4.0);
    return (((floor(q_15) + smoothstep(0.0, 0.35, fract(q_15))) / 4.0) * PK_CRACK_V);
}

float pk_occ(float t_7, float scene_len_3, bool sky_3, bool cloud) {
    bool local_60 = false;
    if (!(sky_3)) {
        local_60 = (t_7 < scene_len_3);
    } else {
        local_60 = true;
    }
    bool _e12 = local_60;
    return (_e12 ? 1.0 : (cloud ? 0.5 : 0.0));
}

vec3 pk_ring(vec3 rd_7, vec3 C, vec3 e1_1, vec3 e2_1, float R_1) {
    vec3 X = vec3(0.0);
    vec3 n_7 = cross(e1_1, e2_1);
    X = ((rd_7 * max(dot(C, rd_7), 0.0)) - C);
    float dn = dot(rd_7, n_7);
    if ((abs(dn) > 0.08)) {
        float tp_1 = (dot(C, n_7) / dn);
        if ((tp_1 > 0.0)) {
            X = ((rd_7 * tp_1) - C);
        }
    }
    vec3 _e22 = X;
    vec3 _e24 = X;
    float a_20 = atan(dot(_e22, e2_1), dot(_e24, e1_1));
    vec3 P_1 = (C + (((e1_1 * cos(a_20)) + (e2_1 * sin(a_20))) * R_1));
    float tq_2 = max(dot(P_1, rd_7), 0.0);
    return vec3(length((P_1 - (rd_7 * tq_2))), tq_2, a_20);
}

vec3 pk_heat(float h_1) {
    vec3 c_12 = vec3(0.0);
    c_12 = mix(vec3(0.02, 0.05, 0.45), vec3(0.12, 0.45, 3.0), smoothstep(0.0, 0.35, h_1));
    vec3 _e14 = c_12;
    c_12 = mix(_e14, vec3(0.7, 2.8, 5.2), smoothstep(0.3, 0.7, h_1));
    vec3 _e23 = c_12;
    return mix(_e23, vec3(6.5, 7.8, 9.5), smoothstep(0.65, 1.0, h_1));
}

vec3 pk_band(vec3 rd_8, vec3 C_1, vec3 e1_2, vec3 e2_2, float R_2, float w_4) {
    vec3 n_8 = cross(e1_2, e2_2);
    float dn_1 = dot(rd_8, n_8);
    float tp_2 = (dot(C_1, n_8) / ((abs(dn_1) < 0.0001) ? 0.0001 : dn_1));
    if ((tp_2 <= 0.0)) {
        return vec3(0.0);
    }
    vec3 X_3 = ((rd_8 * tp_2) - C_1);
    float ww_2 = (max(w_4, (tp_2 * 0.0013)) / max(abs(dn_1), 0.12));
    return vec3((exp(-(pow(((length(X_3) - R_2) / ww_2), 2.0))) * (w_4 / max(w_4, (tp_2 * 0.0013)))), tp_2, atan(dot(X_3, e2_2), dot(X_3, e1_2)));
}

float pk_hex(vec2 p_20, float a_8) {
    vec2 q_7 = vec2(0.0);
    vec3 k_14 = vec3(-0.8660254, 0.5, 0.57735026);
    q_7 = abs(p_20);
    vec2 _e8 = q_7;
    vec2 _e10 = q_7;
    q_7 = (_e8 - ((2.0 * min(dot(k_14.xy, _e10), 0.0)) * k_14.xy));
    vec2 _e19 = q_7;
    float _e21 = q_7.x;
    q_7 = (_e19 - vec2(clamp(_e21, (-(k_14.z) * a_8), (k_14.z * a_8)), a_8));
    vec2 _e30 = q_7;
    float _e33 = q_7.y;
    return (length(_e30) * sign(_e33));
}

vec2 pk_fold(vec2 p_21, float n_2, float off_1) {
    float s_20 = (TAU / n_2);
    float a_21 = (atan(p_21.y, p_21.x) - off_1);
    float b_13 = (a_21 - (s_20 * floor(((a_21 / s_20) + 0.5))));
    return (vec2(cos(b_13), sin(b_13)) * length(p_21));
}

float pk_cone(vec3 p_22, vec3 a_9, vec3 b_6, float ra, float rb) {
    vec3 pa_2 = (p_22 - a_9);
    vec3 ba = (b_6 - a_9);
    float h_7 = clamp((dot(pa_2, ba) / dot(ba, ba)), 0.0, 1.0);
    return (length((pa_2 - (ba * h_7))) - mix(ra, rb, h_7));
}

float pk_shaft_a(float y) {
    float u_23 = clamp(((y - PK_T0_) / 272.0), 0.0, 1.0);
    return mix(46.0, 19.0, (u_23 * (0.55 + (0.45 * u_23))));
}

vec2 pk_tsdf(vec3 p_23) {
    float d_6 = 0.0;
    float m_1 = 0.0;
    float y_1 = p_23.y;
    float pa_3 = ((mix(76.0, 60.0, clamp((y_1 / PK_T0_), 0.0, 1.0)) - (7.0 * smoothstep(20.0, 22.0, y_1))) - (6.0 * smoothstep(42.0, 44.0, y_1)));
    float _e21 = pk_hex(p_23.xz, pa_3);
    d_6 = max((_e21 * 0.9), max((-60.0 - y_1), (y_1 - PK_T0_)));
    float ti = clamp(floor(((y_1 - PK_T0_) / PK_TIER)), 0.0, 5.0);
    float tt = (((y_1 - PK_T0_) / PK_TIER) - ti);
    float _e46 = pk_shaft_a(y_1);
    float a_22 = (_e46 * (1.04 - (0.08 * tt)));
    float tw = (((ti - (2.0 * floor((ti * 0.5)))) > 0.5) ? 0.5235988 : 0.0);
    vec2 pr = vec2(((cos(tw) * p_23.x) + (sin(tw) * p_23.z)), ((-(sin(tw)) * p_23.x) + (cos(tw) * p_23.z)));
    float _e79 = d_6;
    float _e80 = pk_hex(pr, a_22);
    d_6 = min(_e79, max(_e80, max((62.0 - y_1), (y_1 - PK_T1_))));
    float yj = (PK_T0_ + (clamp(roundEven(((y_1 - PK_T0_) / PK_TIER)), 1.0, 5.0) * PK_TIER));
    float _e102 = pk_shaft_a(yj);
    float dc_1 = max(((length(p_23.xz) - (_e102 * 1.12)) - 5.0), (abs(((y_1 - yj) + 1.0)) - 3.5));
    float _e115 = d_6;
    if ((dc_1 < _e115)) {
        d_6 = dc_1;
        m_1 = 1.0;
    }
    vec2 _e120 = pk_fold(pr, 6.0, 0.0);
    float dr_1 = max(max((abs(_e120.y) - 1.8), ((_e120.x - (a_22 * 1.1547)) - 3.5)), max((PK_T0_ - y_1), ((y_1 - PK_T1_) + 30.0)));
    float _e140 = d_6;
    if ((dr_1 < _e140)) {
        d_6 = dr_1;
        m_1 = 1.0;
    }
    vec2 _e146 = pk_fold(p_23.xz, 3.0, 0.0);
    float df = max(max((abs(_e146.y) - 4.5), (((_e146.x + (0.38 * y_1)) - 104.0) * 0.935)), max((-60.0 - y_1), (y_1 - 236.0)));
    float _e166 = d_6;
    if ((df < _e166)) {
        d_6 = df;
        m_1 = 3.0;
    }
    float _e170 = pk_heap_g;
    if ((_e170 > 0.0)) {
        float rr_1 = length(p_23.xz);
        float _e178 = pk_lift_g;
        float yg = ((y_1 - PK_TOWER_H) + _e178);
        float _e181 = pk_heap_g;
        float _e207 = gnoise2_((p_23.xz * 0.09));
        float hh = (((_e181 * ((16.0 * exp(-(pow(((rr_1 - 82.0) / 26.0), 2.0)))) + (7.0 * exp(-(pow(((rr_1 - 112.0) / 14.0), 2.0)))))) * (0.6 + (0.8 * _e207))) - 2.0);
        float dm = max(((yg - hh) * 0.45), ((rr_1 - PK_TB) + 2.0));
        float _e223 = d_6;
        if ((dm < _e223)) {
            d_6 = dm;
            m_1 = 6.0;
        }
    }
    if ((y_1 > 312.0)) {
        float _e230 = pk_hex(p_23.xz, 14.0);
        float dn_2 = max(_e230, max((332.0 - y_1), (y_1 - 360.0)));
        float dh = max((abs((y_1 - 352.0)) - 2.2), (abs((length(p_23.xz) - 31.0)) - 9.0));
        vec2 _e253 = pk_fold(p_23.xz, 4.0, 0.7853982);
        vec3 qc = vec3(_e253.x, y_1, _e253.y);
        float _e267 = pk_cone(qc, vec3(15.0, 346.0, 0.0), vec3(37.0, 380.0, 0.0), 6.0, 4.0);
        float _e278 = pk_cone(qc, vec3(37.0, 380.0, 0.0), vec3(13.0, 416.0, 0.0), 4.0, 1.2);
        float dk = min(_e267, _e278);
        float _e290 = pk_cone(p_23, vec3(0.0, 352.0, 0.0), vec3(0.0, 420.0, 0.0), 5.0, 0.8);
        float dcr = min(min(dn_2, dh), min(dk, _e290));
        float _e294 = d_6;
        if ((dcr < _e294)) {
            d_6 = dcr;
            m_1 = 2.0;
        }
        float de_1 = (length((p_23 - vec3(0.0, 397.0, 0.0))) - 8.5);
        float _e305 = d_6;
        if ((de_1 < _e305)) {
            d_6 = de_1;
            m_1 = 5.0;
        }
    }
    float _e308 = d_6;
    float _e309 = m_1;
    return vec2(_e308, _e309);
}

vec3 pk_tlocal(vec3 X_1, vec3 S, float lift, vec2 lean, float rot) {
    vec3 rel = (X_1 - S);
    vec2 xz = (rel.xz - (lean * rel.y));
    float c_25 = cos(rot);
    float s_21 = sin(rot);
    return vec3(((c_25 * xz.x) - (s_21 * xz.y)), ((rel.y + PK_TOWER_H) - lift), ((s_21 * xz.x) + (c_25 * xz.y)));
}

vec2 pk_tower(vec3 S_1, float lift_1, vec2 lean_1, float rot_1, vec3 rd_9, float tmax) {
    float t0_ = 0.0;
    float t1_ = 0.0;
    float t_8 = 0.0;
    int k_9 = 0;
    vec2 o_4 = (-(S_1.xz) + (lean_1 * S_1.y));
    vec2 v_7 = (rd_9.xz - (lean_1 * rd_9.y));
    float a_23 = max(dot(v_7, v_7), 1e-8);
    float b_14 = dot(o_4, v_7);
    float disc = ((b_14 * b_14) - (a_23 * (dot(o_4, o_4) - 18496.0)));
    if ((disc <= 0.0)) {
        return vec2(-1.0);
    }
    t0_ = ((-(b_14) - sqrt(disc)) / a_23);
    t1_ = ((-(b_14) + sqrt(disc)) / a_23);
    float ylo = (S_1.y - 30.0);
    float yhi = ((S_1.y + lift_1) + 2.0);
    if ((abs(rd_9.y) > 1e-5)) {
        float _e50 = t0_;
        t0_ = max(_e50, min((ylo / rd_9.y), (yhi / rd_9.y)));
        float _e57 = t1_;
        t1_ = min(_e57, max((ylo / rd_9.y), (yhi / rd_9.y)));
    }
    float _e64 = t0_;
    t0_ = max(_e64, 0.0);
    float _e67 = t1_;
    t1_ = min(_e67, tmax);
    float _e69 = t1_;
    float _e70 = t0_;
    if ((_e69 <= _e70)) {
        return vec2(-1.0);
    }
    float _e74 = t0_;
    t_8 = _e74;
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e103 = k_9;
            k_9 = (_e103 + 1);
        }
        loop_init_7 = false;
        int _e78 = k_9;
        if ((_e78 < 80)) {
        } else {
            break;
        }
        {
            float _e81 = t_8;
            vec3 _e83 = pk_tlocal((rd_9 * _e81), S_1, lift_1, lean_1, rot_1);
            vec2 _e84 = pk_tsdf(_e83);
            float _e86 = t_8;
            if ((_e84.x < max(0.05, (_e86 * 0.0009)))) {
                float _e92 = t_8;
                return vec2(_e92, _e84.y);
            }
            float _e95 = t_8;
            t_8 = (_e95 + (_e84.x * 0.8));
            float _e100 = t_8;
            float _e101 = t1_;
            if ((_e100 > _e101)) {
                break;
            }
        }
    }
    return vec2(-1.0);
}

vec3 pk_tnormal(vec3 q_8, float e) {
    vec2 k_15 = vec2(1.0, -1.0);
    vec2 _e9 = pk_tsdf((q_8 + (k_15.xyy * e)));
    vec2 _e16 = pk_tsdf((q_8 + (k_15.yyx * e)));
    vec2 _e24 = pk_tsdf((q_8 + (k_15.yxy * e)));
    vec2 _e32 = pk_tsdf((q_8 + (k_15.xxx * e)));
    return normalize(((((k_15.xyy * _e9.x) + (k_15.yyx * _e16.x)) + (k_15.yxy * _e24.x)) + (k_15.xxx * _e32.x)));
}

float pk_ease(float a_10, float b_7, float x_8) {
    float y_2 = (1.0 - clamp(x_8, 0.0, 1.0));
    return mix(a_10, b_7, (1.0 - (y_2 * y_2)));
}

float pk_jolt(float s_3, float at, float k_10) {
    return ((s_3 > at) ? exp((-((s_3 - at)) * k_10)) : 0.0);
}

vec2 pk_rise(float s_4) {
    float h_2 = 0.162;
    if ((s_4 <= 0.0)) {
        return vec2(0.0);
    }
    if ((s_4 < 0.12)) {
        float _e13 = pk_ease(0.0, 0.055, (s_4 / 0.12));
        h_2 = _e13;
    } else {
        if ((s_4 < 0.38)) {
            h_2 = mix(0.055, 0.066, ((s_4 - 0.12) / 0.26));
        } else {
            if ((s_4 < 0.45)) {
                float _e31 = pk_ease(0.066, 0.104, ((s_4 - 0.38) / 0.07));
                h_2 = _e31;
            } else {
                if ((s_4 < 0.52)) {
                    h_2 = mix(0.104, 0.097, smoothstep(0.45, 0.52, s_4));
                } else {
                    if ((s_4 < 0.76)) {
                        h_2 = mix(0.097, 0.118, ((s_4 - 0.52) / 0.24));
                    } else {
                        if ((s_4 < 0.82)) {
                            float _e57 = pk_ease(0.118, 0.17, ((s_4 - 0.76) / 0.06));
                            h_2 = _e57;
                        } else {
                            if ((s_4 < 0.9)) {
                                h_2 = mix(0.17, 0.162, smoothstep(0.82, 0.9, s_4));
                            } else {
                                if ((s_4 >= PK_STRUGGLE)) {
                                    float x_11 = ((s_4 - PK_STRUGGLE) / PK_THRUST);
                                    if ((x_11 < 1.0)) {
                                        h_2 = mix(0.162, 1.035, (1.0 - pow((1.0 - x_11), 2.4)));
                                    } else {
                                        float y_3 = clamp((((x_11 - 1.0) * PK_THRUST) / 0.34999996), 0.0, 1.0);
                                        h_2 = (mix(1.035, 1.0, y_3) + ((0.008 * sin((y_3 * 9.0))) * (1.0 - y_3)));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    float strain = (smoothstep(0.88, PK_STRUGGLE, s_4) * float((s_4 < PK_STRUGGLE)));
    float _e116 = pk_jolt(s_4, 0.0, 8.0);
    float _e122 = pk_jolt(s_4, 0.38, 10.0);
    float _e128 = pk_jolt(s_4, 0.45, 9.0);
    float _e134 = pk_jolt(s_4, 0.76, 10.0);
    float _e140 = pk_jolt(s_4, 0.82, 9.0);
    float _e149 = pk_jolt(s_4, PK_STRUGGLE, 2.6);
    float sh = ((((((((0.35 * float((s_4 < PK_STRUGGLE))) + (2.2 * _e116)) + (1.4 * _e122)) + (1.6 * _e128)) + (1.8 * _e134)) + (1.5 * _e140)) + (1.6 * strain)) + (3.2 * _e149));
    float _e153 = h_2;
    return vec2(_e153, sh);
}

float pk_lead(float et, float fi_9) {
    if ((et <= 0.0)) {
        return 0.0;
    }
    if ((et < PK_CREEP)) {
        float q_16 = (et / PK_CREEP);
        float w_12 = (q_16 + (0.035 * sin(((q_16 * 11.0) + (fi_9 * 2.3)))));
        float st = ((floor((w_12 * 14.0)) + smoothstep(0.0, 0.3, fract((w_12 * 14.0)))) / 14.0);
        return (0.36 * pow(clamp(st, 0.0, 1.0), 1.35));
    }
    float x_12 = clamp(((et - PK_CREEP) / 0.13999999), 0.0, 1.0);
    return (0.36 + ((0.64 * x_12) * (0.7 + (0.3 * x_12))));
}

float pk_jg(float x_9, uint so) {
    uint i_32 = uint((int(floor(x_9)) + 4096));
    uint _e8 = pcg((i_32 ^ so));
    uint _e13 = pcg(((i_32 + 1u) ^ so));
    return ((mix(float(_e8), float(_e13), fract(x_9)) * 4.656613e-10) - 1.0);
}

vec3 pk_bolt(vec3 rd_10, vec3 A, vec3 B, float head, uint s_5, int n_3, float amp, float jit, float rc, float time_5, float scene_len_4, bool sky_4, bool cloud_1) {
    bool local_61 = false;
    vec3 cprev = vec3(0.0);
    vec3 prev = vec3(0.0);
    float best = 1000000000.0;
    float bt = 0.0;
    float bu = 0.0;
    int c_13 = 1;
    vec2 o_1 = vec2(0.0);
    int j_2 = 0;
    vec2 o_2 = vec2(0.0);
    vec3 P = vec3(0.0);
    vec3 AB = (B - A);
    float L_1 = max(length(AB), 0.001);
    vec3 D = (AB / vec3(L_1));
    vec3 _e21 = ray_seg(rd_10, A, (A + (AB * head)));
    float wc_1 = max(rc, (_e21.y * 0.0013));
    float margin = (((L_1 * amp) * 0.13) + (wc_1 * 30.0));
    if (!((head <= 0.0))) {
        local_61 = (_e21.x > margin);
    } else {
        local_61 = true;
    }
    bool _e40 = local_61;
    if (_e40) {
        return vec3(0.0);
    }
    vec3 e1_3 = normalize(cross(D, ((abs(D.y) > 0.9) ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0))));
    vec3 e2_3 = cross(D, e1_3);
    uint _e61 = pcg((s_5 ^ 2654435769u));
    uint _e62 = pcg(_e61);
    uint _e63 = pcg(_e62);
    uint _e64 = pcg(_e63);
    uint _e65 = pcg(_e64);
    uint _e66 = pcg(_e65);
    uint _e67 = pcg(_e66);
    uint _e68 = pcg(_e67);
    uint _e74 = pcg((s_5 ^ uint(int((time_5 * 24.0)))));
    float fn = float(n_3);
    int nc = ((n_3 + 3) / 4);
    float fnc = (float(n_3) / 4.0);
    float fine = ((L_1 * amp) * 0.05);
    cprev = A;
    prev = A;
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e303 = c_13;
            c_13 = (_e303 + 1);
        }
        loop_init_8 = false;
        int _e96 = c_13;
        if ((_e96 <= nc)) {
        } else {
            break;
        }
        {
            int _e98 = c_13;
            int j0_ = ((_e98 - 1) * 4);
            int _e103 = c_13;
            int j1_ = min((_e103 * 4), n_3);
            float cu0_ = (float(j0_) / fn);
            if ((cu0_ >= head)) {
                break;
            }
            float cu = (float(j1_) / fn);
            float cenv = sqrt(max(sin((cu * 3.1415927)), 0.0));
            float _e121 = pk_jg(((cu * fnc) * 0.5), _e61);
            float _e125 = pk_jg(((cu * fnc) * 0.5), _e62);
            float _e130 = pk_jg((cu * fnc), _e63);
            float _e132 = pk_jg((cu * fnc), _e64);
            vec2 co = ((vec2(_e121, _e125) * 0.065) + (vec2(_e130, _e132) * 0.035));
            vec3 CP = ((A + (AB * cu)) + (((e1_3 * co.x) + (e2_3 * co.y)) * ((L_1 * amp) * cenv)));
            vec3 _e148 = cprev;
            vec3 _e149 = ray_seg(rd_10, _e148, CP);
            cprev = CP;
            if ((_e149.x > (fine + (max(rc, (_e149.y * 0.0013)) * 40.0)))) {
                if ((cu > head)) {
                    break;
                }
                float x_13 = (cu * fn);
                float _e163 = pk_jg((x_13 * 0.5), _e65);
                float _e166 = pk_jg((x_13 * 0.5), _e66);
                float _e171 = pk_jg(x_13, _e67);
                float _e172 = pk_jg(x_13, _e68);
                o_1 = ((co + (vec2(_e163, _e166) * 0.018)) + (vec2(_e171, _e172) * 0.009));
                vec2 _e178 = o_1;
                float _e179 = pk_jg(x_13, _e74);
                float _e182 = pk_jg(x_13, (_e74 ^ 85u));
                o_1 = (_e178 + ((vec2(_e179, _e182) * 0.0035) * jit));
                float _e191 = o_1.x;
                float _e194 = o_1.y;
                prev = ((A + (AB * cu)) + (((e1_3 * _e191) + (e2_3 * _e194)) * ((L_1 * amp) * cenv)));
                continue;
            }
            j_2 = (j0_ + 1);
            bool loop_init_9 = true;
            while(true) {
                if (!loop_init_9) {
                    int _e300 = j_2;
                    j_2 = (_e300 + 1);
                }
                loop_init_9 = false;
                int _e204 = j_2;
                if ((_e204 <= j1_)) {
                } else {
                    break;
                }
                {
                    int _e206 = j_2;
                    float u0_ = (float((_e206 - 1)) / fn);
                    if ((u0_ >= head)) {
                        break;
                    }
                    int _e212 = j_2;
                    float u_24 = (float(_e212) / fn);
                    float env_1 = sqrt(max(sin((u_24 * 3.1415927)), 0.0));
                    float x_14 = (u_24 * fn);
                    float _e225 = pk_jg(((u_24 * fnc) * 0.5), _e61);
                    float _e229 = pk_jg(((u_24 * fnc) * 0.5), _e62);
                    float _e234 = pk_jg((u_24 * fnc), _e63);
                    float _e236 = pk_jg((u_24 * fnc), _e64);
                    float _e243 = pk_jg((x_14 * 0.5), _e65);
                    float _e246 = pk_jg((x_14 * 0.5), _e66);
                    float _e251 = pk_jg(x_14, _e67);
                    float _e252 = pk_jg(x_14, _e68);
                    o_2 = ((((vec2(_e225, _e229) * 0.065) + (vec2(_e234, _e236) * 0.035)) + (vec2(_e243, _e246) * 0.018)) + (vec2(_e251, _e252) * 0.009));
                    vec2 _e258 = o_2;
                    float _e259 = pk_jg(x_14, _e74);
                    float _e262 = pk_jg(x_14, (_e74 ^ 85u));
                    o_2 = (_e258 + ((vec2(_e259, _e262) * 0.0035) * jit));
                    float _e271 = o_2.x;
                    float _e274 = o_2.y;
                    P = ((A + (AB * u_24)) + (((e1_3 * _e271) + (e2_3 * _e274)) * ((L_1 * amp) * env_1)));
                    if ((u_24 > head)) {
                        vec3 _e283 = prev;
                        vec3 _e284 = P;
                        P = mix(_e283, _e284, ((head - u0_) * fn));
                    }
                    vec3 _e288 = prev;
                    vec3 _e289 = P;
                    vec3 _e290 = ray_seg(rd_10, _e288, _e289);
                    float _e292 = best;
                    if ((_e290.x < _e292)) {
                        best = _e290.x;
                        bt = _e290.y;
                        bu = mix(u0_, min(u_24, head), _e290.z);
                    }
                    vec3 _e299 = P;
                    prev = _e299;
                }
            }
        }
    }
    float _e306 = best;
    if ((_e306 > 100000000.0)) {
        return vec3(0.0);
    }
    float _e311 = bt;
    float w_13 = max(rc, (_e311 * 0.0013));
    float en = (rc / w_13);
    float _e316 = bt;
    float _e317 = pk_occ(_e316, scene_len_4, sky_4, cloud_1);
    float _e318 = best;
    float core_3 = (exp(-(pow((_e318 / (w_13 * 0.6)), 2.0))) * en);
    float _e327 = best;
    float _e335 = best;
    float glow_3 = ((((exp((-(_e327) / (w_13 * 3.5))) * 0.55) + (exp((-(_e335) / (w_13 * 14.0))) * 0.12)) * en) * (1.0 - smoothstep(0.4, 1.0, (_e21.x / margin))));
    float _e355 = bu;
    return vec3((core_3 * _e317), (glow_3 * _e317), _e355);
}

vec3 pk_bolt_at(vec3 A_1, vec3 B_1, float u_7, uint s_6, int n_4, float amp_1) {
    vec3 AB_1 = (B_1 - A_1);
    float L_2 = max(length(AB_1), 0.001);
    vec3 D_1 = (AB_1 / vec3(L_2));
    vec3 e1_4 = normalize(cross(D_1, ((abs(D_1.y) > 0.9) ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0))));
    vec3 e2_4 = cross(D_1, e1_4);
    uint _e30 = pcg((s_6 ^ 2654435769u));
    uint _e31 = pcg(_e30);
    uint _e32 = pcg(_e31);
    uint _e33 = pcg(_e32);
    uint _e34 = pcg(_e33);
    uint _e35 = pcg(_e34);
    uint _e36 = pcg(_e35);
    uint _e37 = pcg(_e36);
    float x_15 = (u_7 * float(n_4));
    float fnc_1 = (float(n_4) / 4.0);
    float env_2 = sqrt(max(sin((u_7 * 3.1415927)), 0.0));
    float _e52 = pk_jg(((u_7 * fnc_1) * 0.5), _e30);
    float _e56 = pk_jg(((u_7 * fnc_1) * 0.5), _e31);
    float _e61 = pk_jg((u_7 * fnc_1), _e32);
    float _e63 = pk_jg((u_7 * fnc_1), _e33);
    float _e70 = pk_jg((x_15 * 0.5), _e34);
    float _e73 = pk_jg((x_15 * 0.5), _e35);
    float _e78 = pk_jg(x_15, _e36);
    float _e79 = pk_jg(x_15, _e37);
    vec2 o_5 = ((((vec2(_e52, _e56) * 0.065) + (vec2(_e61, _e63) * 0.035)) + (vec2(_e70, _e73) * 0.018)) + (vec2(_e78, _e79) * 0.009));
    return ((A_1 + (AB_1 * u_7)) + (((e1_4 * o_5.x) + (e2_4 * o_5.y)) * ((L_2 * amp_1) * env_2)));
}

float pk_bolt_light(float et_1, int i_14, float seed_21, float time_6) {
    bool local_62 = false;
    if ((et_1 <= 0.0)) {
        return 0.0;
    }
    float tc_3 = (et_1 - PK_SHOOT);
    if ((tc_3 < 0.0)) {
        return (0.12 + (0.25 * smoothstep(0.95, PK_SHOOT, et_1)));
    }
    uint s_22 = (uint(seed_21) + (uint(i_14) * 977u));
    float _e27 = mh(uint((time_6 * 30.0)), s_22, 51u);
    float fl_1 = (0.72 + (0.28 * _e27));
    float b_15 = floor((time_6 * 4.0));
    float _e46 = mh(uint(b_15), s_22, 52u);
    if ((_e46 > 0.72)) {
        local_62 = (tc_3 > 0.6);
    } else {
        local_62 = false;
    }
    bool _e54 = local_62;
    float rs_4 = (_e54 ? (exp((-(fract((time_6 * 4.0))) * 7.0)) * 2.2) : 0.0);
    float _e62 = mh(uint(i_14), uint(seed_21), 34u);
    float ct = ((time_6 - PK_CUT) - (0.08 * _e62));
    float _e70 = mh(uint((time_6 * 22.0)), s_22, 53u);
    float end = ((ct > 0.0) ? ((step(0.45, _e70) * (1.0 + (1.5 * exp((-(ct) * 12.0))))) * (1.0 - smoothstep(0.05, PK_DRAIN, ct))) : 1.0);
    return (((fl_1 + rs_4) + (7.0 * exp((-(tc_3) * 9.0)))) * end);
}

vec4 pk_dust(vec3 rd_11, vec3 F, float s_7, float sb, float fi_10, float seed_22, float tmax_1, vec2 px_2, vec3 amb, vec3 glow, float time_7) {
    float t0_1 = 0.0;
    float t1_1 = 0.0;
    float T = 1.0;
    vec3 acc_1 = vec3(0.0);
    int k_11 = 0;
    float d_7 = 0.0;
    bool local_63 = false;
    float tb_1 = (s_7 - PK_STRUGGLE);
    bool up_3 = (tb_1 > 0.0);
    float _e17 = pk_jolt(s_7, 0.0, 2.0);
    float _e20 = pk_jolt(s_7, 0.45, 2.5);
    float _e24 = pk_jolt(s_7, 0.82, 2.5);
    float vent = (0.6 * ((_e17 + _e20) + _e24));
    float Rf = (up_3 ? (90.0 + (120.0 * (1.0 - exp((-(tb_1) * 0.5))))) : ((14.0 + (40.0 * sb)) + (50.0 * clamp((s_7 / PK_STRUGGLE), 0.0, 1.0))));
    float Hf = (up_3 ? (80.0 + (90.0 * (1.0 - exp((-(tb_1) * 0.55))))) : ((10.0 + (14.0 * sb)) + (36.0 * clamp((s_7 / PK_STRUGGLE), 0.0, 1.0))));
    float af = ((up_3 ? (1.15 - (0.5 * smoothstep(2.0, 14.0, tb_1))) : (((0.3 * sb) + (0.45 * clamp((s_7 * 2.0), 0.0, 1.0))) + vent)) * (1.0 - smoothstep(21.65, PK_END, time_7)));
    float Rs = (60.0 + (340.0 * (1.0 - exp((-(tb_1) * 0.9)))));
    float aS = (26.0 + (75.0 * (1.0 - exp((-(tb_1) * 0.7)))));
    float as = (up_3 ? exp((-(tb_1) / 3.5)) : 0.0);
    float as2_ = (as * smoothstep(0.04, 0.12, as));
    float Hc = (40.0 + (430.0 * (1.0 - exp((-(tb_1) * 1.4)))));
    float ac = (up_3 ? (1.2 * exp((-(max((tb_1 - 0.8), 0.0)) / 1.8))) : 0.0);
    float ac2_ = (ac * smoothstep(0.04, 0.12, ac));
    float Rb = max((Rf * 1.05), max(((as > 0.04) ? (Rs + (aS * 1.4)) : 0.0), ((ac > 0.04) ? (120.0 + (Hc * 0.3)) : 0.0)));
    float Hb = max((Hf * 1.1), max(((as > 0.04) ? (aS * 2.0) : 0.0), ((ac > 0.04) ? Hc : 0.0)));
    if ((((af + as) + ac) < 0.02)) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    vec2 v_8 = rd_11.xz;
    float a_24 = max(dot(v_8, v_8), 1e-8);
    float b_16 = -(dot(v_8, F.xz));
    float c_26 = (dot(F.xz, F.xz) - (Rb * Rb));
    float disc_1 = ((b_16 * b_16) - (a_24 * c_26));
    if ((disc_1 <= 0.0)) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    t0_1 = ((-(b_16) - sqrt(disc_1)) / a_24);
    t1_1 = ((-(b_16) + sqrt(disc_1)) / a_24);
    if ((abs(rd_11.y) > 1e-5)) {
        float ya_1 = ((F.y - 2.0) / rd_11.y);
        float yb = ((F.y + Hb) / rd_11.y);
        float _e236 = t0_1;
        t0_1 = max(_e236, min(ya_1, yb));
        float _e239 = t1_1;
        t1_1 = min(_e239, max(ya_1, yb));
    }
    float _e242 = t0_1;
    t0_1 = max(_e242, 0.0);
    float _e245 = t1_1;
    t1_1 = min(_e245, tmax_1);
    float _e247 = t1_1;
    float _e248 = t0_1;
    if ((_e247 <= _e248)) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    float _e256 = t1_1;
    float _e257 = t0_1;
    float dt_2 = ((_e256 - _e257) / float(9));
    float _e266 = ign(px_2);
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            int _e463 = k_11;
            k_11 = (_e463 + 1);
        }
        loop_init_10 = false;
        int _e269 = k_11;
        if ((_e269 < 9)) {
        } else {
            break;
        }
        {
            float _e271 = t0_1;
            int _e272 = k_11;
            vec3 q_17 = ((rd_11 * (_e271 + ((float(_e272) + _e266) * dt_2))) - F);
            float r_16 = length(q_17.xz);
            float y_4 = max(q_17.y, 0.0);
            d_7 = (af * smoothstep(1.0, 0.1, length(vec2((r_16 / Rf), (y_4 / Hf)))));
            if (up_3) {
                if ((abs((r_16 - Rs)) < (aS * 1.5))) {
                    local_63 = (as2_ > 0.0);
                } else {
                    local_63 = false;
                }
                bool _e303 = local_63;
                if (_e303) {
                    float _e315 = gnoise2_(vec2(((atan(q_17.z, q_17.x) * 5.0) + (fi_10 * 3.0)), (tb_1 * 0.3)));
                    float lump = (0.55 + (0.9 * _e315));
                    float aL = (aS * lump);
                    float _e321 = d_7;
                    d_7 = (_e321 + ((as2_ * smoothstep(1.0, 0.1, (length(vec2((r_16 - Rs), (y_4 - (aL * 0.55)))) / aL))) * smoothstep((Rs * 0.2), (Rs * 0.75), r_16)));
                }
                float Rc = ((80.0 + (0.35 * y_4)) + (60.0 * (1.0 - exp((-(tb_1) * 1.2)))));
                float _e353 = d_7;
                d_7 = (_e353 + (((ac2_ * smoothstep(1.0, 0.2, (r_16 / Rc))) * smoothstep(Hc, (Hc * 0.5), y_4)) * (0.6 + (0.4 * smoothstep((Hc * 0.25), 0.0, y_4)))));
            }
            float _e373 = d_7;
            if ((_e373 < 0.135)) {
                continue;
            }
            vec3 nq = (((q_17 * 0.022) + vec3(((fi_10 * 17.0) + seed_22), (-(time_7) * 0.3), (fi_10 * 5.0))) - (((vec3(q_17.x, 0.0, q_17.z) * (0.005 / max(r_16, 1.0))) * time_7) * 6.0));
            float _e402 = gfbm3_(nq, 2);
            float _e403 = d_7;
            d_7 = smoothstep(0.0, 1.0, clamp((((_e403 * (0.4 + (2.2 * _e402))) - 0.35) * 2.0), 0.0, 1.0));
            float _e417 = d_7;
            if ((_e417 > 0.002)) {
                float _e420 = d_7;
                float al_1 = (1.0 - exp(((-(_e420) * 0.07) * dt_2)));
                vec3 lit_2 = (((amb * (0.3 + (1.0 * smoothstep(0.4, 0.8, _e402)))) * (0.55 + (0.45 * clamp((y_4 / max(Hf, 20.0)), 0.0, 1.0)))) + (glow * exp((-(r_16) / 70.0))));
                vec3 _e451 = acc_1;
                float _e452 = T;
                acc_1 = (_e451 + ((_e452 * al_1) * lit_2));
                float _e456 = T;
                T = (_e456 * (1.0 - al_1));
                float _e460 = T;
                if ((_e460 < 0.02)) {
                    break;
                }
            }
        }
    }
    vec3 _e466 = acc_1;
    float _e467 = T;
    return vec4(_e466, _e467);
}

vec4 pk_mushroom(vec3 rd_12, vec3 C_2, float mt, float seed_23, float tmax_2, vec2 px_3, vec3 amb_1, float time_8) {
    float t0_2 = 0.0;
    float t1_2 = 0.0;
    float T_1 = 1.0;
    vec3 acc_2 = vec3(0.0);
    int k_12 = 0;
    float d_8 = 0.0;
    float hc = (90.0 + (640.0 * (1.0 - exp((-(mt) * 0.2)))));
    float rx = (90.0 + (340.0 * (1.0 - exp((-(mt) * 0.28)))));
    float ry = (rx * 0.42);
    float Rb_1 = (rx * 1.25);
    float Hb_1 = (hc + (ry * 1.3));
    vec2 v_9 = rd_12.xz;
    float a_25 = max(dot(v_9, v_9), 1e-8);
    float b_17 = -(dot(v_9, C_2.xz));
    float c_27 = (dot(C_2.xz, C_2.xz) - (Rb_1 * Rb_1));
    float disc_2 = ((b_17 * b_17) - (a_25 * c_27));
    if ((disc_2 <= 0.0)) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    t0_2 = ((-(b_17) - sqrt(disc_2)) / a_25);
    t1_2 = ((-(b_17) + sqrt(disc_2)) / a_25);
    if ((abs(rd_12.y) > 1e-5)) {
        float ya_2 = ((C_2.y - 2.0) / rd_12.y);
        float yb_1 = ((C_2.y + Hb_1) / rd_12.y);
        float _e80 = t0_2;
        t0_2 = max(_e80, min(ya_2, yb_1));
        float _e83 = t1_2;
        t1_2 = min(_e83, max(ya_2, yb_1));
    }
    float _e86 = t0_2;
    t0_2 = max(_e86, 0.0);
    float _e89 = t1_2;
    t1_2 = min(_e89, tmax_2);
    float _e91 = t1_2;
    float _e92 = t0_2;
    if ((_e91 <= _e92)) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    float _e100 = t1_2;
    float _e101 = t0_2;
    float dt_3 = ((_e100 - _e101) / float(12));
    float _e110 = ign(px_3);
    float fresh = exp((-(mt) / 6.0));
    float fb = floor((time_8 * 9.0));
    float _e119 = fh21_(vec2(fb, seed_23));
    float flick_2 = (step(0.8, _e119) * exp((-(mt) / 8.0)));
    float _e129 = fh21_(vec2(fb, 3.0));
    float _e138 = fh21_(vec2(fb, 5.0));
    float _e145 = fh21_(vec2(fb, 7.0));
    vec3 fq = vec3(((_e129 - 0.5) * rx), ((hc - (ry * 0.3)) + ((_e138 - 0.5) * ry)), ((_e145 - 0.5) * rx));
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e364 = k_12;
            k_12 = (_e364 + 1);
        }
        loop_init_11 = false;
        int _e152 = k_12;
        if ((_e152 < 12)) {
        } else {
            break;
        }
        {
            float _e154 = t0_2;
            int _e155 = k_12;
            vec3 q_18 = ((rd_12 * (_e154 + ((float(_e155) + _e110) * dt_3))) - C_2);
            float r_17 = length(q_18.xz);
            float y_5 = q_18.y;
            float ring_2 = length(vec2(((r_17 - (rx * 0.55)) / (rx * 0.5)), ((y_5 - hc) / ry)));
            float dome = length(vec2((r_17 / (rx * 0.75)), (((y_5 - hc) - (ry * 0.2)) / (ry * 1.1))));
            d_8 = smoothstep(1.0, 0.25, min(ring_2, dome));
            float Rs_1 = ((36.0 + (4.5 * mt)) * ((1.0 + (0.7 * exp((-(y_5) / 25.0)))) + (0.8 * smoothstep((hc - (ry * 2.5)), (hc - (ry * 0.5)), y_5))));
            float _e215 = d_8;
            d_8 = max(_e215, ((smoothstep(1.0, 0.3, (r_17 / Rs_1)) * smoothstep((hc + (ry * 0.2)), (hc - (ry * 0.6)), y_5)) * 0.9));
            float _e231 = d_8;
            if ((_e231 < 0.13)) {
                continue;
            }
            vec3 roll = (vec3(q_18.x, 0.0, q_18.z) / vec3(max(r_17, 1.0)));
            vec3 nq_1 = (((q_18 * (0.9 / rx)) + vec3(seed_23, (-(mt) * 0.35), (seed_23 * 0.7))) + ((roll * mt) * 0.15));
            float _e259 = gfbm3_((nq_1 * 3.0), 3);
            float _e260 = d_8;
            d_8 = smoothstep(0.0, 1.0, clamp((((_e260 * (0.4 + (2.2 * _e259))) - 0.35) * 2.0), 0.0, 1.0));
            float _e274 = d_8;
            if ((_e274 > 0.002)) {
                float _e277 = d_8;
                float al_2 = (1.0 - exp(((-(_e277) * (2.4 / rx)) * dt_3)));
                float under = (smoothstep((hc + (ry * 0.3)), (hc - (ry * 0.8)), y_5) * smoothstep(0.35, 0.75, (1.0 - _e259)));
                vec3 _e305 = lava_ramp((0.35 + (0.35 * (1.0 - _e259))));
                vec3 glow_4 = ((_e305 * ((exp((-(max(y_5, 0.0)) / 40.0)) * 1.4) + (under * 0.5))) * fresh);
                vec3 lit_3 = ((((amb_1 * (0.3 + (1.0 * smoothstep(0.45, 0.85, _e259)))) * (0.6 + (0.4 * clamp((((y_5 - hc) + ry) / (2.0 * ry)), 0.0, 1.0)))) + glow_4) + (((PK_ARC * flick_2) * exp((-(length((q_18 - fq))) / (rx * 0.35)))) * 0.6));
                vec3 _e352 = acc_2;
                float _e353 = T_1;
                acc_2 = (_e352 + ((_e353 * al_2) * lit_3));
                float _e357 = T_1;
                T_1 = (_e357 * (1.0 - al_2));
                float _e361 = T_1;
                if ((_e361 < 0.02)) {
                    break;
                }
            }
        }
    }
    vec3 _e367 = acc_2;
    float _e368 = T_1;
    return vec4(_e367, _e368);
}

vec4 planet_killer(StageIn in_1) {
    vec4 em[7] = vec4[7](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));
    float fa[7] = float[7](0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    float fed = 0.0;
    float lock = 0.0;
    float blt[7] = float[7](0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    float strike_fl = 0.0;
    int i_15 = 0;
    bool local_64 = false;
    vec2 off_2 = vec2(0.0);
    bool local_65 = false;
    bool local_66 = false;
    int i_16 = 0;
    bool local_67 = false;
    bool local_68 = false;
    bool local_69 = false;
    bool sky_5 = false;
    bool solid = false;
    float scene_len_5 = 0.0;
    bool local_70 = false;
    bool cloud_2 = false;
    vec3 col = vec3(0.0);
    bool local_71 = false;
    vec3 add_2 = vec3(0.0);
    vec4 tS[7] = vec4[7](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));
    vec4 tst[7] = vec4[7](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));
    float near_t = 0.0;
    vec3 near_col = vec3(0.0);
    vec3 near_add = vec3(0.0);
    float near_a = 0.0;
    int i_17 = 0;
    bool local_72 = false;
    bool local_73 = false;
    bool local_74 = false;
    bool local_75 = false;
    bool local_76 = false;
    bool local_77 = false;
    vec3 alb = vec3(0.0);
    bool local_78 = false;
    bool local_79 = false;
    bool local_80 = false;
    vec3 tc = vec3(0.0);
    float glow_1 = 0.0;
    bool local_81 = false;
    bool local_82 = false;
    vec3 em_1 = vec3(0.0);
    bool local_83 = false;
    int order[7] = int[7](0, 0, 0, 0, 0, 0, 0);
    int i_18 = 0;
    int i_19 = 0;
    int j_3 = 0;
    int oi = 0;
    bool local_84 = false;
    bool local_85 = false;
    int j_4 = 0;
    int j_5 = 0;
    bool local_86 = false;
    int i_20 = 0;
    bool local_87 = false;
    bool local_88 = false;
    bool local_89 = false;
    bool local_90 = false;
    bool local_91 = false;
    float crack = 0.0;
    float pulse = 0.0;
    int di = -1;
    float da = 0.0;
    int i_21 = 0;
    bool local_92 = false;
    bool local_93 = false;
    bool local_94 = false;
    bool local_95 = false;
    bool local_96 = false;
    bool local_97 = false;
    bool local_98 = false;
    float dust = 0.0;
    int s_8 = 0;
    bool local_99 = false;
    bool local_100 = false;
    bool local_101 = false;
    int i_22 = 0;
    bool local_102 = false;
    vec3 c_14 = vec3(0.0);
    int j_6 = 0;
    vec3 ck = vec3(0.0);
    int j_7 = 0;
    bool local_103 = false;
    bool local_104 = false;
    float lit_1 = 0.0;
    float lit_soft = 0.0;
    float lead = 0.0;
    int i_23 = 0;
    float d_9 = 0.0;
    float arcs = 0.0;
    int f_9 = 0;
    vec3 c_15 = vec3(0.0);
    bool local_105 = false;
    bool local_106 = false;
    vec3 star = vec3(0.0);
    bool local_107 = false;
    float ring = 0.0;
    bool local_108 = false;
    vec3 c_16 = vec3(0.0);
    int j_8 = 0;
    int j_9 = 0;
    float rc_1 = 0.0;
    float strands = 0.0;
    int s_9 = 0;
    vec3 b_8 = vec3(0.0);
    bool local_109 = false;
    bool local_110 = false;
    bool local_111 = false;
    int j_10 = 0;
    bool local_112 = false;
    bool local_113 = false;
    bool local_114 = false;
    bool local_115 = false;
    vec3 pa = vec3(0.0);
    vec3 pb = vec3(0.0);
    bool local_116 = false;
    bool local_117 = false;
    bool local_118 = false;
    bool local_119 = false;
    bool local_120 = false;
    bool local_121 = false;
    vec3 outc = vec3(0.0);
    vec2 uv_4 = in_1.uv;
    float _e5 = _group_0_binding_4_fs.resolution.x;
    float _e9 = _group_0_binding_4_fs.resolution.y;
    float aspect = (_e5 / _e9);
    float _e11 = now();
    vec4 _e14 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e14.xyz;
    vec3 _e16 = target_pos();
    vec3 crel = (_e16 - cam_6);
    float _e18 = intensity_v();
    float _e19 = seed_v();
    float dark = (smoothstep(0.0, 1.5, _e11) * (1.0 - smoothstep(20.05, PK_END, _e11)));
    float charge = (smoothstep(4.19, PK_MERGE, _e11) * float((_e11 < PK_FALL)));
    float unstable = (smoothstep(PK_SHAKE, PK_MERGE, _e11) * float((_e11 < PK_MERGE)));
    float merge_t = (_e11 - PK_MERGE);
    bool merged = (merge_t > 0.0);
    float burn = (smoothstep(PK_DROP, 8.45, _e11) * (1.0 - smoothstep(18.05, 18.449999, _e11)));
    float hit_t = (_e11 - PK_HIT);
    float bt_1 = (_e11 - PK_BURST);
    bool burst = (bt_1 > 0.0);
    float mt_1 = (_e11 - PK_POP);
    bool popped = (mt_1 > 0.0);
    float flash = ((((burst ? exp((-(bt_1) * 5.0)) : 0.0) + (merged ? (exp((-(merge_t) * 9.0)) * 0.3) : 0.0)) + (popped ? (exp((-(mt_1) * 9.0)) * 0.4) : 0.0)) + ((hit_t > 0.0) ? (exp((-(hit_t) * 12.0)) * 0.25) : 0.0));
    float after = (1.0 - smoothstep(27.65, 30.15, _e11));
    float power = (1.0 - smoothstep(PK_CUT, 18.449999, _e11));
    vec4 _e111 = wing_dirs();
    vec2 tw_1 = _e111.xy;
    vec3 rn = normalize(vec3((-(tw_1.x) * PK_RING_TILT), 1.0, (-(tw_1.y) * PK_RING_TILT)));
    vec3 re1_ = normalize(cross(rn, vec3(0.0, 0.0, 1.0)));
    vec3 re2_ = cross(rn, re1_);
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            int _e206 = i_15;
            i_15 = (_e206 + 1);
        }
        loop_init_12 = false;
        int _e142 = i_15;
        if ((_e142 < PK_N)) {
        } else {
            break;
        }
        {
            int _e145 = i_15;
            int _e147 = i_15;
            vec4 _e148 = pk_emitter(_e147, _e19);
            em[_e145] = _e148;
            int _e149 = i_15;
            int _e151 = i_15;
            float _e154 = em[_e151].w;
            int _e156 = i_15;
            float _e157 = pk_bolt_light((_e11 - _e154), _e156, _e19, _e11);
            blt[_e149] = (_e157 * power);
            float _e159 = strike_fl;
            int _e160 = i_15;
            float _e162 = blt[_e160];
            strike_fl = (_e159 + max((_e162 - 1.0), 0.0));
            int _e168 = i_15;
            vec4 _e170 = em[_e168];
            vec3 fv = (_e170.xyz - _e16);
            int _e173 = i_15;
            fa[_e173] = atan(dot(fv, re2_), dot(fv, re1_));
            int _e178 = i_15;
            float _e181 = em[_e178].w;
            float lt = ((_e11 - _e181) - PK_SHOOT);
            float _e185 = fed;
            fed = (_e185 + smoothstep(-0.1, 0.2, lt));
            float _e190 = lock;
            if ((lt > 0.0)) {
                local_64 = (_e11 < PK_CUT);
            } else {
                local_64 = false;
            }
            bool _e202 = local_64;
            lock = (_e190 + (_e202 ? exp((-(lt) * 7.0)) : 0.0));
        }
    }
    float tight = smoothstep(PK_SHAKE, PK_MERGE, _e11);
    float crush = clamp((((_e11 - PK_CUT) - 0.1) / 0.4), 0.0, 1.0);
    float RR = ((mix(PK_RING_R, PK_RING_T, (tight * tight)) * (1.0 + ((0.015 * sin((_e11 * 9.0))) * burn))) * (1.0 - (crush * crush)));
    float fall = clamp(((_e11 - PK_FALL) / 0.39999962), 0.0, 1.0);
    vec3 NX0_ = ((crel + vec3(0.0, 300.0, 0.0)) + ((vec3(sin((_e11 * 41.0)), sin(((_e11 * 37.0) + 1.0)), cos((_e11 * 43.0))) * 2.5) * unstable));
    vec3 NX = (NX0_ - vec3(0.0, ((294.0 * fall) * fall), 0.0));
    float fuse = smoothstep(7.2, PK_MERGE, _e11);
    float _e290 = lock;
    float Rn = ((((((fuse * (6.0 + (8.0 * (merged ? exp((-(merge_t) * 3.0)) : 0.0)))) * (1.0 - crush)) + ((14.0 * crush) * crush)) + ((2.0 * _e290) * fuse)) * ((0.94 + (0.06 * sin((_e11 * 31.0)))) + (0.04 * sin((_e11 * 53.0))))) * float(!(popped)));
    float _e312 = fed;
    float glow_n = (((clamp((_e312 / 7.0), 0.0, 1.0) * ((0.5 + (0.7 * charge)) + (0.6 * burn))) * (1.0 - crush)) * float(!(popped)));
    float spin = (((_e11 * 1.5) + ((((9.0 * charge) * charge) * charge) * max(((_e11 - PK_IGN0_) - PK_SHOOT), 0.0))) + ((6.0 * burn) * max((_e11 - PK_DROP), 0.0)));
    vec4 _e354 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = _e354.xyz;
    float day_2 = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    vec3 _e362 = project_rel(crel);
    vec3 _e363 = project_rel(NX);
    float _e364 = depth_at(uv_4);
    bool _e365 = is_sky(_e364);
    vec3 _e368 = world_offset(uv_4, (_e365 ? 0.5 : _e364));
    vec3 p0_1 = (cam_6 + _e368);
    if ((_e363.z > 0.0)) {
        local_65 = (glow_n > 0.01);
    } else {
        local_65 = false;
    }
    bool _e381 = local_65;
    if (_e381) {
        vec3 _e383 = world_offset(uv_4, RAY_DEPTH);
        vec3 r0d = normalize(_e383);
        float dn0_ = dot(r0d, rn);
        float tp0_ = (dot(NX0_, rn) / ((abs(dn0_) < 0.0001) ? 0.0001 : dn0_));
        if ((tp0_ > 0.0)) {
            float in_2 = clamp((1.0 - (length(((r0d * tp0_) - NX0_)) / max(RR, 1.0))), 0.0, 1.0);
            vec2 dv_1 = (uv_4 - _e363.xy);
            float tw_2 = (((in_2 * in_2) * ((0.04 + (0.08 * charge)) + (0.1 * unstable))) * glow_n);
            vec2 _e416 = off_2;
            float _e442 = gnoise2_(((uv_4 * 90.0) + vec2(0.0, (_e11 * 3.0))));
            float _e450 = gnoise2_(((uv_4 * 90.0) + vec2(17.0, (_e11 * 2.5))));
            off_2 = (((_e416 - ((((dv_1 * in_2) * in_2) * ((0.05 + (0.08 * charge)) + (0.1 * unstable))) * glow_n)) + (vec2(-(dv_1.y), dv_1.x) * tw_2)) + ((((vec2(_e442, _e450) - vec2(0.5)) * 0.004) * in_2) * glow_n));
            vec2 _e460 = off_2;
            off_2 = (_e460 * _e18);
        }
    }
    if ((_e362.z > 0.0)) {
        local_66 = !(_e365);
    } else {
        local_66 = false;
    }
    bool _e469 = local_66;
    if (_e469) {
        float r0_3 = length((p0_1.xz - _e16.xz));
        if (burst) {
            float _e474 = pk_shock_r(bt_1);
            float m_7 = ((exp(-(pow(((r0_3 - _e474) / 7.0), 2.0))) + ((0.5 * exp(-(pow(((r0_3 - (_e474 * 0.8)) / 5.0), 2.0)))) * sin(((r0_3 * 0.15) - (bt_1 * 20.0))))) * exp((-(bt_1) * 0.4)));
            vec2 _e506 = off_2;
            off_2 = (_e506 + (((normalize(((uv_4 - _e362.xy) + vec2(1e-5))) * m_7) * 0.03) * _e18));
        }
        if (popped) {
            float _e518 = pk_pop_r(mt_1);
            vec2 _e519 = off_2;
            off_2 = (_e519 + ((((normalize(((uv_4 - _e362.xy) + vec2(1e-5))) * exp(-(pow(((r0_3 - _e518) / 6.0), 2.0)))) * exp((-(mt_1) * 0.6))) * 0.02) * _e18));
        }
    }
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e613 = i_16;
            i_16 = (_e613 + 1);
        }
        loop_init_13 = false;
        int _e545 = i_16;
        if ((_e545 < PK_N)) {
        } else {
            break;
        }
        {
            int _e548 = i_16;
            float _e551 = em[_e548].w;
            float rt_1 = (_e11 - ((_e551 - PK_RAISE) + PK_STRUGGLE));
            if ((rt_1 > 0.0)) {
                local_67 = (rt_1 < 2.0);
            } else {
                local_67 = false;
            }
            bool _e564 = local_67;
            if (_e564) {
                local_68 = !(_e365);
            } else {
                local_68 = false;
            }
            bool _e569 = local_68;
            if (_e569) {
                int _e570 = i_16;
                vec4 _e572 = em[_e570];
                vec3 _e575 = project_rel((_e572.xyz - cam_6));
                int _e577 = i_16;
                vec4 _e579 = em[_e577];
                float rr_2 = length((p0_1.xz - _e579.xz));
                float rs_5 = (260.0 * sqrt(rt_1));
                if ((_e575.z > 0.0)) {
                    vec2 _e589 = off_2;
                    off_2 = (_e589 + ((((normalize(((uv_4 - _e575.xy) + vec2(1e-5))) * exp(-(pow(((rr_2 - rs_5) / 14.0), 2.0)))) * exp((-(rt_1) * 1.8))) * 0.012) * _e18));
                }
            }
        }
    }
    if ((burn > 0.001)) {
        local_69 = (_e362.z > 0.0);
    } else {
        local_69 = false;
    }
    bool _e624 = local_69;
    if (_e624) {
        float m_8 = exp((-(length(((uv_4 - _e362.xy) * vec2(aspect, 1.0)))) / 0.1));
        float _e645 = gnoise2_(((uv_4 * vec2(120.0, 45.0)) + vec2(0.0, (-(_e11) * 8.0))));
        float _e656 = gnoise2_(((uv_4 * vec2(120.0, 45.0)) + vec2(31.0, (-(_e11) * 7.0))));
        vec2 hw_1 = (vec2(_e645, _e656) - vec2(0.5));
        vec2 _e661 = off_2;
        off_2 = (_e661 + ((((hw_1 * 0.006) * m_8) * burn) * _e18));
    }
    vec2 _e668 = off_2;
    vec2 uv2_1 = clamp((uv_4 + _e668), vec2(0.002), vec2(0.998));
    float _e675 = depth_at(uv2_1);
    bool _e676 = is_sky(_e675);
    sky_5 = _e676;
    bool _e680 = sky_5;
    vec3 _e683 = world_offset(uv2_1, (_e680 ? 0.5 : _e675));
    bool _e685 = sky_5;
    scene_len_5 = (!(_e685) ? length(_e683) : 1000000000.0);
    vec3 _e691 = world_offset(uv2_1, RAY_DEPTH);
    vec3 rd_13 = normalize(_e691);
    vec3 _e694 = world_offset(uv_4, RAY_DEPTH);
    vec3 rdb_1 = normalize(_e694);
    vec3 P_2 = (cam_6 + _e683);
    bool _e697 = sky_5;
    if (!(_e697)) {
        local_70 = (abs(((P_2.y - CLOUD_Y) - 2.0)) < 6.0);
    } else {
        local_70 = false;
    }
    bool _e710 = local_70;
    cloud_2 = _e710;
    float ca_1 = ((flash * 0.015) * _e18);
    vec2 ca_dir = ((uv2_1 - vec2(0.5)) * ca_1);
    vec4 _e723 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((uv2_1 + ca_dir))), 0.0);
    vec4 _e728 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv2_1)), 0.0);
    vec4 _e734 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((uv2_1 - ca_dir))), 0.0);
    vec3 _e737 = srgb_to_linear(vec3(_e723.x, _e728.y, _e734.z));
    col = _e737;
    vec3 night = (vec3(0.004, 0.007, 0.022) + (((vec3(0.03, 0.05, 0.16) * exp((-(abs(rd_13.y)) / 0.06))) * power) * clamp((_e11 - PK_IGN0_), 0.0, 1.0)));
    bool _e760 = sky_5;
    if (_e760) {
        vec3 _e761 = col;
        col = mix(_e761, night, ((0.88 * dark) * _e18));
    } else {
        vec3 _e766 = col;
        col = (_e766 * (1.0 - ((0.62 * dark) * _e18)));
    }
    bool _e773 = cloud_2;
    if (_e773) {
        local_71 = merged;
    } else {
        local_71 = false;
    }
    bool _e777 = local_71;
    if (_e777) {
        float dcl = length((P_2.xz - (NX + cam_6).xz));
        float Rh = (1100.0 * (1.0 - exp((-(merge_t) * 0.9))));
        vec3 _e791 = col;
        col = mix(_e791, ((night * dark) + (vec3(0.2, 0.3, 0.5) * (1.0 - dark))), ((smoothstep(Rh, (Rh - 90.0), dcl) * 0.95) * _e18));
        vec3 _e808 = col;
        col = (_e808 + ((((PK_HOT * exp(-(pow(((dcl - Rh) / 45.0), 2.0)))) * 0.5) * exp((-(merge_t) * 0.5))) * _e18));
    }
    float _e832 = scene_len_5;
    near_t = _e832;
    vec4 _e844 = _group_0_binding_4_fs.fog_color;
    vec3 _e846 = srgb_to_linear(_e844.xyz);
    vec3 hazec = ((_e846 * (0.3 + (0.7 * day_2))) * (1.0 - (0.8 * dark)));
    vec3 amb_t = (mix(vec3(0.012, 0.018, 0.045), vec3(0.2, 0.24, 0.32), day_2) * (1.0 - (0.7 * dark)));
    vec3 sun_c_1 = ((vec3(1.6, 1.5, 1.35) * day_2) * (1.0 - (0.85 * dark)));
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e2012 = i_17;
            i_17 = (_e2012 + 1);
        }
        loop_init_14 = false;
        int _e883 = i_17;
        if ((_e883 < PK_N)) {
        } else {
            break;
        }
        {
            int _e886 = i_17;
            vec4 e_5 = em[_e886];
            int _e889 = i_17;
            float fi_12 = float(_e889);
            float r0_4 = (e_5.w - PK_RAISE);
            float bt0_ = (_e11 - (r0_4 - PK_BULGE));
            int _e897 = i_17;
            tS[_e897] = vec4((e_5.xyz - cam_6), 0.0);
            int _e903 = i_17;
            tst[_e903] = vec4(-99.0, 0.0, 0.0, 0.0);
            if ((bt0_ <= 0.0)) {
                continue;
            }
            float s_23 = (_e11 - r0_4);
            float tb_2 = (s_23 - PK_STRUGGLE);
            vec2 _e915 = pk_rise(s_23);
            vec3 S0_ = (e_5.xyz - cam_6);
            float ds = length(S0_);
            vec3 sdir = (S0_ / vec3(ds));
            float et_2 = (_e11 - e_5.w);
            float c_28 = (1.0 - dot(rd_13, sdir));
            float sb_1 = smoothstep(0.0, PK_BULGE, bt0_);
            float shk = (_e915.y + ((0.5 * sb_1) * float((s_23 < 0.0))));
            vec3 S_2 = (S0_ + ((vec3((sin(((_e11 * 43.0) + (fi_12 * 1.3))) + (0.5 * sin(((_e11 * 71.0) + fi_12)))), 0.0, (sin(((_e11 * 37.0) + (fi_12 * 2.1))) + (0.5 * sin(((_e11 * 67.0) + (fi_12 * 0.7)))))) * shk) * 0.6));
            int _e971 = i_17;
            float _e975 = mh(uint(_e971), uint(_e19), 35u);
            float la = (_e975 * TAU);
            int _e981 = i_17;
            float _e985 = mh(uint(_e981), uint(_e19), 36u);
            vec2 lean_2 = ((vec2(cos(la), sin(la)) * (((0.05 + (0.02 * _e985)) * (1.0 - smoothstep(PK_STRUGGLE, 1.7, s_23))) + (0.004 * shk))) * float((s_23 > 0.0)));
            float sk_1 = clamp((((_e11 - PK_CUT) - 1.5) / 3.5), 0.0, 1.0);
            float lift_3 = (((PK_TOWER_H * _e915.x) * (1.0 - (sk_1 * sk_1))) + (((sin((_e11 * 31.0)) * shk) * 0.3) * float((s_23 > 0.0))));
            float lit_4 = (smoothstep(-0.5, 0.15, et_2) * power);
            float wake_2 = (smoothstep(0.0, 0.5, tb_2) * power);
            float fire = ((et_2 > PK_SHOOT) ? exp((-((et_2 - PK_SHOOT)) * 2.2)) : 0.0);
            int _e1047 = i_17;
            tS[_e1047] = vec4(S_2, lift_3);
            int _e1050 = i_17;
            tst[_e1050] = vec4(s_23, sb_1, lit_4, wake_2);
            float low = exp((-(abs(((rd_13.y - sdir.y) - 0.05))) / 0.07));
            vec3 _e1063 = add_2;
            bool _e1086 = sky_5;
            if (!(_e1086)) {
                float _e1090 = scene_len_5;
                local_72 = (_e1090 > (ds * 0.6));
            } else {
                local_72 = true;
            }
            bool _e1095 = local_72;
            add_2 = (_e1063 + (((((PK_ARC * ((exp((-(c_28) / 0.004)) * 0.6) + (exp((-(c_28) / 0.02)) * 0.08))) * low) * ((0.5 * fire) + (0.08 * lit_4))) * (_e1095 ? 1.0 : 0.15)) * _e18));
            vec3 _e1107 = ray_seg(rd_13, S0_, (S0_ + vec3(0.0, 450.0, 0.0)));
            if ((_e1107.x > 264.0)) {
                continue;
            }
            float haze_3 = (1.0 - exp((-(ds) / 6000.0)));
            if ((tb_2 < 0.3)) {
                vec3 Cd = (S0_ + vec3(0.0, ((((34.0 * sb_1) * sb_1) + (8.0 * clamp((s_23 / PK_STRUGGLE), 0.0, 1.0))) - 150.0), 0.0));
                float tcd = dot(Cd, rd_13);
                float dc2_ = (dot(Cd, Cd) - (tcd * tcd));
                if ((tcd > 0.0)) {
                    local_73 = (dc2_ < (150.0 * 150.0));
                } else {
                    local_73 = false;
                }
                bool _e1145 = local_73;
                if (_e1145) {
                    float td_1 = (tcd - sqrt(((150.0 * 150.0) - dc2_)));
                    vec3 pd = ((rd_13 * td_1) - Cd);
                    if ((((pd.y + Cd.y) - S0_.y) > -0.5)) {
                        bool _e1161 = sky_5;
                        if (!(_e1161)) {
                            float _e1165 = scene_len_5;
                            local_75 = (td_1 < (_e1165 + 6.0));
                        } else {
                            local_75 = true;
                        }
                        bool _e1170 = local_75;
                        local_74 = _e1170;
                    } else {
                        local_74 = false;
                    }
                    bool _e1172 = local_74;
                    if (_e1172) {
                        float _e1175 = near_t;
                        local_76 = (td_1 < _e1175);
                    } else {
                        local_76 = false;
                    }
                    bool _e1178 = local_76;
                    if (_e1178) {
                        vec3 nd = (pd / vec3(150.0));
                        float ang_6 = atan(nd.z, nd.x);
                        float pw = ((td_1 * 0.0013) / 5.0);
                        float w1_ = max(0.007, (pw * 0.7));
                        float w2_ = max(0.005, (pw * 0.5));
                        float _e1206 = gnoise2_((vec2((ang_6 * 9.0), (nd.y * 30.0)) + vec2((fi_12 * 5.0))));
                        float cn = abs((_e1206 - 0.5));
                        float _e1221 = gnoise2_((vec2((ang_6 * 23.0), (nd.y * 70.0)) + vec2((fi_12 * 3.0), 9.0)));
                        float cn2_ = abs((_e1221 - 0.5));
                        float open = (sb_1 * (1.0 - smoothstep(0.0, 0.3, tb_2)));
                        float cracks = (((exp((-(cn) / w1_)) * pow((0.007 / w1_), 1.5)) + (((0.5 * exp((-(cn2_) / w2_))) * pow((0.005 / w2_), 1.5)) * clamp((s_23 * 2.0), 0.0, 1.0))) * open);
                        float torn = (((exp((-(cn) / (w1_ * 6.0))) * 0.7) + (smoothstep(0.985, 0.995, nd.y) * clamp((s_23 * 3.0), 0.0, 1.0))) * open);
                        float slope = (0.55 + (0.6 * clamp(dot(nd, vec3(0.28221625, 0.94072086, 0.18814416)), 0.0, 1.0)));
                        vec3 land = (((vec3(0.12, 0.15, 0.08) * (0.25 + (0.75 * day_2))) * (1.0 - (0.55 * dark))) * slope);
                        vec3 dome_1 = mix(land, ((vec3(0.06, 0.048, 0.038) * (0.3 + (0.6 * day_2))) * (1.0 - (0.5 * dark))), clamp(torn, 0.0, 1.0));
                        near_t = td_1;
                        vec3 _e1313 = col;
                        near_col = mix(dome_1, _e1313, (clamp((td_1 / 2500.0), 0.0, 1.0) * 0.85));
                        vec3 _e1325 = pk_heat((0.45 + (0.35 * clamp(cracks, 0.0, 1.0))));
                        near_add = (((_e1325 * cracks) * (0.4 + (1.2 * clamp(s_23, 0.0, 1.0)))) * _e18);
                        near_a = open;
                    }
                }
            }
            if ((lift_3 > 1.0)) {
                int _e1338 = i_17;
                float _e1342 = mh(uint(_e1338), uint(_e19), 37u);
                float rot_3 = ((fi_12 * 0.9) + (_e1342 * 1.0));
                pk_lift_g = lift_3;
                pk_heap_g = (smoothstep(0.0, 0.4, tb_2) * (1.0 - smoothstep(19.65, 23.65, _e11)));
                float _e1357 = near_t;
                vec2 _e1358 = pk_tower(S_2, lift_3, lean_2, rot_3, rd_13, _e1357);
                if ((_e1358.x > 0.0)) {
                    vec3 X_4 = (rd_13 * _e1358.x);
                    vec3 _e1364 = pk_tlocal(X_4, S_2, lift_3, lean_2, rot_3);
                    vec3 _e1370 = pk_tnormal(_e1364, max(0.4, (_e1358.x * 0.0008)));
                    float cr_1 = cos(rot_3);
                    float sr = sin(rot_3);
                    vec3 n_9 = normalize(vec3(((cr_1 * _e1370.x) + (sr * _e1370.z)), _e1370.y, ((-(sr) * _e1370.x) + (cr_1 * _e1370.z))));
                    float m_9 = _e1358.y;
                    float yp = _e1364.y;
                    vec2 _e1392 = pk_fold(_e1364.xz, 6.0, 0.5235988);
                    float course = floor((yp / 17.0));
                    float pu = ((_e1392.y / 13.0) + (0.5 * (course - (2.0 * floor((course / 2.0))))));
                    if (!((m_9 < 0.5))) {
                        local_77 = (m_9 > 2.5);
                    } else {
                        local_77 = true;
                    }
                    bool _e1433 = local_77;
                    float groove = (max(smoothstep(0.45, 0.49, abs((fract(pu) - 0.5))), smoothstep(0.46, 0.49, abs((fract((yp / 17.0)) - 0.5)))) * float(_e1433));
                    float _e1450 = fh21_(vec2((floor(pu) + (floor((atan(_e1364.z, _e1364.x) * 0.955)) * 17.0)), (course + (fi_12 * 31.0))));
                    float inset_1 = ((step(0.8, _e1450) * float((m_9 < 0.5))) * step(PK_T0_, yp));
                    alb = (((vec3(0.042, 0.046, 0.056) * (0.7 + (0.6 * _e1450))) * (1.0 - (0.6 * groove))) * (1.0 - (0.5 * inset_1)));
                    if ((m_9 > 0.5)) {
                        local_78 = (m_9 < 1.5);
                    } else {
                        local_78 = false;
                    }
                    bool _e1487 = local_78;
                    if (_e1487) {
                        alb = vec3(0.065, 0.066, 0.072);
                    } else {
                        if ((m_9 > 1.5)) {
                            local_79 = (m_9 < 2.5);
                        } else {
                            local_79 = false;
                        }
                        bool _e1499 = local_79;
                        if (_e1499) {
                            alb = vec3(0.06, 0.062, 0.075);
                        } else {
                            if ((m_9 > 2.5)) {
                                local_80 = (m_9 < 3.5);
                            } else {
                                local_80 = false;
                            }
                            bool _e1511 = local_80;
                            if (_e1511) {
                                alb = (vec3(0.038, 0.04, 0.05) * (0.85 + (0.3 * _e1450)));
                            } else {
                                if ((m_9 > 5.5)) {
                                    float _e1530 = gnoise2_((_e1364.xz * 0.3));
                                    alb = (vec3(0.075, 0.062, 0.05) * (0.6 + (0.6 * _e1530)));
                                }
                            }
                        }
                    }
                    vec2 _e1539 = pk_tsdf((_e1364 + (_e1370 * 6.0)));
                    float ao = (0.3 + (0.7 * clamp((_e1539.x / 6.0), 0.0, 1.0)));
                    vec4 _e1550 = _group_0_binding_4_fs.sun;
                    vec3 L_3 = _e1550.xyz;
                    vec3 Lr = normalize((NX - X_4));
                    vec3 Lb = normalize((crel - X_4));
                    vec3 qe = (vec3(0.0, 397.0, 0.0) - _e1364);
                    float de2_ = dot(qe, qe);
                    float emi = ((((((0.3 * lit_4) + (3.0 * fire)) + (0.1 * wake_2)) * 900.0) / (900.0 + de2_)) * max(dot(_e1370, (qe * inversesqrt(de2_))), 0.0));
                    vec3 _e1582 = pk_heat(0.55);
                    vec3 ringc = (((_e1582 * glow_n) * 0.4) + ((vec3(0.5, 0.7, 1.2) * burn) * 0.3));
                    vec3 _e1606 = pk_heat(0.55);
                    vec3 diff = (((((amb_t * (0.35 + (0.65 * n_9.y))) + (sun_c_1 * max(dot(n_9, L_3), 0.0))) + (((_e1606 * glow_n) * 0.22) * max(dot(n_9, Lr), 0.0))) + (((vec3(0.5, 0.7, 1.2) * burn) * 0.3) * max(dot(n_9, Lb), 0.0))) + (PK_HOT * emi));
                    vec3 spec = (((sun_c_1 * pow(max(dot(n_9, normalize((L_3 - rd_13))), 0.0), 48.0)) * 0.35) + ((ringc * pow(max(dot(n_9, normalize((Lr - rd_13))), 0.0), 24.0)) * 0.6));
                    float rim = (pow((1.0 - max(dot(n_9, -(rd_13)), 0.0)), 5.0) * ((m_9 > 5.5) ? 0.15 : 1.0));
                    vec3 _e1665 = alb;
                    tc = (((((_e1665 * diff) * ao) * (0.6 + (0.4 * smoothstep(0.0, 200.0, yp)))) + ((spec * ao) * (1.0 - (0.6 * groove)))) + ((((amb_t * 1.5) + (vec3(0.0095999995, 0.0264, 0.21599999) * (0.2 + lit_4))) * rim) * ao));
                    float yj_1 = (PK_T0_ + (clamp(roundEven(((yp - PK_T0_) / PK_TIER)), 1.0, 5.0) * PK_TIER));
                    float surge = (0.3 + (pow((0.5 + (0.5 * sin((((yp * 0.03) - (_e11 * 10.0)) + fi_12)))), 6.0) * 1.8));
                    float _e1740 = fh21_(vec2((floor((yp / 23.0)) + (floor((atan(_e1364.z, _e1364.x) * 0.955)) * 7.0)), (fi_12 + _e19)));
                    float run = step(0.55, _e1740);
                    glow_1 = 0.0;
                    if ((m_9 < 0.5)) {
                        glow_1 = (((exp(-(pow((((yp - yj_1) - 3.6) / 0.8), 2.0))) * 0.7) + (((exp(-(pow((_e1392.y / 0.7), 2.0))) * run) * step(PK_T0_, yp)) * 0.6)) + ((inset_1 * exp(-(pow(((fract((yp / 17.0)) - 0.5) / 0.04), 2.0)))) * 0.5));
                    } else {
                        if ((m_9 > 2.5)) {
                            local_81 = (m_9 < 3.5);
                        } else {
                            local_81 = false;
                        }
                        bool _e1794 = local_81;
                        if (_e1794) {
                            vec2 _e1798 = pk_fold(_e1364.xz, 3.0, 0.0);
                            glow_1 = ((exp(-(pow((((104.0 - (0.38 * yp)) - _e1798.x) / 1.2), 2.0))) * smoothstep(0.0, 20.0, yp)) * 0.9);
                        } else {
                            if ((m_9 > 1.5)) {
                                local_82 = (m_9 < 2.5);
                            } else {
                                local_82 = false;
                            }
                            bool _e1824 = local_82;
                            if (_e1824) {
                                glow_1 = (((exp(-(pow(((length(_e1364.xz) - 37.0) / 1.0), 2.0))) * smoothstep(356.0, 350.0, yp)) * 1.2) + ((exp(-(pow(((length(_e1364.xz) - 25.0) / 1.0), 2.0))) * smoothstep(356.0, 350.0, yp)) * 0.6));
                            }
                        }
                    }
                    if ((m_9 > 5.5)) {
                        float _e1867 = gnoise2_(((_e1364.xz * 0.12) + vec2((fi_12 * 7.0))));
                        float cn_1 = abs((_e1867 - 0.5));
                        glow_1 = ((exp((-(cn_1) / 0.015)) * 0.35) * (1.0 - smoothstep(0.0, 6.0, tb_2)));
                    }
                    float _e1884 = glow_1;
                    em_1 = ((((PK_HOT * _e1884) * surge) * ((0.12 * wake_2) + lit_4)) * 0.9);
                    if ((m_9 > 4.5)) {
                        local_83 = (m_9 < 5.5);
                    } else {
                        local_83 = false;
                    }
                    bool _e1901 = local_83;
                    if (_e1901) {
                        em_1 = ((PK_WHITE * (((0.15 * wake_2) + (0.8 * lit_4)) + (2.5 * fire))) + ((PK_HOT * ((0.3 * wake_2) + lit_4)) * (0.6 + (0.4 * rim))));
                        tc = vec3(0.02, 0.03, 0.06);
                    }
                    float _e1937 = gnoise2_(vec2((atan(_e1364.z, _e1364.x) * 11.0), ((yp * 0.012) + fi_12)));
                    float earth = ((clamp(((smoothstep((348.6 - 30.0), (348.6 + 10.0), yp) * ((tb_2 > 0.0) ? clamp(((1.0 - (tb_2 * 0.35)) - ((1.0 - _e1937) * 0.7)), 0.0, 1.0) : 1.0)) + (smoothstep(90.0, 0.0, yp) * 0.7)), 0.0, 1.0) * 0.9) * float((m_9 < 5.5)));
                    vec3 _e1971 = tc;
                    tc = mix(_e1971, ((((vec3(0.07, 0.056, 0.042) * (0.6 + (0.5 * _e1937))) * (0.3 + (0.6 * day_2))) * (1.0 - (0.4 * dark))) * (0.5 + (0.5 * ao))), earth);
                    vec3 _e1997 = em_1;
                    em_1 = (_e1997 * (1.0 - earth));
                    near_t = _e1358.x;
                    vec3 _e2002 = tc;
                    near_col = mix(_e2002, hazec, haze_3);
                    vec3 _e2004 = em_1;
                    near_add = ((_e2004 * (1.0 - (haze_3 * 0.7))) * _e18);
                    near_a = 1.0;
                }
            }
        }
    }
    float _e2015 = near_a;
    if ((_e2015 > 0.0)) {
        vec3 _e2018 = col;
        vec3 _e2019 = near_col;
        float _e2020 = near_a;
        col = mix(_e2018, _e2019, _e2020);
        vec3 _e2022 = add_2;
        float _e2023 = near_a;
        vec3 _e2027 = near_add;
        add_2 = ((_e2022 * (1.0 - _e2023)) + _e2027);
        float _e2029 = near_t;
        scene_len_5 = _e2029;
        float _e2030 = near_a;
        if ((_e2030 > 0.5)) {
            sky_5 = false;
            cloud_2 = false;
            solid = true;
        }
    }
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            int _e2045 = i_18;
            i_18 = (_e2045 + 1);
        }
        loop_init_15 = false;
        int _e2039 = i_18;
        if ((_e2039 < PK_N)) {
        } else {
            break;
        }
        {
            int _e2042 = i_18;
            int _e2044 = i_18;
            order[_e2042] = _e2044;
        }
    }
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            int _e2100 = i_19;
            i_19 = (_e2100 + 1);
        }
        loop_init_16 = false;
        int _e2050 = i_19;
        if ((_e2050 < PK_N)) {
        } else {
            break;
        }
        {
            int _e2053 = i_19;
            j_3 = (_e2053 + 1);
            bool loop_init_17 = true;
            while(true) {
                if (!loop_init_17) {
                    int _e2097 = j_3;
                    j_3 = (_e2097 + 1);
                }
                loop_init_17 = false;
                int _e2057 = j_3;
                if ((_e2057 < PK_N)) {
                } else {
                    break;
                }
                {
                    int _e2060 = j_3;
                    int _e2062 = order[_e2060];
                    vec4 _e2064 = tS[_e2062];
                    int _e2066 = j_3;
                    int _e2068 = order[_e2066];
                    vec4 _e2070 = tS[_e2068];
                    int _e2073 = i_19;
                    int _e2075 = order[_e2073];
                    vec4 _e2077 = tS[_e2075];
                    int _e2079 = i_19;
                    int _e2081 = order[_e2079];
                    vec4 _e2083 = tS[_e2081];
                    if ((dot(_e2064.xyz, _e2070.xyz) > dot(_e2077.xyz, _e2083.xyz))) {
                        int _e2087 = i_19;
                        int o_6 = order[_e2087];
                        int _e2090 = i_19;
                        int _e2092 = j_3;
                        int _e2094 = order[_e2092];
                        order[_e2090] = _e2094;
                        int _e2095 = j_3;
                        order[_e2095] = o_6;
                    }
                }
            }
        }
    }
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            int _e2525 = oi;
            oi = (_e2525 + 1);
        }
        loop_init_18 = false;
        int _e2105 = oi;
        if ((_e2105 < PK_N)) {
        } else {
            break;
        }
        {
            int _e2108 = oi;
            int i_33 = order[_e2108];
            vec4 st_1 = tst[i_33];
            float s_24 = st_1.x;
            if ((s_24 < -1.2)) {
                continue;
            }
            float fi_13 = float(i_33);
            vec4 _e2118 = em[i_33];
            vec3 S0_1 = (_e2118.xyz - cam_6);
            vec4 _e2122 = tS[i_33];
            vec3 S_3 = _e2122.xyz;
            float lift_4 = tS[i_33].w;
            float sb_2 = st_1.y;
            float lit_5 = st_1.z;
            float wake_3 = st_1.w;
            float tb_3 = (s_24 - PK_STRUGGLE);
            float _e2134 = em[i_33].w;
            float et_3 = (_e11 - _e2134);
            float fire_1 = ((et_3 > PK_SHOOT) ? exp((-((et_3 - PK_SHOOT)) * 2.2)) : 0.0);
            vec3 _e2151 = ray_seg(rd_13, S0_1, (S0_1 + vec3(0.0, 650.0, 0.0)));
            if ((_e2151.x > 480.0)) {
                continue;
            }
            vec3 amb_2 = (((vec3(0.4, 0.36, 0.31) * (0.15 + (0.85 * day_2))) * (1.0 - (0.6 * dark))) + (vec3(0.0023999999, 0.0066, 0.053999998) * lit_5));
            vec3 _e2188 = lava_ramp(0.4);
            vec3 dg = ((PK_HOT * ((0.05 * lit_5) + ((0.06 * wake_3) * exp(-(max(tb_3, 0.0)))))) + (((_e2188 * 0.05) * float((s_24 > 0.0))) * exp((-(max(s_24, 0.0)) * 0.8))));
            float _e2203 = scene_len_5;
            bool _e2204 = sky_5;
            vec4 _e2209 = pk_dust(rd_13, S0_1, s_24, sb_2, fi_13, _e19, (_e2204 ? 1000000000.0 : _e2203), in_1.position.xy, amb_2, dg, _e11);
            vec3 _e2210 = col;
            vec3 _e2216 = col;
            col = (((_e2210 * _e2209.w) + (_e2209.xyz * _e18)) + ((_e2216 * (1.0 - _e18)) * (1.0 - _e2209.w)));
            vec3 _e2225 = add_2;
            add_2 = (_e2225 * mix(1.0, _e2209.w, 0.85));
            if ((tb_3 > 0.0)) {
                local_84 = (tb_3 < 6.0);
            } else {
                local_84 = false;
            }
            bool _e2238 = local_84;
            if (_e2238) {
                vec3 _e2247 = ray_seg(rd_13, S0_1, (S0_1 + vec3(0.0, (130.0 * tb_3), 0.0)));
                local_85 = (_e2247.x < ((100.0 * tb_3) + 60.0));
            } else {
                local_85 = false;
            }
            bool _e2255 = local_85;
            if (_e2255) {
                j_4 = 0;
                bool loop_init_19 = true;
                while(true) {
                    if (!loop_init_19) {
                        int _e2383 = j_4;
                        j_4 = (_e2383 + 1);
                    }
                    loop_init_19 = false;
                    int _e2258 = j_4;
                    if ((_e2258 < 14)) {
                    } else {
                        break;
                    }
                    {
                        int _e2261 = j_4;
                        uvec3 _e2266 = pcg3d(uvec3(uint(_e2261), uint(i_33), uint(_e19)));
                        vec3 hv_2 = (vec3(_e2266) * 2.3283064e-10);
                        float az = (hv_2.x * TAU);
                        float vh = (25.0 + (70.0 * hv_2.y));
                        float vy = (45.0 + ((85.0 * hv_2.z) * hv_2.z));
                        vec3 s3_ = (S0_1 + vec3((cos(az) * 40.0), 6.0, (sin(az) * 40.0)));
                        float a1_ = max((tb_3 - 0.05), 0.0);
                        vec3 pa_4 = (s3_ + vec3(((cos(az) * vh) * tb_3), ((vy * tb_3) - ((16.0 * tb_3) * tb_3)), ((sin(az) * vh) * tb_3)));
                        vec3 pb_2 = (s3_ + vec3(((cos(az) * vh) * a1_), ((vy * a1_) - ((16.0 * a1_) * a1_)), ((sin(az) * vh) * a1_)));
                        if ((pa_4.y < (S0_1.y - 2.0))) {
                            continue;
                        }
                        vec3 _e2329 = ray_seg(rd_13, pa_4, pb_2);
                        float wj = (2.0 + (4.5 * hv_2.y));
                        float cov = (smoothstep(1.0, 0.5, (_e2329.x / max(wj, (_e2329.y * 0.0013)))) * (wj / max(wj, (_e2329.y * 0.0013))));
                        float _e2350 = scene_len_5;
                        float _e2353 = scene_len_5;
                        bool _e2360 = sky_5;
                        float vj = (!(_e2360) ? (1.0 - smoothstep((_e2350 - 1.0), (_e2353 + 1.0), _e2329.y)) : 1.0);
                        vec3 _e2364 = col;
                        col = mix(_e2364, (vec3(0.035, 0.03, 0.026) * (0.4 + (0.6 * day_2))), (cov * vj));
                        vec3 _e2376 = add_2;
                        add_2 = (_e2376 * (1.0 - ((cov * vj) * 0.8)));
                    }
                }
            }
            vec3 tip = (S_3 + vec3(0.0, ((lift_4 - PK_TOWER_H) + PK_CORE_Y), 0.0));
            float ct_1 = (1.0 - dot(rd_13, normalize(tip)));
            vec3 _e2398 = add_2;
            float _e2423 = scene_len_5;
            bool _e2424 = sky_5;
            bool _e2425 = cloud_2;
            float _e2426 = pk_occ((length(tip) - 12.0), _e2423, _e2424, _e2425);
            add_2 = (_e2398 + ((((((PK_WHITE * exp((-(ct_1) / 3e-6))) * 0.6) + ((PK_HOT * exp((-(ct_1) / 6e-5))) * 0.4)) * (lit_5 + (2.0 * fire_1))) * _e2426) * _e18));
            float corona = ((smoothstep(-0.7, -0.1, et_3) * (1.0 - smoothstep(PK_SHOOT, 1.64, et_3))) * power);
            if ((corona > 0.01)) {
                j_5 = 0;
                bool loop_init_20 = true;
                while(true) {
                    if (!loop_init_20) {
                        int _e2522 = j_5;
                        j_5 = (_e2522 + 1);
                    }
                    loop_init_20 = false;
                    int _e2444 = j_5;
                    if ((_e2444 < 2)) {
                    } else {
                        break;
                    }
                    {
                        int _e2452 = j_5;
                        uint _e2463 = pcg((((uint(_e19) + (uint(i_33) * 131u)) + (uint(_e2452) * 7u)) + (uint((_e11 * 16.0)) * 1009u)));
                        uvec3 _e2467 = pcg3d(uvec3(_e2463, 3u, 5u));
                        vec3 hv_3 = (vec3(_e2467) * 2.3283064e-10);
                        vec3 a0_ = (tip + vec3(0.0, (6.0 * hv_3.x), 0.0));
                        vec3 dir_2 = normalize(vec3(cos((hv_3.y * TAU)), ((0.6 * hv_3.z) - 0.1), sin((hv_3.y * TAU))));
                        float _e2505 = scene_len_5;
                        bool _e2506 = sky_5;
                        bool _e2507 = cloud_2;
                        vec3 _e2508 = pk_bolt(rd_13, a0_, (a0_ + (dir_2 * (30.0 + (30.0 * hv_3.z)))), 1.0, _e2463, 6, 1.6, 0.0, 0.5, _e11, _e2505, _e2506, _e2507);
                        vec3 _e2509 = add_2;
                        add_2 = (_e2509 + (((((PK_WHITE * _e2508.x) * 0.8) + (PK_HOT * _e2508.y)) * corona) * _e18));
                    }
                }
            }
        }
    }
    vec2 rel2_1 = (P_2.xz - _e16.xz);
    float r_18 = length(rel2_1);
    float dy = (P_2.y - _e16.y);
    bool _e2535 = sky_5;
    if (!(_e2535)) {
        bool _e2539 = solid;
        local_86 = !(_e2539);
    } else {
        local_86 = false;
    }
    bool _e2542 = local_86;
    if (_e2542) {
        float on_ground = (1.0 - smoothstep(25.0, 40.0, dy));
        vec3 pr_1 = ((P_2 - cam_6) - NX0_);
        vec3 pp_1 = (pr_1 - (rn * dot(pr_1, rn)));
        vec3 ql = (pr_1 - ((pp_1 / vec3(max(length(pp_1), 0.001))) * RR));
        vec3 _e2560 = col;
        vec3 _e2561 = col;
        col = (_e2560 + (((((_e2561 * vec3(0.45, 0.6, 0.95)) * glow_n) * 50000.0) / vec3((dot(ql, ql) + 60000.0))) * _e18));
        bool loop_init_21 = true;
        while(true) {
            if (!loop_init_21) {
                int _e2642 = i_20;
                i_20 = (_e2642 + 1);
            }
            loop_init_21 = false;
            int _e2579 = i_20;
            if ((_e2579 < PK_N)) {
            } else {
                break;
            }
            {
                int _e2582 = i_20;
                float _e2584 = blt[_e2582];
                if ((_e2584 > 0.01)) {
                    int _e2587 = i_20;
                    vec4 _e2589 = em[_e2587];
                    vec3 A_2 = ((_e2589.xyz - cam_6) + vec3(0.0, 420.0, 0.0));
                    int _e2597 = i_20;
                    float _e2599 = fa[_e2597];
                    int _e2602 = i_20;
                    float _e2604 = fa[_e2602];
                    vec3 F_1 = (NX0_ + (((re1_ * cos(_e2599)) + (re2_ * sin(_e2604))) * RR));
                    vec3 ab_4 = (F_1 - A_2);
                    vec3 pa_5 = ((P_2 - cam_6) - A_2);
                    float dl = length((pa_5 - (ab_4 * clamp((dot(pa_5, ab_4) / dot(ab_4, ab_4)), 0.0, 1.0))));
                    vec3 _e2620 = col;
                    vec3 _e2621 = col;
                    int _e2627 = i_20;
                    float _e2629 = blt[_e2627];
                    col = (_e2620 + (((((_e2621 * vec3(0.8, 0.85, 1.1)) * _e2629) * 0.2) / vec3((1.0 + ((dl * dl) / 90000.0)))) * _e18));
                }
            }
        }
        vec3 _e2645 = col;
        vec3 _e2646 = col;
        col = (_e2645 + (((((_e2646 * vec3(1.6, 2.2, 3.6)) * burn) * 22000.0) / vec3((((r_18 * r_18) + (dy * dy)) + 7500.0))) * _e18));
        if ((charge > 0.0)) {
            local_87 = (hit_t < 0.5);
        } else {
            local_87 = false;
        }
        bool _e2671 = local_87;
        if (_e2671) {
            float fade = (1.0 - smoothstep(0.0, 0.5, hit_t));
            float _e2682 = mh(uint((_e11 * 24.0)), uint(_e19), 61u);
            float fl_2 = (0.6 + (0.4 * _e2682));
            vec3 _e2687 = add_2;
            add_2 = (_e2687 + ((((((((PK_ARC * exp((-(r_18) / 24.0))) * charge) * charge) * 0.5) * fl_2) * on_ground) * fade) * _e18));
        }
        if (burst) {
            float _e2703 = pk_shock_r(bt_1);
            vec3 _e2704 = add_2;
            add_2 = (_e2704 + ((((vec3(1.74, 2.3200002, 4.4) * exp(-(pow(((r_18 - _e2703) / 4.0), 2.0)))) * exp((-(bt_1) * 3.0))) * on_ground) * _e18));
            vec3 _e2725 = col;
            col = mix(_e2725, ((vec3(0.3, 0.27, 0.24) * (0.3 + (0.7 * day_2))) * (1.0 - (0.5 * dark))), ((((exp(-(pow((((r_18 - _e2703) + 8.0) / 14.0), 2.0))) * 0.45) * exp((-(bt_1) * 0.35))) * on_ground) * _e18));
            float behind = ((smoothstep(_e2703, (_e2703 - 30.0), r_18) * smoothstep((_e2703 - 160.0), (_e2703 - 50.0), r_18)) * exp((-(bt_1) * 0.3)));
            vec3 _e2773 = col;
            col = mix(_e2773, ((vec3(0.16, 0.13, 0.11) * (0.3 + (0.7 * day_2))) * (1.0 - (0.6 * dark))), (((behind * 0.55) * on_ground) * _e18));
        }
        if (popped) {
            float _e2793 = pk_pop_r(mt_1);
            vec3 _e2794 = add_2;
            add_2 = (_e2794 + (((((PK_HOT * exp(-(pow(((r_18 - _e2793) / 3.0), 2.0)))) * exp((-(mt_1) * 3.0))) * 0.8) * on_ground) * _e18));
            vec3 _e2814 = col;
            col = mix(_e2814, ((vec3(0.3, 0.27, 0.24) * (0.3 + (0.7 * day_2))) * (1.0 - (0.5 * dark))), ((((exp(-(pow((((r_18 - _e2793) + 6.0) / 10.0), 2.0))) * 0.35) * exp((-(mt_1) * 0.5))) * on_ground) * _e18));
        }
        if (burst) {
            local_88 = (r_18 < 268.8);
        } else {
            local_88 = false;
        }
        bool _e2853 = local_88;
        if (_e2853) {
            float deep = max(-(dy), 0.0);
            float _e2857 = pk_dig_t(r_18);
            float dug = (_e11 - _e2857);
            float _e2859 = pk_open(rel2_1, r_18, _e11, _e19);
            float fresh_1 = ((exp((-(max(dug, 0.0)) / 7.0)) * smoothstep(1.0, 3.0, deep)) * _e2859);
            float core_4 = (clamp(((deep - 30.0) / 60.0), 0.0, 1.0) * _e2859);
            float _e2882 = gnoise2_(((rel2_1 * 0.11) + vec2(_e19, 0.0)));
            float hotf = clamp((1.0 - ((r_18 - PK_SHAFT) / 200.0)), 0.0, 1.0);
            float th_1 = (0.66 - ((0.22 * hotf) * hotf));
            float mpatch = ((smoothstep(th_1, (th_1 + 0.1), _e2882) * smoothstep(36.0, PK_WALL_D, deep)) * _e2859);
            float bottom = ((smoothstep(107.0, 119.0, deep) * smoothstep(0.42, 0.56, _e2882)) * _e2859);
            float heat = ((max(max((fresh_1 * 0.85), (core_4 * 0.6)), max((mpatch * 0.8), (bottom * 0.9))) * (1.0 - smoothstep(235.20001, 264.0, r_18))) + (burn * exp((-(r_18) / 35.0))));
            float _e2944 = gfbm2_(((rel2_1 * 0.06) + vec2(((P_2.y * 0.2) + (_e11 * 0.05)), _e19)));
            float veins = exp(-(pow(((_e2944 - 0.5) / 0.07), 2.0)));
            float molten = mix((veins * 0.9), 1.0, clamp(((heat * heat) + max(mpatch, bottom)), 0.0, 1.0));
            float _e2969 = gnoise2_(((rel2_1 * 0.15) + vec2((_e11 * 0.3), P_2.y)));
            float hh_1 = ((heat * molten) * (0.8 + (0.4 * _e2969)));
            vec3 _e2975 = add_2;
            vec3 _e2976 = lava_ramp(hh_1);
            add_2 = (_e2975 + (((((_e2976 * smoothstep(0.03, 0.25, (heat * molten))) * on_ground) * after) * 2.6) * _e18));
        }
        float _e2988 = pk_open(rel2_1, r_18, _e11, _e19);
        float unopened = (1.0 - _e2988);
        if (burst) {
            local_89 = (r_18 > PK_SHAFT);
        } else {
            local_89 = false;
        }
        bool _e2996 = local_89;
        if (_e2996) {
            local_90 = (r_18 < 406.0);
        } else {
            local_90 = false;
        }
        bool _e3002 = local_90;
        if (_e3002) {
            local_91 = (unopened > 0.01);
        } else {
            local_91 = false;
        }
        bool _e3008 = local_91;
        if (_e3008) {
            float ang_7 = atan(rel2_1.y, rel2_1.x);
            float _e3019 = mh(99u, uint(_e19), 22u);
            float base_3 = (_e3019 * TAU);
            float x_16 = ((ang_7 - base_3) / 0.5235988);
            int i0_ = int(floor((x_16 - (floor((x_16 / 12.0)) * 12.0))));
            bool loop_init_22 = true;
            while(true) {
                if (!loop_init_22) {
                    int _e3125 = di;
                    di = (_e3125 + 1);
                }
                loop_init_22 = false;
                int _e3035 = di;
                if ((_e3035 <= 1)) {
                } else {
                    break;
                }
                {
                    int _e3038 = di;
                    int i_34 = (((i0_ + _e3038) + PK_CRACKS) % PK_CRACKS);
                    vec2 _e3044 = pk_crack(i_34, _e19);
                    float u_25 = max((r_18 - PK_RIM), 0.0);
                    if ((u_25 > _e3044.y)) {
                        continue;
                    }
                    int j_11 = int(floor((u_25 / PK_SEG)));
                    float f_18 = fract((u_25 / PK_SEG));
                    float _e3059 = pk_crack_off(i_34, j_11, _e19);
                    float _e3062 = pk_crack_off(i_34, (j_11 + 1), _e19);
                    float a_26 = (_e3044.x + mix(_e3059, _e3062, f_18));
                    da = (ang_7 - a_26);
                    float _e3067 = da;
                    float _e3069 = da;
                    da = (_e3067 - (TAU * floor(((_e3069 / TAU) + 0.5))));
                    float _e3077 = da;
                    float lat = (abs(_e3077) * r_18);
                    float hw_2 = (1.0 + (4.5 * (1.0 - (u_25 / _e3044.y))));
                    float _e3088 = pk_crack_front(bt_1);
                    float open_1 = clamp(((_e3088 - u_25) / 6.0), 0.0, 1.0);
                    float c1_ = (((1.0 - smoothstep((hw_2 - 0.4), (hw_2 + 0.8), lat)) + (exp((-(lat) / (hw_2 * 2.5))) * 0.35)) * open_1);
                    float _e3109 = crack;
                    if ((c1_ > _e3109)) {
                        crack = c1_;
                        pulse = pow((0.5 + (0.5 * sin((((u_25 * 0.1) - (_e11 * 5.0)) + float(i_34))))), 4.0);
                    }
                }
            }
            float _e3128 = crack;
            crack = (_e3128 * unopened);
            float _e3130 = crack;
            if ((_e3130 > 0.01)) {
                float _e3141 = pulse;
                float _e3153 = gnoise2_(((rel2_1 * 0.3) + vec2((_e11 * 0.3), 0.0)));
                float hh_2 = (((0.55 + (0.35 * exp((-(bt_1) / 14.0)))) + ((0.25 * _e3141) * power)) * (0.85 + (0.3 * _e3153)));
                vec3 _e3159 = add_2;
                vec3 _e3160 = lava_ramp(hh_2);
                float _e3162 = pulse;
                float _e3168 = crack;
                add_2 = (_e3159 + ((((((_e3160 + (((PK_HOT * _e3162) * 0.4) * power)) * _e3168) * on_ground) * after) * 2.2) * _e18));
            }
        }
    }
    bool _e3176 = cloud_2;
    if (_e3176) {
        vec3 pr_2 = ((P_2 - cam_6) - NX0_);
        vec3 pp_2 = (pr_2 - (rn * dot(pr_2, rn)));
        float dn_3 = length((pr_2 - ((pp_2 / vec3(max(length(pp_2), 0.001))) * RR)));
        vec3 _e3190 = add_2;
        vec3 _e3192 = pk_heat(0.4);
        add_2 = (_e3190 + ((_e3192 * (((glow_n * 0.45) * exp((-(dn_3) / 140.0))) + ((burn * 0.12) * exp((-(length(rel2_1)) / 80.0))))) * _e18));
        bool loop_init_23 = true;
        while(true) {
            if (!loop_init_23) {
                int _e3275 = i_21;
                i_21 = (_e3275 + 1);
            }
            loop_init_23 = false;
            int _e3214 = i_21;
            if ((_e3214 < PK_N)) {
            } else {
                break;
            }
            {
                int _e3217 = i_21;
                float _e3219 = blt[_e3217];
                if ((_e3219 > 0.01)) {
                    int _e3222 = i_21;
                    vec4 _e3224 = em[_e3222];
                    vec3 A_3 = ((_e3224.xyz - cam_6) + vec3(0.0, 420.0, 0.0));
                    int _e3232 = i_21;
                    float _e3234 = fa[_e3232];
                    int _e3237 = i_21;
                    float _e3239 = fa[_e3237];
                    vec3 F_2 = (NX0_ + (((re1_ * cos(_e3234)) + (re2_ * sin(_e3239))) * RR));
                    vec3 ab_5 = (F_2 - A_3);
                    vec3 pa_6 = ((P_2 - cam_6) - A_3);
                    float dl_1 = length((pa_6 - (ab_5 * clamp((dot(pa_6, ab_5) / dot(ab_5, ab_5)), 0.0, 1.0))));
                    vec3 _e3255 = add_2;
                    int _e3260 = i_21;
                    float _e3262 = blt[_e3260];
                    add_2 = (_e3255 + ((((vec3(0.5, 0.6, 1.2) * _e3262) * 0.35) / vec3((1.0 + ((dl_1 * dl_1) / 40000.0)))) * _e18));
                }
            }
        }
    }
    if ((hit_t > 0.0)) {
        local_92 = !(burst);
    } else {
        local_92 = false;
    }
    bool _e3284 = local_92;
    if (_e3284) {
        float s_25 = pow(clamp((hit_t / 0.5), 0.0, 1.0), 2.2);
        float Rd = (40.0 + (140.0 * s_25));
        vec3 Cd_1 = (crel - vec3(0.0, (Rd * 0.62), 0.0));
        float tcd_1 = dot(Cd_1, rd_13);
        float dc2_1 = (dot(Cd_1, Cd_1) - (tcd_1 * tcd_1));
        if ((tcd_1 > 0.0)) {
            local_93 = (dc2_1 < (Rd * Rd));
        } else {
            local_93 = false;
        }
        bool _e3311 = local_93;
        if (_e3311) {
            local_94 = (dot(Cd_1, Cd_1) > (Rd * Rd));
        } else {
            local_94 = false;
        }
        bool _e3318 = local_94;
        if (_e3318) {
            float td_2 = (tcd_1 - sqrt(((Rd * Rd) - dc2_1)));
            vec3 pd_1 = ((rd_13 * td_2) - Cd_1);
            if ((((pd_1.y + Cd_1.y) - crel.y) > -1.0)) {
                bool _e3334 = sky_5;
                if (!(_e3334)) {
                    float _e3338 = scene_len_5;
                    local_96 = (td_2 < (_e3338 + 4.0));
                } else {
                    local_96 = true;
                }
                bool _e3343 = local_96;
                local_95 = _e3343;
            } else {
                local_95 = false;
            }
            bool _e3345 = local_95;
            if (_e3345) {
                vec3 nd_1 = (pd_1 / vec3(Rd));
                float ang_8 = atan(nd_1.z, nd_1.x);
                float pw_1 = ((td_2 * 0.0013) / max((Rd / 6.0), 1.0));
                float w1_1 = max(0.012, (pw_1 * 0.7));
                float w2_1 = max(0.008, (pw_1 * 0.5));
                float _e3374 = gnoise2_((vec2((ang_8 * 4.0), (nd_1.y * 6.0)) + vec2(_e19)));
                float cn_2 = abs((_e3374 - 0.5));
                float _e3388 = gnoise2_((vec2((ang_8 * 11.0), (nd_1.y * 15.0)) + vec2((_e19 + 7.0))));
                float cn2_1 = abs((_e3388 - 0.5));
                float cracks_1 = (((exp((-(cn_2) / w1_1)) * pow((0.012 / w1_1), 1.5)) + ((0.6 * exp((-(cn2_1) / w2_1))) * pow((0.008 / w2_1), 1.5))) * smoothstep(0.1, 0.8, s_25));
                float torn_1 = (exp((-(cn_2) / (w1_1 * 5.0))) * smoothstep(0.0, 0.6, s_25));
                float top_1 = exp((-((1.0 - nd_1.y)) * 14.0));
                float slope_1 = (0.5 + (0.7 * clamp(dot(nd_1, vec3(0.28221625, 0.94072086, 0.18814416)), 0.0, 1.0)));
                vec3 land_1 = ((((vec3(0.12, 0.15, 0.08) * (0.25 + (0.75 * day_2))) * (1.0 - (0.55 * dark))) * slope_1) * (1.0 + ((1.2 * max(nd_1.y, 0.0)) * glow_n)));
                col = mix(land_1, (vec3(0.05, 0.04, 0.035) * (0.3 + (0.6 * day_2))), clamp(torn_1, 0.0, 1.0));
                vec3 _e3481 = lava_ramp((0.55 + (0.4 * clamp(cracks_1, 0.0, 1.0))));
                add_2 = ((((mix(_e3481, vec3(1.0500001, 1.2, 1.5), 0.3) * cracks_1) * 2.5) + (((PK_HOT * top_1) * 1.5) * s_25)) * _e18);
                float _e3498 = scene_len_5;
                scene_len_5 = min(_e3498, td_2);
            }
        }
    }
    if (burst) {
        local_97 = (bt_1 < 18.0);
    } else {
        local_97 = false;
    }
    bool _e3505 = local_97;
    if (_e3505) {
        float Rw = (120.0 + (520.0 * (1.0 - exp((-(bt_1) * 0.3)))));
        float Hw = (30.0 + (170.0 * (1.0 - exp((-(bt_1) * 0.45)))));
        vec2 c2_ = (cam_6.xz - _e16.xz);
        vec2 v2_1 = rd_13.xz;
        float a2_ = dot(v2_1, v2_1);
        float b2_ = dot(c2_, v2_1);
        float disc_3 = ((b2_ * b2_) - (a2_ * (dot(c2_, c2_) - (Rw * Rw))));
        if ((a2_ > 1e-6)) {
            local_98 = (disc_3 > 0.0);
        } else {
            local_98 = false;
        }
        bool _e3545 = local_98;
        if (_e3545) {
            float sq = sqrt(disc_3);
            bool loop_init_24 = true;
            while(true) {
                if (!loop_init_24) {
                    int _e3618 = s_8;
                    s_8 = (_e3618 + 1);
                }
                loop_init_24 = false;
                int _e3551 = s_8;
                if ((_e3551 < 2)) {
                } else {
                    break;
                }
                {
                    int _e3556 = s_8;
                    float tw_3 = ((-(b2_) + ((_e3556 == 1) ? sq : -(sq))) / a2_);
                    if (!((tw_3 <= 0.0))) {
                        bool _e3567 = sky_5;
                        if (!(_e3567)) {
                            float _e3571 = scene_len_5;
                            local_100 = (tw_3 > _e3571);
                        } else {
                            local_100 = false;
                        }
                        bool _e3574 = local_100;
                        local_99 = _e3574;
                    } else {
                        local_99 = true;
                    }
                    bool _e3576 = local_99;
                    if (_e3576) {
                        continue;
                    }
                    vec3 pw_2 = (cam_6 + (rd_13 * tw_3));
                    float hy = (pw_2.y - _e16.y);
                    float aw = atan((pw_2.z - _e16.z), (pw_2.x - _e16.x));
                    float _e3598 = gfbm2_(vec2(((aw * 7.0) + _e19), ((hy * 0.03) - (bt_1 * 0.3))));
                    float top_2 = (Hw * (0.55 + (0.8 * _e3598)));
                    float _e3604 = dust;
                    dust = max(_e3604, ((smoothstep(top_2, (top_2 * 0.3), hy) * smoothstep(-6.0, 2.0, hy)) * (0.5 + (0.6 * _e3598))));
                }
            }
            float fade_1 = (exp((-(bt_1) / 4.0)) * smoothstep(0.0, 0.3, bt_1));
            vec3 lit_6 = (((vec3(0.2, 0.18, 0.16) * (0.25 + (0.75 * day_2))) * (1.0 - (0.6 * dark))) + (((vec3(0.2, 0.28, 0.5) * burn) * 0.6) * exp((-(Rw) / 500.0))));
            vec3 _e3656 = col;
            float _e3657 = dust;
            col = mix(_e3656, lit_6, ((clamp((_e3657 * fade_1), 0.0, 1.0) * 0.85) * _e18));
            vec3 _e3664 = add_2;
            float _e3665 = dust;
            add_2 = (_e3664 * (1.0 - (clamp((_e3665 * fade_1), 0.0, 1.0) * 0.6)));
        }
    }
    if (burst) {
        local_101 = (bt_1 < 14.0);
    } else {
        local_101 = false;
    }
    bool _e3678 = local_101;
    if (_e3678) {
        float He = (60.0 + (460.0 * (1.0 - exp((-(bt_1) * 0.9)))));
        float Re = (45.0 + (70.0 * (1.0 - exp((-(bt_1) * 0.6)))));
        vec3 _e3703 = ray_seg(rd_13, crel, (crel + vec3(0.0, He, 0.0)));
        if ((_e3703.x < (Re * 1.6))) {
            vec3 X_5 = ((rd_13 * _e3703.y) - crel);
            float side_1 = dot(X_5, normalize((cross(rd_13, vec3(0.0, 1.0, 0.0)) + vec3(0.0001, 0.0, 0.0))));
            float _e3735 = gfbm2_(vec2((((side_1 / Re) * 1.5) + _e19), (((X_5.y / Re) * 0.6) - (bt_1 * 0.8))));
            float shell = ((exp(-(pow(((_e3703.x - (Re * 0.6)) / (Re * 0.5)), 2.0))) * (0.4 + (0.9 * _e3735))) * smoothstep(He, (He * 0.7), X_5.y));
            float dens_1 = (((clamp((shell * 1.1), 0.0, 1.0) * exp((-(max((bt_1 - 5.0), 0.0)) / 3.0))) * (1.0 - smoothstep(11.0, 14.0, bt_1))) * smoothstep((Re * 1.2), (Re * 2.6), length(crel.xz)));
            float _e3783 = scene_len_5;
            float _e3786 = scene_len_5;
            bool _e3793 = sky_5;
            float vis_4 = (!(_e3793) ? (1.0 - smoothstep((_e3783 - 1.0), (_e3786 + 1.0), _e3703.y)) : 1.0);
            vec3 _e3821 = lava_ramp(0.55);
            vec3 lit_7 = ((((vec3(0.09, 0.075, 0.065) * (0.3 + (0.7 * day_2))) * (1.0 - (0.5 * dark))) + ((vec3(0.018, 0.044, 0.12) * burn) * (0.5 + _e3735))) + ((_e3821 * exp((-(max(X_5.y, 0.0)) / 25.0))) * 0.15));
            vec3 _e3833 = col;
            col = mix(_e3833, lit_7, (((dens_1 * 0.9) * vis_4) * _e18));
            vec3 _e3839 = add_2;
            add_2 = (_e3839 * (1.0 - ((dens_1 * 0.5) * vis_4)));
        }
    }
    if (popped) {
        vec3 amb_3 = ((vec3(0.2, 0.19, 0.19) * (0.2 + (0.8 * day_2))) * (1.0 - (0.5 * dark)));
        float _e3860 = scene_len_5;
        bool _e3861 = sky_5;
        vec4 _e3866 = pk_mushroom(rd_13, crel, mt_1, _e19, (_e3861 ? 1000000000.0 : _e3860), in_1.position.xy, amb_3, _e11);
        float f_19 = ((after * smoothstep(0.0, 0.8, mt_1)) * _e18);
        vec3 _e3872 = col;
        vec3 _e3873 = col;
        col = mix(_e3872, ((_e3873 * _e3866.w) + _e3866.xyz), f_19);
        vec3 _e3879 = add_2;
        add_2 = (_e3879 * mix(1.0, _e3866.w, (0.85 * f_19)));
    }
    bool loop_init_25 = true;
    while(true) {
        if (!loop_init_25) {
            int _e4330 = i_22;
            i_22 = (_e4330 + 1);
        }
        loop_init_25 = false;
        int _e3888 = i_22;
        if ((_e3888 < PK_N)) {
        } else {
            break;
        }
        {
            int _e3891 = i_22;
            vec4 e_6 = em[_e3891];
            float et_4 = (_e11 - e_6.w);
            int _e3896 = i_22;
            float Lb_1 = blt[_e3896];
            if (!((et_4 <= 0.0))) {
                local_102 = (Lb_1 < 0.002);
            } else {
                local_102 = true;
            }
            bool _e3907 = local_102;
            if (_e3907) {
                continue;
            }
            int _e3908 = i_22;
            float fi_14 = float(_e3908);
            vec3 A_4 = ((e_6.xyz - cam_6) + vec3(0.0, 406.0, 0.0));
            int _e3917 = i_22;
            float _e3919 = fa[_e3917];
            int _e3922 = i_22;
            float _e3924 = fa[_e3922];
            vec3 F_3 = (NX0_ + (((re1_ * cos(_e3919)) + (re2_ * sin(_e3924))) * RR));
            float _e3930 = pk_lead(et_4, fi_14);
            int _e3934 = i_22;
            uint _e3939 = pcg(((uint(_e19) * 31u) + (uint(_e3934) * 7919u)));
            float tc_4 = (et_4 - PK_SHOOT);
            bool held = (tc_4 > 0.0);
            float rc_4 = ((held ? (2.0 + (2.5 * exp((-(tc_4) * 6.0)))) : 1.0) * _e18);
            float _e3960 = scene_len_5;
            bool _e3961 = sky_5;
            bool _e3962 = cloud_2;
            vec3 _e3963 = pk_bolt(rdb_1, A_4, F_3, _e3930, _e3939, 32, 1.0, (held ? 1.0 : 0.0), rc_4, _e11, _e3960, _e3961, _e3962);
            float gl = (min(Lb_1, 2.0) / max(Lb_1, 0.001));
            c_14 = (((PK_WHITE * _e3963.x) * 1.1) + ((PK_ARC * _e3963.y) * gl));
            if (!(held)) {
                vec3 _e3983 = pk_bolt_at(A_4, F_3, _e3930, _e3939, 32, 1.0);
                float th_2 = max(dot(_e3983, rdb_1), 0.0);
                float dh_1 = length((_e3983 - (rdb_1 * th_2)));
                float wh = max(2.0, (th_2 * 0.0013));
                vec3 _e3994 = c_14;
                float _e4019 = scene_len_5;
                bool _e4020 = sky_5;
                bool _e4021 = cloud_2;
                float _e4022 = pk_occ(th_2, _e4019, _e4020, _e4021);
                c_14 = (_e3994 + ((((((PK_WHITE * exp(-(pow((dh_1 / (wh * 1.2)), 2.0)))) * 1.5) + ((PK_ARC * exp((-(dh_1) / (wh * 6.0)))) * 0.5)) * (2.0 / wh)) * _e4022) * 3.0));
            }
            float br = (held ? (0.5 * exp((-(tc_4) * 7.0))) : 1.0);
            if ((br > 0.01)) {
                j_6 = 0;
                bool loop_init_26 = true;
                while(true) {
                    if (!loop_init_26) {
                        int _e4140 = j_6;
                        j_6 = (_e4140 + 1);
                    }
                    loop_init_26 = false;
                    int _e4039 = j_6;
                    if ((_e4039 < 4)) {
                    } else {
                        break;
                    }
                    {
                        int _e4042 = j_6;
                        uint _e4047 = pcg((_e3939 + (uint(_e4042) * 9541u)));
                        uvec3 _e4051 = pcg3d(uvec3(_e4047, 9u, 1u));
                        vec3 hv_4 = (vec3(_e4051) * 2.3283064e-10);
                        float ub_1 = (0.04 + (0.27 * hv_4.x));
                        float bh = clamp(((min(_e3930, 0.36) - ub_1) / (0.07 + (0.08 * hv_4.y))), 0.0, 1.0);
                        if ((bh <= 0.0)) {
                            continue;
                        }
                        vec3 _e4074 = pk_bolt_at(A_4, F_3, ub_1, _e3939, 32, 1.0);
                        vec3 D_2 = normalize((F_3 - A_4));
                        vec3 e1_5 = normalize(cross(D_2, vec3(0.0, 1.0, 0.0)));
                        vec3 e2_5 = cross(D_2, e1_5);
                        float ba_1 = (hv_4.z * TAU);
                        vec3 dir_3 = normalize((D_2 + (((e1_5 * cos(ba_1)) + (e2_5 * sin(ba_1))) * (0.5 + (0.5 * hv_4.y)))));
                        float lb = (length((F_3 - A_4)) * (0.06 + (0.1 * hv_4.y)));
                        float _e4115 = scene_len_5;
                        bool _e4116 = sky_5;
                        bool _e4117 = cloud_2;
                        vec3 _e4118 = pk_bolt(rdb_1, _e4074, (_e4074 + (dir_3 * lb)), bh, _e4047, 8, 1.5, 0.0, (rc_4 * 0.6), _e11, _e4115, _e4116, _e4117);
                        vec3 _e4119 = c_14;
                        c_14 = (_e4119 + (((((PK_WHITE * _e4118.x) * 0.7) + (((PK_ARC * _e4118.y) * 0.8) * gl)) * br) * (1.0 - (0.6 * _e4118.z))));
                    }
                }
            }
            vec3 _e4146 = ray_seg(rdb_1, A_4, (A_4 + ((F_3 - A_4) * _e3930)));
            vec3 _e4147 = c_14;
            float _e4166 = scene_len_5;
            bool _e4167 = sky_5;
            bool _e4168 = cloud_2;
            float _e4169 = pk_occ(_e4146.y, _e4166, _e4167, _e4168);
            c_14 = (_e4147 + ((((vec3(0.5, 0.55, 1.0) * exp((-(_e4146.x) / max(50.0, (_e4146.y * 0.03))))) * 0.025) * gl) * _e4169));
            ck = vec3(0.0);
            if (held) {
                float tf_1 = max(dot(F_3, rdb_1), 0.0);
                float df_1 = length((F_3 - (rdb_1 * tf_1)));
                float wf = max(5.0, (tf_1 * 0.0016));
                float _e4185 = scene_len_5;
                bool _e4186 = sky_5;
                bool _e4187 = cloud_2;
                float _e4188 = pk_occ(tf_1, _e4185, _e4186, _e4187);
                float fan = (df_1 / max(tf_1, 1.0));
                ck = ((((((PK_WHITE * exp(-(pow((df_1 / (wf * 1.1)), 2.0)))) * 1.4) + ((PK_ARC * exp((-(df_1) / (wf * 3.0)))) * 0.6)) * (5.0 / wf)) + (((PK_ARC * exp((-(fan) / 0.006))) * 0.12) * ((tf_1 > 0.0) ? 1.0 : 0.0))) * _e4188);
                j_7 = 0;
                bool loop_init_27 = true;
                while(true) {
                    if (!loop_init_27) {
                        int _e4317 = j_7;
                        j_7 = (_e4317 + 1);
                    }
                    loop_init_27 = false;
                    int _e4234 = j_7;
                    if ((_e4234 < 3)) {
                    } else {
                        break;
                    }
                    {
                        int _e4237 = j_7;
                        uint _e4248 = pcg(((_e3939 + (uint(_e4237) * 977u)) + (uint((_e11 * 20.0)) * 40503u)));
                        uvec3 _e4252 = pcg3d(uvec3(_e4248, 4u, 2u));
                        vec3 hv_5 = (vec3(_e4252) * 2.3283064e-10);
                        int _e4256 = i_22;
                        float _e4258 = fa[_e4256];
                        float ta_3 = (_e4258 + ((hv_5.x - 0.5) * 0.9));
                        vec3 dir_4 = normalize((((((re1_ * cos(ta_3)) + (re2_ * sin(ta_3))) * RR) + ((rn * (hv_5.y - 0.5)) * 60.0)) - (F_3 - NX0_)));
                        float _e4294 = scene_len_5;
                        bool _e4295 = sky_5;
                        bool _e4296 = cloud_2;
                        vec3 _e4297 = pk_bolt(rdb_1, F_3, (F_3 + (dir_4 * (40.0 + (70.0 * hv_5.z)))), 1.0, _e4248, 7, 1.4, 0.0, (0.8 * _e18), _e11, _e4294, _e4295, _e4296);
                        vec3 _e4298 = ck;
                        ck = (_e4298 + ((((PK_WHITE * _e4297.x) * 0.8) + ((PK_ARC * _e4297.y) * 0.8)) * (1.0 - (_e4297.z * 0.7))));
                    }
                }
            }
            vec3 _e4320 = add_2;
            vec3 _e4321 = c_14;
            vec3 _e4323 = ck;
            add_2 = (_e4320 + (((_e4321 * Lb_1) + (_e4323 * min(Lb_1, 2.5))) * _e18));
        }
    }
    float _e4333 = fed;
    float ring_vis = ((clamp((_e4333 * 2.0), 0.0, 1.0) * (1.0 - smoothstep(18.1, 18.199999, _e11))) * float(!(popped)));
    float tcn = dot(NX, rd_13);
    float lum_n = (Rn / 14.0);
    if ((ring_vis > 0.0)) {
        local_103 = (RR > 1.0);
    } else {
        local_103 = false;
    }
    bool _e4356 = local_103;
    if (_e4356) {
        float dn_4 = dot(rd_13, rn);
        float tpl = (dot(NX0_, rn) / ((abs(dn_4) < 0.0001) ? 0.0001 : dn_4));
        if ((tpl > 0.0)) {
            vec3 X_6 = ((rd_13 * tpl) - NX0_);
            float rr_3 = length(X_6);
            float th_3 = atan(dot(X_6, re2_), dot(X_6, re1_));
            float fp_3 = (max((tpl * 0.0013), 0.3) / max(abs(dn_4), 0.1));
            float rho = (rr_3 - RR);
            float _e4392 = gnoise2_(vec2(((th_3 * 4.0) + (spin * 0.5)), _e19));
            float W = ((24.0 + (10.0 * charge)) * (0.7 + (0.6 * _e4392)));
            if ((rho > ((-(W) - 40.0) - (fp_3 * 4.0)))) {
                local_104 = (rho < (90.0 + (fp_3 * 4.0)));
            } else {
                local_104 = false;
            }
            bool _e4413 = local_104;
            if (_e4413) {
                bool loop_init_28 = true;
                while(true) {
                    if (!loop_init_28) {
                        int _e4522 = i_23;
                        i_23 = (_e4522 + 1);
                    }
                    loop_init_28 = false;
                    int _e4422 = i_23;
                    if ((_e4422 < PK_N)) {
                    } else {
                        break;
                    }
                    {
                        int _e4425 = i_23;
                        float _e4428 = em[_e4425].w;
                        float dt_4 = (_e11 - ((_e4428 + PK_SHOOT) - 0.03));
                        if ((dt_4 <= 0.0)) {
                            continue;
                        }
                        float reach = ((PK_RING_V * dt_4) * (1.0 + (0.6 * dt_4)));
                        int _e4443 = i_23;
                        float _e4445 = fa[_e4443];
                        d_9 = (th_3 - _e4445);
                        float _e4448 = d_9;
                        float _e4450 = d_9;
                        d_9 = (_e4448 - (TAU * floor((_e4450 / TAU))));
                        float _e4456 = lit_1;
                        float _e4461 = d_9;
                        lit_1 = max(_e4456, smoothstep((reach + 0.03), (reach - 0.03), _e4461));
                        float _e4464 = d_9;
                        float _e4465 = d_9;
                        float _e4468 = d_9;
                        float ds_1 = ((_e4468 > 5.8831854) ? (_e4465 - TAU) : _e4464);
                        float _e4472 = lit_soft;
                        lit_soft = max(_e4472, (smoothstep(-0.35, 0.0, ds_1) * smoothstep((reach + 0.35), (reach - 0.05), ds_1)));
                        float _e4483 = lead;
                        float _e4484 = d_9;
                        lead = max(_e4483, (exp(-(pow(((_e4484 - reach) / 0.05), 2.0))) * (1.0 - smoothstep(3.7699115, TAU, reach))));
                        float _e4499 = lead;
                        float _e4500 = d_9;
                        float _e4502 = d_9;
                        lead = max(_e4499, ((exp(-(pow((min(_e4500, (TAU - _e4502)) / 0.04), 2.0))) * (0.35 + (1.5 * exp((-(dt_4) * 4.0))))) * power));
                    }
                }
                float lw = max(2.2, fp_3);
                float edge_3 = (exp(-(pow((rho / lw), 2.0))) * (2.2 / lw));
                float iw = max(1.4, fp_3);
                float inner_1 = (exp(-(pow(((rho + W) / iw), 2.0))) * (1.4 / iw));
                float body = (smoothstep((-(W) - fp_3), (-(W) + fp_3), rho) * smoothstep(fp_3, -(fp_3), rho));
                float _e4564 = gnoise2_(vec2((((th_3 * RR) * 0.03) - (spin * 4.0)), ((rho * 0.08) + _e19)));
                float fw = max(0.9, fp_3);
                bool loop_init_29 = true;
                while(true) {
                    if (!loop_init_29) {
                        int _e4639 = f_9;
                        f_9 = (_e4639 + 1);
                    }
                    loop_init_29 = false;
                    int _e4571 = f_9;
                    if ((_e4571 < 3)) {
                    } else {
                        break;
                    }
                    {
                        int _e4575 = f_9;
                        int _e4582 = f_9;
                        uint _e4591 = pcg(((uint(_e19) + (uint(_e4575) * 81u)) + (uint(((_e11 * 14.0) + (float(_e4582) * 0.33))) * 40503u)));
                        float x_17 = ((th_3 * RR) / 16.0);
                        float _e4600 = pk_jg(x_17, _e4591);
                        float _e4607 = pk_jg((x_17 * 3.1), (_e4591 ^ 119u));
                        float y_6 = ((-(W) * 0.5) + ((W * 0.45) * ((_e4600 * 0.7) + (_e4607 * 0.3))));
                        float _e4617 = pk_jg((x_17 * 0.09), (_e4591 ^ 4660u));
                        float on_2 = smoothstep(0.1, 0.3, (((_e4617 * 0.5) + 0.5) - 0.2));
                        float _e4627 = arcs;
                        arcs = (_e4627 + ((exp(-(pow(((rho - y_6) / fw), 2.0))) * (0.9 / fw)) * on_2));
                    }
                }
                float haze_4 = (exp((-(max(rho, 0.0)) / 45.0)) * exp((-(max((-(rho) - W), 0.0)) / 30.0)));
                float level = ((((0.55 + (0.6 * charge)) + (0.5 * burn)) + ((0.5 * unstable) * (0.5 + (0.5 * sin((_e11 * 47.0)))))) * ring_vis);
                vec3 _e4677 = pk_heat(1.0);
                vec3 _e4686 = pk_heat(0.75);
                vec3 _e4695 = pk_heat((0.25 + (0.35 * _e4564)));
                float _e4708 = arcs;
                float _e4717 = lock;
                c_15 = (((((_e4677 * edge_3) * (0.35 + ((1.0 * _e4564) * _e4564))) + ((_e4686 * inner_1) * 0.25)) + ((_e4695 * body) * (0.2 + ((0.4 * _e4564) * _e4564)))) + ((vec3(3.35, 3.95, 6.4) * _e4708) * (((0.5 + (0.8 * charge)) + (0.5 * burn)) + (1.5 * _e4717))));
                vec3 _e4724 = c_15;
                float _e4725 = lit_1;
                vec3 _e4728 = pk_heat(0.1);
                float _e4732 = lit_soft;
                float _e4736 = lead;
                vec3 _e4748 = pk_heat(0.2);
                float _e4749 = lit_1;
                float _e4756 = fed;
                c_15 = ((((_e4724 * _e4725) + (((_e4728 * haze_4) * 0.35) * _e4732)) + (((PK_WHITE * _e4736) * ((edge_3 * 0.4) + (body * 0.25))) * 2.0)) + ((((_e4748 * (1.0 - _e4749)) * edge_3) * 0.08) * clamp(_e4756, 0.0, 1.0)));
                vec3 _e4760 = add_2;
                vec3 _e4761 = c_15;
                float _e4763 = scene_len_5;
                bool _e4764 = sky_5;
                bool _e4765 = cloud_2;
                float _e4766 = pk_occ(tpl, _e4763, _e4764, _e4765);
                add_2 = (_e4760 + (((_e4761 * level) * _e4766) * _e18));
            }
            float fill = ((fuse * ((0.9 * (merged ? exp((-(merge_t) * 1.2)) : 1.0)) + (0.22 * burn))) * (1.0 - crush));
            if ((fill > 0.001)) {
                local_105 = (rho < -(W));
            } else {
                local_105 = false;
            }
            bool _e4792 = local_105;
            if (_e4792) {
                float _e4807 = gfbm2_(vec2((((th_3 * 2.0) + (rr_3 * 0.02)) - (_e11 * 1.4)), ((rr_3 * 0.03) - (_e11 * 0.9))));
                float dsc = (((fill * (0.3 + (0.7 * _e4807))) * (0.35 + (0.65 * clamp((1.0 - (rr_3 / RR)), 0.0, 1.0)))) * smoothstep(-(W), (-(W) - 15.0), rho));
                vec3 _e4828 = add_2;
                vec3 _e4834 = pk_heat((0.25 + ((0.45 * _e4807) * fill)));
                float _e4839 = scene_len_5;
                bool _e4840 = sky_5;
                bool _e4841 = cloud_2;
                float _e4842 = pk_occ(tpl, _e4839, _e4840, _e4841);
                add_2 = (_e4828 + (((((_e4834 * dsc) * 0.5) * ring_vis) * _e4842) * _e18));
            }
        }
    }
    if ((Rn > 0.01)) {
        local_106 = (tcn > 0.0);
    } else {
        local_106 = false;
    }
    bool _e4853 = local_106;
    if (_e4853) {
        float dcn = length((NX - (rd_13 * tcn)));
        float _e4858 = scene_len_5;
        bool _e4859 = sky_5;
        bool _e4860 = cloud_2;
        float _e4861 = pk_occ((tcn - Rn), _e4858, _e4859, _e4860);
        float wpx = max(Rn, (tcn * 0.0016));
        float en_1 = (Rn / wpx);
        vec3 hx = normalize((cross(rd_13, vec3(0.0, 1.0, 0.0)) + vec3(0.0001, 0.0, 0.0)));
        vec3 hy_1 = cross(hx, rd_13);
        vec3 o_7 = ((rd_13 * tcn) - NX);
        float ang_9 = atan(dot(o_7, hy_1), dot(o_7, hx));
        float _e4893 = gfbm2_(vec2(((ang_9 * 2.5) + _e19), (((dcn / wpx) * 1.5) - (_e11 * 3.0))));
        float core_5 = (1.0 - smoothstep((wpx * 0.9), (wpx * 1.0), (dcn * (0.94 + (0.12 * _e4893)))));
        float rim_1 = exp(-(pow(((dcn - wpx) / (wpx * 0.12)), 2.0)));
        vec3 _e4915 = pk_heat(1.0);
        vec3 _e4920 = pk_heat(0.7);
        vec3 _e4930 = pk_heat(0.45);
        vec3 _e4948 = pk_heat(0.1);
        star = (((((_e4915 * 0.9) * core_5) + (((_e4920 * rim_1) * (0.6 + (0.5 * _e4893))) * en_1)) + (((_e4930 * exp((-(max((dcn - wpx), 0.0)) / (wpx * 0.35)))) * (0.3 + (0.4 * _e4893))) * en_1)) + (((_e4948 * exp((-(dcn) / (wpx * 3.0)))) * 0.5) * en_1));
        if ((fall > 0.0)) {
            vec3 _e4968 = ray_seg(rd_13, NX, (NX + vec3(0.0, (120.0 * fall), 0.0)));
            float wq = max(2.0, (_e4968.y * 0.0013));
            vec3 _e4974 = star;
            vec3 _e4976 = pk_heat(0.6);
            star = (_e4974 + ((((_e4976 * exp(-(pow((_e4968.x / wq), 2.0)))) * (3.0 / wq)) * (1.0 - _e4968.z)) * fall));
        }
        vec3 _e4993 = add_2;
        vec3 _e4994 = star;
        add_2 = (_e4993 + ((_e4994 * _e4861) * _e18));
    }
    if (merged) {
        local_107 = (merge_t < 6.0);
    } else {
        local_107 = false;
    }
    bool _e5003 = local_107;
    if (_e5003) {
        float tp_3 = (NX.y / ((abs(rd_13.y) < 1e-5) ? 1e-5 : rd_13.y));
        if ((tp_3 > 0.0)) {
            vec3 pp_3 = (rd_13 * tp_3);
            float rr_4 = length((pp_3.xz - NX.xz));
            float ap_1 = atan((pp_3.z - NX.z), (pp_3.x - NX.x));
            float R_4 = (1400.0 * (1.0 - exp((-(merge_t) * 0.9))));
            float th_4 = (5.0 + (22.0 * merge_t));
            float _e5056 = gfbm2_(vec2((ap_1 * 9.0), ((rr_4 * 0.004) + _e19)));
            ring = ((exp(-(pow(((rr_4 - R_4) / th_4), 2.0))) * exp((-(merge_t) * 1.5))) * clamp((0.2 + (1.1 * _e5056)), 0.0, 1.0));
            float sec = floor((ap_1 / 0.44879895));
            float _e5070 = fh21_(vec2(sec, _e19));
            float ac_1 = ((((sec + 0.5) + (0.5 * (_e5070 - 0.5))) * TAU) / 14.0);
            float k1_ = (rr_4 / 90.0);
            float k2_ = (rr_4 / 25.0);
            float _e5089 = fh21_(vec2(((sec * 7.0) + floor(k1_)), _e19));
            float _e5097 = fh21_(vec2((((sec * 7.0) + floor(k1_)) + 1.0), _e19));
            float _e5109 = fh21_(vec2(((sec * 5.0) + floor(k2_)), (_e19 + 3.0)));
            float _e5119 = fh21_(vec2((((sec * 5.0) + floor(k2_)) + 1.0), (_e19 + 3.0)));
            float kink = (((mix(_e5089, _e5097, fract(k1_)) * 60.0) + (mix(_e5109, _e5119, fract(k2_)) * 14.0)) - 37.0);
            float lat_1 = abs((((ap_1 - ac_1) * rr_4) - (kink * smoothstep(40.0, 200.0, rr_4))));
            float wc_2 = (1.5 + (rr_4 * 0.002));
            float reach_1 = (1600.0 * (1.0 - exp((-(merge_t) * 2.5))));
            float _e5147 = ring;
            ring = (_e5147 + ((((exp(-(pow((lat_1 / wc_2), 2.0))) * smoothstep(reach_1, (reach_1 - 200.0), rr_4)) * smoothstep((RR * 0.9), (RR * 1.3), rr_4)) * exp((-(merge_t) * 1.8))) * 1.6));
            float wfar = max(1.0, (tp_3 * 0.002));
            vec3 _e5175 = add_2;
            float _e5180 = ring;
            float _e5193 = scene_len_5;
            bool _e5194 = sky_5;
            bool _e5195 = cloud_2;
            float _e5196 = pk_occ(tp_3, _e5193, _e5194, _e5195);
            add_2 = (_e5175 + (((((vec3(1.2249999, 1.4849999, 2.88) * _e5180) * min(1.0, (30.0 / wfar))) * smoothstep(0.03, 0.12, abs(rd_13.y))) * _e5196) * _e18));
        }
    }
    float dl_t = (_e11 - 7.75);
    if ((dl_t > 0.0)) {
        local_108 = (_e11 < 8.7);
    } else {
        local_108 = false;
    }
    bool _e5209 = local_108;
    if (_e5209) {
        vec3 G = (crel - vec3(0.0, 1.0, 0.0));
        float dl_2 = ((dl_t * PK_SHOOT) / 0.64999974);
        float _e5220 = pk_lead(dl_2, 3.0);
        uint _e5226 = pcg(((uint(_e19) * 13u) + 77u));
        float lv = ((_e11 > PK_DROP) ? (3.0 * exp((-((_e11 - PK_DROP)) * 9.0))) : (0.3 + (0.4 * smoothstep(PK_CREEP, PK_SHOOT, dl_2))));
        float _e5250 = scene_len_5;
        bool _e5251 = sky_5;
        bool _e5252 = cloud_2;
        vec3 _e5253 = pk_bolt(rdb_1, NX, G, _e5220, _e5226, 24, 0.7, 0.0, (1.6 * _e18), _e11, _e5250, _e5251, _e5252);
        c_16 = ((PK_WHITE * _e5253.x) + (PK_ARC * _e5253.y));
        if ((_e11 < PK_DROP)) {
            vec3 _e5266 = pk_bolt_at(NX, G, _e5220, _e5226, 24, 0.7);
            float th_5 = max(dot(_e5266, rdb_1), 0.0);
            float dh_2 = length((_e5266 - (rdb_1 * th_5)));
            float wh_1 = max(2.0, (th_5 * 0.0013));
            vec3 _e5277 = c_16;
            float _e5302 = scene_len_5;
            bool _e5303 = sky_5;
            bool _e5304 = cloud_2;
            float _e5305 = pk_occ(th_5, _e5302, _e5303, _e5304);
            c_16 = (_e5277 + ((((((PK_WHITE * exp(-(pow((dh_2 / (wh_1 * 1.2)), 2.0)))) * 1.5) + ((PK_ARC * exp((-(dh_2) / (wh_1 * 6.0)))) * 0.5)) * (2.0 / wh_1)) * _e5305) * 3.0));
        }
        bool loop_init_30 = true;
        while(true) {
            if (!loop_init_30) {
                int _e5403 = j_8;
                j_8 = (_e5403 + 1);
            }
            loop_init_30 = false;
            int _e5312 = j_8;
            if ((_e5312 < 3)) {
            } else {
                break;
            }
            {
                int _e5315 = j_8;
                uint _e5320 = pcg((_e5226 + (uint(_e5315) * 9541u)));
                uvec3 _e5324 = pcg3d(uvec3(_e5320, 9u, 1u));
                vec3 hv_6 = (vec3(_e5324) * 2.3283064e-10);
                float ub_2 = (0.05 + (0.28 * hv_6.x));
                float bh_1 = clamp(((min(_e5220, 0.36) - ub_2) / (0.07 + (0.08 * hv_6.y))), 0.0, 1.0);
                if ((bh_1 > 0.0)) {
                    vec3 _e5347 = pk_bolt_at(NX, G, ub_2, _e5226, 24, 0.7);
                    float ba_2 = (hv_6.z * TAU);
                    vec3 dir_5 = normalize(vec3((cos(ba_2) * (0.6 + (0.6 * hv_6.y))), -1.0, (sin(ba_2) * (0.6 + (0.6 * hv_6.y)))));
                    float _e5380 = scene_len_5;
                    bool _e5381 = sky_5;
                    bool _e5382 = cloud_2;
                    vec3 _e5383 = pk_bolt(rdb_1, _e5347, (_e5347 + (dir_5 * (40.0 + (70.0 * hv_6.y)))), bh_1, _e5320, 8, 1.5, 0.0, (1.0 * _e18), _e11, _e5380, _e5381, _e5382);
                    vec3 _e5384 = c_16;
                    c_16 = (_e5384 + ((((PK_WHITE * _e5383.x) * 0.7) + ((PK_ARC * _e5383.y) * 0.8)) * (1.0 - (0.6 * _e5383.z))));
                }
            }
        }
        float st_2 = (smoothstep(7.9999995, 8.299999, _e11) * (1.0 - smoothstep(PK_DROP, 8.5, _e11)));
        if ((st_2 > 0.0)) {
            bool loop_init_31 = true;
            while(true) {
                if (!loop_init_31) {
                    int _e5505 = j_9;
                    j_9 = (_e5505 + 1);
                }
                loop_init_31 = false;
                int _e5419 = j_9;
                if ((_e5419 < 4)) {
                } else {
                    break;
                }
                {
                    int _e5425 = j_9;
                    uint _e5430 = pcg(((uint(_e19) * 7u) + (uint(_e5425) * 97u)));
                    uvec3 _e5434 = pcg3d(uvec3(_e5430, 2u, 8u));
                    vec3 hv_7 = (vec3(_e5434) * 2.3283064e-10);
                    float a0_1 = (hv_7.x * TAU);
                    vec3 O = (crel + (vec3(cos(a0_1), 0.0, sin(a0_1)) * (6.0 + (30.0 * hv_7.y))));
                    float _e5456 = mh(uint((_e11 * 30.0)), _e5430, 3u);
                    float fl_3 = step(0.3, _e5456);
                    float _e5481 = scene_len_5;
                    bool _e5482 = sky_5;
                    bool _e5483 = cloud_2;
                    vec3 _e5484 = pk_bolt(rdb_1, O, (O + vec3(((hv_7.z - 0.5) * 20.0), (20.0 + (35.0 * hv_7.z)), ((hv_7.y - 0.5) * 20.0))), st_2, _e5430, 8, 2.2, 1.0, (0.3 * _e18), _e11, _e5481, _e5482, _e5483);
                    vec3 _e5485 = c_16;
                    c_16 = (_e5485 + (((((PK_WHITE * _e5484.x) * 0.5) + ((PK_ARC * _e5484.y) * 0.6)) * fl_3) * (1.0 - (0.6 * _e5484.z))));
                }
            }
        }
        vec3 _e5508 = add_2;
        vec3 _e5509 = c_16;
        add_2 = (_e5508 + ((_e5509 * lv) * _e18));
    }
    if ((burn > 0.001)) {
        vec3 G_1 = (crel - vec3(0.0, 14.0, 0.0));
        float xh = clamp(((_e11 - PK_DROP) / 0.10000038), 0.0, 1.0);
        float xt = clamp((((_e11 - PK_CUT) - 0.2) / 0.4), 0.0, 1.0);
        float u_head = (xh * xh);
        float u_top = (xt * xt);
        vec3 A_5 = (NX + ((G_1 - NX) * u_top));
        vec3 B_2 = (NX + ((G_1 - NX) * u_head));
        vec3 _e5540 = ray_seg(rdb_1, A_5, B_2);
        float lenb = length((G_1 - NX));
        float qz = mix(u_top, u_head, _e5540.z);
        float along_1 = (qz * lenb);
        float hgt = ((NX.y + ((G_1.y - NX.y) * qz)) - crel.y);
        rc_1 = (((11.0 + (1.2 * sin((_e11 * 23.0)))) + (0.9 * sin(((_e11 * 37.0) + 1.0)))) * (1.0 + (0.6 * exp((-(max(hit_t, 0.0)) * 2.0)))));
        float _e5581 = rc_1;
        rc_1 = ((_e5581 * (1.0 + (0.5 * exp((-(max(hgt, 0.0)) / 12.0))))) * _e18);
        float _e5594 = rc_1;
        float w_14 = max(_e5594, (_e5540.y * 0.0013));
        float _e5599 = rc_1;
        float e_7 = (_e5599 / w_14);
        float dd_1 = _e5540.x;
        if ((dd_1 < (w_14 * 40.0))) {
            float _e5605 = scene_len_5;
            float _e5608 = scene_len_5;
            bool _e5615 = sky_5;
            float vis_5 = (!(_e5615) ? (1.0 - smoothstep((_e5605 - 0.8), (_e5608 + 0.8), _e5540.y)) : 1.0);
            float vis_mix = mix(0.15, 1.0, vis_5);
            vec3 bdir = ((G_1 - NX) / vec3(max(lenb, 0.001)));
            vec3 e1_6 = normalize(cross(bdir, vec3(1.0, 0.0, 0.0)));
            vec3 e2_6 = cross(bdir, e1_6);
            vec3 ofs = ((rdb_1 * _e5540.y) - (A_5 + ((B_2 - A_5) * _e5540.z)));
            float ang_10 = atan(dot(ofs, e2_6), dot(ofs, e1_6));
            float _e5652 = gnoise2_(vec2((ang_10 * 1.6), ((along_1 * 0.04) - (_e11 * 18.0))));
            float _e5663 = gnoise2_(vec2(((ang_10 * 2.3) + 7.0), ((along_1 * 0.09) - (_e11 * 25.0))));
            float pulse_1 = pow((0.5 + (0.5 * sin(((along_1 * 0.03) - (_e11 * 60.0))))), 6.0);
            float core_6 = exp(-(pow((dd_1 / (w_14 * 0.42)), 2.0)));
            float inner_2 = (exp(-(pow((dd_1 / (w_14 * 1.2)), 2.0))) * (0.6 + (0.8 * _e5652)));
            float outer = (exp(-(pow((dd_1 / (w_14 * 2.6)), 2.0))) * (0.4 + (0.9 * _e5663)));
            float _e5708 = rc_1;
            float halo = ((exp((-(dd_1) / (_e5708 * 4.0))) + (exp(((-(dd_1) / max(_e5540.y, 1.0)) / 0.05)) * 0.1)) * (1.0 - smoothstep((w_14 * 25.0), (w_14 * 40.0), dd_1)));
            vec3 axis = (A_5 + ((B_2 - A_5) * _e5540.z));
            bool loop_init_32 = true;
            while(true) {
                if (!loop_init_32) {
                    int _e5864 = s_9;
                    s_9 = (_e5864 + 1);
                }
                loop_init_32 = false;
                int _e5740 = s_9;
                if ((_e5740 < 4)) {
                } else {
                    break;
                }
                {
                    int _e5746 = s_9;
                    int _e5753 = s_9;
                    uint _e5762 = pcg((((uint(_e19) * 3u) + (uint(_e5746) * 2529u)) + (uint(((_e11 * 18.0) + (float(_e5753) * 0.27))) * 25387u)));
                    uvec3 _e5766 = pcg3d(uvec3(_e5762, 6u, 6u));
                    vec3 hv_8 = (vec3(_e5766) * 2.3283064e-10);
                    float a0_2 = (hv_8.x * lenb);
                    float al_3 = (50.0 + (130.0 * hv_8.y));
                    float on_3 = (smoothstep(a0_2, (a0_2 + 8.0), along_1) * smoothstep((a0_2 + al_3), ((a0_2 + al_3) - 8.0), along_1));
                    if ((on_3 <= 0.0)) {
                        continue;
                    }
                    float _e5803 = pk_jg((along_1 / 9.0), _e5762);
                    float ph = (((hv_8.z * TAU) + ((along_1 * 0.02) * ((hv_8.x > 0.5) ? 1.0 : -1.0))) + (_e5803 * 0.9));
                    float _e5812 = rc_1;
                    float _e5818 = pk_jg((along_1 / 6.0), (_e5762 ^ 91u));
                    vec3 hp = (axis + ((((e1_6 * cos(ph)) + (e2_6 * sin(ph))) * _e5812) * (1.35 + (0.45 * _e5818))));
                    float th_6 = max(dot(hp, rdb_1), 0.0);
                    float _e5828 = rc_1;
                    float wh_2 = max((_e5828 * 0.1), (th_6 * 0.0012));
                    float _e5834 = strands;
                    float _e5843 = rc_1;
                    float _e5849 = scene_len_5;
                    float _e5852 = scene_len_5;
                    bool _e5858 = sky_5;
                    strands = (_e5834 + (((exp(-(pow((length((hp - (rdb_1 * th_6))) / wh_2), 2.0))) * ((_e5843 * 0.1) / wh_2)) * on_3) * (!(_e5858) ? (1.0 - smoothstep((_e5849 - 0.8), (_e5852 + 0.8), th_6)) : 1.0)));
                }
            }
            b_8 = (((((PK_WHITE * core_6) * (1.0 + (0.6 * pulse_1))) + ((PK_HOT * inner_2) * (0.28 + (0.6 * pulse_1)))) + ((PK_DEEP * outer) * 0.4)) * e_7);
            vec3 _e5889 = b_8;
            b_8 = (_e5889 + ((((PK_WHITE * exp(-(pow(((((_e5540.z - 1.0) * (u_head - u_top)) * lenb) / 10.0), 2.0)))) * core_6) * 1.5) * (1.0 - step(1.0, u_head))));
            float _e5913 = strands;
            strands = (_e5913 * smoothstep(40.0, 110.0, along_1));
            vec3 _e5918 = add_2;
            vec3 _e5919 = b_8;
            float _e5932 = strands;
            add_2 = (_e5918 + (((((_e5919 * vis_5) + ((((halo * PK_DEEP) * 0.12) * e_7) * vis_mix)) + ((vec3(3.59, 4.2, 6.42) * _e5932) * 2.2)) * burn) * _e18));
        }
        if (burst) {
            float Rf_1 = ((70.0 + ((130.0 * exp((-(bt_1) * 0.6))) * (1.0 - exp((-(bt_1) * 6.0))))) * (0.93 + (0.07 * sin((_e11 * 13.0)))));
            vec3 cf = (crel + vec3(0.0, (Rf_1 * 0.25), 0.0));
            float tcp = dot(cf, rd_13);
            float dc_2 = length((((rd_13 * max(tcp, 0.0)) - cf) * vec3(1.0, 1.7, 1.0)));
            if ((dc_2 < (Rf_1 * 4.0))) {
                local_109 = (tcp > 0.0);
            } else {
                local_109 = false;
            }
            bool _e5988 = local_109;
            if (_e5988) {
                vec3 hx_1 = normalize((cross(rd_13, vec3(0.0, 1.0, 0.0)) + vec3(0.0001, 0.0, 0.0)));
                vec3 hy_2 = cross(hx_1, rd_13);
                vec3 on_4 = ((rd_13 * tcp) - cf);
                float ang_11 = atan(dot(on_4, hy_2), dot(on_4, hx_1));
                float _e6016 = gfbm2_(vec2(((ang_11 * 1.3) + _e19), (((dc_2 / Rf_1) * 2.0) - (_e11 * 2.5))));
                float fire_2 = exp(-(pow((dc_2 / (Rf_1 * (0.75 + (0.5 * _e6016)))), 2.0)));
                float heat_1 = (fire_2 * (0.4 + (0.6 * exp((-(dc_2) / (Rf_1 * 0.3))))));
                float low_1 = exp((-(max(((rd_13 * max(tcp, 0.0)) - crel).y, 0.0)) / 12.0));
                float _e6054 = scene_len_5;
                bool _e6056 = sky_5;
                float visf = ((!(_e6056) ? smoothstep((tcp - (Rf_1 * 1.3)), (tcp - (Rf_1 * 0.2)), _e6054) : 1.0) * mix(smoothstep(0.0, 0.5, heat_1), 1.0, smoothstep((Rf_1 * 0.8), (Rf_1 * 1.8), length(cf))));
                vec3 _e6072 = col;
                col = mix(_e6072, vec3(0.04, 0.04, 0.05), (((((smoothstep(0.05, 0.5, fire_2) * (1.0 - heat_1)) * 0.6) * visf) * burn) * _e18));
                vec3 _e6089 = add_2;
                vec3 _e6116 = lava_ramp((0.45 + (0.5 * heat_1)));
                add_2 = (_e6089 + ((((((((vec3(1.75, 2.0, 2.5) * heat_1) * heat_1) + ((vec3(0.40499997, 0.99, 2.6999998) * heat_1) * (1.0 + (0.6 * _e6016)))) + ((PK_DEEP * fire_2) * 0.3)) + (((_e6116 * fire_2) * low_1) * 1.4)) * visf) * burn) * _e18));
                vec3 _e6126 = add_2;
                add_2 = (_e6126 + (((((((vec3(1.2, 1.2, 1.6) * exp((-(dc_2) / Rf_1))) * 0.12) * (1.0 - smoothstep((Rf_1 * 2.5), (Rf_1 * 4.0), dc_2))) * smoothstep(Rf_1, (Rf_1 * 3.0), length(cf))) * burn) * visf) * _e18));
            }
        }
    }
    if (popped) {
        local_110 = (mt_1 < 5.0);
    } else {
        local_110 = false;
    }
    bool _e6159 = local_110;
    if (_e6159) {
        float Rp = ((45.0 + (135.0 * (1.0 - exp((-(mt_1) * 3.0))))) * (0.95 + (0.05 * sin((_e11 * 17.0)))));
        vec3 cf_1 = (crel + vec3(0.0, ((Rp * 0.3) + (40.0 * mt_1)), 0.0));
        float tcp_1 = dot(cf_1, rd_13);
        float dc_3 = length((((rd_13 * max(tcp_1, 0.0)) - cf_1) * vec3(1.0, 1.3, 1.0)));
        if ((dc_3 < (Rp * 2.0))) {
            vec3 hx_2 = normalize((cross(rd_13, vec3(0.0, 1.0, 0.0)) + vec3(0.0001, 0.0, 0.0)));
            vec3 on_5 = ((rd_13 * tcp_1) - cf_1);
            float _e6228 = gfbm2_(vec2(((atan(dot(on_5, cross(hx_2, rd_13)), dot(on_5, hx_2)) * 1.4) + _e19), (((dc_3 / Rp) * 2.0) - (_e11 * 2.0))));
            float fire_3 = ((exp(-(pow((dc_3 / (Rp * (0.7 + (0.5 * _e6228)))), 2.0))) * exp((-(mt_1) / 1.2))) * (1.0 - smoothstep(3.5, 5.0, mt_1)));
            float _e6256 = scene_len_5;
            bool _e6258 = sky_5;
            float visf_1 = (((!(_e6258) ? smoothstep((tcp_1 - (Rp * 1.3)), (tcp_1 - (Rp * 0.2)), _e6256) : 1.0) * ((tcp_1 > 0.0) ? 1.0 : 0.0)) * mix(smoothstep(0.3, 0.8, fire_3), 1.0, smoothstep((Rp * 0.8), (Rp * 1.8), length(cf_1))));
            vec3 _e6280 = add_2;
            vec3 _e6285 = lava_ramp((0.35 + (0.6 * fire_3)));
            add_2 = (_e6280 + ((((((_e6285 * fire_3) * 2.4) + ((((PK_HOT * fire_3) * fire_3) * 1.5) * exp((-(mt_1) * 2.0)))) * visf_1) * _e18) * mix(0.35, 1.0, smoothstep((Rp * 0.8), (Rp * 1.8), length(cf_1)))));
        }
    }
    vec3 _e6318 = ray_seg(rd_13, crel, (crel + vec3(0.0, 300.0, 0.0)));
    if (burst) {
        local_111 = (_e6318.x < 340.0);
    } else {
        local_111 = false;
    }
    bool _e6325 = local_111;
    if (_e6325) {
        bool loop_init_33 = true;
        while(true) {
            if (!loop_init_33) {
                int _e6629 = j_10;
                j_10 = (_e6629 + 1);
            }
            loop_init_33 = false;
            int _e6328 = j_10;
            if ((_e6328 < 30)) {
            } else {
                break;
            }
            {
                int _e6331 = j_10;
                float fj = float(_e6331);
                float life = (2.2 + (1.6 * fract((fj * 0.618034))));
                float ph_1 = (fract((fj * 0.754878)) * life);
                float gen = floor(((_e11 + ph_1) / life));
                float tb_4 = ((gen * life) - ph_1);
                float a_27 = (_e11 - tb_4);
                if ((tb_4 > PK_CUT)) {
                    local_112 = (fract((fj * 0.31)) > 0.6);
                } else {
                    local_112 = false;
                }
                bool erupting = local_112;
                if (!((tb_4 < PK_BURST))) {
                    if ((tb_4 > PK_CUT)) {
                        local_114 = !(erupting);
                    } else {
                        local_114 = false;
                    }
                    bool _e6372 = local_114;
                    local_113 = _e6372;
                } else {
                    local_113 = true;
                }
                bool _e6374 = local_113;
                if (!(_e6374)) {
                    local_115 = (tb_4 > 24.15);
                } else {
                    local_115 = true;
                }
                bool _e6381 = local_115;
                if (_e6381) {
                    continue;
                }
                int _e6382 = j_10;
                uvec3 _e6387 = pcg3d(uvec3(uint(_e6382), uint(gen), uint(_e19)));
                vec3 hv_9 = (vec3(_e6387) * 2.3283064e-10);
                pa = vec3(0.0);
                pb = vec3(0.0);
                int _e6397 = j_10;
                if (((_e6397 % 2) == 0)) {
                    local_116 = (tb_4 < PK_CUT);
                } else {
                    local_116 = false;
                }
                bool _e6407 = local_116;
                if (_e6407) {
                    float rr_5 = (30.0 + (50.0 * hv_9.x));
                    float w0_ = ((1.2 + (1.5 * hv_9.y)) * ((hv_9.z > 0.5) ? 1.0 : -1.0));
                    float vy_1 = (35.0 + (50.0 * hv_9.z));
                    float a1_1 = max((a_27 - 0.08), 0.0);
                    pa = (crel + vec3((cos(((hv_9.y * TAU) + (w0_ * a_27))) * rr_5), (vy_1 * a_27), (sin(((hv_9.y * TAU) + (w0_ * a_27))) * rr_5)));
                    pb = (crel + vec3((cos(((hv_9.y * TAU) + (w0_ * a1_1))) * rr_5), (vy_1 * a1_1), (sin(((hv_9.y * TAU) + (w0_ * a1_1))) * rr_5)));
                } else {
                    float az_1 = (hv_9.x * TAU);
                    float vh_1 = (25.0 + (60.0 * hv_9.y));
                    float vy_2 = (35.0 + (55.0 * hv_9.z));
                    vec3 s3_1 = (crel + vec3((cos(az_1) * 20.0), 2.0, (sin(az_1) * 20.0)));
                    float a1_2 = max((a_27 - 0.07), 0.0);
                    pa = (s3_1 + vec3(((cos(az_1) * vh_1) * a_27), ((vy_2 * a_27) - ((16.0 * a_27) * a_27)), ((sin(az_1) * vh_1) * a_27)));
                    pb = (s3_1 + vec3(((cos(az_1) * vh_1) * a1_2), ((vy_2 * a1_2) - ((16.0 * a1_2) * a1_2)), ((sin(az_1) * vh_1) * a1_2)));
                    float _e6521 = pa.y;
                    if (((_e6521 + cam_6.y) < (_e16.y - 20.0))) {
                        continue;
                    }
                }
                vec3 _e6528 = pa;
                vec3 _e6529 = pb;
                vec3 _e6530 = ray_seg(rd_13, _e6528, _e6529);
                float _e6531 = scene_len_5;
                float _e6534 = scene_len_5;
                bool _e6541 = sky_5;
                float vis_6 = (!(_e6541) ? (1.0 - smoothstep((_e6531 - 0.4), (_e6534 + 0.4), _e6530.y)) : 1.0);
                int _e6545 = j_10;
                if (((_e6545 % 3) == 0)) {
                    float w_15 = (0.8 + (1.2 * hv_9.y));
                    vec3 _e6555 = col;
                    col = mix(_e6555, vec3(0.04, 0.035, 0.03), ((exp(-(pow((_e6530.x / max(w_15, (_e6530.y * 0.0012))), 4.0))) * (w_15 / max(w_15, (_e6530.y * 0.0012)))) * vis_6));
                    vec3 _e6578 = add_2;
                    add_2 = (_e6578 * (1.0 - ((exp(-(pow((_e6530.x / max(w_15, (_e6530.y * 0.0012))), 4.0))) * vis_6) * 0.8)));
                } else {
                    float w_16 = max(0.4, (_e6530.y * 0.0012));
                    vec3 _e6600 = add_2;
                    add_2 = (_e6600 + (((((mix(vec3(4.0, 3.4, 2.6), vec3(2.6, 0.7, 0.12), clamp((a_27 / life), 0.0, 1.0)) * exp(-(pow((_e6530.x / w_16), 2.0)))) * (0.4 / w_16)) * (1.0 - (a_27 / life))) * vis_6) * _e18));
                }
            }
        }
    }
    if (burst) {
        local_117 = (bt_1 < 5.0);
    } else {
        local_117 = false;
    }
    bool _e6637 = local_117;
    if (_e6637) {
        float _e6638 = pk_shock_r(bt_1);
        float tcs = dot(crel, rd_13);
        vec3 ps = ((rd_13 * max(tcs, 0.0)) - crel);
        float dcs = length(ps);
        float th_7 = (8.0 + (25.0 * bt_1));
        float wpx_1 = max(th_7, (max(tcs, 1.0) * 0.002));
        float _e6664 = gnoise2_(vec2((atan(ps.z, ps.x) * 6.0), ((ps.y * 0.02) + _e19)));
        float brk = (0.5 + (0.8 * _e6664));
        float limb = (((exp(-(pow(((dcs - _e6638) / wpx_1), 2.0))) * (th_7 / wpx_1)) * smoothstep(-5.0, 10.0, ps.y)) * brk);
        vec3 _e6683 = add_2;
        float _e6696 = scene_len_5;
        bool _e6697 = sky_5;
        bool _e6698 = cloud_2;
        float _e6699 = pk_occ(tcs, _e6696, _e6697, _e6698);
        add_2 = (_e6683 + (((((vec3(0.4, 0.43, 0.5) * limb) * 0.35) * exp((-(bt_1) * 1.6))) * _e6699) * _e18));
    }
    if ((_e363.z > 0.0)) {
        local_118 = (Rn > 0.01);
    } else {
        local_118 = false;
    }
    bool _e6711 = local_118;
    if (_e6711) {
        vec2 dd_2 = ((uv_4 - _e363.xy) * vec2(aspect, 1.0));
        float _e6734 = lock;
        float l_1 = (((lum_n * ((0.6 + (0.5 * charge)) + (0.6 * burn))) + (merged ? (exp((-(merge_t) * 4.0)) * 1.5) : 0.0)) + (_e6734 * 0.8));
        vec3 _e6738 = add_2;
        add_2 = (_e6738 + ((((PK_HOT * l_1) / vec3((1.0 + (dot(dd_2, dd_2) * 600.0)))) * 0.25) * _e18));
    }
    if ((_e362.z > 0.0)) {
        if (!((burn > 0.001))) {
            if (popped) {
                local_121 = (mt_1 < 2.0);
            } else {
                local_121 = false;
            }
            bool _e6767 = local_121;
            local_120 = _e6767;
        } else {
            local_120 = true;
        }
        bool _e6769 = local_120;
        local_119 = _e6769;
    } else {
        local_119 = false;
    }
    bool _e6771 = local_119;
    if (_e6771) {
        vec2 dd_3 = ((uv_4 - _e362.xy) * vec2(aspect, 1.0));
        float l_2 = (burn + (popped ? (exp((-(mt_1) * 2.0)) * 2.0) : 0.0));
        vec3 _e6786 = add_2;
        add_2 = (_e6786 + ((((vec3(1.2, 1.6, 2.6) * l_2) / vec3((1.0 + (dot(dd_3, dd_3) * 400.0)))) * 0.25) * _e18));
    }
    vec3 _e6803 = add_2;
    add_2 = (_e6803 + (((vec3(2.2, 2.5, 3.2) * flash) * flash) * _e18));
    vec3 _e6812 = add_2;
    float _e6817 = strike_fl;
    bool _e6823 = sky_5;
    add_2 = (_e6812 + ((((vec3(0.6, 0.65, 1.0) * min(_e6817, 8.0)) * 0.006) * (_e6823 ? 1.0 : 0.5)) * _e18));
    vec3 _e6830 = col;
    vec3 _e6831 = add_2;
    outc = (_e6830 + _e6831);
    float vg = length(((uv_4 - vec2(0.5)) * vec2(aspect, 1.0)));
    vec3 _e6841 = outc;
    outc = (_e6841 * (1.0 - ((smoothstep(0.3, 1.0, vg) * (0.2 + (0.3 * dark))) * _e18)));
    vec3 _e6854 = outc;
    float _e6857 = luminance((_e6854 * 0.9));
    float lum_o = max(_e6857, 1e-5);
    vec3 _e6860 = outc;
    vec3 _e6864 = aces(vec3(lum_o));
    vec3 hue = ((_e6860 * 0.9) * (_e6864.x / lum_o));
    vec3 _e6868 = outc;
    vec3 _e6871 = aces((_e6868 * 0.9));
    outc = mix(_e6871, (hue / vec3(max(1.0, max(hue.x, max(hue.y, hue.z))))), 0.45);
    vec3 _e6883 = outc;
    vec3 _e6884 = linear_to_srgb(_e6883);
    float _e6885 = capture();
    if ((_e6885 > 2.5)) {
        vec2 sp = floor(in_1.position.xy);
        float chk = fract(((sp.x + sp.y) * 0.5));
        float ycc_y = ((_e6884.y * 0.5) + ((_e6884.x + _e6884.z) * 0.25));
        float ycc_co = (_e6884.x - _e6884.z);
        float ycc_cg = (_e6884.y - ((_e6884.x + _e6884.z) * 0.5));
        return vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0);
    }
    return vec4(_e6884, 1.0);
}

void main() {
    StageIn in_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    vec4 _e1 = planet_killer(in_);
    _fs2p_location0 = _e1;
    return;
}

