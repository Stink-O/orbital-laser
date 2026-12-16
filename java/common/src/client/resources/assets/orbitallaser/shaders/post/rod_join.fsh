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
struct PlChunk {
    vec3 p;
    vec3 v;
    float s;
    float live;
};
struct PlCol {
    float a;
    vec3 C;
    float hc;
    float Rt;
    float rt;
    float st;
    vec3 sr;
    vec3 ring;
    vec3 surge;
    vec3 lo;
    vec3 hi;
};
struct PlOut {
    vec4 c;
    vec4 e;
};
struct RdHit {
    float t;
    float cov;
    vec3 q;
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
const float PL_SEEN = 1.0;
const float PL_HIT = 7.0;
const float PL_BURST = 0.0;
const float PL_LEN = 60.0;
const float PL_FADE = 8.0;
const float PL_SOFT0_ = 5.0;
const float PL_SOFT1_ = 10.0;
const float PL_CHURN = 7.0;
const float PL_V = 343.0;
const uint PL_P = 16u;
const uint PL_HF = 1024u;
const int PL_DEBRIS = 256;
const uint PL_DB = 10496u;
const uint PL_DW = 10u;
const float PL_DM = 26.0;
const float PL_S = 0.85;
const float RD_R = 6.3;
const float RD_L = 171.0;
const float RD_NOSE = 16.0;
const float RD_DOWN = 40.0;
const float RD_TOP_END = 80.0;
const float RD_LET_GO = 1.8;
const float RD_SINK = 0.12;
const float RD_FLOOR = -50.0;
const float RD_RIP_V = 190.0;
const float RD_RIP_L = 19.0;
const float RD_JV = 190.0;
const float RD_JG = 60.0;
const vec3 RD_GOLD = vec3(1.0, 0.8, 0.5);
const vec3 RD_WGOLD = vec3(1.0, 0.88, 0.64);
const int RD_IF_STYLE = 1;
const float RD_IF_CATCH = 0.35;
const float RD_IF_JUMP = 0.08;
const float RD_IF_END = 1.6;
const vec3 RD_IF_ROD = vec3(0.05, 0.045, 0.05);

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

vec2 pl_px = vec2(0.0);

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
    float n_3 = _group_0_binding_4_fs.view_params.x;
    float f_9 = _group_0_binding_4_fs.view_params.y;
    return ((n_3 * f_9) / ((depth_1 * (f_9 - n_3)) + n_3));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_27 = (_e16 * ndc);
    return (p_27.xyz / vec3(p_27.w));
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
    vec3 lo_3 = (c_1 / vec3(12.92));
    vec3 hi_3 = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi_3, lo_3, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_4 = (c_2 * 12.92);
    vec3 hi_4 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_4, lo_4, lessThanEqual(c_2, vec3(0.0031308)));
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
    int i_26 = int((_e5 + 0.5));
    if ((i_26 <= 0)) {
        return c_3;
    }
    switch(i_26) {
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
    vec2 i_27 = floor(p_2);
    vec2 f_10 = fract(p_2);
    vec2 u_7 = ((f_10 * f_10) * (vec2(3.0) - (2.0 * f_10)));
    float _e10 = hash21_(i_27);
    float _e15 = hash21_((i_27 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_27 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_27 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_7.x), mix(_e20, _e25, u_7.x), u_7.y);
}

float fbm(vec2 p_3) {
    vec2 o_6 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_6);
    vec2 q2_ = ((q1_ * 2.03) + o_6);
    vec2 q3_ = ((q2_ * 2.03) + o_6);
    vec2 q4_ = ((q3_ * 2.03) + o_6);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_28 = floor(p_4);
    vec3 f_11 = fract(p_4);
    vec3 u_8 = ((f_11 * f_11) * (vec3(3.0) - (2.0 * f_11)));
    float _e10 = hash31_(i_28);
    float _e16 = hash31_((i_28 + vec3(1.0, 0.0, 0.0)));
    float a_18 = mix(_e10, _e16, u_8.x);
    float _e24 = hash31_((i_28 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_28 + vec3(1.0, 1.0, 0.0)));
    float b_10 = mix(_e24, _e30, u_8.x);
    float _e38 = hash31_((i_28 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_28 + vec3(1.0, 0.0, 1.0)));
    float c_23 = mix(_e38, _e44, u_8.x);
    float _e52 = hash31_((i_28 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_28 + vec3(1.0, 1.0, 1.0)));
    float d_10 = mix(_e52, _e58, u_8.x);
    return mix(mix(a_18, b_10, u_8.y), mix(c_23, d_10, u_8.y), u_8.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_17 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_7 = ((q_17 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_17);
    float _e22 = vnoise3_(r_7);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_6 = ((x * 747796405u) + 2891336453u);
    uint w_5 = (((s_6 >> ((s_6 >> 28u) + 4u)) ^ s_6) * 277803737u);
    return ((w_5 >> 22u) ^ w_5);
}

float fh21_(vec2 p_6) {
    uvec2 q_18 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_18.y);
    uint _e8 = pcg((q_18.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_19 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_19.z);
    uint _e9 = pcg((q_19.y ^ _e7));
    uint _e11 = pcg((q_19.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_29 = floor(p_8);
    vec2 f_12 = fract(p_8);
    vec2 u_9 = ((f_12 * f_12) * (vec2(3.0) - (2.0 * f_12)));
    float _e10 = fh21_(i_29);
    float _e15 = fh21_((i_29 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_29 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_29 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_9.x), mix(_e22, _e27, u_9.x), u_9.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_30 = floor(p_10);
    vec3 f_13 = fract(p_10);
    vec3 u_10 = ((f_13 * f_13) * (vec3(3.0) - (2.0 * f_13)));
    float _e10 = fh31_(i_30);
    float _e16 = fh31_((i_30 + vec3(1.0, 0.0, 0.0)));
    float a_19 = mix(_e10, _e16, u_10.x);
    float _e24 = fh31_((i_30 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_30 + vec3(1.0, 1.0, 0.0)));
    float b_11 = mix(_e24, _e30, u_10.x);
    float _e38 = fh31_((i_30 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_30 + vec3(1.0, 0.0, 1.0)));
    float c_24 = mix(_e38, _e44, u_10.x);
    float _e52 = fh31_((i_30 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_30 + vec3(1.0, 1.0, 1.0)));
    float d_11 = mix(_e52, _e58, u_10.x);
    return mix(mix(a_19, b_11, u_10.y), mix(c_24, d_11, u_10.y), u_10.z);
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
    float c_25 = cos(_e0);
    float s_7 = sin(_e0);
    return vec4(c_25, s_7, -(s_7), c_25);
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
    float n2_2 = ((_e23 - 0.5) * 2.0);
    float _e36 = vnoise(vec2(((u * 41.0) + (seed * 5.3)), (tq * 2.3)));
    float n3_ = ((_e36 - 0.5) * 2.0);
    return ((((n1_ * amp) + ((n2_2 * amp) * 0.38)) + ((n3_ * amp) * 0.12)) * smoothstep(0.0, 0.1, u));
}

vec3 bolt_line(vec2 p_13, vec2 a_1, vec2 b_1, float seed_1, float tq_1, float wid) {
    vec2 ab = (b_1 - a_1);
    float len_3 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_3));
    vec2 nrm = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_11 = clamp((dot(ap, dir_1) / len_3), 0.0, 1.0);
    float _e23 = bolt_disp(len_3, u_11, seed_1, tq_1);
    float off_1 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_11 * len_3));
    float d_12 = length(vec2(off_1, along));
    float w_6 = (wid * (1.0 - (0.75 * u_11)));
    float core_2 = exp(-(pow((d_12 / w_6), 2.0)));
    float g_2 = (1.0 / (1.0 + pow((d_12 / (w_6 * 3.0)), 2.0)));
    return vec3(core_2, (g_2 * g_2), u_11);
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
    float a_20 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_14 = ((r * cos(a_20)) - (R * 0.5));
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
    vec3 q_20 = (d_2 * 140.0);
    vec3 f_14 = (fract(q_20) - vec3(0.5));
    float _e11 = fh31_((floor(q_20) + vec3(seed_2)));
    float star_1 = ((step(0.975, _e11) * exp((-(dot(f_14, f_14)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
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
    float s_8 = sin(ang_1);
    return (((v_3 * c_27) + (cross(a_3, v_3) * s_8)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_27)));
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
    vec3 tb_1 = ((vec3(1.0) - ro_l) * inv);
    vec3 tlo = min(ta_1, tb_1);
    vec3 thi = max(ta_1, tb_1);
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
    float u_13 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_13);
    float th_1 = (_e31 - (((3.0 + (3.0 * _e37)) * u_13) * u_13));
    float lift_1 = smoothstep(0.0, 0.45, u_13);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th_1), 0.0, sin(th_1)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_13));
    vec3 dp = (H_1 + (((E1_ * cos(th_1)) + (E2_ * sin(th_1))) * _e89));
    c_10 = (mix(gp, dp, lift_1) + vec3(0.0, (sin((lift_1 * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_9);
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
        vec3 tdir = ((E1_ * sin(th_1)) - (E2_ * cos(th_1)));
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
    float tc = dot(H_2, rd_1);
    float b_12 = length((H_2 - (rd_1 * tc)));
    float t0_2 = max((tc - infl), 0.0);
    if ((b_12 < infl)) {
        local_9 = ((tc + infl) > 0.0);
    } else {
        local_9 = false;
    }
    bool _e54 = local_9;
    if (_e54) {
        local_10 = (scene_len > t0_2);
    } else {
        local_10 = false;
    }
    bool _e59 = local_10;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_2) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_2;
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
                    vec3 x_10 = mix(prev, _e155, (s0_ / (s0_ - s1_)));
                    float dr = length(x_10);
                    if ((dr > 2.34)) {
                        local_14 = (dr < DISK_OUT);
                    } else {
                        local_14 = false;
                    }
                    bool _e167 = local_14;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_10, e1_), dot(x_10, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_21 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_21 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_10));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_3 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_3) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_3 * g_3) * g_3), 4.0)) * 1.6));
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
    vec3 i_31 = floor(p_15);
    vec3 f_15 = (p_15 - i_31);
    vec3 u_14 = (((f_15 * f_15) * f_15) * ((f_15 * ((f_15 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_31);
    float n000_ = dot(_e15, f_15);
    vec3 _e22 = grad3_((i_31 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_15 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_31 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_15 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_31 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_15 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_31 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_15 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_31 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_15 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_31 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_15 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_31 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_15 - vec3(1.0, 1.0, 1.0)));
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
    vec2 i_32 = floor(p_17);
    vec2 f_16 = (p_17 - i_32);
    vec2 u_15 = (((f_16 * f_16) * f_16) * ((f_16 * ((f_16 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_32);
    float a_21 = dot(_e15, f_16);
    vec2 _e21 = grad2_((i_32 + vec2(1.0, 0.0)));
    float b_13 = dot(_e21, (f_16 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_32 + vec2(0.0, 1.0)));
    float c_28 = dot(_e31, (f_16 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_32 + vec2(1.0, 1.0)));
    float d_15 = dot(_e41, (f_16 - vec2(1.0, 1.0)));
    return ((mix(mix(a_21, b_13, u_15.x), mix(c_28, d_15, u_15.x), u_15.y) * 0.9) + 0.5);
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
    uint i_33 = uint(fi_4);
    uint s_10 = uint(seed_11);
    float _e5 = mh(i_33, s_10, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_33, s_10, 6u);
        uint c_29 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_29, s_10, 1u);
        float ca_1 = (_e18 * TAU);
        float _e23 = mh(c_29, s_10, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_33, s_10, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_33, s_10, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca_1), sin(ca_1)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_29, s_10, 3u);
        float _e54 = mh(i_33, s_10, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_33, s_10, 1u);
    float a_22 = (_e60 * TAU);
    float _e65 = mh(i_33, s_10, 2u);
    float r_9 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_33, s_10, 3u);
    return vec3((cos(a_22) * r_9), (sin(a_22) * r_9), (2.5 + (9.5 * _e75)));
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
    float t_8 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_8) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_8) - (a_5 + (ab_2 * _e37)))), t_8, _e42);
}

float ms_sweep(float t_1) {
    float s_11 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_11 * s_11) * (3.0 - (2.0 * s_11)));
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
    bool up_2 = (mode == 4);
    float td = (t_2 - MS_LEAVE);
    if ((td > 0.0)) {
        float u_16 = (td / MS_OUT);
        float lead = (((MS_FAR * u_16) * u_16) * u_16);
        float lag_3 = (MS_FAR * pow(u_16, 4.5));
        if (up_2) {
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
        float s_12 = (1.0 + (70.0 * exp((-(ta_2) * 13.0))));
        if (up_2) {
            f.sy = s_12;
        } else {
            f.sx = s_12;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_12 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_17 = clamp((ta_2 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_17), 4.0)));
            float s_13 = max((1.0 - pow((1.0 - u_17), 2.2)), 0.002);
            f.sx = s_13;
            f.sz = s_13;
            f.sy = s_13;
        } else {
            float _e99 = far_1;
            far_1 = (_e99 + (MS_FAR * pow((1.0 - clamp((ta_2 / MS_SNAP), 0.0, 1.0)), 5.0)));
        }
    }
    if (up_2) {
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
    vec2 a_23 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_23.x - MS_HL) + inset), (((a_23.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_23.x + a_23.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_23.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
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
    vec2 pa = (cam_2.xz + (rd_4.xz * ((f_4.y0_ - cam_2.y) / rd_4.y)));
    vec2 pb = (cam_2.xz + (rd_4.xz * (((f_4.y0_ + (MS_TOP * f_4.sy)) - cam_2.y) / rd_4.y)));
    vec2 ab_3 = (pb - pa);
    vec2 _e50 = ms_world(f_4, vec2(0.0));
    float u_18 = clamp((dot((_e50 - pa), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa + (ab_3 * u_18)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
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
    vec2 size_2 = vec2(((_e10 > 0.45) ? 24.0 : 48.0), ((_e10 > 0.75) ? 24.0 : 48.0));
    vec2 c_30 = floor((q_6 / size_2));
    vec2 fr = (q_6 - (c_30 * size_2));
    float e_1 = min(min(fr.x, (size_2.x - fr.x)), min(fr.y, (size_2.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_1)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_30 * vec2(1.0, 1.7)) + (size_2 * 0.37)));
    return vec4(seam, _e59, size_2);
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
    vec2 q_22 = h.q;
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
    float _e78 = fh21_((floor((q_22 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_22.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_22.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_1 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_22, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_22 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_22 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_22 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_22.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_22.x * 0.015), (q_22.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_22 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_22 / _e123.zw))))) {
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
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_22.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_22.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_22.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_26 = (abs(q_22.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_22.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_22 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_22.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_22.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_22.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc = floor((q_22 / vec2(16.0)));
            float _e490 = fh21_((sc + vec2(5.0, 83.0)));
            vec2 dv_1 = (q_22 - ((sc + vec2(0.5)) * 16.0));
            float dd = length(dv_1);
            if ((_e490 > 0.45)) {
                local_29 = (dd < 5.0);
            } else {
                local_29 = false;
            }
            bool _e505 = local_29;
            if (_e505) {
                nl_1 = normalize(vec3((dv_1.x / 5.0), -(sqrt(max((1.0 - ((dd * dd) / 25.0)), 0.05))), (dv_1.y / 5.0)));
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
        float _e579 = ms_tier(q_22, h.kind);
        float edge_1 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_22);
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
        float _e620 = ms_line((abs((fract(((q_22.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_22.x / 120.0) + 0.5)), (floor((q_22.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_22.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_22, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_1));
        if ((h.kind > 0)) {
            float row = floor((q_22.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_22.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_22.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_16 = length((q_22 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_16, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_22.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_17 = length((q_22 - vec2(lx, (sign(q_22.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_22.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_17, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_3 = (q_22 - vec2(70.0, 0.0));
            float re = length(e_3);
            float ae = atan(e_3.y, e_3.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_3 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
            float ribs = smoothstep(0.2, 0.6, (abs((fract(((ae / 1.0471976) * 4.0)) - 0.5)) * 2.0));
            tone = (0.45 + (0.4 * ribs));
            rough = 0.5;
            vec3 hot_3 = mix(vec3(0.15, 1.8, 0.35), vec3(3.5, 5.0, 3.6), core);
            vec3 _e854 = emit;
            emit = (_e854 + (hot_3 * (((1.0 - smoothstep(5.0, (5.0 + fp_2), de)) * (((0.3 * on_1) + (7.0 * core)) + (6.0 * beam))) + (exp((-(de) / 6.0)) * ((0.2 * on_1) + (2.5 * core))))));
            vec3 _e883 = emit;
            emit = (_e883 + ((vec3(4.5, 6.0, 4.5) * (1.0 - smoothstep(9.0, (9.0 + fp_2), re))) * (((0.2 * on_1) + (10.0 * core)) + (10.0 * beam))));
            vec3 _e905 = emit;
            float _e909 = ms_line((re - 18.0), 0.6, fp_2);
            float _e913 = ms_line((re - 42.0), 0.8, fp_2);
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_1));
        } else {
            if ((h.kind == 6)) {
                vec2 hq = (q_22 - vec2(-290.0, 0.0));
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
                    int k_20 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_22 + vec2(1.0, 0.0)), k_20);
                    float _e1017 = ms_tier((q_22 - vec2(1.0, 0.0)), k_20);
                    float _e1023 = ms_tier((q_22 + vec2(0.0, 1.0)), k_20);
                    float _e1028 = ms_tier((q_22 - vec2(0.0, 1.0)), k_20);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_22);
                    } else {
                        vec2 hq_1 = (q_22 - vec2(-290.0, 0.0));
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
                float u_19 = ((h.kind == 5) ? (atan(q_22.y, (q_22.x - MS_EM_X)) * MS_EYE_R) : dot(q_22, vec2(-(_e1076), _e1079)));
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
                emit = (_e1195 + (((green * _e1200) * glow_1) * ((h.kind == 3) ? 1.0 : 0.0)));
                if ((h.kind == 3)) {
                    float _e1217 = n2_.x;
                    local_33 = (_e1217 > 0.8);
                } else {
                    local_33 = false;
                }
                bool _e1221 = local_33;
                if (_e1221) {
                    local_34 = (q_22.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_22.y / 14.0)) - 0.5)) * 14.0);
                    float _e1238 = tone;
                    tone = (_e1238 * mix(1.0, (0.5 + (0.6 * smoothstep(1.0, 3.0, rib))), clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0)));
                    vec3 _e1254 = emit;
                    float _e1260 = ms_line(abs((h.h - 75.0)), 1.2, fp_2);
                    emit = (_e1254 + (((green * _e1260) * (0.4 + glow_1)) * 1.5));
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
                    float zc = ((floor((q_22.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_18 = length(vec2((q_22.y - zc), (h.h - vc)));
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
    vec3 n_4 = normalize((((vec3(f_5.ax.x, 0.0, f_5.ax.y) * _e1357) + vec3(0.0, _e1360, 0.0)) + (vec3(f_5.sd.x, 0.0, f_5.sd.y) * _e1372)));
    vec3 r_12 = reflect(rd_5, n_4);
    float cosv = max(dot(-(rd_5), n_4), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_12, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_12, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_4, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_4, sun_1), 0.0)));
    vec3 lf = (X - focus);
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
            float ang_5 = (length((pc_1 - (rd_6 * tp))) / tp);
            float born = pow((1.0 - f_7.sx), 1.5);
            vec3 _e66 = add;
            add = (_e66 + ((((vec3(4.0, 6.0, 4.0) * exp(-(pow((ang_5 / 0.0025), 2.0)))) + ((vec3(0.4, 1.6, 0.5) * exp((-(ang_5) / 0.012))) * 0.5)) * born) * k_7));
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
        bool up_3 = (mode_1 == 4);
        float head = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_3 ? 0.0 : head), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_3 ? 0.0 : (head - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_3 ? ((MS_TOP - head) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_3 ? 30000.0 : 0.0)), _e130.y) - cam_4));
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
                float a_24 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_24) * 30.0)), (sin(a_24) * 30.0)));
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
        float tc_1 = dot(focus_1, rdb);
        if ((tc_1 > 0.0)) {
            float dc = length((focus_1 - (rdb * tc_1)));
            float R_1 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
            if (!(sky_2)) {
                local_58 = (tc_1 > scene_len_2);
            } else {
                local_58 = false;
            }
            bool _e152 = local_58;
            if (!(_e152)) {
                local_59 = (tc_1 > (ship_t + 2.0));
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
    uint b_14 = (PL_P + (3u * uint(min(max(i_13, 0), (_e3 - 1)))));
    float _e11 = pl_w(b_14);
    float _e14 = pl_w((b_14 + 1u));
    float _e17 = pl_w((b_14 + 2u));
    return vec3(_e11, _e14, _e17);
}

vec3 pl_head(float t_4) {
    float _e2 = pl_w(1u);
    float _e5 = pl_w(2u);
    float u_20 = ((t_4 - _e2) / max(_e5, 0.001));
    int i_34 = int(floor(u_20));
    float f_17 = (u_20 - floor(u_20));
    vec3 _e15 = pl_sample((i_34 - 1));
    vec3 _e16 = pl_sample(i_34);
    vec3 _e19 = pl_sample((i_34 + 1));
    vec3 _e22 = pl_sample((i_34 + 2));
    float f2_ = (f_17 * f_17);
    float f3_ = (f2_ * f_17);
    return (0.5 * ((((2.0 * _e16) + ((_e19 - _e15) * f_17)) + (((((2.0 * _e15) - (5.0 * _e16)) + (4.0 * _e19)) - _e22) * f2_)) + (((((3.0 * _e16) - _e15) - (3.0 * _e19)) + _e22) * f3_)));
}

vec3 pl_wind() {
    float _e1 = pl_w(3u);
    float _e3 = pl_w(4u);
    return vec3(_e1, 0.0, _e3);
}

float rd_time_at(float y) {
    int lo = 0;
    int hi = 0;
    int k_9 = 0;
    int _e1 = pl_n();
    vec3 _e3 = pl_sample(0);
    float y0_ = _e3.y;
    if ((y >= y0_)) {
        float _e7 = pl_w(1u);
        return (_e7 - ((y - y0_) / 250.0));
    }
    vec3 _e14 = pl_sample((_e1 - 1));
    if ((y <= _e14.y)) {
        float _e18 = pl_w(1u);
        float _e20 = pl_w(2u);
        return (_e18 + (_e20 * float((_e1 - 1))));
    }
    hi = (_e1 - 1);
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e49 = k_9;
            k_9 = (_e49 + 1);
        }
        loop_init_7 = false;
        int _e33 = k_9;
        if ((_e33 < 8)) {
        } else {
            break;
        }
        {
            int _e36 = hi;
            int _e37 = lo;
            if (((_e36 - _e37) <= 1)) {
                break;
            }
            int _e41 = lo;
            int _e42 = hi;
            int m_6 = ((_e41 + _e42) / 2);
            vec3 _e46 = pl_sample(m_6);
            if ((_e46.y > y)) {
                lo = m_6;
            } else {
                hi = m_6;
            }
        }
    }
    int _e52 = lo;
    vec3 _e53 = pl_sample(_e52);
    float ya_1 = _e53.y;
    int _e55 = hi;
    vec3 _e56 = pl_sample(_e55);
    float yb = _e56.y;
    float _e59 = pl_w(1u);
    float _e61 = pl_w(2u);
    int _e62 = lo;
    return (_e59 + (_e61 * (float(_e62) + clamp(((ya_1 - y) / max((ya_1 - yb), 0.001)), 0.0, 1.0))));
}

vec3 pl_ray_seg(vec3 rd_7, vec3 a_8, vec3 b_6, float lo_1, float hi_1) {
    float s_3 = 0.0;
    vec3 ab_4 = (b_6 - a_8);
    float l2_2 = max(dot(ab_4, ab_4), 1e-6);
    float rab_1 = dot(rd_7, ab_4);
    float den_2 = (l2_2 - (rab_1 * rab_1));
    s_3 = clamp(((den_2 > 1e-6) ? (((rab_1 * dot(rd_7, a_8)) - dot(a_8, ab_4)) / den_2) : 0.0), lo_1, hi_1);
    float _e23 = s_3;
    float t_9 = max(dot(rd_7, (a_8 + (ab_4 * _e23))), 0.0);
    s_3 = clamp((dot(((rd_7 * t_9) - a_8), ab_4) / l2_2), lo_1, hi_1);
    float _e35 = s_3;
    float _e40 = s_3;
    return vec3(length(((rd_7 * t_9) - (a_8 + (ab_4 * _e35)))), t_9, _e40);
}

float smin(float a_9, float b_7, float k_10) {
    float h_7 = clamp((0.5 + ((0.5 * (b_7 - a_9)) / k_10)), 0.0, 1.0);
    return (mix(b_7, a_9, h_7) - ((k_10 * h_7) * (1.0 - h_7)));
}

float pl_gref(float r_5, vec3 me, vec3 C, float dme) {
    return mix(0.0, (me.y - C.y), smoothstep(0.0, max(dme, 1.0), r_5));
}

vec2 pl_land(vec2 q_7, float gref) {
    float _e3 = pl_w(PL_HF);
    if ((_e3 < 2.0)) {
        return vec2(gref, 0.0);
    }
    uint n_5 = uint((_e3 + 0.5));
    uint _e11 = md_len();
    if ((_e11 < (1032u + (n_5 * n_5)))) {
        return vec2(gref, 0.0);
    }
    float _e19 = pl_w(1025u);
    float step_ = ((2.0 * _e19) / (_e3 - 1.0));
    vec2 fc_1 = clamp(((q_7 + vec2(_e19)) / vec2(step_)), vec2(0.0), vec2((_e3 - 1.001)));
    uvec2 i0_ = uvec2(floor(fc_1));
    vec2 t_10 = (fc_1 - floor(fc_1));
    uint b_15 = ((1032u + (i0_.y * n_5)) + i0_.x);
    uint _e45 = md_at(b_15);
    uint _e48 = md_at((b_15 + 1u));
    uint _e50 = md_at((b_15 + n_5));
    uint _e54 = md_at(((b_15 + n_5) + 1u));
    uvec4 c_31 = uvec4(_e45, _e48, _e50, _e54);
    vec4 hv_2 = ((vec4((c_31 & uvec4(65535u))) / vec4(8.0)) - vec4(512.0));
    vec4 sv = (vec4(((c_31 >> uvec4(16u)) & uvec4(255u))) / vec4(255.0));
    float g_4 = mix(mix(hv_2.x, hv_2.y, t_10.x), mix(hv_2.z, hv_2.w, t_10.x), t_10.y);
    float sh = mix(mix(sv.x, sv.y, t_10.x), mix(sv.z, sv.w, t_10.x), t_10.y);
    float e_4 = smoothstep(-(step_), (3.0 * step_), (max(abs(q_7.x), abs(q_7.y)) - _e19));
    return vec2(g_4, (sh * (1.0 - e_4)));
}

float pl_g0_() {
    float g = 0.0;
    int i_14 = 0;
    vec2 _e3 = pl_land(vec2(0.0), 0.0);
    g = _e3.x;
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e27 = i_14;
            i_14 = (_e27 + 1);
        }
        loop_init_8 = false;
        int _e8 = i_14;
        if ((_e8 < 4)) {
        } else {
            break;
        }
        {
            int _e11 = i_14;
            float an = ((1.5708 * float(_e11)) + 0.785);
            float _e17 = g;
            vec2 _e24 = pl_land((vec2(cos(an), sin(an)) * 14.0), 0.0);
            g = (_e17 + _e24.x);
        }
    }
    float _e30 = g;
    return clamp((_e30 / 5.0), -40.0, 0.0);
}

vec2 pl_dust(vec3 p_20, vec3 C_1, float a_10, vec3 me_1, float dme_1, float side, vec4 loc) {
    bool local_60 = false;
    float n2_1 = 0.5;
    vec3 q_23 = (p_20 - C_1);
    float r_13 = length(q_23.xz);
    vec4 _e12 = _group_0_binding_4_fs.camera_position;
    vec3 w_11 = (p_20 + _e12.xyz);
    float _e16 = pl_gref(r_13, me_1, C_1, dme_1);
    vec2 _e17 = pl_land(q_23.xz, _e16);
    vec2 dl = (q_23.xz - loc.xy);
    float h_8 = ((q_23.y - _e17.x) - (loc.z * exp((-(dot(dl, dl)) / loc.w))));
    float sh_1 = _e17.y;
    if (!((h_8 > 120.0))) {
        local_60 = (h_8 < -4.0);
    } else {
        local_60 = true;
    }
    bool _e41 = local_60;
    if (_e41) {
        return vec2(0.0, h_8);
    }
    float rf = (PL_V * a_10);
    float _e57 = gnoise3_(((w_11 * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, (-1.2 * a_10), 0.0)));
    if (((((rf - r_13) - (0.25 * max(h_8, 0.0))) - (22.0 * sh_1)) < 170.0)) {
        float _e79 = gnoise3_(((w_11 * 0.2857143) + vec3(5.0, (-2.0 * a_10), 1.0)));
        n2_1 = _e79;
    }
    float _e86 = n2_1;
    float s_14 = (((((rf - r_13) + ((_e57 - 0.5) * 14.0)) + ((_e86 - 0.5) * 5.0)) - (0.25 * max(h_8, 0.0))) - (22.0 * sh_1));
    if ((s_14 < -3.0)) {
        return vec2(0.0, h_8);
    }
    float since = (max(s_14, 0.0) / PL_V);
    float _e116 = gnoise3_(((w_11 * 0.02631579) + vec3(0.0, (-0.3 * a_10), 9.0)));
    float rise = ((1.0 + (0.8 * smoothstep(0.0, 25.0, s_14))) - (0.7 * smoothstep(30.0, 140.0, s_14)));
    float hw_1 = (((((6.5 + (0.01 * r_13)) * rise) * (0.35 + (1.2 * _e57))) * (0.6 + (0.8 * _e116))) + (1.2 * min(since, 6.0)));
    float up_4 = (smoothstep(hw_1, (hw_1 * 0.35), h_8) * smoothstep(-4.0, 0.0, h_8));
    float lead_1 = smoothstep(-3.0, 1.5, s_14);
    float wall_1 = (((1.1 * exp((-(s_14) / (16.0 + (0.02 * r_13))))) * (0.75 + (0.25 * side))) * (1.0 - (0.6 * sh_1)));
    float _e192 = n2_1;
    float haze_3 = (((0.009 * exp((-(since) / 2.5))) + (0.0025 * exp((-(since) / 6.0)))) * (0.5 + _e192));
    float mid = smoothstep(40.0, 120.0, r_13);
    float low_2 = (((((0.22 * (1.0 - (0.45 * sh_1))) * exp((-(since) / 3.0))) * smoothstep(0.0, 30.0, s_14)) * exp((-(max(h_8, 0.0)) / (2.5 + (2.0 * _e57))))) * smoothstep(0.35, 0.7, _e116));
    float _e230 = n2_1;
    return vec2((((((((wall_1 * clamp(((1.5 * _e57) + (0.25 * _e230)), 0.0, 1.0)) * (0.35 + (1.3 * _e116))) + (haze_3 * (1.0 - (0.4 * sh_1)))) * up_4) + low_2) * lead_1) * mid), h_8);
}

PlChunk pl_chunk(int i_15, float a_11, float eka, vec3 C_2) {
    PlChunk o_1 = PlChunk(vec3(0.0), vec3(0.0), 0.0, 0.0);
    uint b_16 = (PL_DB + (PL_DW * uint(i_15)));
    float _e12 = pl_w((b_16 + 5u));
    float tau_1 = (a_11 - _e12);
    float _e17 = pl_w((b_16 + 6u));
    o_1.s = _e17;
    o_1.live = 0.0;
    if ((tau_1 <= 0.0)) {
        PlChunk _e22 = o_1;
        return _e22;
    }
    float _e23 = pl_w(b_16);
    float _e26 = pl_w((b_16 + 1u));
    vec3 dir_2 = vec3(_e23, 0.0, _e26);
    float _e31 = pl_w((b_16 + 3u));
    float _e34 = pl_w((b_16 + 4u));
    float _e38 = pl_w((b_16 + 7u));
    float ek = (eka * _e38);
    float e_5 = ((1.0 - ek) / 0.06);
    float _e47 = pl_w((b_16 + 2u));
    o_1.p = ((C_2 + (dir_2 * (_e47 + (_e31 * e_5)))) + vec3(0.0, ((2.0 + (_e34 * e_5)) - ((9.8 * (tau_1 - e_5)) / 0.06)), 0.0));
    o_1.v = ((dir_2 * (_e31 * ek)) + vec3(0.0, (((_e34 + (9.8 / 0.06)) * ek) - (9.8 / 0.06)), 0.0));
    o_1.live = 1.0;
    PlChunk _e77 = o_1;
    return _e77;
}

float pl_chunk_up(PlChunk ch, vec3 C_3, vec3 me_2, float dme_2) {
    float gref_1 = 0.0;
    float r_14 = length((ch.p - C_3).xz);
    float _e9 = pl_gref(r_14, me_2, C_3, dme_2);
    gref_1 = (C_3.y + _e9);
    float _e14 = gref_1;
    float _e17 = pl_w(1027u);
    if ((ch.p.y < (max(_e14, (C_3.y + _e17)) + 3.0))) {
        float _e27 = gref_1;
        vec2 _e30 = pl_land((ch.p - C_3).xz, (_e27 - C_3.y));
        gref_1 = (C_3.y + _e30.x);
    }
    float _e33 = gref_1;
    float _e36 = gref_1;
    return smoothstep((_e33 - 1.0), (_e36 + 2.0), ch.p.y);
}

float pl_boil(float a_12) {
    return (((14.0 * min(a_12, 2.0)) + (4.0 * clamp((a_12 - 2.0), 0.0, 4.0))) - (2.2 * max((a_12 - 7.0), 0.0)));
}

PlCol pl_column(float a_13, vec3 C_4) {
    PlCol o_2 = PlCol(0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0, vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    o_2.a = a_13;
    o_2.C = C_4;
    float rise_1 = (1.0 - exp((-(a_13) / 1.4)));
    float fall = smoothstep(4.0, 13.0, a_13);
    o_2.st = (((85.0 * rise_1) + (2.5 * a_13)) + 6.0);
    o_2.sr = vec3(((24.0 + (5.0 * clamp((a_13 / 3.0), 0.0, 1.0))) + (1.5 * a_13)), ((20.0 + (6.0 * clamp((a_13 / 4.0), 0.0, 1.0))) + (4.0 * a_13)), ((26.0 + (10.0 * clamp((a_13 / 4.0), 0.0, 1.0))) + (7.5 * a_13)));
    float _e57 = o_2.sr.z;
    o_2.rt = (((0.42 * _e57) * (0.4 + (0.6 * rise_1))) * (1.0 - (0.3 * fall)));
    float _e72 = o_2.st;
    float _e74 = o_2.rt;
    float _e79 = o_2.rt;
    o_2.hc = max((_e72 - (0.5 * _e74)), (0.6 * _e79));
    o_2.Rt = 0.0;
    o_2.ring = vec3(0.0);
    o_2.surge = vec3((30.0 + (100.0 * (1.0 - exp((-(a_13) / 8.0))))), (14.0 + (0.3 * a_13)), (5.0 + (6.0 * clamp((a_13 / 10.0), 0.0, 1.0))));
    float _e112 = o_2.st;
    float _e114 = o_2.rt;
    float top_1 = (_e112 + (0.6 * _e114));
    float _e120 = o_2.sr.z;
    float _e122 = o_2.rt;
    float _e128 = o_2.surge.x;
    float _e131 = o_2.surge.y;
    float w_12 = (max(max(_e120, (_e122 * 1.3)), (_e128 + _e131)) + 40.0);
    vec3 _e136 = pl_wind();
    vec3 lean = (_e136 * a_13);
    o_2.lo = (C_4 + vec3((-(w_12) + min(lean.x, 0.0)), -24.0, (-(w_12) + min(lean.z, 0.0))));
    o_2.hi = (C_4 + vec3((w_12 + max(lean.x, 0.0)), (top_1 + 40.0), (w_12 + max(lean.z, 0.0))));
    PlCol _e165 = o_2;
    return _e165;
}

vec3 pl_lean(inout PlCol col, float hy) {
    vec3 _e2 = pl_wind();
    float _e4 = col.a;
    float _e8 = col.st;
    return (_e2 * ((_e4 * 0.5) * pow(clamp((hy / max(_e8, 1.0)), 0.0, 1.0), 1.5)));
}

vec2 pl_col_base2_(inout PlCol col_1, vec3 p_21) {
    float d_6 = 0.0;
    vec3 C_5 = col_1.C;
    float hy0_ = (p_21.y - C_5.y);
    vec3 _e8 = pl_lean(col_1, hy0_);
    vec3 q_24 = ((p_21 - C_5) - _e8);
    float hy_1 = q_24.y;
    float rho = length(q_24.xz);
    float rt_1 = col_1.rt;
    float hc_1 = col_1.hc;
    float _e20 = col_1.a;
    vec3 eq = vec3(q_24.x, ((hy_1 - hc_1) * (1.35 + (0.18 * _e20))), q_24.z);
    float ek0_ = length((eq / vec3(rt_1)));
    d_6 = (((ek0_ - 1.0) * rt_1) * 0.85);
    float _e38 = col_1.st;
    float u_21 = clamp((hy_1 / max(_e38, 1.0)), 0.0, 1.0);
    vec3 sr = col_1.sr;
    float rs_3 = (mix(mix(sr.x, sr.y, smoothstep(0.0, 0.25, u_21)), sr.z, smoothstep(0.35, 1.0, u_21)) * (0.9 + (0.2 * sin(((hy_1 * 0.05) + 1.3)))));
    float dome = ((hc_1 + (0.35 * rt_1)) - ((0.55 * rs_3) * pow(clamp((rho / max(rs_3, 1.0)), 0.0, 1.0), 2.0)));
    float ds = (max((rho - rs_3), max((hy_1 - dome), (-(hy_1) - 24.0))) * 0.8);
    float _e88 = d_6;
    float _e90 = smin(_e88, ds, 26.0);
    d_6 = _e90;
    vec3 sg = col_1.surge;
    float a_25 = col_1.a;
    if ((a_25 > 0.2)) {
        vec2 e_6 = vec2(((rho - sg.x) / sg.y), ((hy_1 - (0.3 * sg.z)) / sg.z));
        float inner_1 = (max((sg.x - rho), 0.0) / (sg.x * 0.9));
        float ds2_ = ((length(e_6) - 1.0) * min(sg.y, sg.z));
        float settle = ((18.0 * smoothstep(24.0, 55.0, a_25)) + (30.0 * (1.0 - smoothstep(1.0, 6.0, a_25))));
        float _e136 = d_6;
        float _e145 = smin(_e136, ((ds2_ + (12.0 * smoothstep(0.0, 0.6, inner_1))) + settle), 18.0);
        d_6 = _e145;
        float sheet = max((rho - sg.x), (abs((hy_1 - (0.2 * sg.z))) - (0.32 * sg.z)));
        float _e158 = d_6;
        float _e163 = smin(_e158, ((sheet + 9.0) + settle), 16.0);
        d_6 = _e163;
    }
    float _e164 = d_6;
    return vec2(_e164, 1000000.0);
}

float pl_col_base(inout PlCol col_2, vec3 p_22) {
    vec2 _e2 = pl_col_base2_(col_2, p_22);
    return min(_e2.x, _e2.y);
}

float pl_dome(vec3 p_23) {
    float hmax = 0.0;
    uint c_12 = 0u;
    vec3 b_17 = floor((p_23 - vec3(0.5)));
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            uint _e83 = c_12;
            c_12 = (_e83 + 1u);
        }
        loop_init_9 = false;
        uint _e9 = c_12;
        if ((_e9 < 8u)) {
        } else {
            break;
        }
        {
            uint _e12 = c_12;
            uint _e16 = c_12;
            uint _e22 = c_12;
            vec3 o_7 = vec3(float((_e12 & 1u)), float(((_e16 >> 1u) & 1u)), float((_e22 >> 2u)));
            vec3 cell_1 = (b_17 + o_7);
            uvec3 q_25 = uvec3(ivec3(cell_1));
            uint _e35 = pcg((q_25.z + 81u));
            uint _e37 = pcg((q_25.y ^ _e35));
            uint _e39 = pcg((q_25.x ^ _e37));
            vec3 jit = ((vec3(float((_e39 & 1023u)), float(((_e39 >> 10u) & 1023u)), float(((_e39 >> 20u) & 1023u))) * 0.00068426196) + vec3(0.15));
            uint _e59 = pcg(_e39);
            float sz_1 = (0.7 + ((0.55 * float((_e59 & 1023u))) / 1023.0));
            vec3 e_7 = ((cell_1 + jit) - p_23);
            float _e71 = hmax;
            hmax = max(_e71, (sz_1 * sqrt(clamp((1.0 - ((dot(e_7, e_7) * 1.7) / (sz_1 * sz_1))), 0.0, 1.0))));
        }
    }
    float _e86 = hmax;
    return _e86;
}

vec3 pl_rot(int k_11, vec3 p_24) {
    if ((k_11 == 0)) {
        return (mat3x3(vec3(-0.0014, 0.9977, -0.0674), vec3(-0.2224, -0.066, -0.9727), vec3(-0.975, 0.0136, 0.222)) * p_24);
    }
    if ((k_11 == 1)) {
        return (mat3x3(vec3(-0.6616, 0.1124, 0.7414), vec3(-0.4826, -0.8205, -0.3063), vec3(0.5739, -0.5605, 0.5971)) * p_24);
    }
    return (mat3x3(vec3(-0.9891, -0.1223, 0.0816), vec3(0.0968, -0.9594, -0.2651), vec3(0.1107, -0.2543, 0.9608)) * p_24);
}

vec4 pl_col_sdf(inout PlCol col_3, vec3 p_25, float d0_, bool fine) {
    vec3 q_8 = vec3(0.0);
    float b1_ = 0.0;
    float wsum = 0.0;
    int k_12 = 0;
    float d_7 = 0.0;
    float fray = 0.5;
    bool local_61 = false;
    bool local_62 = false;
    float a_26 = col_3.a;
    vec3 C_6 = col_3.C;
    vec3 _e12 = pl_lean(col_3, (p_25.y - C_6.y));
    q_8 = ((p_25 - C_6) - _e12);
    vec3 _e15 = q_8;
    float rho_1 = max(length(_e15.xz), 0.001);
    vec3 _e20 = q_8;
    vec2 dir_3 = (_e20.xz / vec2(rho_1));
    float _e25 = col_3.Rt;
    float _e28 = q_8.y;
    float _e30 = col_3.hc;
    vec2 uv_14 = vec2((rho_1 - _e25), (_e28 - _e30));
    float _e35 = col_3.rt;
    float wq = (dot(uv_14, uv_14) / pow((1.6 * _e35), 2.0));
    float _e45 = col_3.Rt;
    float wr = (exp((-(wq) * wq)) * smoothstep(0.0, ((0.8 * _e45) + 10.0), rho_1));
    float om = ((0.12 * exp((-(a_26) / 8.0))) + 0.02);
    float ph = fract((a_26 / PL_CHURN));
    float wA = (1.0 - abs(((2.0 * ph) - 1.0)));
    float _e73 = q_8.y;
    float _e74 = pl_boil(a_26);
    float _e82 = col_3.hc;
    float _e84 = col_3.rt;
    float _e89 = col_3.hc;
    float _e91 = col_3.rt;
    float _e96 = q_8.y;
    q_8.y = (_e73 - ((_e74 * (1.0 - exp((-(wq) * wq)))) * (1.0 - smoothstep((_e82 - (1.7 * _e84)), (_e89 - (0.5 * _e91)), _e96))));
    vec3 _e104 = q_8;
    vec3 _e110 = pl_rot(1, (_e104 * (1.0 / (55.0 * PL_S))));
    float _e111 = gnoise3_(_e110);
    vec3 _e113 = q_8;
    vec3 _e125 = pl_rot(2, ((_e113 * (1.0 / (23.0 * PL_S))) + vec3(9.2, (-0.05 * a_26), 4.4)));
    float _e126 = gnoise3_(_e125);
    int kd = ((wA < 0.5) ? 1 : 0);
    k_12 = (fine ? 0 : kd);
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            int _e242 = k_12;
            k_12 = (_e242 + 1);
        }
        loop_init_10 = false;
        int _e139 = k_12;
        if ((_e139 < (fine ? 2 : (kd + 1)))) {
        } else {
            break;
        }
        {
            int _e145 = k_12;
            float tk = (fract((ph + (0.5 * float(_e145)))) * PL_CHURN);
            float ang_6 = ((om * tk) * wr);
            float cs = cos(ang_6);
            float sn = sin(ang_6);
            vec2 uv2_1 = vec2(((uv_14.x * cs) - (uv_14.y * sn)), ((uv_14.x * sn) + (uv_14.y * cs)));
            float _e171 = col_3.Rt;
            float _e175 = q_8.y;
            float _e183 = col_3.Rt;
            vec3 qk = vec3((dir_3.x * (uv2_1.x + _e171)), ((_e175 + uv2_1.y) - uv_14.y), (dir_3.y * (uv2_1.x + _e183)));
            int _e189 = k_12;
            float cyc = floor(((a_26 / PL_CHURN) + (0.5 * float(_e189))));
            float _e195 = wsum;
            int _e198 = k_12;
            wsum = (_e195 + ((_e198 == 0) ? wA : (1.0 - wA)));
            float _e203 = b1_;
            int _e206 = k_12;
            int _e224 = k_12;
            vec3 _e238 = pl_rot(0, (((qk * (1.0 / (36.0 * PL_S))) + vec3((3.1 + (7.3 * cyc)), 0.0, ((7.7 - (4.1 * cyc)) + (2.9 * float(_e224))))) + (0.3 * vec3((_e126 - 0.5)))));
            float _e239 = pl_dome(_e238);
            b1_ = (_e203 + (((_e206 == 0) ? wA : (1.0 - wA)) * _e239));
        }
    }
    float _e245 = b1_;
    float _e246 = wsum;
    float _e250 = b1_;
    b1_ = (fine ? (0.62 + ((_e250 - 0.62) / sqrt(((wA * wA) + ((1.0 - wA) * (1.0 - wA)))))) : (_e245 / max(_e246, 0.001)));
    float hy_2 = (p_25.y - C_6.y);
    float lump = (0.6181818 * (0.7 + (0.3 * smoothstep(20.0, 120.0, hy_2))));
    float soft = smoothstep(PL_SOFT0_, PL_SOFT1_, a_26);
    float crisp = (1.0 - (0.8 * soft));
    vec3 _e285 = q_8;
    vec3 _e297 = pl_rot(1, ((_e285 * (1.0 / (14.0 * PL_S))) + vec3(0.0, (-0.15 * a_26), 1.3)));
    float _e298 = pl_dome(_e297);
    float up_5 = smoothstep(40.0, 200.0, hy_2);
    float _e303 = col_3.Rt;
    float _e307 = col_3.Rt;
    float _e309 = col_3.rt;
    float _e317 = col_3.hc;
    float _e319 = col_3.hc;
    float _e321 = col_3.rt;
    float crown = ((1.0 - smoothstep((0.3 * _e303), (_e307 + (0.3 * _e309)), rho_1)) * smoothstep(_e317, (_e319 + (0.5 * _e321)), hy_2));
    float _e327 = b1_;
    d_7 = (d0_ - ((((((((26.0 * (_e327 - 0.45)) * crisp) * (0.4 + (0.6 * up_5))) * (1.0 - (0.2 * crown))) + ((9.0 * (_e298 - 0.45)) * (1.0 - (0.7 * soft)))) + (((18.0 + (8.0 * soft)) * (_e111 - 0.5)) * (1.0 - (0.35 * crown)))) + (8.0 * (_e126 - 0.5))) * lump));
    float ew = smoothstep(0.6, 0.82, _e126);
    float _e389 = col_3.hc;
    float _e391 = col_3.rt;
    float _e396 = col_3.hc;
    float _e398 = col_3.rt;
    float edge_2 = ((mix(1.5, 6.0, ew) + (10.0 * (1.0 - smoothstep(0.0, 60.0, hy_2)))) + (18.0 * smoothstep((_e389 - (0.6 * _e391)), (_e396 + (0.9 * _e398)), hy_2)));
    if (fine) {
        float _e410 = d_7;
        local_61 = (_e410 < 20.0);
    } else {
        local_61 = false;
    }
    bool _e414 = local_61;
    if (_e414) {
        local_62 = (soft < 0.99);
    } else {
        local_62 = false;
    }
    bool _e420 = local_62;
    if (_e420) {
        vec3 _e422 = q_8;
        vec3 _e434 = pl_rot(2, ((_e422 * (1.0 / (5.5 * PL_S))) + vec3(1.7, (-0.25 * a_26), -2.1)));
        float _e435 = pl_dome(_e434);
        float _e436 = d_7;
        d_7 = (_e436 - (((4.0 * (_e435 - 0.45)) * (1.0 - soft)) * lump));
        vec3 _e447 = q_8;
        vec3 _e453 = pl_rot(0, (_e447 * (1.0 / (1.8 * PL_S))));
        float _e460 = gnoise3_((_e453 + vec3(5.0, 1.0, (-0.4 * a_26))));
        fray = _e460;
        float _e461 = d_7;
        float _e462 = fray;
        d_7 = (_e461 - (((3.5 * (_e462 - 0.5)) * (1.0 - soft)) * (0.25 + (0.75 * ew))));
    }
    float _e476 = d_7;
    float bump = max((d0_ - _e476), 0.0);
    float _e490 = d_7;
    d_7 = ((d0_ - (bump / sqrt(sqrt((1.0 + pow((bump / PL_DM), 4.0)))))) + max((_e490 - d0_), 0.0));
    float _e495 = d_7;
    float _e496 = b1_;
    float _e502 = fray;
    return vec4(_e495, (_e496 * (0.45 + (0.55 * _e298))), edge_2, _e502);
}

vec2 pl_box(vec3 rd_8, vec3 lo_2, vec3 hi_2) {
    vec3 inv_1 = (vec3(1.0) / mix(rd_8, vec3(1e-6), lessThan(abs(rd_8), vec3(1e-6))));
    vec3 ta_3 = (lo_2 * inv_1);
    vec3 tb_2 = (hi_2 * inv_1);
    vec3 tmin = min(ta_3, tb_2);
    vec3 tmax_1 = max(ta_3, tb_2);
    return vec2(max(max(tmin.x, tmin.y), max(tmin.z, 0.0)), min(min(tmax_1.x, tmax_1.y), tmax_1.z));
}

void pl_over(inout vec4 h_1, vec3 c_13, float x_8) {
    vec4 _e3 = h_1;
    float _e11 = h_1.w;
    h_1 = vec4(((_e3.xyz * (1.0 - x_8)) + (c_13 * x_8)), (_e11 * (1.0 - x_8)));
    return;
}

float rd_top_end() {
    float _e1 = block_y();
    return min(RD_TOP_END, (319.0 - (_e1 + 1.0)));
}

float rd_nose_y(float t_5) {
    if ((t_5 < PL_HIT)) {
        vec3 _e5 = pl_head(max(t_5, PL_SEEN));
        return _e5.y;
    }
    float _e7 = rd_top_end();
    return ((_e7 - RD_L) * (1.0 - exp((-((t_5 - PL_HIT)) / RD_SINK))));
}

int rd_band(float h_2) {
    bool local_63 = false;
    bool local_64 = false;
    bool local_65 = false;
    bool local_66 = false;
    bool local_67 = false;
    float y_1 = (floor(h_2) - RD_DOWN);
    if (!((y_1 == (130.0 - 2.0)))) {
        local_63 = (y_1 == (130.0 - 5.0));
    } else {
        local_63 = true;
    }
    bool _e15 = local_63;
    if (!(_e15)) {
        local_64 = (y_1 == 1.0);
    } else {
        local_64 = true;
    }
    bool _e22 = local_64;
    if (!(_e22)) {
        local_65 = (y_1 == 2.0);
    } else {
        local_65 = true;
    }
    bool _e29 = local_65;
    if (_e29) {
        return 1;
    }
    if ((y_1 >= 4.0)) {
        local_66 = (y_1 < (130.0 - 8.0));
    } else {
        local_66 = false;
    }
    bool _e39 = local_66;
    if (_e39) {
        local_67 = (((y_1 - 4.0) - 9.0 * trunc((y_1 - 4.0) / 9.0)) == 0.0);
    } else {
        local_67 = false;
    }
    bool _e49 = local_67;
    if (_e49) {
        return (((int((y_1 / 9.0)) % 3) == 1) ? 1 : 2);
    }
    return 0;
}

float rd_rod_sdf(vec3 q_9) {
    bool local_68 = false;
    float rho_2 = length(q_9.xz);
    float u_22 = clamp((q_9.y / RD_NOSE), 0.0, 1.0);
    float rr_1 = (RD_R * (1.0 - ((1.0 - u_22) * (1.0 - u_22))));
    int _e17 = rd_band(q_9.y);
    if ((_e17 != 0)) {
        local_68 = (q_9.y > RD_NOSE);
    } else {
        local_68 = false;
    }
    bool _e26 = local_68;
    float band = (_e26 ? 0.18 : 0.0);
    return max((((rho_2 - rr_1) - band) * 0.8), max(-(q_9.y), (q_9.y - RD_L)));
}

RdHit rd_rod_hit(vec3 rd_9, vec3 N, float px_a, float tmax) {
    RdHit o_3 = RdHit(0.0, 0.0, vec3(0.0));
    bool local_69 = false;
    float t_6 = 0.0;
    float best = 1000000000.0;
    float tb = 0.0;
    int i_16 = 0;
    o_3.cov = 0.0;
    o_3.t = 1000000000.0;
    vec3 _e16 = pl_ray_seg(rd_9, N, (N + vec3(0.0, 171.0, 0.0)), 0.0, 1.0);
    if (!((_e16.x > (6.7000003 + ((1.5 * _e16.y) * px_a))))) {
        local_69 = (_e16.y > (tmax + RD_L));
    } else {
        local_69 = true;
    }
    bool _e33 = local_69;
    if (_e33) {
        RdHit _e34 = o_3;
        return _e34;
    }
    float sn_1 = max(length(cross(rd_9, vec3(0.0, 1.0, 0.0))), 0.04);
    float span = (min(183.6, (7.3 / sn_1)) + 2.0);
    t_6 = max((_e16.y - span), 0.0);
    float t_end = min((_e16.y + span), tmax);
    tb = _e16.y;
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e96 = i_16;
            i_16 = (_e96 + 1);
        }
        loop_init_11 = false;
        int _e63 = i_16;
        if ((_e63 < 40)) {
        } else {
            break;
        }
        {
            float _e66 = t_6;
            if ((_e66 > t_end)) {
                break;
            }
            float _e68 = t_6;
            vec3 q_26 = ((rd_9 * _e68) - N);
            float _e71 = rd_rod_sdf(q_26);
            float _e72 = t_6;
            float fp_3 = max((_e72 * px_a), 0.001);
            float _e77 = best;
            if (((_e71 / fp_3) < _e77)) {
                best = (_e71 / fp_3);
                float _e80 = t_6;
                tb = _e80;
            }
            float _e81 = t_6;
            if ((_e71 < ((0.0015 * _e81) + 0.01))) {
                best = 0.0;
                float _e88 = t_6;
                tb = _e88;
                break;
            }
            float _e89 = t_6;
            t_6 = (_e89 + max(_e71, (0.03 + (0.2 * fp_3))));
        }
    }
    float _e100 = best;
    o_3.cov = (1.0 - smoothstep(0.0, 0.9, _e100));
    float _e107 = tb;
    o_3.t = _e107;
    float _e109 = tb;
    o_3.q = ((rd_9 * _e109) - N);
    RdHit _e112 = o_3;
    return _e112;
}

vec3 rd_rod_normal(vec3 q_10) {
    vec2 e_8 = vec2(0.05, -0.05);
    float _e7 = rd_rod_sdf((q_10 + e_8.xyy));
    float _e12 = rd_rod_sdf((q_10 + e_8.yyx));
    float _e18 = rd_rod_sdf((q_10 + e_8.yxy));
    float _e24 = rd_rod_sdf((q_10 + e_8.xxx));
    return normalize(((((e_8.xyy * _e7) + (e_8.yyx * _e12)) + (e_8.yxy * _e18)) + (e_8.xxx * _e24)));
}

float rd_beams(vec3 dv, float time_4) {
    float _e10 = vnoise3_(((dv * 8.0) + vec3(0.0, (0.04 * time_4), 3.0)));
    float _e21 = vnoise3_(((dv * 17.0) + vec3(5.1, (-0.07 * time_4), 1.3)));
    float n_6 = ((0.75 * _e10) + (0.25 * _e21));
    return smoothstep(0.45, 0.75, n_6);
}

float rd_depth_of(vec3 P) {
    float n_7 = _group_0_binding_4_fs.view_params.x;
    float f_18 = _group_0_binding_4_fs.view_params.y;
    mat4x4 _e11 = _group_0_binding_4_fs.view;
    float zv = max((-((_e11 * vec4(P, 1.0)).z) - 6.0), n_7);
    return ((((n_7 * f_18) / zv) - n_7) / (f_18 - n_7));
}

float rd_srays(vec2 uv_4, vec3 S, float dS, float time_5, float j_1) {
    float lit_1 = 0.0;
    int i_17 = 0;
    bool local_70 = false;
    if ((S.z < 0.0)) {
        return 0.0;
    }
    float _e12 = _group_0_binding_4_fs.resolution.x;
    float _e16 = _group_0_binding_4_fs.resolution.y;
    float asp = (_e12 / _e16);
    vec2 q_27 = ((uv_4 - S.xy) * vec2(asp, 1.0));
    float r_15 = length(q_27);
    vec2 dir_4 = (q_27 / vec2(max(r_15, 0.0001)));
    float _e35 = vnoise(((dir_4 * 7.0) + vec2((0.05 * time_5), 0.0)));
    float _e48 = vnoise((((dir_4 * 19.0) - vec2(0.0, (0.08 * time_5))) + vec2(11.0)));
    float pat = ((0.65 * _e35) + (0.35 * _e48));
    float streak_1 = smoothstep(0.3, 0.85, pat);
    float fall_1 = (exp((-(r_15) / 0.4)) + (0.12 * exp((-(r_15) / 0.1))));
    if ((((0.08 + streak_1) * fall_1) < 0.01)) {
        return 0.0;
    }
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            int _e109 = i_17;
            i_17 = (_e109 + 1);
        }
        loop_init_12 = false;
        int _e76 = i_17;
        if ((_e76 < 8)) {
        } else {
            break;
        }
        {
            int _e80 = i_17;
            vec2 su = mix(uv_4, S.xy, ((float(_e80) + j_1) / 8.0));
            if (!(any(lessThan(su, vec2(0.0))))) {
                local_70 = any(greaterThan(su, vec2(1.0)));
            } else {
                local_70 = true;
            }
            bool _e98 = local_70;
            if (_e98) {
                float _e99 = lit_1;
                lit_1 = (_e99 + 1.0);
                continue;
            }
            float _e102 = lit_1;
            float _e103 = depth_at(su);
            lit_1 = (_e102 + ((_e103 < dS) ? 1.0 : 0.0));
        }
    }
    float _e114 = lit_1;
    return (((0.08 + streak_1) * (_e114 / 8.0)) * fall_1);
}

float rd_seen(vec3 P_1) {
    float v_6 = 0.0;
    int i_18 = 0;
    bool local_71 = false;
    bool local_72 = false;
    vec3 _e1 = project_rel(P_1);
    if ((_e1.z < 0.0)) {
        return 0.0;
    }
    float dP = length(P_1);
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e78 = i_18;
            i_18 = (_e78 + 1);
        }
        loop_init_13 = false;
        int _e11 = i_18;
        if ((_e11 < 5)) {
        } else {
            break;
        }
        {
            int _e14 = i_18;
            int _e20 = i_18;
            vec4 _e33 = _group_0_binding_4_fs.resolution;
            int _e36 = i_18;
            vec2 o_8 = (((vec2((float((_e14 % 3)) - 1.0), ((float((_e20 / 3)) * 2.0) - 1.0)) * 2.0) * _e33.zw) * ((_e36 == 4) ? 0.0 : 1.0));
            vec2 su_1 = (_e1.xy + o_8);
            if (!(any(lessThan(su_1, vec2(0.0))))) {
                local_71 = any(greaterThan(su_1, vec2(1.0)));
            } else {
                local_71 = true;
            }
            bool _e57 = local_71;
            if (_e57) {
                float _e58 = v_6;
                v_6 = (_e58 + 1.0);
                continue;
            }
            float _e61 = depth_at(su_1);
            float _e62 = v_6;
            bool _e63 = is_sky(_e61);
            if (!(_e63)) {
                vec3 _e67 = world_offset(su_1, _e61);
                local_72 = (length(_e67) > (dP - 4.0));
            } else {
                local_72 = true;
            }
            bool _e73 = local_72;
            v_6 = (_e62 + (_e73 ? 1.0 : 0.0));
        }
    }
    float _e81 = v_6;
    return (_e81 / 5.0);
}

vec3 rd_glare(vec2 uv_5, vec3 S_1, float I, float sz, float time_6) {
    bool local_73 = false;
    float star = 0.0;
    int k_13 = 0;
    vec3 c_14 = vec3(0.0);
    int g_1 = 0;
    if (!((S_1.z < 0.0))) {
        local_73 = (I <= 0.0);
    } else {
        local_73 = true;
    }
    bool _e14 = local_73;
    if (_e14) {
        return vec3(0.0);
    }
    float _e20 = _group_0_binding_4_fs.resolution.x;
    float _e24 = _group_0_binding_4_fs.resolution.y;
    float asp_1 = (_e20 / _e24);
    vec2 q_28 = ((uv_5 - S_1.xy) * vec2(asp_1, 1.0));
    float r_16 = length(q_28);
    float _e35 = _group_0_binding_4_fs.resolution.y;
    float px_3 = (1.0 / _e35);
    float rot_1 = ((0.12 * time_6) + 0.3);
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e94 = k_13;
            k_13 = (_e94 + 1);
        }
        loop_init_14 = false;
        int _e46 = k_13;
        if ((_e46 < 4)) {
        } else {
            break;
        }
        {
            int _e49 = k_13;
            float an_1 = (rot_1 + (float(_e49) * 0.7854));
            vec2 dir_5 = vec2(cos(an_1), sin(an_1));
            float along_1 = abs(dot(q_28, dir_5));
            float perp = abs(dot(q_28, vec2(-(dir_5.y), dir_5.x)));
            int _e65 = k_13;
            bool main_ = ((_e65 % 2) == 0);
            float w_13 = (((main_ ? 1.8 : 1.2) * px_3) + (along_1 * 0.004));
            float _e77 = star;
            star = (_e77 + ((exp((-(perp) / w_13)) * exp((-(along_1) / (sz * (main_ ? 1.0 : 0.5))))) * (main_ ? 1.0 : 0.45)));
        }
    }
    float bloom = ((1.0 / (1.0 + pow((r_16 / (0.005 + (0.003 * sqrt(I)))), 2.0))) + (0.05 * exp((-(r_16) / 0.07))));
    float streak_2 = ((exp((-(abs(q_28.y)) / (1.5 * px_3))) * exp((-(abs(q_28.x)) / ((0.3 * sz) + 0.05)))) * 0.35);
    float _e138 = star;
    c_14 = ((RD_WGOLD * ((bloom * 1.4) + (_e138 * 1.6))) + (vec3(0.8, 0.85, 1.0) * streak_2));
    vec2 D = (vec2(0.5) - S_1.xy);
    float on_2 = (1.0 - smoothstep(0.45, 0.8, length(D)));
    if ((on_2 > 0.0)) {
        bool loop_init_15 = true;
        while(true) {
            if (!loop_init_15) {
                int _e220 = g_1;
                g_1 = (_e220 + 1);
            }
            loop_init_15 = false;
            int _e164 = g_1;
            if ((_e164 < 3)) {
            } else {
                break;
            }
            {
                int _e172 = g_1;
                float m_7 = float[4](0.55, 1.25, 1.6, 2.1)[_e172];
                int _e179 = g_1;
                float rg = float[4](0.025, 0.06, 0.018, 0.09)[_e179];
                int _e198 = g_1;
                vec3 tint_1 = vec3[4](vec3(1.0, 0.7, 0.35), vec3(0.4, 0.75, 1.0), vec3(0.9, 0.5, 1.0), vec3(0.5, 1.0, 0.7))[_e198];
                vec2 gq = ((uv_5 - (S_1.xy + (D * m_7))) * vec2(asp_1, 1.0));
                float e_9 = (length(gq) / rg);
                float disc = (1.0 - smoothstep(0.7, 1.0, e_9));
                vec3 _e214 = c_14;
                c_14 = (_e214 + (((tint_1 * disc) * 0.03) * on_2));
            }
        }
    }
    vec3 _e223 = c_14;
    return (_e223 * I);
}

vec3 rd_heat(float T) {
    vec3 a_27 = mix(vec3(0.7, 0.08, 0.02), vec3(2.4, 1.15, 0.3), clamp((T * 2.0), 0.0, 1.0));
    return (mix(a_27, vec3(3.4, 3.1, 2.6), clamp(((T * 2.0) - 1.0), 0.0, 1.0)) * T);
}

vec2 rd_ripple(float r_6, float a_14) {
    bool local_74 = false;
    bool local_75 = false;
    float e_10 = ((RD_RIP_V * a_14) - r_6);
    if (!((e_10 < -8.0))) {
        local_74 = (r_6 < 16.0);
    } else {
        local_74 = true;
    }
    bool _e13 = local_74;
    if (!(_e13)) {
        local_75 = (a_14 > 5.0);
    } else {
        local_75 = true;
    }
    bool _e20 = local_75;
    if (_e20) {
        return vec2(0.0);
    }
    float env_1 = (((((smoothstep(-8.0, 4.0, e_10) * exp((-(max(e_10, 0.0)) / 130.0))) * exp((-(a_14) / 1.8))) * 3.8) * sqrt((60.0 / (r_6 + 60.0)))) * smoothstep(16.0, 55.0, r_6));
    float ph_1 = ((TAU * e_10) / RD_RIP_L);
    return vec2((env_1 * sin(ph_1)), (((-(env_1) * cos(ph_1)) * TAU) / RD_RIP_L));
}

vec2 rd_haze(vec2 px_2, float time_7) {
    float _e8 = gnoise3_(vec3((px_2 / vec2(9.0)), (time_7 * 2.3)));
    float _e20 = gnoise3_(vec3(((px_2 / vec2(9.0)) + vec2(17.0)), ((time_7 * 2.3) + 5.0)));
    return (vec2(_e8, _e20) - vec2(0.5));
}

vec2 rd_jet(vec3 p_26, float a_15, vec3 w_4) {
    float y_2 = p_26.y;
    if ((y_2 < -4.0)) {
        return vec2(0.0);
    }
    float v_7 = ((max(y_2, 0.0) + ((30.0 * a_15) * a_15)) / a_15);
    if ((v_7 > RD_JV)) {
        return vec2(0.0);
    }
    float fv = (v_7 / RD_JV);
    float top_2 = smoothstep(0.62, 1.0, fv);
    float R_2 = ((3.0 + (a_15 * ((1.2 + (5.0 * (1.0 - fv))) + (3.6 * top_2)))) + (7.0 * max((a_15 - 3.1666667), 0.0)));
    float rho_3 = length(p_26.xz);
    float prof = exp((-(pow((rho_3 / R_2), 2.0)) * 2.0));
    if ((prof < 0.01)) {
        return vec2(0.0);
    }
    float _e71 = gnoise3_(vec3((w_4.x / ((0.45 * R_2) + 1.0)), (v_7 * 0.16), (w_4.z / ((0.45 * R_2) + 1.0))));
    float dens_1 = (((((prof * clamp(((_e71 * 1.7) - 0.35), 0.0, 1.0)) * ((0.35 + (0.65 * pow((1.0 - fv), 0.6))) + 0.4)) / (0.6 + (0.5 * a_15))) * (1.0 - ((top_2 * top_2) * (3.0 - (2.0 * top_2))))) / (1.0 + (2.0 * top_2)));
    float hot_4 = ((exp((-(a_15) / 1.1)) * (0.4 + (0.6 * prof))) + (0.25 * exp((-(a_15) / 3.0))));
    return vec2(dens_1, hot_4);
}

bool rd_if_on() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].w;
    return (((uint((_e4 + 0.5)) >> 1u) & 1u) == 0u);
}

int rd_if_style() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].w;
    int s_15 = int(((uint((_e4 + 0.5)) >> 2u) & 3u));
    return ((s_15 == 0) ? RD_IF_STYLE : (s_15 - 1));
}

float rd_if_hold() {
    int _e0 = rd_if_style();
    int _e6 = rd_if_style();
    return ((((_e6 == 0) ? 13.0 : ((_e0 == 1) ? 12.0 : 14.0)) - 0.5) / 60.0);
}

float rd_clock() {
    bool local_76 = false;
    float _e0 = now();
    float a_28 = (_e0 - PL_HIT);
    bool _e3 = rd_if_on();
    if (!(!(_e3))) {
        local_76 = (a_28 <= 0.0);
    } else {
        local_76 = true;
    }
    bool _e11 = local_76;
    if (_e11) {
        return _e0;
    }
    float _e12 = rd_if_hold();
    if ((a_28 < _e12)) {
        return 6.9995;
    }
    if ((a_28 < (_e12 + RD_IF_CATCH))) {
        return (7.08 + (((a_28 - _e12) * ((_e12 + RD_IF_CATCH) - RD_IF_JUMP)) / RD_IF_CATCH));
    }
    return _e0;
}

vec2 rd_if_point(vec3 Cb) {
    vec3 _e6 = project_rel((Cb + vec3(0.0, 2.0, 0.0)));
    return ((_e6.z > 0.0) ? _e6.xy : vec2(0.5, 1.2));
}

vec4 rd_if_cut(float a_16) {
    float _e1 = rd_if_hold();
    if ((a_16 >= _e1)) {
        float s_16 = (a_16 - _e1);
        return vec4(-1.0, (1.0 + (0.12 * exp((-(s_16) / 0.05)))), (0.014 * exp((-(s_16) / 0.09))), 9.0);
    }
    float f_19 = ((a_16 * 60.0) + 0.5);
    int _e25 = rd_if_style();
    if ((_e25 == 0)) {
        if ((f_19 < 3.0)) {
            return vec4(0.0, 1.0, 0.012, 1.0);
        }
        if ((f_19 < 6.0)) {
            return vec4(1.0, 3.0, 0.004, 2.0);
        }
        if ((f_19 < 8.0)) {
            return vec4(0.0, 1.35, 0.016, 3.0);
        }
        if ((f_19 < 11.0)) {
            return vec4(2.0, 1.12, 0.007, 3.0);
        }
        return vec4(1.0, 1.9, 0.01, 4.0);
    }
    int _e61 = rd_if_style();
    if ((_e61 == 1)) {
        if ((f_19 < 2.0)) {
            return vec4(0.0, 1.06, 0.01, 1.0);
        }
        if ((f_19 < 5.0)) {
            return vec4(1.0, 3.0, 0.004, 2.0);
        }
        if ((f_19 < 7.0)) {
            return vec4(2.0, 1.6, 0.012, 3.0);
        }
        if ((f_19 < 10.0)) {
            return vec4(0.0, 1.25, 0.02, 4.0);
        }
        return vec4(2.0, 1.9, 0.01, 5.0);
    }
    if ((f_19 < 3.0)) {
        return vec4(0.0, 1.03, 0.006, 1.0);
    }
    return vec4(1.0, (1.04 + ((0.1 * (a_16 - 0.05)) / (_e1 - 0.05))), 0.0015, 2.0);
}

vec3 rd_if_scene(vec2 uv_6) {
    vec4 _e9 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(clamp(uv_6, vec2(0.0), vec2(1.0)))), 0.0);
    vec3 _e11 = srgb_to_linear(_e9.xyz);
    return _e11;
}

float rd_if_rod(vec2 uv_7, float ar) {
    bool local_77 = false;
    bool local_78 = false;
    vec4 _e4 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e4.xyz;
    vec2 _e6 = anchor_xz();
    float _e11 = block_y();
    float _e18 = rd_nose_y((PL_HIT + max(ar, 0.0)));
    vec3 N_1 = (vec3((floor(_e6.x) + 0.5), ((_e11 + 1.0) + _e18), (floor(_e6.y) + 0.5)) - cam_6);
    vec3 _e27 = world_offset(uv_7, RAY_DEPTH);
    vec3 rd_10 = normalize(_e27);
    vec3 _e36 = pl_ray_seg(rd_10, N_1, (N_1 + vec3(0.0, 171.0, 0.0)), 0.0, 1.0);
    float _e37 = depth_at(uv_7);
    float _e38 = block_y();
    float _e43 = pl_g0_();
    float gyr = (((_e38 + 1.0) - cam_6.y) + _e43);
    bool _e45 = is_sky(_e37);
    if (!(_e45)) {
        vec3 _e49 = world_offset(uv_7, _e37);
        local_77 = (length(_e49) < (_e36.y - RD_R));
    } else {
        local_77 = false;
    }
    bool _e56 = local_77;
    if (!(_e56)) {
        local_78 = ((N_1.y + (RD_L * _e36.z)) < gyr);
    } else {
        local_78 = true;
    }
    bool _e67 = local_78;
    if (_e67) {
        return 0.0;
    }
    float _e73 = _group_0_binding_4_fs.view_params.w;
    float _e78 = _group_0_binding_4_fs.resolution.y;
    float w_14 = ((_e36.y * _e73) / _e78);
    return (1.0 - smoothstep((RD_R - w_14), (RD_R + w_14), _e36.x));
}

vec3 rd_if_blur(vec3 col_4, vec2 uv_8, vec2 P_2, float amt, float ca, float ar_1) {
    vec3 acc_1 = vec3(0.0);
    int k_14 = 0;
    vec2 _e7 = pl_px;
    float jit_1 = fract((52.982918 * fract(dot(_e7, vec2(0.06711056, 0.00583715)))));
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            int _e56 = k_14;
            k_14 = (_e56 + 1);
        }
        loop_init_16 = false;
        int _e21 = k_14;
        if ((_e21 < 8)) {
        } else {
            break;
        }
        {
            int _e24 = k_14;
            float f_20 = (1.0 - ((amt * (float(_e24) + jit_1)) / 8.0));
            vec2 o_9 = ((uv_8 - P_2) * f_20);
            vec3 _e38 = rd_if_scene((P_2 + (o_9 * (1.0 + ca))));
            vec3 _e41 = rd_if_scene((P_2 + o_9));
            vec3 _e47 = rd_if_scene((P_2 + (o_9 * (1.0 - ca))));
            vec3 c_32 = vec3(_e38.x, _e41.y, _e47.z);
            vec3 _e50 = acc_1;
            float _e53 = rd_if_rod((P_2 + o_9), ar_1);
            acc_1 = (_e50 + mix(c_32, RD_IF_ROD, _e53));
        }
    }
    vec3 _e59 = rd_if_scene(uv_8);
    float _e61 = rd_if_rod(uv_8, ar_1);
    vec3 sharp = mix(_e59, RD_IF_ROD, _e61);
    vec3 _e63 = acc_1;
    return max(((col_4 + (_e63 / vec3(8.0))) - sharp), vec3(0.0));
}

float rd_if_rim(vec2 uv_9) {
    vec4 _e3 = _group_0_binding_4_fs.camera_position;
    vec3 cam_7 = _e3.xyz;
    vec2 _e5 = anchor_xz();
    float _e10 = block_y();
    float _e14 = rd_nose_y(PL_HIT);
    vec3 N_2 = (vec3((floor(_e5.x) + 0.5), ((_e10 + 1.0) + _e14), (floor(_e5.y) + 0.5)) - cam_7);
    vec3 _e23 = world_offset(uv_9, RAY_DEPTH);
    vec3 rd_11 = normalize(_e23);
    vec3 _e32 = pl_ray_seg(rd_11, N_2, (N_2 + vec3(0.0, 177.0, 0.0)), 0.0, 1.0);
    float _e33 = block_y();
    float _e38 = pl_g0_();
    float gyr_1 = (((_e33 + 1.0) - cam_7.y) + _e38);
    if (((N_2.y + (177.0 * _e32.z)) < (gyr_1 + 1.0))) {
        return 0.0;
    }
    float _e53 = _group_0_binding_4_fs.view_params.w;
    float _e58 = _group_0_binding_4_fs.resolution.y;
    float w_15 = ((_e32.y * _e53) / _e58);
    float e_11 = (_e32.x - RD_R);
    return (smoothstep(-(w_15), 0.0, e_11) * (1.0 - smoothstep((3.0 * w_15), (4.0 * w_15), e_11)));
}

float rd_if_pln(float x_9, uint seed_17, uint k_15) {
    float i_35 = floor(x_9);
    float _e8 = mh(uint((int(i_35) + 65536)), seed_17, k_15);
    float _e13 = mh(uint((int(i_35) + 65537)), seed_17, k_15);
    return ((mix(_e8, _e13, (x_9 - i_35)) * 2.0) - 1.0);
}

float rd_if_bpath(float s_4, uint seed_18, uint k_16) {
    float _e5 = rd_if_pln((s_4 * 9.0), seed_18, k_16);
    float _e12 = rd_if_pln((s_4 * 27.0), seed_18, (k_16 + 1u));
    return (((0.075 * _e5) + (0.028 * _e12)) * smoothstep(0.0, 0.08, s_4));
}

vec3 rd_if_bolt1_(vec2 q_11, vec2 o_4, float ang_4, float len_1, float w0_, uint seed_19, uint k_17) {
    bool local_79 = false;
    vec2 d_19 = vec2(cos(ang_4), sin(ang_4));
    vec2 p_28 = (q_11 - o_4);
    float s_17 = dot(p_28, d_19);
    if (!((s_17 < -0.01))) {
        local_79 = (s_17 > len_1);
    } else {
        local_79 = true;
    }
    bool _e19 = local_79;
    if (_e19) {
        return vec3(1000.0, 0.0, 1.0);
    }
    float t_11 = ((d_19.x * p_28.y) - (d_19.y * p_28.x));
    float along_2 = clamp((s_17 / len_1), 0.0, 1.0);
    float _e33 = rd_if_bpath(s_17, seed_19, k_17);
    return vec3(abs((t_11 - _e33)), (w0_ * pow((1.0 - along_2), 0.7)), along_2);
}

vec3 rd_if_bolts(vec2 q_12, uint b_8, uint seed_20) {
    float core_1 = 0.0;
    float glow = 0.0;
    float hot_1 = 0.0;
    uint i_19 = 0u;
    uint j_2 = 0u;
    float _e6 = _group_0_binding_4_fs.resolution.y;
    float px_4 = (1.0 / _e6);
    bool loop_init_17 = true;
    while(true) {
        if (!loop_init_17) {
            uint _e171 = i_19;
            i_19 = (_e171 + 1u);
        }
        loop_init_17 = false;
        uint _e17 = i_19;
        if ((_e17 < 8u)) {
        } else {
            break;
        }
        {
            uint _e23 = i_19;
            uint k_21 = (20480u + (((b_8 * 16u) + _e23) * 8u));
            uint _e29 = i_19;
            uint _e31 = i_19;
            float _e32 = mh(_e31, seed_20, k_21);
            float ang_7 = ((TAU * (float(_e29) + (0.8 * _e32))) / 8.0);
            uint _e39 = i_19;
            float _e42 = mh(_e39, seed_20, (k_21 + 1u));
            float len_4 = (0.4 + (0.95 * _e42));
            uint _e47 = i_19;
            float _e50 = mh(_e47, seed_20, (k_21 + 2u));
            float w0_1 = (0.007 + (0.013 * _e50));
            uint _e55 = i_19;
            float _e58 = mh(_e55, seed_20, (k_21 + 4u));
            float sb = (len_4 * (0.2 + (0.4 * _e58)));
            vec2 d_20 = vec2(cos(ang_7), sin(ang_7));
            float _e74 = rd_if_bpath(sb, seed_20, (k_21 + 3u));
            vec2 o2_ = ((d_20 * sb) + (vec2(-(d_20.y), d_20.x) * _e74));
            uint _e77 = i_19;
            float _e80 = mh(_e77, seed_20, (k_21 + 5u));
            uint _e86 = i_19;
            float _e89 = mh(_e86, seed_20, (k_21 + 6u));
            float ang2_ = (ang_7 + (((_e80 > 0.5) ? 1.0 : -1.0) * (0.35 + (0.5 * _e89))));
            float w2_ = ((w0_1 * 0.6) * pow((1.0 - (sb / len_4)), 0.7));
            j_2 = 0u;
            bool loop_init_18 = true;
            while(true) {
                if (!loop_init_18) {
                    uint _e168 = j_2;
                    j_2 = (_e168 + 1u);
                }
                loop_init_18 = false;
                uint _e106 = j_2;
                if ((_e106 < 2u)) {
                } else {
                    break;
                }
                {
                    vec3 _e113 = rd_if_bolt1_(q_12, vec2(0.0), ang_7, len_4, w0_1, seed_20, (k_21 + 3u));
                    vec3 _e119 = rd_if_bolt1_(q_12, o2_, ang2_, ((len_4 - sb) * 0.6), w2_, seed_20, (k_21 + 7u));
                    uint _e120 = j_2;
                    vec3 bt = ((_e120 == 1u) ? _e119 : _e113);
                    if ((bt.x > 0.2)) {
                        continue;
                    }
                    float _e127 = core_1;
                    core_1 = max(_e127, (1.0 - smoothstep((bt.y - px_4), (bt.y + px_4), bt.x)));
                    float _e137 = hot_1;
                    hot_1 = max(_e137, (1.0 - smoothstep(((bt.y * 0.3) - px_4), ((bt.y * 0.3) + px_4), bt.x)));
                    float _e151 = glow;
                    glow = max(_e151, (exp((-(max((bt.x - bt.y), 0.0)) / 0.022)) * (1.0 - (bt.z * bt.z))));
                }
            }
        }
    }
    float _e174 = core_1;
    float _e175 = glow;
    float _e176 = hot_1;
    return vec3(_e174, _e175, _e176);
}

float rd_if_tone(vec2 uv_10) {
    float _e1 = depth_at(uv_10);
    bool _e2 = is_sky(_e1);
    if (_e2) {
        return 1.0;
    }
    vec3 _e4 = world_offset(uv_10, _e1);
    float len_5 = length(_e4);
    vec4 _e9 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv_10)), 0.0);
    vec3 _e11 = srgb_to_linear(_e9.xyz);
    float lum = dot(_e11, vec3(0.2126, 0.7152, 0.0722));
    return (((0.55 * lum) / (lum + 0.12)) + (0.75 * smoothstep(250.0, 1400.0, len_5)));
}

float rd_if_mask(vec2 uv_11) {
    vec4 _e3 = _group_0_binding_4_fs.resolution;
    vec2 o_10 = (2.0 * _e3.zw);
    float _e11 = rd_if_tone((uv_11 + vec2(o_10.x, o_10.y)));
    float _e17 = rd_if_tone((uv_11 + vec2(-(o_10.x), o_10.y)));
    float _e24 = rd_if_tone((uv_11 + vec2(o_10.x, -(o_10.y))));
    float _e27 = rd_if_tone((uv_11 - o_10));
    float v_8 = (0.25 * (((_e11 + _e17) + _e24) + _e27));
    return smoothstep(0.5, 0.6, v_8);
}

float rd_if_core(vec2 qj, float size) {
    float th_2 = atan(qj.y, qj.x);
    float c_33 = (size * (1.0 + ((0.18 * sin(((th_2 * 23.0) + 1.3))) * sin(((th_2 * 37.0) + 0.4)))));
    return (1.0 - smoothstep((c_33 * 0.7), c_33, length((qj * vec2(0.55, 1.6)))));
}

float rd_if_halo(vec2 qj_1, float size_1) {
    float d_21 = length((qj_1 * vec2(0.55, 1.6)));
    return exp((-(pow((d_21 / size_1), 2.0)) * 1.5));
}

float rd_if_focus(vec2 q_13, uint b_9, uint seed_21, float n_2, float wmax) {
    float r_17 = max(length(q_13), 0.0001);
    float th_3 = ((atan(q_13.y, q_13.x) / TAU) + 0.5);
    float fb = float(b_9);
    float wob = (((0.08 * sin((((r_17 * 6.0) + (fb * 2.3)) + (th_3 * 9.0)))) + (0.035 * sin(((r_17 * 17.0) - (fb * 4.1))))) * smoothstep(0.0, 0.25, r_17));
    float u_23 = ((th_3 * n_2) + wob);
    float id = floor(u_23);
    uint k_22 = (uint((int(id) + 1000)) + (977u * b_9));
    float _e51 = mh(k_22, seed_21, 1218u);
    float _e53 = mh(k_22, seed_21, 1219u);
    float _e55 = mh(k_22, seed_21, 1220u);
    if ((_e53 < 0.3)) {
        return 0.0;
    }
    float r0_3 = (0.1 + ((0.3 * _e55) * _e55));
    float w_16 = ((wmax * (0.3 + (0.7 * _e51))) * smoothstep(r0_3, ((r0_3 + 0.45) + (0.4 * _e51)), r_17));
    float f_21 = abs((fract(u_23) - 0.5));
    float _e83 = _group_0_binding_4_fs.resolution.y;
    float px_5 = ((((1.0 / _e83) / r_17) * n_2) / TAU);
    return ((1.0 - smoothstep(((w_16 * 0.5) - px_5), ((w_16 * 0.5) + px_5), f_21)) * step(r0_3, r_17));
}

vec3 rd_impact(vec3 col_5, vec2 uv_12, float a_17, vec3 Cb_1, uint seed_22) {
    vec3 c_15 = vec3(0.0);
    vec3 c_16 = vec3(0.0);
    vec3 c_17 = vec3(0.0);
    vec3 c_18 = vec3(0.0);
    vec3 c_19 = vec3(0.0);
    vec3 c_20 = vec3(0.0);
    float _e8 = _group_0_binding_4_fs.resolution.x;
    float _e12 = _group_0_binding_4_fs.resolution.y;
    float asp_2 = (_e8 / _e12);
    vec2 _e14 = rd_if_point(Cb_1);
    vec4 _e17 = rd_if_cut(max(a_17, 0.0));
    vec2 qj_2 = ((uv_12 - _e14) * vec2(asp_2, 1.0));
    vec2 q_29 = (qj_2 * max(_e17.y, (1.0 + (4.0 * _e17.z))));
    float r_18 = length(q_29);
    vec3 lw = vec3(0.2126, 0.7152, 0.0722);
    if ((a_17 < 0.0)) {
        float e_12 = smoothstep(-0.035, 0.0, a_17);
        return mix(col_5, (vec3(dot(col_5, lw)) * 0.5), ((e_12 * 0.7) * smoothstep(0.05, 0.7, r_18)));
    }
    float _e51 = rd_if_hold();
    if ((a_17 >= _e51)) {
        float s_18 = (a_17 - _e51);
        c_15 = col_5;
        float bl = exp((-(s_18) / 0.11));
        if ((bl > 0.1)) {
            vec3 _e61 = c_15;
            float _e66 = rd_clock();
            vec3 _e69 = rd_if_blur(_e61, uv_12, _e14, (0.35 * bl), (0.06 * bl), (_e66 - PL_HIT));
            c_15 = _e69;
        }
        int _e78 = rd_if_style();
        int _e86 = rd_if_style();
        vec3 tint_2 = ((_e86 == 0) ? vec3(1.0, 0.22, 0.16) : ((_e78 == 1) ? vec3(1.0, 0.74, 0.38) : vec3(1.0, 0.86, 0.68)));
        int _e90 = rd_if_style();
        float tau_2 = ((_e90 == 2) ? 0.6 : 0.35);
        float g_5 = (exp((-(s_18) / tau_2)) * smoothstep(RD_IF_END, 1.2, a_17));
        vec3 _e103 = c_15;
        return (_e103 + ((tint_2 * g_5) * (0.03 + (0.7 * exp((-(r_18) / 0.18))))));
    }
    int kind_1 = int((_e17.x + 0.5));
    uint b_18 = uint(_e17.w);
    float _e122 = rd_if_rod(uv_12, 0.0);
    float _e123 = rd_if_rim(uv_12);
    float rim = (_e123 * (1.0 - _e122));
    int _e127 = rd_if_style();
    if ((_e127 == 0)) {
        vec3 _e130 = rd_if_bolts(q_29, b_18, seed_22);
        if ((kind_1 == 2)) {
            float l_1 = dot(col_5, lw);
            c_16 = mix(vec3(0.1, 0.0, 0.015), vec3(0.95, 0.92, 0.9), smoothstep(0.04, 0.75, l_1));
            vec3 _e147 = c_16;
            c_16 = mix(_e147, vec3(0.6, 0.02, 0.03), (clamp(_e130.y, 0.0, 1.0) * 0.6));
            vec3 _e157 = c_16;
            return (_e157 * (1.0 - (0.9 * _e130.x)));
        }
        float _e164 = rd_if_mask(uv_12);
        float m_8 = max((_e164 * (1.0 - _e122)), 0.0);
        float _e171 = rd_if_core(qj_2, 0.02);
        if ((kind_1 == 0)) {
            c_17 = mix(vec3(0.02, 0.0, 0.006), vec3(0.88, 0.85, 0.82), m_8);
            vec3 _e184 = c_17;
            float _e192 = rd_if_halo(qj_2, 0.045);
            c_17 = mix(_e184, vec3(0.8, 0.02, 0.04), (clamp(((_e130.y + rim) + (0.9 * _e192)), 0.0, 1.0) * 0.9));
            vec3 _e200 = c_17;
            return (((_e200 * (1.0 - _e130.x)) * (1.0 - _e171)) * (1.0 - _e122));
        }
        c_18 = (vec3(0.012, 0.0, 0.003) + (vec3(0.035, 0.0, 0.005) * m_8));
        vec3 _e222 = c_18;
        float _e234 = rd_if_halo(qj_2, 0.05);
        c_18 = (_e222 + (vec3(1.0, 0.05, 0.04) * (((_e130.y * 0.9) + (rim * 1.4)) + (1.6 * _e234))));
        vec3 _e240 = c_18;
        c_18 = mix(_e240, vec3(1.6, 0.25, 0.15), _e130.x);
        vec3 _e247 = c_18;
        c_18 = mix(_e247, vec3(1.4, 1.2, 1.1), _e130.z);
        vec3 _e254 = c_18;
        return ((_e254 * (1.0 - _e171)) * (1.0 - (_e122 * (1.0 - _e130.x))));
    }
    int _e265 = rd_if_style();
    if ((_e265 == 1)) {
        float _e274 = rd_if_focus(q_29, b_18, seed_22, 40.0, ((kind_1 == 1) ? 0.65 : 0.8));
        float l_2 = ((_e274 * (1.0 - _e122)) * (1.0 - rim));
        float _e282 = rd_if_core(qj_2, 0.022);
        float _e283 = rd_if_mask(uv_12);
        float m_9 = max(max((_e283 * (1.0 - _e122)), rim), _e282);
        if ((kind_1 == 0)) {
            return vec3(abs((m_9 - l_2)));
        }
        if ((kind_1 == 1)) {
            vec3 base_3 = mix(vec3(1.0, 0.96, 0.9), vec3(0.015, 0.01, 0.008), (max(m_9, rim) * (1.0 - _e282)));
            return mix(base_3, vec3(1.3, 0.90999997, 0.26), l_2);
        }
        vec3 gold = vec3(1.0, 0.64, 0.14);
        vec3 umb = vec3(0.07, 0.025, 0.008);
        return mix(umb, gold, abs((m_9 - l_2)));
    }
    if ((kind_1 == 0)) {
        float _e327 = rd_if_mask(uv_12);
        float _e331 = rd_if_focus(q_29, 7u, seed_22, 56.0, 0.5);
        c_19 = (mix(vec3(0.62, 0.55, 0.48), vec3(1.25, 1.2, 1.1), _e327) * (1.0 - ((0.25 * _e331) * (1.0 - (_e327 * 0.6)))));
        vec3 _e352 = c_19;
        float _e358 = rd_if_core(qj_2, 0.05);
        float _e360 = rd_if_halo(qj_2, 0.12);
        c_19 = (_e352 + (vec3(1.5, 1.3, 1.0) * (_e358 + (0.8 * _e360))));
        vec3 _e366 = c_19;
        return mix(_e366, vec3(0.01), _e122);
    }
    float s_19 = (a_17 - 0.05);
    float rr_2 = (0.03 + (s_19 * 7.5));
    float e_13 = (r_18 - rr_2);
    vec2 dir_6 = (q_29 / vec2(max(r_18, 0.0001)));
    vec2 duv = ((dir_6 * vec2((1.0 / asp_2), 1.0)) / vec2(max(_e17.y, (1.0 + (4.0 * _e17.z)))));
    float bump_1 = exp(-(pow((e_13 / 0.05), 2.0)));
    vec3 _e407 = rd_if_blur(col_5, uv_12, _e14, (0.05 + (0.25 * s_19)), 0.006, 0.0);
    c_20 = _e407;
    if ((bump_1 > 0.01)) {
        float w_17 = (0.035 * bump_1);
        vec3 _e417 = rd_if_scene((uv_12 - ((duv * w_17) * 1.6)));
        vec3 _e421 = rd_if_scene((uv_12 - (duv * w_17)));
        vec3 _e427 = rd_if_scene((uv_12 - ((duv * w_17) * 0.4)));
        vec3 rc_1 = vec3(_e417.x, _e421.y, _e427.z);
        vec3 _e430 = c_20;
        vec3 _e432 = rd_if_scene(uv_12);
        c_20 = max(((_e430 + rc_1) - _e432), vec3(0.0));
    }
    vec3 _e437 = c_20;
    float l_3 = dot(_e437, lw);
    vec3 _e444 = c_20;
    c_20 = smoothstep(vec3(0.04), vec3(0.8), mix(vec3(l_3), _e444, 0.3));
    float passed = smoothstep(0.02, -0.04, e_13);
    vec3 _e451 = c_20;
    c_20 = ((_e451 * mix(vec3(0.74, 0.77, 0.86), vec3(0.86, 0.85, 0.84), passed)) * (1.0 - (0.45 * smoothstep(0.4, 1.1, r_18))));
    vec3 _e470 = c_20;
    c_20 = (((_e470 + ((vec3(1.0, 0.25, 0.1) * exp(-(pow(((e_13 + 0.012) / 0.006), 2.0)))) * 0.9)) + ((vec3(1.0, 0.95, 0.85) * exp(-(pow((e_13 / 0.005), 2.0)))) * 1.2)) + ((vec3(0.15, 0.35, 1.0) * exp(-(pow(((e_13 - 0.012) / 0.006), 2.0)))) * 0.9));
    vec3 _e517 = c_20;
    float _e523 = rd_if_core(qj_2, 0.035);
    return (_e517 + (vec3(1.5, 1.35, 1.1) * _e523));
}

PlOut rod(StageIn in_1, uint stage_given, vec4 up_1, vec3 up_e) {
    vec2 uv_13 = vec2(0.0);
    float d_8 = 0.0;
    vec3 scene = vec3(0.0);
    bool local_80 = false;
    bool local_81 = false;
    vec3 col_6 = vec3(0.0);
    vec2 wuv = vec2(0.0);
    float shade = 1.0;
    float lift = 0.0;
    bool local_82 = false;
    bool local_83 = false;
    float hs_1 = 0.0;
    vec4 hc = vec4(0.0, 0.0, 0.0, 1.0);
    bool local_84 = false;
    bool local_85 = false;
    bool local_86 = false;
    bool local_87 = false;
    bool local_88 = false;
    bool local_89 = false;
    vec3 skyl = vec3(0.0);
    float nsk = 1.0;
    int s_5 = 0;
    bool local_90 = false;
    bool local_91 = false;
    float th = 0.0;
    bool local_92 = false;
    bool local_93 = false;
    vec2 dirs = vec2(0.0);
    bool local_94 = false;
    bool local_95 = false;
    bool local_96 = false;
    bool local_97 = false;
    bool local_98 = false;
    bool local_99 = false;
    bool local_100 = false;
    bool local_101 = false;
    float col_t = 0.0;
    bool local_102 = false;
    bool local_103 = false;
    PlCol cl = PlCol(0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0, vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    bool local_104 = false;
    float t_7 = 0.0;
    float tr_1 = 1.0;
    vec3 acc_2 = vec3(0.0);
    float tmid = 0.0;
    float wmid = 0.0;
    int nl_2 = 0;
    float lc_face = 0.0;
    float lc_bulk = 1.0;
    float sky_occ = 0.0;
    int i_20 = 0;
    bool local_105 = false;
    float den = 0.0;
    vec4 sd = vec4(0.0);
    bool local_106 = false;
    bool local_107 = false;
    bool local_108 = false;
    vec3 alb = vec3(0.0);
    vec3 c_21 = vec3(0.0);
    bool local_109 = false;
    bool local_110 = false;
    float t0_ = 0.0;
    float t1_ = 0.0;
    float tr_2 = 1.0;
    vec3 acc_3 = vec3(0.0);
    int i_21 = 0;
    bool local_111 = false;
    float ylo = 0.0;
    float yhi = 0.0;
    vec4 loc_1 = vec4(0.0, 0.0, 0.0, 1.0);
    float t0_1 = 0.0;
    float t1_1 = 0.0;
    bool local_112 = false;
    bool local_113 = false;
    vec2 seg[3] = vec2[3](vec2(0.0), vec2(0.0), vec2(0.0));
    int ns[3] = int[3](14, 0, 0);
    bool local_114 = false;
    float tr_3 = 1.0;
    vec3 acc_4 = vec3(0.0);
    int order[3] = int[3](0, 2, 1);
    int si = 0;
    bool local_115 = false;
    bool local_116 = false;
    int i_22 = 0;
    vec3 gr = vec3(0.0);
    bool local_117 = false;
    bool local_118 = false;
    bool local_119 = false;
    bool local_120 = false;
    bool local_121 = false;
    float Ih = 0.0;
    vec3 segA = vec3(0.0);
    vec3 segB = vec3(0.0);
    bool local_122 = false;
    bool local_123 = false;
    bool local_124 = false;
    bool local_125 = false;
    bool local_126 = false;
    vec3 c_22 = vec3(0.0);
    bool local_127 = false;
    float near = 0.0;
    float near_hi = 0.0;
    bool local_128 = false;
    bool local_129 = false;
    float low = 0.0;
    int i_23 = 0;
    bool local_130 = false;
    bool local_131 = false;
    bool local_132 = false;
    bool local_133 = false;
    bool local_134 = false;
    bool local_135 = false;
    float cov = 0.0;
    float smk = 0.0;
    vec3 hot_2 = vec3(0.0);
    float low_1 = 0.0;
    int i_24 = 0;
    PlChunk ch_1 = PlChunk(vec3(0.0), vec3(0.0), 0.0, 0.0);
    bool local_136 = false;
    bool local_137 = false;
    bool local_138 = false;
    bool local_139 = false;
    bool local_140 = false;
    float keep = 1.0;
    float shine = 0.0;
    uint i_25 = 0u;
    uint j_3 = 0u;
    bool local_141 = false;
    bool local_142 = false;
    bool local_143 = false;
    bool local_144 = false;
    float up_t = up_e.x;
    uv_13 = in_1.uv;
    float _e7 = rd_clock();
    vec4 _e10 = _group_0_binding_4_fs.camera_position;
    vec3 cam_8 = _e10.xyz;
    float _e12 = intensity_v();
    float _e13 = seed_v();
    uint seed_23 = uint(_e13);
    float _e18 = _group_0_binding_4_fs.view_params.w;
    float _e22 = _group_0_binding_4_fs.resolution.y;
    float px_a_1 = (_e18 / _e22);
    vec2 _e24 = anchor_xz();
    float _e25 = block_y();
    float gy_1 = (_e25 + 1.0);
    vec3 C_7 = (vec3(_e24.x, gy_1, _e24.y) - cam_8);
    float _e32 = pl_g0_();
    vec3 C_8 = (C_7 + vec3(0.0, _e32, 0.0));
    vec3 Rax = (vec3((floor(_e24.x) + 0.5), gy_1, (floor(_e24.y) + 0.5)) - cam_8);
    float _e51 = _group_0_binding_4_fs.mod_params[3].x;
    float _e56 = _group_0_binding_4_fs.mod_params[3].y;
    float _e61 = _group_0_binding_4_fs.mod_params[3].z;
    vec3 me_3 = (vec3(_e51, _e56, _e61) - cam_8);
    float dme_3 = length((me_3 - C_7).xz);
    vec4 _e69 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = _e69.xyz;
    float day_2 = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    float sun_up = smoothstep(-0.12, 0.06, sun_2.y);
    float warm = ((1.0 - smoothstep(0.02, 0.4, sun_2.y)) * smoothstep(-0.2, -0.02, sun_2.y));
    float moon = smoothstep(-0.02, -0.2, sun_2.y);
    vec3 L_1 = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    if (false) {
        vec4 _e112 = _group_0_binding_4_fs.resolution;
        ivec2 full = ivec2(_e112.xy);
        ivec2 q_30 = (ivec2(floor(in_1.position.xy)) * 2);
        ivec2 q1_2 = min((q_30 + ivec2(1)), (full - ivec2(1)));
        vec4 _e134 = _group_0_binding_4_fs.resolution;
        float _e137 = depth_at(((vec2(q_30) + vec2(0.5)) * _e134.zw));
        vec4 _e148 = _group_0_binding_4_fs.resolution;
        float _e151 = depth_at(((vec2(float(q1_2.x), float(q_30.y)) + vec2(0.5)) * _e148.zw));
        vec4 _e162 = _group_0_binding_4_fs.resolution;
        float _e165 = depth_at(((vec2(float(q_30.x), float(q1_2.y)) + vec2(0.5)) * _e162.zw));
        vec4 _e172 = _group_0_binding_4_fs.resolution;
        float _e175 = depth_at(((vec2(q1_2) + vec2(0.5)) * _e172.zw));
        ivec2 hq_2 = ivec2(floor(in_1.position.xy));
        d_8 = ((((hq_2.x + hq_2.y) & 1) == 0) ? max(max(_e137, _e151), max(_e165, _e175)) : min(min(_e137, _e151), min(_e165, _e175)));
        vec4 _e200 = _group_0_binding_4_fs.resolution;
        uv_13 = ((vec2(q_30) + vec2(1.0)) * _e200.zw);
    } else {
        vec2 _e203 = uv_13;
        float _e204 = depth_at(_e203);
        d_8 = _e204;
    }
    float _e205 = d_8;
    bool _e206 = is_sky(_e205);
    vec2 _e207 = uv_13;
    float _e208 = d_8;
    vec3 _e211 = world_offset(_e207, (_e206 ? 0.5 : _e208));
    float scene_len_3 = (!(_e206) ? length(_e211) : 1000000000.0);
    vec2 _e216 = uv_13;
    vec3 _e218 = world_offset(_e216, RAY_DEPTH);
    vec3 rd_12 = normalize(_e218);
    vec2 _e222 = uv_13;
    vec4 _e224 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e222)), 0.0);
    vec3 _e226 = srgb_to_linear(_e224.xyz);
    scene = _e226;
    float fade = (1.0 - smoothstep(52.0, PL_LEN, _e7));
    float a_29 = (_e7 - PL_HIT);
    int _e235 = pl_n();
    bool have = (_e235 > 1);
    float u_24 = clamp(((_e7 - PL_SEEN) / 6.0), 0.0, 1.0);
    if (have) {
        local_80 = (_e7 > 0.9);
    } else {
        local_80 = false;
    }
    bool _e248 = local_80;
    if (_e248) {
        local_81 = (_e7 < PL_HIT);
    } else {
        local_81 = false;
    }
    bool falling = local_81;
    float I_fall = (smoothstep(0.9, 1.5, _e7) * (0.6 + (3.4 * pow(u_24, 4.0))));
    float I_post = ((a_29 > 0.0) ? ((0.3 + (0.7 * exp((-(a_29) / 10.0)))) * fade) : 0.0);
    float burst = ((a_29 > 0.0) ? exp((-(a_29) / 0.9)) : 0.0);
    float _e286 = rd_nose_y(_e7);
    vec3 N_3 = (Rax + vec3(0.0, _e286, 0.0));
    float _e291 = rd_top_end();
    vec3 Ssrc = ((_e7 < PL_HIT) ? (N_3 + vec3(0.0, 1.0, 0.0)) : (Rax + vec3(0.0, (_e291 - 1.0), 0.0)));
    vec3 _e306 = scene;
    col_6 = _e306;
    if (true) {
        vec2 _e309 = uv_13;
        wuv = _e309;
        if (!(_e206)) {
            local_82 = (a_29 > 0.0);
        } else {
            local_82 = false;
        }
        bool _e321 = local_82;
        if (_e321) {
            local_83 = (a_29 < 5.0);
        } else {
            local_83 = false;
        }
        bool _e327 = local_83;
        if (_e327) {
            vec3 p_29 = (_e211 - C_7);
            float r_19 = length(p_29.xz);
            vec2 _e331 = rd_ripple(r_19, a_29);
            vec2 rh = (_e331 * _e12);
            if ((abs(rh.x) > 0.02)) {
                vec3 _e342 = project_rel((_e211 - vec3(0.0, rh.x, 0.0)));
                vec2 _e343 = wuv;
                vec2 _e345 = uv_13;
                wuv = (_e343 + (_e342.xy - _e345));
                vec3 nr = normalize(vec3(((-(rh.y) * p_29.x) / max(r_19, 1.0)), 1.0, ((-(rh.y) * p_29.z) / max(r_19, 1.0))));
                float l0_3 = (0.3 + (0.7 * max(L_1.y, 0.0)));
                shade = (((0.3 + (0.7 * max(dot(nr, L_1), 0.0))) / l0_3) * (1.0 + (1.2 * (dot(nr, -(rd_12)) - max(-(rd_12.y), 0.0)))));
                lift = (max(rh.x, 0.0) * 0.05);
            }
        }
        if (falling) {
            vec3 _e406 = pl_ray_seg(rd_12, N_3, (N_3 + vec3(0.0, 261.0, 0.0)), 0.0, 1.0);
            if ((_e406.y < scene_len_3)) {
                float _e409 = hs_1;
                hs_1 = (_e409 + (((exp((-(_e406.x) / (9.3 + (4.0 * _e406.z)))) * (0.4 + (0.6 * u_24))) * 4.0) * (1.0 - (0.6 * _e406.z))));
            }
        }
        if ((a_29 > 0.0)) {
            float _e440 = rd_top_end();
            vec3 _e449 = pl_ray_seg(rd_12, (Rax + vec3(0.0, -50.0, 0.0)), (Rax + vec3(0.0, (_e440 + 25.0), 0.0)), 0.0, 1.0);
            if ((_e449.y < (scene_len_3 + 2.0))) {
                float _e454 = hs_1;
                hs_1 = (_e454 + ((((0.3 + (0.7 * exp((-(a_29) / 12.0)))) * exp(-(pow((_e449.x / 20.0), 2.0)))) * 3.5) * fade));
            }
        }
        float _e475 = hs_1;
        if ((_e475 > 0.02)) {
            vec2 _e478 = wuv;
            vec2 _e481 = rd_haze(in_1.position.xy, _e7);
            float _e482 = hs_1;
            vec4 _e487 = _group_0_binding_4_fs.resolution;
            wuv = (_e478 + (((_e481 * _e482) * _e12) * _e487.zw));
        }
        vec2 _e491 = wuv;
        vec2 _e492 = uv_13;
        if (any(notEqual(_e491, _e492))) {
            vec2 _e497 = wuv;
            vec4 _e504 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(clamp(_e497, vec2(0.0), vec2(1.0)))), 0.0);
            vec3 _e506 = srgb_to_linear(_e504.xyz);
            col_6 = _e506;
            vec3 _e507 = col_6;
            scene = _e507;
        }
        vec3 _e508 = col_6;
        float _e509 = shade;
        float _e518 = lift;
        col_6 = ((_e508 * clamp(_e509, 0.4, 1.8)) + ((vec3(0.55, 0.5, 0.42) * _e518) * (0.3 + (0.7 * day_2))));
    }
    if (true) {
        local_84 = !(_e206);
    } else {
        local_84 = false;
    }
    bool _e537 = local_84;
    if (_e537) {
        local_85 = (_e7 > PL_HIT);
    } else {
        local_85 = false;
    }
    bool _e543 = local_85;
    if (_e543) {
        local_86 = (_e7 < 13.0);
    } else {
        local_86 = false;
    }
    bool _e549 = local_86;
    if (_e549) {
        float rfr = (PL_V * (_e7 - PL_HIT));
        float rs_4 = length((_e211 - C_7).xz);
        float e_14 = (rfr - rs_4);
        float gust = (exp(-(pow((e_14 / 14.0), 2.0))) + ((0.4 * exp((-(max(e_14, 0.0)) / 50.0))) * step(0.0, e_14)));
        float _e577 = scene.y;
        float _e579 = scene.x;
        if ((_e577 > (_e579 * 1.1))) {
            float _e586 = scene.y;
            float _e588 = scene.z;
            local_87 = (_e586 > (_e588 * 1.05));
        } else {
            local_87 = false;
        }
        bool green_1 = local_87;
        if ((gust > 0.03)) {
            local_88 = green_1;
        } else {
            local_88 = false;
        }
        bool _e599 = local_88;
        if (_e599) {
            float _e603 = _group_0_binding_4_fs.resolution.y;
            float _e607 = _group_0_binding_4_fs.view_params.w;
            float fpx0_ = (_e603 / (2.0 * tan((_e607 * 0.5))));
            float amp_1 = (min(((0.45 * fpx0_) / max(scene_len_3, 1.0)), 7.0) * gust);
            float ph_2 = dot(floor((in_1.position.xy / vec2(6.0))), vec2(0.37, 0.71));
            vec2 off_2 = (vec2(sin(((_e7 * 29.0) + (ph_2 * 5.0))), cos(((_e7 * 23.0) + (ph_2 * 3.0)))) * amp_1);
            vec2 _e648 = uv_13;
            vec4 _e651 = _group_0_binding_4_fs.resolution;
            vec4 _e656 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e648 + (off_2 * _e651.zw)))), 0.0);
            vec3 _e658 = srgb_to_linear(_e656.xyz);
            if ((_e658.y > (_e658.x * 1.1))) {
                local_89 = (_e658.y > (_e658.z * 1.05));
            } else {
                local_89 = false;
            }
            bool _e672 = local_89;
            if (_e672) {
                col_6 = _e658;
            }
        }
    }
    vec4 _e675 = _group_0_binding_4_fs.sky_color;
    vec3 _e677 = srgb_to_linear(_e675.xyz);
    skyl = _e677;
    bool loop_init_19 = true;
    while(true) {
        if (!loop_init_19) {
            int _e707 = s_5;
            s_5 = (_e707 + 1);
        }
        loop_init_19 = false;
        int _e683 = s_5;
        if ((_e683 < 3)) {
        } else {
            break;
        }
        {
            int _e686 = s_5;
            vec2 su_2 = vec2((0.2 + (0.3 * float(_e686))), 0.04);
            float _e694 = depth_at(su_2);
            bool _e695 = is_sky(_e694);
            if (_e695) {
                vec3 _e696 = skyl;
                vec4 _e700 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(su_2)), 0.0);
                vec3 _e702 = srgb_to_linear(_e700.xyz);
                skyl = (_e696 + _e702);
                float _e704 = nsk;
                nsk = (_e704 + 1.0);
            }
        }
    }
    vec3 _e710 = skyl;
    float _e711 = nsk;
    skyl = (_e710 / vec3(_e711));
    vec3 _e718 = skyl;
    vec3 amb = mix(vec3(0.03, 0.035, 0.05), ((_e718 * 0.85) + vec3(0.04)), day_2);
    vec3 sunc = ((mix(vec3(1.35, 1.24, 1.06), mix(vec3(1.5, 0.68, 0.3), vec3(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun_2.y)), warm) * sun_up) + (vec3(0.07, 0.09, 0.14) * moon));
    vec4 _e752 = _group_0_binding_4_fs.fog_color;
    vec3 _e754 = srgb_to_linear(_e752.xyz);
    vec3 _e759 = skyl;
    vec3 haze_c = mix(vec3(0.02, 0.025, 0.04), (_e759 * 1.05), day_2);
    float night = (1.0 + (1.2 * (1.0 - day_2)));
    vec3 Pb = (C_8 + vec3(0.0, 0.0, 0.0));
    if (true) {
        local_90 = (a_29 > 0.0);
    } else {
        local_90 = false;
    }
    bool _e780 = local_90;
    if (_e780) {
        local_91 = (a_29 < 5.0);
    } else {
        local_91 = false;
    }
    bool _e786 = local_91;
    if (_e786) {
        float Rs = (PL_V * a_29);
        float bq = dot(rd_12, Pb);
        float cq = (dot(Pb, Pb) - (Rs * Rs));
        float disc_1 = ((bq * bq) - cq);
        if ((disc_1 > 0.0)) {
            float sq = sqrt(disc_1);
            th = (bq - sq);
            float _e800 = th;
            if ((_e800 < 0.0)) {
                th = (bq + sq);
            }
            float _e804 = th;
            vec3 hp = (rd_12 * _e804);
            float _e806 = th;
            if ((_e806 > 0.0)) {
                float _e811 = th;
                local_92 = (_e811 < (scene_len_3 + 4.0));
            } else {
                local_92 = false;
            }
            bool _e816 = local_92;
            if (_e816) {
                local_93 = (hp.y > (C_8.y - 4.0));
            } else {
                local_93 = false;
            }
            bool _e825 = local_93;
            if (_e825) {
                float edge_3 = exp((-(sq) / ((0.03 * Rs) + 5.0)));
                float sf = ((1.0 - smoothstep(2.0, 5.0, a_29)) * _e12);
                vec3 _e839 = project_rel(Pb);
                vec2 _e840 = uv_13;
                dirs = (_e840 - _e839.xy);
                if ((_e839.z < 0.0)) {
                    vec2 _e847 = dirs;
                    dirs = -(_e847);
                }
                vec2 _e849 = dirs;
                vec2 off_3 = ((normalize((_e849 + vec2(1e-5))) * ((0.016 * edge_3) + (0.003 * exp((-(sq) / (0.25 * Rs)))))) * sf);
                vec2 _e868 = uv_13;
                vec4 _e871 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e868 - off_3))), 0.0);
                vec3 _e873 = srgb_to_linear(_e871.xyz);
                vec3 _e874 = col_6;
                col_6 = mix(_e874, _e873, (clamp(((edge_3 * 4.0) + 0.5), 0.0, 1.0) * sf));
                vec3 _e882 = col_6;
                col_6 = (_e882 + ((((RD_WGOLD * ((0.3 * edge_3) + (0.04 * exp((-(sq) / (0.3 * Rs)))))) * exp((-(a_29) / 0.8))) * sf) * (0.3 + (0.7 * day_2))));
            }
        }
    }
    if (true) {
        local_94 = !(_e206);
    } else {
        local_94 = false;
    }
    bool _e912 = local_94;
    if (_e912) {
        if (falling) {
            vec3 v_9 = (_e211 - N_3);
            float dl_1 = length(v_9);
            float Il = ((0.04 + (1.6 * pow(u_24, 6.0))) * night);
            vec3 _e922 = col_6;
            vec3 _e923 = scene;
            float _e931 = rd_beams((v_9 / vec3(max(dl_1, 1.0))), _e7);
            col_6 = (_e922 + (((((_e923 * RD_WGOLD) * Il) * (0.45 + (1.1 * _e931))) / vec3((1.0 + pow((dl_1 / 90.0), 2.0)))) * _e12));
        }
        if ((a_29 > 0.0)) {
            vec3 p_30 = (_e211 - Rax);
            float rho_4 = length(p_30.xz);
            float fl_1 = (((4.0 * exp((-(a_29) / 0.12))) + (1.0 * exp((-(a_29) / 0.6)))) + (0.12 * exp((-(a_29) / 3.0))));
            float dl_2 = length((_e211 - (C_8 + vec3(0.0, 3.0, 0.0))));
            vec3 _e979 = col_6;
            vec3 _e980 = scene;
            col_6 = (_e979 + ((((((_e980 * mix(vec3(2.4, 1.9200001, 1.2), vec3(3.0, 3.1, 3.4), exp((-(a_29) / 0.15)))) * fl_1) * 0.8) / vec3((1.0 + pow((dl_2 / 140.0), 2.0)))) * _e12) * fade));
            float depth_4 = -(p_30.y);
            if ((depth_4 > 20.0)) {
                local_95 = (rho_4 < 55.0);
            } else {
                local_95 = false;
            }
            bool _e1018 = local_95;
            if (_e1018) {
                float Tc = exp((-(a_29) / 8.0));
                float m_10 = (smoothstep(30.0, 47.0, depth_4) * exp(-(pow((rho_4 / 16.0), 2.0))));
                vec3 _e1033 = col_6;
                vec3 _e1039 = rd_heat((Tc * (0.35 + (0.65 * m_10))));
                col_6 = (_e1033 + ((((_e1039 * m_10) * 1.6) * _e12) * fade));
                float lf_1 = length((p_30 - vec3(0.0, -50.0, 0.0)));
                vec3 _e1052 = col_6;
                vec3 _e1053 = scene;
                col_6 = (_e1052 + (((((_e1053 * vec3(2.2, 1.3, 0.5)) * ((Tc * 1.5) + 0.1)) / vec3((1.0 + pow((lf_1 / 22.0), 2.0)))) * _e12) * fade));
            }
            if ((rho_4 < 7.1000004)) {
                float _e1080 = rd_top_end();
                local_96 = (p_30.y > (_e1080 - RD_L));
            } else {
                local_96 = false;
            }
            bool _e1085 = local_96;
            if (_e1085) {
                float _e1089 = rd_top_end();
                local_97 = (p_30.y < (_e1089 + 0.7));
            } else {
                local_97 = false;
            }
            bool _e1094 = local_97;
            if (_e1094) {
                float bands_1 = (0.03 + (0.9 * pow((0.5 + (0.5 * sin(((p_30.y * 0.8) - (_e7 * 2.6))))), 16.0)));
                float _e1112 = rd_top_end();
                float _e1115 = rd_top_end();
                float tip = smoothstep((_e1112 - 2.0), _e1115, p_30.y);
                vec3 _e1118 = col_6;
                col_6 = ((_e1118 * (1.0 - (0.4 * (1.0 - tip)))) + ((((RD_GOLD * (bands_1 + (1.2 * tip))) * I_post) * night) * _e12));
            }
            vec3 q_31 = (_e211 - C_7);
            float r_20 = length(q_31.xz);
            if ((a_29 > 0.8)) {
                local_98 = (a_29 < 30.0);
            } else {
                local_98 = false;
            }
            bool _e1145 = local_98;
            if (_e1145) {
                local_99 = (r_20 > 48.0);
            } else {
                local_99 = false;
            }
            bool _e1151 = local_99;
            if (_e1151) {
                local_100 = (r_20 < 230.0);
            } else {
                local_100 = false;
            }
            bool _e1157 = local_100;
            if (_e1157) {
                local_101 = (abs(q_31.y) < 45.0);
            } else {
                local_101 = false;
            }
            bool _e1165 = local_101;
            if (_e1165) {
                vec2 cell_2 = floor((q_31.xz / vec2(2.0)));
                float _e1177 = hash21_((cell_2 + vec2(float((seed_23 % 97u)), 3.0)));
                float dens_2 = (0.2 * exp((-((r_20 - 55.0)) / 45.0)));
                if ((_e1177 < dens_2)) {
                    float _e1193 = hash21_((cell_2 + vec2(3.1)));
                    float _e1197 = hash21_((cell_2 + vec2(7.7)));
                    vec2 ctr = (((cell_2 + vec2(0.25)) + (0.5 * vec2(_e1193, _e1197))) * 2.0);
                    float _e1212 = hash21_((cell_2 + vec2(1.7)));
                    float tl = ((1.0 + ((r_20 - 48.0) / 55.0)) + (1.5 * _e1212));
                    float age = (a_29 - tl);
                    if ((age > 0.0)) {
                        float _e1222 = hash21_((cell_2 + vec2(9.1)));
                        float sz_2 = (0.35 + (0.6 * _e1222));
                        float spot = (1.0 - smoothstep((sz_2 * 0.35), sz_2, length((q_31.xz - ctr))));
                        vec3 _e1235 = col_6;
                        vec3 _e1244 = rd_heat(((0.5 * exp((-(age) / 4.0))) + 0.05));
                        col_6 = (_e1235 + (((((_e1244 * spot) * exp((-(age) / 6.0))) * 2.2) * _e12) * fade));
                    }
                }
            }
        }
    }
    if (true) {
        vec3 _e1257 = col_6;
        col_6 = ((_e1257 * up_1.w) + up_1.xyz);
    }
    col_t = (true ? up_t : 1000000000.0);
    if (false) {
        local_102 = have;
    } else {
        local_102 = false;
    }
    bool _e1270 = local_102;
    if (_e1270) {
        float _e1281 = ign((in_1.position.xy + vec2((fract((_e7 * 7.0)) * 37.0), 0.0)));
        if ((a_29 > 0.0)) {
            local_103 = (a_29 < 13.0);
        } else {
            local_103 = false;
        }
        bool _e1289 = local_103;
        if (_e1289) {
            float heat = exp((-(a_29) / 0.25));
            float glow_2 = exp((-(a_29) / 0.6));
            PlCol _e1298 = pl_column(a_29, C_8);
            cl = _e1298;
            float _e1301 = cl.hc;
            vec3 _e1306 = pl_wind();
            vec3 ctop = ((C_8 + vec3(0.0, _e1301, 0.0)) + (_e1306 * a_29));
            vec3 _e1316 = pl_ray_seg(rd_12, (C_8 - vec3(0.0, 20.0, 0.0)), ctop, 0.0, 1.0);
            float _e1319 = cl.sr.z;
            float _e1321 = cl.rt;
            float _e1325 = cl.surge.x;
            float _e1328 = cl.surge.y;
            vec3 _e1335 = pl_wind();
            float crad = (((max(max(_e1319, _e1321), (_e1325 + _e1328)) + PL_DM) + 30.0) + ((0.2 * length(_e1335)) * a_29));
            vec3 _e1342 = cl.lo;
            vec3 _e1344 = cl.hi;
            vec2 _e1345 = pl_box(rd_12, _e1342, _e1344);
            float t1_2 = min(_e1345.y, scene_len_3);
            if ((_e1316.x < crad)) {
                local_104 = (t1_2 > _e1345.x);
            } else {
                local_104 = false;
            }
            bool _e1355 = local_104;
            if (_e1355) {
                t_7 = _e1345.x;
                float ph_3 = (0.8 + ((0.5 + (1.6 * warm)) * pow(clamp(dot(rd_12, L_1), 0.0, 1.0), 5.0)));
                float soft_1 = smoothstep(PL_SOFT0_, PL_SOFT1_, a_29);
                float thin = (((0.42 - (0.2 * smoothstep(1.0, 6.0, a_29))) * exp((-(max((a_29 - PL_SOFT0_), 0.0)) / 5.0))) * (1.0 - smoothstep(8.5, 13.0, a_29)));
                vec3 sootc = mix(vec3(0.58, 0.55, 0.5), vec3(0.7, 0.68, 0.65), smoothstep(3.0, 10.0, a_29));
                bool loop_init_20 = true;
                while(true) {
                    if (!loop_init_20) {
                        int _e1906 = i_20;
                        i_20 = (_e1906 + 1);
                    }
                    loop_init_20 = false;
                    int _e1425 = i_20;
                    if ((_e1425 < 52)) {
                    } else {
                        break;
                    }
                    {
                        float _e1428 = t_7;
                        if (!((_e1428 > t1_2))) {
                            float _e1433 = tr_1;
                            local_105 = (_e1433 < 0.04);
                        } else {
                            local_105 = true;
                        }
                        bool _e1437 = local_105;
                        if (_e1437) {
                            break;
                        }
                        float _e1438 = t_7;
                        vec3 p_31 = (rd_12 * _e1438);
                        vec2 _e1440 = pl_col_base2_(cl, p_31);
                        float d0_1 = _e1440.x;
                        if ((d0_1 > 40.0)) {
                            float _e1444 = t_7;
                            t_7 = (_e1444 + (((d0_1 - PL_DM) - 4.0) * 0.52));
                            continue;
                        }
                        float _e1456 = t_7;
                        float st = ((max((6.0 + (4.0 * soft_1)), (_e1456 * 0.012)) * (0.75 + (0.5 * _e1281))) * (1.0 + (1.5 * (1.0 - (thin / 0.42)))));
                        den = 0.0;
                        sd = vec4(d0_1, 0.5, 4.0, 0.5);
                        if ((d0_1 < -32.0)) {
                            sd = vec4(d0_1, 0.45, 4.0, 0.5);
                            den = thin;
                        } else {
                            if ((d0_1 < 30.0)) {
                                vec4 _e1491 = pl_col_sdf(cl, p_31, d0_1, (soft_1 < 0.5));
                                sd = _e1491;
                                float _e1493 = sd.x;
                                float _e1496 = sd.z;
                                float ramp = clamp((-(_e1493) / (_e1496 + (30.0 * soft_1))), 0.0, 1.0);
                                float _e1503 = sd.w;
                                den = ((ramp * mix(clamp((0.15 + (1.7 * _e1503)), 0.0, 1.0), 1.0, (ramp * ramp))) * thin);
                            }
                        }
                        float _e1524 = cl.sr.x;
                        float _e1529 = cl.sr.x;
                        float sw_2 = ((1.0 - smoothstep(15.0, 45.0, (p_31.y - C_8.y))) * smoothstep((0.8 * _e1524), (1.6 * _e1529), length((p_31 - C_8).xz)));
                        float _e1537 = den;
                        float _e1544 = cl.hc;
                        float _e1546 = cl.rt;
                        float _e1551 = cl.hc;
                        float _e1553 = cl.rt;
                        den = ((_e1537 * (1.0 - (0.7 * sw_2))) * (1.0 - (0.65 * smoothstep((_e1544 - (0.5 * _e1546)), (_e1551 + (1.2 * _e1553)), (p_31.y - C_8.y)))));
                        if ((soft_1 > 0.0)) {
                            float _e1570 = den;
                            local_106 = (_e1570 > 0.002);
                        } else {
                            local_106 = false;
                        }
                        bool _e1574 = local_106;
                        if (_e1574) {
                            vec3 _e1578 = pl_wind();
                            float _e1589 = gnoise3_(((((p_31 + cam_8) * 0.071428575) - (_e1578 * (a_29 * 0.09))) + vec3(0.0, (-0.05 * a_29), 0.0)));
                            float _e1590 = den;
                            den = (_e1590 * mix(1.0, clamp((0.2 + (1.6 * _e1589)), 0.0, 1.0), soft_1));
                        }
                        float _e1599 = den;
                        if ((_e1599 > 0.002)) {
                            int _e1602 = nl_2;
                            if (!((_e1602 == 0))) {
                                float _e1608 = tr_1;
                                if ((_e1608 > 0.3)) {
                                    int _e1613 = nl_2;
                                    local_108 = ((_e1613 % 3) == 0);
                                } else {
                                    local_108 = false;
                                }
                                bool _e1619 = local_108;
                                local_107 = _e1619;
                            } else {
                                local_107 = true;
                            }
                            bool _e1621 = local_107;
                            if (_e1621) {
                                vec3 fp_4 = (p_31 + (L_1 * 6.0));
                                vec2 _e1625 = pl_col_base2_(cl, fp_4);
                                vec4 _e1628 = pl_col_sdf(cl, fp_4, _e1625.x, false);
                                float _e1631 = sd.x;
                                lc_face = (_e1628.x - _e1631);
                                float _e1636 = pl_col_base(cl, (p_31 + (L_1 * 14.0)));
                                float s1_1 = clamp(((8.0 - _e1636) / 26.0), 0.0, 1.0);
                                float _e1645 = pl_col_base(cl, (p_31 + (L_1 * 40.0)));
                                float s2_ = clamp(((8.0 - _e1645) / 36.0), 0.0, 1.0);
                                lc_bulk = exp((-(((s1_1 * 10.0) + (s2_ * 18.0))) * 0.3));
                                float _e1665 = pl_col_base(cl, (p_31 + vec3(0.0, 50.0, 0.0)));
                                sky_occ = clamp(((10.0 - _e1665) / 50.0), 0.0, 1.0);
                            }
                            int _e1671 = nl_2;
                            nl_2 = (_e1671 + 1);
                            float _e1674 = lc_face;
                            float lam = mix(clamp((0.25 + (_e1674 / 6.0)), 0.0, 1.0), 0.65, soft_1);
                            float _e1682 = lc_bulk;
                            float tsun = (mix(_e1682, 0.7, soft_1) * lam);
                            float _e1690 = cl.hc;
                            float _e1692 = cl.rt;
                            float hy_3 = clamp(((p_31.y - C_8.y) / max((_e1690 + _e1692), 1.0)), 0.0, 1.0);
                            float deep = clamp((-(d0_1) / 50.0), 0.0, 1.0);
                            float _e1703 = sd.y;
                            float _e1713 = sky_occ;
                            float ao = mix((((0.55 + (0.45 * _e1703)) * (1.0 - (0.6 * deep))) * (1.0 - (0.6 * _e1713))), 0.75, soft_1);
                            float _e1722 = sd.w;
                            float _e1730 = sd.y;
                            float mv = ((0.9 + (0.2 * (_e1722 - 0.5))) + (0.25 * (_e1730 - 0.5)));
                            alb = (mix(vec3(0.4, 0.36, 0.31), sootc, smoothstep(0.05, 0.5, hy_3)) * mv);
                            vec3 _e1746 = alb;
                            alb = (_e1746 * (1.0 - (0.3 * sw_2)));
                            vec3 _e1752 = skyl;
                            vec3 _e1753 = skyl;
                            vec3 skyg = (mix(mix(_e1752, vec3(dot(_e1753, vec3(0.2126, 0.7152, 0.0722))), 0.45), _e754, 0.15) * (1.0 - (0.35 * warm)));
                            vec3 _e1769 = alb;
                            c_21 = (_e1769 * (((skyg * ((0.75 * ao) * (0.35 + (0.65 * hy_3)))) + (((vec3(0.3, 0.26, 0.2) * day_2) * (1.0 - (0.6 * warm))) * ao)) + ((sunc * vec3(0.95, 0.85, 0.72)) * ((1.05 * tsun) * ph_3))));
                            float low_3 = exp((-(max((p_31.y - C_8.y), 0.0)) / (10.0 + (8.0 * a_29))));
                            float _e1825 = sd.y;
                            float en = ((((((heat * 6.0) + (glow_2 * 0.6)) + (0.25 * I_post)) * low_3) * night) * (0.4 + (0.6 * (1.0 - _e1825))));
                            vec3 tcol = mix(vec3(2.4, 1.6, 0.7), vec3(3.4, 3.2, 3.0), heat);
                            vec3 _e1842 = c_21;
                            c_21 = ((_e1842 * (1.0 - clamp((en * 0.6), 0.0, 1.0))) + ((tcol * en) * 0.5));
                            float _e1853 = den;
                            float al_1 = (1.0 - exp(((-(_e1853) * 0.32) * st)));
                            vec3 _e1861 = acc_2;
                            float _e1862 = tr_1;
                            vec3 _e1864 = c_21;
                            acc_2 = (_e1861 + ((_e1862 * al_1) * _e1864));
                            float _e1867 = tmid;
                            float _e1868 = tr_1;
                            float _e1870 = t_7;
                            tmid = (_e1867 + ((_e1868 * al_1) * _e1870));
                            float _e1873 = wmid;
                            float _e1874 = tr_1;
                            wmid = (_e1873 + (_e1874 * al_1));
                            float _e1877 = tr_1;
                            tr_1 = (_e1877 * (1.0 - al_1));
                        }
                        float _e1881 = t_7;
                        float _e1883 = sd.x;
                        int _e1890 = i_20;
                        float _e1901 = sd.x;
                        t_7 = (_e1881 + ((_e1901 > 0.0) ? max((0.55 * _e1883), (((0.12 * st) + 0.25) * min((1.0 + (0.06 * float(_e1890))), 2.5))) : st));
                    }
                }
                float _e1909 = tr_1;
                if ((_e1909 < 0.999)) {
                    float _e1912 = tmid;
                    float _e1913 = wmid;
                    float dist = (_e1912 / max(_e1913, 0.0001));
                    float _e1917 = tr_1;
                    if ((_e1917 < 0.5)) {
                        col_t = dist;
                    }
                    vec3 _e1920 = acc_2;
                    float _e1921 = tr_1;
                    vec3 ccol = mix((_e1920 / vec3(max((1.0 - _e1921), 0.0001))), haze_c, ((1.0 - exp((-(dist) / 4000.0))) * 0.75));
                    if (false) {
                        vec3 _e1938 = col_6;
                        float _e1939 = tr_1;
                        col_6 = mix(_e1938, ccol, (((1.0 - _e1939) * _e12) * fade));
                    } else {
                        float _e1945 = tr_1;
                        pl_over(hc, ccol, (((1.0 - _e1945) * _e12) * fade));
                    }
                }
            }
        }
        if ((a_29 > 0.0)) {
            local_109 = (a_29 < 6.3333335);
        } else {
            local_109 = false;
        }
        bool _e1957 = local_109;
        if (_e1957) {
            float H_3 = (((RD_JV * min(a_29, 3.1666667)) - ((30.0 * min(a_29, 3.1666667)) * min(a_29, 3.1666667))) - (30.0 * pow(max((a_29 - 3.1666667), 0.0), 2.0)));
            float Rb = (((3.0 + (a_29 * 6.2)) + (7.0 * max((a_29 - 3.1666667), 0.0))) + 4.0);
            vec2 o_11 = -(Rax.xz);
            float aa = max(dot(rd_12.xz, rd_12.xz), 1e-8);
            float bb = dot(rd_12.xz, o_11);
            float cc = (dot(o_11, o_11) - (Rb * Rb));
            float disc_2 = ((bb * bb) - (aa * cc));
            if ((disc_2 > 0.0)) {
                local_110 = (H_3 > 0.0);
            } else {
                local_110 = false;
            }
            bool _e2014 = local_110;
            if (_e2014) {
                t0_ = ((-(bb) - sqrt(disc_2)) / aa);
                t1_ = ((-(bb) + sqrt(disc_2)) / aa);
                float ylo_1 = (Rax.y - 4.0);
                float yhi_1 = ((Rax.y + H_3) + 4.0);
                if ((abs(rd_12.y) > 1e-5)) {
                    float ya_2 = (ylo_1 / rd_12.y);
                    float yb_1 = (yhi_1 / rd_12.y);
                    float _e2040 = t0_;
                    t0_ = max(_e2040, min(ya_2, yb_1));
                    float _e2043 = t1_;
                    t1_ = min(_e2043, max(ya_2, yb_1));
                }
                float _e2046 = t0_;
                t0_ = max(_e2046, 0.0);
                float _e2049 = t1_;
                float _e2050 = col_t;
                t1_ = min(_e2049, min(scene_len_3, (_e2050 + 20.0)));
                float _e2055 = t1_;
                float _e2056 = t0_;
                if ((_e2055 > _e2056)) {
                    float _e2064 = t1_;
                    float _e2065 = t0_;
                    float dt_2 = ((_e2064 - _e2065) / float(20));
                    bool loop_init_21 = true;
                    while(true) {
                        if (!loop_init_21) {
                            int _e2140 = i_21;
                            i_21 = (_e2140 + 1);
                        }
                        loop_init_21 = false;
                        int _e2071 = i_21;
                        if ((_e2071 < 20)) {
                        } else {
                            break;
                        }
                        {
                            float _e2073 = t0_;
                            int _e2074 = i_21;
                            vec3 p_32 = ((rd_12 * (_e2073 + ((float(_e2074) + _e1281) * dt_2))) - Rax);
                            if ((p_32.y > (H_3 + 2.0))) {
                                continue;
                            }
                            vec2 _e2094 = rd_jet(p_32, a_29, (p_32 + vec3((float((seed_23 % 61u)) * 3.0), 0.0, 0.0)));
                            if ((_e2094.x <= 0.002)) {
                                continue;
                            }
                            float al_2 = (1.0 - exp(((-(_e2094.x) * dt_2) * 1.3)));
                            vec3 lit_2 = ((sunc * (0.35 + (0.4 * clamp((p_32.y / 60.0), 0.0, 1.0)))) + (amb * 0.7));
                            vec3 _e2124 = rd_heat(_e2094.y);
                            vec3 c_34 = ((vec3(0.3, 0.27, 0.24) * lit_2) + (_e2124 * 1.3));
                            vec3 _e2128 = acc_3;
                            float _e2129 = tr_2;
                            acc_3 = (_e2128 + ((_e2129 * al_2) * c_34));
                            float _e2133 = tr_2;
                            tr_2 = (_e2133 * (1.0 - al_2));
                            float _e2137 = tr_2;
                            if ((_e2137 < 0.03)) {
                                break;
                            }
                        }
                    }
                    if (false) {
                        vec3 _e2144 = col_6;
                        float _e2145 = tr_2;
                        vec3 _e2153 = acc_3;
                        col_6 = ((_e2144 * (1.0 - (((1.0 - _e2145) * _e12) * fade))) + ((_e2153 * _e12) * fade));
                    } else {
                        float kf = (_e12 * fade);
                        vec4 _e2158 = hc;
                        float _e2162 = tr_2;
                        vec3 _e2166 = acc_3;
                        float _e2170 = hc.w;
                        float _e2173 = tr_2;
                        hc = vec4(((_e2158.xyz * ((1.0 - kf) + (kf * _e2162))) + (_e2166 * kf)), (_e2170 * ((1.0 - kf) + (kf * _e2173))));
                    }
                }
            }
        }
        if ((a_29 > 0.0)) {
            local_111 = (a_29 < 22.0);
        } else {
            local_111 = false;
        }
        bool _e2185 = local_111;
        if (_e2185) {
            float rf_1 = (PL_V * a_29);
            ylo = (min(C_7.y, me_3.y) - 6.0);
            yhi = (max(C_7.y, me_3.y) + 60.0);
            float _e2201 = pl_w(PL_HF);
            if ((_e2201 > 1.0)) {
                float _e2204 = ylo;
                float _e2207 = pl_w(1026u);
                ylo = min(_e2204, ((C_7.y + _e2207) - 6.0));
                float _e2212 = yhi;
                float _e2215 = pl_w(1027u);
                yhi = max(_e2212, ((C_7.y + _e2215) + 60.0));
            }
            if (!(_e206)) {
                vec3 sq_1 = (_e211 - C_7);
                float _e2232 = pl_gref(length(sq_1.xz), me_3, C_7, dme_3);
                vec2 _e2233 = pl_land(sq_1.xz, _e2232);
                float off_4 = (sq_1.y - _e2233.x);
                float _e2237 = pl_w(1025u);
                float stp = ((2.0 * max(_e2237, 260.0)) / 95.0);
                loc_1 = vec4(sq_1.xz, clamp(off_4, -30.0, (2.5 + (0.1 * max((off_4 - 2.5), 0.0)))), ((stp * stp) * 0.6));
            }
            float _e2261 = col_t;
            t1_1 = min(min(scene_len_3, _e2261), 3200.0);
            if ((abs(rd_12.y) > 1e-5)) {
                float _e2270 = ylo;
                float ya_3 = (_e2270 / rd_12.y);
                float _e2273 = yhi;
                float yb_2 = (_e2273 / rd_12.y);
                float _e2276 = t0_1;
                t0_1 = max(_e2276, min(ya_3, yb_2));
                float _e2279 = t1_1;
                t1_1 = min(_e2279, max(ya_3, yb_2));
            } else {
                float _e2282 = ylo;
                if (!((_e2282 > 0.0))) {
                    float _e2288 = yhi;
                    local_112 = (_e2288 < 0.0);
                } else {
                    local_112 = true;
                }
                bool _e2292 = local_112;
                if (_e2292) {
                    t1_1 = -1.0;
                }
            }
            float a2_ = max(dot(rd_12.xz, rd_12.xz), 1e-8);
            float bb_1 = -(dot(rd_12.xz, C_7.xz));
            float cc_1 = dot(C_7.xz, C_7.xz);
            float Ro = (rf_1 + 20.0);
            float Ri = max((rf_1 - 110.0), 0.0);
            float dout = ((bb_1 * bb_1) - (a2_ * (cc_1 - (Ro * Ro))));
            float din = ((bb_1 * bb_1) - (a2_ * (cc_1 - (Ri * Ri))));
            float _e2322 = t1_1;
            float _e2323 = t0_1;
            if ((_e2322 > _e2323)) {
                local_113 = (dout > 0.0);
            } else {
                local_113 = false;
            }
            bool _e2330 = local_113;
            if (_e2330) {
                float oa_1 = ((-(bb_1) - sqrt(dout)) / a2_);
                float ob = ((-(bb_1) + sqrt(dout)) / a2_);
                seg = vec2[3](vec2(oa_1, ob), vec2(0.0, -1.0), vec2(0.0, -1.0));
                if ((din > 0.0)) {
                    local_114 = (Ri > 0.0);
                } else {
                    local_114 = false;
                }
                bool _e2360 = local_114;
                if (_e2360) {
                    float ia = ((-(bb_1) - sqrt(din)) / a2_);
                    float ib = ((-(bb_1) + sqrt(din)) / a2_);
                    seg[0] = vec2(oa_1, ia);
                    seg[1] = vec2(ib, ob);
                    seg[2] = vec2(ia, ib);
                    ns = int[3](10, 8, 4);
                }
                float _e2381 = t0_1;
                float _e2382 = t1_1;
                float mid_t = clamp((-(bb_1) / a2_), _e2381, _e2382);
                vec3 pm = ((rd_12 * mid_t) - C_7);
                float side_1 = clamp((abs(dot(normalize(rd_12.xz), (pm.xz / vec2(max(length(pm.xz), 1.0))))) * 1.6), 0.0, 1.0);
                float _e2415 = ign((in_1.position.xy + vec2(0.0, (fract((_e7 * 5.0)) * 53.0))));
                bool loop_init_22 = true;
                while(true) {
                    if (!loop_init_22) {
                        int _e2561 = si;
                        si = (_e2561 + 1);
                    }
                    loop_init_22 = false;
                    int _e2423 = si;
                    if ((_e2423 < 3)) {
                    } else {
                        break;
                    }
                    {
                        int _e2426 = si;
                        int k2_ = order[_e2426];
                        float _e2431 = seg[k2_].x;
                        float _e2432 = t0_1;
                        float sa = max(_e2431, _e2432);
                        float _e2436 = seg[k2_].y;
                        float _e2437 = t1_1;
                        float sb_1 = min(_e2436, _e2437);
                        int n_8 = ns[k2_];
                        if (!((n_8 == 0))) {
                            local_115 = (sb_1 <= sa);
                        } else {
                            local_115 = true;
                        }
                        bool _e2448 = local_115;
                        if (!(_e2448)) {
                            float _e2452 = tr_3;
                            local_116 = (_e2452 < 0.02);
                        } else {
                            local_116 = true;
                        }
                        bool _e2456 = local_116;
                        if (_e2456) {
                            continue;
                        }
                        i_22 = 0;
                        bool loop_init_23 = true;
                        while(true) {
                            if (!loop_init_23) {
                                int _e2558 = i_22;
                                i_22 = (_e2558 + 1);
                            }
                            loop_init_23 = false;
                            int _e2459 = i_22;
                            if ((_e2459 < n_8)) {
                            } else {
                                break;
                            }
                            {
                                int _e2461 = i_22;
                                float u0_ = ((float(_e2461) + _e2415) / float(n_8));
                                int _e2466 = i_22;
                                float u1_ = (((float(_e2466) + _e2415) + 1.0) / float(n_8));
                                float t_12 = (sa + (((sb_1 - sa) * u0_) * u0_));
                                float dt_3 = ((sb_1 - sa) * ((u1_ * u1_) - (u0_ * u0_)));
                                vec3 p_33 = (rd_12 * t_12);
                                vec4 _e2483 = loc_1;
                                vec2 _e2484 = pl_dust(p_33, C_7, a_29, me_3, dme_3, side_1, _e2483);
                                float den_3 = (((_e2484.x * smoothstep(2.0, 30.0, t_12)) * 0.75) * (1.0 - smoothstep(12.0, 22.0, a_29)));
                                if ((den_3 <= 0.001)) {
                                    continue;
                                }
                                float al_3 = (1.0 - exp(((-(den_3) * dt_3) * 0.3)));
                                float h_9 = _e2484.y;
                                vec3 wq_1 = (p_33 + cam_8);
                                float _e2522 = gnoise3_(((wq_1 * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, ((-1.2 * a_29) + 0.5), 0.0)));
                                float lo_5 = ((0.45 + (0.55 * clamp((h_9 / 8.0), 0.0, 1.0))) * (0.55 + (0.7 * _e2522)));
                                vec3 dc_1 = (vec3(0.58, 0.53, 0.44) * (((sunc * 0.75) * lo_5) + (amb * 0.6)));
                                vec3 _e2546 = acc_4;
                                float _e2547 = tr_3;
                                acc_4 = (_e2546 + ((_e2547 * al_3) * dc_1));
                                float _e2551 = tr_3;
                                tr_3 = (_e2551 * (1.0 - al_3));
                                float _e2555 = tr_3;
                                if ((_e2555 < 0.02)) {
                                    break;
                                }
                            }
                        }
                    }
                }
                if (false) {
                    vec3 _e2565 = col_6;
                    vec3 _e2566 = col_6;
                    float _e2567 = tr_3;
                    vec3 _e2569 = acc_4;
                    col_6 = mix(_e2565, ((_e2566 * _e2567) + _e2569), (_e12 * fade));
                } else {
                    float kf_1 = (_e12 * fade);
                    vec4 _e2574 = hc;
                    float _e2578 = tr_3;
                    vec3 _e2582 = acc_4;
                    float _e2586 = hc.w;
                    float _e2589 = tr_3;
                    hc = vec4(((_e2574.xyz * ((1.0 - kf_1) + (kf_1 * _e2578))) + (_e2582 * kf_1)), (_e2586 * ((1.0 - kf_1) + (kf_1 * _e2589))));
                }
            }
        }
        float Iray = ((falling ? (I_fall * 0.07) : 0.0) + ((a_29 > 0.0) ? ((0.8 * burst) + (0.12 * I_post)) : 0.0));
        if ((Iray > 0.004)) {
            vec3 _e2613 = project_rel(Ssrc);
            vec3 _e2614 = gr;
            vec2 _e2616 = uv_13;
            float _e2617 = rd_depth_of(Ssrc);
            float _e2618 = rd_srays(_e2616, _e2613, _e2617, _e7, _e1281);
            gr = (_e2614 + (((RD_WGOLD * _e2618) * Iray) * night));
        }
        vec3 _e2623 = gr;
        gr = (((_e2623 * _e12) * fade) * (1.0 - (((0.5 * day_2) * (1.0 - u_24)) * ((a_29 > 0.0) ? 0.0 : 1.0))));
        if (false) {
            vec3 _e2641 = col_6;
            vec3 _e2642 = gr;
            col_6 = (_e2641 + _e2642);
        } else {
            vec4 _e2644 = hc;
            vec3 _e2646 = gr;
            float _e2649 = hc.w;
            hc = vec4((_e2644.xyz + _e2646), _e2649);
        }
    }
    if (true) {
        local_117 = have;
    } else {
        local_117 = false;
    }
    bool _e2655 = local_117;
    if (_e2655) {
        float appear = smoothstep(0.39999998, 1.6, _e7);
        vec3 _e2666 = pl_ray_seg(rd_12, Rax, (Rax + vec3(0.0, 7000.0, 0.0)), 0.0, 1.0);
        if ((appear > 0.0)) {
            local_118 = (_e2666.y < (scene_len_3 + 2.0));
        } else {
            local_118 = false;
        }
        bool _e2676 = local_118;
        if (_e2676) {
            local_119 = (_e2666.x < (120.0 + ((_e2666.y * px_a_1) * 4.0)));
        } else {
            local_119 = false;
        }
        bool _e2688 = local_119;
        if (_e2688) {
            float y_3 = (7000.0 * _e2666.z);
            float sn_2 = max(length(cross(rd_12, vec3(0.0, 1.0, 0.0))), 0.15);
            float _e2702 = rd_nose_y(min(_e7, PL_HIT));
            float above = smoothstep((_e2702 - 2.0), (_e2702 + 6.0), y_3);
            float _e2708 = rd_time_at(y_3);
            float age_1 = max((_e7 - _e2708), 0.0);
            float glowL = (((1.4 * exp((-(age_1) / 0.7))) + (0.5 * exp((-(age_1) / 5.0)))) + (0.12 * exp((-(age_1) / 20.0))));
            float wl0_ = (0.45 + (0.12 * age_1));
            float wl = max(wl0_, ((_e2666.y * px_a_1) * 0.7));
            float core_3 = (((exp(-(pow((_e2666.x / wl), 2.0))) * (0.45 / wl)) * glowL) * above);
            float path = (((((1.0 - above) * 0.06) * u_24) * exp(-(pow((_e2666.x / max(0.6, ((_e2666.y * px_a_1) * 0.7))), 2.0)))) * min((0.6 / max(0.6, ((_e2666.y * px_a_1) * 0.7))), 1.0));
            float Rc = ((7.0 + (0.004 * y_3)) + ((1.6 * sqrt(age_1)) * above));
            float lvl = ((a_29 > 0.0) ? ((0.55 * burst) + (0.45 * I_post)) : (0.25 + ((0.75 * u_24) * u_24)));
            float soft_2 = ((((((exp(-(pow((_e2666.x / Rc), 2.0))) * 0.35) * sqrt((7.0 * Rc))) / sn_2) / (1.0 + (y_3 / 2500.0))) * lvl) * (above + ((1.0 - above) * (0.5 + (0.5 * u_24)))));
            float _e2837 = rd_top_end();
            float _e2838 = rd_top_end();
            float inrod = ((a_29 > 0.0) ? ((1.0 - smoothstep(RD_R, 8.3, _e2666.x)) * (1.0 - smoothstep(_e2837, (_e2838 + 1.5), y_3))) : 0.0);
            vec3 _e2849 = col_6;
            col_6 = (_e2849 + (((((((vec3(2.2, 1.936, 1.408) * (core_3 + path)) + ((RD_GOLD * soft_2) * 0.1)) * _e12) * fade) * night) * appear) * (1.0 - inrod)));
        }
    }
    if (true) {
        local_120 = have;
    } else {
        local_120 = false;
    }
    bool _e2873 = local_120;
    if (_e2873) {
        local_121 = (_e7 > 0.9);
    } else {
        local_121 = false;
    }
    bool _e2879 = local_121;
    if (_e2879) {
        segA = N_3;
        segB = (N_3 + vec3(0.0, 171.0, 0.0));
        if (falling) {
            Ih = I_fall;
        } else {
            if ((a_29 > 0.0)) {
                Ih = I_post;
                float _e2891 = rd_top_end();
                segA = (Rax + vec3(0.0, (_e2891 - 85.5), 0.0));
                float _e2898 = rd_top_end();
                segB = (Rax + vec3(0.0, (_e2898 + 1.0), 0.0));
            }
        }
        vec3 _e2905 = segA;
        vec3 _e2906 = segB;
        vec3 _e2909 = pl_ray_seg(rd_12, _e2905, _e2906, 0.0, 1.0);
        float _e2910 = Ih;
        if ((_e2910 > 0.0)) {
            local_122 = (_e2909.y < (scene_len_3 + 1.0));
        } else {
            local_122 = false;
        }
        bool _e2920 = local_122;
        if (_e2920) {
            float w_18 = max(7.5600004, ((_e2909.y * px_a_1) * 2.0));
            float e_15 = max((_e2909.x - 5.67), 0.0);
            float _e2947 = Ih;
            float halo = ((((exp((-(e_15) / w_18)) * 0.5) + (0.12 / (1.0 + pow((e_15 / (5.0 * w_18)), 2.0)))) * _e2947) * smoothstep(3.7800002, RD_R, _e2909.x));
            vec3 _e2954 = col_6;
            col_6 = (_e2954 + ((((RD_WGOLD * halo) * (1.0 - ((0.6 * _e2909.z) * (falling ? 0.0 : 1.0)))) * _e12) * night));
        }
        if (falling) {
            vec3 _e2977 = pl_ray_seg(rd_12, N_3, (N_3 + vec3(0.0, 160.0, 0.0)), 0.0, 1.0);
            if ((_e2977.y < scene_len_3)) {
                float s_20 = (_e2977.z * 160.0);
                float rc_2 = (7.3 + (0.21 * s_20));
                float w_19 = max((0.8 + (0.03 * s_20)), ((_e2977.y * px_a_1) * 1.5));
                float e_16 = ((exp(-(pow(((_e2977.x - rc_2) / w_19), 2.0))) * exp((-(s_20) / (12.0 + (60.0 * smoothstep(6.0, PL_HIT, _e7)))))) * min(((0.8 + (0.03 * s_20)) / w_19), 1.0));
                vec3 _e3022 = col_6;
                col_6 = (_e3022 + (((((RD_WGOLD * e_16) * (0.2 + (0.5 * smoothstep(6.0, PL_HIT, _e7)))) * I_fall) * 0.25) * _e12));
            }
        }
        float big_1 = ((RD_L / max(length(N_3), 1.0)) / px_a_1);
        float Ig = ((falling ? ((I_fall * 0.9) / (1.0 + pow((big_1 / 60.0), 2.0))) : 0.0) + ((a_29 > 0.0) ? (((6.0 * burst) * burst) + (0.25 * I_post)) : 0.0));
        if ((Ig > 0.003)) {
            if ((a_29 > 0.0)) {
                local_123 = (burst > 0.4);
            } else {
                local_123 = false;
            }
            bool _e3080 = local_123;
            vec3 Sw = (_e3080 ? (C_8 + vec3(0.0, 3.0, 0.0)) : Ssrc);
            float _e3082 = rd_seen(Sw);
            if ((_e3082 > 0.0)) {
                float sz_3 = (((a_29 > 0.0) ? 0.1 : 0.13) * (0.6 + (0.4 * sqrt(min(Ig, 4.0)))));
                vec3 _e3098 = col_6;
                vec2 _e3099 = uv_13;
                vec3 _e3100 = project_rel(Sw);
                vec3 _e3102 = rd_glare(_e3099, _e3100, (Ig * _e3082), sz_3, _e7);
                col_6 = (_e3098 + (((_e3102 * _e12) * fade) * mix(0.7, 1.0, (night - 1.0))));
            }
        }
    }
    if (true) {
        local_124 = have;
    } else {
        local_124 = false;
    }
    bool _e3116 = local_124;
    if (_e3116) {
        local_125 = (_e7 > 0.9);
    } else {
        local_125 = false;
    }
    bool _e3122 = local_125;
    if (_e3122) {
        local_126 = (a_29 < 2.8);
    } else {
        local_126 = false;
    }
    bool _e3128 = local_126;
    if (_e3128) {
        RdHit _e3131 = rd_rod_hit(rd_12, N_3, px_a_1, (scene_len_3 + 1.0));
        if ((_e3131.cov > 0.0)) {
            vec3 _e3136 = rd_rod_normal(_e3131.q);
            vec3 v_10 = -(rd_12);
            float ndv = clamp(dot(_e3136, v_10), 0.0, 1.0);
            float fres_1 = (0.05 + (0.95 * pow((1.0 - ndv), 5.0)));
            vec3 rf_2 = reflect(rd_12, _e3136);
            vec3 _e3158 = skyl;
            vec3 env_2 = mix((vec3(0.08, 0.09, 0.07) * (0.3 + (0.7 * day_2))), (_e3158 * 1.15), smoothstep(-0.25, 0.35, rf_2.y));
            vec3 spec = ((pow(clamp(dot(rf_2, L_1), 0.0, 1.0), 90.0) * 18.0) * sunc);
            int _e3175 = rd_band(_e3131.q.y);
            float band_1 = ((_e3175 == 1) ? 1.0 : 0.0);
            float carved = ((_e3175 == 2) ? 1.0 : 0.0);
            float _e3198 = vnoise(vec2((atan(_e3131.q.z, _e3131.q.x) * 6.0), (_e3131.q.y * 0.5)));
            float grain = (0.85 + (0.3 * _e3198));
            vec3 base_4 = mix(mix((vec3(0.075, 0.07, 0.08) * grain), vec3(0.16, 0.15, 0.16), carved), vec3(0.75, 0.55, 0.22), band_1);
            c_22 = ((base_4 * ((amb * 0.6) + ((sunc * max(dot(_e3136, L_1), 0.0)) * 0.7))) + (mix(vec3(0.45, 0.45, 0.48), vec3(1.0, 0.8, 0.4), band_1) * ((env_2 * (0.25 + (0.75 * fres_1))) + spec)));
            float glow_3 = ((a_29 > 0.0) ? ((3.0 * burst) + I_post) : I_fall);
            float nose = ((exp((-(_e3131.q.y) / 4.0)) * 2.0) + (exp((-(_e3131.q.y) / 18.0)) * 0.18));
            vec3 _e3269 = c_22;
            c_22 = (_e3269 + ((mix(vec3(1.2, 0.45, 0.12), vec3(1.3, 1.25, 1.15), clamp(exp((-(_e3131.q.y) / 5.0)), 0.0, 1.0)) * nose) * min(glow_3, 2.0)));
            vec3 _e3291 = c_22;
            c_22 = (_e3291 + (((RD_GOLD * pow((1.0 - ndv), 2.5)) * 0.5) * min(glow_3, 2.0)));
            vec3 _e3304 = c_22;
            c_22 = mix(_e3304, haze_c, ((1.0 - exp((-(_e3131.t) / 4000.0))) * 0.6));
            vec3 _e3315 = col_6;
            vec3 _e3316 = c_22;
            col_6 = mix(_e3315, _e3316, ((_e3131.cov * _e12) * (1.0 - smoothstep(RD_LET_GO, 2.8, a_29))));
        }
    }
    if (true) {
        local_127 = (a_29 > 0.0);
    } else {
        local_127 = false;
    }
    bool _e3332 = local_127;
    if (_e3332) {
        vec3 Pf = (C_8 + vec3(0.0, 3.0, 0.0));
        float df = length(Pf);
        float cth = dot(rd_12, (Pf / vec3(df)));
        float th_4 = sqrt(max((2.0 * (1.0 - cth)), 0.0));
        float fl_2 = ((((7.0 * exp((-(a_29) / 0.08))) + (1.2 * exp((-(a_29) / 0.5)))) + (0.06 * exp((-(a_29) / 3.0)))) * fade);
        vec3 fc_2 = mix(vec3(2.6, 2.08, 1.3), vec3(3.0, 3.15, 3.5), exp((-(a_29) / 0.2)));
        float tp_1 = max((4.0 / df), (px_a_1 * 1.2));
        vec3 _e3388 = col_6;
        col_6 = (_e3388 + (((fc_2 * fl_2) * (((0.6 * exp(-(pow((th_4 / tp_1), 2.0)))) + (0.05 / (1.0 + pow((th_4 / 0.04), 2.0)))) + (0.012 * exp((-(th_4) / 0.5))))) * _e12));
        vec3 _e3416 = col_6;
        col_6 = (_e3416 + (((vec3(0.5, 0.44, 0.32) * exp((-(a_29) / 0.2))) * _e12) * fade));
    }
    if (false) {
        if ((a_29 > 0.0)) {
            local_128 = (a_29 < 28.0);
        } else {
            local_128 = false;
        }
        bool _e3441 = local_128;
        if (_e3441) {
            float _e3445 = pl_w(8u);
            local_129 = (_e3445 > 0.5);
        } else {
            local_129 = false;
        }
        bool _e3449 = local_129;
        if (_e3449) {
            low = (min(C_7.y, me_3.y) - 4.0);
            float _e3457 = pl_w(PL_HF);
            if ((_e3457 > 1.0)) {
                float _e3460 = low;
                float _e3463 = pl_w(1026u);
                low = min(_e3460, ((C_7.y + _e3463) - 4.0));
            }
            float _e3471 = _group_0_binding_4_fs.resolution.y;
            float _e3475 = _group_0_binding_4_fs.view_params.w;
            float fpx = (_e3471 / (2.0 * tan((_e3475 * 0.5))));
            float wpx = (1.0 / fpx);
            float eka_1 = exp((-0.06 * a_29));
            vec2 pxy = ((floor(in_1.position.xy) * 2.0) + vec2(1.0));
            bool loop_init_24 = true;
            while(true) {
                if (!loop_init_24) {
                    int _e3610 = i_23;
                    i_23 = (_e3610 + 1);
                }
                loop_init_24 = false;
                int _e3497 = i_23;
                if ((_e3497 < PL_DEBRIS)) {
                } else {
                    break;
                }
                {
                    int _e3500 = i_23;
                    PlChunk _e3501 = pl_chunk(_e3500, a_29, eka_1, C_7);
                    if (!((_e3501.live <= 0.0))) {
                        float _e3510 = low;
                        local_130 = (_e3501.p.y < _e3510);
                    } else {
                        local_130 = true;
                    }
                    bool _e3513 = local_130;
                    if (_e3513) {
                        continue;
                    }
                    float dist_1 = length(_e3501.p);
                    float off_5 = length((_e3501.p - (rd_12 * dot(_e3501.p, rd_12))));
                    if (!((dist_1 < 1.0))) {
                        local_131 = (off_5 > ((((_e3501.s * 4.5) + (length(_e3501.v) * 0.8)) + 1.5) + ((9.0 * dist_1) * wpx)));
                    } else {
                        local_131 = true;
                    }
                    bool _e3543 = local_131;
                    if (_e3543) {
                        continue;
                    }
                    vec3 _e3545 = project_rel(_e3501.p);
                    if ((_e3545.z < 0.0)) {
                        continue;
                    }
                    float rad = max(((_e3501.s * fpx) / dist_1), 0.55);
                    float reach = ((smoothstep(0.45, 0.8, _e3501.s) > 0.0) ? (((rad * 3.0) + (((length(_e3501.v) * 0.6) * fpx) / dist_1)) + 4.0) : (((rad * 1.4) + (((length(_e3501.v) * 0.03) * fpx) / dist_1)) + 2.0));
                    vec4 _e3586 = _group_0_binding_4_fs.resolution;
                    if ((length((pxy - (_e3545.xy * _e3586.xy))) > (reach + 3.0))) {
                        continue;
                    }
                    float _e3594 = pl_chunk_up(_e3501, C_7, me_3, dme_3);
                    if ((_e3594 > 0.0)) {
                        float _e3597 = near;
                        int _e3598 = i_23;
                        float _e3602 = near;
                        near = ((_e3602 == 0.0) ? float((_e3598 + 1)) : _e3597);
                        int _e3606 = i_23;
                        near_hi = float((_e3606 + 1));
                    }
                }
            }
        }
        vec4 _e3613 = hc;
        float _e3616 = col_t;
        float _e3619 = near;
        float _e3620 = near_hi;
        return PlOut(_e3613, vec4(min(scene_len_3, 60000.0), min(_e3616, 60000.0), _e3619, _e3620));
    }
    if (true) {
        local_132 = (up_e.y > 0.0);
    } else {
        local_132 = true;
    }
    bool _e3630 = local_132;
    if (_e3630) {
        local_133 = (a_29 > 0.0);
    } else {
        local_133 = false;
    }
    bool _e3636 = local_133;
    if (_e3636) {
        local_134 = (a_29 < 28.0);
    } else {
        local_134 = false;
    }
    bool _e3642 = local_134;
    if (_e3642) {
        float _e3646 = pl_w(8u);
        local_135 = (_e3646 > 0.5);
    } else {
        local_135 = false;
    }
    bool _e3650 = local_135;
    if (_e3650) {
        int i_lo = min(max((true ? (int((up_e.y + 0.5)) - 1) : 0), 0), PL_DEBRIS);
        int i_hi = min(max((true ? int((up_e.z + 0.5)) : PL_DEBRIS), 0), PL_DEBRIS);
        float _e3676 = _group_0_binding_4_fs.resolution.y;
        float _e3680 = _group_0_binding_4_fs.view_params.w;
        float fpx_1 = (_e3676 / (2.0 * tan((_e3680 * 0.5))));
        vec2 pxy_1 = in_1.position.xy;
        float _e3689 = col_t;
        float lim = min(scene_len_3, _e3689);
        low_1 = (min(C_7.y, me_3.y) - 4.0);
        float _e3705 = pl_w(PL_HF);
        if ((_e3705 > 1.0)) {
            float _e3708 = low_1;
            float _e3711 = pl_w(1026u);
            low_1 = min(_e3708, ((C_7.y + _e3711) - 4.0));
        }
        float wpx_1 = (1.0 / fpx_1);
        float eka_2 = exp((-0.06 * a_29));
        i_24 = i_lo;
        bool loop_init_25 = true;
        while(true) {
            if (!loop_init_25) {
                int _e4001 = i_24;
                i_24 = (_e4001 + 1);
            }
            loop_init_25 = false;
            int _e3722 = i_24;
            if ((_e3722 < i_hi)) {
            } else {
                break;
            }
            {
                int _e3724 = i_24;
                PlChunk _e3725 = pl_chunk(_e3724, a_29, eka_2, C_7);
                ch_1 = _e3725;
                float _e3728 = ch_1.live;
                if (!((_e3728 <= 0.0))) {
                    float _e3736 = ch_1.p.y;
                    float _e3737 = low_1;
                    local_136 = (_e3736 < _e3737);
                } else {
                    local_136 = true;
                }
                bool _e3740 = local_136;
                if (_e3740) {
                    continue;
                }
                vec3 _e3742 = ch_1.p;
                float dist_2 = length(_e3742);
                if (!((dist_2 > lim))) {
                    local_137 = (dist_2 < 1.0);
                } else {
                    local_137 = true;
                }
                bool _e3751 = local_137;
                if (_e3751) {
                    continue;
                }
                vec3 _e3753 = ch_1.p;
                vec3 _e3755 = ch_1.p;
                float off_6 = length((_e3753 - (rd_12 * dot(_e3755, rd_12))));
                float _e3761 = ch_1.s;
                vec3 _e3765 = ch_1.v;
                float reach_w = ((((_e3761 * 4.5) + (length(_e3765) * 0.8)) + 1.5) + ((6.0 * dist_2) * wpx_1));
                if ((off_6 > reach_w)) {
                    continue;
                }
                PlChunk _e3778 = ch_1;
                float _e3779 = pl_chunk_up(_e3778, C_7, me_3, dme_3);
                ch_1.live = _e3779;
                float _e3781 = ch_1.live;
                if ((_e3781 <= 0.0)) {
                    continue;
                }
                vec3 _e3785 = ch_1.p;
                vec3 _e3786 = project_rel(_e3785);
                if ((_e3786.z < 0.0)) {
                    continue;
                }
                vec4 _e3793 = _group_0_binding_4_fs.resolution;
                vec2 q0_ = (_e3786.xy * _e3793.xy);
                float _e3797 = ch_1.s;
                float rad_1 = max(((_e3797 * fpx_1) / dist_2), 0.55);
                float _e3803 = ch_1.s;
                float bigc = smoothstep(0.45, 0.8, _e3803);
                vec3 _e3810 = ch_1.v;
                vec3 _e3822 = ch_1.v;
                float reach_1 = ((bigc > 0.0) ? (((rad_1 * 3.0) + (((length(_e3822) * 0.6) * fpx_1) / dist_2)) + 4.0) : (((rad_1 * 1.4) + (((length(_e3810) * 0.03) * fpx_1) / dist_2)) + 2.0));
                if ((length((pxy_1 - q0_)) > reach_1)) {
                    continue;
                }
                vec3 _e3838 = ch_1.p;
                vec3 _e3840 = ch_1.v;
                vec3 _e3844 = project_rel((_e3838 - (_e3840 * 0.03)));
                vec4 _e3848 = _group_0_binding_4_fs.resolution;
                vec2 q1_3 = (_e3844.xy * _e3848.xy);
                vec2 ab_5 = (q1_3 - q0_);
                float w_20 = clamp((dot((pxy_1 - q0_), ab_5) / max(dot(ab_5, ab_5), 0.0001)), 0.0, 1.0);
                float e_17 = length((pxy_1 - (q0_ + (ab_5 * w_20))));
                int _e3865 = i_24;
                float _e3871 = pl_w(((PL_DB + (PL_DW * uint(_e3865))) + 8u));
                float spin = (a_29 * _e3871);
                float th_5 = atan((pxy_1.y - q0_.y), (pxy_1.x - q0_.x));
                int _e3882 = i_24;
                float lump_1 = ((1.0 + (0.28 * sin((((th_5 * 3.0) + float(_e3882)) + spin)))) + (0.12 * sin(((th_5 * 5.0) - (spin * 1.3)))));
                float _e3906 = ch_1.live;
                float c_35 = ((clamp((((rad_1 * lump_1) + 0.5) - e_17), 0.0, 1.0) * _e3906) * clamp((rad_1 / max((length(ab_5) * 0.5), rad_1)), 0.0, 1.0));
                int _e3915 = i_24;
                float _e3918 = mh(uint(_e3915), seed_23, 1441u);
                if ((_e3918 < 0.4)) {
                    int _e3922 = i_24;
                    float _e3925 = mh(uint(_e3922), seed_23, 1442u);
                    float T_1 = (0.62 * exp((-(a_29) / (2.5 + (3.0 * _e3925)))));
                    vec3 _e3934 = hot_2;
                    vec3 _e3935 = rd_heat(T_1);
                    hot_2 = max(_e3934, ((_e3935 * 1.6) * c_35));
                } else {
                    float _e3940 = cov;
                    cov = max(_e3940, c_35);
                }
                if ((bigc > 0.0)) {
                    vec3 _e3945 = ch_1.p;
                    vec3 _e3947 = ch_1.v;
                    vec3 _e3956 = project_rel(((_e3945 - (_e3947 * 0.6)) + vec3(0.0, 1.2, 0.0)));
                    vec4 _e3960 = _group_0_binding_4_fs.resolution;
                    vec2 q2_2 = (_e3956.xy * _e3960.xy);
                    vec2 tb_3 = (q2_2 - q0_);
                    float uu = clamp((dot((pxy_1 - q0_), tb_3) / max(dot(tb_3, tb_3), 0.0001)), 0.0, 1.0);
                    float wd = ((rad_1 * (0.6 + (1.6 * uu))) + 0.5);
                    float et = length((pxy_1 - (q0_ + (tb_3 * uu))));
                    float _e3982 = smk;
                    float _e3994 = ch_1.live;
                    smk = max(_e3982, (((((clamp((1.0 - (et / wd)), 0.0, 1.0) * (1.0 - uu)) * 0.35) * bigc) * _e3994) * step(0.5, _e3956.z)));
                }
            }
        }
        vec3 dirt = (vec3(0.06, 0.055, 0.05) * ((amb * 1.5) + (sunc * 0.35)));
        vec3 smoke = (vec3(0.28, 0.29, 0.31) * ((amb * 0.8) + (sunc * 0.25)));
        vec3 _e4024 = col_6;
        float _e4025 = smk;
        col_6 = mix(_e4024, smoke, ((_e4025 * _e12) * fade));
        vec3 _e4029 = col_6;
        float _e4030 = cov;
        col_6 = mix(_e4029, dirt, ((_e4030 * _e12) * fade));
        vec3 _e4034 = col_6;
        vec3 _e4035 = hot_2;
        col_6 = (_e4034 + ((_e4035 * _e12) * fade));
    }
    if ((a_29 > 0.0)) {
        local_138 = (a_29 < 40.0);
    } else {
        local_138 = false;
    }
    bool _e4046 = local_138;
    if (_e4046) {
        float rc_3 = length(C_7.xz);
        float tau_3 = (a_29 - (rc_3 / PL_V));
        if ((tau_3 > -0.1)) {
            local_139 = (rc_3 > 100.0);
        } else {
            local_139 = false;
        }
        bool _e4059 = local_139;
        if (_e4059) {
            float _e4062 = pl_gref(rc_3, me_3, C_7, dme_3);
            vec2 _e4063 = pl_land(-(C_7.xz), _e4062);
            float hc_2 = (-(C_7.y) - _e4063.x);
            float E = ((((((((smoothstep(-0.08, 0.05, tau_3) * ((0.6 * exp((-(tau_3) / 0.8))) + (0.4 * exp((-(tau_3) / 3.5))))) * smoothstep(60.0, 10.0, hc_2)) * smoothstep(6000.0, 2500.0, rc_3)) * smoothstep(100.0, 200.0, rc_3)) * (1.0 - (0.55 * _e4063.y))) * fade) * _e12) * 0.7);
            if ((E > 0.002)) {
                vec3 dust_c = (vec3(0.5, 0.46, 0.4) * ((sunc * 0.55) + (amb * 0.8)));
                vec3 _e4119 = col_6;
                float lum_1 = dot(_e4119, vec3(0.2126, 0.7152, 0.0722));
                vec3 _e4125 = col_6;
                col_6 = mix(_e4125, mix(vec3(lum_1), dust_c, 0.5), (0.22 * E));
                vec3 _e4132 = col_6;
                col_6 = (_e4132 * mix(vec3(1.0), vec3(1.03, 0.99, 0.93), E));
                vec2 pxy_2 = pl_px;
                vec4 _e4145 = _group_0_binding_4_fs.resolution;
                vec2 res = _e4145.xy;
                float _e4154 = gnoise3_(vec3((pxy_2 / vec2((0.15 * res.y))), 3.1));
                float _e4164 = gnoise3_(vec3((pxy_2 / vec2((0.07 * res.y))), 7.7));
                float film = ((_e4154 * 0.8) + (_e4164 * 0.2));
                vec3 _e4168 = col_6;
                col_6 = mix(_e4168, dust_c, ((0.12 * E) * smoothstep(0.35, 0.95, film)));
            }
            float vis_4 = (((((smoothstep(60.0, 10.0, hc_2) * smoothstep(6000.0, 2500.0, rc_3)) * smoothstep(120.0, 260.0, rc_3)) * (1.0 - (0.5 * _e4063.y))) * _e12) * 0.7);
            if ((vis_4 > 0.0)) {
                local_140 = (tau_3 > 0.2);
            } else {
                local_140 = false;
            }
            bool _e4203 = local_140;
            if (_e4203) {
                vec2 pxy_3 = pl_px;
                vec4 _e4208 = _group_0_binding_4_fs.resolution;
                vec2 res_1 = _e4208.xy;
                bool loop_init_26 = true;
                while(true) {
                    if (!loop_init_26) {
                        uint _e4460 = i_25;
                        i_25 = (_e4460 + 1u);
                    }
                    loop_init_26 = false;
                    uint _e4216 = i_25;
                    if ((_e4216 < 14u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e4219 = i_25;
                        float _e4221 = mh(_e4219, seed_23, 976u);
                        float t0_3 = (0.25 + (1.4 * _e4221));
                        float age_2 = (tau_3 - t0_3);
                        if ((age_2 <= 0.0)) {
                            continue;
                        }
                        uint _e4229 = i_25;
                        float _e4231 = mh(_e4229, seed_23, 977u);
                        uint _e4236 = i_25;
                        float _e4238 = mh(_e4236, seed_23, 978u);
                        vec2 c_36 = (vec2((0.03 + (0.94 * _e4231)), (0.02 + (0.4 * pow(_e4238, 1.3)))) * res_1);
                        uint _e4247 = i_25;
                        float _e4249 = mh(_e4247, seed_23, 979u);
                        float r_21 = ((0.011 + (0.026 * pow(_e4249, 0.8))) * res_1.y);
                        vec2 d0_2 = (pxy_3 - c_36);
                        if ((dot(d0_2, d0_2) > ((16.0 * r_21) * r_21))) {
                            continue;
                        }
                        uint _e4267 = i_25;
                        float _e4269 = mh(_e4267, seed_23, 980u);
                        float life = (smoothstep(0.0, 0.08, age_2) * (1.0 - smoothstep(6.0, 16.0, (age_2 + (4.0 * _e4269)))));
                        j_3 = 0u;
                        bool loop_init_27 = true;
                        while(true) {
                            if (!loop_init_27) {
                                uint _e4457 = j_3;
                                j_3 = (_e4457 + 1u);
                            }
                            loop_init_27 = false;
                            uint _e4281 = j_3;
                            if ((_e4281 < 4u)) {
                            } else {
                                break;
                            }
                            {
                                uint _e4284 = i_25;
                                uint _e4287 = j_3;
                                float _e4290 = mh(((_e4284 * 7u) + _e4287), seed_23, 992u);
                                uint _e4291 = j_3;
                                if ((_e4291 > 0u)) {
                                    local_141 = (_e4290 > 0.3);
                                } else {
                                    local_141 = false;
                                }
                                bool _e4299 = local_141;
                                if (_e4299) {
                                    continue;
                                }
                                uint _e4300 = i_25;
                                uint _e4303 = j_3;
                                uint k2_1 = ((_e4300 * 7u) + _e4303);
                                float _e4306 = mh(k2_1, seed_23, 993u);
                                uint _e4312 = j_3;
                                float rj = ((_e4312 == 0u) ? r_21 : (r_21 * (0.22 + (0.3 * _e4306))));
                                float _e4318 = mh(k2_1, seed_23, 994u);
                                float ang_8 = (TAU * _e4318);
                                float _e4325 = mh(k2_1, seed_23, 995u);
                                uint _e4332 = j_3;
                                vec2 cj = ((_e4332 == 0u) ? c_36 : (c_36 + ((vec2(cos(ang_8), sin(ang_8)) * r_21) * (1.4 + (0.9 * _e4325)))));
                                vec2 dj = (pxy_3 - cj);
                                float _e4339 = mh(k2_1, seed_23, 996u);
                                float rot_2 = (TAU * _e4339);
                                float cr_1 = cos(rot_2);
                                float sr_1 = sin(rot_2);
                                float _e4354 = mh(k2_1, seed_23, 997u);
                                float stretch_1 = (1.0 + ((mix(0.4, 0.06, smoothstep(0.012, 0.03, (rj / res_1.y))) * 2.0) * _e4354));
                                vec2 e_18 = vec2((((dj.x * cr_1) + (dj.y * sr_1)) / stretch_1), ((-(dj.x) * sr_1) + (dj.y * cr_1)));
                                float th_6 = atan(e_18.y, e_18.x);
                                float _e4376 = mh(k2_1, seed_23, 998u);
                                float ph_4 = (TAU * _e4376);
                                float q_32 = ((length(e_18) / rj) * ((1.0 + (0.05 * sin(((3.0 * th_6) + ph_4)))) + (0.035 * sin(((5.0 * th_6) - (2.0 * ph_4))))));
                                if ((q_32 >= 1.4)) {
                                    continue;
                                }
                                float body = (1.0 - smoothstep(0.3, 1.38, q_32));
                                float ring_1 = (body * mix(0.9, 1.15, smoothstep(0.1, 0.8, q_32)));
                                float _e4420 = gnoise3_(vec3((e_18 / vec2((0.8 * rj))), float((k2_1 % 97u))));
                                float mott = (0.94 + (0.12 * _e4420));
                                float _e4426 = mh(k2_1, seed_23, 999u);
                                uint _e4433 = j_3;
                                float op = ((0.14 + (0.34 * pow(_e4426, 0.7))) * ((_e4433 == 0u) ? 1.0 : 0.85));
                                float _e4440 = keep;
                                keep = (_e4440 * (1.0 - (((ring_1 * mott) * op) * life)));
                                float _e4447 = shine;
                                shine = (_e4447 + (((body * smoothstep(0.3, -0.9, (dj.y / rj))) * op) * life));
                            }
                        }
                    }
                }
                vec3 muck = (vec3(0.42, 0.38, 0.33) * ((sunc * 0.45) + (amb * 0.9)));
                vec3 _e4473 = col_6;
                vec3 _e4474 = col_6;
                float _e4475 = keep;
                float _e4477 = keep;
                float _e4488 = shine;
                col_6 = (mix(_e4473, ((_e4474 * _e4475) + ((muck * (1.0 - _e4477)) * 0.7)), (vis_4 * fade)) + ((((muck * 0.4) * min(_e4488, 1.0)) * vis_4) * fade));
            }
        }
    }
    float _e4495 = now();
    float a_if = (_e4495 - PL_HIT);
    if (true) {
        bool _e4501 = rd_if_on();
        local_142 = _e4501;
    } else {
        local_142 = false;
    }
    bool _e4503 = local_142;
    if (_e4503) {
        local_143 = (a_if > -0.035);
    } else {
        local_143 = false;
    }
    bool _e4509 = local_143;
    if (_e4509) {
        local_144 = (a_if < RD_IF_END);
    } else {
        local_144 = false;
    }
    bool _e4515 = local_144;
    if (_e4515) {
        vec3 _e4516 = col_6;
        vec2 _e4517 = uv_13;
        vec3 _e4518 = rd_impact(_e4516, _e4517, a_if, C_8, seed_23);
        col_6 = _e4518;
    }
    vec3 _e4519 = col_6;
    vec3 _e4523 = linear_to_srgb(max(_e4519, vec3(0.0)));
    float _e4524 = capture();
    if ((_e4524 > 2.5)) {
        vec2 _e4528 = pl_px;
        vec2 sp = floor(_e4528);
        float chk = fract(((sp.x + sp.y) * 0.5));
        float ycc_y = ((_e4523.y * 0.5) + ((_e4523.x + _e4523.z) * 0.25));
        float ycc_co = (_e4523.x - _e4523.z);
        float ycc_cg = (_e4523.y - ((_e4523.x + _e4523.z) * 0.5));
        return PlOut(vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0), vec4(0.0));
    }
    return PlOut(vec4(_e4523, 1.0), vec4(0.0));
}

StageIn pl_jolt(StageIn in_2) {
    StageIn o_5 = StageIn(vec4(0.0), vec2(0.0));
    bool local_145 = false;
    bool local_146 = false;
    bool local_147 = false;
    bool local_148 = false;
    vec2 q_14 = vec2(0.0);
    pl_px = in_2.position.xy;
    vec4 _e6 = _group_0_binding_4_fs.resolution;
    vec2 res_2 = _e6.xy;
    float asp_3 = (res_2.x / res_2.y);
    o_5 = in_2;
    float _e12 = now();
    float ai = (_e12 - PL_HIT);
    bool _e15 = rd_if_on();
    if (_e15) {
        local_145 = (ai > 0.0);
    } else {
        local_145 = false;
    }
    bool _e21 = local_145;
    if (_e21) {
        local_146 = (ai < RD_IF_END);
    } else {
        local_146 = false;
    }
    bool _e27 = local_146;
    if (_e27) {
        vec4 _e28 = rd_if_cut(ai);
        vec2 _e29 = anchor_xz();
        float _e31 = block_y();
        float _e34 = pl_g0_();
        vec2 _e36 = anchor_xz();
        vec4 _e41 = _group_0_binding_4_fs.camera_position;
        vec3 C_9 = (vec3(_e29.x, ((_e31 + 1.0) + _e34), _e36.y) - _e41.xyz);
        vec2 _e44 = rd_if_point(C_9);
        vec2 P_3 = clamp(_e44, vec2(0.2), vec2(0.8));
        uint fi_10 = (uint(floor((ai * 60.0))) + 300u);
        float _e56 = seed_v();
        uint sd_1 = uint(_e56);
        float _e59 = mh(fi_10, sd_1, 1265u);
        float _e61 = mh(fi_10, sd_1, 1266u);
        vec2 sh_2 = (((vec2(_e59, _e61) - vec2(0.5)) * 2.0) * _e28.z);
        float z_1 = max(_e28.y, (1.0 + (4.0 * _e28.z)));
        o_5.uv = clamp(((P_3 + ((in_2.uv - P_3) / vec2(z_1))) + (sh_2 * vec2((1.0 / asp_3), 1.0))), vec2(0.0), vec2(1.0));
        vec2 _e96 = o_5.uv;
        o_5.position = vec4((_e96 * res_2), in_2.position.zw);
    }
    vec2 _e101 = anchor_xz();
    float _e103 = block_y();
    vec2 _e108 = anchor_xz();
    vec3 tgt_1 = vec3(_e101.x, ((_e103 + 1.0) + PL_BURST), _e108.y);
    float _e115 = _group_0_binding_4_fs.mod_params[3].x;
    float _e120 = _group_0_binding_4_fs.mod_params[3].y;
    float _e125 = _group_0_binding_4_fs.mod_params[3].z;
    vec3 me_4 = vec3(_e115, _e120, _e125);
    float dist_3 = length((me_4 - tgt_1));
    float _e129 = now();
    float s_21 = ((_e129 - PL_HIT) - (dist_3 / PL_V));
    if (!((s_21 <= 0.0))) {
        local_147 = (s_21 > 7.0);
    } else {
        local_147 = true;
    }
    bool _e143 = local_147;
    if (!(_e143)) {
        float _e147 = intensity_v();
        local_148 = (_e147 <= 0.0);
    } else {
        local_148 = true;
    }
    bool _e151 = local_148;
    if (_e151) {
        StageIn _e152 = o_5;
        return _e152;
    }
    float g_6 = clamp((1.5 / (1.0 + (dist_3 / 350.0))), 0.2, 1.0);
    float hit_3 = (((0.034 * g_6) * exp((-(s_21) / 0.22))) * smoothstep(0.0, 0.015, s_21));
    vec2 ring_2 = vec2(((0.65 * sin(((s_21 * 53.0) + 0.6))) + (0.35 * sin(((s_21 * 89.0) + 2.1)))), ((0.65 * cos(((s_21 * 47.0) + 1.3))) + (0.35 * sin(((s_21 * 77.0) + 0.4)))));
    float shud = (((0.005 * g_6) * exp((-(s_21) / 1.8))) * smoothstep(0.08, 0.4, s_21));
    vec2 sh_3 = vec2((((0.55 * sin(((s_21 * 17.0) + 0.3))) + (0.3 * sin(((s_21 * 29.0) + 1.9)))) + (0.15 * sin((s_21 * 53.0)))), (((0.55 * cos(((s_21 * 15.0) + 2.2))) + (0.3 * sin(((s_21 * 31.0) + 0.7)))) + (0.15 * cos((s_21 * 59.0)))));
    vec2 off_7 = ((ring_2 * hit_3) + (sh_3 * shud));
    float roll = ((((0.018 * g_6) * exp((-(s_21) / 0.3))) * sin(((s_21 * 41.0) + 0.9))) + (((0.0025 * g_6) * exp((-(s_21) / 1.8))) * sin((s_21 * 11.0))));
    float zoom = ((1.0 + (2.2 * (hit_3 + shud))) + ((1.1 * abs(roll)) * asp_3));
    vec2 _e297 = o_5.uv;
    q_14 = (((_e297 - vec2(0.5)) * vec2(asp_3, 1.0)) / vec2(zoom));
    float _e308 = q_14.x;
    float _e312 = q_14.y;
    float _e317 = q_14.x;
    float _e321 = q_14.y;
    q_14 = (vec2(((_e308 * cos(roll)) - (_e312 * sin(roll))), ((_e317 * sin(roll)) + (_e321 * cos(roll)))) + off_7);
    vec2 _e328 = q_14;
    o_5.uv = clamp(((_e328 / vec2(asp_3, 1.0)) + vec2(0.5)), vec2(0.0), vec2(1.0));
    vec2 _e342 = o_5.uv;
    o_5.position = vec4((_e342 * res_2), in_2.position.zw);
    StageIn _e347 = o_5;
    return _e347;
}

vec4 half_px_picture(ivec2 q_15) {
    vec4 _e13 = texelFetch(_group_0_binding_6_fs, ivec2(q_15.x, ((int(uvec2(textureSize(_group_0_binding_6_fs, 0).xy).y) - 1) - q_15.y)), 0);
    return _e13;
}

vec4 half_px_extra(ivec2 q_16) {
    vec4 _e13 = texelFetch(_group_0_binding_7_fs, ivec2(q_16.x, ((int(uvec2(textureSize(_group_0_binding_7_fs, 0).xy).y) - 1) - q_16.y)), 0);
    return _e13;
}

PlOut pl_up(vec2 pos, float len_2) {
    vec4 acc_5 = vec4(0.0);
    float sw = 0.0;
    float best_w = -1.0;
    float best_t = 1000000000.0;
    float near_dz = 1000000000.0;
    vec4 near_c = vec4(0.0, 0.0, 0.0, 1.0);
    float near_t = 1000000000.0;
    float debris = 10000.0;
    float debris_hi = 0.0;
    int k_18 = 0;
    int k_19 = 0;
    ivec2 hs_2 = ivec2(uvec2(textureSize(_group_0_binding_6_fs, 0).xy));
    vec2 h_10 = ((floor(pos) * 0.5) - vec2(0.25));
    ivec2 i0_1 = ivec2(floor(h_10));
    vec2 f_22 = (h_10 - floor(h_10));
    float lp_1 = min(len_2, 60000.0);
    bool loop_init_28 = true;
    while(true) {
        if (!loop_init_28) {
            int _e109 = k_18;
            k_18 = (_e109 + 1);
        }
        loop_init_28 = false;
        int _e42 = k_18;
        if ((_e42 < 4)) {
        } else {
            break;
        }
        {
            int _e45 = k_18;
            int _e48 = k_18;
            ivec2 o_12 = ivec2((_e45 & 1), (_e48 >> 1u));
            ivec2 q_33 = min(max((i0_1 + o_12), ivec2(0)), (hs_2 - ivec2(1)));
            vec4 _e59 = half_px_picture(q_33);
            vec4 _e60 = half_px_extra(q_33);
            float bw = (((o_12.x == 1) ? f_22.x : (1.0 - f_22.x)) * ((o_12.y == 1) ? f_22.y : (1.0 - f_22.y)));
            float dz = (abs((_e60.x - lp_1)) / max(lp_1, 1.0));
            if ((_e60.z > 0.5)) {
                float _e87 = debris;
                debris = min(_e87, _e60.z);
                float _e90 = debris_hi;
                debris_hi = max(_e90, _e60.w);
            }
            float w_21 = (bw * exp((-(dz) * 24.0)));
            vec4 _e98 = acc_5;
            acc_5 = (_e98 + (_e59 * w_21));
            float _e101 = sw;
            sw = (_e101 + w_21);
            float _e103 = best_w;
            if ((w_21 > _e103)) {
                best_w = w_21;
                best_t = _e60.y;
            }
            float _e106 = near_dz;
            if ((dz < _e106)) {
                near_dz = dz;
                near_c = _e59;
                near_t = _e60.y;
            }
        }
    }
    float _e112 = debris;
    float _e113 = debris_hi;
    debris = ((_e113 > 0.5) ? _e112 : 0.0);
    float _e118 = sw;
    if ((_e118 < 0.001)) {
        bool loop_init_29 = true;
        while(true) {
            if (!loop_init_29) {
                int _e155 = k_19;
                k_19 = (_e155 + 1);
            }
            loop_init_29 = false;
            int _e123 = k_19;
            if ((_e123 < 16)) {
            } else {
                break;
            }
            {
                int _e126 = k_19;
                int _e131 = k_19;
                ivec2 q_34 = min(max((i0_1 + ivec2(((_e126 & 3) - 1), ((_e131 >> 2u) - 1))), ivec2(0)), (hs_2 - ivec2(1)));
                vec4 _e144 = half_px_extra(q_34);
                float dz_1 = (abs((_e144.x - lp_1)) / max(lp_1, 1.0));
                float _e151 = near_dz;
                if ((dz_1 < _e151)) {
                    near_dz = dz_1;
                    vec4 _e153 = half_px_picture(q_34);
                    near_c = _e153;
                    near_t = _e144.y;
                }
            }
        }
        vec4 _e158 = near_c;
        float _e159 = near_t;
        float _e160 = debris;
        float _e161 = debris_hi;
        return PlOut(_e158, vec4(_e159, _e160, _e161, 0.0));
    }
    vec4 _e165 = acc_5;
    float _e166 = sw;
    float _e169 = best_t;
    float _e170 = debris;
    float _e171 = debris_hi;
    return PlOut((_e165 / vec4(_e166)), vec4(_e169, _e170, _e171, 0.0));
}

void main() {
    StageIn in0_1 = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    StageIn _e3 = pl_jolt(in0_1);
    float _e5 = depth_at(_e3.uv);
    vec3 _e7 = world_offset(_e3.uv, _e5);
    bool _e9 = is_sky(_e5);
    float len_6 = (!(_e9) ? length(_e7) : 1000000000.0);
    PlOut _e15 = pl_up(_e3.position.xy, len_6);
    PlOut _e31 = rod(_e3, 2u, _e15.c, vec3(((_e15.e.x >= 60000.0) ? 1000000000.0 : _e15.e.x), _e15.e.y, _e15.e.z));
    _fs2p_location0 = _e31.c;
    return;
}

