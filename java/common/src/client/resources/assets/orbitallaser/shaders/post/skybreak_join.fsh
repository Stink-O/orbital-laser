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
struct SbLine {
    vec2 o;
    vec2 d;
};
struct SbCrack {
    float d;
    float age;
    float tip;
    float w;
    vec2 cp;
    float chip;
    vec2 nq;
    float sw;
};
struct SbSeg {
    float d;
    float s;
    vec2 cp;
    vec2 nq;
    float sw;
    float sg;
};
struct SbPose {
    vec4 q;
    vec3 c;
    int st;
    float u;
};
struct EyF {
    vec3 e;
    vec3 x;
    vec3 y;
    vec3 z;
    vec3 g;
};
struct SbImpact {
    bool ok;
    float hit;
    vec3 foot;
    float size;
    bool hand;
};
struct SbDustK {
    float rf;
    float w;
    float hw;
    float hp;
    float rp;
    float fill;
    float fade;
};
struct LfPose {
    vec3 c;
    vec4 q;
};
struct LfHit {
    float t;
    vec3 c;
    float y;
};
struct LfPress {
    float bow;
    float dark;
    float white;
};
struct HdPose {
    vec3 p;
    vec3 ax;
    vec3 ay;
    vec3 az;
    vec4 fl;
    float th;
    float spread;
    float side;
    vec3 w;
    vec3 el;
    vec3 sh;
    float k;
    float sc;
};
struct HdBone {
    vec3 a;
    vec3 f;
    vec3 u;
    vec3 r;
    float len;
    float w0_;
    float w1_;
};
struct SbOut {
    vec4 c;
    vec4 e;
};
struct HdHit {
    float t;
    float op;
    vec3 c;
};
struct HdDustK {
    vec2 s;
    float g;
    float a;
    float rc;
    float hc;
    float th;
    float rf;
    float hf;
    float fade;
};
struct SbHalf {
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
const float SB_H = 560.0;
const int SB_K = 15;
const float SB_FAR = 7000.0;
const float SB_LEAD = 8.75;
const float SB_CRACK = 9.0;
const float SB_SPREAD = 9.25;
const float SB_COLLAPSE = 9.03;
const float SB_SAG = 1.3;
const float SB_HEAL = 40.0;
const float SB_HEALED = 46.5;
const float SB_LEN = 49.5;
const uint SB_NC = 14u;
const uint SB_NS2_ = 10u;
const uint SB_SEC = 32u;
const uint SB_SECW = 76u;
const uint SB_RAD = 1172u;
const uint SB_CELL = 1232u;
const uint SB_CPS = 64u;
const uint SB_SH = 2192u;
const uint SB_SW = 40u;
const uint SB_FR = 2472u;
const uint SB_FBND = 5504u;
const uint SB_FW = 16u;
const int SB_NS = 7;
const int SB_NF = 40;
const float SB_SLAM = 0.34;
const float SB_SLAM_A = 0.13;
const float SB_SETTLE = 0.85;
const float SB_EYE_R = 78.0;
const float EY_LID = 1.1;
const float EY_CR = 0.64;
const float EY_CD = 0.485;
const float EY_LZ = 0.851;
const float EY_IZ = 0.8;
const float EY_IR = 0.53;
const float EY_N = 1.336;
const float EY_FACE = 2.4;
const float EY_LIT = 1.4;
const float SB_ARRIVE = 12.0;
const float SB_THERE = 14.0;
const float SB_OPEN = 15.2;
const float SB_LOCK = 19.15;
const float SB_BLINK = 30.15;
const float SB_AWAY = 35.55;
const float SB_SHUT = 35.75;
const float HD_FLARE = 35.1;
const float HD_DM = 0.6;
const uint HD = 24576u;
const float HD_PRESS = 37.5;
const float HD_KNOCK = 37.72;
const float SB_FG = 48.0;
const float SB_FTH = 4.0;
const uint HD_HP = 24592u;
const uint HD_HP_W = 26u;
const float HD_SC = 2.8;
const uint LF_W = 12288u;
const uint LF_RIM = 12320u;
const uint LF_PATH = 12352u;
const int LF_NP = 200;
const uint LF_PW = 8u;
const float LF_DT = 0.03333333;
const uint LF_BITS = 13952u;
const int LF_NB = 48;
const uint LF_BW = 12u;
const uint LF_ORB = 14528u;
const int LF_NO = 16;
const uint LF_OW = 8u;
const uint LF_PAL = 14656u;
const uint LF_KW = 12u;
const uint LF_GRID = 15232u;
const int LF_N = 24;
const int LF_NY = 48;
const float LF_RING = 0.08;
const float LF_CUT = 0.55;
const float LF_TEAR = 0.6;
const float LF_TOUCH = 4.2;
const float LF_IN = 5.15;
const float LF_STAR = 5.3;
const float LF_RIPPLE = 5.4;
const float LF_PRESS = 7.0;
const float LF_CURL = 8.35;
const float LF_PUNCH = 8.75;
const float LF_HS = 3.4;
const float LF_HAND = 6.3;
const bool HD_LAB = false;
const bool HD_LP = false;
const vec4 HD_LP_TS = vec4(0.0, 0.0, 0.0, 0.0);
const vec4 HD_LP_FL = vec4(0.0, 0.0, 0.0, 0.0);
const bool HD_BAKE = true;
const uint HB = 65536u;
const uint HB_WORDS = 95133u;
const vec3 HB_PLO = vec3(-14.0, -13.0, -37.5);
const vec3 HB_PHI = vec3(17.2, 6.5, 12.6);
float HB_RAD_at(int i) {
    switch (i) {
        case 0: return 4.84;
        case 1: return 3.91;
        case 2: return 3.32;
        case 3: return 5.0;
        case 4: return 4.05;
        case 5: return 3.58;
        case 6: return 4.72;
        case 7: return 4.05;
        case 8: return 3.17;
        case 9: return 4.34;
        case 10: return 3.6;
        case 11: return 2.88;
        case 12: return 8.85;
        case 13: return 6.44;
        case 14: return 3.91;
        default: return 0.0;
    }
}
const float HD_SK = 6.0;
const float HD_SB = 18.0;
const float HD_LET_GO = 10.0;
const float HD_DOWN = 36.0;
const bool HD_CLAY = false;
const int HD_SHADOW = 8;
const float HB_LO = -5.0;
const float HB_STEP = 0.01173021;
const float HB_UZ = -57.0;
const float HB_FZ = 7.6;
const float HB_RF = 23.33;
const float HB_RU = 20.0;
uint HB_OFF_at(int i) {
    switch (i) {
        case 0: return 4u;
        case 1: return 4324u;
        case 2: return 7486u;
        case 3: return 10402u;
        case 4: return 15532u;
        case 5: return 19102u;
        case 6: return 22756u;
        case 7: return 27292u;
        case 8: return 30172u;
        case 9: return 33304u;
        case 10: return 36568u;
        case 11: return 39088u;
        case 12: return 41392u;
        case 13: return 51328u;
        case 14: return 56249u;
        case 15: return 59489u;
        case 16: return 82617u;
        case 17: return 91353u;
        default: return 0u;
    }
}
ivec3 HB_N_at(int i) {
    switch (i) {
        case 0: return ivec3(17, 18, 40);
        case 1: return ivec3(18, 17, 31);
        case 2: return ivec3(18, 18, 27);
        case 3: return ivec3(18, 19, 45);
        case 4: return ivec3(18, 17, 35);
        case 5: return ivec3(19, 18, 29);
        case 6: return ivec3(18, 18, 42);
        case 7: return ivec3(17, 15, 32);
        case 8: return ivec3(18, 18, 29);
        case 9: return ivec3(16, 16, 34);
        case 10: return ivec3(17, 15, 28);
        case 11: return ivec3(17, 16, 24);
        case 12: return ivec3(25, 24, 46);
        case 13: return ivec3(21, 19, 37);
        case 14: return ivec3(18, 18, 30);
        case 15: return ivec3(40, 28, 59);
        case 16: return ivec3(23, 21, 52);
        case 17: return ivec3(20, 20, 27);
        default: return ivec3(0);
    }
}
vec3 HB_MIN_at(int i) {
    switch (i) {
        case 0: return vec3(-5.1, -5.4, -4.8);
        case 1: return vec3(-4.9, -4.85, -4.3);
        case 2: return vec3(-3.75, -3.8, -3.8);
        case 3: return vec3(-5.1, -5.4, -5.4);
        case 4: return vec3(-4.35, -4.3, -4.85);
        case 5: return vec3(-3.75, -3.8, -3.8);
        case 6: return vec3(-5.1, -5.4, -4.8);
        case 7: return vec3(-4.35, -3.75, -4.3);
        case 8: return vec3(-3.75, -3.8, -3.8);
        case 9: return vec3(-3.9, -4.8, -3.6);
        case 10: return vec3(-3.8, -3.75, -4.3);
        case 11: return vec3(-3.75, -3.35, -3.35);
        case 12: return vec3(-10.5, -9.0, -9.75);
        case 13: return vec3(-7.1, -5.9, -6.0);
        case 14: return vec3(-4.5, -4.5, -4.5);
        case 15: return vec3(-16.4, -15.4, -37.2);
        case 16: return vec3(-13.2, -16.4, -112.4);
        case 17: return vec3(-20.0, -20.0, -60.0);
        default: return vec3(0);
    }
}
vec3 HB_INV_at(int i) {
    switch (i) {
        case 0: return vec3(1.666667, 1.666667, 1.666667);
        case 1: return vec3(1.818182, 1.818182, 1.818182);
        case 2: return vec3(2.222222, 2.222222, 2.222222);
        case 3: return vec3(1.666667, 1.666667, 1.666667);
        case 4: return vec3(1.818182, 1.818182, 1.818182);
        case 5: return vec3(2.222222, 2.222222, 2.222222);
        case 6: return vec3(1.666667, 1.666667, 1.666667);
        case 7: return vec3(1.818182, 1.818182, 1.818182);
        case 8: return vec3(2.222222, 2.222222, 2.222222);
        case 9: return vec3(1.666667, 1.666667, 1.666667);
        case 10: return vec3(1.818182, 1.818182, 1.818182);
        case 11: return vec3(2.222222, 2.222222, 2.222222);
        case 12: return vec3(1.333333, 1.333333, 1.333333);
        case 13: return vec3(1.666667, 1.666667, 1.666667);
        case 14: return vec3(2.0, 2.0, 2.0);
        case 15: return vec3(1.111111, 1.111111, 1.111111);
        case 16: return vec3(0.625, 0.625, 0.416667);
        case 17: return vec3(0.5, 0.5, 0.333333);
        default: return vec3(0);
    }
}
float HB_MRG_at(int i) {
    switch (i) {
        case 0: return 1.231;
        case 1: return 1.072;
        case 2: return 1.055;
        case 3: return 1.087;
        case 4: return 1.242;
        case 5: return 1.051;
        case 6: return 1.262;
        case 7: return 1.1;
        case 8: return 1.203;
        case 9: return 1.278;
        case 10: return 1.074;
        case 11: return 1.166;
        case 12: return 1.978;
        case 13: return 1.288;
        case 14: return 1.128;
        case 15: return 2.08;
        case 16: return 2.266;
        case 17: return 2.51;
        default: return 0.0;
    }
}

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

uniform sampler2D _group_0_binding_8_fs;

uniform sampler2D _group_0_binding_10_fs;

vec4 hd_hk = vec4(0.0);

HdPose hd_h = HdPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec4(0.0), 0.0, 0.0, 0.0, vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0);

bool hb_on = false;

vec4 hd_kn[4] = vec4[4](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

HdBone hd_fb[15] = HdBone[15](HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0), HdBone(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0));

vec4 hd_fc[4] = vec4[4](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

vec4 hd_tr = vec4(0.0);

float hd_lf = 0.0;

vec3 hd_ad = vec3(0.0);

vec3 hd_x0_ = vec3(0.0);

vec3 hd_x1_ = vec3(0.0);

vec3 hd_r0_ = vec3(0.0);

vec3 hd_r1_ = vec3(0.0);

vec3 hd_ue = vec3(0.0);

vec3 hd_uh = vec3(0.0);

float hd_cv = 0.0;

vec4 hd_tc = vec4(0.0);

vec3 hd_bc = vec3(0.0);

vec3 hd_bh = vec3(0.0);

float hb_df = 0.0;

float hb_zw = 0.0;

uniform sampler2D _group_0_binding_6_fs;

uniform sampler2D _group_0_binding_7_fs;

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

uint md_len_read() {
    uvec2 d_15 = uvec2(textureSize(_group_0_binding_5_fs, 0).xy);
    uvec4 _e10 = texelFetch(_group_0_binding_5_fs, ivec2(0, (int(d_15.y) - 1)), 0);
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
    vec4 r_10 = texelFetch(_group_0_binding_10_fs, ivec2((layer & 1023), (layer >> 10u)), 0);
    vec4 _e17 = textureLod(_group_0_binding_8_fs, vec2((r_10.xy + (st * r_10.zw))), lv);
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
    float n_12 = _group_0_binding_4_fs.view_params.x;
    float f_17 = _group_0_binding_4_fs.view_params.y;
    return ((n_12 * f_17) / ((depth_1 * (f_17 - n_12)) + n_12));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_43 = (_e16 * ndc);
    return (p_43.xyz / vec3(p_43.w));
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
    int i_60 = int((_e5 + 0.5));
    if ((i_60 <= 0)) {
        return c_3;
    }
    switch(i_60) {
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
    vec2 i_61 = floor(p_2);
    vec2 f_18 = fract(p_2);
    vec2 u_9 = ((f_18 * f_18) * (vec2(3.0) - (2.0 * f_18)));
    float _e10 = hash21_(i_61);
    float _e15 = hash21_((i_61 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_61 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_61 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_9.x), mix(_e20, _e25, u_9.x), u_9.y);
}

float fbm(vec2 p_3) {
    vec2 o_3 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_3);
    vec2 q2_1 = ((q1_ * 2.03) + o_3);
    vec2 q3_ = ((q2_1 * 2.03) + o_3);
    vec2 q4_ = ((q3_ * 2.03) + o_3);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_1);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_62 = floor(p_4);
    vec3 f_19 = fract(p_4);
    vec3 u_10 = ((f_19 * f_19) * (vec3(3.0) - (2.0 * f_19)));
    float _e10 = hash31_(i_62);
    float _e16 = hash31_((i_62 + vec3(1.0, 0.0, 0.0)));
    float a_27 = mix(_e10, _e16, u_10.x);
    float _e24 = hash31_((i_62 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_62 + vec3(1.0, 1.0, 0.0)));
    float b_22 = mix(_e24, _e30, u_10.x);
    float _e38 = hash31_((i_62 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_62 + vec3(1.0, 0.0, 1.0)));
    float c_29 = mix(_e38, _e44, u_10.x);
    float _e52 = hash31_((i_62 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_62 + vec3(1.0, 1.0, 1.0)));
    float d_16 = mix(_e52, _e58, u_10.x);
    return mix(mix(a_27, b_22, u_10.y), mix(c_29, d_16, u_10.y), u_10.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_29 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_11 = ((q_29 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_29);
    float _e22 = vnoise3_(r_11);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_13 = ((x * 747796405u) + 2891336453u);
    uint w_5 = (((s_13 >> ((s_13 >> 28u) + 4u)) ^ s_13) * 277803737u);
    return ((w_5 >> 22u) ^ w_5);
}

float fh21_(vec2 p_6) {
    uvec2 q_30 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_30.y);
    uint _e8 = pcg((q_30.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_31 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_31.z);
    uint _e9 = pcg((q_31.y ^ _e7));
    uint _e11 = pcg((q_31.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_63 = floor(p_8);
    vec2 f_20 = fract(p_8);
    vec2 u_11 = ((f_20 * f_20) * (vec2(3.0) - (2.0 * f_20)));
    float _e10 = fh21_(i_63);
    float _e15 = fh21_((i_63 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_63 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_63 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_11.x), mix(_e22, _e27, u_11.x), u_11.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_64 = floor(p_10);
    vec3 f_21 = fract(p_10);
    vec3 u_12 = ((f_21 * f_21) * (vec3(3.0) - (2.0 * f_21)));
    float _e10 = fh31_(i_64);
    float _e16 = fh31_((i_64 + vec3(1.0, 0.0, 0.0)));
    float a_28 = mix(_e10, _e16, u_12.x);
    float _e24 = fh31_((i_64 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_64 + vec3(1.0, 1.0, 0.0)));
    float b_23 = mix(_e24, _e30, u_12.x);
    float _e38 = fh31_((i_64 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_64 + vec3(1.0, 0.0, 1.0)));
    float c_30 = mix(_e38, _e44, u_12.x);
    float _e52 = fh31_((i_64 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_64 + vec3(1.0, 1.0, 1.0)));
    float d_17 = mix(_e52, _e58, u_12.x);
    return mix(mix(a_28, b_23, u_12.y), mix(c_30, d_17, u_12.y), u_12.z);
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
    float c_31 = cos(_e0);
    float s_14 = sin(_e0);
    return vec4(c_31, s_14, -(s_14), c_31);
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
    float len_2 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_2));
    vec2 nrm_1 = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_13 = clamp((dot(ap, dir_1) / len_2), 0.0, 1.0);
    float _e23 = bolt_disp(len_2, u_13, seed_1, tq_1);
    float off_2 = (dot(ap, nrm_1) - _e23);
    float along_1 = (dot(ap, dir_1) - (u_13 * len_2));
    float d_18 = length(vec2(off_2, along_1));
    float w_6 = (wid * (1.0 - (0.75 * u_13)));
    float core_1 = exp(-(pow((d_18 / w_6), 2.0)));
    float g_3 = (1.0 / (1.0 + pow((d_18 / (w_6 * 3.0)), 2.0)));
    return vec3(core_1, (g_3 * g_3), u_13);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_14 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_19 = length((p_14 - (a_2 + (ab_1 * u_14))));
    float ww = (w * (1.0 - (0.65 * u_14)));
    return vec2(exp(-(pow((d_19 / ww), 2.0))), (1.0 / (1.0 + pow((d_19 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_29 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_20 = ((r * cos(a_29)) - (R * 0.5));
    return (exp(-(pow((d_20 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_32 = (d_2 * 140.0);
    vec3 f_22 = (fract(q_32) - vec3(0.5));
    float _e11 = fh31_((floor(q_32) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_22, f_22)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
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

vec3 rot_axis(vec3 v_3, vec3 a_3, float ang_1) {
    float c_33 = cos(ang_1);
    float s_15 = sin(ang_1);
    return (((v_3 * c_33) + (cross(a_3, v_3) * s_15)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_33)));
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
    bool local_2 = false;
    bool local_3 = false;
    float sk = sqrt(k);
    vec3 ro_22 = -(c_9);
    vec3 ro_s = (((ro_22 - (u_4 * dot(u_4, ro_22))) * sk) + ((u_4 * dot(u_4, ro_22)) / vec3(k)));
    vec3 rd_s = (((rd - (u_4 * dot(u_4, rd))) * sk) + ((u_4 * dot(u_4, rd)) / vec3(k)));
    vec3 _e30 = rot_axis(ro_s, ax, -(ang_2));
    vec3 ro_l = (_e30 / vec3(hs));
    vec3 _e34 = rot_axis(rd_s, ax, -(ang_2));
    vec3 rd_l = (_e34 / vec3(hs));
    vec3 inv_1 = (vec3(1.0) / mix(rd_l, vec3(1e-6), lessThan(abs(rd_l), vec3(1e-6))));
    vec3 ta_2 = ((vec3(-1.0) - ro_l) * inv_1);
    vec3 tb_1 = ((vec3(1.0) - ro_l) * inv_1);
    vec3 tlo = min(ta_2, tb_1);
    vec3 thi = max(ta_2, tb_1);
    float tn = max(max(tlo.x, tlo.y), tlo.z);
    float tf_1 = min(min(thi.x, thi.y), thi.z);
    if (!((tf_1 < tn))) {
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
    vec3 al_1 = abs(lp);
    nl = vec3(0.0, sign(lp.y), 0.0);
    if ((al_1.x >= al_1.y)) {
        local_4 = (al_1.x >= al_1.z);
    } else {
        local_4 = false;
    }
    bool _e21 = local_4;
    if (_e21) {
        nl = vec3(sign(lp.x), 0.0, 0.0);
    } else {
        if ((al_1.z >= al_1.y)) {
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
    float s_16 = (min(ft, BH_END) - _e24);
    if ((s_16 <= 0.0)) {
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
    float ub = (s_16 / T_in);
    float l0_2 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_2) / _e32) * sqrt(((_e32 + l0_2) / _e32)));
    float u_15 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_15);
    float th_4 = (_e31 - (((3.0 + (3.0 * _e37)) * u_15) * u_15));
    float lift = smoothstep(0.0, 0.45, u_15);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy_1 = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy_1, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy_1 - cam.y), (tgt.z - cam.z)) + (vec3(cos(th_4), 0.0, sin(th_4)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_15));
    vec3 dp_1 = (H_1 + (((E1_ * cos(th_4)) + (E2_ * sin(th_4))) * _e89));
    c_10 = (mix(gp, dp_1, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_16);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_15, lag_2);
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
        float dt_2 = ((ub - u_f) * T_in);
        vec3 tdir = ((E1_ * sin(th_4)) - (E2_ * cos(th_4)));
        vec3 _e187 = c_10;
        c_10 = (_e187 + (((tdir * 65.0) + (n * 16.0)) * dt_2));
        float _e195 = alive;
        alive = (_e195 * (1.0 - smoothstep(2.5, 4.0, dt_2)));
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
    float b_24 = length((H_2 - (rd_1 * tc_1)));
    float t0_3 = max((tc_1 - infl), 0.0);
    if ((b_24 < infl)) {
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
                float r_12 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_12);
                if ((r_12 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_12 > 12.5)) {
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
                float dt_3 = clamp(((r_12 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_ = (r_12 * r_12);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_12))) * dt_3)));
                vec3 _e128 = pp;
                vec3 _e129 = v_4;
                pp = (_e128 + (_e129 * dt_3));
                float _e132 = travel;
                travel = (_e132 + (dt_3 * rs_l));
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
                        vec2 q_33 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_33 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_12));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_4 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_4) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_4 * g_4) * g_4), 4.0)) * 1.6));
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
    vec3 i_65 = floor(p_15);
    vec3 f_23 = (p_15 - i_65);
    vec3 u_16 = (((f_23 * f_23) * f_23) * ((f_23 * ((f_23 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_65);
    float n000_ = dot(_e15, f_23);
    vec3 _e22 = grad3_((i_65 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_23 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_65 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_23 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_65 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_23 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_65 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_23 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_65 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_23 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_65 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_23 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_65 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_23 - vec3(1.0, 1.0, 1.0)));
    float x0_ = mix(mix(n000_, n100_, u_16.x), mix(n010_, n110_, u_16.x), u_16.y);
    float x1_ = mix(mix(n001_, n101_, u_16.x), mix(n011_, n111_, u_16.x), u_16.y);
    return ((mix(x0_, x1_, u_16.z) * 0.75) + 0.5);
}

float gfbm3_(vec3 p_16, int octaves) {
    vec3 q = vec3(0.0);
    float a_4 = 0.5;
    float s = 0.0;
    float w_2 = 0.0;
    int o = 0;
    mat3x3 m_15 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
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
            q = (((m_15 * _e35) * 2.03) + vec3(1.7, 9.2, 5.3));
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
    vec2 i_66 = floor(p_17);
    vec2 f_24 = (p_17 - i_66);
    vec2 u_17 = (((f_24 * f_24) * f_24) * ((f_24 * ((f_24 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_66);
    float a_30 = dot(_e15, f_24);
    vec2 _e21 = grad2_((i_66 + vec2(1.0, 0.0)));
    float b_25 = dot(_e21, (f_24 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_66 + vec2(0.0, 1.0)));
    float c_34 = dot(_e31, (f_24 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_66 + vec2(1.0, 1.0)));
    float d_21 = dot(_e41, (f_24 - vec2(1.0, 1.0)));
    return ((mix(mix(a_30, b_25, u_17.x), mix(c_34, d_21, u_17.x), u_17.y) * 0.9) + 0.5);
}

float gfbm2_(vec2 p_18) {
    mat2x2 m_16 = mat2x2(vec2(0.8, 0.6), vec2(-0.6, 0.8));
    vec2 q1_1 = (((m_16 * p_18) * 2.03) + vec2(1.7, 9.2));
    vec2 q2_2 = (((m_16 * q1_1) * 2.01) + vec2(5.3, 2.8));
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
    uint i_67 = uint(fi_4);
    uint s_17 = uint(seed_11);
    float _e5 = mh(i_67, s_17, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_67, s_17, 6u);
        uint c_35 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_35, s_17, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_35, s_17, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_67, s_17, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_67, s_17, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_35, s_17, 3u);
        float _e54 = mh(i_67, s_17, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_67, s_17, 1u);
    float a_31 = (_e60 * TAU);
    float _e65 = mh(i_67, s_17, 2u);
    float r_13 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_67, s_17, 3u);
    return vec3((cos(a_31) * r_13), (sin(a_31) * r_13), (2.5 + (9.5 * _e75)));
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
    float den_1 = (l2_1 - (rab * rab));
    s_1 = clamp(((den_1 > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den_1) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_49 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_49) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_49) - (a_5 + (ab_2 * _e37)))), t_49, _e42);
}

float ms_sweep(float t_1) {
    float s_18 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_18 * s_18) * (3.0 - (2.0 * s_18)));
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
        float u_18 = (td / MS_OUT);
        float lead = (((MS_FAR * u_18) * u_18) * u_18);
        float lag_3 = (MS_FAR * pow(u_18, 4.5));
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
    float ta_3 = max((t_2 - MS_ARRIVE), 0.0);
    far_1 = (MS_COAST * exp((-(ta_3) / 1.3)));
    if ((style_1 == 2)) {
        float s_19 = (1.0 + (70.0 * exp((-(ta_3) * 13.0))));
        if (up_2) {
            f.sy = s_19;
        } else {
            f.sx = s_19;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_19 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_19 = clamp((ta_3 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_19), 4.0)));
            float s_20 = max((1.0 - pow((1.0 - u_19), 2.2)), 0.002);
            f.sx = s_20;
            f.sz = s_20;
            f.sy = s_20;
        } else {
            float _e99 = far_1;
            far_1 = (_e99 + (MS_FAR * pow((1.0 - clamp((ta_3 / MS_SNAP), 0.0, 1.0)), 5.0)));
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
    vec2 r_14 = (p_19 - f_1.c);
    return vec2(((((dot(r_14, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_14, f_1.sd) / f_1.sz));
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
    vec2 a_32 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_32.x - MS_HL) + inset), (((a_32.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_32.x + a_32.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_32.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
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
        float cell_6 = floor((q_4.x / 140.0));
        float bay = max((abs((q_4.x - ((cell_6 + 0.5) * 140.0))) - 36.0), (176.0 - abs(q_4.y)));
        float _e49 = d_4;
        float _e58 = fh21_(vec2(cell_6, ((sign(q_4.y) * 3.0) + 11.0)));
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
            float m_17 = (0.5 * (_e44 + _e45));
            vec2 _e53 = ms_local(f_3, (cam_1.xz + (rd_3.xz * m_17)));
            float _e54 = ms_hangar(_e53);
            float _e55 = ms_eye(_e53);
            if ((((which == 0) ? _e55 : _e54) < 0.0)) {
                a_6 = m_17;
            } else {
                b_4 = m_17;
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
    vec2 pa_2 = (cam_2.xz + (rd_4.xz * ((f_4.y0_ - cam_2.y) / rd_4.y)));
    vec2 pb_2 = (cam_2.xz + (rd_4.xz * (((f_4.y0_ + (MS_TOP * f_4.sy)) - cam_2.y) / rd_4.y)));
    vec2 ab_3 = (pb_2 - pa_2);
    vec2 _e50 = ms_world(f_4, vec2(0.0));
    float u_20 = clamp((dot((_e50 - pa_2), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa_2 + (ab_3 * u_20)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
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
                        float m_18 = (0.5 * (_e163 + _e164));
                        vec2 _e172 = ms_local(f_4, (cam_2.xz + (rd_4.xz * m_18)));
                        int _e173 = k_5;
                        float _e174 = ms_tier(_e172, _e173);
                        if ((_e174 < 0.0)) {
                            b_5 = m_18;
                        } else {
                            a_7 = m_18;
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
    vec2 size_1 = vec2(((_e10 > 0.45) ? 24.0 : 48.0), ((_e10 > 0.75) ? 24.0 : 48.0));
    vec2 c_36 = floor((q_6 / size_1));
    vec2 fr = (q_6 - (c_36 * size_1));
    float e_2 = min(min(fr.x, (size_1.x - fr.x)), min(fr.y, (size_1.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_2)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_36 * vec2(1.0, 1.7)) + (size_1 * 0.37)));
    return vec4(seam, _e59, size_1);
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
    vec2 q_34 = h.q;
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
    float _e78 = fh21_((floor((q_34 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_34.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_34.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_1 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_34, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_34 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_34 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_34 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_34.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_34.x * 0.015), (q_34.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_34 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_34 / _e123.zw))))) {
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
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_34.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_34.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_34.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_26 = (abs(q_34.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_34.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_34 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_34.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_34.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_34.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc_1 = floor((q_34 / vec2(16.0)));
            float _e490 = fh21_((sc_1 + vec2(5.0, 83.0)));
            vec2 dv = (q_34 - ((sc_1 + vec2(0.5)) * 16.0));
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
        float _e579 = ms_tier(q_34, h.kind);
        float edge_1 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_34);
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
        float _e620 = ms_line((abs((fract(((q_34.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_34.x / 120.0) + 0.5)), (floor((q_34.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_34.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_34, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_1));
        if ((h.kind > 0)) {
            float row = floor((q_34.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_34.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_34.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_22 = length((q_34 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_22, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_34.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_23 = length((q_34 - vec2(lx, (sign(q_34.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_34.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_23, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_4 = (q_34 - vec2(70.0, 0.0));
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
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_1));
        } else {
            if ((h.kind == 6)) {
                vec2 hq = (q_34 - vec2(-290.0, 0.0));
                float _e937 = ms_line((abs((fract(((hq.y / 16.0) + 0.5)) - 0.5)) * 16.0), 1.2, fp_2);
                float docked = max(((abs((fract((hq.x / 30.0)) - 0.5)) * 30.0) - 9.0), ((abs((fract((hq.y / 16.0)) - 0.5)) * 16.0) - 4.0));
                float _e965 = fh21_(floor((hq / vec2(30.0))));
                tone = (0.35 * (0.8 + (0.4 * _e965)));
                rough = 0.7;
                vec3 inner_1 = ((vec3(0.8, 1.6, 0.9) * (0.25 + (1.2 * _e937))) * on_1);
                vec3 _e983 = emit;
                emit = (_e983 + (inner_1 * ((docked < 0.0) ? 0.1 : 1.0)));
            } else {
                if ((h.kind == 3)) {
                    int k_45 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_34 + vec2(1.0, 0.0)), k_45);
                    float _e1017 = ms_tier((q_34 - vec2(1.0, 0.0)), k_45);
                    float _e1023 = ms_tier((q_34 + vec2(0.0, 1.0)), k_45);
                    float _e1028 = ms_tier((q_34 - vec2(0.0, 1.0)), k_45);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_34);
                    } else {
                        vec2 hq_1 = (q_34 - vec2(-290.0, 0.0));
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
                float u_21 = ((h.kind == 5) ? (atan(q_34.y, (q_34.x - MS_EM_X)) * MS_EYE_R) : dot(q_34, vec2(-(_e1076), _e1079)));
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
                emit = (_e1195 + (((green * _e1200) * glow_1) * ((h.kind == 3) ? 1.0 : 0.0)));
                if ((h.kind == 3)) {
                    float _e1217 = n2_.x;
                    local_33 = (_e1217 > 0.8);
                } else {
                    local_33 = false;
                }
                bool _e1221 = local_33;
                if (_e1221) {
                    local_34 = (q_34.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_34.y / 14.0)) - 0.5)) * 14.0);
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
                    float r_15 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_34.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_24 = length(vec2((q_34.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_36 = (d_24 < (r_15 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_24, r_15)));
                        float _e1323 = ms_line((d_24 - r_15), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_15 * 0.2), r_15, d_24)) * 1.2));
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
    vec3 n_13 = normalize((((vec3(f_5.ax.x, 0.0, f_5.ax.y) * _e1357) + vec3(0.0, _e1360, 0.0)) + (vec3(f_5.sd.x, 0.0, f_5.sd.y) * _e1372)));
    vec3 r_16 = reflect(rd_5, n_13);
    float cosv = max(dot(-(rd_5), n_13), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_16, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint_2 = ((((sun_c * pow(max(dot(r_16, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_13, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env * fres) + glint_2)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_13, sun_1), 0.0)));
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
        float m_19 = (exp(-(pow((_e184 / 18.0), 2.0))) * (1.0 - (wake_1 / 1.2)));
        if ((m_19 > 0.01)) {
            float _e207 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(0.0, (time_2 * 6.0))));
            float _e217 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(17.0, (time_2 * 5.0))));
            vec2 hw = (vec2(_e207, _e217) - vec2(0.5));
            vec2 _e222 = off;
            off = (_e222 + (((hw * 0.006) * m_19) * k_6));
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
        float tp_1 = dot(pc_2, rd_6);
        if ((tp_1 > 0.0)) {
            if (!(sky_1)) {
                local_49 = (tp_1 < scene_len_1);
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
            float ang_6 = (length((pc_2 - (rd_6 * tp_1))) / tp_1);
            float born = pow((1.0 - f_7.sx), 1.5);
            vec3 _e66 = add;
            add = (_e66 + ((((vec3(4.0, 6.0, 4.0) * exp(-(pow((ang_6 / 0.0025), 2.0)))) + ((vec3(0.4, 1.6, 0.5) * exp((-(ang_6) / 0.012))) * 0.5)) * born) * k_7));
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
                float a_33 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_33) * 30.0)), (sin(a_33) * 30.0)));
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

float sb_w(uint i_11) {
    uint _e1 = md_len();
    if ((i_11 >= _e1)) {
        return 0.0;
    }
    uint _e4 = md_at(i_11);
    return uintBitsToFloat(_e4);
}

uint sb_u(uint i_12) {
    uint _e1 = md_len();
    if ((i_12 >= _e1)) {
        return 0u;
    }
    uint _e4 = md_at(i_12);
    return _e4;
}

uint sb_sec(int k_9) {
    return (SB_SEC + (uint((((k_9 % SB_K) + SB_K) % SB_K)) * SB_SECW));
}

float sb_bear(int k0_) {
    uint _e1 = sb_sec(k0_);
    float _e2 = sb_w(_e1);
    return (_e2 + ((k0_ >= SB_K) ? TAU : 0.0));
}

SbLine sb_line(int k_10, int i_13) {
    uint _e2 = sb_sec(k_10);
    if ((i_13 == 0)) {
        float _e5 = sb_w(_e2);
        return SbLine(vec2(0.0), vec2(cos(_e5), sin(_e5)));
    }
    float _e14 = sb_bear((k_10 + 1));
    if ((i_13 == 1)) {
        return SbLine(vec2(0.0), vec2(cos(_e14), sin(_e14)));
    }
    float _e23 = sb_w(_e2);
    float _e26 = sb_w((_e2 + 2u));
    float ar = ((_e26 > 1.5) ? _e14 : _e23);
    float _e32 = sb_w((_e2 + 3u));
    float _e38 = sb_w((_e2 + 4u));
    return SbLine((vec2(cos(ar), sin(ar)) * _e38), vec2(cos(_e32), sin(_e32)));
}

vec2 sb_chord(int k_11, int p_20, int n_2) {
    uint off_3 = ((p_20 == 0) ? 8u : ((p_20 == 1) ? 36u : 56u));
    uint _e12 = sb_sec(k_11);
    uint i_68 = ((_e12 + off_3) + (2u * uint(n_2)));
    float _e18 = sb_w(i_68);
    float _e21 = sb_w((i_68 + 1u));
    return vec2(_e18, _e21);
}

int sb_count(int k_12, int p_21) {
    uint _e2 = sb_sec(k_12);
    float _e13 = sb_w((_e2 + ((p_21 == 0) ? 1u : ((p_21 == 1) ? 5u : 6u))));
    return int(_e13);
}

ivec2 sb_sides(int k_13, int p_22) {
    if ((p_22 == 0)) {
        return ivec2(0, 1);
    }
    uint _e7 = sb_sec(k_13);
    float _e10 = sb_w((_e7 + 2u));
    bool near_left = (_e10 < 1.5);
    if ((p_22 == 1)) {
        return (near_left ? ivec2(0, 2) : ivec2(2, 1));
    }
    return (near_left ? ivec2(2, 1) : ivec2(0, 2));
}

vec2 sb_line_t0_(int k_14, int i_14) {
    if ((i_14 == 2)) {
        uint r_17 = (SB_RAD + (4u * uint((((k_14 % SB_K) + SB_K) % SB_K))));
        float _e17 = sb_w((r_17 + 2u));
        float _e20 = sb_w((r_17 + 3u));
        return vec2(_e17, _e20);
    }
    int kk_2 = ((((k_14 + i_14) % SB_K) + SB_K) % SB_K);
    uint r_18 = (SB_RAD + (4u * uint(kk_2)));
    float _e34 = sb_w(r_18);
    float _e37 = sb_w((r_18 + 1u));
    return vec2(_e34, _e37);
}

float sb_reach(int k_15, int i_15, float t_4) {
    vec2 _e3 = sb_line_t0_(k_15, i_15);
    return (_e3.x + (_e3.y * (1.0 - sqrt(max((1.0 - (t_4 / SB_FAR)), 0.0)))));
}

float sb_run(int k_16, int i_16, float tt) {
    vec2 _e3 = sb_line_t0_(k_16, i_16);
    float u_22 = clamp(((tt - _e3.x) / max(_e3.y, 0.1)), 0.0, 1.0);
    return (SB_FAR * (1.0 - ((1.0 - u_22) * (1.0 - u_22))));
}

float sb_cross2_(vec2 a_8, vec2 b_6) {
    return ((a_8.x * b_6.y) - (a_8.y * b_6.x));
}

bool sb_beyond(vec2 q_7, vec2 a_9, vec2 b_7) {
    float _e5 = sb_cross2_((b_7 - a_9), (q_7 - a_9));
    return (_e5 < 0.0);
}

ivec2 sb_cell(vec2 q_8) {
    int k_17 = 0;
    float best = 1000000000.0;
    int kk = 0;
    int n_3 = 0;
    int m_1 = 0;
    bool local_60 = false;
    int m2_ = 0;
    int m_2 = 0;
    if ((length(q_8) > SB_FAR)) {
        return ivec2(0, -9);
    }
    float a_34 = atan(q_8.y, q_8.x);
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e31 = kk;
            kk = (_e31 + 1);
        }
        loop_init_7 = false;
        int _e16 = kk;
        if ((_e16 < SB_K)) {
        } else {
            break;
        }
        {
            int _e19 = kk;
            uint _e20 = sb_sec(_e19);
            float _e21 = sb_w(_e20);
            float d_25 = (fract(((a_34 - _e21) / TAU)) * TAU);
            float _e28 = best;
            if ((d_25 < _e28)) {
                best = d_25;
                int _e30 = kk;
                k_17 = _e30;
            }
        }
    }
    int _e34 = k_17;
    SbLine _e36 = sb_line(_e34, 0);
    int _e37 = k_17;
    SbLine _e39 = sb_line(_e37, 1);
    int _e40 = k_17;
    int _e42 = sb_count(_e40, 0);
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e71 = m_1;
            m_1 = (_e71 + 1);
        }
        loop_init_8 = false;
        int _e47 = m_1;
        if ((_e47 < 14)) {
        } else {
            break;
        }
        {
            int _e50 = m_1;
            if ((_e50 >= _e42)) {
                break;
            }
            int _e52 = k_17;
            int _e54 = m_1;
            vec2 _e55 = sb_chord(_e52, 0, _e54);
            bool _e66 = sb_beyond(q_8, (_e36.o + (_e36.d * _e55.x)), (_e39.o + (_e39.d * _e55.y)));
            if (!(_e66)) {
                break;
            }
            int _e68 = n_3;
            n_3 = (_e68 + 1);
        }
    }
    int _e74 = k_17;
    uint _e75 = sb_sec(_e74);
    float _e78 = sb_w((_e75 + 2u));
    int _e79 = n_3;
    if (!((_e79 < _e42))) {
        local_60 = (_e78 < 0.5);
    } else {
        local_60 = true;
    }
    bool _e87 = local_60;
    if (_e87) {
        int _e88 = k_17;
        int _e89 = n_3;
        return ivec2(_e88, _e89);
    }
    int _e91 = k_17;
    SbLine _e93 = sb_line(_e91, 2);
    float _e97 = sb_cross2_(_e93.d, (q_8 - _e93.o));
    bool ccw = (_e97 > 0.0);
    int p_44 = ((_e78 > 1.5) ? (ccw ? 1 : 2) : (ccw ? 2 : 1));
    int _e109 = k_17;
    ivec2 _e110 = sb_sides(_e109, p_44);
    int _e111 = k_17;
    SbLine _e113 = sb_line(_e111, _e110.x);
    int _e114 = k_17;
    SbLine _e116 = sb_line(_e114, _e110.y);
    int _e117 = k_17;
    int _e118 = sb_count(_e117, p_44);
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            int _e146 = m_2;
            m_2 = (_e146 + 1);
        }
        loop_init_9 = false;
        int _e123 = m_2;
        if ((_e123 < 10)) {
        } else {
            break;
        }
        {
            int _e126 = m_2;
            if ((_e126 >= _e118)) {
                break;
            }
            int _e128 = k_17;
            int _e129 = m_2;
            vec2 _e130 = sb_chord(_e128, p_44, _e129);
            bool _e141 = sb_beyond(q_8, (_e113.o + (_e113.d * _e130.x)), (_e116.o + (_e116.d * _e130.y)));
            if (!(_e141)) {
                break;
            }
            int _e143 = m2_;
            m2_ = (_e143 + 1);
        }
    }
    int _e149 = k_17;
    int _e152 = m2_;
    return ivec2(_e149, ((p_44 * 21) + _e152));
}

vec2 sb_seg(vec2 q_9, vec2 a_10, vec2 b_8) {
    vec2 e_5 = (b_8 - a_10);
    float s_21 = clamp((dot((q_9 - a_10), e_5) / max(dot(e_5, e_5), 1e-6)), 0.0, 1.0);
    return vec2(length(((q_9 - a_10) - (e_5 * s_21))), s_21);
}

float sb_cell_hash(int k_18, int j_1, uint salt) {
    float _e9 = seed_v();
    float _e11 = mh(uint((((k_18 * 64) + j_1) + 1)), uint(_e9), salt);
    return _e11;
}

float sb_kink(float x_8, float key) {
    float i_69 = floor(x_8);
    float _e4 = fh21_(vec2(i_69, key));
    float _e8 = fh21_(vec2((i_69 + 1.0), key));
    return ((mix(_e4, _e8, (x_8 - i_69)) * 2.0) - 1.0);
}

SbSeg sb_wseg(vec2 q_10, vec2 a_11, vec2 b_9, bool chord, float key_1) {
    bool local_61 = false;
    vec2 e_6 = (b_9 - a_11);
    float len_3 = max(length(e_6), 0.001);
    vec2 _e9 = sb_seg(q_10, a_11, b_9);
    vec2 p_45 = (a_11 + (e_6 * _e9.y));
    if (!((_e9.y <= 0.0))) {
        local_61 = (_e9.y >= 1.0);
    } else {
        local_61 = true;
    }
    bool _e23 = local_61;
    if (_e23) {
        return SbSeg(_e9.x, _e9.y, p_45, q_10, 0.0, 1.0);
    }
    float along_2 = (_e9.y * len_3);
    float amp_1 = (chord ? (min((0.035 * len_3), 4.0) * sin((3.14159 * _e9.y))) : min((0.008 * along_2), 5.0));
    float _e47 = sb_kink((along_2 / 47.0), key_1);
    float _e52 = sb_kink((along_2 / 13.0), (key_1 + 17.0));
    float wv = (amp_1 * (_e47 + (0.2 * _e52)));
    vec2 nrm_2 = (vec2(-(e_6.y), e_6.x) / vec2(len_3));
    float _e64 = sb_cross2_(e_6, (q_10 - a_11));
    float sd_2 = (_e64 / len_3);
    float sg_2 = ((sd_2 >= 0.0) ? 1.0 : -1.0);
    return SbSeg(abs((sd_2 - wv)), _e9.y, (p_45 + (nrm_2 * wv)), (p_45 - ((nrm_2 * sg_2) * 1.5)), ((((sd_2 - wv) * sd_2) < 0.0) ? 1.0 : 0.0), (((sd_2 - wv) >= 0.0) ? 1.0 : -1.0));
}

float sb_chips(float along, float key_2, float r_5) {
    float cell_7 = floor((along / 3.0));
    float _e8 = seed_v();
    float _e11 = fh21_(vec2(cell_7, ((key_2 * 7.31) + _e8)));
    float thr = mix(0.86, 0.97, smoothstep(30.0, 900.0, r_5));
    float f_25 = fract((along / 3.0));
    float side_1 = ((fract((_e11 * 37.0)) < 0.5) ? 1.0 : -1.0);
    return ((((_e11 > thr) ? ((0.3 + ((0.9 * (_e11 - thr)) / (1.0 - thr))) * (1.0 - abs(((f_25 * 2.0) - 1.0)))) : 0.0) * mix(1.6, 1.0, smoothstep(40.0, 600.0, r_5))) * side_1);
}

void sb_take(inout SbCrack c_12, SbSeg g, float age, float w_4, float chip) {
    float ch = max((chip * g.sg), 0.0);
    float _e12 = c_12.d;
    float _e14 = c_12.chip;
    if (((g.d - ch) < (_e12 - _e14))) {
        c_12.d = g.d;
        c_12.age = age;
        c_12.w = w_4;
        c_12.cp = g.cp;
        c_12.chip = ch;
        c_12.nq = g.nq;
        c_12.sw = g.sw;
        return;
    } else {
        return;
    }
}

void sb_edge_line(vec2 q_11, int k_19, int i_17, float t_5, inout SbCrack c_13) {
    SbLine _e5 = sb_line(k_19, i_17);
    float _e6 = sb_run(k_19, i_17, t_5);
    if ((_e6 <= 0.0)) {
        return;
    }
    float key_3 = ((i_17 == 2) ? ((float(k_19) * 5.3) + 40.0) : (float(((((k_19 + i_17) % SB_K) + SB_K) % SB_K)) * 3.7));
    SbSeg _e34 = sb_wseg(q_11, _e5.o, (_e5.o + (_e5.d * SB_FAR)), false, key_3);
    float along_3 = (_e34.s * SB_FAR);
    if ((along_3 < _e6)) {
        float _e39 = sb_reach(k_19, i_17, along_3);
        float _e48 = sb_chips(along_3, key_3, length(_e34.cp));
        sb_take(c_13, _e34, (t_5 - _e39), ((i_17 == 2) ? 0.85 : 1.0), _e48);
    }
    if ((_e6 < SB_FAR)) {
        float _e53 = c_13.tip;
        c_13.tip = min(_e53, length((q_11 - (_e5.o + (_e5.d * _e6)))));
        return;
    } else {
        return;
    }
}

void sb_edge_chord(vec2 q_12, int k_20, int p_23, int n_4, float t_6, inout SbCrack c_14) {
    ivec2 _e6 = sb_sides(k_20, p_23);
    vec2 _e7 = sb_chord(k_20, p_23, n_4);
    float key_4 = float((((k_20 * 64) + (p_23 * 21)) + n_4));
    float _e17 = sb_reach(k_20, _e6.x, _e7.x);
    float _e20 = sb_reach(k_20, _e6.y, _e7.y);
    float _e38 = sb_cell_hash(k_20, ((p_23 * 21) + n_4), 145u);
    float t0_4 = ((max(_e17, _e20) + 0.004) + ((0.025 + (0.11 * smoothstep(30.0, 2500.0, max(_e7.x, _e7.y)))) * _e38));
    if ((t_6 < t0_4)) {
        return;
    }
    SbLine _e43 = sb_line(k_20, _e6.x);
    SbLine _e45 = sb_line(k_20, _e6.y);
    float _e50 = sb_cell_hash(k_20, ((p_23 * 21) + n_4), 147u);
    bool flip = (_e50 < 0.5);
    vec2 a_35 = (flip ? (_e45.o + (_e45.d * _e7.y)) : (_e43.o + (_e43.d * _e7.x)));
    vec2 b_26 = (flip ? (_e43.o + (_e43.d * _e7.x)) : (_e45.o + (_e45.d * _e7.y)));
    float len_4 = length((b_26 - a_35));
    float _e81 = sb_cell_hash(k_20, ((p_23 * 21) + n_4), 148u);
    float tg = (0.035 + (0.05 * _e81));
    float grown = ((len_4 * (t_6 - t0_4)) / tg);
    SbSeg _e94 = sb_wseg(q_12, a_35, b_26, true, (50.0 + (key_4 * 0.37)));
    if (((_e94.s * len_4) < grown)) {
        float _e109 = sb_chips((_e94.s * len_4), (key_4 + 0.5), length(_e94.cp));
        sb_take(c_14, _e94, ((t_6 - t0_4) - (_e94.s * tg)), 0.62, _e109);
    }
    if ((grown < len_4)) {
        float _e113 = c_14.tip;
        c_14.tip = min(_e113, (length((q_12 - (a_35 + ((b_26 - a_35) * (grown / len_4))))) * 1.4));
        return;
    } else {
        return;
    }
}

SbCrack sb_cracks(vec2 q_13, ivec2 cell, float t_7) {
    SbCrack c_15 = SbCrack(0.0, 0.0, 0.0, 0.0, vec2(0.0), 0.0, vec2(0.0), 0.0);
    float f1_ = 9.0;
    float f2_ = 9.0;
    int m_3 = 0;
    c_15 = SbCrack(1000000000.0, 0.0, 1000000000.0, 1.0, vec2(0.0), 0.0, q_13, 0.0);
    int k_46 = cell.x;
    int p_46 = (cell.y / 21);
    int n_14 = (cell.y % 21);
    ivec2 _e20 = sb_sides(k_46, p_46);
    sb_edge_line(q_13, k_46, _e20.x, t_7, c_15);
    sb_edge_line(q_13, k_46, _e20.y, t_7, c_15);
    if ((n_14 > 0)) {
        sb_edge_chord(q_13, k_46, p_46, (n_14 - 1), t_7, c_15);
    } else {
        if ((p_46 == 2)) {
            int _e31 = sb_count(k_46, 0);
            sb_edge_chord(q_13, k_46, 0, (_e31 - 1), t_7, c_15);
        }
    }
    int _e34 = sb_count(k_46, p_46);
    if ((n_14 < _e34)) {
        sb_edge_chord(q_13, k_46, p_46, n_14, t_7, c_15);
    }
    float r_19 = length(q_13);
    if ((r_19 < 70.0)) {
        float tw = (9.004 + (r_19 / 1500.0));
        if ((t_7 > tw)) {
            vec2 g_5 = vec2((log(max(r_19, 0.5)) * 3.0), (atan(q_13.y, q_13.x) * 7.002817));
            vec2 gi = floor(g_5);
            bool loop_init_10 = true;
            while(true) {
                if (!loop_init_10) {
                    int _e117 = m_3;
                    m_3 = (_e117 + 1);
                }
                loop_init_10 = false;
                int _e62 = m_3;
                if ((_e62 < 9)) {
                } else {
                    break;
                }
                {
                    int _e65 = m_3;
                    int _e71 = m_3;
                    vec2 o_4 = vec2(float(((_e65 % 3) - 1)), float(((_e71 / 3) - 1)));
                    vec2 c_37 = (gi + o_4);
                    vec2 cw = vec2(c_37.x, (c_37.y - (44.0 * floor((c_37.y / 44.0)))));
                    float _e89 = seed_v();
                    float _e93 = fh21_((cw + vec2(_e89, 3.0)));
                    float _e94 = seed_v();
                    float _e98 = fh21_((cw + vec2(7.0, _e94)));
                    vec2 h_9 = vec2(_e93, _e98);
                    float dd_1 = length(((((c_37 + vec2(0.15)) + (0.7 * h_9)) - g_5) * vec2(0.55, 1.0)));
                    float _e112 = f1_;
                    if ((dd_1 < _e112)) {
                        float _e114 = f1_;
                        f2_ = _e114;
                        f1_ = dd_1;
                    } else {
                        float _e115 = f2_;
                        if ((dd_1 < _e115)) {
                            f2_ = dd_1;
                        }
                    }
                }
            }
            float fade_1 = smoothstep(70.0, 25.0, r_19);
            float _e123 = f2_;
            float _e124 = f1_;
            float dv_1 = ((((((_e123 - _e124) * r_19) * 0.14279968) * 0.5) + 0.2) / max(fade_1, 0.05));
            float _e137 = c_15.d;
            if ((dv_1 < _e137)) {
                c_15.d = dv_1;
                c_15.age = (t_7 - tw);
                c_15.w = 0.4;
                c_15.cp = q_13;
                c_15.chip = 0.0;
                c_15.nq = q_13;
                c_15.sw = 0.0;
            }
        }
    }
    SbCrack _e150 = c_15;
    return _e150;
}

float sb_hash(int i_18, int k_21, uint s_3) {
    uint _e11 = pcg((((uint(i_18) * 73856093u) ^ (uint(k_21) * 19349663u)) ^ s_3));
    return (float(_e11) * 2.3283064e-10);
}

float sb_vn(float x_9, float z, uint s_4) {
    float ix_1 = floor(x_9);
    float iz = floor(z);
    float tx = (x_9 - ix_1);
    float tz = (z - iz);
    float sx = ((tx * tx) * (3.0 - (2.0 * tx)));
    float sz = ((tz * tz) * (3.0 - (2.0 * tz)));
    int i_70 = int(ix_1);
    int k_47 = int(iz);
    float _e21 = sb_hash(i_70, k_47, s_4);
    float _e24 = sb_hash((i_70 + 1), k_47, s_4);
    float _e27 = sb_hash(i_70, (k_47 + 1), s_4);
    float _e32 = sb_hash((i_70 + 1), (k_47 + 1), s_4);
    return (((_e21 + ((_e24 - _e21) * sx)) + ((_e27 - _e21) * sz)) + (((((_e21 - _e24) - _e27) + _e32) * sx) * sz));
}

int sb_sky(float qx, float qz) {
    float _e2 = seed_v();
    uint s_22 = uint(_e2);
    float cx_1 = floor((qx / 6.0));
    float cz = floor((qz / 6.0));
    float _e20 = sb_vn(((cx_1 + 0.5) / 6.0), ((cz + 0.5) / 6.0), (s_22 ^ 961u));
    float _e25 = sb_hash(int(cx_1), int(cz), (s_22 ^ 962u));
    float n_15 = (_e20 + (0.16 * (_e25 - 0.5)));
    if ((n_15 > 0.62)) {
        return 2;
    }
    float _e40 = sb_vn((qx / 23.0), (qz / 23.0), (s_22 ^ 963u));
    return ((_e40 > 0.66) ? 1 : 0);
}

vec3 sb_block_rgb(int m_4) {
    switch(m_4) {
        case 0: {
            return vec3(0.45490196, 0.65882355, 0.99215686);
        }
        case 1: {
            return vec3(0.5568628, 0.7058824, 0.98039216);
        }
        case 2: {
            return vec3(0.9764706, 0.99607843, 0.99607843);
        }
        case 3: {
            return vec3(0.5568628, 0.7058824, 0.98039216);
        }
        case 4: {
            return vec3(0.4, 0.6, 0.84705883);
        }
        case 5: {
            return vec3(0.05882353, 0.043137256, 0.09803922);
        }
        default: {
            return vec3(0.12941177, 0.039215688, 0.23529412);
        }
    }
}

vec3 sb_qrot(vec4 q_14, vec3 v_6) {
    vec3 t_50 = (2.0 * cross(q_14.xyz, v_6));
    return ((v_6 + (q_14.w * t_50)) + cross(q_14.xyz, t_50));
}

vec3 sb_qinv(vec4 q_15, vec3 v_7) {
    vec3 _e6 = sb_qrot(vec4(-(q_15.xyz), q_15.w), v_7);
    return _e6;
}

vec4 sb_slerp(vec4 a_12, vec4 b0_, float u_7) {
    vec4 b_10 = vec4(0.0);
    float d_6 = 0.0;
    b_10 = b0_;
    vec4 _e4 = b_10;
    d_6 = dot(a_12, _e4);
    float _e7 = d_6;
    if ((_e7 < 0.0)) {
        vec4 _e10 = b_10;
        b_10 = -(_e10);
        float _e12 = d_6;
        d_6 = -(_e12);
    }
    float _e14 = d_6;
    if ((_e14 > 0.9995)) {
        vec4 _e17 = b_10;
        return normalize(mix(a_12, _e17, u_7));
    }
    float _e20 = d_6;
    float th_5 = acos(clamp(_e20, -1.0, 1.0));
    vec4 _e30 = b_10;
    return (((a_12 * sin(((1.0 - u_7) * th_5))) + (_e30 * sin((u_7 * th_5)))) / vec4(sin(th_5)));
}

bool t_sag(float t_8, int i_19) {
    bool local_62 = false;
    float _e9 = sb_w(((SB_SH + (uint(i_19) * SB_SW)) + 12u));
    if ((t_8 > (_e9 - SB_SAG))) {
        local_62 = (t_8 < _e9);
    } else {
        local_62 = false;
    }
    bool _e17 = local_62;
    return _e17;
}

vec4 sb_axis_q(vec3 ax_2, float ang_4) {
    return vec4((ax_2 * sin((ang_4 * 0.5))), cos((ang_4 * 0.5)));
}

vec4 sb_qmul(vec4 a_13, vec4 b_11) {
    return vec4((((a_13.w * b_11.xyz) + (b_11.w * a_13.xyz)) + cross(a_13.xyz, b_11.xyz)), ((a_13.w * b_11.w) - dot(a_13.xyz, b_11.xyz)));
}

vec2 sb_slam(float a_14) {
    if ((a_14 < 0.0)) {
        return vec2(0.13, 0.0);
    }
    if ((a_14 < SB_SLAM)) {
        float x_13 = (a_14 / SB_SLAM);
        return vec2((SB_SLAM_A * (1.0 - (x_13 * x_13))), (0.8 * sin(((3.14159 * x_13) * 0.5))));
    }
    float y = clamp(((a_14 - SB_SLAM) / 0.51), 0.0, 1.0);
    return vec2(((0.018 * sin((3.14159 * y))) * (1.0 - y)), (((0.8 * (1.0 - y)) * (1.0 - y)) * (1.0 + (2.0 * y))));
}

SbPose sb_pose(int i_20, float t_9) {
    bool local_63 = false;
    vec4 q_16 = vec4(0.0);
    uint b_27 = (SB_SH + (uint(i_20) * SB_SW));
    float _e9 = sb_w((b_27 + 12u));
    float _e12 = sb_w((b_27 + 13u));
    float _e15 = sb_w((b_27 + 9u));
    float _e18 = sb_w((b_27 + 10u));
    float _e25 = sb_w((b_27 + 11u));
    vec3 c0_2 = vec3(_e18, (SB_H + (0.5 * _e15)), _e25);
    float _e29 = sb_w((b_27 + 16u));
    float _e32 = sb_w((b_27 + 17u));
    float _e35 = sb_w((b_27 + 18u));
    float _e38 = sb_w((b_27 + 19u));
    vec4 q1_2 = vec4(_e29, _e32, _e35, _e38);
    float _e42 = sb_w((b_27 + 20u));
    float _e45 = sb_w((b_27 + 21u));
    float _e48 = sb_w((b_27 + 22u));
    vec3 c1_ = vec3(_e42, _e45, _e48);
    float _e52 = sb_w((b_27 + 14u));
    if ((t_9 < (_e9 - SB_SAG))) {
        return SbPose(vec4(0.0, 0.0, 0.0, 1.0), c0_2, 0, 0.0);
    }
    float _e66 = sb_w((b_27 + 25u));
    float _e69 = sb_w((b_27 + 26u));
    float _e72 = sb_w((b_27 + 27u));
    vec3 foot_1 = vec3(_e66, _e69, _e72);
    vec3 v1_ = (c1_ - foot_1);
    vec3 hg = normalize((vec3(-(v1_.z), 0.0, v1_.x) + vec3(0.0001, 0.0, 0.0)));
    vec2 _e87 = sb_slam((t_9 - _e12));
    vec4 _e89 = sb_axis_q(hg, _e87.x);
    vec4 _e90 = sb_qmul(_e89, q1_2);
    vec3 _e91 = sb_qrot(_e89, v1_);
    vec3 ce = ((foot_1 + _e91) - vec3(0.0, _e87.y, 0.0));
    if ((t_9 >= _e12)) {
        if ((_e52 > 0.0)) {
            local_63 = (t_9 > (_e52 + 0.1));
        } else {
            local_63 = false;
        }
        bool _e107 = local_63;
        return SbPose(_e90, ce, (_e107 ? 3 : 2), 1.0);
    }
    float _e115 = sb_w((b_27 + 23u));
    float _e118 = sb_w((b_27 + 24u));
    vec2 lay = vec2(_e115, _e118);
    vec3 hinge = normalize((vec3(-(lay.y), 0.0, lay.x) + vec3(0.0001, 0.0, 0.0)));
    float s_23 = smoothstep((_e9 - SB_SAG), _e9, t_9);
    vec4 _e137 = sb_axis_q(hinge, ((-0.07 * s_23) * s_23));
    vec3 cs = (c0_2 - vec3(0.0, ((4.0 * s_23) * s_23), 0.0));
    if ((t_9 < _e9)) {
        return SbPose(_e137, cs, 1, 0.0);
    }
    float u_23 = clamp(((t_9 - _e9) / max((_e12 - _e9), 0.1)), 0.0, 1.0);
    vec4 _e158 = sb_slerp(_e137, _e90, smoothstep(0.0, 1.0, u_23));
    q_16 = _e158;
    float wob = (((0.05 * sin(((2.51328 * (t_9 - _e9)) + (float(i_20) * 1.7)))) * sin((3.14159 * u_23))) + ((0.025 * sin(((1.445136 * (t_9 - _e9)) + float(i_20)))) * sin((3.14159 * u_23))));
    vec4 _e197 = sb_axis_q(normalize((vec3(lay.x, 0.0, lay.y) + vec3(0.0001, 0.0, 0.0))), wob);
    vec4 _e198 = q_16;
    vec4 _e199 = sb_qmul(_e197, _e198);
    q_16 = _e199;
    vec3 c_38 = vec3(mix(cs.x, ce.x, pow(u_23, 1.5)), mix(cs.y, ce.y, pow(u_23, 2.3)), mix(cs.z, ce.z, pow(u_23, 1.5)));
    vec4 _e216 = q_16;
    return SbPose(_e216, c_38, 1, u_23);
}

vec3 sb_poly(vec3 ro, vec3 rd_7, uint b_12, float th, float grow) {
    float t0_ = -1000000000.0;
    float t1_ = 1000000000.0;
    float face = 0.0;
    int k_22 = 0;
    float h_10 = ((0.5 * th) + grow);
    if ((abs(rd_7.y) < 1e-6)) {
        if ((abs(ro.y) > h_10)) {
            return vec3(1.0, -1.0, 0.0);
        }
    } else {
        float a_36 = ((-(h_10) - ro.y) / rd_7.y);
        float c_39 = ((h_10 - ro.y) / rd_7.y);
        t0_ = min(a_36, c_39);
        t1_ = max(a_36, c_39);
        face = ((rd_7.y > 0.0) ? 0.0 : 1.0);
    }
    float _e44 = sb_w((b_12 + 8u));
    int n_16 = int(_e44);
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e127 = k_22;
            k_22 = (_e127 + 1);
        }
        loop_init_11 = false;
        int _e48 = k_22;
        if ((_e48 < 4)) {
        } else {
            break;
        }
        {
            int _e51 = k_22;
            if ((_e51 >= n_16)) {
                break;
            }
            int _e53 = k_22;
            int k1_ = ((_e53 + 1) % n_16);
            int _e57 = k_22;
            float _e62 = sb_w((b_12 + uint((2 * _e57))));
            int _e63 = k_22;
            float _e70 = sb_w((b_12 + uint(((2 * _e63) + 1))));
            vec2 p_47 = vec2(_e62, _e70);
            float _e76 = sb_w((b_12 + uint((2 * k1_))));
            float _e83 = sb_w((b_12 + uint(((2 * k1_) + 1))));
            vec2 q_35 = vec2(_e76, _e83);
            vec2 e_7 = (q_35 - p_47);
            float el = max(length(e_7), 0.0001);
            float al_2 = (((e_7.x * (ro.z - p_47.y)) - (e_7.y * (ro.x - p_47.x))) + (grow * el));
            float be = ((e_7.x * rd_7.z) - (e_7.y * rd_7.x));
            if ((abs(be) < 1e-7)) {
                if ((al_2 < 0.0)) {
                    return vec3(1.0, -1.0, 0.0);
                }
                continue;
            }
            float c_40 = (-(al_2) / be);
            if ((be > 0.0)) {
                float _e122 = t0_;
                if ((c_40 > _e122)) {
                    t0_ = c_40;
                    face = 2.0;
                }
            } else {
                float _e125 = t1_;
                t1_ = min(_e125, c_40);
            }
        }
    }
    float _e130 = t0_;
    float _e131 = t1_;
    float _e132 = face;
    return vec3(_e130, _e131, _e132);
}

vec3 sb_prism(vec3 ro_1, vec3 rd_8, int i_21, float grow_1) {
    uint b_28 = (SB_SH + (uint(i_21) * SB_SW));
    float _e11 = sb_w((b_28 + 9u));
    vec3 _e12 = sb_poly(ro_1, rd_8, b_28, _e11, grow_1);
    return _e12;
}

float sb_inset(vec2 l_1, int i_22) {
    float d_7 = 1000000000.0;
    int k_23 = 0;
    uint b_29 = (SB_SH + (uint(i_22) * SB_SW));
    float _e9 = sb_w((b_29 + 8u));
    int n_17 = int(_e9);
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            int _e61 = k_23;
            k_23 = (_e61 + 1);
        }
        loop_init_12 = false;
        int _e15 = k_23;
        if ((_e15 < 4)) {
        } else {
            break;
        }
        {
            int _e18 = k_23;
            if ((_e18 >= n_17)) {
                break;
            }
            int _e20 = k_23;
            int k1_1 = ((_e20 + 1) % n_17);
            int _e24 = k_23;
            float _e29 = sb_w((b_29 + uint((2 * _e24))));
            int _e30 = k_23;
            float _e37 = sb_w((b_29 + uint(((2 * _e30) + 1))));
            vec2 p_48 = vec2(_e29, _e37);
            float _e43 = sb_w((b_29 + uint((2 * k1_1))));
            float _e50 = sb_w((b_29 + uint(((2 * k1_1) + 1))));
            vec2 q_36 = vec2(_e43, _e50);
            vec2 e_8 = (q_36 - p_48);
            float _e53 = d_7;
            float _e55 = sb_cross2_(e_8, (l_1 - p_48));
            d_7 = min(_e53, (_e55 / max(length(e_8), 0.0001)));
        }
    }
    float _e64 = d_7;
    return _e64;
}

float sb_crumb(vec3 cell_1, int i_23) {
    float _e9 = fh31_((cell_1 + vec3((float(i_23) * 31.7), 0.0, 7.0)));
    float _e21 = gnoise3_(((cell_1 * 0.085) + vec3((float(i_23) * 5.0), 0.0, 0.0)));
    return clamp(((0.45 * _e9) + (0.55 * (0.5 + (1.6 * (_e21 - 0.5))))), 0.0, 1.0);
}

int sb_block_of(vec3 l_2, int i_24, vec3 cellw) {
    uint b_30 = (SB_SH + (uint(i_24) * SB_SW));
    float _e10 = sb_w((b_30 + 9u));
    float d_26 = (l_2.y + (0.5 * _e10));
    float _e16 = sb_inset(l_2.xz, i_24);
    if ((_e16 < 1.0)) {
        return 4;
    }
    if ((d_26 < 1.15)) {
        float _e25 = sb_w((b_30 + 10u));
        float _e30 = sb_w((b_30 + 11u));
        int _e32 = sb_sky((l_2.x + _e25), (l_2.z + _e30));
        return _e32;
    }
    if ((d_26 > (_e10 - 1.15))) {
        ivec3 wc_1 = ivec3(floor(cellw));
        float _e44 = seed_v();
        float _e48 = sb_hash(((wc_1.x * 7) + wc_1.y), wc_1.z, (uint(_e44) ^ 965u));
        return ((_e48 < 0.07) ? 6 : 5);
    }
    return 3;
}

float sb_lids(float t_10) {
    float peer = (0.075 * smoothstep(12.5, 13.6, t_10));
    float slit = (0.05 * smoothstep(14.4, 15.099999, t_10));
    float wide_1 = smoothstep(15.349999, 17.3, t_10);
    float blink_1 = (1.0 - (smoothstep(SB_BLINK, 30.39, t_10) * (1.0 - smoothstep(30.51, 31.1, t_10))));
    float shut = (1.0 - smoothstep(SB_SHUT, 36.75, t_10));
    return ((max(max(peer, slit), wide_1) * blink_1) * shut);
}

float sb_stare(float t_11) {
    float lock = (smoothstep(19.449999, 19.699999, t_11) * (1.0 - smoothstep(20.35, 23.65, t_11)));
    float fl_1 = (smoothstep(34.3, 35.0, t_11) * (1.0 - smoothstep(SB_AWAY, SB_SHUT, t_11)));
    return max(lock, fl_1);
}

float sb_eye_d(float t_12) {
    float d_27 = mix((97.600006 + 70.0), 97.600006, smoothstep(SB_ARRIVE, 14.6, t_12));
    return mix(d_27, 1600.0, smoothstep(36.75, 40.75, t_12));
}

float sb_eye_off(float t_13) {
    float x_14 = clamp(((t_13 - SB_ARRIVE) / 2.0), 0.0, 1.0);
    float c_41 = (x_14 - 1.0);
    float come = ((1.0 + (((1.25 * c_41) * c_41) * c_41)) + ((0.25 * c_41) * c_41));
    float y_1 = clamp(((t_13 - SB_AWAY) / 1.4), 0.0, 1.0);
    return ((2.3 * (1.0 - come)) + (((2.5 * y_1) * y_1) * (3.0 - (2.0 * y_1))));
}

EyF sb_eye_head(float t_14) {
    float _e1 = seed_v();
    vec3 H_3 = vec3(0.0, 560.0, 0.0);
    vec4 _e9 = _group_0_binding_4_fs.mod_params[3];
    vec2 _e11 = anchor_xz();
    vec2 me = (_e9.xz - _e11);
    vec3 m3_ = ((dot(me, me) > 1.0) ? vec3(me.x, 0.0, me.y) : vec3(0.0, 0.0, 300.0));
    vec3 w_11 = normalize((H_3 - m3_));
    vec3 z0_ = normalize(mix(vec3(0.0, -1.0, 0.0), -(w_11), 0.7));
    vec3 x0_1 = normalize(cross(normalize(vec3(m3_.x, 0.0, m3_.z)), z0_));
    float sg_3 = ((fract((_e1 * 0.137)) > 0.5) ? 1.0 : -1.0);
    vec3 side_2 = (-(x0_1) * sg_3);
    float _e52 = sb_eye_off(t_14);
    float _e53 = sb_eye_d(t_14);
    vec3 e_9 = ((H_3 + (w_11 * _e53)) + ((side_2 * _e52) * 150.0));
    vec3 z_3 = normalize((z0_ - ((side_2 * 0.25) * min(_e52, 1.5))));
    vec3 x1_1 = normalize((x0_1 - (z_3 * dot(x0_1, z_3))));
    vec3 y_2 = cross(z_3, x1_1);
    vec3 x_15 = (x1_1 * sg_3);
    return EyF(e_9, x_15, y_2, z_3, vec3(0.0, 0.0, 1.0));
}

vec3 sb_eye_gaze(EyF h_1, vec3 ro_2, float t_15) {
    vec3 g_1 = vec3(0.0);
    float _e3 = seed_v();
    vec3 e_10 = h_1.e;
    float u_24 = (max((t_15 - SB_ARRIVE), 0.0) * 1.3);
    float k_48 = floor(u_24);
    float _e16 = fh21_(vec2(k_48, (_e3 + 5.0)));
    float sm = clamp(((fract(u_24) - (0.3 * _e16)) / 0.14), 0.0, 1.0);
    float c_42 = (sm - 1.0);
    float jm = ((1.0 + (((1.6 * c_42) * c_42) * c_42)) + ((0.6 * c_42) * c_42));
    float _e38 = fh21_(vec2((k_48 - 1.0), _e3));
    float _e44 = fh21_(vec2((k_48 - 1.0), (_e3 + 3.0)));
    vec2 p0_1 = (vec2(_e38, _e44) - vec2(0.5));
    float _e50 = fh21_(vec2(k_48, _e3));
    float _e54 = fh21_(vec2(k_48, (_e3 + 3.0)));
    vec2 p1_ = (vec2(_e50, _e54) - vec2(0.5));
    vec2 pl_2 = (mix(p0_1, p1_, jm) * 320.0);
    vec3 srch = normalize((vec3(pl_2.x, 0.0, pl_2.y) - e_10));
    float xl = clamp(((t_15 - SB_LOCK) / 0.6), 0.0, 1.0);
    float cl = (xl - 1.0);
    float f_26 = ((t_15 < SB_LOCK) ? 0.0 : ((1.0 + (((1.8 * cl) * cl) * cl)) + ((0.8 * cl) * cl)));
    float tt_2 = (max(((t_15 - SB_LOCK) - 0.6), 0.0) / 1.9);
    float kk_3 = floor(tt_2);
    float jm2_ = smoothstep(0.0, 0.05, fract(tt_2));
    float _e105 = fh21_(vec2((kk_3 - 1.0), _e3));
    float _e111 = fh21_(vec2((kk_3 - 1.0), (_e3 + 3.0)));
    vec2 j0_ = vec2(_e105, _e111);
    float _e114 = fh21_(vec2(kk_3, _e3));
    float _e118 = fh21_(vec2(kk_3, (_e3 + 3.0)));
    vec2 j1_ = vec2(_e114, _e118);
    vec2 jit = (((mix(j0_, j1_, jm2_) - vec2(0.5)) * 0.05) * smoothstep(19.75, 20.15, t_15));
    vec3 gv = normalize((mix(srch, normalize((ro_2 - e_10)), f_26) + (((h_1.x * jit.x) + (h_1.y * jit.y)) * f_26)));
    g_1 = vec3(dot(gv, h_1.x), dot(gv, h_1.y), dot(gv, h_1.z));
    float _e152 = g_1.z;
    float ang_7 = acos(clamp(_e152, -1.0, 1.0));
    float a2_ = (0.62 * tanh((ang_7 / 0.62)));
    vec3 _e162 = g_1;
    return vec3((normalize((_e162.xy + vec2(1e-5, 0.0))) * sin(a2_)), cos(a2_));
}

float ey_pn(vec2 p_24, float n_5) {
    vec2 i_71 = floor(p_24);
    vec2 f_27 = (p_24 - i_71);
    vec2 u_25 = (((f_27 * f_27) * f_27) * ((f_27 * ((f_27 * 6.0) - vec2(15.0))) + vec2(10.0)));
    float i0_ = (i_71.x - (n_5 * floor((i_71.x / n_5))));
    float i1_ = (((i0_ + 1.0) >= n_5) ? 0.0 : (i0_ + 1.0));
    vec2 _e31 = grad2_(vec2(i0_, i_71.y));
    float a_37 = dot(_e31, f_27);
    vec2 _e35 = grad2_(vec2(i1_, i_71.y));
    float b_31 = dot(_e35, (f_27 - vec2(1.0, 0.0)));
    vec2 _e45 = grad2_(vec2(i0_, (i_71.y + 1.0)));
    float c_43 = dot(_e45, (f_27 - vec2(0.0, 1.0)));
    vec2 _e55 = grad2_(vec2(i1_, (i_71.y + 1.0)));
    float d_28 = dot(_e55, (f_27 - vec2(1.0, 1.0)));
    return (mix(mix(a_37, b_31, u_25.x), mix(c_43, d_28, u_25.x), u_25.y) * 0.9);
}

float ey_smax(float a_15, float b_13, float k_24) {
    float h_11 = clamp((0.5 + ((0.5 * (b_13 - a_15)) / k_24)), 0.0, 1.0);
    return (mix(a_15, b_13, h_11) + ((k_24 * h_11) * (1.0 - h_11)));
}

float ey_face(vec2 p_25) {
    float z_1 = 0.0;
    vec2 q_37 = vec2((p_25.x * 0.85), (p_25.y * ((p_25.y > 0.0) ? 1.55 : 1.35)));
    float rr_1 = length(q_37);
    z_1 = (0.4 + (0.65 * smoothstep(0.85, 1.7, rr_1)));
    float _e22 = z_1;
    z_1 = (_e22 + ((0.15 * smoothstep(0.8, 1.4, p_25.y)) * (1.0 - smoothstep(0.7, 1.7, p_25.x))));
    float _e37 = z_1;
    z_1 = (_e37 + ((0.45 * (1.0 - smoothstep(-1.9, -1.0, p_25.x))) * (1.0 - smoothstep(-0.3, 1.2, p_25.y))));
    float _e54 = z_1;
    z_1 = (_e54 - (0.4 * smoothstep(1.2, 2.4, p_25.x)));
    float _e62 = z_1;
    return _e62;
}

float ey_h(vec2 p_26, vec3 cb, float op) {
    float lid = 0.0;
    float r2_1 = dot(p_26, p_26);
    lid = sqrt(max((1.21 - r2_1), 0.0));
    vec2 dc_1 = (p_26 - (cb.xy * 2.0618556));
    float _e14 = lid;
    lid = (_e14 + (0.075 * exp((-(dot(dc_1, dc_1)) / 0.17))));
    float u_26 = clamp((p_26.x / 1.05), -1.0, 1.0);
    float yc = ((0.58 + (0.2 * (1.0 - (u_26 * u_26)))) - (0.05 * u_26));
    float fo = ((p_26.y - yc) / 0.07);
    float _e43 = lid;
    lid = (_e43 - (((0.035 + (0.05 * op)) * exp((-(fo) * fo))) * (1.0 - (u_26 * u_26))));
    float yl = (-0.62 - (0.1 * (1.0 - (u_26 * u_26))));
    float fl_2 = ((p_26.y - yl) / 0.1);
    float _e68 = lid;
    lid = (_e68 - ((0.025 * exp((-(fl_2) * fl_2))) * (1.0 - (u_26 * u_26))));
    float _e79 = lid;
    float _e80 = ey_face(p_26);
    float _e82 = ey_smax(_e79, _e80, 0.22);
    return _e82;
}

vec2 ey_fiss(vec2 p_27, float op_1, float wide, float gy) {
    float u_27 = clamp((p_27.x / 0.9), -1.0, 1.0);
    float b_32 = max((1.0 - (u_27 * u_27)), 1e-5);
    float mid = ((-0.1 + (0.05 * b_32)) + (0.05 * u_27));
    float fo_1 = ((gy * sqrt(b_32)) * op_1);
    float up_4 = ((mid + ((((0.47 + (0.15 * wide)) * pow(b_32, 0.62)) * (1.0 - (0.1 * u_27))) * op_1)) + (0.3 * fo_1));
    float lo_5 = ((mid - (((0.36 * pow(b_32, 0.85)) * (1.0 + (0.08 * u_27))) * sqrt(op_1))) + (0.14 * fo_1));
    return vec2(min((p_27.y - lo_5), (up_4 - p_27.y)), (up_4 - p_27.y));
}

vec3 ey_env(vec3 pw, vec3 r_6, float t_16, vec3 world) {
    vec3 up_5 = (world * 0.22);
    if ((r_6.y > -0.01)) {
        return up_5;
    }
    vec2 q_38 = (pw.xz + (r_6.xz * (min((SB_H - pw.y), 0.0) / r_6.y)));
    ivec2 _e20 = sb_cell(q_38);
    float o_5 = (0.85 * (1.0 - smoothstep(0.0, 260.0, length(q_38))));
    float _e32 = sb_cell_hash(_e20.x, _e20.y, 129u);
    float glass_1 = (0.2 + (0.25 * _e32));
    float k_49 = ((1.0 - smoothstep(-0.3, -0.02, r_6.y)) * (1.0 - smoothstep(1200.0, 3000.0, length(q_38))));
    return mix(up_5, (world * mix(glass_1, 1.0, o_5)), k_49);
}

float hd_flare(float t_17) {
    float a_38 = (t_17 - HD_FLARE);
    return (smoothstep(-0.05, 0.03, a_38) * exp((-(max((a_38 - 0.03), 0.0)) / 0.75)));
}

vec4 sb_eye(vec3 ro_3, vec3 rd_9, float t_18, float px_2, float nk) {
    EyF f_9 = EyF(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    float ta_1 = 0.0;
    float tb = 0.0;
    bool hit_3 = false;
    int i_25 = 1;
    int i_26 = 0;
    float th_1 = 0.0;
    vec3 p_28 = vec3(0.0);
    vec2 fs = vec2(0.0);
    int kind_1 = 0;
    bool corn = false;
    float kk_1 = 1.0;
    bool local_64 = false;
    float te = 1000000000.0;
    bool local_65 = false;
    bool local_66 = false;
    float a_16 = 0.0;
    float b_14 = 0.0;
    int i_27 = 0;
    vec3 n_6 = vec3(0.0);
    vec3 col = vec3(0.0);
    vec3 alb = vec3(0.0);
    float cover = 1.0;
    bool local_67 = false;
    bool local_68 = false;
    bool local_69 = false;
    bool local_70 = false;
    vec3 bump = vec3(0.0);
    float tight = 0.0;
    int i_28 = 0;
    vec3 glow = vec3(0.0);
    vec3 iris = vec3(0.0);
    vec3 inner = vec3(0.0);
    EyF _e5 = sb_eye_head(t_18);
    f_9 = _e5;
    vec3 _e8 = f_9.e;
    vec3 ocw = ((ro_3 - _e8) / vec3(78.0));
    vec3 _e14 = f_9.x;
    vec3 _e17 = f_9.y;
    vec3 _e20 = f_9.z;
    vec3 o_6 = vec3(dot(ocw, _e14), dot(ocw, _e17), dot(ocw, _e20));
    vec3 _e24 = f_9.x;
    vec3 _e27 = f_9.y;
    vec3 _e30 = f_9.z;
    vec3 d_29 = vec3(dot(rd_9, _e24), dot(rd_9, _e27), dot(rd_9, _e30));
    if ((d_29.z > -0.06)) {
        return vec4(0.0);
    }
    float t0_5 = ((1.7 - o_6.z) / d_29.z);
    float t1_2 = ((0.3 - o_6.z) / d_29.z);
    if ((length((o_6.xy + (d_29.xy * (0.5 * (t0_5 + t1_2))))) > (EY_FACE + ((0.5 * (t1_2 - t0_5)) * length(d_29.xy))))) {
        return vec4(0.0);
    }
    EyF _e68 = f_9;
    vec3 _e69 = sb_eye_gaze(_e68, ro_3, t_18);
    f_9.g = _e69;
    vec3 _e71 = f_9.g;
    vec3 cb_1 = (_e71 * EY_CD);
    float _e74 = sb_lids(t_18);
    float _e75 = sb_stare(t_18);
    ta_1 = t0_5;
    tb = t1_2;
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e97 = i_25;
            i_25 = (_e97 + 1);
        }
        loop_init_13 = false;
        int _e82 = i_25;
        if ((_e82 <= 24)) {
        } else {
            break;
        }
        {
            int _e85 = i_25;
            float tt_3 = mix(t0_5, t1_2, (float(_e85) / 24.0));
            vec3 p_49 = (o_6 + (d_29 * tt_3));
            float _e94 = ey_h(p_49.xy, cb_1, _e74);
            if ((p_49.z < _e94)) {
                tb = tt_3;
                hit_3 = true;
                break;
            }
            ta_1 = tt_3;
        }
    }
    bool _e100 = hit_3;
    if (!(_e100)) {
        return vec4(0.0);
    }
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e120 = i_26;
            i_26 = (_e120 + 1);
        }
        loop_init_14 = false;
        int _e106 = i_26;
        if ((_e106 < 6)) {
        } else {
            break;
        }
        {
            float _e109 = ta_1;
            float _e110 = tb;
            float tm_1 = (0.5 * (_e109 + _e110));
            vec3 p_50 = (o_6 + (d_29 * tm_1));
            float _e118 = ey_h(p_50.xy, cb_1, _e74);
            if ((p_50.z < _e118)) {
                tb = tm_1;
            } else {
                ta_1 = tm_1;
            }
        }
    }
    float _e123 = tb;
    th_1 = _e123;
    float _e125 = th_1;
    p_28 = (o_6 + (d_29 * _e125));
    vec3 _e129 = p_28;
    vec3 _e131 = p_28;
    float _e137 = f_9.g.y;
    vec2 _e138 = ey_fiss((_e129.xy / vec2(length(_e131))), _e74, _e75, _e137);
    fs = _e138;
    float _e147 = fs.x;
    if ((_e147 > 0.0)) {
        vec3 _e152 = p_28;
        vec3 _e154 = p_28;
        local_64 = (dot(_e152.xy, _e154.xy) < 1.0);
    } else {
        local_64 = false;
    }
    bool _e160 = local_64;
    if (_e160) {
        float bq = dot(o_6, d_29);
        float disc = ((bq * bq) - (dot(o_6, o_6) - 1.0));
        if ((disc > 0.0)) {
            te = (-(bq) - sqrt(disc));
        }
        vec3 oc2_ = (o_6 - cb_1);
        float bq2_ = dot(oc2_, d_29);
        float disc2_ = ((bq2_ * bq2_) - (dot(oc2_, oc2_) - 0.4096));
        if ((disc2_ > 0.0)) {
            float tc_3 = (-(bq2_) - sqrt(disc2_));
            float _e186 = te;
            if ((tc_3 < _e186)) {
                vec3 _e193 = f_9.g;
                local_65 = (dot((o_6 + (d_29 * tc_3)), _e193) > EY_LZ);
            } else {
                local_65 = false;
            }
            bool _e198 = local_65;
            if (_e198) {
                te = tc_3;
                corn = true;
            }
        }
        float _e200 = te;
        vec3 pe = (o_6 + (d_29 * _e200));
        float _e203 = te;
        if ((_e203 < 100000000.0)) {
            float _e214 = f_9.g.y;
            vec2 _e215 = ey_fiss((pe.xy / vec2(length(pe))), _e74, _e75, _e214);
            local_66 = (_e215.x > 0.0);
        } else {
            local_66 = false;
        }
        bool _e220 = local_66;
        if (_e220) {
            kind_1 = 2;
            float _e222 = te;
            th_1 = _e222;
        } else {
            float _e223 = th_1;
            a_16 = _e223;
            float _e225 = te;
            float _e226 = th_1;
            b_14 = min(_e225, (_e226 + 0.7));
            bool loop_init_15 = true;
            while(true) {
                if (!loop_init_15) {
                    int _e254 = i_27;
                    i_27 = (_e254 + 1);
                }
                loop_init_15 = false;
                int _e233 = i_27;
                if ((_e233 < 6)) {
                } else {
                    break;
                }
                {
                    float _e236 = a_16;
                    float _e237 = b_14;
                    float m_20 = (0.5 * (_e236 + _e237));
                    vec3 pm = (o_6 + (d_29 * m_20));
                    float _e249 = f_9.g.y;
                    vec2 _e250 = ey_fiss((pm.xy / vec2(length(pm))), _e74, _e75, _e249);
                    if ((_e250.x > 0.0)) {
                        a_16 = m_20;
                    } else {
                        b_14 = m_20;
                    }
                }
            }
            kind_1 = 1;
            float _e258 = b_14;
            vec3 _e264 = p_28;
            kk_1 = clamp(((length((o_6 + (d_29 * _e258))) - 1.0) / max((length(_e264) - 1.0), 0.001)), 0.0, 1.0);
            float _e272 = b_14;
            th_1 = _e272;
            corn = false;
        }
        float _e274 = th_1;
        p_28 = (o_6 + (d_29 * _e274));
        vec3 _e277 = p_28;
        vec3 _e279 = p_28;
        float _e285 = f_9.g.y;
        vec2 _e286 = ey_fiss((_e277.xy / vec2(length(_e279))), _e74, _e75, _e285);
        fs = _e286;
    }
    float _e287 = th_1;
    float aa = max((px_2 * _e287), 0.0015);
    float _e291 = seed_v();
    vec3 _e293 = f_9.e;
    vec3 _e295 = f_9.x;
    float _e297 = p_28.x;
    vec3 _e300 = f_9.y;
    float _e302 = p_28.y;
    vec3 _e306 = f_9.z;
    float _e308 = p_28.z;
    vec3 pw_1 = (_e293 + ((((_e295 * _e297) + (_e300 * _e302)) + (_e306 * _e308)) * SB_EYE_R));
    vec3 hc = vec3(0.0, 560.0, 0.0);
    vec3 lv_1 = (hc - pw_1);
    float l2_2 = dot(lv_1, lv_1);
    vec3 ld = (lv_1 * inversesqrt(l2_2));
    float night = mix(0.18, 1.0, nk);
    vec4 _e327 = _group_0_binding_4_fs.sky_color;
    vec3 _e329 = srgb_to_linear(_e327.xyz);
    vec3 world_1 = (((_e329 * 0.55) + vec3(0.15, 0.17, 0.14)) * night);
    vec3 lc = ((((world_1 * EY_LIT) * 7200.0) / vec3((7200.0 + l2_2))) * clamp(((-(ld.y) * 1.3) + 0.15), 0.0, 1.0));
    float _e357 = _group_0_binding_4_fs.sun.x;
    float _e361 = _group_0_binding_4_fs.sun.z;
    vec3 sh = vec3(_e357, 0.0, _e361);
    vec3 ls = normalize(((hc + (sh * (40.0 / max(length(sh), 0.05)))) - pw_1));
    vec3 _e373 = p_28;
    n_6 = _e373;
    int _e376 = kind_1;
    if ((_e376 == 0)) {
        vec3 _e379 = p_28;
        float _e381 = ey_h(_e379.xy, cb_1, _e74);
        vec3 _e382 = p_28;
        float _e387 = ey_h((_e382.xy + vec2(0.004, 0.0)), cb_1, _e74);
        vec3 _e391 = p_28;
        float _e396 = ey_h((_e391.xy + vec2(0.0, 0.004)), cb_1, _e74);
        n_6 = normalize(vec3((-((_e387 - _e381)) / 0.004), (-((_e396 - _e381)) / 0.004), 1.0));
    } else {
        int _e403 = kind_1;
        if ((_e403 == 1)) {
            vec3 _e406 = p_28;
            vec3 _e408 = p_28;
            vec2 dp_2 = (_e406.xy / vec2(length(_e408)));
            float s0_1 = fs.x;
            float _e419 = f_9.g.y;
            vec2 _e420 = ey_fiss((dp_2 + vec2(0.004, 0.0)), _e74, _e75, _e419);
            float sx_1 = (_e420.x - s0_1);
            float _e428 = f_9.g.y;
            vec2 _e429 = ey_fiss((dp_2 + vec2(0.0, 0.004)), _e74, _e75, _e428);
            float sy = (_e429.x - s0_1);
            vec3 _e440 = p_28;
            vec3 _e445 = p_28;
            vec3 _e446 = p_28;
            float _e450 = kk_1;
            n_6 = normalize(mix(normalize((vec3(normalize((vec2(sx_1, sy) + vec2(1e-6, 0.0))), 0.0) + (_e440 * 0.55))), (_e445 / vec3(length(_e446))), smoothstep(0.4, 1.0, _e450)));
        } else {
            bool _e456 = corn;
            if (_e456) {
                vec3 _e457 = p_28;
                n_6 = ((_e457 - cb_1) / vec3(0.64));
            }
        }
    }
    vec3 _e463 = f_9.x;
    float _e465 = n_6.x;
    vec3 _e468 = f_9.y;
    float _e470 = n_6.y;
    vec3 _e474 = f_9.z;
    float _e476 = n_6.z;
    vec3 nw = (((_e463 * _e465) + (_e468 * _e470)) + (_e474 * _e476));
    vec3 rw = reflect(rd_9, nw);
    float hs_3 = clamp(dot(rw, ls), 0.0, 1.0);
    float _e483 = fs.x;
    float _e491 = fs.y;
    float lid_ao = (mix(0.12, 1.0, smoothstep(0.0, 0.16, _e483)) * mix(0.4, 1.0, smoothstep(0.0, 0.36, _e491)));
    vec3 _e508 = f_9.g;
    vec3 gr = normalize((cross(_e508, vec3(0.0, 1.0, 0.0)) + vec3(0.0001, 0.0, 0.0)));
    vec3 _e521 = f_9.g;
    vec3 gu = cross(gr, _e521);
    float _e523 = hd_flare(t_18);
    float _e525 = fs.x;
    float _e528 = fs.y;
    float lm = max(-(_e525), max(_e528, 0.0));
    float _e533 = p_28.x;
    float _e537 = p_28.x;
    float lx0_ = ((_e533 * 46.0) + (0.6 * sin(((_e537 * 9.0) + _e291))));
    float _e549 = fh21_(vec2(floor(lx0_), (_e291 + 11.0)));
    float _e559 = p_28.x;
    float _e563 = gnoise2_(vec2((_e559 * 13.0), _e291));
    float lx_1 = ((lx0_ + ((((_e549 - 0.5) * 2.5) * lm) / 0.08)) + (0.8 * (_e563 - 0.5)));
    float _e573 = fh21_(vec2(floor(lx_1), (_e291 + 17.0)));
    float llen = (0.03 + ((0.07 * _e573) * _e573));
    float lw = clamp((1.5 - (aa * 170.0)), 0.0, 1.0);
    float ltip = (1.0 - smoothstep((0.3 * llen), llen, lm));
    float strand_x = mix(0.35, ((1.0 - smoothstep(0.04, (0.05 + (0.13 * ltip)), abs((fract(lx_1) - 0.5)))) * step(0.2, (_e573 + 0.25))), lw);
    float _e609 = p_28.x;
    vec3 _e610 = p_28;
    float lmid = (1.0 - smoothstep(0.55, 0.85, abs((_e609 / max(length(_e610), 0.001)))));
    int _e621 = kind_1;
    if ((_e621 < 2)) {
        float _e625 = fs.x;
        float m_21 = max(-(_e625), 0.0);
        float _e630 = fs.y;
        float ul = (1.0 - smoothstep(0.0, 0.1, _e630));
        vec3 _e640 = p_28;
        float _e647 = gnoise2_(((_e640.xy * 6.0) + vec2(_e291, 0.0)));
        vec3 _e653 = p_28;
        float _e657 = gnoise2_((_e653.xy * 23.0));
        alb = ((vec3(0.3, 0.215, 0.205) * (0.7 + (0.6 * _e647))) * (0.85 + (0.3 * _e657)));
        float cw_1 = clamp((1.0 - (aa * 140.0)), 0.0, 1.0);
        if ((cw_1 > 0.0)) {
            vec3 _e672 = p_28;
            float _e681 = gnoise2_(((_e672.xy * vec2(4.0, 9.0)) + vec2(_e291, 1.0)));
            vec3 _e700 = p_28;
            float _e704 = gnoise2_((_e700.xy * 11.0));
            float crs = ((((smoothstep(0.6, 1.0, sin(((m_21 * 95.0) + (6.0 * _e681)))) * smoothstep(0.035, 0.06, m_21)) * (1.0 - smoothstep(0.08, 0.22, m_21))) * cw_1) * (0.4 + (0.6 * _e704)));
            vec3 _e710 = alb;
            alb = (_e710 * (1.0 - (0.3 * crs)));
        }
        if ((aa < 0.003)) {
            local_67 = (m_21 > 0.03);
        } else {
            local_67 = false;
        }
        bool _e723 = local_67;
        if (_e723) {
            local_68 = (m_21 < 0.6);
        } else {
            local_68 = false;
        }
        bool _e729 = local_68;
        if (_e729) {
            vec3 _e732 = p_28;
            float _e741 = gnoise2_(((_e732.xy * vec2(3.0, 12.0)) + vec2(_e291, 4.0)));
            vec3 _e772 = p_28;
            float _e779 = gnoise2_(((_e772.xy * 17.0) + vec2(2.0, _e291)));
            float fine_1 = (((((smoothstep(0.55, 1.0, sin(((m_21 * 230.0) + (9.0 * _e741)))) * smoothstep(0.03, 0.08, m_21)) * (1.0 - smoothstep(0.3, 0.6, m_21))) * clamp((1.0 - (aa * 330.0)), 0.0, 1.0)) * (0.35 + (0.65 * (1.0 - _e74)))) * (0.3 + (0.7 * _e779)));
            vec3 _e785 = alb;
            alb = (_e785 * (1.0 - (0.28 * fine_1)));
        }
        if ((aa < 0.016)) {
            local_69 = (m_21 > 0.04);
        } else {
            local_69 = false;
        }
        bool _e798 = local_69;
        if (_e798) {
            local_70 = (m_21 < 0.7);
        } else {
            local_70 = false;
        }
        bool _e804 = local_70;
        if (_e804) {
            vec3 _e805 = p_28;
            float _e812 = gnoise2_(((_e805.xy * 5.5) + vec2(_e291, 9.0)));
            vec3 _e815 = p_28;
            float _e822 = gnoise2_(((_e815.xy * 13.0) + vec2(1.0, _e291)));
            float lv_2 = abs(((_e812 - 0.5) + (0.35 * (_e822 - 0.5))));
            float lvk = ((((1.0 - smoothstep(0.0, (0.012 + (aa * 1.5)), lv_2)) * smoothstep(0.04, 0.12, m_21)) * (1.0 - smoothstep(0.35, 0.7, m_21))) * clamp((1.0 - (aa * 60.0)), 0.0, 1.0));
            vec3 _e853 = alb;
            alb = mix(_e853, mix(vec3(0.2, 0.09, 0.14), vec3(0.03, 0.028, 0.06), 0.72), (0.53 * lvk));
        }
        float _e867 = kk_1;
        float wet = (1.0 - smoothstep(0.3, 0.9, _e867));
        vec3 _e873 = alb;
        alb = mix(_e873, mix(vec3(0.22, 0.12, 0.12), vec3(0.1, 0.06, 0.06), ul), wet);
        float _e896 = kk_1;
        float lash = ((((1.0 - smoothstep(0.0, mix((0.45 * llen), llen, ul), m_21)) * mix(0.55, 0.95, ul)) * strand_x) * smoothstep(0.6, 1.0, _e896));
        vec3 _e901 = alb;
        alb = (_e901 * (1.0 - lash));
        float _e906 = p_28.x;
        float u_28 = clamp((_e906 / 1.05), -1.0, 1.0);
        float _e913 = p_28.y;
        float fo_2 = ((_e913 - ((0.58 + (0.2 * (1.0 - (u_28 * u_28)))) - (0.05 * u_28))) / 0.09);
        float fold = (1.0 - (((0.35 + (0.35 * _e74)) * exp((-(fo_2) * fo_2))) * (1.0 - (u_28 * u_28))));
        float _e942 = p_28.z;
        float _e959 = kk_1;
        float ao_1 = ((((0.45 + (0.55 * smoothstep(0.35, 0.95, _e942))) * (0.5 + (0.5 * smoothstep(0.0, 0.12, m_21)))) * fold) * mix(0.3, 1.0, smoothstep(0.0, 0.5, _e959)));
        if ((cw_1 > 0.0)) {
            vec3 _e972 = p_28;
            float _e979 = gnoise2_(((_e972.xy * 14.0) + vec2(3.0, _e291)));
            vec3 _e983 = f_9.x;
            vec3 _e985 = p_28;
            float _e992 = gnoise2_(((_e985.xy * 14.0) + vec2(_e291, 7.0)));
            vec3 _e996 = f_9.y;
            bump = (((_e979 - 0.5) * _e983) + ((_e992 - 0.5) * _e996));
        }
        vec3 _e999 = p_28;
        float _e1006 = gnoise2_(((_e999.xy * 4.0) + vec2(5.0, _e291)));
        vec3 _e1010 = f_9.x;
        vec3 _e1012 = p_28;
        float _e1019 = gnoise2_(((_e1012.xy * 4.0) + vec2(_e291, 2.0)));
        vec3 _e1023 = f_9.y;
        vec3 bump2_ = (((_e1006 - 0.5) * _e1010) + ((_e1019 - 0.5) * _e1023));
        vec3 _e1026 = bump;
        vec3 nb_1 = normalize(((nw + ((_e1026 * 0.35) * cw_1)) + (bump2_ * 0.3)));
        vec3 hv_2 = normalize((ls - rd_9));
        float _e1038 = p_28.x;
        float _e1042 = gnoise2_(vec2((_e1038 * 20.0), _e291));
        float rn = smoothstep(0.35, 0.75, _e1042);
        float _e1062 = kk_1;
        float rim = (((exp(((-(m_21) * m_21) / max(6.4e-5, (aa * aa)))) * (0.5 + (0.5 * smoothstep(0.0, 0.1, _e74)))) * rn) * smoothstep(0.5, 1.0, _e1062));
        float _e1067 = kk_1;
        float _e1071 = kk_1;
        float wl = (exp(((-((_e1067 - 0.12)) * (_e1071 - 0.12)) / 0.006)) * (0.6 + (0.4 * rn)));
        vec3 _e1083 = alb;
        col = ((((_e1083 * lc) * clamp(((dot(nb_1, ld) * 0.75) + 0.25), 0.0, 1.0)) * ao_1) + (lc * (((pow(clamp(dot(nb_1, hv_2), 0.0, 1.0), 14.0) * 0.012) * ao_1) + ((rim * 0.3) * pow(hs_3, 4.0)))));
        float edk = clamp((HD_DM * (((0.9 * (1.0 - clamp((dot(nb_1, ld) + 0.05), 0.0, 1.0))) + (0.6 * (1.0 - fold))) + (0.25 * (1.0 - smoothstep(0.0, 0.12, m_21))))), 0.0, 1.0);
        vec3 _e1132 = col;
        col = (mix((_e1132 * 0.85), (vec3(0.008, 0.007, 0.018) * lc), (0.9 * edk)) + (lc * (((pow(hs_3, 40.0) * 0.15) * wet) + (wl * (0.04 + (0.5 * pow(hs_3, 4.0)))))));
        vec3 _e1160 = p_28;
        cover = (1.0 - smoothstep(1.6000001, EY_FACE, length((_e1160.xy * vec2(0.8, 1.0)))));
    } else {
        bool _e1170 = corn;
        if (!(_e1170)) {
            vec3 _e1172 = p_28;
            vec3 _e1174 = p_28;
            vec3 _e1176 = p_28;
            vec3 _e1178 = f_9.g;
            vec3 q_39 = vec3(dot(_e1172, gr), dot(_e1174, gu), dot(_e1176, _e1178));
            float tb2_ = acos(clamp(q_39.z, -1.0, 1.0));
            float pb_3 = ((atan(q_39.y, q_39.x) / TAU) + 0.5);
            float _e1200 = ey_pn(vec2((pb_3 * 14.0), ((tb2_ * 3.2) + _e291)), 14.0);
            float _e1209 = ey_pn(vec2((pb_3 * 37.0), ((tb2_ * 7.0) + 3.0)), 37.0);
            float vw = (0.022 + (aa * 1.5));
            float vein = (((1.0 - smoothstep(0.0, vw, abs((_e1200 + (0.3 * _e1209))))) * 0.9) + ((1.0 - smoothstep(0.0, (vw * 0.7), abs(_e1209))) * 0.5));
            float vk = (((vein * smoothstep(0.6, 1.15, tb2_)) * (0.45 + (0.55 * abs(q_39.x)))) * clamp((1.0 - (aa * 25.0)), 0.0, 1.0));
            float _e1268 = gnoise2_(vec2((pb_3 * 40.0), (tb2_ * 10.0)));
            alb = (mix(vec3(0.85, 0.8, 0.8), vec3(0.62, 0.54, 0.48), smoothstep(0.85, 1.45, tb2_)) * (0.88 + (0.24 * _e1268)));
            vec3 _e1274 = alb;
            alb = mix(_e1274, vec3(0.42, 0.05, 0.06), clamp(vk, 0.0, 1.0));
            vec3 _e1281 = alb;
            alb = (_e1281 * (1.0 - (0.65 * (1.0 - smoothstep(0.555, 0.68, tb2_)))));
            float fr_1 = (0.025 + (0.975 * pow((1.0 - clamp(dot(-(rd_9), nw), 0.0, 1.0)), 5.0)));
            vec3 _e1303 = alb;
            vec3 _e1315 = ey_env(pw_1, rw, t_18, (world_1 * 0.35));
            col = ((((_e1303 * lc) * clamp(((dot(nw, ld) * 0.5) + 0.55), 0.0, 1.0)) * lid_ao) + (((_e1315 * fr_1) + (world_1 * ((pow(hs_3, 250.0) * 0.6) + (pow(hs_3, 30.0) * 0.02)))) * lid_ao));
            float _e1331 = fs.x;
            float _e1336 = fs.x;
            float _e1346 = fs.y;
            float _e1348 = fs.x;
            float tear = (exp(((-((_e1331 - 0.012)) * (_e1336 - 0.012)) / max(3.6e-5, (aa * aa)))) * step(0.0, ((_e1346 - _e1348) - 0.02)));
            vec3 _e1355 = col;
            col = (_e1355 + (((world_1 * tear) * pow(hs_3, 4.0)) * 0.3));
            vec3 _e1363 = col;
            float _e1367 = fs.y;
            col = (_e1363 * (1.0 - (((0.85 * (1.0 - smoothstep(0.0, (0.6 * llen), _e1367))) * strand_x) * lmid)));
        } else {
            vec3 _e1380 = n_6;
            float cosv_1 = clamp(dot(-(d_29), _e1380), 0.0, 1.0);
            float fr_2 = (0.025 + (0.975 * pow((1.0 - cosv_1), 5.0)));
            vec3 _e1391 = n_6;
            vec3 dr_1 = refract(d_29, _e1391, 0.748503);
            vec3 _e1395 = p_28;
            vec3 _e1397 = f_9.g;
            vec3 _e1401 = f_9.g;
            float ti = ((EY_IZ - dot(_e1395, _e1397)) / min(dot(dr_1, _e1401), -0.001));
            vec3 _e1406 = p_28;
            vec3 _e1410 = f_9.g;
            vec3 v_9 = ((_e1406 + (dr_1 * ti)) - (_e1410 * EY_IZ));
            float ri0_ = length(v_9);
            float ph = ((atan(dot(v_9, gu), dot(v_9, gr)) / TAU) + 0.5);
            float _e1425 = sb_w(0u);
            int np = int(_e1425);
            bool loop_init_16 = true;
            while(true) {
                if (!loop_init_16) {
                    int _e1458 = i_28;
                    i_28 = (_e1458 + 1);
                }
                loop_init_16 = false;
                int _e1429 = i_28;
                if ((_e1429 < SB_NS)) {
                } else {
                    break;
                }
                {
                    int _e1432 = i_28;
                    if ((_e1432 >= np)) {
                        break;
                    }
                    int _e1435 = i_28;
                    float _e1442 = sb_w(((SB_SH + (uint(_e1435) * SB_SW)) + 12u));
                    float ai = ((t_18 - _e1442) + SB_SAG);
                    float _e1446 = tight;
                    tight = (_e1446 + (smoothstep(0.0, 0.35, ai) * exp((-(max(ai, 0.0)) / 2.6))));
                }
            }
            float snap = (smoothstep(19.57, 19.65, t_18) * exp((-(max(((t_18 - SB_LOCK) - 0.5), 0.0)) / 2.8)));
            float _e1482 = tight;
            float pr0_ = max(((((0.27 + (0.012 * sin((t_18 * 0.31)))) - (0.05 * min(_e1482, 1.0))) - (0.16 * snap)) + (0.04 * smoothstep(25.75, 32.75, t_18))), 0.035);
            float pr = mix(mix(pr0_, 0.035, smoothstep(34.399998, 35.05, t_18)), 0.15, _e523);
            float iaa = (aa * 1.6);
            float lr = log(max(ri0_, 0.001));
            float _e1520 = ey_pn(vec2(((ph * 100.0) + (t_18 * 0.015)), (lr * 2.4)), 100.0);
            float _e1532 = ey_pn(vec2(((ph * 270.0) - (t_18 * 0.02)), ((lr * 5.0) + 3.0)), 270.0);
            float f2_1 = (_e1532 * clamp((2.0 - (iaa * 280.0)), 0.0, 1.0));
            float _e1545 = ey_pn(vec2((ph * 636.0), (lr * 9.0)), 636.0);
            float f3_ = (_e1545 * clamp((2.0 - (iaa * 650.0)), 0.0, 1.0));
            float fib = clamp((((0.32 + (0.7 * _e1520)) + (0.45 * f2_1)) + (0.25 * f3_)), 0.0, 1.0);
            float r_20 = (ri0_ / EY_IR);
            float ri = clamp(((ri0_ - pr) / (EY_IR - pr)), 0.0, 1.0);
            vec3 pale = vec3(0.2, 0.34, 0.62);
            float collar = exp(((-((ri - 0.3)) * (ri - 0.3)) / 0.004));
            float strand = smoothstep(0.2, 0.85, fib);
            glow = ((vec3(0.004, 0.008, 0.024) * (0.5 + (1.5 * fib))) + (pale * ((((strand * strand) * ((0.55 * (1.0 - ri)) + 0.1)) + ((collar * 0.18) * strand)) + (0.22 * exp((-(ri) / 0.06))))));
            vec3 _e1617 = glow;
            glow = (_e1617 * (1.0 - (0.92 * smoothstep(0.76, 0.97, r_20))));
            float cq = ((ri0_ - (pr * 1.04)) / max((pr * 0.05), iaa));
            vec3 _e1633 = glow;
            glow = (_e1633 + ((vec3(0.6, 0.75, 1.0) * exp(((-(cq) * cq) * 0.3))) * 0.1));
            float _e1656 = ey_pn(vec2((ph * 34.0), (((lr * 3.5) + 7.0) + _e291)), 34.0);
            float crypt = ((smoothstep(0.1, 0.28, _e1656) * smoothstep(0.25, 0.4, ri)) * (1.0 - smoothstep(0.75, 0.9, ri)));
            vec3 _e1670 = glow;
            glow = (_e1670 * (1.0 - (0.75 * crypt)));
            vec3 _e1677 = f_9.x;
            vec3 _e1680 = f_9.y;
            vec3 _e1683 = f_9.z;
            vec3 ll = vec3(dot(ld, _e1677), dot(ld, _e1680), dot(ld, _e1683));
            vec2 lt = vec2(dot(ll, gr), dot(ll, gu));
            vec2 vd = (vec2(dot(v_9, gr), dot(v_9, gu)) / vec2(max(ri0_, 0.0001)));
            float caus = ((pow(clamp(-(dot(vd, normalize((lt + vec2(1e-5, 0.0))))), 0.0, 1.0), 3.0) * smoothstep(0.45, 0.95, r_20)) * clamp((length(lt) * 1.6), 0.0, 1.0));
            vec3 ialb = ((vec3(0.12, 0.19, 0.3) * (0.35 + (1.1 * strand))) * (1.0 - (0.85 * smoothstep(0.78, 0.98, r_20))));
            vec3 _e1732 = glow;
            vec3 _e1742 = f_9.g;
            iris = ((_e1732 * 0.55) + ((((ialb * (1.0 - (0.6 * crypt))) * lc) * clamp(((dot(ll, _e1742) * 0.5) + 0.5), 0.0, 1.0)) * (1.0 + (2.0 * caus))));
            if ((_e523 > 0.0)) {
                float blaze = (((1.0 - smoothstep(0.46639997, 0.54059994, ri0_)) * (0.35 + (1.8 * strand))) * (0.5 + (2.2 * exp((-(ri) / 0.25)))));
                float ring_2 = exp(((-((ri0_ - pr)) * (ri0_ - pr)) / max(((pr * pr) * 0.02), 1e-5)));
                vec3 _e1789 = iris;
                iris = (_e1789 + ((((vec3(0.45, 0.66, 1.0) * blaze) * 1.5) + ((vec3(0.9, 0.95, 1.0) * ring_2) * 2.5)) * _e523));
            }
            vec3 _e1811 = iris;
            inner = mix(vec3(0.001, 0.0015, 0.003), _e1811, smoothstep((pr - iaa), (pr + iaa), ri0_));
            vec3 _e1817 = inner;
            inner = mix(_e1817, vec3(0.006, 0.007, 0.01), smoothstep((EY_IR - iaa), (EY_IR + iaa), ri0_));
            vec3 _e1828 = p_28;
            vec3 _e1830 = f_9.g;
            float lzr = dot(_e1828, _e1830);
            vec3 _e1832 = inner;
            inner = (_e1832 * (1.0 - (0.5 * (1.0 - smoothstep(EY_LZ, 0.911, lzr)))));
            vec3 _e1843 = inner;
            vec3 _e1850 = ey_env(pw_1, rw, t_18, (world_1 * 0.35));
            col = (((_e1843 * (1.0 - fr_2)) * lid_ao) + (((_e1850 * fr_2) + (world_1 * ((pow(hs_3, 280.0) * 2.6) + (pow(hs_3, 50.0) * 0.06)))) * mix(0.3, 1.0, lid_ao)));
            vec3 _e1868 = col;
            col = (_e1868 + ((((vec3(0.3, 0.45, 0.8) * _e523) * 0.12) * smoothstep((pr * 0.9), (pr * 1.3), ri0_)) * (1.0 - smoothstep(EY_IR, 0.60949993, ri0_))));
            vec3 _e1889 = col;
            float _e1893 = fs.y;
            col = (_e1889 * (1.0 - (((0.85 * (1.0 - smoothstep(0.0, (0.6 * llen), _e1893))) * strand_x) * lmid)));
        }
    }
    if ((_e523 > 0.0)) {
        vec3 _e1908 = f_9.g;
        vec3 _e1911 = p_28;
        vec3 dl = ((_e1908 * 1.125) - _e1911);
        vec3 _e1927 = n_6;
        vec3 glint_3 = ((((_e523 * vec3(0.45, 0.66, 1.0)) * 2.5) / vec3((1.0 + (dot(dl, dl) * 4.0)))) * clamp(((dot(_e1927, normalize((dl + vec3(0.0, 0.0, 0.0001)))) * 0.7) + 0.3), 0.0, 1.0));
        vec3 _e1941 = col;
        vec3 _e1942 = alb;
        bool _e1947 = corn;
        col = (_e1941 + ((max(_e1942, vec3(0.15)) * glint_3) * (_e1947 ? 0.0 : 1.0)));
        vec3 _e1954 = f_9.e;
        vec3 _e1956 = f_9.x;
        float _e1959 = f_9.g.x;
        vec3 _e1962 = f_9.y;
        float _e1965 = f_9.g.y;
        vec3 _e1969 = f_9.z;
        float _e1972 = f_9.g.z;
        vec3 ap_1 = normalize(((_e1954 + (((((_e1956 * _e1959) + (_e1962 * _e1965)) + (_e1969 * _e1972)) * 1.125) * SB_EYE_R)) - ro_3));
        vec3 _e1988 = f_9.e;
        float ga = ((acos(clamp(dot(rd_9, ap_1), -1.0, 1.0)) * length((_e1988 - ro_3))) / SB_EYE_R);
        vec3 _e1994 = col;
        col = (_e1994 + (((vec3(0.5, 0.7, 1.1) * _e523) * _e523) * ((1.1 * exp(((-(ga) * ga) / 0.09))) + (0.55 * exp((-(ga) / 0.6))))));
    }
    vec3 _e2017 = col;
    float _e2018 = cover;
    return vec4(_e2017, _e2018);
}

vec3 sb_void(vec3 ro_4, vec3 rd_10, float t_19, float px_3, bool eye, float nk_1) {
    vec4 ec = vec4(0.0);
    bool local_71 = false;
    bool local_72 = false;
    vec3 c_16 = vec3(0.0);
    int l_3 = 0;
    float seen = (smoothstep(SB_ARRIVE, 12.4, t_19) * (1.0 - smoothstep(37.75, 38.75, t_19)));
    if (eye) {
        local_71 = (seen > 0.0);
    } else {
        local_71 = false;
    }
    bool _e23 = local_71;
    if (_e23) {
        vec4 _e24 = sb_eye(ro_4, rd_10, t_19, px_3, nk_1);
        ec = _e24;
        float _e27 = ec.w;
        ec.w = (_e27 * seen);
        float _e29 = hd_flare(t_19);
        if ((_e29 > 0.0)) {
            local_72 = (rd_10.y > 0.0);
        } else {
            local_72 = false;
        }
        bool _e38 = local_72;
        if (_e38) {
            float dq = length((ro_4.xz + (rd_10.xz * ((SB_H - ro_4.y) / rd_10.y))));
            vec4 _e49 = ec;
            float _e63 = ec.w;
            ec = vec4((_e49.xyz - ((vec3(0.12, 0.17, 0.36) * _e29) * exp((-(dq) / 260.0)))), _e63);
        }
        float _e66 = ec.w;
        if ((_e66 > 0.999)) {
            vec4 _e69 = ec;
            return _e69.xyz;
        }
    }
    float _e71 = seed_v();
    float _e81 = gfbm3_(((rd_10 * 3.1) + vec3((_e71 * 0.17), 0.0, 0.0)), 2);
    c_16 = ((vec3(0.004, 0.003, 0.009) + (vec3(0.01, 0.006, 0.022) * clamp(((_e81 * 1.4) + 0.4), 0.0, 1.0))) + (vec3(0.0, 0.01, 0.012) * clamp((-(_e81) * 1.6), 0.0, 1.0)));
    bool loop_init_17 = true;
    while(true) {
        if (!loop_init_17) {
            int _e187 = l_3;
            l_3 = (_e187 + 1);
        }
        loop_init_17 = false;
        int _e110 = l_3;
        if ((_e110 < 2)) {
        } else {
            break;
        }
        {
            int _e113 = l_3;
            float sc_2 = ((_e113 == 1) ? 120.0 : 260.0);
            vec3 g_6 = (rd_10 * sc_2);
            vec3 gi_1 = floor(g_6);
            int _e121 = l_3;
            float _e128 = fh31_((gi_1 + vec3(_e71, (float(_e121) * 17.0), 3.0)));
            int _e129 = l_3;
            if ((_e128 > (0.985 - (0.01 * float(_e129))))) {
                float _e139 = fh31_((gi_1 + vec3(1.3)));
                float _e143 = fh31_((gi_1 + vec3(2.7)));
                float _e147 = fh31_((gi_1 + vec3(5.1)));
                vec3 o_7 = vec3(_e139, _e143, _e147);
                float d_30 = (length((((g_6 - gi_1) - vec3(0.2)) - (0.6 * o_7))) / sc_2);
                float rad = max((px_3 * 0.7), 0.0004);
                float hb = (max((_e128 - 0.97), 0.0) / 0.03);
                float b_33 = (exp(((-(d_30) * d_30) / (rad * rad))) * (0.4 + (((2.5 * hb) * hb) * hb)));
                vec3 _e180 = c_16;
                c_16 = (_e180 + (vec3(0.85, 0.9, 1.0) * b_33));
            }
        }
    }
    vec3 _e190 = c_16;
    vec4 _e191 = ec;
    float _e194 = ec.w;
    return mix(_e190, _e191.xyz, _e194);
}

SbImpact sb_impact(int i_29, int n_7) {
    if ((i_29 == SB_NS)) {
        float _e5 = sb_w(24582u);
        float _e10 = sb_w(HD);
        float _e12 = sb_w(24581u);
        float _e14 = sb_w(24577u);
        return SbImpact((_e5 > 1.0), HD_PRESS, vec3(_e10, _e12, _e14), 190.0, true);
    }
    if ((i_29 >= n_7)) {
        return SbImpact(false, 0.0, vec3(0.0), 0.0, false);
    }
    uint b_34 = (SB_SH + (uint(i_29) * SB_SW));
    float _e35 = sb_w((b_34 + 13u));
    float _e38 = sb_w((b_34 + 25u));
    float _e41 = sb_w((b_34 + 26u));
    float _e44 = sb_w((b_34 + 27u));
    float _e48 = sb_w((b_34 + 28u));
    return SbImpact(true, _e35, vec3(_e38, _e41, _e44), _e48, false);
}

SbDustK sb_dust_k(float size, float a_17) {
    float e1_1 = (1.0 - exp((-(a_17) / 1.5)));
    float rf = ((0.4 * size) + (((0.35 * size) + 58.0) * e1_1));
    float w_12 = (10.0 + (14.0 * (1.0 - exp((-(a_17) / 2.0)))));
    float hw_1 = ((16.0 + (16.0 * (1.0 - exp((-(a_17) / 2.5))))) * exp((-(a_17) / 12.0)));
    float hp = (((42.0 + (0.6 * size)) * (1.0 - exp((-(a_17) / 0.8)))) + (4.0 * a_17));
    float rp = (((0.42 * size) + 18.0) + (5.0 * a_17));
    float fill = ((5.0 + (5.0 * (1.0 - exp((-(a_17) / 3.0))))) * exp((-(a_17) / 7.0)));
    float fade_2 = ((smoothstep(0.0, 0.12, a_17) * (1.0 - smoothstep(3.5, 12.0, a_17))) * (1.0 - (0.55 * smoothstep(1.5, 6.0, a_17))));
    return SbDustK(rf, w_12, hw_1, hp, rp, fill, fade_2);
}

float sb_dust_at(vec3 p_29, vec3 foot, SbDustK k_25, float a_18, int i_30, int oct) {
    vec3 d_31 = (p_29 - foot);
    if ((d_31.y < -4.0)) {
        return 0.0;
    }
    vec3 o_8 = vec3((float(i_30) * 17.3), 0.0, (float(i_30) * 5.1));
    float ang_8 = atan(d_31.z, d_31.x);
    float _e34 = gnoise2_(vec2(((ang_8 * 2.2) + (float(i_30) * 3.1)), ((ang_8 * 0.9) + (a_18 * 0.05))));
    float r_21 = (length(d_31.xz) / (1.0 + (0.2 * _e34)));
    if ((r_21 > (k_25.rf + (2.5 * k_25.w)))) {
        return 0.0;
    }
    float _e63 = gfbm3_((vec3((d_31.x * 0.028), ((d_31.y * 0.04) - (a_18 * 0.14)), (d_31.z * 0.028)) + o_8), oct);
    float _e77 = gnoise3_((vec3((d_31.x * 0.055), (d_31.y * 0.05), (d_31.z * 0.055)) + (o_8 * 0.7)));
    float clump = ((oct > 1) ? _e77 : 0.0);
    float wq = ((r_21 - k_25.rf) / k_25.w);
    float wall_1 = ((k_25.hw * exp((-(wq) * wq))) * (0.65 + (0.7 * clamp((clump + 0.4), 0.0, 1.0))));
    float pu = (r_21 / k_25.rp);
    float plume = ((k_25.hp * sqrt(max((1.0 - (pu * pu)), 0.0))) * (0.8 + (0.4 * clump)));
    float fill_1 = ((k_25.fill * smoothstep((k_25.rf + k_25.w), (k_25.rf - (2.0 * k_25.w)), r_21)) * (0.5 + (0.8 * clamp((clump + 0.5), 0.0, 1.0))));
    float h_12 = (max(max(wall_1, plume), fill_1) * (0.62 + (0.85 * _e63)));
    float thin = ((fill_1 > max(wall_1, plume)) ? 0.35 : 1.0);
    float den_2 = ((clamp(((h_12 - d_31.y) / 4.0), 0.0, 1.0) * (0.7 + (0.6 * _e63))) * thin);
    return ((den_2 * 0.1) * k_25.fade);
}

vec4 sb_dust(vec3 ro_5, vec3 rd_11, float far_2, float t_20, vec2 px_4, vec3 sunc, vec3 amb, vec3 L_1) {
    vec3 acc_1 = vec3(0.0);
    float tr_1 = 1.0;
    int left = 88;
    int i_31 = 0;
    bool local_73 = false;
    bool local_74 = false;
    bool local_75 = false;
    float dt = 0.0;
    float s_5 = 0.0;
    int m_5 = 0;
    bool local_76 = false;
    float _e14 = sb_w(0u);
    int n_18 = int(_e14);
    float _e16 = ign(px_4);
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            int _e260 = i_31;
            i_31 = (_e260 + 1);
        }
        loop_init_18 = false;
        int _e21 = i_31;
        if ((_e21 <= SB_NS)) {
        } else {
            break;
        }
        {
            int _e24 = left;
            if (!((_e24 <= 0))) {
                float _e30 = tr_1;
                local_73 = (_e30 < 0.02);
            } else {
                local_73 = true;
            }
            bool _e34 = local_73;
            if (_e34) {
                break;
            }
            int _e35 = i_31;
            SbImpact _e36 = sb_impact(_e35, n_18);
            float a_39 = (t_20 - _e36.hit);
            if (!(!(_e36.ok))) {
                local_74 = (a_39 < 0.0);
            } else {
                local_74 = true;
            }
            bool _e47 = local_74;
            if (!(_e47)) {
                local_75 = (a_39 > 12.0);
            } else {
                local_75 = true;
            }
            bool _e54 = local_75;
            if (_e54) {
                continue;
            }
            if (_e36.hand) {
                continue;
            }
            vec3 foot_2 = _e36.foot;
            SbDustK _e58 = sb_dust_k(_e36.size, a_39);
            float R_2 = (_e58.rf + (3.0 * _e58.w));
            float top_1 = ((max(max(_e58.hw, _e58.hp), _e58.fill) * 1.6) + 4.0);
            vec3 lo_6 = (foot_2 + vec3(-(R_2), -4.0, -(R_2)));
            vec3 hi_5 = (foot_2 + vec3(R_2, top_1, R_2));
            vec3 inv_2 = (vec3(1.0) / mix(rd_11, vec3(1e-6), lessThan(abs(rd_11), vec3(1e-6))));
            vec3 ta_4 = ((lo_6 - ro_5) * inv_2);
            vec3 tb_2 = ((hi_5 - ro_5) * inv_2);
            float t0_6 = max(max(max(min(ta_4.x, tb_2.x), min(ta_4.y, tb_2.y)), min(ta_4.z, tb_2.z)), 0.0);
            float t1_3 = min(min(min(max(ta_4.x, tb_2.x), max(ta_4.y, tb_2.y)), max(ta_4.z, tb_2.z)), far_2);
            if ((t1_3 <= t0_6)) {
                continue;
            }
            float dt0_ = (clamp(((t1_3 - t0_6) / 34.0), 1.8, 8.0) * (1.0 + (0.8 * (1.0 - clamp((_e58.fade * 1.5), 0.0, 1.0)))));
            dt = dt0_;
            float _e138 = dt;
            s_5 = (t0_6 + (_e138 * _e16));
            m_5 = 0;
            bool loop_init_19 = true;
            while(true) {
                if (!loop_init_19) {
                    int _e257 = m_5;
                    m_5 = (_e257 + 1);
                }
                loop_init_19 = false;
                int _e144 = m_5;
                if ((_e144 < 64)) {
                } else {
                    break;
                }
                {
                    float _e147 = s_5;
                    if (!((_e147 > t1_3))) {
                        int _e152 = left;
                        local_76 = (_e152 <= 0);
                    } else {
                        local_76 = true;
                    }
                    bool _e156 = local_76;
                    if (_e156) {
                        break;
                    }
                    int _e157 = left;
                    left = (_e157 - 1);
                    float _e160 = s_5;
                    vec3 p_51 = (ro_5 + (rd_11 * _e160));
                    int _e163 = i_31;
                    float _e164 = s_5;
                    float _e170 = sb_dust_at(p_51, foot_2, _e58, a_39, _e163, ((_e164 > 240.0) ? 2 : 3));
                    float _e171 = dt;
                    dt = ((_e170 > 0.002) ? dt0_ : min((_e171 * 1.5), (dt0_ * 2.5)));
                    if ((_e170 > 0.002)) {
                        int _e185 = i_31;
                        float _e187 = sb_dust_at((p_51 + (L_1 * 11.0)), foot_2, _e58, a_39, _e185, 1);
                        float sh_1 = exp((-(_e187) * 22.0));
                        float hy = clamp(((p_51.y - foot_2.y) / max((top_1 * 0.6), 1.0)), 0.0, 1.0);
                        float ice = (exp((-(a_39) / 1.5)) * (_e36.hand ? 0.0 : 0.25));
                        vec3 base_4 = mix(mix(vec3(0.19, 0.16, 0.13), vec3(0.36, 0.32, 0.28), hy), vec3(0.6, 0.68, 0.78), ice);
                        vec3 lit_2 = (base_4 * (((sunc * (0.1 + (0.9 * sh_1))) * 0.8) + (amb * (0.3 + (0.45 * hy)))));
                        float _e239 = dt;
                        float ab_4 = exp((-(_e170) * _e239));
                        vec3 _e242 = acc_1;
                        float _e243 = tr_1;
                        acc_1 = (_e242 + ((_e243 * (1.0 - ab_4)) * lit_2));
                        float _e249 = tr_1;
                        tr_1 = (_e249 * ab_4);
                        float _e251 = tr_1;
                        if ((_e251 < 0.02)) {
                            break;
                        }
                    }
                    float _e254 = s_5;
                    float _e255 = dt;
                    s_5 = (_e254 + _e255);
                }
            }
        }
    }
    vec3 _e263 = acc_1;
    float _e264 = tr_1;
    return vec4(_e263, _e264);
}

vec3 sb_spray_light(vec3 ro_6, vec3 rd_12, float far_3, float t_21, float px_a, vec3 sunc_1, vec3 amb_1) {
    vec3 acc_2 = vec3(0.0);
    int i_32 = 0;
    bool local_77 = false;
    int m_6 = 0;
    bool local_78 = false;
    float _e11 = sb_w(0u);
    int n_19 = int(_e11);
    bool loop_init_20 = true;
    while(true) {
        if (!loop_init_20) {
            int _e212 = i_32;
            i_32 = (_e212 + 1);
        }
        loop_init_20 = false;
        int _e15 = i_32;
        if ((_e15 < SB_NS)) {
        } else {
            break;
        }
        {
            int _e18 = i_32;
            if ((_e18 >= n_19)) {
                break;
            }
            int _e21 = i_32;
            uint b_35 = (SB_SH + (uint(_e21) * SB_SW));
            float _e28 = sb_w((b_35 + 13u));
            float a_40 = (t_21 - _e28);
            if (!((a_40 < 0.0))) {
                local_77 = (a_40 > 5.0);
            } else {
                local_77 = true;
            }
            bool _e38 = local_77;
            if (_e38) {
                continue;
            }
            float _e41 = sb_w((b_35 + 25u));
            float _e44 = sb_w((b_35 + 26u));
            float _e47 = sb_w((b_35 + 27u));
            vec3 foot_3 = vec3(_e41, _e44, _e47);
            float _e51 = sb_w((b_35 + 28u));
            float R_3 = (8.0 + (((0.5 * _e51) + 50.0) * (1.0 - exp((-(a_40) / 0.5)))));
            vec3 c_44 = (foot_3 + vec3(0.0, ((0.25 * R_3) - ((9.0 * a_40) * a_40)), 0.0));
            float k_50 = (exp((-(a_40) / 1.4)) * smoothstep(0.0, 0.05, a_40));
            vec3 oc = (ro_6 - c_44);
            float bq_1 = dot(oc, rd_12);
            float cq_1 = (dot(oc, oc) - (R_3 * R_3));
            float disc_1 = ((bq_1 * bq_1) - cq_1);
            if ((disc_1 <= 0.0)) {
                continue;
            }
            float sq = sqrt(disc_1);
            float t0_7 = max((-(bq_1) - sq), 0.0);
            float t1_4 = min((-(bq_1) + sq), far_3);
            if ((t1_4 <= t0_7)) {
                continue;
            }
            float dt_4 = ((t1_4 - t0_7) / float(14));
            m_6 = 0;
            bool loop_init_21 = true;
            while(true) {
                if (!loop_init_21) {
                    int _e209 = m_6;
                    m_6 = (_e209 + 1);
                }
                loop_init_21 = false;
                int _e107 = m_6;
                if ((_e107 < 14)) {
                } else {
                    break;
                }
                {
                    int _e109 = m_6;
                    vec3 pp_1 = (ro_6 + (rd_12 * (t0_7 + (dt_4 * (float(_e109) + 0.5)))));
                    vec3 u_29 = ((pp_1 - c_44) / vec3(R_3));
                    vec3 cell_8 = floor((u_29 * 9.0));
                    int _e123 = i_32;
                    float _e127 = seed_v();
                    float _e131 = fh31_((cell_8 + vec3((float(_e123) * 7.0), 11.0, _e127)));
                    if ((_e131 > 0.9)) {
                        local_78 = (pp_1.y > (foot_3.y - 1.0));
                    } else {
                        local_78 = false;
                    }
                    bool _e142 = local_78;
                    if (_e142) {
                        float _e146 = fh31_((cell_8 + vec3(1.7)));
                        float _e150 = fh31_((cell_8 + vec3(3.1)));
                        float _e154 = fh31_((cell_8 + vec3(4.9)));
                        vec3 o_9 = vec3(_e146, _e150, _e154);
                        vec3 sp_1 = (c_44 + (((cell_8 + o_9) / vec3(9.0)) * R_3));
                        vec3 w_13 = (sp_1 - ro_6);
                        float along_4 = dot(w_13, rd_12);
                        float dperp = length((w_13 - (rd_12 * along_4)));
                        float ps_2 = max(((along_4 * px_a) * 0.9), 0.12);
                        float _e182 = fh31_((cell_8 + vec3(floor(((t_21 * 11.0) + (_e131 * 30.0))), 2.0, 9.0)));
                        vec3 _e183 = acc_2;
                        acc_2 = (_e183 + ((((vec3(0.85, 0.93, 1.0) * exp(((-(dperp) * dperp) / (ps_2 * ps_2)))) * (0.4 + (((3.0 * _e182) * _e182) * _e182))) * k_50) * ((sunc_1 * 0.6) + (amb_1 * 0.6))));
                    }
                }
            }
        }
    }
    vec3 _e215 = acc_2;
    return _e215;
}

float sb_shift(float t_22) {
    float u_30 = ((t_22 - SB_SPREAD) + 0.07);
    if ((u_30 <= 0.0)) {
        return 0.0;
    }
    return (1.0 - (exp((-(u_30) * 9.0)) * cos((u_30 * 24.0))));
}

vec2 sb_open(ivec2 cell_2, float t_23) {
    bool local_79 = false;
    if ((cell_2.y < 0)) {
        return vec2(0.0);
    }
    uint _e16 = sb_u(((SB_CELL + (uint(cell_2.x) * SB_CPS)) + uint(cell_2.y)));
    if (!((_e16 == 63u))) {
        local_79 = (_e16 == 62u);
    } else {
        local_79 = true;
    }
    bool _e25 = local_79;
    if (_e25) {
        float tc_4 = ((_e16 == 63u) ? SB_CRACK : 37.82);
        float o_10 = smoothstep((tc_4 - 0.03), (tc_4 + 0.12), t_23);
        return vec2(o_10, (smoothstep((tc_4 - 0.5), tc_4, t_23) * (1.0 - o_10)));
    }
    if ((_e16 >= 64u)) {
        uint fb = (SB_FR + ((_e16 - 64u) * SB_FW));
        float _e53 = sb_w((fb + 11u));
        float _e57 = sb_w((fb + 15u));
        float tf_2 = ((_e57 > 0.5) ? SB_CRACK : _e53);
        float o_11 = smoothstep((tf_2 - 0.03), (tf_2 + 0.12), t_23);
        return vec2(o_11, (smoothstep((tf_2 - 0.6), tf_2, t_23) * (1.0 - o_11)));
    }
    if ((_e16 >= 1u)) {
        float _e83 = sb_w(((SB_SH + ((_e16 - 1u) * SB_SW)) + 12u));
        float o_12 = smoothstep((_e83 - SB_SAG), ((_e83 - SB_SAG) + 0.15), t_23);
        return vec2(o_12, (smoothstep(((_e83 - SB_SAG) - 1.4), (_e83 - SB_SAG), t_23) * (1.0 - o_12)));
    }
    return vec2(0.0);
}

float sb_frag_a(int f_10, float t_24) {
    float _e9 = sb_w(((SB_FR + (uint(f_10) * SB_FW)) + 11u));
    return (t_24 - _e9);
}

float hd_py(float t_25) {
    float x_16 = clamp(((t_25 - 6.3) * 30.0), 0.0, 198.0);
    uint i_72 = uint(floor(x_16));
    uint b_36 = min((i_72 + 1u), 198u);
    float _e20 = sb_w(((HD_HP + (i_72 * HD_HP_W)) + 1u));
    float _e27 = sb_w(((HD_HP + (i_72 * HD_HP_W)) + 10u));
    float ya_1 = (_e20 + ((_e27 * 24.0) * HD_SC));
    float _e39 = sb_w(((HD_HP + (b_36 * HD_HP_W)) + 1u));
    float _e46 = sb_w(((HD_HP + (b_36 * HD_HP_W)) + 10u));
    float yb = (_e39 + ((_e46 * 24.0) * HD_SC));
    return mix(ya_1, yb, (x_16 - floor(x_16)));
}

vec3 hd_drag(float t_26, vec3 c0_) {
    float _e2 = hd_py(t_26);
    float _e4 = hd_py(9.1);
    float up_6 = (_e2 - _e4);
    float pull = (0.4 * clamp((up_6 / 120.0), 0.0, 1.0));
    float y_3 = (min((c0_.y + (up_6 * 0.92)), 546.0) - c0_.y);
    return vec3((-(c0_.x) * pull), y_3, (-(c0_.z) * pull));
}

SbPose sb_frag_pose(int f_11, float a_19) {
    vec3 c0_1 = vec3(0.0);
    bool local_80 = false;
    uint b_37 = (SB_FR + (uint(f_11) * SB_FW));
    float _e9 = sb_w((b_37 + 9u));
    float _e13 = sb_w((b_37 + 10u));
    c0_1 = vec3(_e9, 562.0, _e13);
    float _e18 = sb_w((b_37 + 11u));
    float _e21 = sb_w((b_37 + 15u));
    bool dragged = (_e21 > 0.5);
    if ((_e18 < 25.0)) {
        local_80 = !(dragged);
    } else {
        local_80 = false;
    }
    bool punch = local_80;
    vec3 _e31 = c0_1;
    vec2 out_4 = normalize((_e31.xz + vec2(0.001, 0.0)));
    vec3 _e38 = c0_1;
    float rc_1 = length(_e38.xz);
    float _e43 = sb_w((b_37 + 12u));
    float _e47 = sb_w((b_37 + 12u));
    vec3 ax_3 = vec3(cos(_e43), 0.0, sin(_e47));
    if (dragged) {
        vec3 _e53 = c0_1;
        vec3 _e54 = hd_drag(min((_e18 + a_19), _e18), _e53);
        vec3 _e55 = c0_1;
        c0_1 = (_e55 + _e54);
        if ((a_19 < 0.0)) {
            float sway = ((0.25 * sin((((_e18 + a_19) * 2.3) + float(f_11)))) * clamp((((_e18 + a_19) - SB_CRACK) / 0.6), 0.0, 1.0));
            vec4 _e74 = sb_axis_q(ax_3, sway);
            vec3 _e75 = c0_1;
            return SbPose(_e74, _e75, 1, 1.0);
        }
    }
    float v0_1 = (punch ? ((70.0 * exp((-(rc_1) / 50.0))) + 16.0) : 2.0);
    float vo_1 = (punch ? ((26.0 * exp((-(rc_1) / 60.0))) + 8.0) : 7.0);
    vec3 _e99 = c0_1;
    vec3 c_45 = (_e99 + vec3(((out_4.x * vo_1) * a_19), -((((24.0 * a_19) * a_19) + (v0_1 * a_19))), ((out_4.y * vo_1) * a_19)));
    float _e116 = sb_w((b_37 + 13u));
    vec4 _e129 = sb_axis_q(ax_3, ((_e116 * (((0.5 * a_19) * a_19) + (0.3 * a_19))) + (punch ? (2.2 * a_19) : 0.0)));
    float _e132 = sb_w((b_37 + 14u));
    return SbPose(_e129, c_45, 1, (1.0 - smoothstep(_e132, (_e132 + 0.3), a_19)));
}

vec4 sb_glitter(int f_12, float bb) {
    uint b_38 = (SB_FR + (uint(f_12) * SB_FW));
    float _e9 = sb_w((b_38 + 14u));
    SbPose _e10 = sb_frag_pose(f_12, _e9);
    float v0_2 = (SB_FG * _e9);
    float drop = ((34.0 * bb) + (((v0_2 - 34.0) * 1.1) * (1.0 - exp((-(bb) / 1.1)))));
    float r_22 = ((6.0 + (26.0 * (1.0 - exp((-(bb) / 0.7))))) + (4.0 * bb));
    return vec4((_e10.c - vec3(0.0, drop, 0.0)), r_22);
}

vec3 sb_glitter_light(vec3 ro_7, vec3 rd_13, float far_4, float t_27, float px_a_1, vec3 sunc_2, vec3 amb_2) {
    vec3 acc_3 = vec3(0.0);
    int f_13 = 0;
    bool local_81 = false;
    int m_7 = 0;
    float _e11 = sb_w(1u);
    int nf = int(_e11);
    bool loop_init_22 = true;
    while(true) {
        if (!loop_init_22) {
            int _e221 = f_13;
            f_13 = (_e221 + 1);
        }
        loop_init_22 = false;
        int _e15 = f_13;
        if ((_e15 < SB_NF)) {
        } else {
            break;
        }
        {
            int _e18 = f_13;
            if ((_e18 >= nf)) {
                break;
            }
            int _e21 = f_13;
            uint b_39 = (SB_FR + (uint(_e21) * SB_FW));
            int _e26 = f_13;
            float _e27 = sb_frag_a(_e26, t_27);
            float _e30 = sb_w((b_39 + 14u));
            float bb_1 = (_e27 - _e30);
            if (!((bb_1 < 0.0))) {
                local_81 = (bb_1 > 11.0);
            } else {
                local_81 = true;
            }
            bool _e40 = local_81;
            if (_e40) {
                continue;
            }
            int _e41 = f_13;
            vec4 _e42 = sb_glitter(_e41, bb_1);
            float k_51 = (((1.0 - smoothstep(4.0, 11.0, bb_1)) * smoothstep(0.0, 0.08, bb_1)) * (0.6 + (0.8 * exp((-(bb_1) / 0.6)))));
            vec3 oc_1 = (ro_7 - _e42.xyz);
            float bq_2 = dot(oc_1, rd_13);
            float cq_2 = (dot(oc_1, oc_1) - (_e42.w * _e42.w));
            float disc_2 = ((bq_2 * bq_2) - cq_2);
            if ((disc_2 <= 0.0)) {
                continue;
            }
            float sq_1 = sqrt(disc_2);
            float t0_8 = max((-(bq_2) - sq_1), 0.0);
            float t1_5 = min((-(bq_2) + sq_1), far_4);
            if ((t1_5 <= t0_8)) {
                continue;
            }
            float dt_5 = ((t1_5 - t0_8) / float(14));
            m_7 = 0;
            bool loop_init_23 = true;
            while(true) {
                if (!loop_init_23) {
                    int _e218 = m_7;
                    m_7 = (_e218 + 1);
                }
                loop_init_23 = false;
                int _e88 = m_7;
                if ((_e88 < 14)) {
                } else {
                    break;
                }
                {
                    int _e90 = m_7;
                    vec3 pp_2 = (ro_7 + (rd_13 * (t0_8 + (dt_5 * (float(_e90) + 0.5)))));
                    vec3 cell_9 = floor(((pp_2 - _e42.xyz) / vec3(2.6)));
                    int _e104 = f_13;
                    float _e108 = seed_v();
                    float _e112 = fh31_((cell_9 + vec3((float(_e104) * 13.0), 5.0, _e108)));
                    if ((_e112 > 0.955)) {
                        float _e118 = fh31_((cell_9 + vec3(1.7)));
                        float _e122 = fh31_((cell_9 + vec3(3.1)));
                        float _e126 = fh31_((cell_9 + vec3(4.9)));
                        vec3 o_13 = vec3(_e118, _e122, _e126);
                        vec3 sp_2 = (_e42.xyz + ((cell_9 + o_13) * 2.6));
                        vec3 w0_ = (sp_2 - ro_7);
                        float s1_1 = clamp((dot(w0_, rd_13) - 0.0), 0.0, 1000000000.0);
                        vec3 st_2 = vec3(0.0, 0.7, 0.0);
                        vec3 wv_1 = ((sp_2 + (st_2 * clamp((dot(((ro_7 + (rd_13 * s1_1)) - sp_2), st_2) / dot(st_2, st_2)), -1.0, 1.0))) - ro_7);
                        float along_5 = dot(wv_1, rd_13);
                        float dperp_1 = length((wv_1 - (rd_13 * along_5)));
                        float ps_3 = max(((along_5 * px_a_1) * 0.8), 0.1);
                        float _e175 = fh31_((cell_9 + vec3(floor(((t_27 * 9.0) + (_e112 * 40.0))), 2.0, 9.0)));
                        float r2_2 = (length((sp_2 - _e42.xyz)) / _e42.w);
                        float near_k = smoothstep(12.0, 40.0, along_5);
                        vec3 _e184 = acc_3;
                        acc_3 = (_e184 + ((((((near_k * vec3(0.9, 0.95, 1.0)) * exp(((-(dperp_1) * dperp_1) / (ps_3 * ps_3)))) * (0.2 + ((((2.6 * _e175) * _e175) * _e175) * _e175))) * k_51) * max((1.0 - (r2_2 * r2_2)), 0.0)) * ((sunc_2 * 0.5) + (amb_2 * 0.4))));
                    }
                }
            }
        }
    }
    vec3 _e224 = acc_3;
    return _e224;
}

vec4 sb_shock(vec3 ro_8, vec3 rd_14, float far_5, float t_28, vec3 sunc_3, vec3 amb_3) {
    vec3 acc_4 = vec3(0.0);
    float tr_2 = 1.0;
    int i_33 = 0;
    bool local_82 = false;
    bool local_83 = false;
    int sd = 0;
    bool local_84 = false;
    float A = dot(rd_14.xz, rd_14.xz);
    if ((A < 1e-6)) {
        vec3 _e16 = acc_4;
        float _e17 = tr_2;
        return vec4(_e16, _e17);
    }
    float _e20 = sb_w(0u);
    int n_20 = int(_e20);
    bool loop_init_24 = true;
    while(true) {
        if (!loop_init_24) {
            int _e234 = i_33;
            i_33 = (_e234 + 1);
        }
        loop_init_24 = false;
        int _e24 = i_33;
        if ((_e24 < SB_NS)) {
        } else {
            break;
        }
        {
            int _e27 = i_33;
            SbImpact _e28 = sb_impact(_e27, n_20);
            float a_41 = (t_28 - _e28.hit);
            if (!(!(_e28.ok))) {
                local_82 = (a_41 < 0.0);
            } else {
                local_82 = true;
            }
            bool _e39 = local_82;
            if (!(_e39)) {
                local_83 = (a_41 > 2.4);
            } else {
                local_83 = true;
            }
            bool _e46 = local_83;
            if (_e46) {
                continue;
            }
            float rs_3 = ((0.35 * _e28.size) + (343.0 * (a_41 + (0.35 * (1.0 - exp((-(a_41) / 0.3)))))));
            float hr = (((8.0 + (0.09 * _e28.size)) * exp((-(a_41) / 1.2))) + 3.0);
            float k_52 = (smoothstep(0.0, 0.06, a_41) * exp((-(a_41) / 0.85)));
            vec2 o_14 = (ro_8.xz - _e28.foot.xz);
            float B = dot(o_14, rd_14.xz);
            float disc_3 = ((B * B) - (A * (dot(o_14, o_14) - (rs_3 * rs_3))));
            if ((disc_3 <= 0.0)) {
                continue;
            }
            float sq_2 = sqrt(disc_3);
            sd = 0;
            bool loop_init_25 = true;
            while(true) {
                if (!loop_init_25) {
                    int _e231 = sd;
                    sd = (_e231 + 1);
                }
                loop_init_25 = false;
                int _e99 = sd;
                if ((_e99 < 2)) {
                } else {
                    break;
                }
                {
                    int _e104 = sd;
                    float ts = ((-(B) + ((_e104 == 1) ? -(sq_2) : sq_2)) / A);
                    if (!((ts <= 0.0))) {
                        local_84 = (ts > far_5);
                    } else {
                        local_84 = true;
                    }
                    bool _e117 = local_84;
                    if (_e117) {
                        continue;
                    }
                    vec3 p_52 = (ro_8 + (rd_14 * ts));
                    float y_4 = (p_52.y - _e28.foot.y);
                    float ang_9 = atan((p_52.z - _e28.foot.z), (p_52.x - _e28.foot.x));
                    int _e138 = i_33;
                    float _e144 = gnoise2_(vec2(((ang_9 * rs_3) / 24.0), ((a_41 * 1.4) + (float(_e138) * 3.0))));
                    float top_2 = (hr * (0.55 + (0.9 * clamp(_e144, 0.0, 1.0))));
                    float prof = (smoothstep(-3.0, 0.5, y_4) * (1.0 - smoothstep((top_2 * 0.35), top_2, y_4)));
                    float cs_1 = abs(dot(normalize(rd_14.xz), normalize(((p_52.xz - _e28.foot.xz) + vec2(0.0001, 0.0)))));
                    float slant = (smoothstep(0.0, 0.3, cs_1) / max(cs_1, 0.4));
                    float _e188 = gnoise2_(vec2(((ang_9 * rs_3) / 8.0), ((y_4 * 0.35) - (a_41 * 3.0))));
                    float tear_1 = (0.55 + (0.7 * clamp(_e188, 0.0, 1.0)));
                    float den_3 = min(((((prof * k_52) * 0.3) * slant) * tear_1), 0.7);
                    vec3 lit_3 = (mix(vec3(0.3, 0.26, 0.22), vec3(0.62, 0.7, 0.8), (0.4 * exp((-(a_41) / 0.5)))) * ((sunc_3 * 0.6) + (amb_3 * 0.85)));
                    vec3 _e222 = acc_4;
                    float _e223 = tr_2;
                    acc_4 = (_e222 + ((_e223 * den_3) * lit_3));
                    float _e227 = tr_2;
                    tr_2 = (_e227 * (1.0 - den_3));
                }
            }
        }
    }
    vec3 _e237 = acc_4;
    float _e238 = tr_2;
    return vec4(_e237, _e238);
}

float lf_h(uint i_34) {
    float _e3 = sb_w((LF_W + i_34));
    return _e3;
}

float lf_rim(float a_20) {
    float u_31 = (fract((a_20 / TAU)) * 32.0);
    uint i_73 = uint(floor(u_31));
    float f_28 = (u_31 - floor(u_31));
    float _e14 = sb_w((LF_RIM + (i_73 % 32u)));
    float _e21 = sb_w((LF_RIM + ((i_73 + 1u) % 32u)));
    return mix(_e14, _e21, ((f_28 * f_28) * (3.0 - (2.0 * f_28))));
}

vec3 lf_pc(int i_35) {
    uint b_40 = (LF_PATH + (uint(min(max(i_35, 0), 199)) * LF_PW));
    float _e9 = sb_w(b_40);
    float _e12 = sb_w((b_40 + 1u));
    float _e15 = sb_w((b_40 + 2u));
    return vec3(_e9, _e12, _e15);
}

vec4 lf_pq(int i_36) {
    uint b_41 = ((LF_PATH + (uint(min(max(i_36, 0), 199)) * LF_PW)) + 3u);
    float _e11 = sb_w(b_41);
    float _e14 = sb_w((b_41 + 1u));
    float _e17 = sb_w((b_41 + 2u));
    float _e20 = sb_w((b_41 + 3u));
    return vec4(_e11, _e14, _e17, _e20);
}

LfPose lf_pose(float t_29) {
    vec4 q2_ = vec4(0.0);
    float x_17 = clamp((t_29 / LF_DT), 0.0, 198.999);
    int i_74 = int(floor(x_17));
    float f_29 = (x_17 - floor(x_17));
    vec3 _e12 = lf_pc((i_74 - 1));
    vec3 _e13 = lf_pc(i_74);
    vec3 _e16 = lf_pc((i_74 + 1));
    vec3 _e19 = lf_pc((i_74 + 2));
    vec3 c_46 = (0.5 * ((((2.0 * _e13) + ((_e16 - _e12) * f_29)) + ((((((2.0 * _e12) - (5.0 * _e13)) + (4.0 * _e16)) - _e19) * f_29) * f_29)) + (((((((3.0 * _e13) - _e12) - (3.0 * _e16)) + _e19) * f_29) * f_29) * f_29)));
    vec4 _e50 = lf_pq(i_74);
    vec4 _e53 = lf_pq((i_74 + 1));
    q2_ = _e53;
    vec4 _e55 = q2_;
    if ((dot(_e50, _e55) < 0.0)) {
        vec4 _e59 = q2_;
        q2_ = -(_e59);
    }
    float tr_8 = ((0.07 * smoothstep(LF_CUT, LF_TEAR, t_29)) * (1.0 - smoothstep(0.65000004, 1.0, t_29)));
    vec3 jit_1 = (vec3(sin((t_29 * 91.0)), (0.6 * sin(((t_29 * 77.0) + 1.3))), sin(((t_29 * 83.0) + 2.1))) * tr_8);
    vec4 _e90 = q2_;
    return LfPose((c_46 + jit_1), normalize((mix(_e50, _e90, f_29) + vec4(0.0, 0.0, 0.0, 1e-6))));
}

uint lf_cell(ivec3 c_17) {
    bool local_85 = false;
    bool local_86 = false;
    bool local_87 = false;
    bool local_88 = false;
    bool local_89 = false;
    if (!((c_17.x < 0))) {
        local_85 = (c_17.y < 0);
    } else {
        local_85 = true;
    }
    bool _e11 = local_85;
    if (!(_e11)) {
        local_86 = (c_17.z < 0);
    } else {
        local_86 = true;
    }
    bool _e19 = local_86;
    if (!(_e19)) {
        local_87 = (c_17.x >= LF_N);
    } else {
        local_87 = true;
    }
    bool _e27 = local_87;
    if (!(_e27)) {
        local_88 = (c_17.y >= LF_NY);
    } else {
        local_88 = true;
    }
    bool _e35 = local_88;
    if (!(_e35)) {
        local_89 = (c_17.z >= LF_N);
    } else {
        local_89 = true;
    }
    bool _e43 = local_89;
    if (_e43) {
        return 0u;
    }
    uint idx = uint(((((c_17.y * LF_N) + c_17.z) * LF_N) + c_17.x));
    uint _e59 = sb_u((LF_GRID + (idx >> 2u)));
    return ((_e59 >> ((idx & 3u) * 8u)) & 255u);
}

vec3 lf_565_(uint c_18) {
    vec3 _e21 = srgb_to_linear(vec3((float(((c_18 >> 11u) & 31u)) / 31.0), (float(((c_18 >> 5u) & 63u)) / 63.0), (float((c_18 & 31u)) / 31.0)));
    return _e21;
}

vec3 lf_tint(uint c_19) {
    if ((c_19 == 65535u)) {
        return vec3(1.0);
    }
    return vec3((float(((c_19 >> 11u) & 31u)) / 31.0), (float(((c_19 >> 5u) & 63u)) / 63.0), (float((c_19 & 31u)) / 31.0));
}

vec2 lf_st(uint m_8, vec2 uv_4) {
    vec3 q_40 = (vec3((uvec3(m_8, (m_8 >> 2u), (m_8 >> 4u)) & uvec3(3u))) - vec3(1.0));
    vec3 r_23 = (vec3((uvec3((m_8 >> 6u), (m_8 >> 8u), (m_8 >> 10u)) & uvec3(3u))) - vec3(1.0));
    return fract(((vec2(((q_40.x + (uv_4.x * q_40.z)) + (uv_4.y * r_23.y)), ((q_40.y + (uv_4.x * r_23.x)) + (uv_4.y * r_23.z))) * 0.99999) + vec2(5e-6)));
}

float lf_lod(float t_30) {
    float _e4 = _group_0_binding_4_fs.view_params.w;
    float _e13 = _group_0_binding_4_fs.resolution.w;
    float px_8 = ((2.0 * tan((0.5 * _e4))) * _e13);
    return log2(max(((t_30 * px_8) * 16.0), 0.0001));
}

vec4 lf_face(uint k_26, uint face_1, vec2 uv_5, float lod) {
    bool local_90 = false;
    bool local_91 = false;
    vec3 rgb = vec3(0.0);
    float al = 1.0;
    bool local_92 = false;
    bool local_93 = false;
    uint o_15 = (LF_PAL + (k_26 * LF_KW));
    uint _e8 = sb_u(o_15);
    uint _e11 = sb_u((o_15 + 1u));
    bool cross_ = ((_e11 >> 31u) == 1u);
    vec3 _e28 = lf_565_(((face_1 == 0u) ? (_e8 & 65535u) : ((face_1 == 1u) ? (_e11 & 65535u) : (_e8 >> 16u))));
    uint _e34 = sb_u(((o_15 + 2u) + (3u * face_1)));
    if (!(((_e34 & 1u) == 0u))) {
        local_90 = (lod > 3.5);
    } else {
        local_90 = true;
    }
    bool _e45 = local_90;
    if (_e45) {
        if (cross_) {
            float w_14 = ((0.3 * (1.0 - uv_5.y)) + 0.05);
            if ((abs((uv_5.x - 0.5)) < w_14)) {
                local_91 = (uv_5.y < 0.75);
            } else {
                local_91 = false;
            }
            bool _e64 = local_91;
            return vec4(_e28, (_e64 ? 1.0 : 0.0));
        }
        return vec4(_e28, 1.0);
    }
    uint _e76 = sb_u(((o_15 + 4u) + (3u * face_1)));
    vec2 _e77 = lf_st(_e76, uv_5);
    uint _e78 = bs_levels();
    float lv_3 = clamp(lod, 0.0, float((_e78 - 1u)));
    vec4 _e89 = bs_sample(_e77, int(((_e34 >> 2u) & 8191u)), lv_3);
    vec3 _e93 = lf_tint((_e34 >> 16u));
    vec3 _e95 = srgb_to_linear((_e89.xyz * _e93));
    rgb = _e95;
    if (((_e34 & 2u) != 0u)) {
        local_92 = (_e89.w < 0.5);
    } else {
        local_92 = false;
    }
    bool _e109 = local_92;
    if (_e109) {
        al = 0.0;
    }
    uint _e116 = sb_u(((o_15 + 3u) + (3u * face_1)));
    if (((_e116 & 1u) != 0u)) {
        local_93 = !(cross_);
    } else {
        local_93 = false;
    }
    bool _e125 = local_93;
    if (_e125) {
        vec4 _e131 = bs_sample(_e77, int(((_e116 >> 2u) & 8191u)), lv_3);
        vec3 _e132 = rgb;
        vec3 _e136 = lf_tint((_e116 >> 16u));
        vec3 _e138 = srgb_to_linear((_e131.xyz * _e136));
        rgb = mix(_e132, _e138, _e131.w);
    }
    vec3 _e141 = rgb;
    float _e142 = al;
    return vec4(_e141, _e142);
}

vec3 lf_lit(vec3 alb_1, vec3 n_8, vec3 L_2, vec3 sunc_4, vec3 amb_4) {
    float shade = ((0.76 + (0.24 * n_8.y)) - (0.06 * abs(n_8.x)));
    float day_3 = clamp((dot(amb_4, vec3(0.2126, 0.7152, 0.0722)) * 2.4), 0.06, 1.0);
    return (alb_1 * (vec3((day_3 * shade)) + ((sunc_4 * 0.12) * max(dot(n_8, L_2), 0.0))));
}

LfHit lf_island(vec3 ro_9, vec3 rd_15, float far_6, LfPose ps, float t_31, float gone, vec3 L_3, vec3 sunc_5, vec3 amb_5) {
    LfHit out_ = LfHit(1000000000.0, vec3(0.0), 0.0);
    int axis = 1;
    bool local_94 = false;
    ivec3 cell_3 = ivec3(0);
    vec3 tm = vec3(0.0);
    float tc = 0.0;
    int m_9 = 0;
    bool local_95 = false;
    bool local_96 = false;
    float best_1 = 0.0;
    vec3 bc = vec3(0.0);
    int pl = 0;
    bool local_97 = false;
    bool local_98 = false;
    bool local_99 = false;
    bool local_100 = false;
    bool local_101 = false;
    vec3 nl_2 = vec3(0.0);
    vec2 uv_6 = vec2(0.0);
    bool local_102 = false;
    bool local_103 = false;
    float _e16 = lf_h(7u);
    float _e18 = lf_h(8u);
    float _e20 = lf_h(9u);
    vec3 piv = vec3(_e16, _e18, _e20);
    float _e23 = lf_h(4u);
    float _e25 = lf_h(5u);
    float _e27 = lf_h(6u);
    vec3 g0_ = vec3(_e23, _e25, _e27);
    float _e30 = lf_h(17u);
    vec3 oc_2 = (ro_9 - ps.c);
    float bq_3 = dot(oc_2, rd_15);
    if ((((bq_3 * bq_3) - (dot(oc_2, oc_2) - (_e30 * _e30))) <= 0.0)) {
        LfHit _e41 = out_;
        return _e41;
    }
    vec3 _e43 = sb_qinv(ps.q, oc_2);
    vec3 o_16 = ((piv + _e43) - g0_);
    vec3 _e47 = sb_qinv(ps.q, rd_15);
    float _e49 = lf_h(10u);
    float _e51 = lf_h(11u);
    float _e53 = lf_h(12u);
    vec3 b0_1 = vec3(_e49, _e51, _e53);
    float _e56 = lf_h(13u);
    float _e58 = lf_h(14u);
    float _e60 = lf_h(15u);
    vec3 b1_ = vec3(_e56, _e58, _e60);
    vec3 ad = max(abs(_e47), vec3(1e-6));
    vec3 inv_3 = mix((vec3(-1.0) / ad), (vec3(1.0) / ad), greaterThanEqual(_e47, vec3(0.0)));
    vec3 ta_5 = ((b0_1 - o_16) * inv_3);
    vec3 tb_3 = ((b1_ - o_16) * inv_3);
    vec3 tn_1 = min(ta_5, tb_3);
    vec3 tf_3 = max(ta_5, tb_3);
    float t0_9 = max(max(tn_1.x, tn_1.y), max(tn_1.z, 0.0));
    float t1_6 = min(min(tf_3.x, tf_3.y), min(tf_3.z, far_6));
    if ((t0_9 >= t1_6)) {
        LfHit _e96 = out_;
        return _e96;
    }
    if ((tn_1.x >= tn_1.y)) {
        local_94 = (tn_1.x >= tn_1.z);
    } else {
        local_94 = false;
    }
    bool _e108 = local_94;
    if (_e108) {
        axis = 0;
    } else {
        if ((tn_1.z >= tn_1.y)) {
            axis = 2;
        }
    }
    vec3 p0_2 = (o_16 + (_e47 * (t0_9 + 0.0001)));
    cell_3 = ivec3(floor(p0_2));
    ivec3 stp = ivec3(mix(vec3(-1.0), vec3(1.0), greaterThanEqual(_e47, vec3(0.0))));
    vec3 tdel = abs(inv_3);
    ivec3 _e131 = cell_3;
    tm = (((vec3(_e131) + mix(vec3(0.0), vec3(1.0), greaterThanEqual(_e47, vec3(0.0)))) - o_16) * inv_3);
    tc = t0_9;
    float _e146 = lf_lod(t0_9);
    bool loop_init_26 = true;
    while(true) {
        if (!loop_init_26) {
            int _e484 = m_9;
            m_9 = (_e484 + 1);
        }
        loop_init_26 = false;
        int _e149 = m_9;
        if ((_e149 < 110)) {
        } else {
            break;
        }
        {
            float _e152 = tc;
            if ((_e152 > t1_6)) {
                break;
            }
            ivec3 _e154 = cell_3;
            uint _e155 = lf_cell(_e154);
            float _e157 = tm.x;
            float _e159 = tm.y;
            float _e162 = tm.z;
            float tx_1 = min(min(_e157, _e159), _e162);
            if ((_e155 != 0u)) {
                if (!((gone <= 0.0))) {
                    ivec3 _e173 = cell_3;
                    float _e175 = seed_v();
                    float _e180 = fh31_((vec3(_e173) + vec3(_e175, 3.0, 1.0)));
                    local_96 = (_e180 > gone);
                } else {
                    local_96 = true;
                }
                bool _e183 = local_96;
                local_95 = _e183;
            } else {
                local_95 = false;
            }
            bool _e185 = local_95;
            if (_e185) {
                uint k_53 = (_e155 - 1u);
                uint _e194 = sb_u(((LF_PAL + (k_53 * LF_KW)) + 1u));
                bool cross_1 = ((_e194 >> 31u) == 1u);
                ivec3 _e199 = cell_3;
                vec3 cf = vec3(_e199);
                if (cross_1) {
                    best_1 = 1000000000.0;
                    bc = vec3(0.0);
                    pl = 0;
                    bool loop_init_27 = true;
                    while(true) {
                        if (!loop_init_27) {
                            int _e303 = pl;
                            pl = (_e303 + 1);
                        }
                        loop_init_27 = false;
                        int _e208 = pl;
                        if ((_e208 < 2)) {
                        } else {
                            break;
                        }
                        {
                            int _e217 = pl;
                            float den_4 = ((_e217 == 0) ? (_e47.x - _e47.z) : (_e47.x + _e47.z));
                            if ((abs(den_4) < 1e-5)) {
                                continue;
                            }
                            int _e240 = pl;
                            float s_24 = (((_e240 == 0) ? ((cf.x - o_16.x) - (cf.z - o_16.z)) : (((cf.x - o_16.x) + (cf.z - o_16.z)) + 1.0)) / den_4);
                            float _e245 = tc;
                            if (!((s_24 < (_e245 - 0.0001)))) {
                                local_97 = (s_24 > (tx_1 + 0.0001));
                            } else {
                                local_97 = true;
                            }
                            bool _e256 = local_97;
                            if (!(_e256)) {
                                float _e260 = best_1;
                                local_98 = (s_24 >= _e260);
                            } else {
                                local_98 = true;
                            }
                            bool _e263 = local_98;
                            if (_e263) {
                                continue;
                            }
                            vec3 lp_1 = ((o_16 + (_e47 * s_24)) - cf);
                            if (!((lp_1.x < 0.0))) {
                                local_99 = (lp_1.x > 1.0);
                            } else {
                                local_99 = true;
                            }
                            bool _e277 = local_99;
                            if (!(_e277)) {
                                local_100 = (lp_1.y < 0.0);
                            } else {
                                local_100 = true;
                            }
                            bool _e285 = local_100;
                            if (!(_e285)) {
                                local_101 = (lp_1.y > 1.0);
                            } else {
                                local_101 = true;
                            }
                            bool _e293 = local_101;
                            if (_e293) {
                                continue;
                            }
                            vec4 _e298 = lf_face(k_53, 0u, vec2(lp_1.x, lp_1.y), _e146);
                            if ((_e298.w > 0.5)) {
                                best_1 = s_24;
                                bc = _e298.xyz;
                            }
                        }
                    }
                    float _e306 = best_1;
                    if ((_e306 < 100000000.0)) {
                        vec3 _e314 = sb_qrot(ps.q, vec3(0.0, 1.0, 0.0));
                        vec3 nw_1 = normalize(((_e314 * 0.6) - (rd_15 * 0.4)));
                        float _e321 = best_1;
                        vec3 _e322 = bc;
                        vec3 _e323 = lf_lit(_e322, nw_1, L_3, sunc_5, amb_5);
                        float _e328 = best_1;
                        out_ = LfHit(_e321, (_e323 * 0.9), (ro_9.y + (rd_15.y * _e328)));
                        LfHit _e332 = out_;
                        return _e332;
                    }
                } else {
                    float _e333 = tc;
                    vec3 lp_2 = ((o_16 + (_e47 * _e333)) - cf);
                    nl_2 = vec3(0.0);
                    uv_6 = vec2(0.0);
                    int _e343 = axis;
                    if ((_e343 == 0)) {
                        nl_2.x = -(float(stp.x));
                        uv_6 = lp_2.zy;
                    } else {
                        int _e351 = axis;
                        if ((_e351 == 1)) {
                            nl_2.y = -(float(stp.y));
                            uv_6 = lp_2.xz;
                        } else {
                            nl_2.z = -(float(stp.z));
                            uv_6 = lp_2.xy;
                        }
                    }
                    float _e368 = nl_2.y;
                    int _e372 = axis;
                    uint face_3 = ((_e372 == 1) ? ((_e368 > 0.0) ? 0u : 1u) : 2u);
                    vec2 _e376 = uv_6;
                    vec4 _e382 = lf_face(k_53, face_3, clamp(_e376, vec2(0.0), vec2(1.0)), _e146);
                    if ((_e382.w > 0.5)) {
                        vec3 _e387 = nl_2;
                        vec3 _e388 = sb_qrot(ps.q, _e387);
                        float _e390 = uv_6.x;
                        float _e392 = uv_6.x;
                        float _e397 = uv_6.y;
                        float _e399 = uv_6.y;
                        float e_11 = min(min(_e390, (1.0 - _e392)), min(_e397, (1.0 - _e399)));
                        if ((e_11 < 0.05)) {
                            local_102 = (_e146 > 2.0);
                        } else {
                            local_102 = false;
                        }
                        bool _e411 = local_102;
                        float edge_2 = (_e411 ? 0.8 : 1.0);
                        float _e415 = tc;
                        vec3 _e417 = lf_lit(_e382.xyz, _e388, L_3, sunc_5, amb_5);
                        float _e421 = tc;
                        out_ = LfHit(_e415, (_e417 * edge_2), (ro_9.y + (rd_15.y * _e421)));
                        LfHit _e425 = out_;
                        return _e425;
                    }
                }
            }
            float _e427 = tm.x;
            float _e429 = tm.y;
            if ((_e427 < _e429)) {
                float _e434 = tm.x;
                float _e436 = tm.z;
                local_103 = (_e434 < _e436);
            } else {
                local_103 = false;
            }
            bool _e439 = local_103;
            if (_e439) {
                float _e441 = tm.x;
                tc = _e441;
                float _e444 = tm.x;
                tm.x = (_e444 + tdel.x);
                int _e449 = cell_3.x;
                cell_3.x = (_e449 + stp.x);
                axis = 0;
            } else {
                float _e454 = tm.y;
                float _e456 = tm.z;
                if ((_e454 < _e456)) {
                    float _e459 = tm.y;
                    tc = _e459;
                    float _e462 = tm.y;
                    tm.y = (_e462 + tdel.y);
                    int _e467 = cell_3.y;
                    cell_3.y = (_e467 + stp.y);
                    axis = 1;
                } else {
                    float _e472 = tm.z;
                    tc = _e472;
                    float _e475 = tm.z;
                    tm.z = (_e475 + tdel.z);
                    int _e480 = cell_3.z;
                    cell_3.z = (_e480 + stp.z);
                    axis = 2;
                }
            }
        }
    }
    LfHit _e487 = out_;
    return _e487;
}

LfHit lf_block(vec3 ro_10, vec3 rd_16, vec3 c_20, float hs_1, vec4 q_17, uint k_27, float best_2, vec3 L_4, vec3 sunc_6, vec3 amb_6) {
    LfHit out_1 = LfHit(1000000000.0, vec3(0.0), 0.0);
    bool local_104 = false;
    bool local_105 = false;
    bool local_106 = false;
    vec3 nl_3 = vec3(0.0);
    vec2 uv_7 = vec2(0.0);
    vec3 oc_3 = (ro_10 - c_20);
    float bq_4 = dot(oc_3, rd_16);
    if ((((bq_4 * bq_4) - (dot(oc_3, oc_3) - ((3.0 * hs_1) * hs_1))) <= 0.0)) {
        LfHit _e27 = out_1;
        return _e27;
    }
    vec3 _e28 = sb_qinv(q_17, oc_3);
    vec3 _e29 = sb_qinv(q_17, rd_16);
    vec3 ad_1 = max(abs(_e29), vec3(1e-6));
    vec3 inv_4 = mix((vec3(-1.0) / ad_1), (vec3(1.0) / ad_1), greaterThanEqual(_e29, vec3(0.0)));
    vec3 ta_6 = ((vec3(-(hs_1)) - _e28) * inv_4);
    vec3 tb_4 = ((vec3(hs_1) - _e28) * inv_4);
    vec3 tn_2 = min(ta_6, tb_4);
    vec3 tf_4 = max(ta_6, tb_4);
    float tnear = max(max(tn_2.x, tn_2.y), tn_2.z);
    float tfar = min(min(tf_4.x, tf_4.y), tf_4.z);
    if (!((tnear > tfar))) {
        local_104 = (tfar < 0.0);
    } else {
        local_104 = true;
    }
    bool _e70 = local_104;
    if (!(_e70)) {
        local_105 = (tnear >= best_2);
    } else {
        local_105 = true;
    }
    bool _e76 = local_105;
    if (!(_e76)) {
        local_106 = (tnear < 0.5);
    } else {
        local_106 = true;
    }
    bool _e83 = local_106;
    if (_e83) {
        LfHit _e84 = out_1;
        return _e84;
    }
    vec3 lp_3 = (((_e28 + (_e29 * tnear)) / vec3((2.0 * hs_1))) + vec3(0.5));
    uv_7 = lp_3.xz;
    if ((tnear == tn_2.x)) {
        nl_3.x = -(sign(_e29.x));
        uv_7 = lp_3.zy;
    } else {
        if ((tnear == tn_2.y)) {
            nl_3.y = -(sign(_e29.y));
        } else {
            nl_3.z = -(sign(_e29.z));
            uv_7 = lp_3.xy;
        }
    }
    float _e121 = nl_3.y;
    float _e126 = nl_3.y;
    uint face_4 = ((abs(_e126) > 0.5) ? ((_e121 > 0.0) ? 0u : 1u) : 2u);
    vec2 _e131 = uv_7;
    float _e140 = lf_lod((tnear / (2.0 * hs_1)));
    vec4 _e141 = lf_face(k_27, face_4, clamp(_e131, vec2(0.0), vec2(1.0)), _e140);
    vec3 _e143 = nl_3;
    vec3 _e144 = sb_qrot(q_17, _e143);
    vec3 _e145 = lf_lit(_e141.xyz, _e144, L_4, sunc_6, amb_6);
    out_1 = LfHit(tnear, _e145, (ro_10 + (rd_16 * tnear)).y);
    LfHit _e150 = out_1;
    return _e150;
}

LfHit lf_bits(vec3 ro_11, vec3 rd_17, float best0_, LfPose ps_1, float t_32, vec3 L_5, vec3 sunc_7, vec3 amb_7, float plane) {
    LfHit out_2 = LfHit(0.0, vec3(0.0), 0.0);
    int i_37 = 0;
    bool local_107 = false;
    bool local_108 = false;
    int i_38 = 0;
    out_2 = LfHit(best0_, vec3(0.0), 0.0);
    float _e15 = lf_h(18u);
    int nb_2 = int(_e15);
    float _e18 = lf_h(20u);
    float _e21 = lf_h(2u);
    int real = ((_e21 > 0.5) ? int(_e18) : 0);
    i_37 = real;
    bool loop_init_28 = true;
    while(true) {
        if (!loop_init_28) {
            int _e139 = i_37;
            i_37 = (_e139 + 1);
        }
        loop_init_28 = false;
        int _e27 = i_37;
        if ((_e27 < LF_NB)) {
        } else {
            break;
        }
        {
            int _e30 = i_37;
            if ((_e30 >= nb_2)) {
                break;
            }
            int _e33 = i_37;
            uint b_42 = (LF_BITS + (uint(_e33) * LF_BW));
            float _e38 = sb_w(b_42);
            float a_42 = (t_32 - _e38);
            if (!((a_42 < 0.0))) {
                local_107 = (a_42 > 6.0);
            } else {
                local_107 = true;
            }
            bool _e48 = local_107;
            if (_e48) {
                continue;
            }
            float _e51 = sb_w((b_42 + 4u));
            float _e54 = sb_w((b_42 + 5u));
            float _e57 = sb_w((b_42 + 6u));
            vec3 v0_3 = vec3(_e51, _e54, _e57);
            float e_12 = (1.0 - exp((-(a_42) / 0.5)));
            float _e68 = sb_w((b_42 + 1u));
            float _e71 = sb_w((b_42 + 2u));
            float _e74 = sb_w((b_42 + 3u));
            vec3 c_47 = (vec3(_e68, _e71, _e74) + vec3(((v0_3.x * 0.5) * e_12), ((-34.0 * a_42) + (((v0_3.y - -34.0) * 0.5) * e_12)), ((v0_3.z * 0.5) * e_12)));
            if (!((c_47.y < -40.0))) {
                local_108 = (c_47.y > plane);
            } else {
                local_108 = true;
            }
            bool _e99 = local_108;
            if (_e99) {
                continue;
            }
            float _e102 = sb_w((b_42 + 8u));
            float sz_1 = ((_e102 * 0.5) * (1.0 - smoothstep(3.5, 5.5, a_42)));
            if ((sz_1 < 0.02)) {
                continue;
            }
            float _e115 = sb_w((b_42 + 9u));
            float _e123 = sb_w((b_42 + 10u));
            vec4 _e125 = sb_axis_q(normalize(vec3(cos(_e115), 0.5, sin(_e115))), (a_42 * _e123));
            float _e128 = sb_w((b_42 + 7u));
            float _e133 = out_2.t;
            LfHit _e134 = lf_block(ro_11, rd_17, c_47, sz_1, _e125, (uint(_e128) - 1u), _e133, L_5, sunc_7, amb_7);
            float _e137 = out_2.t;
            if ((_e134.t < _e137)) {
                out_2 = _e134;
            }
        }
    }
    float _e143 = lf_h(19u);
    int no = int(_e143);
    bool loop_init_29 = true;
    while(true) {
        if (!loop_init_29) {
            int _e266 = i_38;
            i_38 = (_e266 + 1);
        }
        loop_init_29 = false;
        int _e147 = i_38;
        if ((_e147 < LF_NO)) {
        } else {
            break;
        }
        {
            int _e150 = i_38;
            if ((_e150 >= no)) {
                break;
            }
            int _e153 = i_38;
            uint b_43 = (LF_ORB + (uint(_e153) * LF_OW));
            float _e158 = sb_w(b_43);
            float a_43 = (t_32 - _e158);
            if ((a_43 < 0.0)) {
                continue;
            }
            float _e164 = sb_w((b_43 + 1u));
            float _e165 = lf_rim(_e164);
            float r0_3 = (_e165 + 0.6);
            float _e172 = sb_w((b_43 + 2u));
            vec3 start = vec3((cos(_e164) * r0_3), (_e172 + 0.4), (sin(_e164) * r0_3));
            float _e180 = sb_w((b_43 + 5u));
            float ph_1 = (_e164 + ((_e180 * a_43) * smoothstep(0.0, 1.5, a_43)));
            float pull_1 = (1.0 - (0.9 * smoothstep(3.7999997, LF_IN, t_32)));
            float _e196 = sb_w((b_43 + 3u));
            float rr_2 = (_e196 * pull_1);
            float _e203 = sb_w((b_43 + 4u));
            vec3 orbit = (ps_1.c + vec3((cos(ph_1) * rr_2), ((_e203 * pull_1) + (0.8 * sin(((1.7 * a_43) + (_e164 * 3.0))))), (sin(ph_1) * rr_2)));
            float u_32 = smoothstep(0.0, 1.6, a_43);
            vec3 c_48 = mix(start, orbit, ((u_32 * u_32) * (3.0 - (2.0 * u_32))));
            if ((c_48.y > plane)) {
                continue;
            }
            float _e232 = sb_w((b_43 + 7u));
            float sz_2 = (_e232 * 0.5);
            vec4 _e252 = sb_axis_q(normalize(vec3(sin((_e164 * 5.0)), 0.6, cos((_e164 * 3.0)))), (a_43 * (1.5 + (2.0 * fract((_e164 * 7.3))))));
            float _e255 = sb_w((b_43 + 6u));
            float _e260 = out_2.t;
            LfHit _e261 = lf_block(ro_11, rd_17, c_48, sz_2, _e252, (uint(_e255) - 1u), _e260, L_5, sunc_7, amb_7);
            float _e264 = out_2.t;
            if ((_e261.t < _e264)) {
                out_2 = _e261;
            }
        }
    }
    LfHit _e269 = out_2;
    return _e269;
}

void lf_draw(vec3 ro_12, vec3 rd_18, float t_33, float scene_len_3, vec3 L_6, vec3 sunc_8, vec3 amb_8, vec3 skyl, inout float near, inout bool hit_4, inout vec3 pc_1) {
    bool local_109 = false;
    float far_7 = 0.0;
    float plane_1 = 1000000000.0;
    LfHit h_2 = LfHit(0.0, vec3(0.0), 0.0);
    bool local_110 = false;
    vec3 c_21 = vec3(0.0);
    float _e12 = sb_w(LF_W);
    if (!((_e12 < 0.5))) {
        local_109 = (t_33 > 7.15);
    } else {
        local_109 = true;
    }
    bool _e21 = local_109;
    if (_e21) {
        return;
    }
    LfPose _e22 = lf_pose(t_33);
    float _e23 = near;
    far_7 = _e23;
    if ((ro_12.y < SB_H)) {
        plane_1 = SB_H;
        if ((rd_18.y > 0.0)) {
            float _e34 = far_7;
            far_7 = min(_e34, ((SB_H - ro_12.y) / rd_18.y));
        }
    }
    float gone_1 = smoothstep(LF_IN, 6.3500004, t_33);
    float _e44 = far_7;
    LfHit _e45 = lf_island(ro_12, rd_18, _e44, _e22, t_33, gone_1, L_6, sunc_8, amb_8);
    h_2 = _e45;
    float _e48 = h_2.t;
    float _e49 = far_7;
    float _e51 = plane_1;
    LfHit _e52 = lf_bits(ro_12, rd_18, min(_e48, _e49), _e22, t_33, L_6, sunc_8, amb_8, _e51);
    float _e55 = h_2.t;
    if ((_e52.t < _e55)) {
        h_2 = _e52;
    }
    float _e58 = h_2.t;
    float _e59 = far_7;
    if ((_e58 < _e59)) {
        float _e64 = h_2.t;
        float _e68 = h_2.t;
        local_110 = (_e64 < ((scene_len_3 - 0.05) - (0.004 * _e68)));
    } else {
        local_110 = false;
    }
    bool _e74 = local_110;
    if (_e74) {
        float _e76 = h_2.t;
        near = _e76;
        hit_4 = true;
        vec3 _e79 = h_2.c;
        c_21 = _e79;
        if ((ro_12.y < SB_H)) {
            float _e86 = h_2.y;
            float m_22 = (exp((-(max((SB_H - _e86), 0.0)) / 1.2)) * smoothstep(4.1499996, 4.2999997, t_33));
            vec3 _e98 = c_21;
            c_21 = mix(_e98, ((skyl * 1.15) + vec3(0.08, 0.1, 0.14)), (m_22 * 0.85));
        }
        vec3 _e109 = c_21;
        float _e113 = h_2.t;
        pc_1 = mix(_e109, (skyl * 0.95), ((1.0 - exp((-(_e113) / 2600.0))) * 0.7));
        return;
    } else {
        return;
    }
}

vec3 lf_ground(vec3 col_1, vec3 p_30, float t_34, float pxw) {
    bool local_111 = false;
    bool local_112 = false;
    bool local_113 = false;
    float line = 0.0;
    if (!((t_34 < LF_RING))) {
        local_111 = (t_34 > 1.6);
    } else {
        local_111 = true;
    }
    bool _e12 = local_111;
    if (!(_e12)) {
        float _e17 = sb_w(LF_RIM);
        local_112 = (_e17 < 1.0);
    } else {
        local_112 = true;
    }
    bool _e21 = local_112;
    if (_e21) {
        return col_1;
    }
    float r_24 = length(p_30.xz);
    if (!((r_24 > 14.0))) {
        local_113 = (abs(p_30.y) > 4.0);
    } else {
        local_113 = true;
    }
    bool _e34 = local_113;
    if (_e34) {
        return col_1;
    }
    float a_44 = atan(p_30.z, p_30.x);
    float _e38 = lf_rim(a_44);
    float _e41 = seed_v();
    float _e44 = mh(5u, uint(_e41), 496u);
    float a0_ = (TAU * _e44);
    float da = (abs((fract((((a_44 - a0_) / TAU) + 0.5)) - 0.5)) * TAU);
    float run = (((t_34 - LF_RING) / 0.3) * 3.1416);
    float formed = smoothstep(run, (run - 0.3), da);
    float _e71 = gnoise2_(vec2(((a_44 * _e38) * 0.9), 3.0));
    float jag = ((0.22 * (_e71 - 0.5)) + (0.1 * sin(((a_44 * _e38) * 2.3))));
    float w_15 = (0.12 + (0.3 * smoothstep(LF_RING, LF_CUT, t_34)));
    float dr_2 = abs(((r_24 - _e38) - jag));
    line = (((1.0 - smoothstep(w_15, (w_15 + max(pxw, 0.05)), dr_2)) * min((w_15 / max(pxw, 0.001)), 1.0)) * formed);
    float s_25 = floor(((((a_44 - a0_) / TAU) * 13.0) + 0.5));
    float _e115 = seed_v();
    float _e117 = fh21_(vec2(s_25, _e115));
    float ac = (a0_ + (((s_25 + (0.3 * (_e117 - 0.5))) * TAU) / 13.0));
    float _e127 = seed_v();
    float _e131 = fh21_(vec2(s_25, (_e127 + 7.0)));
    float ln_2 = (1.0 + (2.5 * _e131));
    float along_6 = (r_24 - _e38);
    float off_4 = (abs(sin((a_44 - ac))) * r_24);
    float grow_2 = smoothstep(0.23, 0.48000002, t_34);
    float _e144 = line;
    line = max(_e144, ((((1.0 - smoothstep(0.06, (0.06 + max(pxw, 0.05)), off_4)) * step(0.0, along_6)) * step(along_6, (ln_2 * grow_2))) * min((0.06 / max(pxw, 0.001)), 1.0)));
    float fade_3 = (1.0 - smoothstep(0.70000005, 1.6, t_34));
    float _e172 = line;
    return (col_1 * (1.0 - ((0.8 * _e172) * fade_3)));
}

float lf_dust_at(vec3 p_31, float a_21, float gh) {
    bool local_114 = false;
    float y_5 = (p_31.y - gh);
    if (!((y_5 > 7.5))) {
        local_114 = (y_5 < -2.0);
    } else {
        local_114 = true;
    }
    bool _e13 = local_114;
    if (_e13) {
        return 0.0;
    }
    float r_25 = length(p_31.xz);
    float ang_10 = atan(p_31.z, p_31.x);
    float _e20 = lf_rim(ang_10);
    float front = ((_e20 + 1.0) + (20.0 * (1.0 - exp((-(a_21) / 0.8)))));
    float w_16 = (1.6 + (3.0 * (1.0 - exp((-(a_21) / 1.3)))));
    float wq_1 = ((r_25 - front) / w_16);
    float env_1 = max(exp((-(wq_1) * wq_1)), ((0.22 * smoothstep((front + (0.5 * w_16)), (_e20 + 1.0), r_25)) * step((_e20 - 0.5), r_25)));
    if ((env_1 < 0.02)) {
        return 0.0;
    }
    float _e75 = seed_v();
    float _e83 = gfbm3_((vec3((p_31.x * 0.3), ((y_5 * 0.38) - (a_21 * 0.7)), (p_31.z * 0.3)) + vec3((_e75 * 0.1), 0.0, 0.0)), 3);
    float _e93 = seed_v();
    float _e100 = gnoise3_((vec3((p_31.x * 0.12), (y_5 * 0.15), (p_31.z * 0.12)) + vec3(3.0, (_e93 * 0.07), 1.0)));
    float clump_1 = clamp(((_e100 * 1.6) - 0.3), 0.0, 1.0);
    float ht = (((1.8 + (3.4 * (1.0 - exp((-(a_21) / 0.5))))) * (0.65 + (0.7 * clump_1))) * (0.7 + (0.6 * _e83)));
    float wall_2 = (exp((-(wq_1) * wq_1)) * (0.55 + (0.7 * clump_1)));
    float pall = (((0.22 * smoothstep((front + (0.5 * w_16)), (_e20 + 1.0), r_25)) * step((_e20 - 0.5), r_25)) * (0.5 + clump_1));
    float den_5 = (((max(wall_2, pall) * clamp(((ht - y_5) / 1.0), 0.0, 1.0)) * smoothstep(-2.0, 0.0, y_5)) * clamp(((_e83 * 2.4) - 0.75), 0.0, 1.0));
    return (((den_5 * 0.22) * smoothstep(0.0, 0.1, a_21)) * (1.0 - smoothstep(1.0, 4.5, a_21)));
}

vec4 lf_dust(vec3 ro_13, vec3 rd_19, float far_8, float t_35, vec2 px_5, vec3 sunc_9, vec3 amb_9, vec3 L_7) {
    bool local_115 = false;
    bool local_116 = false;
    vec3 acc_5 = vec3(0.0);
    float tr_3 = 1.0;
    float s_6 = 0.0;
    int m_10 = 0;
    float a_45 = (t_35 - LF_TEAR);
    if (!((a_45 < 0.0))) {
        local_115 = (a_45 > 4.5);
    } else {
        local_115 = true;
    }
    bool _e18 = local_115;
    if (!(_e18)) {
        float _e23 = sb_w(LF_RIM);
        local_116 = (_e23 < 1.0);
    } else {
        local_116 = true;
    }
    bool _e27 = local_116;
    if (_e27) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    float R_4 = ((10.0 + (20.0 * (1.0 - exp((-(a_45) / 0.8))))) + 9.0);
    vec3 lo_7 = vec3(-(R_4), (0.0 - 3.0), -(R_4));
    vec3 hi_6 = vec3(R_4, (0.0 + 7.5), R_4);
    vec3 ad_2 = max(abs(rd_19), vec3(1e-6));
    vec3 inv_5 = mix((vec3(-1.0) / ad_2), (vec3(1.0) / ad_2), greaterThanEqual(rd_19, vec3(0.0)));
    vec3 ta_7 = ((lo_7 - ro_13) * inv_5);
    vec3 tb_5 = ((hi_6 - ro_13) * inv_5);
    float t0_10 = max(max(max(min(ta_7.x, tb_5.x), min(ta_7.y, tb_5.y)), min(ta_7.z, tb_5.z)), 0.0);
    float t1_7 = min(min(min(max(ta_7.x, tb_5.x), max(ta_7.y, tb_5.y)), max(ta_7.z, tb_5.z)), far_8);
    if ((t1_7 <= t0_10)) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    float dt_6 = ((t1_7 - t0_10) / float(22));
    float _e112 = ign(px_5);
    s_6 = (t0_10 + (dt_6 * _e112));
    bool loop_init_30 = true;
    while(true) {
        if (!loop_init_30) {
            int _e171 = m_10;
            m_10 = (_e171 + 1);
        }
        loop_init_30 = false;
        int _e118 = m_10;
        if ((_e118 < 22)) {
        } else {
            break;
        }
        {
            float _e120 = s_6;
            vec3 p_53 = (ro_13 + (rd_19 * _e120));
            float _e123 = lf_dust_at(p_53, a_45, 0.0);
            if ((_e123 > 0.002)) {
                float hy_1 = clamp(((p_53.y - 0.0) / 7.0), 0.0, 1.0);
                vec3 base_5 = mix(vec3(0.22, 0.18, 0.14), vec3(0.42, 0.37, 0.31), hy_1);
                vec3 lit_4 = (base_5 * (((sunc_9 * (0.35 + (0.65 * hy_1))) * 0.8) + (amb_9 * (0.45 + (0.4 * hy_1)))));
                float ab_5 = exp((-(_e123) * dt_6));
                vec3 _e157 = acc_5;
                float _e158 = tr_3;
                acc_5 = (_e157 + ((_e158 * (1.0 - ab_5)) * lit_4));
                float _e164 = tr_3;
                tr_3 = (_e164 * ab_5);
                float _e166 = tr_3;
                if ((_e166 < 0.02)) {
                    break;
                }
            }
            float _e169 = s_6;
            s_6 = (_e169 + dt_6);
        }
    }
    vec3 _e174 = acc_5;
    float _e175 = tr_3;
    return vec4(_e174, _e175);
}

vec4 lf_trail(vec3 ro_14, vec3 rd_20, float far_9, float t_36, vec3 sunc_10, vec3 amb_10) {
    bool local_117 = false;
    bool local_118 = false;
    bool local_119 = false;
    bool local_120 = false;
    bool local_121 = false;
    int lo = 18;
    int hi = 0;
    int k_28 = 0;
    vec4 none = vec4(0.0, 0.0, 0.0, 1.0);
    if (!((t_36 < 1.0))) {
        local_117 = (t_36 > 8.65);
    } else {
        local_117 = true;
    }
    bool _e19 = local_117;
    if (!(_e19)) {
        float _e24 = sb_w(LF_W);
        local_118 = (_e24 < 0.5);
    } else {
        local_118 = true;
    }
    bool _e28 = local_118;
    if (_e28) {
        return none;
    }
    LfPose _e31 = lf_pose(min(t_36, LF_IN));
    float _e33 = lf_h(21u);
    vec2 o_17 = (ro_14.xz - _e31.c.xz);
    float dd_2 = dot(rd_20.xz, rd_20.xz);
    if ((dd_2 < 1e-5)) {
        return none;
    }
    float s_26 = (-(dot(o_17, rd_20.xz)) / dd_2);
    if (!((s_26 < 0.0))) {
        local_119 = (s_26 > far_9);
    } else {
        local_119 = true;
    }
    bool _e54 = local_119;
    if (_e54) {
        return none;
    }
    float dh_1 = length((o_17 + (rd_20.xz * s_26)));
    float y_6 = (ro_14.y + (rd_20.y * s_26));
    float top_3 = min((_e31.c.y - _e33), SB_H);
    if (!((y_6 < 0.0))) {
        local_120 = (y_6 > top_3);
    } else {
        local_120 = true;
    }
    bool _e75 = local_120;
    if (!(_e75)) {
        local_121 = (dh_1 > 40.0);
    } else {
        local_121 = true;
    }
    bool _e82 = local_121;
    if (_e82) {
        return none;
    }
    hi = min((int((t_36 / LF_DT)) + 1), 199);
    bool loop_init_31 = true;
    while(true) {
        if (!loop_init_31) {
            int _e107 = k_28;
            k_28 = (_e107 + 1);
        }
        loop_init_31 = false;
        int _e95 = k_28;
        if ((_e95 < 8)) {
        } else {
            break;
        }
        {
            int _e98 = lo;
            int _e99 = hi;
            int mid_1 = ((_e98 + _e99) / 2);
            vec3 _e103 = lf_pc(mid_1);
            if (((_e103.y - _e33) < y_6)) {
                lo = mid_1;
            } else {
                hi = mid_1;
            }
        }
    }
    int _e110 = hi;
    float age_1 = max((t_36 - (float(_e110) * LF_DT)), 0.0);
    float r_26 = ((1.8 + (2.2 * age_1)) + (0.004 * y_6));
    float _e129 = seed_v();
    float _e133 = gnoise2_(vec2(((y_6 * 0.07) - (age_1 * 0.4)), (_e129 * 0.3)));
    float lump = (0.55 + (0.9 * _e133));
    float sin_a = sqrt(dd_2);
    float tau_1 = (((((((((0.045 * exp((-(age_1) / 1.3))) * smoothstep(0.0, 0.2, (age_1 + 0.05))) * exp(((-(dh_1) * dh_1) / (r_26 * r_26)))) * r_26) * 1.77) / max(sin_a, 0.12)) * lump) * smoothstep(0.0, 6.0, y_6)) * (1.0 - smoothstep(540.0, SB_H, y_6)));
    float a_46 = (1.0 - exp(-(tau_1)));
    vec3 lit_5 = (vec3(0.4, 0.35, 0.3) * ((sunc_10 * 0.35) + (amb_10 * 0.9)));
    return vec4((lit_5 * a_46), (1.0 - a_46));
}

LfPress lf_press(float t_37) {
    float bow = 0.0;
    float dark = 0.0;
    float white = 0.0;
    float s_27 = smoothstep(7.12, 7.95, t_37);
    bow = ((((((22.0 * s_27) * s_27) * (3.0 - (2.0 * s_27))) * 0.85) + (3.0 * smoothstep(7.5, 7.62, t_37))) + (4.0 * smoothstep(7.9, 8.03, t_37)));
    dark = (0.66 * smoothstep(8.25, 8.5, t_37));
    white = (0.55 * smoothstep(7.3, 8.05, t_37));
    float back = smoothstep(8.05, 8.5, t_37);
    float _e42 = bow;
    bow = (_e42 - (9.0 * back));
    float p_54 = clamp(((t_37 - LF_PUNCH) / 0.25), 0.0, 1.0);
    float _e51 = bow;
    bow = (_e51 + (((40.0 * p_54) * p_54) * p_54));
    float _e57 = dark;
    float _e58 = dark;
    dark = (_e57 + (((0.9 - _e58) * p_54) * p_54));
    float _e64 = white;
    float _e65 = white;
    white = (_e64 + (((1.0 - _e65) * p_54) * p_54));
    float end = (1.0 - smoothstep(SB_CRACK, 9.15, t_37));
    float _e76 = bow;
    float _e78 = dark;
    float _e80 = white;
    return LfPress((_e76 * end), (_e78 * end), (_e80 * end));
}

HdPose hd_lab(float t_38) {
    if (HD_LP) {
        vec3 z0_1 = vec3(0.0, cos(0.0), sin(0.0));
        vec3 b0_2 = vec3(0.0, -(sin(0.0)), cos(0.0));
        vec3 az = vec3(((z0_1.x * cos(0.0)) + (z0_1.z * sin(0.0))), z0_1.y, ((z0_1.z * cos(0.0)) - (z0_1.x * sin(0.0))));
        vec3 bk = vec3(((b0_2.x * cos(0.0)) + (b0_2.z * sin(0.0))), b0_2.y, ((b0_2.z * cos(0.0)) - (b0_2.x * sin(0.0))));
        vec3 w_17 = (vec3(0.0, 235.0, 0.0) - (az * 90.0));
        vec3 el_1 = (w_17 - ((az * 96.0) * HD_SC));
        return HdPose((w_17 + ((az * 24.0) * HD_SC)), cross(bk, az), bk, az, HD_LP_FL, 0.0, 0.0, 1.0, w_17, el_1, (el_1 - ((az * 138.0) * HD_SC)), 1.0, HD_SC);
    }
    float c_49 = clamp((fract(t_38) * 1.25), 0.0, 1.0);
    float a_47 = (floor(t_38) * 0.7854);
    vec3 bk_1 = vec3(sin(a_47), 0.0, cos(a_47));
    vec3 w_18 = vec3(0.0, 300.0, 0.0);
    vec3 az_1 = vec3(0.0, -1.0, 0.0);
    vec4 fl_3 = (vec4(clamp(((c_49 * 1.3) - 0.3), 0.0, 1.0), clamp(((c_49 * 1.3) - 0.2), 0.0, 1.0), clamp(((c_49 * 1.3) - 0.1), 0.0, 1.0), clamp((c_49 * 1.3), 0.0, 1.0)) + (vec4(0.08, 0.1, 0.14, 0.2) * (1.0 - c_49)));
    vec3 el_2 = (w_18 + vec3(0.0, 268.8, 0.0));
    return HdPose((w_18 + ((az_1 * 24.0) * HD_SC)), cross(bk_1, az_1), bk_1, az_1, fl_3, clamp(((c_49 * 1.4) - 0.4), 0.0, 1.0), (0.4 * (1.0 - c_49)), 1.0, w_18, el_2, (el_2 + vec3(0.0, 386.4, 0.0)), 1.0, HD_SC);
}

HdPose hd_none() {
    return HdPose(vec3(0.0), vec3(1.0, 0.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, 1.0), vec4(0.0), 0.0, 0.0, 1.0, vec3(0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 2.0, 0.0), 0.0, 2.8);
}

vec3 hd_hpv(uint i_39, uint k_29) {
    uint b_44 = ((HD_HP + (i_39 * HD_HP_W)) + k_29);
    float _e7 = sb_w(b_44);
    float _e10 = sb_w((b_44 + 1u));
    float _e13 = sb_w((b_44 + 2u));
    return vec3(_e7, _e10, _e13);
}

vec4 hd_hpf(uint i_40, uint k_30) {
    uint b_45 = ((HD_HP + (i_40 * HD_HP_W)) + k_30);
    float _e7 = sb_w(b_45);
    float _e10 = sb_w((b_45 + 1u));
    float _e13 = sb_w((b_45 + 2u));
    float _e16 = sb_w((b_45 + 3u));
    return vec4(_e7, _e10, _e13, _e16);
}

HdPose hd_pose(float t_39) {
    uint base_3 = 0u;
    uint n_9 = 199u;
    float t0_1 = 6.3;
    float side = 1.0;
    bool local_122 = false;
    bool local_123 = false;
    vec3 ay = vec3(0.0);
    if (HD_LAB) {
        HdPose _e2 = hd_lab(t_39);
        return _e2;
    }
    if ((t_39 > 25.0)) {
        base_3 = 199u;
        n_9 = 277u;
        t0_1 = 33.8;
        float _e17 = sb_w(24580u);
        side = ((_e17 >= 0.0) ? 1.0 : -1.0);
    }
    float _e23 = t0_1;
    float x_18 = ((t_39 - _e23) * 30.0);
    if (!((x_18 < 0.0))) {
        uint _e32 = n_9;
        local_122 = (x_18 > float((_e32 - 1u)));
    } else {
        local_122 = true;
    }
    bool _e38 = local_122;
    if (!(_e38)) {
        uint _e42 = md_len();
        uint _e44 = base_3;
        uint _e45 = n_9;
        local_123 = (_e42 < (HD_HP + ((_e44 + _e45) * HD_HP_W)));
    } else {
        local_123 = true;
    }
    bool _e52 = local_123;
    if (_e52) {
        HdPose _e53 = hd_none();
        return _e53;
    }
    uint i_75 = uint(floor(x_18));
    float u_33 = (x_18 - floor(x_18));
    uint _e58 = base_3;
    uint a_48 = (_e58 + i_75);
    uint _e60 = base_3;
    uint _e63 = n_9;
    uint b_46 = (_e60 + min((i_75 + 1u), (_e63 - 1u)));
    vec3 _e69 = hd_hpv(a_48, 0u);
    vec3 _e71 = hd_hpv(b_46, 0u);
    vec3 w_19 = mix(_e69, _e71, u_33);
    vec3 _e74 = hd_hpv(a_48, 9u);
    vec3 _e76 = hd_hpv(b_46, 9u);
    vec3 az_2 = normalize(mix(_e74, _e76, u_33));
    vec3 _e80 = hd_hpv(a_48, 12u);
    vec3 _e82 = hd_hpv(b_46, 12u);
    ay = mix(_e80, _e82, u_33);
    vec3 _e85 = ay;
    vec3 _e86 = ay;
    ay = normalize(((_e85 - (az_2 * dot(_e86, az_2))) + vec3(1e-5, 0.0, 0.0)));
    vec4 _e97 = hd_hpf(a_48, 18u);
    vec4 _e99 = hd_hpf(b_46, 18u);
    vec4 rest = mix(_e97, _e99, u_33);
    vec4 _e103 = hd_hpf(a_48, 22u);
    vec4 _e105 = hd_hpf(b_46, 22u);
    hd_hk = mix(_e103, _e105, u_33);
    vec3 _e112 = ay;
    vec3 _e114 = ay;
    vec4 _e116 = hd_hpf(a_48, 15u);
    vec4 _e118 = hd_hpf(b_46, 15u);
    float _e122 = side;
    vec3 _e124 = hd_hpv(a_48, 3u);
    vec3 _e126 = hd_hpv(b_46, 3u);
    vec3 _e129 = hd_hpv(a_48, 6u);
    vec3 _e131 = hd_hpv(b_46, 6u);
    return HdPose((w_19 + ((az_2 * 24.0) * HD_SC)), cross(_e112, az_2), _e114, az_2, mix(_e116, _e118, u_33), rest.y, rest.z, _e122, w_19, mix(_e124, _e126, u_33), mix(_e129, _e131, u_33), rest.w, HD_SC);
}

float hd_off(vec2 q_18, vec2 a_22, vec2 b_15) {
    vec2 ba = (b_15 - a_22);
    return length(((q_18 - a_22) - (ba * clamp((dot((q_18 - a_22), ba) / max(dot(ba, ba), 0.001)), 0.0, 1.0))));
}
vec4 k_31_hd_knuckle_at(int i) {
    switch (i) {
        case 0: return vec4(10.9, 0.9, 7.0, 4.0);
        case 1: return vec4(3.5, 1.6, 7.7, 4.2);
        case 2: return vec4(-3.9, 1.1, 4.8, 3.8);
        case 3: return vec4(-11.0, -0.3, 1.6, 3.3);
        default: return vec4(0);
    }
}

vec4 hd_knuckle(int i_41) {

    vec4 _e24 = k_31_hd_knuckle_at(int(i_41));
    return _e24;
}
vec4 d_8_hd_digit_dims_at(int i) {
    switch (i) {
        case 0: return vec4(29.5, 3.8, 0.07, 0.05);
        case 1: return vec4(33.1, 3.9, 0.012, -0.03);
        case 2: return vec4(31.7, 3.65, -0.05, -0.15);
        case 3: return vec4(25.2, 3.25, -0.14, -0.28);
        default: return vec4(0);
    }
}

vec4 hd_digit_dims(int i_42) {

    vec4 _e24 = d_8_hd_digit_dims_at(int(i_42));
    return _e24;
}

vec2 hd_fore_ab(float c_22, float sc) {
    return (sc * vec2((((10.2 + (1.0 * c_22)) + (7.7 * smoothstep(0.03, 0.72, c_22))) - (3.4 * smoothstep(0.82, 1.0, c_22))), (((6.3 + (1.6 * c_22)) + (7.7 * smoothstep(0.03, 0.68, c_22))) - (2.0 * smoothstep(0.84, 1.0, c_22)))));
}
float roll_hd_set_at(int i) {
    switch (i) {
        case 0: return 0.4;
        case 1: return 0.8;
        case 2: return 1.0;
        default: return 0.0;
    }
}

void hd_set(HdPose h_3) {
    bool local_124 = false;
    bool local_125 = false;
    bool local_126 = false;
    int i_43 = 0;
    vec4 kn = vec4(0.0);
    vec3 u_8 = vec3(0.0);
    float ang_5[3] = float[3](0.0, 0.0, 0.0);
    float lens[3] = float[3](0.0, 0.0, 0.0);
    vec2 wd[3] = vec2[3](vec2(0.0), vec2(0.0), vec2(0.0));
    vec3 p_32 = vec3(0.0);
    int s_7 = 0;
    vec3 tf[3] = vec3[3](vec3(0.0), vec3(0.0), vec3(0.0));
    vec3 tl[3] = vec3[3](vec3(15.6, 4.7, 4.3), vec3(10.8, 4.3, 4.1), vec3(8.6, 4.15, 3.4));
    vec3 tp = vec3(8.6, -3.4, -16.5);

    int k_32 = 0;
    vec3 uk = vec3(0.0);
    vec3 lo_1 = vec3(-17.0, -10.0, -31.0);
    vec3 hi_1 = vec3(17.0, 8.0, 13.0);
    int k_33 = 0;
    int k_34 = 0;
    int i_44 = 0;
    float r_7 = 0.0;
    int s_8 = 0;
    float tr_4 = 0.0;
    int k_35 = 12;
    hd_h = h_3;
    if (HD_BAKE) {
        uint _e6 = md_len();
        local_124 = (_e6 >= 160669u);
    } else {
        local_124 = false;
    }
    bool _e10 = local_124;
    if (_e10) {
        uint _e14 = md_at(HB);
        local_125 = (_e14 == 1396852804u);
    } else {
        local_125 = false;
    }
    bool _e18 = local_125;
    if (_e18) {
        uint _e22 = md_at(65539u);
        local_126 = (_e22 == HB_WORDS);
    } else {
        local_126 = false;
    }
    bool _e26 = local_126;
    hb_on = _e26;
    bool loop_init_32 = true;
    while(true) {
        if (!loop_init_32) {
            int _e242 = i_43;
            i_43 = (_e242 + 1);
        }
        loop_init_32 = false;
        int _e29 = i_43;
        if ((_e29 < 4)) {
        } else {
            break;
        }
        {
            int _e32 = i_43;
            vec4 _e33 = hd_knuckle(_e32);
            kn = _e33;
            int _e35 = i_43;
            vec4 _e36 = hd_digit_dims(_e35);
            int _e38 = i_43;
            float c_50 = h_3.fl[_e38];
            float _e42 = kn.y;
            int _e48 = i_43;
            int _e54 = i_43;
            kn.y = (_e42 - (clamp(dot(h_3.fl, vec4(0.25)), 0.0, 1.0) * ((_e54 > 1) ? ((_e48 == 3) ? 1.7 : 0.7) : 0.0)));
            int _e62 = i_43;
            vec4 _e64 = kn;
            hd_kn[_e62] = _e64;
            float spl = ((_e36.z * (1.0 + (1.6 * h_3.spread))) * (1.0 - (0.6 * clamp(c_50, 0.0, 1.0))));
            vec3 f_30 = vec3(sin(spl), 0.0, cos(spl));
            u_8 = vec3((_e36.w * clamp((c_50 * 1.4), 0.0, 1.0)), 1.0, 0.0);
            vec3 _e91 = u_8;
            vec3 _e92 = u_8;
            u_8 = normalize((_e91 - (f_30 * dot(_e92, f_30))));
            int _e98 = i_43;
            float _e100 = hd_hk[_e98];
            float t1_8 = (1.5 * (c_50 - (0.5 * _e100)));
            int _e107 = i_43;
            float _e109 = hd_hk[_e107];
            float t2_ = (1.92 * clamp((c_50 + (0.5 * _e109)), 0.0, 1.0));
            float t3_ = (0.67 * t2_);
            ang_5 = float[3](t1_8, (t1_8 + t2_), ((t1_8 + t2_) + t3_));
            lens = float[3](0.48, 0.29, 0.23);
            wd = vec2[3](vec2(1.0, 0.94), vec2(0.94, 0.86), vec2(0.85, 0.74));
            vec4 _e139 = kn;
            p_32 = _e139.xyz;
            s_7 = 0;
            bool loop_init_33 = true;
            while(true) {
                if (!loop_init_33) {
                    int _e206 = s_7;
                    s_7 = (_e206 + 1);
                }
                loop_init_33 = false;
                int _e144 = s_7;
                if ((_e144 < 3)) {
                } else {
                    break;
                }
                {
                    int _e147 = s_7;
                    float _e149 = ang_5[_e147];
                    vec3 _e152 = u_8;
                    int _e153 = s_7;
                    float _e155 = ang_5[_e153];
                    vec3 fs_1 = ((f_30 * cos(_e149)) - (_e152 * sin(_e155)));
                    vec3 _e159 = u_8;
                    int _e160 = s_7;
                    float _e162 = ang_5[_e160];
                    int _e165 = s_7;
                    float _e167 = ang_5[_e165];
                    vec3 us = ((_e159 * cos(_e162)) + (f_30 * sin(_e167)));
                    int _e172 = i_43;
                    int _e175 = s_7;
                    vec3 _e178 = p_32;
                    int _e180 = s_7;
                    float _e182 = lens[_e180];
                    int _e185 = s_7;
                    float _e188 = wd[_e185].x;
                    int _e191 = s_7;
                    float _e194 = wd[_e191].y;
                    hd_fb[((_e172 * 3) + _e175)] = HdBone(_e178, fs_1, us, cross(us, fs_1), (_e182 * _e36.x), (_e188 * _e36.y), (_e194 * _e36.y));
                    vec3 _e198 = p_32;
                    int _e199 = s_7;
                    float _e201 = lens[_e199];
                    p_32 = (_e198 + ((fs_1 * _e201) * _e36.x));
                }
            }
            int _e210 = i_43;
            vec4 _e212 = kn;
            vec3 _e214 = p_32;
            vec3 _e218 = p_32;
            vec4 _e219 = kn;
            hd_fc[_e210] = vec4(((_e212.xyz + _e214) * 0.5), (((0.5 * length((_e218 - _e219.xyz))) + (0.3 * _e36.x)) + _e36.y));
            int _e233 = i_43;
            hd_tr[_e233] = (0.5 * (1.0 - (0.7 * clamp(c_50, 0.0, 1.0))));
        }
    }
    float c_51 = clamp(h_3.th, 0.0, 1.0);
    float s_28 = h_3.spread;
    vec3 o1_ = vec3((0.54 + (0.2 * s_28)), -0.28, 0.78);
    vec3 o2_ = vec3((0.5 + (0.22 * s_28)), -0.24, 0.83);
    vec3 c1_1 = vec3(-0.52, -0.59, 0.62);
    vec3 c2_ = vec3(-0.95, 0.0, 0.3);
    vec3 m1_ = vec3(0.3, -0.5, 0.81);
    tf = vec3[3](normalize(mix(vec3((0.7 + (0.2 * s_28)), -0.33, (0.63 - (0.15 * s_28))), m1_, c_51)), normalize(mix(o1_, c1_1, c_51)), normalize(mix(o2_, c2_, c_51)));
    vec3 up_7 = normalize(mix(vec3(0.8, 0.55, -0.2), vec3(0.25, -0.95, 0.15), c_51));
    bool loop_init_34 = true;
    while(true) {
        if (!loop_init_34) {
            int _e396 = k_32;
            k_32 = (_e396 + 1);
        }
        loop_init_34 = false;
        int _e328 = k_32;
        if ((_e328 < 3)) {
        } else {
            break;
        }
        {
            uk = up_7;
            bool _e333 = hb_on;
            if (_e333) {
                int _e342 = k_32;
                float _e344 = roll_hd_set_at(int(_e342));
                uk = normalize(mix(vec3(0.8, 0.55, -0.2), vec3(0.25, -0.95, 0.15), (c_51 * _e344)));
            }
            vec3 _e348 = uk;
            int _e349 = k_32;
            vec3 _e351 = tf[_e349];
            vec3 _e352 = uk;
            int _e353 = k_32;
            vec3 _e355 = tf[_e353];
            vec3 tu = normalize((_e348 - (_e351 * dot(_e352, _e355))));
            int _e361 = k_32;
            vec3 _e365 = tp;
            int _e366 = k_32;
            vec3 _e368 = tf[_e366];
            int _e369 = k_32;
            vec3 _e371 = tf[_e369];
            int _e373 = k_32;
            float _e376 = tl[_e373].x;
            int _e377 = k_32;
            float _e380 = tl[_e377].y;
            int _e381 = k_32;
            float _e384 = tl[_e381].z;
            hd_fb[(12 + _e361)] = HdBone(_e365, _e368, tu, cross(tu, _e371), _e376, _e380, _e384);
            vec3 _e386 = tp;
            int _e387 = k_32;
            vec3 _e389 = tf[_e387];
            int _e390 = k_32;
            float _e393 = tl[_e390].x;
            tp = (_e386 + (_e389 * _e393));
        }
    }
    vec3 A_1 = (h_3.el - h_3.w);
    hd_lf = length(A_1);
    float _e406 = hd_lf;
    hd_ad = (A_1 / vec3(max(_e406, 0.001)));
    vec3 _e414 = hd_ad;
    vec3 _e417 = hd_ad;
    hd_x0_ = normalize(((h_3.ax - (_e414 * dot(h_3.ax, _e417))) + vec3(0.0001, 0.0, 0.0)));
    vec3 _e428 = hd_x0_;
    vec3 _e430 = hd_ad;
    vec3 y0_ = cross(_e428, _e430);
    float tw_1 = (0.95 * h_3.side);
    vec3 _e437 = hd_x0_;
    hd_x1_ = ((_e437 * cos(tw_1)) + (y0_ * sin(tw_1)));
    vec3 _e445 = hd_x0_;
    vec3 _e447 = hd_x1_;
    vec3 x_r0_ = normalize(mix(_e445, _e447, 0.28));
    vec2 _e451 = hd_fore_ab(0.28, h_3.sc);
    vec2 _e454 = hd_fore_ab(1.0, h_3.sc);
    vec3 _e458 = hd_ad;
    float _e461 = hd_lf;
    vec3 _e472 = hd_ad;
    hd_r0_ = (((h_3.w + ((_e458 * 0.28) * _e461)) + (((x_r0_ * h_3.side) * _e451.x) * 0.72)) + ((cross(x_r0_, _e472) * _e451.y) * 0.25));
    vec3 _e482 = hd_ad;
    float _e486 = hd_lf;
    vec3 _e490 = hd_x1_;
    vec3 _e499 = hd_x1_;
    vec3 _e501 = hd_ad;
    hd_r1_ = (((h_3.w + ((_e482 * 1.04) * _e486)) + (((_e490 * h_3.side) * _e454.x) * 0.6)) + ((cross(_e499, _e501) * _e454.y) * 0.3));
    hd_ue = normalize((h_3.el - h_3.sh));
    vec3 _e516 = hd_ad;
    vec3 _e523 = hd_x0_;
    hd_uh = (((h_3.w + ((_e516 * 2.4) * h_3.sc)) - (((_e523 * h_3.side) * 6.9) * h_3.sc)) + ((y0_ * 1.7) * h_3.sc));
    hd_cv = clamp(dot(h_3.fl, vec4(0.25)), 0.0, 1.0);
    bool loop_init_35 = true;
    while(true) {
        if (!loop_init_35) {
            int _e584 = k_33;
            k_33 = (_e584 + 1);
        }
        loop_init_35 = false;
        int _e554 = k_33;
        if ((_e554 < 15)) {
        } else {
            break;
        }
        {
            int _e558 = k_33;
            HdBone bn = hd_fb[_e558];
            vec3 e_13 = (bn.a + (bn.f * bn.len));
            vec3 _e566 = lo_1;
            lo_1 = min(_e566, (min(bn.a, e_13) - vec3((bn.w0_ + 1.0))));
            vec3 _e575 = hi_1;
            hi_1 = max(_e575, (max(bn.a, e_13) + vec3((bn.w0_ + 1.0))));
        }
    }
    vec3 _e587 = lo_1;
    vec3 _e591 = hd_fb[12].a;
    lo_1 = min(_e587, (_e591 - vec3(9.0)));
    bool _e597 = hb_on;
    if (_e597) {
        lo_1 = vec3(vec2(-14.0, -13.0), -33.0);
        hi_1 = HB_PHI;
        bool loop_init_36 = true;
        while(true) {
            if (!loop_init_36) {
                int _e636 = k_34;
                k_34 = (_e636 + 1);
            }
            loop_init_36 = false;
            int _e606 = k_34;
            if ((_e606 < 15)) {
            } else {
                break;
            }
            {
                int _e610 = k_34;
                HdBone bn_1 = hd_fb[_e610];
                vec3 e_14 = (bn_1.a + (bn_1.f * bn_1.len));
                vec3 _e618 = lo_1;
                int _e622 = k_34;
                lo_1 = min(_e618, (min(bn_1.a, e_14) - vec3(HB_RAD_at(int(_e622)))));
                vec3 _e627 = hi_1;
                int _e631 = k_34;
                hi_1 = max(_e627, (max(bn_1.a, e_14) + vec3(HB_RAD_at(int(_e631)))));
            }
        }
        bool loop_init_37 = true;
        while(true) {
            if (!loop_init_37) {
                int _e693 = i_44;
                i_44 = (_e693 + 1);
            }
            loop_init_37 = false;
            int _e641 = i_44;
            if ((_e641 < 4)) {
            } else {
                break;
            }
            {
                int _e645 = i_44;
                vec4 _e647 = hd_fc[_e645];
                vec3 c_52 = _e647.xyz;
                r_7 = 0.0;
                s_8 = 0;
                bool loop_init_38 = true;
                while(true) {
                    if (!loop_init_38) {
                        int _e685 = s_8;
                        s_8 = (_e685 + 1);
                    }
                    loop_init_38 = false;
                    int _e653 = s_8;
                    if ((_e653 < 3)) {
                    } else {
                        break;
                    }
                    {
                        int _e657 = i_44;
                        int _e660 = s_8;
                        HdBone bn_2 = hd_fb[((_e657 * 3) + _e660)];
                        float _e664 = r_7;
                        int _e677 = i_44;
                        int _e680 = s_8;
                        r_7 = max(_e664, (max(length((bn_2.a - c_52)), length(((bn_2.a + (bn_2.f * bn_2.len)) - c_52))) + HB_RAD_at(int(((_e677 * 3) + _e680)))));
                    }
                }
                int _e689 = i_44;
                float _e691 = r_7;
                hd_fc[_e689] = vec4(c_52, _e691);
            }
        }
        vec3 _e699 = hd_fb[12].a;
        vec3 _e703 = hd_fb[14].a;
        vec3 _e708 = hd_fb[14].f;
        float _e712 = hd_fb[14].len;
        vec3 tc_5 = (0.5 * ((_e699 + _e703) + (_e708 * _e712)));
        bool loop_init_39 = true;
        while(true) {
            if (!loop_init_39) {
                int _e745 = k_35;
                k_35 = (_e745 + 1);
            }
            loop_init_39 = false;
            int _e721 = k_35;
            if ((_e721 < 15)) {
            } else {
                break;
            }
            {
                int _e725 = k_35;
                HdBone bn_3 = hd_fb[_e725];
                float _e728 = tr_4;
                int _e741 = k_35;
                tr_4 = max(_e728, (max(length((bn_3.a - tc_5)), length(((bn_3.a + (bn_3.f * bn_3.len)) - tc_5))) + HB_RAD_at(int(_e741))));
            }
        }
        float _e749 = tr_4;
        hd_tc = vec4(tc_5, _e749);
        vec3 _e753 = hd_ad;
        vec3 fw = ((h_3.w + ((_e753 * 13.0) * h_3.sc)) - h_3.p);
        vec2 fl_4 = (vec2((dot(fw, h_3.ax) * h_3.side), dot(fw, h_3.ay)) / vec2(h_3.sc));
        vec3 _e771 = lo_1;
        float _e778 = lo_1.z;
        lo_1 = vec3(min(_e771.xy, (fl_4 - vec2(11.0))), _e778);
        vec3 _e780 = hi_1;
        float _e787 = hi_1.z;
        hi_1 = vec3(max(_e780.xy, (fl_4 + vec2(11.0))), _e787);
    }
    vec3 _e790 = lo_1;
    vec3 _e791 = hi_1;
    hd_bc = (0.5 * (_e790 + _e791));
    vec3 _e796 = hi_1;
    vec3 _e797 = lo_1;
    hd_bh = (0.5 * (_e796 - _e797));
    return;
}

vec4 hd_shade_cap(vec4 o0_, vec2 q_19, vec3 a_23, vec3 b_16, float ra, float rb, float fade, int feet) {
    vec4 o_1 = vec4(0.0);
    int k_36 = 0;
    vec2 ba_1 = (b_16.xz - a_23.xz);
    vec2 qa = (q_19 - a_23.xz);
    float u_34 = clamp((dot(qa, ba_1) / max(dot(ba_1, ba_1), 0.001)), 0.0, 1.0);
    float lo_8 = (((b_16.y - rb) < (a_23.y - ra)) ? 1.0 : 0.0);
    o_1 = o0_;
    bool loop_init_40 = true;
    while(true) {
        if (!loop_init_40) {
            int _e75 = k_36;
            k_36 = (_e75 + 1);
        }
        loop_init_40 = false;
        int _e30 = k_36;
        if ((_e30 < feet)) {
        } else {
            break;
        }
        {
            int _e32 = k_36;
            float v_10 = ((_e32 == 1) ? lo_8 : u_34);
            float r_27 = mix(ra, rb, v_10);
            float hgt = max(((mix(a_23.y, b_16.y, v_10) - r_27) - SB_H), 0.0);
            int _e57 = k_36;
            float w_20 = (exp((((r_27 - length((qa - (ba_1 * v_10)))) / HD_SK) - (0.05 * hgt))) * ((_e57 == 1) ? abs((lo_8 - u_34)) : 1.0));
            vec4 _e63 = o_1;
            o_1 = (_e63 + (w_20 * vec4(1.0, hgt, (1.0 - (fade * smoothstep(0.1, 0.8, v_10))), 0.0)));
        }
    }
    vec4 _e78 = o_1;
    return _e78;
}

vec3 hd_shade(vec2 q_20, float t_40, float soft) {
    bool local_127 = false;
    vec4 o_2 = vec4(0.0);
    int k_37 = 0;
    int i_45 = 0;
    int i_46 = 0;
    if (HD_LAB) {
        return vec3(0.0);
    }
    HdPose _e6 = hd_pose(t_40);
    if (!((_e6.w.y < 280.0))) {
        float _e25 = hd_off(q_20, (_e6.p.xz + ((_e6.az.xz * 40.0) * _e6.sc)), _e6.w.xz);
        float _e30 = hd_off(q_20, _e6.w.xz, _e6.el.xz);
        float _e35 = hd_off(q_20, _e6.el.xz, _e6.sh.xz);
        local_127 = (min(_e25, min(_e30, _e35)) > (330.0 * soft));
    } else {
        local_127 = true;
    }
    bool _e42 = local_127;
    if (_e42) {
        return vec3(0.0);
    }
    hd_set(_e6);
    vec3 X_1 = ((_e6.ax * _e6.side) * _e6.sc);
    vec3 Y = (_e6.ay * _e6.sc);
    vec3 Z = (_e6.az * _e6.sc);
    bool loop_init_41 = true;
    while(true) {
        if (!loop_init_41) {
            int _e106 = k_37;
            k_37 = (_e106 + 1);
        }
        loop_init_41 = false;
        int _e61 = k_37;
        if ((_e61 < 15)) {
        } else {
            break;
        }
        {
            int _e65 = k_37;
            HdBone bn_4 = hd_fb[_e65];
            vec3 e_15 = (bn_4.a + (bn_4.f * bn_4.len));
            vec4 _e73 = o_2;
            vec4 _e105 = hd_shade_cap(_e73, q_20, (((_e6.p + (X_1 * bn_4.a.x)) + (Y * bn_4.a.y)) + (Z * bn_4.a.z)), (((_e6.p + (X_1 * e_15.x)) + (Y * e_15.y)) + (Z * e_15.z)), (bn_4.w0_ * _e6.sc), (bn_4.w1_ * _e6.sc), 0.0, 2);
            o_2 = _e105;
        }
    }
    bool loop_init_42 = true;
    while(true) {
        if (!loop_init_42) {
            int _e172 = i_45;
            i_45 = (_e172 + 1);
        }
        loop_init_42 = false;
        int _e111 = i_45;
        if ((_e111 < 3)) {
        } else {
            break;
        }
        {
            int _e115 = i_45;
            HdBone b0_3 = hd_fb[(_e115 * 3)];
            int _e121 = i_45;
            HdBone b1_1 = hd_fb[((_e121 * 3) + 3)];
            vec3 e0_ = (b0_3.a + ((b0_3.f * b0_3.len) * 0.34));
            vec3 e1_2 = (b1_1.a + ((b1_1.f * b1_1.len) * 0.34));
            vec4 _e142 = o_2;
            vec4 _e171 = hd_shade_cap(_e142, q_20, (((_e6.p + (X_1 * e0_.x)) + (Y * e0_.y)) + (Z * e0_.z)), (((_e6.p + (X_1 * e1_2.x)) + (Y * e1_2.y)) + (Z * e1_2.z)), (3.3 * _e6.sc), (3.3 * _e6.sc), 0.0, 2);
            o_2 = _e171;
        }
    }
    bool loop_init_43 = true;
    while(true) {
        if (!loop_init_43) {
            int _e218 = i_46;
            i_46 = (_e218 + 1);
        }
        loop_init_43 = false;
        int _e177 = i_46;
        if ((_e177 < 4)) {
        } else {
            break;
        }
        {
            int _e181 = i_46;
            vec4 kn_1 = hd_kn[_e181];
            vec4 _e184 = o_2;
            vec4 _e217 = hd_shade_cap(_e184, q_20, (((_e6.p + ((X_1 * kn_1.x) * 0.8)) - (Y * 1.0)) - (Z * 21.0)), (((_e6.p + (X_1 * kn_1.x)) + (Y * (kn_1.y - 1.0))) + (Z * kn_1.z)), (6.2 * _e6.sc), (5.4 * _e6.sc), 0.0, 2);
            o_2 = _e217;
        }
    }
    vec4 _e221 = o_2;
    vec4 _e250 = hd_shade_cap(_e221, q_20, (((_e6.p - (X_1 * 7.0)) - (Y * 3.0)) - (Z * 21.0)), (((_e6.p + (X_1 * 7.0)) - (Y * 3.0)) - (Z * 20.0)), (7.0 * _e6.sc), (7.2 * _e6.sc), 0.0, 2);
    o_2 = _e250;
    vec4 _e251 = o_2;
    vec4 _e280 = hd_shade_cap(_e251, q_20, (((_e6.p + (X_1 * 9.0)) - (Y * 4.0)) - (Z * 18.0)), (((_e6.p + (X_1 * 11.0)) - (Y * 2.5)) - (Z * 4.0)), (6.4 * _e6.sc), (5.2 * _e6.sc), 0.0, 2);
    o_2 = _e280;
    vec3 fm = mix(_e6.w, _e6.el, 0.62);
    vec4 _e285 = o_2;
    vec4 _e295 = hd_shade_cap(_e285, q_20, _e6.w, fm, (11.0 * _e6.sc), (17.0 * _e6.sc), 0.0, 1);
    o_2 = _e295;
    vec4 _e296 = o_2;
    vec4 _e306 = hd_shade_cap(_e296, q_20, fm, _e6.el, (17.0 * _e6.sc), (14.5 * _e6.sc), 0.0, 1);
    o_2 = _e306;
    vec4 _e307 = o_2;
    vec4 _e318 = hd_shade_cap(_e307, q_20, _e6.el, _e6.sh, (16.5 * _e6.sc), (19.0 * _e6.sc), 1.0, 1);
    o_2 = _e318;
    float _e320 = o_2.x;
    float s_29 = max(_e320, 1e-36);
    float _e324 = o_2.y;
    float hgt_1 = (_e324 / s_29);
    float d_32 = ((-6.0 * log(s_29)) - (0.3 * hgt_1));
    float bl = ((HD_SB + (0.3 * hgt_1)) * soft);
    float _e338 = o_2.z;
    float kp = (_e338 / s_29);
    float c_53 = (1.0 - smoothstep(-(bl), bl, (d_32 * (1.0 + (1.4 * smoothstep(0.0, (0.5 * bl), -(d_32)))))));
    float dd_3 = max(d_32, 0.0);
    return (vec3((c_53 * exp((-(hgt_1) / 260.0))), (((4.0 * (1.0 - c_53)) * c_53) * exp((-(hgt_1) / 45.0))), exp((((-(dd_3) * dd_3) / 3000.0) - (hgt_1 / 40.0)))) * kp);
}

vec3 lf_sky(vec3 col_2, vec2 uv_8, vec3 ro_15, vec3 rd_21, float t_41, vec3 C, float px_a_2, vec3 skyl_1, vec3 sunc_11, vec3 amb_11, float nk_2, float day_2, vec3 L_8) {
    bool local_128 = false;
    bool local_129 = false;
    bool local_130 = false;
    bool local_131 = false;
    float slope = 0.0;
    vec3 add_2 = vec3(0.0);
    vec3 c_23 = vec3(0.0);
    float crest = 0.0;
    float trough = 0.0;
    int n_10 = 0;
    vec3 hs_2 = vec3(0.0);
    bool local_132 = false;
    float dmin = 1000000000.0;
    float glint = 0.0;
    int i_47 = 0;
    bool local_133 = false;
    if (!((t_41 < 3.6))) {
        local_128 = (t_41 > 9.2);
    } else {
        local_128 = true;
    }
    bool _e21 = local_128;
    if (!(_e21)) {
        local_129 = (ro_15.y > SB_H);
    } else {
        local_129 = true;
    }
    bool _e29 = local_129;
    if (!(_e29)) {
        local_130 = (rd_21.y <= 0.0);
    } else {
        local_130 = true;
    }
    bool _e37 = local_130;
    if (!(_e37)) {
        float _e42 = sb_w(LF_W);
        local_131 = (_e42 < 0.5);
    } else {
        local_131 = true;
    }
    bool _e46 = local_131;
    if (_e46) {
        return col_2;
    }
    float tp_2 = ((SB_H - ro_15.y) / rd_21.y);
    vec2 q_41 = (ro_15.xz + (rd_21.xz * tp_2));
    float pxw_1 = ((tp_2 * px_a_2) / sqrt(max(rd_21.y, 0.06)));
    float far_c = exp((-(tp_2) / 4200.0));
    float dq_1 = length(q_41);
    vec3 _e72 = project_rel((C + vec3(0.0, 560.0, 0.0)));
    vec2 rdir_1 = normalize(((uv_8 - _e72.xy) + vec2(1e-5, 0.0)));
    c_23 = col_2;
    LfPose _e88 = lf_pose(min(t_41, 5.65));
    float _e90 = lf_h(16u);
    float _e92 = lf_h(3u);
    float above = ((_e88.c.y + _e90) - SB_H);
    float into = clamp((above / max(_e92, 1.0)), 0.0, 1.0);
    float rs_4 = ((8.0 * (1.0 - pow(into, 1.4))) + 0.5);
    float cq_3 = length((q_41 - _e88.c.xz));
    float near_in = (smoothstep(-70.0, 0.0, above) * (1.0 - smoothstep(LF_IN, 5.33, t_41)));
    float pull_2 = ((1.5 + (4.0 * into)) * near_in);
    float dx_1 = max((cq_3 - rs_4), 0.0);
    float _e131 = slope;
    slope = (_e131 - (((pull_2 * exp((-(dx_1) / 22.0))) / 22.0) * 6.0));
    float skin = ((exp(((-(dx_1) * dx_1) / max(((pxw_1 * pxw_1) * 1.5), 0.3))) * smoothstep(-0.5, 0.5, above)) * (1.0 - smoothstep(5.1, 5.2000003, t_41)));
    vec3 _e161 = add_2;
    add_2 = ((_e161 + ((((skyl_1 * 0.5) + (vec3(0.25, 0.28, 0.32) * day_2)) * skin) * nk_2)) + (((((skyl_1 * 0.18) * exp((-(dx_1) / 14.0))) * near_in) * smoothstep(-20.0, 0.0, above)) * nk_2));
    float pinch = (smoothstep(5.09, LF_IN, t_41) * exp((-(max((t_41 - LF_IN), 0.0)) / 0.12)));
    vec3 _e199 = add_2;
    add_2 = (_e199 + (((vec3(1.0, 1.0, 1.05) * pinch) * ((exp((-(dq_1) / max((pxw_1 * 1.2), 1.0))) * 1.6) + (exp((-(dq_1) / 14.0)) * 0.12))) * mix(0.5, 1.0, nk_2)));
    float behind_1 = (smoothstep(LF_TOUCH, LF_IN, t_41) * (1.0 - smoothstep(LF_IN, 6.45, t_41)));
    float blob = exp(-(pow((cq_3 / (9.0 + (14.0 * smoothstep(LF_TOUCH, 6.15, t_41)))), 2.0)));
    bool loop_init_44 = true;
    while(true) {
        if (!loop_init_44) {
            int _e342 = n_10;
            n_10 = (_e342 + 1);
        }
        loop_init_44 = false;
        int _e254 = n_10;
        if ((_e254 < 3)) {
        } else {
            break;
        }
        {
            int _e258 = n_10;
            float a_49 = (t_41 - (5.3 + (0.09 * float(_e258))));
            if ((a_49 <= 0.0)) {
                continue;
            }
            float rr_3 = ((300.0 * a_49) * (1.0 - (0.17 * a_49)));
            float w_21 = (5.0 + (0.03 * rr_3));
            float x_19 = ((dq_1 - rr_3) / w_21);
            int _e279 = n_10;
            float amp_2 = (((pow(0.62, float(_e279)) * exp((-(a_49) / 0.75))) / sqrt((1.0 + (rr_3 / 120.0)))) * (1.0 - smoothstep(6.4, LF_PRESS, t_41)));
            float _e300 = slope;
            slope = (_e300 + (((amp_2 * (1.0 - ((2.0 * x_19) * x_19))) * exp((-(x_19) * x_19))) * 1.6));
            float _e314 = crest;
            crest = (_e314 + ((amp_2 * exp(((-(x_19) * x_19) * 3.0))) * max((1.0 - ((2.0 * x_19) * x_19)), 0.0)));
            float _e330 = trough;
            trough = (_e330 + (amp_2 * exp(((-((x_19 + 1.1)) * (x_19 + 1.1)) * 2.0))));
        }
    }
    vec3 _e345 = add_2;
    float _e351 = crest;
    add_2 = (_e345 + (((((sunc_11 * 0.22) + (skyl_1 * 0.55)) * _e351) * far_c) * mix(0.4, 1.0, nk_2)));
    LfPress _e359 = lf_press(t_41);
    float g_7 = exp(((-(dq_1) * dq_1) / (230.0 * 230.0)));
    if ((t_41 > LF_PRESS)) {
        float _e368 = slope;
        slope = (_e368 + (((((_e359.bow * 2.0) * dq_1) / (230.0 * 230.0)) * g_7) * 4.0));
    }
    if ((t_41 > LF_HAND)) {
        vec3 _e385 = hd_shade(q_41, t_41, 1.0);
        hs_2 = _e385;
    }
    float _e387 = hs_2.x;
    float cover_1 = (_e387 * _e359.dark);
    float _e390 = slope;
    if ((abs(_e390) > 0.0001)) {
        float _e394 = slope;
        vec2 uv2_1 = clamp((uv_8 + ((rdir_1 * _e394) * 0.004)), vec2(0.0), vec2(1.0));
        float _e404 = depth_at(uv2_1);
        bool _e405 = is_sky(_e404);
        if (_e405) {
            vec4 _e409 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv_8)), 0.0);
            vec3 _e411 = srgb_to_linear(_e409.xyz);
            vec4 _e415 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv2_1)), 0.0);
            vec3 _e417 = srgb_to_linear(_e415.xyz);
            c_23 = (_e417 + (col_2 - _e411));
        }
    }
    vec3 _e420 = c_23;
    float _e427 = trough;
    c_23 = ((_e420 * (1.0 - ((0.45 * behind_1) * blob))) * (1.0 - ((0.14 * min(_e427, 1.0)) * far_c)));
    float sh_2 = ((((_e359.bow / 30.0) * g_7) * (dq_1 / 230.0)) * dot(normalize((q_41 + vec2(0.0001, 0.0))), normalize((L_8.xz + vec2(0.0001, 0.0)))));
    vec3 _e455 = c_23;
    c_23 = ((_e455 * (1.0 + (0.35 * sh_2))) + ((sunc_11 * max(sh_2, 0.0)) * 0.08));
    if ((t_41 > LF_PRESS)) {
        float _e472 = hs_2.z;
        float strain = (clamp(((g_7 * 1.1) + ((0.7 * _e472) * _e359.dark)), 0.0, 1.0) * _e359.white);
        vec3 frost = (vec3(0.86, 0.9, 0.98) * ((amb_11 * 1.3) + (sunc_11 * 0.25)));
        float ang_11 = atan(q_41.y, q_41.x);
        float _e502 = seed_v();
        float _e508 = gfbm2_((vec2((dq_1 / 16.0), ((ang_11 * max(dq_1, 30.0)) / 22.0)) + vec2((_e502 * 0.13), 0.0)));
        float _e514 = gnoise2_((q_41 / vec2(4.0)));
        float band = ((_e508 * 0.75) + (_e514 * 0.25));
        float streak_1 = (smoothstep((0.6 - (0.2 * strain)), (0.78 - (0.12 * strain)), band) * strain);
        vec2 cu = vec2((dq_1 / 2.4), ((ang_11 * max(dq_1, 1.0)) / 7.0));
        vec2 ci = floor(cu);
        vec2 cf_1 = (cu - ci);
        float _e538 = seed_v();
        float _e542 = fh21_((ci + vec2(_e538, 31.0)));
        float _e555 = seed_v();
        float _e559 = fh21_((ci + vec2(4.0, _e555)));
        float craze = (((step(_e542, (strain * 1.2)) * (1.0 - smoothstep(0.06, (0.06 + max((pxw_1 / 2.4), 0.02)), abs(((cf_1.x - 0.5) - (0.3 * (_e559 - 0.5))))))) * step(abs((cf_1.y - 0.5)), 0.38)) * min((0.15 / max(pxw_1, 0.001)), 1.0));
        vec3 _e585 = c_23;
        c_23 = mix(_e585, frost, (clamp((((0.12 * strain) + (0.45 * streak_1)) + (0.5 * craze)), 0.0, 1.0) * far_c));
    }
    vec3 _e597 = c_23;
    c_23 = ((_e597 * (1.0 - (0.8 * cover_1))) + (vec3(0.012, 0.008, 0.03) * cover_1));
    vec3 _e609 = add_2;
    float _e617 = hs_2.y;
    add_2 = (_e609 + ((((vec3(0.050399996, 0.0576, 0.12) * _e359.dark) * _e617) * (1.0 - (0.6 * cover_1))) * mix(0.6, 1.0, nk_2)));
    float st_3 = (smoothstep(LF_STAR, 5.3500004, t_41) * (1.0 - smoothstep(SB_CRACK, 9.2, t_41)));
    if ((st_3 > 0.0)) {
        local_132 = (dq_1 < 60.0);
    } else {
        local_132 = false;
    }
    bool _e645 = local_132;
    if (_e645) {
        float _e646 = seed_v();
        uint s_30 = uint(_e646);
        bool loop_init_45 = true;
        while(true) {
            if (!loop_init_45) {
                int _e751 = i_47;
                i_47 = (_e751 + 1);
            }
            loop_init_45 = false;
            int _e654 = i_47;
            if ((_e654 < 7)) {
            } else {
                break;
            }
            {
                int _e658 = i_47;
                int _e660 = i_47;
                float _e663 = mh(uint(_e660), s_30, 481u);
                float a_50 = ((TAU * (float(_e658) + (0.7 * _e663))) / 7.0);
                int _e670 = i_47;
                float _e673 = mh(uint(_e670), s_30, 482u);
                float len_5 = (((8.0 + (22.0 * _e673)) * (1.0 + (0.5 * smoothstep(LF_PRESS, SB_CRACK, t_41)))) * st_3);
                vec2 dir_2 = vec2(cos(a_50), sin(a_50));
                float along_7 = dot(q_41, dir_2);
                if (!((along_7 < 0.0))) {
                    local_133 = (along_7 > len_5);
                } else {
                    local_133 = true;
                }
                bool _e698 = local_133;
                if (_e698) {
                    continue;
                }
                int _e701 = i_47;
                float _e706 = gnoise2_(vec2((along_7 * 0.25), (float(_e701) * 7.0)));
                float wob_1 = ((0.6 * (_e706 - 0.5)) * smoothstep(0.0, 6.0, along_7));
                float dd_4 = abs((dot(q_41, vec2(-(dir_2.y), dir_2.x)) - wob_1));
                float _e722 = dmin;
                if ((dd_4 < _e722)) {
                    dmin = dd_4;
                    float gk = floor((along_7 / 2.0));
                    int _e727 = i_47;
                    float _e732 = seed_v();
                    float _e734 = fh21_(vec2((gk + (float(_e727) * 31.0)), _e732));
                    glint = (step(0.72, _e734) * (0.5 + (0.5 * sin(((t_41 * (7.0 + (9.0 * _e734))) + (_e734 * 40.0))))));
                }
            }
        }
        float ew = max(0.3, (pxw_1 * 0.7));
        float _e758 = dmin;
        float _e760 = dmin;
        float line_1 = (exp(((-(_e758) * _e760) / (ew * ew))) * min((0.3 / max((pxw_1 * 0.7), 0.001)), 1.0));
        float crush = (exp((-(dq_1) / 2.5)) * 0.6);
        vec3 _e780 = add_2;
        float _e785 = glint;
        add_2 = (_e780 + (((((vec3(0.85, 0.92, 1.0) * ((line_1 * (0.6 + (1.6 * _e785))) + crush)) * st_3) * (0.4 + (0.4 * day_2))) * mix(0.3, 1.0, nk_2)) * far_c));
        vec3 _e805 = add_2;
        float _e806 = glint;
        float _e808 = dmin;
        add_2 = (_e805 + ((((sunc_11 * _e806) * exp((-(_e808) / max((pxw_1 * 1.5), 0.6)))) * 0.5) * st_3));
    }
    vec3 _e821 = c_23;
    vec3 _e822 = add_2;
    return (_e821 + _e822);
}

vec3 lf_land(vec3 col_3, vec3 p_33, float t_42, vec3 L_9) {
    bool local_134 = false;
    bool local_135 = false;
    bool local_136 = false;
    if (!((t_42 < LF_HAND))) {
        local_134 = (t_42 > 9.2);
    } else {
        local_134 = true;
    }
    bool _e12 = local_134;
    if (!(_e12)) {
        local_135 = (L_9.y < 0.15);
    } else {
        local_135 = true;
    }
    bool _e20 = local_135;
    if (!(_e20)) {
        float _e25 = sb_w(LF_W);
        local_136 = (_e25 < 0.5);
    } else {
        local_136 = true;
    }
    bool _e29 = local_136;
    if (_e29) {
        return col_3;
    }
    float s_31 = ((SB_H - p_33.y) / L_9.y);
    vec3 _e40 = hd_shade((p_33.xz + (L_9.xz * s_31)), t_42, 1.8);
    LfPress _e42 = lf_press(t_42);
    float cover_2 = (_e40.x * _e42.dark);
    return (col_3 * (1.0 - (0.3 * cover_2)));
}

vec3 sb_painted(float qx_1, float qz_1, vec3 skyl_2, vec3 sunc_12, vec3 amb_12) {
    int _e5 = sb_sky(qx_1, qz_1);
    vec3 blue = (skyl_2 * 1.05);
    if ((_e5 == 2)) {
        return ((vec3(0.92, 0.94, 0.97) * ((sunc_12 * 0.55) + (amb_12 * 0.9))) + (skyl_2 * 0.15));
    }
    return ((_e5 == 1) ? mix(blue, (vec3(0.8, 0.86, 0.95) * ((sunc_12 * 0.3) + amb_12)), 0.3) : blue);
}

float hd_cap(vec3 p_34, vec3 a_24, vec3 b_17, float ra_1, float rb_1) {
    vec3 pa_3 = (p_34 - a_24);
    vec3 ba_2 = (b_17 - a_24);
    float h_13 = clamp((dot(pa_3, ba_2) / max(dot(ba_2, ba_2), 0.0001)), 0.0, 1.0);
    return (length((pa_3 - (ba_2 * h_13))) - mix(ra_1, rb_1, h_13));
}

float hd_smin(float a_25, float b_18, float k_38) {
    float h_14 = (max((k_38 - abs((a_25 - b_18))), 0.0) / k_38);
    return (min(a_25, b_18) - (((h_14 * h_14) * k_38) * 0.25));
}

float hd_bone_a(vec3 l_4, HdBone b_19, float dk, float tip) {
    float dist = 0.0;
    vec3 d_33 = (l_4 - b_19.a);
    float rc_2 = ((0.92 * dk) * b_19.w1_);
    float len_6 = (b_19.len - (tip * rc_2));
    float z_4 = dot(d_33, b_19.f);
    float zc_2 = clamp((z_4 / len_6), 0.0, 1.0);
    float sb = sin((3.1416 * clamp((z_4 / len_6), -0.4, 1.4)));
    float bump_1 = (sb * sb);
    float w_22 = (mix(b_19.w0_, b_19.w1_, zc_2) * (1.0 - ((0.1 * bump_1) * (1.0 - (0.5 * tip)))));
    float ht_1 = ((dk * w_22) * (1.0 - (0.07 * bump_1)));
    float hb_1 = ((dk * w_22) * (1.0 + (0.2 * bump_1)));
    float x_20 = dot(d_33, b_19.r);
    float yr = dot(d_33, b_19.u);
    float y_7 = (yr - (0.5 * (ht_1 - hb_1)));
    float hy_2 = (0.5 * (ht_1 + hb_1));
    float r2_3 = ((mix(0.97, 0.78, smoothstep(-0.5, 0.5, (y_7 / hy_2))) * dk) * w_22);
    float dz = (z_4 - (zc_2 * len_6));
    vec2 q_42 = vec2(((abs(x_20) - w_22) + r2_3), ((abs(y_7) - hy_2) + r2_3));
    float d2_ = ((length(max(q_42, vec2(0.0))) + min(max(q_42.x, q_42.y), 0.0)) - r2_3);
    vec2 qh = vec2(q_42.x, ((length(vec2(y_7, dz)) - hy_2) + r2_3));
    float hinge_1 = ((length(max(qh, vec2(0.0))) + min(max(qh.x, qh.y), 0.0)) - r2_3);
    dist = hinge_1;
    if ((tip > 0.5)) {
        float round_ = (length(vec2(max((d2_ + rc_2), 0.0), dz)) - rc_2);
        dist = mix(hinge_1, round_, smoothstep(0.3, 0.6, (z_4 / len_6)));
        float xn = (x_20 / (0.62 * w_22));
        float cut = max(max((abs(x_20) - (0.62 * w_22)), (((0.34 + ((0.1 * xn) * xn)) * b_19.len) - z_4)), ((ht_1 - ((0.025 + ((0.06 * xn) * xn)) * w_22)) - yr));
        float _e148 = dist;
        dist = max(_e148, -(cut));
    }
    float _e151 = dist;
    return _e151;
}

float hd_finger_a(vec3 l_5, int i_48) {
    float d_9 = 0.0;
    float w_23 = hd_fb[(i_48 * 3)].w0_;
    HdBone _e12 = hd_fb[(i_48 * 3)];
    float _e15 = hd_bone_a(l_5, _e12, 0.84, 0.0);
    d_9 = _e15;
    float _e17 = d_9;
    HdBone _e24 = hd_fb[((i_48 * 3) + 1)];
    float _e27 = hd_bone_a(l_5, _e24, 0.84, 0.0);
    float _e30 = hd_smin(_e17, _e27, (0.02 * w_23));
    d_9 = _e30;
    float _e31 = d_9;
    HdBone _e38 = hd_fb[((i_48 * 3) + 2)];
    float _e41 = hd_bone_a(l_5, _e38, 0.82, 1.0);
    float _e44 = hd_smin(_e31, _e41, (0.02 * w_23));
    return _e44;
}

float hd_outline(vec2 p_35) {
    vec2 v_8[6] = vec2[6](vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0));
    float d_10 = 0.0;
    float sg = 1.0;
    int j_2 = 5;
    int i_49 = 0;
    bool local_137 = false;
    bool local_138 = false;
    bool local_139 = false;
    bool local_140 = false;
    bool local_141 = false;
    float _e2 = hd_cv;
    float e_16 = (2.6 * (1.0 - _e2));
    v_8 = vec2[6](vec2(6.06, -24.6), vec2(10.76, (4.48 + e_16)), vec2(3.68, (5.82 + e_16)), vec2(-3.63, (3.26 + e_16)), vec2(-11.01, (0.13 + e_16)), vec2(-6.68, -24.6));
    vec2 _e32 = v_8[0];
    vec2 _e35 = v_8[0];
    d_10 = dot((p_35 - _e32), (p_35 - _e35));
    bool loop_init_46 = true;
    while(true) {
        if (!loop_init_46) {
            int _e114 = i_49;
            i_49 = (_e114 + 1);
        }
        loop_init_46 = false;
        int _e45 = i_49;
        if ((_e45 < 6)) {
        } else {
            break;
        }
        {
            int _e48 = j_2;
            vec2 _e50 = v_8[_e48];
            int _e51 = i_49;
            vec2 _e53 = v_8[_e51];
            vec2 e_17 = (_e50 - _e53);
            int _e55 = i_49;
            vec2 _e57 = v_8[_e55];
            vec2 w_24 = (p_35 - _e57);
            vec2 b_47 = (w_24 - (e_17 * clamp((dot(w_24, e_17) / dot(e_17, e_17)), 0.0, 1.0)));
            float _e65 = d_10;
            d_10 = min(_e65, dot(b_47, b_47));
            int _e69 = i_49;
            float _e72 = v_8[_e69].y;
            bool c1_2 = (p_35.y >= _e72);
            int _e75 = j_2;
            float _e78 = v_8[_e75].y;
            bool c2_1 = (p_35.y < _e78);
            bool c3_ = ((e_17.x * w_24.y) > (e_17.y * w_24.x));
            if (c1_2) {
                local_137 = c2_1;
            } else {
                local_137 = false;
            }
            bool _e90 = local_137;
            if (_e90) {
                local_138 = c3_;
            } else {
                local_138 = false;
            }
            bool _e94 = local_138;
            if (!(_e94)) {
                if (!(c1_2)) {
                    local_140 = !(c2_1);
                } else {
                    local_140 = false;
                }
                bool _e103 = local_140;
                if (_e103) {
                    local_141 = !(c3_);
                } else {
                    local_141 = false;
                }
                bool _e108 = local_141;
                local_139 = _e108;
            } else {
                local_139 = true;
            }
            bool _e110 = local_139;
            if (_e110) {
                float _e111 = sg;
                sg = -(_e111);
            }
            int _e113 = i_49;
            j_2 = _e113;
        }
    }
    float _e117 = sg;
    float _e118 = d_10;
    return ((_e117 * sqrt(_e118)) - 2.4);
}

float hd_arch(float x_10) {
    float u_35 = clamp(((-(x_10) - 1.0) / 11.0), 0.0, 1.0);
    float v_11 = clamp(((x_10 - 5.0) / 8.0), 0.0, 1.0);
    float m_23 = ((x_10 - 3.0) / 11.0);
    float _e26 = hd_cv;
    return (((0.5 + (0.7 * (1.0 - min((m_23 * m_23), 1.5)))) - (((2.2 + (1.7 * _e26)) * u_35) * u_35)) - ((0.6 * v_11) * v_11));
}

float hd_hand_a(vec3 l_6) {
    float d_11 = 0.0;
    int i_50 = 0;
    float kr[4] = float[4](0.0, 0.0, 0.0, 0.0);
    float th_2 = 0.0;
    int i_51 = 0;
    float f_14 = 1000000000.0;
    int i_52 = 0;
    float t_43 = 0.0;
    float _e2 = hd_arch(l_6.x);
    float wz = smoothstep(-7.0, -25.0, l_6.z);
    float ys = (((l_6.y - _e2) + 0.5) + (0.25 * wz));
    float rb_2 = ((ys > 0.0) ? mix(2.9, 4.2, wz) : 4.1);
    float _e22 = hd_outline(l_6.xz);
    vec2 qo = vec2((_e22 + rb_2), ((abs(ys) - 4.3) + rb_2));
    d_11 = (((length(max(qo, vec2(0.0))) + min(max(qo.x, qo.y), 0.0)) - rb_2) * 0.94);
    bool loop_init_47 = true;
    while(true) {
        if (!loop_init_47) {
            int _e121 = i_50;
            i_50 = (_e121 + 1);
        }
        loop_init_47 = false;
        int _e45 = i_50;
        if ((_e45 < 4)) {
        } else {
            break;
        }
        {
            int _e49 = i_50;
            vec4 kn_2 = hd_kn[_e49];
            int _e54 = i_50;
            float _e56 = hd_h.fl[_e54];
            float kc = clamp(_e56, 0.0, 1.0);
            float x0_2 = ((kn_2.x * 0.36) + 0.5);
            float tr_9 = (1.0 - (0.65 * kc));
            float _e67 = d_11;
            float _e68 = hd_arch(x0_2);
            float _e75 = hd_arch(kn_2.x);
            float _e86 = hd_cap(l_6, vec3(x0_2, (0.4 + _e68), -24.0), vec3(kn_2.x, (3.25 + _e75), (kn_2.z - 2.4)), (0.4 * tr_9), (1.0 * tr_9));
            float _e88 = hd_smin(_e67, _e86, 1.0);
            d_11 = _e88;
            vec3 ke_1 = (((l_6 - kn_2.xyz) - vec3(0.0, (0.8 + (1.4 * kc)), (0.5 * kc))) * vec3(0.9, 1.25, 1.0));
            kr = float[4](3.05, 3.35, 2.7, 2.05);
            float _e111 = d_11;
            int _e113 = i_50;
            float _e115 = kr[_e113];
            float _e120 = hd_smin(_e111, ((length(ke_1) - _e115) * 0.8), 1.3);
            d_11 = _e120;
        }
    }
    vec3 qc = vec3(((abs(l_6.x) - 9.2) + 4.2), ((abs((l_6.y + 2.7)) - 5.6) + 4.2), ((abs((l_6.z + 21.5)) - 4.8) + 4.2));
    float _e147 = d_11;
    float _e163 = hd_smin(_e147, ((length(max(qc, vec3(0.0))) + min(max(qc.x, max(qc.y, qc.z)), 0.0)) - 4.2), 3.2);
    d_11 = _e163;
    float _e174 = hd_cap(l_6, vec3(-10.2, -2.0, 2.6), vec3(0.5, -2.4, 8.0), 2.8, 3.1);
    float _e185 = hd_cap(l_6, vec3(0.5, -2.4, 8.0), vec3(9.4, -2.2, 7.6), 3.1, 3.0);
    float _e187 = hd_smin(_e174, _e185, 2.0);
    float _e188 = d_11;
    float _e190 = hd_smin(_e188, _e187, 3.8);
    d_11 = _e190;
    float _e192 = hd_cv;
    if ((_e192 > 0.6)) {
        float _e196 = hd_cv;
        float r_28 = (4.0 * smoothstep(0.6, 0.95, _e196));
        float _e202 = d_11;
        float _e211 = hd_cap(l_6, vec3(-10.0, -8.0, -1.0), vec3(11.2, -9.0, 1.5), r_28, r_28);
        float _e213 = hd_smin(_e202, _e211, 2.0);
        d_11 = _e213;
    }
    vec3 tj0_ = hd_fb[12].a;
    vec3 tj1_ = hd_fb[13].a;
    float _e236 = hd_cap(l_6, (tj0_ + vec3(-2.2, -1.0, -1.5)), (mix(tj0_, tj1_, 0.82) + vec3(-1.6, -0.8, 0.0)), 5.6, 4.4);
    th_2 = _e236;
    vec3 te_1 = (((l_6 - mix(tj0_, tj1_, 0.36)) - vec3(-4.6, -0.2, 1.8)) * vec3(1.0, 1.35, 0.78));
    float _e251 = th_2;
    float _e258 = hd_smin(_e251, ((length(te_1) - 5.9) * 0.74), 3.0);
    th_2 = _e258;
    float _e259 = d_11;
    float _e260 = th_2;
    float _e262 = hd_smin(_e259, _e260, 3.2);
    d_11 = _e262;
    float _e263 = d_11;
    float _e265 = hd_cv;
    float _e274 = hd_cv;
    float _e284 = hd_cv;
    float _e289 = hd_cap(l_6, vec3(-7.7, (-3.3 - (1.2 * _e265)), -19.0), vec3(-10.6, (-2.7 - (2.6 * _e274)), -3.0), 4.9, (3.3 + (0.8 * _e284)));
    float _e291 = hd_smin(_e263, _e289, 3.8);
    d_11 = _e291;
    float _e292 = d_11;
    float _e306 = hd_cap(l_6, (mix(tj0_, tj1_, 0.8) + vec3(-0.6, 0.2, 0.0)), vec3(11.2, -1.2, -2.5), 1.5, 1.9);
    float _e308 = hd_smin(_e292, _e306, 2.6);
    d_11 = _e308;
    float _e309 = d_11;
    float _e323 = hd_cap(l_6, (mix(tj0_, tj1_, 0.5) + vec3(-1.0, 1.2, 0.0)), vec3(10.2, 1.3, -3.5), 3.4, 2.6);
    float _e325 = hd_smin(_e309, _e323, 3.2);
    d_11 = _e325;
    bool loop_init_48 = true;
    while(true) {
        if (!loop_init_48) {
            int _e373 = i_51;
            i_51 = (_e373 + 1);
        }
        loop_init_48 = false;
        int _e328 = i_51;
        if ((_e328 < 3)) {
        } else {
            break;
        }
        {
            int _e332 = i_51;
            HdBone b0_4 = hd_fb[(_e332 * 3)];
            int _e338 = i_51;
            HdBone b1_2 = hd_fb[((_e338 * 3) + 3)];
            vec3 wa = ((b0_4.a + ((b0_4.f * b0_4.len) * 0.3)) - (b0_4.u * 1.1));
            vec3 wb = ((b1_2.a + ((b1_2.f * b1_2.len) * 0.34)) - (b1_2.u * 1.1));
            float _e367 = d_11;
            float _e370 = hd_cap(l_6, wa, wb, 1.25, 1.25);
            float _e372 = hd_smin(_e367, _e370, 0.6);
            d_11 = _e372;
        }
    }
    bool loop_init_49 = true;
    while(true) {
        if (!loop_init_49) {
            int _e420 = i_52;
            i_52 = (_e420 + 1);
        }
        loop_init_49 = false;
        int _e380 = i_52;
        if ((_e380 < 4)) {
        } else {
            break;
        }
        {
            int _e384 = i_52;
            vec4 fc_1 = hd_fc[_e384];
            float _e392 = f_14;
            float _e393 = d_11;
            if (((length((l_6 - fc_1.xyz)) - fc_1.w) > (min(_e392, _e393) + 3.0))) {
                continue;
            }
            int _e399 = i_52;
            vec4 _e401 = hd_kn[_e399];
            float kr_1 = length((l_6 - _e401.xyz));
            float _e405 = f_14;
            float _e406 = d_11;
            int _e407 = i_52;
            float _e408 = hd_finger_a(l_6, _e407);
            float _e418 = hd_smin(_e406, _e408, (0.3 + (1.5 * (1.0 - smoothstep(4.5, 9.5, kr_1)))));
            f_14 = min(_e405, _e418);
        }
    }
    HdBone _e425 = hd_fb[12];
    float _e428 = hd_bone_a(l_6, _e425, 0.94, 0.0);
    t_43 = _e428;
    float _e430 = t_43;
    HdBone _e433 = hd_fb[13];
    float _e436 = hd_bone_a(l_6, _e433, 0.92, 0.0);
    float _e438 = hd_smin(_e430, _e436, 0.15);
    t_43 = _e438;
    float _e439 = t_43;
    HdBone _e442 = hd_fb[14];
    float _e445 = hd_bone_a(l_6, _e442, 0.82, 1.0);
    float _e447 = hd_smin(_e439, _e445, 0.15);
    t_43 = _e447;
    float _e450 = hd_cap(l_6, tj0_, tj1_, 0.0, 0.0);
    float _e451 = f_14;
    float _e452 = d_11;
    float _e453 = t_43;
    float _e463 = hd_smin(_e452, _e453, (0.3 + (1.6 * (1.0 - smoothstep(6.0, 11.0, _e450)))));
    return min(_e451, _e463);
}

float hd_arm_a(vec3 q_21) {
    float d_12 = 0.0;
    float sc_3 = hd_h.sc;
    vec3 _e6 = hd_h.w;
    vec3 v_12 = (q_21 - _e6);
    vec3 _e9 = hd_ad;
    float s_32 = dot(v_12, _e9);
    float _e12 = hd_lf;
    float c_54 = clamp((s_32 / _e12), 0.0, 1.0);
    vec3 _e18 = hd_x0_;
    vec3 _e20 = hd_x1_;
    vec3 X_2 = normalize(mix(_e18, _e20, c_54));
    vec3 _e24 = hd_ad;
    vec3 Y_1 = cross(X_2, _e24);
    vec2 _e26 = hd_fore_ab(c_54, sc_3);
    float bulge = (smoothstep(0.2, 0.62, c_54) * (1.0 - smoothstep(0.8, 1.0, c_54)));
    float _e41 = hd_h.side;
    vec2 e_18 = ((vec2(dot(v_12, X_2), dot(v_12, Y_1)) - ((vec2((-1.6 * _e41), -2.6) * sc_3) * bulge)) - vec2(0.0, (((1.8 * sc_3) * sin((3.1416 * c_54))) - ((1.5 * sc_3) * (1.0 - smoothstep(0.0, 0.4, c_54))))));
    float fl_5 = ((e_18.y < 0.0) ? 1.2 : 1.0);
    vec2 ef_1 = vec2(e_18.x, (e_18.y * fl_5));
    float pe_1 = mix(3.0, 2.0, smoothstep(0.0, 0.3, c_54));
    vec2 en = ((abs(ef_1) / _e26) + vec2(0.0001));
    vec2 en1_ = pow(en, vec2((pe_1 - 1.0)));
    float k0_1 = max(pow(dot(en1_, en), (1.0 / pe_1)), 0.001);
    d_12 = (((k0_1 - 1.0) / max((pow(k0_1, (1.0 - pe_1)) * length((en1_ / _e26))), 1e-5)) / fl_5);
    float _e111 = d_12;
    float _e118 = hd_lf;
    float _e127 = hd_smin(-(_e111), -(max((-(s_32) - (4.0 * sc_3)), ((s_32 - _e118) - (2.0 * sc_3)))), (5.0 * sc_3));
    d_12 = -(_e127);
    float _e129 = d_12;
    vec3 _e131 = hd_r0_;
    vec3 _e133 = hd_r1_;
    float _e138 = hd_cap(q_21, _e131, _e133, (1.6 * sc_3), (6.8 * sc_3));
    float _e141 = hd_smin(_e129, _e138, (4.0 * sc_3));
    d_12 = _e141;
    vec3 _e144 = hd_h.el;
    vec3 _e146 = hd_ue;
    vec3 ep = (_e144 + ((_e146 * 4.0) * sc_3));
    float _e151 = d_12;
    vec3 _e153 = hd_uh;
    float _e161 = hd_smin(_e151, (length((q_21 - _e153)) - (2.5 * sc_3)), (2.5 * sc_3));
    d_12 = _e161;
    float _e162 = d_12;
    vec3 _e164 = hd_uh;
    float _e171 = hd_h.side;
    float _e181 = hd_cap(q_21, _e164, ((ep + ((Y_1 * 6.0) * sc_3)) - (((X_2 * _e171) * 3.0) * sc_3)), (1.3 * sc_3), (4.5 * sc_3));
    float _e184 = hd_smin(_e162, _e181, (2.6 * sc_3));
    d_12 = _e184;
    float _e185 = d_12;
    vec3 _e188 = hd_h.w;
    vec3 _e191 = hd_ad;
    vec3 _e197 = hd_x0_;
    float _e200 = hd_h.side;
    float _e212 = hd_smin(_e185, (length((((q_21 - _e188) - ((_e191 * 1.2) * sc_3)) - (((_e197 * _e200) * 7.6) * sc_3))) - (2.1 * sc_3)), (2.6 * sc_3));
    d_12 = _e212;
    float _e213 = d_12;
    float _e221 = hd_smin(_e213, (length((q_21 - ep)) - (9.6 * sc_3)), (4.5 * sc_3));
    d_12 = _e221;
    float _e222 = d_12;
    vec3 _e225 = hd_h.el;
    vec3 _e228 = hd_h.sh;
    float _e233 = hd_cap(q_21, _e225, _e228, (13.0 * sc_3), (15.5 * sc_3));
    float _e236 = hd_smin(_e222, _e233, (6.0 * sc_3));
    return _e236;
}

float hb_row(uint r_8, int ix, float fx) {
    uint _e7 = md_at((r_8 + uint((ix / 3))));
    uint _e14 = md_at((r_8 + uint(((ix + 1) / 3))));
    float a_51 = float(((_e7 >> uint((10 * (ix % 3)))) & 1023u));
    float b_48 = float(((_e14 >> uint((10 * ((ix + 1) % 3)))) & 1023u));
    return mix(a_51, b_48, fx);
}

float hb_grid(vec3 p_36, uint off_1, ivec3 n_11, vec3 bmin, vec3 inv, float mrg) {
    vec3 g_8 = ((p_36 - bmin) * inv);
    vec3 gc = clamp(g_8, vec3(0.0), (vec3((n_11 - ivec3(1))) - vec3(0.001)));
    float out_5 = length(((g_8 - gc) / inv));
    if ((out_5 > 2.0)) {
        return (out_5 + mrg);
    }
    ivec3 i_76 = ivec3(gc);
    vec3 f_31 = (gc - vec3(i_76));
    int nxw = ((n_11.x + 2) / 3);
    uint r_29 = ((HB + off_1) + uint((((i_76.z * n_11.y) + i_76.y) * nxw)));
    uint ry = uint(nxw);
    uint rz = uint((n_11.y * nxw));
    float _e48 = hb_row(r_29, i_76.x, f_31.x);
    float _e52 = hb_row((r_29 + ry), i_76.x, f_31.x);
    float _e58 = hb_row((r_29 + rz), i_76.x, f_31.x);
    float _e63 = hb_row(((r_29 + rz) + ry), i_76.x, f_31.x);
    float v_13 = mix(mix(_e48, _e52, f_31.y), mix(_e58, _e63, f_31.y), f_31.z);
    float d_34 = (HB_LO + (HB_STEP * v_13));
    if ((out_5 <= 0.0)) {
        return d_34;
    }
    float dd_5 = mix(d_34, min(d_34, mrg), (out_5 * 0.5));
    return (sqrt((((max(dd_5, 0.0) * max(dd_5, 0.0)) + (out_5 * out_5)) + ((2.0 * out_5) * mrg))) + min(dd_5, 0.0));
}

float hb_piece(int id, vec3 p_37) {
    bool local_142 = false;
    if (!((id < 0))) {
        local_142 = (id >= 18);
    } else {
        local_142 = true;
    }
    bool _e10 = local_142;
    if (_e10) {
        return 1000000000.0;
    }
    float _e22 = hb_grid(p_37, HB_OFF_at(int(id)), HB_N_at(int(id)), HB_MIN_at(int(id)), HB_INV_at(int(id)), HB_MRG_at(int(id)));
    return _e22;
}

float hb_bone(vec3 l_7, int k_39) {
    HdBone b_49 = hd_fb[k_39];
    vec3 v_14 = (l_7 - b_49.a);
    vec3 q_43 = vec3(dot(v_14, b_49.r), dot(v_14, b_49.u), dot(v_14, b_49.f));
    float _e14 = hb_piece(k_39, q_43);
    return _e14;
}

float hd_hand_b(vec3 l_8) {
    float d_13 = 0.0;
    vec3 pl_1 = vec3(0.0);
    float f_15 = 0.0;
    int i_53 = 0;
    float g_2 = 0.0;
    float _e2 = hb_df;
    float _e5 = hd_h.sc;
    d_13 = (_e2 / _e5);
    float wz_1 = smoothstep(-33.0, -21.0, l_8.z);
    if ((wz_1 > 0.0)) {
        pl_1 = l_8;
        float _e17 = pl_1.y;
        float _e19 = hd_cv;
        pl_1.y = (_e17 + ((_e19 * ((0.7 * clamp((-(l_8.x) / 3.9), 0.0, 1.0)) + clamp(((-(l_8.x) - 3.9) / 7.1), 0.0, 1.0))) * smoothstep(-22.0, -4.0, l_8.z)));
        vec3 _e43 = pl_1;
        float _e44 = hb_piece(15, _e43);
        float _e45 = d_13;
        d_13 = mix(_e45, _e44, wz_1);
    }
    float _e47 = d_13;
    f_15 = _e47;
    bool loop_init_50 = true;
    while(true) {
        if (!loop_init_50) {
            int _e127 = i_53;
            i_53 = (_e127 + 1);
        }
        loop_init_50 = false;
        int _e51 = i_53;
        if ((_e51 < 4)) {
        } else {
            break;
        }
        {
            int _e55 = i_53;
            vec4 c_55 = hd_fc[_e55];
            float _e63 = f_15;
            if (((length((l_8 - c_55.xyz)) - c_55.w) > (_e63 + 0.7))) {
                continue;
            }
            int _e67 = i_53;
            float _e70 = hb_bone(l_8, (_e67 * 3));
            int _e71 = i_53;
            float _e76 = hb_bone(l_8, ((_e71 * 3) + 1));
            int _e77 = i_53;
            float _e82 = hb_bone(l_8, ((_e77 * 3) + 2));
            int _e85 = i_53;
            float _e87 = hd_h.fl[_e85];
            float bend = clamp(_e87, 0.0, 1.0);
            float _e93 = hd_smin(_e70, _e76, (0.12 + (0.2 * bend)));
            float _e98 = hd_smin(_e76, _e82, (0.12 + (0.15 * bend)));
            g_2 = min(_e93, _e98);
            float pr_1 = ((4.5 * smoothstep(0.55, 1.0, bend)) + 0.01);
            float _e108 = g_2;
            float _e109 = hd_smin(_e70, _e82, pr_1);
            g_2 = min(_e108, _e109);
            float _e111 = f_15;
            float _e112 = d_13;
            float _e117 = hd_smin(_e112, _e70, (0.2 + (0.4 * bend)));
            float _e118 = g_2;
            float _e119 = d_13;
            float _e123 = hd_smin(_e119, min(_e76, _e82), (0.55 * pr_1));
            f_15 = min(_e111, min(_e117, min(_e118, _e123)));
        }
    }
    vec4 _e131 = hd_tc;
    float _e137 = hd_tc.w;
    float _e139 = f_15;
    if (((length((l_8 - _e131.xyz)) - _e137) > (_e139 + 1.3))) {
        float _e143 = f_15;
        return _e143;
    }
    float _e145 = hb_bone(l_8, 12);
    float _e147 = hb_bone(l_8, 13);
    float _e149 = hb_bone(l_8, 14);
    float _e151 = hd_smin(_e145, _e147, 0.25);
    float _e153 = hd_smin(_e147, _e149, 0.2);
    float t_51 = min(_e151, _e153);
    float _e155 = f_15;
    float _e156 = d_13;
    float _e159 = hd_h.th;
    float _e165 = hd_smin(_e156, _e145, (0.4 + (1.8 * clamp(_e159, 0.0, 1.0))));
    return min(_e155, min(_e165, t_51));
}

float hd_arm_b(vec3 q_22) {
    float sc_4 = hd_h.sc;
    vec3 _e6 = hd_h.w;
    vec3 v_15 = ((q_22 - _e6) / vec3(sc_4));
    vec3 _e11 = hd_x0_;
    vec3 _e13 = hd_ad;
    vec3 y0_1 = cross(_e11, _e13);
    float _e18 = hd_lf;
    float zs = ((96.0 * sc_4) / _e18);
    vec3 _e21 = hd_x0_;
    float _e25 = hd_h.side;
    vec3 _e29 = hd_ad;
    vec3 pf = vec3((dot(v_15, _e21) * _e25), dot(v_15, y0_1), min((-(dot(v_15, _e29)) * zs), HB_FZ));
    float _e37 = hb_piece(16, pf);
    float df = (_e37 * min(1.0, (1.0 / zs)));
    hb_df = (df * sc_4);
    vec3 _e47 = hd_ad;
    hb_zw = (-(dot(v_15, _e47)) * sc_4);
    vec3 a_52 = hd_ad;
    vec3 _e54 = hd_ue;
    vec3 b_50 = -(_e54);
    float k_54 = (1.0 / max((1.0 + dot(a_52, b_50)), 0.05));
    vec3 _e64 = hd_x0_;
    vec3 _e68 = hd_x0_;
    vec3 _e76 = hd_x0_;
    vec3 x1_2 = ((_e64 - ((a_52 + b_50) * (dot((a_52 + b_50), _e68) * k_54))) + ((2.0 * b_50) * dot(a_52, _e76)));
    vec3 y1_ = ((y0_1 - ((a_52 + b_50) * (dot((a_52 + b_50), y0_1) * k_54))) + ((2.0 * b_50) * dot(a_52, y0_1)));
    vec3 _e93 = hd_h.el;
    vec3 w_25 = ((q_22 - _e93) / vec3(sc_4));
    vec3 _e98 = hd_ue;
    float zu = dot(w_25, _e98);
    float _e103 = hd_h.side;
    vec3 pu_1 = vec3((dot(w_25, x1_2) * _e103), dot(w_25, y1_), max(zu, HB_UZ));
    float _e110 = hb_piece(17, pu_1);
    vec3 _e114 = hd_h.sh;
    vec3 _e117 = hd_h.el;
    float du = max(_e110, ((-(zu) - (length((_e114 - _e117)) / sc_4)) - 4.0));
    return (du * sc_4);
}

float hd_map_b(vec3 q_23) {
    bool local_143 = false;
    bool local_144 = false;
    float sc_5 = hd_h.sc;
    float _e4 = hd_arm_b(q_23);
    float _e6 = hb_df;
    float _e8 = hb_zw;
    float _e15 = hd_smin(max(_e6, (_e8 - (10.0 * sc_5))), _e4, (1.2 * sc_5));
    vec3 _e18 = hd_h.p;
    vec3 dq_2 = (q_23 - _e18);
    vec3 _e22 = hd_h.az;
    float hb_2 = (length((dq_2 - ((_e22 * 12.0) * sc_5))) - (52.0 * sc_5));
    if ((hb_2 > _e15)) {
        return _e15;
    }
    if ((hb_2 > (4.0 * sc_5))) {
        return min(_e15, hb_2);
    }
    vec3 _e38 = hd_h.ax;
    float _e42 = hd_h.side;
    vec3 _e46 = hd_h.ay;
    vec3 _e50 = hd_h.az;
    vec3 l_11 = (vec3((dot(dq_2, _e38) * _e42), dot(dq_2, _e46), dot(dq_2, _e50)) / vec3(sc_5));
    vec3 _e56 = hd_bc;
    vec3 _e60 = hd_bh;
    vec3 qb = (abs((l_11 - _e56)) - _e60);
    float db = (length(max(qb, vec3(0.0))) + min(max(qb.x, max(qb.y, qb.z)), 0.0));
    if ((db > 1.5)) {
        float _e81 = hd_bc.z;
        float _e84 = hd_bh.z;
        if (!((l_11.z > (_e81 - _e84)))) {
            local_144 = (db > 8.0);
        } else {
            local_144 = true;
        }
        bool _e93 = local_144;
        local_143 = _e93;
    } else {
        local_143 = false;
    }
    bool _e95 = local_143;
    if (_e95) {
        return min((db * sc_5), _e15);
    }
    float _e98 = hd_hand_b(l_11);
    float _e102 = hd_smin((_e98 * sc_5), _e4, (1.2 * sc_5));
    return _e102;
}

float hd_map(vec3 q_24) {
    bool _e2 = hb_on;
    if (_e2) {
        float _e3 = hd_map_b(q_24);
        return _e3;
    }
    float _e4 = hd_arm_a(q_24);
    vec3 _e7 = hd_h.p;
    vec3 dq_3 = (q_24 - _e7);
    vec3 _e11 = hd_h.az;
    float _e16 = hd_h.sc;
    float _e22 = hd_h.sc;
    float hb_3 = (length((dq_3 - ((_e11 * 12.0) * _e16))) - (52.0 * _e22));
    if ((hb_3 > _e4)) {
        return _e4;
    }
    float _e29 = hd_h.sc;
    if ((hb_3 > (4.0 * _e29))) {
        return min(_e4, hb_3);
    }
    vec3 _e36 = hd_h.ax;
    float _e40 = hd_h.side;
    vec3 _e44 = hd_h.ay;
    vec3 _e48 = hd_h.az;
    float _e53 = hd_h.sc;
    vec3 l_12 = (vec3((dot(dq_3, _e36) * _e40), dot(dq_3, _e44), dot(dq_3, _e48)) / vec3(_e53));
    vec3 _e57 = hd_bc;
    vec3 _e61 = hd_bh;
    vec3 qb_1 = (abs((l_12 - _e57)) - _e61);
    float db_1 = (length(max(qb_1, vec3(0.0))) + min(max(qb_1.x, max(qb_1.y, qb_1.z)), 0.0));
    if ((db_1 > 2.6)) {
        float _e79 = hd_h.sc;
        return min((db_1 * _e79), _e4);
    }
    float _e82 = hd_hand_a(l_12);
    float _e85 = hd_h.sc;
    float _e89 = hd_h.sc;
    float _e92 = hd_smin((_e82 * _e85), _e4, (0.9 * _e89));
    return _e92;
}

vec2 hd_near_seg(vec3 ro_16, vec3 rd_22, vec3 pa, vec3 pb) {
    float s_9 = 0.5;
    vec3 ba_3 = (pb - pa);
    vec3 oa_1 = (ro_16 - pa);
    float baba = dot(ba_3, ba_3);
    float bard = dot(ba_3, rd_22);
    float den_6 = (baba - (bard * bard));
    if ((den_6 > 1e-6)) {
        s_9 = clamp(((dot(ba_3, oa_1) - (bard * dot(rd_22, oa_1))) / den_6), 0.0, 1.0);
    }
    float _e20 = s_9;
    float t_52 = max(((bard * _e20) - dot(rd_22, oa_1)), 0.0);
    float _e29 = s_9;
    return vec2(t_52, length((((ro_16 + (rd_22 * t_52)) - pa) - (ba_3 * _e29))));
}

vec2 hd_seg_span(vec3 ro_17, vec3 rd_23, vec3 pa_1, vec3 pb_1, float ra_2) {
    vec2 _e5 = hd_near_seg(ro_17, rd_23, pa_1, pb_1);
    if ((_e5.y >= ra_2)) {
        return vec2(1000000000.0, -1.0);
    }
    vec3 ax_4 = normalize((pb_1 - pa_1));
    float sn = sqrt(max((1.0 - (dot(ax_4, rd_23) * dot(ax_4, rd_23))), 1e-6));
    float half_ = (min((sqrt(((ra_2 * ra_2) - (_e5.y * _e5.y))) / sn), length((pb_1 - pa_1))) + ra_2);
    return vec2(max((_e5.x - half_), 0.0), (_e5.x + half_));
}

vec3 hd_crease(vec3 l_9) {
    vec3 best_3 = vec3(1000.0, 0.0, 1.0);
    int k_40 = 0;
    bool loop_init_51 = true;
    while(true) {
        if (!loop_init_51) {
            int _e64 = k_40;
            k_40 = (_e64 + 1);
        }
        loop_init_51 = false;
        int _e8 = k_40;
        if ((_e8 < 10)) {
        } else {
            break;
        }
        {
            int _e11 = k_40;
            int _e12 = k_40;
            int _e18 = k_40;
            int _e23 = k_40;
            int j_6 = ((_e23 > 7) ? ((13 + _e18) - 8) : ((_e11 + (_e12 / 2)) + 1));
            HdBone bn_5 = hd_fb[j_6];
            HdBone pv = hd_fb[(j_6 - 1)];
            vec3 dl_1 = (l_9 - bn_5.a);
            if ((dot(dl_1, dl_1) < ((4.0 * bn_5.w0_) * bn_5.w0_))) {
                float dd_6 = abs(dot(dl_1, normalize((pv.f + bn_5.f))));
                float _e51 = best_3.x;
                if ((dd_6 < _e51)) {
                    best_3 = vec3(dd_6, (dot(dl_1, normalize((pv.u + bn_5.u))) / bn_5.w0_), dot(pv.f, bn_5.f));
                }
            }
        }
    }
    vec3 _e67 = best_3;
    return _e67;
}

float hd_nail(vec3 l_10) {
    float m_11 = 0.0;
    int k_41 = 0;
    bool loop_init_52 = true;
    while(true) {
        if (!loop_init_52) {
            int _e62 = k_41;
            k_41 = (_e62 + 1);
        }
        loop_init_52 = false;
        int _e5 = k_41;
        if ((_e5 < 5)) {
        } else {
            break;
        }
        {
            int _e9 = k_41;
            HdBone b_51 = hd_fb[((_e9 * 3) + 2)];
            vec3 dl_2 = (l_10 - b_51.a);
            float z_5 = dot(dl_2, b_51.f);
            float w_26 = mix(b_51.w0_, b_51.w1_, clamp((z_5 / b_51.len), 0.0, 1.0));
            float xn_1 = (dot(dl_2, b_51.r) / (0.62 * w_26));
            float _e31 = m_11;
            m_11 = max(_e31, (((clamp(((1.0 - abs(xn_1)) * 6.0), 0.0, 1.0) * clamp(((z_5 - ((0.34 + ((0.1 * xn_1) * xn_1)) * b_51.len)) * 3.0), 0.0, 1.0)) * step((0.4 * w_26), dot(dl_2, b_51.u))) * step(z_5, (b_51.len * 1.1))));
        }
    }
    float _e65 = m_11;
    return _e65;
}

float hd_seg2_(vec2 p_38, vec2 a_26, vec2 b_20) {
    vec2 e_19 = (b_20 - a_26);
    vec2 w_27 = (p_38 - a_26);
    return length((w_27 - (e_19 * clamp((dot(w_27, e_19) / dot(e_19, e_19)), 0.0, 1.0))));
}

vec3 hd_h3_(float x_11) {
    return (vec3(fract((x_11 * 127.1)), fract((x_11 * 311.7)), fract((x_11 * 74.7))) - vec3(0.5));
}

float hd_mote(vec3 q_25, float r_9) {
    vec3 i_77 = floor(q_25);
    float _e3 = hash31_(i_77);
    vec3 _e8 = hd_h3_(((_e3 * 7.31) + 0.137));
    if ((_e8.x < 0.1)) {
        return 0.0;
    }
    float d_35 = length((((q_25 - i_77) - vec3(0.5)) - (_e8 * (0.9 - (2.0 * r_9)))));
    return ((1.0 - smoothstep(0.0, r_9, d_35)) * (0.4 + (1.5 * (_e8.x - 0.1))));
}

float hd_ne(vec3 p_39) {
    bool _e2 = hb_on;
    if (!(_e2)) {
        return 0.25;
    }
    vec3 _e7 = hd_h.p;
    vec3 _e11 = hd_h.az;
    float _e15 = hd_h.sc;
    float z_6 = (dot((p_39 - _e7), _e11) / _e15);
    float _e19 = hd_h.sc;
    return (_e19 * mix(0.45, 1.0, smoothstep(-26.0, -36.0, z_6)));
}

HdHit hd_trace(vec3 ro_18, vec3 rd_24, float t_44, float px_a_3, float far_10, vec3 sunc_13, vec3 L_10, vec3 skyl_3, vec3 amb_13) {
    HdHit out_3 = HdHit(1000000000.0, 0.0, vec3(0.0));
    bool local_145 = false;
    bool local_146 = false;
    bool local_147 = false;
    float t0_2 = 1000000000.0;
    float t1_1 = -1.0;
    vec3 Ls = vec3(0.0);
    vec3 nn = vec3(0.0, 1.0, 0.0);
    float ao = 1.0;
    float ao2_ = 1.0;
    float shd = 1.0;
    float st_1 = 0.0;
    float s_10 = 0.0;
    bool hit_5 = false;
    float dmin_1 = 1000000000.0;
    float smin_t = 0.0;
    float dh = 0.0;
    float sp = 0.0;
    int phase = 0;
    int j_3 = 0;
    float lo_2 = 0.0;
    float hi_2 = 0.0;
    float eh = 0.0;
    vec3 p_40 = vec3(0.0);
    float e = 0.0;
    vec3 nacc = vec3(0.0);
    vec3 dk_1 = vec3(0.0);
    float din = 0.0;
    float tr_5 = 0.3;
    float t_in = -1.0;
    bool out_of_it = false;
    int i_54 = 0;
    bool local_148 = false;
    bool local_149 = false;
    bool local_150 = false;
    vec3 q_26 = vec3(0.0);
    bool local_151 = false;
    float th_3 = 0.3;
    vec3 c_24 = vec3(0.0);
    float op_2 = 1.0;
    vec3 alb_2 = vec3(0.0);
    float nail = 0.0;
    float dmi = 0.0;
    float dkm = 0.0;
    vec3 deep = vec3(0.0);
    HdPose _e15 = hd_pose(t_44);
    if ((_e15.k <= 0.001)) {
        HdHit _e19 = out_3;
        return _e19;
    }
    vec3 hc_1 = (_e15.p + ((_e15.az * 12.0) * _e15.sc));
    vec3 oc_4 = (ro_18 - hc_1);
    float bq_5 = dot(oc_4, rd_24);
    float rr_4 = (56.0 * _e15.sc);
    float disc_4 = ((bq_5 * bq_5) - (dot(oc_4, oc_4) - (rr_4 * rr_4)));
    if (HD_BAKE) {
        uint _e40 = md_len();
        local_145 = (_e40 >= 160669u);
    } else {
        local_145 = false;
    }
    bool bk_2 = local_145;
    vec2 _e52 = hd_seg_span(ro_18, rd_24, _e15.w, _e15.el, ((bk_2 ? 24.33 : 23.5) * _e15.sc));
    vec2 _e60 = hd_seg_span(ro_18, rd_24, _e15.el, _e15.sh, ((bk_2 ? 21.0 : 18.0) * _e15.sc));
    if ((disc_4 <= 0.0)) {
        local_146 = (_e52.y < _e52.x);
    } else {
        local_146 = false;
    }
    bool _e69 = local_146;
    if (_e69) {
        local_147 = (_e60.y < _e60.x);
    } else {
        local_147 = false;
    }
    bool _e76 = local_147;
    if (_e76) {
        HdHit _e77 = out_3;
        return _e77;
    }
    hd_set(_e15);
    if ((disc_4 > 0.0)) {
        vec3 lo3_ = (vec3((dot((ro_18 - _e15.p), _e15.ax) * _e15.side), dot((ro_18 - _e15.p), _e15.ay), dot((ro_18 - _e15.p), _e15.az)) / vec3(_e15.sc));
        vec3 ld3_ = vec3((dot(rd_24, _e15.ax) * _e15.side), dot(rd_24, _e15.ay), dot(rd_24, _e15.az));
        vec3 inv_6 = (vec3(1.0) / mix(ld3_, vec3(1e-6), lessThan(abs(ld3_), vec3(1e-6))));
        vec3 _e122 = hd_bc;
        vec3 _e124 = hd_bh;
        vec3 ta_8 = ((((_e122 - _e124) - vec3(3.0)) - lo3_) * inv_6);
        vec3 _e132 = hd_bc;
        vec3 _e134 = hd_bh;
        vec3 tb_6 = ((((_e132 + _e134) + vec3(3.0)) - lo3_) * inv_6);
        float b0_5 = (max(max(max(min(ta_8.x, tb_6.x), min(ta_8.y, tb_6.y)), min(ta_8.z, tb_6.z)), 0.0) * _e15.sc);
        float b1_3 = (min(min(max(ta_8.x, tb_6.x), max(ta_8.y, tb_6.y)), max(ta_8.z, tb_6.z)) * _e15.sc);
        if ((b1_3 >= b0_5)) {
            t0_2 = b0_5;
            t1_1 = b1_3;
        }
    }
    float _e170 = t0_2;
    t0_2 = min(_e170, min(_e52.x, _e60.x));
    float _e175 = t1_1;
    t1_1 = max(_e175, max(_e52.y, _e60.y));
    float _e180 = t1_1;
    t1_1 = min(_e180, far_10);
    float _e182 = t1_1;
    float _e183 = t0_2;
    if ((_e182 <= _e183)) {
        HdHit _e185 = out_3;
        return _e185;
    }
    Ls = L_10;
    if (HD_CLAY) {
        vec3 cs_2 = normalize(cross(rd_24, vec3(0.0, 1.0, 0.0)));
        Ls = normalize((((-(rd_24) * 0.55) - (cs_2 * 0.62)) + (cross(cs_2, rd_24) * 0.56)));
    }
    st_1 = (2.5 * _e15.sc);
    float _e220 = t0_2;
    s_10 = _e220;
    float _e226 = t0_2;
    smin_t = _e226;
    float _e230 = s_10;
    sp = _e230;
    p_40 = ro_18;
    bool loop_init_53 = true;
    while(true) {
        if (!loop_init_53) {
            int _e608 = i_54;
            i_54 = (_e608 + 1);
        }
        loop_init_53 = false;
        int _e261 = i_54;
        if ((_e261 < 150)) {
        } else {
            break;
        }
        {
            int _e264 = phase;
            if ((_e264 == 0)) {
                float _e269 = s_10;
                float _e270 = t1_1;
                if (!((_e269 > _e270))) {
                    int _e275 = i_54;
                    local_149 = (_e275 >= 80);
                } else {
                    local_149 = true;
                }
                bool _e279 = local_149;
                local_148 = _e279;
            } else {
                local_148 = false;
            }
            bool _e281 = local_148;
            if (_e281) {
                float _e282 = smin_t;
                float pxw_2 = max((_e282 * px_a_3), 0.05);
                float _e286 = dmin_1;
                if ((_e286 < max(pxw_2, 0.6))) {
                    float _e292 = s_10;
                    float _e293 = t1_1;
                    local_150 = (_e292 <= _e293);
                } else {
                    local_150 = false;
                }
                bool _e296 = local_150;
                if (_e296) {
                    hit_5 = true;
                    float _e298 = smin_t;
                    s_10 = _e298;
                    float _e299 = dmin_1;
                    dh = max(_e299, 0.0);
                    float _e302 = s_10;
                    p_40 = (ro_18 + (rd_24 * _e302));
                    vec3 _e305 = p_40;
                    float _e306 = hd_ne(_e305);
                    float _e307 = s_10;
                    e = max(_e306, (_e307 * px_a_3));
                    phase = 2;
                    j_3 = 0;
                } else {
                    break;
                }
            }
            float _e312 = s_10;
            q_26 = (ro_18 + (rd_24 * _e312));
            int _e316 = phase;
            if ((_e316 == 1)) {
                float _e319 = lo_2;
                float _e320 = hi_2;
                q_26 = (ro_18 + (rd_24 * (0.5 * (_e319 + _e320))));
            } else {
                int _e326 = phase;
                if ((_e326 == 2)) {
                    int _e337 = j_3;
                    int _e349 = j_3;
                    int _e353 = j_3;
                    dk_1 = ((_e353 < 2) ? ((_e349 == 0) ? vec3(1.0, -1.0, -1.0) : vec3(-1.0, -1.0, 1.0)) : ((_e337 == 2) ? vec3(-1.0, 1.0, -1.0) : vec3(1.0, 1.0, 1.0)));
                    vec3 _e357 = p_40;
                    vec3 _e358 = dk_1;
                    float _e359 = e;
                    q_26 = (_e357 + (_e358 * _e359));
                } else {
                    int _e362 = phase;
                    if ((_e362 == 3)) {
                        vec3 _e365 = p_40;
                        float _e366 = din;
                        float _e367 = tr_5;
                        q_26 = (_e365 + (rd_24 * (_e366 + _e367)));
                    } else {
                        int _e371 = phase;
                        if ((_e371 == 4)) {
                            int _e374 = j_3;
                            int k_55 = (_e374 - 2);
                            vec3 _e377 = p_40;
                            vec3 _e378 = nn;
                            vec3 _e384 = Ls;
                            float _e385 = st_1;
                            q_26 = ((_e377 + ((_e378 * 1.2) * _e15.sc)) + (_e384 * _e385));
                            if ((k_55 == -2)) {
                                vec3 _e390 = p_40;
                                vec3 _e391 = nn;
                                q_26 = (_e390 + ((_e391 * 2.4) * _e15.sc));
                            } else {
                                if ((k_55 == -1)) {
                                    vec3 _e399 = p_40;
                                    vec3 _e400 = nn;
                                    q_26 = (_e399 + ((_e400 * 6.0) * _e15.sc));
                                }
                            }
                        }
                    }
                }
            }
            vec3 _e406 = q_26;
            float _e407 = hd_map(_e406);
            int _e408 = phase;
            if ((_e408 == 0)) {
                float _e411 = dmin_1;
                if ((_e407 < _e411)) {
                    dmin_1 = _e407;
                    float _e413 = s_10;
                    smin_t = _e413;
                }
                float _e414 = s_10;
                float eps = max(0.04, ((_e414 * px_a_3) * 0.8));
                if ((_e407 < eps)) {
                    hit_5 = true;
                    dh = _e407;
                    if ((_e407 < 0.0)) {
                        float _e424 = sp;
                        lo_2 = _e424;
                        float _e425 = s_10;
                        hi_2 = _e425;
                        eh = eps;
                        phase = 1;
                        j_3 = 0;
                    } else {
                        float _e428 = s_10;
                        p_40 = (ro_18 + (rd_24 * _e428));
                        vec3 _e431 = p_40;
                        float _e432 = hd_ne(_e431);
                        float _e433 = s_10;
                        e = max(_e432, (_e433 * px_a_3));
                        phase = 2;
                        j_3 = 0;
                    }
                    continue;
                }
                float _e438 = s_10;
                sp = _e438;
                float _e439 = s_10;
                float _e444 = s_10;
                s_10 = (_e439 + max((_e407 * 0.9), max((eps * 0.6), (_e444 * 0.005))));
            } else {
                int _e450 = phase;
                if ((_e450 == 1)) {
                    float _e453 = lo_2;
                    float _e454 = hi_2;
                    float m_24 = (0.5 * (_e453 + _e454));
                    float _e458 = eh;
                    if ((_e407 > _e458)) {
                        lo_2 = m_24;
                    } else {
                        hi_2 = m_24;
                    }
                    int _e460 = j_3;
                    j_3 = (_e460 + 1);
                    int _e463 = j_3;
                    if ((_e463 == 5)) {
                        float _e466 = hi_2;
                        s_10 = _e466;
                        dh = 0.0;
                        float _e468 = s_10;
                        p_40 = (ro_18 + (rd_24 * _e468));
                        vec3 _e471 = p_40;
                        float _e472 = hd_ne(_e471);
                        float _e473 = s_10;
                        e = max(_e472, (_e473 * px_a_3));
                        phase = 2;
                        j_3 = 0;
                    }
                } else {
                    int _e478 = phase;
                    if ((_e478 == 2)) {
                        vec3 _e481 = nacc;
                        vec3 _e482 = dk_1;
                        nacc = (_e481 + (_e482 * _e407));
                        int _e485 = j_3;
                        j_3 = (_e485 + 1);
                        int _e488 = j_3;
                        if ((_e488 == 4)) {
                            float _e491 = dh;
                            din = max(_e491, 0.0);
                            phase = 3;
                            j_3 = 0;
                        }
                    } else {
                        int _e496 = phase;
                        if ((_e496 == 3)) {
                            if ((_e407 > 0.0)) {
                                float _e501 = t_in;
                                if ((_e501 >= 0.0)) {
                                    float _e504 = tr_5;
                                    float _e506 = t_in;
                                    tr_5 = max((_e504 - _e407), (_e506 + 0.3));
                                    out_of_it = true;
                                    vec3 _e511 = nacc;
                                    nn = normalize((_e511 + vec3(0.0, 1e-6, 0.0)));
                                    phase = 4;
                                    j_3 = 0;
                                    continue;
                                }
                                float _e520 = tr_5;
                                tr_5 = (_e520 + max((_e407 * 1.5), 0.4));
                            } else {
                                float _e526 = t_in;
                                if ((_e526 < 0.0)) {
                                    float _e529 = tr_5;
                                    t_in = _e529;
                                }
                                float _e530 = tr_5;
                                float _e537 = tr_5;
                                float _e538 = t_in;
                                tr_5 = (_e530 + max((-(_e407) * 1.2), ((1.5 * _e15.sc) + ((_e537 - _e538) * 0.5))));
                            }
                            int _e545 = j_3;
                            j_3 = (_e545 + 1);
                            int _e548 = j_3;
                            if ((_e548 == 4)) {
                                vec3 _e551 = nacc;
                                nn = normalize((_e551 + vec3(0.0, 1e-6, 0.0)));
                                phase = 4;
                                j_3 = 0;
                            }
                        } else {
                            int _e560 = j_3;
                            int k_56 = (_e560 - 2);
                            if ((k_56 == -2)) {
                                ao = mix(0.16, 1.0, pow(clamp((_e407 / (2.4 * _e15.sc)), 0.0, 1.0), 1.4));
                            } else {
                                if ((k_56 == -1)) {
                                    ao2_ = mix(0.35, 1.0, clamp((_e407 / (6.0 * _e15.sc)), 0.0, 1.0));
                                } else {
                                    float _e585 = shd;
                                    float _e586 = st_1;
                                    shd = min(_e585, clamp(((_e407 / (0.07 * _e586)) + 0.35), 0.0, 1.0));
                                    float _e594 = st_1;
                                    st_1 = (_e594 + max(_e407, (0.8 * _e15.sc)));
                                }
                            }
                            int _e600 = j_3;
                            j_3 = (_e600 + 1);
                            int _e603 = j_3;
                            if (((_e603 - 2) >= HD_SHADOW)) {
                                break;
                            }
                        }
                    }
                }
            }
        }
    }
    bool _e611 = hit_5;
    if (!(_e611)) {
        float _e613 = smin_t;
        float pxw_3 = max((_e613 * px_a_3), 0.05);
        float _e617 = dmin_1;
        float cov = (clamp((1.0 - (_e617 / pxw_3)), 0.0, 1.0) * _e15.k);
        float _e624 = dmin_1;
        if (!((_e624 > 30.0))) {
            local_151 = (cov <= 0.0);
        } else {
            local_151 = true;
        }
        bool _e633 = local_151;
        if (_e633) {
            HdHit _e634 = out_3;
            return _e634;
        }
        float _e636 = smin_t;
        out_3.t = _e636;
        float _e637 = smin_t;
        vec3 pe_2 = (ro_18 + (rd_24 * _e637));
        out_3.op = (cov * 0.6);
        float _e660 = out_3.op;
        out_3.c = (((vec3(0.3, 0.215, 0.205) * (((sunc_13 * 0.35) + (amb_13 * 0.7)) + (skyl_3 * 0.5))) * 0.7) * _e660);
        HdHit _e662 = out_3;
        return _e662;
    }
    vec3 _e663 = nacc;
    vec3 n_21 = normalize((_e663 + vec3(0.0, 1e-6, 0.0)));
    float _e672 = t_in;
    if ((_e672 >= 0.0)) {
        float _e675 = tr_5;
        float _e676 = t_in;
        bool _e681 = out_of_it;
        th_3 = ((_e675 - _e676) + (_e681 ? 0.0 : (40.0 * _e15.sc)));
    }
    vec3 _e685 = p_40;
    vec3 d0_ = (_e685 - _e15.p);
    vec3 lp_4 = (vec3((dot(d0_, _e15.ax) * _e15.side), dot(d0_, _e15.ay), dot(d0_, _e15.az)) / vec3(_e15.sc));
    vec3 ua = (_e15.sh - _e15.el);
    vec3 _e703 = p_40;
    float up_arm = clamp((dot((_e703 - _e15.el), ua) / max(dot(ua, ua), 1.0)), 0.0, 1.0);
    bool in_arm = (lp_4.z < -24.0);
    float _e725 = p_40.y;
    float fade_4 = max((smoothstep(0.0, 0.85, up_arm) * (in_arm ? 1.0 : 0.0)), smoothstep(570.0, 820.0, _e725));
    float _e733 = seed_v();
    vec2 q2_3 = ((lp_4.xz / vec2(30.0)) + (lp_4.y * vec2(0.011, 0.017)));
    float _e744 = s_10;
    float pxl = ((_e744 * px_a_3) / _e15.sc);
    float fine_2 = clamp((1.0 - (pxl * 2.5)), 0.0, 1.0);
    float _e762 = gnoise2_(((q2_3 * 7.0) + vec2(_e733, 0.0)));
    float _e770 = gnoise2_((q2_3 * 26.0));
    float _e780 = gnoise2_((q2_3 * 90.0));
    alb_2 = (((vec3(0.3, 0.215, 0.205) * (0.76 + (0.48 * _e762))) * (0.88 + (0.24 * _e770))) * (1.0 + ((0.1 * fine_2) * (_e780 - 0.5))));
    if (!(in_arm)) {
        vec3 _e791 = hd_crease(lp_4);
        float fold_1 = (((1.0 - smoothstep(0.03, (0.3 + pxl), _e791.x)) * clamp((-(_e791.y) * 2.0), 0.0, 1.0)) * clamp((1.0 - (pxl * 0.5)), 0.0, 1.0));
        float wk = ((((pow((0.5 + (0.5 * cos((_e791.x * 14.0)))), 5.0) * (1.0 - smoothstep(0.7, 1.4, _e791.x))) * clamp((_e791.y * 2.0), 0.0, 1.0)) * smoothstep(0.7, 0.97, _e791.z)) * clamp((1.0 - (pxl * 4.0)), 0.0, 1.0));
        vec2 pq = lp_4.xz;
        float _e851 = hd_seg2_(pq, vec2(-12.5, -0.5), vec2(3.0, 4.2));
        float _e858 = hd_seg2_(pq, vec2(11.5, -1.5), vec2(-7.5, -8.5));
        float _e866 = hd_seg2_(pq, vec2(10.5, -2.0), vec2(3.8, -9.5));
        float _e873 = hd_seg2_(pq, vec2(3.8, -9.5), vec2(2.0, -21.0));
        float pl_3 = min(min(_e851, _e858), min(_e866, _e873));
        float _e896 = hd_cv;
        float palm = (((((1.0 - smoothstep(0.05, (0.35 + pxl), pl_3)) * clamp(((-(dot(n_21, _e15.ay)) * 2.0) - 0.6), 0.0, 1.0)) * step(-11.0, lp_4.y)) * (1.0 - smoothstep(0.5, 0.9, _e896))) * clamp((1.0 - (pxl * 0.7)), 0.0, 1.0));
        vec3 _e909 = alb_2;
        alb_2 = (_e909 * (((1.0 - (0.3 * fold_1)) - (0.2 * wk)) - (0.22 * palm)));
        float _e921 = hd_nail(lp_4);
        nail = (_e921 * clamp((1.0 - pxl), 0.0, 1.0));
        vec3 _e926 = alb_2;
        vec3 _e927 = alb_2;
        float _e935 = nail;
        alb_2 = mix(_e926, ((_e927 * 1.2) + vec3(0.05, 0.035, 0.035)), (0.75 * _e935));
    }
    if (true) {
        vec2 vq = vec2(((lp_4.x + (0.5 * lp_4.y)) / 7.0), (lp_4.z / 30.0));
        float _e956 = gnoise2_((vq + vec2(_e733, 3.0)));
        float _e964 = gnoise2_(((vq * 2.3) + vec2(7.0, _e733)));
        float vn = abs(((_e956 - 0.5) + (0.3 * (_e964 - 0.5))));
        float _e982 = gnoise2_(((vq * 0.7) + vec2(11.0, _e733)));
        float vm = (((1.0 - smoothstep(10.0, 22.0, lp_4.z)) * smoothstep(0.22, 0.55, _e982)) * clamp((0.9 + dot(n_21, _e15.ay)), 0.0, 1.0));
        float vein_1 = (((1.0 - smoothstep(0.0, ((0.006 + (0.05 * vm)) + (pxl * 0.02)), vn)) * clamp((1.0 - (pxl * 0.3)), 0.0, 1.0)) * vm);
        float _e1036 = gnoise2_((vec2(((lp_4.x / 9.0) + (lp_4.y / 14.0)), (lp_4.z / 16.0)) + vec2((_e733 * 1.7), 5.0)));
        float pt = smoothstep((0.48 - (0.14 * clamp((-(lp_4.z) / 60.0), 0.0, 1.0))), 0.8, _e1036);
        dmi = clamp((((0.6 * vein_1) + ((0.55 * (1.0 - smoothstep(0.0, (0.2 + (pxl * 0.03)), vn))) * vm)) + (0.6 * pt)), 0.0, 1.0);
        vec3 _e1057 = alb_2;
        alb_2 = mix(_e1057, vec3(0.035, 0.03, 0.075), (0.78000003 * vein_1));
    }
    float _e1070 = gnoise2_(((q2_3 * 60.0) + vec2(3.0, _e733)));
    float _e1080 = gnoise2_(((q2_3 * 60.0) + vec2(_e733, 7.0)));
    vec3 bmp = (((_e1070 - 0.5) * _e15.ax) + ((_e1080 - 0.5) * _e15.az));
    float _e1089 = nail;
    vec3 nb_3 = normalize((n_21 + (((bmp * 0.1) * fine_2) * (1.0 - _e1089))));
    vec3 hv_3 = normalize((L_10 - rd_24));
    float _e1103 = shd;
    float wrap = (clamp(((dot(nb_3, L_10) * 0.92) + 0.08), 0.0, 1.0) * _e1103);
    vec3 _e1105 = alb_2;
    float _e1107 = ao;
    float _e1124 = ao;
    float _e1126 = ao2_;
    c_24 = (_e1105 * (((sunc_13 * wrap) * (0.4 + (0.6 * _e1107))) + (((((amb_13 * 0.7) + (skyl_3 * 0.5)) * (0.55 + (0.45 * nb_3.y))) * _e1124) * _e1126)));
    vec3 _e1130 = c_24;
    vec3 _e1131 = alb_2;
    float _e1138 = th_3;
    c_24 = (_e1130 + (((((_e1131 * vec3(1.0, 0.3, 0.2)) * sunc_13) * exp((-(_e1138) / (1.4 * _e15.sc)))) * clamp((0.3 - dot(n_21, L_10)), 0.0, 1.0)) * 0.3));
    vec3 _e1154 = c_24;
    float _e1162 = nail;
    float _e1168 = ao;
    float _e1170 = shd;
    float _e1183 = ao;
    float _e1185 = ao2_;
    c_24 = ((_e1154 + (((((sunc_13 * pow(clamp(dot(nb_3, hv_3), 0.0, 1.0), 34.0)) * 0.2) * (1.0 + (2.0 * _e1162))) * _e1168) * _e1170)) + ((((skyl_3 * pow((1.0 - clamp(-(dot(nb_3, rd_24)), 0.0, 1.0)), 4.0)) * 0.12) * _e1183) * _e1185));
    if (true) {
        float ndv = clamp(-(dot(n_21, rd_24)), 0.0, 1.0);
        float shade_1 = (1.0 - smoothstep(-0.3, 0.45, dot(n_21, L_10)));
        float _e1200 = th_3;
        float thick = (1.0 - exp((-(_e1200) / (14.0 * _e15.sc))));
        float _e1212 = ao;
        float _e1218 = ao2_;
        float _e1227 = dmi;
        float dark_1 = clamp((HD_DM * (((((1.15 * shade_1) + (1.3 * (1.0 - _e1212))) + (0.6 * (1.0 - _e1218))) + (0.3 * thick)) + (1.1 * _e1227))), 0.0, 1.0);
        float glow_2 = (0.25 + (0.75 * clamp(length((skyl_3 + (sunc_13 * 0.3))), 0.0, 1.0)));
        dkm = dark_1;
        vec3 _e1242 = c_24;
        c_24 = mix((_e1242 * 0.90999997), (vec3(0.008, 0.007, 0.018) * glow_2), (0.95 * dark_1));
        vec3 vl = vec3((dot(rd_24, _e15.ax) * _e15.side), dot(rd_24, _e15.ay), dot(rd_24, _e15.az));
        vec3 q0_ = (lp_4 + (vl * 4.0));
        float _e1277 = gnoise2_(((q0_.xz / vec2(14.0)) + vec2(((q0_.y * 0.07) + (t_44 * 0.012)), _e733)));
        float _e1290 = gnoise2_(((q0_.zy / vec2(9.0)) + vec2(_e733, ((q0_.x * 0.08) - (t_44 * 0.009)))));
        float neb = (_e1277 * _e1290);
        deep = ((vec3(0.05, 0.032, 0.14) * smoothstep(0.15, 0.6, neb)) * 0.12);
        float mr = clamp((0.1 + (pxl * 0.45)), 0.1, 0.4);
        float mk = (0.01 / (mr * mr));
        vec3 drift = (vec3(0.013, 0.021, -0.017) * t_44);
        vec3 _e1318 = deep;
        float _e1332 = hd_mote(((((lp_4 + (vl * 2.2)) / vec3(2.3)) + drift) + vec3(_e733)), mr);
        deep = (_e1318 + (((vec3(0.5, 0.65, 1.0) * _e1332) * mk) * 0.7));
        vec3 _e1338 = deep;
        float _e1355 = hd_mote(((((lp_4 + (vl * 6.0)) / vec3(3.4)) - drift.zxy) + vec3((_e733 * 3.0))), mr);
        deep = (_e1338 + (((vec3(0.7, 0.55, 1.0) * _e1355) * mk) * 0.4));
        vec3 _e1361 = c_24;
        vec3 _e1362 = deep;
        c_24 = (_e1361 + ((((_e1362 * dark_1) * dark_1) * (0.3 + (0.7 * ndv))) * glow_2));
        vec3 _e1372 = c_24;
        c_24 = (_e1372 + (((vec3(0.45, 0.62, 1.0) * pow((1.0 - ndv), 3.0)) * (0.09 + (0.5 * dark_1))) * glow_2));
    }
    if (HD_CLAY) {
        vec3 _e1392 = Ls;
        float _e1395 = shd;
        float _e1399 = ao;
        float _e1402 = ao2_;
        vec3 _e1414 = Ls;
        float _e1422 = shd;
        c_24 = ((vec3(0.62) * (((clamp(dot(n_21, _e1392), 0.0, 1.0) * _e1395) * 1.05) + (((0.16 * _e1399) * _e1402) * (0.6 + (0.4 * n_21.y))))) + ((vec3(0.25) * pow(clamp(dot(n_21, normalize((_e1414 - rd_24))), 0.0, 1.0), 40.0)) * _e1422));
        float _e1426 = s_10;
        out_3.t = _e1426;
        out_3.op = _e15.k;
        vec3 _e1430 = c_24;
        float _e1432 = out_3.op;
        out_3.c = (_e1430 * _e1432);
        HdHit _e1434 = out_3;
        return _e1434;
    }
    op_2 = (1.0 - smoothstep(0.6, 1.0, fade_4));
    vec3 _e1440 = c_24;
    c_24 = (_e1440 * mix(1.0, 0.04, smoothstep(0.0, 0.8, fade_4)));
    float _e1449 = s_10;
    out_3.t = _e1449;
    float _e1451 = op_2;
    out_3.op = (_e1451 * _e15.k);
    float _e1454 = s_10;
    float hz_1 = (1.0 - exp((-(_e1454) / 2600.0)));
    vec3 _e1462 = c_24;
    float _e1467 = dkm;
    float _e1475 = out_3.op;
    out_3.c = (mix(_e1462, (skyl_3 * 0.9), ((hz_1 * 0.55) * (1.0 - (0.75 * _e1467)))) * _e1475);
    HdHit _e1477 = out_3;
    return _e1477;
}

float hd_land(vec2 xz) {
    vec2 f_32 = clamp(((xz / vec2(16.0)) + vec2(23.5)), vec2(0.0), vec2(46.999));
    uvec2 i_78 = uvec2(floor(f_32));
    vec2 u_36 = (f_32 - floor(f_32));
    uint b_52 = ((3112u + (i_78.y * 48u)) + i_78.x);
    float _e23 = sb_w(b_52);
    float _e26 = sb_w((b_52 + 1u));
    float _e31 = sb_w((b_52 + 48u));
    float _e34 = sb_w((b_52 + 49u));
    return mix(mix(_e23, _e26, u_36.x), mix(_e31, _e34, u_36.x), u_36.y);
}

float hd_dome(vec3 p_41) {
    float hmax = 0.0;
    uint c_25 = 0u;
    vec3 b_53 = floor((p_41 - vec3(0.5)));
    bool loop_init_54 = true;
    while(true) {
        if (!loop_init_54) {
            uint _e83 = c_25;
            c_25 = (_e83 + 1u);
        }
        loop_init_54 = false;
        uint _e9 = c_25;
        if ((_e9 < 8u)) {
        } else {
            break;
        }
        {
            uint _e12 = c_25;
            uint _e16 = c_25;
            uint _e22 = c_25;
            vec3 cell_10 = (b_53 + vec3(float((_e12 & 1u)), float(((_e16 >> 1u) & 1u)), float((_e22 >> 2u))));
            uvec3 q_44 = uvec3(ivec3(cell_10));
            uint _e35 = pcg((q_44.z + 119u));
            uint _e37 = pcg((q_44.y ^ _e35));
            uint _e39 = pcg((q_44.x ^ _e37));
            vec3 jit_2 = ((vec3(float((_e39 & 1023u)), float(((_e39 >> 10u) & 1023u)), float(((_e39 >> 20u) & 1023u))) * 0.00068426196) + vec3(0.15));
            uint _e59 = pcg(_e39);
            float sz_3 = (0.7 + ((0.55 * float((_e59 & 1023u))) / 1023.0));
            vec3 e_20 = ((cell_10 + jit_2) - p_41);
            float _e71 = hmax;
            hmax = max(_e71, (sz_3 * sqrt(clamp((1.0 - ((dot(e_20, e_20) * 1.7) / (sz_3 * sz_3))), 0.0, 1.0))));
        }
    }
    float _e86 = hmax;
    return _e86;
}

HdDustK hd_dust_k(float t_45) {
    float a_53 = ((t_45 - HD_PRESS) - 0.02);
    float rc_3 = ((56.0 + (48.0 * (1.0 - exp((-(a_53) / 1.5))))) + (3.0 * a_53));
    float hc_2 = ((18.0 + (32.0 * (1.0 - exp((-(a_53) / 0.8))))) + (3.5 * a_53));
    float th_6 = ((18.0 + (14.0 * (1.0 - exp((-(a_53) / 1.6))))) + (1.5 * a_53));
    float rf_1 = (70.0 + (450.0 * (1.0 - exp((-(a_53) / 2.6)))));
    float hf = ((12.0 + (60.0 * exp((-(a_53) / 2.6)))) * smoothstep(0.0, 0.35, a_53));
    float fade_5 = (smoothstep(0.0, 0.12, a_53) * (1.0 - smoothstep(4.5, 12.5, a_53)));
    float _e76 = sb_w(HD);
    float _e78 = sb_w(24577u);
    float _e81 = sb_w(24581u);
    return HdDustK(vec2(_e76, _e78), _e81, a_53, rc_3, hc_2, th_6, rf_1, hf, fade_5);
}

vec2 hd_dust_at(vec3 p_42, HdDustK k_42, float glint_1, bool fine) {
    float den = 0.0;
    float dp = 0.0;
    float sd_1 = 0.0;
    bool local_152 = false;
    bool local_153 = false;
    float b_21 = 0.45;
    vec2 q_45 = (p_42.xz - k_42.s);
    float r_30 = length(q_45);
    float h_15 = (p_42.y - glint_1);
    if ((h_15 < -3.0)) {
        return vec2(0.0);
    }
    float ang_12 = atan(q_45.y, q_45.x);
    float roll_1 = (k_42.a * 0.8);
    vec2 tc_6 = vec2((r_30 - k_42.rc), (((p_42.y - k_42.g) - k_42.hc) * 0.8));
    float dt_7 = length(tc_6);
    if ((dt_7 < (k_42.th + 34.0))) {
        vec2 tr_10 = vec2(((tc_6.x * cos(roll_1)) + (tc_6.y * sin(roll_1))), ((tc_6.y * cos(roll_1)) - (tc_6.x * sin(roll_1))));
        vec3 dq_4 = ((vec3((ang_12 * k_42.rc), tr_10.x, tr_10.y) / vec3((19.0 + (3.0 * min(k_42.a, 3.0))))) + vec3(0.0, 0.0, (-0.3 * k_42.a)));
        float _e79 = gnoise2_(vec2((ang_12 * 2.4), 3.1));
        float jet = (_e79 - 0.5);
        float _e94 = hd_dome(dq_4);
        sd_1 = (((dt_7 - (k_42.th * (1.0 + ((0.5 * jet) * smoothstep(-10.0, 30.0, tc_6.y))))) - (24.0 * (_e94 - 0.45))) + (5.0 * max((k_42.a - 2.0), 0.0)));
        if (fine) {
            float _e111 = sd_1;
            local_152 = (_e111 < 8.0);
        } else {
            local_152 = false;
        }
        bool _e115 = local_152;
        if (_e115) {
            float _e116 = sd_1;
            float _e124 = hd_dome(((dq_4 * 2.6) + vec3(5.1, 2.3, 7.7)));
            sd_1 = (_e116 - (7.0 * (_e124 - 0.45)));
        }
        float _e130 = sd_1;
        den = ((((smoothstep(2.0, -3.0, _e130) * 0.16) * (1.0 - (0.5 * smoothstep(20.0, 140.0, h_15)))) * exp((-(k_42.a) / 5.5))) * smoothstep(0.3, 0.75, (r_30 / k_42.rc)));
        float _e156 = sd_1;
        dp = max(-(_e156), 0.0);
    }
    float _e168 = gnoise2_(vec2(((ang_12 * 2.6) + 1.7), (0.3 * k_42.a)));
    float lobe = (_e168 - 0.5);
    float _e180 = gnoise3_(((p_42 * 0.025) + vec3(0.0, (-0.25 * k_42.a), 9.0)));
    float H_4 = ((k_42.hf * (0.55 + (0.9 * _e180))) * (1.0 + (0.7 * lobe)));
    float sb_1 = (((k_42.rf * (1.0 + (0.13 * lobe))) - r_30) + (0.15 * min(h_15, H_4)));
    if ((sb_1 > -40.0)) {
        local_153 = (r_30 > 40.0);
    } else {
        local_153 = false;
    }
    bool _e210 = local_153;
    if (_e210) {
        if (fine) {
            float ro2_ = (k_42.a * 0.55);
            vec2 c_56 = vec2((sb_1 - (0.55 * H_4)), (h_15 - (0.45 * H_4)));
            vec2 tq_2 = vec2(((c_56.x * cos(ro2_)) - (c_56.y * sin(ro2_))), ((c_56.x * sin(ro2_)) + (c_56.y * cos(ro2_))));
            float _e247 = hd_dome((vec3((ang_12 * r_30), tq_2) / vec3((10.0 + (0.25 * k_42.hf)))));
            b_21 = _e247;
        }
        float eh_1 = ((0.55 * H_4) - length(vec2((sb_1 - (0.55 * H_4)), (h_15 - (0.45 * H_4)))));
        float eb = min((((0.7 * H_4) * mix(1.0, 0.55, smoothstep(H_4, (3.5 * H_4), sb_1))) - h_15), (sb_1 - (0.55 * H_4)));
        float _e276 = b_21;
        float e_21 = (max(eh_1, eb) + ((0.4 * H_4) * (_e276 - 0.45)));
        float body = ((((0.18 * exp((-(k_42.a) / 5.0))) * (1.0 - (0.8 * smoothstep(100.0, 420.0, r_30)))) * exp((-(max((sb_1 - (1.3 * H_4)), 0.0)) / ((0.5 * H_4) + 8.0)))) + (0.0035 * smoothstep(0.3, 0.7, _e180)));
        float w_28 = (smoothstep(-4.0, 5.0, e_21) * body);
        float _e319 = den;
        den = (_e319 + w_28);
        float _e321 = dp;
        float _e324 = den;
        dp = ((w_28 > (_e324 - w_28)) ? max(e_21, 0.0) : _e321);
    }
    float _e328 = den;
    float _e331 = dp;
    return vec2((_e328 * k_42.fade), _e331);
}

vec4 hd_dust(vec3 ro_19, vec3 rd_25, float far_11, float t_46, vec2 px_6, vec3 sunc_14, vec3 amb_14, vec3 L_11) {
    bool local_154 = false;
    bool local_155 = false;
    vec3 acc_6 = vec3(0.0);
    float tr_6 = 1.0;
    float dt_1 = 0.0;
    float s_11 = 0.0;
    int m_12 = 0;
    bool local_156 = false;
    float _e9 = sb_w(24582u);
    if (!((_e9 < 1.0))) {
        local_154 = (t_46 < HD_PRESS);
    } else {
        local_154 = true;
    }
    bool _e18 = local_154;
    if (!(_e18)) {
        local_155 = (t_46 > 51.5);
    } else {
        local_155 = true;
    }
    bool _e25 = local_155;
    if (_e25) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    HdDustK _e31 = hd_dust_k(t_46);
    float R_5 = max(((_e31.rf * 1.15) + 40.0), ((_e31.rc + _e31.th) + 60.0));
    vec3 lo_9 = vec3((_e31.s.x - R_5), (_e31.g - 50.0), (_e31.s.y - R_5));
    vec3 hi_7 = vec3((_e31.s.x + R_5), (((_e31.g + _e31.hc) + _e31.th) + 70.0), (_e31.s.y + R_5));
    vec3 inv_7 = (vec3(1.0) / mix(rd_25, vec3(1e-6), lessThan(abs(rd_25), vec3(1e-6))));
    vec3 ta_9 = ((lo_9 - ro_19) * inv_7);
    vec3 tb_7 = ((hi_7 - ro_19) * inv_7);
    float t0_11 = max(max(max(min(ta_9.x, tb_7.x), min(ta_9.y, tb_7.y)), min(ta_9.z, tb_7.z)), 0.0);
    float t1_9 = min(min(min(max(ta_9.x, tb_7.x), max(ta_9.y, tb_7.y)), max(ta_9.z, tb_7.z)), far_11);
    if ((t1_9 <= t0_11)) {
        return vec4(0.0, 0.0, 0.0, 1.0);
    }
    float dt0_1 = clamp(((t1_9 - t0_11) / 44.0), 1.8, 6.5);
    dt_1 = dt0_1;
    float _e124 = dt_1;
    float _e125 = ign(px_6);
    s_11 = (t0_11 + (_e124 * _e125));
    bool loop_init_55 = true;
    while(true) {
        if (!loop_init_55) {
            int _e255 = m_12;
            m_12 = (_e255 + 1);
        }
        loop_init_55 = false;
        int _e131 = m_12;
        if ((_e131 < 56)) {
        } else {
            break;
        }
        {
            float _e134 = s_11;
            if (!((_e134 > t1_9))) {
                float _e139 = tr_6;
                local_156 = (_e139 < 0.02);
            } else {
                local_156 = true;
            }
            bool _e143 = local_156;
            if (_e143) {
                break;
            }
            float _e144 = s_11;
            vec3 p_55 = (ro_19 + (rd_25 * _e144));
            float _e148 = hd_land(p_55.xz);
            float _e149 = s_11;
            vec2 _e152 = hd_dust_at(p_55, _e31, _e148, (_e149 < 700.0));
            float _e154 = s_11;
            float den_7 = (_e152.x * (0.3 + (0.7 * smoothstep(0.0, 30.0, _e154))));
            float _e163 = dt_1;
            dt_1 = ((den_7 > 0.002) ? dt0_1 : min((_e163 * 1.4), (dt0_1 * 2.0)));
            if ((den_7 > 0.002)) {
                vec2 _e178 = hd_dust_at((p_55 + (L_11 * 16.0)), _e31, _e148, false);
                float sh_3 = exp((-(_e178.x) * 18.0));
                float hy_3 = clamp(((p_55.y - _e148) / 70.0), 0.0, 1.0);
                float _e192 = gnoise2_((p_55.xz * 0.02));
                vec3 base_6 = mix(mix(vec3(0.12, 0.1, 0.085), vec3(0.36, 0.31, 0.25), hy_3), mix(vec3(0.1, 0.095, 0.09), vec3(0.37, 0.35, 0.33), hy_3), _e192);
                float fold_2 = exp((-(_e152.y) / 14.0));
                vec3 lit_6 = (base_6 * (((sunc_14 * (0.16 + (0.84 * sh_3))) * (0.45 + (0.55 * fold_2))) + ((amb_14 * (0.4 + (0.3 * hy_3))) * (0.7 + (0.3 * fold_2)))));
                float _e240 = dt_1;
                float ab_6 = exp((-(den_7) * _e240));
                vec3 _e243 = acc_6;
                float _e244 = tr_6;
                acc_6 = (_e243 + ((_e244 * (1.0 - ab_6)) * lit_6));
                float _e250 = tr_6;
                tr_6 = (_e250 * ab_6);
            }
            float _e252 = s_11;
            float _e253 = dt_1;
            s_11 = (_e252 + _e253);
        }
    }
    vec3 _e258 = acc_6;
    float _e259 = tr_6;
    return vec4(_e258, _e259);
}

vec4 hd_shock(vec3 ro_20, vec3 rd_26, float far_12, float t_47, vec2 px_7, float hide, vec3 sunc_15, vec3 amb_15) {
    vec3 acc_7 = vec3(0.0);
    float tr_7 = 1.0;
    bool local_157 = false;
    bool local_158 = false;
    int sg_1 = 0;
    bool local_159 = false;
    int m_13 = 0;
    bool local_160 = false;
    bool local_161 = false;
    bool local_162 = false;
    bool local_163 = false;
    float a_54 = (t_47 - HD_PRESS);
    float _e16 = sb_w(24582u);
    if (!((_e16 < 1.0))) {
        local_157 = (a_54 < 0.0);
    } else {
        local_157 = true;
    }
    bool _e25 = local_157;
    if (!(_e25)) {
        local_158 = (a_54 > 6.0);
    } else {
        local_158 = true;
    }
    bool _e32 = local_158;
    if (_e32) {
        vec3 _e33 = acc_7;
        float _e34 = tr_7;
        return vec4(_e33, _e34);
    }
    float _e37 = sb_w(HD);
    float _e39 = sb_w(24581u);
    float _e41 = sb_w(24577u);
    vec3 f_33 = vec3(_e37, _e39, _e41);
    vec3 o_18 = (ro_20 - f_33);
    float rs_5 = ((343.0 * a_54) + (30.0 * (1.0 - exp((-(a_54) / 0.08)))));
    float k_57 = (smoothstep(0.0, 0.04, a_54) * exp((-(a_54) / 1.7)));
    float rc_4 = length(o_18.xz);
    float A2_ = max(dot(rd_26.xz, rd_26.xz), 1e-6);
    float B2_ = dot(o_18.xz, rd_26.xz);
    float Ro = ((rs_5 * 1.05) + 8.0);
    float dout = ((B2_ * B2_) - (A2_ * ((rc_4 * rc_4) - (Ro * Ro))));
    float ri_1 = max((rs_5 - 45.0), 0.0);
    float si = sqrt(max(((B2_ * B2_) - (A2_ * ((rc_4 * rc_4) - (ri_1 * ri_1)))), 0.0));
    float ry_1 = ((abs(rd_26.y) < 1e-6) ? 1e-6 : rd_26.y);
    float ya_2 = ((-40.0 - o_18.y) / ry_1);
    float yb_1 = ((70.0 - o_18.y) / ry_1);
    float _e111 = ign(px_7);
    bool loop_init_56 = true;
    while(true) {
        if (!loop_init_56) {
            int _e356 = sg_1;
            sg_1 = (_e356 + 1);
        }
        loop_init_56 = false;
        int _e114 = sg_1;
        if ((_e114 < 2)) {
            local_159 = (dout > 0.0);
        } else {
            local_159 = false;
        }
        bool _e122 = local_159;
        if (_e122) {
        } else {
            break;
        }
        {
            int _e124 = sg_1;
            float sq_3 = (sqrt(dout) * ((_e124 == 1) ? 1.0 : -1.0));
            int _e135 = sg_1;
            float sa = max(max((((_e135 == 0) ? (-(B2_) + sq_3) : (-(B2_) + si)) / A2_), min(ya_2, yb_1)), 0.0);
            int _e148 = sg_1;
            float sb_2 = min(min((((_e148 == 1) ? (-(B2_) + sq_3) : (-(B2_) - si)) / A2_), max(ya_2, yb_1)), far_12);
            float dt_8 = ((sb_2 - sa) / 6.0);
            m_13 = 0;
            bool loop_init_57 = true;
            while(true) {
                if (!loop_init_57) {
                    int _e353 = m_13;
                    m_13 = (_e353 + 1);
                }
                loop_init_57 = false;
                int _e161 = m_13;
                if ((_e161 < 6)) {
                    local_160 = (sb_2 > sa);
                } else {
                    local_160 = false;
                }
                bool _e168 = local_160;
                if (_e168) {
                    float _e171 = tr_7;
                    local_161 = (_e171 > 0.03);
                } else {
                    local_161 = false;
                }
                bool _e175 = local_161;
                if (_e175) {
                } else {
                    break;
                }
                {
                    int _e176 = m_13;
                    vec3 p_56 = (o_18 + (rd_26 * (sa + (dt_8 * (float(_e176) + _e111)))));
                    float r_31 = length(p_56.xz);
                    float _e191 = hd_land((p_56.xz + f_33.xz));
                    float h_16 = ((p_56.y + f_33.y) - _e191);
                    float _e200 = gnoise2_(((p_56.xz * (3.5 / r_31)) + vec2(1.3)));
                    float x0_3 = ((rs_5 * (1.0 + (0.1 * (_e200 - 0.5)))) - r_31);
                    if (!((h_16 > 50.0))) {
                        local_162 = (x0_3 < -9.0);
                    } else {
                        local_162 = true;
                    }
                    bool _e217 = local_162;
                    if (!(_e217)) {
                        local_163 = (x0_3 > 60.0);
                    } else {
                        local_163 = true;
                    }
                    bool _e224 = local_163;
                    if (_e224) {
                        continue;
                    }
                    float _e236 = gnoise3_(((p_56 * vec3(0.07, 0.14, 0.07)) + vec3(0.0, (-1.5 * a_54), 3.0)));
                    float x_21 = (x0_3 + (12.0 * (_e236 - 0.5)));
                    float _e250 = gnoise2_(((p_56.xz / vec2(25.0)) + vec2((0.8 * a_54))));
                    float top_4 = ((9.0 + (30.0 * exp((-(a_54) / 1.3)))) * (0.3 + (1.4 * _e250)));
                    float den_8 = ((((((((0.9 * k_57) * smoothstep(-3.0, 1.0, x_21)) * exp((-(max(x_21, 0.0)) / (12.0 + (0.05 * r_31))))) * smoothstep(top_4, (0.3 * top_4), h_16)) * smoothstep(-3.0, 0.0, h_16)) * clamp((((1.6 * _e236) + (0.5 * _e250)) - 0.2), 0.0, 1.0)) * smoothstep(0.1, 0.5, (_e200 + (0.3 * _e250)))) * smoothstep(40.0, 90.0, r_31));
                    int _e313 = sg_1;
                    float al_3 = ((1.0 - exp((-(den_8) * dt_8))) * ((_e313 == 0) ? 1.0 : hide));
                    float hy_4 = clamp((((0.7 * h_16) / top_4) + (0.3 * _e236)), 0.0, 1.0);
                    vec3 _e326 = acc_7;
                    float _e327 = tr_7;
                    acc_7 = (_e326 + (((_e327 * al_3) * mix(vec3(0.16, 0.14, 0.12), vec3(0.56, 0.5, 0.42), hy_4)) * ((sunc_15 * (0.5 + (0.4 * hy_4))) + (amb_15 * 0.75))));
                    float _e349 = tr_7;
                    tr_7 = (_e349 * (1.0 - al_3));
                }
            }
        }
    }
    float tau_2 = (a_54 - (max((rc_4 - 30.0), 0.0) / 343.0));
    float _e383 = hd_land(ro_20.xz);
    float E = (((((0.6 * smoothstep(-0.05, 0.05, tau_2)) * exp((-(max(tau_2, 0.0)) / 0.8))) * k_57) * smoothstep(40.0, 8.0, ((o_18.y + f_33.y) - _e383))) * smoothstep(60.0, 120.0, rc_4));
    vec3 _e393 = acc_7;
    float _e394 = tr_7;
    acc_7 = (_e393 + (((_e394 * E) * vec3(0.5, 0.46, 0.4)) * ((sunc_15 * 0.6) + (amb_15 * 0.8))));
    float _e408 = tr_7;
    tr_7 = (_e408 * (1.0 - E));
    vec3 _e412 = acc_7;
    float _e413 = tr_7;
    return vec4(_e412, _e413);
}

vec3 hd_over(vec3 behind, HdHit h_4) {
    return ((behind * (1.0 - h_4.op)) + h_4.c);
}

vec3 hd_lens(vec3 col_4, vec3 ro_21, float t_48, vec2 pxy, vec3 lit_1) {
    bool local_164 = false;
    bool local_165 = false;
    float keep = 1.0;
    float shine = 0.0;
    uint i_55 = 0u;
    bool local_166 = false;
    uint j_4 = 0u;
    bool local_167 = false;
    float a_55 = (t_48 - HD_PRESS);
    float _e9 = sb_w(HD);
    float _e11 = sb_w(24577u);
    float rc_5 = length((ro_21.xz - vec2(_e9, _e11)));
    float tau_3 = (a_55 - (max((rc_5 - 30.0), 0.0) / 343.0));
    float _e24 = hd_land(ro_21.xz);
    float vis_4 = ((smoothstep(40.0, 8.0, (ro_21.y - _e24)) * smoothstep(1400.0, 500.0, rc_5)) * smoothstep(60.0, 140.0, rc_5));
    float _e38 = sb_w(24582u);
    if (!((_e38 < 1.0))) {
        local_164 = (vis_4 <= 0.0);
    } else {
        local_164 = true;
    }
    bool _e47 = local_164;
    if (!(_e47)) {
        local_165 = (tau_3 < 0.2);
    } else {
        local_165 = true;
    }
    bool _e54 = local_165;
    if (_e54) {
        return col_4;
    }
    vec4 _e57 = _group_0_binding_4_fs.resolution;
    vec2 res = _e57.xy;
    float _e59 = seed_v();
    uint s_33 = uint(_e59);
    bool loop_init_58 = true;
    while(true) {
        if (!loop_init_58) {
            uint _e311 = i_55;
            i_55 = (_e311 + 1u);
        }
        loop_init_58 = false;
        uint _e67 = i_55;
        if ((_e67 < 14u)) {
        } else {
            break;
        }
        {
            uint _e72 = i_55;
            float _e74 = mh(_e72, s_33, 976u);
            float age_2 = ((tau_3 - 0.25) - (1.4 * _e74));
            uint _e78 = i_55;
            float _e80 = mh(_e78, s_33, 977u);
            uint _e85 = i_55;
            float _e87 = mh(_e85, s_33, 978u);
            vec2 c_57 = (vec2((0.03 + (0.94 * _e80)), (0.02 + (0.4 * pow(_e87, 1.3)))) * res);
            uint _e96 = i_55;
            float _e98 = mh(_e96, s_33, 979u);
            float r_32 = ((0.011 + (0.026 * pow(_e98, 0.8))) * res.y);
            vec2 d0_1 = (pxy - c_57);
            if (!((age_2 <= 0.0))) {
                local_166 = (dot(d0_1, d0_1) > ((16.0 * r_32) * r_32));
            } else {
                local_166 = true;
            }
            bool _e119 = local_166;
            if (_e119) {
                continue;
            }
            uint _e123 = i_55;
            float _e125 = mh(_e123, s_33, 980u);
            float life = (smoothstep(0.0, 0.08, age_2) * (1.0 - smoothstep(5.0, 10.0, (age_2 + (3.0 * _e125)))));
            j_4 = 0u;
            bool loop_init_59 = true;
            while(true) {
                if (!loop_init_59) {
                    uint _e308 = j_4;
                    j_4 = (_e308 + 1u);
                }
                loop_init_59 = false;
                uint _e137 = j_4;
                if ((_e137 < 4u)) {
                } else {
                    break;
                }
                {
                    uint _e140 = i_55;
                    uint _e143 = j_4;
                    uint k2_ = ((_e140 * 7u) + _e143);
                    uint _e145 = j_4;
                    if ((_e145 > 0u)) {
                        float _e151 = mh(k2_, s_33, 992u);
                        local_167 = (_e151 > 0.3);
                    } else {
                        local_167 = false;
                    }
                    bool _e155 = local_167;
                    if (_e155) {
                        continue;
                    }
                    float _e157 = mh(k2_, s_33, 993u);
                    uint _e163 = j_4;
                    float rj = ((_e163 == 0u) ? r_32 : (r_32 * (0.22 + (0.3 * _e157))));
                    float _e169 = mh(k2_, s_33, 994u);
                    float ang_13 = (TAU * _e169);
                    float _e176 = mh(k2_, s_33, 995u);
                    uint _e183 = j_4;
                    vec2 dj = (pxy - ((_e183 == 0u) ? c_57 : (c_57 + ((vec2(cos(ang_13), sin(ang_13)) * r_32) * (1.4 + (0.9 * _e176))))));
                    float _e190 = mh(k2_, s_33, 996u);
                    float rot_1 = (TAU * _e190);
                    float _e203 = mh(k2_, s_33, 997u);
                    float stretch_1 = (1.0 + ((mix(0.4, 0.06, smoothstep(0.012, 0.03, (rj / res.y))) * 2.0) * _e203));
                    vec2 e_22 = vec2((((dj.x * cos(rot_1)) + (dj.y * sin(rot_1))) / stretch_1), ((dj.y * cos(rot_1)) - (dj.x * sin(rot_1))));
                    float th_7 = atan(e_22.y, e_22.x);
                    float _e228 = mh(k2_, s_33, 998u);
                    float ph_2 = (TAU * _e228);
                    float q_46 = ((length(e_22) / rj) * ((1.0 + (0.05 * sin(((3.0 * th_7) + ph_2)))) + (0.035 * sin(((5.0 * th_7) - (2.0 * ph_2))))));
                    if ((q_46 >= 1.4)) {
                        continue;
                    }
                    float body_1 = (1.0 - smoothstep(0.3, 1.38, q_46));
                    float _e258 = mh(k2_, s_33, 999u);
                    uint _e265 = j_4;
                    float op_3 = (((0.14 + (0.34 * pow(_e258, 0.7))) * ((_e265 == 0u) ? 1.0 : 0.85)) * life);
                    float _e273 = keep;
                    float _e289 = gnoise3_(vec3((e_22 / vec2((0.8 * rj))), float((k2_ % 97u))));
                    keep = (_e273 * (1.0 - (((body_1 * mix(0.9, 1.15, smoothstep(0.1, 0.8, q_46))) * (0.94 + (0.12 * _e289))) * op_3)));
                    float _e299 = shine;
                    shine = (_e299 + ((body_1 * smoothstep(0.3, -0.9, (dj.y / rj))) * op_3));
                }
            }
        }
    }
    float _e314 = keep;
    float _e325 = shine;
    return ((col_4 * mix(1.0, _e314, vis_4)) + ((((vec3(0.42, 0.38, 0.33) * lit_1) * 0.4) * min(_e325, 1.0)) * vis_4));
}

SbOut skybreak(StageIn in_3, uint stage_given, vec4 up_1, vec2 up_e) {
    vec2 uv_9 = vec2(0.0);
    float d_14 = 0.0;
    vec3 col_5 = vec3(0.0);
    vec3 skyl_4 = vec3(0.0);
    float nsk = 1.0;
    int s_12 = 0;
    float near_t = 0.0;
    HdHit hd = HdHit(1000000000.0, 0.0, vec3(0.0));
    bool local_168 = false;
    vec3 pane_c = vec3(0.0);
    bool pane_hit = false;
    float dust_far = 0.0;
    bool local_169 = false;
    int i_56 = 0;
    bool local_170 = false;
    bool local_171 = false;
    bool local_172 = false;
    vec3 ln = vec3(0.0);
    float best_4 = 0.0;
    int k_43 = 0;
    vec3 c_26 = vec3(0.0);
    bool local_173 = false;
    bool local_174 = false;
    bool local_175 = false;
    bool local_176 = false;
    float tt_1 = 0.0;
    vec3 cell_4 = vec3(0.0);
    vec3 tmax = vec3(0.0);
    int face_2 = 0;
    bool found = false;
    int m_14 = 0;
    bool local_177 = false;
    bool local_178 = false;
    bool local_179 = false;
    bool local_180 = false;
    bool local_181 = false;
    bool local_182 = false;
    vec3 nrm = vec3(0.0);
    bool local_183 = false;
    bool local_184 = false;
    vec3 c_27 = vec3(0.0);
    bool local_185 = false;
    bool local_186 = false;
    int f_16 = 0;
    bool local_187 = false;
    bool local_188 = false;
    bool local_189 = false;
    bool local_190 = false;
    bool local_191 = false;
    bool local_192 = false;
    vec3 c_28 = vec3(0.0);
    bool local_193 = false;
    int i_57 = 0;
    bool local_194 = false;
    bool local_195 = false;
    bool local_196 = false;
    int j_5 = 0;
    bool local_197 = false;
    bool local_198 = false;
    vec3 ln_1 = vec3(0.0);
    bool local_199 = false;
    bool local_200 = false;
    bool local_201 = false;
    bool local_202 = false;
    bool local_203 = false;
    vec3 sky_c = vec3(0.0);
    bool local_204 = false;
    bool local_205 = false;
    bool local_206 = false;
    bool local_207 = false;
    bool local_208 = false;
    bool local_209 = false;
    float ring = 0.0;
    bool local_210 = false;
    bool local_211 = false;
    ivec2 cell_5 = ivec2(0);
    ivec2 nb = ivec2(0);
    bool local_212 = false;
    bool local_213 = false;
    float open = 0.0;
    float onb = 0.0;
    bool local_214 = false;
    vec3 glass = vec3(0.0);
    bool local_215 = false;
    vec2 duv = vec2(0.0);
    bool local_216 = false;
    vec3 vo = vec3(0.0);
    bool local_217 = false;
    bool local_218 = false;
    bool local_219 = false;
    bool local_220 = false;
    bool local_221 = false;
    bool local_222 = false;
    bool local_223 = false;
    bool local_224 = false;
    bool local_225 = false;
    bool local_226 = false;
    bool local_227 = false;
    int i_58 = 0;
    bool local_228 = false;
    vec4 dust = vec4(0.0, 0.0, 0.0, 1.0);
    bool local_229 = false;
    bool local_230 = false;
    float flash = 0.0;
    int i_59 = 0;
    bool local_231 = false;
    bool local_232 = false;
    uv_9 = in_3.uv;
    float _e6 = now();
    vec4 _e9 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e9.xyz;
    float _e14 = _group_0_binding_4_fs.view_params.w;
    float _e18 = _group_0_binding_4_fs.resolution.y;
    float px_a_4 = (_e14 / _e18);
    vec2 _e20 = anchor_xz();
    float _e21 = block_y();
    float gy_2 = (_e21 + 1.0);
    vec3 C_1 = (vec3(_e20.x, gy_2, _e20.y) - cam_6);
    vec4 _e30 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = _e30.xyz;
    float day_4 = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    float sun_up = smoothstep(-0.12, 0.06, sun_2.y);
    float warm = ((1.0 - smoothstep(0.02, 0.4, sun_2.y)) * smoothstep(-0.2, -0.02, sun_2.y));
    float moon = smoothstep(-0.02, -0.2, sun_2.y);
    vec3 L_12 = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    uint _e68 = md_len();
    bool have = (_e68 > 2504u);
    if (false) {
        vec4 _e76 = _group_0_binding_4_fs.resolution;
        ivec2 full = ivec2(_e76.xy);
        ivec2 q_47 = (ivec2(floor(in_3.position.xy)) * 2);
        ivec2 q1_3 = min((q_47 + ivec2(1)), (full - ivec2(1)));
        vec4 _e98 = _group_0_binding_4_fs.resolution;
        float _e101 = depth_at(((vec2(q_47) + vec2(0.5)) * _e98.zw));
        vec4 _e112 = _group_0_binding_4_fs.resolution;
        float _e115 = depth_at(((vec2(float(q1_3.x), float(q_47.y)) + vec2(0.5)) * _e112.zw));
        vec4 _e126 = _group_0_binding_4_fs.resolution;
        float _e129 = depth_at(((vec2(float(q_47.x), float(q1_3.y)) + vec2(0.5)) * _e126.zw));
        vec4 _e136 = _group_0_binding_4_fs.resolution;
        float _e139 = depth_at(((vec2(q1_3) + vec2(0.5)) * _e136.zw));
        ivec2 hq_2 = ivec2(floor(in_3.position.xy));
        d_14 = ((((hq_2.x + hq_2.y) & 1) == 0) ? max(max(_e101, _e115), max(_e129, _e139)) : min(min(_e101, _e115), min(_e129, _e139)));
        vec4 _e164 = _group_0_binding_4_fs.resolution;
        uv_9 = ((vec2(q_47) + vec2(1.0)) * _e164.zw);
    } else {
        vec2 _e167 = uv_9;
        float _e168 = depth_at(_e167);
        d_14 = _e168;
    }
    float _e169 = d_14;
    bool _e170 = is_sky(_e169);
    vec2 _e171 = uv_9;
    float _e172 = d_14;
    vec3 _e175 = world_offset(_e171, (_e170 ? 0.5 : _e172));
    float scene_len_4 = (!(_e170) ? length(_e175) : 1000000000.0);
    vec2 _e180 = uv_9;
    vec3 _e182 = world_offset(_e180, RAY_DEPTH);
    vec3 rd_27 = normalize(_e182);
    vec2 _e186 = uv_9;
    vec4 _e188 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e186)), 0.0);
    vec3 _e190 = srgb_to_linear(_e188.xyz);
    col_5 = _e190;
    vec3 ro_23 = -(C_1);
    vec4 _e195 = _group_0_binding_4_fs.sky_color;
    vec3 _e197 = srgb_to_linear(_e195.xyz);
    skyl_4 = _e197;
    bool loop_init_60 = true;
    while(true) {
        if (!loop_init_60) {
            int _e227 = s_12;
            s_12 = (_e227 + 1);
        }
        loop_init_60 = false;
        int _e203 = s_12;
        if ((_e203 < 3)) {
        } else {
            break;
        }
        {
            int _e206 = s_12;
            vec2 su = vec2((0.2 + (0.3 * float(_e206))), 0.04);
            float _e214 = depth_at(su);
            bool _e215 = is_sky(_e214);
            if (_e215) {
                vec3 _e216 = skyl_4;
                vec4 _e220 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(su)), 0.0);
                vec3 _e222 = srgb_to_linear(_e220.xyz);
                skyl_4 = (_e216 + _e222);
                float _e224 = nsk;
                nsk = (_e224 + 1.0);
            }
        }
    }
    vec3 _e230 = skyl_4;
    float _e231 = nsk;
    skyl_4 = (_e230 / vec3(_e231));
    vec3 _e234 = skyl_4;
    float nk_3 = clamp((0.06 + (2.2 * dot(_e234, vec3(0.2126, 0.7152, 0.0722)))), 0.1, 1.0);
    vec3 _e251 = skyl_4;
    vec3 amb_16 = mix(vec3(0.03, 0.035, 0.05), ((_e251 * 0.85) + vec3(0.04)), day_4);
    vec3 sunc_16 = ((mix(vec3(1.35, 1.24, 1.06), mix(vec3(1.5, 0.68, 0.3), vec3(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun_2.y)), warm) * sun_up) + (vec3(0.07, 0.09, 0.14) * moon));
    float fade_all = (1.0 - smoothstep(47.0, SB_LEN, _e6));
    float heal = smoothstep(SB_HEAL, SB_HEALED, _e6);
    vec3 look = (C_1 + vec3(0.0, 560.0, 0.0));
    near_t = scene_len_4;
    if (have) {
        local_168 = true;
    } else {
        local_168 = false;
    }
    bool _e307 = local_168;
    if (_e307) {
        vec3 _e308 = skyl_4;
        HdHit _e309 = hd_trace(ro_23, rd_27, _e6, px_a_4, scene_len_4, sunc_16, L_12, _e308, amb_16);
        hd = _e309;
        float _e311 = hd.op;
        if ((_e311 > 0.985)) {
            float _e314 = near_t;
            float _e316 = hd.t;
            near_t = min(_e314, _e316);
        }
    }
    dust_far = scene_len_4;
    if (have) {
        local_169 = true;
    } else {
        local_169 = false;
    }
    bool _e328 = local_169;
    if (_e328) {
        float _e330 = sb_w(0u);
        int n_22 = int(_e330);
        bool loop_init_61 = true;
        while(true) {
            if (!loop_init_61) {
                int _e1097 = i_56;
                i_56 = (_e1097 + 1);
            }
            loop_init_61 = false;
            int _e334 = i_56;
            if ((_e334 < SB_NS)) {
            } else {
                break;
            }
            {
                int _e337 = i_56;
                if ((_e337 >= n_22)) {
                    break;
                }
                int _e339 = i_56;
                SbPose _e340 = sb_pose(_e339, _e6);
                if (!((_e340.st == 0))) {
                    local_170 = (_e340.st == 3);
                } else {
                    local_170 = true;
                }
                bool _e351 = local_170;
                if (_e351) {
                    continue;
                }
                int _e353 = i_56;
                uint b_54 = (SB_SH + (uint(_e353) * SB_SW));
                float _e360 = sb_w((b_54 + 9u));
                vec3 _e364 = sb_qinv(_e340.q, (ro_23 - _e340.c));
                vec3 _e366 = sb_qinv(_e340.q, rd_27);
                if ((_e340.st == 1)) {
                    int _e370 = i_56;
                    vec3 _e372 = sb_prism(_e364, _e366, _e370, 0.0);
                    if ((_e372.x < _e372.y)) {
                        local_171 = (_e372.y > 0.0);
                    } else {
                        local_171 = false;
                    }
                    bool _e382 = local_171;
                    if (_e382) {
                        float _e386 = near_t;
                        local_172 = (_e372.x < _e386);
                    } else {
                        local_172 = false;
                    }
                    bool _e389 = local_172;
                    if (_e389) {
                        float tt_4 = max(_e372.x, 0.0);
                        near_t = tt_4;
                        pane_hit = true;
                        vec3 lp_5 = (_e364 + (_e366 * tt_4));
                        bool sky_side = (_e372.z < 0.5);
                        ln = vec3(0.0, (sky_side ? -1.0 : 1.0), 0.0);
                        if ((_e372.z > 1.5)) {
                            float _e411 = sb_w((b_54 + 8u));
                            int nn_1 = int(_e411);
                            best_4 = 1000000000.0;
                            k_43 = 0;
                            bool loop_init_62 = true;
                            while(true) {
                                if (!loop_init_62) {
                                    int _e471 = k_43;
                                    k_43 = (_e471 + 1);
                                }
                                loop_init_62 = false;
                                int _e417 = k_43;
                                if ((_e417 < 4)) {
                                } else {
                                    break;
                                }
                                {
                                    int _e420 = k_43;
                                    if ((_e420 >= nn_1)) {
                                        break;
                                    }
                                    int _e422 = k_43;
                                    int k1_2 = ((_e422 + 1) % nn_1);
                                    int _e426 = k_43;
                                    float _e431 = sb_w((b_54 + uint((2 * _e426))));
                                    int _e432 = k_43;
                                    float _e439 = sb_w((b_54 + uint(((2 * _e432) + 1))));
                                    vec2 p0_3 = vec2(_e431, _e439);
                                    float _e445 = sb_w((b_54 + uint((2 * k1_2))));
                                    float _e452 = sb_w((b_54 + uint(((2 * k1_2) + 1))));
                                    vec2 p1_1 = vec2(_e445, _e452);
                                    vec2 e_23 = (p1_1 - p0_3);
                                    float _e457 = sb_cross2_(e_23, (lp_5.xz - p0_3));
                                    float dd_7 = (abs(_e457) / max(length(e_23), 0.0001));
                                    float _e463 = best_4;
                                    if ((dd_7 < _e463)) {
                                        best_4 = dd_7;
                                        ln = normalize(vec3(e_23.y, 0.0, -(e_23.x)));
                                    }
                                }
                            }
                        }
                        vec3 _e475 = ln;
                        vec3 _e476 = sb_qrot(_e340.q, _e475);
                        float ndl = max(dot(_e476, L_12), 0.0);
                        float fres_1 = pow(clamp((1.0 - abs(dot(_e476, rd_27))), 0.0, 1.0), 4.0);
                        float spec = pow(max(dot(reflect(rd_27, _e476), L_12), 0.0), 220.0);
                        c_26 = vec3(0.0);
                        if ((_e372.z > 1.5)) {
                            c_26 = ((vec3(0.66, 0.82, 0.98) * ((sunc_16 * (0.45 + (0.7 * ndl))) + (amb_16 * 1.2))) + (((vec3(0.5, 0.6, 0.7) * fres_1) * amb_16) * 2.0));
                        } else {
                            if (sky_side) {
                                float _e524 = sb_w((b_54 + 10u));
                                float qx_2 = (lp_5.x + _e524);
                                float _e529 = sb_w((b_54 + 11u));
                                float qz_2 = (lp_5.z + _e529);
                                vec3 _e531 = skyl_4;
                                vec3 _e532 = sb_painted(qx_2, qz_2, _e531, sunc_16, amb_16);
                                vec3 painted = (_e532 * vec3(0.84, 0.92, 1.1));
                                if (_e170) {
                                    local_173 = (_e340.u < 0.001);
                                } else {
                                    local_173 = false;
                                }
                                bool _e548 = local_173;
                                c_26 = mix(_e190, painted, (smoothstep(0.0, 0.25, _e340.u) * (_e548 ? 0.0 : 1.0)));
                                vec3 _e554 = c_26;
                                c_26 = mix(_e554, painted, (!(_e170) ? 1.0 : 0.0));
                                int _e561 = i_56;
                                float _e562 = sb_inset(lp_5.xz, _e561);
                                int _e570 = i_56;
                                bool _e571 = t_sag(_e6, _e570);
                                float bev = (exp((-(max(_e562, 0.0)) / 1.6)) * smoothstep(0.0, 0.1, (_e340.u + (_e571 ? 0.2 : 0.0))));
                                vec3 _e580 = c_26;
                                vec3 _e595 = skyl_4;
                                c_26 = ((((_e580 * (0.92 + (0.12 * ndl))) + (((vec3(1.2, 1.15, 1.05) * spec) * sunc_16) * 1.5)) + ((_e595 * fres_1) * 0.6)) + ((vec3(0.8, 0.88, 1.0) * bev) * ((sunc_16 * 0.4) + (amb_16 * 0.9))));
                            } else {
                                vec2 g_9 = floor((lp_5.xz * 0.5));
                                float _e616 = seed_v();
                                int _e617 = i_56;
                                float _e621 = fh21_((g_9 + vec2(_e616, float(_e617))));
                                float sp_3 = step(0.985, _e621);
                                c_26 = (((vec3(0.012, 0.008, 0.022) + ((vec3(0.7, 0.75, 0.95) * sp_3) * 0.6)) + ((vec3(0.2, 0.22, 0.3) * spec) * sunc_16)) + (vec3(0.05, 0.04, 0.09) * fres_1));
                            }
                        }
                        float haze_3 = (1.0 - exp((-(tt_4) / 2600.0)));
                        vec3 _e655 = c_26;
                        vec3 _e656 = skyl_4;
                        pane_c = mix(_e655, (_e656 * 0.95), (haze_3 * 0.7));
                    }
                } else {
                    float _e664 = sb_w((b_54 + 14u));
                    if (!((_e664 < 0.0))) {
                        float _e676 = sb_w(2u);
                        local_174 = (_e676 < 0.5);
                    } else {
                        local_174 = true;
                    }
                    bool _e680 = local_174;
                    float du_1 = (_e680 ? (smoothstep(40.5, 46.8, _e6) * 1.12) : -1.0);
                    if ((du_1 >= 1.1)) {
                        continue;
                    }
                    vec3 _e688 = sb_qinv(_e340.q, (ro_23 - _e340.c));
                    int _e689 = i_56;
                    vec3 _e691 = sb_prism(_e688, _e366, _e689, 0.9);
                    if ((_e691.x < _e691.y)) {
                        local_175 = (_e691.y > 0.0);
                    } else {
                        local_175 = false;
                    }
                    bool _e701 = local_175;
                    if (_e701) {
                        float _e705 = near_t;
                        local_176 = (_e691.x < _e705);
                    } else {
                        local_176 = false;
                    }
                    bool _e708 = local_176;
                    if (_e708) {
                        vec3 g0_1 = (ro_23 + vec3(0.5, 0.0, 0.5));
                        tt_1 = (max(_e691.x, 0.0) + 0.001);
                        float _e720 = tt_1;
                        vec3 pp_3 = (g0_1 + (rd_27 * _e720));
                        cell_4 = floor(pp_3);
                        vec3 stp_1 = sign(rd_27);
                        vec3 tdel_1 = abs((vec3(1.0) / max(abs(rd_27), vec3(1e-6))));
                        vec3 _e734 = cell_4;
                        vec3 _e735 = cell_4;
                        float _e758 = tt_1;
                        tmax = (((mix(_e734, (_e735 + vec3(1.0)), greaterThan(rd_27, vec3(0.0))) - pp_3) / mix(-(max(abs(rd_27), vec3(1e-6))), max(abs(rd_27), vec3(1e-6)), greaterThan(rd_27, vec3(0.0)))) + vec3(_e758));
                        face_2 = 1;
                        found = false;
                        m_14 = 0;
                        bool loop_init_63 = true;
                        while(true) {
                            if (!loop_init_63) {
                                int _e882 = m_14;
                                m_14 = (_e882 + 1);
                            }
                            loop_init_63 = false;
                            int _e768 = m_14;
                            if ((_e768 < 110)) {
                            } else {
                                break;
                            }
                            {
                                float _e771 = tt_1;
                                if (!((_e771 > (_e691.y + 1.8)))) {
                                    float _e779 = tt_1;
                                    float _e780 = near_t;
                                    local_177 = (_e779 > _e780);
                                } else {
                                    local_177 = true;
                                }
                                bool _e783 = local_177;
                                if (_e783) {
                                    break;
                                }
                                vec3 _e784 = cell_4;
                                vec3 ctr = (_e784 + vec3(0.0, 0.5, 0.0));
                                vec3 _e793 = sb_qinv(_e340.q, (ctr - _e340.c));
                                if ((abs(_e793.y) <= (0.5 * _e360))) {
                                    int _e802 = i_56;
                                    float _e803 = sb_inset(_e793.xz, _e802);
                                    local_178 = (_e803 >= 0.0);
                                } else {
                                    local_178 = false;
                                }
                                bool _e807 = local_178;
                                if (_e807) {
                                    if (!((du_1 < 0.0))) {
                                        vec3 _e815 = cell_4;
                                        int _e816 = i_56;
                                        float _e817 = sb_crumb(_e815, _e816);
                                        local_180 = (_e817 > du_1);
                                    } else {
                                        local_180 = true;
                                    }
                                    bool _e820 = local_180;
                                    local_179 = _e820;
                                } else {
                                    local_179 = false;
                                }
                                bool _e822 = local_179;
                                if (_e822) {
                                    found = true;
                                    break;
                                }
                                float _e825 = tmax.x;
                                float _e827 = tmax.y;
                                if ((_e825 < _e827)) {
                                    float _e832 = tmax.x;
                                    float _e834 = tmax.z;
                                    local_181 = (_e832 < _e834);
                                } else {
                                    local_181 = false;
                                }
                                bool _e837 = local_181;
                                if (_e837) {
                                    float _e839 = tmax.x;
                                    tt_1 = _e839;
                                    float _e842 = tmax.x;
                                    tmax.x = (_e842 + tdel_1.x);
                                    float _e847 = cell_4.x;
                                    cell_4.x = (_e847 + stp_1.x);
                                    face_2 = 0;
                                } else {
                                    float _e852 = tmax.y;
                                    float _e854 = tmax.z;
                                    if ((_e852 < _e854)) {
                                        float _e857 = tmax.y;
                                        tt_1 = _e857;
                                        float _e860 = tmax.y;
                                        tmax.y = (_e860 + tdel_1.y);
                                        float _e865 = cell_4.y;
                                        cell_4.y = (_e865 + stp_1.y);
                                        face_2 = 1;
                                    } else {
                                        float _e870 = tmax.z;
                                        tt_1 = _e870;
                                        float _e873 = tmax.z;
                                        tmax.z = (_e873 + tdel_1.z);
                                        float _e878 = cell_4.z;
                                        cell_4.z = (_e878 + stp_1.z);
                                        face_2 = 2;
                                    }
                                }
                            }
                        }
                        bool _e885 = found;
                        if (_e885) {
                            float _e888 = tt_1;
                            float _e889 = near_t;
                            local_182 = (_e888 < (_e889 - 0.3));
                        } else {
                            local_182 = false;
                        }
                        bool _e894 = local_182;
                        if (_e894) {
                            float _e895 = tt_1;
                            near_t = _e895;
                            pane_hit = true;
                            vec3 _e897 = cell_4;
                            vec3 ctr_1 = (_e897 + vec3(0.0, 0.5, 0.0));
                            vec3 _e906 = sb_qinv(_e340.q, (ctr_1 - _e340.c));
                            vec3 wc_2 = ((ctr_1 + cam_6) + C_1);
                            int _e909 = i_56;
                            int _e910 = sb_block_of(_e906, _e909, wc_2);
                            nrm = vec3(0.0);
                            int _e914 = face_2;
                            if ((_e914 == 0)) {
                                nrm.x = -(stp_1.x);
                            } else {
                                int _e920 = face_2;
                                if ((_e920 == 1)) {
                                    nrm.y = -(stp_1.y);
                                } else {
                                    nrm.z = -(stp_1.z);
                                }
                            }
                            float _e929 = tt_1;
                            vec3 hp_1 = (g0_1 + (rd_27 * _e929));
                            vec3 fp_3 = fract(hp_1);
                            int _e938 = face_2;
                            int _e948 = face_2;
                            int _e959 = face_2;
                            float ed = min(min(((_e938 == 0) ? 1.0 : min(fp_3.x, (1.0 - fp_3.x))), ((_e948 == 1) ? 1.0 : min(fp_3.y, (1.0 - fp_3.y)))), ((_e959 == 2) ? 1.0 : min(fp_3.z, (1.0 - fp_3.z))));
                            int _e965 = face_2;
                            if ((_e965 == 1)) {
                                float _e971 = nrm.y;
                                local_183 = (_e971 > 0.0);
                            } else {
                                local_183 = false;
                            }
                            bool _e975 = local_183;
                            int _e979 = face_2;
                            if ((_e979 == 1)) {
                                float _e985 = nrm.y;
                                local_184 = (_e985 < 0.0);
                            } else {
                                local_184 = false;
                            }
                            bool _e989 = local_184;
                            float shade_2 = ((_e989 ? 0.5 : (_e975 ? 1.0 : 0.8)) * ((ed < 0.05) ? 0.75 : 1.0));
                            vec3 _e998 = sb_block_rgb(_e910);
                            vec3 _e999 = srgb_to_linear(_e998);
                            vec3 _e1009 = cell_4;
                            float _e1014 = fh21_((floor(((fp_3.xz * 8.0) + vec2((fp_3.y * 13.0)))) + (_e1009.xz * 3.1)));
                            float tex = (0.9 + (0.2 * _e1014));
                            vec3 _e1023 = nrm;
                            c_27 = (((_e999 * tex) * shade_2) * (((sunc_16 * 0.75) * max(dot(_e1023, L_12), 0.0)) + (amb_16 * 1.1)));
                            if ((_e910 == 4)) {
                                vec3 _e1035 = c_27;
                                vec3 _e1040 = nrm;
                                c_27 = (_e1035 + ((vec3(0.25, 0.3, 0.4) * pow(clamp((1.0 - abs(dot(_e1040, rd_27))), 0.0, 1.0), 3.0)) * amb_16));
                            }
                            if ((_e910 == 6)) {
                                vec3 _e1053 = c_27;
                                c_27 = (_e1053 + vec3(0.08, 0.02, 0.18));
                            }
                            if ((du_1 > 0.0)) {
                                vec3 _e1061 = cell_4;
                                int _e1062 = i_56;
                                float _e1063 = sb_crumb(_e1061, _e1062);
                                float e_24 = (1.0 - clamp(((_e1063 - du_1) / 0.07), 0.0, 1.0));
                                vec3 _e1070 = c_27;
                                c_27 = (_e1070 + (((vec3(0.7, 0.82, 1.0) * e_24) * e_24) * (0.25 + (0.9 * nk_3))));
                            }
                            float _e1083 = tt_1;
                            float haze_4 = (1.0 - exp((-(_e1083) / 2600.0)));
                            vec3 _e1090 = c_27;
                            vec3 _e1091 = skyl_4;
                            pane_c = mix(_e1090, (_e1091 * 0.95), (haze_4 * 0.7));
                        }
                    }
                }
            }
        }
    }
    if (have) {
        local_185 = true;
    } else {
        local_185 = false;
    }
    bool _e1104 = local_185;
    if (_e1104) {
        local_186 = (_e6 > 8.53);
    } else {
        local_186 = false;
    }
    bool _e1110 = local_186;
    if (_e1110) {
        float _e1112 = sb_w(1u);
        int nf_1 = int(_e1112);
        bool loop_init_64 = true;
        while(true) {
            if (!loop_init_64) {
                int _e1335 = f_16;
                f_16 = (_e1335 + 1);
            }
            loop_init_64 = false;
            int _e1116 = f_16;
            if ((_e1116 < SB_NF)) {
            } else {
                break;
            }
            {
                int _e1119 = f_16;
                if ((_e1119 >= nf_1)) {
                    break;
                }
                int _e1121 = f_16;
                float _e1122 = sb_frag_a(_e1121, _e6);
                int _e1124 = f_16;
                uint fb_1 = (SB_FR + (uint(_e1124) * SB_FW));
                float _e1131 = sb_w((fb_1 + 15u));
                if ((_e1131 > 0.5)) {
                    local_187 = (_e6 > SB_COLLAPSE);
                } else {
                    local_187 = false;
                }
                bool riding = local_187;
                if ((_e1122 < 0.0)) {
                    local_188 = !(riding);
                } else {
                    local_188 = false;
                }
                bool _e1146 = local_188;
                if (!(_e1146)) {
                    float _e1152 = sb_w((fb_1 + 14u));
                    local_189 = (_e1122 > (_e1152 + 0.3));
                } else {
                    local_189 = true;
                }
                bool _e1157 = local_189;
                if (_e1157) {
                    continue;
                }
                int _e1158 = f_16;
                SbPose _e1159 = sb_frag_pose(_e1158, _e1122);
                float _e1165 = near_t;
                if (((dot((_e1159.c - ro_23), rd_27) - 70.0) > _e1165)) {
                    continue;
                }
                int _e1168 = f_16;
                float _e1171 = sb_w((SB_FBND + uint(_e1168)));
                if ((_e1171 > 0.0)) {
                    local_190 = (length(cross((_e1159.c - ro_23), rd_27)) > (_e1171 * max(_e1159.u, 0.02)));
                } else {
                    local_190 = false;
                }
                bool _e1186 = local_190;
                if (_e1186) {
                    continue;
                }
                float sc_6 = max(_e1159.u, 0.02);
                vec3 _e1193 = sb_qinv(_e1159.q, (ro_23 - _e1159.c));
                vec3 lro = (_e1193 / vec3(sc_6));
                vec3 _e1197 = sb_qinv(_e1159.q, rd_27);
                vec3 _e1200 = sb_poly(lro, _e1197, fb_1, SB_FTH, 0.0);
                float tt_5 = (max(_e1200.x, 0.0) * sc_6);
                if ((_e1200.x < _e1200.y)) {
                    local_191 = (_e1200.y > 0.0);
                } else {
                    local_191 = false;
                }
                bool _e1214 = local_191;
                if (_e1214) {
                    float _e1217 = near_t;
                    local_192 = (tt_5 < _e1217);
                } else {
                    local_192 = false;
                }
                bool _e1220 = local_192;
                if (_e1220) {
                    near_t = tt_5;
                    pane_hit = true;
                    vec3 lp_6 = (lro + (_e1197 * max(_e1200.x, 0.0)));
                    vec3 ln_3 = ((_e1200.z > 1.5) ? normalize(vec3(lp_6.x, 0.0, lp_6.z)) : ((_e1200.z < 0.5) ? vec3(0.0, -1.0, 0.0) : vec3(0.0, 1.0, 0.0)));
                    vec3 _e1249 = sb_qrot(_e1159.q, ln_3);
                    float ndl_1 = max(dot(_e1249, L_12), 0.0);
                    float spec_1 = pow(max(dot(reflect(rd_27, _e1249), L_12), 0.0), 120.0);
                    c_28 = vec3(0.0);
                    if ((_e1200.z > 1.5)) {
                        c_28 = (vec3(0.66, 0.8, 0.96) * ((sunc_16 * (0.35 + (0.6 * ndl_1))) + amb_16));
                    } else {
                        if ((_e1200.z < 0.5)) {
                            float _e1282 = sb_w((fb_1 + 9u));
                            float _e1287 = sb_w((fb_1 + 10u));
                            vec3 _e1289 = skyl_4;
                            vec3 _e1290 = sb_painted((lp_6.x + _e1282), (lp_6.z + _e1287), _e1289, sunc_16, amb_16);
                            c_28 = (_e1290 * vec3(0.86, 0.93, 1.08));
                        } else {
                            c_28 = vec3(0.012, 0.008, 0.022);
                        }
                    }
                    vec3 _e1300 = c_28;
                    c_28 = (_e1300 + (((vec3(1.2, 1.15, 1.05) * spec_1) * sunc_16) * 1.2));
                    vec3 _e1310 = c_28;
                    c_28 = (_e1310 + ((vec3(0.8, 0.9, 1.0) * (1.0 - _e1159.u)) * 2.0));
                    vec3 _e1322 = c_28;
                    vec3 _e1323 = skyl_4;
                    pane_c = mix(_e1322, (_e1323 * 0.95), ((1.0 - exp((-(tt_5) / 2600.0))) * 0.7));
                }
            }
        }
    }
    if (have) {
        local_193 = true;
    } else {
        local_193 = false;
    }
    bool _e1342 = local_193;
    if (_e1342) {
        float _e1344 = sb_w(0u);
        int n_23 = int(_e1344);
        bool loop_init_65 = true;
        while(true) {
            if (!loop_init_65) {
                int _e1621 = i_57;
                i_57 = (_e1621 + 1);
            }
            loop_init_65 = false;
            int _e1348 = i_57;
            if ((_e1348 <= SB_NS)) {
            } else {
                break;
            }
            {
                int _e1351 = i_57;
                SbImpact _e1352 = sb_impact(_e1351, n_23);
                float a_56 = (_e6 - _e1352.hit);
                if (!(!(_e1352.ok))) {
                    local_194 = (a_56 < 0.0);
                } else {
                    local_194 = true;
                }
                bool _e1363 = local_194;
                if (!(_e1363)) {
                    local_195 = (a_56 > 5.0);
                } else {
                    local_195 = true;
                }
                bool _e1370 = local_195;
                if (_e1370) {
                    continue;
                }
                vec3 foot_4 = _e1352.foot;
                vec3 sc_7 = (foot_4 + vec3(0.0, 45.0, 0.0));
                vec3 oc_5 = (ro_23 - sc_7);
                float bq_6 = dot(oc_5, rd_27);
                float cq_4 = (dot(oc_5, oc_5) - 36100.0);
                if (!((((bq_6 * bq_6) - cq_4) <= 0.0))) {
                    local_196 = ((-(bq_6) + sqrt(max(((bq_6 * bq_6) - cq_4), 0.0))) < 0.0);
                } else {
                    local_196 = true;
                }
                bool _e1399 = local_196;
                if (_e1399) {
                    continue;
                }
                j_5 = 0;
                bool loop_init_66 = true;
                while(true) {
                    if (!loop_init_66) {
                        int _e1618 = j_5;
                        j_5 = (_e1618 + 1);
                    }
                    loop_init_66 = false;
                    int _e1402 = j_5;
                    if ((_e1402 < 30)) {
                    } else {
                        break;
                    }
                    {
                        int _e1405 = i_57;
                        int _e1408 = j_5;
                        uint hj = uint(((_e1405 * 64) + _e1408));
                        float _e1412 = seed_v();
                        float _e1415 = mh(hj, uint(_e1412), 161u);
                        float ph_3 = (TAU * _e1415);
                        float _e1417 = seed_v();
                        float _e1420 = mh(hj, uint(_e1417), 162u);
                        float vh = (16.0 + (42.0 * _e1420));
                        float _e1425 = seed_v();
                        float _e1428 = mh(hj, uint(_e1425), 163u);
                        float vy = (22.0 + (50.0 * _e1428));
                        float _e1433 = seed_v();
                        float _e1436 = mh(hj, uint(_e1433), 164u);
                        float sz_4 = (0.8 + (2.2 * pow(_e1436, 2.0)));
                        vec3 c_58 = (foot_4 + vec3(((cos(ph_3) * vh) * a_56), ((3.0 + (vy * a_56)) - ((16.0 * a_56) * a_56)), ((sin(ph_3) * vh) * a_56)));
                        if ((c_58.y < (foot_4.y - 2.0))) {
                            continue;
                        }
                        float _e1465 = mh(hj, 7u, 165u);
                        float _e1470 = mh(hj, 7u, 166u);
                        float _e1475 = mh(hj, 7u, 167u);
                        vec3 ax_5 = normalize((vec3((_e1465 - 0.5), (_e1470 - 0.5), (_e1475 - 0.5)) + vec3(0.001)));
                        float _e1485 = mh(hj, 7u, 168u);
                        vec4 _e1491 = sb_axis_q(ax_5, (a_56 * (3.0 + (6.0 * _e1485))));
                        vec3 _e1493 = sb_qinv(_e1491, (ro_23 - c_58));
                        vec3 _e1494 = sb_qinv(_e1491, rd_27);
                        vec3 inv_8 = (vec3(1.0) / mix(_e1494, vec3(1e-6), lessThan(abs(_e1494), vec3(1e-6))));
                        vec3 t0v = ((vec3(-(sz_4)) - _e1493) * inv_8);
                        vec3 t1v = ((vec3(sz_4) - _e1493) * inv_8);
                        float tn_3 = max(max(min(t0v.x, t1v.x), min(t0v.y, t1v.y)), min(t0v.z, t1v.z));
                        float tf_5 = min(min(max(t0v.x, t1v.x), max(t0v.y, t1v.y)), max(t0v.z, t1v.z));
                        if ((tn_3 < tf_5)) {
                            local_197 = (tf_5 > 0.0);
                        } else {
                            local_197 = false;
                        }
                        bool _e1540 = local_197;
                        if (_e1540) {
                            float _e1543 = near_t;
                            local_198 = (tn_3 < _e1543);
                        } else {
                            local_198 = false;
                        }
                        bool _e1546 = local_198;
                        if (_e1546) {
                            near_t = max(tn_3, 0.0);
                            pane_hit = true;
                            vec3 hp_2 = (_e1493 + (_e1494 * tn_3));
                            vec3 ah = (abs(hp_2) / vec3(sz_4));
                            ln_1 = vec3(0.0, sign(hp_2.y), 0.0);
                            if ((ah.x > ah.y)) {
                                local_199 = (ah.x > ah.z);
                            } else {
                                local_199 = false;
                            }
                            bool _e1570 = local_199;
                            if (_e1570) {
                                ln_1 = vec3(sign(hp_2.x), 0.0, 0.0);
                            } else {
                                if ((ah.z > ah.y)) {
                                    ln_1 = vec3(0.0, 0.0, sign(hp_2.z));
                                }
                            }
                            vec3 _e1584 = ln_1;
                            vec3 _e1585 = sb_qrot(_e1491, _e1584);
                            float _e1588 = mh(hj, 7u, 169u);
                            if ((_e1588 < 0.3)) {
                                local_200 = !(_e1352.hand);
                            } else {
                                local_200 = false;
                            }
                            bool ice_1 = local_200;
                            vec3 alb_3 = (ice_1 ? vec3(0.5, 0.68, 0.95) : vec3(0.2, 0.14, 0.09));
                            pane_c = (alb_3 * ((sunc_16 * (0.25 + (0.75 * max(dot(_e1585, L_12), 0.0)))) + (amb_16 * 0.8)));
                        }
                    }
                }
            }
        }
    }
    if (have) {
        local_201 = true;
    } else {
        local_201 = false;
    }
    bool _e1628 = local_201;
    if (_e1628) {
        vec3 _e1629 = skyl_4;
        lf_draw(ro_23, rd_27, _e6, scene_len_4, L_12, sunc_16, amb_16, _e1629, near_t, pane_hit, pane_c);
    }
    float _e1631 = hd.t;
    float _e1632 = near_t;
    if ((_e1631 > (_e1632 + 0.01))) {
        hd = HdHit(1000000000.0, 0.0, vec3(0.0));
    }
    float _e1641 = near_t;
    dust_far = _e1641;
    float _e1643 = hd.op;
    if ((_e1643 > 0.4)) {
        float _e1646 = dust_far;
        float _e1648 = hd.t;
        dust_far = min(_e1646, _e1648);
    }
    if (have) {
        local_202 = true;
    } else {
        local_202 = false;
    }
    bool _e1654 = local_202;
    if (_e1654) {
        local_203 = (_e6 < 9.25);
    } else {
        local_203 = false;
    }
    bool _e1660 = local_203;
    if (_e1660) {
        if (!(_e170)) {
            vec3 _e1662 = col_5;
            vec3 _e1665 = lf_ground(_e1662, (_e175 - C_1), _e6, (scene_len_4 * px_a_4));
            vec3 _e1667 = lf_land(_e1665, (_e175 - C_1), _e6, L_12);
            col_5 = _e1667;
        }
    }
    vec3 _e1668 = col_5;
    sky_c = _e1668;
    bool above_1 = (ro_23.y > SB_H);
    float _e1674 = hd.op;
    bool hand_hides = (_e1674 > 0.985);
    if (have) {
        local_204 = true;
    } else {
        local_204 = false;
    }
    bool _e1681 = local_204;
    if (_e1681) {
        local_205 = (above_1 ? (rd_27.y < 0.0) : (rd_27.y > 0.0));
    } else {
        local_205 = false;
    }
    bool _e1692 = local_205;
    if (_e1692) {
        local_206 = (_e6 > 8.7);
    } else {
        local_206 = false;
    }
    bool _e1698 = local_206;
    if (_e1698) {
        if (hand_hides) {
            float _e1704 = hd.t;
            local_208 = (_e1704 < ((SB_H - ro_23.y) / rd_27.y));
        } else {
            local_208 = false;
        }
        bool _e1712 = local_208;
        local_207 = !(_e1712);
    } else {
        local_207 = false;
    }
    bool _e1715 = local_207;
    if (_e1715) {
        float tp_3 = ((SB_H - ro_23.y) / rd_27.y);
        if ((tp_3 < scene_len_4)) {
            float _e1724 = near_t;
            local_209 = (tp_3 < _e1724);
        } else {
            local_209 = false;
        }
        bool _e1727 = local_209;
        if (_e1727) {
            vec2 q_48 = (ro_23.xz + (rd_27.xz * tp_3));
            float pxw_4 = ((tp_3 * px_a_4) / sqrt(max(abs(rd_27.y), 0.06)));
            float far_k = exp((-(tp_3) / 9000.0));
            float far_c_1 = exp((-(tp_3) / 4200.0));
            float rq = length(q_48);
            float dc_2 = (_e6 - SB_CRACK);
            float rr_5 = (3400.0 * (1.0 - exp((-(max(dc_2, 0.0)) / 0.16))));
            float rw_1 = (24.0 + (0.1 * rr_5));
            ring = ((exp(((-((rq - rr_5)) * (rq - rr_5)) / (rw_1 * rw_1))) * exp((-(max(dc_2, 0.0)) * 4.0))) * step(0.0, dc_2));
            float dk_2 = ((_e6 - HD_KNOCK) + 0.12);
            if ((dk_2 > 0.0)) {
                local_210 = (dk_2 < 2.0);
            } else {
                local_210 = false;
            }
            bool _e1793 = local_210;
            if (_e1793) {
                float rk = (60.0 + (2600.0 * (1.0 - exp((-(dk_2) / 0.3)))));
                float wk_1 = (20.0 + (0.08 * rk));
                float _e1808 = ring;
                ring = (_e1808 + ((exp(((-((rq - rk)) * (rq - rk)) / (wk_1 * wk_1))) * exp((-(dk_2) * 2.6))) * 0.8));
            }
            ivec2 _e1824 = sb_cell(q_48);
            if ((_e1824.y > -9)) {
                local_211 = (_e6 > 8.95);
            } else {
                local_211 = false;
            }
            bool _e1833 = local_211;
            if (_e1833) {
                SbCrack _e1834 = sb_cracks(q_48, _e1824, _e6);
                cell_5 = _e1824;
                nb = _e1824;
                if ((_e1834.w > 0.45)) {
                    local_212 = (_e1834.d < max((pxw_4 * 5.0), 18.0));
                } else {
                    local_212 = false;
                }
                bool _e1849 = local_212;
                if (_e1849) {
                    ivec2 _e1851 = sb_cell(_e1834.nq);
                    nb = _e1851;
                    if ((_e1834.sw > 0.5)) {
                        int _e1858 = nb.y;
                        local_213 = (_e1858 > -9);
                    } else {
                        local_213 = false;
                    }
                    bool _e1862 = local_213;
                    if (_e1862) {
                        ivec2 _e1863 = nb;
                        cell_5 = _e1863;
                        nb = _e1824;
                    }
                }
                ivec2 _e1864 = cell_5;
                vec2 _e1865 = sb_open(_e1864, _e6);
                open = _e1865.x;
                float tear_2 = _e1865.y;
                float _e1869 = open;
                onb = _e1869;
                int _e1872 = nb.x;
                int _e1874 = cell_5.x;
                if (!((_e1872 != _e1874))) {
                    int _e1880 = nb.y;
                    int _e1882 = cell_5.y;
                    local_214 = (_e1880 != _e1882);
                } else {
                    local_214 = true;
                }
                bool _e1885 = local_214;
                if (_e1885) {
                    ivec2 _e1886 = nb;
                    vec2 _e1887 = sb_open(_e1886, _e6);
                    onb = _e1887.x;
                }
                float _e1889 = open;
                float _e1890 = onb;
                float both = min(_e1889, _e1890);
                float heal_d = (heal * 120.0);
                float inner_2 = min(_e1834.d, 100000.0);
                float open0_ = open;
                if ((heal > 0.0)) {
                    float _e1900 = open;
                    open = (_e1900 * smoothstep((heal_d - 6.0), heal_d, inner_2));
                }
                float _e1905 = sb_shift(_e6);
                float shift_t = (_e1905 * (1.0 - heal));
                float sag = ((smoothstep(260.0, 40.0, rq) * smoothstep(SB_CRACK, 9.5, _e6)) * (1.0 - heal));
                int _e1920 = cell_5.x;
                int _e1922 = cell_5.y;
                float _e1924 = sb_cell_hash(_e1920, _e1922, 129u);
                int _e1926 = cell_5.x;
                int _e1928 = cell_5.y;
                float _e1930 = sb_cell_hash(_e1926, _e1928, 130u);
                int _e1932 = cell_5.x;
                int _e1934 = cell_5.y;
                float _e1936 = sb_cell_hash(_e1932, _e1934, 131u);
                vec2 tv = (vec2((_e1924 - 0.5), (_e1930 - 0.5)) * 2.0);
                vec3 _e1944 = col_5;
                glass = _e1944;
                if (_e170) {
                    local_215 = !(above_1);
                } else {
                    local_215 = false;
                }
                bool _e1950 = local_215;
                if (_e1950) {
                    duv = (((tv * 0.009) * shift_t) * ((1.0 + (1.6 * sag)) + (2.5 * tear_2)));
                    vec3 _e1963 = project_rel(look);
                    if ((_e1963.z > 0.0)) {
                        float _e1969 = ring;
                        local_216 = (_e1969 > 0.01);
                    } else {
                        local_216 = false;
                    }
                    bool _e1973 = local_216;
                    if (_e1973) {
                        vec2 _e1974 = duv;
                        vec2 _e1975 = uv_9;
                        float _e1983 = ring;
                        duv = (_e1974 + ((normalize(((_e1975 - _e1963.xy) + vec2(1e-5, 0.0))) * _e1983) * 0.014));
                    }
                    vec2 _e1988 = uv_9;
                    vec2 _e1989 = duv;
                    vec2 uv2_2 = clamp((_e1988 + _e1989), vec2(0.0), vec2(1.0));
                    float _e1996 = depth_at(uv2_2);
                    bool _e1997 = is_sky(_e1996);
                    if (_e1997) {
                        vec4 _e2001 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv2_2)), 0.0);
                        vec3 _e2003 = srgb_to_linear(_e2001.xyz);
                        glass = _e2003;
                    }
                }
                vec3 _e2004 = glass;
                glass = ((_e2004 * (1.0 + ((((_e1936 - 0.5) * 0.16) * shift_t) * (1.0 + sag)))) + (((vec3(0.02, 0.03, 0.05) * (_e1924 - 0.3)) * shift_t) * day_4));
                float tl_1 = ((0.06 * shift_t) * ((1.0 + (2.0 * sag)) + (3.0 * tear_2)));
                vec3 nrm_3 = normalize(vec3((tv.x * tl_1), (above_1 ? -1.0 : 1.0), (tv.y * tl_1)));
                float glint_4 = (pow(max(dot(refract(rd_27, -(nrm_3), 0.92), L_12), 0.0), 900.0) * shift_t);
                vec3 _e2054 = glass;
                glass = (_e2054 + ((((sunc_16 * glint_4) * 1.4) * far_k) * (above_1 ? 0.0 : 1.0)));
                float hk = (1.0 - smoothstep(30.0, 900.0, rq));
                float crk_t = smoothstep(SB_CRACK, 9.6, _e6);
                vec3 frost_1 = (vec3(0.85, 0.9, 1.0) * ((amb_16 * 1.4) + (sunc_16 * 0.22)));
                vec3 _e2082 = glass;
                glass = mix(_e2082, frost_1, (((((0.5 * (1.0 - smoothstep(14.0, 52.0, rq))) * crk_t) + (((0.12 * exp((-(_e1834.d) / (2.0 + (5.0 * hk))))) * shift_t) * hk)) * far_k) * (1.0 - heal)));
                if (above_1) {
                    vec3 _e2109 = glass;
                    glass = (((_e2109 * vec3(0.42, 0.4, 0.52)) * mix(1.0, 0.75, far_k)) + vec3(0.012, 0.01, 0.022));
                }
                vec3 _e2124 = col_5;
                vo = _e2124;
                if (!(above_1)) {
                    if (hand_hides) {
                        float _e2130 = hd.t;
                        local_217 = (_e2130 > tp_3);
                    } else {
                        local_217 = false;
                    }
                    bool _e2133 = local_217;
                    if (_e2133) {
                        vec3 _e2135 = hd.c;
                        vo = _e2135;
                    } else {
                        float _e2136 = open;
                        vec3 _e2139 = sb_void(ro_23, rd_27, _e6, px_a_4, (_e2136 > 0.003), nk_3);
                        vo = _e2139;
                        vec3 _e2140 = vo;
                        float _e2145 = hd_flare(_e6);
                        vo = (_e2140 + ((vec3(0.12, 0.17, 0.36) * _e2145) * exp((-(rq) / 260.0))));
                        float _e2154 = hd.t;
                        if ((_e2154 > tp_3)) {
                            vec3 _e2156 = vo;
                            HdHit _e2157 = hd;
                            vec3 _e2158 = hd_over(_e2156, _e2157);
                            vo = _e2158;
                        }
                    }
                    float _e2159 = open;
                    if ((_e2159 > 0.02)) {
                        float tq_3 = ((567.0 - ro_23.y) / rd_27.y);
                        vec2 q2_4 = (ro_23.xz + (rd_27.xz * tq_3));
                        ivec2 _e2171 = sb_cell(q2_4);
                        if ((_e2171.y > -9)) {
                            vec2 _e2177 = sb_open(_e2171, _e6);
                            local_218 = (_e2177.x < 0.5);
                        } else {
                            local_218 = false;
                        }
                        bool _e2182 = local_218;
                        if (_e2182) {
                            vec3 wall_3 = ((vec3(0.6, 0.76, 0.95) * ((amb_16 * 1.3) + (sunc_16 * 0.25))) + (vec3(0.15, 0.2, 0.3) * pow(clamp((1.0 - rd_27.y), 0.0, 1.0), 3.0)));
                            vec3 _e2205 = vo;
                            vo = mix(_e2205, wall_3, (1.0 - heal));
                        }
                    }
                }
                vec3 _e2209 = glass;
                vec3 _e2210 = vo;
                float _e2211 = open;
                sky_c = mix(_e2209, _e2210, _e2211);
                if ((_e1834.d < 100000000.0)) {
                    float age_3 = _e1834.age;
                    float fade_c = (1.0 - smoothstep(42.0, 47.5, _e6));
                    float wsc = mix(0.6, 1.6, ((hk * hk) * hk));
                    float gap = ((((0.1 + (0.45 * smoothstep(0.0, 4.0, age_3))) + (2.2 * tear_2)) * (1.0 + (0.8 * smoothstep(250.0, 30.0, rq)))) * _e1834.w);
                    float wv_2 = max(gap, (pxw_4 * 0.6));
                    float core_2 = (smoothstep(wv_2, (wv_2 * 0.4), _e1834.d) * min((gap / max((pxw_4 * 0.6), 0.001)), 1.0));
                    vec3 _e2262 = sky_c;
                    vec3 _e2263 = vo;
                    vec3 _e2266 = col_5;
                    float _e2272 = open;
                    sky_c = mix(_e2262, (above_1 ? (_e2266 * 0.9) : (_e2263 * 0.6)), ((((core_2 * fade_c) * far_c_1) * (1.0 - _e2272)) * (1.0 - both)));
                    vec2 side_3 = normalize(((q_48 - _e1834.cp) + vec2(0.0001, 0.0)));
                    float _e2300 = seed_v();
                    float _e2304 = fh21_((floor((_e1834.cp / vec2(9.0))) + vec2(_e2300, 1.7)));
                    float lit_7 = (0.35 + ((1.1 * clamp((0.5 + (0.9 * dot(side_3, tv))), 0.0, 1.0)) * (0.55 + (0.9 * _e2304))));
                    float ew0_ = (((0.6 * _e1834.w) + 0.2) * wsc);
                    float ew_1 = max(ew0_, (pxw_4 * 0.7));
                    float cover_3 = min((ew0_ / max((pxw_4 * 0.7), 0.001)), 1.0);
                    float eq = (max((_e1834.d - (gap * 0.5)), 0.0) / ew_1);
                    float _e2348 = open;
                    float edge_3 = (((exp((-(eq) * eq)) * (1.0 - (core_2 * 0.7))) * (0.35 + (0.65 * cover_3))) * (1.0 - max(_e2348, both)));
                    float _e2361 = hd_flare(_e6);
                    float fresh = ((1.0 + (1.6 * exp((-(age_3) * 7.0)))) + ((2.5 * _e2361) * exp((-(rq) / 1400.0))));
                    float lineb = ((((((0.45 + (0.35 * day_4)) * fresh) * (0.45 + (0.55 * _e1834.w))) * lit_7) * (1.0 + (0.4 * hk))) * nk_3);
                    vec3 _e2388 = sky_c;
                    sky_c = (_e2388 + (((((vec3(0.85, 0.92, 1.0) * edge_3) * lineb) * 0.8) * fade_c) * far_c_1));
                    vec2 glk = floor((_e1834.cp / vec2(11.0)));
                    float _e2405 = seed_v();
                    float _e2411 = fh21_((glk + vec2((_e2405 * 0.71), 9.3)));
                    float _e2416 = seed_v();
                    float _e2420 = fh21_((glk + vec2(3.7, _e2416)));
                    float glt = (((_e6 - SB_SPREAD) - 0.02) - (0.5 * _e2420));
                    float glint_5 = ((step(0.55, _e2411) * exp(((-(glt) * glt) / 0.0036))) * (1.0 + (2.0 * (_e2411 - 0.55))));
                    vec3 _e2439 = sky_c;
                    float _e2445 = open;
                    sky_c = (_e2439 + ((((((sunc_16 * edge_3) * glint_5) * 2.2) * far_c_1) * (1.0 - _e2445)) * mix(0.4, 1.0, nk_3)));
                    float chipb = ((smoothstep((((gap * 0.5) + _e1834.chip) + (pxw_4 * 0.5)), ((gap * 0.5) + (_e1834.chip * 0.3)), _e1834.d) * step(0.05, _e1834.chip)) * (1.0 - core_2));
                    vec3 _e2476 = sky_c;
                    float _e2490 = open;
                    sky_c = (_e2476 + (((((((vec3(0.9, 0.95, 1.0) * chipb) * (0.2 + (0.25 * day_4))) * lit_7) * fade_c) * far_c_1) * (1.0 - _e2490)) * nk_3));
                    vec2 gq = floor((q_48 / vec2(1.4)));
                    float _e2500 = seed_v();
                    float _e2506 = fh21_((gq + vec2((_e2500 * 0.37), 5.1)));
                    float gd_1 = length((((q_48 / vec2(1.4)) - gq) - vec2(0.5)));
                    float spark = (((step((0.985 - (0.02 * hk)), _e2506) * smoothstep(0.3, 0.1, gd_1)) * exp((-(_e1834.d) / (2.0 + (3.0 * hk))))) * smoothstep(1.2, 0.4, pxw_4));
                    float tw_2 = (0.5 + (0.5 * sin(((_e6 * (9.0 + (14.0 * _e2506))) + (_e2506 * 60.0)))));
                    vec3 _e2550 = sky_c;
                    float _e2558 = open;
                    sky_c = (_e2550 + (((((((sunc_16 * spark) * tw_2) * tw_2) * 0.6) * shift_t) * fade_c) * (1.0 - _e2558)));
                    float glow_3 = ((((exp((-(_e1834.d) / max((pxw_4 * 3.0), 4.0))) * 0.05) * fresh) * _e1834.w) * nk_3);
                    vec3 _e2577 = sky_c;
                    float _e2585 = open;
                    sky_c = (_e2577 + ((((vec3(0.6, 0.75, 1.0) * glow_3) * fade_c) * far_c_1) * (1.0 - _e2585)));
                    if ((_e1834.w > 0.45)) {
                        float _e2602 = onb;
                        float rim_1 = (((exp((-(_e1834.d) / max((pxw_4 * 0.9), 1.4))) * open0_) * (1.0 - _e2602)) * (1.0 - heal));
                        vec3 _e2609 = sky_c;
                        sky_c = (_e2609 + ((((vec3(0.75, 0.86, 1.0) * rim_1) * (0.35 + (0.45 * day_4))) * far_c_1) * nk_3));
                    }
                    if ((heal > 0.0)) {
                        local_219 = (heal < 1.0);
                    } else {
                        local_219 = false;
                    }
                    bool _e2630 = local_219;
                    if (_e2630) {
                        local_220 = (open0_ > 0.5);
                    } else {
                        local_220 = false;
                    }
                    bool _e2636 = local_220;
                    if (_e2636) {
                        float _e2649 = onb;
                        float seam_1 = (exp((-(abs((min(_e1834.d, 10000.0) - heal_d))) / max((pxw_4 * 1.5), 2.5))) * (1.0 - _e2649));
                        vec3 _e2653 = sky_c;
                        sky_c = (_e2653 + (((((vec3(0.8, 0.9, 1.0) * seam_1) * 0.55) * (1.0 - heal)) * far_c_1) * nk_3));
                    }
                }
                vec3 _e2667 = sky_c;
                sky_c = (_e2667 + (((vec3(0.9, 0.95, 1.0) * ((exp((-(_e1834.tip) / max((pxw_4 * 1.2), 1.5))) * 0.9) + (exp((-(_e1834.tip) / 30.0)) * 0.04))) * far_c_1) * mix(0.4, 1.0, nk_3)));
            }
            float fk = mix(0.5, 1.0, nk_3);
            float pre = (smoothstep(8.72, SB_CRACK, _e6) * step(_e6, SB_CRACK));
            float fl_6 = (exp((-(max(dc_2, 0.0)) * 3.2)) * step(0.0, dc_2));
            float pt_1 = exp((-(rq) / max((pxw_4 * 2.5), 5.0)));
            vec3 _e2722 = sky_c;
            sky_c = (_e2722 + ((vec3(1.0, 1.0, 1.05) * fk) * (((((pre * pre) * pre) * pt_1) * 4.0) + (fl_6 * (((pt_1 * 9.0) + ((exp((-(rq) / 70.0)) * 0.8) * exp((-(max(dc_2, 0.0)) * 2.0)))) + ((exp((-(rq) / 500.0)) * 0.35) * exp((-(max(dc_2, 0.0)) * 7.0))))))));
            vec3 _e2767 = sky_c;
            float _e2772 = ring;
            sky_c = (_e2767 + ((((vec3(0.8, 0.88, 1.0) * _e2772) * 0.2) * fk) * far_c_1));
            vec3 _e2779 = sky_c;
            col_5 = _e2779;
        }
    }
    if (have) {
        local_221 = true;
    } else {
        local_221 = false;
    }
    bool _e2784 = local_221;
    if (_e2784) {
        local_222 = _e170;
    } else {
        local_222 = false;
    }
    bool _e2788 = local_222;
    if (_e2788) {
        local_223 = (_e6 < 9.25);
    } else {
        local_223 = false;
    }
    bool _e2794 = local_223;
    if (_e2794) {
        vec3 _e2795 = col_5;
        vec2 _e2796 = uv_9;
        vec3 _e2797 = skyl_4;
        vec3 _e2798 = lf_sky(_e2795, _e2796, ro_23, rd_27, _e6, C_1, px_a_4, _e2797, sunc_16, amb_16, nk_3, day_4, L_12);
        col_5 = _e2798;
    }
    bool _e2799 = pane_hit;
    if (_e2799) {
        vec3 _e2800 = pane_c;
        col_5 = _e2800;
    }
    float _e2802 = hd.t;
    if ((_e2802 < 100000000.0)) {
        if ((rd_27.y > 0.0)) {
            local_224 = (ro_23.y < SB_H);
        } else {
            local_224 = false;
        }
        bool _e2819 = local_224;
        float tq_4 = (_e2819 ? ((SB_H - ro_23.y) / rd_27.y) : 1000000000.0);
        float _e2823 = hd.t;
        if ((_e2823 < tq_4)) {
            vec3 _e2825 = col_5;
            HdHit _e2826 = hd;
            vec3 _e2827 = hd_over(_e2825, _e2826);
            col_5 = _e2827;
        }
    }
    if (have) {
        local_225 = true;
    } else {
        local_225 = false;
    }
    bool _e2832 = local_225;
    if (_e2832) {
        bool _e2835 = pane_hit;
        if (!(_e2835)) {
            local_227 = !(_e170);
        } else {
            local_227 = true;
        }
        bool _e2841 = local_227;
        local_226 = _e2841;
    } else {
        local_226 = false;
    }
    bool _e2843 = local_226;
    if (_e2843) {
        float _e2844 = near_t;
        bool _e2845 = pane_hit;
        vec3 pw_2 = (ro_23 + (rd_27 * ((_e2845 ? _e2844 : scene_len_4) + 0.04)));
        float _e2852 = sb_w(0u);
        int n_24 = int(_e2852);
        bool loop_init_67 = true;
        while(true) {
            if (!loop_init_67) {
                int _e2998 = i_58;
                i_58 = (_e2998 + 1);
            }
            loop_init_67 = false;
            int _e2856 = i_58;
            if ((_e2856 < SB_NS)) {
            } else {
                break;
            }
            {
                int _e2859 = i_58;
                if ((_e2859 >= n_24)) {
                    break;
                }
                int _e2862 = i_58;
                uint b_55 = (SB_SH + (uint(_e2862) * SB_SW));
                float _e2869 = sb_w((b_55 + 13u));
                if ((_e6 < _e2869)) {
                    continue;
                }
                int _e2871 = i_58;
                SbPose _e2872 = sb_pose(_e2871, _e6);
                float _e2875 = sb_w((b_55 + 9u));
                vec3 _e2879 = sb_qinv(_e2872.q, (pw_2 - _e2872.c));
                if (!((abs((_e2879.y + (0.5 * _e2875))) > 1.7))) {
                    int _e2891 = i_58;
                    float _e2892 = sb_inset(_e2879.xz, _e2891);
                    local_228 = (_e2892 < 0.5);
                } else {
                    local_228 = true;
                }
                bool _e2896 = local_228;
                if (_e2896) {
                    continue;
                }
                float _e2900 = sb_w((b_55 + 10u));
                float _e2905 = sb_w((b_55 + 11u));
                int _e2907 = sb_sky((_e2879.x + _e2900), (_e2879.z + _e2905));
                vec3 cellb = floor(((pw_2 + vec3(0.5, 0.0, 0.5)) * 4.0));
                int _e2916 = i_58;
                float _e2922 = fh31_((cellb + vec3(3.1, 0.0, float(_e2916))));
                int _e2923 = i_58;
                float _e2929 = fh31_((cellb + vec3(7.7, 1.0, float(_e2923))));
                vec2 hj_1 = (vec2(_e2922, _e2929) - vec2(0.5));
                vec3 _e2939 = sb_qrot(_e2872.q, vec3(0.0, -1.0, 0.0));
                vec3 t1_10 = normalize((cross(_e2939, vec3(0.0, 0.0, 1.0)) + vec3(0.0001, 0.0, 0.0)));
                vec3 t2_1 = cross(_e2939, t1_10);
                vec3 nj = normalize((_e2939 + (((t1_10 * hj_1.x) + (t2_1 * hj_1.y)) * 0.17)));
                float rf_2 = max(dot(reflect(rd_27, nj), L_12), 0.0);
                float rs_6 = max(dot(reflect(rd_27, _e2939), L_12), 0.0);
                float fres_2 = (0.04 + (0.96 * pow((1.0 - abs(dot(_e2939, rd_27))), 5.0)));
                vec3 _e2979 = col_5;
                col_5 = (_e2979 + ((sunc_16 * ((pow(rf_2, 1400.0) * 5.0) + ((pow(rs_6, 60.0) * 0.14) * fres_2))) * ((_e2907 == 2) ? 0.3 : 1.0)));
                break;
            }
        }
    }
    if (have) {
        if (true) {
            dust = up_1;
        } else {
            float _e3008 = dust_far;
            vec4 _e3013 = sb_dust(ro_23, rd_27, (false ? scene_len_4 : _e3008), _e6, in_3.position.xy, sunc_16, amb_16, L_12);
            dust = _e3013;
            float _e3014 = dust_far;
            vec4 _e3019 = hd_dust(ro_23, rd_27, (false ? scene_len_4 : _e3014), _e6, in_3.position.xy, sunc_16, amb_16, L_12);
            vec4 _e3020 = dust;
            float _e3023 = dust.w;
            float _e3028 = dust.w;
            dust = vec4((_e3020.xyz + (_e3023 * _e3019.xyz)), (_e3028 * _e3019.w));
        }
    }
    if (false) {
        vec4 _e3033 = dust;
        return SbOut(_e3033, vec4(min(scene_len_4, 60000.0), 0.0, 0.0, 0.0));
    }
    vec3 _e3041 = col_5;
    float _e3043 = dust.w;
    vec4 _e3045 = dust;
    col_5 = ((_e3041 * _e3043) + _e3045.xyz);
    if (have) {
        local_229 = (_e6 < 8.65);
    } else {
        local_229 = false;
    }
    bool _e3053 = local_229;
    if (_e3053) {
        float _e3054 = dust_far;
        vec4 _e3057 = lf_dust(ro_23, rd_27, _e3054, _e6, in_3.position.xy, sunc_16, amb_16, L_12);
        vec3 _e3058 = col_5;
        col_5 = ((_e3058 * _e3057.w) + _e3057.xyz);
        float _e3063 = dust_far;
        vec4 _e3064 = lf_trail(ro_23, rd_27, _e3063, _e6, sunc_16, amb_16);
        vec3 _e3065 = col_5;
        col_5 = ((_e3065 * _e3064.w) + _e3064.xyz);
    }
    if (have) {
        float _e3070 = near_t;
        vec4 _e3071 = sb_shock(ro_23, rd_27, _e3070, _e6, sunc_16, amb_16);
        float _e3073 = dust.w;
        float hide_1 = sqrt(_e3073);
        vec3 _e3075 = col_5;
        col_5 = ((_e3075 * mix(1.0, _e3071.w, hide_1)) + (_e3071.xyz * hide_1));
        float _e3083 = near_t;
        vec4 _e3086 = hd_shock(ro_23, rd_27, _e3083, _e6, in_3.position.xy, hide_1, sunc_16, amb_16);
        vec3 _e3087 = col_5;
        col_5 = ((_e3087 * _e3086.w) + _e3086.xyz);
    }
    if (have) {
        local_230 = (_e6 > SB_COLLAPSE);
    } else {
        local_230 = false;
    }
    bool _e3097 = local_230;
    if (_e3097) {
        vec3 _e3098 = col_5;
        float _e3099 = near_t;
        vec3 _e3100 = sb_glitter_light(ro_23, rd_27, _e3099, _e6, px_a_4, sunc_16, amb_16);
        float _e3102 = near_t;
        vec3 _e3103 = sb_spray_light(ro_23, rd_27, _e3102, _e6, px_a_4, sunc_16, amb_16);
        col_5 = ((_e3098 + _e3100) + _e3103);
    }
    if (have) {
        float _e3106 = sb_w(0u);
        int n_25 = int(_e3106);
        bool loop_init_68 = true;
        while(true) {
            if (!loop_init_68) {
                int _e3188 = i_59;
                i_59 = (_e3188 + 1);
            }
            loop_init_68 = false;
            int _e3112 = i_59;
            if ((_e3112 <= SB_NS)) {
            } else {
                break;
            }
            {
                int _e3115 = i_59;
                SbImpact _e3116 = sb_impact(_e3115, n_25);
                float a_57 = (_e6 - _e3116.hit);
                if (_e3116.ok) {
                    local_231 = (a_57 > 0.0);
                } else {
                    local_231 = false;
                }
                bool _e3125 = local_231;
                if (_e3125) {
                    local_232 = (a_57 < 1.5);
                } else {
                    local_232 = false;
                }
                bool _e3131 = local_232;
                if (_e3131) {
                    vec3 foot_5 = _e3116.foot;
                    float dist_1 = length((foot_5 - ro_23));
                    float _e3135 = flash;
                    flash = (_e3135 + ((exp((-(a_57) * 5.0)) * 0.5) / (1.0 + (dist_1 / 400.0))));
                    vec3 fp_4 = ((foot_5 + vec3(0.0, 6.0, 0.0)) - ro_23);
                    float ang_14 = acos(clamp(dot(normalize(fp_4), rd_27), -1.0, 1.0));
                    vec3 _e3160 = col_5;
                    col_5 = (_e3160 + ((vec3(1.0, 0.98, 0.95) * exp((-(a_57) * 14.0))) * ((exp((-(ang_14) / ((px_a_4 * 5.0) + 0.0015))) * 2.5) + (exp((-(ang_14) / 0.03)) * 0.25))));
                }
            }
        }
        vec3 _e3191 = col_5;
        float _e3192 = flash;
        float _e3202 = flash;
        col_5 = ((_e3191 * (1.0 + (_e3192 * 0.6))) + ((vec3(0.8, 0.85, 0.95) * _e3202) * 0.25));
        float snap_1 = ((exp((-(max((_e6 - SB_CRACK), 0.0)) * 11.0)) * step(SB_CRACK, _e6)) * mix(0.3, 0.55, nk_3));
        vec3 _e3222 = col_5;
        col_5 = ((_e3222 * (1.0 + snap_1)) + (((vec3(0.85, 0.9, 1.0) * snap_1) * 0.35) * mix(0.2, 1.0, nk_3)));
        float dim_2 = (smoothstep(SB_COLLAPSE, 15.03, _e6) * (1.0 - smoothstep(SB_HEAL, SB_HEALED, _e6)));
        float seen_by = (smoothstep(19.449999, 19.85, _e6) * (1.0 - smoothstep(21.15, 26.15, _e6)));
        vec3 _e3256 = col_5;
        vec3 _e3257 = col_5;
        col_5 = mix(_e3256, (_e3257 * vec3(0.86, 0.88, 0.95)), (dim_2 * 0.55));
        vec3 _e3266 = col_5;
        col_5 = (_e3266 * (1.0 - (0.16 * seen_by)));
    }
    vec3 _e3272 = col_5;
    vec3 _e3280 = hd_lens(_e3272, ro_23, _e6, in_3.position.xy, ((sunc_16 * 0.45) + (amb_16 * 0.9)));
    col_5 = _e3280;
    vec3 _e3281 = col_5;
    col_5 = mix(_e190, _e3281, fade_all);
    vec3 _e3283 = col_5;
    vec3 _e3287 = linear_to_srgb(max(_e3283, vec3(0.0)));
    return SbOut(vec4(_e3287, 1.0), vec4(0.0));
}

vec4 half_px_picture(ivec2 q_27) {
    vec4 _e13 = texelFetch(_group_0_binding_6_fs, ivec2(q_27.x, ((int(uvec2(textureSize(_group_0_binding_6_fs, 0).xy).y) - 1) - q_27.y)), 0);
    return _e13;
}

vec4 half_px_extra(ivec2 q_28) {
    vec4 _e13 = texelFetch(_group_0_binding_7_fs, ivec2(q_28.x, ((int(uvec2(textureSize(_group_0_binding_7_fs, 0).xy).y) - 1) - q_28.y)), 0);
    return _e13;
}

vec4 sb_up(vec2 pos, float len_1) {
    vec4 acc_8 = vec4(0.0);
    float sw = 0.0;
    float near_dz = 1000000000.0;
    vec4 near_c = vec4(0.0, 0.0, 0.0, 1.0);
    int k_44 = 0;
    ivec2 hs_4 = ivec2(uvec2(textureSize(_group_0_binding_6_fs, 0).xy));
    vec2 h_17 = ((floor(pos) * 0.5) - vec2(0.25));
    ivec2 i0_1 = ivec2(floor(h_17));
    vec2 f_34 = (h_17 - floor(h_17));
    float lp_7 = min(len_1, 60000.0);
    bool loop_init_69 = true;
    while(true) {
        if (!loop_init_69) {
            int _e86 = k_44;
            k_44 = (_e86 + 1);
        }
        loop_init_69 = false;
        int _e32 = k_44;
        if ((_e32 < 4)) {
        } else {
            break;
        }
        {
            int _e35 = k_44;
            int _e38 = k_44;
            ivec2 o_19 = ivec2((_e35 & 1), (_e38 >> 1u));
            ivec2 q_49 = min(max((i0_1 + o_19), ivec2(0)), (hs_4 - ivec2(1)));
            vec4 _e49 = half_px_picture(q_49);
            vec4 _e50 = half_px_extra(q_49);
            float bw = (((o_19.x == 1) ? f_34.x : (1.0 - f_34.x)) * ((o_19.y == 1) ? f_34.y : (1.0 - f_34.y)));
            float dz_1 = (abs((_e50.x - lp_7)) / max(lp_7, 1.0));
            float w_29 = (bw * exp((-(dz_1) * 24.0)));
            vec4 _e79 = acc_8;
            acc_8 = (_e79 + (_e49 * w_29));
            float _e82 = sw;
            sw = (_e82 + w_29);
            float _e84 = near_dz;
            if ((dz_1 < _e84)) {
                near_dz = dz_1;
                near_c = _e49;
            }
        }
    }
    float _e89 = sw;
    if ((_e89 < 0.001)) {
        vec4 _e92 = near_c;
        return _e92;
    }
    vec4 _e93 = acc_8;
    float _e94 = sw;
    return (_e93 / vec4(_e94));
}

void main() {
    StageIn in_2 = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    float _e4 = depth_at(in_2.uv);
    vec3 _e6 = world_offset(in_2.uv, _e4);
    bool _e8 = is_sky(_e4);
    float len_7 = (!(_e8) ? length(_e6) : 1000000000.0);
    vec4 _e15 = sb_up(in_2.position.xy, len_7);
    SbOut _e19 = skybreak(in_2, 2u, _e15, vec2(1000000000.0, 1.0));
    _fs2p_location0 = _e19.c;
    return;
}

