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
const uint ORBITAL_STAGE = 1u;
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

uint md_len_v = 0u;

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

vec3 wb_hy = vec3(0.0);

vec3 wb_hz = vec3(0.0);

float wb_phi[6] = float[6](0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

vec3 wb_psi = vec3(0.0);

float wb_glow = 0.0;

vec2 wb_strip_t = vec2(9.6, 14.0);

float wb_t = 0.0;

int wb_z = 0;

uint wb_zu = 0u;

vec2 wb_sway_d = vec2(0.0);

float wb_ready_l = -1000000000.0;

float wb_ready_h = -1000000000.0;

vec3 wb_lho = vec3(0.0);

vec3 wb_lhx = vec3(0.0);

WbCtx wb_c = WbCtx(0u, 0, vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec2(0.0), vec4(0.0), vec3(0.0), vec3(0.0));

bool wb_shadow = false;

float wb_bt = 1000000000.0;

WbV wb_bv = WbV(0.0, vec3(0.0), vec3(0.0), 0u);

WbCtx wb_bc = WbCtx(0u, 0, vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec2(0.0), vec4(0.0), vec3(0.0), vec3(0.0));

vec4 wb_cand[6] = vec4[6](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

vec4 wb_cpa[6] = vec4[6](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

vec4 wb_cpb[6] = vec4[6](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

uint wb_ncand = 0u;

vec2 wb_span = vec2(0.0);

bool wb_headonly = false;

bool wb_headfwd = false;

float wb_eye_d = 1000000000.0;

float wb_eb = 0.0;

vec3 wb_eye_o = vec3(0.0);

bool wb_tube = false;

vec3 wb_trd = vec3(0.0);

float wb_tm = 0.0;

bool wb_thead = false;

float wb_thd = 0.0;

vec3 wb_tpa = vec3(0.0);

vec3 wb_tax = vec3(0.0);

float wb_tl = 0.0;

float wb_tsa = 0.0;

float wb_tdir = 0.0;

WbFr wb_tfa = WbFr(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));

WbFr wb_tfb = WbFr(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));

WeMnd wef_m = WeMnd(vec3(0.0), 0.0, 0.0, vec3(0.0), 0);

vec2 wef_hd = vec2(0.0);

vec4 wef_loc = vec4(0.0);

float wef_landw = 0.0;

vec4 wef_puf[12] = vec4[12](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

vec4 wef_pax[12] = vec4[12](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

float wef_plife[12] = float[12](0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

vec2 wef_pmax = vec2(0.0);

vec4 wef_cl[14] = vec4[14](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

vec4 wef_ct[14] = vec4[14](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

float wef_ctl[14] = float[14](0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

vec2 wef_cmax = vec2(0.0);

uint wef_pni = 0u;

float wef_crease = 0.0;

float wef_glow = 0.0;

vec3 wef_earth = vec3(0.0);

float wef_clear = 0.0;

float wef_dt = 0.0;

vec3 wef_L = vec3(0.0);

float wef_tt = 0.0;

float wef_fr = 0.0;

bool wef_tab = false;

float wef_hkf = 0.0;

bool wef_full = false;

float wef_land_sh = 0.0;

vec3 wef_rel = vec3(0.0);

vec4 wef_sc_r0 = vec4(0.0), wef_sc_r1 = vec4(0.0), wef_sc_r2 = vec4(0.0), wef_sc_r3 = vec4(0.0), wef_sc_r4 = vec4(0.0), wef_sc_r5 = vec4(0.0), wef_sc_r6 = vec4(0.0), wef_sc_r7 = vec4(0.0), wef_sc_r8 = vec4(0.0), wef_sc_r9 = vec4(0.0), wef_sc_r10 = vec4(0.0), wef_sc_r11 = vec4(0.0), wef_sc_r12 = vec4(0.0), wef_sc_r13 = vec4(0.0), wef_sc_r14 = vec4(0.0), wef_sc_r15 = vec4(0.0), wef_sc_r16 = vec4(0.0), wef_sc_r17 = vec4(0.0), wef_sc_r18 = vec4(0.0), wef_sc_r19 = vec4(0.0);

float wef_st_r0 = 0.0, wef_st_r1 = 0.0, wef_st_r2 = 0.0, wef_st_r3 = 0.0, wef_st_r4 = 0.0, wef_st_r5 = 0.0, wef_st_r6 = 0.0, wef_st_r7 = 0.0, wef_st_r8 = 0.0, wef_st_r9 = 0.0, wef_st_r10 = 0.0, wef_st_r11 = 0.0, wef_st_r12 = 0.0, wef_st_r13 = 0.0, wef_st_r14 = 0.0, wef_st_r15 = 0.0, wef_st_r16 = 0.0, wef_st_r17 = 0.0, wef_st_r18 = 0.0, wef_st_r19 = 0.0;

uint wef_ns = 0u;

int wef_ok = 0;

vec2 wef_px = vec2(0.0);

float wef_eye_t = -1000000000.0;

vec4 wef_eye_c = vec4(0.0);

float wef_eye_v = 0.0;

WeHit wef_pre_hit = WeHit(0.0, vec3(0.0), vec3(0.0), 0u, 0.0, 0.0, 0u, 0u, vec2(0.0), 0.0, 0.0, 0.0, 0.0, vec3(0.0), 0.0);

float wef_cam_sh = 0.0;

bool wef_pnear = false;

float wef_up_ds = 0.0;

vec3 wef_pre_bc = vec3(0.0);

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;
layout(location = 1) out vec4 _fs2p_location1;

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

vec2 wb_sway(float s_9) {
    float env = 0.0;
    float flick = 0.0;
    uint i_36 = 0u;
    bool local_69 = false;
    bool local_70 = false;
    float _e6 = wb_sh;
    float b_35 = (_e6 - s_9);
    float _e9 = wb_sh;
    float tail = (_e9 - WE_LEN);
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            uint _e78 = i_36;
            i_36 = (_e78 + 1u);
        }
        loop_init_14 = false;
        uint _e14 = i_36;
        uint _e16 = wb_n;
        if ((_e14 < _e16)) {
        } else {
            break;
        }
        {
            uint _e19 = i_36;
            float s0_2 = wb_s0_[_e19];
            uint _e23 = i_36;
            float s1_2 = wb_s1_[_e23];
            if ((s_9 >= s0_2)) {
                local_69 = (s_9 <= s1_2);
            } else {
                local_69 = false;
            }
            bool _e31 = local_69;
            if (_e31) {
                float _e37 = we_ss(8.0, 110.0, min((s_9 - s0_2), (s1_2 - s_9)));
                env = _e37;
                float u_29 = (tail - s0_2);
                if ((u_29 > -6.0)) {
                    local_70 = (u_29 < 600.0);
                } else {
                    local_70 = false;
                }
                bool _e46 = local_70;
                if (_e46) {
                    float m_28 = clamp(((b_35 - 1686.0) / 150.0), 0.0, 1.0);
                    float _e62 = we_ss(-6.0, 20.0, u_29);
                    float a_27 = ((10.0 * exp((-(u_29) / 120.0))) * _e62);
                    float _e76 = we_ss(0.0, 30.0, (s_9 - s0_2));
                    flick = ((((a_27 * m_28) * m_28) * sin(((m_28 * 4.2) - (u_29 / 15.0)))) * _e76);
                }
            }
        }
    }
    float t_70 = wb_t;
    float a1_ = ((((b_35 * TAU) / 320.0) - (1.7 * t_70)) + 1.3);
    float a2_ = (((b_35 * TAU) / 130.0) + (2.3 * t_70));
    float a3_ = ((((b_35 * TAU) / 240.0) - (1.3 * t_70)) + 0.4);
    float _e109 = env;
    wb_sway_d = (-(_e109) * vec2(((((WB_SWAY * cos(a1_)) * TAU) / 320.0) + (((1.4 * cos(a2_)) * TAU) / 130.0)), (((WB_HEAVE * cos(a3_)) * TAU) / 240.0)));
    float _e135 = env;
    float _e144 = flick;
    float z_4 = ((_e135 * ((WB_SWAY * sin(a1_)) + (1.4 * sin(a2_)))) + _e144);
    float _e146 = env;
    float y_3 = ((_e146 * WB_HEAVE) * sin(a3_));
    return vec2(z_4, y_3);
}

float wb_bendw(float b_10) {
    float _e3 = we_ss(WB_NECK, WB_HINGE, b_10);
    return _e3;
}

WbFr wb_frame(float s_10) {
    vec3 p_22 = vec3(0.0);
    vec3 x_11 = vec3(0.0);
    vec3 z_1 = vec3(0.0);
    vec3 y = vec3(0.0);
    vec3 k_14 = vec3(0.0);
    bool local_71 = false;
    WbFr _e1 = wb_fr(s_10);
    vec2 _e2 = wb_sway(s_10);
    vec2 dw_1 = wb_sway_d;
    p_22 = ((_e1.p + (_e1.z * _e2.x)) + (_e1.y * _e2.y));
    x_11 = normalize(((_e1.x + (_e1.z * dw_1.x)) + (_e1.y * dw_1.y)));
    vec3 _e27 = x_11;
    vec3 _e29 = x_11;
    z_1 = normalize((_e1.z - (_e27 * dot(_e1.z, _e29))));
    vec3 _e35 = z_1;
    vec3 _e36 = x_11;
    y = cross(_e35, _e36);
    k_14 = _e1.k;
    float _e42 = wb_sh;
    float b_36 = (_e42 - s_10);
    float _e45 = wb_alpha;
    if ((_e45 > 0.0001)) {
        local_71 = (b_36 < WB_NECK);
    } else {
        local_71 = false;
    }
    bool _e53 = local_71;
    if (_e53) {
        float _e55 = wb_alpha;
        float _e56 = wb_bendw(b_36);
        float ang_8 = (_e55 * _e56);
        vec3 _e59 = wb_pivot;
        vec3 _e60 = p_22;
        vec3 _e62 = wb_pivot;
        vec3 _e65 = wb_axis;
        vec3 _e66 = wb_rot((_e60 - _e62), _e65, ang_8);
        p_22 = (_e59 + _e66);
        vec3 _e68 = x_11;
        vec3 _e70 = wb_axis;
        vec3 _e71 = wb_rot(_e68, _e70, ang_8);
        x_11 = _e71;
        vec3 _e72 = y;
        vec3 _e74 = wb_axis;
        vec3 _e75 = wb_rot(_e72, _e74, ang_8);
        y = _e75;
        vec3 _e76 = z_1;
        vec3 _e78 = wb_axis;
        vec3 _e79 = wb_rot(_e76, _e78, ang_8);
        z_1 = _e79;
        vec3 _e80 = k_14;
        vec3 _e82 = wb_axis;
        vec3 _e83 = wb_rot(_e80, _e82, ang_8);
        k_14 = _e83;
        float _e85 = wb_alpha;
        float _e88 = wb_bendw((b_36 - 1.0));
        float _e91 = wb_bendw((b_36 + 1.0));
        float da = ((_e85 * (_e88 - _e91)) * 0.5);
        vec3 _e96 = k_14;
        vec3 _e98 = wb_axis;
        vec3 _e99 = x_11;
        k_14 = (_e96 + (cross(_e98, _e99) * da));
    }
    vec3 _e103 = p_22;
    vec3 _e104 = x_11;
    vec3 _e105 = y;
    vec3 _e106 = z_1;
    vec3 _e107 = k_14;
    return WbFr(_e103, _e104, _e105, _e106, _e107);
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

float wb_strip(float b_12) {
    if ((b_12 > WB_STRIP_B)) {
        return 0.0;
    }
    float _e6 = wb_strip_t.x;
    float _e9 = wb_strip_t.y;
    float _e11 = wb_t;
    float _e12 = we_ss(_e6, _e9, _e11);
    float _e17 = we_ss(WB_STRIP_B, 130.0, b_12);
    return ((1.0 - _e12) * _e17);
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
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            uint _e104 = i_37;
            i_37 = (_e104 + 1u);
        }
        loop_init_15 = false;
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
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            uint _e60 = i_38;
            i_38 = (_e60 + 1u);
        }
        loop_init_16 = false;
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

void wb_setup(float t_16) {
    bool local_72 = false;
    float lk_1 = 0.0;
    uint i_39 = 0u;
    WbFr hf = WbFr(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    float inland = 0.0;
    uint i_40 = 0u;
    bool local_73 = false;
    int j_3 = 0;
    wb_setup_core(t_16);
    bool _e2 = wb_ok;
    if (!(!(_e2))) {
        float _e8 = wb_ready_h;
        local_72 = (t_16 == _e8);
    } else {
        local_72 = true;
    }
    bool _e11 = local_72;
    if (_e11) {
        return;
    }
    wb_ready_h = t_16;
    float op_1 = wb_open;
    float gp_2 = wb_gape;
    bool loop_init_17 = true;
    while(true) {
        if (!loop_init_17) {
            uint _e49 = i_39;
            i_39 = (_e49 + 1u);
        }
        loop_init_17 = false;
        uint _e21 = i_39;
        uint _e23 = wb_n;
        if ((_e21 < _e23)) {
        } else {
            break;
        }
        {
            uint _e25 = i_39;
            vec4 _e26 = we_arch_hold(_e25);
            if ((_e26.x >= 0.0)) {
                float _e30 = lk_1;
                float _e37 = we_ss((_e26.x - 0.7), (_e26.x + 0.9), t_16);
                float _e44 = we_ss((_e26.y - 0.2), (_e26.y + 1.1), t_16);
                lk_1 = max(_e30, (_e37 * (1.0 - _e44)));
            }
        }
    }
    wb_alpha = 0.0;
    float _e55 = wb_sh;
    WbFr _e58 = wb_frame((_e55 - WB_HINGE));
    hf = _e58;
    float _e60 = lk_1;
    if ((_e60 > 0.001)) {
        float _e64 = wb_sh;
        float sp_1 = (_e64 - WB_NECK);
        WbFr _e67 = wb_fr(sp_1);
        vec2 _e68 = wb_sway(sp_1);
        wb_pivot = ((_e67.p + (_e67.z * _e68.x)) + (_e67.y * _e68.y));
        vec3 hp = hf.p;
        vec3 _e82 = we_o;
        vec3 g_9 = normalize((-(_e82) - hp));
        vec3 _e87 = hf.x;
        float c_46 = clamp(dot(_e87, g_9), -1.0, 1.0);
        vec3 _e93 = hf.x;
        vec3 ax_8 = cross(_e93, g_9);
        if ((length(ax_8) > 0.0001)) {
            wb_axis = normalize(ax_8);
            bool loop_init_18 = true;
            while(true) {
                if (!loop_init_18) {
                    uint _e136 = i_40;
                    i_40 = (_e136 + 1u);
                }
                loop_init_18 = false;
                uint _e104 = i_40;
                uint _e106 = wb_n;
                if ((_e104 < _e106)) {
                } else {
                    break;
                }
                {
                    uint _e109 = i_40;
                    float _e111 = wb_s0_[_e109];
                    if ((sp_1 >= _e111)) {
                        uint _e116 = i_40;
                        float _e118 = wb_s1_[_e116];
                        local_73 = (sp_1 <= _e118);
                    } else {
                        local_73 = false;
                    }
                    bool _e121 = local_73;
                    if (_e121) {
                        uint _e125 = i_40;
                        float _e127 = wb_s0_[_e125];
                        uint _e130 = i_40;
                        float _e132 = wb_s1_[_e130];
                        float _e135 = we_ss(0.0, 60.0, min((sp_1 - _e127), (_e132 - sp_1)));
                        inland = _e135;
                    }
                }
            }
            float _e143 = lk_1;
            float _e145 = inland;
            vec3 _e150 = we_o;
            float _e153 = we_ss(60.0, 160.0, length((_e150 + hp)));
            wb_alpha = (((min(acos(c_46), WB_LOOK_MAX) * _e143) * _e145) * _e153);
        }
    }
    float _e156 = wb_alpha;
    if ((_e156 > 0.0001)) {
        float _e160 = wb_alpha;
        float _e162 = wb_bendw(WB_HINGE);
        float ang_9 = (_e160 * _e162);
        vec3 _e166 = wb_pivot;
        vec3 _e168 = hf.p;
        vec3 _e170 = wb_pivot;
        vec3 _e173 = wb_axis;
        vec3 _e174 = wb_rot((_e168 - _e170), _e173, ang_9);
        hf.p = (_e166 + _e174);
        vec3 _e178 = hf.x;
        vec3 _e180 = wb_axis;
        vec3 _e181 = wb_rot(_e178, _e180, ang_9);
        hf.x = _e181;
        vec3 _e184 = hf.y;
        vec3 _e186 = wb_axis;
        vec3 _e187 = wb_rot(_e184, _e186, ang_9);
        hf.y = _e187;
        vec3 _e190 = hf.z;
        vec3 _e192 = wb_axis;
        vec3 _e193 = wb_rot(_e190, _e192, ang_9);
        hf.z = _e193;
    }
    float sk_2 = (0.012 * op_1);
    float a1_1 = ((sk_2 * sin((29.0 * t_16))) + ((0.6 * sk_2) * sin(((47.0 * t_16) + 1.3))));
    float a2_1 = ((sk_2 * sin(((33.0 * t_16) + 1.0))) + ((0.6 * sk_2) * sin(((41.0 * t_16) + 0.2))));
    vec3 _e225 = hf.x;
    vec3 _e227 = hf.y;
    vec3 _e231 = hf.z;
    vec3 hx = normalize(((_e225 + (_e227 * a1_1)) + (_e231 * a2_1)));
    vec3 _e236 = hf.z;
    vec3 _e238 = hf.z;
    vec3 hz_1 = normalize((_e236 - (hx * dot(_e238, hx))));
    wb_hx = hx;
    wb_hz = hz_1;
    wb_hy = cross(hz_1, hx);
    vec3 _e249 = we_o;
    vec3 _e251 = hf.p;
    wb_ho = (_e249 + _e251);
    float phi_1 = mix(mix(WB_PHI_SHUT, WB_PHI_OPEN, op_1), WB_PHI_GAPE, gp_2);
    bool loop_init_19 = true;
    while(true) {
        if (!loop_init_19) {
            int _e300 = j_3;
            j_3 = (_e300 + 1);
        }
        loop_init_19 = false;
        int _e260 = j_3;
        int _e262 = wb_z;
        if ((_e260 < (6 + _e262))) {
        } else {
            break;
        }
        {
            int _e266 = j_3;
            float fj = float(_e266);
            float var_j = ((0.08 * sin(((fj * 2.1) + 1.0))) * max(op_1, gp_2));
            float shake = ((0.035 * op_1) * (sin(((37.0 * t_16) + (1.7 * fj))) + (0.6 * sin(((23.0 * t_16) + (fj * 0.9))))));
            int _e296 = j_3;
            wb_phi[_e296] = ((phi_1 + var_j) + shake);
        }
    }
    return;
}

vec3 wb_bent(float s_11, vec3 p_23) {
    bool local_74 = false;
    float _e3 = wb_sh;
    float b_37 = (_e3 - s_11);
    float _e6 = wb_alpha;
    if ((_e6 > 0.0001)) {
        local_74 = (b_37 < WB_NECK);
    } else {
        local_74 = false;
    }
    bool _e14 = local_74;
    if (_e14) {
        vec3 _e16 = wb_pivot;
        vec3 _e18 = wb_pivot;
        vec3 _e21 = wb_axis;
        float _e23 = wb_alpha;
        float _e24 = wb_bendw(b_37);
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
    bool loop_init_20 = true;
    while(true) {
        if (!loop_init_20) {
            uint _e76 = i_42;
            i_42 = (_e76 + 1u);
        }
        loop_init_20 = false;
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
    float ax_9 = abs(x_12);
    float ay = abs(y_1);
    float a_28 = (min(ax_9, ay) / max(max(ax_9, ay), 1e-20));
    float s_33 = (a_28 * a_28);
    r_5 = (((((((-0.046496473 * s_33) + 0.15931422) * s_33) - 0.32762277) * s_33) * a_28) + a_28);
    float _e21 = r_5;
    float _e22 = r_5;
    r_5 = ((ay > ax_9) ? (1.5707963 - _e22) : _e21);
    float _e27 = r_5;
    float _e28 = r_5;
    r_5 = ((x_12 < 0.0) ? (3.1415927 - _e28) : _e27);
    float _e34 = r_5;
    float _e35 = r_5;
    return ((y_1 < 0.0) ? -(_e35) : _e34);
}

uint wb_ring_occ(vec3 c_15) {
    bool local_76 = false;
    bool local_77 = false;
    bool local_78 = false;
    bool local_79 = false;
    bool local_80 = false;
    bool local_81 = false;
    bool local_82 = false;
    bool local_83 = false;
    bool local_84 = false;
    bool local_85 = false;
    bool local_86 = false;
    bool local_87 = false;
    bool local_88 = false;
    bool local_89 = false;
    bool local_90 = false;
    bool local_91 = false;
    bool local_92 = false;
    bool local_93 = false;
    bool local_94 = false;
    bool local_95 = false;
    bool local_96 = false;
    bool local_97 = false;
    bool local_98 = false;
    bool local_99 = false;
    uint tr_1 = 0u;
    bool local_100 = false;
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
    bool local_111 = false;
    bool local_112 = false;
    bool local_113 = false;
    bool local_114 = false;
    bool local_115 = false;
    bool local_116 = false;
    float tau_4 = wb_c.a.y;
    vec2 yz = c_15.yz;
    float rr_2 = length(yz);
    float rho = (rr_2 / tau_4);
    vec2 _e10 = wb_c.k;
    float f_25 = clamp((1.0 - dot(_e10, yz)), 0.4, 1.9);
    float xf = (c_15.x / f_25);
    float strip = wb_c.a.z;
    if ((abs(xf) > (8.5 + 7.0))) {
        if ((strip > 0.0)) {
            local_77 = (xf > (-(8.5) - 3.5));
        } else {
            local_77 = false;
        }
        bool _e39 = local_77;
        if (_e39) {
            local_78 = (xf < (8.5 + 1.0));
        } else {
            local_78 = false;
        }
        bool _e46 = local_78;
        local_76 = !(_e46);
    } else {
        local_76 = false;
    }
    bool _e49 = local_76;
    if (_e49) {
        return 0u;
    }
    float bc_1 = wb_c.a.x;
    float bcell = (bc_1 - xf);
    if ((bcell > (1835.0 - (0.25 * rr_2)))) {
        return 0u;
    }
    bool _e63 = wb_shadow;
    if (_e63) {
        local_79 = (xf > 8.5);
    } else {
        local_79 = false;
    }
    bool _e68 = local_79;
    if (_e68) {
        local_80 = (xf < (8.5 + 3.5));
    } else {
        local_80 = false;
    }
    bool _e75 = local_80;
    if (_e75) {
        local_81 = (rho > 28.5);
    } else {
        local_81 = false;
    }
    bool _e81 = local_81;
    if (_e81) {
        local_82 = (rho < 35.0);
    } else {
        local_82 = false;
    }
    bool _e87 = local_82;
    if (_e87) {
        return 1u;
    }
    float _e90 = wb_rib(bcell);
    float rin = (WB_RT - (1.5 * _e90));
    if (!((rho < rin))) {
        if ((rho > 36.6)) {
            local_84 = (strip <= 0.0);
        } else {
            local_84 = false;
        }
        bool _e105 = local_84;
        local_83 = _e105;
    } else {
        local_83 = true;
    }
    bool _e107 = local_83;
    if (_e107) {
        return 0u;
    }
    int _e111 = wb_c.id;
    uint kh = uint((_e111 + 4096));
    if ((rho <= WB_RC)) {
        local_85 = (abs(xf) <= (8.5 + 7.0));
    } else {
        local_85 = false;
    }
    bool _e124 = local_85;
    if (_e124) {
        float _e125 = wb_hc(c_15, kh);
        if ((rho < (rin + 1.0))) {
            float _e129 = wb_rib(bcell);
            float groove = (1.0 - _e129);
            if ((groove > 0.5)) {
                local_86 = (_e125 < 0.45);
            } else {
                local_86 = false;
            }
            bool _e139 = local_86;
            if (_e139) {
                uint _e142 = wb_blk(WB_M_SCULK, WB_B_SCULK);
                return _e142;
            }
            uint _e153 = wb_blk(WB_M_THROAT, ((_e125 > 0.8) ? WB_B_PDEEP : ((_e125 < 0.35) ? WB_B_BLACK : WB_B_DEEPSLATE)));
            return _e153;
        }
        if ((abs(xf) > (8.5 + 2.5))) {
            uint _e164 = wb_blk(WB_M_JOINT, ((_e125 < 0.5) ? WB_B_DEEPSLATE : WB_B_BLACK));
            return _e164;
        }
        float _e170 = we_ss((8.5 - 3.0), (8.5 + 2.0), abs(xf));
        if ((_e125 < (0.15 + (0.2 * _e170)))) {
            uint _e178 = wb_blk(WB_M_SCULK, WB_B_SCULK);
            return _e178;
        }
        uint _e188 = wb_blk(WB_M_JOINT, ((_e125 < (0.55 + (0.25 * _e170))) ? WB_B_DEEPSLATE : WB_B_TUFF));
        return _e188;
    }
    float _e191 = wb_atan2_(yz.y, yz.x);
    float _e196 = wb_c.a.w;
    float thp = ((_e191 + _e196) + 25.132742);
    float jf = floor((thp / 0.5235988));
    float u_30 = (((thp / 0.5235988) - jf) - 0.5);
    uint j_9 = (uint(jf) % 12u);
    float arc = ((u_30 * 0.5235988) * rho);
    float hw_2 = (((0.5 * 0.5235988) * rho) - 0.85);
    float _e217 = wb_h(kh, j_9, 1u);
    float along_4 = clamp(((8.5 - xf) / 19.5), 0.0, 1.0);
    float rflat = ((30.8 + (4.6 * along_4)) + ((_e217 - 0.5) * 1.8));
    float edge_2 = min((abs(arc) / max(hw_2, 1.0)), 1.0);
    float _e246 = we_ss(0.0, 0.14, along_4);
    float rtop = ((rflat - (((2.6 * edge_2) * edge_2) * edge_2)) - (1.4 * (1.0 - _e246)));
    if ((xf >= (-(8.5) - 3.0))) {
        local_87 = (xf <= (8.5 - 0.5));
    } else {
        local_87 = false;
    }
    bool inplate = local_87;
    if (inplate) {
        local_88 = (rho >= 27.0);
    } else {
        local_88 = false;
    }
    bool _e268 = local_88;
    if (_e268) {
        if ((abs(arc) <= hw_2)) {
            local_89 = (rho <= rtop);
        } else {
            local_89 = false;
        }
        bool _e275 = local_89;
        if (_e275) {
            float _e276 = wb_hc(c_15, kh);
            float _e291 = wb_h(kh, ((j_9 * 64u) + uint(floor(((xf + 40.0) / 2.5)))), ((arc > 0.0) ? 4u : 3u));
            if (((hw_2 - abs(arc)) < 1.7)) {
                local_90 = (_e291 < 0.3);
            } else {
                local_90 = false;
            }
            bool _e301 = local_90;
            if (!(_e301)) {
                local_91 = (_e276 < 0.004);
            } else {
                local_91 = true;
            }
            bool _e308 = local_91;
            if (_e308) {
                uint _e311 = wb_blk(WB_M_SCULK, WB_B_SCULK);
                return _e311;
            }
            if ((rho > (rtop - 1.2))) {
                if (!(((hw_2 - abs(arc)) < 1.4))) {
                    local_93 = (along_4 > 0.9);
                } else {
                    local_93 = true;
                }
                bool _e329 = local_93;
                if (!(_e329)) {
                    local_94 = (along_4 < 0.1);
                } else {
                    local_94 = true;
                }
                bool _e336 = local_94;
                local_92 = _e336;
            } else {
                local_92 = false;
            }
            bool _e338 = local_92;
            uint worn = (_e338 ? 65536u : 0u);
            if ((along_4 > 0.86)) {
                float _e345 = wb_h(kh, j_9, 5u);
                local_95 = (_e345 < 0.55);
            } else {
                local_95 = false;
            }
            bool _e349 = local_95;
            if (_e349) {
                uint _e352 = wb_blk(WB_M_PLATE, WB_B_PBBRICKS);
                return (_e352 | worn);
            }
            float _e356 = wb_h(kh, j_9, 2u);
            uint _e357 = wb_plate_stone(_e356, _e276);
            uint _e358 = wb_blk(WB_M_PLATE, _e357);
            return (_e358 | worn);
        }
        if ((abs(arc) > hw_2)) {
            local_96 = (rho <= 29.1);
        } else {
            local_96 = false;
        }
        bool _e367 = local_96;
        if (_e367) {
            uint _e370 = wb_blk(WB_M_SCULK, WB_B_SCULK);
            return _e370;
        }
    }
    if ((strip > 0.0)) {
        float ath = abs(_e191);
        if ((ath < 1.1)) {
            local_97 = (xf > (-(8.5) - 3.0));
        } else {
            local_97 = false;
        }
        bool _e383 = local_97;
        if (_e383) {
            local_98 = (xf < (8.5 + 0.5));
        } else {
            local_98 = false;
        }
        bool _e390 = local_98;
        if (_e390) {
            float _e405 = wb_h(kh, uint(floor((xf + 20.0))), 9u);
            float dep = (1.0 + ((3.2 * (1.0 - ((ath / 1.1) * (ath / 1.1)))) * (0.6 + (0.4 * _e405))));
            float base_5 = ((abs(arc) > hw_2) ? 29.1 : rtop);
            if ((rho > base_5)) {
                local_99 = (rho <= (rflat + dep));
            } else {
                local_99 = false;
            }
            bool _e423 = local_99;
            if (_e423) {
                float _e424 = wb_hc(c_15, kh);
                float _e431 = wb_hc(floor((c_15 / vec3(3.0))), (kh + 17u));
                float keep_2 = (((strip * 1.4) - (0.45 * ath)) - (0.1 * (rho - rflat)));
                if ((((0.75 * _e431) + (0.25 * _e424)) < keep_2)) {
                    uint _e455 = wb_blk(WB_M_LAND, ((rho > ((rflat + dep) - 1.0)) ? WB_B_GRASS : WB_B_DIRT));
                    return _e455;
                }
                return 0u;
            }
        }
        bool loop_init_21 = true;
        while(true) {
            if (!loop_init_21) {
                uint _e655 = tr_1;
                tr_1 = (_e655 + 1u);
            }
            loop_init_21 = false;
            uint _e459 = tr_1;
            uint _e462 = wb_zu;
            if ((_e459 < (2u + _e462))) {
            } else {
                break;
            }
            {
                if (!((c_15.y < 29.0))) {
                    local_100 = (abs(c_15.z) > 16.0);
                } else {
                    local_100 = true;
                }
                bool _e476 = local_100;
                if (_e476) {
                    break;
                }
                uint _e478 = tr_1;
                float _e479 = wb_h(kh, 7u, _e478);
                if ((_e479 < 0.6)) {
                    uint _e485 = tr_1;
                    float _e486 = wb_h(kh, 8u, _e485);
                    local_101 = (_e486 < ((strip * 1.5) - 0.45));
                } else {
                    local_101 = false;
                }
                bool _e493 = local_101;
                if (_e493) {
                    uint _e498 = tr_1;
                    float _e499 = wb_h(kh, 10u, _e498);
                    float xt = (floor(((-(8.5) + 2.0) + (_e499 * 13.0))) + 0.5);
                    uint _e507 = tr_1;
                    float _e508 = wb_h(kh, 11u, _e507);
                    float zt = (floor(((_e508 - 0.5) * 26.0)) + 0.5);
                    float al_1 = clamp(((8.5 - xt) / 19.5), 0.0, 1.0);
                    float rs_3 = ((30.8 + (4.6 * al_1)) + 2.6);
                    float yb = (floor(sqrt(max(((rs_3 * rs_3) - (zt * zt)), 0.0))) + 0.5);
                    float dy = (c_15.y - yb);
                    float dx_1 = abs((c_15.x - xt));
                    float dz = abs((c_15.z - zt));
                    if ((dx_1 < 0.1)) {
                        local_102 = (dz < 0.1);
                    } else {
                        local_102 = false;
                    }
                    bool _e552 = local_102;
                    if (_e552) {
                        local_103 = (dy > -1.5);
                    } else {
                        local_103 = false;
                    }
                    bool _e558 = local_103;
                    if (_e558) {
                        local_104 = (dy < 5.0);
                    } else {
                        local_104 = false;
                    }
                    bool _e564 = local_104;
                    if (_e564) {
                        uint _e567 = wb_blk(WB_M_LAND, WB_B_LOG);
                        return _e567;
                    }
                    if ((dy > 2.5)) {
                        local_105 = (dy < 4.5);
                    } else {
                        local_105 = false;
                    }
                    bool _e575 = local_105;
                    if (_e575) {
                        local_106 = (dx_1 < 2.1);
                    } else {
                        local_106 = false;
                    }
                    bool _e581 = local_106;
                    if (_e581) {
                        local_107 = (dz < 2.1);
                    } else {
                        local_107 = false;
                    }
                    bool _e587 = local_107;
                    if (_e587) {
                        if ((dx_1 > 1.9)) {
                            local_109 = (dz > 1.9);
                        } else {
                            local_109 = false;
                        }
                        bool _e597 = local_109;
                        if (_e597) {
                            float _e602 = wb_hc(c_15, (kh + 3u));
                            local_110 = (_e602 < 0.6);
                        } else {
                            local_110 = false;
                        }
                        bool _e606 = local_110;
                        local_108 = !(_e606);
                    } else {
                        local_108 = false;
                    }
                    bool _e609 = local_108;
                    if (_e609) {
                        uint _e612 = wb_blk(WB_M_LAND, WB_B_LEAVES);
                        return _e612;
                    }
                    if ((dy > 4.5)) {
                        local_111 = (dy < 6.5);
                    } else {
                        local_111 = false;
                    }
                    bool _e620 = local_111;
                    if (_e620) {
                        local_112 = (dx_1 < 1.1);
                    } else {
                        local_112 = false;
                    }
                    bool _e626 = local_112;
                    if (_e626) {
                        local_113 = (dz < 1.1);
                    } else {
                        local_113 = false;
                    }
                    bool _e632 = local_113;
                    if (_e632) {
                        if ((dx_1 > 0.9)) {
                            local_115 = (dz > 0.9);
                        } else {
                            local_115 = false;
                        }
                        bool _e642 = local_115;
                        if (_e642) {
                            local_116 = (dy > 5.5);
                        } else {
                            local_116 = false;
                        }
                        bool _e648 = local_116;
                        local_114 = !(_e648);
                    } else {
                        local_114 = false;
                    }
                    bool _e651 = local_114;
                    if (_e651) {
                        uint _e654 = wb_blk(WB_M_LAND, WB_B_LEAVES);
                        return _e654;
                    }
                }
            }
        }
    }
    return 0u;
}

uint wb_head_occ(vec3 c_16) {
    bool local_117 = false;
    bool local_118 = false;
    bool local_119 = false;
    bool local_120 = false;
    bool local_121 = false;
    bool local_122 = false;
    float x_25 = c_16.x;
    float rho_1 = length(c_16.yz);
    float _e5 = wb_hc(c_16, 777u);
    float _e11 = wb_hc(floor((c_16 / vec3(2.0))), 778u);
    if ((x_25 > (-1.5 - (1.5 * _e11)))) {
        local_117 = (x_25 < 2.6);
    } else {
        local_117 = false;
    }
    bool _e22 = local_117;
    if (_e22) {
        local_118 = (rho_1 > 23.0);
    } else {
        local_118 = false;
    }
    bool _e28 = local_118;
    if (_e28) {
        float _e36 = wb_hc(floor((c_16 / vec3(2.0))), 779u);
        local_119 = (rho_1 < (29.0 + (1.6 * _e36)));
    } else {
        local_119 = false;
    }
    bool _e43 = local_119;
    if (_e43) {
        uint _e58 = wb_blk(WB_M_GUM, ((_e5 > 0.62) ? ((rho_1 < 26.0) ? WB_B_SCULK : WB_B_DEEPSLATE) : ((_e5 < 0.35) ? WB_B_PBLACK : WB_B_BLACK)));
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
    if ((rho_1 < WB_RC)) {
        float _e74 = we_ss(-15.0, -1.0, x_25);
        float _e80 = wb_rib((-(x_25) + 40.0));
        float rw_1 = (mix(WB_RT, 24.0, _e74) - (1.2 * _e80));
        if ((rho_1 >= rw_1)) {
            if ((rho_1 < (rw_1 + 1.0))) {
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

uint wb_petal_occ(vec3 c_17) {
    bool local_123 = false;
    bool local_124 = false;
    bool local_125 = false;
    bool local_126 = false;
    bool local_127 = false;
    bool local_128 = false;
    bool local_129 = false;
    bool local_130 = false;
    bool local_131 = false;
    bool local_132 = false;
    float u_31 = c_17.x;
    float w_16 = c_17.y;
    float v_14 = c_17.z;
    if (!((u_31 < 0.0))) {
        local_123 = (u_31 > WB_PET_L);
    } else {
        local_123 = true;
    }
    bool _e12 = local_123;
    if (_e12) {
        return 0u;
    }
    float un = (u_31 / WB_PET_L);
    float _e29 = we_ss(0.7, 1.0, un);
    float hw_3 = ((14.5 + (5.0 * sin((3.14159 * min((un * 1.25), 1.0))))) - (6.0 * _e29));
    float vn = (v_14 / hw_3);
    if (!((abs(vn) > 1.0))) {
        local_124 = (u_31 > (WB_PET_L - ((9.0 * vn) * vn)));
    } else {
        local_124 = true;
    }
    bool _e47 = local_124;
    if (_e47) {
        return 0u;
    }
    float phi_2 = wb_c.a.x;
    float rr_3 = ((WB_PET_R + (u_31 * sin(phi_2))) + (w_16 * cos(phi_2)));
    if (!((rr_3 <= 0.5))) {
        local_125 = (abs(v_14) > ((0.5774 * rr_3) + 0.35));
    } else {
        local_125 = true;
    }
    bool _e72 = local_125;
    if (_e72) {
        return 0u;
    }
    float rc_1 = max((WB_PET_R - (0.5 * u_31)), 7.0);
    float w0_ = ((-(v_14) * v_14) / (2.0 * rc_1));
    float band = fract((u_31 / 9.0));
    if ((abs(v_14) < 1.6)) {
        local_126 = (u_31 < 41.0);
    } else {
        local_126 = false;
    }
    bool spine = local_126;
    float th_5 = ((((6.0 - (2.4 * un)) + (1.6 * (1.0 - (vn * vn)))) + (spine ? 1.5 : 0.0)) + ((band > 0.55) ? 1.0 : 0.0));
    if (!((w_16 < (w0_ - 0.5)))) {
        local_127 = (w_16 > (w0_ + th_5));
    } else {
        local_127 = true;
    }
    bool _e126 = local_127;
    if (_e126) {
        return 0u;
    }
    int _e130 = wb_c.id;
    uint pid = uint(_e130);
    float _e134 = wb_hc(c_17, (900u + pid));
    if ((w_16 < (w0_ + 1.0))) {
        if ((abs(v_14) < 1.6)) {
            local_128 = (_e134 < 0.6);
        } else {
            local_128 = false;
        }
        bool _e146 = local_128;
        if (!(_e146)) {
            if ((abs((fract(((u_31 / 7.0) + (v_14 * 0.05))) - 0.5)) < 0.08)) {
                local_130 = (_e134 < 0.7);
            } else {
                local_130 = false;
            }
            bool _e166 = local_130;
            local_129 = _e166;
        } else {
            local_129 = true;
        }
        bool _e168 = local_129;
        if (!(_e168)) {
            local_131 = (_e134 < 0.05);
        } else {
            local_131 = true;
        }
        bool _e175 = local_131;
        if (_e175) {
            uint _e178 = wb_blk(WB_M_SCULK, WB_B_SCULK);
            return _e178;
        }
        uint _e185 = wb_blk(WB_M_PETAL_IN, ((_e134 < 0.4) ? WB_B_DEEPSLATE : WB_B_PDEEP));
        return _e185;
    }
    if (!(((hw_3 - abs(v_14)) < 1.3))) {
        local_132 = (u_31 > ((WB_PET_L - ((9.0 * vn) * vn)) - 1.3));
    } else {
        local_132 = true;
    }
    bool _e202 = local_132;
    if (_e202) {
        uint _e205 = wb_blk(WB_M_PETAL, WB_B_PBBRICKS);
        return (_e205 | 65536u);
    }
    if (spine) {
        uint _e214 = wb_blk(WB_M_PETAL, ((_e134 < 0.25) ? WB_B_CHISEL : WB_B_BASALT));
        return _e214;
    }
    float _e224 = wb_h(pid, uint(floor((u_31 / 9.0))), ((v_14 > 0.0) ? 22u : 21u));
    if ((_e134 < 0.03)) {
        uint _e229 = wb_blk(WB_M_SCULK, WB_B_SCULK);
        return _e229;
    }
    uint _e231 = wb_plate_stone(_e224, _e134);
    uint _e232 = wb_blk(WB_M_PETAL, _e231);
    return _e232;
}

uint wb_tooth_occ(vec3 c_18) {
    float x0_1 = 0.5;
    float r0_3 = 26.0;
    float nt = 24.0;
    float len_1 = 11.0;
    float beta = 0.75;
    float dth = 0.0;
    bool local_133 = false;
    bool local_134 = false;
    int m_29 = wb_c.id;
    if ((m_29 == 1)) {
        x0_1 = -6.0;
        r0_3 = 22.5;
        nt = 20.0;
        len_1 = 9.0;
        beta = 0.45;
    } else {
        if ((m_29 == 2)) {
            x0_1 = -11.5;
            r0_3 = 19.0;
            nt = 16.0;
            len_1 = 8.0;
            beta = 0.25;
        }
    }
    float rho_2 = length(c_18.yz);
    float th_6 = atan(c_18.z, c_18.y);
    float _e34 = nt;
    float sect = (TAU / _e34);
    float jf_1 = roundEven(((th_6 / sect) + (0.5 * float((m_29 & 1)))));
    float thj = ((jf_1 - (0.5 * float((m_29 & 1)))) * sect);
    dth = (th_6 - thj);
    float _e53 = dth;
    float _e55 = dth;
    dth = (_e53 - (TAU * roundEven((_e55 / TAU))));
    float _e62 = x0_1;
    float _e64 = r0_3;
    vec2 q_34 = vec2((c_18.x - _e62), (rho_2 - _e64));
    float _e68 = beta;
    float _e72 = beta;
    float a_29 = ((q_34.x * sin(_e68)) - (q_34.y * cos(_e72)));
    float _e77 = beta;
    float _e81 = beta;
    float p_42 = ((q_34.x * cos(_e77)) + (q_34.y * sin(_e81)));
    float _e85 = dth;
    float tq_2 = (rho_2 * _e85);
    uint tid = (uint((int(jf_1) + 64)) + (uint(m_29) * 128u));
    float _e95 = len_1;
    float _e98 = wb_h(tid, 3u, 7u);
    float ln = (_e95 * (0.8 + (0.35 * _e98)));
    if (!((a_29 < -1.5))) {
        local_133 = (a_29 > ln);
    } else {
        local_133 = true;
    }
    bool _e111 = local_133;
    if (_e111) {
        return 0u;
    }
    float hs_1 = ((1.75 * (1.0 - (a_29 / ln))) + 0.3);
    if (!((abs(p_42) > hs_1))) {
        local_134 = (abs(tq_2) > hs_1);
    } else {
        local_134 = true;
    }
    bool _e128 = local_134;
    if (_e128) {
        return 0u;
    }
    float f_26 = (a_29 / ln);
    if ((f_26 < 0.22)) {
        uint _e135 = wb_blk(WB_M_TOOTH, WB_B_DRIP);
        return _e135;
    }
    uint _e142 = wb_blk(WB_M_TOOTH, ((f_26 > 0.68) ? WB_B_CALCITE : WB_B_BONE));
    return _e142;
}

uint wb_occ(vec3 c_19) {
    vec3 q_8 = vec3(0.0);
    bool collar = false;
    q_8 = c_19;
    uint _e6 = wb_c.kind;
    if ((_e6 == 2u)) {
        uint _e9 = wb_petal_occ(c_19);
        return _e9;
    }
    uint _e12 = wb_c.kind;
    if ((_e12 == 3u)) {
        uint _e15 = wb_tooth_occ(c_19);
        return _e15;
    }
    uint _e18 = wb_c.kind;
    if ((_e18 == 1u)) {
        uint _e21 = wb_head_occ(c_19);
        if ((_e21 != 4294967295u)) {
            return _e21;
        }
        collar = true;
        q_8 = vec3((c_19.x + 8.5), c_19.y, c_19.z);
    }
    vec4 sa_3 = wb_c.a;
    int sid = wb_c.id;
    vec2 sk_3 = wb_c.k;
    bool _e40 = collar;
    if (_e40) {
        wb_c.a = vec4(48.5, 1.07, 0.0, 0.2);
        wb_c.id = 3000;
        wb_c.k = vec2(0.0);
    }
    vec3 _e55 = q_8;
    uint _e56 = wb_ring_occ(_e55);
    bool _e57 = collar;
    if (_e57) {
        wb_c.a = sa_3;
        wb_c.id = sid;
        wb_c.k = sk_3;
    }
    return _e56;
}

WbV wb_dda(vec3 o_1, vec3 d_6, float t0in, float t1in, int maxn, bool ring) {
    WbV out_1 = WbV(1000000000.0, vec3(0.0), vec3(0.0), 0u);
    vec3 nrm = vec3(0.0);
    bool local_135 = false;
    int ax_2 = 0;
    bool local_136 = false;
    vec3 cell = vec3(0.0);
    vec3 tside = vec3(0.0);
    float t_17 = 0.0;
    bool local_137 = false;
    bool leaving = false;
    int i_43 = 0;
    bool local_138 = false;
    bool local_139 = false;
    bool local_140 = false;
    uint v_7 = 0u;
    bool local_141 = false;
    bool local_142 = false;
    bool local_143 = false;
    vec3 dd_5 = mix(d_6, vec3(1e-7), lessThan(abs(d_6), vec3(1e-7)));
    vec3 inv_2 = (vec3(1.0) / dd_5);
    vec3 _e18 = wb_c.lo;
    vec3 ta_5 = ((_e18 - o_1) * inv_2);
    vec3 _e23 = wb_c.hi;
    vec3 tb_5 = ((_e23 - o_1) * inv_2);
    vec3 tn_1 = min(ta_5, tb_5);
    vec3 tf_3 = max(ta_5, tb_5);
    float tb0_ = max(max(tn_1.x, tn_1.y), tn_1.z);
    float t0_5 = max(tb0_, t0in);
    float t1_2 = min(min(min(tf_3.x, tf_3.y), tf_3.z), t1in);
    if ((t0_5 >= t1_2)) {
        WbV _e49 = out_1;
        return _e49;
    }
    vec3 st_2 = sign(dd_5);
    vec3 ad_2 = abs(dd_5);
    if ((ad_2.x >= ad_2.y)) {
        local_135 = (ad_2.x >= ad_2.z);
    } else {
        local_135 = false;
    }
    bool _e70 = local_135;
    ax_2 = (_e70 ? 0 : ((ad_2.y >= ad_2.z) ? 1 : 2));
    if ((tb0_ >= t0in)) {
        if ((tn_1.x >= tn_1.y)) {
            local_136 = (tn_1.x >= tn_1.z);
        } else {
            local_136 = false;
        }
        bool _e90 = local_136;
        ax_2 = (_e90 ? 0 : ((tn_1.y >= tn_1.z) ? 1 : 2));
    }
    int _e93 = ax_2;
    if ((_e93 == 0)) {
        nrm.x = -(st_2.x);
    } else {
        int _e99 = ax_2;
        if ((_e99 == 1)) {
            nrm.y = -(st_2.y);
        } else {
            nrm.z = -(st_2.z);
        }
    }
    vec3 p0_3 = (o_1 + (d_6 * (t0_5 + 0.001)));
    vec3 _e115 = wb_c.lo;
    vec3 _e118 = wb_c.hi;
    cell = clamp(floor(p0_3), _e115, (_e118 - vec3(1.0)));
    vec3 tdel = abs(inv_2);
    vec3 _e125 = cell;
    tside = (((_e125 + max(st_2, vec3(0.0))) - o_1) * inv_2);
    t_17 = t0_5;
    if ((tb0_ < (t0in + 0.0001))) {
        local_137 = (t0in < 0.5);
    } else {
        local_137 = false;
    }
    bool _e142 = local_137;
    leaving = _e142;
    bool loop_init_22 = true;
    while(true) {
        if (!loop_init_22) {
            int _e299 = i_43;
            i_43 = (_e299 + 1);
        }
        loop_init_22 = false;
        int _e146 = i_43;
        int _e148 = wb_z;
        if ((_e146 < (maxn + _e148))) {
        } else {
            break;
        }
        {
            bool _e152 = wb_shadow;
            if (_e152) {
                uint _e157 = wb_c.kind;
                local_138 = (_e157 == 0u);
            } else {
                local_138 = false;
            }
            bool _e161 = local_138;
            if (_e161) {
                vec3 _e164 = cell;
                vec3 _e169 = cell;
                local_139 = (dot((_e164.yz + vec2(0.5)), (_e169.yz + vec2(0.5))) > 1369.0);
            } else {
                local_139 = false;
            }
            bool _e178 = local_139;
            if (_e178) {
                vec3 _e181 = cell;
                local_140 = (dot((_e181.yz + vec2(0.5)), dd_5.yz) > 0.0);
            } else {
                local_140 = false;
            }
            bool _e191 = local_140;
            if (_e191) {
                break;
            }
            v_7 = 0u;
            if (ring) {
                vec3 _e194 = cell;
                uint _e198 = wb_ring_occ((_e194 + vec3(0.5)));
                v_7 = _e198;
            } else {
                vec3 _e199 = cell;
                uint _e203 = wb_occ((_e199 + vec3(0.5)));
                v_7 = _e203;
            }
            uint _e204 = v_7;
            if ((_e204 != 0u)) {
                bool _e209 = leaving;
                local_141 = !(_e209);
            } else {
                local_141 = false;
            }
            bool _e212 = local_141;
            if (_e212) {
                float _e213 = t_17;
                vec3 _e214 = nrm;
                vec3 _e215 = cell;
                uint _e216 = v_7;
                out_1 = WbV(_e213, _e214, _e215, _e216);
                WbV _e218 = out_1;
                return _e218;
            }
            bool _e219 = leaving;
            if (_e219) {
                uint _e222 = v_7;
                local_142 = (_e222 != 0u);
            } else {
                local_142 = false;
            }
            bool _e226 = local_142;
            leaving = _e226;
            float _e228 = tside.x;
            float _e230 = tside.y;
            if ((_e228 < _e230)) {
                float _e235 = tside.x;
                float _e237 = tside.z;
                local_143 = (_e235 < _e237);
            } else {
                local_143 = false;
            }
            bool _e240 = local_143;
            if (_e240) {
                float _e242 = tside.x;
                t_17 = _e242;
                float _e245 = cell.x;
                cell.x = (_e245 + st_2.x);
                float _e250 = tside.x;
                tside.x = (_e250 + tdel.x);
                nrm = vec3(-(st_2.x), 0.0, 0.0);
            } else {
                float _e259 = tside.y;
                float _e261 = tside.z;
                if ((_e259 < _e261)) {
                    float _e264 = tside.y;
                    t_17 = _e264;
                    float _e267 = cell.y;
                    cell.y = (_e267 + st_2.y);
                    float _e272 = tside.y;
                    tside.y = (_e272 + tdel.y);
                    nrm = vec3(0.0, -(st_2.y), 0.0);
                } else {
                    float _e281 = tside.z;
                    t_17 = _e281;
                    float _e284 = cell.z;
                    cell.z = (_e284 + st_2.z);
                    float _e289 = tside.z;
                    tside.z = (_e289 + tdel.z);
                    nrm = vec3(0.0, 0.0, -(st_2.z));
                }
            }
            float _e297 = t_17;
            if ((_e297 > t1_2)) {
                break;
            }
        }
    }
    WbV _e302 = out_1;
    return _e302;
}

void wb_trace(vec3 ro, vec3 rd_7, float t0_, float t1_, int maxn_1, bool ring_1) {
    bool local_144 = false;
    vec3 _e8 = wb_c.o;
    vec3 q_35 = (ro - _e8);
    vec3 _e12 = wb_c.x;
    vec3 _e16 = wb_c.y;
    vec3 _e20 = wb_c.z;
    vec3 o_7 = vec3(dot(q_35, _e12), dot(q_35, _e16), dot(q_35, _e20));
    vec3 _e25 = wb_c.x;
    vec3 _e29 = wb_c.y;
    vec3 _e33 = wb_c.z;
    vec3 d_30 = vec3(dot(rd_7, _e25), dot(rd_7, _e29), dot(rd_7, _e33));
    float _e37 = wb_bt;
    WbV _e39 = wb_dda(o_7, d_30, t0_, min(t1_, _e37), maxn_1, ring_1);
    if ((_e39.v != 0u)) {
        float _e47 = wb_bt;
        local_144 = (_e39.t < _e47);
    } else {
        local_144 = false;
    }
    bool _e50 = local_144;
    if (_e50) {
        wb_bt = _e39.t;
        wb_bv = _e39;
        WbCtx _e56 = wb_c;
        wb_bc = _e56;
        return;
    } else {
        return;
    }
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
    float a2_2 = (((d_7.y * d_7.y) + (d_7.z * d_7.z)) - (((B * B) * d_7.x) * d_7.x));
    float b2_2 = (((o_2.y * d_7.y) + (o_2.z * d_7.z)) - ((B * d_7.x) * r0_4));
    float c2_ = (((o_2.y * o_2.y) + (o_2.z * o_2.z)) - (r0_4 * r0_4));
    float disc = ((b2_2 * b2_2) - (a2_2 * c2_));
    if (!((disc < 0.0))) {
        local_145 = (abs(a2_2) < 1e-9);
    } else {
        local_145 = true;
    }
    bool _e55 = local_145;
    if (_e55) {
        return 1000000000.0;
    }
    float sq = sqrt(disc);
    float ta_6 = ((-(b2_2) - sq) / a2_2);
    float tb_6 = ((-(b2_2) + sq) / a2_2);
    bool loop_init_23 = true;
    while(true) {
        if (!loop_init_23) {
            int _e107 = k_16;
            k_16 = (_e107 + 1);
        }
        loop_init_23 = false;
        int _e68 = k_16;
        int _e70 = wb_z;
        if ((_e68 < (2 + _e70))) {
        } else {
            break;
        }
        {
            int _e74 = k_16;
            float tt = ((_e74 == 0) ? ta_6 : tb_6);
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

void wb_ring_coarse(vec3 ro_1, vec3 rd_8) {
    vec3 nl_2 = vec3(0.0);
    uint v_8 = 0u;
    bool local_150 = false;
    vec3 _e4 = wb_c.o;
    vec3 q_36 = (ro_1 - _e4);
    vec3 _e8 = wb_c.x;
    vec3 _e12 = wb_c.y;
    vec3 _e16 = wb_c.z;
    vec3 o_8 = vec3(dot(q_36, _e8), dot(q_36, _e12), dot(q_36, _e16));
    vec3 _e21 = wb_c.x;
    vec3 _e25 = wb_c.y;
    vec3 _e29 = wb_c.z;
    vec3 d_31 = vec3(dot(rd_8, _e21), dot(rd_8, _e25), dot(rd_8, _e29));
    float tau_5 = wb_c.a.y;
    float A_1 = ((30.8 + (0.23589744 * 8.5)) * tau_5);
    float B_1 = (-(0.23589744) * tau_5);
    float _e47 = wb_c.hi.x;
    float xm = max(_e47, (8.5 + 5.0));
    float _e61 = wb_cone(o_8, d_31, A_1, B_1, ((-(8.5) - 3.0) - ((xm - 8.5) - 5.0)), (xm - 5.5), 0.0);
    float _e67 = wb_cone(o_8, d_31, (WB_RC * tau_5), 0.0, -(xm), xm, 0.0);
    float t_71 = min(_e61, _e67);
    float _e70 = wb_bt;
    if ((t_71 >= _e70)) {
        return;
    }
    vec3 pl = (o_8 + (d_31 * t_71));
    float rho_3 = max(length(pl.yz), 0.001);
    nl_2 = vec3(0.0, (pl.y / rho_3), (pl.z / rho_3));
    if ((_e61 <= _e67)) {
        nl_2 = normalize(vec3(-(B_1), (pl.y / rho_3), (pl.z / rho_3)));
    }
    float _e96 = wb_atan2_(pl.z, pl.y);
    float _e100 = wb_c.a.w;
    float thp_1 = ((_e96 + _e100) + 25.132742);
    int _e106 = wb_c.id;
    uint kh_1 = uint((_e106 + 4096));
    uint jp = (uint(floor((thp_1 / 0.5235988))) % 12u);
    float _e117 = wb_h(kh_1, jp, 2u);
    uint _e119 = wb_plate_stone(_e117, 0.5);
    uint _e120 = wb_blk(WB_M_PLATE, _e119);
    v_8 = _e120;
    if ((_e67 < _e61)) {
        uint _e125 = wb_blk(WB_M_JOINT, WB_B_DEEPSLATE);
        v_8 = _e125;
    }
    float ua = (((abs((fract((thp_1 / 0.5235988)) - 0.5)) * 0.5235988) * rho_3) / tau_5);
    if ((_e61 <= _e67)) {
        local_150 = (ua > ((((0.5 * 0.5235988) * rho_3) / tau_5) - 1.6));
    } else {
        local_150 = false;
    }
    bool _e145 = local_150;
    if (_e145) {
        uint _e148 = wb_blk(WB_M_SCULK, WB_B_SCULK);
        v_8 = _e148;
    }
    uint _e149 = v_8;
    if ((_e149 == 0u)) {
        uint _e154 = wb_blk(WB_M_PLATE, WB_B_TILES);
        v_8 = _e154;
    }
    wb_bt = t_71;
    vec3 _e157 = nl_2;
    uint _e159 = v_8;
    wb_bv = WbV(t_71, _e157, floor(pl), _e159);
    WbCtx _e163 = wb_c;
    wb_bc = _e163;
    wb_bc.kind = 4u;
    return;
}

vec4 wb_ring_prep(vec3 ro_2, vec3 rd_9, int k_17) {
    bool local_151 = false;
    float tin = 0.0;
    bool local_152 = false;
    bool local_153 = false;
    float _e3 = wb_ring_b(k_17);
    if ((((_e3 - 8.5) - 6.0) > WE_LEN)) {
        return vec4(0.0);
    }
    float _e13 = wb_sh;
    WbFr _e15 = wb_frame((_e13 - _e3));
    float _e16 = wb_taper(_e3);
    float _e17 = wb_strip(_e3);
    float _e18 = wb_strip(_e3);
    float strip_1 = ((_e18 > 0.05) ? _e17 : 0.0);
    vec2 kl = vec2(dot(_e15.k, _e15.y), dot(_e15.k, _e15.z));
    float rb = ((36.6 * _e16) + ((strip_1 > 0.0) ? 9.0 : 0.0));
    float fm = clamp((1.0 + (length(kl) * rb)), 1.0, 1.9);
    float xm_1 = (15.5 * fm);
    float _e61 = wb_h(uint((k_17 + 4096)), 0u, 6u);
    float toff = (((((k_17 & 1) == 1) ? 0.5 : 0.0) * 0.5235988) + (((_e61 - 0.5) * 0.35) * 0.5235988));
    float up_4 = ((strip_1 > 0.0) ? 5.0 : 0.0);
    vec3 _e77 = we_o;
    wb_c = WbCtx(0u, k_17, (_e77 + _e15.p), _e15.x, _e15.y, _e15.z, kl, vec4(_e3, _e16, strip_1, toff), vec3(-(xm_1), -(rb), -(rb)), vec3(xm_1, (rb + up_4), rb));
    if ((strip_1 <= 0.0)) {
        vec3 _e97 = wb_c.o;
        float _e106 = wb_h(uint((k_17 + 4096)), 0u, 9u);
        local_151 = ((length(_e97) - rb) > (WB_LOD + (60.0 * (_e106 - 0.5))));
    } else {
        local_151 = false;
    }
    bool _e114 = local_151;
    if (_e114) {
        wb_ring_coarse(ro_2, rd_9);
        return vec4(0.0);
    }
    vec3 _e119 = wb_c.o;
    vec3 q_37 = (ro_2 - _e119);
    vec2 oy = vec2(dot(q_37, _e15.y), dot(q_37, _e15.z));
    vec2 dy_1 = vec2(dot(rd_9, _e15.y), dot(rd_9, _e15.z));
    float rc_2 = (rb + up_4);
    float a_30 = dot(dy_1, dy_1);
    float b_38 = dot(oy, dy_1);
    float cc_1 = (dot(oy, oy) - (rc_2 * rc_2));
    float disc_1 = ((b_38 * b_38) - (a_30 * cc_1));
    float ri_1 = (15.4 * _e16);
    float ci = (dot(oy, oy) - (ri_1 * ri_1));
    if ((ci < 0.0)) {
        if ((a_30 < 1e-8)) {
            return vec4(0.0);
        }
        tin = max((((-(b_38) + sqrt(((b_38 * b_38) - (a_30 * ci)))) / a_30) - 0.5), 0.0);
    }
    if (!((disc_1 < 0.0))) {
        local_152 = (a_30 < 1e-8);
    } else {
        local_152 = true;
    }
    bool _e172 = local_152;
    if (_e172) {
        if ((cc_1 > 0.0)) {
            return vec4(0.0);
        }
        float _e177 = tin;
        return vec4(1.0, _e177, 1000000000.0, 80.0);
    }
    float sq_1 = sqrt(disc_1);
    float t0_6 = ((-(b_38) - sq_1) / a_30);
    float t1_3 = ((-(b_38) + sq_1) / a_30);
    if (!((t1_3 < 0.0))) {
        float _e195 = wb_bt;
        local_153 = (t0_6 > _e195);
    } else {
        local_153 = true;
    }
    bool _e198 = local_153;
    if (_e198) {
        return vec4(0.0);
    }
    float _e203 = tin;
    return vec4(1.0, max(max(t0_6, 0.0), _e203), t1_3, 44.0);
}

vec2 wb_cyl(vec3 o_3, vec3 rd_10, vec3 a_14, float r_6) {
    vec3 oy_1 = (o_3 - (a_14 * dot(o_3, a_14)));
    vec3 dy_2 = (rd_10 - (a_14 * dot(rd_10, a_14)));
    float qa_1 = dot(dy_2, dy_2);
    float qb = dot(oy_1, dy_2);
    float qc = (dot(oy_1, oy_1) - (r_6 * r_6));
    float disc_2 = ((qb * qb) - (qa_1 * qc));
    if ((qa_1 < 1e-8)) {
        return ((qc < 0.0) ? vec2(0.0, 1000000000.0) : vec2(1.0, 0.0));
    }
    if ((disc_2 < 0.0)) {
        return vec2(1.0, 0.0);
    }
    float sq_2 = sqrt(disc_2);
    return vec2(max(((-(qb) - sq_2) / qa_1), 0.0), ((-(qb) + sq_2) / qa_1));
}

vec4 wb_head_prep(vec3 ro_3, vec3 rd_11, int q_9) {
    bool local_154 = false;
    bool local_155 = false;
    if ((q_9 == 0)) {
        vec3 _e8 = wb_ho;
        vec3 _e10 = wb_hx;
        vec3 _e12 = wb_hy;
        vec3 _e14 = wb_hz;
        wb_c = WbCtx(1u, 0, _e8, _e10, _e12, _e14, vec2(0.0), vec4(0.0), vec3(-19.0, -40.0, -40.0), vec3(3.0, 40.0, 40.0));
        vec3 _e30 = wb_ho;
        vec3 _e33 = wb_hx;
        vec2 _e35 = wb_cyl((ro_3 - _e30), rd_11, _e33, 39.5);
        return vec4(((_e35.x < _e35.y) ? 1.0 : 0.0), _e35.x, _e35.y, 80.0);
    }
    if ((q_9 <= 6)) {
        int j_10 = (q_9 - 1);
        float th_7 = (float(j_10) * 1.0471976);
        vec3 _e54 = wb_hy;
        vec3 _e58 = wb_hz;
        vec3 rh = ((_e54 * cos(th_7)) + (_e58 * sin(th_7)));
        float phi_3 = wb_phi[j_10];
        vec3 _e66 = wb_hx;
        vec3 U = ((_e66 * cos(phi_3)) + (rh * sin(phi_3)));
        vec3 _e73 = wb_hx;
        vec3 W = ((-(_e73) * sin(phi_3)) + (rh * cos(phi_3)));
        vec3 _e81 = wb_ho;
        vec3 pc_4 = (((_e81 + (rh * WB_PET_R)) + (U * 23.0)) - ro_3);
        float pb_2 = dot(pc_4, rd_11);
        float pd = (dot(pc_4, pc_4) - (pb_2 * pb_2));
        if (!((pd > 1156.0))) {
            local_154 = ((pb_2 + 34.0) < 0.0);
        } else {
            local_154 = true;
        }
        bool _e103 = local_154;
        if (!(_e103)) {
            float _e110 = wb_bt;
            local_155 = ((pb_2 - 34.0) > _e110);
        } else {
            local_155 = true;
        }
        bool _e113 = local_155;
        if (_e113) {
            return vec4(0.0);
        }
        vec3 _e119 = wb_ho;
        wb_c = WbCtx(2u, j_10, (_e119 + (rh * WB_PET_R)), U, W, cross(U, W), vec2(0.0), vec4(phi_3, 0.0, 0.0, 0.0), vec3(-1.0, -14.0, -20.5), vec3(47.0, 11.0, 20.5));
        return vec4(1.0, 0.0, 1000000000.0, 72.0);
    }
    float _e145 = wb_open;
    float _e147 = wb_gape;
    if ((max(_e145, _e147) <= 0.01)) {
        return vec4(0.0);
    }
    int m_30 = (q_9 - 7);
    float ps = wb_psi[m_30];
    float x0_4 = ((m_30 == 2) ? -11.5 : ((m_30 == 1) ? -6.0 : 0.5));
    float r0_5 = ((m_30 == 2) ? 19.0 : ((m_30 == 1) ? 22.5 : 26.0));
    vec3 _e179 = wb_ho;
    vec3 _e181 = wb_hx;
    vec3 _e183 = wb_hy;
    vec3 _e187 = wb_hz;
    vec3 _e192 = wb_hy;
    vec3 _e197 = wb_hz;
    wb_c = WbCtx(3u, m_30, _e179, _e181, ((_e183 * cos(ps)) + (_e187 * sin(ps))), ((-(_e192) * sin(ps)) + (_e197 * cos(ps))), vec2(0.0), vec4(0.0), vec3((x0_4 - 3.0), (-(r0_5) - 3.0), (-(r0_5) - 3.0)), vec3((x0_4 + 12.0), (r0_5 + 3.0), (r0_5 + 3.0)));
    return vec4(1.0, 0.0, 1000000000.0, 72.0);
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
        float t_72 = ((-(qb_1) - sqrt(h_23)) / qa_2);
        y_2 = (baoa + (t_72 * bard));
        float _e40 = y_2;
        if ((_e40 > 0.0)) {
            float _e45 = y_2;
            local_156 = (_e45 < baba);
        } else {
            local_156 = false;
        }
        bool _e48 = local_156;
        if (_e48) {
            return t_72;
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
    float u_32 = clamp((dot((ro_5 - a_16), ba_1) / max(dot(ba_1, ba_1), 1e-6)), 0.0, 1.0);
    if ((length(((ro_5 - a_16) - (ba_1 * u_32))) < r_8)) {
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
    vec3 pb_3 = ((q_10 == 18u) ? _e75 : (_e70 + _e71.p));
    float _e79 = sa;
    return WbPc(pa_6, pb_3, _e79, sb_2);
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

void wb_add(float e_1, float sa_1, float sb, float se, vec3 pa, vec3 pb) {
    bool local_158 = false;
    int k_18 = 0;
    bool local_159 = false;
    float _e7 = wb_sh;
    float lo_8 = ((_e7 - WE_LEN) - 12.0);
    float _e13 = wb_sh;
    float hi_8 = ((_e13 - WB_HEAD) + 14.0);
    float a_31 = max(sa_1, lo_8);
    float b_39 = min(sb, hi_8);
    if ((b_39 <= a_31)) {
        return;
    }
    uint _e22 = wb_ncand;
    if ((_e22 == 6u)) {
        float _e30 = wb_cand[5].x;
        local_158 = (e_1 >= _e30);
    } else {
        local_158 = false;
    }
    bool _e33 = local_158;
    if (_e33) {
        return;
    }
    uint _e35 = wb_ncand;
    k_18 = int(min(_e35, 5u));
    while(true) {
        int _e40 = k_18;
        if ((_e40 > 0)) {
            int _e46 = k_18;
            float _e51 = wb_cand[(_e46 - 1)].x;
            local_159 = (_e51 > e_1);
        } else {
            local_159 = false;
        }
        bool _e54 = local_159;
        if (_e54) {
        } else {
            break;
        }
        {
            int _e56 = k_18;
            int _e59 = k_18;
            vec4 _e63 = wb_cand[(_e59 - 1)];
            wb_cand[_e56] = _e63;
            int _e65 = k_18;
            int _e68 = k_18;
            vec4 _e72 = wb_cpa[(_e68 - 1)];
            wb_cpa[_e65] = _e72;
            int _e74 = k_18;
            int _e77 = k_18;
            vec4 _e81 = wb_cpb[(_e77 - 1)];
            wb_cpb[_e74] = _e81;
            int _e82 = k_18;
            k_18 = (_e82 - 1);
        }
    }
    int _e86 = k_18;
    wb_cand[_e86] = vec4(e_1, a_31, b_39, clamp(se, a_31, b_39));
    int _e91 = k_18;
    wb_cpa[_e91] = vec4(pa, sa_1);
    int _e95 = k_18;
    wb_cpb[_e95] = vec4(pb, sb);
    uint _e100 = wb_ncand;
    wb_ncand = min((_e100 + 1u), 6u);
    return;
}

bool wb_arch_box(vec3 ro_8, vec3 rd_16, uint i_46, float m_2, float tmax_1) {
    vec3 _e6 = we_o;
    vec3 _e7 = we_arch_from(i_46);
    vec3 f_27 = (_e6 + _e7);
    vec3 _e9 = we_arch_to(i_46);
    vec3 _e10 = we_arch_from(i_46);
    vec3 to_2 = (_e9 - _e10);
    float w_17 = max(length(to_2.xz), 0.0001);
    vec3 d3_ = vec3((to_2.x / w_17), 0.0, (to_2.z / w_17));
    vec3 z_5 = wb_pl[i_46];
    vec3 q_38 = (ro_8 - f_27);
    vec3 o_9 = vec3(dot(q_38, d3_), q_38.y, dot(q_38, z_5));
    vec3 dv_4 = vec3(dot(rd_16, d3_), rd_16.y, dot(rd_16, z_5));
    vec3 lo_9 = vec3(-(m_2), (min(0.0, to_2.y) - 100.0), -(m_2));
    float _e46 = we_arch_apex(i_46);
    vec3 hi_9 = vec3((w_17 + m_2), ((max(0.0, to_2.y) + _e46) + m_2), m_2);
    vec3 dd_6 = mix(dv_4, vec3(1e-7), lessThan(abs(dv_4), vec3(1e-7)));
    vec3 ta_7 = ((lo_9 - o_9) / dd_6);
    vec3 tb_7 = ((hi_9 - o_9) / dd_6);
    vec3 tn_2 = min(ta_7, tb_7);
    vec3 tf_4 = max(ta_7, tb_7);
    float t0_7 = max(max(tn_2.x, tn_2.y), max(tn_2.z, 0.0));
    float t1_4 = min(min(min(tf_4.x, tf_4.y), tf_4.z), tmax_1);
    vec3 mx = vec3((m_2 - min(m_2, 52.0)), 0.0, (m_2 - min(m_2, 52.0)));
    vec3 ta2_ = (((lo_9 + mx) - o_9) / dd_6);
    vec3 tb2_ = (((hi_9 - mx) - o_9) / dd_6);
    float u0_1 = max(max(min(ta2_, tb2_).x, min(ta2_, tb2_).y), max(min(ta2_, tb2_).z, 0.0));
    float u1_ = min(min(min(max(ta2_, tb2_).x, max(ta2_, tb2_).y), max(ta2_, tb2_).z), tmax_1);
    wb_span = vec2(1.0, 0.0);
    if ((u0_1 < u1_)) {
        float a0_ = (o_9.x + (dv_4.x * u0_1));
        float a1_2 = (o_9.x + (dv_4.x * u1_));
        wb_span = vec2((min(a0_, a1_2) - min(m_2, 52.0)), (max(a0_, a1_2) + min(m_2, 52.0)));
    }
    return (t0_7 < t1_4);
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
    float ax_10 = wb_ad[i_47].z;
    float _e39 = we_aw(i_47, (WE_R_TH + j_5));
    float a0_1 = (ax_10 * (1.0 - cos(_e39)));
    float _e48 = we_aw(i_47, ((WE_R_TH + j_5) + 1u));
    float a1_3 = (ax_10 * (1.0 - cos(_e48)));
    float _e56 = wb_span.x;
    if ((max(a0_1, a1_3) >= _e56)) {
        float _e63 = wb_span.y;
        local_161 = (min(a0_1, a1_3) <= _e63);
    } else {
        local_161 = false;
    }
    bool _e66 = local_161;
    return _e66;
}

void wb_gather(vec3 ro_9, vec3 rd_17, float tmax_2) {
    bool local_162 = false;
    bool local_163 = false;
    uint i_48 = 0u;
    bool local_164 = false;
    bool local_165 = false;
    vec3 pa_1 = vec3(0.0);
    uint have = 0u;
    uint q_11 = 0u;
    bool local_166 = false;
    bool local_167 = false;
    uint end_1 = 0u;
    bool local_168 = false;
    bool local_169 = false;
    uint q_12 = 0u;
    bool local_170 = false;
    bool local_171 = false;
    wb_ncand = 0u;
    bool _e6 = wb_headonly;
    if (!(_e6)) {
        bool _e11 = wb_headfwd;
        if (_e11) {
            vec3 _e15 = wb_hx;
            local_163 = (dot(rd_17, _e15) > 0.0);
        } else {
            local_163 = false;
        }
        bool _e20 = local_163;
        local_162 = _e20;
    } else {
        local_162 = true;
    }
    bool _e22 = local_162;
    if (_e22) {
        return;
    }
    float _e27 = wb_alpha;
    float m_31 = ((45.5 + 6.0) + ((_e27 > 0.0001) ? 130.0 : 0.0));
    float _e35 = wb_sh;
    float lo_10 = ((_e35 - WE_LEN) - 12.0);
    float _e41 = wb_sh;
    float hi_10 = ((_e41 - WB_HEAD) + 14.0);
    bool loop_init_24 = true;
    while(true) {
        if (!loop_init_24) {
            uint _e273 = i_48;
            i_48 = (_e273 + 1u);
        }
        loop_init_24 = false;
        uint _e48 = i_48;
        uint _e50 = wb_n;
        if ((_e48 < _e50)) {
        } else {
            break;
        }
        {
            uint _e53 = i_48;
            float _e55 = wb_s1_[_e53];
            if (!(((_e55 + 120.0) < lo_10))) {
                uint _e63 = i_48;
                float _e65 = wb_s0_[_e63];
                local_164 = ((_e65 - 120.0) > hi_10);
            } else {
                local_164 = true;
            }
            bool _e70 = local_164;
            if (!(_e70)) {
                uint _e74 = i_48;
                bool _e75 = wb_arch_box(ro_9, rd_17, _e74, m_31, tmax_2);
                local_165 = !(_e75);
            } else {
                local_165 = true;
            }
            bool _e78 = local_165;
            if (_e78) {
                continue;
            }
            uint _e80 = i_48;
            float _e82 = wb_s1_[_e80];
            uint _e84 = i_48;
            float _e86 = wb_s0_[_e84];
            float h_26 = ((_e82 - _e86) / 16.0);
            pa_1 = vec3(0.0);
            have = 99u;
            q_11 = 0u;
            bool loop_init_25 = true;
            while(true) {
                if (!loop_init_25) {
                    uint _e165 = q_11;
                    q_11 = (_e165 + 1u);
                }
                loop_init_25 = false;
                uint _e97 = q_11;
                uint _e100 = wb_zu;
                if ((_e97 < (16u + _e100))) {
                } else {
                    break;
                }
                {
                    uint _e103 = i_48;
                    uint _e104 = q_11;
                    bool _e105 = wb_chord_in(_e103, _e104);
                    if (!(_e105)) {
                        continue;
                    }
                    uint _e107 = have;
                    uint _e108 = q_11;
                    if ((_e107 != _e108)) {
                        uint _e110 = i_48;
                        uint _e111 = q_11;
                        vec3 _e112 = wb_cpt(_e110, _e111);
                        pa_1 = _e112;
                    }
                    uint _e113 = i_48;
                    uint _e114 = q_11;
                    vec3 _e117 = wb_cpt(_e113, (_e114 + 1u));
                    uint _e118 = q_11;
                    have = (_e118 + 1u);
                    uint _e122 = i_48;
                    float _e124 = wb_s0_[_e122];
                    uint _e125 = q_11;
                    float sa_4 = (_e124 + (h_26 * float(_e125)));
                    if (((sa_4 + h_26) >= lo_10)) {
                        local_166 = (sa_4 <= hi_10);
                    } else {
                        local_166 = false;
                    }
                    bool _e135 = local_166;
                    if (_e135) {
                        vec3 _e136 = pa_1;
                        float _e137 = wb_cap(ro_9, rd_17, _e136, _e117, 45.5);
                        if ((_e137 >= 0.0)) {
                            local_167 = (_e137 < tmax_2);
                        } else {
                            local_167 = false;
                        }
                        bool _e144 = local_167;
                        if (_e144) {
                            vec3 _e145 = pa_1;
                            vec3 ba_3 = (_e117 - _e145);
                            vec3 _e151 = pa_1;
                            float u_33 = clamp((dot(((ro_9 + (rd_17 * (_e137 + 8.0))) - _e151), ba_3) / max(dot(ba_3, ba_3), 1e-6)), 0.0, 1.0);
                            vec3 _e164 = pa_1;
                            wb_add(_e137, sa_4, (sa_4 + h_26), (sa_4 + (h_26 * u_33)), _e164, _e117);
                        }
                    }
                    pa_1 = _e117;
                }
            }
            end_1 = 0u;
            bool loop_init_26 = true;
            while(true) {
                if (!loop_init_26) {
                    uint _e270 = end_1;
                    end_1 = (_e270 + 1u);
                }
                loop_init_26 = false;
                uint _e170 = end_1;
                uint _e173 = wb_zu;
                if ((_e170 < (2u + _e173))) {
                } else {
                    break;
                }
                {
                    uint _e177 = i_48;
                    float _e179 = wb_s0_[_e177];
                    uint _e183 = i_48;
                    float _e185 = wb_s1_[_e183];
                    uint _e186 = end_1;
                    float s_end = ((_e186 == 1u) ? _e185 : (_e179 - 120.0));
                    if (!(((s_end + 120.0) < lo_10))) {
                        local_168 = (s_end > hi_10);
                    } else {
                        local_168 = true;
                    }
                    bool _e198 = local_168;
                    if (!(_e198)) {
                        uint _e202 = i_48;
                        uint _e203 = end_1;
                        bool _e204 = wb_near_hole(ro_9, rd_17, _e202, _e203, tmax_2);
                        local_169 = !(_e204);
                    } else {
                        local_169 = true;
                    }
                    bool _e207 = local_169;
                    if (_e207) {
                        continue;
                    }
                    uint _e210 = end_1;
                    q_12 = (16u + (3u * _e210));
                    bool loop_init_27 = true;
                    while(true) {
                        if (!loop_init_27) {
                            uint _e267 = q_12;
                            q_12 = (_e267 + 1u);
                        }
                        loop_init_27 = false;
                        uint _e214 = q_12;
                        uint _e217 = end_1;
                        if ((_e214 < (19u + (3u * _e217)))) {
                        } else {
                            break;
                        }
                        {
                            uint _e221 = i_48;
                            uint _e222 = q_12;
                            WbPc _e223 = wb_piece(_e221, _e222);
                            if (!((_e223.sb < lo_10))) {
                                local_170 = (_e223.sa > hi_10);
                            } else {
                                local_170 = true;
                            }
                            bool _e232 = local_170;
                            if (_e232) {
                                continue;
                            }
                            float _e235 = wb_cap(ro_9, rd_17, _e223.a, _e223.b, 45.5);
                            if ((_e235 >= 0.0)) {
                                local_171 = (_e235 < tmax_2);
                            } else {
                                local_171 = false;
                            }
                            bool _e242 = local_171;
                            if (_e242) {
                                vec3 ba_4 = (_e223.b - _e223.a);
                                float u_34 = clamp((dot(((ro_9 + (rd_17 * (_e235 + 8.0))) - _e223.a), ba_4) / max(dot(ba_4, ba_4), 1e-6)), 0.0, 1.0);
                                wb_add(_e235, _e223.sa, _e223.sb, mix(_e223.sa, _e223.sb, u_34), _e223.a, _e223.b);
                            }
                        }
                    }
                }
            }
        }
    }
    return;
}

WeHit wb_finish(vec3 ro_10, vec3 rd_18) {
    bool local_172 = false;
    vec3 nsl = vec3(0.0);
    bool inner = false;
    float ao = 1.0;
    bool local_173 = false;
    float sh = 1.0;
    bool local_174 = false;
    bool local_175 = false;
    float b_18 = 0.0;
    float mouth = 0.0;
    float glow = 0.0;
    bool local_176 = false;
    uint m2_ = 0u;
    bool local_177 = false;
    float tone_1 = 0.0;
    float inside = 0.0;
    WbCtx _e4 = wb_bc;
    wb_c = _e4;
    uint _e7 = wb_c.kind;
    bool coarse = (_e7 == 4u);
    if (coarse) {
        wb_c.kind = 0u;
    }
    WbV v_15 = wb_bv;
    vec3 _e17 = wb_c.o;
    vec3 q_39 = (ro_10 - _e17);
    vec3 _e21 = wb_c.x;
    vec3 _e25 = wb_c.y;
    vec3 _e29 = wb_c.z;
    vec3 o_10 = vec3(dot(q_39, _e21), dot(q_39, _e25), dot(q_39, _e29));
    vec3 _e34 = wb_c.x;
    vec3 _e38 = wb_c.y;
    vec3 _e42 = wb_c.z;
    vec3 d_32 = vec3(dot(rd_18, _e34), dot(rd_18, _e38), dot(rd_18, _e42));
    vec3 pl_1 = (o_10 + (d_32 * v_15.t));
    vec3 nl_4 = v_15.n;
    vec3 _e51 = wb_c.x;
    vec3 _e56 = wb_c.y;
    vec3 _e62 = wb_c.z;
    vec3 n_16 = (((_e51 * nl_4.x) + (_e56 * nl_4.y)) + (_e62 * nl_4.z));
    uint mat_1 = ((v_15.v >> 8u) & 255u);
    uint blk_1 = ((v_15.v >> 1u) & 127u);
    bool worn_1 = ((v_15.v & 65536u) != 0u);
    vec3 fp_3 = clamp((pl_1 - v_15.c), vec3(0.0), vec3(1.0));
    vec3 an_2 = abs(nl_4);
    if ((an_2.x >= an_2.y)) {
        local_172 = (an_2.x >= an_2.z);
    } else {
        local_172 = false;
    }
    bool _e104 = local_172;
    int fax = (_e104 ? 0 : ((an_2.y >= an_2.z) ? 1 : 2));
    vec2 uv_13 = ((fax == 0) ? fp_3.zy : ((fax == 1) ? fp_3.xz : fp_3.xy));
    uint face_3 = ((fax == 1) ? ((nl_4.y > 0.0) ? 0u : 1u) : 2u);
    float dist = v_15.t;
    nsl = nl_4;
    float rho_l = max(length(pl_1.yz), 0.001);
    vec3 radial = vec3(0.0, (pl_1.y / rho_l), (pl_1.z / rho_l));
    uint _e142 = wb_c.kind;
    if ((_e142 == 0u)) {
        float _e149 = wb_c.a.y;
        inner = (rho_l < (24.5 * _e149));
        bool _e159 = inner;
        nsl = (_e159 ? -(radial) : normalize((radial + vec3(0.24, 0.0, 0.0))));
    } else {
        uint _e163 = wb_c.kind;
        if ((_e163 == 1u)) {
            nsl = ((dot(nl_4, radial) < -0.3) ? -(radial) : radial);
        }
    }
    vec3 _e173 = wb_c.x;
    float _e175 = nsl.x;
    vec3 _e179 = wb_c.y;
    float _e181 = nsl.y;
    vec3 _e186 = wb_c.z;
    float _e188 = nsl.z;
    vec3 ns_1 = normalize((((_e173 * _e175) + (_e179 * _e181)) + (_e186 * _e188)));
    uint _e196 = wb_c.kind;
    if ((_e196 == 0u)) {
        bool _e201 = inner;
        local_173 = !(_e201);
    } else {
        local_173 = false;
    }
    bool _e204 = local_173;
    if (_e204) {
        float along_5 = clamp(((8.5 - pl_1.x) / 19.5), 0.0, 1.0);
        float _e215 = we_ss(0.0, 0.32, along_5);
        float _e223 = wb_c.a.y;
        ao = (mix(0.62, 1.0, _e215) * ((rho_l < (28.1 * _e223)) ? 0.6 : 1.0));
    }
    vec4 _e232 = _group_0_binding_4_fs.sun;
    vec3 sun_7 = _e232.xyz;
    vec3 L_2 = normalize(((sun_7.y > -0.04) ? sun_7 : -(sun_7)));
    if ((dot(n_16, L_2) <= 0.0)) {
        local_174 = !(coarse);
    } else {
        local_174 = false;
    }
    bool _e249 = local_174;
    if (_e249) {
        sh = 0.0;
    }
    uint _e253 = wb_c.kind;
    if ((_e253 == 0u)) {
        bool _e258 = inner;
        local_175 = !(_e258);
    } else {
        local_175 = false;
    }
    bool _e261 = local_175;
    if (_e261) {
        vec3 _e264 = wb_c.x;
        vec3 _e268 = wb_c.y;
        vec3 _e272 = wb_c.z;
        vec3 Ll = vec3(dot(L_2, _e264), dot(L_2, _e268), dot(L_2, _e272));
        float lr_1 = dot(Ll.yz, radial.yz);
        float _e282 = wb_c.a.y;
        float lip = (35.0 * _e282);
        if ((Ll.x > 0.05)) {
            float rho_at = (rho_l + ((lr_1 * max((5.5 - pl_1.x), 0.0)) / Ll.x));
            float _e296 = sh;
            float _e301 = we_ss((lip - 2.5), (lip + 1.5), rho_at);
            sh = (_e296 * _e301);
        }
    }
    vec3 pw = (ro_10 + (rd_18 * v_15.t));
    vec3 _e313 = wb_ho;
    vec3 _e315 = wb_hx;
    vec3 mo = (_e313 - (_e315 * 20.0));
    uint _e321 = wb_c.kind;
    if ((_e321 == 0u)) {
        float _e327 = wb_c.a.x;
        b_18 = (_e327 - pl_1.x);
    } else {
        uint _e332 = wb_c.kind;
        if ((_e332 == 2u)) {
            vec3 _e337 = wb_ho;
            vec3 _e340 = wb_hx;
            b_18 = (WB_HINGE - dot((pw - _e337), _e340));
        } else {
            b_18 = (WB_HINGE - pl_1.x);
        }
    }
    uint _e348 = wb_c.kind;
    if (!((_e348 != 0u))) {
        bool _e354 = inner;
        local_176 = _e354;
    } else {
        local_176 = true;
    }
    bool _e356 = local_176;
    if (_e356) {
        vec3 lv_4 = (mo - pw);
        float ld = length(lv_4);
        float fall = (1.0 / (1.0 + ((ld / 24.0) * (ld / 24.0))));
        float _e369 = wb_glow;
        mouth = ((_e369 * fall) * max(dot(n_16, (lv_4 / vec3(max(ld, 0.001)))), 0.0));
        bool _e379 = inner;
        if (_e379) {
            float _e380 = mouth;
            float _e382 = wb_glow;
            float _e387 = b_18;
            float _e388 = we_ss(WB_HEAD, 220.0, _e387);
            mouth = (_e380 + ((_e382 * 0.9) * _e388));
        }
    }
    m2_ = mat_1;
    bool _e392 = inner;
    if (_e392) {
        local_177 = (mat_1 != WB_M_SCULK);
    } else {
        local_177 = false;
    }
    bool _e398 = local_177;
    if (_e398) {
        m2_ = WB_M_THROAT;
    }
    if ((mat_1 == WB_M_SCULK)) {
        glow = 1.0;
    } else {
        uint _e403 = m2_;
        if ((_e403 == WB_M_THROAT)) {
            float _e406 = mouth;
            glow = _e406;
        }
    }
    int _e411 = wb_c.id;
    uint _e420 = wb_c.kind;
    float _e422 = wb_hc(v_15.c, ((31u + (uint((_e411 + 64)) * 7u)) + _e420));
    tone_1 = (0.9 + (0.2 * _e422));
    if (worn_1) {
        float _e428 = tone_1;
        tone_1 = (_e428 * 1.38);
    }
    float _e431 = tone_1;
    float _e432 = b_18;
    float _e440 = b_18;
    tone_1 = (_e431 * (0.84 + (0.32 * (0.5 + ((0.5 * sin(((_e432 / 97.0) + 1.3))) * sin(((_e440 / 41.0) + 0.7)))))));
    vec3 _e455 = wb_ho;
    vec3 oh = (ro_10 - _e455);
    vec3 _e458 = wb_hx;
    float xh = dot(oh, _e458);
    vec3 _e461 = wb_hx;
    float rh_1 = length((oh - (_e461 * xh)));
    float _e466 = wb_open;
    float _e468 = wb_gape;
    float lit_in = max(_e466, _e468);
    float _e472 = we_ss(-6.0, 6.0, xh);
    float _e478 = we_ss(18.0, 28.0, rh_1);
    float behind = ((1.0 - (_e472 * lit_in)) * (1.0 - _e478));
    float _e485 = wb_eye_d;
    float _e486 = we_ss(24.0, 30.0, _e485);
    float deep = (1.0 - _e486);
    float _e491 = we_ss(-6.0, 6.0, xh);
    inside = (deep * (1.0 - ((_e491 * lit_in) * ((length(oh) < 95.0) ? 1.0 : 0.0))));
    uint _e506 = wb_c.kind;
    if ((_e506 != 0u)) {
        float _e512 = we_ss(35.0, 45.0, length(oh));
        inside = max(behind, (deep * _e512));
    }
    uint _e516 = m2_;
    float _e517 = glow;
    float _e518 = b_18;
    float _e519 = ao;
    float _e520 = sh;
    float _e521 = mouth;
    float _e522 = tone_1;
    float _e523 = inside;
    return WeHit(v_15.t, pw, n_16, _e516, _e517, _e518, blk_1, face_3, uv_13, _e519, _e520, _e521, _e522, ns_1, _e523);
}

WeHit we_body_hit(vec3 ro_11, vec3 rd_19, float tmax_3, float t_18) {
    int pk0_ = 1000000;
    int pk1_ = -1000000;
    uint c_20 = 0u;
    int jq = 0;
    bool local_178 = false;
    bool local_179 = false;
    bool local_180 = false;
    bool local_181 = false;
    bool local_182 = false;
    bool local_183 = false;
    bool local_184 = false;
    bool local_185 = false;
    bool local_186 = false;
    bool local_187 = false;
    int hq = 0;
    bool local_188 = false;
    bool local_189 = false;
    bool local_190 = false;
    bool local_191 = false;
    bool local_192 = false;
    bool local_193 = false;
    wb_setup(t_18);
    bool _e5 = wb_ok;
    if (!(_e5)) {
        WeHit _e7 = wb_miss();
        return _e7;
    }
    wb_bt = min(tmax_3, WE_MISS);
    float t_in = wb_bt;
    float _e14 = wb_bt;
    wb_gather(ro_11, rd_19, _e14);
    float _e17 = wb_open;
    float _e19 = wb_gape;
    float hr = (52.0 + (42.0 * max(_e17, _e19)));
    vec3 _e26 = wb_ho;
    vec3 _e28 = wb_hx;
    vec3 hc_1 = ((_e26 + (_e28 * 8.0)) - ro_11);
    float hb = dot(hc_1, rd_19);
    float hd_3 = (dot(hc_1, hc_1) - (hb * hb));
    bool loop_init_28 = true;
    while(true) {
        if (!loop_init_28) {
            uint _e245 = c_20;
            c_20 = (_e245 + 1u);
        }
        loop_init_28 = false;
        uint _e43 = c_20;
        uint _e45 = wb_ncand;
        if ((_e43 < _e45)) {
        } else {
            break;
        }
        {
            uint _e48 = c_20;
            vec4 cd = wb_cand[_e48];
            float _e53 = wb_bt;
            if ((cd.x > _e53)) {
                break;
            }
            float _e56 = wb_sh;
            int k0_ = max(int(floor((((((_e56 - cd.z) - 16.0) - WB_HEAD) / WB_L) - 0.5))), 0);
            float _e72 = wb_sh;
            int k1_ = min(int(ceil((((((_e72 - cd.y) + 16.0) - WB_HEAD) / WB_L) - 0.5))), 104);
            float _e87 = wb_sh;
            int kc = min(max(int(floor((((_e87 - cd.w) - WB_HEAD) / WB_L))), k0_), k1_);
            jq = 0;
            bool loop_init_29 = true;
            while(true) {
                if (!loop_init_29) {
                    int _e226 = jq;
                    jq = (_e226 + 1);
                }
                loop_init_29 = false;
                int _e99 = jq;
                if ((_e99 <= ((2 * (k1_ - k0_)) + 1))) {
                } else {
                    break;
                }
                {
                    int _e106 = jq;
                    int _e110 = jq;
                    int _e115 = jq;
                    int k_55 = (kc + (((_e115 & 1) == 1) ? ((_e110 + 1) / 2) : -((_e106 / 2))));
                    if (!((k_55 < k0_))) {
                        local_178 = (k_55 > k1_);
                    } else {
                        local_178 = true;
                    }
                    bool _e128 = local_178;
                    if (!(_e128)) {
                        int _e132 = pk0_;
                        if ((k_55 >= _e132)) {
                            int _e136 = pk1_;
                            local_180 = (k_55 <= _e136);
                        } else {
                            local_180 = false;
                        }
                        bool _e139 = local_180;
                        local_179 = _e139;
                    } else {
                        local_179 = true;
                    }
                    bool _e141 = local_179;
                    if (_e141) {
                        continue;
                    }
                    float _e143 = wb_alpha;
                    if ((_e143 > 0.0001)) {
                        float _e148 = wb_ring_b(k_55);
                        local_181 = (_e148 < 260.0);
                    } else {
                        local_181 = false;
                    }
                    bool _e152 = local_181;
                    if (!(_e152)) {
                        uint _e155 = c_20;
                        vec4 pa_7 = wb_cpa[_e155];
                        uint _e159 = c_20;
                        vec4 pb_4 = wb_cpb[_e159];
                        float _e163 = wb_sh;
                        float _e164 = wb_ring_b(k_55);
                        float sc_1 = (_e163 - _e164);
                        vec3 cc_2 = (mix(pa_7.xyz, pb_4.xyz, ((sc_1 - pa_7.w) / max((pb_4.w - pa_7.w), 0.001))) - ro_11);
                        float cb = dot(cc_2, rd_19);
                        float _e179 = wb_ring_b(k_55);
                        float cr_2 = ((_e179 < 220.0) ? 66.0 : 54.0);
                        float cd2_ = (dot(cc_2, cc_2) - (cb * cb));
                        if (!((cd2_ > (cr_2 * cr_2)))) {
                            local_182 = ((cb + cr_2) < 0.0);
                        } else {
                            local_182 = true;
                        }
                        bool _e197 = local_182;
                        if (!(_e197)) {
                            float _e206 = wb_bt;
                            local_183 = ((cb - sqrt(((cr_2 * cr_2) - cd2_))) > _e206);
                        } else {
                            local_183 = true;
                        }
                        bool _e209 = local_183;
                        if (_e209) {
                            continue;
                        }
                    }
                    vec4 _e210 = wb_ring_prep(ro_11, rd_19, k_55);
                    if ((_e210.x > 0.5)) {
                        local_184 = (_e210.y < _e210.z);
                    } else {
                        local_184 = false;
                    }
                    bool _e220 = local_184;
                    if (_e220) {
                        wb_trace(ro_11, rd_19, _e210.y, _e210.z, int(_e210.w), true);
                    }
                }
            }
            int _e229 = pk0_;
            if ((k1_ >= (_e229 - 1))) {
                int _e235 = pk1_;
                local_185 = (k0_ <= (_e235 + 1));
            } else {
                local_185 = false;
            }
            bool _e240 = local_185;
            if (_e240) {
                int _e241 = pk0_;
                pk0_ = min(_e241, k0_);
                int _e243 = pk1_;
                pk1_ = max(_e243, k1_);
            } else {
                pk0_ = k0_;
                pk1_ = k1_;
            }
        }
    }
    if ((hd_3 < (hr * hr))) {
        local_186 = ((hb + hr) > 0.0);
    } else {
        local_186 = false;
    }
    bool _e256 = local_186;
    if (_e256) {
        float _e264 = wb_bt;
        local_187 = ((hb - sqrt(((hr * hr) - hd_3))) < _e264);
    } else {
        local_187 = false;
    }
    bool _e267 = local_187;
    if (_e267) {
        bool loop_init_30 = true;
        while(true) {
            if (!loop_init_30) {
                int _e293 = hq;
                hq = (_e293 + 1);
            }
            loop_init_30 = false;
            int _e270 = hq;
            int _e272 = wb_z;
            if ((_e270 < (10 + _e272))) {
            } else {
                break;
            }
            {
                int _e276 = hq;
                vec4 _e277 = wb_head_prep(ro_11, rd_19, _e276);
                if ((_e277.x > 0.5)) {
                    local_188 = (_e277.y < _e277.z);
                } else {
                    local_188 = false;
                }
                bool _e287 = local_188;
                if (_e287) {
                    wb_trace(ro_11, rd_19, _e277.y, _e277.z, int(_e277.w), false);
                }
            }
        }
    }
    float _e297 = wb_open;
    float _e299 = wb_gape;
    if ((max(_e297, _e299) > 0.02)) {
        vec3 _e304 = wb_ho;
        vec3 oh_1 = (ro_11 - _e304);
        vec3 _e307 = wb_hx;
        float hx0_ = dot(oh_1, _e307);
        vec3 _e310 = wb_hx;
        float dx_2 = dot(rd_19, _e310);
        if ((hx0_ > 0.0)) {
            local_189 = (dx_2 < -0.05);
        } else {
            local_189 = false;
        }
        bool _e319 = local_189;
        if (_e319) {
            float tp_3 = (-(hx0_) / dx_2);
            vec3 q_40 = (oh_1 + (rd_19 * tp_3));
            vec3 _e325 = wb_hx;
            vec3 _e327 = wb_hx;
            float rr_4 = length((q_40 - (_e325 * dot(q_40, _e327))));
            float td_1 = (tp_3 + (45.0 / -(dx_2)));
            if ((rr_4 < 22.0)) {
                float _e341 = wb_bt;
                local_190 = (tp_3 < _e341);
            } else {
                local_190 = false;
            }
            bool _e344 = local_190;
            if (_e344) {
                local_191 = (td_1 < t_in);
            } else {
                local_191 = false;
            }
            bool _e349 = local_191;
            if (_e349) {
                float _e353 = wb_bt;
                if (!((_e353 >= t_in))) {
                    float _e359 = wb_bt;
                    local_193 = (_e359 > td_1);
                } else {
                    local_193 = true;
                }
                bool _e362 = local_193;
                local_192 = _e362;
            } else {
                local_192 = false;
            }
            bool _e364 = local_192;
            if (_e364) {
                float core_2 = (1.0 - ((rr_4 / 22.0) * (rr_4 / 22.0)));
                vec3 _e375 = wb_hx;
                float _e378 = wb_glow;
                float _e384 = wb_glow;
                vec3 _e391 = wb_hx;
                return WeHit(td_1, (ro_11 + (rd_19 * td_1)), _e375, WB_M_THROAT, _e378, 400.0, WB_B_DEEPSLATE, 2u, vec2(0.5), 1.0, 0.0, _e384, (0.45 + ((0.75 * core_2) * core_2)), _e391, 0.0);
            }
        }
    }
    float _e398 = wb_bt;
    if ((_e398 >= t_in)) {
        WeHit _e400 = wb_miss();
        return _e400;
    }
    WeHit _e401 = wb_finish(ro_11, rd_19);
    return _e401;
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
    vec3 q_41 = (vec3((uvec3(m_3, (m_3 >> 2u), (m_3 >> 4u)) & uvec3(3u))) - vec3(1.0));
    vec3 r_18 = (vec3((uvec3((m_3 >> 6u), (m_3 >> 8u), (m_3 >> 10u)) & uvec3(3u))) - vec3(1.0));
    return fract(((vec2(((q_41.x + (uv_4.x * q_41.z)) + (uv_4.y * r_18.y)), ((q_41.y + (uv_4.x * r_18.x)) + (uv_4.y * r_18.z))) * 0.99999) + vec2(5e-6)));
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
    uint o_11 = (516u + (b_19 * WB_BKW));
    uint _e24 = wb_u(o_11);
    uint _e27 = wb_u((o_11 + 1u));
    vec3 _e40 = wb_565_(((face == 0u) ? (_e24 & 65535u) : ((face == 1u) ? (_e27 & 65535u) : (_e24 >> 16u))));
    uint _e46 = wb_u(((o_11 + 2u) + (3u * face)));
    if (!(((_e46 & 1u) == 0u))) {
        local_195 = (lod > 3.5);
    } else {
        local_195 = true;
    }
    bool _e57 = local_195;
    if (_e57) {
        return vec4(_e40, 1.0);
    }
    uint _e65 = wb_u(((o_11 + 4u) + (3u * face)));
    vec2 _e66 = wb_face_st(_e65, uv_5);
    uint _e67 = bs_levels();
    float lv_5 = clamp(lod, 0.0, float((_e67 - 1u)));
    vec4 _e78 = bs_sample(_e66, int(((_e46 >> 2u) & 8191u)), lv_5);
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
    uint _e104 = wb_u(((o_11 + 3u) + (3u * face)));
    if (((_e104 & 1u) != 0u)) {
        vec4 _e114 = bs_sample(_e66, int(((_e104 >> 2u) & 8191u)), lv_5);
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
    float up_5 = smoothstep(-0.12, 0.06, sun_2.y);
    float warm = ((1.0 - smoothstep(0.02, 0.4, sun_2.y)) * smoothstep(-0.2, -0.02, sun_2.y));
    vec3 L_3 = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    vec4 _e35 = _group_0_binding_4_fs.sky_color;
    vec3 _e37 = srgb_to_linear(_e35.xyz);
    vec3 sunc = ((mix(vec3(1.25, 1.18, 1.05), vec3(1.4, 0.62, 0.3), warm) * up_5) + (vec3(0.05, 0.07, 0.11) * (1.0 - up_5)));
    vec3 amb = mix(vec3(0.02, 0.025, 0.035), ((_e37 * 0.6) + vec3(0.03)), day_2);
    vec4 _e68 = _group_0_binding_4_fs.fog_color;
    vec3 _e70 = srgb_to_linear(_e68.xyz);
    return WbLt(L_3, sunc, amb, _e70, day_2);
}

vec3 wb_fog(vec3 c_23, float d_8, vec3 rd_20, vec3 fogl) {
    vec3 p_43 = (rd_20 * d_8);
    float cyl = max(length(p_43.xz), abs(p_43.y));
    float r_19 = _group_0_binding_4_fs.view_params.z;
    float _e26 = _group_0_binding_4_fs.fog_color.w;
    float f_28 = (clamp(((cyl - (0.9 * r_19)) / max((0.1 * r_19), 1.0)), 0.0, 1.0) * _e26);
    return mix(mix(c_23, (fogl * 0.72), ((1.0 - exp((-(d_8) * 0.00013))) * 0.75)), fogl, f_28);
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

vec3 wb_inside_colour(WeHit h_3, vec3 rd_21, float t_21, vec4 tx) {
    vec3 col_1 = vec3(0.0);
    vec3 alb_1 = (tx.xyz * h_3.tone);
    float _e8 = wb_band(h_3.b, t_21);
    float fac = (0.4 + (0.6 * pow(max(dot(h_3.n, -(rd_21)), 0.0), 1.2)));
    col_1 = (alb_1 * ((((WB_TEAL * (0.03 + (0.45 * _e8))) * h_3.ao) * fac) + vec3(0.003, 0.004, 0.006)));
    vec3 _e36 = col_1;
    float _e43 = wb_glow;
    col_1 = (_e36 + ((alb_1 * WB_SOUL) * ((h_3.mouth * 0.6) + ((h_3.mat == WB_M_TOOTH) ? (0.05 + (0.15 * _e43)) : 0.0))));
    float _e57 = wb_ready_h;
    float _e59 = wb_t;
    if ((_e57 == _e59)) {
        vec3 _e63 = wb_ho;
        vec3 dv_5 = (h_3.p - _e63);
        vec3 _e65 = col_1;
        float _e72 = wb_open;
        float _e74 = wb_gape;
        vec3 _e86 = wb_hx;
        col_1 = (_e65 + ((((alb_1 * vec3(0.7, 0.72, 0.75)) * max(_e72, _e74)) / vec3((1.0 + (dot(dv_5, dv_5) / 900.0)))) * (0.3 + (0.7 * max(dot(h_3.n, _e86), 0.0)))));
    }
    if ((h_3.mat == WB_M_SCULK)) {
        float pulse = (0.5 + (0.5 * sin(((((TAU * h_3.b) / 110.0) - (2.6 * t_21)) + 1.2))));
        vec3 _e114 = col_1;
        float _e120 = we_ss(1.25, 2.4, tx.w);
        col_1 = (_e114 + (((alb_1 * WB_TEAL) * (1.2 + (9.0 * _e120))) * ((0.25 + (0.6 * pulse)) + _e8)));
    }
    float _e135 = wb_glow;
    float _e143 = wb_eb;
    vec3 fogc = ((WB_SOUL * (0.06 + (0.12 * _e135))) * ((h_3.b < _e143) ? 1.0 : 0.3));
    vec3 _e149 = col_1;
    float _e153 = we_ss(30.0, 260.0, h_3.d);
    return mix(_e149, fogc, _e153);
}

vec3 we_body_colour(WeHit hit_3, vec3 rd_22, vec3 sun_3, float t_22) {
    vec3 ins = vec3(0.0);
    vec3 c_24 = vec3(0.0);
    bool local_198 = false;
    bool local_199 = false;
    bool local_200 = false;
    bool local_201 = false;
    bool local_202 = false;
    float _e8 = wb_lod(hit_3.d);
    vec4 _e9 = wb_tex(hit_3.blk, hit_3.face, hit_3.uv, _e8);
    if ((hit_3.inside > 0.001)) {
        vec3 _e16 = wb_inside_colour(hit_3, rd_22, t_22, _e9);
        ins = _e16;
    }
    if ((hit_3.inside > 0.999)) {
        vec3 _e20 = ins;
        return _e20;
    }
    WbLt _e21 = wb_lights(sun_3);
    vec3 alb_2 = (_e9.xyz * hit_3.tone);
    float _e30 = we_ss(60.0, 400.0, hit_3.d);
    vec3 n_17 = normalize(mix(hit_3.n, hit_3.ns, (0.4 + (0.45 * _e30))));
    float ndl = max(dot(n_17, _e21.L), 0.0);
    float fs = ((((hit_3.n.x * hit_3.n.x) * 0.6) + ((hit_3.n.z * hit_3.n.z) * 0.8)) + ((hit_3.n.y * hit_3.n.y) * ((hit_3.n.y > 0.0) ? 1.0 : 0.5)));
    float fsl = pow(fs, 2.2);
    vec3 sunw = (_e21.sunc / vec3(max(dot(_e21.sunc, vec3(0.2126, 0.7152, 0.0722)), 0.001)));
    vec3 dayc = mix(vec3(0.05, 0.065, 0.1), mix(vec3(1.0), sunw, 0.25), _e21.day);
    c_24 = ((alb_2 * fsl) * (((dayc * (0.78 + ((0.4 * ndl) * hit_3.sh))) * hit_3.ao) + vec3(0.01)));
    vec3 hv_2 = normalize((_e21.L - rd_22));
    float spec = ((pow(max(dot(n_17, hv_2), 0.0), 40.0) * hit_3.sh) * ndl);
    if (!((hit_3.blk == WB_B_PBLACK))) {
        local_198 = (hit_3.blk == WB_B_PDEEP);
    } else {
        local_198 = true;
    }
    bool _e129 = local_198;
    if (!(_e129)) {
        local_199 = (hit_3.blk == WB_B_PBBRICKS);
    } else {
        local_199 = true;
    }
    bool _e137 = local_199;
    if (!(_e137)) {
        local_200 = (hit_3.mat == WB_M_TOOTH);
    } else {
        local_200 = true;
    }
    bool _e145 = local_200;
    if (_e145) {
        vec3 _e146 = c_24;
        c_24 = (_e146 + ((_e21.sunc * spec) * 0.08));
    }
    if ((hit_3.mat == WB_M_SCULK)) {
        float pulse_1 = (0.55 + (0.45 * sin(((((TAU * hit_3.b) / 110.0) - (2.6 * t_22)) + 1.2))));
        float _e173 = we_ss(1.25, 2.4, _e9.w);
        vec3 _e174 = c_24;
        c_24 = (_e174 + ((((alb_2 * WB_TEAL) * (1.2 + (3.5 * _e173))) * (0.35 + (0.65 * pulse_1))) * (0.7 + (1.0 * (1.0 - _e21.day)))));
    }
    if ((hit_3.mouth > 0.0)) {
        vec3 _e199 = c_24;
        c_24 = (_e199 + (((alb_2 * WB_SOUL) * hit_3.mouth) * ((hit_3.mat == WB_M_TOOTH) ? 0.45 : 0.9)));
    }
    if (!((hit_3.mat == WB_M_THROAT))) {
        if ((hit_3.mat == WB_M_SCULK)) {
            local_202 = (hit_3.mouth > 0.0);
        } else {
            local_202 = false;
        }
        bool _e227 = local_202;
        local_201 = _e227;
    } else {
        local_201 = true;
    }
    bool _e229 = local_201;
    if (_e229) {
        float _e233 = we_ss(44.0, 120.0, hit_3.b);
        vec3 _e234 = c_24;
        float _e237 = wb_glow;
        c_24 = mix(_e234, (((WB_SOUL * _e237) * 1.3) * min(hit_3.tone, 1.2)), (_e233 * 0.92));
    }
    vec3 _e248 = c_24;
    vec3 _e251 = wb_fog(_e248, hit_3.d, rd_22, _e21.haze);
    if ((hit_3.inside > 0.001)) {
        vec3 _e255 = ins;
        return mix(_e251, _e255, hit_3.inside);
    }
    return _e251;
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
    vec3 L_4 = normalize(((sun_4.y > -0.04) ? sun_4 : -(sun_4)));
    float _e19 = wb_sh;
    float lo_11 = (_e19 - WE_LEN);
    float _e23 = wb_sh;
    float hi_11 = (_e23 - 30.0);
    bool loop_init_31 = true;
    while(true) {
        if (!loop_init_31) {
            uint _e137 = i_50;
            i_50 = (_e137 + 1u);
        }
        loop_init_31 = false;
        uint _e28 = i_50;
        uint _e30 = wb_n;
        if ((_e28 < _e30)) {
        } else {
            break;
        }
        {
            uint _e32 = i_50;
            float _e35 = wb_alpha;
            bool _e43 = wb_arch_box(p_24, L_4, _e32, (57.5 + ((_e35 > 0.0001) ? 130.0 : 0.0)), 1000000000.0);
            if (!(_e43)) {
                continue;
            }
            uint _e46 = i_50;
            float _e48 = wb_s1_[_e46];
            uint _e50 = i_50;
            float _e52 = wb_s0_[_e50];
            float h_27 = ((_e48 - _e52) / 16.0);
            pa_2 = vec3(0.0);
            have_1 = 99u;
            q_13 = 0u;
            bool loop_init_32 = true;
            while(true) {
                if (!loop_init_32) {
                    uint _e134 = q_13;
                    q_13 = (_e134 + 1u);
                }
                loop_init_32 = false;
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
                    float sa_5 = (_e90 + (h_27 * float(_e91)));
                    vec3 _e95 = pa_2;
                    WbPc pc_5 = WbPc(_e95, _e83, sa_5, (sa_5 + h_27));
                    pa_2 = _e83;
                    float a_32 = max(pc_5.sa, lo_11);
                    float bb_1 = min(pc_5.sb, hi_11);
                    if ((bb_1 > a_32)) {
                        float u0_2 = ((a_32 - pc_5.sa) / (pc_5.sb - pc_5.sa));
                        float u1_1 = ((bb_1 - pc_5.sa) / (pc_5.sb - pc_5.sa));
                        float _e121 = wb_ray_seg(p_24, L_4, mix(pc_5.a, pc_5.b, u0_2), mix(pc_5.a, pc_5.b, u1_1));
                        float _e123 = wb_sh;
                        float _e125 = wb_taper((_e123 - a_32));
                        float rr_5 = (33.0 * _e125);
                        float _e127 = lit_1;
                        float _e132 = we_ss((rr_5 - 9.0), (rr_5 + 7.0), _e121);
                        lit_1 = min(_e127, _e132);
                    }
                }
            }
        }
    }
    vec3 _e141 = wb_lho;
    vec3 _e143 = wb_lhx;
    vec3 hc_2 = (_e141 + (_e143 * 10.0));
    vec3 _e148 = wb_lhx;
    vec3 _e153 = wb_lhx;
    float _e157 = wb_ray_seg(p_24, L_4, (hc_2 - (_e148 * 25.0)), (hc_2 + (_e153 * 10.0)));
    float _e159 = wb_open;
    float _e161 = wb_gape;
    float rh_2 = (32.0 + (22.0 * max(_e159, _e161)));
    float _e167 = lit_1;
    float _e172 = we_ss((rh_2 - 9.0), (rh_2 + 8.0), _e157);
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
    bool loop_init_33 = true;
    while(true) {
        if (!loop_init_33) {
            int _e65 = k_19;
            k_19 = (_e65 + 1);
        }
        loop_init_33 = false;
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
            vec3 v_16 = ((p_25 - _e36) - _e34.p);
            float d_33 = length(v_16);
            int _e41 = k_19;
            if ((_e41 < 47)) {
                float _e44 = bd;
                if ((d_33 < _e44)) {
                    bd = d_33;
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
                s_12 = clamp((_e51 + clamp(dot(v_16, _e34.t), -40.0, 40.0)), (_e59 - WE_LEN), _e63);
                bd = d_33;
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
    float lo_12 = (_e19 - WE_LEN);
    float _e23 = wb_sh;
    float hi_12 = (_e23 - 30.0);
    bool loop_init_34 = true;
    while(true) {
        if (!loop_init_34) {
            uint _e118 = i_51;
            i_51 = (_e118 + 1u);
        }
        loop_init_34 = false;
        uint _e28 = i_51;
        uint _e30 = wb_n;
        if ((_e28 < _e30)) {
        } else {
            break;
        }
        {
            q_14 = 0u;
            bool loop_init_35 = true;
            while(true) {
                if (!loop_init_35) {
                    uint _e115 = q_14;
                    q_14 = (_e115 + 1u);
                }
                loop_init_35 = false;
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
                    float a_33 = max(_e68.sa, lo_12);
                    float bb_2 = min(_e68.sb, hi_12);
                    if ((bb_2 > a_33)) {
                        vec3 qa_3 = mix(_e68.a, _e68.b, ((a_33 - _e68.sa) / (_e68.sb - _e68.sa)));
                        vec3 qb_2 = mix(_e68.a, _e68.b, ((bb_2 - _e68.sa) / (_e68.sb - _e68.sa)));
                        vec3 ba_5 = (qb_2 - qa_3);
                        float u_35 = clamp((dot((p_26 - qa_3), ba_5) / max(dot(ba_5, ba_5), 1e-6)), 0.0, 1.0);
                        float _e102 = d_9;
                        float _e108 = wb_sh;
                        float _e111 = wb_taper((_e108 - mix(a_33, bb_2, u_35)));
                        d_9 = min(_e102, (length(((p_26 - qa_3) - (ba_5 * u_35))) - (33.0 * _e111)));
                    }
                }
            }
        }
    }
    vec3 _e122 = wb_lho;
    vec3 _e124 = wb_lhx;
    vec3 hc_3 = (_e122 - (_e124 * 18.0));
    vec3 _e129 = wb_lhx;
    vec3 ba_6 = (_e129 * 40.0);
    float u_36 = clamp((dot((p_26 - hc_3), ba_6) / dot(ba_6, ba_6)), 0.0, 1.0);
    float _e139 = d_9;
    float _e147 = wb_open;
    float _e149 = wb_gape;
    d_9 = min(_e139, (length(((p_26 - hc_3) - (ba_6 * u_36))) - (34.0 - ((18.0 * u_36) * (1.0 - max(_e147, _e149))))));
    float _e158 = d_9;
    near_run = (_e158 < 60.0);
    bool loop_init_36 = true;
    while(true) {
        if (!loop_init_36) {
            uint _e229 = i_52;
            i_52 = (_e229 + 1u);
        }
        loop_init_36 = false;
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
            float u_37 = clamp((dot((p_26.xz - a0_2), ab_5) / max(dot(ab_5, ab_5), 1e-6)), 0.0, 1.0);
            bool _e195 = near_run;
            if (!(_e195)) {
                if ((length(((p_26.xz - a0_2) - (ab_5 * u_37))) < 110.0)) {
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
    float lo_13 = (_e12 - WE_LEN);
    float _e16 = wb_sh;
    float hi_13 = (_e16 - 30.0);
    bool loop_init_37 = true;
    while(true) {
        if (!loop_init_37) {
            uint _e211 = i_53;
            i_53 = (_e211 + 1u);
        }
        loop_init_37 = false;
        uint _e21 = i_53;
        uint _e23 = wb_n;
        if ((_e21 < _e23)) {
        } else {
            break;
        }
        {
            uint _e26 = i_53;
            float _e28 = wb_s1_[_e26];
            if (!(((_e28 + 120.0) < lo_13))) {
                uint _e36 = i_53;
                float _e38 = wb_s0_[_e36];
                local_210 = ((_e38 - 120.0) > hi_13);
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
            float h_28 = ((_e65 - _e69) / 16.0);
            pa_3 = vec3(0.0);
            have_2 = 99u;
            q_15 = 0u;
            bool loop_init_38 = true;
            while(true) {
                if (!loop_init_38) {
                    uint _e139 = q_15;
                    q_15 = (_e139 + 1u);
                }
                loop_init_38 = false;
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
                    float sa_6 = (_e107 + (h_28 * float(_e108)));
                    float a_34 = max(sa_6, lo_13);
                    float bb_3 = min((sa_6 + h_28), hi_13);
                    if ((bb_3 > a_34)) {
                        vec3 _e116 = pa_3;
                        vec3 _e120 = pa_3;
                        float _e126 = wb_sh;
                        float _e128 = wb_taper((_e126 - a_34));
                        float _e130 = we_capsule(ro_12, rd_23, mix(_e116, _e100, ((a_34 - sa_6) / h_28)), mix(_e120, _e100, ((bb_3 - sa_6) / h_28)), (WE_R * _e128));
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
            bool loop_init_39 = true;
            while(true) {
                if (!loop_init_39) {
                    uint _e208 = end_2;
                    end_2 = (_e208 + 1u);
                }
                loop_init_39 = false;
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
                    bool loop_init_40 = true;
                    while(true) {
                        if (!loop_init_40) {
                            uint _e205 = q_16;
                            q_16 = (_e205 + 1u);
                        }
                        loop_init_40 = false;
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
                            float a_35 = max(_e170.sa, lo_13);
                            float bb_4 = min(_e170.sb, hi_13);
                            if ((bb_4 > a_35)) {
                                float _e192 = wb_sh;
                                float _e194 = wb_taper((_e192 - a_35));
                                float _e196 = we_capsule(ro_12, rd_23, mix(_e170.a, _e170.b, ((a_35 - _e170.sa) / 40.0)), mix(_e170.a, _e170.b, ((bb_4 - _e170.sa) / 40.0)), (WE_R * _e194));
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
    vec3 hc_4 = (_e215 - (_e217 * 18.0));
    vec3 _e222 = wb_lhx;
    float _e227 = wb_open;
    float _e229 = wb_gape;
    float _e237 = we_capsule(ro_12, rd_23, hc_4, (hc_4 + (_e222 * 40.0)), (34.0 - (10.0 * (1.0 - max(_e227, _e229)))));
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
    float hr_1 = (92.0 + (42.0 * max(_e8, _e10)));
    vec3 _e17 = wb_lho;
    vec3 _e19 = wb_lhx;
    vec3 hc_5 = (_e17 + (_e19 * 8.0));
    float hb_1 = dot(hc_5, rd_24);
    float hd_4 = (dot(hc_5, hc_5) - (hb_1 * hb_1));
    if ((hd_4 < (hr_1 * hr_1))) {
        local_215 = ((hb_1 + hr_1) > 0.0);
    } else {
        local_215 = false;
    }
    bool _e35 = local_215;
    if (_e35) {
        local_216 = ((hb_1 - sqrt(((hr_1 * hr_1) - hd_4))) < tmax_5);
    } else {
        local_216 = false;
    }
    bool _e44 = local_216;
    return _e44;
}

float wb_trad(float b_21) {
    float _e2 = wb_taper(b_21);
    float _e5 = wb_eye_d;
    return max((17.5 * _e2), (_e5 + 1.5));
}

WbFr wb_tfr(float s_13, vec3 tg) {
    vec3 side_1 = vec3(0.0);
    uint i_54 = 0u;
    uint _e3 = wb_n;
    vec3 _e6 = wb_plane((_e3 - 1u));
    side_1 = _e6;
    bool loop_init_41 = true;
    while(true) {
        if (!loop_init_41) {
            uint _e47 = i_54;
            i_54 = (_e47 + 1u);
        }
        loop_init_41 = false;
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
                float m_32 = min(50.0, (0.3 * (_e15 - _e18)));
                vec3 _e24 = wb_sign_plane();
                uint _e25 = i_54;
                vec3 _e30 = wb_plane((max(_e25, 1u) - 1u));
                uint _e31 = i_54;
                uint _e35 = i_54;
                vec3 _e36 = wb_plane(_e35);
                float _e39 = we_ss((_e18 + m_32), (_e15 - m_32), s_13);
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
    uint k_56 = uint((((int(c_25.y) % 108) + 108) % 108));
    float _e16 = wb_h(uint((int(c_25.x) + 100000)), k_56, 71u);
    float _e23 = wb_rib((c_25.x + 0.5));
    h_4 = (floor((_e16 * 1.9)) + (2.0 * _e23));
    float _e28 = h_4;
    return (((k_56 % 9u) == 0u) ? 0.0 : _e28);
}

vec4 wb_tpos(float t_28) {
    vec3 _e2 = wb_eye_o;
    vec3 _e4 = wb_trd;
    vec3 _e8 = wb_tpa;
    vec3 p_44 = ((_e2 + (_e4 * t_28)) - _e8);
    vec3 _e11 = wb_tax;
    float x_27 = dot(p_44, _e11);
    vec3 _e14 = wb_tax;
    vec3 w_18 = (p_44 - (_e14 * x_27));
    float _e18 = wb_tl;
    float f_29 = clamp((x_27 / _e18), 0.0, 1.0);
    vec3 _e25 = wb_tfa.y;
    vec3 _e28 = wb_tfb.y;
    vec3 _e33 = wb_tfa.z;
    vec3 _e36 = wb_tfb.z;
    float ph_1 = atan(dot(w_18, mix(_e25, _e28, f_29)), dot(w_18, mix(_e33, _e36, f_29)));
    float _e41 = wb_sh;
    float _e43 = wb_tsa;
    float _e46 = wb_tdir;
    vec2 c_47 = vec2(((_e41 - _e43) - (_e46 * x_27)), (((ph_1 / TAU) + 0.5) * WB_TNA));
    float _e58 = wb_tcell(floor(c_47));
    return vec4(c_47, length(w_18), _e58);
}

WeHit wb_tube_hit(vec3 eo, vec3 rd_25, float tmax_6, float es) {
    float sa_2 = 0.0;
    WePt qa = WePt(vec3(0.0), vec3(0.0, 1.0, 0.0));
    float dir_1 = 1.0;
    vec3 pa_4 = vec3(0.0);
    float sb_1 = 0.0;
    vec3 tb = vec3(0.0);
    float th = -1.0;
    float rw = WB_RT;
    vec3 ax_3 = vec3(0.0);
    float len_2 = 1.0;
    float tc = -1.0;
    vec3 nst = vec3(0.0);
    int k_20 = 0;
    bool local_217 = false;
    bool local_218 = false;
    bool local_219 = false;
    bool local_220 = false;
    bool local_221 = false;
    int e_2 = 0;
    float lo_1 = 0.0;
    float hi_1 = 0.0;
    vec4 q0_ = vec4(0.0, 0.0, 0.0, -1.0);
    vec4 q_17 = vec4(0.0);
    bool found = false;
    int i_55 = 1;
    bool local_222 = false;
    bool local_223 = false;
    vec3 n_2 = vec3(0.0);
    uint face_1 = 0u;
    vec2 uv_6 = vec2(0.0);
    bool local_224 = false;
    bool local_225 = false;
    bool local_226 = false;
    bool local_227 = false;
    uint blk = 0u;
    uint mat = WB_M_THROAT;
    bool local_228 = false;
    float _e5 = wb_sh;
    float s_hi = (_e5 - WB_HEAD);
    wb_thead = false;
    wb_tm = 600.0;
    float _e13 = wb_sh;
    float s_lo = ((_e13 - WE_LEN) + 30.0);
    sa_2 = (floor((es / 12.0)) * 12.0);
    float _e37 = sa_2;
    sb_1 = _e37;
    vec3 _e40 = qa.t;
    tb = _e40;
    vec3 _e47 = qa.t;
    ax_3 = _e47;
    bool loop_init_42 = true;
    while(true) {
        if (!loop_init_42) {
            int _e209 = k_20;
            k_20 = (_e209 + 1);
        }
        loop_init_42 = false;
        int _e58 = k_20;
        int _e60 = wb_z;
        if ((_e58 < (37 + _e60))) {
        } else {
            break;
        }
        {
            int _e64 = k_20;
            if ((_e64 > 0)) {
                float _e67 = dir_1;
                if ((_e67 > 0.0)) {
                    float _e72 = sa_2;
                    local_217 = (_e72 >= (s_hi - 0.05));
                } else {
                    local_217 = false;
                }
                bool _e77 = local_217;
                if (!(_e77)) {
                    float _e81 = sa_2;
                    local_218 = (_e81 <= s_lo);
                } else {
                    local_218 = true;
                }
                bool _e84 = local_218;
                if (_e84) {
                    float _e86 = dir_1;
                    wb_thead = (_e86 > 0.0);
                    break;
                }
                float _e89 = sa_2;
                float g_10 = ((abs((_e89 - es)) < 48.0) ? 12.0 : 24.0);
                float _e97 = sa_2;
                float _e102 = sa_2;
                float _e107 = dir_1;
                sb_1 = min((((_e107 > 0.0) ? floor(((_e102 / g_10) + 1.0)) : ceil(((_e97 / g_10) - 1.0))) * g_10), s_hi);
            }
            float _e113 = sb_1;
            WePt _e114 = we_pt(_e113);
            vec3 _e116 = we_o;
            vec3 pb_5 = (_e116 + _e114.p);
            tb = _e114.t;
            int _e120 = k_20;
            if ((_e120 == 0)) {
                dir_1 = ((dot(rd_25, _e114.t) >= 0.0) ? 1.0 : -1.0);
                vec3 v_17 = (eo - pb_5);
                wb_eye_d = length((v_17 - (_e114.t * dot(v_17, _e114.t))));
                float _e139 = wb_eye_d;
                if ((_e139 >= 20.0)) {
                    wb_thead = true;
                    wb_thd = 0.0;
                    WeHit _e146 = wb_miss();
                    return _e146;
                }
                pa_4 = pb_5;
                qa = _e114;
                continue;
            }
            vec3 _e147 = pa_4;
            len_2 = max(length((pb_5 - _e147)), 0.001);
            vec3 _e152 = pa_4;
            float _e154 = len_2;
            ax_3 = ((pb_5 - _e152) / vec3(_e154));
            float _e158 = wb_sh;
            float _e159 = sa_2;
            float _e160 = sb_1;
            float _e165 = wb_trad((_e158 - (0.5 * (_e159 + _e160))));
            rw = _e165;
            float _e166 = tc;
            if ((_e166 > 0.0)) {
                float _e169 = tc;
                vec3 _e172 = pa_4;
                vec3 o_12 = ((eo + (rd_25 * _e169)) - _e172);
                vec3 _e174 = ax_3;
                vec3 _e175 = ax_3;
                float _e180 = rw;
                if ((length((o_12 - (_e174 * dot(o_12, _e175)))) > _e180)) {
                    float _e182 = tc;
                    th = _e182;
                    break;
                }
            }
            vec3 _e183 = pa_4;
            vec3 _e185 = ax_3;
            float _e186 = rw;
            vec2 _e187 = wb_cyl((eo - _e183), rd_25, _e185, _e186);
            float te = _e187.y;
            float _e190 = dir_1;
            vec3 nb = (_e114.t * _e190);
            float dn = dot(rd_25, nb);
            if (!((dn < 1e-5))) {
                local_219 = (te < (dot((pb_5 - eo), nb) / dn));
            } else {
                local_219 = true;
            }
            bool _e203 = local_219;
            if (_e203) {
                th = te;
                break;
            }
            tc = (dot((pb_5 - eo), nb) / dn);
            nst = -(nb);
            float _e208 = sb_1;
            sa_2 = _e208;
            pa_4 = pb_5;
            qa = _e114;
        }
    }
    bool _e213 = wb_thead;
    if (_e213) {
        vec3 _e215 = pa_4;
        vec3 _e218 = qa.t;
        vec3 _e221 = qa.t;
        wb_thd = max((dot((_e215 - eo), _e218) / max(dot(rd_25, _e221), 1e-5)), 0.0);
        WeHit _e228 = wb_miss();
        return _e228;
    }
    float _e229 = th;
    float _e230 = tc;
    if ((_e229 == _e230)) {
        float _e234 = tc;
        local_220 = (_e234 > 0.0);
    } else {
        local_220 = false;
    }
    bool _e238 = local_220;
    if (_e238) {
        float _e239 = th;
        vec3 pm = (eo + (rd_25 * _e239));
        float _e242 = th;
        vec3 _e243 = nst;
        float _e246 = wb_glow;
        float _e248 = wb_sh;
        float _e249 = sa_2;
        vec3 _e258 = nst;
        return WeHit(_e242, pm, _e243, WB_M_THROAT, _e246, (_e248 - _e249), WB_B_TILES, 0u, fract((pm.xz + vec2(pm.y))), 0.5, 1.0, 0.0, 0.7, _e258, 1.0);
    }
    float _e265 = th;
    if (!((_e265 < 0.0))) {
        float _e271 = th;
        local_221 = (_e271 > min(tmax_6, 700.0));
    } else {
        local_221 = true;
    }
    bool _e276 = local_221;
    if (_e276) {
        WeHit _e277 = wb_miss();
        return _e277;
    }
    wb_trd = rd_25;
    vec3 _e280 = pa_4;
    wb_tpa = _e280;
    vec3 _e282 = ax_3;
    wb_tax = _e282;
    float _e284 = len_2;
    wb_tl = _e284;
    float _e286 = sa_2;
    wb_tsa = _e286;
    float _e288 = dir_1;
    wb_tdir = _e288;
    bool loop_init_43 = true;
    while(true) {
        if (!loop_init_43) {
            int _e316 = e_2;
            e_2 = (_e316 + 1);
        }
        loop_init_43 = false;
        int _e291 = e_2;
        int _e293 = wb_z;
        if ((_e291 < (2 + _e293))) {
        } else {
            break;
        }
        {
            float _e297 = sa_2;
            float _e298 = sb_1;
            int _e299 = e_2;
            vec3 _e304 = qa.t;
            vec3 _e305 = tb;
            int _e306 = e_2;
            WbFr _e310 = wb_tfr(((_e299 == 1) ? _e298 : _e297), ((_e306 == 1) ? _e305 : _e304));
            int _e311 = e_2;
            if ((_e311 == 0)) {
                wb_tfa = _e310;
            } else {
                wb_tfb = _e310;
            }
        }
    }
    vec3 _e319 = pa_4;
    vec3 _e321 = ax_3;
    float _e322 = rw;
    vec2 _e325 = wb_cyl((eo - _e319), rd_25, _e321, (_e322 - 3.2));
    float _e327 = th;
    float ti = clamp(_e325.y, 0.0, _e327);
    lo_1 = ti;
    float _e331 = th;
    hi_1 = _e331;
    vec4 _e339 = q0_;
    q_17 = _e339;
    bool loop_init_44 = true;
    while(true) {
        if (!loop_init_44) {
            int _e385 = i_55;
            i_55 = (_e385 + 1);
        }
        loop_init_44 = false;
        int _e345 = i_55;
        int _e347 = wb_z;
        if ((_e345 <= (14 + _e347))) {
        } else {
            break;
        }
        {
            float _e351 = th;
            int _e352 = i_55;
            float _e357 = lo_1;
            float _e358 = hi_1;
            bool _e362 = found;
            float tt_1 = (_e362 ? (0.5 * (_e357 + _e358)) : mix(ti, _e351, (float(_e352) / 10.0)));
            vec4 _e364 = wb_tpos(tt_1);
            float _e366 = rw;
            if (!((_e364.z > (_e366 - _e364.w)))) {
                bool _e373 = found;
                if (!(_e373)) {
                    int _e377 = i_55;
                    local_223 = (_e377 == 10);
                } else {
                    local_223 = false;
                }
                bool _e381 = local_223;
                local_222 = _e381;
            } else {
                local_222 = true;
            }
            bool _e383 = local_222;
            if (_e383) {
                hi_1 = tt_1;
                q_17 = _e364;
                found = true;
            } else {
                lo_1 = tt_1;
                q0_ = _e364;
            }
        }
    }
    float _e388 = hi_1;
    vec3 pw_1 = (eo + (rd_25 * _e388));
    vec3 _e391 = pa_4;
    vec3 _e393 = ax_3;
    vec3 _e394 = pa_4;
    vec3 _e396 = ax_3;
    vec3 w_19 = ((pw_1 - _e391) - (_e393 * dot((pw_1 - _e394), _e396)));
    vec3 rn = (w_19 / vec3(max(length(w_19), 0.0001)));
    n_2 = -(rn);
    vec4 _e409 = q_17;
    uv_6 = fract(_e409.xy);
    vec4 _e413 = q0_;
    vec2 c0_ = floor(_e413.xy);
    vec4 _e416 = q_17;
    vec2 c1_ = floor(_e416.xy);
    if ((c0_.x != c1_.x)) {
        float _e425 = q0_.w;
        local_224 = (_e425 >= 0.0);
    } else {
        local_224 = false;
    }
    bool _e429 = local_224;
    if (_e429) {
        float _e433 = q0_.w;
        float _e435 = q_17.w;
        local_225 = (_e433 < _e435);
    } else {
        local_225 = false;
    }
    bool _e438 = local_225;
    if (_e438) {
        vec3 _e439 = ax_3;
        vec3 _e443 = ax_3;
        n_2 = (-(sign(dot(rd_25, _e439))) * _e443);
        face_1 = 2u;
        float _e447 = q_17.y;
        float _e450 = q_17.z;
        uv_6 = vec2(fract(_e447), fract(_e450));
    } else {
        if ((c0_.y != c1_.y)) {
            float _e459 = q0_.w;
            local_226 = (_e459 >= 0.0);
        } else {
            local_226 = false;
        }
        bool _e463 = local_226;
        if (_e463) {
            float _e467 = q0_.w;
            float _e469 = q_17.w;
            local_227 = (_e467 < _e469);
        } else {
            local_227 = false;
        }
        bool _e472 = local_227;
        if (_e472) {
            vec3 _e473 = ax_3;
            vec3 tg_4 = cross(_e473, rn);
            n_2 = (-(sign(dot(rd_25, tg_4))) * tg_4);
            face_1 = 2u;
            float _e481 = q_17.x;
            float _e484 = q_17.z;
            uv_6 = vec2(fract(_e481), fract(_e484));
        }
    }
    uint k_57 = uint((((int(c1_.y) % 108) + 108) % 108));
    float _e502 = wb_h(uint((int(c1_.x) + 100000)), k_57, 72u);
    blk = ((_e502 < 0.42) ? WB_B_TILES : ((_e502 < 0.7) ? WB_B_DEEPSLATE : WB_B_PBLACK));
    if (!(((k_57 % 9u) == 0u))) {
        local_228 = (_e502 > 0.9);
    } else {
        local_228 = true;
    }
    bool _e525 = local_228;
    if (_e525) {
        blk = WB_B_SCULK;
        mat = WB_M_SCULK;
    } else {
        float _e529 = q_17.w;
        if ((_e529 >= 2.0)) {
            blk = WB_B_DBRICKS;
        }
    }
    float _e533 = hi_1;
    vec3 _e534 = n_2;
    uint _e535 = mat;
    float _e537 = wb_glow;
    float _e539 = wb_sh;
    float _e541 = wb_tsa;
    float _e543 = dir_1;
    vec3 _e544 = pa_4;
    vec3 _e546 = ax_3;
    uint _e550 = blk;
    uint _e551 = face_1;
    vec2 _e552 = uv_6;
    float _e554 = q_17.w;
    vec3 _e563 = n_2;
    return WeHit(_e533, pw_1, _e534, _e535, _e537, ((_e539 - _e541) - (_e543 * dot((pw_1 - _e544), _e546))), _e550, _e551, _e552, (0.5 + (0.17 * _e554)), 1.0, 0.0, (0.8 + (0.3 * _e502)), _e563, 1.0);
}

WeHit we_eye_hit_at(vec3 eo_1, vec3 rd_26, float tmax_7, float t_29, float es_1) {
    float t0_1 = 0.0;
    bool local_229 = false;
    bool local_230 = false;
    bool local_231 = false;
    bool local_232 = false;
    bool local_233 = false;
    bool local_234 = false;
    bool local_235 = false;
    WeHit h_5 = WeHit(0.0, vec3(0.0), vec3(0.0), 0u, 0.0, 0.0, 0u, 0u, vec2(0.0), 0.0, 0.0, 0.0, 0.0, vec3(0.0), 0.0);
    wb_eye_d = 1000000000.0;
    wb_eye_o = eo_1;
    wb_tube = false;
    wb_trd = rd_26;
    float _e14 = we_w(WE_EYE_T);
    float ub_1 = (t_29 - _e14);
    if ((es_1 > -100000000.0)) {
        float _e21 = we_w(WE_EYE_T);
        local_229 = (_e21 > 0.0);
    } else {
        local_229 = false;
    }
    bool _e25 = local_229;
    if (_e25) {
        local_230 = (ub_1 > 0.35);
    } else {
        local_230 = false;
    }
    bool _e31 = local_230;
    if (_e31) {
        float _e35 = we_w(8707u);
        local_231 = (ub_1 < _e35);
    } else {
        local_231 = false;
    }
    bool _e38 = local_231;
    if (_e38) {
        wb_tube = true;
        wb_tm = 600.0;
        WeHit _e43 = wb_miss();
        return _e43;
    }
    if ((es_1 > -100000000.0)) {
        float _e49 = we_w(WE_EYE_T);
        if ((_e49 > 0.0)) {
            float _e54 = wb_tip_t();
            local_233 = (t_29 >= _e54);
        } else {
            local_233 = false;
        }
        bool _e57 = local_233;
        local_232 = !(_e57);
    } else {
        local_232 = false;
    }
    bool _e60 = local_232;
    if (_e60) {
        wb_setup_lite(t_29);
        float _e63 = wb_sh;
        wb_eb = (_e63 - es_1);
        bool _e66 = wb_ok;
        if (_e66) {
            float _e70 = wb_sh;
            local_234 = ((_e70 - es_1) > 61.0);
        } else {
            local_234 = false;
        }
        bool _e75 = local_234;
        if (_e75) {
            float _e79 = wb_sh;
            local_235 = (es_1 > ((_e79 - WE_LEN) + 40.0));
        } else {
            local_235 = false;
        }
        bool _e86 = local_235;
        if (_e86) {
            WeHit _e87 = wb_tube_hit(eo_1, rd_26, tmax_7, es_1);
            bool _e89 = wb_thead;
            if (!(_e89)) {
                wb_tube = true;
                return _e87;
            }
            float _e94 = wb_thd;
            t0_1 = _e94;
            float _e96 = t0_1;
            wb_headonly = (_e96 > 0.0);
        } else {
            wb_eye_d = 0.0;
            wb_headfwd = true;
        }
    }
    float _e103 = t0_1;
    float _e106 = t0_1;
    WeHit _e108 = we_body_hit((eo_1 + (rd_26 * _e103)), rd_26, (tmax_7 - _e106), t_29);
    h_5 = _e108;
    wb_headonly = false;
    wb_headfwd = false;
    float _e115 = h_5.d;
    if ((_e115 < WE_MISS)) {
        float _e120 = h_5.d;
        float _e121 = t0_1;
        h_5.d = (_e120 + _e121);
    }
    WeHit _e123 = h_5;
    return _e123;
}

vec4 we_throat_miss() {
    bool local_236 = false;
    bool local_237 = false;
    bool local_238 = false;
    float _e2 = wb_glow;
    vec3 fogc_1 = (WB_SOUL * (0.45 + (0.5 * _e2)));
    bool _e9 = wb_tube;
    if (_e9) {
        float _e12 = wb_glow;
        float _e19 = wb_tm;
        return vec4((WB_SOUL * (0.06 + (0.12 * _e12))), _e19);
    }
    float _e22 = wb_open;
    float _e24 = wb_gape;
    float o_13 = max(_e22, _e24);
    vec3 _e27 = wb_trd;
    vec3 _e29 = wb_hx;
    float dx_3 = dot(_e27, _e29);
    vec3 _e32 = wb_ho;
    vec3 _e34 = wb_eye_o;
    vec3 _e37 = wb_hx;
    float th_8 = (dot((_e32 - _e34), _e37) / max(dx_3, 0.0001));
    vec3 _e43 = wb_eye_o;
    vec3 _e45 = wb_trd;
    vec3 _e49 = wb_ho;
    vec3 qh = ((_e43 + (_e45 * th_8)) - _e49);
    if ((o_13 > 0.05)) {
        local_236 = (dx_3 > 0.2);
    } else {
        local_236 = false;
    }
    bool _e58 = local_236;
    if (_e58) {
        vec3 _e62 = wb_hx;
        vec3 _e64 = wb_hx;
        local_237 = (length((qh - (_e62 * dot(qh, _e64)))) < (20.0 + (40.0 * o_13)));
    } else {
        local_237 = false;
    }
    bool out_4 = local_237;
    float _e77 = wb_eye_d;
    if ((_e77 < 27.0)) {
        local_238 = !(out_4);
    } else {
        local_238 = false;
    }
    bool _e84 = local_238;
    if (_e84) {
        float _e87 = wb_glow;
        return vec4((WB_SOUL * (0.06 + (0.12 * _e87))), 600.0);
    }
    vec3 _e96 = wb_eye_o;
    vec3 _e98 = we_o;
    if (((_e96 - _e98).y < -6.0)) {
        float _e105 = wb_glow;
        return vec4((WB_SOUL * (0.06 + (0.12 * _e105))), 600.0);
    }
    return vec4(fogc_1, 1000000000.0);
}

vec3 we_throat_glow(float s_14, float t_30) {
    float _e4 = wb_sh;
    float _e6 = wb_band((_e4 - s_14), t_30);
    return (WB_TEAL * (0.06 + (0.55 * _e6)));
}

vec3 we_throat_far(float t_31) {
    wb_setup_lite(t_31);
    float _e3 = wb_glow;
    return (WB_SOUL * (0.06 + (0.12 * _e3)));
}

float we_ellipsoid(vec3 rd_27, vec3 c_26, vec3 r_9) {
    vec3 oc_1 = (-(c_26) / r_9);
    vec3 d_34 = (rd_27 / r_9);
    float a_36 = dot(d_34, d_34);
    float b_40 = dot(oc_1, d_34);
    float cc_3 = (dot(oc_1, oc_1) - 1.0);
    float h_29 = ((b_40 * b_40) - (a_36 * cc_3));
    if ((h_29 < 0.0)) {
        return -1.0;
    }
    return ((-(b_40) - sqrt(h_29)) / a_36);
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
    uint m_33 = uint(_e5);
    if ((m_33 == 0u)) {
        return col_2;
    }
    out_2 = col_2;
    bool loop_init_45 = true;
    while(true) {
        if (!loop_init_45) {
            uint _e63 = k_21;
            k_21 = (_e63 + 1u);
        }
        loop_init_45 = false;
        uint _e18 = k_21;
        if ((_e18 < min(m_33, 64u))) {
        } else {
            break;
        }
        {
            uint _e24 = k_21;
            uint o_14 = (16385u + (4u * _e24));
            float _e27 = we_w(o_14);
            float _e30 = we_w((o_14 + 1u));
            float _e33 = we_w((o_14 + 2u));
            float _e36 = we_w((o_14 + 3u));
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
    uint q_42 = uint(_e67);
    bool loop_init_46 = true;
    while(true) {
        if (!loop_init_46) {
            uint _e96 = k_22;
            k_22 = (_e96 + 1u);
        }
        loop_init_46 = false;
        uint _e73 = k_22;
        if ((_e73 < min(q_42, 64u))) {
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
    vec2 q_43 = fract((p_27 * vec2(0.1031, 0.103)));
    vec2 r_20 = (q_43 + vec2(dot(q_43, (q_43.yx + vec2(33.33)))));
    return fract(((r_20.x + r_20.y) * r_20.x));
}

float wef_vn(vec2 p_28) {
    vec2 i_88 = floor(p_28);
    vec2 f_30 = (p_28 - i_88);
    vec2 u_38 = ((f_30 * f_30) * (vec2(3.0) - (2.0 * f_30)));
    float _e10 = wef_vh(i_88);
    float _e15 = wef_vh((i_88 + vec2(1.0, 0.0)));
    float _e22 = wef_vh((i_88 + vec2(0.0, 1.0)));
    float _e27 = wef_vh((i_88 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_38.x), mix(_e22, _e27, u_38.x), u_38.y);
}

float wef_b(float q2_) {
    float u_39 = max((1.0 - q2_), 0.0);
    return (u_39 * u_39);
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
        vec2 d_35 = (_e15.xz - _e17.xz);
        if ((dot(d_35, d_35) > 1.0)) {
            wef_hd = normalize(d_35);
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
        vec2 d_36 = (x_14 - mc);
        float u_40 = dot(d_36, dir_2);
        float v_18 = ((d_36.x * dir_2.y) - (d_36.y * dir_2.x));
        float _e27 = wef_vn(((x_14 * 0.04) + vec2(0.0, (t_36 * 0.35))));
        float hb_2 = (mh_1 * (0.8 + (0.4 * _e27)));
        float ua_1 = (u_40 / (WE_MOUND_R * ((u_40 > 0.0) ? 0.95 : 1.4)));
        float _e48 = wef_vn(((x_14 * 0.06) + vec2(7.0, 1.0)));
        float va = (v_18 / (WE_MOUND_R * (0.85 + (0.3 * _e48))));
        float _e58 = wef_b(((ua_1 * ua_1) + (va * va)));
        m_4 = _e58;
        float ub_2 = ((u_40 - 32.5) / 13.0);
        float vb = (v_18 / 33.75);
        float _e66 = m_4;
        float _e70 = wef_b(((ub_2 * ub_2) + (vb * vb)));
        m_4 = (_e66 + (0.16 * _e70));
        float us = ((u_40 + 43.75) / 24.0);
        float vs = (v_18 / 15.000001);
        float _e80 = m_4;
        float _e84 = wef_b(((us * us) + (vs * vs)));
        m_4 = (_e80 - (0.2 * _e84));
        float _e88 = m_4;
        lift = ((hb_2 * _e88) * (1.0 + (0.07 * sin(((t_36 * 5.3) - (u_40 * 0.15))))));
    }
    float _e101 = lift;
    float _e103 = wef_dome_lift((x_14 - dc), dh_1, t_36);
    return (_e101 + _e103);
}

float wef_lift(vec2 x_15, float t_37) {
    vec3 _e4 = wef_m.at;
    vec2 _e8 = wef_hd;
    vec3 _e11 = wef_m.dome_at;
    float _e14 = wef_lift_at(x_15, _e4.xz, 0.0, _e8, _e11.xz, 0.0, t_37);
    return (0.0 * _e14);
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
    float ang_10 = atan(x_16.y, x_16.x);
    float _e32 = wef_vn((x_16 * 0.11));
    float _e38 = wef_vn(((x_16 * 0.11) + vec2(5.0)));
    vec2 q_44 = (vec2((r_21 / 7.5), ((ang_10 * max(r_21, 6.0)) / 10.0)) + (vec2(_e32, _e38) * 0.8));
    vec2 i_90 = floor(q_44);
    vec2 f_31 = (q_44 - i_90);
    bool loop_init_47 = true;
    while(true) {
        if (!loop_init_47) {
            int _e88 = a_18;
            a_18 = (_e88 + 1);
        }
        loop_init_47 = false;
        int _e51 = a_18;
        if ((_e51 <= 1)) {
        } else {
            break;
        }
        {
            b_22 = -1;
            bool loop_init_48 = true;
            while(true) {
                if (!loop_init_48) {
                    int _e85 = b_22;
                    b_22 = (_e85 + 1);
                }
                loop_init_48 = false;
                int _e56 = b_22;
                if ((_e56 <= 1)) {
                } else {
                    break;
                }
                {
                    int _e59 = a_18;
                    int _e61 = b_22;
                    vec2 o_15 = vec2(float(_e59), float(_e61));
                    float _e65 = wef_vh((i_90 + o_15));
                    float _e70 = wef_vh(((i_90 + o_15) + vec2(17.0)));
                    vec2 pt_1 = (((o_15 + (vec2(_e65, _e70) * 0.8)) + vec2(0.1)) - f_31);
                    float dd_7 = dot(pt_1, pt_1);
                    float _e80 = d1_;
                    if ((dd_7 < _e80)) {
                        float _e82 = d1_;
                        d2_ = _e82;
                        d1_ = dd_7;
                    } else {
                        float _e83 = d2_;
                        if ((dd_7 < _e83)) {
                            d2_ = dd_7;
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
    float w_20 = (0.06 + ((0.3 * open) * (0.6 + (0.8 * _e102))));
    float core_3 = (smoothstep(w_20, (w_20 * 0.25), e_17) * open);
    float lips = (exp((-(e_17) / (0.3 + (0.5 * open)))) * open);
    return vec2(core_3, lips);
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
    vec3 sun_8 = _e2.xyz;
    float day_3 = clamp(((sun_8.y * 2.5) + 0.35), 0.0, 1.0);
    float sun_up = smoothstep(-0.12, 0.06, sun_8.y);
    float warm_1 = ((1.0 - smoothstep(0.02, 0.4, sun_8.y)) * smoothstep(-0.2, -0.02, sun_8.y));
    float moon = smoothstep(-0.02, -0.2, sun_8.y);
    vec3 L_5 = normalize((((sun_8.y > -0.04) ? sun_8 : -(sun_8)) + vec3(0.0, 0.03, 0.0)));
    vec4 _e42 = _group_0_binding_4_fs.sky_color;
    vec3 _e44 = srgb_to_linear(_e42.xyz);
    skyl = _e44;
    bool loop_init_49 = true;
    while(true) {
        if (!loop_init_49) {
            int _e74 = s_15;
            s_15 = (_e74 + 1);
        }
        loop_init_49 = false;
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
    vec3 sunc_1 = ((mix(vec3(1.3, 1.2, 1.04), mix(vec3(1.5, 0.68, 0.3), vec3(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun_8.y)), warm_1) * sun_up) + (vec3(0.07, 0.09, 0.14) * moon));
    vec3 _e121 = skyl;
    vec3 haze_3 = mix(vec3(0.02, 0.025, 0.04), (_e121 * 1.05), day_3);
    vec3 sund = mix(vec3(dot(sunc_1, vec3(0.2126, 0.7152, 0.0722))), sunc_1, 0.35);
    vec4 _e135 = _group_0_binding_4_fs.fog_color;
    vec3 _e137 = srgb_to_linear(_e135.xyz);
    return WefLight(_e137, sund, amb_1, haze_3, L_5, day_3);
}

float wef_fog(float t_39) {
    float _e4 = _group_0_binding_4_fs.view_params.z;
    float R_5 = max(_e4, 64.0);
    float u_41 = clamp(((t_39 - (0.4 * R_5)) / (1.0 * R_5)), 0.0, 1.0);
    return (((u_41 * u_41) * (3.0 - (2.0 * u_41))) * 0.9);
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
    vec2 f_32 = ((xz - vec2(_e25, _e28)) / vec2(cell_2));
    vec2 fc_1 = clamp(f_32, vec2(0.0), vec2((_e2 - 1.001), (_e5 - 1.001)));
    uvec2 i0_ = uvec2(floor(fc_1));
    vec2 u_42 = (fc_1 - floor(fc_1));
    uint w0_1 = (((2064u + 8u) + (i0_.y * uint(_e2))) + i0_.x);
    float _e53 = we_w(w0_1);
    float _e56 = we_w((w0_1 + 1u));
    float _e59 = we_w((w0_1 + uint(_e2)));
    float _e64 = we_w(((w0_1 + uint(_e2)) + 1u));
    float g_11 = mix(mix(_e53, _e56, u_42.x), mix(_e59, _e64, u_42.x), u_42.y);
    float out_5 = max(max(-(f_32.x), (f_32.x - (_e2 - 1.0))), max(-(f_32.y), (f_32.y - (_e5 - 1.0))));
    return vec2(g_11, (1.0 - smoothstep(0.0, 3.0, out_5)));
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
    bool loop_init_50 = true;
    while(true) {
        if (!loop_init_50) {
            int _e92 = i_57;
            i_57 = (_e92 + 1);
        }
        loop_init_50 = false;
        int _e11 = i_57;
        if ((_e11 < 4)) {
        } else {
            break;
        }
        {
            vec3 _e15 = we_o;
            float _e17 = g_1;
            vec3 q_45 = (_e15 + vec3(xz_1.x, _e17, xz_1.y));
            vec3 _e21 = project_rel(q_45);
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
            float lq = length(q_45);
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

float wef_ground(vec2 xz_2, float base_4) {
    float g_2 = 0.0;
    float gs = 0.0;
    float ws = 0.0;
    int k_23 = 0;
    vec2 _e2 = wef_hf(xz_2);
    g_2 = base_4;
    wef_landw = 1.0;
    if ((_e2.y > 0.99)) {
        g_2 = _e2.x;
    } else {
        vec2 c_48 = ((xz_2 / vec2(10.0)) - vec2(0.5));
        vec2 i_91 = floor(c_48);
        vec2 f_33 = (c_48 - i_91);
        vec2 u_43 = ((f_33 * f_33) * (vec2(3.0) - (2.0 * f_33)));
        bool loop_init_51 = true;
        while(true) {
            if (!loop_init_51) {
                int _e70 = k_23;
                k_23 = (_e70 + 1);
            }
            loop_init_51 = false;
            int _e31 = k_23;
            if ((_e31 < 4)) {
            } else {
                break;
            }
            {
                int _e34 = k_23;
                int _e38 = k_23;
                vec2 o_16 = vec2(float((_e34 & 1)), float((_e38 >> 1u)));
                float _e49 = wef_ssg((((i_91 + o_16) + vec2(0.5)) * 10.0), base_4);
                float wk = (mix((1.0 - u_43.x), u_43.x, o_16.x) * mix((1.0 - u_43.y), u_43.y, o_16.y));
                if ((_e49 > -10000.0)) {
                    float _e65 = gs;
                    gs = (_e65 + (_e49 * wk));
                    float _e68 = ws;
                    ws = (_e68 + wk);
                }
            }
        }
        float _e74 = ws;
        wef_landw = smoothstep(0.15, 0.85, _e74);
        float _e78 = gs;
        float _e79 = ws;
        float _e83 = ws;
        g_2 = ((_e83 > 0.001) ? (_e78 / max(_e79, 0.0001)) : base_4);
        float _e87 = g_2;
        g_2 = mix(_e87, _e2.x, _e2.y);
    }
    float _e91 = g_2;
    return _e91;
}

float wef_dome(vec3 p_29) {
    float hmax = 0.0;
    uint c_27 = 0u;
    vec3 b_41 = floor((p_29 - vec3(0.5)));
    bool loop_init_52 = true;
    while(true) {
        if (!loop_init_52) {
            uint _e83 = c_27;
            c_27 = (_e83 + 1u);
        }
        loop_init_52 = false;
        uint _e9 = c_27;
        if ((_e9 < 8u)) {
        } else {
            break;
        }
        {
            uint _e12 = c_27;
            uint _e16 = c_27;
            uint _e22 = c_27;
            vec3 o_17 = vec3(float((_e12 & 1u)), float(((_e16 >> 1u) & 1u)), float((_e22 >> 2u)));
            vec3 cell_3 = (b_41 + o_17);
            uvec3 q_46 = uvec3(ivec3(cell_3));
            uint _e35 = pcg((q_46.z + 119u));
            uint _e37 = pcg((q_46.y ^ _e35));
            uint _e39 = pcg((q_46.x ^ _e37));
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
    vec2 d_37 = vec2((r_10 - cr), (h_13 - ch));
    float a_37 = (ang_5 * exp((-(dot(d_37, d_37)) / (rad * rad))));
    float c_49 = cos(a_37);
    float s_34 = sin(a_37);
    return vec2(((cr + (d_37.x * c_49)) - (d_37.y * s_34)), ((ch + (d_37.x * s_34)) + (d_37.y * c_49)));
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

vec4 wef_hk4_(uint k_25, uint q_18) {
    uint a_38 = ((75024u + (464u * k_25)) + q_18);
    vec4 _e7 = wep_v4_(a_38);
    vec4 _e10 = wep_v4_((a_38 + WEP_HKS));
    float _e12 = wef_hkf;
    return mix(_e7, _e10, _e12);
}

float wef_hk1_(uint k_26, uint q_19) {
    uint a_39 = ((75024u + (464u * k_26)) + q_19);
    float _e7 = wep_f(a_39);
    float _e10 = wep_f((a_39 + WEP_HKS));
    float _e12 = wef_hkf;
    return mix(_e7, _e10, _e12);
}

vec4 wef_gpuf(uint k_27, uint m_5) {
    bool _e3 = wef_tab;
    if (_e3) {
        vec4 _e6 = wef_hk4_(k_27, (9u * m_5));
        return _e6;
    }
    vec4 _e9 = wef_puf[m_5];
    return _e9;
}

vec4 wef_gpax(uint k_28, uint m_6) {
    bool _e3 = wef_tab;
    if (_e3) {
        vec4 _e8 = wef_hk4_(k_28, ((9u * m_6) + 4u));
        return _e8;
    }
    vec4 _e11 = wef_pax[m_6];
    return _e11;
}

float wef_gplife(uint k_29, uint m_7) {
    bool _e3 = wef_tab;
    if (_e3) {
        float _e8 = wef_hk1_(k_29, ((9u * m_7) + 8u));
        return _e8;
    }
    float _e11 = wef_plife[m_7];
    return _e11;
}

vec4 wef_gcl(uint k_30, uint m_8) {
    bool _e3 = wef_tab;
    if (_e3) {
        vec4 _e8 = wef_hk4_(k_30, (90u + (9u * m_8)));
        return _e8;
    }
    vec4 _e11 = wef_cl[m_8];
    return _e11;
}

vec4 wef_gct(uint k_31, uint m_9) {
    bool _e3 = wef_tab;
    if (_e3) {
        vec4 _e8 = wef_hk4_(k_31, (94u + (9u * m_9)));
        return _e8;
    }
    vec4 _e11 = wef_ct[m_9];
    return _e11;
}

float wef_gctl(uint k_32, uint m_10) {
    bool _e3 = wef_tab;
    if (_e3) {
        float _e8 = wef_hk1_(k_32, (98u + (9u * m_10)));
        return _e8;
    }
    float _e11 = wef_ctl[m_10];
    return _e11;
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
    float rc_3 = ((46.0 + ((26.0 * S) * (1.0 - exp((-(ab) / 1.6))))) + (1.5 * ab));
    float hc_6 = ((S * (8.0 + (66.0 * (1.0 - exp((-(ab) / 1.5)))))) * (1.0 - (0.35 * smoothstep(6.0, 18.0, ab))));
    float tube = ((S * (10.0 + (24.0 * (1.0 - exp((-(ab) / 1.3)))))) + (1.1 * ab));
    return vec4(rf, rc_3, hc_6, tube);
}

vec4 wef_splash(float ai, float S_1) {
    float tt_2 = max((ai - 0.12), 0.0);
    float top_5 = max((((S_1 * 230.0) * (1.0 - exp((-(tt_2) / 0.6)))) - ((9.0 * max((tt_2 - 2.6), 0.0)) * max((tt_2 - 2.6), 0.0))), 0.0);
    float rf_1 = (45.0 + ((310.0 * S_1) * (1.0 - exp((-(ai) / 1.8)))));
    float rc_4 = (51.0 - (8.0 * smoothstep(0.0, 5.0, ai)));
    float wid_2 = ((10.0 + (2.2 * min(ai, 6.0))) + (0.5 * max((ai - 6.0), 0.0)));
    return vec4(top_5, rf_1, rc_4, wid_2);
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
        uint a_40 = (75024u + (464u * k_33));
        float _e45 = wep_f(20481u);
        float _e48 = wep_f(20486u);
        float f_34 = clamp(((t_40 - _e45) / _e48), 0.0, 1.0);
        float _e55 = wep_f((a_40 + 220u));
        float _e58 = wep_f((a_40 + 221u));
        float _e64 = wep_f(((a_40 + WEP_HKS) + 220u));
        float _e69 = wep_f(((a_40 + WEP_HKS) + 221u));
        rr = mix(vec2(_e55, _e58), vec2(_e64, _e69), f_34);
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

WefHk wef_hk(uint k_35, float t_41) {
    WefHk o_4 = WefHk(vec3(0.0), 0u, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, vec2(0.0), 0.0, 0.0);
    bool local_259 = false;
    bool local_260 = false;
    bool local_261 = false;
    bool local_262 = false;
    uint m_11 = 0u;
    bool local_263 = false;
    bool local_264 = false;
    bool local_265 = false;
    bool local_266 = false;
    uint m_12 = 0u;
    bool local_267 = false;
    vec3 _e4 = wef_knot(k_35);
    o_4.H = _e4;
    o_4.k = k_35;
    float _e7 = wef_tb(k_35);
    o_4.ab = (t_41 - _e7);
    float _e10 = wef_ti(k_35);
    o_4.ai = (t_41 - _e10);
    bool bh_1 = ((k_35 & 1u) == 1u);
    float _e19 = wef_m.dome;
    if (!(bh_1)) {
        vec3 _e27 = wef_m.dome_at;
        vec3 _e30 = o_4.H;
        local_259 = (length((_e27.xz - _e30.xz)) < 4.0);
    } else {
        local_259 = false;
    }
    bool _e37 = local_259;
    o_4.dome = (_e37 ? (_e19 / WE_DOME_H) : 0.0);
    float _e41 = wef_fade(t_41);
    o_4.fade = _e41;
    wef_tab = false;
    bool _e44 = wep_nev_ok();
    if (_e44) {
        uint _e48 = md_at(20488u);
        local_260 = (_e48 == 1u);
    } else {
        local_260 = false;
    }
    bool _e52 = local_260;
    if (_e52) {
        local_261 = (k_35 < 12u);
    } else {
        local_261 = false;
    }
    bool _e58 = local_261;
    if (_e58) {
        wef_tab = true;
        float _e63 = wep_f(20481u);
        float _e66 = wep_f(20486u);
        wef_hkf = clamp(((t_41 - _e63) / _e66), 0.0, 1.0);
        uint a_41 = (75024u + (464u * k_35));
        uint b_42 = (a_41 + WEP_HKS);
        float _e80 = wep_f((a_41 + 216u));
        float _e83 = wep_f((a_41 + 217u));
        float _e87 = wep_f((b_42 + 216u));
        float _e90 = wep_f((b_42 + 217u));
        wef_pmax = max(vec2(_e80, _e83), vec2(_e87, _e90));
        float _e96 = wep_f((a_41 + 218u));
        float _e99 = wep_f((a_41 + 219u));
        float _e103 = wep_f((b_42 + 218u));
        float _e106 = wep_f((b_42 + 219u));
        wef_cmax = max(vec2(_e96, _e99), vec2(_e103, _e106));
        vec2 _e110 = wef_hole_reach(k_35, t_41);
        o_4.reach = _e110;
        float _e113 = wef_hk1_(k_35, 222u);
        o_4.climb = _e113;
        float _e117 = wep_f((a_41 + 223u));
        o_4.tout = _e117;
        float _e121 = wep_f((a_41 + 224u));
        o_4.tin = _e121;
        float _e125 = wep_f((a_41 + 225u));
        o_4.sb = _e125;
        float _e129 = wep_f((a_41 + 226u));
        o_4.bs = _e129;
        WefHk _e130 = o_4;
        return _e130;
    }
    float _e132 = wef_sb(k_35);
    o_4.sb = _e132;
    float _e134 = wef_bs(k_35);
    o_4.bs = (bh_1 ? _e134 : 1.0);
    float _e138 = wef_tail_out(k_35);
    o_4.tout = (bh_1 ? -10000.0 : _e138);
    float _e142 = wef_tail_in(k_35);
    o_4.tin = (bh_1 ? _e142 : -10000.0);
    o_4.climb = 0.0;
    float _e148 = o_4.ab;
    if ((_e148 > 0.3)) {
        float _e154 = o_4.tout;
        local_262 = (t_41 < (_e154 + 1.0));
    } else {
        local_262 = false;
    }
    bool _e159 = local_262;
    if (_e159) {
        float _e161 = we_head(t_41);
        float _e164 = we_arch_s0_((k_35 / 2u));
        o_4.climb = min(max((_e161 - _e164), 0.0), 90.0);
    }
    vec2 _e171 = wef_hole_reach(k_35, t_41);
    o_4.reach = _e171;
    wef_cmax = vec2(0.0, -1000000000.0);
    bool loop_init_53 = true;
    while(true) {
        if (!loop_init_53) {
            uint _e349 = m_11;
            m_11 = (_e349 + 1u);
        }
        loop_init_53 = false;
        uint _e178 = m_11;
        if ((_e178 < WEF_NC)) {
        } else {
            break;
        }
        {
            uint _e182 = m_11;
            wef_cl[_e182] = vec4(0.0);
            float _e187 = o_4.ai;
            uint _e188 = m_11;
            float _e190 = wef_ph(_e188, k_35, 61u);
            float tau_6 = (_e187 - (0.1 + (0.35 * _e190)));
            if (!(((k_35 & 1u) == 0u))) {
                local_263 = (tau_6 <= 0.0);
            } else {
                local_263 = true;
            }
            bool _e206 = local_263;
            if (!(_e206)) {
                float _e211 = o_4.ai;
                local_264 = (_e211 > 10.0);
            } else {
                local_264 = true;
            }
            bool _e215 = local_264;
            if (_e215) {
                continue;
            }
            uint _e216 = m_11;
            uint _e218 = m_11;
            float _e220 = wef_ph(_e218, k_35, 62u);
            float th_9 = ((((float(_e216) + (0.6 * _e220)) / 14.0) * 6.2831855) + (0.7 * float(k_35)));
            vec3 dir_4 = vec3(cos(th_9), 0.0, sin(th_9));
            vec3 p0_4 = ((dir_4 * 37.0) + vec3(0.0, 2.0, 0.0));
            uint _e243 = m_11;
            float _e245 = wef_ph(_e243, k_35, 63u);
            float _e252 = o_4.bs;
            uint _e253 = m_11;
            float _e255 = wef_ph(_e253, k_35, 64u);
            vec3 v0_3 = ((dir_4 * (18.0 + (26.0 * _e245))) + vec3(0.0, (_e252 * (60.0 + (60.0 * _e255))), 0.0));
            vec3 _e267 = wef_fly(p0_4, v0_3, tau_6, 0.08, 24.0);
            vec3 _e274 = wef_fly(p0_4, v0_3, max((tau_6 - 0.45), 0.0), 0.08, 24.0);
            float _e276 = o_4.bs;
            uint _e277 = m_11;
            float _e279 = wef_ph(_e277, k_35, 65u);
            float rad_1 = (((_e276 * (5.0 + (5.0 * _e279))) * (0.5 + (0.5 * smoothstep(0.0, 0.3, tau_6)))) + (0.8 * tau_6));
            uint _e297 = m_11;
            vec3 _e300 = o_4.H;
            wef_cl[_e297] = vec4((_e300 + _e267), rad_1);
            uint _e304 = m_11;
            vec3 _e307 = o_4.H;
            wef_ct[_e304] = vec4((_e307 + _e274), ((rad_1 * 1.5) + 1.0));
            uint _e315 = m_11;
            wef_ctl[_e315] = (smoothstep(-8.0, 2.0, _e267.y) * exp((-(max((tau_6 - 3.0), 0.0)) / 2.0)));
            float rr_6 = (max(length(_e267.xz), length(_e274.xz)) + (rad_1 * 2.0));
            vec2 _e340 = wef_cmax;
            wef_cmax = max(_e340, vec2(rr_6, (max(_e267.y, _e274.y) + (rad_1 * 2.0))));
        }
    }
    wef_pmax = vec2(0.0, -1000000000.0);
    float _e357 = o_4.ai;
    if ((_e357 > 0.0)) {
        float _e363 = o_4.ab;
        if (!((_e363 <= 0.0))) {
            float _e370 = o_4.ai;
            float _e372 = o_4.ab;
            local_266 = (_e370 < _e372);
        } else {
            local_266 = true;
        }
        bool _e375 = local_266;
        local_265 = _e375;
    } else {
        local_265 = false;
    }
    bool bite = local_265;
    float _e379 = o_4.ab;
    float _e381 = o_4.ai;
    float a0_3 = (bite ? (_e381 - 0.15) : _e379);
    float _e386 = o_4.sb;
    float _e388 = o_4.bs;
    float S_2 = (bite ? (1.1 * _e388) : _e386);
    bool loop_init_54 = true;
    while(true) {
        if (!loop_init_54) {
            uint _e561 = m_12;
            m_12 = (_e561 + 1u);
        }
        loop_init_54 = false;
        uint _e394 = m_12;
        if ((_e394 < WEF_NP)) {
        } else {
            break;
        }
        {
            uint _e398 = m_12;
            wef_puf[_e398] = vec4(0.0);
            uint _e405 = m_12;
            float _e407 = wef_ph(_e405, k_35, 51u);
            float a_42 = (a0_3 - (0.04 + ((bite ? 0.8 : 1.3) * pow(_e407, 1.5))));
            if (!((a_42 <= 0.0))) {
                local_267 = (a0_3 > 12.0);
            } else {
                local_267 = true;
            }
            bool _e422 = local_267;
            if (_e422) {
                continue;
            }
            uint _e423 = m_12;
            uint _e425 = m_12;
            float _e427 = wef_ph(_e425, k_35, 52u);
            float th_10 = ((((float(_e423) + (0.6 * _e427)) / 10.0) * 6.2831855) + float(k_35));
            vec3 dir_5 = vec3(cos(th_10), 0.0, sin(th_10));
            uint _e441 = m_12;
            float _e443 = wef_ph(_e441, k_35, 53u);
            float top_6 = (S_2 * (16.0 + (34.0 * _e443)));
            float y_4 = ((top_6 * (1.0 - exp((-(a_42) / 1.3)))) - (1.4 * max((a_42 - 6.0), 0.0)));
            uint _e464 = m_12;
            float _e466 = wef_ph(_e464, k_35, 54u);
            float rr_7 = (((40.0 + (16.0 * _e466)) + ((bite ? 24.0 : 12.0) * (1.0 - exp((-(a_42) / 2.0))))) + (2.5 * a_42));
            float rad_2 = min(((S_2 * (5.0 + (10.0 * (1.0 - exp((-(a_42) / 1.2)))))) + (0.6 * a_42)), 16.0);
            uint _e501 = m_12;
            vec3 _e504 = o_4.H;
            wef_puf[_e501] = vec4(((_e504 + (dir_5 * rr_7)) + vec3(0.0, max(y_4, (rad_2 * 0.4)), 0.0)), rad_2);
            uint _e516 = m_12;
            wef_pax[_e516] = vec4(vec3(-(dir_5.z), 0.0, dir_5.x), (-1.6 * (1.0 - exp((-(a_42) / 2.2)))));
            uint _e533 = m_12;
            wef_plife[_e533] = (smoothstep(0.0, 0.25, a_42) * exp((-(max((a_42 - 2.0), 0.0)) / 2.2)));
            vec2 _e549 = wef_pmax;
            wef_pmax = max(_e549, vec2((rr_7 + (rad_2 * 1.4)), (max(y_4, (rad_2 * 0.4)) + (rad_2 * 1.4))));
        }
    }
    WefHk _e564 = o_4;
    return _e564;
}

vec3 wef_rot(vec3 v_10, vec3 ax_4, float an) {
    float c_50 = cos(an);
    float s_35 = sin(an);
    return (((v_10 * c_50) + (cross(ax_4, v_10) * s_35)) + ((ax_4 * dot(ax_4, v_10)) * (1.0 - c_50)));
}

vec4 wef_hole_dust(vec3 p_31, WefHk hk, float t_42, float g0_, bool lite) {
    bool local_268 = false;
    float den = 0.0;
    float keep = 0.0;
    float grey = 0.0;
    float dark = 0.0;
    bool local_269 = false;
    bool local_270 = false;
    bool local_271 = false;
    bool local_272 = false;
    float b2_ = 0.45;
    bool local_273 = false;
    bool local_274 = false;
    bool local_275 = false;
    bool local_276 = false;
    bool local_277 = false;
    bool local_278 = false;
    bool local_279 = false;
    float f_9 = 1000000000.0;
    uint near = 0u;
    vec3 dv_1 = vec3(0.0);
    float nd = 1000000000.0;
    uint m_13 = 0u;
    vec3 dv_2 = vec3(0.0);
    bool local_280 = false;
    float b2_1 = 0.45;
    bool local_281 = false;
    bool local_282 = false;
    bool local_283 = false;
    bool local_284 = false;
    bool local_285 = false;
    bool local_286 = false;
    bool local_287 = false;
    bool local_288 = false;
    bool local_289 = false;
    bool local_290 = false;
    bool local_291 = false;
    float f_10 = 1000000000.0;
    uint near_1 = 0u;
    float nu = 0.0;
    uint m_14 = 0u;
    bool local_292 = false;
    bool local_293 = false;
    float m2_1 = 0.45;
    bool local_294 = false;
    bool local_295 = false;
    bool local_296 = false;
    bool local_297 = false;
    bool local_298 = false;
    bool local_299 = false;
    bool local_300 = false;
    bool local_301 = false;
    bool local_302 = false;
    float dsum = 0.0;
    bool local_303 = false;
    vec3 H_3 = hk.H;
    uint k_58 = hk.k;
    vec3 q_47 = (p_31 - H_3);
    float r_22 = length(q_47.xz);
    float inhole = smoothstep(48.0, 38.0, r_22);
    float g_12 = mix(g0_, H_3.y, smoothstep(56.0, 40.0, r_22));
    float h_30 = (p_31.y - g_12);
    if (!((h_30 < (-4.0 - (30.0 * inhole))))) {
        local_268 = (h_30 > 260.0);
    } else {
        local_268 = true;
    }
    bool _e31 = local_268;
    if (_e31) {
        return vec4(0.0, h_30, 0.0, 0.0);
    }
    vec3 w_21 = (p_31 + vec3((float(k_58) * 71.0), 0.0, (float(k_58) * 37.0)));
    vec2 cs_5 = (q_47.xz / vec2(max(r_22, 0.001)));
    float ab_7 = hk.ab;
    if ((ab_7 > 0.0)) {
        local_269 = (ab_7 < WEF_LIFE);
    } else {
        local_269 = false;
    }
    bool _e66 = local_269;
    if (_e66) {
        float S_3 = hk.sb;
        vec4 _e68 = wef_boil(ab_7, S_3);
        if ((ab_7 < 2.0)) {
            float rb_1 = (38.0 + ((95.0 * S_3) * (1.0 - exp((-(ab_7) / 0.3)))));
            float hb_3 = ((S_3 * (6.0 + (14.0 * (1.0 - exp((-(ab_7) / 0.2)))))) * (1.0 - (0.6 * clamp(((r_22 - WE_R) / 110.0), 0.0, 1.0))));
            if ((r_22 < (rb_1 + 18.0))) {
                local_270 = (h_30 < (hb_3 * 1.6));
            } else {
                local_270 = false;
            }
            bool _e112 = local_270;
            if (_e112) {
                vec3 _e122 = wef_turn(0, ((w_21 * 0.14285715) + vec3(0.0, (-2.0 * ab_7), 0.0)));
                float _e123 = wef_dome(_e122);
                float top_7 = (hb_3 * (0.25 + (0.95 * _e123)));
                float sheet = ((smoothstep((rb_1 + 12.0), (rb_1 - 6.0), (r_22 + ((_e123 - 0.5) * 20.0))) * clamp(((top_7 - h_30) / 2.5), 0.0, 1.0)) * smoothstep((-4.0 - (20.0 * inhole)), 0.0, h_30));
                float bd_4 = (((0.12 * S_3) * exp((-(ab_7) / 0.45))) * sheet);
                float _e159 = den;
                den = (_e159 + bd_4);
                float _e161 = dark;
                dark = (_e161 + (0.7 * bd_4));
            }
        }
        float hw0_ = ((S_3 * (5.0 + (7.0 * exp((-(max((_e68.x - r_22), 0.0)) / 30.0))))) + (0.25 * ab_7));
        if ((r_22 < (_e68.x + 30.0))) {
            local_271 = (h_30 < ((hw0_ * 2.2) + 4.0));
        } else {
            local_271 = false;
        }
        bool _e193 = local_271;
        if (_e193) {
            local_272 = (ab_7 > 0.4);
        } else {
            local_272 = false;
        }
        bool _e199 = local_272;
        if (_e199) {
            vec2 _e217 = wef_roll(r_22, h_30, (_e68.x - (0.45 * hw0_)), (0.35 * hw0_), ((-1.3 * ab_7) / (1.0 + (0.25 * ab_7))), ((0.6 * hw0_) + 4.0));
            vec3 wq = ((vec3((cs_5.x * _e217.x), _e217.y, (cs_5.y * _e217.x)) + H_3) + vec3((float(k_58) * 71.0), 0.0, 0.0));
            float sc_2 = (1.0 / (9.0 + (0.9 * ab_7)));
            vec3 wl = ((w_21 - (vec3(cs_5.x, 0.0, cs_5.y) * (0.5 * (_e68.x - WE_R)))) - vec3(0.0, (0.6 * ab_7), 0.0));
            vec3 _e259 = wef_turn(0, (wl * sc_2));
            float _e260 = wef_dome(_e259);
            float _e275 = wef_vn(((vec2((cs_5.x * r_22), (cs_5.y * r_22)) * 0.022222223) + vec2((float(k_58) * 3.0), (0.03 * ab_7))));
            float top0_ = ((hw0_ * (0.55 + (0.6 * _e275))) * (0.55 + (0.6 * _e260)));
            float s0_3 = ((_e68.x - r_22) + (((_e260 - 0.5) * 24.0) * S_3));
            if (!(lite)) {
                if (!((abs((top0_ - h_30)) < (0.35 * hw0_)))) {
                    local_274 = (abs(s0_3) < 12.0);
                } else {
                    local_274 = true;
                }
                bool _e311 = local_274;
                local_273 = _e311;
            } else {
                local_273 = false;
            }
            bool _e313 = local_273;
            if (_e313) {
                vec3 _e323 = wef_turn(1, (((wl * sc_2) * 2.6) + vec3(3.0, 0.0, 1.0)));
                float _e324 = wef_dome(_e323);
                b2_ = _e324;
            }
            float _e325 = b2_;
            float s_36 = ((s0_3 + ((_e325 - 0.45) * 16.0)) + ((_e275 - 0.5) * 20.0));
            float head_1 = (1.0 + (0.35 * exp(((-((s_36 - (0.4 * hw0_))) * (s_36 - (0.4 * hw0_))) / ((hw0_ * hw0_) + 30.0)))));
            float _e363 = b2_;
            float top_8 = (((hw0_ * head_1) * (0.55 + (0.6 * _e275))) * ((0.55 + (0.6 * _e260)) + (0.3 * (_e363 - 0.45))));
            if (!(lite)) {
                float _e376 = b2_;
                wef_crease = clamp(((0.4 + (0.55 * _e260)) + (0.25 * (_e376 - 0.45))), 0.0, 1.0);
            }
            float inside_1 = (((clamp(((top_8 - h_30) / (1.0 + (0.12 * hw0_))), 0.0, 1.0) * clamp((s_36 / 5.0), 0.0, 1.0)) * smoothstep((-4.0 - (20.0 * inhole)), 0.0, h_30)) * smoothstep(0.4, 2.0, ab_7));
            float life = ((0.75 * exp((-(ab_7) / 3.0))) + (0.15 * exp((-(ab_7) / 8.0))));
            float _e418 = den;
            den = (_e418 + (((0.3 * S_3) * inside_1) * life));
        }
        if (!(lite)) {
            if ((ab_7 < 6.0)) {
                local_275 = (r_22 < (46.0 + (18.0 * ab_7)));
            } else {
                local_275 = false;
            }
            bool _e435 = local_275;
            if (_e435) {
                float hc_7 = (((S_3 * 120.0) * (1.0 - exp((-(ab_7) / 0.45)))) - ((16.0 * max((ab_7 - 1.3), 0.0)) * max((ab_7 - 1.3), 0.0)));
                if ((h_30 < hc_7)) {
                    float shell = (exp((-(max(((r_22 - WE_R) - 1.0), 0.0)) / (3.0 + (5.0 * ab_7)))) * smoothstep(28.0, WE_R, r_22));
                    vec3 _e495 = wef_turn(1, ((vec3((cs_5.x * WE_R), (h_30 - (40.0 * ab_7)), (cs_5.y * WE_R)) * 0.11111111) + vec3((float(k_58) * 9.0), 0.0, 0.0)));
                    float _e496 = wef_dome(_e495);
                    float dd_8 = (((((0.22 * S_3) * shell) * smoothstep(max(hc_7, 0.0), (max(hc_7, 0.0) * 0.4), h_30)) * exp((-(ab_7) / 1.4))) * smoothstep(0.35, 0.75, _e496));
                    float _e517 = keep;
                    keep = (_e517 + dd_8);
                    float _e519 = dark;
                    dark = (_e519 + dd_8);
                }
            }
            if ((hk.climb > 0.0)) {
                local_276 = (r_22 < 44.0);
            } else {
                local_276 = false;
            }
            bool _e529 = local_276;
            if (_e529) {
                local_277 = (r_22 > 32.0);
            } else {
                local_277 = false;
            }
            bool _e535 = local_277;
            if (_e535) {
                local_278 = (h_30 < hk.climb);
            } else {
                local_278 = false;
            }
            bool _e541 = local_278;
            if (_e541) {
                float shell_1 = (smoothstep(32.0, 35.0, r_22) * smoothstep(44.0, 36.0, r_22));
                vec3 _e571 = wef_turn(2, ((vec3((cs_5.x * WE_R), ((h_30 + (30.0 * ab_7)) * 0.6), (cs_5.y * WE_R)) * 0.2) + vec3((float(k_58) * 5.0), 0.0, 0.0)));
                float _e572 = wef_dome(_e571);
                float pour = ((exp((-((ab_7 - 0.3)) / 4.0)) + 0.3) * smoothstep((hk.tout + 1.0), (hk.tout - 1.0), t_42));
                float dd_9 = (((((0.55 * S_3) * shell_1) * smoothstep(hk.climb, (hk.climb * 0.55), h_30)) * smoothstep(0.5, 0.72, ((_e572 * 0.75) + (0.5 * 0.25)))) * pour);
                float _e609 = keep;
                keep = (_e609 + dd_9);
                float _e611 = dark;
                dark = (_e611 + dd_9);
            }
        }
        float _e613 = grey;
        grey = (_e613 + (0.2 * exp((-(ab_7) / 3.0))));
    }
    float _e623 = wef_pmax.y;
    if ((h_30 < _e623)) {
        float _e629 = wef_pmax.x;
        local_279 = (r_22 < _e629);
    } else {
        local_279 = false;
    }
    bool _e632 = local_279;
    if (_e632) {
        uint _e636 = wef_pni;
        near = _e636;
        if (lite) {
            uint _e638 = near;
            vec4 _e639 = wef_gpuf(k_58, _e638);
            dv_1 = (p_31 - _e639.xyz);
            float _e645 = dv_1.y;
            float _e647 = dv_1.y;
            dv_1.y = (_e645 / ((_e647 < 0.0) ? 1.6 : 1.0));
            vec3 _e654 = dv_1;
            f_9 = ((_e639.w > 0.0) ? (length(_e654) - _e639.w) : 1000000000.0);
        } else {
            bool loop_init_55 = true;
            while(true) {
                if (!loop_init_55) {
                    uint _e713 = m_13;
                    m_13 = (_e713 + 1u);
                }
                loop_init_55 = false;
                uint _e667 = m_13;
                if ((_e667 < WEF_NP)) {
                } else {
                    break;
                }
                {
                    uint _e670 = m_13;
                    vec4 _e671 = wef_gpuf(k_58, _e670);
                    if ((_e671.w <= 0.0)) {
                        continue;
                    }
                    dv_2 = (p_31 - _e671.xyz);
                    float _e680 = dv_2.y;
                    float _e682 = dv_2.y;
                    dv_2.y = (_e680 / ((_e682 < 0.0) ? 1.6 : 1.0));
                    vec3 _e689 = dv_2;
                    float d_38 = (length(_e689) - _e671.w);
                    float _e693 = f_9;
                    float hh = clamp((0.5 + ((0.5 * (_e693 - d_38)) / 10.0)), 0.0, 1.0);
                    float _e702 = f_9;
                    f_9 = (mix(_e702, d_38, hh) - ((10.0 * hh) * (1.0 - hh)));
                    float _e710 = nd;
                    if ((d_38 < _e710)) {
                        nd = d_38;
                        uint _e712 = m_13;
                        near = _e712;
                    }
                }
            }
            uint _e717 = near;
            wef_pni = _e717;
        }
        uint _e718 = near;
        vec4 _e719 = wef_gpuf(k_58, _e718);
        if ((_e719.w > 0.0)) {
            float _e725 = f_9;
            local_280 = (_e725 < (_e719.w * 0.6));
        } else {
            local_280 = false;
        }
        bool _e731 = local_280;
        if (_e731) {
            uint _e734 = near;
            vec4 _e735 = wef_gpax(k_58, _e734);
            uint _e737 = near;
            vec4 _e738 = wef_gpax(k_58, _e737);
            vec3 _e740 = wef_rot((p_31 - _e719.xyz), _e735.xyz, _e738.w);
            uint _e741 = near;
            vec3 lp_8 = (_e740 + vec3((float(_e741) * 37.0), (float(k_58) * 11.0), 0.0));
            float sc_3 = (1.0 / (0.42 * _e719.w));
            vec3 lq_1 = (lp_8 * sc_3);
            vec3 wq3_ = (lq_1 + (0.35 * sin(((lq_1.yzx * 0.9) + vec3(1.3, 4.1, 2.7)))));
            vec3 _e770 = wef_turn(0, wq3_);
            float _e771 = wef_dome(_e770);
            if (!(lite)) {
                float _e777 = f_9;
                local_281 = (abs((_e777 - ((0.45 * _e719.w) * (_e771 - 0.3)))) < (0.3 * _e719.w));
            } else {
                local_281 = false;
            }
            bool _e791 = local_281;
            if (_e791) {
                vec3 _e800 = wef_turn(1, ((wq3_ * 2.4) + vec3(1.7, 0.0, 3.1)));
                float _e801 = wef_dome(_e800);
                b2_1 = _e801;
            }
            float _e802 = f_9;
            float _e812 = b2_1;
            float _e818 = f_9;
            float d_39 = min((_e802 - (((0.65 * _e719.w) * (_e771 - 0.3)) + ((0.2 * _e719.w) * (_e812 - 0.4)))), (_e818 + (0.3 * _e719.w)));
            uint _e834 = near;
            float _e835 = wef_gplife(k_58, _e834);
            float bd_5 = (((0.5 * clamp((-(d_39) / (1.2 + (0.08 * _e719.w))), 0.0, 1.0)) * _e835) * smoothstep((-4.0 - (20.0 * inhole)), 1.0, h_30));
            if (!(lite)) {
                float _e847 = wef_crease;
                float _e852 = b2_1;
                wef_crease = mix(_e847, clamp(((0.35 + (0.6 * _e771)) + (0.25 * (_e852 - 0.45))), 0.0, 1.0), clamp((bd_5 * 8.0), 0.0, 1.0));
            }
            float _e863 = den;
            den = (_e863 + bd_5);
            float _e865 = dark;
            dark = (_e865 + (bd_5 * 0.3));
        }
    }
    if (!(lite)) {
        local_282 = (hk.dome > 0.01);
    } else {
        local_282 = false;
    }
    bool _e876 = local_282;
    if (_e876) {
        local_283 = (h_30 < 8.0);
    } else {
        local_283 = false;
    }
    bool _e882 = local_283;
    if (_e882) {
        local_284 = (r_22 < 54.000004);
    } else {
        local_284 = false;
    }
    bool _e888 = local_284;
    if (_e888) {
        vec2 _e891 = wef_crack(q_47.xz, hk.dome);
        float _e892 = den;
        den = (_e892 + (((0.06 * (_e891.y + _e891.x)) * smoothstep((3.0 + (4.0 * hk.dome)), 0.0, h_30)) * hk.dome));
    }
    float ai_2 = hk.ai;
    if (((k_58 & 1u) == 1u)) {
        local_285 = (ai_2 > -1.8);
    } else {
        local_285 = false;
    }
    bool _e919 = local_285;
    if (_e919) {
        local_286 = (ai_2 < WEF_LIFE);
    } else {
        local_286 = false;
    }
    bool _e925 = local_286;
    if (_e925) {
        float S_4 = hk.bs;
        if (!(lite)) {
            local_287 = (ai_2 < 0.1);
        } else {
            local_287 = false;
        }
        bool _e933 = local_287;
        if (_e933) {
            local_288 = (r_22 < 55.0);
        } else {
            local_288 = false;
        }
        bool _e939 = local_288;
        if (_e939) {
            local_289 = (h_30 < 7.0);
        } else {
            local_289 = false;
        }
        bool _e945 = local_289;
        if (_e945) {
            float _e955 = gnoise3_(vec3((w_21.x / 4.0), (w_21.z / 4.0), (t_42 * 6.0)));
            float _e956 = den;
            den = (_e956 + (((((0.07 * S_4) * smoothstep(-1.8, 0.0, ai_2)) * smoothstep(55.0, 30.0, r_22)) * smoothstep((2.0 + (4.0 * smoothstep(-1.8, 0.0, ai_2))), 0.0, h_30)) * clamp(((_e955 * 2.0) - 0.6), 0.0, 1.0)));
        }
        if ((ai_2 > 0.0)) {
            vec4 _e986 = wef_splash(ai_2, S_4);
            float _e995 = gnoise3_(((w_21 * 0.029411765) + vec3(0.0, (-0.05 * ai_2), 11.0)));
            if ((ai_2 < 12.0)) {
                float hw_4 = (((5.0 + (14.0 * exp((-(ai_2) / 2.0)))) * (1.0 - (0.55 * clamp(((r_22 - 45.0) / 300.0), 0.0, 1.0)))) * (0.45 + ((1.1 * _e995) * _e995)));
                if ((r_22 < (_e986.y + 10.0))) {
                    local_290 = (h_30 < hw_4);
                } else {
                    local_290 = false;
                }
                bool _e1030 = local_290;
                if (_e1030) {
                    vec3 _e1040 = wef_turn(0, ((w_21 * 0.16666667) + vec3(0.0, (-0.9 * ai_2), 0.0)));
                    float _e1041 = wef_dome(_e1040);
                    float s_37 = ((_e986.y - r_22) + ((_e1041 - 0.5) * 14.0));
                    float ring_3 = (exp((-(max(s_37, 0.0)) / (8.0 + (4.0 * ai_2)))) * smoothstep(-2.5, 2.0, s_37));
                    float _e1062 = den;
                    den = (_e1062 + (((((0.4 * S_4) * ring_3) * clamp((((hw_4 * (0.3 + (0.9 * _e1041))) - h_30) / 1.5), 0.0, 1.0)) * smoothstep(-3.0, 0.0, h_30)) * exp((-(ai_2) / 4.0))));
                }
            }
            float _e1088 = wef_cmax.y;
            if ((h_30 < _e1088)) {
                float _e1094 = wef_cmax.x;
                local_291 = (r_22 < _e1094);
            } else {
                local_291 = false;
            }
            bool _e1097 = local_291;
            if (_e1097) {
                bool loop_init_56 = true;
                while(true) {
                    if (!loop_init_56) {
                        uint _e1139 = m_14;
                        m_14 = (_e1139 + 1u);
                    }
                    loop_init_56 = false;
                    uint _e1106 = m_14;
                    if ((_e1106 < WEF_NC)) {
                    } else {
                        break;
                    }
                    {
                        uint _e1109 = m_14;
                        vec4 _e1110 = wef_gcl(k_58, _e1109);
                        if ((_e1110.w <= 0.0)) {
                            continue;
                        }
                        uint _e1114 = m_14;
                        vec4 _e1115 = wef_gct(k_58, _e1114);
                        vec3 ab2_ = (_e1110.xyz - _e1115.xyz);
                        float u_44 = clamp((dot((p_31 - _e1115.xyz), ab2_) / max(dot(ab2_, ab2_), 0.001)), 0.0, 1.0);
                        float d_40 = (length(((p_31 - _e1115.xyz) - (ab2_ * u_44))) - mix(_e1115.w, _e1110.w, u_44));
                        float _e1136 = f_10;
                        if ((d_40 < _e1136)) {
                            f_10 = d_40;
                            uint _e1138 = m_14;
                            near_1 = _e1138;
                            nu = u_44;
                        }
                    }
                }
                uint _e1142 = near_1;
                vec4 _e1143 = wef_gcl(k_58, _e1142);
                float rad_3 = _e1143.w;
                if ((rad_3 > 0.0)) {
                    float _e1149 = f_10;
                    local_292 = (_e1149 < (rad_3 * 0.7));
                } else {
                    local_292 = false;
                }
                bool _e1154 = local_292;
                if (_e1154) {
                    uint _e1155 = near_1;
                    vec4 _e1156 = wef_gcl(k_58, _e1155);
                    uint _e1159 = near_1;
                    vec3 lp_9 = ((p_31 - _e1156.xyz) + vec3((float(_e1159) * 19.0), (float(k_58) * 7.0), 0.0));
                    vec3 _e1175 = wef_turn(0, (lp_9 * (1.0 / (0.45 * rad_3))));
                    float _e1176 = wef_dome(_e1175);
                    float _e1177 = f_10;
                    float _e1184 = f_10;
                    float d_41 = min((_e1177 - ((0.5 * rad_3) * (_e1176 - 0.3))), (_e1184 + (0.35 * rad_3)));
                    uint _e1198 = near_1;
                    float _e1199 = wef_gctl(k_58, _e1198);
                    float _e1201 = nu;
                    float dd_10 = (((0.22 * clamp((-(d_41) / (2.0 + (0.2 * rad_3))), 0.0, 1.0)) * _e1199) * (0.45 + (0.55 * _e1201)));
                    float _e1207 = keep;
                    keep = (_e1207 + dd_10);
                    float _e1209 = dark;
                    float _e1210 = nu;
                    float _e1211 = nu;
                    dark = (_e1209 + (dd_10 * mix(0.05, 0.45, (_e1210 * _e1211))));
                }
            }
            float Hc = ((6.0 + (26.0 * smoothstep(0.2, 3.0, ai_2))) + (0.2 * ai_2));
            if ((abs((r_22 - _e986.z)) < (2.6 * _e986.w))) {
                local_293 = (h_30 < (Hc * 1.6));
            } else {
                local_293 = false;
            }
            bool _e1241 = local_293;
            if (_e1241) {
                vec2 _e1256 = wef_roll(r_22, h_30, _e986.z, (0.45 * Hc), ((0.9 * ai_2) / (1.0 + (0.3 * ai_2))), ((0.6 * Hc) + 4.0));
                vec3 wq_1 = ((vec3((cs_5.x * _e1256.x), _e1256.y, (cs_5.y * _e1256.x)) + H_3) + vec3((float(k_58) * 13.0), 0.0, 0.0));
                vec3 _e1286 = wef_turn(0, ((wq_1 / vec3((9.0 + (0.8 * ai_2)))) + vec3(0.0, (-0.2 * ai_2), 0.0)));
                float _e1287 = wef_dome(_e1286);
                float dt0_ = ((length(vec2(((r_22 - _e986.z) / _e986.w), ((h_30 - (0.42 * Hc)) / (0.55 * Hc)))) - 1.0) - (0.5 * (_e1287 - 0.45)));
                if (!(lite)) {
                    local_294 = (abs(dt0_) < 0.3);
                } else {
                    local_294 = false;
                }
                bool _e1316 = local_294;
                if (_e1316) {
                    vec3 _e1330 = wef_turn(1, ((wq_1 / vec3((3.6 + (0.3 * ai_2)))) + vec3(5.0, (-0.4 * ai_2), 2.0)));
                    float _e1331 = wef_dome(_e1330);
                    m2_1 = _e1331;
                }
                float _e1350 = m2_1;
                float dt_4 = ((length(vec2(((r_22 - _e986.z) / _e986.w), ((h_30 - (0.38 * Hc)) / (0.5 * Hc)))) - 1.0) - (((0.6 * (_e1287 - 0.5)) + (0.25 * (_e1350 - 0.45))) + (0.25 * (_e995 - 0.5))));
                float tor = (clamp((-(dt_4) / 0.12), 0.0, 1.0) * smoothstep(((-30.0 * inhole) - 3.0), 0.0, h_30));
                float _e1373 = den;
                den = (_e1373 + ((((0.2 * S_4) * smoothstep(0.05, 0.6, ai_2)) * (exp((-(ai_2) / 3.5)) + (0.15 * exp((-(ai_2) / 9.0))))) * tor));
            }
            if (!(lite)) {
                local_295 = (ai_2 < 4.0);
            } else {
                local_295 = false;
            }
            bool _e1400 = local_295;
            if (_e1400) {
                local_296 = (r_22 < 95.0);
            } else {
                local_296 = false;
            }
            bool _e1406 = local_296;
            if (_e1406) {
                local_297 = (h_30 < 30.0);
            } else {
                local_297 = false;
            }
            bool _e1412 = local_297;
            if (_e1412) {
                float zin = (1.0 + (1.2 * ai_2));
                float _e1435 = gnoise3_(vec3((cs_5.x * 5.0), (cs_5.y * 5.0), ((((r_22 * zin) / 16.0) + ((h_30 + (9.0 * ai_2)) / 12.0)) + float(k_58))));
                float _e1436 = den;
                den = (_e1436 + ((((((0.3 * S_4) * exp((-(ai_2) / 1.2))) * smoothstep(95.0, 40.0, r_22)) * smoothstep(30.0, 2.0, h_30)) * smoothstep(((-20.0 * inhole) - 2.0), 0.0, h_30)) * clamp(((_e1435 * 2.2) - 0.9), 0.0, 1.0)));
            }
            float _e1466 = grey;
            grey = (_e1466 + 0.25);
        }
        if (!(lite)) {
            local_298 = (ai_2 > 0.2);
        } else {
            local_298 = false;
        }
        bool _e1475 = local_298;
        if (_e1475) {
            local_299 = (t_42 < (hk.tin + 3.0));
        } else {
            local_299 = false;
        }
        bool _e1483 = local_299;
        if (_e1483) {
            local_300 = (r_22 > 33.0);
        } else {
            local_300 = false;
        }
        bool _e1489 = local_300;
        if (_e1489) {
            local_301 = (r_22 < 43.0);
        } else {
            local_301 = false;
        }
        bool _e1495 = local_301;
        if (_e1495) {
            local_302 = (h_30 < 45.0);
        } else {
            local_302 = false;
        }
        bool _e1501 = local_302;
        if (_e1501) {
            float shell_2 = (smoothstep(33.0, 35.5, r_22) * smoothstep(43.0, 36.5, r_22));
            vec3 _e1529 = wef_turn(2, ((vec3((cs_5.x * WE_R), (h_30 + (45.0 * ai_2)), (cs_5.y * WE_R)) * 0.16666667) + vec3((float(k_58) * 3.0), 0.0, 0.0)));
            float _e1530 = wef_dome(_e1529);
            float on_2 = (smoothstep(0.2, 1.0, ai_2) * smoothstep((hk.tin + 3.0), hk.tin, t_42));
            float _e1540 = den;
            den = (_e1540 + ((((((0.07 * S_4) * shell_2) * smoothstep(45.0, 6.0, h_30)) * smoothstep(-14.0, 0.0, h_30)) * smoothstep(0.5, 0.85, _e1530)) * on_2));
        }
    }
    float fall_1 = exp((-(max((r_22 - 46.0), 0.0)) / WEF_FALL));
    float age_1 = (((k_58 & 1u) == 1u) ? ai_2 : ab_7);
    float _e1571 = den;
    float _e1573 = keep;
    dsum = (((_e1571 * fall_1) + _e1573) * smoothstep(WEF_LIFE, 11.0, age_1));
    if ((age_1 > 2.0)) {
        local_303 = (h_30 < 12.0);
    } else {
        local_303 = false;
    }
    bool _e1587 = local_303;
    if (_e1587) {
        vec3 _e1597 = wef_turn(2, ((w_21 * 0.071428575) + vec3(0.0, (-0.1 * t_42), 0.0)));
        float _e1598 = wef_dome(_e1597);
        float _e1599 = dsum;
        dsum = (_e1599 + ((((0.1 * smoothstep(2.0, 9.0, age_1)) * fall_1) * clamp((((4.0 + (6.0 * _e1598)) - h_30) / 2.5), 0.0, 1.0)) * smoothstep((-3.0 - (20.0 * inhole)), 0.0, h_30)));
    }
    float _e1623 = dsum;
    dsum = ((_e1623 * smoothstep(hk.reach.x, (hk.reach.x * 0.82), r_22)) * smoothstep(hk.reach.y, (hk.reach.y * 0.8), h_30));
    float _e1640 = dsum;
    float _e1645 = grey;
    float _e1647 = dark;
    float _e1648 = den;
    float _e1649 = keep;
    return vec4(((_e1640 * hk.fade) * WEF_AMOUNT), h_30, clamp(_e1645, 0.0, 1.0), (_e1647 / max((_e1648 + _e1649), 1e-5)));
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
    float L_6 = max(_e5, 1.0);
    vec3 _e8 = we_run_from(i_64);
    vec3 _e9 = we_arch_from(i_64);
    float _e10 = we_run_y(i_64);
    bool _e15 = we_run_dive(i_64);
    float down = (_e15 ? max((_e8.y - _e10), 0.0) : 0.0);
    float up_6 = max((_e9.y - _e10), 0.0);
    float u_45 = clamp(((down + (f_11 * max(((L_6 - down) - up_6), 1.0))) / L_6), 0.0, 1.0);
    float T = max((_e4 - _e3), 0.1);
    float _e36 = we_aw(i_64, WE_R_RUN_V);
    float m0_3 = ((_e36 * T) / L_6);
    float _e40 = we_aw(i_64, WE_R_VOUT);
    float m1_3 = ((_e40 * T) / L_6);
    x_18 = u_45;
    bool loop_init_57 = true;
    while(true) {
        if (!loop_init_57) {
            int _e102 = k_36;
            k_36 = (_e102 + 1);
        }
        loop_init_57 = false;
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
            float hv_3 = (((((x3_ - (2.0 * x2_)) + _e57) * m0_3) + ((-2.0 * x3_) + (3.0 * x2_))) + ((x3_ - x2_) * m1_3));
            float _e71 = x_18;
            float _e80 = x_18;
            float _e87 = x_18;
            float dv_6 = ((((((3.0 * x2_) - (4.0 * _e71)) + 1.0) * m0_3) + ((-6.0 * x2_) + (6.0 * _e80))) + (((3.0 * x2_) - (2.0 * _e87)) * m1_3));
            float _e93 = x_18;
            x_18 = clamp((_e93 - ((hv_3 - u_45) / max(dv_6, 0.05))), 0.0, 1.0);
        }
    }
    float _e105 = x_18;
    return (_e3 + (_e105 * T));
}

vec4 wef_run_dust(vec3 p_32, uint i_65, float t_43, float g_4, float tp) {
    bool local_305 = false;
    bool local_306 = false;
    bool local_307 = false;
    bool local_308 = false;
    bool local_309 = false;
    bool local_310 = false;
    bool local_311 = false;
    bool local_312 = false;
    bool local_313 = false;
    float den_1 = 0.0;
    float dark_1 = 0.0;
    float wsh = 0.0;
    bool local_314 = false;
    bool local_315 = false;
    int m_15 = -1;
    bool local_316 = false;
    float earth = 0.0;
    float wid_1 = 0.0;
    int s_17 = 0;
    float jet = 0.0;
    float pall = 0.0;
    int m_16 = -1;
    bool local_317 = false;
    vec3 _e5 = wef_run_a(i_65);
    vec3 _e6 = wef_run_b(i_65);
    vec2 dv_7 = (_e6 - _e5).xz;
    float len_7 = max(length(dv_7), 1.0);
    vec2 d_42 = (dv_7 / vec2(len_7));
    vec2 q_48 = (p_32.xz - _e5.xz);
    float x_28 = dot(q_48, d_42);
    float v_19 = ((q_48.x * d_42.y) - (q_48.y * d_42.x));
    float h_31 = (p_32.y - g_4);
    float intr = ((smoothstep(30.0, 20.0, abs(v_19)) * step(0.0, x_28)) * step(x_28, len_7));
    if (!((h_31 < (-3.0 - (24.0 * intr))))) {
        local_305 = (h_31 > 95.0);
    } else {
        local_305 = true;
    }
    bool _e47 = local_305;
    if (!(_e47)) {
        local_306 = (x_28 < -70.0);
    } else {
        local_306 = true;
    }
    bool _e54 = local_306;
    if (!(_e54)) {
        local_307 = (x_28 > (len_7 + 30.0));
    } else {
        local_307 = true;
    }
    bool _e62 = local_307;
    if (_e62) {
        return vec4(0.0, h_31, 0.0, 0.0);
    }
    vec3 w_22 = (p_32 + vec3((float(i_65) * 53.0), 0.0, 0.0));
    float ap_1 = (t_43 - tp);
    vec2 _e75 = wef_run_sink(i_65);
    float ar = (t_43 - (_e75.x + ((_e75.y * clamp(x_28, 0.0, len_7)) / len_7)));
    bool _e84 = we_run_dive(i_65);
    float x0_5 = (_e84 ? 45.0 : 8.0);
    if ((ap_1 > -0.3)) {
        local_308 = (ap_1 < 6.0);
    } else {
        local_308 = false;
    }
    bool _e95 = local_308;
    if (_e95) {
        local_309 = (x_28 > (x0_5 - 60.0));
    } else {
        local_309 = false;
    }
    bool _e102 = local_309;
    if (_e102) {
        local_310 = (x_28 < len_7);
    } else {
        local_310 = false;
    }
    bool _e107 = local_310;
    if (_e107) {
        local_311 = (h_31 < 85.0);
    } else {
        local_311 = false;
    }
    bool _e113 = local_311;
    if (_e113) {
        local_312 = (abs(v_19) < 72.0);
    } else {
        local_312 = false;
    }
    bool trail_on = local_312;
    if (!(trail_on)) {
        local_313 = (ar <= 0.0);
    } else {
        local_313 = false;
    }
    bool _e127 = local_313;
    if (_e127) {
        return vec4(0.0, h_31, 0.0, 0.0);
    }
    if (trail_on) {
        float f_35 = clamp((x_28 / len_7), 0.0, 1.0);
        vec3 _e152 = wef_turn(1, ((w_22 + vec3((2.0 * ap_1), (-7.0 * max(ap_1, 0.0)), 0.0)) * 0.14285715));
        float _e153 = wef_dome(_e152);
        if ((ap_1 > -0.05)) {
            local_314 = (ap_1 < 2.6);
        } else {
            local_314 = false;
        }
        bool _e161 = local_314;
        if (_e161) {
            local_315 = (x_28 > -5.0);
        } else {
            local_315 = false;
        }
        bool _e167 = local_315;
        if (_e167) {
            float fr_1 = wef_fr;
            float hw_5 = mix(28.0, 34.0, fr_1);
            float _e181 = wef_vn(vec2((x_28 * 0.09), ((float(i_65) * 7.0) + 3.0)));
            float Hw = (mix((10.0 + (8.0 * _e181)), (20.0 + (16.0 * _e181)), fr_1) * (1.0 + ((0.25 * f_35) * f_35)));
            float ap0_ = max(ap_1, 0.0);
            float rise_1 = (1.0 - exp((-(ap0_) / 0.12)));
            float fall_2 = (1.0 - smoothstep(0.3, 1.4, ap0_));
            float hh_1 = max(h_31, 0.0);
            float vv_1 = (abs(v_19) - ((0.35 * hh_1) * smoothstep(0.0, 0.8, ap0_)));
            float across = clamp((1.0 - ((vv_1 / hw_5) * (vv_1 / hw_5))), 0.0, 1.0);
            float top_9 = ((((Hw * rise_1) * (0.15 + (0.85 * fall_2))) * sqrt(across)) * (0.55 + (0.7 * _e153)));
            float uh = (hh_1 / max(top_9, 1.0));
            float _e243 = wef_dt;
            float sw_3 = max(1.0, (0.8 * _e243));
            float core_4 = ((clamp(((top_9 - hh_1) / sw_3), 0.0, 1.0) * smoothstep(0.0, 1.5, h_31)) * clamp(((hw_5 - vv_1) / sw_3), 0.0, 1.0));
            float torn = mix(1.0, clamp(((1.5 * _e153) - 0.1), 0.0, 1.0), (smoothstep(0.45, 0.95, uh) + smoothstep(0.75, 1.0, (abs(vv_1) / hw_5))));
            float wv = (((((((mix(1.4, 2.6, fr_1) * core_4) * clamp(torn, 0.0, 1.0)) * smoothstep(-0.05, 0.04, ap_1)) * smoothstep(0.15, 0.6, fall_2)) * smoothstep(3.0, 7.0, top_9)) * mix(0.55, 1.0, smoothstep(0.0, (x0_5 + 15.0), x_28))) * smoothstep(-5.0, 10.0, x_28));
            vec3 side_3 = (sign(v_19) * vec3(d_42.y, 0.0, -(d_42.x)));
            vec3 nrm_3 = normalize((((side_3 * smoothstep(0.3, 1.0, (abs(vv_1) / hw_5))) + vec3(0.0, (0.25 + (uh * uh)), 0.0)) + ((_e153 - 0.5) * vec3(0.6, 0.0, -0.6))));
            vec3 _e335 = wef_L;
            float lit_2 = clamp((0.3 + (0.8 * dot(nrm_3, _e335))), 0.0, 1.0);
            float deep_1 = clamp((min((top_9 - hh_1), (hw_5 - vv_1)) / 7.0), 0.0, 1.0);
            float shade = ((((0.8 * lit_2) * mix(1.0, 0.4, deep_1)) * (0.5 + (0.5 * _e153))) * mix(0.55, 1.0, clamp((hh_1 / 6.0), 0.0, 1.0)));
            float _e366 = wsh;
            wsh = (_e366 + (wv * shade));
            float _e369 = den_1;
            den_1 = (_e369 + wv);
            float _e371 = dark_1;
            dark_1 = (_e371 + wv);
        }
        float u_46 = ((x_28 / 24.0) + (((((f_35 * f_35) * f_35) * len_7) * 0.049242426) / 3.0));
        float spc = mix(24.0, 11.0, (f_35 * f_35));
        bool loop_init_58 = true;
        while(true) {
            if (!loop_init_58) {
                int _e732 = m_15;
                m_15 = (_e732 + 1);
            }
            loop_init_58 = false;
            int _e389 = m_15;
            if ((_e389 <= 1)) {
            } else {
                break;
            }
            {
                int _e393 = m_15;
                float c_51 = (floor(u_46) + float(_e393));
                float _e400 = wef_vh(vec2(c_51, (float(i_65) + 31.0)));
                float _e402 = wef_fr;
                if ((_e400 <= mix(0.6, 0.45, _e402))) {
                    continue;
                }
                float _e414 = wef_vh(vec2(c_51, (float(i_65) + 37.0)));
                float dx_4 = ((((u_46 - c_51) - 0.5) - ((_e414 - 0.5) * 0.6)) * spc);
                float _e425 = wef_vh(vec2(c_51, (float(i_65) + 41.0)));
                float a_43 = (ap_1 - (0.12 * _e425));
                if (!((a_43 <= 0.0))) {
                    local_316 = (a_43 > 5.5);
                } else {
                    local_316 = true;
                }
                bool _e437 = local_316;
                if (_e437) {
                    continue;
                }
                float _e456 = wef_fr;
                float Hb = (mix((18.0 + (17.0 * clamp(((_e400 - 0.6) / 0.4), 0.0, 1.0))), (30.0 + ((30.0 * (_e400 - 0.45)) / 0.55)), _e456) * (1.0 + ((0.2 * f_35) * f_35)));
                float _e468 = wef_vh(vec2(c_51, (float(i_65) + 43.0)));
                float vc_1 = ((_e468 - 0.5) * 44.0);
                float rag = max(((Hb * (1.0 - exp((-(a_43) / 0.16)))) - ((14.0 * max((a_43 - 0.55), 0.0)) * max((a_43 - 0.55), 0.0))), 0.0);
                float hh_2 = max(h_31, 0.0);
                earth = 0.0;
                wid_1 = 0.0;
                s_17 = 0;
                bool loop_init_59 = true;
                while(true) {
                    if (!loop_init_59) {
                        int _e607 = s_17;
                        s_17 = (_e607 + 1);
                    }
                    loop_init_59 = false;
                    int _e502 = s_17;
                    if ((_e502 < 3)) {
                    } else {
                        break;
                    }
                    {
                        int _e507 = s_17;
                        float _e514 = wef_vh(vec2(((c_51 * 3.0) + float(_e507)), (float(i_65) + 47.0)));
                        float Hs = (rag * (0.45 + (0.55 * _e514)));
                        int _e522 = s_17;
                        float _e529 = wef_vh(vec2(((c_51 * 3.0) + float(_e522)), (float(i_65) + 53.0)));
                        float tilt = (0.15 + (0.7 * _e529));
                        int _e534 = s_17;
                        float side_4 = ((float(_e534) - 1.0) * (0.12 + (0.1 * _e514)));
                        int _e548 = s_17;
                        float ax_11 = (((dx_4 + (tilt * hh_2)) + (3.0 * a_43)) + (float((_e548 - 1)) * 1.5));
                        float av = ((v_19 - vc_1) - (side_4 * hh_2));
                        float ws_2 = ((2.5 + (0.16 * hh_2)) * (1.0 + ((0.3 * f_35) * f_35)));
                        float _e568 = wid_1;
                        wid_1 = max(_e568, ws_2);
                        float r_23 = length(vec2(ax_11, (av * 1.3)));
                        float u_47 = (hh_2 / max(Hs, 1.0));
                        float tear = mix(1.0, clamp(((1.7 * _e153) - 0.15), 0.0, 1.0), smoothstep(0.35, 0.95, u_47));
                        float ut = (0.6 + (0.55 * _e153));
                        float _e591 = earth;
                        float _e594 = wef_dt;
                        earth = max(_e591, ((clamp(((ws_2 - r_23) / max(1.0, (1.2 * _e594))), 0.0, 1.0) * smoothstep(ut, (ut - 0.3), u_47)) * tear));
                    }
                }
                float _e610 = earth;
                earth = (_e610 * smoothstep(0.0, 1.5, h_31));
                float rr_8 = abs(((dx_4 + (0.4 * hh_2)) + (3.0 * a_43)));
                float alive_1 = (smoothstep(0.0, 0.05, a_43) * smoothstep(2.4, 1.2, a_43));
                float _e629 = earth;
                float bd_6 = (((3.0 * _e629) * alive_1) * smoothstep((x0_5 - 20.0), (x0_5 + 10.0), (x_28 - dx_4)));
                float _e640 = wid_1;
                float veil = ((clamp(((((_e640 * 1.4) + 1.5) - length(vec2(rr_8, (v_19 - vc_1)))) / 2.5), 0.0, 1.0) * smoothstep((rag * (0.6 + (0.5 * _e153))), (rag * 0.3), h_31)) * smoothstep(0.0, 1.5, h_31));
                float vd = ((((0.04 * veil) * smoothstep(0.1, 0.4, a_43)) * smoothstep(2.2, 1.0, a_43)) * smoothstep((x0_5 - 20.0), (x0_5 + 10.0), (x_28 - dx_4)));
                float _e682 = den_1;
                den_1 = ((_e682 + bd_6) + vd);
                float _e685 = dark_1;
                dark_1 = (_e685 + bd_6);
                float _e687 = wsh;
                wsh = ((_e687 + ((bd_6 * (0.45 + (0.55 * _e153))) * mix(0.6, 1.0, clamp((hh_2 / 8.0), 0.0, 1.0)))) + vd);
                float _e704 = wef_glow;
                wef_glow = max(_e704, (((clamp((bd_6 * 6.0), 0.0, 1.0) * exp((-(a_43) / 0.45))) * smoothstep((max(rag, 2.0) * 0.6), 0.0, h_31)) * (0.6 + (0.4 * sin(((t_43 * 31.0) + (c_51 * 2.3)))))));
            }
        }
        float edge_3 = (smoothstep(len_7, (len_7 - 25.0), x_28) * smoothstep(72.0, 58.0, abs(v_19)));
        float _e743 = den_1;
        den_1 = (_e743 * edge_3);
        float _e745 = dark_1;
        dark_1 = (_e745 * edge_3);
        float _e747 = wsh;
        wsh = (_e747 * edge_3);
    }
    if ((ar > 0.0)) {
        float _e762 = gnoise3_(((w_22 * vec3(0.16666667, 0.125, 0.16666667)) + vec3(0.0, (-0.8 * t_43), 0.0)));
        float _e771 = gnoise3_(((w_22 * 0.03846154) + vec3(0.0, (-0.04 * t_43), 2.0)));
        float ends = (smoothstep(-25.0, 15.0, x_28) * smoothstep((len_7 + 25.0), (len_7 - 15.0), x_28));
        float c0_1 = floor((x_28 / 20.0));
        bool loop_init_60 = true;
        while(true) {
            if (!loop_init_60) {
                int _e983 = m_16;
                m_16 = (_e983 + 1);
            }
            loop_init_60 = false;
            int _e790 = m_16;
            if ((_e790 <= 1)) {
            } else {
                break;
            }
            {
                int _e793 = m_16;
                float c_52 = (c0_1 + float(_e793));
                float _e800 = wef_vh(vec2(c_52, (float(i_65) + 3.0)));
                float xc = (((c_52 + 0.5) * 20.0) + ((_e800 - 0.5) * 8.0));
                if (!((xc < 0.0))) {
                    local_317 = (xc > len_7);
                } else {
                    local_317 = true;
                }
                bool _e817 = local_317;
                if (_e817) {
                    continue;
                }
                float _e830 = wef_vh(vec2(c_52, (float(i_65) + 9.0)));
                float vc_2 = ((((int(c_52) & 1) == 0) ? 1.0 : -1.0) * (4.0 + (10.0 * _e830)));
                float _e846 = wef_vh(vec2(c_52, (float(i_65) + 5.0)));
                float aj = ((t_43 - (_e75.x + ((_e75.y * xc) / len_7))) - (0.3 * _e846));
                if ((aj <= 0.0)) {
                    continue;
                }
                float top_10 = (((14.0 + (18.0 * _e800)) * (1.0 - exp((-(aj) / 0.45)))) + (1.0 * aj));
                float bot = (9.0 * max((aj - 1.2), 0.0));
                float _e876 = wef_vh(vec2(c_52, (float(i_65) + 7.0)));
                float la_1 = (6.2831855 * _e876);
                vec2 lean = (vec2(cos(la_1), sin(la_1)) * (((0.18 + (0.06 * aj)) * max(h_31, 0.0)) + (2.0 * aj)));
                vec2 dd_11 = (vec2((x_28 - xc), (v_19 - vc_2)) - lean);
                float u_48 = clamp((h_31 / max(top_10, 1.0)), 0.0, 1.0);
                float rj = (((3.0 + (1.3 * aj)) + (0.1 * max(h_31, 0.0))) * (1.0 + (1.0 * smoothstep(0.55, 1.0, u_48))));
                float env_2 = (smoothstep((top_10 * (0.8 + (0.4 * _e762))), (top_10 * 0.55), h_31) * smoothstep((bot - 2.0), (bot + 4.0), h_31));
                float _e932 = jet;
                jet = (_e932 + (((exp((-(dot(dd_11, dd_11)) / ((2.0 * rj) * rj))) * env_2) * exp((-(aj) / 1.8))) * step(0.2, _e800)));
                float pr_1 = (9.0 + (3.5 * aj));
                vec2 pd_1 = vec2((x_28 - xc), (v_19 - vc_2));
                float _e957 = pall;
                pall = (_e957 + (((exp((-(dot(pd_1, pd_1)) / ((2.0 * pr_1) * pr_1))) * smoothstep(0.3, 1.5, aj)) * ((0.75 * exp((-(aj) / 3.5))) + 0.25)) * smoothstep(9.0, 4.0, aj)));
            }
        }
        float ph_2 = ((2.5 + (0.6 * ar)) * (0.5 + (1.0 * _e771)));
        float _e995 = pall;
        pall = ((_e995 * smoothstep(ph_2, 0.0, h_31)) * smoothstep((-3.0 - (22.0 * intr)), 0.0, h_31));
        float _e1006 = den_1;
        float _e1007 = jet;
        float _e1016 = pall;
        den_1 = (_e1006 + (((((0.3 * _e1007) * clamp(((1.7 * _e762) - 0.3), 0.0, 1.0)) + ((0.06 * _e1016) * clamp((((1.6 * _e762) + (0.6 * _e771)) - 0.6), 0.0, 1.0))) * ends) * smoothstep(80.0, 55.0, abs(v_19))));
    }
    float _e1037 = wsh;
    float _e1038 = den_1;
    float _e1039 = dark_1;
    float _e1046 = den_1;
    wef_crease = ((_e1037 + (max((_e1038 - _e1039), 0.0) * 1.0)) / max(_e1046, 1e-5));
    float _e1050 = den_1;
    float _e1051 = wef_fade(t_43);
    float _e1055 = dark_1;
    float _e1056 = den_1;
    return vec4(((_e1050 * _e1051) * WEF_AMOUNT), h_31, 0.6, (_e1055 / max(_e1056, 1e-5)));
}

vec2 wef_cyl(vec3 rd_29, vec3 c_28, float R_2, float y0_, float y1_) {
    float t0_2 = 0.0;
    float t1_1 = 0.0;
    bool local_318 = false;
    float a2_3 = max(dot(rd_29.xz, rd_29.xz), 1e-8);
    float b_43 = -(dot(rd_29.xz, c_28.xz));
    float cc_4 = (dot(c_28.xz, c_28.xz) - (R_2 * R_2));
    float hh_3 = ((b_43 * b_43) - (a2_3 * cc_4));
    if ((hh_3 < 0.0)) {
        return vec2(1.0, -1.0);
    }
    t0_2 = ((-(b_43) - sqrt(hh_3)) / a2_3);
    t1_1 = ((-(b_43) + sqrt(hh_3)) / a2_3);
    if ((abs(rd_29.y) > 1e-5)) {
        float ya_1 = ((c_28.y + y0_) / rd_29.y);
        float yb_1 = ((c_28.y + y1_) / rd_29.y);
        float _e49 = t0_2;
        t0_2 = max(_e49, min(ya_1, yb_1));
        float _e52 = t1_1;
        t1_1 = min(_e52, max(ya_1, yb_1));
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
    vec3 s_38 = vec3(-(d_10.y), 0.0, d_10.x);
    vec3 o_18 = -(a_19);
    vec3 ro_17 = vec3(dot(o_18, e_21), o_18.y, dot(o_18, s_38));
    vec3 rv_3 = vec3(dot(rd_30, e_21), rd_30.y, dot(rd_30, s_38));
    vec3 inv_3 = (vec3(1.0) / mix(rv_3, vec3(1e-6), lessThan(abs(rv_3), vec3(1e-6))));
    vec3 ta_8 = ((vec3(0.0, y0_1, -(hw)) - ro_17) * inv_3);
    vec3 tb_8 = ((vec3(len_3, y1_1, hw) - ro_17) * inv_3);
    vec3 tn_3 = min(ta_8, tb_8);
    vec3 tf_5 = max(ta_8, tb_8);
    return vec2(max(max(tn_3.x, tn_3.y), max(tn_3.z, 0.0)), min(min(tf_5.x, tf_5.y), tf_5.z));
}

float wef_src_ground(uint kind_1, uint k_37, vec3 p_33, float t_44) {
    if ((kind_1 == 0u)) {
        vec3 _e7 = wef_knot(k_37);
        float _e9 = wef_ground(p_33.xz, _e7.y);
        return _e9;
    }
    vec3 _e10 = wef_run_a(k_37);
    vec3 _e11 = wef_run_b(k_37);
    vec2 dv_8 = (_e11 - _e10).xz;
    float f_36 = clamp((dot((p_33.xz - _e10.xz), dv_8) / max(dot(dv_8, dv_8), 1.0)), 0.0, 1.0);
    float _e29 = wef_ground(p_33.xz, mix(_e10.y, _e11.y, f_36));
    float _e31 = wef_lift(p_33.xz, t_44);
    return (_e29 + (WE_STANDIN_MOUND ? _e31 : 0.0));
}

float wef_run_headx(uint i_66, float tau_2, vec3 F, vec2 d_11) {
    float _e4 = we_head(tau_2);
    float _e5 = we_run_s(i_66);
    float _e7 = we_run_len(i_66);
    WePt _e10 = we_run_at(i_66, clamp((_e4 - _e5), 0.0, _e7));
    vec3 p_45 = _e10.p;
    return dot((p_45.xz - F.xz), d_11);
}

float wef_src_pass(uint k_38, vec3 p_34) {
    vec3 _e2 = wef_run_a(k_38);
    vec3 _e3 = wef_run_b(k_38);
    vec2 dv_9 = (_e3 - _e2).xz;
    float _e17 = wef_run_pass(k_38, clamp((dot((p_34.xz - _e2.xz), dv_9) / max(dot(dv_9, dv_9), 1.0)), 0.0, 1.0));
    return _e17;
}

float wef_det() {
    float _e3 = _group_0_binding_4_fs.resolution.y;
    float r_24 = clamp((1080.0 / _e3), 0.5, 1.0);
    return ((WEF_DETAIL * r_24) * r_24);
}

void wef_march(uint kind_2, uint k_39, vec3 rd_31, float ta_1, float tb_1, int n0_, float j_6, float t_45, WefLight lt, vec3 sun_5) {
    bool local_319 = false;
    float tr_3 = 1.0;
    vec3 acs = vec3(0.0);
    vec3 aca = vec3(0.0);
    float tw = 0.0;
    float ws_1 = 0.0;
    WefHk hk_1 = WefHk(vec3(0.0), 0u, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, vec2(0.0), 0.0, 0.0);
    float ts = 1.0;
    float gen_gl_acc = 0.0;
    float gs_1[3] = float[3](0.0, 0.0, 0.0);
    float lws[3] = float[3](1.0, 1.0, 1.0);
    int m_17 = 0;
    bool local_320 = false;
    int i_67 = 0;
    vec4 dh_2 = vec4(0.0);
    float tp_1 = 0.0;
    bool local_321 = false;
    bool local_322 = false;
    vec3 alb = vec3(0.0);
    float sh_1 = 0.0;
    bool local_323 = false;
    vec3 c_29 = vec3(0.0);
    if (!((tb_1 <= ta_1))) {
        uint _e15 = wef_ns;
        local_319 = (_e15 >= WEF_SRC);
    } else {
        local_319 = true;
    }
    bool _e19 = local_319;
    if (_e19) {
        return;
    }
    float far_2 = clamp((350.0 / max(ta_1, 1.0)), 0.45, 1.0);
    float _e28 = wef_det();
    bool _e30 = wef_full;
    int n_18 = min(max(int((((float(n0_) * (_e30 ? 0.5 : _e28)) * clamp(sqrt(((tb_1 - ta_1) / 120.0)), 0.6, 1.3)) * far_2)), 5), 36);
    if ((kind_2 == 0u)) {
        WefHk _e62 = wef_hk(k_39, t_45);
        hk_1 = _e62;
    }
    bool loop_init_61 = true;
    while(true) {
        if (!loop_init_61) {
            int _e100 = m_17;
            m_17 = (_e100 + 2);
        }
        loop_init_61 = false;
        int _e79 = m_17;
        if ((_e79 < 3)) {
        } else {
            break;
        }
        {
            int _e83 = m_17;
            vec3 _e91 = we_o;
            vec3 pm_1 = ((rd_31 * (ta_1 + (((tb_1 - ta_1) * float(_e83)) * 0.5))) - _e91);
            int _e93 = m_17;
            float _e95 = wef_src_ground(kind_2, k_39, pm_1, t_45);
            gs_1[_e93] = _e95;
            int _e96 = m_17;
            float _e99 = wef_landw;
            lws[_e96] = _e99;
        }
    }
    float _e105 = gs_1[0];
    float _e107 = gs_1[2];
    gs_1[1] = (0.5 * (_e105 + _e107));
    float _e113 = lws[0];
    float _e115 = lws[2];
    lws[1] = (0.5 * (_e113 + _e115));
    if ((kind_2 == 1u)) {
        float _e123 = we_arch_t_out(k_39);
        local_320 = (t_45 < (_e123 + 6.0));
    } else {
        local_320 = false;
    }
    bool rlive = local_320;
    bool loop_init_62 = true;
    while(true) {
        if (!loop_init_62) {
            int _e371 = i_67;
            i_67 = (_e371 + 1);
        }
        loop_init_62 = false;
        int _e131 = i_67;
        if ((_e131 < n_18)) {
        } else {
            break;
        }
        {
            int _e133 = i_67;
            float u0_3 = ((float(_e133) + j_6) / float(n_18));
            int _e138 = i_67;
            float u1_2 = (((float(_e138) + j_6) + 1.0) / float(n_18));
            bool lin = (kind_2 == 1u);
            float tt_3 = (ta_1 + ((tb_1 - ta_1) * (lin ? u0_3 : (u0_3 * u0_3))));
            float dt_5 = ((tb_1 - ta_1) * (lin ? (u1_2 - u0_3) : ((u1_2 * u1_2) - (u0_3 * u0_3))));
            wef_dt = dt_5;
            wef_tt = tt_3;
            wef_L = lt.L;
            vec3 _e165 = we_o;
            vec3 p_46 = ((rd_31 * tt_3) - _e165);
            float gu = ((lin ? u0_3 : (u0_3 * u0_3)) * 2.0);
            int gi = min(int(gu), 1);
            float _e175 = gs_1[gi];
            float _e179 = gs_1[(gi + 1)];
            float g_13 = mix(_e175, _e179, (gu - float(gi)));
            dh_2 = vec4(0.0);
            wef_crease = 1.0;
            wef_glow = 0.0;
            if ((kind_2 == 0u)) {
                WefHk _e192 = hk_1;
                vec4 _e194 = wef_hole_dust(p_46, _e192, t_45, g_13, false);
                dh_2 = _e194;
            } else {
                tp_1 = -1000000000.0;
                if (rlive) {
                    float _e197 = wef_src_pass(k_39, p_46);
                    tp_1 = _e197;
                }
                float _e198 = tp_1;
                vec4 _e199 = wef_run_dust(p_46, k_39, t_45, g_13, _e198);
                dh_2 = _e199;
            }
            float _e200 = wef_fog(tt_3);
            float fg = (1.0 - (0.55 * _e200));
            float _e206 = dh_2.x;
            float _e208 = wef_clear;
            float _e217 = wef_clear;
            float _e224 = lws[gi];
            float _e228 = lws[(gi + 1)];
            float den_4 = ((((_e206 * smoothstep(1.5, (18.0 + (110.0 * _e208)), tt_3)) * mix(1.0, 0.3, _e217)) * fg) * mix(_e224, _e228, (gu - float(gi))));
            if ((den_4 <= 0.0001)) {
                continue;
            }
            float al_2 = (1.0 - exp((-(den_4) * dt_5)));
            float _e241 = dh_2.y;
            float _e250 = wef_crease;
            float lo_14 = ((0.5 + (0.5 * clamp((_e241 / 20.0), 0.0, 1.0))) * _e250);
            if ((kind_2 == 0u)) {
                local_321 = (den_4 > 0.01);
            } else {
                local_321 = false;
            }
            bool _e259 = local_321;
            if (_e259) {
                int _e262 = i_67;
                local_322 = ((_e262 & 3) == 0);
            } else {
                local_322 = false;
            }
            bool _e268 = local_322;
            if (_e268) {
                WefHk _e273 = hk_1;
                vec4 _e275 = wef_hole_dust((p_46 + (lt.L * 8.0)), _e273, t_45, g_13, true);
                ts = exp((-(_e275.x) * 14.0));
            }
            float _e282 = dh_2.y;
            float up_7 = smoothstep(-2.0, 45.0, _e282);
            alb = mix(vec3(0.15, 0.12, 0.092), vec3(0.36, 0.33, 0.29), up_7);
            vec3 _e296 = alb;
            float _e307 = dh_2.z;
            alb = mix(_e296, (vec3(0.3, 0.3, 0.3) * (0.6 + (0.4 * up_7))), (_e307 * 0.6));
            vec3 _e311 = alb;
            vec3 _e313 = wef_earth;
            float _e315 = dh_2.w;
            alb = mix(_e311, _e313, clamp(_e315, 0.0, 1.0));
            vec3 _e318 = acs;
            float _e319 = tr_3;
            vec3 _e321 = alb;
            float _e324 = ts;
            acs = (_e318 + ((((_e319 * al_2) * _e321) * lo_14) * _e324));
            float _e327 = gen_gl_acc;
            float _e328 = tr_3;
            float _e331 = wef_glow;
            gen_gl_acc = (_e327 + (((_e328 * al_2) * _e331) * smoothstep(8.0, 40.0, tt_3)));
            vec3 _e338 = aca;
            float _e339 = tr_3;
            vec3 _e341 = alb;
            float _e348 = ts;
            aca = (_e338 + ((((_e339 * al_2) * _e341) * (0.55 + (0.45 * lo_14))) * (0.6 + (0.4 * _e348))));
            float _e355 = tw;
            float _e356 = tr_3;
            tw = (_e355 + ((_e356 * al_2) * tt_3));
            float _e360 = ws_1;
            float _e361 = tr_3;
            ws_1 = (_e360 + (_e361 * al_2));
            float _e364 = tr_3;
            tr_3 = (_e364 * (1.0 - al_2));
            float _e368 = tr_3;
            if ((_e368 < 0.04)) {
                break;
            }
        }
    }
    float _e374 = ws_1;
    if ((_e374 < 0.0001)) {
        return;
    }
    float _e377 = tw;
    float _e378 = ws_1;
    float tm = (_e377 / _e378);
    float _e381 = wef_land_sh;
    sh_1 = _e381;
    float _e384 = wef_land_sh;
    if (!((_e384 < 0.0))) {
        vec3 _e392 = wef_rel;
        local_323 = (length(((rd_31 * tm) - _e392)) > 40.0);
    } else {
        local_323 = true;
    }
    bool _e398 = local_323;
    if (_e398) {
        float _e400 = we_body_shade((rd_31 * tm), sun_5, t_45);
        sh_1 = _e400;
    }
    vec3 ambd = mix(lt.amb, (vec3(dot(lt.amb, vec3(0.2126, 0.7152, 0.0722))) * vec3(1.0, 0.96, 0.9)), 0.8);
    vec3 _e416 = acs;
    float _e431 = sh_1;
    vec3 _e436 = aca;
    c_29 = (((((_e416 * lt.sunc) * 1.05) * (0.3 + (0.7 * smoothstep(0.03, 0.45, lt.L.y)))) * mix(0.25, 1.0, _e431)) + (_e436 * ((ambd * 0.5) + (vec3(0.04, 0.04, 0.03) * lt.day))));
    vec3 _e449 = c_29;
    float _e454 = gen_gl_acc;
    c_29 = (_e449 + (vec3(0.06, 0.55, 0.5) * min((1.2 * _e454), 0.3)));
    vec3 _e461 = c_29;
    float _e463 = ws_1;
    c_29 = mix(_e461, (lt.haze * _e463), ((1.0 - exp((-(tm) / 2600.0))) * 0.6));
    uint _e476 = wef_ns;
    vec3 _e478 = c_29;
    float _e479 = tr_3;
    switch (int(_e476)) {
        case 0: wef_sc_r0 = vec4(_e478, _e479); break;
        case 1: wef_sc_r1 = vec4(_e478, _e479); break;
        case 2: wef_sc_r2 = vec4(_e478, _e479); break;
        case 3: wef_sc_r3 = vec4(_e478, _e479); break;
        case 4: wef_sc_r4 = vec4(_e478, _e479); break;
        case 5: wef_sc_r5 = vec4(_e478, _e479); break;
        case 6: wef_sc_r6 = vec4(_e478, _e479); break;
        case 7: wef_sc_r7 = vec4(_e478, _e479); break;
        case 8: wef_sc_r8 = vec4(_e478, _e479); break;
        case 9: wef_sc_r9 = vec4(_e478, _e479); break;
        case 10: wef_sc_r10 = vec4(_e478, _e479); break;
        case 11: wef_sc_r11 = vec4(_e478, _e479); break;
        case 12: wef_sc_r12 = vec4(_e478, _e479); break;
        case 13: wef_sc_r13 = vec4(_e478, _e479); break;
        case 14: wef_sc_r14 = vec4(_e478, _e479); break;
        case 15: wef_sc_r15 = vec4(_e478, _e479); break;
        case 16: wef_sc_r16 = vec4(_e478, _e479); break;
        case 17: wef_sc_r17 = vec4(_e478, _e479); break;
        case 18: wef_sc_r18 = vec4(_e478, _e479); break;
        case 19: wef_sc_r19 = vec4(_e478, _e479); break;
        default: break;
    }
    uint _e483 = wef_ns;
    switch (int(_e483)) {
        case 0: wef_st_r0 = ta_1; break;
        case 1: wef_st_r1 = ta_1; break;
        case 2: wef_st_r2 = ta_1; break;
        case 3: wef_st_r3 = ta_1; break;
        case 4: wef_st_r4 = ta_1; break;
        case 5: wef_st_r5 = ta_1; break;
        case 6: wef_st_r6 = ta_1; break;
        case 7: wef_st_r7 = ta_1; break;
        case 8: wef_st_r8 = ta_1; break;
        case 9: wef_st_r9 = ta_1; break;
        case 10: wef_st_r10 = ta_1; break;
        case 11: wef_st_r11 = ta_1; break;
        case 12: wef_st_r12 = ta_1; break;
        case 13: wef_st_r13 = ta_1; break;
        case 14: wef_st_r14 = ta_1; break;
        case 15: wef_st_r15 = ta_1; break;
        case 16: wef_st_r16 = ta_1; break;
        case 17: wef_st_r17 = ta_1; break;
        case 18: wef_st_r18 = ta_1; break;
        case 19: wef_st_r19 = ta_1; break;
        default: break;
    }
    uint _e487 = wef_ns;
    wef_ns = (_e487 + 1u);
    return;
}

vec4 wef_dust(vec3 rd_32, float t_end, float j_7, float t_46, WefLight lt_1, vec3 sun_6) {
    uint k_40 = 0u;
    uint i_68 = 0u;
    bool local_324 = false;
    bool local_325 = false;
    bool local_326 = false;
    bool local_327 = false;
    float xa = 0.0;
    float xl = 0.0;
    float hwb = 0.0;
    vec4 out_3 = vec4(0.0, 0.0, 0.0, 1.0);
    uint used = 0u;
    uint m_18 = 0u;
    uint best_2 = 0u;
    float bt = 0.0;
    uint q_20 = 0u;
    bool local_328 = false;
    wef_ns = 0u;
    uint _e8 = we_n();
    float tmax_10 = min(t_end, 2400.0);
    if ((_e8 > 0u)) {
        bool loop_init_63 = true;
        while(true) {
            if (!loop_init_63) {
                uint _e39 = k_40;
                k_40 = (_e39 + 1u);
            }
            loop_init_63 = false;
            uint _e15 = k_40;
            if ((_e15 < (2u * _e8))) {
            } else {
                break;
            }
            {
                uint _e19 = k_40;
                vec2 _e20 = wef_hole_reach(_e19, t_46);
                if ((_e20.x > 0.0)) {
                    vec3 _e25 = we_o;
                    uint _e26 = k_40;
                    vec3 _e27 = wef_knot(_e26);
                    vec3 c_53 = (_e25 + _e27);
                    vec2 _e32 = wef_cyl(rd_32, c_53, _e20.x, -30.0, _e20.y);
                    uint _e34 = k_40;
                    wef_march(0u, _e34, rd_32, _e32.x, min(_e32.y, tmax_10), 14, j_7, t_46, lt_1, sun_6);
                }
            }
        }
        bool loop_init_64 = true;
        while(true) {
            if (!loop_init_64) {
                uint _e176 = i_68;
                i_68 = (_e176 + 1u);
            }
            loop_init_64 = false;
            uint _e44 = i_68;
            uint _e45 = wef_run_n();
            if ((_e44 < _e45)) {
            } else {
                break;
            }
            {
                uint _e47 = i_68;
                float _e49 = we_aw(_e47, WE_R_RUN_T);
                if ((t_46 > (_e49 - 0.5))) {
                    uint _e55 = i_68;
                    float _e56 = we_arch_t_out(_e55);
                    local_324 = (t_46 < (_e56 + 6.0));
                } else {
                    local_324 = false;
                }
                bool trail = local_324;
                uint _e62 = i_68;
                vec2 _e63 = wef_run_sink(_e62);
                if (!(trail)) {
                    if ((t_46 > _e63.x)) {
                        local_326 = (t_46 < ((_e63.x + _e63.y) + 9.5));
                    } else {
                        local_326 = false;
                    }
                    bool _e78 = local_326;
                    local_325 = _e78;
                } else {
                    local_325 = true;
                }
                bool _e80 = local_325;
                if (_e80) {
                    float _e83 = wef_end();
                    local_327 = (t_46 < _e83);
                } else {
                    local_327 = false;
                }
                bool _e86 = local_327;
                if (_e86) {
                    uint _e87 = i_68;
                    vec3 _e88 = wef_run_a(_e87);
                    uint _e89 = i_68;
                    vec3 _e90 = wef_run_b(_e89);
                    vec2 dv_10 = (_e90 - _e88).xz;
                    float len_8 = max(length(dv_10), 1.0);
                    vec2 d_43 = (dv_10 / vec2(len_8));
                    xa = -70.0;
                    xl = (len_8 + 100.0);
                    hwb = 85.0;
                    wef_fr = 0.0;
                    uint _e107 = i_68;
                    vec2 _e108 = wef_run_sink(_e107);
                    if ((t_46 < _e108.x)) {
                        uint _e111 = i_68;
                        float _e112 = wef_run_headx(_e111, t_46, _e88, d_43);
                        uint _e113 = i_68;
                        float _e116 = wef_run_headx(_e113, (t_46 - 2.8), _e88, d_43);
                        xa = max((min(_e116, _e112) - 30.0), -70.0);
                        float _e124 = xa;
                        xl = max(((_e112 + 25.0) - _e124), 1.0);
                        hwb = 66.0;
                        vec3 _e131 = we_o;
                        wef_fr = smoothstep(100.0, 160.0, length(((_e131 + _e88) + (vec3(d_43.x, 0.0, d_43.y) * _e112))));
                    }
                    vec3 _e144 = we_o;
                    float _e150 = xa;
                    vec3 a_44 = ((_e144 + _e88) + (vec3(d_43.x, 0.0, d_43.y) * _e150));
                    float _e153 = xl;
                    float _e154 = hwb;
                    vec2 _e169 = wef_obox(rd_32, a_44, d_43, _e153, _e154, (min((_e90.y - _e88.y), 0.0) - 28.0), (max((_e90.y - _e88.y), 0.0) + 95.0));
                    uint _e171 = i_68;
                    wef_march(1u, _e171, rd_32, _e169.x, min(_e169.y, tmax_10), 20, j_7, t_46, lt_1, sun_6);
                }
            }
        }
    }
    bool loop_init_65 = true;
    while(true) {
        if (!loop_init_65) {
            uint _e249 = m_18;
            m_18 = (_e249 + 1u);
        }
        loop_init_65 = false;
        uint _e189 = m_18;
        uint _e191 = wef_ns;
        if ((_e189 < _e191)) {
        } else {
            break;
        }
        {
            best_2 = 0u;
            bt = 1000000000.0;
            q_20 = 0u;
            bool loop_init_66 = true;
            while(true) {
                if (!loop_init_66) {
                    uint _e225 = q_20;
                    q_20 = (_e225 + 1u);
                }
                loop_init_66 = false;
                uint _e199 = q_20;
                uint _e201 = wef_ns;
                if ((_e199 < _e201)) {
                } else {
                    break;
                }
                {
                    uint _e203 = used;
                    uint _e205 = q_20;
                    if (((_e203 & (1u << _e205)) == 0u)) {
                        uint _e213 = q_20;
                        float _e215;
                        switch (int(_e213)) {
                            case 0: _e215 = wef_st_r0; break;
                            case 1: _e215 = wef_st_r1; break;
                            case 2: _e215 = wef_st_r2; break;
                            case 3: _e215 = wef_st_r3; break;
                            case 4: _e215 = wef_st_r4; break;
                            case 5: _e215 = wef_st_r5; break;
                            case 6: _e215 = wef_st_r6; break;
                            case 7: _e215 = wef_st_r7; break;
                            case 8: _e215 = wef_st_r8; break;
                            case 9: _e215 = wef_st_r9; break;
                            case 10: _e215 = wef_st_r10; break;
                            case 11: _e215 = wef_st_r11; break;
                            case 12: _e215 = wef_st_r12; break;
                            case 13: _e215 = wef_st_r13; break;
                            case 14: _e215 = wef_st_r14; break;
                            case 15: _e215 = wef_st_r15; break;
                            case 16: _e215 = wef_st_r16; break;
                            case 17: _e215 = wef_st_r17; break;
                            case 18: _e215 = wef_st_r18; break;
                            default: _e215 = wef_st_r19; break;
                        }
                        float _e216 = bt;
                        local_328 = (_e215 < _e216);
                    } else {
                        local_328 = false;
                    }
                    bool _e219 = local_328;
                    if (_e219) {
                        uint _e221 = q_20;
                        float _e223;
                        switch (int(_e221)) {
                            case 0: _e223 = wef_st_r0; break;
                            case 1: _e223 = wef_st_r1; break;
                            case 2: _e223 = wef_st_r2; break;
                            case 3: _e223 = wef_st_r3; break;
                            case 4: _e223 = wef_st_r4; break;
                            case 5: _e223 = wef_st_r5; break;
                            case 6: _e223 = wef_st_r6; break;
                            case 7: _e223 = wef_st_r7; break;
                            case 8: _e223 = wef_st_r8; break;
                            case 9: _e223 = wef_st_r9; break;
                            case 10: _e223 = wef_st_r10; break;
                            case 11: _e223 = wef_st_r11; break;
                            case 12: _e223 = wef_st_r12; break;
                            case 13: _e223 = wef_st_r13; break;
                            case 14: _e223 = wef_st_r14; break;
                            case 15: _e223 = wef_st_r15; break;
                            case 16: _e223 = wef_st_r16; break;
                            case 17: _e223 = wef_st_r17; break;
                            case 18: _e223 = wef_st_r18; break;
                            default: _e223 = wef_st_r19; break;
                        }
                        bt = _e223;
                        uint _e224 = q_20;
                        best_2 = _e224;
                    }
                }
            }
            uint _e228 = used;
            uint _e230 = best_2;
            used = (_e228 | (1u << _e230));
            uint _e234 = best_2;
            vec4 s_39;
            switch (int(_e234)) {
                case 0: s_39 = wef_sc_r0; break;
                case 1: s_39 = wef_sc_r1; break;
                case 2: s_39 = wef_sc_r2; break;
                case 3: s_39 = wef_sc_r3; break;
                case 4: s_39 = wef_sc_r4; break;
                case 5: s_39 = wef_sc_r5; break;
                case 6: s_39 = wef_sc_r6; break;
                case 7: s_39 = wef_sc_r7; break;
                case 8: s_39 = wef_sc_r8; break;
                case 9: s_39 = wef_sc_r9; break;
                case 10: s_39 = wef_sc_r10; break;
                case 11: s_39 = wef_sc_r11; break;
                case 12: s_39 = wef_sc_r12; break;
                case 13: s_39 = wef_sc_r13; break;
                case 14: s_39 = wef_sc_r14; break;
                case 15: s_39 = wef_sc_r15; break;
                case 16: s_39 = wef_sc_r16; break;
                case 17: s_39 = wef_sc_r17; break;
                case 18: s_39 = wef_sc_r18; break;
                default: s_39 = wef_sc_r19; break;
            }
            vec4 _e237 = out_3;
            float _e241 = out_3.w;
            float _e245 = out_3.w;
            out_3 = vec4((_e237.xyz + (s_39.xyz * _e241)), (_e245 * s_39.w));
        }
    }
    vec4 _e252 = out_3;
    return _e252;
}

float wef_dust_shadow(vec3 p_35, vec3 L_1, float t_47) {
    float tau_3 = 0.0;
    uint k_41 = 0u;
    bool local_329 = false;
    uint _e3 = we_n();
    bool loop_init_67 = true;
    while(true) {
        if (!loop_init_67) {
            uint _e44 = k_41;
            k_41 = (_e44 + 1u);
        }
        loop_init_67 = false;
        uint _e8 = k_41;
        if ((_e8 < (2u * _e3))) {
        } else {
            break;
        }
        {
            uint _e12 = k_41;
            vec2 _e13 = wef_hole_reach(_e12, t_47);
            if (!((_e13.x <= 0.0))) {
                uint _e20 = k_41;
                vec3 _e21 = wef_knot(_e20);
                local_329 = (length((p_35 - _e21).xz) > (_e13.x + 20.0));
            } else {
                local_329 = true;
            }
            bool _e30 = local_329;
            if (_e30) {
                continue;
            }
            uint _e31 = k_41;
            WefHk _e32 = wef_hk(_e31, t_47);
            float _e33 = tau_3;
            vec4 _e39 = wef_hole_dust((p_35 + (L_1 * 10.0)), _e32, t_47, p_35.y, true);
            tau_3 = (_e33 + (_e39.x * 26.0));
        }
    }
    float _e47 = tau_3;
    return exp(-(_e47));
}

float wef_pdet() {
    float _e0 = wef_det();
    bool _e5 = wef_full;
    return (_e5 ? 1.0 : clamp(_e0, 0.35, 1.0));
}

vec4 wef_box(vec3 ro_13, vec3 rv, vec3 lo_3, vec3 hi_3) {
    bool local_330 = false;
    bool local_331 = false;
    vec3 inv_4 = (vec3(1.0) / mix(rv, vec3(1e-6), lessThan(abs(rv), vec3(1e-6))));
    vec3 t1_5 = ((lo_3 - ro_13) * inv_4);
    vec3 t2_ = ((hi_3 - ro_13) * inv_4);
    vec3 tn_4 = min(t1_5, t2_);
    vec3 tf_6 = max(t1_5, t2_);
    float tin_1 = max(max(tn_4.x, tn_4.y), tn_4.z);
    float tout = min(min(tf_6.x, tf_6.y), tf_6.z);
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
    vec3 n_19 = ((tin_1 == tn_4.x) ? vec3(-(sign(rv.x)), 0.0, 0.0) : ((tin_1 == tn_4.y) ? vec3(0.0, -(sign(rv.y)), 0.0) : vec3(0.0, 0.0, -(sign(rv.z)))));
    return vec4(tin_1, n_19);
}

uint wef_bof(int kind_3) {
    return ((kind_3 == 0) ? WEF_B_GRASS : ((kind_3 == 1) ? WEF_B_DIRT : ((kind_3 == 2) ? WEF_B_STONE : ((kind_3 == 3) ? WEF_B_DEEP : ((kind_3 == 4) ? WEF_B_LOG : WEF_B_LEAVES)))));
}

vec3 wef_fuv(vec3 lp_1, vec3 n_3, vec3 sz) {
    vec3 q_49 = ((lp_1 / sz) + vec3(0.5));
    if ((abs(n_3.y) > 0.5)) {
        return vec3(((n_3.y > 0.0) ? 0.0 : 1.0), q_49.x, q_49.z);
    }
    float u_49 = (((abs(n_3.x) > 0.5) ? q_49.z : q_49.x) * (((n_3.x + n_3.z) < 0.0) ? -1.0 : 1.0));
    return vec3(2.0, fract(u_49), (1.0 - q_49.y));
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
    vec3 q_50 = (vec3((uvec3(m_19, (m_19 >> 2u), (m_19 >> 4u)) & uvec3(3u))) - vec3(1.0));
    vec3 r_25 = (vec3((uvec3((m_19 >> 6u), (m_19 >> 8u), (m_19 >> 10u)) & uvec3(3u))) - vec3(1.0));
    return fract(((vec2(((q_50.x + (uv_8.x * q_50.z)) + (uv_8.y * r_25.y)), ((q_50.y + (uv_8.x * r_25.x)) + (uv_8.y * r_25.z))) * 0.99999) + vec2(5e-6)));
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
    uint o_19 = ((3072u + 4u) + (b_23 * 12u));
    uint _e24 = wef_u32_(o_19);
    uint _e27 = wef_u32_((o_19 + 1u));
    vec3 _e40 = wef_565_(((face_2 == 0u) ? (_e24 & 65535u) : ((face_2 == 1u) ? (_e27 & 65535u) : (_e24 >> 16u))));
    uint _e46 = wef_u32_(((o_19 + 2u) + (3u * face_2)));
    if (!(((_e46 & 1u) == 0u))) {
        local_333 = (lod_1 > 3.5);
    } else {
        local_333 = true;
    }
    bool _e57 = local_333;
    if (_e57) {
        return _e40;
    }
    uint _e63 = wef_u32_(((o_19 + 4u) + (3u * face_2)));
    vec2 _e64 = wef_face_st(_e63, uv_9);
    uint _e65 = bs_levels();
    float lv_6 = clamp(lod_1, 0.0, float((_e65 - 1u)));
    vec4 _e76 = bs_sample(_e64, int(((_e46 >> 2u) & 8191u)), lv_6);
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
    uint _e102 = wef_u32_(((o_19 + 3u) + (3u * face_2)));
    if (((_e102 & 1u) != 0u)) {
        vec4 _e112 = bs_sample(_e64, int(((_e102 >> 2u) & 8191u)), lv_6);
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
    float d_44 = (top_2 - lp_2.y);
    uint _e9 = wef_bof(kind_4);
    b_24 = _e9;
    if ((kind_4 >= 10)) {
        b_24 = ((n_4.y > 0.5) ? WEF_B_GRASS : ((n_4.y < -0.5) ? WEF_B_STONE : ((d_44 < 1.0) ? WEF_B_GRASS : ((d_44 < 3.0) ? WEF_B_DIRT : ((d_44 < 6.0) ? WEF_B_STONE : WEF_B_DEEP)))));
    }
    vec3 _e42 = wef_fuv((fract(lp_2) - vec3(0.5)), n_4, vec3(1.0));
    vec3 _e48 = wef_fuv((lp_2 - vec3(64.0)), n_4, (2.0 * e_3));
    vec3 f_37 = ((kind_4 < 10) ? _e48 : _e42);
    uint _e52 = b_24;
    float _e65 = wef_lod(t_49, ((kind_4 < 10) ? (2.0 * max(e_3.x, e_3.z)) : 1.0));
    vec3 _e66 = wef_btex(_e52, uint(f_37.x), f_37.yz, _e65);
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
    int k2_1 = ((d_44 < 1.0) ? 0 : ((d_44 > 6.0) ? 3 : ((d_44 > 3.0) ? 2 : 1)));
    vec3 _e148 = debris_tex(k2_1, px_4, false, (1.0 - (d_44 * 5.0)), seed_18);
    vec3 _e149 = srgb_to_linear(_e148);
    return (_e149 * seam_1);
}

vec3 wef_plit(vec3 tex, vec3 nl_3, vec3 nw, float d_12, vec3 rd_33, WefLight lt_2, float t_50) {
    float sh_2 = 1.0;
    bool local_335 = false;
    vec3 an_3 = abs(nl_3);
    float mcs = ((nl_3.y > 0.5) ? 1.0 : ((nl_3.y < -0.5) ? 0.5 : ((an_3.x > an_3.z) ? 0.6 : 0.8)));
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
    vec3 c_54 = ((tex * mcs) * (((lt_2.amb * (1.5 + (0.6 * nw.y))) + (((lt_2.sunc * max(dot(nw, lt_2.L), 0.0)) * 0.9) * _e60)) + vec3(0.012)));
    float _e68 = wef_fog(d_12);
    return mix(c_54, lt_2.fog, _e68);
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
    vec3 lo_15 = (_e5 + _e6);
    vec3 _e9 = we_o;
    vec3 _e12 = wep_v3_((b_25 + 3u));
    vec3 hi_14 = (_e9 + _e12);
    float g_14 = (pad * (length((0.5 * (lo_15 + hi_14))) + (0.5 * length((hi_14 - lo_15)))));
    vec3 t1_6 = ((lo_15 - vec3(g_14)) * inv);
    vec3 t2_1 = ((hi_14 + vec3(g_14)) * inv);
    vec3 tn_5 = min(t1_6, t2_1);
    vec3 tf_7 = max(t1_6, t2_1);
    float tin_2 = max(max(tn_5.x, tn_5.y), max(tn_5.z, 0.0));
    if ((tin_2 <= min(min(tf_7.x, tf_7.y), tf_7.z))) {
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
    float k_59 = max(-(_e14), 0.0);
    float _e20 = v_11.x;
    float _e23 = v_11.x;
    v_11.x = (_e20 + ((_e23 >= 0.0) ? -(k_59) : k_59));
    float _e30 = v_11.y;
    float _e33 = v_11.y;
    v_11.y = (_e30 + ((_e33 >= 0.0) ? -(k_59) : k_59));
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
    float dx_5 = (float(q_21.x) - 4.0);
    float dz_1 = (float(q_21.z) - 4.0);
    float rxz = sqrt(((dx_5 * dx_5) + (dz_1 * dz_1)));
    if ((ty >= 4u)) {
        float R_6 = (float(h_14) * 0.1);
        float dy_3 = (float(q_21.y) - 4.0);
        float rr_9 = length(vec3(dx_5, dy_3, dz_1));
        if ((rr_9 > ((R_6 + 0.35) - (0.9 * _e15)))) {
            return -1;
        }
        if ((ty == 4u)) {
            return ((_e15 > 0.88) ? 7 : 2);
        }
        if ((ty == 5u)) {
            return ((dy_3 > (R_6 * 0.35)) ? 0 : 1);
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
    float y_5 = float((q_21.y - h_14));
    if ((ty == 2u)) {
        if ((q_21.y >= 3)) {
            local_342 = (y_5 <= 2.0);
        } else {
            local_342 = false;
        }
        bool _e140 = local_342;
        if (_e140) {
            local_343 = (rxz <= (((2.0 - y_5) * 0.75) + 0.5));
        } else {
            local_343 = false;
        }
        bool _e151 = local_343;
        leaf = _e151;
    } else {
        if ((ty == 3u)) {
            if ((y_5 >= 1.0)) {
                local_344 = (y_5 <= 1.0);
            } else {
                local_344 = false;
            }
            bool _e161 = local_344;
            if (_e161) {
                local_345 = (length(vec2((dx_5 - 1.0), dz_1)) <= 3.6);
            } else {
                local_345 = false;
            }
            bool _e171 = local_345;
            if (!(_e171)) {
                if ((y_5 == 2.0)) {
                    local_347 = (length(vec2((dx_5 - 1.0), dz_1)) <= 2.2);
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
            float rc_5 = (((ty == 1u) ? 2.1 : 2.6) - ((y_5 >= 2.0) ? 1.0 : 0.0));
            if ((y_5 >= -1.0)) {
                local_348 = (y_5 <= 2.0);
            } else {
                local_348 = false;
            }
            bool _e207 = local_348;
            if (_e207) {
                local_349 = (rxz <= rc_5);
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
    vec3 hi_15 = vec3(9.0, 12.0, 9.0);
    vec3 inv_5 = (vec3(1.0) / mix(rv_1, vec3(1e-6), lessThan(abs(rv_1), vec3(1e-6))));
    vec3 t1_7 = (-(ro_14) * inv_5);
    vec3 t2_2 = ((hi_15 - ro_14) * inv_5);
    vec3 tn_6 = min(t1_7, t2_2);
    vec3 tf_8 = max(t1_7, t2_2);
    t0_3 = max(max(max(tn_6.x, tn_6.y), tn_6.z), 0.0);
    float t9_ = min(min(tf_8.x, tf_8.y), tf_8.z);
    float _e38 = t0_3;
    if ((_e38 >= t9_)) {
        return vec4(-1.0, 0.0, 0.0, 0.0);
    }
    float _e45 = t0_3;
    vec3 p_47 = (ro_14 + (rv_1 * (_e45 + 0.001)));
    q_22 = ivec3(clamp(floor(p_47), vec3(0.0), (hi_15 - vec3(1.0))));
    ivec3 st_3 = ivec3(sign(rv_1));
    vec3 dl = abs(inv_5);
    ivec3 _e62 = q_22;
    ivec3 _e64 = q_22;
    sm = ((mix(vec3(_e62), (vec3(_e64) + vec3(1.0)), greaterThan(rv_1, vec3(0.0))) - ro_14) * inv_5);
    float _e88 = t0_3;
    float _e98 = t0_3;
    nrm_1 = ((_e98 == tn_6.x) ? vec3(-(sign(rv_1.x)), 0.0, 0.0) : ((_e88 == tn_6.y) ? vec3(0.0, -(sign(rv_1.y)), 0.0) : vec3(0.0, 0.0, -(sign(rv_1.z)))));
    bool loop_init_68 = true;
    while(true) {
        if (!loop_init_68) {
            int _e206 = i_71;
            i_71 = (_e206 + 1);
        }
        loop_init_68 = false;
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
                q_22.x = (_e156 + st_3.x);
                nrm_1 = vec3(-(float(st_3.x)), 0.0, 0.0);
            } else {
                float _e166 = sm.y;
                float _e168 = sm.z;
                if ((_e166 < _e168)) {
                    float _e171 = sm.y;
                    t0_3 = _e171;
                    float _e174 = sm.y;
                    sm.y = (_e174 + dl.y);
                    int _e179 = q_22.y;
                    q_22.y = (_e179 + st_3.y);
                    nrm_1 = vec3(0.0, -(float(st_3.y)), 0.0);
                } else {
                    float _e189 = sm.z;
                    t0_3 = _e189;
                    float _e192 = sm.z;
                    sm.z = (_e192 + dl.z);
                    int _e197 = q_22.z;
                    q_22.z = (_e197 + st_3.z);
                    nrm_1 = vec3(0.0, 0.0, -(float(st_3.z)));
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
    float d_45 = (top_3 - lp_4.y);
    uint _e9 = wef_bof(kind_5);
    b_26 = _e9;
    if ((kind_5 >= 10)) {
        b_26 = ((n_6.y > 0.5) ? WEF_B_GRASS : ((n_6.y < -0.5) ? WEF_B_STONE : ((d_45 < 1.0) ? WEF_B_GRASS : ((d_45 < 3.0) ? WEF_B_DIRT : ((d_45 < 6.0) ? WEF_B_STONE : WEF_B_DEEP)))));
    }
    uint _e36 = b_26;
    return _e36;
}

vec3 wef_face_fb(int kind_6, vec3 lp_5, vec3 n_7, float top_4, float seed_20, float t_53, vec3 e_5) {
    uint b_27 = 0u;
    float d_46 = (top_4 - lp_5.y);
    uint _e9 = wef_bof(kind_6);
    b_27 = _e9;
    if ((kind_6 >= 10)) {
        b_27 = ((n_7.y > 0.5) ? WEF_B_GRASS : ((n_7.y < -0.5) ? WEF_B_STONE : ((d_46 < 1.0) ? WEF_B_GRASS : ((d_46 < 3.0) ? WEF_B_DIRT : ((d_46 < 6.0) ? WEF_B_STONE : WEF_B_DEEP)))));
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
    int k2_2 = ((d_46 < 1.0) ? 0 : ((d_46 > 6.0) ? 3 : ((d_46 > 3.0) ? 2 : 1)));
    vec3 _e114 = debris_tex(k2_2, px_5, false, (1.0 - (d_46 * 5.0)), seed_20);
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
    vec3 out_6 = vec3(ax_5.z, 0.0, -(ax_5.x));
    if (slab) {
        mat3x3 m_34 = mat3x3(out_6, vec3(0.0, 1.0, 0.0), ax_5);
        vec3 _e29 = ro_15;
        vec3 _e31 = wef_rot(_e29, ax_5, -(an_1));
        ro_15 = (_e31 * m_34);
        vec3 _e33 = rv_2;
        vec3 _e35 = wef_rot(_e33, ax_5, -(an_1));
        rv_2 = (_e35 * m_34);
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
    vec3 lp_10 = (_e179 + (_e180 * _e182));
    vec4 _e185 = bh;
    vec3 _e187 = wef_rot(_e185.yzw, ax_5, an_1);
    nw_1 = _e187;
    if (slab) {
        float _e190 = bh.y;
        float _e193 = bh.z;
        float _e199 = bh.w;
        vec3 _e202 = wef_rot((((out_6 * _e190) + vec3(0.0, _e193, 0.0)) + (ax_5 * _e199)), ax_5, an_1);
        nw_1 = _e202;
    }
    vec3 vlp = (fract((lp_10 + vec3(4.5))) - vec3(0.5));
    vec3 flp = (lp_10 + vec3(64.0));
    if (lump) {
        int _e224 = wef_ok;
        vec4 _e228 = bh;
        float _e231 = bh.x;
        uint _e232 = wef_vox_b(_e224, hty_1, (lp_10 + vec3(4.5)), _e228.yzw, _e231, id_1);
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
    float dt_6 = clamp((t_55 - _e38), 0.0, _e41);
    float _e47 = _group_0_binding_4_fs.view_params.w;
    float _e53 = _group_0_binding_4_fs.resolution.y;
    float px_a = ((4.0 * _e47) / _e53);
    float pad_1 = (near_2 ? px_a : 0.0);
    vec3 inv_6 = (vec3(1.0) / mix(rd_35, vec3(1e-6), lessThan(abs(rd_35), vec3(1e-6))));
    float _e67 = wef_pdet();
    uint _e69 = md_at(20483u);
    bool loop_init_69 = true;
    while(true) {
        if (!loop_init_69) {
            uint _e545 = su;
            su = (_e545 + 1u);
        }
        loop_init_69 = false;
        uint _e72 = su;
        if ((_e72 < _e69)) {
        } else {
            break;
        }
        {
            uint _e76 = su;
            uint sp_2 = (20752u + (8u * _e76));
            float _e79 = best_4;
            bool _e80 = wep_in(sp_2, inv_6, _e79, pad_1);
            if (!(_e80)) {
                continue;
            }
            uint _e84 = md_at((sp_2 + 6u));
            g_5 = (_e84 & 65535u);
            bool loop_init_70 = true;
            while(true) {
                if (!loop_init_70) {
                    uint _e542 = g_5;
                    g_5 = (_e542 + 1u);
                }
                loop_init_70 = false;
                uint _e88 = g_5;
                if ((_e88 < ((_e84 & 65535u) + (_e84 >> 16u)))) {
                } else {
                    break;
                }
                {
                    uint _e97 = g_5;
                    uint gb = (21520u + (8u * _e97));
                    float _e100 = best_4;
                    bool _e101 = wep_in(gb, inv_6, _e100, pad_1);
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
                            hd = length(((_e157 + _e115) + (_e159 * (_e162 + (_e165 * dt_6)))));
                            float _e171 = hd;
                            grow = mix(1.0, 2.2, smoothstep(110.0, 260.0, _e171));
                        }
                    }
                    uint _e180 = md_at((gb + 6u));
                    p_36 = (_e180 & 65535u);
                    bool loop_init_71 = true;
                    while(true) {
                        if (!loop_init_71) {
                            uint _e539 = p_36;
                            p_36 = (_e539 + 1u);
                        }
                        loop_init_71 = false;
                        uint _e184 = p_36;
                        if ((_e184 < ((_e180 & 65535u) + (_e180 >> 16u)))) {
                        } else {
                            break;
                        }
                        {
                            uint _e193 = p_36;
                            uint b_44 = (25616u + (WEP_W * _e193));
                            uint _e198 = md_at((b_44 + 10u));
                            uint cl = ((_e198 >> 2u) & 7u);
                            uint bk_3 = ((_e198 >> 5u) & 7u);
                            uint idx = (_e198 >> 16u);
                            uint _e211 = md_at((b_44 + 3u));
                            vec2 _e212 = we_unpackh(_e211);
                            uint _e215 = md_at((b_44 + 4u));
                            vec2 _e216 = we_unpackh(_e215);
                            uint _e219 = md_at((b_44 + 5u));
                            vec2 _e220 = we_unpackh(_e219);
                            vec3 _e222 = we_o;
                            vec3 _e223 = wep_v3_(b_44);
                            vec3 c_55 = ((_e222 + _e223) + (vec3(_e212.x, _e212.y, _e216.x) * dt_6));
                            lv_2 = clamp((_e216.y + (_e220.x * dt_6)), 0.0, 1.0);
                            float tp_4 = dot(c_55, rd_35);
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
                                uint _e260 = md_at((b_44 + 7u));
                                vec2 _e261 = we_unpackh(_e260);
                                uint _e266 = md_at((b_44 + 8u));
                                vec2 _e267 = we_unpackh(_e266);
                                vec3 e0_ = vec3(_e261.x, _e261.y, _e267.x);
                                if ((bk_3 >= 6u)) {
                                    float dc_3 = length(c_55);
                                    float _e273 = lv_2;
                                    lv_2 = ((_e273 * smoothstep(12.0, 40.0, dc_3)) * mix(min((2.0 / max(e0_.x, e0_.z)), 1.0), 1.0, smoothstep(120.0, 200.0, dc_3)));
                                    kind_8 = ((bk_3 == 7u) ? 11 : 10);
                                }
                                float _e296 = lv_2;
                                if ((_e296 <= 0.02)) {
                                    continue;
                                }
                                uint _e301 = md_at((b_44 + 6u));
                                vec2 _e302 = we_unpackh(_e301);
                                float rb0_ = _e302.x;
                                float _e304 = lv_2;
                                if (((rb0_ * _e304) < ((tp_4 * px_a) * 0.08))) {
                                    continue;
                                }
                                float _e310 = lv_2;
                                float rb_2 = ((rb0_ * _e310) + (near_2 ? (tp_4 * px_a) : 0.0));
                                float _e317 = best_4;
                                if (!(((tp_4 - rb_2) > _e317))) {
                                    local_362 = (length((c_55 - (rd_35 * tp_4))) > rb_2);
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
                                    uint _e416 = md_at((b_44 + 7u));
                                    vec2 _e417 = we_unpackh(_e416);
                                    float _e419 = grow;
                                    float es_2 = (_e417.x * _e419);
                                    uint _e424 = md_at((b_44 + 8u));
                                    vec2 _e425 = we_unpackh(_e424);
                                    if (((_e417.y + (_e425.x * dt_6)) < -(es_2))) {
                                        continue;
                                    }
                                    lump_1 = (es_2 > 0.75);
                                    float _e435 = lv_2;
                                    hR_1 = (min(es_2, 4.2) * _e435);
                                    float _e437 = lv_2;
                                    float _e441 = hR_1;
                                    bool _e445 = lump_1;
                                    e_7 = (_e445 ? vec3((_e441 + 0.6)) : vec3((0.5 * _e437)));
                                    if ((es_2 < ((tp_4 * px_a) * 0.06))) {
                                        continue;
                                    }
                                    vec3 _e451 = e_7;
                                    float rb_3 = (length(_e451) + (near_2 ? (tp_4 * px_a) : 0.0));
                                    float _e458 = best_4;
                                    if (!(((tp_4 - rb_3) > _e458))) {
                                        local_367 = (length((c_55 - (rd_35 * tp_4))) > rb_3);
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
                                    float rb_4 = (0.9 + (near_2 ? (tp_4 * px_a) : 0.0));
                                    if (!((tp_4 < 0.5))) {
                                        float _e492 = best_4;
                                        local_368 = ((tp_4 - rb_4) > _e492);
                                    } else {
                                        local_368 = true;
                                    }
                                    bool _e495 = local_368;
                                    if (!(_e495)) {
                                        local_369 = (length((c_55 - (rd_35 * tp_4))) > rb_4);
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
                            float _e516 = wep_f((b_44 + 11u));
                            float an_4 = (_e516 + (_e220.y * dt_6));
                            vec3 _e520 = e_7;
                            uint _e523 = md_at((b_44 + 9u));
                            vec3 _e524 = wep_axis(_e523);
                            int _e525 = kind_8;
                            bool _e526 = lump_1;
                            float _e527 = hR_1;
                            uint _e528 = id_2;
                            float _e529 = fseed_1;
                            float _e530 = lv_2;
                            float _e531 = best_4;
                            vec4 _e532 = wep_draw(rd_35, c_55, _e520, _e524, an_4, _e525, _e526, _e527, _e528, _e529, _e530, _e531, lt_4, t_55);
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

vec3 wef_lens(vec3 col_4, float t_56, WefLight lt_5) {
    float keep_1 = 1.0;
    float shine = 0.0;
    uint e_9 = 0u;
    bool local_372 = false;
    bool local_373 = false;
    uint i_72 = 0u;
    uint _e3 = we_n();
    vec4 _e6 = _group_0_binding_4_fs.resolution;
    vec2 res = _e6.xy;
    vec2 pxy = wef_px;
    uint _e14 = wep_nev();
    bool loop_init_72 = true;
    while(true) {
        if (!loop_init_72) {
            uint _e224 = e_9;
            e_9 = (_e224 + 1u);
        }
        loop_init_72 = false;
        uint _e17 = e_9;
        if ((_e17 < _e14)) {
        } else {
            break;
        }
        {
            uint _e21 = e_9;
            uint eb_1 = (74768u + (8u * _e21));
            uint _e24 = md_at(eb_1);
            vec3 _e26 = we_o;
            vec3 _e29 = wep_v3_((eb_1 + 4u));
            float dk_1 = length((_e26 + _e29));
            if (!((_e24 == 2u))) {
                local_372 = (dk_1 > 150.0);
            } else {
                local_372 = true;
            }
            bool _e40 = local_372;
            if (_e40) {
                continue;
            }
            uint _e43 = md_at((eb_1 + 3u));
            bool bite_1 = (_e24 == 1u);
            {
                float _e48 = wep_f((eb_1 + 1u));
                float a0_4 = (t_56 - _e48);
                float a_45 = (a0_4 - min((dk_1 / 70.0), 2.5));
                if (!((a_45 < 0.0))) {
                    local_373 = (a_45 > 22.0);
                } else {
                    local_373 = true;
                }
                bool _e63 = local_373;
                if (_e63) {
                    continue;
                }
                float vis_4 = (smoothstep(150.0, 70.0, dk_1) * (bite_1 ? 0.7 : 1.0));
                uint sk_4 = (((_e43 * 2u) + _e24) + 7u);
                i_72 = 0u;
                bool loop_init_73 = true;
                while(true) {
                    if (!loop_init_73) {
                        uint _e221 = i_72;
                        i_72 = (_e221 + 1u);
                    }
                    loop_init_73 = false;
                    uint _e78 = i_72;
                    if ((_e78 < 11u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e81 = i_72;
                        float _e83 = wef_ph(_e81, sk_4, 20u);
                        float t0_8 = (0.4 + (1.6 * _e83));
                        float age_2 = (a_45 - t0_8);
                        if ((age_2 <= 0.0)) {
                            continue;
                        }
                        uint _e91 = i_72;
                        float _e93 = wef_ph(_e91, sk_4, 21u);
                        uint _e98 = i_72;
                        float _e100 = wef_ph(_e98, sk_4, 22u);
                        vec2 c_56 = (vec2((0.04 + (0.92 * _e93)), (0.03 + (0.85 * pow(_e100, 1.6)))) * res);
                        uint _e109 = i_72;
                        float _e111 = wef_ph(_e109, sk_4, 23u);
                        float r_26 = ((0.014 + (0.04 * pow(_e111, 1.4))) * res.y);
                        vec2 d0_ = (pxy - c_56);
                        if ((dot(d0_, d0_) > ((4.0 * r_26) * r_26))) {
                            continue;
                        }
                        uint _e129 = i_72;
                        float _e131 = wef_ph(_e129, sk_4, 24u);
                        float life_1 = (smoothstep(0.0, 0.06, age_2) * (1.0 - smoothstep(5.0, 14.0, (age_2 + (5.0 * _e131)))));
                        uint _e141 = i_72;
                        float _e143 = wef_ph(_e141, sk_4, 25u);
                        float rot_1 = (6.2831855 * _e143);
                        uint _e153 = i_72;
                        float _e155 = wef_ph(_e153, sk_4, 26u);
                        vec2 e_22 = vec2((((d0_.x * cos(rot_1)) + (d0_.y * sin(rot_1))) / (1.0 + (0.5 * _e155))), ((-(d0_.x) * sin(rot_1)) + (d0_.y * cos(rot_1))));
                        float th_11 = atan(e_22.y, e_22.x);
                        float q_51 = ((length(e_22) / r_26) * ((1.0 + (0.06 * sin(((3.0 * th_11) + rot_1)))) + (0.04 * sin(((5.0 * th_11) - rot_1)))));
                        float body = (1.0 - smoothstep(0.25, 1.35, q_51));
                        uint _e196 = i_72;
                        float _e198 = wef_ph(_e196, sk_4, 27u);
                        float op_2 = (((0.12 + (0.3 * pow(_e198, 0.8))) * life_1) * vis_4);
                        float _e207 = keep_1;
                        keep_1 = (_e207 * (1.0 - (body * op_2)));
                        float _e212 = shine;
                        shine = (_e212 + ((body * smoothstep(0.3, -0.9, (d0_.y / r_26))) * op_2));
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
    float asp = (_e6 / _e10);
    vec2 q_52 = ((uv_10 - vec2(0.5)) * vec2(asp, 1.0));
    float roll_1 = ((0.32 * sin(((t_57 - cw.x) * 0.55))) + (0.06 * (t_57 - cw.x)));
    vec2 qr = vec2(((q_52.x * cos(roll_1)) - (q_52.y * sin(roll_1))), ((q_52.x * sin(roll_1)) + (q_52.y * cos(roll_1))));
    vec3 _e52 = world_offset(((qr / vec2(asp, 1.0)) + vec2(0.5)), 0.5);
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
    uint n_20 = uint(clamp(_e2, 0.0, 64.0));
    if ((n_20 == 0u)) {
        return vec2(0.0);
    }
    float _e12 = we_w(8728u);
    if ((t_60 <= _e12)) {
        float _e16 = we_w((8728u + 1u));
        return vec2(_e16, 0.0);
    }
    float _e24 = we_w((8728u + (3u * (n_20 - 1u))));
    if ((t_60 >= _e24)) {
        float _e31 = we_w(((8728u + (3u * n_20)) - 2u));
        return vec2(_e31, 0.0);
    }
    hi_4 = (n_20 - 1u);
    bool loop_init_74 = true;
    while(true) {
        if (!loop_init_74) {
            int _e63 = k_44;
            k_44 = (_e63 + 1);
        }
        loop_init_74 = false;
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
            uint m_35 = ((_e53 + _e54) / 2u);
            float _e61 = we_w((8728u + (3u * m_35)));
            if ((_e61 <= t_60)) {
                lo_4 = m_35;
            } else {
                hi_4 = m_35;
            }
        }
    }
    uint _e67 = lo_4;
    float _e70 = we_w((8728u + (3u * _e67)));
    uint _e72 = hi_4;
    float _e75 = we_w((8728u + (3u * _e72)));
    float dt_7 = max((_e75 - _e70), 1e-6);
    uint _e80 = lo_4;
    float _e85 = we_w(((8728u + (3u * _e80)) + 1u));
    uint _e87 = lo_4;
    float _e92 = we_w(((8728u + (3u * _e87)) + 2u));
    float m0_4 = (_e92 * dt_7);
    uint _e95 = hi_4;
    float _e100 = we_w(((8728u + (3u * _e95)) + 1u));
    uint _e102 = hi_4;
    float _e107 = we_w(((8728u + (3u * _e102)) + 2u));
    float m1_4 = (_e107 * dt_7);
    float u_50 = ((t_60 - _e70) / dt_7);
    float u2_3 = (u_50 * u_50);
    float dh_3 = ((((((6.0 * u2_3) - (6.0 * u_50)) * _e85) + ((((3.0 * u2_3) - (4.0 * u_50)) + 1.0) * m0_4)) + (((-6.0 * u2_3) + (6.0 * u_50)) * _e100)) + (((3.0 * u2_3) - (2.0 * u_50)) * m1_4));
    float _e141 = we_herm(_e85, m0_4, _e100, m1_4, u_50);
    return vec2(_e141, (dh_3 / dt_7));
}

vec4 wef_eye(float t_61, vec2 cw_1) {
    float s_18 = 0.0;
    float bd_1 = 1000000000.0;
    int k_45 = 0;
    int k_46 = 0;
    float _e3 = wef_eye_t;
    if ((t_61 == _e3)) {
        vec4 _e6 = wef_eye_c;
        return _e6;
    }
    vec3 _e8 = we_o;
    vec3 cam_7 = -(_e8);
    float _e11 = we_w(WE_EYE_T);
    if ((_e11 > 0.0)) {
        float _e14 = wef_tip();
        vec2 _e15 = wef_eye_sv(t_61);
        float _e17 = we_w(WE_EYE_T);
        float _e19 = we_w(8709u);
        float _e21 = we_w(8710u);
        float _e23 = we_w(8711u);
        vec3 st_4 = vec3(_e19, _e21, _e23);
        float _e27 = we_w(8707u);
        float _e30 = we_w(8708u);
        float uu = clamp((((t_61 - _e17) - _e27) / max(_e30, 0.001)), 0.0, 1.0);
        float m_36 = (((uu * uu) * uu) * ((uu * ((6.0 * uu) - 15.0)) + 10.0));
        wef_eye_t = t_61;
        wef_eye_v = _e15.y;
        vec3 _e52 = we_point(_e15.x);
        wef_eye_c = vec4(((mix(st_4, _e52, m_36) - cam_7) * (1.0 - smoothstep((_e14 - 0.3), _e14, t_61))), _e15.x);
        vec4 _e64 = wef_eye_c;
        return _e64;
    }
    float _e65 = we_head(t_61);
    s_18 = _e65;
    bool loop_init_75 = true;
    while(true) {
        if (!loop_init_75) {
            int _e84 = k_45;
            k_45 = (_e84 + 1);
        }
        loop_init_75 = false;
        int _e71 = k_45;
        if ((_e71 < 26)) {
        } else {
            break;
        }
        {
            int _e74 = k_45;
            float sk_5 = (_e65 - (float(_e74) * 20.0));
            vec3 _e79 = we_point(sk_5);
            float dd_12 = length((_e79 - cam_7));
            float _e82 = bd_1;
            if ((dd_12 < _e82)) {
                bd_1 = dd_12;
                s_18 = sk_5;
            }
        }
    }
    bool loop_init_76 = true;
    while(true) {
        if (!loop_init_76) {
            int _e100 = k_46;
            k_46 = (_e100 + 1);
        }
        loop_init_76 = false;
        int _e89 = k_46;
        if ((_e89 < 3)) {
        } else {
            break;
        }
        {
            float _e92 = s_18;
            float _e93 = s_18;
            vec3 _e94 = we_point(_e93);
            float _e96 = s_18;
            vec3 _e97 = we_tangent(_e96);
            s_18 = (_e92 + dot((cam_7 - _e94), _e97));
        }
    }
    float ts_1 = max(cw_1.y, (cw_1.x + 1.5));
    float _e108 = s_18;
    vec3 _e109 = we_point(_e108);
    float _e117 = s_18;
    return vec4(((_e109 - cam_7) * (1.0 - smoothstep((ts_1 - 0.3), ts_1, t_61))), _e117);
}

vec3 wef_tlight(vec3 P, vec3 n_10, vec3 rd_36, vec4 E, vec3 D, float t_62, float tf_1) {
    vec3 y_6 = (P - E.xyz);
    float z_6 = dot(y_6, D);
    vec3 lat = (y_6 - (D * z_6));
    float r_27 = length(lat);
    vec3 out_7 = (lat / vec3(max(r_27, 0.001)));
    float gap = max((WB_RT - r_27), 0.0);
    vec3 _e21 = we_throat_far(t_62);
    vec3 _e24 = we_throat_glow((E.w + z_6), t_62);
    vec3 wall_1 = (((_e24 * 4.0) * exp((-(gap) / 6.0))) * clamp(((0.85 * dot(n_10, out_7)) + 0.15), 0.0, 1.0));
    vec3 ahead = ((_e21 * 3.0) * clamp(dot(n_10, D), 0.0, 1.0));
    vec3 rim = (((_e21 * 2.4) * pow((1.0 - clamp(dot(n_10, -(rd_36)), 0.0, 1.0)), 3.0)) * clamp(dot(rd_36, D), 0.0, 1.0));
    float ao_1 = mix(0.55, 1.0, smoothstep(0.5, 3.0, gap));
    vec4 _e65 = _group_0_binding_4_fs.sun;
    vec3 Ls = normalize((_e65.xyz + vec3(0.0, 0.03, 0.0)));
    vec3 day_4 = (((vec3(0.6, 0.65, 0.75) * (0.75 + (0.25 * n_10.y))) + ((vec3(1.1, 1.05, 0.95) * max(dot(n_10, Ls), 0.0)) * smoothstep(-0.05, 0.1, Ls.y))) * smoothstep((tf_1 - 2.9), (tf_1 - 1.9), t_62));
    return (((((wall_1 + ahead) + day_4) * ao_1) + rim) + vec3(0.012, 0.014, 0.018));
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

vec3 wef_caught(vec3 col0_, vec2 uv_11, vec3 rd_37, float t_64, vec2 cw_2, WefLight lt_6, vec4 th_1) {
    vec3 col_5 = vec3(0.0);
    float best_5 = 0.0;
    vec3 bcol = vec3(0.0);
    int hsel = 0;
    uint hbk = 0u;
    vec3 hlp = vec3(0.0);
    vec3 hnl = vec3(0.0);
    vec3 hsz = vec3(1.0);
    int hkind = 0;
    uint hid = 0u;
    vec3 hnw = vec3(0.0);
    uint hty = 0u;
    float hsh = 1.0;
    float motes = 0.0;
    ivec3 last = ivec3(-99999);
    int q_24 = 0;
    bool local_381 = false;
    bool local_382 = false;
    bool local_383 = false;
    uint bk_2 = 0u;
    bool local_384 = false;
    bool local_385 = false;
    bool local_386 = false;
    int cc = 0;
    bool local_387 = false;
    bool local_388 = false;
    bool local_389 = false;
    bool local_390 = false;
    bool local_391 = false;
    vec3 _e7 = wef_rdr(uv_11, t_64, cw_2);
    float _e9 = we_w(WE_EYE_T);
    bool eyed = (_e9 > 0.0);
    float _e14 = we_w(WE_EYE_T);
    float tc_4 = (eyed ? _e14 : cw_2.x);
    float _e21 = wef_tip();
    float ts_2 = (eyed ? _e21 : max(cw_2.y, (cw_2.x + 1.5)));
    float _e24 = we_w(8707u);
    float bl = (eyed ? _e24 : 0.7);
    float u_51 = (t_64 - tc_4);
    float beat = (smoothstep(0.1, 0.35, u_51) * (1.0 - smoothstep(bl, (bl + 0.6), u_51)));
    float go = smoothstep(bl, (bl + 1.6), u_51);
    bool _e40 = wef_inside(t_64);
    if (!(_e40)) {
        float dk_2 = (eyed ? smoothstep(0.06, WEF_SHUT_D, u_51) : (0.9 * smoothstep(0.15, 0.55, u_51)));
        return (col0_ * (1.0 - (dk_2 * (1.0 - smoothstep((ts_2 - 0.6), (ts_2 + 0.3), t_64)))));
    }
    vec4 _e62 = wef_eye(t_64, cw_2);
    vec3 _e64 = we_tangent(_e62.w);
    vec3 D_1 = normalize(_e64);
    vec3 U0_ = ((abs(D_1.y) > 0.9) ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0));
    vec3 U_1 = normalize(cross(D_1, U0_));
    vec3 V = cross(D_1, U_1);
    float wall_2 = min(th_1.w, 400.0);
    col_5 = ((th_1.w >= 100000000.0) ? col0_ : th_1.xyz);
    float sg_1 = max((t_64 - (ts_2 - 2.4)), 0.0);
    float sf = ((_e62.w + (15.0 * max((u_51 - bl), 0.0))) - (((6.0 * sg_1) * sg_1) * sg_1));
    float dens_1 = (0.26 + (0.3 * exp((-(max((u_51 - 1.0), 0.0)) / 2.5))));
    best_5 = wall_2;
    float _e150 = we_head_v(t_64);
    float _e152 = wef_eye_v;
    float spd = ((go * clamp(((eyed ? _e152 : _e150) / 70.0), 0.25, 1.6)) * (1.0 + (1.3 * smoothstep((ts_2 - 2.4), (ts_2 - 0.1), t_64))));
    float tmax_11 = min(wall_2, 70.0);
    bool loop_init_77 = true;
    while(true) {
        if (!loop_init_77) {
            int _e591 = q_24;
            q_24 = (_e591 + 1);
        }
        loop_init_77 = false;
        int _e178 = q_24;
        if ((_e178 < 12)) {
        } else {
            break;
        }
        {
            if ((go <= 0.0)) {
                break;
            }
            int _e184 = q_24;
            float tq_3 = (1.5 + (((tmax_11 - 1.5) * (float(_e184) + 0.5)) / float(12)));
            float _e193 = best_5;
            if ((tq_3 > _e193)) {
                break;
            }
            vec3 y_7 = ((_e7 * tq_3) - _e62.xyz);
            float z_7 = dot(y_7, D_1);
            vec3 lat_1 = (y_7 - (D_1 * z_7));
            float r_28 = length(lat_1);
            float th0_ = atan(dot(lat_1, V), dot(lat_1, U_1));
            ivec3 cell_4 = ivec3(int(floor(((z_7 + sf) / 4.0))), int(floor((((th0_ / 6.2831855) + 0.5) * 10.0))), int(floor((r_28 / 3.6))));
            ivec3 _e223 = last;
            if (!(all(equal(cell_4, _e223)))) {
                local_381 = (cell_4.z > 3);
            } else {
                local_381 = true;
            }
            bool _e233 = local_381;
            if (_e233) {
                continue;
            }
            last = cell_4;
            uint id_4 = uint(((((cell_4.x * 7919) + (cell_4.y * 131)) + (cell_4.z * 17)) + 100000));
            float _e250 = wef_ph(id_4, 152u, 1u);
            if ((_e250 < 0.3)) {
                float _e257 = wef_ph(id_4, 152u, 2u);
                float am = (((float(cell_4.x) + _e257) * 4.0) - sf);
                float _e266 = wef_ph(id_4, 152u, 3u);
                float gm = ((((float(cell_4.y) + _e266) / 10.0) - 0.5) * 6.2831855);
                float _e278 = wef_ph(id_4, 152u, 4u);
                float rm = ((float(cell_4.z) + _e278) * 3.6);
                vec3 w0_2 = ((_e62.xyz + (D_1 * am)) + (((U_1 * cos(gm)) + (V * sin(gm))) * rm));
                float ln_1 = (0.15 + (1.2 * spd));
                float b_45 = dot(_e7, D_1);
                float dd0_ = dot(_e7, w0_2);
                float ee = dot(D_1, w0_2);
                float den2_ = max((1.0 - (b_45 * b_45)), 0.0001);
                float sc_4 = clamp((((b_45 * dd0_) - ee) / den2_), 0.0, ln_1);
                float tr_4 = (dd0_ + (b_45 * sc_4));
                if ((tr_4 > 0.5)) {
                    float _e315 = best_5;
                    local_382 = (tr_4 < _e315);
                } else {
                    local_382 = false;
                }
                bool _e318 = local_382;
                if (_e318) {
                    float dm_1 = (length(((w0_2 + (D_1 * sc_4)) - (_e7 * tr_4))) / (0.012 + (tr_4 * 0.0012)));
                    float _e329 = motes;
                    motes = (_e329 + ((exp((-(dm_1) * dm_1)) * (1.0 - ((sc_4 / max(ln_1, 0.001)) * 0.7))) * smoothstep(3.0, 8.0, tr_4)));
                }
            }
            float _e348 = wef_ph(id_4, 151u, 1u);
            if ((_e348 > dens_1)) {
                continue;
            }
            float _e356 = wef_ph(id_4, 151u, 2u);
            float a_46 = (((float(cell_4.x) + 0.3) + (0.4 * _e356)) * 4.0);
            float _e368 = wef_ph(id_4, 151u, 3u);
            float ang_11 = (((((float(cell_4.y) + 0.3) + (0.4 * _e368)) / 10.0) - 0.5) * 6.2831855);
            float _e384 = wef_ph(id_4, 151u, 4u);
            float _e392 = wef_ph(id_4, 151u, 5u);
            float rr_10 = clamp(((((float(cell_4.z) + 0.3) + (0.4 * _e384)) * 3.6) + (0.8 * abs(sin(((t_64 * (1.5 + (_e392 * 2.0))) + float(id_4)))))), 4.2, 13.5);
            vec3 c_57 = ((_e62.xyz + (D_1 * (a_46 - sf))) + (((U_1 * cos(ang_11)) + (V * sin(ang_11))) * rr_10));
            float _e421 = wef_ph(id_4, 151u, 6u);
            float es_3 = ((0.3 + (0.2 * _e421)) * smoothstep(3.0, 6.0, length(c_57)));
            float _e433 = wef_ph(id_4, 151u, 7u);
            float _e436 = wef_ph(id_4, 151u, 8u);
            float _e439 = wef_ph(id_4, 151u, 9u);
            vec3 ax_12 = normalize(((vec3(_e433, _e436, _e439) - vec3(0.5)) + vec3(0.0, 0.0, 0.001)));
            float _e452 = wef_ph(id_4, 151u, 10u);
            float an_5 = ((0.8 + (3.0 * _e452)) * t_64);
            vec3 _e460 = wef_rot(-(c_57), ax_12, -(an_5));
            vec3 _e462 = wef_rot(_e7, ax_12, -(an_5));
            float _e465 = wef_ph(id_4, 151u, 11u);
            float _e473 = wef_ph(id_4, 151u, 12u);
            vec3 e_23 = vec3(es_3, (es_3 * (0.75 + (0.4 * _e465))), (es_3 * (0.8 + (0.3 * _e473))));
            vec4 _e481 = wef_box(_e460, _e462, -(e_23), e_23);
            if (!((_e481.x < 0.5))) {
                float _e489 = best_5;
                local_383 = (_e481.x > _e489);
            } else {
                local_383 = true;
            }
            bool _e492 = local_383;
            if (_e492) {
                continue;
            }
            best_5 = _e481.x;
            float _e496 = wef_ph(id_4, 151u, 13u);
            int kind_10 = ((_e496 > 0.92) ? 3 : ((_e496 > 0.82) ? 5 : ((_e496 > 0.72) ? 4 : ((_e496 > 0.55) ? 0 : ((_e496 > 0.3) ? 2 : 1)))));
            vec3 lp_11 = (_e460 + (_e462 * _e481.x));
            float _e523 = wef_ph(id_4, 151u, 15u);
            uint sp_3 = uint((_e523 * 3.99));
            uint _e527 = wef_bof(kind_10);
            bk_2 = _e527;
            uint _e529 = bk_2;
            float _e534 = wef_ph(id_4, 151u, 15u);
            if ((kind_10 == 2)) {
                float _e544 = wef_ph(id_4, 151u, 14u);
                local_384 = (_e544 > 0.7);
            } else {
                local_384 = false;
            }
            bool _e548 = local_384;
            bk_2 = (_e548 ? ((_e534 > 0.75) ? WEF_B_DIAMOND : WEF_B_IRON) : _e529);
            uint _e550 = bk_2;
            uint _e551 = bk_2;
            if (!((kind_10 == 4))) {
                local_385 = (kind_10 == 5);
            } else {
                local_385 = true;
            }
            bool _e561 = local_385;
            bk_2 = (_e561 ? (_e551 + sp_3) : _e550);
            uint _e563 = bk_2;
            float _e568 = wef_ph(id_4, 151u, 15u);
            if ((kind_10 == 1)) {
                float _e578 = wef_ph(id_4, 151u, 14u);
                local_386 = (_e578 > 0.75);
            } else {
                local_386 = false;
            }
            bool _e582 = local_386;
            bk_2 = (_e582 ? ((_e568 > 0.5) ? WEF_B_COBBLE : WEF_B_GRAVEL) : _e563);
            hsel = 1;
            uint _e585 = bk_2;
            hbk = _e585;
            hlp = lp_11;
            hnl = _e481.yzw;
            hsz = (2.0 * e_23);
            hkind = kind_10;
            hid = id_4;
            vec3 _e590 = wef_rot(_e481.yzw, ax_12, an_5);
            hnw = _e590;
        }
    }
    if ((go > 0.0)) {
        float z0_2 = dot(-(_e62.xyz), D_1);
        float z1_ = dot(((_e7 * tmax_11) - _e62.xyz), D_1);
        int c0_2 = int(floor((((min(z0_2, z1_) + sf) - 10.0) / 22.0)));
        int c1_1 = int(floor((((max(z0_2, z1_) + sf) + 10.0) / 22.0)));
        cc = c0_2;
        bool loop_init_78 = true;
        while(true) {
            if (!loop_init_78) {
                int _e875 = cc;
                cc = (_e875 + 1);
            }
            loop_init_78 = false;
            int _e620 = cc;
            if ((_e620 <= min(c1_1, (c0_2 + 5)))) {
            } else {
                break;
            }
            {
                int _e625 = cc;
                uint id_5 = uint((_e625 + 100000));
                float _e631 = wef_ph(id_5, 161u, 1u);
                if ((_e631 > mix(0.6, 0.97, exp((-(max((u_51 - bl), 0.0)) / 2.5))))) {
                    continue;
                }
                float _e645 = wef_ph(id_5, 161u, 2u);
                float _e652 = wef_ph(id_5, 161u, 3u);
                float _e659 = wef_ph(id_5, 161u, 4u);
                uint ty_4 = ((_e659 > 0.82) ? (4u + uint((_e652 * 2.0))) : uint((_e645 * 4.0)));
                float _e665 = wef_ph(id_5, 161u, 5u);
                int h_32 = ((ty_4 >= 4u) ? 26 : (4 + int((_e665 * 3.99))));
                int _e675 = cc;
                float ga = (((float(_e675) + 0.5) * 22.0) - sf);
                float _e684 = wef_ph(id_5, 161u, 6u);
                float gg = (_e684 * 6.2831855);
                float rad_4 = ((ty_4 >= 4u) ? 7.0 : 10.5);
                vec3 cen = ((_e62.xyz + (D_1 * ga)) + (((U_1 * cos(gg)) + (V * sin(gg))) * rad_4));
                float tc2_ = dot(cen, _e7);
                float _e704 = best_5;
                if (!((length(cen) > (_e704 + 9.0)))) {
                    local_387 = (tc2_ < -8.0);
                } else {
                    local_387 = true;
                }
                bool _e714 = local_387;
                if (!(_e714)) {
                    local_388 = (length((cen - (_e7 * tc2_))) > ((ty_4 >= 4u) ? 4.5 : 8.5));
                } else {
                    local_388 = true;
                }
                bool _e728 = local_388;
                if (_e728) {
                    continue;
                }
                vec3 tax = normalize(cross(D_1, ((U_1 * cos((gg + 1.3))) + (V * sin((gg + 1.3))))));
                float _e742 = wef_ph(id_5, 161u, 7u);
                float _e750 = wef_ph(id_5, 161u, 8u);
                float tan_ = ((t_64 * (0.35 + (0.4 * _e742))) + (_e750 * 6.28));
                vec3 mid = ((ty_4 >= 4u) ? vec3(4.5) : vec3(4.5, (0.5 + (0.5 * float((h_32 + 3)))), 4.5));
                vec3 _e771 = wef_rot(-(cen), tax, -(tan_));
                vec3 ro_18 = (_e771 + mid);
                vec3 _e774 = wef_rot(_e7, tax, -(tan_));
                vec4 _e775 = wef_obj(ro_18, _e774, ty_4, h_32, id_5);
                if (!((_e775.x < 0.5))) {
                    float _e783 = best_5;
                    local_389 = (_e775.x > _e783);
                } else {
                    local_389 = true;
                }
                bool _e786 = local_389;
                if (_e786) {
                    continue;
                }
                best_5 = _e775.x;
                vec3 lp_12 = (ro_18 + (_e774 * _e775.x));
                int k_60 = wef_ok;
                vec3 _e794 = wef_rot(_e775.yzw, tax, tan_);
                vec3 po = ((_e7 * _e775.x) - _e62.xyz);
                vec3 _e807 = wef_rot(normalize(((po - (D_1 * dot(po, D_1))) + vec3(0.0001))), tax, -(tan_));
                vec3 la_2 = abs(_e807);
                ivec3 st_5 = ((la_2.x > max(la_2.y, la_2.z)) ? ivec3(int(sign(_e807.x)), 0, 0) : ((la_2.y > la_2.z) ? ivec3(0, int(sign(_e807.y)), 0) : ivec3(0, 0, int(sign(_e807.z)))));
                ivec3 qn = (ivec3(floor((lp_12 - (_e775.yzw * 0.5)))) + st_5);
                if (all(greaterThanEqual(qn, ivec3(0)))) {
                    local_390 = all(lessThanEqual(qn, ivec3(8, 11, 8)));
                } else {
                    local_390 = false;
                }
                bool _e857 = local_390;
                if (_e857) {
                    int _e860 = wef_occ(ty_4, h_32, qn, id_5);
                    local_391 = (_e860 >= 0);
                } else {
                    local_391 = false;
                }
                bool _e864 = local_391;
                float sh_4 = (_e864 ? 0.4 : 1.0);
                hsel = 2;
                hkind = k_60;
                hty = ty_4;
                hlp = lp_12;
                hnl = _e775.yzw;
                hid = id_5;
                hnw = _e794;
                hsh = (sh_4 * smoothstep(3.0, 6.0, _e775.x));
            }
        }
    }
    int _e878 = hsel;
    if ((_e878 != 0)) {
        float _e881 = best_5;
        vec3 _e883 = hnw;
        vec3 _e884 = wef_tlight((_e7 * _e881), _e883, _e7, _e62, D_1, t_64, ts_2);
        int _e885 = hsel;
        if ((_e885 == 1)) {
            uint _e888 = hbk;
            vec3 _e889 = hlp;
            vec3 _e890 = hnl;
            vec3 _e891 = hsz;
            float _e892 = best_5;
            int _e893 = hkind;
            uint _e894 = hid;
            vec3 _e898 = wef_block_col(_e888, _e889, _e890, _e891, _e892, _e893, float((_e894 % 37u)));
            bcol = (_e898 * _e884);
        } else {
            int _e900 = hkind;
            uint _e901 = hty;
            vec3 _e902 = hlp;
            vec3 _e903 = hnl;
            float _e904 = best_5;
            uint _e905 = hid;
            vec3 _e906 = wef_vox_col(_e900, _e901, _e902, _e903, _e904, _e905);
            float _e908 = hsh;
            bcol = ((_e906 * _e884) * _e908);
        }
    }
    float _e910 = best_5;
    if ((_e910 < wall_2)) {
        vec3 _e912 = bcol;
        col_5 = _e912;
    }
    vec3 _e913 = col_5;
    float _e918 = motes;
    col_5 = (_e913 + (vec3(0.00875, 0.02975, 0.056) * min(_e918, 1.5)));
    if ((spd > 0.01)) {
        float fw = dot(D_1, _e7);
        vec3 pv = (_e7 - (D_1 * fw));
        float rad_5 = (length(pv) / max(fw, 0.05));
        float ang2_ = atan(dot(pv, V), dot(pv, U_1));
        float lr_2 = log(max(rad_5, 0.02));
        float gust = (0.7 + ((0.3 * sin((t_64 * 2.3))) * sin(((t_64 * 0.9) + 1.0))));
        float lane = floor((ang2_ * 38.0));
        float _e965 = wef_vh(vec2(lane, 7.0));
        float ph_3 = (((lr_2 * 3.0) - ((t_64 * (5.0 + (9.0 * spd))) * gust)) + (_e965 * 20.0));
        float _e971 = wef_vh(vec2(lane, floor(ph_3)));
        float streak_1 = ((smoothstep(0.9, 0.98, _e971) * smoothstep(0.0, 0.25, fract(ph_3))) * smoothstep(1.0, 0.45, fract(ph_3)));
        float thin = smoothstep(0.25, 0.0, ((abs((fract((ang2_ * 38.0)) - 0.5)) * 2.0) - 0.6));
        vec3 _e998 = col_5;
        col_5 = (_e998 + (((((vec3(0.0015, 0.0051, 0.0096) * streak_1) * thin) * spd) * smoothstep(0.08, 0.6, rad_5)) * ((fw < 0.0) ? 0.0 : 1.0)));
        vec2 q2_4 = ((uv_11 - vec2(0.5)) * 2.0);
        vec3 _e1022 = col_5;
        col_5 = (_e1022 * (1.0 - (((0.12 * spd) * dot(q2_4, q2_4)) * 0.5)));
    }
    float fw2_ = dot(D_1, _e7);
    vec3 ahead_1 = (vec3(0.02, 0.068, 0.128) * exp((-((1.0 - fw2_)) * 14.0)));
    vec3 _e1044 = col_5;
    col_5 = mix(_e1044, ahead_1, (beat * 0.9));
    vec3 _e1048 = col_5;
    col_5 = (_e1048 * mix(1.0, smoothstep((bl - 0.1), (bl + 0.6), u_51), (1.0 - step((bl + 0.6), u_51))));
    vec3 _e1062 = col_5;
    return _e1062;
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

bool wef_sees_out(WeHit hit_5) {
    bool local_397 = false;
    if ((hit_5.d >= 100000000.0)) {
        vec4 _e6 = we_throat_miss();
        local_397 = (_e6.w >= 100000000.0);
    } else {
        local_397 = false;
    }
    bool _e11 = local_397;
    return _e11;
}

vec3 wef_lean_col(StageIn in_4, WeHit hit_6) {
    vec4 th_2 = vec4(0.0);
    WefLight lt_7 = WefLight(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0);
    float _e2 = now();
    vec2 _e3 = wef_catch();
    vec4 _e4 = we_throat_miss();
    th_2 = _e4;
    if ((hit_6.d < 100000000.0)) {
        vec3 _e10 = wef_pre_bc;
        th_2 = vec4(_e10, hit_6.d);
    }
    vec4 _e17 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(in_4.uv)), 0.0);
    vec3 _e19 = srgb_to_linear(_e17.xyz);
    vec3 _e24 = world_offset(in_4.uv, RAY_DEPTH);
    WefLight _e26 = lt_7;
    vec4 _e27 = th_2;
    vec3 _e28 = wef_caught(_e19, in_4.uv, normalize(_e24), _e2, _e3, _e26, _e27);
    return _e28;
}

vec4 wef_lean_view(StageIn in_5, WeHit hit_7) {
    vec3 _e2 = wef_lean_col(in_5, hit_7);
    vec3 _e6 = linear_to_srgb(max(_e2, vec3(0.0)));
    return vec4(_e6, 1.0);
}

vec3 wef_line(vec3 lr, float scene_len_4, float time_4) {
    vec3 acc_1 = vec3(0.0);
    uint i_73 = 0u;
    bool local_398 = false;
    bool local_399 = false;
    bool local_400 = false;
    bool local_401 = false;
    bool loop_init_79 = true;
    while(true) {
        if (!loop_init_79) {
            uint _e183 = i_73;
            i_73 = (_e183 + 1u);
        }
        loop_init_79 = false;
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
            vec2 dv_11 = (_e28 - _e26).xz;
            float len_9 = max(length(dv_11), 1.0);
            vec2 d_47 = (dv_11 / vec2(len_9));
            vec2 q_53 = (lr.xz - _e26.xz);
            float x_29 = dot(q_53, d_47);
            float v_20 = ((q_53.x * d_47.y) - (q_53.y * d_47.x));
            uint _e47 = i_73;
            bool _e48 = we_run_dive(_e47);
            float x0_6 = (_e48 ? 45.0 : 8.0);
            uint _e54 = i_73;
            float _e59 = wef_vn(vec2((x_29 * 0.12), (float(_e54) * 7.0)));
            float wander = ((_e59 - 0.5) * 5.0);
            float _e69 = _group_0_binding_4_fs.resolution.w;
            float lw = clamp(((scene_len_4 * 3.0) * _e69), 0.2, 6.0);
            if (!((abs((v_20 - wander)) > (4.0 * lw)))) {
                local_399 = (x_29 < x0_6);
            } else {
                local_399 = true;
            }
            bool _e84 = local_399;
            if (!(_e84)) {
                local_400 = (x_29 > (len_9 - 13.6));
            } else {
                local_400 = true;
            }
            bool _e92 = local_400;
            if (_e92) {
                continue;
            }
            uint _e93 = i_73;
            float _e95 = wef_run_pass(_e93, (x_29 / len_9));
            float ap_2 = (time_4 - _e95);
            if (!((ap_2 <= 0.0))) {
                local_401 = (ap_2 > 1.8);
            } else {
                local_401 = true;
            }
            bool _e105 = local_401;
            if (_e105) {
                continue;
            }
            uint _e113 = i_73;
            float _e118 = wef_vh(vec2(floor((x_29 / (2.5 * sqrt((lw / 1.1))))), (float(_e113) + 51.0)));
            float piece = step(0.4, _e118);
            float line = exp(((-((v_20 - wander)) * (v_20 - wander)) / ((2.0 * lw) * lw)));
            float fl_2 = (0.55 + (0.45 * sin(((time_4 * 37.0) + (x_29 * 1.7)))));
            float _e159 = wef_fog(scene_len_4);
            float g_15 = ((((((piece * line) * fl_2) * smoothstep(1.5, 0.5, ap_2)) * (0.75 + (0.25 * exp((-(ap_2) / 0.3))))) * smoothstep(0.0, 0.06, ap_2)) * (1.0 - _e159));
            vec3 _e163 = acc_1;
            acc_1 = (_e163 + ((vec3(0.08, 0.75, 0.68) * min((mix(0.5, 3.6, smoothstep(12.0, 200.0, scene_len_4)) * g_15), 0.9)) * smoothstep(3.0, 14.0, scene_len_4)));
        }
    }
    vec3 _e186 = acc_1;
    return _e186;
}

WeOut worldeater(StageIn in_6, uint stage_given, vec4 up_1, float up_t) {
    vec2 uv_12 = vec2(0.0);
    float d_13 = 0.0;
    vec3 rel = vec3(0.0);
    bool local_402 = false;
    float hd_1 = WE_MISS;
    vec3 bc = vec3(0.0);
    bool local_403 = false;
    vec4 dc_1 = vec4(0.0, 0.0, 0.0, 1.0);
    float cs_1 = 1.0;
    bool local_404 = false;
    bool local_405 = false;
    float ds = 1.0;
    bool local_406 = false;
    bool local_407 = false;
    bool local_408 = false;
    bool local_409 = false;
    vec4 lay = vec4(0.0);
    float fl = 0.0;
    vec3 col_6 = vec3(0.0);
    uint k_47 = 1u;
    bool local_410 = false;
    bool local_411 = false;
    bool local_412 = false;
    bool local_413 = false;
    bool local_414 = false;
    float t_land = 0.0;
    float ta_2 = 0.0;
    float tb_3 = 0.0;
    float prev = 0.0;
    float found_1 = -1.0;
    int i_74 = 0;
    bool local_415 = false;
    float lo_5 = 0.0;
    float hi_5 = 0.0;
    int b_29 = 0;
    bool local_416 = false;
    vec3 c_33 = vec3(0.0);
    bool local_417 = false;
    bool local_418 = false;
    bool local_419 = false;
    uint k_48 = 0u;
    float R_3 = 0.0;
    bool local_420 = false;
    bool local_421 = false;
    bool local_422 = false;
    bool local_423 = false;
    bool local_424 = false;
    WeHit hit_8 = WeHit(0.0, vec3(0.0), vec3(0.0), 0u, 0.0, 0.0, 0u, 0u, vec2(0.0), 0.0, 0.0, 0.0, 0.0, vec3(0.0), 0.0);
    float t_end_1 = 0.0;
    vec4 th_3 = vec4(0.0, 0.0, 0.0, 1000000000.0);
    vec4 pc_2 = vec4(1000000000.0, 0.0, 0.0, 0.0);
    bool local_425 = false;
    bool local_426 = false;
    float cs_2 = 0.0;
    bool local_427 = false;
    bool local_428 = false;
    uv_12 = in_6.uv;
    float _e6 = now();
    we_begin();
    wef_begin(_e6);
    WefLight _e7 = wef_light();
    if (true) {
        vec4 _e13 = _group_0_binding_4_fs.resolution;
        ivec2 full = ivec2(_e13.xy);
        ivec2 q_54 = (ivec2(floor(in_6.position.xy)) * 2);
        ivec2 q1_2 = min((q_54 + ivec2(1)), (full - ivec2(1)));
        vec4 _e35 = _group_0_binding_4_fs.resolution;
        float _e38 = depth_at(((vec2(q_54) + vec2(0.5)) * _e35.zw));
        vec4 _e49 = _group_0_binding_4_fs.resolution;
        float _e52 = depth_at(((vec2(float(q1_2.x), float(q_54.y)) + vec2(0.5)) * _e49.zw));
        vec4 _e63 = _group_0_binding_4_fs.resolution;
        float _e66 = depth_at(((vec2(float(q_54.x), float(q1_2.y)) + vec2(0.5)) * _e63.zw));
        vec4 _e73 = _group_0_binding_4_fs.resolution;
        float _e76 = depth_at(((vec2(q1_2) + vec2(0.5)) * _e73.zw));
        ivec2 hq_3 = ivec2(floor(in_6.position.xy));
        d_13 = ((((hq_3.x + hq_3.y) & 1) == 0) ? max(max(_e38, _e52), max(_e66, _e76)) : min(min(_e38, _e52), min(_e66, _e76)));
        vec4 _e101 = _group_0_binding_4_fs.resolution;
        uv_12 = ((vec2(q_54) + vec2(1.0)) * _e101.zw);
    } else {
        vec2 _e104 = uv_12;
        float _e105 = depth_at(_e104);
        d_13 = _e105;
    }
    float _e106 = d_13;
    bool _e107 = is_sky(_e106);
    vec2 _e108 = uv_12;
    float _e109 = d_13;
    vec3 _e112 = world_offset(_e108, (_e107 ? 0.5 : _e109));
    rel = _e112;
    vec3 _e114 = rel;
    float scene_len_5 = (!(_e107) ? length(_e114) : 1000000000.0);
    vec2 _e119 = uv_12;
    vec3 _e121 = world_offset(_e119, RAY_DEPTH);
    vec3 rd_38 = normalize(_e121);
    vec4 _e125 = _group_0_binding_4_fs.sun;
    vec3 sun_9 = _e125.xyz;
    float _e141 = ign((in_6.position.xy + vec2((fract((_e6 * 7.0)) * 37.0), (fract((_e6 * 3.0)) * 11.0))));
    vec3 _e142 = rel;
    vec3 _e144 = we_o;
    vec3 lr_3 = (_e142 - _e144);
    wef_loc = vec4(lr_3.xz, (_e107 ? 0.0 : lr_3.y), pow(((0.06 * min(scene_len_5, 2000.0)) + 8.0), 2.0));
    vec2 _e160 = wef_catch();
    bool _e161 = wef_inside(_e6);
    wef_clear = 0.0;
    if ((_e160.x > 0.0)) {
        local_402 = (_e6 > (_e160.y - 0.5));
    } else {
        local_402 = false;
    }
    bool _e174 = local_402;
    if (_e174) {
        wef_clear = (1.0 - smoothstep((_e160.y + 1.0), (_e160.y + 3.5), _e6));
    }
    wef_earth = vec3(0.1, 0.082, 0.065);
    if (!(_e107)) {
        vec2 _e193 = uv_12;
        vec4 _e195 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e193)), 0.0);
        vec3 _e197 = srgb_to_linear(_e195.xyz);
        float sl = dot(_e197, vec3(0.2126, 0.7152, 0.0722));
        wef_earth = (vec3(1.0, 0.9, 0.76) * clamp((sl * 0.28), 0.045, 0.22));
    }
    if (true) {
        bool _e220 = wef_gone(_e6);
        if (!(_e161)) {
            local_403 = !(_e220);
        } else {
            local_403 = false;
        }
        bool _e226 = local_403;
        if (_e226) {
            WeHit _e230 = we_eye_hit_at(vec3(0.0), rd_38, scene_len_5, _e6, -1000000000.0);
            if ((_e230.d < scene_len_5)) {
                hd_1 = _e230.d;
                vec3 _e234 = we_body_colour(_e230, rd_38, sun_9, _e6);
                bc = _e234;
            }
        }
        float _e235 = hd_1;
        float t_end_2 = min(scene_len_5, _e235);
        wef_land_sh = -1.0;
        if (!(_e161)) {
            vec4 _e246 = wef_dust(rd_38, t_end_2, _e141, _e6, _e7, sun_9);
            dc_1 = _e246;
        }
        if (all(equal(floor(in_6.position.xy), vec2(0.0)))) {
            local_404 = (_e6 > WE_BREACH);
        } else {
            local_404 = false;
        }
        bool _e261 = local_404;
        if (_e261) {
            local_405 = (_e7.L.y > 0.03);
        } else {
            local_405 = false;
        }
        bool _e269 = local_405;
        if (_e269) {
            float _e274 = we_body_shade(vec3(0.0, 0.5, 0.0), sun_9, _e6);
            cs_1 = _e274;
        }
        vec4 _e276 = wef_pieces(rd_38, t_end_2, _e6, _e7, true);
        float pn_1 = _e276.x;
        if (!(_e107)) {
            float _e283 = hd_1;
            local_406 = (_e283 >= scene_len_5);
        } else {
            local_406 = false;
        }
        bool _e286 = local_406;
        if (_e286) {
            if ((_e6 > WE_BREACH)) {
                local_407 = (_e7.L.y > 0.03);
            } else {
                local_407 = false;
            }
            bool _e296 = local_407;
            if (_e296) {
                local_408 = !(_e220);
            } else {
                local_408 = false;
            }
            bool _e301 = local_408;
            if (_e301) {
                vec3 _e302 = rel;
                float _e303 = we_body_shade(_e302, sun_9, _e6);
                ds = mix(0.42, 1.0, _e303);
            }
            if ((_e7.L.y > 0.03)) {
                float _e313 = wef_det();
                local_409 = (_e313 > 0.75);
            } else {
                local_409 = false;
            }
            bool _e317 = local_409;
            if (_e317) {
                float _e318 = ds;
                vec3 _e319 = rel;
                vec3 _e321 = we_o;
                float _e324 = wef_dust_shadow((_e319 - _e321), _e7.L, _e6);
                ds = (_e318 * mix(1.0, _e324, 0.75));
            }
        }
        vec4 _e329 = dc_1;
        lay = _e329;
        if (!(_e107)) {
            vec4 _e332 = lay;
            vec3 _e334 = wef_line(lr_3, scene_len_5, _e6);
            float _e336 = lay.w;
            float _e340 = lay.w;
            lay = vec4((_e332.xyz + (_e334 * _e336)), _e340);
        }
        float _e344 = hd_1;
        if ((_e344 < scene_len_5)) {
            vec4 _e346 = dc_1;
            float _e349 = dc_1.w;
            vec3 _e350 = bc;
            lay = vec4((_e346.xyz + (_e349 * _e350)), 0.0);
            fl = 2.0;
        }
        vec4 _e356 = lay;
        float _e359 = cs_1;
        float _e360 = fl;
        float _e362 = ds;
        return WeOut(_e356, vec4(min(t_end_2, 60000.0), (_e359 + _e360), pn_1, _e362));
    }
    vec2 _e367 = uv_12;
    vec4 _e369 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e367)), 0.0);
    vec3 _e371 = srgb_to_linear(_e369.xyz);
    col_6 = _e371;
    if (!(_e107)) {
        uint _e374 = we_n();
        bool loop_init_80 = true;
        while(true) {
            if (!loop_init_80) {
                uint _e465 = k_47;
                k_47 = (_e465 + 2u);
            }
            loop_init_80 = false;
            uint _e377 = k_47;
            if ((_e377 < (2u * _e374))) {
            } else {
                break;
            }
            {
                uint _e381 = k_47;
                float _e382 = wef_ti(_e381);
                float ai_3 = (_e6 - _e382);
                if ((ai_3 > -1.6)) {
                    local_410 = (ai_3 < 0.15);
                } else {
                    local_410 = false;
                }
                bool _e391 = local_410;
                if (_e391) {
                    uint _e392 = k_47;
                    vec3 _e393 = wef_knot(_e392);
                    float rr_11 = length((lr_3 - _e393).xz);
                    float amt = ((smoothstep(-1.6, -0.1, ai_3) * smoothstep(0.15, 0.0, ai_3)) * smoothstep(60.0, 30.0, rr_11));
                    if ((amt > 0.0)) {
                        float _e413 = _group_0_binding_4_fs.resolution.y;
                        float _e417 = _group_0_binding_4_fs.view_params.w;
                        float fpx = (_e413 / (2.0 * tan((_e417 * 0.5))));
                        float a_47 = (min(((0.35 * fpx) / max(scene_len_5, 1.0)), 3.0) * amt);
                        float ph_4 = dot(floor(lr_3.xz), vec2(0.37, 0.71));
                        vec2 o_20 = (vec2(sin(((_e6 * 41.0) + (ph_4 * 5.0))), cos(((_e6 * 37.0) + (ph_4 * 3.0)))) * a_47);
                        vec2 _e454 = uv_12;
                        vec4 _e457 = _group_0_binding_4_fs.resolution;
                        vec4 _e462 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e454 + (o_20 * _e457.zw)))), 0.0);
                        vec3 _e464 = srgb_to_linear(_e462.xyz);
                        col_6 = _e464;
                    }
                }
            }
        }
    }
    if (!(_e107)) {
        int _e473 = wef_m.arch;
        local_411 = (_e473 >= 0);
    } else {
        local_411 = false;
    }
    bool _e477 = local_411;
    if (_e477) {
        vec3 _e480 = wef_m.at;
        float rr_12 = length((lr_3 - _e480).xz);
        int _e489 = wef_m.arch;
        float _e492 = we_aw(uint(_e489), WE_R_RUN_T);
        float amt_1 = (smoothstep(40.0, 10.0, rr_12) * smoothstep(0.0, 1.0, (_e6 - _e492)));
        if ((amt_1 > 0.0)) {
            float _e503 = _group_0_binding_4_fs.resolution.y;
            float _e507 = _group_0_binding_4_fs.view_params.w;
            float fpx_1 = (_e503 / (2.0 * tan((_e507 * 0.5))));
            float a_48 = (min(((0.25 * fpx_1) / max(scene_len_5, 1.0)), 2.0) * amt_1);
            float ph_5 = dot(floor(lr_3.xz), vec2(0.37, 0.71));
            vec2 o_21 = (vec2(sin(((_e6 * 43.0) + (ph_5 * 5.0))), cos(((_e6 * 39.0) + (ph_5 * 3.0)))) * a_48);
            vec2 _e544 = uv_12;
            vec4 _e547 = _group_0_binding_4_fs.resolution;
            vec4 _e552 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e544 + (o_21 * _e547.zw)))), 0.0);
            vec3 _e554 = srgb_to_linear(_e552.xyz);
            col_6 = _e554;
        }
    }
    if (!(_e107)) {
        vec3 _e556 = col_6;
        vec3 _e557 = wef_line(lr_3, scene_len_5, _e6);
        col_6 = (_e556 + _e557);
    }
    if (WE_STANDIN_MOUND) {
        local_412 = !(_e107);
    } else {
        local_412 = false;
    }
    bool _e564 = local_412;
    if (_e564) {
        float _e569 = wef_m.dome;
        local_413 = (_e569 > 0.01);
    } else {
        local_413 = false;
    }
    bool _e573 = local_413;
    if (_e573) {
        vec3 _e577 = wef_m.dome_at;
        vec2 xk = (lr_3.xz - _e577.xz);
        float _e584 = wef_m.dome_at.y;
        float _e593 = wef_m.dome_at.y;
        float gr = (smoothstep(5.0, 2.0, (lr_3.y - _e584)) * smoothstep(-8.0, -4.0, (lr_3.y - _e593)));
        if ((gr > 0.0)) {
            local_414 = (dot(xk, xk) < 2632.5);
        } else {
            local_414 = false;
        }
        bool _e607 = local_414;
        if (_e607) {
            float _e610 = wef_m.dome;
            vec2 _e613 = wef_crack(xk, (_e610 / WE_DOME_H));
            float fd = (gr * smoothstep(49.5, 18.0, length(xk)));
            float core_5 = (clamp(_e613.x, 0.0, 1.0) * fd);
            vec3 _e622 = col_6;
            col_6 = (_e622 * (1.0 - ((0.35 * clamp(_e613.y, 0.0, 1.0)) * fd)));
            vec3 _e631 = col_6;
            col_6 = mix(_e631, (vec3(0.05, 0.5, 0.46) * (0.8 + (0.2 * sin((_e6 * 9.0))))), (0.7 * core_5));
        }
    }
    t_land = scene_len_5;
    if (WE_STANDIN_MOUND) {
        float by_1 = wef_m.dome_at.y;
        float _e656 = wef_m.dome;
        if ((_e656 > 0.05)) {
            float top_11 = ((0.0 * 1.25) + 0.5);
            tb_3 = min((scene_len_5 + 4.0), 4000.0);
            if ((abs(rd_38.y) > 1e-5)) {
                float _e676 = we_o.y;
                float ya_2 = (((_e676 + by_1) - 2.5) / rd_38.y);
                float _e684 = we_o.y;
                float yb_2 = (((_e684 + by_1) + top_11) / rd_38.y);
                float _e689 = ta_2;
                ta_2 = max(_e689, min(ya_2, yb_2));
                float _e692 = tb_3;
                tb_3 = min(_e692, max(ya_2, yb_2));
            }
            float _e695 = tb_3;
            float _e696 = ta_2;
            if ((_e695 > _e696)) {
                float _e698 = ta_2;
                prev = _e698;
                bool loop_init_81 = true;
                while(true) {
                    if (!loop_init_81) {
                        int _e761 = i_74;
                        i_74 = (_e761 + 1);
                    }
                    loop_init_81 = false;
                    int _e705 = i_74;
                    if ((_e705 <= 64)) {
                    } else {
                        break;
                    }
                    {
                        float _e707 = ta_2;
                        float _e708 = tb_3;
                        float _e709 = ta_2;
                        int _e711 = i_74;
                        float tt_4 = (_e707 + (((_e708 - _e709) * (float(_e711) + (0.5 * _e141))) / float(64)));
                        vec3 _e722 = we_o;
                        vec3 p_48 = ((rd_38 * tt_4) - _e722);
                        float _e725 = wef_lift(p_48.xz, _e6);
                        if ((_e725 > 0.05)) {
                            local_415 = (p_48.y < (by_1 + _e725));
                        } else {
                            local_415 = false;
                        }
                        bool _e734 = local_415;
                        if (_e734) {
                            float _e735 = prev;
                            lo_5 = _e735;
                            hi_5 = tt_4;
                            b_29 = 0;
                            bool loop_init_82 = true;
                            while(true) {
                                if (!loop_init_82) {
                                    int _e757 = b_29;
                                    b_29 = (_e757 + 1);
                                }
                                loop_init_82 = false;
                                int _e740 = b_29;
                                if ((_e740 < 6)) {
                                } else {
                                    break;
                                }
                                {
                                    float _e743 = lo_5;
                                    float _e744 = hi_5;
                                    float m_37 = (0.5 * (_e743 + _e744));
                                    vec3 _e750 = we_o;
                                    vec3 pm_2 = ((rd_38 * m_37) - _e750);
                                    float _e754 = wef_lift(pm_2.xz, _e6);
                                    if ((pm_2.y < (by_1 + _e754))) {
                                        hi_5 = m_37;
                                    } else {
                                        lo_5 = m_37;
                                    }
                                }
                            }
                            float _e760 = hi_5;
                            found_1 = _e760;
                            break;
                        }
                        prev = tt_4;
                    }
                }
                float _e764 = found_1;
                if ((_e764 > 0.0)) {
                    float _e769 = found_1;
                    local_416 = (_e769 < (scene_len_5 + 3.0));
                } else {
                    local_416 = false;
                }
                bool _e774 = local_416;
                if (_e774) {
                    float _e775 = found_1;
                    vec3 _e778 = we_o;
                    vec3 p_49 = ((rd_38 * _e775) - _e778);
                    float _e781 = wef_lift(p_49.xz, _e6);
                    vec3 _e783 = we_o;
                    vec3 _e790 = project_rel((_e783 + vec3(p_49.x, (p_49.y - _e781), p_49.z)));
                    vec3 _e791 = col_6;
                    c_33 = _e791;
                    if ((_e790.z > 0.0)) {
                        local_417 = all(greaterThan(_e790.xy, vec2(0.0)));
                    } else {
                        local_417 = false;
                    }
                    bool _e804 = local_417;
                    if (_e804) {
                        local_418 = all(lessThan(_e790.xy, vec2(1.0)));
                    } else {
                        local_418 = false;
                    }
                    bool _e813 = local_418;
                    if (_e813) {
                        vec4 _e818 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e790.xy)), 0.0);
                        vec3 _e820 = srgb_to_linear(_e818.xyz);
                        c_33 = _e820;
                    }
                    float _e826 = wef_lift((p_49.xz + vec2(1.0, 0.0)), _e6);
                    float _e831 = wef_lift((p_49.xz - vec2(1.0, 0.0)), _e6);
                    float gx = (_e826 - _e831);
                    float _e837 = wef_lift((p_49.xz + vec2(0.0, 1.0)), _e6);
                    float _e842 = wef_lift((p_49.xz - vec2(0.0, 1.0)), _e6);
                    float gz = (_e837 - _e842);
                    vec3 nn = normalize(vec3((-(gx) / (2.0 * 1.0)), 1.0, (-(gz) / (2.0 * 1.0))));
                    vec3 L_7 = _e7.L;
                    float lit_3 = ((0.35 + max(dot(nn, L_7), 0.0)) / (0.35 + max(L_7.y, 0.05)));
                    vec3 _e867 = c_33;
                    c_33 = (_e867 * clamp(lit_3, 0.3, 1.6));
                    vec2 _e873 = wef_cracks(p_49.xz, _e6);
                    vec3 teal = (vec3(0.06, 0.62, 0.58) * (0.8 + (0.2 * sin((_e6 * 9.0)))));
                    vec3 _e886 = c_33;
                    c_33 = (mix((_e886 * (1.0 - (0.55 * min(_e873.y, 1.0)))), (teal * 1.6), min(_e873.x, 1.0)) + ((teal * 0.35) * _e873.y));
                    vec3 _e906 = c_33;
                    col_6 = _e906;
                    float _e907 = found_1;
                    t_land = _e907;
                    float _e908 = found_1;
                    rel = (rd_38 * _e908);
                }
            }
        }
    }
    if (WE_STANDIN_MOUND) {
        local_419 = (rd_38.y < -0.0001);
    } else {
        local_419 = false;
    }
    bool _e917 = local_419;
    if (_e917) {
        uint _e918 = we_n();
        bool loop_init_83 = true;
        while(true) {
            if (!loop_init_83) {
                uint _e1118 = k_48;
                k_48 = (_e1118 + 1u);
            }
            loop_init_83 = false;
            uint _e921 = k_48;
            if ((_e921 < (2u * _e918))) {
            } else {
                break;
            }
            {
                R_3 = 0.0;
                uint _e927 = k_48;
                if (((_e927 & 1u) == 0u)) {
                    uint _e934 = k_48;
                    float _e935 = wef_tb(_e934);
                    local_420 = (_e6 > _e935);
                } else {
                    local_420 = false;
                }
                bool _e938 = local_420;
                if (_e938) {
                    uint _e939 = k_48;
                    float _e940 = wef_tb(_e939);
                    R_3 = (40.0 * smoothstep(0.0, 0.25, (_e6 - _e940)));
                }
                uint _e947 = k_48;
                if (((_e947 & 1u) == 1u)) {
                    uint _e954 = k_48;
                    float _e955 = wef_ti(_e954);
                    local_421 = (_e6 > _e955);
                } else {
                    local_421 = false;
                }
                bool _e958 = local_421;
                if (_e958) {
                    float _e959 = R_3;
                    uint _e960 = k_48;
                    float _e961 = wef_ti(_e960);
                    R_3 = max(_e959, (45.0 * smoothstep(0.0, 0.4, (_e6 - _e961))));
                }
                float _e969 = R_3;
                if ((_e969 < 0.5)) {
                    continue;
                }
                vec3 _e973 = we_o;
                uint _e974 = k_48;
                vec3 _e975 = wef_knot(_e974);
                vec3 H_4 = (_e973 + _e975);
                float tp_5 = (H_4.y / rd_38.y);
                if ((tp_5 <= 0.0)) {
                    continue;
                }
                vec3 pp_1 = (rd_38 * tp_5);
                vec2 o2_ = (pp_1 - H_4).xz;
                float _e986 = R_3;
                if ((length(o2_) > _e986)) {
                    continue;
                }
                if (!(_e107)) {
                    float _e991 = t_land;
                    local_422 = (_e991 < (tp_5 - 1.0));
                } else {
                    local_422 = false;
                }
                bool _e996 = local_422;
                if (_e996) {
                    vec3 _e999 = rel;
                    float _e1003 = R_3;
                    local_423 = (length((_e999 - H_4).xz) > (_e1003 + 1.0));
                } else {
                    local_423 = false;
                }
                bool _e1008 = local_423;
                if (_e1008) {
                    continue;
                }
                vec2 d2_1 = rd_38.xz;
                float a2_4 = max(dot(d2_1, d2_1), 1e-8);
                float b2_4 = dot(o2_, d2_1);
                float _e1015 = R_3;
                float _e1016 = R_3;
                float c2_2 = (dot(o2_, o2_) - (_e1015 * _e1016));
                float sw_4 = ((-(b2_4) + sqrt(max(((b2_4 * b2_4) - (a2_4 * c2_2)), 0.0))) / a2_4);
                float sf_1 = (-140.0 / rd_38.y);
                float sh_5 = min(sw_4, sf_1);
                vec3 P_1 = (pp_1 + (rd_38 * sh_5));
                float dd_13 = (H_4.y - P_1.y);
                vec3 wn = -(normalize((vec3((P_1 - H_4).x, 0.0, (P_1 - H_4).z) + vec3(0.0001, 0.0, 0.0))));
                vec3 nrm_4 = ((sw_4 > sf_1) ? vec3(0.0, 1.0, 0.0) : wn);
                float ang_12 = atan((P_1 - H_4).z, (P_1 - H_4).x);
                float _e1061 = R_3;
                vec2 fuv_2 = (vec2((ang_12 * _e1061), dd_13) + vec2(512.0));
                int kind_11 = ((dd_13 < 1.0) ? 0 : ((dd_13 > 30.0) ? 3 : ((dd_13 > 4.0) ? 2 : 1)));
                uint _e1088 = k_48;
                vec3 _e1090 = debris_tex(kind_11, floor((fuv_2 * 16.0)), false, (1.0 - (dd_13 * 5.0)), float(_e1088));
                vec3 _e1091 = srgb_to_linear(_e1090);
                float li = (max(dot(nrm_4, _e7.L), 0.0) * exp((-(dd_13) / 25.0)));
                col_6 = (_e1091 * (((_e7.sunc * li) * 0.8) + (_e7.amb * ((0.45 * exp((-(dd_13) / 35.0))) + 0.02))));
                t_land = (tp_5 + sh_5);
                rel = P_1;
            }
        }
    }
    wef_land_sh = -1.0;
    vec3 _e1124 = rel;
    wef_rel = _e1124;
    if (!(_e107)) {
        float _e1128 = t_land;
        local_424 = (_e1128 < 100000000.0);
    } else {
        local_424 = false;
    }
    bool _e1132 = local_424;
    if (_e1132) {
        vec3 _e1134 = rel;
        float _e1135 = we_body_shade(_e1134, sun_9, _e6);
        wef_land_sh = _e1135;
        vec3 _e1136 = col_6;
        float _e1138 = wef_land_sh;
        col_6 = (_e1136 * mix(0.42, 1.0, _e1138));
        if ((_e7.L.y > 0.03)) {
            vec3 _e1147 = rel;
            vec3 _e1149 = we_o;
            float _e1152 = wef_dust_shadow((_e1147 - _e1149), _e7.L, _e6);
            float _e1154 = wef_up_ds;
            float ds_2 = (false ? _e1154 : _e1152);
            vec3 _e1157 = col_6;
            col_6 = (_e1157 * mix(1.0, ds_2, 0.75));
        }
    }
    WeHit _e1163 = wef_pre_hit;
    hit_8 = _e1163;
    float _e1165 = t_land;
    t_end_1 = _e1165;
    float _e1174 = hit_8.d;
    float _e1175 = t_land;
    if ((_e1174 < (_e161 ? 100000000.0 : _e1175))) {
        vec3 bc_2 = wef_pre_bc;
        float _e1182 = hit_8.d;
        th_3 = vec4(bc_2, _e1182);
        if (!(_e161)) {
            col_6 = bc_2;
            float _e1186 = hit_8.d;
            t_end_1 = _e1186;
        }
    } else {
        if (_e161) {
            vec4 _e1187 = we_throat_miss();
            th_3 = _e1187;
        }
    }
    if (_e161) {
        hit_8.d = WE_MISS;
    }
    if (true) {
        bool _e1200 = wef_pnear;
        local_425 = _e1200;
    } else {
        local_425 = true;
    }
    bool _e1202 = local_425;
    if (_e1202) {
        float _e1203 = t_end_1;
        vec4 _e1205 = wef_pieces(rd_38, _e1203, _e6, _e7, false);
        pc_2 = _e1205;
    }
    if (!(_e161)) {
        if (false) {
            float _e1208 = t_end_1;
            float _e1210 = pc_2.x;
            vec4 _e1212 = wef_dust(rd_38, min(_e1208, _e1210), _e141, _e6, _e7, sun_9);
            float _e1214 = pc_2.x;
            float _e1215 = t_end_1;
            if ((_e1214 < _e1215)) {
                vec4 _e1217 = pc_2;
                col_6 = _e1217.yzw;
            }
            vec3 _e1219 = col_6;
            col_6 = ((_e1219 * _e1212.w) + _e1212.xyz);
        } else {
            float _e1224 = t_end_1;
            if ((up_t < _e1224)) {
                vec3 _e1226 = col_6;
                col_6 = ((_e1226 * up_1.w) + up_1.xyz);
            }
            float _e1232 = pc_2.x;
            float _e1233 = t_end_1;
            if ((_e1232 < _e1233)) {
                vec3 _e1235 = col_6;
                vec4 _e1236 = pc_2;
                col_6 = mix(_e1235, _e1236.yzw, (0.35 + (0.65 * up_1.w)));
            }
        }
    }
    if ((_e6 > WE_BREACH)) {
        local_426 = (_e7.L.y > 0.03);
    } else {
        local_426 = false;
    }
    bool _e1253 = local_426;
    if (_e1253) {
        float _e1255 = wef_cam_sh;
        cs_2 = _e1255;
        float _e1257 = cs_2;
        if ((_e1257 < 0.0)) {
            float _e1264 = we_body_shade(vec3(0.0, 0.5, 0.0), sun_9, _e6);
            cs_2 = _e1264;
        }
        vec3 _e1265 = col_6;
        float _e1271 = cs_2;
        col_6 = (_e1265 * mix((0.8 + (0.2 * float(_e107))), 1.0, _e1271));
    }
    vec3 _e1275 = col_6;
    vec3 _e1276 = wef_lens(_e1275, _e6, _e7);
    col_6 = _e1276;
    if ((_e160.x > 0.0)) {
        local_427 = (_e6 > _e160.x);
    } else {
        local_427 = false;
    }
    bool _e1285 = local_427;
    if (_e1285) {
        local_428 = (_e6 < (max(_e160.y, (_e160.x + 1.5)) + 1.5));
    } else {
        local_428 = false;
    }
    bool _e1297 = local_428;
    if (_e1297) {
        vec3 _e1298 = col_6;
        vec2 _e1299 = uv_12;
        vec4 _e1300 = th_3;
        vec3 _e1301 = wef_caught(_e1298, _e1299, rd_38, _e6, _e160, _e7, _e1300);
        col_6 = _e1301;
    }
    vec2 _e1302 = uv_12;
    float _e1303 = t_land;
    float _e1305 = hit_8.d;
    vec3 _e1307 = col_6;
    vec3 _e1308 = we_debug(_e1302, rd_38, min(_e1303, _e1305), _e1307);
    col_6 = _e1308;
    vec3 _e1309 = col_6;
    vec3 _e1313 = linear_to_srgb(max(_e1309, vec3(0.0)));
    return WeOut(vec4(_e1313, 1.0), vec4(0.0));
}

WeHit wef_body(StageIn in_7, float near_3) {
    vec4 ey = vec4(0.0, 0.0, 0.0, -1000000000.0);
    bool local_429 = false;
    bool local_430 = false;
    WeHit hit_9 = WeHit(0.0, vec3(0.0), vec3(0.0), 0u, 0.0, 0.0, 0u, 0u, vec2(0.0), 0.0, 0.0, 0.0, 0.0, vec3(0.0), 0.0);
    float _e2 = now();
    float _e4 = depth_at(in_7.uv);
    vec3 _e6 = world_offset(in_7.uv, _e4);
    bool _e8 = is_sky(_e4);
    float len0_ = (!(_e8) ? length(_e6) : 1000000000.0);
    bool _e12 = wef_inside(_e2);
    if (_e12) {
        vec2 _e19 = wef_catch();
        vec4 _e20 = wef_eye(_e2, _e19);
        ey = _e20;
    }
    if (!(_e12)) {
        local_429 = (near_3 < (min(len0_, 60000.0) - 0.5));
    } else {
        local_429 = true;
    }
    bool _e30 = local_429;
    if (!(_e30)) {
        vec3 _e36 = world_offset(in_7.uv, RAY_DEPTH);
        bool _e38 = we_body_head_near(normalize(_e36), len0_, _e2);
        local_430 = _e38;
    } else {
        local_430 = true;
    }
    bool need = local_430;
    vec3 _e43 = world_offset(in_7.uv, RAY_DEPTH);
    vec2 _e46 = wef_catch();
    vec3 _e47 = wef_rdr(in_7.uv, _e2, _e46);
    vec3 rdh = (_e12 ? _e47 : normalize(_e43));
    hit_9.d = WE_MISS;
    wef_pre_bc = vec3(0.0);
    if (need) {
        vec4 _e56 = ey;
        float _e61 = ey.w;
        WeHit _e62 = we_eye_hit_at(_e56.xyz, rdh, (_e12 ? 1000000000.0 : len0_), _e2, _e61);
        hit_9 = _e62;
        float _e64 = hit_9.d;
        if ((_e64 < 100000000.0)) {
            WeHit _e68 = hit_9;
            vec4 _e71 = _group_0_binding_4_fs.sun;
            vec3 _e73 = we_body_colour(_e68, rdh, _e71.xyz, _e2);
            wef_pre_bc = _e73;
        }
    }
    WeHit _e75 = hit_9;
    wef_pre_hit = _e75;
    WeHit _e76 = hit_9;
    return _e76;
}

void main() {
    StageIn in_1 = StageIn(vec4(_vs2fs_location0 * vec2(float(int(_group_0_binding_4_fs.resolution.x + 1.0) / 2), float(int(_group_0_binding_4_fs.resolution.y + 1.0) / 2)), gl_FragCoord.zw), _vs2fs_location0);
    StageIn inh = StageIn(vec4(0.0), vec2(0.0));
    uint _e2 = md_len_read();
    md_len_v = _e2;
    we_begin();
    float _e3 = now();
    bool _e4 = wef_black(_e3);
    if (_e4) {
        WeHalf _tmp_return = WeHalf(vec4(0.0, 0.0, 0.0, 0.0), vec4(10000.0, 3.0, 0.0, 1.0));
        _fs2p_location0 = _tmp_return.c;
        _fs2p_location1 = _tmp_return.e;
        return;
    }
    if (false) {
        inh = in_1;
        vec4 _e29 = _group_0_binding_4_fs.resolution;
        inh.uv = (((floor(in_1.position.xy) * 2.0) + vec2(1.0)) * _e29.zw);
        StageIn _e32 = inh;
        WeHit _e34 = wef_body(_e32, -1.0);
        StageIn _e35 = inh;
        vec3 _e36 = wef_lean_col(_e35, _e34);
        WeHalf _tmp_return = WeHalf(vec4(max(_e36, vec3(0.0)), 0.0), vec4(10000.0, 3.0, 0.0, 1.0));
        _fs2p_location0 = _tmp_return.c;
        _fs2p_location1 = _tmp_return.e;
        return;
    }
    WeOut _e55 = worldeater(in_1, 1u, vec4(0.0, 0.0, 0.0, 1.0), 1000000000.0);
    WeHalf _tmp_return = WeHalf(_e55.c, _e55.e);
    _fs2p_location0 = _tmp_return.c;
    _fs2p_location1 = _tmp_return.e;
    return;
}

