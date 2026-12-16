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
struct PlCol {
    int n;
    vec3 lo;
    vec3 hi;
    float grow;
    float a;
    vec3 C;
    vec4 q[18];
    vec4 s0_;
    vec4 s1_;
    vec4 sk;
    vec2 ln;
    vec4 lr;
    vec4 lh[5];
};
struct PlChunk {
    vec3 p;
    vec3 v;
    float s;
    float live;
};
struct SsCam {
    vec3 fwd;
    vec3 right;
    vec3 up;
    float fpx;
};
struct SsDock {
    vec3 P;
    vec2 tg;
    float rt;
};
struct SsFly {
    vec2 c;
    float r;
    float e;
    float roll;
    vec2 dir;
    float sk;
    float sm;
    float ol;
    float hal;
    vec3 O;
    float R;
};
struct SsFrame {
    vec3 O;
    vec3 ex;
    vec3 ey;
    vec3 ez;
    float R;
    float T;
    float zk;
    float glint;
    float heat;
    float crack;
    float plain;
    float show;
};
struct SsHit {
    float t;
    vec3 n;
    vec3 cell;
    bool hit;
};
struct PlOut {
    vec4 c;
    vec4 e;
};
struct PlHalf {
    vec4 c;
    vec4 e;
};
const uint ORBITAL_STAGE = 2u;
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
const float PL_SEEN = 11.8;
const float PL_TURN = 13.5;
const float PL_HIT = 17.0;
const float PL_LEN = 58.0;
const float PL_FADE = 7.0;
const float PL_SOFT0_ = 14.0;
const float PL_SOFT1_ = 24.0;
const float SS_SMOKE_GONE = 33.0;
const float PL_V = 343.0;
const uint PL_P = 24u;
const uint PL_PF = 416u;
const uint PL_PW = 8u;
const uint PL_HF = 2048u;
const uint PL_FR = 560u;
const uint PL_FW = 12u;
const int PL_NPUFF = 18;
const int PL_DEBRIS = 120;
const uint PL_DB = 12288u;
const uint PL_DW = 10u;
const float SS_MAGIC = 6006.0;
const float SS_LEG_GONE = 30.0;
const float SS_PLOUGH = 2.4;
const float SS_PLOUGH_K = 0.8;
const float SS_LEG_R0_ = 40.0;
const float SS_HUD = 0.3;
const float SS_STAR1_ = 1.2;
const float SS_STAR2_ = 2.35;
const float SS_STAR3_ = 3.5;
const float SS_STAR4_ = 4.65;
const float SS_STAR5_ = 5.8;
const float SS_STAR6_ = 6.95;
const float SS_GATHER = 7.72;
const float SS_PEEL = 8.2;
const float SS_JOLT = 0.1;
const float SS_GO = 8.36;
const float SS_CONV = 10.35;
const float SS_REAL = 0.95;
const float SS_STATION = 11.2;
const float SS_DROP = 11.8;
const float SS_IN_K = 0.42;
const float SS_TRAIL = 2.2;
const float SS_TRAIL_GONE = 5.0;
const float SS_CELLS = 12.0;
const float SS_BLINK0_ = 19.5;
const float SS_BLINK_LAST = 7.3;
const float SS_BLINK1_ = 22.7;
const float SS_HUD_GONE = 23.6;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

uniform sampler2D _group_0_binding_6_fs;

uniform sampler2D _group_0_binding_7_fs;

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

uint md_len_read() {
    uvec2 d_9 = uvec2(textureSize(_group_0_binding_5_fs, 0).xy);
    uvec4 _e10 = texelFetch(_group_0_binding_5_fs, ivec2(0, (int(d_9.y) - 1)), 0);
    return _e10.x;
}

uint md_len() {
    uint _e1 = md_len_v;
    return _e1;
}

uint md_at(uint i_1) {
    uvec4 _e9 = texelFetch(_group_0_binding_5_fs, ivec2(uvec2((i_1 & 4095u), (i_1 >> 12u))), 0);
    return _e9.x;
}

float depth_at(vec2 uv) {
    float _e4 = textureLod(_group_0_binding_1_fs, orbTopDown(uv), 0.0).r;
    return _e4;
}

bool is_sky(float depth) {
    return (depth <= 0.0);
}

float linear_depth(float depth_1) {
    float n_5 = _group_0_binding_4_fs.view_params.x;
    float f_17 = _group_0_binding_4_fs.view_params.y;
    return ((n_5 * f_17) / ((depth_1 * (f_17 - n_5)) + n_5));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_28 = (_e16 * ndc);
    return (p_28.xyz / vec3(p_28.w));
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
    vec3 lo_4 = (c_1 / vec3(12.92));
    vec3 hi_4 = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi_4, lo_4, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_5 = (c_2 * 12.92);
    vec3 hi_5 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_5, lo_5, lessThanEqual(c_2, vec3(0.0031308)));
}

float tune_knob(uint slot, float d) {
    bool local = false;
    bool local_1 = false;
    uint _e2 = md_len();
    if (!((_e2 < 17u))) {
        uint _e10 = md_at((_e2 - 1u));
        local = (_e10 != 1414876741u);
    } else {
        local = true;
    }
    bool _e14 = local;
    if (!(_e14)) {
        local_1 = (slot >= TUNE_SLOTS);
    } else {
        local_1 = true;
    }
    bool _e21 = local_1;
    if (_e21) {
        return d;
    }
    uint _e27 = md_at((((_e2 - 1u) - TUNE_SLOTS) + slot));
    return uintBitsToFloat(_e27);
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
    vec2 f_18 = fract(p_2);
    vec2 u_7 = ((f_18 * f_18) * (vec2(3.0) - (2.0 * f_18)));
    float _e10 = hash21_(i_33);
    float _e15 = hash21_((i_33 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_33 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_33 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_7.x), mix(_e20, _e25, u_7.x), u_7.y);
}

float fbm(vec2 p_3) {
    vec2 o_7 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_7);
    vec2 q2_ = ((q1_ * 2.03) + o_7);
    vec2 q3_ = ((q2_ * 2.03) + o_7);
    vec2 q4_ = ((q3_ * 2.03) + o_7);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_34 = floor(p_4);
    vec3 f_19 = fract(p_4);
    vec3 u_8 = ((f_19 * f_19) * (vec3(3.0) - (2.0 * f_19)));
    float _e10 = hash31_(i_34);
    float _e16 = hash31_((i_34 + vec3(1.0, 0.0, 0.0)));
    float a_16 = mix(_e10, _e16, u_8.x);
    float _e24 = hash31_((i_34 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_34 + vec3(1.0, 1.0, 0.0)));
    float b_9 = mix(_e24, _e30, u_8.x);
    float _e38 = hash31_((i_34 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_34 + vec3(1.0, 0.0, 1.0)));
    float c_23 = mix(_e38, _e44, u_8.x);
    float _e52 = hash31_((i_34 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_34 + vec3(1.0, 1.0, 1.0)));
    float d_10 = mix(_e52, _e58, u_8.x);
    return mix(mix(a_16, b_9, u_8.y), mix(c_23, d_10, u_8.y), u_8.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_14 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_7 = ((q_14 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_14);
    float _e22 = vnoise3_(r_7);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_7 = ((x * 747796405u) + 2891336453u);
    uint w_4 = (((s_7 >> ((s_7 >> 28u) + 4u)) ^ s_7) * 277803737u);
    return ((w_4 >> 22u) ^ w_4);
}

float fh21_(vec2 p_6) {
    uvec2 q_15 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_15.y);
    uint _e8 = pcg((q_15.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_16 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_16.z);
    uint _e9 = pcg((q_16.y ^ _e7));
    uint _e11 = pcg((q_16.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_35 = floor(p_8);
    vec2 f_20 = fract(p_8);
    vec2 u_9 = ((f_20 * f_20) * (vec2(3.0) - (2.0 * f_20)));
    float _e10 = fh21_(i_35);
    float _e15 = fh21_((i_35 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_35 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_35 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_9.x), mix(_e22, _e27, u_9.x), u_9.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_36 = floor(p_10);
    vec3 f_21 = fract(p_10);
    vec3 u_10 = ((f_21 * f_21) * (vec3(3.0) - (2.0 * f_21)));
    float _e10 = fh31_(i_36);
    float _e16 = fh31_((i_36 + vec3(1.0, 0.0, 0.0)));
    float a_17 = mix(_e10, _e16, u_10.x);
    float _e24 = fh31_((i_36 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_36 + vec3(1.0, 1.0, 0.0)));
    float b_10 = mix(_e24, _e30, u_10.x);
    float _e38 = fh31_((i_36 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_36 + vec3(1.0, 0.0, 1.0)));
    float c_24 = mix(_e38, _e44, u_10.x);
    float _e52 = fh31_((i_36 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_36 + vec3(1.0, 1.0, 1.0)));
    float d_11 = mix(_e52, _e58, u_10.x);
    return mix(mix(a_17, b_10, u_10.y), mix(c_24, d_11, u_10.y), u_10.z);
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
    float c_25 = cos(_e0);
    float s_8 = sin(_e0);
    return vec4(c_25, s_8, -(s_8), c_25);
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
    float n2_2 = ((_e23 - 0.5) * 2.0);
    float _e36 = vnoise(vec2(((u * 41.0) + (seed * 5.3)), (tq * 2.3)));
    float n3_1 = ((_e36 - 0.5) * 2.0);
    return ((((n1_1 * amp) + ((n2_2 * amp) * 0.38)) + ((n3_1 * amp) * 0.12)) * smoothstep(0.0, 0.1, u));
}

vec3 bolt_line(vec2 p_13, vec2 a_1, vec2 b_1, float seed_1, float tq_1, float wid) {
    vec2 ab = (b_1 - a_1);
    float len_2 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_2));
    vec2 nrm = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_11 = clamp((dot(ap, dir_1) / len_2), 0.0, 1.0);
    float _e23 = bolt_disp(len_2, u_11, seed_1, tq_1);
    float off_1 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_11 * len_2));
    float d_12 = length(vec2(off_1, along));
    float w_5 = (wid * (1.0 - (0.75 * u_11)));
    float core_1 = exp(-(pow((d_12 / w_5), 2.0)));
    float g_1 = (1.0 / (1.0 + pow((d_12 / (w_5 * 3.0)), 2.0)));
    return vec3(core_1, (g_1 * g_1), u_11);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_12 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_13 = length((p_14 - (a_2 + (ab_1 * u_12))));
    float ww = (w * (1.0 - (0.65 * u_12)));
    return vec2(exp(-(pow((d_13 / ww), 2.0))), (1.0 / (1.0 + pow((d_13 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_18 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_14 = ((r * cos(a_18)) - (R * 0.5));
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
    vec3 q_17 = (d_2 * 140.0);
    vec3 f_22 = (fract(q_17) - vec3(0.5));
    float _e11 = fh31_((floor(q_17) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_22, f_22)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_2 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze_2);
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
    vec3 c_26 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_26, _e14, (sky_env * 0.94));
    }
    return c_26;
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
    float c_27 = cos(ang_1);
    float s_9 = sin(ang_1);
    return (((v_3 * c_27) + (cross(a_3, v_3) * s_9)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_27)));
}

float bh_fall(float r0_, float u_1) {
    return (r0_ * pow(max((1.0 - (u_1 * u_1)), 0.0), 0.6667));
}

float bh_tide(float r0_1, float l0_, float r_1, float u_2, float lag) {
    float _e7 = bh_fall((r0_1 + l0_), (u_2 / lag));
    return clamp(((_e7 - r_1) / l0_), 1.0, 6.0);
}

float bh_tide_max(float r0_2, float l0_1, float r_2, float u_3, float lag_1) {
    float rt_1 = ((((r0_2 + l0_1) / r0_2) * r_2) * (1.0 + ((((1.3333 * u_3) * u_3) * (1.0 - (1.0 / lag_1))) / max((1.0 - (u_3 * u_3)), 0.0001))));
    return ((u_3 > 0.97) ? 6.0 : clamp(((rt_1 - r_2) / l0_1), 1.0, 6.0));
}

vec3 bh_redshift(float r_3, float rs) {
    float z = sqrt(clamp((1.0 - (rs / max(r_3, 0.001))), 0.0, 1.0));
    return vec3(pow(z, 0.7), pow(z, 1.6), pow(z, 2.6));
}

vec4 bh_chunk(vec3 c_9, vec3 rd, vec3 u_4, float k, float hs, vec3 ax, float ang_2, vec3 H, float rs_1) {
    bool local_2 = false;
    bool local_3 = false;
    float sk = sqrt(k);
    vec3 ro_1 = -(c_9);
    vec3 ro_s = (((ro_1 - (u_4 * dot(u_4, ro_1))) * sk) + ((u_4 * dot(u_4, ro_1)) / vec3(k)));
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
    float fi_9 = float(i_3);
    float _e24 = debris_t(fi_9);
    float s_10 = (min(ft, BH_END) - _e24);
    if ((s_10 <= 0.0)) {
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
    float ub = (s_10 / T_in);
    float l0_2 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_2) / _e32) * sqrt(((_e32 + l0_2) / _e32)));
    float u_13 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_13);
    float th = (_e31 - (((3.0 + (3.0 * _e37)) * u_13) * u_13));
    float lift = smoothstep(0.0, 0.45, u_13);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th), 0.0, sin(th)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_13));
    vec3 dp = (H_1 + (((E1_ * cos(th)) + (E2_ * sin(th))) * _e89));
    c_10 = (mix(gp, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_10);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_13, lag_2);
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
    pc.tide = vec4(_e32, l0_2, u_13, lag_2);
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
    float t0_1 = max((tc_1 - infl), 0.0);
    if ((b_11 < infl)) {
        local_9 = ((tc_1 + infl) > 0.0);
    } else {
        local_9 = false;
    }
    bool _e54 = local_9;
    if (_e54) {
        local_10 = (scene_len > t0_1);
    } else {
        local_10 = false;
    }
    bool _e59 = local_10;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_1) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_1;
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
                float r_8 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_8);
                if ((r_8 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_8 > 12.5)) {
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
                float dt_1 = clamp(((r_8 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_ = (r_8 * r_8);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_8))) * dt_1)));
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
                float s0_ = dot(prev, n_1);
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
                    vec3 x_12 = mix(prev, _e155, (s0_ / (s0_ - s1_)));
                    float dr = length(x_12);
                    if ((dr > 2.34)) {
                        local_14 = (dr < DISK_OUT);
                    } else {
                        local_14 = false;
                    }
                    bool _e167 = local_14;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_12, e1_), dot(x_12, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_18 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_18 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_12));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_2 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_2) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_2 * g_2) * g_2), 4.0)) * 1.6));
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
        float w_6 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_4;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_6));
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
            vec2 uvb = mix(uv2_, _e311.xy, w_6);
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
                local_17 = (w_6 < 0.01);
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
        L.w = w_6;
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
    vec3 i_37 = floor(p_15);
    vec3 f_23 = (p_15 - i_37);
    vec3 u_14 = (((f_23 * f_23) * f_23) * ((f_23 * ((f_23 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_37);
    float n000_ = dot(_e15, f_23);
    vec3 _e22 = grad3_((i_37 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_23 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_37 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_23 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_37 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_23 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_37 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_23 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_37 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_23 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_37 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_23 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_37 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_23 - vec3(1.0, 1.0, 1.0)));
    float x0_ = mix(mix(n000_, n100_, u_14.x), mix(n010_, n110_, u_14.x), u_14.y);
    float x1_ = mix(mix(n001_, n101_, u_14.x), mix(n011_, n111_, u_14.x), u_14.y);
    return ((mix(x0_, x1_, u_14.z) * 0.75) + 0.5);
}

float gfbm3_(vec3 p_16, int octaves) {
    vec3 q = vec3(0.0);
    float a_4 = 0.5;
    float s = 0.0;
    float w_2 = 0.0;
    int o = 0;
    mat3x3 m_1 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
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
            q = (((m_1 * _e35) * 2.03) + vec3(1.7, 9.2, 5.3));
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
    vec2 i_38 = floor(p_17);
    vec2 f_24 = (p_17 - i_38);
    vec2 u_15 = (((f_24 * f_24) * f_24) * ((f_24 * ((f_24 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_38);
    float a_19 = dot(_e15, f_24);
    vec2 _e21 = grad2_((i_38 + vec2(1.0, 0.0)));
    float b_12 = dot(_e21, (f_24 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_38 + vec2(0.0, 1.0)));
    float c_28 = dot(_e31, (f_24 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_38 + vec2(1.0, 1.0)));
    float d_15 = dot(_e41, (f_24 - vec2(1.0, 1.0)));
    return ((mix(mix(a_19, b_12, u_15.x), mix(c_28, d_15, u_15.x), u_15.y) * 0.9) + 0.5);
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

float mh(uint i_7, uint seed_10, uint k_2) {
    uint _e3 = pcg(k_2);
    uint _e5 = pcg((seed_10 ^ _e3));
    uint _e7 = pcg((i_7 ^ _e5));
    return (float(_e7) * 2.3283064e-10);
}

vec3 met_where(float fi_4, float seed_11) {
    uint i_39 = uint(fi_4);
    uint s_11 = uint(seed_11);
    float _e5 = mh(i_39, s_11, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_39, s_11, 6u);
        uint c_29 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_29, s_11, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_29, s_11, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_39, s_11, 7u);
        float oa_1 = (_e29 * TAU);
        float _e33 = mh(i_39, s_11, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa_1), sin(oa_1)) * orr));
        float _e48 = mh(c_29, s_11, 3u);
        float _e54 = mh(i_39, s_11, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_39, s_11, 1u);
    float a_20 = (_e60 * TAU);
    float _e65 = mh(i_39, s_11, 2u);
    float r_9 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_39, s_11, 3u);
    return vec3((cos(a_20) * r_9), (sin(a_20) * r_9), (2.5 + (9.5 * _e75)));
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

vec3 ray_seg(vec3 rd_2, vec3 a_5, vec3 b_3) {
    float s_1 = 0.0;
    vec3 ab_2 = (b_3 - a_5);
    float l2_1 = max(dot(ab_2, ab_2), 1e-6);
    float rab = dot(rd_2, ab_2);
    float den_1 = (l2_1 - (rab * rab));
    s_1 = clamp(((den_1 > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den_1) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_27 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_27) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_27) - (a_5 + (ab_2 * _e37)))), t_27, _e42);
}

float ms_sweep(float t_1) {
    float s_12 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_12 * s_12) * (3.0 - (2.0 * s_12)));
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
    bool up_3 = (mode == 4);
    float td = (t_2 - MS_LEAVE);
    if ((td > 0.0)) {
        float u_16 = (td / MS_OUT);
        float lead = (((MS_FAR * u_16) * u_16) * u_16);
        float lag_3 = (MS_FAR * pow(u_16, 4.5));
        if (up_3) {
            float _e23 = f.y0_;
            f.y0_ = (_e23 + lag_3);
            f.sy = (1.0 + ((lead - lag_3) / MS_TOP));
        } else {
            f.shift = lag_3;
            f.px = -560.0;
            f.sx = (1.0 + ((lead - lag_3) / 1120.0));
        }
        MsFrame _e40 = f;
        return _e40;
    }
    float ta_2 = max((t_2 - MS_ARRIVE), 0.0);
    far_1 = (MS_COAST * exp((-(ta_2) / 1.3)));
    if ((style_1 == 2)) {
        float s_13 = (1.0 + (70.0 * exp((-(ta_2) * 13.0))));
        if (up_3) {
            f.sy = s_13;
        } else {
            f.sx = s_13;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_13 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_17 = clamp((ta_2 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_17), 4.0)));
            float s_14 = max((1.0 - pow((1.0 - u_17), 2.2)), 0.002);
            f.sx = s_14;
            f.sz = s_14;
            f.sy = s_14;
        } else {
            float _e99 = far_1;
            far_1 = (_e99 + (MS_FAR * pow((1.0 - clamp((ta_2 / MS_SNAP), 0.0, 1.0)), 5.0)));
        }
    }
    if (up_3) {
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
    vec2 r_10 = (p_19 - f_1.c);
    return vec2(((((dot(r_10, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_10, f_1.sd) / f_1.sz));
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
    vec2 a_21 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_21.x - MS_HL) + inset), (((a_21.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_21.x + a_21.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_21.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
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
        float cell_1 = floor((q_4.x / 140.0));
        float bay = max((abs((q_4.x - ((cell_1 + 0.5) * 140.0))) - 36.0), (176.0 - abs(q_4.y)));
        float _e49 = d_4;
        float _e58 = fh21_(vec2(cell_1, ((sign(q_4.y) * 3.0) + 11.0)));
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
            float m_3 = (0.5 * (_e44 + _e45));
            vec2 _e53 = ms_local(f_3, (cam_1.xz + (rd_3.xz * m_3)));
            float _e54 = ms_hangar(_e53);
            float _e55 = ms_eye(_e53);
            if ((((which == 0) ? _e55 : _e54) < 0.0)) {
                a_6 = m_3;
            } else {
                b_4 = m_3;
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
    float u_18 = clamp((dot((_e50 - pa_1), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa_1 + (ab_3 * u_18)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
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
                        float m_4 = (0.5 * (_e163 + _e164));
                        vec2 _e172 = ms_local(f_4, (cam_2.xz + (rd_4.xz * m_4)));
                        int _e173 = k_5;
                        float _e174 = ms_tier(_e172, _e173);
                        if ((_e174 < 0.0)) {
                            b_5 = m_4;
                        } else {
                            a_7 = m_4;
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
    vec2 c_30 = floor((q_6 / size));
    vec2 fr = (q_6 - (c_30 * size));
    float e_1 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_1)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_30 * vec2(1.0, 1.7)) + (size * 0.37)));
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
    vec3 e_2 = mix(ground_1, (grey * 1.1), smoothstep(-0.28, 0.0, r_4.y));
    vec3 glare = (((vec3(1.0, 0.88, 0.7) * pow(max(dot(r_4, normalize(vec3(sun.x, -(abs(sun.y)), sun.z))), 0.0), 24.0)) * 1.1) * day);
    return (mix(e_2, (grey * 0.9), smoothstep(0.0, 0.5, r_4.y)) + glare);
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
    vec2 q_19 = h.q;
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
    vec3 X = (rd_5 * h.t);
    vec3 green = vec3(0.12, 1.5, 0.3);
    float _e78 = fh21_((floor((q_19 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_19.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_19.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_2 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_19, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_19 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_19 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_19 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_19.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_19.x * 0.015), (q_19.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_19 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_19 / _e123.zw))))) {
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
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_19.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_19.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_19.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_26 = (abs(q_19.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_19.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_19 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_19.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_19.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_19.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc = floor((q_19 / vec2(16.0)));
            float _e490 = fh21_((sc + vec2(5.0, 83.0)));
            vec2 dv = (q_19 - ((sc + vec2(0.5)) * 16.0));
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
        float _e579 = ms_tier(q_19, h.kind);
        float edge_1 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_19);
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
        float _e620 = ms_line((abs((fract(((q_19.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_19.x / 120.0) + 0.5)), (floor((q_19.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_19.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_19, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_2));
        if ((h.kind > 0)) {
            float row = floor((q_19.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_19.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_19.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_16 = length((q_19 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_16, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_19.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_17 = length((q_19 - vec2(lx, (sign(q_19.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_19.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_17, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_3 = (q_19 - vec2(70.0, 0.0));
            float re = length(e_3);
            float ae = atan(e_3.y, e_3.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_3 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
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
                vec2 hq = (q_19 - vec2(-290.0, 0.0));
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
                    int k_18 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_19 + vec2(1.0, 0.0)), k_18);
                    float _e1017 = ms_tier((q_19 - vec2(1.0, 0.0)), k_18);
                    float _e1023 = ms_tier((q_19 + vec2(0.0, 1.0)), k_18);
                    float _e1028 = ms_tier((q_19 - vec2(0.0, 1.0)), k_18);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_19);
                    } else {
                        vec2 hq_1 = (q_19 - vec2(-290.0, 0.0));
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
                float u_19 = ((h.kind == 5) ? (atan(q_19.y, (q_19.x - MS_EM_X)) * MS_EYE_R) : dot(q_19, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_2 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_2));
                float _e1125 = fh21_(vec2(floor((u_19 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_19 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_19 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_19 / 3.5)) - 0.5)), 0.3));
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
                    local_34 = (q_19.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_19.y / 14.0)) - 0.5)) * 14.0);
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
                    float r_11 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_19.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_18 = length(vec2((q_19.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_36 = (d_18 < (r_11 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_18, r_11)));
                        float _e1323 = ms_line((d_18 - r_11), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_11 * 0.2), r_11, d_18)) * 1.2));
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
    vec3 r_12 = reflect(rd_5, n_6);
    float cosv = max(dot(-(rd_5), n_6), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_12, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_12, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_6, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_6, sun_1), 0.0)));
    vec3 lf = (X - focus);
    vec3 _e1459 = c_11;
    vec3 _e1464 = ship_tint(vec3(0.4, 2.0, 0.6));
    c_11 = (_e1459 + (((((metal * _e1464) * ((core * 0.8) + (beam * 1.6))) * 4000.0) / vec3((dot(lf, lf) + 2500.0))) * 0.3));
    float hz_2 = (1.0 - exp((-(h.t) / 3000.0)));
    vec3 _e1489 = c_11;
    vec3 _e1495 = emit;
    vec3 _e1496 = ship_tint(_e1495);
    return (mix(_e1489, (haze_1 * 0.6), (hz_2 * 0.35)) + (_e1496 * exp((-(h.t) / 3000.0))));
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
        vec2 sw_1 = (vec2(_e41, _e50) - vec2(0.5));
        vec2 _e55 = off;
        off = (_e55 + ((((sw_1 * 0.014) * stir) * stir) * k_6));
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
        float m_5 = (exp(-(pow((_e184 / 18.0), 2.0))) * (1.0 - (wake_1 / 1.2)));
        if ((m_5 > 0.01)) {
            float _e207 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(0.0, (time_2 * 6.0))));
            float _e217 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(17.0, (time_2 * 5.0))));
            vec2 hw = (vec2(_e207, _e217) - vec2(0.5));
            vec2 _e222 = off;
            off = (_e222 + (((hw * 0.006) * m_5) * k_6));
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
        vec3 pc_2 = (vec3(_e31.x, (f_7.y0_ + (40.0 * f_7.sy)), _e40.y) - cam_4);
        float tp = dot(pc_2, rd_6);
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
            float ang_4 = (length((pc_2 - (rd_6 * tp))) / tp);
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
        bool up_4 = (mode_1 == 4);
        float head = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_4 ? 0.0 : head), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_4 ? 0.0 : (head - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_4 ? ((MS_TOP - head) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_4 ? 30000.0 : 0.0)), _e130.y) - cam_4));
        float w_7 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_52 = (_e151.y > scene_len_1);
        } else {
            local_52 = false;
        }
        bool _e163 = local_52;
        float vis = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_7), 2.0)))) * (3.0 / w_7)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis) * k_7));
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
                float w_8 = max((16.0 + (30.0 * _e236.z)), (_e236.y * 0.0015));
                if (!(sky_1)) {
                    local_54 = (_e236.y > scene_len_1);
                } else {
                    local_54 = false;
                }
                bool _e252 = local_54;
                float vis_1 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_8), 2.0)))) * (16.0 / w_8)) * (1.0 - _e236.z)) * 0.8) * vis_1) * k_7));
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
                float a_22 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_22) * 30.0)), (sin(a_22) * 30.0)));
                vec3 e3_ = (vec3(_e40.x, (f_8.y0_ + MS_EYE_UP), _e40.y) - cam_5);
                vec3 _e48 = ray_seg(rdb, e3_, focus_1);
                float w_9 = max((1.2 + (0.8 * core_env)), (_e48.y * 0.0012));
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
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_9 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_9 * 2.5)), 2.0))))) * (1.2 / w_9)) * conv_env) * flick_1) * vis_2) * k_8));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_2 = dot(focus_1, rdb);
        if ((tc_2 > 0.0)) {
            float dc = length((focus_1 - (rdb * tc_2)));
            float R_1 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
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
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_1), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_1))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_1 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

float pl_w(uint i_11) {
    uint _e1 = md_len();
    if ((i_11 >= _e1)) {
        return 0.0;
    }
    uint _e4 = md_at(i_11);
    return uintBitsToFloat(_e4);
}

uint pl_u(uint i_12) {
    uint _e1 = md_len();
    if ((i_12 >= _e1)) {
        return 0u;
    }
    uint _e4 = md_at(i_12);
    return _e4;
}

int pl_n() {
    float _e1 = pl_w(0u);
    return int((_e1 + 0.5));
}

vec3 pl_sample(int i_13) {
    int _e3 = pl_n();
    uint b_13 = (PL_P + (3u * uint(min(max(i_13, 0), (_e3 - 1)))));
    float _e11 = pl_w(b_13);
    float _e14 = pl_w((b_13 + 1u));
    float _e17 = pl_w((b_13 + 2u));
    return vec3(_e11, _e14, _e17);
}

vec3 pl_head(float t_4) {
    float _e2 = pl_w(1u);
    float _e5 = pl_w(2u);
    float u_20 = ((t_4 - _e2) / max(_e5, 0.001));
    int i_40 = int(floor(u_20));
    float f_25 = (u_20 - floor(u_20));
    vec3 _e15 = pl_sample((i_40 - 1));
    vec3 _e16 = pl_sample(i_40);
    vec3 _e19 = pl_sample((i_40 + 1));
    vec3 _e22 = pl_sample((i_40 + 2));
    float f2_ = (f_25 * f_25);
    float f3_ = (f2_ * f_25);
    return (0.5 * ((((2.0 * _e16) + ((_e19 - _e15) * f_25)) + (((((2.0 * _e15) - (5.0 * _e16)) + (4.0 * _e19)) - _e22) * f2_)) + (((((3.0 * _e16) - _e15) - (3.0 * _e19)) + _e22) * f3_)));
}

vec3 pl_wind() {
    float _e1 = pl_w(3u);
    float _e3 = pl_w(4u);
    return vec3(_e1, 0.0, _e3);
}

vec3 pl_trail_drift(int i_14, float age, uint seed_17) {
    float fi_10 = float(i_14);
    vec3 wob = vec3(sin(((fi_10 * 0.21) + float((seed_17 % 61u)))), (0.4 * sin(((fi_10 * 0.13) + 2.0))), cos(((fi_10 * 0.17) + float((seed_17 % 37u)))));
    vec3 _e26 = pl_wind();
    return (((_e26 * age) + vec3(0.0, (0.35 * age), 0.0)) + (wob * (0.35 * age)));
}

vec3 pl_trail_at(int i_15, float te, float t_5, uint seed_18) {
    vec3 _e4 = pl_sample(i_15);
    vec3 _e8 = pl_trail_drift(i_15, max((t_5 - te), 0.0), seed_18);
    return (_e4 + _e8);
}

vec3 pl_frag(vec3 p0_1, vec3 v0_1, float k_9, float s_3) {
    float e_4 = ((1.0 - exp((-(k_9) * s_3))) / k_9);
    return ((p0_1 + (v0_1 * e_4)) - vec3(0.0, ((20.0 * (s_3 - e_4)) / k_9), 0.0));
}

vec3 pl_ray_seg(vec3 rd_7, vec3 a_8, vec3 b_6, float lo, float hi) {
    float s_4 = 0.0;
    vec3 ab_4 = (b_6 - a_8);
    float l2_2 = max(dot(ab_4, ab_4), 1e-6);
    float rab_1 = dot(rd_7, ab_4);
    float den_2 = (l2_2 - (rab_1 * rab_1));
    s_4 = clamp(((den_2 > 1e-6) ? (((rab_1 * dot(rd_7, a_8)) - dot(a_8, ab_4)) / den_2) : 0.0), lo, hi);
    float _e23 = s_4;
    float t_28 = max(dot(rd_7, (a_8 + (ab_4 * _e23))), 0.0);
    s_4 = clamp((dot(((rd_7 * t_28) - a_8), ab_4) / l2_2), lo, hi);
    float _e35 = s_4;
    float _e40 = s_4;
    return vec3(length(((rd_7 * t_28) - (a_8 + (ab_4 * _e35)))), t_28, _e40);
}

vec3 pl_trail_pt(int j_1, int last, float thead, float t_6, uint seed_19) {
    if ((j_1 > last)) {
        vec3 _e6 = pl_head(thead);
        return _e6;
    }
    float _e10 = pl_w(1u);
    float _e12 = pl_w(2u);
    vec3 _e18 = pl_trail_at(max(j_1, 0), (_e10 + (_e12 * float(max(j_1, 0)))), t_6, seed_19);
    return _e18;
}

vec2 pl_half(vec3 rd_8, vec3 p_20, vec3 n_2) {
    float r_13 = dot(rd_8, n_2);
    float c_31 = dot(p_20, n_2);
    if ((abs(r_13) < 1e-6)) {
        return ((c_31 <= 0.0) ? vec2(-1000000000.0, 1000000000.0) : vec2(1.0, 0.0));
    }
    float tc_3 = (c_31 / r_13);
    return ((r_13 > 0.0) ? vec2(tc_3, 1000000000.0) : vec2(-1000000000.0, tc_3));
}

float pl_erf(float x_8) {
    float y = clamp(x_8, -4.0, 4.0);
    return tanh(((1.1284 * y) + (((0.1009 * y) * y) * y)));
}

float smin(float a_9, float b_7, float k_10) {
    float h_6 = clamp((0.5 + ((0.5 * (b_7 - a_9)) / k_10)), 0.0, 1.0);
    return (mix(b_7, a_9, h_6) - ((k_10 * h_6) * (1.0 - h_6)));
}

vec4 pl_puff(int i_16, float a_10, vec3 C, float grow) {
    uint b_14 = (PL_PF + (PL_PW * uint(i_16)));
    float _e9 = pl_w(b_14);
    float s_15 = (a_10 - _e9);
    if ((s_15 <= 0.0)) {
        return vec4(C, 0.0);
    }
    float _e16 = pl_w(5u);
    float H_3 = (_e16 * (1.0 + (0.006 * a_10)));
    float _e24 = pl_w((b_14 + 1u));
    float rise = (1.0 - exp((-(s_15) / _e24)));
    float _e32 = pl_w((b_14 + 3u));
    float r_14 = ((_e32 * (0.22 + (0.78 * (1.0 - exp((-(s_15) / (0.45 * _e24))))))) * grow);
    float _e48 = pl_w((b_14 + 2u));
    float h_7 = (5.0 + ((_e48 * H_3) * rise));
    float foot = clamp(((h_7 - 5.0) / (0.45 * H_3)), 0.0, 1.0);
    float spread_1 = ((0.35 + (0.65 * rise)) * (0.15 + ((0.85 * foot) * foot)));
    float _e71 = pl_w((b_14 + 4u));
    float _e75 = pl_w((b_14 + 5u));
    vec3 _e79 = pl_wind();
    vec3 c_32 = ((C + vec3((_e71 * spread_1), h_7, (_e75 * spread_1))) + (_e79 * (a_10 * pow(clamp((h_7 / H_3), 0.0, 1.0), 1.6))));
    return vec4(c_32, r_14);
}

bool ss_have() {
    float _e1 = pl_w(15u);
    return (abs((_e1 - SS_MAGIC)) < 0.5);
}

float ss_tip(float tau_1) {
    float k_19 = ((1.0 - exp((-(clamp(tau_1, 0.0, SS_PLOUGH)) / SS_PLOUGH_K))) / 0.95021296);
    float _e13 = pl_w(10u);
    float _e15 = pl_w(12u);
    float _e17 = pl_w(10u);
    return (_e13 + ((_e15 - _e17) * k_19));
}

float ss_plough_t(float r_5) {
    float _e2 = pl_w(10u);
    if ((r_5 <= _e2)) {
        return 0.0;
    }
    float _e7 = pl_w(12u);
    float f_26 = min(((r_5 - _e2) / max((_e7 - _e2), 1.0)), 1.0);
    return (-0.8 * log(max((1.0 - (f_26 * 0.95021296)), 0.0001)));
}

vec2 pl_land(vec2 q_7, float gref) {
    float _e3 = pl_w(PL_HF);
    if ((_e3 < 2.0)) {
        return vec2(gref, 0.0);
    }
    uint n_7 = uint((_e3 + 0.5));
    uint _e11 = md_len();
    if ((_e11 < (2056u + (n_7 * n_7)))) {
        return vec2(gref, 0.0);
    }
    float _e19 = pl_w(2049u);
    float step_ = ((2.0 * _e19) / (_e3 - 1.0));
    vec2 fc_1 = clamp(((q_7 + vec2(_e19)) / vec2(step_)), vec2(0.0), vec2((_e3 - 1.001)));
    uvec2 i0_ = uvec2(floor(fc_1));
    vec2 t_29 = (fc_1 - floor(fc_1));
    uint b_15 = ((2056u + (i0_.y * n_7)) + i0_.x);
    uint _e45 = md_at(b_15);
    uint _e48 = md_at((b_15 + 1u));
    uint _e50 = md_at((b_15 + n_7));
    uint _e54 = md_at(((b_15 + n_7) + 1u));
    uvec4 c_33 = uvec4(_e45, _e48, _e50, _e54);
    vec4 hv_2 = ((vec4((c_33 & uvec4(65535u))) / vec4(8.0)) - vec4(512.0));
    vec4 sv = (vec4(((c_33 >> uvec4(16u)) & uvec4(255u))) / vec4(255.0));
    float g_3 = mix(mix(hv_2.x, hv_2.y, t_29.x), mix(hv_2.z, hv_2.w, t_29.x), t_29.y);
    float sh = mix(mix(sv.x, sv.y, t_29.x), mix(sv.z, sv.w, t_29.x), t_29.y);
    float e_5 = smoothstep(-(step_), (3.0 * step_), (max(abs(q_7.x), abs(q_7.y)) - _e19));
    return vec2(g_3, (sh * (1.0 - e_5)));
}

PlCol pl_column(float a_11, vec3 C_1) {
    PlCol o_1 = PlCol(0, vec3(0.0), vec3(0.0), 0.0, 0.0, vec3(0.0), vec4[18](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0)), vec4(0.0), vec4(0.0), vec4(0.0), vec2(0.0), vec4(0.0), vec4[5](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0)));
    int i_17 = 0;
    vec4 q_8 = vec4(0.0);
    bool local_60 = false;
    bool local_61 = false;
    bool local_62 = false;
    int k_11 = 0;
    float glo = 0.0;
    float ghi = 0.0;
    int k_12 = 0;
    o_1.n = 0;
    o_1.lo = C_1;
    o_1.hi = C_1;
    o_1.a = a_11;
    o_1.C = C_1;
    o_1.s1_ = vec4(C_1, 0.0);
    o_1.grow = ((1.0 + (0.012 * max((a_11 - 6.0), 0.0))) + (0.006 * max((a_11 - PL_SOFT0_), 0.0)));
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e121 = i_17;
            i_17 = (_e121 + 1);
        }
        loop_init_7 = false;
        int _e30 = i_17;
        if ((_e30 < PL_NPUFF)) {
        } else {
            break;
        }
        {
            int _e33 = i_17;
            float _e35 = o_1.grow;
            vec4 _e36 = pl_puff(_e33, a_11, C_1, _e35);
            q_8 = _e36;
            float _e40 = q_8.w;
            int _e41 = i_17;
            q_8.w = (_e40 * ((_e41 < 5) ? 0.8 : 1.0));
            float _e50 = q_8.y;
            float _e52 = q_8.y;
            q_8.y = (_e50 - (12.0 * (1.0 - smoothstep(10.0, 70.0, (_e52 - C_1.y)))));
            int _e64 = i_17;
            vec4 _e66 = q_8;
            float _e71 = q_8.z;
            float _e75 = q_8.w;
            o_1.q[_e64] = vec4((_e66.xy - C_1.xy), (_e71 - C_1.z), _e75);
            float _e78 = q_8.w;
            if ((_e78 <= 0.0)) {
                continue;
            }
            vec3 _e83 = o_1.lo;
            vec4 _e84 = q_8;
            float _e87 = q_8.w;
            o_1.lo = min(_e83, (_e84.xyz - vec3(_e87)));
            vec3 _e93 = o_1.hi;
            vec4 _e94 = q_8;
            float _e97 = q_8.w;
            o_1.hi = max(_e93, (_e94.xyz + vec3(_e97)));
            int _e103 = o_1.n;
            o_1.n = (_e103 + 1);
            int _e106 = i_17;
            if ((_e106 < 5)) {
                float _e112 = q_8.y;
                float _e115 = o_1.s1_.y;
                local_60 = (_e112 >= _e115);
            } else {
                local_60 = false;
            }
            bool _e118 = local_60;
            if (_e118) {
                vec4 _e120 = q_8;
                o_1.s1_ = _e120;
            }
        }
    }
    float _e132 = o_1.s1_.w;
    o_1.s0_ = vec4((C_1 + vec3(0.0, -12.0, 0.0)), min((_e132 * 1.25), (16.0 + (55.0 * clamp((a_11 / 1.2), 0.0, 1.0)))));
    float _e148 = o_1.s1_.w;
    o_1.s1_.w = (_e148 * 0.75);
    o_1.sk = vec4((C_1 + vec3(0.0, -5.0, 0.0)), ((20.0 + (60.0 * clamp((a_11 / 1.5), 0.0, 1.0))) * (1.0 + (0.01 * max((a_11 - 2.0), 0.0)))));
    int _e175 = o_1.n;
    if ((_e175 > 0)) {
        vec3 _e180 = o_1.lo;
        vec4 _e182 = o_1.s0_;
        float _e186 = o_1.s0_.w;
        vec4 _e190 = o_1.sk;
        float _e194 = o_1.sk.w;
        float _e197 = o_1.sk.w;
        o_1.lo = min(_e180, min((_e182.xyz - vec3(_e186)), (_e190.xyz - vec3(_e194, 22.0, _e197))));
        vec3 _e205 = o_1.hi;
        vec4 _e207 = o_1.sk;
        float _e211 = o_1.sk.w;
        float _e214 = o_1.sk.w;
        o_1.hi = max(_e205, (_e207.xyz + vec3(_e211, 22.0, _e214)));
    }
    o_1.lr = vec4(0.0);
    bool _e222 = ss_have();
    if (_e222) {
        local_61 = (a_11 > 0.05);
    } else {
        local_61 = false;
    }
    bool _e228 = local_61;
    if (_e228) {
        local_62 = (a_11 < SS_LEG_GONE);
    } else {
        local_62 = false;
    }
    bool _e234 = local_62;
    if (_e234) {
        float _e235 = ss_tip(a_11);
        float reach = (_e235 - 6.0);
        float _e239 = ss_plough_t(SS_LEG_R0_);
        float age0_ = (a_11 - _e239);
        float _e241 = ss_plough_t(reach);
        float age1_ = max((a_11 - _e241), 0.0);
        float l0_3 = (smoothstep(0.0, 0.35, age0_) * exp((-(max((age0_ - 5.0), 0.0)) / 4.0)));
        float l1_ = (smoothstep(0.0, 0.25, age1_) * exp((-(max((age1_ - 5.0), 0.0)) / 4.0)));
        float r0_3 = ((10.0 + (16.0 * (1.0 - exp((-(age0_) / 6.0))))) * l0_3);
        float r1_ = ((5.0 + (12.0 * (1.0 - exp((-(age1_) / 6.0))))) * max(l1_, (0.35 * l0_3)));
        o_1.ln = vec2(SS_LEG_R0_, max(reach, (SS_LEG_R0_ + 1.0)));
        o_1.lr = vec4(r0_3, r1_, (((0.4 * r0_3) + (4.0 * (1.0 - exp((-(age0_) / 5.0))))) - 3.0), ((0.35 * r1_) - 2.0));
        float _e319 = pl_w(9u);
        float _e322 = o_1.ln.x;
        float _e325 = o_1.ln.y;
        float mid = (0.5 * (_e322 + _e325));
        bool loop_init_8 = true;
        while(true) {
            if (!loop_init_8) {
                int _e367 = k_11;
                k_11 = (_e367 + 1);
            }
            loop_init_8 = false;
            int _e331 = k_11;
            if ((_e331 < 5)) {
            } else {
                break;
            }
            {
                int _e335 = k_11;
                float an = (_e319 + ((TAU * float(_e335)) / 5.0));
                vec2 dr_1 = vec2(cos(an), sin(an));
                int _e345 = k_11;
                float _e349 = o_1.ln.x;
                vec2 _e352 = pl_land((dr_1 * _e349), 0.0);
                vec2 _e356 = pl_land((dr_1 * mid), 0.0);
                float _e360 = o_1.ln.y;
                vec2 _e363 = pl_land((dr_1 * _e360), 0.0);
                o_1.lh[_e345] = vec4(_e352.x, _e356.x, _e363.x, 0.0);
            }
        }
        if ((r0_3 > 0.5)) {
            bool loop_init_9 = true;
            while(true) {
                if (!loop_init_9) {
                    int _e419 = k_12;
                    k_12 = (_e419 + 1);
                }
                loop_init_9 = false;
                int _e378 = k_12;
                if ((_e378 < 5)) {
                } else {
                    break;
                }
                {
                    float _e381 = glo;
                    int _e383 = k_12;
                    float _e386 = o_1.lh[_e383].x;
                    int _e388 = k_12;
                    float _e391 = o_1.lh[_e388].y;
                    int _e393 = k_12;
                    float _e396 = o_1.lh[_e393].z;
                    glo = min(_e381, min(_e386, min(_e391, _e396)));
                    float _e400 = ghi;
                    int _e402 = k_12;
                    float _e405 = o_1.lh[_e402].x;
                    int _e407 = k_12;
                    float _e410 = o_1.lh[_e407].y;
                    int _e412 = k_12;
                    float _e415 = o_1.lh[_e412].z;
                    ghi = max(_e400, max(_e405, max(_e410, _e415)));
                }
            }
            float _e424 = o_1.ln.y;
            float _e427 = o_1.lr.x;
            float e_6 = (_e424 + _e427);
            vec3 _e431 = o_1.lo;
            float _e433 = glo;
            o_1.lo = min(_e431, (C_1 + vec3(-(e_6), (_e433 - 10.0), -(e_6))));
            vec3 _e442 = o_1.hi;
            float _e443 = ghi;
            float _e446 = o_1.lr.z;
            float _e450 = o_1.lr.x;
            o_1.hi = max(_e442, (C_1 + vec3(e_6, ((_e443 + _e446) + (2.0 * _e450)), e_6)));
            int _e459 = o_1.n;
            o_1.n = max(_e459, 1);
        }
    }
    vec3 _e464 = o_1.lo;
    o_1.lo = (_e464 - vec3(34.0));
    vec3 _e470 = o_1.hi;
    o_1.hi = (_e470 + vec3(34.0));
    PlCol _e474 = o_1;
    return _e474;
}

float pl_col_base(inout PlCol col, vec3 p_21) {
    float d_6 = 1000000.0;
    int i_18 = 0;
    int k_13 = 0;
    vec3 _e5 = col.C;
    vec3 pc_3 = (p_21 - _e5);
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            int _e52 = i_18;
            i_18 = (_e52 + 1);
        }
        loop_init_10 = false;
        int _e9 = i_18;
        if ((_e9 < PL_NPUFF)) {
        } else {
            break;
        }
        {
            int _e13 = i_18;
            vec4 q_20 = col.q[_e13];
            if ((q_20.w > 0.0)) {
                float low_2 = (1.0 - smoothstep(0.0, 60.0, q_20.y));
                vec3 e_7 = ((pc_3 - q_20.xyz) * vec3((1.0 - (0.25 * low_2)), (1.0 + (0.6 * low_2)), (1.0 - (0.25 * low_2))));
                float _e41 = d_6;
                float _e51 = smin(_e41, ((length(e_7) - q_20.w) / (1.0 + (0.6 * low_2))), 18.0);
                d_6 = _e51;
            }
        }
    }
    vec4 sk_1 = col.sk;
    int _e58 = col.n;
    if ((_e58 > 0)) {
        vec3 r_15 = vec3(sk_1.w, 22.0, sk_1.w);
        vec3 e_8 = ((p_21 - sk_1.xyz) / r_15);
        float k0_ = length(e_8);
        float _e69 = d_6;
        float _e79 = smin(_e69, ((k0_ * (k0_ - 1.0)) / max(length((e_8 / r_15)), 0.0001)), 16.0);
        d_6 = _e79;
    }
    vec4 lr = col.lr;
    if ((lr.x > 0.5)) {
        float _e86 = pl_w(9u);
        bool loop_init_11 = true;
        while(true) {
            if (!loop_init_11) {
                int _e191 = k_13;
                k_13 = (_e191 + 1);
            }
            loop_init_11 = false;
            int _e89 = k_13;
            if ((_e89 < 5)) {
            } else {
                break;
            }
            {
                int _e93 = k_13;
                float an_1 = (_e86 + ((TAU * float(_e93)) / 5.0));
                vec3 dir_2 = vec3(cos(an_1), 0.0, sin(an_1));
                int _e104 = k_13;
                vec4 gh = col.lh[_e104];
                float _e109 = col.ln.x;
                float _e112 = col.ln.y;
                float lm = (0.5 * (_e109 + _e112));
                float _e118 = col.ln.x;
                vec3 A = ((dir_2 * _e118) + vec3(0.0, (gh.x + lr.z), 0.0));
                vec3 M = ((dir_2 * lm) + vec3(0.0, (gh.y + (0.5 * (lr.z + lr.w))), 0.0));
                float _e141 = col.ln.y;
                vec3 B = ((dir_2 * _e141) + vec3(0.0, (gh.z + lr.w), 0.0));
                float rm = (0.5 * (lr.x + lr.y));
                vec3 am = (M - A);
                float u1_ = clamp((dot((pc_3 - A), am) / max(dot(am, am), 1.0)), 0.0, 1.0);
                float _e163 = d_6;
                float _e172 = smin(_e163, (length(((pc_3 - A) - (am * u1_))) - mix(lr.x, rm, u1_)), 14.0);
                d_6 = _e172;
                vec3 mb = (B - M);
                float u2_ = clamp((dot((pc_3 - M), mb) / max(dot(mb, mb), 1.0)), 0.0, 1.0);
                float _e181 = d_6;
                float _e190 = smin(_e181, (length(((pc_3 - M) - (mb * u2_))) - mix(rm, lr.y, u2_)), 14.0);
                d_6 = _e190;
            }
        }
    }
    vec4 s0_1 = col.s0_;
    vec4 s1_1 = col.s1_;
    if ((s1_1.w > 0.0)) {
        vec3 ab_5 = (s1_1.xyz - s0_1.xyz);
        float u_21 = clamp((dot((p_21 - s0_1.xyz), ab_5) / max(dot(ab_5, ab_5), 1.0)), 0.0, 1.0);
        float _e212 = d_6;
        float _e223 = smin(_e212, (length(((p_21 - s0_1.xyz) - (ab_5 * u_21))) - mix(s0_1.w, s1_1.w, u_21)), 14.0);
        d_6 = _e223;
    }
    float _e224 = d_6;
    return _e224;
}

float pl_dome(vec3 p_22) {
    float hmax = 0.0;
    uint c_12 = 0u;
    vec3 b_16 = floor((p_22 - vec3(0.5)));
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            uint _e83 = c_12;
            c_12 = (_e83 + 1u);
        }
        loop_init_12 = false;
        uint _e9 = c_12;
        if ((_e9 < 8u)) {
        } else {
            break;
        }
        {
            uint _e12 = c_12;
            uint _e16 = c_12;
            uint _e22 = c_12;
            vec3 o_8 = vec3(float((_e12 & 1u)), float(((_e16 >> 1u) & 1u)), float((_e22 >> 2u)));
            vec3 cell_2 = (b_16 + o_8);
            uvec3 q_21 = uvec3(ivec3(cell_2));
            uint _e35 = pcg((q_21.z + 81u));
            uint _e37 = pcg((q_21.y ^ _e35));
            uint _e39 = pcg((q_21.x ^ _e37));
            vec3 jit = ((vec3(float((_e39 & 1023u)), float(((_e39 >> 10u) & 1023u)), float(((_e39 >> 20u) & 1023u))) * 0.00068426196) + vec3(0.15));
            uint _e59 = pcg(_e39);
            float sz = (0.7 + ((0.55 * float((_e59 & 1023u))) / 1023.0));
            vec3 e_9 = ((cell_2 + jit) - p_22);
            float _e71 = hmax;
            hmax = max(_e71, (sz * sqrt(clamp((1.0 - ((dot(e_9, e_9) * 1.7) / (sz * sz))), 0.0, 1.0))));
        }
    }
    float _e86 = hmax;
    return _e86;
}

vec3 pl_rot(int k_14, vec3 p_23) {
    if ((k_14 == 0)) {
        return (mat3x3(vec3(-0.0014, 0.9977, -0.0674), vec3(-0.2224, -0.066, -0.9727), vec3(-0.975, 0.0136, 0.222)) * p_23);
    }
    if ((k_14 == 1)) {
        return (mat3x3(vec3(-0.6616, 0.1124, 0.7414), vec3(-0.4826, -0.8205, -0.3063), vec3(0.5739, -0.5605, 0.5971)) * p_23);
    }
    return (mat3x3(vec3(-0.9891, -0.1223, 0.0816), vec3(0.0968, -0.9594, -0.2651), vec3(0.1107, -0.2543, 0.9608)) * p_23);
}

vec4 pl_col_sdf(inout PlCol col_1, vec3 p_24, float d0_, bool fine) {
    float d_7 = 0.0;
    float fray = 0.5;
    bool local_63 = false;
    bool local_64 = false;
    float a_23 = col_1.a;
    vec3 _e7 = col_1.C;
    float _e10 = col_1.grow;
    vec3 _e28 = pl_wind();
    vec3 q_22 = ((((p_24 - _e7) * vec3(1.0, (1.0 / _e10), 1.0)) - vec3(0.0, ((2.2 * a_23) + (10.0 * min(a_23, 1.5))), 0.0)) - (_e28 * (a_23 * 0.4)));
    vec3 _e36 = pl_rot(1, (q_22 * 0.018181818));
    float _e37 = gnoise3_(_e36);
    vec3 _e47 = pl_rot(2, ((q_22 * 0.04347826) + vec3(9.2, (-0.12 * a_23), 4.4)));
    float _e48 = gnoise3_(_e47);
    vec3 _e63 = pl_rot(0, (((q_22 * 0.027777778) + vec3(3.1, 0.0, 7.7)) + (0.3 * vec3((_e48 - 0.5)))));
    float _e64 = pl_dome(_e63);
    float _e68 = col_1.C.y;
    float hy = (p_24.y - _e68);
    float lump = (0.7 + (0.3 * smoothstep(15.0, 110.0, hy)));
    float soft = smoothstep(PL_SOFT0_, PL_SOFT1_, a_23);
    float crisp = (1.0 - (0.8 * soft));
    vec3 _e93 = pl_rot(1, ((q_22 * 0.071428575) + vec3(0.0, (-0.3 * a_23), 1.3)));
    float _e94 = pl_dome(_e93);
    float up_5 = smoothstep(25.0, 130.0, hy);
    d_7 = (d0_ - (((((((26.0 * (_e64 - 0.45)) * crisp) * (0.3 + (0.7 * up_5))) + (((6.0 + (6.0 * (1.0 - up_5))) * (_e94 - 0.45)) * (1.0 - (0.7 * soft)))) + ((18.0 + (8.0 * soft)) * (_e37 - 0.5))) + (8.0 * (_e48 - 0.5))) * lump));
    float ew = smoothstep(0.6, 0.82, _e48);
    float edge_2 = (mix(0.8, 3.5, ew) + (6.0 * (1.0 - smoothstep(0.0, 60.0, hy))));
    if (fine) {
        float _e157 = d_7;
        local_63 = (_e157 < 12.0);
    } else {
        local_63 = false;
    }
    bool _e161 = local_63;
    if (_e161) {
        local_64 = (soft < 0.99);
    } else {
        local_64 = false;
    }
    bool _e167 = local_64;
    if (_e167) {
        vec3 _e177 = pl_rot(2, ((q_22 * 0.18181819) + vec3(1.7, (-0.5 * a_23), -2.1)));
        float _e178 = pl_dome(_e177);
        float _e179 = d_7;
        d_7 = (_e179 - (((2.4 * (_e178 - 0.45)) * (1.0 - soft)) * lump));
        vec3 _e192 = pl_rot(0, (q_22 * 0.5555556));
        float _e199 = gnoise3_((_e192 + vec3(5.0, 1.0, (-0.8 * a_23))));
        fray = _e199;
        float _e200 = d_7;
        float _e201 = fray;
        d_7 = (_e200 - (((2.4 * (_e201 - 0.5)) * (1.0 - soft)) * (0.25 + (0.75 * ew))));
    }
    float _e215 = d_7;
    float _e221 = fray;
    return vec4(_e215, (_e64 * (0.45 + (0.55 * _e94))), edge_2, _e221);
}

vec2 pl_box(vec3 rd_9, vec3 lo_1, vec3 hi_1) {
    vec3 inv_1 = (vec3(1.0) / mix(rd_9, vec3(1e-6), lessThan(abs(rd_9), vec3(1e-6))));
    vec3 ta_3 = (lo_1 * inv_1);
    vec3 tb_1 = (hi_1 * inv_1);
    vec3 tmin = min(ta_3, tb_1);
    vec3 tmax_2 = max(ta_3, tb_1);
    return vec2(max(max(tmin.x, tmin.y), max(tmin.z, 0.0)), min(min(tmax_2.x, tmax_2.y), tmax_2.z));
}

float pl_shadow(vec3 o_2, vec3 L_1, float a_12, vec3 C_2, float j_2) {
    PlCol cs = PlCol(0, vec3(0.0), vec3(0.0), 0.0, 0.0, vec3(0.0), vec4[18](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0)), vec4(0.0), vec4(0.0), vec4(0.0), vec2(0.0), vec4(0.0), vec4[5](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0)));
    float tau_2 = 0.0;
    int i_19 = 0;
    float cgrow = ((1.0 + (0.012 * max((a_12 - 6.0), 0.0))) + (0.006 * max((a_12 - PL_SOFT0_), 0.0)));
    float _e21 = pl_w(5u);
    vec3 _e36 = pl_wind();
    vec3 ctop = ((C_2 + vec3(0.0, (5.0 + (((1.08 * _e21) * (1.0 + (0.006 * a_12))) * cgrow)), 0.0)) + (_e36 * a_12));
    vec3 _e48 = pl_ray_seg(L_1, ((C_2 - vec3(0.0, 30.0, 0.0)) - o_2), (ctop - o_2), 0.0, 1.0);
    if ((_e48.x > ((230.0 * cgrow) + 60.0))) {
        return 1.0;
    }
    PlCol _e56 = pl_column(a_12, C_2);
    cs = _e56;
    int _e59 = cs.n;
    if ((_e59 == 0)) {
        return 1.0;
    }
    vec3 _e64 = cs.lo;
    vec3 _e67 = cs.hi;
    vec2 _e69 = pl_box(L_1, (_e64 - o_2), (_e67 - o_2));
    if ((_e69.y <= _e69.x)) {
        return 1.0;
    }
    float dt_2 = ((_e69.y - _e69.x) / float(10));
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e102 = i_19;
            i_19 = (_e102 + 1);
        }
        loop_init_13 = false;
        int _e84 = i_19;
        if ((_e84 < 10)) {
        } else {
            break;
        }
        {
            float _e86 = tau_2;
            int _e88 = i_19;
            float _e95 = pl_col_base(cs, (o_2 + (L_1 * (_e69.x + ((float(_e88) + j_2) * dt_2)))));
            tau_2 = (_e86 + clamp((0.35 - (_e95 / 30.0)), 0.0, 1.0));
        }
    }
    float thin = (1.0 - (0.85 * smoothstep(PL_SOFT0_, 34.0, a_12)));
    float _e112 = tau_2;
    return exp(((((-(_e112) * dt_2) * 0.03) * thin) * smoothstep(0.3, 1.5, a_12)));
}

float pl_gref(float r_6, vec3 me, vec3 C_3, float dme) {
    return mix(0.0, (me.y - C_3.y), smoothstep(0.0, max(dme, 1.0), r_6));
}

vec2 pl_dust(vec3 p_25, vec3 C_4, float a_13, vec3 me_1, float dme_1, float side, vec4 loc) {
    bool local_65 = false;
    vec3 q_23 = (p_25 - C_4);
    float r_16 = length(q_23.xz);
    vec4 _e12 = _group_0_binding_4_fs.camera_position;
    vec3 w_10 = (p_25 + _e12.xyz);
    float _e16 = pl_gref(r_16, me_1, C_4, dme_1);
    vec2 _e17 = pl_land(q_23.xz, _e16);
    vec2 dl = (q_23.xz - loc.xy);
    float h_8 = ((q_23.y - _e17.x) - (loc.z * exp((-(dot(dl, dl)) / loc.w))));
    float sh_1 = _e17.y;
    if (!((h_8 > 70.0))) {
        local_65 = (h_8 < -4.0);
    } else {
        local_65 = true;
    }
    bool _e41 = local_65;
    if (_e41) {
        return vec2(0.0, h_8);
    }
    float rf = (PL_V * a_13);
    float _e57 = gnoise3_(((w_10 * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, (-1.2 * a_13), 0.0)));
    float _e66 = gnoise3_(((w_10 * 0.2857143) + vec3(5.0, (-2.0 * a_13), 1.0)));
    float s_16 = (((((rf - r_16) + ((_e57 - 0.5) * 14.0)) + ((_e66 - 0.5) * 5.0)) - (0.25 * max(h_8, 0.0))) - (22.0 * sh_1));
    if ((s_16 < -3.0)) {
        return vec2(0.0, h_8);
    }
    float since = (max(s_16, 0.0) / PL_V);
    float _e102 = gnoise3_(((w_10 * 0.02631579) + vec3(0.0, (-0.3 * a_13), 9.0)));
    float rise_1 = ((1.0 + (0.8 * smoothstep(0.0, 25.0, s_16))) - (0.7 * smoothstep(30.0, 140.0, s_16)));
    float hw_1 = (((((7.0 + (0.009 * r_16)) * rise_1) * (0.35 + (1.2 * _e57))) * (0.6 + (0.8 * _e102))) + (1.5 * min(since, 6.0)));
    float up_6 = (smoothstep(hw_1, (hw_1 * 0.35), h_8) * smoothstep(-4.0, 0.0, h_8));
    float lead_1 = smoothstep(-3.0, 1.5, s_16);
    float wall_1 = (((1.6 * exp((-(s_16) / (9.0 + (0.015 * r_16))))) * (0.75 + (0.25 * side))) * (1.0 - (0.6 * sh_1)));
    float haze_3 = (((0.009 * exp((-(since) / 2.5))) + (0.0025 * exp((-(since) / 6.0)))) * (0.5 + _e66));
    float mid_1 = smoothstep(70.0, 230.0, r_16);
    float low_3 = (((((0.22 * (1.0 - (0.45 * sh_1))) * exp((-(since) / 3.0))) * smoothstep(0.0, 30.0, s_16)) * exp((-(max(h_8, 0.0)) / (2.5 + (2.0 * _e57))))) * smoothstep(0.35, 0.7, _e102));
    return vec2((((((((wall_1 * clamp(((1.5 * _e57) + (0.25 * _e66)), 0.0, 1.0)) * (0.35 + (1.3 * _e102))) + (haze_3 * (1.0 - (0.4 * sh_1)))) * up_6) + low_3) * lead_1) * mid_1), h_8);
}

PlChunk pl_chunk(int i_20, float a_14, float eka, vec3 C_5) {
    PlChunk o_3 = PlChunk(vec3(0.0), vec3(0.0), 0.0, 0.0);
    uint b_17 = (PL_DB + (PL_DW * uint(i_20)));
    float _e12 = pl_w((b_17 + 5u));
    float tau_6 = (a_14 - _e12);
    float _e17 = pl_w((b_17 + 6u));
    o_3.s = _e17;
    o_3.live = 0.0;
    if ((tau_6 <= 0.0)) {
        PlChunk _e22 = o_3;
        return _e22;
    }
    float _e23 = pl_w(b_17);
    float _e26 = pl_w((b_17 + 1u));
    vec3 dir_3 = vec3(_e23, 0.0, _e26);
    float _e31 = pl_w((b_17 + 3u));
    float _e34 = pl_w((b_17 + 4u));
    float _e38 = pl_w((b_17 + 7u));
    float ek = (eka * _e38);
    float e_10 = ((1.0 - ek) / 0.06);
    float _e47 = pl_w((b_17 + 2u));
    o_3.p = ((C_5 + (dir_3 * (_e47 + (_e31 * e_10)))) + vec3(0.0, ((2.0 + (_e34 * e_10)) - ((9.8 * (tau_6 - e_10)) / 0.06)), 0.0));
    o_3.v = ((dir_3 * (_e31 * ek)) + vec3(0.0, (((_e34 + (9.8 / 0.06)) * ek) - (9.8 / 0.06)), 0.0));
    o_3.live = 1.0;
    PlChunk _e77 = o_3;
    return _e77;
}

float pl_chunk_up(PlChunk ch, vec3 C_6, vec3 me_2, float dme_2) {
    float gref_1 = 0.0;
    float r_17 = length((ch.p - C_6).xz);
    float _e9 = pl_gref(r_17, me_2, C_6, dme_2);
    gref_1 = (C_6.y + _e9);
    float _e14 = gref_1;
    float _e17 = pl_w(2051u);
    if ((ch.p.y < (max(_e14, (C_6.y + _e17)) + 3.0))) {
        float _e27 = gref_1;
        vec2 _e30 = pl_land((ch.p - C_6).xz, (_e27 - C_6.y));
        gref_1 = (C_6.y + _e30.x);
    }
    float _e33 = gref_1;
    float _e36 = gref_1;
    return smoothstep((_e33 - 1.0), (_e36 + 2.0), ch.p.y);
}

float ss_star_t(int i_21) {
    return (SS_STAR1_ + (1.1499999 * float(i_21)));
}

bool ss_soft() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].w;
    return ((uint((_e4 + 0.01)) & 2u) != 0u);
}

vec3 ss_sun() {
    float _e1 = pl_w(14u);
    return vec3((cos(_e1) * cos(0.165)), sin(0.165), (sin(_e1) * cos(0.165)));
}

float ss_level(float t_7) {
    float l_1 = 0.0;
    int i_22 = 0;
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e19 = i_22;
            i_22 = (_e19 + 1);
        }
        loop_init_14 = false;
        int _e5 = i_22;
        if ((_e5 < 6)) {
        } else {
            break;
        }
        {
            float _e8 = l_1;
            int _e9 = i_22;
            float _e10 = ss_star_t(_e9);
            int _e13 = i_22;
            float _e14 = ss_star_t(_e13);
            l_1 = (_e8 + smoothstep((_e10 - 0.05), (_e14 + 0.9), t_7));
        }
    }
    float _e22 = l_1;
    return _e22;
}

float ss_hold(float t_8, float l_2) {
    return (pow(clamp((l_2 / 6.0), 0.0, 1.0), 0.8) * (1.0 - smoothstep(51.0, 57.5, t_8)));
}

float ss_beat(float t_9) {
    float b_8 = 0.0;
    int i_23 = 0;
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            int _e55 = i_23;
            i_23 = (_e55 + 1);
        }
        loop_init_15 = false;
        int _e5 = i_23;
        if ((_e5 < 7)) {
        } else {
            break;
        }
        {
            int _e8 = i_23;
            float _e9 = ss_star_t(_e8);
            int _e11 = i_23;
            float t0_2 = ((_e11 == 6) ? SS_PEEL : _e9);
            float s_17 = (t_9 - t0_2);
            if ((s_17 > -0.05)) {
                int _e18 = i_23;
                float k_20 = (0.55 + (0.09 * float(_e18)));
                bool _e24 = ss_soft();
                if (_e24) {
                    float _e25 = b_8;
                    b_8 = (_e25 + (((0.35 * k_20) * smoothstep(-0.05, 0.4, s_17)) * exp((-(max((s_17 - 0.4), 0.0)) / 1.2))));
                } else {
                    float _e42 = b_8;
                    b_8 = (_e42 + ((k_20 * smoothstep(-0.05, 0.03, s_17)) * exp((-(max(s_17, 0.0)) / 0.45))));
                }
            }
        }
    }
    float _e58 = b_8;
    return _e58;
}

float ss_sun_r(float t_10) {
    float _e1 = ss_level(t_10);
    float _e6 = ss_beat(t_10);
    return ((0.03 + (0.011 * _e1)) + (0.008 * _e6));
}

vec3 ss_sunset(vec3 rd_10) {
    vec3 c_13 = vec3(0.0);
    vec3 _e1 = ss_sun();
    float e_11 = rd_10.y;
    float h_9 = max(e_11, 0.0);
    c_13 = mix(vec3(1.25, 0.62, 0.3), vec3(1.08, 0.46, 0.38), smoothstep(0.0, 0.07, h_9));
    vec3 _e18 = c_13;
    c_13 = mix(_e18, vec3(0.88, 0.33, 0.52), smoothstep(0.05, 0.19, h_9));
    vec3 _e27 = c_13;
    c_13 = mix(_e27, vec3(0.52, 0.4, 0.72), smoothstep(0.16, 0.4, h_9));
    vec3 _e36 = c_13;
    c_13 = mix(_e36, vec3(0.19, 0.12, 0.38), smoothstep(0.36, 0.98, h_9));
    vec3 fl_1 = normalize((vec3(rd_10.x, 0.0, rd_10.z) + vec3(1e-5, 0.0, 0.0)));
    float cs_1 = max(dot(fl_1, normalize(vec3(_e1.x, 0.0, _e1.z))), 0.0);
    vec3 _e63 = c_13;
    c_13 = (_e63 + (((vec3(1.1, 0.5, 0.18) * pow(cs_1, 6.0)) * exp((-(h_9) * 5.0))) * 0.8));
    if ((e_11 < 0.0)) {
        vec3 _e81 = c_13;
        c_13 = mix(_e81, vec3(0.55, 0.34, 0.44), smoothstep(0.0, -0.3, e_11));
    }
    vec3 _e90 = c_13;
    return _e90;
}

vec4 ss_clouds(vec3 rd_11, float t_11) {
    if ((rd_11.y < 0.015)) {
        return vec4(0.0);
    }
    vec3 _e7 = ss_sun();
    float _e11 = _group_0_binding_4_fs.camera_position.y;
    float tp_1 = ((1050.0 - _e11) / rd_11.y);
    if ((tp_1 <= 0.0)) {
        return vec4(0.0);
    }
    vec4 _e22 = _group_0_binding_4_fs.camera_position;
    vec4 _e26 = _group_0_binding_4_fs.camera_position;
    vec2 base_3 = (((_e22.xz - (floor((_e26.xz / vec2(20000.0))) * 20000.0)) + (rd_11.xz * tp_1)) + vec2((t_11 * 6.0), (t_11 * 2.0)));
    vec2 q_24 = vec2(((base_3.x * cos(0.6)) - (base_3.y * sin(0.6))), ((base_3.x * sin(0.6)) + (base_3.y * cos(0.6))));
    vec2 wq = (q_24 / vec2(2600.0, 1100.0));
    float _e70 = gnoise2_(((wq * 1.7) + vec2(3.1, 0.4)));
    float _e77 = gnoise2_(((wq * 1.7) + vec2(-1.2, 5.5)));
    vec2 warp = (vec2(_e70, _e77) - vec2(0.5));
    float _e85 = gfbm2_((wq + (warp * 0.8)));
    float _e95 = gnoise2_(((q_24 / vec2(500.0, 300.0)) + (warp * 2.0)));
    float n_8 = ((_e85 * 0.75) + (_e95 * 0.25));
    float den_3 = ((smoothstep(0.47, 0.72, n_8) * smoothstep(0.015, 0.12, rd_11.y)) * exp((-(tp_1) / 26000.0)));
    if ((den_3 <= 0.001)) {
        return vec4(0.0);
    }
    float cs_2 = pow(max(dot(rd_11, _e7), 0.0), 3.0);
    vec3 under = mix(vec3(1.05, 0.42, 0.62), vec3(1.5, 0.82, 0.42), cs_2);
    vec3 shade = mix(vec3(0.42, 0.26, 0.55), under, smoothstep(0.5, 0.8, n_8));
    return vec4(shade, (den_3 * 0.85));
}

vec3 ss_sky_sun(vec3 rd_12, float t_12) {
    vec3 _e2 = ss_sun();
    float th_1 = acos(clamp(dot(rd_12, _e2), -1.0, 1.0));
    float _e8 = ss_sun_r(t_12);
    float sunk = smoothstep(-0.015, 0.05, rd_12.y);
    float disc = (smoothstep(_e8, (_e8 * 0.93), th_1) * mix(0.55, 1.0, sunk));
    float _e20 = ss_beat(t_12);
    float glow_3 = ((exp((-(th_1) / (0.11 + (0.6 * _e8)))) * (0.45 + (0.35 * _e20))) + (0.18 * exp((-(th_1) / 0.45))));
    return (((vec3(2.6, 1.75, 0.95) * disc) * (1.0 + (0.4 * _e20))) + (vec3(1.4, 0.6, 0.3) * glow_3));
}

vec3 ss_grade(vec3 c_14, float dist, vec3 rd_13, float s_5) {
    vec3 g = vec3(0.0);
    float _e4 = luminance(c_14);
    vec3 tone_1 = mix(vec3(0.56, 0.42, 0.88), vec3(1.16, 0.9, 0.68), smoothstep(0.015, 0.33, _e4));
    float _e20 = _group_0_binding_4_fs.sun.y;
    float night = smoothstep(0.0, -0.25, _e20);
    vec3 warmed = mix(c_14, (vec3(_e4) * vec3(1.35, 0.95, 0.72)), 0.25);
    g = (((warmed * tone_1) * (1.08 + (1.4 * night))) + vec3(0.012, 0.008, 0.022));
    vec3 _e49 = ss_sunset(normalize(vec3(rd_13.x, 0.03, rd_13.z)));
    float level = (1.0 - smoothstep(0.08, 0.45, -(rd_13.y)));
    vec3 _e57 = g;
    g = mix(_e57, (_e49 * 0.8), (((1.0 - exp((-(dist) / 2600.0))) * 0.55) * level));
    vec3 _e70 = g;
    return mix(c_14, _e70, s_5);
}

float ss_star2_(vec2 p0_2) {
    vec2 p_26 = vec2(0.0);
    vec2 k1_ = vec2(0.809017, -0.58778524);
    vec2 k2_ = vec2(-(k1_.x), k1_.y);
    p_26 = vec2(abs(p0_2.x), p0_2.y);
    vec2 _e13 = p_26;
    vec2 _e14 = p_26;
    p_26 = (_e13 - ((2.0 * max(dot(k1_, _e14), 0.0)) * k1_));
    vec2 _e22 = p_26;
    vec2 _e23 = p_26;
    p_26 = (_e22 - ((2.0 * max(dot(k2_, _e23), 0.0)) * k2_));
    float _e32 = p_26.x;
    float _e35 = p_26.y;
    p_26 = vec2(abs(_e32), (_e35 - 1.0));
    vec2 ba = ((SS_IN_K * vec2(-(k1_.y), k1_.x)) - vec2(0.0, 1.0));
    vec2 _e49 = p_26;
    float h_10 = clamp((dot(_e49, ba) / dot(ba, ba)), 0.0, 1.0);
    vec2 _e56 = p_26;
    float _e61 = p_26.y;
    float _e65 = p_26.x;
    return (length((_e56 - (ba * h_10))) * sign(((_e61 * ba.x) - (_e65 * ba.y))));
}

vec4 ss_hud_geom() {
    vec4 _e2 = _group_0_binding_4_fs.resolution;
    vec2 res = _e2.xy;
    float rh_2 = (0.03 * res.y);
    return vec4(rh_2, (2.45 * rh_2), (0.078 * res.y), ((res.x - (0.055 * res.y)) - rh_2));
}

vec3 ss_white(vec2 p_27) {
    return (vec3(1.0, 0.97, 0.95) * (0.94 + (0.06 * (1.0 - length(p_27)))));
}

vec4 ss_hud_star(vec2 q_9, float rh, float lit_1, float ti, float t_13, float ol, float hal) {
    bool local_66 = false;
    bool local_67 = false;
    bool local_68 = false;
    float a_15 = 0.0;
    vec3 rgb = vec3(0.0);
    float cell_3 = (rh / SS_CELLS);
    vec2 qc = ((floor((q_9 / vec2(cell_3))) + vec2(0.5)) * cell_3);
    vec2 p_29 = (vec2(qc.x, -(qc.y)) / vec2(rh));
    float _e22 = ss_star2_(p_29);
    float s_18 = clamp(((t_13 - ti) / 0.22), 0.0, 1.0);
    float grow_1 = ((s_18 * (1.0 + (0.6 * (1.0 - s_18)))) * 1.15);
    if ((_e22 < 0.0)) {
        local_66 = (length(p_29) < (grow_1 * 1.2));
    } else {
        local_66 = false;
    }
    bool _e45 = local_66;
    float fill = ((_e45 ? 1.0 : 0.0) * lit_1);
    if ((_e22 >= 0.0)) {
        local_67 = (_e22 < 0.09583333);
    } else {
        local_67 = false;
    }
    bool _e57 = local_67;
    float edge_3 = (_e57 ? 1.0 : 0.0);
    float _e65 = ss_star2_((p_29 + vec2(-0.125, 0.125)));
    if ((_e65 < 0.0)) {
        local_68 = (_e22 >= 0.0);
    } else {
        local_68 = false;
    }
    bool _e73 = local_68;
    float shadow = (_e73 ? 0.35 : 0.0);
    a_15 = max((max((edge_3 * 0.92), shadow) * ol), ((_e22 < 0.0) ? 0.5 : 0.0));
    float _e92 = a_15;
    rgb = (vec3(0.035, 0.028, 0.05) * _e92);
    if ((_e22 < 0.0)) {
        vec3 _e101 = ss_white(p_29);
        rgb = mix(vec3(0.0175, 0.015, 0.025), _e101, fill);
        a_15 = mix(0.5, 1.0, fill);
    }
    float _e112 = ss_star2_((vec2(q_9.x, -(q_9.y)) / vec2(rh)));
    float halo = ((hal * exp((-(max(_e112, 0.0)) * 4.0))) * ((_e22 < 0.0) ? 0.0 : 1.0));
    vec3 _e126 = rgb;
    rgb = (_e126 + (vec3(1.0, 0.9, 0.95) * halo));
    float _e133 = a_15;
    a_15 = max(_e133, min(halo, 1.0));
    vec3 _e137 = rgb;
    float _e138 = a_15;
    return vec4(_e137, _e138);
}

float ss_wind(float t_14) {
    float x_13 = clamp(((t_14 - SS_GATHER) / 0.48000002), 0.0, 1.0);
    return ((x_13 * x_13) * (1.6 - (0.6 * x_13)));
}

vec3 ss_gather(float t_15) {
    float _e1 = ss_wind(t_15);
    return vec3(0.0, (0.07 * _e1), (1.0 - (0.15 * _e1)));
}

float ss_recoil(float x_9) {
    if ((x_9 <= 0.0)) {
        return 0.0;
    }
    return (exp((-(x_9) / 0.07)) * sin((x_9 * 19.6)));
}

float ss_blink(float t_16) {
    if ((t_16 < SS_BLINK0_)) {
        return 1.0;
    }
    float u_22 = (t_16 - SS_BLINK0_);
    bool _e6 = ss_soft();
    if (_e6) {
        float breath = (1.0 - ((0.55 * smoothstep(0.0, 0.6, u_22)) * (0.5 - (0.5 * cos(((TAU * u_22) / 1.3))))));
        return (breath * (1.0 - smoothstep(21.7, 22.5, t_16)));
    }
    float ph = ((u_22 * 2.3) + ((0.11 * u_22) * u_22));
    float fw = (0.04 * (2.3 + (0.22 * u_22)));
    if ((ph >= SS_BLINK_LAST)) {
        return (1.0 - smoothstep((SS_BLINK_LAST - fw), (SS_BLINK_LAST + fw), ph));
    }
    float f_27 = fract(ph);
    float off_2 = (smoothstep((0.3 - fw), (0.3 + fw), f_27) * (1.0 - smoothstep((0.75 - fw), (0.75 + fw), f_27)));
    return (1.0 - off_2);
}

vec4 ss_hud(vec2 px_2, float t_17) {
    bool local_69 = false;
    bool local_70 = false;
    vec4 out_ = vec4(0.0);
    int i_24 = 0;
    vec2 c_15 = vec2(0.0);
    float dim_2 = 0.0;
    bool local_71 = false;
    bool local_72 = false;
    vec2 q_10 = vec2(0.0);
    float lit_2 = 0.0;
    bool local_73 = false;
    float hal_1 = 0.0;
    vec4 st = vec4(0.0);
    vec4 _e2 = ss_hud_geom();
    float rh_3 = _e2.x;
    float fade = (smoothstep(SS_HUD, 0.8, t_17) * (1.0 - smoothstep(SS_BLINK1_, SS_HUD_GONE, t_17)));
    if (!((fade <= 0.0))) {
        local_69 = (px_2.y > (_e2.z + (2.8 * rh_3)));
    } else {
        local_69 = true;
    }
    bool _e25 = local_69;
    if (!(_e25)) {
        local_70 = (px_2.x < ((_e2.w - (5.0 * _e2.y)) - (2.5 * rh_3)));
    } else {
        local_70 = true;
    }
    bool _e40 = local_70;
    if (_e40) {
        return vec4(0.0);
    }
    float _e43 = ss_wind(t_17);
    float tau_7 = (t_17 - SS_PEEL);
    float _e46 = ss_blink(t_17);
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            int _e229 = i_24;
            i_24 = (_e229 + 1);
        }
        loop_init_16 = false;
        int _e52 = i_24;
        if ((_e52 < 6)) {
        } else {
            break;
        }
        {
            int _e56 = i_24;
            c_15 = vec2((_e2.w - (float((5 - _e56)) * _e2.y)), _e2.z);
            dim_2 = 1.0;
            int _e68 = i_24;
            if ((_e68 > 0)) {
                local_71 = (t_17 > SS_GATHER);
            } else {
                local_71 = false;
            }
            bool _e76 = local_71;
            if (_e76) {
                local_72 = (tau_7 < 0.8);
            } else {
                local_72 = false;
            }
            bool _e82 = local_72;
            if (_e82) {
                int _e83 = i_24;
                float x_14 = (tau_7 - (0.022 * float((_e83 - 1))));
                float _e90 = ss_recoil(x_14);
                int _e92 = i_24;
                float rc_1 = ((_e90 * rh_3) * (0.5 - (0.06 * float((_e92 - 1)))));
                vec2 _e101 = c_15;
                c_15 = (_e101 + (vec2(0.3, 1.0) * rc_1));
                dim_2 = (1.0 - (0.3 * ((x_14 > 0.0) ? exp((-(max(x_14, 0.0)) / 0.09)) : _e43)));
            }
            vec2 _e120 = c_15;
            q_10 = (px_2 - _e120);
            vec2 _e123 = q_10;
            if ((length(_e123) > (2.4 * rh_3))) {
                continue;
            }
            int _e128 = i_24;
            float _e131 = ss_star_t((5 - _e128));
            lit_2 = smoothstep(_e131, (_e131 + 0.02), t_17);
            int _e136 = i_24;
            if ((_e136 == 0)) {
                local_73 = (t_17 >= SS_PEEL);
            } else {
                local_73 = false;
            }
            bool gone = local_73;
            hal_1 = 0.0;
            if (gone) {
                lit_2 = 0.0;
            } else {
                int _e148 = i_24;
                if ((_e148 == 0)) {
                    vec3 _e151 = ss_gather(t_17);
                    vec2 _e152 = q_10;
                    q_10 = ((_e152 - (_e151.xy * rh_3)) / vec2(_e151.z));
                    bool _e161 = ss_soft();
                    hal_1 = ((0.35 * _e43) * (_e161 ? 0.5 : 1.0));
                }
            }
            float _e166 = lit_2;
            lit_2 = (_e166 * _e46);
            bool _e181 = ss_soft();
            float fl_2 = (gone ? 0.0 : ((exp((-(max((t_17 - _e131), 0.0)) / 0.45)) * smoothstep((_e131 - 0.02), (_e131 + 0.04), t_17)) * (_e181 ? 0.35 : 1.0)));
            vec2 _e188 = q_10;
            float _e189 = lit_2;
            float _e193 = lit_2;
            float _e197 = hal_1;
            vec4 _e199 = ss_hud_star(_e188, rh_3, _e189, _e131, t_17, 1.0, (((fl_2 * 0.9) + (0.12 * _e193)) + _e197));
            st = _e199;
            vec4 _e201 = st;
            float _e203 = dim_2;
            float _e206 = st.w;
            st = vec4((_e201.xyz * _e203), _e206);
            vec4 _e208 = out_;
            float _e211 = st.w;
            vec4 _e215 = st;
            float _e219 = out_.w;
            float _e221 = st.w;
            float _e223 = out_.w;
            out_ = vec4(((_e208.xyz * (1.0 - _e211)) + _e215.xyz), (_e219 + (_e221 * (1.0 - _e223))));
        }
    }
    vec4 _e232 = out_;
    return (_e232 * fade);
}

SsCam ss_cam() {
    SsCam c_16 = SsCam(vec3(0.0), vec3(0.0), vec3(0.0), 0.0);
    mat4x4 _e4 = _group_0_binding_4_fs.inverse_view;
    c_16.fwd = -(normalize((_e4 * vec4(0.0, 0.0, 1.0, 0.0)).xyz));
    mat4x4 _e17 = _group_0_binding_4_fs.inverse_view;
    c_16.right = normalize((_e17 * vec4(1.0, 0.0, 0.0, 0.0)).xyz);
    mat4x4 _e29 = _group_0_binding_4_fs.inverse_view;
    c_16.up = normalize((_e29 * vec4(0.0, 1.0, 0.0, 0.0)).xyz);
    float _e42 = _group_0_binding_4_fs.resolution.y;
    float _e48 = _group_0_binding_4_fs.view_params.w;
    c_16.fpx = ((0.5 * _e42) / tan((0.5 * _e48)));
    SsCam _e53 = c_16;
    return _e53;
}

vec3 ss_cam_dir(vec2 uvp) {
    vec3 _e2 = world_offset(uvp, RAY_DEPTH);
    return normalize(_e2);
}

SsDock ss_dock(vec3 S, SsCam cam_6) {
    SsDock o_4 = SsDock(vec3(0.0), vec2(0.0), 0.0);
    vec3 v_6 = vec3(0.0);
    vec4 _e5 = _group_0_binding_4_fs.resolution;
    vec2 res_1 = _e5.xy;
    float dS = max(length(S), 1.0);
    v_6 = (S / vec3(dS));
    vec3 _e13 = v_6;
    float c_34 = dot(_e13, cam_6.fwd);
    if ((c_34 < 0.3)) {
        vec3 _e18 = v_6;
        v_6 = normalize((_e18 + ((cam_6.fwd * (0.3 - c_34)) * 1.5)));
    }
    vec3 _e27 = v_6;
    float D = max(dot((_e27 * dS), cam_6.fwd), 1.0);
    float _e35 = pl_w(10u);
    vec4 _e39 = ss_hud_geom();
    o_4.rt = clamp(((_e35 * cam_6.fpx) / D), (0.5 * _e39.x), (0.4 * res_1.y));
    float _e48 = o_4.rt;
    vec2 m_6 = vec2((1.15 * _e48));
    vec3 _e53 = v_6;
    vec3 _e55 = project_rel((_e53 * dS));
    o_4.tg = clamp((_e55.xy * res_1), m_6, (res_1 - m_6));
    vec2 _e61 = o_4.tg;
    vec3 _e63 = ss_cam_dir((_e61 / res_1));
    o_4.P = ((_e63 * D) / vec3(max(dot(_e63, cam_6.fwd), 0.05)));
    SsDock _e72 = o_4;
    return _e72;
}

vec4 ss_fly_at(float t_18, vec2 c0_, float rh_1, vec2 tg, float rt) {
    vec2 n_3 = vec2(0.0);
    vec4 _e7 = _group_0_binding_4_fs.resolution;
    vec2 res_2 = _e7.xy;
    vec3 _e10 = ss_gather(SS_PEEL);
    vec2 a0_ = (c0_ + (_e10.xy * rh_1));
    float side_1 = ((tg.x < c0_.x) ? -1.0 : 1.0);
    vec2 kick = (vec2((side_1 * 2.0), -0.75) * rh_1);
    float jt = clamp(((t_18 - SS_PEEL) / SS_JOLT), 0.0, 1.0);
    float je = (1.0 - pow((1.0 - jt), 2.2));
    vec2 jo = (vec2((side_1 * 0.3), -0.62) * rh_1);
    float tau_8 = max((t_18 - SS_GO), 0.0);
    float fj = (min(((1.0 - exp((-(tau_8) / 0.08))) / 0.9980695), 1.0) * smoothstep(0.0, 0.06, tau_8));
    float ut = clamp(((t_18 - SS_GO) / 1.9900007), 0.0, 1.0);
    float w_11 = (1.0 - pow((1.0 - ut), 1.4));
    float et = ((w_11 * w_11) * (3.0 - (2.0 * w_11)));
    vec2 h_11 = (a0_ + kick);
    vec2 dv_1 = (tg - h_11);
    n_3 = (vec2(-(dv_1.y), dv_1.x) / vec2(max(length(dv_1), 1.0)));
    vec2 _e88 = n_3;
    if ((dot(_e88, ((0.5 * res_2) - (0.5 * (h_11 + tg)))) < 0.0)) {
        vec2 _e98 = n_3;
        n_3 = -(_e98);
    }
    vec2 _e105 = n_3;
    vec2 c_35 = (((a0_ + mix((jo * je), kick, fj)) + (dv_1 * et)) + ((_e105 * min((0.18 * length(dv_1)), (0.18 * res_2.y))) * sin((3.1415927 * et))));
    float rj = (rh_1 * mix(mix(_e10.z, 1.34, je), 1.3, fj));
    return vec4(c_35, exp(mix(log(rj), log(rt), pow(et, 1.15))), et);
}

float ss_bump(float tau_3, float tau0_) {
    float x_15 = (max(tau_3, 0.0) / tau0_);
    return ((x_15 * x_15) * exp((2.0 * (1.0 - x_15))));
}

SsFly ss_fly(float t_19, vec3 C_7) {
    SsFly f_9 = SsFly(vec2(0.0), 0.0, 0.0, 0.0, vec2(0.0), 0.0, 0.0, 0.0, 0.0, vec3(0.0), 0.0);
    bool local_74 = false;
    vec4 _e3 = ss_hud_geom();
    vec4 _e6 = _group_0_binding_4_fs.resolution;
    vec2 res_3 = _e6.xy;
    vec2 c0_1 = vec2((_e3.w - (5.0 * _e3.y)), _e3.z);
    SsCam _e15 = ss_cam();
    vec3 _e17 = pl_head(SS_STATION);
    SsDock _e19 = ss_dock((_e17 + C_7), _e15);
    float D_1 = max(dot(_e19.P, _e15.fwd), 1.0);
    vec2 tg_1 = _e19.tg;
    float rt_2 = _e19.rt;
    vec4 _e28 = ss_fly_at(t_19, c0_1, _e3.x, tg_1, rt_2);
    vec4 _e32 = ss_fly_at((t_19 - 0.011111111), c0_1, _e3.x, tg_1, rt_2);
    f_9.c = _e28.xy;
    f_9.r = _e28.z;
    f_9.e = _e28.w;
    vec2 vel = ((_e28.xy - _e32.xy) * 90.0);
    float sp = length(vel);
    f_9.dir = ((sp > 1.0) ? (vel / vec2(max(sp, 0.001))) : vec2(0.0, -1.0));
    float tau_9 = (t_19 - SS_GO);
    f_9.sm = ((1.1 * smoothstep(0.0, 0.03, tau_9)) * (1.0 - smoothstep(0.05, 0.1, tau_9)));
    float jt_1 = clamp(((t_19 - SS_PEEL) / SS_JOLT), 0.0, 1.0);
    float _e77 = f_9.sm;
    f_9.sm = max(_e77, ((0.55 * sin((3.1415927 * pow(jt_1, 0.7)))) * step(t_19, SS_GO)));
    float _e91 = f_9.sm;
    float _e97 = ss_bump((tau_9 - 0.04), 0.035);
    float _e102 = f_9.r;
    f_9.sk = (((1.0 + _e91) - (0.07 * _e97)) + min(((sp / max(_e102, 1.0)) * 0.004), 0.05));
    float ur = clamp((tau_9 / 1.9900007), 0.0, 1.0);
    float side_2 = ((tg_1.x < c0_1.x) ? -1.0 : 1.0);
    f_9.roll = ((side_2 * TAU) * pow((1.0 - ur), 3.0));
    float _e135 = f_9.sm;
    f_9.ol = ((1.0 - smoothstep(SS_GO, 8.759999, t_19)) * (1.0 - ((0.8 * _e135) / 1.25)));
    bool _e143 = ss_soft();
    bool _e147 = ss_soft();
    if (_e147) {
        local_74 = (t_19 < SS_GO);
    } else {
        local_74 = false;
    }
    bool _e153 = local_74;
    float hot_2 = ((_e143 ? 0.35 : 1.0) * (_e153 ? 0.75 : 1.0));
    bool _e159 = ss_soft();
    float _e181 = f_9.e;
    f_9.hal = ((mix((0.35 * (_e159 ? 0.5 : 1.0)), (0.9 * hot_2), clamp(((t_19 - SS_PEEL) / SS_JOLT), 0.0, 1.0)) * exp((-(max(tau_9, 0.0)) / 0.3))) + (0.12 * (1.0 - _e181)));
    vec2 _e189 = f_9.c;
    vec3 _e191 = ss_cam_dir((_e189 / res_3));
    vec2 _e194 = f_9.c;
    vec3 _e196 = ss_cam_dir((_e194 / res_3));
    f_9.O = ((_e191 * D_1) / vec3(max(dot(_e196, _e15.fwd), 0.05)));
    float _e205 = f_9.r;
    f_9.R = ((_e205 * D_1) / _e15.fpx);
    SsFly _e209 = f_9;
    return _e209;
}

vec4 ss_fly_draw(vec2 px_3, float t_20, SsFly f_10) {
    vec2 q_11 = vec2(0.0);
    q_11 = ((px_3 - f_10.c) + ((f_10.dir * f_10.r) * f_10.sm));
    vec2 _e12 = q_11;
    if ((length(_e12) > ((2.6 * f_10.r) * f_10.sk))) {
        return vec4(0.0);
    }
    vec2 pr = vec2(-(f_10.dir.y), f_10.dir.x);
    vec2 _e29 = q_11;
    vec2 _e36 = q_11;
    q_11 = (((f_10.dir * dot(_e29, f_10.dir)) / vec2(f_10.sk)) + ((pr * dot(_e36, pr)) * sqrt(f_10.sk)));
    float cr_1 = cos(f_10.roll);
    float sr = sin(f_10.roll);
    float _e48 = q_11.x;
    float _e51 = q_11.y;
    float _e56 = q_11.x;
    float _e59 = q_11.y;
    q_11 = vec2(((cr_1 * _e48) + (sr * _e51)), ((-(sr) * _e56) + (cr_1 * _e59)));
    vec2 _e63 = q_11;
    vec4 _e69 = ss_hud_star(_e63, f_10.r, 1.0, -100.0, t_20, f_10.ol, f_10.hal);
    return _e69;
}

vec4 ss_bend(vec2 px_4, float t_21) {
    bool local_75 = false;
    bool local_76 = false;
    vec4 o_5 = vec4(0.0);
    bool local_77 = false;
    if (!((t_21 < SS_GATHER))) {
        local_75 = (t_21 > 9.2);
    } else {
        local_75 = true;
    }
    bool _e10 = local_75;
    if (!(_e10)) {
        bool _e14 = ss_have();
        local_76 = !(_e14);
    } else {
        local_76 = true;
    }
    bool _e17 = local_76;
    if (_e17) {
        return vec4(0.0);
    }
    vec4 _e20 = ss_hud_geom();
    float rh_4 = _e20.x;
    vec2 c0_2 = vec2((_e20.w - (5.0 * _e20.y)), _e20.z);
    vec2 q_25 = (px_4 - c0_2);
    float l_3 = length(q_25);
    float tau_10 = (t_21 - SS_PEEL);
    bool _e33 = ss_soft();
    float soft_1 = (_e33 ? 0.55 : 1.0);
    float _e40 = ss_wind(t_21);
    float pin = (((0.17 * _e40) * ((tau_10 > 0.0) ? exp((-(tau_10) / 0.03)) : 1.0)) * soft_1);
    if ((pin > 0.0)) {
        local_77 = (l_3 < (7.0 * rh_4));
    } else {
        local_77 = false;
    }
    bool _e61 = local_77;
    if (_e61) {
        o_5 = vec4(((q_25 * pin) * exp(-(pow((l_3 / (2.6 * rh_4)), 2.0)))), 0.0, 0.0);
    }
    if ((tau_10 > 0.0)) {
        float r_18 = (rh_4 * (0.9 + (11.0 * (1.0 - exp((-(tau_10) / 0.24))))));
        float w_12 = ((0.45 * rh_4) + (0.14 * (r_18 - rh_4)));
        if ((l_3 < (r_18 + (3.0 * w_12)))) {
            vec2 qs = (vec2(q_25.x, -(q_25.y)) / vec2(r_18));
            float _e103 = ss_star2_(qs);
            float x_16 = (mix((_e103 * r_18), (l_3 - r_18), smoothstep(0.0, 0.3, tau_10)) / w_12);
            float amp_1 = (((((w_12 * 0.65) * exp((-(tau_10) / 0.45))) * smoothstep(0.0, 0.02, tau_10)) * (1.0 - smoothstep(0.5, 1.0, tau_10))) * soft_1);
            vec2 dir_4 = (q_25 / vec2(max(l_3, 1.0)));
            float ex_1 = exp((-(x_16) * x_16));
            vec4 _e136 = o_5;
            o_5 = vec4((_e136.xy - (((dir_4 * amp_1) * x_16) * ex_1)), (((amp_1 / w_12) * (1.0 - ((2.0 * x_16) * x_16))) * ex_1), (((amp_1 / w_12) * x_16) * ex_1));
        }
    }
    vec4 _e154 = o_5;
    return _e154;
}

float ss_ease(float x_10) {
    float u_23 = clamp(x_10, 0.0, 1.0);
    return (((u_23 * u_23) * u_23) * ((u_23 * ((u_23 * 6.0) - 15.0)) + 10.0));
}

SsFrame ss_face(vec3 ez, vec3 up_1) {
    SsFrame f_11 = SsFrame(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    f_11.ez = ez;
    f_11.ey = normalize(((up_1 - (dot(up_1, ez) * ez)) + vec3(0.0, 1e-5, 0.0)));
    vec3 _e16 = f_11.ey;
    vec3 _e18 = f_11.ez;
    f_11.ex = cross(_e16, _e18);
    SsFrame _e20 = f_11;
    return _e20;
}

SsFrame ss_frame(float t_22, vec3 C_8, vec3 me_3) {
    SsFrame f_12 = SsFrame(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    bool local_78 = false;
    vec3 O = vec3(0.0);
    float Rf = 0.0;
    SsFrame fb = SsFrame(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    vec3 ex = vec3(0.0);
    vec3 ey = vec3(0.0);
    vec3 ez_1 = vec3(0.0);
    f_12.show = 0.0;
    if (!((t_22 < SS_CONV))) {
        local_78 = (t_22 >= PL_HIT);
    } else {
        local_78 = true;
    }
    bool _e14 = local_78;
    if (_e14) {
        SsFrame _e15 = f_12;
        return _e15;
    }
    float _e17 = pl_w(10u);
    float _e19 = pl_w(11u);
    vec3 up_7 = vec3(0.0, 1.0, 0.0);
    vec3 _e25 = pl_head(SS_STATION);
    vec3 S_1 = (_e25 + C_8);
    SsFrame _e29 = ss_face(normalize((me_3 - S_1)), up_7);
    float tau_11 = (t_22 - SS_CONV);
    vec3 _e32 = pl_head(t_22);
    O = (_e32 + C_8);
    Rf = _e17;
    fb = _e29;
    if ((t_22 < SS_STATION)) {
        SsCam _e39 = ss_cam();
        float _e42 = ss_ease((tau_11 / 0.8499994));
        float sk_2 = sin((3.1415927 * clamp((tau_11 / 0.8499994), 0.0, 1.0)));
        SsDock _e49 = ss_dock(S_1, _e39);
        O = (mix(_e49.P, S_1, _e42) - (((up_7 * 4.0) * sk_2) * sk_2));
        Rf = mix(((_e49.rt * max(dot(_e49.P, _e39.fwd), 1.0)) / _e39.fpx), _e17, _e42);
        SsFrame _e76 = ss_face(normalize(mix(-(_e39.fwd), _e29.ez, _e42)), normalize(mix(_e39.up, _e29.ey, _e42)));
        fb = _e76;
    }
    vec3 _e78 = fb.ex;
    ex = _e78;
    vec3 _e81 = fb.ey;
    ey = _e81;
    vec3 _e84 = fb.ez;
    ez_1 = _e84;
    float gone_1 = (1.0 - smoothstep(12.6, 13.6, t_22));
    vec3 _e91 = ss_sun();
    float sgn = ((dot(_e91, _e29.ex) > 0.0) ? 1.0 : -1.0);
    float _e102 = ss_bump(tau_11, 0.55);
    float sw_2 = (((sgn * 0.42) * _e102) * gone_1);
    float _e108 = ss_bump((tau_11 - 0.12), 0.7);
    float tb_2 = ((-0.15 * _e108) * gone_1);
    vec3 _e112 = ez_1;
    vec3 _e113 = ey;
    vec3 _e114 = rot_axis(_e112, _e113, sw_2);
    ez_1 = _e114;
    vec3 _e115 = ex;
    vec3 _e116 = ey;
    vec3 _e117 = rot_axis(_e115, _e116, sw_2);
    ex = _e117;
    vec3 _e118 = ey;
    vec3 _e119 = ex;
    vec3 _e120 = rot_axis(_e118, _e119, tb_2);
    ey = _e120;
    vec3 _e121 = ez_1;
    vec3 _e122 = ex;
    vec3 _e123 = rot_axis(_e121, _e122, tb_2);
    ez_1 = _e123;
    bool face_up = (_e29.ez.y > 0.0);
    vec3 goal = (face_up ? up_7 : -(up_7));
    vec3 h_12 = normalize((cross(_e29.ez, goal) + vec3(1e-5, 0.0, 0.0)));
    float ang_5 = acos(clamp(dot(_e29.ez, goal), -1.0, 1.0));
    float ut_1 = clamp(((t_22 - 11.7) / 4.7), 0.0, 1.0);
    float wt = (1.0 - pow((1.0 - ut_1), 1.2));
    float _e155 = ss_ease(wt);
    float _e165 = ss_ease(clamp(((t_22 - SS_DROP) / 4.7), 0.0, 1.0));
    float psi = ((sgn * (face_up ? 1.2566371 : 0.62831855)) * _e165);
    vec3 _e167 = ex;
    vec3 _e168 = ez_1;
    vec3 _e169 = rot_axis(_e167, _e168, psi);
    ex = _e169;
    vec3 _e170 = ey;
    vec3 _e171 = ez_1;
    vec3 _e172 = rot_axis(_e170, _e171, psi);
    ey = _e172;
    float dip = (smoothstep(SS_STATION, SS_DROP, t_22) * (1.0 - smoothstep(SS_DROP, 12.7, t_22)));
    float phi_1 = ((ang_5 * _e155) - (0.08 * dip));
    vec3 _e186 = ex;
    vec3 _e187 = rot_axis(_e186, h_12, phi_1);
    ex = _e187;
    vec3 _e188 = ey;
    vec3 _e189 = rot_axis(_e188, h_12, phi_1);
    ey = _e189;
    vec3 _e190 = ez_1;
    vec3 _e191 = rot_axis(_e190, h_12, phi_1);
    ez_1 = _e191;
    float env_1 = (smoothstep(12.6, 13.8, t_22) * (1.0 - smoothstep(15.8, 16.75, t_22)));
    float _e205 = vnoise(vec2((t_22 * 0.8), 1.3));
    float ra = ((0.12 * (_e205 - 0.5)) * env_1);
    vec3 k2_1 = normalize((cross(up_7, h_12) + vec3(0.0, 0.0, 1e-5)));
    float _e222 = vnoise(vec2((t_22 * 0.65), 7.9));
    float rb = ((0.12 * (_e222 - 0.5)) * env_1);
    vec3 _e228 = ex;
    vec3 _e229 = rot_axis(_e228, h_12, ra);
    vec3 _e230 = rot_axis(_e229, k2_1, rb);
    ex = _e230;
    vec3 _e231 = ey;
    vec3 _e232 = rot_axis(_e231, h_12, ra);
    vec3 _e233 = rot_axis(_e232, k2_1, rb);
    ey = _e233;
    vec3 _e234 = ez_1;
    vec3 _e235 = rot_axis(_e234, h_12, ra);
    vec3 _e236 = rot_axis(_e235, k2_1, rb);
    ez_1 = _e236;
    vec3 _e238 = O;
    f_12.O = _e238;
    vec3 _e240 = ex;
    f_12.ex = _e240;
    vec3 _e242 = ey;
    f_12.ey = _e242;
    vec3 _e244 = ez_1;
    f_12.ez = _e244;
    float _e246 = Rf;
    f_12.R = _e246;
    float _e248 = Rf;
    f_12.T = ((_e19 * _e248) / _e17);
    float _e254 = ss_ease((tau_11 / SS_REAL));
    f_12.zk = max(_e254, 0.01);
    f_12.plain = (1.0 - smoothstep(0.05, 1.25, tau_11));
    f_12.glint = clamp(((tau_11 - 0.3) / 0.6), 0.0, 1.0);
    float hot_3 = smoothstep(10.450001, SS_STATION, t_22);
    f_12.heat = ((t_22 < SS_STATION) ? (0.55 * hot_3) : mix(0.55, 1.0, smoothstep(SS_STATION, 13.8, t_22)));
    f_12.crack = ((t_22 < SS_DROP) ? (0.2 * hot_3) : mix(0.2, 1.0, smoothstep(SS_DROP, PL_HIT, t_22)));
    f_12.show = 1.0;
    SsFrame _e298 = f_12;
    return _e298;
}

SsFrame ss_piece(int k_15, float tau_4, vec3 C_9) {
    SsFrame f_13 = SsFrame(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    float _e5 = pl_w(10u);
    float _e7 = pl_w(9u);
    float a_24 = (_e7 + ((TAU * float(k_15)) / 5.0));
    vec3 dir_5 = vec3(cos(a_24), 0.0, sin(a_24));
    float _e18 = ss_tip(tau_4);
    float off_3 = (_e18 - _e5);
    vec3 mid_2 = (dir_5 * (off_3 + (0.7 * _e5)));
    vec2 _e26 = pl_land(mid_2.xz, 0.0);
    float g_4 = _e26.x;
    vec3 up_8 = vec3(0.0, 1.0, 0.0);
    vec3 ex_2 = cross(dir_5, up_8);
    f_13.ey = ((dir_5 * cos(-0.09)) - (up_8 * sin(-0.09)));
    f_13.ez = ((up_8 * cos(-0.09)) + (dir_5 * sin(-0.09)));
    f_13.ex = ex_2;
    f_13.R = _e5;
    float _e50 = pl_w(11u);
    f_13.T = _e50;
    f_13.zk = 1.0;
    float bury = smoothstep(0.0, SS_PLOUGH, tau_4);
    float _e60 = f_13.T;
    f_13.O = ((C_9 + (dir_5 * off_3)) + vec3(0.0, (g_4 + (_e60 * (0.35 - (0.45 * bury)))), 0.0));
    f_13.heat = mix(1.0, 0.45, smoothstep(0.0, 3.9, tau_4));
    f_13.crack = 1.0;
    f_13.plain = 0.0;
    f_13.show = (1.0 - smoothstep(3.0, 4.6000004, tau_4));
    SsFrame _e88 = f_13;
    return _e88;
}

bool ss_occ(vec3 c_17, float hz, int mask, float crumble) {
    bool local_79 = false;
    vec2 p_30 = ((c_17.xy + vec2(0.5)) / vec2(12.0));
    float _e11 = ss_star2_(p_30);
    if ((_e11 > 0.0)) {
        return false;
    }
    float ht = max((hz * clamp((0.32 + (-(_e11) / 0.3)), 0.32, 1.0)), 0.5);
    if ((abs((c_17.z + 0.5)) > ht)) {
        return false;
    }
    if ((mask >= 0)) {
        float an_2 = atan(p_30.x, p_30.y);
        if (!((abs(an_2) > 0.6283))) {
            local_79 = (length(p_30) < 0.378);
        } else {
            local_79 = true;
        }
        bool _e47 = local_79;
        if (_e47) {
            return false;
        }
    }
    if ((crumble > 0.0)) {
        float _e58 = fh31_((c_17 + vec3((float(mask) * 37.0), 3.0, 11.0)));
        if ((_e58 < (crumble * (0.6 + (0.6 * clamp(length(p_30), 0.0, 1.0)))))) {
            return false;
        }
    }
    return true;
}

SsHit ss_dda(vec3 ro, vec3 rd_14, vec3 lo_2, vec3 hi_2, float hz_1, int mask_1, float crumble_1, float tmax) {
    SsHit o_6 = SsHit(0.0, vec3(0.0), vec3(0.0), false);
    int axis = 0;
    bool local_80 = false;
    bool local_81 = false;
    vec3 cell = vec3(0.0);
    vec3 tm = vec3(0.0);
    float t_23 = 0.0;
    int i_25 = 0;
    vec3 n_4 = vec3(0.0);
    bool local_82 = false;
    o_6.hit = false;
    vec3 inv_2 = (vec3(1.0) / mix(rd_14, vec3(1e-7), lessThan(abs(rd_14), vec3(1e-7))));
    vec3 ta_4 = ((lo_2 - ro) * inv_2);
    vec3 tb_3 = ((hi_2 - ro) * inv_2);
    vec3 t0v = min(ta_4, tb_3);
    vec3 t1v = max(ta_4, tb_3);
    float t0_3 = max(max(t0v.x, t0v.y), max(t0v.z, 0.0));
    float t1_1 = min(min(t1v.x, t1v.y), min(t1v.z, tmax));
    if ((t1_1 <= t0_3)) {
        SsHit _e41 = o_6;
        return _e41;
    }
    if ((t0v.y >= t0v.x)) {
        local_80 = (t0v.y >= t0v.z);
    } else {
        local_80 = false;
    }
    bool _e53 = local_80;
    if (_e53) {
        axis = 1;
    } else {
        if ((t0v.z >= t0v.x)) {
            local_81 = (t0v.z >= t0v.y);
        } else {
            local_81 = false;
        }
        bool _e64 = local_81;
        if (_e64) {
            axis = 2;
        }
    }
    vec3 p0_3 = (ro + (rd_14 * (t0_3 + 0.0001)));
    cell = floor(p0_3);
    vec3 st_1 = sign(rd_14);
    vec3 tdel = abs(inv_2);
    vec3 _e74 = cell;
    tm = (((_e74 + max(st_1, vec3(0.0))) - ro) * inv_2);
    t_23 = t0_3;
    bool loop_init_17 = true;
    while(true) {
        if (!loop_init_17) {
            int _e177 = i_25;
            i_25 = (_e177 + 1);
        }
        loop_init_17 = false;
        int _e85 = i_25;
        if ((_e85 < 80)) {
        } else {
            break;
        }
        {
            float _e88 = t_23;
            if ((_e88 > t1_1)) {
                break;
            }
            vec3 _e90 = cell;
            bool _e91 = ss_occ(_e90, hz_1, mask_1, crumble_1);
            if (_e91) {
                o_6.hit = true;
                float _e95 = t_23;
                o_6.t = _e95;
                vec3 _e97 = cell;
                o_6.cell = _e97;
                n_4 = vec3(0.0);
                int _e101 = axis;
                if ((_e101 == 0)) {
                    n_4.x = -(st_1.x);
                } else {
                    int _e107 = axis;
                    if ((_e107 == 1)) {
                        n_4.y = -(st_1.y);
                    } else {
                        n_4.z = -(st_1.z);
                    }
                }
                vec3 _e117 = n_4;
                o_6.n = _e117;
                SsHit _e118 = o_6;
                return _e118;
            }
            float _e120 = tm.x;
            float _e122 = tm.y;
            if ((_e120 < _e122)) {
                float _e127 = tm.x;
                float _e129 = tm.z;
                local_82 = (_e127 < _e129);
            } else {
                local_82 = false;
            }
            bool _e132 = local_82;
            if (_e132) {
                float _e134 = tm.x;
                t_23 = _e134;
                float _e137 = tm.x;
                tm.x = (_e137 + tdel.x);
                float _e142 = cell.x;
                cell.x = (_e142 + st_1.x);
                axis = 0;
            } else {
                float _e147 = tm.y;
                float _e149 = tm.z;
                if ((_e147 < _e149)) {
                    float _e152 = tm.y;
                    t_23 = _e152;
                    float _e155 = tm.y;
                    tm.y = (_e155 + tdel.y);
                    float _e160 = cell.y;
                    cell.y = (_e160 + st_1.y);
                    axis = 1;
                } else {
                    float _e165 = tm.z;
                    t_23 = _e165;
                    float _e168 = tm.z;
                    tm.z = (_e168 + tdel.z);
                    float _e173 = cell.z;
                    cell.z = (_e173 + st_1.z);
                    axis = 2;
                }
            }
        }
    }
    SsHit _e180 = o_6;
    return _e180;
}

vec4 ss_draw(SsFrame f_14, vec3 rd_15, float tmax_1, int mask_2, float crumble_2, float t_24, vec3 Ls, vec3 sunc, vec3 amb) {
    vec3 lo_3 = vec3(0.0);
    vec3 hi_3 = vec3(0.0);
    vec2 fu = vec2(0.0);
    vec3 lit_3 = vec3(0.0);
    vec3 c_18 = vec3(0.0);
    bool local_83 = false;
    vec2 cq = vec2(0.0);
    vec3 burn = vec3(0.0);
    float cs_3 = (f_14.R / SS_CELLS);
    vec3 csv = vec3(cs_3, cs_3, (cs_3 * max(f_14.zk, 0.01)));
    vec3 ro_2 = (vec3(dot(f_14.ex, -(f_14.O)), dot(f_14.ey, -(f_14.O)), dot(f_14.ez, -(f_14.O))) / csv);
    vec3 rdl_2 = (vec3(dot(f_14.ex, rd_15), dot(f_14.ey, rd_15), dot(f_14.ez, rd_15)) / csv);
    float hz_3 = max(((0.5 * f_14.T) / cs_3), 0.5);
    float zc_2 = ceil(hz_3);
    lo_3 = vec3(-12.0, -12.0, -(zc_2));
    hi_3 = vec3(SS_CELLS, SS_CELLS, zc_2);
    if ((mask_2 >= 0)) {
        lo_3 = vec3(-5.04, 3.96, -(zc_2));
        hi_3 = vec3(5.04, SS_CELLS, zc_2);
    }
    vec3 _e64 = lo_3;
    vec3 _e65 = hi_3;
    SsHit _e66 = ss_dda(ro_2, rdl_2, _e64, _e65, hz_3, mask_2, crumble_2, tmax_1);
    if (!(_e66.hit)) {
        return vec4(0.0, 0.0, 0.0, -1.0);
    }
    vec3 pc_4 = (ro_2 + (rdl_2 * _e66.t));
    vec2 p2_ = (pc_4.xy / vec2(12.0));
    float _e81 = ss_star2_(p2_);
    vec3 nw = (((f_14.ex * _e66.n.x) + (f_14.ey * _e66.n.y)) + (f_14.ez * _e66.n.z));
    float side_3 = (1.0 - abs(_e66.n.z));
    fu = fract(pc_4.xy);
    if ((abs(_e66.n.x) > 0.5)) {
        fu = fract(pc_4.yz);
    } else {
        if ((abs(_e66.n.y) > 0.5)) {
            fu = fract(pc_4.xz);
        }
    }
    float _e119 = fu.x;
    float _e121 = fu.x;
    float _e126 = fu.y;
    float _e128 = fu.y;
    float fe = min(min(_e119, (1.0 - _e121)), min(_e126, (1.0 - _e128)));
    float line = (1.0 - smoothstep(0.0, 0.08, fe));
    float _e144 = fh31_((_e66.cell + vec3(5.0, 9.0, 1.0)));
    vec3 base_4 = (vec3(0.93, 0.9, 0.96) * (0.86 + (0.14 * _e144)));
    vec3 _e162 = ss_white(((_e66.cell.xy + vec2(0.5)) / vec2(12.0)));
    vec3 hud = (_e162 * mix(vec3(1.0), vec3(0.66, 0.6, 0.78), side_3));
    float lam = (0.35 + (0.65 * max(dot(nw, Ls), 0.0)));
    lit_3 = ((base_4 * (((sunc * lam) * 0.8) + (vec3(dot(amb, vec3(0.333))) * 1.2))) * (1.0 - (0.35 * line)));
    vec3 _e195 = lit_3;
    lit_3 = (_e195 * mix(vec3(1.0), vec3(0.72, 0.62, 0.9), side_3));
    vec3 _e204 = lit_3;
    c_18 = mix(_e204, hud, f_14.plain);
    if ((f_14.glint > 0.0)) {
        local_83 = (f_14.glint < 1.0);
    } else {
        local_83 = false;
    }
    bool _e217 = local_83;
    if (_e217) {
        vec2 pq = ((_e66.cell.xy + vec2(0.5)) / vec2(12.0));
        float _e231 = ss_ease(f_14.glint);
        float sb = ((dot(pq, vec2(0.62, 0.78)) - mix(-1.45, 1.45, _e231)) / 0.2);
        vec3 _e238 = c_18;
        c_18 = (_e238 + ((vec3(0.75, 0.645, 0.525) * exp((-(sb) * sb))) * (1.0 - (0.7 * side_3))));
    }
    float _e256 = pl_w(9u);
    cq = ((p2_ * 4.2) + vec2(_e256, 1.3));
    if ((side_3 > 0.5)) {
        vec2 _e263 = cq;
        cq = (_e263 + vec2((pc_4.z * 0.35), 0.0));
    }
    vec2 _e270 = cq;
    float _e271 = vnoise(_e270);
    vec2 _e275 = cq;
    float _e281 = vnoise(((_e275 * 2.3) + vec2(4.0)));
    float cr_2 = (abs((_e271 - 0.5)) + ((0.35 * abs((_e281 - 0.5))) * 0.4));
    float w_13 = ((0.008 + (0.05 * f_14.crack)) * smoothstep(0.0, 0.15, (f_14.crack + (f_14.heat * 0.2))));
    float inc = (smoothstep(w_13, (w_13 * 0.35), cr_2) * step(0.01, f_14.crack));
    vec3 hot_4 = mix(vec3(5.0, 1.6, 0.35), vec3(7.0, 6.0, 4.4), smoothstep((w_13 * 0.7), 0.0, cr_2));
    vec3 _e324 = c_18;
    c_18 = mix(_e324, hot_4, inc);
    float eb = exp((_e81 / 0.065));
    burn = mix(vec3(2.6, 0.85, 0.22), vec3(2.3, 0.32, 1.4), smoothstep(0.25, 0.7, eb));
    vec3 _e342 = burn;
    burn = mix(_e342, vec3(0.95, 0.3, 2.4), smoothstep(0.72, 1.0, eb));
    float _e360 = vnoise(((p2_ * 9.0) + vec2((t_24 * 3.1), (-(t_24) * 2.3))));
    float flick_2 = (0.7 + (0.3 * _e360));
    vec3 _e365 = c_18;
    vec3 _e366 = burn;
    c_18 = (_e365 + (((((_e366 * eb) * f_14.heat) * f_14.heat) * flick_2) * 1.3));
    vec3 _e376 = c_18;
    c_18 = (_e376 + ((((vec3(1.0, 0.82, 0.62) * f_14.heat) * f_14.heat) * 0.45) * (1.0 - (0.4 * side_3))));
    vec3 _e393 = c_18;
    return vec4(_e393, _e66.t);
}

vec3 ss_glow(SsFrame f_15, vec3 rd_16, float scene_len_3, float t_25) {
    float tO = dot(rd_16, f_15.O);
    if ((tO <= 0.0)) {
        return vec3(0.0);
    }
    float dp_1 = length(((rd_16 * tO) - f_15.O));
    float k_21 = ((exp(-(pow((dp_1 / (1.25 * f_15.R)), 2.0))) * 0.45) + (0.22 / (1.0 + pow((dp_1 / (0.9 * f_15.R)), 2.0))));
    float seen = smoothstep((tO - (1.4 * f_15.R)), (tO - (0.3 * f_15.R)), scene_len_3);
    vec3 hue = mix(vec3(1.9, 0.45, 1.25), vec3(2.3, 0.95, 0.3), (0.5 + (0.5 * sin((t_25 * 1.3)))));
    return ((((hue * k_21) * (0.12 + (f_15.heat * f_15.heat))) * seen) * 0.55);
}

void pl_over(inout vec4 h_1, vec3 c_19, float x_11) {
    vec4 _e3 = h_1;
    float _e11 = h_1.w;
    h_1 = vec4(((_e3.xyz * (1.0 - x_11)) + (c_19 * x_11)), (_e11 * (1.0 - x_11)));
    return;
}

PlOut sixstars(StageIn in_3, uint stage_given, vec4 up_2, vec2 up_e) {
    vec2 uv_4 = vec2(0.0);
    vec4 bend = vec4(0.0);
    float warm = 0.0;
    vec3 L_2 = vec3(0.0);
    float d_8 = 0.0;
    vec3 col_2 = vec3(0.0);
    vec4 hc = vec4(0.0, 0.0, 0.0, 1.0);
    bool local_84 = false;
    bool local_85 = false;
    bool local_86 = false;
    bool local_87 = false;
    bool local_88 = false;
    bool local_89 = false;
    vec3 skyl = vec3(0.0);
    float nsk = 1.0;
    int s_6 = 0;
    vec3 amb_1 = vec3(0.0);
    vec3 sunc_1 = vec3(0.0);
    vec3 haze_c = vec3(0.0);
    bool local_90 = false;
    vec3 skyc = vec3(0.0);
    bool local_91 = false;
    bool local_92 = false;
    bool local_93 = false;
    bool local_94 = false;
    bool local_95 = false;
    bool local_96 = false;
    float flash = 0.0;
    bool local_97 = false;
    bool local_98 = false;
    bool local_99 = false;
    bool local_100 = false;
    bool local_101 = false;
    bool local_102 = false;
    bool local_103 = false;
    bool local_104 = false;
    bool local_105 = false;
    bool local_106 = false;
    bool local_107 = false;
    float tau_5 = 0.0;
    vec3 tc = vec3(0.0);
    vec3 glow = vec3(0.0);
    vec3 pa = vec3(0.0);
    vec3 pv = vec3(0.0);
    bool have_pv = true;
    vec3 pc_1 = vec3(0.0);
    bool have_pc = false;
    int i_26 = 0;
    bool local_108 = false;
    bool local_109 = false;
    vec3 pb = vec3(0.0);
    vec3 pn = vec3(0.0);
    vec3 na = vec3(0.0);
    vec3 oa = vec3(0.0);
    vec3 nb = vec3(0.0);
    vec3 ob = vec3(0.0);
    vec3 lb = vec3(0.0);
    float n1_ = 0.0;
    float n2_1 = 0.0;
    float n3_ = 0.0;
    vec3 alb = vec3(0.0);
    vec3 c_20 = vec3(0.0);
    bool local_110 = false;
    bool local_111 = false;
    float ftau = 0.0;
    vec3 ftc = vec3(0.0);
    vec3 fglow = vec3(0.0);
    int f_16 = 0;
    bool local_112 = false;
    bool local_113 = false;
    bool local_114 = false;
    bool local_115 = false;
    vec3 qa = vec3(0.0);
    int j_3 = 0;
    bool local_116 = false;
    bool local_117 = false;
    bool local_118 = false;
    vec3 c_21 = vec3(0.0);
    float col_t = 0.0;
    bool local_119 = false;
    bool local_120 = false;
    bool local_121 = false;
    bool local_122 = false;
    PlCol cl = PlCol(0, vec3(0.0), vec3(0.0), 0.0, 0.0, vec3(0.0), vec4[18](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0)), vec4(0.0), vec4(0.0), vec4(0.0), vec2(0.0), vec4(0.0), vec4[5](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0)));
    float t_26 = 0.0;
    float tr_1 = 1.0;
    vec3 acc_1 = vec3(0.0);
    float tmid = 0.0;
    float wmid = 0.0;
    int nl_2 = 0;
    float lc_face = 0.0;
    float lc_bulk = 1.0;
    int i_27 = 0;
    bool local_123 = false;
    float den = 0.0;
    bool local_124 = false;
    bool local_125 = false;
    bool local_126 = false;
    vec3 c_22 = vec3(0.0);
    bool local_127 = false;
    bool local_128 = false;
    bool local_129 = false;
    vec4 best = vec4(0.0, 0.0, 0.0, -1.0);
    vec3 glow_1 = vec3(0.0);
    bool local_130 = false;
    int pk = 0;
    bool local_131 = false;
    bool local_132 = false;
    bool local_133 = false;
    bool local_134 = false;
    bool local_135 = false;
    float ylo = 0.0;
    float yhi = 0.0;
    vec4 loc_1 = vec4(0.0, 0.0, 0.0, 1.0);
    float t0_ = 0.0;
    float t1_ = 0.0;
    bool local_136 = false;
    bool local_137 = false;
    vec2 seg[3] = vec2[3](vec2(0.0), vec2(0.0), vec2(0.0));
    int ns[3] = int[3](16, 0, 0);
    bool local_138 = false;
    float tr_2 = 1.0;
    vec3 acc_2 = vec3(0.0);
    int order[3] = int[3](0, 2, 1);
    int si = 0;
    bool local_139 = false;
    bool local_140 = false;
    int i_28 = 0;
    float near = 0.0;
    bool local_141 = false;
    bool local_142 = false;
    float low = 0.0;
    int i_29 = 0;
    bool local_143 = false;
    bool local_144 = false;
    bool local_145 = false;
    bool local_146 = false;
    bool local_147 = false;
    bool local_148 = false;
    float cov = 0.0;
    float smk = 0.0;
    float low_1 = 0.0;
    int i_30 = 0;
    PlChunk ch_1 = PlChunk(vec3(0.0), vec3(0.0), 0.0, 0.0);
    bool local_149 = false;
    bool local_150 = false;
    bool local_151 = false;
    bool local_152 = false;
    bool local_153 = false;
    float keep = 1.0;
    float shine = 0.0;
    uint i_31 = 0u;
    uint j_4 = 0u;
    bool local_154 = false;
    bool local_155 = false;
    bool local_156 = false;
    bool local_157 = false;
    bool local_158 = false;
    bool local_159 = false;
    SsFrame gf = SsFrame(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    float up_t = up_e.x;
    uv_4 = in_3.uv;
    float _e7 = now();
    if (true) {
        vec4 _e14 = ss_bend(in_3.position.xy, _e7);
        bend = _e14;
        vec2 _e15 = uv_4;
        vec4 _e16 = bend;
        vec4 _e20 = _group_0_binding_4_fs.resolution;
        vec4 _e26 = _group_0_binding_4_fs.resolution;
        vec4 _e34 = _group_0_binding_4_fs.resolution;
        uv_4 = clamp((_e15 + (_e16.xy * _e20.zw)), (0.5 * _e26.zw), (vec2(1.0) - (0.5 * _e34.zw)));
    }
    vec4 _e42 = _group_0_binding_4_fs.camera_position;
    vec3 cam_7 = _e42.xyz;
    float _e44 = intensity_v();
    float _e45 = seed_v();
    uint seed_20 = uint(_e45);
    float _e50 = _group_0_binding_4_fs.view_params.w;
    float _e54 = _group_0_binding_4_fs.resolution.y;
    float px_a = (_e50 / _e54);
    vec2 _e56 = anchor_xz();
    float _e57 = block_y();
    float gy_1 = (_e57 + 1.0);
    vec3 C_10 = (vec3(_e56.x, gy_1, _e56.y) - cam_7);
    float _e68 = _group_0_binding_4_fs.mod_params[3].x;
    float _e73 = _group_0_binding_4_fs.mod_params[3].y;
    float _e78 = _group_0_binding_4_fs.mod_params[3].z;
    vec3 me_4 = (vec3(_e68, _e73, _e78) - cam_7);
    float dme_3 = length((me_4 - C_10).xz);
    vec4 _e86 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = _e86.xyz;
    float day_2 = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    float sun_up = smoothstep(-0.12, 0.06, sun_2.y);
    warm = ((1.0 - smoothstep(0.02, 0.4, sun_2.y)) * smoothstep(-0.2, -0.02, sun_2.y));
    float moon = smoothstep(-0.02, -0.2, sun_2.y);
    L_2 = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    if (false) {
        vec4 _e131 = _group_0_binding_4_fs.resolution;
        ivec2 full = ivec2(_e131.xy);
        ivec2 q_26 = (ivec2(floor(in_3.position.xy)) * 2);
        ivec2 q1_2 = min((q_26 + ivec2(1)), (full - ivec2(1)));
        vec4 _e153 = _group_0_binding_4_fs.resolution;
        float _e156 = depth_at(((vec2(q_26) + vec2(0.5)) * _e153.zw));
        vec4 _e167 = _group_0_binding_4_fs.resolution;
        float _e170 = depth_at(((vec2(float(q1_2.x), float(q_26.y)) + vec2(0.5)) * _e167.zw));
        vec4 _e181 = _group_0_binding_4_fs.resolution;
        float _e184 = depth_at(((vec2(float(q_26.x), float(q1_2.y)) + vec2(0.5)) * _e181.zw));
        vec4 _e191 = _group_0_binding_4_fs.resolution;
        float _e194 = depth_at(((vec2(q1_2) + vec2(0.5)) * _e191.zw));
        ivec2 hq_2 = ivec2(floor(in_3.position.xy));
        d_8 = ((((hq_2.x + hq_2.y) & 1) == 0) ? max(max(_e156, _e170), max(_e184, _e194)) : min(min(_e156, _e170), min(_e184, _e194)));
        vec4 _e219 = _group_0_binding_4_fs.resolution;
        uv_4 = ((vec2(q_26) + vec2(1.0)) * _e219.zw);
    } else {
        vec2 _e222 = uv_4;
        float _e223 = depth_at(_e222);
        d_8 = _e223;
    }
    float _e224 = d_8;
    bool _e225 = is_sky(_e224);
    vec2 _e226 = uv_4;
    float _e227 = d_8;
    vec3 _e230 = world_offset(_e226, (_e225 ? 0.5 : _e227));
    float scene_len_4 = (!(_e225) ? length(_e230) : 1000000000.0);
    vec2 _e235 = uv_4;
    vec3 _e237 = world_offset(_e235, RAY_DEPTH);
    vec3 rd_17 = normalize(_e237);
    vec2 _e241 = uv_4;
    vec4 _e243 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e241)), 0.0);
    vec3 _e245 = srgb_to_linear(_e243.xyz);
    col_2 = _e245;
    if (true) {
        local_84 = !(_e225);
    } else {
        local_84 = false;
    }
    bool _e258 = local_84;
    if (_e258) {
        local_85 = (_e7 > PL_HIT);
    } else {
        local_85 = false;
    }
    bool _e264 = local_85;
    if (_e264) {
        local_86 = (_e7 < 23.0);
    } else {
        local_86 = false;
    }
    bool _e270 = local_86;
    if (_e270) {
        float rfr = (PL_V * (_e7 - PL_HIT));
        vec2 _e275 = anchor_xz();
        float _e277 = block_y();
        vec2 _e280 = anchor_xz();
        float rs_3 = length((_e230 - (vec3(_e275.x, (_e277 + 1.0), _e280.y) - cam_7)).xz);
        float e_12 = (rfr - rs_3);
        float gust = (exp(-(pow((e_12 / 14.0), 2.0))) + ((0.4 * exp((-(max(e_12, 0.0)) / 50.0))) * step(0.0, e_12)));
        if ((_e245.y > (_e245.x * 1.1))) {
            local_87 = (_e245.y > (_e245.z * 1.05));
        } else {
            local_87 = false;
        }
        bool green_1 = local_87;
        if ((gust > 0.03)) {
            local_88 = green_1;
        } else {
            local_88 = false;
        }
        bool _e325 = local_88;
        if (_e325) {
            float _e329 = _group_0_binding_4_fs.resolution.y;
            float _e333 = _group_0_binding_4_fs.view_params.w;
            float fpx0_ = (_e329 / (2.0 * tan((_e333 * 0.5))));
            float amp_2 = (min(((0.45 * fpx0_) / max(scene_len_4, 1.0)), 7.0) * gust);
            float ph_1 = dot(floor((in_3.position.xy / vec2(6.0))), vec2(0.37, 0.71));
            vec2 off_4 = (vec2(sin(((_e7 * 29.0) + (ph_1 * 5.0))), cos(((_e7 * 23.0) + (ph_1 * 3.0)))) * amp_2);
            vec2 _e374 = uv_4;
            vec4 _e377 = _group_0_binding_4_fs.resolution;
            vec4 _e382 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e374 + (off_4 * _e377.zw)))), 0.0);
            vec3 _e384 = srgb_to_linear(_e382.xyz);
            if ((_e384.y > (_e384.x * 1.1))) {
                local_89 = (_e384.y > (_e384.z * 1.05));
            } else {
                local_89 = false;
            }
            bool _e398 = local_89;
            if (_e398) {
                col_2 = _e384;
            }
        }
    }
    float fade_1 = (1.0 - smoothstep(51.0, PL_LEN, _e7));
    float a_25 = (_e7 - PL_HIT);
    int _e406 = pl_n();
    bool have = (_e406 > 1);
    vec4 _e411 = _group_0_binding_4_fs.sky_color;
    vec3 _e413 = srgb_to_linear(_e411.xyz);
    skyl = _e413;
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            int _e443 = s_6;
            s_6 = (_e443 + 1);
        }
        loop_init_18 = false;
        int _e419 = s_6;
        if ((_e419 < 3)) {
        } else {
            break;
        }
        {
            int _e422 = s_6;
            vec2 su = vec2((0.2 + (0.3 * float(_e422))), 0.04);
            float _e430 = depth_at(su);
            bool _e431 = is_sky(_e430);
            if (_e431) {
                vec3 _e432 = skyl;
                vec4 _e436 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(su)), 0.0);
                vec3 _e438 = srgb_to_linear(_e436.xyz);
                skyl = (_e432 + _e438);
                float _e440 = nsk;
                nsk = (_e440 + 1.0);
            }
        }
    }
    vec3 _e446 = skyl;
    float _e447 = nsk;
    skyl = (_e446 / vec3(_e447));
    vec3 _e454 = skyl;
    amb_1 = mix(vec3(0.03, 0.035, 0.05), ((_e454 * 0.85) + vec3(0.04)), day_2);
    float _e479 = warm;
    sunc_1 = ((mix(vec3(1.35, 1.24, 1.06), mix(vec3(1.5, 0.68, 0.3), vec3(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun_2.y)), _e479) * sun_up) + (vec3(0.07, 0.09, 0.14) * moon));
    vec4 _e491 = _group_0_binding_4_fs.fog_color;
    vec3 _e493 = srgb_to_linear(_e491.xyz);
    vec3 _e498 = skyl;
    haze_c = mix(vec3(0.02, 0.025, 0.04), (_e498 * 1.05), day_2);
    float _e503 = ss_level(_e7);
    float _e504 = ss_hold(_e7, _e503);
    bool _e505 = ss_have();
    float sp_1 = (_e505 ? _e504 : 0.0);
    vec3 _e508 = ss_sun();
    vec3 _e509 = L_2;
    L_2 = normalize(mix(_e509, _e508, sp_1));
    float _e512 = warm;
    warm = mix(_e512, 0.9, sp_1);
    vec3 _e515 = sunc_1;
    sunc_1 = mix(_e515, vec3(1.55, 0.92, 0.55), sp_1);
    vec3 _e521 = skyl;
    skyl = mix(_e521, vec3(0.52, 0.42, 0.7), sp_1);
    vec3 _e527 = amb_1;
    amb_1 = mix(_e527, vec3(0.3, 0.22, 0.42), sp_1);
    vec3 _e533 = haze_c;
    haze_c = mix(_e533, vec3(0.95, 0.55, 0.5), sp_1);
    if (true) {
        bool _e542 = ss_have();
        local_90 = _e542;
    } else {
        local_90 = false;
    }
    bool _e544 = local_90;
    if (_e544) {
        if ((sp_1 > 0.0)) {
            if (_e225) {
                vec3 _e547 = ss_sunset(rd_17);
                skyc = _e547;
                vec4 _e549 = ss_clouds(rd_17, _e7);
                vec3 _e550 = skyc;
                skyc = mix(_e550, _e549.xyz, _e549.w);
                vec3 _e554 = skyc;
                vec3 _e555 = ss_sky_sun(rd_17, _e7);
                skyc = (_e554 + (_e555 * (1.0 - (0.85 * _e549.w))));
                vec3 _e563 = col_2;
                vec3 _e564 = skyc;
                col_2 = mix(_e563, _e564, sp_1);
            } else {
                {
                    float amp_3 = ((((_e503 / 6.0) * 0.0024) * smoothstep(40.0, 300.0, scene_len_4)) * sp_1);
                    if ((amp_3 > 0.0)) {
                        float _e585 = gnoise3_(vec3((in_3.position.xy / vec2(22.0)), (_e7 * 1.7)));
                        float _e599 = gnoise3_(vec3(((in_3.position.xy / vec2(31.0)) + vec2(9.0)), (_e7 * 1.3)));
                        vec2 off_5 = (vec2((_e585 - 0.5), (_e599 - 0.5)) * amp_3);
                        vec2 _e606 = uv_4;
                        vec4 _e609 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e606 + off_5))), 0.0);
                        vec3 _e611 = srgb_to_linear(_e609.xyz);
                        col_2 = _e611;
                    }
                }
                vec3 _e612 = col_2;
                vec3 _e613 = ss_grade(_e612, scene_len_4, rd_17, sp_1);
                col_2 = _e613;
            }
        }
    }
    if (true) {
        local_91 = !(_e225);
    } else {
        local_91 = false;
    }
    bool _e619 = local_91;
    if (_e619) {
        local_92 = have;
    } else {
        local_92 = false;
    }
    bool _e623 = local_92;
    if (_e623) {
        bool _e626 = ss_have();
        local_93 = _e626;
    } else {
        local_93 = false;
    }
    bool _e628 = local_93;
    if (_e628) {
        local_94 = (a_25 > 0.0);
    } else {
        local_94 = false;
    }
    bool _e634 = local_94;
    if (_e634) {
        local_95 = (a_25 < 26.0);
    } else {
        local_95 = false;
    }
    bool _e640 = local_95;
    if (_e640) {
        vec3 q_27 = (_e230 - C_10);
        float rr_1 = length(q_27.xz);
        float _e645 = pl_w(12u);
        if ((rr_1 < (_e645 * 1.05))) {
            vec2 _e651 = pl_land(q_27.xz, 0.0);
            float gl = _e651.x;
            if ((q_27.y < (gl + 3.0))) {
                float _e661 = pl_w(9u);
                float _e667 = pl_w(9u);
                float rel_a = ((atan(q_27.z, q_27.x) - _e661) - (floor(((atan(q_27.z, q_27.x) - _e667) / TAU)) * TAU));
                float kk = roundEven((rel_a / 1.2566371));
                float dd_1 = abs((rel_a - ((kk * TAU) / 5.0)));
                vec2 p1_ = vec2(_e645, 0.0);
                float _e687 = pl_w(13u);
                vec2 p2_1 = (_e687 * vec2(0.8090279, 0.5877703));
                vec2 e_13 = (p2_1 - p1_);
                float edge_4 = ((p1_.x * e_13.y) / max(((cos(dd_1) * e_13.y) - (sin(dd_1) * e_13.x)), 0.0001));
                float u_24 = (rr_1 / edge_4);
                float _e707 = ss_plough_t(rr_1);
                if ((u_24 < 1.0)) {
                    local_96 = (a_25 > _e707);
                } else {
                    local_96 = false;
                }
                bool _e714 = local_96;
                if (_e714) {
                    float s2_ = (a_25 - _e707);
                    float g_5 = (((exp((-(s2_) / 3.5)) * 0.85) + (0.3 * exp((-(s2_) / 14.0)))) * smoothstep(0.0, 0.08, s2_));
                    float _e742 = vnoise(((q_27.xz / vec2(5.0)) + vec2((a_25 * 0.7), 0.0)));
                    float core_2 = pow(clamp((1.0 - u_24), 0.0, 1.0), 0.5);
                    vec3 lava = mix(vec3(2.2, 0.5, 0.08), vec3(3.0, 1.3, 0.3), _e742);
                    vec3 _e757 = col_2;
                    col_2 = (_e757 + (((((lava * g_5) * (0.3 + (0.7 * _e742))) * core_2) * 1.6) * _e44));
                }
            }
        }
    }
    if (true) {
        local_97 = (a_25 > 0.0);
    } else {
        local_97 = false;
    }
    bool _e777 = local_97;
    if (_e777) {
        local_98 = (a_25 < 3.0);
    } else {
        local_98 = false;
    }
    bool _e783 = local_98;
    if (_e783) {
        bool _e808 = ss_soft();
        flash = (_e808 ? ((0.45 * exp((-(a_25) / 0.5))) + (0.25 * exp((-(a_25) / 0.9)))) : (exp((-(a_25) / 0.16)) + (0.25 * exp((-(a_25) / 0.9)))));
        vec3 Pf = (C_10 + vec3(0.0, 25.0, 0.0));
        float df = length(Pf);
        float cth = dot(rd_17, (Pf / vec3(df)));
        float th_2 = sqrt(max((2.0 * (1.0 - cth)), 0.0));
        vec3 fire_c = vec3(3.2, 1.55, 0.5);
        vec3 _e830 = col_2;
        float _e831 = flash;
        col_2 = (_e830 + (((fire_c * _e831) * ((0.12 / (1.0 + pow((th_2 / 0.035), 2.0))) + (0.025 * exp((-(th_2) / 0.4))))) * _e44));
        if (!(_e225)) {
            float dl_1 = length((_e230 - Pf));
            vec3 _e854 = col_2;
            float _e856 = flash;
            col_2 = (_e854 + (((((_e245 * fire_c) * _e856) * 2.0) / vec3((1.0 + pow((dl_1 / 110.0), 2.0)))) * _e44));
        }
    }
    if (true) {
        local_99 = !(_e225);
    } else {
        local_99 = false;
    }
    bool _e875 = local_99;
    if (_e875) {
        local_100 = have;
    } else {
        local_100 = false;
    }
    bool _e879 = local_100;
    if (_e879) {
        local_101 = (a_25 > 0.3);
    } else {
        local_101 = false;
    }
    bool _e885 = local_101;
    if (_e885) {
        local_102 = (a_25 < SS_SMOKE_GONE);
    } else {
        local_102 = false;
    }
    bool _e891 = local_102;
    if (_e891) {
        float _e895 = L_2.y;
        local_103 = (_e895 > 0.02);
    } else {
        local_103 = false;
    }
    bool _e899 = local_103;
    if (_e899) {
        float _e906 = _group_0_binding_4_fs.mod_params[3].w;
        local_104 = ((uint((_e906 + 0.01)) & 1u) == 0u);
    } else {
        local_104 = false;
    }
    bool _e915 = local_104;
    if (_e915) {
        vec3 _e916 = L_2;
        float _e919 = ign(in_3.position.xy);
        float _e920 = pl_shadow(_e230, _e916, a_25, C_10, _e919);
        vec3 _e921 = col_2;
        col_2 = (_e921 * (1.0 - ((((0.7 * (1.0 - _e920)) * sun_up) * _e44) * fade_1)));
    }
    if (true) {
        vec3 _e933 = col_2;
        col_2 = ((_e933 * up_2.w) + up_2.xyz);
    }
    if (false) {
        local_105 = have;
    } else {
        local_105 = false;
    }
    bool _e942 = local_105;
    if (_e942) {
        local_106 = (_e7 > PL_SEEN);
    } else {
        local_106 = false;
    }
    bool _e948 = local_106;
    if (_e948) {
        local_107 = (_e7 < 22.0);
    } else {
        local_107 = false;
    }
    bool _e954 = local_107;
    if (_e954) {
        int _e955 = pl_n();
        float _e957 = pl_w(1u);
        float _e959 = pl_w(2u);
        float thead_1 = min(_e7, PL_HIT);
        int last_1 = min(int(floor(((thead_1 - _e957) / _e959))), (_e955 - 1));
        vec3 sd = vec3((float((seed_20 % 97u)) * 3.1), (float((seed_20 % 89u)) * 1.7), 0.0);
        vec3 _e990 = pl_trail_pt(0, last_1, thead_1, _e7, seed_20);
        pa = (_e990 + C_10);
        vec3 _e993 = pa;
        pv = _e993;
        vec3 _e997 = pa;
        pc_1 = _e997;
        bool loop_init_19 = true;
        while(true) {
            if (!loop_init_19) {
                int _e1781 = i_26;
                i_26 = (_e1781 + 1);
            }
            loop_init_19 = false;
            int _e1003 = i_26;
            if ((_e1003 <= last_1)) {
            } else {
                break;
            }
            {
                int _e1005 = i_26;
                if (((_e1005 % 8) == 0)) {
                    int _e1012 = i_26;
                    local_108 = ((_e1012 + 8) <= last_1);
                } else {
                    local_108 = false;
                }
                bool _e1017 = local_108;
                if (_e1017) {
                    int _e1018 = i_26;
                    vec3 _e1021 = pl_trail_pt((_e1018 + 8), last_1, thead_1, _e7, seed_20);
                    vec3 pg = (_e1021 + C_10);
                    vec3 _e1023 = pa;
                    vec3 cg = (0.5 * (_e1023 + pg));
                    int _e1027 = i_26;
                    float ag = max((_e7 - (_e957 + (_e959 * float(_e1027)))), 0.0);
                    vec3 _e1034 = pa;
                    float rg = (((0.65 * length((pg - _e1034))) + (7.4800005 * (7.0 + (5.5 * sqrt(ag))))) + 4.0);
                    float tg_2 = max(dot(cg, rd_17), 0.0);
                    if (!((length((cg - (rd_17 * tg_2))) > rg))) {
                        local_109 = ((tg_2 - rg) > scene_len_4);
                    } else {
                        local_109 = true;
                    }
                    bool _e1062 = local_109;
                    if (_e1062) {
                        pa = pg;
                        have_pv = false;
                        have_pc = false;
                        int _e1065 = i_26;
                        i_26 = (_e1065 + 7);
                        continue;
                    }
                }
                bool _e1068 = have_pv;
                if (!(_e1068)) {
                    int _e1070 = i_26;
                    vec3 _e1073 = pl_trail_pt((_e1070 - 1), last_1, thead_1, _e7, seed_20);
                    pv = (_e1073 + C_10);
                }
                vec3 _e1075 = pc_1;
                pb = _e1075;
                bool _e1077 = have_pc;
                if (!(_e1077)) {
                    int _e1079 = i_26;
                    vec3 _e1082 = pl_trail_pt((_e1079 + 1), last_1, thead_1, _e7, seed_20);
                    pb = (_e1082 + C_10);
                }
                vec3 _e1084 = pb;
                vec3 _e1085 = pb;
                vec3 _e1086 = pa;
                pn = (_e1084 + (_e1085 - _e1086));
                int _e1090 = i_26;
                if ((_e1090 < last_1)) {
                    int _e1092 = i_26;
                    vec3 _e1095 = pl_trail_pt((_e1092 + 2), last_1, thead_1, _e7, seed_20);
                    pn = (_e1095 + C_10);
                }
                vec3 _e1097 = pn;
                pc_1 = _e1097;
                have_pc = true;
                vec3 pa_2 = pa;
                vec3 pv_1 = pv;
                vec3 _e1101 = pa;
                pv = _e1101;
                have_pv = true;
                vec3 _e1103 = pb;
                pa = _e1103;
                vec3 _e1104 = pb;
                vec3 ab_6 = (_e1104 - pa_2);
                float len_ab = max(length(ab_6), 0.0001);
                vec3 da = (ab_6 / vec3(len_ab));
                int _e1111 = i_26;
                float te_a = (_e957 + (_e959 * float(_e1111)));
                float age_a = max((_e7 - te_a), 0.0);
                na = da;
                oa = pa_2;
                int _e1120 = i_26;
                if ((_e1120 == 0)) {
                    oa = (pa_2 - (da * (2.0 + (2.0 * sqrt(age_a)))));
                } else {
                    na = normalize((da + normalize(((pa_2 - pv_1) + vec3(0.0, 1e-5, 0.0)))));
                }
                nb = da;
                vec3 _e1140 = pb;
                ob = _e1140;
                int _e1142 = i_26;
                if ((_e1142 < last_1)) {
                    vec3 _e1144 = pn;
                    vec3 _e1145 = pb;
                    nb = normalize((da + normalize(((_e1144 - _e1145) + vec3(0.0, 1e-5, 0.0)))));
                } else {
                    vec3 _e1155 = pb;
                    ob = (_e1155 + ((da * (12.0 + (8.0 * sqrt(max((_e7 - thead_1), 0.0))))) * step(PL_HIT, _e7)));
                }
                vec3 _e1169 = oa;
                vec3 _e1170 = na;
                vec2 _e1171 = pl_half(rd_17, _e1169, _e1170);
                vec3 _e1172 = ob;
                vec3 _e1173 = nb;
                vec2 _e1175 = pl_half(rd_17, _e1172, -(_e1173));
                float t1_2 = max(max(_e1171.x, _e1175.x), 0.0);
                float t2_ = min(min(_e1171.y, _e1175.y), scene_len_4);
                if ((t2_ <= t1_2)) {
                    continue;
                }
                vec3 _e1186 = pb;
                vec3 _e1189 = pl_ray_seg(rd_17, pa_2, _e1186, -10000.0, 10000.0);
                float tn_1 = clamp(_e1189.y, t1_2, t2_);
                float sz_1 = clamp((dot(((rd_17 * tn_1) - pa_2), da) / len_ab), 0.0, 1.0);
                vec3 cp = ((pa_2 + (ab_6 * sz_1)) + ((rd_17 * _e1189.y) - (pa_2 + (ab_6 * _e1189.z))));
                float te_1 = clamp((te_a + (_e959 * sz_1)), _e957, thead_1);
                float age_1 = max((_e7 - te_1), 0.0);
                float dive = smoothstep(11.3, 13.9, te_1);
                float smk_1 = smoothstep(12.8, 15.8, te_1);
                float rad = (SS_TRAIL * mix((3.0 + (3.0 * sqrt(age_1))), mix((6.0 + (5.0 * sqrt(age_1))), (7.0 + (5.5 * sqrt(age_1))), dive), smk_1));
                if ((_e1189.x < (rad * 3.4))) {
                    float sw_3 = ((2.2 * rad) + 3.0);
                    int _e1247 = i_26;
                    vec3 _e1248 = pl_trail_drift(_e1247, age_a, seed_20);
                    vec3 la = (pa_2 - _e1248);
                    vec3 _e1250 = pb;
                    lb = _e1250;
                    int _e1252 = i_26;
                    if ((_e1252 < last_1)) {
                        vec3 _e1254 = pb;
                        int _e1255 = i_26;
                        vec3 _e1262 = pl_trail_drift((_e1255 + 1), max((_e7 - (te_a + _e959)), 0.0), seed_20);
                        lb = (_e1254 - _e1262);
                    }
                    vec3 _e1264 = lb;
                    vec3 laid = (mix(la, _e1264, sz_1) - C_10);
                    vec3 across = (((cp - (pa_2 + (ab_6 * sz_1))) / vec3(sw_3)) + sd);
                    float lv = log2((sw_3 / 8.0));
                    float lk = floor(lv);
                    float lf_1 = (lv - lk);
                    float sA = (8.0 * exp2(lk));
                    vec3 qa_1 = (((laid / vec3(sA)) + across) + vec3((lk * 17.3), (lk * 5.1), 0.0));
                    vec3 qb = (((laid / vec3((2.0 * sA))) + across) + vec3(((lk + 1.0) * 17.3), ((lk + 1.0) * 5.1), 0.0));
                    float lsp = (1.0 / sqrt(((lf_1 * lf_1) + ((1.0 - lf_1) * (1.0 - lf_1)))));
                    float sn = max(length(cross(rd_17, da)), 0.08);
                    float qs_1 = (1.0 / ((2.2 * rad) + 3.0));
                    float along_1 = (((tn_1 * px_a) / sn) * qs_1);
                    float thru = (((((2.0 * sqrt(max((((2.1 * rad) * rad) - (_e1189.x * _e1189.x)), 0.0))) * abs(dot(rd_17, da))) / sn) * qs_1) + 0.001);
                    float w1_ = min(clamp((2.0 * sqrt((1.0 / thru))), 0.0, 1.0), clamp((2.0 - (10.0 * along_1)), 0.0, 1.0));
                    float w2_ = min(clamp((2.0 * sqrt((0.385 / thru))), 0.0, 1.0), clamp((2.0 - ((10.0 * along_1) * 2.6)), 0.0, 1.0));
                    float w3_ = min(clamp((2.0 * sqrt((0.164 / thru))), 0.0, 1.0), clamp((2.0 - ((10.0 * along_1) * 6.1)), 0.0, 1.0));
                    n1_ = 0.5;
                    n2_1 = 0.5;
                    n3_ = 0.5;
                    if ((w1_ > 0.0)) {
                        vec3 o_9 = vec3(0.0, 0.0, (0.06 * age_1));
                        float _e1403 = gnoise3_((qa_1 + o_9));
                        float _e1405 = gnoise3_((qb + o_9));
                        n1_ = (0.5 + ((mix(_e1403, _e1405, lf_1) - 0.5) * lsp));
                    }
                    if ((w2_ > 0.0)) {
                        vec3 o_10 = vec3(4.0, (0.08 * age_1), 1.0);
                        float _e1422 = gnoise3_(((qa_1 * 2.6) + o_10));
                        float _e1426 = gnoise3_(((qb * 2.6) + o_10));
                        n2_1 = (0.5 + ((mix(_e1422, _e1426, lf_1) - 0.5) * lsp));
                    }
                    if ((w3_ > 0.0)) {
                        vec3 o_11 = vec3(1.0, 7.0, (0.15 * age_1));
                        float _e1443 = gnoise3_(((qa_1 * 6.1) + o_11));
                        float _e1447 = gnoise3_(((qb * 6.1) + o_11));
                        n3_ = (0.5 + ((mix(_e1443, _e1447, lf_1) - 0.5) * lsp));
                    }
                    float _e1456 = n1_;
                    float _e1464 = n2_1;
                    float _e1471 = n3_;
                    float puff = (((0.5 + ((0.62 * w1_) * (_e1456 - 0.5))) + ((0.3 * w2_) * (_e1464 - 0.5))) + ((0.08 * w3_) * (_e1471 - 0.5)));
                    float rw = (rad * (0.45 + (1.0 * puff)));
                    float rr_2 = (_e1189.x / rw);
                    float prof = (exp(((-(rr_2) * rr_2) * 1.4)) * smoothstep(2.3, 1.5, rr_2));
                    float ka = ((1.183 * sn) / rw);
                    float _e1498 = pl_erf(((t2_ - _e1189.y) * ka));
                    float _e1502 = pl_erf(((t1_2 - _e1189.y) * ka));
                    float gin = ((0.5 * (_e1498 - _e1502)) / max(sn, 0.5));
                    float thr = (mix(0.32, 0.12, smk_1) + (0.38 * smoothstep(1.5, 18.0, age_1)));
                    float m_7 = (((puff - thr) * 3.2) + (0.3 * exp((-(age_1) / 0.8))));
                    float sl = ((0.448 * sqrt((((0.384 * (1.0 - (w1_ * w1_))) + (0.09 * (1.0 - (w2_ * w2_)))) + (0.0064 * (1.0 - (w3_ * w3_)))))) + 0.001);
                    float dens_1 = clamp((sl * log((1.0 + exp(clamp((m_7 / sl), -30.0, 30.0))))), 0.0, 1.0);
                    float sig = (((((0.26 * exp((-(age_1) / 6.0))) + ((0.25 * exp((-(age_1) / 0.7))) * dive)) * mix(0.35, 1.0, smk_1)) * fade_1) * (1.0 - smoothstep(18.0, 22.0, _e7)));
                    float dtau = (((((sig * prof) * dens_1) * 1.6) * rad) * gin);
                    vec3 axis_1 = (pa_2 + (ab_6 * sz_1));
                    vec3 nrm_1 = normalize((((cp - axis_1) - (rd_17 * (0.6 * rad))) + vec3(0.0, 0.0001, 0.0)));
                    float _e1604 = n1_;
                    float ln = (0.5 + (w1_ * (_e1604 - 0.5)));
                    vec3 _e1610 = L_2;
                    float lit_4 = ((0.35 + (0.65 * clamp(((dot(nrm_1, _e1610) * 0.5) + 0.5), 0.0, 1.0))) * (0.6 + ((0.8 * ln) * ln)));
                    alb = mix(vec3(0.5, 0.5, 0.52), vec3(0.17, 0.145, 0.125), smk_1);
                    vec3 _e1637 = alb;
                    vec3 _e1638 = alb;
                    alb = mix(_e1637, ((_e1638 * 1.35) + vec3(0.03)), smoothstep(4.0, 20.0, age_1));
                    vec3 _e1648 = alb;
                    vec3 _e1649 = sunc_1;
                    vec3 _e1653 = amb_1;
                    c_20 = (_e1648 * (((_e1649 * lit_4) * 0.85) + (_e1653 * (0.6 + (0.4 * ln)))));
                    vec3 _e1662 = c_20;
                    c_20 = (_e1662 + ((((vec3(1.9, 0.75, 0.22) * exp((-(age_1) / 0.12))) * dive) * step(_e7, 17.3)) * (0.4 + (0.6 * ln))));
                    vec3 _e1682 = c_20;
                    vec3 _e1683 = haze_c;
                    c_20 = mix(_e1682, _e1683, ((1.0 - exp((-(tn_1) / 3000.0))) * 0.75));
                    vec3 _e1693 = tc;
                    vec3 _e1694 = c_20;
                    tc = (_e1693 + (_e1694 * dtau));
                    float _e1697 = tau_5;
                    tau_5 = (_e1697 + dtau);
                    float gx = length(((rd_17 * tn_1) - axis_1));
                    float chord = (2.0 * sqrt(max(((rad * rad) - (gx * gx)), 0.0)));
                    float fl_3 = ((dive * exp((-(age_1) / 0.13))) * step(_e7, 17.05));
                    float fw_1 = (rad * (0.75 - (0.35 * clamp((age_1 / 0.3), 0.0, 1.0))));
                    float fprof = (exp((-(pow((gx / max(fw_1, 0.5)), 2.0)) * 1.6)) * min((fw_1 * 0.5), 1.0));
                    vec3 _e1740 = glow;
                    glow = max(_e1740, (((mix(vec3(3.2, 1.0, 0.18), vec3(4.0, 2.6, 1.0), exp((-(age_1) / 0.06))) * fl_3) * 1.6) * fprof));
                    float fh = (((1.0 - dive) * exp((-(age_1) / 0.45))) * step(_e7, PL_HIT));
                    vec3 _e1769 = glow;
                    glow = max(_e1769, ((vec3(2.4, 2.3, 2.1) * fh) * min((chord * 0.6), 1.2)));
                }
            }
        }
        float _e1784 = tau_5;
        if ((_e1784 > 0.0)) {
            float _e1787 = tau_5;
            float al_1 = (1.0 - exp(-(_e1787)));
            if (false) {
                vec3 _e1793 = col_2;
                vec3 _e1794 = tc;
                float _e1795 = tau_5;
                col_2 = mix(_e1793, (_e1794 / vec3(_e1795)), (al_1 * _e44));
            } else {
                vec3 _e1800 = tc;
                float _e1801 = tau_5;
                pl_over(hc, (_e1800 / vec3(_e1801)), (al_1 * _e44));
            }
        }
        if (false) {
            vec3 _e1806 = col_2;
            vec3 _e1807 = glow;
            col_2 = (_e1806 + (_e1807 * _e44));
        } else {
            vec4 _e1810 = hc;
            vec3 _e1812 = glow;
            float _e1816 = hc.w;
            hc = vec4((_e1810.xyz + (_e1812 * _e44)), _e1816);
        }
    }
    if (have) {
        local_110 = (_e7 > 10.0);
    } else {
        local_110 = false;
    }
    bool _e1823 = local_110;
    if (_e1823) {
        local_111 = (_e7 < 24.0);
    } else {
        local_111 = false;
    }
    bool _e1829 = local_111;
    if (_e1829) {
        float _e1831 = pl_w(7u);
        int nf = min(int((_e1831 + 0.5)), 32);
        bool loop_init_20 = true;
        while(true) {
            if (!loop_init_20) {
                int _e2189 = f_16;
                f_16 = (_e2189 + 1);
            }
            loop_init_20 = false;
            int _e1847 = f_16;
            if ((_e1847 < nf)) {
            } else {
                break;
            }
            {
                int _e1851 = f_16;
                uint b_18 = (PL_FR + (PL_FW * uint(_e1851)));
                float _e1855 = pl_w(b_18);
                float s_19 = (_e7 - _e1855);
                if ((s_19 <= 0.0)) {
                    continue;
                }
                float _e1861 = pl_w((b_18 + 1u));
                float _e1864 = pl_w((b_18 + 2u));
                float _e1867 = pl_w((b_18 + 3u));
                bool spark = (_e1867 > 0.5);
                float _e1872 = pl_w((b_18 + 4u));
                float kd = max(_e1872, 0.05);
                float _e1877 = pl_w((b_18 + 5u));
                float _e1880 = pl_w((b_18 + 6u));
                float _e1883 = pl_w((b_18 + 7u));
                vec3 p0_4 = (vec3(_e1877, _e1880, _e1883) + C_10);
                float _e1888 = pl_w((b_18 + 8u));
                float _e1891 = pl_w((b_18 + 9u));
                float _e1894 = pl_w((b_18 + 10u));
                vec3 v0_2 = vec3(_e1888, _e1891, _e1894);
                if (true) {
                    local_112 = (s_19 < _e1861);
                } else {
                    local_112 = false;
                }
                bool _e1901 = local_112;
                if (_e1901) {
                    vec3 _e1902 = pl_frag(p0_4, v0_2, kd, s_19);
                    vec3 _e1909 = pl_frag(p0_4, v0_2, kd, max((s_19 - (spark ? 0.05 : 0.03)), 0.0));
                    vec3 _e1910 = ray_seg(rd_17, _e1902, _e1909);
                    if ((_e1910.y < (true ? min((scene_len_4 + 2.0), up_t) : (scene_len_4 + 2.0)))) {
                        float w_14 = max(_e1864, ((_e1910.y * px_a) * 0.8));
                        float e_14 = min((_e1864 / w_14), 1.0);
                        float u_25 = (s_19 / _e1861);
                        vec3 hot_5 = (spark ? vec3(4.0, 3.2, 1.8) : mix(vec3(4.0, 2.3, 1.0), vec3(2.6, 0.75, 0.12), u_25));
                        int _e1945 = f_16;
                        float fl_4 = (0.75 + (0.25 * sin(((_e7 * 41.0) + (float(_e1945) * 2.3)))));
                        vec3 _e1955 = fglow;
                        fglow = (_e1955 + (((((hot_5 * ((exp(-(pow((_e1910.x / w_14), 2.0))) * 3.0) + (0.25 * exp((-(_e1910.x) / (w_14 * 4.0)))))) * e_14) * e_14) * (1.0 - (u_25 * u_25))) * fl_4));
                    }
                }
                if (false) {
                    local_113 = !(spark);
                } else {
                    local_113 = false;
                }
                bool _e1987 = local_113;
                if (_e1987) {
                    float s_hi = min(s_19, _e1861);
                    float s_lo = max((s_19 - 3.5), 0.0);
                    vec3 _e1993 = pl_frag(p0_4, v0_2, kd, s_hi);
                    vec3 _e1994 = pl_frag(p0_4, v0_2, kd, s_lo);
                    vec3 cq_1 = (0.5 * (_e1994 + _e1993));
                    float rq = (((0.75 * length((_e1993 - _e1994))) + ((2.0 * _e1864) * (0.6 + (1.1 * sqrt((s_19 - s_lo)))))) + 3.0);
                    float tq_2 = max(dot(cq_1, rd_17), 0.0);
                    if ((s_hi > s_lo)) {
                        local_114 = (length((cq_1 - (rd_17 * tq_2))) < rq);
                    } else {
                        local_114 = false;
                    }
                    bool _e2025 = local_114;
                    if (_e2025) {
                        local_115 = ((tq_2 - rq) < scene_len_4);
                    } else {
                        local_115 = false;
                    }
                    bool _e2031 = local_115;
                    if (_e2031) {
                        qa = _e1994;
                        j_3 = 1;
                        bool loop_init_21 = true;
                        while(true) {
                            if (!loop_init_21) {
                                int _e2186 = j_3;
                                j_3 = (_e2186 + 1);
                            }
                            loop_init_21 = false;
                            int _e2035 = j_3;
                            if ((_e2035 <= 8)) {
                            } else {
                                break;
                            }
                            {
                                int _e2039 = j_3;
                                float sj = (s_lo + (((s_hi - s_lo) * float(_e2039)) / 8.0));
                                vec3 _e2045 = pl_frag(p0_4, v0_2, kd, sj);
                                vec3 _e2046 = qa;
                                vec3 _e2047 = ray_seg(rd_17, _e2046, _e2045);
                                float age_2 = (s_19 - (sj - (((s_hi - s_lo) / 8.0) * (1.0 - _e2047.z))));
                                float rad_1 = (_e1864 * (0.6 + (1.1 * sqrt(age_2))));
                                if ((_e2047.x < (rad_1 * 2.0))) {
                                    local_116 = (_e2047.y < (scene_len_4 + rad_1));
                                } else {
                                    local_116 = false;
                                }
                                bool _e2073 = local_116;
                                if (_e2073) {
                                    if (!((_e2047.z < 0.9999))) {
                                        int _e2082 = j_3;
                                        local_118 = (_e2082 == 8);
                                    } else {
                                        local_118 = true;
                                    }
                                    bool _e2086 = local_118;
                                    local_117 = _e2086;
                                } else {
                                    local_117 = false;
                                }
                                bool _e2088 = local_117;
                                if (_e2088) {
                                    vec3 cp_1 = (rd_17 * _e2047.y);
                                    int _e2098 = f_16;
                                    float _e2107 = gnoise3_((((cp_1 - C_10) / vec3(((2.5 * rad_1) + 1.0))) + vec3((float(_e2098) * 7.1), 0.0, (0.1 * age_2))));
                                    float prof_1 = exp((-(pow((_e2047.x / (rad_1 * (0.5 + _e2107))), 2.0)) * 1.4));
                                    float dens_2 = clamp((((_e2107 - 0.18) - (0.25 * smoothstep(0.5, 3.5, age_2))) * 3.0), 0.0, 1.0);
                                    float dtau_1 = ((((((0.5 * exp((-(age_2) / 1.8))) * prof_1) * dens_2) * 1.6) * rad_1) * fade_1);
                                    vec3 _e2146 = sunc_1;
                                    vec3 _e2149 = amb_1;
                                    c_21 = (vec3(0.19, 0.16, 0.14) * ((_e2146 * 0.75) + (_e2149 * 0.8)));
                                    vec3 _e2155 = c_21;
                                    c_21 = (_e2155 + ((vec3(1.6, 0.6, 0.15) * exp((-(age_2) / 0.1))) * step(s_19, _e1861)));
                                    vec3 _e2168 = c_21;
                                    vec3 _e2169 = haze_c;
                                    c_21 = mix(_e2168, _e2169, ((1.0 - exp((-(_e2047.y) / 3000.0))) * 0.75));
                                    vec3 _e2180 = ftc;
                                    vec3 _e2181 = c_21;
                                    ftc = (_e2180 + (_e2181 * dtau_1));
                                    float _e2184 = ftau;
                                    ftau = (_e2184 + dtau_1);
                                }
                                qa = _e2045;
                            }
                        }
                    }
                }
            }
        }
        float _e2192 = ftau;
        if ((_e2192 > 0.0)) {
            if (false) {
                vec3 _e2196 = col_2;
                vec3 _e2197 = ftc;
                float _e2198 = ftau;
                float _e2201 = ftau;
                col_2 = mix(_e2196, (_e2197 / vec3(_e2198)), ((1.0 - exp(-(_e2201))) * _e44));
            } else {
                vec3 _e2208 = ftc;
                float _e2209 = ftau;
                float _e2212 = ftau;
                pl_over(hc, (_e2208 / vec3(_e2209)), ((1.0 - exp(-(_e2212))) * _e44));
            }
        }
        vec3 _e2218 = col_2;
        vec3 _e2219 = fglow;
        col_2 = (_e2218 + ((_e2219 * _e44) * fade_1));
    }
    col_t = (true ? up_t : 1000000000.0);
    float cgrow_1 = ((1.0 + (0.012 * max((a_25 - 6.0), 0.0))) + (0.006 * max((a_25 - PL_SOFT0_), 0.0)));
    float _e2243 = pl_w(5u);
    vec3 _e2258 = pl_wind();
    vec3 ctop_1 = ((C_10 + vec3(0.0, (5.0 + (((1.08 * _e2243) * (1.0 + (0.006 * a_25))) * cgrow_1)), 0.0)) + (_e2258 * a_25));
    vec3 _e2268 = pl_ray_seg(rd_17, (C_10 - vec3(0.0, 30.0, 0.0)), ctop_1, 0.0, 1.0);
    if (false) {
        local_119 = have;
    } else {
        local_119 = false;
    }
    bool _e2273 = local_119;
    if (_e2273) {
        local_120 = (a_25 > 0.0);
    } else {
        local_120 = false;
    }
    bool _e2279 = local_120;
    if (_e2279) {
        local_121 = (a_25 < SS_SMOKE_GONE);
    } else {
        local_121 = false;
    }
    bool _e2285 = local_121;
    if (_e2285) {
        local_122 = (_e2268.x < ((230.0 * cgrow_1) + 80.0));
    } else {
        local_122 = false;
    }
    bool _e2295 = local_122;
    if (_e2295) {
        PlCol _e2296 = pl_column(a_25, C_10);
        cl = _e2296;
        int _e2299 = cl.n;
        if ((_e2299 > 0)) {
            vec3 _e2303 = cl.lo;
            vec3 _e2305 = cl.hi;
            vec2 _e2306 = pl_box(rd_17, _e2303, _e2305);
            float t1_3 = min(_e2306.y, scene_len_4);
            if ((t1_3 > _e2306.x)) {
                t_26 = _e2306.x;
                float _e2328 = ign((in_3.position.xy + vec2((fract((_e7 * 7.0)) * 37.0), 0.0)));
                float _e2330 = pl_w(5u);
                float _e2331 = warm;
                vec3 _e2336 = L_2;
                float ph_2 = (0.8 + ((0.5 + (1.6 * _e2331)) * pow(clamp(dot(rd_17, _e2336), 0.0, 1.0), 5.0)));
                float soft_2 = smoothstep(PL_SOFT0_, PL_SOFT1_, a_25);
                float lift_1 = (((_e2330 * 0.4) * smoothstep(PL_SOFT0_, 28.0, a_25)) - 30.0);
                float thin_1 = exp((-(max(((a_25 - PL_SOFT0_) - 4.0), 0.0)) / 3.5));
                bool loop_init_22 = true;
                while(true) {
                    if (!loop_init_22) {
                        int _e2780 = i_27;
                        i_27 = (_e2780 + 1);
                    }
                    loop_init_22 = false;
                    int _e2377 = i_27;
                    if ((_e2377 < 80)) {
                    } else {
                        break;
                    }
                    {
                        float _e2380 = t_26;
                        if (!((_e2380 > t1_3))) {
                            float _e2385 = tr_1;
                            local_123 = (_e2385 < 0.03);
                        } else {
                            local_123 = true;
                        }
                        bool _e2389 = local_123;
                        if (_e2389) {
                            break;
                        }
                        float _e2390 = t_26;
                        vec3 p_31 = (rd_17 * _e2390);
                        float _e2392 = pl_col_base(cl, p_31);
                        if ((_e2392 > 40.0)) {
                            float _e2395 = t_26;
                            t_26 = ((_e2395 + _e2392) - 34.0);
                            continue;
                        }
                        float _e2399 = t_26;
                        float st_2 = ((max(5.5, (_e2399 * 0.011)) * (0.75 + (0.5 * _e2328))) * (1.0 + (1.5 * soft_2)));
                        vec4 _e2415 = pl_col_sdf(cl, p_31, _e2392, true);
                        float ramp = clamp((-(_e2415.x) / (_e2415.z + (26.0 * soft_2))), 0.0, 1.0);
                        den = ((ramp * mix(clamp((0.15 + (1.7 * _e2415.w)), 0.0, 1.0), 1.0, (ramp * ramp))) * thin_1);
                        float _e2436 = den;
                        den = (_e2436 * smoothstep((lift_1 - 25.0), (lift_1 + 35.0), (p_31.y - C_10.y)));
                        if ((soft_2 > 0.0)) {
                            float _e2450 = den;
                            local_124 = (_e2450 > 0.002);
                        } else {
                            local_124 = false;
                        }
                        bool _e2454 = local_124;
                        if (_e2454) {
                            vec3 _e2458 = pl_wind();
                            float _e2469 = gnoise3_(((((p_31 + cam_7) * 0.09090909) - (_e2458 * (a_25 * 0.09))) + vec3(0.0, (-0.05 * a_25), 0.0)));
                            float _e2470 = den;
                            den = (_e2470 * mix(1.0, clamp((0.2 + (1.6 * _e2469)), 0.0, 1.0), soft_2));
                        }
                        float _e2479 = den;
                        if ((_e2479 > 0.002)) {
                            float _e2482 = tr_1;
                            if ((_e2482 > 0.25)) {
                                int _e2487 = nl_2;
                                local_125 = ((_e2487 % ((soft_2 > 0.25) ? 4 : 1)) == 0);
                            } else {
                                local_125 = false;
                            }
                            bool _e2497 = local_125;
                            if (!(_e2497)) {
                                int _e2501 = nl_2;
                                local_126 = (_e2501 == 0);
                            } else {
                                local_126 = true;
                            }
                            bool _e2505 = local_126;
                            if (_e2505) {
                                vec3 _e2506 = L_2;
                                vec3 fp_3 = (p_31 + (_e2506 * 5.0));
                                float _e2510 = pl_col_base(cl, fp_3);
                                vec4 _e2512 = pl_col_sdf(cl, fp_3, _e2510, false);
                                lc_face = (_e2512.x - _e2415.x);
                                vec3 _e2516 = L_2;
                                float _e2520 = pl_col_base(cl, (p_31 + (_e2516 * 11.0)));
                                float s1_2 = clamp(((8.0 - _e2520) / 22.0), 0.0, 1.0);
                                vec3 _e2526 = L_2;
                                float _e2530 = pl_col_base(cl, (p_31 + (_e2526 * 30.0)));
                                float s2_1 = clamp(((8.0 - _e2530) / 30.0), 0.0, 1.0);
                                vec3 _e2536 = L_2;
                                float _e2540 = pl_col_base(cl, (p_31 + (_e2536 * 62.0)));
                                float s3_ = clamp(((6.0 - _e2540) / 40.0), 0.0, 1.0);
                                lc_bulk = exp((-((((s1_2 * 10.0) + (s2_1 * 18.0)) + (s3_ * 22.0))) * 0.3));
                            }
                            int _e2558 = nl_2;
                            nl_2 = (_e2558 + 1);
                            float _e2561 = lc_face;
                            float lam_1 = mix(clamp((0.2 + (_e2561 / 5.0)), 0.0, 1.0), 0.65, soft_2);
                            float _e2569 = lc_bulk;
                            float tsun = (mix(_e2569, 0.7, soft_2) * lam_1);
                            float hy_1 = clamp(((p_31.y - C_10.y) / max(_e2330, 1.0)), 0.0, 1.0);
                            float deep = clamp((-(_e2392) / 45.0), 0.0, 1.0);
                            float ao = mix(((0.65 + (0.35 * _e2415.y)) * (1.0 - (0.55 * deep))), 0.75, soft_2);
                            float mv = ((0.9 + (0.2 * (_e2415.w - 0.5))) + (0.25 * (_e2415.y - 0.5)));
                            vec3 alb_1 = (mix(vec3(0.15, 0.105, 0.075), vec3(0.05, 0.046, 0.046), smoothstep(0.04, 0.4, hy_1)) * mv);
                            vec3 _e2622 = skyl;
                            vec3 _e2623 = skyl;
                            float _e2634 = warm;
                            vec3 skyg = (mix(mix(_e2622, vec3(dot(_e2623, vec3(0.2126, 0.7152, 0.0722))), 0.45), _e493, 0.15) * (1.0 - (0.35 * _e2634)));
                            float _e2653 = warm;
                            vec3 _e2661 = sunc_1;
                            c_22 = (alb_1 * (((skyg * ((0.48 * ao) * (0.3 + (0.7 * hy_1)))) + (((vec3(0.2, 0.17, 0.13) * day_2) * (1.0 - (0.6 * _e2653))) * ao)) + ((_e2661 * vec3(0.95, 0.85, 0.72)) * ((1.05 * tsun) * ph_2))));
                            float core_3 = exp((min(_e2392, 0.0) / 26.0));
                            float fire = ((((exp((-(a_25) / 0.35)) + (0.4 * exp((-(a_25) / 1.3)))) * exp((-(max((p_31.y - C_10.y), 0.0)) / (18.0 + (32.0 * min(a_25, 3.0)))))) * core_3) * core_3);
                            vec3 _e2707 = c_22;
                            c_22 = ((_e2707 * (1.0 - clamp((fire * 2.0), 0.0, 1.0))) + (mix(vec3(2.4, 0.62, 0.12), vec3(3.4, 1.45, 0.3), _e2415.y) * clamp((fire * 1.6), 0.0, 1.0)));
                            float _e2729 = den;
                            float ext = ((_e2729 * 0.4) * st_2);
                            float al_2 = (1.0 - exp(-(ext)));
                            vec3 _e2737 = acc_1;
                            float _e2738 = tr_1;
                            vec3 _e2740 = c_22;
                            acc_1 = (_e2737 + ((_e2738 * al_2) * _e2740));
                            float _e2743 = tmid;
                            float _e2744 = tr_1;
                            float _e2746 = t_26;
                            tmid = (_e2743 + ((_e2744 * al_2) * _e2746));
                            float _e2749 = wmid;
                            float _e2750 = tr_1;
                            wmid = (_e2749 + (_e2750 * al_2));
                            float _e2753 = tr_1;
                            tr_1 = (_e2753 * (1.0 - al_2));
                        }
                        float _e2757 = t_26;
                        int _e2765 = i_27;
                        t_26 = (_e2757 + ((_e2415.x > 0.0) ? max((0.55 * _e2415.x), (((0.12 * st_2) + 0.25) * min((1.0 + (0.06 * float(_e2765))), 2.5))) : st_2));
                    }
                }
                float _e2783 = tr_1;
                if ((_e2783 < 0.999)) {
                    float _e2786 = tmid;
                    float _e2787 = wmid;
                    float dist_1 = (_e2786 / max(_e2787, 0.0001));
                    float _e2791 = tr_1;
                    if ((_e2791 < 0.5)) {
                        col_t = dist_1;
                    }
                    float ap_1 = (1.0 - exp((-(dist_1) / 2600.0)));
                    vec3 _e2800 = acc_1;
                    float _e2801 = tr_1;
                    vec3 _e2808 = haze_c;
                    vec3 ccol = mix((_e2800 / vec3(max((1.0 - _e2801), 0.0001))), _e2808, (ap_1 * 0.8));
                    if (false) {
                        vec3 _e2813 = col_2;
                        float _e2814 = tr_1;
                        col_2 = mix(_e2813, ccol, (((1.0 - _e2814) * _e44) * fade_1));
                    } else {
                        float _e2820 = tr_1;
                        pl_over(hc, ccol, (((1.0 - _e2820) * _e44) * fade_1));
                    }
                }
            }
        }
    }
    if (true) {
        bool _e2828 = ss_have();
        local_127 = _e2828;
    } else {
        local_127 = false;
    }
    bool _e2830 = local_127;
    if (_e2830) {
        local_128 = (_e7 >= SS_CONV);
    } else {
        local_128 = false;
    }
    bool _e2836 = local_128;
    if (_e2836) {
        local_129 = (_e7 < 21.8);
    } else {
        local_129 = false;
    }
    bool _e2842 = local_129;
    if (_e2842) {
        if ((_e7 < PL_HIT)) {
            SsFrame _e2854 = ss_frame(_e7, C_10, me_4);
            if ((_e2854.show > 0.0)) {
                float tO_1 = dot(rd_17, _e2854.O);
                float dp_2 = length(((rd_17 * tO_1) - _e2854.O));
                if ((tO_1 > 0.0)) {
                    local_130 = (dp_2 < (1.6 * _e2854.R));
                } else {
                    local_130 = false;
                }
                bool _e2873 = local_130;
                if (_e2873) {
                    vec3 _e2876 = sunc_1;
                    vec3 _e2877 = amb_1;
                    vec4 _e2878 = ss_draw(_e2854, rd_17, scene_len_4, -1, 0.0, _e7, _e508, _e2876, _e2877);
                    best = _e2878;
                }
                vec3 _e2879 = ss_glow(_e2854, rd_17, scene_len_4, _e7);
                glow_1 = (_e2879 * smoothstep(SS_CONV, 10.47, _e7));
            }
        } else {
            float tau_12 = (_e7 - PL_HIT);
            bool loop_init_23 = true;
            while(true) {
                if (!loop_init_23) {
                    int _e2947 = pk;
                    pk = (_e2947 + 1);
                }
                loop_init_23 = false;
                int _e2888 = pk;
                if ((_e2888 < 5)) {
                } else {
                    break;
                }
                {
                    int _e2891 = pk;
                    SsFrame _e2892 = ss_piece(_e2891, tau_12, C_10);
                    if ((_e2892.show <= 0.0)) {
                        continue;
                    }
                    vec3 cen = (_e2892.O + (_e2892.ey * (0.68 * _e2892.R)));
                    float tO_2 = dot(rd_17, cen);
                    if (!((tO_2 <= 0.0))) {
                        local_131 = (length(((rd_17 * tO_2) - cen)) > ((0.62 * _e2892.R) + _e2892.T));
                    } else {
                        local_131 = true;
                    }
                    bool _e2919 = local_131;
                    if (_e2919) {
                        continue;
                    }
                    int _e2920 = pk;
                    vec3 _e2924 = sunc_1;
                    vec3 _e2925 = amb_1;
                    vec4 _e2926 = ss_draw(_e2892, rd_17, scene_len_4, _e2920, (1.0 - _e2892.show), _e7, _e508, _e2924, _e2925);
                    if ((_e2926.w > 0.0)) {
                        float _e2933 = best.w;
                        if (!((_e2933 < 0.0))) {
                            float _e2941 = best.w;
                            local_133 = (_e2926.w < _e2941);
                        } else {
                            local_133 = true;
                        }
                        bool _e2944 = local_133;
                        local_132 = _e2944;
                    } else {
                        local_132 = false;
                    }
                    bool _e2946 = local_132;
                    if (_e2946) {
                        best = _e2926;
                    }
                }
            }
        }
        float _e2951 = best.w;
        if ((_e2951 > 0.0)) {
            float _e2955 = best.w;
            float _e2956 = col_t;
            float vis_4 = ((_e2955 > _e2956) ? 0.04 : 1.0);
            vec3 _e2961 = col_2;
            vec4 _e2962 = best;
            col_2 = mix(_e2961, _e2962.xyz, ((vis_4 * _e44) * fade_1));
        }
        vec3 _e2967 = col_2;
        vec3 _e2968 = glow_1;
        col_2 = (_e2967 + (_e2968 * _e44));
    }
    if (false) {
        local_134 = (a_25 > 0.0);
    } else {
        local_134 = false;
    }
    bool _e2977 = local_134;
    if (_e2977) {
        local_135 = (a_25 < 16.0);
    } else {
        local_135 = false;
    }
    bool _e2983 = local_135;
    if (_e2983) {
        float rf_1 = (PL_V * a_25);
        ylo = (min(C_10.y, me_4.y) - 6.0);
        yhi = (max(C_10.y, me_4.y) + 45.0);
        float _e2999 = pl_w(PL_HF);
        if ((_e2999 > 1.0)) {
            float _e3002 = ylo;
            float _e3005 = pl_w(2050u);
            ylo = min(_e3002, ((C_10.y + _e3005) - 6.0));
            float _e3010 = yhi;
            float _e3013 = pl_w(2051u);
            yhi = max(_e3010, ((C_10.y + _e3013) + 45.0));
        }
        if (!(_e225)) {
            vec3 sq = (_e230 - C_10);
            float _e3030 = pl_gref(length(sq.xz), me_4, C_10, dme_3);
            vec2 _e3031 = pl_land(sq.xz, _e3030);
            float off_6 = (sq.y - _e3031.x);
            float _e3035 = pl_w(2049u);
            float stp = ((2.0 * max(_e3035, 260.0)) / 95.0);
            loc_1 = vec4(sq.xz, clamp(off_6, -30.0, (2.5 + (0.1 * max((off_6 - 2.5), 0.0)))), ((stp * stp) * 0.6));
        }
        float _e3059 = col_t;
        t1_ = min(min(scene_len_4, _e3059), 1600.0);
        if ((abs(rd_17.y) > 1e-5)) {
            float _e3068 = ylo;
            float ya_1 = (_e3068 / rd_17.y);
            float _e3071 = yhi;
            float yb = (_e3071 / rd_17.y);
            float _e3074 = t0_;
            t0_ = max(_e3074, min(ya_1, yb));
            float _e3077 = t1_;
            t1_ = min(_e3077, max(ya_1, yb));
        } else {
            float _e3080 = ylo;
            if (!((_e3080 > 0.0))) {
                float _e3086 = yhi;
                local_136 = (_e3086 < 0.0);
            } else {
                local_136 = true;
            }
            bool _e3090 = local_136;
            if (_e3090) {
                t1_ = -1.0;
            }
        }
        float a2_ = max(dot(rd_17.xz, rd_17.xz), 1e-8);
        float bb = -(dot(rd_17.xz, C_10.xz));
        float cc = dot(C_10.xz, C_10.xz);
        float Ro = (rf_1 + 12.0);
        float Ri = max((rf_1 - 60.0), 0.0);
        float dout = ((bb * bb) - (a2_ * (cc - (Ro * Ro))));
        float din = ((bb * bb) - (a2_ * (cc - (Ri * Ri))));
        float _e3120 = t1_;
        float _e3121 = t0_;
        if ((_e3120 > _e3121)) {
            local_137 = (dout > 0.0);
        } else {
            local_137 = false;
        }
        bool _e3128 = local_137;
        if (_e3128) {
            float oa_2 = ((-(bb) - sqrt(dout)) / a2_);
            float ob_1 = ((-(bb) + sqrt(dout)) / a2_);
            seg = vec2[3](vec2(oa_2, ob_1), vec2(0.0, -1.0), vec2(0.0, -1.0));
            if ((din > 0.0)) {
                local_138 = (Ri > 0.0);
            } else {
                local_138 = false;
            }
            bool _e3158 = local_138;
            if (_e3158) {
                float ia = ((-(bb) - sqrt(din)) / a2_);
                float ib = ((-(bb) + sqrt(din)) / a2_);
                seg[0] = vec2(oa_2, ia);
                seg[1] = vec2(ib, ob_1);
                seg[2] = vec2(ia, ib);
                ns = int[3](12, 10, 6);
            }
            float _e3179 = t0_;
            float _e3180 = t1_;
            float mid_t = clamp((-(bb) / a2_), _e3179, _e3180);
            vec3 pm = ((rd_17 * mid_t) - C_10);
            float side_4 = clamp((abs(dot(normalize(rd_17.xz), (pm.xz / vec2(max(length(pm.xz), 1.0))))) * 1.6), 0.0, 1.0);
            float _e3213 = ign((in_3.position.xy + vec2(0.0, (fract((_e7 * 5.0)) * 53.0))));
            bool loop_init_24 = true;
            while(true) {
                if (!loop_init_24) {
                    int _e3353 = si;
                    si = (_e3353 + 1);
                }
                loop_init_24 = false;
                int _e3221 = si;
                if ((_e3221 < 3)) {
                } else {
                    break;
                }
                {
                    int _e3224 = si;
                    int k2_2 = order[_e3224];
                    float _e3229 = seg[k2_2].x;
                    float _e3230 = t0_;
                    float sa = max(_e3229, _e3230);
                    float _e3234 = seg[k2_2].y;
                    float _e3235 = t1_;
                    float sb_1 = min(_e3234, _e3235);
                    int n_9 = ns[k2_2];
                    if (!((n_9 == 0))) {
                        local_139 = (sb_1 <= sa);
                    } else {
                        local_139 = true;
                    }
                    bool _e3246 = local_139;
                    if (!(_e3246)) {
                        float _e3250 = tr_2;
                        local_140 = (_e3250 < 0.02);
                    } else {
                        local_140 = true;
                    }
                    bool _e3254 = local_140;
                    if (_e3254) {
                        continue;
                    }
                    i_28 = 0;
                    bool loop_init_25 = true;
                    while(true) {
                        if (!loop_init_25) {
                            int _e3350 = i_28;
                            i_28 = (_e3350 + 1);
                        }
                        loop_init_25 = false;
                        int _e3257 = i_28;
                        if ((_e3257 < n_9)) {
                        } else {
                            break;
                        }
                        {
                            int _e3259 = i_28;
                            float u0_ = ((float(_e3259) + _e3213) / float(n_9));
                            int _e3264 = i_28;
                            float u1_1 = (((float(_e3264) + _e3213) + 1.0) / float(n_9));
                            float t_30 = (sa + (((sb_1 - sa) * u0_) * u0_));
                            float dt_3 = ((sb_1 - sa) * ((u1_1 * u1_1) - (u0_ * u0_)));
                            vec3 p_32 = (rd_17 * t_30);
                            vec4 _e3281 = loc_1;
                            vec2 _e3282 = pl_dust(p_32, C_10, a_25, me_4, dme_3, side_4, _e3281);
                            float den_4 = (_e3282.x * smoothstep(2.0, 30.0, t_30));
                            if ((den_4 <= 0.001)) {
                                continue;
                            }
                            float al_3 = (1.0 - exp(((-(den_4) * dt_3) * 0.3)));
                            float h_13 = _e3282.y;
                            vec3 wq_1 = (p_32 + cam_7);
                            float _e3312 = gnoise3_(((wq_1 * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, ((-1.2 * a_25) + 0.5), 0.0)));
                            float lo_6 = ((0.45 + (0.55 * clamp((h_13 / 8.0), 0.0, 1.0))) * (0.55 + (0.7 * _e3312)));
                            vec3 _e3329 = sunc_1;
                            vec3 _e3333 = amb_1;
                            vec3 dc_1 = (vec3(0.62, 0.55, 0.34) * (((_e3329 * 0.75) * lo_6) + (_e3333 * 0.6)));
                            vec3 _e3338 = acc_2;
                            float _e3339 = tr_2;
                            acc_2 = (_e3338 + ((_e3339 * al_3) * dc_1));
                            float _e3343 = tr_2;
                            tr_2 = (_e3343 * (1.0 - al_3));
                            float _e3347 = tr_2;
                            if ((_e3347 < 0.02)) {
                                break;
                            }
                        }
                    }
                }
            }
            if (false) {
                vec3 _e3357 = col_2;
                vec3 _e3358 = col_2;
                float _e3359 = tr_2;
                vec3 _e3361 = acc_2;
                col_2 = mix(_e3357, ((_e3358 * _e3359) + _e3361), (_e44 * fade_1));
            } else {
                float kf = (_e44 * fade_1);
                vec4 _e3366 = hc;
                float _e3370 = tr_2;
                vec3 _e3374 = acc_2;
                float _e3378 = hc.w;
                float _e3381 = tr_2;
                hc = vec4(((_e3366.xyz * ((1.0 - kf) + (kf * _e3370))) + (_e3374 * kf)), (_e3378 * ((1.0 - kf) + (kf * _e3381))));
            }
        }
    }
    if (false) {
        if ((a_25 > 0.0)) {
            local_141 = (a_25 < 16.0);
        } else {
            local_141 = false;
        }
        bool _e3396 = local_141;
        if (_e3396) {
            float _e3400 = pl_w(8u);
            local_142 = (_e3400 > 0.5);
        } else {
            local_142 = false;
        }
        bool _e3404 = local_142;
        if (_e3404) {
            low = (min(C_10.y, me_4.y) - 4.0);
            float _e3412 = pl_w(PL_HF);
            if ((_e3412 > 1.0)) {
                float _e3415 = low;
                float _e3418 = pl_w(2050u);
                low = min(_e3415, ((C_10.y + _e3418) - 4.0));
            }
            float _e3426 = _group_0_binding_4_fs.resolution.y;
            float _e3430 = _group_0_binding_4_fs.view_params.w;
            float fpx = (_e3426 / (2.0 * tan((_e3430 * 0.5))));
            float wpx = (1.0 / fpx);
            float eka_1 = exp((-0.06 * a_25));
            vec2 pxy = ((floor(in_3.position.xy) * 2.0) + vec2(1.0));
            bool loop_init_26 = true;
            while(true) {
                if (!loop_init_26) {
                    int _e3553 = i_29;
                    i_29 = (_e3553 + 1);
                }
                loop_init_26 = false;
                int _e3452 = i_29;
                if ((_e3452 < PL_DEBRIS)) {
                } else {
                    break;
                }
                {
                    int _e3455 = i_29;
                    PlChunk _e3456 = pl_chunk(_e3455, a_25, eka_1, C_10);
                    if (!((_e3456.live <= 0.0))) {
                        float _e3465 = low;
                        local_143 = (_e3456.p.y < _e3465);
                    } else {
                        local_143 = true;
                    }
                    bool _e3468 = local_143;
                    if (_e3468) {
                        continue;
                    }
                    float dist_2 = length(_e3456.p);
                    float off_7 = length((_e3456.p - (rd_17 * dot(_e3456.p, rd_17))));
                    if (!((dist_2 < 1.0))) {
                        local_144 = (off_7 > ((((_e3456.s * 4.5) + (length(_e3456.v) * 0.8)) + 1.5) + ((9.0 * dist_2) * wpx)));
                    } else {
                        local_144 = true;
                    }
                    bool _e3498 = local_144;
                    if (_e3498) {
                        continue;
                    }
                    vec3 _e3500 = project_rel(_e3456.p);
                    if ((_e3500.z < 0.0)) {
                        continue;
                    }
                    float rad_2 = max(((_e3456.s * fpx) / dist_2), 0.55);
                    float reach_1 = ((smoothstep(0.45, 0.8, _e3456.s) > 0.0) ? (((rad_2 * 3.0) + (((length(_e3456.v) * 0.6) * fpx) / dist_2)) + 4.0) : (((rad_2 * 1.4) + (((length(_e3456.v) * 0.03) * fpx) / dist_2)) + 2.0));
                    vec4 _e3541 = _group_0_binding_4_fs.resolution;
                    if ((length((pxy - (_e3500.xy * _e3541.xy))) > (reach_1 + 3.0))) {
                        continue;
                    }
                    float _e3549 = pl_chunk_up(_e3456, C_10, me_4, dme_3);
                    if ((_e3549 > 0.0)) {
                        near = 1.0;
                        break;
                    }
                }
            }
        }
        vec4 _e3556 = hc;
        float _e3559 = col_t;
        float _e3562 = near;
        return PlOut(_e3556, vec4(min(scene_len_4, 60000.0), min(_e3559, 60000.0), _e3562, 0.0));
    }
    if (true) {
        local_145 = (up_e.y > 0.0);
    } else {
        local_145 = true;
    }
    bool _e3573 = local_145;
    if (_e3573) {
        local_146 = (a_25 > 0.0);
    } else {
        local_146 = false;
    }
    bool _e3579 = local_146;
    if (_e3579) {
        local_147 = (a_25 < 16.0);
    } else {
        local_147 = false;
    }
    bool _e3585 = local_147;
    if (_e3585) {
        float _e3589 = pl_w(8u);
        local_148 = (_e3589 > 0.5);
    } else {
        local_148 = false;
    }
    bool _e3593 = local_148;
    if (_e3593) {
        float _e3597 = _group_0_binding_4_fs.resolution.y;
        float _e3601 = _group_0_binding_4_fs.view_params.w;
        float fpx_1 = (_e3597 / (2.0 * tan((_e3601 * 0.5))));
        vec2 pxy_1 = in_3.position.xy;
        float _e3610 = col_t;
        float lim = min(scene_len_4, _e3610);
        low_1 = (min(C_10.y, me_4.y) - 4.0);
        float _e3623 = pl_w(PL_HF);
        if ((_e3623 > 1.0)) {
            float _e3626 = low_1;
            float _e3629 = pl_w(2050u);
            low_1 = min(_e3626, ((C_10.y + _e3629) - 4.0));
        }
        float wpx_1 = (1.0 / fpx_1);
        float eka_2 = exp((-0.06 * a_25));
        bool loop_init_27 = true;
        while(true) {
            if (!loop_init_27) {
                int _e3896 = i_30;
                i_30 = (_e3896 + 1);
            }
            loop_init_27 = false;
            int _e3641 = i_30;
            if ((_e3641 < PL_DEBRIS)) {
            } else {
                break;
            }
            {
                int _e3644 = i_30;
                PlChunk _e3645 = pl_chunk(_e3644, a_25, eka_2, C_10);
                ch_1 = _e3645;
                float _e3648 = ch_1.live;
                if (!((_e3648 <= 0.0))) {
                    float _e3656 = ch_1.p.y;
                    float _e3657 = low_1;
                    local_149 = (_e3656 < _e3657);
                } else {
                    local_149 = true;
                }
                bool _e3660 = local_149;
                if (_e3660) {
                    continue;
                }
                vec3 _e3662 = ch_1.p;
                float dist_3 = length(_e3662);
                if (!((dist_3 > lim))) {
                    local_150 = (dist_3 < 1.0);
                } else {
                    local_150 = true;
                }
                bool _e3671 = local_150;
                if (_e3671) {
                    continue;
                }
                vec3 _e3673 = ch_1.p;
                vec3 _e3675 = ch_1.p;
                float off_8 = length((_e3673 - (rd_17 * dot(_e3675, rd_17))));
                float _e3681 = ch_1.s;
                vec3 _e3685 = ch_1.v;
                float reach_w = ((((_e3681 * 4.5) + (length(_e3685) * 0.8)) + 1.5) + ((6.0 * dist_3) * wpx_1));
                if ((off_8 > reach_w)) {
                    continue;
                }
                PlChunk _e3698 = ch_1;
                float _e3699 = pl_chunk_up(_e3698, C_10, me_4, dme_3);
                ch_1.live = _e3699;
                float _e3701 = ch_1.live;
                if ((_e3701 <= 0.0)) {
                    continue;
                }
                vec3 _e3705 = ch_1.p;
                vec3 _e3706 = project_rel(_e3705);
                if ((_e3706.z < 0.0)) {
                    continue;
                }
                vec4 _e3713 = _group_0_binding_4_fs.resolution;
                vec2 q0_ = (_e3706.xy * _e3713.xy);
                float _e3717 = ch_1.s;
                float rad_3 = max(((_e3717 * fpx_1) / dist_3), 0.55);
                float _e3723 = ch_1.s;
                float bigc = smoothstep(0.45, 0.8, _e3723);
                vec3 _e3730 = ch_1.v;
                vec3 _e3742 = ch_1.v;
                float reach_2 = ((bigc > 0.0) ? (((rad_3 * 3.0) + (((length(_e3742) * 0.6) * fpx_1) / dist_3)) + 4.0) : (((rad_3 * 1.4) + (((length(_e3730) * 0.03) * fpx_1) / dist_3)) + 2.0));
                if ((length((pxy_1 - q0_)) > reach_2)) {
                    continue;
                }
                vec3 _e3758 = ch_1.p;
                vec3 _e3760 = ch_1.v;
                vec3 _e3764 = project_rel((_e3758 - (_e3760 * 0.03)));
                vec4 _e3768 = _group_0_binding_4_fs.resolution;
                vec2 q1_3 = (_e3764.xy * _e3768.xy);
                vec2 ab_7 = (q1_3 - q0_);
                float w_15 = clamp((dot((pxy_1 - q0_), ab_7) / max(dot(ab_7, ab_7), 0.0001)), 0.0, 1.0);
                float e_15 = length((pxy_1 - (q0_ + (ab_7 * w_15))));
                int _e3785 = i_30;
                float _e3791 = pl_w(((PL_DB + (PL_DW * uint(_e3785))) + 8u));
                float spin = (a_25 * _e3791);
                float th_3 = atan((pxy_1.y - q0_.y), (pxy_1.x - q0_.x));
                int _e3802 = i_30;
                float lump_1 = ((1.0 + (0.28 * sin((((th_3 * 3.0) + float(_e3802)) + spin)))) + (0.12 * sin(((th_3 * 5.0) - (spin * 1.3)))));
                float _e3826 = ch_1.live;
                float c_36 = ((clamp((((rad_3 * lump_1) + 0.5) - e_15), 0.0, 1.0) * _e3826) * clamp((rad_3 / max((length(ab_7) * 0.5), rad_3)), 0.0, 1.0));
                float _e3835 = cov;
                cov = max(_e3835, c_36);
                if ((bigc > 0.0)) {
                    vec3 _e3840 = ch_1.p;
                    vec3 _e3842 = ch_1.v;
                    vec3 _e3851 = project_rel(((_e3840 - (_e3842 * 0.6)) + vec3(0.0, 1.2, 0.0)));
                    vec4 _e3855 = _group_0_binding_4_fs.resolution;
                    vec2 q2_2 = (_e3851.xy * _e3855.xy);
                    vec2 tb_4 = (q2_2 - q0_);
                    float u_26 = clamp((dot((pxy_1 - q0_), tb_4) / max(dot(tb_4, tb_4), 0.0001)), 0.0, 1.0);
                    float wd = ((rad_3 * (0.6 + (1.6 * u_26))) + 0.5);
                    float et_1 = length((pxy_1 - (q0_ + (tb_4 * u_26))));
                    float _e3877 = smk;
                    float _e3889 = ch_1.live;
                    smk = max(_e3877, (((((clamp((1.0 - (et_1 / wd)), 0.0, 1.0) * (1.0 - u_26)) * 0.45) * bigc) * _e3889) * step(0.5, _e3851.z)));
                }
            }
        }
        vec3 _e3903 = amb_1;
        vec3 _e3906 = sunc_1;
        vec3 dirt = (vec3(0.035, 0.03, 0.026) * ((_e3903 * 1.5) + (_e3906 * 0.3)));
        vec3 _e3915 = amb_1;
        vec3 _e3918 = sunc_1;
        vec3 smoke = (vec3(0.28, 0.29, 0.31) * ((_e3915 * 0.8) + (_e3918 * 0.25)));
        vec3 _e3923 = col_2;
        float _e3924 = smk;
        col_2 = mix(_e3923, smoke, ((_e3924 * _e44) * fade_1));
        vec3 _e3928 = col_2;
        float _e3929 = cov;
        col_2 = mix(_e3928, dirt, ((_e3929 * _e44) * fade_1));
    }
    if ((a_25 > 0.0)) {
        local_151 = (a_25 < 30.0);
    } else {
        local_151 = false;
    }
    bool _e3940 = local_151;
    if (_e3940) {
        float rc_2 = length(C_10.xz);
        float tau_13 = (a_25 - (rc_2 / PL_V));
        if ((tau_13 > -0.1)) {
            local_152 = (rc_2 > 50.0);
        } else {
            local_152 = false;
        }
        bool _e3953 = local_152;
        if (_e3953) {
            float _e3956 = pl_gref(rc_2, me_4, C_10, dme_3);
            vec2 _e3957 = pl_land(-(C_10.xz), _e3956);
            float hc_1 = (-(C_10.y) - _e3957.x);
            float E = (((((((smoothstep(-0.08, 0.05, tau_13) * ((0.6 * exp((-(tau_13) / 0.8))) + (0.4 * exp((-(tau_13) / 3.5))))) * smoothstep(40.0, 8.0, hc_1)) * smoothstep(2600.0, 900.0, rc_2)) * smoothstep(50.0, 110.0, rc_2)) * (1.0 - (0.55 * _e3957.y))) * fade_1) * _e44);
            if ((E > 0.002)) {
                vec3 _e4005 = sunc_1;
                vec3 _e4008 = amb_1;
                vec3 dust_c = (vec3(0.5, 0.46, 0.4) * ((_e4005 * 0.55) + (_e4008 * 0.8)));
                vec3 _e4013 = col_2;
                float lum = dot(_e4013, vec3(0.2126, 0.7152, 0.0722));
                vec3 _e4019 = col_2;
                col_2 = mix(_e4019, mix(vec3(lum), dust_c, 0.5), (0.22 * E));
                vec3 _e4026 = col_2;
                col_2 = (_e4026 * mix(vec3(1.0), vec3(1.03, 0.99, 0.93), E));
                vec2 pxy_2 = in_3.position.xy;
                vec4 _e4039 = _group_0_binding_4_fs.resolution;
                vec2 res_4 = _e4039.xy;
                float _e4048 = gnoise3_(vec3((pxy_2 / vec2((0.15 * res_4.y))), 3.1));
                float _e4058 = gnoise3_(vec3((pxy_2 / vec2((0.07 * res_4.y))), 7.7));
                float film = ((_e4048 * 0.8) + (_e4058 * 0.2));
                vec3 _e4062 = col_2;
                col_2 = mix(_e4062, dust_c, ((0.12 * E) * smoothstep(0.35, 0.95, film)));
            }
            float vis_5 = ((((smoothstep(40.0, 8.0, hc_1) * smoothstep(2600.0, 900.0, rc_2)) * smoothstep(60.0, 140.0, rc_2)) * (1.0 - (0.5 * _e3957.y))) * _e44);
            if ((vis_5 > 0.0)) {
                local_153 = (tau_13 > 0.2);
            } else {
                local_153 = false;
            }
            bool _e4095 = local_153;
            if (_e4095) {
                vec2 pxy_3 = in_3.position.xy;
                vec4 _e4100 = _group_0_binding_4_fs.resolution;
                vec2 res_5 = _e4100.xy;
                bool loop_init_28 = true;
                while(true) {
                    if (!loop_init_28) {
                        uint _e4352 = i_31;
                        i_31 = (_e4352 + 1u);
                    }
                    loop_init_28 = false;
                    uint _e4108 = i_31;
                    if ((_e4108 < 14u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e4111 = i_31;
                        float _e4113 = mh(_e4111, seed_20, 976u);
                        float t0_4 = (0.25 + (1.4 * _e4113));
                        float age_3 = (tau_13 - t0_4);
                        if ((age_3 <= 0.0)) {
                            continue;
                        }
                        uint _e4121 = i_31;
                        float _e4123 = mh(_e4121, seed_20, 977u);
                        uint _e4128 = i_31;
                        float _e4130 = mh(_e4128, seed_20, 978u);
                        vec2 c_37 = (vec2((0.03 + (0.94 * _e4123)), (0.02 + (0.4 * pow(_e4130, 1.3)))) * res_5);
                        uint _e4139 = i_31;
                        float _e4141 = mh(_e4139, seed_20, 979u);
                        float r_19 = ((0.011 + (0.026 * pow(_e4141, 0.8))) * res_5.y);
                        vec2 d0_1 = (pxy_3 - c_37);
                        if ((dot(d0_1, d0_1) > ((16.0 * r_19) * r_19))) {
                            continue;
                        }
                        uint _e4159 = i_31;
                        float _e4161 = mh(_e4159, seed_20, 980u);
                        float life = (smoothstep(0.0, 0.08, age_3) * (1.0 - smoothstep(6.0, 16.0, (age_3 + (4.0 * _e4161)))));
                        j_4 = 0u;
                        bool loop_init_29 = true;
                        while(true) {
                            if (!loop_init_29) {
                                uint _e4349 = j_4;
                                j_4 = (_e4349 + 1u);
                            }
                            loop_init_29 = false;
                            uint _e4173 = j_4;
                            if ((_e4173 < 4u)) {
                            } else {
                                break;
                            }
                            {
                                uint _e4176 = i_31;
                                uint _e4179 = j_4;
                                float _e4182 = mh(((_e4176 * 7u) + _e4179), seed_20, 992u);
                                uint _e4183 = j_4;
                                if ((_e4183 > 0u)) {
                                    local_154 = (_e4182 > 0.3);
                                } else {
                                    local_154 = false;
                                }
                                bool _e4191 = local_154;
                                if (_e4191) {
                                    continue;
                                }
                                uint _e4192 = i_31;
                                uint _e4195 = j_4;
                                uint k2_3 = ((_e4192 * 7u) + _e4195);
                                float _e4198 = mh(k2_3, seed_20, 993u);
                                uint _e4204 = j_4;
                                float rj_1 = ((_e4204 == 0u) ? r_19 : (r_19 * (0.22 + (0.3 * _e4198))));
                                float _e4210 = mh(k2_3, seed_20, 994u);
                                float ang_6 = (TAU * _e4210);
                                float _e4217 = mh(k2_3, seed_20, 995u);
                                uint _e4224 = j_4;
                                vec2 cj = ((_e4224 == 0u) ? c_37 : (c_37 + ((vec2(cos(ang_6), sin(ang_6)) * r_19) * (1.4 + (0.9 * _e4217)))));
                                vec2 dj = (pxy_3 - cj);
                                float _e4231 = mh(k2_3, seed_20, 996u);
                                float rot_1 = (TAU * _e4231);
                                float cr_3 = cos(rot_1);
                                float sr_1 = sin(rot_1);
                                float _e4246 = mh(k2_3, seed_20, 997u);
                                float stretch_1 = (1.0 + ((mix(0.4, 0.06, smoothstep(0.012, 0.03, (rj_1 / res_5.y))) * 2.0) * _e4246));
                                vec2 e_16 = vec2((((dj.x * cr_3) + (dj.y * sr_1)) / stretch_1), ((-(dj.x) * sr_1) + (dj.y * cr_3)));
                                float th_4 = atan(e_16.y, e_16.x);
                                float _e4268 = mh(k2_3, seed_20, 998u);
                                float ph_3 = (TAU * _e4268);
                                float q_28 = ((length(e_16) / rj_1) * ((1.0 + (0.05 * sin(((3.0 * th_4) + ph_3)))) + (0.035 * sin(((5.0 * th_4) - (2.0 * ph_3))))));
                                if ((q_28 >= 1.4)) {
                                    continue;
                                }
                                float body = (1.0 - smoothstep(0.3, 1.38, q_28));
                                float ring_1 = (body * mix(0.9, 1.15, smoothstep(0.1, 0.8, q_28)));
                                float _e4312 = gnoise3_(vec3((e_16 / vec2((0.8 * rj_1))), float((k2_3 % 97u))));
                                float mott = (0.94 + (0.12 * _e4312));
                                float _e4318 = mh(k2_3, seed_20, 999u);
                                uint _e4325 = j_4;
                                float op = ((0.14 + (0.34 * pow(_e4318, 0.7))) * ((_e4325 == 0u) ? 1.0 : 0.85));
                                float _e4332 = keep;
                                keep = (_e4332 * (1.0 - (((ring_1 * mott) * op) * life)));
                                float _e4339 = shine;
                                shine = (_e4339 + (((body * smoothstep(0.3, -0.9, (dj.y / rj_1))) * op) * life));
                            }
                        }
                    }
                }
                vec3 _e4355 = col_2;
                float _e4356 = keep;
                vec3 _e4365 = sunc_1;
                vec3 _e4368 = amb_1;
                float _e4375 = shine;
                col_2 = ((_e4355 * mix(1.0, _e4356, (vis_5 * fade_1))) + (((((vec3(0.42, 0.38, 0.33) * ((_e4365 * 0.45) + (_e4368 * 0.9))) * 0.4) * min(_e4375, 1.0)) * vis_5) * fade_1));
            }
        }
    }
    bool _e4382 = ss_have();
    if (_e4382) {
        local_155 = (sp_1 > 0.0);
    } else {
        local_155 = false;
    }
    bool _e4388 = local_155;
    if (_e4388) {
        vec3 _e4391 = project_rel((_e508 * 5000.0));
        if ((_e4391.z > 0.0)) {
            local_156 = all(greaterThan(_e4391.xy, vec2(-0.2)));
        } else {
            local_156 = false;
        }
        bool _e4403 = local_156;
        if (_e4403) {
            local_157 = all(lessThan(_e4391.xy, vec2(1.2)));
        } else {
            local_157 = false;
        }
        bool _e4412 = local_157;
        if (_e4412) {
            float _e4419 = depth_at(clamp(_e4391.xy, vec2(0.001), vec2(0.999)));
            bool _e4420 = is_sky(_e4419);
            float seen_1 = (_e4420 ? 1.0 : 0.0);
            vec4 _e4426 = _group_0_binding_4_fs.resolution;
            vec2 res_6 = _e4426.xy;
            vec2 _e4428 = uv_4;
            vec2 dpx = ((_e4428 - _e4391.xy) * res_6);
            float _e4432 = ss_beat(_e7);
            float amt = (((sp_1 * seen_1) * (0.22 + (0.85 * _e4432))) * (1.0 + (_e503 / 6.0)));
            float streak_1 = (exp((-(abs(dpx.y)) / (0.005 * res_6.y))) * exp((-(abs(dpx.x)) / (0.45 * res_6.x))));
            float glare_1 = exp((-(length(dpx)) / (0.09 * res_6.y)));
            vec3 _e4468 = col_2;
            col_2 = (_e4468 + ((((vec3(1.3, 0.62, 0.58) * streak_1) * 0.55) + ((vec3(1.4, 0.8, 0.5) * glare_1) * 0.25)) * amt));
        }
    }
    float _e4487 = bend.z;
    if ((_e4487 != 0.0)) {
        float _e4491 = bend.w;
        bool _e4492 = ss_soft();
        float ow = (_e4491 * (_e4492 ? 0.5 : 1.0));
        vec3 _e4497 = col_2;
        float _e4499 = bend.z;
        col_2 = (((_e4497 * (1.0 + (0.14 * _e4499))) * (vec3(1.0) + (vec3(0.18, 0.02, -0.2) * ow))) + (vec3(0.13, 0.1196, 0.11439999) * smoothstep(0.25, 0.42, ow)));
    }
    vec4 _e4525 = bend;
    vec4 _e4530 = ss_hud((in_3.position.xy + (0.7 * _e4525.xy)), _e7);
    vec3 _e4531 = col_2;
    col_2 = ((_e4531 * (1.0 - _e4530.w)) + _e4530.xyz);
    bool _e4538 = ss_have();
    if (_e4538) {
        local_158 = (_e7 >= SS_PEEL);
    } else {
        local_158 = false;
    }
    bool _e4544 = local_158;
    if (_e4544) {
        local_159 = (_e7 < 10.47);
    } else {
        local_159 = false;
    }
    bool _e4550 = local_159;
    if (_e4550) {
        SsFly _e4551 = ss_fly(_e7, C_10);
        float x_17 = (1.0 - smoothstep(SS_CONV, 10.47, _e7));
        vec4 _e4559 = ss_fly_draw(in_3.position.xy, _e7, _e4551);
        vec4 st_3 = (_e4559 * x_17);
        vec3 _e4561 = col_2;
        col_2 = ((_e4561 * (1.0 - st_3.w)) + st_3.xyz);
        gf.O = _e4551.O;
        gf.R = _e4551.R;
        vec3 _e4573 = col_2;
        SsFrame _e4574 = gf;
        vec3 _e4576 = ss_glow(_e4574, rd_17, 1000000000.0, _e7);
        col_2 = (_e4573 + (((_e4576 * _e4551.e) * x_17) * _e44));
    }
    vec3 _e4582 = col_2;
    vec3 _e4586 = linear_to_srgb(max(_e4582, vec3(0.0)));
    float _e4587 = capture();
    if ((_e4587 > 2.5)) {
        vec2 sp_2 = floor(in_3.position.xy);
        float chk = fract(((sp_2.x + sp_2.y) * 0.5));
        float ycc_y = ((_e4586.y * 0.5) + ((_e4586.x + _e4586.z) * 0.25));
        float ycc_co = (_e4586.x - _e4586.z);
        float ycc_cg = (_e4586.y - ((_e4586.x + _e4586.z) * 0.5));
        return PlOut(vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0), vec4(0.0));
    }
    return PlOut(vec4(_e4586, 1.0), vec4(0.0));
}

vec4 half_px_picture(ivec2 q_12) {
    vec4 _e13 = texelFetch(_group_0_binding_6_fs, ivec2(q_12.x, ((int(uvec2(textureSize(_group_0_binding_6_fs, 0).xy).y) - 1) - q_12.y)), 0);
    return _e13;
}

vec4 half_px_extra(ivec2 q_13) {
    vec4 _e13 = texelFetch(_group_0_binding_7_fs, ivec2(q_13.x, ((int(uvec2(textureSize(_group_0_binding_7_fs, 0).xy).y) - 1) - q_13.y)), 0);
    return _e13;
}

PlOut pl_up(vec2 pos, float len_1) {
    vec4 acc_3 = vec4(0.0);
    float sw = 0.0;
    float best_w = -1.0;
    float best_t = 1000000000.0;
    float near_dz = 1000000000.0;
    vec4 near_c = vec4(0.0, 0.0, 0.0, 1.0);
    float near_t = 1000000000.0;
    float debris = 0.0;
    int k_16 = 0;
    int k_17 = 0;
    ivec2 hs_1 = ivec2(uvec2(textureSize(_group_0_binding_6_fs, 0).xy));
    vec2 h_14 = ((floor(pos) * 0.5) - vec2(0.25));
    ivec2 i0_1 = ivec2(floor(h_14));
    vec2 f_28 = (h_14 - floor(h_14));
    float lp_1 = min(len_1, 60000.0);
    bool loop_init_30 = true;
    while(true) {
        if (!loop_init_30) {
            int _e101 = k_16;
            k_16 = (_e101 + 1);
        }
        loop_init_30 = false;
        int _e40 = k_16;
        if ((_e40 < 4)) {
        } else {
            break;
        }
        {
            int _e43 = k_16;
            int _e46 = k_16;
            ivec2 o_12 = ivec2((_e43 & 1), (_e46 >> 1u));
            ivec2 q_29 = min(max((i0_1 + o_12), ivec2(0)), (hs_1 - ivec2(1)));
            vec4 _e57 = half_px_picture(q_29);
            vec4 _e58 = half_px_extra(q_29);
            float bw = (((o_12.x == 1) ? f_28.x : (1.0 - f_28.x)) * ((o_12.y == 1) ? f_28.y : (1.0 - f_28.y)));
            float dz = (abs((_e58.x - lp_1)) / max(lp_1, 1.0));
            float _e82 = debris;
            debris = max(_e82, _e58.z);
            float w_16 = (bw * exp((-(dz) * 24.0)));
            vec4 _e90 = acc_3;
            acc_3 = (_e90 + (_e57 * w_16));
            float _e93 = sw;
            sw = (_e93 + w_16);
            float _e95 = best_w;
            if ((w_16 > _e95)) {
                best_w = w_16;
                best_t = _e58.y;
            }
            float _e98 = near_dz;
            if ((dz < _e98)) {
                near_dz = dz;
                near_c = _e57;
                near_t = _e58.y;
            }
        }
    }
    float _e104 = sw;
    if ((_e104 < 0.001)) {
        bool loop_init_31 = true;
        while(true) {
            if (!loop_init_31) {
                int _e141 = k_17;
                k_17 = (_e141 + 1);
            }
            loop_init_31 = false;
            int _e109 = k_17;
            if ((_e109 < 16)) {
            } else {
                break;
            }
            {
                int _e112 = k_17;
                int _e117 = k_17;
                ivec2 q_30 = min(max((i0_1 + ivec2(((_e112 & 3) - 1), ((_e117 >> 2u) - 1))), ivec2(0)), (hs_1 - ivec2(1)));
                vec4 _e130 = half_px_extra(q_30);
                float dz_1 = (abs((_e130.x - lp_1)) / max(lp_1, 1.0));
                float _e137 = near_dz;
                if ((dz_1 < _e137)) {
                    near_dz = dz_1;
                    vec4 _e139 = half_px_picture(q_30);
                    near_c = _e139;
                    near_t = _e130.y;
                }
            }
        }
        vec4 _e144 = near_c;
        float _e145 = near_t;
        float _e146 = debris;
        return PlOut(_e144, vec4(_e145, _e146, 0.0, 0.0));
    }
    vec4 _e151 = acc_3;
    float _e152 = sw;
    float _e155 = best_t;
    float _e156 = debris;
    return PlOut((_e151 / vec4(_e152)), vec4(_e155, _e156, 0.0, 0.0));
}

void main() {
    StageIn in_2 = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    float _e4 = depth_at(in_2.uv);
    vec3 _e6 = world_offset(in_2.uv, _e4);
    bool _e8 = is_sky(_e4);
    float len_3 = (!(_e8) ? length(_e6) : 1000000000.0);
    PlOut _e14 = pl_up(in_2.position.xy, len_3);
    PlOut _e28 = sixstars(in_2, 2u, _e14.c, vec2(((_e14.e.x >= 60000.0) ? 1000000000.0 : _e14.e.x), _e14.e.y));
    _fs2p_location0 = _e28.c;
    return;
}

