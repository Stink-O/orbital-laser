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
struct WePt {
    vec3 p;
    vec3 t;
};
struct WeMnd {
    vec3 at;
    float h;
    float dome;
    vec3 dome_at;
    int arch;
};
struct WeHit {
    float d;
    vec3 p;
    vec3 n;
    uint mat;
    float glow;
    float b;
    uint blk;
    uint face;
    vec2 uv;
    float ao;
    float sh;
    float mouth;
    float tone;
    vec3 ns;
    float inside;
};
struct WbFr {
    vec3 p;
    vec3 x;
    vec3 y;
    vec3 z;
    vec3 k;
};
struct WbCtx {
    uint kind;
    int id;
    vec3 o;
    vec3 x;
    vec3 y;
    vec3 z;
    vec2 k;
    vec4 a;
    vec3 lo;
    vec3 hi;
};
struct WbV {
    float t;
    vec3 n;
    vec3 c;
    uint v;
};
struct WbPc {
    vec3 a;
    vec3 b;
    float sa;
    float sb;
};
struct WbLt {
    vec3 L;
    vec3 sunc;
    vec3 amb;
    vec3 haze;
    float day;
};
struct WeOut {
    vec4 c;
    vec4 e;
};
struct WefLight {
    vec3 fog;
    vec3 sunc;
    vec3 amb;
    vec3 haze;
    vec3 L;
    float day;
};
struct WefHk {
    vec3 H;
    uint k;
    float ab;
    float ai;
    float sb;
    float bs;
    float tout;
    float tin;
    float climb;
    vec2 reach;
    float dome;
    float fade;
};
struct WeHalf {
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
const float WE_R = 34.0;
const float WE_LEN = 1836.0;
const float WE_SPAN = 260.0;
const float WE_APEX = 250.0;
const float WE_SIGN = 420.0;
const float WE_SIGN_T0_ = 0.0;
const float WE_V_SIGN = 30.0;
const float WE_SIGN_T = 8.5;
const float WE_MOUND_R = 25.0;
const float WE_MOUND_H = 9.0;
const float WE_DOME_T0_ = 7.5;
const float WE_DOME_LEAD = 1.5;
const float WE_DOME_R = 45.0;
const float WE_DOME_H = 10.0;
const float WE_BREACH = 9.0;
const float WE_BELLOW0_ = 12.5;
const float WE_BELLOW1_ = 14.5;
const float WE_BITE = 19.0;
const float WE_TAIL_OUT = 27.0;
const float WE_TAIL_IN = 31.0;
const float WE_SINK0_ = 31.0;
const float WE_SINK1_ = 40.0;
const float WE_LEN_S = 46.0;
const float WE_RUN_TURN = 67.6;
const float WE_RUN_DEPTH = 80.0;
const float WE_RUN_MIN = 160.0;
const float WE_RUN_MAX = 600.0;
const float WE_LOOP_D = 40.0;
const float WE_LOOP_R = 50.0;
const float WE_LOOP_ALPHA = 1.0471976;
const float WE_LOOP_LEN = 446.51913;
const uint WE_ARCS_MAX = 6u;
const uint WE_T_COUNT = 0u;
const uint WE_T_MAGIC = 1u;
const uint WE_T_SIGN = 2u;
const uint WE_T_LEN = 4u;
const uint WE_T_T0_ = 5u;
const uint WE_T_V0_ = 6u;
const uint WE_A0_ = 16u;
const uint WE_AW = 48u;
const uint WE_R_FROM = 0u;
const uint WE_R_TO = 3u;
const uint WE_R_APEX = 6u;
const uint WE_R_LEN = 7u;
const uint WE_R_S = 8u;
const uint WE_R_RUN = 9u;
const uint WE_R_LOOP = 9u;
const uint WE_R_TOUT = 11u;
const uint WE_R_VOUT = 12u;
const uint WE_R_TIN = 13u;
const uint WE_R_VIN = 14u;
const uint WE_R_H0_ = 15u;
const uint WE_R_H1_ = 16u;
const uint WE_R_HC = 17u;
const uint WE_R_HV = 18u;
const uint WE_R_TH = 19u;
const uint WE_TN = 16u;
const uint WE_R_RUN_LEN = 36u;
const uint WE_R_RUN_DIVE = 37u;
const uint WE_R_RUN_LAND = 38u;
const uint WE_R_RUN_Y = 39u;
const uint WE_R_RUN_T = 40u;
const uint WE_R_RUN_V = 41u;
const uint WE_PATH_END = 512u;
const uint WE_BODY_T = 512u;
const uint WE_FX_T = 2048u;
const uint WE_LAND_T = 8192u;
const uint WE_DBG_T = 16384u;
const uint WE_EYE_T = 8704u;
const float WE_MISS = 1000000000.0;
const float WB_L = 17.0;
const float WB_HEAD = 58.0;
const float WB_HINGE = 40.0;
const float WB_RT = 17.0;
const float WB_RC = 27.5;
const float WB_RB = 37.5;
const float WB_NP = 12.0;
const float WB_NECK = 240.0;
const float WB_LOOK_MAX = 0.9;
const float WB_PET_L = 46.0;
const float WB_PET_R = 29.0;
const float WB_PHI_SHUT = -0.52;
const float WB_PHI_OPEN = 0.95;
const float WB_PHI_GAPE = 1.32;
const float WB_STRIP_B = 210.0;
const float WB_LOD = 400.0;
const float WB_SWAY = 4.5;
const float WB_HEAVE = 2.5;
const float WB_PERI = 2.0;
const vec3 WB_TEAL = vec3(0.1, 0.75, 0.8);
const vec3 WB_SOUL = vec3(0.25, 0.85, 1.6);
const uint WB_M_PLATE = 0u;
const uint WB_M_JOINT = 1u;
const uint WB_M_SCULK = 2u;
const uint WB_M_TOOTH = 3u;
const uint WB_M_GUM = 4u;
const uint WB_M_PETAL = 5u;
const uint WB_M_PETAL_IN = 6u;
const uint WB_M_THROAT = 7u;
const uint WB_M_LAND = 8u;
const uint WB_B_TILES = 0u;
const uint WB_B_COBBLED = 1u;
const uint WB_B_PBLACK = 2u;
const uint WB_B_DBRICKS = 3u;
const uint WB_B_PBBRICKS = 4u;
const uint WB_B_CRACKED = 5u;
const uint WB_B_TUFF = 6u;
const uint WB_B_SCULK = 7u;
const uint WB_B_DEEPSLATE = 8u;
const uint WB_B_BONE = 9u;
const uint WB_B_CALCITE = 10u;
const uint WB_B_DRIP = 11u;
const uint WB_B_GRASS = 13u;
const uint WB_B_DIRT = 14u;
const uint WB_B_LEAVES = 15u;
const uint WB_B_LOG = 16u;
const uint WB_B_BLACK = 17u;
const uint WB_B_BASALT = 18u;
const uint WB_B_CHISEL = 19u;
const uint WB_B_PDEEP = 20u;
const uint WB_NB = 22u;
const uint WB_BK0_ = 4u;
const uint WB_BKW = 12u;
const uint WB_NPC = 22u;
const float WB_TNA = 108.0;
const bool WE_STANDIN_MOUND = false;
const vec2 WEF_TEST_CATCH = vec2(-1.0, -1.0);
const float WEF_WIND = 1.0;
const float WEF_DETAIL = 1.0;
const float WEF_SHUT_D = 0.3;
const uint WEF_W_CAUGHT = 0u;
const uint WEF_W_SPIT = 1u;
const uint WEF_W_END = 2u;
const uint WEF_HF = 16u;
const uint WEF_BK = 1024u;
const uint WEF_B_DIRT = 0u;
const uint WEF_B_COARSE = 1u;
const uint WEF_B_GRASS = 2u;
const uint WEF_B_STONE = 3u;
const uint WEF_B_COBBLE = 4u;
const uint WEF_B_DEEP = 5u;
const uint WEF_B_GRAVEL = 6u;
const uint WEF_B_SAND = 7u;
const uint WEF_B_LOG = 8u;
const uint WEF_B_LEAVES = 12u;
const uint WEF_B_IRON = 16u;
const uint WEF_B_DIAMOND = 17u;
const uint WEF_B_SCULK = 18u;
const float WEF_G = 26.0;
const float WEF_AMOUNT = 0.5;
const float WEF_FALL = 32.0;
const float WEF_LIFE = 16.0;
const uint WEF_NB = 90u;
const uint WEF_NI = 48u;
const uint WEF_SRC = 20u;
const uint WEF_NP = 10u;
const uint WEF_NC = 14u;
const uint WEP_T = 20480u;
const uint WEP_HK = 54544u;
const uint WEP_HKS = 232u;
const uint WEP_LEN = 60112u;
const uint WEP_SRC = 16u;
const uint WEP_SUP = 272u;
const uint WEP_GRP = 1040u;
const uint WEP_PC = 5136u;
const uint WEP_W = 12u;
const uint WEP_EV = 54288u;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uniform sampler2D _group_0_binding_8_fs;

uniform sampler2D _group_0_binding_10_fs;

vec3 we_o = vec3(0.0);

vec2 we_sdir = vec2(0.0);

float wb_ready = -1000000000.0;

bool wb_ok = false;

uint wb_n = 0u;

float wb_sh = 0.0;

float wb_s0_[6] = float[6](0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

float wb_s1_[6] = float[6](0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

vec3 wb_pl[6] = vec3[6](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));

vec3 wb_af[6] = vec3[6](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));

vec3 wb_at[6] = vec3[6](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));

vec4 wb_ad[6] = vec4[6](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

float wb_open = 0.0;

float wb_gape = 0.0;

float wb_alpha = 0.0;

vec3 wb_axis = vec3(0.0, 1.0, 0.0);

vec3 wb_pivot = vec3(0.0);

vec3 wb_ho = vec3(0.0);

vec3 wb_hx = vec3(0.0);

vec3 wb_psi = vec3(0.0);

float wb_glow = 0.0;

vec2 wb_strip_t = vec2(9.6, 14.0);

float wb_t = 0.0;

int wb_z = 0;

uint wb_zu = 0u;

float wb_ready_l = -1000000000.0;

float wb_ready_h = -1000000000.0;

vec3 wb_lho = vec3(0.0);

vec3 wb_lhx = vec3(0.0);

vec2 wb_span = vec2(0.0);

WeMnd wef_m = WeMnd(vec3(0.0), 0.0, 0.0, vec3(0.0), 0);

vec2 wef_hd = vec2(0.0);

bool wef_full = false;

int wef_ok = 0;

vec2 wef_px = vec2(0.0);

uniform sampler2D _group_0_binding_6_fs;

uniform sampler2D _group_0_binding_7_fs;

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

float we_h2f(uint h) {
    float sg = (((h & 32768u) != 0u) ? -1.0 : 1.0);
    uint e_10 = ((h >> 10u) & 31u);
    float m_20 = float((h & 1023u));
    if ((e_10 == 0u)) {
        return ((sg * m_20) * 5.9604645e-8);
    }
    if ((e_10 == 31u)) {
        return (sg * 65504.0);
    }
    return ((sg * (1.0 + (m_20 / 1024.0))) * exp2((float(e_10) - 15.0)));
}

vec2 we_unpackh(uint w) {
    float _e3 = we_h2f((w & 65535u));
    float _e6 = we_h2f((w >> 16u));
    return vec2(_e3, _e6);
}

vec2 we_unpacks(uint w_1) {
    return clamp((vec2(float((int((w_1 << 16u)) >> 16u)), float((int(w_1) >> 16u))) / vec2(32767.0)), vec2(-1.0), vec2(1.0));
}

uint md_len() {
    uvec2 d_14 = uvec2(textureSize(_group_0_binding_5_fs, 0).xy);
    uvec4 _e10 = texelFetch(_group_0_binding_5_fs, ivec2(0, (int(d_14.y) - 1)), 0);
    return _e10.x;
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
    float n_11 = _group_0_binding_4_fs.view_params.x;
    float f_12 = _group_0_binding_4_fs.view_params.y;
    return ((n_11 * f_12) / ((depth_1 * (f_12 - n_11)) + n_11));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_37 = (_e16 * ndc);
    return (p_37.xyz / vec3(p_37.w));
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
    vec3 lo_6 = (c_1 / vec3(12.92));
    vec3 hi_6 = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi_6, lo_6, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_7 = (c_2 * 12.92);
    vec3 hi_7 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_7, lo_7, lessThanEqual(c_2, vec3(0.0031308)));
}

float tune_knob(uint slot, float d) {
    bool local_5 = false;
    bool local_6 = false;
    uint _e2 = md_len();
    if (!((_e2 < 17u))) {
        uint _e10 = md_at((_e2 - 1u));
        local_5 = (_e10 != 1414876741u);
    } else {
        local_5 = true;
    }
    bool _e14 = local_5;
    if (!(_e14)) {
        local_6 = (slot >= TUNE_SLOTS);
    } else {
        local_6 = true;
    }
    bool _e21 = local_6;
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
    int i_75 = int((_e5 + 0.5));
    if ((i_75 <= 0)) {
        return c_3;
    }
    switch(i_75) {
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
    vec2 i_76 = floor(p_2);
    vec2 f_13 = fract(p_2);
    vec2 u_12 = ((f_13 * f_13) * (vec2(3.0) - (2.0 * f_13)));
    float _e10 = hash21_(i_76);
    float _e15 = hash21_((i_76 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_76 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_76 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_12.x), mix(_e20, _e25, u_12.x), u_12.y);
}

float fbm(vec2 p_3) {
    vec2 o_6 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_6);
    vec2 q2_1 = ((q1_ * 2.03) + o_6);
    vec2 q3_ = ((q2_1 * 2.03) + o_6);
    vec2 q4_ = ((q3_ * 2.03) + o_6);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_1);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_77 = floor(p_4);
    vec3 f_14 = fract(p_4);
    vec3 u_13 = ((f_14 * f_14) * (vec3(3.0) - (2.0 * f_14)));
    float _e10 = hash31_(i_77);
    float _e16 = hash31_((i_77 + vec3(1.0, 0.0, 0.0)));
    float a_20 = mix(_e10, _e16, u_13.x);
    float _e24 = hash31_((i_77 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_77 + vec3(1.0, 1.0, 0.0)));
    float b_30 = mix(_e24, _e30, u_13.x);
    float _e38 = hash31_((i_77 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_77 + vec3(1.0, 0.0, 1.0)));
    float c_34 = mix(_e38, _e44, u_13.x);
    float _e52 = hash31_((i_77 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_77 + vec3(1.0, 1.0, 1.0)));
    float d_15 = mix(_e52, _e58, u_13.x);
    return mix(mix(a_20, b_30, u_13.y), mix(c_34, d_15, u_13.y), u_13.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_27 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_12 = ((q_27 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_27);
    float _e22 = vnoise3_(r_12);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_19 = ((x * 747796405u) + 2891336453u);
    uint w_8 = (((s_19 >> ((s_19 >> 28u) + 4u)) ^ s_19) * 277803737u);
    return ((w_8 >> 22u) ^ w_8);
}

float fh21_(vec2 p_6) {
    uvec2 q_28 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_28.y);
    uint _e8 = pcg((q_28.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_29 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_29.z);
    uint _e9 = pcg((q_29.y ^ _e7));
    uint _e11 = pcg((q_29.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_78 = floor(p_8);
    vec2 f_15 = fract(p_8);
    vec2 u_14 = ((f_15 * f_15) * (vec2(3.0) - (2.0 * f_15)));
    float _e10 = fh21_(i_78);
    float _e15 = fh21_((i_78 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_78 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_78 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_14.x), mix(_e22, _e27, u_14.x), u_14.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_79 = floor(p_10);
    vec3 f_16 = fract(p_10);
    vec3 u_15 = ((f_16 * f_16) * (vec3(3.0) - (2.0 * f_16)));
    float _e10 = fh31_(i_79);
    float _e16 = fh31_((i_79 + vec3(1.0, 0.0, 0.0)));
    float a_21 = mix(_e10, _e16, u_15.x);
    float _e24 = fh31_((i_79 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_79 + vec3(1.0, 1.0, 0.0)));
    float b_31 = mix(_e24, _e30, u_15.x);
    float _e38 = fh31_((i_79 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_79 + vec3(1.0, 0.0, 1.0)));
    float c_35 = mix(_e38, _e44, u_15.x);
    float _e52 = fh31_((i_79 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_79 + vec3(1.0, 1.0, 1.0)));
    float d_16 = mix(_e52, _e58, u_15.x);
    return mix(mix(a_21, b_31, u_15.y), mix(c_35, d_16, u_15.y), u_15.z);
}

float ffbm3_(vec3 p_11) {
    float _e1 = fvnoise3_(p_11);
    float _e11 = fvnoise3_(((p_11 * 2.07) + vec3(5.1, 1.3, 7.7)));
    return ((0.62 * _e1) + (0.38 * _e11));
}

vec3 lava_ramp(float x_1) {
    vec3 c_4 = vec3(0.0);
    float h_16 = clamp(x_1, 0.0, 1.0);
    c_4 = mix(vec3(0.02, 0.0, 0.0), vec3(0.7, 0.05, 0.0), smoothstep(0.0, 0.3, h_16));
    vec3 _e15 = c_4;
    c_4 = mix(_e15, vec3(1.0, 0.38, 0.02), smoothstep(0.25, 0.55, h_16));
    vec3 _e24 = c_4;
    c_4 = mix(_e24, vec3(1.0, 0.85, 0.35), smoothstep(0.5, 0.8, h_16));
    vec3 _e33 = c_4;
    c_4 = mix(_e33, vec3(1.0, 1.0, 1.0), smoothstep(0.8, 1.0, h_16));
    vec3 _e42 = c_4;
    return _e42;
}

vec3 gold_ramp(float x_2) {
    vec3 c_5 = vec3(0.0);
    float h_17 = clamp(x_2, 0.0, 1.0);
    c_5 = mix(vec3(0.12, 0.05, 0.0), vec3(0.85, 0.45, 0.05), smoothstep(0.0, 0.3, h_17));
    vec3 _e15 = c_5;
    c_5 = mix(_e15, vec3(1.0, 0.82, 0.3), smoothstep(0.25, 0.6, h_17));
    vec3 _e24 = c_5;
    c_5 = mix(_e24, vec3(1.0, 0.98, 0.9), smoothstep(0.6, 1.0, h_17));
    vec3 _e33 = c_5;
    return _e33;
}

vec3 plasma_ramp(float x_3) {
    vec3 c_6 = vec3(0.0);
    float h_18 = clamp(x_3, 0.0, 1.0);
    c_6 = mix(vec3(0.0), vec3(0.35, 0.08, 0.6), smoothstep(0.05, 0.3, h_18));
    vec3 _e13 = c_6;
    c_6 = mix(_e13, vec3(0.3, 0.6, 2.2), smoothstep(0.25, 0.55, h_18));
    vec3 _e22 = c_6;
    c_6 = mix(_e22, vec3(1.2, 2.0, 3.0), smoothstep(0.5, 0.8, h_18));
    vec3 _e31 = c_6;
    c_6 = mix(_e31, vec3(4.0, 4.0, 4.2), smoothstep(0.8, 1.0, h_18));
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
    float c_36 = cos(_e0);
    float s_20 = sin(_e0);
    return vec4(c_36, s_20, -(s_20), c_36);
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
    vec2 ab_1 = (b_1 - a_1);
    float len_5 = max(length(ab_1), 0.0001);
    vec2 dir_3 = (ab_1 / vec2(len_5));
    vec2 nrm_2 = vec2(-(dir_3.y), dir_3.x);
    vec2 ap = (p_13 - a_1);
    float u_16 = clamp((dot(ap, dir_3) / len_5), 0.0, 1.0);
    float _e23 = bolt_disp(len_5, u_16, seed_1, tq_1);
    float off_2 = (dot(ap, nrm_2) - _e23);
    float along = (dot(ap, dir_3) - (u_16 * len_5));
    float d_17 = length(vec2(off_2, along));
    float w_9 = (wid * (1.0 - (0.75 * u_16)));
    float core_1 = exp(-(pow((d_17 / w_9), 2.0)));
    float g_6 = (1.0 / (1.0 + pow((d_17 / (w_9 * 3.0)), 2.0)));
    return vec3(core_1, (g_6 * g_6), u_16);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w_2) {
    vec2 ab_2 = (b_2 - a_2);
    float l2_ = max(dot(ab_2, ab_2), 1e-8);
    float u_17 = clamp((dot((p_14 - a_2), ab_2) / l2_), 0.0, 1.0);
    float d_18 = length((p_14 - (a_2 + (ab_2 * u_17))));
    float ww = (w_2 * (1.0 - (0.65 * u_17)));
    return vec2(exp(-(pow((d_18 / ww), 2.0))), (1.0 / (1.0 + pow((d_18 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_3) {
    float a_22 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_19 = ((r * cos(a_22)) - (R * 0.5));
    return (exp(-(pow((d_19 / w_3), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_30 = (d_2 * 140.0);
    vec3 f_17 = (fract(q_30) - vec3(0.5));
    float _e11 = fh31_((floor(q_30) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_17, f_17)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_2 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze_2);
}

vec3 disk_ramp(float x_5) {
    vec3 c_8 = vec3(0.0);
    float h_19 = clamp(x_5, 0.0, 1.0);
    c_8 = mix(vec3(0.0), vec3(0.7, 0.07, 0.02), smoothstep(0.0, 0.25, h_19));
    vec3 _e13 = c_8;
    c_8 = mix(_e13, vec3(2.4, 0.75, 0.12), smoothstep(0.2, 0.5, h_19));
    vec3 _e22 = c_8;
    c_8 = mix(_e22, vec3(3.4, 2.5, 1.35), smoothstep(0.45, 0.75, h_19));
    vec3 _e31 = c_8;
    c_8 = mix(_e31, vec3(3.2, 3.6, 5.0), smoothstep(0.75, 1.0, h_19));
    vec3 _e40 = c_8;
    return _e40;
}

vec3 bh_scene(vec2 uvs, vec3 dir, float seed_3, float sky_env, float dim) {
    vec4 _e8 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uvs)), 0.0);
    vec3 _e10 = srgb_to_linear(_e8.xyz);
    vec3 c_37 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_37, _e14, (sky_env * 0.94));
    }
    return c_37;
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
    float c_38 = cos(ang_1);
    float s_21 = sin(ang_1);
    return (((v_3 * c_38) + (cross(a_3, v_3) * s_21)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_38)));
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
    float z_2 = sqrt(clamp((1.0 - (rs / max(r_3, 0.001))), 0.0, 1.0));
    return vec3(pow(z_2, 0.7), pow(z_2, 1.6), pow(z_2, 2.6));
}

vec4 bh_chunk(vec3 c_9, vec3 rd, vec3 u_4, float k, float hs, vec3 ax, float ang_2, vec3 H, float rs_1) {
    bool local_7 = false;
    bool local_8 = false;
    float sk_1 = sqrt(k);
    vec3 ro_16 = -(c_9);
    vec3 ro_s = (((ro_16 - (u_4 * dot(u_4, ro_16))) * sk_1) + ((u_4 * dot(u_4, ro_16)) / vec3(k)));
    vec3 rd_s = (((rd - (u_4 * dot(u_4, rd))) * sk_1) + ((u_4 * dot(u_4, rd)) / vec3(k)));
    vec3 _e30 = rot_axis(ro_s, ax, -(ang_2));
    vec3 ro_l = (_e30 / vec3(hs));
    vec3 _e34 = rot_axis(rd_s, ax, -(ang_2));
    vec3 rd_l = (_e34 / vec3(hs));
    vec3 inv_1 = (vec3(1.0) / mix(rd_l, vec3(1e-6), lessThan(abs(rd_l), vec3(1e-6))));
    vec3 ta_3 = ((vec3(-1.0) - ro_l) * inv_1);
    vec3 tb_4 = ((vec3(1.0) - ro_l) * inv_1);
    vec3 tlo = min(ta_3, tb_4);
    vec3 thi = max(ta_3, tb_4);
    float tn = max(max(tlo.x, tlo.y), tlo.z);
    float tf_2 = min(min(thi.x, thi.y), thi.z);
    if (!((tf_2 < tn))) {
        local_7 = (tn < 0.0);
    } else {
        local_7 = true;
    }
    bool _e74 = local_7;
    if (!(_e74)) {
        local_8 = (length(((rd * tn) - H)) < rs_1);
    } else {
        local_8 = true;
    }
    bool _e83 = local_8;
    if (_e83) {
        return vec4(-1.0);
    }
    return vec4(tn, (ro_l + (rd_l * tn)));
}

vec3 bh_chunk_n(vec3 lp, vec3 u_5, float k_1, vec3 ax_1, float ang_3) {
    vec3 nl = vec3(0.0);
    bool local_9 = false;
    vec3 al = abs(lp);
    nl = vec3(0.0, sign(lp.y), 0.0);
    if ((al.x >= al.y)) {
        local_9 = (al.x >= al.z);
    } else {
        local_9 = false;
    }
    bool _e21 = local_9;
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
    Piece pc_1 = Piece(vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec4(0.0), 0.0);
    vec3 c_10 = vec3(0.0);
    float alive = 0.0;
    bool local_10 = false;
    float stretch = 0.0;
    bool local_11 = false;
    bool local_12 = false;
    pc_1.alive = 0.0;
    pc_1.k = 1.0;
    pc_1.glow = 0.0;
    pc_1.u = vec3(0.0, 1.0, 0.0);
    pc_1.c = vec3(0.0);
    float fi_9 = float(i_3);
    float _e24 = debris_t(fi_9);
    float s_22 = (min(ft, BH_END) - _e24);
    if ((s_22 <= 0.0)) {
        Piece _e30 = pc_1;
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
    float ub = (s_22 / T_in);
    float l0_2 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_2) / _e32) * sqrt(((_e32 + l0_2) / _e32)));
    float u_18 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_18);
    float th_4 = (_e31 - (((3.0 + (3.0 * _e37)) * u_18) * u_18));
    float lift_1 = smoothstep(0.0, 0.45, u_18);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th_4), 0.0, sin(th_4)) * _e89));
    vec3 gp_1 = mix(ground, ground_r, smoothstep(0.0, 0.15, u_18));
    vec3 dp = (H_1 + (((E1_ * cos(th_4)) + (E2_ * sin(th_4))) * _e89));
    c_10 = (mix(gp_1, dp, lift_1) + vec3(0.0, (sin((lift_1 * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_22);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_18, lag_2);
    if (!(!(flung))) {
        local_10 = (ub < u_f);
    } else {
        local_10 = true;
    }
    bool _e171 = local_10;
    stretch = (_e171 ? -(_e163) : 1.0);
    if (flung) {
        local_11 = (ub > u_f);
    } else {
        local_11 = false;
    }
    bool _e179 = local_11;
    if (_e179) {
        float dt = ((ub - u_f) * T_in);
        vec3 tdir = ((E1_ * sin(th_4)) - (E2_ * cos(th_4)));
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
    pc_1.u = normalize(((_e230 - H_1) + vec3(0.0001)));
    vec3 _e237 = c_10;
    pc_1.c = _e237;
    float _e239 = stretch;
    pc_1.k = _e239;
    pc_1.tide = vec4(_e32, l0_2, u_18, lag_2);
    pc_1.r = _e89;
    if (flung) {
        local_12 = (ub > u_f);
    } else {
        local_12 = false;
    }
    bool _e253 = local_12;
    pc_1.glow = ((_e253 ? 0.0 : smoothstep((rsn * 4.0), (rsn * 1.2), _e89)) * float((ft <= BH_END)));
    float _e261 = alive;
    pc_1.alive = _e261;
    Piece _e262 = pc_1;
    return _e262;
}

vec3 debris_tex(int kind, vec2 px, bool top, float side_y, float seed_8) {
    bool local_13 = false;
    float _e12 = fh21_((px + vec2((seed_8 * 3.1), (float(kind) * 17.0))));
    float _e18 = fh21_(((px * 1.7) + vec2(5.0, seed_8)));
    switch(kind) {
        case 0: {
            if (!(top)) {
                local_13 = (side_y > 0.8);
            } else {
                local_13 = true;
            }
            bool _e25 = local_13;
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
                float ring_2 = fract((length((px - vec2(7.5))) * 0.35));
                return (mix(vec3(0.68, 0.55, 0.34), vec3(0.5, 0.38, 0.22), step(0.5, ring_2)) * (0.9 + (0.2 * _e12)));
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
    bool local_14 = false;
    bool local_15 = false;
    vec3 pp = vec3(0.0);
    vec3 v_4 = vec3(0.0);
    float travel = 0.0;
    float trans = 1.0;
    vec3 acc = vec3(0.0);
    bool captured = false;
    bool hit = false;
    float rmin = 1000000000.0;
    int i_4 = 0;
    bool local_16 = false;
    bool local_17 = false;
    bool local_18 = false;
    bool local_19 = false;
    vec3 bent = vec3(0.0);
    vec3 far = vec3(0.0);
    bool local_20 = false;
    bool local_21 = false;
    bool local_22 = false;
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
    float b_32 = length((H_2 - (rd_1 * tc_1)));
    float t0_4 = max((tc_1 - infl), 0.0);
    if ((b_32 < infl)) {
        local_14 = ((tc_1 + infl) > 0.0);
    } else {
        local_14 = false;
    }
    bool _e54 = local_14;
    if (_e54) {
        local_15 = (scene_len > t0_4);
    } else {
        local_15 = false;
    }
    bool _e59 = local_15;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_4) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_4;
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
                float r_13 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_13);
                if ((r_13 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_13 > 12.5)) {
                    vec3 _e100 = pp;
                    vec3 _e101 = v_4;
                    local_16 = (dot(_e100, _e101) > 0.0);
                } else {
                    local_16 = false;
                }
                bool _e106 = local_16;
                if (_e106) {
                    break;
                }
                float dt_1 = clamp(((r_13 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev_1 = pp;
                float r2_ = (r_13 * r_13);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_13))) * dt_1)));
                vec3 _e128 = pp;
                vec3 _e129 = v_4;
                pp = (_e128 + (_e129 * dt_1));
                float _e132 = travel;
                travel = (_e132 + (dt_1 * rs_l));
                if (!(sky)) {
                    float _e138 = travel;
                    local_17 = (_e138 > scene_len);
                } else {
                    local_17 = false;
                }
                bool _e141 = local_17;
                if (_e141) {
                    hit = true;
                    break;
                }
                float s0_ = dot(prev_1, n_1);
                vec3 _e144 = pp;
                float s1_ = dot(_e144, n_1);
                if ((disk_env > 0.001)) {
                    local_18 = ((s0_ * s1_) < 0.0);
                } else {
                    local_18 = false;
                }
                bool _e154 = local_18;
                if (_e154) {
                    vec3 _e155 = pp;
                    vec3 x_19 = mix(prev_1, _e155, (s0_ / (s0_ - s1_)));
                    float dr = length(x_19);
                    if ((dr > 2.34)) {
                        local_19 = (dr < DISK_OUT);
                    } else {
                        local_19 = false;
                    }
                    bool _e167 = local_19;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_19, e1_), dot(x_19, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_31 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_31 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_19));
                        float beta_1 = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_7 = (sqrt((1.0 - (beta_1 * beta_1))) / (1.0 - (beta_1 * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_7) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_7 * g_7) * g_7), 4.0)) * 1.6));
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
        float w_10 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_4;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_10));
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
            vec2 uvb = mix(uv2_, _e311.xy, w_10);
            if ((_e311.z > 0.0)) {
                local_20 = all(greaterThan(uvb, vec2(0.001)));
            } else {
                local_20 = false;
            }
            bool _e324 = local_20;
            if (_e324) {
                local_21 = all(lessThan(uvb, vec2(0.999)));
            } else {
                local_21 = false;
            }
            bool on = local_21;
            if (!(on)) {
                local_22 = (w_10 < 0.01);
            } else {
                local_22 = true;
            }
            bool _e339 = local_22;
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
        L.w = w_10;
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
    vec3 i_80 = floor(p_15);
    vec3 f_18 = (p_15 - i_80);
    vec3 u_19 = (((f_18 * f_18) * f_18) * ((f_18 * ((f_18 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_80);
    float n000_ = dot(_e15, f_18);
    vec3 _e22 = grad3_((i_80 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_18 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_80 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_18 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_80 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_18 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_80 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_18 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_80 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_18 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_80 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_18 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_80 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_18 - vec3(1.0, 1.0, 1.0)));
    float x0_3 = mix(mix(n000_, n100_, u_19.x), mix(n010_, n110_, u_19.x), u_19.y);
    float x1_1 = mix(mix(n001_, n101_, u_19.x), mix(n011_, n111_, u_19.x), u_19.y);
    return ((mix(x0_3, x1_1, u_19.z) * 0.75) + 0.5);
}

float gfbm3_(vec3 p_16, int octaves) {
    vec3 q = vec3(0.0);
    float a_4 = 0.5;
    float s = 0.0;
    float w_4 = 0.0;
    int o = 0;
    mat3x3 m_21 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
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
            float _e32 = w_4;
            float _e33 = a_4;
            w_4 = (_e32 + _e33);
            vec3 _e35 = q;
            q = (((m_21 * _e35) * 2.03) + vec3(1.7, 9.2, 5.3));
            float _e44 = a_4;
            a_4 = (_e44 * 0.5);
        }
    }
    float _e50 = s;
    float _e51 = w_4;
    return (_e50 / _e51);
}

vec2 grad2_(vec2 i_6) {
    uvec3 _e5 = pcg3d(uvec3(ivec3(ivec2(i_6), 7)));
    return ((vec2(_e5.xy) * 4.656613e-10) - vec2(1.0));
}

float gnoise2_(vec2 p_17) {
    vec2 i_81 = floor(p_17);
    vec2 f_19 = (p_17 - i_81);
    vec2 u_20 = (((f_19 * f_19) * f_19) * ((f_19 * ((f_19 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_81);
    float a_23 = dot(_e15, f_19);
    vec2 _e21 = grad2_((i_81 + vec2(1.0, 0.0)));
    float b_33 = dot(_e21, (f_19 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_81 + vec2(0.0, 1.0)));
    float c_39 = dot(_e31, (f_19 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_81 + vec2(1.0, 1.0)));
    float d_20 = dot(_e41, (f_19 - vec2(1.0, 1.0)));
    return ((mix(mix(a_23, b_33, u_20.x), mix(c_39, d_20, u_20.x), u_20.y) * 0.9) + 0.5);
}

float gfbm2_(vec2 p_18) {
    mat2x2 m_22 = mat2x2(vec2(0.8, 0.6), vec2(-0.6, 0.8));
    vec2 q1_1 = (((m_22 * p_18) * 2.03) + vec2(1.7, 9.2));
    vec2 q2_2 = (((m_22 * q1_1) * 2.01) + vec2(5.3, 2.8));
    float _e22 = gnoise2_(p_18);
    float _e25 = gnoise2_(q1_1);
    float _e29 = gnoise2_(q2_2);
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
    uint i_82 = uint(fi_4);
    uint s_23 = uint(seed_11);
    float _e5 = mh(i_82, s_23, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_82, s_23, 6u);
        uint c_40 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_40, s_23, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_40, s_23, 2u);
        float cr_1 = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_82, s_23, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_82, s_23, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr_1) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_40, s_23, 3u);
        float _e54 = mh(i_82, s_23, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_82, s_23, 1u);
    float a_24 = (_e60 * TAU);
    float _e65 = mh(i_82, s_23, 2u);
    float r_14 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_82, s_23, 3u);
    return vec3((cos(a_24) * r_14), (sin(a_24) * r_14), (2.5 + (9.5 * _e75)));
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
    float e_11 = (elev + (((_e20 - 0.5) * 0.3) * spread));
    return vec3((cos(e_11) * cos(phi)), sin(e_11), (cos(e_11) * sin(phi)));
}

vec3 ray_seg(vec3 rd_2, vec3 a_5, vec3 b_3) {
    float s_1 = 0.0;
    vec3 ab_3 = (b_3 - a_5);
    float l2_1 = max(dot(ab_3, ab_3), 1e-6);
    float rab = dot(rd_2, ab_3);
    float den_2 = (l2_1 - (rab * rab));
    s_1 = clamp(((den_2 > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_3)) / den_2) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_68 = max(dot(rd_2, (a_5 + (ab_3 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_68) - a_5), ab_3) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_68) - (a_5 + (ab_3 * _e37)))), t_68, _e42);
}

float ms_sweep(float t_1) {
    float s_24 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_24 * s_24) * (3.0 - (2.0 * s_24)));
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
        float u_21 = (td / MS_OUT);
        float lead = (((MS_FAR * u_21) * u_21) * u_21);
        float lag_3 = (MS_FAR * pow(u_21, 4.5));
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
    float ta_4 = max((t_2 - MS_ARRIVE), 0.0);
    far_1 = (MS_COAST * exp((-(ta_4) / 1.3)));
    if ((style_1 == 2)) {
        float s_25 = (1.0 + (70.0 * exp((-(ta_4) * 13.0))));
        if (up_2) {
            f.sy = s_25;
        } else {
            f.sx = s_25;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_25 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_22 = clamp((ta_4 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_22), 4.0)));
            float s_26 = max((1.0 - pow((1.0 - u_22), 2.2)), 0.002);
            f.sx = s_26;
            f.sz = s_26;
            f.sy = s_26;
        } else {
            float _e99 = far_1;
            far_1 = (_e99 + (MS_FAR * pow((1.0 - clamp((ta_4 / MS_SNAP), 0.0, 1.0)), 5.0)));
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
    bool local_23 = false;
    if ((t_3 >= MS_ARRIVE)) {
        local_23 = (t_3 < 23.3);
    } else {
        local_23 = false;
    }
    bool _e8 = local_23;
    return _e8;
}

vec2 ms_local(MsFrame f_1, vec2 p_19) {
    vec2 r_15 = (p_19 - f_1.c);
    return vec2(((((dot(r_15, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_15, f_1.sd) / f_1.sz));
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
    vec2 a_25 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_25.x - MS_HL) + inset), (((a_25.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_25.x + a_25.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_25.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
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
            float m_23 = (0.5 * (_e44 + _e45));
            vec2 _e53 = ms_local(f_3, (cam_1.xz + (rd_3.xz * m_23)));
            float _e54 = ms_hangar(_e53);
            float _e55 = ms_eye(_e53);
            if ((((which == 0) ? _e55 : _e54) < 0.0)) {
                a_6 = m_23;
            } else {
                b_4 = m_23;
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
    bool local_24 = false;
    int k_5 = 0;
    bool local_25 = false;
    bool local_26 = false;
    bool local_27 = false;
    float a_7 = 0.0;
    float b_5 = 0.0;
    int i_9 = 0;
    hit_2.t = 1000000000.0;
    hit_2.q = vec2(0.0);
    hit_2.h = 0.0;
    hit_2.kind = -1;
    if (!((rd_4.y < 0.001))) {
        local_24 = (cam_2.y > f_4.y0_);
    } else {
        local_24 = true;
    }
    bool _e23 = local_24;
    if (_e23) {
        MsHit _e24 = hit_2;
        return _e24;
    }
    vec2 pa_5 = (cam_2.xz + (rd_4.xz * ((f_4.y0_ - cam_2.y) / rd_4.y)));
    vec2 pb_1 = (cam_2.xz + (rd_4.xz * (((f_4.y0_ + (MS_TOP * f_4.sy)) - cam_2.y) / rd_4.y)));
    vec2 ab_4 = (pb_1 - pa_5);
    vec2 _e50 = ms_world(f_4, vec2(0.0));
    float u_23 = clamp((dot((_e50 - pa_5), ab_4) / max(dot(ab_4, ab_4), 0.0001)), 0.0, 1.0);
    if ((length(((pa_5 + (ab_4 * u_23)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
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
            float t_lo_2 = (((f_4.y0_ + (_e76 * f_4.sy)) - cam_2.y) / rd_4.y);
            int _e85 = k_5;
            float _e88 = ms_tier_h((_e85 + 1));
            float t_hi = (((f_4.y0_ + (_e88 * f_4.sy)) - cam_2.y) / rd_4.y);
            vec2 _e100 = ms_local(f_4, (cam_2.xz + (rd_4.xz * t_lo_2)));
            int _e101 = k_5;
            if ((_e101 == 1)) {
                float _e106 = ms_hangar(_e100);
                local_25 = (_e106 < 0.0);
            } else {
                local_25 = false;
            }
            bool _e110 = local_25;
            if (_e110) {
                float _e114 = ms_outline(_e100, 40.0);
                local_26 = (_e114 < 0.0);
            } else {
                local_26 = false;
            }
            bool _e118 = local_26;
            if (_e118) {
                MsHit _e121 = ms_recess(f_4, cam_2, rd_4, t_lo_2, MS_HANGAR_UP, 1);
                return _e121;
            }
            int _e122 = k_5;
            float _e123 = ms_tier(_e100, _e122);
            if ((_e123 < 0.0)) {
                int _e126 = k_5;
                if ((_e126 == 0)) {
                    float _e131 = ms_eye(_e100);
                    local_27 = (_e131 < 0.0);
                } else {
                    local_27 = false;
                }
                bool _e135 = local_27;
                if (_e135) {
                    MsHit _e138 = ms_recess(f_4, cam_2, rd_4, t_lo_2, MS_EYE_UP, 0);
                    return _e138;
                }
                hit_2.t = t_lo_2;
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
                a_7 = t_lo_2;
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
                        float m_24 = (0.5 * (_e163 + _e164));
                        vec2 _e172 = ms_local(f_4, (cam_2.xz + (rd_4.xz * m_24)));
                        int _e173 = k_5;
                        float _e174 = ms_tier(_e172, _e173);
                        if ((_e174 < 0.0)) {
                            b_5 = m_24;
                        } else {
                            a_7 = m_24;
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
    vec2 c_41 = floor((q_6 / size));
    vec2 fr = (q_6 - (c_41 * size));
    float e_12 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_12)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_41 * vec2(1.0, 1.7)) + (size * 0.37)));
    return vec4(seam, _e59, size);
}

float ms_line(float d_5, float w_5, float fp_1) {
    float ww_1 = max(w_5, fp_1);
    return (exp(-(pow((d_5 / ww_1), 2.0))) * (w_5 / ww_1));
}

vec3 ms_env(vec3 r_4, vec3 haze, vec3 sun, float day) {
    float _e4 = luminance(haze);
    vec3 grey_1 = mix(haze, vec3(_e4), 0.65);
    vec3 ground_1 = ((vec3(0.16, 0.17, 0.13) * (0.08 + (0.92 * day))) * mix(0.35, 1.0, smoothstep(-0.75, -0.3, r_4.y)));
    vec3 e_13 = mix(ground_1, (grey_1 * 1.1), smoothstep(-0.28, 0.0, r_4.y));
    vec3 glare = (((vec3(1.0, 0.88, 0.7) * pow(max(dot(r_4, normalize(vec3(sun.x, -(abs(sun.y)), sun.z))), 0.0), 24.0)) * 1.1) * day);
    return (mix(e_13, (grey_1 * 0.9), smoothstep(0.0, 0.5, r_4.y)) + glare);
}

vec3 ms_hull(MsHit h_1, MsFrame f_5, vec3 rd_5, float time_1, float lit, float chase_on, float core, float beam, vec3 focus, vec3 haze_1, float day_1, vec3 sun_1, float boost, float wake, float eng) {
    bool local_28 = false;
    bool local_29 = false;
    float tone = 1.0;
    float rough = 0.35;
    vec3 nl_1 = vec3(0.0, -1.0, 0.0);
    vec3 emit = vec3(0.0);
    bool local_30 = false;
    bool local_31 = false;
    bool local_32 = false;
    bool local_33 = false;
    bool local_34 = false;
    bool local_35 = false;
    bool local_36 = false;
    float s_2 = 0.0;
    bool local_37 = false;
    vec2 n2_ = vec2(0.0);
    bool local_38 = false;
    bool local_39 = false;
    bool local_40 = false;
    bool local_41 = false;
    vec3 c_11 = vec3(0.0);
    vec2 q_32 = h_1.q;
    float _e20 = _group_0_binding_4_fs.projection[1][1];
    float _e24 = _group_0_binding_4_fs.resolution.y;
    float pix = (2.0 / (_e20 * _e24));
    if (!((h_1.kind == 3))) {
        local_28 = (h_1.kind == 5);
    } else {
        local_28 = true;
    }
    bool _e38 = local_28;
    if (!(_e38)) {
        local_29 = (h_1.kind == 7);
    } else {
        local_29 = true;
    }
    bool wall = local_29;
    float fp_2 = ((h_1.t * pix) / (wall ? 0.6 : max(rd_5.y, 0.12)));
    vec3 X = (rd_5 * h_1.t);
    vec3 green = vec3(0.12, 1.5, 0.3);
    float _e78 = fh21_((floor((q_32 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_32.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_32.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_1 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h_1.kind <= 2)) {
        vec4 _e123 = ms_plates(q_32, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_32 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h_1.kind == 0) ? 0.85 : ((h_1.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_32 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_32 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_32.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_32.x * 0.015), (q_32.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_32 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_32 / _e123.zw))))) {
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
                local_30 = (_e123.y < 0.7);
            } else {
                local_30 = false;
            }
            bool _e312 = local_30;
            if (_e312) {
                float _e313 = tone;
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_32.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_32.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_32.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h_1.kind == 1)) {
            local_31 = (abs(q_32.y) > 70.0);
        } else {
            local_31 = false;
        }
        bool _e379 = local_31;
        if (_e379) {
            float lz = ((abs(q_32.y) - 70.0) / 34.0);
            float fl_1 = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl_1) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl_1)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h_1.kind == 2)) {
            vec2 fc = floor((q_32 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_32 = (abs(q_32.x) < 440.0);
            } else {
                local_32 = false;
            }
            bool _e443 = local_32;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_32.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_32.x > 310.0)) {
            local_33 = (h_1.kind > 0);
        } else {
            local_33 = false;
        }
        bool _e481 = local_33;
        if (_e481) {
            vec2 sc = floor((q_32 / vec2(16.0)));
            float _e490 = fh21_((sc + vec2(5.0, 83.0)));
            vec2 dv_3 = (q_32 - ((sc + vec2(0.5)) * 16.0));
            float dd = length(dv_3);
            if ((_e490 > 0.45)) {
                local_34 = (dd < 5.0);
            } else {
                local_34 = false;
            }
            bool _e505 = local_34;
            if (_e505) {
                nl_1 = normalize(vec3((dv_3.x / 5.0), -(sqrt(max((1.0 - ((dd * dd) / 25.0)), 0.05))), (dv_3.y / 5.0)));
                tone = 1.3;
                rough = 0.1;
                vec3 _e525 = emit;
                float _e531 = ms_line(dd, 0.6, fp_2);
                emit = (_e525 + (((vec3(0.4, 2.6, 0.5) * _e531) * step(0.75, _e490)) * step(0.6, fract(((time_1 * 0.7) + (_e490 * 9.0))))));
            } else {
                if ((_e490 > 0.3)) {
                    local_35 = (dd < 6.0);
                } else {
                    local_35 = false;
                }
                bool _e553 = local_35;
                if (_e553) {
                    float _e554 = tone;
                    tone = (_e554 * (0.4 + (0.6 * smoothstep(0.5, 1.0, (abs((fract((dd / 2.0)) - 0.5)) * 2.0)))));
                }
            }
        }
        if ((h_1.h >= MS_TOP)) {
            float _e576 = nl_1.y;
            nl_1.y = -(_e576);
        }
        float _e579 = ms_tier(q_32, h_1.kind);
        float edge_1 = -(_e579);
        if ((h_1.kind == 0)) {
            float _e592 = ms_eye(q_32);
            local_36 = (_e592 < 2.0);
        } else {
            local_36 = false;
        }
        bool _e596 = local_36;
        float bevel = ((1.0 - smoothstep(0.0, (2.5 + fp_2), edge_1)) * (_e596 ? 0.0 : 1.0));
        float _e601 = tone;
        tone = (_e601 + (1.2 * bevel));
        float _e605 = rough;
        rough = mix(_e605, 0.1, bevel);
        float _e620 = ms_line((abs((fract(((q_32.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_32.x / 120.0) + 0.5)), (floor((q_32.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h_1.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_32.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_32, (h_1.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_1));
        if ((h_1.kind > 0)) {
            float row = floor((q_32.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_32.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_32.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_37 = (_e698 > 0.72);
            } else {
                local_37 = false;
            }
            bool _e706 = local_37;
            if (_e706) {
                float d_21 = length((q_32 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick_1 = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_21, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick_1) * boost) * on_1) * 0.6));
            }
        }
        if ((h_1.kind == 2)) {
            float cx = floor((q_32.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_22 = length((q_32 - vec2(lx, (sign(q_32.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_32.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_22, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h_1.kind == 4)) {
            vec2 e_14 = (q_32 - vec2(70.0, 0.0));
            float re = length(e_14);
            float ae = atan(e_14.y, e_14.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_14 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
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
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_1));
        } else {
            if ((h_1.kind == 6)) {
                vec2 hq_1 = (q_32 - vec2(-290.0, 0.0));
                float _e937 = ms_line((abs((fract(((hq_1.y / 16.0) + 0.5)) - 0.5)) * 16.0), 1.2, fp_2);
                float docked = max(((abs((fract((hq_1.x / 30.0)) - 0.5)) * 30.0) - 9.0), ((abs((fract((hq_1.y / 16.0)) - 0.5)) * 16.0) - 4.0));
                float _e965 = fh21_(floor((hq_1 / vec2(30.0))));
                tone = (0.35 * (0.8 + (0.4 * _e965)));
                rough = 0.7;
                vec3 inner_1 = ((vec3(0.8, 1.6, 0.9) * (0.25 + (1.2 * _e937))) * on_1);
                vec3 _e983 = emit;
                emit = (_e983 + (inner_1 * ((docked < 0.0) ? 0.1 : 1.0)));
            } else {
                if ((h_1.kind == 3)) {
                    int k_51 = ((h_1.h > MS_TIER_B) ? ((h_1.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_32 + vec2(1.0, 0.0)), k_51);
                    float _e1017 = ms_tier((q_32 - vec2(1.0, 0.0)), k_51);
                    float _e1023 = ms_tier((q_32 + vec2(0.0, 1.0)), k_51);
                    float _e1028 = ms_tier((q_32 - vec2(0.0, 1.0)), k_51);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h_1.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_32);
                    } else {
                        vec2 hq_2 = (q_32 - vec2(-290.0, 0.0));
                        n2_ = (((abs(hq_2.x) - 90.0) > (abs(hq_2.y) - 100.0)) ? vec2(-(sign(hq_2.x)), 0.0) : vec2(0.0, -(sign(hq_2.y))));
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
                float u_24 = ((h_1.kind == 5) ? (atan(q_32.y, (q_32.x - MS_EM_X)) * MS_EYE_R) : dot(q_32, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h_1.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_2 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_2));
                float _e1125 = fh21_(vec2(floor((u_24 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_24 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_24 / 3.5)), floor((h_1.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h_1.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_24 / 3.5)) - 0.5)), 0.3));
                vec3 _e1173 = emit;
                emit = (_e1173 + (((((vec3(0.45, 1.5, 0.5) * win) * clamp((1.6 - (fp_2 / 2.5)), 0.0, 1.0)) * boost) * on_1) * ((h_1.kind == 7) ? 2.0 : 1.0)));
                vec3 _e1195 = emit;
                float _e1200 = ms_line((MS_TOP - h_1.h), 0.8, fp_2);
                emit = (_e1195 + (((green * _e1200) * glow_1) * ((h_1.kind == 3) ? 1.0 : 0.0)));
                if ((h_1.kind == 3)) {
                    float _e1217 = n2_.x;
                    local_38 = (_e1217 > 0.8);
                } else {
                    local_38 = false;
                }
                bool _e1221 = local_38;
                if (_e1221) {
                    local_39 = (q_32.x > 556.0);
                } else {
                    local_39 = false;
                }
                bool _e1228 = local_39;
                if (_e1228) {
                    float rib = (abs((fract((q_32.y / 14.0)) - 0.5)) * 14.0);
                    float _e1238 = tone;
                    tone = (_e1238 * mix(1.0, (0.5 + (0.6 * smoothstep(1.0, 3.0, rib))), clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0)));
                    vec3 _e1254 = emit;
                    float _e1260 = ms_line(abs((h_1.h - 75.0)), 1.2, fp_2);
                    emit = (_e1254 + (((green * _e1260) * (0.4 + glow_1)) * 1.5));
                }
                if ((h_1.kind == 3)) {
                    float _e1274 = n2_.x;
                    local_40 = (_e1274 < -0.8);
                } else {
                    local_40 = false;
                }
                bool _e1278 = local_40;
                if (_e1278) {
                    bool big = (h_1.h > MS_TIER_C);
                    float pitch = (big ? 90.0 : 50.0);
                    float r_16 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_32.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_23 = length(vec2((q_32.y - zc), (h_1.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_41 = (d_23 < (r_16 * 1.3));
                    } else {
                        local_41 = false;
                    }
                    bool _e1314 = local_41;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_23, r_16)));
                        float _e1323 = ms_line((d_23 - r_16), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_16 * 0.2), r_16, d_23)) * 1.2));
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
    vec3 n_12 = normalize((((vec3(f_5.ax.x, 0.0, f_5.ax.y) * _e1357) + vec3(0.0, _e1360, 0.0)) + (vec3(f_5.sd.x, 0.0, f_5.sd.y) * _e1372)));
    vec3 r_17 = reflect(rd_5, n_12);
    float cosv = max(dot(-(rd_5), n_12), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_17, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env_1 = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_17, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_12, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env_1 * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_12, sun_1), 0.0)));
    vec3 lf = (X - focus);
    vec3 _e1459 = c_11;
    vec3 _e1464 = ship_tint(vec3(0.4, 2.0, 0.6));
    c_11 = (_e1459 + (((((metal * _e1464) * ((core * 0.8) + (beam * 1.6))) * 4000.0) / vec3((dot(lf, lf) + 2500.0))) * 0.3));
    float hz = (1.0 - exp((-(h_1.t) / 3000.0)));
    vec3 _e1489 = c_11;
    vec3 _e1495 = emit;
    vec3 _e1496 = ship_tint(_e1495);
    return (mix(_e1489, (haze_1 * 0.6), (hz * 0.35)) + (_e1496 * exp((-(h_1.t) / 3000.0))));
}

vec2 ms_air(vec2 uv_3, vec3 cam_3, vec3 p0_, bool sky0_, float stir, float tr, float wake_1, MsFrame base_1, MsFrame f_6, float time_2, float seed_16, float k_6) {
    vec2 off = vec2(0.0);
    bool local_42 = false;
    bool local_43 = false;
    bool local_44 = false;
    bool local_45 = false;
    bool local_46 = false;
    bool local_47 = false;
    bool local_48 = false;
    bool local_49 = false;
    bool local_50 = false;
    if ((stir > 0.001)) {
        local_42 = !(sky0_);
    } else {
        local_42 = false;
    }
    bool _e21 = local_42;
    if (_e21) {
        local_43 = (abs(((p0_.y - CLOUD_Y) - 2.0)) < 6.0);
    } else {
        local_43 = false;
    }
    bool _e33 = local_43;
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
        local_44 = (tr < 6.0);
    } else {
        local_44 = false;
    }
    bool _e72 = local_44;
    if (_e72) {
        local_45 = (abs(rd0_.y) > 0.001);
    } else {
        local_45 = false;
    }
    bool _e80 = local_45;
    if (_e80) {
        float t_cl = ((CLOUD_Y - cam_3.y) / rd0_.y);
        if ((t_cl > 0.0)) {
            if (!(sky0_)) {
                local_47 = (t_cl < (length((p0_ - cam_3)) + 40.0));
            } else {
                local_47 = true;
            }
            bool _e99 = local_47;
            local_46 = _e99;
        } else {
            local_46 = false;
        }
        bool _e101 = local_46;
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
        local_48 = (wake_1 < 1.2);
    } else {
        local_48 = false;
    }
    bool _e156 = local_48;
    if (_e156) {
        local_49 = (rd0_.y > 0.001);
    } else {
        local_49 = false;
    }
    bool _e163 = local_49;
    if (_e163) {
        local_50 = (cam_3.y < base_1.y0_);
    } else {
        local_50 = false;
    }
    bool _e170 = local_50;
    if (_e170) {
        vec2 _e182 = ms_local(f_6, (cam_3.xz + (rd0_.xz * (((base_1.y0_ + 20.0) - cam_3.y) / rd0_.y))));
        float _e184 = ms_tier(_e182, 2);
        float m_25 = (exp(-(pow((_e184 / 18.0), 2.0))) * (1.0 - (wake_1 / 1.2)));
        if ((m_25 > 0.01)) {
            float _e207 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(0.0, (time_2 * 6.0))));
            float _e217 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(17.0, (time_2 * 5.0))));
            vec2 hw_1 = (vec2(_e207, _e217) - vec2(0.5));
            vec2 _e222 = off;
            off = (_e222 + (((hw_1 * 0.006) * m_25) * k_6));
        }
    }
    vec2 _e228 = off;
    return _e228;
}

vec3 ms_arrival_fx(MsFrame f_7, MsFrame base_2, vec3 cam_4, vec3 rd_6, bool sky_1, float scene_len_1, float ta, int mode_1, int style_2, bool blurring, bool present, float k_7) {
    vec3 add = vec3(0.0);
    bool local_51 = false;
    bool local_52 = false;
    bool local_53 = false;
    bool local_54 = false;
    bool local_55 = false;
    bool local_56 = false;
    bool local_57 = false;
    bool local_58 = false;
    int j = 0;
    bool local_59 = false;
    if ((style_2 == 1)) {
        local_51 = (ta >= 0.0);
    } else {
        local_51 = false;
    }
    bool _e22 = local_51;
    if (_e22) {
        local_52 = (ta < MS_IN);
    } else {
        local_52 = false;
    }
    bool _e28 = local_52;
    if (_e28) {
        vec2 _e31 = ms_world(f_7, vec2(0.0));
        vec2 _e40 = ms_world(f_7, vec2(0.0));
        vec3 pc_3 = (vec3(_e31.x, (f_7.y0_ + (40.0 * f_7.sy)), _e40.y) - cam_4);
        float tp_2 = dot(pc_3, rd_6);
        if ((tp_2 > 0.0)) {
            if (!(sky_1)) {
                local_54 = (tp_2 < scene_len_1);
            } else {
                local_54 = true;
            }
            bool _e54 = local_54;
            local_53 = _e54;
        } else {
            local_53 = false;
        }
        bool _e56 = local_53;
        if (_e56) {
            float ang_6 = (length((pc_3 - (rd_6 * tp_2))) / tp_2);
            float born = pow((1.0 - f_7.sx), 1.5);
            vec3 _e66 = add;
            add = (_e66 + ((((vec3(4.0, 6.0, 4.0) * exp(-(pow((ang_6 / 0.0025), 2.0)))) + ((vec3(0.4, 1.6, 0.5) * exp((-(ang_6) / 0.012))) * 0.5)) * born) * k_7));
        }
    }
    if ((style_2 == 2)) {
        local_55 = (ta > -0.3);
    } else {
        local_55 = false;
    }
    bool _e100 = local_55;
    if (_e100) {
        local_56 = (ta < 0.06);
    } else {
        local_56 = false;
    }
    bool _e106 = local_56;
    if (_e106) {
        bool up_3 = (mode_1 == 4);
        float head = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_3 ? 0.0 : head), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_3 ? 0.0 : (head - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_3 ? ((MS_TOP - head) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_3 ? 30000.0 : 0.0)), _e130.y) - cam_4));
        float w_11 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_57 = (_e151.y > scene_len_1);
        } else {
            local_57 = false;
        }
        bool _e163 = local_57;
        float vis = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_11), 2.0)))) * (3.0 / w_11)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis) * k_7));
    }
    if (blurring) {
        local_58 = present;
    } else {
        local_58 = false;
    }
    bool _e200 = local_58;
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
                float w_12 = max((16.0 + (30.0 * _e236.z)), (_e236.y * 0.0015));
                if (!(sky_1)) {
                    local_59 = (_e236.y > scene_len_1);
                } else {
                    local_59 = false;
                }
                bool _e252 = local_59;
                float vis_1 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_12), 2.0)))) * (16.0 / w_12)) * (1.0 - _e236.z)) * 0.8) * vis_1) * k_7));
            }
        }
    }
    vec3 _e283 = add;
    vec3 _e284 = ship_tint(_e283);
    return _e284;
}

vec3 ms_charge_fx(MsFrame f_8, vec3 cam_5, vec3 rdb, vec3 focus_1, bool sky_2, float scene_len_2, float ship_t, float conv_env, float core_env, bool present_1, float time_3, float k_8) {
    vec3 add_1 = vec3(0.0);
    bool local_60 = false;
    int i_10 = 0;
    bool local_61 = false;
    bool local_62 = false;
    bool local_63 = false;
    bool local_64 = false;
    if ((conv_env > 0.001)) {
        local_60 = present_1;
    } else {
        local_60 = false;
    }
    bool _e20 = local_60;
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
                float a_26 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_26) * 30.0)), (sin(a_26) * 30.0)));
                vec3 e3_1 = (vec3(_e40.x, (f_8.y0_ + MS_EYE_UP), _e40.y) - cam_5);
                vec3 _e48 = ray_seg(rdb, e3_1, focus_1);
                float w_13 = max((1.2 + (0.8 * core_env)), (_e48.y * 0.0012));
                if (!(sky_2)) {
                    local_61 = (_e48.y > scene_len_2);
                } else {
                    local_61 = false;
                }
                bool _e63 = local_61;
                if (!(_e63)) {
                    local_62 = (_e48.y > (ship_t + 1.0));
                } else {
                    local_62 = true;
                }
                bool _e72 = local_62;
                float vis_2 = (_e72 ? 0.0 : 1.0);
                int _e78 = i_10;
                float flick_2 = (0.8 + (0.2 * sin(((time_3 * 40.0) + (float(_e78) * 2.1)))));
                vec3 _e88 = add_1;
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_13 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_13 * 2.5)), 2.0))))) * (1.2 / w_13)) * conv_env) * flick_2) * vis_2) * k_8));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_2 = dot(focus_1, rdb);
        if ((tc_2 > 0.0)) {
            float dc_2 = length((focus_1 - (rdb * tc_2)));
            float R_4 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
            if (!(sky_2)) {
                local_63 = (tc_2 > scene_len_2);
            } else {
                local_63 = false;
            }
            bool _e152 = local_63;
            if (!(_e152)) {
                local_64 = (tc_2 > (ship_t + 2.0));
            } else {
                local_64 = true;
            }
            bool _e160 = local_64;
            float vis_3 = (_e160 ? 0.2 : 1.0);
            vec3 _e164 = add_1;
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc_2 / R_4), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc_2) / R_4))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc_2) / (R_4 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

float we_ss(float a_8, float b_6, float x_8) {
    float t_69 = clamp(((x_8 - a_8) / (b_6 - a_8)), 0.0, 1.0);
    return ((t_69 * t_69) * (3.0 - (2.0 * t_69)));
}

vec2 we_dir_rule(vec3 me, float seed_17) {
    vec2 v0_2 = -(me.xz);
    float l_1 = length(v0_2);
    vec2 v_12 = ((l_1 > 1.0) ? (v0_2 / vec2(max(l_1, 1e-6))) : vec2(0.0, -1.0));
    float side_2 = (((uint((seed_17 + 0.5)) & 1u) == 1u) ? 1.0 : -1.0);
    return (vec2(-(v_12.y), v_12.x) * side_2);
}

vec2 we_sign(float t_4) {
    float u_25 = clamp((t_4 / WE_SIGN_T), 0.0, 1.0);
    float g_8 = (1.0 - pow((1.0 - u_25), 1.7));
    float _e23 = we_ss(0.0, 1.6, t_4);
    float _e27 = we_ss(7.6, 8.6, t_4);
    return vec2((((WE_SIGN * g_8) * g_8) * (3.0 - (2.0 * g_8))), ((WE_MOUND_H * _e23) * (1.0 - _e27)));
}

float we_dome(float t_5) {
    float _e4 = we_ss(WE_DOME_T0_, WE_BREACH, t_5);
    return ((t_5 >= WE_BREACH) ? 0.0 : (WE_DOME_H * _e4));
}

float we_w(uint i_11) {
    uint _e1 = md_len();
    if ((i_11 >= _e1)) {
        return 0.0;
    }
    uint _e4 = md_at(i_11);
    return uintBitsToFloat(_e4);
}

uint we_n() {
    float _e1 = we_w(WE_T_COUNT);
    return min(uint((max(_e1, 0.0) + 0.5)), WE_ARCS_MAX);
}

float we_aw(uint i_12, uint k_9) {
    float _e7 = we_w(((WE_A0_ + (i_12 * WE_AW)) + k_9));
    return _e7;
}

vec3 we_arch_from(uint i_13) {
    float _e2 = we_aw(i_13, WE_R_FROM);
    float _e4 = we_aw(i_13, 1u);
    float _e6 = we_aw(i_13, 2u);
    return vec3(_e2, _e4, _e6);
}

vec3 we_arch_to(uint i_14) {
    float _e2 = we_aw(i_14, WE_R_TO);
    float _e4 = we_aw(i_14, 4u);
    float _e6 = we_aw(i_14, 5u);
    return vec3(_e2, _e4, _e6);
}

float we_arch_apex(uint i_15) {
    float _e2 = we_aw(i_15, WE_R_APEX);
    return _e2;
}

float we_arch_len(uint i_16) {
    float _e2 = we_aw(i_16, WE_R_LEN);
    return _e2;
}

float we_arch_s0_(uint i_17) {
    float _e2 = we_aw(i_17, WE_R_S);
    return _e2;
}

float we_arch_t_out(uint i_18) {
    float _e2 = we_aw(i_18, WE_R_TOUT);
    return _e2;
}

float we_arch_t_in(uint i_19) {
    float _e2 = we_aw(i_19, WE_R_TIN);
    return _e2;
}

vec4 we_arch_hold(uint i_20) {
    float _e2 = we_aw(i_20, WE_R_H0_);
    float _e4 = we_aw(i_20, WE_R_H1_);
    float _e6 = we_aw(i_20, WE_R_HC);
    float _e8 = we_aw(i_20, WE_R_HV);
    return vec4(_e2, _e4, _e6, _e8);
}

float we_s_end() {
    uint _e0 = we_n();
    if ((_e0 == 0u)) {
        return 0.0;
    }
    float _e6 = we_arch_s0_((_e0 - 1u));
    float _e9 = we_arch_len((_e0 - 1u));
    return (_e6 + _e9);
}

uint we_tier() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].w;
    return uint(clamp((_e4 + 0.5), 0.0, 2.0));
}

float we_detail() {
    uint _e0 = we_tier();
    if ((_e0 >= 2u)) {
        return 1.0;
    }
    float _e7 = _group_0_binding_4_fs.resolution.y;
    float s_27 = clamp((1080.0 / max(_e7, 1.0)), 0.6, 1.0);
    return ((_e0 == 1u) ? s_27 : (0.5 * s_27));
}

void we_begin() {
    vec4 _e2 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e2.xyz;
    float _e9 = _group_0_binding_4_fs.mod_params[1].x;
    float _e14 = _group_0_binding_4_fs.mod_params[2].w;
    float _e21 = _group_0_binding_4_fs.mod_params[1].y;
    vec4 _e26 = _group_0_binding_4_fs.camera_rest;
    we_o = ((vec3(_e9, (_e14 + 1.0), _e21) - cam_6) - _e26.xyz);
    float _e30 = we_w(WE_T_MAGIC);
    if ((_e30 > 0.5)) {
        float _e35 = we_w(WE_T_SIGN);
        float _e37 = we_w(3u);
        we_sdir = vec2(_e35, _e37);
        return;
    } else {
        vec4 _e42 = _group_0_binding_4_fs.mod_params[3];
        vec4 _e47 = _group_0_binding_4_fs.camera_rest;
        vec3 _e51 = we_o;
        vec3 me_1 = (((_e42.xyz - cam_6) - _e47.xyz) - _e51);
        float _e58 = _group_0_binding_4_fs.mod_params[2].x;
        vec2 _e59 = we_dir_rule(me_1, _e58);
        we_sdir = _e59;
        return;
    }
}

float we_herm(float p0_1, float m0_, float p1_, float m1_, float u_7) {
    float u2_ = (u_7 * u_7);
    float u3_ = (u2_ * u_7);
    return (((((((2.0 * u3_) - (3.0 * u2_)) + 1.0) * p0_1) + (((u3_ - (2.0 * u2_)) + u_7) * m0_)) + (((-2.0 * u3_) + (3.0 * u2_)) * p1_)) + ((u3_ - u2_) * m1_));
}

WePt we_arch_at(uint i_21, float sp) {
    vec3 _e2 = we_arch_from(i_21);
    vec3 _e3 = we_arch_to(i_21);
    vec2 dd_1 = (_e3.xz - _e2.xz);
    float w_14 = max(length(dd_1), 0.0001);
    vec2 d_24 = (dd_1 / vec2(w_14));
    float ax_6 = (0.5 * w_14);
    float _e14 = we_arch_apex(i_21);
    float _e15 = we_arch_len(i_21);
    float h_20 = (_e15 / 16.0);
    float x_20 = clamp((sp / h_20), 0.0, 16.0);
    uint k_52 = min(uint(x_20), 15u);
    float _e27 = we_aw(i_21, (WE_R_TH + k_52));
    float _e32 = we_aw(i_21, ((WE_R_TH + k_52) + 1u));
    float m0_1 = (h_20 / max(length(vec2((ax_6 * sin(_e27)), (_e14 * cos(_e27)))), 1e-6));
    float m1_1 = (h_20 / max(length(vec2((ax_6 * sin(_e32)), (_e14 * cos(_e32)))), 1e-6));
    float _e53 = we_herm(_e27, m0_1, _e32, m1_1, (x_20 - float(k_52)));
    float s_28 = sin(_e53);
    float c_42 = cos(_e53);
    float along_1 = (ax_6 * (1.0 - c_42));
    vec3 p_38 = vec3((_e2.x + (d_24.x * along_1)), ((_e2.y + (((_e3.y - _e2.y) * 0.5) * (1.0 - c_42))) + (_e14 * s_28)), (_e2.z + (d_24.y * along_1)));
    vec3 tg_2 = normalize(vec3(((d_24.x * ax_6) * s_28), ((((_e3.y - _e2.y) * 0.5) * s_28) + (_e14 * c_42)), ((d_24.y * ax_6) * s_28)));
    return WePt(p_38, tg_2);
}

vec3 we_run_from(uint i_22) {
    float _e2 = we_aw(i_22, WE_R_RUN);
    float _e4 = we_aw(i_22, WE_R_RUN_LAND);
    float _e6 = we_aw(i_22, 10u);
    return vec3(_e2, _e4, _e6);
}

float we_run_y(uint i_23) {
    float _e2 = we_aw(i_23, WE_R_RUN_Y);
    return _e2;
}

float we_run_len(uint i_24) {
    float _e2 = we_aw(i_24, WE_R_RUN_LEN);
    return _e2;
}

bool we_run_dive(uint i_25) {
    float _e2 = we_aw(i_25, WE_R_RUN_DIVE);
    return (_e2 > 0.5);
}

float we_run_s(uint i_26) {
    float _e1 = we_arch_s0_(i_26);
    float _e2 = we_run_len(i_26);
    return (_e1 - _e2);
}

WePt we_run_at(uint i_27, float u0_) {
    float u_8 = 0.0;
    float x0_ = 0.0;
    float q_33 = (1.5707963 * WE_RUN_TURN);
    vec3 _e5 = we_run_from(i_27);
    vec3 _e6 = we_arch_from(i_27);
    vec2 dd_2 = (_e6.xz - _e5.xz);
    float hd_2 = max(length(dd_2), 0.0001);
    vec2 e_15 = (dd_2 / vec2(hd_2));
    float _e15 = we_run_y(i_27);
    u_8 = u0_;
    bool _e19 = we_run_dive(i_27);
    if (_e19) {
        float v1_ = (_e5.y - (_e15 + WE_RUN_TURN));
        float _e23 = u_8;
        if ((_e23 < v1_)) {
            float _e27 = u_8;
            return WePt(vec3(_e5.x, (_e5.y - _e27), _e5.z), vec3(0.0, -1.0, 0.0));
        }
        float _e36 = u_8;
        u_8 = (_e36 - v1_);
        float _e38 = u_8;
        if ((_e38 < q_33)) {
            float _e40 = u_8;
            float s_29 = sin((_e40 / WE_RUN_TURN));
            float _e43 = u_8;
            float c_43 = cos((_e43 / WE_RUN_TURN));
            float x_21 = (WE_RUN_TURN - (WE_RUN_TURN * c_43));
            return WePt(vec3((_e5.x + (e_15.x * x_21)), ((_e15 + WE_RUN_TURN) - (WE_RUN_TURN * s_29)), (_e5.z + (e_15.y * x_21))), vec3((e_15.x * s_29), -(c_43), (e_15.y * s_29)));
        }
        float _e67 = u_8;
        u_8 = (_e67 - q_33);
        x0_ = WE_RUN_TURN;
    }
    float _e70 = x0_;
    float lv_3 = ((hd_2 - WE_RUN_TURN) - _e70);
    float _e72 = u_8;
    if ((_e72 < lv_3)) {
        float _e74 = x0_;
        float _e75 = u_8;
        float x_22 = (_e74 + _e75);
        return WePt(vec3((_e5.x + (e_15.x * x_22)), _e15, (_e5.z + (e_15.y * x_22))), vec3(e_15.x, 0.0, e_15.y));
    }
    float _e91 = u_8;
    u_8 = (_e91 - lv_3);
    float _e93 = u_8;
    if ((_e93 < q_33)) {
        float _e95 = u_8;
        float s_30 = sin((_e95 / WE_RUN_TURN));
        float _e98 = u_8;
        float c_44 = cos((_e98 / WE_RUN_TURN));
        float x_23 = ((hd_2 - WE_RUN_TURN) + (WE_RUN_TURN * s_30));
        return WePt(vec3((_e5.x + (e_15.x * x_23)), ((_e15 + WE_RUN_TURN) - (WE_RUN_TURN * c_44)), (_e5.z + (e_15.y * x_23))), vec3((e_15.x * c_44), s_30, (e_15.y * c_44)));
    }
    float _e122 = u_8;
    u_8 = (_e122 - q_33);
    float _e126 = u_8;
    return WePt(vec3(_e6.x, ((_e15 + WE_RUN_TURN) + _e126), _e6.z), vec3(0.0, 1.0, 0.0));
}

WePt we_loop_at(vec3 k_10, vec2 e, float u_9) {
    vec4 q_7 = vec4(0.0);
    float l1_ = (WE_LOOP_R * WE_LOOP_ALPHA);
    float l2_2 = (WE_LOOP_R * (3.1415927 + (2.0 * WE_LOOP_ALPHA)));
    q_7 = vec4(0.0, (WE_LOOP_D - u_9), 0.0, -1.0);
    if ((u_9 >= ((WE_LOOP_D + (2.0 * l1_)) + l2_2))) {
        q_7 = vec4(0.0, (u_9 - ((WE_LOOP_D + (2.0 * l1_)) + l2_2)), 0.0, 1.0);
    } else {
        if ((u_9 >= ((WE_LOOP_D + l1_) + l2_2))) {
            float f_20 = (WE_LOOP_ALPHA - ((((u_9 - WE_LOOP_D) - l1_) - l2_2) / WE_LOOP_R));
            q_7 = vec4((-(WE_LOOP_R) + (WE_LOOP_R * cos(f_20))), (-(WE_LOOP_R) * sin(f_20)), sin(f_20), cos(f_20));
        } else {
            if ((u_9 >= (WE_LOOP_D + l1_))) {
                float b_34 = (WE_LOOP_ALPHA - (((u_9 - WE_LOOP_D) - l1_) / WE_LOOP_R));
                q_7 = vec4((WE_LOOP_R * cos(b_34)), (((-2.0 * WE_LOOP_R) * sin(WE_LOOP_ALPHA)) + (WE_LOOP_R * sin(b_34))), sin(b_34), -(cos(b_34)));
            } else {
                if ((u_9 >= WE_LOOP_D)) {
                    float f_21 = ((u_9 - WE_LOOP_D) / WE_LOOP_R);
                    q_7 = vec4((WE_LOOP_R - (WE_LOOP_R * cos(f_21))), (-(WE_LOOP_R) * sin(f_21)), sin(f_21), -(cos(f_21)));
                }
            }
        }
    }
    vec3 n_13 = vec3(k_10.x, (k_10.y - WE_LOOP_D), k_10.z);
    float _e89 = q_7.x;
    float _e92 = q_7.y;
    float _e95 = q_7.x;
    float _e101 = q_7.z;
    float _e104 = q_7.w;
    float _e107 = q_7.z;
    return WePt((n_13 + vec3((e.x * _e89), _e92, (e.y * _e95))), normalize(vec3((e.x * _e101), _e104, (e.y * _e107))));
}

WePt we_pt(float s_3) {
    uint i_28 = 0u;
    uint _e1 = we_n();
    if ((_e1 == 0u)) {
        return WePt(vec3(0.0, s_3, 0.0), vec3(0.0, 1.0, 0.0));
    }
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            uint _e32 = i_28;
            i_28 = (_e32 + 1u);
        }
        loop_init_7 = false;
        uint _e14 = i_28;
        if ((_e14 < _e1)) {
        } else {
            break;
        }
        {
            uint _e16 = i_28;
            float _e17 = we_arch_s0_(_e16);
            if ((s_3 < _e17)) {
                uint _e19 = i_28;
                uint _e20 = i_28;
                float _e21 = we_run_len(_e20);
                WePt _e24 = we_run_at(_e19, (s_3 - (_e17 - _e21)));
                return _e24;
            }
            uint _e25 = i_28;
            float _e26 = we_arch_len(_e25);
            if ((s_3 <= (_e17 + _e26))) {
                uint _e29 = i_28;
                WePt _e31 = we_arch_at(_e29, (s_3 - _e17));
                return _e31;
            }
        }
    }
    vec3 _e37 = we_arch_to((_e1 - 1u));
    float _e40 = we_s_end();
    return WePt(vec3(_e37.x, (_e37.y - (s_3 - _e40)), _e37.z), vec3(0.0, -1.0, 0.0));
}

vec3 we_point(float s_4) {
    WePt _e1 = we_pt(s_4);
    return _e1.p;
}

vec3 we_tangent(float s_5) {
    WePt _e1 = we_pt(s_5);
    return _e1.t;
}

vec3 we_at(float s_6) {
    vec3 _e2 = we_o;
    WePt _e3 = we_pt(s_6);
    return (_e2 + _e3.p);
}

float we_eye_s(float t_6) {
    uint i_29 = 1u;
    float _e2 = we_w(8706u);
    uint n_14 = uint(clamp(_e2, 0.0, 64.0));
    if ((n_14 == 0u)) {
        return 0.0;
    }
    float _e11 = we_w(8728u);
    if ((t_6 <= _e11)) {
        float _e15 = we_w((8728u + 1u));
        return _e15;
    }
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            uint _e69 = i_29;
            i_29 = (_e69 + 1u);
        }
        loop_init_8 = false;
        uint _e18 = i_29;
        if ((_e18 < n_14)) {
        } else {
            break;
        }
        {
            uint _e21 = i_29;
            float _e24 = we_w((8728u + (3u * _e21)));
            if ((t_6 < _e24)) {
                uint _e27 = i_29;
                float _e32 = we_w(((8728u + (3u * _e27)) - 3u));
                float dt_2 = max((_e24 - _e32), 1e-6);
                uint _e37 = i_29;
                float _e42 = we_w(((8728u + (3u * _e37)) - 2u));
                uint _e44 = i_29;
                float _e49 = we_w(((8728u + (3u * _e44)) - 1u));
                uint _e52 = i_29;
                float _e57 = we_w(((8728u + (3u * _e52)) + 1u));
                uint _e59 = i_29;
                float _e64 = we_w(((8728u + (3u * _e59)) + 2u));
                float _e68 = we_herm(_e42, (_e49 * dt_2), _e57, (_e64 * dt_2), ((t_6 - _e32) / dt_2));
                return _e68;
            }
        }
    }
    float _e77 = we_w(((8728u + (3u * n_14)) - 2u));
    return _e77;
}

vec3 we_eye_v3_(uint i_30) {
    float _e3 = we_w((WE_EYE_T + i_30));
    float _e8 = we_w(((WE_EYE_T + i_30) + 1u));
    float _e13 = we_w(((WE_EYE_T + i_30) + 2u));
    return vec3(_e3, _e8, _e13);
}

vec4 we_eye_fly(float t_7, bool dv) {
    bool local_65 = false;
    vec4 h_2 = vec4(0.0);
    float _e3 = we_w(8712u);
    if (!((_e3 <= 0.0))) {
        local_65 = (t_7 < _e3);
    } else {
        local_65 = true;
    }
    bool _e11 = local_65;
    if (_e11) {
        return vec4(0.0);
    }
    float _e15 = we_w(8705u);
    float d_25 = max((_e15 - _e3), 0.001);
    float u_26 = clamp(((t_7 - _e3) / d_25), 0.0, 1.0);
    float u2_1 = (u_26 * u_26);
    float u3_1 = (u2_1 * u_26);
    h_2 = vec4((((2.0 * u3_1) - (3.0 * u2_1)) + 1.0), (((u3_1 - (2.0 * u2_1)) + u_26) * d_25), ((-2.0 * u3_1) + (3.0 * u2_1)), ((u3_1 - u2_1) * d_25));
    if (dv) {
        h_2 = vec4((((6.0 * u2_1) - (6.0 * u_26)) / d_25), (((3.0 * u2_1) - (4.0 * u_26)) + 1.0), (((6.0 * u_26) - (6.0 * u2_1)) / d_25), ((3.0 * u2_1) - (2.0 * u_26)));
    }
    float _e73 = h_2.x;
    vec3 _e75 = we_eye_v3_(9u);
    float _e78 = h_2.y;
    vec3 _e80 = we_eye_v3_(12u);
    float _e84 = h_2.z;
    vec3 _e86 = we_eye_v3_(15u);
    float _e90 = h_2.w;
    vec3 _e92 = we_eye_v3_(18u);
    return vec4(((((_e73 * _e75) + (_e78 * _e80)) + (_e84 * _e86)) + (_e90 * _e92)), 1.0);
}

vec4 we_eye(float t_8) {
    bool local_66 = false;
    float _e2 = we_w(WE_EYE_T);
    if ((_e2 <= 0.0)) {
        return vec4(0.0);
    }
    vec4 _e8 = we_eye_fly(t_8, false);
    if ((_e8.w > 0.5)) {
        float _e14 = we_w(8705u);
        return vec4(_e8.xyz, ((t_8 <= _e14) ? 1.0 : 0.0));
    }
    float _e21 = we_w(8709u);
    float _e23 = we_w(8710u);
    float _e25 = we_w(8711u);
    vec3 st_1 = vec3(_e21, _e23, _e25);
    float _e29 = we_w(8707u);
    float _e32 = we_w(8708u);
    float u_27 = clamp((((t_8 - _e2) - _e29) / max(_e32, 0.001)), 0.0, 1.0);
    float m_26 = (((u_27 * u_27) * u_27) * ((u_27 * ((6.0 * u_27) - 15.0)) + 10.0));
    float _e49 = we_eye_s(t_8);
    vec3 _e50 = we_point(_e49);
    if ((t_8 >= _e2)) {
        float _e56 = we_w(8705u);
        local_66 = (t_8 <= _e56);
    } else {
        local_66 = false;
    }
    bool _e59 = local_66;
    return vec4(mix(st_1, _e50, m_26), (_e59 ? 1.0 : 0.0));
}

vec3 we_eye_dir(float t_9) {
    vec4 _e2 = we_eye_fly(t_9, true);
    if ((_e2.w > 0.5)) {
        return normalize(_e2.xyz);
    }
    float _e8 = we_eye_s(t_9);
    vec3 _e9 = we_tangent(_e8);
    return _e9;
}

vec3 we_knot(uint i_31, uint j_1) {
    float _e2 = we_arch_s0_(i_31);
    if ((j_1 == 0u)) {
        float _e6 = we_aw(i_31, WE_R_TOUT);
        float _e8 = we_aw(i_31, WE_R_VOUT);
        return vec3(_e6, _e2, _e8);
    }
    if ((j_1 == 3u)) {
        float _e13 = we_aw(i_31, WE_R_TIN);
        float _e14 = we_arch_len(i_31);
        float _e17 = we_aw(i_31, WE_R_VIN);
        return vec3(_e13, (_e2 + _e14), _e17);
    }
    vec4 _e19 = we_arch_hold(i_31);
    if ((_e19.x < 0.0)) {
        return vec3(-1.0, 0.0, 0.0);
    }
    float half_ = ((0.5 * _e19.w) * (_e19.y - _e19.x));
    return ((j_1 == 1u) ? vec3(_e19.x, ((_e2 + _e19.z) - half_), _e19.w) : vec3(_e19.y, ((_e2 + _e19.z) + half_), _e19.w));
}

vec2 we_head_sv(float t_10) {
    vec3 a_9 = vec3(0.0);
    uint i_32 = 0u;
    uint j_2 = 0u;
    uint _e1 = we_n();
    if ((_e1 == 0u)) {
        return vec2(-10000.0, 0.0);
    }
    float _e9 = we_aw(0u, WE_R_RUN_T);
    float _e11 = we_run_s(0u);
    float _e14 = we_aw(0u, WE_R_RUN_V);
    a_9 = vec3(_e9, _e11, _e14);
    float _e18 = a_9.x;
    if ((t_10 <= _e18)) {
        float _e21 = a_9.y;
        float _e23 = a_9.z;
        float _e25 = a_9.x;
        float _e30 = a_9.z;
        return vec2((_e21 + (_e23 * (t_10 - _e25))), _e30);
    }
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            uint _e112 = i_32;
            i_32 = (_e112 + 1u);
        }
        loop_init_9 = false;
        uint _e34 = i_32;
        if ((_e34 < _e1)) {
        } else {
            break;
        }
        {
            j_2 = 0u;
            bool loop_init_10 = true;
            while(true) {
                if (!loop_init_10) {
                    uint _e109 = j_2;
                    j_2 = (_e109 + 1u);
                }
                loop_init_10 = false;
                uint _e38 = j_2;
                if ((_e38 < 4u)) {
                } else {
                    break;
                }
                {
                    uint _e41 = i_32;
                    uint _e42 = j_2;
                    vec3 _e43 = we_knot(_e41, _e42);
                    if ((_e43.x < 0.0)) {
                        continue;
                    }
                    if ((t_10 <= _e43.x)) {
                        float _e51 = a_9.x;
                        float dt_3 = (_e43.x - _e51);
                        float _e54 = a_9.x;
                        float u_28 = clamp(((t_10 - _e54) / dt_3), 0.0, 1.0);
                        float u2_2 = (u_28 * u_28);
                        float _e62 = a_9.y;
                        float _e64 = a_9.z;
                        float _e69 = we_herm(_e62, (_e64 * dt_3), _e43.y, (_e43.z * dt_3), u_28);
                        float _e76 = a_9.y;
                        float _e86 = a_9.z;
                        float v_13 = (((((((6.0 * u2_2) - (6.0 * u_28)) * _e76) + (((((3.0 * u2_2) - (4.0 * u_28)) + 1.0) * _e86) * dt_3)) + (((-6.0 * u2_2) + (6.0 * u_28)) * _e43.y)) + ((((3.0 * u2_2) - (2.0 * u_28)) * _e43.z) * dt_3)) / dt_3);
                        return vec2(_e69, v_13);
                    }
                    a_9 = _e43;
                }
            }
        }
    }
    float _e116 = a_9.y;
    float _e118 = a_9.z;
    float _e120 = a_9.x;
    float _e125 = a_9.z;
    return vec2((_e116 + (_e118 * (t_10 - _e120))), _e125);
}

float we_head(float t_11) {
    vec2 _e1 = we_head_sv(t_11);
    return _e1.x;
}

float we_head_v(float t_12) {
    vec2 _e1 = we_head_sv(t_12);
    return _e1.y;
}

float we_time_at(float s_7) {
    float lo = -200.0;
    float hi = 400.0;
    int k_11 = 0;
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e17 = k_11;
            k_11 = (_e17 + 1);
        }
        loop_init_11 = false;
        int _e7 = k_11;
        if ((_e7 < 28)) {
        } else {
            break;
        }
        {
            float _e10 = lo;
            float _e11 = hi;
            float m_27 = (0.5 * (_e10 + _e11));
            float _e15 = we_head(m_27);
            if ((_e15 < s_7)) {
                lo = m_27;
            } else {
                hi = m_27;
            }
        }
    }
    float _e20 = lo;
    float _e21 = hi;
    return (0.5 * (_e20 + _e21));
}

WeMnd we_mound(float t_13) {
    WeMnd out_ = WeMnd(vec3(0.0), 0.0, 0.0, vec3(0.0), -1);
    uint i_33 = 0u;
    bool local_67 = false;
    bool local_68 = false;
    float _e10 = we_head(t_13);
    uint _e11 = we_n();
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            uint _e108 = i_33;
            i_33 = (_e108 + 1u);
        }
        loop_init_12 = false;
        uint _e14 = i_33;
        if ((_e14 < _e11)) {
        } else {
            break;
        }
        {
            uint _e16 = i_33;
            float _e17 = we_arch_s0_(_e16);
            uint _e18 = i_33;
            float _e19 = we_arch_len(_e18);
            if ((_e10 > (_e17 + _e19))) {
                continue;
            }
            if (!((_e10 >= _e17))) {
                uint _e26 = i_33;
                if ((_e26 > 0u)) {
                    uint _e31 = i_33;
                    float _e32 = we_run_s(_e31);
                    local_68 = (_e10 < _e32);
                } else {
                    local_68 = false;
                }
                bool _e35 = local_68;
                local_67 = _e35;
            } else {
                local_67 = true;
            }
            bool _e37 = local_67;
            if (_e37) {
                WeMnd _e38 = out_;
                return _e38;
            }
            uint _e39 = i_33;
            uint _e40 = i_33;
            float _e41 = we_run_s(_e40);
            WePt _e43 = we_run_at(_e39, (_e10 - _e41));
            vec3 p_39 = _e43.p;
            uint _e45 = i_33;
            vec3 _e46 = we_run_from(_e45);
            uint _e47 = i_33;
            vec3 _e48 = we_arch_from(_e47);
            vec2 ex = (_e48.xz - _e46.xz);
            float f_22 = clamp((dot((p_39.xz - _e46.xz), ex) / max(dot(ex, ex), 1e-9)), 0.0, 1.0);
            uint _e63 = i_33;
            float _e65 = we_aw(_e63, WE_R_RUN_T);
            uint _e66 = i_33;
            float _e67 = we_arch_t_out(_e66);
            float _e70 = we_ss(_e65, (_e65 + 1.6), t_13);
            float _e75 = we_ss((_e65 + 0.5), (_e65 + 2.1), t_13);
            uint _e76 = i_33;
            bool _e77 = we_run_dive(_e76);
            float rise = (_e77 ? _e75 : _e70);
            out_.at = vec3(p_39.x, mix(_e46.y, _e48.y, f_22), p_39.z);
            float _e93 = we_ss((_e67 - 1.4), (_e67 - 0.4), t_13);
            out_.h = ((WE_MOUND_H * rise) * (1.0 - _e93));
            float _e101 = we_ss((_e67 - WE_DOME_LEAD), _e67, t_13);
            out_.dome = (WE_DOME_H * _e101);
            out_.dome_at = _e48;
            uint _e105 = i_33;
            out_.arch = int(_e105);
            WeMnd _e107 = out_;
            return _e107;
        }
    }
    WeMnd _e111 = out_;
    return _e111;
}

WeHit wb_miss() {
    return WeHit(1000000000.0, vec3(0.0), vec3(0.0, 1.0, 0.0), 0u, 0.0, 0.0, 0u, 2u, vec2(0.0), 1.0, 1.0, 0.0, 1.0, vec3(0.0, 1.0, 0.0), 0.0);
}

uint wb_hu(uint a_10, uint b_7, uint c_12) {
    uint _e5 = pcg((c_12 + 2654435769u));
    uint _e7 = pcg((b_7 ^ _e5));
    uint _e9 = pcg((a_10 ^ _e7));
    return _e9;
}

float wb_h(uint a_11, uint b_8, uint c_13) {
    uint _e3 = wb_hu(a_11, b_8, c_13);
    return (float((_e3 >> 8u)) * 5.9604645e-8);
}

float wb_hc(vec3 c_14, uint k_12) {
    uvec3 i_83 = uvec3((ivec3(floor(c_14)) + ivec3(8192)));
    float _e17 = wb_h((i_83.x ^ (k_12 * 1663821227u)), (i_83.y + (i_83.z << 14u)), k_12);
    return _e17;
}

vec3 wb_rot(vec3 v_6, vec3 a_12, float ang_4) {
    float c_45 = cos(ang_4);
    float s_31 = sin(ang_4);
    return (((v_6 * c_45) + (cross(a_12, v_6) * s_31)) + ((a_12 * dot(a_12, v_6)) * (1.0 - c_45)));
}

vec3 wb_plane(uint i_34) {
    vec3 _e1 = we_arch_to(i_34);
    vec3 _e3 = we_arch_from(i_34);
    vec2 dd_3 = (_e1.xz - _e3.xz);
    vec2 d_26 = (dd_3 / vec2(max(length(dd_3), 0.0001)));
    return vec3(-(d_26.y), 0.0, d_26.x);
}

vec3 wb_slerp_h(vec3 a_13, vec3 b_9, float u_10) {
    float ang_7 = atan(((a_13.z * b_9.x) - (a_13.x * b_9.z)), dot(a_13, b_9));
    vec3 _e17 = wb_rot(a_13, vec3(0.0, 1.0, 0.0), (ang_7 * u_10));
    return _e17;
}

WbFr wb_frame_of(vec3 p_20, vec3 x_9, vec3 z0_, vec3 k_13) {
    vec3 z_3 = normalize((z0_ - (x_9 * dot(z0_, x_9))));
    return WbFr(p_20, x_9, cross(z_3, x_9), z_3, k_13);
}

WbFr wb_frame_safe(vec3 p_21, vec3 x_10, vec3 z0_1) {
    vec3 z = vec3(0.0);
    z = z0_1;
    if ((abs(dot(z0_1, x_10)) > 0.95)) {
        z = normalize((cross(x_10, vec3(0.0, 1.0, 0.0)) + vec3(0.0001, 0.0, 0.0)));
    }
    vec3 _e19 = z;
    WbFr _e22 = wb_frame_of(p_21, x_10, _e19, vec3(0.0));
    return _e22;
}

vec3 wb_sign_plane() {
    float _e2 = we_sdir.y;
    float _e6 = we_sdir.x;
    return vec3(-(_e2), 0.0, _e6);
}

WbFr wb_fr(float s_8) {
    uint ri = 0u;
    uint i_35 = 0u;
    vec3 side = vec3(0.0);
    uint n_15 = wb_n;
    if ((n_15 == 0u)) {
        WbFr _e18 = wb_frame_of(vec3(0.0, s_8, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, 1.0), vec3(0.0));
        return _e18;
    }
    ri = n_15;
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            uint _e157 = i_35;
            i_35 = (_e157 + 1u);
        }
        loop_init_13 = false;
        uint _e22 = i_35;
        if ((_e22 < n_15)) {
        } else {
            break;
        }
        {
            uint _e25 = i_35;
            float s0_1 = wb_s0_[_e25];
            uint _e29 = i_35;
            float s1_1 = wb_s1_[_e29];
            if ((s_8 < s0_1)) {
                uint _e33 = i_35;
                ri = _e33;
                break;
            }
            if ((s_8 <= s1_1)) {
                uint _e36 = i_35;
                vec3 f_23 = wb_af[_e36];
                uint _e40 = i_35;
                vec3 to = wb_at[_e40];
                uint _e44 = i_35;
                vec4 ad = wb_ad[_e44];
                vec2 d_27 = ad.xy;
                float ax_7 = ad.z;
                float by = ad.w;
                float h_21 = ((s1_1 - s0_1) / 16.0);
                float xq = clamp(((s_8 - s0_1) / h_21), 0.0, 16.0);
                uint k_53 = min(uint(xq), 15u);
                uint _e61 = i_35;
                float _e64 = we_aw(_e61, (WE_R_TH + k_53));
                uint _e65 = i_35;
                float _e70 = we_aw(_e65, ((WE_R_TH + k_53) + 1u));
                float m0_2 = (h_21 / max(length(vec2((ax_7 * sin(_e64)), (by * cos(_e64)))), 1e-6));
                float m1_2 = (h_21 / max(length(vec2((ax_7 * sin(_e70)), (by * cos(_e70)))), 1e-6));
                float _e91 = we_herm(_e64, m0_2, _e70, m1_2, (xq - float(k_53)));
                float sn = sin(_e91);
                float cs_3 = cos(_e91);
                float sh_3 = (to.y - f_23.y);
                float along_2 = (ax_7 * (1.0 - cs_3));
                vec3 p_40 = vec3((f_23.x + (d_27.x * along_2)), ((f_23.y + ((sh_3 * 0.5) * (1.0 - cs_3))) + (by * sn)), (f_23.z + (d_27.y * along_2)));
                vec3 pt = vec3(((d_27.x * ax_7) * sn), (((sh_3 * 0.5) * sn) + (by * cs_3)), ((d_27.y * ax_7) * sn));
                vec3 ptt = vec3(((d_27.x * ax_7) * cs_3), (((sh_3 * 0.5) * cs_3) - (by * sn)), ((d_27.y * ax_7) * cs_3));
                float l2_3 = max(dot(pt, pt), 1e-6);
                vec3 tg_3 = (pt * inversesqrt(l2_3));
                vec3 kv = ((ptt - (tg_3 * dot(ptt, tg_3))) / vec3(l2_3));
                uint _e153 = i_35;
                vec3 _e155 = wb_pl[_e153];
                WbFr _e156 = wb_frame_of(p_40, tg_3, _e155, kv);
                return _e156;
            }
        }
    }
    vec3 _e164 = wb_pl[(n_15 - 1u)];
    side = _e164;
    uint _e166 = ri;
    if ((_e166 == n_15)) {
        vec3 d_28 = wb_at[(n_15 - 1u)];
        float _e179 = wb_s1_[(n_15 - 1u)];
        vec3 _e188 = side;
        WbFr _e189 = wb_frame_safe(vec3(d_28.x, (d_28.y - (s_8 - _e179)), d_28.z), vec3(0.0, -1.0, 0.0), _e188);
        return _e189;
    }
    uint _e190 = ri;
    float _e191 = we_run_s(_e190);
    vec3 _e192 = wb_sign_plane();
    uint _e194 = ri;
    vec3 _e200 = wb_pl[(max(_e194, 1u) - 1u)];
    uint _e201 = ri;
    vec3 prev_2 = ((_e201 > 0u) ? _e200 : _e192);
    uint _e206 = ri;
    float _e208 = wb_s0_[_e206];
    float len_6 = (_e208 - _e191);
    uint _e211 = ri;
    vec3 _e213 = wb_pl[_e211];
    uint _e220 = ri;
    float _e222 = wb_s0_[_e220];
    float _e228 = we_ss((_e191 + min(50.0, (0.3 * len_6))), (_e222 - min(50.0, (0.3 * len_6))), s_8);
    vec3 _e229 = wb_slerp_h(prev_2, _e213, _e228);
    side = _e229;
    if ((s_8 < _e191)) {
        vec3 _e232 = we_run_from(0u);
        vec3 _e235 = wb_af[0];
        vec2 e_16 = normalize(((_e235.xz - _e232.xz) + vec2(0.0001, 0.0)));
        float d_29 = (_e191 - s_8);
        float _e250 = we_run_y(0u);
        vec3 _e260 = side;
        WbFr _e261 = wb_frame_safe(vec3((_e232.x - (e_16.x * d_29)), _e250, (_e232.z - (e_16.y * d_29))), vec3(e_16.x, 0.0, e_16.y), _e260);
        return _e261;
    }
    uint _e262 = ri;
    WePt _e264 = we_run_at(_e262, (s_8 - _e191));
    vec3 _e267 = side;
    WbFr _e268 = wb_frame_safe(_e264.p, _e264.t, _e267);
    return _e268;
}

float wb_bendw(float b_10) {
    float _e3 = we_ss(WB_NECK, WB_HINGE, b_10);
    return _e3;
}

float wb_ring_b(int k_15) {
    float b0_ = (WB_HEAD + ((float(k_15) + 0.5) * WB_L));
    float _e14 = wb_t;
    return (b0_ + (WB_PERI * sin((((TAU * b0_) / 110.0) - (2.6 * _e14)))));
}

float wb_taper(float b_11) {
    float _e5 = we_ss(0.0, 150.0, (WE_LEN - b_11));
    return mix(0.22, 1.0, pow(_e5, 0.7));
}

void wb_setup_lite(float t_14) {
    float op = 0.0;
    float gp = 0.0;
    float lk = 0.0;
    uint i_37 = 0u;
    float _e2 = wb_ready_l;
    if ((t_14 == _e2)) {
        return;
    }
    wb_ready_l = t_14;
    wb_t = t_14;
    float _e10 = _group_0_binding_4_fs.time.x;
    wb_z = ((_e10 < -1.0) ? 1 : 0);
    int _e18 = wb_z;
    wb_zu = uint(_e18);
    uint _e21 = we_n();
    wb_n = _e21;
    uint _e24 = wb_n;
    wb_ok = (_e24 > 0u);
    bool _e28 = wb_ok;
    if (!(_e28)) {
        return;
    }
    float _e31 = we_head(t_14);
    wb_sh = _e31;
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            uint _e104 = i_37;
            i_37 = (_e104 + 1u);
        }
        loop_init_14 = false;
        uint _e40 = i_37;
        uint _e42 = wb_n;
        if ((_e40 < _e42)) {
        } else {
            break;
        }
        {
            uint _e44 = i_37;
            vec4 _e45 = we_arch_hold(_e44);
            if ((_e45.x >= 0.0)) {
                float _e49 = op;
                float _e56 = we_ss((_e45.x - 0.35), (_e45.x + 0.55), t_14);
                float _e63 = we_ss((_e45.y - 0.25), (_e45.y + 0.7), t_14);
                op = max(_e49, (_e56 * (1.0 - _e63)));
                float _e68 = lk;
                float _e75 = we_ss((_e45.x - 0.7), (_e45.x + 0.9), t_14);
                float _e82 = we_ss((_e45.y - 0.2), (_e45.y + 1.1), t_14);
                lk = max(_e68, (_e75 * (1.0 - _e82)));
                uint _e87 = i_37;
                float _e88 = we_arch_t_in(_e87);
                float _e89 = gp;
                float _e94 = we_ss((_e88 - 1.15), (_e88 - 0.3), t_14);
                float _e99 = we_ss((_e88 + 0.05), (_e88 + 0.6), t_14);
                gp = max(_e89, (_e94 * (1.0 - _e99)));
            }
        }
    }
    float _e108 = we_w(514u);
    if ((_e108 > 0.0)) {
        float _e111 = gp;
        float _e116 = we_ss((_e108 - 0.7), (_e108 - 0.15), t_14);
        float _e121 = we_ss((_e108 + 0.9), (_e108 + 1.7), t_14);
        gp = max(_e111, (_e116 * (1.0 - _e121)));
    }
    float _e127 = op;
    wb_open = _e127;
    float _e129 = gp;
    wb_gape = _e129;
    float _e132 = we_arch_t_out(0u);
    float _e136 = we_arch_t_out(0u);
    wb_strip_t = vec2((_e132 + 0.6), max(14.0, (_e136 + 3.0)));
    wb_psi = vec3((0.14 * t_14), ((-0.19 * t_14) + 0.3), ((0.25 * t_14) + 0.1));
    float _e155 = op;
    float _e156 = gp;
    float _e162 = op;
    wb_glow = ((0.25 + (1.2 * max(_e155, _e156))) + ((0.35 * _e162) * (0.5 + (0.5 * sin((14.451326 * t_14))))));
    wb_alpha = 0.0;
    return;
}

void wb_setup_core(float t_15) {
    uint i_38 = 0u;
    float _e2 = wb_ready;
    if ((t_15 == _e2)) {
        return;
    }
    wb_ready = t_15;
    wb_setup_lite(t_15);
    bool _e6 = wb_ok;
    if (!(_e6)) {
        return;
    }
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            uint _e60 = i_38;
            i_38 = (_e60 + 1u);
        }
        loop_init_15 = false;
        uint _e10 = i_38;
        uint _e12 = wb_n;
        if ((_e10 < _e12)) {
        } else {
            break;
        }
        {
            uint _e15 = i_38;
            uint _e17 = i_38;
            float _e18 = we_arch_s0_(_e17);
            wb_s0_[_e15] = _e18;
            uint _e20 = i_38;
            uint _e23 = i_38;
            float _e25 = wb_s0_[_e23];
            uint _e26 = i_38;
            float _e27 = we_arch_len(_e26);
            wb_s1_[_e20] = (_e25 + _e27);
            uint _e30 = i_38;
            uint _e32 = i_38;
            vec3 _e33 = wb_plane(_e32);
            wb_pl[_e30] = _e33;
            uint _e34 = i_38;
            vec3 _e35 = we_arch_from(_e34);
            uint _e36 = i_38;
            vec3 _e37 = we_arch_to(_e36);
            vec2 dd_4 = (_e37.xz - _e35.xz);
            float w_15 = max(length(dd_4), 0.0001);
            uint _e45 = i_38;
            wb_af[_e45] = _e35;
            uint _e48 = i_38;
            wb_at[_e48] = _e37;
            uint _e51 = i_38;
            uint _e57 = i_38;
            float _e58 = we_arch_apex(_e57);
            wb_ad[_e51] = vec4((dd_4 / vec2(w_15)), (0.5 * w_15), _e58);
        }
    }
    return;
}

vec3 wb_bent(float s_11, vec3 p_23) {
    bool local_74 = false;
    float _e3 = wb_sh;
    float b_35 = (_e3 - s_11);
    float _e6 = wb_alpha;
    if ((_e6 > 0.0001)) {
        local_74 = (b_35 < WB_NECK);
    } else {
        local_74 = false;
    }
    bool _e14 = local_74;
    if (_e14) {
        vec3 _e16 = wb_pivot;
        vec3 _e18 = wb_pivot;
        vec3 _e21 = wb_axis;
        float _e23 = wb_alpha;
        float _e24 = wb_bendw(b_35);
        vec3 _e26 = wb_rot((p_23 - _e18), _e21, (_e23 * _e24));
        return (_e16 + _e26);
    }
    return p_23;
}

vec3 wb_cpt(uint i_41, uint j_4) {
    vec3 f_24 = wb_af[i_41];
    vec3 to_1 = wb_at[i_41];
    vec4 ad_1 = wb_ad[i_41];
    float _e13 = we_aw(i_41, (WE_R_TH + j_4));
    float sn_1 = sin(_e13);
    float cs_4 = cos(_e13);
    float along_3 = (ad_1.z * (1.0 - cs_4));
    vec3 p_41 = vec3((f_24.x + (ad_1.x * along_3)), ((f_24.y + (((to_1.y - f_24.y) * 0.5) * (1.0 - cs_4))) + (ad_1.w * sn_1)), (f_24.z + (ad_1.y * along_3)));
    vec3 _e43 = we_o;
    float _e46 = wb_s0_[i_41];
    float _e49 = wb_s1_[i_41];
    float _e52 = wb_s0_[i_41];
    vec3 _e59 = wb_bent((_e46 + (((_e49 - _e52) * float(j_4)) / 16.0)), p_41);
    return (_e43 + _e59);
}

void wb_head_lite() {
    uint i_42 = 0u;
    bool local_75 = false;
    float _e1 = wb_ready_h;
    float _e3 = wb_t;
    if ((_e1 == _e3)) {
        vec3 _e7 = wb_ho;
        wb_lho = _e7;
        vec3 _e10 = wb_hx;
        wb_lhx = _e10;
        return;
    }
    wb_lho = vec3(10000000.0);
    wb_lhx = vec3(0.0, 1.0, 0.0);
    float _e20 = wb_sh;
    float s_32 = (_e20 - WB_HINGE);
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            uint _e76 = i_42;
            i_42 = (_e76 + 1u);
        }
        loop_init_16 = false;
        uint _e25 = i_42;
        uint _e27 = wb_n;
        if ((_e25 < _e27)) {
        } else {
            break;
        }
        {
            uint _e30 = i_42;
            float _e32 = wb_s0_[_e30];
            if ((s_32 >= _e32)) {
                uint _e37 = i_42;
                float _e39 = wb_s1_[_e37];
                local_75 = (s_32 <= _e39);
            } else {
                local_75 = false;
            }
            bool _e42 = local_75;
            if (_e42) {
                uint _e44 = i_42;
                float _e46 = wb_s1_[_e44];
                uint _e48 = i_42;
                float _e50 = wb_s0_[_e48];
                float h_22 = ((_e46 - _e50) / 16.0);
                uint _e55 = i_42;
                float _e57 = wb_s0_[_e55];
                float x_24 = ((s_32 - _e57) / h_22);
                uint j_8 = min(uint(x_24), 15u);
                uint _e63 = i_42;
                vec3 _e64 = wb_cpt(_e63, j_8);
                uint _e65 = i_42;
                vec3 _e68 = wb_cpt(_e65, (j_8 + 1u));
                wb_lho = mix(_e64, _e68, (x_24 - float(j_8)));
                wb_lhx = normalize((_e68 - _e64));
            }
        }
    }
    return;
}

uint wb_blk(uint m_1, uint b_13) {
    return ((1u | (b_13 << 1u)) | (m_1 << 8u));
}

float wb_rib(float b_14) {
    return ((fract((b_14 / 6.0)) < 0.34) ? 1.0 : 0.0);
}

uint wb_plate_stone(float ph, float hc) {
    if ((ph < 0.26)) {
        return ((hc < 0.08) ? WB_B_CRACKED : WB_B_TILES);
    }
    if ((ph < 0.5)) {
        return ((hc < 0.1) ? WB_B_DEEPSLATE : WB_B_COBBLED);
    }
    if ((ph < 0.6)) {
        return ((hc < 0.06) ? WB_B_BLACK : WB_B_PBLACK);
    }
    if ((ph < 0.8)) {
        return WB_B_DBRICKS;
    }
    if ((ph < 0.95)) {
        return WB_B_PDEEP;
    }
    return WB_B_DEEPSLATE;
}

float wb_atan2_(float y_1, float x_12) {
    float r_5 = 0.0;
    float ax_8 = abs(x_12);
    float ay = abs(y_1);
    float a_27 = (min(ax_8, ay) / max(max(ax_8, ay), 1e-20));
    float s_33 = (a_27 * a_27);
    r_5 = (((((((-0.046496473 * s_33) + 0.15931422) * s_33) - 0.32762277) * s_33) * a_27) + a_27);
    float _e21 = r_5;
    float _e22 = r_5;
    r_5 = ((ay > ax_8) ? (1.5707963 - _e22) : _e21);
    float _e27 = r_5;
    float _e28 = r_5;
    r_5 = ((x_12 < 0.0) ? (3.1415927 - _e28) : _e27);
    float _e34 = r_5;
    float _e35 = r_5;
    return ((y_1 < 0.0) ? -(_e35) : _e34);
}

uint wb_head_occ(vec3 c_16) {
    bool local_117 = false;
    bool local_118 = false;
    bool local_119 = false;
    bool local_120 = false;
    bool local_121 = false;
    bool local_122 = false;
    float x_25 = c_16.x;
    float rho = length(c_16.yz);
    float _e5 = wb_hc(c_16, 777u);
    float _e11 = wb_hc(floor((c_16 / vec3(2.0))), 778u);
    if ((x_25 > (-1.5 - (1.5 * _e11)))) {
        local_117 = (x_25 < 2.6);
    } else {
        local_117 = false;
    }
    bool _e22 = local_117;
    if (_e22) {
        local_118 = (rho > 23.0);
    } else {
        local_118 = false;
    }
    bool _e28 = local_118;
    if (_e28) {
        float _e36 = wb_hc(floor((c_16 / vec3(2.0))), 779u);
        local_119 = (rho < (29.0 + (1.6 * _e36)));
    } else {
        local_119 = false;
    }
    bool _e43 = local_119;
    if (_e43) {
        uint _e58 = wb_blk(WB_M_GUM, ((_e5 > 0.62) ? ((rho < 26.0) ? WB_B_SCULK : WB_B_DEEPSLATE) : ((_e5 < 0.35) ? WB_B_PBLACK : WB_B_BLACK)));
        return _e58;
    }
    if (!((x_25 < -17.0))) {
        local_120 = (x_25 > 0.0);
    } else {
        local_120 = true;
    }
    bool _e67 = local_120;
    if (_e67) {
        return 0u;
    }
    if ((rho < WB_RC)) {
        float _e74 = we_ss(-15.0, -1.0, x_25);
        float _e80 = wb_rib((-(x_25) + 40.0));
        float rw_1 = (mix(WB_RT, 24.0, _e74) - (1.2 * _e80));
        if ((rho >= rw_1)) {
            if ((rho < (rw_1 + 1.0))) {
                float _e93 = wb_rib((-(x_25) + 40.0));
                local_121 = (_e93 < 0.5);
            } else {
                local_121 = false;
            }
            bool _e97 = local_121;
            if (_e97) {
                local_122 = (_e5 < 0.4);
            } else {
                local_122 = false;
            }
            bool _e103 = local_122;
            if (_e103) {
                uint _e106 = wb_blk(WB_M_SCULK, WB_B_SCULK);
                return _e106;
            }
            uint _e113 = wb_blk(WB_M_THROAT, ((_e5 < 0.4) ? WB_B_BLACK : WB_B_DEEPSLATE));
            return _e113;
        }
        return 0u;
    }
    return 4294967295u;
}

float wb_cone(vec3 o_2, vec3 d_7, float A, float B, float x0_2, float x1_, float t_lo_1) {
    bool local_145 = false;
    float best = 1000000000.0;
    int k_16 = 0;
    bool local_146 = false;
    bool local_147 = false;
    bool local_148 = false;
    bool local_149 = false;
    float r0_4 = (A + (B * o_2.x));
    float a2_ = (((d_7.y * d_7.y) + (d_7.z * d_7.z)) - (((B * B) * d_7.x) * d_7.x));
    float b2_2 = (((o_2.y * d_7.y) + (o_2.z * d_7.z)) - ((B * d_7.x) * r0_4));
    float c2_ = (((o_2.y * o_2.y) + (o_2.z * o_2.z)) - (r0_4 * r0_4));
    float disc = ((b2_2 * b2_2) - (a2_ * c2_));
    if (!((disc < 0.0))) {
        local_145 = (abs(a2_) < 1e-9);
    } else {
        local_145 = true;
    }
    bool _e55 = local_145;
    if (_e55) {
        return 1000000000.0;
    }
    float sq = sqrt(disc);
    float ta_5 = ((-(b2_2) - sq) / a2_);
    float tb_5 = ((-(b2_2) + sq) / a2_);
    bool loop_init_17 = true;
    while(true) {
        if (!loop_init_17) {
            int _e107 = k_16;
            k_16 = (_e107 + 1);
        }
        loop_init_17 = false;
        int _e68 = k_16;
        int _e70 = wb_z;
        if ((_e68 < (2 + _e70))) {
        } else {
            break;
        }
        {
            int _e74 = k_16;
            float tt = ((_e74 == 0) ? ta_5 : tb_5);
            float x_26 = (o_2.x + (d_7.x * tt));
            if ((tt > t_lo_1)) {
                float _e85 = best;
                local_146 = (tt < _e85);
            } else {
                local_146 = false;
            }
            bool _e88 = local_146;
            if (_e88) {
                local_147 = (x_26 >= x0_2);
            } else {
                local_147 = false;
            }
            bool _e93 = local_147;
            if (_e93) {
                local_148 = (x_26 <= x1_);
            } else {
                local_148 = false;
            }
            bool _e98 = local_148;
            if (_e98) {
                local_149 = ((A + (B * x_26)) > 0.0);
            } else {
                local_149 = false;
            }
            bool _e106 = local_149;
            if (_e106) {
                best = tt;
            }
        }
    }
    float _e110 = best;
    return _e110;
}

vec2 wb_cyl(vec3 o_3, vec3 rd_10, vec3 a_14, float r_6) {
    vec3 oy = (o_3 - (a_14 * dot(o_3, a_14)));
    vec3 dy = (rd_10 - (a_14 * dot(rd_10, a_14)));
    float qa_1 = dot(dy, dy);
    float qb = dot(oy, dy);
    float qc = (dot(oy, oy) - (r_6 * r_6));
    float disc_1 = ((qb * qb) - (qa_1 * qc));
    if ((qa_1 < 1e-8)) {
        return ((qc < 0.0) ? vec2(0.0, 1000000000.0) : vec2(1.0, 0.0));
    }
    if ((disc_1 < 0.0)) {
        return vec2(1.0, 0.0);
    }
    float sq_1 = sqrt(disc_1);
    return vec2(max(((-(qb) - sq_1) / qa_1), 0.0), ((-(qb) + sq_1) / qa_1));
}

float we_capsule(vec3 ro_4, vec3 rd_12, vec3 a_15, vec3 b_15, float r_7) {
    float y_2 = -1.0;
    bool local_156 = false;
    vec3 ba = (b_15 - a_15);
    vec3 oa_1 = (ro_4 - a_15);
    float baba = dot(ba, ba);
    float bard = dot(ba, rd_12);
    float baoa = dot(ba, oa_1);
    float rdoa = dot(rd_12, oa_1);
    float oaoa = dot(oa_1, oa_1);
    float qa_2 = (baba - (bard * bard));
    float qb_1 = ((baba * rdoa) - (baoa * bard));
    float qc_1 = (((baba * oaoa) - (baoa * baoa)) - ((r_7 * r_7) * baba));
    float h_23 = ((qb_1 * qb_1) - (qa_2 * qc_1));
    if ((h_23 < 0.0)) {
        return -1.0;
    }
    if ((abs(qa_2) > 1e-6)) {
        float t_70 = ((-(qb_1) - sqrt(h_23)) / qa_2);
        y_2 = (baoa + (t_70 * bard));
        float _e40 = y_2;
        if ((_e40 > 0.0)) {
            float _e45 = y_2;
            local_156 = (_e45 < baba);
        } else {
            local_156 = false;
        }
        bool _e48 = local_156;
        if (_e48) {
            return t_70;
        }
    } else {
        y_2 = ((bard > 0.0) ? 0.0 : baba);
    }
    float _e54 = y_2;
    vec3 oc = ((_e54 <= 0.0) ? oa_1 : (ro_4 - b_15));
    float b2_3 = dot(rd_12, oc);
    float c2_1 = (dot(oc, oc) - (r_7 * r_7));
    float h2_1 = ((b2_3 * b2_3) - c2_1);
    if ((h2_1 > 0.0)) {
        return (-(b2_3) - sqrt(h2_1));
    }
    return -1.0;
}

float wb_cap(vec3 ro_5, vec3 rd_13, vec3 a_16, vec3 b_16, float r_8) {
    vec3 ba_1 = (b_16 - a_16);
    float u_29 = clamp((dot((ro_5 - a_16), ba_1) / max(dot(ba_1, ba_1), 1e-6)), 0.0, 1.0);
    if ((length(((ro_5 - a_16) - (ba_1 * u_29))) < r_8)) {
        return 0.0;
    }
    float _e21 = we_capsule(ro_5, rd_13, a_16, b_16, r_8);
    return _e21;
}

float wb_ray_seg(vec3 ro_6, vec3 rd_14, vec3 a_17, vec3 b_17) {
    float v_9 = 0.0;
    float u_11 = 0.0;
    vec3 ba_2 = (b_17 - a_17);
    vec3 oa_2 = (ro_6 - a_17);
    float bb = dot(ba_2, ba_2);
    float bd_3 = dot(ba_2, rd_14);
    float den_3 = (bb - (bd_3 * bd_3));
    if ((den_3 > 1e-6)) {
        v_9 = clamp(((dot(oa_2, ba_2) - (dot(oa_2, rd_14) * bd_3)) / den_3), 0.0, 1.0);
    }
    float _e22 = v_9;
    u_11 = max(dot(((a_17 + (ba_2 * _e22)) - ro_6), rd_14), 0.0);
    float _e30 = u_11;
    v_9 = clamp((dot(((ro_6 + (rd_14 * _e30)) - a_17), ba_2) / max(bb, 1e-6)), 0.0, 1.0);
    float _e41 = v_9;
    u_11 = max(dot(((a_17 + (ba_2 * _e41)) - ro_6), rd_14), 0.0);
    float _e48 = u_11;
    float _e52 = v_9;
    return length((((ro_6 + (rd_14 * _e48)) - a_17) - (ba_2 * _e52)));
}

WbPc wb_piece(uint i_44, uint q_10) {
    float sa = 0.0;
    float _e4 = wb_s1_[i_44];
    float _e7 = wb_s0_[i_44];
    float h_24 = ((_e4 - _e7) / 16.0);
    if ((q_10 < 16u)) {
        vec3 _e13 = wb_cpt(i_44, q_10);
        vec3 _e16 = wb_cpt(i_44, (q_10 + 1u));
        float _e19 = wb_s0_[i_44];
        float _e25 = wb_s0_[i_44];
        return WbPc(_e13, _e16, (_e19 + (h_24 * float(q_10))), (_e25 + (h_24 * float((q_10 + 1u)))));
    }
    float _e34 = wb_s0_[i_44];
    sa = ((_e34 - 120.0) + (40.0 * float((q_10 - 16u))));
    if ((q_10 >= 19u)) {
        float _e48 = wb_s1_[i_44];
        sa = (_e48 + (40.0 * float((q_10 - 19u))));
    }
    float _e55 = sa;
    float sb_2 = (_e55 + 40.0);
    vec3 _e59 = we_o;
    float _e60 = sa;
    WePt _e61 = we_pt(_e60);
    vec3 _e65 = wb_cpt(i_44, 16u);
    vec3 pa_6 = ((q_10 == 19u) ? _e65 : (_e59 + _e61.p));
    vec3 _e70 = we_o;
    WePt _e71 = we_pt(sb_2);
    vec3 _e75 = wb_cpt(i_44, 0u);
    vec3 pb_2 = ((q_10 == 18u) ? _e75 : (_e70 + _e71.p));
    float _e79 = sa;
    return WbPc(pa_6, pb_2, _e79, sb_2);
}

bool wb_near_hole(vec3 ro_7, vec3 rd_15, uint i_45, uint end, float tmax) {
    bool local_157 = false;
    vec3 _e6 = we_o;
    vec3 _e9 = wb_af[i_45];
    vec3 _e12 = wb_at[i_45];
    vec3 k_54 = (_e6 + ((end == 1u) ? _e12 : _e9));
    float _e23 = wb_cap(ro_7, rd_15, (k_54 - vec3(0.0, 130.0, 0.0)), k_54, 125.0);
    if ((_e23 >= 0.0)) {
        local_157 = (_e23 < tmax);
    } else {
        local_157 = false;
    }
    bool _e30 = local_157;
    return _e30;
}

bool wb_arch_box(vec3 ro_8, vec3 rd_16, uint i_46, float m_2, float tmax_1) {
    vec3 _e6 = we_o;
    vec3 _e7 = we_arch_from(i_46);
    vec3 f_25 = (_e6 + _e7);
    vec3 _e9 = we_arch_to(i_46);
    vec3 _e10 = we_arch_from(i_46);
    vec3 to_2 = (_e9 - _e10);
    float w_16 = max(length(to_2.xz), 0.0001);
    vec3 d3_ = vec3((to_2.x / w_16), 0.0, (to_2.z / w_16));
    vec3 z_4 = wb_pl[i_46];
    vec3 q_34 = (ro_8 - f_25);
    vec3 o_7 = vec3(dot(q_34, d3_), q_34.y, dot(q_34, z_4));
    vec3 dv_4 = vec3(dot(rd_16, d3_), rd_16.y, dot(rd_16, z_4));
    vec3 lo_8 = vec3(-(m_2), (min(0.0, to_2.y) - 100.0), -(m_2));
    float _e46 = we_arch_apex(i_46);
    vec3 hi_8 = vec3((w_16 + m_2), ((max(0.0, to_2.y) + _e46) + m_2), m_2);
    vec3 dd_5 = mix(dv_4, vec3(1e-7), lessThan(abs(dv_4), vec3(1e-7)));
    vec3 ta_6 = ((lo_8 - o_7) / dd_5);
    vec3 tb_6 = ((hi_8 - o_7) / dd_5);
    vec3 tn_1 = min(ta_6, tb_6);
    vec3 tf_3 = max(ta_6, tb_6);
    float t0_5 = max(max(tn_1.x, tn_1.y), max(tn_1.z, 0.0));
    float t1_2 = min(min(min(tf_3.x, tf_3.y), tf_3.z), tmax_1);
    vec3 mx = vec3((m_2 - min(m_2, 52.0)), 0.0, (m_2 - min(m_2, 52.0)));
    vec3 ta2_ = (((lo_8 + mx) - o_7) / dd_5);
    vec3 tb2_ = (((hi_8 - mx) - o_7) / dd_5);
    float u0_1 = max(max(min(ta2_, tb2_).x, min(ta2_, tb2_).y), max(min(ta2_, tb2_).z, 0.0));
    float u1_ = min(min(min(max(ta2_, tb2_).x, max(ta2_, tb2_).y), max(ta2_, tb2_).z), tmax_1);
    wb_span = vec2(1.0, 0.0);
    if ((u0_1 < u1_)) {
        float a0_ = (o_7.x + (dv_4.x * u0_1));
        float a1_ = (o_7.x + (dv_4.x * u1_));
        wb_span = vec2((min(a0_, a1_) - min(m_2, 52.0)), (max(a0_, a1_) + min(m_2, 52.0)));
    }
    return (t0_5 < t1_2);
}

bool wb_chord_in(uint i_47, uint j_5) {
    bool local_160 = false;
    bool local_161 = false;
    float _e4 = wb_s1_[i_47];
    float _e7 = wb_s0_[i_47];
    float h_25 = ((_e4 - _e7) / 16.0);
    float _e12 = wb_alpha;
    if ((_e12 > 0.0001)) {
        float _e19 = wb_s0_[i_47];
        float _e26 = wb_sh;
        local_160 = ((_e19 + (h_25 * float((j_5 + 1u)))) > (_e26 - WB_NECK));
    } else {
        local_160 = false;
    }
    bool _e31 = local_160;
    if (_e31) {
        return true;
    }
    float ax_9 = wb_ad[i_47].z;
    float _e39 = we_aw(i_47, (WE_R_TH + j_5));
    float a0_1 = (ax_9 * (1.0 - cos(_e39)));
    float _e48 = we_aw(i_47, ((WE_R_TH + j_5) + 1u));
    float a1_1 = (ax_9 * (1.0 - cos(_e48)));
    float _e56 = wb_span.x;
    if ((max(a0_1, a1_1) >= _e56)) {
        float _e63 = wb_span.y;
        local_161 = (min(a0_1, a1_1) <= _e63);
    } else {
        local_161 = false;
    }
    bool _e66 = local_161;
    return _e66;
}

uint wb_u(uint i_49) {
    uint _e1 = md_len();
    uint _e6 = md_at(min(i_49, (_e1 - 1u)));
    return ((i_49 < _e1) ? _e6 : 0u);
}

vec3 wb_565_(uint c_21) {
    vec3 _e21 = srgb_to_linear(vec3((float(((c_21 >> 11u) & 31u)) / 31.0), (float(((c_21 >> 5u) & 63u)) / 63.0), (float((c_21 & 31u)) / 31.0)));
    return _e21;
}

vec3 wb_tint(uint c_22) {
    if ((c_22 == 65535u)) {
        return vec3(1.0);
    }
    return vec3((float(((c_22 >> 11u) & 31u)) / 31.0), (float(((c_22 >> 5u) & 63u)) / 63.0), (float((c_22 & 31u)) / 31.0));
}

vec2 wb_face_st(uint m_3, vec2 uv_4) {
    vec3 q_35 = (vec3((uvec3(m_3, (m_3 >> 2u), (m_3 >> 4u)) & uvec3(3u))) - vec3(1.0));
    vec3 r_18 = (vec3((uvec3((m_3 >> 6u), (m_3 >> 8u), (m_3 >> 10u)) & uvec3(3u))) - vec3(1.0));
    return fract(((vec2(((q_35.x + (uv_4.x * q_35.z)) + (uv_4.y * r_18.y)), ((q_35.y + (uv_4.x * r_18.x)) + (uv_4.y * r_18.z))) * 0.99999) + vec2(5e-6)));
}

float wb_lod(float t_19) {
    float _e4 = _group_0_binding_4_fs.view_params.w;
    float _e13 = _group_0_binding_4_fs.resolution.w;
    float px_2 = ((2.0 * tan((0.5 * _e4))) * _e13);
    return log2(max(((t_19 * px_2) * 16.0), 0.0001));
}

vec4 wb_tex(uint b_19, uint face, vec2 uv_5, float lod) {
    bool local_194 = false;
    bool local_195 = false;
    vec3 rgb = vec3(0.0);
    bool local_196 = false;
    uint _e5 = wb_u(513u);
    if (!((_e5 != 1065353216u))) {
        local_194 = (b_19 >= WB_NB);
    } else {
        local_194 = true;
    }
    bool _e14 = local_194;
    if (_e14) {
        return vec4(0.04, 0.04, 0.045, 1.0);
    }
    uint o_8 = (516u + (b_19 * WB_BKW));
    uint _e24 = wb_u(o_8);
    uint _e27 = wb_u((o_8 + 1u));
    vec3 _e40 = wb_565_(((face == 0u) ? (_e24 & 65535u) : ((face == 1u) ? (_e27 & 65535u) : (_e24 >> 16u))));
    uint _e46 = wb_u(((o_8 + 2u) + (3u * face)));
    if (!(((_e46 & 1u) == 0u))) {
        local_195 = (lod > 3.5);
    } else {
        local_195 = true;
    }
    bool _e57 = local_195;
    if (_e57) {
        return vec4(_e40, 1.0);
    }
    uint _e65 = wb_u(((o_8 + 4u) + (3u * face)));
    vec2 _e66 = wb_face_st(_e65, uv_5);
    uint _e67 = bs_levels();
    float lv_4 = clamp(lod, 0.0, float((_e67 - 1u)));
    vec4 _e78 = bs_sample(_e66, int(((_e46 >> 2u) & 8191u)), lv_4);
    vec3 _e82 = wb_tint((_e46 >> 16u));
    vec3 _e84 = srgb_to_linear((_e78.xyz * _e82));
    rgb = _e84;
    if (((_e46 & 2u) != 0u)) {
        local_196 = (_e78.w < 0.5);
    } else {
        local_196 = false;
    }
    bool _e96 = local_196;
    if (_e96) {
        rgb = (_e40 * 0.3);
    }
    uint _e104 = wb_u(((o_8 + 3u) + (3u * face)));
    if (((_e104 & 1u) != 0u)) {
        vec4 _e114 = bs_sample(_e66, int(((_e104 >> 2u) & 8191u)), lv_4);
        vec3 _e115 = rgb;
        vec3 _e119 = wb_tint((_e104 >> 16u));
        vec3 _e121 = srgb_to_linear((_e114.xyz * _e119));
        rgb = mix(_e115, _e121, _e114.w);
    }
    float la = max(dot(_e40, vec3(0.3, 0.55, 0.15)), 0.001);
    vec3 _e131 = rgb;
    vec3 _e132 = rgb;
    float _e141 = we_ss(1.5, 3.5, lod);
    return vec4(_e131, mix((dot(_e132, vec3(0.3, 0.55, 0.15)) / la), 1.0, _e141));
}

WbLt wb_lights(vec3 sun_2) {
    float day_2 = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    float up_4 = smoothstep(-0.12, 0.06, sun_2.y);
    float warm = ((1.0 - smoothstep(0.02, 0.4, sun_2.y)) * smoothstep(-0.2, -0.02, sun_2.y));
    vec3 L_2 = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    vec4 _e35 = _group_0_binding_4_fs.sky_color;
    vec3 _e37 = srgb_to_linear(_e35.xyz);
    vec3 sunc = ((mix(vec3(1.25, 1.18, 1.05), vec3(1.4, 0.62, 0.3), warm) * up_4) + (vec3(0.05, 0.07, 0.11) * (1.0 - up_4)));
    vec3 amb = mix(vec3(0.02, 0.025, 0.035), ((_e37 * 0.6) + vec3(0.03)), day_2);
    vec4 _e68 = _group_0_binding_4_fs.fog_color;
    vec3 _e70 = srgb_to_linear(_e68.xyz);
    return WbLt(L_2, sunc, amb, _e70, day_2);
}

vec3 wb_fog(vec3 c_23, float d_8, vec3 rd_20, vec3 fogl) {
    vec3 p_42 = (rd_20 * d_8);
    float cyl = max(length(p_42.xz), abs(p_42.y));
    float r_19 = _group_0_binding_4_fs.view_params.z;
    float _e26 = _group_0_binding_4_fs.fog_color.w;
    float f_26 = (clamp(((cyl - (0.9 * r_19)) / max((0.1 * r_19), 1.0)), 0.0, 1.0) * _e26);
    return mix(mix(c_23, (fogl * 0.72), ((1.0 - exp((-(d_8) * 0.00013))) * 0.75)), fogl, f_26);
}

float wb_band(float b_20, float t_20) {
    bool local_197 = false;
    float _e3 = we_w(WE_FX_T);
    if ((_e3 > 0.0)) {
        local_197 = (t_20 > _e3);
    } else {
        local_197 = false;
    }
    bool _e14 = local_197;
    float sw_2 = (1.0 + (1.5 * (_e14 ? exp(((_e3 - t_20) / 2.5)) : 0.0)));
    return (pow((0.5 + (0.5 * sin((TAU * ((b_20 / 46.0) + (t_20 * 1.1)))))), 6.0) * sw_2);
}

float wb_tip_t() {
    float _e1 = we_w(8712u);
    float _e3 = we_w(8705u);
    return ((_e1 > 0.0) ? _e1 : _e3);
}

bool wb_caught(float t_23) {
    bool local_203 = false;
    bool local_204 = false;
    float _e2 = we_w(WE_EYE_T);
    if ((_e2 > 0.0)) {
        float _e8 = we_w(WE_EYE_T);
        local_203 = (t_23 >= _e8);
    } else {
        local_203 = false;
    }
    bool _e11 = local_203;
    if (_e11) {
        float _e14 = wb_tip_t();
        local_204 = (t_23 < _e14);
    } else {
        local_204 = false;
    }
    bool _e17 = local_204;
    return _e17;
}

float we_body_shade(vec3 p_24, vec3 sun_4, float t_24) {
    float lit_1 = 1.0;
    uint i_50 = 0u;
    vec3 pa_2 = vec3(0.0);
    uint have_1 = 0u;
    uint q_13 = 0u;
    bool _e3 = wb_caught(t_24);
    if (_e3) {
        return 1.0;
    }
    wb_setup_core(t_24);
    bool _e6 = wb_ok;
    if (!(_e6)) {
        return 1.0;
    }
    wb_head_lite();
    vec3 L_3 = normalize(((sun_4.y > -0.04) ? sun_4 : -(sun_4)));
    float _e19 = wb_sh;
    float lo_9 = (_e19 - WE_LEN);
    float _e23 = wb_sh;
    float hi_9 = (_e23 - 30.0);
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            uint _e137 = i_50;
            i_50 = (_e137 + 1u);
        }
        loop_init_18 = false;
        uint _e28 = i_50;
        uint _e30 = wb_n;
        if ((_e28 < _e30)) {
        } else {
            break;
        }
        {
            uint _e32 = i_50;
            float _e35 = wb_alpha;
            bool _e43 = wb_arch_box(p_24, L_3, _e32, (57.5 + ((_e35 > 0.0001) ? 130.0 : 0.0)), 1000000000.0);
            if (!(_e43)) {
                continue;
            }
            uint _e46 = i_50;
            float _e48 = wb_s1_[_e46];
            uint _e50 = i_50;
            float _e52 = wb_s0_[_e50];
            float h_26 = ((_e48 - _e52) / 16.0);
            pa_2 = vec3(0.0);
            have_1 = 99u;
            q_13 = 0u;
            bool loop_init_19 = true;
            while(true) {
                if (!loop_init_19) {
                    uint _e134 = q_13;
                    q_13 = (_e134 + 1u);
                }
                loop_init_19 = false;
                uint _e63 = q_13;
                uint _e66 = wb_zu;
                if ((_e63 < (16u + _e66))) {
                } else {
                    break;
                }
                {
                    uint _e69 = i_50;
                    uint _e70 = q_13;
                    bool _e71 = wb_chord_in(_e69, _e70);
                    if (!(_e71)) {
                        continue;
                    }
                    uint _e73 = have_1;
                    uint _e74 = q_13;
                    if ((_e73 != _e74)) {
                        uint _e76 = i_50;
                        uint _e77 = q_13;
                        vec3 _e78 = wb_cpt(_e76, _e77);
                        pa_2 = _e78;
                    }
                    uint _e79 = i_50;
                    uint _e80 = q_13;
                    vec3 _e83 = wb_cpt(_e79, (_e80 + 1u));
                    uint _e84 = q_13;
                    have_1 = (_e84 + 1u);
                    uint _e88 = i_50;
                    float _e90 = wb_s0_[_e88];
                    uint _e91 = q_13;
                    float sa_3 = (_e90 + (h_26 * float(_e91)));
                    vec3 _e95 = pa_2;
                    WbPc pc_4 = WbPc(_e95, _e83, sa_3, (sa_3 + h_26));
                    pa_2 = _e83;
                    float a_28 = max(pc_4.sa, lo_9);
                    float bb_1 = min(pc_4.sb, hi_9);
                    if ((bb_1 > a_28)) {
                        float u0_2 = ((a_28 - pc_4.sa) / (pc_4.sb - pc_4.sa));
                        float u1_1 = ((bb_1 - pc_4.sa) / (pc_4.sb - pc_4.sa));
                        float _e121 = wb_ray_seg(p_24, L_3, mix(pc_4.a, pc_4.b, u0_2), mix(pc_4.a, pc_4.b, u1_1));
                        float _e123 = wb_sh;
                        float _e125 = wb_taper((_e123 - a_28));
                        float rr_2 = (33.0 * _e125);
                        float _e127 = lit_1;
                        float _e132 = we_ss((rr_2 - 9.0), (rr_2 + 7.0), _e121);
                        lit_1 = min(_e127, _e132);
                    }
                }
            }
        }
    }
    vec3 _e141 = wb_lho;
    vec3 _e143 = wb_lhx;
    vec3 hc_1 = (_e141 + (_e143 * 10.0));
    vec3 _e148 = wb_lhx;
    vec3 _e153 = wb_lhx;
    float _e157 = wb_ray_seg(p_24, L_3, (hc_1 - (_e148 * 25.0)), (hc_1 + (_e153 * 10.0)));
    float _e159 = wb_open;
    float _e161 = wb_gape;
    float rh = (32.0 + (22.0 * max(_e159, _e161)));
    float _e167 = lit_1;
    float _e172 = we_ss((rh - 9.0), (rh + 8.0), _e157);
    lit_1 = min(_e167, _e172);
    float _e174 = lit_1;
    return _e174;
}

vec2 wb_near_s(vec3 p_25) {
    float bs = 0.0;
    float bd = 1000000000.0;
    float s_12 = 0.0;
    int k_19 = 0;
    float sk = 0.0;
    float _e2 = wb_sh;
    bs = _e2;
    float _e7 = wb_sh;
    s_12 = (_e7 - 20.0);
    bool loop_init_20 = true;
    while(true) {
        if (!loop_init_20) {
            int _e65 = k_19;
            k_19 = (_e65 + 1);
        }
        loop_init_20 = false;
        int _e13 = k_19;
        int _e15 = wb_z;
        if ((_e13 < (50 + _e15))) {
        } else {
            break;
        }
        {
            float _e20 = wb_sh;
            int _e23 = k_19;
            sk = ((_e20 - 20.0) - (40.0 * float(_e23)));
            int _e29 = k_19;
            if ((_e29 >= 47)) {
                float _e32 = s_12;
                sk = _e32;
            }
            float _e33 = sk;
            WePt _e34 = we_pt(_e33);
            vec3 _e36 = we_o;
            vec3 v_14 = ((p_25 - _e36) - _e34.p);
            float d_30 = length(v_14);
            int _e41 = k_19;
            if ((_e41 < 47)) {
                float _e44 = bd;
                if ((d_30 < _e44)) {
                    bd = d_30;
                    float _e46 = sk;
                    bs = _e46;
                }
                int _e47 = k_19;
                if ((_e47 == 46)) {
                    float _e50 = bs;
                    s_12 = _e50;
                }
            } else {
                float _e51 = sk;
                float _e59 = wb_sh;
                float _e63 = wb_sh;
                s_12 = clamp((_e51 + clamp(dot(v_14, _e34.t), -40.0, 40.0)), (_e59 - WE_LEN), _e63);
                bd = d_30;
            }
        }
    }
    float _e68 = s_12;
    float _e69 = bd;
    return vec2(_e68, _e69);
}

float we_body_sd(vec3 p_26, float t_25) {
    bool local_205 = false;
    float d_9 = 1000000000.0;
    uint i_51 = 0u;
    uint q_14 = 0u;
    bool local_206 = false;
    bool near_run = false;
    uint i_52 = 0u;
    bool local_207 = false;
    bool local_208 = false;
    bool local_209 = false;
    vec2 ns = vec2(0.0);
    bool _e2 = wb_caught(t_25);
    if (_e2) {
        local_205 = (length(p_26) < 1.0);
    } else {
        local_205 = false;
    }
    bool _e9 = local_205;
    if (_e9) {
        return -1.0;
    }
    wb_setup_core(t_25);
    bool _e12 = wb_ok;
    if (!(_e12)) {
        return 1000000000.0;
    }
    wb_head_lite();
    float _e19 = wb_sh;
    float lo_10 = (_e19 - WE_LEN);
    float _e23 = wb_sh;
    float hi_10 = (_e23 - 30.0);
    bool loop_init_21 = true;
    while(true) {
        if (!loop_init_21) {
            uint _e118 = i_51;
            i_51 = (_e118 + 1u);
        }
        loop_init_21 = false;
        uint _e28 = i_51;
        uint _e30 = wb_n;
        if ((_e28 < _e30)) {
        } else {
            break;
        }
        {
            q_14 = 0u;
            bool loop_init_22 = true;
            while(true) {
                if (!loop_init_22) {
                    uint _e115 = q_14;
                    q_14 = (_e115 + 1u);
                }
                loop_init_22 = false;
                uint _e34 = q_14;
                uint _e37 = wb_zu;
                if ((_e34 < (WB_NPC + _e37))) {
                } else {
                    break;
                }
                {
                    uint _e40 = q_14;
                    if ((_e40 >= 16u)) {
                        vec3 _e46 = we_o;
                        uint _e49 = i_51;
                        vec3 _e51 = wb_af[_e49];
                        uint _e53 = i_51;
                        vec3 _e55 = wb_at[_e53];
                        uint _e56 = q_14;
                        local_206 = (length(((p_26 - _e46) - ((_e56 >= 19u) ? _e55 : _e51))) > 260.0);
                    } else {
                        local_206 = false;
                    }
                    bool _e65 = local_206;
                    if (_e65) {
                        continue;
                    }
                    uint _e66 = i_51;
                    uint _e67 = q_14;
                    WbPc _e68 = wb_piece(_e66, _e67);
                    float a_29 = max(_e68.sa, lo_10);
                    float bb_2 = min(_e68.sb, hi_10);
                    if ((bb_2 > a_29)) {
                        vec3 qa_3 = mix(_e68.a, _e68.b, ((a_29 - _e68.sa) / (_e68.sb - _e68.sa)));
                        vec3 qb_2 = mix(_e68.a, _e68.b, ((bb_2 - _e68.sa) / (_e68.sb - _e68.sa)));
                        vec3 ba_3 = (qb_2 - qa_3);
                        float u_30 = clamp((dot((p_26 - qa_3), ba_3) / max(dot(ba_3, ba_3), 1e-6)), 0.0, 1.0);
                        float _e102 = d_9;
                        float _e108 = wb_sh;
                        float _e111 = wb_taper((_e108 - mix(a_29, bb_2, u_30)));
                        d_9 = min(_e102, (length(((p_26 - qa_3) - (ba_3 * u_30))) - (33.0 * _e111)));
                    }
                }
            }
        }
    }
    vec3 _e122 = wb_lho;
    vec3 _e124 = wb_lhx;
    vec3 hc_2 = (_e122 - (_e124 * 18.0));
    vec3 _e129 = wb_lhx;
    vec3 ba_4 = (_e129 * 40.0);
    float u_31 = clamp((dot((p_26 - hc_2), ba_4) / dot(ba_4, ba_4)), 0.0, 1.0);
    float _e139 = d_9;
    float _e147 = wb_open;
    float _e149 = wb_gape;
    d_9 = min(_e139, (length(((p_26 - hc_2) - (ba_4 * u_31))) - (34.0 - ((18.0 * u_31) * (1.0 - max(_e147, _e149))))));
    float _e158 = d_9;
    near_run = (_e158 < 60.0);
    bool loop_init_23 = true;
    while(true) {
        if (!loop_init_23) {
            uint _e229 = i_52;
            i_52 = (_e229 + 1u);
        }
        loop_init_23 = false;
        uint _e164 = i_52;
        uint _e166 = wb_n;
        if ((_e164 < _e166)) {
        } else {
            break;
        }
        {
            vec3 _e169 = we_o;
            uint _e171 = i_52;
            vec3 _e172 = we_run_from(_e171);
            vec2 a0_2 = (_e169.xz + _e172.xz);
            vec3 _e176 = we_o;
            uint _e179 = i_52;
            vec3 _e181 = wb_af[_e179];
            vec2 ab_5 = ((_e176.xz + _e181.xz) - a0_2);
            float u_32 = clamp((dot((p_26.xz - a0_2), ab_5) / max(dot(ab_5, ab_5), 1e-6)), 0.0, 1.0);
            bool _e195 = near_run;
            if (!(_e195)) {
                if ((length(((p_26.xz - a0_2) - (ab_5 * u_32))) < 110.0)) {
                    float _e211 = we_o.y;
                    uint _e213 = i_52;
                    float _e216 = wb_af[_e213].y;
                    uint _e217 = i_52;
                    vec3 _e218 = we_run_from(_e217);
                    local_208 = (p_26.y < ((_e211 + max(_e216, _e218.y)) + 10.0));
                } else {
                    local_208 = false;
                }
                bool _e226 = local_208;
                local_207 = _e226;
            } else {
                local_207 = true;
            }
            bool _e228 = local_207;
            near_run = _e228;
        }
    }
    float _e232 = d_9;
    if ((_e232 > -6.0)) {
        bool _e237 = near_run;
        local_209 = _e237;
    } else {
        local_209 = false;
    }
    bool _e239 = local_209;
    if (_e239) {
        float _e240 = we_eye_s(t_25);
        ns = vec2(_e240, 0.0);
        vec4 _e244 = we_eye(t_25);
        if ((_e244.w > 0.5)) {
            vec3 _e250 = we_o;
            float _e253 = ns.x;
            WePt _e254 = we_pt(_e253);
            ns.y = length(((p_26 - _e250) - _e254.p));
        } else {
            vec2 _e258 = wb_near_s(p_26);
            ns = _e258;
        }
        float _e259 = d_9;
        float _e261 = ns.y;
        float _e263 = wb_sh;
        float _e265 = ns.x;
        float _e267 = wb_taper((_e263 - _e265));
        d_9 = min(_e259, (_e261 - (33.0 * _e267)));
    }
    float _e271 = d_9;
    return _e271;
}

float we_body_hit_coarse(vec3 ro_12, vec3 rd_23, float tmax_4, float t_26) {
    float best_1 = 0.0;
    uint i_53 = 0u;
    bool local_210 = false;
    bool local_211 = false;
    vec3 pa_3 = vec3(0.0);
    uint have_2 = 0u;
    uint q_15 = 0u;
    bool local_212 = false;
    uint end_2 = 0u;
    uint q_16 = 0u;
    bool local_213 = false;
    bool local_214 = false;
    wb_setup_core(t_26);
    bool _e5 = wb_ok;
    if (!(_e5)) {
        return WE_MISS;
    }
    wb_head_lite();
    best_1 = min(tmax_4, WE_MISS);
    float _e12 = wb_sh;
    float lo_11 = (_e12 - WE_LEN);
    float _e16 = wb_sh;
    float hi_11 = (_e16 - 30.0);
    bool loop_init_24 = true;
    while(true) {
        if (!loop_init_24) {
            uint _e211 = i_53;
            i_53 = (_e211 + 1u);
        }
        loop_init_24 = false;
        uint _e21 = i_53;
        uint _e23 = wb_n;
        if ((_e21 < _e23)) {
        } else {
            break;
        }
        {
            uint _e26 = i_53;
            float _e28 = wb_s1_[_e26];
            if (!(((_e28 + 120.0) < lo_11))) {
                uint _e36 = i_53;
                float _e38 = wb_s0_[_e36];
                local_210 = ((_e38 - 120.0) > hi_11);
            } else {
                local_210 = true;
            }
            bool _e43 = local_210;
            if (!(_e43)) {
                uint _e47 = i_53;
                float _e50 = wb_alpha;
                float _e57 = best_1;
                bool _e58 = wb_arch_box(ro_12, rd_23, _e47, (44.0 + ((_e50 > 0.0001) ? 130.0 : 0.0)), _e57);
                local_211 = !(_e58);
            } else {
                local_211 = true;
            }
            bool _e61 = local_211;
            if (_e61) {
                continue;
            }
            uint _e63 = i_53;
            float _e65 = wb_s1_[_e63];
            uint _e67 = i_53;
            float _e69 = wb_s0_[_e67];
            float h_27 = ((_e65 - _e69) / 16.0);
            pa_3 = vec3(0.0);
            have_2 = 99u;
            q_15 = 0u;
            bool loop_init_25 = true;
            while(true) {
                if (!loop_init_25) {
                    uint _e139 = q_15;
                    q_15 = (_e139 + 1u);
                }
                loop_init_25 = false;
                uint _e80 = q_15;
                uint _e83 = wb_zu;
                if ((_e80 < (16u + _e83))) {
                } else {
                    break;
                }
                {
                    uint _e86 = i_53;
                    uint _e87 = q_15;
                    bool _e88 = wb_chord_in(_e86, _e87);
                    if (!(_e88)) {
                        continue;
                    }
                    uint _e90 = have_2;
                    uint _e91 = q_15;
                    if ((_e90 != _e91)) {
                        uint _e93 = i_53;
                        uint _e94 = q_15;
                        vec3 _e95 = wb_cpt(_e93, _e94);
                        pa_3 = _e95;
                    }
                    uint _e96 = i_53;
                    uint _e97 = q_15;
                    vec3 _e100 = wb_cpt(_e96, (_e97 + 1u));
                    uint _e101 = q_15;
                    have_2 = (_e101 + 1u);
                    uint _e105 = i_53;
                    float _e107 = wb_s0_[_e105];
                    uint _e108 = q_15;
                    float sa_4 = (_e107 + (h_27 * float(_e108)));
                    float a_30 = max(sa_4, lo_11);
                    float bb_3 = min((sa_4 + h_27), hi_11);
                    if ((bb_3 > a_30)) {
                        vec3 _e116 = pa_3;
                        vec3 _e120 = pa_3;
                        float _e126 = wb_sh;
                        float _e128 = wb_taper((_e126 - a_30));
                        float _e130 = we_capsule(ro_12, rd_23, mix(_e116, _e100, ((a_30 - sa_4) / h_27)), mix(_e120, _e100, ((bb_3 - sa_4) / h_27)), (WE_R * _e128));
                        if ((_e130 > 0.0)) {
                            float _e135 = best_1;
                            local_212 = (_e130 < _e135);
                        } else {
                            local_212 = false;
                        }
                        bool _e138 = local_212;
                        if (_e138) {
                            best_1 = _e130;
                        }
                    }
                    pa_3 = _e100;
                }
            }
            end_2 = 0u;
            bool loop_init_26 = true;
            while(true) {
                if (!loop_init_26) {
                    uint _e208 = end_2;
                    end_2 = (_e208 + 1u);
                }
                loop_init_26 = false;
                uint _e144 = end_2;
                uint _e147 = wb_zu;
                if ((_e144 < (2u + _e147))) {
                } else {
                    break;
                }
                {
                    uint _e150 = i_53;
                    uint _e151 = end_2;
                    float _e152 = best_1;
                    bool _e153 = wb_near_hole(ro_12, rd_23, _e150, _e151, _e152);
                    if (!(_e153)) {
                        continue;
                    }
                    uint _e157 = end_2;
                    q_16 = (16u + (3u * _e157));
                    bool loop_init_27 = true;
                    while(true) {
                        if (!loop_init_27) {
                            uint _e205 = q_16;
                            q_16 = (_e205 + 1u);
                        }
                        loop_init_27 = false;
                        uint _e161 = q_16;
                        uint _e164 = end_2;
                        if ((_e161 < (19u + (3u * _e164)))) {
                        } else {
                            break;
                        }
                        {
                            uint _e168 = i_53;
                            uint _e169 = q_16;
                            WbPc _e170 = wb_piece(_e168, _e169);
                            float a_31 = max(_e170.sa, lo_11);
                            float bb_4 = min(_e170.sb, hi_11);
                            if ((bb_4 > a_31)) {
                                float _e192 = wb_sh;
                                float _e194 = wb_taper((_e192 - a_31));
                                float _e196 = we_capsule(ro_12, rd_23, mix(_e170.a, _e170.b, ((a_31 - _e170.sa) / 40.0)), mix(_e170.a, _e170.b, ((bb_4 - _e170.sa) / 40.0)), (WE_R * _e194));
                                if ((_e196 > 0.0)) {
                                    float _e201 = best_1;
                                    local_213 = (_e196 < _e201);
                                } else {
                                    local_213 = false;
                                }
                                bool _e204 = local_213;
                                if (_e204) {
                                    best_1 = _e196;
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    vec3 _e215 = wb_lho;
    vec3 _e217 = wb_lhx;
    vec3 hc_3 = (_e215 - (_e217 * 18.0));
    vec3 _e222 = wb_lhx;
    float _e227 = wb_open;
    float _e229 = wb_gape;
    float _e237 = we_capsule(ro_12, rd_23, hc_3, (hc_3 + (_e222 * 40.0)), (34.0 - (10.0 * (1.0 - max(_e227, _e229)))));
    if ((_e237 > 0.0)) {
        float _e242 = best_1;
        local_214 = (_e237 < _e242);
    } else {
        local_214 = false;
    }
    bool _e245 = local_214;
    if (_e245) {
        best_1 = _e237;
    }
    float _e247 = best_1;
    float _e248 = best_1;
    return ((_e248 < min(tmax_4, WE_MISS)) ? _e247 : WE_MISS);
}

bool we_body_head_near(vec3 rd_24, float tmax_5, float t_27) {
    bool local_215 = false;
    bool local_216 = false;
    wb_setup_core(t_27);
    bool _e4 = wb_ok;
    if (!(_e4)) {
        return false;
    }
    wb_head_lite();
    float _e8 = wb_open;
    float _e10 = wb_gape;
    float hr = (92.0 + (42.0 * max(_e8, _e10)));
    vec3 _e17 = wb_lho;
    vec3 _e19 = wb_lhx;
    vec3 hc_4 = (_e17 + (_e19 * 8.0));
    float hb = dot(hc_4, rd_24);
    float hd_3 = (dot(hc_4, hc_4) - (hb * hb));
    if ((hd_3 < (hr * hr))) {
        local_215 = ((hb + hr) > 0.0);
    } else {
        local_215 = false;
    }
    bool _e35 = local_215;
    if (_e35) {
        local_216 = ((hb - sqrt(((hr * hr) - hd_3))) < tmax_5);
    } else {
        local_216 = false;
    }
    bool _e44 = local_216;
    return _e44;
}

WbFr wb_tfr(float s_13, vec3 tg) {
    vec3 side_1 = vec3(0.0);
    uint i_54 = 0u;
    uint _e3 = wb_n;
    vec3 _e6 = wb_plane((_e3 - 1u));
    side_1 = _e6;
    bool loop_init_28 = true;
    while(true) {
        if (!loop_init_28) {
            uint _e47 = i_54;
            i_54 = (_e47 + 1u);
        }
        loop_init_28 = false;
        uint _e10 = i_54;
        uint _e12 = wb_n;
        if ((_e10 < _e12)) {
        } else {
            break;
        }
        {
            uint _e14 = i_54;
            float _e15 = we_arch_s0_(_e14);
            if ((s_13 < _e15)) {
                uint _e17 = i_54;
                float _e18 = we_run_s(_e17);
                float m_28 = min(50.0, (0.3 * (_e15 - _e18)));
                vec3 _e24 = wb_sign_plane();
                uint _e25 = i_54;
                vec3 _e30 = wb_plane((max(_e25, 1u) - 1u));
                uint _e31 = i_54;
                uint _e35 = i_54;
                vec3 _e36 = wb_plane(_e35);
                float _e39 = we_ss((_e18 + m_28), (_e15 - m_28), s_13);
                vec3 _e40 = wb_slerp_h(((_e31 > 0u) ? _e30 : _e24), _e36, _e39);
                side_1 = _e40;
                break;
            }
            uint _e41 = i_54;
            float _e42 = we_arch_len(_e41);
            if ((s_13 <= (_e15 + _e42))) {
                uint _e45 = i_54;
                vec3 _e46 = wb_plane(_e45);
                side_1 = _e46;
                break;
            }
        }
    }
    vec3 _e52 = side_1;
    WbFr _e53 = wb_frame_safe(vec3(0.0), tg, _e52);
    return _e53;
}

float wb_tcell(vec2 c_25) {
    float h_4 = 0.0;
    uint k_55 = uint((((int(c_25.y) % 108) + 108) % 108));
    float _e16 = wb_h(uint((int(c_25.x) + 100000)), k_55, 71u);
    float _e23 = wb_rib((c_25.x + 0.5));
    h_4 = (floor((_e16 * 1.9)) + (2.0 * _e23));
    float _e28 = h_4;
    return (((k_55 % 9u) == 0u) ? 0.0 : _e28);
}

vec3 we_throat_glow(float s_14, float t_30) {
    float _e4 = wb_sh;
    float _e6 = wb_band((_e4 - s_14), t_30);
    return (WB_TEAL * (0.06 + (0.55 * _e6)));
}

float we_ellipsoid(vec3 rd_27, vec3 c_26, vec3 r_9) {
    vec3 oc_1 = (-(c_26) / r_9);
    vec3 d_31 = (rd_27 / r_9);
    float a_32 = dot(d_31, d_31);
    float b_36 = dot(oc_1, d_31);
    float cc_1 = (dot(oc_1, oc_1) - 1.0);
    float h_28 = ((b_36 * b_36) - (a_32 * cc_1));
    if ((h_28 < 0.0)) {
        return -1.0;
    }
    return ((-(b_36) - sqrt(h_28)) / a_32);
}

vec3 we_debug(vec2 uv_7, vec3 rd_28, float scene_len_3, vec3 col_2) {
    vec3 out_2 = vec3(0.0);
    float tr_2 = 1000000000.0;
    float tg_1 = 1000000000.0;
    float err = 0.0;
    uint k_21 = 0u;
    float herr = 0.0;
    uint k_22 = 0u;
    bool local_239 = false;
    bool local_240 = false;
    bool local_241 = false;
    float _e5 = we_w(WE_DBG_T);
    uint m_29 = uint(_e5);
    if ((m_29 == 0u)) {
        return col_2;
    }
    out_2 = col_2;
    bool loop_init_29 = true;
    while(true) {
        if (!loop_init_29) {
            uint _e63 = k_21;
            k_21 = (_e63 + 1u);
        }
        loop_init_29 = false;
        uint _e18 = k_21;
        if ((_e18 < min(m_29, 64u))) {
        } else {
            break;
        }
        {
            uint _e24 = k_21;
            uint o_9 = (16385u + (4u * _e24));
            float _e27 = we_w(o_9);
            float _e30 = we_w((o_9 + 1u));
            float _e33 = we_w((o_9 + 2u));
            float _e36 = we_w((o_9 + 3u));
            vec3 pr = vec3(_e30, _e33, _e36);
            vec3 _e38 = we_point(_e27);
            float _e39 = err;
            err = max(_e39, length((pr - _e38)));
            vec3 _e44 = we_o;
            float _e48 = we_ellipsoid(rd_28, (_e44 + pr), vec3(3.0));
            if ((_e48 > 0.0)) {
                float _e51 = tr_2;
                tr_2 = min(_e51, _e48);
            }
            vec3 _e54 = we_o;
            float _e58 = we_ellipsoid(rd_28, (_e54 + _e38), vec3(3.0));
            if ((_e58 > 0.0)) {
                float _e61 = tg_1;
                tg_1 = min(_e61, _e58);
            }
        }
    }
    float _e67 = we_w(16641u);
    uint q_36 = uint(_e67);
    bool loop_init_30 = true;
    while(true) {
        if (!loop_init_30) {
            uint _e96 = k_22;
            k_22 = (_e96 + 1u);
        }
        loop_init_30 = false;
        uint _e73 = k_22;
        if ((_e73 < min(q_36, 64u))) {
        } else {
            break;
        }
        {
            float _e77 = herr;
            uint _e81 = k_22;
            float _e84 = we_w(((16641u + 1u) + (2u * _e81)));
            float _e85 = we_head(_e84);
            uint _e89 = k_22;
            float _e92 = we_w(((16641u + 2u) + (2u * _e89)));
            herr = max(_e77, abs((_e85 - _e92)));
        }
    }
    float _e99 = tr_2;
    float _e100 = tg_1;
    float near_4 = min(_e99, _e100);
    if ((near_4 < (scene_len_3 + 2.0))) {
        local_239 = (near_4 < 100000000.0);
    } else {
        local_239 = false;
    }
    bool _e110 = local_239;
    if (_e110) {
        float _e119 = tr_2;
        float _e120 = tg_1;
        float _e127 = tr_2;
        float _e128 = tg_1;
        out_2 = ((abs((_e127 - _e128)) < 0.5) ? vec3(1.0, 0.85, 0.0) : ((_e119 < _e120) ? vec3(0.9, 0.05, 0.05) : vec3(0.0, 0.9, 0.1)));
    }
    if ((uv_7.x < 0.06)) {
        local_240 = (uv_7.y < 0.06);
    } else {
        local_240 = false;
    }
    bool _e143 = local_240;
    if (_e143) {
        float _e152 = err;
        if ((_e152 < 0.05)) {
            float _e157 = herr;
            local_241 = (_e157 < 0.05);
        } else {
            local_241 = false;
        }
        bool _e161 = local_241;
        out_2 = (_e161 ? vec3(0.0, 0.8, 0.0) : vec3(0.9, 0.0, 0.0));
    }
    vec3 _e163 = out_2;
    return _e163;
}

vec3 wef_knot(uint h_6) {
    vec3 _e3 = we_arch_to((h_6 / 2u));
    vec3 _e6 = we_arch_from((h_6 / 2u));
    return (((h_6 & 1u) == 0u) ? _e6 : _e3);
}

float wef_tb(uint h_7) {
    float _e3 = we_arch_t_out((h_7 / 2u));
    return (((h_7 & 1u) == 0u) ? _e3 : -10000.0);
}

float wef_ti(uint h_8) {
    float _e3 = we_arch_t_in((h_8 / 2u));
    return (((h_8 & 1u) == 1u) ? _e3 : -10000.0);
}

float wef_lw(uint i_56, uint w_6) {
    bool local_242 = false;
    float _e3 = we_w(WE_LAND_T);
    if (!((_e3 < 0.5))) {
        uint _e9 = we_n();
        local_242 = (i_56 >= _e9);
    } else {
        local_242 = true;
    }
    bool _e12 = local_242;
    if (_e12) {
        return -1.0;
    }
    float _e19 = we_w(((8416u + (16u * i_56)) + w_6));
    return ((_e19 > 0.0) ? _e19 : -1.0);
}

float wef_tail_in(uint h_9) {
    uint i_84 = (h_9 / 2u);
    float _e6 = wef_lw((i_84 + 1u), 11u);
    if ((_e6 > 0.0)) {
        return _e6;
    }
    float _e9 = we_arch_t_in(i_84);
    float _e12 = we_aw(i_84, WE_R_VIN);
    return (_e9 + (WE_LEN / max(_e12, 60.0)));
}

float wef_tail_out(uint h_10) {
    uint i_85 = (h_10 / 2u);
    float _e4 = wef_lw(i_85, 12u);
    if ((_e4 > 0.0)) {
        return _e4;
    }
    float _e9 = wef_tail_in((h_10 + 1u));
    float _e10 = we_arch_len(i_85);
    float _e12 = we_aw(i_85, WE_R_VIN);
    return (_e9 - (_e10 / max(_e12, 60.0)));
}

float wef_sb(uint h_11) {
    uint i_86 = (h_11 / 2u);
    if ((i_86 == 0u)) {
        return 1.0;
    }
    float _e6 = we_arch_apex(i_86);
    float _e22 = fh21_(vec2(float(i_86), 3.7));
    return (clamp((0.45 + (0.4 * sqrt((max(_e6, 1.0) / WE_APEX)))), 0.45, 0.85) * (0.9 + (0.2 * _e22)));
}

float wef_bs(uint h_12) {
    bool local_243 = false;
    uint i_87 = (h_12 / 2u);
    float _e3 = we_arch_apex(i_87);
    uint _e18 = we_n();
    if (!(((i_87 + 1u) == _e18))) {
        vec4 _e23 = we_arch_hold(i_87);
        local_243 = (_e23.x >= 0.0);
    } else {
        local_243 = true;
    }
    bool _e28 = local_243;
    return (clamp((0.4 + (0.6 * sqrt((max(_e3, 1.0) / WE_APEX)))), 0.5, 1.0) * (_e28 ? 1.0 : 0.85));
}

bool wef_gone(float t_32) {
    bool local_244 = false;
    uint _e1 = we_n();
    if ((_e1 > 0u)) {
        float _e10 = wef_tail_in(((2u * _e1) - 1u));
        local_244 = (t_32 > (_e10 + 2.0));
    } else {
        local_244 = false;
    }
    bool _e15 = local_244;
    return _e15;
}

float wef_end() {
    float _e1 = we_w(2050u);
    if ((_e1 > 0.0)) {
        return _e1;
    }
    uint _e4 = we_n();
    if ((_e4 == 0u)) {
        return WE_LEN_S;
    }
    float _e13 = wef_tail_in(((2u * _e4) - 1u));
    return max(WE_LEN_S, (_e13 + 15.0));
}

float wef_fade(float t_33) {
    float _e1 = wef_end();
    return (1.0 - smoothstep((_e1 - 7.0), _e1, t_33));
}

float wef_vh(vec2 p_27) {
    vec2 q_37 = fract((p_27 * vec2(0.1031, 0.103)));
    vec2 r_20 = (q_37 + vec2(dot(q_37, (q_37.yx + vec2(33.33)))));
    return fract(((r_20.x + r_20.y) * r_20.x));
}

float wef_vn(vec2 p_28) {
    vec2 i_88 = floor(p_28);
    vec2 f_27 = (p_28 - i_88);
    vec2 u_33 = ((f_27 * f_27) * (vec2(3.0) - (2.0 * f_27)));
    float _e10 = wef_vh(i_88);
    float _e15 = wef_vh((i_88 + vec2(1.0, 0.0)));
    float _e22 = wef_vh((i_88 + vec2(0.0, 1.0)));
    float _e27 = wef_vh((i_88 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_33.x), mix(_e22, _e27, u_33.x), u_33.y);
}

float wef_b(float q2_) {
    float u_34 = max((1.0 - q2_), 0.0);
    return (u_34 * u_34);
}

void wef_begin(float t_34) {
    WeMnd _e2 = we_mound(t_34);
    wef_m = _e2;
    vec2 _e5 = we_sdir;
    wef_hd = _e5;
    int _e8 = wef_m.arch;
    if ((_e8 >= 0)) {
        int _e13 = wef_m.arch;
        uint i_89 = uint(_e13);
        vec3 _e15 = we_arch_from(i_89);
        vec3 _e17 = we_run_from(i_89);
        vec2 d_32 = (_e15.xz - _e17.xz);
        if ((dot(d_32, d_32) > 1.0)) {
            wef_hd = normalize(d_32);
            return;
        } else {
            return;
        }
    } else {
        return;
    }
}

float wef_dome_lift(vec2 x_13, float dh, float t_35) {
    if ((dh <= 0.01)) {
        return 0.0;
    }
    float _e15 = wef_vn(((x_13 * 0.05) + vec2(3.0, 9.0)));
    float q2_3 = ((dot(x_13, x_13) / 2025.0) * (0.85 + (0.3 * _e15)));
    float shiver = (1.0 + ((0.05 * (dh / WE_DOME_H)) * sin((((t_35 * 37.0) + (x_13.x * 0.9)) + (x_13.y * 0.6)))));
    float _e39 = wef_b(q2_3);
    return ((dh * _e39) * shiver);
}

float wef_lift_at(vec2 x_14, vec2 mc, float mh_1, vec2 dir_2, vec2 dc, float dh_1, float t_36) {
    float lift = 0.0;
    float m_4 = 0.0;
    if ((mh_1 > 0.01)) {
        vec2 d_33 = (x_14 - mc);
        float u_35 = dot(d_33, dir_2);
        float v_15 = ((d_33.x * dir_2.y) - (d_33.y * dir_2.x));
        float _e27 = wef_vn(((x_14 * 0.04) + vec2(0.0, (t_36 * 0.35))));
        float hb_1 = (mh_1 * (0.8 + (0.4 * _e27)));
        float ua = (u_35 / (WE_MOUND_R * ((u_35 > 0.0) ? 0.95 : 1.4)));
        float _e48 = wef_vn(((x_14 * 0.06) + vec2(7.0, 1.0)));
        float va = (v_15 / (WE_MOUND_R * (0.85 + (0.3 * _e48))));
        float _e58 = wef_b(((ua * ua) + (va * va)));
        m_4 = _e58;
        float ub_1 = ((u_35 - 32.5) / 13.0);
        float vb = (v_15 / 33.75);
        float _e66 = m_4;
        float _e70 = wef_b(((ub_1 * ub_1) + (vb * vb)));
        m_4 = (_e66 + (0.16 * _e70));
        float us = ((u_35 + 43.75) / 24.0);
        float vs = (v_15 / 15.000001);
        float _e80 = m_4;
        float _e84 = wef_b(((us * us) + (vs * vs)));
        m_4 = (_e80 - (0.2 * _e84));
        float _e88 = m_4;
        lift = ((hb_1 * _e88) * (1.0 + (0.07 * sin(((t_36 * 5.3) - (u_35 * 0.15))))));
    }
    float _e101 = lift;
    float _e103 = wef_dome_lift((x_14 - dc), dh_1, t_36);
    return (_e101 + _e103);
}

vec2 wef_crack(vec2 x_16, float g) {
    float d1_ = 9.0;
    float d2_ = 9.0;
    int a_18 = -1;
    int b_22 = 0;
    if ((g <= 0.0)) {
        return vec2(0.0);
    }
    float r_21 = length(x_16);
    float open = (g * smoothstep(((51.75 * g) + 4.0), (11.25 * g), r_21));
    if ((open <= 0.001)) {
        return vec2(0.0);
    }
    float ang_8 = atan(x_16.y, x_16.x);
    float _e32 = wef_vn((x_16 * 0.11));
    float _e38 = wef_vn(((x_16 * 0.11) + vec2(5.0)));
    vec2 q_38 = (vec2((r_21 / 7.5), ((ang_8 * max(r_21, 6.0)) / 10.0)) + (vec2(_e32, _e38) * 0.8));
    vec2 i_90 = floor(q_38);
    vec2 f_28 = (q_38 - i_90);
    bool loop_init_31 = true;
    while(true) {
        if (!loop_init_31) {
            int _e88 = a_18;
            a_18 = (_e88 + 1);
        }
        loop_init_31 = false;
        int _e51 = a_18;
        if ((_e51 <= 1)) {
        } else {
            break;
        }
        {
            b_22 = -1;
            bool loop_init_32 = true;
            while(true) {
                if (!loop_init_32) {
                    int _e85 = b_22;
                    b_22 = (_e85 + 1);
                }
                loop_init_32 = false;
                int _e56 = b_22;
                if ((_e56 <= 1)) {
                } else {
                    break;
                }
                {
                    int _e59 = a_18;
                    int _e61 = b_22;
                    vec2 o_10 = vec2(float(_e59), float(_e61));
                    float _e65 = wef_vh((i_90 + o_10));
                    float _e70 = wef_vh(((i_90 + o_10) + vec2(17.0)));
                    vec2 pt_1 = (((o_10 + (vec2(_e65, _e70) * 0.8)) + vec2(0.1)) - f_28);
                    float dd_6 = dot(pt_1, pt_1);
                    float _e80 = d1_;
                    if ((dd_6 < _e80)) {
                        float _e82 = d1_;
                        d2_ = _e82;
                        d1_ = dd_6;
                    } else {
                        float _e83 = d2_;
                        if ((dd_6 < _e83)) {
                            d2_ = dd_6;
                        }
                    }
                }
            }
        }
    }
    float _e91 = d2_;
    float _e93 = d1_;
    float e_17 = ((sqrt(_e91) - sqrt(_e93)) * 4.0);
    float _e102 = wef_vn((x_16 * 0.2));
    float w_17 = (0.06 + ((0.3 * open) * (0.6 + (0.8 * _e102))));
    float core_2 = (smoothstep(w_17, (w_17 * 0.25), e_17) * open);
    float lips = (exp((-(e_17) / (0.3 + (0.5 * open)))) * open);
    return vec2(core_2, lips);
}

vec2 wef_cracks(vec2 x_17, float t_38) {
    vec3 _e4 = wef_m.dome_at;
    float _e9 = wef_m.dome;
    vec2 _e12 = wef_crack((x_17 - _e4.xz), (_e9 / WE_DOME_H));
    return _e12;
}

WefLight wef_light() {
    vec3 skyl = vec3(0.0);
    float nsk = 1.0;
    int s_15 = 0;
    vec4 _e2 = _group_0_binding_4_fs.sun;
    vec3 sun_7 = _e2.xyz;
    float day_3 = clamp(((sun_7.y * 2.5) + 0.35), 0.0, 1.0);
    float sun_up = smoothstep(-0.12, 0.06, sun_7.y);
    float warm_1 = ((1.0 - smoothstep(0.02, 0.4, sun_7.y)) * smoothstep(-0.2, -0.02, sun_7.y));
    float moon = smoothstep(-0.02, -0.2, sun_7.y);
    vec3 L_4 = normalize((((sun_7.y > -0.04) ? sun_7 : -(sun_7)) + vec3(0.0, 0.03, 0.0)));
    vec4 _e42 = _group_0_binding_4_fs.sky_color;
    vec3 _e44 = srgb_to_linear(_e42.xyz);
    skyl = _e44;
    bool loop_init_33 = true;
    while(true) {
        if (!loop_init_33) {
            int _e74 = s_15;
            s_15 = (_e74 + 1);
        }
        loop_init_33 = false;
        int _e50 = s_15;
        if ((_e50 < 3)) {
        } else {
            break;
        }
        {
            int _e53 = s_15;
            vec2 su_1 = vec2((0.2 + (0.3 * float(_e53))), 0.04);
            float _e61 = depth_at(su_1);
            bool _e62 = is_sky(_e61);
            if (_e62) {
                vec3 _e63 = skyl;
                vec4 _e67 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(su_1)), 0.0);
                vec3 _e69 = srgb_to_linear(_e67.xyz);
                skyl = (_e63 + _e69);
                float _e71 = nsk;
                nsk = (_e71 + 1.0);
            }
        }
    }
    vec3 _e77 = skyl;
    float _e78 = nsk;
    skyl = (_e77 / vec3(_e78));
    vec3 _e85 = skyl;
    vec3 amb_1 = mix(vec3(0.03, 0.035, 0.05), ((_e85 * 0.8) + vec3(0.04)), day_3);
    vec3 sunc_1 = ((mix(vec3(1.3, 1.2, 1.04), mix(vec3(1.5, 0.68, 0.3), vec3(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun_7.y)), warm_1) * sun_up) + (vec3(0.07, 0.09, 0.14) * moon));
    vec3 _e121 = skyl;
    vec3 haze_3 = mix(vec3(0.02, 0.025, 0.04), (_e121 * 1.05), day_3);
    vec3 sund = mix(vec3(dot(sunc_1, vec3(0.2126, 0.7152, 0.0722))), sunc_1, 0.35);
    vec4 _e135 = _group_0_binding_4_fs.fog_color;
    vec3 _e137 = srgb_to_linear(_e135.xyz);
    return WefLight(_e137, sund, amb_1, haze_3, L_4, day_3);
}

float wef_fog(float t_39) {
    float _e4 = _group_0_binding_4_fs.view_params.z;
    float R_5 = max(_e4, 64.0);
    float u_36 = clamp(((t_39 - (0.4 * R_5)) / (1.0 * R_5)), 0.0, 1.0);
    return (((u_36 * u_36) * (3.0 - (2.0 * u_36))) * 0.9);
}

vec2 wef_hf(vec2 xz) {
    bool local_245 = false;
    float _e2 = we_w(2064u);
    float _e5 = we_w((2064u + 1u));
    if (!((_e2 < 2.0))) {
        local_245 = (_e5 < 2.0);
    } else {
        local_245 = true;
    }
    bool _e14 = local_245;
    if (_e14) {
        return vec2(0.0, 0.0);
    }
    float _e20 = we_w((2064u + 4u));
    float cell_2 = max(_e20, 1.0);
    float _e25 = we_w((2064u + 2u));
    float _e28 = we_w((2064u + 3u));
    vec2 f_29 = ((xz - vec2(_e25, _e28)) / vec2(cell_2));
    vec2 fc_1 = clamp(f_29, vec2(0.0), vec2((_e2 - 1.001), (_e5 - 1.001)));
    uvec2 i0_ = uvec2(floor(fc_1));
    vec2 u_37 = (fc_1 - floor(fc_1));
    uint w0_ = (((2064u + 8u) + (i0_.y * uint(_e2))) + i0_.x);
    float _e53 = we_w(w0_);
    float _e56 = we_w((w0_ + 1u));
    float _e59 = we_w((w0_ + uint(_e2)));
    float _e64 = we_w(((w0_ + uint(_e2)) + 1u));
    float g_9 = mix(mix(_e53, _e56, u_37.x), mix(_e59, _e64, u_37.x), u_37.y);
    float out_4 = max(max(-(f_29.x), (f_29.x - (_e2 - 1.0))), max(-(f_29.y), (f_29.y - (_e5 - 1.0))));
    return vec2(g_9, (1.0 - smoothstep(0.0, 3.0, out_4)));
}

float wef_ssg(vec2 xz_1, float base_3) {
    float lo_2 = 0.0;
    float hi_2 = 0.0;
    float g_1 = 0.0;
    int i_57 = 0;
    bool local_246 = false;
    bool local_247 = false;
    lo_2 = (base_3 - 70.0);
    hi_2 = (base_3 + 50.0);
    g_1 = base_3;
    bool loop_init_34 = true;
    while(true) {
        if (!loop_init_34) {
            int _e92 = i_57;
            i_57 = (_e92 + 1);
        }
        loop_init_34 = false;
        int _e11 = i_57;
        if ((_e11 < 4)) {
        } else {
            break;
        }
        {
            vec3 _e15 = we_o;
            float _e17 = g_1;
            vec3 q_39 = (_e15 + vec3(xz_1.x, _e17, xz_1.y));
            vec3 _e21 = project_rel(q_39);
            if (!((_e21.z < 0.0))) {
                local_246 = any(lessThan(_e21.xy, vec2(0.002)));
            } else {
                local_246 = true;
            }
            bool _e34 = local_246;
            if (!(_e34)) {
                local_247 = any(greaterThan(_e21.xy, vec2(0.998)));
            } else {
                local_247 = true;
            }
            bool _e44 = local_247;
            if (_e44) {
                float _e45 = g_1;
                int _e46 = i_57;
                return ((_e46 > 0) ? _e45 : base_3);
            }
            float _e51 = depth_at(_e21.xy);
            float lq = length(q_39);
            float tol = (2.0 + (0.008 * lq));
            bool _e57 = is_sky(_e51);
            if (_e57) {
                int _e58 = i_57;
                if ((_e58 == 0)) {
                    return -100000.0;
                }
                float _e62 = g_1;
                hi_2 = _e62;
            } else {
                vec3 _e64 = world_offset(_e21.xy, _e51);
                vec3 _e66 = we_o;
                vec3 Q = (_e64 - _e66);
                float e_18 = length((Q.xz - xz_1));
                if ((e_18 < tol)) {
                    return Q.y;
                }
                vec3 _e74 = we_o;
                if ((length((Q + _e74)) > lq)) {
                    float _e78 = g_1;
                    hi_2 = _e78;
                } else {
                    if ((e_18 < (12.0 * tol))) {
                        float _e82 = g_1;
                        lo_2 = _e82;
                    } else {
                        float _e83 = hi_2;
                        float _e84 = g_1;
                        return min(_e83, max(_e84, base_3));
                    }
                }
            }
            float _e87 = lo_2;
            float _e88 = hi_2;
            g_1 = (0.5 * (_e87 + _e88));
        }
    }
    float _e95 = g_1;
    return _e95;
}

float wef_dome(vec3 p_29) {
    float hmax = 0.0;
    uint c_27 = 0u;
    vec3 b_37 = floor((p_29 - vec3(0.5)));
    bool loop_init_35 = true;
    while(true) {
        if (!loop_init_35) {
            uint _e83 = c_27;
            c_27 = (_e83 + 1u);
        }
        loop_init_35 = false;
        uint _e9 = c_27;
        if ((_e9 < 8u)) {
        } else {
            break;
        }
        {
            uint _e12 = c_27;
            uint _e16 = c_27;
            uint _e22 = c_27;
            vec3 o_11 = vec3(float((_e12 & 1u)), float(((_e16 >> 1u) & 1u)), float((_e22 >> 2u)));
            vec3 cell_3 = (b_37 + o_11);
            uvec3 q_40 = uvec3(ivec3(cell_3));
            uint _e35 = pcg((q_40.z + 119u));
            uint _e37 = pcg((q_40.y ^ _e35));
            uint _e39 = pcg((q_40.x ^ _e37));
            vec3 jit = ((vec3(float((_e39 & 1023u)), float(((_e39 >> 10u) & 1023u)), float(((_e39 >> 20u) & 1023u))) * 0.00068426196) + vec3(0.15));
            uint _e59 = pcg(_e39);
            float sz_3 = (0.7 + ((0.55 * float((_e59 & 1023u))) / 1023.0));
            vec3 e_19 = ((cell_3 + jit) - p_29);
            float _e71 = hmax;
            hmax = max(_e71, (sz_3 * sqrt(clamp((1.0 - ((dot(e_19, e_19) * 1.7) / (sz_3 * sz_3))), 0.0, 1.0))));
        }
    }
    float _e86 = hmax;
    return _e86;
}

vec3 wef_turn(int k_24, vec3 p_30) {
    if ((k_24 == 0)) {
        return (mat3x3(vec3(0.336, 0.8941, -0.2961), vec3(-0.6542, 0.441, 0.6146), vec3(0.6801, -0.0779, 0.729)) * p_30);
    }
    if ((k_24 == 1)) {
        return (mat3x3(vec3(-0.537, 0.244, 0.8075), vec3(0.797, -0.1867, 0.5744), vec3(0.2909, 0.9516, -0.0985)) * p_30);
    }
    return (mat3x3(vec3(0.866, -0.3536, 0.3536), vec3(0.0, 0.7071, 0.7071), vec3(-0.5, -0.6124, 0.6124)) * p_30);
}

vec2 wef_roll(float r_10, float h_13, float cr, float ch, float ang_5, float rad) {
    vec2 d_34 = vec2((r_10 - cr), (h_13 - ch));
    float a_33 = (ang_5 * exp((-(dot(d_34, d_34)) / (rad * rad))));
    float c_46 = cos(a_33);
    float s_34 = sin(a_33);
    return vec2(((cr + (d_34.x * c_46)) - (d_34.y * s_34)), ((ch + (d_34.x * s_34)) + (d_34.y * c_46)));
}

float wep_f(uint i_58) {
    uint _e1 = md_at(i_58);
    return uintBitsToFloat(_e1);
}

vec4 wep_v4_(uint i_59) {
    float _e1 = wep_f(i_59);
    float _e4 = wep_f((i_59 + 1u));
    float _e7 = wep_f((i_59 + 2u));
    float _e10 = wep_f((i_59 + 3u));
    return vec4(_e1, _e4, _e7, _e10);
}

bool wep_nev_ok() {
    bool local_248 = false;
    uint _e0 = md_len();
    if ((_e0 >= 80592u)) {
        uint _e6 = md_at(WEP_T);
        local_248 = (_e6 == 1u);
    } else {
        local_248 = false;
    }
    bool _e10 = local_248;
    return _e10;
}

vec4 wef_boil(float ab, float S) {
    float rf = ((44.0 + ((S * 75.0) * (1.0 - exp((-(ab) / 2.5))))) + (1.0 * ab));
    float rc_1 = ((46.0 + ((26.0 * S) * (1.0 - exp((-(ab) / 1.6))))) + (1.5 * ab));
    float hc_5 = ((S * (8.0 + (66.0 * (1.0 - exp((-(ab) / 1.5)))))) * (1.0 - (0.35 * smoothstep(6.0, 18.0, ab))));
    float tube = ((S * (10.0 + (24.0 * (1.0 - exp((-(ab) / 1.3)))))) + (1.1 * ab));
    return vec4(rf, rc_1, hc_5, tube);
}

vec4 wef_splash(float ai, float S_1) {
    float tt_1 = max((ai - 0.12), 0.0);
    float top_5 = max((((S_1 * 230.0) * (1.0 - exp((-(tt_1) / 0.6)))) - ((9.0 * max((tt_1 - 2.6), 0.0)) * max((tt_1 - 2.6), 0.0))), 0.0);
    float rf_1 = (45.0 + ((310.0 * S_1) * (1.0 - exp((-(ai) / 1.8)))));
    float rc_2 = (51.0 - (8.0 * smoothstep(0.0, 5.0, ai)));
    float wid_2 = ((10.0 + (2.2 * min(ai, 6.0))) + (0.5 * max((ai - 6.0), 0.0)));
    return vec4(top_5, rf_1, rc_2, wid_2);
}

vec2 wef_hole_reach(uint k_33, float t_40) {
    bool local_249 = false;
    bool local_250 = false;
    bool local_251 = false;
    vec2 rr = vec2(0.0);
    float R_1 = 0.0;
    float top_1 = 0.0;
    bool local_252 = false;
    bool local_253 = false;
    bool local_254 = false;
    bool local_255 = false;
    bool local_256 = false;
    bool local_257 = false;
    bool local_258 = false;
    float _e4 = wef_m.dome;
    if (((k_33 & 1u) == 0u)) {
        vec3 _e13 = wef_m.dome_at;
        vec3 _e15 = wef_knot(k_33);
        local_249 = (length((_e13.xz - _e15.xz)) < 4.0);
    } else {
        local_249 = false;
    }
    bool _e22 = local_249;
    float dm0_ = (_e22 ? _e4 : 0.0);
    bool _e25 = wep_nev_ok();
    if (_e25) {
        uint _e29 = md_at(20488u);
        local_250 = (_e29 == 1u);
    } else {
        local_250 = false;
    }
    bool _e33 = local_250;
    if (_e33) {
        local_251 = (k_33 < 12u);
    } else {
        local_251 = false;
    }
    bool _e39 = local_251;
    if (_e39) {
        uint a_34 = (75024u + (464u * k_33));
        float _e45 = wep_f(20481u);
        float _e48 = wep_f(20486u);
        float f_30 = clamp(((t_40 - _e45) / _e48), 0.0, 1.0);
        float _e55 = wep_f((a_34 + 220u));
        float _e58 = wep_f((a_34 + 221u));
        float _e64 = wep_f(((a_34 + WEP_HKS) + 220u));
        float _e69 = wep_f(((a_34 + WEP_HKS) + 221u));
        rr = mix(vec2(_e55, _e58), vec2(_e64, _e69), f_30);
        if ((dm0_ > 0.01)) {
            vec2 _e75 = rr;
            rr = max(_e75, vec2(54.000004, 18.0));
        }
        float _e81 = rr.x;
        float _e85 = rr.y;
        return vec2(min(_e81, 250.0), _e85);
    }
    float _e91 = wef_tb(k_33);
    float ab_6 = (t_40 - _e91);
    if ((ab_6 > 0.0)) {
        local_252 = (ab_6 < WEF_LIFE);
    } else {
        local_252 = false;
    }
    bool _e100 = local_252;
    if (_e100) {
        float _e101 = wef_sb(k_33);
        vec4 _e102 = wef_boil(ab_6, _e101);
        R_1 = max((_e102.x + 30.0), ((68.0 + (3.5 * ab_6)) + (40.0 * _e101)));
        top_1 = ((_e101 * 80.0) + 30.0);
        if ((ab_6 < 6.0)) {
            float _e120 = top_1;
            top_1 = max(_e120, (_e101 * 125.0));
        }
    }
    float _e126 = wef_m.dome;
    if (((k_33 & 1u) == 0u)) {
        vec3 _e135 = wef_m.dome_at;
        vec3 _e137 = wef_knot(k_33);
        local_253 = (length((_e135.xz - _e137.xz)) < 4.0);
    } else {
        local_253 = false;
    }
    bool _e144 = local_253;
    float dm = (_e144 ? _e126 : 0.0);
    if ((dm > 0.01)) {
        float _e149 = R_1;
        R_1 = max(_e149, 54.000004);
        float _e152 = top_1;
        top_1 = max(_e152, 18.0);
    }
    float _e155 = wef_ti(k_33);
    float ai_1 = (t_40 - _e155);
    if (((k_33 & 1u) == 1u)) {
        local_254 = (ai_1 > -1.8);
    } else {
        local_254 = false;
    }
    bool _e166 = local_254;
    if (_e166) {
        local_255 = (ai_1 < WEF_LIFE);
    } else {
        local_255 = false;
    }
    bool _e172 = local_255;
    if (_e172) {
        float _e173 = wef_bs(k_33);
        vec4 _e176 = wef_splash(max(ai_1, 0.0), _e173);
        float _e177 = R_1;
        R_1 = max(_e177, max(95.0, (_e176.z + (2.6 * _e176.w))));
        float _e186 = top_1;
        top_1 = max(_e186, (((1.1 * _e173) * 80.0) + 30.0));
        if ((ai_1 > 0.0)) {
            local_256 = (ai_1 < 12.0);
        } else {
            local_256 = false;
        }
        bool _e201 = local_256;
        if (_e201) {
            float _e202 = R_1;
            R_1 = max(_e202, (_e176.y + 14.0));
        }
        if ((ai_1 > 0.0)) {
            local_257 = (ai_1 < 10.0);
        } else {
            local_257 = false;
        }
        bool _e214 = local_257;
        if (_e214) {
            float _e215 = top_1;
            top_1 = max(_e215, 250.0);
            float _e218 = R_1;
            R_1 = max(_e218, 200.0);
        }
    }
    float age = (((k_33 & 1u) == 1u) ? ai_1 : ab_6);
    if ((age > 2.0)) {
        local_258 = (age < WEF_LIFE);
    } else {
        local_258 = false;
    }
    bool _e233 = local_258;
    if (_e233) {
        float _e234 = R_1;
        R_1 = max(_e234, 142.0);
        float _e237 = top_1;
        top_1 = max(_e237, 14.0);
    }
    float _e240 = R_1;
    float _e243 = top_1;
    return vec2(min(_e240, 250.0), _e243);
}

float wef_ph(uint i_60, uint k_34, uint s_16) {
    uint _e11 = pcg((((i_60 * 747796405u) + (k_34 * 2891336453u)) + (s_16 * 2654435769u)));
    return (float(_e11) * 2.3283064e-10);
}

vec3 wef_fly(vec3 p0_2, vec3 v0_1, float tau_1, float kd, float g_3) {
    float e_20 = ((1.0 - exp((-(kd) * tau_1))) / kd);
    return (p0_2 + vec3((v0_1.x * e_20), ((v0_1.y * e_20) - ((g_3 * (tau_1 - e_20)) / kd)), (v0_1.z * e_20)));
}

vec3 wef_rot(vec3 v_10, vec3 ax_4, float an) {
    float c_47 = cos(an);
    float s_35 = sin(an);
    return (((v_10 * c_47) + (cross(ax_4, v_10) * s_35)) + ((ax_4 * dot(ax_4, v_10)) * (1.0 - c_47)));
}

uint wef_run_n() {
    uint _e0 = we_n();
    return _e0;
}

vec3 wef_run_a(uint i_61) {
    vec3 _e1 = we_run_from(i_61);
    return _e1;
}

vec3 wef_run_b(uint i_62) {
    vec3 _e1 = we_arch_from(i_62);
    return _e1;
}

vec2 wef_run_sink(uint i_63) {
    bool local_304 = false;
    float _e2 = wef_lw(i_63, 6u);
    float _e4 = wef_lw(i_63, 7u);
    if ((_e2 > 0.0)) {
        local_304 = (_e4 > _e2);
    } else {
        local_304 = false;
    }
    bool _e11 = local_304;
    if (_e11) {
        return vec2(_e2, (_e4 - _e2));
    }
    float _e16 = wef_tail_out((2u * i_63));
    float end_3 = (_e16 + 0.3);
    float _e19 = we_run_len(i_63);
    float _e21 = we_aw(i_63, WE_R_VIN);
    float dur = clamp((_e19 / max(_e21, 60.0)), 3.0, 9.0);
    return vec2((end_3 - dur), dur);
}

float wef_run_pass(uint i_64, float f_11) {
    float x_18 = 0.0;
    int k_36 = 0;
    float _e3 = we_aw(i_64, WE_R_RUN_T);
    float _e4 = we_arch_t_out(i_64);
    float _e5 = we_run_len(i_64);
    float L_5 = max(_e5, 1.0);
    vec3 _e8 = we_run_from(i_64);
    vec3 _e9 = we_arch_from(i_64);
    float _e10 = we_run_y(i_64);
    bool _e15 = we_run_dive(i_64);
    float down = (_e15 ? max((_e8.y - _e10), 0.0) : 0.0);
    float up_5 = max((_e9.y - _e10), 0.0);
    float u_38 = clamp(((down + (f_11 * max(((L_5 - down) - up_5), 1.0))) / L_5), 0.0, 1.0);
    float T = max((_e4 - _e3), 0.1);
    float _e36 = we_aw(i_64, WE_R_RUN_V);
    float m0_3 = ((_e36 * T) / L_5);
    float _e40 = we_aw(i_64, WE_R_VOUT);
    float m1_3 = ((_e40 * T) / L_5);
    x_18 = u_38;
    bool loop_init_36 = true;
    while(true) {
        if (!loop_init_36) {
            int _e102 = k_36;
            k_36 = (_e102 + 1);
        }
        loop_init_36 = false;
        int _e46 = k_36;
        if ((_e46 < 4)) {
        } else {
            break;
        }
        {
            float _e49 = x_18;
            float _e50 = x_18;
            float x2_ = (_e49 * _e50);
            float _e52 = x_18;
            float x3_ = (x2_ * _e52);
            float _e57 = x_18;
            float hv_2 = (((((x3_ - (2.0 * x2_)) + _e57) * m0_3) + ((-2.0 * x3_) + (3.0 * x2_))) + ((x3_ - x2_) * m1_3));
            float _e71 = x_18;
            float _e80 = x_18;
            float _e87 = x_18;
            float dv_5 = ((((((3.0 * x2_) - (4.0 * _e71)) + 1.0) * m0_3) + ((-6.0 * x2_) + (6.0 * _e80))) + (((3.0 * x2_) - (2.0 * _e87)) * m1_3));
            float _e93 = x_18;
            x_18 = clamp((_e93 - ((hv_2 - u_38) / max(dv_5, 0.05))), 0.0, 1.0);
        }
    }
    float _e105 = x_18;
    return (_e3 + (_e105 * T));
}

vec2 wef_cyl(vec3 rd_29, vec3 c_28, float R_2, float y0_, float y1_) {
    float t0_2 = 0.0;
    float t1_1 = 0.0;
    bool local_318 = false;
    float a2_1 = max(dot(rd_29.xz, rd_29.xz), 1e-8);
    float b_38 = -(dot(rd_29.xz, c_28.xz));
    float cc_2 = (dot(c_28.xz, c_28.xz) - (R_2 * R_2));
    float hh = ((b_38 * b_38) - (a2_1 * cc_2));
    if ((hh < 0.0)) {
        return vec2(1.0, -1.0);
    }
    t0_2 = ((-(b_38) - sqrt(hh)) / a2_1);
    t1_1 = ((-(b_38) + sqrt(hh)) / a2_1);
    if ((abs(rd_29.y) > 1e-5)) {
        float ya_1 = ((c_28.y + y0_) / rd_29.y);
        float yb = ((c_28.y + y1_) / rd_29.y);
        float _e49 = t0_2;
        t0_2 = max(_e49, min(ya_1, yb));
        float _e52 = t1_1;
        t1_1 = min(_e52, max(ya_1, yb));
    } else {
        if (!(((c_28.y + y0_) > 0.0))) {
            local_318 = ((c_28.y + y1_) < 0.0);
        } else {
            local_318 = true;
        }
        bool _e67 = local_318;
        if (_e67) {
            return vec2(1.0, -1.0);
        }
    }
    float _e71 = t0_2;
    float _e74 = t1_1;
    return vec2(max(_e71, 0.0), _e74);
}

vec2 wef_obox(vec3 rd_30, vec3 a_19, vec2 d_10, float len_3, float hw, float y0_1, float y1_1) {
    vec3 e_21 = vec3(d_10.x, 0.0, d_10.y);
    vec3 s_36 = vec3(-(d_10.y), 0.0, d_10.x);
    vec3 o_12 = -(a_19);
    vec3 ro_17 = vec3(dot(o_12, e_21), o_12.y, dot(o_12, s_36));
    vec3 rv_3 = vec3(dot(rd_30, e_21), rd_30.y, dot(rd_30, s_36));
    vec3 inv_2 = (vec3(1.0) / mix(rv_3, vec3(1e-6), lessThan(abs(rv_3), vec3(1e-6))));
    vec3 ta_7 = ((vec3(0.0, y0_1, -(hw)) - ro_17) * inv_2);
    vec3 tb_7 = ((vec3(len_3, y1_1, hw) - ro_17) * inv_2);
    vec3 tn_2 = min(ta_7, tb_7);
    vec3 tf_4 = max(ta_7, tb_7);
    return vec2(max(max(tn_2.x, tn_2.y), max(tn_2.z, 0.0)), min(min(tf_4.x, tf_4.y), tf_4.z));
}

float wef_run_headx(uint i_66, float tau_2, vec3 F, vec2 d_11) {
    float _e4 = we_head(tau_2);
    float _e5 = we_run_s(i_66);
    float _e7 = we_run_len(i_66);
    WePt _e10 = we_run_at(i_66, clamp((_e4 - _e5), 0.0, _e7));
    vec3 p_43 = _e10.p;
    return dot((p_43.xz - F.xz), d_11);
}

float wef_src_pass(uint k_38, vec3 p_34) {
    vec3 _e2 = wef_run_a(k_38);
    vec3 _e3 = wef_run_b(k_38);
    vec2 dv_6 = (_e3 - _e2).xz;
    float _e17 = wef_run_pass(k_38, clamp((dot((p_34.xz - _e2.xz), dv_6) / max(dot(dv_6, dv_6), 1.0)), 0.0, 1.0));
    return _e17;
}

float wef_det() {
    float _e3 = _group_0_binding_4_fs.resolution.y;
    float r_22 = clamp((1080.0 / _e3), 0.5, 1.0);
    return ((WEF_DETAIL * r_22) * r_22);
}

float wef_pdet() {
    float _e0 = wef_det();
    bool _e5 = wef_full;
    return (_e5 ? 1.0 : clamp(_e0, 0.35, 1.0));
}

vec4 wef_box(vec3 ro_13, vec3 rv, vec3 lo_3, vec3 hi_3) {
    bool local_330 = false;
    bool local_331 = false;
    vec3 inv_3 = (vec3(1.0) / mix(rv, vec3(1e-6), lessThan(abs(rv), vec3(1e-6))));
    vec3 t1_3 = ((lo_3 - ro_13) * inv_3);
    vec3 t2_ = ((hi_3 - ro_13) * inv_3);
    vec3 tn_3 = min(t1_3, t2_);
    vec3 tf_5 = max(t1_3, t2_);
    float tin_1 = max(max(tn_3.x, tn_3.y), tn_3.z);
    float tout = min(min(tf_5.x, tf_5.y), tf_5.z);
    if (!((tin_1 > tout))) {
        local_330 = (tout < 0.0);
    } else {
        local_330 = true;
    }
    bool _e37 = local_330;
    if (!(_e37)) {
        local_331 = (tin_1 < 0.0);
    } else {
        local_331 = true;
    }
    bool _e44 = local_331;
    if (_e44) {
        return vec4(-1.0, 0.0, 0.0, 0.0);
    }
    vec3 n_16 = ((tin_1 == tn_3.x) ? vec3(-(sign(rv.x)), 0.0, 0.0) : ((tin_1 == tn_3.y) ? vec3(0.0, -(sign(rv.y)), 0.0) : vec3(0.0, 0.0, -(sign(rv.z)))));
    return vec4(tin_1, n_16);
}

uint wef_bof(int kind_3) {
    return ((kind_3 == 0) ? WEF_B_GRASS : ((kind_3 == 1) ? WEF_B_DIRT : ((kind_3 == 2) ? WEF_B_STONE : ((kind_3 == 3) ? WEF_B_DEEP : ((kind_3 == 4) ? WEF_B_LOG : WEF_B_LEAVES)))));
}

vec3 wef_fuv(vec3 lp_1, vec3 n_3, vec3 sz) {
    vec3 q_41 = ((lp_1 / sz) + vec3(0.5));
    if ((abs(n_3.y) > 0.5)) {
        return vec3(((n_3.y > 0.0) ? 0.0 : 1.0), q_41.x, q_41.z);
    }
    float u_39 = (((abs(n_3.x) > 0.5) ? q_41.z : q_41.x) * (((n_3.x + n_3.z) < 0.0) ? -1.0 : 1.0));
    return vec3(2.0, fract(u_39), (1.0 - q_41.y));
}

uint wef_u32_(uint i_69) {
    uint _e1 = md_len();
    uint _e6 = md_at(min(i_69, (_e1 - 1u)));
    return ((i_69 < _e1) ? _e6 : 0u);
}

vec3 wef_565_(uint c_30) {
    vec3 _e21 = srgb_to_linear(vec3((float(((c_30 >> 11u) & 31u)) / 31.0), (float(((c_30 >> 5u) & 63u)) / 63.0), (float((c_30 & 31u)) / 31.0)));
    return _e21;
}

vec2 wef_face_st(uint m_19, vec2 uv_8) {
    vec3 q_42 = (vec3((uvec3(m_19, (m_19 >> 2u), (m_19 >> 4u)) & uvec3(3u))) - vec3(1.0));
    vec3 r_23 = (vec3((uvec3((m_19 >> 6u), (m_19 >> 8u), (m_19 >> 10u)) & uvec3(3u))) - vec3(1.0));
    return fract(((vec2(((q_42.x + (uv_8.x * q_42.z)) + (uv_8.y * r_23.y)), ((q_42.y + (uv_8.x * r_23.x)) + (uv_8.y * r_23.z))) * 0.99999) + vec2(5e-6)));
}

vec3 wef_tint(uint c_31) {
    if ((c_31 == 65535u)) {
        return vec3(1.0);
    }
    return vec3((float(((c_31 >> 11u) & 31u)) / 31.0), (float(((c_31 >> 5u) & 63u)) / 63.0), (float((c_31 & 31u)) / 31.0));
}

vec3 wef_btex(uint b_23, uint face_2, vec2 uv_9, float lod_1) {
    bool local_332 = false;
    bool local_333 = false;
    vec3 rgb_1 = vec3(0.0);
    bool local_334 = false;
    uint _e7 = wef_u32_((3072u + 1u));
    if (!((_e7 != 1065353216u))) {
        uint _e13 = wef_u32_(3072u);
        local_332 = (b_23 >= _e13);
    } else {
        local_332 = true;
    }
    bool _e16 = local_332;
    if (_e16) {
        return vec3(-1.0);
    }
    uint o_13 = ((3072u + 4u) + (b_23 * 12u));
    uint _e24 = wef_u32_(o_13);
    uint _e27 = wef_u32_((o_13 + 1u));
    vec3 _e40 = wef_565_(((face_2 == 0u) ? (_e24 & 65535u) : ((face_2 == 1u) ? (_e27 & 65535u) : (_e24 >> 16u))));
    uint _e46 = wef_u32_(((o_13 + 2u) + (3u * face_2)));
    if (!(((_e46 & 1u) == 0u))) {
        local_333 = (lod_1 > 3.5);
    } else {
        local_333 = true;
    }
    bool _e57 = local_333;
    if (_e57) {
        return _e40;
    }
    uint _e63 = wef_u32_(((o_13 + 4u) + (3u * face_2)));
    vec2 _e64 = wef_face_st(_e63, uv_9);
    uint _e65 = bs_levels();
    float lv_5 = clamp(lod_1, 0.0, float((_e65 - 1u)));
    vec4 _e76 = bs_sample(_e64, int(((_e46 >> 2u) & 8191u)), lv_5);
    vec3 _e80 = wef_tint((_e46 >> 16u));
    vec3 _e82 = srgb_to_linear((_e76.xyz * _e80));
    rgb_1 = _e82;
    if (((_e46 & 2u) != 0u)) {
        local_334 = (_e76.w < 0.5);
    } else {
        local_334 = false;
    }
    bool _e94 = local_334;
    if (_e94) {
        rgb_1 = (_e40 * 0.3);
    }
    uint _e102 = wef_u32_(((o_13 + 3u) + (3u * face_2)));
    if (((_e102 & 1u) != 0u)) {
        vec4 _e112 = bs_sample(_e64, int(((_e102 >> 2u) & 8191u)), lv_5);
        vec3 _e113 = rgb_1;
        vec3 _e117 = wef_tint((_e102 >> 16u));
        vec3 _e119 = srgb_to_linear((_e112.xyz * _e117));
        rgb_1 = mix(_e113, _e119, _e112.w);
    }
    vec3 _e122 = rgb_1;
    return _e122;
}

float wef_lod(float t_48, float sz_1) {
    float _e5 = _group_0_binding_4_fs.view_params.w;
    float _e14 = _group_0_binding_4_fs.resolution.w;
    float px_3 = ((2.0 * tan((0.5 * _e5))) * _e14);
    return log2(max((((t_48 * px_3) * 16.0) / max(sz_1, 0.05)), 0.0001));
}

vec3 wef_face(int kind_4, vec3 lp_2, vec3 n_4, float top_2, float seed_18, float t_49, vec3 e_3) {
    uint b_24 = 0u;
    float d_35 = (top_2 - lp_2.y);
    uint _e9 = wef_bof(kind_4);
    b_24 = _e9;
    if ((kind_4 >= 10)) {
        b_24 = ((n_4.y > 0.5) ? WEF_B_GRASS : ((n_4.y < -0.5) ? WEF_B_STONE : ((d_35 < 1.0) ? WEF_B_GRASS : ((d_35 < 3.0) ? WEF_B_DIRT : ((d_35 < 6.0) ? WEF_B_STONE : WEF_B_DEEP)))));
    }
    vec3 _e42 = wef_fuv((fract(lp_2) - vec3(0.5)), n_4, vec3(1.0));
    vec3 _e48 = wef_fuv((lp_2 - vec3(64.0)), n_4, (2.0 * e_3));
    vec3 f_31 = ((kind_4 < 10) ? _e48 : _e42);
    uint _e52 = b_24;
    float _e65 = wef_lod(t_49, ((kind_4 < 10) ? (2.0 * max(e_3.x, e_3.z)) : 1.0));
    vec3 _e66 = wef_btex(_e52, uint(f_31.x), f_31.yz, _e65);
    if ((_e66.x >= 0.0)) {
        return _e66;
    }
    vec2 fuv = ((abs(n_4.x) > 0.5) ? lp_2.zy : ((abs(n_4.y) > 0.5) ? lp_2.xz : lp_2.xy));
    vec2 px_4 = floor((fuv * 16.0));
    if ((kind_4 < 10)) {
        vec3 _e92 = debris_tex(kind_4, px_4, (n_4.y > 0.5), 0.0, seed_18);
        vec3 _e93 = srgb_to_linear(_e92);
        return _e93;
    }
    vec2 fb = abs((fract(fuv) - vec2(0.5)));
    float seam_1 = mix(0.72, 1.0, smoothstep(0.43, 0.47, ((0.5 - max(fb.x, fb.y)) + 0.43)));
    if ((n_4.y > 0.5)) {
        vec3 _e118 = debris_tex(0, px_4, true, 0.0, seed_18);
        vec3 _e119 = srgb_to_linear(_e118);
        return (_e119 * seam_1);
    }
    if ((n_4.y < -0.5)) {
        vec3 _e127 = debris_tex(2, px_4, false, 0.0, seed_18);
        vec3 _e128 = srgb_to_linear(_e127);
        return (_e128 * seam_1);
    }
    int k2_1 = ((d_35 < 1.0) ? 0 : ((d_35 > 6.0) ? 3 : ((d_35 > 3.0) ? 2 : 1)));
    vec3 _e148 = debris_tex(k2_1, px_4, false, (1.0 - (d_35 * 5.0)), seed_18);
    vec3 _e149 = srgb_to_linear(_e148);
    return (_e149 * seam_1);
}

vec3 wef_plit(vec3 tex, vec3 nl_3, vec3 nw, float d_12, vec3 rd_33, WefLight lt_2, float t_50) {
    float sh_2 = 1.0;
    bool local_335 = false;
    vec3 an_2 = abs(nl_3);
    float mcs = ((nl_3.y > 0.5) ? 1.0 : ((nl_3.y < -0.5) ? 0.5 : ((an_2.x > an_2.z) ? 0.6 : 0.8)));
    if ((lt_2.L.y > 0.0)) {
        local_335 = (dot(nw, lt_2.L) > 0.0);
    } else {
        local_335 = false;
    }
    bool _e37 = local_335;
    if (_e37) {
        vec4 _e41 = _group_0_binding_4_fs.sun;
        float _e43 = we_body_shade((rd_33 * d_12), _e41.xyz, t_50);
        sh_2 = _e43;
    }
    float _e60 = sh_2;
    vec3 c_48 = ((tex * mcs) * (((lt_2.amb * (1.5 + (0.6 * nw.y))) + (((lt_2.sunc * max(dot(nw, lt_2.L), 0.0)) * 0.9) * _e60)) + vec3(0.012)));
    float _e68 = wef_fog(d_12);
    return mix(c_48, lt_2.fog, _e68);
}

uint wep_nev() {
    bool _e0 = wep_nev_ok();
    if (!(_e0)) {
        return 0u;
    }
    uint _e4 = md_at(20487u);
    return min(_e4, 32u);
}

vec3 wep_v3_(uint i_70) {
    float _e1 = wep_f(i_70);
    float _e4 = wep_f((i_70 + 1u));
    float _e7 = wep_f((i_70 + 2u));
    return vec3(_e1, _e4, _e7);
}

bool wep_in(uint b_25, vec3 inv, float tmax_8, float pad) {
    bool local_336 = false;
    vec3 _e5 = we_o;
    vec3 _e6 = wep_v3_(b_25);
    vec3 lo_12 = (_e5 + _e6);
    vec3 _e9 = we_o;
    vec3 _e12 = wep_v3_((b_25 + 3u));
    vec3 hi_12 = (_e9 + _e12);
    float g_10 = (pad * (length((0.5 * (lo_12 + hi_12))) + (0.5 * length((hi_12 - lo_12)))));
    vec3 t1_4 = ((lo_12 - vec3(g_10)) * inv);
    vec3 t2_1 = ((hi_12 + vec3(g_10)) * inv);
    vec3 tn_4 = min(t1_4, t2_1);
    vec3 tf_6 = max(t1_4, t2_1);
    float tin_2 = max(max(tn_4.x, tn_4.y), max(tn_4.z, 0.0));
    if ((tin_2 <= min(min(tf_6.x, tf_6.y), tf_6.z))) {
        local_336 = (tin_2 <= tmax_8);
    } else {
        local_336 = false;
    }
    bool _e49 = local_336;
    return _e49;
}

vec3 wep_axis(uint w_7) {
    vec3 v_11 = vec3(0.0);
    vec2 _e1 = we_unpacks(w_7);
    v_11 = vec3(_e1.x, _e1.y, ((1.0 - abs(_e1.x)) - abs(_e1.y)));
    float _e14 = v_11.z;
    float k_56 = max(-(_e14), 0.0);
    float _e20 = v_11.x;
    float _e23 = v_11.x;
    v_11.x = (_e20 + ((_e23 >= 0.0) ? -(k_56) : k_56));
    float _e30 = v_11.y;
    float _e33 = v_11.y;
    v_11.y = (_e30 + ((_e33 >= 0.0) ? -(k_56) : k_56));
    vec3 _e38 = v_11;
    return normalize(_e38);
}

int wef_occ(uint ty, int h_14, ivec3 q_21, uint sd) {
    bool local_337 = false;
    bool local_338 = false;
    bool local_339 = false;
    bool local_340 = false;
    bool local_341 = false;
    bool leaf = false;
    bool local_342 = false;
    bool local_343 = false;
    bool local_344 = false;
    bool local_345 = false;
    bool local_346 = false;
    bool local_347 = false;
    bool local_348 = false;
    bool local_349 = false;
    bool local_350 = false;
    float _e15 = wef_ph(uint((q_21.x + (9 * (q_21.y + (12 * q_21.z))))), sd, 1u);
    float dx_1 = (float(q_21.x) - 4.0);
    float dz = (float(q_21.z) - 4.0);
    float rxz = sqrt(((dx_1 * dx_1) + (dz * dz)));
    if ((ty >= 4u)) {
        float R_6 = (float(h_14) * 0.1);
        float dy_1 = (float(q_21.y) - 4.0);
        float rr_3 = length(vec3(dx_1, dy_1, dz));
        if ((rr_3 > ((R_6 + 0.35) - (0.9 * _e15)))) {
            return -1;
        }
        if ((ty == 4u)) {
            return ((_e15 > 0.88) ? 7 : 2);
        }
        if ((ty == 5u)) {
            return ((dy_1 > (R_6 * 0.35)) ? 0 : 1);
        }
        return ((_e15 > 0.7) ? 2 : 3);
    }
    if ((q_21.y == 0)) {
        if ((rxz < 1.5)) {
            local_337 = (_e15 < 0.35);
        } else {
            local_337 = false;
        }
        bool _e76 = local_337;
        if (_e76) {
            local_338 = ((sd & 1u) == 0u);
        } else {
            local_338 = false;
        }
        bool _e84 = local_338;
        return (_e84 ? 1 : -1);
    }
    if ((ty == 3u)) {
        local_339 = (q_21.y > ((h_14 / 2) + 1));
    } else {
        local_339 = false;
    }
    bool _e99 = local_339;
    int tx_1 = (_e99 ? 1 : 0);
    if ((q_21.x == (4 + tx_1))) {
        local_340 = (q_21.z == 4);
    } else {
        local_340 = false;
    }
    bool _e113 = local_340;
    if (_e113) {
        local_341 = (q_21.y <= h_14);
    } else {
        local_341 = false;
    }
    bool _e119 = local_341;
    if (_e119) {
        return ((ty == 1u) ? 6 : 4);
    }
    float y_3 = float((q_21.y - h_14));
    if ((ty == 2u)) {
        if ((q_21.y >= 3)) {
            local_342 = (y_3 <= 2.0);
        } else {
            local_342 = false;
        }
        bool _e140 = local_342;
        if (_e140) {
            local_343 = (rxz <= (((2.0 - y_3) * 0.75) + 0.5));
        } else {
            local_343 = false;
        }
        bool _e151 = local_343;
        leaf = _e151;
    } else {
        if ((ty == 3u)) {
            if ((y_3 >= 1.0)) {
                local_344 = (y_3 <= 1.0);
            } else {
                local_344 = false;
            }
            bool _e161 = local_344;
            if (_e161) {
                local_345 = (length(vec2((dx_1 - 1.0), dz)) <= 3.6);
            } else {
                local_345 = false;
            }
            bool _e171 = local_345;
            if (!(_e171)) {
                if ((y_3 == 2.0)) {
                    local_347 = (length(vec2((dx_1 - 1.0), dz)) <= 2.2);
                } else {
                    local_347 = false;
                }
                bool _e186 = local_347;
                local_346 = _e186;
            } else {
                local_346 = true;
            }
            bool _e188 = local_346;
            leaf = _e188;
        } else {
            float rc_3 = (((ty == 1u) ? 2.1 : 2.6) - ((y_3 >= 2.0) ? 1.0 : 0.0));
            if ((y_3 >= -1.0)) {
                local_348 = (y_3 <= 2.0);
            } else {
                local_348 = false;
            }
            bool _e207 = local_348;
            if (_e207) {
                local_349 = (rxz <= rc_3);
            } else {
                local_349 = false;
            }
            bool _e212 = local_349;
            leaf = _e212;
        }
    }
    bool _e213 = leaf;
    if (_e213) {
        local_350 = (_e15 > 0.12);
    } else {
        local_350 = false;
    }
    bool _e219 = local_350;
    return (_e219 ? 5 : -1);
}

vec4 wef_obj(vec3 ro_14, vec3 rv_1, uint ty_1, int h_15, uint sd_1) {
    float t0_3 = 0.0;
    ivec3 q_22 = ivec3(0);
    vec3 sm = vec3(0.0);
    vec3 nrm_1 = vec3(0.0);
    int i_71 = 0;
    bool local_351 = false;
    bool local_352 = false;
    vec3 hi_13 = vec3(9.0, 12.0, 9.0);
    vec3 inv_4 = (vec3(1.0) / mix(rv_1, vec3(1e-6), lessThan(abs(rv_1), vec3(1e-6))));
    vec3 t1_5 = (-(ro_14) * inv_4);
    vec3 t2_2 = ((hi_13 - ro_14) * inv_4);
    vec3 tn_5 = min(t1_5, t2_2);
    vec3 tf_7 = max(t1_5, t2_2);
    t0_3 = max(max(max(tn_5.x, tn_5.y), tn_5.z), 0.0);
    float t9_ = min(min(tf_7.x, tf_7.y), tf_7.z);
    float _e38 = t0_3;
    if ((_e38 >= t9_)) {
        return vec4(-1.0, 0.0, 0.0, 0.0);
    }
    float _e45 = t0_3;
    vec3 p_44 = (ro_14 + (rv_1 * (_e45 + 0.001)));
    q_22 = ivec3(clamp(floor(p_44), vec3(0.0), (hi_13 - vec3(1.0))));
    ivec3 st_2 = ivec3(sign(rv_1));
    vec3 dl = abs(inv_4);
    ivec3 _e62 = q_22;
    ivec3 _e64 = q_22;
    sm = ((mix(vec3(_e62), (vec3(_e64) + vec3(1.0)), greaterThan(rv_1, vec3(0.0))) - ro_14) * inv_4);
    float _e88 = t0_3;
    float _e98 = t0_3;
    nrm_1 = ((_e98 == tn_5.x) ? vec3(-(sign(rv_1.x)), 0.0, 0.0) : ((_e88 == tn_5.y) ? vec3(0.0, -(sign(rv_1.y)), 0.0) : vec3(0.0, 0.0, -(sign(rv_1.z)))));
    bool loop_init_37 = true;
    while(true) {
        if (!loop_init_37) {
            int _e206 = i_71;
            i_71 = (_e206 + 1);
        }
        loop_init_37 = false;
        int _e105 = i_71;
        if ((_e105 < 26)) {
        } else {
            break;
        }
        {
            ivec3 _e108 = q_22;
            if (!(any(lessThan(_e108, ivec3(0))))) {
                ivec3 _e116 = q_22;
                local_351 = any(greaterThan(_e116, ivec3(8, 11, 8)));
            } else {
                local_351 = true;
            }
            bool _e124 = local_351;
            if (_e124) {
                break;
            }
            ivec3 _e125 = q_22;
            int _e126 = wef_occ(ty_1, h_15, _e125, sd_1);
            if ((_e126 >= 0)) {
                wef_ok = _e126;
                float _e130 = t0_3;
                vec3 _e131 = nrm_1;
                return vec4(_e130, _e131);
            }
            float _e134 = sm.x;
            float _e136 = sm.y;
            if ((_e134 < _e136)) {
                float _e141 = sm.x;
                float _e143 = sm.z;
                local_352 = (_e141 < _e143);
            } else {
                local_352 = false;
            }
            bool _e146 = local_352;
            if (_e146) {
                float _e148 = sm.x;
                t0_3 = _e148;
                float _e151 = sm.x;
                sm.x = (_e151 + dl.x);
                int _e156 = q_22.x;
                q_22.x = (_e156 + st_2.x);
                nrm_1 = vec3(-(float(st_2.x)), 0.0, 0.0);
            } else {
                float _e166 = sm.y;
                float _e168 = sm.z;
                if ((_e166 < _e168)) {
                    float _e171 = sm.y;
                    t0_3 = _e171;
                    float _e174 = sm.y;
                    sm.y = (_e174 + dl.y);
                    int _e179 = q_22.y;
                    q_22.y = (_e179 + st_2.y);
                    nrm_1 = vec3(0.0, -(float(st_2.y)), 0.0);
                } else {
                    float _e189 = sm.z;
                    t0_3 = _e189;
                    float _e192 = sm.z;
                    sm.z = (_e192 + dl.z);
                    int _e197 = q_22.z;
                    q_22.z = (_e197 + st_2.z);
                    nrm_1 = vec3(0.0, 0.0, -(float(st_2.z)));
                }
            }
        }
    }
    return vec4(-1.0, 0.0, 0.0, 0.0);
}

uint wef_vox_b(int k_42, uint ty_2, vec3 lp_3, vec3 n_5, float t_51, uint id) {
    uint bk = WEF_B_DIRT;
    bool local_353 = false;
    uint tsp = min(ty_2, 3u);
    if (!((k_42 == 4))) {
        local_353 = (k_42 == 6);
    } else {
        local_353 = true;
    }
    bool _e18 = local_353;
    if (_e18) {
        bk = (WEF_B_LOG + tsp);
    } else {
        if ((k_42 == 5)) {
            bk = (WEF_B_LEAVES + tsp);
        } else {
            if ((k_42 == 7)) {
                float _e31 = wef_ph(id, 161u, 9u);
                bk = ((_e31 > 0.6) ? WEF_B_DIAMOND : WEF_B_IRON);
            } else {
                if ((k_42 == 2)) {
                    bk = ((ty_2 == 6u) ? WEF_B_COBBLE : WEF_B_STONE);
                } else {
                    if ((k_42 == 3)) {
                        bk = WEF_B_DEEP;
                    } else {
                        if ((k_42 == 0)) {
                            bk = WEF_B_GRASS;
                        }
                    }
                }
            }
        }
    }
    uint _e48 = bk;
    return _e48;
}

uint wef_face_b(int kind_5, vec3 lp_4, vec3 n_6, float top_3, float seed_19, float t_52, vec3 e_4) {
    uint b_26 = 0u;
    float d_36 = (top_3 - lp_4.y);
    uint _e9 = wef_bof(kind_5);
    b_26 = _e9;
    if ((kind_5 >= 10)) {
        b_26 = ((n_6.y > 0.5) ? WEF_B_GRASS : ((n_6.y < -0.5) ? WEF_B_STONE : ((d_36 < 1.0) ? WEF_B_GRASS : ((d_36 < 3.0) ? WEF_B_DIRT : ((d_36 < 6.0) ? WEF_B_STONE : WEF_B_DEEP)))));
    }
    uint _e36 = b_26;
    return _e36;
}

vec3 wef_face_fb(int kind_6, vec3 lp_5, vec3 n_7, float top_4, float seed_20, float t_53, vec3 e_5) {
    uint b_27 = 0u;
    float d_37 = (top_4 - lp_5.y);
    uint _e9 = wef_bof(kind_6);
    b_27 = _e9;
    if ((kind_6 >= 10)) {
        b_27 = ((n_7.y > 0.5) ? WEF_B_GRASS : ((n_7.y < -0.5) ? WEF_B_STONE : ((d_37 < 1.0) ? WEF_B_GRASS : ((d_37 < 3.0) ? WEF_B_DIRT : ((d_37 < 6.0) ? WEF_B_STONE : WEF_B_DEEP)))));
    }
    vec2 fuv_1 = ((abs(n_7.x) > 0.5) ? lp_5.zy : ((abs(n_7.y) > 0.5) ? lp_5.xz : lp_5.xy));
    vec2 px_5 = floor((fuv_1 * 16.0));
    if ((kind_6 < 10)) {
        vec3 _e58 = debris_tex(kind_6, px_5, (n_7.y > 0.5), 0.0, seed_20);
        vec3 _e59 = srgb_to_linear(_e58);
        return _e59;
    }
    vec2 fb_1 = abs((fract(fuv_1) - vec2(0.5)));
    float seam_2 = mix(0.72, 1.0, smoothstep(0.43, 0.47, ((0.5 - max(fb_1.x, fb_1.y)) + 0.43)));
    if ((n_7.y > 0.5)) {
        vec3 _e84 = debris_tex(0, px_5, true, 0.0, seed_20);
        vec3 _e85 = srgb_to_linear(_e84);
        return (_e85 * seam_2);
    }
    if ((n_7.y < -0.5)) {
        vec3 _e93 = debris_tex(2, px_5, false, 0.0, seed_20);
        vec3 _e94 = srgb_to_linear(_e93);
        return (_e94 * seam_2);
    }
    int k2_2 = ((d_37 < 1.0) ? 0 : ((d_37 > 6.0) ? 3 : ((d_37 > 3.0) ? 2 : 1)));
    vec3 _e114 = debris_tex(k2_2, px_5, false, (1.0 - (d_37 * 5.0)), seed_20);
    vec3 _e115 = srgb_to_linear(_e114);
    return (_e115 * seam_2);
}

vec4 wep_draw(vec3 rd_34, vec3 c_32, vec3 e_6, vec3 ax_5, float an_1, int kind_7, bool lump, float hR, uint id_1, float fseed, float lv_1, float best_3, WefLight lt_3, float t_54) {
    vec3 ro_15 = vec3(0.0);
    vec3 rv_2 = vec3(0.0);
    vec4 bh = vec4(0.0);
    int k2_ = 0;
    bool local_354 = false;
    bool local_355 = false;
    bool local_356 = false;
    bool local_357 = false;
    bool local_358 = false;
    bool local_359 = false;
    vec3 nw_1 = vec3(0.0);
    vec3 tex_1 = vec3(0.0);
    uint tb_2 = 0u;
    vec3 tf = vec3(0.0);
    float tl = 0.0;
    ro_15 = -(c_32);
    rv_2 = rd_34;
    bool slab = (kind_7 >= 10);
    vec3 out_5 = vec3(ax_5.z, 0.0, -(ax_5.x));
    if (slab) {
        mat3x3 m_30 = mat3x3(out_5, vec3(0.0, 1.0, 0.0), ax_5);
        vec3 _e29 = ro_15;
        vec3 _e31 = wef_rot(_e29, ax_5, -(an_1));
        ro_15 = (_e31 * m_30);
        vec3 _e33 = rv_2;
        vec3 _e35 = wef_rot(_e33, ax_5, -(an_1));
        rv_2 = (_e35 * m_30);
    } else {
        vec3 _e37 = ro_15;
        vec3 _e39 = wef_rot(_e37, ax_5, -(an_1));
        ro_15 = _e39;
        vec3 _e40 = rv_2;
        vec3 _e42 = wef_rot(_e40, ax_5, -(an_1));
        rv_2 = _e42;
    }
    vec3 eb = (lump ? vec3((hR + 0.6)) : e_6);
    vec3 _e47 = ro_15;
    vec3 _e48 = rv_2;
    vec4 _e50 = wef_box(_e47, _e48, -(eb), eb);
    bh = _e50;
    k2_ = kind_7;
    uint hty_1 = ((kind_7 == 2) ? 4u : ((kind_7 == 3) ? 6u : 5u));
    if (lump) {
        float _e65 = bh.x;
        local_354 = (_e65 >= 0.0);
    } else {
        local_354 = false;
    }
    bool _e69 = local_354;
    if (_e69) {
        vec3 _e70 = ro_15;
        vec3 _e74 = rv_2;
        vec4 _e78 = wef_obj((_e70 + vec3(4.5)), _e74, hty_1, int((hR * 10.0)), id_1);
        bh = _e78;
    }
    if ((kind_7 == 11)) {
        vec3 tc_3 = vec3((e_6.x * 0.2), e_6.y, (-(e_6.z) * 0.25));
        vec3 _e90 = ro_15;
        vec3 _e91 = rv_2;
        vec4 _e104 = wef_box(_e90, _e91, (tc_3 + (vec3(-0.5, 0.0, -0.5) * lv_1)), (tc_3 + (vec3(0.5, 5.0, 0.5) * lv_1)));
        if ((_e104.x > 0.0)) {
            float _e111 = bh.x;
            if (!((_e111 < 0.0))) {
                float _e119 = bh.x;
                local_356 = (_e104.x < _e119);
            } else {
                local_356 = true;
            }
            bool _e122 = local_356;
            local_355 = _e122;
        } else {
            local_355 = false;
        }
        bool _e124 = local_355;
        if (_e124) {
            bh = _e104;
            k2_ = 4;
        }
        vec3 _e126 = ro_15;
        vec3 _e127 = rv_2;
        vec4 _e140 = wef_box(_e126, _e127, (tc_3 + (vec3(-2.5, 3.0, -2.5) * lv_1)), (tc_3 + (vec3(2.5, 7.0, 2.5) * lv_1)));
        if ((_e140.x > 0.0)) {
            float _e147 = bh.x;
            if (!((_e147 < 0.0))) {
                float _e155 = bh.x;
                local_358 = (_e140.x < _e155);
            } else {
                local_358 = true;
            }
            bool _e158 = local_358;
            local_357 = _e158;
        } else {
            local_357 = false;
        }
        bool _e160 = local_357;
        if (_e160) {
            bh = _e140;
            k2_ = 5;
        }
    }
    float _e163 = bh.x;
    if (!((_e163 < 0.0))) {
        float _e170 = bh.x;
        local_359 = (_e170 > best_3);
    } else {
        local_359 = true;
    }
    bool _e173 = local_359;
    if (_e173) {
        return vec4(-1.0, 0.0, 0.0, 0.0);
    }
    vec3 _e179 = ro_15;
    vec3 _e180 = rv_2;
    float _e182 = bh.x;
    vec3 lp_8 = (_e179 + (_e180 * _e182));
    vec4 _e185 = bh;
    vec3 _e187 = wef_rot(_e185.yzw, ax_5, an_1);
    nw_1 = _e187;
    if (slab) {
        float _e190 = bh.y;
        float _e193 = bh.z;
        float _e199 = bh.w;
        vec3 _e202 = wef_rot((((out_5 * _e190) + vec3(0.0, _e193, 0.0)) + (ax_5 * _e199)), ax_5, an_1);
        nw_1 = _e202;
    }
    vec3 vlp = (fract((lp_8 + vec3(4.5))) - vec3(0.5));
    vec3 flp = (lp_8 + vec3(64.0));
    if (lump) {
        int _e224 = wef_ok;
        vec4 _e228 = bh;
        float _e231 = bh.x;
        uint _e232 = wef_vox_b(_e224, hty_1, (lp_8 + vec3(4.5)), _e228.yzw, _e231, id_1);
        tb_2 = _e232;
        vec4 _e233 = bh;
        vec3 _e237 = wef_fuv(vlp, _e233.yzw, vec3(1.0));
        tf = _e237;
        float _e239 = bh.x;
        float _e241 = wef_lod(_e239, 1.0);
        tl = _e241;
    } else {
        int _e242 = k2_;
        vec4 _e243 = bh;
        float _e249 = bh.x;
        uint _e250 = wef_face_b(_e242, flp, _e243.yzw, (e_6.y + 64.0), fseed, _e249, e_6);
        tb_2 = _e250;
        vec4 _e255 = bh;
        vec3 _e259 = wef_fuv((fract(flp) - vec3(0.5)), _e255.yzw, vec3(1.0));
        vec4 _e263 = bh;
        vec3 _e267 = wef_fuv((flp - vec3(64.0)), _e263.yzw, (2.0 * e_6));
        int _e268 = k2_;
        tf = ((_e268 < 10) ? _e267 : _e259);
        float _e273 = bh.x;
        int _e279 = k2_;
        float _e284 = wef_lod(_e273, ((_e279 < 10) ? (2.0 * max(e_6.x, e_6.z)) : 1.0));
        tl = _e284;
    }
    uint _e285 = tb_2;
    float _e287 = tf.x;
    vec3 _e289 = tf;
    float _e291 = tl;
    vec3 _e292 = wef_btex(_e285, uint(_e287), _e289.yz, _e291);
    if ((_e292.x >= 0.0)) {
        tex_1 = _e292;
    } else {
        if (lump) {
            int _e297 = wef_ok;
            int _e299 = wef_ok;
            vec3 _e304 = tf;
            float _e310 = bh.y;
            vec3 _e317 = debris_tex(((_e299 == 6) ? 4 : _e297), floor((_e304.yz * 16.0)), (_e310 > 0.5), 0.0, float((id_1 % 37u)));
            vec3 _e318 = srgb_to_linear(_e317);
            tex_1 = _e318;
        } else {
            int _e319 = k2_;
            vec4 _e320 = bh;
            float _e326 = bh.x;
            vec3 _e327 = wef_face_fb(_e319, flp, _e320.yzw, (e_6.y + 64.0), fseed, _e326, e_6);
            tex_1 = _e327;
        }
    }
    float _e329 = bh.x;
    vec3 _e330 = tex_1;
    vec4 _e331 = bh;
    vec3 _e333 = nw_1;
    float _e335 = bh.x;
    vec3 _e336 = wef_plit(_e330, _e331.yzw, _e333, _e335, rd_34, lt_3, t_54);
    return vec4(_e329, _e336);
}

vec4 wef_pieces(vec3 rd_35, float tmax_9, float t_55, WefLight lt_4, bool near_2) {
    float best_4 = 0.0;
    vec3 col_3 = vec3(0.0);
    bool hit_4 = false;
    bool local_360 = false;
    bool local_361 = false;
    uint su = 0u;
    uint g_5 = 0u;
    uint cnt = 0u;
    float grow = 0.0;
    float hd = 0.0;
    vec3 e3_ = vec3(0.0);
    uint p_36 = 0u;
    float lv_2 = 0.0;
    vec3 e_7 = vec3(0.0);
    bool lump_1 = false;
    float hR_1 = 0.0;
    uint id_2 = 0u;
    float fseed_1 = 0.0;
    int kind_8 = 0;
    bool local_362 = false;
    bool local_363 = false;
    bool local_364 = false;
    bool local_365 = false;
    bool local_366 = false;
    bool local_367 = false;
    bool local_368 = false;
    bool local_369 = false;
    best_4 = tmax_9;
    uint _e11 = md_len();
    if (!((_e11 < 80592u))) {
        uint _e18 = md_at(WEP_T);
        local_360 = (_e18 != 1u);
    } else {
        local_360 = true;
    }
    bool _e22 = local_360;
    if (!(_e22)) {
        uint _e27 = md_at(20485u);
        local_361 = (_e27 == 0u);
    } else {
        local_361 = true;
    }
    bool _e31 = local_361;
    if (_e31) {
        vec3 _e35 = col_3;
        return vec4((near_2 ? 0.0 : 1000000000.0), _e35);
    }
    float _e38 = wep_f(20481u);
    float _e41 = wep_f(20486u);
    float dt_4 = clamp((t_55 - _e38), 0.0, _e41);
    float _e47 = _group_0_binding_4_fs.view_params.w;
    float _e53 = _group_0_binding_4_fs.resolution.y;
    float px_a = ((4.0 * _e47) / _e53);
    float pad_1 = (near_2 ? px_a : 0.0);
    vec3 inv_5 = (vec3(1.0) / mix(rd_35, vec3(1e-6), lessThan(abs(rd_35), vec3(1e-6))));
    float _e67 = wef_pdet();
    uint _e69 = md_at(20483u);
    bool loop_init_38 = true;
    while(true) {
        if (!loop_init_38) {
            uint _e545 = su;
            su = (_e545 + 1u);
        }
        loop_init_38 = false;
        uint _e72 = su;
        if ((_e72 < _e69)) {
        } else {
            break;
        }
        {
            uint _e76 = su;
            uint sp_1 = (20752u + (8u * _e76));
            float _e79 = best_4;
            bool _e80 = wep_in(sp_1, inv_5, _e79, pad_1);
            if (!(_e80)) {
                continue;
            }
            uint _e84 = md_at((sp_1 + 6u));
            g_5 = (_e84 & 65535u);
            bool loop_init_39 = true;
            while(true) {
                if (!loop_init_39) {
                    uint _e542 = g_5;
                    g_5 = (_e542 + 1u);
                }
                loop_init_39 = false;
                uint _e88 = g_5;
                if ((_e88 < ((_e84 & 65535u) + (_e84 >> 16u)))) {
                } else {
                    break;
                }
                {
                    uint _e97 = g_5;
                    uint gb = (21520u + (8u * _e97));
                    float _e100 = best_4;
                    bool _e101 = wep_in(gb, inv_5, _e100, pad_1);
                    if (!(_e101)) {
                        continue;
                    }
                    uint _e107 = md_at((gb + 7u));
                    uint sb_3 = (20496u + (8u * _e107));
                    uint _e110 = md_at(sb_3);
                    uint sty = (_e110 & 3u);
                    vec3 _e115 = wep_v3_((sb_3 + 1u));
                    cnt = 4294967295u;
                    grow = 1.0;
                    hd = 0.0;
                    e3_ = vec3(0.0);
                    if ((sty == 0u)) {
                        float _e129 = wep_f((sb_3 + 4u));
                        if ((_e129 > 0.0)) {
                            vec3 _e133 = we_o;
                            cnt = uint(((_e129 * clamp((260.0 / max(length((_e133 + _e115)), 1.0)), 0.3, 1.0)) * _e67));
                        }
                    } else {
                        if ((sty == 1u)) {
                            float _e150 = wep_f((sb_3 + 4u));
                            float _e153 = wep_f((sb_3 + 5u));
                            e3_ = vec3(_e150, 0.0, _e153);
                            vec3 _e157 = we_o;
                            vec3 _e159 = e3_;
                            float _e162 = wep_f((sb_3 + 6u));
                            float _e165 = wep_f((sb_3 + 7u));
                            hd = length(((_e157 + _e115) + (_e159 * (_e162 + (_e165 * dt_4)))));
                            float _e171 = hd;
                            grow = mix(1.0, 2.2, smoothstep(110.0, 260.0, _e171));
                        }
                    }
                    uint _e180 = md_at((gb + 6u));
                    p_36 = (_e180 & 65535u);
                    bool loop_init_40 = true;
                    while(true) {
                        if (!loop_init_40) {
                            uint _e539 = p_36;
                            p_36 = (_e539 + 1u);
                        }
                        loop_init_40 = false;
                        uint _e184 = p_36;
                        if ((_e184 < ((_e180 & 65535u) + (_e180 >> 16u)))) {
                        } else {
                            break;
                        }
                        {
                            uint _e193 = p_36;
                            uint b_39 = (25616u + (WEP_W * _e193));
                            uint _e198 = md_at((b_39 + 10u));
                            uint cl = ((_e198 >> 2u) & 7u);
                            uint bk_3 = ((_e198 >> 5u) & 7u);
                            uint idx = (_e198 >> 16u);
                            uint _e211 = md_at((b_39 + 3u));
                            vec2 _e212 = we_unpackh(_e211);
                            uint _e215 = md_at((b_39 + 4u));
                            vec2 _e216 = we_unpackh(_e215);
                            uint _e219 = md_at((b_39 + 5u));
                            vec2 _e220 = we_unpackh(_e219);
                            vec3 _e222 = we_o;
                            vec3 _e223 = wep_v3_(b_39);
                            vec3 c_49 = ((_e222 + _e223) + (vec3(_e212.x, _e212.y, _e216.x) * dt_4));
                            lv_2 = clamp((_e216.y + (_e220.x * dt_4)), 0.0, 1.0);
                            float tp_3 = dot(c_49, rd_35);
                            e_7 = vec3(0.0);
                            lump_1 = false;
                            hR_1 = 0.0;
                            id_2 = idx;
                            fseed_1 = float((idx % 37u));
                            kind_8 = int(bk_3);
                            if ((sty == 0u)) {
                                uint _e256 = cnt;
                                if ((idx >= _e256)) {
                                    continue;
                                }
                                uint _e260 = md_at((b_39 + 7u));
                                vec2 _e261 = we_unpackh(_e260);
                                uint _e266 = md_at((b_39 + 8u));
                                vec2 _e267 = we_unpackh(_e266);
                                vec3 e0_ = vec3(_e261.x, _e261.y, _e267.x);
                                if ((bk_3 >= 6u)) {
                                    float dc_3 = length(c_49);
                                    float _e273 = lv_2;
                                    lv_2 = ((_e273 * smoothstep(12.0, 40.0, dc_3)) * mix(min((2.0 / max(e0_.x, e0_.z)), 1.0), 1.0, smoothstep(120.0, 200.0, dc_3)));
                                    kind_8 = ((bk_3 == 7u) ? 11 : 10);
                                }
                                float _e296 = lv_2;
                                if ((_e296 <= 0.02)) {
                                    continue;
                                }
                                uint _e301 = md_at((b_39 + 6u));
                                vec2 _e302 = we_unpackh(_e301);
                                float rb0_ = _e302.x;
                                float _e304 = lv_2;
                                if (((rb0_ * _e304) < ((tp_3 * px_a) * 0.08))) {
                                    continue;
                                }
                                float _e310 = lv_2;
                                float rb = ((rb0_ * _e310) + (near_2 ? (tp_3 * px_a) : 0.0));
                                float _e317 = best_4;
                                if (!(((tp_3 - rb) > _e317))) {
                                    local_362 = (length((c_49 - (rd_35 * tp_3))) > rb);
                                } else {
                                    local_362 = true;
                                }
                                bool _e327 = local_362;
                                if (_e327) {
                                    continue;
                                }
                                if (near_2) {
                                    return vec4(1.0, 0.0, 0.0, 0.0);
                                }
                                float _e333 = lv_2;
                                e_7 = (e0_ * _e333);
                                int _e335 = kind_8;
                                if ((_e335 < 10)) {
                                    float _e341 = e_7.x;
                                    float _e343 = e_7.y;
                                    float _e346 = e_7.z;
                                    local_363 = (max(max(_e341, _e343), _e346) > 0.75);
                                } else {
                                    local_363 = false;
                                }
                                bool _e351 = local_363;
                                lump_1 = _e351;
                                float _e353 = e_7.x;
                                float _e355 = e_7.y;
                                float _e358 = e_7.z;
                                hR_1 = min(max(max(_e353, _e355), _e358), 4.2);
                                id_2 = (idx + (7u * cl));
                            } else {
                                if ((sty == 1u)) {
                                    if ((cl == 2u)) {
                                        bool _e372 = wef_full;
                                        local_364 = _e372;
                                    } else {
                                        local_364 = false;
                                    }
                                    bool _e374 = local_364;
                                    if (_e374) {
                                        continue;
                                    }
                                    vec3 _e376 = we_o;
                                    vec3 _e378 = e3_;
                                    float dk = length(((_e376 + _e115) + (_e378 * (float(idx) * 1.3))));
                                    bool _e386 = wef_full;
                                    uint mm = uint(clamp((dk / (_e386 ? 100.0 : 140.0)), 1.0, 4.0));
                                    if (((idx % mm) != 0u)) {
                                        if (!(((_e198 & 512u) == 0u))) {
                                            float _e407 = hd;
                                            local_366 = (_e407 < 150.0);
                                        } else {
                                            local_366 = true;
                                        }
                                        bool _e411 = local_366;
                                        local_365 = _e411;
                                    } else {
                                        local_365 = false;
                                    }
                                    bool _e413 = local_365;
                                    if (_e413) {
                                        continue;
                                    }
                                    uint _e416 = md_at((b_39 + 7u));
                                    vec2 _e417 = we_unpackh(_e416);
                                    float _e419 = grow;
                                    float es_2 = (_e417.x * _e419);
                                    uint _e424 = md_at((b_39 + 8u));
                                    vec2 _e425 = we_unpackh(_e424);
                                    if (((_e417.y + (_e425.x * dt_4)) < -(es_2))) {
                                        continue;
                                    }
                                    lump_1 = (es_2 > 0.75);
                                    float _e435 = lv_2;
                                    hR_1 = (min(es_2, 4.2) * _e435);
                                    float _e437 = lv_2;
                                    float _e441 = hR_1;
                                    bool _e445 = lump_1;
                                    e_7 = (_e445 ? vec3((_e441 + 0.6)) : vec3((0.5 * _e437)));
                                    if ((es_2 < ((tp_3 * px_a) * 0.06))) {
                                        continue;
                                    }
                                    vec3 _e451 = e_7;
                                    float rb_1 = (length(_e451) + (near_2 ? (tp_3 * px_a) : 0.0));
                                    float _e458 = best_4;
                                    if (!(((tp_3 - rb_1) > _e458))) {
                                        local_367 = (length((c_49 - (rd_35 * tp_3))) > rb_1);
                                    } else {
                                        local_367 = true;
                                    }
                                    bool _e468 = local_367;
                                    if (_e468) {
                                        continue;
                                    }
                                    if (near_2) {
                                        return vec4(1.0, 0.0, 0.0, 0.0);
                                    }
                                    id_2 = ((idx * 3u) + cl);
                                    uint _e477 = id_2;
                                    fseed_1 = float((_e477 % 37u));
                                } else {
                                    float rb_2 = (0.9 + (near_2 ? (tp_3 * px_a) : 0.0));
                                    if (!((tp_3 < 0.5))) {
                                        float _e492 = best_4;
                                        local_368 = ((tp_3 - rb_2) > _e492);
                                    } else {
                                        local_368 = true;
                                    }
                                    bool _e495 = local_368;
                                    if (!(_e495)) {
                                        local_369 = (length((c_49 - (rd_35 * tp_3))) > rb_2);
                                    } else {
                                        local_369 = true;
                                    }
                                    bool _e504 = local_369;
                                    if (_e504) {
                                        continue;
                                    }
                                    if (near_2) {
                                        return vec4(1.0, 0.0, 0.0, 0.0);
                                    }
                                    float _e510 = lv_2;
                                    e_7 = vec3((0.5 * _e510));
                                }
                            }
                            float _e516 = wep_f((b_39 + 11u));
                            float an_3 = (_e516 + (_e220.y * dt_4));
                            vec3 _e520 = e_7;
                            uint _e523 = md_at((b_39 + 9u));
                            vec3 _e524 = wep_axis(_e523);
                            int _e525 = kind_8;
                            bool _e526 = lump_1;
                            float _e527 = hR_1;
                            uint _e528 = id_2;
                            float _e529 = fseed_1;
                            float _e530 = lv_2;
                            float _e531 = best_4;
                            vec4 _e532 = wep_draw(rd_35, c_49, _e520, _e524, an_3, _e525, _e526, _e527, _e528, _e529, _e530, _e531, lt_4, t_55);
                            if ((_e532.x >= 0.0)) {
                                best_4 = _e532.x;
                                hit_4 = true;
                                col_3 = _e532.yzw;
                            }
                        }
                    }
                }
            }
        }
    }
    if (near_2) {
        return vec4(0.0);
    }
    float _e550 = best_4;
    bool _e551 = hit_4;
    vec3 _e554 = col_3;
    return vec4((_e551 ? _e550 : 1000000000.0), _e554);
}

StageIn wef_jolt(StageIn in_3) {
    StageIn o_5 = StageIn(vec4(0.0), vec2(0.0));
    bool local_370 = false;
    vec2 off_1 = vec2(0.0);
    float roll = 0.0;
    float zk = 0.0;
    float rum = 0.0;
    uint e_8 = 0u;
    bool local_371 = false;
    vec2 q_23 = vec2(0.0);
    wef_px = in_3.position.xy;
    o_5 = in_3;
    we_begin();
    float _e5 = now();
    wef_begin(_e5);
    uint _e6 = we_n();
    if (!((_e6 == 0u))) {
        float _e12 = intensity_v();
        local_370 = (_e12 <= 0.0);
    } else {
        local_370 = true;
    }
    bool _e16 = local_370;
    if (_e16) {
        StageIn _e17 = o_5;
        return _e17;
    }
    float _e18 = now();
    vec4 _e21 = _group_0_binding_4_fs.resolution;
    vec2 res = _e21.xy;
    float asp = (res.x / res.y);
    uint _e33 = wep_nev();
    bool loop_init_41 = true;
    while(true) {
        if (!loop_init_41) {
            uint _e260 = e_8;
            e_8 = (_e260 + 1u);
        }
        loop_init_41 = false;
        uint _e38 = e_8;
        if ((_e38 < _e33)) {
        } else {
            break;
        }
        {
            uint _e42 = e_8;
            uint eb_1 = (74768u + (8u * _e42));
            uint _e45 = md_at(eb_1);
            float _e48 = wep_f((eb_1 + 1u));
            float _e51 = wep_f((eb_1 + 2u));
            vec3 _e53 = we_o;
            vec3 _e56 = wep_v3_((eb_1 + 4u));
            float dk_1 = length((_e53 + _e56));
            if ((_e45 == 2u)) {
                float _e61 = rum;
                rum = (_e61 + (((0.0012 * smoothstep(_e48, (_e48 + 0.5), _e18)) * smoothstep(((_e48 + _e51) + 1.5), (_e48 + _e51), _e18)) * clamp((1.4 / (1.0 + (dk_1 / 200.0))), 0.1, 1.0)));
                continue;
            }
            uint _e86 = md_at((eb_1 + 3u));
            bool bite = (_e45 == 1u);
            float s_37 = ((_e18 - _e48) - (dk_1 / 900.0));
            if (!((s_37 <= 0.0))) {
                local_371 = (s_37 > 6.0);
            } else {
                local_371 = true;
            }
            bool _e101 = local_371;
            if (_e101) {
                continue;
            }
            float g_11 = (_e51 * clamp((1.6 / (1.0 + (dk_1 / 260.0))), 0.12, 1.0));
            float ph_1 = ((float(_e86) * 1.7) + (bite ? 2.3 : 0.0));
            float hit_10 = (((0.026 * g_11) * exp((-(s_37) / 0.26))) * smoothstep(0.0, 0.02, s_37));
            vec2 ring_3 = vec2(((0.65 * sin(((s_37 * 47.0) + ph_1))) + (0.35 * sin((((s_37 * 83.0) + 2.1) + ph_1)))), ((0.7 * cos((((s_37 * 41.0) + 1.3) + ph_1))) + (0.3 * sin(((s_37 * 71.0) + 0.4)))));
            float shud = (((0.0045 * g_11) * exp((-(s_37) / 1.6))) * smoothstep(0.08, 0.4, s_37));
            vec2 sh_4 = vec2(((0.6 * sin((((s_37 * 15.0) + 0.3) + ph_1))) + (0.4 * sin(((s_37 * 27.0) + 1.9)))), ((0.6 * cos(((s_37 * 13.0) + 2.2))) + (0.4 * sin((((s_37 * 29.0) + 0.7) + ph_1)))));
            float heave = (((0.012 * g_11) * exp((-(s_37) / 0.5))) * sin((min((s_37 / 0.35), 1.0) * 3.14159)));
            vec2 _e221 = off_1;
            off_1 = (((_e221 + (ring_3 * hit_10)) + (sh_4 * shud)) + vec2(0.0, heave));
            float _e229 = roll;
            roll = ((_e229 + (((0.012 * g_11) * exp((-(s_37) / 0.35))) * sin(((s_37 * 37.0) + ph_1)))) + (((0.002 * g_11) * exp((-(s_37) / 1.6))) * sin((s_37 * 9.0))));
            float _e255 = zk;
            zk = (((_e255 + hit_10) + shud) + abs(heave));
        }
    }
    vec3 _e264 = we_o;
    vec3 _e267 = wef_m.at;
    float dm_1 = length((_e264 + _e267));
    float _e272 = wef_m.h;
    float _e277 = wef_m.dome;
    float trem = ((0.0018 * clamp(((_e272 / WE_MOUND_H) + (_e277 / WE_DOME_H)), 0.0, 1.0)) * clamp((1.4 / (1.0 + (dm_1 / 200.0))), 0.1, 1.0));
    float _e294 = rum;
    float tr_4 = (trem + _e294);
    vec2 _e296 = off_1;
    off_1 = (_e296 + (tr_4 * vec2((sin((_e18 * 31.0)) + (0.5 * sin(((_e18 * 53.0) + 1.0)))), (cos(((_e18 * 27.0) + 0.5)) + (0.5 * sin((_e18 * 47.0)))))));
    float _e322 = zk;
    zk = (_e322 + tr_4);
    float _e324 = zk;
    if ((_e324 <= 1e-5)) {
        StageIn _e327 = o_5;
        return _e327;
    }
    float _e328 = zk;
    float _e333 = roll;
    float zoom = ((1.0 + (2.2 * _e328)) + ((1.1 * abs(_e333)) * asp));
    vec2 _e340 = o_5.uv;
    q_23 = (((_e340 - vec2(0.5)) * vec2(asp, 1.0)) / vec2(zoom));
    float _e351 = q_23.x;
    float _e352 = roll;
    float _e356 = q_23.y;
    float _e357 = roll;
    float _e362 = q_23.x;
    float _e363 = roll;
    float _e367 = q_23.y;
    float _e368 = roll;
    vec2 _e373 = off_1;
    q_23 = (vec2(((_e351 * cos(_e352)) - (_e356 * sin(_e357))), ((_e362 * sin(_e363)) + (_e367 * cos(_e368)))) + _e373);
    vec2 _e376 = q_23;
    o_5.uv = clamp(((_e376 / vec2(asp, 1.0)) + vec2(0.5)), vec2(0.0), vec2(1.0));
    vec2 _e390 = o_5.uv;
    o_5.position = vec4((_e390 * res), in_3.position.zw);
    StageIn _e395 = o_5;
    return _e395;
}

vec3 wef_lens(vec3 col_4, float t_56, WefLight lt_5) {
    float keep_1 = 1.0;
    float shine = 0.0;
    uint e_9 = 0u;
    bool local_372 = false;
    bool local_373 = false;
    uint i_72 = 0u;
    uint _e3 = we_n();
    vec4 _e6 = _group_0_binding_4_fs.resolution;
    vec2 res_1 = _e6.xy;
    vec2 pxy = wef_px;
    uint _e14 = wep_nev();
    bool loop_init_42 = true;
    while(true) {
        if (!loop_init_42) {
            uint _e224 = e_9;
            e_9 = (_e224 + 1u);
        }
        loop_init_42 = false;
        uint _e17 = e_9;
        if ((_e17 < _e14)) {
        } else {
            break;
        }
        {
            uint _e21 = e_9;
            uint eb_2 = (74768u + (8u * _e21));
            uint _e24 = md_at(eb_2);
            vec3 _e26 = we_o;
            vec3 _e29 = wep_v3_((eb_2 + 4u));
            float dk_2 = length((_e26 + _e29));
            if (!((_e24 == 2u))) {
                local_372 = (dk_2 > 150.0);
            } else {
                local_372 = true;
            }
            bool _e40 = local_372;
            if (_e40) {
                continue;
            }
            uint _e43 = md_at((eb_2 + 3u));
            bool bite_1 = (_e24 == 1u);
            {
                float _e48 = wep_f((eb_2 + 1u));
                float a0_3 = (t_56 - _e48);
                float a_35 = (a0_3 - min((dk_2 / 70.0), 2.5));
                if (!((a_35 < 0.0))) {
                    local_373 = (a_35 > 22.0);
                } else {
                    local_373 = true;
                }
                bool _e63 = local_373;
                if (_e63) {
                    continue;
                }
                float vis_4 = (smoothstep(150.0, 70.0, dk_2) * (bite_1 ? 0.7 : 1.0));
                uint sk_2 = (((_e43 * 2u) + _e24) + 7u);
                i_72 = 0u;
                bool loop_init_43 = true;
                while(true) {
                    if (!loop_init_43) {
                        uint _e221 = i_72;
                        i_72 = (_e221 + 1u);
                    }
                    loop_init_43 = false;
                    uint _e78 = i_72;
                    if ((_e78 < 11u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e81 = i_72;
                        float _e83 = wef_ph(_e81, sk_2, 20u);
                        float t0_6 = (0.4 + (1.6 * _e83));
                        float age_1 = (a_35 - t0_6);
                        if ((age_1 <= 0.0)) {
                            continue;
                        }
                        uint _e91 = i_72;
                        float _e93 = wef_ph(_e91, sk_2, 21u);
                        uint _e98 = i_72;
                        float _e100 = wef_ph(_e98, sk_2, 22u);
                        vec2 c_50 = (vec2((0.04 + (0.92 * _e93)), (0.03 + (0.85 * pow(_e100, 1.6)))) * res_1);
                        uint _e109 = i_72;
                        float _e111 = wef_ph(_e109, sk_2, 23u);
                        float r_24 = ((0.014 + (0.04 * pow(_e111, 1.4))) * res_1.y);
                        vec2 d0_ = (pxy - c_50);
                        if ((dot(d0_, d0_) > ((4.0 * r_24) * r_24))) {
                            continue;
                        }
                        uint _e129 = i_72;
                        float _e131 = wef_ph(_e129, sk_2, 24u);
                        float life = (smoothstep(0.0, 0.06, age_1) * (1.0 - smoothstep(5.0, 14.0, (age_1 + (5.0 * _e131)))));
                        uint _e141 = i_72;
                        float _e143 = wef_ph(_e141, sk_2, 25u);
                        float rot_1 = (6.2831855 * _e143);
                        uint _e153 = i_72;
                        float _e155 = wef_ph(_e153, sk_2, 26u);
                        vec2 e_22 = vec2((((d0_.x * cos(rot_1)) + (d0_.y * sin(rot_1))) / (1.0 + (0.5 * _e155))), ((-(d0_.x) * sin(rot_1)) + (d0_.y * cos(rot_1))));
                        float th_5 = atan(e_22.y, e_22.x);
                        float q_43 = ((length(e_22) / r_24) * ((1.0 + (0.06 * sin(((3.0 * th_5) + rot_1)))) + (0.04 * sin(((5.0 * th_5) - rot_1)))));
                        float body = (1.0 - smoothstep(0.25, 1.35, q_43));
                        uint _e196 = i_72;
                        float _e198 = wef_ph(_e196, sk_2, 27u);
                        float op_1 = (((0.12 + (0.3 * pow(_e198, 0.8))) * life) * vis_4);
                        float _e207 = keep_1;
                        keep_1 = (_e207 * (1.0 - (body * op_1)));
                        float _e212 = shine;
                        shine = (_e212 + ((body * smoothstep(0.3, -0.9, (d0_.y / r_24))) * op_1));
                    }
                }
            }
        }
    }
    vec3 dirt = (vec3(0.33, 0.25, 0.18) * ((lt_5.sunc * 0.35) + (lt_5.amb * 0.8)));
    float _e239 = keep_1;
    float _e241 = keep_1;
    float _e250 = shine;
    return (((col_4 * _e239) + ((dirt * (1.0 - _e241)) * 0.8)) + ((dirt * 0.25) * min(_e250, 1.0)));
}

vec2 wef_catch() {
    if (false) {
        return WEF_TEST_CATCH;
    }
    float _e3 = we_w(2048u);
    float _e5 = we_w(2049u);
    return vec2(_e3, _e5);
}

vec3 wef_rdr(vec2 uv_10, float t_57, vec2 cw) {
    float _e6 = _group_0_binding_4_fs.resolution.x;
    float _e10 = _group_0_binding_4_fs.resolution.y;
    float asp_1 = (_e6 / _e10);
    vec2 q_44 = ((uv_10 - vec2(0.5)) * vec2(asp_1, 1.0));
    float roll_1 = ((0.32 * sin(((t_57 - cw.x) * 0.55))) + (0.06 * (t_57 - cw.x)));
    vec2 qr = vec2(((q_44.x * cos(roll_1)) - (q_44.y * sin(roll_1))), ((q_44.x * sin(roll_1)) + (q_44.y * cos(roll_1))));
    vec3 _e52 = world_offset(((qr / vec2(asp_1, 1.0)) + vec2(0.5)), 0.5);
    return normalize(_e52);
}

vec3 wef_block_col(uint b_28, vec3 lp_6, vec3 n_8, vec3 sz_2, float t_58, int kind_9, float seed_21) {
    vec3 _e7 = wef_fuv(lp_6, n_8, sz_2);
    float _e14 = wef_lod(t_58, max(sz_2.x, sz_2.z));
    vec3 _e15 = wef_btex(b_28, uint(_e7.x), _e7.yz, _e14);
    if ((_e15.x >= 0.0)) {
        return _e15;
    }
    vec3 _e27 = debris_tex(kind_9, floor((_e7.yz * 16.0)), (n_8.y > 0.5), 0.0, seed_21);
    vec3 _e28 = srgb_to_linear(_e27);
    return _e28;
}

vec3 wef_vox_col(int k_43, uint ty_3, vec3 lp_7, vec3 n_9, float t_59, uint id_3) {
    uint bk_1 = WEF_B_DIRT;
    bool local_374 = false;
    uint tsp_1 = min(ty_3, 3u);
    if (!((k_43 == 4))) {
        local_374 = (k_43 == 6);
    } else {
        local_374 = true;
    }
    bool _e18 = local_374;
    if (_e18) {
        bk_1 = (WEF_B_LOG + tsp_1);
    } else {
        if ((k_43 == 5)) {
            bk_1 = (WEF_B_LEAVES + tsp_1);
        } else {
            if ((k_43 == 7)) {
                float _e31 = wef_ph(id_3, 161u, 9u);
                bk_1 = ((_e31 > 0.6) ? WEF_B_DIAMOND : WEF_B_IRON);
            } else {
                if ((k_43 == 2)) {
                    bk_1 = ((ty_3 == 6u) ? WEF_B_COBBLE : WEF_B_STONE);
                } else {
                    if ((k_43 == 3)) {
                        bk_1 = WEF_B_DEEP;
                    } else {
                        if ((k_43 == 0)) {
                            bk_1 = WEF_B_GRASS;
                        }
                    }
                }
            }
        }
    }
    uint _e48 = bk_1;
    vec3 _e62 = wef_block_col(_e48, (fract(lp_7) - vec3(0.5)), n_9, vec3(1.0), t_59, ((k_43 == 6) ? 4 : k_43), float((id_3 % 37u)));
    return _e62;
}

float wef_tip() {
    float _e1 = we_w(8712u);
    float _e3 = we_w(8705u);
    return ((_e1 > 0.0) ? _e1 : _e3);
}

vec2 wef_eye_sv(float t_60) {
    uint lo_4 = 0u;
    uint hi_4 = 0u;
    int k_44 = 0;
    bool local_375 = false;
    float _e2 = we_w(8706u);
    uint n_17 = uint(clamp(_e2, 0.0, 64.0));
    if ((n_17 == 0u)) {
        return vec2(0.0);
    }
    float _e12 = we_w(8728u);
    if ((t_60 <= _e12)) {
        float _e16 = we_w((8728u + 1u));
        return vec2(_e16, 0.0);
    }
    float _e24 = we_w((8728u + (3u * (n_17 - 1u))));
    if ((t_60 >= _e24)) {
        float _e31 = we_w(((8728u + (3u * n_17)) - 2u));
        return vec2(_e31, 0.0);
    }
    hi_4 = (n_17 - 1u);
    bool loop_init_44 = true;
    while(true) {
        if (!loop_init_44) {
            int _e63 = k_44;
            k_44 = (_e63 + 1);
        }
        loop_init_44 = false;
        int _e41 = k_44;
        if ((_e41 < 7)) {
            uint _e46 = hi_4;
            uint _e47 = lo_4;
            local_375 = ((_e46 - _e47) > 1u);
        } else {
            local_375 = false;
        }
        bool _e52 = local_375;
        if (_e52) {
        } else {
            break;
        }
        {
            uint _e53 = lo_4;
            uint _e54 = hi_4;
            uint m_31 = ((_e53 + _e54) / 2u);
            float _e61 = we_w((8728u + (3u * m_31)));
            if ((_e61 <= t_60)) {
                lo_4 = m_31;
            } else {
                hi_4 = m_31;
            }
        }
    }
    uint _e67 = lo_4;
    float _e70 = we_w((8728u + (3u * _e67)));
    uint _e72 = hi_4;
    float _e75 = we_w((8728u + (3u * _e72)));
    float dt_5 = max((_e75 - _e70), 1e-6);
    uint _e80 = lo_4;
    float _e85 = we_w(((8728u + (3u * _e80)) + 1u));
    uint _e87 = lo_4;
    float _e92 = we_w(((8728u + (3u * _e87)) + 2u));
    float m0_4 = (_e92 * dt_5);
    uint _e95 = hi_4;
    float _e100 = we_w(((8728u + (3u * _e95)) + 1u));
    uint _e102 = hi_4;
    float _e107 = we_w(((8728u + (3u * _e102)) + 2u));
    float m1_4 = (_e107 * dt_5);
    float u_40 = ((t_60 - _e70) / dt_5);
    float u2_3 = (u_40 * u_40);
    float dh_3 = ((((((6.0 * u2_3) - (6.0 * u_40)) * _e85) + ((((3.0 * u2_3) - (4.0 * u_40)) + 1.0) * m0_4)) + (((-6.0 * u2_3) + (6.0 * u_40)) * _e100)) + (((3.0 * u2_3) - (2.0 * u_40)) * m1_4));
    float _e141 = we_herm(_e85, m0_4, _e100, m1_4, u_40);
    return vec2(_e141, (dh_3 / dt_5));
}

bool wef_inside(float t_63) {
    bool local_376 = false;
    bool local_377 = false;
    bool local_378 = false;
    bool local_379 = false;
    bool local_380 = false;
    float _e2 = we_w(WE_EYE_T);
    if ((_e2 > 0.0)) {
        float _e6 = we_w(WE_EYE_T);
        if ((t_63 >= (_e6 + WEF_SHUT_D))) {
            float _e12 = wef_tip();
            local_376 = (t_63 <= _e12);
        } else {
            local_376 = false;
        }
        bool _e15 = local_376;
        return _e15;
    }
    vec2 _e16 = wef_catch();
    if (!((_e16.x <= 0.0))) {
        local_377 = (t_63 < _e16.x);
    } else {
        local_377 = true;
    }
    bool _e26 = local_377;
    if (!(_e26)) {
        local_378 = (t_63 > (max(_e16.y, (_e16.x + 1.5)) + 0.5));
    } else {
        local_378 = true;
    }
    bool _e39 = local_378;
    if (_e39) {
        return false;
    }
    if ((t_63 > (_e16.x + 1.2))) {
        local_379 = (t_63 < (max(_e16.y, (_e16.x + 1.5)) - 0.4));
    } else {
        local_379 = false;
    }
    bool _e56 = local_379;
    if (!(_e56)) {
        float _e62 = we_body_sd(vec3(0.0), t_63);
        local_380 = (_e62 < 0.0);
    } else {
        local_380 = true;
    }
    bool _e66 = local_380;
    return _e66;
}

bool wef_black(float t_65) {
    bool local_392 = false;
    bool local_393 = false;
    float _e2 = we_w(WE_EYE_T);
    if ((_e2 > 0.0)) {
        local_392 = (t_65 >= (_e2 + WEF_SHUT_D));
    } else {
        local_392 = false;
    }
    bool _e11 = local_392;
    if (_e11) {
        float _e15 = we_w(8707u);
        local_393 = (t_65 < ((_e2 + _e15) - 0.1));
    } else {
        local_393 = false;
    }
    bool _e21 = local_393;
    return _e21;
}

bool wef_lean(float t_66) {
    bool local_394 = false;
    bool local_395 = false;
    float _e2 = we_w(WE_EYE_T);
    if ((_e2 > 0.0)) {
        local_394 = (t_66 > (_e2 + 0.35));
    } else {
        local_394 = false;
    }
    bool _e11 = local_394;
    if (_e11) {
        float _e14 = wef_tip();
        local_395 = (t_66 < _e14);
    } else {
        local_395 = false;
    }
    bool _e17 = local_395;
    return _e17;
}

bool wef_lean_half(float t_67) {
    bool local_396 = false;
    bool _e1 = wef_lean(t_67);
    if (_e1) {
        float _e4 = wef_tip();
        local_396 = (t_67 < (_e4 - 1.3));
    } else {
        local_396 = false;
    }
    bool _e9 = local_396;
    return _e9;
}

vec3 wef_line(vec3 lr, float scene_len_4, float time_4) {
    vec3 acc_1 = vec3(0.0);
    uint i_73 = 0u;
    bool local_398 = false;
    bool local_399 = false;
    bool local_400 = false;
    bool local_401 = false;
    bool loop_init_45 = true;
    while(true) {
        if (!loop_init_45) {
            uint _e183 = i_73;
            i_73 = (_e183 + 1u);
        }
        loop_init_45 = false;
        uint _e8 = i_73;
        uint _e9 = wef_run_n();
        if ((_e8 < _e9)) {
        } else {
            break;
        }
        {
            uint _e11 = i_73;
            float _e12 = we_arch_t_out(_e11);
            uint _e13 = i_73;
            float _e15 = we_aw(_e13, WE_R_RUN_T);
            if (!((time_4 < _e15))) {
                local_398 = (time_4 > (_e12 + 2.0));
            } else {
                local_398 = true;
            }
            bool _e24 = local_398;
            if (_e24) {
                continue;
            }
            uint _e25 = i_73;
            vec3 _e26 = wef_run_a(_e25);
            uint _e27 = i_73;
            vec3 _e28 = wef_run_b(_e27);
            vec2 dv_7 = (_e28 - _e26).xz;
            float len_7 = max(length(dv_7), 1.0);
            vec2 d_38 = (dv_7 / vec2(len_7));
            vec2 q_45 = (lr.xz - _e26.xz);
            float x_27 = dot(q_45, d_38);
            float v_16 = ((q_45.x * d_38.y) - (q_45.y * d_38.x));
            uint _e47 = i_73;
            bool _e48 = we_run_dive(_e47);
            float x0_4 = (_e48 ? 45.0 : 8.0);
            uint _e54 = i_73;
            float _e59 = wef_vn(vec2((x_27 * 0.12), (float(_e54) * 7.0)));
            float wander = ((_e59 - 0.5) * 5.0);
            float _e69 = _group_0_binding_4_fs.resolution.w;
            float lw = clamp(((scene_len_4 * 3.0) * _e69), 0.2, 6.0);
            if (!((abs((v_16 - wander)) > (4.0 * lw)))) {
                local_399 = (x_27 < x0_4);
            } else {
                local_399 = true;
            }
            bool _e84 = local_399;
            if (!(_e84)) {
                local_400 = (x_27 > (len_7 - 13.6));
            } else {
                local_400 = true;
            }
            bool _e92 = local_400;
            if (_e92) {
                continue;
            }
            uint _e93 = i_73;
            float _e95 = wef_run_pass(_e93, (x_27 / len_7));
            float ap_1 = (time_4 - _e95);
            if (!((ap_1 <= 0.0))) {
                local_401 = (ap_1 > 1.8);
            } else {
                local_401 = true;
            }
            bool _e105 = local_401;
            if (_e105) {
                continue;
            }
            uint _e113 = i_73;
            float _e118 = wef_vh(vec2(floor((x_27 / (2.5 * sqrt((lw / 1.1))))), (float(_e113) + 51.0)));
            float piece = step(0.4, _e118);
            float line = exp(((-((v_16 - wander)) * (v_16 - wander)) / ((2.0 * lw) * lw)));
            float fl_2 = (0.55 + (0.45 * sin(((time_4 * 37.0) + (x_27 * 1.7)))));
            float _e159 = wef_fog(scene_len_4);
            float g_12 = ((((((piece * line) * fl_2) * smoothstep(1.5, 0.5, ap_1)) * (0.75 + (0.25 * exp((-(ap_1) / 0.3))))) * smoothstep(0.0, 0.06, ap_1)) * (1.0 - _e159));
            vec3 _e163 = acc_1;
            acc_1 = (_e163 + ((vec3(0.08, 0.75, 0.68) * min((mix(0.5, 3.6, smoothstep(12.0, 200.0, scene_len_4)) * g_12), 0.9)) * smoothstep(3.0, 14.0, scene_len_4)));
        }
    }
    vec3 _e186 = acc_1;
    return _e186;
}

vec4 half_px_picture(ivec2 q_25) {
    vec4 _e13 = texelFetch(_group_0_binding_6_fs, ivec2(q_25.x, ((int(uvec2(textureSize(_group_0_binding_6_fs, 0).xy).y) - 1) - q_25.y)), 0);
    return _e13;
}

vec4 half_px_extra(ivec2 q_26) {
    vec4 _e13 = texelFetch(_group_0_binding_7_fs, ivec2(q_26.x, ((int(uvec2(textureSize(_group_0_binding_7_fs, 0).xy).y) - 1) - q_26.y)), 0);
    return _e13;
}

WeOut we_up(vec2 pos, float len_4) {
    vec4 acc_2 = vec4(0.0);
    float sw = 0.0;
    float near_dz = 1000000000.0;
    vec4 near_c = vec4(0.0, 0.0, 0.0, 1.0);
    float pn = 0.0;
    float ds_1 = 0.0;
    float dw = 0.0;
    bool empty = true;
    int k_49 = 0;
    bool local_431 = false;
    bool local_432 = false;
    bool local_433 = false;
    bool local_434 = false;
    float bd_2 = 1000000000.0;
    vec4 accb = vec4(0.0);
    float swb = 0.0;
    float cvb = 0.0;
    float cvt = 0.0;
    int k_50 = 0;
    bool local_435 = false;
    bool local_436 = false;
    bool local_437 = false;
    bool local_438 = false;
    ivec2 hs_1 = ivec2(uvec2(textureSize(_group_0_binding_6_fs, 0).xy));
    vec2 h_29 = ((floor(pos) * 0.5) - vec2(0.25));
    ivec2 i0_1 = ivec2(floor(h_29));
    vec2 f_32 = (h_29 - floor(h_29));
    float lp_9 = min(len_4, 60000.0);
    bool loop_init_46 = true;
    while(true) {
        if (!loop_init_46) {
            int _e88 = k_49;
            k_49 = (_e88 + 1);
        }
        loop_init_46 = false;
        int _e40 = k_49;
        if ((_e40 < 4)) {
        } else {
            break;
        }
        {
            int _e43 = k_49;
            int _e46 = k_49;
            ivec2 q_46 = min(max((i0_1 + ivec2((_e43 & 1), (_e46 >> 1u))), ivec2(0)), (hs_1 - ivec2(1)));
            vec4 _e57 = half_px_picture(q_46);
            vec4 _e58 = half_px_extra(q_46);
            bool _e59 = empty;
            if (_e59) {
                local_431 = (_e57.w > 0.999);
            } else {
                local_431 = false;
            }
            bool _e66 = local_431;
            if (_e66) {
                local_432 = (_e58.z < 0.5);
            } else {
                local_432 = false;
            }
            bool _e73 = local_432;
            if (_e73) {
                local_433 = (_e58.w > 0.999);
            } else {
                local_433 = false;
            }
            bool _e80 = local_433;
            if (_e80) {
                local_434 = (_e58.y < 1.5);
            } else {
                local_434 = false;
            }
            bool _e87 = local_434;
            empty = _e87;
        }
    }
    bool _e91 = empty;
    if (_e91) {
        return WeOut(vec4(0.0, 0.0, 0.0, 1.0), vec4(1000000000.0, 0.0, 1.0, 0.0));
    }
    bool loop_init_47 = true;
    while(true) {
        if (!loop_init_47) {
            int _e239 = k_50;
            k_50 = (_e239 + 1);
        }
        loop_init_47 = false;
        int _e116 = k_50;
        if ((_e116 < 16)) {
        } else {
            break;
        }
        {
            int _e119 = k_50;
            int _e124 = k_50;
            ivec2 o_14 = ivec2(((_e119 & 3) - 1), ((_e124 >> 2u) - 1));
            ivec2 q_47 = min(max((i0_1 + o_14), ivec2(0)), (hs_1 - ivec2(1)));
            vec4 _e137 = half_px_picture(q_47);
            vec4 _e138 = half_px_extra(q_47);
            vec2 dd_7 = abs((vec2(o_14) - f_32));
            float bw = (max((1.0 - (dd_7.x * 0.5)), 0.0) * max((1.0 - (dd_7.y * 0.5)), 0.0));
            if ((dd_7.x < 1.0)) {
                local_435 = (dd_7.y < 1.0);
            } else {
                local_435 = false;
            }
            bool inner_2 = local_435;
            if (inner_2) {
                float _e167 = pn;
                pn = max(_e167, _e138.z);
            }
            float _e170 = ds_1;
            ds_1 = (_e170 + (_e138.w * bw));
            float _e174 = dw;
            dw = (_e174 + bw);
            float dz_1 = (abs((_e138.x - lp_9)) / max(lp_9, 1.0));
            float w_18 = (bw * exp((-(dz_1) * 24.0)));
            float bil = (inner_2 ? ((1.0 - dd_7.x) * (1.0 - dd_7.y)) : 0.0);
            float _e196 = cvt;
            cvt = (_e196 + bil);
            if ((_e138.y > 1.5)) {
                if ((_e138.y < 2.5)) {
                    local_436 = (_e138.x > ((lp_9 * 1.02) + 0.5));
                } else {
                    local_436 = false;
                }
                bool _e213 = local_436;
                if (!(_e213)) {
                    vec4 _e215 = accb;
                    accb = (_e215 + (_e137 * bw));
                    float _e218 = swb;
                    swb = (_e218 + bw);
                    float _e220 = cvb;
                    cvb = (_e220 + bil);
                }
                if (inner_2) {
                    local_437 = (_e138.y < 2.5);
                } else {
                    local_437 = false;
                }
                bool _e228 = local_437;
                if (_e228) {
                    float _e229 = bd_2;
                    bd_2 = min(_e229, _e138.x);
                }
                continue;
            }
            vec4 _e232 = acc_2;
            acc_2 = (_e232 + (_e137 * w_18));
            float _e235 = sw;
            sw = (_e235 + w_18);
            float _e237 = near_dz;
            if ((dz_1 < _e237)) {
                near_dz = dz_1;
                near_c = _e137;
            }
        }
    }
    float _e242 = cvb;
    float _e243 = cvt;
    float cov = (_e242 / max(_e243, 0.0001));
    vec4 _e247 = near_c;
    vec4 _e248 = acc_2;
    float _e249 = sw;
    float _e254 = sw;
    vec4 land = ((_e254 >= 0.001) ? (_e248 / vec4(max(_e249, 1e-6))) : _e247);
    vec4 _e258 = accb;
    float _e259 = swb;
    vec4 body_1 = (_e258 / vec4(max(_e259, 1e-6)));
    float _e264 = bd_2;
    float _e265 = pn;
    float _e266 = ds_1;
    float _e267 = dw;
    vec4 ex_1 = vec4(_e264, _e265, (_e266 / max(_e267, 0.0001)), 0.0);
    float _e273 = swb;
    if ((_e273 < 0.0001)) {
        return WeOut(land, ex_1);
    }
    float _e277 = sw;
    if ((_e277 < 0.001)) {
        local_438 = (cov > 0.0);
    } else {
        local_438 = false;
    }
    bool _e285 = local_438;
    if (_e285) {
        return WeOut(body_1, ex_1);
    }
    return WeOut(mix(land, body_1, cov), ex_1);
}

void main() {
    StageIn in0_1 = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    StageIn in_2 = StageIn(vec4(0.0), vec2(0.0));
    vec3 col = vec3(0.0);
    vec4 pc = vec4(1000000000.0, 0.0, 0.0, 0.0);
    bool local_1 = false;
    bool local_2 = false;
    float cs = 0.0;
    bool local_3 = false;
    bool local_4 = false;
    we_begin();
    float _e1 = now();
    bool _e2 = wef_black(_e1);
    if (_e2) {
        _fs2p_location0 = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    in_2 = in0_1;
    bool _e9 = wef_lean(_e1);
    if (!(_e9)) {
        StageIn _e11 = wef_jolt(in0_1);
        in_2 = _e11;
    }
    vec2 _e13 = in_2.uv;
    float _e14 = depth_at(_e13);
    bool _e15 = is_sky(_e14);
    vec2 _e17 = in_2.uv;
    vec3 _e18 = world_offset(_e17, _e14);
    float len0_ = (!(_e15) ? length(_e18) : 1000000000.0);
    vec4 _e24 = in_2.position;
    WeOut _e26 = we_up(_e24.xy, len0_);
    vec2 _e30 = in_2.uv;
    vec4 _e32 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e30)), 0.0);
    vec3 _e34 = srgb_to_linear(_e32.xyz);
    col = (_e34 * _e26.e.z);
    float tend = min(len0_, _e26.e.x);
    WefLight _e48 = wef_light();
    if ((_e26.e.y > 0.5)) {
        bool _e55 = wef_inside(_e1);
        local_1 = !(_e55);
    } else {
        local_1 = false;
    }
    bool _e58 = local_1;
    if (_e58) {
        vec2 _e60 = in_2.uv;
        vec3 _e62 = world_offset(_e60, RAY_DEPTH);
        vec4 _e65 = wef_pieces(normalize(_e62), tend, _e1, _e48, false);
        pc = _e65;
    }
    vec3 _e66 = col;
    col = ((_e66 * _e26.c.w) + _e26.c.xyz);
    float _e74 = pc.x;
    if ((_e74 < tend)) {
        vec3 _e76 = col;
        vec4 _e77 = pc;
        col = mix(_e76, _e77.yzw, (0.35 + (0.65 * _e26.c.w)));
    }
    if ((_e1 > WE_BREACH)) {
        local_2 = (_e48.L.y > 0.03);
    } else {
        local_2 = false;
    }
    bool _e95 = local_2;
    if (_e95) {
        vec4 _e98 = half_px_extra(ivec2(0));
        cs = _e98.y;
        float _e101 = cs;
        float _e102 = cs;
        cs = (_e101 - (2.0 * step(1.5, _e102)));
        vec3 _e108 = col;
        float _e114 = cs;
        col = (_e108 * mix((0.8 + (0.2 * float(_e15))), 1.0, clamp(_e114, 0.0, 1.0)));
    }
    vec3 _e119 = col;
    vec3 _e120 = wef_lens(_e119, _e1, _e48);
    col = _e120;
    float _e122 = we_w(WE_EYE_T);
    if ((_e122 > 0.0)) {
        local_3 = (_e1 >= _e122);
    } else {
        local_3 = false;
    }
    bool _e129 = local_3;
    if (_e129) {
        local_4 = (_e1 < (_e122 + WEF_SHUT_D));
    } else {
        local_4 = false;
    }
    bool _e136 = local_4;
    if (_e136) {
        vec3 _e137 = col;
        col = (_e137 * (1.0 - smoothstep(0.06, WEF_SHUT_D, (_e1 - _e122))));
    }
    vec3 _e145 = col;
    vec3 _e149 = linear_to_srgb(max(_e145, vec3(0.0)));
    _fs2p_location0 = vec4(_e149, 1.0);
    return;
}

