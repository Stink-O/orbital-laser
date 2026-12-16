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
struct FwBend {
    float tau;
    float t;
    float d;
    vec2 e;
    float edge;
    float top;
    float r0_;
    float rc;
    float fm;
    float w;
    float fit;
    float pin;
    float rim;
    float tail;
};
struct FdDrop {
    float R;
    float stop_h;
    float h;
    float sx;
    float sy;
    float piv;
    float rip;
    float ph;
    vec2 sway;
    float pool;
    float pw;
};
struct FdLight {
    vec3 L;
    vec3 sunc;
    vec3 amb;
    vec3 haze;
};
struct FdMist {
    vec3 c;
    float tau;
    vec3 glow;
    vec4 fire;
};
struct FbMetal {
    float d;
    vec2 g;
};
struct FbField {
    vec2 v;
    vec4 dv;
};
struct FbPool {
    float a;
    float w;
    float d;
    float L;
    float R;
    float n;
    float top;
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
const float FW_RIPPLE = 6.6;
const float FW_SCORE = 12.0;
const float FW_TEAR = 16.0;
const float FW_FOLD = 19.0;
const float FW_SEAL = 35.0;
const float FW_CRUSH = 35.0;
const float FW_BEAT = 40.0;
const float FW_REL = 40.5;
const float FW_FLAT = 44.1;
const float FW_SLAM4_ = 48.7;
const float FW_END = 56.7;
const float FW_FADE = 49.1;
const float FW_TAU = 6.2831855;
const float FW_PI = 3.1415927;
const float FW_LEN = 480.0;
const float FW_SINK = 16.0;
const float FW_FEET = 15.0;
const float FW_EYE = 1.62;
const float FW_LAND_R = 480.0;
const float FW_BOWL = 66.0;
const float FW_SUNK = 6.6;
const float FW_ERUPT = 49.9;
const float FW_ISLE = 41.4;
const float FW_CAVE_SLOW = 10.0;
const float FW_CAVE = 18.0;
const float FW_IRID = 1.0;
const float FW_FRACTAL = 1.0;
const float FW_PLEATS = 1.0;
const float FW_UNDER = 1.0;
const float FW_LAY0_ = 27.6;
const float FW_LAY1_ = 32.6;
const float FW_FLAT0_ = 34.5;
const float FW_WRAP0_ = 27.0;
const float FW_SINK_END = 0.0;
const float FW_HOLD = 31.5;
const float FW_EASE = 1.5;
const float FW_TUBE_W = 0.5933;
const float FW_TUBE_R0_ = 0.352;
const float FW_END_K = 0.97;
const float FW_MOUTH = 2.8;
const float FW_BACK = 20.0;
const float FW_SHUT = 0.15;
const float FW_LETGO = 40.95;
const float FW_TAIL0_ = 0.7;
const float FW_TAIL1_ = 1.5;
const float FW_UP_T0_ = 20.0;
const float FW_UP_DT = 1.2777778;
const float FW_UP_TAIL0_ = 22.0;
const float FW_UP_TAIL1_ = 28.0;
const float FD_STOP = 3.4;
const float FD_HANG = 4.5;
const float FD_TOUCH = 6.0;
const float FD_MELD = 6.2;
const float FD_FOLD = 19.0;
const float FD_SEAL = 35.0;
const float FD_CRUSH = 35.0;
const float FD_BEAT = 40.0;
const float FD_REL = 40.5;
const float FD_SLAM0_ = 44.1;
const float FD_SLAM4_ = 48.7;
const float FD_ERUPT = 49.9;
const float FD_FALL = 3600.0;
const float FD_V = 280.0;
const float FD_LEAD = 4.0;
const float FD_B = 27.88;
const float FD_SLIP = 0.3;
const float FD_BRAKE = 0.5;
const float FD_GONE = 15.0;
const float FD_OVER = 1.6;
const float FD_TIP = 1.72;
const float FD_PIV = -0.3;
const float FD_ARC = 820.0;
const float FD_DROP = 1.5;
const float FD_FOOT = 0.25;
const float FD_MEET = -0.08;
const vec3 FD_GLOW = vec3(0.86, 0.93, 1.1);
const float FD_HOLD = 0.3;
const float FDB_LEN = 9.0;
const float FDB_RIM = 270.0;
const float FDB_OUT = 280.0;
const float FDB_HIGH = 160.0;
const int FDB_STEPS = 14;
const float FDE_LEN = 4.4;
const float FDE_OUT = 560.0;
const float FDE_HIGH = 46.0;
const int FDE_STEPS = 14;
const float FD_LIFT = 0.26;
const float FB_MELT = 32.5;
const float FB_JOIN = 35.8;
const float FB_SEAL = 36.85;
const float FB_RUN = 37.2;
const float FB_FLOWN = 38.7;
const float FB_PIN = 38.35;
const float FB_UP = 4.0;
const float FB_FIT = 1.2;
const float FB_LONG = 78.0;
const float FB_V0_ = 34.0;
const float FB_THICK = 24.0;
const float FB_EDGE = 19.0;
const int FB_TONGUES = 9;
const int FB_BUBBLES = 6;
const float FB_DRAW = 30.0;
const int FB_STEPS = 5;
const int FB_SPLASH = 14;
const float FD_PI = 3.1415927;
const float FD_TUBE_W = 0.5933;
const float FD_TUBE_R0_ = 0.352;
const float FD_LEN = 480.0;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

vec2 FW_UP[10] = vec2[10](vec2(0.0, 0.0), vec2(0.017, 0.0226), vec2(0.054, 0.0366), vec2(0.116, 0.0636), vec2(0.22, 0.0988), vec2(0.435, 0.2902), vec2(0.843, 0.2029), vec2(0.902, -0.0056), vec2(0.945, 0.0589), vec2(1.0, 0.0));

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
    float f_1 = _group_0_binding_4_fs.view_params.y;
    return ((n_5 * f_1) / ((depth_1 * (f_1 - n_5)) + n_5));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_25 = (_e16 * ndc);
    return (p_25.xyz / vec3(p_25.w));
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
    int i_32 = int((_e5 + 0.5));
    if ((i_32 <= 0)) {
        return c_3;
    }
    switch(i_32) {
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
    vec2 i_33 = floor(p_2);
    vec2 f_2 = fract(p_2);
    vec2 u_6 = ((f_2 * f_2) * (vec2(3.0) - (2.0 * f_2)));
    float _e10 = hash21_(i_33);
    float _e15 = hash21_((i_33 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_33 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_33 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_6.x), mix(_e20, _e25, u_6.x), u_6.y);
}

float fbm(vec2 p_3) {
    vec2 o_2 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_2);
    vec2 q2_ = ((q1_ * 2.03) + o_2);
    vec2 q3_ = ((q2_ * 2.03) + o_2);
    vec2 q4_ = ((q3_ * 2.03) + o_2);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_34 = floor(p_4);
    vec3 f_3 = fract(p_4);
    vec3 u_7 = ((f_3 * f_3) * (vec3(3.0) - (2.0 * f_3)));
    float _e10 = hash31_(i_34);
    float _e16 = hash31_((i_34 + vec3(1.0, 0.0, 0.0)));
    float a_31 = mix(_e10, _e16, u_7.x);
    float _e24 = hash31_((i_34 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_34 + vec3(1.0, 1.0, 0.0)));
    float b_10 = mix(_e24, _e30, u_7.x);
    float _e38 = hash31_((i_34 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_34 + vec3(1.0, 0.0, 1.0)));
    float c_20 = mix(_e38, _e44, u_7.x);
    float _e52 = hash31_((i_34 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_34 + vec3(1.0, 1.0, 1.0)));
    float d_24 = mix(_e52, _e58, u_7.x);
    return mix(mix(a_31, b_10, u_7.y), mix(c_20, d_24, u_7.y), u_7.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_8 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_6 = ((q_8 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_8);
    float _e22 = vnoise3_(r_6);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_6 = ((x * 747796405u) + 2891336453u);
    uint w_3 = (((s_6 >> ((s_6 >> 28u) + 4u)) ^ s_6) * 277803737u);
    return ((w_3 >> 22u) ^ w_3);
}

float fh21_(vec2 p_6) {
    uvec2 q_9 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_9.y);
    uint _e8 = pcg((q_9.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_10 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_10.z);
    uint _e9 = pcg((q_10.y ^ _e7));
    uint _e11 = pcg((q_10.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_35 = floor(p_8);
    vec2 f_4 = fract(p_8);
    vec2 u_8 = ((f_4 * f_4) * (vec2(3.0) - (2.0 * f_4)));
    float _e10 = fh21_(i_35);
    float _e15 = fh21_((i_35 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_35 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_35 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_8.x), mix(_e22, _e27, u_8.x), u_8.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_36 = floor(p_10);
    vec3 f_5 = fract(p_10);
    vec3 u_9 = ((f_5 * f_5) * (vec3(3.0) - (2.0 * f_5)));
    float _e10 = fh31_(i_36);
    float _e16 = fh31_((i_36 + vec3(1.0, 0.0, 0.0)));
    float a_32 = mix(_e10, _e16, u_9.x);
    float _e24 = fh31_((i_36 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_36 + vec3(1.0, 1.0, 0.0)));
    float b_11 = mix(_e24, _e30, u_9.x);
    float _e38 = fh31_((i_36 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_36 + vec3(1.0, 0.0, 1.0)));
    float c_21 = mix(_e38, _e44, u_9.x);
    float _e52 = fh31_((i_36 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_36 + vec3(1.0, 1.0, 1.0)));
    float d_25 = mix(_e52, _e58, u_9.x);
    return mix(mix(a_32, b_11, u_9.y), mix(c_21, d_25, u_9.y), u_9.z);
}

float ffbm3_(vec3 p_11) {
    float _e1 = fvnoise3_(p_11);
    float _e11 = fvnoise3_(((p_11 * 2.07) + vec3(5.1, 1.3, 7.7)));
    return ((0.62 * _e1) + (0.38 * _e11));
}

vec3 lava_ramp(float x_1) {
    vec3 c_4 = vec3(0.0);
    float h_2 = clamp(x_1, 0.0, 1.0);
    c_4 = mix(vec3(0.02, 0.0, 0.0), vec3(0.7, 0.05, 0.0), smoothstep(0.0, 0.3, h_2));
    vec3 _e15 = c_4;
    c_4 = mix(_e15, vec3(1.0, 0.38, 0.02), smoothstep(0.25, 0.55, h_2));
    vec3 _e24 = c_4;
    c_4 = mix(_e24, vec3(1.0, 0.85, 0.35), smoothstep(0.5, 0.8, h_2));
    vec3 _e33 = c_4;
    c_4 = mix(_e33, vec3(1.0, 1.0, 1.0), smoothstep(0.8, 1.0, h_2));
    vec3 _e42 = c_4;
    return _e42;
}

vec3 gold_ramp(float x_2) {
    vec3 c_5 = vec3(0.0);
    float h_3 = clamp(x_2, 0.0, 1.0);
    c_5 = mix(vec3(0.12, 0.05, 0.0), vec3(0.85, 0.45, 0.05), smoothstep(0.0, 0.3, h_3));
    vec3 _e15 = c_5;
    c_5 = mix(_e15, vec3(1.0, 0.82, 0.3), smoothstep(0.25, 0.6, h_3));
    vec3 _e24 = c_5;
    c_5 = mix(_e24, vec3(1.0, 0.98, 0.9), smoothstep(0.6, 1.0, h_3));
    vec3 _e33 = c_5;
    return _e33;
}

vec3 plasma_ramp(float x_3) {
    vec3 c_6 = vec3(0.0);
    float h_4 = clamp(x_3, 0.0, 1.0);
    c_6 = mix(vec3(0.0), vec3(0.35, 0.08, 0.6), smoothstep(0.05, 0.3, h_4));
    vec3 _e13 = c_6;
    c_6 = mix(_e13, vec3(0.3, 0.6, 2.2), smoothstep(0.25, 0.55, h_4));
    vec3 _e22 = c_6;
    c_6 = mix(_e22, vec3(1.2, 2.0, 3.0), smoothstep(0.5, 0.8, h_4));
    vec3 _e31 = c_6;
    c_6 = mix(_e31, vec3(4.0, 4.0, 4.2), smoothstep(0.8, 1.0, h_4));
    vec3 _e40 = c_6;
    return _e40;
}

float th_is(float i_4) {
    float _e1 = laser();
    return (1.0 - step(0.5, abs((_e1 - i_4))));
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
    float c_22 = cos(_e0);
    float s_7 = sin(_e0);
    return vec4(c_22, s_7, -(s_7), c_22);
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
    float n1_1 = ((_e10 - 0.5) * 2.0);
    float _e23 = vnoise(vec2(((u * 13.0) + (seed * 3.1)), (tq * 1.7)));
    float n2_1 = ((_e23 - 0.5) * 2.0);
    float _e36 = vnoise(vec2(((u * 41.0) + (seed * 5.3)), (tq * 2.3)));
    float n3_1 = ((_e36 - 0.5) * 2.0);
    return ((((n1_1 * amp) + ((n2_1 * amp) * 0.38)) + ((n3_1 * amp) * 0.12)) * smoothstep(0.0, 0.1, u));
}

vec3 bolt_line(vec2 p_13, vec2 a_1, vec2 b_1, float seed_1, float tq_1, float wid) {
    vec2 ab = (b_1 - a_1);
    float len_1 = max(length(ab), 0.0001);
    vec2 dir_4 = (ab / vec2(len_1));
    vec2 nrm = vec2(-(dir_4.y), dir_4.x);
    vec2 ap = (p_13 - a_1);
    float u_10 = clamp((dot(ap, dir_4) / len_1), 0.0, 1.0);
    float _e23 = bolt_disp(len_1, u_10, seed_1, tq_1);
    float off_1 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_4) - (u_10 * len_1));
    float d_26 = length(vec2(off_1, along));
    float w_4 = (wid * (1.0 - (0.75 * u_10)));
    float core = exp(-(pow((d_26 / w_4), 2.0)));
    float g_14 = (1.0 / (1.0 + pow((d_26 / (w_4 * 3.0)), 2.0)));
    return vec3(core, (g_14 * g_14), u_10);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_11 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_27 = length((p_14 - (a_2 + (ab_1 * u_11))));
    float ww = (w * (1.0 - (0.65 * u_11)));
    return vec2(exp(-(pow((d_27 / ww), 2.0))), (1.0 / (1.0 + pow((d_27 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_33 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_28 = ((r * cos(a_33)) - (R * 0.5));
    return (exp(-(pow((d_28 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_11 = (d_2 * 140.0);
    vec3 f_6 = (fract(q_11) - vec3(0.5));
    float _e11 = fh31_((floor(q_11) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_6, f_6)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze);
}

vec3 disk_ramp(float x_5) {
    vec3 c_8 = vec3(0.0);
    float h_5 = clamp(x_5, 0.0, 1.0);
    c_8 = mix(vec3(0.0), vec3(0.7, 0.07, 0.02), smoothstep(0.0, 0.25, h_5));
    vec3 _e13 = c_8;
    c_8 = mix(_e13, vec3(2.4, 0.75, 0.12), smoothstep(0.2, 0.5, h_5));
    vec3 _e22 = c_8;
    c_8 = mix(_e22, vec3(3.4, 2.5, 1.35), smoothstep(0.45, 0.75, h_5));
    vec3 _e31 = c_8;
    c_8 = mix(_e31, vec3(3.2, 3.6, 5.0), smoothstep(0.75, 1.0, h_5));
    vec3 _e40 = c_8;
    return _e40;
}

vec3 bh_scene(vec2 uvs, vec3 dir, float seed_3, float sky_env, float dim) {
    vec4 _e8 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uvs)), 0.0);
    vec3 _e10 = srgb_to_linear(_e8.xyz);
    vec3 c_23 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_23, _e14, (sky_env * 0.94));
    }
    return c_23;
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
    float c_24 = cos(ang_1);
    float s_8 = sin(ang_1);
    return (((v_3 * c_24) + (cross(a_3, v_3) * s_8)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_24)));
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
    bool local_13 = false;
    bool local_14 = false;
    float sk = sqrt(k);
    vec3 ro_2 = -(c_9);
    vec3 ro_s = (((ro_2 - (u_4 * dot(u_4, ro_2))) * sk) + ((u_4 * dot(u_4, ro_2)) / vec3(k)));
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
        local_13 = (tn < 0.0);
    } else {
        local_13 = true;
    }
    bool _e74 = local_13;
    if (!(_e74)) {
        local_14 = (length(((rd * tn) - H)) < rs_1);
    } else {
        local_14 = true;
    }
    bool _e83 = local_14;
    if (_e83) {
        return vec4(-1.0);
    }
    return vec4(tn, (ro_l + (rd_l * tn)));
}

vec3 bh_chunk_n(vec3 lp, vec3 u_5, float k_1, vec3 ax_1, float ang_3) {
    vec3 nl = vec3(0.0);
    bool local_15 = false;
    vec3 al = abs(lp);
    nl = vec3(0.0, sign(lp.y), 0.0);
    if ((al.x >= al.y)) {
        local_15 = (al.x >= al.z);
    } else {
        local_15 = false;
    }
    bool _e21 = local_15;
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

Piece debris_piece(int i_5, float ft, float seed_7, vec3 cam, vec3 tgt, vec3 H_1, vec3 n, float rs_2) {
    Piece pc = Piece(vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec4(0.0), 0.0);
    vec3 c_10 = vec3(0.0);
    float alive = 0.0;
    bool local_16 = false;
    float stretch = 0.0;
    bool local_17 = false;
    bool local_18 = false;
    pc.alive = 0.0;
    pc.k = 1.0;
    pc.glow = 0.0;
    pc.u = vec3(0.0, 1.0, 0.0);
    pc.c = vec3(0.0);
    float fi_9 = float(i_5);
    float _e24 = debris_t(fi_9);
    float s_9 = (min(ft, BH_END) - _e24);
    if ((s_9 <= 0.0)) {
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
    float ub = (s_9 / T_in);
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
    alive = smoothstep(0.0, 0.05, s_9);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_12, lag_2);
    if (!(!(flung))) {
        local_16 = (ub < u_f);
    } else {
        local_16 = true;
    }
    bool _e171 = local_16;
    stretch = (_e171 ? -(_e163) : 1.0);
    if (flung) {
        local_17 = (ub > u_f);
    } else {
        local_17 = false;
    }
    bool _e179 = local_17;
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
        local_18 = (ub > u_f);
    } else {
        local_18 = false;
    }
    bool _e253 = local_18;
    pc.glow = ((_e253 ? 0.0 : smoothstep((rsn * 4.0), (rsn * 1.2), _e89)) * float((ft <= BH_END)));
    float _e261 = alive;
    pc.alive = _e261;
    Piece _e262 = pc;
    return _e262;
}

vec3 debris_tex(int kind, vec2 px, bool top, float side_y, float seed_8) {
    bool local_19 = false;
    float _e12 = fh21_((px + vec2((seed_8 * 3.1), (float(kind) * 17.0))));
    float _e18 = fh21_(((px * 1.7) + vec2(5.0, seed_8)));
    switch(kind) {
        case 0: {
            if (!(top)) {
                local_19 = (side_y > 0.8);
            } else {
                local_19 = true;
            }
            bool _e25 = local_19;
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

BhLens bh_lens(vec3 H_2, float rs_l, vec3 rd_1, vec2 uv2_, float scene_len, bool sky, vec3 n_1, vec3 e1_, vec3 e2_, float disk_env, float hot, float seed_9, float time, float sky_env_1, float dim_1) {
    BhLens L = BhLens(false, false, false, vec3(0.0), 0.0, vec3(0.0), 0.0, vec3(0.0), vec3(0.0), 0.0);
    bool local_20 = false;
    bool local_21 = false;
    vec3 pp = vec3(0.0);
    vec3 v_4 = vec3(0.0);
    float travel = 0.0;
    float trans = 1.0;
    vec3 acc = vec3(0.0);
    bool captured = false;
    bool hit = false;
    float rmin = 1000000000.0;
    int i_6 = 0;
    bool local_22 = false;
    bool local_23 = false;
    bool local_24 = false;
    bool local_25 = false;
    vec3 bent = vec3(0.0);
    vec3 far = vec3(0.0);
    bool local_26 = false;
    bool local_27 = false;
    bool local_28 = false;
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
    float b_12 = length((H_2 - (rd_1 * tc)));
    float t0_ = max((tc - infl), 0.0);
    if ((b_12 < infl)) {
        local_20 = ((tc + infl) > 0.0);
    } else {
        local_20 = false;
    }
    bool _e54 = local_20;
    if (_e54) {
        local_21 = (scene_len > t0_);
    } else {
        local_21 = false;
    }
    bool _e59 = local_21;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_;
        vec3 _e69 = pp;
        vec3 _e70 = v_4;
        vec3 hv = cross(_e69, _e70);
        float h2_ = dot(hv, hv);
        bool loop_init = true;
        while(true) {
            if (!loop_init) {
                int _e281 = i_6;
                i_6 = (_e281 + 1);
            }
            loop_init = false;
            int _e86 = i_6;
            if ((_e86 < 96)) {
            } else {
                break;
            }
            {
                vec3 _e89 = pp;
                float r_7 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_7);
                if ((r_7 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_7 > 12.5)) {
                    vec3 _e100 = pp;
                    vec3 _e101 = v_4;
                    local_22 = (dot(_e100, _e101) > 0.0);
                } else {
                    local_22 = false;
                }
                bool _e106 = local_22;
                if (_e106) {
                    break;
                }
                float dt_1 = clamp(((r_7 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_ = (r_7 * r_7);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_7))) * dt_1)));
                vec3 _e128 = pp;
                vec3 _e129 = v_4;
                pp = (_e128 + (_e129 * dt_1));
                float _e132 = travel;
                travel = (_e132 + (dt_1 * rs_l));
                if (!(sky)) {
                    float _e138 = travel;
                    local_23 = (_e138 > scene_len);
                } else {
                    local_23 = false;
                }
                bool _e141 = local_23;
                if (_e141) {
                    hit = true;
                    break;
                }
                float s0_2 = dot(prev, n_1);
                vec3 _e144 = pp;
                float s1_2 = dot(_e144, n_1);
                if ((disk_env > 0.001)) {
                    local_24 = ((s0_2 * s1_2) < 0.0);
                } else {
                    local_24 = false;
                }
                bool _e154 = local_24;
                if (_e154) {
                    vec3 _e155 = pp;
                    vec3 x_12 = mix(prev, _e155, (s0_2 / (s0_2 - s1_2)));
                    float dr = length(x_12);
                    if ((dr > 2.34)) {
                        local_25 = (dr < DISK_OUT);
                    } else {
                        local_25 = false;
                    }
                    bool _e167 = local_25;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_12, e1_), dot(x_12, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_12 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_12 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge_3 = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_12));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_15 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_15) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge_3) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_15 * g_15) * g_15), 4.0)) * 1.6));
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
        float w_5 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_4;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_5));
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
            vec2 uvb = mix(uv2_, _e311.xy, w_5);
            if ((_e311.z > 0.0)) {
                local_26 = all(greaterThan(uvb, vec2(0.001)));
            } else {
                local_26 = false;
            }
            bool _e324 = local_26;
            if (_e324) {
                local_27 = all(lessThan(uvb, vec2(0.999)));
            } else {
                local_27 = false;
            }
            bool on_1 = local_27;
            if (!(on_1)) {
                local_28 = (w_5 < 0.01);
            } else {
                local_28 = true;
            }
            bool _e339 = local_28;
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
        L.w = w_5;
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

vec3 grad3_(vec3 i_7) {
    uvec3 _e3 = pcg3d(uvec3(ivec3(i_7)));
    return ((vec3(_e3) * 4.656613e-10) - vec3(1.0));
}

float gnoise3_(vec3 p_15) {
    vec3 i_37 = floor(p_15);
    vec3 f_7 = (p_15 - i_37);
    vec3 u_13 = (((f_7 * f_7) * f_7) * ((f_7 * ((f_7 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_37);
    float n000_ = dot(_e15, f_7);
    vec3 _e22 = grad3_((i_37 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_7 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_37 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_7 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_37 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_7 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_37 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_7 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_37 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_7 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_37 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_7 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_37 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_7 - vec3(1.0, 1.0, 1.0)));
    float x0_ = mix(mix(n000_, n100_, u_13.x), mix(n010_, n110_, u_13.x), u_13.y);
    float x1_ = mix(mix(n001_, n101_, u_13.x), mix(n011_, n111_, u_13.x), u_13.y);
    return ((mix(x0_, x1_, u_13.z) * 0.75) + 0.5);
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

vec2 grad2_(vec2 i_8) {
    uvec3 _e5 = pcg3d(uvec3(ivec3(ivec2(i_8), 7)));
    return ((vec2(_e5.xy) * 4.656613e-10) - vec2(1.0));
}

float gnoise2_(vec2 p_17) {
    vec2 i_38 = floor(p_17);
    vec2 f_8 = (p_17 - i_38);
    vec2 u_14 = (((f_8 * f_8) * f_8) * ((f_8 * ((f_8 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_38);
    float a_34 = dot(_e15, f_8);
    vec2 _e21 = grad2_((i_38 + vec2(1.0, 0.0)));
    float b_13 = dot(_e21, (f_8 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_38 + vec2(0.0, 1.0)));
    float c_25 = dot(_e31, (f_8 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_38 + vec2(1.0, 1.0)));
    float d_29 = dot(_e41, (f_8 - vec2(1.0, 1.0)));
    return ((mix(mix(a_34, b_13, u_14.x), mix(c_25, d_29, u_14.x), u_14.y) * 0.9) + 0.5);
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

float mh(uint i_9, uint seed_10, uint k_2) {
    uint _e3 = pcg(k_2);
    uint _e5 = pcg((seed_10 ^ _e3));
    uint _e7 = pcg((i_9 ^ _e5));
    return (float(_e7) * 2.3283064e-10);
}

vec3 met_where(float fi_4, float seed_11) {
    uint i_39 = uint(fi_4);
    uint s_10 = uint(seed_11);
    float _e5 = mh(i_39, s_10, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_39, s_10, 6u);
        uint c_26 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_26, s_10, 1u);
        float ca_1 = (_e18 * TAU);
        float _e23 = mh(c_26, s_10, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_39, s_10, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_39, s_10, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos = ((vec2(cos(ca_1), sin(ca_1)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_26, s_10, 3u);
        float _e54 = mh(i_39, s_10, 9u);
        return vec3(pos, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_39, s_10, 1u);
    float a_35 = (_e60 * TAU);
    float _e65 = mh(i_39, s_10, 2u);
    float r_8 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_39, s_10, 3u);
    return vec3((cos(a_35) * r_8), (sin(a_35) * r_8), (2.5 + (9.5 * _e75)));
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
    float e_3 = (elev + (((_e20 - 0.5) * 0.3) * spread));
    return vec3((cos(e_3) * cos(phi)), sin(e_3), (cos(e_3) * sin(phi)));
}

vec3 ray_seg(vec3 rd_2, vec3 a_5, vec3 b_3) {
    float s_1 = 0.0;
    vec3 ab_2 = (b_3 - a_5);
    float l2_1 = max(dot(ab_2, ab_2), 1e-6);
    float rab = dot(rd_2, ab_2);
    float den = (l2_1 - (rab * rab));
    s_1 = clamp(((den > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_34 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_34) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_34) - (a_5 + (ab_2 * _e37)))), t_34, _e42);
}

float fw_ss(float a_6, float b_4, float x_6) {
    float t_35 = clamp(((x_6 - a_6) / (b_4 - a_6)), 0.0, 1.0);
    return ((t_35 * t_35) * (3.0 - (2.0 * t_35)));
}

float fw_radius(float d_3, float y) {
    return max(max((d_3 * 1.3), 170.0), (y * 1.15));
}

float fw_h(vec3 a_7, vec3 b_5, float t_1) {
    float w_6 = (b_5.x - a_7.x);
    float u_15 = clamp(((t_1 - a_7.x) / w_6), 0.0, 1.0);
    float u2_ = (u_15 * u_15);
    float u3_ = (u2_ * u_15);
    return (((a_7.y * (((2.0 * u3_) - (3.0 * u2_)) + 1.0)) + (b_5.y * ((3.0 * u2_) - (2.0 * u3_)))) + (w_6 * ((a_7.z * ((u3_ - (2.0 * u2_)) + u_15)) + (b_5.z * (u3_ - u2_)))));
}

float fw_tau(float t_2) {
    if ((t_2 < FW_BEAT)) {
        return t_2;
    }
    if ((t_2 < FW_REL)) {
        return FW_BEAT;
    }
    if ((t_2 < 42.2)) {
        float _e16 = fw_h(vec3(40.5, 40.0, 0.0), vec3(42.2, 34.6, -3.0), t_2);
        return _e16;
    }
    if ((t_2 < 42.55)) {
        float _e27 = fw_h(vec3(42.2, 34.6, -3.0), vec3(42.55, 32.0, -8.5), t_2);
        return _e27;
    }
    if ((t_2 < 42.88)) {
        float _e38 = fw_h(vec3(42.55, 32.0, -8.5), vec3(42.88, 31.1, -1.0), t_2);
        return _e38;
    }
    if ((t_2 < 43.3)) {
        float _e49 = fw_h(vec3(42.88, 31.1, -1.0), vec3(43.3, 28.37, -6.7), t_2);
        return _e49;
    }
    float u_16 = clamp(((t_2 - FW_REL) / 3.5999985), 0.0, 1.0);
    return (FW_BEAT - (((20.0 * u_16) * u_16) * (3.11 + (u_16 * (-5.05 + (u_16 * 2.94))))));
}

float fw_uneven(float a_8, float t_3) {
    float _e4 = fw_ss(42.15, 42.6, t_3);
    float _e9 = fw_ss(43.0, 43.45, t_3);
    return (((0.9 * _e4) * (1.0 - _e9)) * (sin(((a_8 * 2.0) + 0.8)) + (0.6 * sin(((a_8 * 3.0) - 1.2)))));
}

float fw_shut(float t_4) {
    bool local_29 = false;
    if (!((t_4 < 32.5))) {
        local_29 = (t_4 > 42.3);
    } else {
        local_29 = true;
    }
    bool _e9 = local_29;
    if (_e9) {
        return 0.0;
    }
    if ((t_4 < 36.4)) {
        float _e21 = fw_h(vec3(32.5, 0.0, 0.0), vec3(36.4, 0.15, 0.0), t_4);
        return _e21;
    }
    if ((t_4 < FW_LETGO)) {
        return FW_SHUT;
    }
    if ((t_4 < 41.5)) {
        float _e35 = fw_h(vec3(40.95, 0.15, 0.0), vec3(41.5, -0.03, 0.0), t_4);
        return _e35;
    }
    float _e44 = fw_h(vec3(41.5, -0.03, 0.0), vec3(42.3, 0.0, 0.0), t_4);
    return _e44;
}

float fw_tb(float tau_1) {
    return ((tau_1 > 30.0) ? (FW_HOLD - (FW_EASE * exp(((30.0 - tau_1) / FW_EASE)))) : tau_1);
}

float fw_up(float tau_2) {
    float x_13 = ((tau_2 - FW_UP_T0_) / FW_UP_DT);
    if ((x_13 <= 0.0)) {
        return 0.0;
    }
    if ((x_13 >= 9.0)) {
        return 1.0;
    }
    int i_40 = int(x_13);
    vec2 a_36 = FW_UP[i_40];
    vec2 b_14 = FW_UP[(i_40 + 1)];
    float _e34 = fw_h(vec3(0.0, a_36.x, (a_36.y * FW_UP_DT)), vec3(1.0, b_14.x, (b_14.y * FW_UP_DT)), (x_13 - float(i_40)));
    return _e34;
}

float fw_curl(float tau_3) {
    float _e3 = fw_ss(20.0, 29.0, tau_3);
    return _e3;
}

float fw_rim(float d_4) {
    return max(620.0, (d_4 + 480.0));
}

FwBend fw_bend(float tau_4, float t_5, float foot, vec3 mq, vec2 e, float edge, float top_1) {
    float d_30 = length(mq.xz);
    bool back = (t_5 >= FW_REL);
    float _e11 = fw_up(tau_4);
    float _e12 = fw_curl(tau_4);
    float curl = (back ? _e12 : _e11);
    float _e14 = fw_tb(tau_4);
    float _e17 = fw_ss(FW_WRAP0_, FW_SEAL, _e14);
    float _e19 = fw_radius(d_30, mq.y);
    float _e25 = fw_ss(FW_WRAP0_, 34.5, _e14);
    float r0_3 = ((max(foot, d_30) + 170.0) * (1.0 - _e25));
    float _e31 = fw_ss(20.0, 24.0, tau_4);
    float rc = mix(mix(3000.0, 700.0, (back ? curl : _e31)), _e19, _e17);
    float fm = mix((curl * 3.2), FW_PI, _e17);
    float _e43 = fw_ss(FW_UP_TAIL0_, FW_UP_TAIL1_, tau_4);
    float _e46 = fw_ss(FW_TAIL0_, FW_TAIL1_, fm);
    float tail = (1.0 - (back ? _e46 : _e43));
    float en = (max((edge - r0_3), 1.0) / (rc * max(fm, 0.001)));
    float fe = (fm * mix((1.0 - exp(-(en))), (0.63662 * atan((en * 1.5707963))), _e17));
    float _e69 = fw_shut(t_5);
    float _e76 = fw_ss(FW_WRAP0_, FW_HOLD, _e14);
    float fit = (max(((FW_MOUTH + _e69) - fe), 0.0) * _e76);
    float _e79 = fw_rim(d_30);
    return FwBend(tau_4, t_5, d_30, e, edge, top_1, r0_3, rc, fm, _e17, fit, mq.y, _e79, tail);
}

vec3 fw_roll(float R_1, float y_1, FwBend g) {
    bool local_30 = false;
    float f = 0.0;
    float u_17 = (R_1 - g.r0_);
    if (!((u_17 <= 0.0))) {
        local_30 = (g.fm < 0.001);
    } else {
        local_30 = true;
    }
    bool _e14 = local_30;
    if (_e14) {
        return vec3(R_1, y_1, 0.0);
    }
    float e_4 = (u_17 / (g.rc * g.fm));
    float x_14 = (e_4 * 1.5707963);
    float ex = exp(-(e_4));
    f = (g.fm * mix((1.0 - ex), (0.63662 * atan(x_14)), g.w));
    float _e35 = f;
    float _e41 = fw_ss((0.2 * g.edge), g.edge, R_1);
    f = min((_e35 + (g.fit * _e41)), 3.3);
    float _e53 = fw_ss((g.rim * 0.8), g.rim, R_1);
    float lip = ((34.0 * g.w) * pow(_e53, 2.0));
    float _e58 = f;
    float rem = (max((u_17 - (g.rc * _e58)), 0.0) * g.tail);
    float yy = ((y_1 * mix(mix(ex, (1.0 / (1.0 + (x_14 * x_14))), g.w), 1.0, g.tail)) - lip);
    float _e77 = f;
    float s_11 = sin(_e77);
    float _e79 = f;
    float c_27 = cos(_e79);
    float _e96 = f;
    return vec3(((g.r0_ + ((g.rc - yy) * s_11)) + (rem * c_27)), (((g.rc * (1.0 - c_27)) + (yy * c_27)) + (rem * s_11)), _e96);
}

vec2 fw_turned(float du, float dy, vec3 at, float d_5, float mh_1) {
    float c_28 = cos(at.z);
    float s_12 = sin(at.z);
    return vec2(((d_5 + (du * c_28)) + (dy * s_12)), (((-(du) * s_12) + (dy * c_28)) + mh_1));
}

vec3 fw_turn(float x3_, float Y, float z3_, vec3 at_1, FwBend g_1) {
    float dv_1 = ((-(x3_) * g_1.e.y) + (z3_ * g_1.e.x));
    vec2 _e26 = fw_turned((((x3_ * g_1.e.x) + (z3_ * g_1.e.y)) - at_1.x), (Y - at_1.y), at_1, g_1.d, g_1.pin);
    return vec3(((_e26.x * g_1.e.x) - (dv_1 * g_1.e.y)), _e26.y, ((_e26.x * g_1.e.y) + (dv_1 * g_1.e.x)));
}

vec3 fw_place(float R_2, float ca, float sa, float y_2, FwBend g_2) {
    vec3 _e5 = fw_roll(R_2, y_2, g_2);
    vec3 _e13 = fw_roll(g_2.d, g_2.pin, g_2);
    vec3 _e14 = fw_turn((_e5.x * ca), _e5.y, (_e5.x * sa), _e13, g_2);
    return _e14;
}

vec3 fw_seat(float d_6, float mh_2) {
    float _e2 = fw_radius(d_6, mh_2);
    float _e3 = fw_rim(d_6);
    float r0_4 = ((max(FW_LEN, d_6) + 170.0) * FW_TUBE_R0_);
    float rc_1 = mix(700.0, _e2, FW_TUBE_W);
    float fm_1 = mix(3.2, FW_PI, FW_TUBE_W);
    float u_18 = (d_6 - r0_4);
    if ((u_18 <= 0.0)) {
        return vec3(d_6, mh_2, 0.0);
    }
    float e_5 = (u_18 / (rc_1 * fm_1));
    float x_15 = (e_5 * 1.5707963);
    float ex_1 = exp(-(e_5));
    float f_9 = min((fm_1 * mix((1.0 - ex_1), (0.63662 * atan(x_15)), FW_TUBE_W)), 3.3);
    float _e41 = fw_ss((_e3 * 0.8), _e3, d_6);
    float lip_1 = (20.1722 * pow(_e41, 2.0));
    float yy_1 = ((mh_2 * mix(ex_1, (1.0 / (1.0 + (x_15 * x_15))), FW_TUBE_W)) - lip_1);
    float s_13 = sin(f_9);
    float c_29 = cos(f_9);
    return vec3((r0_4 + ((rc_1 - yy_1) * s_13)), ((rc_1 * (1.0 - c_29)) + (yy_1 * c_29)), f_9);
}

float fd_ss(float a_9, float b_6, float x_7) {
    return smoothstep(a_9, b_6, x_7);
}

vec3 fd_sample(vec2 uv_3) {
    vec4 _e9 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(clamp(uv_3, vec2(0.0), vec2(1.0)))), 0.0);
    vec3 _e11 = srgb_to_linear(_e9.xyz);
    return _e11;
}

vec3 fd_stars(vec3 dir_1) {
    vec3 c_30 = floor((dir_1 * 300.0));
    vec2 q_13 = fract(((c_30.xy + vec2((c_30.z * 37.7))) * vec2(0.1031, 0.1137)));
    float d_31 = dot(q_13, (q_13.yx + vec2(33.33)));
    float h_6 = fract(((q_13.x + d_31) * (q_13.y + d_31)));
    float s_14 = ((h_6 > 0.99) ? ((h_6 - 0.99) / 0.01) : 0.0);
    float glow = (0.5 + (0.5 * sin((((dir_1.x * 4.0) + (dir_1.y * 3.0)) + (dir_1.z * 5.0)))));
    return (mix(vec3(0.006, 0.005, 0.016), vec3(0.03, 0.012, 0.05), (glow * glow)) + ((vec3(0.8, 0.82, 1.0) * s_14) * s_14));
}

float fd_ring(int i_10) {
    switch(i_10) {
        case 0: {
            return 44.0;
        }
        case 1: {
            return 104.0;
        }
        case 2: {
            return 176.0;
        }
        case 3: {
            return 290.0;
        }
        default: {
            return 480.0;
        }
    }
}

float fd_slam(int i_11) {
    switch(i_11) {
        case 4: {
            return 44.1;
        }
        case 3: {
            return 45.2;
        }
        case 2: {
            return 46.3;
        }
        case 1: {
            return 47.4;
        }
        default: {
            return 48.7;
        }
    }
}

float fd_arc(float H_3) {
    float u_19 = (max(H_3, 0.0) / FD_FALL);
    return ((FD_ARC * u_19) * u_19);
}

float fd_fall(float tau_5) {
    return (tau_5 * (FD_V + (FD_B * tau_5)));
}

float fd_fall_inv(float H_4) {
    return ((sqrt((78400.0 + (111.52 * max(H_4, 0.0)))) - FD_V) / 55.76);
}

int fd_stop() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].w;
    return min(max(int((_e4 + 0.25)), 0), 6);
}

float fd_slip(float after) {
    int _e1 = fd_stop();
    if ((_e1 == 4)) {
        return ((307.88 * after) / (1.0 + (after / FD_OVER)));
    }
    return (84.0 * (1.0 - exp((-(after) / FD_SLIP))));
}

float fd_erf(float x_8) {
    float y_6 = clamp(x_8, -4.0, 4.0);
    return tanh(((1.1284 * y_6) + (((0.1009 * y_6) * y_6) * y_6)));
}

float fd_high(float R_3) {
    return ((5.0 * R_3) + 19.0);
}

float fd_over(float a_10, float R_4) {
    float u_20 = ((a_10 + FD_DROP) / FD_DROP);
    float _e6 = fd_high(R_4);
    return (_e6 * (1.0 - (u_20 * u_20)));
}

float fd_vc(float R_5) {
    float _e1 = fd_high(R_5);
    return ((2.0 * _e1) / FD_DROP);
}

vec3 fd_meld(float t_6, float R_6) {
    float a_37 = (t_6 - FD_TOUCH);
    float _e4 = fd_over(a_37, R_6);
    return vec3((R_6 + _e4), ((0.05 * (1.0 - exp((-(a_37) * 18.0)))) * exp((-(a_37) * 3.2))), (a_37 * 30.0));
}

float fd_sink(float a_11) {
    float _e3 = fd_ss(0.95, 1.95, a_11);
    return (1.0 - _e3);
}

float fd_wide(float a_12, float R_7) {
    float u_21 = clamp(((a_12 + 0.5) / 1.1), 0.0, 1.0);
    float v_23 = (1.0 - ((u_21 * u_21) * sqrt(u_21)));
    float _e20 = fd_sink(a_12);
    return (((0.4725 * R_7) * (1.0 - (v_23 * v_23))) * _e20);
}

float fd_land(float a_13, float R_8) {
    float full = (1.35 * R_8);
    float _e5 = fd_over(FD_MEET, R_8);
    if ((a_13 < FD_MEET)) {
        float u_22 = clamp(((a_13 + 0.5) / 0.42000002), 0.0, 1.0);
        float u3_1 = ((u_22 * u_22) * u_22);
        float _e17 = fd_wide(a_13, R_8);
        float _e19 = fd_wide(FD_MEET, R_8);
        return (_e17 + (((_e5 - _e19) * u3_1) * u3_1));
    }
    float s_15 = (a_13 - FD_MEET);
    float rise = (1.0 - ((1.0 - (_e5 / full)) * exp((-(s_15) / 0.16))));
    float _e38 = fd_ss(0.0, 0.45, s_15);
    float _e52 = fd_sink(a_13);
    float _e56 = fd_ss(1.7, 2.15, a_13);
    float _e61 = fd_ss(2.15, 2.9, a_13);
    return (full * (((rise + (((0.2 * _e38) * exp((-1.4 * s_15))) * sin(((6.2 * s_15) - 1.35)))) * _e52) - ((0.08 * _e56) * (1.0 - _e61))));
}

vec2 fd_prof(float y_3) {
    float a_38 = (y_3 + 1.0);
    float b_15 = (FD_TIP - y_3);
    float rb = sqrt(b_15);
    float q_14 = (0.25773 + (y_3 * (0.09111 + (y_3 * (-0.07338 + (y_3 * (-0.05797 + (y_3 * 0.03297))))))));
    float dq = (0.09111 + (y_3 * (-0.14676 + (y_3 * (-0.17391 + (y_3 * 0.13188))))));
    float b2_ = ((b_15 * b_15) * rb);
    return vec2(((a_38 * b2_) * q_14), (((b2_ * q_14) - ((((2.5 * a_38) * b_15) * rb) * q_14)) + ((a_38 * b2_) * dq)));
}

vec2 fd_foot(float a_14, float h, float R_9) {
    bool local_31 = false;
    if (!((a_14 < FD_MEET))) {
        local_31 = (a_14 > 0.4);
    } else {
        local_31 = true;
    }
    bool _e11 = local_31;
    if (_e11) {
        return vec2(0.0, 1.0);
    }
    float _e15 = fd_land(a_14, R_9);
    float y_7 = clamp(((_e15 - h) / R_9), -1.0, FD_TIP);
    vec2 _e21 = fd_prof(y_7);
    float rho_2 = (R_9 * sqrt(max(_e21.x, 0.0)));
    float _e31 = fd_ss(0.0, 0.2, a_14);
    float _e42 = fd_ss(0.12, 0.26, a_14);
    float top_2 = (((_e15 + ((0.02 * R_9) * _e31)) + (FD_FOOT * R_9)) - ((_e15 + (0.4 * R_9)) * _e42));
    return vec2(max(top_2, 0.0), (rho_2 + (0.12 * R_9)));
}

float fd_brake_t() {
    float _e1 = fd_fall(FD_BRAKE);
    return ((2.0 * _e1) / 307.88);
}

float fd_since(float t_7) {
    int _e3 = fd_stop();
    return max((t_7 - ((_e3 == 4) ? 2.9 : FD_STOP)), 0.0);
}

FdDrop fd_drop(float t_8, float dist, vec2 side) {
    float h_1 = 0.0;
    float sx = 1.0;
    float sy = 1.0;
    float piv = FD_PIV;
    float rip = 0.0;
    float ph = 0.0;
    vec2 sway = vec2(0.0);
    vec2 foot_1 = vec2(0.0, 1.0);
    bool local_32 = false;
    bool local_33 = false;
    float R_12 = clamp((dist * 0.05), 5.0, 15.0);
    float _e8 = fd_high(R_12);
    float stop_h = (R_12 + _e8);
    h_1 = stop_h;
    float _e28 = fd_brake_t();
    int _e29 = fd_stop();
    float brake_t = ((_e29 == 4) ? _e28 : 0.0);
    float at_rest = (2.9 + brake_t);
    if ((brake_t > 0.0)) {
        local_32 = (t_8 >= 2.9);
    } else {
        local_32 = false;
    }
    bool _e43 = local_32;
    if (_e43) {
        local_33 = (t_8 < at_rest);
    } else {
        local_33 = false;
    }
    bool _e48 = local_33;
    if (_e48) {
        float u_23 = ((t_8 - 2.9) / brake_t);
        float _e53 = fd_fall(FD_BRAKE);
        h_1 = (stop_h + (_e53 * (1.0 - (2.0 * ((u_23 - ((u_23 * u_23) * u_23)) + ((((0.5 * u_23) * u_23) * u_23) * u_23))))));
        sy = (1.0 - ((0.24 * u_23) * (1.0 - u_23)));
        float _e76 = sy;
        sx = (1.0 / sqrt(_e76));
        piv = -1.0;
    } else {
        if ((t_8 < FD_STOP)) {
            float _e85 = fd_fall((FD_STOP - t_8));
            h_1 = (stop_h + _e85);
        } else {
            if ((t_8 < FD_TOUCH)) {
                float a_39 = (t_8 - max(FD_STOP, ((brake_t > 0.0) ? at_rest : FD_STOP)));
                float _e102 = fd_ss(0.25, 0.5, a_39);
                float e_6 = (exp((-(a_39) * 5.5)) * (1.0 - _e102));
                int _e106 = fd_stop();
                float wob_1 = ((_e106 == 4) ? 0.15 : 1.0);
                sy = (1.0 - (((0.055 * wob_1) * e_6) * sin((a_39 * 14.0))));
                float _e121 = sy;
                sx = (1.0 / sqrt(_e121));
                rip = (((0.015 * wob_1) * e_6) * (1.0 - exp((-(a_39) * 30.0))));
                ph = (a_39 * 24.0);
                sway = ((((side * 0.035) * wob_1) * e_6) * sin((a_39 * 10.0)));
                int _e145 = fd_stop();
                if ((_e145 == 3)) {
                    float _e150 = fd_ss(0.0, 0.12, a_39);
                    float _e164 = fd_ss(0.85, 1.05, a_39);
                    float sq = (((_e150 * exp((-(a_39) * 1.9))) * cos((7.85 * (a_39 - 0.12)))) * (1.0 - _e164));
                    sy = (1.0 - (0.5 * sq));
                    float _e172 = sy;
                    sx = (1.0 / sqrt(_e172));
                    piv = -1.0;
                    rip = ((0.03 * exp((-(a_39) * 3.0))) * (1.0 - exp((-(a_39) * 30.0))));
                    ph = (a_39 * 16.0);
                    sway = vec2(0.0);
                }
                if ((t_8 > FD_HANG)) {
                    float _e198 = fd_over((t_8 - FD_TOUCH), R_12);
                    h_1 = (R_12 + _e198);
                    float _e202 = h_1;
                    vec2 _e203 = fd_foot((t_8 - FD_TOUCH), _e202, R_12);
                    foot_1 = _e203;
                }
            } else {
                vec3 _e204 = fd_meld(t_8, R_12);
                h_1 = _e204.x;
                rip = _e204.y;
                ph = _e204.z;
                float _e210 = h_1;
                vec2 _e211 = fd_foot((t_8 - FD_TOUCH), _e210, R_12);
                foot_1 = _e211;
            }
        }
    }
    float _e212 = h_1;
    float _e213 = sx;
    float _e216 = sy;
    float _e217 = piv;
    float _e218 = rip;
    float _e219 = ph;
    vec2 _e220 = sway;
    float _e222 = foot_1.x;
    float _e224 = foot_1.y;
    return FdDrop(R_12, stop_h, _e212, max(_e213, 0.001), _e216, _e217, _e218, _e219, _e220, _e222, _e224);
}

float fd_bead(vec3 pIn, FdDrop d_7) {
    vec3 p_19 = vec3(0.0);
    float e_1 = 0.0;
    p_19 = (pIn / vec3(d_7.R));
    float sc_1 = min(min(d_7.sx, d_7.sy), 1.0);
    float _e13 = p_19.y;
    p_19.y = (((_e13 - d_7.piv) / d_7.sy) + d_7.piv);
    float _e21 = p_19.x;
    float _e25 = p_19.y;
    float _e27 = p_19.z;
    p_19 = vec3((_e21 / d_7.sx), _e25, (_e27 / d_7.sx));
    float _e32 = p_19.y;
    float u_24 = clamp(((_e32 + 1.0) / 2.72), 0.0, 1.0);
    vec3 _e40 = p_19;
    vec2 o_3 = (_e40.xz - ((d_7.sway * u_24) * u_24));
    float rr = dot(o_3, o_3);
    float _e49 = p_19.y;
    if ((_e49 >= FD_TIP)) {
        float _e53 = p_19.y;
        float _e57 = p_19.y;
        e_1 = sqrt((rr + ((_e53 - FD_TIP) * (_e57 - FD_TIP))));
    } else {
        float _e64 = p_19.y;
        if ((_e64 <= -1.0)) {
            float _e68 = p_19.y;
            float _e72 = p_19.y;
            e_1 = sqrt((rr + ((_e68 + 1.0) * (_e72 + 1.0))));
        } else {
            float _e79 = p_19.y;
            vec2 _e80 = fd_prof(_e79);
            float _e84 = p_19.y;
            float _e93 = p_19.y;
            float _e94 = fd_ss(-0.9, -0.3, _e93);
            float m_4 = (1.0 + ((d_7.rip * sin((d_7.ph - (_e84 * 5.0)))) * _e94));
            e_1 = ((rr - ((_e80.x * m_4) * m_4)) / sqrt((((4.0 * rr) + (((((_e80.y * _e80.y) * m_4) * m_4) * m_4) * m_4)) + 0.0001)));
        }
    }
    float _e116 = e_1;
    return ((_e116 * d_7.R) * sc_1);
}

vec3 fd_bead_n(vec3 pIn_1, FdDrop d_8) {
    vec3 p_20 = vec3(0.0);
    p_20 = (pIn_1 / vec3(d_8.R));
    float _e8 = p_20.y;
    p_20.y = (((_e8 - d_8.piv) / d_8.sy) + d_8.piv);
    float _e16 = p_20.x;
    float _e20 = p_20.y;
    float _e25 = p_20.z;
    p_20 = vec3((_e16 / d_8.sx), clamp(_e20, -1.0, FD_TIP), (_e25 / d_8.sx));
    float _e30 = p_20.y;
    float u_25 = ((_e30 + 1.0) / 2.72);
    vec3 _e35 = p_20;
    vec2 o_4 = (_e35.xz - ((d_8.sway * u_25) * u_25));
    float _e42 = p_20.y;
    vec2 _e43 = fd_prof(_e42);
    float _e47 = p_20.y;
    float _e48 = fd_ss(-0.9, -0.3, _e47);
    float _e51 = p_20.y;
    float a_40 = (d_8.ph - (_e51 * 5.0));
    float m_5 = (1.0 + ((d_8.rip * sin(a_40)) * _e48));
    float dm = (((-5.0 * d_8.rip) * cos(a_40)) * _e48);
    float gy_1 = (((((-2.0 * dot(o_4, d_8.sway)) * 2.0) * u_25) / 2.72) - (((_e43.y * m_5) * m_5) + (((2.0 * _e43.x) * m_5) * dm)));
    return normalize((vec3(((2.0 * o_4.x) / d_8.sx), (gy_1 / d_8.sy), ((2.0 * o_4.y) / d_8.sx)) + vec3(0.0, -1e-5, 0.0)));
}

vec4 fd_foot_at(vec3 pIn_2, FdDrop d_9) {
    vec3 q_15 = (pIn_2 + vec3(0.0, (d_9.h + (FD_FOOT * d_9.R)), 0.0));
    vec3 s_16 = vec3((q_15.x / d_9.pw), (q_15.y / d_9.pool), (q_15.z / d_9.pw));
    float l_2 = max(length(s_16), 0.001);
    vec3 g_16 = vec3((s_16.x / d_9.pw), (s_16.y / d_9.pool), (s_16.z / d_9.pw));
    return vec4((g_16 / vec3(max(length(g_16), 0.0001))), ((l_2 - 1.0) * min(d_9.pool, d_9.pw)));
}

float fd_blend(float a_15, float b_7, float k_3) {
    return clamp((0.5 + ((0.5 * (b_7 - a_15)) / k_3)), 0.0, 1.0);
}

float fd_sdf(vec3 pIn_3, FdDrop d_10) {
    float _e2 = fd_bead(pIn_3, d_10);
    if ((d_10.pool <= 0.0)) {
        return _e2;
    }
    vec4 _e6 = fd_foot_at(pIn_3, d_10);
    float b_16 = _e6.w;
    float k_7 = (0.22 * d_10.R);
    float _e11 = fd_blend(_e2, b_16, k_7);
    return (mix(b_16, _e2, _e11) - ((k_7 * _e11) * (1.0 - _e11)));
}

vec3 fd_normal(vec3 pIn_4, FdDrop d_11) {
    vec3 _e2 = fd_bead_n(pIn_4, d_11);
    if ((d_11.pool <= 0.0)) {
        return _e2;
    }
    vec4 _e6 = fd_foot_at(pIn_4, d_11);
    float _e8 = fd_bead(pIn_4, d_11);
    float _e13 = fd_blend(_e8, _e6.w, (0.22 * d_11.R));
    return normalize(mix(_e6.xyz, _e2, _e13));
}

vec2 fd_side(float ang_4, float a_16) {
    float _e2 = seed_v();
    float s_17 = (_e2 * 2.399);
    return vec2((((0.52 * sin((ang_4 + s_17))) + (0.34 * sin((((2.0 * ang_4) + (s_17 * 1.7)) - (0.9 * a_16))))) + (0.22 * sin((((3.0 * ang_4) - (s_17 * 2.3)) + (1.4 * a_16))))), (((0.5 * sin(((ang_4 - (s_17 * 1.3)) + 2.1))) + (0.36 * sin((((2.0 * ang_4) + (s_17 * 0.7)) + (1.1 * a_16))))) + (0.2 * sin((((5.0 * ang_4) + (s_17 * 3.1)) - (1.3 * a_16))))));
}

vec3 fd_glow(vec3 colIn, float t_9, vec3 v_6, vec3 G, vec3 P, float lit_1, float far_1, FdDrop d_12) {
    bool local_34 = false;
    vec3 col_1 = vec3(0.0);
    float a_41 = (t_9 - FD_TOUCH);
    if (!((a_41 < -0.32999998))) {
        local_34 = (a_41 > 3.0);
    } else {
        local_34 = true;
    }
    bool _e18 = local_34;
    if (_e18) {
        return colIn;
    }
    col_1 = colIn;
    float R_13 = d_12.R;
    vec3 H_5 = (G + vec3(0.0, (0.4 * R_13), 0.0));
    float hd = dot(H_5, v_6);
    float miss = length((H_5 - (v_6 * hd)));
    float seen_2 = ((far_1 > (hd - (3.0 * R_13))) ? 1.0 : 0.35);
    float rr_1 = length(P.xz);
    float _e42 = fd_ss(FD_MEET, 0.020000003, a_41);
    float _e45 = fd_ss(-0.32999998, FD_MEET, a_41);
    float _e64 = fd_ss(0.35, 0.85, a_41);
    float g1_ = (((0.22 * _e45) + (_e42 * (0.78 + (0.5 * exp((-(max((a_41 - FD_MEET), 0.0)) / 0.16)))))) * (1.0 - _e64));
    if ((g1_ > 0.0)) {
        float neck = ((d_12.pool > 0.0) ? max((d_12.pw - (0.12 * R_13)), (0.15 * R_13)) : (0.15 * R_13));
        if ((lit_1 > 0.0)) {
            vec2 _e92 = fd_side((atan(P.z, P.x) + (rr_1 / (3.2 * R_13))), a_41);
            float edge_4 = (neck * (1.0 + (0.12 * _e92.x)));
            float x_16 = max((rr_1 - edge_4), 0.0);
            float _e112 = fd_land(a_41, R_13);
            float e_7 = (exp((-(x_16) / ((0.55 + (0.22 * _e92.y)) * R_13))) * exp((-(max((P.y - _e112), 0.0)) / (0.8 * R_13))));
            float hot_1 = exp((-(abs((rr_1 - edge_4))) / (0.14 * R_13)));
            vec3 _e129 = col_1;
            vec3 _e130 = col_1;
            vec3 _e134 = col_1;
            col_1 = (_e129 + (((((_e130 * 1.2) * e_7) + ((((_e134 * 1.1) + vec3(0.086, 0.093, 0.11000001)) * hot_1) * e_7)) * g1_) * lit_1));
        }
        vec3 _e148 = col_1;
        col_1 = (_e148 + (((vec3(0.07740001, 0.0837, 0.09900001) * g1_) * seen_2) * exp(((-(miss) * miss) / ((2.0 * R_13) * R_13)))));
    }
    float _e166 = fd_ss(0.25, 0.75, a_41);
    float _e169 = fd_ss(0.75, 3.0, a_41);
    float g2_ = (_e166 * (1.0 - _e169));
    if ((g2_ > 0.0)) {
        float _e177 = fd_ss(0.3, 3.0, a_41);
        float wide = (R_13 * (3.0 + (1.0 * _e177)));
        if ((lit_1 > 0.0)) {
            float x_17 = (rr_1 / wide);
            vec3 _e186 = col_1;
            vec3 _e187 = col_1;
            col_1 = (_e186 + ((((((_e187 * 1.0) + vec3(0.025799999, 0.0279, 0.033)) * exp((-(x_17) * x_17))) * exp((-(max((abs(P.y) - 6.0), 0.0)) / (1.2 * R_13)))) * g2_) * lit_1));
        }
        vec3 _e214 = col_1;
        col_1 = (_e214 + (((vec3(0.043, 0.0465, 0.055000003) * g2_) * seen_2) * exp(((-(miss) * miss) / ((wide * wide) * 0.9)))));
    }
    vec3 _e230 = col_1;
    return _e230;
}

FdLight fd_light() {
    vec4 _e2 = _group_0_binding_4_fs.sun;
    vec3 sun_1 = normalize(_e2.xyz);
    float day = smoothstep(-0.2, 0.1, sun_1.y);
    float sun_up = smoothstep(-0.12, 0.06, sun_1.y);
    float warm = ((1.0 - smoothstep(0.02, 0.4, sun_1.y)) * smoothstep(-0.2, -0.02, sun_1.y));
    float moon = smoothstep(-0.02, -0.2, sun_1.y);
    vec3 L_2 = normalize((((sun_1.y > -0.04) ? sun_1 : -(sun_1)) + vec3(0.0, 0.03, 0.0)));
    vec4 _e41 = _group_0_binding_4_fs.sky_color;
    vec3 _e43 = srgb_to_linear(_e41.xyz);
    vec3 amb = mix(vec3(0.03, 0.035, 0.05), ((_e43 * 0.85) + vec3(0.04)), day);
    vec3 sunc = ((mix(vec3(1.35, 1.24, 1.06), mix(vec3(1.5, 0.68, 0.3), vec3(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun_1.y)), warm) * sun_up) + (vec3(0.07, 0.09, 0.14) * moon));
    return FdLight(L_2, sunc, amb, mix(vec3(0.02, 0.025, 0.04), (_e43 * 1.05), day));
}

vec3 fd_stopk(int mode) {
    switch(mode) {
        case 1: {
            return vec3(0.0, 0.03, 0.04);
        }
        case 2: {
            return vec3(0.6, 0.04, 0.05);
        }
        case 3: {
            return vec3(0.35, 0.04, 0.035);
        }
        case 4: {
            return vec3(1.0, 0.6, 0.3);
        }
        case 5: {
            return vec3(0.0, 0.04, 0.05);
        }
        default: {
            return vec3(1.0, 0.05, 0.09);
        }
    }
}

FdMist fd_trail(vec3 v_7, vec3 C, FdDrop d_13, vec2 way, float t_10, float px_2, FdLight li, float far_2) {
    FdMist m_1 = FdMist(vec3(0.0), 0.0, vec3(0.0), vec4(0.0));
    vec2 nearest = vec2(0.0);
    float sc = 0.0;
    int i_12 = 0;
    bool local_35 = false;
    float n1_ = 0.5;
    float n2_ = 0.5;
    float n3_ = 0.5;
    float dtau = 0.0;
    vec3 alb = vec3(0.0);
    vec3 c_11 = vec3(0.0);
    vec3 fc = vec3(0.0);
    float a2_ = max(dot(v_7.xz, v_7.xz), 0.0001);
    float head0_ = (d_13.h - d_13.stop_h);
    float _e26 = fd_arc(head0_);
    float _e29 = fd_arc(head0_);
    vec3 S_8 = (C - vec3((way.x * _e26), head0_, (way.y * _e29)));
    nearest = S_8.xz;
    vec2 _e35 = nearest;
    sc = (dot(_e35, v_7.xz) / a2_);
    bool loop_init_2 = true;
    while(true) {
        if (!loop_init_2) {
            int _e58 = i_12;
            i_12 = (_e58 + 1);
        }
        loop_init_2 = false;
        int _e42 = i_12;
        if ((_e42 < 3)) {
        } else {
            break;
        }
        {
            float _e47 = sc;
            float _e51 = fd_arc(((v_7.y * _e47) - S_8.y));
            nearest = (S_8.xz + (way * _e51));
            vec2 _e54 = nearest;
            sc = (dot(_e54, v_7.xz) / a2_);
        }
    }
    float _e61 = sc;
    if (!((_e61 <= 0.0))) {
        float _e67 = sc;
        local_35 = (_e67 > far_2);
    } else {
        local_35 = true;
    }
    bool _e70 = local_35;
    if (_e70) {
        FdMist _e71 = m_1;
        return _e71;
    }
    float _e72 = fd_since(t_10);
    float _e74 = sc;
    float ycl = ((v_7.y * _e74) - C.y);
    float gy_2 = (ycl + d_13.h);
    if ((gy_2 < -1.0)) {
        FdMist _e82 = m_1;
        return _e82;
    }
    float tipy = (FD_TIP * d_13.R);
    float yw = ((ycl + d_13.h) - d_13.stop_h);
    int _e90 = fd_stop();
    vec3 _e91 = fd_stopk(_e90);
    float _e93 = fd_slip(_e72);
    float laid = ((yw + ((_e91.x * _e93) * exp((-(max(yw, 0.0)) / ((_e90 == 4) ? 900.0 : 170.0))))) - tipy);
    float head = (d_13.h - d_13.stop_h);
    float _e119 = fd_ss((head - (0.1 * d_13.R)), (head + (0.9 * d_13.R)), laid);
    if ((_e119 <= 0.0)) {
        FdMist _e122 = m_1;
        return _e122;
    }
    float _e124 = fd_fall_inv(laid);
    float te = (FD_STOP - _e124);
    float age = max((t_10 - te), 0.0);
    float _e131 = fd_ss(-2.5, 1.5, te);
    float _e134 = fd_ss(2500.0, 1100.0, laid);
    float wa = min(age, 18.0);
    vec2 bend = ((vec2((sin(((laid * 0.0071) + 1.3)) + (0.5 * sin((laid * 0.019)))), (cos((laid * 0.0053)) + (0.5 * sin(((laid * 0.023) + 2.0))))) * wa) * (1.5 + (0.18 * wa)));
    float _e167 = sc;
    vec2 _e169 = nearest;
    vec2 off_2 = ((v_7.xz * _e167) - (_e169 + bend));
    float hx = length(off_2);
    float _e175 = fd_ss(26.0, 0.0, gy_2);
    float _e180 = fd_ss(0.0, 0.1, _e72);
    float flare = ((10.0 * _e175) * _e180);
    float _e231 = sc;
    float rad = max(((((mix((0.3 * d_13.R), ((0.72 * d_13.R) + 1.5), (1.0 - exp((-(age) / 0.14)))) + (3.4 * sqrt(age))) + (1.1 * max((t_10 - FD_STOP), 0.0))) + flare) + ((_e90 == 5) ? ((11.0 * (1.0 - exp((-(_e72) / 0.3)))) * exp((-(max(yw, 0.0)) / 50.0))) : 0.0)), ((1.5 * px_2) * _e231));
    if ((hx >= (rad * 3.4))) {
        FdMist _e237 = m_1;
        return _e237;
    }
    float sn = max(sqrt(a2_), 0.08);
    float sw = ((2.2 * rad) + 3.0);
    float _e247 = seed_v();
    float tw = ((laid * 0.045) + _e247);
    float ct = cos(tw);
    float st = sin(tw);
    float _e265 = seed_v();
    float _e268 = seed_v();
    vec3 across = ((vec3(((ct * off_2.x) - (st * off_2.y)), 0.0, ((st * off_2.x) + (ct * off_2.y))) / vec3(sw)) + vec3((_e265 * 0.31), (_e268 * 0.17), 0.0));
    float lv = log2((sw / 8.0));
    float lk = floor(lv);
    float lf = (lv - lk);
    float sA = (8.0 * exp2(lk));
    vec3 lp_1 = vec3(0.0, laid, 0.0);
    vec3 qa = (((lp_1 / vec3(sA)) + across) + vec3((lk * 17.3), (lk * 5.1), 0.0));
    vec3 qb = (((lp_1 / vec3((2.0 * sA))) + across) + vec3(((lk + 1.0) * 17.3), ((lk + 1.0) * 5.1), 0.0));
    float lsp = (1.0 / sqrt(((lf * lf) + ((1.0 - lf) * (1.0 - lf)))));
    float qs = (1.0 / sw);
    float _e323 = sc;
    float along_1 = (((_e323 * px_2) / sn) * qs);
    float thru = (((((2.0 * sqrt(max((((2.1 * rad) * rad) - (hx * hx)), 0.0))) * abs(v_7.y)) / sn) * qs) + 0.001);
    float w1_ = min(clamp((2.0 * sqrt((1.0 / thru))), 0.0, 1.0), clamp((2.0 - (10.0 * along_1)), 0.0, 1.0));
    float w2_ = min(clamp((2.0 * sqrt((0.385 / thru))), 0.0, 1.0), clamp((2.0 - ((10.0 * along_1) * 2.6)), 0.0, 1.0));
    float w3_ = min(clamp((2.0 * sqrt((0.164 / thru))), 0.0, 1.0), clamp((2.0 - ((10.0 * along_1) * 6.1)), 0.0, 1.0));
    if ((w1_ > 0.0)) {
        vec3 o_5 = vec3(0.0, 0.0, (0.06 * age));
        float _e398 = gnoise3_((qa + o_5));
        float _e400 = gnoise3_((qb + o_5));
        n1_ = (0.5 + ((mix(_e398, _e400, lf) - 0.5) * lsp));
    }
    if ((w2_ > 0.0)) {
        vec3 o_6 = vec3(4.0, (0.08 * age), 1.0);
        float _e417 = gnoise3_(((qa * 2.6) + o_6));
        float _e421 = gnoise3_(((qb * 2.6) + o_6));
        n2_ = (0.5 + ((mix(_e417, _e421, lf) - 0.5) * lsp));
    }
    if ((w3_ > 0.0)) {
        vec3 o_7 = vec3(1.0, 7.0, (0.15 * age));
        float _e438 = gnoise3_(((qa * 6.1) + o_7));
        float _e442 = gnoise3_(((qb * 6.1) + o_7));
        n3_ = (0.5 + ((mix(_e438, _e442, lf) - 0.5) * lsp));
    }
    float _e451 = n1_;
    float _e459 = n2_;
    float _e466 = n3_;
    float puff = (((0.5 + ((0.72 * w1_) * (_e451 - 0.5))) + ((0.42 * w2_) * (_e459 - 0.5))) + ((0.16 * w3_) * (_e466 - 0.5)));
    float rw = (rad * (0.45 + puff));
    float rr_2 = (hx / rw);
    float _e482 = fd_ss(2.3, 1.5, rr_2);
    float prof = (exp(((-(rr_2) * rr_2) * 1.4)) * _e482);
    float gin = (1.0 / max(sn, 0.5));
    float _e495 = fd_ss(0.5, 11.0, (t_10 - FD_STOP));
    float thr = (mix(0.32, 0.12, _e134) + (0.2 * _e495));
    float mm = (((puff - thr) * 3.2) + (0.3 * exp((-(age) / 0.8))));
    float sl_1 = ((0.448 * sqrt((((0.384 * (1.0 - (w1_ * w1_))) + (0.09 * (1.0 - (w2_ * w2_)))) + (0.0064 * (1.0 - (w3_ * w3_)))))) + 0.001);
    float mz = (mm / sl_1);
    float dens_1 = clamp(((mz > 30.0) ? mm : (sl_1 * log((1.0 + exp(max(mz, -30.0)))))), 0.0, 1.0);
    float sig = ((0.24 + ((0.5 * exp((-(age) / 0.6))) * _e131)) * mix(0.6, 1.15, _e134));
    float _e558 = fd_ss(-3.9, -3.1, t_10);
    dtau = (((((((sig * prof) * dens_1) * 1.6) * rad) * gin) * _e119) * _e558);
    float _e570 = fd_ss(3.9, FD_GONE, t_10);
    float left = (1.0 - _e570);
    if ((left < 1.0)) {
        float _e575 = dtau;
        dtau = -(log(max((1.0 - ((1.0 - exp(-(_e575))) * left)), 0.0001)));
    }
    vec3 nrm_1 = normalize(((vec3(off_2.x, 0.0, off_2.y) - (v_7 * (0.6 * rad))) + vec3(0.0, 0.0001, 0.0)));
    float _e601 = n1_;
    float ln = (0.5 + (w1_ * (_e601 - 0.5)));
    float lit_2 = ((0.35 + (0.65 * clamp(((dot(nrm_1, li.L) * 0.5) + 0.5), 0.0, 1.0))) * (0.6 + ((0.8 * ln) * ln)));
    alb = mix(vec3(0.74, 0.74, 0.76), vec3(0.115, 0.1, 0.09), _e134);
    vec3 _e634 = alb;
    vec3 _e635 = alb;
    float _e643 = fd_ss(FD_STOP, FD_GONE, t_10);
    alb = mix(_e634, ((_e635 * 1.35) + vec3(0.03)), _e643);
    vec3 _e645 = alb;
    c_11 = (_e645 * (((li.sunc * lit_2) * 0.85) + (li.amb * (0.6 + (0.4 * ln)))));
    vec3 _e659 = c_11;
    c_11 = (_e659 + (((vec3(1.2, 0.42, 0.09) * exp((-(age) / 0.1))) * _e131) * (0.4 + (0.6 * ln))));
    vec3 _e676 = c_11;
    float _e678 = sc;
    c_11 = mix(_e676, li.haze, ((1.0 - exp((-(_e678) / 3000.0))) * 0.5));
    vec3 _e689 = c_11;
    m_1.c = _e689;
    float _e691 = dtau;
    m_1.tau = _e691;
    float spd = (FD_V + (55.76 * max((FD_STOP - te), 0.0)));
    float db = max((laid - head), 0.0);
    float u_26 = (db / (34.0 + (0.055 * spd)));
    float _e717 = sc;
    float fw = max((d_13.R * (0.74 - (0.42 * clamp(u_26, 0.0, 1.0)))), ((1.4 * px_2) * _e717));
    float _e720 = n2_;
    float tore = ((u_26 + ((1.3 * (_e720 - 0.5)) * clamp((u_26 * 2.0), 0.0, 1.0))) + (((0.5 * sin(((t_10 * 31.0) + (laid * 0.17)))) * clamp((u_26 * 1.4), 0.0, 1.0)) * 0.3));
    float _e746 = n1_;
    float ee = ((hx / fw) * (1.0 + ((0.9 * (_e746 - 0.5)) * clamp((u_26 * 3.0), 0.0, 1.0))));
    float _e760 = fd_ss(1.15, 0.45, ee);
    float _e763 = fd_ss(1.25, 0.7, tore);
    float body = ((((_e760 * _e763) * _e131) * _e119) * exp((-(_e72) / _e91.y)));
    if ((body > 0.0)) {
        float heat = clamp(((1.0 - (0.8 * tore)) - (0.45 * ee)), 0.0, 1.0);
        float _e792 = fd_ss(0.05, 0.4, heat);
        fc = mix(vec3(0.62, 0.09, 0.015), vec3(1.0, 0.36, 0.05), _e792);
        vec3 _e795 = fc;
        float _e802 = fd_ss(0.4, 0.68, heat);
        fc = mix(_e795, vec3(1.0, 0.72, 0.2), _e802);
        vec3 _e804 = fc;
        float _e811 = fd_ss(0.68, 0.92, heat);
        fc = mix(_e804, vec3(1.0, 0.97, 0.82), _e811);
        vec3 _e814 = fc;
        m_1.fire = vec4(_e814, body);
    }
    float fh = (((1.0 - _e131) * exp((-(age) / 0.45))) * _e558);
    float fprof = exp((-(pow((hx / max((rad * 0.6), 0.5)), 2.0)) * 1.6));
    m_1.glow = ((vec3(2.0, 1.9, 1.75) * fh) * min(((fprof * rad) * 0.3), 1.0));
    FdMist _e847 = m_1;
    return _e847;
}

vec3 fd_sheath(vec3 colIn_1, vec3 v_8, vec3 C_1, FdDrop d_14, float t_11, float s_end, float jit) {
    bool local_36 = false;
    bool local_37 = false;
    float T = 1.0;
    vec3 E = vec3(0.0);
    int i_13 = 0;
    float e_2 = 0.0;
    bool local_38 = false;
    vec3 c_12 = vec3(0.0);
    float _e7 = fd_since(t_11);
    float _e10 = fd_ss(-2.1, 3.1000001, t_11);
    int _e11 = fd_stop();
    vec3 _e12 = fd_stopk(_e11);
    float on_2 = (_e10 * exp((-(_e7) / _e12.z)));
    if ((on_2 < 0.01)) {
        return colIn_1;
    }
    int _e20 = fd_stop();
    float over = ((_e20 == 4) ? 0.16 : 1.0);
    float grow = (1.0 + ((_e7 * 2.5) * over));
    float _e32 = fd_slip(_e7);
    float _e36 = fd_fall(FD_BRAKE);
    int _e40 = fd_stop();
    if ((_e40 == 4)) {
        local_36 = (t_11 >= 2.9);
    } else {
        local_36 = false;
    }
    bool _e48 = local_36;
    float past = ((_e12.x * _e32) - (_e48 ? ((d_14.stop_h + _e36) - d_14.h) : 0.0));
    vec3 Cg = (C_1 - vec3(0.0, min(max(past, 0.0), max((d_14.h - d_14.R), 0.0)), 0.0));
    vec3 bc = (Cg + vec3(0.0, ((0.36 * d_14.R) * grow), 0.0));
    float br = ((1.8 * d_14.R) * grow);
    float cd = dot(bc, v_8);
    float b2_1 = (dot(bc, bc) - (cd * cd));
    if (!((cd < 0.0))) {
        local_37 = (b2_1 > (br * br));
    } else {
        local_37 = true;
    }
    bool _e88 = local_37;
    if (_e88) {
        return colIn_1;
    }
    float hc = sqrt(((br * br) - b2_1));
    float s0_3 = max((cd - hc), 0.05);
    float s1_3 = min((cd + hc), s_end);
    if ((s1_3 <= s0_3)) {
        return colIn_1;
    }
    float ds = ((s1_3 - s0_3) / 24.0);
    float dn = (ds / (d_14.R * grow));
    bool loop_init_3 = true;
    while(true) {
        if (!loop_init_3) {
            int _e329 = i_13;
            i_13 = (_e329 + 1);
        }
        loop_init_3 = false;
        int _e111 = i_13;
        if ((_e111 < 24)) {
        } else {
            break;
        }
        {
            int _e114 = i_13;
            vec3 q_16 = (((v_8 * (s0_3 + ((float(_e114) + jit) * ds))) - Cg) / vec3((d_14.R * grow)));
            float ro_3 = length(q_16.xz);
            e_2 = 0.0;
            if ((q_16.y >= FD_TIP)) {
                e_2 = length(vec2(ro_3, (q_16.y - FD_TIP)));
            } else {
                if ((q_16.y <= -1.0)) {
                    e_2 = length(vec2(ro_3, (q_16.y + 1.0)));
                } else {
                    vec2 _e146 = fd_prof(q_16.y);
                    e_2 = (ro_3 - sqrt(max(_e146.x, 0.0)));
                }
            }
            float hgt = clamp(((q_16.y + 1.0) / 2.72), 0.0, 1.0);
            float _e163 = fd_ss(0.8, 1.0, hgt);
            float th_1 = ((mix(0.1, 0.34, hgt) * (1.0 - (_e163 * 0.5))) * (1.0 + ((_e7 * 16.0) * over)));
            float _e175 = e_2;
            if (!((_e175 > (th_1 * 2.4)))) {
                float _e182 = e_2;
                local_38 = (_e182 < -0.06);
            } else {
                local_38 = true;
            }
            bool _e186 = local_38;
            if (_e186) {
                continue;
            }
            float _e193 = seed_v();
            float az = ((atan(q_16.z, q_16.x) + (hgt * 3.8)) + _e193);
            float ca_2 = cos(az);
            float sa_1 = sin(az);
            float fl = ((q_16.y * 0.55) - (t_11 * 6.0));
            float _e208 = gnoise3_(vec3((ca_2 * 1.2), (sa_1 * 1.2), fl));
            float _e220 = gnoise3_(vec3((ca_2 * 3.0), (sa_1 * 3.0), ((fl * 2.0) + 3.0)));
            float n_6 = ((_e208 * 0.72) + (_e220 * 0.28));
            float tt = (th_1 * (0.5 + (1.1 * n_6)));
            float _e229 = e_2;
            float sh = exp(-(pow((max(_e229, 0.0) / tt), 2.0)));
            float nose = exp((-(hgt) * 7.0));
            float _e243 = fd_ss(0.46, 0.6, n_6);
            float rib = mix(_e243, 1.0, (nose * 0.3));
            float dens_2 = ((sh * rib) * on_2);
            float _e252 = e_2;
            float x_18 = clamp(((hgt * 1.1) + ((max(_e252, 0.0) / tt) * 0.25)), 0.0, 1.0);
            float _e270 = fd_ss(0.05, 0.4, x_18);
            c_12 = mix(vec3(1.0, 0.95, 0.72), vec3(1.0, 0.5, 0.08), _e270);
            vec3 _e273 = c_12;
            float _e280 = fd_ss(0.45, 0.9, x_18);
            c_12 = mix(_e273, vec3(0.6, 0.09, 0.015), _e280);
            float fa = (1.0 - exp((((-(dens_2) * dn) * 4.0) / (1.0 + ((_e7 * 26.0) * over)))));
            vec3 _e295 = E;
            vec3 _e296 = c_12;
            float _e297 = T;
            E = (_e295 + ((_e296 * _e297) * fa));
            float _e301 = T;
            T = (_e301 * (1.0 - fa));
            float _e307 = fd_ss(0.42, 0.85, hgt);
            float sm = (((dens_2 * _e307) * dn) * 5.0);
            vec3 _e312 = E;
            float _e317 = T;
            E = (_e312 + ((vec3(0.09, 0.075, 0.07) * _e317) * sm));
            float _e321 = T;
            T = (_e321 * exp((-(sm) - ((dens_2 * dn) * 0.8))));
        }
    }
    float _e332 = T;
    vec3 _e334 = E;
    return ((colIn_1 * _e332) + _e334);
}

vec3 fd_dust(vec3 colIn_2, vec3 v_9, vec3 G_1, float a_17, float s_end_1, vec4 land_1, FdLight li_1, float jit_1) {
    bool local_39 = false;
    float s0_ = 0.05;
    float s1_ = 0.0;
    float T_1 = 1.0;
    vec3 C_2 = vec3(0.0);
    int i_14 = 0;
    if (!((a_17 <= 0.0))) {
        local_39 = (a_17 > 1.6);
    } else {
        local_39 = true;
    }
    bool _e16 = local_39;
    if (_e16) {
        return colIn_2;
    }
    float rf = (6.0 + (44.0 * (1.0 - exp((-(a_17) / 0.55)))));
    float w_7 = (5.0 + (4.0 * a_17));
    float top_3 = ((4.0 + (3.0 * (1.0 - exp((-(a_17) / 0.45))))) + (0.4 * a_17));
    float _e46 = fd_ss(0.3, 1.6, a_17);
    float _e51 = fd_ss(0.0, 0.08, a_17);
    float fade = ((1.0 - _e46) * _e51);
    float ylo = (min((G_1.y + land_1.y), G_1.y) - 2.0);
    float yhi = (max((G_1.y + land_1.y), G_1.y) + (top_3 * 2.0));
    s1_ = s_end_1;
    if ((abs(v_9.y) > 1e-5)) {
        float ya = (ylo / v_9.y);
        float yb = (yhi / v_9.y);
        float _e79 = s0_;
        s0_ = max(_e79, min(ya, yb));
        float _e82 = s1_;
        s1_ = min(_e82, max(ya, yb));
    }
    float a2_1 = max(dot(v_9.xz, v_9.xz), 1e-6);
    float bb = -(dot(v_9.xz, G_1.xz));
    float Ro = ((rf * 1.14) + (w_7 * 2.0));
    float dout = ((bb * bb) - (a2_1 * (dot(G_1.xz, G_1.xz) - (Ro * Ro))));
    if ((dout <= 0.0)) {
        return colIn_2;
    }
    float qd = sqrt(dout);
    float _e110 = s0_;
    s0_ = max(_e110, ((-(bb) - qd) / a2_1));
    float _e115 = s1_;
    s1_ = min(_e115, ((-(bb) + qd) / a2_1));
    float _e120 = s1_;
    float _e121 = s0_;
    if ((_e120 <= _e121)) {
        return colIn_2;
    }
    float _e123 = s1_;
    float _e124 = s0_;
    float ds_1 = ((_e123 - _e124) / 14.0);
    vec3 alb_1 = vec3(0.34, 0.29, 0.23);
    bool loop_init_4 = true;
    while(true) {
        if (!loop_init_4) {
            int _e311 = i_14;
            i_14 = (_e311 + 1);
        }
        loop_init_4 = false;
        int _e139 = i_14;
        if ((_e139 < 14)) {
        } else {
            break;
        }
        {
            float _e142 = s0_;
            int _e143 = i_14;
            vec3 p_26 = ((v_9 * (_e142 + ((float(_e143) + jit_1) * ds_1))) - G_1);
            vec2 dl = (p_26.xz - land_1.zw);
            float gh = (clamp(land_1.x, -14.0, 14.0) * exp((-(dot(dl, dl)) / 900.0)));
            float y_8 = (p_26.y - gh);
            if ((y_8 < -1.5)) {
                continue;
            }
            float r_9 = length(p_26.xz);
            float ang_5 = atan(p_26.z, p_26.x);
            float _e184 = vnoise(vec2(((cos(ang_5) * 2.4) + 5.0), ((sin(ang_5) * 2.4) + (a_17 * 0.2))));
            float rl = (rf * (0.9 + (0.2 * _e184)));
            float x_19 = ((r_9 - rl) / w_7);
            if ((x_19 > 2.2)) {
                continue;
            }
            float _e217 = fbm3_(((vec3(p_26.x, ((p_26.y * 1.5) - (a_17 * 9.0)), p_26.z) * 0.075) - ((vec3(p_26.x, 0.0, p_26.z) / vec3(max(r_9, 1.0))) * (rf * 0.075))));
            float ht = (top_3 * (0.5 + (1.0 * _e217)));
            float roll = (exp(((-(x_19) * x_19) * 1.2)) * exp(-(pow((max(y_8, 0.0) / ht), 2.0))));
            float _e238 = fd_ss(0.2, -1.2, x_19);
            float haze_1 = ((0.025 * _e238) * exp((-(max(y_8, 0.0)) / (top_3 * 0.5))));
            float _e257 = fd_ss(0.36, 0.62, (_e217 + (0.2 * exp((-(x_19) * x_19)))));
            float dens_3 = (max((_e257 * roll), haze_1) * fade);
            if ((dens_3 < 0.003)) {
                continue;
            }
            float dt_2 = ((dens_3 * ds_1) * 0.035);
            float lit_3 = ((0.55 + (0.45 * clamp((y_8 / ht), 0.0, 1.0))) + (0.35 * clamp(dot(normalize(vec3((p_26.x / max(r_9, 1.0)), 0.6, (p_26.z / max(r_9, 1.0)))), li_1.L), 0.0, 1.0)));
            vec3 _e289 = C_2;
            float _e299 = T_1;
            C_2 = (_e289 + (((alb_1 * (((li_1.sunc * lit_3) * 0.75) + (li_1.amb * 0.9))) * _e299) * (1.0 - exp(-(dt_2)))));
            float _e307 = T_1;
            T_1 = (_e307 * exp(-(dt_2)));
        }
    }
    float _e314 = T_1;
    vec3 _e316 = C_2;
    return ((colIn_2 * _e314) + _e316);
}

vec3 fd_sparks(vec3 colIn_3, vec3 v_10, vec3 S, vec2 way_1, float t_12, float px_3) {
    vec3 col_2 = vec3(0.0);
    int i_15 = 0;
    bool local_40 = false;
    col_2 = colIn_3;
    bool loop_init_5 = true;
    while(true) {
        if (!loop_init_5) {
            int _e154 = i_15;
            i_15 = (_e154 + 1);
        }
        loop_init_5 = false;
        int _e9 = i_15;
        if ((_e9 < 6)) {
        } else {
            break;
        }
        {
            int _e12 = i_15;
            float k_8 = float(_e12);
            float _e20 = seed_v();
            float ti = ((0.6 + (0.27 * k_8)) + (0.09 * sin(((k_8 * 12.9) + _e20))));
            float a_42 = (t_12 - ti);
            if (!((a_42 <= 0.0))) {
                local_40 = (a_42 > 1.3);
            } else {
                local_40 = true;
            }
            bool _e35 = local_40;
            if (_e35) {
                continue;
            }
            float tau_6 = (FD_STOP - ti);
            float _e38 = fd_fall(tau_6);
            float sp = (FD_V + (55.76 * tau_6));
            float _e44 = fd_arc(_e38);
            float _e47 = fd_arc(_e38);
            vec3 b_17 = (S + vec3((way_1.x * _e44), _e38, (way_1.y * _e47)));
            float _e53 = seed_v();
            float ang_6 = ((k_8 * 2.4) + (_e53 * 3.0));
            float _e63 = seed_v();
            vec3 dir_5 = (vec3(cos(ang_6), 0.0, sin(ang_6)) * (24.0 + (26.0 * fract(((k_8 * 0.37) + _e63)))));
            float a0_ = max((a_42 - 0.045), 0.0);
            vec3 A = ((b_17 - vec3(0.0, ((sp * (1.0 - exp((-2.0 * a_42)))) / 2.0), 0.0)) + (dir_5 * (1.0 - exp((-2.5 * a_42)))));
            vec3 B = ((b_17 - vec3(0.0, ((sp * (1.0 - exp((-2.0 * a0_)))) / 2.0), 0.0)) + (dir_5 * (1.0 - exp((-2.5 * a0_)))));
            vec3 _e113 = ray_seg(v_10, A, B);
            float w_8 = max(0.8, ((1.1 * px_3) * _e113.y));
            float _e135 = fd_ss(0.7, 1.3, a_42);
            float c_31 = ((exp(((-(_e113.x) * _e113.x) / (w_8 * w_8))) * (1.0 - (_e113.z * 0.8))) * (1.0 - _e135));
            vec3 _e139 = col_2;
            col_2 = mix(_e139, mix(vec3(1.0, 0.92, 0.6), vec3(1.0, 0.4, 0.06), _e113.z), clamp((c_31 * 1.5), 0.0, 1.0));
        }
    }
    vec3 _e157 = col_2;
    return _e157;
}

float fd_stopclock(float t_13, int mode_1) {
    bool local_41 = false;
    if (!((mode_1 != 6))) {
        local_41 = (t_13 < FD_STOP);
    } else {
        local_41 = true;
    }
    bool _e10 = local_41;
    if (_e10) {
        return t_13;
    }
    if ((t_13 < 3.7)) {
        return FD_STOP;
    }
    float _e17 = fd_ss(4.2000003, 5.2, t_13);
    return (t_13 - (FD_HOLD * (1.0 - _e17)));
}

float fd_plane(vec3 v_11, float y_4, float far_3) {
    bool local_42 = false;
    if ((abs(v_11.y) < 0.0001)) {
        return -1.0;
    }
    float s_18 = (y_4 / v_11.y);
    if ((s_18 > 0.0)) {
        local_42 = (s_18 < far_3);
    } else {
        local_42 = false;
    }
    bool _e16 = local_42;
    return (_e16 ? s_18 : -1.0);
}

vec2 fd_pond(float r_4, float a_18) {
    float sl = 0.0;
    float on = 0.0;
    int i_16 = 0;
    bool loop_init_6 = true;
    while(true) {
        if (!loop_init_6) {
            int _e59 = i_16;
            i_16 = (_e59 + 1);
        }
        loop_init_6 = false;
        int _e8 = i_16;
        if ((_e8 < 3)) {
        } else {
            break;
        }
        {
            int _e11 = i_16;
            float b_18 = (a_18 - (float(_e11) * 0.2));
            if ((b_18 <= 0.0)) {
                continue;
            }
            float g_17 = ((150.0 * b_18) + 6.0);
            float w_9 = (15.0 + (36.0 * b_18));
            float x_20 = ((r_4 - g_17) / w_9);
            float e_8 = (exp((-(x_20) * x_20)) * exp((-(b_18) * 1.5)));
            float _e36 = sl;
            int _e49 = i_16;
            sl = (_e36 + ((e_8 * sin((((r_4 - (2.0 * g_17)) * 0.42) / (1.0 + (0.5 * b_18))))) * (1.0 - (float(_e49) * 0.25))));
            float _e57 = on;
            on = max(_e57, e_8);
        }
    }
    float _e62 = sl;
    float _e63 = on;
    return vec2(_e62, _e63);
}

vec3 fd_bent(vec3 colIn_4, vec3 v_12, vec3 C_3, FdDrop d_15, float a_19, float far_4, vec2 uv_4, float aspect, int mode_2) {
    vec3 col_3 = vec3(0.0);
    bool local_43 = false;
    bool local_44 = false;
    bool local_45 = false;
    bool local_46 = false;
    col_3 = colIn_4;
    if ((mode_2 == 1)) {
        local_43 = (a_19 < 2.4);
    } else {
        local_43 = false;
    }
    bool _e17 = local_43;
    if (_e17) {
        float y_9 = ((C_3.y - (d_15.h - d_15.stop_h)) - d_15.R);
        float _e25 = fd_plane(v_12, y_9, far_4);
        if ((_e25 > 30.0)) {
            vec3 P_4 = (v_12 * _e25);
            vec2 q_17 = (P_4.xz - C_3.xz);
            float r_10 = length(q_17);
            vec2 _e33 = fd_pond(r_10, a_19);
            if ((_e33.y > 0.003)) {
                vec2 dir_6 = (q_17 / vec2(max(r_10, 0.1)));
                vec3 _e41 = project_rel(P_4);
                vec3 _e49 = project_rel((P_4 + (vec3(dir_6.x, 0.0, dir_6.y) * 24.0)));
                float _e52 = fd_ss(0.0, 0.05, a_19);
                float _e55 = fd_ss(1.6, 2.4, a_19);
                float fade_1 = (_e52 * (1.0 - _e55));
                if ((_e41.z > 0.0)) {
                    local_44 = (_e49.z > 0.0);
                } else {
                    local_44 = false;
                }
                bool _e68 = local_44;
                if (_e68) {
                    vec2 bend_1 = (((_e49.xy - _e41.xy) * _e33.x) * 1.1);
                    float lb = length(bend_1);
                    float _e87 = fd_ss(30.0, 90.0, _e25);
                    vec3 _e95 = fd_sample(clamp((uv_4 + (((bend_1 * min(1.0, (0.03 / max(lb, 1e-5)))) * fade_1) * _e87)), vec2(0.002), vec2(0.998)));
                    col_3 = _e95;
                }
                float lift_1 = max(_e33.x, 0.0);
                vec3 _e99 = col_3;
                col_3 = ((_e99 + (((vec3(0.62, 0.68, 0.76) * pow(lift_1, 2.0)) * 0.5) * fade_1)) + (((vec3(0.5, 0.56, 0.66) * _e33.y) * 0.05) * fade_1));
            }
        }
    }
    if ((mode_2 == 2)) {
        local_45 = (a_19 < 1.6);
    } else {
        local_45 = false;
    }
    bool _e128 = local_45;
    if (_e128) {
        float Rs = (12.0 + ((330.0 * a_19) * (1.0 - (0.22 * a_19))));
        float c0_ = dot(C_3, v_12);
        float b_19 = length((C_3 - (v_12 * c0_)));
        float wd = (5.0 + (26.0 * a_19));
        float x_21 = ((b_19 - Rs) / wd);
        if ((abs(x_21) < 3.0)) {
            local_46 = (c0_ > 0.0);
        } else {
            local_46 = false;
        }
        bool _e156 = local_46;
        if (_e156) {
            vec3 _e157 = project_rel(C_3);
            vec2 dr_1 = ((uv_4 - _e157.xy) * vec2(aspect, 1.0));
            vec2 dir_7 = (dr_1 / vec2(max(length(dr_1), 0.0001)));
            float _e179 = fd_ss(0.0, 0.04, a_19);
            float _e185 = fd_ss(1.0, 1.6, a_19);
            float k_9 = (((((x_21 * exp((-(x_21) * x_21))) * exp((-(a_19) * 1.8))) * _e179) * 0.03) * (1.0 - _e185));
            vec3 _e199 = fd_sample(clamp((uv_4 + ((dir_7 * k_9) / vec2(aspect, 1.0))), vec2(0.002), vec2(0.998)));
            col_3 = _e199;
        }
    }
    vec3 _e200 = col_3;
    return _e200;
}

vec3 fd_after(vec3 colIn_5, vec3 v_13, vec3 C_4, FdDrop d_16, float t_14, float a_20, float s_end_2, FdLight li_2, float jit_2, int mode_3) {
    vec3 col_4 = vec3(0.0);
    bool local_47 = false;
    vec3 c_13 = vec3(0.0);
    bool local_48 = false;
    bool local_49 = false;
    float T_2 = 1.0;
    vec3 L_1 = vec3(0.0);
    int i_17 = 0;
    vec3 c_14 = vec3(0.0);
    bool local_50 = false;
    int i_18 = 1;
    col_4 = colIn_5;
    if ((a_20 <= 0.0)) {
        vec3 _e13 = col_4;
        return _e13;
    }
    if ((mode_3 == 1)) {
        local_47 = (a_20 < 3.0);
    } else {
        local_47 = false;
    }
    bool _e21 = local_47;
    if (_e21) {
        float _e29 = fd_plane(v_13, ((C_4.y - (d_16.h - d_16.stop_h)) - d_16.R), s_end_2);
        if ((_e29 > 0.0)) {
            vec3 P_5 = (v_13 * _e29);
            vec2 q_18 = (P_5.xz - C_4.xz);
            float r_11 = length(q_18);
            float Rd_1 = (7.0 + (62.0 * (1.0 - exp((-(a_20) / 0.5)))));
            float ang_7 = atan(q_18.y, q_18.x);
            float _e62 = vnoise(vec2(((cos(ang_7) * 2.2) + 3.0), ((sin(ang_7) * 2.2) + (a_20 * 0.25))));
            float wob_2 = (0.84 + (0.32 * _e62));
            float x_22 = (r_11 / (Rd_1 * wob_2));
            if ((x_22 < 1.5)) {
                float _e80 = seed_v();
                float _e85 = fbm3_((vec3((q_18.x * 0.05), (a_20 * 0.5), (q_18.y * 0.05)) + vec3(0.0, 0.0, _e80)));
                float _e93 = fd_ss(1.0, 0.72, (x_22 + ((_e85 - 0.5) * 0.9)));
                float _e96 = fd_ss(0.0, 0.1, a_20);
                float rim = (_e93 * _e96);
                float _e104 = fd_ss((0.9 * d_16.R), (1.5 * d_16.R), r_11);
                float _e107 = fd_ss(0.7, 3.0, a_20);
                float _e112 = fd_ss(0.28, 0.6, _e85);
                float thin = ((1.0 - _e107) * _e112);
                float alpha = clamp((((0.8 * rim) * _e104) * thin), 0.0, 1.0);
                float lit_4 = (0.5 + (0.5 * clamp(((li_2.L.y + _e85) - 0.3), 0.0, 1.0)));
                c_13 = (vec3(0.13, 0.115, 0.105) * (((li_2.sunc * lit_4) * 0.85) + li_2.amb));
                float _e150 = fd_ss(0.5, 1.0, (x_22 + (_e85 * 0.5)));
                float burn = (exp((-(a_20) / 0.2)) * _e150);
                vec3 _e152 = c_13;
                c_13 = mix(_e152, vec3(1.0, 0.5, 0.1), clamp((burn * 1.3), 0.0, 1.0));
                vec3 _e161 = col_4;
                vec3 _e162 = c_13;
                col_4 = mix(_e161, _e162, alpha);
            }
        }
    }
    if ((mode_3 == 2)) {
        local_48 = (a_20 < 1.5);
    } else {
        local_48 = false;
    }
    bool _e171 = local_48;
    if (_e171) {
        float Rs_1 = (12.0 + ((330.0 * a_20) * (1.0 - (0.22 * a_20))));
        float c0_1 = dot(C_4, v_13);
        float b_20 = length((C_4 - (v_13 * c0_1)));
        if ((c0_1 > 0.0)) {
            float _e189 = fd_ss(0.0, 0.03, a_20);
            float bub = (_e189 * exp((-(a_20) / 0.16)));
            float u_27 = clamp((b_20 / Rs_1), 0.0, 1.0);
            float _e210 = vnoise((vec2((atan(v_13.z, v_13.x) * 30.0), (v_13.y * 60.0)) + vec2((a_20 * 2.0))));
            vec3 _e211 = col_4;
            float _e233 = fd_ss(1.03, 0.97, (b_20 / Rs_1));
            col_4 = mix(_e211, vec3(0.92, 0.94, 0.98), (clamp(((bub * (0.2 + ((((0.7 * u_27) * u_27) * u_27) * u_27))) * (0.6 + (0.8 * _e210))), 0.0, 1.0) * _e233));
        }
        float _e237 = fd_plane(v_13, C_4.y, s_end_2);
        if ((_e237 > 0.0)) {
            vec2 q_19 = ((v_13 * _e237).xz - C_4.xz);
            float r_12 = length(q_19);
            float w_10 = (3.0 + (16.0 * a_20));
            float x_23 = ((r_12 - Rs_1) / w_10);
            if ((abs(x_23) < 3.0)) {
                float _e263 = fbm3_(vec3((q_19.x * 0.035), (a_20 * 0.8), (q_19.y * 0.035)));
                float _e279 = fd_ss(0.0, 0.05, a_20);
                float al_1 = (((exp((-(x_23) * x_23)) * (0.3 + (1.0 * _e263))) * exp((-(a_20) * 2.1))) * _e279);
                vec3 _e281 = col_4;
                col_4 = mix(_e281, vec3(0.9, 0.92, 0.96), clamp(al_1, 0.0, 1.0));
            }
        }
    }
    if ((mode_3 == 5)) {
        local_49 = (a_20 < 3.2);
    } else {
        local_49 = false;
    }
    bool _e295 = local_49;
    if (_e295) {
        float Rt = (5.0 + (46.0 * (1.0 - exp((-(a_20) / 0.6)))));
        float rt_1 = (6.0 + (12.0 * (1.0 - exp((-(a_20) / 0.6)))));
        vec3 Ct = (C_4 + vec3(0.0, (((FD_TIP * d_16.R) + 7.0) + (26.0 * (1.0 - exp((-(a_20) / 0.5))))), 0.0));
        float Bo = (Rt + (rt_1 * 1.9));
        float c0_2 = dot(Ct, v_13);
        float h_7 = (dot(Ct, Ct) - (c0_2 * c0_2));
        if ((h_7 < (Bo * Bo))) {
            float sq_1 = sqrt(((Bo * Bo) - h_7));
            float s0_4 = max((c0_2 - sq_1), 0.05);
            float s1_4 = min((c0_2 + sq_1), s_end_2);
            if ((s1_4 > s0_4)) {
                float ds_2 = ((s1_4 - s0_4) / 16.0);
                float _e362 = fd_ss(0.0, 0.12, a_20);
                float _e365 = fd_ss(0.9, 2.6, a_20);
                float fade_2 = (_e362 * (1.0 - _e365));
                bool loop_init_7 = true;
                while(true) {
                    if (!loop_init_7) {
                        int _e503 = i_17;
                        i_17 = (_e503 + 1);
                    }
                    loop_init_7 = false;
                    int _e371 = i_17;
                    if ((_e371 < 16)) {
                    } else {
                        break;
                    }
                    {
                        int _e374 = i_17;
                        vec3 p_27 = ((v_13 * (s0_4 + ((float(_e374) + jit_2) * ds_2))) - Ct);
                        float ro_4 = length(p_27.xz);
                        float qx = (ro_4 - Rt);
                        float e_9 = length(vec2(qx, (p_27.y * 1.15)));
                        if ((e_9 > (rt_1 * 1.5))) {
                            continue;
                        }
                        float phi_1 = atan(p_27.y, qx);
                        float _e406 = gnoise3_(vec3((p_27.x * 0.1), (p_27.z * 0.1), ((phi_1 * 0.9) - (a_20 * 2.8))));
                        float _e423 = gnoise3_(vec3((p_27.x * 0.27), (p_27.z * 0.27), (((phi_1 * 2.0) - (a_20 * 3.6)) + 2.0)));
                        float n_7 = ((_e406 * 0.65) + (_e423 * 0.35));
                        float _e437 = fd_ss((rt_1 * (0.9 + (0.7 * n_7))), (rt_1 * (0.1 + (0.5 * n_7))), e_9);
                        float dn_1 = (_e437 * fade_2);
                        if ((dn_1 < 0.01)) {
                            continue;
                        }
                        float up = clamp((((p_27.y / rt_1) * 0.5) + 0.5), 0.0, 1.0);
                        c_14 = (vec3(0.1, 0.09, 0.082) * ((li_2.sunc * (0.3 + ((0.7 * up) * clamp((li_2.L.y + 0.4), 0.0, 1.0)))) + (li_2.amb * 0.8)));
                        vec3 _e470 = c_14;
                        float _e483 = fd_ss(0.7, 0.1, (e_9 / rt_1));
                        c_14 = (_e470 + ((vec3(1.3, 0.42, 0.07) * exp((-(a_20) / 0.28))) * _e483));
                        float fa_1 = (1.0 - exp(((-(dn_1) * ds_2) * 0.2)));
                        vec3 _e493 = L_1;
                        vec3 _e494 = c_14;
                        float _e495 = T_2;
                        L_1 = (_e493 + ((_e494 * _e495) * fa_1));
                        float _e499 = T_2;
                        T_2 = (_e499 * (1.0 - fa_1));
                    }
                }
                vec3 _e506 = col_4;
                float _e507 = T_2;
                vec3 _e509 = L_1;
                col_4 = ((_e506 * _e507) + _e509);
            }
        }
    }
    if ((mode_3 == 6)) {
        local_50 = (a_20 < 0.5);
    } else {
        local_50 = false;
    }
    bool _e518 = local_50;
    if (_e518) {
        bool loop_init_8 = true;
        while(true) {
            if (!loop_init_8) {
                int _e579 = i_18;
                i_18 = (_e579 + 1);
            }
            loop_init_8 = false;
            int _e521 = i_18;
            if ((_e521 < 6)) {
            } else {
                break;
            }
            {
                int _e526 = i_18;
                int _e529 = i_18;
                float _e537 = fd_ss(0.0, 0.05, a_20);
                vec3 g_18 = (C_4 - vec3(0.0, (((56.0 * a_20) * float(_e526)) + (((float(_e529) * 1.5) * d_16.R) * _e537)), 0.0));
                float c0_3 = dot(g_18, v_13);
                float b_21 = length((g_18 - (v_13 * c0_3)));
                float x_24 = ((b_21 - d_16.R) / (0.09 * d_16.R));
                int _e559 = i_18;
                float _e568 = fd_ss(0.25, 0.5, a_20);
                float al_2 = (((exp((-(x_24) * x_24)) * 0.8) * exp((-(float(_e559)) * 0.4))) * (1.0 - _e568));
                vec3 _e572 = col_4;
                col_4 = mix(_e572, vec3(0.86, 0.92, 1.04), clamp(al_2, 0.0, 1.0));
            }
        }
    }
    vec3 _e582 = col_4;
    return _e582;
}

vec3 fd_env(vec3 dir_2, vec3 sun) {
    vec3 c_15 = vec3(0.0);
    float y_10 = dir_2.y;
    vec3 sky_1 = mix(vec3(0.95, 1.0, 1.12), vec3(0.1, 0.2, 0.46), pow(clamp(y_10, 0.0, 1.0), 0.55));
    vec3 ground_1 = mix(vec3(0.2, 0.17, 0.13), vec3(0.035, 0.035, 0.04), pow(clamp(-(y_10), 0.0, 1.0), 0.4));
    c_15 = ((y_10 > 0.0) ? sky_1 : ground_1);
    vec3 _e36 = c_15;
    c_15 = (_e36 * (1.0 - (0.95 * exp(((-(y_10) * y_10) * 2600.0)))));
    float s_19 = max(dot(dir_2, sun), 0.0);
    vec3 _e50 = c_15;
    return ((_e50 + (vec3(9.0, 8.6, 8.0) * pow(s_19, 1400.0))) + (vec3(0.5, 0.48, 0.44) * pow(s_19, 40.0)));
}

vec3 fd_droplet(vec3 colIn_6, float t_15, vec3 v_14, vec3 G_2, vec3 C_5, FdDrop d_17, vec2 way_2, float far_5, vec2 uv_5, float aspect_1, vec4 land_2, FdLight li_3, float jit_3) {
    vec3 col_5 = vec3(0.0);
    FdMist wake = FdMist(vec3(0.0), 0.0, vec3(0.0), vec4(0.0));
    bool local_51 = false;
    bool local_52 = false;
    bool local_53 = false;
    bool local_54 = false;
    float s_end_3 = 0.0;
    bool local_55 = false;
    float s_2 = 0.0;
    float best = 1000000000.0;
    float sb = 0.0;
    bool hit_1 = false;
    int i_19 = 0;
    bool local_56 = false;
    vec3 c_16 = vec3(0.0);
    vec3 mc = vec3(0.0);
    bool local_57 = false;
    bool local_58 = false;
    vec3 out_ = vec3(0.0);
    bool local_59 = false;
    bool local_60 = false;
    col_5 = colIn_6;
    float _e17 = _group_0_binding_4_fs.view_params.w;
    float _e21 = _group_0_binding_4_fs.resolution.y;
    float px_4 = (_e17 / _e21);
    vec3 _e23 = project_rel(C_5);
    float _e24 = fd_since(t_15);
    float _e27 = fd_ss(-2.1, 3.2, t_15);
    int _e28 = fd_stop();
    float _e29 = fd_stopclock(t_15, _e28);
    if ((_e24 > 0.0)) {
        vec3 _e32 = col_5;
        vec3 _e33 = fd_bent(_e32, v_14, C_5, d_17, _e24, far_5, uv_5, aspect_1, _e28);
        col_5 = _e33;
    }
    if ((t_15 < FD_GONE)) {
        FdMist _e45 = fd_trail(v_14, C_5, d_17, way_2, _e29, px_4, li_3, far_5);
        wake = _e45;
        if ((_e45.tau > 0.0)) {
            vec3 _e49 = col_5;
            col_5 = mix(_e49, _e45.c, (1.0 - exp(-(_e45.tau))));
        }
        vec3 _e57 = col_5;
        col_5 = (mix(_e57, _e45.fire.xyz, _e45.fire.w) + _e45.glow);
    }
    if ((t_15 > 0.6)) {
        local_51 = (t_15 < 3.4);
    } else {
        local_51 = false;
    }
    bool _e72 = local_51;
    if (_e72) {
        float head0_1 = (d_17.h - d_17.stop_h);
        vec3 _e76 = col_5;
        float _e78 = fd_arc(head0_1);
        float _e81 = fd_arc(head0_1);
        vec3 _e85 = fd_sparks(_e76, v_14, (C_5 - vec3((way_2.x * _e78), head0_1, (way_2.y * _e81))), way_2, t_15, px_4);
        col_5 = _e85;
    }
    if ((_e23.z > 0.0)) {
        local_52 = (t_15 < FD_STOP);
    } else {
        local_52 = false;
    }
    bool _e94 = local_52;
    if (_e94) {
        vec2 dp_1 = ((uv_5 - _e23.xy) * vec2(aspect_1, 1.0));
        float dd = length(dp_1);
        float ang_8 = (d_17.R / max(length(C_5), 1.0));
        float _e108 = fd_ss(0.002, 0.012, ang_8);
        float small = (1.0 - _e108);
        float tw_1 = (0.85 + (0.15 * sin((t_15 * 37.0))));
        float star_1 = (((exp((-(dd) / 0.0024)) * 2.4) + ((exp((-(abs(dp_1.y)) / 0.0016)) * exp((-(abs(dp_1.x)) / 0.05))) * 1.1)) + ((exp((-(abs(dp_1.x)) / 0.0016)) * exp((-(abs(dp_1.y)) / 0.03))) * 0.7));
        vec3 _e156 = col_5;
        col_5 = (_e156 + (((vec3(1.0, 0.96, 0.9) * star_1) * small) * tw_1));
    }
    if ((_e23.z > 0.0)) {
        local_53 = (t_15 >= FD_STOP);
    } else {
        local_53 = false;
    }
    bool _e173 = local_53;
    if (_e173) {
        local_54 = (t_15 < FD_MELD);
    } else {
        local_54 = false;
    }
    bool _e179 = local_54;
    if (_e179) {
        float dh = length(((uv_5 - _e23.xy) * vec2(aspect_1, 1.0)));
        vec3 _e186 = col_5;
        float _e200 = fd_ss(3.5, 4.2000003, t_15);
        float _e204 = fd_ss(5.8, FD_MELD, t_15);
        col_5 = (_e186 + ((((vec3(0.9, 0.95, 1.05) * exp((-(dh) / 0.016))) * 0.2) * _e200) * (1.0 - _e204)));
    }
    s_end_3 = far_5;
    vec3 bc_1 = (C_5 + vec3(0.0, (0.36 * d_17.R), 0.0));
    float bcd = dot(bc_1, v_14);
    float bR = ((d_17.pool > 0.0) ? max((1.75 * d_17.R), ((length((bc_1 - G_2)) + (1.2 * d_17.pw)) + d_17.R)) : ((1.75 * d_17.R) * max(d_17.sx, 1.0)));
    if ((length((bc_1 - (v_14 * bcd))) < bR)) {
        local_55 = (bcd > 0.0);
    } else {
        local_55 = false;
    }
    bool _e250 = local_55;
    if (_e250) {
        s_2 = max((bcd - bR), 0.05);
        float _e257 = s_2;
        sb = _e257;
        bool loop_init_9 = true;
        while(true) {
            if (!loop_init_9) {
                int _e297 = i_19;
                i_19 = (_e297 + 1);
            }
            loop_init_9 = false;
            int _e263 = i_19;
            if ((_e263 < 56)) {
            } else {
                break;
            }
            {
                float _e266 = s_2;
                float _e269 = fd_sdf(((v_14 * _e266) - C_5), d_17);
                float _e270 = s_2;
                float rel = (_e269 / (px_4 * _e270));
                float _e273 = best;
                if ((rel < _e273)) {
                    best = rel;
                    float _e275 = s_2;
                    sb = _e275;
                }
                if ((rel < 0.1)) {
                    hit_1 = true;
                    float _e279 = s_2;
                    float _e281 = s_2;
                    float _e285 = fd_sdf(((v_14 * (_e281 + _e269)) - C_5), d_17);
                    sb = ((_e279 + _e269) + _e285);
                    break;
                }
                float _e287 = s_2;
                float _e290 = s_2;
                s_2 = (_e287 + max(_e269, ((0.15 * px_4) * _e290)));
                float _e294 = s_2;
                if ((_e294 > (bcd + bR))) {
                    break;
                }
            }
        }
        float _e300 = best;
        float cov = clamp((1.0 - _e300), 0.0, 1.0);
        if ((cov > 0.0)) {
            float _e308 = sb;
            local_56 = (_e308 < (far_5 + 0.4));
        } else {
            local_56 = false;
        }
        bool _e313 = local_56;
        if (_e313) {
            float _e314 = sb;
            vec3 p_28 = ((v_14 * _e314) - C_5);
            vec3 _e317 = fd_normal(p_28, d_17);
            vec3 r_13 = reflect(v_14, _e317);
            vec4 _e321 = _group_0_binding_4_fs.sun;
            vec3 _e324 = fd_env(r_13, normalize(_e321.xyz));
            c_16 = _e324;
            if ((r_13.y < 0.15)) {
                float up_1 = max(-(r_13.y), 0.03);
                float _e333 = sb;
                float _e335 = sb;
                vec3 _e350 = project_rel(((v_14 * _e333) + (r_13 * clamp(((dot((v_14 * _e335), vec3(0.0, 1.0, 0.0)) - G_2.y) / up_1), 8.0, 400.0))));
                vec2 px_5 = ((_e350.z > 0.0) ? clamp(_e350.xy, vec2(0.02, 0.45), vec2(0.98, 0.98)) : vec2(0.5, 0.92));
                vec3 _e366 = c_16;
                vec3 _e367 = fd_sample(px_5);
                float _e373 = fd_ss(0.15, -0.05, r_13.y);
                c_16 = mix(_e366, (_e367 * 1.05), (0.85 * _e373));
            }
            float fres = pow((1.0 - max(dot(-(v_14), _e317), 0.0)), 4.0);
            vec3 _e385 = c_16;
            mc = ((_e385 * vec3(0.9, 0.93, 0.98)) * (0.86 + (0.5 * fres)));
            float _e400 = fd_ss(0.25, -0.75, _e317.y);
            float hot_2 = ((_e400 * _e27) * exp((-(_e24) / 0.4)));
            vec3 _e407 = mc;
            float _e419 = fd_ss(-0.2, -0.85, _e317.y);
            mc = mix(_e407, mix(vec3(0.85, 0.2, 0.03), vec3(1.0, 0.86, 0.6), (_e419 * exp((-(_e24) / 0.15)))), clamp((hot_2 * 1.15), 0.0, 1.0));
            vec3 _e430 = col_5;
            vec3 _e431 = mc;
            col_5 = mix(_e430, _e431, cov);
            if ((_e28 == 4)) {
                float _e438 = wake.tau;
                local_57 = (_e438 > 0.0);
            } else {
                local_57 = false;
            }
            bool _e442 = local_57;
            if (_e442) {
                vec3 _e443 = col_5;
                vec3 _e445 = wake.c;
                float _e447 = wake.tau;
                float _e457 = fd_ss(0.2, 0.7, _e24);
                float _e461 = fd_ss(1.5, 3.2, _e24);
                col_5 = mix(_e443, _e445, ((((cov * (1.0 - exp(-(_e447)))) * 0.55) * _e457) * (1.0 - _e461)));
            }
            bool _e466 = hit_1;
            if (_e466) {
                float _e467 = s_end_3;
                float _e468 = sb;
                s_end_3 = min(_e467, _e468);
            }
        }
    }
    vec3 _e470 = col_5;
    float _e471 = s_end_3;
    vec3 _e472 = fd_sheath(_e470, v_14, C_5, d_17, _e29, _e471, jit_3);
    col_5 = _e472;
    vec3 _e473 = col_5;
    float _e474 = s_end_3;
    vec3 _e475 = fd_after(_e473, v_14, C_5, d_17, t_15, _e24, _e474, li_3, jit_3, _e28);
    col_5 = _e475;
    if (!((_e28 == 1))) {
        local_58 = (_e28 == 5);
    } else {
        local_58 = true;
    }
    bool _e500 = local_58;
    float air = (_e500 ? -1.0 : ((_e24 - ((_e28 == 4) ? 1.2 : ((d_17.stop_h - d_17.R) / FD_V))) - ((_e28 == 6) ? FD_HOLD : 0.0)));
    vec3 _e503 = col_5;
    float _e504 = s_end_3;
    vec3 _e505 = fd_dust(_e503, v_14, G_2, air, _e504, land_2, li_3, jit_3);
    vec3 _e506 = col_5;
    float _e507 = s_end_3;
    out_ = mix(_e505, _e506, ((_e507 < far_5) ? 0.7 : 0.0));
    if ((_e28 == 6)) {
        local_59 = (_e24 > 0.0);
    } else {
        local_59 = false;
    }
    bool _e521 = local_59;
    if (_e521) {
        local_60 = (_e24 < 0.4);
    } else {
        local_60 = false;
    }
    bool _e527 = local_60;
    if (_e527) {
        vec3 _e528 = out_;
        float g_19 = dot(_e528, vec3(0.3, 0.55, 0.15));
        vec3 _e534 = out_;
        float _e543 = fd_ss(0.0, 0.03, _e24);
        float _e548 = fd_ss(FD_HOLD, 0.4, _e24);
        out_ = mix(_e534, (vec3(g_19) * vec3(0.86, 0.9, 1.0)), ((0.42 * _e543) * (1.0 - _e548)));
    }
    vec3 _e553 = out_;
    return _e553;
}

float fdb_front(float a_21) {
    return (FDB_RIM + (FDB_OUT * (1.0 - exp((-(a_21) * 0.85)))));
}

float fdb_high(float a_22) {
    return (22.0 + (FDB_HIGH * (1.0 - exp((-(a_22) * 1.0)))));
}

float fdb_density(vec3 p_21, float a_23) {
    float r_14 = length(p_21.xz);
    float _e4 = fdb_high(a_23);
    float width = (34.0 + (34.0 * a_23));
    float _e9 = fdb_front(a_23);
    float x_25 = ((r_14 - _e9) / width);
    float _e12 = fdb_front(a_23);
    float lean = (((r_14 - _e12) + (0.5 * max(p_21.y, 0.0))) / width);
    float _e23 = fd_ss(0.0, 0.5, a_23);
    float _e34 = fd_ss(0.0, 200.0, r_14);
    float _e43 = fd_ss((_e4 * (0.75 + (0.25 * _e34))), (_e4 * 0.2), p_21.y);
    float wall = (((0.55 * _e23) * exp(-(min((x_25 * x_25), (lean * lean))))) * _e43);
    float _e47 = fd_ss(3.6, 5.6, a_23);
    float _e52 = fd_ss(350.0, 170.0, r_14);
    float _e58 = fd_ss((_e4 * 0.9), -30.0, p_21.y);
    float _e62 = fd_ss(3.0, 8.5, a_23);
    float air_1 = ((((0.16 * _e47) * _e52) * _e58) * (1.0 - _e62));
    float d_32 = ((wall + air_1) * pow((1.0 - (a_23 / FDB_LEN)), 1.6));
    if ((d_32 < 0.01)) {
        return 0.0;
    }
    vec3 q_20 = (((p_21 * 0.021) + vec3(0.0, (-(a_23) * 0.35), 0.0)) + ((normalize((vec3(p_21.x, 0.0, p_21.z) + vec3(0.01))) * a_23) * -0.3));
    float _e98 = vnoise3_(q_20);
    float _e103 = vnoise3_((q_20 * 2.3));
    float _e109 = vnoise3_((q_20 * 5.1));
    float n_8 = (((0.6 * _e98) + (0.28 * _e103)) + (0.12 * _e109));
    float _e115 = fd_ss(0.3, 0.72, n_8);
    return (d_32 * _e115);
}

float fde_front(float a_24) {
    return (14.0 + (FDE_OUT * (1.0 - exp((-(a_24) / 1.5)))));
}

vec3 fd_erupt(vec3 colIn_7, vec3 ro, vec3 v_15, float far_6, float a_25, float jit_4, vec2 uv_6) {
    vec3 col_6 = vec3(0.0);
    bool local_61 = false;
    float best_1 = 0.0;
    int k_4 = 0;
    bool local_62 = false;
    bool local_63 = false;
    bool local_64 = false;
    bool local_65 = false;
    bool local_66 = false;
    vec3 fc_1 = vec3(0.0);
    col_6 = colIn_7;
    vec3 _e8 = col_6;
    vec3 _e9 = col_6;
    float _e24 = fd_ss(0.0, 0.03, a_25);
    col_6 = (_e8 + ((((_e9 * 1.6) + vec3(0.34, 0.22, 0.12)) * exp((-(a_25) / 0.2))) * _e24));
    if ((a_25 > FDE_LEN)) {
        vec3 _e29 = col_6;
        return _e29;
    }
    float _e30 = fde_front(a_25);
    float w_11 = (16.0 + (26.0 * a_25));
    vec3 P_6 = (v_15 * clamp(far_6, 12.0, 900.0));
    vec3 _e39 = project_rel(P_6);
    vec3 _e45 = project_rel((P_6 + vec3(0.0, 46.0, 0.0)));
    if (!((_e39.z < 0.0))) {
        local_61 = (_e45.z < 0.0);
    } else {
        local_61 = true;
    }
    bool _e56 = local_61;
    if (_e56) {
        vec3 _e57 = col_6;
        return _e57;
    }
    vec2 dv_2 = (_e45.xy - _e39.xy);
    float aa = max(dot(v_15.xz, v_15.xz), 1e-5);
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            int _e241 = k_4;
            k_4 = (_e241 + 1);
        }
        loop_init_10 = false;
        int _e70 = k_4;
        if ((_e70 < FDE_STEPS)) {
        } else {
            break;
        }
        {
            int _e73 = k_4;
            vec2 uk = (uv_6 - ((dv_2 * (float(_e73) + jit_4)) / vec2(14.0)));
            if (!((uk.x < 0.0))) {
                local_62 = (uk.x > 1.0);
            } else {
                local_62 = true;
            }
            bool _e91 = local_62;
            if (!(_e91)) {
                local_63 = (uk.y < 0.0);
            } else {
                local_63 = true;
            }
            bool _e99 = local_63;
            if (!(_e99)) {
                local_64 = (uk.y > 1.0);
            } else {
                local_64 = true;
            }
            bool _e107 = local_64;
            if (_e107) {
                continue;
            }
            float _e108 = depth_at(uk);
            bool _e109 = is_sky(_e108);
            if (_e109) {
                continue;
            }
            vec3 _e110 = world_offset(uk, _e108);
            float _e115 = _group_0_binding_4_fs.camera_position.y;
            if ((abs((((_e110.y + _e115) - CLOUD_Y) - 2.0)) < 6.0)) {
                continue;
            }
            vec3 G_4 = (_e110 + ro);
            float r_15 = length(G_4.xz);
            if ((abs((r_15 - _e30)) > ((3.0 * w_11) + 40.0))) {
                continue;
            }
            float s_20 = (dot(_e110.xz, v_15.xz) / aa);
            float h_8 = ((v_15.y * s_20) - _e110.y);
            if (!((s_20 <= 0.0))) {
                local_65 = (s_20 > (far_6 + 1.0));
            } else {
                local_65 = true;
            }
            bool _e151 = local_65;
            if (!(_e151)) {
                local_66 = (h_8 < -1.0);
            } else {
                local_66 = true;
            }
            bool _e158 = local_66;
            if (_e158) {
                continue;
            }
            float _e165 = gnoise3_(vec3((G_4.xz * 0.05), (a_25 * 2.2)));
            float x_26 = (((r_15 - _e30) + ((_e165 - 0.5) * 70.0)) / w_11);
            float _e175 = fd_ss(1.0, 0.1, x_26);
            float _e178 = fd_ss(-2.4, -0.3, x_26);
            float band = (_e175 * _e178);
            if ((band < 0.01)) {
                continue;
            }
            float _e191 = gnoise3_(vec3((G_4.xz * 0.09), ((h_8 * 0.035) - (a_25 * 3.2))));
            float _e196 = fd_ss(0.38, 0.72, _e191);
            float _e200 = fd_ss(2.2, FDE_LEN, a_25);
            float _e206 = fd_ss(560.0, 420.0, r_15);
            float tall = ((((FDE_HIGH * band) * _e196) * (1.0 - _e200)) * _e206);
            float e_10 = (h_8 / max(tall, 0.1));
            if ((e_10 >= 1.0)) {
                continue;
            }
            float _e222 = fd_ss(7.0, 1.0, length(((v_15.xz * s_20) - _e110.xz)));
            float _e233 = gnoise3_(vec3((G_4.xz * 0.2), ((a_25 * 3.5) + (h_8 * 0.06))));
            float dens_4 = (((1.0 - e_10) * _e222) * (0.3 + (1.0 * _e233)));
            float _e239 = best_1;
            best_1 = max(_e239, dens_4);
        }
    }
    float _e244 = best_1;
    if ((_e244 > 0.0)) {
        float _e257 = best_1;
        float _e258 = fd_ss(0.18, 0.5, _e257);
        fc_1 = mix(vec3(0.34, 0.05, 0.01), vec3(0.98, 0.34, 0.05), _e258);
        vec3 _e261 = fc_1;
        float _e268 = best_1;
        float _e269 = fd_ss(0.62, 0.95, _e268);
        fc_1 = mix(_e261, vec3(1.05, 0.76, 0.3), _e269);
        vec3 _e271 = col_6;
        vec3 _e272 = fc_1;
        float _e275 = best_1;
        float _e276 = fd_ss(0.1, 0.34, _e275);
        col_6 = mix(_e271, _e272, _e276);
    }
    vec3 _e278 = col_6;
    return _e278;
}

vec3 fd_blast(vec3 colIn_8, vec3 ro_1, vec3 v_16, float far_7, float a_26, float jit_5) {
    float s0_1 = 0.0;
    float s1_1 = 0.0;
    bool local_67 = false;
    float seen = 1.0;
    vec3 light = vec3(0.0);
    int i_20 = 0;
    float _e6 = fdb_front(a_26);
    float reach = ((_e6 + 90.0) + (30.0 * a_26));
    float _e12 = fdb_high(a_26);
    float top_4 = (_e12 * 1.15);
    float b_22 = dot(ro_1.xz, v_16.xz);
    float aa_1 = max(dot(v_16.xz, v_16.xz), 1e-5);
    float c_32 = (dot(ro_1.xz, ro_1.xz) - (reach * reach));
    float disc = ((b_22 * b_22) - (aa_1 * c_32));
    if ((disc <= 0.0)) {
        return colIn_8;
    }
    float sq_2 = sqrt(disc);
    s0_1 = max(((-(b_22) - sq_2) / aa_1), 0.0);
    s1_1 = min(((-(b_22) + sq_2) / aa_1), far_7);
    if ((abs(v_16.y) > 0.0001)) {
        float ya_1 = ((-110.0 - ro_1.y) / v_16.y);
        float yb_1 = ((top_4 - ro_1.y) / v_16.y);
        float _e58 = s0_1;
        s0_1 = max(_e58, min(ya_1, yb_1));
        float _e61 = s1_1;
        s1_1 = min(_e61, max(ya_1, yb_1));
    } else {
        if (!((ro_1.y < -110.0))) {
            local_67 = (ro_1.y > top_4);
        } else {
            local_67 = true;
        }
        bool _e72 = local_67;
        if (_e72) {
            return colIn_8;
        }
    }
    float _e73 = s1_1;
    float _e74 = s0_1;
    if ((_e73 <= _e74)) {
        return colIn_8;
    }
    vec4 _e78 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = normalize(_e78.xyz);
    float _e84 = fd_ss(-0.12, 0.25, sun_2.y);
    float _e85 = s1_1;
    float _e86 = s0_1;
    float step_ = ((_e85 - _e86) / 14.0);
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e161 = i_20;
            i_20 = (_e161 + 1);
        }
        loop_init_11 = false;
        int _e97 = i_20;
        if ((_e97 < FDB_STEPS)) {
        } else {
            break;
        }
        {
            float _e100 = s0_1;
            int _e101 = i_20;
            vec3 p_29 = (ro_1 + (v_16 * (_e100 + ((float(_e101) + jit_5) * step_))));
            float _e108 = fdb_density(p_29, a_26);
            if ((_e108 <= 0.0)) {
                continue;
            }
            float _e112 = fdb_high(a_26);
            float _e114 = fd_ss(-20.0, _e112, p_29.y);
            float _e118 = fdb_density((p_29 + (sun_2 * 14.0)), a_26);
            vec3 c_33 = ((mix(vec3(0.1, 0.09, 0.085), vec3(0.5, 0.45, 0.39), _e114) * (0.35 + (0.65 * exp((-(_e118) * 2.4))))) * (0.16 + (0.84 * _e84)));
            float t_36 = (1.0 - exp(((-(_e108) * step_) * 0.065)));
            vec3 _e149 = light;
            float _e151 = seen;
            light = (_e149 + ((c_33 * t_36) * _e151));
            float _e154 = seen;
            seen = (_e154 * (1.0 - t_36));
            float _e158 = seen;
            if ((_e158 < 0.02)) {
                break;
            }
        }
    }
    float _e164 = seen;
    vec3 _e166 = light;
    return ((colIn_8 * _e164) + _e166);
}

vec3 fd_unturn(vec3 P_1, FwBend g_3, vec3 at_2, bool point) {
    float ct_1 = cos(at_2.z);
    float st_1 = sin(at_2.z);
    float w_12 = (point ? 1.0 : 0.0);
    float al_3 = (dot(P_1.xz, g_3.e) - (g_3.d * w_12));
    float dv_3 = ((-(P_1.x) * g_3.e.y) + (P_1.z * g_3.e.x));
    float dy0_ = (P_1.y - (g_3.pin * w_12));
    float along_2 = (((al_3 * ct_1) - (dy0_ * st_1)) + (at_2.x * w_12));
    float Y_1 = (((al_3 * st_1) + (dy0_ * ct_1)) + (at_2.y * w_12));
    return vec3(((along_2 * g_3.e.x) - (dv_3 * g_3.e.y)), Y_1, ((along_2 * g_3.e.y) + (dv_3 * g_3.e.x)));
}

vec3 fd_returned(vec3 n_2, FwBend g_4, vec3 at_3) {
    float ct_2 = cos(at_3.z);
    float st_2 = sin(at_3.z);
    float al_4 = dot(n_2.xz, g_4.e);
    float dv_4 = ((-(n_2.x) * g_4.e.y) + (n_2.z * g_4.e.x));
    float qx_1 = ((al_4 * ct_2) + (n_2.y * st_2));
    float qy = ((-(al_4) * st_2) + (n_2.y * ct_2));
    return vec3(((qx_1 * g_4.e.x) - (dv_4 * g_4.e.y)), qy, ((qx_1 * g_4.e.y) + (dv_4 * g_4.e.x)));
}

vec3 fd_round(vec3 r_5) {
    vec3 c_17 = vec3(0.0);
    float w_13 = (((r_5.y * 5.0) + (0.7 * sin(((r_5.x * 2.7) + (1.0 * sin((r_5.z * 3.1))))))) + (0.55 * sin(((r_5.z * 3.3) - (0.8 * sin(((r_5.x * 2.2) + 1.0)))))));
    float n_9 = ((0.6 * sin((((r_5.x * 3.1) + (1.3 * sin(((r_5.z * 3.7) + 0.7)))) + r_5.y))) + (0.5 * sin((((r_5.z * 4.3) - (1.1 * sin(((r_5.x * 2.9) - 1.0)))) - (1.4 * r_5.y)))));
    float _e73 = fw_ss(-0.4, 0.9, n_9);
    float hue = (0.5 + (0.5 * sin((((r_5.x * 2.3) - (r_5.z * 1.7)) + (1.1 * sin((r_5.y * 5.0)))))));
    vec3 land_3 = mix(vec3(0.03, 0.05, 0.03), vec3(0.02, 0.035, 0.075), hue);
    c_17 = mix((land_3 * 0.3), ((land_3 * 1.5) + vec3(0.035, 0.04, 0.05)), _e73);
    float a_43 = (0.5 + (0.5 * cos((w_13 * 2.0))));
    vec3 _e120 = c_17;
    c_17 = (_e120 + ((vec3(0.62, 0.66, 0.74) * pow(a_43, 26.0)) * (0.3 + (0.7 * _e73))));
    vec3 _e134 = c_17;
    c_17 = (_e134 + (vec3(0.1, 0.11, 0.13) * pow((0.5 + (0.5 * cos(((w_13 * 2.0) + 1.9)))), 3.0)));
    vec3 _e152 = c_17;
    return _e152;
}

vec3 fd_chrome(vec3 v_17, vec3 S_1, vec3 n_3, vec3 G_3, float near_1) {
    vec3 c_18 = vec3(0.0);
    bool local_68 = false;
    vec3 l_1 = vec3(0.0);
    vec3 r_16 = reflect(v_17, n_3);
    vec3 e_11 = normalize(vec3(r_16.x, ((r_16.y + FD_LIFT) * 1.7), r_16.z));
    vec4 _e17 = _group_0_binding_4_fs.sun;
    vec3 _e20 = fd_env(e_11, normalize(_e17.xyz));
    c_18 = _e20;
    vec3 _e22 = c_18;
    c_18 = (_e22 * (1.0 - (0.9 * exp(((-(e_11.y) * e_11.y) * 24000.0)))));
    if ((e_11.y < 0.03)) {
        float up_2 = max(-(r_16.y), 0.03);
        vec3 _e51 = project_rel((S_1 + (r_16 * clamp(((S_1.y - G_3.y) / up_2), 8.0, 400.0))));
        float _e65 = fd_ss(0.0, 0.05, min(min(_e51.x, (1.0 - _e51.x)), min(_e51.y, (1.0 - _e51.y))));
        if ((_e51.z > 0.0)) {
            local_68 = (r_16.y < 0.0);
        } else {
            local_68 = false;
        }
        bool _e75 = local_68;
        float there_1 = ((_e75 ? _e65 : 0.0) * near_1);
        vec3 _e79 = fd_round(r_16);
        l_1 = _e79;
        if ((there_1 > 0.0)) {
            vec3 _e83 = l_1;
            vec3 _e85 = fd_sample(_e51.xy);
            l_1 = mix(_e83, _e85, there_1);
        }
        vec3 _e87 = c_18;
        vec3 _e88 = l_1;
        float _e94 = fd_ss(0.012, -0.012, e_11.y);
        c_18 = mix(_e87, (_e88 * 1.05), (0.9 * _e94));
    }
    float fres_1 = pow((1.0 - max(dot(-(v_17), n_3), 0.0)), 4.0);
    float _e111 = _group_0_binding_4_fs.sun.y;
    float _e112 = fd_ss(-0.2, 0.1, _e111);
    float day_1 = (0.14 + (0.86 * _e112));
    vec3 _e117 = c_18;
    return (((_e117 * vec3(0.9, 0.93, 0.98)) * (0.86 + (0.5 * fres_1))) * day_1);
}

float fb_tm(float t_16) {
    float a_44 = ((t_16 - FB_MELT) / 3.3);
    if ((a_44 < 1.0)) {
        return (34.5 + a_44);
    }
    return (35.5 + (((t_16 - 35.8) * 0.42) / 1.0499992));
}

vec2 fb_source(FwBend g_5) {
    return vec2(((-0.32 * g_5.e.x) - (0.947 * g_5.e.y)), ((0.947 * g_5.e.x) - (0.32 * g_5.e.y)));
}

float fb_late(vec2 dir_3, vec2 S_2) {
    return (0.5 - (0.5 * dot(dir_3, S_2)));
}

FbMetal fb_metal(vec2 qIn, float t_17, vec2 S_3, float rd_3) {
    float sum = 0.0;
    vec2 gs = vec2(0.0);
    int i_21 = 0;
    vec2 q_21 = (qIn + (30.0 * vec2((sin((((qIn.y * 0.0093) + (0.25 * t_17)) + 1.0)) + (0.4 * sin(((qIn.y * 0.031) - (0.17 * t_17))))), (sin((((qIn.x * 0.0107) - (0.21 * t_17)) + 2.0)) + (0.4 * sin(((qIn.x * 0.027) + (0.2 * t_17))))))));
    float r_17 = max(length(q_21), 0.01);
    vec2 dirq = (q_21 / vec2(r_17));
    float _e51 = fb_tm(t_17);
    float _e54 = fw_ss(FB_JOIN, 36.3, t_17);
    float k_10 = (13.0 + (11.0 * _e54));
    float _e59 = fb_late(dirq, S_3);
    float _e68 = fw_ss((34.5 + (0.32 * _e59)), (35.8 + (0.5 * _e59)), _e51);
    float th_2 = atan(q_21.y, q_21.x);
    float ringR = (rd_3 * (1.03 - ((0.24 * _e68) * ((1.0 + (0.45 * sin((((th_2 * 2.0) + 1.0) + (0.9 * sin((th_2 * 3.0))))))) + (0.3 * sin(((th_2 * 5.0) - 0.6)))))));
    float d0_ = (ringR - r_17);
    sum = exp(clamp((-(d0_) / k_10), -40.0, 40.0));
    float _e110 = sum;
    gs = (-(dirq) * _e110);
    vec2 seal = ((-(S_3) * rd_3) * 0.3);
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            int _e262 = i_21;
            i_21 = (_e262 + 1);
        }
        loop_init_12 = false;
        int _e119 = i_21;
        if ((_e119 < FB_TONGUES)) {
        } else {
            break;
        }
        {
            int _e122 = i_21;
            float fi_10 = float(_e122);
            float _e126 = hash21_(vec2(fi_10, 41.0));
            float h2_1 = fract((_e126 * 27.1));
            float an = (((fi_10 + (0.7 * _e126)) * 6.2831855) / 9.0);
            vec2 A_1 = vec2(cos(an), sin(an));
            float _e140 = fb_late(A_1, S_3);
            float u_28 = clamp(((_e51 - ((34.6 + (0.85 * _e140)) + (0.2 * h2_1))) / (0.95 + (0.55 * _e126))), 0.0, 1.0);
            if ((u_28 <= 0.0)) {
                continue;
            }
            float p0_1 = ((u_28 * u_28) * (3.0 - (2.0 * u_28)));
            float p_30 = (p0_1 + ((((0.42 * p0_1) * (1.0 - p0_1)) * sin(((u_28 * 11.0) + (_e126 * 6.28)))) * 0.5));
            vec2 B_1 = ((A_1 * rd_3) * 1.06);
            vec2 T_3 = mix(B_1, seal, (0.08 + (0.92 * p_30)));
            vec2 ba = (T_3 - B_1);
            vec2 qa_1 = (q_21 - B_1);
            float s_21 = clamp((dot(qa_1, ba) / max(dot(ba, ba), 1.0)), 0.0, 1.0);
            vec2 e_12 = (qa_1 - (ba * s_21));
            float el = max(length(e_12), 0.01);
            float head_1 = exp(-(pow((((1.0 - s_21) * length(ba)) / 70.0), 2.0)));
            float _e235 = fw_ss(36.0, FB_SEAL, t_17);
            float wd_1 = (((((30.0 + (40.0 * h2_1)) * (0.55 + (0.45 * p_30))) * (1.0 + (0.55 * (1.0 - s_21)))) * ((1.0 + (0.2 * _e54)) + (0.06 * _e235))) + ((16.0 * head_1) * (0.4 + (0.6 * p_30))));
            float di = (el - wd_1);
            float w_14 = exp(clamp((-(di) / k_10), -40.0, 40.0));
            float _e255 = sum;
            sum = (_e255 + w_14);
            vec2 _e257 = gs;
            gs = (_e257 + ((w_14 * e_12) / vec2(el)));
        }
    }
    float _e267 = fw_ss(36.55, 36.87, t_17);
    float fill = (70.0 * _e267);
    float _e271 = sum;
    vec2 _e277 = gs;
    float _e278 = sum;
    return FbMetal(((-(k_10) * log(max(_e271, 1e-30))) - fill), (_e277 / vec2(max(_e278, 1e-30))));
}

vec2 fb_bubbles(vec2 q_1, float t_18, vec2 S_4, float rd_4) {
    vec2 g_6 = vec2(0.0);
    bool local_69 = false;
    int i_22 = 0;
    bool local_70 = false;
    if (!((t_18 < 36.3))) {
        local_69 = (t_18 > 40.2);
    } else {
        local_69 = true;
    }
    bool _e15 = local_69;
    if (_e15) {
        vec2 _e16 = g_6;
        return _e16;
    }
    vec2 P_7[6] = vec2[6](vec2(0.62, 0.7), vec2(0.5, 2.6), vec2(0.78, 4.1), vec2(0.45, 5.3), vec2(0.7, 1.7), vec2(0.58, 3.5));
    vec3 W[6] = vec3[6](vec3(36.4, 1.25, 46.0), vec3(36.72, 1.3, 62.0), vec3(36.95, 1.0, 38.0), vec3(37.3, 1.3, 54.0), vec3(37.55, 1.1, 42.0), vec3(37.8, 1.2, 34.0));
    float turn = atan(S_4.y, S_4.x);
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e191 = i_22;
            i_22 = (_e191 + 1);
        }
        loop_init_13 = false;
        int _e66 = i_22;
        if ((_e66 < FB_BUBBLES)) {
        } else {
            break;
        }
        {
            int _e69 = i_22;
            vec3 w_15 = W[_e69];
            float a_45 = (t_18 - (w_15.x + w_15.y));
            if (!((t_18 < w_15.x))) {
                local_70 = (a_45 > 1.5);
            } else {
                local_70 = true;
            }
            bool _e83 = local_70;
            if (_e83) {
                continue;
            }
            int _e84 = i_22;
            float bear = (P_7[_e84].y + turn);
            int _e91 = i_22;
            vec2 c_34 = (((vec2(cos(bear), sin(bear)) * P_7[_e91].x) * rd_4) * (1.0 - (0.14 * clamp(((t_18 - w_15.x) / 2.0), 0.0, 1.0))));
            vec2 e_13 = (q_1 - c_34);
            float el_1 = max(length(e_13), 0.01);
            vec2 dir_8 = (e_13 / vec2(el_1));
            if ((a_45 < 0.0)) {
                float x_27 = ((t_18 - w_15.x) / w_15.y);
                float R_14 = (w_15.z * (0.45 + (0.55 * sqrt(x_27))));
                float u_29 = (el_1 / R_14);
                if ((u_29 < 1.0)) {
                    float A_2 = ((((0.3 * R_14) * x_27) * x_27) * (3.0 - (2.0 * x_27)));
                    float f_10 = (1.0 - (u_29 * u_29));
                    vec2 _e142 = g_6;
                    g_6 = (_e142 - ((((((dir_8 * 6.0) * A_2) * u_29) * f_10) * f_10) / vec2(R_14)));
                }
            } else {
                float front = (w_15.z * (1.0 + (1.1 * (1.0 - exp((-(a_45) / 0.34))))));
                float wd_2 = (10.0 + (0.3 * w_15.z));
                float x2_ = ((el_1 - front) / wd_2);
                float A_3 = ((0.17 * w_15.z) * exp((-(a_45) / 0.5)));
                vec2 _e179 = g_6;
                g_6 = (_e179 - (((((dir_8 * 2.0) * A_3) * x2_) * exp((-(x2_) * x2_))) / vec2(wd_2)));
            }
        }
    }
    vec2 _e194 = g_6;
    return _e194;
}

vec3 fb_seethe(vec2 q_2, float t_19, float amt, float edge_1) {
    vec3 o_1 = vec3(0.0);
    int k_5 = 0;
    int j_1 = 0;
    float CELL[3] = float[3](205.0, 92.0, 50.0);
    float PER[3] = float[3](2.3, 1.35, 0.8);
    float RAD[3] = float[3](82.0, 38.0, 20.0);
    float SL[3] = float[3](1.0, 0.6, 0.3);
    float EDGE_K[3] = float[3](10000.0, 110.0, 40.0);
    vec2 ROT[3] = vec2[3](vec2(0.8, 0.6), vec2(0.28, -0.96), vec2(-0.6, 0.8));
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e465 = k_5;
            k_5 = (_e465 + 1);
        }
        loop_init_14 = false;
        int _e39 = k_5;
        if ((_e39 < 3)) {
        } else {
            break;
        }
        {
            int _e42 = k_5;
            int _e44 = k_5;
            float _e48 = fw_ss(EDGE_K[_e42], (0.6 * EDGE_K[_e44]), edge_1);
            if ((_e48 <= 0.0)) {
                continue;
            }
            int _e52 = k_5;
            int _e57 = k_5;
            int _e63 = k_5;
            int _e68 = k_5;
            int _e74 = k_5;
            int _e78 = k_5;
            vec2 u_30 = ((vec2(((q_2.x * ROT[_e52].x) - (q_2.y * ROT[_e57].y)), ((q_2.x * ROT[_e63].y) + (q_2.y * ROT[_e68].x))) / vec2(CELL[_e74])) + vec2((float(_e78) * 3.7), 11.0));
            vec2 c0_4 = floor((u_30 - vec2(0.5)));
            j_1 = 0;
            bool loop_init_15 = true;
            while(true) {
                if (!loop_init_15) {
                    int _e462 = j_1;
                    j_1 = (_e462 + 1);
                }
                loop_init_15 = false;
                int _e91 = j_1;
                if ((_e91 < 4)) {
                } else {
                    break;
                }
                {
                    int _e94 = j_1;
                    int _e98 = j_1;
                    vec2 c_35 = (c0_4 + vec2(float((_e94 & 1)), float((_e98 >> 1u))));
                    int _e104 = k_5;
                    float _e110 = hash21_((c_35 + vec2((float(_e104) * 19.0))));
                    int _e114 = k_5;
                    float cl = ((t_19 + (_e110 * 40.0)) / PER[_e114]);
                    float cy = floor(cl);
                    int _e122 = k_5;
                    float _e131 = hash21_(((c_35 * 1.7) + vec2(((cy * 0.37) + (float(_e122) * 5.0)), (cy * 0.61))));
                    if ((_e131 > amt)) {
                        continue;
                    }
                    float h2_2 = fract(((_e131 * 91.7) + _e110));
                    float h3_ = fract((h2_2 * 47.3));
                    float life = fract(cl);
                    int _e141 = k_5;
                    float sz = (RAD[_e141] * (0.5 + ((0.5 * h2_2) * h2_2)));
                    float _e152 = fw_ss(0.0, 0.16, (amt - _e131));
                    float wt = (_e152 * _e48);
                    int _e163 = k_5;
                    int _e173 = k_5;
                    vec2 e0_ = ((u_30 - ((c_35 + vec2(0.5)) + ((vec2(h2_2, h3_) - vec2(0.5)) * max((0.5 - ((1.5 * sz) / CELL[_e163])), 0.14)))) * CELL[_e173]);
                    float an_1 = (h3_ * 6.2831855);
                    float ca_3 = cos(an_1);
                    float sa_2 = sin(an_1);
                    float sq_3 = (1.0 + (0.9 * fract((h3_ * 13.1))));
                    vec2 e1_1 = vec2(((ca_3 * e0_.x) + (sa_2 * e0_.y)), (((-(sa_2) * e0_.x) + (ca_3 * e0_.y)) * sq_3));
                    float el_2 = max(length(e1_1), 0.01);
                    vec2 d1_ = (vec2(((ca_3 * e1_1.x) - ((sa_2 * e1_1.y) * sq_3)), ((sa_2 * e1_1.x) + ((ca_3 * e1_1.y) * sq_3))) / vec2(el_2));
                    int _e219 = k_5;
                    int _e224 = k_5;
                    int _e231 = k_5;
                    int _e236 = k_5;
                    vec2 dir_9 = vec2(((d1_.x * ROT[_e219].x) + (d1_.y * ROT[_e224].y)), ((-(d1_.x) * ROT[_e231].y) + (d1_.y * ROT[_e236].x)));
                    float x_28 = (life / 0.74);
                    if ((x_28 < 1.0)) {
                        float R_15 = (sz * (0.45 + (0.55 * sqrt(x_28))));
                        float w_16 = (el_2 / R_15);
                        if ((w_16 < 1.0)) {
                            float A_4 = ((((0.3 * R_15) * x_28) * x_28) * (3.0 - (2.0 * x_28)));
                            float f_11 = (1.0 - (w_16 * w_16));
                            vec3 _e267 = o_1;
                            int _e280 = k_5;
                            o_1 = (_e267 + (wt * vec3((((A_4 * f_11) * f_11) * f_11), (((((((-(dir_9) * 6.0) * A_4) * w_16) * f_11) * f_11) / vec2(R_15)) * SL[_e280]))));
                        }
                    } else {
                        int _e286 = k_5;
                        if ((_e286 == 0)) {
                            {
                                int _e291 = k_5;
                                float a0_1 = ((life - 0.74) * PER[_e291]);
                                float w_17 = (el_2 / sz);
                                if ((w_17 < 1.0)) {
                                    int _e300 = k_5;
                                    float A_5 = ((0.3 * sz) * exp((-(a0_1) / (0.05 * PER[_e300]))));
                                    float f_12 = (1.0 - (w_17 * w_17));
                                    vec3 _e310 = o_1;
                                    int _e323 = k_5;
                                    o_1 = (_e310 + (wt * vec3((((A_5 * f_12) * f_12) * f_12), (((((((-(dir_9) * 6.0) * A_5) * w_17) * f_12) * f_12) / vec2(sz)) * SL[_e323]))));
                                }
                            }
                            int _e331 = k_5;
                            float a_46 = ((life - 0.74) * PER[_e331]);
                            int _e335 = k_5;
                            float front_1 = (sz * (1.0 + (0.4 * (1.0 - exp((-(a_46) / (0.14 * PER[_e335])))))));
                            float wd_3 = ((0.35 * sz) + 2.0);
                            float x2_1 = ((el_2 - front_1) / wd_3);
                            int _e357 = k_5;
                            float A_6 = ((0.13 * sz) * exp((-(a_46) / (0.1 * PER[_e357]))));
                            float f_13 = exp((-(x2_1) * x2_1));
                            int _e375 = k_5;
                            float gone = (exp((-((el_2 * el_2)) / ((sz * sz) * 0.5))) * exp((-(a_46) / (0.13 * PER[_e375]))));
                            vec3 _e382 = o_1;
                            o_1 = (_e382 + (wt * vec3(((A_6 * f_13) - ((0.55 * sz) * gone)), (((((-(dir_9) * 2.0) * A_6) * x2_1) * f_13) / vec2(wd_3)))));
                        } else {
                            int _e401 = k_5;
                            float a_47 = ((life - 0.74) * PER[_e401]);
                            float w_18 = (el_2 / sz);
                            if ((w_18 < 1.0)) {
                                int _e410 = k_5;
                                float A_7 = ((0.3 * sz) * exp((-(a_47) / (0.05 * PER[_e410]))));
                                float f_14 = (1.0 - (w_18 * w_18));
                                vec3 _e420 = o_1;
                                int _e433 = k_5;
                                o_1 = (_e420 + (wt * vec3((((A_7 * f_14) * f_14) * f_14), (((((((-(dir_9) * 6.0) * A_7) * w_18) * f_14) * f_14) / vec2(sz)) * SL[_e433]))));
                            }
                            float _e441 = o_1.x;
                            int _e454 = k_5;
                            o_1.x = (_e441 - ((((wt * 0.6) * sz) * exp((-((el_2 * el_2)) / ((sz * sz) * 0.5)))) * exp((-(a_47) / (0.13 * PER[_e454])))));
                        }
                    }
                }
            }
        }
    }
    vec3 _e468 = o_1;
    return _e468;
}

float fb_ramp(float a_27, float b_8, float t_20) {
    float u_31 = clamp(((t_20 - a_27) / (b_8 - a_27)), 0.0, 1.0);
    return ((((((b_8 - a_27) * u_31) * u_31) * u_31) * (1.0 - (0.5 * u_31))) + max((t_20 - b_8), 0.0));
}

float fb_drawn(float t_21) {
    float _e4 = fb_ramp(FB_RUN, FB_FLOWN, t_21);
    return (FB_DRAW * _e4);
}

float fb_crawled(float t_22) {
    float _e3 = fb_ramp(33.0, 34.2, t_22);
    float _e6 = fb_ramp(35.6, 36.9, t_22);
    return (110.0 * (_e3 - _e6));
}

FbField fb_field(vec2 q_3, float x_9) {
    vec2 v_18 = vec2(0.0);
    vec4 dv = vec4(0.0);
    int i_23 = 0;
    float r_18 = max(length(q_3), 1.0);
    vec2 rh = (q_3 / vec2(r_18));
    float e_14 = exp((-(r_18) / 170.0));
    float _e13 = fw_ss(3.0, 30.0, r_18);
    float S_9 = ((0.5 + (1.0 * e_14)) * _e13);
    float dS = ((-0.005882353 * e_14) * _e13);
    v_18 = (-(rh) * S_9);
    float a_48 = -(dS);
    float b_23 = (-(S_9) / r_18);
    dv = vec4((((a_48 * rh.x) * rh.x) + ((b_23 * rh.y) * rh.y)), (((a_48 - b_23) * rh.x) * rh.y), (((a_48 - b_23) * rh.x) * rh.y), (((a_48 * rh.y) * rh.y) + ((b_23 * rh.x) * rh.x)));
    vec2 K[4] = vec2[4](vec2(0.0143, 0.0041), vec2(-0.0086, 0.0207), vec2(0.0238, -0.0167), vec2(-0.0301, -0.0223));
    float Pp[4] = float[4](0.7, 2.9, 4.6, 1.3);
    float Om[4] = float[4](0.0031, -0.0043, 0.0058, -0.0071);
    float Sp[4] = float[4](0.82, 0.7, 0.56, 0.4);
    vec2 Tw[4] = vec2[4](vec2(0.94, 0.3), vec2(-0.88, 0.45), vec2(0.75, -0.6), vec2(0.97, 0.2));
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            int _e154 = i_23;
            i_23 = (_e154 + 1);
        }
        loop_init_16 = false;
        int _e101 = i_23;
        if ((_e101 < 4)) {
        } else {
            break;
        }
        {
            int _e104 = i_23;
            vec2 k_11 = K[_e104];
            int _e107 = i_23;
            int _e110 = i_23;
            float ph_1 = ((dot(k_11, q_3) + Pp[_e107]) + (Om[_e110] * x_9));
            float c_36 = cos(ph_1);
            float s_22 = sin(ph_1);
            float kl = length(k_11);
            vec2 kh = (k_11 / vec2(kl));
            int _e123 = i_23;
            int _e127 = i_23;
            int _e132 = i_23;
            vec2 d_33 = (((vec2(-(kh.y), kh.x) * Tw[_e123].x) + (kh * Tw[_e127].y)) * Sp[_e132]);
            vec2 _e135 = v_18;
            v_18 = (_e135 + (d_33 * c_36));
            vec4 _e138 = dv;
            dv = (_e138 - (vec4((d_33.x * k_11.x), (d_33.x * k_11.y), (d_33.y * k_11.x), (d_33.y * k_11.y)) * s_22));
        }
    }
    vec2 _e157 = v_18;
    vec4 _e158 = dv;
    return FbField(_e157, _e158);
}

vec2 fb_heave(vec2 q_4, float t_23) {
    vec2 g_7 = vec2(0.0);
    int i_24 = 0;
    int i_25 = 0;
    float _e4 = fw_ss(FB_JOIN, 36.5, t_23);
    if ((_e4 <= 0.0)) {
        return vec2(0.0);
    }
    float dec = (0.32 + (0.68 * exp((-(max((t_23 - 36.9), 0.0)) / 0.9))));
    vec2 K_1[3] = vec2[3](vec2(0.0121, 0.0072), vec2(-0.0083, 0.0144), vec2(0.0176, -0.0101));
    vec3 W_1[3] = vec3[3](vec3(1.5, 1.1, 9.0), vec3(1.1, 3.7, 11.0), vec3(1.9, 0.4, 6.0));
    bool loop_init_17 = true;
    while(true) {
        if (!loop_init_17) {
            int _e79 = i_24;
            i_24 = (_e79 + 1);
        }
        loop_init_17 = false;
        int _e49 = i_24;
        if ((_e49 < 3)) {
        } else {
            break;
        }
        {
            int _e52 = i_24;
            vec3 w_19 = W_1[_e52];
            vec2 _e54 = g_7;
            int _e55 = i_24;
            int _e59 = i_24;
            g_7 = (_e54 + (((K_1[_e55] * w_19.z) * cos((dot(K_1[_e59], q_4) + (0.8 * sin(((0.9 * t_23) + w_19.y)))))) * sin(((w_19.x * t_23) + w_19.y))));
        }
    }
    vec2 C_6[4] = vec2[4](vec2(-900.0, 300.0), vec2(700.0, 800.0), vec2(300.0, -1000.0), vec2(-500.0, -800.0));
    vec3 T_4[4] = vec3[4](vec3(36.1, 76.0, 9.0), vec3(36.9, 58.0, 7.5), vec3(37.7, 92.0, 6.0), vec3(38.6, 68.0, 7.0));
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            int _e156 = i_25;
            i_25 = (_e156 + 1);
        }
        loop_init_18 = false;
        int _e114 = i_25;
        if ((_e114 < 4)) {
        } else {
            break;
        }
        {
            int _e117 = i_25;
            vec3 w_20 = T_4[_e117];
            int _e119 = i_25;
            vec2 e_15 = (q_4 - C_6[_e119]);
            float el_3 = length(e_15);
            int _e123 = i_25;
            float x_29 = (((el_3 - (length(C_6[_e123]) - 420.0)) - (w_20.y * (t_23 - w_20.x))) / 60.0);
            if ((abs(x_29) < 3.0)) {
                vec2 _e139 = g_7;
                g_7 = (_e139 + (((((e_15 / vec2(el_3)) * ((-2.0 * x_29) / 60.0)) * exp((-(x_29) * x_29))) * w_20.z) * 3.0));
            }
        }
    }
    vec2 _e159 = g_7;
    return ((_e159 * _e4) * dec);
}

vec2 fb_lumps(vec2 a_28, float t_24) {
    vec2 g_8 = vec2(0.0);
    int i_26 = 0;
    vec3 K_2[5] = vec3[5](vec3(0.0191, 0.0072, 0.115), vec3(-0.0103, 0.0247, 0.1), vec3(0.0086, -0.0129, 0.11), vec3(-0.0313, -0.0141, 0.085), vec3(0.0292, 0.0303, 0.06));
    vec2 W_2[5] = vec2[5](vec2(0.24, 0.6), vec2(-0.37, 2.4), vec2(0.15, 4.4), vec2(0.5, 1.1), vec2(-0.64, 5.6));
    bool loop_init_19 = true;
    while(true) {
        if (!loop_init_19) {
            int _e105 = i_26;
            i_26 = (_e105 + 1);
        }
        loop_init_19 = false;
        int _e44 = i_26;
        if ((_e44 < 5)) {
        } else {
            break;
        }
        {
            int _e47 = i_26;
            vec3 k_12 = K_2[_e47];
            int _e56 = i_26;
            int _e60 = i_26;
            int _e72 = i_26;
            int _e87 = i_26;
            float ph_2 = ((((((k_12.x * a_28.x) + (k_12.y * a_28.y)) + W_2[_e56].y) + (W_2[_e60].x * t_24)) + (1.7 * sin((((0.0083 * a_28.y) - (0.0061 * a_28.x)) + W_2[_e72].y)))) + (1.2 * sin((((0.0057 * a_28.x) + (0.0121 * a_28.y)) + (2.1 * W_2[_e87].y)))));
            vec2 _e97 = g_8;
            g_8 = (_e97 + ((normalize(k_12.xy) * k_12.z) * cos(ph_2)));
        }
    }
    vec2 _e108 = g_8;
    return _e108;
}

vec2 fb_fine(vec2 a_29, float t_25) {
    vec2 g_9 = vec2(0.0);
    int i_27 = 0;
    vec3 K_3[4] = vec3[4](vec3(0.0637, 0.0411, 0.1), vec3(-0.0352, 0.0837, 0.09), vec3(0.0953, -0.0524, 0.075), vec3(-0.0721, -0.1046, 0.06));
    vec2 W_3[4] = vec2[4](vec2(0.9, 3.1), vec2(-1.3, 0.7), vec2(1.7, 5.2), vec2(-2.1, 1.9));
    bool loop_init_20 = true;
    while(true) {
        if (!loop_init_20) {
            int _e66 = i_27;
            i_27 = (_e66 + 1);
        }
        loop_init_20 = false;
        int _e37 = i_27;
        if ((_e37 < 4)) {
        } else {
            break;
        }
        {
            int _e40 = i_27;
            vec3 k_13 = K_3[_e40];
            vec2 _e42 = g_9;
            int _e54 = i_27;
            int _e58 = i_27;
            g_9 = (_e42 + ((normalize(k_13.xy) * k_13.z) * cos(((((k_13.x * a_29.x) + (k_13.y * a_29.y)) + W_3[_e54].y) + (W_3[_e58].x * t_25)))));
        }
    }
    vec2 _e69 = g_9;
    return _e69;
}

vec3 fb_flow(vec2 q_5, float t_26, float ps) {
    vec2 p_22 = vec2(0.0);
    vec4 J = vec4(1.0, 0.0, 0.0, 1.0);
    int i_28 = 0;
    vec2 g_10 = vec2(0.0);
    bool local_71 = false;
    float r_19 = max(length(q_5), 1.0);
    vec2 rh_1 = (q_5 / vec2(r_19));
    float _e8 = fb_drawn(t_26);
    p_22 = q_5;
    if ((_e8 > 0.5)) {
        float dx_1 = (_e8 / 5.0);
        bool loop_init_21 = true;
        while(true) {
            if (!loop_init_21) {
                int _e85 = i_28;
                i_28 = (_e85 + 1);
            }
            loop_init_21 = false;
            int _e22 = i_28;
            if ((_e22 < FB_STEPS)) {
            } else {
                break;
            }
            {
                vec2 _e25 = p_22;
                int _e26 = i_28;
                FbField _e35 = fb_field(_e25, (_e8 * (1.0 - ((float(_e26) + 0.5) / 5.0))));
                vec2 _e36 = p_22;
                p_22 = (_e36 - (_e35.v * dx_1));
                vec4 m_6 = (vec4(1.0, 0.0, 0.0, 1.0) - (_e35.dv * dx_1));
                float _e50 = J.x;
                float _e54 = J.z;
                float _e59 = J.y;
                float _e63 = J.w;
                float _e68 = J.x;
                float _e72 = J.z;
                float _e77 = J.y;
                float _e81 = J.w;
                J = vec4(((m_6.x * _e50) + (m_6.y * _e54)), ((m_6.x * _e59) + (m_6.y * _e63)), ((m_6.z * _e68) + (m_6.w * _e72)), ((m_6.z * _e77) + (m_6.w * _e81)));
            }
        }
    }
    float _e88 = fb_crawled(t_26);
    vec2 _e89 = p_22;
    float out_1 = (_e88 / (length(_e89) + 240.0));
    vec2 _e94 = p_22;
    vec2 d_34 = (_e94 - q_5);
    vec2 pa = ((q_5 + (0.55 * d_34)) * (1.0 + out_1));
    vec4 _e107 = J;
    vec4 Ja = (vec4(1.0, 0.0, 0.0, 1.0) + (0.55 * (_e107 - vec4(1.0, 0.0, 0.0, 1.0))));
    vec2 _e117 = fb_lumps(pa, t_26);
    float cc = dot(Ja, Ja);
    float _e121 = fw_ss(37.05, 37.85, t_26);
    float _e124 = fw_ss(39.25, 40.35, t_26);
    float well = (_e121 * (1.0 - _e124));
    float _e130 = fw_ss(45.0, 190.0, r_19);
    float calm = (1.0 - (well * (1.0 - _e130)));
    g_10 = (((vec2(((Ja.x * _e117.x) + (Ja.z * _e117.y)), ((Ja.y * _e117.x) + (Ja.w * _e117.y))) * 2.3) * calm) / vec2((1.0 + (0.1 * max((cc - 2.0), 0.0)))));
    vec4 _e165 = J;
    vec4 _e166 = J;
    float c2_ = dot(_e165, _e166);
    float _e170 = fw_ss(6.0, 70.0, _e8);
    float _e177 = fw_ss(4.0, 30.0, r_19);
    float on_3 = ((((0.3 + (1.1 * _e170)) * _e177) * calm) / ((1.0 + (0.05 * max((c2_ - 2.0), 0.0))) + (((0.04 * c2_) * ps) * ps)));
    if ((on_3 > 0.01)) {
        vec2 _e196 = p_22;
        vec2 _e200 = fb_fine((_e196 * (1.0 + out_1)), t_26);
        vec2 _e201 = g_10;
        float _e203 = J.x;
        float _e207 = J.z;
        float _e212 = J.y;
        float _e216 = J.w;
        g_10 = (_e201 + (vec2(((_e203 * _e200.x) + (_e207 * _e200.y)), ((_e212 * _e200.x) + (_e216 * _e200.y))) * on_3));
    }
    vec2 _e223 = g_10;
    vec2 _e224 = fb_heave(q_5, t_26);
    g_10 = ((_e223 + (_e224 * calm)) + ((((rh_1 * well) * 0.7) * (r_19 / 85.0)) * exp((0.5 - (((0.5 * r_19) * r_19) / 7225.0)))));
    float xp = (t_26 - FB_PIN);
    if ((xp > 0.0)) {
        local_71 = (xp < 1.6);
    } else {
        local_71 = false;
    }
    bool _e252 = local_71;
    if (_e252) {
        float ph_3 = ((r_19 * 0.16) - (xp * 16.0));
        float _e266 = fw_ss(0.0, 0.05, xp);
        float _e283 = fw_ss((((r_19 * 0.16) - (16.0 * xp)) - 0.5), (((r_19 * 0.16) - (16.0 * xp)) + 1.5), 0.0);
        float a_49 = (((2.2 * exp((-(xp) / 0.5))) * _e266) * _e283);
        vec2 _e285 = g_10;
        g_10 = (_e285 + ((((rh_1 * a_49) * 0.16) * cos(ph_3)) * exp((-(r_19) / 150.0))));
    }
    vec2 _e297 = g_10;
    return vec3(0.0, _e297);
}

float fb_opened(float t_27, float rd_5) {
    if ((t_27 <= FW_LETGO)) {
        return -1.0;
    }
    return ((1.12 * rd_5) * (1.0 - exp((-((t_27 - FW_LETGO)) / 0.15))));
}

float fb_R(float dist_1) {
    return clamp((dist_1 * 0.085), 9.0, 22.0);
}

FbPool fb_pool(float t_28, float Rd) {
    float x_30 = (t_28 - FB_PIN);
    float long_ = clamp(((x_30 + 0.63) / 0.63), 0.0, 1.0);
    float _e14 = fw_ss(-1.15, -0.63, x_30);
    float _e30 = fw_ss(-0.9, -0.57, x_30);
    float L_3 = ((FB_LONG * ((0.17 * _e14) + (((0.83 * long_) * long_) * long_))) + (((1.4 * sin((t_28 * 8.3))) * _e30) * (1.0 - long_)));
    float _e38 = fw_ss(-1.2, -0.35, x_30);
    float R_16 = (Rd * (0.3 + (0.7 * _e38)));
    if ((x_30 < 0.0)) {
        float _e48 = fw_ss(-1.5, -0.75, x_30);
        float _e57 = fw_ss(-1.6, -1.05, x_30);
        float _e66 = fw_ss(-0.75, 0.0, x_30);
        return FbPool((30.0 * _e48), (40.0 - (8.0 * _e48)), (6.0 * _e57), L_3, R_16, mix((0.62 * R_16), (0.1 * R_16), _e66), 0.0);
    }
    float e_16 = exp((-(x_30) / 0.62));
    float b_24 = (cos((x_30 * 7.6)) * e_16);
    float _e97 = fw_ss(0.0, 0.16, x_30);
    return FbPool((max((30.0 * b_24), 0.0) + ((2.2 * sin(((x_30 * 7.6) + 1.0))) * e_16)), 32.0, (6.0 * e_16), 0.0, 0.0, ((0.12 * R_16) * (1.0 + (2.2 * _e97))), (56.160004 * exp((-(x_30) / 0.075))));
}

FdDrop fb_drop_at(vec2 p0_, float R_10, float wob) {
    return FdDrop(R_10, 0.0, 0.0, (1.0 / sqrt(wob)), wob, FD_PIV, 0.0, 0.0, p0_, 0.0, 1.0);
}

float fb_fall(float x_10, float y0_, float R_11) {
    float g_20 = ((2.0 * (((y0_ - FB_LONG) - R_11) - (FB_V0_ * 1.6500015))) / (1.6500015 * 1.6500015));
    return ((FB_LONG + (FB_V0_ * x_10)) + (((0.5 * g_20) * x_10) * x_10));
}

float fb_wobble(float x_11) {
    return (1.0 + (((0.2 * cos((x_11 * 13.5))) + (0.05 * cos(((x_11 * 21.0) + 1.0)))) * exp((-(x_11) / 0.8))));
}

float fd_smin(float a_30, float b_9, float k_6) {
    float h_9 = clamp((0.5 + ((0.5 * (b_9 - a_30)) / k_6)), 0.0, 1.0);
    return (mix(b_9, a_30, h_9) - ((k_6 * h_9) * (1.0 - h_9)));
}

float fb_sdf(vec3 p_23, float y0_1, FbPool P_2, FdDrop d_18) {
    float s_3 = 0.0;
    bool local_72 = false;
    float y_11 = (p_23.y - y0_1);
    float rho_3 = length(p_23.xz);
    float u_32 = (rho_3 / P_2.w);
    float den_1 = (1.0 + (u_32 * u_32));
    float yc = ((-(P_2.a) / den_1) + (P_2.d * exp(((-(u_32) * u_32) * 0.18))));
    float sl_2 = (((2.0 * P_2.a) * u_32) / ((den_1 * den_1) * P_2.w));
    s_3 = (((yc - y_11) / sqrt((1.0 + (sl_2 * sl_2)))) * 0.85);
    if ((P_2.R > 0.0)) {
        local_72 = (P_2.L > 0.0);
    } else {
        local_72 = false;
    }
    bool _e50 = local_72;
    if (_e50) {
        float _e57 = fd_bead((p_23 - vec3(0.0, (y0_1 - P_2.L), 0.0)), d_18);
        float ny = clamp(y_11, (-(P_2.L) + (0.6 * P_2.R)), (-0.3 * P_2.a));
        float _e76 = fw_ss((-(P_2.L) * 0.5), (-0.1 * P_2.a), ny);
        float wide_1 = (P_2.n * (1.0 + (2.0 * _e76)));
        float neck_1 = (length(vec2(rho_3, (y_11 - ny))) - wide_1);
        float _e86 = s_3;
        float _e90 = fd_smin(_e57, neck_1, (0.5 * P_2.R));
        float _e96 = fd_smin(_e86, _e90, (2.5 + (0.34 * P_2.a)));
        s_3 = _e96;
    } else {
        if ((P_2.top > 0.5)) {
            float ny_1 = clamp(y_11, -(P_2.top), 0.0);
            float _e104 = s_3;
            float _e111 = fd_smin(_e104, (length(vec2(rho_3, (y_11 - ny_1))) - P_2.n), 4.0);
            s_3 = _e111;
        }
    }
    float _e112 = s_3;
    return _e112;
}

vec3 fb_normal(vec3 p_24, float y0_2, FbPool P_3, FdDrop d_19) {
    float _e9 = fb_sdf((p_24 + vec3(0.25, -(0.25), -(0.25))), y0_2, P_3, d_19);
    float _e14 = fb_sdf((p_24 + vec3(-(0.25), -(0.25), 0.25)), y0_2, P_3, d_19);
    float _e19 = fb_sdf((p_24 + vec3(-(0.25), 0.25, -(0.25))), y0_2, P_3, d_19);
    float _e22 = fb_sdf((p_24 + vec3(0.25, 0.25, 0.25)), y0_2, P_3, d_19);
    return normalize(vec3((((_e9 - _e14) - _e19) + _e22), (((-(_e9) - _e14) + _e19) + _e22), (((-(_e9) + _e14) - _e19) + _e22)));
}

vec3 fb_chrome(vec3 v_19, vec3 S_5, vec3 n_4, vec3 gq, float seen_1) {
    vec3 c_19 = vec3(0.0);
    float there = 0.0;
    bool local_73 = false;
    vec3 _e6 = fd_chrome(v_19, S_5, n_4, gq, 0.0);
    c_19 = _e6;
    vec3 r_20 = reflect(v_19, n_4);
    vec3 _e9 = c_19;
    vec3 _e16 = fd_round(vec3(r_20.x, (r_20.z * 0.42), r_20.y));
    float _e27 = fd_ss(-0.1, 0.2, r_20.y);
    c_19 = mix(_e9, ((_e16 * 1.6) + vec3(0.05, 0.055, 0.06)), _e27);
    vec3 side_1 = (vec3((r_20.x * 3.2), (0.3 + (0.5 * abs(r_20.y))), (r_20.z * 3.2)) + (0.65 * v_19));
    vec3 _e48 = project_rel((normalize(side_1) * 600.0));
    float _e62 = fd_ss(0.0, 0.14, min(min(_e48.x, (1.0 - _e48.x)), min(_e48.y, (1.0 - _e48.y))));
    there = (seen_1 * ((_e48.z > 0.0) ? _e62 : 0.0));
    float _e70 = there;
    if ((_e70 > 0.0)) {
        float _e76 = depth_at(_e48.xy);
        bool _e77 = is_sky(_e76);
        local_73 = _e77;
    } else {
        local_73 = false;
    }
    bool _e79 = local_73;
    if (_e79) {
        there = 0.0;
    }
    float _e81 = there;
    if ((_e81 > 0.0)) {
        vec3 _e85 = fd_sample(_e48.xy);
        vec3 _e86 = c_19;
        float _e87 = luminance(_e85);
        vec3 _e95 = c_19;
        float _e99 = there;
        c_19 = mix(_e86, (((_e85 * (0.32 + (1.5 * _e87))) * 1.15) + (_e95 * 0.25)), (0.85 * _e99));
    }
    float k1_ = max(dot(r_20, vec3(0.5874633, -0.72845453, 0.352478)), 0.0);
    float k2_ = max(dot(r_20, vec3(-0.7210367, -0.5150262, -0.4635236)), 0.0);
    float _e122 = _group_0_binding_4_fs.sun.y;
    float _e123 = fd_ss(-0.2, 0.1, _e122);
    float day_2 = (0.14 + (0.86 * _e123));
    vec3 _e128 = c_19;
    c_19 = (_e128 + (((vec3(1.0, 0.98, 0.95) * ((0.95 * pow(k1_, 150.0)) + (0.1 * pow(k1_, 6.0)))) + (vec3(0.75, 0.85, 1.05) * ((0.75 * pow(k2_, 110.0)) + (0.08 * pow(k2_, 5.0))))) * day_2));
    vec3 _e160 = c_19;
    return _e160;
}

vec2 fb_creep(vec2 q_6, float rho, float rd_6, float t_29, vec2 S_6) {
    float th_3 = atan(q_6.y, q_6.x);
    float fa_2 = (0.5 + (0.5 * sin((((th_3 * 3.0) + 1.0) + (0.8 * sin(((th_3 * 2.0) + 0.5)))))));
    float fb = (0.5 + (0.5 * sin((((th_3 * 7.0) - 0.7) + (1.1 * sin((th_3 * 3.0)))))));
    float fc_2 = (0.5 + (0.5 * sin((((th_3 * 17.0) + 2.0) + (1.3 * sin((th_3 * 5.0)))))));
    float runs = (((0.22 + ((0.6 * fa_2) * fa_2)) + (((0.5 * fb) * fb) * fb)) + ((((0.35 * fc_2) * fc_2) * fc_2) * fc_2));
    float _e74 = fb_late((q_6 / vec2(rho)), S_6);
    float when = (FB_MELT + (1.3 * _e74));
    float _e80 = fbm((q_6 * 0.021));
    float n1_2 = (_e80 - 0.5);
    float _e88 = fbm(((q_6 * 0.083) + vec2(9.0)));
    float n2_2 = (_e88 - 0.5);
    float _e93 = fw_ss(41.07, 41.55, t_29);
    float back_1 = (1.0 - _e93);
    float out_2 = (rho - rd_6);
    float _e99 = fw_ss(when, (when + 3.4), t_29);
    float _e112 = fw_ss(0.0, 0.3, _e99);
    float _e122 = fw_ss(0.05, 0.6, _e99);
    float _e128 = fw_ss(0.0, 90.0, out_2);
    float f_15 = (((((((150.0 * runs) * _e99) * back_1) - out_2) + (((70.0 * n1_2) + (34.0 * n2_2)) * _e112)) - (40.0 * (1.0 - back_1))) + (((90.0 * _e122) * back_1) * (1.0 - _e128)));
    float _e138 = fw_ss(0.0, 0.3, _e99);
    float _e144 = fw_ss(41.45, 41.95, t_29);
    float wet = ((((((150.0 * runs) * _e99) + (40.0 * _e138)) * (1.0 - _e144)) - out_2) + (60.0 * n1_2));
    return vec2(f_15, wet);
}

vec3 fb_on_land(vec3 colIn_9, vec3 v_20, vec2 q_7, float rho_1, float far_8, float rd_7, float t_30, vec2 S_7, vec3 gq_1, FwBend g_11, vec3 at_4) {
    vec3 col_7 = vec3(0.0);
    bool local_74 = false;
    col_7 = colIn_9;
    float _e15 = _group_0_binding_4_fs.view_params.w;
    float _e19 = _group_0_binding_4_fs.resolution.y;
    float px_6 = (_e15 / _e19);
    vec2 _e21 = fb_creep(q_7, rho_1, rd_7, t_30, S_7);
    if ((_e21.y < -40.0)) {
        local_74 = (_e21.x < -90.0);
    } else {
        local_74 = false;
    }
    bool _e31 = local_74;
    if (_e31) {
        vec3 _e32 = col_7;
        return _e32;
    }
    vec3 _e33 = col_7;
    float _e34 = luminance(_e33);
    vec2 rh_2 = (q_7 / vec2(rho_1));
    vec3 _e38 = fb_flow(q_7, t_30, (px_6 * far_8));
    float f_16 = (_e21.x + (64.0 * (0.22 - _e34)));
    float _e53 = fw_ss(-40.0, 6.0, (_e21.y + (40.0 * (0.22 - _e34))));
    if ((_e53 > 0.0)) {
        vec3 _e67 = fd_returned(normalize(vec3((-(_e38.y) * 0.6), -1.0, (-(_e38.z) * 0.6))), g_11, at_4);
        vec3 n_10 = normalize(_e67);
        vec3 _e69 = col_7;
        vec3 _e77 = fb_chrome(v_20, (v_20 * far_8), n_10, gq_1, 1.0);
        col_7 = ((_e69 * (1.0 - (0.4 * _e53))) + ((_e77 * 0.2) * _e53));
    }
    float _e91 = fbm(((rh_2 * 30.0) + vec2((rho_1 * 0.0045), (-(rho_1) * 0.0031))));
    float run = (_e91 - 0.5);
    float _e103 = fbm(((rh_2 * 83.0) + vec2((-(rho_1) * 0.006), (rho_1 * 0.0042))));
    float run2_ = (_e103 - 0.5);
    float _e114 = fbm((((q_7 * 0.047) + (rh_2 * 3.0)) + vec2(5.0)));
    float smear = (_e114 - 0.5);
    float _e127 = fw_ss(30.0, 130.0, f_16);
    float f2_ = ((f_16 + ((((170.0 * run) + (70.0 * run2_)) + (60.0 * smear)) * (1.0 - _e127))) - 16.0);
    float _e136 = fw_ss(0.0, 26.0, f2_);
    float _e139 = fw_ss(14.0, 90.0, f_16);
    vec2 gr = ((_e38.yz * (2.2 - (1.4 * _e139))) + (((rh_2 * 0.6) * (1.0 - _e139)) * sin(((f_16 * 0.17) + (0.03 * (q_7.x - q_7.y))))));
    if ((_e136 > 0.0)) {
        vec3 _e171 = fd_returned(normalize(vec3(-(gr.x), -1.0, -(gr.y))), g_11, at_4);
        vec3 n_11 = normalize(_e171);
        vec3 _e175 = fb_chrome(v_20, (v_20 * far_8), n_11, gq_1, 1.0);
        vec3 _e176 = col_7;
        vec3 _e177 = col_7;
        vec3 _e180 = col_7;
        col_7 = mix(_e176, mix(((_e177 * 0.75) + (_e175 * (vec3(0.22) + (1.1 * _e180)))), _e175, _e139), _e136);
    }
    vec3 _e190 = col_7;
    return _e190;
}

vec3 fb_boil(vec3 colIn_10, vec3 v_21, float far_9, float t_31, vec3 mq_1, vec3 gq_2, FwBend g_12, vec3 at_5) {
    vec3 col_8 = vec3(0.0);
    bool local_75 = false;
    bool local_76 = false;
    bool local_77 = false;
    bool local_78 = false;
    float edge_2 = 0.0;
    float soft = 0.0;
    vec3 se = vec3(0.0);
    bool local_79 = false;
    bool local_80 = false;
    bool local_81 = false;
    float s_4 = 0.0;
    float best_2 = 1000000000.0;
    float sb_1 = 0.0;
    bool hit_2 = false;
    int i_29 = 0;
    bool local_82 = false;
    bool local_83 = false;
    bool local_84 = false;
    float s_5 = 0.0;
    float best_3 = 1000000000.0;
    float sb_2 = 0.0;
    int i_30 = 0;
    bool local_85 = false;
    col_8 = colIn_10;
    vec3 _e15 = fd_unturn((mq_1 + vec3(0.0, 1.62, 0.0)), g_12, at_5, true);
    vec3 _e17 = fd_unturn(v_21, g_12, at_5, false);
    vec3 _e20 = fw_roll(g_12.edge, 0.0, g_12);
    vec2 rim_1 = _e20.xy;
    float rd_8 = rim_1.x;
    float y0_3 = (rim_1.y + FB_UP);
    float _e29 = _group_0_binding_4_fs.view_params.w;
    float _e33 = _group_0_binding_4_fs.resolution.y;
    float px_7 = (_e29 / _e33);
    float _e36 = fb_R(g_12.d);
    vec2 _e37 = fb_source(g_12);
    if ((far_9 < 1000000.0)) {
        vec3 P_8 = (_e15 + (_e17 * far_9));
        float rho_4 = length(P_8.xz);
        if ((rho_4 > (0.7 * rd_8))) {
            local_75 = (rho_4 < (rd_8 + 300.0));
        } else {
            local_75 = false;
        }
        bool _e53 = local_75;
        if (_e53) {
            local_76 = (P_8.y > (y0_3 - 320.0));
        } else {
            local_76 = false;
        }
        bool _e61 = local_76;
        if (_e61) {
            vec3 _e62 = col_8;
            vec3 _e64 = fb_on_land(_e62, v_21, P_8.xz, rho_4, far_9, rd_8, t_31, _e37, gq_2, g_12, at_5);
            col_8 = _e64;
        }
    }
    if ((_e17.y > 0.05)) {
        float s_23 = ((y0_3 - _e15.y) / _e17.y);
        vec2 q_22 = (_e15.xz + (_e17.xz * s_23));
        float r_21 = length(q_22);
        if ((s_23 > 0.0)) {
            local_77 = (s_23 < (far_9 + 8.0));
        } else {
            local_77 = false;
        }
        bool _e85 = local_77;
        if (_e85) {
            local_78 = (r_21 < (rd_8 * FB_FIT));
        } else {
            local_78 = false;
        }
        bool _e92 = local_78;
        if (_e92) {
            float ps_1 = (px_7 * s_23);
            float th_4 = atan(q_22.y, q_22.x);
            vec2 wn0p = ((q_22 * 0.0135) + vec2(4.0, 1.0));
            float wn0_ = ((0.3 * sin((wn0p.x + (1.4 * sin(((wn0p.y * 0.9) + 1.0)))))) + (0.2 * sin(((wn0p.y * 1.7) - (1.2 * sin(((wn0p.x * 1.3) + 2.0)))))));
            float _e138 = fb_ramp(34.5, 36.0, t_31);
            vec2 wp = ((q_22 * 0.041) + vec2(((0.35 * t_31) + (0.5 * _e138)), (-0.27 * t_31)));
            float wn1_ = ((0.3 * sin((wp.x + (1.6 * sin((wp.y * 1.3)))))) + (0.2 * sin(((wp.y * 1.9) - (1.3 * sin(((wp.x * 1.5) + 1.0)))))));
            FbMetal _e173 = fb_metal(q_22, t_31, _e37, rd_8);
            float _e176 = fw_ss(34.2, 35.8, t_31);
            float _e179 = fw_ss(FB_SEAL, 37.149998, t_31);
            float wr = (_e176 * (1.0 - _e179));
            edge_2 = ((-(_e173.d) + (44.0 * wn0_)) + ((24.0 + (30.0 * wr)) * wn1_));
            float _e199 = fb_late((q_22 / vec2(max(r_21, 1.0))), _e37);
            float _e200 = edge_2;
            float _e209 = fw_ss((FB_MELT + (1.1 * _e199)), (33.6 + (1.5 * _e199)), t_31);
            edge_2 = (_e200 - (80.0 * (1.0 - _e209)));
            soft = max(ps_1, 3.0);
            float _e223 = fw_ss(33.4, 35.2, t_31);
            float _e226 = fw_ss(36.8, 37.5, t_31);
            float bu = (_e223 * (1.0 - _e226));
            float _e232 = fw_ss(34.8, 36.1, t_31);
            float wide_2 = (130.0 + (190.0 * _e232));
            float _e265 = fw_ss(-0.35, 0.75, (sin((((q_22.x * 0.0127) + (0.2 * t_31)) + (2.0 * sin((q_22.y * 0.0091))))) + (0.7 * sin((((q_22.y * 0.0173) - (0.15 * t_31)) + 1.0)))));
            float _e268 = edge_2;
            float _e269 = fw_ss(-90.0, -20.0, _e268);
            float _e273 = edge_2;
            float _e274 = fw_ss((0.5 * wide_2), wide_2, _e273);
            float am = (((bu * _e269) * (1.0 - _e274)) * (0.5 + (0.5 * _e265)));
            if ((am > 0.002)) {
                float _e287 = fw_ss(34.5, 35.9, t_31);
                float _e293 = edge_2;
                vec3 _e294 = fb_seethe(q_22, t_31, (am * (0.55 + (0.75 * _e287))), _e293);
                se = _e294;
                float _e295 = edge_2;
                float _e297 = se.x;
                float _e302 = edge_2;
                float _e303 = fw_ss(150.0, 40.0, _e302);
                edge_2 = (_e295 + ((2.0 * _e297) * _e303));
            }
            if ((t_31 > FW_LETGO)) {
                float _e308 = fb_opened(t_31, rd_8);
                float open = (_e308 * ((1.0 + (0.055 * sin((((th_4 * 2.0) + 1.0) + (1.3 * sin(((th_4 * 3.0) - (t_31 * 2.0)))))))) + (0.03 * sin((((th_4 * 5.0) - 0.7) + (0.9 * sin(((th_4 * 2.0) + t_31))))))));
                float _e350 = fbm(((q_22 * 0.031) + vec2((t_31 * 0.6), 2.0)));
                float rag = (_e350 - 0.5);
                float _e358 = fbm(((q_22 * 0.16) + vec2(7.0)));
                float grain = (_e358 - 0.5);
                float _e361 = edge_2;
                edge_2 = min(_e361, ((((r_21 - open) + (110.0 * wn0_)) + (90.0 * rag)) + (34.0 * grain)));
                soft = max(ps_1, 7.0);
            }
            float _e375 = edge_2;
            float _e376 = soft;
            float cov_1 = clamp(((_e375 / _e376) + 0.5), 0.0, 1.0);
            if ((cov_1 > 0.0)) {
                vec3 _e383 = fb_flow(q_22, t_31, ps_1);
                float _e384 = edge_2;
                float m_7 = max(_e384, 0.0);
                float ex_2 = exp((-(m_7) / FB_EDGE));
                vec2 _e404 = fb_bubbles(q_22, t_31, _e37, rd_8);
                vec3 _e406 = se;
                vec2 gr_1 = ((((_e173.g * (-1.2631578 * ex_2)) + ((_e383.yz * (1.0 - (0.75 * ex_2))) * 0.8)) + _e404) + _e406.yz);
                vec3 _e416 = fd_returned(normalize(vec3(-(gr_1.x), -1.0, -(gr_1.y))), g_12, at_5);
                vec3 n_12 = normalize(_e416);
                vec3 _e418 = col_8;
                vec3 _e422 = fb_chrome(v_21, (v_21 * s_23), n_12, gq_2, (1.0 - ex_2));
                col_8 = mix(_e418, _e422, cov_1);
            }
        }
    }
    if ((t_31 > 36.75)) {
        local_79 = (t_31 < 40.949997);
    } else {
        local_79 = false;
    }
    bool _e431 = local_79;
    if (_e431) {
        local_80 = (_e17.y > 0.05);
    } else {
        local_80 = false;
    }
    bool _e438 = local_80;
    if (_e438) {
        FbPool _e439 = fb_pool(t_31, _e36);
        float _e444 = fb_wobble(0.0);
        float _e447 = fw_ss(37.89, FB_PIN, t_31);
        FdDrop _e450 = fb_drop_at(vec2(0.0), _e439.R, mix(1.0, _e444, _e447));
        float bot = -(((max(_e439.L, _e439.top) + (1.5 * _e439.R)) + 4.0));
        float a_50 = (((y0_3 + bot) - _e15.y) / _e17.y);
        float b_25 = (((y0_3 + 3.0) - _e15.y) / _e17.y);
        float bound = max((3.0 * _e439.w), (2.6 * _e439.R));
        vec2 s0_5 = (_e15.xz + (_e17.xz * a_50));
        vec2 s1_5 = (_e15.xz + (_e17.xz * b_25));
        vec2 sd = (s1_5 - s0_5);
        vec2 cl_1 = (s0_5 + (sd * clamp((-(dot(s0_5, sd)) / max(dot(sd, sd), 0.0001)), 0.0, 1.0)));
        if ((dot(cl_1, cl_1) < (bound * bound))) {
            local_81 = (a_50 > 0.0);
        } else {
            local_81 = false;
        }
        bool _e507 = local_81;
        if (_e507) {
            s_4 = a_50;
            float _e511 = s_4;
            sb_1 = _e511;
            bool loop_init_22 = true;
            while(true) {
                if (!loop_init_22) {
                    int _e544 = i_29;
                    i_29 = (_e544 + 1);
                }
                loop_init_22 = false;
                int _e517 = i_29;
                if ((_e517 < 44)) {
                } else {
                    break;
                }
                {
                    float _e520 = s_4;
                    float _e523 = fb_sdf((_e15 + (_e17 * _e520)), y0_3, _e439, _e450);
                    float _e524 = s_4;
                    float rel_1 = (_e523 / (px_7 * _e524));
                    float _e527 = best_2;
                    if ((rel_1 < _e527)) {
                        best_2 = rel_1;
                        float _e529 = s_4;
                        sb_1 = _e529;
                    }
                    if ((rel_1 < 0.15)) {
                        hit_2 = true;
                        float _e533 = s_4;
                        sb_1 = (_e533 + _e523);
                        break;
                    }
                    float _e535 = s_4;
                    float _e538 = s_4;
                    s_4 = (_e535 + max(_e523, ((0.15 * px_7) * _e538)));
                    float _e542 = s_4;
                    if ((_e542 > b_25)) {
                        break;
                    }
                }
            }
            float _e547 = best_2;
            float cov_2 = clamp((1.0 - _e547), 0.0, 1.0);
            if ((cov_2 > 0.0)) {
                float _e555 = sb_1;
                local_82 = (_e555 < far_9);
            } else {
                local_82 = false;
            }
            bool _e558 = local_82;
            if (_e558) {
                float _e559 = sb_1;
                vec3 q_23 = (_e15 + (_e17 * _e559));
                vec3 _e562 = fb_normal(q_23, y0_3, _e439, _e450);
                float _e564 = sb_1;
                vec3 _e566 = fb_flow(q_23.xz, t_31, (px_7 * _e564));
                float _e571 = fw_ss(-12.0, -2.0, (q_23.y - y0_3));
                vec3 _e581 = fd_returned(normalize((_e562 - ((vec3(_e566.y, 0.0, _e566.z) * 0.8) * _e571))), g_12, at_5);
                vec3 n_13 = normalize(_e581);
                vec3 _e583 = col_8;
                float _e584 = sb_1;
                vec3 _e587 = fb_chrome(v_21, (v_21 * _e584), n_13, gq_2, 1.0);
                float _e592 = fw_ss(-0.4, -3.5, (q_23.y - y0_3));
                col_8 = mix(_e583, _e587, (cov_2 * _e592));
            }
        }
    }
    if ((t_31 >= FB_PIN)) {
        local_83 = (t_31 < 40.16);
    } else {
        local_83 = false;
    }
    bool _e602 = local_83;
    if (_e602) {
        float x_31 = (t_31 - FB_PIN);
        float _e605 = fb_wobble(x_31);
        FdDrop _e622 = fb_drop_at(((vec2(sin(((x_31 * 4.3) + 0.4)), cos((x_31 * 3.1))) * 0.04) * exp((-(x_31) / 1.1))), _e36, _e605);
        float _e623 = fb_fall(x_31, y0_3, _e36);
        float cy_1 = (y0_3 - _e623);
        float off_3 = clamp((FD_BEAT - t_31), 0.0, 1.0);
        vec3 c_37 = vec3(((1.6 * sin(((x_31 * 1.9) + 0.5))) * off_3), cy_1, ((1.1 * sin(((x_31 * 1.4) + 2.1))) * off_3));
        vec3 bc_2 = ((c_37 + vec3(0.0, (0.36 * _e36), 0.0)) - _e15);
        float rb_1 = ((1.9 * _e36) * max(_e605, (1.0 / sqrt(_e605))));
        float bcd_1 = dot(bc_2, _e17);
        float miss_1 = length((bc_2 - (_e17 * bcd_1)));
        if ((bcd_1 > 0.0)) {
            float ang_9 = (miss_1 / bcd_1);
            float _e671 = fw_ss(0.05, 0.012, (_e36 / bcd_1));
            vec3 _e672 = col_8;
            col_8 = (_e672 + (vec3(0.92, 0.96, 1.05) * (((exp((-(ang_9) / (0.0016 + (((0.25 * _e36) / bcd_1) * (1.0 - _e671))))) * 0.5) * (0.35 + (0.65 * _e671))) + (exp((-(ang_9) / 0.014)) * 0.07))));
        }
        if ((miss_1 < rb_1)) {
            local_84 = (bcd_1 > 0.0);
        } else {
            local_84 = false;
        }
        bool _e710 = local_84;
        if (_e710) {
            s_5 = max((bcd_1 - rb_1), 0.05);
            float _e717 = s_5;
            sb_2 = _e717;
            bool loop_init_23 = true;
            while(true) {
                if (!loop_init_23) {
                    int _e756 = i_30;
                    i_30 = (_e756 + 1);
                }
                loop_init_23 = false;
                int _e721 = i_30;
                if ((_e721 < 40)) {
                } else {
                    break;
                }
                {
                    float _e724 = s_5;
                    float _e728 = fd_bead(((_e15 + (_e17 * _e724)) - c_37), _e622);
                    float _e729 = s_5;
                    float rel_2 = (_e728 / (px_7 * _e729));
                    float _e732 = best_3;
                    if ((rel_2 < _e732)) {
                        best_3 = rel_2;
                        float _e734 = s_5;
                        sb_2 = _e734;
                    }
                    if ((rel_2 < 0.1)) {
                        float _e737 = s_5;
                        float _e739 = s_5;
                        float _e744 = fd_bead(((_e15 + (_e17 * (_e739 + _e728))) - c_37), _e622);
                        sb_2 = ((_e737 + _e728) + _e744);
                        break;
                    }
                    float _e746 = s_5;
                    float _e749 = s_5;
                    s_5 = (_e746 + max(_e728, ((0.15 * px_7) * _e749)));
                    float _e753 = s_5;
                    if ((_e753 > (bcd_1 + rb_1))) {
                        break;
                    }
                }
            }
            float _e759 = best_3;
            float cov_3 = clamp((1.0 - _e759), 0.0, 1.0);
            if ((cov_3 > 0.0)) {
                float _e767 = sb_2;
                local_85 = (_e767 < (far_9 + 0.4));
            } else {
                local_85 = false;
            }
            bool _e772 = local_85;
            if (_e772) {
                float _e773 = sb_2;
                vec3 _e777 = fd_bead_n(((_e15 + (_e17 * _e773)) - c_37), _e622);
                vec3 _e778 = fd_returned(_e777, g_12, at_5);
                vec3 n_14 = normalize(_e778);
                vec3 _e780 = col_8;
                float _e781 = sb_2;
                vec3 _e784 = fb_chrome(v_21, (v_21 * _e781), n_14, gq_2, 1.0);
                col_8 = mix(_e780, _e784, cov_3);
            }
        }
    }
    vec3 _e786 = col_8;
    return _e786;
}

vec3 fb_hit(vec3 colIn_11, vec3 v_22, float far_10, vec3 off, bool sky0_, float t_32, vec3 mq_2, vec3 gq_3, FwBend g_13, vec3 at_6) {
    vec3 col_9 = vec3(0.0);
    bool local_86 = false;
    bool local_87 = false;
    int i_31 = 0;
    bool local_88 = false;
    col_9 = colIn_11;
    float a_51 = (t_32 - FD_BEAT);
    float _e14 = fb_R(g_13.d);
    vec3 _e21 = fd_unturn((mq_2 + vec3(0.0, 1.62, 0.0)), g_13, at_6, true);
    vec3 _e23 = fd_unturn(v_22, g_13, at_6, false);
    if ((a_51 < 0.0)) {
        if (!(sky0_)) {
            vec3 P_9 = (_e21 + (_e23 * far_10));
            float hh = (-(a_51) * (140.0 + (200.0 * -(a_51))));
            float sr = (_e14 * (1.5 + (0.05 * hh)));
            vec3 _e41 = col_9;
            float _e60 = fd_ss(420.0, 30.0, hh);
            col_9 = (_e41 * (1.0 - (((exp((-(dot(P_9.xz, P_9.xz)) / (sr * sr))) * 0.6) * exp((-(abs(P_9.y)) / 12.0))) * _e60)));
        }
        vec3 _e65 = col_9;
        return _e65;
    }
    if (!(sky0_)) {
        vec3 P_10 = (_e21 + (_e23 * far_10));
        float r_22 = length(P_10.xz);
        if ((abs(P_10.y) < 26.0)) {
            local_86 = (r_22 < 90.0);
        } else {
            local_86 = false;
        }
        bool _e80 = local_86;
        if (_e80) {
            float front_2 = ((_e14 * 0.6) + (46.0 * (1.0 - exp((-(a_51) / 0.2)))));
            float x_32 = ((r_22 - front_2) / (1.0 + (2.4 * a_51)));
            float fade_3 = exp((-(a_51) / 0.3));
            vec3 _e102 = col_9;
            col_9 = (_e102 + ((((vec3(0.85, 0.92, 1.05) * exp((-(x_32) * x_32))) * fade_3) * 0.75) * clamp((a_51 / 0.02), 0.0, 1.0)));
            float wet_1 = ((_e14 * (0.4 + (1.5 * (1.0 - exp((-(a_51) / 0.09)))))) * ((1.0 + (0.12 * sin(((atan(P_10.z, P_10.x) * 5.0) + 1.0)))) + (0.08 * sin((atan(P_10.z, P_10.x) * 11.0)))));
            float _e154 = fw_ss(0.5, 1.0, a_51);
            float dry = (wet_1 * _e154);
            float edge_5 = min((wet_1 - r_22), (r_22 - dry));
            float cov_4 = clamp(((edge_5 / (0.0016 * far_10)) + 0.5), 0.0, 1.0);
            if ((cov_4 > 0.0)) {
                float _e169 = fw_ss(0.0, 2.0, edge_5);
                float _e178 = fw_ss(2.5, 0.0, min(edge_5, 2.5));
                float nr = (((0.5 * _e169) * 0.0) + ((0.8 * _e178) * sign(((wet_1 - r_22) - (r_22 - dry)))));
                vec2 rh_3 = (P_10.xz / vec2(max(r_22, 0.01)));
                vec3 _e231 = fd_returned(normalize(vec3(((rh_3.x * nr) + (((0.25 * sin(((r_22 * 1.6) - (a_51 * 26.0)))) * exp((-(a_51) / 0.25))) * rh_3.x)), 1.0, ((rh_3.y * nr) + (((0.25 * sin(((r_22 * 1.6) - (a_51 * 26.0)))) * exp((-(a_51) / 0.25))) * rh_3.y)))), g_13, at_6);
                vec3 n_15 = normalize(_e231);
                vec3 _e233 = col_9;
                vec3 _e236 = fd_chrome(v_22, (v_22 * far_10), n_15, gq_3, 0.8);
                col_9 = mix(_e233, _e236, cov_4);
            }
        }
    }
    if ((a_51 < 0.95)) {
        float _e243 = _group_0_binding_4_fs.view_params.w;
        float _e247 = _group_0_binding_4_fs.resolution.y;
        float px_8 = (_e243 / _e247);
        vec3 bc_3 = -(_e21);
        float bcd_2 = dot(bc_3, _e23);
        if ((length((bc_3 - (_e23 * bcd_2))) < 90.0)) {
            local_87 = (bcd_2 > 0.0);
        } else {
            local_87 = false;
        }
        bool _e261 = local_87;
        if (_e261) {
            bool loop_init_24 = true;
            while(true) {
                if (!loop_init_24) {
                    int _e371 = i_31;
                    i_31 = (_e371 + 1);
                }
                loop_init_24 = false;
                int _e264 = i_31;
                if ((_e264 < FB_SPLASH)) {
                } else {
                    break;
                }
                {
                    int _e267 = i_31;
                    float _e271 = hash21_(vec2(float(_e267), 3.0));
                    float h2_3 = fract((_e271 * 19.3));
                    int _e275 = i_31;
                    float an_2 = (((float(_e275) + (0.8 * _e271)) * 6.2831855) / 14.0);
                    float vo = (16.0 + (26.0 * h2_3));
                    float vu = (30.0 + (34.0 * fract((_e271 * 7.1))));
                    float life_1 = (a_51 - (0.03 * _e271));
                    if ((life_1 <= 0.0)) {
                        continue;
                    }
                    float y_12 = ((vu * life_1) - ((62.0 * life_1) * life_1));
                    if ((y_12 < -1.0)) {
                        continue;
                    }
                    vec3 c_38 = vec3((cos(an_2) * ((_e14 * 0.5) + (vo * life_1))), y_12, (sin(an_2) * ((_e14 * 0.5) + (vo * life_1))));
                    float rb_2 = ((((0.35 + (0.5 * _e271)) * 0.2) * _e14) * (1.0 - (0.3 * life_1)));
                    vec3 oc = (c_38 - _e21);
                    float b_26 = dot(oc, _e23);
                    float miss_2 = length((oc - (_e23 * b_26)));
                    float cov_5 = clamp((((rb_2 - miss_2) / (px_8 * b_26)) + 0.5), 0.0, 1.0);
                    if ((cov_5 > 0.0)) {
                        local_88 = ((b_26 - rb_2) < (far_10 + 1.0));
                    } else {
                        local_88 = false;
                    }
                    bool _e352 = local_88;
                    if (_e352) {
                        float z_1 = sqrt(max(((rb_2 * rb_2) - (miss_2 * miss_2)), 0.0));
                        vec3 _e363 = fd_returned(normalize(((_e23 * (b_26 - z_1)) - oc)), g_13, at_6);
                        vec3 n_16 = normalize(_e363);
                        vec3 _e365 = col_9;
                        vec3 _e369 = fd_chrome(v_22, (v_22 * (b_26 - z_1)), n_16, gq_3, 0.8);
                        col_9 = mix(_e365, _e369, cov_5);
                    }
                }
            }
        }
    }
    vec3 _e374 = col_9;
    return _e374;
}

float fd_tau(float t_33) {
    float _e1 = fw_tau(t_33);
    return _e1;
}

float fd_radius(float d_20, float y_5) {
    return max(max((d_20 * 1.3), 170.0), (y_5 * 1.15));
}

float fd_rim(float d_21) {
    return max(620.0, (d_21 + 480.0));
}

vec3 fd_seat(float d_22, float mh_3) {
    float _e2 = fd_radius(d_22, mh_3);
    float _e3 = fd_rim(d_22);
    float r0_5 = ((max(FD_LEN, d_22) + 170.0) * FD_TUBE_R0_);
    float rc_2 = mix(700.0, _e2, FD_TUBE_W);
    float fm_2 = mix(3.2, FD_PI, FD_TUBE_W);
    float u_33 = (d_22 - r0_5);
    if ((u_33 <= 0.0)) {
        return vec3(d_22, mh_3, 0.0);
    }
    float e_17 = (u_33 / (rc_2 * fm_2));
    float x_33 = (e_17 * 1.5707963);
    float ex_3 = exp(-(e_17));
    float f_17 = min((fm_2 * mix((1.0 - ex_3), (0.63662 * atan(x_33)), FD_TUBE_W)), 3.3);
    float _e41 = fd_ss((_e3 * 0.8), _e3, d_22);
    float lip_2 = (20.1722 * pow(_e41, 2.0));
    float yy_2 = ((mh_3 * mix(ex_3, (1.0 / (1.0 + (x_33 * x_33))), FD_TUBE_W)) - lip_2);
    float s_24 = sin(f_17);
    float c_39 = cos(f_17);
    return vec3((r0_5 + ((rc_2 - yy_2) * s_24)), ((rc_2 * (1.0 - c_39)) + (yy_2 * c_39)), f_17);
}

vec2 fd_turned(float du_1, float dy_1, vec3 at_7, float d_23, float mh_4) {
    float c_40 = cos(at_7.z);
    float s_25 = sin(at_7.z);
    return vec2(((d_23 + (du_1 * c_40)) + (dy_1 * s_25)), (((-(du_1) * s_25) + (dy_1 * c_40)) + mh_4));
}

void main() {
    StageIn in_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    vec3 col = vec3(0.0);
    bool local = false;
    vec3 near = vec3(0.0);
    float found = 0.0;
    int i_1 = 0;
    int j = 0;
    vec4 land = vec4(0.0);
    bool local_1 = false;
    bool local_2 = false;
    bool local_3 = false;
    float lit = 0.0;
    bool local_4 = false;
    bool local_5 = false;
    bool local_6 = false;
    bool local_7 = false;
    bool local_8 = false;
    int i_2 = 0;
    bool local_9 = false;
    bool local_10 = false;
    vec2 uv_7 = in_.uv;
    float _e2 = now();
    vec4 _e5 = _group_0_binding_4_fs.camera_position;
    vec3 cam_1 = _e5.xyz;
    vec3 _e7 = target_pos();
    vec4 _e10 = _group_0_binding_4_fs.resolution;
    vec2 res = _e10.xy;
    float aspect_2 = (res.x / res.y);
    vec4 _e18 = _group_0_binding_4_fs.mod_params[3];
    vec3 me = _e18.xyz;
    float dist_2 = length((me.xz - _e7.xz));
    vec3 _e25 = camera_rest();
    vec3 gq_4 = ((_e7 - cam_1) - _e25);
    float _e27 = depth_at(uv_7);
    bool _e28 = is_sky(_e27);
    vec3 _e31 = world_offset(uv_7, (_e28 ? 0.5 : _e27));
    vec3 _e33 = world_offset(uv_7, RAY_DEPTH);
    vec3 v_24 = normalize((_e28 ? _e33 : _e31));
    float far_11 = (_e28 ? 10000000.0 : length(_e31));
    float mh_5 = (me.y - _e7.y);
    vec2 te_1 = ((me.xz - _e7.xz) / vec2(max(dist_2, 0.001)));
    vec3 _e49 = fd_seat(dist_2, mh_5);
    vec2 _e54 = fd_turned(-(_e49.x), -(_e49.y), _e49, dist_2, mh_5);
    vec3 _e67 = project_rel(((_e7 - me) + vec3((te_1.x * _e54.x), (_e54.y - 1.62), (te_1.y * _e54.x))));
    vec3 _e68 = fd_sample(uv_7);
    col = _e68;
    if (_e28) {
        local = (_e2 > 18.5);
    } else {
        local = false;
    }
    bool _e75 = local;
    if (_e75) {
        float _e76 = fd_tau(_e2);
        float _e79 = fd_ss(22.0, 30.0, _e76);
        float _e83 = fd_ss(0.03, -0.015, v_24.y);
        float _e86 = fd_ss(FD_FOLD, 20.2, _e2);
        float _e90 = fd_ss(FD_SLAM4_, 48.9, _e2);
        float under = ((_e83 * _e86) * (1.0 - _e90));
        vec3 _e94 = col;
        vec3 _e95 = fd_stars(v_24);
        col = mix(_e94, _e95, max(_e79, under));
        if ((_e2 < FD_SLAM4_)) {
            float step_1 = (res.y / 1440.0);
            bool loop_init_25 = true;
            while(true) {
                if (!loop_init_25) {
                    int _e153 = i_1;
                    i_1 = (_e153 + 1);
                }
                loop_init_25 = false;
                int _e110 = i_1;
                if ((_e110 < 8)) {
                } else {
                    break;
                }
                {
                    int _e113 = i_1;
                    float ang_10 = ((float(_e113) * 0.7853982) + 0.3);
                    vec2 dir_10 = ((vec2(cos(ang_10), sin(ang_10)) * step_1) / res);
                    j = 0;
                    bool loop_init_26 = true;
                    while(true) {
                        if (!loop_init_26) {
                            int _e150 = j;
                            j = (_e150 + 1);
                        }
                        loop_init_26 = false;
                        int _e126 = j;
                        if ((_e126 < 3)) {
                        } else {
                            break;
                        }
                        {
                            int _e129 = j;
                            int _e130 = j;
                            vec2 uv2_1 = (uv_7 + (dir_10 * (22.0 + (44.0 * float((_e129 * (_e130 + 1)))))));
                            float _e141 = depth_at(uv2_1);
                            bool _e142 = is_sky(_e141);
                            if (!(_e142)) {
                                vec3 _e144 = near;
                                vec3 _e145 = fd_sample(uv2_1);
                                near = (_e144 + _e145);
                                float _e147 = found;
                                found = (_e147 + 1.0);
                                break;
                            }
                        }
                    }
                }
            }
            vec3 ax0_ = ((_e7 - me) + vec3((te_1.x * _e54.x), (_e54.y - 1.62), (te_1.y * _e54.x)));
            vec2 _e173 = fd_turned(-(_e49.x), (1000.0 - _e49.y), _e49, dist_2, mh_5);
            vec3 ax_2 = normalize(vec3((te_1.x * (_e173.x - _e54.x)), (_e173.y - _e54.y), (te_1.y * (_e173.x - _e54.x))));
            vec3 cr_1 = cross(v_24, ax_2);
            float miss_3 = (abs(dot(ax0_, cr_1)) / max(length(cr_1), 0.001));
            float _e198 = fd_ss(27.0, 29.0, _e76);
            float _e201 = fd_ss(1100.0, 800.0, miss_3);
            float hole = (_e198 * _e201);
            float _e203 = found;
            if ((_e203 > 5.5)) {
                vec3 _e206 = col;
                vec3 _e207 = near;
                float _e208 = found;
                float _e213 = found;
                float _e214 = fd_ss(5.5, 7.5, _e213);
                col = mix(_e206, (_e207 / vec3(_e208)), (_e214 * (1.0 - hole)));
            }
        }
    }
    if ((_e2 < FD_GONE)) {
        vec2 side_2 = normalize((vec2(-(gq_4.z), gq_4.x) + vec2(0.0, 0.0001)));
        FdDrop _e230 = fd_drop(_e2, dist_2, side_2);
        FdLight _e231 = fd_light();
        float _e234 = ign(in_.position.xy);
        if (!(_e28)) {
            vec3 P_11 = (_e31 - gq_4);
            land = vec4(clamp(P_11.y, -40.0, 40.0), 0.0, P_11.xz);
            float sr_1 = (_e230.R * (1.6 + (0.06 * _e230.h)));
            float _e273 = fd_ss(420.0, 60.0, _e230.h);
            float _e277 = fd_ss(FD_TOUCH, FD_MELD, _e2);
            float shadow = ((((exp((-(dot(P_11.xz, P_11.xz)) / (sr_1 * sr_1))) * 0.62) * exp((-(abs(P_11.y)) / 12.0))) * _e273) * (1.0 - _e277));
            vec3 _e281 = col;
            col = (_e281 * (1.0 - shadow));
            float lr = ((_e230.h * 0.8) + 6.0);
            float _e292 = fd_ss(2.7, FD_STOP, _e2);
            float fl_1 = ((_e292 * exp((-(max((_e2 - FD_STOP), 0.0)) / 0.16))) / (1.0 + (dot(P_11.xz, P_11.xz) / (lr * lr))));
            vec3 _e310 = col;
            vec3 _e311 = col;
            col = (_e310 + ((((_e311 * vec3(2.6, 1.15, 0.4)) * fl_1) * (14.0 / (lr + 20.0))) * exp((-(max((abs(P_11.y) - 6.0), 0.0)) / 16.0))));
        }
        vec2 way_3 = vec2(-(te_1.y), te_1.x);
        float _e342 = fd_arc((_e230.h - _e230.stop_h));
        vec3 C_7 = (gq_4 + vec3((way_3.x * _e342), _e230.h, (way_3.y * _e342)));
        if ((_e2 >= 5.92)) {
            local_1 = (_e2 < FD_MELD);
        } else {
            local_1 = false;
        }
        bool _e357 = local_1;
        if (_e357) {
            local_2 = !(_e28);
        } else {
            local_2 = false;
        }
        bool _e362 = local_2;
        if (_e362) {
            float _e366 = fd_bead((_e31 - C_7), _e230);
            local_3 = (_e366 < 0.0);
        } else {
            local_3 = false;
        }
        bool swallowed = local_3;
        vec3 under_1 = col;
        vec4 _e372 = land;
        vec3 _e373 = fd_droplet(under_1, _e2, v_24, gq_4, C_7, _e230, way_3, far_11, uv_7, aspect_2, _e372, _e231, _e234);
        col = _e373;
        lit = (!(_e28) ? 1.0 : 0.0);
        if (swallowed) {
            float _e381 = fd_ss(6.04, FD_MELD, _e2);
            vec4 _e383 = land;
            vec3 _e384 = fd_droplet(under_1, _e2, v_24, gq_4, C_7, _e230, way_3, 10000000.0, uv_7, aspect_2, _e383, _e231, _e234);
            vec3 _e385 = col;
            col = mix(_e384, _e385, _e381);
            lit = mix(0.12, 1.0, ((_e381 * _e381) * _e381));
        }
        vec3 _e392 = col;
        float _e394 = lit;
        vec3 _e395 = fd_glow(_e392, _e2, v_24, gq_4, (_e31 - gq_4), _e394, far_11, _e230);
        col = _e395;
    }
    if ((_e2 > FB_MELT)) {
        local_4 = (_e2 < 41.95);
    } else {
        local_4 = false;
    }
    bool _e403 = local_4;
    if (_e403) {
        float _e404 = fd_tau(_e2);
        vec3 mq_3 = (me - _e7);
        vec2 e2_1 = ((dist_2 > 0.5) ? (mq_3.xz / vec2(max(dist_2, 0.001))) : vec2(1.0, 0.0));
        float _e422 = _group_0_binding_4_fs.view_params.z;
        FwBend _e431 = fw_bend(_e404, _e2, FW_LEN, mq_3, e2_1, max(((FW_END_K * clamp(_e422, 480.0, 20000.0)) - dist_2), 300.0), 0.0);
        vec3 _e434 = fw_roll(_e431.d, _e431.pin, _e431);
        vec3 _e435 = col;
        vec3 _e436 = fb_boil(_e435, v_24, far_11, _e2, mq_3, gq_4, _e431, _e434);
        col = _e436;
        if ((_e2 > 39.2)) {
            vec3 _e439 = col;
            vec3 _e440 = fb_hit(_e439, v_24, far_11, _e31, _e28, _e2, mq_3, gq_4, _e431, _e434);
            col = _e440;
        }
    }
    float dd_1 = length(((uv_7 - _e67.xy) * vec2(aspect_2, 1.0)));
    if ((_e2 >= FD_BEAT)) {
        local_5 = (_e2 < 41.1);
    } else {
        local_5 = false;
    }
    bool _e454 = local_5;
    if (_e454) {
        local_6 = (_e67.z > 0.0);
    } else {
        local_6 = false;
    }
    bool _e461 = local_6;
    if (_e461) {
        float _e464 = fd_ss(FD_BEAT, 40.04, _e2);
        float _e467 = fd_ss(40.92, 41.1, _e2);
        float on_4 = (_e464 * (1.0 - _e467));
        vec3 _e472 = col;
        col = (_e472 + ((vec3(1.0, 0.97, 0.92) * ((exp((-(dd_1) / 0.0022)) * 2.6) + (exp((-(dd_1) / (0.0022 * 6.0))) * 0.3))) * on_4));
    }
    if (!(_e28)) {
        local_7 = (_e2 > FD_SLAM0_);
    } else {
        local_7 = false;
    }
    bool _e499 = local_7;
    if (_e499) {
        local_8 = (_e2 < 51.7);
    } else {
        local_8 = false;
    }
    bool _e505 = local_8;
    if (_e505) {
        vec3 _e506 = camera_rest();
        vec3 P_12 = (_e31 + ((cam_1 + _e506) - _e7));
        float dpix = length(P_12.xz);
        bool loop_init_27 = true;
        while(true) {
            if (!loop_init_27) {
                int _e579 = i_2;
                i_2 = (_e579 + 1);
            }
            loop_init_27 = false;
            int _e514 = i_2;
            if ((_e514 < 5)) {
            } else {
                break;
            }
            {
                int _e517 = i_2;
                float _e518 = fd_slam(_e517);
                float age_1 = (_e2 - _e518);
                if ((age_1 > 0.0)) {
                    local_9 = (age_1 < 3.0);
                } else {
                    local_9 = false;
                }
                bool _e527 = local_9;
                if (_e527) {
                    int _e528 = i_2;
                    float _e529 = fd_ring(_e528);
                    float front_3 = ((_e529 * 0.9) + (140.0 * pow(age_1, 0.6)));
                    float w_21 = (16.0 + (26.0 * age_1));
                    float x_34 = ((dpix - front_3) / w_21);
                    float _e555 = fbm(((P_12.xz * 0.035) + vec2((age_1 * 0.5), (-(age_1) * 0.3))));
                    float _e556 = fd_ss(0.42, 0.8, _e555);
                    float a_52 = (((exp((-(x_34) * x_34)) * pow((1.0 - (age_1 / 3.0)), 2.0)) * _e556) * 0.55);
                    vec3 _e570 = col;
                    col = mix(_e570, vec3(0.2, 0.18, 0.16), clamp(a_52, 0.0, 0.7));
                }
            }
        }
    }
    float fdb_a = (_e2 - FD_ERUPT);
    if ((fdb_a > 0.0)) {
        local_10 = (fdb_a < FDB_LEN);
    } else {
        local_10 = false;
    }
    bool _e591 = local_10;
    if (_e591) {
        vec3 _e592 = col;
        float _e595 = hash21_((uv_7 * res));
        vec3 _e596 = fd_erupt(_e592, -(gq_4), v_24, far_11, fdb_a, _e595, uv_7);
        col = _e596;
        vec3 _e597 = col;
        float _e600 = hash21_((uv_7 * res));
        vec3 _e601 = fd_blast(_e597, -(gq_4), v_24, far_11, fdb_a, _e600);
        col = _e601;
    }
    vec3 _e602 = col;
    vec3 _e606 = linear_to_srgb(max(_e602, vec3(0.0)));
    _fs2p_location0 = vec4(_e606, 1.0);
    return;
}

