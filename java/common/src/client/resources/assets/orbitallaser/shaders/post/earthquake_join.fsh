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
struct EqCfg {
    uint seed;
    float reach;
    float pace;
    vec2 fdir;
    ivec2 fi;
    int slip_q;
    int heave_q;
    bool rest;
    int rider;
    float rider_k;
    int prev;
    float prev_k;
    vec2 shift;
};
struct EqWhere {
    int plate;
    float edge;
    int kind;
};
struct EqLurch {
    float t;
    float w;
    float d;
    float s;
};
struct EqView {
    float t;
    vec3 rel;
    bool sky;
    vec3 O;
    float day;
};
struct EqdCtx {
    EqCfg c;
    float t;
    int k1_;
    float cum;
    bool rest_one;
    bool hon;
    vec2 hu;
    vec2 hy;
    vec2 wind;
    float cend;
    float amt;
    float clear;
};
struct EqdPl {
    float dy;
    float lift;
    vec2 slid;
    float act;
    float grow;
};
struct EqFallPlate {
    vec3 mo;
    vec4 tl;
};
struct EqeCtx {
    bool on;
    float t;
    vec3 O;
    vec2 fdir;
    vec2 perp;
    vec2 shift;
    uint n;
    uint nb;
    vec2 v;
    vec2 u;
    vec2 y;
    float hmax;
    vec3 ro;
    float fade;
    uint seed;
};
struct EqeHit {
    float t;
    vec3 n;
    vec3 lp;
    float hs;
    float heat;
    uint h;
};
struct EqeSoft {
    vec4 c;
    vec3 e;
    vec3 halo;
    vec3 glow;
};
struct EqHalf {
    vec4 c;
    vec4 e;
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
const float EQ_LEN = 50.0;
const float EQ_CRACK = 0.8;
const float EQ_CRACK_V = 110.0;
const float EQ_CRACK_BY = 5.5;
const float EQ_LIPS = 0.6;
const float EQ_WARP_START = 5.6;
const float EQ_HEAVE = 6.0;
const float EQ_CLIMAX = 18.5;
const float EQ_STILL = 21.0;
const float EQ_REST = 31.0;
const float EQ_WARP_END = 31.0;
const float EQ_BACK_END = 43.0;
const int EQ_PLATES = 21;
const float EQ_CAP = 0.45;
const float EQ_SEG = 0.75;
const float EQ_ROCK = 0.026;
const float EQ_SHUD = 0.14;
const float EQ_OFF_SCALE = 1.0;
const int EQ_K_CLIMAX = 4;
const int EQ_K_HOME = 5;
const float EQ_BUILD_T = 14.0;
const float EQ_BUILD_SHUD = 0.06;
const float EQ_PI = 3.1415927;
const float EQ_UP_E1_ = 0.2125;
const float EQ_UP_E2_ = 0.4625;
const float EQ_UP_E3_ = 0.73125;
const float EQ_DN_E1_ = 0.225;
const float EQ_DN_E2_ = 0.6;
const float EQ_MAGIC = 5151.0;
const uint EQ_T_EV = 17u;
const uint EQ_EV_MAX = 16u;
const uint EQD_FX = 64u;
const uint EQD_STRIDE = 20u;
const uint EQD_STEPS = 16u;
const uint EQD_MAIN_STEPS = 7u;
const float EQD_SIGMA = 0.32;
const bool EQD_STILL_LAND = false;
const vec3 EQD_ALB = vec3(0.5, 0.42, 0.32);
const uint EQD_H = 512u;
const uint EQD_HEAD = 8u;
const uint EQD_HU = 64u;
const uint EQD_HV = 56u;
const float EQD_HALF_V = 250.0;
const uint EQE = 8192u;
const float EQE_DEAD = 28.8;
const uint EQ_WF = 4608u;
const uint EQ_WF_STRIDE = 16u;
const uint EQ_WF_MAX = 64u;
const float EQ_LINE_LEAD = 0.9;
const uint EQ_FP_PORT = 9216u;
const uint EQE_HEAD = 16u;
const uint EQE_VENTS = 64u;
const uint EQE_VENT_W = 6u;
const uint EQE_BOMBS = 64u;
const uint EQE_BOMB_W = 8u;
const uint EQE_CALVE = 9104u;
const uint EQE_CALVES = 4u;
const uint EQE_CALVE_W = 4u;
const float EQE_CALVE_LOW = 0.15;
const float EQE_CALVE_PRE = 0.5;
const float EQE_CALVE_IN = 1.5;
const float EQE_CALVE_UNDER = 2.3;
const float EQE_CALVE_FADE = 0.7;
const float EQE_CALVE_EDGE = 5.0;
const float EQE_ON = 18.9;
const float EQE_V = 60.0;
const float EQE_FULL = 22.0;
const float EQE_SPATTER = 24.0;
const float EQE_LOW = 0.14;
const float EQ_AFTER = 25.5;
const float EQE_SURGE = 0.7;
const float EQE_SURGE_UP = 0.4;
const float EQE_SURGE_HOLD = 1.1;
const float EQE_SURGE_DOWN = 1.9;
const float EQE_DIE = 27.6;
const float EQE_END = 30.5;
const float EQE_G = 45.0;
const float EQE_BOMB_G = 26.0;
const float EQE_SPLAT = 1.2;
const uint EQE_SLOTS = 9u;
const uint EQE_GENS = 4u;
const float EQE_P = 1.1;
const float EQE_Q = 0.75;
const uint EQE_EVALS = 3u;
const float EQE_RISE = 19.0;
const uint EQE_STEPS = 5u;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

float eq_tune = 1.0;

uniform sampler2D _group_0_binding_6_fs;

uniform sampler2D _group_0_binding_7_fs;

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

uint md_len_read() {
    uvec2 d_11 = uvec2(textureSize(_group_0_binding_5_fs, 0).xy);
    uvec4 _e10 = texelFetch(_group_0_binding_5_fs, ivec2(0, (int(d_11.y) - 1)), 0);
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

float depth_at(vec2 uv_2) {
    float _e4 = textureLod(_group_0_binding_1_fs, orbTopDown(uv_2), 0.0).r;
    return _e4;
}

bool is_sky(float depth) {
    return (depth <= 0.0);
}

float linear_depth(float depth_1) {
    float n_2 = _group_0_binding_4_fs.view_params.x;
    float f_10 = _group_0_binding_4_fs.view_params.y;
    return ((n_2 * f_10) / ((depth_1 * (f_10 - n_2)) + n_2));
}

vec3 view_position(vec2 uv_3, float depth_2) {
    vec4 ndc = vec4(((uv_3.x * 2.0) - 1.0), (1.0 - (uv_3.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_26 = (_e16 * ndc);
    return (p_26.xyz / vec3(p_26.w));
}

vec3 world_offset(vec2 uv_4, float depth_3) {
    mat4x4 _e4 = _group_0_binding_4_fs.inverse_view;
    vec3 _e5 = view_position(uv_4, depth_3);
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
    bool local_2 = false;
    bool local_3 = false;
    uint _e2 = md_len();
    if (!((_e2 < 17u))) {
        uint _e10 = md_at((_e2 - 1u));
        local_2 = (_e10 != 1414876741u);
    } else {
        local_2 = true;
    }
    bool _e14 = local_2;
    if (!(_e14)) {
        local_3 = (slot >= TUNE_SLOTS);
    } else {
        local_3 = true;
    }
    bool _e21 = local_3;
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
    int i_27 = int((_e5 + 0.5));
    if ((i_27 <= 0)) {
        return c_3;
    }
    switch(i_27) {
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
    vec2 i_28 = floor(p_2);
    vec2 f_11 = fract(p_2);
    vec2 u_11 = ((f_11 * f_11) * (vec2(3.0) - (2.0 * f_11)));
    float _e10 = hash21_(i_28);
    float _e15 = hash21_((i_28 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_28 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_28 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_11.x), mix(_e20, _e25, u_11.x), u_11.y);
}

float fbm(vec2 p_3) {
    vec2 o_5 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_5);
    vec2 q2_ = ((q1_ * 2.03) + o_5);
    vec2 q3_ = ((q2_ * 2.03) + o_5);
    vec2 q4_ = ((q3_ * 2.03) + o_5);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_29 = floor(p_4);
    vec3 f_12 = fract(p_4);
    vec3 u_12 = ((f_12 * f_12) * (vec3(3.0) - (2.0 * f_12)));
    float _e10 = hash31_(i_29);
    float _e16 = hash31_((i_29 + vec3(1.0, 0.0, 0.0)));
    float a_12 = mix(_e10, _e16, u_12.x);
    float _e24 = hash31_((i_29 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_29 + vec3(1.0, 1.0, 0.0)));
    float b_14 = mix(_e24, _e30, u_12.x);
    float _e38 = hash31_((i_29 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_29 + vec3(1.0, 0.0, 1.0)));
    float c_29 = mix(_e38, _e44, u_12.x);
    float _e52 = hash31_((i_29 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_29 + vec3(1.0, 1.0, 1.0)));
    float d_12 = mix(_e52, _e58, u_12.x);
    return mix(mix(a_12, b_14, u_12.y), mix(c_29, d_12, u_12.y), u_12.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_13 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_6 = ((q_13 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_13);
    float _e22 = vnoise3_(r_6);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_7 = ((x * 747796405u) + 2891336453u);
    uint w_11 = (((s_7 >> ((s_7 >> 28u) + 4u)) ^ s_7) * 277803737u);
    return ((w_11 >> 22u) ^ w_11);
}

float fh21_(vec2 p_6) {
    uvec2 q_14 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_14.y);
    uint _e8 = pcg((q_14.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_15 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_15.z);
    uint _e9 = pcg((q_15.y ^ _e7));
    uint _e11 = pcg((q_15.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_30 = floor(p_8);
    vec2 f_13 = fract(p_8);
    vec2 u_13 = ((f_13 * f_13) * (vec2(3.0) - (2.0 * f_13)));
    float _e10 = fh21_(i_30);
    float _e15 = fh21_((i_30 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_30 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_30 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_13.x), mix(_e22, _e27, u_13.x), u_13.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_31 = floor(p_10);
    vec3 f_14 = fract(p_10);
    vec3 u_14 = ((f_14 * f_14) * (vec3(3.0) - (2.0 * f_14)));
    float _e10 = fh31_(i_31);
    float _e16 = fh31_((i_31 + vec3(1.0, 0.0, 0.0)));
    float a_13 = mix(_e10, _e16, u_14.x);
    float _e24 = fh31_((i_31 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_31 + vec3(1.0, 1.0, 0.0)));
    float b_15 = mix(_e24, _e30, u_14.x);
    float _e38 = fh31_((i_31 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_31 + vec3(1.0, 0.0, 1.0)));
    float c_30 = mix(_e38, _e44, u_14.x);
    float _e52 = fh31_((i_31 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_31 + vec3(1.0, 1.0, 1.0)));
    float d_13 = mix(_e52, _e58, u_14.x);
    return mix(mix(a_13, b_15, u_14.y), mix(c_30, d_13, u_14.y), u_14.z);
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
    float c_31 = cos(_e0);
    float s_8 = sin(_e0);
    return vec4(c_31, s_8, -(s_8), c_31);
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
    float n2_1 = ((_e23 - 0.5) * 2.0);
    float _e36 = vnoise(vec2(((u * 41.0) + (seed * 5.3)), (tq * 2.3)));
    float n3_ = ((_e36 - 0.5) * 2.0);
    return ((((n1_ * amp) + ((n2_1 * amp) * 0.38)) + ((n3_ * amp) * 0.12)) * smoothstep(0.0, 0.1, u));
}

vec3 bolt_line(vec2 p_13, vec2 a_1, vec2 b_1, float seed_1, float tq_1, float wid) {
    vec2 ab = (b_1 - a_1);
    float len_3 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_3));
    vec2 nrm = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_15 = clamp((dot(ap, dir_1) / len_3), 0.0, 1.0);
    float _e23 = bolt_disp(len_3, u_15, seed_1, tq_1);
    float off_2 = (dot(ap, nrm) - _e23);
    float along_1 = (dot(ap, dir_1) - (u_15 * len_3));
    float d_14 = length(vec2(off_2, along_1));
    float w_12 = (wid * (1.0 - (0.75 * u_15)));
    float core_1 = exp(-(pow((d_14 / w_12), 2.0)));
    float g = (1.0 / (1.0 + pow((d_14 / (w_12 * 3.0)), 2.0)));
    return vec3(core_1, (g * g), u_15);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_16 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_15 = length((p_14 - (a_2 + (ab_1 * u_16))));
    float ww = (w * (1.0 - (0.65 * u_16)));
    return vec2(exp(-(pow((d_15 / ww), 2.0))), (1.0 / (1.0 + pow((d_15 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_14 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_16 = ((r * cos(a_14)) - (R * 0.5));
    return (exp(-(pow((d_16 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_16 = (d_2 * 140.0);
    vec3 f_15 = (fract(q_16) - vec3(0.5));
    float _e11 = fh31_((floor(q_16) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_15, f_15)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_3 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze_3);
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
    vec3 c_32 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_32, _e14, (sky_env * 0.94));
    }
    return c_32;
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
    float c_33 = cos(ang_1);
    float s_9 = sin(ang_1);
    return (((v_4 * c_33) + (cross(a_3, v_4) * s_9)) + ((a_3 * dot(a_3, v_4)) * (1.0 - c_33)));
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
    bool local_4 = false;
    bool local_5 = false;
    float sk = sqrt(k);
    vec3 ro_1 = -(c_9);
    vec3 ro_s = (((ro_1 - (u_4 * dot(u_4, ro_1))) * sk) + ((u_4 * dot(u_4, ro_1)) / vec3(k)));
    vec3 rd_s = (((rd - (u_4 * dot(u_4, rd))) * sk) + ((u_4 * dot(u_4, rd)) / vec3(k)));
    vec3 _e30 = rot_axis(ro_s, ax, -(ang_2));
    vec3 ro_l = (_e30 / vec3(hs));
    vec3 _e34 = rot_axis(rd_s, ax, -(ang_2));
    vec3 rd_l = (_e34 / vec3(hs));
    vec3 inv_2 = (vec3(1.0) / mix(rd_l, vec3(1e-6), lessThan(abs(rd_l), vec3(1e-6))));
    vec3 ta_2 = ((vec3(-1.0) - ro_l) * inv_2);
    vec3 tb_1 = ((vec3(1.0) - ro_l) * inv_2);
    vec3 tlo = min(ta_2, tb_1);
    vec3 thi = max(ta_2, tb_1);
    float tn = max(max(tlo.x, tlo.y), tlo.z);
    float tf = min(min(thi.x, thi.y), thi.z);
    if (!((tf < tn))) {
        local_4 = (tn < 0.0);
    } else {
        local_4 = true;
    }
    bool _e74 = local_4;
    if (!(_e74)) {
        local_5 = (length(((rd * tn) - H)) < rs_1);
    } else {
        local_5 = true;
    }
    bool _e83 = local_5;
    if (_e83) {
        return vec4(-1.0);
    }
    return vec4(tn, (ro_l + (rd_l * tn)));
}

vec3 bh_chunk_n(vec3 lp, vec3 u_5, float k_1, vec3 ax_1, float ang_3) {
    vec3 nl = vec3(0.0);
    bool local_6 = false;
    vec3 al = abs(lp);
    nl = vec3(0.0, sign(lp.y), 0.0);
    if ((al.x >= al.y)) {
        local_6 = (al.x >= al.z);
    } else {
        local_6 = false;
    }
    bool _e21 = local_6;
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
    bool local_7 = false;
    float stretch = 0.0;
    bool local_8 = false;
    bool local_9 = false;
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
    float u_17 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_17);
    float th = (_e31 - (((3.0 + (3.0 * _e37)) * u_17) * u_17));
    float lift = smoothstep(0.0, 0.45, u_17);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th), 0.0, sin(th)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_17));
    vec3 dp = (H_1 + (((E1_ * cos(th)) + (E2_ * sin(th))) * _e89));
    c_10 = (mix(gp, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_10);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_17, lag_2);
    if (!(!(flung))) {
        local_7 = (ub < u_f);
    } else {
        local_7 = true;
    }
    bool _e171 = local_7;
    stretch = (_e171 ? -(_e163) : 1.0);
    if (flung) {
        local_8 = (ub > u_f);
    } else {
        local_8 = false;
    }
    bool _e179 = local_8;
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
    pc.tide = vec4(_e32, l0_2, u_17, lag_2);
    pc.r = _e89;
    if (flung) {
        local_9 = (ub > u_f);
    } else {
        local_9 = false;
    }
    bool _e253 = local_9;
    pc.glow = ((_e253 ? 0.0 : smoothstep((rsn * 4.0), (rsn * 1.2), _e89)) * float((ft <= BH_END)));
    float _e261 = alive;
    pc.alive = _e261;
    Piece _e262 = pc;
    return _e262;
}

vec3 debris_tex(int kind, vec2 px, bool top, float side_y, float seed_8) {
    bool local_10 = false;
    float _e12 = fh21_((px + vec2((seed_8 * 3.1), (float(kind) * 17.0))));
    float _e18 = fh21_(((px * 1.7) + vec2(5.0, seed_8)));
    switch(kind) {
        case 0: {
            if (!(top)) {
                local_10 = (side_y > 0.8);
            } else {
                local_10 = true;
            }
            bool _e25 = local_10;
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
    bool local_11 = false;
    bool local_12 = false;
    vec3 pp = vec3(0.0);
    vec3 v_5 = vec3(0.0);
    float travel = 0.0;
    float trans = 1.0;
    vec3 acc = vec3(0.0);
    bool captured = false;
    bool hit = false;
    float rmin = 1000000000.0;
    int i_4 = 0;
    bool local_13 = false;
    bool local_14 = false;
    bool local_15 = false;
    bool local_16 = false;
    vec3 bent = vec3(0.0);
    vec3 far = vec3(0.0);
    bool local_17 = false;
    bool local_18 = false;
    bool local_19 = false;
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
    float b_16 = length((H_2 - (rd_1 * tc_1)));
    float t0_1 = max((tc_1 - infl), 0.0);
    if ((b_16 < infl)) {
        local_11 = ((tc_1 + infl) > 0.0);
    } else {
        local_11 = false;
    }
    bool _e54 = local_11;
    if (_e54) {
        local_12 = (scene_len > t0_1);
    } else {
        local_12 = false;
    }
    bool _e59 = local_12;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_1) - H_2) / vec3(rs_l));
        v_5 = rd_1;
        travel = t0_1;
        vec3 _e69 = pp;
        vec3 _e70 = v_5;
        vec3 hv_1 = cross(_e69, _e70);
        float h2_ = dot(hv_1, hv_1);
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
                float r_7 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_7);
                if ((r_7 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_7 > 12.5)) {
                    vec3 _e100 = pp;
                    vec3 _e101 = v_5;
                    local_13 = (dot(_e100, _e101) > 0.0);
                } else {
                    local_13 = false;
                }
                bool _e106 = local_13;
                if (_e106) {
                    break;
                }
                float dt_1 = clamp(((r_7 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_ = (r_7 * r_7);
                vec3 _e116 = v_5;
                vec3 _e119 = pp;
                v_5 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_7))) * dt_1)));
                vec3 _e128 = pp;
                vec3 _e129 = v_5;
                pp = (_e128 + (_e129 * dt_1));
                float _e132 = travel;
                travel = (_e132 + (dt_1 * rs_l));
                if (!(sky)) {
                    float _e138 = travel;
                    local_14 = (_e138 > scene_len);
                } else {
                    local_14 = false;
                }
                bool _e141 = local_14;
                if (_e141) {
                    hit = true;
                    break;
                }
                float s0_1 = dot(prev, n_1);
                vec3 _e144 = pp;
                float s1_ = dot(_e144, n_1);
                if ((disk_env > 0.001)) {
                    local_15 = ((s0_1 * s1_) < 0.0);
                } else {
                    local_15 = false;
                }
                bool _e154 = local_15;
                if (_e154) {
                    vec3 _e155 = pp;
                    vec3 x_27 = mix(prev, _e155, (s0_1 / (s0_1 - s1_)));
                    float dr = length(x_27);
                    if ((dr > 2.34)) {
                        local_16 = (dr < DISK_OUT);
                    } else {
                        local_16 = false;
                    }
                    bool _e167 = local_16;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_27, e1_), dot(x_27, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_17 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_17 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens_1 = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge_1 = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_27));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_5;
                        float g_1 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_1) * 0.95) * hot);
                        float a_d = (clamp(((dens_1 * edge_1) * 1.1), 0.0, 1.0) * disk_env);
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
        float w_13 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_5;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_13));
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
            vec2 uvb = mix(uv2_, _e311.xy, w_13);
            if ((_e311.z > 0.0)) {
                local_17 = all(greaterThan(uvb, vec2(0.001)));
            } else {
                local_17 = false;
            }
            bool _e324 = local_17;
            if (_e324) {
                local_18 = all(lessThan(uvb, vec2(0.999)));
            } else {
                local_18 = false;
            }
            bool on = local_18;
            if (!(on)) {
                local_19 = (w_13 < 0.01);
            } else {
                local_19 = true;
            }
            bool _e339 = local_19;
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
        vec3 _e381 = v_5;
        L.v = _e381;
        L.w = w_13;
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

vec3 grad3_(vec3 i_5) {
    uvec3 _e3 = pcg3d(uvec3(ivec3(i_5)));
    return ((vec3(_e3) * 4.656613e-10) - vec3(1.0));
}

float gnoise3_(vec3 p_15) {
    vec3 i_32 = floor(p_15);
    vec3 f_16 = (p_15 - i_32);
    vec3 u_18 = (((f_16 * f_16) * f_16) * ((f_16 * ((f_16 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_32);
    float n000_ = dot(_e15, f_16);
    vec3 _e22 = grad3_((i_32 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_16 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_32 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_16 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_32 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_16 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_32 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_16 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_32 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_16 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_32 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_16 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_32 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_16 - vec3(1.0, 1.0, 1.0)));
    float x0_ = mix(mix(n000_, n100_, u_18.x), mix(n010_, n110_, u_18.x), u_18.y);
    float x1_ = mix(mix(n001_, n101_, u_18.x), mix(n011_, n111_, u_18.x), u_18.y);
    return ((mix(x0_, x1_, u_18.z) * 0.75) + 0.5);
}

float gfbm3_(vec3 p_16, int octaves) {
    vec3 q = vec3(0.0);
    float a_4 = 0.5;
    float s = 0.0;
    float w_2 = 0.0;
    int o = 0;
    mat3x3 m_4 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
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
            q = (((m_4 * _e35) * 2.03) + vec3(1.7, 9.2, 5.3));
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
    vec2 i_33 = floor(p_17);
    vec2 f_17 = (p_17 - i_33);
    vec2 u_19 = (((f_17 * f_17) * f_17) * ((f_17 * ((f_17 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_33);
    float a_15 = dot(_e15, f_17);
    vec2 _e21 = grad2_((i_33 + vec2(1.0, 0.0)));
    float b_17 = dot(_e21, (f_17 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_33 + vec2(0.0, 1.0)));
    float c_34 = dot(_e31, (f_17 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_33 + vec2(1.0, 1.0)));
    float d_17 = dot(_e41, (f_17 - vec2(1.0, 1.0)));
    return ((mix(mix(a_15, b_17, u_19.x), mix(c_34, d_17, u_19.x), u_19.y) * 0.9) + 0.5);
}

float gfbm2_(vec2 p_18) {
    mat2x2 m_5 = mat2x2(vec2(0.8, 0.6), vec2(-0.6, 0.8));
    vec2 q1_1 = (((m_5 * p_18) * 2.03) + vec2(1.7, 9.2));
    vec2 q2_1 = (((m_5 * q1_1) * 2.01) + vec2(5.3, 2.8));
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
    uint i_34 = uint(fi_4);
    uint s_11 = uint(seed_11);
    float _e5 = mh(i_34, s_11, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_34, s_11, 6u);
        uint c_35 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_35, s_11, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_35, s_11, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_34, s_11, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_34, s_11, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_35, s_11, 3u);
        float _e54 = mh(i_34, s_11, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_34, s_11, 1u);
    float a_16 = (_e60 * TAU);
    float _e65 = mh(i_34, s_11, 2u);
    float r_8 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_34, s_11, 3u);
    return vec3((cos(a_16) * r_8), (sin(a_16) * r_8), (2.5 + (9.5 * _e75)));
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
    float t_16 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_16) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_16) - (a_5 + (ab_2 * _e37)))), t_16, _e42);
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
    bool up_1 = (mode == 4);
    float td = (t_2 - MS_LEAVE);
    if ((td > 0.0)) {
        float u_20 = (td / MS_OUT);
        float lead = (((MS_FAR * u_20) * u_20) * u_20);
        float lag_3 = (MS_FAR * pow(u_20, 4.5));
        if (up_1) {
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
    float ta_3 = max((t_2 - MS_ARRIVE), 0.0);
    far_1 = (MS_COAST * exp((-(ta_3) / 1.3)));
    if ((style_1 == 2)) {
        float s_13 = (1.0 + (70.0 * exp((-(ta_3) * 13.0))));
        if (up_1) {
            f.sy = s_13;
        } else {
            f.sx = s_13;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_13 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_21 = clamp((ta_3 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_21), 4.0)));
            float s_14 = max((1.0 - pow((1.0 - u_21), 2.2)), 0.002);
            f.sx = s_14;
            f.sz = s_14;
            f.sy = s_14;
        } else {
            float _e99 = far_1;
            far_1 = (_e99 + (MS_FAR * pow((1.0 - clamp((ta_3 / MS_SNAP), 0.0, 1.0)), 5.0)));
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
    bool local_20 = false;
    if ((t_3 >= MS_ARRIVE)) {
        local_20 = (t_3 < 23.3);
    } else {
        local_20 = false;
    }
    bool _e8 = local_20;
    return _e8;
}

vec2 ms_local(MsFrame f_1, vec2 p_19) {
    vec2 r_9 = (p_19 - f_1.c);
    return vec2(((((dot(r_9, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_9, f_1.sd) / f_1.sz));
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
    vec2 a_17 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_17.x - MS_HL) + inset), (((a_17.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_17.x + a_17.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_17.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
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
            float m_6 = (0.5 * (_e44 + _e45));
            vec2 _e53 = ms_local(f_3, (cam_1.xz + (rd_3.xz * m_6)));
            float _e54 = ms_hangar(_e53);
            float _e55 = ms_eye(_e53);
            if ((((which == 0) ? _e55 : _e54) < 0.0)) {
                a_6 = m_6;
            } else {
                b_4 = m_6;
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
    bool local_21 = false;
    int k_5 = 0;
    bool local_22 = false;
    bool local_23 = false;
    bool local_24 = false;
    float a_7 = 0.0;
    float b_5 = 0.0;
    int i_9 = 0;
    hit_2.t = 1000000000.0;
    hit_2.q = vec2(0.0);
    hit_2.h = 0.0;
    hit_2.kind = -1;
    if (!((rd_4.y < 0.001))) {
        local_21 = (cam_2.y > f_4.y0_);
    } else {
        local_21 = true;
    }
    bool _e23 = local_21;
    if (_e23) {
        MsHit _e24 = hit_2;
        return _e24;
    }
    vec2 pa = (cam_2.xz + (rd_4.xz * ((f_4.y0_ - cam_2.y) / rd_4.y)));
    vec2 pb = (cam_2.xz + (rd_4.xz * (((f_4.y0_ + (MS_TOP * f_4.sy)) - cam_2.y) / rd_4.y)));
    vec2 ab_3 = (pb - pa);
    vec2 _e50 = ms_world(f_4, vec2(0.0));
    float u_22 = clamp((dot((_e50 - pa), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa + (ab_3 * u_22)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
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
                local_22 = (_e106 < 0.0);
            } else {
                local_22 = false;
            }
            bool _e110 = local_22;
            if (_e110) {
                float _e114 = ms_outline(_e100, 40.0);
                local_23 = (_e114 < 0.0);
            } else {
                local_23 = false;
            }
            bool _e118 = local_23;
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
                    local_24 = (_e131 < 0.0);
                } else {
                    local_24 = false;
                }
                bool _e135 = local_24;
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
                        float m_7 = (0.5 * (_e163 + _e164));
                        vec2 _e172 = ms_local(f_4, (cam_2.xz + (rd_4.xz * m_7)));
                        int _e173 = k_5;
                        float _e174 = ms_tier(_e172, _e173);
                        if ((_e174 < 0.0)) {
                            b_5 = m_7;
                        } else {
                            a_7 = m_7;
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
    vec2 c_36 = floor((q_6 / size));
    vec2 fr = (q_6 - (c_36 * size));
    float e_2 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_2)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_36 * vec2(1.0, 1.7)) + (size * 0.37)));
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
    bool local_25 = false;
    bool local_26 = false;
    float tone = 1.0;
    float rough = 0.35;
    vec3 nl_1 = vec3(0.0, -1.0, 0.0);
    vec3 emit = vec3(0.0);
    bool local_27 = false;
    bool local_28 = false;
    bool local_29 = false;
    bool local_30 = false;
    bool local_31 = false;
    bool local_32 = false;
    bool local_33 = false;
    float s_2 = 0.0;
    bool local_34 = false;
    vec2 n2_ = vec2(0.0);
    bool local_35 = false;
    bool local_36 = false;
    bool local_37 = false;
    bool local_38 = false;
    vec3 c_11 = vec3(0.0);
    vec2 q_18 = h.q;
    float _e20 = _group_0_binding_4_fs.projection[1][1];
    float _e24 = _group_0_binding_4_fs.resolution.y;
    float pix = (2.0 / (_e20 * _e24));
    if (!((h.kind == 3))) {
        local_25 = (h.kind == 5);
    } else {
        local_25 = true;
    }
    bool _e38 = local_25;
    if (!(_e38)) {
        local_26 = (h.kind == 7);
    } else {
        local_26 = true;
    }
    bool wall = local_26;
    float fp_2 = ((h.t * pix) / (wall ? 0.6 : max(rd_5.y, 0.12)));
    vec3 X = (rd_5 * h.t);
    vec3 green = vec3(0.12, 1.5, 0.3);
    float _e78 = fh21_((floor((q_18 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_18.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_18.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_2 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_18, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_18 / _e123.zw))), 9)));
        vec3 hv_2 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_2.x - 0.5) * 0.45), -1.0, ((hv_2.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_2.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_18 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_18 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_18.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_18.x * 0.015), (q_18.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_18 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_18 / _e123.zw))))) {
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
                local_27 = (_e123.y < 0.7);
            } else {
                local_27 = false;
            }
            bool _e312 = local_27;
            if (_e312) {
                float _e313 = tone;
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_18.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_18.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_18.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_28 = (abs(q_18.y) > 70.0);
        } else {
            local_28 = false;
        }
        bool _e379 = local_28;
        if (_e379) {
            float lz = ((abs(q_18.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_18 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_29 = (abs(q_18.x) < 440.0);
            } else {
                local_29 = false;
            }
            bool _e443 = local_29;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_18.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_18.x > 310.0)) {
            local_30 = (h.kind > 0);
        } else {
            local_30 = false;
        }
        bool _e481 = local_30;
        if (_e481) {
            vec2 sc_1 = floor((q_18 / vec2(16.0)));
            float _e490 = fh21_((sc_1 + vec2(5.0, 83.0)));
            vec2 dv = (q_18 - ((sc_1 + vec2(0.5)) * 16.0));
            float dd = length(dv);
            if ((_e490 > 0.45)) {
                local_31 = (dd < 5.0);
            } else {
                local_31 = false;
            }
            bool _e505 = local_31;
            if (_e505) {
                nl_1 = normalize(vec3((dv.x / 5.0), -(sqrt(max((1.0 - ((dd * dd) / 25.0)), 0.05))), (dv.y / 5.0)));
                tone = 1.3;
                rough = 0.1;
                vec3 _e525 = emit;
                float _e531 = ms_line(dd, 0.6, fp_2);
                emit = (_e525 + (((vec3(0.4, 2.6, 0.5) * _e531) * step(0.75, _e490)) * step(0.6, fract(((time_1 * 0.7) + (_e490 * 9.0))))));
            } else {
                if ((_e490 > 0.3)) {
                    local_32 = (dd < 6.0);
                } else {
                    local_32 = false;
                }
                bool _e553 = local_32;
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
        float _e579 = ms_tier(q_18, h.kind);
        float edge_2 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_18);
            local_33 = (_e592 < 2.0);
        } else {
            local_33 = false;
        }
        bool _e596 = local_33;
        float bevel = ((1.0 - smoothstep(0.0, (2.5 + fp_2), edge_2)) * (_e596 ? 0.0 : 1.0));
        float _e601 = tone;
        tone = (_e601 + (1.2 * bevel));
        float _e605 = rough;
        rough = mix(_e605, 0.1, bevel);
        float _e620 = ms_line((abs((fract(((q_18.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_18.x / 120.0) + 0.5)), (floor((q_18.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_18.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_18, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_2));
        if ((h.kind > 0)) {
            float row = floor((q_18.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_18.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_18.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_34 = (_e698 > 0.72);
            } else {
                local_34 = false;
            }
            bool _e706 = local_34;
            if (_e706) {
                float d_18 = length((q_18 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_18, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_18.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_19 = length((q_18 - vec2(lx, (sign(q_18.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_18.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_19, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_4 = (q_18 - vec2(70.0, 0.0));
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
                vec2 hq = (q_18 - vec2(-290.0, 0.0));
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
                    int k_27 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_18 + vec2(1.0, 0.0)), k_27);
                    float _e1017 = ms_tier((q_18 - vec2(1.0, 0.0)), k_27);
                    float _e1023 = ms_tier((q_18 + vec2(0.0, 1.0)), k_27);
                    float _e1028 = ms_tier((q_18 - vec2(0.0, 1.0)), k_27);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_18);
                    } else {
                        vec2 hq_1 = (q_18 - vec2(-290.0, 0.0));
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
                float u_23 = ((h.kind == 5) ? (atan(q_18.y, (q_18.x - MS_EM_X)) * MS_EYE_R) : dot(q_18, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_2 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_2));
                float _e1125 = fh21_(vec2(floor((u_23 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_23 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc_1 = vec2(floor((u_23 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc_1 + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_23 / 3.5)) - 0.5)), 0.3));
                vec3 _e1173 = emit;
                emit = (_e1173 + (((((vec3(0.45, 1.5, 0.5) * win) * clamp((1.6 - (fp_2 / 2.5)), 0.0, 1.0)) * boost) * on_1) * ((h.kind == 7) ? 2.0 : 1.0)));
                vec3 _e1195 = emit;
                float _e1200 = ms_line((MS_TOP - h.h), 0.8, fp_2);
                emit = (_e1195 + (((green * _e1200) * glow_2) * ((h.kind == 3) ? 1.0 : 0.0)));
                if ((h.kind == 3)) {
                    float _e1217 = n2_.x;
                    local_35 = (_e1217 > 0.8);
                } else {
                    local_35 = false;
                }
                bool _e1221 = local_35;
                if (_e1221) {
                    local_36 = (q_18.x > 556.0);
                } else {
                    local_36 = false;
                }
                bool _e1228 = local_36;
                if (_e1228) {
                    float rib = (abs((fract((q_18.y / 14.0)) - 0.5)) * 14.0);
                    float _e1238 = tone;
                    tone = (_e1238 * mix(1.0, (0.5 + (0.6 * smoothstep(1.0, 3.0, rib))), clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0)));
                    vec3 _e1254 = emit;
                    float _e1260 = ms_line(abs((h.h - 75.0)), 1.2, fp_2);
                    emit = (_e1254 + (((green * _e1260) * (0.4 + glow_2)) * 1.5));
                }
                if ((h.kind == 3)) {
                    float _e1274 = n2_.x;
                    local_37 = (_e1274 < -0.8);
                } else {
                    local_37 = false;
                }
                bool _e1278 = local_37;
                if (_e1278) {
                    bool big = (h.h > MS_TIER_C);
                    float pitch = (big ? 90.0 : 50.0);
                    float r_10 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_18.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_20 = length(vec2((q_18.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_38 = (d_20 < (r_10 * 1.3));
                    } else {
                        local_38 = false;
                    }
                    bool _e1314 = local_38;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_20, r_10)));
                        float _e1323 = ms_line((d_20 - r_10), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_10 * 0.2), r_10, d_20)) * 1.2));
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
    vec3 n_3 = normalize((((vec3(f_5.ax.x, 0.0, f_5.ax.y) * _e1357) + vec3(0.0, _e1360, 0.0)) + (vec3(f_5.sd.x, 0.0, f_5.sd.y) * _e1372)));
    vec3 r_11 = reflect(rd_5, n_3);
    float cosv = max(dot(-(rd_5), n_3), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_11, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env_2 = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_11, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_3, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env_2 * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_3, sun_1), 0.0)));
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

vec2 ms_air(vec2 uv_5, vec3 cam_3, vec3 p0_, bool sky0_, float stir, float tr, float wake_1, MsFrame base_1, MsFrame f_6, float time_2, float seed_16, float k_6) {
    vec2 off = vec2(0.0);
    bool local_39 = false;
    bool local_40 = false;
    bool local_41 = false;
    bool local_42 = false;
    bool local_43 = false;
    bool local_44 = false;
    bool local_45 = false;
    bool local_46 = false;
    bool local_47 = false;
    if ((stir > 0.001)) {
        local_39 = !(sky0_);
    } else {
        local_39 = false;
    }
    bool _e21 = local_39;
    if (_e21) {
        local_40 = (abs(((p0_.y - CLOUD_Y) - 2.0)) < 6.0);
    } else {
        local_40 = false;
    }
    bool _e33 = local_40;
    if (_e33) {
        float _e41 = gnoise2_(((p0_.xz * 0.012) + vec2((time_2 * 0.35), seed_16)));
        float _e50 = gnoise2_(((p0_.xz * 0.012) + vec2(7.0, (time_2 * 0.3))));
        vec2 sw_1 = (vec2(_e41, _e50) - vec2(0.5));
        vec2 _e55 = off;
        off = (_e55 + ((((sw_1 * 0.014) * stir) * stir) * k_6));
    }
    vec3 _e63 = world_offset(uv_5, RAY_DEPTH);
    vec3 rd0_ = normalize(_e63);
    if ((tr > 0.0)) {
        local_41 = (tr < 6.0);
    } else {
        local_41 = false;
    }
    bool _e72 = local_41;
    if (_e72) {
        local_42 = (abs(rd0_.y) > 0.001);
    } else {
        local_42 = false;
    }
    bool _e80 = local_42;
    if (_e80) {
        float t_cl = ((CLOUD_Y - cam_3.y) / rd0_.y);
        if ((t_cl > 0.0)) {
            if (!(sky0_)) {
                local_44 = (t_cl < (length((p0_ - cam_3)) + 40.0));
            } else {
                local_44 = true;
            }
            bool _e99 = local_44;
            local_43 = _e99;
        } else {
            local_43 = false;
        }
        bool _e101 = local_43;
        if (_e101) {
            float rr = length(((cam_3.xz + (rd0_.xz * t_cl)) - base_1.c));
            float ripple = (exp(-(pow(((rr - (tr * 650.0)) / (40.0 + (tr * 15.0))), 2.0))) * exp((-(tr) * 0.8)));
            vec3 _e133 = project_rel((vec3(base_1.c.x, CLOUD_Y, base_1.c.y) - cam_3));
            vec2 rdir = (uv_5 - _e133.xy);
            vec2 _e136 = off;
            off = (_e136 + (((((rdir / vec2(max(length(rdir), 0.0001))) * ripple) * 0.012) * _e133.z) * k_6));
        }
    }
    if ((wake_1 > 0.0)) {
        local_45 = (wake_1 < 1.2);
    } else {
        local_45 = false;
    }
    bool _e156 = local_45;
    if (_e156) {
        local_46 = (rd0_.y > 0.001);
    } else {
        local_46 = false;
    }
    bool _e163 = local_46;
    if (_e163) {
        local_47 = (cam_3.y < base_1.y0_);
    } else {
        local_47 = false;
    }
    bool _e170 = local_47;
    if (_e170) {
        vec2 _e182 = ms_local(f_6, (cam_3.xz + (rd0_.xz * (((base_1.y0_ + 20.0) - cam_3.y) / rd0_.y))));
        float _e184 = ms_tier(_e182, 2);
        float m_8 = (exp(-(pow((_e184 / 18.0), 2.0))) * (1.0 - (wake_1 / 1.2)));
        if ((m_8 > 0.01)) {
            float _e207 = gnoise2_(((uv_5 * vec2(120.0, 60.0)) + vec2(0.0, (time_2 * 6.0))));
            float _e217 = gnoise2_(((uv_5 * vec2(120.0, 60.0)) + vec2(17.0, (time_2 * 5.0))));
            vec2 hw = (vec2(_e207, _e217) - vec2(0.5));
            vec2 _e222 = off;
            off = (_e222 + (((hw * 0.006) * m_8) * k_6));
        }
    }
    vec2 _e228 = off;
    return _e228;
}

vec3 ms_arrival_fx(MsFrame f_7, MsFrame base_2, vec3 cam_4, vec3 rd_6, bool sky_1, float scene_len_1, float ta, int mode_1, int style_2, bool blurring, bool present, float k_7) {
    vec3 add = vec3(0.0);
    bool local_48 = false;
    bool local_49 = false;
    bool local_50 = false;
    bool local_51 = false;
    bool local_52 = false;
    bool local_53 = false;
    bool local_54 = false;
    bool local_55 = false;
    int j = 0;
    bool local_56 = false;
    if ((style_2 == 1)) {
        local_48 = (ta >= 0.0);
    } else {
        local_48 = false;
    }
    bool _e22 = local_48;
    if (_e22) {
        local_49 = (ta < MS_IN);
    } else {
        local_49 = false;
    }
    bool _e28 = local_49;
    if (_e28) {
        vec2 _e31 = ms_world(f_7, vec2(0.0));
        vec2 _e40 = ms_world(f_7, vec2(0.0));
        vec3 pc_1 = (vec3(_e31.x, (f_7.y0_ + (40.0 * f_7.sy)), _e40.y) - cam_4);
        float tp = dot(pc_1, rd_6);
        if ((tp > 0.0)) {
            if (!(sky_1)) {
                local_51 = (tp < scene_len_1);
            } else {
                local_51 = true;
            }
            bool _e54 = local_51;
            local_50 = _e54;
        } else {
            local_50 = false;
        }
        bool _e56 = local_50;
        if (_e56) {
            float ang_4 = (length((pc_1 - (rd_6 * tp))) / tp);
            float born = pow((1.0 - f_7.sx), 1.5);
            vec3 _e66 = add;
            add = (_e66 + ((((vec3(4.0, 6.0, 4.0) * exp(-(pow((ang_4 / 0.0025), 2.0)))) + ((vec3(0.4, 1.6, 0.5) * exp((-(ang_4) / 0.012))) * 0.5)) * born) * k_7));
        }
    }
    if ((style_2 == 2)) {
        local_52 = (ta > -0.3);
    } else {
        local_52 = false;
    }
    bool _e100 = local_52;
    if (_e100) {
        local_53 = (ta < 0.06);
    } else {
        local_53 = false;
    }
    bool _e106 = local_53;
    if (_e106) {
        bool up_2 = (mode_1 == 4);
        float head = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_2 ? 0.0 : head), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_2 ? 0.0 : (head - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_2 ? ((MS_TOP - head) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_2 ? 30000.0 : 0.0)), _e130.y) - cam_4));
        float w_14 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_54 = (_e151.y > scene_len_1);
        } else {
            local_54 = false;
        }
        bool _e163 = local_54;
        float vis = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_14), 2.0)))) * (3.0 / w_14)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis) * k_7));
    }
    if (blurring) {
        local_55 = present;
    } else {
        local_55 = false;
    }
    bool _e200 = local_55;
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
                float w_15 = max((16.0 + (30.0 * _e236.z)), (_e236.y * 0.0015));
                if (!(sky_1)) {
                    local_56 = (_e236.y > scene_len_1);
                } else {
                    local_56 = false;
                }
                bool _e252 = local_56;
                float vis_1 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_15), 2.0)))) * (16.0 / w_15)) * (1.0 - _e236.z)) * 0.8) * vis_1) * k_7));
            }
        }
    }
    vec3 _e283 = add;
    vec3 _e284 = ship_tint(_e283);
    return _e284;
}

vec3 ms_charge_fx(MsFrame f_8, vec3 cam_5, vec3 rdb, vec3 focus_1, bool sky_2, float scene_len_2, float ship_t, float conv_env, float core_env, bool present_1, float time_3, float k_8) {
    vec3 add_1 = vec3(0.0);
    bool local_57 = false;
    int i_10 = 0;
    bool local_58 = false;
    bool local_59 = false;
    bool local_60 = false;
    bool local_61 = false;
    if ((conv_env > 0.001)) {
        local_57 = present_1;
    } else {
        local_57 = false;
    }
    bool _e20 = local_57;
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
                float a_18 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_18) * 30.0)), (sin(a_18) * 30.0)));
                vec3 e3_ = (vec3(_e40.x, (f_8.y0_ + MS_EYE_UP), _e40.y) - cam_5);
                vec3 _e48 = ray_seg(rdb, e3_, focus_1);
                float w_16 = max((1.2 + (0.8 * core_env)), (_e48.y * 0.0012));
                if (!(sky_2)) {
                    local_58 = (_e48.y > scene_len_2);
                } else {
                    local_58 = false;
                }
                bool _e63 = local_58;
                if (!(_e63)) {
                    local_59 = (_e48.y > (ship_t + 1.0));
                } else {
                    local_59 = true;
                }
                bool _e72 = local_59;
                float vis_2 = (_e72 ? 0.0 : 1.0);
                int _e78 = i_10;
                float flick_1 = (0.8 + (0.2 * sin(((time_3 * 40.0) + (float(_e78) * 2.1)))));
                vec3 _e88 = add_1;
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_16 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_16 * 2.5)), 2.0))))) * (1.2 / w_16)) * conv_env) * flick_1) * vis_2) * k_8));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_2 = dot(focus_1, rdb);
        if ((tc_2 > 0.0)) {
            float dc = length((focus_1 - (rdb * tc_2)));
            float R_5 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
            if (!(sky_2)) {
                local_60 = (tc_2 > scene_len_2);
            } else {
                local_60 = false;
            }
            bool _e152 = local_60;
            if (!(_e152)) {
                local_61 = (tc_2 > (ship_t + 2.0));
            } else {
                local_61 = true;
            }
            bool _e160 = local_61;
            float vis_3 = (_e160 ? 0.2 : 1.0);
            vec3 _e164 = add_1;
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_5), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_5))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_5 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

uint eq_hash(uint x_8) {
    uint h_1 = 0u;
    h_1 = x_8;
    uint _e2 = h_1;
    uint _e3 = h_1;
    h_1 = (_e2 ^ (_e3 >> 16u));
    uint _e7 = h_1;
    h_1 = (_e7 * 2146121005u);
    uint _e10 = h_1;
    uint _e11 = h_1;
    h_1 = (_e10 ^ (_e11 >> 15u));
    uint _e15 = h_1;
    h_1 = (_e15 * 2221713035u);
    uint _e18 = h_1;
    uint _e19 = h_1;
    h_1 = (_e18 ^ (_e19 >> 16u));
    uint _e23 = h_1;
    return _e23;
}

uint eq_h(uint seed_17, uint a_8, uint b_6) {
    uint _e6 = eq_hash(((seed_17 * 2654435761u) + a_8));
    uint _e12 = eq_hash((_e6 ^ ((b_6 * 2246822519u) + 374761393u)));
    return _e12;
}

float eq_u(uint h_2) {
    return (float((h_2 >> 8u)) / 16777216.0);
}

float eq_lat(uint seed_18, ivec2 i_11, uint k_9) {
    uint _e18 = eq_hash((((uint(i_11.x) * 2376512323u) ^ (uint(i_11.y) * 3625334849u)) ^ ((seed_18 * 2654435761u) + (k_9 * 2246822519u))));
    float _e19 = eq_u(_e18);
    return _e19;
}

float eq_vn(uint seed_19, vec2 p_20, uint k_10) {
    vec2 fl_1 = floor(p_20);
    ivec2 i_35 = ivec2(fl_1);
    vec2 f_18 = (p_20 - fl_1);
    vec2 u_24 = ((f_18 * f_18) * (vec2(3.0) - (2.0 * f_18)));
    float _e13 = eq_lat(seed_19, i_35, k_10);
    float _e18 = eq_lat(seed_19, (i_35 + ivec2(1, 0)), k_10);
    float _e23 = eq_lat(seed_19, (i_35 + ivec2(0, 1)), k_10);
    float _e28 = eq_lat(seed_19, (i_35 + ivec2(1, 1)), k_10);
    return mix(mix(_e13, _e18, u_24.x), mix(_e23, _e28, u_24.x), u_24.y);
}

vec2 eq_bent(EqCfg c_12, vec2 p_21) {
    vec2 a_19 = (p_21 * 0.011111111);
    vec2 b_18 = (p_21 * 0.045454547);
    float _e8 = eq_vn(c_12.seed, a_19, 1u);
    float _e11 = eq_vn(c_12.seed, a_19, 2u);
    vec2 n1_1 = (vec2(_e8, _e11) - vec2(0.5));
    float _e18 = eq_vn(c_12.seed, b_18, 3u);
    float _e21 = eq_vn(c_12.seed, b_18, 4u);
    vec2 n2_2 = (vec2(_e18, _e21) - vec2(0.5));
    return ((p_21 + (n1_1 * 14.0)) + (n2_2 * 4.0));
}

vec2 eq_uv(EqCfg c_13, vec2 q_7) {
    return (vec2(dot(q_7, c_13.fdir), dot(q_7, vec2(-(c_13.fdir.y), c_13.fdir.x))) - c_13.shift);
}

float eq_rim(EqCfg c_14, vec2 q_8) {
    float _e7 = eq_vn(c_14.seed, (q_8 * 0.011111111), 5u);
    return (c_14.reach * (0.93 + (0.14 * _e7)));
}

EqWhere eq_cell(EqCfg c_15, vec2 w_4, float rim) {
    int band = 0;
    float lo = 0.0;
    float hi = 1000000000.0;
    int seg = 1;
    float ds = 0.0;
    float e = 0.0;
    bool local_62 = false;
    int kind_1 = 0;
    float r_12 = c_15.reach;
    float cap = length(vec2(max((abs(w_4.x) - (EQ_CAP * r_12)), 0.0), w_4.y));
    if ((cap >= rim)) {
        return EqWhere(-1, (cap - rim), 3);
    }
    if ((w_4.y >= 0.0)) {
        float a_20 = w_4.y;
        if ((a_20 < (EQ_UP_E1_ * r_12))) {
            band = 0;
            lo = a_20;
            hi = ((EQ_UP_E1_ * r_12) - a_20);
        } else {
            if ((a_20 < (EQ_UP_E2_ * r_12))) {
                band = 1;
                lo = (a_20 - (EQ_UP_E1_ * r_12));
                hi = ((EQ_UP_E2_ * r_12) - a_20);
            } else {
                if ((a_20 < (EQ_UP_E3_ * r_12))) {
                    band = 2;
                    lo = (a_20 - (EQ_UP_E2_ * r_12));
                    hi = ((EQ_UP_E3_ * r_12) - a_20);
                } else {
                    band = 3;
                    lo = (a_20 - (EQ_UP_E3_ * r_12));
                }
            }
        }
    } else {
        float a_21 = -(w_4.y);
        if ((a_21 < (EQ_DN_E1_ * r_12))) {
            band = 4;
            lo = a_21;
            hi = ((EQ_DN_E1_ * r_12) - a_21);
        } else {
            if ((a_21 < (EQ_DN_E2_ * r_12))) {
                band = 5;
                lo = (a_21 - (EQ_DN_E1_ * r_12));
                hi = ((EQ_DN_E2_ * r_12) - a_21);
            } else {
                band = 6;
                lo = (a_21 - (EQ_DN_E2_ * r_12));
            }
        }
    }
    float s_15 = (EQ_SEG * r_12);
    ds = min((w_4.x + s_15), (s_15 - w_4.x));
    if ((w_4.x < -(s_15))) {
        seg = 0;
        ds = (-(s_15) - w_4.x);
    } else {
        if ((w_4.x > s_15)) {
            seg = 2;
            ds = (w_4.x - s_15);
        }
    }
    float _e105 = lo;
    e = _e105;
    int _e107 = band;
    if (!((_e107 == 0))) {
        int _e113 = band;
        local_62 = (_e113 == 4);
    } else {
        local_62 = true;
    }
    bool _e117 = local_62;
    kind_1 = (_e117 ? 0 : 1);
    float _e122 = hi;
    float _e123 = e;
    if ((_e122 < _e123)) {
        float _e125 = hi;
        e = _e125;
        kind_1 = 1;
    }
    float _e127 = ds;
    float _e128 = e;
    if ((_e127 < _e128)) {
        float _e130 = ds;
        e = _e130;
        kind_1 = 2;
    }
    float _e133 = e;
    if (((rim - cap) < _e133)) {
        e = (rim - cap);
        kind_1 = 3;
    }
    int _e137 = band;
    int _e140 = seg;
    float _e142 = e;
    int _e143 = kind_1;
    return EqWhere(((_e137 * 3) + _e140), _e142, _e143);
}

float eq_arrive(EqCfg c_16, float cend, vec2 w_5, int kind_2) {
    float path = 0.0;
    float R_6 = c_16.reach;
    float sv = ((2.6 * R_6) / 4.3999996);
    float s_16 = (EQ_SEG * R_6);
    if ((kind_2 == 0)) {
        float v_15 = max(EQ_CRACK_V, sv);
        float uz = (1.52 * R_6);
        float u_25 = abs(w_5.x);
        if ((u_25 > uz)) {
            float tz = (EQ_CRACK + (uz / v_15));
            float v2_1 = max(v_15, ((cend - uz) / (5.2 - tz)));
            return min((tz + ((u_25 - uz) / v2_1)), 5.2);
        }
        return (EQ_CRACK + (u_25 / v_15));
    }
    path = (s_16 + abs(w_5.y));
    if ((kind_2 != 2)) {
        float _e42 = path;
        path = (_e42 + abs((abs(w_5.x) - s_16)));
    }
    float _e49 = path;
    return (EQ_CRACK + (_e49 / sv));
}

EqWhere eq_where(EqCfg c_17, vec2 p_22) {
    vec2 _e2 = eq_bent(c_17, p_22);
    vec2 _e3 = eq_uv(c_17, _e2);
    float _e4 = eq_rim(c_17, _e2);
    EqWhere _e5 = eq_cell(c_17, _e3, _e4);
    return _e5;
}

int eq_plate(EqCfg c_18, vec2 p_23) {
    EqWhere _e2 = eq_where(c_18, p_23);
    return _e2.plate;
}

vec2 eq_mid(EqCfg c_19, int i_12) {
    float vm[7] = float[7](0.10625, 0.3375, 0.596875, 0.865625, -0.1125, -0.41250002, -0.8);
    float r_13 = c_19.reach;
    int s_17 = (i_12 % 3);
    float um = ((s_17 != 1) ? ((((s_17 == 2) ? 1.0 : -1.0) * 0.5) * 2.2) : 0.0);
    float _e30 = vm[(i_12 / 3)];
    return (vec2(um, _e30) * r_13);
}

int eq_rdiv(int a_9, int b_7) {
    if ((a_9 >= 0)) {
        return ((a_9 + (b_7 / 2)) / b_7);
    }
    return -(((-(a_9) + (b_7 / 2)) / b_7));
}

ivec3 eq_offset(EqCfg c_20, int i_13) {
    bool local_63 = false;
    int rises[7] = int[7](54, 38, 22, 8, -38, -14, -5);
    int aways[7] = int[7](10, 7, 4, 1, 9, 6, 3);
    int rise = 0;
    int away = 0;
    int along = 0;
    if (!((i_13 < 0))) {
        local_63 = (i_13 >= EQ_PLATES);
    } else {
        local_63 = true;
    }
    bool _e10 = local_63;
    if (_e10) {
        return ivec3(0);
    }
    int b_19 = (i_13 / 3);
    bool up_3 = (b_19 < 4);
    int _e36 = rises[b_19];
    rise = _e36;
    int _e39 = aways[b_19];
    away = _e39;
    along = (up_3 ? 6 : -6);
    if (((i_13 % 3) != 1)) {
        int _e49 = rise;
        int _e51 = eq_rdiv(_e49, 2);
        rise = _e51;
        int _e52 = away;
        int _e54 = eq_rdiv(_e52, 2);
        away = _e54;
        int _e55 = along;
        along = (_e55 / 2);
    }
    uint _e63 = eq_h(c_20.seed, (100u + uint(i_13)), 7u);
    int _e64 = rise;
    int _e75 = rise;
    rise = (_e64 + ((abs(_e75) >= 20) ? (int((_e63 % 5u)) - 2) : (int((_e63 % 3u)) - 1)));
    int _e81 = away;
    int _e83 = away;
    int aw = ((up_3 ? _e83 : -(_e81)) * c_20.slip_q);
    int _e87 = along;
    int al_1 = (_e87 * c_20.slip_q);
    int _e98 = eq_rdiv(((al_1 * c_20.fi.x) - (aw * c_20.fi.y)), 25600);
    int _e107 = eq_rdiv(((al_1 * c_20.fi.y) + (aw * c_20.fi.x)), 25600);
    int _e108 = rise;
    int _e112 = eq_rdiv((_e108 * c_20.heave_q), 100);
    return ivec3(_e98, _e112, _e107);
}

int eq_lurches(EqCfg c_21) {
    return (c_21.rest ? EQ_K_HOME : 7);
}

EqLurch eq_lurch(EqCfg c_22, int i_14, int k_11) {
    float base_3[7] = float[7](6.0, 8.5, 11.0, 13.5, 18.5, 33.5, 38.4);
    float share[7] = float[7](0.35, 0.12, 0.1, 0.06, 0.37, -0.6, -0.4);
    float long_[7] = float[7](1.2, 1.2, 1.1, 0.9, 1.4, 3.6, 3.6);
    uint units[12] = uint[12](1u, 2u, 4u, 5u, 8u, 10u, 11u, 13u, 16u, 17u, 19u, 20u);
    float t_4 = 0.0;
    float d_6 = 0.0;
    bool local_64 = false;
    uint ku = uint(k_11);
    uint _e47 = eq_h(c_22.seed, 20u, ku);
    uint a_22 = units[(_e47 % 12u)];
    float rank = (float((((uint(i_14) * a_22) + ((_e47 >> 8u) % 21u)) % 21u)) - 10.0);
    uint _e68 = eq_h(c_22.seed, (22u + uint(i_14)), ku);
    float _e70 = base_3[k_11];
    t_4 = _e70;
    float _e73 = long_[k_11];
    d_6 = _e73;
    if (!((k_11 == 0))) {
        local_64 = (k_11 == EQ_K_CLIMAX);
    } else {
        local_64 = true;
    }
    bool _e83 = local_64;
    if (_e83) {
        float _e84 = t_4;
        t_4 = (_e84 + (rank * 0.012));
    } else {
        float _e88 = t_4;
        float _e92 = eq_u(_e68);
        t_4 = ((_e88 + (rank * 0.037)) + ((_e92 - 0.5) * 0.04));
        float _e98 = d_6;
        d_6 = (_e98 * (0.9 + ((0.2 * float((_e68 & 255u))) / 255.0)));
    }
    float end = ((k_11 >= EQ_K_HOME) ? EQ_BACK_END : EQ_STILL);
    float _e114 = d_6;
    float _e119 = t_4;
    d_6 = min((_e114 * c_22.pace), ((end - 0.05) - _e119));
    float _e122 = t_4;
    float _e124 = share[k_11];
    float _e125 = d_6;
    return EqLurch(_e122, _e124, _e125, (((_e68 & 256u) == 0u) ? 1.0 : -1.0));
}

float eq_ease(float u_7) {
    if ((u_7 <= 0.0)) {
        return 0.0;
    }
    if ((u_7 >= 1.0)) {
        return 1.0;
    }
    float a_23 = (1.0 - u_7);
    float a2_ = (a_23 * a_23);
    return (1.0 + ((a2_ * a2_) * ((-1.0 - (4.0 * u_7)) + ((17.0 * u_7) * u_7))));
}

float eq_ease_last(float u_8) {
    float x_28 = clamp(u_8, 0.0, 1.0);
    return (((x_28 * x_28) * x_28) * ((x_28 * ((6.0 * x_28) - 15.0)) + 10.0));
}

float eq_ease_k(int k_12, float u_9) {
    if ((k_12 == 6)) {
        float _e4 = eq_ease_last(u_9);
        return _e4;
    }
    float _e5 = eq_ease(u_9);
    return _e5;
}

float eq_share(EqCfg c_23, int i_15, float t_5) {
    bool local_65 = false;
    float s_3 = 0.0;
    int k0_ = 0;
    int k1_ = EQ_K_HOME;
    int k_13 = 0;
    if (!(c_23.rest)) {
        local_65 = (t_5 >= EQ_BACK_END);
    } else {
        local_65 = false;
    }
    bool _e10 = local_65;
    if (_e10) {
        return 0.0;
    }
    if ((t_5 >= EQ_STILL)) {
        s_3 = 1.0;
        k0_ = EQ_K_HOME;
        int _e22 = eq_lurches(c_23);
        k1_ = _e22;
    }
    int _e23 = k0_;
    k_13 = _e23;
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e40 = k_13;
            k_13 = (_e40 + 1);
        }
        loop_init_7 = false;
        int _e25 = k_13;
        int _e26 = k1_;
        if ((_e25 < _e26)) {
        } else {
            break;
        }
        {
            int _e28 = k_13;
            EqLurch _e29 = eq_lurch(c_23, i_15, _e28);
            float _e30 = s_3;
            int _e32 = k_13;
            float _e37 = eq_ease_k(_e32, ((t_5 - _e29.t) / _e29.d));
            s_3 = (_e30 + (_e29.w * _e37));
        }
    }
    float _e43 = s_3;
    return _e43;
}

float eq_build(float t_6) {
    float g_2 = smoothstep(EQ_BUILD_T, EQ_CLIMAX, t_6);
    return ((g_2 * g_2) * (1.0 - smoothstep(18.7, 20.4, t_6)));
}

vec3 eq_motion(EqCfg c_24, int i_16, float t_7) {
    bool local_66 = false;
    bool local_67 = false;
    bool local_68 = false;
    float s_4 = 0.0;
    float slip = 0.0;
    float a_10 = 0.0;
    int k0_1 = 0;
    int k1_1 = EQ_K_HOME;
    int k_14 = 0;
    bool local_69 = false;
    if (c_24.rest) {
        local_66 = (t_7 >= EQ_STILL);
    } else {
        local_66 = false;
    }
    bool _e9 = local_66;
    if (!(_e9)) {
        local_67 = (t_7 >= EQ_BACK_END);
    } else {
        local_67 = true;
    }
    bool _e16 = local_67;
    if (!(_e16)) {
        local_68 = (t_7 < 5.5);
    } else {
        local_68 = true;
    }
    bool _e23 = local_68;
    if (_e23) {
        float _e24 = eq_share(c_24, i_16, t_7);
        return vec3(_e24, 0.0, 0.0);
    }
    if ((t_7 >= EQ_STILL)) {
        s_4 = 1.0;
        k0_1 = EQ_K_HOME;
        int _e42 = eq_lurches(c_24);
        k1_1 = _e42;
    }
    int _e43 = k0_1;
    k_14 = _e43;
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e85 = k_14;
            k_14 = (_e85 + 1);
        }
        loop_init_8 = false;
        int _e45 = k_14;
        int _e46 = k1_1;
        if ((_e45 < _e46)) {
        } else {
            break;
        }
        {
            int _e48 = k_14;
            EqLurch _e49 = eq_lurch(c_24, i_16, _e48);
            float u_26 = ((t_7 - _e49.t) / _e49.d);
            float _e54 = s_4;
            int _e56 = k_14;
            float _e57 = eq_ease_k(_e56, u_26);
            s_4 = (_e54 + (_e49.w * _e57));
            if ((u_26 > 0.0)) {
                local_69 = (u_26 < 1.0);
            } else {
                local_69 = false;
            }
            bool _e67 = local_69;
            if (_e67) {
                float b_20 = sin((EQ_PI * u_26));
                float m_9 = ((b_20 * b_20) * min((abs(_e49.w) / 0.15), 1.0));
                float _e79 = slip;
                slip = (_e79 + m_9);
                float _e81 = a_10;
                a_10 = (_e81 + (_e49.s * m_9));
            }
        }
    }
    float rigid = min((((i_16 == c_24.rider) ? c_24.rider_k : 0.0) + ((i_16 == c_24.prev) ? c_24.prev_k : 0.0)), 1.0);
    float _e102 = a_10;
    float rock = ((EQ_ROCK * clamp(_e102, -1.0, 1.0)) * (1.0 - rigid));
    float _e110 = s_4;
    float _e111 = slip;
    return vec3(_e110, min(_e111, 1.0), rock);
}

vec2 eq_rock_dir(EqCfg c_25, int i_17) {
    uint _e7 = eq_h(c_25.seed, (90u + uint(i_17)), 0u);
    float _e8 = eq_u(_e7);
    float a_24 = (6.2831855 * _e8);
    return vec2(cos(a_24), sin(a_24));
}

vec3 eq_disp(EqCfg c_26, int i_18, float t_8, vec2 w_6) {
    bool local_70 = false;
    vec3 d_7 = vec3(0.0);
    if (!((i_18 < 0))) {
        local_70 = (i_18 >= EQ_PLATES);
    } else {
        local_70 = true;
    }
    bool _e12 = local_70;
    if (_e12) {
        return vec3(0.0);
    }
    ivec3 _e15 = eq_offset(c_26, i_18);
    vec3 off_3 = vec3(_e15);
    vec3 _e17 = eq_motion(c_26, i_18, t_8);
    float scale = (c_26.rest ? 1.0 : EQ_OFF_SCALE);
    d_7 = (off_3 * (scale * _e17.x));
    float _e30 = eq_build(t_8);
    float sh = ((EQ_SHUD * _e17.y) + (EQ_BUILD_SHUD * _e30));
    if ((sh > 0.0)) {
        uint _e40 = eq_h(c_26.seed, (95u + uint(i_18)), 0u);
        float _e41 = eq_u(_e40);
        float ph = (6.2831855 * _e41);
        vec3 _e44 = d_7;
        d_7 = (_e44 + (sh * vec3(sin(((t_8 * 45.0) + ph)), (0.6 * sin(((t_8 * 57.0) + (2.0 * ph)))), sin(((t_8 * 51.0) + (3.0 * ph))))));
        float _e68 = d_7.y;
        vec2 _e70 = eq_mid(c_26, i_18);
        vec2 _e72 = eq_rock_dir(c_26, i_18);
        d_7.y = (_e68 + (_e17.z * dot((w_6 - _e70), _e72)));
    }
    vec3 _e76 = d_7;
    return _e76;
}

float eq_w(uint i_19) {
    uint _e1 = md_len();
    if ((i_19 >= _e1)) {
        return 0.0;
    }
    uint _e4 = md_at(i_19);
    return uintBitsToFloat(_e4);
}

bool eq_ready() {
    float _e1 = eq_w(0u);
    return (abs((_e1 - EQ_MAGIC)) < 0.5);
}

EqCfg eq_cfg() {
    EqCfg c_27 = EqCfg(0u, 0.0, 0.0, vec2(0.0), ivec2(0), 0, 0, false, 0, 0.0, 0, 0.0, vec2(0.0));
    float _e1 = eq_w(1u);
    float _e5 = eq_w(2u);
    ivec2 fi_10 = ivec2(int(roundEven(_e1)), int(roundEven(_e5)));
    float _e11 = seed_v();
    c_27.seed = uint((max(_e11, 0.0) + 0.5));
    float _e19 = eq_w(3u);
    c_27.reach = _e19;
    float _e22 = eq_w(4u);
    c_27.pace = _e22;
    c_27.fdir = (vec2(fi_10) / vec2(max(length(vec2(fi_10)), 1.0)));
    c_27.fi = fi_10;
    float _e34 = eq_w(5u);
    c_27.slip_q = int(roundEven(_e34));
    float _e39 = eq_w(6u);
    c_27.heave_q = int(roundEven(_e39));
    float _e44 = eq_w(7u);
    c_27.rest = (_e44 > 0.5);
    float _e49 = eq_w(8u);
    c_27.rider = int(roundEven(_e49));
    c_27.rider_k = 1.0;
    c_27.prev = -1;
    c_27.prev_k = 0.0;
    float _e60 = eq_w(14u);
    float _e63 = eq_w(15u);
    c_27.shift = vec2(roundEven(_e60), roundEven(_e63));
    EqCfg _e66 = c_27;
    return _e66;
}

float eq_clock() {
    float _e0 = now();
    return _e0;
}

vec3 eq_origin() {
    vec2 _e0 = anchor_xz();
    float _e4 = block_y();
    vec4 _e13 = _group_0_binding_4_fs.camera_position;
    return (vec3((_e0.x - 0.5), (_e4 + 1.0), (_e0.y - 0.5)) - _e13.xyz);
}

float eqd_base(int k_15) {
    float b_8[7] = float[7](6.0, 8.5, 11.0, 13.5, 18.5, 33.5, 38.4);
    float _e14 = b_8[min(max(k_15, 0), 6)];
    return _e14;
}

float eqd_share_k(int k_16) {
    float s_5[7] = float[7](0.35, 0.12, 0.1, 0.06, 0.37, -0.6, -0.4);
    float _e14 = s_5[min(max(k_16, 0), 6)];
    return _e14;
}

float eqd_kick(int k_17) {
    float m_1[7] = float[7](1.45, 0.8, 0.7, 0.45, 1.7, 0.55, 0.4);
    float _e14 = m_1[min(max(k_17, 0), 6)];
    return _e14;
}

float eq_k_dust() {
    float _e1 = eq_tune;
    return _e1;
}

EqdCtx eqd_ctx(EqView v_7) {
    EqdCtx x_9 = EqdCtx(EqCfg(0u, 0.0, 0.0, vec2(0.0), ivec2(0), 0, 0, false, 0, 0.0, 0, 0.0, vec2(0.0)), 0.0, 0, 0.0, false, false, vec2(0.0), vec2(0.0), vec2(0.0), 0.0, 0.0, 0.0);
    int k1_2 = -1;
    int k_18 = 0;
    float cum = 0.0;
    int k_19 = 0;
    bool local_71 = false;
    bool local_72 = false;
    EqCfg _e2 = eq_cfg();
    x_9.c = _e2;
    x_9.t = v_7.t;
    int _e6 = eq_lurches(_e2);
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            int _e20 = k_18;
            k_18 = (_e20 + 1);
        }
        loop_init_9 = false;
        int _e11 = k_18;
        if ((_e11 < _e6)) {
        } else {
            break;
        }
        {
            int _e13 = k_18;
            float _e14 = eqd_base(_e13);
            if (((_e14 - 0.7) <= v_7.t)) {
                int _e19 = k_18;
                k1_2 = _e19;
            }
        }
    }
    int _e24 = k1_2;
    x_9.k1_ = _e24;
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            int _e38 = k_19;
            k_19 = (_e38 + 1);
        }
        loop_init_10 = false;
        int _e29 = k_19;
        int _e30 = k1_2;
        if ((_e29 < (_e30 - 1))) {
        } else {
            break;
        }
        {
            float _e34 = cum;
            int _e35 = k_19;
            float _e36 = eqd_share_k(_e35);
            cum = (_e34 + _e36);
        }
    }
    float _e42 = cum;
    x_9.cum = _e42;
    if (_e2.rest) {
        local_71 = (v_7.t >= EQ_STILL);
    } else {
        local_71 = false;
    }
    bool _e51 = local_71;
    if (!(_e51)) {
        local_72 = (v_7.t >= EQ_BACK_END);
    } else {
        local_72 = true;
    }
    bool _e59 = local_72;
    x_9.rest_one = _e59;
    uint _e63 = eq_h(_e2.seed, 300u, 1u);
    float _e64 = eq_u(_e63);
    float a_25 = (6.2831855 * _e64);
    x_9.wind = (vec2(cos(a_25), sin(a_25)) * 2.2);
    float _e75 = eq_w(16u);
    x_9.cend = _e75;
    float _e77 = eq_k_dust();
    x_9.amt = _e77;
    float _e84 = eq_w(EQE);
    x_9.clear = ((_e84 > 0.5) ? smoothstep(17.6, 18.6, v_7.t) : 0.0);
    float _e91 = eq_w(EQD_H);
    x_9.hon = (_e91 > 0.5);
    float _e96 = eq_w(513u);
    float _e98 = eq_w(514u);
    x_9.hu = vec2(_e96, _e98);
    float _e104 = eq_w(515u);
    float _e106 = eq_w(516u);
    bool _e109 = x_9.hon;
    x_9.hy = (_e109 ? vec2(_e104, _e106) : vec2(0.0));
    EqdCtx _e111 = x_9;
    return _e111;
}

float eqd_land(EqdCtx x_10, vec2 p_24) {
    if (!(x_10.hon)) {
        return 0.0;
    }
    float u_27 = (dot(p_24, x_10.c.fdir) - x_10.c.shift.x);
    float v_16 = (dot(p_24, vec2(-(x_10.c.fdir.y), x_10.c.fdir.x)) - x_10.c.shift.y);
    vec2 g_3 = vec2((clamp(((u_27 - x_10.hu.x) / max((x_10.hu.y - x_10.hu.x), 1.0)), 0.0, 1.0) * 63.0), (clamp(((v_16 + EQD_HALF_V) / 500.0), 0.0, 1.0) * 55.0));
    uvec2 i_36 = min(uvec2(g_3), uvec2(62u, 54u));
    vec2 f_19 = (g_3 - vec2(i_36));
    uint b_21 = ((520u + (i_36.y * EQD_HU)) + i_36.x);
    float _e61 = eq_w(b_21);
    float _e64 = eq_w((b_21 + 1u));
    float _e69 = eq_w((b_21 + EQD_HU));
    float _e74 = eq_w(((b_21 + EQD_HU) + 1u));
    return mix(mix(_e61, _e64, f_19.x), mix(_e69, _e74, f_19.x), f_19.y);
}

EqdPl eqd_pl(EqdCtx x_11, int i_20) {
    EqdPl o_1 = EqdPl(0.0, 0.0, vec2(0.0), 0.0, 0.0);
    bool local_73 = false;
    float share_1 = 0.0;
    float gw = 0.0;
    int j_1 = 0;
    o_1.dy = 0.0;
    o_1.lift = 0.0;
    o_1.slid = vec2(0.0);
    o_1.act = 0.0;
    o_1.grow = 0.0;
    if (!((i_20 < 0))) {
        local_73 = (i_20 >= EQ_PLATES);
    } else {
        local_73 = true;
    }
    bool _e22 = local_73;
    if (_e22) {
        EqdPl _e23 = o_1;
        return _e23;
    }
    uint b_22 = (EQD_FX + (uint(i_20) * EQD_STRIDE));
    float _e31 = eq_w((b_22 + 1u));
    float t_17 = x_11.t;
    share_1 = x_11.cum;
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e109 = j_1;
            j_1 = (_e109 + 1);
        }
        loop_init_11 = false;
        int _e39 = j_1;
        if ((_e39 < 2)) {
        } else {
            break;
        }
        {
            int _e45 = j_1;
            int k_28 = ((x_11.k1_ - 1) + _e45);
            if ((k_28 >= 0)) {
                float _e55 = eq_w(((b_22 + 4u) + (2u * uint(k_28))));
                float _e62 = eq_w(((b_22 + 5u) + (2u * uint(k_28))));
                float ld = max(_e62, 0.1);
                float s_18 = (t_17 - _e55);
                float _e66 = share_1;
                float _e67 = eqd_share_k(k_28);
                float _e69 = eq_ease_k(k_28, (s_18 / ld));
                share_1 = (_e66 + (_e67 * _e69));
                if ((s_18 > 0.0)) {
                    float tau_1 = ((k_28 == EQ_K_CLIMAX) ? 5.5 : 3.0);
                    float _e79 = eqd_kick(k_28);
                    float a_26 = ((_e79 * smoothstep(0.0, ((0.25 * ld) + 0.1), s_18)) * exp((-(max((s_18 - (0.6 * ld)), 0.0)) / tau_1)));
                    float _e98 = o_1.act;
                    o_1.act = (_e98 + a_26);
                    float _e100 = gw;
                    gw = (_e100 + (a_26 * (1.0 - exp((-(s_18) / 0.9)))));
                }
            }
        }
    }
    if (x_11.rest_one) {
        share_1 = (x_11.c.rest ? 1.0 : 0.0);
    }
    float _e119 = share_1;
    o_1.dy = (_e31 * _e119);
    float _e123 = o_1.dy;
    o_1.lift = (EQD_STILL_LAND ? 0.0 : _e123);
    float _e128 = eq_w(b_22);
    float _e131 = eq_w((b_22 + 2u));
    float _e133 = share_1;
    o_1.slid = (EQD_STILL_LAND ? vec2(0.0) : (vec2(_e128, _e131) * _e133));
    float _e140 = gw;
    float _e142 = o_1.act;
    o_1.grow = (_e140 / max(_e142, 0.0001));
    EqdPl _e146 = o_1;
    return _e146;
}

float eqd_arrive(EqdCtx x_12, vec2 w_7, int kind_3) {
    float _e5 = eq_arrive(x_12.c, x_12.cend, w_7, kind_3);
    return _e5;
}

int eqd_band(vec2 w_8, float R_1) {
    float a_27 = abs(w_8.y);
    if ((w_8.y >= 0.0)) {
        return ((a_27 < (EQ_UP_E1_ * R_1)) ? 0 : ((a_27 < (EQ_UP_E2_ * R_1)) ? 1 : ((a_27 < (EQ_UP_E3_ * R_1)) ? 2 : 3)));
    }
    return ((a_27 < (EQ_DN_E1_ * R_1)) ? 4 : ((a_27 < (EQ_DN_E2_ * R_1)) ? 5 : 6));
}

int eqd_seg(vec2 w_9, float R_2) {
    float s_19 = (EQ_SEG * R_2);
    return ((w_9.x < -(s_19)) ? 0 : ((w_9.x > s_19) ? 2 : 1));
}

int eqd_nb(float R_3, vec2 w_10, EqWhere cl) {
    float lo_1[7] = float[7](0.0, 0.2125, 0.4625, 0.73125, 0.0, 0.225, 0.6);
    float hi_1[7] = float[7](0.2125, 0.4625, 0.73125, 1000000.0, 0.225, 0.6, 1000000.0);
    bool local_74 = false;
    bool local_75 = false;
    bool local_76 = false;
    bool local_77 = false;
    int _e3 = eqd_band(w_10, R_3);
    int _e4 = eqd_seg(w_10, R_3);
    if ((cl.plate < 0)) {
        return ((_e3 * 3) + _e4);
    }
    if ((cl.kind == 0)) {
        return ((_e3 == 0) ? (12 + _e4) : _e4);
    }
    if ((cl.kind == 1)) {
        float a_28 = (abs(w_10.y) / R_3);
        if (!((_e3 == 0))) {
            local_74 = (_e3 == 4);
        } else {
            local_74 = true;
        }
        bool first = local_74;
        if (!((_e3 == 3))) {
            local_75 = (_e3 == 6);
        } else {
            local_75 = true;
        }
        bool last = local_75;
        if (!(last)) {
            if (!(first)) {
                float _e68 = hi_1[_e3];
                float _e71 = lo_1[_e3];
                local_77 = ((_e68 - a_28) < (a_28 - _e71));
            } else {
                local_77 = true;
            }
            bool _e75 = local_77;
            local_76 = _e75;
        } else {
            local_76 = false;
        }
        bool out_ = local_76;
        return (((_e3 + (out_ ? 1 : -1)) * 3) + _e4);
    }
    if ((cl.kind == 2)) {
        int ns = ((_e4 != 1) ? 1 : ((w_10.x < 0.0) ? 0 : 2));
        return ((_e3 * 3) + ns);
    }
    return -1;
}

vec3 eqd_density(EqdCtx x_13, vec3 P) {
    bool local_78 = false;
    bool local_79 = false;
    bool local_80 = false;
    float dens = 0.0;
    float lit_1 = 0.0;
    float wsum = 0.0;
    bool local_81 = false;
    bool local_82 = false;
    bool local_83 = false;
    bool local_84 = false;
    bool local_85 = false;
    bool local_86 = false;
    bool local_87 = false;
    bool local_88 = false;
    bool local_89 = false;
    EqCfg c_37 = x_13.c;
    float t_18 = x_13.t;
    vec2 _e5 = eq_bent(c_37, P.xz);
    vec2 _e6 = eq_uv(c_37, _e5);
    float _e7 = eq_rim(c_37, _e5);
    EqWhere _e8 = eq_cell(c_37, _e6, _e7);
    float R_7 = c_37.reach;
    if ((_e8.plate < 0)) {
        local_78 = (_e6.x > 0.0);
    } else {
        local_78 = false;
    }
    bool _e19 = local_78;
    if (_e19) {
        local_79 = (_e6.x < x_13.cend);
    } else {
        local_79 = false;
    }
    bool _e26 = local_79;
    if (_e26) {
        local_80 = (abs(_e6.y) < 14.0);
    } else {
        local_80 = false;
    }
    bool main_ext = local_80;
    int kind_4 = (main_ext ? 0 : _e8.kind);
    float e_5 = (main_ext ? abs(_e6.y) : _e8.edge);
    bool is_main = (kind_4 == 0);
    EqdPl _e45 = eqd_pl(x_13, _e8.plate);
    float _e49 = eqd_land(x_13, (P.xz - _e45.slid));
    float ground_2 = (_e45.lift + _e49);
    vec3 dr_1 = (P - (vec3(x_13.wind.x, 0.0, x_13.wind.y) * t_18));
    float _e77 = fvnoise3_(((dr_1 * vec3(0.1, 0.14285715, 0.1)) + vec3(0.0, (-0.32 * t_18), 0.0)));
    float bil = (_e77 - 0.5);
    if ((e_5 < 34.0)) {
        int _e82 = eqd_nb(R_7, _e6, _e8);
        int nb = (main_ext ? -1 : _e82);
        EqdPl _e85 = eqd_pl(x_13, nb);
        if (!((_e8.plate >= 0))) {
            local_81 = (nb >= 0);
        } else {
            local_81 = true;
        }
        bool _e95 = local_81;
        if (!(_e95)) {
            local_82 = main_ext;
        } else {
            local_82 = true;
        }
        bool moves = local_82;
        float side_nb = (0.5 * exp((-(e_5) / 4.0)));
        if (!((kind_4 == 0))) {
            local_83 = (kind_4 == 1);
        } else {
            local_83 = true;
        }
        bool _e117 = local_83;
        float along_2 = (_e117 ? _e6.x : _e6.y);
        float _e128 = fvnoise(vec2((along_2 * 0.0625), ((0.35 * t_18) + (float(kind_4) * 7.3))));
        float _e129 = eqd_arrive(x_13, _e6, kind_4);
        float a_29 = (t_18 - _e129);
        if (moves) {
            local_84 = (a_29 > 0.0);
        } else {
            local_84 = false;
        }
        bool _e136 = local_84;
        if (_e136) {
            local_85 = (t_18 < 9.0);
        } else {
            local_85 = false;
        }
        bool _e142 = local_85;
        if (_e142) {
            float hmax = ((is_main ? 14.0 : ((kind_4 == 3) ? 5.0 : 8.0)) * (0.55 + (0.9 * _e128)));
            float hb = (hmax * (0.3 + (0.7 * (1.0 - exp((-(a_29) / 0.55))))));
            float wb = min(((2.6 + (1.5 * sqrt(a_29))) + (0.25 * max((P.y - ground_2), 0.0))), 10.0);
            float h_7 = (P.y - ground_2);
            float amt_1 = ((((3.2 * exp((-(a_29) / 0.45))) + (1.1 * exp((-(a_29) / 3.2)))) * (1.0 - smoothstep(5.5, 9.0, t_18))) * smoothstep(0.0, 0.08, a_29));
            float prof = ((exp((-((e_5 * e_5)) / (wb * wb))) * smoothstep(hb, (0.25 * hb), h_7)) * smoothstep(-8.0, -1.0, h_7));
            float d_21 = ((amt_1 * prof) * (is_main ? 1.0 : 0.7));
            float _e223 = dens;
            dens = (_e223 + d_21);
            float _e225 = lit_1;
            lit_1 = (_e225 + (d_21 * clamp((h_7 / max(hb, 1.0)), 0.0, 1.0)));
            float _e232 = wsum;
            wsum = (_e232 + d_21);
        }
        float act = mix(_e45.act, _e85.act, side_nb);
        if ((act > 0.003)) {
            local_86 = moves;
        } else {
            local_86 = false;
        }
        bool _e242 = local_86;
        if (_e242) {
            float cliff = abs((_e45.dy - _e85.dy));
            float g_lo = (min(_e45.lift, _e85.lift) + _e49);
            float g_hi = (max(_e45.lift, _e85.lift) + _e49);
            float grow = mix(_e45.grow, _e85.grow, side_nb);
            float hl = (((3.0 + (cliff * 0.34)) * (0.35 + (0.65 * grow))) * (0.55 + (0.75 * _e128)));
            bool low_side = (_e45.dy <= _e85.dy);
            float wl = ((low_side ? ((6.0 + (0.2 * cliff)) + (3.0 * grow)) : (3.0 + (0.04 * cliff))) * (is_main ? 1.0 : 0.8));
            float h_8 = (P.y - g_lo);
            float prof_1 = ((exp((-((e_5 * e_5)) / (wl * wl))) * smoothstep(hl, (0.3 * hl), (h_8 - ((1.1 * bil) * hl)))) * smoothstep(-6.0, 0.0, h_8));
            float hl2_ = (P.y - g_hi);
            float lip = (((((!(low_side) ? 0.45 : 0.0) * exp((-(e_5) / 6.0))) * smoothstep((4.0 + (3.0 * grow)), 0.5, hl2_)) * smoothstep(-1.0, 0.5, hl2_)) * min((cliff / 10.0), 1.0));
            float k_29 = (((act * min((0.35 + (cliff / 30.0)), 1.1)) * (is_main ? 1.0 : 0.6)) * (0.5 + _e128));
            float d_22 = (k_29 * ((prof_1 * (is_main ? (1.0 - (0.75 * x_13.clear)) : 1.0)) + lip));
            float _e361 = dens;
            dens = (_e361 + d_22);
            float _e363 = lit_1;
            lit_1 = (_e363 + (d_22 * (0.35 + (0.65 * clamp(((P.y - g_lo) / max(cliff, 6.0)), 0.0, 1.0)))));
            float _e376 = wsum;
            wsum = (_e376 + d_22);
        }
    }
    float sc_2 = (t_18 - EQ_CLIMAX);
    if ((sc_2 > 0.0)) {
        local_87 = (sc_2 < 14.0);
    } else {
        local_87 = false;
    }
    bool _e387 = local_87;
    if (_e387) {
        float dm = abs(_e6.y);
        float rf_1 = (232.0 * (1.0 - exp((-(sc_2) / 1.6))));
        float xb = ((rf_1 - dm) + (22.0 * bil));
        float ends = (1.0 - smoothstep((1.25 * R_7), (1.5699999 * R_7), (abs(_e6.x) - ((_e6.x > 0.0) ? max((x_13.cend - (1.45 * R_7)), 0.0) : 0.0))));
        if ((xb > -4.0)) {
            local_88 = (ends > 0.0);
        } else {
            local_88 = false;
        }
        bool _e430 = local_88;
        if (_e430) {
            float h_9 = (P.y - ground_2);
            float hf = ((9.0 + (4.0 * smoothstep(0.0, 40.0, xb))) * (1.0 - (0.35 * smoothstep(80.0, 220.0, dm))));
            float wall_1 = ((exp((-(max(xb, 0.0)) / 22.0)) * smoothstep(-4.0, 1.5, xb)) + (0.18 * exp((-(max(xb, 0.0)) / 80.0))));
            float fade = (((1.0 - (0.7 * smoothstep(60.0, 200.0, dm))) * (1.0 - smoothstep(205.0, 240.0, dm))) * exp((-(max((sc_2 - 3.5), 0.0)) / 3.0)));
            float d_23 = (((((0.9 * wall_1) * fade) * ends) * smoothstep(hf, (0.2 * hf), (h_9 - ((1.3 * bil) * hf)))) * smoothstep(-3.0, 0.0, h_9));
            float _e505 = dens;
            dens = (_e505 + d_23);
            float _e507 = lit_1;
            lit_1 = (_e507 + (d_23 * clamp((0.3 + (h_9 / hf)), 0.0, 1.0)));
            float _e514 = wsum;
            wsum = (_e514 + d_23);
        }
    }
    if ((t_18 > 20.0)) {
        local_89 = (_e8.plate >= 0);
    } else {
        local_89 = false;
    }
    bool _e524 = local_89;
    if (_e524) {
        float canyon = (smoothstep((-0.32 * R_7), (-0.12 * R_7), _e6.y) * (1.0 - smoothstep(-2.0, 6.0, _e6.y)));
        if ((canyon > 0.0)) {
            float h_10 = (P.y - ground_2);
            float ht = (18.0 * (1.0 - (0.4 * smoothstep(24.0, 48.0, t_18))));
            float life = (smoothstep(20.0, 24.0, t_18) * (1.0 - smoothstep(28.0, EQ_LEN, t_18)));
            float d_24 = ((((((0.09 * (1.0 - ((0.5 * x_13.clear) * (1.0 - smoothstep(EQE_DEAD, 31.3, t_18))))) * canyon) * life) * smoothstep(ht, 0.0, (h_10 - ((0.8 * bil) * ht)))) * smoothstep(-4.0, 0.0, h_10)) * (1.0 - smoothstep((0.85 * R_7), (1.05 * R_7), abs(_e6.x))));
            float _e596 = dens;
            dens = (_e596 + d_24);
            float _e598 = lit_1;
            lit_1 = (_e598 + (d_24 * 0.45));
            float _e602 = wsum;
            wsum = (_e602 + d_24);
        }
    }
    float _e604 = dens;
    if ((_e604 <= 0.0001)) {
        return vec3(0.0);
    }
    float _e617 = fvnoise3_(((dr_1 * 0.32258064) + vec3(4.1, (-0.7 * t_18), 1.7)));
    float n_4 = ((0.68 * _e77) + (0.32 * _e617));
    float _e623 = dens;
    float _e630 = dens;
    float dd_1 = (_e623 * clamp(((0.15 + ((n_4 - 0.5) * 2.6)) + (0.35 * min(_e630, 1.0))), 0.0, 1.0));
    float _e640 = lit_1;
    float _e641 = wsum;
    return vec3((dd_1 * x_13.amt), ((_e640 / max(_e641, 0.0001)) * (0.75 + (0.5 * _e77))), (P.y - ground_2));
}

vec4 eqd_march(EqView v_8, vec3 rd_7, float tmax, float j_2) {
    bool local_90 = false;
    bool local_91 = false;
    EqdCtx x_14 = EqdCtx(EqCfg(0u, 0.0, 0.0, vec2(0.0), ivec2(0), 0, 0, false, 0, 0.0, 0, 0.0, vec2(0.0)), 0.0, 0, 0.0, false, false, vec2(0.0), vec2(0.0), vec2(0.0), 0.0, 0.0, 0.0);
    float t0_ = 0.0;
    float t1_ = 0.0;
    bool local_92 = false;
    float a_11 = 0.0;
    float b_9 = 0.0;
    int k_20 = 0;
    bool local_93 = false;
    float m0_ = 0.0;
    float m1_ = 0.0;
    uint nm = 0u;
    bool local_94 = false;
    bool local_95 = false;
    vec3 col_2 = vec3(0.0);
    float tr_1 = 1.0;
    float tw = 0.0;
    float tsum = 0.0;
    uint i_21 = 0u;
    float s0_ = 0.0;
    float len_1 = 0.0;
    uint k_21 = 0u;
    uint cnt = 0u;
    bool local_96 = false;
    float t_19 = v_8.t;
    if (!((t_19 < EQ_CRACK))) {
        local_90 = (t_19 >= EQ_LEN);
    } else {
        local_90 = true;
    }
    bool _e13 = local_90;
    if (!(_e13)) {
        float _e17 = eq_k_dust();
        local_91 = (_e17 <= 0.0);
    } else {
        local_91 = true;
    }
    bool _e21 = local_91;
    if (_e21) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    EqdCtx _e27 = eqd_ctx(v_8);
    x_14 = _e27;
    EqCfg c_38 = x_14.c;
    float R_8 = c_38.reach;
    vec3 o3_ = -(v_8.O);
    vec2 perp = vec2(-(c_38.fdir.y), c_38.fdir.x);
    float ou = (dot(o3_.xz, c_38.fdir) - c_38.shift.x);
    float ov = (dot(o3_.xz, perp) - c_38.shift.y);
    float du = dot(rd_7.xz, c_38.fdir);
    float dv_1 = dot(rd_7.xz, perp);
    bool pre = (t_19 < 5.3);
    float U0_ = ((1.52 * R_8) + 24.0);
    float _e63 = x_14.cend;
    float U1_ = max(U0_, (_e63 + 24.0));
    float V = ((t_19 > EQ_CLIMAX) ? 250.0 : ((1.07 * R_8) + 20.0));
    float _e80 = x_14.hy.x;
    float y0_ = ((pre ? -26.0 : -56.0) + _e80);
    float _e87 = x_14.hy.y;
    float y1_ = ((pre ? 24.0 : 74.0) + _e87);
    vec3 lo_5 = vec3(-(U0_), y0_, -(V));
    vec3 hi_5 = vec3(U1_, y1_, V);
    vec3 ro_2 = vec3(ou, o3_.y, ov);
    vec3 rv = vec3(du, rd_7.y, dv_1);
    vec3 inv_3 = (vec3(1.0) / mix(rv, vec3(1e-6), lessThan(abs(rv), vec3(1e-6))));
    vec3 ta_4 = ((lo_5 - ro_2) * inv_3);
    vec3 tb_2 = ((hi_5 - ro_2) * inv_3);
    vec3 tn_1 = min(ta_4, tb_2);
    vec3 tf_1 = max(ta_4, tb_2);
    t0_ = max(max(max(tn_1.x, tn_1.y), tn_1.z), 0.0);
    t1_ = min(min(min(tf_1.x, tf_1.y), tf_1.z), tmax);
    float _e128 = t1_;
    float _e129 = t0_;
    if ((_e128 <= _e129)) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    bool _e137 = x_14.hon;
    if (_e137) {
        float _e142 = x_14.hy.y;
        float _e145 = x_14.hy.x;
        local_92 = ((_e142 - _e145) > 12.0);
    } else {
        local_92 = false;
    }
    bool _e150 = local_92;
    if (_e150) {
        float _e151 = t1_;
        float _e152 = t0_;
        float dp_1 = ((_e151 - _e152) * 0.125);
        float slack = (((0.5 * abs(rd_7.y)) * dp_1) + 14.0);
        float _e163 = t1_;
        a_11 = _e163;
        float _e165 = t0_;
        b_9 = _e165;
        bool loop_init_12 = true;
        while(true) {
            if (!loop_init_12) {
                int _e211 = k_20;
                k_20 = (_e211 + 1);
            }
            loop_init_12 = false;
            int _e169 = k_20;
            if ((_e169 < 8)) {
            } else {
                break;
            }
            {
                float _e172 = t0_;
                int _e173 = k_20;
                float ts = (_e172 + ((float(_e173) + 0.5) * dp_1));
                vec3 P_1 = ((rd_7 * ts) - v_8.O);
                EqdCtx _e183 = x_14;
                float _e185 = eqd_land(_e183, P_1.xz);
                float h_11 = (P_1.y - _e185);
                if ((h_11 < ((pre ? 24.0 : 74.0) + slack))) {
                    local_93 = (h_11 > ((pre ? -26.0 : -56.0) - slack));
                } else {
                    local_93 = false;
                }
                bool _e200 = local_93;
                if (_e200) {
                    float _e201 = a_11;
                    a_11 = min(_e201, (ts - (0.5 * dp_1)));
                    float _e206 = b_9;
                    b_9 = max(_e206, (ts + (0.5 * dp_1)));
                }
            }
        }
        float _e214 = b_9;
        float _e215 = a_11;
        if ((_e214 <= _e215)) {
            return vec4(0.0, 0.0, 0.0, 1.0);
        }
        float _e222 = a_11;
        t0_ = _e222;
        float _e223 = b_9;
        t1_ = _e223;
    }
    float W = (pre ? 16.0 : 30.0);
    float _e227 = t0_;
    m0_ = _e227;
    float _e229 = t0_;
    m1_ = _e229;
    if ((abs(dv_1) > 0.0001)) {
        float tm = (-(ov) / dv_1);
        float hw_1 = (W / abs(dv_1));
        float _e241 = t0_;
        float a_30 = max((tm - hw_1), _e241);
        float _e244 = t1_;
        float b_23 = min((tm + hw_1), _e244);
        if ((b_23 > a_30)) {
            float _e250 = t1_;
            float _e251 = t0_;
            local_94 = ((b_23 - a_30) < (0.7 * (_e250 - _e251)));
        } else {
            local_94 = false;
        }
        bool _e257 = local_94;
        if (_e257) {
            m0_ = a_30;
            m1_ = b_23;
            nm = EQD_MAIN_STEPS;
        }
    }
    if (!((t_19 < 4.5))) {
        local_95 = (t_19 > 27.5);
    } else {
        local_95 = true;
    }
    bool thin = local_95;
    float _e274 = _group_0_binding_4_fs.resolution.x;
    uint total = ((thin ? 11u : EQD_STEPS) + uint((_e274 < 0.0)));
    uint _e279 = nm;
    uint rest_n = (total - _e279);
    float _e281 = m0_;
    float _e282 = t0_;
    float la = (_e281 - _e282);
    float _e284 = t1_;
    float _e285 = m1_;
    float lb = (_e284 - _e285);
    uint na = uint(roundEven(((float(rest_n) * la) / max((la + lb), 0.001))));
    uint nb_1 = (rest_n - na);
    float sy = _group_0_binding_4_fs.sun.y;
    vec3 sunc = ((mix(vec3(1.0, 0.5, 0.25), vec3(1.0, 0.95, 0.86), smoothstep(0.0, 0.45, sy)) * 1.35) * smoothstep(-0.06, 0.12, sy));
    vec4 _e320 = _group_0_binding_4_fs.sky_color;
    vec3 _e322 = srgb_to_linear(_e320.xyz);
    vec3 amb = ((_e322 * 0.3) + (vec3(0.11, 0.09, 0.065) * (0.3 + (0.7 * smoothstep(-0.05, 0.3, sy)))));
    vec4 _e340 = _group_0_binding_4_fs.sun;
    vec2 sxz = normalize((_e340.xz + vec2(0.0001, 0.0)));
    float face = (0.5 + ((0.5 * dot(-(rd_7.xz), sxz)) * length(rd_7.xz)));
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            uint _e482 = i_21;
            i_21 = (_e482 + 1u);
        }
        loop_init_13 = false;
        uint _e368 = i_21;
        if ((_e368 < total)) {
        } else {
            break;
        }
        {
            float _e370 = t0_;
            s0_ = _e370;
            len_1 = la;
            uint _e373 = i_21;
            k_21 = _e373;
            cnt = na;
            uint _e376 = i_21;
            if ((_e376 >= na)) {
                uint _e380 = i_21;
                uint _e381 = nm;
                local_96 = (_e380 < (na + _e381));
            } else {
                local_96 = false;
            }
            bool _e385 = local_96;
            if (_e385) {
                float _e386 = m0_;
                s0_ = _e386;
                float _e387 = m1_;
                float _e388 = m0_;
                len_1 = (_e387 - _e388);
                uint _e390 = i_21;
                k_21 = (_e390 - na);
                uint _e392 = nm;
                cnt = _e392;
            } else {
                uint _e393 = i_21;
                uint _e394 = nm;
                if ((_e393 >= (na + _e394))) {
                    float _e397 = m1_;
                    s0_ = _e397;
                    len_1 = lb;
                    uint _e398 = i_21;
                    uint _e400 = nm;
                    k_21 = ((_e398 - na) - _e400);
                    cnt = nb_1;
                }
            }
            float _e402 = len_1;
            uint _e403 = cnt;
            float dt_2 = (_e402 / float(max(_e403, 1u)));
            float _e408 = s0_;
            uint _e409 = k_21;
            float ts_1 = (_e408 + ((float(_e409) + j_2) * dt_2));
            vec3 P_2 = ((rd_7 * ts_1) - v_8.O);
            EqdCtx _e417 = x_14;
            vec3 _e418 = eqd_density(_e417, P_2);
            if ((_e418.x > 0.0001)) {
                float a_31 = (1.0 - exp(((-(_e418.x) * EQD_SIGMA) * dt_2)));
                float deep = smoothstep(-40.0, 2.0, _e418.z);
                vec3 glow_3 = ((vec3(0.6, 0.252, 0.060000002) * (1.0 - deep)) * (1.0 - deep));
                vec3 lc = (EQD_ALB * (((amb * (0.55 + (0.45 * deep))) + (((sunc * _e418.y) * deep) * (0.55 + (0.45 * face)))) + glow_3));
                vec3 _e461 = col_2;
                float _e462 = tr_1;
                col_2 = (_e461 + ((_e462 * a_31) * lc));
                float _e466 = tw;
                float _e467 = tr_1;
                tw = (_e466 + (_e467 * a_31));
                float _e470 = tsum;
                float _e471 = tr_1;
                tsum = (_e470 + ((_e471 * a_31) * ts_1));
                float _e475 = tr_1;
                tr_1 = (_e475 * (1.0 - a_31));
                float _e479 = tr_1;
                if ((_e479 < 0.02)) {
                    break;
                }
            }
        }
    }
    float _e485 = tsum;
    float _e486 = tw;
    float dist = (_e485 / max(_e486, 0.0001));
    float _e493 = _group_0_binding_4_fs.view_params.z;
    float rdist = max(_e493, 64.0);
    float fog = smoothstep((rdist - clamp((0.1 * rdist), 4.0, 64.0)), rdist, dist);
    vec3 _e503 = col_2;
    vec4 _e506 = _group_0_binding_4_fs.fog_color;
    vec3 _e508 = srgb_to_linear(_e506.xyz);
    float _e509 = tr_1;
    col_2 = mix(_e503, (_e508 * (1.0 - _e509)), fog);
    vec3 _e514 = col_2;
    float _e515 = tr_1;
    return vec4(_e514, _e515);
}

vec3 eqd_over(vec3 scene, vec4 d_8) {
    return ((scene * d_8.w) + d_8.xyz);
}

bool eq_idle() {
    bool local_97 = false;
    bool _e0 = eq_ready();
    if (!(!(_e0))) {
        float _e5 = intensity_v();
        local_97 = (_e5 <= 0.0);
    } else {
        local_97 = true;
    }
    bool _e9 = local_97;
    return _e9;
}

StageIn eq_jolt(StageIn in_2) {
    StageIn o_2 = StageIn(vec4(0.0), vec2(0.0));
    bool local_98 = false;
    bool local_99 = false;
    vec2 off_1 = vec2(0.0);
    float hitz = 0.0;
    uint i_22 = 0u;
    bool local_100 = false;
    vec4 _e3 = _group_0_binding_4_fs.resolution;
    vec2 res = _e3.xy;
    float asp = (res.x / res.y);
    o_2 = in_2;
    float _e9 = eq_clock();
    bool _e10 = eq_ready();
    if (!(!(_e10))) {
        local_98 = (_e9 <= 0.0);
    } else {
        local_98 = true;
    }
    bool _e18 = local_98;
    if (!(_e18)) {
        local_99 = (_e9 >= EQ_LEN);
    } else {
        local_99 = true;
    }
    bool _e25 = local_99;
    if (_e25) {
        StageIn _e26 = o_2;
        return _e26;
    }
    float _e28 = eq_w(12u);
    if ((_e28 <= 0.0)) {
        StageIn _e31 = o_2;
        return _e31;
    }
    float _e38 = eq_w(13u);
    uint n_5 = min(uint((_e38 + 0.5)), EQ_EV_MAX);
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            uint _e189 = i_22;
            i_22 = (_e189 + 1u);
        }
        loop_init_14 = false;
        uint _e46 = i_22;
        if ((_e46 < n_5)) {
        } else {
            break;
        }
        {
            uint _e50 = i_22;
            float _e53 = eq_w((EQ_T_EV + (2u * _e50)));
            float s_20 = (_e9 - _e53);
            if ((s_20 > 0.0)) {
                local_100 = (s_20 < 4.0);
            } else {
                local_100 = false;
            }
            bool _e62 = local_100;
            if (_e62) {
                uint _e65 = i_22;
                float _e70 = eq_w(((EQ_T_EV + (2u * _e65)) + 1u));
                float g_4 = (_e28 * _e70);
                uint _e72 = i_22;
                float fi_11 = float(_e72);
                float hit_7 = (((0.03 * g_4) * exp((-(s_20) / (0.2 + (0.1 * _e70))))) * smoothstep(0.0, 0.02, s_20));
                vec2 ring_1 = vec2(((0.65 * sin((((s_20 * 47.0) + 0.6) + fi_11))) + (0.35 * sin(((s_20 * 83.0) + (2.1 * fi_11))))), ((0.65 * cos(((s_20 * 41.0) + (1.3 * fi_11)))) + (0.35 * sin(((s_20 * 71.0) + 0.4)))));
                float shud = (((0.0065 * g_4) * exp((-(s_20) / (0.35 + (0.6 * _e70))))) * smoothstep(0.08, 0.35, s_20));
                vec2 sh_1 = vec2((((0.55 * sin(((s_20 * 17.0) + (0.3 * fi_11)))) + (0.3 * sin(((s_20 * 29.0) + 1.9)))) + (0.15 * sin((s_20 * 53.0)))), (((0.55 * cos((((s_20 * 15.0) + 2.2) + fi_11))) + (0.3 * sin(((s_20 * 31.0) + 0.7)))) + (0.15 * cos((s_20 * 59.0)))));
                vec2 _e181 = off_1;
                off_1 = ((_e181 + (ring_1 * hit_7)) + (sh_1 * shud));
                float _e186 = hitz;
                hitz = ((_e186 + hit_7) + shud);
            }
        }
    }
    float _e192 = hitz;
    if ((_e192 <= 1e-5)) {
        StageIn _e195 = o_2;
        return _e195;
    }
    float _e196 = hitz;
    float zoom = (1.0 + (2.2 * _e196));
    vec2 _e202 = o_2.uv;
    vec2 _e211 = off_1;
    vec2 q_19 = ((((_e202 - vec2(0.5)) * vec2(asp, 1.0)) / vec2(zoom)) + _e211);
    o_2.uv = clamp(((q_19 / vec2(asp, 1.0)) + vec2(0.5)), vec2(0.0), vec2(1.0));
    vec2 _e227 = o_2.uv;
    o_2.position = vec4((_e227 * res), in_2.position.zw);
    StageIn _e232 = o_2;
    return _e232;
}

float eq_fall_out(float d_10) {
    return ((0.55 * sqrt(d_10)) + (0.012 * d_10));
}

vec3 eq_crack(vec3 col_3, EqView v_10) {
    bool local_101 = false;
    bool local_102 = false;
    bool local_103 = false;
    bool local_104 = false;
    bool local_105 = false;
    bool local_106 = false;
    bool local_107 = false;
    bool local_108 = false;
    bool local_109 = false;
    bool local_110 = false;
    vec3 o_3 = vec3(0.0);
    float t_20 = v_10.t;
    if (!(v_10.sky)) {
        local_101 = (t_20 < -0.099999964);
    } else {
        local_101 = true;
    }
    bool _e10 = local_101;
    if (!(_e10)) {
        local_102 = (t_20 > 7.7);
    } else {
        local_102 = true;
    }
    bool _e17 = local_102;
    if (_e17) {
        return col_3;
    }
    EqdCtx _e18 = eqd_ctx(v_10);
    EqCfg c_39 = _e18.c;
    vec3 P_3 = (v_10.rel - v_10.O);
    float R_9 = c_39.reach;
    if ((max(abs(P_3.x), abs(P_3.z)) > (((2.2 * R_9) + abs(_e18.cend)) + 40.0))) {
        return col_3;
    }
    vec2 pq = ((floor((P_3.xz * 4.0)) + vec2(0.5)) * 0.25);
    vec2 _e46 = eq_bent(c_39, pq);
    vec2 _e47 = eq_uv(c_39, _e46);
    float _e48 = eq_rim(c_39, _e46);
    EqWhere _e49 = eq_cell(c_39, _e47, _e48);
    if ((_e49.plate < 0)) {
        local_103 = (_e47.x > 0.0);
    } else {
        local_103 = false;
    }
    bool _e59 = local_103;
    if (_e59) {
        local_104 = (_e47.x < _e18.cend);
    } else {
        local_104 = false;
    }
    bool _e66 = local_104;
    if (_e66) {
        local_105 = (abs(_e47.y) < 14.0);
    } else {
        local_105 = false;
    }
    bool main_ext_1 = local_105;
    int kind_5 = (main_ext_1 ? 0 : _e49.kind);
    float e_6 = (main_ext_1 ? abs(_e47.y) : _e49.edge);
    if ((e_6 > 4.0)) {
        return col_3;
    }
    if (!((_e49.plate >= 0))) {
        local_106 = main_ext_1;
    } else {
        local_106 = true;
    }
    bool _e91 = local_106;
    if (!(_e91)) {
        int _e95 = eqd_nb(R_9, _e47, _e49);
        local_107 = (_e95 >= 0);
    } else {
        local_107 = true;
    }
    bool _e99 = local_107;
    if (!(_e99)) {
        return col_3;
    }
    float _e101 = eqd_arrive(_e18, _e47, kind_5);
    float s_21 = (t_20 - (_e101 - EQ_LINE_LEAD));
    float gone = (1.0 - smoothstep((_e101 + 0.5), (_e101 + 1.7), t_20));
    if (!((s_21 <= 0.0))) {
        local_108 = (gone <= 0.0);
    } else {
        local_108 = true;
    }
    bool _e120 = local_108;
    if (_e120) {
        return col_3;
    }
    if (_e18.hon) {
        float _e125 = eqd_land(_e18, pq);
        local_109 = (P_3.y > (_e125 + 3.5));
    } else {
        local_109 = false;
    }
    bool _e130 = local_109;
    if (_e130) {
        return col_3;
    }
    if (!((kind_5 == 0))) {
        local_110 = (kind_5 == 1);
    } else {
        local_110 = true;
    }
    bool _e141 = local_110;
    float along_3 = (_e141 ? _e47.x : _e47.y);
    float _e151 = fvnoise(vec2((along_3 * 0.5), ((float(kind_5) * 3.1) + 1.7)));
    float _e160 = fvnoise(vec2((along_3 * 1.9), (9.0 + float(kind_5))));
    float n_6 = ((0.65 * _e151) + (0.35 * _e160));
    float grow_1 = smoothstep(0.0, 1.3, s_21);
    float hw_2 = (mix(0.2, ((kind_5 == 0) ? 1.7 : 1.1), (grow_1 * grow_1)) * (0.45 + (1.1 * n_6)));
    if ((e_6 > (hw_2 + 1.4))) {
        return col_3;
    }
    float is_main_1 = ((kind_5 == 0) ? 1.0 : 0.0);
    float flick_2 = (0.8 + (0.2 * sin(((t_20 * 9.0) + (along_3 * 0.7)))));
    float body = (1.0 - smoothstep((hw_2 * 0.6), hw_2, e_6));
    float heart = (((exp((-(e_6) / ((0.3 * hw_2) + 0.06))) * is_main_1) * flick_2) * smoothstep(0.15, 0.7, s_21));
    o_3 = mix(col_3, (vec3(0.012, 0.01, 0.01) + (vec3(1.6, 0.48000002, 0.080000006) * heart)), (body * gone));
    float lip_1 = ((((1.0 - smoothstep(hw_2, (hw_2 + 1.4), e_6)) * (1.0 - body)) * is_main_1) * grow_1);
    vec3 _e239 = o_3;
    o_3 = (_e239 + (((vec3(0.22, 0.077, 0.0176) * lip_1) * flick_2) * gone));
    vec3 _e248 = o_3;
    return _e248;
}

EqFallPlate eq_fall_plate(EqCfg c_28, int plate, float t_9) {
    vec3 _e3 = eq_motion(c_28, plate, t_9);
    ivec3 _e4 = eq_offset(c_28, plate);
    vec2 _e14 = eq_rock_dir(c_28, plate);
    vec2 _e16 = eq_mid(c_28, plate);
    return EqFallPlate((vec3(_e4) * ((c_28.rest ? 1.0 : EQ_OFF_SCALE) * _e3.x)), vec4((_e3.z * _e14), _e16));
}

EqFallPlate eq_fall_now(int plate_1) {
    if ((plate_1 < 0)) {
        return EqFallPlate(vec3(0.0), vec4(0.0));
    }
    uint b_24 = (EQ_FP_PORT + (uint(plate_1) * 8u));
    float _e13 = eq_w(b_24);
    float _e16 = eq_w((b_24 + 1u));
    float _e19 = eq_w((b_24 + 2u));
    float _e23 = eq_w((b_24 + 4u));
    float _e26 = eq_w((b_24 + 5u));
    float _e29 = eq_w((b_24 + 6u));
    float _e32 = eq_w((b_24 + 7u));
    return EqFallPlate(vec3(_e13, _e16, _e19), vec4(_e23, _e26, _e29, _e32));
}

vec3 eq_falls(vec3 col0_, vec3 rd_8, float scene_len_3, float t_10, vec3 O, vec2 px_2) {
    bool local_111 = false;
    bool local_112 = false;
    bool local_113 = false;
    vec3 col_4 = vec3(0.0);
    uint i_23 = 0u;
    bool local_114 = false;
    bool local_115 = false;
    bool local_116 = false;
    bool local_117 = false;
    float eg = 0.0;
    int layer = 0;
    float tt = 0.0;
    int it = 0;
    bool local_118 = false;
    bool local_119 = false;
    bool local_120 = false;
    bool local_121 = false;
    float edge = 0.0;
    vec3 wc = vec3(0.0);
    float alpha = 0.0;
    float _e7 = eq_w(EQ_WF);
    uint n_7 = min(uint((_e7 + 0.5)), EQ_WF_MAX);
    if (!((n_7 == 0u))) {
        local_111 = (t_10 >= EQ_LEN);
    } else {
        local_111 = true;
    }
    bool _e21 = local_111;
    if (_e21) {
        return col0_;
    }
    float hd = max(length(rd_8.xz), 1e-5);
    float _e28 = eq_w(4612u);
    float _e30 = eq_w(4613u);
    vec2 mid = (O.xz + vec2(_e28, _e30));
    float _e34 = eq_w(4614u);
    float reach = (_e34 + 80.0);
    if (!(((abs(((mid.x * rd_8.z) - (mid.y * rd_8.x))) / hd) > reach))) {
        if ((dot(mid, rd_8.xz) < 0.0)) {
            local_113 = (length(mid) > reach);
        } else {
            local_113 = false;
        }
        bool _e59 = local_113;
        local_112 = _e59;
    } else {
        local_112 = true;
    }
    bool _e61 = local_112;
    if (_e61) {
        return col0_;
    }
    col_4 = col0_;
    float sy_1 = _group_0_binding_4_fs.sun.y;
    vec3 sunc_1 = ((mix(vec3(1.0, 0.5, 0.25), vec3(1.0, 0.95, 0.86), smoothstep(0.0, 0.45, sy_1)) * 1.2) * smoothstep(-0.06, 0.12, sy_1));
    vec4 _e87 = _group_0_binding_4_fs.sky_color;
    vec3 _e89 = srgb_to_linear(_e87.xyz);
    vec3 amb_1 = ((_e89 * 0.45) + vec3(0.02, 0.022, 0.03));
    vec3 _e101 = srgb_to_linear(vec3(0.15314, 0.28706, 0.55428));
    float _e105 = _group_0_binding_4_fs.view_params.w;
    float _e109 = _group_0_binding_4_fs.resolution.y;
    float pix_1 = (_e105 / _e109);
    float fade_1 = (1.0 - smoothstep(41.0, 49.0, t_10));
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            uint _e946 = i_23;
            i_23 = (_e946 + 1u);
        }
        loop_init_15 = false;
        uint _e118 = i_23;
        if ((_e118 < n_7)) {
        } else {
            break;
        }
        {
            uint _e121 = i_23;
            uint b_25 = (4616u + (_e121 * EQ_WF_STRIDE));
            float _e127 = eq_w((b_25 + 7u));
            float s_22 = (t_10 - _e127);
            if ((s_22 <= 0.0)) {
                continue;
            }
            float _e131 = eq_w(b_25);
            float _e134 = eq_w((b_25 + 1u));
            vec2 a0_1 = vec2(_e131, _e134);
            float _e138 = eq_w((b_25 + 2u));
            float _e141 = eq_w((b_25 + 3u));
            vec2 b0_ = vec2(_e138, _e141);
            vec2 m0_1 = (O.xz + (0.5 * (a0_1 + b0_)));
            float half_ = (0.5 * length((b0_ - a0_1)));
            if (((abs(((m0_1.x * rd_8.z) - (m0_1.y * rd_8.x))) / hd) > (half_ + 78.0))) {
                continue;
            }
            float _e166 = eq_w((b_25 + 6u));
            EqFallPlate _e169 = eq_fall_now(int(roundEven(_e166)));
            float _e172 = eq_w((b_25 + 14u));
            EqFallPlate _e177 = eq_fall_now((int(roundEven(_e172)) - 1));
            vec3 mo = _e169.mo;
            vec4 tl = _e169.tl;
            float _e182 = eq_w((b_25 + 9u));
            float _e185 = eq_w((b_25 + 10u));
            vec2 wa = vec2(_e182, _e185);
            float _e189 = eq_w((b_25 + 11u));
            float _e192 = eq_w((b_25 + 12u));
            vec2 wb_1 = vec2(_e189, _e192);
            float _e197 = eq_w((b_25 + 4u));
            vec3 A = (((O + vec3(a0_1.x, _e197, a0_1.y)) + mo) + vec3(0.0, dot((wa - tl.zw), tl.xy), 0.0));
            float _e213 = eq_w((b_25 + 4u));
            vec3 B = (((O + vec3(b0_.x, _e213, b0_.y)) + mo) + vec3(0.0, dot((wb_1 - tl.zw), tl.xy), 0.0));
            float L_1 = max(length((B.xz - A.xz)), 0.001);
            vec2 e_7 = ((B.xz - A.xz) / vec2(L_1));
            float _e239 = eq_w((b_25 + 8u));
            vec2 nn = (_e239 * vec2(-(e_7.y), e_7.x));
            float dr_2 = dot(rd_8.xz, nn);
            if ((abs(dr_2) < 0.0001)) {
                continue;
            }
            float _e253 = eq_w((b_25 + 5u));
            float foot = (((O.y + _e253) + _e177.mo.y) + dot(((0.5 * (wa + wb_1)) - _e177.tl.zw), _e177.tl.xy));
            float open = smoothstep(0.4, 2.5, ((0.5 * (A.y + B.y)) - foot));
            if ((open <= 0.0)) {
                continue;
            }
            float drop = max(((0.5 * (A.y + B.y)) - foot), 1.0);
            float fall = min(((15.0 * s_22) * s_22), drop);
            float _e293 = eq_w((b_25 + 14u));
            float hot_2 = ((_e293 < 0.5) ? 1.0 : 0.0);
            float _e301 = eq_w((b_25 + 13u));
            uint ew = uint((_e301 + 0.5));
            int ends_1 = int((ew & 3u));
            uint tw_1 = (ew >> 2u);
            vec3 _e329 = srgb_to_linear(((vec3(float(((tw_1 >> 12u) & 63u)), float(((tw_1 >> 6u) & 63u)), float((tw_1 & 63u))) / vec3(63.0)) * 0.62));
            vec3 blue = ((tw_1 > 0u) ? _e329 : _e101);
            float _e335 = eq_w((b_25 + 15u));
            float thick = clamp((_e335 / 3.0), 0.45, 1.3);
            if ((abs(rd_8.y) > 0.0001)) {
                float ys = (0.5 * (A.y + B.y));
                float ts_2 = (ys / rd_8.y);
                if ((ts_2 > 0.0)) {
                    local_114 = (ts_2 <= (scene_len_3 + 0.25));
                } else {
                    local_114 = false;
                }
                bool _e360 = local_114;
                if (_e360) {
                    vec3 Xs = (rd_8 * ts_2);
                    float p_27 = dot((Xs.xz - A.xz), nn);
                    float al_2 = dot((Xs.xz - A.xz), e_7);
                    if ((p_27 > -1.6)) {
                        local_115 = (p_27 < 0.12);
                    } else {
                        local_115 = false;
                    }
                    bool _e377 = local_115;
                    if (_e377) {
                        local_116 = (al_2 > -0.5);
                    } else {
                        local_116 = false;
                    }
                    bool _e383 = local_116;
                    if (_e383) {
                        local_117 = (al_2 < (L_1 + 0.5));
                    } else {
                        local_117 = false;
                    }
                    bool _e390 = local_117;
                    if (_e390) {
                        float aus = mix(wa.x, wb_1.x, clamp((al_2 / L_1), 0.0, 1.0));
                        eg = (smoothstep(-1.6, -0.95, p_27) * open);
                        if (((ends_1 & 1) != 0)) {
                            float _e407 = eg;
                            eg = (_e407 * smoothstep(-0.4, 0.6, al_2));
                        }
                        if (((ends_1 & 2) != 0)) {
                            float _e416 = eg;
                            eg = (_e416 * smoothstep(-0.4, 0.6, (L_1 - al_2)));
                        }
                        float _e430 = fvnoise(vec2((aus * 1.4), ((p_27 * 1.1) - (t_10 * 2.4))));
                        float _e443 = fvnoise(vec2(((aus * 4.0) + 5.0), ((p_27 * 2.6) - (t_10 * 4.2))));
                        float run = ((_e430 * 0.6) + (_e443 * 0.4));
                        float brink = smoothstep(-0.7, 0.05, p_27);
                        vec3 ws = (mix((blue * 1.05), vec3(0.85, 0.88, 0.9), clamp((((0.55 * brink) * smoothstep(0.45, 0.8, run)) + (0.25 * brink)), 0.0, 1.0)) * ((amb_1 * 1.4) + (sunc_1 * 0.75)));
                        vec3 _e473 = col_4;
                        float _e474 = eg;
                        col_4 = mix(_e473, ws, (clamp((_e474 * mix(0.55, 0.9, brink)), 0.0, 1.0) * fade_1));
                    }
                }
            }
            layer = 0;
            bool loop_init_16 = true;
            while(true) {
                if (!loop_init_16) {
                    int _e943 = layer;
                    layer = (_e943 + 1);
                }
                loop_init_16 = false;
                int _e484 = layer;
                if ((_e484 < 2)) {
                } else {
                    break;
                }
                {
                    int _e491 = layer;
                    float off_4 = ((_e491 == 1) ? (0.02 + (0.6 * thick)) : 0.02);
                    int _e500 = layer;
                    float spread_2 = ((_e500 == 1) ? (1.0 + (0.25 * thick)) : 0.8);
                    tt = ((dot(A.xz, nn) + off_4) / dr_2);
                    float _e510 = tt;
                    if ((_e510 <= 0.0)) {
                        continue;
                    }
                    it = 0;
                    bool loop_init_17 = true;
                    while(true) {
                        if (!loop_init_17) {
                            int _e566 = it;
                            it = (_e566 + 1);
                        }
                        loop_init_17 = false;
                        int _e515 = it;
                        if ((_e515 < 4)) {
                        } else {
                            break;
                        }
                        {
                            float _e518 = tt;
                            vec3 X_1 = (rd_8 * _e518);
                            float al_3 = clamp((dot((X_1.xz - A.xz), e_7) / L_1), 0.0, 1.0);
                            float d_25 = max((mix(A.y, B.y, al_3) - X_1.y), 0.0);
                            float _e540 = eq_fall_out(d_25);
                            float f_20 = ((dot((X_1.xz - A.xz), nn) - off_4) - (spread_2 * _e540));
                            float slope = (dr_2 + ((spread_2 * ((0.275 / sqrt((d_25 + 0.08))) + 0.012)) * rd_8.y));
                            float _e554 = tt;
                            tt = (_e554 - (f_20 / ((abs(slope) < 0.05) ? (sign((slope + 1e-6)) * 0.05) : slope)));
                        }
                    }
                    float _e569 = tt;
                    if (!((_e569 <= 0.0))) {
                        float _e575 = tt;
                        local_118 = (_e575 > (scene_len_3 + 0.25));
                    } else {
                        local_118 = true;
                    }
                    bool _e580 = local_118;
                    if (_e580) {
                        continue;
                    }
                    float _e581 = tt;
                    vec3 X_2 = (rd_8 * _e581);
                    float along_4 = dot((X_2.xz - A.xz), e_7);
                    float top_1 = mix(A.y, B.y, clamp((along_4 / L_1), 0.0, 1.0));
                    float d_26 = (top_1 - X_2.y);
                    if (!((along_4 < -0.6))) {
                        local_119 = (along_4 > (L_1 + 0.6));
                    } else {
                        local_119 = true;
                    }
                    bool _e605 = local_119;
                    if (!(_e605)) {
                        local_120 = (d_26 < -0.05);
                    } else {
                        local_120 = true;
                    }
                    bool _e612 = local_120;
                    if (!(_e612)) {
                        local_121 = (d_26 > fall);
                    } else {
                        local_121 = true;
                    }
                    bool _e618 = local_121;
                    if (_e618) {
                        continue;
                    }
                    int _e626 = layer;
                    float au = (mix(wa.x, wb_1.x, clamp((along_4 / L_1), 0.0, 1.0)) + (float(_e626) * 3.7));
                    uint _e633 = i_23;
                    float _e638 = fvnoise(vec2((d_26 * 0.08), (float(_e633) * 3.0)));
                    uint _e648 = i_23;
                    float _e653 = fvnoise(vec2(((d_26 * 0.5) - (t_10 * 3.0)), (float(_e648) * 7.0)));
                    float rag = (((0.5 + (0.9 * _e638)) + (0.5 * (_e653 - 0.5))) + (0.01 * d_26));
                    edge = 1.0;
                    if (((ends_1 & 1) != 0)) {
                        float _e668 = edge;
                        edge = (_e668 * smoothstep(-0.4, rag, along_4));
                    }
                    if (((ends_1 & 2) != 0)) {
                        float _e676 = edge;
                        edge = (_e676 * smoothstep(-0.4, rag, (L_1 - along_4)));
                    }
                    int _e686 = layer;
                    float q_20 = ((4.0 * sqrt(max(d_26, 0.0))) - (t_10 * (5.5 - (0.8 * float(_e686)))));
                    float _e694 = tt;
                    float fine_1 = clamp((1.5 - ((_e694 * pix_1) * 3.0)), 0.0, 1.0);
                    float _e706 = fvnoise(vec2((au * 0.9), (q_20 * 0.35)));
                    float _e714 = fvnoise(vec2(((au * 2.6) + 7.0), (q_20 * 0.9)));
                    float _e722 = fvnoise(vec2(((au * 6.0) + 3.0), (q_20 * 2.2)));
                    float st3_ = (_e722 * fine_1);
                    float strand = (((0.5 * _e706) + (0.32 * _e714)) + (0.18 * (st3_ + (0.5 * (1.0 - fine_1)))));
                    float broken = (smoothstep(4.0, 60.0, d_26) * (1.1 - (0.4 * thick)));
                    float body_1 = smoothstep((0.2 + (0.3 * broken)), (0.55 + (0.3 * broken)), (strand + (0.25 * (1.0 - smoothstep(0.0, 3.0, d_26)))));
                    float foam = (((smoothstep(5.0, 36.0, d_26) * smoothstep(0.5, 0.78, strand)) + ((0.35 * smoothstep(0.7, 0.9, st3_)) * smoothstep(1.0, 8.0, d_26))) + ((0.5 * (1.0 - smoothstep(0.0, 0.9, d_26))) * smoothstep(0.4, 0.75, _e714)));
                    float lip_2 = (1.0 - smoothstep(0.0, 1.2, d_26));
                    int _e800 = layer;
                    wc = (mix(((blue * mix(0.72, 1.02, lip_2)) * ((_e800 == 1) ? 1.0 : 0.8)), vec3(0.765, 0.792, 0.80999994), clamp(foam, 0.0, 1.0)) * ((amb_1 * 1.4) + (sunc_1 * 0.75)));
                    float low = (1.0 - smoothstep(0.0, 26.0, (drop - d_26)));
                    vec3 _e826 = wc;
                    wc = (_e826 + (((vec3(0.11, 0.0374, 0.0088) * low) * low) * hot_2));
                    int _e835 = layer;
                    float _e843 = edge;
                    alpha = ((mix(0.22, ((_e835 == 1) ? 0.9 : 0.8), body_1) * _e843) * open);
                    float _e847 = alpha;
                    alpha = ((_e847 * smoothstep(fall, ((fall - 6.0) - (4.0 * _e706)), (d_26 + ((fall >= drop) ? 6.0 : 0.0)))) * (1.0 - (0.45 * smoothstep(40.0, 110.0, d_26))));
                    vec3 _e868 = col_4;
                    vec3 _e869 = wc;
                    float _e870 = alpha;
                    col_4 = mix(_e868, _e869, (clamp(_e870, 0.0, 1.0) * fade_1));
                    int _e874 = layer;
                    if ((_e874 == 1)) {
                        float reached = smoothstep((drop - 2.0), drop, fall);
                        float up_4 = (drop - d_26);
                        float _e905 = fvnoise(vec2(((au * 0.35) + (t_10 * 0.4)), ((up_4 * 0.3) - (t_10 * 1.6))));
                        float churn = ((reached * (1.0 - smoothstep(0.0, (((hot_2 > 0.5) ? 10.0 : 5.0) + (5.0 * _e714)), up_4))) * (0.45 + (0.55 * _e905)));
                        vec3 mc = ((vec3(0.8, 0.83, 0.86) * ((amb_1 * 1.6) + (sunc_1 * 0.6))) + (vec3(0.045, 0.015000001, 0.0045000003) * hot_2));
                        vec3 _e927 = col_4;
                        float _e932 = edge;
                        col_4 = mix(_e927, mc, (((clamp(((churn * mix(0.6, 0.85, hot_2)) * _e932), 0.0, 1.0) * fade_1) * open) * min((thick + 0.3), 1.0)));
                    }
                }
            }
        }
    }
    vec3 _e949 = col_4;
    return _e949;
}

float eqe_env(float t_11) {
    bool local_122 = false;
    if (!((t_11 < EQE_ON))) {
        local_122 = (t_11 >= EQE_DEAD);
    } else {
        local_122 = true;
    }
    bool _e9 = local_122;
    if (_e9) {
        return 0.0;
    }
    float base_4 = mix(1.0, EQE_LOW, smoothstep(EQE_FULL, EQE_SPATTER, t_11));
    float s_23 = (smoothstep(EQ_AFTER, 25.9, t_11) * (1.0 - smoothstep(26.6, 27.4, t_11)));
    return (mix(base_4, EQE_SURGE, s_23) * (1.0 - smoothstep(EQE_DIE, EQE_DEAD, t_11)));
}

float eqe_out(float t_12) {
    return (1.0 - smoothstep(29.9, 30.45, t_12));
}

EqeCtx eqe_ctx(EqView v_11) {
    EqeCtx x_15 = EqeCtx(false, 0.0, vec3(0.0), vec2(0.0), vec2(0.0), vec2(0.0), 0u, 0u, vec2(0.0), vec2(0.0), vec2(0.0), 0.0, vec3(0.0), 0.0, 0u);
    bool local_123 = false;
    bool local_124 = false;
    x_15.on = false;
    x_15.t = v_11.t;
    if (!((v_11.t < EQE_ON))) {
        local_123 = (v_11.t >= EQE_END);
    } else {
        local_123 = true;
    }
    bool _e16 = local_123;
    if (!(_e16)) {
        float _e21 = eq_w(EQE);
        local_124 = (_e21 < 0.5);
    } else {
        local_124 = true;
    }
    bool _e25 = local_124;
    if (_e25) {
        EqeCtx _e26 = x_15;
        return _e26;
    }
    EqCfg _e27 = eq_cfg();
    float _e30 = eq_w(8193u);
    x_15.n = min(uint((_e30 + 0.5)), EQE_VENTS);
    uint _e37 = x_15.n;
    if ((_e37 < 2u)) {
        EqeCtx _e40 = x_15;
        return _e40;
    }
    x_15.on = true;
    float _e45 = eq_w(8194u);
    x_15.nb = min(uint((_e45 + 0.5)), EQE_BOMBS);
    x_15.O = v_11.O;
    x_15.fdir = _e27.fdir;
    x_15.perp = vec2(-(_e27.fdir.y), _e27.fdir.x);
    x_15.shift = _e27.shift;
    float _e66 = eq_w(8195u);
    float _e68 = eq_w(8196u);
    x_15.v = vec2(_e66, _e68);
    float _e72 = eq_w(8197u);
    float _e74 = eq_w(8198u);
    x_15.y = (EQD_STILL_LAND ? vec2(0.0) : vec2(_e72, _e74));
    float _e82 = eq_w(8199u);
    x_15.hmax = _e82;
    float _e85 = eq_w(8200u);
    float _e87 = eq_w(8201u);
    x_15.u = vec2(_e85, _e87);
    vec2 _e94 = x_15.fdir;
    float _e98 = x_15.shift.x;
    vec2 _e107 = x_15.perp;
    float _e111 = x_15.shift.y;
    x_15.ro = vec3((dot(-(v_11.O.xz), _e94) - _e98), -(v_11.O.y), (dot(-(v_11.O.xz), _e107) - _e111));
    float _e116 = eqe_out(v_11.t);
    x_15.fade = _e116;
    x_15.seed = _e27.seed;
    EqeCtx _e119 = x_15;
    return _e119;
}

vec3 eqe_dir(EqeCtx x_16, vec3 rd_9) {
    return vec3(dot(rd_9.xz, x_16.fdir), rd_9.y, dot(rd_9.xz, x_16.perp));
}

vec3 eqe_world(EqeCtx x_17, vec3 f_9) {
    vec2 p_28 = ((x_17.fdir * (f_9.x + x_17.shift.x)) + (x_17.perp * (f_9.z + x_17.shift.y)));
    return (x_17.O + vec3(p_28.x, f_9.y, p_28.y));
}

float eqe_base(uint b_10) {
    float _e3 = eq_w((b_10 + 2u));
    return (EQD_STILL_LAND ? 0.0 : _e3);
}

vec2 eqe_box(vec3 ro, vec3 rd_10, vec3 lo_2, vec3 hi_2) {
    vec3 inv_4 = (vec3(1.0) / mix(rd_10, vec3(1e-6), lessThan(abs(rd_10), vec3(1e-6))));
    vec3 a_32 = ((lo_2 - ro) * inv_4);
    vec3 b_26 = ((hi_2 - ro) * inv_4);
    vec3 tn_2 = min(a_32, b_26);
    vec3 tf_2 = max(a_32, b_26);
    return vec2(max(max(tn_2.x, tn_2.y), max(tn_2.z, 0.0)), min(tf_2.x, min(tf_2.y, tf_2.z)));
}

ivec2 eqe_span(EqeCtx x_18, vec3 rf, float ta_1, float tb) {
    float k_30 = (float((x_18.n - 1u)) / max((x_18.u.y - x_18.u.x), 1.0));
    float ua = (((x_18.ro.x + (rf.x * ta_1)) - x_18.u.x) * k_30);
    float ub_1 = (((x_18.ro.x + (rf.x * tb)) - x_18.u.x) * k_30);
    int last_1 = (int(x_18.n) - 1);
    return ivec2(min(max((int(floor(min(ua, ub_1))) - 3), 0), last_1), min(max((int(ceil(max(ua, ub_1))) + 3), 0), last_1));
}

float eqe_ton(uint b_11) {
    float _e4 = eq_w((b_11 + 5u));
    return (EQE_ON + (abs(_e4) / EQE_V));
}

vec3 eqe_calve(float u_10) {
    vec3 r_5 = vec3(0.0);
    uint k_22 = 0u;
    bool local_125 = false;
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            uint _e41 = k_22;
            k_22 = (_e41 + 1u);
        }
        loop_init_18 = false;
        uint _e6 = k_22;
        if ((_e6 < EQE_CALVES)) {
        } else {
            break;
        }
        {
            uint _e10 = k_22;
            uint b_27 = (EQE_CALVE + (_e10 * EQE_CALVE_W));
            float _e16 = eq_w((b_27 + 1u));
            float _e19 = eq_w(b_27);
            float w_17 = (1.0 - smoothstep(_e16, (_e16 + EQE_CALVE_EDGE), abs((u_10 - _e19))));
            if ((_e16 > 0.0)) {
                float _e30 = r_5.x;
                local_125 = (w_17 > _e30);
            } else {
                local_125 = false;
            }
            bool _e33 = local_125;
            if (_e33) {
                float _e36 = eq_w((b_27 + 2u));
                float _e39 = eq_w((b_27 + 3u));
                r_5 = vec3(w_17, _e36, _e39);
            }
        }
    }
    vec3 _e44 = r_5;
    return _e44;
}

float eqe_calve_p(float env, float t_13, vec3 cv) {
    bool local_126 = false;
    if (!((cv.x <= 0.0))) {
        local_126 = (cv.z <= 0.0);
    } else {
        local_126 = true;
    }
    bool _e13 = local_126;
    if (_e13) {
        return env;
    }
    float lull = (smoothstep((cv.y - EQE_CALVE_PRE), cv.y, t_13) * (1.0 - smoothstep(((cv.y + EQE_CALVE_IN) - 0.2), ((cv.y + EQE_CALVE_IN) + 0.1), t_13)));
    float burst = (smoothstep(((cv.y + EQE_CALVE_IN) - 0.1), ((cv.y + EQE_CALVE_IN) + 0.15), t_13) * (1.0 - smoothstep((cv.z + EQE_CALVE_UNDER), ((cv.z + EQE_CALVE_UNDER) + EQE_CALVE_FADE), t_13)));
    float cap_1 = (EQE_SURGE * (1.0 - smoothstep(26.6, 27.4, t_13)));
    return max((env * (1.0 - ((0.85 * cv.x) * lull))), ((cv.x * burst) * cap_1));
}

uint eqe_vent_h(EqeCtx x_19, int i_24) {
    uint _e9 = pcg((x_19.seed ^ ((uint(i_24) * 2654435769u) + 81u)));
    return _e9;
}

float eqe_vent_p(float env_1, float te, float ton, uint hv, vec3 cv_1) {
    float _e5 = eqe_calve_p(env_1, te, cv_1);
    float e_8 = (_e5 * smoothstep(0.0, 0.35, (te - ton)));
    if ((e_8 <= 0.0)) {
        return 0.0;
    }
    float p1_ = (float((hv & 255u)) * 0.024639942);
    float p2_ = (float(((hv >> 8u) & 255u)) * 0.024639942);
    float w1_ = (0.9 + (float(((hv >> 16u) & 255u)) * 0.003921569));
    float w2_ = (2.3 + (float((hv >> 24u)) * 0.0070588235));
    return (e_8 * ((0.82 + (0.11 * sin(((te * w1_) + p1_)))) + (0.07 * sin(((te * w2_) + p2_)))));
}

vec3 eqe_hot(float k_23) {
    vec3 a_33 = vec3(0.36, 0.045, 0.01);
    vec3 b_28 = vec3(0.9, 0.17, 0.02);
    vec3 c_40 = vec3(1.2, 0.42, 0.045);
    vec3 d_27 = vec3(1.35, 0.68, 0.11);
    return mix(mix(a_33, b_28, smoothstep(0.0, 0.35, k_23)), mix(c_40, d_27, smoothstep(0.65, 1.0, k_23)), smoothstep(0.3, 0.7, k_23));
}

float eqe_reach(float H_3) {
    return (3.1 + (1.9 * sqrt(((2.0 * H_3) / EQE_G))));
}

float eqe_reach_at(float R_4, float H_4, float y) {
    return mix(R_4, 5.3, clamp((y / (0.7 * H_4)), 0.0, 1.0));
}

vec4 eqe_cube(vec3 C, vec3 rd_11, vec3 inv, float hs_1) {
    bool local_127 = false;
    vec3 m_10 = (inv * C);
    vec3 k_31 = (abs(inv) * hs_1);
    vec3 t1_1 = (m_10 - k_31);
    vec3 t2_ = (m_10 + k_31);
    float tn_3 = max(max(t1_1.x, t1_1.y), t1_1.z);
    float tf_3 = min(min(t2_.x, t2_.y), t2_.z);
    if (!((tn_3 > tf_3))) {
        local_127 = (tn_3 <= 0.0);
    } else {
        local_127 = true;
    }
    bool _e26 = local_127;
    if (_e26) {
        return vec4(0.0, 0.0, 0.0, -1.0);
    }
    return vec4(((-(sign(rd_11)) * step(t1_1.yzx, t1_1.xyz)) * step(t1_1.zxy, t1_1.xyz)), tn_3);
}

vec4 eqe_shade(EqeHit hit_3, vec3 rd_12, float fine) {
    vec3 n_8 = hit_3.n;
    vec3 q_21 = (hit_3.lp + vec3(hit_3.hs));
    vec2 uv_8 = ((abs(n_8.x) > 0.5) ? q_21.zy : ((abs(n_8.y) > 0.5) ? q_21.xz : q_21.xy));
    vec2 tx = floor((uv_8 * 16.0));
    float fseed = (float((hit_3.h & 4095u)) + (7.0 * ((n_8.x + (2.0 * n_8.y)) + (3.0 * n_8.z))));
    float _e43 = fh21_((tx + vec2(fseed, 3.0)));
    float _e50 = fh21_((floor((tx * 0.25)) + vec2(11.0, fseed)));
    float vein = mix(0.5, ((0.62 * _e43) + (0.38 * _e50)), fine);
    float heat = hit_3.heat;
    float crust = (0.92 * (1.0 - smoothstep(0.08, 0.6, heat)));
    float dark = ((mix(0.5, ((0.7 * _e43) + (0.3 * _e50)), max(fine, 0.35)) < crust) ? 1.0 : 0.0);
    vec3 _e85 = eqe_hot(clamp((heat * (0.78 + (0.5 * vein))), 0.0, 1.0));
    vec3 hot_3 = (_e85 * (0.8 + (0.45 * vein)));
    float sy_2 = _group_0_binding_4_fs.sun.y;
    vec3 sunc_2 = (mix(vec3(1.0, 0.5, 0.25), vec3(1.0, 0.95, 0.86), smoothstep(0.0, 0.45, sy_2)) * smoothstep(-0.06, 0.12, sy_2));
    vec4 _e113 = _group_0_binding_4_fs.sky_color;
    vec3 _e115 = srgb_to_linear(_e113.xyz);
    vec3 amb_2 = ((_e115 * 0.45) + vec3(0.02));
    float face_1 = ((abs(n_8.y) > 0.5) ? ((n_8.y > 0.0) ? 1.0 : 0.5) : ((abs(n_8.x) > 0.5) ? 0.6 : 0.8));
    vec4 _e150 = _group_0_binding_4_fs.sun;
    vec3 rock_1 = ((vec3(0.085, 0.07, 0.072) * (0.75 + (0.5 * _e50))) * ((face_1 * (amb_2 + ((sunc_2 * max(dot(n_8, normalize(_e150.xyz)), 0.0)) * 0.9))) + ((vec3(1.0, 0.34, 0.06) * (0.25 + (0.75 * max(-(n_8.y), 0.0)))) * 0.9)));
    vec3 _e179 = eqe_hot(0.0);
    return vec4(mix(hot_3, (rock_1 + ((_e179 * 0.5) * smoothstep(0.0, 0.3, heat))), dark), ((1.0 - dark) * smoothstep(0.05, 0.45, heat)));
}

EqeHit eqe_clots(EqeCtx x_20, vec3 rd_13, float tmax_1, float wide) {
    EqeHit hit_4 = EqeHit(0.0, vec3(0.0), vec3(0.0), 0.0, 0.0, 0u);
    float best = 0.0;
    float envq[6] = float[6](0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    int j_3 = 0;
    uint evals = 0u;
    int q_9 = 0;
    bool local_128 = false;
    bool local_129 = false;
    bool local_130 = false;
    float sq[6] = float[6](0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    int j_4 = 0;
    uint k_24 = 0u;
    bool local_131 = false;
    bool local_132 = false;
    bool local_133 = false;
    bool local_134 = false;
    bool local_135 = false;
    uint m_2 = 0u;
    bool local_136 = false;
    hit_4.t = -1.0;
    bool flag = (wide >= 0.0);
    vec3 _e9 = eqe_dir(x_20, rd_13);
    vec2 _e39 = eqe_box(x_20.ro, _e9, vec3((x_20.u.x - 8.0), (x_20.y.x - 0.8), (x_20.v.x - 8.0)), vec3((x_20.u.y + 8.0), ((x_20.y.y + x_20.hmax) + 2.0), (x_20.v.y + 8.0)));
    if ((min(_e39.y, tmax_1) <= _e39.x)) {
        EqeHit _e44 = hit_4;
        return _e44;
    }
    best = tmax_1;
    ivec2 _e49 = eqe_span(x_20, _e9, _e39.x, min(_e39.y, tmax_1));
    int cnt_1 = ((_e49.y - _e49.x) + 1);
    float hd2_ = max(((_e9.x * _e9.x) + (_e9.z * _e9.z)), 1e-8);
    vec3 inv_5 = (vec3(1.0) / mix(rd_13, vec3(1e-6), lessThan(abs(rd_13), vec3(1e-6))));
    float tq_2 = floor((x_20.t / EQE_Q));
    bool loop_init_19 = true;
    while(true) {
        if (!loop_init_19) {
            int _e92 = j_3;
            j_3 = (_e92 + 1);
        }
        loop_init_19 = false;
        int _e81 = j_3;
        if ((_e81 < 6)) {
        } else {
            break;
        }
        {
            int _e84 = j_3;
            int _e86 = j_3;
            float _e91 = eqe_env(((tq_2 - float(_e86)) * EQE_Q));
            envq[_e84] = _e91;
        }
    }
    float beat = (x_20.t / EQE_P);
    float _e99 = eqe_reach(x_20.hmax);
    bool loop_init_20 = true;
    while(true) {
        if (!loop_init_20) {
            int _e582 = q_9;
            q_9 = (_e582 + 1);
        }
        loop_init_20 = false;
        int _e104 = q_9;
        if ((_e104 < 64)) {
        } else {
            break;
        }
        {
            int _e107 = q_9;
            if (!((_e107 >= cnt_1))) {
                uint _e112 = evals;
                local_128 = (_e112 >= EQE_EVALS);
            } else {
                local_128 = true;
            }
            bool _e116 = local_128;
            if (_e116) {
                break;
            }
            int _e118 = q_9;
            int _e121 = q_9;
            int i_37 = ((_e9.x >= 0.0) ? (_e49.x + _e121) : (_e49.y - _e118));
            uint b_29 = (8208u + (uint(i_37) * EQE_VENT_W));
            float _e132 = eq_w(b_29);
            float du_1 = (_e132 - x_20.ro.x);
            float _e138 = eq_w((b_29 + 1u));
            float dv_2 = (_e138 - x_20.ro.z);
            float tca_1 = (((du_1 * _e9.x) + (dv_2 * _e9.z)) / hd2_);
            float pad = (flag ? (1.0 + (max(tca_1, 0.0) * wide)) : 0.0);
            float d2_ = (((du_1 * du_1) + (dv_2 * dv_2)) - ((tca_1 * tca_1) * hd2_));
            if ((d2_ > ((_e99 + pad) * (_e99 + pad)))) {
                continue;
            }
            float _e165 = eqe_ton(b_29);
            if ((x_20.t <= _e165)) {
                continue;
            }
            float _e170 = eq_w((b_29 + 3u));
            float _e171 = eqe_reach(_e170);
            float R_10 = (_e171 + pad);
            if ((d2_ > (R_10 * R_10))) {
                continue;
            }
            float hc = sqrt((((R_10 * R_10) - d2_) / hd2_));
            float ta_5 = max((tca_1 - hc), 0.0);
            float _e183 = best;
            float te1_ = min((tca_1 + hc), _e183);
            if ((te1_ <= ta_5)) {
                continue;
            }
            float _e186 = eqe_base(b_29);
            float ya_1 = ((x_20.ro.y + (_e9.y * ta_5)) - _e186);
            float yb = ((x_20.ro.y + (_e9.y * te1_)) - _e186);
            float ylo = ((min(ya_1, yb) - 1.6) - pad);
            float yhi = ((max(ya_1, yb) + 1.6) + pad);
            float _e208 = eqe_reach_at((R_10 - pad), _e170, ylo);
            float Rh = (_e208 + pad);
            if (!((yhi < -0.8))) {
                local_129 = (ylo > (_e170 + 1.0));
            } else {
                local_129 = true;
            }
            bool _e219 = local_129;
            if (!(_e219)) {
                local_130 = (d2_ > (Rh * Rh));
            } else {
                local_130 = true;
            }
            bool _e226 = local_130;
            if (_e226) {
                continue;
            }
            uint _e227 = evals;
            evals = (_e227 + 1u);
            float _e230 = eq_w(b_29);
            float _e233 = eq_w((b_29 + 1u));
            vec3 _e235 = eqe_world(x_20, vec3(_e230, _e186, _e233));
            uint _e236 = eqe_vent_h(x_20, i_37);
            sq = float[6](0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
            float _e239 = eq_w(b_29);
            vec3 _e240 = eqe_calve(_e239);
            j_4 = 0;
            bool loop_init_21 = true;
            while(true) {
                if (!loop_init_21) {
                    int _e258 = j_4;
                    j_4 = (_e258 + 1);
                }
                loop_init_21 = false;
                int _e243 = j_4;
                if ((_e243 < 6)) {
                } else {
                    break;
                }
                {
                    int _e246 = j_4;
                    int _e248 = j_4;
                    float _e250 = envq[_e248];
                    int _e251 = j_4;
                    float _e256 = eqe_vent_p(_e250, ((tq_2 - float(_e251)) * EQE_Q), _e165, _e236, _e240);
                    sq[_e246] = sqrt(_e256);
                }
            }
            float Vm = sqrt((90.0 * _e170));
            float vph = (float((_e236 & 1023u)) * 0.0009775171);
            k_24 = 0u;
            bool loop_init_22 = true;
            while(true) {
                if (!loop_init_22) {
                    uint _e579 = k_24;
                    k_24 = (_e579 + 1u);
                }
                loop_init_22 = false;
                uint _e271 = k_24;
                if ((_e271 < 36u)) {
                } else {
                    break;
                }
                {
                    uint _e274 = k_24;
                    float slot_2 = float((_e274 / EQE_GENS));
                    float cq = (beat - fract(((slot_2 * 0.618034) + vph)));
                    uint _e284 = k_24;
                    float cy = (floor(cq) - float((_e284 % EQE_GENS)));
                    float a_34 = ((cq - cy) * EQE_P);
                    float rS = sq[uint(clamp((tq_2 - floor(((x_20.t - a_34) / EQE_Q))), 0.0, 5.0))];
                    float r0_3 = fract(((slot_2 * 0.7548777) + (3.0 * vph)));
                    float f_21 = (0.7 + ((0.3 * r0_3) * (1.35 - (0.35 * r0_3))));
                    float Vf = ((Vm * f_21) * rS);
                    float fall_1 = ((22.5 * a_34) * a_34);
                    if (!((rS < 0.06))) {
                        local_131 = (((Vf * a_34) - fall_1) < ylo);
                    } else {
                        local_131 = true;
                    }
                    bool _e333 = local_131;
                    if (!(_e333)) {
                        local_132 = ((((0.9 * Vf) * a_34) - fall_1) > yhi);
                    } else {
                        local_132 = true;
                    }
                    bool _e343 = local_132;
                    if (_e343) {
                        continue;
                    }
                    uint _e344 = k_24;
                    uint _e350 = pcg((_e236 + ((_e344 / EQE_GENS) * 2246822507u)));
                    uint _e356 = pcg((_e350 ^ (uint(int(cy)) * 3266489909u)));
                    float V_1 = (Vf * (0.9 + ((0.1 * float((_e356 & 255u))) * 0.003921569)));
                    if (!(((a_34 * EQE_G) >= (2.0 * V_1)))) {
                        local_133 = (float(((_e356 >> 8u) & 255u)) > (255.0 * (0.3 + ((0.7 * rS) * rS))));
                    } else {
                        local_133 = true;
                    }
                    bool _e389 = local_133;
                    if (_e389) {
                        continue;
                    }
                    vec2 dir_2 = ((vec2(float(((_e356 >> 16u) & 255u)), float((_e356 >> 24u))) * 0.007843138) - vec2(1.0));
                    vec2 lat = (dir_2 * (2.0 - (1.5 * f_21)));
                    vec3 C_1 = (_e235 + vec3(((dir_2.x * 0.6) + (lat.x * a_34)), ((V_1 * a_34) - fall_1), ((dir_2.y * 0.6) + (lat.y * a_34))));
                    uint big_1 = (_e350 & 3u);
                    float hs_2 = ((big_1 < 2u) ? 0.5 : ((big_1 == 2u) ? 0.375 : 0.25));
                    uint cn = (1u + (((_e350 >> 2u) & 3u) % 3u));
                    float rb = (hs_2 * ((cn > 1u) ? 3.8 : 1.75));
                    float tc_3 = dot(C_1, rd_13);
                    float rr_1 = (rb + pad);
                    if (!(((dot(C_1, C_1) - (tc_3 * tc_3)) > (rr_1 * rr_1)))) {
                        float _e461 = best;
                        local_134 = ((tc_3 - rr_1) > _e461);
                    } else {
                        local_134 = true;
                    }
                    bool _e464 = local_134;
                    if (!(_e464)) {
                        local_135 = ((tc_3 + rr_1) < 0.0);
                    } else {
                        local_135 = true;
                    }
                    bool _e472 = local_135;
                    if (_e472) {
                        continue;
                    }
                    if (flag) {
                        hit_4.t = 1.0;
                        EqeHit _e475 = hit_4;
                        return _e475;
                    }
                    m_2 = 0u;
                    bool loop_init_23 = true;
                    while(true) {
                        if (!loop_init_23) {
                            uint _e576 = m_2;
                            m_2 = (_e576 + 1u);
                        }
                        loop_init_23 = false;
                        uint _e478 = m_2;
                        if ((_e478 < cn)) {
                        } else {
                            break;
                        }
                        {
                            uint _e482 = m_2;
                            uint ax_2 = ((_e350 >> (4u + (2u * _e482))) & 3u);
                            uint _e491 = m_2;
                            float sg = ((2.0 * hs_2) * ((((_e350 >> (8u + _e491)) & 1u) == 0u) ? 1.0 : -1.0));
                            uint _e518 = m_2;
                            uint _e522 = m_2;
                            vec3 off_5 = ((_e522 > 0u) ? ((_e518 == 2u) ? vec3(0.0, sg, 0.0) : (((ax_2 & 1u) == 1u) ? vec3(0.0, 0.0, sg) : vec3(sg, 0.0, 0.0))) : vec3(0.0));
                            vec4 _e527 = eqe_cube((C_1 + off_5), rd_13, inv_5, hs_2);
                            if (!((_e527.w <= 0.0))) {
                                float _e535 = best;
                                local_136 = (_e527.w >= _e535);
                            } else {
                                local_136 = true;
                            }
                            bool _e538 = local_136;
                            if (_e538) {
                                continue;
                            }
                            best = _e527.w;
                            hit_4.t = _e527.w;
                            hit_4.n = _e527.xyz;
                            hit_4.lp = (((rd_13 * _e527.w) - C_1) - off_5);
                            hit_4.hs = hs_2;
                            float cool = (1.0 - clamp((a_34 / ((1.8 + (4.5 * hs_2)) * (0.75 + ((0.5 * float(((_e350 >> 12u) & 255u))) * 0.003921569)))), 0.0, 1.0));
                            hit_4.heat = (cool * sqrt(cool));
                            uint _e574 = m_2;
                            hit_4.h = (_e356 + _e574);
                        }
                    }
                }
            }
        }
    }
    EqeHit _e585 = hit_4;
    return _e585;
}

vec3 eqe_bomb_at(uint b_12, float s_6) {
    float _e4 = eq_w((b_12 + 3u));
    float y0_1 = (EQD_STILL_LAND ? 1.0 : _e4);
    float _e10 = eq_w((b_12 + 1u));
    float _e13 = eq_w((b_12 + 4u));
    float _e18 = eq_w((b_12 + 6u));
    float _e27 = eq_w((b_12 + 2u));
    float _e30 = eq_w((b_12 + 5u));
    return vec3((_e10 + (_e13 * s_6)), ((y0_1 + (_e18 * s_6)) - ((13.0 * s_6) * s_6)), (_e27 + (_e30 * s_6)));
}

float eqe_bomb_live(uint b_13) {
    float _e3 = eq_w((b_13 + 7u));
    return (_e3 + 0.7);
}

bool eqe_bombs_near(EqeCtx x_21, vec3 rd_14) {
    bool local_137 = false;
    if (!((x_21.nb == 0u))) {
        local_137 = (x_21.t > 31.5);
    } else {
        local_137 = true;
    }
    bool _e12 = local_137;
    if (_e12) {
        return false;
    }
    vec3 _e15 = eqe_dir(x_21, rd_14);
    vec2 _e42 = eqe_box(x_21.ro, _e15, vec3((x_21.u.x - 45.0), (x_21.y.x - 4.0), (x_21.v.x - 85.0)), vec3((x_21.u.y + 45.0), (x_21.y.y + 175.0), (x_21.v.y + 85.0)));
    return (_e42.y > _e42.x);
}

float eqe_bomb_mask(EqeCtx x_22, vec3 rd_15, float spread_1) {
    float m_3 = 0.0;
    uint j_5 = 0u;
    bool local_138 = false;
    bool local_139 = false;
    bool near_1 = false;
    bool local_140 = false;
    bool local_141 = false;
    bool _e5 = eqe_bombs_near(x_22, rd_15);
    if (!(_e5)) {
        float _e7 = m_3;
        return _e7;
    }
    vec3 _e8 = eqe_dir(x_22, rd_15);
    bool loop_init_24 = true;
    while(true) {
        if (!loop_init_24) {
            uint _e147 = j_5;
            j_5 = (_e147 + 1u);
        }
        loop_init_24 = false;
        uint _e11 = j_5;
        if ((_e11 < EQE_BOMBS)) {
        } else {
            break;
        }
        {
            uint _e14 = j_5;
            if ((_e14 >= x_22.nb)) {
                break;
            }
            uint _e18 = j_5;
            uint b_30 = (8592u + (_e18 * EQE_BOMB_W));
            float _e23 = eq_w(b_30);
            float s_24 = (x_22.t - _e23);
            if ((s_24 <= 0.0)) {
                break;
            }
            float _e29 = eq_w((b_30 + 7u));
            if ((s_24 > ((_e29 + 0.7) + EQE_SPLAT))) {
                continue;
            }
            vec3 _e39 = eqe_bomb_at(b_30, max((s_24 - 0.15), 0.0));
            vec3 M = (_e39 - x_22.ro);
            float tc_4 = dot(M, _e8);
            float _e45 = eq_w((b_30 + 4u));
            float _e48 = eq_w((b_30 + 5u));
            float _e53 = eq_w((b_30 + 6u));
            float r_14 = ((2.4 + (0.17 * (length(vec2(_e45, _e48)) + abs((_e53 - (EQE_BOMB_G * s_24)))))) + (max(tc_4, 0.0) * spread_1));
            if ((s_24 <= (_e29 + 0.7))) {
                local_138 = (tc_4 > -(r_14));
            } else {
                local_138 = false;
            }
            bool _e75 = local_138;
            if (_e75) {
                local_139 = ((dot(M, M) - (tc_4 * tc_4)) < (r_14 * r_14));
            } else {
                local_139 = false;
            }
            bool _e84 = local_139;
            near_1 = _e84;
            bool _e86 = near_1;
            if (!(_e86)) {
                local_140 = (s_24 > (_e29 - 0.3));
            } else {
                local_140 = false;
            }
            bool _e94 = local_140;
            if (_e94) {
                vec3 _e97 = eqe_bomb_at(b_30, (_e29 - 1.0));
                vec3 A_1 = (_e97 - x_22.ro);
                vec3 _e102 = eqe_bomb_at(b_30, (_e29 + 0.7));
                vec3 u_28 = ((_e102 - x_22.ro) - A_1);
                float bb = dot(u_28, _e8);
                float k_32 = clamp((((bb * dot(_e8, A_1)) - dot(u_28, A_1)) / max((dot(u_28, u_28) - (bb * bb)), 0.0001)), 0.0, 1.0);
                vec3 Q = (A_1 + (u_28 * k_32));
                float tq_3 = dot(Q, _e8);
                float rq = (2.8 + (max(tq_3, 0.0) * spread_1));
                if ((tq_3 > -(rq))) {
                    local_141 = ((dot(Q, Q) - (tq_3 * tq_3)) < (rq * rq));
                } else {
                    local_141 = false;
                }
                bool _e136 = local_141;
                near_1 = _e136;
            }
            bool _e137 = near_1;
            if (!(_e137)) {
                continue;
            }
            float _e139 = m_3;
            if ((_e139 > 0.0)) {
                return 100.0;
            }
            uint _e143 = j_5;
            m_3 = float((_e143 + 1u));
        }
    }
    float _e150 = m_3;
    return _e150;
}

vec3 eqe_bomb(EqeCtx x_23, uint j_6, vec3 rd_16, vec3 inv_1, float tmax_2, inout EqeHit hit_5) {
    bool local_142 = false;
    bool local_143 = false;
    bool local_144 = false;
    uint b_31 = (8592u + (j_6 * EQE_BOMB_W));
    float _e11 = eq_w(b_31);
    float s_25 = (x_23.t - _e11);
    if (!((s_25 <= 0.0))) {
        float _e18 = eqe_bomb_live(b_31);
        local_142 = (s_25 > _e18);
    } else {
        local_142 = true;
    }
    bool _e21 = local_142;
    if (_e21) {
        return vec3(0.0);
    }
    vec3 _e24 = eqe_bomb_at(b_31, s_25);
    vec3 _e25 = eqe_world(x_23, _e24);
    float hs_3 = (0.5 + (0.125 * float((j_6 & 1u))));
    float _e34 = hit_5.t;
    float _e36 = hit_5.t;
    float best_1 = ((_e36 > 0.0) ? _e34 : tmax_2);
    vec4 _e40 = eqe_cube(_e25, rd_16, inv_1, hs_3);
    if ((_e40.w > 0.0)) {
        local_143 = (_e40.w < best_1);
    } else {
        local_143 = false;
    }
    bool _e49 = local_143;
    if (_e49) {
        hit_5.t = _e40.w;
        hit_5.n = _e40.xyz;
        hit_5.lp = ((rd_16 * _e40.w) - _e25);
        hit_5.hs = hs_3;
        float _e62 = eq_w((b_31 + 7u));
        hit_5.heat = (1.0 - (0.62 * smoothstep(0.3, 1.0, (s_25 / max(_e62, 0.5)))));
        uint _e76 = pcg((j_6 + 77u));
        hit_5.h = _e76;
    }
    vec3 _e81 = eqe_bomb_at(b_31, max((s_25 - 0.3), 0.0));
    vec3 _e82 = eqe_world(x_23, _e81);
    vec3 u_29 = (_e82 - _e25);
    float a_35 = max(dot(u_29, u_29), 0.0001);
    float bb_1 = dot(u_29, rd_16);
    float k_33 = clamp((((bb_1 * dot(rd_16, _e25)) - dot(u_29, _e25)) / max((a_35 - (bb_1 * bb_1)), 0.0001)), 0.0, 1.0);
    vec3 Q_1 = (_e25 + (u_29 * k_33));
    float tc_5 = dot(Q_1, rd_16);
    if (!((tc_5 <= 0.0))) {
        local_144 = (tc_5 > tmax_2);
    } else {
        local_144 = true;
    }
    bool _e108 = local_144;
    if (_e108) {
        return vec3(0.0);
    }
    float w_18 = (0.4 + (0.5 * k_33));
    float glow_4 = ((exp((-((dot(Q_1, Q_1) - (tc_5 * tc_5))) / (w_18 * w_18))) * (1.0 - k_33)) * (1.0 - k_33));
    return ((vec3(1.0, 0.42, 0.09) * glow_4) * 0.8);
}

float eqe_splat(uint j_7, float t_14, vec3 pf) {
    bool local_145 = false;
    uint b_32 = (8592u + (j_7 * EQE_BOMB_W));
    float _e7 = eq_w(b_32);
    float s_26 = (t_14 - _e7);
    float _e11 = eq_w((b_32 + 7u));
    if (!((s_26 < (_e11 - 1.0)))) {
        local_145 = (s_26 > ((_e11 + 0.7) + EQE_SPLAT));
    } else {
        local_145 = true;
    }
    bool _e24 = local_145;
    if (_e24) {
        return 0.0;
    }
    float _e28 = eq_w((b_32 + 4u));
    float _e31 = eq_w((b_32 + 5u));
    vec2 vel = vec2(_e28, _e31);
    float _e36 = eq_w((b_32 + 1u));
    float _e39 = eq_w((b_32 + 2u));
    float sh_2 = clamp((dot((pf.xz - vec2(_e36, _e39)), vel) / max(dot(vel, vel), 0.001)), (_e11 - 1.0), min(s_26, (_e11 + 0.7)));
    vec3 _e53 = eqe_bomb_at(b_32, sh_2);
    vec3 dd_2 = (_e53 - pf);
    float d2_1 = dot(dd_2, dd_2);
    if ((d2_1 > 3.2)) {
        return 0.0;
    }
    float age = (s_26 - sh_2);
    return (((1.0 - (d2_1 * 0.3125)) * exp((-(age) * 2.4))) * (1.0 - smoothstep(0.72, EQE_SPLAT, age)));
}

vec3 eqe_solid(vec3 col0_1, EqeCtx x_24, EqView v_12, vec3 rd_17, float tmax_3, bool clots, float mask, float thru_1) {
    EqeHit hit_6 = EqeHit(0.0, vec3(0.0), vec3(0.0), 0.0, 0.0, 0u);
    vec3 glow = vec3(0.0);
    float down = 0.0;
    uint j_8 = 0u;
    vec3 col_5 = vec3(0.0);
    hit_6.t = -1.0;
    if (clots) {
        EqeHit _e12 = eqe_clots(x_24, rd_17, tmax_3, -1.0);
        hit_6 = _e12;
    }
    if ((mask > 0.5)) {
        vec3 inv_6 = (vec3(1.0) / mix(rd_17, vec3(1e-6), lessThan(abs(rd_17), vec3(1e-6))));
        vec4 _e32 = _group_0_binding_4_fs.camera_position;
        vec3 cam_6 = _e32.xyz;
        vec3 p_29 = ((((floor(((v_12.rel + cam_6) * 8.0)) + vec3(0.5)) * 0.125) - cam_6) - x_24.O);
        vec3 pf_1 = vec3((dot(p_29.xz, x_24.fdir) - x_24.shift.x), p_29.y, (dot(p_29.xz, x_24.perp) - x_24.shift.y));
        if ((mask > 99.5)) {
            bool _e63 = eqe_bombs_near(x_24, rd_17);
            if (_e63) {
                bool loop_init_25 = true;
                while(true) {
                    if (!loop_init_25) {
                        uint _e81 = j_8;
                        j_8 = (_e81 + 1u);
                    }
                    loop_init_25 = false;
                    uint _e66 = j_8;
                    if ((_e66 < EQE_BOMBS)) {
                    } else {
                        break;
                    }
                    {
                        uint _e69 = j_8;
                        if ((_e69 >= x_24.nb)) {
                            break;
                        }
                        vec3 _e72 = glow;
                        uint _e73 = j_8;
                        vec3 _e74 = eqe_bomb(x_24, _e73, rd_17, inv_6, tmax_3, hit_6);
                        glow = (_e72 + _e74);
                        float _e76 = down;
                        uint _e77 = j_8;
                        float _e79 = eqe_splat(_e77, x_24.t, pf_1);
                        down = (_e76 + _e79);
                    }
                }
            }
        } else {
            uint j_9 = (uint((mask + 0.5)) - 1u);
            vec3 _e89 = glow;
            vec3 _e90 = eqe_bomb(x_24, j_9, rd_17, inv_6, tmax_3, hit_6);
            glow = (_e89 + _e90);
            float _e93 = eqe_splat(j_9, x_24.t, pf_1);
            down = _e93;
        }
        float _e94 = down;
        down = (v_12.sky ? 0.0 : _e94);
    }
    float _e98 = down;
    vec3 _e102 = eqe_hot((clamp(_e98, 0.0, 1.0) * 0.8));
    float _e103 = down;
    col_5 = (col0_1 + (_e102 * ((((min(_e103, 1.0) * 1.2) * x_24.fade) * thru_1) * thru_1)));
    float _e116 = hit_6.t;
    if ((_e116 > 0.0)) {
        float _e122 = _group_0_binding_4_fs.view_params.w;
        float _e126 = _group_0_binding_4_fs.resolution.y;
        float px_a = (_e122 / _e126);
        float _e129 = hit_6.t;
        float fine_2 = clamp((1.6 - (((_e129 * px_a) * 16.0) * 1.4)), 0.0, 1.0);
        EqeHit _e138 = hit_6;
        vec4 _e139 = eqe_shade(_e138, rd_17, fine_2);
        float _e143 = _group_0_binding_4_fs.view_params.z;
        float rdist_1 = max(_e143, 64.0);
        vec4 _e149 = _group_0_binding_4_fs.fog_color;
        vec3 _e151 = srgb_to_linear(_e149.xyz);
        float _e157 = hit_6.t;
        vec3 c_41 = mix(_e139.xyz, _e151, (smoothstep((0.55 * rdist_1), (1.05 * rdist_1), _e157) * 0.85));
        vec3 _e162 = col_5;
        col_5 = mix(_e162, c_41, (x_24.fade * mix(thru_1, clamp((thru_1 * 5.0), 0.0, 1.0), _e139.w)));
    }
    vec3 _e171 = col_5;
    vec3 _e172 = glow;
    return (_e171 + (_e172 * (x_24.fade * clamp((thru_1 * 5.0), 0.0, 1.0))));
}

vec3 eqe_light(vec3 col_6, EqeCtx x_25, EqView v_13) {
    bool local_146 = false;
    bool local_147 = false;
    bool local_148 = false;
    bool local_149 = false;
    bool local_150 = false;
    if (v_13.sky) {
        return vec3(0.0);
    }
    vec3 p_30 = (v_13.rel - x_25.O);
    vec3 pf_2 = vec3((dot(p_30.xz, x_25.fdir) - x_25.shift.x), p_30.y, (dot(p_30.xz, x_25.perp) - x_25.shift.y));
    if (!((pf_2.z < (x_25.v.x - 110.0)))) {
        local_146 = (pf_2.z > (x_25.v.y + 110.0));
    } else {
        local_146 = true;
    }
    bool _e39 = local_146;
    if (!(_e39)) {
        local_147 = (pf_2.x < (x_25.u.x - 60.0));
    } else {
        local_147 = true;
    }
    bool _e50 = local_147;
    if (!(_e50)) {
        local_148 = (pf_2.x > (x_25.u.y + 60.0));
    } else {
        local_148 = true;
    }
    bool _e61 = local_148;
    if (!(_e61)) {
        local_149 = (pf_2.y < (x_25.y.x - 8.0));
    } else {
        local_149 = true;
    }
    bool _e72 = local_149;
    if (!(_e72)) {
        local_150 = (pf_2.y > (x_25.y.y + 150.0));
    } else {
        local_150 = true;
    }
    bool _e83 = local_150;
    if (_e83) {
        return vec3(0.0);
    }
    float k_34 = (float((x_25.n - 1u)) / max((x_25.u.y - x_25.u.x), 1.0));
    float fi_12 = clamp(((pf_2.x - x_25.u.x) * k_34), 0.0, (float(x_25.n) - 1.001));
    uint b_33 = (8208u + (uint(fi_12) * EQE_VENT_W));
    float _e116 = eq_w((b_33 + 4u));
    float _e121 = eq_w(((b_33 + EQE_VENT_W) + 4u));
    float mid_1 = mix(_e116, _e121, fract(fi_12));
    float _e124 = eqe_ton(b_33);
    float _e127 = eq_w((b_33 + 3u));
    float base_5 = x_25.y.x;
    float _e131 = eqe_env(x_25.t);
    float _e141 = eqe_env((x_25.t - 1.3));
    float s_27 = (0.5 * ((_e131 * smoothstep(0.0, 0.7, (x_25.t - _e124))) + (_e141 * smoothstep(0.0, 0.7, ((x_25.t - 1.3) - _e124)))));
    float ends_2 = (1.0 - smoothstep(0.0, 40.0, max((x_25.u.x - pf_2.x), (pf_2.x - x_25.u.y))));
    float amt_2 = ((s_27 * ends_2) * (0.9 + ((0.1 * sin(((pf_2.x * 0.21) + (x_25.t * 2.3)))) * sin(((pf_2.x * 0.073) - (x_25.t * 1.1))))));
    if ((amt_2 <= 0.003)) {
        return vec3(0.0);
    }
    float yl = clamp(pf_2.y, (base_5 + 1.0), ((base_5 + 3.0) + ((0.6 * _e127) * sqrt(s_27))));
    vec3 to = vec3(0.0, (yl - pf_2.y), (mid_1 - pf_2.z));
    float d_28 = length(to);
    float e_9 = min(((amt_2 * 14.0) / pow((1.0 + (d_28 * 0.071428575)), 1.5)), 4.5);
    if ((e_9 < 0.004)) {
        return vec3(0.0);
    }
    vec3 hue = (col_6 / vec3(max(max(col_6.x, max(col_6.y, col_6.z)), 0.03)));
    vec3 alb = mix(vec3(0.3), (hue * 0.5), 0.65);
    return ((vec3(1.0, 0.36, 0.07) * alb) * ((e_9 * (0.62 - (0.3 * v_13.day))) * x_25.fade));
}

float eqe_h3_(ivec3 i_25) {
    uint _e15 = pcg((((uint(i_25.x) * 2376512323u) ^ (uint(i_25.y) * 3625334849u)) ^ (uint(i_25.z) * 3407524639u)));
    return (float((_e15 >> 8u)) * 5.9604645e-8);
}

float eqe_n3_(vec3 p_25) {
    vec3 fl_2 = floor(p_25);
    ivec3 i_38 = ivec3(fl_2);
    vec3 f_22 = (p_25 - fl_2);
    vec3 u_30 = ((f_22 * f_22) * (vec3(3.0) - (2.0 * f_22)));
    float _e11 = eqe_h3_(i_38);
    float _e17 = eqe_h3_((i_38 + ivec3(1, 0, 0)));
    float a_36 = mix(_e11, _e17, u_30.x);
    float _e25 = eqe_h3_((i_38 + ivec3(0, 1, 0)));
    float _e31 = eqe_h3_((i_38 + ivec3(1, 1, 0)));
    float b_34 = mix(_e25, _e31, u_30.x);
    float _e39 = eqe_h3_((i_38 + ivec3(0, 0, 1)));
    float _e45 = eqe_h3_((i_38 + ivec3(1, 0, 1)));
    float c_42 = mix(_e39, _e45, u_30.x);
    float _e53 = eqe_h3_((i_38 + ivec3(0, 1, 1)));
    float _e59 = eqe_h3_((i_38 + ivec3(1, 1, 1)));
    float d_29 = mix(_e53, _e59, u_30.x);
    return mix(mix(a_36, b_34, u_30.y), mix(c_42, d_29, u_30.y), u_30.z);
}

EqeSoft eqe_soft(EqeCtx x_26, EqView v_14, vec3 rd_18, float tmax_4, float jit, uint steps) {
    EqeSoft o_4 = EqeSoft(vec4(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    vec2 glow_1 = vec2(0.0);
    float halo = 0.0;
    int q_10 = 0;
    float tca = 0.0;
    bool local_151 = false;
    vec3 sc = vec3(0.0);
    float tr_2 = 1.0;
    float haze_2 = 0.0;
    float a0_ = 0.0;
    float a1_ = 0.0;
    float tc = 0.0;
    int k_25 = 0;
    uint i_26 = 0u;
    bool local_152 = false;
    o_4.c = vec4(0.0, 0.0, 0.0, 1.0);
    o_4.e = vec3(0.0);
    o_4.halo = vec3(0.0);
    o_4.glow = vec3(0.0);
    float t_21 = x_26.t;
    vec3 _e23 = eqe_dir(x_26, rd_18);
    float hd2_1 = max(((_e23.x * _e23.x) + (_e23.z * _e23.z)), 1e-8);
    float hd_1 = sqrt(hd2_1);
    float kk = (float((x_26.n - 1u)) / max((x_26.u.y - x_26.u.x), 1.0));
    vec2 _e82 = eqe_box(x_26.ro, _e23, vec3((x_26.u.x - 11.0), (x_26.y.x - 6.0), (x_26.v.x - 11.0)), vec3((x_26.u.y + 11.0), ((x_26.y.y + (x_26.hmax * 1.5)) + 8.0), (x_26.v.y + 11.0)));
    if ((min(_e82.y, (tmax_4 + 16.0)) > _e82.x)) {
        ivec2 _e94 = eqe_span(x_26, _e23, _e82.x, min(_e82.y, (tmax_4 + 16.0)));
        int cnt_2 = ((_e94.y - _e94.x) + 1);
        float _e102 = eqe_env((t_21 - 0.35));
        bool loop_init_26 = true;
        while(true) {
            if (!loop_init_26) {
                int _e343 = q_10;
                q_10 = (_e343 + 1);
            }
            loop_init_26 = false;
            int _e105 = q_10;
            if ((_e105 < 64)) {
            } else {
                break;
            }
            {
                int _e108 = q_10;
                if ((_e108 >= cnt_2)) {
                    break;
                }
                int _e111 = q_10;
                int i_39 = (_e94.x + _e111);
                uint b_35 = (8208u + (uint(i_39) * EQE_VENT_W));
                float _e118 = eq_w(b_35);
                float du_2 = (_e118 - x_26.ro.x);
                float _e124 = eq_w((b_35 + 1u));
                float dv_3 = (_e124 - x_26.ro.z);
                tca = (((du_2 * _e23.x) + (dv_3 * _e23.z)) / hd2_1);
                float _e138 = tca;
                float _e139 = tca;
                float d2_2 = max((((du_2 * du_2) + (dv_3 * dv_3)) - ((_e138 * _e139) * hd2_1)), 0.0);
                if ((d2_2 > 110.0)) {
                    continue;
                }
                float _e147 = eqe_ton(b_35);
                if ((t_21 <= _e147)) {
                    continue;
                }
                float _e151 = eq_w((b_35 + 3u));
                float _e152 = tca;
                if (((_e152 - 16.0) > tmax_4)) {
                    continue;
                }
                uint _e156 = eqe_vent_h(x_26, i_39);
                float _e159 = eq_w(b_35);
                vec3 _e160 = eqe_calve(_e159);
                float _e161 = eqe_vent_p(_e102, (t_21 - 0.35), _e147, _e156, _e160);
                float Hc = (_e151 * _e161);
                if ((Hc < 0.4)) {
                    continue;
                }
                float _e165 = eqe_base(b_35);
                if ((hd_1 < 0.12)) {
                    tca = (((_e165 + (0.3 * Hc)) - x_26.ro.y) / ((abs(_e23.y) < 0.0001) ? 0.0001 : _e23.y));
                }
                float _e182 = tca;
                if ((_e182 <= 0.0)) {
                    continue;
                }
                float _e188 = tca;
                float yy = (((x_26.ro.y + (_e23.y * _e188)) - _e165) / Hc);
                float _e193 = tca;
                float occ = clamp((((tmax_4 - _e193) / 2.0) + 0.5), 0.0, 1.0);
                float _e200 = halo;
                halo = (_e200 + (((((exp((-(d2_2) * 0.02)) * smoothstep(-0.5, 0.1, yy)) * (1.0 - smoothstep(0.4, 1.3, yy))) * sqrt(_e161)) * occ) * 0.2));
                float w_19 = (1.2 + (2.6 * clamp(yy, 0.0, 1.0)));
                float prof_2 = (smoothstep(-0.1, 0.03, yy) * (1.0 - smoothstep(0.5, 1.05, yy)));
                if (!((prof_2 <= 0.0))) {
                    local_151 = (d2_2 > 60.0);
                } else {
                    local_151 = true;
                }
                bool _e243 = local_151;
                if (_e243) {
                    continue;
                }
                float hy = (yy * Hc);
                float _e262 = fvnoise(vec2((float(i_39) * 3.3), ((hy * 0.22) - (t_21 * 2.6))));
                float side = ((sign(((du_2 * _e23.z) - (dv_3 * _e23.x))) * sqrt(d2_2)) + (((_e262 - 0.5) * 4.5) * clamp((yy * 1.6), 0.0, 1.0)));
                float _e284 = fvnoise(vec2(((float(i_39) * 7.1) + (side * 0.9)), ((hy * 0.42) - (t_21 * 7.0))));
                float foot_1 = (((0.8 * exp(((-(side) * side) * 0.071428575))) * (1.0 - smoothstep(0.0, 0.3, yy))) * smoothstep(-0.1, 0.0, yy));
                float a_37 = (1.0 - exp(((((-(((exp(((-(side) * side) / (w_19 * w_19))) * prof_2) + foot_1)) * (0.3 + (0.7 * sqrt(_e161)))) * min((w_19 / max(hd_1, 0.3)), 5.0)) * 0.42) * (0.45 + (1.1 * _e284)))));
                vec2 _e332 = glow_1;
                glow_1 = (_e332 + (vec2(1.0, (1.0 - smoothstep(0.0, 0.8, yy))) * (a_37 * occ)));
            }
        }
    }
    float age0_ = ((t_21 - EQE_ON) - 0.5);
    if ((age0_ > 0.0)) {
        uint _e362 = eq_h(x_26.seed, 300u, 1u);
        float _e363 = eq_u(_e362);
        float wa_1 = (6.2831855 * _e363);
        vec2 wd = (vec2(cos(wa_1), sin(wa_1)) * 2.2);
        vec2 wind = vec2(dot(wd, x_26.fdir), dot(wd, x_26.perp));
        float top_2 = (min((EQE_RISE * age0_), 165.0) + 12.0);
        float W_1 = (18.0 + (0.24 * top_2));
        vec2 _e410 = eqe_box(x_26.ro, _e23, vec3((x_26.u.x - 16.0), (x_26.y.x + 1.0), (x_26.v.x - W_1)), vec3((x_26.u.y + 16.0), (x_26.y.y + top_2), (x_26.v.y + W_1)));
        float s1_1 = min(_e410.y, tmax_4);
        if ((s1_1 > _e410.x)) {
            float lean = ((wind.y * 1.6) / EQE_RISE);
            float slope_1 = (_e23.z - (lean * _e23.y));
            a0_ = _e410.x;
            a1_ = s1_1;
            if ((abs(slope_1) > 0.05)) {
                tc = (((0.5 * (x_26.v.x + x_26.v.y)) - x_26.ro.z) / slope_1);
                bool loop_init_27 = true;
                while(true) {
                    if (!loop_init_27) {
                        int _e488 = k_25;
                        k_25 = (_e488 + 1);
                    }
                    loop_init_27 = false;
                    int _e444 = k_25;
                    if ((_e444 < 2)) {
                    } else {
                        break;
                    }
                    {
                        float _e448 = tc;
                        vec3 Pc = (x_26.ro + (_e23 * _e448));
                        float fc_1 = clamp(((Pc.x - x_26.u.x) * kk), 0.0, (float(x_26.n) - 1.001));
                        uint bc = (8208u + (uint(fc_1) * EQE_VENT_W));
                        float _e469 = eq_w((bc + 4u));
                        float _e474 = eq_w(((bc + EQE_VENT_W) + 4u));
                        float midc = mix(_e469, _e474, fract(fc_1));
                        float _e477 = tc;
                        tc = (_e477 - (((Pc.z - midc) - (lean * (Pc.y - x_26.y.x))) / slope_1));
                    }
                }
                float _e494 = tc;
                float hw_3 = (((1.8 * (5.5 + (0.16 * clamp(((x_26.ro.y + (_e23.y * _e494)) - x_26.y.x), 0.0, top_2)))) + 5.0) / abs(slope_1));
                float _e512 = a0_;
                float _e513 = tc;
                a0_ = max(_e512, (_e513 - hw_3));
                float _e516 = a1_;
                float _e517 = tc;
                a1_ = min(_e516, (_e517 + hw_3));
            }
            float _e520 = a1_;
            float _e521 = a0_;
            if ((_e520 > _e521)) {
                float _e523 = a1_;
                float _e524 = a0_;
                uint nst = min(max(uint(ceil(((_e523 - _e524) * 0.0625))), steps), 10u);
                float _e532 = a1_;
                float _e533 = a0_;
                float dt_3 = ((_e532 - _e533) / float(nst));
                float sy_3 = _group_0_binding_4_fs.sun.y;
                vec3 sunc_3 = ((mix(vec3(1.0, 0.5, 0.25), vec3(1.0, 0.95, 0.86), smoothstep(0.0, 0.45, sy_3)) * 1.3) * smoothstep(-0.06, 0.12, sy_3));
                vec4 _e561 = _group_0_binding_4_fs.sky_color;
                vec3 _e563 = srgb_to_linear(_e561.xyz);
                vec3 amb_3 = ((_e563 * 0.4) + vec3(0.02));
                float gone_1 = (1.0 - smoothstep(28.599998, 30.3, t_21));
                float _e574 = eqe_env(t_21);
                float _e577 = eqe_env((t_21 - 1.0));
                float glows = sqrt(max(_e574, _e577));
                float foot_2 = (0.26 * x_26.hmax);
                bool loop_init_28 = true;
                while(true) {
                    if (!loop_init_28) {
                        uint _e800 = i_26;
                        i_26 = (_e800 + 1u);
                    }
                    loop_init_28 = false;
                    uint _e585 = i_26;
                    if ((_e585 < 10u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e588 = i_26;
                        if ((_e588 >= nst)) {
                            break;
                        }
                        float _e590 = a0_;
                        uint _e591 = i_26;
                        float ts_3 = (_e590 + ((float(_e591) + jit) * dt_3));
                        vec3 P_4 = (x_26.ro + (_e23 * ts_3));
                        float fi_13 = clamp(((P_4.x - x_26.u.x) * kk), 0.0, (float(x_26.n) - 1.001));
                        uint b_36 = (8208u + (uint(fi_13) * EQE_VENT_W));
                        float fr_1 = fract(fi_13);
                        float _e616 = eqe_ton(b_36);
                        float _e619 = eqe_ton((b_36 + EQE_VENT_W));
                        float ton_1 = mix(_e616, _e619, fr_1);
                        float h_12 = (P_4.y - x_26.y.x);
                        float te_1 = (t_21 - (h_12 / EQE_RISE));
                        if (!((h_12 < 0.0))) {
                            local_152 = (te_1 <= (ton_1 + 0.3));
                        } else {
                            local_152 = true;
                        }
                        bool _e637 = local_152;
                        if (_e637) {
                            continue;
                        }
                        float ends_3 = (1.0 - smoothstep(0.0, 14.0, max((x_26.u.x - P_4.x), (P_4.x - x_26.u.y))));
                        float _e655 = eq_w((b_36 + 4u));
                        float _e660 = eq_w(((b_36 + EQE_VENT_W) + 4u));
                        float dv_4 = ((P_4.z - mix(_e655, _e660, fr_1)) - (lean * h_12));
                        float _e665 = haze_2;
                        haze_2 = (_e665 + (((((ends_3 * _e574) * exp(((-(dv_4) * dv_4) * 0.011111111))) * (1.0 - smoothstep(14.0, 60.0, h_12))) * dt_3) * 0.03));
                        float w_20 = (5.5 + (0.16 * h_12));
                        float _e687 = eqe_env(te_1);
                        float shape = ((((sqrt(_e687) * smoothstep((ton_1 + 0.3), (ton_1 + 1.4), te_1)) * ends_3) * exp(((-(dv_4) * dv_4) / (w_20 * w_20)))) * smoothstep(foot_2, (foot_2 + 14.0), h_12));
                        if ((shape < 0.02)) {
                            continue;
                        }
                        float _e732 = eqe_n3_(((vec3((P_4.x - (wind.x * t_21)), (P_4.y - (EQE_RISE * t_21)), (P_4.z - (wind.y * t_21))) * vec3(0.083333336, 0.11111111, 0.083333336)) + vec3(0.0, 0.0, (0.06 * t_21))));
                        float dens_2 = ((shape * clamp((((_e732 - 0.5) + (0.3 * shape)) * 2.4), 0.0, 1.0)) * gone_1);
                        if ((dens_2 <= 0.001)) {
                            continue;
                        }
                        float a_38 = (1.0 - exp(((-(dens_2) * 0.07) * dt_3)));
                        float lit_2 = (clamp(((_e732 * 1.7) - 0.55), 0.0, 1.0) * clamp((0.3 + (h_12 / 45.0)), 0.0, 1.0));
                        vec3 under = ((vec3(3.0, 1.08, 0.21000001) * exp((-(max((h_12 - foot_2), 0.0)) * 0.055555556))) * glows);
                        vec3 lc_1 = (vec3(0.1, 0.092, 0.09) * (((amb_3 * 0.9) + ((sunc_3 * lit_2) * 0.8)) + under));
                        vec3 _e788 = sc;
                        float _e789 = tr_2;
                        sc = (_e788 + ((_e789 * a_38) * lc_1));
                        float _e793 = tr_2;
                        tr_2 = (_e793 * (1.0 - a_38));
                        float _e797 = tr_2;
                        if ((_e797 < 0.03)) {
                            break;
                        }
                    }
                }
            }
        }
    }
    float _e806 = _group_0_binding_4_fs.view_params.z;
    float rdist_2 = max(_e806, 64.0);
    float far_2 = (1.0 - (0.8 * smoothstep((0.55 * rdist_2), (1.05 * rdist_2), max(_e82.x, 0.0))));
    float _e822 = glow_1.x;
    float gi = (1.0 - exp((-(_e822) * 1.1)));
    float _e837 = glow_1.y;
    float _e840 = glow_1.x;
    vec3 _e845 = eqe_hot(((0.22 + (0.5 * gi)) + (((0.28 * gi) * _e837) / max(_e840, 0.001))));
    float _e847 = tr_2;
    o_4.glow = (_e845 * (((gi * far_2) * _e847) * x_26.fade));
    vec3 _e853 = sc;
    float _e856 = tr_2;
    o_4.c = vec4((_e853 * x_26.fade), mix(1.0, _e856, x_26.fade));
    float _e863 = haze_2;
    o_4.e.x = (min(_e863, 1.0) * x_26.fade);
    float _e873 = halo;
    o_4.halo = (vec3(1.0, 0.3, 0.045) * (((1.0 - exp(-(_e873))) * far_2) * x_26.fade));
    EqeSoft _e882 = o_4;
    return _e882;
}

vec4 eqe_amid(vec4 dust, EqeSoft soft_1, vec3 land) {
    float ah = sqrt(clamp(dust.w, 0.0, 1.0));
    vec3 half_1 = (dust.xyz / vec3((1.0 + ah)));
    vec3 g_5 = (soft_1.glow * clamp((ah * 5.0), 0.0, 1.0));
    float gl = clamp(max(g_5.x, g_5.y), 0.0, 1.0);
    return vec4(((((half_1 * (1.0 - (0.65 * gl))) + (soft_1.halo * (0.7 * (1.0 - ah)))) + g_5) + (ah * (soft_1.c.xyz + (soft_1.c.w * (half_1 + (ah * land)))))), ((dust.w * soft_1.c.w) * (1.0 - (0.8 * gl))));
}

vec2 eqe_shimmer(vec2 uv_7, float amt, float t_15) {
    if ((amt <= 0.004)) {
        return uv_7;
    }
    float _e8 = _group_0_binding_4_fs.resolution.x;
    float _e12 = _group_0_binding_4_fs.resolution.y;
    float asp_1 = (_e8 / _e12);
    vec2 q_22 = ((uv_7 * vec2(asp_1, 1.0)) * 85.0);
    float _e24 = fvnoise((q_22 + vec2(0.0, (t_15 * 5.0))));
    float _e32 = fvnoise((q_22 + vec2(37.0, ((t_15 * 5.0) + 11.0))));
    vec2 n_9 = (vec2(_e24, _e32) - vec2(0.5));
    return (uv_7 + (vec2((n_9.x / asp_1), n_9.y) * (amt * 0.0045)));
}

vec4 eq_out(StageIn in_3, vec3 col_7) {
    vec3 _e5 = linear_to_srgb(max(col_7, vec3(0.0)));
    return vec4(_e5, 1.0);
}

vec4 half_px_picture(ivec2 q_11) {
    vec4 _e13 = texelFetch(_group_0_binding_6_fs, ivec2(q_11.x, ((int(uvec2(textureSize(_group_0_binding_6_fs, 0).xy).y) - 1) - q_11.y)), 0);
    return _e13;
}

vec4 half_px_extra(ivec2 q_12) {
    vec4 _e13 = texelFetch(_group_0_binding_7_fs, ivec2(q_12.x, ((int(uvec2(textureSize(_group_0_binding_7_fs, 0).xy).y) - 1) - q_12.y)), 0);
    return _e13;
}

vec4 eq_up(vec2 pos, float len_2) {
    vec4 acc_1 = vec4(0.0);
    float sw = 0.0;
    float near_dz = 1000000000.0;
    vec4 near_c = vec4(0.0, 0.0, 0.0, 1.0);
    int k_26 = 0;
    ivec2 hs_4 = ivec2(uvec2(textureSize(_group_0_binding_6_fs, 0).xy));
    vec2 h_13 = ((floor(pos) * 0.5) - vec2(0.25));
    ivec2 i0_ = ivec2(floor((h_13 + vec2(0.5))));
    float lp_1 = min(len_2, 60000.0);
    bool loop_init_29 = true;
    while(true) {
        if (!loop_init_29) {
            int _e98 = k_26;
            k_26 = (_e98 + 1);
        }
        loop_init_29 = false;
        int _e33 = k_26;
        if ((_e33 < 9)) {
        } else {
            break;
        }
        {
            int _e36 = k_26;
            int _e39 = k_26;
            ivec2 o_6 = (ivec2((_e36 % 3), (_e39 / 3)) - ivec2(1));
            ivec2 q_23 = min(max((i0_ + o_6), ivec2(0)), (hs_4 - ivec2(1)));
            vec4 _e53 = half_px_picture(q_23);
            vec4 _e54 = half_px_extra(q_23);
            vec2 dq = (h_13 - vec2(i0_));
            float bw = (((o_6.x == 0) ? 1.0 : (0.5 + (float(o_6.x) * dq.x))) * ((o_6.y == 0) ? 1.0 : (0.5 + (float(o_6.y) * dq.y))));
            float dz = (abs((_e54.x - lp_1)) / max(lp_1, 1.0));
            float w_21 = (bw * exp((-(dz) * 24.0)));
            vec4 _e91 = acc_1;
            acc_1 = (_e91 + (_e53 * w_21));
            float _e94 = sw;
            sw = (_e94 + w_21);
            float _e96 = near_dz;
            if ((dz < _e96)) {
                near_dz = dz;
                near_c = _e53;
            }
        }
    }
    float _e101 = sw;
    if ((_e101 < 0.001)) {
        vec4 _e104 = near_c;
        return _e104;
    }
    vec4 _e105 = acc_1;
    float _e106 = sw;
    return (_e105 / vec4(_e106));
}

void main() {
    StageIn in0_1 = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    EqView v_1 = EqView(0.0, vec3(0.0), false, vec3(0.0), 0.0);
    bool local = false;
    bool local_1 = false;
    vec2 uv_1 = vec2(0.0);
    float near = 0.0;
    float thru = 1.0;
    vec3 col_1 = vec3(0.0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    StageIn _e3 = eq_jolt(in0_1);
    bool _e4 = eq_idle();
    if (_e4) {
        vec4 _e9 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e3.uv)), 0.0);
        _fs2p_location0 = _e9;
        return;
    }
    float _e11 = depth_at(_e3.uv);
    bool _e13 = is_sky(_e11);
    vec3 _e16 = world_offset(_e3.uv, (_e13 ? 0.5 : _e11));
    bool _e18 = is_sky(_e11);
    float len0_ = (_e18 ? 1000000000.0 : length(_e16));
    float _e23 = eq_clock();
    v_1.t = _e23;
    bool _e25 = is_sky(_e11);
    v_1.sky = _e25;
    v_1.rel = _e16;
    vec3 _e28 = eq_origin();
    v_1.O = _e28;
    float _e33 = _group_0_binding_4_fs.sun.y;
    v_1.day = clamp(((_e33 * 2.5) + 0.35), 0.0, 1.0);
    float _e39 = eq_clock();
    if ((_e39 >= EQE_ON)) {
        local = (_e39 < EQE_END);
    } else {
        local = false;
    }
    bool _e47 = local;
    if (_e47) {
        float _e51 = eq_w(EQE);
        local_1 = (_e51 > 0.5);
    } else {
        local_1 = false;
    }
    bool erupts = local_1;
    uv_1 = _e3.uv;
    if (erupts) {
        ivec2 hs_5 = ivec2(uvec2(textureSize(_group_0_binding_7_fs, 0).xy));
        vec4 _e77 = half_px_extra(min(max(ivec2(floor((_e3.position.xy * 0.5))), ivec2(0)), (hs_5 - ivec2(1))));
        near = _e77.z;
        vec4 e_10 = textureLod(_group_0_binding_7_fs, vec2(_e3.uv), 0.0);
        thru = sqrt(clamp(e_10.w, 0.0, 1.0));
        vec2 _e89 = eqe_shimmer(_e3.uv, e_10.y, _e39);
        uv_1 = _e89;
    }
    vec2 _e92 = uv_1;
    vec4 _e94 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e92)), 0.0);
    vec3 _e96 = srgb_to_linear(_e94.xyz);
    EqView _e97 = v_1;
    vec3 _e98 = eq_crack(_e96, _e97);
    vec3 _e101 = world_offset(_e3.uv, RAY_DEPTH);
    bool _e103 = v_1.sky;
    float _e107 = v_1.t;
    vec3 _e109 = v_1.O;
    vec3 _e112 = eq_falls(_e98, normalize((_e103 ? _e101 : _e16)), len0_, _e107, _e109, _e3.position.xy);
    col_1 = _e112;
    vec4 _e116 = eq_up(_e3.position.xy, len0_);
    float _e117 = near;
    if ((_e117 > 0.5)) {
        EqView _e120 = v_1;
        EqeCtx _e121 = eqe_ctx(_e120);
        if (_e121.on) {
            float _e123 = near;
            bool clots_1 = (_e123 > 127.5);
            vec3 _e126 = col_1;
            vec3 _e127 = eqd_over(_e126, _e116);
            EqView _e128 = v_1;
            vec3 _e131 = world_offset(_e3.uv, RAY_DEPTH);
            bool _e133 = v_1.sky;
            float _e136 = near;
            float _e141 = thru;
            vec3 _e142 = eqe_solid(_e127, _e121, _e128, normalize((_e133 ? _e131 : _e16)), len0_, clots_1, (_e136 - (clots_1 ? 128.0 : 0.0)), _e141);
            vec4 _e143 = eq_out(_e3, _e142);
            _fs2p_location0 = _e143;
            return;
        }
    }
    vec3 _e144 = col_1;
    vec3 _e145 = eqd_over(_e144, _e116);
    vec4 _e146 = eq_out(_e3, _e145);
    _fs2p_location0 = _e146;
    return;
}

