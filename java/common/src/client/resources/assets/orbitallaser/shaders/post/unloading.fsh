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
struct UlHit {
    vec3 col;
    float d;
    float a;
};
struct UlTile {
    int lvl;
    ivec2 q;
    float d;
};
struct UlWhen {
    float out_;
    float back;
};
struct UlvSign {
    vec3 col;
    float a;
    float d;
    vec3 glow;
    float haze;
};
struct UlvPose {
    vec3 off;
    float ang;
    vec2 ax;
};
struct UlvAnchor {
    vec2 at;
    vec2 ahead;
    float y;
    float on;
    int kept;
};
struct UlfSeen {
    vec3 p;
    vec2 uv;
    float k;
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
const uint UL_MAGIC = 1431194692u;
const float UL_SCAN = 3.2;
const float UL_SWEEP0_ = 3.5;
const float UL_FAR0_ = 4.1;
const float UL_T0_ = 9.2;
const float UL_T1_ = 27.2;
const float UL_RELOAD = 32.2;
const float UL_RELOAD_LEN = 4.55;
const float UL_LEN = 46.3;
const float UL_BACK0_ = 0.95;
const float UL_BACK_MID = 2.3;
const float UL_BACK_GAP = 0.45;
const float UL_BACK_D = 22.0;
const float UL_BACK_LAND = 0.12;
const float UL_BACK_RUN = 3.0500002;
const float UL_FIN = 36.75;
const float UL_FIN_GO = 37.05;
const float UL_FIN_RUN = 2.6;
const float UL_FIN_R = 1200.0;
const float UL_FIN_K = 4.0;
const float UL_FIN_A = 22.3889;
const float UL_FIN_DOWN = 240.0;
const float UL_FIN_SEAT = 39.649998;
const float UL_FIN_OUT = 40.949997;
const float UL_SWP = 39.749996;
const float UL_SWP_A = 80.0;
const float UL_SWP_K = 1.4;
const float UL_SWP_RUN = 2.05;
const float UL_SWP_DOWN = 260.0;
const float UL_SWP_POUR = 0.6;
const float UL_SWP_HOLD = 0.4;
const float UL_SWP_LIFT = 0.55;
const float UL_SWP_END = 3.3;
const float UL_SWP_FAR = 1280.0;
const float UL_STANDBY = 0.8;
const vec3 UL_OK_COL = vec3(0.46, 1.0, 0.64);
const float UL_RC = 11.0;
const float UL_DF = 70.0;
const float UL_RAG = 1.8;
const float UL_P = 1.3;
const float UL_PRE_LINES = 1.4;
const float UL_PRE_FLAT = 0.9;
const float UL_PRE_CHECK = 0.45;
const float UL_SCAN_T0_ = 0.3;
const float UL_SCAN_R = 1200.0;
const float UL_SCAN_K = 5.0;
const float UL_SCAN_A = 8.1404;
const float UL_SCAN_FAST = 6400.0;
const vec3 UL_SCAN_COL = vec3(0.56, 0.8, 1.0);
const vec3 UL_GRID_COL = vec3(1.0, 0.92, 0.2);
const float UL_SKY_H = 240.0;
const float UL_CLOUD_Y = 194.0;
const float UL_GIVE = 0.15;
const float UL_G = 17.0;
const float UL_FALL = 5.6;
uvec3 UL_GLYPHS_at(int i) {
    switch (i) {
        case 0: return uvec3(575025u, 14897u, 5u);
        case 1: return uvec3(541200u, 32272u, 5u);
        case 2: return uvec3(841728u, 17969u, 5u);
        case 3: return uvec3(541200u, 8720u, 2u);
        case 4: return uvec3(571392u, 14897u, 5u);
        case 5: return uvec3(47104u, 15919u, 5u);
        case 6: return uvec3(635937u, 15921u, 5u);
        case 7: return uvec3(540688u, 16912u, 1u);
        case 8: return uvec3(572416u, 984561u, 5u);
        case 9: return uvec3(291080u, 4360u, 3u);
        case 10: return uvec3(571392u, 14879u, 5u);
        case 11: return uvec3(841728u, 16912u, 5u);
        case 12: return uvec3(0u, 0u, 3u);
        case 13: return uvec3(135327u, 4228u, 5u);
        default: return uvec3(0);
    }
}
uint UL_TXT_OUT_at(int i) {
    switch (i) {
        case 0: return 0u;
        case 1: return 2u;
        case 2: return 3u;
        case 3: return 4u;
        case 4: return 5u;
        case 5: return 6u;
        case 6: return 7u;
        case 7: return 2u;
        case 8: return 8u;
        case 9: return 12u;
        case 10: return 9u;
        case 11: return 10u;
        case 12: return 11u;
        case 13: return 11u;
        case 14: return 5u;
        case 15: return 7u;
        case 16: return 2u;
        default: return 0u;
    }
}
uint UL_TXT_IN_at(int i) {
    switch (i) {
        case 0: return 1u;
        case 1: return 4u;
        case 2: return 5u;
        case 3: return 6u;
        case 4: return 7u;
        case 5: return 2u;
        case 6: return 8u;
        case 7: return 12u;
        case 8: return 9u;
        case 9: return 10u;
        case 10: return 11u;
        case 11: return 11u;
        case 12: return 5u;
        case 13: return 7u;
        case 14: return 2u;
        default: return 0u;
    }
}
uint UL_TXT_END_at(int i) {
    switch (i) {
        case 0: return 13u;
        case 1: return 10u;
        case 2: return 11u;
        case 3: return 11u;
        case 4: return 5u;
        case 5: return 7u;
        case 6: return 2u;
        case 7: return 12u;
        case 8: return 3u;
        case 9: return 4u;
        case 10: return 5u;
        case 11: return 6u;
        case 12: return 10u;
        case 13: return 6u;
        default: return 0u;
    }
}
const float ULV_POSTS_K = 14.0;
const vec3 ULV_LINE = vec3(0.22, 0.42, 0.8);
const vec3 ULV_CELL = vec3(9000.0, 4600.0, 9000.0);
const float ULV_ISLE_FAR = 48000.0;
const float ULV_SIGN_D = 1280.0;
const float ULV_SIGN_CELL = 16.0;
const float ULV_SIGN_Y = 128.0;
const int ULV_SIGN_NX = 100;
const int ULV_SIGN_NY = 14;
const float ULV_SIGN_ON = 3.6;
const float ULV_SIGN_PRINT = 1.3;
const float ULV_SIGN_OFF = 37.35;
const vec3 ULV_SIGN_TEXT = vec3(0.8, 0.92, 1.0);
const vec3 ULV_SIGN_BAR = vec3(0.42, 1.0, 0.6);
const float ULV_SIGN_PY = 1300.0;
const float ULV_SIGN_PW = 700.0;
const float ULV_TAU = 5.5;
const float ULV_VT = 74.8;
const float ULV_LIFE = 12.0;
const float ULV_RISE = 0.66;
const float ULV_RISE_FAR = 0.5;
const float ULV_RISE_MID = 0.22;
const float ULV_RISE_VAR = 0.1;
const float ULV_UP = 11.0;
const float ULV_UP_MORE = 0.6;
const float ULV_UP_V = -2.6;
const float ULV_SHEET = 170.0;
const float ULV_SHEET_T = 3.7749999;
const uint ULA_MAGIC = 1431060736u;
const uint ULA_WORD = 3u;
const float ULA_EVERY = 2.0;
const float ULV_BODY = 4.0;
const float ULV_ROAM = 4.0;
const uint UL_LAND = 16u;
const uint ULF_MAGIC = 1431062065u;
const uint ULF_MAT = 32u;
const uint ULF_D0_ = 288u;
const int ULF_R0_ = 16;
const uint ULF_DN = 3568u;
const int ULF_QN = 16;
const uint ULF_COLS = 9728u;
const uint ULF_CHUNK = 258u;
const float ULF_REACH = 16.0;
const float ULF_RISE = 1.0;
const float ULF_SKIN = 0.32;
const float ULF_YLO = -64.0;
const float UL_SWP_SEEN = 18.0;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }
vec3 orbDdy(vec3 v) { return -dFdy(v); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

uniform sampler2D _group_0_binding_8_fs;

uniform sampler2D _group_0_binding_10_fs;

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

uint md_len_read() {
    uvec2 d_14 = uvec2(textureSize(_group_0_binding_5_fs, 0).xy);
    uvec4 _e10 = texelFetch(_group_0_binding_5_fs, ivec2(0, (int(d_14.y) - 1)), 0);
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

uint bs_levels() {
    vec4 _e5 = texelFetch(_group_0_binding_10_fs, ivec2(0, 0), 0);
    return uint(_e5.x);
}

vec4 bs_sample(vec2 st, int layer, float lv) {
    vec4 r_11 = texelFetch(_group_0_binding_10_fs, ivec2((layer & 1023), (layer >> 10u)), 0);
    vec4 _e17 = textureLod(_group_0_binding_8_fs, vec2((r_11.xy + (st * r_11.zw))), lv);
    return _e17;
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
    float f_9 = _group_0_binding_4_fs.view_params.y;
    return ((n_5 * f_9) / ((depth_1 * (f_9 - n_5)) + n_5));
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
    vec3 lo_4 = (c_1 / vec3(12.92));
    vec3 hi_3 = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi_3, lo_4, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_5 = (c_2 * 12.92);
    vec3 hi_4 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_4, lo_5, lessThanEqual(c_2, vec3(0.0031308)));
}

float tune_knob(uint slot, float d_1) {
    bool local_59 = false;
    bool local_60 = false;
    uint _e2 = md_len();
    if (!((_e2 < 17u))) {
        uint _e10 = md_at((_e2 - 1u));
        local_59 = (_e10 != 1414876741u);
    } else {
        local_59 = true;
    }
    bool _e14 = local_59;
    if (!(_e14)) {
        local_60 = (slot >= TUNE_SLOTS);
    } else {
        local_60 = true;
    }
    bool _e21 = local_60;
    if (_e21) {
        return d_1;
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
    int i_19 = int((_e5 + 0.5));
    if ((i_19 <= 0)) {
        return c_3;
    }
    switch(i_19) {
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
    vec2 i_20 = floor(p_2);
    vec2 f_10 = fract(p_2);
    vec2 u_9 = ((f_10 * f_10) * (vec2(3.0) - (2.0 * f_10)));
    float _e10 = hash21_(i_20);
    float _e15 = hash21_((i_20 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_20 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_20 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_9.x), mix(_e20, _e25, u_9.x), u_9.y);
}

float fbm(vec2 p_3) {
    vec2 o_9 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_9);
    vec2 q2_ = ((q1_ * 2.03) + o_9);
    vec2 q3_ = ((q2_ * 2.03) + o_9);
    vec2 q4_ = ((q3_ * 2.03) + o_9);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_21 = floor(p_4);
    vec3 f_11 = fract(p_4);
    vec3 u_10 = ((f_11 * f_11) * (vec3(3.0) - (2.0 * f_11)));
    float _e10 = hash31_(i_21);
    float _e16 = hash31_((i_21 + vec3(1.0, 0.0, 0.0)));
    float a_16 = mix(_e10, _e16, u_10.x);
    float _e24 = hash31_((i_21 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_21 + vec3(1.0, 1.0, 0.0)));
    float b_7 = mix(_e24, _e30, u_10.x);
    float _e38 = hash31_((i_21 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_21 + vec3(1.0, 0.0, 1.0)));
    float c_27 = mix(_e38, _e44, u_10.x);
    float _e52 = hash31_((i_21 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_21 + vec3(1.0, 1.0, 1.0)));
    float d_15 = mix(_e52, _e58, u_10.x);
    return mix(mix(a_16, b_7, u_10.y), mix(c_27, d_15, u_10.y), u_10.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_12 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_12 = ((q_12 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_12);
    float _e22 = vnoise3_(r_12);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_9 = ((x * 747796405u) + 2891336453u);
    uint w_15 = (((s_9 >> ((s_9 >> 28u) + 4u)) ^ s_9) * 277803737u);
    return ((w_15 >> 22u) ^ w_15);
}

float fh21_(vec2 p_6) {
    uvec2 q_13 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_13.y);
    uint _e8 = pcg((q_13.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_14 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_14.z);
    uint _e9 = pcg((q_14.y ^ _e7));
    uint _e11 = pcg((q_14.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_22 = floor(p_8);
    vec2 f_12 = fract(p_8);
    vec2 u_11 = ((f_12 * f_12) * (vec2(3.0) - (2.0 * f_12)));
    float _e10 = fh21_(i_22);
    float _e15 = fh21_((i_22 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_22 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_22 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_11.x), mix(_e22, _e27, u_11.x), u_11.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_23 = floor(p_10);
    vec3 f_13 = fract(p_10);
    vec3 u_12 = ((f_13 * f_13) * (vec3(3.0) - (2.0 * f_13)));
    float _e10 = fh31_(i_23);
    float _e16 = fh31_((i_23 + vec3(1.0, 0.0, 0.0)));
    float a_17 = mix(_e10, _e16, u_12.x);
    float _e24 = fh31_((i_23 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_23 + vec3(1.0, 1.0, 0.0)));
    float b_8 = mix(_e24, _e30, u_12.x);
    float _e38 = fh31_((i_23 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_23 + vec3(1.0, 0.0, 1.0)));
    float c_28 = mix(_e38, _e44, u_12.x);
    float _e52 = fh31_((i_23 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_23 + vec3(1.0, 1.0, 1.0)));
    float d_16 = mix(_e52, _e58, u_12.x);
    return mix(mix(a_17, b_8, u_12.y), mix(c_28, d_16, u_12.y), u_12.z);
}

float ffbm3_(vec3 p_11) {
    float _e1 = fvnoise3_(p_11);
    float _e11 = fvnoise3_(((p_11 * 2.07) + vec3(5.1, 1.3, 7.7)));
    return ((0.62 * _e1) + (0.38 * _e11));
}

vec3 lava_ramp(float x_1) {
    vec3 c_4 = vec3(0.0);
    float h_5 = clamp(x_1, 0.0, 1.0);
    c_4 = mix(vec3(0.02, 0.0, 0.0), vec3(0.7, 0.05, 0.0), smoothstep(0.0, 0.3, h_5));
    vec3 _e15 = c_4;
    c_4 = mix(_e15, vec3(1.0, 0.38, 0.02), smoothstep(0.25, 0.55, h_5));
    vec3 _e24 = c_4;
    c_4 = mix(_e24, vec3(1.0, 0.85, 0.35), smoothstep(0.5, 0.8, h_5));
    vec3 _e33 = c_4;
    c_4 = mix(_e33, vec3(1.0, 1.0, 1.0), smoothstep(0.8, 1.0, h_5));
    vec3 _e42 = c_4;
    return _e42;
}

vec3 gold_ramp(float x_2) {
    vec3 c_5 = vec3(0.0);
    float h_6 = clamp(x_2, 0.0, 1.0);
    c_5 = mix(vec3(0.12, 0.05, 0.0), vec3(0.85, 0.45, 0.05), smoothstep(0.0, 0.3, h_6));
    vec3 _e15 = c_5;
    c_5 = mix(_e15, vec3(1.0, 0.82, 0.3), smoothstep(0.25, 0.6, h_6));
    vec3 _e24 = c_5;
    c_5 = mix(_e24, vec3(1.0, 0.98, 0.9), smoothstep(0.6, 1.0, h_6));
    vec3 _e33 = c_5;
    return _e33;
}

vec3 plasma_ramp(float x_3) {
    vec3 c_6 = vec3(0.0);
    float h_7 = clamp(x_3, 0.0, 1.0);
    c_6 = mix(vec3(0.0), vec3(0.35, 0.08, 0.6), smoothstep(0.05, 0.3, h_7));
    vec3 _e13 = c_6;
    c_6 = mix(_e13, vec3(0.3, 0.6, 2.2), smoothstep(0.25, 0.55, h_7));
    vec3 _e22 = c_6;
    c_6 = mix(_e22, vec3(1.2, 2.0, 3.0), smoothstep(0.5, 0.8, h_7));
    vec3 _e31 = c_6;
    c_6 = mix(_e31, vec3(4.0, 4.0, 4.2), smoothstep(0.8, 1.0, h_7));
    vec3 _e40 = c_6;
    return _e40;
}

float th_is(float i_2) {
    float _e1 = laser();
    return (1.0 - step(0.5, abs((_e1 - i_2))));
}

vec3 pick2_(vec3 a_2, vec3 b) {
    float _e3 = th_is(0.0);
    float _e6 = th_is(1.0);
    return ((a_2 * _e3) + (b * _e6));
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
    float c_29 = cos(_e0);
    float s_10 = sin(_e0);
    return vec4(c_29, s_10, -(s_10), c_29);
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

vec3 bolt_line(vec2 p_13, vec2 a_3, vec2 b_1, float seed_1, float tq_1, float wid) {
    vec2 ab = (b_1 - a_3);
    float len_1 = max(length(ab), 0.0001);
    vec2 dir_4 = (ab / vec2(len_1));
    vec2 nrm_1 = vec2(-(dir_4.y), dir_4.x);
    vec2 ap = (p_13 - a_3);
    float u_13 = clamp((dot(ap, dir_4) / len_1), 0.0, 1.0);
    float _e23 = bolt_disp(len_1, u_13, seed_1, tq_1);
    float off_1 = (dot(ap, nrm_1) - _e23);
    float along_1 = (dot(ap, dir_4) - (u_13 * len_1));
    float d_17 = length(vec2(off_1, along_1));
    float w_16 = (wid * (1.0 - (0.75 * u_13)));
    float core_2 = exp(-(pow((d_17 / w_16), 2.0)));
    float g_5 = (1.0 / (1.0 + pow((d_17 / (w_16 * 3.0)), 2.0)));
    return vec3(core_2, (g_5 * g_5), u_13);
}

vec2 seg_soft(vec2 p_14, vec2 a_4, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_4);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_14 = clamp((dot((p_14 - a_4), ab_1) / l2_), 0.0, 1.0);
    float d_18 = length((p_14 - (a_4 + (ab_1 * u_14))));
    float ww = (w * (1.0 - (0.65 * u_14)));
    return vec2(exp(-(pow((d_18 / ww), 2.0))), (1.0 / (1.0 + pow((d_18 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_18 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_19 = ((r * cos(a_18)) - (R * 0.5));
    return (exp(-(pow((d_19 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
}

vec3 axis_hit(vec2 c_7, vec2 v2_, float vv, float cam_y, float rdy) {
    float t = 0.0;
    float d_2 = 0.0;
    t = length(c_7);
    d_2 = length(c_7);
    if ((vv > 1e-5)) {
        t = (dot(c_7, v2_) / vv);
        float _e13 = t;
        d_2 = length((c_7 - (v2_ * _e13)));
    }
    float _e17 = t;
    float _e18 = d_2;
    float _e19 = t;
    return vec3(_e17, _e18, (cam_y + (rdy * _e19)));
}

vec3 bh_sky(vec3 d_3, float seed_2) {
    vec3 q_15 = (d_3 * 140.0);
    vec3 f_14 = (fract(q_15) - vec3(0.5));
    float _e11 = fh31_((floor(q_15) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_14, f_14)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_3 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_3 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_2 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze_2);
}

vec3 disk_ramp(float x_5) {
    vec3 c_8 = vec3(0.0);
    float h_8 = clamp(x_5, 0.0, 1.0);
    c_8 = mix(vec3(0.0), vec3(0.7, 0.07, 0.02), smoothstep(0.0, 0.25, h_8));
    vec3 _e13 = c_8;
    c_8 = mix(_e13, vec3(2.4, 0.75, 0.12), smoothstep(0.2, 0.5, h_8));
    vec3 _e22 = c_8;
    c_8 = mix(_e22, vec3(3.4, 2.5, 1.35), smoothstep(0.45, 0.75, h_8));
    vec3 _e31 = c_8;
    c_8 = mix(_e31, vec3(3.2, 3.6, 5.0), smoothstep(0.75, 1.0, h_8));
    vec3 _e40 = c_8;
    return _e40;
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

vec3 rot_axis(vec3 v_3, vec3 a_5, float ang_1) {
    float c_30 = cos(ang_1);
    float s_11 = sin(ang_1);
    return (((v_3 * c_30) + (cross(a_5, v_3) * s_11)) + ((a_5 * dot(a_5, v_3)) * (1.0 - c_30)));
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

vec3 bh_redshift(float r_3, float rs_1) {
    float z = sqrt(clamp((1.0 - (rs_1 / max(r_3, 0.001))), 0.0, 1.0));
    return vec3(pow(z, 0.7), pow(z, 1.6), pow(z, 2.6));
}

vec4 bh_chunk(vec3 c_9, vec3 rd, vec3 u_4, float k_1, float hs, vec3 ax, float ang_2, vec3 H, float rs_2) {
    bool local_61 = false;
    bool local_62 = false;
    float sk = sqrt(k_1);
    vec3 ro_3 = -(c_9);
    vec3 ro_s = (((ro_3 - (u_4 * dot(u_4, ro_3))) * sk) + ((u_4 * dot(u_4, ro_3)) / vec3(k_1)));
    vec3 rd_s = (((rd - (u_4 * dot(u_4, rd))) * sk) + ((u_4 * dot(u_4, rd)) / vec3(k_1)));
    vec3 _e30 = rot_axis(ro_s, ax, -(ang_2));
    vec3 ro_l = (_e30 / vec3(hs));
    vec3 _e34 = rot_axis(rd_s, ax, -(ang_2));
    vec3 rd_l = (_e34 / vec3(hs));
    vec3 inv = (vec3(1.0) / mix(rd_l, vec3(1e-6), lessThan(abs(rd_l), vec3(1e-6))));
    vec3 ta_3 = ((vec3(-1.0) - ro_l) * inv);
    vec3 tb_2 = ((vec3(1.0) - ro_l) * inv);
    vec3 tlo = min(ta_3, tb_2);
    vec3 thi = max(ta_3, tb_2);
    float tn = max(max(tlo.x, tlo.y), tlo.z);
    float tf = min(min(thi.x, thi.y), thi.z);
    if (!((tf < tn))) {
        local_61 = (tn < 0.0);
    } else {
        local_61 = true;
    }
    bool _e74 = local_61;
    if (!(_e74)) {
        local_62 = (length(((rd * tn) - H)) < rs_2);
    } else {
        local_62 = true;
    }
    bool _e83 = local_62;
    if (_e83) {
        return vec4(-1.0);
    }
    return vec4(tn, (ro_l + (rd_l * tn)));
}

vec3 bh_chunk_n(vec3 lp, vec3 u_5, float k_2, vec3 ax_1, float ang_3) {
    vec3 nl = vec3(0.0);
    bool local_63 = false;
    vec3 al = abs(lp);
    nl = vec3(0.0, sign(lp.y), 0.0);
    if ((al.x >= al.y)) {
        local_63 = (al.x >= al.z);
    } else {
        local_63 = false;
    }
    bool _e21 = local_63;
    if (_e21) {
        nl = vec3(sign(lp.x), 0.0, 0.0);
    } else {
        if ((al.z >= al.y)) {
            nl = vec3(0.0, 0.0, sign(lp.z));
        }
    }
    vec3 _e35 = nl;
    vec3 _e36 = rot_axis(_e35, ax_1, ang_3);
    return normalize((((_e36 - (u_5 * dot(u_5, _e36))) * sqrt(k_2)) + ((u_5 * dot(u_5, _e36)) / vec3(k_2))));
}

Piece debris_piece(int i_3, float ft, float seed_7, vec3 cam, vec3 tgt, vec3 H_1, vec3 n, float rs_3) {
    Piece pc = Piece(vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec4(0.0), 0.0);
    vec3 c_10 = vec3(0.0);
    float alive = 0.0;
    bool local_64 = false;
    float stretch = 0.0;
    bool local_65 = false;
    bool local_66 = false;
    pc.alive = 0.0;
    pc.k = 1.0;
    pc.glow = 0.0;
    pc.u = vec3(0.0, 1.0, 0.0);
    pc.c = vec3(0.0);
    float fi_9 = float(i_3);
    float _e24 = debris_t(fi_9);
    float s_12 = (min(ft, BH_END) - _e24);
    if ((s_12 <= 0.0)) {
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
    float ub = (s_12 / T_in);
    float l0_2 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_2) / _e32) * sqrt(((_e32 + l0_2) / _e32)));
    float u_15 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_3, 0.6);
    float _e89 = bh_fall(_e32, u_15);
    float th_1 = (_e31 - (((3.0 + (3.0 * _e37)) * u_15) * u_15));
    float lift = smoothstep(0.0, 0.45, u_15);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th_1), 0.0, sin(th_1)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_15));
    vec3 dp = (H_1 + (((E1_ * cos(th_1)) + (E2_ * sin(th_1))) * _e89));
    c_10 = (mix(gp, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_12);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_15, lag_2);
    if (!(!(flung))) {
        local_64 = (ub < u_f);
    } else {
        local_64 = true;
    }
    bool _e171 = local_64;
    stretch = (_e171 ? -(_e163) : 1.0);
    if (flung) {
        local_65 = (ub > u_f);
    } else {
        local_65 = false;
    }
    bool _e179 = local_65;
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
    pc.tide = vec4(_e32, l0_2, u_15, lag_2);
    pc.r = _e89;
    if (flung) {
        local_66 = (ub > u_f);
    } else {
        local_66 = false;
    }
    bool _e253 = local_66;
    pc.glow = ((_e253 ? 0.0 : smoothstep((rsn * 4.0), (rsn * 1.2), _e89)) * float((ft <= BH_END)));
    float _e261 = alive;
    pc.alive = _e261;
    Piece _e262 = pc;
    return _e262;
}

vec3 debris_tex(int kind, vec2 px, bool top, float side_y, float seed_8) {
    bool local_67 = false;
    float _e12 = fh21_((px + vec2((seed_8 * 3.1), (float(kind) * 17.0))));
    float _e18 = fh21_(((px * 1.7) + vec2(5.0, seed_8)));
    switch(kind) {
        case 0: {
            if (!(top)) {
                local_67 = (side_y > 0.8);
            } else {
                local_67 = true;
            }
            bool _e25 = local_67;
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
    vec3 i_24 = floor(p_15);
    vec3 f_15 = (p_15 - i_24);
    vec3 u_16 = (((f_15 * f_15) * f_15) * ((f_15 * ((f_15 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_24);
    float n000_ = dot(_e15, f_15);
    vec3 _e22 = grad3_((i_24 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_15 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_24 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_15 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_24 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_15 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_24 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_15 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_24 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_15 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_24 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_15 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_24 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_15 - vec3(1.0, 1.0, 1.0)));
    float x0_ = mix(mix(n000_, n100_, u_16.x), mix(n010_, n110_, u_16.x), u_16.y);
    float x1_ = mix(mix(n001_, n101_, u_16.x), mix(n011_, n111_, u_16.x), u_16.y);
    return ((mix(x0_, x1_, u_16.z) * 0.75) + 0.5);
}

float gfbm3_(vec3 p_16, int octaves) {
    vec3 q_2 = vec3(0.0);
    float a_6 = 0.5;
    float s = 0.0;
    float w_2 = 0.0;
    int o_1 = 0;
    mat3x3 m_8 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
    q_2 = p_16;
    bool loop_init = true;
    while(true) {
        if (!loop_init) {
            int _e47 = o_1;
            o_1 = (_e47 + 1);
        }
        loop_init = false;
        int _e24 = o_1;
        if ((_e24 < octaves)) {
        } else {
            break;
        }
        {
            float _e26 = s;
            float _e27 = a_6;
            vec3 _e28 = q_2;
            float _e29 = gnoise3_(_e28);
            s = (_e26 + (_e27 * _e29));
            float _e32 = w_2;
            float _e33 = a_6;
            w_2 = (_e32 + _e33);
            vec3 _e35 = q_2;
            q_2 = (((m_8 * _e35) * 2.03) + vec3(1.7, 9.2, 5.3));
            float _e44 = a_6;
            a_6 = (_e44 * 0.5);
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
    vec2 i_25 = floor(p_17);
    vec2 f_16 = (p_17 - i_25);
    vec2 u_17 = (((f_16 * f_16) * f_16) * ((f_16 * ((f_16 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_25);
    float a_19 = dot(_e15, f_16);
    vec2 _e21 = grad2_((i_25 + vec2(1.0, 0.0)));
    float b_9 = dot(_e21, (f_16 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_25 + vec2(0.0, 1.0)));
    float c_31 = dot(_e31, (f_16 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_25 + vec2(1.0, 1.0)));
    float d_20 = dot(_e41, (f_16 - vec2(1.0, 1.0)));
    return ((mix(mix(a_19, b_9, u_17.x), mix(c_31, d_20, u_17.x), u_17.y) * 0.9) + 0.5);
}

float gfbm2_(vec2 p_18) {
    mat2x2 m_9 = mat2x2(vec2(0.8, 0.6), vec2(-0.6, 0.8));
    vec2 q1_1 = (((m_9 * p_18) * 2.03) + vec2(1.7, 9.2));
    vec2 q2_1 = (((m_9 * q1_1) * 2.01) + vec2(5.3, 2.8));
    float _e22 = gnoise2_(p_18);
    float _e25 = gnoise2_(q1_1);
    float _e29 = gnoise2_(q2_1);
    return ((((0.5 * _e22) + (0.25 * _e25)) + (0.125 * _e29)) / 0.875);
}

float ign(vec2 px_1) {
    return fract((52.982918 * fract(dot(px_1, vec2(0.06711056, 0.00583715)))));
}

float mh(uint i_7, uint seed_10, uint k_3) {
    uint _e3 = pcg(k_3);
    uint _e5 = pcg((seed_10 ^ _e3));
    uint _e7 = pcg((i_7 ^ _e5));
    return (float(_e7) * 2.3283064e-10);
}

vec3 met_where(float fi_4, float seed_11) {
    uint i_26 = uint(fi_4);
    uint s_13 = uint(seed_11);
    float _e5 = mh(i_26, s_13, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_26, s_13, 6u);
        uint c_32 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_32, s_13, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_32, s_13, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_26, s_13, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_26, s_13, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_32, s_13, 3u);
        float _e54 = mh(i_26, s_13, 9u);
        return vec3(pos, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_26, s_13, 1u);
    float a_20 = (_e60 * TAU);
    float _e65 = mh(i_26, s_13, 2u);
    float r_13 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_26, s_13, 3u);
    return vec3((cos(a_20) * r_13), (sin(a_20) * r_13), (2.5 + (9.5 * _e75)));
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
    float phi_1 = ((fract((seed_15 * 0.0911)) * TAU) + (((_e11 - 0.5) * 0.45) * spread));
    float _e20 = fh21_(vec2(fi_8, 37.0));
    float e_3 = (elev + (((_e20 - 0.5) * 0.3) * spread));
    return vec3((cos(e_3) * cos(phi_1)), sin(e_3), (cos(e_3) * sin(phi_1)));
}

vec3 ray_seg(vec3 rd_2, vec3 a_7, vec3 b_3) {
    float s_1 = 0.0;
    vec3 ab_2 = (b_3 - a_7);
    float l2_1 = max(dot(ab_2, ab_2), 1e-6);
    float rab = dot(rd_2, ab_2);
    float den = (l2_1 - (rab * rab));
    s_1 = clamp(((den > 1e-6) ? (((rab * dot(rd_2, a_7)) - dot(a_7, ab_2)) / den) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_23 = max(dot(rd_2, (a_7 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_23) - a_7), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_23) - (a_7 + (ab_2 * _e37)))), t_23, _e42);
}

float ms_sweep(float t_1) {
    float s_14 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_14 * s_14) * (3.0 - (2.0 * s_14)));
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
        float u_18 = (td / MS_OUT);
        float lead = (((MS_FAR * u_18) * u_18) * u_18);
        float lag_3 = (MS_FAR * pow(u_18, 4.5));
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
    float ta_4 = max((t_2 - MS_ARRIVE), 0.0);
    far_1 = (MS_COAST * exp((-(ta_4) / 1.3)));
    if ((style_1 == 2)) {
        float s_15 = (1.0 + (70.0 * exp((-(ta_4) * 13.0))));
        if (up_3) {
            f.sy = s_15;
        } else {
            f.sx = s_15;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_15 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_19 = clamp((ta_4 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_19), 4.0)));
            float s_16 = max((1.0 - pow((1.0 - u_19), 2.2)), 0.002);
            f.sx = s_16;
            f.sz = s_16;
            f.sy = s_16;
        } else {
            float _e99 = far_1;
            far_1 = (_e99 + (MS_FAR * pow((1.0 - clamp((ta_4 / MS_SNAP), 0.0, 1.0)), 5.0)));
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
    bool local_77 = false;
    if ((t_3 >= MS_ARRIVE)) {
        local_77 = (t_3 < 23.3);
    } else {
        local_77 = false;
    }
    bool _e8 = local_77;
    return _e8;
}

vec2 ms_local(MsFrame f_1, vec2 p_19) {
    vec2 r_14 = (p_19 - f_1.c);
    return vec2(((((dot(r_14, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_14, f_1.sd) / f_1.sz));
}

vec2 ms_world(MsFrame f_2, vec2 q_3) {
    return ((f_2.c + (f_2.ax * ((f_2.shift + f_2.px) + ((q_3.x - f_2.px) * f_2.sx)))) + (f_2.sd * (q_3.y * f_2.sz)));
}

float ms_sponson(float x_6) {
    return (32.0 * (step(abs((x_6 + 150.0)), 70.0) + step(abs((x_6 - 130.0)), 70.0)));
}

float ms_half_w(float x_7) {
    float _e2 = ms_sponson(x_7);
    return min((MS_HW + _e2), (MS_HW - ((180.0 * (x_7 - 340.0)) / MS_TAPER)));
}

float ms_outline(vec2 q_4, float inset) {
    float d_4 = 0.0;
    vec2 a_21 = abs(q_4);
    float _e11 = ms_sponson(q_4.x);
    d_4 = max(((a_21.x - MS_HL) + inset), (((a_21.y - MS_HW) - _e11) + inset));
    float _e16 = d_4;
    d_4 = max(_e16, ((((a_21.x + a_21.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_4;
    return max(_e29, ((((a_21.y + (0.8181818 * (q_4.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
}

float ms_hangar(vec2 q_5) {
    return max((abs((q_5.x - -290.0)) - 90.0), (abs((q_5.y - 0.0)) - 100.0));
}

float ms_tier(vec2 q_6, int k_4) {
    float d_5 = 0.0;
    if ((k_4 == 0)) {
        float _e9 = ms_outline(q_6, 30.0);
        float ridge = max((abs(q_6.y) - 70.0), _e9);
        float _e20 = ms_outline(q_6, 42.0);
        float engines = max(max((abs(q_6.y) - 170.0), (q_6.x + 430.0)), _e20);
        float _e23 = ms_hangar(q_6);
        return max(min(ridge, engines), -(_e23));
    }
    if ((k_4 == 1)) {
        float _e29 = ms_outline(q_6, 40.0);
        d_5 = _e29;
        float cell_2 = floor((q_6.x / 140.0));
        float bay = max((abs((q_6.x - ((cell_2 + 0.5) * 140.0))) - 36.0), (176.0 - abs(q_6.y)));
        float _e49 = d_5;
        float _e58 = fh21_(vec2(cell_2, ((sign(q_6.y) * 3.0) + 11.0)));
        d_5 = max(_e49, ((_e58 > 0.35) ? -(bay) : -1000000000.0));
        float trench = max((abs((abs(q_6.y) - 119.0)) - 7.0), (abs((q_6.x + 60.0)) - 360.0));
        float _e78 = d_5;
        float _e81 = ms_hangar(q_6);
        return max(max(_e78, -(trench)), -(_e81));
    }
    float _e93 = fh21_(vec2(floor((q_6.x / 100.0)), (sign(q_6.y) + 3.0)));
    float step_in = (step(0.5, _e93) * step(abs(q_6.x), 500.0));
    float _e102 = ms_outline(q_6, 0.0);
    return (_e102 + (8.0 * step_in));
}

float ms_eye(vec2 q_7) {
    return (length((q_7 - vec2(70.0, 0.0))) - MS_EYE_R);
}

float ms_tier_h(int k_5) {
    return ((k_5 < 2) ? ((k_5 == 0) ? 0.0 : MS_TIER_B) : ((k_5 == 2) ? MS_TIER_C : MS_TOP));
}

MsHit ms_recess(MsFrame f_3, vec3 cam_1, vec3 rd_3, float t_lo, float up, int which) {
    MsHit hit_1 = MsHit(0.0, vec2(0.0), 0.0, 0);
    float a_8 = 0.0;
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
    a_8 = t_lo;
    b_4 = t_c;
    bool loop_init_1 = true;
    while(true) {
        if (!loop_init_1) {
            int _e61 = i_8;
            i_8 = (_e61 + 1);
        }
        loop_init_1 = false;
        int _e41 = i_8;
        if ((_e41 < 5)) {
        } else {
            break;
        }
        {
            float _e44 = a_8;
            float _e45 = b_4;
            float m_10 = (0.5 * (_e44 + _e45));
            vec2 _e53 = ms_local(f_3, (cam_1.xz + (rd_3.xz * m_10)));
            float _e54 = ms_hangar(_e53);
            float _e55 = ms_eye(_e53);
            if ((((which == 0) ? _e55 : _e54) < 0.0)) {
                a_8 = m_10;
            } else {
                b_4 = m_10;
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
    bool local_78 = false;
    int k_6 = 0;
    bool local_79 = false;
    bool local_80 = false;
    bool local_81 = false;
    float a_9 = 0.0;
    float b_5 = 0.0;
    int i_9 = 0;
    hit_2.t = 1000000000.0;
    hit_2.q = vec2(0.0);
    hit_2.h = 0.0;
    hit_2.kind = -1;
    if (!((rd_4.y < 0.001))) {
        local_78 = (cam_2.y > f_4.y0_);
    } else {
        local_78 = true;
    }
    bool _e23 = local_78;
    if (_e23) {
        MsHit _e24 = hit_2;
        return _e24;
    }
    vec2 pa_7 = (cam_2.xz + (rd_4.xz * ((f_4.y0_ - cam_2.y) / rd_4.y)));
    vec2 pb = (cam_2.xz + (rd_4.xz * (((f_4.y0_ + (MS_TOP * f_4.sy)) - cam_2.y) / rd_4.y)));
    vec2 ab_3 = (pb - pa_7);
    vec2 _e50 = ms_world(f_4, vec2(0.0));
    float u_20 = clamp((dot((_e50 - pa_7), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa_7 + (ab_3 * u_20)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
        MsHit _e68 = hit_2;
        return _e68;
    }
    bool loop_init_2 = true;
    while(true) {
        if (!loop_init_2) {
            int _e202 = k_6;
            k_6 = (_e202 + 1);
        }
        loop_init_2 = false;
        int _e71 = k_6;
        if ((_e71 < 3)) {
        } else {
            break;
        }
        {
            int _e75 = k_6;
            float _e76 = ms_tier_h(_e75);
            float t_lo_1 = (((f_4.y0_ + (_e76 * f_4.sy)) - cam_2.y) / rd_4.y);
            int _e85 = k_6;
            float _e88 = ms_tier_h((_e85 + 1));
            float t_hi = (((f_4.y0_ + (_e88 * f_4.sy)) - cam_2.y) / rd_4.y);
            vec2 _e100 = ms_local(f_4, (cam_2.xz + (rd_4.xz * t_lo_1)));
            int _e101 = k_6;
            if ((_e101 == 1)) {
                float _e106 = ms_hangar(_e100);
                local_79 = (_e106 < 0.0);
            } else {
                local_79 = false;
            }
            bool _e110 = local_79;
            if (_e110) {
                float _e114 = ms_outline(_e100, 40.0);
                local_80 = (_e114 < 0.0);
            } else {
                local_80 = false;
            }
            bool _e118 = local_80;
            if (_e118) {
                MsHit _e121 = ms_recess(f_4, cam_2, rd_4, t_lo_1, MS_HANGAR_UP, 1);
                return _e121;
            }
            int _e122 = k_6;
            float _e123 = ms_tier(_e100, _e122);
            if ((_e123 < 0.0)) {
                int _e126 = k_6;
                if ((_e126 == 0)) {
                    float _e131 = ms_eye(_e100);
                    local_81 = (_e131 < 0.0);
                } else {
                    local_81 = false;
                }
                bool _e135 = local_81;
                if (_e135) {
                    MsHit _e138 = ms_recess(f_4, cam_2, rd_4, t_lo_1, MS_EYE_UP, 0);
                    return _e138;
                }
                hit_2.t = t_lo_1;
                hit_2.q = _e100;
                int _e142 = k_6;
                float _e143 = ms_tier_h(_e142);
                hit_2.h = _e143;
                int _e145 = k_6;
                hit_2.kind = _e145;
                MsHit _e146 = hit_2;
                return _e146;
            }
            vec2 _e151 = ms_local(f_4, (cam_2.xz + (rd_4.xz * t_hi)));
            int _e152 = k_6;
            float _e153 = ms_tier(_e151, _e152);
            if ((_e153 < 0.0)) {
                a_9 = t_lo_1;
                b_5 = t_hi;
                i_9 = 0;
                bool loop_init_3 = true;
                while(true) {
                    if (!loop_init_3) {
                        int _e177 = i_9;
                        i_9 = (_e177 + 1);
                    }
                    loop_init_3 = false;
                    int _e160 = i_9;
                    if ((_e160 < 5)) {
                    } else {
                        break;
                    }
                    {
                        float _e163 = a_9;
                        float _e164 = b_5;
                        float m_11 = (0.5 * (_e163 + _e164));
                        vec2 _e172 = ms_local(f_4, (cam_2.xz + (rd_4.xz * m_11)));
                        int _e173 = k_6;
                        float _e174 = ms_tier(_e172, _e173);
                        if ((_e174 < 0.0)) {
                            b_5 = m_11;
                        } else {
                            a_9 = m_11;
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

vec4 ms_plates(vec2 q_8, float fp) {
    float _e10 = fh21_((floor((q_8 / vec2(48.0))) + vec2(17.0, 3.0)));
    vec2 size = vec2(((_e10 > 0.45) ? 24.0 : 48.0), ((_e10 > 0.75) ? 24.0 : 48.0));
    vec2 c_33 = floor((q_8 / size));
    vec2 fr = (q_8 - (c_33 * size));
    float e_4 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_4)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_33 * vec2(1.0, 1.7)) + (size * 0.37)));
    return vec4(seam, _e59, size);
}

float ms_line(float d_6, float w_3, float fp_1) {
    float ww_1 = max(w_3, fp_1);
    return (exp(-(pow((d_6 / ww_1), 2.0))) * (w_3 / ww_1));
}

vec3 ms_env(vec3 r_4, vec3 haze, vec3 sun, float day) {
    float _e4 = luminance(haze);
    vec3 grey = mix(haze, vec3(_e4), 0.65);
    vec3 ground_1 = ((vec3(0.16, 0.17, 0.13) * (0.08 + (0.92 * day))) * mix(0.35, 1.0, smoothstep(-0.75, -0.3, r_4.y)));
    vec3 e_5 = mix(ground_1, (grey * 1.1), smoothstep(-0.28, 0.0, r_4.y));
    vec3 glare = (((vec3(1.0, 0.88, 0.7) * pow(max(dot(r_4, normalize(vec3(sun.x, -(abs(sun.y)), sun.z))), 0.0), 24.0)) * 1.1) * day);
    return (mix(e_5, (grey * 0.9), smoothstep(0.0, 0.5, r_4.y)) + glare);
}

vec3 ms_hull(MsHit h, MsFrame f_5, vec3 rd_5, float time_1, float lit, float chase_on, float core, float beam, vec3 focus, vec3 haze_1, float day_1, vec3 sun_1, float boost, float wake, float eng) {
    bool local_82 = false;
    bool local_83 = false;
    float tone = 1.0;
    float rough = 0.35;
    vec3 nl_1 = vec3(0.0, -1.0, 0.0);
    vec3 emit = vec3(0.0);
    bool local_84 = false;
    bool local_85 = false;
    bool local_86 = false;
    bool local_87 = false;
    bool local_88 = false;
    bool local_89 = false;
    bool local_90 = false;
    float s_2 = 0.0;
    bool local_91 = false;
    vec2 n2_ = vec2(0.0);
    bool local_92 = false;
    bool local_93 = false;
    bool local_94 = false;
    bool local_95 = false;
    vec3 c_11 = vec3(0.0);
    vec2 q_16 = h.q;
    float _e20 = _group_0_binding_4_fs.projection[1][1];
    float _e24 = _group_0_binding_4_fs.resolution.y;
    float pix_1 = (2.0 / (_e20 * _e24));
    if (!((h.kind == 3))) {
        local_82 = (h.kind == 5);
    } else {
        local_82 = true;
    }
    bool _e38 = local_82;
    if (!(_e38)) {
        local_83 = (h.kind == 7);
    } else {
        local_83 = true;
    }
    bool wall = local_83;
    float fp_2 = ((h.t * pix_1) / (wall ? 0.6 : max(rd_5.y, 0.12)));
    vec3 X = (rd_5 * h.t);
    vec3 green = vec3(0.12, 1.5, 0.3);
    float _e78 = fh21_((floor((q_16 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_16.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_16.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_4 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_16, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_16 / _e123.zw))), 9)));
        vec3 hv = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv.x - 0.5) * 0.45), -1.0, ((hv.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv.z));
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
                vec2 gd_1 = (abs((fract((qd / vec2(3.0))) - vec2(0.5))) * 3.0);
                float _e290 = tone;
                tone = (_e290 * mix(0.45, 0.7, clamp((min(gd_1.x, gd_1.y) / max(fp_2, 0.4)), 0.0, 1.0)));
                rough = 0.8;
            }
        } else {
            if ((_e123.y > 0.6)) {
                local_84 = (_e123.y < 0.7);
            } else {
                local_84 = false;
            }
            bool _e312 = local_84;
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
            local_85 = (abs(q_16.y) > 70.0);
        } else {
            local_85 = false;
        }
        bool _e379 = local_85;
        if (_e379) {
            float lz = ((abs(q_16.y) - 70.0) / 34.0);
            float fl_1 = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl_1) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl_1)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_16 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_86 = (abs(q_16.x) < 440.0);
            } else {
                local_86 = false;
            }
            bool _e443 = local_86;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_16.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_16.x > 310.0)) {
            local_87 = (h.kind > 0);
        } else {
            local_87 = false;
        }
        bool _e481 = local_87;
        if (_e481) {
            vec2 sc = floor((q_16 / vec2(16.0)));
            float _e490 = fh21_((sc + vec2(5.0, 83.0)));
            vec2 dv = (q_16 - ((sc + vec2(0.5)) * 16.0));
            float dd_2 = length(dv);
            if ((_e490 > 0.45)) {
                local_88 = (dd_2 < 5.0);
            } else {
                local_88 = false;
            }
            bool _e505 = local_88;
            if (_e505) {
                nl_1 = normalize(vec3((dv.x / 5.0), -(sqrt(max((1.0 - ((dd_2 * dd_2) / 25.0)), 0.05))), (dv.y / 5.0)));
                tone = 1.3;
                rough = 0.1;
                vec3 _e525 = emit;
                float _e531 = ms_line(dd_2, 0.6, fp_2);
                emit = (_e525 + (((vec3(0.4, 2.6, 0.5) * _e531) * step(0.75, _e490)) * step(0.6, fract(((time_1 * 0.7) + (_e490 * 9.0))))));
            } else {
                if ((_e490 > 0.3)) {
                    local_89 = (dd_2 < 6.0);
                } else {
                    local_89 = false;
                }
                bool _e553 = local_89;
                if (_e553) {
                    float _e554 = tone;
                    tone = (_e554 * (0.4 + (0.6 * smoothstep(0.5, 1.0, (abs((fract((dd_2 / 2.0)) - 0.5)) * 2.0)))));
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
            local_90 = (_e592 < 2.0);
        } else {
            local_90 = false;
        }
        bool _e596 = local_90;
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
        emit = (_e667 + ((green * _e668) * glow_4));
        if ((h.kind > 0)) {
            float row = floor((q_16.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_16.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_16.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_91 = (_e698 > 0.72);
            } else {
                local_91 = false;
            }
            bool _e706 = local_91;
            if (_e706) {
                float d_21 = length((q_16 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_21, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx_1 = floor((q_16.x / 40.0));
            float lx = ((cx_1 * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_22 = length((q_16 - vec2(lx, (sign(q_16.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx_1 * 0.11))));
            vec3 rc = ((q_16.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_22, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_6 = (q_16 - vec2(70.0, 0.0));
            float re = length(e_6);
            float ae = atan(e_6.y, e_6.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_6 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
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
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_4));
        } else {
            if ((h.kind == 6)) {
                vec2 hq = (q_16 - vec2(-290.0, 0.0));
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
                    int k_22 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_16 + vec2(1.0, 0.0)), k_22);
                    float _e1017 = ms_tier((q_16 - vec2(1.0, 0.0)), k_22);
                    float _e1023 = ms_tier((q_16 + vec2(0.0, 1.0)), k_22);
                    float _e1028 = ms_tier((q_16 - vec2(0.0, 1.0)), k_22);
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
                float u_21 = ((h.kind == 5) ? (atan(q_16.y, (q_16.x - MS_EM_X)) * MS_EYE_R) : dot(q_16, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_2 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_2));
                float _e1125 = fh21_(vec2(floor((u_21 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_21 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_21 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_21 / 3.5)) - 0.5)), 0.3));
                vec3 _e1173 = emit;
                emit = (_e1173 + (((((vec3(0.45, 1.5, 0.5) * win) * clamp((1.6 - (fp_2 / 2.5)), 0.0, 1.0)) * boost) * on_1) * ((h.kind == 7) ? 2.0 : 1.0)));
                vec3 _e1195 = emit;
                float _e1200 = ms_line((MS_TOP - h.h), 0.8, fp_2);
                emit = (_e1195 + (((green * _e1200) * glow_4) * ((h.kind == 3) ? 1.0 : 0.0)));
                if ((h.kind == 3)) {
                    float _e1217 = n2_.x;
                    local_92 = (_e1217 > 0.8);
                } else {
                    local_92 = false;
                }
                bool _e1221 = local_92;
                if (_e1221) {
                    local_93 = (q_16.x > 556.0);
                } else {
                    local_93 = false;
                }
                bool _e1228 = local_93;
                if (_e1228) {
                    float rib = (abs((fract((q_16.y / 14.0)) - 0.5)) * 14.0);
                    float _e1238 = tone;
                    tone = (_e1238 * mix(1.0, (0.5 + (0.6 * smoothstep(1.0, 3.0, rib))), clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0)));
                    vec3 _e1254 = emit;
                    float _e1260 = ms_line(abs((h.h - 75.0)), 1.2, fp_2);
                    emit = (_e1254 + (((green * _e1260) * (0.4 + glow_4)) * 1.5));
                }
                if ((h.kind == 3)) {
                    float _e1274 = n2_.x;
                    local_94 = (_e1274 < -0.8);
                } else {
                    local_94 = false;
                }
                bool _e1278 = local_94;
                if (_e1278) {
                    bool big = (h.h > MS_TIER_C);
                    float pitch = (big ? 90.0 : 50.0);
                    float r_15 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_16.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_23 = length(vec2((q_16.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_95 = (d_23 < (r_15 * 1.3));
                    } else {
                        local_95 = false;
                    }
                    bool _e1314 = local_95;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_23, r_15)));
                        float _e1323 = ms_line((d_23 - r_15), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_15 * 0.2), r_15, d_23)) * 1.2));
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
    vec3 r_16 = reflect(rd_5, n_6);
    float cosv = max(dot(-(rd_5), n_6), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_16, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_16, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_6, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_6, sun_1), 0.0)));
    vec3 lf_1 = (X - focus);
    vec3 _e1459 = c_11;
    vec3 _e1464 = ship_tint(vec3(0.4, 2.0, 0.6));
    c_11 = (_e1459 + (((((metal * _e1464) * ((core * 0.8) + (beam * 1.6))) * 4000.0) / vec3((dot(lf_1, lf_1) + 2500.0))) * 0.3));
    float hz_1 = (1.0 - exp((-(h.t) / 3000.0)));
    vec3 _e1489 = c_11;
    vec3 _e1495 = emit;
    vec3 _e1496 = ship_tint(_e1495);
    return (mix(_e1489, (haze_1 * 0.6), (hz_1 * 0.35)) + (_e1496 * exp((-(h.t) / 3000.0))));
}

vec2 ms_air(vec2 uv_3, vec3 cam_3, vec3 p0_, bool sky0_, float stir, float tr, float wake_1, MsFrame base_1, MsFrame f_6, float time_2, float seed_16, float k_7) {
    vec2 off = vec2(0.0);
    bool local_96 = false;
    bool local_97 = false;
    bool local_98 = false;
    bool local_99 = false;
    bool local_100 = false;
    bool local_101 = false;
    bool local_102 = false;
    bool local_103 = false;
    bool local_104 = false;
    if ((stir > 0.001)) {
        local_96 = !(sky0_);
    } else {
        local_96 = false;
    }
    bool _e21 = local_96;
    if (_e21) {
        local_97 = (abs(((p0_.y - CLOUD_Y) - 2.0)) < 6.0);
    } else {
        local_97 = false;
    }
    bool _e33 = local_97;
    if (_e33) {
        float _e41 = gnoise2_(((p0_.xz * 0.012) + vec2((time_2 * 0.35), seed_16)));
        float _e50 = gnoise2_(((p0_.xz * 0.012) + vec2(7.0, (time_2 * 0.3))));
        vec2 sw_2 = (vec2(_e41, _e50) - vec2(0.5));
        vec2 _e55 = off;
        off = (_e55 + ((((sw_2 * 0.014) * stir) * stir) * k_7));
    }
    vec3 _e63 = world_offset(uv_3, RAY_DEPTH);
    vec3 rd0_ = normalize(_e63);
    if ((tr > 0.0)) {
        local_98 = (tr < 6.0);
    } else {
        local_98 = false;
    }
    bool _e72 = local_98;
    if (_e72) {
        local_99 = (abs(rd0_.y) > 0.001);
    } else {
        local_99 = false;
    }
    bool _e80 = local_99;
    if (_e80) {
        float t_cl = ((CLOUD_Y - cam_3.y) / rd0_.y);
        if ((t_cl > 0.0)) {
            if (!(sky0_)) {
                local_101 = (t_cl < (length((p0_ - cam_3)) + 40.0));
            } else {
                local_101 = true;
            }
            bool _e99 = local_101;
            local_100 = _e99;
        } else {
            local_100 = false;
        }
        bool _e101 = local_100;
        if (_e101) {
            float rr_3 = length(((cam_3.xz + (rd0_.xz * t_cl)) - base_1.c));
            float ripple = (exp(-(pow(((rr_3 - (tr * 650.0)) / (40.0 + (tr * 15.0))), 2.0))) * exp((-(tr) * 0.8)));
            vec3 _e133 = project_rel((vec3(base_1.c.x, CLOUD_Y, base_1.c.y) - cam_3));
            vec2 rdir = (uv_3 - _e133.xy);
            vec2 _e136 = off;
            off = (_e136 + (((((rdir / vec2(max(length(rdir), 0.0001))) * ripple) * 0.012) * _e133.z) * k_7));
        }
    }
    if ((wake_1 > 0.0)) {
        local_102 = (wake_1 < 1.2);
    } else {
        local_102 = false;
    }
    bool _e156 = local_102;
    if (_e156) {
        local_103 = (rd0_.y > 0.001);
    } else {
        local_103 = false;
    }
    bool _e163 = local_103;
    if (_e163) {
        local_104 = (cam_3.y < base_1.y0_);
    } else {
        local_104 = false;
    }
    bool _e170 = local_104;
    if (_e170) {
        vec2 _e182 = ms_local(f_6, (cam_3.xz + (rd0_.xz * (((base_1.y0_ + 20.0) - cam_3.y) / rd0_.y))));
        float _e184 = ms_tier(_e182, 2);
        float m_12 = (exp(-(pow((_e184 / 18.0), 2.0))) * (1.0 - (wake_1 / 1.2)));
        if ((m_12 > 0.01)) {
            float _e207 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(0.0, (time_2 * 6.0))));
            float _e217 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(17.0, (time_2 * 5.0))));
            vec2 hw_1 = (vec2(_e207, _e217) - vec2(0.5));
            vec2 _e222 = off;
            off = (_e222 + (((hw_1 * 0.006) * m_12) * k_7));
        }
    }
    vec2 _e228 = off;
    return _e228;
}

vec3 ms_arrival_fx(MsFrame f_7, MsFrame base_2, vec3 cam_4, vec3 rd_6, bool sky_1, float scene_len_1, float ta, int mode_1, int style_2, bool blurring, bool present, float k_8) {
    vec3 add = vec3(0.0);
    bool local_105 = false;
    bool local_106 = false;
    bool local_107 = false;
    bool local_108 = false;
    bool local_109 = false;
    bool local_110 = false;
    bool local_111 = false;
    bool local_112 = false;
    int j = 0;
    bool local_113 = false;
    if ((style_2 == 1)) {
        local_105 = (ta >= 0.0);
    } else {
        local_105 = false;
    }
    bool _e22 = local_105;
    if (_e22) {
        local_106 = (ta < MS_IN);
    } else {
        local_106 = false;
    }
    bool _e28 = local_106;
    if (_e28) {
        vec2 _e31 = ms_world(f_7, vec2(0.0));
        vec2 _e40 = ms_world(f_7, vec2(0.0));
        vec3 pc_1 = (vec3(_e31.x, (f_7.y0_ + (40.0 * f_7.sy)), _e40.y) - cam_4);
        float tp_1 = dot(pc_1, rd_6);
        if ((tp_1 > 0.0)) {
            if (!(sky_1)) {
                local_108 = (tp_1 < scene_len_1);
            } else {
                local_108 = true;
            }
            bool _e54 = local_108;
            local_107 = _e54;
        } else {
            local_107 = false;
        }
        bool _e56 = local_107;
        if (_e56) {
            float ang_4 = (length((pc_1 - (rd_6 * tp_1))) / tp_1);
            float born_1 = pow((1.0 - f_7.sx), 1.5);
            vec3 _e66 = add;
            add = (_e66 + ((((vec3(4.0, 6.0, 4.0) * exp(-(pow((ang_4 / 0.0025), 2.0)))) + ((vec3(0.4, 1.6, 0.5) * exp((-(ang_4) / 0.012))) * 0.5)) * born_1) * k_8));
        }
    }
    if ((style_2 == 2)) {
        local_109 = (ta > -0.3);
    } else {
        local_109 = false;
    }
    bool _e100 = local_109;
    if (_e100) {
        local_110 = (ta < 0.06);
    } else {
        local_110 = false;
    }
    bool _e106 = local_110;
    if (_e106) {
        bool up_4 = (mode_1 == 4);
        float head = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_4 ? 0.0 : head), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_4 ? 0.0 : (head - 30000.0)), 0.0));
        float ya_1 = (base_2.y0_ + (up_4 ? ((MS_TOP - head) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya_1, _e123.y) - cam_4), (vec3(_e130.x, (ya_1 + (up_4 ? 30000.0 : 0.0)), _e130.y) - cam_4));
        float w_17 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_111 = (_e151.y > scene_len_1);
        } else {
            local_111 = false;
        }
        bool _e163 = local_111;
        float vis = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_17), 2.0)))) * (3.0 / w_17)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis) * k_8));
    }
    if (blurring) {
        local_112 = present;
    } else {
        local_112 = false;
    }
    bool _e200 = local_112;
    if (_e200) {
        bool loop_init_4 = true;
        while(true) {
            if (!loop_init_4) {
                int _e280 = j;
                j = (_e280 + 1);
            }
            loop_init_4 = false;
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
                float w_18 = max((16.0 + (30.0 * _e236.z)), (_e236.y * 0.0015));
                if (!(sky_1)) {
                    local_113 = (_e236.y > scene_len_1);
                } else {
                    local_113 = false;
                }
                bool _e252 = local_113;
                float vis_1 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_18), 2.0)))) * (16.0 / w_18)) * (1.0 - _e236.z)) * 0.8) * vis_1) * k_8));
            }
        }
    }
    vec3 _e283 = add;
    vec3 _e284 = ship_tint(_e283);
    return _e284;
}

vec3 ms_charge_fx(MsFrame f_8, vec3 cam_5, vec3 rdb, vec3 focus_1, bool sky_2, float scene_len_2, float ship_t, float conv_env, float core_env, bool present_1, float time_3, float k_9) {
    vec3 add_1 = vec3(0.0);
    bool local_114 = false;
    int i_10 = 0;
    bool local_115 = false;
    bool local_116 = false;
    bool local_117 = false;
    bool local_118 = false;
    if ((conv_env > 0.001)) {
        local_114 = present_1;
    } else {
        local_114 = false;
    }
    bool _e20 = local_114;
    if (_e20) {
        bool loop_init_5 = true;
        while(true) {
            if (!loop_init_5) {
                int _e124 = i_10;
                i_10 = (_e124 + 1);
            }
            loop_init_5 = false;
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
                float w_19 = max((1.2 + (0.8 * core_env)), (_e48.y * 0.0012));
                if (!(sky_2)) {
                    local_115 = (_e48.y > scene_len_2);
                } else {
                    local_115 = false;
                }
                bool _e63 = local_115;
                if (!(_e63)) {
                    local_116 = (_e48.y > (ship_t + 1.0));
                } else {
                    local_116 = true;
                }
                bool _e72 = local_116;
                float vis_2 = (_e72 ? 0.0 : 1.0);
                int _e78 = i_10;
                float flick_1 = (0.8 + (0.2 * sin(((time_3 * 40.0) + (float(_e78) * 2.1)))));
                vec3 _e88 = add_1;
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_19 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_19 * 2.5)), 2.0))))) * (1.2 / w_19)) * conv_env) * flick_1) * vis_2) * k_9));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_3 = dot(focus_1, rdb);
        if ((tc_3 > 0.0)) {
            float dc = length((focus_1 - (rdb * tc_3)));
            float R_1 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
            if (!(sky_2)) {
                local_117 = (tc_3 > scene_len_2);
            } else {
                local_117 = false;
            }
            bool _e152 = local_117;
            if (!(_e152)) {
                local_118 = (tc_3 > (ship_t + 2.0));
            } else {
                local_118 = true;
            }
            bool _e160 = local_118;
            float vis_3 = (_e160 ? 0.2 : 1.0);
            vec3 _e164 = add_1;
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_1), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_1))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_1 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_9));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

float ul_drop(float s_3) {
    float u_22 = max((s_3 - UL_GIVE), 0.0);
    return ((8.5 * u_22) * u_22);
}

ivec2 ul_cc() {
    vec2 _e0 = anchor_xz();
    return ivec2(floor((_e0 / vec2(16.0))));
}

vec3 ul_lcam() {
    ivec2 _e0 = ul_cc();
    vec4 _e3 = _group_0_binding_4_fs.camera_position;
    vec3 _e16 = camera_rest();
    return ((_e3.xyz - vec3((float(_e0.x) * 16.0), 0.0, (float(_e0.y) * 16.0))) + _e16);
}

vec3 ul_mid() {
    ivec2 _e0 = ul_cc();
    vec2 c_34 = ((vec2(_e0) * 16.0) + vec2(8.0));
    float _e8 = block_y();
    return vec3(c_34.x, (_e8 + 1.0), c_34.y);
}

vec2 ul_aim() {
    vec2 _e0 = anchor_xz();
    ivec2 _e1 = ul_cc();
    return (floor((_e0 - (vec2(_e1) * 16.0))) + vec2(0.5));
}

bool ul_ready() {
    bool local_119 = false;
    uint _e0 = md_len();
    if ((_e0 > 1u)) {
        uint _e6 = md_at(0u);
        local_119 = (_e6 == UL_MAGIC);
    } else {
        local_119 = false;
    }
    bool _e10 = local_119;
    return _e10;
}

float ul_h(int i_11, int j_1, uint salt) {
    float _e3 = seed_v();
    uint s_17 = uint((max(_e3, 0.0) + 0.5));
    uint _e14 = pcg((s_17 ^ (salt * 2654435769u)));
    uint _e16 = pcg((uint(j_1) ^ _e14));
    uint _e18 = pcg((uint(i_11) ^ _e16));
    return (float((_e18 >> 8u)) / 16777216.0);
}

UlTile ul_tile(ivec2 c_12, int least) {
    UlTile o_2 = UlTile(0, ivec2(0), 0.0);
    int l_1 = 3;
    bool local_120 = false;
    bool loop_init_6 = true;
    while(true) {
        if (!loop_init_6) {
            int _e55 = l_1;
            l_1 = (_e55 - 1);
        }
        loop_init_6 = false;
        int _e5 = l_1;
        if ((_e5 >= 1)) {
        } else {
            break;
        }
        {
            int _e9 = l_1;
            int _e13 = l_1;
            ivec2 q_17 = ivec2((c_12.x >> uint(_e9)), (c_12.y >> uint(_e13)));
            int _e17 = l_1;
            float side_3 = float((1 << uint(_e17)));
            float d_24 = length((((vec2(q_17) + vec2(0.5)) * side_3) - vec2(0.5)));
            int _e31 = l_1;
            int _e37 = l_1;
            float least_d = ((_e37 == 1) ? 14.0 : ((_e31 == 2) ? 26.0 : 50.0));
            if (!((d_24 >= least_d))) {
                int _e46 = l_1;
                local_120 = (_e46 == least);
            } else {
                local_120 = true;
            }
            bool _e49 = local_120;
            if (_e49) {
                int _e51 = l_1;
                o_2.lvl = _e51;
                o_2.q = q_17;
                o_2.d = d_24;
                UlTile _e54 = o_2;
                return _e54;
            }
        }
    }
    o_2.lvl = 0;
    o_2.q = c_12;
    o_2.d = length(vec2(c_12));
    UlTile _e64 = o_2;
    return _e64;
}

float ul_back(float d_7) {
    return ((33.15 + ((d_7 > UL_BACK_MID) ? UL_BACK_GAP : 0.0)) + ((UL_BACK_RUN * d_7) / (d_7 + UL_BACK_D)));
}

float ul_wave_d(float x_in, float run) {
    float x_8 = 0.0;
    float x0_1 = ((run * UL_BACK_MID) / 24.3);
    x_8 = x_in;
    float _e7 = x_8;
    if ((_e7 > x0_1)) {
        float _e9 = x_8;
        x_8 = max((_e9 - UL_BACK_GAP), x0_1);
    }
    float _e13 = x_8;
    if ((_e13 <= 0.0)) {
        return 0.0;
    }
    float _e17 = x_8;
    float u_23 = (_e17 / run);
    return ((UL_BACK_D * u_23) / max((1.0 - u_23), 1e-6));
}

float ul_back_d(float tt) {
    float _e6 = ul_wave_d(((tt - UL_RELOAD) - UL_BACK0_), UL_BACK_RUN);
    return _e6;
}

UlWhen ul_far(float dd, float h_1) {
    UlWhen w_4 = UlWhen(0.0, 0.0);
    float u_24 = (log((max(dd, UL_RC) / UL_RC)) / 1.8506);
    if ((u_24 <= 1.0)) {
        w_4.out_ = ((UL_T0_ - (5.1 * u_24)) + ((0.5 * (h_1 - 0.5)) * (1.0 - (0.5 * u_24))));
    } else {
        float k_23 = clamp(((dd - UL_DF) / 100.0), 0.0, 1.0);
        w_4.out_ = ((UL_FAR0_ - (0.5999999 * k_23)) + (0.15 * (h_1 - 0.5)));
    }
    float _e43 = ul_back(dd);
    w_4.back = ((_e43 + UL_BACK_LAND) + (0.15 * (h_1 - 0.5)));
    UlWhen _e51 = w_4;
    return _e51;
}

UlWhen ul_when(ivec2 c_13) {
    UlWhen w_5 = UlWhen(0.0, 0.0);
    bool local_121 = false;
    float dd_1 = 0.0;
    bool local_122 = false;
    float t_4 = 0.0;
    if ((c_13.x == 0)) {
        local_121 = (c_13.y == 0);
    } else {
        local_121 = false;
    }
    bool _e11 = local_121;
    if (_e11) {
        w_5.out_ = 1000000000.0;
        w_5.back = 0.0;
        UlWhen _e16 = w_5;
        return _e16;
    }
    UlTile _e18 = ul_tile(c_13, 0);
    float _e29 = ul_h(_e18.q.x, _e18.q.y, ((uint(_e18.lvl) * 16u) + 2u));
    dd_1 = _e18.d;
    if ((_e18.lvl == 0)) {
        float _e35 = dd_1;
        float _e40 = ul_h(c_13.x, c_13.y, 1u);
        dd_1 = (_e35 + (UL_RAG * (_e40 - 0.5)));
    }
    if (!((_e18.lvl > 0))) {
        float _e51 = dd_1;
        local_122 = (_e51 > UL_RC);
    } else {
        local_122 = true;
    }
    bool _e55 = local_122;
    if (_e55) {
        float _e56 = dd_1;
        UlWhen _e57 = ul_far(_e56, _e29);
        return _e57;
    }
    if ((max(abs(c_13.x), abs(c_13.y)) == 1)) {
        float a_23 = atan(float(c_13.y), float(c_13.x));
        int k_24 = ((int(roundEven((a_23 / 0.7853982))) + 8) % 8);
        float _e80 = seed_v();
        int rank = (((k_24 * 3) + int((uint((max(_e80, 0.0) + 0.5)) % 8u))) % 8);
        w_5.out_ = (24.800001 + (0.3 * float(rank)));
    } else {
        float _e98 = dd_1;
        float u_25 = (1.0 - pow((max(_e98, 0.0) / UL_RC), 0.7692308));
        t_4 = ((UL_T0_ + (18.0 * u_25)) + (1.2 * (_e29 - 0.5)));
        float _e120 = ul_h(c_13.x, c_13.y, 3u);
        if ((_e120 < 0.05)) {
            float _e123 = t_4;
            float _e129 = ul_h(c_13.x, c_13.y, 4u);
            t_4 = ((_e123 + 1.5) + (2.5 * _e129));
        }
        float _e134 = t_4;
        w_5.out_ = clamp(_e134, 8.599999, 24.400002);
    }
    float _e139 = dd_1;
    float _e142 = ul_back(max(_e139, 0.0));
    w_5.back = (_e142 + UL_BACK_LAND);
    UlWhen _e145 = w_5;
    return _e145;
}

bool ul_real(ivec2 c_14) {
    bool local_123 = false;
    bool local_124 = false;
    float l_5 = length(vec2(c_14));
    if (!((l_5 > 12.8))) {
        if ((c_14.x == 0)) {
            local_124 = (c_14.y == 0);
        } else {
            local_124 = false;
        }
        bool _e17 = local_124;
        local_123 = _e17;
    } else {
        local_123 = true;
    }
    bool _e19 = local_123;
    if (_e19) {
        return false;
    }
    float _e25 = ul_h(c_14.x, c_14.y, 1u);
    return ((l_5 + (UL_RAG * (_e25 - 0.5))) <= UL_RC);
}

float ul_sky_back(float d_8, float h_2) {
    float _e2 = ul_back(d_8);
    return (_e2 + (0.12 * (h_2 - 0.5)));
}

UlWhen ul_sky_tile_when(UlTile tl) {
    UlWhen w_6 = UlWhen(0.0, 0.0);
    float _e11 = ul_h(tl.q.x, tl.q.y, ((uint(tl.lvl) * 16u) + 7u));
    if ((tl.d > UL_RC)) {
        UlWhen _e17 = ul_far(tl.d, _e11);
        w_6 = _e17;
        float _e20 = w_6.out_;
        w_6.out_ = (_e20 + 0.35);
    } else {
        float u_26 = (1.0 - pow((tl.d / UL_RC), 0.7692308));
        w_6.out_ = min(((9.55 + (17.100002 * u_26)) + (0.8 * (_e11 - 0.5))), 26.800001);
    }
    float _e44 = ul_sky_back(tl.d, _e11);
    w_6.back = _e44;
    UlWhen _e45 = w_6;
    return _e45;
}

UlWhen ul_sky_when(ivec2 c_15) {
    UlTile _e2 = ul_tile(c_15, 1);
    UlWhen _e3 = ul_sky_tile_when(_e2);
    return _e3;
}

float ul_scan_r(float t_5) {
    float u_27 = ((t_5 - UL_SCAN_T0_) / 2.9);
    if ((u_27 <= 0.0)) {
        return -1.0;
    }
    return ((UL_SCAN_A * (exp((UL_SCAN_K * min(u_27, 1.0))) - 1.0)) + (max((t_5 - UL_SCAN), 0.0) * UL_SCAN_FAST));
}

float ul_scan_at(float r_5) {
    float tp_2 = (UL_SCAN_T0_ + ((2.9 * log((1.0 + (min(r_5, UL_SCAN_R) / UL_SCAN_A)))) / UL_SCAN_K));
    return min((tp_2 + (max((r_5 - UL_SCAN_R), 0.0) / UL_SCAN_FAST)), 3.45);
}

float ul_fin_r(float t_6) {
    float u_28 = ((t_6 - UL_FIN_GO) / UL_FIN_RUN);
    if ((u_28 <= 0.0)) {
        return (UL_FIN_R + ((UL_FIN_GO - t_6) * UL_SCAN_FAST));
    }
    return (UL_FIN_A * (exp((UL_FIN_K * (1.0 - min(u_28, 1.0)))) - 1.0));
}

float ul_fin_at(float r_6) {
    float tp_3 = (UL_FIN_GO + (UL_FIN_RUN * (1.0 - (log((1.0 + (min(r_6, UL_FIN_R) / UL_FIN_A))) / UL_FIN_K))));
    return max((tp_3 - (max((r_6 - UL_FIN_R), 0.0) / UL_SCAN_FAST)), 36.77);
}

float ul_fin_v(float r_7) {
    return ((r_7 < UL_FIN_R) ? (1.5384616 * (r_7 + UL_FIN_A)) : UL_SCAN_FAST);
}

float ul_swp_at(float r_8) {
    return min((log((1.0 + (r_8 / UL_SWP_A))) / UL_SWP_K), UL_SWP_RUN);
}

float ul_swp_v(float r_9) {
    return (UL_SWP_K * (r_9 + UL_SWP_A));
}

float ul_swp_r(float s_4) {
    return (UL_SWP_A * (exp((UL_SWP_K * max(s_4, 0.0))) - 1.0));
}

int ul_stage(UlWhen w_7, float t_7) {
    if ((t_7 >= w_7.back)) {
        float r_17 = (t_7 - w_7.back);
        return ((r_17 < 0.1) ? 3 : ((r_17 < 0.2) ? 2 : 0));
    }
    float s_18 = (t_7 - w_7.out_);
    return ((s_18 >= 0.0) ? 4 : ((s_18 >= -0.45) ? 3 : ((s_18 >= -0.9) ? 2 : ((s_18 >= -1.4) ? 1 : 0))));
}

bool ul_text(ivec2 g, int which_1) {
    bool local_125 = false;
    bool local_126 = false;
    bool local_127 = false;
    int x_9 = 0;
    uint i_12 = 0u;
    uint k_10 = 0u;
    bool local_128 = false;
    if (!((g.y < 0))) {
        local_125 = (g.y > 7);
    } else {
        local_125 = true;
    }
    bool _e12 = local_125;
    if (!(_e12)) {
        local_126 = (g.x < 0);
    } else {
        local_126 = true;
    }
    bool _e20 = local_126;
    if (!(_e20)) {
        local_127 = (g.x > 90);
    } else {
        local_127 = true;
    }
    bool _e28 = local_127;
    if (_e28) {
        return false;
    }
    uint n_7 = ((which_1 == 2) ? 14u : ((which_1 == 1) ? 15u : 17u));
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            uint _e103 = i_12;
            i_12 = (_e103 + 1u);
        }
        loop_init_7 = false;
        uint _e43 = i_12;
        if ((_e43 < n_7)) {
        } else {
            break;
        }
        {
            k_10 = 0u;
            if ((which_1 == 2)) {
                uint _e50 = i_12;
                k_10 = UL_TXT_END_at(int(_e50));
            } else {
                if ((which_1 == 1)) {
                    uint _e55 = i_12;
                    k_10 = UL_TXT_IN_at(int(_e55));
                } else {
                    uint _e58 = i_12;
                    k_10 = UL_TXT_OUT_at(int(_e58));
                }
            }
            uint _e61 = k_10;
            uvec3 glyph = UL_GLYPHS_at(int(_e61));
            int wd = int(glyph.z);
            int _e66 = x_9;
            if ((g.x >= _e66)) {
                int _e71 = x_9;
                local_128 = (g.x < (_e71 + wd));
            } else {
                local_128 = false;
            }
            bool _e75 = local_128;
            if (_e75) {
                uint rows = ((g.y < 4) ? glyph.x : glyph.y);
                int _e88 = x_9;
                uint bit = uint(((5 * (g.y % 4)) + (4 - (g.x - _e88))));
                return (((rows >> bit) & 1u) == 1u);
            }
            int _e99 = x_9;
            x_9 = ((_e99 + wd) + 1);
        }
    }
    return false;
}

vec3 ul_missing(vec3 p_20, vec3 n_2, float cell) {
    vec2 q_9 = vec2(0.0);
    bool local_129 = false;
    vec3 a_24 = abs(n_2);
    q_9 = p_20.xz;
    if ((a_24.x > a_24.y)) {
        local_129 = (a_24.x > a_24.z);
    } else {
        local_129 = false;
    }
    bool _e15 = local_129;
    if (_e15) {
        q_9 = p_20.zy;
    } else {
        if ((a_24.z > a_24.y)) {
            q_9 = p_20.xy;
        }
    }
    vec2 _e21 = q_9;
    ivec2 k_25 = ivec2(floor((_e21 / vec2(cell))));
    return ((((k_25.x + k_25.y) & 1) == 0) ? vec3(0.97, 0.0, 0.86) : vec3(0.0));
}

float ul_hole(vec2 uv_4, float depth_4, float dist) {
    float lf = 0.0;
    int k_11 = 1;
    int ax_2 = 0;
    bool local_130 = false;
    bool local_131 = false;
    float _e3 = linear_depth(depth_4);
    lf = _e3;
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e65 = k_11;
            k_11 = (_e65 + 1);
        }
        loop_init_8 = false;
        int _e7 = k_11;
        if ((_e7 <= 2)) {
        } else {
            break;
        }
        {
            ax_2 = 0;
            bool loop_init_9 = true;
            while(true) {
                if (!loop_init_9) {
                    int _e62 = ax_2;
                    ax_2 = (_e62 + 1);
                }
                loop_init_9 = false;
                int _e12 = ax_2;
                if ((_e12 < 2)) {
                } else {
                    break;
                }
                {
                    int _e15 = k_11;
                    int _e19 = k_11;
                    int _e23 = ax_2;
                    vec4 _e29 = _group_0_binding_4_fs.resolution;
                    vec2 off_2 = (((_e23 == 0) ? vec2(float(_e19), 0.0) : vec2(0.0, float(_e15))) * _e29.zw);
                    float _e33 = depth_at((uv_4 + off_2));
                    float _e35 = depth_at((uv_4 - off_2));
                    float _e36 = lf;
                    if ((_e36 == _e3)) {
                        bool _e40 = is_sky(_e33);
                        local_130 = !(_e40);
                    } else {
                        local_130 = false;
                    }
                    bool _e43 = local_130;
                    if (_e43) {
                        bool _e46 = is_sky(_e35);
                        local_131 = !(_e46);
                    } else {
                        local_131 = false;
                    }
                    bool _e49 = local_131;
                    if (_e49) {
                        float _e50 = linear_depth(_e33);
                        float _e51 = linear_depth(_e35);
                        if (((_e3 - max(_e50, _e51)) > (0.3 + (0.004 * dist)))) {
                            lf = (0.5 * (_e50 + _e51));
                        }
                    }
                }
            }
        }
    }
    float _e68 = lf;
    return (_e68 / _e3);
}

vec3 ul_face_of(vec3 p_21, float dist_1, vec3 n_3) {
    bool local_132 = false;
    bool local_133 = false;
    vec3 whole = abs((fract((p_21 + vec3(0.5))) - vec3(0.5)));
    float least_1 = min(whole.x, min(whole.y, whole.z));
    if ((least_1 >= (0.004 + (3e-5 * dist_1)))) {
        return n_3;
    }
    if ((whole.x > least_1)) {
        local_132 = (whole.y <= least_1);
    } else {
        local_132 = false;
    }
    bool _e31 = local_132;
    if ((whole.x > least_1)) {
        local_133 = (whole.y > least_1);
    } else {
        local_133 = false;
    }
    bool _e40 = local_133;
    return vec3(float((whole.x <= least_1)), float(_e31), float(_e40));
}

uint ulv_seed() {
    float _e0 = seed_v();
    return uint((max(_e0, 0.0) + 0.5));
}

float ulv_pa() {
    float _e3 = _group_0_binding_4_fs.view_params.w;
    float _e12 = _group_0_binding_4_fs.resolution.w;
    return ((2.0 * tan((0.5 * _e3))) * _e12);
}

vec3 ulv_base(vec3 rd_7) {
    vec3 c_16 = vec3(0.0);
    c_16 = mix(vec3(0.026, 0.04, 0.082), vec3(0.007, 0.01, 0.023), pow(clamp(rd_7.y, 0.0, 1.0), 0.45));
    vec3 _e15 = c_16;
    c_16 = mix(_e15, vec3(0.024, 0.05, 0.1), smoothstep(0.0, 0.9, -(rd_7.y)));
    float b_10 = (rd_7.y + 0.025);
    vec3 _e29 = c_16;
    return (_e29 + (vec3(0.012, 0.024, 0.048) * exp(((-(b_10) * b_10) / 0.003))));
}

float ulv_ring(float tt_1) {
    if ((tt_1 >= UL_RELOAD)) {
        float _e5 = ul_back_d((tt_1 - UL_BACK_LAND));
        return _e5;
    }
    if ((tt_1 < UL_SWEEP0_)) {
        return 1000000.0;
    }
    if ((tt_1 < UL_FAR0_)) {
        return (UL_DF + ((100.0 * (UL_FAR0_ - tt_1)) / 0.5999999));
    }
    if ((tt_1 < UL_T0_)) {
        return (UL_RC * pow(6.3636365, ((UL_T0_ - tt_1) / 5.1)));
    }
    return (UL_RC * pow(max((1.0 - ((tt_1 - UL_T0_) / 18.0)), 0.0), UL_P));
}

float ulv_sky_ring(float tt_2) {
    float x_14 = (tt_2 - 0.35);
    if ((x_14 < UL_T0_)) {
        float _e5 = ulv_ring(x_14);
        return _e5;
    }
    return (UL_RC * pow(max((1.0 - ((x_14 - UL_T0_) / 17.100002)), 0.0), UL_P));
}

float ulv_posts(vec2 o_in, float cy, vec3 rd_8, float pa, float rf, float far_2, float t_8) {
    vec2 d_9 = vec2(0.0);
    float acc_1 = 0.0;
    int l_2 = 0;
    vec2 o_3 = vec2(0.0);
    int k_12 = 0;
    vec2 cp = vec2(0.0);
    float m_13 = length(rd_8.xz);
    if ((m_13 < 0.02)) {
        return 0.0;
    }
    bool swap = (abs(rd_8.z) > abs(rd_8.x));
    d_9 = rd_8.xz;
    if (swap) {
        vec2 _e19 = d_9;
        d_9 = _e19.yx;
    }
    float _e22 = d_9.x;
    float inv_1 = (1.0 / _e22);
    float _e26 = d_9.x;
    float sa = sign(_e26);
    float _e29 = d_9.x;
    float across = (abs(_e29) / m_13);
    ivec2 _e32 = ul_cc();
    float r0_3 = max(rf, 15.0);
    float r1_ = ((r0_3 * 1.06) + 30.0);
    float _e43 = _group_0_binding_4_fs.resolution.x;
    int kmax = (14 + int((_e43 < 0.0)));
    float _e53 = _group_0_binding_4_fs.resolution.x;
    int levels = (5 + int((_e53 < 0.0)));
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            int _e267 = l_2;
            l_2 = (_e267 + 1);
        }
        loop_init_10 = false;
        int _e61 = l_2;
        if ((_e61 < levels)) {
        } else {
            break;
        }
        {
            int _e63 = l_2;
            int n_8 = (1 << uint((2 * _e63)));
            float side_4 = (16.0 * float(n_8));
            vec2 shift = (16.0 * vec2((_e32 & ivec2((n_8 - 1)))));
            o_3 = (o_in + shift);
            if (swap) {
                vec2 _e81 = o_3;
                o_3 = _e81.yx;
            }
            float whole_1 = (side_4 * ULV_POSTS_K);
            float reach_6 = min(whole_1, far_2);
            int _e86 = l_2;
            float hw_2 = (0.07 * exp2(float(_e86)));
            int _e91 = l_2;
            float gain_1 = pow(0.8, float(_e91));
            float _e96 = o_3.x;
            float a0_ = ((floor((_e96 / side_4)) + step(0.0, sa)) * side_4);
            k_12 = 0;
            bool loop_init_11 = true;
            while(true) {
                if (!loop_init_11) {
                    int _e264 = k_12;
                    k_12 = (_e264 + 1);
                }
                loop_init_11 = false;
                int _e105 = k_12;
                if ((_e105 < kmax)) {
                } else {
                    break;
                }
                {
                    int _e107 = k_12;
                    float a_25 = (a0_ + ((sa * float(_e107)) * side_4));
                    float _e113 = o_3.x;
                    float tk_2 = max(((a_25 - _e113) * inv_1), 0.01);
                    if ((tk_2 > reach_6)) {
                        break;
                    }
                    float _e120 = o_3.y;
                    float _e122 = d_9.y;
                    float b_11 = (_e120 + (_e122 * tk_2));
                    float bc = (roundEven((b_11 / side_4)) * side_4);
                    float e_7 = (abs((b_11 - bc)) * across);
                    float w_20 = (tk_2 * pa);
                    float hn = max((3.2 * hw_2), (1.5 * w_20));
                    if ((e_7 < (hn + (0.5 * w_20)))) {
                        float cov = clamp((((max(hw_2, (0.75 * w_20)) - e_7) / w_20) + 0.5), 0.0, 1.0);
                        float covn = clamp((((hn - e_7) / w_20) + 0.5), 0.0, 1.0);
                        cp = vec2(a_25, bc);
                        if (swap) {
                            vec2 _e156 = cp;
                            cp = _e156.yx;
                        }
                        vec2 _e158 = cp;
                        cp = (_e158 - shift);
                        vec2 _e160 = cp;
                        vec2 outw = (_e160 - vec2(8.0));
                        float x_15 = (tk_2 / whole_1);
                        float nearest = (1.0 - (x_15 * x_15));
                        float fade = ((((nearest * nearest) * gain_1) * smoothstep((r0_3 * r0_3), (r1_ * r1_), dot(outw, outw))) * smoothstep(2.0, 14.0, (tk_2 * m_13)));
                        vec2 _e180 = cp;
                        float h0_2 = fract(dot(_e180, vec2(0.04717986, 0.03561502)));
                        float y_1 = (cy + (rd_8.y * tk_2));
                        float run_1 = ((((y_1 / side_4) * 0.045) + (t_8 * (0.2 - (0.6 * h0_2)))) + (h0_2 * 7.0));
                        float pulse = (smoothstep(0.93, 1.0, (1.0 - (abs((fract(run_1) - 0.5)) * 2.0))) * step(fract((h0_2 * 5.3)), 0.4));
                        float wy = (w_20 / m_13);
                        float yy = abs((y_1 - ((4.0 * side_4) * roundEven((y_1 / (4.0 * side_4))))));
                        float joint = ((covn * clamp((((max((3.2 * hw_2), (1.5 * wy)) - yy) / wy) + 0.5), 0.0, 1.0)) * min(((3.2 * hw_2) / (1.5 * w_20)), 1.0));
                        float _e247 = acc_1;
                        acc_1 = (_e247 + ((((cov * min((hw_2 / (0.75 * w_20)), 1.0)) * (1.0 + (2.2 * pulse))) + (1.3 * joint)) * fade));
                    }
                }
            }
        }
    }
    float _e270 = acc_1;
    return _e270;
}

float ulv_rule(float x_10, float fx) {
    float lod_3 = max((0.5 * log2(((fx * 56.0) / 16.0))), 0.0);
    float l0_3 = floor(lod_3);
    float f_17 = (lod_3 - l0_3);
    float s0_3 = (16.0 * exp2((2.0 * l0_3)));
    float s1_1 = (4.0 * s0_3);
    float hp = (0.75 * fx);
    float c0_ = clamp((((hp - abs((x_10 - (s0_3 * roundEven((x_10 / s0_3)))))) / fx) + 0.5), 0.0, 1.0);
    float c1_ = clamp((((hp - abs((x_10 - (s1_1 * roundEven((x_10 / s1_1)))))) / fx) + 0.5), 0.0, 1.0);
    return (max((c0_ * (1.0 - f_17)), c1_) * (1.0 - smoothstep(4.0, 5.0, lod_3)));
}

float ulv_levels(vec2 o_in_1, float cy_1, vec3 rd_9, float pa_1, float far_3) {
    float acc_2 = 0.0;
    int k_13 = 0;
    float y = 0.0;
    float gain = 0.0;
    bool local_134 = false;
    float m_14 = max(length(rd_9.xz), 0.0001);
    vec2 hd = (rd_9.xz / vec2(m_14));
    float ay = max(abs(rd_9.y), 0.0001);
    float fx_1 = (pa_1 * sqrt(((hd.y * hd.y) + ((hd.x * hd.x) / (ay * ay)))));
    float fz = (pa_1 * sqrt(((hd.x * hd.x) + ((hd.y * hd.y) / (ay * ay)))));
    ivec2 _e38 = ul_cc();
    vec2 o_10 = (o_in_1 + (16.0 * vec2((_e38 & ivec2(255)))));
    float _e51 = _group_0_binding_4_fs.resolution.x;
    int n_9 = (6 + int((_e51 < 0.0)));
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            int _e129 = k_13;
            k_13 = (_e129 + 1);
        }
        loop_init_12 = false;
        int _e59 = k_13;
        if ((_e59 < n_9)) {
        } else {
            break;
        }
        {
            int _e61 = k_13;
            y = (-256.0 * exp2((2.0 * float(_e61))));
            int _e69 = k_13;
            gain = pow(0.8, float(_e69));
            int _e74 = k_13;
            if ((_e74 >= 4)) {
                int _e78 = k_13;
                y = (UL_SKY_H + (784.0 * exp2((2.0 * float((_e78 - 4))))));
                gain = 0.45;
            }
            float _e89 = y;
            float tk_3 = ((_e89 - cy_1) / rd_9.y);
            if ((tk_3 > 0.0)) {
                local_134 = (tk_3 < far_3);
            } else {
                local_134 = false;
            }
            bool _e99 = local_134;
            if (_e99) {
                vec2 p_25 = (o_10 + (rd_9.xz * tk_3));
                float _e105 = ulv_rule(p_25.x, (fx_1 * tk_3));
                float _e108 = ulv_rule(p_25.y, (fz * tk_3));
                float lum = max(_e105, _e108);
                float _e110 = acc_2;
                float _e111 = gain;
                float _e114 = y;
                acc_2 = (_e110 + (((lum * _e111) * exp((-(tk_3) / ((abs((_e114 - cy_1)) * 9.0) + 600.0)))) * smoothstep(0.004, 0.03, ay)));
            }
        }
    }
    float _e132 = acc_2;
    return _e132;
}

vec4 ulv_isle_tile(ivec2 g_1, uint id, uint kind_1, float t0_, float dur, float tr_1, float t_9) {
    float there = 0.0;
    float fall = -1.0;
    bool local_135 = false;
    bool local_136 = false;
    bool local_137 = false;
    uint _e12 = pcg((uint(g_1.y) ^ id));
    uint _e14 = pcg((uint(g_1.x) ^ _e12));
    float h1_2 = (float((_e14 & 255u)) / 255.0);
    float h2_ = (float(((_e14 >> 8u) & 255u)) / 255.0);
    float x_16 = (length((vec2(g_1) + vec2(0.5))) * tr_1);
    there = ((x_16 < (0.8 + (0.22 * h1_2))) ? 1.0 : 0.0);
    if (!((kind_1 == 1u))) {
        local_135 = (kind_1 == 2u);
    } else {
        local_135 = true;
    }
    bool _e52 = local_135;
    if (_e52) {
        if (!((g_1.x != 0))) {
            local_136 = (g_1.y != 0);
        } else {
            local_136 = true;
        }
        bool _e63 = local_136;
        if (_e63) {
            float s_19 = (t_9 - ((t0_ + (dur * (1.0 - pow(min(x_16, 1.0), 1.4)))) + (0.7 * (h2_ - 0.5))));
            if ((s_19 >= 0.0)) {
                fall = s_19;
                if ((s_19 > 1.7)) {
                    there = 0.0;
                }
            }
            if ((kind_1 == 2u)) {
                local_137 = (t_9 >= ((32.600002 + (3.8500001 * x_16)) + (0.2 * h2_)));
            } else {
                local_137 = false;
            }
            bool _e96 = local_137;
            if (_e96) {
                there = ((x_16 < (0.8 + (0.22 * h1_2))) ? 1.0 : 0.0);
                fall = -1.0;
            }
        }
    } else {
        if ((kind_1 == 3u)) {
            if ((t_9 < ((t0_ + ((0.5 * dur) * x_16)) + (0.3 * h2_)))) {
                there = 0.0;
            }
        }
    }
    float _e117 = there;
    float _e118 = fall;
    return vec4(_e117, _e118, h2_, x_16);
}

vec4 ulv_isle_land(vec3 o_4, vec3 rd_10, float rr, float tl_1, uint id_1, uint kind_2, float t0_1, float dur_1, float t_10, float climate, vec3 voidc, float small) {
    ivec2 g_2 = ivec2(0);
    vec2 tm = vec2(0.0);
    float tc = 0.0;
    int ax_3 = 2;
    int j_2 = 0;
    float top_1 = 0.0;
    vec3 surf = vec3(0.0);
    bool local_138 = false;
    bool local_139 = false;
    float gone_1 = 0.0;
    float drop = 0.0;
    float th = 0.0;
    vec3 c_17 = vec3(0.0);
    bool local_140 = false;
    bool local_141 = false;
    bool local_142 = false;
    float deep_1 = (0.42 * rr);
    float hstep = (0.2 * tl_1);
    float hbox = (1.06 * rr);
    float iy = (1.0 / ((abs(rd_10.y) < 1e-5) ? 1e-5 : rd_10.y));
    vec2 ih = (vec2(1.0) / mix(rd_10.xz, vec2(1e-5), lessThan(abs(rd_10.xz), vec2(1e-5))));
    float ya_2 = (((3.0 * hstep) - o_4.y) * iy);
    float yb_1 = (((-(deep_1) - (0.55 * rr)) - o_4.y) * iy);
    vec2 xa = ((vec2(-(hbox)) - o_4.xz) * ih);
    vec2 xb = ((vec2(hbox) - o_4.xz) * ih);
    vec2 lo_6 = min(xa, xb);
    vec2 hi_5 = max(xa, xb);
    float ta_5 = max(max(min(ya_2, yb_1), max(lo_6.x, lo_6.y)), 0.0);
    float tb_3 = min(max(ya_2, yb_1), min(hi_5.x, hi_5.y));
    if ((ta_5 >= tb_3)) {
        return vec4(0.0, 0.0, 0.0, -1.0);
    }
    vec3 p_26 = (o_4 + (rd_10 * (ta_5 + (0.002 * tl_1))));
    g_2 = ivec2(floor((p_26.xz / vec2(tl_1))));
    ivec2 st_4 = ivec2(sign(rd_10.xz));
    ivec2 _e94 = g_2;
    tm = ((((vec2(_e94) + step(vec2(0.0), rd_10.xz)) * tl_1) - o_4.xz) * ih);
    vec2 td_1 = abs((tl_1 * ih));
    tc = ta_5;
    vec2 off_3 = (vec2(float((id_1 & 1023u)), float(((id_1 >> 10u) & 1023u))) * 0.37);
    float _e125 = _group_0_binding_4_fs.resolution.x;
    int n_10 = (26 + int((_e125 < 0.0)));
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e384 = j_2;
            j_2 = (_e384 + 1);
        }
        loop_init_13 = false;
        int _e133 = j_2;
        if ((_e133 < n_10)) {
        } else {
            break;
        }
        {
            float _e136 = tm.x;
            float _e138 = tm.y;
            float te = min(min(_e136, _e138), tb_3);
            ivec2 _e141 = g_2;
            vec4 _e143 = ulv_isle_tile(_e141, id_1, kind_2, t0_1, dur_1, (tl_1 / rr), t_10);
            if ((_e143.x > 0.5)) {
                ivec2 _e147 = g_2;
                vec2 gf = vec2(_e147);
                float _e152 = fvnoise(((gf * 0.23) + off_3));
                float _e160 = fvnoise((((gf * 0.41) + off_3.yx) + vec2(31.0)));
                top_1 = (floor((clamp(((_e160 * 1.7) - 0.35), 0.0, 1.0) * 3.99)) * hstep);
                surf = vec3(0.33, 0.47, 0.19);
                if ((_e152 < 0.3)) {
                    surf = vec3(0.12, 0.23, 0.5);
                    top_1 = 0.0;
                } else {
                    if ((_e152 > 0.62)) {
                        surf = vec3(0.16, 0.31, 0.12);
                    }
                }
                float _e189 = top_1;
                if ((_e189 > (2.5 * hstep))) {
                    surf = mix(vec3(0.46, 0.45, 0.44), vec3(0.84, 0.87, 0.92), step(0.5, climate));
                } else {
                    if ((_e152 > 0.45)) {
                        local_138 = (_e152 < 0.62);
                    } else {
                        local_138 = false;
                    }
                    bool _e211 = local_138;
                    if (_e211) {
                        local_139 = (climate < 0.3);
                    } else {
                        local_139 = false;
                    }
                    bool _e217 = local_139;
                    if (_e217) {
                        surf = vec3(0.68, 0.62, 0.41);
                    }
                }
                vec3 _e222 = surf;
                surf = mix((_e222 * (0.9 + (0.2 * _e143.z))), vec3(0.25, 0.37, 0.24), small);
                gone_1 = 0.0;
                drop = 0.0;
                if ((_e143.y >= 0.0)) {
                    float u_29 = (_e143.y / 1.7);
                    drop = (((0.55 * rr) * u_29) * u_29);
                    gone_1 = smoothstep(0.25, 1.0, u_29);
                }
                float _e251 = top_1;
                float _e252 = drop;
                top_1 = (_e251 - _e252);
                float _e255 = drop;
                float bot = (-(deep_1) - _e255);
                float _e259 = tc;
                float y0_ = (o_4.y + (rd_10.y * _e259));
                float y1_ = (o_4.y + (rd_10.y * te));
                th = -1.0;
                c_17 = vec3(0.0);
                float _e271 = top_1;
                if ((y0_ <= _e271)) {
                    local_140 = (y0_ >= bot);
                } else {
                    local_140 = false;
                }
                bool _e277 = local_140;
                if (_e277) {
                    float _e278 = tc;
                    th = _e278;
                    float _e279 = top_1;
                    float dy_1 = ((_e279 - y0_) / deep_1);
                    c_17 = vec3(0.2, 0.2, 0.23);
                    if ((dy_1 < 0.05)) {
                        vec3 _e288 = surf;
                        c_17 = (_e288 * 0.85);
                    } else {
                        if ((dy_1 < 0.17)) {
                            c_17 = vec3(0.42, 0.29, 0.18);
                        } else {
                            if ((dy_1 < 0.6)) {
                                c_17 = vec3(0.4, 0.4, 0.42);
                            }
                        }
                    }
                    vec3 _e303 = c_17;
                    int _e304 = ax_3;
                    int _e310 = ax_3;
                    c_17 = (_e303 * ((_e310 == 2) ? 0.7 : ((_e304 == 1) ? 0.8 : 0.62)));
                } else {
                    float _e316 = top_1;
                    if ((y0_ > _e316)) {
                        float _e320 = top_1;
                        local_141 = (y1_ < _e320);
                    } else {
                        local_141 = false;
                    }
                    bool _e323 = local_141;
                    if (_e323) {
                        float _e324 = top_1;
                        th = ((_e324 - o_4.y) * iy);
                        vec3 _e328 = surf;
                        c_17 = _e328;
                    } else {
                        if ((y0_ < bot)) {
                            local_142 = (y1_ > bot);
                        } else {
                            local_142 = false;
                        }
                        bool _e334 = local_142;
                        if (_e334) {
                            th = ((bot - o_4.y) * iy);
                            c_17 = (vec3(0.15, 0.155, 0.19) * (0.7 + (0.6 * _e143.z)));
                        }
                    }
                }
                float _e348 = th;
                if ((_e348 >= 0.0)) {
                    vec3 _e351 = c_17;
                    float _e352 = gone_1;
                    float _e354 = th;
                    return vec4(mix(_e351, voidc, _e352), _e354);
                }
            }
            if ((te >= tb_3)) {
                break;
            }
            float _e358 = tm.x;
            float _e360 = tm.y;
            if ((_e358 < _e360)) {
                int _e364 = g_2.x;
                g_2.x = (_e364 + st_4.x);
                float _e369 = tm.x;
                tm.x = (_e369 + td_1.x);
                ax_3 = 0;
            } else {
                int _e375 = g_2.y;
                g_2.y = (_e375 + st_4.y);
                float _e380 = tm.y;
                tm.y = (_e380 + td_1.y);
                ax_3 = 1;
            }
            tc = te;
        }
    }
    return vec4(0.0, 0.0, 0.0, -1.0);
}

vec4 ulv_isles(vec3 ro, vec3 rd_11, float t_11, vec3 base_3) {
    ivec3 ci = ivec3(0);
    vec3 tm_1 = vec3(0.0);
    vec3 col = vec3(0.0);
    vec3 glow_3 = vec3(0.0);
    float dist_2 = 1000000000.0;
    float tin = 0.0;
    int i_13 = 0;
    bool local_143 = false;
    bool local_144 = false;
    bool local_145 = false;
    bool local_146 = false;
    bool local_147 = false;
    vec3 at = vec3(0.0);
    float k3_ = 0.0;
    float rr_1 = 0.0;
    bool local_148 = false;
    bool local_149 = false;
    bool local_150 = false;
    uint kind_3 = 0u;
    float t0_2 = 0.0;
    float dur_2 = 0.0;
    float stands = 0.0;
    bool local_151 = false;
    vec3 light = vec3(0.0);
    vec3 sky_3 = vec3(0.0);
    bool local_152 = false;
    float e1_1 = 0.0;
    bool local_153 = false;
    uint _e4 = ulv_seed();
    uint sd = ((_e4 * 2654435769u) + 85u);
    vec3 lift_1 = vec3(0.0, 2300.0, 0.0);
    vec3 pc_2 = ((ro + lift_1) / ULV_CELL);
    ci = ivec3(floor(pc_2));
    ivec3 st_5 = ivec3(sign(rd_11));
    vec3 rdi = (ULV_CELL / mix(rd_11, vec3(1e-5), lessThan(abs(rd_11), vec3(1e-5))));
    ivec3 _e30 = ci;
    tm_1 = (((vec3(_e30) + step(vec3(0.0), rd_11)) - pc_2) * rdi);
    vec3 td_2 = abs(rdi);
    col = base_3;
    float _e51 = _group_0_binding_4_fs.resolution.x;
    int n_11 = (16 + int((_e51 < 0.0)));
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e584 = i_13;
            i_13 = (_e584 + 1);
        }
        loop_init_14 = false;
        int _e59 = i_13;
        if ((_e59 < n_11)) {
        } else {
            break;
        }
        {
            int _e62 = ci.x;
            int _e67 = ci.y;
            int _e73 = ci.z;
            uint _e79 = pcg(((((uint(_e62) * 73856093u) ^ (uint(_e67) * 19349663u)) ^ (uint(_e73) * 83492791u)) ^ sd));
            int _e81 = ci.y;
            if ((_e81 == 0)) {
                int _e87 = ci.x;
                if (!((_e87 == 0))) {
                    int _e94 = ci.x;
                    local_144 = (_e94 == -1);
                } else {
                    local_144 = true;
                }
                bool _e98 = local_144;
                local_143 = _e98;
            } else {
                local_143 = false;
            }
            bool _e100 = local_143;
            if (_e100) {
                int _e104 = ci.z;
                if (!((_e104 == 0))) {
                    int _e111 = ci.z;
                    local_146 = (_e111 == -1);
                } else {
                    local_146 = true;
                }
                bool _e115 = local_146;
                local_145 = _e115;
            } else {
                local_145 = false;
            }
            bool next = local_145;
            if (!(next)) {
                int _e126 = ci.y;
                int _e133 = ci.y;
                local_147 = ((_e79 & 255u) < ((_e133 == 0) ? 150u : ((abs(_e126) == 1) ? 90u : 60u)));
            } else {
                local_147 = true;
            }
            bool _e139 = local_147;
            if (_e139) {
                vec3 jit = (vec3(float(((_e79 >> 8u) & 255u)), float(((_e79 >> 16u) & 255u)), float((_e79 >> 24u))) / vec3(255.0));
                at = (vec3(0.2) + (0.6 * jit));
                if (next) {
                    at = (vec3(0.44, 0.57, 0.44) + (vec3(0.2, 0.13, 0.2) * jit));
                    vec3 _e173 = at;
                    float _e175 = at.x;
                    float _e179 = at.y;
                    float _e181 = at.z;
                    int _e186 = ci.x;
                    int _e191 = ci.z;
                    at = mix(_e173, vec3((1.0 - _e175), _e179, (1.0 - _e181)), bvec3((_e186 < 0), false, (_e191 < 0)));
                }
                ivec3 _e196 = ci;
                vec3 _e198 = at;
                vec3 c_35 = (((vec3(_e196) + _e198) * ULV_CELL) - lift_1);
                uint _e205 = pcg((_e79 ^ 1759714724u));
                float k0_ = (float((_e205 & 255u)) / 255.0);
                float k1_ = (float(((_e205 >> 8u) & 255u)) / 255.0);
                float k2_ = (float(((_e205 >> 16u) & 255u)) / 255.0);
                k3_ = (float((_e205 >> 24u)) / 255.0);
                rr_1 = (380.0 + ((720.0 * k0_) * k0_));
                if (next) {
                    rr_1 = (760.0 + (280.0 * k0_));
                }
                vec3 oc = (c_35 - ro);
                float along_2 = dot(oc, rd_11);
                float away = (dot(oc, oc) - (along_2 * along_2));
                if ((along_2 > 0.0)) {
                    float _e250 = rr_1;
                    float _e253 = rr_1;
                    local_148 = (away < ((2.4 * _e250) * _e253));
                } else {
                    local_148 = false;
                }
                bool _e257 = local_148;
                if (_e257) {
                    local_149 = (dot(c_35, c_35) > 22000000.0);
                } else {
                    local_149 = false;
                }
                bool _e264 = local_149;
                if (_e264) {
                    float _e268 = rr_1;
                    local_150 = (along_2 < (ULV_ISLE_FAR + _e268));
                } else {
                    local_150 = false;
                }
                bool _e272 = local_150;
                if (_e272) {
                    kind_3 = 0u;
                    if ((k1_ > 0.86)) {
                        kind_3 = 3u;
                    } else {
                        if ((k1_ > 0.72)) {
                            kind_3 = 2u;
                        } else {
                            if ((k1_ > 0.5)) {
                                kind_3 = 1u;
                            }
                        }
                    }
                    t0_2 = (1.0 + (19.0 * k2_));
                    float _e289 = k3_;
                    dur_2 = (6.0 + (5.0 * _e289));
                    if (next) {
                        kind_3 = 2u;
                        int _e297 = ci.x;
                        int _e301 = ci.z;
                        t0_2 = (7.5 + (3.4 * float(((uint(((_e297 + 1) + (2 * (_e301 + 1)))) + (sd >> 7u)) & 3u))));
                        dur_2 = 6.8;
                        float _e319 = k3_;
                        k3_ = (0.5 * _e319);
                    }
                    stands = 1.0;
                    uint _e324 = kind_3;
                    if (!((_e324 == 1u))) {
                        uint _e330 = kind_3;
                        local_151 = (_e330 == 2u);
                    } else {
                        local_151 = true;
                    }
                    bool _e334 = local_151;
                    if (_e334) {
                        float _e335 = t0_2;
                        float _e337 = dur_2;
                        stands = pow(clamp((1.0 - ((t_11 - _e335) / _e337)), 0.0, 1.0), 0.71428573);
                        uint _e344 = kind_3;
                        if ((_e344 == 2u)) {
                            float _e347 = stands;
                            stands = max(_e347, clamp((((t_11 - UL_RELOAD) - 0.4) / 3.8500001), 0.0, 1.0));
                        }
                    } else {
                        uint _e356 = kind_3;
                        if ((_e356 == 3u)) {
                            float _e359 = t0_2;
                            float _e361 = dur_2;
                            stands = clamp(((t_11 - _e359) / (0.5 * _e361)), 0.0, 1.0);
                        }
                    }
                    light = vec3(1.0);
                    sky_3 = vec3(0.42, 0.62, 1.0);
                    float _e374 = k3_;
                    if ((_e374 > 0.8)) {
                        light = vec3(0.2, 0.24, 0.38);
                        sky_3 = vec3(0.08, 0.11, 0.3);
                    } else {
                        float _e385 = k3_;
                        if ((_e385 > 0.66)) {
                            light = vec3(0.85, 0.62, 0.48);
                            sky_3 = vec3(0.95, 0.5, 0.3);
                        }
                    }
                    float dd_3 = length(oc);
                    float seen_2 = (exp((-(dd_3) / 34000.0)) * (1.0 - smoothstep(34560.0, ULV_ISLE_FAR, dd_3)));
                    vec3 o_11 = -(oc);
                    float tiles = (next ? 14.0 : (8.0 + floor((7.0 * k2_))));
                    float _e415 = rr_1;
                    float _e416 = rr_1;
                    uint _e420 = kind_3;
                    float _e421 = t0_2;
                    float _e422 = dur_2;
                    float _e425 = k3_;
                    float _e429 = ulv_pa();
                    float _e432 = rr_1;
                    vec4 _e439 = ulv_isle_land(o_11, rd_11, _e415, ((2.0 * _e416) / tiles), _e205, _e420, _e421, _e422, t_11, ((k0_ * 0.6) + (_e425 * 0.4)), base_3, smoothstep(0.3, 0.75, (((dd_3 * _e429) * tiles) / (2.0 * _e432))));
                    float _e440 = stands;
                    float _e445 = rr_1;
                    float rdome = ((0.3 + (0.98 * _e440)) * _e445);
                    vec3 q_18 = vec3(o_11.x, ((o_11.y - (0.1 * rdome)) * 1.5), o_11.z);
                    vec3 qd_1 = vec3(rd_11.x, (rd_11.y * 1.5), rd_11.z);
                    float qa = dot(qd_1, qd_1);
                    float qb = dot(q_18, qd_1);
                    float disc = ((qb * qb) - (qa * (dot(q_18, q_18) - (rdome * rdome))));
                    if ((disc > 0.0)) {
                        float _e474 = stands;
                        local_152 = (_e474 > 0.0);
                    } else {
                        local_152 = false;
                    }
                    bool _e478 = local_152;
                    if (_e478) {
                        float sq = sqrt(disc);
                        float e0_ = max(((-(qb) - sq) / qa), 0.0);
                        e1_1 = ((-(qb) + sq) / qa);
                        if ((_e439.w >= 0.0)) {
                            float _e492 = e1_1;
                            e1_1 = min(_e492, _e439.w);
                        }
                        float _e495 = e1_1;
                        float thick = (max((_e495 - e0_), 0.0) / rdome);
                        vec3 _e500 = glow_3;
                        vec3 _e501 = sky_3;
                        float _e512 = stands;
                        glow_3 = (_e500 + ((((_e501 * (1.0 - exp(((-0.45 * thick) * thick)))) * 0.62) * seen_2) * smoothstep(0.0, 0.25, _e512)));
                    }
                    if ((_e439.w >= 0.0)) {
                        vec3 _e522 = light;
                        col = mix(base_3, (_e439.xyz * _e522), seen_2);
                        dist_2 = _e439.w;
                        break;
                    }
                }
            }
            float _e527 = tm_1.x;
            float _e529 = tm_1.y;
            if ((_e527 < _e529)) {
                float _e534 = tm_1.x;
                float _e536 = tm_1.z;
                local_153 = (_e534 < _e536);
            } else {
                local_153 = false;
            }
            bool _e539 = local_153;
            if (_e539) {
                float _e541 = tm_1.x;
                tin = _e541;
                float _e544 = tm_1.x;
                tm_1.x = (_e544 + td_2.x);
                int _e549 = ci.x;
                ci.x = (_e549 + st_5.x);
            } else {
                float _e553 = tm_1.y;
                float _e555 = tm_1.z;
                if ((_e553 < _e555)) {
                    float _e558 = tm_1.y;
                    tin = _e558;
                    float _e561 = tm_1.y;
                    tm_1.y = (_e561 + td_2.y);
                    int _e566 = ci.y;
                    ci.y = (_e566 + st_5.y);
                } else {
                    float _e570 = tm_1.z;
                    tin = _e570;
                    float _e573 = tm_1.z;
                    tm_1.z = (_e573 + td_2.z);
                    int _e578 = ci.z;
                    ci.z = (_e578 + st_5.z);
                }
            }
            float _e581 = tin;
            if ((_e581 > ULV_ISLE_FAR)) {
                break;
            }
        }
    }
    vec3 _e587 = col;
    vec3 _e588 = glow_3;
    float _e590 = dist_2;
    return vec4((_e587 + _e588), _e590);
}

vec3 ulv_lights(vec3 rd_12, float pa_2, float t_12) {
    vec3 acc_3 = vec3(0.0);
    int l_3 = 0;
    float on = 0.0;
    float el = asin(clamp(rd_12.y, -1.0, 1.0));
    if ((abs(el) > 1.1)) {
        return vec3(0.0);
    }
    float az = atan(rd_12.z, rd_12.x);
    float ce = cos(el);
    uint _e17 = ulv_seed();
    uint sd_1 = (_e17 ^ 1013904242u);
    float _e26 = _group_0_binding_4_fs.resolution.x;
    int n_12 = (3 + int((_e26 < 0.0)));
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            int _e208 = l_3;
            l_3 = (_e208 + 1);
        }
        loop_init_15 = false;
        int _e34 = l_3;
        if ((_e34 < n_12)) {
        } else {
            break;
        }
        {
            int _e36 = l_3;
            int round_n = (168 >> uint(_e36));
            float cell_3 = (TAU / float(round_n));
            vec2 u_30 = (vec2(az, el) / vec2(cell_3));
            vec2 g_6 = floor(u_30);
            ivec2 gi = ivec2(g_6);
            int _e59 = l_3;
            uint _e65 = pcg((((uint(((gi.x + round_n) % round_n)) * 73856093u) ^ (uint(gi.y) * 19349663u)) ^ (sd_1 + (uint(_e59) * 83492791u))));
            float ge = ((g_6.y + 0.5) * cell_3);
            if (((float((_e65 & 1023u)) / 1023.0) < (0.035 + (0.6 * exp(((-(ge) * ge) / 0.009)))))) {
                uint _e85 = pcg(_e65);
                float k0_1 = (float((_e85 & 255u)) / 255.0);
                float k1_1 = (float(((_e85 >> 8u) & 255u)) / 255.0);
                float k2_1 = (float(((_e85 >> 16u) & 255u)) / 255.0);
                vec2 jit_1 = (vec2(float(((_e65 >> 10u) & 255u)), float(((_e65 >> 18u) & 255u))) / vec2(255.0));
                vec2 dv_1 = ((((u_30 - g_6) - vec2(0.22)) - (0.56 * jit_1)) * cell_3);
                int _e127 = l_3;
                float r_18 = (pa_2 * ((1.3 + (0.25 * float(_e127))) + ((0.5 * k0_1) * k0_1)));
                vec2 q_19 = vec2(((dv_1.x * ce) / (1.5 * r_18)), (dv_1.y / r_18));
                float lit_3 = (1.0 - smoothstep(0.1, 1.0, dot(q_19, q_19)));
                if ((lit_3 > 0.0)) {
                    on = 1.0;
                    if ((k1_1 < 0.66)) {
                        float off_4 = (1.5 + (23.0 * k2_1));
                        float back = (32.7 + (4.3500004 * k0_1));
                        on = ((1.0 - smoothstep(off_4, (off_4 + 0.6), t_12)) + smoothstep(back, (back + 0.5), t_12));
                    }
                    vec3 tone_2 = mix(vec3(0.45, 0.66, 1.0), vec3(1.0, 0.66, 0.42), step(0.93, fract(((k2_1 * 7.0) + (k1_1 * 3.0)))));
                    vec3 _e192 = acc_3;
                    float _e194 = on;
                    int _e201 = l_3;
                    acc_3 = (_e192 + (((tone_2 * lit_3) * _e194) * ((0.2 + ((0.4 * k0_1) * k0_1)) + (0.06 * float(_e201)))));
                }
            }
        }
    }
    vec3 _e211 = acc_3;
    return _e211;
}

float ulv_sign_col(float i_14) {
    return (ULV_SIGN_ON + ((ULV_SIGN_PRINT * i_14) / 100.0));
}

vec3 ulv_sign_cell(int i_15, int j_3, float t_13) {
    bool local_154 = false;
    bool local_155 = false;
    bool local_156 = false;
    bool local_157 = false;
    bool local_158 = false;
    bool local_159 = false;
    float lit_1 = 0.0;
    float kind_4 = 0.0;
    float fill = 0.0;
    float flash = 0.0;
    float left = 0.0;
    float born = 0.0;
    if (!((i_15 < 0))) {
        local_154 = (i_15 >= ULV_SIGN_NX);
    } else {
        local_154 = true;
    }
    bool _e11 = local_154;
    if (!(_e11)) {
        local_155 = (j_3 < 0);
    } else {
        local_155 = true;
    }
    bool _e18 = local_155;
    if (!(_e18)) {
        local_156 = (j_3 >= ULV_SIGN_NY);
    } else {
        local_156 = true;
    }
    bool _e25 = local_156;
    if (!(_e25)) {
        if ((j_3 > 1)) {
            local_158 = (j_3 < 6);
        } else {
            local_158 = false;
        }
        bool _e36 = local_158;
        local_157 = _e36;
    } else {
        local_157 = true;
    }
    bool _e38 = local_157;
    if (_e38) {
        return vec3(0.0);
    }
    uint _e47 = pcg((uint(j_3) + 81u));
    uint _e49 = pcg(((uint(i_15) * 2654435769u) ^ _e47));
    float h0_3 = (float((_e49 & 1023u)) / 1023.0);
    float h1_3 = (float(((_e49 >> 10u) & 1023u)) / 1023.0);
    float _e63 = ulv_sign_col(float(i_15));
    float on_2 = ((t_13 - _e63) - (0.45 * h0_3));
    float off_5 = ((ULV_SIGN_OFF + (0.5 * h1_3)) - t_13);
    if (!((on_2 <= 0.0))) {
        local_159 = (off_5 <= 0.0);
    } else {
        local_159 = true;
    }
    bool _e81 = local_159;
    if (_e81) {
        return vec3(0.0);
    }
    if ((j_3 >= 6)) {
        ivec2 g_7 = ivec2((i_15 - 7), (13 - j_3));
        float m_15 = ((t_13 - UL_RELOAD) - (0.6 * h0_3));
        if ((m_15 < 0.25)) {
            bool _e107 = ul_text(g_7, 0);
            lit_1 = (_e107 ? 1.0 : 0.0);
        }
        if ((m_15 > 0.0)) {
            bool _e118 = ul_text((g_7 - ivec2(9, 0)), 1);
            float now_lit = (_e118 ? 1.0 : 0.0);
            float _e122 = lit_1;
            flash = (abs((now_lit - _e122)) * exp((-(m_15) / 0.12)));
            float _e130 = lit_1;
            lit_1 = mix(_e130, now_lit, smoothstep(0.0, 0.25, m_15));
        }
        float m2_ = (((t_13 - UL_FIN) - 0.05) - (0.18 * h0_3));
        if ((m2_ > 0.0)) {
            bool _e149 = ul_text((g_7 - ivec2(6, 0)), 2);
            float end_lit = (_e149 ? 1.0 : 0.0);
            float _e153 = flash;
            float _e154 = lit_1;
            flash = max(_e153, (abs((end_lit - _e154)) * exp((-(m2_) / 0.12))));
            float _e163 = lit_1;
            lit_1 = mix(_e163, end_lit, smoothstep(0.0, 0.1, m2_));
        }
    } else {
        left = (1.0 - clamp(((t_13 - UL_SWEEP0_) / 23.7), 0.0, 1.0));
        if ((t_13 >= UL_RELOAD)) {
            left = clamp(((t_13 - UL_RELOAD) / 3.5500002), 0.0, 1.0);
        }
        float _e183 = left;
        float x_17 = ((_e183 * 100.0) - float(i_15));
        fill = clamp(x_17, 0.0, 1.0);
        lit_1 = 1.0;
        flash = (0.6 * clamp((1.0 - (abs((x_17 - 0.5)) * 0.5)), 0.0, 1.0));
        kind_4 = 1.0;
    }
    float _e201 = lit_1;
    if ((_e201 <= 0.0)) {
        return vec3(0.0);
    }
    born = ((smoothstep(0.0, 0.1, on_2) * (1.0 + (1.5 * exp((-(on_2) / 0.14))))) * smoothstep(0.0, 0.25, off_5));
    float _e223 = born;
    born = (_e223 * (1.0 + ((1.3 * smoothstep(UL_FIN, UL_FIN_GO, t_13)) * exp((-(max((t_13 - UL_FIN_GO), 0.0)) / 0.3)))));
    float ph = fract(((t_13 * 0.7) + (h1_3 * 23.0)));
    float dip = (smoothstep(0.9, 0.94, ph) * (1.0 - smoothstep(0.96, 1.0, ph)));
    float _e256 = lit_1;
    float _e257 = born;
    float _e264 = flash;
    float _e270 = kind_4;
    float _e271 = fill;
    return vec3((((_e256 * _e257) * (1.0 - (0.5 * dip))) * (1.0 + (1.4 * _e264))), _e270, _e271);
}

UlvSign ulv_sign(vec3 o_5, vec3 rd_13, float far_4, float pa_3, vec2 frag, float t_14) {
    UlvSign out_ = UlvSign(vec3(0.0), 0.0, 1000000000.0, vec3(0.0), 0.0);
    bool local_160 = false;
    int k_14 = 0;
    vec3 q_10 = vec3(0.0);
    vec3 d_10 = vec3(0.0);
    float s0_ = 0.0;
    float s1_ = 0.0;
    int e = 0;
    float rays = 0.0;
    int m_1 = 0;
    float lamp = 0.0;
    bool local_161 = false;
    ivec2 ci_1 = ivec2(0);
    vec2 tm_2 = vec2(0.0);
    int n_4 = 0;
    bool local_162 = false;
    bool local_163 = false;
    vec3 tone_1 = vec3(0.0);
    float shade = 0.0;
    bool local_164 = false;
    float cover = 0.0;
    if (!((t_14 < 3.1999998))) {
        local_160 = (t_14 > 37.949997);
    } else {
        local_160 = true;
    }
    bool _e23 = local_160;
    if (_e23) {
        UlvSign _e24 = out_;
        return _e24;
    }
    vec3 lo_7 = vec3(-(800.0), ULV_SIGN_Y, ULV_SIGN_D);
    vec3 hi_6 = vec3(800.0, 352.0, 1296.0);
    float there_1 = (smoothstep(3.1999998, 4.1, t_14) * (1.0 - smoothstep(ULV_SIGN_OFF, 37.949997, t_14)));
    float _e45 = _group_0_binding_4_fs.resolution.x;
    int nk = (2 + int((_e45 < 0.0)));
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            int _e743 = k_14;
            k_14 = (_e743 + 1);
        }
        loop_init_16 = false;
        int _e53 = k_14;
        if ((_e53 < nk)) {
        } else {
            break;
        }
        {
            q_10 = vec3(0.0);
            d_10 = vec3(0.0);
            int _e61 = k_14;
            if ((_e61 == 0)) {
                float s_20 = ((rd_13.x > 0.0) ? 1.0 : -1.0);
                q_10 = vec3((s_20 * o_5.z), o_5.y, (s_20 * o_5.x));
                d_10 = vec3((s_20 * rd_13.z), rd_13.y, (s_20 * rd_13.x));
            } else {
                float s_21 = ((rd_13.z > 0.0) ? 1.0 : -1.0);
                q_10 = vec3((-(s_21) * o_5.x), o_5.y, (s_21 * o_5.z));
                d_10 = vec3((-(s_21) * rd_13.x), rd_13.y, (s_21 * rd_13.z));
            }
            float _e103 = d_10.z;
            if ((_e103 < 0.0001)) {
                continue;
            }
            vec3 _e108 = d_10;
            vec3 _e111 = d_10;
            vec3 inv_2 = (vec3(1.0) / mix(_e108, vec3(1e-6), lessThan(abs(_e111), vec3(1e-6))));
            vec3 ap_1 = vec3(0.0, (lo_7.y - ULV_SIGN_PY), (lo_7.z + ULV_SIGN_PW));
            vec3 _e127 = q_10;
            vec3 x0_2 = (_e127 - ap_1);
            s0_ = 0.0;
            s1_ = far_4;
            float hy0_ = (lo_7.y - ap_1.y);
            float hy1_ = (hi_6.y - ap_1.y);
            vec4 fa = vec4(((x0_2.x * -700.0) + (800.0 * x0_2.z)), ((-(x0_2.x) * -700.0) + (800.0 * x0_2.z)), ((x0_2.y * -700.0) - (hy0_ * x0_2.z)), ((-(x0_2.y) * -700.0) + (hy1_ * x0_2.z)));
            float _e162 = d_10.x;
            float _e165 = d_10.z;
            float _e169 = d_10.x;
            float _e173 = d_10.z;
            float _e177 = d_10.y;
            float _e180 = d_10.z;
            float _e184 = d_10.y;
            float _e188 = d_10.z;
            vec4 fb = vec4(((_e162 * -700.0) + (800.0 * _e165)), ((-(_e169) * -700.0) + (800.0 * _e173)), ((_e177 * -700.0) - (hy0_ * _e180)), ((-(_e184) * -700.0) + (hy1_ * _e188)));
            e = 0;
            bool loop_init_17 = true;
            while(true) {
                if (!loop_init_17) {
                    int _e221 = e;
                    e = (_e221 + 1);
                }
                loop_init_17 = false;
                int _e194 = e;
                if ((_e194 < 4)) {
                } else {
                    break;
                }
                {
                    int _e197 = e;
                    if ((abs(fb[_e197]) < 1e-6)) {
                        int _e202 = e;
                        if ((fa[_e202] > 0.0)) {
                            s1_ = -1.0;
                        }
                    } else {
                        int _e207 = e;
                        int _e210 = e;
                        float sx = (-(fa[_e207]) / fb[_e210]);
                        int _e213 = e;
                        if ((fb[_e213] > 0.0)) {
                            float _e217 = s1_;
                            s1_ = min(_e217, sx);
                        } else {
                            float _e219 = s0_;
                            s0_ = max(_e219, sx);
                        }
                    }
                }
            }
            float _e224 = s0_;
            s0_ = max(_e224, ((-700.0 - x0_2.z) * inv_2.z));
            float _e230 = s1_;
            s1_ = min(_e230, (-(x0_2.z) * inv_2.z));
            rays = 0.0;
            float _e238 = s1_;
            float _e239 = s0_;
            if ((_e238 > _e239)) {
                float _e244 = _group_0_binding_4_fs.resolution.x;
                int n_13 = (4 + int((_e244 < 0.0)));
                float _e250 = s1_;
                float _e251 = s0_;
                float ds = ((_e250 - _e251) / float(n_13));
                float _e255 = ign(frag);
                m_1 = 0;
                bool loop_init_18 = true;
                while(true) {
                    if (!loop_init_18) {
                        int _e325 = m_1;
                        m_1 = (_e325 + 1);
                    }
                    loop_init_18 = false;
                    int _e258 = m_1;
                    if ((_e258 < n_13)) {
                    } else {
                        break;
                    }
                    {
                        vec3 _e260 = d_10;
                        float _e261 = s0_;
                        int _e262 = m_1;
                        vec3 x_18 = (x0_2 + (_e260 * (_e261 + ((float(_e262) + _e255) * ds))));
                        float u_31 = (x_18.z / -700.0);
                        float ci_3 = (((x_18.x / max(u_31, 0.001)) + 800.0) / ULV_SIGN_CELL);
                        float _e284 = fh21_(vec2(floor(ci_3), 3.0));
                        float _e292 = fh21_(vec2(floor(ci_3), (7.0 + floor(((t_14 * 1.5) + (_e284 * 9.0))))));
                        float _e293 = ulv_sign_col(ci_3);
                        float on_3 = smoothstep(0.0, 0.5, ((t_14 - _e293) + 0.3));
                        float streak_1 = ((0.35 + (0.65 * _e292)) * (0.6 + (0.4 * sin((fract(ci_3) * 3.14159)))));
                        float _e313 = rays;
                        rays = (_e313 + (((on_3 * streak_1) * min((1.0 / ((u_31 * u_31) + 0.004)), 60.0)) * ds));
                    }
                }
            }
            vec3 _e329 = d_10;
            vec3 _e331 = d_10;
            float near = (dot(x0_2, x0_2) - (dot(x0_2, _e329) * dot(x0_2, _e331)));
            float size_1 = (9.0 + ((2.0 * pa_3) * length(x0_2)));
            lamp = 0.0;
            vec3 _e343 = d_10;
            if ((dot(x0_2, _e343) < 0.0)) {
                local_161 = (length(x0_2) < far_4);
            } else {
                local_161 = false;
            }
            bool _e352 = local_161;
            if (_e352) {
                lamp = (exp((-(near) / (size_1 * size_1))) + (0.25 * exp((-(sqrt(near)) / (6.0 * size_1)))));
            }
            vec3 _e368 = out_.glow;
            float _e370 = rays;
            float _e384 = lamp;
            out_.glow = (_e368 + ((((ULV_LINE * (1.0 - exp((-(_e370) * 0.00026)))) * 1.5) + (vec3(0.62, 0.82, 1.0) * _e384)) * there_1));
            vec3 _e389 = q_10;
            vec3 ta_6 = ((lo_7 - _e389) * inv_2);
            vec3 _e392 = q_10;
            vec3 tb_4 = ((hi_6 - _e392) * inv_2);
            vec3 tn_1 = min(ta_6, tb_4);
            vec3 tf_1 = max(ta_6, tb_4);
            float t0_4 = max(max(tn_1.x, tn_1.y), max(tn_1.z, 0.0));
            float t1_1 = min(min(tf_1.x, tf_1.y), min(tf_1.z, far_4));
            if ((t0_4 >= t1_1)) {
                continue;
            }
            vec3 _e411 = q_10;
            vec3 _e412 = d_10;
            vec3 pm = (_e411 + (_e412 * (0.5 * (t0_4 + t1_1))));
            float row_1 = ((pm.y - lo_7.y) / ULV_SIGN_CELL);
            float band = ((0.75 + (0.25 * sin(((row_1 * 6.2832) - (t_14 * 2.4))))) + (0.5 * smoothstep(0.8, 1.0, sin(((row_1 * 0.45) - (t_14 * 1.1))))));
            float _e449 = ulv_sign_col(((pm.x + 800.0) / ULV_SIGN_CELL));
            float printed = smoothstep(0.0, 0.5, (t_14 - _e449));
            float edge_2 = (smoothstep(0.0, 48.0, (800.0 - abs(pm.x))) * smoothstep(0.0, 2.0, min(row_1, (14.0 - row_1))));
            float haze_3 = ((((band * printed) * edge_2) * there_1) * min(((t1_1 - t0_4) / ULV_SIGN_CELL), 3.0));
            vec3 _e478 = out_.glow;
            out_.glow = (_e478 + (vec3(0.0187, 0.0357, 0.068) * haze_3));
            float _e487 = out_.haze;
            out_.haze = (_e487 + haze_3);
            vec3 _e489 = q_10;
            vec3 _e490 = d_10;
            vec3 p0_4 = (_e489 + (_e490 * (t0_4 + 0.01)));
            ci_1 = ivec2(floor(((p0_4.xy - lo_7.xy) / vec2(16.0))));
            vec3 _e504 = d_10;
            ivec2 st_6 = ivec2(sign(_e504.xy));
            ivec2 _e508 = ci_1;
            vec3 _e512 = d_10;
            vec3 _e520 = q_10;
            tm_2 = (((((vec2(_e508) + step(vec2(0.0), _e512.xy)) * ULV_SIGN_CELL) + lo_7.xy) - _e520.xy) * inv_2.xy);
            vec2 td_3 = abs((ULV_SIGN_CELL * inv_2.xy));
            float _e533 = _group_0_binding_4_fs.resolution.x;
            int nc = (6 + int((_e533 < 0.0)));
            n_4 = 0;
            bool loop_init_19 = true;
            while(true) {
                if (!loop_init_19) {
                    int _e740 = n_4;
                    n_4 = (_e740 + 1);
                }
                loop_init_19 = false;
                int _e541 = n_4;
                if ((_e541 < nc)) {
                } else {
                    break;
                }
                {
                    float _e544 = tm_2.x;
                    float _e546 = tm_2.y;
                    float te_1 = min(min(_e544, _e546), t1_1);
                    int _e550 = ci_1.x;
                    int _e552 = ci_1.y;
                    vec3 _e553 = ulv_sign_cell(_e550, _e552, t_14);
                    if ((_e553.x > 0.0)) {
                        ivec2 _e559 = ci_1;
                        vec3 bl = vec3(((lo_7.xy + (vec2(_e559) * ULV_SIGN_CELL)) + vec2(2.0)), lo_7.z);
                        vec3 bh = vec3(((bl.xy + vec2(16.0)) - vec2((2.0 * 2.0))), hi_6.z);
                        vec3 _e578 = q_10;
                        vec3 ba = ((bl - _e578) * inv_2);
                        vec3 _e581 = q_10;
                        vec3 bb = ((bh - _e581) * inv_2);
                        vec3 bn = min(ba, bb);
                        vec3 bf = max(ba, bb);
                        float th_2 = max(max(bn.x, bn.y), bn.z);
                        if ((th_2 < min(min(bf.x, bf.y), bf.z))) {
                            local_162 = (th_2 > 0.0);
                        } else {
                            local_162 = false;
                        }
                        bool _e602 = local_162;
                        if (_e602) {
                            local_163 = (th_2 < far_4);
                        } else {
                            local_163 = false;
                        }
                        bool _e607 = local_163;
                        if (_e607) {
                            float foot_3 = (th_2 * pa_3);
                            tone_1 = mix(ULV_SIGN_TEXT, ULV_SIGN_BAR, _e553.y);
                            shade = 1.0;
                            if ((bn.z >= bn.x)) {
                                local_164 = (bn.z >= bn.y);
                            } else {
                                local_164 = false;
                            }
                            bool _e625 = local_164;
                            if (_e625) {
                                vec3 _e626 = q_10;
                                vec3 _e628 = d_10;
                                vec2 pl = ((_e626.xy + (_e628.xy * th_2)) - (0.5 * (bl.xy + bh.xy)));
                                float e_8 = ((0.5 * (bh.x - bl.x)) - max(abs(pl.x), abs(pl.y)));
                                shade = ((0.82 + ((0.45 * (1.0 - smoothstep(0.0, 1.6, e_8))) * (1.0 - smoothstep(0.25, 0.9, foot_3)))) * clamp(((e_8 / foot_3) + 0.6), 0.0, 1.0));
                            } else {
                                if ((bn.x > bn.y)) {
                                    shade = 0.5;
                                } else {
                                    float _e674 = d_10.y;
                                    shade = ((_e674 < 0.0) ? 0.66 : 0.34);
                                }
                            }
                            cover = 0.94;
                            if ((_e553.y > 0.5)) {
                                tone_1 = mix(vec3(0.176, 0.336, 0.64000005), ULV_SIGN_BAR, _e553.z);
                                cover = (0.5 + (0.44 * _e553.z));
                            }
                            vec3 _e698 = tone_1;
                            float _e703 = shade;
                            out_.col = ((_e698 * min(_e553.x, 2.4)) * _e703);
                            float _e710 = cover;
                            out_.a = (clamp((_e553.x * 1.2), 0.0, 1.0) * _e710);
                            out_.d = th_2;
                            UlvSign _e713 = out_;
                            return _e713;
                        }
                    }
                    if ((te_1 >= t1_1)) {
                        break;
                    }
                    float _e716 = tm_2.x;
                    float _e718 = tm_2.y;
                    if ((_e716 < _e718)) {
                        int _e722 = ci_1.x;
                        ci_1.x = (_e722 + st_6.x);
                        float _e727 = tm_2.x;
                        tm_2.x = (_e727 + td_3.x);
                    } else {
                        int _e732 = ci_1.y;
                        ci_1.y = (_e732 + st_6.y);
                        float _e737 = tm_2.y;
                        tm_2.y = (_e737 + td_3.y);
                    }
                }
            }
        }
    }
    UlvSign _e746 = out_;
    return _e746;
}

vec3 ulv_sign_over(vec3 col_1, vec3 rd_14, float reach_1, vec2 frag_1, float t_15) {
    bool local_165 = false;
    vec3 c_18 = vec3(0.0);
    if (!((t_15 < 36.3))) {
        local_165 = (t_15 > 37.949997);
    } else {
        local_165 = true;
    }
    bool _e13 = local_165;
    if (_e13) {
        return col_1;
    }
    vec3 _e14 = ul_lcam();
    vec3 _e15 = ul_mid();
    vec2 o_12 = _e14.xz;
    float _e29 = ulv_pa();
    UlvSign _e30 = ulv_sign(vec3((o_12.x - 8.0), ((_e14.y - _e15.y) + 1.0), (o_12.y - 8.0)), rd_14, reach_1, _e29, frag_1, t_15);
    float show = smoothstep(36.3, 36.9, t_15);
    c_18 = mix(col_1, vec3(0.016, 0.036, 0.095), ((0.7 * clamp((_e30.haze * 0.9), 0.0, 1.0)) * show));
    vec3 _e47 = c_18;
    c_18 = mix(_e47, _e30.col, (_e30.a * show));
    vec3 _e52 = c_18;
    return (_e52 + (_e30.glow * show));
}

vec4 ulv_void(vec3 rd_15, vec2 frag_2, float t_16) {
    vec3 c_19 = vec3(0.0);
    vec3 _e3 = ul_lcam();
    vec3 _e4 = ul_mid();
    float _e5 = ulv_pa();
    vec3 _e6 = ulv_base(rd_15);
    vec4 _e17 = ulv_isles(vec3((_e3.x - 8.0), (_e3.y - _e4.y), (_e3.z - 8.0)), rd_15, t_16, _e6);
    c_19 = _e17.xyz;
    if ((_e17.w > 100000000.0)) {
        vec3 _e23 = c_19;
        vec3 _e24 = ulv_lights(rd_15, _e5, t_16);
        c_19 = (_e23 + _e24);
    }
    vec2 o_13 = _e3.xz;
    float cy_2 = (_e3.y - _e4.y);
    UlvSign _e40 = ulv_sign(vec3((o_13.x - 8.0), (cy_2 + 1.0), (o_13.y - 8.0)), rd_15, _e17.w, _e5, frag_2, t_16);
    vec3 _e41 = c_19;
    c_19 = (mix(_e41, _e40.col, _e40.a) + _e40.glow);
    float far_6 = min(_e17.w, ((_e40.a > 0.5) ? _e40.d : 1000000000.0));
    float _e60 = ulv_ring(((t_16 >= UL_RELOAD) ? t_16 : (t_16 - 0.35)));
    float rf_1 = (16.0 * _e60);
    float _e63 = ulv_levels(o_13, cy_2, rd_15, _e5, far_6);
    float _e66 = ulv_posts(o_13, cy_2, rd_15, _e5, rf_1, far_6, t_16);
    float lines_2 = ((_e63 * 0.22) + (_e66 * 0.7));
    vec3 _e70 = c_19;
    c_19 = (_e70 + (ULV_LINE * (1.0 - exp(-(lines_2)))));
    vec3 _e78 = c_19;
    float _e79 = ign(frag_2);
    return vec4(max((_e78 + vec3(((_e79 - 0.5) * 0.005882353))), vec3(0.0)), ((_e40.a > 0.5) ? _e40.d : 1000000000.0));
}

float ulv_fall(float u_7) {
    return (ULV_VT * (u_7 - (ULV_TAU * (1.0 - exp((-(u_7) / ULV_TAU))))));
}

float ulv_rise_len(float d_11) {
    return ((ULV_RISE + ((ULV_RISE_FAR * d_11) / (d_11 + UL_BACK_D))) + ((d_11 <= UL_BACK_MID) ? ULV_RISE_MID : 0.0));
}

float ulv_rise_of(uint hb, float d_12, UlWhen w_8) {
    float _e3 = ulv_rise_len(d_12);
    return min((_e3 * (1.0 + (ULV_RISE_VAR * ((float(((hb >> 4u) & 255u)) / 127.5) - 1.0)))), ((w_8.back - UL_RELOAD) - 0.05));
}

float ulv_rise_d(float tt_3) {
    float _e15 = ul_wave_d(((((tt_3 - UL_RELOAD) - UL_BACK0_) + (1.1 * ULV_RISE)) + 0.06), (UL_BACK_RUN - (1.1 * ULV_RISE_FAR)));
    return max(_e15, ((tt_3 > UL_RELOAD) ? UL_BACK_MID : 0.0));
}

float ulv_up(float s0_1, float v0_1, float u_8) {
    float k_26 = (1.0 - u_8);
    return (pow(k_26, 0.8) * (s0_1 + ((((v0_1 + (0.8 * s0_1)) * u_8) * k_26) * k_26)));
}

vec3 ulv_checker(vec2 p_22, float foot) {
    ivec2 k_27 = ivec2(floor((p_22 / vec2(4.0))));
    vec3 c_36 = ((((k_27.x + k_27.y) & 1) == 0) ? vec3(0.97, 0.0, 0.86) : vec3(0.0));
    return mix(c_36, vec3(0.485, 0.0, 0.43), smoothstep(1.0, 3.6, foot));
}

vec3 ulv_plain_sky(float dy) {
    vec4 _e3 = _group_0_binding_4_fs.fog_color;
    vec4 _e7 = _group_0_binding_4_fs.sky_color;
    return mix(_e3.xyz, _e7.xyz, clamp((dy * 3.0), 0.0, 1.0));
}

vec3 ulv_sky_at(vec3 p0_1) {
    bool sky_px = false;
    vec3 _e3 = ulv_plain_sky(normalize(p0_1).y);
    mat4x4 _e6 = _group_0_binding_4_fs.projection;
    mat4x4 _e9 = _group_0_binding_4_fs.view;
    vec4 clip_1 = ((_e6 * _e9) * vec4(p0_1, 1.0));
    if ((clip_1.w <= 0.0)) {
        return _e3;
    }
    vec2 at_3 = vec2((((clip_1.x / clip_1.w) * 0.5) + 0.5), (0.5 - ((clip_1.y / clip_1.w) * 0.5)));
    vec2 uv_5 = clamp(at_3, vec2(0.002), vec2(0.998));
    float _e37 = depth_at(uv_5);
    bool _e38 = is_sky(_e37);
    sky_px = _e38;
    bool _e40 = sky_px;
    if (!(_e40)) {
        vec3 _e42 = ul_lcam();
        vec3 _e44 = world_offset(uv_5, _e37);
        sky_px = (abs(((_e42.y + _e44.y) - UL_CLOUD_Y)) < 6.0);
    }
    bool _e52 = sky_px;
    if (!(_e52)) {
        return _e3;
    }
    vec4 _e57 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv_5)), 0.0);
    vec3 seen_3 = _e57.xyz;
    vec3 _e60 = world_offset(uv_5, RAY_DEPTH);
    vec3 _e63 = ulv_plain_sky(normalize(_e60).y);
    return (seen_3 * clamp((_e3 / max(_e63, vec3(0.004))), vec3(0.5), vec3(2.0)));
}

UlvPose ulv_pose(uint hb_1, float side, float s_5) {
    UlvPose o_6 = UlvPose(vec3(0.0), 0.0, vec2(0.0));
    float u_32 = max((s_5 - UL_GIVE), 0.0);
    float r0_4 = (float((hb_1 & 255u)) / 255.0);
    float r1_1 = (float(((hb_1 >> 8u) & 255u)) / 255.0);
    if ((((hb_1 >> 24u) & 3u) != 0u)) {
        uint e_9 = ((hb_1 >> 26u) & 3u);
        vec2 nrm_2 = ((e_9 < 2u) ? ((e_9 == 0u) ? vec2(1.0, 0.0) : vec2(-1.0, 0.0)) : ((e_9 == 2u) ? vec2(0.0, 1.0) : vec2(0.0, -1.0)));
        float acc_5 = ((20.400002 / side) * (0.45 + (0.4 * r0_4)));
        float at_4 = (0.12 + (0.24 * r1_1));
        float ur = sqrt(((2.0 * at_4) / acc_5));
        float wr = (acc_5 * ur);
        float hold_1 = min(u_32, ur);
        float ah = (((0.5 * acc_5) * hold_1) * hold_1);
        float free = (u_32 - hold_1);
        float ex = (1.0 - exp((-(free) / ULV_TAU)));
        o_6.ang = (ah + (wr * free));
        o_6.ax = vec2(-(nrm_2.y), nrm_2.x);
        float down_1 = ((((0.5 * side) * sin(ah)) + (((((0.5 * side) * wr) * cos(at_4)) * ULV_TAU) * ex)) + (ULV_VT * (free - (ULV_TAU * ex))));
        float inw = (((0.5 * side) * (1.0 - cos(ah))) * exp((-(free) / 1.5)));
        o_6.off = vec3((nrm_2.x * inw), -(down_1), (nrm_2.y * inw));
    } else {
        float w_21 = ((((10.0 / side) + 0.12) * (0.6 + (0.8 * r0_4))) * (((hb_1 & 268435456u) != 0u) ? 1.0 : -1.0));
        o_6.ang = (w_21 * (u_32 - (1.2 * (1.0 - exp((-(u_32) / 1.2))))));
        o_6.ax = vec2(0.70710677, (((hb_1 & 67108864u) != 0u) ? 0.70710677 : -0.70710677));
        float _e163 = ulv_fall(u_32);
        o_6.off = vec3(0.0, -(_e163), 0.0);
    }
    UlvPose _e168 = o_6;
    return _e168;
}

bool ulv_long_gone(UlWhen w_9, float rl) {
    return (((w_9.back - rl) - w_9.out_) >= ULV_LIFE);
}

float ulv_sp(uint hb_2, UlWhen w_10, float rl_1, float t_17) {
    float s0_2 = 0.0;
    float v0_2 = 0.0;
    float x_19 = (((t_17 - w_10.back) + rl_1) / rl_1);
    if ((x_19 <= 0.0)) {
        return (t_17 - w_10.out_);
    }
    s0_2 = ((w_10.back - rl_1) - w_10.out_);
    v0_2 = rl_1;
    float _e18 = s0_2;
    if ((_e18 >= ULV_LIFE)) {
        s0_2 = (ULV_UP + ((ULV_UP_MORE * float(((hb_2 >> 12u) & 255u))) / 255.0));
        float _e33 = s0_2;
        v0_2 = (ULV_UP_V * _e33);
    }
    float _e35 = s0_2;
    float _e36 = v0_2;
    float _e39 = ulv_up(_e35, _e36, min(x_19, 1.0));
    return _e39;
}

vec2 ulv_place(uint w_11) {
    return (vec2(float((int((w_11 << 16u)) >> 16u)), float((int(w_11) >> 16u))) / vec2(16.0));
}

UlvAnchor ulv_anchor(vec3 eye, float ys) {
    UlvAnchor a_10 = UlvAnchor(vec2(0.0), vec2(0.0), 0.0, 0.0, 0);
    bool local_166 = false;
    a_10 = UlvAnchor(eye.xz, eye.xz, eye.y, 1.0, -1);
    uint _e9 = md_len();
    if ((_e9 > 15u)) {
        uint _e15 = md_at(ULA_WORD);
        local_166 = ((_e15 & 4294967040u) == ULA_MAGIC);
    } else {
        local_166 = false;
    }
    bool _e21 = local_166;
    if (_e21) {
        uint _e24 = md_at(ULA_WORD);
        a_10.on = (float((_e24 & 255u)) / 255.0);
        uint _e32 = md_at(4u);
        a_10.kept = int((_e32 & 16777215u));
        uint _e38 = md_at(5u);
        a_10.y = (uintBitsToFloat(_e38) - ys);
        uint _e43 = md_at(6u);
        vec2 _e44 = ulv_place(_e43);
        a_10.at = _e44;
        uint _e47 = md_at(7u);
        vec2 _e48 = ulv_place(_e47);
        a_10.ahead = _e48;
    }
    UlvAnchor _e49 = a_10;
    return _e49;
}

vec2 ulv_kept(UlvAnchor a_11, int k_15) {
    if ((a_11.kept < 0)) {
        return a_11.at;
    }
    uint _e18 = md_at((8u + (uint(min(max(k_15, max((a_11.kept - 7), 0)), a_11.kept)) & 7u)));
    vec2 _e19 = ulv_place(_e18);
    return _e19;
}

vec2 ulv_dodge(uint hb_3, float side_1, vec2 lo, UlWhen w_12, float rl_2, UlvAnchor an, float t_18) {
    float kt = 0.0;
    bool local_167 = false;
    bool local_168 = false;
    float tr_2 = 0.0;
    float reach_2 = 0.0;
    float across_w = 0.0;
    bool local_169 = false;
    float along = 0.0;
    float thick_1 = (3.0 + (side_1 / 24.0));
    float _e11 = ulv_sp(hb_3, w_12, rl_2, t_18);
    float first = (smoothstep(0.0, (1.0 + (side_1 / 48.0)), _e11) * an.on);
    if ((first <= 0.0)) {
        return vec2(0.0);
    }
    UlvPose _e24 = ulv_pose(hb_3, side_1, _e11);
    float yb_2 = ((an.y - 0.81) - ((0.5 * thick_1) + _e24.off.y));
    vec2 sc_1 = abs(vec2(sin(_e24.ang), cos(_e24.ang)));
    float gap = ((abs(yb_2) - (0.5 * ((side_1 * sc_1.x) + (thick_1 * sc_1.y)))) - 4.81);
    float rise0_ = (w_12.back - rl_2);
    float near_1 = (1.0 - smoothstep(45.0, 210.0, gap));
    if ((near_1 <= 0.0)) {
        return vec2(0.0);
    }
    kt = (floor((w_12.out_ / ULA_EVERY)) + 1.0);
    if ((t_18 >= rise0_)) {
        bool _e72 = ulv_long_gone(w_12, rl_2);
        local_167 = _e72;
    } else {
        local_167 = false;
    }
    bool _e74 = local_167;
    if (_e74) {
        kt = floor((rise0_ / ULA_EVERY));
    }
    float _e78 = kt;
    if ((an.kept >= 0)) {
        float _e90 = kt;
        local_168 = (int(_e90) > an.kept);
    } else {
        local_168 = false;
    }
    bool _e95 = local_168;
    float have = (smoothstep(0.0, 0.8, (t_18 - (_e78 * ULA_EVERY))) * (_e95 ? 0.0 : 1.0));
    if ((have <= 0.0)) {
        return vec2(0.0);
    }
    float _e106 = ulv_sp(hb_3, w_12, rl_2, (t_18 + 0.1));
    UlvPose _e107 = ulv_pose(hb_3, side_1, _e106);
    float vy = ((_e107.off.y - _e24.off.y) * 10.0);
    float om = ((_e107.ang - _e24.ang) * 10.0);
    if (((yb_2 * vy) > 0.0)) {
        tr_2 = (min((yb_2 / vy), 3.0) * smoothstep(2.0, 12.0, abs(vy)));
    }
    float _e147 = tr_2;
    float da = (abs(om) * (min((((0.5 * sqrt(((side_1 * side_1) + (thick_1 * thick_1)))) + 4.81) / max(abs(vy), 12.0)), 1.2) + (0.25 * _e147)));
    float _e153 = tr_2;
    float ang_5 = (_e24.ang + (om * _e153));
    vec2 nrm_3 = vec2(-(_e24.ax.y), _e24.ax.x);
    vec2 mid_1 = (lo + vec2((0.5 * side_1)));
    vec2 pa_8 = ((an.at - mid_1) - _e24.off.xz);
    vec2 pq = ((an.ahead - mid_1) - _e24.off.xz);
    vec2 par = vec2(dot(pa_8, _e24.ax), dot(pq, _e24.ax));
    vec2 perp = vec2(dot(pa_8, nrm_3), dot(pq, nrm_3));
    reach_2 = (0.5 * side_1);
    across_w = side_1;
    if ((((hb_3 >> 24u) & 3u) == 0u)) {
        reach_2 = (0.70710677 * side_1);
        float par_near = (((par.x * par.y) <= 0.0) ? 0.0 : min(abs(par.x), abs(par.y)));
        float _e209 = reach_2;
        float _e214 = reach_2;
        across_w = (2.0 * clamp(((_e209 - par_near) + (0.42 * 8.0)), 0.0, _e214));
    }
    float _e219 = across_w;
    float _e220 = across_w;
    float diag = sqrt(((_e219 * _e220) + (thick_1 * thick_1)));
    float _e225 = across_w;
    float a0_1 = atan(thick_1, _e225);
    float u1_ = (abs((fract((((ang_5 - a0_1) / 3.1415927) + 0.5)) - 0.5)) * 3.1415927);
    float u2_ = (abs((fract((((ang_5 + a0_1) / 3.1415927) + 0.5)) - 0.5)) * 3.1415927);
    float hw_3 = ((0.5 * diag) * mix(max(cos(max((u1_ - da), 0.0)), cos(max((u2_ - da), 0.0))), 1.0, smoothstep(rise0_, (rise0_ + 0.4), t_18)));
    float _e266 = reach_2;
    float _e276 = reach_2;
    float over = min(((_e266 + 8.0) - min(par.x, par.y)), ((max(par.x, par.y) + 8.0) + _e276));
    float need = ((hw_3 + 8.0) - (((perp.x * perp.y) <= 0.0) ? 0.0 : min(abs(perp.x), abs(perp.y))));
    if (!((over <= 0.0))) {
        local_169 = (need <= 0.0);
    } else {
        local_169 = true;
    }
    bool _e301 = local_169;
    if (_e301) {
        return vec2(0.0);
    }
    float _e304 = kt;
    vec2 _e306 = ulv_kept(an, int(_e304));
    float sd_2 = ((dot((_e306 - mid_1), nrm_3) >= 0.0) ? 1.0 : -1.0);
    float dn = min((sd_2 * perp.x), (sd_2 * perp.y));
    float df = max((sd_2 * perp.x), (sd_2 * perp.y));
    float m_16 = (clamp(((hw_3 + 8.0) - dn), 0.0, ((hw_3 + 8.0) + 4.0)) * (1.0 - smoothstep(4.0, (hw_3 + 8.0), -(df))));
    float across_1 = ((-(sd_2) * m_16) * smoothstep(0.0, (2.0 * 8.0), over));
    along = over;
    if ((over > 8.0)) {
        along = (8.0 * (1.0 - smoothstep(8.0, (2.0 * 8.0), over)));
    }
    float _e358 = along;
    along = ((-(sign((par.x + par.y))) * _e358) * smoothstep(0.0, 8.0, need));
    float _e365 = along;
    return (((nrm_3 * across_1) + (_e24.ax * _e365)) * ((near_1 * first) * have));
}

vec3 ulv_turn(vec3 v_6, vec2 ax_4, vec2 cs) {
    vec3 cr_1 = vec3((-(ax_4.y) * v_6.y), ((ax_4.y * v_6.x) - (ax_4.x * v_6.z)), (ax_4.x * v_6.y));
    float al_1 = ((ax_4.x * v_6.x) + (ax_4.y * v_6.z));
    return (((v_6 * cs.x) + (cr_1 * cs.y)) + (vec3(ax_4.x, 0.0, ax_4.y) * (al_1 * (1.0 - cs.x))));
}

vec3 ulv_face(vec3 p0_2, vec2 pw, int face, float up_1, vec3 nw, float s_6, float checks, float foot_1) {
    vec3 c_20 = vec3(0.0);
    vec3 _e8 = ulv_sky_at(p0_2);
    vec4 _e11 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = normalize((_e11.xyz + vec3(0.0, 0.0001, 0.0)));
    float lit_4 = ((0.5 + (0.5 * clamp(dot(nw, sun_2), 0.0, 1.0))) + (0.12 * clamp(-(nw.y), 0.0, 1.0)));
    if ((face == 0)) {
        vec3 _e36 = ulv_checker(pw, foot_1);
        c_20 = mix(_e8, mix(_e36, _e8, 0.12), checks);
        vec3 _e40 = c_20;
        c_20 = (_e40 * mix(1.0, (0.62 + (0.38 * lit_4)), smoothstep(0.1, 1.6, s_6)));
    } else {
        if ((face == 1)) {
            vec2 f_18 = (abs((fract(((pw / vec2(16.0)) + vec2(0.5))) - vec2(0.5))) * 16.0);
            float ln = (1.0 - smoothstep(0.3, (0.3 + max(foot_1, 0.2)), min(f_18.x, f_18.y)));
            vec2 cell_4 = floor((pw / vec2(16.0)));
            vec2 quarter = floor((pw / vec2(4.0)));
            float _e85 = fh21_(cell_4);
            float _e93 = fh21_((quarter + vec2(91.0)));
            float shade_1 = ((0.82 + (0.3 * _e85)) + ((0.12 * (_e93 - 0.5)) * (1.0 - smoothstep(0.4, 1.6, foot_1))));
            c_20 = (((vec3(0.085, 0.105, 0.175) * shade_1) + (vec3(0.066, 0.126, 0.24000001) * ln)) * (0.4 + (0.8 * lit_4)));
        } else {
            vec3 rim = (mix(_e8, vec3(1.0), (0.18 + (0.27 * clamp(((sun_2.y * 3.0) + 0.5), 0.0, 1.0)))) * mix(1.0, 0.42, smoothstep(0.25, 0.9, up_1)));
            c_20 = (rim * (0.55 + (0.6 * lit_4)));
        }
    }
    vec3 _e146 = c_20;
    return _e146;
}

UlHit ulv_plates(vec3 rd_16, float tmax, float t_19) {
    UlHit miss = UlHit(vec3(0.0), 1000000000.0, 0.0);
    float far_5 = 0.0;
    bool local_170 = false;
    bool local_171 = false;
    float deep = 0.0;
    float rin = 0.0;
    float rout = 0.0;
    bool back_in = false;
    float t0_3 = 0.0;
    float t1_ = 0.0;
    float ti0_ = 1000000000.0;
    float ti1_ = -1000000000.0;
    bool local_172 = false;
    bool local_173 = false;
    float best = 0.0;
    vec3 b_lp = vec3(0.0);
    vec3 b_n = vec3(0.0);
    vec2 b_c = vec2(0.0);
    vec3 b_half = vec3(0.0);
    float b_s = 0.0;
    vec2 b_ax = vec2(0.0);
    vec2 b_cs = vec2(1.0, 0.0);
    uint b_hb = 0u;
    float b_a = 0.0;
    float b_left = 1000000000.0;
    float b_new = 0.0;
    float b_clear = 1.0;
    ivec3 near_id[6] = ivec3[6](ivec3(0), ivec3(0), ivec3(0), ivec3(0), ivec3(0), ivec3(0));
    ivec2 near_c[6] = ivec2[6](ivec2(0), ivec2(0), ivec2(0), ivec2(0), ivec2(0), ivec2(0));
    vec2 near_by[6] = vec2[6](vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0));
    vec3 seen[8] = vec3[8](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    int nn = 0;
    int ns = 0;
    bool local_174 = false;
    bool local_175 = false;
    int k_16 = 0;
    bool local_176 = false;
    bool known = false;
    int j_4 = 0;
    bool local_177 = false;
    bool local_178 = false;
    bool local_179 = false;
    bool local_180 = false;
    bool local_181 = false;
    float tc_1 = 0.0;
    int i_16 = 0;
    ivec2 c_21 = ivec2(0);
    vec2 by = vec2(0.0);
    bool local_182 = false;
    bool local_183 = false;
    bool fresh = false;
    bool local_184 = false;
    bool local_185 = false;
    int j_5 = 0;
    bool local_186 = false;
    bool local_187 = false;
    bool local_188 = false;
    bool local_189 = false;
    bool local_190 = false;
    bool local_191 = false;
    bool local_192 = false;
    bool local_193 = false;
    bool sheet = false;
    float sh_s = 0.0;
    bool local_194 = false;
    bool local_195 = false;
    float down = 0.0;
    float tk = 0.0;
    int k_17 = 0;
    bool local_196 = false;
    float a_12 = 0.0;
    float rise = 0.0;
    float left_1 = 1000000000.0;
    bool local_197 = false;
    vec3 p0_3 = vec3(0.0);
    vec2 pw_1 = vec2(0.0);
    int face_1 = 2;
    float up_2 = 0.0;
    vec3 nw_1 = vec3(0.0);
    float checks_1 = 1.0;
    float foot_2 = 0.0;
    float dark = 0.0;
    if ((t_19 < ULV_SHEET_T)) {
        UlHit _e11 = miss;
        return _e11;
    }
    vec3 _e12 = ul_lcam();
    ivec2 _e13 = ul_cc();
    vec3 _e14 = ul_mid();
    float ys_1 = ((_e14.y - 1.0) + UL_SKY_H);
    float _e20 = ulv_pa();
    vec2 ro2_ = _e12.xz;
    float cy_3 = (_e12.y - ys_1);
    far_5 = tmax;
    if ((cy_3 < 0.0)) {
        local_170 = (rd_16.y > 0.012);
    } else {
        local_170 = false;
    }
    bool _e33 = local_170;
    if (_e33) {
        float tp_4 = (-(cy_3) / rd_16.y);
        float _e37 = far_5;
        if ((tp_4 < _e37)) {
            UlWhen _e47 = ul_sky_when(ivec2(floor(((ro2_ + (rd_16.xz * tp_4)) / vec2(16.0)))));
            if (!((t_19 < _e47.out_))) {
                local_171 = (t_19 >= _e47.back);
            } else {
                local_171 = true;
            }
            bool _e56 = local_171;
            if (_e56) {
                far_5 = tp_4;
            }
        }
    }
    float iy_1 = (1.0 / ((abs(rd_16.y) < 1e-5) ? 1e-5 : rd_16.y));
    float m2_1 = dot(rd_16.xz, rd_16.xz);
    vec2 rel = (ro2_ - vec2(8.0));
    float rb = dot(rel, rd_16.xz);
    float rc_1 = dot(rel, rel);
    float _e77 = ulv_fall((t_19 - ULV_SHEET_T));
    deep = min((_e77 + 100.0), 760.0);
    float _e85 = ulv_sky_ring((t_19 + 0.45));
    rin = (16.0 * _e85);
    float _e89 = rin;
    float _e90 = rin;
    float _e96 = rin;
    rin = (_e89 - ((_e96 < 416.0) ? 23.5 : ((_e90 < 800.0) ? 46.0 : 92.0)));
    float _e106 = ulv_sky_ring(((t_19 - ULV_LIFE) - 0.45));
    rout = (min((16.0 * _e106), 2720.0) + 92.0);
    if ((t_19 > UL_RELOAD)) {
        if ((t_19 > 36.77)) {
            UlHit _e120 = miss;
            return _e120;
        }
        float _e123 = ul_back_d((t_19 - 0.12));
        rin = (16.0 * _e123);
        float _e126 = rin;
        float _e127 = rin;
        float _e133 = rin;
        rin = (_e126 - ((_e133 < 416.0) ? 23.5 : ((_e127 < 800.0) ? 46.0 : 92.0)));
        float _e141 = ulv_rise_d((t_19 + 0.12));
        rout = max(((16.0 * min(_e141, ULV_SHEET)) + 92.0), 224.0);
        float _e151 = ulv_fall(11.6);
        deep = (_e151 + 96.0);
        back_in = true;
    }
    float ya_3 = ((12.0 - cy_3) * iy_1);
    float _e158 = deep;
    float yb_3 = ((-(_e158) - cy_3) * iy_1);
    t0_3 = max(min(ya_3, yb_3), 0.0);
    float _e167 = far_5;
    t1_ = min(max(ya_3, yb_3), _e167);
    if ((m2_1 > 1e-8)) {
        float _e177 = rout;
        float _e178 = rout;
        float dout = ((rb * rb) - (m2_1 * (rc_1 - (_e177 * _e178))));
        if ((dout <= 0.0)) {
            t1_ = -1.0;
        } else {
            float sq_1 = sqrt(dout);
            float _e187 = t0_3;
            t0_3 = max(_e187, ((-(rb) - sq_1) / m2_1));
            float _e192 = t1_;
            t1_ = min(_e192, ((-(rb) + sq_1) / m2_1));
        }
        float _e198 = rin;
        float _e199 = rin;
        float din = ((rb * rb) - (m2_1 * (rc_1 - (_e198 * _e199))));
        float _e204 = rin;
        if ((_e204 > 0.0)) {
            local_172 = (din > 0.0);
        } else {
            local_172 = false;
        }
        bool _e212 = local_172;
        if (_e212) {
            float sq_2 = sqrt(din);
            ti0_ = ((-(rb) - sq_2) / m2_1);
            ti1_ = ((-(rb) + sq_2) / m2_1);
        }
    } else {
        float _e220 = rout;
        float _e221 = rout;
        if (!((rc_1 > (_e220 * _e221)))) {
            float _e227 = rin;
            float _e228 = rin;
            local_173 = (rc_1 < (_e227 * abs(_e228)));
        } else {
            local_173 = true;
        }
        bool _e233 = local_173;
        if (_e233) {
            t1_ = -1.0;
        }
    }
    float _e235 = far_5;
    best = _e235;
    vec2 ih_1 = (vec2(1.0) / mix(rd_16.xz, vec2(1e-6), lessThan(abs(rd_16.xz), vec2(1e-6))));
    uint _e280 = ulv_seed();
    vec3 eye_1 = vec3(ro2_.x, cy_3, ro2_.y);
    UlvAnchor _e284 = ulv_anchor(eye_1, ys_1);
    float ranc = length((_e284.at - vec2(8.0)));
    if ((_e284.on > 0.0)) {
        float _e304 = rin;
        local_174 = (ranc > (_e304 - (4.0 * 8.0)));
    } else {
        local_174 = false;
    }
    bool _e310 = local_174;
    if (_e310) {
        float _e313 = rout;
        local_175 = (ranc < (_e313 + (4.0 * 8.0)));
    } else {
        local_175 = false;
    }
    bool _e319 = local_175;
    if (_e319) {
        bool loop_init_20 = true;
        while(true) {
            if (!loop_init_20) {
                int _e485 = k_16;
                k_16 = (_e485 + 1);
            }
            loop_init_20 = false;
            int _e322 = k_16;
            if ((_e322 < 8)) {
                int _e327 = nn;
                local_176 = (_e327 < 6);
            } else {
                local_176 = false;
            }
            bool _e331 = local_176;
            if (_e331) {
            } else {
                break;
            }
            {
                int _e334 = k_16;
                int _e338 = k_16;
                int _e346 = k_16;
                vec2 pc_3 = (((_e334 >= 4) ? _e284.ahead : _e284.at) + (8.0 * vec2(float(((2 * (_e338 & 1)) - 1)), float(((_e346 & 2) - 1)))));
                known = false;
                j_4 = 0;
                bool loop_init_21 = true;
                while(true) {
                    if (!loop_init_21) {
                        int _e390 = j_4;
                        j_4 = (_e390 + 1);
                    }
                    loop_init_21 = false;
                    int _e359 = j_4;
                    int _e360 = ns;
                    if ((_e359 < _e360)) {
                    } else {
                        break;
                    }
                    {
                        bool _e362 = known;
                        if (!(_e362)) {
                            int _e366 = j_4;
                            vec3 _e368 = seen[_e366];
                            if (all(greaterThanEqual(pc_3, _e368.xy))) {
                                int _e374 = j_4;
                                vec3 _e376 = seen[_e374];
                                int _e378 = j_4;
                                float _e381 = seen[_e378].z;
                                local_178 = all(lessThan(pc_3, (_e376.xy + vec2(_e381))));
                            } else {
                                local_178 = false;
                            }
                            bool _e387 = local_178;
                            local_177 = _e387;
                        } else {
                            local_177 = true;
                        }
                        bool _e389 = local_177;
                        known = _e389;
                    }
                }
                bool _e393 = known;
                if (_e393) {
                    continue;
                }
                ivec2 c_37 = ivec2(floor((pc_3 / vec2(16.0))));
                UlTile _e400 = ul_tile(c_37, 1);
                float side_5 = float((16 << uint(_e400.lvl)));
                vec2 lo_8 = (vec2(_e400.q) * side_5);
                int _e409 = ns;
                seen[_e409] = vec3(lo_8, side_5);
                int _e412 = ns;
                ns = (_e412 + 1);
                if ((_e400.d > ULV_SHEET)) {
                    continue;
                }
                UlWhen _e418 = ul_sky_tile_when(_e400);
                uint _e432 = pcg((_e280 ^ ((uint(_e400.lvl) * 5369127u) + 181u)));
                uint _e434 = pcg((uint(_e400.q.y) ^ _e432));
                uint _e436 = pcg((uint(_e400.q.x) ^ _e434));
                float _e438 = ulv_rise_of(_e436, _e400.d, _e418);
                float s_22 = (t_19 - _e418.out_);
                float rise_2 = (((t_19 - _e418.back) + _e438) / _e438);
                if ((s_22 >= 0.0)) {
                    local_179 = (rise_2 < 1.0);
                } else {
                    local_179 = false;
                }
                bool _e452 = local_179;
                if (_e452) {
                    if (!((s_22 < ULV_LIFE))) {
                        local_181 = (rise_2 > 0.0);
                    } else {
                        local_181 = true;
                    }
                    bool _e463 = local_181;
                    local_180 = _e463;
                } else {
                    local_180 = false;
                }
                bool _e465 = local_180;
                if (_e465) {
                    vec2 _e466 = ulv_dodge(_e436, side_5, lo_8, _e418, _e438, _e284, t_19);
                    if ((dot(_e466, _e466) > 1e-6)) {
                        int _e470 = nn;
                        near_id[_e470] = ivec3(_e400.lvl, _e400.q.x, _e400.q.y);
                        int _e478 = nn;
                        near_c[_e478] = c_37;
                        int _e480 = nn;
                        near_by[_e480] = _e466;
                        int _e482 = nn;
                        nn = (_e482 + 1);
                    }
                }
            }
        }
    }
    float _e488 = t0_3;
    tc_1 = _e488;
    float _e493 = _group_0_binding_4_fs.resolution.x;
    int n_14 = (56 + int((_e493 < 0.0)));
    int _e499 = nn;
    i_16 = -(_e499);
    bool loop_init_22 = true;
    while(true) {
        if (!loop_init_22) {
            int _e903 = i_16;
            i_16 = (_e903 + 1);
        }
        loop_init_22 = false;
        int _e502 = i_16;
        if ((_e502 < n_14)) {
        } else {
            break;
        }
        {
            c_21 = ivec2(0);
            by = vec2(0.0);
            int _e510 = i_16;
            if ((_e510 < 0)) {
                int _e513 = i_16;
                int _e514 = nn;
                ivec2 _e517 = near_c[(_e513 + _e514)];
                c_21 = _e517;
                int _e518 = i_16;
                int _e519 = nn;
                vec2 _e522 = near_by[(_e518 + _e519)];
                by = _e522;
            } else {
                float _e523 = tc_1;
                float _e524 = ti0_;
                if ((_e523 > _e524)) {
                    float _e528 = tc_1;
                    float _e529 = ti1_;
                    local_182 = (_e528 < _e529);
                } else {
                    local_182 = false;
                }
                bool _e532 = local_182;
                if (_e532) {
                    float _e533 = ti1_;
                    tc_1 = _e533;
                }
                float _e534 = tc_1;
                float _e535 = t1_;
                if (!((_e534 >= _e535))) {
                    float _e540 = tc_1;
                    float _e541 = best;
                    local_183 = (_e540 >= _e541);
                } else {
                    local_183 = true;
                }
                bool _e544 = local_183;
                if (_e544) {
                    break;
                }
                float _e546 = tc_1;
                c_21 = ivec2(floor(((ro2_ + (rd_16.xz * (_e546 + 0.02))) / vec2(16.0))));
            }
            ivec2 _e556 = c_21;
            UlTile _e558 = ul_tile(_e556, 1);
            float side_6 = float((16 << uint(_e558.lvl)));
            vec2 lo_9 = (vec2(_e558.q) * side_6);
            fresh = (_e558.d <= ULV_SHEET);
            int _e571 = i_16;
            if ((_e571 >= 0)) {
                vec2 ex_1 = ((mix(lo_9, (lo_9 + vec2(side_6)), greaterThan(rd_16.xz, vec2(0.0))) - ro2_) * ih_1);
                float tin_1 = tc_1;
                float _e587 = tc_1;
                tc_1 = max(min(ex_1.x, ex_1.y), (_e587 + 0.05));
                bool _e591 = back_in;
                if (_e591) {
                    local_184 = (_e558.d >= 5.0);
                } else {
                    local_184 = false;
                }
                bool _e598 = local_184;
                if (_e598) {
                    float _e600 = ulv_rise_len(_e558.d);
                    float _e602 = ul_back(_e558.d);
                    float left_3 = (_e602 - t_19);
                    float _e615 = ulv_up(11.6, (ULV_UP_V * 11.6), clamp((1.0 - ((left_3 + 0.1) / (_e600 * 0.9))), 0.0, 1.0));
                    float _e616 = ulv_fall(_e615);
                    float low = ((_e616 + (10.0 * sqrt(side_6))) + (0.7 * side_6));
                    float _e634 = ulv_up(ULV_UP, -28.599998, clamp((1.0 - ((left_3 - 0.1) / (_e600 * 1.1))), 0.0, 1.0));
                    float _e639 = ulv_fall(max((_e634 - UL_GIVE), 0.0));
                    float high = ((_e639 - 40.0) - (0.52 * side_6));
                    float ya_4 = (cy_3 + (rd_16.y * tin_1));
                    float _e649 = tc_1;
                    float yb_4 = (cy_3 + (rd_16.y * _e649));
                    if (!((max(ya_4, yb_4) < -(low)))) {
                        local_185 = (min(ya_4, yb_4) > -(high));
                    } else {
                        local_185 = true;
                    }
                    bool _e662 = local_185;
                    if (_e662) {
                        fresh = false;
                    }
                }
                ivec3 id_2 = ivec3(_e558.lvl, _e558.q.x, _e558.q.y);
                j_5 = 0;
                bool loop_init_23 = true;
                while(true) {
                    if (!loop_init_23) {
                        int _e686 = j_5;
                        j_5 = (_e686 + 1);
                    }
                    loop_init_23 = false;
                    int _e672 = j_5;
                    int _e673 = nn;
                    if ((_e672 < _e673)) {
                    } else {
                        break;
                    }
                    {
                        bool _e675 = fresh;
                        if (_e675) {
                            int _e678 = j_5;
                            ivec3 _e680 = near_id[_e678];
                            local_186 = !(all(equal(_e680, id_2)));
                        } else {
                            local_186 = false;
                        }
                        bool _e685 = local_186;
                        fresh = _e685;
                    }
                }
            }
            bool _e689 = fresh;
            if (_e689) {
                UlWhen _e690 = ul_sky_tile_when(_e558);
                uint _e704 = pcg((_e280 ^ ((uint(_e558.lvl) * 5369127u) + 181u)));
                uint _e706 = pcg((uint(_e558.q.y) ^ _e704));
                uint _e708 = pcg((uint(_e558.q.x) ^ _e706));
                float _e710 = ulv_rise_of(_e708, _e558.d, _e690);
                float s_23 = (t_19 - _e690.out_);
                float rise_3 = (((t_19 - _e690.back) + _e710) / _e710);
                if ((s_23 >= 0.0)) {
                    local_187 = (rise_3 < 1.0);
                } else {
                    local_187 = false;
                }
                bool _e724 = local_187;
                if (_e724) {
                    if (!((s_23 < ULV_LIFE))) {
                        local_189 = (rise_3 > 0.0);
                    } else {
                        local_189 = true;
                    }
                    bool _e735 = local_189;
                    local_188 = _e735;
                } else {
                    local_188 = false;
                }
                bool _e737 = local_188;
                if (_e737) {
                    float _e738 = ulv_sp(_e708, _e690, _e710, t_19);
                    UlvPose _e739 = ulv_pose(_e708, side_6, _e738);
                    float thick_2 = (3.0 + (side_6 / 24.0));
                    vec3 hbox_1 = vec3((0.5 * side_6), (0.5 * thick_2), (0.5 * side_6));
                    float _e758 = by.x;
                    float _e772 = by.y;
                    vec3 ctr_2 = vec3((((lo_9.x + hbox_1.x) + _e739.off.x) + _e758), ((0.5 * thick_2) + _e739.off.y), (((lo_9.y + hbox_1.z) + _e739.off.z) + _e772));
                    vec3 q_20 = (vec3(ro2_.x, cy_3, ro2_.y) - ctr_2);
                    float al_2 = dot(q_20, rd_16);
                    if (((dot(q_20, q_20) - (al_2 * al_2)) < (((0.5 * side_6) * side_6) + (thick_2 * thick_2)))) {
                        vec2 cs_1 = vec2(cos(_e739.ang), -(sin(_e739.ang)));
                        vec3 _e796 = ulv_turn(q_20, _e739.ax, cs_1);
                        vec3 _e798 = ulv_turn(rd_16, _e739.ax, cs_1);
                        vec3 idl = (vec3(1.0) / mix(_e798, vec3(1e-6), lessThan(abs(_e798), vec3(1e-6))));
                        vec3 ta_7 = ((-(hbox_1) - _e796) * idl);
                        vec3 tb_5 = ((hbox_1 - _e796) * idl);
                        vec3 tn_2 = min(ta_7, tb_5);
                        vec3 tf_2 = max(ta_7, tb_5);
                        float nearest_1 = max(max(tn_2.x, tn_2.y), tn_2.z);
                        vec3 hp_1 = (rd_16 * nearest_1);
                        float cl = smoothstep(2.4, 9.5, length((hp_1 - vec3(0.0, clamp(hp_1.y, -1.62, 0.0), 0.0))));
                        float clear = (cl * cl);
                        if ((nearest_1 < min(min(tf_2.x, tf_2.y), tf_2.z))) {
                            local_190 = (nearest_1 > 0.0);
                        } else {
                            local_190 = false;
                        }
                        bool _e846 = local_190;
                        if (_e846) {
                            float _e849 = best;
                            local_191 = (nearest_1 < _e849);
                        } else {
                            local_191 = false;
                        }
                        bool _e852 = local_191;
                        if (_e852) {
                            local_192 = (clear > 0.0);
                        } else {
                            local_192 = false;
                        }
                        bool _e858 = local_192;
                        if (_e858) {
                            b_clear = clear;
                            best = nearest_1;
                            b_lp = (_e796 + (_e798 * nearest_1));
                            b_n = (-(sign(_e798)) * step(vec3(nearest_1), tn_2));
                            b_c = (lo_9 + hbox_1.xz);
                            b_half = hbox_1;
                            b_s = _e738;
                            b_ax = _e739.ax;
                            b_cs = vec2(cs_1.x, -(cs_1.y));
                            b_hb = _e708;
                            b_left = ((rise_3 > 0.0) ? ((1.0 - rise_3) * _e710) : 1000000000.0);
                            b_a = (1.0 - smoothstep(10.3, 11.9, _e738));
                            b_new = 0.0;
                            if ((rise_3 > 0.0)) {
                                bool _e890 = ulv_long_gone(_e690, _e710);
                                local_193 = _e890;
                            } else {
                                local_193 = false;
                            }
                            bool _e892 = local_193;
                            if (_e892) {
                                b_new = (1.0 - smoothstep(0.0, 0.16, rise_3));
                                float _e898 = b_a;
                                b_a = (_e898 * smoothstep(0.0, 0.1, rise_3));
                            }
                        }
                    }
                }
            }
        }
    }
    sh_s = (t_19 - ULV_SHEET_T);
    float _e913 = ul_sky_back(ULV_SHEET, 0.0);
    float _e915 = ulv_rise_len(ULV_SHEET);
    if ((t_19 > (_e913 - _e915))) {
        local_194 = (t_19 < 36.77);
    } else {
        local_194 = false;
    }
    bool sh_up = local_194;
    float _e924 = sh_s;
    if (!((_e924 < 6.0))) {
        local_195 = sh_up;
    } else {
        local_195 = true;
    }
    bool _e931 = local_195;
    if (_e931) {
        float _e932 = sh_s;
        float _e937 = ulv_fall(max((_e932 - UL_GIVE), 0.0));
        down = _e937;
        float _e939 = down;
        tk = ((-(_e939) - cy_3) * iy_1);
        if (sh_up) {
            tk = 3000.0;
            float _e949 = _group_0_binding_4_fs.resolution.x;
            int nk_1 = (4 + int((_e949 < 0.0)));
            bool loop_init_24 = true;
            while(true) {
                if (!loop_init_24) {
                    int _e995 = k_17;
                    k_17 = (_e995 + 1);
                }
                loop_init_24 = false;
                int _e957 = k_17;
                if ((_e957 < nk_1)) {
                } else {
                    break;
                }
                {
                    float _e960 = tk;
                    float dd_4 = max(length((((ro2_ + (rd_16.xz * clamp(_e960, 0.0, 30000.0))) / vec2(16.0)) - vec2(0.5))), ULV_SHEET);
                    float _e975 = ulv_rise_len(dd_4);
                    float _e979 = ul_sky_back(dd_4, 0.5);
                    float _e984 = ulv_up(11.3, (ULV_UP_V * 11.3), clamp((((t_19 - _e979) + _e975) / _e975), 0.0, 1.0));
                    sh_s = _e984;
                    float _e985 = sh_s;
                    float _e990 = ulv_fall(max((_e985 - UL_GIVE), 0.0));
                    down = _e990;
                    float _e991 = down;
                    tk = ((-(_e991) - cy_3) * iy_1);
                }
            }
        }
        float _e998 = tk;
        if ((_e998 > 0.0)) {
            float _e1003 = tk;
            float _e1004 = best;
            local_196 = (_e1003 < _e1004);
        } else {
            local_196 = false;
        }
        bool _e1007 = local_196;
        if (_e1007) {
            float _e1009 = tk;
            vec2 p_27 = (ro2_ + (rd_16.xz * _e1009));
            ivec2 q_21 = ivec2(floor((p_27 / vec2(128.0))));
            float dq = length((((vec2(q_21) + vec2(0.5)) * 8.0) - vec2(0.5)));
            if ((dq > ULV_SHEET)) {
                uint _e1039 = pcg((((uint(q_21.x) * 73856093u) ^ (uint(q_21.y) * 19349663u)) ^ _e280));
                float hq_2 = (float((_e1039 & 1023u)) / 1023.0);
                float _e1045 = tk;
                float small_1 = smoothstep(3200.0, 7000.0, _e1045);
                float _e1049 = sh_s;
                float goes = ((_e1049 - 0.2) - (3.4 * (1.0 - smoothstep(ULV_SHEET, 765.0, dq))));
                a_12 = mix((1.0 - smoothstep(0.0, 0.6, (goes - (0.9 * hq_2)))), (1.0 - smoothstep(0.0, 1.5, goes)), small_1);
                if (sh_up) {
                    float _e1079 = ulv_rise_len(dq);
                    UlWhen _e1082 = ul_sky_tile_when(UlTile(3, q_21, dq));
                    rise = (((t_19 - _e1082.back) + _e1079) / _e1079);
                    float _e1087 = rise;
                    left_1 = ((1.0 - _e1087) * _e1079);
                    float _e1091 = rise;
                    float _e1095 = rise;
                    a_12 = (smoothstep(0.0, 0.1, _e1091) * step(_e1095, 1.0));
                }
                float _e1099 = a_12;
                if ((_e1099 > 0.0)) {
                    sheet = true;
                    b_clear = 1.0;
                    float _e1104 = tk;
                    best = _e1104;
                    b_lp = vec3(p_27.x, 0.0, p_27.y);
                    float _e1109 = sh_s;
                    b_s = _e1109;
                    float _e1110 = left_1;
                    b_left = _e1110;
                    float _e1111 = rise;
                    b_new = (sh_up ? (1.0 - smoothstep(0.0, 0.16, _e1111)) : 0.0);
                    float _e1119 = a_12;
                    b_a = _e1119;
                }
            }
        }
    }
    float _e1120 = best;
    float _e1121 = far_5;
    if (!((_e1120 >= _e1121))) {
        float _e1126 = b_a;
        local_197 = (_e1126 <= 0.0);
    } else {
        local_197 = true;
    }
    bool _e1130 = local_197;
    if (_e1130) {
        UlHit _e1131 = miss;
        return _e1131;
    }
    vec3 _e1132 = ulv_base(rd_16);
    bool _e1152 = sheet;
    if (_e1152) {
        bool under_1 = (rd_16.y > 0.0);
        float _e1157 = b_lp.x;
        float _e1162 = b_lp.z;
        p0_3 = vec3((_e1157 - ro2_.x), -(cy_3), (_e1162 - ro2_.y));
        vec3 _e1166 = b_lp;
        pw_1 = _e1166.xz;
        face_1 = (under_1 ? 0 : 1);
        nw_1 = vec3(0.0, (under_1 ? -1.0 : 1.0), 0.0);
        float _e1177 = best;
        foot_2 = ((_e1177 * _e20) / max(abs(rd_16.y), 0.03));
        float _e1184 = b_s;
        float _e1192 = b_left;
        float _e1196 = b_left;
        checks_1 = ((max((1.0 - smoothstep(0.1, 0.9, _e1184)), 0.0) * step(100000000.0, _e1192)) + (1.0 - smoothstep(0.02, 0.09, _e1196)));
        float _e1203 = b_s;
        float _e1207 = best;
        dark = (smoothstep(0.6, 5.0, _e1203) * (0.3 + (0.5 * smoothstep(2500.0, 9000.0, _e1207))));
    } else {
        vec3 _e1216 = b_n;
        vec2 _e1217 = b_ax;
        vec2 _e1218 = b_cs;
        vec3 _e1219 = ulv_turn(_e1216, _e1217, _e1218);
        nw_1 = _e1219;
        float _e1221 = b_c.x;
        float _e1223 = b_lp.x;
        float _e1226 = b_half.y;
        float _e1228 = b_lp.y;
        float _e1231 = b_c.y;
        float _e1233 = b_lp.z;
        vec3 rest = vec3((_e1221 + _e1223), (_e1226 + _e1228), (_e1231 + _e1233));
        p0_3 = (rest - vec3(ro2_.x, cy_3, ro2_.y));
        pw_1 = rest.xz;
        float _e1241 = best;
        vec3 _e1243 = nw_1;
        foot_2 = ((_e1241 * _e20) / max(abs(dot(_e1243, rd_16)), 0.05));
        float _e1250 = b_lp.y;
        float _e1252 = b_half.y;
        float _e1255 = b_half.y;
        up_2 = ((_e1250 + _e1252) / (2.0 * _e1255));
        float _e1260 = b_n.y;
        if ((_e1260 < -0.5)) {
            face_1 = 0;
        } else {
            float _e1265 = b_n.y;
            if ((_e1265 > 0.5)) {
                face_1 = 1;
            }
        }
        float _e1270 = pw_1.x;
        float _e1277 = pw_1.y;
        uint _e1283 = b_hb;
        uint _e1285 = pcg((uint(int(floor((_e1277 / 4.0)))) ^ _e1283));
        uint _e1287 = pcg((uint(int(floor((_e1270 / 4.0)))) ^ _e1285));
        float _e1288 = foot_2;
        float fine = (1.0 - smoothstep(0.8, 2.4, _e1288));
        uint _e1294 = b_hb;
        if ((((_e1294 >> 20u) & 7u) != 0u)) {
            float at_5 = (0.06 + ((0.5 * float((_e1287 & 255u))) / 255.0));
            float _e1310 = b_s;
            float _e1318 = b_s;
            checks_1 = mix((1.0 - smoothstep(0.06, 0.68, _e1310)), (1.0 - smoothstep(at_5, (at_5 + 0.12), _e1318)), fine);
            float _e1323 = b_left;
            if ((_e1323 < 100000000.0)) {
                float _e1326 = b_left;
                checks_1 = (1.0 - smoothstep(0.02, 0.09, (_e1326 - (((0.03 * float((_e1287 >> 24u))) / 255.0) * fine))));
            }
        }
        float _e1345 = best;
        float drop_1 = ((ys_1 + rest.y) - (_e12.y + (rd_16.y * _e1345)));
        float _e1354 = best;
        float _e1360 = b_s;
        dark = max((smoothstep(200.0, 540.0, drop_1) * 0.85), ((smoothstep(1400.0, 6000.0, _e1354) * 0.6) * smoothstep(0.3, 2.5, _e1360)));
    }
    vec3 _e1366 = p0_3;
    vec2 _e1367 = pw_1;
    int _e1368 = face_1;
    float _e1369 = up_2;
    vec3 _e1370 = nw_1;
    float _e1371 = b_s;
    float _e1372 = checks_1;
    float _e1373 = foot_2;
    vec3 _e1374 = ulv_face(_e1366, _e1367, _e1368, _e1369, _e1370, _e1371, _e1372, _e1373);
    float _e1375 = dark;
    float _e1376 = b_new;
    vec3 col_3 = mix(_e1374, _e1132, max(_e1375, (0.85 * _e1376)));
    if ((cy_3 > 0.0)) {
        float _e1383 = b_a;
        float _e1384 = b_s;
        b_a = (_e1383 * smoothstep(0.0, 0.7, _e1384));
    }
    float _e1389 = best;
    float _e1390 = b_a;
    float _e1391 = b_clear;
    return UlHit(col_3, _e1389, (_e1390 * _e1391));
}

bool ulf_ready() {
    bool local_198 = false;
    uint _e0 = md_len();
    if ((_e0 > ULF_COLS)) {
        uint _e6 = md_at(UL_LAND);
        local_198 = (_e6 == ULF_MAGIC);
    } else {
        local_198 = false;
    }
    bool _e10 = local_198;
    return _e10;
}

float ulf_far_out(float x_11) {
    if ((x_11 >= UL_FAR0_)) {
        return (UL_RC * exp((clamp(((UL_T0_ - x_11) / 5.1), 0.0, 1.0) * 1.8506)));
    }
    return (UL_DF + ((100.0 * (UL_FAR0_ - x_11)) / 0.5999999));
}

float ulf_far_back(float x_12) {
    float _e3 = ul_back_d((x_12 - UL_BACK_LAND));
    return max(_e3, 10.0);
}

float ulf_real_out(float x_13) {
    return (UL_RC * pow(clamp((1.0 - ((x_13 - UL_T0_) / 18.0)), 0.0, 1.0), UL_P));
}

vec2 ulf_band(int lvl, float t_20, bool real_back) {
    float lo_1 = 1000000000.0;
    float hi = -1.0;
    bool local_199 = false;
    bool local_200 = false;
    bool local_201 = false;
    float a_13 = 0.0;
    bool local_202 = false;
    bool local_203 = false;
    if ((t_20 > 3.2)) {
        local_199 = (t_20 < 15.4);
    } else {
        local_199 = false;
    }
    bool _e14 = local_199;
    if (_e14) {
        float _e17 = ulf_far_out((t_20 + 0.3));
        lo_1 = _e17;
        float _e22 = ulf_far_out(((t_20 - UL_FALL) - 0.3));
        hi = _e22;
    }
    float _e24 = ul_back(10.0);
    if ((t_20 > (((_e24 + UL_BACK_LAND) - ULF_RISE) - 0.3))) {
        local_200 = (t_20 < 37.25);
    } else {
        local_200 = false;
    }
    bool _e37 = local_200;
    if (_e37) {
        float _e38 = lo_1;
        float _e41 = ulf_far_back((t_20 - 0.2));
        lo_1 = min(_e38, _e41);
        float _e43 = hi;
        float _e48 = ulf_far_back(((t_20 + ULF_RISE) + 0.2));
        hi = max(_e43, _e48);
    }
    if ((lvl == 0)) {
        if ((t_20 > 8.5)) {
            local_201 = (t_20 < 32.8);
        } else {
            local_201 = false;
        }
        bool _e59 = local_201;
        if (_e59) {
            if (((t_20 + 0.7) < 24.400002)) {
                float _e68 = ulf_real_out((t_20 + 0.7));
                a_13 = (_e68 - 1.0);
            }
            float _e71 = lo_1;
            float _e72 = a_13;
            lo_1 = min(_e71, _e72);
            float _e74 = hi;
            float _e79 = ulf_real_out(((t_20 - UL_FALL) - 4.7));
            hi = max(_e74, (_e79 + 1.0));
        }
        if (real_back) {
            local_202 = (t_20 > 32.050003);
        } else {
            local_202 = false;
        }
        bool _e88 = local_202;
        if (_e88) {
            float _e92 = ul_back(12.0);
            local_203 = (t_20 < ((_e92 + UL_BACK_LAND) + 0.1));
        } else {
            local_203 = false;
        }
        bool _e99 = local_203;
        if (_e99) {
            lo_1 = 0.0;
            float _e101 = hi;
            hi = max(_e101, 12.0);
        }
        float _e104 = hi;
        hi = min(_e104, 17.0);
    } else {
        float side_7 = float((1 << uint(lvl)));
        float _e111 = lo_1;
        lo_1 = max(_e111, ((lvl == 1) ? 14.0 : ((lvl == 2) ? 26.0 : 50.0)));
        float _e122 = hi;
        hi = min(_e122, (((lvl == 1) ? 26.0 : ((lvl == 2) ? 50.0 : 1000000000.0)) + side_7));
    }
    float _e134 = lo_1;
    float _e135 = hi;
    return vec2(_e134, _e135);
}

UlfSeen ulf_seen(vec3 p_23) {
    UlfSeen o_7 = UlfSeen(vec3(0.0), vec2(0.0), 0.0);
    bool local_204 = false;
    o_7.k = 0.0;
    mat4x4 _e6 = _group_0_binding_4_fs.projection;
    mat4x4 _e9 = _group_0_binding_4_fs.view;
    vec4 c_38 = ((_e6 * _e9) * vec4(p_23, 1.0));
    if ((c_38.w <= 0.05)) {
        UlfSeen _e17 = o_7;
        return _e17;
    }
    o_7.uv = vec2((((c_38.x / c_38.w) * 0.5) + 0.5), (0.5 - ((c_38.y / c_38.w) * 0.5)));
    vec2 _e35 = o_7.uv;
    if (!(any(lessThan(_e35, vec2(0.0))))) {
        vec2 _e44 = o_7.uv;
        local_204 = any(greaterThan(_e44, vec2(1.0)));
    } else {
        local_204 = true;
    }
    bool _e50 = local_204;
    if (_e50) {
        UlfSeen _e51 = o_7;
        return _e51;
    }
    vec2 _e53 = o_7.uv;
    float _e54 = depth_at(_e53);
    bool _e55 = is_sky(_e54);
    if (_e55) {
        o_7.k = -1.0;
        UlfSeen _e58 = o_7;
        return _e58;
    }
    vec2 _e61 = o_7.uv;
    vec3 _e62 = world_offset(_e61, _e54);
    o_7.p = _e62;
    o_7.k = 1.0;
    UlfSeen _e65 = o_7;
    return _e65;
}

bool ulf_own(vec3 g_3, float k_18, vec2 ctr, float S, float pad) {
    bool local_205 = false;
    bool local_206 = false;
    if ((k_18 > 0.5)) {
        local_205 = all(lessThanEqual(abs((g_3.xz - ctr)), vec2(((0.5 * S) + pad))));
    } else {
        local_205 = false;
    }
    bool _e19 = local_205;
    if (_e19) {
        local_206 = (abs((g_3.y - UL_CLOUD_Y)) >= 6.0);
    } else {
        local_206 = false;
    }
    bool _e29 = local_206;
    return _e29;
}

float ulf_far_top(vec2 ctr_1, float S_1, vec3 ro_1) {
    float fall_1 = 0.0;
    int tried = 0;
    bool known_1 = false;
    int ci_2 = 0;
    vec2 c_22 = vec2(0.0);
    float lo_2 = 0.0;
    float hi_1 = 0.0;
    bool bad = false;
    bool hidden = false;
    vec3 land_hi = vec3(0.0);
    float k_hi = 0.0;
    vec3 land_lo = vec3(0.0);
    float k_lo = 0.0;
    float slop = 0.0;
    int guide = 0;
    bool pointed = false;
    float h_3 = 0.0;
    int i_17 = 0;
    bool hid = false;
    bool local_207 = false;
    bool local_208 = false;
    bool local_209 = false;
    bool local_210 = false;
    float want = 0.0;
    bool local_211 = false;
    bool local_212 = false;
    bool local_213 = false;
    bool local_214 = false;
    bool local_215 = false;
    bool local_216 = false;
    float _e6 = _group_0_binding_4_fs.resolution.x;
    int zero = int((_e6 < 0.0));
    vec3 _e10 = ul_mid();
    float gy_1 = _e10.y;
    fall_1 = gy_1;
    bool loop_init_25 = true;
    while(true) {
        if (!loop_init_25) {
            int _e372 = ci_2;
            ci_2 = (_e372 + 1);
        }
        loop_init_25 = false;
        int _e19 = ci_2;
        if ((_e19 < (6 + zero))) {
        } else {
            break;
        }
        {
            int _e23 = tried;
            if ((_e23 >= 1)) {
                break;
            }
            int _e26 = ci_2;
            float on_4 = float(int((_e26 > 0)));
            int _e34 = ci_2;
            int _e42 = ci_2;
            c_22 = (ctr_1 + (((0.3 * S_1) * on_4) * vec2((((_e34 & 1) == 1) ? 1.0 : -1.0), ((_e42 > 2) ? 1.0 : -1.0))));
            int _e52 = ci_2;
            if ((_e52 == 5)) {
                mat4x4 _e57 = _group_0_binding_4_fs.inverse_view;
                vec2 fw_1 = (_e57 * vec4(0.0, 0.0, -1.0, 0.0)).xz;
                vec2 f_19 = (fw_1 / vec2(max(length(fw_1), 0.0001)));
                c_22 = clamp((ro_1.xz + (f_19 * max(dot((ctr_1 - ro_1.xz), f_19), 0.0))), ((ctr_1 - vec2((0.5 * S_1))) + vec2(0.5)), ((ctr_1 + vec2((0.5 * S_1))) - vec2(0.5)));
            }
            lo_2 = ULF_YLO;
            hi_1 = 330.0;
            bad = false;
            hidden = false;
            land_hi = vec3(0.0);
            k_hi = 0.0;
            land_lo = vec3(0.0);
            k_lo = 0.0;
            slop = 0.0;
            guide = 4;
            pointed = false;
            h_3 = gy_1;
            i_17 = 0;
            bool loop_init_26 = true;
            while(true) {
                if (!loop_init_26) {
                    int _e299 = i_17;
                    i_17 = (_e299 + 1);
                }
                loop_init_26 = false;
                int _e120 = i_17;
                if ((_e120 < (10 + zero))) {
                } else {
                    break;
                }
                {
                    float _e125 = c_22.x;
                    float _e126 = h_3;
                    float _e128 = c_22.y;
                    UlfSeen _e131 = ulf_seen((vec3(_e125, _e126, _e128) - ro_1));
                    float _e133 = c_22.x;
                    float _e134 = h_3;
                    float _e136 = c_22.y;
                    float dp_1 = length((vec3(_e133, _e134, _e136) - ro_1));
                    float tol = (1.5 + (0.004 * dp_1));
                    hid = false;
                    if ((_e131.k > 0.5)) {
                        if ((length(_e131.p) < (dp_1 - tol))) {
                            local_207 = (abs(((_e131.p.y + ro_1.y) - UL_CLOUD_Y)) >= 6.0);
                        } else {
                            local_207 = false;
                        }
                        bool _e165 = local_207;
                        hid = _e165;
                    } else {
                        if ((_e131.k == 0.0)) {
                            if ((_e131.uv.y > 1.0)) {
                                hid = true;
                            } else {
                                if ((_e131.uv.y >= 0.0)) {
                                    bad = true;
                                    break;
                                }
                            }
                        }
                    }
                    vec3 g_8 = (_e131.p + ro_1);
                    float _e182 = h_3;
                    slop = ((tol * abs((ro_1.y - _e182))) / max(dp_1, 1.0));
                    bool _e189 = hid;
                    if (_e189) {
                        float _e190 = h_3;
                        lo_2 = _e190;
                        hidden = true;
                        land_lo = g_8;
                        k_lo = _e131.k;
                    } else {
                        float _e193 = h_3;
                        hi_1 = _e193;
                        land_hi = g_8;
                        k_hi = _e131.k;
                    }
                    float _e195 = hi_1;
                    float _e196 = lo_2;
                    float _e198 = slop;
                    if (!(((_e195 - _e196) < (1.1 + _e198)))) {
                        bool _e205 = hid;
                        if (!(_e205)) {
                            float _e209 = h_3;
                            local_209 = (_e209 < -63.0);
                        } else {
                            local_209 = false;
                        }
                        bool _e213 = local_209;
                        local_208 = _e213;
                    } else {
                        local_208 = true;
                    }
                    bool _e215 = local_208;
                    if (_e215) {
                        break;
                    }
                    float was = h_3;
                    float _e217 = lo_2;
                    float _e218 = hi_1;
                    h_3 = (0.5 * (_e217 + _e218));
                    int _e222 = i_17;
                    if ((_e222 == 0)) {
                        local_210 = (_e131.k < -0.5);
                    } else {
                        local_210 = false;
                    }
                    bool _e231 = local_210;
                    if (_e231) {
                        h_3 = -63.5;
                    } else {
                        int _e233 = guide;
                        if ((_e233 > 0)) {
                            float _e236 = slop;
                            want = ((was - _e236) - 1.0);
                            if ((_e131.k > 0.5)) {
                                local_211 = (abs((g_8.y - UL_CLOUD_Y)) >= 6.0);
                            } else {
                                local_211 = false;
                            }
                            bool _e253 = local_211;
                            if (_e253) {
                                want = (g_8.y + 0.5);
                                bool _e257 = hid;
                                if (!(_e257)) {
                                    local_212 = (abs((g_8.y - was)) < 2.5);
                                } else {
                                    local_212 = false;
                                }
                                bool _e267 = local_212;
                                if (_e267) {
                                    float _e270 = slop;
                                    want = ((min(g_8.y, was) - _e270) - 1.0);
                                }
                            } else {
                                bool _e274 = hid;
                                if (!(_e274)) {
                                    bool _e278 = pointed;
                                    local_213 = !(_e278);
                                } else {
                                    local_213 = true;
                                }
                                bool _e281 = local_213;
                                if (_e281) {
                                    float _e282 = lo_2;
                                    want = _e282;
                                }
                            }
                            float _e283 = want;
                            float _e284 = lo_2;
                            if ((_e283 > _e284)) {
                                float _e288 = want;
                                float _e289 = hi_1;
                                local_214 = (_e288 < _e289);
                            } else {
                                local_214 = false;
                            }
                            bool _e292 = local_214;
                            if (_e292) {
                                float _e293 = want;
                                h_3 = _e293;
                                int _e294 = guide;
                                guide = (_e294 - 1);
                                pointed = true;
                            } else {
                                pointed = false;
                            }
                        }
                    }
                }
            }
            bool _e302 = bad;
            if (_e302) {
                continue;
            }
            bool _e303 = hidden;
            if (!(_e303)) {
                float _e305 = k_hi;
                if ((_e305 != 0.0)) {
                    return -1000000000.0;
                }
                continue;
            }
            int _e309 = tried;
            tried = (_e309 + 1);
            float _e312 = hi_1;
            float _e313 = lo_2;
            float _e315 = slop;
            if (((_e312 - _e313) < (1.1 + _e315))) {
                vec3 _e319 = land_hi;
                float _e320 = k_hi;
                bool _e322 = ulf_own(_e319, _e320, ctr_1, S_1, 8.0);
                if (_e322) {
                    float _e326 = land_hi.y;
                    float _e327 = hi_1;
                    local_215 = (abs((_e326 - _e327)) < 3.0);
                } else {
                    local_215 = false;
                }
                bool _e333 = local_215;
                if (_e333) {
                    float _e335 = land_hi.y;
                    float _e336 = lo_2;
                    float _e337 = hi_1;
                    return clamp(_e335, _e336, (_e337 + 1.0));
                }
                vec3 _e341 = land_lo;
                float _e342 = k_lo;
                bool _e344 = ulf_own(_e341, _e342, ctr_1, S_1, 8.0);
                if (_e344) {
                    float _e348 = land_lo.y;
                    float _e349 = lo_2;
                    float _e352 = slop;
                    local_216 = (abs((_e348 - _e349)) < (3.0 + _e352));
                } else {
                    local_216 = false;
                }
                bool _e357 = local_216;
                if (_e357) {
                    float _e359 = land_lo.y;
                    float _e360 = lo_2;
                    float _e361 = hi_1;
                    return clamp(_e359, _e360, (_e361 + 1.0));
                }
            }
            float _e365 = k_hi;
            if ((_e365 != 0.0)) {
                float _e368 = fall_1;
                float _e369 = hi_1;
                fall_1 = min(_e368, _e369);
                known_1 = true;
            }
        }
    }
    bool _e375 = known_1;
    if (!(_e375)) {
        mat4x4 _e379 = _group_0_binding_4_fs.projection;
        mat4x4 _e382 = _group_0_binding_4_fs.view;
        vec4 cl_1 = ((_e379 * _e382) * vec4((vec3(ctr_1.x, gy_1, ctr_1.y) - ro_1), 1.0));
        if ((cl_1.w > 0.05)) {
            vec2 uv_6 = clamp(vec2((((cl_1.x / cl_1.w) * 0.5) + 0.5), (0.5 - ((cl_1.y / cl_1.w) * 0.5))), vec2(0.002), vec2(0.998));
            float _e414 = depth_at(uv_6);
            bool _e415 = is_sky(_e414);
            if (!(_e415)) {
                vec3 _e417 = world_offset(uv_6, _e414);
                float y_2 = (_e417.y + ro_1.y);
                if ((abs((y_2 - UL_CLOUD_Y)) >= 6.0)) {
                    fall_1 = y_2;
                }
            }
        }
    }
    float _e426 = fall_1;
    return _e426;
}

vec3 ulf_rgb(uint w_13) {
    return (vec3((uvec3(w_13, (w_13 >> 8u), (w_13 >> 16u)) & uvec3(255u))) / vec3(255.0));
}

vec3 ulf_565_(uint c_23) {
    return vec3((float(((c_23 >> 11u) & 31u)) / 31.0), (float(((c_23 >> 5u) & 63u)) / 63.0), (float((c_23 & 31u)) / 31.0));
}

vec3 ulf_tint(uint m_2, bool top_2, uint tints) {
    bool local_217 = false;
    bool local_218 = false;
    uint _e7 = md_at((ULF_MAT + (4u * m_2)));
    uint tint_1 = ((_e7 >> 27u) & 3u);
    if ((tint_1 == 1u)) {
        if (!(top_2)) {
            local_218 = (((_e7 >> 24u) & 7u) != 4u);
        } else {
            local_218 = true;
        }
        bool _e26 = local_218;
        local_217 = _e26;
    } else {
        local_217 = false;
    }
    bool _e28 = local_217;
    if (_e28) {
        if (((tints & 65535u) == 0u)) {
            return vec3(0.569, 0.741, 0.349);
        }
        vec3 _e39 = ulf_565_((tints & 65535u));
        return _e39;
    }
    if ((tint_1 == 2u)) {
        if (((tints >> 16u) == 0u)) {
            return vec3(0.467, 0.671, 0.184);
        }
        vec3 _e52 = ulf_565_((tints >> 16u));
        return _e52;
    }
    return vec3(1.0);
}

vec3 ulf_fixed(uint m_3) {
    if ((m_3 == 34u)) {
        return vec3(0.38, 0.6, 0.38);
    }
    if ((m_3 == 35u)) {
        return vec3(0.502, 0.655, 0.333);
    }
    return vec3(1.0);
}

vec3 ulf_mat(uint m_4, bool top_3, uint tints_1) {
    uint w_14 = 0u;
    bool local_219 = false;
    uint _e7 = md_at((ULF_MAT + (4u * m_4)));
    w_14 = _e7;
    if (!(top_3)) {
        local_219 = (((_e7 >> 24u) & 7u) != 1u);
    } else {
        local_219 = false;
    }
    bool _e19 = local_219;
    if (_e19) {
        uint _e26 = md_at(((ULF_MAT + (4u * m_4)) + 1u));
        w_14 = _e26;
    }
    uint _e27 = w_14;
    vec3 _e28 = ulf_rgb(_e27);
    vec3 _e29 = ulf_tint(m_4, top_3, tints_1);
    return (_e28 * _e29);
}

vec4 ulf_face(uint m_5, bool top_4, uint tints_2, vec2 st_1, float lod) {
    bool local_220 = false;
    vec3 c_24 = vec3(0.0);
    bool local_221 = false;
    vec3 _e5 = ulf_mat(m_5, top_4, tints_2);
    uint _e14 = md_at(((ULF_MAT + (4u * m_5)) + (top_4 ? 2u : 3u)));
    if (!((_e14 == 0u))) {
        local_220 = (lod > 3.5);
    } else {
        local_220 = true;
    }
    bool _e23 = local_220;
    if (_e23) {
        return vec4(_e5, 1.0);
    }
    uint _e26 = bs_levels();
    float lv_1 = clamp(lod, 0.0, float((_e26 - 1u)));
    vec4 _e35 = bs_sample(st_1, int((_e14 >> 2u)), lv_1);
    vec3 _e37 = ulf_tint(m_5, top_4, tints_2);
    vec3 _e39 = ulf_fixed(m_5);
    c_24 = ((_e35.xyz * _e37) * _e39);
    if (((_e14 & 2u) != 0u)) {
        local_221 = (_e35.w < 0.5);
    } else {
        local_221 = false;
    }
    bool _e52 = local_221;
    if (_e52) {
        c_24 = (_e5 * 0.38);
    }
    float k_28 = smoothstep(2.4, 3.5, lod);
    vec3 _e58 = c_24;
    return vec4(mix(_e58, _e5, k_28), k_28);
}

vec3 ulf_strata(vec3 b_6, float dep, uint m_6, uint tints_3, vec2 st_2, float lod_1, float bs_1) {
    uint sm = 12u;
    vec3 mul = vec3(1.0);
    bool top_5 = false;
    bool local_222 = false;
    bool local_223 = false;
    bool local_224 = false;
    bool local_225 = false;
    bool local_226 = false;
    bool local_227 = false;
    bool local_228 = false;
    bool local_229 = false;
    bool local_230 = false;
    bool local_231 = false;
    bool local_232 = false;
    bool local_233 = false;
    vec3 c_25 = vec3(0.0);
    bool local_234 = false;
    bool local_235 = false;
    bool local_236 = false;
    bool local_237 = false;
    float _e7 = fh31_(b_6);
    float _e12 = fh31_((b_6.zxy + vec3(91.0)));
    uint _e17 = md_at((ULF_MAT + (4u * m_6)));
    uint kind_5 = ((_e17 >> 24u) & 7u);
    if ((b_6.y < (-63.5 + ((4.0 * _e12) * _e12)))) {
        sm = 44u;
    } else {
        if ((dep < (bs_1 - 0.5))) {
            sm = m_6;
            if ((kind_5 == 4u)) {
                local_222 = (bs_1 > 1.5);
            } else {
                local_222 = false;
            }
            bool _e47 = local_222;
            if (_e47) {
                top_5 = true;
                mul = vec3(0.92);
            }
        } else {
            float _e52 = fh21_(b_6.xz);
            if ((dep < (3.5 + (1.5 * _e52)))) {
                sm = m_6;
                if (!((kind_5 == 4u))) {
                    local_223 = (m_6 == 2u);
                } else {
                    local_223 = true;
                }
                bool _e66 = local_223;
                if (!(_e66)) {
                    local_224 = (m_6 == 3u);
                } else {
                    local_224 = true;
                }
                bool _e73 = local_224;
                if (!(_e73)) {
                    local_225 = (m_6 == 5u);
                } else {
                    local_225 = true;
                }
                bool _e80 = local_225;
                if (!(_e80)) {
                    local_226 = (m_6 == 10u);
                } else {
                    local_226 = true;
                }
                bool _e87 = local_226;
                if (!(_e87)) {
                    local_227 = (m_6 == 27u);
                } else {
                    local_227 = true;
                }
                bool _e94 = local_227;
                if (!(_e94)) {
                    local_228 = (kind_5 == 3u);
                } else {
                    local_228 = true;
                }
                bool _e101 = local_228;
                if (_e101) {
                    sm = 2u;
                }
            } else {
                float _e111 = fvnoise3_(((b_6 * vec3(0.09, 0.17, 0.09)) + vec3(13.0)));
                float _e117 = fvnoise3_(((b_6 * 0.045) + vec3(57.0)));
                if ((b_6.y < ((8.0 * _e12) - 0.5))) {
                    sm = ((_e111 > 0.7) ? 17u : 18u);
                } else {
                    if (!((m_6 == 21u))) {
                        local_229 = (m_6 == 22u);
                    } else {
                        local_229 = true;
                    }
                    bool _e137 = local_229;
                    if (_e137) {
                        local_230 = (dep < 8.0);
                    } else {
                        local_230 = false;
                    }
                    bool _e143 = local_230;
                    if (_e143) {
                        sm = ((m_6 == 21u) ? 49u : 50u);
                    } else {
                        if ((_e111 > 0.69)) {
                            sm = ((_e117 > 0.62) ? 14u : ((_e117 > 0.5) ? 15u : 16u));
                            if ((_e117 < 0.36)) {
                                sm = ((_e117 < 0.27) ? 2u : 20u);
                            }
                        }
                    }
                }
                if ((bs_1 < 1.5)) {
                    local_231 = (_e7 < 0.035);
                } else {
                    local_231 = false;
                }
                bool _e174 = local_231;
                if (_e174) {
                    mul = ((_e7 < 0.02) ? vec3(0.62) : vec3(1.12, 0.98, 0.84));
                }
                if ((dep > 7.0)) {
                    float _e196 = fvnoise3_(((b_6 * vec3(0.06, 0.11, 0.06)) + vec3(211.0)));
                    local_232 = (_e196 > 0.78);
                } else {
                    local_232 = false;
                }
                bool _e200 = local_232;
                if (_e200) {
                    if ((b_6.y < -54.0)) {
                        local_233 = (bs_1 < 3.0);
                    } else {
                        local_233 = false;
                    }
                    bool _e209 = local_233;
                    if (_e209) {
                        return (vec3(1.0, 0.45, 0.1) * (0.85 + (0.3 * _e7)));
                    }
                    vec3 _e219 = mul;
                    mul = (_e219 * 0.3);
                }
            }
        }
    }
    uint _e222 = sm;
    bool _e223 = top_5;
    vec4 _e224 = ulf_face(_e222, _e223, tints_3, st_2, lod_1);
    vec3 _e226 = mul;
    c_25 = (_e224.xyz * _e226);
    bool _e229 = top_5;
    if (!(_e229)) {
        local_234 = (kind_5 == 4u);
    } else {
        local_234 = false;
    }
    bool _e236 = local_234;
    if (_e236) {
        uint _e239 = sm;
        local_235 = (_e239 == m_6);
    } else {
        local_235 = false;
    }
    bool _e242 = local_235;
    if (_e242) {
        local_236 = (dep < 0.5);
    } else {
        local_236 = false;
    }
    bool _e248 = local_236;
    if (_e248) {
        local_237 = (st_2.y < (0.2 + (0.14 * _e12)));
    } else {
        local_237 = false;
    }
    bool _e258 = local_237;
    if (_e258) {
        vec3 _e259 = c_25;
        vec3 _e261 = ulf_mat(m_6, true, tints_3);
        c_25 = mix(_e259, (_e261 * 0.92), _e224.w);
    }
    vec3 _e266 = c_25;
    uint _e272 = sm;
    uint _e277 = md_at(((ULF_MAT + (4u * _e272)) + 1u));
    return (_e266 * (1.0 + ((((2.0 * _e224.w) * (float((_e277 >> 24u)) / 255.0)) * (_e7 - 0.5)) / sqrt(bs_1))));
}

UlHit ulf_tile(ivec2 cell_1, int lvl_1, float S_2, float s_7, bool rising, uint data, vec3 ro_2, vec3 rd_17, float tmax_1, float pix) {
    float top_6 = 0.0;
    uint tints_4 = 0u;
    vec3 seen_p = vec3(0.0);
    vec2 at_1 = vec2(-1.0);
    float slack = 0.02;
    float phi = 0.0;
    vec3 dl = vec3(0.0);
    bool local_238 = false;
    int face_2 = 1;
    bool local_239 = false;
    float tc_2 = 0.0;
    int part = 0;
    float yg = 0.0;
    float yt = 0.0;
    uint mt = 1u;
    uint mg = 1u;
    uint wood = 0u;
    float crown = 0.0;
    bool trunk = false;
    vec3 lit_2 = vec3(-1.0);
    int cx = 0;
    int cz = 0;
    float tmx = 0.0;
    float tmz = 0.0;
    float yin = 0.0;
    bool found = false;
    int it = 0;
    bool local_240 = false;
    bool local_241 = false;
    bool local_242 = false;
    bool local_243 = false;
    bool local_244 = false;
    bool local_245 = false;
    bool local_246 = false;
    bool local_247 = false;
    float h_4 = 0.0;
    int i_18 = 0;
    float tp = 0.0;
    bool local_248 = false;
    bool local_249 = false;
    bool side_2 = false;
    float rise_1 = -1.0;
    bool local_250 = false;
    bool local_251 = false;
    bool local_252 = false;
    bool local_253 = false;
    bool local_254 = false;
    bool local_255 = false;
    bool local_256 = false;
    bool under = false;
    bool local_257 = false;
    bool local_258 = false;
    bool local_259 = false;
    bool local_260 = false;
    bool local_261 = false;
    bool local_262 = false;
    bool local_263 = false;
    bool local_264 = false;
    bool local_265 = false;
    bool local_266 = false;
    vec3 c_26 = vec3(0.0);
    vec2 st_3 = vec2(0.0);
    float plain = 1.0;
    float vary = 0.15;
    uint m_7 = 0u;
    bool local_267 = false;
    bool local_268 = false;
    bool local_269 = false;
    bool local_270 = false;
    vec3 nrm = vec3(0.0, 1.0, 0.0);
    vec3 spin = vec3(0.0);
    vec3 snrm = vec3(0.0);
    vec3 gd = vec3(0.0);
    float g_far = 0.0;
    bool local_271 = false;
    float e_1 = 0.0;
    UlHit miss_1 = UlHit(vec3(0.0), 1000000000.0, 0.0);
    float _e18 = _group_0_binding_4_fs.resolution.x;
    int zero_1 = int((_e18 < 0.0));
    vec2 lo_10 = (vec2(cell_1) * S_2);
    vec2 ctr_3 = (lo_10 + vec2((0.5 * S_2)));
    vec3 _e28 = ul_mid();
    float gy_2 = _e28.y;
    bool has = (data >= ULF_COLS);
    bool far_7 = (data == 1u);
    top_6 = gy_2;
    if (has) {
        uint _e45 = md_at(data);
        top_6 = (float((_e45 & 511u)) - 64.0);
        uint _e53 = md_at((data + 1u));
        tints_4 = _e53;
    } else {
        if (far_7) {
            float _e54 = ulf_far_top(ctr_3, S_2, ro_2);
            top_6 = _e54;
            float _e55 = top_6;
            if ((_e55 < -100000000.0)) {
                return miss_1;
            }
            float _e58 = top_6;
            slack = (330.0 - _e58);
        }
    }
    float _e61 = top_6;
    float mtop = (far_7 ? gy_2 : _e61);
    float half_ = (0.5 * (mtop - ULF_YLO));
    vec3 pv = vec3(ctr_3.x, (mtop - half_), ctr_3.y);
    uint salt_1 = (uint(lvl_1) * 16u);
    float _e78 = ul_h(cell_1.x, cell_1.y, (salt_1 + 9u));
    float _e83 = ul_h(cell_1.x, cell_1.y, (salt_1 + 10u));
    float _e88 = ul_h(cell_1.x, cell_1.y, (salt_1 + 11u));
    phi = ((_e83 - 0.5) * 2.4);
    if ((_e88 < 0.15)) {
        phi = (_e83 * 6.2832);
    }
    vec2 n0_ = normalize(((ctr_3 - vec2(8.0)) + vec2(0.001, 0.0)));
    float _e107 = phi;
    float _e111 = phi;
    float _e116 = phi;
    float _e120 = phi;
    vec2 nn_1 = vec2(((n0_.x * cos(_e107)) - (n0_.y * sin(_e111))), ((n0_.x * sin(_e116)) + (n0_.y * cos(_e120))));
    vec3 ax_5 = vec3(nn_1.y, 0.0, -(nn_1.x));
    float _e135 = top_6;
    float th_end = min((0.12 + (0.14 * _e78)), (14.0 / max(max(half_, (_e135 - pv.y)), 8.0)));
    float th_3 = ((th_end * (s_7 - (0.7 * (1.0 - exp((-(s_7) / 0.7)))))) / (UL_FALL - (0.7 * (1.0 - exp((-5.6 / 0.7))))));
    float _e161 = ul_drop(s_7);
    float cs_2 = cos(th_3);
    float sn = sin(th_3);
    vec3 o1_ = ((ro_2 + vec3(0.0, _e161, 0.0)) - pv);
    vec3 ol_1 = (((pv + (o1_ * cs_2)) - (cross(ax_5, o1_) * sn)) + ((ax_5 * dot(ax_5, o1_)) * (1.0 - cs_2)));
    dl = (((rd_17 * cs_2) - (cross(ax_5, rd_17) * sn)) + ((ax_5 * dot(ax_5, rd_17)) * (1.0 - cs_2)));
    float _e192 = dl.x;
    float _e194 = dl.x;
    float _e201 = dl.y;
    float _e203 = dl.y;
    float _e210 = dl.z;
    float _e212 = dl.z;
    dl = vec3(((abs(_e194) < 1e-6) ? 1e-6 : _e192), ((abs(_e203) < 1e-6) ? 1e-6 : _e201), ((abs(_e212) < 1e-6) ? 1e-6 : _e210));
    vec3 _e219 = dl;
    vec3 inv_3 = (vec3(1.0) / _e219);
    vec3 t0_5 = ((vec3(lo_10.x, ULF_YLO, lo_10.y) - ol_1) * inv_3);
    float _e231 = top_6;
    float _e232 = slack;
    vec3 t1_2 = ((vec3((lo_10.x + S_2), (_e231 + _e232), (lo_10.y + S_2)) - ol_1) * inv_3);
    vec3 tn_3 = min(t0_5, t1_2);
    vec3 tf_3 = max(t0_5, t1_2);
    float te_2 = max(max(tn_3.x, tn_3.y), tn_3.z);
    float tx = min(min(tf_3.x, tf_3.y), tf_3.z);
    if (!((tx <= max(te_2, 0.0)))) {
        local_238 = (te_2 >= tmax_1);
    } else {
        local_238 = true;
    }
    bool _e259 = local_238;
    if (_e259) {
        return miss_1;
    }
    if ((tn_3.x >= tn_3.y)) {
        local_239 = (tn_3.x >= tn_3.z);
    } else {
        local_239 = false;
    }
    bool _e271 = local_239;
    if (_e271) {
        face_2 = 0;
    } else {
        if ((tn_3.z >= tn_3.y)) {
            face_2 = 2;
        } else {
            float _e278 = dl.y;
            if ((_e278 > 0.0)) {
                face_2 = 3;
            }
        }
    }
    tc_2 = max(te_2, 0.0);
    float _e287 = top_6;
    yg = _e287;
    float _e289 = top_6;
    yt = _e289;
    if (has) {
        vec3 _e304 = dl;
        float _e305 = tc_2;
        vec3 pe = (ol_1 + (_e304 * _e305));
        cx = min(max(int(floor((pe.x - lo_10.x))), 0), 15);
        cz = min(max(int(floor((pe.z - lo_10.y))), 0), 15);
        float _e327 = dl.x;
        int sx_1 = ((_e327 > 0.0) ? 1 : -1);
        float _e334 = dl.z;
        int sz = ((_e334 > 0.0) ? 1 : -1);
        int _e341 = cx;
        float _e343 = dl.x;
        tmx = (((lo_10.x + float((_e341 + ((_e343 > 0.0) ? 1 : 0)))) - ol_1.x) * inv_3.x);
        int _e358 = cz;
        float _e360 = dl.z;
        tmz = (((lo_10.y + float((_e358 + ((_e360 > 0.0) ? 1 : 0)))) - ol_1.z) * inv_3.z);
        yin = pe.y;
        bool loop_init_27 = true;
        while(true) {
            if (!loop_init_27) {
                int _e571 = it;
                it = (_e571 + 1);
            }
            loop_init_27 = false;
            int _e380 = it;
            if ((_e380 < (34 + zero_1))) {
            } else {
                break;
            }
            {
                int _e386 = cz;
                int _e389 = cx;
                uint _e393 = md_at(((data + 2u) + uint(((_e386 * 16) + _e389))));
                yt = (float((_e393 & 511u)) - 64.0);
                float _e399 = yt;
                yg = (_e399 - float(((_e393 >> 9u) & 31u)));
                crown = float(((_e393 >> 26u) & 7u));
                trunk = (((_e393 >> 29u) & 1u) == 1u);
                float _e417 = yg;
                float _e418 = yt;
                float _e419 = crown;
                float _e421 = crown;
                if ((_e421 > 0.0)) {
                    bool _e426 = trunk;
                    local_240 = !(_e426);
                } else {
                    local_240 = false;
                }
                bool _e429 = local_240;
                float yb_5 = (_e429 ? (_e418 - _e419) : _e417);
                float _e431 = tmx;
                float _e432 = tmz;
                float tout = min(min(_e431, _e432), tx);
                float _e437 = dl.y;
                float yout = (ol_1.y + (_e437 * tout));
                float _e440 = yin;
                float _e441 = yg;
                if (!((_e440 <= _e441))) {
                    float _e446 = yt;
                    float _e447 = yg;
                    if ((_e446 > _e447)) {
                        float _e451 = yin;
                        float _e452 = yt;
                        local_242 = (_e451 <= _e452);
                    } else {
                        local_242 = false;
                    }
                    bool _e455 = local_242;
                    if (_e455) {
                        float _e458 = yin;
                        local_243 = (_e458 >= yb_5);
                    } else {
                        local_243 = false;
                    }
                    bool _e461 = local_243;
                    local_241 = _e461;
                } else {
                    local_241 = true;
                }
                bool _e463 = local_241;
                if (_e463) {
                    float _e464 = yin;
                    float _e465 = yg;
                    part = ((_e464 <= _e465) ? 0 : 2);
                    found = true;
                } else {
                    float _e471 = yin;
                    float _e472 = yt;
                    if ((_e471 > _e472)) {
                        float _e474 = yt;
                        if ((yout < _e474)) {
                            float _e476 = yt;
                            tc_2 = ((_e476 - ol_1.y) * inv_3.y);
                            float _e481 = yt;
                            float _e482 = yg;
                            part = ((_e481 <= _e482) ? 1 : 3);
                            face_2 = 1;
                            found = true;
                        }
                    } else {
                        float _e489 = yg;
                        if ((yout <= _e489)) {
                            float _e491 = yg;
                            tc_2 = ((_e491 - ol_1.y) * inv_3.y);
                            part = 1;
                            face_2 = 1;
                            found = true;
                        } else {
                            if ((yout >= yb_5)) {
                                tc_2 = ((yb_5 - ol_1.y) * inv_3.y);
                                part = 4;
                                face_2 = 3;
                                found = true;
                            }
                        }
                    }
                }
                bool _e507 = found;
                if (_e507) {
                    mt = ((_e393 >> 14u) & 63u);
                    mg = ((_e393 >> 20u) & 63u);
                    wood = (_e393 >> 30u);
                    break;
                }
                if ((tout >= tx)) {
                    break;
                }
                float _e519 = tmx;
                float _e520 = tmz;
                if ((_e519 < _e520)) {
                    int _e522 = cx;
                    cx = (_e522 + sx_1);
                    float _e524 = tmx;
                    tc_2 = _e524;
                    float _e525 = tmx;
                    tmx = (_e525 + abs(inv_3.x));
                    face_2 = 0;
                } else {
                    int _e530 = cz;
                    cz = (_e530 + sz);
                    float _e532 = tmz;
                    tc_2 = _e532;
                    float _e533 = tmz;
                    tmz = (_e533 + abs(inv_3.z));
                    face_2 = 2;
                }
                int _e538 = cx;
                if (!((_e538 < 0))) {
                    int _e544 = cx;
                    local_244 = (_e544 > 15);
                } else {
                    local_244 = true;
                }
                bool _e548 = local_244;
                if (!(_e548)) {
                    int _e552 = cz;
                    local_245 = (_e552 < 0);
                } else {
                    local_245 = true;
                }
                bool _e556 = local_245;
                if (!(_e556)) {
                    int _e560 = cz;
                    local_246 = (_e560 > 15);
                } else {
                    local_246 = true;
                }
                bool _e564 = local_246;
                if (_e564) {
                    break;
                }
                float _e567 = dl.y;
                float _e568 = tc_2;
                yin = (ol_1.y + (_e567 * _e568));
            }
        }
        bool _e574 = found;
        if (!(!(_e574))) {
            float _e579 = tc_2;
            local_247 = (_e579 <= 0.0);
        } else {
            local_247 = true;
        }
        bool _e583 = local_247;
        if (_e583) {
            return miss_1;
        }
    } else {
        float _e584 = top_6;
        h_4 = _e584;
        if (far_7) {
            bool loop_init_28 = true;
            while(true) {
                if (!loop_init_28) {
                    int _e655 = i_18;
                    i_18 = (_e655 + 1);
                }
                loop_init_28 = false;
                int _e588 = i_18;
                if ((_e588 < (3 + zero_1))) {
                } else {
                    break;
                }
                {
                    float _e592 = tc_2;
                    tp = _e592;
                    float _e595 = dl.y;
                    if ((_e595 < -0.0001)) {
                        float _e598 = h_4;
                        float _e603 = tc_2;
                        tp = clamp(((_e598 - ol_1.y) * inv_3.y), _e603, tx);
                    }
                    vec3 _e605 = dl;
                    float _e606 = tp;
                    vec3 pp_1 = (ol_1 + (_e605 * _e606));
                    float _e610 = h_4;
                    UlfSeen _e614 = ulf_seen((vec3(pp_1.x, _e610, pp_1.z) - ro_2));
                    vec3 g_9 = (_e614.p + ro_2);
                    if (!((_e614.k < 0.5))) {
                        local_248 = any(greaterThan(abs((g_9.xz - ctr_3)), vec2(((0.5 * S_2) + 1.5))));
                    } else {
                        local_248 = true;
                    }
                    bool _e634 = local_248;
                    if (!(_e634)) {
                        local_249 = (abs((g_9.y - UL_CLOUD_Y)) < 6.0);
                    } else {
                        local_249 = true;
                    }
                    bool _e645 = local_249;
                    if (_e645) {
                        break;
                    }
                    at_1 = _e614.uv;
                    seen_p = g_9;
                    int _e647 = i_18;
                    if ((_e647 < 2)) {
                        float _e651 = top_6;
                        float _e652 = slack;
                        h_4 = min(g_9.y, (_e651 + _e652));
                    }
                }
            }
        }
        vec3 _e658 = dl;
        float _e659 = tc_2;
        vec3 pe_1 = (ol_1 + (_e658 * _e659));
        float _e663 = h_4;
        side_2 = (pe_1.y <= (_e663 + 0.01));
        if (far_7) {
            bool _e672 = side_2;
            local_250 = _e672;
        } else {
            local_250 = false;
        }
        bool _e674 = local_250;
        if (_e674) {
            local_251 = (te_2 > 0.0);
        } else {
            local_251 = false;
        }
        bool _e680 = local_251;
        if (_e680) {
            int _e683 = face_2;
            if (!((_e683 == 0))) {
                int _e689 = face_2;
                local_253 = (_e689 == 2);
            } else {
                local_253 = true;
            }
            bool _e693 = local_253;
            local_252 = _e693;
        } else {
            local_252 = false;
        }
        bool _e695 = local_252;
        if (_e695) {
            UlfSeen _e697 = ulf_seen((pe_1 - ro_2));
            float de_1 = length((pe_1 - ro_2));
            vec3 ge_1 = (_e697.p + ro_2);
            if (!((_e697.k < -0.5))) {
                if ((_e697.k > 0.5)) {
                    if (!((length(_e697.p) >= (de_1 - (1.5 + (0.004 * de_1)))))) {
                        local_256 = (abs((ge_1.y - UL_CLOUD_Y)) < 6.0);
                    } else {
                        local_256 = true;
                    }
                    bool _e731 = local_256;
                    local_255 = _e731;
                } else {
                    local_255 = false;
                }
                bool _e733 = local_255;
                local_254 = _e733;
            } else {
                local_254 = true;
            }
            bool _e735 = local_254;
            if (_e735) {
                side_2 = false;
                float _e737 = top_6;
                under = (_e737 < (pe_1.y - 0.02));
                float _e743 = top_6;
                h_4 = min(_e743, (pe_1.y - 0.02));
                bool _e750 = ulf_own(ge_1, _e697.k, ctr_3, S_2, 1.5);
                if (_e750) {
                    h_4 = min(ge_1.y, (pe_1.y - 0.02));
                    at_1 = _e697.uv;
                    seen_p = ge_1;
                    under = true;
                    if ((ge_1.y > (pe_1.y - 0.02))) {
                        vec3 _e764 = dl;
                        rise_1 = dot((ge_1 - ol_1), _e764);
                    }
                }
                float _e767 = dl.y;
                if ((_e767 < -0.0001)) {
                    float _e772 = rise_1;
                    local_257 = (_e772 < 0.0);
                } else {
                    local_257 = false;
                }
                bool _e776 = local_257;
                if (_e776) {
                    vec3 _e777 = dl;
                    float _e778 = h_4;
                    float _e783 = tc_2;
                    vec3 pp_2 = (ol_1 + (_e777 * clamp(((_e778 - ol_1.y) * inv_3.y), _e783, tx)));
                    float _e788 = h_4;
                    UlfSeen _e792 = ulf_seen((vec3(pp_2.x, _e788, pp_2.z) - ro_2));
                    vec3 g_10 = (_e792.p + ro_2);
                    bool _e797 = ulf_own(g_10, _e792.k, ctr_3, S_2, 1.5);
                    if (_e797) {
                        at_1 = _e792.uv;
                        seen_p = g_10;
                        h_4 = min(g_10.y, (pe_1.y - 0.02));
                        under = true;
                    }
                }
                bool _e805 = under;
                if (!(_e805)) {
                    return miss_1;
                }
            }
        }
        float _e807 = h_4;
        yg = _e807;
        float _e808 = h_4;
        yt = _e808;
        if (far_7) {
            bool _e811 = side_2;
            local_258 = _e811;
        } else {
            local_258 = false;
        }
        bool _e813 = local_258;
        if (_e813) {
            int _e816 = face_2;
            local_259 = (_e816 == 1);
        } else {
            local_259 = false;
        }
        bool _e820 = local_259;
        if (_e820) {
            float _e824 = at_1.x;
            local_260 = (_e824 >= 0.0);
        } else {
            local_260 = false;
        }
        bool lid = local_260;
        bool _e829 = side_2;
        if (_e829) {
            local_261 = !(lid);
        } else {
            local_261 = false;
        }
        bool _e834 = local_261;
        if (_e834) {
            if ((te_2 <= 0.0)) {
                return miss_1;
            }
            part = 0;
        } else {
            if (!(lid)) {
                float _e841 = rise_1;
                float _e842 = tc_2;
                if ((_e841 > _e842)) {
                    float _e846 = rise_1;
                    local_263 = (_e846 <= tx);
                } else {
                    local_263 = false;
                }
                bool _e849 = local_263;
                local_262 = _e849;
            } else {
                local_262 = true;
            }
            bool _e851 = local_262;
            if (!(_e851)) {
                float _e856 = dl.y;
                if ((_e856 < -0.0001)) {
                    float _e861 = h_4;
                    local_265 = (((_e861 - ol_1.y) * inv_3.y) <= tx);
                } else {
                    local_265 = false;
                }
                bool _e868 = local_265;
                local_264 = _e868;
            } else {
                local_264 = true;
            }
            bool _e870 = local_264;
            if (_e870) {
                if (lid) {
                    if ((te_2 <= 0.0)) {
                        return miss_1;
                    }
                } else {
                    float _e873 = rise_1;
                    float _e874 = tc_2;
                    if ((_e873 > _e874)) {
                        float _e878 = rise_1;
                        local_266 = (_e878 <= tx);
                    } else {
                        local_266 = false;
                    }
                    bool _e881 = local_266;
                    if (_e881) {
                        float _e882 = rise_1;
                        tc_2 = _e882;
                    } else {
                        float _e883 = h_4;
                        tc_2 = ((_e883 - ol_1.y) * inv_3.y);
                    }
                }
                part = 1;
                face_2 = 1;
                float _e891 = at_1.x;
                if ((_e891 >= 0.0)) {
                    vec2 _e896 = at_1;
                    vec4 _e898 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e896)), 0.0);
                    lit_2 = _e898.xyz;
                }
            } else {
                return miss_1;
            }
        }
    }
    float _e900 = tc_2;
    if ((_e900 >= tmax_1)) {
        return miss_1;
    }
    vec3 _e902 = dl;
    float _e903 = tc_2;
    vec3 p_28 = (ol_1 + (_e902 * _e903));
    float dist_3 = tc_2;
    vec3 _e907 = dl;
    vec3 pin = (p_28 + (_e907 * (0.02 + (dist_3 * 0.0004))));
    float bs_2 = exp2(clamp(ceil(log2(max(((pix * dist_3) * 1.6), 1.0))), 0.0, 6.0));
    vec3 b_12 = (floor((pin / vec3(bs_2))) * bs_2);
    float _e932 = fh31_((b_12 + vec3(7.0)));
    uint _e937 = md_at(17u);
    st_3 = fract(pin.xz);
    int _e941 = face_2;
    if ((_e941 == 0)) {
        st_3 = vec2(fract(pin.z), (1.0 - fract(pin.y)));
    } else {
        int _e951 = face_2;
        if ((_e951 == 2)) {
            st_3 = vec2(fract(pin.x), (1.0 - fract(pin.y)));
        }
    }
    float lod_4 = log2(max(((16.0 * pix) * dist_3), 0.001));
    float _e972 = lit_2.x;
    if ((_e972 >= 0.0)) {
        vec3 _e975 = lit_2;
        c_26 = _e975;
        plain = 0.0;
    } else {
        int _e977 = part;
        if ((_e977 == 0)) {
            float _e980 = yg;
            uint _e985 = mg;
            uint _e986 = tints_4;
            vec2 _e987 = st_3;
            vec3 _e988 = ulf_strata(b_12, ((_e980 - 1.0) - b_12.y), _e985, _e986, _e987, lod_4, bs_2);
            c_26 = _e988;
            vary = 0.0;
        } else {
            if (!(has)) {
                vec3 _e995 = ulf_rgb(_e937);
                c_26 = (((_e937 >> 24u) != 0u) ? _e995 : vec3(0.33, 0.43, 0.2));
            } else {
                uint _e1001 = mt;
                uint _e1002 = mg;
                int _e1003 = part;
                m_7 = ((_e1003 == 1) ? _e1002 : _e1001);
                int _e1008 = part;
                if (!((_e1008 == 2))) {
                    int _e1014 = part;
                    local_267 = (_e1014 == 4);
                } else {
                    local_267 = true;
                }
                bool _e1018 = local_267;
                if (_e1018) {
                    bool _e1021 = trunk;
                    local_268 = _e1021;
                } else {
                    local_268 = false;
                }
                bool _e1023 = local_268;
                if (_e1023) {
                    float _e1027 = yt;
                    float _e1028 = crown;
                    local_269 = (p_28.y < (_e1027 - _e1028));
                } else {
                    local_269 = false;
                }
                bool _e1032 = local_269;
                if (_e1032) {
                    uint _e1035 = wood;
                    uint _e1040 = wood;
                    uint _e1045 = wood;
                    m_7 = ((_e1045 == 0u) ? 28u : ((_e1040 == 1u) ? 29u : ((_e1035 == 2u) ? 30u : 32u)));
                }
                uint _e1049 = m_7;
                int _e1050 = part;
                if (!((_e1050 == 1))) {
                    int _e1056 = part;
                    local_270 = (_e1056 == 3);
                } else {
                    local_270 = true;
                }
                bool _e1060 = local_270;
                uint _e1061 = tints_4;
                vec2 _e1062 = st_3;
                vec4 _e1063 = ulf_face(_e1049, _e1060, _e1061, _e1062, lod_4);
                c_26 = _e1063.xyz;
                plain = _e1063.w;
                uint _e1068 = m_7;
                uint _e1073 = md_at(((ULF_MAT + (4u * _e1068)) + 1u));
                vary = (float((_e1073 >> 24u)) / 255.0);
            }
        }
    }
    vec3 _e1079 = c_26;
    float _e1080 = vary;
    float _e1083 = plain;
    c_26 = (_e1079 * (1.0 + ((((2.0 * _e1080) * _e1083) * (_e932 - 0.5)) / sqrt(bs_2))));
    float _e1099 = plain;
    float grain = (clamp((1.6 - ((pix * dist_3) * 20.0)), 0.0, 1.0) * _e1099);
    if ((grain > 0.0)) {
        vec3 _e1103 = c_26;
        float _e1109 = fh31_(floor((pin * 16.0)));
        c_26 = (_e1103 * (1.0 + ((0.13 * grain) * (_e1109 - 0.5))));
    }
    float _e1122 = lit_2.x;
    if ((_e1122 < 0.0)) {
        int _e1125 = face_2;
        int _e1131 = face_2;
        int _e1136 = face_2;
        float shade_2 = ((_e1136 == 1) ? 1.0 : ((_e1131 == 0) ? 0.6 : ((_e1125 == 2) ? 0.8 : 0.5)));
        float _e1144 = _group_0_binding_4_fs.sun.y;
        float day_2 = smoothstep(-0.12, 0.2, _e1144);
        vec3 _e1148 = c_26;
        c_26 = ((_e1148 * shade_2) * mix(vec3(0.2, 0.21, 0.34), vec3(1.0), day_2));
    }
    int _e1158 = face_2;
    if ((_e1158 == 0)) {
        nrm = vec3(1.0, 0.0, 0.0);
    } else {
        int _e1165 = face_2;
        if ((_e1165 == 2)) {
            nrm = vec3(0.0, 0.0, 1.0);
        }
    }
    float k_29 = (1.0 - smoothstep(0.0, (rising ? 1.1 : ULF_SKIN), s_7));
    if ((k_29 > 0.0)) {
        float mc = (0.5 * exp2(ceil(log2(max((dist_3 / 56.0), 1.0)))));
        spin = pin;
        vec3 _e1191 = nrm;
        snrm = _e1191;
        float _e1194 = lit_2.x;
        if ((_e1194 >= 0.0)) {
            vec2 _e1197 = at_1;
            vec4 _e1200 = _group_0_binding_4_fs.resolution;
            vec4 _e1209 = _group_0_binding_4_fs.resolution;
            vec2 mid_uv = ((floor((_e1197 * _e1200.xy)) + vec2(0.5)) * _e1209.zw);
            float _e1212 = depth_at(mid_uv);
            vec3 _e1213 = seen_p;
            gd = (_e1213 - ro_2);
            bool _e1216 = is_sky(_e1212);
            if (!(_e1216)) {
                vec3 _e1218 = world_offset(mid_uv, _e1212);
                gd = _e1218;
            }
            vec3 _e1219 = gd;
            g_far = length(_e1219);
            float _e1222 = g_far;
            float _e1223 = ul_hole(mid_uv, _e1212, _e1222);
            if ((_e1223 < 1.0)) {
                vec3 _e1229 = gd;
                local_271 = all(lessThanEqual(abs(((ro_2.xz + (_e1229.xz * _e1223)) - ctr_3)), vec2(((0.5 * S_2) + 1.5))));
            } else {
                local_271 = false;
            }
            bool _e1243 = local_271;
            if (_e1243) {
                vec3 _e1244 = gd;
                gd = (_e1244 * _e1223);
                float _e1246 = g_far;
                g_far = (_e1246 * _e1223);
            }
            vec3 _e1248 = gd;
            vec3 _e1250 = gd;
            float _e1251 = g_far;
            float _e1256 = g_far;
            spin = ((ro_2 + _e1248) + ((_e1250 / vec3(max(_e1251, 0.001))) * (0.02 + (_e1256 * 0.0004))));
            vec3 _e1263 = gd;
            float _e1265 = g_far;
            vec3 _e1266 = nrm;
            vec3 _e1267 = ul_face_of((ro_2 + _e1263), _e1265, _e1266);
            snrm = _e1267;
        }
        vec3 _e1268 = spin;
        float _e1279 = fh31_((floor((_e1268 / vec3(max((2.0 * mc), 1.0)))) + vec3(3.0)));
        if ((_e1279 < (k_29 * 1.001))) {
            vec3 _e1283 = spin;
            vec3 _e1284 = snrm;
            vec3 _e1285 = ul_missing(_e1283, _e1284, mc);
            vec3 _e1286 = c_26;
            float _e1287 = luminance(_e1286);
            c_26 = (_e1285 * clamp((_e1287 * 2.2), 0.45, 1.25));
        }
        vec2 f_20 = (fract((pin.xz / vec2(16.0))) * 16.0);
        e_1 = min(min(f_20.x, (16.0 - f_20.x)), min(f_20.y, (16.0 - f_20.y)));
        int _e1313 = face_2;
        if ((_e1313 == 0)) {
            e_1 = min(f_20.y, (16.0 - f_20.y));
        } else {
            int _e1321 = face_2;
            if ((_e1321 == 2)) {
                e_1 = min(f_20.x, (16.0 - f_20.x));
            }
        }
        float _e1329 = e_1;
        if ((_e1329 < max(0.1, (dist_3 * 0.0022)))) {
            vec3 _e1335 = c_26;
            c_26 = mix(_e1335, vec3(1.0, 0.92, 0.2), (0.9 * k_29));
        }
    }
    float _e1343 = top_6;
    float e_10 = (_e161 * (1.0 + (0.3 * clamp(((_e1343 - p_28.y) / 128.0), 0.0, 1.0))));
    vec3 _e1354 = c_26;
    c_26 = ((_e1354 * mix(1.0, 0.82, smoothstep(1.0, 14.0, _e161))) * mix(1.0, 0.36, smoothstep(10.0, 185.0, e_10)));
    vec3 _e1369 = c_26;
    float _e1370 = tc_2;
    return UlHit(_e1369, _e1370, (1.0 - smoothstep(125.0, 208.0, e_10)));
}

UlHit ulf_fall(vec3 rd_18, float tmax_2, float seen_1, float t_21) {
    UlHit hit_3 = UlHit(vec3(0.0), 1000000000.0, 0.0);
    bool local_272 = false;
    bool local_273 = false;
    float ya = 0.0;
    float yb = 0.0;
    bool local_274 = false;
    float rdm = 0.0;
    vec3 col_2 = vec3(0.0);
    float trans_1 = 1.0;
    int li = 0;
    float ta_1 = 0.0;
    float tb = 0.0;
    float h0_ = 0.0;
    float h1_ = 0.0;
    bool local_275 = false;
    bool local_276 = false;
    bool local_277 = false;
    int q_11 = 0;
    bool local_278 = false;
    bool local_279 = false;
    bool local_280 = false;
    int r_10 = 0;
    bool local_281 = false;
    uint o_8 = 0u;
    bool local_282 = false;
    float s_8 = 0.0;
    bool local_283 = false;
    bool rising_1 = false;
    bool local_284 = false;
    float left_2 = 0.0;
    bool local_285 = false;
    bool local_286 = false;
    bool local_287 = false;
    bool local_288 = false;
    bool local_289 = false;
    bool local_290 = false;
    uint data_1 = 0u;
    bool local_291 = false;
    bool _e10 = ulf_ready();
    if (!(!(_e10))) {
        local_272 = (t_21 < 3.2);
    } else {
        local_272 = true;
    }
    bool _e18 = local_272;
    if (!(_e18)) {
        local_273 = (t_21 > 37.25);
    } else {
        local_273 = true;
    }
    bool _e25 = local_273;
    if (_e25) {
        UlHit _e26 = hit_3;
        return _e26;
    }
    float _e30 = _group_0_binding_4_fs.resolution.x;
    int zero_2 = int((_e30 < 0.0));
    ivec2 _e34 = ul_cc();
    vec3 _e35 = ul_lcam();
    uint _e37 = md_at(2u);
    bool real_back_1 = (_e37 == 0u);
    float _e44 = _group_0_binding_4_fs.projection[1][1];
    float _e48 = _group_0_binding_4_fs.resolution.y;
    float pix_2 = (2.0 / (_e44 * _e48));
    float _e54 = ul_drop(UL_FALL);
    float ylo = ((ULF_YLO - _e54) - 24.0);
    yb = tmax_2;
    if ((abs(rd_18.y) > 1e-5)) {
        float a_26 = ((ylo - _e35.y) / rd_18.y);
        float b_13 = ((330.0 - _e35.y) / rd_18.y);
        ya = max(min(a_26, b_13), 0.0);
        yb = min(max(a_26, b_13), tmax_2);
    } else {
        if (!((_e35.y < ylo))) {
            local_274 = (_e35.y > 330.0);
        } else {
            local_274 = true;
        }
        bool _e87 = local_274;
        if (_e87) {
            UlHit _e88 = hit_3;
            return _e88;
        }
    }
    float _e89 = ya;
    float _e90 = yb;
    if ((_e89 >= _e90)) {
        UlHit _e92 = hit_3;
        return _e92;
    }
    vec2 p0_5 = (_e35.xz - vec2(8.0));
    float aa = dot(rd_18.xz, rd_18.xz);
    float bb_1 = dot(p0_5, rd_18.xz);
    float c0_1 = dot(p0_5, p0_5);
    bool mx = (abs(rd_18.x) >= abs(rd_18.z));
    float rom = (mx ? _e35.x : _e35.z);
    float ron = (mx ? _e35.z : _e35.x);
    float rdn = (mx ? rd_18.z : rd_18.x);
    rdm = (mx ? rd_18.x : rd_18.z);
    float _e121 = rdm;
    if ((abs(_e121) < 1e-5)) {
        float _e125 = rdm;
        rdm = ((_e125 >= 0.0) ? 1e-5 : -1e-5);
    }
    float _e131 = rdm;
    float sg = ((_e131 > 0.0) ? 1.0 : -1.0);
    vec2 ixz = (vec2(1.0) / vec2(((abs(rd_18.x) < 1e-6) ? 1e-6 : rd_18.x), ((abs(rd_18.z) < 1e-6) ? 1e-6 : rd_18.z)));
    bool inside = (c0_1 < 230400.0);
    bool loop_init_29 = true;
    while(true) {
        if (!loop_init_29) {
            int _e689 = li;
            li = (_e689 + 1);
        }
        loop_init_29 = false;
        int _e164 = li;
        if ((_e164 < (4 + zero_2))) {
        } else {
            break;
        }
        {
            int _e168 = li;
            int _e171 = li;
            int lvl_2 = (inside ? _e171 : (3 - _e168));
            vec2 _e173 = ulf_band(lvl_2, t_21, real_back_1);
            if ((_e173.y < _e173.x)) {
                continue;
            }
            float S_3 = (16.0 * float((1 << uint(lvl_2))));
            float pad_1 = ((0.71 * S_3) + ULF_REACH);
            float rhi = ((_e173.y * 16.0) + pad_1);
            float rlo = max(((_e173.x * 16.0) - pad_1), 0.0);
            float _e197 = ya;
            ta_1 = _e197;
            float _e199 = yb;
            tb = _e199;
            h0_ = 1.0;
            h1_ = 0.0;
            if ((aa > 1e-8)) {
                float disc_1 = ((bb_1 * bb_1) - (aa * (c0_1 - (rhi * rhi))));
                if ((disc_1 <= 0.0)) {
                    continue;
                }
                float sq_3 = sqrt(disc_1);
                float _e215 = ta_1;
                ta_1 = max(_e215, ((-(bb_1) - sq_3) / aa));
                float _e220 = tb;
                tb = min(_e220, ((-(bb_1) + sq_3) / aa));
                float dh = ((bb_1 * bb_1) - (aa * (c0_1 - (rlo * rlo))));
                if ((dh > 0.0)) {
                    h0_ = ((-(bb_1) - sqrt(dh)) / aa);
                    h1_ = ((-(bb_1) + sqrt(dh)) / aa);
                }
            } else {
                if (!((c0_1 > (rhi * rhi)))) {
                    local_275 = (c0_1 < (rlo * rlo));
                } else {
                    local_275 = true;
                }
                bool _e248 = local_275;
                if (_e248) {
                    continue;
                }
            }
            float _e249 = ta_1;
            float _e250 = tb;
            if (!((_e249 >= _e250))) {
                float _e255 = trans_1;
                if ((_e255 < 0.02)) {
                    float _e260 = ta_1;
                    float _e262 = hit_3.d;
                    local_277 = (_e260 >= _e262);
                } else {
                    local_277 = false;
                }
                bool _e265 = local_277;
                local_276 = _e265;
            } else {
                local_276 = true;
            }
            bool _e267 = local_276;
            if (_e267) {
                continue;
            }
            float _e268 = rdm;
            float _e269 = ta_1;
            int ka = int(floor((((rom + (_e268 * _e269)) - (sg * ULF_REACH)) / S_3)));
            float _e278 = rdm;
            float _e279 = tb;
            int kb = int(floor((((rom + (_e278 * _e279)) + (sg * ULF_REACH)) / S_3)));
            int n_15 = min((abs((kb - ka)) + 1), (48 + zero_2));
            q_11 = 0;
            bool loop_init_30 = true;
            while(true) {
                if (!loop_init_30) {
                    int _e686 = q_11;
                    q_11 = (_e686 + 1);
                }
                loop_init_30 = false;
                int _e297 = q_11;
                if ((_e297 < n_15)) {
                } else {
                    break;
                }
                {
                    int _e299 = q_11;
                    int k_30 = (ka + (_e299 * int(sg)));
                    float _e308 = rdm;
                    float e0_1 = ((((float(k_30) * S_3) - ULF_REACH) - rom) / _e308);
                    float _e317 = rdm;
                    float e1_2 = ((((float((k_30 + 1)) * S_3) + ULF_REACH) - rom) / _e317);
                    float _e320 = ta_1;
                    float s0_4 = max(min(e0_1, e1_2), _e320);
                    float _e323 = tb;
                    float s1_2 = min(max(e0_1, e1_2), _e323);
                    float _e325 = trans_1;
                    if ((_e325 < 0.02)) {
                        float _e331 = hit_3.d;
                        local_278 = (s0_4 >= _e331);
                    } else {
                        local_278 = false;
                    }
                    bool _e334 = local_278;
                    if (_e334) {
                        break;
                    }
                    if (!((s0_4 >= s1_2))) {
                        float _e339 = h0_;
                        if ((s0_4 > _e339)) {
                            float _e343 = h1_;
                            local_280 = (s1_2 < _e343);
                        } else {
                            local_280 = false;
                        }
                        bool _e346 = local_280;
                        local_279 = _e346;
                    } else {
                        local_279 = true;
                    }
                    bool _e348 = local_279;
                    if (_e348) {
                        continue;
                    }
                    float n0_1 = (ron + (rdn * s0_4));
                    float n1_1 = (ron + (rdn * s1_2));
                    int ja = int(floor(((min(n0_1, n1_1) - ULF_REACH) / S_3)));
                    int jb = int(floor(((max(n0_1, n1_1) + ULF_REACH) / S_3)));
                    int m_17 = min(((jb - ja) + 1), (7 + zero_2));
                    r_10 = 0;
                    bool loop_init_31 = true;
                    while(true) {
                        if (!loop_init_31) {
                            int _e683 = r_10;
                            r_10 = (_e683 + 1);
                        }
                        loop_init_31 = false;
                        int _e373 = r_10;
                        if ((_e373 < m_17)) {
                        } else {
                            break;
                        }
                        {
                            int _e375 = r_10;
                            int _e377 = r_10;
                            int j_8 = ((rdn >= 0.0) ? (ja + _e377) : (jb - _e375));
                            ivec2 cell_5 = (mx ? ivec2(k_30, j_8) : ivec2(j_8, k_30));
                            float dc_1 = (length((((vec2(cell_5) + vec2(0.5)) * S_3) - vec2(8.0))) / 16.0);
                            if (!((dc_1 < _e173.x))) {
                                local_281 = (dc_1 > _e173.y);
                            } else {
                                local_281 = true;
                            }
                            bool _e404 = local_281;
                            if (_e404) {
                                continue;
                            }
                            o_8 = 0u;
                            if ((lvl_2 == 0)) {
                                if ((max(abs(cell_5.x), abs(cell_5.y)) > ULF_R0_)) {
                                    continue;
                                }
                                o_8 = (ULF_D0_ + (uint(((((cell_5.y + ULF_R0_) * 33) + cell_5.x) + ULF_R0_)) * 3u));
                            } else {
                                if (!((min(cell_5.x, cell_5.y) < -16))) {
                                    local_282 = (max(cell_5.x, cell_5.y) >= ULF_QN);
                                } else {
                                    local_282 = true;
                                }
                                bool _e444 = local_282;
                                if (_e444) {
                                    continue;
                                }
                                o_8 = ((ULF_DN + (uint((lvl_2 - 1)) * 2048u)) + (uint((((((cell_5.y + ULF_QN) * 2) * ULF_QN) + cell_5.x) + ULF_QN)) * 2u));
                            }
                            uint _e467 = o_8;
                            uint _e468 = md_at(_e467);
                            if ((_e468 == 4294967295u)) {
                                continue;
                            }
                            s_8 = (t_21 - uintBitsToFloat(_e468));
                            float _e474 = s_8;
                            if ((_e474 < 0.0)) {
                                float _e479 = s_8;
                                local_283 = (_e479 > -0.002);
                            } else {
                                local_283 = false;
                            }
                            bool _e483 = local_283;
                            if (_e483) {
                                s_8 = 0.0;
                            }
                            rising_1 = false;
                            float _e487 = s_8;
                            if (!((_e487 < 0.0))) {
                                float _e493 = s_8;
                                local_284 = (_e493 >= UL_FALL);
                            } else {
                                local_284 = true;
                            }
                            bool _e497 = local_284;
                            if (_e497) {
                                uint _e498 = o_8;
                                uint _e501 = md_at((_e498 + 1u));
                                left_2 = (uintBitsToFloat(_e501) - t_21);
                                float _e505 = left_2;
                                if ((_e505 <= 0.0)) {
                                    float _e510 = left_2;
                                    local_285 = (_e510 > -0.002);
                                } else {
                                    local_285 = false;
                                }
                                bool _e514 = local_285;
                                if (_e514) {
                                    left_2 = 1e-6;
                                }
                                float _e516 = left_2;
                                if (!((_e516 <= 0.0))) {
                                    float _e522 = left_2;
                                    local_286 = (_e522 >= ULF_RISE);
                                } else {
                                    local_286 = true;
                                }
                                bool _e526 = local_286;
                                if (_e526) {
                                    continue;
                                }
                                float _e527 = left_2;
                                s_8 = (_e527 * 5.6);
                                rising_1 = true;
                            }
                            float _e532 = s_8;
                            float rs_4 = (1.5 + ((14.0 * _e532) / UL_FALL));
                            vec2 a0_2 = ((((vec2(cell_5) * S_3) - vec2(rs_4)) - _e35.xz) * ixz);
                            vec2 a1_ = (((((vec2(cell_5) * S_3) + vec2(S_3)) + vec2(rs_4)) - _e35.xz) * ixz);
                            float _e561 = ta_1;
                            float en = max(max(min(a0_2.x, a1_.x), min(a0_2.y, a1_.y)), _e561);
                            float _e570 = tb;
                            float ex_2 = min(min(max(a0_2.x, a1_.x), max(a0_2.y, a1_.y)), _e570);
                            float _e572 = s_8;
                            float _e573 = ul_drop(_e572);
                            if (!((en >= ex_2))) {
                                float _e578 = trans_1;
                                if ((_e578 < 0.02)) {
                                    float _e584 = hit_3.d;
                                    local_288 = (en >= _e584);
                                } else {
                                    local_288 = false;
                                }
                                bool _e587 = local_288;
                                local_287 = _e587;
                            } else {
                                local_287 = true;
                            }
                            bool _e589 = local_287;
                            if (!(_e589)) {
                                local_289 = (max((_e35.y + (rd_18.y * en)), (_e35.y + (rd_18.y * ex_2))) < ((ULF_YLO - _e573) - rs_4));
                            } else {
                                local_289 = true;
                            }
                            bool _e607 = local_289;
                            if (!(_e607)) {
                                local_290 = (min((_e35.y + (rd_18.y * en)), (_e35.y + (rd_18.y * ex_2))) > (330.0 - _e573));
                            } else {
                                local_290 = true;
                            }
                            bool _e623 = local_290;
                            if (_e623) {
                                continue;
                            }
                            data_1 = 1u;
                            if ((lvl_2 == 0)) {
                                uint _e628 = o_8;
                                uint _e631 = md_at((_e628 + 2u));
                                data_1 = _e631;
                            }
                            uint _e632 = data_1;
                            if ((_e632 == 1u)) {
                                local_291 = (seen_1 > (ex_2 + 2.0));
                            } else {
                                local_291 = false;
                            }
                            bool _e641 = local_291;
                            if (_e641) {
                                continue;
                            }
                            float _e642 = s_8;
                            bool _e643 = rising_1;
                            uint _e644 = data_1;
                            float _e646 = hit_3.d;
                            float _e648 = trans_1;
                            UlHit _e652 = ulf_tile(cell_5, lvl_2, S_3, _e642, _e643, _e644, _e35, rd_18, ((_e648 < 0.02) ? min(tmax_2, _e646) : tmax_2), pix_2);
                            if ((_e652.a > 0.0)) {
                                float _e658 = hit_3.d;
                                if ((_e652.d < _e658)) {
                                    vec3 _e663 = col_2;
                                    col_2 = ((_e652.col * _e652.a) + (_e663 * (1.0 - _e652.a)));
                                    hit_3.d = _e652.d;
                                } else {
                                    vec3 _e671 = col_2;
                                    float _e672 = trans_1;
                                    col_2 = (_e671 + ((_e672 * _e652.a) * _e652.col));
                                }
                                float _e678 = trans_1;
                                trans_1 = (_e678 * (1.0 - _e652.a));
                            }
                        }
                    }
                }
            }
        }
    }
    float _e693 = trans_1;
    hit_3.a = (1.0 - _e693);
    vec3 _e697 = col_2;
    float _e699 = hit_3.a;
    hit_3.col = (_e697 / vec3(max(_e699, 0.0001)));
    UlHit _e704 = hit_3;
    return _e704;
}

float ul_cov(float e_2, float hw, float fw) {
    return clamp((((hw - e_2) / fw) + 0.5), 0.0, 1.0);
}

float ul_fin_wall(vec3 lcam, vec2 aim, vec3 dir_1, float reach_3, float pa_4, float t_22) {
    bool local_292 = false;
    float a_14 = 0.0;
    bool local_293 = false;
    bool local_294 = false;
    bool local_295 = false;
    int k_19 = 0;
    bool local_296 = false;
    bool local_297 = false;
    float te_3 = (t_22 - UL_FIN_SEAT);
    if (!((t_22 < 36.8))) {
        local_292 = (te_3 > 0.7);
    } else {
        local_292 = true;
    }
    bool _e16 = local_292;
    if (_e16) {
        return 0.0;
    }
    float _e18 = ul_fin_r(t_22);
    float _e19 = block_y();
    float gy_3 = (_e19 + 1.0);
    vec2 o_14 = (lcam.xz - aim);
    float m2_2 = max(dot(dir_1.xz, dir_1.xz), 1e-6);
    float b_14 = dot(o_14, dir_1.xz);
    float s0_5 = (-(b_14) / m2_2);
    float e2_1 = max((dot(o_14, o_14) - ((b_14 * b_14) / m2_2)), 0.0);
    float fw0_ = (max(s0_5, 1.0) * pa_4);
    float rw = max(_e18, max(0.3, (1.1 * fw0_)));
    float disc_2 = ((rw * rw) - e2_1);
    float gather = (clamp((0.1 * pow((150.0 / max(_e18, 1.0)), 0.6)), 0.1, 0.55) * smoothstep(36.8, 37.149998, t_22));
    if ((_e18 < 60.0)) {
        local_293 = (s0_5 > 0.0);
    } else {
        local_293 = false;
    }
    bool _e73 = local_293;
    if (_e73) {
        local_294 = (s0_5 < reach_3);
    } else {
        local_294 = false;
    }
    bool _e78 = local_294;
    if (_e78) {
        float y_3 = (((lcam.y + (dir_1.y * s0_5)) - gy_3) / UL_SKY_H);
        if ((y_3 > -0.05)) {
            local_295 = (y_3 < 1.0);
        } else {
            local_295 = false;
        }
        bool _e93 = local_295;
        if (_e93) {
            float wide = ((3.5 + (0.02 * s0_5)) + (0.5 * _e18));
            float k_31 = ((1.0 - smoothstep(12.0, 60.0, _e18)) * (1.0 - smoothstep(0.1, 0.55, (te_3 - (0.25 * clamp(y_3, 0.0, 1.0))))));
            a_14 = (((((0.45 + (0.25 * exp((-(abs(te_3)) / 0.15)))) * k_31) * exp((-(sqrt(e2_1)) / wide))) * smoothstep(-0.05, 0.02, y_3)) * (1.0 - smoothstep(0.75, 1.0, y_3)));
        }
    }
    if ((disc_2 <= 0.0)) {
        float _e143 = a_14;
        return _e143;
    }
    float h_9 = sqrt((disc_2 / m2_2));
    bool loop_init_32 = true;
    while(true) {
        if (!loop_init_32) {
            int _e299 = k_19;
            k_19 = (_e299 + 1);
        }
        loop_init_32 = false;
        int _e148 = k_19;
        if ((_e148 < 2)) {
        } else {
            break;
        }
        {
            int _e152 = k_19;
            float s_24 = (s0_5 + ((_e152 == 0) ? -(h_9) : h_9));
            if (!((s_24 <= 0.05))) {
                local_296 = (s_24 >= reach_3);
            } else {
                local_296 = true;
            }
            bool _e164 = local_296;
            if (_e164) {
                continue;
            }
            vec3 p_29 = (lcam + (dir_1 * s_24));
            float up_5 = ((p_29.y - gy_3) / UL_SKY_H);
            float under_2 = (1.0 - smoothstep(0.0, 56.0, (gy_3 - p_29.y)));
            if (!((up_5 > 1.0))) {
                local_297 = (under_2 <= 0.0);
            } else {
                local_297 = true;
            }
            bool _e186 = local_297;
            if (_e186) {
                continue;
            }
            float post = (1.0 - smoothstep(0.0, 0.3, ((te_3 - 0.1) - (0.25 * clamp(up_5, 0.0, 1.0)))));
            float fw_2 = (s_24 * pa_4);
            vec2 n_16 = ((o_14 + (dir_1.xz * s_24)) / vec2(rw));
            float limb = (1.0 / max(abs(dot(dir_1.xz, n_16)), 0.3));
            float fwl = (fw_2 * limb);
            float gx = (abs((p_29.x - (16.0 * roundEven((p_29.x / 16.0))))) / max(abs(n_16.y), 0.05));
            float gz = (abs((p_29.z - (16.0 * roundEven((p_29.z / 16.0))))) / max(abs(n_16.x), 0.05));
            float _e245 = ul_cov(min(gx, gz), max(0.3, (0.8 * fwl)), fwl);
            float posts = (_e245 * (1.0 - smoothstep(3.0, 8.0, fwl)));
            float gv = abs((p_29.y - (16.0 * roundEven((p_29.y / 16.0)))));
            float _e265 = ul_cov(gv, max(0.25, (0.8 * fw_2)), fw_2);
            float rules = (_e265 * (1.0 - smoothstep(3.0, 8.0, fw_2)));
            float pat = mix((0.34 + (0.66 * max(posts, (0.7 * rules)))), 1.0, (0.6 * smoothstep(0.2, 0.55, gather)));
            float _e286 = a_14;
            float _e287 = a_14;
            a_14 = (_e286 + ((((1.0 - _e287) * clamp(((gather * min(limb, 2.2)) * pat), 0.0, 1.0)) * under_2) * post));
        }
    }
    float _e302 = a_14;
    return _e302;
}

float ul_wall_h(float rr_2) {
    return (5.0 + (0.03 * rr_2));
}

vec2 ul_swp_wall(vec3 lcam_1, vec2 aim_1, vec3 dir_2, float reach_4, float pa_5, float sw) {
    bool local_298 = false;
    float a_15 = 0.0;
    float wh = 0.0;
    int k_20 = 0;
    bool local_299 = false;
    bool local_300 = false;
    float lo_3 = 0.0;
    float hi_2 = 0.0;
    int steps = 0;
    float body = 0.0;
    bool local_301 = false;
    bool local_302 = false;
    int j_6 = 0;
    bool local_303 = false;
    bool local_304 = false;
    float g_4 = 0.0;
    int j_7 = 0;
    if (!((sw <= 0.0))) {
        local_298 = (sw >= UL_SWP_RUN);
    } else {
        local_298 = true;
    }
    bool _e14 = local_298;
    if (_e14) {
        return vec2(0.0);
    }
    float _e17 = ul_swp_r(sw);
    float _e18 = ul_wall_h(_e17);
    vec2 o_15 = (lcam_1.xz - aim_1);
    float m2_3 = max(dot(dir_2.xz, dir_2.xz), 1e-6);
    float b_15 = dot(o_15, dir_2.xz);
    float disc_3 = ((_e17 * _e17) - max((dot(o_15, o_15) - ((b_15 * b_15) / m2_3)), 0.0));
    if ((disc_3 <= 0.0)) {
        return vec2(0.0);
    }
    float h_10 = sqrt((disc_3 / m2_3));
    float _e42 = block_y();
    float gy_4 = (_e42 + 1.0);
    uint _e46 = md_at(2u);
    bool holes = (_e46 == 1u);
    float there_2 = ((smoothstep(0.0, 0.04, sw) * (1.0 - smoothstep(900.0, UL_SWP_FAR, _e17))) * (0.55 + (0.45 * smoothstep(60.0, 500.0, _e17))));
    float _e73 = _group_0_binding_4_fs.resolution.x;
    int zero_3 = int((_e73 < 0.0));
    bool loop_init_33 = true;
    while(true) {
        if (!loop_init_33) {
            int _e472 = k_20;
            k_20 = (_e472 + 1);
        }
        loop_init_33 = false;
        int _e79 = k_20;
        if ((_e79 < (2 + zero_3))) {
        } else {
            break;
        }
        {
            int _e86 = k_20;
            float s_25 = ((-(b_15) / m2_3) + ((_e86 == 0) ? -(h_10) : h_10));
            if (!((s_25 <= 0.3))) {
                local_299 = (s_25 >= reach_4);
            } else {
                local_299 = true;
            }
            bool _e98 = local_299;
            if (_e98) {
                continue;
            }
            vec3 p_30 = (dir_2 * s_25);
            vec3 pw_2 = (lcam_1 + p_30);
            float hb_4 = (pw_2.y - gy_4);
            if (!((hb_4 < -60.0))) {
                local_300 = (hb_4 > UL_SKY_H);
            } else {
                local_300 = true;
            }
            bool _e111 = local_300;
            if (_e111) {
                continue;
            }
            float fw_3 = (s_25 * pa_5);
            vec2 n_17 = ((o_15 + (dir_2.xz * s_25)) / vec2(_e17));
            float limb_1 = min((1.0 / max(abs(dot(dir_2.xz, n_17)), 0.3)), 2.2);
            float gx_1 = (abs((pw_2.x - (16.0 * roundEven((pw_2.x / 16.0))))) / max(abs(n_17.y), 0.05));
            float gz_1 = (abs((pw_2.z - (16.0 * roundEven((pw_2.z / 16.0))))) / max(abs(n_17.x), 0.05));
            float fwl_1 = (fw_3 * limb_1);
            float _e161 = ul_cov(min(gx_1, gz_1), max(0.22, (0.8 * fwl_1)), fwl_1);
            float post_1 = (_e161 * (1.0 - smoothstep(2.5, 7.0, fwl_1)));
            float gv_1 = abs((pw_2.y - (16.0 * roundEven((pw_2.y / 16.0)))));
            float _e181 = ul_cov(gv_1, max(0.2, (0.8 * fw_3)), fw_3);
            float rules_1 = (_e181 * (1.0 - smoothstep(2.5, 7.0, fw_3)));
            lo_3 = 0.0;
            hi_2 = -1.0;
            steps = (5 + zero_3);
            body = 1.0;
            if (holes) {
                bool _e205 = ul_real(ivec2(floor((pw_2.xz / vec2(16.0)))));
                local_301 = _e205;
            } else {
                local_301 = false;
            }
            bool _e207 = local_301;
            if (_e207) {
                steps = 0;
                lo_3 = hb_4;
                float _e209 = lo_3;
                float _e210 = lo_3;
                if ((_e210 >= 0.0)) {
                    float _e215 = lo_3;
                    local_302 = (_e215 < _e18);
                } else {
                    local_302 = false;
                }
                bool _e218 = local_302;
                hi_2 = (_e218 ? _e209 : -1.0);
                float _e221 = lo_3;
                if ((_e221 < 0.0)) {
                    float _e226 = lo_3;
                    float _e233 = lo_3;
                    float _e241 = lo_3;
                    float g_11 = ((clamp((((0.3 * limb_1) * exp((_e226 / 14.0))) + ((0.5 * post_1) * exp((_e233 / 22.0)))), 0.0, 1.0) * there_2) * smoothstep(-60.0, -44.0, _e241));
                    float _e246 = a_15;
                    float _e247 = a_15;
                    a_15 = (_e246 + ((1.0 - _e247) * g_11));
                    body = 0.0;
                }
            }
            j_6 = 1;
            bool loop_init_34 = true;
            while(true) {
                if (!loop_init_34) {
                    int _e323 = j_6;
                    j_6 = (_e323 + 1);
                }
                loop_init_34 = false;
                int _e255 = j_6;
                int _e256 = steps;
                if ((_e255 <= _e256)) {
                } else {
                    break;
                }
                {
                    int _e258 = j_6;
                    float aj = ((_e18 * float(_e258)) * 0.2);
                    mat4x4 _e265 = _group_0_binding_4_fs.projection;
                    mat4x4 _e268 = _group_0_binding_4_fs.view;
                    vec4 clip_2 = ((_e265 * _e268) * vec4(p_30.x, (p_30.y - aj), p_30.z, 1.0));
                    vec2 uv_7 = vec2((((clip_2.x / clip_2.w) * 0.5) + 0.5), (0.5 - ((clip_2.y / clip_2.w) * 0.5)));
                    if (!((clip_2.w <= 0.0))) {
                        local_303 = any(lessThan(uv_7, vec2(0.0)));
                    } else {
                        local_303 = true;
                    }
                    bool _e303 = local_303;
                    if (!(_e303)) {
                        local_304 = any(greaterThan(uv_7, vec2(1.0)));
                    } else {
                        local_304 = true;
                    }
                    bool _e312 = local_304;
                    if (_e312) {
                        break;
                    }
                    float _e313 = depth_at(uv_7);
                    float _e314 = linear_depth(_e313);
                    if ((_e314 <= ((clip_2.w + 0.25) + (0.002 * clip_2.w)))) {
                        hi_2 = aj;
                        break;
                    }
                    lo_3 = aj;
                }
            }
            float prof = ((0.17 + (0.6 * exp((-(max(hb_4, 0.0)) / 36.0)))) + (0.45 * exp((-((UL_SKY_H - hb_4)) / 9.0))));
            float _e355 = body;
            g_4 = (clamp(((limb_1 * prof) * (0.42 + (0.58 * max(post_1, (0.8 * rules_1))))), 0.0, 1.0) * _e355);
            float _e358 = hi_2;
            if ((_e358 >= 0.0)) {
                j_7 = 0;
                bool loop_init_35 = true;
                while(true) {
                    if (!loop_init_35) {
                        int _e418 = j_7;
                        j_7 = (_e418 + 1);
                    }
                    loop_init_35 = false;
                    int _e363 = j_7;
                    int _e364 = steps;
                    if ((_e363 < min(_e364, (2 + zero_3)))) {
                    } else {
                        break;
                    }
                    {
                        float _e369 = lo_3;
                        float _e370 = hi_2;
                        float aj_1 = (0.5 * (_e369 + _e370));
                        mat4x4 _e376 = _group_0_binding_4_fs.projection;
                        mat4x4 _e379 = _group_0_binding_4_fs.view;
                        vec4 clip_3 = ((_e376 * _e379) * vec4(p_30.x, (p_30.y - aj_1), p_30.z, 1.0));
                        vec2 uv_8 = clamp(vec2((((clip_3.x / clip_3.w) * 0.5) + 0.5), (0.5 - ((clip_3.y / clip_3.w) * 0.5))), vec2(0.0), vec2(1.0));
                        float _e408 = depth_at(uv_8);
                        float _e409 = linear_depth(_e408);
                        if ((_e409 <= ((clip_3.w + 0.25) + (0.002 * clip_3.w)))) {
                            hi_2 = aj_1;
                        } else {
                            lo_3 = aj_1;
                        }
                    }
                }
                float _e421 = lo_3;
                float _e422 = hi_2;
                float over_1 = ((0.5 * (_e421 + _e422)) / _e18);
                float _e436 = ul_cov((abs((over_1 - 0.94)) * _e18), max((0.06 * _e18), (0.9 * fw_3)), fw_3);
                float foot_4 = exp((-(over_1) / 0.35));
                float _e441 = g_4;
                g_4 = max(_e441, clamp(max(max(((0.5 * limb_1) * (0.3 + foot_4)), (0.85 * _e436)), ((0.7 * post_1) * (1.0 - (0.6 * over_1)))), 0.0, 1.0));
                float _e460 = wh;
                wh = max(_e460, max(_e436, (foot_4 * foot_4)));
            }
            float _e464 = a_15;
            float _e465 = a_15;
            float _e468 = g_4;
            a_15 = (_e464 + (((1.0 - _e465) * _e468) * there_2));
        }
    }
    float _e475 = a_15;
    float _e476 = wh;
    return vec2(_e475, _e476);
}

vec2 ul_swp_pillars(vec3 lcam_2, vec2 aim_2, vec3 dir_3, float reach_5, float pa_6, float sw_1) {
    bool local_305 = false;
    bool local_306 = false;
    float acc_4 = 0.0;
    float core_1 = 0.0;
    bool local_307 = false;
    bool local_308 = false;
    bool local_309 = false;
    bool local_310 = false;
    float ta_2 = 0.05;
    float tb_1 = -1.0;
    float h0_1 = 1.0;
    float h1_1 = 0.0;
    vec2 d_13 = vec2(0.0);
    vec2 ol = vec2(0.0);
    int l_4 = 0;
    float at_2 = 0.0;
    int k_21 = 0;
    float tk_1 = 0.0;
    bool local_311 = false;
    vec2 cp_1 = vec2(0.0);
    bool local_312 = false;
    bool local_313 = false;
    bool local_314 = false;
    float base_4 = 0.0;
    bool local_315 = false;
    bool local_316 = false;
    bool local_317 = false;
    float lod_2 = 0.0;
    float m_18 = length(dir_3.xz);
    if (!((sw_1 <= 0.0))) {
        local_305 = (sw_1 >= UL_SWP_END);
    } else {
        local_305 = true;
    }
    bool _e16 = local_305;
    if (!(_e16)) {
        local_306 = (m_18 < 0.02);
    } else {
        local_306 = true;
    }
    bool _e23 = local_306;
    if (_e23) {
        return vec2(0.0);
    }
    float _e26 = block_y();
    float gy_5 = (_e26 + 1.0);
    float m2_4 = (m_18 * m_18);
    vec2 o_16 = (lcam_2.xz - aim_2);
    float b_16 = dot(o_16, dir_3.xz);
    float sc_2 = (-(b_16) / m2_4);
    if ((sc_2 > 0.0)) {
        local_307 = (sc_2 < reach_5);
    } else {
        local_307 = false;
    }
    bool _e47 = local_307;
    if (_e47) {
        local_308 = (sw_1 < 1.1);
    } else {
        local_308 = false;
    }
    bool _e53 = local_308;
    if (_e53) {
        float e_11 = length((o_16 + (dir_3.xz * sc_2)));
        float hgt = ((lcam_2.y + (dir_3.y * sc_2)) - gy_5);
        float lift_2 = clamp(((sw_1 - 0.4) / 0.65), 0.0, 1.0);
        float bot_1 = ((UL_SKY_H * lift_2) * lift_2);
        if ((hgt > -1.0)) {
            local_309 = (hgt < UL_SKY_H);
        } else {
            local_309 = false;
        }
        bool _e78 = local_309;
        if (_e78) {
            local_310 = (e_11 < 60.0);
        } else {
            local_310 = false;
        }
        bool _e84 = local_310;
        if (_e84) {
            float w_22 = max((sc_2 * pa_6), 0.02);
            float cov_1 = clamp(((((1.0 + (2.4 * exp((-(sw_1) / 0.12)))) - e_11) / w_22) + 0.5), 0.0, 1.0);
            float halo = (0.6 * exp((-(e_11) / (4.0 + (12.0 * exp((-(sw_1) / 0.2)))))));
            float env_1 = ((((sw_1 > 0.4) ? smoothstep(bot_1, (bot_1 + 24.0), hgt) : 1.0) * (0.45 + (0.55 * exp((-(sw_1) / 0.3))))) * smoothstep(1.0, 8.0, (sc_2 * m_18)));
            acc_4 = (((1.6 * cov_1) + halo) * env_1);
            core_1 = (cov_1 * env_1);
        }
    }
    float _e140 = ul_swp_r(sw_1);
    float r1_2 = (min(_e140, UL_SWP_FAR) + 8.0);
    float _e146 = ul_swp_r((sw_1 - 0.95000005));
    float r0_5 = (_e146 - 8.0);
    float c_39 = dot(o_16, o_16);
    float disc_4 = ((b_16 * b_16) - (m2_4 * (c_39 - (r1_2 * r1_2))));
    if ((disc_4 > 0.0)) {
        float sq_4 = sqrt(disc_4);
        ta_2 = max(((-(b_16) - sq_4) / m2_4), 0.05);
        tb_1 = min(((-(b_16) + sq_4) / m2_4), reach_5);
    }
    if ((abs(dir_3.y) > 1e-5)) {
        float ya_5 = ((ULF_YLO - lcam_2.y) / dir_3.y);
        float yb_6 = (((gy_5 + UL_SKY_H) - lcam_2.y) / dir_3.y);
        float _e186 = ta_2;
        ta_2 = max(_e186, min(ya_5, yb_6));
        float _e189 = tb_1;
        tb_1 = min(_e189, max(ya_5, yb_6));
    }
    if ((r0_5 > 0.0)) {
        float dh_1 = ((b_16 * b_16) - (m2_4 * (c_39 - (r0_5 * r0_5))));
        if ((dh_1 > 0.0)) {
            h0_1 = ((-(b_16) - sqrt(dh_1)) / m2_4);
            h1_1 = ((-(b_16) + sqrt(dh_1)) / m2_4);
        }
    }
    bool swap_1 = (abs(dir_3.z) > abs(dir_3.x));
    d_13 = dir_3.xz;
    ol = (lcam_2.xz - vec2(8.0));
    if (swap_1) {
        vec2 _e225 = d_13;
        d_13 = _e225.yx;
        vec2 _e227 = ol;
        ol = _e227.yx;
    }
    float _e230 = d_13.x;
    float inv_4 = (1.0 / _e230);
    float _e234 = d_13.x;
    float sa_1 = sign(_e234);
    float _e237 = d_13.x;
    float across_2 = (abs(_e237) / m_18);
    uint _e241 = md_at(2u);
    bool holes_1 = (_e241 == 1u);
    float _e247 = _group_0_binding_4_fs.resolution.x;
    int zero_4 = int((_e247 < 0.0));
    float _e253 = ta_2;
    float _e254 = tb_1;
    int levels_1 = ((_e253 >= _e254) ? 0 : (4 + zero_4));
    int kmax_1 = (18 + zero_4);
    bool loop_init_36 = true;
    while(true) {
        if (!loop_init_36) {
            int _e561 = l_4;
            l_4 = (_e561 + 1);
        }
        loop_init_36 = false;
        int _e262 = l_4;
        if ((_e262 < levels_1)) {
        } else {
            break;
        }
        {
            int _e264 = l_4;
            float side_8 = (16.0 * float((1 << uint(_e264))));
            float whole_2 = (side_8 * UL_SWP_SEEN);
            int _e275 = l_4;
            float near_2 = ((_e275 == 0) ? 0.0 : (0.35 * whole_2));
            float _e280 = tb_1;
            float far_8 = min(_e280, whole_2);
            float _e282 = ta_2;
            float lo_11 = max(_e282, near_2);
            if ((lo_11 >= far_8)) {
                continue;
            }
            int _e285 = l_4;
            float hw_4 = (0.2 * pow(1.6, float(_e285)));
            int _e291 = l_4;
            float gain_2 = pow(0.9, float(_e291));
            float _e296 = ol.x;
            float _e298 = d_13.x;
            at_2 = ((floor(((_e296 + (_e298 * lo_11)) / side_8)) + step(0.0, sa_1)) * side_8);
            k_21 = 0;
            bool loop_init_37 = true;
            while(true) {
                if (!loop_init_37) {
                    int _e558 = k_21;
                    k_21 = (_e558 + 1);
                }
                loop_init_37 = false;
                int _e310 = k_21;
                if ((_e310 < kmax_1)) {
                } else {
                    break;
                }
                {
                    float _e312 = at_2;
                    float _e314 = ol.x;
                    tk_1 = ((_e312 - _e314) * inv_4);
                    float _e318 = tk_1;
                    float _e319 = h0_1;
                    if ((_e318 > _e319)) {
                        float _e323 = tk_1;
                        float _e324 = h1_1;
                        local_311 = (_e323 < _e324);
                    } else {
                        local_311 = false;
                    }
                    bool _e327 = local_311;
                    if (_e327) {
                        float _e329 = ol.x;
                        float _e331 = d_13.x;
                        float _e332 = h1_1;
                        at_2 = ((floor(((_e329 + (_e331 * _e332)) / side_8)) + step(0.0, sa_1)) * side_8);
                        float _e341 = at_2;
                        float _e343 = ol.x;
                        tk_1 = ((_e341 - _e343) * inv_4);
                    }
                    float _e346 = tk_1;
                    if ((_e346 > far_8)) {
                        break;
                    }
                    float a_27 = at_2;
                    float _e349 = at_2;
                    at_2 = (_e349 + (sa_1 * side_8));
                    float _e353 = ol.y;
                    float _e355 = d_13.y;
                    float _e356 = tk_1;
                    float bq = (_e353 + (_e355 * _e356));
                    float bc_1 = (roundEven((bq / side_8)) * side_8);
                    float e_12 = (abs((bq - bc_1)) * across_2);
                    float _e365 = tk_1;
                    float w_23 = (_e365 * pa_6);
                    float wide_1 = ((2.2 * hw_4) + w_23);
                    if ((e_12 > (2.6 * wide_1))) {
                        continue;
                    }
                    cp_1 = vec2(a_27, bc_1);
                    if (swap_1) {
                        vec2 _e375 = cp_1;
                        cp_1 = _e375.yx;
                    }
                    vec2 _e377 = cp_1;
                    float r_19 = length(((_e377 + vec2(8.0)) - aim_2));
                    float _e383 = ul_swp_at(r_19);
                    float age_1 = (sw_1 - _e383);
                    if (!((age_1 <= 0.0))) {
                        local_312 = (age_1 >= 0.95000005);
                    } else {
                        local_312 = true;
                    }
                    bool _e392 = local_312;
                    if (!(_e392)) {
                        local_313 = (r_19 < 12.0);
                    } else {
                        local_313 = true;
                    }
                    bool _e399 = local_313;
                    if (!(_e399)) {
                        local_314 = (r_19 > UL_SWP_FAR);
                    } else {
                        local_314 = true;
                    }
                    bool _e406 = local_314;
                    if (_e406) {
                        continue;
                    }
                    base_4 = -70.0;
                    if (holes_1) {
                        local_315 = (r_19 < 204.8);
                    } else {
                        local_315 = false;
                    }
                    bool _e414 = local_315;
                    if (_e414) {
                        vec2 _e417 = cp_1;
                        bool _e423 = ul_real(ivec2(roundEven((_e417 / vec2(16.0)))));
                        local_316 = _e423;
                    } else {
                        local_316 = false;
                    }
                    bool _e425 = local_316;
                    if (_e425) {
                        base_4 = (-63.0 - gy_5);
                    }
                    float _e430 = tk_1;
                    float hgt_1 = ((lcam_2.y + (dir_3.y * _e430)) - gy_5);
                    float lift_3 = clamp(((age_1 - UL_SWP_HOLD) / UL_SWP_LIFT), 0.0, 1.0);
                    float _e439 = base_4;
                    float bot_2 = mix(_e439, UL_SKY_H, (lift_3 * lift_3));
                    float _e443 = base_4;
                    if (!((hgt_1 > mix(_e443, UL_SKY_H, clamp((age_1 / 0.07), 0.0, 1.0))))) {
                        local_317 = (hgt_1 < bot_2);
                    } else {
                        local_317 = true;
                    }
                    bool _e455 = local_317;
                    if (_e455) {
                        continue;
                    }
                    float _e458 = tk_1;
                    float _e462 = tk_1;
                    lod_2 = ((((1.0 - smoothstep((0.7 * whole_2), whole_2, _e458)) * smoothstep(2.0, 14.0, (_e462 * m_18))) * (1.0 - smoothstep(900.0, UL_SWP_FAR, r_19))) * gain_2);
                    int _e476 = l_4;
                    if ((_e476 > 0)) {
                        float _e479 = lod_2;
                        float _e484 = tk_1;
                        lod_2 = (_e479 * smoothstep((0.35 * whole_2), (0.5 * whole_2), _e484));
                    }
                    float cov_2 = (clamp((((max(hw_4, (0.75 * w_23)) - e_12) / w_23) + 0.5), 0.0, 1.0) * min((hw_4 / (0.75 * w_23)), 1.0));
                    float halo_1 = (0.2 * exp((-(e_12) / wide_1)));
                    float shape = ((0.42 + (0.85 * exp((-(max((hgt_1 - max(bot_2, 0.0)), 0.0)) / 26.0)))) + (0.55 * clamp((1.0 - ((UL_SKY_H - hgt_1) / 14.0)), 0.0, 1.0)));
                    float env_2 = ((1.0 + (2.0 * exp((-(age_1) / 0.07)))) * ((age_1 > UL_SWP_HOLD) ? smoothstep(bot_2, (bot_2 + 16.0), hgt_1) : 1.0));
                    float _e545 = acc_4;
                    float _e549 = lod_2;
                    acc_4 = (_e545 + ((((cov_2 + halo_1) * shape) * env_2) * _e549));
                    float _e552 = core_1;
                    float _e555 = lod_2;
                    core_1 = (_e552 + (((cov_2 * shape) * env_2) * _e555));
                }
            }
        }
    }
    float _e564 = acc_4;
    float _e572 = core_1;
    float _e573 = acc_4;
    return vec2((0.85 * (1.0 - exp((-1.1 * _e564)))), clamp((_e572 / max(_e573, 0.001)), 0.0, 1.0));
}

void main() {
    StageIn in_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    bool local = false;
    bool local_1 = false;
    vec3 o = vec3(0.0);
    bool gone = false;
    float reach = 0.0;
    bool local_2 = false;
    bool local_3 = false;
    float rt = 0.0;
    float flare = 0.0;
    int sky_stage = 4;
    vec2 sky_p = vec2(0.0);
    float sky_age = -1.0;
    float sky_seat = -1.0;
    float level_k = 0.0;
    bool local_4 = false;
    bool local_5 = false;
    bool local_6 = false;
    bool local_7 = false;
    bool local_8 = false;
    float rs = 1000000.0;
    float k = 0.88;
    bool local_9 = false;
    bool local_10 = false;
    bool local_11 = false;
    bool local_12 = false;
    float a = 0.0;
    float gk = 0.42;
    bool local_13 = false;
    float front = 0.0;
    float glow = 0.0;
    int stage = 0;
    bool local_14 = false;
    bool local_15 = false;
    float age = 0.0;
    float d = 0.0;
    float dg = 0.0;
    float fl = 0.0;
    float vf = 0.0;
    bool local_16 = false;
    bool local_17 = false;
    bool local_18 = false;
    bool local_19 = false;
    vec3 fpin = vec3(0.0);
    vec3 flp = vec3(0.0);
    vec3 fnrm = vec3(0.0);
    bool local_20 = false;
    bool local_21 = false;
    vec3 mid = vec3(0.0);
    bool local_22 = false;
    bool local_23 = false;
    bool local_24 = false;
    bool local_25 = false;
    bool local_26 = false;
    bool local_27 = false;
    bool local_28 = false;
    float lines = 0.0;
    vec2 q = vec2(0.0);
    vec2 fq = vec2(0.0);
    bool local_29 = false;
    bool local_30 = false;
    bool local_31 = false;
    bool local_32 = false;
    bool local_33 = false;
    bool local_34 = false;
    float front_1 = 0.0;
    float d1_ = 0.0;
    float d2_ = 0.0;
    float glow_1 = 0.0;
    bool local_35 = false;
    float a_1 = 0.0;
    bool local_36 = false;
    float edge = 0.0;
    float bs = 0.0;
    float white = 0.0;
    bool local_37 = false;
    float hold = 0.0;
    bool local_38 = false;
    bool local_39 = false;
    bool local_40 = false;
    bool local_41 = false;
    bool local_42 = false;
    bool local_43 = false;
    bool local_44 = false;
    bool local_45 = false;
    bool local_46 = false;
    bool local_47 = false;
    bool local_48 = false;
    float pour = 0.0;
    bool local_49 = false;
    bool local_50 = false;
    bool local_51 = false;
    vec2 q_1 = vec2(0.0);
    vec2 fq_1 = vec2(0.0);
    float lines_1 = 0.0;
    vec3 holo = vec3(0.0);
    float front_2 = 0.0;
    float glow_2 = 0.0;
    float behind = 1000000000.0;
    bool local_52 = false;
    bool local_53 = false;
    bool local_54 = false;
    float hz = 0.0;
    bool local_55 = false;
    bool local_56 = false;
    bool local_57 = false;
    bool local_58 = false;
    uint _e2 = md_len_read();
    md_len_v = _e2;
    vec2 uv_9 = in_.uv;
    float _e4 = depth_at(uv_9);
    vec4 col_4 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv_9)), 0.0);
    bool _e9 = is_sky(_e4);
    vec3 _e12 = world_offset(uv_9, (_e9 ? RAY_DEPTH : _e4));
    vec3 dpx = dFdx(_e12);
    vec3 dpy = orbDdy(_e12);
    vec3 nrm_4 = normalize((cross(dpx, dpy) + vec3(0.0, 1e-6, 0.0)));
    float _e22 = now();
    bool _e23 = ul_ready();
    if (!(!(_e23))) {
        local = (_e22 <= 0.0);
    } else {
        local = true;
    }
    bool _e31 = local;
    if (!(_e31)) {
        local_1 = (_e22 >= UL_LEN);
    } else {
        local_1 = true;
    }
    bool _e38 = local_1;
    if (_e38) {
        _fs2p_location0 = col_4;
        return;
    }
    ivec2 _e39 = ul_cc();
    vec4 _e42 = _group_0_binding_4_fs.camera_position;
    vec3 _e55 = camera_rest();
    vec3 lcam_3 = ((_e42.xyz - vec3((float(_e39.x) * 16.0), 0.0, (float(_e39.y) * 16.0))) + _e55);
    float dist_4 = length(_e12);
    vec3 dir_5 = (_e12 / vec3(max(dist_4, 0.0001)));
    float _e62 = ulv_pa();
    o = col_4.xyz;
    reach = dist_4;
    vec2 _e68 = ul_aim();
    bool fin_1 = (_e22 >= UL_FIN);
    float fin_k = (fin_1 ? (1.0 - smoothstep(40.35, UL_FIN_OUT, _e22)) : 1.0);
    if (!((_e22 < 6.1000004))) {
        if (fin_1) {
            local_3 = (_e22 < UL_FIN_OUT);
        } else {
            local_3 = false;
        }
        bool _e88 = local_3;
        local_2 = _e88;
    } else {
        local_2 = true;
    }
    bool scanning = local_2;
    float _e91 = ul_scan_r(_e22);
    rt = _e91;
    float _e94 = rt;
    flare = (smoothstep(300.0, UL_SCAN_R, _e94) * (1.0 - smoothstep(3.3500001, 3.8000002, _e22)));
    if (fin_1) {
        float _e104 = ul_fin_r(_e22);
        rt = _e104;
        float _e106 = rt;
        flare = smoothstep(300.0, UL_FIN_R, _e106);
    }
    float _e120 = block_y();
    float up_6 = ((_e120 + UL_SKY_H) - lcam_3.y);
    if (((dir_5.y * up_6) > 0.0)) {
        local_4 = (abs(dir_5.y) > 0.012);
    } else {
        local_4 = false;
    }
    bool on_plane = local_4;
    if ((_e22 < UL_SWEEP0_)) {
        sky_stage = 0;
    }
    if (on_plane) {
        sky_p = (lcam_3.xz + (dir_5.xz * (up_6 / dir_5.y)));
        vec2 _e146 = sky_p;
        UlWhen _e152 = ul_sky_when(ivec2(floor((_e146 / vec2(16.0)))));
        int _e153 = ul_stage(_e152, _e22);
        sky_stage = _e153;
        sky_seat = (_e22 - _e152.back);
        if (fin_1) {
            vec2 _e156 = sky_p;
            float _e159 = ul_fin_at(length((_e156 - _e68)));
            sky_age = (_e22 - _e159);
        } else {
            vec2 _e161 = sky_p;
            float _e164 = ul_scan_at(length((_e161 - _e68)));
            sky_age = (_e22 - _e164);
            float _e166 = sky_age;
            if ((_e166 < 0.0)) {
                int _e171 = sky_stage;
                local_5 = (_e171 < 4);
            } else {
                local_5 = false;
            }
            bool _e175 = local_5;
            if (_e175) {
                sky_stage = 0;
            }
        }
    } else {
        if ((_e22 >= 36.3)) {
            sky_stage = 0;
            level_k = (1.0 - smoothstep(36.3, 36.73, _e22));
        }
    }
    float sw_3 = (_e22 - UL_SWP);
    if ((sw_3 > 0.0)) {
        local_6 = (sw_3 < UL_SWP_END);
    } else {
        local_6 = false;
    }
    bool sweeping = local_6;
    vec3 ok_hi = mix(UL_OK_COL, vec3(1.0), 0.72);
    if (!(_e9)) {
        local_7 = (abs(((lcam_3.y + _e12.y) - UL_CLOUD_Y)) < 6.0);
    } else {
        local_7 = true;
    }
    bool sky_px_1 = local_7;
    if (fin_1) {
        local_8 = (sw_3 < 2.55);
    } else {
        local_8 = false;
    }
    bool _e218 = local_8;
    if (_e218) {
        if (!(sky_px_1)) {
            rs = length(((lcam_3.xz + _e12.xz) - _e68));
        } else {
            if (on_plane) {
                vec2 _e227 = sky_p;
                rs = length((_e227 - _e68));
            }
        }
        float _e230 = rs;
        float _e231 = ul_fin_at(_e230);
        float _e237 = rs;
        float _e244 = rs;
        float _e245 = ul_swp_at(_e244);
        float k_32 = (smoothstep(0.0, 0.45, (_e22 - _e231)) * (1.0 - smoothstep(-0.03, (0.06 + (0.34 * smoothstep(700.0, UL_SWP_FAR, _e237))), (sw_3 - _e245))));
        vec3 _e252 = o;
        vec3 _e257 = o;
        float _e258 = luminance(_e257);
        o = mix(_e252, (vec3(0.5, 0.58, 0.74) * (0.62 * _e258)), (UL_STANDBY * k_32));
    }
    if (sky_px_1) {
        reach = 1000000000.0;
        int _e266 = sky_stage;
        if ((_e266 == 4)) {
            gone = true;
        } else {
            float foot_5 = (((up_6 / dir_5.y) * _e62) / abs(dir_5.y));
            int _e276 = sky_stage;
            if ((_e276 >= 2)) {
                float _e281 = sky_seat;
                if ((_e281 >= 0.0)) {
                    float _e284 = sky_seat;
                    k = (0.88 * (1.0 - smoothstep(0.0, 0.07, _e284)));
                }
                vec2 _e293 = sky_p;
                vec3 _e294 = ulv_checker(_e293, foot_5);
                float _e295 = k;
                o = mix(col_4.xyz, _e294, _e295);
            }
            float _e297 = sky_seat;
            if ((_e297 >= 0.0)) {
                float _e302 = sky_seat;
                local_9 = (_e302 < 0.4);
            } else {
                local_9 = false;
            }
            bool _e306 = local_9;
            if (_e306) {
                local_10 = (_e22 < UL_FIN);
            } else {
                local_10 = false;
            }
            bool _e312 = local_10;
            if (_e312) {
                vec2 _e313 = sky_p;
                UlTile _e320 = ul_tile(ivec2(floor((_e313 / vec2(16.0)))), 1);
                float side_9 = float((16 << uint(_e320.lvl)));
                vec2 _e326 = sky_p;
                vec2 _e327 = sky_p;
                vec2 f_21 = (_e326 - (floor((_e327 / vec2(side_9))) * side_9));
                vec2 ed = min(f_21, (vec2(side_9) - f_21));
                float _e343 = ul_cov(min(ed.x, ed.y), max(0.3, (0.9 * foot_5)), foot_5);
                float grid = (_e343 * (1.0 - smoothstep((side_9 / 8.0), (side_9 / 3.0), foot_5)));
                vec3 _e352 = o;
                float _e357 = sky_seat;
                float _e366 = sky_seat;
                o = mix(_e352, vec3(0.92, 0.98, 1.0), max((0.6 * exp((-(_e357) / 0.06))), ((0.85 * grid) * (1.0 - smoothstep(0.06, 0.4, _e366)))));
            }
            if (scanning) {
                local_11 = on_plane;
            } else {
                local_11 = false;
            }
            bool _e378 = local_11;
            if (_e378) {
                float _e381 = sky_age;
                local_12 = (_e381 < 2.2);
            } else {
                local_12 = false;
            }
            bool _e385 = local_12;
            if (_e385) {
                float _e386 = rt;
                vec2 _e387 = sky_p;
                vec2 _e391 = sky_p;
                float _e394 = rt;
                float d_25 = (fin_1 ? (length((_e391 - _e68)) - _e394) : (_e386 - length((_e387 - _e68))));
                float _e397 = flare;
                float lw = max(0.7, ((1.6 + (2.4 * _e397)) * foot_5));
                float _e411 = ul_cov(abs((d_25 - (0.5 * lw))), (0.5 * lw), foot_5);
                float _e412 = flare;
                a = ((_e411 * (0.75 + (0.25 * _e412))) * (1.0 - smoothstep(3.25, 3.45, _e22)));
                if (fin_1) {
                    float _e431 = ul_cov(abs((d_25 - (0.5 * lw))), (0.5 * lw), foot_5);
                    a = _e431;
                }
                float _e432 = sky_age;
                if ((_e432 >= 0.0)) {
                    vec2 _e435 = sky_p;
                    UlTile _e442 = ul_tile(ivec2(floor((_e435 / vec2(16.0)))), 1);
                    float side_10 = float((16 << uint(_e442.lvl)));
                    vec2 _e448 = sky_p;
                    vec2 _e449 = sky_p;
                    vec2 f_22 = (_e448 - (floor((_e449 / vec2(side_10))) * side_10));
                    vec2 ed_1 = min(f_22, (vec2(side_10) - f_22));
                    float _e465 = ul_cov(min(ed_1.x, ed_1.y), max(0.2, (0.8 * foot_5)), foot_5);
                    float grid_1 = (_e465 * (1.0 - smoothstep((side_10 / 8.0), (side_10 / 3.0), foot_5)));
                    if (fin_1) {
                        float _e484 = ul_h(_e442.q.x, _e442.q.y, (40u + uint(_e442.lvl)));
                        float sh = (0.55 + (0.9 * _e484));
                        vec3 _e489 = o;
                        float _e495 = sky_age;
                        float _e501 = sky_age;
                        o = mix(_e489, (vec3(0.02, 0.046, 0.115) * sh), (((0.78 * smoothstep(0.0, 0.04, _e495)) * exp((-(_e501) / 0.5))) * fin_k));
                        gk = 0.8;
                    }
                    float _e510 = a;
                    float _e511 = gk;
                    float _e513 = sky_age;
                    float _e519 = sky_age;
                    a = max(_e510, (((grid_1 * _e511) * exp((-(_e513) / 0.45))) * (1.0 - smoothstep(1.1, 2.2, _e519))));
                    vec3 _e527 = o;
                    float _e532 = sky_age;
                    vec3 _e541 = o;
                    o = (_e527 + (((vec3(0.0896, 0.128, 0.16) * exp((-(_e532) / 0.25))) * fin_k) * (vec3(1.0) - _e541)));
                }
                vec3 _e545 = o;
                float _e550 = a;
                o = mix(_e545, vec3(0.9, 0.97, 1.0), (_e550 * fin_k));
            }
            if (sweeping) {
                local_13 = on_plane;
            } else {
                local_13 = false;
            }
            bool _e556 = local_13;
            if (_e556) {
                vec2 _e557 = sky_p;
                float rs_5 = length((_e557 - _e68));
                if ((rs_5 < UL_SWP_FAR)) {
                    vec2 _e562 = sky_p;
                    UlTile _e569 = ul_tile(ivec2(floor((_e562 / vec2(16.0)))), 1);
                    float side_11 = float((16 << uint(_e569.lvl)));
                    float _e583 = ul_swp_at(length((((vec2(_e569.q) + vec2(0.5)) * side_11) - _e68)));
                    float av = (sw_3 - _e583);
                    vec2 _e585 = sky_p;
                    vec2 _e586 = sky_p;
                    vec2 f_23 = (_e585 - (floor((_e586 / vec2(side_11))) * side_11));
                    vec2 ed_2 = min(f_23, (vec2(side_11) - f_23));
                    float _e602 = ul_cov(min(ed_2.x, ed_2.y), max(0.3, (0.9 * foot_5)), foot_5);
                    float grid_2 = (_e602 * (1.0 - smoothstep((side_11 / 8.0), (side_11 / 3.0), foot_5)));
                    float fark = (1.0 - smoothstep(900.0, UL_SWP_FAR, rs_5));
                    float _e616 = ul_swp_at(rs_5);
                    float ag = (sw_3 - _e616);
                    if ((av > 0.0)) {
                        float _e630 = ul_h(_e569.q.x, _e569.q.y, (60u + uint(_e569.lvl)));
                        float back_1 = ((av - UL_SWP_HOLD) - (0.25 * _e630));
                        if ((back_1 < 0.0)) {
                            float _e644 = ul_h(_e569.q.x, _e569.q.y, (40u + uint(_e569.lvl)));
                            float sh_1 = (0.7 + (0.6 * _e644));
                            vec3 _e649 = o;
                            o = mix(_e649, (vec3(0.012, 0.05, 0.055) * sh_1), ((0.86 * smoothstep(0.0, 0.03, av)) * fark));
                            vec3 _e662 = o;
                            o = mix(_e662, mix(UL_OK_COL, vec3(1.0), 0.3), ((0.75 * grid_2) * fark));
                        } else {
                            if ((back_1 < 0.5)) {
                                vec3 _e674 = o;
                                vec3 _e685 = o;
                                o = (_e674 + ((((ok_hi * 0.45) * exp((-(back_1) / 0.07))) * fark) * (vec3(1.0) - _e685)));
                                vec3 _e689 = o;
                                o = mix(_e689, UL_OK_COL, (((0.6 * grid_2) * (1.0 - smoothstep(0.0, 0.45, back_1))) * fark));
                            }
                        }
                    }
                    glow = (0.45 * exp((ag / 0.03)));
                    if ((ag >= 0.0)) {
                        float lw_1 = (max(3.0, (2.4 * foot_5)) * (1.0 + (rs_5 / 160.0)));
                        float _e720 = ul_swp_v(rs_5);
                        float _e728 = ul_cov(abs(((ag * _e720) - (0.5 * lw_1))), (0.5 * lw_1), foot_5);
                        front = _e728;
                        glow = ((0.6 * exp((-(ag) / 0.07))) + (0.15 * exp((-(ag) / 0.3))));
                    }
                    vec3 _e742 = o;
                    float _e744 = glow;
                    vec3 _e749 = o;
                    o = (_e742 + (((UL_OK_COL * _e744) * fark) * (vec3(1.0) - _e749)));
                    vec3 _e753 = o;
                    float _e754 = front;
                    o = mix(_e753, ok_hi, ((0.9 * _e754) * fark));
                }
            }
        }
    } else {
        vec3 lp_1 = (lcam_3 + _e12);
        vec3 pin_1 = (lp_1 + (dir_5 * (0.02 + (dist_4 * 0.0004))));
        ivec2 c_40 = ivec2(floor((pin_1.xz / vec2(16.0))));
        UlWhen _e772 = ul_when(c_40);
        int _e773 = ul_stage(_e772, _e22);
        stage = _e773;
        float fmin = (_e62 * dist_4);
        vec3 f3_ = clamp((abs(dpx) + abs(dpy)), vec3(fmin), vec3((12.0 * fmin)));
        vec2 off_6 = (pin_1.xz - _e68);
        float rc_2 = length(off_6);
        vec2 gr = (off_6 / vec2(max(rc_2, 0.001)));
        float fr_1 = clamp((abs(dot(dpx.xz, gr)) + abs(dot(dpy.xz, gr))), fmin, (12.0 * fmin));
        float rq = mix(length(((floor(pin_1.xz) + vec2(0.5)) - _e68)), rc_2, smoothstep(0.25, 0.6, fr_1));
        vec3 an_1 = abs(nrm_4);
        if ((an_1.x > an_1.y)) {
            local_14 = (an_1.x > an_1.z);
        } else {
            local_14 = false;
        }
        bool xface = local_14;
        if (!(xface)) {
            local_15 = (an_1.z > an_1.y);
        } else {
            local_15 = false;
        }
        bool zface = local_15;
        float _e831 = ul_scan_at(rq);
        age = (_e22 - _e831);
        float _e834 = rt;
        d = (_e834 - rq);
        float _e837 = d;
        dg = _e837;
        fl = fr_1;
        if (fin_1) {
            float _e842 = block_y();
            float dep_1 = clamp(((_e842 + 1.0) - lp_1.y), 0.0, 200.0);
            float _e850 = ul_fin_v(rq);
            vf = _e850;
            if (!(xface)) {
                local_16 = zface;
            } else {
                local_16 = true;
            }
            bool _e855 = local_16;
            if (_e855) {
                local_17 = (dep_1 > 0.5);
            } else {
                local_17 = false;
            }
            bool _e861 = local_17;
            if (_e861) {
                float _e865 = vf;
                float gh = ((xface ? gr.y : gr.x) / _e865);
                vf = inversesqrt((1.7361112e-5 + (gh * gh)));
                fl = clamp(f3_.y, fmin, (12.0 * fmin));
            }
            float _e875 = ul_fin_at(rq);
            age = ((_e22 - _e875) - (dep_1 / UL_FIN_DOWN));
            float _e880 = age;
            float _e881 = vf;
            d = (_e880 * _e881);
            float _e883 = d;
            float _e884 = rt;
            dg = min(_e883, (rq - _e884));
        } else {
            float _e887 = age;
            if ((_e887 < 0.0)) {
                int _e892 = stage;
                local_18 = (_e892 < 4);
            } else {
                local_18 = false;
            }
            bool _e896 = local_18;
            if (_e896) {
                stage = 0;
            }
        }
        int _e898 = stage;
        if ((_e898 == 4)) {
            reach = 1000000000.0;
            int _e902 = sky_stage;
            if ((_e902 < 4)) {
                local_19 = (dir_5.y > 0.012);
            } else {
                local_19 = false;
            }
            bool _e911 = local_19;
            if (_e911) {
                vec4 _e914 = _group_0_binding_4_fs.fog_color;
                vec4 _e918 = _group_0_binding_4_fs.sky_color;
                o = mix(_e914.xyz, _e918.xyz, clamp((dir_5.y * 3.0), 0.0, 1.0));
            } else {
                gone = true;
            }
        } else {
            float square = smoothstep(0.93, 0.985, max(an_1.x, max(an_1.y, an_1.z)));
            fpin = pin_1;
            flp = lp_1;
            fnrm = nrm_4;
            int _e937 = stage;
            if (!((_e937 == 2))) {
                int _e943 = stage;
                local_20 = (_e943 == 3);
            } else {
                local_20 = true;
            }
            bool _e947 = local_20;
            if (_e947) {
                float _e948 = ul_hole(uv_9, _e4, dist_4);
                if ((_e948 < 1.0)) {
                    vec3 p2_ = (lcam_3 + (_e12 * _e948));
                    vec3 pin2_ = (p2_ + (dir_5 * (0.02 + (dist_4 * 0.0004))));
                    if (all(equal(ivec2(floor((pin2_.xz / vec2(16.0)))), c_40))) {
                        flp = p2_;
                        fpin = pin2_;
                    }
                }
                if (!((_e948 < 1.0))) {
                    local_21 = (square < 0.5);
                } else {
                    local_21 = true;
                }
                bool _e975 = local_21;
                if (_e975) {
                    vec3 _e976 = flp;
                    vec3 _e977 = ul_face_of(_e976, dist_4, nrm_4);
                    fnrm = _e977;
                }
            }
            int _e978 = stage;
            if ((_e978 == 2)) {
                vec3 _e981 = fnrm;
                vec3 fa_1 = abs(_e981);
                vec3 _e983 = fpin;
                mid = (floor(_e983) + vec3(0.5));
                if ((fa_1.x > fa_1.y)) {
                    local_22 = (fa_1.x > fa_1.z);
                } else {
                    local_22 = false;
                }
                bool _e998 = local_22;
                if (_e998) {
                    float _e1001 = flp.x;
                    mid.x = _e1001;
                } else {
                    if ((fa_1.z > fa_1.y)) {
                        float _e1007 = flp.z;
                        mid.z = _e1007;
                    } else {
                        float _e1010 = flp.y;
                        mid.y = _e1010;
                    }
                }
                vec3 _e1011 = mid;
                vec3 m_19 = (_e1011 - lcam_3);
                mat4x4 _e1015 = _group_0_binding_4_fs.projection;
                mat4x4 _e1018 = _group_0_binding_4_fs.view;
                vec4 clip_4 = ((_e1015 * _e1018) * vec4(m_19, 1.0));
                vec2 muv = vec2((((clip_4.x / clip_4.w) * 0.5) + 0.5), (0.5 - ((clip_4.y / clip_4.w) * 0.5)));
                if ((clip_4.w > 0.0)) {
                    local_23 = all(greaterThan(muv, vec2(0.0)));
                } else {
                    local_23 = false;
                }
                bool _e1048 = local_23;
                if (_e1048) {
                    local_24 = all(lessThan(muv, vec2(1.0)));
                } else {
                    local_24 = false;
                }
                bool _e1056 = local_24;
                if (_e1056) {
                    float _e1057 = depth_at(muv);
                    float _e1058 = linear_depth(_e1057);
                    if ((abs((_e1058 - clip_4.w)) < (0.6 + (0.01 * clip_4.w)))) {
                        vec4 _e1071 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(muv)), 0.0);
                        o = _e1071.xyz;
                    }
                }
            } else {
                int _e1073 = stage;
                if ((_e1073 == 3)) {
                    float cell_6 = (0.5 * exp2(ceil(log2(max((dist_4 / 56.0), 1.0)))));
                    float _e1086 = luminance(col_4.xyz);
                    float shade_3 = clamp((_e1086 * 2.2), 0.45, 1.25);
                    float rdb_1 = _group_0_binding_4_fs.camera_rest.w;
                    float dinf = max(abs(_e12.x), abs(_e12.z));
                    if ((rdb_1 > 0.0)) {
                        local_25 = (dinf > (rdb_1 + 4.0));
                    } else {
                        local_25 = false;
                    }
                    bool _e1109 = local_25;
                    if (_e1109) {
                        float fcell = (4.0 * exp2(clamp(ceil(log2((max(dinf, 1.0) / 384.0))), 0.0, 3.0)));
                        vec3 _e1126 = ul_missing(pin_1, vec3(0.0, 1.0, 0.0), fcell);
                        o = (_e1126 * shade_3);
                    } else {
                        vec3 _e1128 = fpin;
                        vec3 _e1129 = fnrm;
                        vec3 _e1130 = ul_missing(_e1128, _e1129, cell_6);
                        o = (_e1130 * shade_3);
                    }
                }
            }
            if ((c_40.x == 0)) {
                local_26 = (c_40.y == 0);
            } else {
                local_26 = false;
            }
            bool last = local_26;
            UlTile _e1143 = ul_tile(c_40, 0);
            float _e1157 = ul_swp_at(length((((vec2(_e1143.q) + vec2(0.5)) * float((16 << uint(_e1143.lvl)))) - _e68)));
            float swp_av = (sw_3 - _e1157);
            float _e1159 = rt;
            float ahead = (1.5 + (0.03 * max(_e1159, 0.0)));
            if (scanning) {
                float _e1168 = dg;
                local_27 = (_e1168 > (-6.0 * ahead));
            } else {
                local_27 = false;
            }
            bool _e1173 = local_27;
            if (_e1173) {
                float _e1176 = age;
                local_28 = (_e1176 < 2.4);
            } else {
                local_28 = false;
            }
            bool _e1180 = local_28;
            if (_e1180) {
                float _e1183 = age;
                if ((_e1183 >= 0.0)) {
                    float _e1186 = age;
                    float fade_1 = (1.0 - smoothstep(1.3, 2.4, _e1186));
                    q = lp_1.xz;
                    fq = f3_.xz;
                    if (xface) {
                        q = lp_1.zy;
                        fq = f3_.zy;
                    } else {
                        if (zface) {
                            q = lp_1.xy;
                            fq = f3_.xy;
                        }
                    }
                    int _e1200 = stage;
                    if ((_e1200 < 2)) {
                        float band_1 = floor(((lp_1.y - (0.5 * nrm_4.y)) * 0.25));
                        vec3 _e1211 = o;
                        float _e1212 = luminance(_e1211);
                        float shade_4 = (clamp((_e1212 * 1.6), 0.0, 1.0) * ((fract((band_1 * 0.5)) > 0.25) ? 1.12 : 0.82));
                        vec3 data_2 = mix(vec3(0.015, 0.045, 0.12), vec3(0.3, 0.58, 0.98), shade_4);
                        vec3 _e1234 = o;
                        float _e1235 = age;
                        o = mix(_e1234, data_2, (((0.72 * exp((-(_e1235) / 0.42))) * fade_1) * fin_k));
                        ivec2 fc_1 = ((ivec2(floor(pin_1.xz)) - (c_40 * 16)) - ivec2(2));
                        if ((_e1143.lvl == 0)) {
                            local_29 = !(xface);
                        } else {
                            local_29 = false;
                        }
                        bool _e1261 = local_29;
                        if (_e1261) {
                            local_30 = !(zface);
                        } else {
                            local_30 = false;
                        }
                        bool _e1266 = local_30;
                        if (_e1266) {
                            local_31 = (square > 0.5);
                        } else {
                            local_31 = false;
                        }
                        bool _e1272 = local_31;
                        if (_e1272) {
                            local_32 = all(greaterThanEqual(fc_1, ivec2(0)));
                        } else {
                            local_32 = false;
                        }
                        bool _e1280 = local_32;
                        if (_e1280) {
                            local_33 = all(lessThan(fc_1, ivec2(4)));
                        } else {
                            local_33 = false;
                        }
                        bool _e1288 = local_33;
                        if (_e1288) {
                            float _e1289 = age;
                            uint flick_2 = uint((max((0.4 - _e1289), 0.0) * 30.0));
                            uint _e1303 = pcg((flick_2 + 1958u));
                            uint _e1305 = pcg((uint(c_40.y) ^ _e1303));
                            uint _e1307 = pcg((uint(c_40.x) ^ _e1305));
                            if ((((_e1307 >> uint((fc_1.x + (4 * fc_1.y)))) & 1u) == 1u)) {
                                float _e1320 = fq.x;
                                float _e1322 = fq.y;
                                float near_3 = (1.0 - smoothstep(0.12, 0.35, max(_e1320, _e1322)));
                                vec3 _e1329 = o;
                                float _e1336 = age;
                                float _e1341 = age;
                                o = mix(_e1329, vec3(0.74, 0.9, 1.0), ((((0.55 * near_3) * smoothstep(0.0, 0.06, _e1336)) * (1.0 - smoothstep(0.8, 1.9, _e1341))) * fin_k));
                            }
                        }
                    }
                    vec2 _e1352 = q;
                    vec2 e2_2 = (vec2(0.5) - abs((fract(_e1352) - vec2(0.5))));
                    vec2 _e1361 = fq;
                    vec2 hw_5 = max(vec2(0.04), (0.75 * _e1361));
                    float _e1368 = fq.x;
                    float _e1369 = ul_cov(e2_2.x, hw_5.x, _e1368);
                    float _e1373 = fq.y;
                    float _e1374 = ul_cov(e2_2.y, hw_5.y, _e1373);
                    float _e1377 = fq.x;
                    float _e1379 = fq.y;
                    float grid_3 = (max(_e1369, _e1374) * (1.0 - smoothstep(0.1, 0.28, max(_e1377, _e1379))));
                    float _e1389 = age;
                    lines = (((grid_3 * 0.5) * exp((-(_e1389) / 0.5))) * fade_1);
                    if (!(xface)) {
                        local_34 = zface;
                    } else {
                        local_34 = true;
                    }
                    bool _e1400 = local_34;
                    if (_e1400) {
                        float ey = abs((lp_1.y - (4.0 * roundEven((lp_1.y * 0.25)))));
                        float _e1410 = lines;
                        float _e1417 = ul_cov(ey, max(0.07, (0.8 * f3_.y)), f3_.y);
                        float _e1427 = age;
                        lines = max(_e1410, ((((_e1417 * (1.0 - smoothstep(0.5, 1.3, f3_.y))) * 0.8) * exp((-(_e1427) / 0.8))) * fade_1));
                    }
                }
                float _e1435 = flare;
                float _e1440 = fl;
                float lw_2 = max(1.0, ((1.6 + (2.4 * _e1435)) * _e1440));
                float _e1444 = fl;
                float l1_ = max(1.0, (1.5 * _e1444));
                float _e1449 = d;
                float _e1456 = fl;
                float _e1457 = ul_cov(abs((_e1449 - (0.5 * lw_2))), (0.5 * lw_2), _e1456);
                front_1 = _e1457;
                float _e1459 = d;
                float _e1460 = vf;
                d1_ = (_e1459 - (0.16 * _e1460));
                float _e1465 = d;
                float _e1466 = vf;
                d2_ = (_e1465 - (0.42 * _e1466));
                if (!(fin_1)) {
                    float _e1474 = ul_scan_r((_e22 - 0.16));
                    d1_ = (_e1474 - rq);
                    float _e1478 = ul_scan_r((_e22 - 0.42));
                    d2_ = (_e1478 - rq);
                }
                float _e1480 = front_1;
                float _e1481 = d1_;
                float _e1488 = fl;
                float _e1489 = ul_cov(abs((_e1481 - (0.5 * l1_))), (0.5 * l1_), _e1488);
                front_1 = max(_e1480, (0.5 * _e1489));
                float _e1493 = front_1;
                float _e1494 = d2_;
                float _e1501 = fl;
                float _e1502 = ul_cov(abs((_e1494 - (0.5 * l1_))), (0.5 * l1_), _e1501);
                front_1 = max(_e1493, (0.28 * _e1502));
                float _e1506 = dg;
                float _e1511 = flare;
                glow_1 = ((exp((min(_e1506, 0.0) / ahead)) * (0.32 + (0.4 * _e1511))) * smoothstep(0.0, UL_SCAN_T0_, _e22));
                float _e1522 = age;
                if ((_e1522 >= 0.0)) {
                    float _e1525 = age;
                    glow_1 = (0.42 * exp((-(_e1525) / 0.2)));
                }
                vec3 _e1532 = o;
                float _e1534 = glow_1;
                vec3 _e1539 = o;
                o = (_e1532 + (((UL_SCAN_COL * _e1534) * fin_k) * (vec3(1.0) - _e1539)));
                vec3 _e1543 = o;
                float _e1545 = lines;
                o = mix(_e1543, UL_SCAN_COL, ((_e1545 * square) * fin_k));
                vec3 _e1549 = o;
                float _e1554 = front_1;
                o = mix(_e1549, vec3(0.92, 0.98, 1.0), ((0.86 * _e1554) * fin_k));
            }
            float ring_1 = max(abs(((floor(pin_1.x) + 0.5) - _e68.x)), abs(((floor(pin_1.z) + 0.5) - _e68.y)));
            if ((ring_1 < 7.5)) {
                local_35 = (_e22 < 1.2);
            } else {
                local_35 = false;
            }
            bool _e1581 = local_35;
            if (_e1581) {
                float x_20 = (_e22 / UL_SCAN_T0_);
                float at_6 = (8.0 * (1.0 - (x_20 * x_20)));
                if ((x_20 < 1.0)) {
                    a_1 = (((0.35 + (0.5 * x_20)) * clamp((1.0 - abs(((ring_1 + 0.5) - at_6))), 0.0, 1.0)) + (0.25 * clamp((1.0 - abs((((ring_1 + 0.5) - at_6) - 3.0))), 0.0, 1.0)));
                }
                float _e1617 = a_1;
                a_1 = (_e1617 + ((ring_1 < 1.5) ? (smoothstep(0.75, 1.0, x_20) * exp((-(max((_e22 - UL_SCAN_T0_), 0.0)) / 0.22))) : 0.0));
                vec3 _e1635 = o;
                float _e1640 = a_1;
                o = mix(_e1635, vec3(0.92, 0.98, 1.0), (clamp(_e1640, 0.0, 1.0) * smoothstep(0.0, 0.1, _e22)));
            }
            if (fin_1) {
                local_36 = (ring_1 < 24.5);
            } else {
                local_36 = false;
            }
            bool _e1652 = local_36;
            if (_e1652) {
                float te_4 = (_e22 - UL_FIN_SEAT);
                float a_28 = (((smoothstep(-0.3, 0.0, te_4) * exp((-(max(te_4, 0.0)) / 0.25))) * exp((-(ring_1) * ((te_4 < 0.0) ? 0.5 : 0.2)))) * (1.0 - smoothstep(0.5, 1.0, te_4)));
                vec3 _e1680 = o;
                o = mix(_e1680, vec3(0.92, 0.98, 1.0), (0.9 * a_28));
            }
            float side_12 = float((16 << uint(_e1143.lvl)));
            vec2 f_24 = (pin_1.xz - (floor((pin_1.xz / vec2(side_12))) * side_12));
            vec2 ed_3 = min(f_24, (vec2(side_12) - f_24));
            vec2 lod_5 = (vec2(1.0) - smoothstep(vec2((side_12 / 8.0)), vec2((side_12 / 3.0)), f3_.xz));
            float _e1721 = ul_cov(ed_3.x, max(0.1, (0.8 * f3_.x)), f3_.x);
            float bx = (_e1721 * lod_5.x);
            float _e1731 = ul_cov(ed_3.y, max(0.1, (0.8 * f3_.z)), f3_.z);
            float bz = (_e1731 * lod_5.y);
            edge = max(bx, bz);
            if (xface) {
                edge = bz;
            } else {
                if (zface) {
                    edge = bx;
                }
            }
            float _e1736 = edge;
            edge = (_e1736 * square);
            float _e1738 = edge;
            if ((_e1738 > 0.0)) {
                if (last) {
                    bs = (((0.26 + (0.54 * exp((-(max((_e22 - UL_SCAN_T0_), 0.0)) / 0.5)))) * smoothstep(0.0, UL_SCAN_T0_, _e22)) * (1.0 - smoothstep(32.65, 33.850002, _e22)));
                } else {
                    if ((_e22 >= _e772.back)) {
                        bs = (0.9 * (1.0 - smoothstep(0.1, 0.7, (_e22 - _e772.back))));
                    } else {
                        float _e1778 = age;
                        if ((_e1778 >= 0.0)) {
                            float _e1781 = age;
                            float lit_5 = exp((-(_e1781) / 0.35));
                            float stay = mix(0.2, 0.07, smoothstep(100.0, 700.0, rc_2));
                            bs = mix(stay, 0.9, max(lit_5, smoothstep(-1.8, -1.1999999, (_e22 - _e772.out_))));
                            white = (0.75 * lit_5);
                        }
                    }
                }
                if (fin_1) {
                    float _e1804 = age;
                    local_37 = (_e1804 >= 0.0);
                } else {
                    local_37 = false;
                }
                bool _e1808 = local_37;
                if (_e1808) {
                    float _e1809 = age;
                    float lit_6 = exp((-(_e1809) / 0.3));
                    hold = (0.24 * (1.0 - smoothstep(200.0, 330.0, rc_2)));
                    if ((_e1143.lvl == 0)) {
                        local_38 = (rc_2 < 330.0);
                    } else {
                        local_38 = false;
                    }
                    bool _e1830 = local_38;
                    if (_e1830) {
                        bool _e1831 = ul_real(c_40);
                        bool _e1841 = ul_real((c_40 + ivec2(((f_24.x < 8.0) ? -1 : 1), 0)));
                        bool nx = (_e1841 != _e1831);
                        bool _e1852 = ul_real((c_40 + ivec2(0, ((f_24.y < 8.0) ? -1 : 1))));
                        bool nz = (_e1852 != _e1831);
                        if (!(last)) {
                            if (nx) {
                                if (!(zface)) {
                                    if (!(xface)) {
                                        local_42 = (bx >= bz);
                                    } else {
                                        local_42 = false;
                                    }
                                    bool _e1867 = local_42;
                                    local_41 = _e1867;
                                } else {
                                    local_41 = true;
                                }
                                bool _e1869 = local_41;
                                local_40 = _e1869;
                            } else {
                                local_40 = false;
                            }
                            bool _e1871 = local_40;
                            local_39 = _e1871;
                        } else {
                            local_39 = true;
                        }
                        bool _e1873 = local_39;
                        if (!(_e1873)) {
                            if (nz) {
                                if (!(xface)) {
                                    if (!(zface)) {
                                        local_46 = (bz > bx);
                                    } else {
                                        local_46 = false;
                                    }
                                    bool _e1887 = local_46;
                                    local_45 = _e1887;
                                } else {
                                    local_45 = true;
                                }
                                bool _e1889 = local_45;
                                local_44 = _e1889;
                            } else {
                                local_44 = false;
                            }
                            bool _e1891 = local_44;
                            local_43 = _e1891;
                        } else {
                            local_43 = true;
                        }
                        bool _e1893 = local_43;
                        if (_e1893) {
                            hold = 0.88;
                        }
                    }
                    float _e1895 = bs;
                    float _e1898 = hold;
                    bs = max(_e1895, (max((0.9 * lit_6), (_e1898 * (1.0 - smoothstep(-0.03, 0.02, swp_av)))) * fin_k));
                    white = (0.75 * lit_6);
                }
                vec3 _e1910 = o;
                float _e1916 = white;
                float _e1918 = bs;
                float _e1919 = edge;
                o = mix(_e1910, mix(UL_GRID_COL, vec3(0.92, 0.98, 1.0), _e1916), (_e1918 * _e1919));
            }
            if (sweeping) {
                local_47 = (rq < UL_SWP_FAR);
            } else {
                local_47 = false;
            }
            bool _e1927 = local_47;
            if (_e1927) {
                float _e1928 = block_y();
                float dep_2 = clamp(((_e1928 + 1.0) - lp_1.y), 0.0, 400.0);
                if (!(xface)) {
                    local_48 = zface;
                } else {
                    local_48 = true;
                }
                bool wallf = local_48;
                float hole = (1.0 - smoothstep(210.0, 270.0, rq));
                pour = dep_2;
                if (wallf) {
                    pour = (4.0 * floor(((dep_2 * 0.25) + 0.01)));
                }
                float _e1954 = pour;
                pour = min((_e1954 / mix(900.0, UL_SWP_DOWN, hole)), UL_SWP_POUR);
                if (wallf) {
                    local_49 = (dep_2 > 0.5);
                } else {
                    local_49 = false;
                }
                bool _e1966 = local_49;
                if (_e1966) {
                    local_50 = (hole > 0.5);
                } else {
                    local_50 = false;
                }
                bool poured = local_50;
                float fark_1 = (1.0 - smoothstep(900.0, UL_SWP_FAR, rq));
                float _e1978 = ul_swp_at(rq);
                float _e1980 = pour;
                float ag_1 = ((sw_3 - _e1978) - _e1980);
                float _e1982 = pour;
                float av_1 = (swp_av - _e1982);
                float _e1994 = ul_h(_e1143.q.x, _e1143.q.y, (50u + uint(_e1143.lvl)));
                float back_2 = ((av_1 - UL_SWP_HOLD) - (0.25 * _e1994));
                if ((av_1 >= 0.0)) {
                    local_51 = (back_2 < 0.6);
                } else {
                    local_51 = false;
                }
                bool _e2005 = local_51;
                if (_e2005) {
                    if ((back_2 < 0.0)) {
                        q_1 = lp_1.xz;
                        fq_1 = f3_.xz;
                        if (xface) {
                            q_1 = lp_1.zy;
                            fq_1 = f3_.zy;
                        } else {
                            if (zface) {
                                q_1 = lp_1.xy;
                                fq_1 = f3_.xy;
                            }
                        }
                        vec2 _e2018 = q_1;
                        vec2 e2_3 = (vec2(0.5) - abs((fract(_e2018) - vec2(0.5))));
                        vec2 _e2027 = fq_1;
                        vec2 hw_6 = max(vec2(0.05), (0.75 * _e2027));
                        float _e2034 = fq_1.x;
                        float _e2035 = ul_cov(e2_3.x, hw_6.x, _e2034);
                        float _e2039 = fq_1.y;
                        float _e2040 = ul_cov(e2_3.y, hw_6.y, _e2039);
                        float _e2043 = fq_1.x;
                        float _e2045 = fq_1.y;
                        lines_1 = (max(_e2035, _e2040) * (1.0 - smoothstep(0.1, 0.28, max(_e2043, _e2045))));
                        if (wallf) {
                            float ey_1 = abs((lp_1.y - (4.0 * roundEven((lp_1.y * 0.25)))));
                            float _e2063 = lines_1;
                            float _e2070 = ul_cov(ey_1, max(0.08, (0.8 * f3_.y)), f3_.y);
                            lines_1 = max(_e2063, (_e2070 * (1.0 - smoothstep(0.5, 1.3, f3_.y))));
                        }
                        float _e2080 = luminance(col_4.xyz);
                        float lum_1 = clamp((_e2080 * 1.8), 0.0, 1.0);
                        holo = mix(vec3(0.01, 0.055, 0.045), vec3(0.3, 0.84, 0.54), (lum_1 * (0.35 + (0.65 * lum_1))));
                        vec3 _e2099 = holo;
                        float _e2100 = lines_1;
                        float _e2104 = edge;
                        holo = mix(_e2099, ok_hi, max(((0.6 * _e2100) * square), (0.95 * _e2104)));
                        if (!(wallf)) {
                            vec2 mid_2 = ((floor((pin_1.xz / vec2(16.0))) * 16.0) + vec2(8.0));
                            float _e2122 = ul_swp_at(length((mid_2 - _e68)));
                            float ap_2 = (sw_3 - _e2122);
                            float pool = ((exp((-(length((pin_1.xz - mid_2))) / 3.2)) * smoothstep(0.0, 0.03, ap_2)) * (1.0 - smoothstep(0.3, 0.52, ap_2)));
                            vec3 _e2141 = holo;
                            holo = mix(_e2141, vec3(1.0), ((0.85 * pool) * (1.0 - smoothstep(0.4, 1.4, max(f3_.x, f3_.z)))));
                        }
                        vec3 _e2156 = o;
                        vec3 _e2157 = holo;
                        o = mix(_e2156, _e2157, ((0.92 * smoothstep(0.0, 0.03, av_1)) * fark_1));
                    } else {
                        vec3 _e2165 = o;
                        vec3 _e2176 = o;
                        o = (_e2165 + ((((ok_hi * 0.5) * exp((-(back_2) / 0.07))) * fark_1) * (vec3(1.0) - _e2176)));
                        vec3 _e2180 = o;
                        float _e2182 = edge;
                        o = mix(_e2180, UL_OK_COL, (((0.8 * _e2182) * (1.0 - smoothstep(0.0, 0.5, back_2))) * fark_1));
                    }
                }
                glow_2 = (0.5 * exp((ag_1 / 0.03)));
                if ((ag_1 >= 0.0)) {
                    if (poured) {
                        front_2 = exp((-(ag_1) / 0.04));
                    } else {
                        float lw_3 = (max(1.5, (2.5 * fr_1)) * (1.0 + (rq / 200.0)));
                        float _e2216 = ul_swp_v(rq);
                        float _e2224 = ul_cov(abs(((ag_1 * _e2216) - (0.5 * lw_3))), (0.5 * lw_3), fr_1);
                        front_2 = _e2224;
                    }
                    glow_2 = ((0.6 * exp((-(ag_1) / 0.06))) + (0.12 * exp((-(ag_1) / 0.3))));
                }
                float _e2238 = glow_2;
                glow_2 = (_e2238 + ((0.55 * exp((-(rq) / 26.0))) * exp((-(sw_3) / 0.18))));
                vec3 _e2251 = o;
                float _e2257 = glow_2;
                vec3 _e2264 = o;
                o = (_e2251 + (((mix(UL_OK_COL, vec3(1.0), 0.35) * min(_e2257, 0.9)) * fark_1) * (vec3(1.0) - _e2264)));
                vec3 _e2268 = o;
                float _e2269 = front_2;
                o = mix(_e2268, ok_hi, ((0.95 * _e2269) * fark_1));
            }
        }
    }
    bool _e2276 = gone;
    if (_e2276) {
        vec4 _e2279 = ulv_void(dir_5, in_.position.xy, _e22);
        o = _e2279.xyz;
        behind = _e2279.w;
    } else {
        float _e2282 = level_k;
        if ((_e2282 > 0.0)) {
            float _e2287 = reach;
            local_52 = (_e2287 > 100000000.0);
        } else {
            local_52 = false;
        }
        bool _e2291 = local_52;
        if (_e2291) {
            vec3 _e2292 = o;
            vec4 _e2295 = ulv_void(dir_5, in_.position.xy, _e22);
            float _e2297 = level_k;
            o = mix(_e2292, _e2295.xyz, _e2297);
        }
    }
    if ((_e22 < 1.5)) {
        float m2_5 = max(dot(dir_5.xz, dir_5.xz), 1e-6);
        float s_26 = (dot((_e68 - lcam_3.xz), dir_5.xz) / m2_5);
        if ((s_26 > 0.0)) {
            float _e2315 = reach;
            local_53 = (s_26 < _e2315);
        } else {
            local_53 = false;
        }
        bool _e2318 = local_53;
        if (_e2318) {
            float _e2323 = block_y();
            float y_4 = (((lcam_3.y + (dir_5.y * s_26)) - _e2323) - 1.0);
            float top_7 = (60.0 * smoothstep(0.0, UL_SCAN_T0_, _e22));
            if ((y_4 > 0.0)) {
                local_54 = (y_4 < top_7);
            } else {
                local_54 = false;
            }
            bool _e2338 = local_54;
            if (_e2338) {
                float fw_4 = (s_26 * _e62);
                float e_13 = (length(((lcam_3.xz + (dir_5.xz * s_26)) - _e68)) * sqrt(m2_5));
                float k_33 = (1.0 - (y_4 / top_7));
                float _e2355 = ul_cov(e_13, max(0.14, (0.8 * fw_4)), fw_4);
                float a_29 = (((_e2355 * k_33) * sqrt(k_33)) * (1.0 - smoothstep(0.55, 1.5, _e22)));
                vec3 _e2365 = o;
                o = mix(_e2365, vec3(0.92, 0.98, 1.0), (0.9 * a_29));
            }
        }
    }
    if ((_e22 > 2.6)) {
        local_55 = (_e22 < 4.2);
    } else {
        local_55 = false;
    }
    bool _e2382 = local_55;
    if (_e2382) {
        float e_14 = smoothstep(2.6, UL_SCAN, _e22);
        hz = ((((e_14 * e_14) * e_14) * exp((-(max((_e22 - UL_SWEEP0_), 0.0)) / 0.18))) * (1.0 - smoothstep(3.7, 4.2, _e22)));
    } else {
        if (fin_1) {
            local_56 = (_e22 < 37.85);
        } else {
            local_56 = false;
        }
        bool _e2408 = local_56;
        if (_e2408) {
            float e_15 = smoothstep(UL_FIN, UL_FIN_GO, _e22);
            hz = (((e_15 * e_15) * exp((-(max((_e22 - UL_FIN_GO), 0.0)) / 0.22))) * (1.0 - smoothstep(37.35, 37.85, _e22)));
        }
    }
    float _e2428 = hz;
    if ((_e2428 > 0.0)) {
        float k_34 = hz;
        float y_5 = (dir_5.y / (0.007 + (0.006 * k_34)));
        float _e2438 = reach;
        float _e2458 = reach;
        float a_30 = (((k_34 * smoothstep(150.0, 700.0, _e2438)) * ((0.45 * exp((-(y_5) * y_5))) + (0.2 * exp((-(abs(dir_5.y)) / 0.06))))) * ((_e2458 > 100000000.0) ? 1.0 : 0.6));
        vec3 _e2465 = o;
        o = mix(_e2465, vec3(0.95, 0.985, 1.0), clamp(a_30, 0.0, 1.0));
    }
    if (sweeping) {
        local_57 = (sw_3 > 1.55);
    } else {
        local_57 = false;
    }
    bool _e2477 = local_57;
    if (_e2477) {
        float k_35 = (smoothstep(1.55, UL_SWP_RUN, sw_3) * (1.0 - smoothstep(2.1499999, 2.9499998, sw_3)));
        float y_6 = (dir_5.y / 0.008);
        vec3 _e2490 = o;
        float _e2498 = reach;
        o = mix(_e2490, mix(UL_OK_COL, vec3(1.0), 0.5), clamp((((0.75 * k_35) * smoothstep(300.0, 1200.0, _e2498)) * exp((-(y_6) * y_6))), 0.0, 1.0));
    }
    if (fin_1) {
        local_58 = (_e22 < UL_FIN_OUT);
    } else {
        local_58 = false;
    }
    bool _e2514 = local_58;
    if (_e2514) {
        bool _e2515 = gone;
        if (!(_e2515)) {
            vec3 _e2517 = o;
            float _e2518 = reach;
            vec3 _e2521 = ulv_sign_over(_e2517, dir_5, _e2518, in_.position.xy, _e22);
            o = _e2521;
        }
        float _e2522 = reach;
        float _e2523 = ul_fin_wall(lcam_3, _e68, dir_5, _e2522, _e62, _e22);
        vec3 _e2524 = o;
        o = mix(_e2524, vec3(0.92, 0.98, 1.0), _e2523);
    }
    if (sweeping) {
        float _e2530 = reach;
        vec2 _e2531 = ul_swp_wall(lcam_3, _e68, dir_5, _e2530, _e62, sw_3);
        vec3 _e2532 = o;
        o = mix(_e2532, mix(UL_OK_COL, vec3(1.0), (0.25 + (0.6 * _e2531.y))), _e2531.x);
        float _e2544 = reach;
        vec2 _e2545 = ul_swp_pillars(lcam_3, _e68, dir_5, _e2544, _e62, sw_3);
        vec3 _e2546 = o;
        o = mix(_e2546, mix(UL_OK_COL, vec3(1.0), (0.12 + (0.85 * _e2545.y))), _e2545.x);
    }
    float _e2558 = reach;
    UlHit _e2561 = ulf_fall(dir_5, _e2558, (_e9 ? 1000000000.0 : dist_4), _e22);
    if ((_e2561.a > 0.0)) {
        vec3 _e2565 = o;
        o = mix(_e2565, _e2561.col, _e2561.a);
    }
    float _e2569 = reach;
    float _e2572 = behind;
    UlHit _e2574 = ulv_plates(dir_5, min(min(_e2569, _e2561.d), _e2572), _e22);
    if ((_e2574.a > 0.0)) {
        vec3 _e2578 = o;
        o = mix(_e2578, _e2574.col, _e2574.a);
    }
    vec3 _e2582 = o;
    _fs2p_location0 = vec4(_e2582, 1.0);
    return;
}

