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
struct CpChunk {
    vec3 p;
    vec3 v;
    float s;
    float live;
};
struct CpLit {
    vec4 l0_;
    vec4 l1_;
    vec2 r;
};
struct CpOut {
    vec4 c;
    vec4 e;
};
struct CpHalf {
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
const float CP_LEN = 37.5;
const float CP_FADE = 7.0;
const float CP_V = 343.0;
const uint CP_B = 16u;
const uint CP_BW = 8u;
const uint CP_HF = 1024u;
const uint CP_DB = 10496u;
const uint CP_DW = 10u;
const int CP_DPB = 24;
const int CP_NMAX = 14;
const float CP_HB = 632.0;
const float CP_FR = 30.0;
const float CP_FH = 58.0;
const int CP_NF = 18;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

float cp_cap = 1000000000.0;

vec4 cp_fq[18] = vec4[18](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

vec4 cp_ft0_ = vec4(0.0);

vec4 cp_ft1_ = vec4(0.0);

vec4 cp_fsk = vec4(0.0);

uniform sampler2D _group_0_binding_6_fs;

uniform sampler2D _group_0_binding_7_fs;

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

uint md_len_read() {
    uvec2 d_10 = uvec2(textureSize(_group_0_binding_5_fs, 0).xy);
    uvec4 _e10 = texelFetch(_group_0_binding_5_fs, ivec2(0, (int(d_10.y) - 1)), 0);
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
    float f_10 = _group_0_binding_4_fs.view_params.y;
    return ((n_3 * f_10) / ((depth_1 * (f_10 - n_3)) + n_3));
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
    vec3 lo_1 = (c_1 / vec3(12.92));
    vec3 hi = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi, lo_1, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_2 = (c_2 * 12.92);
    vec3 hi_1 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_1, lo_2, lessThanEqual(c_2, vec3(0.0031308)));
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
    int i_21 = int((_e5 + 0.5));
    if ((i_21 <= 0)) {
        return c_3;
    }
    switch(i_21) {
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
    vec2 i_22 = floor(p_2);
    vec2 f_11 = fract(p_2);
    vec2 u_7 = ((f_11 * f_11) * (vec2(3.0) - (2.0 * f_11)));
    float _e10 = hash21_(i_22);
    float _e15 = hash21_((i_22 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_22 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_22 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_7.x), mix(_e20, _e25, u_7.x), u_7.y);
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
    vec3 i_23 = floor(p_4);
    vec3 f_12 = fract(p_4);
    vec3 u_8 = ((f_12 * f_12) * (vec3(3.0) - (2.0 * f_12)));
    float _e10 = hash31_(i_23);
    float _e16 = hash31_((i_23 + vec3(1.0, 0.0, 0.0)));
    float a_16 = mix(_e10, _e16, u_8.x);
    float _e24 = hash31_((i_23 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_23 + vec3(1.0, 1.0, 0.0)));
    float b_19 = mix(_e24, _e30, u_8.x);
    float _e38 = hash31_((i_23 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_23 + vec3(1.0, 0.0, 1.0)));
    float c_18 = mix(_e38, _e44, u_8.x);
    float _e52 = hash31_((i_23 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_23 + vec3(1.0, 1.0, 1.0)));
    float d_11 = mix(_e52, _e58, u_8.x);
    return mix(mix(a_16, b_19, u_8.y), mix(c_18, d_11, u_8.y), u_8.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_11 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_7 = ((q_11 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_11);
    float _e22 = vnoise3_(r_7);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_6 = ((x * 747796405u) + 2891336453u);
    uint w_6 = (((s_6 >> ((s_6 >> 28u) + 4u)) ^ s_6) * 277803737u);
    return ((w_6 >> 22u) ^ w_6);
}

float fh21_(vec2 p_6) {
    uvec2 q_12 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_12.y);
    uint _e8 = pcg((q_12.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_13 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_13.z);
    uint _e9 = pcg((q_13.y ^ _e7));
    uint _e11 = pcg((q_13.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_24 = floor(p_8);
    vec2 f_13 = fract(p_8);
    vec2 u_9 = ((f_13 * f_13) * (vec2(3.0) - (2.0 * f_13)));
    float _e10 = fh21_(i_24);
    float _e15 = fh21_((i_24 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_24 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_24 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_9.x), mix(_e22, _e27, u_9.x), u_9.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_25 = floor(p_10);
    vec3 f_14 = fract(p_10);
    vec3 u_10 = ((f_14 * f_14) * (vec3(3.0) - (2.0 * f_14)));
    float _e10 = fh31_(i_25);
    float _e16 = fh31_((i_25 + vec3(1.0, 0.0, 0.0)));
    float a_17 = mix(_e10, _e16, u_10.x);
    float _e24 = fh31_((i_25 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_25 + vec3(1.0, 1.0, 0.0)));
    float b_20 = mix(_e24, _e30, u_10.x);
    float _e38 = fh31_((i_25 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_25 + vec3(1.0, 0.0, 1.0)));
    float c_19 = mix(_e38, _e44, u_10.x);
    float _e52 = fh31_((i_25 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_25 + vec3(1.0, 1.0, 1.0)));
    float d_12 = mix(_e52, _e58, u_10.x);
    return mix(mix(a_17, b_20, u_10.y), mix(c_19, d_12, u_10.y), u_10.z);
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
    float c_20 = cos(_e0);
    float s_7 = sin(_e0);
    return vec4(c_20, s_7, -(s_7), c_20);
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
    float len_2 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_2));
    vec2 nrm = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_11 = clamp((dot(ap, dir_1) / len_2), 0.0, 1.0);
    float _e23 = bolt_disp(len_2, u_11, seed_1, tq_1);
    float off_2 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_11 * len_2));
    float d_13 = length(vec2(off_2, along));
    float w_7 = (wid * (1.0 - (0.75 * u_11)));
    float core_1 = exp(-(pow((d_13 / w_7), 2.0)));
    float g = (1.0 / (1.0 + pow((d_13 / (w_7 * 3.0)), 2.0)));
    return vec3(core_1, (g * g), u_11);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_12 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_14 = length((p_14 - (a_2 + (ab_1 * u_12))));
    float ww = (w * (1.0 - (0.65 * u_12)));
    return vec2(exp(-(pow((d_14 / ww), 2.0))), (1.0 / (1.0 + pow((d_14 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_18 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_15 = ((r * cos(a_18)) - (R * 0.5));
    return (exp(-(pow((d_15 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_14 = (d_2 * 140.0);
    vec3 f_15 = (fract(q_14) - vec3(0.5));
    float _e11 = fh31_((floor(q_14) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_15, f_15)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_2 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze_2);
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
    vec3 c_21 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_21, _e14, (sky_env * 0.94));
    }
    return c_21;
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
    float c_22 = cos(ang_1);
    float s_8 = sin(ang_1);
    return (((v_3 * c_22) + (cross(a_3, v_3) * s_8)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_22)));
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
    float tc = dot(H_2, rd_1);
    float b_21 = length((H_2 - (rd_1 * tc)));
    float t0_5 = max((tc - infl), 0.0);
    if ((b_21 < infl)) {
        local_9 = ((tc + infl) > 0.0);
    } else {
        local_9 = false;
    }
    bool _e54 = local_9;
    if (_e54) {
        local_10 = (scene_len > t0_5);
    } else {
        local_10 = false;
    }
    bool _e59 = local_10;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_5) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_5;
        vec3 _e69 = pp;
        vec3 _e70 = v_4;
        vec3 hv = cross(_e69, _e70);
        float h2_2 = dot(hv, hv);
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
                v_4 = normalize((_e116 - ((((1.5 * h2_2) * _e119) / vec3(((r2_ * r2_) * r_8))) * dt_1)));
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
                    vec3 x_9 = mix(prev, _e155, (s0_ / (s0_ - s1_)));
                    float dr = length(x_9);
                    if ((dr > 2.34)) {
                        local_14 = (dr < DISK_OUT);
                    } else {
                        local_14 = false;
                    }
                    bool _e167 = local_14;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_9, e1_), dot(x_9, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_15 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_15 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_9));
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
        float w_8 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_4;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_8));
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
            vec2 uvb = mix(uv2_, _e311.xy, w_8);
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
                local_17 = (w_8 < 0.01);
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
        L.w = w_8;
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
    vec3 i_26 = floor(p_15);
    vec3 f_16 = (p_15 - i_26);
    vec3 u_14 = (((f_16 * f_16) * f_16) * ((f_16 * ((f_16 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_26);
    float n000_ = dot(_e15, f_16);
    vec3 _e22 = grad3_((i_26 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_16 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_26 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_16 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_26 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_16 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_26 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_16 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_26 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_16 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_26 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_16 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_26 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_16 - vec3(1.0, 1.0, 1.0)));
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
    vec2 i_27 = floor(p_17);
    vec2 f_17 = (p_17 - i_27);
    vec2 u_15 = (((f_17 * f_17) * f_17) * ((f_17 * ((f_17 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_27);
    float a_19 = dot(_e15, f_17);
    vec2 _e21 = grad2_((i_27 + vec2(1.0, 0.0)));
    float b_22 = dot(_e21, (f_17 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_27 + vec2(0.0, 1.0)));
    float c_23 = dot(_e31, (f_17 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_27 + vec2(1.0, 1.0)));
    float d_16 = dot(_e41, (f_17 - vec2(1.0, 1.0)));
    return ((mix(mix(a_19, b_22, u_15.x), mix(c_23, d_16, u_15.x), u_15.y) * 0.9) + 0.5);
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
    uint i_28 = uint(fi_4);
    uint s_10 = uint(seed_11);
    float _e5 = mh(i_28, s_10, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_28, s_10, 6u);
        uint c_24 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_24, s_10, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_24, s_10, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_28, s_10, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_28, s_10, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_24, s_10, 3u);
        float _e54 = mh(i_28, s_10, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_28, s_10, 1u);
    float a_20 = (_e60 * TAU);
    float _e65 = mh(i_28, s_10, 2u);
    float r_9 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_28, s_10, 3u);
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
    float e_5 = (elev + (((_e20 - 0.5) * 0.3) * spread));
    return vec3((cos(e_5) * cos(phi)), sin(e_5), (cos(e_5) * sin(phi)));
}

vec3 ray_seg(vec3 rd_2, vec3 a_5, vec3 b_3) {
    float s_1 = 0.0;
    vec3 ab_2 = (b_3 - a_5);
    float l2_1 = max(dot(ab_2, ab_2), 1e-6);
    float rab = dot(rd_2, ab_2);
    float den_2 = (l2_1 - (rab * rab));
    s_1 = clamp(((den_2 > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den_2) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_7 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_7) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_7) - (a_5 + (ab_2 * _e37)))), t_7, _e42);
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
    vec2 c_25 = floor((q_6 / size));
    vec2 fr = (q_6 - (c_25 * size));
    float e_6 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_6)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_25 * vec2(1.0, 1.7)) + (size * 0.37)));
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
    vec3 e_7 = mix(ground_1, (grey * 1.1), smoothstep(-0.28, 0.0, r_4.y));
    vec3 glare = (((vec3(1.0, 0.88, 0.7) * pow(max(dot(r_4, normalize(vec3(sun.x, -(abs(sun.y)), sun.z))), 0.0), 24.0)) * 1.1) * day);
    return (mix(e_7, (grey * 0.9), smoothstep(0.0, 0.5, r_4.y)) + glare);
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
    vec2 q_16 = h.q;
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
    float _e78 = fh21_((floor((q_16 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_16.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_16.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_1 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_16, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_16 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_16 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_16 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_16.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_16.x * 0.015), (q_16.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_16 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_16 / _e123.zw))))) {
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
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_16.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_16.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_16.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_26 = (abs(q_16.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_16.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_16 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_16.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_16.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_16.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc_1 = floor((q_16 / vec2(16.0)));
            float _e490 = fh21_((sc_1 + vec2(5.0, 83.0)));
            vec2 dv = (q_16 - ((sc_1 + vec2(0.5)) * 16.0));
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
        float _e579 = ms_tier(q_16, h.kind);
        float edge_1 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_16);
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
        float _e620 = ms_line((abs((fract(((q_16.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_16.x / 120.0) + 0.5)), (floor((q_16.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_16.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_16, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_1));
        if ((h.kind > 0)) {
            float row = floor((q_16.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_16.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_16.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_17 = length((q_16 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_17, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_16.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_18 = length((q_16 - vec2(lx, (sign(q_16.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_16.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_18, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_8 = (q_16 - vec2(70.0, 0.0));
            float re = length(e_8);
            float ae = atan(e_8.y, e_8.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_8 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
            float ribs = smoothstep(0.2, 0.6, (abs((fract(((ae / 1.0471976) * 4.0)) - 0.5)) * 2.0));
            tone = (0.45 + (0.4 * ribs));
            rough = 0.5;
            vec3 hot_2 = mix(vec3(0.15, 1.8, 0.35), vec3(3.5, 5.0, 3.6), core);
            vec3 _e854 = emit;
            emit = (_e854 + (hot_2 * (((1.0 - smoothstep(5.0, (5.0 + fp_2), de)) * (((0.3 * on_1) + (7.0 * core)) + (6.0 * beam))) + (exp((-(de) / 6.0)) * ((0.2 * on_1) + (2.5 * core))))));
            vec3 _e883 = emit;
            emit = (_e883 + ((vec3(4.5, 6.0, 4.5) * (1.0 - smoothstep(9.0, (9.0 + fp_2), re))) * (((0.2 * on_1) + (10.0 * core)) + (10.0 * beam))));
            vec3 _e905 = emit;
            float _e909 = ms_line((re - 18.0), 0.6, fp_2);
            float _e913 = ms_line((re - 42.0), 0.8, fp_2);
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_1));
        } else {
            if ((h.kind == 6)) {
                vec2 hq = (q_16 - vec2(-290.0, 0.0));
                float _e937 = ms_line((abs((fract(((hq.y / 16.0) + 0.5)) - 0.5)) * 16.0), 1.2, fp_2);
                float docked = max(((abs((fract((hq.x / 30.0)) - 0.5)) * 30.0) - 9.0), ((abs((fract((hq.y / 16.0)) - 0.5)) * 16.0) - 4.0));
                float _e965 = fh21_(floor((hq / vec2(30.0))));
                tone = (0.35 * (0.8 + (0.4 * _e965)));
                rough = 0.7;
                vec3 inner_2 = ((vec3(0.8, 1.6, 0.9) * (0.25 + (1.2 * _e937))) * on_1);
                vec3 _e983 = emit;
                emit = (_e983 + (inner_2 * ((docked < 0.0) ? 0.1 : 1.0)));
            } else {
                if ((h.kind == 3)) {
                    int k_14 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_16 + vec2(1.0, 0.0)), k_14);
                    float _e1017 = ms_tier((q_16 - vec2(1.0, 0.0)), k_14);
                    float _e1023 = ms_tier((q_16 + vec2(0.0, 1.0)), k_14);
                    float _e1028 = ms_tier((q_16 - vec2(0.0, 1.0)), k_14);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_16);
                    } else {
                        vec2 hq_1 = (q_16 - vec2(-290.0, 0.0));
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
                float u_19 = ((h.kind == 5) ? (atan(q_16.y, (q_16.x - MS_EM_X)) * MS_EYE_R) : dot(q_16, vec2(-(_e1076), _e1079)));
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
                    local_34 = (q_16.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_16.y / 14.0)) - 0.5)) * 14.0);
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
                    bool big_1 = (h.h > MS_TIER_C);
                    float pitch = (big_1 ? 90.0 : 50.0);
                    float r_11 = (big_1 ? 34.0 : 14.0);
                    float zc = ((floor((q_16.y / pitch)) + 0.5) * pitch);
                    float vc = (big_1 ? 103.0 : 14.0);
                    float d_19 = length(vec2((q_16.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big_1 ? 200.0 : 160.0))) {
                        local_36 = (d_19 < (r_11 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_19, r_11)));
                        float _e1323 = ms_line((d_19 - r_11), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_11 * 0.2), r_11, d_19)) * 1.2));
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
            float rr_1 = length(((cam_3.xz + (rd0_.xz * t_cl)) - base_1.c));
            float ripple = (exp(-(pow(((rr_1 - (tr * 650.0)) / (40.0 + (tr * 15.0))), 2.0))) * exp((-(tr) * 0.8)));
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
        bool up_3 = (mode_1 == 4);
        float head = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_3 ? 0.0 : head), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_3 ? 0.0 : (head - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_3 ? ((MS_TOP - head) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_3 ? 30000.0 : 0.0)), _e130.y) - cam_4));
        float w_9 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_52 = (_e151.y > scene_len_1);
        } else {
            local_52 = false;
        }
        bool _e163 = local_52;
        float vis = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_9), 2.0)))) * (3.0 / w_9)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis) * k_7));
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
                float w_10 = max((16.0 + (30.0 * _e236.z)), (_e236.y * 0.0015));
                if (!(sky_1)) {
                    local_54 = (_e236.y > scene_len_1);
                } else {
                    local_54 = false;
                }
                bool _e252 = local_54;
                float vis_1 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_10), 2.0)))) * (16.0 / w_10)) * (1.0 - _e236.z)) * 0.8) * vis_1) * k_7));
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
                float w_11 = max((1.2 + (0.8 * core_env)), (_e48.y * 0.0012));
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
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_11 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_11 * 2.5)), 2.0))))) * (1.2 / w_11)) * conv_env) * flick_1) * vis_2) * k_8));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_1 = dot(focus_1, rdb);
        if ((tc_1 > 0.0)) {
            float dc_1 = length((focus_1 - (rdb * tc_1)));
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
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc_1 / R_1), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc_1) / R_1))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc_1) / (R_1 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

float cp_w(uint i_11) {
    uint _e1 = md_len();
    if ((i_11 >= _e1)) {
        return 0.0;
    }
    uint _e4 = md_at(i_11);
    return uintBitsToFloat(_e4);
}

int cp_n() {
    float _e1 = cp_w(0u);
    return min(int((_e1 + 0.5)), CP_NMAX);
}

vec2 cp_dir() {
    float _e1 = cp_w(1u);
    float _e3 = cp_w(2u);
    return vec2(_e1, _e3);
}

vec3 cp_wind() {
    float _e1 = cp_w(3u);
    float _e3 = cp_w(4u);
    return vec3(_e1, 0.0, _e3);
}

vec4 cp_bomb(int b_6) {
    uint o_4 = (CP_B + (CP_BW * uint(b_6)));
    float _e8 = cp_w((o_4 + 1u));
    float _e11 = cp_w((o_4 + 3u));
    float _e14 = cp_w((o_4 + 2u));
    float _e15 = cp_w(o_4);
    return vec4(_e8, _e11, _e14, _e15);
}

float cp_size(int b_7) {
    float _e8 = cp_w(((CP_B + (CP_BW * uint(b_7))) + 4u));
    return max(_e8, 0.5);
}

float cp_plane_along(float t_4) {
    float _e2 = cp_w(13u);
    float _e4 = cp_w(10u);
    float _e6 = cp_w(11u);
    return (_e2 + (_e4 * (t_4 - _e6)));
}

float cp_release(int b_8) {
    float _e2 = cp_w(11u);
    float _e4 = cp_w(12u);
    int _e6 = cp_n();
    return (_e2 + (_e4 * ((float(b_8) / max(float((_e6 - 1)), 1.0)) - 0.5)));
}

vec3 cp_fall(int b_9, float t_5) {
    vec4 _e2 = cp_bomb(b_9);
    float _e3 = cp_release(b_9);
    vec2 _e4 = cp_dir();
    float _e6 = cp_w(8u);
    float _e9 = cp_w(9u);
    float _e15 = cp_plane_along(_e3);
    vec3 rel = (vec3(_e6, 629.0, _e9) + (vec3(_e4.x, 0.0, _e4.y) * _e15));
    float u_20 = clamp(((t_5 - _e3) / max((_e2.w - _e3), 0.1)), 0.0, 1.0);
    float fwd = (1.0 - ((1.0 - u_20) * (1.0 - u_20)));
    return vec3(mix(rel.x, _e2.x, fwd), mix(rel.y, _e2.y, (u_20 * u_20)), mix(rel.z, _e2.z, fwd));
}

float cp_ellipsoid(vec3 e, vec3 r_5) {
    float k0_ = length((e / r_5));
    float k1_ = length((e / (r_5 * r_5)));
    return ((k0_ * (k0_ - 1.0)) / max(k1_, 0.0001));
}

float cp_smin(float a_8, float b_10, float k_9) {
    float h_7 = clamp((0.5 + ((0.5 * (b_10 - a_8)) / k_9)), 0.0, 1.0);
    return (mix(b_10, a_8, h_7) - ((k_9 * h_7) * (1.0 - h_7)));
}

float cp_dome(vec3 p_20) {
    float hmax = 0.0;
    uint c_12 = 0u;
    vec3 b_23 = floor((p_20 - vec3(0.5)));
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            uint _e83 = c_12;
            c_12 = (_e83 + 1u);
        }
        loop_init_7 = false;
        uint _e9 = c_12;
        if ((_e9 < 8u)) {
        } else {
            break;
        }
        {
            uint _e12 = c_12;
            uint _e16 = c_12;
            uint _e22 = c_12;
            vec3 o_5 = vec3(float((_e12 & 1u)), float(((_e16 >> 1u) & 1u)), float((_e22 >> 2u)));
            vec3 cell_1 = (b_23 + o_5);
            uvec3 q_17 = uvec3(ivec3(cell_1));
            uint _e35 = pcg((q_17.z + 81u));
            uint _e37 = pcg((q_17.y ^ _e35));
            uint _e39 = pcg((q_17.x ^ _e37));
            vec3 jit = ((vec3(float((_e39 & 1023u)), float(((_e39 >> 10u) & 1023u)), float(((_e39 >> 20u) & 1023u))) * 0.00068426196) + vec3(0.15));
            uint _e59 = pcg(_e39);
            float sz = (0.7 + ((0.55 * float((_e59 & 1023u))) / 1023.0));
            vec3 e_9 = ((cell_1 + jit) - p_20);
            float _e71 = hmax;
            hmax = max(_e71, (sz * sqrt(clamp((1.0 - ((dot(e_9, e_9) * 1.7) / (sz * sz))), 0.0, 1.0))));
        }
    }
    float _e86 = hmax;
    return _e86;
}

vec3 cp_rot(int k_10, vec3 p_21) {
    if ((k_10 == 0)) {
        return (mat3x3(vec3(-0.0014, 0.9977, -0.0674), vec3(-0.2224, -0.066, -0.9727), vec3(-0.975, 0.0136, 0.222)) * p_21);
    }
    if ((k_10 == 1)) {
        return (mat3x3(vec3(-0.6616, 0.1124, 0.7414), vec3(-0.4826, -0.8205, -0.3063), vec3(0.5739, -0.5605, 0.5971)) * p_21);
    }
    return (mat3x3(vec3(-0.9891, -0.1223, 0.0816), vec3(0.0968, -0.9594, -0.2651), vec3(0.1107, -0.2543, 0.9608)) * p_21);
}

float cp_land(vec2 q_7) {
    float _e2 = cp_w(CP_HF);
    if ((_e2 < 2.0)) {
        return 0.0;
    }
    uint n_5 = uint((_e2 + 0.5));
    uint _e9 = md_len();
    if ((_e9 < (1032u + (n_5 * n_5)))) {
        return 0.0;
    }
    float _e16 = cp_w(1025u);
    float step_ = ((2.0 * _e16) / (_e2 - 1.0));
    vec2 fc_1 = clamp(((q_7 + vec2(_e16)) / vec2(step_)), vec2(0.0), vec2((_e2 - 1.001)));
    uvec2 i0_ = uvec2(floor(fc_1));
    vec2 t_8 = (fc_1 - floor(fc_1));
    uint b_24 = ((1032u + (i0_.y * n_5)) + i0_.x);
    uint _e42 = md_at(b_24);
    uint _e45 = md_at((b_24 + 1u));
    uint _e47 = md_at((b_24 + n_5));
    uint _e51 = md_at(((b_24 + n_5) + 1u));
    uvec4 c_26 = uvec4(_e42, _e45, _e47, _e51);
    vec4 hv_2 = ((vec4((c_26 & uvec4(65535u))) / vec4(8.0)) - vec4(512.0));
    return mix(mix(hv_2.x, hv_2.y, t_8.x), mix(hv_2.z, hv_2.w, t_8.x), t_8.y);
}

vec3 cp_body_dim(float a_9, float s_3) {
    if ((s_3 > 1.4)) {
        float _e9 = cp_cap;
        return vec3(min(((CP_FR * s_3) * 1.5), _e9), (((CP_FH * s_3) * (1.0 + (0.008 * min(a_9, 25.0)))) + ((CP_FR * s_3) * 0.7)), (s_3 * (3.0 + (2.6 * min(a_9, 24.0)))));
    }
    float R_2 = (((26.0 * s_3) * (0.25 + (0.75 * (1.0 - exp((-(a_9) / 0.3)))))) * (1.0 + (0.02 * a_9)));
    float H_3 = (s_3 * ((11.0 + (16.0 * (1.0 - exp((-(a_9) / 0.7))))) + (0.35 * min(a_9, 25.0))));
    return vec3(R_2, H_3, (s_3 * ((3.0 * min(a_9, 2.0)) + (0.15 * a_9))));
}

void cp_final_prep(float a_10, float s_4, uint hsh) {
    vec3 wd = vec3(0.0);
    int i_12 = 0;
    float t0_ = 0.0;
    float hf = 0.0;
    float rad = 0.0;
    float off_1 = 0.0;
    float tau_1 = 0.0;
    vec3 c_13 = vec3(0.0);
    bool local_60 = false;
    vec3 _e3 = cp_wind();
    wd = _e3;
    vec3 _e9 = wd;
    vec3 _e10 = wd;
    vec3 _e16 = wd;
    wd = ((length(_e16) > 0.05) ? (_e9 / vec3(max(length(_e10), 0.0001))) : vec3(1.0, 0.0, 0.0));
    float H_4 = ((CP_FH * s_4) * (1.0 + (0.008 * min(a_10, 25.0))));
    float lean = (s_4 * (3.0 + (2.6 * min(a_10, 24.0))));
    float grow = (1.0 + (0.012 * max((a_10 - 6.0), 0.0)));
    float _e46 = cp_cap;
    float fit = min(1.0, (_e46 / ((CP_FR * s_4) * 1.5)));
    cp_ft1_ = vec4(0.0, 0.0, 0.0, 0.0);
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e307 = i_12;
            i_12 = (_e307 + 1);
        }
        loop_init_8 = false;
        int _e62 = i_12;
        if ((_e62 < CP_NF)) {
        } else {
            break;
        }
        {
            int _e65 = i_12;
            uint iu = uint(_e65);
            float _e68 = mh(iu, hsh, 1520u);
            float _e70 = mh(iu, hsh, 1521u);
            float _e72 = mh(iu, hsh, 1522u);
            t0_ = 0.0;
            hf = 0.0;
            rad = 0.0;
            off_1 = 0.0;
            tau_1 = 0.0;
            int _e83 = i_12;
            if ((_e83 < 5)) {
                t0_ = (0.25 * _e68);
                int _e88 = i_12;
                hf = ((0.75 + (0.3 * (float(_e88) / 5.0))) + (0.05 * _e70));
                rad = ((CP_FR * s_4) * (0.55 + (0.2 * _e72)));
                off_1 = ((CP_FR * s_4) * (0.35 + (0.65 * _e70)));
                tau_1 = (0.55 + (0.35 * _e72));
            } else {
                int _e117 = i_12;
                if ((_e117 < 11)) {
                    t0_ = (0.2 + (1.3 * _e68));
                    int _e124 = i_12;
                    hf = ((0.38 + (0.3 * (float((_e124 - 5)) / 6.0))) + (0.06 * _e70));
                    rad = ((CP_FR * s_4) * (0.45 + (0.15 * _e72)));
                    off_1 = ((CP_FR * s_4) * (0.3 + (0.6 * _e70)));
                    tau_1 = (0.8 + (0.5 * _e72));
                } else {
                    int _e155 = i_12;
                    t0_ = (0.5 + ((4.6 * (float((_e155 - 11)) + _e68)) / 7.0));
                    hf = (0.08 + (0.42 * _e70));
                    rad = ((CP_FR * s_4) * (0.3 + (0.14 * _e72)));
                    off_1 = ((CP_FR * s_4) * (0.1 + (0.35 * _e72)));
                    tau_1 = (1.0 + (0.9 * _e68));
                }
            }
            float _e188 = t0_;
            float sg = (a_10 - _e188);
            if ((sg <= 0.0)) {
                int _e193 = i_12;
                cp_fq[_e193] = vec4(0.0, -10000.0, 0.0, 0.0);
                continue;
            }
            float _e201 = tau_1;
            float rise = (1.0 - exp((-(sg) / _e201)));
            float _e206 = rad;
            float _e208 = tau_1;
            float r_13 = (((_e206 * (0.22 + (0.78 * (1.0 - exp((-(sg) / (0.45 * _e208))))))) * grow) * fit);
            float _e222 = hf;
            float hh_1 = (5.0 + ((_e222 * H_4) * rise));
            float foot = clamp(((hh_1 - 5.0) / (0.45 * H_4)), 0.0, 1.0);
            float spread_1 = (((0.35 + (0.65 * rise)) * (0.15 + ((0.85 * foot) * foot))) * fit);
            float _e246 = mh(iu, hsh, 1523u);
            float ang_5 = (TAU * _e246);
            float _e249 = off_1;
            float _e253 = off_1;
            vec3 _e257 = wd;
            c_13 = (vec3(((cos(ang_5) * _e249) * spread_1), hh_1, ((sin(ang_5) * _e253) * spread_1)) + (_e257 * (lean * pow(clamp((hh_1 / H_4), 0.0, 1.0), 1.6))));
            float _e268 = c_13.y;
            float _e270 = c_13.y;
            c_13.y = (_e268 - (12.0 * (1.0 - smoothstep(10.0, 70.0, _e270))));
            int _e279 = i_12;
            float rr_2 = (r_13 * ((_e279 >= 11) ? 0.8 : 1.0));
            int _e287 = i_12;
            vec3 _e289 = c_13;
            cp_fq[_e287] = vec4(_e289, rr_2);
            int _e291 = i_12;
            if ((_e291 >= 11)) {
                float _e297 = c_13.y;
                float _e300 = cp_ft1_.y;
                local_60 = (_e297 >= _e300);
            } else {
                local_60 = false;
            }
            bool _e303 = local_60;
            if (_e303) {
                vec3 _e305 = c_13;
                cp_ft1_ = vec4(_e305, rr_2);
            }
        }
    }
    float _e313 = cp_ft1_.w;
    cp_ft0_ = vec4(0.0, -12.0, 0.0, min((max(_e313, 1.0) * 1.3), ((((8.0 + (34.0 * clamp((a_10 / 1.2), 0.0, 1.0))) * s_4) * 0.8) * fit)));
    float _e338 = cp_ft1_.w;
    cp_ft1_.w = (_e338 * 0.8);
    float _e359 = cp_cap;
    float skr = min((((12.0 + (52.0 * clamp((a_10 / 1.8), 0.0, 1.0))) * s_4) * (1.0 + (0.01 * max((a_10 - 2.0), 0.0)))), (_e359 * 1.25));
    cp_fsk = vec4(0.0, (9.0 * s_4), 0.0, skr);
    return;
}

float cp_final_d(vec3 p_22, vec4 B, vec2 S) {
    float d_6 = 1000000.0;
    int i_13 = 0;
    vec3 q_18 = (p_22 - B.xyz);
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            int _e52 = i_13;
            i_13 = (_e52 + 1);
        }
        loop_init_9 = false;
        int _e9 = i_13;
        if ((_e9 < CP_NF)) {
        } else {
            break;
        }
        {
            int _e13 = i_13;
            vec4 fq = cp_fq[_e13];
            if ((fq.w <= 0.0)) {
                continue;
            }
            float low = (1.0 - smoothstep(0.0, 60.0, fq.y));
            vec3 e_10 = ((q_18 - fq.xyz) * vec3((1.0 - (0.25 * low)), (1.0 + (0.6 * low)), (1.0 - (0.25 * low))));
            float _e41 = d_6;
            float _e51 = cp_smin(_e41, ((length(e_10) - fq.w) / (1.0 + (0.6 * low))), 18.0);
            d_6 = _e51;
        }
    }
    float _e57 = cp_fsk.w;
    if ((_e57 > 0.0)) {
        float _e60 = d_6;
        float _e68 = cp_fsk.w;
        float _e71 = cp_fsk.y;
        float _e76 = cp_fsk.w;
        float _e78 = cp_ellipsoid((q_18 - vec3(0.0, -4.0, 0.0)), vec3(_e68, (_e71 + 4.0), _e76));
        float _e80 = cp_smin(_e60, _e78, 16.0);
        d_6 = _e80;
    }
    float _e83 = cp_ft1_.w;
    if ((_e83 > 0.0)) {
        vec4 _e87 = cp_ft1_;
        vec4 _e90 = cp_ft0_;
        vec3 ab_4 = (_e87.xyz - _e90.xyz);
        vec4 _e94 = cp_ft0_;
        float u_21 = clamp((dot((q_18 - _e94.xyz), ab_4) / max(dot(ab_4, ab_4), 1.0)), 0.0, 1.0);
        float _e103 = d_6;
        vec4 _e105 = cp_ft0_;
        float _e113 = cp_ft0_.w;
        float _e116 = cp_ft1_.w;
        float _e120 = cp_smin(_e103, (length(((q_18 - _e105.xyz) - (ab_4 * u_21))) - mix(_e113, _e116, u_21)), 14.0);
        d_6 = _e120;
    }
    float _e121 = d_6;
    return (_e121 + ((1.0 - S.y) * 30.0));
}

float cp_body_d(vec3 p_23, vec4 B_1, vec2 S_1, uint hsh_1) {
    float d_7 = 0.0;
    uint k_11 = 0u;
    if ((S_1.y <= 0.0)) {
        return 1000000.0;
    }
    if ((S_1.x > 1.4)) {
        float _e11 = cp_final_d(p_23, B_1, S_1);
        return _e11;
    }
    vec3 _e14 = cp_body_dim(B_1.w, S_1.x);
    vec3 _e17 = cp_wind();
    vec3 q_19 = ((p_23 - B_1.xyz) - (_e17 * (0.4 * B_1.w)));
    float _e38 = cp_ellipsoid((q_19 - vec3(0.0, (0.3 * _e14.y), 0.0)), vec3((_e14.x * 0.8), _e14.y, (_e14.x * 0.8)));
    d_7 = _e38;
    float sk_1 = (_e14.x * ((S_1.x > 1.4) ? 1.05 : 1.25));
    float _e48 = d_7;
    float _e55 = cp_ellipsoid(q_19, vec3(sk_1, ((0.35 * _e14.y) + 2.0), sk_1));
    float _e59 = cp_smin(_e48, _e55, (6.0 * S_1.x));
    d_7 = _e59;
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            uint _e120 = k_11;
            k_11 = (_e120 + 1u);
        }
        loop_init_10 = false;
        uint _e62 = k_11;
        if ((_e62 < 4u)) {
        } else {
            break;
        }
        {
            uint _e66 = k_11;
            float _e68 = mh(_e66, hsh_1, 97u);
            float ang_6 = (TAU * _e68);
            uint _e71 = k_11;
            float _e73 = mh(_e71, hsh_1, 98u);
            float rr_3 = (_e14.x * (0.25 + (0.4 * _e73)));
            uint _e80 = k_11;
            float _e82 = mh(_e80, hsh_1, 99u);
            uint _e89 = k_11;
            float _e91 = mh(_e89, hsh_1, 100u);
            float hy = ((_e14.y * (0.45 + (0.4 * _e82))) + (_e14.z * (0.5 + (0.5 * _e91))));
            uint _e99 = k_11;
            float _e101 = mh(_e99, hsh_1, 101u);
            float rad_1 = (_e14.x * (0.32 + (0.12 * _e101)));
            vec3 c_27 = vec3((cos(ang_6) * rr_3), hy, (sin(ang_6) * rr_3));
            float _e112 = d_7;
            float _e119 = cp_smin(_e112, (length((q_19 - c_27)) - rad_1), (8.0 * S_1.x));
            d_7 = _e119;
        }
    }
    float _e123 = d_7;
    return (_e123 + (((1.0 - S_1.y) * 0.6) * _e14.x));
}

vec2 cp_bodies(vec3 p_24, vec4 B0_, vec2 S0_, uint h0_, vec4 B1_, vec2 S1_, uint h1_, vec4 B2_, vec2 S2_, uint h2_) {
    float w_4 = 0.0;
    float m_1 = 0.0;
    float _e10 = cp_body_d(p_24, B0_, S0_, h0_);
    float _e11 = cp_body_d(p_24, B1_, S1_, h1_);
    float _e12 = cp_body_d(p_24, B2_, S2_, h2_);
    m_1 = _e10;
    float _e16 = m_1;
    if ((_e11 < _e16)) {
        m_1 = _e11;
        w_4 = 1.0;
    }
    float _e19 = m_1;
    if ((_e12 < _e19)) {
        m_1 = _e12;
        w_4 = 2.0;
    }
    float _e23 = cp_smin(_e10, _e11, 10.0);
    float _e25 = cp_smin(_e23, _e12, 10.0);
    float _e26 = w_4;
    return vec2(_e25, _e26);
}

vec3 cp_lumps(vec3 p_25, float d0_, float a_11, bool fine, float sc) {
    float d_8 = 0.0;
    float fray = 0.5;
    bool local_61 = false;
    float up_4 = ((sc > 1.5) ? ((2.2 * a_11) + (10.0 * min(a_11, 1.5))) : ((1.6 * min(a_11, 6.0)) + (0.3 * a_11)));
    vec4 _e24 = _group_0_binding_4_fs.camera_position;
    vec3 _e31 = cp_wind();
    vec3 q_20 = ((((p_25 + _e24.xyz) - vec3(0.0, up_4, 0.0)) - (_e31 * (0.5 * a_11))) / vec3(sc));
    vec3 _e41 = cp_rot(1, (q_20 * 0.03846154));
    float _e42 = gnoise3_(_e41);
    vec3 _e52 = cp_rot(2, ((q_20 * 0.09090909) + vec3(9.2, (-0.1 * a_11), 4.4)));
    float _e53 = gnoise3_(_e52);
    vec3 _e63 = cp_rot(0, ((q_20 * 0.06666667) + (0.3 * vec3((_e53 - 0.5)))));
    float _e64 = cp_dome(_e63);
    vec3 _e74 = cp_rot(1, ((q_20 * 0.15384616) + vec3(0.0, (-0.3 * a_11), 1.3)));
    float _e75 = cp_dome(_e74);
    float crisp = (1.0 - ((0.7 * smoothstep(14.0, 26.0, a_11)) * step(1.5, sc)));
    d_8 = (d0_ - ((((((10.0 * (_e64 - 0.45)) * crisp) + ((4.0 * (_e75 - 0.45)) * crisp)) + (8.0 * (_e42 - 0.5))) + (4.0 * (_e53 - 0.5))) * sc));
    if (fine) {
        float _e114 = d_8;
        local_61 = (_e114 < 6.0);
    } else {
        local_61 = false;
    }
    bool _e118 = local_61;
    if (_e118) {
        vec3 _e128 = cp_rot(2, ((q_20 * 0.3846154) + vec3(1.7, (-0.5 * a_11), -2.1)));
        float _e129 = cp_dome(_e128);
        float _e130 = d_8;
        d_8 = (_e130 - ((1.4 * (_e129 - 0.45)) * sc));
        vec3 _e140 = cp_rot(0, (q_20 * 0.8333333));
        float _e147 = gnoise3_((_e140 + vec3(5.0, 1.0, (-0.8 * a_11))));
        fray = _e147;
        float _e148 = d_8;
        float _e149 = fray;
        d_8 = (_e148 - ((1.2 * (_e149 - 0.5)) * sc));
    }
    float _e156 = d_8;
    float _e162 = fray;
    return vec3(_e156, (_e64 * (0.45 + (0.55 * _e75))), _e162);
}

vec2 cp_dust(vec3 q_8, float h_1, float time_4, int n_2) {
    float dsum = 0.0;
    float hmax_1 = 0.0;
    int b_11 = 0;
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e119 = b_11;
            b_11 = (_e119 + 1);
        }
        loop_init_11 = false;
        int _e10 = b_11;
        if ((_e10 < n_2)) {
        } else {
            break;
        }
        {
            int _e12 = b_11;
            vec4 _e13 = cp_bomb(_e12);
            float a_23 = (time_4 - _e13.w);
            if ((a_23 <= 0.0)) {
                continue;
            }
            int _e18 = b_11;
            float _e19 = cp_size(_e18);
            float _e35 = cp_cap;
            int _e38 = b_11;
            float Rd = min((_e19 * ((52.0 * (1.0 - exp((-(a_23) / 1.0)))) + (1.0 * min(a_23, 15.0)))), ((_e38 == (n_2 - 1)) ? (_e35 * 1.35) : 1000000000.0));
            float r_14 = length((q_8.xz - _e13.xz));
            if ((r_14 > (Rd + 22.0))) {
                continue;
            }
            float ww_2 = (6.0 + (0.12 * Rd));
            float rim = (exp(-(pow(((r_14 - Rd) / ww_2), 2.0))) * (0.25 + (0.75 * exp((-(a_23) / 4.0)))));
            float inside = (smoothstep((Rd + 3.0), (Rd - 14.0), r_14) * (0.3 + (0.7 * exp((-(a_23) / 7.0)))));
            float db = ((0.9 * rim) + (0.4 * inside));
            float _e90 = dsum;
            dsum = (_e90 + db);
            float _e92 = hmax_1;
            hmax_1 = max(_e92, (((_e19 * ((9.0 + (20.0 * (1.0 - exp((-(a_23) / 1.4))))) + (0.6 * min(a_23, 22.0)))) * (0.8 + (0.4 * rim))) * clamp((db * 2.5), 0.0, 1.0)));
        }
    }
    float _e122 = dsum;
    if ((_e122 <= 0.003)) {
        return vec2(0.0, 0.0);
    }
    float _e128 = dsum;
    float _e129 = hmax_1;
    return vec2(_e128, _e129);
}

vec2 cp_front(vec3 p_26, vec3 C, vec3 Cf, float a_12, float amp, float hs_1, float quick, float inner) {
    bool local_62 = false;
    vec3 q_21 = (p_26 - Cf);
    float r_15 = length(q_21.xz);
    vec4 _e13 = _group_0_binding_4_fs.camera_position;
    vec3 w_12 = (p_26 + _e13.xyz);
    vec3 qg = (p_26 - C);
    float _e19 = cp_land(qg.xz);
    float h_8 = (qg.y - _e19);
    if (!((h_8 > (70.0 * hs_1)))) {
        local_62 = (h_8 < -4.0);
    } else {
        local_62 = true;
    }
    bool _e30 = local_62;
    if (_e30) {
        return vec2(0.0, h_8);
    }
    float rf = (CP_V * a_12);
    float _e46 = gnoise3_(((w_12 * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, (-1.2 * a_12), 0.0)));
    float _e55 = gnoise3_(((w_12 * 0.2857143) + vec3(5.0, (-2.0 * a_12), 1.0)));
    float sf = ((((rf - r_15) + ((_e46 - 0.5) * 14.0)) + ((_e55 - 0.5) * 5.0)) - (0.25 * max(h_8, 0.0)));
    if ((sf < -3.0)) {
        return vec2(0.0, h_8);
    }
    float since = (max(sf, 0.0) / CP_V);
    float _e88 = gnoise3_(((w_12 * 0.02631579) + vec3(0.0, (-0.3 * a_12), 9.0)));
    float rise_1 = ((1.0 + (0.8 * smoothstep(0.0, 25.0, sf))) - (0.7 * smoothstep(30.0, 140.0, sf)));
    float hw_1 = ((((((4.5 + (0.006 * r_15)) * rise_1) * (0.35 + (1.2 * _e46))) * (0.6 + (0.8 * _e88))) + (1.5 * min(since, 6.0))) * hs_1);
    float up_5 = (smoothstep(hw_1, (hw_1 * 0.35), h_8) * smoothstep(-4.0, 0.0, h_8));
    float lead_1 = smoothstep(-3.0, 1.5, sf);
    float wall_1 = (1.6 * exp((-(sf) / (9.0 + (0.015 * r_15)))));
    float haze_3 = (((0.009 * exp(((-(since) * quick) / 2.5))) + (0.0025 * exp(((-(since) * quick) / 6.0)))) * (0.5 + _e55));
    float mid = smoothstep(inner, (inner * 3.0), r_15);
    float low_1 = ((((0.22 * exp(((-(since) * quick) / 3.0))) * smoothstep(0.0, 30.0, sf)) * exp((-(max(h_8, 0.0)) / (2.5 + (2.0 * _e46))))) * smoothstep(0.35, 0.7, _e88));
    return vec2(((((((((wall_1 * clamp(((1.5 * _e46) + (0.25 * _e55)), 0.0, 1.0)) * (0.35 + (1.3 * _e88))) + haze_3) * up_5) + low_1) * lead_1) * mid) * amp), h_8);
}

vec4 cp_front_march(vec3 rd_7, vec3 C_1, vec3 Cf_1, float a_13, float amp_1, float hs_2, float quick_1, float inner_1, float t0_1, float t1_, float j_1, vec3 dcol, vec3 amb) {
    float tr_1 = 1.0;
    vec3 acc_1 = vec3(0.0);
    bool local_63 = false;
    vec2 seg[3] = vec2[3](vec2(0.0), vec2(0.0), vec2(0.0));
    int ns[3] = int[3](14, 0, 0);
    bool local_64 = false;
    int order[3] = int[3](0, 2, 1);
    int si = 0;
    bool local_65 = false;
    bool local_66 = false;
    int i_14 = 0;
    float rf_1 = (CP_V * a_13);
    float a2_ = max(dot(rd_7.xz, rd_7.xz), 1e-8);
    float bb = -(dot(rd_7.xz, Cf_1.xz));
    float cc_1 = dot(Cf_1.xz, Cf_1.xz);
    float Ro = (rf_1 + 12.0);
    float Ri = max((rf_1 - 60.0), 0.0);
    float dout = ((bb * bb) - (a2_ * (cc_1 - (Ro * Ro))));
    float din = ((bb * bb) - (a2_ * (cc_1 - (Ri * Ri))));
    if (!((t1_ <= t0_1))) {
        local_63 = (dout <= 0.0);
    } else {
        local_63 = true;
    }
    bool _e55 = local_63;
    if (_e55) {
        vec3 _e56 = acc_1;
        float _e57 = tr_1;
        return vec4(_e56, _e57);
    }
    float oa_1 = ((-(bb) - sqrt(dout)) / a2_);
    float ob = ((-(bb) + sqrt(dout)) / a2_);
    seg = vec2[3](vec2(oa_1, ob), vec2(0.0, -1.0), vec2(0.0, -1.0));
    if ((din > 0.0)) {
        local_64 = (Ri > 0.0);
    } else {
        local_64 = false;
    }
    bool _e88 = local_64;
    if (_e88) {
        float ia = ((-(bb) - sqrt(din)) / a2_);
        float ib = ((-(bb) + sqrt(din)) / a2_);
        seg[0] = vec2(oa_1, ia);
        seg[1] = vec2(ib, ob);
        seg[2] = vec2(ia, ib);
        ns = int[3](10, 8, 5);
    }
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            int _e243 = si;
            si = (_e243 + 1);
        }
        loop_init_12 = false;
        int _e114 = si;
        if ((_e114 < 3)) {
        } else {
            break;
        }
        {
            int _e117 = si;
            int k2_ = order[_e117];
            float _e122 = seg[k2_].x;
            float sa = max(_e122, t0_1);
            float _e126 = seg[k2_].y;
            float sb = min(_e126, t1_);
            int n_6 = ns[k2_];
            if (!((n_6 == 0))) {
                local_65 = (sb <= sa);
            } else {
                local_65 = true;
            }
            bool _e137 = local_65;
            if (!(_e137)) {
                float _e141 = tr_1;
                local_66 = (_e141 < 0.02);
            } else {
                local_66 = true;
            }
            bool _e145 = local_66;
            if (_e145) {
                continue;
            }
            i_14 = 0;
            bool loop_init_13 = true;
            while(true) {
                if (!loop_init_13) {
                    int _e240 = i_14;
                    i_14 = (_e240 + 1);
                }
                loop_init_13 = false;
                int _e148 = i_14;
                if ((_e148 < n_6)) {
                } else {
                    break;
                }
                {
                    int _e150 = i_14;
                    float u0_ = ((float(_e150) + j_1) / float(n_6));
                    int _e155 = i_14;
                    float u1_ = (((float(_e155) + j_1) + 1.0) / float(n_6));
                    float t_9 = (sa + (((sb - sa) * u0_) * u0_));
                    float dt_2 = ((sb - sa) * ((u1_ * u1_) - (u0_ * u0_)));
                    vec3 p_29 = (rd_7 * t_9);
                    vec2 _e172 = cp_front(p_29, C_1, Cf_1, a_13, amp_1, hs_2, quick_1, inner_1);
                    float den_3 = (_e172.x * smoothstep(2.0, 30.0, t_9));
                    if ((den_3 <= 0.001)) {
                        continue;
                    }
                    float al_1 = (1.0 - exp(((-(den_3) * dt_2) * 0.3)));
                    vec4 _e189 = _group_0_binding_4_fs.camera_position;
                    vec3 wq = (p_29 + _e189.xyz);
                    float _e205 = gnoise3_(((wq * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, ((-1.2 * a_13) + 0.5), 0.0)));
                    float lo_3 = ((0.45 + (0.55 * clamp((_e172.y / 8.0), 0.0, 1.0))) * (0.55 + (0.7 * _e205)));
                    vec3 _e219 = acc_1;
                    float _e220 = tr_1;
                    acc_1 = (_e219 + ((_e220 * al_1) * ((dcol * lo_3) + ((amb * 0.6) * vec3(0.62, 0.55, 0.34)))));
                    float _e233 = tr_1;
                    tr_1 = (_e233 * (1.0 - al_1));
                    float _e237 = tr_1;
                    if ((_e237 < 0.02)) {
                        break;
                    }
                }
            }
        }
    }
    vec3 _e246 = acc_1;
    float _e247 = tr_1;
    return vec4(_e246, _e247);
}

CpChunk cp_chunk(int i_15, float a_14, vec3 C_2) {
    CpChunk o_1 = CpChunk(vec3(0.0), vec3(0.0), 0.0, 0.0);
    uint b_25 = (CP_DB + (CP_DW * uint(i_15)));
    float _e11 = cp_w((b_25 + 5u));
    float tau_2 = (a_14 - _e11);
    float _e16 = cp_w((b_25 + 6u));
    o_1.s = _e16;
    o_1.live = 0.0;
    if ((tau_2 <= 0.0)) {
        CpChunk _e21 = o_1;
        return _e21;
    }
    float _e22 = cp_w(b_25);
    float _e25 = cp_w((b_25 + 1u));
    vec3 dir_2 = vec3(_e22, 0.0, _e25);
    float _e30 = cp_w((b_25 + 3u));
    float _e33 = cp_w((b_25 + 4u));
    float _e40 = cp_w((b_25 + 7u));
    float ek = (exp((-(0.06) * a_14)) * _e40);
    float e_11 = ((1.0 - ek) / 0.06);
    float _e49 = cp_w((b_25 + 2u));
    o_1.p = ((C_2 + (dir_2 * (_e49 + (_e30 * e_11)))) + vec3(0.0, ((1.5 + (_e33 * e_11)) - ((9.8 * (tau_2 - e_11)) / 0.06)), 0.0));
    o_1.v = ((dir_2 * (_e30 * ek)) + vec3(0.0, (((_e33 + (9.8 / 0.06)) * ek) - (9.8 / 0.06)), 0.0));
    o_1.live = 1.0;
    CpChunk _e79 = o_1;
    return _e79;
}

float cp_burn(float a_15, bool big) {
    float life = (big ? 22.0 : 13.0);
    return (smoothstep(0.15, 0.8, a_15) * (1.0 - smoothstep((life * 0.4), life, a_15)));
}

CpLit cp_lights(vec3 C_3, float time_5, int latest, int lastb) {
    CpLit o_2 = CpLit(vec4(0.0), vec4(0.0), vec2(0.0));
    int j_2 = 0;
    o_2.l0_ = vec4(0.0);
    o_2.l1_ = vec4(0.0);
    o_2.r = vec2(1.0);
    if ((latest < 0)) {
        CpLit _e16 = o_2;
        return _e16;
    }
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e80 = j_2;
            j_2 = (_e80 + 1);
        }
        loop_init_14 = false;
        int _e19 = j_2;
        if ((_e19 < 2)) {
        } else {
            break;
        }
        {
            int _e22 = j_2;
            int b_26 = (latest - _e22);
            if ((b_26 < 0)) {
                continue;
            }
            vec4 _e26 = cp_bomb(b_26);
            float a_24 = (time_5 - _e26.w);
            float _e29 = cp_size(b_26);
            bool big_2 = (b_26 == lastb);
            vec3 _e33 = cp_body_dim(max(a_24, 0.05), _e29);
            float g_2 = (((((2.0 * exp((-(a_24) / 0.15))) + (0.8 * exp((-(a_24) / 0.45)))) * _e29) * (big_2 ? 1.4 : 1.0)) * step(0.0, a_24));
            vec4 l_1 = vec4(((C_3 + _e26.xyz) + vec3(0.0, (0.35 * _e33.y), 0.0)), g_2);
            int _e65 = j_2;
            if ((_e65 == 0)) {
                o_2.l0_ = l_1;
                o_2.r.x = (_e33.x * 0.6);
            } else {
                o_2.l1_ = l_1;
                o_2.r.y = (_e33.x * 0.6);
            }
        }
    }
    CpLit _e83 = o_2;
    return _e83;
}

vec3 cp_lit_at(CpLit lt, vec3 p_27) {
    vec3 d0_1 = (p_27 - lt.l0_.xyz);
    vec3 d1_ = (p_27 - lt.l1_.xyz);
    float g_3 = ((lt.l0_.w / (1.0 + (dot(d0_1, d0_1) / (lt.r.x * lt.r.x)))) + (lt.l1_.w / (1.0 + (dot(d1_, d1_) / (lt.r.y * lt.r.y)))));
    return (vec3(2.6, 1.1, 0.3) * g_3);
}

vec3 cp_flames(vec3 rd_8, vec3 c_14, float rr, float hh, float sink, float lim, float j_3, float time_6, float key, float I) {
    bool local_67 = false;
    float t0_2 = 0.0;
    float t1_1 = 0.0;
    vec3 acc_2 = vec3(0.0);
    int i_16 = 0;
    bool local_68 = false;
    float a2_1 = dot(rd_8.xz, rd_8.xz);
    if (!((a2_1 < 1e-8))) {
        local_67 = (I <= 0.0);
    } else {
        local_67 = true;
    }
    bool _e21 = local_67;
    if (_e21) {
        return vec3(0.0);
    }
    float bb_1 = -(dot(rd_8.xz, c_14.xz));
    float disc = ((bb_1 * bb_1) - (a2_1 * (dot(c_14.xz, c_14.xz) - (rr * rr))));
    if ((disc <= 0.0)) {
        return vec3(0.0);
    }
    float sq = sqrt(disc);
    t0_2 = max(((-(bb_1) - sq) / a2_1), 0.0);
    t1_1 = min(((-(bb_1) + sq) / a2_1), lim);
    if ((abs(rd_8.y) > 1e-5)) {
        float ya_1 = (((c_14.y - sink) - 1.0) / rd_8.y);
        float yb = ((c_14.y + hh) / rd_8.y);
        float _e66 = t0_2;
        t0_2 = max(_e66, min(ya_1, yb));
        float _e69 = t1_1;
        t1_1 = min(_e69, max(ya_1, yb));
    }
    float _e72 = t1_1;
    float _e73 = t0_2;
    if ((_e72 <= _e73)) {
        return vec3(0.0);
    }
    float _e77 = t1_1;
    float _e78 = t0_2;
    float dt_3 = ((_e77 - _e78) / 6.0);
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            int _e229 = i_16;
            i_16 = (_e229 + 1);
        }
        loop_init_15 = false;
        int _e87 = i_16;
        if ((_e87 < 6)) {
        } else {
            break;
        }
        {
            float _e90 = t0_2;
            int _e91 = i_16;
            vec3 p_30 = (rd_8 * (_e90 + ((float(_e91) + j_3) * dt_3)));
            vec3 q_22 = (p_30 - c_14);
            float r_16 = (length(q_22.xz) / rr);
            float h_9 = (q_22.y + (sink * clamp((1.0 - (r_16 * r_16)), 0.0, 1.0)));
            if (!((h_9 < -0.5))) {
                local_68 = (r_16 > 1.0);
            } else {
                local_68 = true;
            }
            bool _e116 = local_68;
            if (_e116) {
                continue;
            }
            vec4 _e119 = _group_0_binding_4_fs.camera_position;
            vec3 w_13 = (p_30 + _e119.xyz);
            float _e127 = gnoise3_(vec3((w_13.xz / vec2(5.0)), key));
            float pch = smoothstep(0.38, 0.68, _e127);
            if ((pch <= 0.0)) {
                continue;
            }
            float _e148 = gnoise3_((vec3((w_13.x / 1.6), ((w_13.y / 2.6) - (time_6 * 3.2)), (w_13.z / 1.6)) + vec3(key)));
            float top_1 = ((hh * (0.35 + (0.65 * pch))) * (0.4 + (0.6 * I)));
            float u_22 = (max(h_9, 0.0) / max(top_1, 0.3));
            if ((((((_e148 * 1.21) + 0.99) - 0.5) - (u_22 * 1.15)) <= 0.0)) {
                continue;
            }
            float _e190 = gnoise3_((vec3((w_13.x / 0.7), ((w_13.y / 1.1) - (time_6 * 5.5)), (w_13.z / 0.7)) - vec3(key)));
            float den_4 = ((clamp((((((0.55 * _e148) + (0.45 * _e190)) * 2.2) - 0.5) - (u_22 * 1.15)), 0.0, 1.0) * pch) * smoothstep(1.0, 0.8, r_16));
            if ((den_4 > 0.0)) {
                vec3 hot_3 = mix(vec3(2.4, 1.15, 0.3), vec3(1.3, 0.24, 0.04), clamp((u_22 * 1.2), 0.0, 1.0));
                vec3 _e223 = acc_2;
                acc_2 = (_e223 + ((hot_3 * den_4) * min(dt_3, 3.0)));
            }
        }
    }
    vec3 _e232 = acc_2;
    return ((_e232 * I) * 0.35);
}

void cp_over(inout vec4 h_2, vec3 c_15, float x_8) {
    vec4 _e3 = h_2;
    float _e11 = h_2.w;
    h_2 = vec4(((_e3.xyz * (1.0 - x_8)) + (c_15 * x_8)), (_e11 * (1.0 - x_8)));
    return;
}

vec2 cp_sphere(vec3 rd_9, vec3 c_16, float r_6) {
    float b_27 = dot(rd_9, c_16);
    float h_10 = (((b_27 * b_27) - dot(c_16, c_16)) + (r_6 * r_6));
    if ((h_10 < 0.0)) {
        return vec2(1.0, -1.0);
    }
    float s_14 = sqrt(h_10);
    return vec2(max((b_27 - s_14), 0.0), (b_27 + s_14));
}

CpOut carpetbomb(StageIn in_3, uint stage_given, vec4 up_1, float up_t) {
    vec2 uv_4 = vec2(0.0);
    float d_9 = 0.0;
    vec3 col = vec3(0.0);
    vec4 hc = vec4(0.0, 0.0, 0.0, 1.0);
    int latest_1 = -1;
    int b_12 = 0;
    bool local_69 = false;
    bool local_70 = false;
    bool local_71 = false;
    bool local_72 = false;
    float gust = 0.0;
    int b_13 = 0;
    bool local_73 = false;
    bool local_74 = false;
    vec3 skyl = vec3(0.0);
    float nsk = 1.0;
    int s_5 = 0;
    bool local_75 = false;
    bool local_76 = false;
    int b_14 = 0;
    bool local_77 = false;
    bool local_78 = false;
    bool local_79 = false;
    bool local_80 = false;
    bool local_81 = false;
    bool local_82 = false;
    bool local_83 = false;
    bool local_84 = false;
    bool local_85 = false;
    float ctau = 0.0;
    vec3 cc = vec3(0.0);
    int e_1 = 0;
    bool local_86 = false;
    vec3 bc = vec3(0.0);
    float col_t = 0.0;
    CpLit lit_1 = CpLit(vec4(0.0), vec4(0.0), vec2(0.0));
    float veil = 0.0;
    bool local_87 = false;
    bool local_88 = false;
    vec4 B0_1 = vec4(0.0);
    vec4 B1_1 = vec4(0.0);
    vec4 B2_1 = vec4(0.0);
    vec2 S0_1 = vec2(1.0, 0.0);
    vec2 S1_1 = vec2(1.0, 0.0);
    vec2 S2_1 = vec2(1.0, 0.0);
    uint h0_1 = 0u;
    uint h1_1 = 0u;
    uint h2_1 = 0u;
    vec2 lo = vec2(1000000000.0, -1.0);
    int j_4 = 0;
    float w_5 = 0.0;
    vec2 iv = vec2(0.0);
    float t_6 = 0.0;
    float tr_2 = 1.0;
    vec3 acc_3 = vec3(0.0);
    float tmid = 0.0;
    float wmid = 0.0;
    float lc = 1.0;
    int nl_2 = 0;
    int i_17 = 0;
    bool local_89 = false;
    vec4 Bn = vec4(0.0);
    vec2 Sn = vec2(0.0);
    float den = 0.0;
    bool local_90 = false;
    vec3 c_17 = vec3(0.0);
    bool local_91 = false;
    bool local_92 = false;
    float t0_3 = 0.0;
    float t1_2 = 0.0;
    float ylo = 0.0;
    float yhi = 0.0;
    bool local_93 = false;
    float tr_3 = 1.0;
    vec3 acc_4 = vec3(0.0);
    int i_18 = 0;
    bool local_94 = false;
    float den_1 = 0.0;
    vec3 dc = vec3(0.0);
    bool local_95 = false;
    bool local_96 = false;
    float ylo_1 = 0.0;
    float yhi_1 = 0.0;
    float t0_4 = 0.0;
    float t1_3 = 0.0;
    bool local_97 = false;
    int j_5 = 0;
    bool local_98 = false;
    bool local_99 = false;
    bool local_100 = false;
    bool local_101 = false;
    bool local_102 = false;
    bool local_103 = false;
    vec3 glow = vec3(0.0);
    int b_15 = 0;
    bool local_104 = false;
    uint f_9 = 0u;
    uint e_2 = 0u;
    bool local_105 = false;
    bool local_106 = false;
    uint e_3 = 0u;
    float cov = 0.0;
    float vap = 0.0;
    int b_16 = 0;
    bool local_107 = false;
    bool local_108 = false;
    int b_17 = 0;
    bool local_109 = false;
    int e_4 = 0;
    bool local_110 = false;
    bool local_111 = false;
    bool local_112 = false;
    float cov_1 = 0.0;
    float hot_1 = 0.0;
    float smk = 0.0;
    int b_18 = 0;
    bool local_113 = false;
    bool local_114 = false;
    int i_19 = 0;
    CpChunk ch = CpChunk(vec3(0.0), vec3(0.0), 0.0, 0.0);
    bool local_115 = false;
    bool local_116 = false;
    bool local_117 = false;
    bool local_118 = false;
    bool local_119 = false;
    float keep = 1.0;
    float shine = 0.0;
    uint i_20 = 0u;
    uint jj = 0u;
    bool local_120 = false;
    uv_4 = in_3.uv;
    float _e6 = now();
    vec4 _e9 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e9.xyz;
    float _e11 = intensity_v();
    float _e12 = seed_v();
    uint seed_17 = uint(_e12);
    float _e17 = _group_0_binding_4_fs.view_params.w;
    float _e21 = _group_0_binding_4_fs.resolution.y;
    float px_a = (_e17 / _e21);
    vec2 _e23 = anchor_xz();
    float _e24 = block_y();
    float gy_1 = (_e24 + 1.0);
    vec3 C_4 = (vec3(_e23.x, gy_1, _e23.y) - cam_6);
    float _e35 = _group_0_binding_4_fs.mod_params[3].x;
    float _e40 = _group_0_binding_4_fs.mod_params[3].y;
    float _e45 = _group_0_binding_4_fs.mod_params[3].z;
    vec3 me = (vec3(_e35, _e40, _e45) - cam_6);
    vec4 _e50 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = _e50.xyz;
    float day_2 = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    float sun_up = smoothstep(-0.12, 0.06, sun_2.y);
    float warm = ((1.0 - smoothstep(0.02, 0.4, sun_2.y)) * smoothstep(-0.2, -0.02, sun_2.y));
    float moon = smoothstep(-0.02, -0.2, sun_2.y);
    vec3 L_1 = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    int _e88 = cp_n();
    bool have = (_e88 > 0);
    if (have) {
        vec4 _e93 = cp_bomb((_e88 - 1));
        cp_cap = (0.45 * length((me - (C_4 + _e93.xyz)).xz));
    }
    if (false) {
        vec4 _e107 = _group_0_binding_4_fs.resolution;
        ivec2 full = ivec2(_e107.xy);
        ivec2 q_23 = (ivec2(floor(in_3.position.xy)) * 2);
        ivec2 q1_2 = min((q_23 + ivec2(1)), (full - ivec2(1)));
        vec4 _e129 = _group_0_binding_4_fs.resolution;
        float _e132 = depth_at(((vec2(q_23) + vec2(0.5)) * _e129.zw));
        vec4 _e143 = _group_0_binding_4_fs.resolution;
        float _e146 = depth_at(((vec2(float(q1_2.x), float(q_23.y)) + vec2(0.5)) * _e143.zw));
        vec4 _e157 = _group_0_binding_4_fs.resolution;
        float _e160 = depth_at(((vec2(float(q_23.x), float(q1_2.y)) + vec2(0.5)) * _e157.zw));
        vec4 _e167 = _group_0_binding_4_fs.resolution;
        float _e170 = depth_at(((vec2(q1_2) + vec2(0.5)) * _e167.zw));
        ivec2 hq_2 = ivec2(floor(in_3.position.xy));
        d_9 = ((((hq_2.x + hq_2.y) & 1) == 0) ? max(max(_e132, _e146), max(_e160, _e170)) : min(min(_e132, _e146), min(_e160, _e170)));
        vec4 _e195 = _group_0_binding_4_fs.resolution;
        uv_4 = ((vec2(q_23) + vec2(1.0)) * _e195.zw);
    } else {
        vec2 _e198 = uv_4;
        float _e199 = depth_at(_e198);
        d_9 = _e199;
    }
    float _e200 = d_9;
    bool _e201 = is_sky(_e200);
    vec2 _e202 = uv_4;
    float _e203 = d_9;
    vec3 _e206 = world_offset(_e202, (_e201 ? 0.5 : _e203));
    float scene_len_3 = (!(_e201) ? length(_e206) : 1000000000.0);
    vec2 _e211 = uv_4;
    vec3 _e213 = world_offset(_e211, RAY_DEPTH);
    vec3 rd_10 = normalize(_e213);
    vec2 _e217 = uv_4;
    vec4 _e219 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e217)), 0.0);
    vec3 _e221 = srgb_to_linear(_e219.xyz);
    col = _e221;
    float fade = (1.0 - smoothstep(30.5, CP_LEN, _e6));
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            int _e245 = b_12;
            b_12 = (_e245 + 1);
        }
        loop_init_16 = false;
        int _e238 = b_12;
        if ((_e238 < _e88)) {
        } else {
            break;
        }
        {
            int _e240 = b_12;
            vec4 _e241 = cp_bomb(_e240);
            if ((_e241.w < _e6)) {
                int _e244 = b_12;
                latest_1 = _e244;
            }
        }
    }
    int lastb_1 = (_e88 - 1);
    if (true) {
        local_69 = !(_e201);
    } else {
        local_69 = false;
    }
    bool _e255 = local_69;
    if (_e255) {
        local_70 = have;
    } else {
        local_70 = false;
    }
    bool _e259 = local_70;
    if (_e259) {
        int _e262 = latest_1;
        local_71 = (_e262 >= 0);
    } else {
        local_71 = false;
    }
    bool _e266 = local_71;
    if (_e266) {
        if ((_e221.y > (_e221.x * 1.1))) {
            local_72 = (_e221.y > (_e221.z * 1.05));
        } else {
            local_72 = false;
        }
        bool green_1 = local_72;
        if (green_1) {
            int _e283 = latest_1;
            b_13 = max((_e283 - 3), 0);
            bool loop_init_17 = true;
            while(true) {
                if (!loop_init_17) {
                    int _e340 = b_13;
                    b_13 = (_e340 + 1);
                }
                loop_init_17 = false;
                int _e289 = b_13;
                int _e290 = latest_1;
                if ((_e289 <= _e290)) {
                } else {
                    break;
                }
                {
                    int _e292 = b_13;
                    vec4 _e293 = cp_bomb(_e292);
                    float a_25 = (_e6 - _e293.w);
                    if ((a_25 > 0.0)) {
                        local_73 = (a_25 < 4.0);
                    } else {
                        local_73 = false;
                    }
                    bool _e303 = local_73;
                    if (_e303) {
                        float rs_3 = length((_e206 - (C_4 + _e293.xyz)).xz);
                        float e_12 = ((CP_V * a_25) - rs_3);
                        float _e312 = gust;
                        int _e331 = b_13;
                        float _e332 = cp_size(_e331);
                        gust = max(_e312, (((exp(-(pow((e_12 / 12.0), 2.0))) + ((0.4 * exp((-(max(e_12, 0.0)) / 40.0))) * step(0.0, e_12))) * _e332) * exp((-(rs_3) / 160.0))));
                    }
                }
            }
            float _e343 = gust;
            if ((_e343 > 0.03)) {
                float _e349 = _group_0_binding_4_fs.resolution.y;
                float _e353 = _group_0_binding_4_fs.view_params.w;
                float fpx0_ = (_e349 / (2.0 * tan((_e353 * 0.5))));
                float _e367 = gust;
                float amp_3 = (min(((0.45 * fpx0_) / max(scene_len_3, 1.0)), 7.0) * min(_e367, 1.4));
                float ph = dot(floor((in_3.position.xy / vec2(6.0))), vec2(0.37, 0.71));
                vec2 off_3 = (vec2(sin(((_e6 * 29.0) + (ph * 5.0))), cos(((_e6 * 23.0) + (ph * 3.0)))) * amp_3);
                vec2 _e397 = uv_4;
                vec4 _e400 = _group_0_binding_4_fs.resolution;
                vec4 _e405 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e397 + (off_3 * _e400.zw)))), 0.0);
                vec3 _e407 = srgb_to_linear(_e405.xyz);
                if ((_e407.y > (_e407.x * 1.1))) {
                    local_74 = (_e407.y > (_e407.z * 1.05));
                } else {
                    local_74 = false;
                }
                bool _e421 = local_74;
                if (_e421) {
                    col = _e407;
                }
            }
        }
    }
    vec4 _e424 = _group_0_binding_4_fs.sky_color;
    vec3 _e426 = srgb_to_linear(_e424.xyz);
    skyl = _e426;
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            int _e456 = s_5;
            s_5 = (_e456 + 1);
        }
        loop_init_18 = false;
        int _e432 = s_5;
        if ((_e432 < 3)) {
        } else {
            break;
        }
        {
            int _e435 = s_5;
            vec2 su = vec2((0.2 + (0.3 * float(_e435))), 0.04);
            float _e443 = depth_at(su);
            bool _e444 = is_sky(_e443);
            if (_e444) {
                vec3 _e445 = skyl;
                vec4 _e449 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(su)), 0.0);
                vec3 _e451 = srgb_to_linear(_e449.xyz);
                skyl = (_e445 + _e451);
                float _e453 = nsk;
                nsk = (_e453 + 1.0);
            }
        }
    }
    vec3 _e459 = skyl;
    float _e460 = nsk;
    skyl = (_e459 / vec3(_e460));
    vec3 _e467 = skyl;
    vec3 amb_1 = mix(vec3(0.03, 0.035, 0.05), ((_e467 * 0.85) + vec3(0.04)), day_2);
    vec3 sunc = ((mix(vec3(1.35, 1.24, 1.06), mix(vec3(1.5, 0.68, 0.3), vec3(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun_2.y)), warm) * sun_up) + (vec3(0.07, 0.09, 0.14) * moon));
    vec4 _e501 = _group_0_binding_4_fs.fog_color;
    vec3 _e503 = srgb_to_linear(_e501.xyz);
    vec3 _e508 = skyl;
    vec3 haze_c = mix(vec3(0.02, 0.025, 0.04), (_e508 * 1.05), day_2);
    vec3 fire_c = vec3(3.2, 1.55, 0.5);
    if (true) {
        local_75 = have;
    } else {
        local_75 = false;
    }
    bool _e520 = local_75;
    if (_e520) {
        int _e523 = latest_1;
        local_76 = (_e523 >= 0);
    } else {
        local_76 = false;
    }
    bool _e527 = local_76;
    if (_e527) {
        int _e528 = latest_1;
        b_14 = max((_e528 - 9), 0);
        bool loop_init_19 = true;
        while(true) {
            if (!loop_init_19) {
                int _e780 = b_14;
                b_14 = (_e780 + 1);
            }
            loop_init_19 = false;
            int _e534 = b_14;
            int _e535 = latest_1;
            if ((_e534 <= _e535)) {
            } else {
                break;
            }
            {
                int _e537 = b_14;
                vec4 _e538 = cp_bomb(_e537);
                float a_26 = (_e6 - _e538.w);
                if (!((a_26 <= 0.0))) {
                    local_77 = (a_26 > 16.0);
                } else {
                    local_77 = true;
                }
                bool _e549 = local_77;
                if (_e549) {
                    continue;
                }
                int _e550 = b_14;
                float _e551 = cp_size(_e550);
                int _e552 = b_14;
                bool big_3 = (_e552 == lastb_1);
                float flash = (((exp((-(a_26) / 0.12)) + (0.3 * exp((-(a_26) / 0.7)))) * _e551) * (big_3 ? 2.2 : 1.0));
                vec3 Pf = ((C_4 + _e538.xyz) + vec3(0.0, ((big_3 ? 12.0 : 4.0) * _e551), 0.0));
                float df = length(Pf);
                float cth = dot(rd_10, (Pf / vec3(df)));
                float th_1 = sqrt(max((2.0 * (1.0 - cth)), 0.0));
                vec3 _e591 = col;
                col = (_e591 + (((fire_c * flash) * ((0.1 / (1.0 + pow((th_1 / 0.03), 2.0))) + (0.02 * exp((-(th_1) / 0.35))))) * _e11));
                if (!(_e201)) {
                    float dl = length((_e206 - Pf));
                    vec3 _e614 = col;
                    col = (_e614 + (((((_e221 * fire_c) * flash) * 2.0) / vec3((1.0 + pow((dl / ((big_3 ? 70.0 : 32.0) * _e551)), 2.0)))) * _e11));
                    if (big_3) {
                        local_78 = (a_26 < 1.6);
                    } else {
                        local_78 = false;
                    }
                    bool _e637 = local_78;
                    if (_e637) {
                        float rs_4 = length((_e206 - (C_4 + _e538.xyz)).xz);
                        float e_13 = ((CP_V * a_26) - rs_4);
                        float bandw = (((smoothstep(-3.0, 4.0, e_13) * exp((-(max(e_13, 0.0)) / 45.0))) * exp((-(a_26) / 0.55))) * smoothstep(20.0, 60.0, rs_4));
                        vec3 _e665 = col;
                        col = mix(_e665, (vec3(0.95, 0.96, 1.0) * ((sunc * 0.75) + (amb_1 * 0.8))), (clamp((0.5 * bandw), 0.0, 1.0) * _e11));
                    }
                    float rc_1 = length((_e206 - (C_4 + _e538.xyz)).xz);
                    float crr = ((big_3 ? 21.0 : 12.5) * _e551);
                    float cdp = ((big_3 ? 10.6 : 8.0) * _e551);
                    if ((rc_1 < (crr * 1.1))) {
                        local_79 = (abs(((_e206.y - (C_4.y + _e538.y)) + (0.5 * cdp))) < ((0.5 * cdp) + 3.0));
                    } else {
                        local_79 = false;
                    }
                    bool _e714 = local_79;
                    if (_e714) {
                        vec3 w_14 = (_e206 + cam_6);
                        int _e720 = b_14;
                        float _e725 = gnoise3_(vec3((w_14.xz / vec2(1.7)), (float(_e720) * 3.1)));
                        int _e733 = b_14;
                        float _e738 = gnoise3_(vec3((w_14.xz / vec2(4.0)), (3.0 + float(_e733))));
                        float cr_1 = (smoothstep(0.56, 0.8, _e725) + (0.35 * smoothstep(0.45, 0.75, _e738)));
                        float cool = exp((-(a_26) / 3.5));
                        vec3 tc_2 = mix(vec3(0.8, 0.1, 0.02), vec3(3.0, 1.35, 0.3), cool);
                        vec3 _e758 = col;
                        col = (_e758 + ((((((tc_2 * cr_1) * smoothstep(crr, (crr * 0.35), rc_1)) * (0.12 + (0.88 * cool))) * smoothstep(0.0, 0.3, a_26)) * exp((-(a_26) / 9.0))) * _e11));
                    }
                }
            }
        }
    }
    if (true) {
        local_80 = !(_e201);
    } else {
        local_80 = false;
    }
    bool _e788 = local_80;
    if (_e788) {
        local_81 = have;
    } else {
        local_81 = false;
    }
    bool _e792 = local_81;
    if (_e792) {
        int _e795 = latest_1;
        local_82 = (_e795 == lastb_1);
    } else {
        local_82 = false;
    }
    bool _e798 = local_82;
    if (_e798) {
        local_83 = (L_1.y > 0.05);
    } else {
        local_83 = false;
    }
    bool _e805 = local_83;
    if (_e805) {
        float _e812 = _group_0_binding_4_fs.mod_params[3].w;
        local_84 = (_e812 < 0.5);
    } else {
        local_84 = false;
    }
    bool _e816 = local_84;
    if (_e816) {
        vec4 _e817 = cp_bomb(lastb_1);
        float a_27 = (_e6 - _e817.w);
        float _e820 = cp_size(lastb_1);
        vec3 _e821 = cp_body_dim(a_27, _e820);
        vec3 _e831 = cp_wind();
        vec3 mid_1 = ((((C_4 + _e817.xyz) + vec3(0.0, (0.5 * _e821.y), 0.0)) + (_e831 * (0.4 * a_27))) - _e206);
        float along_1 = max(dot(mid_1, L_1), 0.0);
        float off_4 = length((mid_1 - (L_1 * along_1)));
        float thin = (1.0 - smoothstep(16.0, 30.0, a_27));
        float sh = ((smoothstep((_e821.x * 1.1), (_e821.x * 0.45), off_4) * smoothstep(0.2, 1.0, a_27)) * thin);
        vec3 _e860 = col;
        col = (_e860 * (1.0 - ((((0.55 * sh) * sun_up) * _e11) * fade)));
    }
    if (true) {
        local_85 = have;
    } else {
        local_85 = false;
    }
    bool _e873 = local_85;
    if (_e873) {
        vec2 _e874 = cp_dir();
        float _e876 = cp_w(10u);
        float vb = max(_e876, 1.0);
        float _e879 = cp_plane_along(_e6);
        float _e883 = cp_w(14u);
        float _e884 = cp_plane_along(_e883);
        float sfrom = max((_e879 - 2600.0), _e884);
        vec3 dir_3 = vec3(_e874.x, 0.0, _e874.y);
        vec3 side = vec3(-(_e874.y), 0.0, _e874.x);
        bool loop_init_20 = true;
        while(true) {
            if (!loop_init_20) {
                int _e1040 = e_1;
                e_1 = (_e1040 + 1);
            }
            loop_init_20 = false;
            int _e902 = e_1;
            if ((_e902 < 4)) {
            } else {
                break;
            }
            {
                int _e905 = e_1;
                int _e911 = e_1;
                int _e917 = e_1;
                float eo = ((_e917 < 2) ? ((_e911 == 1) ? -9.0 : -16.0) : ((_e905 == 3) ? 16.0 : 9.0));
                float _e922 = cp_w(8u);
                float _e925 = cp_w(9u);
                vec3 o_6 = ((C_4 + vec3(_e922, 633.0, _e925)) + (side * eo));
                vec3 pa_1 = (o_6 + (dir_3 * sfrom));
                vec3 pb_1 = (o_6 + (dir_3 * max(((_e879 - 14.0) - (0.25 * vb)), (sfrom + 1.0))));
                vec3 _e942 = ray_seg(rd_10, pa_1, pb_1);
                if ((_e942.y > scene_len_3)) {
                    continue;
                }
                float span = max((((_e879 - 14.0) - (0.25 * vb)) - sfrom), 1.0);
                float age = ((((1.0 - _e942.z) * span) / vb) + 0.25);
                float wdt = ((0.9 + (0.9 * sqrt(age))) + ((_e942.y * px_a) * 0.6));
                float sl = (_e879 - ((1.0 - _e942.z) * span));
                int _e977 = e_1;
                float _e984 = gnoise3_(vec3((sl / 24.0), (float(_e977) * 7.0), (age * 0.02)));
                float brk = clamp((((_e984 - 0.08) - (0.35 * smoothstep(8.0, 40.0, age))) * 2.5), 0.0, 1.0);
                float dens_1 = ((((exp(-(pow((_e942.x / wdt), 2.0))) * min(((0.9 + (0.9 * sqrt(age))) / wdt), 1.0)) * brk) * exp((-(age) / 28.0))) * smoothstep(0.0, 1.0, age));
                float _e1021 = ctau;
                ctau = (_e1021 + (dens_1 * 0.35));
                vec3 _e1025 = cc;
                cc = (_e1025 + ((dens_1 * 0.35) * (vec3(0.92, 0.93, 0.95) * ((sunc * 0.8) + (amb_1 * 0.9)))));
            }
        }
        float _e1043 = ctau;
        if ((_e1043 > 0.0)) {
            float _e1046 = ctau;
            float al_2 = (((1.0 - exp(-(_e1046))) * _e11) * fade);
            vec3 _e1053 = col;
            vec3 _e1054 = cc;
            float _e1055 = ctau;
            col = mix(_e1053, mix((_e1054 / vec3(_e1055)), haze_c, 0.35), al_2);
        }
        if ((rd_10.y > 0.001)) {
            local_86 = ((C_4.y + CP_HB) > 0.0);
        } else {
            local_86 = false;
        }
        bool _e1072 = local_86;
        if (_e1072) {
            float tp_1 = ((C_4.y + CP_HB) / rd_10.y);
            if ((tp_1 < scene_len_3)) {
                float _e1081 = cp_w(8u);
                float _e1084 = cp_w(9u);
                vec3 hp = ((rd_10 * tp_1) - ((C_4 + vec3(_e1081, CP_HB, _e1084)) + (dir_3 * _e879)));
                float al_3 = dot(hp.xz, _e874);
                float ax_2 = abs(dot(hp.xz, vec2(-(_e874.y), _e874.x)));
                float fus = max((abs((al_3 + 2.0)) - 24.0), (ax_2 - (1.8 * (1.0 - (0.5 * smoothstep(14.0, 26.0, abs((al_3 + 2.0))))))));
                float wing = max((abs((al_3 - (4.0 - (0.62 * ax_2)))) - mix(9.0, 2.6, clamp((ax_2 / 28.0), 0.0, 1.0))), (ax_2 - 28.0));
                float tail = max((abs((al_3 - (-22.0 - (0.55 * ax_2)))) - mix(3.2, 1.2, clamp((ax_2 / 9.0), 0.0, 1.0))), (ax_2 - 9.0));
                float pod1_ = (length((vec2((al_3 - 0.42), (ax_2 - 9.0)) / vec2(3.2, 0.9))) - 1.0);
                float pod2_ = (length((vec2((al_3 - -3.92), (ax_2 - 16.0)) / vec2(3.2, 0.9))) - 1.0);
                float sd = min(min(fus, wing), min(tail, (min(pod1_, pod2_) * 0.9)));
                float fpx = max((tp_1 * px_a), 0.05);
                float cov_2 = clamp((0.5 - (sd / fpx)), 0.0, 1.0);
                if ((cov_2 > 0.0)) {
                    float _e1190 = cp_w(14u);
                    float _e1192 = cp_w(14u);
                    vec4 _e1196 = cp_bomb(lastb_1);
                    vec4 _e1200 = cp_bomb(lastb_1);
                    float showb = (smoothstep(_e1190, (_e1192 + 2.0), _e6) * (1.0 - smoothstep((_e1196.w - 1.0), (_e1200.w + 2.5), _e6)));
                    float glint_1 = (pow(clamp(dot(reflect(rd_10, vec3(0.0, -1.0, 0.0)), L_1), 0.0, 1.0), 30.0) * 2.0);
                    bc = ((vec3(0.07, 0.075, 0.085) * ((amb_1 * 1.3) + (sunc * 0.15))) + ((sunc * glint_1) * 0.4));
                    vec3 _e1234 = bc;
                    bc = mix(_e1234, haze_c, clamp((((1.0 - exp((-(tp_1) / 1500.0))) * 0.85) + 0.04), 0.0, 1.0));
                    vec3 _e1247 = col;
                    vec3 _e1248 = bc;
                    col = mix(_e1247, _e1248, (((cov_2 * showb) * _e11) * fade));
                }
            }
        }
    }
    if (true) {
        vec3 _e1254 = col;
        col = ((_e1254 * up_1.w) + up_1.xyz);
    }
    col_t = (true ? up_t : 1000000000.0);
    if (false) {
        int _e1265 = latest_1;
        CpLit _e1266 = cp_lights(C_4, _e6, _e1265, lastb_1);
        lit_1 = _e1266;
    }
    veil = (true ? up_1.w : 1.0);
    if (false) {
        local_87 = have;
    } else {
        local_87 = false;
    }
    bool _e1276 = local_87;
    if (_e1276) {
        int _e1279 = latest_1;
        local_88 = (_e1279 >= 0);
    } else {
        local_88 = false;
    }
    bool _e1283 = local_88;
    if (_e1283) {
        bool loop_init_21 = true;
        while(true) {
            if (!loop_init_21) {
                int _e1470 = j_4;
                j_4 = (_e1470 + 1);
            }
            loop_init_21 = false;
            int _e1317 = j_4;
            if ((_e1317 < 3)) {
            } else {
                break;
            }
            {
                int _e1320 = latest_1;
                int _e1321 = j_4;
                int b_28 = (_e1320 - _e1321);
                if ((b_28 < 0)) {
                    continue;
                }
                vec4 _e1325 = cp_bomb(b_28);
                float a_28 = (_e6 - _e1325.w);
                float _e1328 = cp_size(b_28);
                w_5 = 1.0;
                if (((b_28 + 3) < _e88)) {
                    vec4 _e1336 = cp_bomb((b_28 + 3));
                    float until = (_e1336.w - _e1325.w);
                    w_5 = (1.0 - smoothstep((until - 1.6), (until - 0.05), a_28));
                }
                float _e1347 = w_5;
                w_5 = (_e1347 * (1.0 - ((b_28 == lastb_1) ? smoothstep(24.0, 34.0, a_28) : smoothstep(15.0, 28.0, a_28))));
                float _e1359 = w_5;
                if ((_e1359 <= 0.0)) {
                    continue;
                }
                vec4 Bv = vec4((C_4 + _e1325.xyz), a_28);
                float _e1365 = w_5;
                vec2 Sv = vec2(_e1328, _e1365);
                float _e1374 = cp_w(((CP_B + (CP_BW * uint(b_28))) + 6u));
                uint hv_3 = (uint(_e1374) + (seed_17 * 7u));
                vec3 _e1379 = cp_body_dim(a_28, _e1328);
                vec3 _e1381 = cp_wind();
                vec2 _e1404 = cp_sphere(rd_10, ((Bv.xyz + (_e1381 * (0.4 * a_28))) + vec3(0.0, (0.4 * _e1379.y), 0.0)), (max((_e1379.x * 1.45), ((_e1379.y * 1.2) + _e1379.z)) + 16.0));
                iv = _e1404;
                if ((b_28 == lastb_1)) {
                    cp_final_prep(a_28, _e1328, hv_3);
                    vec3 _e1407 = cp_wind();
                    vec3 wdir = ((length(_e1407) > 0.05) ? (_e1407 / vec3(max(length(_e1407), 0.0001))) : vec3(1.0, 0.0, 0.0));
                    vec2 _e1447 = cp_sphere(rd_10, ((Bv.xyz + vec3(0.0, (0.45 * _e1379.y), 0.0)) + (wdir * (0.5 * _e1379.z))), ((max((_e1379.x * 1.6), (0.65 * _e1379.y)) + (0.6 * _e1379.z)) + 30.0));
                    iv = _e1447;
                }
                float _e1449 = iv.y;
                float _e1451 = iv.x;
                if ((_e1449 > _e1451)) {
                    float _e1454 = lo.x;
                    float _e1456 = iv.x;
                    float _e1459 = lo.y;
                    float _e1461 = iv.y;
                    lo = vec2(min(_e1454, _e1456), max(_e1459, _e1461));
                }
                int _e1464 = j_4;
                if ((_e1464 == 0)) {
                    B0_1 = Bv;
                    S0_1 = Sv;
                    h0_1 = hv_3;
                } else {
                    int _e1467 = j_4;
                    if ((_e1467 == 1)) {
                        B1_1 = Bv;
                        S1_1 = Sv;
                        h1_1 = hv_3;
                    } else {
                        B2_1 = Bv;
                        S2_1 = Sv;
                        h2_1 = hv_3;
                    }
                }
            }
        }
        float _e1474 = lo.y;
        float t1_4 = min(_e1474, scene_len_3);
        float _e1477 = lo.x;
        if ((t1_4 > _e1477)) {
            float _e1480 = lo.x;
            t_6 = _e1480;
            float _e1497 = ign((in_3.position.xy + vec2((fract((_e6 * 7.0)) * 37.0), 0.0)));
            float ph_1 = (0.8 + ((0.5 + (1.6 * warm)) * pow(clamp(dot(rd_10, L_1), 0.0, 1.0), 5.0)));
            bool loop_init_22 = true;
            while(true) {
                if (!loop_init_22) {
                    int _e1962 = i_17;
                    i_17 = (_e1962 + 1);
                }
                loop_init_22 = false;
                int _e1519 = i_17;
                if ((_e1519 < 64)) {
                } else {
                    break;
                }
                {
                    float _e1522 = t_6;
                    if (!((_e1522 > t1_4))) {
                        float _e1527 = tr_2;
                        local_89 = (_e1527 < 0.04);
                    } else {
                        local_89 = true;
                    }
                    bool _e1531 = local_89;
                    if (_e1531) {
                        break;
                    }
                    float _e1532 = t_6;
                    vec3 p_31 = (rd_10 * _e1532);
                    vec4 _e1534 = B0_1;
                    vec2 _e1535 = S0_1;
                    uint _e1536 = h0_1;
                    vec4 _e1537 = B1_1;
                    vec2 _e1538 = S1_1;
                    uint _e1539 = h1_1;
                    vec4 _e1540 = B2_1;
                    vec2 _e1541 = S2_1;
                    uint _e1542 = h2_1;
                    vec2 _e1543 = cp_bodies(p_31, _e1534, _e1535, _e1536, _e1537, _e1538, _e1539, _e1540, _e1541, _e1542);
                    if ((_e1543.x > 32.0)) {
                        float _e1547 = t_6;
                        t_6 = ((_e1547 + _e1543.x) - 27.0);
                        continue;
                    }
                    vec4 _e1552 = B0_1;
                    Bn = _e1552;
                    vec2 _e1554 = S0_1;
                    Sn = _e1554;
                    if ((_e1543.y > 1.5)) {
                        vec4 _e1559 = B2_1;
                        Bn = _e1559;
                        vec2 _e1560 = S2_1;
                        Sn = _e1560;
                    } else {
                        if ((_e1543.y > 0.5)) {
                            vec4 _e1564 = B1_1;
                            Bn = _e1564;
                            vec2 _e1565 = S1_1;
                            Sn = _e1565;
                        }
                    }
                    float a_29 = Bn.w;
                    float _e1569 = Sn.x;
                    float lsc = ((_e1569 > 1.4) ? 1.9 : 1.0);
                    float _e1577 = t_6;
                    float st = (max((1.6 * lsc), (_e1577 * 0.006)) * (0.75 + (0.5 * _e1497)));
                    vec3 _e1588 = cp_lumps(p_31, _e1543.x, a_29, true, lsc);
                    float _e1593 = Sn.x;
                    float fsoft = ((_e1593 > 1.4) ? smoothstep(14.0, 26.0, a_29) : 0.0);
                    float ramp = clamp((-(_e1588.x) / ((1.2 + (3.0 * smoothstep(1.0, 6.0, a_29))) + (14.0 * fsoft))), 0.0, 1.0);
                    float _e1623 = Sn.y;
                    den = ((ramp * mix(clamp((0.2 + (1.6 * _e1588.z)), 0.0, 1.0), 1.0, (ramp * ramp))) * _e1623);
                    float _e1626 = den;
                    if ((_e1626 > 0.002)) {
                        float _e1629 = tr_2;
                        if (!((_e1629 > 0.3))) {
                            int _e1635 = nl_2;
                            local_90 = (_e1635 == 0);
                        } else {
                            local_90 = true;
                        }
                        bool _e1639 = local_90;
                        if (_e1639) {
                            vec4 _e1643 = B0_1;
                            vec2 _e1644 = S0_1;
                            uint _e1645 = h0_1;
                            vec4 _e1646 = B1_1;
                            vec2 _e1647 = S1_1;
                            uint _e1648 = h1_1;
                            vec4 _e1649 = B2_1;
                            vec2 _e1650 = S2_1;
                            uint _e1651 = h2_1;
                            vec2 _e1652 = cp_bodies((p_31 + (L_1 * 7.0)), _e1643, _e1644, _e1645, _e1646, _e1647, _e1648, _e1649, _e1650, _e1651);
                            float s1_1 = clamp(((5.0 - _e1652.x) / 14.0), 0.0, 1.0);
                            vec4 _e1662 = B0_1;
                            vec2 _e1663 = S0_1;
                            uint _e1664 = h0_1;
                            vec4 _e1665 = B1_1;
                            vec2 _e1666 = S1_1;
                            uint _e1667 = h1_1;
                            vec4 _e1668 = B2_1;
                            vec2 _e1669 = S2_1;
                            uint _e1670 = h2_1;
                            vec2 _e1671 = cp_bodies((p_31 + (L_1 * 20.0)), _e1662, _e1663, _e1664, _e1665, _e1666, _e1667, _e1668, _e1669, _e1670);
                            float s2_ = clamp(((4.0 - _e1671.x) / 20.0), 0.0, 1.0);
                            lc = exp((-(((s1_1 * 9.0) + (s2_ * 14.0))) * 0.3));
                        }
                        int _e1687 = nl_2;
                        nl_2 = (_e1687 + 1);
                        float _e1692 = Bn.y;
                        float _e1695 = Sn.x;
                        vec3 _e1696 = cp_body_dim(a_29, _e1695);
                        float hy_1 = clamp(((p_31.y - _e1692) / max((_e1696.y * 1.3), 1.0)), 0.0, 1.0);
                        float ao = (0.6 + (0.4 * _e1588.y));
                        float young = exp((-(a_29) / 3.0));
                        vec3 alb = (mix(vec3(0.45, 0.4, 0.33), vec3(0.16, 0.14, 0.125), (young * (0.5 + (0.5 * hy_1)))) * (0.9 + (0.2 * (_e1588.z - 0.5))));
                        vec3 _e1735 = skyl;
                        vec3 _e1736 = skyl;
                        vec3 skyg = (mix(mix(_e1735, vec3(dot(_e1736, vec3(0.2126, 0.7152, 0.0722))), 0.45), _e503, 0.15) * (1.0 - (0.35 * warm)));
                        float _e1777 = lc;
                        c_17 = (alb * (((skyg * ((0.5 * ao) * (0.4 + (0.6 * hy_1)))) + (((vec3(0.2, 0.17, 0.13) * day_2) * ao) * (1.0 - (0.6 * warm)))) + ((sunc * vec3(0.95, 0.85, 0.72)) * (((1.05 * _e1777) * clamp((0.25 + (0.75 * _e1588.y)), 0.0, 1.0)) * ph_1))));
                        float _e1796 = Sn.x;
                        float core_2 = exp((min(_e1543.x, 0.0) / (6.0 * _e1796)));
                        float _e1807 = Bn.y;
                        float _e1813 = Sn.x;
                        float fire = ((exp((-(a_29) / 0.2)) * exp((-(max((p_31.y - _e1807), 0.0)) / ((6.0 * _e1813) + (14.0 * a_29))))) * core_2);
                        vec3 _e1823 = c_17;
                        c_17 = ((_e1823 * (1.0 - clamp((fire * 2.0), 0.0, 1.0))) + ((vec3(3.4, 1.3, 0.25) * (0.55 + (0.6 * _e1588.y))) * clamp((fire * 1.7), 0.0, 1.0)));
                        vec3 _e1845 = c_17;
                        float _e1857 = Bn.y;
                        float _e1863 = Sn.x;
                        c_17 = (_e1845 + (((vec3(1.2, 0.4, 0.08) * exp((-(a_29) / 0.35))) * exp((-(max((p_31.y - _e1857), 0.0)) / (4.0 * _e1863)))) * 0.4));
                        vec3 _e1872 = c_17;
                        CpLit _e1873 = lit_1;
                        vec3 _e1874 = cp_lit_at(_e1873, p_31);
                        c_17 = (_e1872 + ((_e1874 * (0.35 + (0.65 * (1.0 - _e1588.y)))) * 0.35));
                        float _e1887 = Sn.x;
                        float _e1890 = cp_burn(a_29, (_e1887 > 1.4));
                        vec3 _e1891 = c_17;
                        float _e1899 = Bn.y;
                        float _e1905 = Sn.x;
                        c_17 = (_e1891 + ((((vec3(1.5, 0.55, 0.12) * _e1890) * exp((-(max((p_31.y - _e1899), 0.0)) / (2.5 * _e1905)))) * (0.3 + (0.4 * (1.0 - _e1588.y)))) * 0.1));
                        float _e1922 = den;
                        float ext = ((_e1922 * 0.55) * st);
                        float al_4 = (1.0 - exp(-(ext)));
                        vec3 _e1930 = acc_3;
                        float _e1931 = tr_2;
                        vec3 _e1933 = c_17;
                        acc_3 = (_e1930 + ((_e1931 * al_4) * _e1933));
                        float _e1936 = tmid;
                        float _e1937 = tr_2;
                        float _e1939 = t_6;
                        tmid = (_e1936 + ((_e1937 * al_4) * _e1939));
                        float _e1942 = wmid;
                        float _e1943 = tr_2;
                        wmid = (_e1942 + (_e1943 * al_4));
                        float _e1946 = tr_2;
                        tr_2 = (_e1946 * (1.0 - al_4));
                    }
                    float _e1950 = t_6;
                    t_6 = (_e1950 + ((_e1588.x > 0.0) ? max((0.55 * _e1588.x), (0.35 * st)) : st));
                }
            }
            float _e1965 = tr_2;
            if ((_e1965 < 0.999)) {
                float _e1968 = tmid;
                float _e1969 = wmid;
                float dist = (_e1968 / max(_e1969, 0.0001));
                float _e1973 = tr_2;
                if ((_e1973 < 0.5)) {
                    col_t = dist;
                }
                float ap_1 = (1.0 - exp((-(dist) / 2600.0)));
                vec3 _e1982 = acc_3;
                float _e1983 = tr_2;
                vec3 ccol = mix((_e1982 / vec3(max((1.0 - _e1983), 0.0001))), haze_c, (ap_1 * 0.8));
                float _e1993 = veil;
                float _e1994 = tr_2;
                veil = (_e1993 * (1.0 - (((1.0 - _e1994) * _e11) * fade)));
                if (false) {
                    vec3 _e2003 = col;
                    float _e2004 = tr_2;
                    col = mix(_e2003, ccol, (((1.0 - _e2004) * _e11) * fade));
                } else {
                    float _e2010 = tr_2;
                    cp_over(hc, ccol, (((1.0 - _e2010) * _e11) * fade));
                }
            }
        }
    }
    if (false) {
        local_91 = have;
    } else {
        local_91 = false;
    }
    bool _e2019 = local_91;
    if (_e2019) {
        int _e2022 = latest_1;
        local_92 = (_e2022 >= 0);
    } else {
        local_92 = false;
    }
    bool _e2026 = local_92;
    if (_e2026) {
        vec2 _e2027 = cp_dir();
        vec2 side2_ = vec2(-(_e2027.y), _e2027.x);
        float _e2033 = cp_w(6u);
        float a0_ = (_e2033 - 120.0);
        float _e2037 = cp_w(7u);
        float a1_ = (_e2037 + 175.0);
        vec2 o2_ = -(C_4.xz);
        vec2 ra = vec2(dot(rd_10.xz, _e2027), dot(rd_10.xz, side2_));
        vec2 oa_2 = vec2(dot(o2_, _e2027), dot(o2_, side2_));
        vec2 inv_1 = (vec2(1.0) / mix(ra, vec2(1e-6), lessThan(abs(ra), vec2(1e-6))));
        vec2 ta_3 = ((vec2(a0_, -(175.0)) - oa_2) * inv_1);
        vec2 tb_1 = ((vec2(a1_, 175.0) - oa_2) * inv_1);
        t0_3 = max(max(min(ta_3.x, tb_1.x), min(ta_3.y, tb_1.y)), 0.0);
        float _e2085 = col_t;
        t1_2 = min(min(max(ta_3.x, tb_1.x), max(ta_3.y, tb_1.y)), min(min(scene_len_3, _e2085), 1800.0));
        ylo = (min(C_4.y, me.y) - 6.0);
        yhi = (max(C_4.y, me.y) + 40.0);
        float _e2104 = cp_w(CP_HF);
        if ((_e2104 > 1.0)) {
            float _e2107 = ylo;
            float _e2110 = cp_w(1026u);
            ylo = min(_e2107, ((C_4.y + _e2110) - 6.0));
            float _e2115 = yhi;
            float _e2118 = cp_w(1027u);
            yhi = max(_e2115, ((C_4.y + _e2118) + 40.0));
        }
        if ((abs(rd_10.y) > 1e-5)) {
            float _e2127 = ylo;
            float ya_2 = (_e2127 / rd_10.y);
            float _e2130 = yhi;
            float yb_1 = (_e2130 / rd_10.y);
            float _e2133 = t0_3;
            t0_3 = max(_e2133, min(ya_2, yb_1));
            float _e2136 = t1_2;
            t1_2 = min(_e2136, max(ya_2, yb_1));
        } else {
            float _e2139 = ylo;
            if (!((_e2139 > 0.0))) {
                float _e2145 = yhi;
                local_93 = (_e2145 < 0.0);
            } else {
                local_93 = true;
            }
            bool _e2149 = local_93;
            if (_e2149) {
                t1_2 = -1.0;
            }
        }
        float _e2151 = t1_2;
        float _e2152 = t0_3;
        if ((_e2151 > _e2152)) {
            float _e2170 = ign((in_3.position.xy + vec2(0.0, (fract((_e6 * 5.0)) * 53.0))));
            bool loop_init_23 = true;
            while(true) {
                if (!loop_init_23) {
                    int _e2343 = i_18;
                    i_18 = (_e2343 + 1);
                }
                loop_init_23 = false;
                int _e2173 = i_18;
                if ((_e2173 < 22)) {
                } else {
                    break;
                }
                {
                    int _e2175 = i_18;
                    float u0_1 = ((float(_e2175) + _e2170) / float(22));
                    int _e2180 = i_18;
                    float u1_1 = (((float(_e2180) + _e2170) + 1.0) / float(22));
                    float _e2187 = t0_3;
                    float _e2188 = t1_2;
                    float _e2189 = t0_3;
                    float t_10 = (_e2187 + (((_e2188 - _e2189) * u0_1) * u0_1));
                    float _e2194 = t1_2;
                    float _e2195 = t0_3;
                    float dt_4 = ((_e2194 - _e2195) * ((u1_1 * u1_1) - (u0_1 * u0_1)));
                    vec3 p_32 = (rd_10 * t_10);
                    vec3 q_24 = (p_32 - C_4);
                    float _e2205 = cp_land(q_24.xz);
                    float h_11 = (q_24.y - _e2205);
                    if (!((h_11 > 60.0))) {
                        local_94 = (h_11 < -4.0);
                    } else {
                        local_94 = true;
                    }
                    bool _e2215 = local_94;
                    if (_e2215) {
                        continue;
                    }
                    vec2 _e2216 = cp_dust(q_24, h_11, _e6, _e88);
                    if ((_e2216.x <= 0.0)) {
                        continue;
                    }
                    vec3 w_15 = (p_32 + cam_6);
                    float _e2232 = gnoise3_(((w_15 * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, (-0.9 * _e6), 0.0)));
                    float _e2241 = gnoise3_(((w_15 * 0.029411765) + vec3(0.0, (-0.25 * _e6), 9.0)));
                    float hw_2 = ((_e2216.y * (0.45 + (1.1 * _e2232))) * (0.6 + (0.8 * _e2241)));
                    float upw = (smoothstep(hw_2, (hw_2 * 0.3), h_11) * smoothstep(-4.0, 0.0, h_11));
                    den_1 = (((_e2216.x * clamp(((1.5 * _e2232) + 0.15), 0.0, 1.0)) * (0.35 + (1.3 * _e2241))) * upw);
                    float _e2274 = den_1;
                    den_1 = ((_e2274 * smoothstep(4.0, 45.0, t_10)) * 0.16);
                    float _e2281 = den_1;
                    if ((_e2281 <= 0.0005)) {
                        continue;
                    }
                    float _e2284 = den_1;
                    float al_5 = (1.0 - exp((-(_e2284) * dt_4)));
                    float lo_4 = ((0.45 + (0.55 * clamp((h_11 / 8.0), 0.0, 1.0))) * (0.55 + (0.7 * _e2232)));
                    dc = (vec3(0.6, 0.53, 0.42) * (((sunc * 0.7) * lo_4) + (amb_1 * 0.6)));
                    vec3 _e2314 = dc;
                    CpLit _e2315 = lit_1;
                    vec3 _e2316 = cp_lit_at(_e2315, p_32);
                    dc = (_e2314 + (_e2316 * 0.3));
                    vec3 _e2320 = dc;
                    dc = mix(_e2320, haze_c, ((1.0 - exp((-(t_10) / 2600.0))) * 0.7));
                    vec3 _e2330 = acc_4;
                    float _e2331 = tr_3;
                    vec3 _e2333 = dc;
                    acc_4 = (_e2330 + ((_e2331 * al_5) * _e2333));
                    float _e2336 = tr_3;
                    tr_3 = (_e2336 * (1.0 - al_5));
                    float _e2340 = tr_3;
                    if ((_e2340 < 0.02)) {
                        break;
                    }
                }
            }
            float kf = (_e11 * fade);
            float _e2347 = veil;
            float _e2350 = tr_3;
            veil = (_e2347 * ((1.0 - kf) + (kf * _e2350)));
            if (false) {
                vec3 _e2355 = col;
                vec3 _e2356 = col;
                float _e2357 = tr_3;
                vec3 _e2359 = acc_4;
                col = mix(_e2355, ((_e2356 * _e2357) + _e2359), kf);
            } else {
                vec4 _e2362 = hc;
                float _e2366 = tr_3;
                vec3 _e2370 = acc_4;
                float _e2374 = hc.w;
                float _e2377 = tr_3;
                hc = vec4(((_e2362.xyz * ((1.0 - kf) + (kf * _e2366))) + (_e2370 * kf)), (_e2374 * ((1.0 - kf) + (kf * _e2377))));
            }
        }
    }
    if (false) {
        local_95 = have;
    } else {
        local_95 = false;
    }
    bool _e2386 = local_95;
    if (_e2386) {
        int _e2389 = latest_1;
        local_96 = (_e2389 >= 0);
    } else {
        local_96 = false;
    }
    bool _e2393 = local_96;
    if (_e2393) {
        ylo_1 = (min(C_4.y, me.y) - 6.0);
        yhi_1 = (max(C_4.y, me.y) + 45.0);
        float _e2407 = cp_w(CP_HF);
        if ((_e2407 > 1.0)) {
            float _e2410 = ylo_1;
            float _e2413 = cp_w(1026u);
            ylo_1 = min(_e2410, ((C_4.y + _e2413) - 6.0));
            float _e2418 = yhi_1;
            float _e2421 = cp_w(1027u);
            yhi_1 = max(_e2418, ((C_4.y + _e2421) + 45.0));
        }
        float _e2428 = col_t;
        t1_3 = min(min(scene_len_3, _e2428), 1600.0);
        if ((abs(rd_10.y) > 1e-5)) {
            float _e2437 = ylo_1;
            float ya_3 = (_e2437 / rd_10.y);
            float _e2440 = yhi_1;
            float yb_2 = (_e2440 / rd_10.y);
            float _e2443 = t0_4;
            t0_4 = max(_e2443, min(ya_3, yb_2));
            float _e2446 = t1_3;
            t1_3 = min(_e2446, max(ya_3, yb_2));
        } else {
            float _e2449 = ylo_1;
            if (!((_e2449 > 0.0))) {
                float _e2455 = yhi_1;
                local_97 = (_e2455 < 0.0);
            } else {
                local_97 = true;
            }
            bool _e2459 = local_97;
            if (_e2459) {
                t1_3 = -1.0;
            }
        }
        float _e2471 = ign((in_3.position.xy + vec2(0.0, (fract((_e6 * 5.0)) * 53.0))));
        vec3 dcol_1 = ((vec3(0.62, 0.55, 0.34) * sunc) * 0.75);
        bool loop_init_24 = true;
        while(true) {
            if (!loop_init_24) {
                int _e2600 = j_5;
                j_5 = (_e2600 + 1);
            }
            loop_init_24 = false;
            int _e2481 = j_5;
            if ((_e2481 < 3)) {
            } else {
                break;
            }
            {
                int _e2484 = latest_1;
                int _e2485 = j_5;
                int _e2487 = j_5;
                int b_29 = ((_e2487 == 2) ? lastb_1 : (_e2484 - _e2485));
                if (!((b_29 < 0))) {
                    int _e2496 = j_5;
                    if ((_e2496 < 2)) {
                        local_99 = (b_29 == lastb_1);
                    } else {
                        local_99 = false;
                    }
                    bool _e2503 = local_99;
                    local_98 = _e2503;
                } else {
                    local_98 = true;
                }
                bool _e2505 = local_98;
                if (!(_e2505)) {
                    int _e2509 = j_5;
                    if ((_e2509 == 2)) {
                        int _e2514 = latest_1;
                        local_101 = (_e2514 != lastb_1);
                    } else {
                        local_101 = false;
                    }
                    bool _e2517 = local_101;
                    local_100 = _e2517;
                } else {
                    local_100 = true;
                }
                bool _e2519 = local_100;
                if (_e2519) {
                    continue;
                }
                vec4 _e2520 = cp_bomb(b_29);
                float a_30 = (_e6 - _e2520.w);
                bool big_4 = (b_29 == lastb_1);
                if (!((a_30 <= 0.0))) {
                    local_102 = (a_30 > (big_4 ? 32.0 : 1.2));
                } else {
                    local_102 = true;
                }
                bool _e2534 = local_102;
                if (_e2534) {
                    continue;
                }
                float _e2535 = cp_size(b_29);
                float amp_4 = (big_4 ? 1.0 : (0.55 * (1.0 - smoothstep(0.55, 1.15, a_30))));
                float _e2558 = t0_4;
                float _e2559 = t1_3;
                vec4 _e2560 = cp_front_march(rd_10, C_4, (C_4 + _e2520.xyz), a_30, amp_4, (big_4 ? 1.0 : (0.55 * _e2535)), (big_4 ? 1.0 : 3.0), (big_4 ? 32.0 : (12.0 * _e2535)), _e2558, _e2559, _e2471, dcol_1, amb_1);
                if ((_e2560.w < 0.999)) {
                    float kf_1 = (_e11 * fade);
                    float _e2565 = veil;
                    veil = (_e2565 * ((1.0 - kf_1) + (kf_1 * _e2560.w)));
                    if (false) {
                        vec3 _e2573 = col;
                        vec3 _e2574 = col;
                        col = mix(_e2573, ((_e2574 * _e2560.w) + _e2560.xyz), kf_1);
                    } else {
                        vec4 _e2580 = hc;
                        float _e2592 = hc.w;
                        hc = vec4(((_e2580.xyz * ((1.0 - kf_1) + (kf_1 * _e2560.w))) + (_e2560.xyz * kf_1)), (_e2592 * ((1.0 - kf_1) + (kf_1 * _e2560.w))));
                    }
                }
            }
        }
    }
    if (false) {
        vec4 _e2604 = hc;
        float _e2607 = col_t;
        return CpOut(_e2604, vec4(min(scene_len_3, 60000.0), min(_e2607, 60000.0), 0.0, 0.0));
    }
    float _e2614 = col_t;
    float lim_1 = min(scene_len_3, _e2614);
    if (have) {
        int _e2618 = latest_1;
        local_103 = (_e2618 >= 0);
    } else {
        local_103 = false;
    }
    bool _e2622 = local_103;
    if (_e2622) {
        float _e2633 = ign((in_3.position.xy + vec2((fract((_e6 * 3.0)) * 71.0), 13.0)));
        bool loop_init_25 = true;
        while(true) {
            if (!loop_init_25) {
                int _e3067 = b_15;
                b_15 = (_e3067 + 1);
            }
            loop_init_25 = false;
            int _e2639 = b_15;
            int _e2640 = latest_1;
            if ((_e2639 <= _e2640)) {
            } else {
                break;
            }
            {
                int _e2642 = b_15;
                vec4 _e2643 = cp_bomb(_e2642);
                float a_31 = (_e6 - _e2643.w);
                int _e2646 = b_15;
                bool big_5 = (_e2646 == lastb_1);
                float _e2648 = cp_burn(a_31, big_5);
                int _e2649 = b_15;
                float _e2650 = cp_size(_e2649);
                vec3 Cb = (C_4 + _e2643.xyz);
                vec3 mc = (Cb + vec3(0.0, 4.0, 0.0));
                float tm = max(dot(mc, rd_10), 0.0);
                float reach = (((big_5 ? 80.0 : 45.0) * _e2650) + 8.0);
                if (!((length((mc - (rd_10 * tm))) > (reach + 6.0)))) {
                    local_104 = ((tm - reach) > lim_1);
                } else {
                    local_104 = true;
                }
                bool _e2679 = local_104;
                if (_e2679) {
                    continue;
                }
                if ((_e2648 > 0.0)) {
                    float fr_1 = ((big_5 ? 23.0 : 13.75) * _e2650);
                    vec3 _e2686 = glow;
                    int _e2700 = b_15;
                    vec3 _e2704 = cp_flames(rd_10, Cb, fr_1, (big_5 ? (10.0 + (4.0 * _e2650)) : (6.0 + (4.0 * _e2650))), ((big_5 ? 10.6 : 8.0) * _e2650), lim_1, _e2633, _e6, (float(_e2700) * 7.3), _e2648);
                    glow = (_e2686 + _e2704);
                    f_9 = 0u;
                    bool loop_init_26 = true;
                    while(true) {
                        if (!loop_init_26) {
                            uint _e2786 = f_9;
                            f_9 = (_e2786 + 1u);
                        }
                        loop_init_26 = false;
                        uint _e2708 = f_9;
                        if ((_e2708 < 4u)) {
                        } else {
                            break;
                        }
                        {
                            int _e2711 = b_15;
                            uint _e2715 = f_9;
                            uint hk = ((uint(_e2711) * 8u) + _e2715);
                            float _e2719 = mh(hk, seed_17, 1793u);
                            float ang_7 = (TAU * _e2719);
                            float _e2726 = mh(hk, seed_17, 1794u);
                            float rr_4 = (((big_5 ? 71.0 : 35.0) * _e2650) * (0.4 + (0.65 * _e2726)));
                            vec2 off_5 = (vec2(cos(ang_7), sin(ang_7)) * rr_4);
                            vec2 gq = (_e2643.xz + off_5);
                            float _e2739 = cp_land(gq);
                            vec3 sc_2 = (C_4 + vec3(gq.x, _e2739, gq.y));
                            float _e2748 = mh(hk, seed_17, 1795u);
                            float start = (((rr_4 / CP_V) + 0.4) + (1.2 * _e2748));
                            float _e2753 = mh(hk, seed_17, 1796u);
                            float life_1 = (6.0 + (10.0 * _e2753));
                            float Is = (smoothstep(start, (start + 0.8), a_31) * (1.0 - smoothstep((life_1 * 0.5), life_1, a_31)));
                            vec3 _e2767 = glow;
                            float _e2769 = mh(hk, seed_17, 1797u);
                            float _e2775 = mh(hk, seed_17, 1798u);
                            vec3 _e2784 = cp_flames(rd_10, sc_2, (1.6 + (1.6 * _e2769)), (2.5 + (4.0 * _e2775)), 0.0, lim_1, _e2633, _e6, (float(hk) * 3.7), Is);
                            glow = (_e2767 + _e2784);
                        }
                    }
                    e_2 = 0u;
                    bool loop_init_27 = true;
                    while(true) {
                        if (!loop_init_27) {
                            uint _e2926 = e_2;
                            e_2 = (_e2926 + 1u);
                        }
                        loop_init_27 = false;
                        uint _e2791 = e_2;
                        if ((_e2791 < 14u)) {
                        } else {
                            break;
                        }
                        {
                            int _e2794 = b_15;
                            uint _e2798 = e_2;
                            uint hk_1 = ((uint(_e2794) * 32u) + _e2798);
                            float _e2801 = mh(hk_1, seed_17, 1809u);
                            float per = (2.4 + (1.8 * _e2801));
                            float _e2807 = mh(hk_1, seed_17, 1810u);
                            float ea = (fract(((a_31 + (per * _e2807)) / per)) * per);
                            float _e2815 = mh(hk_1, seed_17, 1811u);
                            float ang_8 = (TAU * _e2815);
                            float _e2822 = mh(hk_1, seed_17, 1812u);
                            float r0_3 = (((big_5 ? 19.0 : 11.0) * _e2650) * sqrt(_e2822));
                            float _e2827 = mh(hk_1, seed_17, 1813u);
                            float ph_2 = (TAU * _e2827);
                            float _e2832 = mh(hk_1, seed_17, 1814u);
                            vec3 _e2848 = cp_wind();
                            vec3 pe = (((Cb + vec3((cos(ang_8) * r0_3), ((0.5 + (ea * (2.5 + (3.0 * _e2832)))) + ((0.6 * ea) * ea)), (sin(ang_8) * r0_3))) + (_e2848 * (0.8 * ea))) + ((vec3(sin(((ea * 2.1) + ph_2)), 0.0, cos(((ea * 1.7) + ph_2))) * 1.4) * ea));
                            float te = dot(pe, rd_10);
                            if (!((te < 1.0))) {
                                local_105 = (te > lim_1);
                            } else {
                                local_105 = true;
                            }
                            bool _e2875 = local_105;
                            if (_e2875) {
                                continue;
                            }
                            float we = max(0.1, ((te * px_a) * 0.7));
                            float oe = length((pe - (rd_10 * te)));
                            if ((oe > (we * 3.0))) {
                                continue;
                            }
                            float fl_1 = (0.6 + (0.4 * sin(((_e6 * 23.0) + (ph_2 * 5.0)))));
                            vec3 _e2897 = glow;
                            glow = (_e2897 + (((((((vec3(3.6, 1.5, 0.35) * exp(-(pow((oe / we), 2.0)))) * min((0.1 / we), 1.0)) * (1.0 - (ea / per))) * (1.0 - (ea / per))) * fl_1) * _e2648) * 2.0));
                        }
                    }
                }
                if ((a_31 > 0.0)) {
                    local_106 = (a_31 < 0.8);
                } else {
                    local_106 = false;
                }
                bool _e2936 = local_106;
                if (_e2936) {
                    e_3 = 0u;
                    bool loop_init_28 = true;
                    while(true) {
                        if (!loop_init_28) {
                            uint _e3064 = e_3;
                            e_3 = (_e3064 + 1u);
                        }
                        loop_init_28 = false;
                        uint _e2939 = e_3;
                        if ((_e2939 < 20u)) {
                        } else {
                            break;
                        }
                        {
                            int _e2942 = b_15;
                            uint _e2946 = e_3;
                            uint hk_2 = ((uint(_e2942) * 64u) + _e2946);
                            float _e2950 = mh(hk_2, seed_17, 1825u);
                            float ang_9 = (TAU * _e2950);
                            float _e2953 = mh(hk_2, seed_17, 1826u);
                            float el = (0.25 + (1.1 * _e2953));
                            float _e2959 = mh(hk_2, seed_17, 1827u);
                            float sp = ((50.0 + (70.0 * _e2959)) * sqrt(_e2650));
                            vec3 v_6 = (vec3((cos(ang_9) * cos(el)), sin(el), (sin(ang_9) * cos(el))) * sp);
                            vec3 pa_2 = (((Cb + vec3(0.0, 1.5, 0.0)) + ((v_6 * (1.0 - exp((-(2.2) * a_31)))) / vec3(2.2))) - vec3(0.0, ((9.0 * a_31) * a_31), 0.0));
                            float a1_1 = max((a_31 - 0.03), 0.0);
                            vec3 pb_2 = (((Cb + vec3(0.0, 1.5, 0.0)) + ((v_6 * (1.0 - exp((-(2.2) * a1_1)))) / vec3(2.2))) - vec3(0.0, ((9.0 * a1_1) * a1_1), 0.0));
                            vec3 _e3022 = ray_seg(rd_10, pa_2, pb_2);
                            if ((_e3022.y > lim_1)) {
                                continue;
                            }
                            float ws = max(0.12, ((_e3022.y * px_a) * 0.6));
                            float _e3032 = mh(hk_2, seed_17, 1828u);
                            float lifeu = (1.0 - (a_31 / (0.4 + (0.4 * _e3032))));
                            vec3 _e3040 = glow;
                            glow = (_e3040 + (((((vec3(4.0, 2.8, 1.2) * exp(-(pow((_e3022.x / ws), 2.0)))) * min((0.12 / ws), 1.0)) * clamp(lifeu, 0.0, 1.0)) * clamp(lifeu, 0.0, 1.0)) * 2.5));
                        }
                    }
                }
            }
        }
        vec3 _e3070 = col;
        vec3 _e3071 = glow;
        float _e3074 = veil;
        col = (_e3070 + (((_e3071 * _e11) * fade) * (0.2 + (0.8 * _e3074))));
    }
    if (have) {
        float _e3084 = _group_0_binding_4_fs.resolution.y;
        float _e3088 = _group_0_binding_4_fs.view_params.w;
        float fpx_1 = (_e3084 / (2.0 * tan((_e3088 * 0.5))));
        bool loop_init_29 = true;
        while(true) {
            if (!loop_init_29) {
                int _e3202 = b_16;
                b_16 = (_e3202 + 1);
            }
            loop_init_29 = false;
            int _e3101 = b_16;
            if ((_e3101 < _e88)) {
            } else {
                break;
            }
            {
                int _e3103 = b_16;
                vec4 _e3104 = cp_bomb(_e3103);
                int _e3105 = b_16;
                float _e3106 = cp_release(_e3105);
                float since_1 = (_e6 - _e3106);
                if (!((since_1 <= 0.0))) {
                    local_107 = (_e6 >= _e3104.w);
                } else {
                    local_107 = true;
                }
                bool _e3116 = local_107;
                if (_e3116) {
                    continue;
                }
                int _e3117 = b_16;
                float _e3118 = cp_size(_e3117);
                int _e3119 = b_16;
                vec3 _e3120 = cp_fall(_e3119, _e6);
                vec3 pa_3 = (C_4 + _e3120);
                int _e3122 = b_16;
                vec3 _e3125 = cp_fall(_e3122, (_e6 - 0.035));
                vec3 pb_3 = (C_4 + _e3125);
                vec3 _e3127 = ray_seg(rd_10, pa_3, pb_3);
                if ((_e3127.y > (lim_1 + 2.0))) {
                    continue;
                }
                float show = smoothstep(0.0, 0.15, since_1);
                float w_16 = max((0.55 * _e3118), ((_e3127.y * px_a) * 0.7));
                float _e3142 = cov;
                cov = max(_e3142, ((exp(-(pow((_e3127.x / w_16), 2.0))) * min(((0.55 * _e3118) / w_16), 1.0)) * show));
                int _e3157 = b_16;
                int _e3160 = b_16;
                float _e3161 = cp_release(_e3160);
                vec3 _e3163 = cp_fall(_e3157, max((_e6 - 0.5), _e3161));
                vec3 qa = (C_4 + _e3163);
                vec3 _e3165 = ray_seg(rd_10, pb_3, qa);
                if ((_e3165.y < lim_1)) {
                    float wv = max((0.5 + (1.2 * _e3165.z)), ((_e3165.y * px_a) * 0.7));
                    float _e3178 = vap;
                    vap = max(_e3178, ((((exp(-(pow((_e3165.x / wv), 2.0))) * min(((0.5 + (1.2 * _e3165.z)) / wv), 1.0)) * (1.0 - _e3165.z)) * 0.22) * show));
                }
            }
        }
        vec3 bc_1 = (vec3(0.035, 0.034, 0.036) * ((amb_1 * 1.2) + (sunc * 0.25)));
        vec3 _e3215 = col;
        float _e3226 = vap;
        col = mix(_e3215, (vec3(0.85, 0.86, 0.88) * ((sunc * 0.6) + (amb_1 * 0.8))), (_e3226 * _e11));
        vec3 _e3229 = col;
        float _e3230 = cov;
        col = mix(_e3229, bc_1, (_e3230 * _e11));
    }
    if (have) {
        int _e3235 = latest_1;
        local_108 = (_e3235 >= 0);
    } else {
        local_108 = false;
    }
    bool _e3239 = local_108;
    if (_e3239) {
        int _e3240 = latest_1;
        b_17 = max((_e3240 - 3), 0);
        bool loop_init_30 = true;
        while(true) {
            if (!loop_init_30) {
                int _e3411 = b_17;
                b_17 = (_e3411 + 1);
            }
            loop_init_30 = false;
            int _e3246 = b_17;
            int _e3247 = latest_1;
            if ((_e3246 <= _e3247)) {
            } else {
                break;
            }
            {
                int _e3249 = b_17;
                vec4 _e3250 = cp_bomb(_e3249);
                float a_32 = (_e6 - _e3250.w);
                int _e3253 = b_17;
                bool big_6 = (_e3253 == lastb_1);
                if (!((a_32 <= 0.02))) {
                    local_109 = (a_32 > (big_6 ? 2.6 : 1.6));
                } else {
                    local_109 = true;
                }
                bool _e3265 = local_109;
                if (_e3265) {
                    continue;
                }
                int _e3266 = b_17;
                float _e3267 = cp_size(_e3266);
                float s_15 = (_e3267 * (big_6 ? 2.0 : 1.0));
                float rf_2 = (CP_V * a_32);
                vec2 c2_ = (C_4 + _e3250.xyz).xz;
                float a2_2 = max(dot(rd_10.xz, rd_10.xz), 1e-8);
                float bb_2 = -(dot(rd_10.xz, c2_));
                float disc_1 = ((bb_2 * bb_2) - (a2_2 * (dot(c2_, c2_) - (rf_2 * rf_2))));
                if ((disc_1 <= 0.0)) {
                    continue;
                }
                float sq_1 = sqrt(disc_1);
                e_4 = 0;
                bool loop_init_31 = true;
                while(true) {
                    if (!loop_init_31) {
                        int _e3408 = e_4;
                        e_4 = (_e3408 + 1);
                    }
                    loop_init_31 = false;
                    int _e3296 = e_4;
                    if ((_e3296 < 2)) {
                    } else {
                        break;
                    }
                    {
                        int _e3301 = e_4;
                        float t_11 = ((-(bb_2) + ((_e3301 == 1) ? sq_1 : -(sq_1))) / a2_2);
                        if (!((t_11 < 1.0))) {
                            local_110 = (t_11 > lim_1);
                        } else {
                            local_110 = true;
                        }
                        bool _e3314 = local_110;
                        if (_e3314) {
                            continue;
                        }
                        vec3 p_33 = (rd_10 * t_11);
                        vec3 q_25 = (p_33 - C_4);
                        float _e3319 = cp_land(q_25.xz);
                        float hg = (q_25.y - _e3319);
                        float hr = (s_15 * (2.0 + (0.012 * rf_2)));
                        if (!((hg < -1.5))) {
                            local_111 = (hg > (hr * 1.6));
                        } else {
                            local_111 = true;
                        }
                        bool _e3335 = local_111;
                        if (_e3335) {
                            continue;
                        }
                        vec2 radial = normalize((p_33.xz - c2_));
                        float gl = max(abs(dot(normalize(rd_10.xz), radial)), 0.22);
                        float ang_10 = atan(radial.y, radial.x);
                        int _e3358 = b_17;
                        float _e3362 = gnoise3_(vec3(((cos(ang_10) * rf_2) / 9.0), ((sin(ang_10) * rf_2) / 9.0), ((a_32 * 3.0) + float(_e3358))));
                        float al_6 = (((((((0.3 * s_15) * exp((-(a_32) / 0.5))) * exp((-(rf_2) / (260.0 * s_15)))) * smoothstep((hr * 1.6), (hr * 0.2), hg)) * smoothstep(-1.5, 0.0, hg)) * clamp(((_e3362 * 1.6) - 0.2), 0.0, 1.0)) / gl);
                        vec3 rc_2 = (vec3(0.62, 0.56, 0.45) * ((sunc * 0.75) + (amb_1 * 0.7)));
                        vec3 _e3403 = col;
                        col = mix(_e3403, rc_2, ((clamp(al_6, 0.0, 1.0) * _e11) * fade));
                    }
                }
            }
        }
    }
    if (have) {
        int _e3416 = latest_1;
        local_112 = (_e3416 >= 0);
    } else {
        local_112 = false;
    }
    bool _e3420 = local_112;
    if (_e3420) {
        float _e3424 = _group_0_binding_4_fs.resolution.y;
        float _e3428 = _group_0_binding_4_fs.view_params.w;
        float fpx_2 = (_e3424 / (2.0 * tan((_e3428 * 0.5))));
        vec2 pxy = in_3.position.xy;
        float wpx = (1.0 / fpx_2);
        int _e3445 = latest_1;
        b_18 = max((_e3445 - 6), 0);
        bool loop_init_32 = true;
        while(true) {
            if (!loop_init_32) {
                int _e3811 = b_18;
                b_18 = (_e3811 + 1);
            }
            loop_init_32 = false;
            int _e3451 = b_18;
            int _e3452 = latest_1;
            if ((_e3451 <= _e3452)) {
            } else {
                break;
            }
            {
                int _e3454 = b_18;
                vec4 _e3455 = cp_bomb(_e3454);
                float a_33 = (_e6 - _e3455.w);
                if (!((a_33 <= 0.0))) {
                    local_113 = (a_33 > 9.0);
                } else {
                    local_113 = true;
                }
                bool _e3466 = local_113;
                if (_e3466) {
                    continue;
                }
                vec3 Cb_1 = (C_4 + _e3455.xyz);
                vec3 mc_1 = (Cb_1 + vec3(0.0, 35.0, 0.0));
                float tm_1 = max(dot(mc_1, rd_10), 0.0);
                int _e3477 = b_18;
                int _e3482 = b_18;
                float _e3483 = cp_size(_e3482);
                float rch = (((_e3477 == lastb_1) ? 260.0 : 150.0) * _e3483);
                if (!((length((mc_1 - (rd_10 * tm_1))) > rch))) {
                    local_114 = ((tm_1 - rch) > lim_1);
                } else {
                    local_114 = true;
                }
                bool _e3495 = local_114;
                if (_e3495) {
                    continue;
                }
                float _e3498 = cp_w(1026u);
                float low_2 = ((C_4.y + min(_e3498, _e3455.y)) - 3.0);
                int _e3506 = b_18;
                int cnt = ((_e3506 == lastb_1) ? 72 : CP_DPB);
                i_19 = 0;
                bool loop_init_33 = true;
                while(true) {
                    if (!loop_init_33) {
                        int _e3808 = i_19;
                        i_19 = (_e3808 + 1);
                    }
                    loop_init_33 = false;
                    int _e3511 = i_19;
                    if ((_e3511 < cnt)) {
                    } else {
                        break;
                    }
                    {
                        int _e3513 = b_18;
                        int _e3516 = i_19;
                        CpChunk _e3518 = cp_chunk(((_e3513 * CP_DPB) + _e3516), a_33, Cb_1);
                        ch = _e3518;
                        float _e3521 = ch.live;
                        if (!((_e3521 <= 0.0))) {
                            float _e3529 = ch.p.y;
                            local_115 = (_e3529 < low_2);
                        } else {
                            local_115 = true;
                        }
                        bool _e3532 = local_115;
                        if (_e3532) {
                            continue;
                        }
                        vec3 _e3534 = ch.p;
                        float dist_1 = length(_e3534);
                        if (!((dist_1 > lim_1))) {
                            local_116 = (dist_1 < 1.0);
                        } else {
                            local_116 = true;
                        }
                        bool _e3543 = local_116;
                        if (_e3543) {
                            continue;
                        }
                        int _e3544 = b_18;
                        int _e3547 = i_19;
                        float _e3551 = mh(uint(((_e3544 * CP_DPB) + _e3547)), seed_17, 2464u);
                        int _e3552 = b_18;
                        if ((_e3551 < ((_e3552 == lastb_1) ? 0.6 : 0.33))) {
                            int _e3560 = b_18;
                            local_117 = (a_33 < ((_e3560 == lastb_1) ? 8.0 : 5.0));
                        } else {
                            local_117 = false;
                        }
                        bool burning = local_117;
                        vec3 _e3569 = ch.p;
                        vec3 _e3571 = ch.p;
                        float off_6 = length((_e3569 - (rd_10 * dot(_e3571, rd_10))));
                        float _e3577 = ch.s;
                        vec3 _e3581 = ch.v;
                        if ((off_6 > ((((_e3577 * 4.0) + (length(_e3581) * (burning ? 0.5 : 0.05))) + 1.5) + ((6.0 * dist_1) * wpx)))) {
                            continue;
                        }
                        vec3 _e3596 = ch.p;
                        vec3 gq_1 = (_e3596 - C_4);
                        float _e3600 = cp_land(gq_1.xz);
                        float _e3604 = cp_land(gq_1.xz);
                        ch.live = smoothstep((_e3600 - 1.0), (_e3604 + 1.5), gq_1.y);
                        float _e3610 = ch.live;
                        if ((_e3610 <= 0.0)) {
                            continue;
                        }
                        vec3 _e3614 = ch.p;
                        vec3 _e3615 = project_rel(_e3614);
                        if ((_e3615.z < 0.0)) {
                            continue;
                        }
                        vec4 _e3622 = _group_0_binding_4_fs.resolution;
                        vec2 q0_ = (_e3615.xy * _e3622.xy);
                        float _e3626 = ch.s;
                        float rad_2 = max(((_e3626 * fpx_2) / dist_1), 0.55);
                        vec3 _e3632 = ch.p;
                        vec3 _e3634 = ch.v;
                        vec3 _e3638 = project_rel((_e3632 - (_e3634 * 0.03)));
                        vec4 _e3642 = _group_0_binding_4_fs.resolution;
                        vec2 q1_3 = (_e3638.xy * _e3642.xy);
                        vec2 ab_5 = (q1_3 - q0_);
                        if (burning) {
                            vec3 _e3647 = ch.p;
                            vec3 _e3649 = ch.v;
                            vec3 _e3658 = project_rel(((_e3647 - (_e3649 * 0.45)) + vec3(0.0, 0.8, 0.0)));
                            vec4 _e3662 = _group_0_binding_4_fs.resolution;
                            vec2 q2_2 = (_e3658.xy * _e3662.xy);
                            vec2 tb_2 = (q2_2 - q0_);
                            float uu = clamp((dot((pxy - q0_), tb_2) / max(dot(tb_2, tb_2), 0.0001)), 0.0, 1.0);
                            float wd_1 = ((rad_2 * (0.7 + (2.2 * uu))) + 0.6);
                            float et = length((pxy - (q0_ + (tb_2 * uu))));
                            float _e3684 = smk;
                            float _e3695 = ch.live;
                            int _e3701 = b_18;
                            smk = max(_e3684, (((((clamp((1.0 - (et / wd_1)), 0.0, 1.0) * (1.0 - uu)) * 0.5) * _e3695) * step(0.5, _e3658.z)) * clamp((1.0 - (a_33 / ((_e3701 == lastb_1) ? 8.0 : 5.0))), 0.0, 1.0)));
                        }
                        if ((length((pxy - q0_)) > (((rad_2 * 1.5) + length(ab_5)) + 2.0))) {
                            continue;
                        }
                        float w_17 = clamp((dot((pxy - q0_), ab_5) / max(dot(ab_5, ab_5), 0.0001)), 0.0, 1.0);
                        float e_14 = length((pxy - (q0_ + (ab_5 * w_17))));
                        int _e3734 = b_18;
                        int _e3737 = i_19;
                        float _e3744 = cp_w(((CP_DB + (CP_DW * uint(((_e3734 * CP_DPB) + _e3737)))) + 8u));
                        float spin = (a_33 * _e3744);
                        float th_2 = atan((pxy.y - q0_.y), (pxy.x - q0_.x));
                        int _e3755 = i_19;
                        float lump = ((1.0 + (0.28 * sin((((th_2 * 3.0) + float(_e3755)) + spin)))) + (0.12 * sin(((th_2 * 5.0) - (spin * 1.3)))));
                        float _e3779 = ch.live;
                        float cv = ((clamp((((rad_2 * lump) + 0.5) - e_14), 0.0, 1.0) * _e3779) * clamp((rad_2 / max((length(ab_5) * 0.5), rad_2)), 0.0, 1.0));
                        float _e3788 = cov_1;
                        cov_1 = max(_e3788, cv);
                        if (burning) {
                            float _e3790 = hot_1;
                            int _e3798 = i_19;
                            hot_1 = max(_e3790, ((cv * exp((-(a_33) / 2.5))) * (0.75 + (0.25 * sin(((_e6 * 31.0) + float(_e3798)))))));
                        }
                    }
                }
            }
        }
        vec3 dirt = (vec3(0.035, 0.03, 0.026) * ((amb_1 * 1.5) + (sunc * 0.3)));
        vec3 smoke = (vec3(0.2, 0.19, 0.19) * ((amb_1 * 0.8) + (sunc * 0.3)));
        vec3 _e3834 = col;
        float _e3835 = smk;
        col = mix(_e3834, smoke, ((_e3835 * _e11) * fade));
        vec3 _e3839 = col;
        float _e3840 = cov_1;
        col = mix(_e3839, dirt, ((_e3840 * _e11) * fade));
        vec3 _e3844 = col;
        float _e3849 = hot_1;
        col = (_e3844 + (((vec3(3.2, 1.2, 0.22) * _e3849) * _e11) * fade));
    }
    if (have) {
        int _e3856 = latest_1;
        local_118 = (_e3856 == lastb_1);
    } else {
        local_118 = false;
    }
    bool _e3859 = local_118;
    if (_e3859) {
        vec4 _e3860 = cp_bomb(lastb_1);
        float a_34 = (_e6 - _e3860.w);
        float _e3863 = cp_size(lastb_1);
        vec3 Cf_2 = (C_4 + _e3860.xyz);
        float rc_3 = length(Cf_2.xz);
        float _e3883 = cp_cap;
        float Rd_1 = min((_e3863 * ((52.0 * (1.0 - exp((-(a_34) / 1.0)))) + (1.0 * min(a_34, 15.0)))), (_e3883 * 1.35));
        float _e3891 = cp_land(-(C_4.xz));
        float hc0_ = (-(Cf_2.y) - _e3891);
        float tfr = (a_34 - (rc_3 / CP_V));
        float E = (((max(((smoothstep(-0.08, 0.05, tfr) * ((0.6 * exp((-(tfr) / 0.8))) + (0.4 * exp((-(tfr) / 3.5))))) * smoothstep(2600.0, 900.0, rc_3)), ((0.6 * smoothstep((rc_3 - 30.0), (rc_3 + 4.0), Rd_1)) * (1.0 - smoothstep(9.0, 20.0, a_34)))) * smoothstep(40.0, 8.0, hc0_)) * fade) * _e11);
        if ((E > 0.002)) {
            vec3 dust_c = (vec3(0.5, 0.46, 0.4) * ((sunc * 0.55) + (amb_1 * 0.8)));
            vec3 _e3949 = col;
            float lum = dot(_e3949, vec3(0.2126, 0.7152, 0.0722));
            vec3 _e3955 = col;
            col = mix(_e3955, mix(vec3(lum), dust_c, 0.5), (0.26 * E));
            vec3 _e3962 = col;
            col = (_e3962 * mix(vec3(1.0), vec3(1.03, 0.99, 0.93), E));
            vec2 pxy_1 = in_3.position.xy;
            vec4 _e3975 = _group_0_binding_4_fs.resolution;
            vec2 res = _e3975.xy;
            float _e3984 = gnoise3_(vec3((pxy_1 / vec2((0.15 * res.y))), 3.1));
            float _e3994 = gnoise3_(vec3((pxy_1 / vec2((0.07 * res.y))), 7.7));
            float film = ((_e3984 * 0.8) + (_e3994 * 0.2));
            vec3 _e3998 = col;
            col = mix(_e3998, dust_c, ((0.12 * E) * smoothstep(0.35, 0.95, film)));
        }
        float tau_3 = (a_34 - (rc_3 / CP_V));
        float vis_4 = (((smoothstep(40.0, 8.0, hc0_) * smoothstep(2600.0, 900.0, rc_3)) * smoothstep(40.0, 90.0, rc_3)) * _e11);
        if ((vis_4 > 0.0)) {
            local_119 = (tau_3 > 0.2);
        } else {
            local_119 = false;
        }
        bool _e4028 = local_119;
        if (_e4028) {
            vec2 pxy_2 = in_3.position.xy;
            vec4 _e4033 = _group_0_binding_4_fs.resolution;
            vec2 res_1 = _e4033.xy;
            bool loop_init_34 = true;
            while(true) {
                if (!loop_init_34) {
                    uint _e4285 = i_20;
                    i_20 = (_e4285 + 1u);
                }
                loop_init_34 = false;
                uint _e4041 = i_20;
                if ((_e4041 < 12u)) {
                } else {
                    break;
                }
                {
                    uint _e4044 = i_20;
                    float _e4046 = mh(_e4044, seed_17, 976u);
                    float t0_6 = (0.25 + (1.4 * _e4046));
                    float age_1 = (tau_3 - t0_6);
                    if ((age_1 <= 0.0)) {
                        continue;
                    }
                    uint _e4054 = i_20;
                    float _e4056 = mh(_e4054, seed_17, 977u);
                    uint _e4061 = i_20;
                    float _e4063 = mh(_e4061, seed_17, 978u);
                    vec2 c_28 = (vec2((0.03 + (0.94 * _e4056)), (0.02 + (0.4 * pow(_e4063, 1.3)))) * res_1);
                    uint _e4072 = i_20;
                    float _e4074 = mh(_e4072, seed_17, 979u);
                    float r_17 = ((0.011 + (0.026 * pow(_e4074, 0.8))) * res_1.y);
                    vec2 d0_2 = (pxy_2 - c_28);
                    if ((dot(d0_2, d0_2) > ((16.0 * r_17) * r_17))) {
                        continue;
                    }
                    uint _e4092 = i_20;
                    float _e4094 = mh(_e4092, seed_17, 980u);
                    float life_2 = (smoothstep(0.0, 0.08, age_1) * (1.0 - smoothstep(6.0, 16.0, (age_1 + (4.0 * _e4094)))));
                    jj = 0u;
                    bool loop_init_35 = true;
                    while(true) {
                        if (!loop_init_35) {
                            uint _e4282 = jj;
                            jj = (_e4282 + 1u);
                        }
                        loop_init_35 = false;
                        uint _e4106 = jj;
                        if ((_e4106 < 4u)) {
                        } else {
                            break;
                        }
                        {
                            uint _e4109 = i_20;
                            uint _e4112 = jj;
                            float _e4115 = mh(((_e4109 * 7u) + _e4112), seed_17, 992u);
                            uint _e4116 = jj;
                            if ((_e4116 > 0u)) {
                                local_120 = (_e4115 > 0.3);
                            } else {
                                local_120 = false;
                            }
                            bool _e4124 = local_120;
                            if (_e4124) {
                                continue;
                            }
                            uint _e4125 = i_20;
                            uint _e4128 = jj;
                            uint k2_1 = ((_e4125 * 7u) + _e4128);
                            float _e4131 = mh(k2_1, seed_17, 993u);
                            uint _e4137 = jj;
                            float rj = ((_e4137 == 0u) ? r_17 : (r_17 * (0.22 + (0.3 * _e4131))));
                            float _e4143 = mh(k2_1, seed_17, 994u);
                            float ang_11 = (TAU * _e4143);
                            float _e4150 = mh(k2_1, seed_17, 995u);
                            uint _e4157 = jj;
                            vec2 cj = ((_e4157 == 0u) ? c_28 : (c_28 + ((vec2(cos(ang_11), sin(ang_11)) * r_17) * (1.4 + (0.9 * _e4150)))));
                            vec2 dj = (pxy_2 - cj);
                            float _e4164 = mh(k2_1, seed_17, 996u);
                            float rot_1 = (TAU * _e4164);
                            float cr_2 = cos(rot_1);
                            float sr = sin(rot_1);
                            float _e4179 = mh(k2_1, seed_17, 997u);
                            float stretch_1 = (1.0 + ((mix(0.4, 0.06, smoothstep(0.012, 0.03, (rj / res_1.y))) * 2.0) * _e4179));
                            vec2 e_15 = vec2((((dj.x * cr_2) + (dj.y * sr)) / stretch_1), ((-(dj.x) * sr) + (dj.y * cr_2)));
                            float th_3 = atan(e_15.y, e_15.x);
                            float _e4201 = mh(k2_1, seed_17, 998u);
                            float ph_3 = (TAU * _e4201);
                            float q_26 = ((length(e_15) / rj) * ((1.0 + (0.05 * sin(((3.0 * th_3) + ph_3)))) + (0.035 * sin(((5.0 * th_3) - (2.0 * ph_3))))));
                            if ((q_26 >= 1.4)) {
                                continue;
                            }
                            float body = (1.0 - smoothstep(0.3, 1.38, q_26));
                            float ring_1 = (body * mix(0.9, 1.15, smoothstep(0.1, 0.8, q_26)));
                            float _e4245 = gnoise3_(vec3((e_15 / vec2((0.8 * rj))), float((k2_1 % 97u))));
                            float mott = (0.94 + (0.12 * _e4245));
                            float _e4251 = mh(k2_1, seed_17, 999u);
                            uint _e4258 = jj;
                            float op = ((0.14 + (0.34 * pow(_e4251, 0.7))) * ((_e4258 == 0u) ? 1.0 : 0.85));
                            float _e4265 = keep;
                            keep = (_e4265 * (1.0 - (((ring_1 * mott) * op) * life_2)));
                            float _e4272 = shine;
                            shine = (_e4272 + (((body * smoothstep(0.3, -0.9, (dj.y / rj))) * op) * life_2));
                        }
                    }
                }
            }
            vec3 _e4288 = col;
            float _e4289 = keep;
            float _e4306 = shine;
            col = ((_e4288 * mix(1.0, _e4289, (vis_4 * fade))) + (((((vec3(0.42, 0.38, 0.33) * ((sunc * 0.45) + (amb_1 * 0.9))) * 0.4) * min(_e4306, 1.0)) * vis_4) * fade));
        }
    }
    vec3 _e4313 = col;
    vec3 _e4317 = linear_to_srgb(max(_e4313, vec3(0.0)));
    float _e4318 = capture();
    if ((_e4318 > 2.5)) {
        vec2 sp_1 = floor(in_3.position.xy);
        float chk = fract(((sp_1.x + sp_1.y) * 0.5));
        float ycc_y = ((_e4317.y * 0.5) + ((_e4317.x + _e4317.z) * 0.25));
        float ycc_co = (_e4317.x - _e4317.z);
        float ycc_cg = (_e4317.y - ((_e4317.x + _e4317.z) * 0.5));
        return CpOut(vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0), vec4(0.0));
    }
    return CpOut(vec4(_e4317, 1.0), vec4(0.0));
}

vec4 half_px_picture(ivec2 q_9) {
    vec4 _e13 = texelFetch(_group_0_binding_6_fs, ivec2(q_9.x, ((int(uvec2(textureSize(_group_0_binding_6_fs, 0).xy).y) - 1) - q_9.y)), 0);
    return _e13;
}

vec4 half_px_extra(ivec2 q_10) {
    vec4 _e13 = texelFetch(_group_0_binding_7_fs, ivec2(q_10.x, ((int(uvec2(textureSize(_group_0_binding_7_fs, 0).xy).y) - 1) - q_10.y)), 0);
    return _e13;
}

CpOut cp_up(vec2 pos, float len_1) {
    vec4 acc_5 = vec4(0.0);
    float sw = 0.0;
    float best_w = -1.0;
    float best_t = 1000000000.0;
    float near_dz = 1000000000.0;
    vec4 near_c = vec4(0.0, 0.0, 0.0, 1.0);
    float near_t = 1000000000.0;
    int k_12 = 0;
    int k_13 = 0;
    ivec2 hs_3 = ivec2(uvec2(textureSize(_group_0_binding_6_fs, 0).xy));
    vec2 h_12 = ((floor(pos) * 0.5) - vec2(0.25));
    ivec2 i0_1 = ivec2(floor(h_12));
    vec2 f_18 = (h_12 - floor(h_12));
    float lp_1 = min(len_1, 60000.0);
    bool loop_init_36 = true;
    while(true) {
        if (!loop_init_36) {
            int _e96 = k_12;
            k_12 = (_e96 + 1);
        }
        loop_init_36 = false;
        int _e38 = k_12;
        if ((_e38 < 4)) {
        } else {
            break;
        }
        {
            int _e41 = k_12;
            int _e44 = k_12;
            ivec2 o_7 = ivec2((_e41 & 1), (_e44 >> 1u));
            ivec2 q_27 = min(max((i0_1 + o_7), ivec2(0)), (hs_3 - ivec2(1)));
            vec4 _e55 = half_px_picture(q_27);
            vec4 _e56 = half_px_extra(q_27);
            float bw = (((o_7.x == 1) ? f_18.x : (1.0 - f_18.x)) * ((o_7.y == 1) ? f_18.y : (1.0 - f_18.y)));
            float dz = (abs((_e56.x - lp_1)) / max(lp_1, 1.0));
            float w_18 = (bw * exp((-(dz) * 24.0)));
            vec4 _e85 = acc_5;
            acc_5 = (_e85 + (_e55 * w_18));
            float _e88 = sw;
            sw = (_e88 + w_18);
            float _e90 = best_w;
            if ((w_18 > _e90)) {
                best_w = w_18;
                best_t = _e56.y;
            }
            float _e93 = near_dz;
            if ((dz < _e93)) {
                near_dz = dz;
                near_c = _e55;
                near_t = _e56.y;
            }
        }
    }
    float _e99 = sw;
    if ((_e99 < 0.001)) {
        bool loop_init_37 = true;
        while(true) {
            if (!loop_init_37) {
                int _e136 = k_13;
                k_13 = (_e136 + 1);
            }
            loop_init_37 = false;
            int _e104 = k_13;
            if ((_e104 < 16)) {
            } else {
                break;
            }
            {
                int _e107 = k_13;
                int _e112 = k_13;
                ivec2 q_28 = min(max((i0_1 + ivec2(((_e107 & 3) - 1), ((_e112 >> 2u) - 1))), ivec2(0)), (hs_3 - ivec2(1)));
                vec4 _e125 = half_px_extra(q_28);
                float dz_1 = (abs((_e125.x - lp_1)) / max(lp_1, 1.0));
                float _e132 = near_dz;
                if ((dz_1 < _e132)) {
                    near_dz = dz_1;
                    vec4 _e134 = half_px_picture(q_28);
                    near_c = _e134;
                    near_t = _e125.y;
                }
            }
        }
        vec4 _e139 = near_c;
        float _e140 = near_t;
        return CpOut(_e139, vec4(_e140, 0.0, 0.0, 0.0));
    }
    vec4 _e146 = acc_5;
    float _e147 = sw;
    float _e150 = best_t;
    return CpOut((_e146 / vec4(_e147)), vec4(_e150, 0.0, 0.0, 0.0));
}

void main() {
    StageIn in_2 = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    float _e4 = depth_at(in_2.uv);
    vec3 _e6 = world_offset(in_2.uv, _e4);
    bool _e8 = is_sky(_e4);
    float len_3 = (!(_e8) ? length(_e6) : 1000000000.0);
    CpOut _e14 = cp_up(in_2.position.xy, len_3);
    CpOut _e25 = carpetbomb(in_2, 2u, _e14.c, ((_e14.e.x >= 60000.0) ? 1000000000.0 : _e14.e.x));
    _fs2p_location0 = _e25.c;
    return;
}

