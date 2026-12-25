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
struct NlCol {
    float a;
    vec3 C;
    vec3 wind;
    float grown;
    float calm;
    float st;
    vec3 sr;
    vec3 surge;
    float bare;
    vec4 k0_;
    vec4 k1_;
    vec4 k2_;
    vec4 k3_;
    vec3 lo;
    vec3 hi;
};
struct NlPop {
    vec3 P;
    float s;
    float sz;
    vec3 c;
    float T;
    vec3 aside;
};
struct PlOut {
    vec4 c;
    vec4 e;
};
struct NlLight {
    vec3 L;
    vec3 sunc;
    vec3 amb;
    vec3 skyl;
    vec3 haze;
    float day;
    float warm;
    float sun_up;
};
struct NlBeamOut {
    vec4 core;
    vec3 glow;
    vec3 light;
};
struct NlBit {
    vec3 p;
    vec3 v;
    float s;
    float kind;
    float live;
};
const uint ORBITAL_STAGE = 0u;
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
const float NL_LEN = 52.0;
const float NL_MOON = 1.0;
const float NL_MOON_IN = -1.75;
const float NL_MOON_UP = -0.45;
const float NL_DROP = 23.8;
const float NL_HIT = 27.4;
const float NL_BURST = 12.0;
const float NL_STAR = 43.9;
const float NL_TREE_H = 114.0;
const float NL_STAR_Y = 78.5;
const float NL_ARM = 210.0;
const float NL_CRATER_R = 100.0;
const float NL_V = 343.0;
const float NL_G = 26.0;
const int NL_THROWS = 10;
const int NL_DUD = 9;
const uint NL_SLEIGH = 64u;
const uint NL_LAST = 68u;
const uint NL_STARW = 72u;
const uint NL_BEAM = 80u;
const uint NL_BEAM_W = 12u;
const uint NL_THROWN = 192u;
const uint NL_THROW_Y = 240u;
const uint NL_TRAIL = 304u;
const uint NL_TRAIL_W = 8u;
const int NL_TRAILS = 24;
const uint PL_HF = 512u;
const uint NL_WAY = 9736u;
const uint NL_FALL = 10600u;
const uint NL_CUT = 10744u;
const uint NL_CUT_W = 8u;
const int NL_CUTS = 27;
const uint NL_ORN = 10960u;
const int NL_ORNS = 32;
const uint NL_DB = 11088u;
const uint NL_DW = 8u;
const int NL_DEBRIS = 165;
const int NL_CLUMP = 5;
const int NL_CLUMPS = 33;
const uint NL_DC = 12408u;
const uint NL_DC_W = 9u;
const uint NL_THR = 13u;
const float PL_DM = 44.0;
const float PL_CHURN = 6.0;
const float NL_SC = 1.12;
const uint NL_NEAR_G0_ = 23268u;
const uint NL_SNOWLIT = 232u;
const uint NL_SNOWHAZE = 235u;
const uint NL_CAME = 22784u;
const int NL_CHUNKS = 44;
const uint NL_NEAR_STEP = 23269u;
const uint NL_NEAR_TRAIL = 23270u;
const uint NL_NEAR_SIX = 23274u;
const uint NL_NEAR_NODE = 23298u;
const uint NL_NEAR_SMOKING = 23400u;
const uint NL_NEAR_FOUR = 23496u;
const uint NL_NEAR_CLUMP = 23532u;
const uint NL_NEAR_BIT = 23664u;
const float NL_CAME_T0_ = 27.0;
const float NL_CAME_DT = 0.1;
const float NL_SNOW_R = 310.0;
const float NL_TOP = 206.0;
const float NL_POP_T = 6.6;
const float NL_GLINT = 42.35;
const float NL_MOON_N = 48.0;
const float NL_BITS_T = 17.0;
const float NL_COLD = 0.75;
const float NL_HOLD = 3.0;
const float NL_THAW = 11.0;
const uint NL_FROST = 13568u;
const int NL_FROST_W = 256;
const int NL_FROST_H = 144;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

vec2 pl_px = vec2(0.0);

bool nl_ember = false;

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

uint md_len_read() {
    uvec2 d_12 = uvec2(textureSize(_group_0_binding_5_fs, 0).xy);
    uvec4 _e10 = texelFetch(_group_0_binding_5_fs, ivec2(0, (int(d_12.y) - 1)), 0);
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
    float n_6 = _group_0_binding_4_fs.view_params.x;
    float f_11 = _group_0_binding_4_fs.view_params.y;
    return ((n_6 * f_11) / ((depth_1 * (f_11 - n_6)) + n_6));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_29 = (_e16 * ndc);
    return (p_29.xyz / vec3(p_29.w));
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
    vec3 hi_1 = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi_1, lo_1, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_2 = (c_2 * 12.92);
    vec3 hi_2 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_2, lo_2, lessThanEqual(c_2, vec3(0.0031308)));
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
    int i_50 = int((_e5 + 0.5));
    if ((i_50 <= 0)) {
        return c_3;
    }
    switch(i_50) {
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
    vec2 i_51 = floor(p_2);
    vec2 f_12 = fract(p_2);
    vec2 u_8 = ((f_12 * f_12) * (vec2(3.0) - (2.0 * f_12)));
    float _e10 = hash21_(i_51);
    float _e15 = hash21_((i_51 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_51 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_51 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_8.x), mix(_e20, _e25, u_8.x), u_8.y);
}

float fbm(vec2 p_3) {
    vec2 o_11 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_11);
    vec2 q2_ = ((q1_ * 2.03) + o_11);
    vec2 q3_ = ((q2_ * 2.03) + o_11);
    vec2 q4_ = ((q3_ * 2.03) + o_11);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_52 = floor(p_4);
    vec3 f_13 = fract(p_4);
    vec3 u_9 = ((f_13 * f_13) * (vec3(3.0) - (2.0 * f_13)));
    float _e10 = hash31_(i_52);
    float _e16 = hash31_((i_52 + vec3(1.0, 0.0, 0.0)));
    float a_26 = mix(_e10, _e16, u_9.x);
    float _e24 = hash31_((i_52 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_52 + vec3(1.0, 1.0, 0.0)));
    float b_16 = mix(_e24, _e30, u_9.x);
    float _e38 = hash31_((i_52 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_52 + vec3(1.0, 0.0, 1.0)));
    float c_23 = mix(_e38, _e44, u_9.x);
    float _e52 = hash31_((i_52 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_52 + vec3(1.0, 1.0, 1.0)));
    float d_13 = mix(_e52, _e58, u_9.x);
    return mix(mix(a_26, b_16, u_9.y), mix(c_23, d_13, u_9.y), u_9.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_12 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_8 = ((q_12 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_12);
    float _e22 = vnoise3_(r_8);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_11 = ((x * 747796405u) + 2891336453u);
    uint w_5 = (((s_11 >> ((s_11 >> 28u) + 4u)) ^ s_11) * 277803737u);
    return ((w_5 >> 22u) ^ w_5);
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
    vec2 i_53 = floor(p_8);
    vec2 f_14 = fract(p_8);
    vec2 u_10 = ((f_14 * f_14) * (vec2(3.0) - (2.0 * f_14)));
    float _e10 = fh21_(i_53);
    float _e15 = fh21_((i_53 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_53 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_53 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_10.x), mix(_e22, _e27, u_10.x), u_10.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_54 = floor(p_10);
    vec3 f_15 = fract(p_10);
    vec3 u_11 = ((f_15 * f_15) * (vec3(3.0) - (2.0 * f_15)));
    float _e10 = fh31_(i_54);
    float _e16 = fh31_((i_54 + vec3(1.0, 0.0, 0.0)));
    float a_27 = mix(_e10, _e16, u_11.x);
    float _e24 = fh31_((i_54 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_54 + vec3(1.0, 1.0, 0.0)));
    float b_17 = mix(_e24, _e30, u_11.x);
    float _e38 = fh31_((i_54 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_54 + vec3(1.0, 0.0, 1.0)));
    float c_24 = mix(_e38, _e44, u_11.x);
    float _e52 = fh31_((i_54 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_54 + vec3(1.0, 1.0, 1.0)));
    float d_14 = mix(_e52, _e58, u_11.x);
    return mix(mix(a_27, b_17, u_11.y), mix(c_24, d_14, u_11.y), u_11.z);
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
    float s_12 = sin(_e0);
    return vec4(c_25, s_12, -(s_12), c_25);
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
    float len_1 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_1));
    vec2 nrm = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_12 = clamp((dot(ap, dir_1) / len_1), 0.0, 1.0);
    float _e23 = bolt_disp(len_1, u_12, seed_1, tq_1);
    float off_1 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_12 * len_1));
    float d_15 = length(vec2(off_1, along));
    float w_6 = (wid * (1.0 - (0.75 * u_12)));
    float core_2 = exp(-(pow((d_15 / w_6), 2.0)));
    float g_4 = (1.0 / (1.0 + pow((d_15 / (w_6 * 3.0)), 2.0)));
    return vec3(core_2, (g_4 * g_4), u_12);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_13 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_16 = length((p_14 - (a_2 + (ab_1 * u_13))));
    float ww = (w * (1.0 - (0.65 * u_13)));
    return vec2(exp(-(pow((d_16 / ww), 2.0))), (1.0 / (1.0 + pow((d_16 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_28 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_17 = ((r * cos(a_28)) - (R * 0.5));
    return (exp(-(pow((d_17 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_15 = (d_2 * 140.0);
    vec3 f_16 = (fract(q_15) - vec3(0.5));
    float _e11 = fh31_((floor(q_15) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_16, f_16)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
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
    float s_13 = sin(ang_1);
    return (((v_3 * c_27) + (cross(a_3, v_3) * s_13)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_27)));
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
    float z_1 = sqrt(clamp((1.0 - (rs / max(r_3, 0.001))), 0.0, 1.0));
    return vec3(pow(z_1, 0.7), pow(z_1, 1.6), pow(z_1, 2.6));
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
    float tn_1 = max(max(tlo.x, tlo.y), tlo.z);
    float tf = min(min(thi.x, thi.y), thi.z);
    if (!((tf < tn_1))) {
        local_2 = (tn_1 < 0.0);
    } else {
        local_2 = true;
    }
    bool _e74 = local_2;
    if (!(_e74)) {
        local_3 = (length(((rd * tn_1) - H)) < rs_1);
    } else {
        local_3 = true;
    }
    bool _e83 = local_3;
    if (_e83) {
        return vec4(-1.0);
    }
    return vec4(tn_1, (ro_l + (rd_l * tn_1)));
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
    float s_14 = (min(ft, BH_END) - _e24);
    if ((s_14 <= 0.0)) {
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
    float ub = (s_14 / T_in);
    float l0_3 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_3) / _e32) * sqrt(((_e32 + l0_3) / _e32)));
    float u_14 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_14);
    float th_1 = (_e31 - (((3.0 + (3.0 * _e37)) * u_14) * u_14));
    float lift = smoothstep(0.0, 0.45, u_14);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th_1), 0.0, sin(th_1)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_14));
    vec3 dp = (H_1 + (((E1_ * cos(th_1)) + (E2_ * sin(th_1))) * _e89));
    c_10 = (mix(gp, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_14);
    float _e163 = bh_tide_max(_e32, l0_3, _e89, u_14, lag_2);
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
    pc.tide = vec4(_e32, l0_3, u_14, lag_2);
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
    float tc = dot(H_2, rd_1);
    float b_18 = length((H_2 - (rd_1 * tc)));
    float t0_2 = max((tc - infl), 0.0);
    if ((b_18 < infl)) {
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
                float r_9 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_9);
                if ((r_9 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_9 > 12.5)) {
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
                float dt_1 = clamp(((r_9 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_ = (r_9 * r_9);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_9))) * dt_1)));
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
                float s0_1 = dot(prev, n_1);
                vec3 _e144 = pp;
                float s1_1 = dot(_e144, n_1);
                if ((disk_env > 0.001)) {
                    local_13 = ((s0_1 * s1_1) < 0.0);
                } else {
                    local_13 = false;
                }
                bool _e154 = local_13;
                if (_e154) {
                    vec3 _e155 = pp;
                    vec3 x_11 = mix(prev, _e155, (s0_1 / (s0_1 - s1_1)));
                    float dr = length(x_11);
                    if ((dr > 2.34)) {
                        local_14 = (dr < DISK_OUT);
                    } else {
                        local_14 = false;
                    }
                    bool _e167 = local_14;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_11, e1_), dot(x_11, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_16 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_16 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_11));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_5 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_5) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_5 * g_5) * g_5), 4.0)) * 1.6));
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
            bool on_3 = local_16;
            if (!(on_3)) {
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
    vec3 i_55 = floor(p_15);
    vec3 f_17 = (p_15 - i_55);
    vec3 u_15 = (((f_17 * f_17) * f_17) * ((f_17 * ((f_17 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_55);
    float n000_ = dot(_e15, f_17);
    vec3 _e22 = grad3_((i_55 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_17 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_55 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_17 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_55 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_17 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_55 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_17 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_55 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_17 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_55 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_17 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_55 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_17 - vec3(1.0, 1.0, 1.0)));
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
    vec2 i_56 = floor(p_17);
    vec2 f_18 = (p_17 - i_56);
    vec2 u_16 = (((f_18 * f_18) * f_18) * ((f_18 * ((f_18 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_56);
    float a_29 = dot(_e15, f_18);
    vec2 _e21 = grad2_((i_56 + vec2(1.0, 0.0)));
    float b_19 = dot(_e21, (f_18 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_56 + vec2(0.0, 1.0)));
    float c_28 = dot(_e31, (f_18 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_56 + vec2(1.0, 1.0)));
    float d_18 = dot(_e41, (f_18 - vec2(1.0, 1.0)));
    return ((mix(mix(a_29, b_19, u_16.x), mix(c_28, d_18, u_16.x), u_16.y) * 0.9) + 0.5);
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
    uint i_57 = uint(fi_4);
    uint s_15 = uint(seed_11);
    float _e5 = mh(i_57, s_15, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_57, s_15, 6u);
        uint c_29 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_29, s_15, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_29, s_15, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_57, s_15, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_57, s_15, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_29, s_15, 3u);
        float _e54 = mh(i_57, s_15, 9u);
        return vec3(pos, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_57, s_15, 1u);
    float a_30 = (_e60 * TAU);
    float _e65 = mh(i_57, s_15, 2u);
    float r_10 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_57, s_15, 3u);
    return vec3((cos(a_30) * r_10), (sin(a_30) * r_10), (2.5 + (9.5 * _e75)));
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
    float den_2 = (l2_1 - (rab * rab));
    s_1 = clamp(((den_2 > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den_2) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_9 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_9) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_9) - (a_5 + (ab_2 * _e37)))), t_9, _e42);
}

float ms_sweep(float t_1) {
    float s_16 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_16 * s_16) * (3.0 - (2.0 * s_16)));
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
        float u_17 = (td / MS_OUT);
        float lead = (((MS_FAR * u_17) * u_17) * u_17);
        float lag_3 = (MS_FAR * pow(u_17, 4.5));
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
        float s_17 = (1.0 + (70.0 * exp((-(ta_2) * 13.0))));
        if (up_2) {
            f.sy = s_17;
        } else {
            f.sx = s_17;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_17 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_18 = clamp((ta_2 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_18), 4.0)));
            float s_18 = max((1.0 - pow((1.0 - u_18), 2.2)), 0.002);
            f.sx = s_18;
            f.sz = s_18;
            f.sy = s_18;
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
    vec2 r_11 = (p_19 - f_1.c);
    return vec2(((((dot(r_11, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_11, f_1.sd) / f_1.sz));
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
    vec2 a_31 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_31.x - MS_HL) + inset), (((a_31.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_31.x + a_31.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_31.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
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
        float cell_2 = floor((q_4.x / 140.0));
        float bay = max((abs((q_4.x - ((cell_2 + 0.5) * 140.0))) - 36.0), (176.0 - abs(q_4.y)));
        float _e49 = d_4;
        float _e58 = fh21_(vec2(cell_2, ((sign(q_4.y) * 3.0) + 11.0)));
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
    float u_19 = clamp((dot((_e50 - pa), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa + (ab_3 * u_19)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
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
    float e_4 = min(min(fr.x, (size_2.x - fr.x)), min(fr.y, (size_2.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_4)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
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
    vec3 e_5 = mix(ground_1, (grey * 1.1), smoothstep(-0.28, 0.0, r_4.y));
    vec3 glare = (((vec3(1.0, 0.88, 0.7) * pow(max(dot(r_4, normalize(vec3(sun.x, -(abs(sun.y)), sun.z))), 0.0), 24.0)) * 1.1) * day);
    return (mix(e_5, (grey * 0.9), smoothstep(0.0, 0.5, r_4.y)) + glare);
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
    vec2 q_17 = h.q;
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
    float _e78 = fh21_((floor((q_17 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_17.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_4 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_17.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_4);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_17, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_17 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_17 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_17 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_17.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_17.x * 0.015), (q_17.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_17 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_17 / _e123.zw))))) {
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
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_17.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_17.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_17.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_26 = (abs(q_17.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_17.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_17 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_17.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin_1 = smoothstep(0.3, 0.7, fract(((q_17.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin_1)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_17.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc = floor((q_17 / vec2(16.0)));
            float _e490 = fh21_((sc + vec2(5.0, 83.0)));
            vec2 dv = (q_17 - ((sc + vec2(0.5)) * 16.0));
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
        float _e579 = ms_tier(q_17, h.kind);
        float edge_1 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_17);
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
        float _e620 = ms_line((abs((fract(((q_17.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_17.x / 120.0) + 0.5)), (floor((q_17.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_17.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_17, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow));
        if ((h.kind > 0)) {
            float row = floor((q_17.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_17.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_17.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_19 = length((q_17 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_19, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_4) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_17.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_20 = length((q_17 - vec2(lx, (sign(q_17.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_17.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_20, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_6 = (q_17 - vec2(70.0, 0.0));
            float re = length(e_6);
            float ae = atan(e_6.y, e_6.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_6 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
            float ribs = smoothstep(0.2, 0.6, (abs((fract(((ae / 1.0471976) * 4.0)) - 0.5)) * 2.0));
            tone = (0.45 + (0.4 * ribs));
            rough = 0.5;
            vec3 hot_2 = mix(vec3(0.15, 1.8, 0.35), vec3(3.5, 5.0, 3.6), core);
            vec3 _e854 = emit;
            emit = (_e854 + (hot_2 * (((1.0 - smoothstep(5.0, (5.0 + fp_2), de)) * (((0.3 * on_4) + (7.0 * core)) + (6.0 * beam))) + (exp((-(de) / 6.0)) * ((0.2 * on_4) + (2.5 * core))))));
            vec3 _e883 = emit;
            emit = (_e883 + ((vec3(4.5, 6.0, 4.5) * (1.0 - smoothstep(9.0, (9.0 + fp_2), re))) * (((0.2 * on_4) + (10.0 * core)) + (10.0 * beam))));
            vec3 _e905 = emit;
            float _e909 = ms_line((re - 18.0), 0.6, fp_2);
            float _e913 = ms_line((re - 42.0), 0.8, fp_2);
            emit = (_e905 + ((green * (_e909 + _e913)) * glow));
        } else {
            if ((h.kind == 6)) {
                vec2 hq = (q_17 - vec2(-290.0, 0.0));
                float _e937 = ms_line((abs((fract(((hq.y / 16.0) + 0.5)) - 0.5)) * 16.0), 1.2, fp_2);
                float docked = max(((abs((fract((hq.x / 30.0)) - 0.5)) * 30.0) - 9.0), ((abs((fract((hq.y / 16.0)) - 0.5)) * 16.0) - 4.0));
                float _e965 = fh21_(floor((hq / vec2(30.0))));
                tone = (0.35 * (0.8 + (0.4 * _e965)));
                rough = 0.7;
                vec3 inner = ((vec3(0.8, 1.6, 0.9) * (0.25 + (1.2 * _e937))) * on_4);
                vec3 _e983 = emit;
                emit = (_e983 + (inner * ((docked < 0.0) ? 0.1 : 1.0)));
            } else {
                if ((h.kind == 3)) {
                    int k_17 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_17 + vec2(1.0, 0.0)), k_17);
                    float _e1017 = ms_tier((q_17 - vec2(1.0, 0.0)), k_17);
                    float _e1023 = ms_tier((q_17 + vec2(0.0, 1.0)), k_17);
                    float _e1028 = ms_tier((q_17 - vec2(0.0, 1.0)), k_17);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_17);
                    } else {
                        vec2 hq_1 = (q_17 - vec2(-290.0, 0.0));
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
                float u_20 = ((h.kind == 5) ? (atan(q_17.y, (q_17.x - MS_EM_X)) * MS_EYE_R) : dot(q_17, vec2(-(_e1076), _e1079)));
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
                emit = (_e1173 + (((((vec3(0.45, 1.5, 0.5) * win) * clamp((1.6 - (fp_2 / 2.5)), 0.0, 1.0)) * boost) * on_4) * ((h.kind == 7) ? 2.0 : 1.0)));
                vec3 _e1195 = emit;
                float _e1200 = ms_line((MS_TOP - h.h), 0.8, fp_2);
                emit = (_e1195 + (((green * _e1200) * glow) * ((h.kind == 3) ? 1.0 : 0.0)));
                if ((h.kind == 3)) {
                    float _e1217 = n2_.x;
                    local_33 = (_e1217 > 0.8);
                } else {
                    local_33 = false;
                }
                bool _e1221 = local_33;
                if (_e1221) {
                    local_34 = (q_17.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_17.y / 14.0)) - 0.5)) * 14.0);
                    float _e1238 = tone;
                    tone = (_e1238 * mix(1.0, (0.5 + (0.6 * smoothstep(1.0, 3.0, rib))), clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0)));
                    vec3 _e1254 = emit;
                    float _e1260 = ms_line(abs((h.h - 75.0)), 1.2, fp_2);
                    emit = (_e1254 + (((green * _e1260) * (0.4 + glow)) * 1.5));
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
                    float r_12 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_17.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_21 = length(vec2((q_17.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_36 = (d_21 < (r_12 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_21, r_12)));
                        float _e1323 = ms_line((d_21 - r_12), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_12 * 0.2), r_12, d_21)) * 1.2));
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
    vec3 n_7 = normalize((((vec3(f_5.ax.x, 0.0, f_5.ax.y) * _e1357) + vec3(0.0, _e1360, 0.0)) + (vec3(f_5.sd.x, 0.0, f_5.sd.y) * _e1372)));
    vec3 r_13 = reflect(rd_5, n_7);
    float cosv = max(dot(-(rd_5), n_7), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_13, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_13, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_7, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_7, sun_1), 0.0)));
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
        float vis_1 = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_8), 2.0)))) * (3.0 / w_8)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis_1) * k_7));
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
                float vis_2 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_9), 2.0)))) * (16.0 / w_9)) * (1.0 - _e236.z)) * 0.8) * vis_2) * k_7));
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
                float a_32 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_32) * 30.0)), (sin(a_32) * 30.0)));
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
                float vis_3 = (_e72 ? 0.0 : 1.0);
                int _e78 = i_10;
                float flick_1 = (0.8 + (0.2 * sin(((time_3 * 40.0) + (float(_e78) * 2.1)))));
                vec3 _e88 = add_1;
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_10 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_10 * 2.5)), 2.0))))) * (1.2 / w_10)) * conv_env) * flick_1) * vis_3) * k_8));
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
            float vis_4 = (_e160 ? 0.2 : 1.0);
            vec3 _e164 = add_1;
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_1), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_1))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_1 * 5.0)))) * 0.4)) * core_env) * vis_4) * k_8));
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

vec3 pl_v3_(uint i_12) {
    float _e1 = pl_w(i_12);
    float _e4 = pl_w((i_12 + 1u));
    float _e7 = pl_w((i_12 + 2u));
    return vec3(_e1, _e4, _e7);
}

bool nl_by(uint b_6, vec3 C, vec3 rd_7, float more) {
    float _e6 = pl_w((b_6 + 3u));
    if ((_e6 <= 0.0)) {
        return false;
    }
    vec3 _e10 = pl_v3_(b_6);
    vec3 m_6 = (C + _e10);
    float r_14 = (_e6 + (more * (length(m_6) + _e6)));
    vec3 q_18 = (m_6 - (rd_7 * max(dot(rd_7, m_6), 0.0)));
    return (dot(q_18, q_18) < (r_14 * r_14));
}

vec3 pl_wind() {
    float _e1 = pl_w(3u);
    float _e3 = pl_w(4u);
    return vec3(_e1, 0.0, _e3);
}

uint nl_flags() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].w;
    return uint((_e4 + 0.5));
}

bool nl_soft() {
    bool local_60 = false;
    uint _e0 = nl_flags();
    if (!(((_e0 & 2u) != 0u))) {
        float _e9 = pl_w(76u);
        local_60 = (_e9 > 0.5);
    } else {
        local_60 = true;
    }
    bool _e13 = local_60;
    return _e13;
}

vec3 nl_rgb(uint c_12) {
    vec3 _e18 = srgb_to_linear((vec3(float(((c_12 >> 16u) & 255u)), float(((c_12 >> 8u) & 255u)), float((c_12 & 255u))) / vec3(255.0)));
    return _e18;
}

uint nl_word(uint i_13) {
    uint _e1 = md_len();
    if ((i_13 >= _e1)) {
        return 0u;
    }
    uint _e4 = md_at(i_13);
    return _e4;
}

float smin(float a_8, float b_7, float k_9) {
    float h_7 = clamp((0.5 + ((0.5 * (b_7 - a_8)) / k_9)), 0.0, 1.0);
    return (mix(b_7, a_8, h_7) - ((k_9 * h_7) * (1.0 - h_7)));
}

float smax(float a_9, float b_8, float k_10) {
    float _e5 = smin(-(a_9), -(b_8), k_10);
    return -(_e5);
}

float ease5_(float u0_) {
    float u_21 = clamp(u0_, 0.0, 1.0);
    return (((u_21 * u_21) * u_21) * ((u_21 * ((u_21 * 6.0) - 15.0)) + 10.0));
}

float step5_(float a_10, float b_9, float x_8) {
    float _e6 = ease5_(((x_8 - a_10) / (b_9 - a_10)));
    return _e6;
}

vec2 rot2_(vec2 v_6, float a_11) {
    float c_31 = cos(a_11);
    float s_19 = sin(a_11);
    return vec2(((v_6.x * c_31) - (v_6.y * s_19)), ((v_6.x * s_19) + (v_6.y * c_31)));
}

vec2 pl_box(vec3 rd_8, vec3 lo, vec3 hi) {
    vec3 inv_1 = (vec3(1.0) / mix(rd_8, vec3(1e-6), lessThan(abs(rd_8), vec3(1e-6))));
    vec3 ta_3 = (lo * inv_1);
    vec3 tb_1 = (hi * inv_1);
    vec3 tmin = min(ta_3, tb_1);
    vec3 tmax = max(ta_3, tb_1);
    return vec2(max(max(tmin.x, tmin.y), max(tmin.z, 0.0)), min(min(tmax.x, tmax.y), tmax.z));
}

vec2 nl_ball(vec3 rd_9, vec3 c_13, float r_5) {
    float b_20 = dot(rd_9, c_13);
    vec3 q_19 = (c_13 - (rd_9 * b_20));
    float h_8 = ((r_5 * r_5) - dot(q_19, q_19));
    if ((h_8 <= 0.0)) {
        return vec2(1.0, 0.0);
    }
    float s_20 = sqrt(h_8);
    return vec2(max((b_20 - s_20), 0.0), (b_20 + s_20));
}

vec3 nl_cr(vec3 p0_1, vec3 p1_, vec3 p2_, vec3 p3_, float f_9) {
    float f2_ = (f_9 * f_9);
    float f3_ = (f2_ * f_9);
    return (0.5 * ((((2.0 * p1_) + ((p2_ - p0_1) * f_9)) + (((((2.0 * p0_1) - (5.0 * p1_)) + (4.0 * p2_)) - p3_) * f2_)) + (((((3.0 * p1_) - p0_1) - (3.0 * p2_)) + p3_) * f3_)));
}

vec3 nl_samp(uint at, int n_2, int i_14) {
    vec3 _e11 = pl_v3_((at + (3u * uint(min(max(i_14, 0), (n_2 - 1))))));
    return _e11;
}

vec3 nl_way(float t_4) {
    float _e2 = pl_w(0u);
    int n_8 = int((_e2 + 0.5));
    float _e7 = pl_w(1u);
    float _e10 = pl_w(2u);
    float u_22 = ((t_4 - _e7) / max(_e10, 0.001));
    int i_58 = int(floor(u_22));
    vec3 _e19 = nl_samp(NL_WAY, n_8, (i_58 - 1));
    vec3 _e21 = nl_samp(NL_WAY, n_8, i_58);
    vec3 _e25 = nl_samp(NL_WAY, n_8, (i_58 + 1));
    vec3 _e29 = nl_samp(NL_WAY, n_8, (i_58 + 2));
    vec3 _e32 = nl_cr(_e19, _e21, _e25, _e29, (u_22 - floor(u_22)));
    return _e32;
}

vec3 nl_fall(float t_5) {
    float _e2 = pl_w(5u);
    int n_9 = int((_e2 + 0.5));
    float _e7 = pl_w(6u);
    float _e10 = pl_w(7u);
    float u_23 = ((t_5 - _e7) / max(_e10, 0.001));
    int i_59 = int(floor(u_23));
    vec3 _e19 = nl_samp(NL_FALL, n_9, (i_59 - 1));
    vec3 _e21 = nl_samp(NL_FALL, n_9, i_59);
    vec3 _e25 = nl_samp(NL_FALL, n_9, (i_59 + 1));
    vec3 _e29 = nl_samp(NL_FALL, n_9, (i_59 + 2));
    vec3 _e32 = nl_cr(_e19, _e21, _e25, _e29, (u_23 - floor(u_23)));
    return _e32;
}

vec3 nl_thrown(int i_15, float t_6) {
    uint b_21 = (NL_THR + (5u * uint(i_15)));
    float _e7 = pl_w(b_21);
    float _e10 = pl_w((b_21 + 1u));
    vec3 _e11 = nl_way(_e7);
    float _e14 = pl_w((b_21 + 2u));
    float _e18 = pl_w((NL_THROW_Y + uint(i_15)));
    float _e21 = pl_w((b_21 + 3u));
    vec3 p1_1 = vec3(_e14, _e18, _e21);
    float u_24 = clamp(((t_6 - _e7) / max((_e10 - _e7), 0.1)), 0.0, 1.0);
    float T = (_e10 - _e7);
    float c_32 = ((1.0 - exp(((-0.35 * u_24) * T))) / (1.0 - exp((-0.35 * T))));
    return vec3(mix(_e11.x, p1_1.x, c_32), (mix(_e11.y, p1_1.y, u_24) + ((((17.0 * T) * T) * u_24) * (1.0 - u_24))), mix(_e11.z, p1_1.z, c_32));
}

vec3 nl_pcol(int i_16) {
    int k_18 = (i_16 % 5);
    if ((k_18 == 0)) {
        return vec3(1.0, 0.05, 0.04);
    }
    if ((k_18 == 1)) {
        return vec3(0.05, 0.8, 0.2);
    }
    if ((k_18 == 2)) {
        return vec3(1.0, 0.55, 0.08);
    }
    if ((k_18 == 3)) {
        return vec3(0.12, 0.42, 1.0);
    }
    return vec3(0.85, 0.1, 0.6);
}

float pl_gref(float r_6, vec3 me, vec3 C_1, float dme) {
    return mix(0.0, (me.y - C_1.y), smoothstep(0.0, max(dme, 1.0), r_6));
}

vec2 pl_land(vec2 q_7, float gref) {
    float _e3 = pl_w(PL_HF);
    if ((_e3 < 2.0)) {
        return vec2(gref, 0.0);
    }
    uint n_10 = uint((_e3 + 0.5));
    uint _e11 = md_len();
    if ((_e11 < (520u + (n_10 * n_10)))) {
        return vec2(gref, 0.0);
    }
    float _e19 = pl_w(513u);
    float step_ = ((2.0 * _e19) / (_e3 - 1.0));
    vec2 fc_1 = clamp(((q_7 + vec2(_e19)) / vec2(step_)), vec2(0.0), vec2((_e3 - 1.001)));
    uvec2 i0_ = uvec2(floor(fc_1));
    vec2 t_10 = (fc_1 - floor(fc_1));
    uint b_22 = ((520u + (i0_.y * n_10)) + i0_.x);
    uint _e45 = md_at(b_22);
    uint _e48 = md_at((b_22 + 1u));
    uint _e50 = md_at((b_22 + n_10));
    uint _e54 = md_at(((b_22 + n_10) + 1u));
    uvec4 c_33 = uvec4(_e45, _e48, _e50, _e54);
    vec4 hv_2 = ((vec4((c_33 & uvec4(65535u))) / vec4(8.0)) - vec4(512.0));
    vec4 sv = (vec4(((c_33 >> uvec4(16u)) & uvec4(255u))) / vec4(255.0));
    float g_6 = mix(mix(hv_2.x, hv_2.y, t_10.x), mix(hv_2.z, hv_2.w, t_10.x), t_10.y);
    float sh = mix(mix(sv.x, sv.y, t_10.x), mix(sv.z, sv.w, t_10.x), t_10.y);
    float e_7 = smoothstep(-(step_), (3.0 * step_), (max(abs(q_7.x), abs(q_7.y)) - _e19));
    return vec2(g_6, (sh * (1.0 - e_7)));
}

float pl_g0_() {
    float _e1 = pl_w(NL_NEAR_G0_);
    return _e1;
}

float nl_vl(ivec2 i_17, uint seed_17) {
    uvec2 u_25 = uvec2(i_17);
    float _e11 = mh(((u_25.x * 73856093u) ^ (u_25.y * 19349663u)), seed_17, 77u);
    return _e11;
}

float nl_vn(ivec2 b_10, float scale, uint seed_18) {
    vec2 f_19 = (vec2(b_10) / vec2(scale));
    vec2 i_60 = floor(f_19);
    vec2 t_11 = (f_19 - i_60);
    vec2 s_21 = ((t_11 * t_11) * (vec2(3.0) - (2.0 * t_11)));
    ivec2 c_34 = ivec2(i_60);
    float _e16 = nl_vl(c_34, seed_18);
    float _e21 = nl_vl((c_34 + ivec2(1, 0)), seed_18);
    float _e28 = nl_vl((c_34 + ivec2(0, 1)), seed_18);
    float _e33 = nl_vl((c_34 + ivec2(1, 1)), seed_18);
    return mix(mix(_e16, _e21, s_21.x), mix(_e28, _e33, s_21.x), s_21.y);
}

vec2 nl_lies(ivec2 b_11, float r_7, uint seed_19) {
    float cover = 0.0;
    vec2 _e3 = anchor_xz();
    ivec2 w_11 = (b_11 + ivec2(floor(_e3)));
    uvec2 u_26 = uvec2(w_11);
    float _e11 = nl_vn(w_11, 15.0, (seed_19 ^ 1297u));
    float _e17 = nl_vn(w_11, 4.5, (seed_19 ^ 1298u));
    float n_11 = ((0.62 * _e11) + (0.38 * _e17));
    float _e29 = mh(((u_26.x * 7919u) + (u_26.y * 104729u)), seed_19, 1299u);
    cover = ((0.8 + (0.12 * smoothstep(118.0, 150.0, r_7))) * (1.0 - (smoothstep(215.0, NL_SNOW_R, r_7) * 0.8)));
    float _e46 = cover;
    cover = mix(0.66, _e46, smoothstep(90.0, 104.0, r_7));
    float _e52 = cover;
    return (vec2(_e52) - (vec2(0.5) + ((vec2((n_11 + (0.16 * (_e29 - 0.5))), ((0.62 * _e11) + 0.19)) - vec2(0.5)) * 1.75)));
}

float nl_owed(ivec2 b_12, float time_4) {
    bool local_61 = false;
    bool local_62 = false;
    vec2 _e2 = anchor_xz();
    ivec2 t_12 = ivec2(floor(_e2));
    ivec2 c_35 = ((((b_12 + t_12) >> uvec2(4u)) - (t_12 >> uvec2(4u))) + ivec2(22));
    if (!((min(c_35.x, c_35.y) < 0))) {
        local_61 = (max(c_35.x, c_35.y) >= NL_CHUNKS);
    } else {
        local_61 = true;
    }
    bool _e30 = local_61;
    if (!(_e30)) {
        uint _e34 = md_len();
        local_62 = (_e34 < 23268u);
    } else {
        local_62 = true;
    }
    bool _e38 = local_62;
    if (_e38) {
        return 1.0;
    }
    uint i_61 = uint(((c_35.y * NL_CHUNKS) + c_35.x));
    uint _e50 = md_at((NL_CAME + (i_61 >> 2u)));
    uint v_9 = ((_e50 >> (8u * (i_61 & 3u))) & 255u);
    return ((v_9 > 0u) ? (1.0 - smoothstep(0.5, 1.9, ((time_4 - NL_CAME_T0_) - (NL_CAME_DT * float(v_9))))) : 1.0);
}

vec3 nl_facing(vec2 uv_4, vec3 rel) {
    vec4 _e4 = _group_0_binding_4_fs.resolution;
    vec2 e_8 = _e4.zw;
    float _e14 = depth_at((uv_4 - vec2(e_8.x, 0.0)));
    vec3 _e15 = world_offset((uv_4 - vec2(e_8.x, 0.0)), _e14);
    vec3 x0_1 = (rel - _e15);
    float _e25 = depth_at((uv_4 + vec2(e_8.x, 0.0)));
    vec3 _e26 = world_offset((uv_4 + vec2(e_8.x, 0.0)), _e25);
    vec3 x1_1 = (_e26 - rel);
    float _e36 = depth_at((uv_4 - vec2(0.0, e_8.y)));
    vec3 _e37 = world_offset((uv_4 - vec2(0.0, e_8.y)), _e36);
    vec3 y0_ = (rel - _e37);
    float _e47 = depth_at((uv_4 + vec2(0.0, e_8.y)));
    vec3 _e48 = world_offset((uv_4 + vec2(0.0, e_8.y)), _e47);
    vec3 y1_ = (_e48 - rel);
    vec3 n_12 = cross(((dot(x0_1, x0_1) < dot(x1_1, x1_1)) ? x0_1 : x1_1), ((dot(y0_, y0_) < dot(y1_, y1_)) ? y0_ : y1_));
    return normalize((((dot(n_12, rel) > 0.0) ? -(n_12) : n_12) + vec3(0.0, 1e-9, 0.0)));
}

float nl_level(vec2 uv_5, float k_11) {
    vec4 _e4 = _group_0_binding_4_fs.resolution;
    vec2 e_9 = (_e4.zw * k_11);
    vec2 x0_2 = (uv_5 - vec2(e_9.x, 0.0));
    vec2 x1_2 = (uv_5 + vec2(e_9.x, 0.0));
    vec2 y0_1 = (uv_5 - vec2(0.0, e_9.y));
    vec2 y1_1 = (uv_5 + vec2(0.0, e_9.y));
    float _e23 = depth_at(x1_2);
    vec3 _e24 = world_offset(x1_2, _e23);
    float _e25 = depth_at(x0_2);
    vec3 _e26 = world_offset(x0_2, _e25);
    float _e28 = depth_at(y1_1);
    vec3 _e29 = world_offset(y1_1, _e28);
    float _e30 = depth_at(y0_1);
    vec3 _e31 = world_offset(y0_1, _e30);
    vec3 n_13 = cross((_e24 - _e26), (_e29 - _e31));
    return (abs(n_13.y) / max(length(n_13), 1e-9));
}

float nl_haze(float d_6) {
    float _e2 = pl_w(NL_SNOWHAZE);
    if ((_e2 < 0.5)) {
        return 0.0;
    }
    vec3 _e7 = pl_v3_(237u);
    float _e9 = pl_w(236u);
    float e_10 = (d_6 - _e9);
    return clamp(((e_10 < 32.0) ? (_e7.x * clamp((e_10 / 32.0), 0.0, 1.0)) : ((e_10 < 160.0) ? mix(_e7.x, _e7.y, ((e_10 - 32.0) / 128.0)) : (_e7.y + (((_e7.z - _e7.y) * (e_10 - 160.0)) / 160.0)))), 0.0, 1.0);
}

vec4 nl_lay(vec2 uv_6, vec3 rel_1, vec3 C_2, vec3 me_1, float dme_1, vec3 scene, float a_12, uint seed_20, float day_2, float px_a) {
    bool local_63 = false;
    bool local_64 = false;
    bool local_65 = false;
    bool local_66 = false;
    bool local_67 = false;
    bool local_68 = false;
    float level = 1.0;
    float cov = 0.0;
    float foot = 0.0;
    bool local_69 = false;
    bool local_70 = false;
    bool local_71 = false;
    bool local_72 = false;
    bool local_73 = false;
    bool local_74 = false;
    vec3 lit_1 = vec3(0.0);
    vec3 q_20 = (rel_1 - C_2);
    float r_15 = length(q_20.xz);
    float late_2 = ((a_12 - (r_15 / NL_V)) - (1.9 * (1.0 - smoothstep(80.0, 130.0, r_15))));
    float _e25 = pl_w(79u);
    float _e32 = step5_(48.8, 51.8, (a_12 + NL_HIT));
    float there = ((step(0.5, _e25) * (1.0 - _e32)) * step(r_15, 318.0));
    if (!((late_2 <= 0.0))) {
        local_63 = (there <= 0.0);
    } else {
        local_63 = true;
    }
    bool _e47 = local_63;
    if (_e47) {
        return vec4(0.0);
    }
    float _e52 = pl_gref(r_15, me_1, C_2, dme_1);
    vec2 _e53 = pl_land(q_20.xz, _e52);
    float up_4 = (q_20.y - _e53.x);
    vec3 _e57 = pl_v3_(NL_SLEIGH);
    vec3 sl = (_e57 + C_2);
    if (!((up_4 > 26.0))) {
        if ((up_4 > 7.0)) {
            float _e69 = pl_w(67u);
            local_65 = (_e69 > 0.0);
        } else {
            local_65 = false;
        }
        bool _e73 = local_65;
        if (_e73) {
            local_66 = (length((sl - rel_1)) < 46.0);
        } else {
            local_66 = false;
        }
        bool _e81 = local_66;
        local_64 = _e81;
    } else {
        local_64 = true;
    }
    bool _e83 = local_64;
    if (_e83) {
        return vec4(0.0);
    }
    vec3 _e86 = nl_facing(uv_6, rel_1);
    bool top_1 = (_e86.y > 0.75);
    float len_2 = length(rel_1);
    float far_4 = smoothstep(0.07, 0.17, (px_a * len_2));
    if (!(top_1)) {
        local_67 = (_e86.y < -0.35);
    } else {
        local_67 = false;
    }
    bool _e102 = local_67;
    if (_e102) {
        local_68 = (far_4 <= 0.0);
    } else {
        local_68 = false;
    }
    bool _e108 = local_68;
    if (_e108) {
        return vec4(0.0);
    }
    if ((far_4 > 0.0)) {
        float _e121 = nl_level(uv_6, clamp((1.6 / (px_a * len_2)), 3.0, 14.0));
        level = _e121;
    }
    float yf = (q_20.y - floor((q_20.y + 0.004)));
    vec3 side_1 = ((abs(_e86.x) > abs(_e86.z)) ? vec3(sign(_e86.x), 0.0, 0.0) : vec3(0.0, 0.0, sign(_e86.z)));
    vec3 at_1 = (top_1 ? (q_20 - (vec3(_e86.x, 0.0, _e86.z) * 0.02)) : (q_20 + (side_1 * 0.4)));
    ivec2 b_23 = ivec2(floor((at_1.xz + vec2(0.5))));
    vec2 _e161 = nl_lies(b_23, r_15, seed_20);
    float _e163 = pl_w(NL_SNOWHAZE);
    uint hc_2 = (max(uint(max(_e163, 0.0)), 1u) - 1u);
    float _e185 = nl_haze(length(rel_1.xz));
    vec4 haze_3 = vec4((vec3((uvec3((hc_2 >> 16u), (hc_2 >> 8u), hc_2) & uvec3(255u))) / vec3(255.0)), _e185);
    vec3 _e188 = srgb_to_linear(haze_3.xyz);
    vec3 bare = max((scene - (_e188 * haze_3.w)), vec3(0.001));
    float sea = (smoothstep(1.5, 2.2, (bare.z / bare.y)) * (1.0 - smoothstep(0.5, 0.85, haze_3.w)));
    float less = (1.15 * (1.0 - smoothstep(0.15, 3.0, late_2)));
    cov = smoothstep(0.0, 0.09, (_e161.x - less));
    if (top_1) {
        float foot_1 = ((px_a * len_2) / max(abs(dot(_e86, (rel_1 / vec3(len_2)))), 0.04));
        float _e229 = cov;
        cov = mix(_e229, smoothstep(-0.16, 0.2, (_e161.y - less)), smoothstep(0.25, 1.2, foot_1));
        float _e239 = cov;
        cov = ((_e239 * (1.0 - step(abs((yf - 0.8889)), 0.006))) * (1.0 - sea));
    } else {
        float deep = (clamp(((1.0 + floor(((_e161.x * 6.5) + 0.4))) / 8.0), 0.125, 1.0) * smoothstep(0.0, 0.3, (_e161.x - less)));
        vec3 g_7 = ((rel_1 + (side_1 * 0.35)) - vec3(0.0, yf, 0.0));
        vec3 _e277 = project_rel(g_7);
        if ((far_4 < 1.0)) {
            float _e284 = cov;
            local_69 = (_e284 > 0.0);
        } else {
            local_69 = false;
        }
        bool _e288 = local_69;
        if (_e288) {
            local_70 = (_e86.y >= -0.35);
        } else {
            local_70 = false;
        }
        bool _e295 = local_70;
        if (_e295) {
            local_71 = (yf <= deep);
        } else {
            local_71 = false;
        }
        bool _e300 = local_71;
        if (_e300) {
            local_72 = (_e277.z >= 0.0);
        } else {
            local_72 = false;
        }
        bool _e307 = local_72;
        if (_e307) {
            local_73 = (min(_e277.x, _e277.y) >= 0.0);
        } else {
            local_73 = false;
        }
        bool _e316 = local_73;
        if (_e316) {
            local_74 = (max(_e277.x, _e277.y) <= 1.0);
        } else {
            local_74 = false;
        }
        bool _e325 = local_74;
        if (_e325) {
            float _e328 = depth_at(_e277.xy);
            vec3 _e329 = world_offset(_e277.xy, _e328);
            vec3 gd_1 = (_e329 - g_7);
            foot = (step(abs(gd_1.y), 0.13) * step(length(gd_1), (0.3 + (0.012 * len_2))));
        }
        float _e342 = cov;
        float over = (mix(_e342, smoothstep(-0.16, 0.2, (_e161.y - less)), smoothstep(0.25, 1.2, (px_a * len_2))) * (1.0 - sea));
        float _e356 = cov;
        float _e357 = foot;
        cov = mix((_e356 * _e357), over, far_4);
    }
    float _e360 = cov;
    float _e361 = level;
    cov = (_e360 * mix(1.0, smoothstep(0.3, 0.6, _e361), far_4));
    float _e368 = cov;
    float _e371 = nl_owed(b_23, (a_12 + NL_HIT));
    cov = ((_e368 * _e371) * there);
    float _e374 = cov;
    if ((_e374 <= 0.0)) {
        return vec4(0.0);
    }
    vec3 _e380 = pl_v3_(NL_SNOWLIT);
    lit_1 = _e380;
    float _e383 = lit_1.x;
    float _e385 = lit_1.y;
    float _e388 = lit_1.z;
    if ((((_e383 + _e385) + _e388) <= 0.0)) {
        lit_1 = mix(vec3(0.24, 0.26, 0.38), vec3(1.0), day_2);
    }
    ivec3 px_2 = ivec3(floor((((q_20 + vec3(0.5)) * 16.0) + vec3(0.01))));
    float _e422 = mh(uint((((px_2.x * 7919) + (px_2.z * 104729)) + (px_2.y * 31))), seed_20, 1307u);
    float grain = (((_e422 - 0.5) * 0.045) * (1.0 - smoothstep(0.03, 0.09, (px_a * len_2))));
    float _e444 = level;
    float shade = mix((top_1 ? 1.0 : ((abs(_e86.x) > abs(_e86.z)) ? 0.6 : 0.8)), (0.75 + (0.25 * _e444)), far_4);
    vec3 _e453 = lit_1;
    vec3 _e454 = srgb_to_linear(_e453);
    float own = (dot(scene, vec3(0.33)) / max(dot(_e454, vec3(0.33)), 0.001));
    vec3 _e465 = lit_1;
    vec3 _e474 = srgb_to_linear(mix((((vec3(0.955, 0.985, 0.99) * _e465) * shade) * (1.0 + grain)), haze_3.xyz, haze_3.w));
    float _e475 = cov;
    return vec4(_e474, (_e475 * (1.0 - smoothstep(1.15, 1.8, own))));
}

float nl_corner(uint vx, uint y, uint z, uint yz, vec3 f_10) {
    uvec3 v_7 = uvec3(0u);
    v_7 = uvec3((vx + yz), y, z);
    uint _e10 = v_7.y;
    uint _e12 = v_7.z;
    uint _e14 = v_7.x;
    v_7.y = (_e10 + (_e12 * _e14));
    uint _e19 = v_7.z;
    uint _e21 = v_7.x;
    uint _e23 = v_7.y;
    v_7.z = (_e19 + (_e21 * _e23));
    uvec3 _e26 = v_7;
    uvec3 _e27 = v_7;
    v_7 = (_e26 ^ (_e27 >> uvec3(16u)));
    uint _e34 = v_7.x;
    uint _e36 = v_7.y;
    uint _e38 = v_7.z;
    v_7.x = (_e34 + (_e36 * _e38));
    uint _e43 = v_7.y;
    uint _e45 = v_7.z;
    uint _e47 = v_7.x;
    v_7.y = (_e43 + (_e45 * _e47));
    uint _e52 = v_7.z;
    uint _e54 = v_7.x;
    uint _e56 = v_7.y;
    v_7.z = (_e52 + (_e54 * _e56));
    uvec3 _e59 = v_7;
    return dot(((vec3(_e59) * 4.656613e-10) - vec3(1.0)), f_10);
}

float nl_noise3_(vec3 p_20) {
    vec3 i_62 = floor(p_20);
    vec3 f_20 = (p_20 - i_62);
    vec3 u_27 = (((f_20 * f_20) * f_20) * ((f_20 * ((f_20 * 6.0) - vec3(15.0))) + vec3(10.0)));
    uvec3 a_33 = ((uvec3(ivec3(i_62)) * 1664525u) + uvec3(1013904223u));
    uvec3 b_24 = (a_33 + uvec3(1664525u));
    vec3 g_8 = (f_20 - vec3(1.0));
    uint aa = (a_33.y * a_33.z);
    uint ba = (b_24.y * a_33.z);
    uint ab_4 = (a_33.y * b_24.z);
    uint bb = (b_24.y * b_24.z);
    float _e43 = nl_corner(a_33.x, a_33.y, a_33.z, aa, f_20);
    float _e51 = nl_corner(b_24.x, a_33.y, a_33.z, aa, vec3(g_8.x, f_20.y, f_20.z));
    float _e59 = nl_corner(a_33.x, b_24.y, a_33.z, ba, vec3(f_20.x, g_8.y, f_20.z));
    float _e67 = nl_corner(b_24.x, b_24.y, a_33.z, ba, vec3(g_8.x, g_8.y, f_20.z));
    float _e75 = nl_corner(a_33.x, a_33.y, b_24.z, ab_4, vec3(f_20.x, f_20.y, g_8.z));
    float _e83 = nl_corner(b_24.x, a_33.y, b_24.z, ab_4, vec3(g_8.x, f_20.y, g_8.z));
    float _e91 = nl_corner(a_33.x, b_24.y, b_24.z, bb, vec3(f_20.x, g_8.y, g_8.z));
    float _e95 = nl_corner(b_24.x, b_24.y, b_24.z, bb, g_8);
    float x0_3 = mix(mix(_e43, _e51, u_27.x), mix(_e59, _e67, u_27.x), u_27.y);
    float x1_3 = mix(mix(_e75, _e83, u_27.x), mix(_e91, _e95, u_27.x), u_27.y);
    return ((mix(x0_3, x1_3, u_27.z) * 0.75) + 0.5);
}

vec2 pl_dust(vec3 p_21, vec3 C_3, float a_13, vec3 me_2, float dme_2, float side, vec4 loc) {
    bool local_75 = false;
    float n2_1 = 0.5;
    vec3 q_21 = (p_21 - C_3);
    float r_16 = length(q_21.xz);
    float _e11 = pl_gref(r_16, me_2, C_3, dme_2);
    vec2 _e12 = pl_land(q_21.xz, _e11);
    vec2 dl = (q_21.xz - loc.xy);
    float h_9 = ((q_21.y - _e12.x) - (loc.z * exp((-(dot(dl, dl)) / loc.w))));
    float sh_1 = _e12.y;
    if (!((h_9 > 120.0))) {
        local_75 = (h_9 < -4.0);
    } else {
        local_75 = true;
    }
    bool _e36 = local_75;
    if (_e36) {
        return vec2(0.0, h_9);
    }
    float rf = (NL_V * a_13);
    float _e52 = nl_noise3_(((q_21 * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, (-1.2 * a_13), 0.0)));
    if (((((rf - r_16) - (0.25 * max(h_9, 0.0))) - (22.0 * sh_1)) < 170.0)) {
        float _e74 = nl_noise3_(((q_21 * 0.2857143) + vec3(5.0, (-2.0 * a_13), 1.0)));
        n2_1 = _e74;
    }
    float _e81 = n2_1;
    float s_22 = (((((rf - r_16) + ((_e52 - 0.5) * 14.0)) + ((_e81 - 0.5) * 5.0)) - (0.25 * max(h_9, 0.0))) - (22.0 * sh_1));
    if ((s_22 < -3.0)) {
        return vec2(0.0, h_9);
    }
    float since = (max(s_22, 0.0) / NL_V);
    float _e111 = nl_noise3_(((q_21 * 0.02631579) + vec3(0.0, (-0.3 * a_13), 9.0)));
    float rise = ((1.0 + (0.8 * smoothstep(0.0, 25.0, s_22))) - (0.7 * smoothstep(30.0, 140.0, s_22)));
    float hw_1 = (((((8.0 + (0.01 * r_16)) * rise) * (0.35 + (1.2 * _e52))) * (0.6 + (0.8 * _e111))) + (1.5 * min(since, 6.0)));
    float up_5 = (smoothstep(hw_1, (hw_1 * 0.35), h_9) * smoothstep(-4.0, 0.0, h_9));
    float lead_1 = smoothstep(-3.0, 1.5, s_22);
    float wall_1 = (((1.5 * exp((-(s_22) / (18.0 + (0.02 * r_16))))) * (0.75 + (0.25 * side))) * (1.0 - (0.6 * sh_1)));
    float _e187 = n2_1;
    float haze_4 = (((0.009 * exp((-(since) / 2.0))) + (0.002 * exp((-(since) / 4.5)))) * (0.5 + _e187));
    float mid = smoothstep(60.0, 170.0, r_16);
    float low = (((((0.2 * (1.0 - (0.45 * sh_1))) * exp((-(since) / 2.4))) * smoothstep(0.0, 30.0, s_22)) * exp((-(max(h_9, 0.0)) / (2.5 + (2.0 * _e52))))) * smoothstep(0.35, 0.7, _e111));
    float _e225 = n2_1;
    return vec2((((((((wall_1 * clamp(((1.5 * _e52) + (0.25 * _e225)), 0.0, 1.0)) * (0.35 + (1.3 * _e111))) + (haze_4 * (1.0 - (0.4 * sh_1)))) * up_5) + low) * lead_1) * mid), h_9);
}

float pl_dome1_(vec3 cell, uint h_1, vec3 p_22) {
    vec3 jit = ((vec3(float((h_1 & 1023u)), float(((h_1 >> 10u) & 1023u)), float(((h_1 >> 20u) & 1023u))) * 0.00068426196) + vec3(0.15));
    uint _e22 = pcg(h_1);
    float sz_1 = (0.7 + ((0.55 * float((_e22 & 1023u))) / 1023.0));
    vec3 e_11 = ((cell + jit) - p_22);
    return (sz_1 * sqrt(clamp((1.0 - ((dot(e_11, e_11) * 1.7) / (sz_1 * sz_1))), 0.0, 1.0)));
}

float pl_dome(vec3 p_23) {
    vec3 b_25 = floor((p_23 - vec3(0.5)));
    uvec3 q_22 = uvec3(ivec3(b_25));
    uint _e10 = pcg((q_22.z + 81u));
    uint _e14 = pcg((q_22.z + 82u));
    uint _e17 = pcg((q_22.y ^ _e10));
    uint _e22 = pcg(((q_22.y + 1u) ^ _e10));
    uint _e25 = pcg((q_22.y ^ _e14));
    uint _e30 = pcg(((q_22.y + 1u) ^ _e14));
    uint x1_4 = (q_22.x + 1u);
    uint _e36 = pcg((q_22.x ^ _e17));
    float _e37 = pl_dome1_(b_25, _e36, p_23);
    uint _e44 = pcg((x1_4 ^ _e17));
    float _e45 = pl_dome1_((b_25 + vec3(1.0, 0.0, 0.0)), _e44, p_23);
    float m0_ = max(_e37, _e45);
    uint _e54 = pcg((q_22.x ^ _e22));
    float _e55 = pl_dome1_((b_25 + vec3(0.0, 1.0, 0.0)), _e54, p_23);
    uint _e62 = pcg((x1_4 ^ _e22));
    float _e63 = pl_dome1_((b_25 + vec3(1.0, 1.0, 0.0)), _e62, p_23);
    float m1_ = max(_e55, _e63);
    uint _e72 = pcg((q_22.x ^ _e25));
    float _e73 = pl_dome1_((b_25 + vec3(0.0, 0.0, 1.0)), _e72, p_23);
    uint _e80 = pcg((x1_4 ^ _e25));
    float _e81 = pl_dome1_((b_25 + vec3(1.0, 0.0, 1.0)), _e80, p_23);
    float m2_ = max(_e73, _e81);
    uint _e90 = pcg((q_22.x ^ _e30));
    float _e91 = pl_dome1_((b_25 + vec3(0.0, 1.0, 1.0)), _e90, p_23);
    uint _e98 = pcg((x1_4 ^ _e30));
    float _e99 = pl_dome1_((b_25 + vec3(1.0, 1.0, 1.0)), _e98, p_23);
    float m3_ = max(_e91, _e99);
    return max(max(m0_, m1_), max(m2_, m3_));
}

vec3 pl_rot(int k_12, vec3 p_24) {
    if ((k_12 == 0)) {
        return (mat3x3(vec3(-0.0014, 0.9977, -0.0674), vec3(-0.2224, -0.066, -0.9727), vec3(-0.975, 0.0136, 0.222)) * p_24);
    }
    if ((k_12 == 1)) {
        return (mat3x3(vec3(-0.6616, 0.1124, 0.7414), vec3(-0.4826, -0.8205, -0.3063), vec3(0.5739, -0.5605, 0.5971)) * p_24);
    }
    return (mat3x3(vec3(-0.9891, -0.1223, 0.0816), vec3(0.0968, -0.9594, -0.2651), vec3(0.1107, -0.2543, 0.9608)) * p_24);
}

float nl_grown(float a_14) {
    return (0.09 + ((0.91 * (1.0 - exp((-(max(a_14, 0.0)) / 1.5)))) * (1.0 - (0.1 * exp((-(max(a_14, 0.0)) / 3.5))))));
}

vec4 nl_skirt(vec4 fin, float late, float a_15, float g) {
    float x_12 = max((a_15 - late), 0.0);
    float out_1 = (1.0 - exp((-(x_12) / 0.85)));
    float past = ((0.2 * (x_12 / 1.4)) * exp((1.0 - (x_12 / 1.4))));
    float y_4 = ((fin.y * min(max((out_1 + past), 0.58), 1.12)) * mix(g, 1.0, smoothstep(0.7, 1.0, g)));
    float pt = (fin.x * g);
    float hang = ((fin.z * g) - (((5.0 * past) / 0.2) * g));
    return vec4(pt, y_4, mix((pt - ((0.42 * (fin.x - fin.z)) * g)), hang, clamp((out_1 * 1.08), 0.0, 1.0)), ((fin.w * (0.35 + (0.65 * g))) * (1.0 + (0.45 * exp((-(x_12) / 1.2))))));
}

NlCol nl_cloud(float a_16, vec3 C_4) {
    NlCol o_1 = NlCol(0.0, vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), vec3(0.0), 0.0, vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec3(0.0), vec3(0.0));
    o_1.a = a_16;
    o_1.C = C_4;
    vec3 _e6 = pl_wind();
    o_1.wind = _e6;
    float _e7 = nl_grown(a_16);
    o_1.grown = _e7;
    o_1.calm = smoothstep(0.7, 4.6, a_16);
    o_1.st = (164.8 * _e7);
    o_1.sr = (vec3(27.0, 17.0, 14.0) * (0.25 + (0.75 * _e7)));
    o_1.surge = vec3((26.0 + (178.0 * (1.0 - exp((-(a_16) / 3.4))))), (15.0 + (0.9 * min(a_16, 14.0))), (4.5 + (5.5 * clamp((a_16 / 5.0), 0.0, 1.0))));
    o_1.bare = (a_16 - 12.6);
    float sway = (0.8 * sin((a_16 * 0.7)));
    vec4 _e67 = nl_skirt(vec4(103.0, (73.0 + sway), 38.0, 9.0), 0.0, a_16, _e7);
    o_1.k0_ = _e67;
    vec4 _e76 = nl_skirt(vec4(139.0, (57.0 - sway), 80.0, 8.0), 0.1, a_16, _e7);
    o_1.k1_ = _e76;
    vec4 _e85 = nl_skirt(vec4(173.0, (41.0 + sway), 119.0, 7.0), 0.2, a_16, _e7);
    o_1.k2_ = _e85;
    vec4 _e94 = nl_skirt(vec4(NL_TOP, (26.0 - sway), 154.0, 6.0), 0.3, a_16, _e7);
    o_1.k3_ = _e94;
    float _e97 = o_1.k0_.y;
    float _e102 = o_1.surge.x;
    float _e105 = o_1.surge.y;
    float w_12 = (max((1.25 * _e97), (_e102 + _e105)) + 40.0);
    vec3 _e111 = o_1.wind;
    vec3 lean = (_e111 * a_16);
    o_1.lo = (C_4 + vec3((-(w_12) + min(lean.x, 0.0)), -20.0, (-(w_12) + min(lean.z, 0.0))));
    float _e134 = o_1.k3_.x;
    o_1.hi = (C_4 + vec3((w_12 + max(lean.x, 0.0)), (_e134 + 36.0), (w_12 + max(lean.z, 0.0))));
    NlCol _e143 = o_1;
    return _e143;
}

vec3 nl_lean(inout NlCol col, float hy) {
    vec3 _e3 = col.wind;
    float _e5 = col.a;
    return (_e3 * (_e5 * pow(clamp((hy / NL_TOP), 0.0, 1.0), 1.5)));
}

float nl_skirt_d(vec2 q_8, vec4 k_13, float bough) {
    float ds = 0.0;
    float R_2 = (k_13.y * (1.0 + bough));
    float rise_1 = max((k_13.x - k_13.z), 1.0);
    float len_3 = sqrt(((rise_1 * rise_1) + (R_2 * R_2)));
    vec2 n_14 = (vec2(rise_1, R_2) / vec2(len_3));
    float u_28 = clamp((q_8.x / R_2), 0.0, 1.0);
    ds = (dot((q_8 - vec2(0.0, k_13.x)), n_14) + (((1.25 * k_13.w) * u_28) * (1.0 - u_28)));
    float db = (((k_13.z + (0.22 * (R_2 - q_8.x))) - q_8.y) - ((0.12 * R_2) * bough));
    float _e48 = ds;
    float _e55 = smax(_e48, ((q_8.y - k_13.x) + 12.0), 10.0);
    ds = _e55;
    float rim = (length((q_8 - vec2((R_2 - (0.62 * k_13.w)), (k_13.z + (0.45 * k_13.w))))) - (0.72 * k_13.w));
    float _e72 = ds;
    float _e76 = smax(_e72, db, (0.7 * k_13.w));
    float _e80 = smin(_e76, rim, (0.7 * k_13.w));
    return _e80;
}

float nl_left(float late_1, float hy_1, float n_3) {
    float from0_ = ((2.3 * clamp((hy_1 / NL_TOP), 0.0, 1.0)) + (3.2 * clamp(((n_3 - 0.25) * 2.0), 0.0, 1.0)));
    return (1.0 - smoothstep(from0_, (from0_ + 2.4), late_1));
}

float nl_stripe(float ph, float y_1, float a_17) {
    return sin(((2.0 * ph) + ((y_1 - (4.5 * min(a_17, 14.0))) * 0.088)));
}

float nl_body(inout NlCol col_1, vec3 p_25) {
    float b_13 = 0.0;
    float b2_ = 0.0;
    bool local_76 = false;
    bool local_77 = false;
    float d_7 = 1000.0;
    float rs_3 = 0.0;
    bool local_78 = false;
    float a_34 = col_1.a;
    float g_9 = col_1.grown;
    float _e9 = col_1.C.y;
    float hy0_ = (p_25.y - _e9);
    vec3 _e12 = col_1.C;
    vec3 _e14 = nl_lean(col_1, hy0_);
    vec3 q_23 = ((p_25 - _e12) - _e14);
    float hy_3 = q_23.y;
    float rho_1 = length(q_23.xz);
    float ph_1 = atan(q_23.z, q_23.x);
    float w_13 = smoothstep(0.4, 3.0, a_34);
    vec2 q2_2 = vec2(rho_1, hy_3);
    float _e28 = col_1.k3_.z;
    bool on3_ = (hy_3 > (_e28 - 30.0));
    float _e34 = col_1.k2_.x;
    float _e37 = col_1.k2_.z;
    bool on2_ = (abs((hy_3 - (0.5 * (_e34 + _e37)))) < 82.0);
    float _e47 = col_1.k1_.x;
    float _e50 = col_1.k1_.z;
    bool on1_ = (abs((hy_3 - (0.5 * (_e47 + _e50)))) < 86.0);
    float _e60 = col_1.k0_.x;
    bool on0_ = (hy_3 < (_e60 + 45.0));
    if (!(on0_)) {
        local_76 = on2_;
    } else {
        local_76 = true;
    }
    bool _e72 = local_76;
    if (_e72) {
        b_13 = (((0.075 * sin(((9.0 * ph_1) + 0.6))) + (0.06 * sin(((14.0 * ph_1) + 2.0)))) * w_13);
    }
    if (!(on1_)) {
        local_77 = on3_;
    } else {
        local_77 = true;
    }
    bool _e93 = local_77;
    if (_e93) {
        b2_ = (((0.075 * sin(((8.0 * ph_1) + 3.9))) + (0.06 * sin(((13.0 * ph_1) + 0.4)))) * w_13);
    }
    if (on3_) {
        vec4 _e113 = col_1.k3_;
        float _e114 = b2_;
        float _e117 = nl_skirt_d(q2_2, _e113, (0.8 * _e114));
        d_7 = _e117;
    }
    if (on2_) {
        float _e118 = d_7;
        vec4 _e120 = col_1.k2_;
        float _e121 = b_13;
        float _e122 = nl_skirt_d(q2_2, _e120, _e121);
        float _e124 = smin(_e118, _e122, 3.0);
        d_7 = _e124;
    }
    if (on1_) {
        float _e125 = d_7;
        vec4 _e127 = col_1.k1_;
        float _e128 = b2_;
        float _e129 = nl_skirt_d(q2_2, _e127, _e128);
        float _e131 = smin(_e125, _e129, 3.0);
        d_7 = _e131;
    }
    if (on0_) {
        float _e132 = d_7;
        vec4 _e134 = col_1.k0_;
        float _e135 = b_13;
        float _e136 = nl_skirt_d(q2_2, _e134, _e135);
        float _e138 = smin(_e132, _e136, 3.0);
        d_7 = _e138;
    }
    float _e140 = col_1.st;
    float u_29 = clamp((hy_3 / max(_e140, 1.0)), 0.0, 1.0);
    vec3 sr = col_1.sr;
    rs_3 = (mix(mix(sr.x, sr.y, smoothstep(0.0, 0.3, u_29)), sr.z, smoothstep(0.65, 1.0, u_29)) * (0.94 + (0.12 * sin(((hy_3 * 0.06) + 1.3)))));
    if ((rho_1 < (2.0 * sr.x))) {
        float _e173 = rs_3;
        float _e176 = nl_stripe(ph_1, hy_3, a_34);
        rs_3 = (_e173 + (((2.6 * g_9) * _e176) * smoothstep(3.0, 9.0, rho_1)));
    }
    float _e183 = d_7;
    float _e184 = rs_3;
    float _e187 = col_1.st;
    float _e195 = smin(_e183, max((rho_1 - _e184), max((hy_3 - _e187), (-(hy_3) - 20.0))), 9.0);
    d_7 = _e195;
    vec3 sg = col_1.surge;
    if ((a_34 > 0.1)) {
        local_78 = (hy_3 < 60.0);
    } else {
        local_78 = false;
    }
    bool _e205 = local_78;
    if (_e205) {
        float tn_2 = (((0.5 * sin((((5.0 * ph_1) + 1.1) + (0.05 * a_34)))) + (0.35 * sin(((11.0 * ph_1) + 3.7)))) + (0.25 * sin(((19.0 * ph_1) - (0.08 * a_34)))));
        vec2 e_12 = vec2(((rho_1 - (sg.x * (1.0 + (0.09 * tn_2)))) / (sg.y * (1.0 + (0.22 * sin(((7.0 * ph_1) + 0.4)))))), ((hy_3 - (0.3 * sg.z)) / sg.z));
        float settle = ((34.0 * smoothstep(3.6, 11.0, (((a_34 + (0.9 * sin(((5.0 * ph_1) + 2.3)))) + (0.8 * sin((13.0 * ph_1)))) + (0.5 * sin(((23.0 * ph_1) + 1.0)))))) + (40.0 * (1.0 - smoothstep(0.1, 1.2, a_34))));
        float _e294 = d_7;
        float _e318 = smin(_e294, ((((length(e_12) - 1.0) * min(sg.y, sg.z)) + (14.0 * smoothstep(0.0, 0.6, (max((sg.x - rho_1), 0.0) / (sg.x * 0.9))))) + settle), 7.0);
        d_7 = _e318;
        float _e319 = d_7;
        float _e338 = smin(_e319, ((max((rho_1 - sg.x), (abs((hy_3 - (0.2 * sg.z))) - (0.4 * sg.z))) + 3.0) + (0.6 * settle)), 6.0);
        d_7 = _e338;
    }
    float _e339 = d_7;
    return _e339;
}

vec4 nl_smoke(inout NlCol col_2, vec3 p_26, float d0_, bool fine) {
    vec3 q_9 = vec3(0.0);
    float b1_ = 0.0;
    float wsum = 0.0;
    int k_14 = 0;
    float d_8 = 0.0;
    float fray = 0.5;
    bool local_79 = false;
    float a_35 = col_2.a;
    float calm = col_2.calm;
    float _e11 = col_2.C.y;
    float hy_4 = (p_26.y - _e11);
    vec3 _e14 = col_2.C;
    vec3 _e16 = nl_lean(col_2, hy_4);
    q_9 = ((p_26 - _e14) - _e16);
    float g_10 = col_2.grown;
    vec3 _e21 = q_9;
    vec3 _e22 = q_9;
    float _e27 = col_2.k0_.y;
    q_9 = (_e21 / vec3(mix(g_10, 1.0, (smoothstep(0.75, 1.3, (length(_e22.xz) / max(_e27, 1.0))) * (1.0 - smoothstep(20.0, 50.0, hy_4))))));
    vec3 _e44 = q_9;
    float rho_2 = max(length(_e44.xz), 0.001);
    vec3 _e49 = q_9;
    vec2 dir_2 = (_e49.xz / vec2(rho_2));
    float ph_2 = fract((a_35 / PL_CHURN));
    float wA = (1.0 - abs(((2.0 * ph_2) - 1.0)));
    float trunk = (1.0 - smoothstep(22.0, 41.0, rho_2));
    float _e70 = q_9.y;
    q_9.y = (_e70 - ((4.5 * min(a_35, 14.0)) * trunk));
    float pour = ((1.0 - trunk) * ((11.0 * exp((-(a_35) / 3.0))) + 2.4));
    float S = (NL_SC * mix(1.0, 0.78, calm));
    vec3 _e94 = q_9;
    vec3 _e97 = pl_rot(1, (_e94 * 0.016233766));
    float _e98 = nl_noise3_(_e97);
    vec3 _e100 = q_9;
    vec3 _e109 = pl_rot(2, ((_e100 * 0.038819876) + vec3(9.2, (-0.07 * a_35), 4.4)));
    float _e110 = nl_noise3_(_e109);
    int kd = ((wA < 0.5) ? 1 : 0);
    k_14 = (fine ? 0 : kd);
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e199 = k_14;
            k_14 = (_e199 + 1);
        }
        loop_init_7 = false;
        int _e123 = k_14;
        if ((_e123 < (fine ? 2 : (kd + 1)))) {
        } else {
            break;
        }
        {
            int _e129 = k_14;
            float tk = (fract((ph_2 + (0.5 * float(_e129)))) * PL_CHURN);
            float out_2 = (pour * (tk - 3.0));
            float r2_1 = (rho_2 - (0.62 * out_2));
            float _e146 = q_9.y;
            vec3 qk = vec3((dir_2.x * r2_1), (_e146 + (0.8 * out_2)), (dir_2.y * r2_1));
            int _e155 = k_14;
            float cyc = floor(((a_35 / PL_CHURN) + (0.5 * float(_e155))));
            int _e163 = k_14;
            float wk = ((_e163 == 0) ? wA : (1.0 - wA));
            float _e167 = wsum;
            wsum = (_e167 + wk);
            float _e169 = b1_;
            int _e181 = k_14;
            vec3 _e195 = pl_rot(0, (((qk * 0.024801588) + vec3((3.1 + (7.3 * cyc)), 0.0, ((7.7 - (4.1 * cyc)) + (2.9 * float(_e181))))) + (0.3 * vec3((_e110 - 0.5)))));
            float _e196 = pl_dome(_e195);
            b1_ = (_e169 + (wk * _e196));
        }
    }
    float _e202 = b1_;
    float _e203 = wsum;
    float _e207 = b1_;
    b1_ = (fine ? (0.62 + ((_e207 - 0.62) / sqrt(((wA * wA) + ((1.0 - wA) * (1.0 - wA)))))) : (_e202 / max(_e203, 0.001)));
    vec3 _e223 = q_9;
    vec3 _e232 = pl_rot(1, ((_e223 * 0.06377551) + vec3(0.0, (-0.18 * a_35), 1.3)));
    float _e233 = pl_dome(_e232);
    float up_6 = smoothstep(20.0, 120.0, hy_4);
    float big_1 = (mix(0.4, 0.2, calm) * (0.4 + (0.6 * g_10)));
    float _e245 = b1_;
    d_8 = (d0_ - ((((((24.0 * (_e245 - 0.45)) * (0.5 + (0.5 * up_6))) * big_1) + (((9.0 * (_e233 - 0.45)) * mix(0.9, 0.7, calm)) * (0.4 + (0.6 * g_10)))) + ((16.0 * (_e98 - 0.5)) * big_1)) + (((8.0 * (_e110 - 0.5)) * mix(0.8, 0.5, calm)) * g_10)));
    float ew = smoothstep(0.6, 0.82, _e110);
    float edge_2 = (mix(1.3, 5.0, ew) + ((7.0 * (1.0 - smoothstep(0.0, 45.0, hy_4))) * mix(0.8, 0.4, calm)));
    if (fine) {
        float _e310 = d_8;
        local_79 = (_e310 < 16.0);
    } else {
        local_79 = false;
    }
    bool _e314 = local_79;
    if (_e314) {
        vec3 _e316 = q_9;
        vec3 _e328 = pl_rot(2, ((_e316 * (1.0 / (5.5 * S))) + vec3(1.7, (-0.3 * a_35), -2.1)));
        float _e329 = pl_dome(_e328);
        float _e330 = d_8;
        d_8 = (_e330 - ((4.2 * (_e329 - 0.45)) * (0.4 + (0.6 * g_10))));
        vec3 _e342 = q_9;
        vec3 _e348 = pl_rot(0, (_e342 * (1.0 / (1.8 * S))));
        float _e355 = nl_noise3_((_e348 + vec3(5.0, 1.0, (-0.4 * a_35))));
        fray = _e355;
        float _e356 = d_8;
        float _e357 = fray;
        d_8 = (_e356 - ((3.2 * (_e357 - 0.5)) * (0.35 + (0.65 * ew))));
    }
    float _e368 = d_8;
    float bump = max((d0_ - _e368), 0.0);
    float _e382 = d_8;
    d_8 = ((d0_ - (bump / sqrt(sqrt((1.0 + pow((bump / PL_DM), 4.0)))))) + max((_e382 - d0_), 0.0));
    float _e387 = d_8;
    float _e388 = b1_;
    float _e394 = fray;
    return vec4(_e387, (_e388 * (0.45 + (0.55 * _e233))), edge_2, _e394);
}

float nl_shadow(vec3 o_2, vec3 L_1, float a_18, vec3 C_5, float j_1) {
    NlCol cs = NlCol(0.0, vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), vec3(0.0), 0.0, vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec3(0.0), vec3(0.0));
    bool local_80 = false;
    float tau_1 = 0.0;
    int i_18 = 0;
    bool local_81 = false;
    NlCol _e5 = nl_cloud(a_18, C_5);
    cs = _e5;
    vec3 _e8 = cs.lo;
    vec3 _e11 = cs.hi;
    vec2 _e13 = pl_box(L_1, (_e8 - o_2), (_e11 - o_2));
    if (!((_e13.y <= _e13.x))) {
        float _e21 = cs.bare;
        local_80 = (_e21 > 6.31);
    } else {
        local_80 = true;
    }
    bool _e25 = local_80;
    if (_e25) {
        return 1.0;
    }
    float _e29 = cs.k0_.y;
    float wide = ((1.25 * _e29) + 30.0);
    float dt_2 = ((_e13.y - _e13.x) / float(10));
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e88 = i_18;
            i_18 = (_e88 + 1);
        }
        loop_init_8 = false;
        int _e44 = i_18;
        if ((_e44 < 10)) {
        } else {
            break;
        }
        {
            int _e47 = i_18;
            vec3 p_30 = (o_2 + (L_1 * (_e13.x + ((float(_e47) + j_1) * dt_2))));
            vec3 _e58 = nl_lean(cs, (p_30.y - C_5.y));
            vec3 q_24 = ((p_30 - C_5) - _e58);
            if ((q_24.y > 62.0)) {
                local_81 = (dot(q_24.xz, q_24.xz) > (wide * wide));
            } else {
                local_81 = false;
            }
            bool _e71 = local_81;
            if (_e71) {
                continue;
            }
            float _e72 = nl_body(cs, p_30);
            float _e73 = tau_1;
            float _e80 = cs.bare;
            float _e85 = nl_left(_e80, (p_30.y - C_5.y), 0.5);
            tau_1 = (_e73 + (clamp((0.35 - (_e72 / 38.0)), 0.0, 1.0) * _e85));
        }
    }
    float _e91 = tau_1;
    return exp((((-(_e91) * dt_2) * 0.026) * smoothstep(0.3, 2.0, a_18)));
}

vec3 nl_star(float a_19, vec2 out_, float g0_) {
    float _e4 = nl_grown(a_19);
    float up_7 = ((NL_TOP * _e4) + (10.0 * smoothstep(0.0, 2.0, a_19)));
    float u_30 = clamp(((a_19 - 12.0) / 4.500002), 0.0, 1.0);
    float down = ((u_30 * u_30) * (3.0 - (2.0 * u_30)));
    float y_5 = mix(up_7, (NL_STAR_Y - g0_), down);
    float r_17 = ((((0.5 * max((NL_TOP - y_5), 0.0)) + 28.0) * smoothstep(0.0, 0.3, u_30)) * (1.0 - smoothstep(0.55, 1.0, u_30)));
    vec2 _e49 = rot2_(out_, (1.25 * sin((6.2832 * down))));
    vec2 q_25 = (_e49 * r_17);
    vec3 _e54 = pl_wind();
    return (vec3(q_25.x, y_5, q_25.y) + (_e54 * ((a_19 * pow(clamp((up_7 / NL_TOP), 0.0, 1.0), 1.5)) * (1.0 - down))));
}

float nl_star_on(float a_20) {
    float on_5 = (a_20 - 16.500002);
    float _e5 = step5_(0.9, 3.0, a_20);
    return ((_e5 * (1.0 + (1.3 * exp((-(abs(on_5)) * ((on_5 < 0.0) ? 6.0 : 2.0)))))) * (1.0 - (0.35 * smoothstep(0.0, 3.0, on_5))));
}

vec4 nl_bauble(inout NlCol col_3, int i_19) {
    vec4 k_15 = vec4(0.0);
    uint b_26 = (NL_ORN + (4u * uint(i_19)));
    float _e9 = pl_w((b_26 + 2u));
    int tier = int(_e9);
    vec4 _e12 = col_3.k0_;
    k_15 = _e12;
    if ((tier == 1)) {
        vec4 _e17 = col_3.k1_;
        k_15 = _e17;
    } else {
        if ((tier == 2)) {
            vec4 _e21 = col_3.k2_;
            k_15 = _e21;
        } else {
            if ((tier == 3)) {
                vec4 _e25 = col_3.k3_;
                k_15 = _e25;
            }
        }
    }
    float u_31 = fract(_e9);
    float _e28 = k_15.y;
    float r_18 = ((_e28 * (1.0 - (0.75 * u_31))) + 5.0);
    float _e37 = k_15.z;
    float _e39 = k_15.w;
    float _e44 = k_15.x;
    float y_6 = (mix((_e37 + (0.5 * _e39)), _e44, (0.75 * u_31)) - 1.0);
    vec3 _e51 = col_3.C;
    float _e52 = pl_w(b_26);
    float _e56 = pl_w((b_26 + 1u));
    vec3 _e60 = nl_lean(col_3, y_6);
    return vec4(((_e51 + vec3((_e52 * r_18), y_6, (_e56 * r_18))) + _e60), y_6);
}

float nl_bauble_lit(inout NlCol col_4, int i_20, float y_2) {
    float _e4 = col_4.a;
    float _e12 = pl_w(((NL_ORN + (4u * uint(i_20))) + 3u));
    float on_6 = (_e4 - _e12);
    float _e18 = col_4.bare;
    float _e27 = nl_left(_e18, y_2, (0.15 + (0.5 * fract((7.31 * float(i_20))))));
    return (smoothstep(0.0, 1.6, on_6) * pow(_e27, 1.5));
}

vec3 nl_bauble_c(int i_21) {
    int k_19 = (i_21 % 5);
    if ((k_19 == 0)) {
        return vec3(1.0, 0.03, 0.03);
    }
    if ((k_19 == 1)) {
        return vec3(1.0, 0.45, 0.04);
    }
    if ((k_19 == 2)) {
        return vec3(0.04, 0.85, 0.16);
    }
    if ((k_19 == 3)) {
        return vec3(0.06, 0.36, 1.0);
    }
    return vec3(0.9, 0.06, 0.5);
}

vec4 nl_piece(float best, float fade, vec3 rd_10, vec3 qa, vec3 qb, vec2 ages, float r0_3, float grow, float far_2, float ct, vec3 C_6, vec3 wind, float px_a_1) {
    bool local_82 = false;
    bool local_83 = false;
    vec3 _e13 = ray_seg(rd_10, qa, qb);
    float age = mix(ages.x, ages.y, _e13.z);
    float rad0_ = (r0_3 + (grow * sqrt(max(age, 0.0))));
    float rad = max(rad0_, ((_e13.y * px_a_1) * 0.9));
    if (!((_e13.x > (rad * 2.2)))) {
        local_82 = (_e13.y > (far_2 + rad));
    } else {
        local_82 = true;
    }
    bool _e39 = local_82;
    if (!(_e39)) {
        local_83 = (_e13.y > (ct + 12.0));
    } else {
        local_83 = true;
    }
    bool _e48 = local_83;
    if (_e48) {
        return vec4(0.0);
    }
    float thru = (1.0 / max(length(cross(rd_10, ((qb - qa) / vec3(max(length((qb - qa)), 0.001))))), 0.35));
    float x0_4 = (_e13.x / (rad * 1.85));
    if (((((rad0_ * thru) * (rad0_ / rad)) * exp((((-(x0_4) * x0_4) * 1.5) - (age / fade)))) < best)) {
        return vec4(0.0);
    }
    vec3 cp = (((rd_10 * _e13.y) - C_6) - (wind * age));
    float _e101 = nl_noise3_(((cp * (1.0 / ((1.3 * r0_3) + (2.4 * grow)))) + vec3(0.0, (-0.3 * age), 0.0)));
    float _e116 = nl_noise3_(((cp * (2.7 / ((1.3 * r0_3) + (2.4 * grow)))) + vec3(3.0, (-0.5 * age), 1.0)));
    float puff = ((0.62 * _e101) + (0.38 * _e116));
    float x_13 = (_e13.x / (rad * (0.5 + (0.9 * puff))));
    float dens_1 = ((exp(((-(x_13) * x_13) * 1.5)) * smoothstep(2.0, 1.2, x_13)) * clamp((((puff - 0.22) - (0.03 * age)) * 3.4), 0.0, 1.0));
    float into = (1.0 - smoothstep((ct - 34.0), (ct + 12.0), _e13.y));
    return vec4(((((into * dens_1) * rad0_) * thru) * (rad0_ / rad)), puff, _e13.y, age);
}

vec2 nl_pop_body(vec3 q_10, float s_3, float sz) {
    float d_9 = 0.0;
    float rho_3 = length(q_10.xz);
    float rb = (sz * ((15.0 * (1.0 - exp((-(s_3) / 0.2)))) + (9.0 * (1.0 - exp((-(s_3) / 2.6))))));
    float hb = (sz * (6.0 + (40.0 * (1.0 - exp((-(s_3) / 3.4))))));
    float Rt = ((sz * 11.0) * (1.0 - exp((-(s_3) / 1.6))));
    vec2 tq_2 = vec2((rho_3 - Rt), ((q_10.y - hb) * 1.15));
    d_9 = (length(tq_2) - (0.78 * rb));
    float _e54 = d_9;
    float _e71 = smin(_e54, (length(vec3(q_10.x, (((q_10.y - hb) - (0.2 * rb)) * 1.2), q_10.z)) - (0.8 * rb)), (0.4 * rb));
    d_9 = _e71;
    float rs_4 = ((sz * (9.0 - (3.5 * smoothstep(0.6, 3.0, s_3)))) * smoothstep(0.0, 0.25, s_3));
    float _e84 = d_9;
    float _e105 = smin(_e84, max(((rho_3 - rs_4) - (0.12 * max(((12.0 * sz) - q_10.y), 0.0))), max((q_10.y - hb), (-(q_10.y) - 4.0))), (7.0 * sz));
    d_9 = _e105;
    float rr_1 = ((sz * 46.0) * (1.0 - exp((-(s_3) / 0.9))));
    float hr = (sz * (2.5 + (2.2 * min(s_3, 2.0))));
    float _e122 = d_9;
    float _e144 = smin(_e122, (((length(vec2(((rho_3 - rr_1) / (2.2 * hr)), ((q_10.y - (0.4 * hr)) / hr))) - 1.0) * hr) + (9.0 * smoothstep(1.2, 4.5, s_3))), 5.0);
    d_9 = _e144;
    float _e145 = d_9;
    return vec2(_e145, rho_3);
}

NlPop nl_pop(int i_22, float time_5, vec3 C_7) {
    NlPop o_3 = NlPop(vec3(0.0), 0.0, 0.0, vec3(0.0), 0.0, vec3(0.0));
    uint b_27 = (NL_THR + (5u * uint(i_22)));
    float _e12 = pl_w((b_27 + 1u));
    o_3.s = (time_5 - _e12);
    float _e17 = pl_w((b_27 + 4u));
    o_3.sz = _e17;
    float _e21 = pl_w((b_27 + 2u));
    float _e25 = pl_w((NL_THROW_Y + uint(i_22)));
    float _e28 = pl_w((b_27 + 3u));
    o_3.P = (C_7 + vec3(_e21, _e25, _e28));
    vec3 _e32 = nl_pcol(i_22);
    o_3.c = _e32;
    o_3.T = NL_POP_T;
    o_3.aside = vec3(0.0);
    if ((i_22 == 8)) {
        vec4 _e43 = _group_0_binding_4_fs.mod_params[3];
        vec4 _e47 = _group_0_binding_4_fs.camera_position;
        vec3 _e50 = camera_rest();
        vec2 m_7 = (((_e43.xyz - _e47.xyz) - _e50) - C_7).xz;
        vec2 n_15 = normalize((vec2(-(m_7.y), m_7.x) + vec2(0.001, 0.0)));
        vec3 _e64 = o_3.P;
        float sd_1 = ((dot(n_15, (_e64 - C_7).xz) >= 0.0) ? 1.0 : -1.0);
        o_3.T = 1.8;
        float _e76 = o_3.s;
        float u_32 = max(_e76, 0.0);
        o_3.aside = (vec3(n_15.x, 0.0, n_15.y) * ((((sd_1 * 11.0) * u_32) * u_32) / (u_32 + 0.7)));
    }
    NlPop _e92 = o_3;
    return _e92;
}

vec3 nl_pop_q(vec3 p_27, NlPop P) {
    vec3 q_26 = (p_27 - P.P);
    return (q_26 - (P.aside * smoothstep(0.0, 45.0, q_26.y)));
}

float nl_cut_t(uint b_14, float u_7) {
    float _e4 = pl_w((b_14 + 4u));
    float _e7 = pl_w((b_14 + 5u));
    float _e18 = pl_w((b_14 + 6u));
    return (_e4 + ((_e7 - _e4) * ((_e18 > 5.0) ? u_7 : ((0.85 * u_7) + (0.15 * pow(u_7, 8.0))))));
}

void pl_over(inout vec4 h_2, vec3 c_14, float x_9) {
    vec4 _e3 = h_2;
    float _e11 = h_2.w;
    h_2 = vec4(((_e3.xyz * (1.0 - x_9)) + (c_14 * x_9)), (_e11 * (1.0 - x_9)));
    return;
}

float nl_eve(float time_6) {
    float _e3 = step5_(-1.9, 1.2, time_6);
    float _e6 = step5_(45.5, 51.7, time_6);
    return (_e3 * (1.0 - _e6));
}

NlLight nl_light(float time_7) {
    NlLight o_4 = NlLight(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0);
    bool local_84 = false;
    vec3 skyl = vec3(0.0);
    float nsk = 1.0;
    int s_4 = 0;
    vec4 _e4 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = _e4.xyz;
    o_4.day = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    o_4.sun_up = smoothstep(-0.12, 0.06, sun_2.y);
    o_4.warm = ((1.0 - smoothstep(0.02, 0.4, sun_2.y)) * smoothstep(-0.2, -0.02, sun_2.y));
    float moon = smoothstep(-0.02, -0.2, sun_2.y);
    o_4.L = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    if ((sun_2.y < -0.04)) {
        float _e52 = pl_w(12u);
        local_84 = (_e52 > 0.0);
    } else {
        local_84 = false;
    }
    bool _e56 = local_84;
    if (_e56) {
        vec3 _e59 = pl_v3_(9u);
        o_4.L = normalize((_e59 + vec3(0.0, 0.12, 0.0)));
    }
    vec4 _e68 = _group_0_binding_4_fs.sky_color;
    vec3 _e70 = srgb_to_linear(_e68.xyz);
    skyl = _e70;
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            int _e100 = s_4;
            s_4 = (_e100 + 1);
        }
        loop_init_9 = false;
        int _e76 = s_4;
        if ((_e76 < 3)) {
        } else {
            break;
        }
        {
            int _e79 = s_4;
            vec2 su = vec2((0.2 + (0.3 * float(_e79))), 0.04);
            float _e87 = depth_at(su);
            bool _e88 = is_sky(_e87);
            if (_e88) {
                vec3 _e89 = skyl;
                vec4 _e93 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(su)), 0.0);
                vec3 _e95 = srgb_to_linear(_e93.xyz);
                skyl = (_e89 + _e95);
                float _e97 = nsk;
                nsk = (_e97 + 1.0);
            }
        }
    }
    float _e103 = nl_eve(time_7);
    vec3 _e104 = skyl;
    float _e105 = nsk;
    skyl = ((_e104 / vec3(_e105)) * mix(vec3(1.0), vec3(0.5, 0.52, 0.62), _e103));
    vec3 _e117 = skyl;
    o_4.skyl = _e117;
    vec3 _e123 = skyl;
    float _e130 = o_4.day;
    o_4.amb = mix(vec3(0.03, 0.035, 0.05), ((_e123 * 0.85) + vec3(0.03)), _e130);
    float _e151 = o_4.warm;
    float _e154 = o_4.sun_up;
    o_4.sunc = (((mix(vec3(1.35, 1.24, 1.06), mix(vec3(1.5, 0.68, 0.3), vec3(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun_2.y)), _e151) * _e154) + (vec3(0.15, 0.18, 0.25) * moon)) * mix(vec3(1.0), vec3(0.66, 0.6, 0.62), _e103));
    vec3 _e175 = skyl;
    float _e179 = o_4.day;
    o_4.haze = mix(vec3(0.02, 0.025, 0.04), (_e175 * 1.05), _e179);
    NlLight _e181 = o_4;
    return _e181;
}

vec4[2] nl_low(vec3 rd_11, vec3 C_8, float time_8, float scene_len_3, NlLight li, float j_2) {
    vec4 none[2] = vec4[2](vec4(0.0, 0.0, 0.0, 1.0), vec4(60000.0, 0.0, 0.0, 0.0));
    bool local_85 = false;
    ivec3 bi = ivec3(-1);
    vec3 bt = vec3(1000000000.0);
    vec3 be = vec3(-1.0);
    int i_23 = 0;
    bool local_86 = false;
    bool local_87 = false;
    ivec4 ci = ivec4(-1);
    vec4 cd = vec4(1000000000.0);
    float s0_ = 1000000000.0;
    float s1_ = -1.0;
    int i_24 = 0;
    bool local_88 = false;
    bool local_89 = false;
    bool local_90 = false;
    vec4 l0_2 = vec4(0.0, 0.0, 0.0, 0.0);
    vec4 l1_ = vec4(0.0);
    vec3 lc0_ = vec3(0.0);
    vec3 lc1_ = vec3(0.0);
    vec2 ld = vec2(50.0);
    uint i_25 = 0u;
    NlPop P0_ = NlPop(vec3(0.0), 0.0, 0.0, vec3(0.0), 0.0, vec3(0.0));
    NlPop P1_ = NlPop(vec3(0.0), 0.0, 0.0, vec3(0.0), 0.0, vec3(0.0));
    NlPop P2_ = NlPop(vec3(0.0), 0.0, 0.0, vec3(0.0), 0.0, vec3(0.0));
    float tr_1 = 1.0;
    vec3 acc_1 = vec3(0.0);
    float tm = 0.0;
    float wm = 0.0;
    float t_7 = 0.0;
    int n_4 = 0;
    bool local_91 = false;
    bool local_92 = false;
    bool local_93 = false;
    bool local_94 = false;
    bool local_95 = false;
    bool local_96 = false;
    bool local_97 = false;
    float nx = 0.0;
    bool local_98 = false;
    float st = 0.0;
    float den = 0.0;
    vec3 c_15 = vec3(0.0);
    bool local_99 = false;
    bool local_100 = false;
    NlPop P_1 = NlPop(vec3(0.0), 0.0, 0.0, vec3(0.0), 0.0, vec3(0.0));
    float d0_1 = 0.0;
    float d_10 = 0.0;
    float way = 0.0;
    float bm = 0.0;
    float dirt = 0.0;
    vec3 alb = vec3(0.0);
    float sm = 0.0;
    float young = 0.0;
    int e = 0;
    int id = 0;
    bool local_101 = false;
    vec3 c2_ = vec3(0.0);
    if (!((time_8 < 6.9))) {
        local_85 = (time_8 > 30.0);
    } else {
        local_85 = true;
    }
    bool _e26 = local_85;
    if (_e26) {
        vec4 _e27[2] = none;
        return _e27;
    }
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            int _e148 = i_23;
            i_23 = (_e148 + 1);
        }
        loop_init_10 = false;
        int _e39 = i_23;
        if ((_e39 < NL_DUD)) {
        } else {
            break;
        }
        {
            int _e42 = i_23;
            NlPop _e43 = nl_pop(_e42, time_8, C_8);
            if (!((_e43.s <= 0.0))) {
                local_86 = (_e43.s > _e43.T);
            } else {
                local_86 = true;
            }
            bool _e54 = local_86;
            if (_e54) {
                continue;
            }
            float r_19 = ((((_e43.sz * 62.0) * min(1.0, (0.35 + _e43.s))) + 6.0) + (0.5 * length(_e43.aside)));
            vec2 _e83 = nl_ball(rd_11, ((_e43.P + vec3(0.0, (16.0 * _e43.sz), 0.0)) + (0.5 * _e43.aside)), r_19);
            if (!((_e83.y <= _e83.x))) {
                local_87 = (_e83.x > scene_len_3);
            } else {
                local_87 = true;
            }
            bool _e93 = local_87;
            if (_e93) {
                continue;
            }
            float _e96 = bt.x;
            if ((_e83.x < _e96)) {
                int _e98 = i_23;
                int _e100 = bi.x;
                int _e102 = bi.y;
                bi = ivec3(_e98, _e100, _e102);
                float _e106 = bt.x;
                float _e108 = bt.y;
                bt = vec3(_e83.x, _e106, _e108);
                float _e112 = be.x;
                float _e114 = be.y;
                be = vec3(_e83.y, _e112, _e114);
            } else {
                float _e118 = bt.y;
                if ((_e83.x < _e118)) {
                    int _e121 = bi.x;
                    int _e122 = i_23;
                    int _e124 = bi.y;
                    bi = ivec3(_e121, _e122, _e124);
                    float _e127 = bt.x;
                    float _e130 = bt.y;
                    bt = vec3(_e127, _e83.x, _e130);
                    float _e133 = be.x;
                    float _e136 = be.y;
                    be = vec3(_e133, _e83.y, _e136);
                } else {
                    float _e140 = bt.z;
                    if ((_e83.x < _e140)) {
                        int _e143 = i_23;
                        bi.z = _e143;
                        bt.z = _e83.x;
                        be.z = _e83.y;
                    }
                }
            }
        }
    }
    vec2 across = (vec2(-(rd_11.z), rd_11.x) / vec2(max(length(rd_11.xz), 1e-6)));
    if ((time_8 < 26.2)) {
        bool loop_init_11 = true;
        while(true) {
            if (!loop_init_11) {
                int _e325 = i_24;
                i_24 = (_e325 + 1);
            }
            loop_init_11 = false;
            int _e175 = i_24;
            if ((_e175 < NL_CUTS)) {
            } else {
                break;
            }
            {
                int _e180 = i_24;
                uint b_28 = (NL_CUT + (NL_CUT_W * uint(_e180)));
                float _e186 = pl_w((b_28 + 4u));
                if ((_e186 > time_8)) {
                    break;
                }
                float _e190 = pl_w((b_28 + 5u));
                if (((time_8 - _e190) > 6.5)) {
                    continue;
                }
                float _e194 = pl_w(b_28);
                float _e197 = pl_w((b_28 + 1u));
                vec2 ea = vec2(_e194, _e197);
                float _e201 = pl_w((b_28 + 2u));
                float _e204 = pl_w((b_28 + 3u));
                vec2 eb = vec2(_e201, _e204);
                float la = dot(across, (C_8.xz + ea));
                float lb = dot(across, (C_8.xz + eb));
                if (((la * lb) > 0.0)) {
                    local_88 = (min(abs(la), abs(lb)) > 24.5);
                } else {
                    local_88 = false;
                }
                bool _e223 = local_88;
                if (_e223) {
                    continue;
                }
                vec2 _e226 = pl_land(ea, 0.0);
                vec3 A = (C_8 + vec3(ea.x, (_e226.x + 9.0), ea.y));
                vec2 _e235 = pl_land(eb, 0.0);
                vec3 B = (C_8 + vec3(eb.x, (_e235.x + 9.0), eb.y));
                vec3 _e242 = ray_seg(rd_11, A, B);
                if (!((_e242.x > 24.0))) {
                    local_89 = (_e242.y > (scene_len_3 + 24.0));
                } else {
                    local_89 = true;
                }
                bool _e254 = local_89;
                if (_e254) {
                    continue;
                }
                vec3 ab_5 = normalize((B - A));
                float half_ = min((24.0 / max(length(cross(rd_11, ab_5)), 0.12)), 150.0);
                float _e265 = s0_;
                s0_ = min(_e265, (_e242.y - half_));
                float _e269 = s1_;
                s1_ = max(_e269, (_e242.y + half_));
                float _e275 = cd.x;
                if ((_e242.x < _e275)) {
                    int _e277 = i_24;
                    ivec4 _e278 = ci;
                    ci = ivec4(_e277, _e278.xyz);
                    vec4 _e282 = cd;
                    cd = vec4(_e242.x, _e282.xyz);
                } else {
                    float _e287 = cd.y;
                    if ((_e242.x < _e287)) {
                        int _e290 = ci.x;
                        int _e291 = i_24;
                        ivec4 _e292 = ci;
                        ci = ivec4(_e290, _e291, _e292.yz);
                        float _e296 = cd.x;
                        vec4 _e298 = cd;
                        cd = vec4(_e296, _e242.x, _e298.yz);
                    } else {
                        float _e303 = cd.z;
                        if ((_e242.x < _e303)) {
                            ivec4 _e305 = ci;
                            int _e307 = i_24;
                            int _e309 = ci.z;
                            ci = ivec4(_e305.xy, _e307, _e309);
                            vec4 _e311 = cd;
                            float _e315 = cd.z;
                            cd = vec4(_e311.xy, _e242.x, _e315);
                        } else {
                            float _e319 = cd.w;
                            if ((_e242.x < _e319)) {
                                int _e322 = i_24;
                                ci.w = _e322;
                                cd.w = _e242.x;
                            }
                        }
                    }
                }
            }
        }
    }
    float _e328 = s0_;
    s0_ = max(_e328, 0.0);
    float _e331 = s1_;
    s1_ = min(_e331, scene_len_3);
    int _e334 = bi.x;
    if ((_e334 < 0)) {
        float _e339 = s1_;
        float _e340 = s0_;
        local_90 = (_e339 <= _e340);
    } else {
        local_90 = false;
    }
    bool _e343 = local_90;
    if (_e343) {
        vec4 _e344[2] = none;
        return _e344;
    }
    vec4 _e351 = l0_2;
    l1_ = _e351;
    vec3 _e356 = lc0_;
    lc1_ = _e356;
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            uint _e411 = i_25;
            i_25 = (_e411 + 1u);
        }
        loop_init_12 = false;
        uint _e363 = i_25;
        if ((_e363 < 9u)) {
        } else {
            break;
        }
        {
            uint _e368 = i_25;
            uint b_29 = (NL_BEAM + (NL_BEAM_W * _e368));
            float _e373 = pl_w((b_29 + 3u));
            if ((_e373 <= 0.0)) {
                continue;
            }
            vec3 _e378 = pl_v3_((b_29 + 4u));
            vec3 B_1 = ((C_8 + _e378) + vec3(0.0, 3.0, 0.0));
            float r_20 = length((B_1 - (rd_11 * max(dot(rd_11, B_1), 0.0))));
            float _e392 = ld.x;
            if ((r_20 < _e392)) {
                vec4 _e394 = l0_2;
                l1_ = _e394;
                vec3 _e395 = lc0_;
                lc1_ = _e395;
                l0_2 = vec4(B_1, _e373);
                vec3 _e399 = pl_v3_((b_29 + 8u));
                lc0_ = _e399;
                float _e401 = ld.x;
                ld = vec2(r_20, _e401);
            } else {
                float _e404 = ld.y;
                if ((r_20 < _e404)) {
                    l1_ = vec4(B_1, _e373);
                    vec3 _e409 = pl_v3_((b_29 + 8u));
                    lc1_ = _e409;
                    ld.y = r_20;
                }
            }
        }
    }
    int _e415 = bi.x;
    NlPop _e418 = nl_pop(max(_e415, 0), time_8, C_8);
    P0_ = _e418;
    int _e421 = bi.y;
    NlPop _e424 = nl_pop(max(_e421, 0), time_8, C_8);
    P1_ = _e424;
    int _e427 = bi.z;
    NlPop _e430 = nl_pop(max(_e427, 0), time_8, C_8);
    P2_ = _e430;
    float _e442 = bt.x;
    float _e443 = s0_;
    float _e444 = s1_;
    float _e445 = s0_;
    t_7 = (min(_e442, ((_e444 > _e445) ? _e443 : 1000000000.0)) + (j_2 * 1.5));
    float _e454 = s1_;
    float _e455 = s0_;
    float sst = max(((_e454 - _e455) / 30.0), 2.5);
    vec3 _e461 = pl_wind();
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e1479 = n_4;
            n_4 = (_e1479 + 1);
        }
        loop_init_13 = false;
        int _e464 = n_4;
        if ((_e464 < 90)) {
        } else {
            break;
        }
        {
            float _e467 = tr_1;
            if ((_e467 < 0.03)) {
                break;
            }
            float _e470 = t_7;
            float _e472 = bt.x;
            if ((_e470 >= _e472)) {
                float _e476 = t_7;
                float _e478 = be.x;
                local_91 = (_e476 < _e478);
            } else {
                local_91 = false;
            }
            bool in0_1 = local_91;
            float _e482 = t_7;
            float _e484 = bt.y;
            if ((_e482 >= _e484)) {
                float _e488 = t_7;
                float _e490 = be.y;
                local_92 = (_e488 < _e490);
            } else {
                local_92 = false;
            }
            bool in1_ = local_92;
            float _e494 = t_7;
            float _e496 = bt.z;
            if ((_e494 >= _e496)) {
                float _e500 = t_7;
                float _e502 = be.z;
                local_93 = (_e500 < _e502);
            } else {
                local_93 = false;
            }
            bool in2_ = local_93;
            float _e506 = t_7;
            float _e507 = s0_;
            if ((_e506 >= _e507)) {
                float _e511 = t_7;
                float _e512 = s1_;
                local_94 = (_e511 < _e512);
            } else {
                local_94 = false;
            }
            bool ins = local_94;
            if (!(in0_1)) {
                local_95 = !(in1_);
            } else {
                local_95 = false;
            }
            bool _e521 = local_95;
            if (_e521) {
                local_96 = !(in2_);
            } else {
                local_96 = false;
            }
            bool _e526 = local_96;
            if (_e526) {
                local_97 = !(ins);
            } else {
                local_97 = false;
            }
            bool _e531 = local_97;
            if (_e531) {
                nx = 1000000000.0;
                float _e535 = bt.x;
                float _e536 = t_7;
                if ((_e535 > _e536)) {
                    float _e538 = nx;
                    float _e540 = bt.x;
                    nx = min(_e538, _e540);
                }
                float _e543 = bt.y;
                float _e544 = t_7;
                if ((_e543 > _e544)) {
                    float _e546 = nx;
                    float _e548 = bt.y;
                    nx = min(_e546, _e548);
                }
                float _e551 = bt.z;
                float _e552 = t_7;
                if ((_e551 > _e552)) {
                    float _e554 = nx;
                    float _e556 = bt.z;
                    nx = min(_e554, _e556);
                }
                float _e558 = s1_;
                float _e559 = s0_;
                if ((_e558 > _e559)) {
                    float _e563 = s0_;
                    float _e564 = t_7;
                    local_98 = (_e563 > _e564);
                } else {
                    local_98 = false;
                }
                bool _e567 = local_98;
                if (_e567) {
                    float _e568 = nx;
                    float _e569 = s0_;
                    nx = min(_e568, _e569);
                }
                float _e571 = nx;
                if ((_e571 > scene_len_3)) {
                    break;
                }
                float _e573 = nx;
                t_7 = (_e573 + (j_2 * 1.5));
                continue;
            }
            float _e577 = t_7;
            if ((_e577 > scene_len_3)) {
                break;
            }
            float _e579 = t_7;
            vec3 p_31 = (rd_11 * _e579);
            st = 1000.0;
            den = 0.0;
            c_15 = vec3(0.0);
            if (!(in0_1)) {
                local_99 = in1_;
            } else {
                local_99 = true;
            }
            bool _e592 = local_99;
            if (!(_e592)) {
                local_100 = in2_;
            } else {
                local_100 = true;
            }
            bool _e597 = local_100;
            if (_e597) {
                NlPop _e598 = P0_;
                P_1 = _e598;
                d0_1 = 1000.0;
                if (in0_1) {
                    NlPop _e602 = P0_;
                    vec3 _e603 = nl_pop_q(p_31, _e602);
                    float _e605 = P0_.s;
                    float _e607 = P0_.sz;
                    vec2 _e608 = nl_pop_body(_e603, _e605, _e607);
                    d0_1 = _e608.x;
                }
                if (in1_) {
                    NlPop _e610 = P1_;
                    vec3 _e611 = nl_pop_q(p_31, _e610);
                    float _e613 = P1_.s;
                    float _e615 = P1_.sz;
                    vec2 _e616 = nl_pop_body(_e611, _e613, _e615);
                    float d1_ = _e616.x;
                    float _e618 = d0_1;
                    if ((d1_ < _e618)) {
                        d0_1 = d1_;
                        NlPop _e620 = P1_;
                        P_1 = _e620;
                    }
                }
                if (in2_) {
                    NlPop _e621 = P2_;
                    vec3 _e622 = nl_pop_q(p_31, _e621);
                    float _e624 = P2_.s;
                    float _e626 = P2_.sz;
                    vec2 _e627 = nl_pop_body(_e622, _e624, _e626);
                    float d1_1 = _e627.x;
                    float _e629 = d0_1;
                    if ((d1_1 < _e629)) {
                        d0_1 = d1_1;
                        NlPop _e631 = P2_;
                        P_1 = _e631;
                    }
                }
                float s_23 = P_1.s;
                NlPop _e634 = P_1;
                vec3 _e635 = nl_pop_q(p_31, _e634);
                float rho_4 = length(_e635.xz);
                float _e638 = t_7;
                st = (max(1.6, (_e638 * 0.008)) * (0.8 + (0.4 * j_2)));
                float _e648 = d0_1;
                d_10 = _e648;
                float _e650 = d0_1;
                way = _e650;
                bm = 0.5;
                dirt = 0.0;
                if ((s_23 < 2.8)) {
                    float ph_3 = atan(_e635.z, _e635.x);
                    float _e664 = P_1.sz;
                    float _e668 = gnoise2_(vec2((ph_3 * 3.2), (7.0 * _e664)));
                    float _e675 = gnoise2_(vec2((ph_3 * 8.0), 3.0));
                    float jet = ((_e668 * 0.6) + (0.4 * _e675));
                    float _e680 = P_1.sz;
                    float hc_3 = ((_e680 * ((52.0 * s_23) - ((21.0 * s_23) * s_23))) * (0.25 + (1.5 * jet)));
                    float _e694 = P_1.sz;
                    float rc_1 = ((_e694 * (5.0 + (9.0 * min(s_23, 1.6)))) + (_e635.y * (0.42 + (0.25 * jet))));
                    float _e712 = P_1.sz;
                    float dc_1 = max((abs((rho_4 - rc_1)) - ((_e712 * 2.4) * clamp((1.1 - (_e635.y / max(hc_3, 1.0))), 0.0, 1.0))), max((_e635.y - hc_3), (-(_e635.y) - 2.0)));
                    if ((dc_1 < 6.0)) {
                        float _e745 = nl_noise3_(((_e635 * vec3(0.42, 0.2, 0.42)) + vec3(0.0, (-7.0 * s_23), 0.0)));
                        float _e757 = P_1.T;
                        float _e763 = P_1.T;
                        dirt = (clamp(((((2.6 * (_e745 - 0.42)) * 2.0) - dc_1) * 0.5), 0.0, 1.0) * (1.0 - smoothstep(min(1.4, (0.35 * _e757)), min(2.8, (0.82 * _e763)), s_23)));
                    }
                    float _e772 = d_10;
                    d_10 = min(_e772, (dc_1 + 1.5));
                }
                float _e776 = d0_1;
                if ((_e776 < 11.0)) {
                    vec3 qb_1 = ((_e635 - ((_e461 * s_23) * 0.5)) - vec3(0.0, ((7.0 * s_23) * exp((-(s_23) / 3.0))), 0.0));
                    float _e796 = P_1.sz;
                    int _e803 = bi.x;
                    float _e808 = P_1.sz;
                    float _e816 = P_1.P.x;
                    vec3 _e821 = pl_rot(0, ((qb_1 * (1.0 / (10.5 * _e796))) + vec3(((float(_e803) * 0.0) + (_e808 * 31.0)), (-0.35 * s_23), (_e816 - C_8.x))));
                    float _e822 = pl_dome(_e821);
                    vec3 _e832 = pl_rot(1, ((qb_1 * 0.2173913) + vec3(1.0, (-0.6 * s_23), 4.0)));
                    float _e833 = pl_dome(_e832);
                    float _e842 = nl_noise3_(((qb_1 * 0.55) + vec3(0.0, (-1.2 * s_23), 2.0)));
                    float _e843 = d0_1;
                    float _e845 = P_1.sz;
                    d_10 = (((_e843 - ((9.0 * _e845) * (_e822 - 0.45))) - (3.6 * (_e833 - 0.45))) - (2.6 * (_e842 - 0.5)));
                    bm = (_e822 * (0.45 + (0.55 * _e833)));
                    float _e867 = d_10;
                    way = _e867;
                    float _e869 = P_1.T;
                    float _e873 = P_1.T;
                    float old = smoothstep((0.23 * _e869), _e873, s_23);
                    if ((old > 0.0)) {
                        float _e878 = P_1.sz;
                        float _e884 = P_1.P.z;
                        float _e892 = nl_noise3_(((qb_1 * (0.075 / _e878)) + vec3((_e884 - C_8.z), (-0.12 * s_23), 3.0)));
                        float _e893 = d_10;
                        float _e901 = P_1.sz;
                        d_10 = (_e893 + (old * ((5.0 + (12.0 * (1.0 - _e842))) + ((34.0 * _e901) * smoothstep(0.3, 0.75, _e892)))));
                    }
                    float _e911 = d_10;
                    float _e925 = P_1.T;
                    float _e932 = P_1.T;
                    float _e935 = P_1.T;
                    den = ((clamp((-(_e911) / (1.6 + (9.0 * old))), 0.0, 1.0) * (1.0 - (0.75 * old))) * (1.0 - smoothstep((((_e925 < 3.0) ? 0.4 : 0.6) * _e932), _e935, s_23)));
                }
                float _e940 = den;
                float _e941 = dirt;
                if (((_e940 + _e941) > 0.003)) {
                    float _e950 = P_1.sz;
                    vec2 _e951 = nl_pop_body((_e635 + (li.L * 7.0)), s_23, _e950);
                    float _e953 = d0_1;
                    float lam = clamp((0.45 + (0.09 * (_e951.x - _e953))), 0.0, 1.0);
                    float _e962 = P_1.sz;
                    float up_8 = clamp((_e635.y / (50.0 * _e962)), 0.0, 1.0);
                    vec3 _e968 = P_1.c;
                    vec3 dye = ((_e968 * 0.26) + vec3(0.035));
                    alb = mix(vec3(0.2, 0.155, 0.12), vec3(0.075, 0.066, 0.064), smoothstep(0.05, 0.35, up_8));
                    vec3 _e987 = alb;
                    float _e1000 = bm;
                    alb = (mix(_e987, dye, ((0.5 + (0.3 * smoothstep(1.0, 4.0, s_23))) * smoothstep(0.03, 0.3, up_8))) * (0.5 + (1.0 * _e1000)));
                    vec3 _e1006 = alb;
                    float _e1011 = dirt;
                    float _e1012 = den;
                    float _e1013 = dirt;
                    alb = mix(_e1006, vec3(0.13, 0.095, 0.07), (_e1011 / max((_e1012 + _e1013), 0.001)));
                    vec3 _e1019 = alb;
                    c_15 = (_e1019 * ((li.sunc * (0.25 + (0.85 * lam))) + (li.amb * (0.45 + (0.55 * up_8)))));
                    float fire = (((exp((-(s_23) / 0.16)) * 6.0) + (2.6 * exp((-(s_23) / 0.6)))) + (0.5 * exp((-(s_23) / 1.5))));
                    float _e1054 = d0_1;
                    float _e1057 = P_1.sz;
                    float core_3 = clamp(((-(_e1054) / (9.0 * _e1057)) + 0.25), 0.0, 1.0);
                    float _e1064 = bm;
                    float _e1067 = bm;
                    float cre = ((1.0 - _e1064) * (1.0 - _e1067));
                    vec3 _e1076 = P_1.c;
                    vec3 hot_3 = mix(mix(vec3(1.4, 0.24, 0.04), (_e1076 * 1.5), (0.35 + (0.4 * smoothstep(0.7, 2.5, s_23)))), vec3(3.2, 2.3, 1.3), clamp((exp((-(s_23) / 0.22)) * 1.3), 0.0, 1.0));
                    float _e1100 = P_1.sz;
                    float lowk = (1.0 - smoothstep(12.0, 40.0, (rho_4 / _e1100)));
                    vec3 _e1107 = c_15;
                    float _e1123 = den;
                    float _e1125 = den;
                    float _e1126 = dirt;
                    c_15 = (_e1107 + (((((hot_3 * fire) * ((0.12 + (1.6 * cre)) + ((0.8 * core_3) * exp((-(s_23) / 0.5))))) * lowk) * _e1123) / vec3(max((_e1125 + _e1126), 0.001))));
                    float _e1133 = den;
                    float _e1136 = dirt;
                    den = min(((_e1133 * 0.85) + (_e1136 * 0.5)), 1.0);
                }
                float _e1142 = way;
                float _e1143 = way;
                float _e1144 = d_10;
                way = ((s_23 < 2.8) ? min(_e1143, _e1144) : _e1142);
                float _e1149 = st;
                float _e1150 = way;
                float _e1153 = st;
                float _e1157 = way;
                float _e1162 = P_1.T;
                float _e1166 = P_1.T;
                st = (((_e1157 > 0.0) ? max((0.55 * _e1150), (0.6 * _e1153)) : _e1149) * (1.0 + (3.0 * smoothstep((0.55 * _e1162), (0.8 * _e1166), s_23))));
            }
            if (ins) {
                sm = 0.0;
                young = 0.0;
                vec3 q_27 = (p_31 - C_8);
                e = 0;
                bool loop_init_14 = true;
                while(true) {
                    if (!loop_init_14) {
                        int _e1315 = e;
                        e = (_e1315 + 1);
                    }
                    loop_init_14 = false;
                    int _e1182 = e;
                    if ((_e1182 < 4)) {
                    } else {
                        break;
                    }
                    {
                        int _e1186 = ci.x;
                        id = _e1186;
                        int _e1188 = e;
                        if ((_e1188 == 1)) {
                            int _e1192 = ci.y;
                            id = _e1192;
                        } else {
                            int _e1193 = e;
                            if ((_e1193 == 2)) {
                                int _e1197 = ci.z;
                                id = _e1197;
                            } else {
                                int _e1198 = e;
                                if ((_e1198 == 3)) {
                                    int _e1202 = ci.w;
                                    id = _e1202;
                                }
                            }
                        }
                        int _e1203 = id;
                        if ((_e1203 < 0)) {
                            break;
                        }
                        int _e1208 = id;
                        uint b_30 = (NL_CUT + (NL_CUT_W * uint(_e1208)));
                        float _e1212 = pl_w(b_30);
                        float _e1215 = pl_w((b_30 + 1u));
                        vec2 A_1 = vec2(_e1212, _e1215);
                        float _e1219 = pl_w((b_30 + 2u));
                        float _e1222 = pl_w((b_30 + 3u));
                        vec2 AB = (vec2(_e1219, _e1222) - A_1);
                        float u_33 = clamp((dot((q_27.xz - A_1), AB) / dot(AB, AB)), 0.0, 1.0);
                        float _e1231 = nl_cut_t(b_30, u_33);
                        float age_1 = (time_8 - _e1231);
                        if (!((age_1 <= 0.0))) {
                            local_101 = (age_1 > 6.5);
                        } else {
                            local_101 = true;
                        }
                        bool _e1241 = local_101;
                        if (_e1241) {
                            continue;
                        }
                        vec2 off_2 = (((q_27.xz - A_1) - (AB * u_33)) - ((_e461.xz * age_1) * 0.6));
                        float _e1253 = pl_w((b_30 + 6u));
                        float w_14 = ((_e1253 * 0.7) + (2.6 * sqrt(age_1)));
                        vec2 _e1264 = pl_land((A_1 + (AB * u_33)), 0.0);
                        float h_10 = (q_27.y - _e1264.x);
                        float top_2 = (5.0 + (11.0 * pow(age_1, 0.6)));
                        float k_20 = ((((exp((-(dot(off_2, off_2)) / (w_14 * w_14))) * smoothstep(top_2, (0.15 * top_2), h_10)) * smoothstep(-9.0, -2.0, h_10)) * ((0.9 * exp((-(age_1) / 0.35))) + (0.3 * exp((-(age_1) / 1.7))))) * (1.0 - smoothstep(4.0, 6.5, age_1)));
                        float _e1306 = sm;
                        sm = (_e1306 + k_20);
                        float _e1308 = young;
                        young = max(_e1308, (k_20 * exp((-(age_1) / 0.3))));
                    }
                }
                float _e1318 = sm;
                sm = (_e1318 * (1.0 - smoothstep(24.6, 26.2, time_8)));
                float _e1325 = sm;
                if ((_e1325 > 0.002)) {
                    float _e1340 = nl_noise3_((((q_27 * 0.14285715) + vec3(0.0, (-0.9 * time_8), 0.0)) - ((_e461 * time_8) * 0.09)));
                    float _e1349 = nl_noise3_(((q_27 * 0.3846154) + vec3(4.0, (-2.0 * time_8), 0.0)));
                    float _e1350 = sm;
                    float den2_ = (_e1350 * clamp(((((0.65 * _e1340) + (0.35 * _e1349)) - 0.36) * 4.5), 0.0, 1.0));
                    if ((den2_ > 0.002)) {
                        float _e1372 = young;
                        c2_ = (mix(vec3(0.3, 0.29, 0.29), vec3(0.14, 0.115, 0.095), clamp((_e1372 * 2.0), 0.0, 1.0)) * ((li.sunc * (0.35 + (0.6 * _e1340))) + (li.amb * 0.8)));
                        vec4 _e1389 = l0_2;
                        vec3 a0_1 = (p_31 - _e1389.xyz);
                        vec4 _e1392 = l1_;
                        vec3 a1_1 = (p_31 - _e1392.xyz);
                        vec3 _e1395 = c2_;
                        vec3 _e1396 = lc0_;
                        float _e1398 = l0_2.w;
                        vec3 _e1407 = lc1_;
                        float _e1409 = l1_.w;
                        c2_ = (_e1395 + (((((_e1396 * _e1398) / vec3((1.0 + (dot(a0_1, a0_1) / 40.0)))) + ((_e1407 * _e1409) / vec3((1.0 + (dot(a1_1, a1_1) / 40.0))))) * 1.5) * (0.4 + _e1349)));
                        vec3 _e1425 = c_15;
                        float _e1426 = den;
                        vec3 _e1428 = c2_;
                        float _e1431 = den;
                        c_15 = (((_e1425 * _e1426) + (_e1428 * den2_)) / vec3((_e1431 + den2_)));
                        float _e1435 = den;
                        den = (_e1435 + den2_);
                    }
                }
                float _e1437 = st;
                st = min(_e1437, (sst * (0.8 + (0.4 * j_2))));
            }
            float _e1444 = den;
            if ((_e1444 > 0.002)) {
                float _e1447 = den;
                float _e1449 = st;
                float al_2 = (1.0 - exp(((-(_e1447) * _e1449) * 0.42)));
                vec3 _e1456 = acc_1;
                float _e1457 = tr_1;
                vec3 _e1459 = c_15;
                acc_1 = (_e1456 + ((_e1457 * al_2) * _e1459));
                float _e1462 = tm;
                float _e1463 = tr_1;
                float _e1465 = t_7;
                tm = (_e1462 + ((_e1463 * al_2) * _e1465));
                float _e1468 = wm;
                float _e1469 = tr_1;
                wm = (_e1468 + (_e1469 * al_2));
                float _e1472 = tr_1;
                tr_1 = (_e1472 * (1.0 - al_2));
            }
            float _e1476 = t_7;
            float _e1477 = st;
            t_7 = (_e1476 + _e1477);
        }
    }
    float _e1482 = wm;
    if ((_e1482 <= 0.0)) {
        vec4 _e1485[2] = none;
        return _e1485;
    }
    float _e1486 = tm;
    float _e1487 = wm;
    float tmean = (_e1486 / _e1487);
    float ap_1 = ((1.0 - exp((-(tmean) / 4000.0))) * 0.6);
    vec3 _e1497 = acc_1;
    float _e1499 = tr_1;
    float _e1504 = tr_1;
    return vec4[2](vec4(mix(_e1497, (li.haze * (1.0 - _e1499)), ap_1), _e1504), vec4(tmean, 0.0, 0.0, 0.0));
}

vec4[2] nl_great(vec3 rd_12, vec3 C_9, float a_21, float scene_len_4, NlLight li_1, float j_3) {
    vec4 none_1[2] = vec4[2](vec4(0.0, 0.0, 0.0, 1.0), vec4(60000.0, 0.0, 0.0, 0.0));
    NlCol cl = NlCol(0.0, vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), vec3(0.0), 0.0, vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec3(0.0), vec3(0.0));
    bool local_102 = false;
    vec4 o0_ = vec4(0.0);
    vec4 o1_ = vec4(0.0);
    vec4 o2_ = vec4(0.0);
    ivec3 oi = ivec3(0);
    vec3 od = vec3(30.0);
    bool local_103 = false;
    bool local_104 = false;
    int i_26 = 0;
    vec4 b_15 = vec4(0.0);
    float t_8 = 0.0;
    float tr_2 = 1.0;
    vec3 acc_2 = vec3(0.0);
    float tmid = 0.0;
    float wmid = 0.0;
    int nl_2 = 0;
    float lit_d = 0.0;
    float lc_face = 0.0;
    float lc_bulk = 1.0;
    float sky_occ = 0.0;
    float flat_up = 0.0;
    float em_y = 0.5;
    float em_n = 0.5;
    float em_g = 0.5;
    float em_k = 0.0;
    int i_27 = 0;
    vec3 p_28 = vec3(0.0);
    float d0_2 = 0.0;
    float st_1 = 0.0;
    float den_1 = 0.0;
    vec4 sd = vec4(0.0);
    float hy_2 = 0.0;
    vec3 ql = vec3(0.0);
    float rho = 0.0;
    float adv = 0.0;
    bool done = false;
    bool local_105 = false;
    float left = 0.0;
    bool local_106 = false;
    bool local_107 = false;
    bool local_108 = false;
    bool local_109 = false;
    bool local_110 = false;
    bool local_111 = false;
    bool local_112 = false;
    bool local_113 = false;
    bool local_114 = false;
    vec3 alb_1 = vec3(0.0);
    vec3 c_16 = vec3(0.0);
    bool local_115 = false;
    bool local_116 = false;
    if ((a_21 > 20.6)) {
        vec4 _e20[2] = none_1;
        return _e20;
    }
    NlCol _e21 = nl_cloud(a_21, C_9);
    cl = _e21;
    vec3 _e24 = cl.lo;
    vec3 _e26 = cl.hi;
    vec2 _e27 = pl_box(rd_12, _e24, _e26);
    float t1_2 = min(_e27.y, scene_len_4);
    float _e32 = cl.k3_.x;
    vec3 _e38 = nl_lean(cl, NL_TOP);
    vec3 _e40 = ray_seg(rd_12, C_9, ((C_9 + vec3(0.0, _e32, 0.0)) + _e38));
    if (!((t1_2 <= _e27.x))) {
        float _e49 = cl.k0_.y;
        float _e54 = cl.surge.x;
        float _e57 = cl.surge.y;
        local_102 = (_e40.x > (max((1.25 * _e49), (_e54 + _e57)) + 40.0));
    } else {
        local_102 = true;
    }
    bool _e64 = local_102;
    if (_e64) {
        vec4 _e65[2] = none_1;
        return _e65;
    }
    vec4 _e69 = o0_;
    o1_ = _e69;
    vec4 _e71 = o0_;
    o2_ = _e71;
    if ((a_21 > 2.6)) {
        local_103 = (a_21 < 22.0);
    } else {
        local_103 = false;
    }
    bool _e86 = local_103;
    if (_e86) {
        float _e92 = cl.k0_.y;
        float _e95 = cl.k1_.y;
        local_104 = (_e40.x < (max(_e92, _e95) + 60.0));
    } else {
        local_104 = false;
    }
    bool _e101 = local_104;
    if (_e101) {
        bool loop_init_15 = true;
        while(true) {
            if (!loop_init_15) {
                int _e170 = i_26;
                i_26 = (_e170 + 1);
            }
            loop_init_15 = false;
            int _e104 = i_26;
            if ((_e104 < NL_ORNS)) {
            } else {
                break;
            }
            {
                int _e107 = i_26;
                vec4 _e108 = nl_bauble(cl, _e107);
                b_15 = _e108;
                vec4 _e110 = b_15;
                vec4 _e112 = b_15;
                float r_21 = length((_e110.xyz - (rd_12 * dot(rd_12, _e112.xyz))));
                float _e119 = od.z;
                if ((r_21 >= _e119)) {
                    continue;
                }
                int _e122 = i_26;
                float _e124 = b_15.w;
                float _e125 = nl_bauble_lit(cl, _e122, _e124);
                b_15.w = _e125;
                float _e127 = b_15.w;
                if ((_e127 <= 0.003)) {
                    continue;
                }
                float _e131 = od.x;
                if ((r_21 < _e131)) {
                    vec4 _e133 = o1_;
                    o2_ = _e133;
                    vec4 _e134 = o0_;
                    o1_ = _e134;
                    vec4 _e135 = b_15;
                    o0_ = _e135;
                    int _e136 = i_26;
                    int _e138 = oi.x;
                    int _e140 = oi.y;
                    oi = ivec3(_e136, _e138, _e140);
                    float _e143 = od.x;
                    float _e145 = od.y;
                    od = vec3(r_21, _e143, _e145);
                } else {
                    float _e148 = od.y;
                    if ((r_21 < _e148)) {
                        vec4 _e150 = o1_;
                        o2_ = _e150;
                        vec4 _e151 = b_15;
                        o1_ = _e151;
                        int _e153 = oi.x;
                        int _e154 = i_26;
                        int _e156 = oi.y;
                        oi = ivec3(_e153, _e154, _e156);
                        float _e159 = od.x;
                        float _e161 = od.y;
                        od = vec3(_e159, r_21, _e161);
                    } else {
                        float _e164 = od.z;
                        if ((r_21 < _e164)) {
                            vec4 _e166 = b_15;
                            o2_ = _e166;
                            int _e168 = i_26;
                            oi.z = _e168;
                            od.z = r_21;
                        }
                    }
                }
            }
        }
    }
    int _e174 = oi.x;
    vec3 _e175 = nl_bauble_c(_e174);
    float _e177 = o0_.w;
    vec3 oc0_ = (_e175 * _e177);
    int _e180 = oi.y;
    vec3 _e181 = nl_bauble_c(_e180);
    float _e183 = o1_.w;
    vec3 oc1_ = (_e181 * _e183);
    int _e186 = oi.z;
    vec3 _e187 = nl_bauble_c(_e186);
    float _e189 = o2_.w;
    vec3 oc2_ = (_e187 * _e189);
    vec4 _e191 = o0_;
    vec4 _e194 = o1_;
    vec4 _e197 = o2_;
    vec3 ot = vec3(dot(rd_12, _e191.xyz), dot(rd_12, _e194.xyz), dot(rd_12, _e197.xyz));
    vec3 _e205 = nl_star(a_21, vec2(1.0, 0.0), 0.0);
    vec3 core_4 = (C_9 + _e205);
    float ember = exp((-(a_21) / 0.55));
    float glow_1 = ((1.0 - smoothstep(1.4, 3.8, a_21)) + (0.06 * exp((-(a_21) / 6.0))));
    float hot_4 = (1.0 - smoothstep(1.2, 3.2, a_21));
    float coreg = (smoothstep(0.6, 1.8, a_21) * (1.0 - smoothstep(4.5, 8.0, a_21)));
    float inw = (1.0 - smoothstep(95.0, 190.0, length(C_9.xz)));
    float clear_low = (inw * smoothstep(2.6, 4.6, a_21));
    t_8 = max(_e27.x, (14.0 + (3.0 * j_3)));
    float ph_4 = (0.8 + ((0.5 + (1.6 * li_1.warm)) * pow(clamp(dot(rd_12, li_1.L), 0.0, 1.0), 5.0)));
    float _e298 = cl.calm;
    float reach = mix(27.0, 22.0, _e298);
    float _e303 = cl.calm;
    float near_1 = mix(0.68, 0.78, _e303);
    while(true) {
        p_28 = vec3(0.0);
        d0_2 = 0.0;
        st_1 = 0.0;
        den_1 = 0.0;
        sd = vec4(0.0);
        hy_2 = 0.0;
        ql = vec3(0.0);
        rho = 0.0;
        adv = 0.0;
        done = true;
        bool loop_init_16 = true;
        while(true) {
            if (!loop_init_16) {
                int _e766 = i_27;
                i_27 = (_e766 + 1);
            }
            loop_init_16 = false;
            int _e332 = i_27;
            if ((_e332 < 96)) {
            } else {
                break;
            }
            {
                float _e335 = t_8;
                if (!((_e335 > t1_2))) {
                    float _e340 = tr_2;
                    local_105 = (_e340 < 0.06);
                } else {
                    local_105 = true;
                }
                bool _e344 = local_105;
                if (_e344) {
                    break;
                }
                float _e345 = t_8;
                p_28 = (rd_12 * _e345);
                vec3 _e347 = p_28;
                float _e348 = nl_body(cl, _e347);
                d0_2 = _e348;
                float _e349 = d0_2;
                if ((_e349 > (reach + 10.0))) {
                    float _e353 = t_8;
                    float _e354 = d0_2;
                    t_8 = (_e353 + (((_e354 - reach) - 3.0) * 0.8));
                    continue;
                }
                float _e361 = t_8;
                float _e367 = t_8;
                st_1 = (max(clamp((_e361 * 0.045), 2.2, 4.4), (_e367 * 0.012)) * (0.75 + (0.5 * j_3)));
                den_1 = 0.0;
                float _e377 = d0_2;
                sd = vec4(_e377, 0.5, 4.0, 0.5);
                float _e383 = p_28.y;
                hy_2 = (_e383 - C_9.y);
                float _e386 = hy_2;
                float low_1 = (clear_low * (1.0 - smoothstep(20.0, 46.0, _e386)));
                if ((low_1 > 0.98)) {
                    float _e395 = t_8;
                    float _e396 = st_1;
                    float _e399 = hy_2;
                    t_8 = (_e395 + max((2.0 * _e396), ((20.0 - _e399) / max(rd_12.y, 0.12))));
                    continue;
                }
                left = 1.0;
                float _e411 = cl.bare;
                if ((_e411 > 0.0)) {
                    float _e414 = hy_2;
                    float from0_1 = (2.3 * clamp((_e414 / NL_TOP), 0.0, 1.0));
                    float _e421 = cl.bare;
                    if ((_e421 >= (from0_1 + 5.61))) {
                        left = 0.0;
                    } else {
                        float _e427 = cl.bare;
                        if ((_e427 > from0_1)) {
                            vec3 _e429 = p_28;
                            float _e431 = hy_2;
                            vec3 _e432 = nl_lean(cl, _e431);
                            vec3 lq = ((((_e429 - C_9) - _e432) * 0.029411765) + vec3(7.0, (-0.05 * a_21), 2.0));
                            float _e443 = cl.bare;
                            float _e444 = hy_2;
                            float _e445 = nl_noise3_(lq);
                            float _e450 = nl_noise3_((lq * 2.7));
                            float _e454 = nl_left(_e443, _e444, ((0.75 * _e445) + (0.25 * _e450)));
                            left = _e454;
                        }
                    }
                }
                float _e455 = left;
                if ((_e455 <= 0.0)) {
                    float _e458 = t_8;
                    float _e459 = st_1;
                    t_8 = (_e458 + (2.0 * _e459));
                    continue;
                }
                float _e463 = st_1;
                float _e464 = left;
                float _e475 = d0_2;
                st_1 = (_e463 * (((1.0 + (1.3 * (1.0 - _e464))) + ((0.6 + (1.2 * inw)) * clamp((-(_e475) / 24.0), 0.0, 1.0))) + (0.35 * inw)));
                float _e486 = d0_2;
                if ((_e486 < -50.0)) {
                    float _e489 = d0_2;
                    sd = vec4(_e489, 0.45, 4.0, 0.5);
                    den_1 = 1.0;
                } else {
                    float _e495 = d0_2;
                    if ((_e495 < (reach + 3.0))) {
                        vec3 _e499 = p_28;
                        float _e500 = d0_2;
                        float _e501 = d0_2;
                        vec4 _e505 = nl_smoke(cl, _e499, _e500, (_e501 < (0.6 * reach)));
                        sd = _e505;
                        float _e508 = sd.z;
                        float _e509 = t_8;
                        sd.z = (_e508 + (3.5 * (1.0 - smoothstep(60.0, 170.0, _e509))));
                        float _e519 = sd.x;
                        float _e520 = left;
                        float _e524 = sd.w;
                        float _e535 = sd.z;
                        float _e536 = left;
                        float ramp = clamp((-((_e519 + ((1.0 - _e520) * (3.0 + (24.0 * (1.0 - _e524)))))) / (_e535 + (30.0 * (1.0 - _e536)))), 0.0, 1.0);
                        float _e545 = sd.w;
                        den_1 = (ramp * mix(clamp((0.15 + (1.7 * _e545)), 0.0, 1.0), 1.0, (ramp * ramp)));
                    }
                }
                float _e555 = den_1;
                float _e556 = left;
                float _e563 = left;
                den_1 = ((_e555 * exp((-5.0 * (1.0 - _e556)))) * smoothstep(0.0, 0.12, _e563));
                vec3 _e568 = p_28;
                float _e570 = hy_2;
                vec3 _e571 = nl_lean(cl, _e570);
                ql = ((_e568 - C_9) - _e571);
                vec3 _e573 = ql;
                rho = length(_e573.xz);
                float _e576 = hy_2;
                float _e584 = cl.sr.x;
                float _e589 = cl.sr.x;
                float _e592 = rho;
                float sw_1 = ((1.0 - smoothstep(9.0, 28.0, _e576)) * smoothstep((0.8 * _e584), (1.6 * _e589), _e592));
                float _e595 = den_1;
                float _e607 = t_8;
                den_1 = (((_e595 * (1.0 - ((0.62 + (0.3 * smoothstep(1.5, 6.0, a_21))) * sw_1))) * smoothstep(5.0, 48.0, _e607)) * (1.0 - low_1));
                float _e615 = st_1;
                float _e617 = sd.x;
                float _e619 = st_1;
                int _e624 = i_27;
                float _e635 = sd.x;
                adv = ((_e635 > 0.0) ? max((near_1 * _e617), (((0.26 * _e619) + 0.3) * min((1.0 + (0.07 * float(_e624))), 3.0))) : _e615);
                float _e640 = o0_.w;
                if ((_e640 > 0.0)) {
                    float _e644 = t_8;
                    if ((ot.x >= _e644)) {
                        float _e649 = t_8;
                        float _e650 = adv;
                        local_106 = (ot.x < (_e649 + _e650));
                    } else {
                        local_106 = false;
                    }
                    bool _e654 = local_106;
                    if (_e654) {
                        vec3 _e655 = acc_2;
                        float _e656 = tr_2;
                        float _e659 = od.x;
                        float _e669 = od.x;
                        acc_2 = (_e655 + ((_e656 * oc0_) * ((6.0 * exp(-(pow((_e659 / 1.7), 2.0)))) + (0.3 * exp((-(_e669) / 3.2))))));
                    }
                    float _e680 = t_8;
                    if ((ot.y >= _e680)) {
                        float _e685 = t_8;
                        float _e686 = adv;
                        local_107 = (ot.y < (_e685 + _e686));
                    } else {
                        local_107 = false;
                    }
                    bool _e690 = local_107;
                    if (_e690) {
                        vec3 _e691 = acc_2;
                        float _e692 = tr_2;
                        float _e695 = od.y;
                        float _e705 = od.y;
                        acc_2 = (_e691 + ((_e692 * oc1_) * ((6.0 * exp(-(pow((_e695 / 1.7), 2.0)))) + (0.3 * exp((-(_e705) / 3.2))))));
                    }
                    float _e716 = t_8;
                    if ((ot.z >= _e716)) {
                        float _e721 = t_8;
                        float _e722 = adv;
                        local_108 = (ot.z < (_e721 + _e722));
                    } else {
                        local_108 = false;
                    }
                    bool _e726 = local_108;
                    if (_e726) {
                        vec3 _e727 = acc_2;
                        float _e728 = tr_2;
                        float _e731 = od.z;
                        float _e741 = od.z;
                        acc_2 = (_e727 + ((_e728 * oc2_) * ((6.0 * exp(-(pow((_e731 / 1.7), 2.0)))) + (0.3 * exp((-(_e741) / 3.2))))));
                    }
                }
                float _e751 = den_1;
                if (!((_e751 > 0.002))) {
                    int _e757 = nl_2;
                    local_109 = (_e757 > 0);
                } else {
                    local_109 = true;
                }
                bool _e761 = local_109;
                if (_e761) {
                    done = false;
                    break;
                }
                float _e763 = t_8;
                float _e764 = adv;
                t_8 = (_e763 + _e764);
            }
        }
        bool _e769 = done;
        if (_e769) {
            break;
        }
        int _e770 = i_27;
        i_27 = (_e770 + 1);
        float _e773 = den_1;
        if ((_e773 > 0.002)) {
            int _e776 = nl_2;
            if ((_e776 == 0)) {
                float _e780 = sd.y;
                em_y = _e780;
                vec3 _e781 = ql;
                float _e790 = nl_noise3_(((_e781 * 0.01923077) + vec3(6.1, (-0.02 * a_21), 1.7)));
                em_n = _e790;
                vec3 _e791 = ql;
                float _e800 = nl_noise3_(((_e791 * 0.04) + vec3(1.3, (-0.02 * a_21), 9.2)));
                em_g = _e800;
                vec3 _e801 = ql;
                float _e810 = nl_noise3_(((_e801 * 0.025) + vec3(2.3, (-0.03 * a_21), 5.1)));
                em_k = smoothstep(0.42, 0.68, _e810);
            }
            int _e814 = nl_2;
            if (!((_e814 == 0))) {
                float _e820 = tr_2;
                if ((_e820 > 0.3)) {
                    int _e825 = nl_2;
                    local_111 = ((_e825 % 3) == 0);
                } else {
                    local_111 = false;
                }
                bool _e831 = local_111;
                local_110 = _e831;
            } else {
                local_110 = true;
            }
            bool again = local_110;
            if (!(again)) {
                float _e837 = tr_2;
                if ((_e837 > 0.4)) {
                    float _e842 = t_8;
                    local_113 = (_e842 < 150.0);
                } else {
                    local_113 = false;
                }
                bool _e846 = local_113;
                if (_e846) {
                    float _e850 = sd.x;
                    float _e851 = lit_d;
                    local_114 = (abs((_e850 - _e851)) > 1.5);
                } else {
                    local_114 = false;
                }
                bool _e857 = local_114;
                local_112 = _e857;
            } else {
                local_112 = true;
            }
            bool _e859 = local_112;
            if (_e859) {
                float _e861 = sd.x;
                lit_d = _e861;
                vec3 _e862 = p_28;
                vec3 fp_3 = (_e862 + (li_1.L * 6.5));
                float _e867 = nl_body(cl, fp_3);
                vec4 _e869 = nl_smoke(cl, fp_3, _e867, false);
                float _e872 = sd.x;
                lc_face = (_e869.x - _e872);
            }
            if (again) {
                vec3 _e874 = p_28;
                float _e879 = nl_body(cl, (_e874 + (li_1.L * 15.0)));
                float s1_2 = clamp(((8.0 - _e879) / 25.0), 0.0, 1.0);
                vec3 _e885 = p_28;
                float _e890 = nl_body(cl, (_e885 + (li_1.L * 42.0)));
                float s2_ = clamp(((8.0 - _e890) / 34.0), 0.0, 1.0);
                lc_bulk = exp((-(((s1_2 * 9.0) + (s2_ * 22.0))) * 0.3));
                vec3 _e905 = p_28;
                float _e911 = nl_body(cl, (_e905 + vec3(0.0, 14.0, 0.0)));
                float _e912 = d0_2;
                flat_up = clamp(((_e911 - _e912) / 14.0), 0.0, 1.0);
                sky_occ = clamp(((10.0 - _e911) / 30.0), 0.0, 1.0);
            }
            int _e922 = nl_2;
            nl_2 = (_e922 + 1);
            float _e925 = lc_face;
            float lam_1 = clamp((0.25 + (_e925 / 5.0)), 0.0, 1.0);
            float _e931 = lc_bulk;
            float tsun = (_e931 * lam_1);
            float _e933 = hy_2;
            float hh = clamp((_e933 / 230.0), 0.0, 1.0);
            float _e937 = d0_2;
            float deep_1 = clamp((-(_e937) / 45.0), 0.0, 1.0);
            float _e943 = sd.y;
            float _e953 = sky_occ;
            float ao = (((0.3 + (0.7 * _e943)) * (1.0 - (0.6 * deep_1))) * (1.0 - (0.5 * _e953)));
            float _e959 = em_k;
            float _e960 = em_y;
            float kb = (_e959 * clamp((1.5 - (1.6 * _e960)), 0.0, 1.0));
            float _e968 = sd.w;
            float _e976 = sd.y;
            float mv = (((0.9 + (0.2 * (_e968 - 0.5))) + (0.25 * (_e976 - 0.5))) * (1.0 - (0.2 * kb)));
            float _e988 = sd.y;
            float _e994 = em_n;
            float froze = smoothstep(0.35, 1.5, ((a_21 + (1.5 * (_e988 - 0.6))) + (0.8 * (_e994 - 0.5))));
            float _e1003 = flat_up;
            float _e1005 = sd.y;
            float _e1012 = sd.w;
            float _e1019 = sd.y;
            float heap = smoothstep(0.1, 0.62, (((_e1003 * (0.6 + (0.6 * _e1005))) + (0.22 * (_e1012 - 0.5))) + (0.16 * (_e1019 - 0.4))));
            float _e1029 = cl.grown;
            float _e1033 = cl.grown;
            float _e1036 = hy_2;
            float bough_1 = (smoothstep((14.0 * _e1029), (30.0 * _e1033), _e1036) * smoothstep(0.6, 1.8, a_21));
            alb_1 = (mix(vec3(0.24, 0.17, 0.13), mix(vec3(0.8, 0.85, 0.92), mix(vec3(0.075, 0.24, 0.15), vec3(0.9, 0.93, 0.97), heap), bough_1), froze) * mv);
            float _e1068 = cl.sr.y;
            float _e1075 = cl.sr.y;
            float _e1080 = rho;
            float _e1087 = cl.k0_.z;
            float _e1092 = cl.k0_.z;
            float _e1095 = hy_2;
            float _e1100 = hy_2;
            float stemw = (((smoothstep(0.8, 2.4, a_21) * (1.0 - smoothstep(((1.15 * _e1068) + 4.0), ((1.6 * _e1075) + 12.0), _e1080))) * (1.0 - smoothstep((_e1087 + 2.0), (_e1092 + 26.0), _e1095))) * smoothstep(-2.0, 14.0, _e1100));
            if ((stemw > 0.01)) {
                float _e1108 = ql.z;
                float _e1110 = ql.x;
                float _e1113 = ql.y;
                float _e1114 = nl_stripe(atan(_e1108, _e1110), _e1113, a_21);
                float _e1116 = sd.w;
                float _e1123 = sd.y;
                float sp = ((_e1114 + (1.3 * (_e1116 - 0.5))) + (0.7 * (_e1123 - 0.45)));
                vec3 _e1129 = alb_1;
                float _e1143 = sd.y;
                alb_1 = mix(_e1129, (mix(vec3(0.88, 0.9, 0.94), vec3(0.46, 0.018, 0.022), smoothstep(-0.28, 0.28, sp)) * (0.7 + (0.6 * _e1143))), (stemw * 0.94));
            }
            float mu = clamp(dot(rd_12, li_1.L), 0.0, 1.0);
            float _e1155 = d0_2;
            float thin = exp((min(_e1155, 0.0) / 9.0));
            float through = (0.35 + (((0.5 * thin) * pow(mu, 3.0)) * 2.4));
            vec3 _e1170 = alb_1;
            c_16 = (_e1170 * (((((li_1.skyl * vec3(0.74, 0.96, 1.26)) * ((0.8 * ao) * (0.5 + (0.5 * hh)))) + (vec3(0.13, 0.2, 0.33) * ((li_1.day * 0.95) * ao))) + (vec3(0.042, 0.066, 0.118) * (((1.0 - li_1.day) * ao) * (0.6 + (0.8 * hh))))) + ((li_1.sunc * vec3(0.98, 0.96, 0.92)) * ((0.66 * tsun) * ((0.7 + (ph_4 * 0.32)) + (through * 0.4))))));
            float _e1235 = hy_2;
            float capw = ((hot_4 * (1.0 - (0.8 * stemw))) * smoothstep(-8.0, 6.0, _e1235));
            float _e1240 = d0_2;
            float inner_1 = (1.0 - exp((min(_e1240, 0.0) / 14.0)));
            float surf = ((1.5 * (1.0 - smoothstep(1.4, 3.6, a_21))) + (0.6 * exp((-(a_21) / 1.0))));
            float _e1278 = flat_up;
            float _e1289 = sd.y;
            float _e1295 = sd.y;
            float _e1301 = em_y;
            float e_13 = (((((ember * 5.0) + surf) + ((glow_1 * (0.06 + (((3.2 * inner_1) * inner_1) * (exp((-(a_21) / 4.0)) + 0.12)))) * (0.3 + (1.4 * (1.0 - _e1278))))) * capw) * mix((0.1 + ((2.3 * (1.0 - _e1289)) * (1.0 - _e1295))), ((0.05 + (0.75 * smoothstep(0.2, 1.0, _e1301))) * (1.0 - (0.6 * kb))), smoothstep(0.3, 1.1, a_21)));
            vec3 tcol = mix(mix(vec3(0.9, 0.12, 0.03), vec3(2.8, 0.9, 0.15), clamp(((glow_1 * 1.3) + (0.15 * inner_1)), 0.0, 1.0)), vec3(3.4, 3.0, 2.4), ember);
            float _e1345 = rho;
            float _e1353 = hy_2;
            float _e1364 = sd.y;
            float lowlit = (((((1.0 - capw) * ((ember * 2.0) + ((0.42 * glow_1) * exp((-(_e1345) / 60.0))))) * exp((-(max(_e1353, 0.0)) / 70.0))) * 0.4) * (0.35 + (1.3 * (1.0 - _e1364))));
            float whole = smoothstep(0.2, 0.9, a_21);
            float _e1375 = em_n;
            float _e1387 = sd.y;
            float la_1 = ((a_21 * (0.6 + (1.6 * clamp(((_e1375 - 0.25) * 2.0), 0.0, 1.0)))) * (0.55 + (0.9 * _e1387)));
            float ht = exp((-(la_1) / 0.8));
            float _e1405 = em_g;
            vec3 hue = mix(vec3(1.25, 0.24, 0.05), vec3(0.9, 0.12, 0.05), smoothstep(0.54, 0.68, _e1405));
            vec3 fc_2 = mix(mix(hue, vec3(2.5, 0.62, 0.07), smoothstep(0.16, 0.45, ht)), vec3(3.2, 2.1, 0.85), smoothstep(0.5, 0.95, ht));
            float _e1427 = sd.y;
            float fold = ((pow((1.0 - _e1427), 2.0) * smoothstep(0.4, 1.2, a_21)) * (1.0 - smoothstep(1.8, 3.6, a_21)));
            float fe = (((((1.25 * ht) * ht) + (0.12 * ht)) + (0.8 * fold)) * hot_4);
            float en = ((e_13 * (1.0 + (1.6 * (1.0 - li_1.day)))) * (1.0 - whole));
            vec3 _e1463 = c_16;
            c_16 = (((_e1463 * (1.0 - clamp(((en * 1.2) + (fe * whole)), 0.0, 1.0))) + (tcol * ((en * 0.6) + lowlit))) + (fc_2 * ((fe * whole) * 0.62)));
            {
                float _e1483 = sd.y;
                float _e1487 = sd.y;
                float cre_1 = ((1.0 - _e1483) * (1.0 - _e1487));
                vec3 _e1491 = p_28;
                vec3 dc_2 = (_e1491 - core_4);
                float g_11 = ((coreg * exp((-(dot(dc_2, dc_2)) / 900.0))) * (0.35 + (1.2 * cre_1)));
                float _e1505 = cl.bare;
                float gone = (1.0 - smoothstep(0.5, 4.0, _e1505));
                float _e1524 = em_k;
                float warm = (((smoothstep(1.2, 2.6, a_21) * exp((-(max((a_21 - 2.2), 0.0)) / 1.9))) * cre_1) * (0.5 + (0.9 * _e1524)));
                float _e1534 = em_n;
                float ice = ((((smoothstep(2.4, 5.5, a_21) * cre_1) * (0.35 + (0.65 * _e1534))) * gone) * (1.0 - (0.7 * stemw)));
                vec3 _e1546 = c_16;
                c_16 = (((_e1546 + ((vec3(1.9, 0.52, 0.09) * warm) * 0.42)) + ((vec3(2.6, 1.7, 0.75) * g_11) * 0.9)) + ((vec3(0.1, 0.26, 0.46) * ice) * mix(0.3, 0.42, li_1.day)));
                vec3 _e1574 = p_28;
                vec4 _e1575 = o0_;
                vec3 e0_ = (_e1574 - _e1575.xyz);
                vec3 _e1578 = p_28;
                vec4 _e1579 = o1_;
                vec3 e1_1 = (_e1578 - _e1579.xyz);
                vec3 _e1582 = p_28;
                vec4 _e1583 = o2_;
                vec3 e2_1 = (_e1582 - _e1583.xyz);
                vec3 _e1586 = c_16;
                float _e1611 = sd.y;
                c_16 = (_e1586 + (((((oc0_ / vec3((1.0 + (dot(e0_, e0_) / 7.0)))) + (oc1_ / vec3((1.0 + (dot(e1_1, e1_1) / 7.0))))) + (oc2_ / vec3((1.0 + (dot(e2_1, e2_1) / 7.0))))) * (0.35 + (0.65 * _e1611))) * 0.5));
            }
            float _e1620 = den_1;
            float _e1624 = st_1;
            float al_3 = (1.0 - exp(((-(_e1620) * 0.42) * _e1624)));
            vec3 _e1629 = acc_2;
            float _e1630 = tr_2;
            vec3 _e1632 = c_16;
            acc_2 = (_e1629 + ((_e1630 * al_3) * _e1632));
            float _e1635 = tmid;
            float _e1636 = tr_2;
            float _e1638 = t_8;
            tmid = (_e1635 + ((_e1636 * al_3) * _e1638));
            float _e1641 = wmid;
            float _e1642 = tr_2;
            wmid = (_e1641 + (_e1642 * al_3));
            float _e1645 = tr_2;
            tr_2 = (_e1645 * (1.0 - al_3));
        }
        float _e1649 = t_8;
        float _e1650 = adv;
        t_8 = (_e1649 + _e1650);
    }
    float _e1652 = tr_2;
    if ((_e1652 > 0.999)) {
        float _e1657 = wmid;
        local_115 = (_e1657 <= 0.0);
    } else {
        local_115 = false;
    }
    bool _e1661 = local_115;
    if (_e1661) {
        float _e1665 = o0_.w;
        local_116 = (_e1665 <= 0.0);
    } else {
        local_116 = false;
    }
    bool _e1669 = local_116;
    if (_e1669) {
        vec4 _e1670[2] = none_1;
        return _e1670;
    }
    float _e1672 = tmid;
    float _e1673 = wmid;
    float _e1677 = wmid;
    float dist_1 = ((_e1677 > 0.001) ? (_e1672 / max(_e1673, 0.0001)) : _e40.y);
    float ap_2 = (((1.0 - exp((-(dist_1) / 4000.0))) * 0.7) * mix(0.25, 1.0, smoothstep(2.0, 5.0, a_21)));
    vec3 _e1696 = acc_2;
    float _e1698 = tr_2;
    float _e1703 = tr_2;
    return vec4[2](vec4(mix(_e1696, (li_1.haze * (1.0 - _e1698)), ap_2), _e1703), vec4(dist_1, 0.0, 0.0, 0.0));
}

float nl_depth(float t0_, float a0_, float t1_, float a1_) {
    if ((t0_ > 59000.0)) {
        return t1_;
    }
    bool near1_ = (t1_ < t0_);
    float w0_ = ((1.0 - a0_) * (near1_ ? a1_ : 1.0));
    float w1_ = ((1.0 - a1_) * (near1_ ? 1.0 : a0_));
    return (((t0_ * w0_) + (t1_ * w1_)) / max((w0_ + w1_), 1e-5));
}

void nl_trails(inout vec4 hc, vec3 rd_13, vec3 C_10, float time_9, float far_3, float ct_1, NlLight li_2, float px_a_2) {
    bool local_117 = false;
    bool local_118 = false;
    bool local_119 = false;
    bool local_120 = false;
    bool local_121 = false;
    vec3 qa_1 = vec3(0.0);
    float agea = 0.0;
    vec4 best_1 = vec4(0.0);
    bool skip = false;
    int i_28 = 0;
    bool local_122 = false;
    bool local_123 = false;
    int i_29 = 0;
    bool local_124 = false;
    vec3 fix = vec3(0.0);
    vec3 qa_2 = vec3(0.0);
    vec4 best_2 = vec4(0.0);
    int s_5 = 0;
    bool local_125 = false;
    vec3 fix_1 = vec3(0.0);
    vec3 qa_3 = vec3(0.0);
    float agea_1 = 0.0;
    vec4 best_3 = vec4(0.0);
    int s_6 = 1;
    bool local_126 = false;
    int i_30 = 0;
    bool local_127 = false;
    bool local_128 = false;
    bool local_129 = false;
    bool local_130 = false;
    vec3 qa_4 = vec3(0.0);
    vec4 best_4 = vec4(0.0);
    int s_7 = 0;
    vec3 _e8 = pl_wind();
    float since_1 = max((time_9 - NL_GLINT), 0.0);
    vec3 _e14 = pl_v3_(NL_SLEIGH);
    vec3 _e16 = pl_v3_(NL_STARW);
    vec3 sl_1 = ((since_1 > 0.0) ? _e16 : _e14);
    float _e21 = pl_w(67u);
    float _e23 = pl_w(0u);
    if ((_e23 > 1.0)) {
        local_117 = (time_9 > -0.8);
    } else {
        local_117 = false;
    }
    bool _e31 = local_117;
    if (_e31) {
        if (!((_e21 > 0.0))) {
            if ((since_1 > 0.0)) {
                local_120 = (since_1 < 5.3);
            } else {
                local_120 = false;
            }
            bool _e46 = local_120;
            local_119 = _e46;
        } else {
            local_119 = true;
        }
        bool _e48 = local_119;
        local_118 = _e48;
    } else {
        local_118 = false;
    }
    bool _e50 = local_118;
    if (_e50) {
        bool _e56 = nl_by(NL_NEAR_TRAIL, C_10, rd_13, (2.0 * px_a_2));
        local_121 = _e56;
    } else {
        local_121 = false;
    }
    bool _e58 = local_121;
    if (_e58) {
        float _e61 = pl_w(NL_NEAR_STEP);
        qa_1 = (((C_10 + sl_1) + vec3(0.0, (-2.0 + (0.5 * since_1)), 0.0)) + (_e8 * since_1));
        agea = since_1;
        bool loop_init_17 = true;
        while(true) {
            if (!loop_init_17) {
                int _e167 = i_28;
                i_28 = (_e167 + 1);
            }
            loop_init_17 = false;
            int _e82 = i_28;
            if ((_e82 < 34)) {
            } else {
                break;
            }
            {
                int _e85 = i_28;
                float te = ((_e61 - float(_e85)) * 0.16);
                if ((te < -1.0)) {
                    break;
                }
                float age_2 = (time_9 - te);
                int _e92 = i_28;
                if (((_e92 % 6) == 0)) {
                    int _e99 = i_28;
                    bool _e107 = nl_by((NL_NEAR_SIX + (4u * uint((_e99 / 6)))), C_10, rd_13, (2.0 * px_a_2));
                    skip = !(_e107);
                }
                bool _e109 = skip;
                if (_e109) {
                    int _e112 = i_28;
                    local_122 = ((_e112 % 6) != 5);
                } else {
                    local_122 = false;
                }
                bool _e118 = local_122;
                if (_e118) {
                    continue;
                }
                int _e121 = i_28;
                vec3 _e125 = pl_v3_((NL_NEAR_NODE + (3u * uint(_e121))));
                vec3 qb_2 = (C_10 + _e125);
                bool _e127 = skip;
                if (_e127) {
                    qa_1 = qb_2;
                    agea = age_2;
                    continue;
                }
                float _e129 = best_1.x;
                vec3 _e131 = qa_1;
                float _e132 = agea;
                vec4 _e136 = nl_piece(_e129, 1.9, rd_13, _e131, qb_2, vec2(_e132, age_2), 1.1, 1.7, far_3, ct_1, C_10, _e8, px_a_2);
                float k_21 = ((((_e136.x * exp((-(_e136.w) / 1.9))) * (1.0 - smoothstep(3.6, 5.3, _e136.w))) * smoothstep(0.02, 0.12, _e136.w)) * smoothstep(-1.0, 0.9, (time_9 - _e136.w)));
                float _e163 = best_1.x;
                if ((k_21 > _e163)) {
                    best_1 = vec4(k_21, _e136.yzw);
                }
                qa_1 = qb_2;
                agea = age_2;
            }
        }
        float _e171 = best_1.x;
        if ((_e171 > 0.0)) {
            float _e175 = best_1.x;
            float al_4 = (1.0 - exp((-(_e175) * 0.5)));
            float _e188 = best_1.y;
            float _e202 = best_1.w;
            float _e209 = best_1.y;
            vec3 c_36 = ((vec3(0.055, 0.05, 0.05) * ((li_2.sunc * (0.4 + (0.8 * _e188))) + li_2.amb)) + (((vec3(2.4, 0.5, 0.06) * exp((-(_e202) / 0.16))) * _e209) * _e21));
            float _e215 = best_1.z;
            pl_over(hc, mix(c_36, li_2.haze, ((1.0 - exp((-(_e215) / 3000.0))) * 0.7)), al_4);
        }
    }
    if ((time_9 > 8.6)) {
        local_123 = (time_9 < 26.0);
    } else {
        local_123 = false;
    }
    bool _e232 = local_123;
    if (_e232) {
        bool loop_init_18 = true;
        while(true) {
            if (!loop_init_18) {
                int _e409 = i_29;
                i_29 = (_e409 + 1);
            }
            loop_init_18 = false;
            int _e235 = i_29;
            if ((_e235 < NL_THROWS)) {
            } else {
                break;
            }
            {
                int _e240 = i_29;
                uint b_31 = (NL_THR + (5u * uint(_e240)));
                float _e244 = pl_w(b_31);
                float _e247 = pl_w((b_31 + 1u));
                if (!((time_9 < _e244))) {
                    local_124 = (time_9 > (_e247 + 1.6));
                } else {
                    local_124 = true;
                }
                bool _e256 = local_124;
                if (_e256) {
                    continue;
                }
                float te1_ = min(time_9, _e247);
                int _e260 = i_29;
                float _e266 = pl_w(((NL_THROWN + (4u * uint(_e260))) + 3u));
                bool live = (_e266 > 0.5);
                fix = vec3(0.0);
                if (live) {
                    int _e274 = i_29;
                    vec3 _e278 = pl_v3_((NL_THROWN + (4u * uint(_e274))));
                    int _e279 = i_29;
                    vec3 _e280 = nl_thrown(_e279, time_9);
                    fix = (_e278 - _e280);
                }
                int _e282 = i_29;
                vec3 _e283 = nl_thrown(_e282, _e244);
                int _e284 = i_29;
                vec3 _e285 = nl_thrown(_e284, te1_);
                vec3 mid_1 = (C_10 + (0.5 * (_e283 + _e285)));
                float r_22 = ((0.6 * length((_e285 - _e283))) + 14.0);
                if ((length((mid_1 - (rd_13 * max(dot(mid_1, rd_13), 0.0)))) > r_22)) {
                    continue;
                }
                vec3 _e304 = fix;
                qa_2 = ((C_10 + _e285) + _e304);
                best_2 = vec4(0.0);
                s_5 = 1;
                bool loop_init_19 = true;
                while(true) {
                    if (!loop_init_19) {
                        int _e363 = s_5;
                        s_5 = (_e363 + 1);
                    }
                    loop_init_19 = false;
                    int _e312 = s_5;
                    if ((_e312 <= 10)) {
                    } else {
                        break;
                    }
                    {
                        int _e315 = s_5;
                        float te_1 = mix(te1_, _e244, (float(_e315) / 10.0));
                        int _e320 = i_29;
                        vec3 _e321 = nl_thrown(_e320, te_1);
                        vec3 _e323 = fix;
                        vec3 qb_3 = (((C_10 + _e321) + (_e323 * exp((-((te1_ - te_1)) * 4.0)))) + (_e8 * (time_9 - te_1)));
                        float _e335 = best_2.x;
                        vec3 _e337 = qa_2;
                        int _e338 = s_5;
                        vec4 _e350 = nl_piece(_e335, 0.7, rd_13, _e337, qb_3, vec2((time_9 - mix(te1_, _e244, (float((_e338 - 1)) / 10.0))), (time_9 - te_1)), 0.5, 1.5, far_3, ct_1, C_10, _e8, px_a_2);
                        float k_22 = (_e350.x * exp((-(_e350.w) / 0.7)));
                        float _e359 = best_2.x;
                        if ((k_22 > _e359)) {
                            best_2 = vec4(k_22, _e350.yzw);
                        }
                        qa_2 = qb_3;
                    }
                }
                float _e367 = best_2.x;
                if ((_e367 > 0.0)) {
                    float _e376 = best_2.y;
                    float _e392 = best_2.w;
                    float _e402 = best_2.x;
                    pl_over(hc, ((vec3(0.4, 0.39, 0.38) * ((li_2.sunc * (0.4 + (0.6 * _e376))) + (li_2.amb * 0.8))) + ((vec3(2.0, 0.7, 0.15) * exp((-(_e392) / 0.1))) * 0.6)), (1.0 - exp((-(_e402) * 0.35))));
                }
            }
        }
    }
    if ((time_9 > NL_DROP)) {
        local_125 = (time_9 < 30.8);
    } else {
        local_125 = false;
    }
    bool _e419 = local_125;
    if (_e419) {
        float te1_1 = min(time_9, NL_HIT);
        float _e423 = pl_w(71u);
        vec3 _e425 = nl_fall(NL_DROP);
        vec3 bb_1 = (_e425 + C_10);
        vec3 _e427 = nl_fall(te1_1);
        vec3 be_1 = (_e427 + C_10);
        vec3 _e429 = ray_seg(rd_13, bb_1, be_1);
        if ((_e429.x < 40.0)) {
            if ((_e423 > 0.0)) {
                vec3 _e439 = pl_v3_(NL_LAST);
                vec3 _e440 = nl_fall(time_9);
                fix_1 = (_e439 - _e440);
            }
            vec3 _e442 = fix_1;
            qa_3 = (be_1 + _e442);
            agea_1 = (time_9 - te1_1);
            bool loop_init_20 = true;
            while(true) {
                if (!loop_init_20) {
                    int _e515 = s_6;
                    s_6 = (_e515 + 1);
                }
                loop_init_20 = false;
                int _e453 = s_6;
                if ((_e453 <= 30)) {
                } else {
                    break;
                }
                {
                    int _e455 = s_6;
                    float u_34 = (float(_e455) / float(30));
                    float te_2 = mix(te1_1, 23.92, u_34);
                    if ((te_2 > te1_1)) {
                        break;
                    }
                    float age_3 = (time_9 - te_2);
                    vec3 wob = ((vec3(sin((te_2 * 9.1)), 0.0, cos((te_2 * 7.7))) * min(age_3, 2.0)) * 0.8);
                    vec3 _e476 = nl_fall(te_2);
                    vec3 _e478 = fix_1;
                    vec3 qb_4 = ((((C_10 + _e476) + (_e478 * exp((-((te1_1 - te_2)) * 3.0)))) + (_e8 * age_3)) + wob);
                    float _e490 = best_3.x;
                    vec3 _e492 = qa_3;
                    float _e493 = agea_1;
                    vec4 _e497 = nl_piece(_e490, 2.6, rd_13, _e492, qb_4, vec2(_e493, age_3), 1.8, 2.6, far_3, ct_1, C_10, _e8, px_a_2);
                    float k_23 = ((_e497.x * exp((-(_e497.w) / 2.6))) * smoothstep(0.0, 0.1, _e497.w));
                    float _e511 = best_3.x;
                    if ((k_23 > _e511)) {
                        best_3 = vec4(k_23, _e497.yzw);
                    }
                    qa_3 = qb_4;
                    agea_1 = age_3;
                }
            }
            float _e519 = best_3.x;
            if ((_e519 > 0.0)) {
                float _e528 = best_3.y;
                float _e544 = best_3.w;
                float _e551 = best_3.y;
                vec3 c_37 = ((vec3(0.16, 0.145, 0.14) * ((li_2.sunc * (0.35 + (0.8 * _e528))) + (li_2.amb * 0.9))) + (((vec3(2.6, 0.75, 0.14) * exp((-(_e544) / 0.22))) * (0.3 + _e551)) * step(time_9, NL_HIT)));
                float _e561 = best_3.z;
                float _e572 = best_3.x;
                pl_over(hc, mix(c_37, li_2.haze, ((1.0 - exp((-(_e561) / 3000.0))) * 0.7)), (((1.0 - exp((-(_e572) * 0.4))) * exp((-(max((time_9 - NL_HIT), 0.0)) / 1.1))) * (1.0 - smoothstep(2.0, 3.4, (time_9 - NL_HIT)))));
            }
        }
    }
    if ((time_9 > NL_HIT)) {
        local_126 = (time_9 < 43.4);
    } else {
        local_126 = false;
    }
    bool _e603 = local_126;
    if (_e603) {
        bool loop_init_21 = true;
        while(true) {
            if (!loop_init_21) {
                int _e900 = i_30;
                i_30 = (_e900 + 1);
            }
            loop_init_21 = false;
            int _e606 = i_30;
            if ((_e606 < NL_TRAILS)) {
            } else {
                break;
            }
            {
                int _e611 = i_30;
                bool _e617 = nl_by((NL_NEAR_SMOKING + (4u * uint(_e611))), C_10, rd_13, (8.0 * px_a_2));
                if (!(_e617)) {
                    continue;
                }
                int _e621 = i_30;
                uint b_32 = (NL_TRAIL + (NL_TRAIL_W * uint(_e621)));
                float _e627 = pl_w((b_32 + 3u));
                float _e630 = pl_w((b_32 + 7u));
                if (!((_e627 <= 0.0))) {
                    local_127 = (time_9 <= _e627);
                } else {
                    local_127 = true;
                }
                bool _e638 = local_127;
                if (!(_e638)) {
                    local_128 = (time_9 > (_e630 + 3.0));
                } else {
                    local_128 = true;
                }
                bool _e646 = local_128;
                if (_e646) {
                    continue;
                }
                vec3 _e647 = pl_v3_(b_32);
                vec3 _e650 = pl_v3_((b_32 + 4u));
                float s1_3 = (min(time_9, _e630) - _e627);
                float s0_2 = max(((time_9 - _e627) - 3.0), 0.0);
                if ((s0_2 >= s1_3)) {
                    continue;
                }
                if ((time_9 <= _e630)) {
                    vec3 P_5 = (((C_10 + _e647) + (_e650 * (time_9 - _e627))) - vec3(0.0, ((13.0 * (time_9 - _e627)) * (time_9 - _e627)), 0.0));
                    bool _e675 = nl_ember;
                    if (!(_e675)) {
                        local_129 = (length((P_5 - (rd_13 * dot(rd_13, P_5)))) < (14.0 + ((6.0 * px_a_2) * length(P_5))));
                    } else {
                        local_129 = true;
                    }
                    bool _e691 = local_129;
                    nl_ember = _e691;
                }
                vec3 qe = (((C_10 + _e647) + (_e650 * s1_3)) - vec3(0.0, ((13.0 * s1_3) * s1_3), 0.0));
                vec3 qs = (((C_10 + _e647) + (_e650 * s0_2)) - vec3(0.0, ((13.0 * s0_2) * s0_2), 0.0));
                float sm_1 = (0.5 * (s0_2 + s1_3));
                vec3 qm = (((C_10 + _e647) + (_e650 * sm_1)) - vec3(0.0, ((13.0 * sm_1) * sm_1), 0.0));
                vec3 _e733 = ray_seg(rd_13, (qs + (_e8 * ((time_9 - _e627) - s0_2))), (qm + (_e8 * ((time_9 - _e627) - sm_1))));
                vec3 _e742 = ray_seg(rd_13, (qm + (_e8 * ((time_9 - _e627) - sm_1))), (qe + (_e8 * ((time_9 - _e627) - s1_3))));
                float r_23 = (11.0 + (((NL_G * (s1_3 - s0_2)) * (s1_3 - s0_2)) / 32.0));
                if (!((min(_e733.x, _e742.x) > max(r_23, (((r_23 * px_a_2) * 0.25) * min(_e733.y, _e742.y)))))) {
                    local_130 = (min(_e733.y, _e742.y) > (ct_1 + 40.0));
                } else {
                    local_130 = true;
                }
                bool _e774 = local_130;
                if (_e774) {
                    continue;
                }
                qa_4 = qe;
                best_4 = vec4(0.0);
                s_7 = 1;
                bool loop_init_22 = true;
                while(true) {
                    if (!loop_init_22) {
                        int _e842 = s_7;
                        s_7 = (_e842 + 1);
                    }
                    loop_init_22 = false;
                    int _e781 = s_7;
                    if ((_e781 <= 9)) {
                    } else {
                        break;
                    }
                    {
                        int _e784 = s_7;
                        float se = mix(s1_3, s0_2, (float(_e784) / 9.0));
                        float age_4 = ((time_9 - _e627) - se);
                        vec3 qb_5 = ((((C_10 + _e647) + (_e650 * se)) - vec3(0.0, (((13.0 * se) * se) - (0.6 * age_4)), 0.0)) + (_e8 * age_4));
                        float _e807 = best_4.x;
                        vec3 _e809 = qa_4;
                        int _e811 = s_7;
                        vec4 _e822 = nl_piece(_e807, 1.1, rd_13, _e809, qb_5, vec2(((time_9 - _e627) - mix(s1_3, s0_2, (float((_e811 - 1)) / 9.0))), age_4), 0.9, 1.5, far_3, ct_1, C_10, _e8, px_a_2);
                        float k_24 = ((_e822.x * exp((-(_e822.w) / 1.1))) * (1.0 - smoothstep(1.8, 3.0, _e822.w)));
                        float _e838 = best_4.x;
                        if ((k_24 > _e838)) {
                            best_4 = vec4(k_24, _e822.yzw);
                        }
                        qa_4 = qb_5;
                    }
                }
                float _e846 = best_4.x;
                if ((_e846 > 0.0)) {
                    float _e855 = best_4.y;
                    float _e871 = best_4.w;
                    vec3 c_38 = ((vec3(0.1, 0.09, 0.085) * ((li_2.sunc * (0.4 + (0.8 * _e855))) + (li_2.amb * 0.9))) + ((vec3(2.4, 0.6, 0.08) * exp((-(_e871) / 0.14))) * step(time_9, _e630)));
                    float _e882 = best_4.z;
                    float _e893 = best_4.x;
                    pl_over(hc, mix(c_38, li_2.haze, ((1.0 - exp((-(_e882) / 3000.0))) * 0.7)), (1.0 - exp((-(_e893) * 0.4))));
                }
            }
        }
        return;
    } else {
        return;
    }
}

float nl_moon_tone(vec2 c_17) {
    float a_22 = 0.0;
    uint i_31 = 0u;
    vec2 p_32 = (((c_17 + vec2(0.5)) / vec2(24.0)) - vec2(1.0));
    vec3 n_16 = vec3(p_32, sqrt(max((1.0 - dot(p_32, p_32)), 0.0)));
    vec3 _e20 = pl_rot(1, (n_16 * 1.5));
    float _e27 = gfbm3_((_e20 + vec3(3.7, 1.2, 0.4)), 3);
    a_22 = ((3.0 - step(0.47, _e27)) - step(0.56, _e27));
    bool loop_init_23 = true;
    while(true) {
        if (!loop_init_23) {
            uint _e98 = i_31;
            i_31 = (_e98 + 1u);
        }
        loop_init_23 = false;
        uint _e38 = i_31;
        if ((_e38 < 7u)) {
        } else {
            break;
        }
        {
            uint _e41 = i_31;
            float _e44 = mh(_e41, 41u, 3u);
            uint _e45 = i_31;
            float _e48 = mh(_e45, 41u, 4u);
            uint _e49 = i_31;
            float _e52 = mh(_e49, 41u, 5u);
            vec3 h_11 = vec3(_e44, _e48, _e52);
            vec2 q_28 = (c_17 - floor(((vec2(0.5) + ((0.4 * vec2(cos((h_11.x * 6.2831855)), sin((h_11.x * 6.2831855)))) * sqrt(h_11.y))) * NL_MOON_N)));
            float r_24 = (1.3 + ((2.4 * h_11.z) * h_11.z));
            float d_22 = length(q_28);
            float _e83 = a_22;
            a_22 = ((_e83 - step(d_22, r_24)) + ((step(r_24, d_22) * step(d_22, (r_24 + 0.9))) * step((q_28.x - q_28.y), -1.5)));
        }
    }
    float _e101 = a_22;
    return clamp((_e101 - step(0.93, length((p_32 - vec2(-0.13, 0.13))))), 0.0, 3.0);
}

bool nl_moon_flake(vec2 c_18) {
    bool local_131 = false;
    bool local_132 = false;
    bool local_133 = false;
    bool local_134 = false;
    bool local_135 = false;
    bool local_136 = false;
    bool local_137 = false;
    bool local_138 = false;
    bool local_139 = false;
    bool local_140 = false;
    bool local_141 = false;
    bool local_142 = false;
    bool local_143 = false;
    bool local_144 = false;
    bool local_145 = false;
    bool local_146 = false;
    bool local_147 = false;
    bool local_148 = false;
    bool local_149 = false;
    bool local_150 = false;
    vec2 q_29 = floor(abs(((c_18 + vec2(0.5)) - vec2(24.0))));
    float h_12 = floor((q_29.x * 0.5));
    float up_9 = (q_29.y - h_12);
    float up9_ = ((q_29.y - 4.0) + floor(((q_29.x - 9.0) * 0.5)));
    float up14_ = ((q_29.y - 7.0) + floor(((q_29.x - 14.0) * 0.5)));
    if ((q_29.x < 0.5)) {
        local_131 = (q_29.y < 21.5);
    } else {
        local_131 = false;
    }
    bool _e44 = local_131;
    if (!(_e44)) {
        if ((q_29.x < 19.5)) {
            local_133 = (up_9 > -0.5);
        } else {
            local_133 = false;
        }
        bool _e56 = local_133;
        if (_e56) {
            local_134 = (up_9 < 1.5);
        } else {
            local_134 = false;
        }
        bool _e62 = local_134;
        local_132 = _e62;
    } else {
        local_132 = true;
    }
    bool _e64 = local_132;
    if (!(_e64)) {
        if ((abs((up_9 - 8.0)) < 0.5)) {
            local_136 = (q_29.x < 8.5);
        } else {
            local_136 = false;
        }
        bool _e79 = local_136;
        local_135 = _e79;
    } else {
        local_135 = true;
    }
    bool _e81 = local_135;
    if (!(_e81)) {
        if ((abs((up_9 - 13.0)) < 0.5)) {
            local_138 = (q_29.x < 6.5);
        } else {
            local_138 = false;
        }
        bool _e96 = local_138;
        local_137 = _e96;
    } else {
        local_137 = true;
    }
    bool _e98 = local_137;
    if (!(_e98)) {
        if ((abs((q_29.x - 9.0)) < 0.5)) {
            local_140 = (q_29.y > 3.5);
        } else {
            local_140 = false;
        }
        bool _e114 = local_140;
        if (_e114) {
            local_141 = (q_29.y < 9.5);
        } else {
            local_141 = false;
        }
        bool _e121 = local_141;
        local_139 = _e121;
    } else {
        local_139 = true;
    }
    bool _e123 = local_139;
    if (!(_e123)) {
        if ((abs((q_29.x - 14.0)) < 0.5)) {
            local_143 = (q_29.y > 6.5);
        } else {
            local_143 = false;
        }
        bool _e139 = local_143;
        if (_e139) {
            local_144 = (q_29.y < 11.5);
        } else {
            local_144 = false;
        }
        bool _e146 = local_144;
        local_142 = _e146;
    } else {
        local_142 = true;
    }
    bool _e148 = local_142;
    if (!(_e148)) {
        if ((q_29.x > 8.5)) {
            local_146 = (q_29.x < 16.5);
        } else {
            local_146 = false;
        }
        bool _e161 = local_146;
        if (_e161) {
            local_147 = (abs(up9_) < 0.5);
        } else {
            local_147 = false;
        }
        bool _e168 = local_147;
        local_145 = _e168;
    } else {
        local_145 = true;
    }
    bool _e170 = local_145;
    if (!(_e170)) {
        if ((q_29.x > 13.5)) {
            local_149 = (q_29.x < 20.5);
        } else {
            local_149 = false;
        }
        bool _e183 = local_149;
        if (_e183) {
            local_150 = (abs(up14_) < 0.5);
        } else {
            local_150 = false;
        }
        bool _e190 = local_150;
        local_148 = _e190;
    } else {
        local_148 = true;
    }
    bool _e192 = local_148;
    return _e192;
}

vec2 nl_moon_sq(vec2 v_8) {
    return floor((((v_8 * 0.5) + vec2(0.5)) * NL_MOON_N));
}

vec4 nl_moon_at(vec2 c_19) {
    vec3 col_5 = vec3(0.0);
    vec2 p_33 = (((c_19 + vec2(0.5)) / vec2(24.0)) - vec2(1.0));
    if ((dot(p_33, p_33) > 1.0)) {
        return vec4(0.0);
    }
    float _e15 = nl_moon_tone(c_19);
    col_5 = (vec3(0.4, 0.46, 0.6) + (vec3(0.1, 0.1033, 0.0867) * _e15));
    bool _e27 = nl_moon_flake(c_19);
    if (_e27) {
        vec3 _e28 = col_5;
        col_5 = mix(_e28, vec3(0.93, 0.97, 1.0), 0.72);
    }
    vec3 _e35 = col_5;
    vec3 _e36 = srgb_to_linear(_e35);
    return vec4(_e36, 1.0);
}

float nl_moon_on(float time_10) {
    float _e3 = step5_(NL_MOON_IN, NL_MOON_UP, time_10);
    float _e6 = step5_(48.5, 51.7, time_10);
    float _e11 = pl_w(12u);
    return ((_e3 * (1.0 - _e6)) * step(1e-6, _e11));
}

vec3 nl_moon(vec3 col_6, vec3 rd_14, float time_11, NlLight li_3, float px_a_3) {
    bool local_151 = false;
    vec3 o_5 = vec3(0.0);
    vec4 mc = vec4(0.0);
    vec4 last = vec4(0.0);
    vec2 had = vec2(-1000.0);
    int i_32 = 0;
    vec3 _e6 = pl_v3_(9u);
    float _e8 = pl_w(12u);
    float _e9 = nl_moon_on(time_11);
    if (!((_e8 <= 0.0))) {
        local_151 = (_e9 <= 0.0);
    } else {
        local_151 = true;
    }
    bool _e18 = local_151;
    if (_e18) {
        return col_6;
    }
    if ((dot(rd_14, _e6) < 0.6)) {
        return col_6;
    }
    vec3 ux = normalize(cross(_e6, vec3(0.0, 1.0, 0.0)));
    vec3 uy = cross(ux, _e6);
    vec2 v_10 = (vec2(dot(rd_14, ux), dot(rd_14, uy)) / vec2(_e8));
    float r_25 = length(v_10);
    float halo = ((0.26 * exp((-(max((r_25 - 0.95), 0.0)) / 0.17))) + (0.12 * exp((-(max((r_25 - 0.95), 0.0)) / 0.85))));
    o_5 = (col_6 + (((vec3(0.42, 0.62, 1.0) * halo) * _e9) * (1.0 - (0.5 * li_3.day))));
    if ((r_25 < 1.05)) {
        float e_14 = ((0.25 * px_a_3) / _e8);
        vec2 _e79 = nl_moon_sq((v_10 + vec2(e_14, (0.4 * e_14))));
        vec2 _e84 = nl_moon_sq((v_10 + vec2((-0.4 * e_14), e_14)));
        vec2 _e90 = nl_moon_sq((v_10 + vec2(-(e_14), (-0.4 * e_14))));
        vec2 _e96 = nl_moon_sq((v_10 + vec2((0.4 * e_14), -(e_14))));
        bool loop_init_24 = true;
        while(true) {
            if (!loop_init_24) {
                int _e132 = i_32;
                i_32 = (_e132 + 1);
            }
            loop_init_24 = false;
            int _e108 = i_32;
            if ((_e108 < 4)) {
            } else {
                break;
            }
            {
                int _e111 = i_32;
                int _e115 = i_32;
                int _e119 = i_32;
                vec2 c_39 = ((_e119 > 1) ? ((_e115 == 3) ? _e96 : _e90) : ((_e111 == 1) ? _e84 : _e79));
                vec2 _e123 = had;
                if (any(notEqual(c_39, _e123))) {
                    vec4 _e126 = nl_moon_at(c_39);
                    last = _e126;
                    had = c_39;
                }
                vec4 _e127 = mc;
                vec4 _e128 = last;
                mc = (_e127 + (0.25 * _e128));
            }
        }
        vec3 _e135 = o_5;
        float _e137 = mc.w;
        vec4 _e142 = mc;
        float _e147 = mc.w;
        o_5 = ((_e135 * (1.0 - (_e137 * _e9))) + ((_e142.xyz + ((col_6 * 0.12) * _e147)) * _e9));
    }
    vec3 _e152 = o_5;
    return _e152;
}

NlBeamOut nl_beams(vec3 rd_15, vec3 rel_2, bool sky_3, float scene_len_5, vec3 C_11, float time_12, uint seed_21, float px_a_4, float up_a, float up_t) {
    NlBeamOut o_6 = NlBeamOut(vec4(0.0), vec3(0.0), vec3(0.0));
    uint i_33 = 0u;
    bool local_152 = false;
    bool local_153 = false;
    uint s_8 = 0u;
    bool local_154 = false;
    bool local_155 = false;
    float core_1 = 0.0;
    float sheath = 0.0;
    float strand = 0.0;
    int e_1 = 0;
    bool local_156 = false;
    uint e_2 = 0u;
    o_6.core = vec4(0.0);
    o_6.glow = vec3(0.0);
    o_6.light = vec3(0.0);
    bool loop_init_25 = true;
    while(true) {
        if (!loop_init_25) {
            uint _e814 = i_33;
            i_33 = (_e814 + 1u);
        }
        loop_init_25 = false;
        uint _e22 = i_33;
        if ((_e22 < 9u)) {
        } else {
            break;
        }
        {
            uint _e27 = i_33;
            uint b_33 = (NL_BEAM + (NL_BEAM_W * _e27));
            float _e32 = pl_w((b_33 + 3u));
            float _e35 = pl_w((b_33 + 11u));
            if ((_e32 <= 0.0)) {
                local_152 = (_e35 <= 0.0);
            } else {
                local_152 = false;
            }
            bool _e43 = local_152;
            if (_e43) {
                continue;
            }
            vec3 _e44 = pl_v3_(b_33);
            vec3 A_2 = (C_11 + _e44);
            vec3 _e48 = pl_v3_((b_33 + 8u));
            vec3 cm = (_e48 / vec3(max(max(_e48.x, max(_e48.y, _e48.z)), 0.001)));
            vec3 hot_5 = mix(cm, vec3(1.0), 0.6);
            float ta_4 = dot(rd_15, A_2);
            float ra = length((A_2 - (rd_15 * ta_4)));
            if ((ta_4 > 0.0)) {
                local_153 = (ra < 16.0);
            } else {
                local_153 = false;
            }
            bool _e73 = local_153;
            if (_e73) {
                float va = (1.0 - smoothstep(-1.0, 3.0, (ta_4 - scene_len_5)));
                float sva = mix(1.0, up_a, smoothstep(-4.0, 10.0, (ta_4 - up_t)));
                float rw = max((0.55 + (0.5 * _e32)), ((ta_4 * px_a_4) * 1.3));
                float lit_2 = (((((0.7 * _e35) * _e35) + (1.4 * _e32)) * va) * sva);
                vec3 _e104 = o_6.glow;
                o_6.glow = (_e104 + ((((hot_5 * 2.6) * exp(-(pow((ra / rw), 2.0)))) + (((cm * 0.5) / vec3((1.0 + pow((ra / (2.2 * rw)), 2.0)))) * exp((-(ra) / 6.0)))) * lit_2));
                if ((_e35 > 0.02)) {
                    s_8 = 0u;
                    bool loop_init_26 = true;
                    while(true) {
                        if (!loop_init_26) {
                            uint _e241 = s_8;
                            s_8 = (_e241 + 1u);
                        }
                        loop_init_26 = false;
                        uint _e136 = s_8;
                        if ((_e136 < 9u)) {
                        } else {
                            break;
                        }
                        {
                            uint _e139 = i_33;
                            uint _e142 = s_8;
                            float _e145 = mh(((_e139 * 16u) + _e142), seed_21, 1553u);
                            float run = ((time_12 * (1.5 + _e145)) + (_e145 * 9.0));
                            float f_21 = fract(run);
                            uint _e157 = s_8;
                            uint e_15 = ((uint(floor(run)) * 9u) + _e157);
                            uint _e160 = i_33;
                            float _e162 = mh(e_15, seed_21, (1554u + _e160));
                            float y_7 = ((2.0 * _e162) - 1.0);
                            uint _e169 = i_33;
                            float _e171 = mh(e_15, seed_21, (1586u + _e169));
                            float an = ((TAU * _e171) + (1.6 * f_21));
                            vec3 dir_3 = vec3((cos(an) * sqrt((1.0 - (y_7 * y_7)))), y_7, (sin(an) * sqrt((1.0 - (y_7 * y_7)))));
                            float r1_ = ((9.0 * (1.0 - f_21)) * (1.0 - f_21));
                            vec3 _e208 = ray_seg(rd_15, (A_2 + (dir_3 * r1_)), (A_2 + (dir_3 * ((r1_ + 0.5) + ((2.6 * f_21) * (1.0 - f_21))))));
                            float w_15 = max(0.05, ((_e208.y * px_a_4) * 0.8));
                            vec3 _e217 = o_6.glow;
                            o_6.glow = (_e217 + (((((((mix(cm, vec3(1.0), 0.45) * exp(-(pow((_e208.x / w_15), 2.0)))) * (0.05 / w_15)) * 9.0) * f_21) * (1.0 - f_21)) * _e35) * va));
                        }
                    }
                }
            }
            if ((_e32 <= 0.0)) {
                continue;
            }
            vec3 _e248 = pl_v3_((b_33 + 4u));
            vec3 B_2 = (C_11 + _e248);
            float _e252 = pl_w((b_33 + 7u));
            vec3 AB_1 = (B_2 - A_2);
            float len_4 = max(length(AB_1), 1.0);
            vec3 d_23 = (AB_1 / vec3(len_4));
            vec3 _e259 = ray_seg(rd_15, A_2, B_2);
            float vis_5 = (1.0 - smoothstep(-1.0, 5.0, (_e259.y - scene_len_5)));
            float sv_1 = mix(1.0, up_a, smoothstep(-6.0, 14.0, (_e259.y - up_t)));
            float s_24 = (_e259.z * len_4);
            float w0_1 = (((_e252 * 0.36) * (0.32 + (0.68 * smoothstep(0.0, 34.0, s_24)))) * (0.6 + (0.4 * _e32)));
            float w_16 = max(w0_1, ((_e259.y * px_a_4) * 1.1));
            if ((_e259.x < (w_16 * 22.0))) {
                local_154 = (vis_5 > 0.0);
            } else {
                local_154 = false;
            }
            bool _e305 = local_154;
            if (_e305) {
                vec3 sq = normalize((cross(rd_15, d_23) + vec3(0.0, 1e-5, 0.0)));
                float lat = dot(((rd_15 * _e259.y) - (A_2 + (AB_1 * _e259.z))), sq);
                if (!((_e259.z <= 0.0))) {
                    local_155 = (_e259.z >= 1.0);
                } else {
                    local_155 = true;
                }
                bool _e335 = local_155;
                float x_14 = ((_e335 ? (_e259.x * sign((lat + 1e-6))) : lat) / w_16);
                float k_25 = (((((w0_1 / w_16) * vis_5) * sv_1) * _e32) * smoothstep(1.0, 22.0, _e259.y));
                core_1 = 0.0;
                sheath = 0.0;
                strand = 0.0;
                if ((abs(x_14) < 4.0)) {
                    uint _e358 = i_33;
                    float _e370 = gnoise2_(vec2(((x_14 * 0.8) + (float(_e358) * 7.3)), ((s_24 / (_e252 * 5.0)) - (time_12 * 21.0))));
                    uint _e373 = i_33;
                    float _e385 = gnoise2_(vec2(((x_14 * 2.4) + (float(_e373) * 3.1)), ((s_24 / (_e252 * 1.9)) - (time_12 * 47.0))));
                    float xw = (x_14 + ((_e370 - 0.5) * 0.55));
                    core_1 = (exp(-(pow((xw / 0.36), 2.0))) * (0.72 + (0.6 * _e385)));
                    sheath = (exp(((-(xw) * xw) * 0.55)) * (0.25 + ((1.5 * _e370) * (0.4 + _e385))));
                    e_1 = 0;
                    bool loop_init_27 = true;
                    while(true) {
                        if (!loop_init_27) {
                            int _e462 = e_1;
                            e_1 = (_e462 + 1);
                        }
                        loop_init_27 = false;
                        int _e417 = e_1;
                        if ((_e417 < 3)) {
                        } else {
                            break;
                        }
                        {
                            int _e426 = e_1;
                            float ph_5 = ((((s_24 / (_e252 * 2.4)) - (time_12 * 26.0)) + (2.0944 * float(_e426))) + (2.4 * (_e370 - 0.5)));
                            float off_3 = ((1.15 + (0.55 * _e370)) * sin(ph_5));
                            float _e442 = strand;
                            strand = (_e442 + ((exp(-(pow(((x_14 - off_3) / 0.24), 2.0))) * (0.5 + (0.5 * cos(ph_5)))) * (0.4 + (1.2 * _e385))));
                        }
                    }
                }
                float air = ((0.34 / (1.0 + pow((x_14 / 2.6), 2.0))) + ((0.05 / (1.0 + pow((x_14 / 9.0), 2.0))) * (1.0 - smoothstep(12.0, 22.0, abs(x_14)))));
                float _e489 = core_1;
                float cc = clamp(((_e489 * k_25) * 1.15), 0.0, 1.0);
                vec4 _e496 = o_6.core;
                float _e511 = o_6.core.w;
                float _e514 = o_6.core.w;
                o_6.core = vec4(((_e496.xyz * (1.0 - cc)) + ((mix(hot_5, vec3(1.0), 0.5) * 1.35) * cc)), (_e511 + ((1.0 - _e514) * cc)));
                vec3 _e522 = o_6.glow;
                float _e523 = sheath;
                float _e526 = strand;
                o_6.glow = (_e522 + (((cm * ((1.15 * _e523) + (1.0 * _e526))) + ((_e48 * 1.5) * air)) * k_25));
            }
            float rb_1 = length((B_2 - (rd_15 * max(dot(rd_15, B_2), 0.0))));
            float tb_2 = dot(rd_15, B_2);
            if (!(sky_3)) {
                float dl_1 = length((rel_2 - B_2));
                vec3 _e549 = o_6.light;
                o_6.light = (_e549 + ((cm * _e32) * ((4.5 / (1.0 + pow((dl_1 / (1.5 * _e252)), 2.0))) + (0.55 / (1.0 + pow((dl_1 / 30.0), 2.0))))));
                if ((dl_1 < (4.0 * _e252))) {
                    vec3 v_11 = (rel_2 - B_2);
                    float an_1 = atan(v_11.z, v_11.x);
                    uint _e580 = i_33;
                    float _e591 = gnoise2_(vec2(((an_1 * 2.6) + (float(_e580) * 5.0)), ((dl_1 / 2.6) - (time_12 * 13.0))));
                    float m_8 = exp(-(pow((dl_1 / (_e252 * (0.7 + (1.1 * _e591)))), 2.0)));
                    vec3 _e604 = o_6.glow;
                    o_6.glow = (_e604 + ((((mix(cm, vec3(1.0, 0.95, 0.85), ((m_8 * m_8) * 0.8)) * m_8) * 2.1) * _e32) * sv_1));
                }
            }
            if ((tb_2 > 0.0)) {
                local_156 = (rb_1 < 40.0);
            } else {
                local_156 = false;
            }
            bool _e626 = local_156;
            if (_e626) {
                float vb_1 = (1.0 - smoothstep(0.0, 8.0, ((tb_2 - scene_len_5) - _e252)));
                float sb = mix(1.0, up_a, (0.6 * smoothstep(-6.0, 14.0, (tb_2 - up_t))));
                vec3 _e644 = o_6.glow;
                o_6.glow = (_e644 + ((((cm * ((0.7 * exp(-(pow((rb_1 / (1.3 * _e252)), 2.0)))) + (0.26 * exp((-(rb_1) / (2.4 * _e252)))))) * _e32) * vb_1) * sb));
                vec3 back = normalize((vec3((A_2.x - B_2.x), 0.0, (A_2.z - B_2.z)) + vec3(0.001, 0.0, 0.0)));
                e_2 = 0u;
                bool loop_init_28 = true;
                while(true) {
                    if (!loop_init_28) {
                        uint _e811 = e_2;
                        e_2 = (_e811 + 1u);
                    }
                    loop_init_28 = false;
                    uint _e683 = e_2;
                    if ((_e683 < 12u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e686 = i_33;
                        uint _e689 = e_2;
                        float _e692 = mh(((_e686 * 16u) + _e689), seed_21, 1617u);
                        float run_1 = ((time_12 * (1.7 + (0.9 * _e692))) + (_e692 * 17.0));
                        float f_22 = fract(run_1);
                        uint _e706 = e_2;
                        uint id_1 = ((uint(floor(run_1)) * 12u) + _e706);
                        uint _e710 = i_33;
                        float _e712 = mh(id_1, seed_21, (1618u + _e710));
                        float an_2 = (TAU * _e712);
                        uint _e715 = i_33;
                        float _e717 = mh(id_1, seed_21, (1634u + _e715));
                        float sp_1 = (9.0 + (26.0 * _e717));
                        uint _e731 = i_33;
                        float _e733 = mh(id_1, seed_21, (1650u + _e731));
                        vec3 v_12 = (((vec3(cos(an_2), 0.0, sin(an_2)) + (0.7 * back)) * sp_1) + vec3(0.0, (13.0 + (25.0 * _e733)), 0.0));
                        float T_1 = (f_22 / (1.7 + (0.9 * _e692)));
                        float T2_ = max((T_1 - 0.035), 0.0);
                        vec3 p1_2 = ((B_2 + (v_12 * T_1)) - vec3(0.0, ((38.0 * T_1) * T_1), 0.0));
                        vec3 p2_1 = ((B_2 + (v_12 * T2_)) - vec3(0.0, ((38.0 * T2_) * T2_), 0.0));
                        vec3 _e769 = ray_seg(rd_15, p1_2, p2_1);
                        if ((_e769.y < (scene_len_5 + 1.0))) {
                            float wd = max(0.13, ((_e769.y * px_a_4) * 0.75));
                            vec3 _e782 = o_6.glow;
                            o_6.glow = (_e782 + ((((((mix(vec3(1.0, 0.9, 0.7), cm, clamp((f_22 * 1.7), 0.0, 1.0)) * exp(-(pow((_e769.x / wd), 2.0)))) * (0.13 / wd)) * 5.0) * (1.0 - f_22)) * (1.0 - f_22)) * _e32));
                        }
                    }
                }
            }
        }
    }
    float _e819 = o_6.glow.x;
    float _e822 = o_6.glow.y;
    float _e825 = o_6.glow.z;
    float gm = max(_e819, max(_e822, _e825));
    vec3 _e830 = o_6.glow;
    o_6.glow = (_e830 / vec3((1.0 + (0.42 * gm))));
    float _e839 = o_6.light.x;
    float _e842 = o_6.light.y;
    float _e845 = o_6.light.z;
    float lm = max(_e839, max(_e842, _e845));
    vec3 _e850 = o_6.light;
    o_6.light = (_e850 / vec3((1.0 + (0.16 * lm))));
    NlBeamOut _e857 = o_6;
    return _e857;
}

vec3 nl_scars(vec3 q_11, float time_13) {
    bool local_157 = false;
    bool local_158 = false;
    vec3 hot_1 = vec3(0.0);
    vec3 cool = vec3(0.0);
    int i_34 = 0;
    bool local_159 = false;
    if (!((time_13 < 6.9))) {
        local_157 = (time_13 > 26.0);
    } else {
        local_157 = true;
    }
    bool _e10 = local_157;
    if (!(_e10)) {
        local_158 = (length(q_11.xz) > 226.0);
    } else {
        local_158 = true;
    }
    bool _e19 = local_158;
    if (_e19) {
        return vec3(0.0);
    }
    float _e31 = gnoise2_((q_11.xz * 0.23));
    bool loop_init_29 = true;
    while(true) {
        if (!loop_init_29) {
            int _e170 = i_34;
            i_34 = (_e170 + 1);
        }
        loop_init_29 = false;
        int _e34 = i_34;
        if ((_e34 < NL_CUTS)) {
        } else {
            break;
        }
        {
            int _e39 = i_34;
            uint b_34 = (NL_CUT + (NL_CUT_W * uint(_e39)));
            float _e45 = pl_w((b_34 + 4u));
            if ((_e45 > time_13)) {
                break;
            }
            float _e49 = pl_w((b_34 + 5u));
            if (((time_13 - _e49) > 9.0)) {
                continue;
            }
            float _e53 = pl_w(b_34);
            float _e56 = pl_w((b_34 + 1u));
            vec2 A_3 = vec2(_e53, _e56);
            float _e60 = pl_w((b_34 + 2u));
            float _e63 = pl_w((b_34 + 3u));
            vec2 AB_2 = (vec2(_e60, _e63) - A_3);
            float u_35 = clamp((dot((q_11.xz - A_3), AB_2) / dot(AB_2, AB_2)), 0.0, 1.0);
            vec2 off_4 = ((q_11.xz - A_3) - (AB_2 * u_35));
            float _e78 = pl_w((b_34 + 6u));
            float w_17 = (_e78 * (0.75 + (0.5 * _e31)));
            float d2_ = (dot(off_4, off_4) / (w_17 * w_17));
            if ((d2_ > 6.0)) {
                continue;
            }
            float _e89 = nl_cut_t(b_34, u_35);
            float age_5 = (time_13 - _e89);
            if (!((age_5 < 0.0))) {
                local_159 = (age_5 > 9.0);
            } else {
                local_159 = true;
            }
            bool _e99 = local_159;
            if (_e99) {
                continue;
            }
            uint _e102 = nl_word((b_34 + 7u));
            vec3 _e103 = nl_rgb(_e102);
            vec3 cm_1 = (_e103 / vec3(max(max(_e103.x, max(_e103.y, _e103.z)), 0.001)));
            float k_26 = exp((-1.4 * d2_));
            vec3 _e116 = hot_1;
            hot_1 = (_e116 + (((mix(cm_1, vec3(1.0, 0.9, 0.75), (0.7 * exp((-(age_5) / 0.22)))) * k_26) * 1.8) * exp((-(age_5) / 0.42))));
            vec3 _e137 = cool;
            cool = (_e137 + (((mix(cm_1, vec3(1.0, 0.16, 0.03), (0.35 * smoothstep(0.5, 4.0, age_5))) * k_26) * ((0.95 * exp((-(age_5) / 1.7))) + (0.16 * exp((-(age_5) / 3.6))))) * (1.0 - smoothstep(6.0, 9.0, age_5))));
        }
    }
    float _e174 = cool.x;
    float _e176 = cool.y;
    float _e179 = cool.z;
    if ((((_e174 + _e176) + _e179) < 0.004)) {
        vec3 _e183 = hot_1;
        return _e183;
    }
    float _e186 = nl_noise3_((q_11 * 0.42));
    float _e192 = nl_noise3_(((q_11 * 1.1) + vec3(5.0)));
    float crack = (exp(-(pow(((_e186 - 0.5) * 11.0), 2.0))) + (0.6 * exp(-(pow(((_e192 - 0.5) * 9.0), 2.0)))));
    vec3 _e212 = hot_1;
    vec3 _e213 = cool;
    return (_e212 + ((_e213 * (0.22 + (1.3 * crack))) * (1.0 - smoothstep(24.8, 26.0, time_13))));
}

NlBit nl_bit(int i_35, float a_23, vec3 C_12) {
    NlBit o_7 = NlBit(vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0);
    float k_16 = 0.08;
    bool local_160 = false;
    bool local_161 = false;
    uint b_35 = (NL_DB + (NL_DW * uint(i_35)));
    float _e11 = pl_w((b_35 + 5u));
    float tau_2 = (a_23 - _e11);
    float _e16 = pl_w((b_35 + 6u));
    o_7.kind = floor((_e16 * 0.25));
    float _e23 = pl_w((b_35 + 6u));
    float _e25 = o_7.kind;
    o_7.s = (_e23 - (4.0 * _e25));
    o_7.live = 0.0;
    if ((tau_2 <= 0.0)) {
        NlBit _e33 = o_7;
        return _e33;
    }
    float _e34 = pl_w(b_35);
    float _e37 = pl_w((b_35 + 1u));
    vec3 dir_4 = vec3(_e34, 0.0, _e37);
    float _e42 = pl_w((b_35 + 3u));
    float _e45 = pl_w((b_35 + 4u));
    float _e49 = o_7.kind;
    if ((_e49 > 2.5)) {
        k_16 = 0.4;
        float _e55 = o_7.s;
        o_7.live = (1.0 - smoothstep(1.4, 3.6, (tau_2 * (0.7 + (0.6 * _e55)))));
    } else {
        o_7.live = 1.0;
        float _e69 = o_7.kind;
        if ((_e69 > 0.5)) {
            k_16 = 1.05;
        }
    }
    float _e73 = k_16;
    float ek = exp((-(_e73) * tau_2));
    float _e79 = k_16;
    float e_16 = ((1.0 - ek) / _e79);
    float _e82 = o_7.kind;
    if ((_e82 > 0.5)) {
        float _e88 = o_7.kind;
        local_160 = (_e88 < 2.5);
    } else {
        local_160 = false;
    }
    bool _e92 = local_160;
    float g_12 = (_e92 ? 6.5 : 14.0);
    float _e99 = pl_w((b_35 + 2u));
    float _e109 = k_16;
    o_7.p = ((C_12 + (dir_4 * (_e99 + (_e42 * e_16)))) + vec3(0.0, ((6.0 + (_e45 * e_16)) - ((g_12 * (tau_2 - e_16)) / _e109)), 0.0));
    float _e119 = k_16;
    float _e123 = k_16;
    o_7.v = ((dir_4 * (_e42 * ek)) + vec3(0.0, (((_e45 + (g_12 / _e119)) * ek) - (g_12 / _e123)), 0.0));
    float _e131 = o_7.kind;
    if ((_e131 > 0.5)) {
        float _e137 = o_7.kind;
        local_161 = (_e137 < 2.5);
    } else {
        local_161 = false;
    }
    bool _e141 = local_161;
    if (_e141) {
        float f_23 = (1.0 - ek);
        float w_18 = (2.1 + (float((i_35 % 7)) * 0.23));
        vec3 _e153 = o_7.p;
        vec3 _e154 = pl_wind();
        o_7.p = ((_e153 + (((_e154 * tau_2) * f_23) * 2.0)) + ((vec3(sin(((w_18 * tau_2) + float(i_35))), (0.35 * sin((((2.0 * w_18) * tau_2) + (2.0 * float(i_35))))), cos((((0.83 * w_18) * tau_2) + (1.7 * float(i_35))))) * 2.6) * f_23));
    }
    NlBit _e187 = o_7;
    return _e187;
}

float nl_bit_up(NlBit ch, vec3 C_13, vec3 me_3, float dme_3) {
    float gref_1 = 0.0;
    float r_26 = length((ch.p - C_13).xz);
    float _e9 = pl_gref(r_26, me_3, C_13, dme_3);
    gref_1 = (C_13.y + _e9);
    float _e14 = gref_1;
    float _e17 = pl_w(515u);
    if ((ch.p.y < (max(_e14, (C_13.y + _e17)) + 3.0))) {
        float _e27 = gref_1;
        vec2 _e30 = pl_land((ch.p - C_13).xz, (_e27 - C_13.y));
        gref_1 = (C_13.y + _e30.x);
    }
    float _e33 = gref_1;
    float _e36 = gref_1;
    return smoothstep((_e33 - 0.6), (_e36 + 0.6), ch.p.y);
}

float nl_bit_reach(NlBit ch_1, float dist, float fpx) {
    bool local_162 = false;
    if (!((ch_1.kind > 2.5))) {
        local_162 = (ch_1.kind < 0.5);
    } else {
        local_162 = true;
    }
    bool _e31 = local_162;
    return (((max(((ch_1.s * fpx) / dist), 0.6) * 1.9) + (_e31 ? (((length(ch_1.v) * ((ch_1.kind < 0.5) ? 0.34 : 0.05)) * fpx) / dist) : 0.0)) + 2.0);
}

vec2 nl_bits_at(vec2 pxy, float a_24, vec3 C_14, vec3 rd_16, float px_a_5, float fpx_1) {
    vec2 o_8 = vec2(0.0);
    int c_20 = 0;
    bool local_163 = false;
    int i_36 = 0;
    bool local_164 = false;
    float more_1 = (9.0 / fpx_1);
    bool loop_init_30 = true;
    while(true) {
        if (!loop_init_30) {
            int _e110 = c_20;
            c_20 = (_e110 + 1);
        }
        loop_init_30 = false;
        int _e13 = c_20;
        if ((_e13 < NL_CLUMPS)) {
        } else {
            break;
        }
        {
            int _e16 = c_20;
            if (((_e16 % 4) == 0)) {
                int _e24 = c_20;
                bool _e27 = nl_by((NL_NEAR_FOUR + uint(_e24)), C_14, rd_16, more_1);
                local_163 = !(_e27);
            } else {
                local_163 = false;
            }
            bool _e30 = local_163;
            if (_e30) {
                int _e31 = c_20;
                c_20 = (_e31 + 3);
                continue;
            }
            int _e36 = c_20;
            bool _e40 = nl_by((NL_NEAR_CLUMP + (4u * uint(_e36))), C_14, rd_16, more_1);
            if (!(_e40)) {
                continue;
            }
            int _e42 = c_20;
            i_36 = (_e42 * NL_CLUMP);
            bool loop_init_31 = true;
            while(true) {
                if (!loop_init_31) {
                    int _e107 = i_36;
                    i_36 = (_e107 + 1);
                }
                loop_init_31 = false;
                int _e46 = i_36;
                int _e47 = c_20;
                if ((_e46 < ((_e47 + 1) * NL_CLUMP))) {
                } else {
                    break;
                }
                {
                    int _e55 = i_36;
                    bool _e59 = nl_by((NL_NEAR_BIT + (4u * uint(_e55))), C_14, rd_16, more_1);
                    if (!(_e59)) {
                        continue;
                    }
                    int _e61 = i_36;
                    NlBit _e62 = nl_bit(_e61, a_24, C_14);
                    if ((_e62.live <= 0.0)) {
                        continue;
                    }
                    vec3 _e67 = project_rel(_e62.p);
                    if (!((_e67.z < 0.0))) {
                        vec4 _e77 = _group_0_binding_4_fs.resolution;
                        float _e84 = nl_bit_reach(_e62, length(_e62.p), fpx_1);
                        local_164 = (length((pxy - (_e67.xy * _e77.xy))) > (_e84 + 3.0));
                    } else {
                        local_164 = true;
                    }
                    bool _e89 = local_164;
                    if (_e89) {
                        continue;
                    }
                    float _e92 = o_8.x;
                    int _e93 = i_36;
                    float _e98 = o_8.x;
                    o_8.x = ((_e98 == 0.0) ? float((_e93 + 1)) : _e92);
                    int _e103 = i_36;
                    o_8.y = float((_e103 + 1));
                }
            }
        }
    }
    vec2 _e113 = o_8;
    return _e113;
}

vec3 nl_twinkle(vec2 uv_7, vec3 rd_17, vec3 P_2, float on, float size, float px_a_6, float scene_len_6, float sm_a, float sm_t) {
    float vis = 0.0;
    if ((dot(rd_17, P_2) <= 0.0)) {
        return vec3(0.0);
    }
    float ds_1 = length(P_2);
    vis = mix(1.0, sm_a, smoothstep(5.0, 40.0, (ds_1 - sm_t)));
    if ((scene_len_6 < 100000000.0)) {
        float _e24 = vis;
        vis = (_e24 * (1.0 - smoothstep(4.0, 14.0, (ds_1 - scene_len_6))));
    }
    vec3 _e32 = project_rel(P_2);
    float _e38 = _group_0_binding_4_fs.resolution.x;
    float _e42 = _group_0_binding_4_fs.resolution.y;
    vec2 dq = ((uv_7 - _e32.xy) * vec2((_e38 / _e42), 1.0));
    float sa = (max((size / ds_1), (px_a_6 * 3.0)) * 0.72);
    float r_27 = (length(dq) / sa);
    float rays = ((exp((-(abs(dq.x)) / (0.07 * sa))) * exp((-(abs(dq.y)) / (1.7 * sa)))) + (exp((-(abs(dq.y)) / (0.07 * sa))) * exp((-(abs(dq.x)) / (1.3 * sa)))));
    float _e126 = vis;
    return ((((vec3(1.3, 1.196, 0.936) * exp(((-(r_27) * r_27) * 1.5))) + (vec3(1.0, 0.68, 0.28) * (((0.5 * exp(((-(r_27) * r_27) * 0.4))) + ((0.16 / (1.0 + ((r_27 * r_27) * 0.35))) * exp((-(r_27) / 9.0)))) + (0.45 * rays)))) * on) * _e126);
}

vec2 nl_snow(vec3 rd_18, vec3 C_15, float time_14, float scene_len_7, float px_a_7) {
    vec2 sum = vec2(0.0);
    int lay = 0;
    vec3 cell_1 = vec3(0.0);
    vec3 tn = vec3(0.0);
    int i_37 = 0;
    bool local_165 = false;
    bool local_166 = false;
    float _e7 = step5_(28.6, 31.4, time_14);
    float _e10 = step5_(47.0, 51.4, time_14);
    float on_7 = (_e7 * (1.0 - _e10));
    if ((on_7 <= 0.0)) {
        return vec2(0.0);
    }
    bool loop_init_32 = true;
    while(true) {
        if (!loop_init_32) {
            int _e273 = lay;
            lay = (_e273 + 1);
        }
        loop_init_32 = false;
        int _e23 = lay;
        if ((_e23 < 2)) {
        } else {
            break;
        }
        {
            int _e26 = lay;
            float cs_1 = ((_e26 == 1) ? 8.5 : 3.6);
            float _e33 = pl_w(3u);
            int _e38 = lay;
            float _e45 = pl_w(4u);
            vec3 fall = (vec3(((_e33 * 0.4) + 0.5), ((_e38 == 1) ? -3.0 : -2.1), ((_e45 * 0.4) + 0.35)) * time_14);
            vec3 eye = ((-(C_15) - fall) / vec3(cs_1));
            cell_1 = floor(eye);
            vec3 inv_2 = (vec3(1.0) / mix(rd_18, vec3(1e-5), lessThan(abs(rd_18), vec3(1e-5))));
            vec3 stp = sign(inv_2);
            vec3 _e69 = cell_1;
            tn = ((((_e69 + vec3(0.5)) + (0.5 * stp)) - eye) * inv_2);
            vec3 td_1 = abs(inv_2);
            int _e80 = lay;
            int n_17 = ((_e80 == 1) ? 13 : 16);
            i_37 = 0;
            bool loop_init_33 = true;
            while(true) {
                if (!loop_init_33) {
                    int _e270 = i_37;
                    i_37 = (_e270 + 1);
                }
                loop_init_33 = false;
                int _e88 = i_37;
                if ((_e88 < n_17)) {
                } else {
                    break;
                }
                {
                    vec3 _e90 = cell_1;
                    uvec3 u_36 = uvec3(ivec3(_e90));
                    int _e98 = lay;
                    uint _e101 = pcg(((u_36.z + 145u) + uint(_e98)));
                    uint _e103 = pcg((u_36.y ^ _e101));
                    uint _e105 = pcg((u_36.x ^ _e103));
                    if (((_e105 & 3u) != 0u)) {
                        vec3 r_28 = (vec3(float(((_e105 >> 2u) & 1023u)), float(((_e105 >> 12u) & 1023u)), float(((_e105 >> 22u) & 1023u))) / vec3(1023.0));
                        vec3 sw_2 = (0.16 * vec3(sin(((time_14 * (0.9 + r_28.y)) + (r_28.x * 40.0))), 0.0, cos(((time_14 * (0.8 + r_28.x)) + (r_28.z * 40.0)))));
                        vec3 _e151 = cell_1;
                        vec3 q_30 = (((((_e151 + vec3(0.2)) + (0.6 * r_28)) + sw_2) - eye) * cs_1);
                        float t_13 = dot(q_30, rd_18);
                        if ((t_13 > 1.5)) {
                            local_165 = (t_13 < scene_len_7);
                        } else {
                            local_165 = false;
                        }
                        bool _e168 = local_165;
                        if (_e168) {
                            float off_5 = length((q_30 - (rd_18 * t_13)));
                            float w0_2 = (0.028 + (0.035 * r_28.y));
                            float w_19 = max(w0_2, ((t_13 * px_a_7) * 0.7));
                            float f_24 = ((exp(-(pow((off_5 / w_19), 2.0))) * min(1.0, ((2.2 * (w0_2 / w_19)) * (w0_2 / w_19)))) * smoothstep(1.5, 4.0, t_13));
                            float away = (1.0 - smoothstep(0.6, 1.0, (t_13 / ((float(n_17) * cs_1) * 0.6))));
                            if ((r_28.x < 0.1)) {
                                float _e213 = sum.y;
                                sum.y = (_e213 + (f_24 * away));
                            } else {
                                float _e218 = sum.x;
                                sum.x = (_e218 + (f_24 * away));
                            }
                        }
                    }
                    float _e222 = tn.x;
                    float _e224 = tn.y;
                    if ((_e222 < _e224)) {
                        float _e229 = tn.x;
                        float _e231 = tn.z;
                        local_166 = (_e229 < _e231);
                    } else {
                        local_166 = false;
                    }
                    bool _e234 = local_166;
                    if (_e234) {
                        float _e237 = cell_1.x;
                        cell_1.x = (_e237 + stp.x);
                        float _e242 = tn.x;
                        tn.x = (_e242 + td_1.x);
                    } else {
                        float _e246 = tn.y;
                        float _e248 = tn.z;
                        if ((_e246 < _e248)) {
                            float _e252 = cell_1.y;
                            cell_1.y = (_e252 + stp.y);
                            float _e257 = tn.y;
                            tn.y = (_e257 + td_1.y);
                        } else {
                            float _e262 = cell_1.z;
                            cell_1.z = (_e262 + stp.z);
                            float _e267 = tn.z;
                            tn.z = (_e267 + td_1.z);
                        }
                    }
                }
            }
        }
    }
    vec2 _e276 = sum;
    return (min(_e276, vec2(1.0)) * on_7);
}

vec3 nl_frost(vec2 uv_8) {
    float _e4 = _group_0_binding_4_fs.resolution.y;
    float cell_3 = (_e4 / 144.0);
    float _e10 = _group_0_binding_4_fs.resolution.x;
    float wide_1 = (_e10 / cell_3);
    int y_8 = min(max(int(floor((uv_8.y * 144.0))), 0), 143);
    bool right = (uv_8.x >= 0.5);
    int x0_5 = min(max(int(floor(((right ? (1.0 - uv_8.x) : uv_8.x) * wide_1))), 0), 10000);
    if ((x0_5 >= 128)) {
        return vec3(float(x0_5), float(y_8), 0.0);
    }
    int x_15 = (right ? (255 - x0_5) : x0_5);
    uint i_63 = uint(((y_8 * NL_FROST_W) + x_15));
    uint _e51 = md_at((NL_FROST + (i_63 >> 2u)));
    uint b_36 = ((_e51 >> (8u * (i_63 & 3u))) & 255u);
    return vec3(float(x_15), float(y_8), float(b_36));
}

vec3 nl_flare(vec2 uv_9, vec3 Pb, float a_25) {
    vec3 _e3 = project_rel(Pb);
    if ((_e3.z < 0.0)) {
        return vec3(0.0);
    }
    float _e14 = _group_0_binding_4_fs.resolution.x;
    float _e18 = _group_0_binding_4_fs.resolution.y;
    vec2 q_31 = ((uv_9 - _e3.xy) * vec2((_e14 / _e18), 1.0));
    float r_29 = length(q_31);
    float open = (1.0 - exp((-(a_25) / 0.055)));
    float on_8 = (exp((-(max((a_25 - 0.1), 0.0)) / 0.3)) * (1.0 - smoothstep(1.3, 1.9, a_25)));
    vec2 L_3 = ((vec2(0.62, 0.95) * open) * (0.35 + (0.65 * on_8)));
    float w_20 = (0.003 + (0.01 * on_8));
    float ray = ((exp((-(abs(q_31.y)) / ((w_20 * exp((-(abs(q_31.x)) / (0.5 * L_3.x)))) + 0.0005))) * exp((-(pow((abs(q_31.x) / L_3.x), 2.0)) * 1.6))) + (exp((-(abs(q_31.x)) / ((w_20 * exp((-(abs(q_31.y)) / (0.5 * L_3.y)))) + 0.0005))) * exp((-(pow((abs(q_31.y) / L_3.y), 2.0)) * 1.6))));
    vec2 d_24 = (vec2((q_31.x + q_31.y), (q_31.x - q_31.y)) * 0.7071);
    float S_1 = ((0.26 * open) * (0.35 + (0.65 * on_8)));
    float short_ = ((exp((-(abs(d_24.y)) / (((0.6 * w_20) * exp((-(abs(d_24.x)) / (0.5 * S_1)))) + 0.0004))) * exp((-(pow((abs(d_24.x) / S_1), 2.0)) * 2.0))) + (exp((-(abs(d_24.x)) / (((0.6 * w_20) * exp((-(abs(d_24.y)) / (0.5 * S_1)))) + 0.0004))) * exp((-(pow((abs(d_24.y) / S_1), 2.0)) * 2.0))));
    float core_5 = exp(-(pow((r_29 / (0.05 + (0.05 * on_8))), 2.0)));
    float glow_2 = ((0.1 / (0.05 + r_29)) * exp((-(r_29) / 0.5)));
    return (((vec3(1.0, 0.95, 0.82) * (((2.6 * core_5) + (1.9 * ray)) + (0.9 * short_))) + (vec3(1.0, 0.7, 0.34) * ((0.9 * ray) + glow_2))) * on_8);
}

float nl_ray(float x_10, float y_3, float L_2, float w_4) {
    float u_37 = clamp((1.0 - (abs(x_10) / max(L_2, 1e-5))), 0.0, 1.0);
    return (((exp((-(abs(y_3)) / ((w_4 * u_37) + 1e-5))) * u_37) * u_37) * u_37);
}

vec3 nl_glint(vec2 uv_10, vec3 rd_19, vec3 P_3, float on_1, float time_15, uint seed_22) {
    vec3 c_21 = vec3(0.0);
    int i_38 = 0;
    vec3 o_9 = vec3(0.0);
    bool local_167 = false;
    uint i_39 = 0u;
    bool local_168 = false;
    if ((dot(rd_19, P_3) <= 0.0)) {
        return vec3(0.0);
    }
    vec3 _e11 = project_rel(P_3);
    float _e17 = _group_0_binding_4_fs.resolution.x;
    float _e21 = _group_0_binding_4_fs.resolution.y;
    vec2 q0_ = ((uv_10 - _e11.xy) * vec2((_e17 / _e21), 1.0));
    float r_30 = length(q0_);
    if ((r_30 > 0.55)) {
        return vec3(0.0);
    }
    float _e34 = _group_0_binding_4_fs.resolution.y;
    float px_3 = (1.0 / _e34);
    float s_25 = (time_15 - NL_GLINT);
    float b_37 = min(on_1, 1.25);
    float an_3 = (0.16 - (0.22 * smoothstep(-0.5, 1.4, s_25)));
    vec2 q_32 = vec2(((q0_.x * cos(an_3)) - (q0_.y * sin(an_3))), ((q0_.x * sin(an_3)) + (q0_.y * cos(an_3))));
    float sc_1 = (0.9 + ((0.1 * sin((time_15 * 31.0))) * sin(((time_15 * 17.0) + 1.0))));
    float L_4 = ((0.018 + (0.2 * pow(b_37, 0.8))) * sc_1);
    float w_21 = max((0.0009 + (0.0026 * b_37)), (0.9 * px_3));
    vec3 part = vec3(0.9, 1.0, 1.12);
    bool loop_init_34 = true;
    while(true) {
        if (!loop_init_34) {
            int _e118 = i_38;
            i_38 = (_e118 + 1);
        }
        loop_init_34 = false;
        int _e99 = i_38;
        if ((_e99 < 3)) {
        } else {
            break;
        }
        {
            int _e102 = i_38;
            float l_1 = (L_4 * part[_e102]);
            int _e105 = i_38;
            float _e111 = nl_ray(q_32.x, q_32.y, (0.78 * l_1), w_21);
            float _e116 = nl_ray(q_32.y, q_32.x, (1.25 * l_1), w_21);
            c_21[_e105] = (_e111 + _e116);
        }
    }
    vec2 d_25 = (vec2((q_32.x + q_32.y), (q_32.x - q_32.y)) * 0.7071);
    float _e136 = nl_ray(d_25.x, d_25.y, (0.36 * L_4), (0.7 * w_21));
    float _e143 = nl_ray(d_25.y, d_25.x, (0.36 * L_4), (0.7 * w_21));
    float sh_2 = (_e136 + _e143);
    float th_2 = atan(q_32.y, q_32.x);
    float _e157 = gnoise2_(vec2(((th_2 * 14.0) + 60.0), (3.0 + (s_25 * 0.4))));
    float streak_1 = (0.55 + (0.9 * pow(_e157, 2.0)));
    float halo_1 = (exp((-(r_30) / (0.012 + (0.03 * b_37)))) * streak_1);
    float core_6 = exp(-(pow((r_30 / (0.0022 + (0.0062 * b_37))), 2.0)));
    vec3 _e181 = c_21;
    o_9 = (((((_e181 * vec3(1.0, 0.95, 0.84)) * 1.5) + ((sh_2 * vec3(0.75, 0.86, 1.0)) * 0.8)) + (vec3(3.4, 3.3320003, 3.1620002) * core_6)) + ((mix(vec3(1.0, 0.72, 0.36), vec3(0.55, 0.74, 1.0), smoothstep(0.0, 0.05, r_30)) * 0.42) * halo_1));
    vec3 _e220 = o_9;
    o_9 = (_e220 * b_37);
    if ((s_25 > -0.05)) {
        local_167 = (s_25 < 2.4);
    } else {
        local_167 = false;
    }
    bool _e229 = local_167;
    if (_e229) {
        float u_38 = (s_25 + 0.05);
        bool loop_init_35 = true;
        while(true) {
            if (!loop_init_35) {
                uint _e352 = i_39;
                i_39 = (_e352 + 1u);
            }
            loop_init_35 = false;
            uint _e234 = i_39;
            if ((_e234 < 18u)) {
            } else {
                break;
            }
            {
                uint _e237 = i_39;
                float _e239 = mh(_e237, seed_22, 1953u);
                uint _e240 = i_39;
                float _e242 = mh(_e240, seed_22, 1954u);
                float dir_5 = (6.2832 * _e239);
                float go = ((0.018 + (0.06 * _e242)) * (1.0 - exp((-2.6 * u_38))));
                vec2 m_9 = (q0_ - vec2((cos(dir_5) * go), (((sin(dir_5) * go) * 0.8) + (((0.016 * u_38) * u_38) * (0.5 + _e239)))));
                float wink = pow((0.5 + (0.5 * sin(((time_15 * (11.0 + (9.0 * _e239))) + (40.0 * _e242))))), 3.0);
                float live_1 = (smoothstep(0.0, 0.1, u_38) * (1.0 - smoothstep((0.7 + (1.0 * _e242)), (1.2 + (1.2 * _e242)), u_38)));
                float mw = max(0.0011, (0.8 * px_3));
                float rm = length(m_9);
                if ((live_1 > 0.0)) {
                    local_168 = (rm < 0.02);
                } else {
                    local_168 = false;
                }
                bool _e312 = local_168;
                if (_e312) {
                    vec3 _e313 = o_9;
                    float _e336 = nl_ray(m_9.x, m_9.y, (0.011 * wink), (0.6 * mw));
                    float _e343 = nl_ray(m_9.y, m_9.x, (0.011 * wink), (0.6 * mw));
                    o_9 = (_e313 + (((mix(vec3(1.0, 0.8, 0.45), vec3(0.72, 0.87, 1.0), _e242) * ((1.5 * exp(-(pow((rm / mw), 2.0)))) + (0.6 * (_e336 + _e343)))) * wink) * live_1));
                }
            }
        }
    }
    vec3 _e355 = o_9;
    return _e355;
}

PlOut naughty(StageIn in_, uint stage_given, vec4 up_1, vec3 up_e) {
    vec2 uv_11 = vec2(0.0);
    float d_11 = 0.0;
    float sm_a_1 = 0.0;
    float sm_t_1 = 0.0;
    vec4 hc_1 = vec4(0.0, 0.0, 0.0, 1.0);
    bool local_169 = false;
    float col_t = 60000.0;
    bool local_170 = false;
    float ylo = 0.0;
    float yhi = 0.0;
    vec4 loc_1 = vec4(0.0, 0.0, 0.0, 1.0);
    float t0_1 = 0.0;
    float t1_1 = 0.0;
    bool local_171 = false;
    bool local_172 = false;
    vec2 seg[3] = vec2[3](vec2(0.0), vec2(0.0), vec2(0.0));
    int ns[3] = int[3](14, 0, 0);
    bool local_173 = false;
    float tr_3 = 1.0;
    vec3 acc_3 = vec3(0.0);
    float tm_1 = 0.0;
    float wm_1 = 0.0;
    int order[3] = int[3](0, 2, 1);
    int si = 0;
    bool local_174 = false;
    bool local_175 = false;
    int i_40 = 0;
    vec2 near = vec2(0.0);
    bool local_176 = false;
    bool local_177 = false;
    vec2 suv = vec2(0.0);
    bool local_178 = false;
    bool local_179 = false;
    bool local_180 = false;
    vec3 scene_1 = vec3(0.0);
    bool local_181 = false;
    bool local_182 = false;
    bool local_183 = false;
    bool local_184 = false;
    bool local_185 = false;
    float laid = 0.0;
    bool local_186 = false;
    bool local_187 = false;
    vec3 col_7 = vec3(0.0);
    bool local_188 = false;
    float th = 0.0;
    bool local_189 = false;
    bool local_190 = false;
    vec2 dirs = vec2(0.0);
    bool local_191 = false;
    bool local_192 = false;
    bool local_193 = false;
    bool local_194 = false;
    bool local_195 = false;
    bool local_196 = false;
    bool local_197 = false;
    bool local_198 = false;
    int i_41 = 0;
    bool local_199 = false;
    NlBeamOut bm_1 = NlBeamOut(vec4(0.0), vec3(0.0), vec3(0.0));
    bool beams = false;
    bool local_200 = false;
    bool local_201 = false;
    float em = 0.0;
    uint i_42 = 0u;
    bool local_202 = false;
    int i_43 = 0;
    vec3 P_4 = vec3(0.0);
    float on_2 = 0.0;
    float size_1 = 0.0;
    bool local_203 = false;
    float g_1 = 0.0;
    vec3 vb = vec3(0.0);
    uint s_9 = 0u;
    bool local_204 = false;
    bool local_205 = false;
    int i_44 = 0;
    bool local_206 = false;
    bool local_207 = false;
    uint s_10 = 0u;
    bool local_208 = false;
    bool local_209 = false;
    bool local_210 = false;
    bool local_211 = false;
    vec2 two = vec2(0.0);
    int n_5 = 0;
    bool local_212 = false;
    bool local_213 = false;
    bool local_214 = false;
    bool local_215 = false;
    float cov_1 = 0.0;
    vec3 pc_1 = vec3(0.0);
    bool local_216 = false;
    bool local_217 = false;
    bool local_218 = false;
    bool local_219 = false;
    int i_45 = 0;
    bool local_220 = false;
    bool local_221 = false;
    bool local_222 = false;
    bool local_223 = false;
    float g_2 = 0.0;
    vec3 qa_5 = vec3(0.0);
    int i_46 = 1;
    bool local_224 = false;
    float g_3 = 0.0;
    vec3 qa_6 = vec3(0.0);
    int i_47 = 1;
    bool local_225 = false;
    bool local_226 = false;
    bool local_227 = false;
    bool local_228 = false;
    bool local_229 = false;
    bool local_230 = false;
    bool local_231 = false;
    bool local_232 = false;
    bool local_233 = false;
    bool local_234 = false;
    float keep = 1.0;
    uint i_48 = 0u;
    bool local_235 = false;
    bool local_236 = false;
    vec3 c_22 = vec3(0.2, 0.42, 0.68);
    float al = 0.09;
    bool local_237 = false;
    uv_11 = in_.uv;
    float _e6 = now();
    vec4 _e9 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e9.xyz;
    float _e11 = intensity_v();
    float _e12 = seed_v();
    uint seed_23 = uint(_e12);
    float _e17 = _group_0_binding_4_fs.view_params.w;
    float _e21 = _group_0_binding_4_fs.resolution.y;
    float px_a_8 = (_e17 / _e21);
    vec2 _e23 = anchor_xz();
    float _e25 = block_y();
    vec3 _e31 = camera_rest();
    vec3 C_16 = ((vec3(_e23.x, (_e25 + 1.0), _e23.y) - cam_6) - _e31);
    float _e33 = pl_g0_();
    vec3 Cb = (C_16 + vec3(0.0, _e33, 0.0));
    vec4 _e41 = _group_0_binding_4_fs.mod_params[3];
    vec3 _e44 = camera_rest();
    vec3 me_4 = ((_e41.xyz - cam_6) - _e44);
    float dme_4 = length((me_4 - C_16).xz);
    NlLight _e49 = nl_light(_e6);
    vec3 L_5 = _e49.L;
    float _e51 = nl_eve(_e6);
    float ev = (_e51 * _e11);
    bool _e53 = nl_soft();
    if (false) {
        vec4 _e59 = _group_0_binding_4_fs.resolution;
        ivec2 full = ivec2(_e59.xy);
        ivec2 q_33 = (ivec2(floor(in_.position.xy)) * 2);
        ivec2 q1_2 = min((q_33 + ivec2(1)), (full - ivec2(1)));
        vec4 _e81 = _group_0_binding_4_fs.resolution;
        float _e84 = depth_at(((vec2(q_33) + vec2(0.5)) * _e81.zw));
        vec4 _e95 = _group_0_binding_4_fs.resolution;
        float _e98 = depth_at(((vec2(float(q1_2.x), float(q_33.y)) + vec2(0.5)) * _e95.zw));
        vec4 _e109 = _group_0_binding_4_fs.resolution;
        float _e112 = depth_at(((vec2(float(q_33.x), float(q1_2.y)) + vec2(0.5)) * _e109.zw));
        vec4 _e119 = _group_0_binding_4_fs.resolution;
        float _e122 = depth_at(((vec2(q1_2) + vec2(0.5)) * _e119.zw));
        ivec2 hq_2 = ivec2(floor(in_.position.xy));
        d_11 = ((((hq_2.x + hq_2.y) & 1) == 0) ? max(max(_e84, _e98), max(_e112, _e122)) : min(min(_e84, _e98), min(_e112, _e122)));
        vec4 _e147 = _group_0_binding_4_fs.resolution;
        uv_11 = ((vec2(q_33) + vec2(1.0)) * _e147.zw);
    } else {
        vec2 _e150 = uv_11;
        float _e151 = depth_at(_e150);
        d_11 = _e151;
    }
    float _e152 = d_11;
    bool _e153 = is_sky(_e152);
    vec2 _e154 = uv_11;
    float _e155 = d_11;
    vec3 _e158 = world_offset(_e154, (_e153 ? 0.5 : _e155));
    float scene_len_8 = (!(_e153) ? length(_e158) : 1000000000.0);
    vec2 _e163 = uv_11;
    vec3 _e165 = world_offset(_e163, RAY_DEPTH);
    vec3 rd_20 = normalize(_e165);
    float _e169 = step5_(49.0, 51.8, _e6);
    float fade_1 = (1.0 - _e169);
    float a_36 = (_e6 - NL_HIT);
    float _e175 = pl_w(0u);
    bool have = (_e175 > 1.0);
    float _e192 = ign((in_.position.xy + vec2((fract((_e6 * 7.0)) * 37.0), (fract((_e6 * 5.0)) * 53.0))));
    sm_a_1 = up_1.w;
    sm_t_1 = up_e.x;
    if (true) {
        local_169 = have;
    } else {
        local_169 = false;
    }
    bool _e207 = local_169;
    if (_e207) {
        if ((a_36 > 0.0)) {
            local_170 = (a_36 < 20.0);
        } else {
            local_170 = false;
        }
        bool _e217 = local_170;
        if (_e217) {
            vec4 _e218[2] = nl_great(rd_20, Cb, a_36, scene_len_8, _e49, _e192);
            hc_1 = _e218[0];
            float _e221 = hc_1.w;
            if ((_e221 < 0.97)) {
                col_t = _e218[1].x;
            }
            float _e226 = col_t;
            float _e228 = hc_1.w;
            float lim = ((_e228 < 0.5) ? _e226 : 60000.0);
            float rf_1 = (NL_V * a_36);
            ylo = (min(C_16.y, me_4.y) - 6.0);
            yhi = (max(C_16.y, me_4.y) + 80.0);
            float _e248 = pl_w(PL_HF);
            if ((_e248 > 1.0)) {
                float _e251 = ylo;
                float _e254 = pl_w(514u);
                ylo = min(_e251, ((C_16.y + _e254) - 6.0));
                float _e259 = yhi;
                float _e262 = pl_w(515u);
                yhi = max(_e259, ((C_16.y + _e262) + 80.0));
            }
            if (!(_e153)) {
                vec3 sq_1 = (_e158 - C_16);
                float _e279 = pl_gref(length(sq_1.xz), me_4, C_16, dme_4);
                vec2 _e280 = pl_land(sq_1.xz, _e279);
                float off_6 = (sq_1.y - _e280.x);
                float _e284 = pl_w(513u);
                float stp_1 = ((2.0 * max(_e284, 260.0)) / 95.0);
                loc_1 = vec4(sq_1.xz, clamp(off_6, -30.0, (2.5 + (0.1 * max((off_6 - 2.5), 0.0)))), ((stp_1 * stp_1) * 0.6));
            }
            t1_1 = min(min(scene_len_8, lim), 2600.0);
            if ((abs(rd_20.y) > 1e-5)) {
                float _e316 = ylo;
                float ya_1 = (_e316 / rd_20.y);
                float _e319 = yhi;
                float yb = (_e319 / rd_20.y);
                float _e322 = t0_1;
                t0_1 = max(_e322, min(ya_1, yb));
                float _e325 = t1_1;
                t1_1 = min(_e325, max(ya_1, yb));
            } else {
                float _e328 = ylo;
                if (!((_e328 > 0.0))) {
                    float _e334 = yhi;
                    local_171 = (_e334 < 0.0);
                } else {
                    local_171 = true;
                }
                bool _e338 = local_171;
                if (_e338) {
                    t1_1 = -1.0;
                }
            }
            float a2_ = max(dot(rd_20.xz, rd_20.xz), 1e-8);
            float bb_2 = -(dot(rd_20.xz, C_16.xz));
            float cc_1 = dot(C_16.xz, C_16.xz);
            float Ro = (rf_1 + 20.0);
            float Ri = max((rf_1 - 110.0), 0.0);
            float dout = ((bb_2 * bb_2) - (a2_ * (cc_1 - (Ro * Ro))));
            float din = ((bb_2 * bb_2) - (a2_ * (cc_1 - (Ri * Ri))));
            float _e368 = t1_1;
            float _e369 = t0_1;
            if ((_e368 > _e369)) {
                local_172 = (dout > 0.0);
            } else {
                local_172 = false;
            }
            bool _e376 = local_172;
            if (_e376) {
                float oa_1 = ((-(bb_2) - sqrt(dout)) / a2_);
                float ob = ((-(bb_2) + sqrt(dout)) / a2_);
                seg = vec2[3](vec2(oa_1, ob), vec2(0.0, -1.0), vec2(0.0, -1.0));
                if ((din > 0.0)) {
                    local_173 = (Ri > 0.0);
                } else {
                    local_173 = false;
                }
                bool _e406 = local_173;
                if (_e406) {
                    float ia = ((-(bb_2) - sqrt(din)) / a2_);
                    float ib = ((-(bb_2) + sqrt(din)) / a2_);
                    seg[0] = vec2(oa_1, ia);
                    seg[1] = vec2(ib, ob);
                    seg[2] = vec2(ia, ib);
                    ns = int[3](11, 9, 6);
                }
                float _e427 = t0_1;
                float _e428 = t1_1;
                float mid_t = clamp((-(bb_2) / a2_), _e427, _e428);
                vec3 pm = ((rd_20 * mid_t) - C_16);
                float side_2 = clamp((abs(dot(normalize(rd_20.xz), (pm.xz / vec2(max(length(pm.xz), 1.0))))) * 1.6), 0.0, 1.0);
                bool loop_init_36 = true;
                while(true) {
                    if (!loop_init_36) {
                        int _e615 = si;
                        si = (_e615 + 1);
                    }
                    loop_init_36 = false;
                    int _e462 = si;
                    if ((_e462 < 3)) {
                    } else {
                        break;
                    }
                    {
                        int _e465 = si;
                        int k2_ = order[_e465];
                        float _e470 = seg[k2_].x;
                        float _e471 = t0_1;
                        float sa_1 = max(_e470, _e471);
                        float _e475 = seg[k2_].y;
                        float _e476 = t1_1;
                        float sb_1 = min(_e475, _e476);
                        int n_18 = ns[k2_];
                        if (!((n_18 == 0))) {
                            local_174 = (sb_1 <= sa_1);
                        } else {
                            local_174 = true;
                        }
                        bool _e487 = local_174;
                        if (!(_e487)) {
                            float _e491 = tr_3;
                            local_175 = (_e491 < 0.02);
                        } else {
                            local_175 = true;
                        }
                        bool _e495 = local_175;
                        if (_e495) {
                            continue;
                        }
                        i_40 = 0;
                        bool loop_init_37 = true;
                        while(true) {
                            if (!loop_init_37) {
                                int _e612 = i_40;
                                i_40 = (_e612 + 1);
                            }
                            loop_init_37 = false;
                            int _e498 = i_40;
                            if ((_e498 < n_18)) {
                            } else {
                                break;
                            }
                            {
                                int _e500 = i_40;
                                float u0_1 = ((float(_e500) + _e192) / float(n_18));
                                int _e505 = i_40;
                                float u1_ = (((float(_e505) + _e192) + 1.0) / float(n_18));
                                float t_14 = (sa_1 + (((sb_1 - sa_1) * u0_1) * u0_1));
                                float dt_3 = ((sb_1 - sa_1) * ((u1_ * u1_) - (u0_1 * u0_1)));
                                vec3 p_34 = (rd_20 * t_14);
                                vec4 _e522 = loc_1;
                                vec2 _e523 = pl_dust(p_34, C_16, a_36, me_4, dme_4, side_2, _e522);
                                float den_3 = (_e523.x * smoothstep(2.0, 30.0, t_14));
                                if ((den_3 <= 0.001)) {
                                    continue;
                                }
                                float al_5 = (1.0 - exp(((-(den_3) * dt_3) * 0.3)));
                                float _e552 = nl_noise3_((((p_34 - C_16) * vec3(0.11111111, 0.16666667, 0.11111111)) + vec3(0.0, ((-1.2 * a_36) + 0.5), 0.0)));
                                float lo_3 = ((0.45 + (0.55 * clamp((_e523.y / 8.0), 0.0, 1.0))) * (0.55 + (0.7 * _e552)));
                                vec3 dc_3 = (vec3(0.8, 0.86, 0.94) * ((((_e49.sunc * 0.7) * lo_3) + (_e49.amb * 0.62)) + ((vec3(1.6, 0.5, 0.12) * exp((-(a_36) / 0.9))) * 0.5)));
                                vec3 _e591 = acc_3;
                                float _e592 = tr_3;
                                acc_3 = (_e591 + ((_e592 * al_5) * dc_3));
                                float _e596 = tm_1;
                                float _e597 = tr_3;
                                tm_1 = (_e596 + ((_e597 * al_5) * t_14));
                                float _e601 = wm_1;
                                float _e602 = tr_3;
                                wm_1 = (_e601 + (_e602 * al_5));
                                float _e605 = tr_3;
                                tr_3 = (_e605 * (1.0 - al_5));
                                float _e609 = tr_3;
                                if ((_e609 < 0.02)) {
                                    break;
                                }
                            }
                        }
                    }
                }
                float _e618 = wm_1;
                if ((_e618 > 0.003)) {
                    float _e621 = tm_1;
                    float _e622 = wm_1;
                    float td_2 = (_e621 / _e622);
                    float col_t0_ = col_t;
                    float _e625 = col_t;
                    float _e627 = hc_1.w;
                    float _e628 = tr_3;
                    float _e629 = nl_depth(_e625, _e627, td_2, _e628);
                    col_t = _e629;
                    if ((td_2 < col_t0_)) {
                        vec4 _e631 = hc_1;
                        float _e633 = tr_3;
                        vec3 _e635 = acc_3;
                        float _e638 = hc_1.w;
                        float _e639 = tr_3;
                        hc_1 = vec4(((_e631.xyz * _e633) + _e635), (_e638 * _e639));
                    } else {
                        vec4 _e642 = hc_1;
                        vec3 _e644 = acc_3;
                        float _e646 = hc_1.w;
                        float _e650 = hc_1.w;
                        float _e651 = tr_3;
                        hc_1 = vec4((_e642.xyz + (_e644 * _e646)), (_e650 * _e651));
                    }
                }
            }
        } else {
            if ((a_36 >= 20.0)) {
                vec4 _e656[2] = nl_great(rd_20, Cb, a_36, scene_len_8, _e49, _e192);
                hc_1 = _e656[0];
                float _e659 = hc_1.w;
                if ((_e659 < 0.97)) {
                    col_t = _e656[1].x;
                }
            }
        }
        vec4 _e664[2] = nl_low(rd_20, C_16, _e6, scene_len_8, _e49, _e192);
        if ((_e664[0].w < 0.999)) {
            float _e671 = col_t;
            if ((_e664[1].x < _e671)) {
                float _e673 = col_t;
                float _e675 = hc_1.w;
                float _e680 = nl_depth(_e673, _e675, _e664[1].x, _e664[0].w);
                col_t = _e680;
                vec4 _e681 = hc_1;
                float _e690 = hc_1.w;
                hc_1 = vec4(((_e681.xyz * _e664[0].w) + _e664[0].xyz), (_e690 * _e664[0].w));
            } else {
                vec4 _e695 = hc_1;
                float _e700 = hc_1.w;
                float _e704 = hc_1.w;
                hc_1 = vec4((_e695.xyz + (_e664[0].xyz * _e700)), (_e704 * _e664[0].w));
            }
        }
        float _e711 = col_t;
        float _e713 = hc_1.w;
        nl_trails(hc_1, rd_20, C_16, _e6, min(scene_len_8, 60000.0), (_e711 + (3000.0 * smoothstep(0.35, 0.95, _e713))), _e49, px_a_8);
        float kf = (_e11 * fade_1);
        vec4 _e721 = hc_1;
        float _e727 = hc_1.w;
        hc_1 = vec4((_e721.xyz * kf), ((1.0 - kf) + (kf * _e727)));
        float _e732 = hc_1.w;
        sm_a_1 = _e732;
        float _e733 = col_t;
        sm_t_1 = _e733;
    }
    if (false) {
        if ((a_36 > 0.0)) {
            local_176 = (a_36 < NL_BITS_T);
        } else {
            local_176 = false;
        }
        bool _e745 = local_176;
        if (_e745) {
            local_177 = have;
        } else {
            local_177 = false;
        }
        bool _e749 = local_177;
        if (_e749) {
            float _e761 = _group_0_binding_4_fs.resolution.y;
            float _e765 = _group_0_binding_4_fs.view_params.w;
            vec2 _e772 = nl_bits_at(((floor(in_.position.xy) * 2.0) + vec2(1.0)), a_36, C_16, rd_20, px_a_8, (_e761 / (2.0 * tan((_e765 * 0.5)))));
            near = _e772;
        }
        vec4 _e773 = hc_1;
        bool _e777 = nl_ember;
        float _e782 = sm_t_1;
        vec2 _e785 = near;
        return PlOut(_e773, vec4((min(scene_len_8, 60000.0) * (_e777 ? -1.0 : 1.0)), min(_e782, 60000.0), _e785));
    }
    vec3 _e789 = pl_v3_(NL_SLEIGH);
    vec3 sl_2 = (_e789 + C_16);
    float _e792 = pl_w(67u);
    float dsl = length(sl_2);
    float rsl = length((sl_2 - (rd_20 * dot(rd_20, sl_2))));
    vec2 _e798 = uv_11;
    suv = _e798;
    if ((_e792 > 0.0)) {
        local_178 = (dot(rd_20, sl_2) > 0.0);
    } else {
        local_178 = false;
    }
    bool _e808 = local_178;
    if (_e808) {
        local_179 = (rsl < 13.0);
    } else {
        local_179 = false;
    }
    bool _e814 = local_179;
    if (_e814) {
        local_180 = (scene_len_8 > (dsl - 4.0));
    } else {
        local_180 = false;
    }
    bool _e821 = local_180;
    if (_e821) {
        vec3 q_34 = (((rd_20 * dsl) - sl_2) * 0.55);
        float _e833 = nl_noise3_((q_34 + vec3(0.0, (-(_e6) * 5.0), 0.0)));
        float _e841 = nl_noise3_((q_34 + vec3(9.0, (-(_e6) * 5.6), 3.0)));
        vec2 n_19 = (vec2(_e833, _e841) - vec2(0.5));
        vec2 _e846 = uv_11;
        suv = (_e846 + (((n_19 * (0.55 / max(dsl, 20.0))) * (1.0 - smoothstep(3.0, 13.0, rsl))) * _e792));
    }
    vec2 _e862 = suv;
    vec4 _e864 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e862)), 0.0);
    vec3 _e866 = srgb_to_linear(_e864.xyz);
    scene_1 = _e866;
    if (!(_e153)) {
        local_181 = (a_36 > 0.0);
    } else {
        local_181 = false;
    }
    bool _e874 = local_181;
    if (_e874) {
        local_182 = (a_36 < 5.0);
    } else {
        local_182 = false;
    }
    bool _e880 = local_182;
    if (_e880) {
        float e_17 = ((NL_V * a_36) - length((_e158 - C_16).xz));
        float gust = (exp(-(pow((e_17 / 14.0), 2.0))) + ((0.4 * exp((-(max(e_17, 0.0)) / 50.0))) * step(0.0, e_17)));
        if ((gust > 0.03)) {
            float _e910 = scene_1.y;
            float _e912 = scene_1.x;
            local_183 = (_e910 > (_e912 * 1.1));
        } else {
            local_183 = false;
        }
        bool _e917 = local_183;
        if (_e917) {
            float _e921 = scene_1.y;
            float _e923 = scene_1.z;
            local_184 = (_e921 > (_e923 * 1.05));
        } else {
            local_184 = false;
        }
        bool _e928 = local_184;
        if (_e928) {
            float _e932 = _group_0_binding_4_fs.resolution.y;
            float _e936 = _group_0_binding_4_fs.view_params.w;
            float fpx0_ = (_e932 / (2.0 * tan((_e936 * 0.5))));
            float amp_1 = (min(((0.45 * fpx0_) / max(scene_len_8, 1.0)), 7.0) * gust);
            float ph_6 = dot(floor((in_.position.xy / vec2(6.0))), vec2(0.37, 0.71));
            vec2 off_7 = (vec2(sin(((_e6 * 29.0) + (ph_6 * 5.0))), cos(((_e6 * 23.0) + (ph_6 * 3.0)))) * amp_1);
            vec2 _e977 = uv_11;
            vec4 _e980 = _group_0_binding_4_fs.resolution;
            vec4 _e985 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e977 + (off_7 * _e980.zw)))), 0.0);
            vec3 _e987 = srgb_to_linear(_e985.xyz);
            if ((_e987.y > (_e987.x * 1.1))) {
                local_185 = (_e987.y > (_e987.z * 1.05));
            } else {
                local_185 = false;
            }
            bool _e1001 = local_185;
            if (_e1001) {
                scene_1 = _e987;
            }
        }
    }
    vec3 scene0_ = scene_1;
    if (!(_e153)) {
        local_186 = (a_36 > 0.0);
    } else {
        local_186 = false;
    }
    bool _e1011 = local_186;
    if (_e1011) {
        local_187 = have;
    } else {
        local_187 = false;
    }
    bool _e1015 = local_187;
    if (_e1015) {
        vec2 _e1016 = uv_11;
        vec3 _e1017 = scene_1;
        vec4 _e1019 = nl_lay(_e1016, _e158, C_16, me_4, dme_4, _e1017, a_36, seed_23, _e49.day, px_a_8);
        laid = (_e1019.w * _e11);
        vec3 _e1022 = scene_1;
        float _e1024 = laid;
        scene_1 = mix(_e1022, _e1019.xyz, _e1024);
    }
    if (_e153) {
        vec3 _e1026 = scene_1;
        float lum = dot(_e1026, vec3(0.2126, 0.7152, 0.0722));
        float hz_1 = exp((-(max(rd_20.y, 0.0)) / 0.16));
        vec3 _e1039 = scene_1;
        float _e1058 = _group_0_binding_4_fs.sun.y;
        vec3 dusk = (mix(_e1039, vec3(lum), 0.35) * mix(vec3(0.31, 0.34, 0.47), mix(vec3(0.55, 0.33, 0.33), vec3(0.34, 0.4, 0.56), (1.0 - smoothstep(-0.12, 0.0, _e1058))), hz_1));
        vec3 _e1067 = scene_1;
        scene_1 = mix(_e1067, dusk, (ev * mix(0.3, 1.0, _e49.day)));
        float _e1077 = _group_0_binding_4_fs.sun.y;
        float dark = (1.0 - smoothstep(-0.12, 0.0, _e1077));
        vec3 _e1083 = scene_1;
        scene_1 = (_e1083 + (mix(((vec3(0.05, 0.006, 0.004) * hz_1) * (0.4 + (0.6 * _e49.day))), (vec3(0.0055, 0.0095, 0.024) * (0.5 + (1.7 * hz_1))), dark) * ev));
        vec3 _e1107 = scene_1;
        vec3 _e1108 = nl_moon(_e1107, rd_20, _e6, _e49, px_a_8);
        scene_1 = _e1108;
    } else {
        vec3 _e1109 = scene_1;
        float lum_1 = dot(_e1109, vec3(0.2126, 0.7152, 0.0722));
        float far_5 = (1.0 - exp((-(scene_len_8) / 700.0)));
        vec3 _e1121 = scene_1;
        vec3 _e1122 = scene_1;
        scene_1 = mix(_e1121, (mix(_e1122, vec3(lum_1), 0.28) * mix(vec3(0.52, 0.52, 0.64), vec3(0.42, 0.38, 0.48), far_5)), (ev * mix(0.25, 1.0, _e49.day)));
        vec3 _e1142 = scene_1;
        float _e1153 = nl_moon_on(_e6);
        scene_1 = (_e1142 * mix(vec3(1.0), mix(vec3(1.38, 1.52, 1.82), vec3(1.1), _e49.day), _e1153));
    }
    vec3 _e1156 = scene_1;
    col_7 = _e1156;
    vec3 Pb_1 = (Cb + vec3(0.0, 12.0, 0.0));
    if ((a_36 > 0.0)) {
        local_188 = (a_36 < 7.0);
    } else {
        local_188 = false;
    }
    bool _e1170 = local_188;
    if (_e1170) {
        float Rs = (NL_V * a_36);
        float bq = dot(rd_20, Pb_1);
        float disc = ((bq * bq) - (dot(Pb_1, Pb_1) - (Rs * Rs)));
        if ((disc > 0.0)) {
            float sq_2 = sqrt(disc);
            th = (bq - sq_2);
            float _e1184 = th;
            if ((_e1184 < 0.0)) {
                th = (bq + sq_2);
            }
            float _e1188 = th;
            vec3 hp = (rd_20 * _e1188);
            float _e1190 = th;
            if ((_e1190 > 0.0)) {
                float _e1195 = th;
                local_189 = (_e1195 < (scene_len_8 + 4.0));
            } else {
                local_189 = false;
            }
            bool _e1200 = local_189;
            if (_e1200) {
                local_190 = (hp.y > (Cb.y - 4.0));
            } else {
                local_190 = false;
            }
            bool _e1209 = local_190;
            if (_e1209) {
                float edge_3 = exp((-(sq_2) / ((0.045 * Rs) + 8.0)));
                float sf = ((1.0 - smoothstep(3.0, 7.0, a_36)) * _e11);
                vec3 _e1223 = project_rel(Pb_1);
                vec2 _e1224 = uv_11;
                dirs = (_e1224 - _e1223.xy);
                if ((_e1223.z < 0.0)) {
                    vec2 _e1231 = dirs;
                    dirs = -(_e1231);
                }
                vec2 _e1233 = dirs;
                vec2 off_8 = ((normalize((_e1233 + vec2(1e-5))) * ((0.012 * edge_3) + (0.003 * exp((-(sq_2) / (0.25 * Rs)))))) * sf);
                vec2 _e1252 = uv_11;
                vec4 _e1255 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((_e1252 - off_8))), 0.0);
                vec3 _e1257 = srgb_to_linear(_e1255.xyz);
                vec3 _e1258 = col_7;
                vec3 _e1259 = scene_1;
                float _e1271 = laid;
                col_7 = mix(_e1258, ((_e1257 * _e1259) / max(scene0_, vec3(0.0001))), ((clamp(((edge_3 * 4.0) + 0.5), 0.0, 1.0) * sf) * (1.0 - _e1271)));
                vec3 _e1276 = col_7;
                col_7 = (_e1276 + ((((vec3(0.9, 0.93, 1.0) * ((0.22 * edge_3) + (0.03 * exp((-(sq_2) / (0.3 * Rs)))))) * exp((-(a_36) / 1.5))) * sf) * (0.3 + (0.7 * _e49.day))));
            }
        }
    }
    float as = max(a_36, 0.0);
    if ((a_36 > 0.0)) {
        float hard = (_e53 ? ((0.9 * smoothstep(0.0, 0.5, a_36)) * exp((-(a_36) / 1.6))) : ((9.0 * exp((-(as) / 0.15))) + (1.0 * exp((-(a_36) / 1.2)))));
        float fl_1 = ((hard + (0.14 * exp((-(a_36) / 5.0)))) * fade_1);
        vec3 Pf = (Cb + vec3(0.0, (NL_BURST + (60.0 * clamp((a_36 / 10.0), 0.0, 1.0))), 0.0));
        float df = length(Pf);
        float cth = dot(rd_20, (Pf / vec3(df)));
        float th_3 = sqrt(max((2.0 * (1.0 - cth)), 0.0));
        vec3 fire_c = mix(vec3(3.0, 1.2, 0.36), vec3(3.2, 3.0, 2.8), exp((-(a_36) / 0.6)));
        vec3 _e1376 = col_7;
        col_7 = (_e1376 + (((fire_c * fl_1) * ((0.05 / (1.0 + pow((th_3 / 0.08), 2.0))) + (0.012 * exp((-(th_3) / 0.7))))) * _e11));
        if (_e153) {
            vec3 _e1396 = col_7;
            col_7 = (_e1396 + ((((vec3(1.0, 0.72, 0.48) * (((0.25 * exp((-(a_36) / 0.8))) * (_e53 ? 0.3 : 1.0)) + (0.02 * exp((-(a_36) / 5.0))))) * (0.35 + (0.65 * (1.0 - _e49.day)))) * _e11) * fade_1));
        } else {
            float dl_2 = length((_e158 - Pf));
            vec3 _e1432 = col_7;
            vec3 _e1433 = scene_1;
            col_7 = (_e1432 + (((((_e1433 * fire_c) * fl_1) * 0.9) / vec3((1.0 + pow((dl_2 / 280.0), 2.0)))) * _e11));
            float rg = length((_e158 - Cb).xz);
            float rtg = (46.0 * (1.0 - exp((-(a_36) / 0.42))));
            float hot_6 = ((((2.0 * exp((-(a_36) / 0.8))) + (0.5 * exp((-(a_36) / 3.0)))) * (1.0 - smoothstep(((0.9 * rtg) + 6.0), ((1.7 * rtg) + 24.0), rg))) * (1.0 - smoothstep(10.0, 40.0, abs((_e158.y - Cb.y)))));
            vec3 _e1494 = col_7;
            vec3 _e1495 = scene_1;
            col_7 = (_e1494 + ((((_e1495 * vec3(3.0, 1.1, 0.3)) * hot_6) * _e11) * fade_1));
            float _e1507 = step5_(1.0, 3.0, a_36);
            float _e1510 = step5_(3.5, 9.0, a_36);
            float tl = (_e1507 * (1.0 - _e1510));
            vec3 _e1514 = col_7;
            vec3 _e1515 = scene_1;
            col_7 = (_e1514 + (((((_e1515 * vec3(1.5, 0.5, 0.16)) * tl) * 0.55) / vec3((1.0 + pow((rg / 120.0), 2.0)))) * _e11));
        }
    }
    vec2 out_3 = normalize(((me_4 - C_16).xz + vec2(0.001, 0.0)));
    float _e1541 = nl_star_on(a_36);
    float sg_1 = (_e1541 * step(0.0, a_36));
    vec3 _e1545 = nl_star(a_36, out_3, _e33);
    vec3 stw = (Cb + _e1545);
    if (!(_e153)) {
        local_191 = (sg_1 > 0.0);
    } else {
        local_191 = false;
    }
    bool _e1553 = local_191;
    if (_e1553) {
        float dl_3 = length((_e158 - stw));
        vec3 _e1556 = col_7;
        vec3 _e1557 = scene_1;
        col_7 = (_e1556 + ((((((_e1557 * vec3(1.6, 1.05, 0.5)) * sg_1) * 1.2) / vec3((1.0 + pow((dl_3 / 60.0), 2.0)))) * _e11) * fade_1));
    }
    if (!(_e153)) {
        local_192 = have;
    } else {
        local_192 = false;
    }
    bool _e1581 = local_192;
    if (_e1581) {
        local_193 = (a_36 > 0.3);
    } else {
        local_193 = false;
    }
    bool _e1587 = local_193;
    if (_e1587) {
        local_194 = (a_36 < 23.0);
    } else {
        local_194 = false;
    }
    bool _e1593 = local_194;
    if (_e1593) {
        local_195 = (L_5.y > 0.02);
    } else {
        local_195 = false;
    }
    bool _e1600 = local_195;
    if (_e1600) {
        uint _e1603 = nl_flags();
        local_196 = ((_e1603 & 1u) == 0u);
    } else {
        local_196 = false;
    }
    bool _e1609 = local_196;
    if (_e1609) {
        float _e1610 = nl_shadow(_e158, L_5, a_36, Cb, _e192);
        vec3 _e1611 = col_7;
        col_7 = (_e1611 * (1.0 - ((((0.6 * (1.0 - _e1610)) * _e49.sun_up) * _e11) * fade_1)));
    }
    if (!(_e153)) {
        local_197 = (_e6 > 6.9);
    } else {
        local_197 = false;
    }
    bool _e1629 = local_197;
    if (_e1629) {
        local_198 = (_e6 < 27.0);
    } else {
        local_198 = false;
    }
    bool _e1635 = local_198;
    if (_e1635) {
        bool loop_init_38 = true;
        while(true) {
            if (!loop_init_38) {
                int _e1713 = i_41;
                i_41 = (_e1713 + 1);
            }
            loop_init_38 = false;
            int _e1638 = i_41;
            if ((_e1638 < NL_DUD)) {
            } else {
                break;
            }
            {
                int _e1641 = i_41;
                NlPop _e1642 = nl_pop(_e1641, _e6, C_16);
                if ((_e1642.s > 0.0)) {
                    local_199 = (_e1642.s < 3.0);
                } else {
                    local_199 = false;
                }
                bool _e1652 = local_199;
                if (_e1652) {
                    float dl_4 = (length(((_e158 - _e1642.P) - vec3(0.0, 9.0, 0.0))) / _e1642.sz);
                    vec3 _e1663 = col_7;
                    vec3 _e1664 = scene_1;
                    col_7 = (_e1663 + ((((_e1664 * mix(mix(vec3(3.0, 1.1, 0.3), (_e1642.c * 3.0), 0.4), vec3(3.2, 2.8, 2.2), exp((-(_e1642.s) / 0.2)))) * (((_e53 ? 0.8 : 3.0) * exp((-(_e1642.s) / 0.14))) + (0.8 * exp((-(_e1642.s) / 0.6))))) / vec3((1.0 + pow((dl_4 / 45.0), 2.0)))) * _e11));
                }
            }
        }
        vec3 q_35 = (_e158 - C_16);
        float _e1721 = pl_gref(length(q_35.xz), me_4, C_16, dme_4);
        vec2 _e1722 = pl_land(q_35.xz, _e1721);
        float h_13 = (q_35.y - _e1722.x);
        vec3 _e1725 = nl_scars(q_35, _e6);
        vec3 sc_2 = (_e1725 * (1.0 - smoothstep(3.0, 7.0, h_13)));
        vec3 _e1732 = col_7;
        vec3 _e1734 = scene_1;
        col_7 = (_e1732 + ((sc_2 * _e11) * (vec3(0.9) + (0.5 * _e1734))));
    }
    if ((_e6 > 5.5)) {
        local_200 = (_e6 < 21.5);
    } else {
        local_200 = false;
    }
    bool _e1752 = local_200;
    if (_e1752) {
        beams = true;
        float _e1754 = sm_a_1;
        float _e1755 = sm_t_1;
        NlBeamOut _e1756 = nl_beams(rd_20, _e158, _e153, scene_len_8, C_16, _e6, seed_23, px_a_8, _e1754, _e1755);
        bm_1 = _e1756;
        vec3 _e1757 = col_7;
        vec3 _e1758 = scene_1;
        vec3 _e1763 = bm_1.light;
        col_7 = (_e1757 + ((((_e1758 + vec3(0.012)) * _e1763) * 1.25) * _e11));
    }
    if (false) {
        vec3 _e1770 = col_7;
        col_7 = ((_e1770 * up_1.w) + up_1.xyz);
    } else {
        vec3 _e1775 = col_7;
        float _e1777 = hc_1.w;
        vec4 _e1779 = hc_1;
        col_7 = ((_e1775 * _e1777) + _e1779.xyz);
    }
    bool _e1782 = beams;
    if (_e1782) {
        vec3 _e1783 = col_7;
        vec3 _e1785 = bm_1.glow;
        col_7 = (_e1783 + (_e1785 * _e11));
        vec3 _e1788 = col_7;
        vec4 _e1790 = bm_1.core;
        float _e1794 = bm_1.core.w;
        float _e1801 = bm_1.core.w;
        col_7 = mix(_e1788, (_e1790.xyz / vec3(max(_e1794, 0.001))), (_e1801 * _e11));
    }
    if ((_e792 > 0.0)) {
        local_201 = (dot(rd_20, sl_2) > 0.0);
    } else {
        local_201 = false;
    }
    bool _e1812 = local_201;
    if (_e1812) {
        float _e1819 = sm_a_1;
        float _e1820 = sm_t_1;
        float vis_6 = ((1.0 - smoothstep(-2.0, 9.0, (dsl - scene_len_8))) * mix(1.0, _e1819, smoothstep(0.0, 20.0, (dsl - _e1820))));
        vec3 _e1828 = col_7;
        col_7 = (_e1828 + ((((vec3(1.7, 0.42, 0.06) * _e792) * ((0.42 * exp(-(pow((rsl / 2.6), 2.0)))) + (0.16 * exp((-(rsl) / 5.5))))) * vis_6) * _e11));
        if ((_e6 > -0.3)) {
            vec3 _e1857 = nl_way((_e6 - 0.9));
            vec3 far_6 = (_e1857 + C_16);
            vec3 _e1859 = ray_seg(rd_20, sl_2, far_6);
            if ((_e1859.x < (9.0 + ((_e1859.y * px_a_8) * 2.0)))) {
                bool loop_init_39 = true;
                while(true) {
                    if (!loop_init_39) {
                        uint _e1963 = i_42;
                        i_42 = (_e1963 + 1u);
                    }
                    loop_init_39 = false;
                    uint _e1872 = i_42;
                    if ((_e1872 < 26u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e1875 = i_42;
                        float _e1877 = mh(_e1875, seed_23, 1697u);
                        float run_2 = ((_e6 * (0.8 + (0.5 * _e1877))) + (_e1877 * 11.0));
                        float f_25 = fract(run_2);
                        uint _e1891 = i_42;
                        uint id_2 = ((uint(floor(run_2)) * 26u) + _e1891);
                        float age_6 = (f_25 / (0.8 + (0.5 * _e1877)));
                        if ((age_6 > (_e6 + 0.4))) {
                            continue;
                        }
                        float _e1902 = mh(id_2, seed_23, 1698u);
                        float _e1904 = mh(id_2, seed_23, 1699u);
                        float _e1906 = mh(id_2, seed_23, 1700u);
                        vec3 o_12 = (vec3(_e1902, _e1904, _e1906) - vec3(0.5));
                        float te_3 = (_e6 - age_6);
                        vec3 _e1913 = nl_way(te_3);
                        vec3 p_35 = (((C_16 + mix((sl_2 - C_16), _e1913, clamp((age_6 * 6.0), 0.0, 1.0))) + (o_12 * (2.0 + (9.0 * age_6)))) - vec3(0.0, (2.0 + ((5.0 * age_6) * age_6)), 0.0));
                        float r_31 = length((p_35 - (rd_20 * dot(rd_20, p_35))));
                        float dist_2 = length(p_35);
                        if ((dist_2 < scene_len_8)) {
                            float w_22 = max(0.16, ((dist_2 * px_a_8) * 0.75));
                            float _e1945 = em;
                            em = (_e1945 + ((((exp(-(pow((r_31 / w_22), 2.0))) * (0.16 / w_22)) * (1.0 - f_25)) * (1.0 - f_25)) * 3.0));
                        }
                    }
                }
                vec3 _e1966 = col_7;
                float _e1971 = em;
                col_7 = (_e1966 + (((vec3(2.2, 0.75, 0.16) * _e1971) * _e792) * _e11));
            }
        }
    }
    if ((_e6 > 8.5)) {
        local_202 = (_e6 < 27.449999);
    } else {
        local_202 = false;
    }
    bool _e1983 = local_202;
    if (_e1983) {
        bool loop_init_40 = true;
        while(true) {
            if (!loop_init_40) {
                int _e2220 = i_43;
                i_43 = (_e2220 + 1);
            }
            loop_init_40 = false;
            int _e1986 = i_43;
            if ((_e1986 < 11)) {
            } else {
                break;
            }
            {
                P_4 = vec3(0.0);
                on_2 = 0.0;
                size_1 = 1.0;
                int _e1996 = i_43;
                if ((_e1996 < NL_THROWS)) {
                    int _e2001 = i_43;
                    float _e2007 = pl_w(((NL_THROWN + (4u * uint(_e2001))) + 3u));
                    on_2 = _e2007;
                    int _e2010 = i_43;
                    vec3 _e2014 = pl_v3_((NL_THROWN + (4u * uint(_e2010))));
                    P_4 = (_e2014 + C_16);
                } else {
                    if ((_e6 > 23.9)) {
                        size_1 = 2.6;
                        float _e2020 = pl_w(71u);
                        on_2 = (step(0.01, _e2020) * smoothstep(23.9, 24.5, _e6));
                        vec3 _e2028 = pl_v3_(NL_LAST);
                        P_4 = (_e2028 + C_16);
                    }
                }
                vec3 _e2030 = P_4;
                float dist_3 = length(_e2030);
                vec3 _e2032 = P_4;
                float ca_1 = dot(rd_20, _e2032);
                float _e2034 = on_2;
                if (!((_e2034 <= 0.0))) {
                    local_203 = (ca_1 < 0.0);
                } else {
                    local_203 = true;
                }
                bool _e2043 = local_203;
                if (_e2043) {
                    continue;
                }
                vec3 _e2044 = P_4;
                float r_32 = length((_e2044 - (rd_20 * ca_1)));
                float _e2048 = size_1;
                if ((r_32 > (14.0 * _e2048))) {
                    continue;
                }
                float _e2052 = on_2;
                float _e2053 = size_1;
                float _e2064 = sm_a_1;
                float _e2065 = sm_t_1;
                float vis_7 = ((_e2052 * (1.0 - smoothstep(1.0, 7.0, ((dist_3 - (3.0 * _e2053)) - scene_len_8)))) * mix(1.0, _e2064, smoothstep(0.0, 20.0, (dist_3 - _e2065))));
                float _e2074 = size_1;
                float _e2082 = size_1;
                g_1 = ((0.22 * exp((-(r_32) / (1.6 * _e2074)))) + (0.05 * exp((-(r_32) / (4.0 * _e2082)))));
                vb = vec3(0.0, 1.0, 0.0);
                int _e2096 = i_43;
                if ((_e2096 < NL_THROWS)) {
                    int _e2099 = i_43;
                    vec3 _e2102 = nl_thrown(_e2099, (_e6 - 0.12));
                    int _e2103 = i_43;
                    vec3 _e2104 = nl_thrown(_e2103, _e6);
                    vb = (_e2102 - _e2104);
                } else {
                    vec3 _e2108 = nl_fall((_e6 - 0.12));
                    vec3 _e2111 = nl_fall(min(_e6, NL_HIT));
                    vb = (_e2108 - _e2111);
                }
                s_9 = 0u;
                bool loop_init_41 = true;
                while(true) {
                    if (!loop_init_41) {
                        uint _e2207 = s_9;
                        s_9 = (_e2207 + 1u);
                    }
                    loop_init_41 = false;
                    uint _e2115 = s_9;
                    if ((_e2115 < 10u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e2118 = s_9;
                        int _e2120 = i_43;
                        float _e2125 = mh((_e2118 + (32u * uint(_e2120))), seed_23, 1713u);
                        float run_3 = ((_e6 * (2.6 + _e2125)) + (7.0 * _e2125));
                        float f_26 = fract(run_3);
                        uint _e2137 = s_9;
                        int _e2140 = i_43;
                        uint id_3 = (((uint(floor(run_3)) * 10u) + _e2137) + (500u * uint(_e2140)));
                        float _e2145 = mh(id_3, seed_23, 1714u);
                        float _e2147 = mh(id_3, seed_23, 1715u);
                        float _e2149 = mh(id_3, seed_23, 1716u);
                        vec3 o_13 = (vec3(_e2145, _e2147, _e2149) - vec3(0.5));
                        vec3 _e2154 = P_4;
                        vec3 _e2155 = vb;
                        float _e2165 = size_1;
                        vec3 p1_3 = ((_e2154 + ((_e2155 * f_26) * 1.9)) + ((o_13 * (1.0 + (7.0 * f_26))) * _e2165));
                        vec3 _e2168 = vb;
                        float _e2173 = size_1;
                        vec3 _e2177 = ray_seg(rd_20, p1_3, (p1_3 + ((_e2168 * 0.16) + ((o_13 * 0.7) * _e2173))));
                        float _e2178 = size_1;
                        float w_23 = max((0.11 * _e2178), ((_e2177.y * px_a_8) * 0.75));
                        float _e2186 = g_1;
                        float _e2193 = size_1;
                        g_1 = (_e2186 + ((((exp(-(pow((_e2177.x / w_23), 2.0))) * ((0.11 * _e2193) / w_23)) * (1.0 - f_26)) * (1.0 - f_26)) * 3.2));
                    }
                }
                vec3 _e2210 = col_7;
                float _e2215 = g_1;
                col_7 = (_e2210 + (((vec3(2.0, 0.95, 0.32) * _e2215) * vis_7) * _e11));
            }
        }
        float pin = pow(clamp(((_e6 - 27.199999) / 0.2), 0.0, 1.0), 3.0);
        if ((pin > 0.0)) {
            local_204 = !(_e53);
        } else {
            local_204 = false;
        }
        bool _e2236 = local_204;
        if (_e2236) {
            vec3 _e2238 = pl_v3_(NL_LAST);
            vec3 P_6 = (_e2238 + C_16);
            float cth_1 = dot(rd_20, normalize(P_6));
            float th_4 = sqrt(max((2.0 * (1.0 - cth_1)), 0.0));
            vec3 _e2249 = col_7;
            col_7 = (_e2249 + ((((vec3(1.6, 1.536, 1.4399999) / vec3((1.0 + pow((th_4 / ((0.014 * pin) + 0.002)), 2.0)))) * pin) * (0.12 + (0.88 * step((length(P_6) - 22.0), scene_len_8)))) * _e11));
        }
    }
    if ((_e6 > 8.0)) {
        local_205 = (_e6 < 27.0);
    } else {
        local_205 = false;
    }
    bool _e2284 = local_205;
    if (_e2284) {
        bool loop_init_42 = true;
        while(true) {
            if (!loop_init_42) {
                int _e2558 = i_44;
                i_44 = (_e2558 + 1);
            }
            loop_init_42 = false;
            int _e2287 = i_44;
            if ((_e2287 < NL_DUD)) {
            } else {
                break;
            }
            {
                int _e2290 = i_44;
                NlPop _e2291 = nl_pop(_e2290, _e6, C_16);
                if (!((_e2291.s <= 0.0))) {
                    local_206 = (_e2291.s > 3.2);
                } else {
                    local_206 = true;
                }
                bool _e2302 = local_206;
                if (_e2302) {
                    continue;
                }
                vec2 _e2320 = nl_ball(rd_20, (_e2291.P + vec3(0.0, 14.0, 0.0)), (((14.0 + (34.0 * min(_e2291.s, 2.0))) * _e2291.sz) + 6.0));
                if (!((_e2320.y <= _e2320.x))) {
                    local_207 = (_e2320.x > scene_len_8);
                } else {
                    local_207 = true;
                }
                bool _e2330 = local_207;
                if (_e2330) {
                    continue;
                }
                s_10 = 0u;
                bool loop_init_43 = true;
                while(true) {
                    if (!loop_init_43) {
                        uint _e2555 = s_10;
                        s_10 = (_e2555 + 1u);
                    }
                    loop_init_43 = false;
                    uint _e2333 = s_10;
                    if ((_e2333 < 26u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e2336 = s_10;
                        int _e2338 = i_44;
                        uint id_4 = (_e2336 + (40u * uint(_e2338)));
                        uint _e2342 = s_10;
                        uint kind_1 = (_e2342 % 3u);
                        float _e2347 = mh(id_4, seed_23, 1729u);
                        float an_4 = (TAU * _e2347);
                        float _e2350 = mh(id_4, seed_23, 1730u);
                        float sp_2 = ((8.0 + (27.0 * _e2350)) * _e2291.sz);
                        float _e2358 = mh(id_4, seed_23, 1731u);
                        float vy = ((16.0 + (36.0 * _e2358)) * _e2291.sz);
                        float dr_1 = ((kind_1 == 2u) ? 1.2 : 0.15);
                        float e_18 = ((1.0 - exp((-(dr_1) * _e2291.s))) / dr_1);
                        float g_13 = ((kind_1 == 2u) ? 9.0 : 24.0);
                        vec3 p_36 = (_e2291.P + vec3(((cos(an_4) * sp_2) * e_18), ((1.0 + (vy * e_18)) - ((g_13 * (_e2291.s - e_18)) / dr_1)), ((sin(an_4) * sp_2) * e_18)));
                        if ((p_36.y < (_e2291.P.y - 1.0))) {
                            continue;
                        }
                        vec3 v_13 = ((vec3((cos(an_4) * sp_2), vy, (sin(an_4) * sp_2)) * exp((-(dr_1) * _e2291.s))) - vec3(0.0, ((g_13 * (1.0 - exp((-(dr_1) * _e2291.s)))) / dr_1), 0.0));
                        vec3 _e2430 = ray_seg(rd_20, p_36, (p_36 - (v_13 * 0.03)));
                        float _e2431 = sm_a_1;
                        float _e2433 = sm_t_1;
                        float hid = mix(1.0, _e2431, smoothstep(-2.0, 10.0, (_e2430.y - _e2433)));
                        if ((_e2430.y > (scene_len_8 + 1.0))) {
                            continue;
                        }
                        if ((kind_1 == 0u)) {
                            float w_24 = max(0.16, ((_e2430.y * px_a_8) * 0.75));
                            vec3 _e2452 = col_7;
                            col_7 = (_e2452 + (((((mix(vec3(3.0, 1.4, 0.4), (_e2291.c * 3.0), 0.45) * exp(-(pow((_e2430.x / w_24), 2.0)))) * (0.16 / w_24)) * exp((-(_e2291.s) / 0.6))) * hid) * _e11));
                        } else {
                            float _e2487 = mh(id_4, seed_23, 1732u);
                            float sz_2 = (((kind_1 == 1u) ? 0.75 : 0.45) * (0.5 + _e2487));
                            float w_25 = max((sz_2 * ((kind_1 == 2u) ? (0.3 + (0.7 * abs(sin(((_e2291.s * 9.0) + (an_4 * 3.0)))))) : 1.0)), ((_e2430.y * px_a_8) * 0.6));
                            float cov_2 = ((((1.0 - smoothstep((0.8 * w_25), (1.15 * w_25), _e2430.x)) * min((sz_2 / w_25), 1.0)) * hid) * (1.0 - smoothstep(2.4, 3.2, _e2291.s)));
                            vec3 alb_2 = ((kind_1 == 1u) ? vec3(0.07, 0.05, 0.035) : ((_e2291.c * 0.45) + vec3(0.03)));
                            vec3 _e2546 = col_7;
                            col_7 = mix(_e2546, (alb_2 * ((_e49.sunc * 0.7) + _e49.amb)), (cov_2 * _e11));
                        }
                    }
                }
            }
        }
    }
    if (false) {
        local_208 = (up_e.y > 0.0);
    } else {
        local_208 = true;
    }
    bool _e2568 = local_208;
    if (_e2568) {
        local_209 = (a_36 > 0.0);
    } else {
        local_209 = false;
    }
    bool _e2574 = local_209;
    if (_e2574) {
        local_210 = (a_36 < NL_BITS_T);
    } else {
        local_210 = false;
    }
    bool _e2580 = local_210;
    if (_e2580) {
        local_211 = have;
    } else {
        local_211 = false;
    }
    bool _e2584 = local_211;
    if (_e2584) {
        float _e2588 = _group_0_binding_4_fs.resolution.y;
        float _e2592 = _group_0_binding_4_fs.view_params.w;
        float fpx_2 = (_e2588 / (2.0 * tan((_e2592 * 0.5))));
        vec2 pxy_1 = in_.position.xy;
        two = vec2(up_e.y, (up_e.z - ((up_e.z >= 1024.0) ? 1024.0 : 0.0)));
        if (true) {
            vec2 _e2613 = nl_bits_at(pxy_1, a_36, C_16, rd_20, px_a_8, fpx_2);
            two = _e2613;
        }
        bool loop_init_44 = true;
        while(true) {
            if (!loop_init_44) {
                int _e3130 = n_5;
                n_5 = (_e3130 + 1);
            }
            loop_init_44 = false;
            int _e2616 = n_5;
            if ((_e2616 < 2)) {
            } else {
                break;
            }
            {
                float _e2620 = two.x;
                float _e2622 = two.y;
                int _e2623 = n_5;
                int i_64 = (int((((_e2623 == 1) ? _e2622 : _e2620) + 0.5)) - 1);
                if (!((i_64 < 0))) {
                    int _e2637 = n_5;
                    if ((_e2637 == 1)) {
                        float _e2643 = two.y;
                        float _e2645 = two.x;
                        local_213 = (_e2643 == _e2645);
                    } else {
                        local_213 = false;
                    }
                    bool _e2648 = local_213;
                    local_212 = _e2648;
                } else {
                    local_212 = true;
                }
                bool _e2650 = local_212;
                if (_e2650) {
                    continue;
                }
                NlBit _e2651 = nl_bit(i_64, a_36, C_16);
                if ((_e2651.live <= 0.0)) {
                    continue;
                }
                float dist_4 = length(_e2651.p);
                if (!((dist_4 > scene_len_8))) {
                    local_214 = (dist_4 < 1.0);
                } else {
                    local_214 = true;
                }
                bool _e2664 = local_214;
                if (_e2664) {
                    continue;
                }
                vec3 _e2666 = project_rel(_e2651.p);
                if ((_e2666.z < 0.0)) {
                    continue;
                }
                vec4 _e2673 = _group_0_binding_4_fs.resolution;
                vec2 q0_1 = (_e2666.xy * _e2673.xy);
                vec2 dq_1 = (pxy_1 - q0_1);
                float _e2678 = nl_bit_reach(_e2651, dist_4, fpx_2);
                if ((length(dq_1) > _e2678)) {
                    continue;
                }
                float _e2680 = sm_a_1;
                float _e2681 = sm_t_1;
                float _e2688 = nl_bit_up(_e2651, C_16, me_4, dme_4);
                float hid_1 = (((mix(1.0, _e2680, smoothstep(-5.0, 15.0, (dist_4 - _e2681))) * _e2688) * (1.0 - smoothstep(14.0, NL_BITS_T, a_36))) * _e2651.live);
                if ((hid_1 <= 0.0)) {
                    continue;
                }
                float rad_1 = ((_e2651.s * fpx_2) / dist_4);
                float _e2710 = pl_w(((NL_DB + (NL_DW * uint(i_64))) + 7u));
                if (!((_e2651.kind > 2.5))) {
                    local_215 = (_e2651.kind < 0.5);
                } else {
                    local_215 = true;
                }
                bool _e2721 = local_215;
                if (_e2721) {
                    vec3 _e2727 = project_rel((_e2651.p - (_e2651.v * 0.035)));
                    vec4 _e2731 = _group_0_binding_4_fs.resolution;
                    vec2 ab_6 = ((_e2727.xy * _e2731.xy) - q0_1);
                    float w_26 = clamp((dot(dq_1, ab_6) / max(dot(ab_6, ab_6), 0.0001)), 0.0, 1.0);
                    float e_19 = length((dq_1 - (ab_6 * w_26)));
                    if ((_e2651.kind > 2.5)) {
                        float ws = max((rad_1 * 0.4), 0.75);
                        vec3 _e2751 = col_7;
                        col_7 = (_e2751 + (((((mix(vec3(2.6, 0.8, 0.14), vec3(3.0, 2.0, 1.0), _e2651.live) * exp(-(pow((e_19 / ws), 2.0)))) * min((((rad_1 * 0.4) / ws) + 0.15), 1.0)) * (1.0 - (0.8 * w_26))) * hid_1) * _e11));
                    } else {
                        float r1_1 = max(rad_1, 0.6);
                        float th_5 = atan(dq_1.y, dq_1.x);
                        float lump = ((1.0 + (0.2 * sin((((th_5 * 3.0) + float(i_64)) + (a_36 * _e2710))))) + (0.12 * sin(((th_5 * 5.0) - (a_36 * _e2710)))));
                        float cov_3 = ((clamp((((r1_1 * lump) + 0.5) - e_19), 0.0, 1.0) * min((rad_1 / r1_1), 1.0)) * clamp((r1_1 / max((length(ab_6) * 0.5), r1_1)), 0.0, 1.0));
                        vec3 c_40 = ((vec3(0.016, 0.015, 0.017) * ((_e49.amb * 1.5) + (_e49.sunc * 0.6))) + (((vec3(1.6, 0.3, 0.04) * exp((-(a_36) / 1.6))) * smoothstep(0.3, 1.0, (e_19 / r1_1))) * 0.7));
                        vec3 _e2858 = project_rel((_e2651.p - (_e2651.v * 0.3)));
                        vec4 _e2862 = _group_0_binding_4_fs.resolution;
                        vec2 tl_1 = ((_e2858.xy * _e2862.xy) - q0_1);
                        float v_14 = clamp((dot(dq_1, tl_1) / max(dot(tl_1, tl_1), 0.0001)), 0.0, 1.0);
                        float tw = max((rad_1 * (0.35 + (1.1 * v_14))), 0.9);
                        float te_4 = ((((((exp(-(pow((length((dq_1 - (tl_1 * v_14))) / tw), 2.0))) * (1.0 - v_14)) * smoothstep(0.0, 0.1, v_14)) * smoothstep(0.35, 0.6, _e2651.s)) * hid_1) * _e11) * min(((rad_1 / tw) * 1.6), 1.0));
                        vec3 _e2907 = col_7;
                        col_7 = mix(_e2907, (vec3(0.05, 0.046, 0.045) * ((_e49.amb * 1.4) + (_e49.sunc * 0.5))), ((0.6 * te_4) * smoothstep(0.1, 0.5, (v_14 + (0.3 * sin(float(i_64)))))));
                        vec3 _e2932 = col_7;
                        col_7 = (_e2932 + ((((vec3(2.2, 0.55, 0.07) * te_4) * pow((1.0 - v_14), 3.0)) * exp((-(a_36) / 2.2))) * 0.9));
                        vec3 _e2951 = col_7;
                        col_7 = mix(_e2951, c_40, ((cov_3 * hid_1) * _e11));
                    }
                    continue;
                }
                float r1_2 = max(rad_1, 1.0);
                float sp_3 = ((a_36 * _e2710) + (float(i_64) * 2.4));
                vec2 _e2966 = rot2_((dq_1 / vec2(r1_2)), (sp_3 * 0.43));
                float tilt = cos(sp_3);
                cov_1 = 0.0;
                if ((_e2651.kind < 1.5)) {
                    float edge_4 = (0.12 * sin(((_e2966.x * 7.0) + float(i_64))));
                    float ex = max((abs((_e2966.x + (0.25 * _e2966.y))) - 0.85), ((abs(_e2966.y) - (0.1 + (0.62 * abs(tilt)))) - (edge_4 * 0.6)));
                    cov_1 = clamp((0.5 - (ex * r1_2)), 0.0, 1.0);
                } else {
                    float y_9 = (_e2966.y - ((0.42 * sin(((_e2966.x * 4.4) + sp_3))) * (0.4 + (0.6 * abs(tilt)))));
                    cov_1 = (clamp((0.5 - ((abs(y_9) - 0.17) * r1_2)), 0.0, 1.0) * clamp((0.5 - ((abs(_e2966.x) - 1.5) * r1_2)), 0.0, 1.0));
                }
                int ck = (i_64 % 6);
                pc_1 = vec3(0.55, 0.02, 0.03);
                if ((ck == 1)) {
                    pc_1 = vec3(0.02, 0.3, 0.09);
                } else {
                    if ((ck == 2)) {
                        pc_1 = vec3(0.75, 0.72, 0.68);
                    } else {
                        if ((ck == 3)) {
                            pc_1 = vec3(0.7, 0.42, 0.06);
                        } else {
                            if ((ck == 4)) {
                                pc_1 = vec3(0.6, 0.02, 0.03);
                            } else {
                                if ((ck == 5)) {
                                    pc_1 = vec3(0.05, 0.2, 0.5);
                                }
                            }
                        }
                    }
                }
                if (((i_64 % 3) == 0)) {
                    local_216 = (fract(((_e2966.x * 1.6) + (0.8 * _e2966.y))) > 0.5);
                } else {
                    local_216 = false;
                }
                bool _e3090 = local_216;
                if (_e3090) {
                    pc_1 = vec3(0.72, 0.7, 0.66);
                }
                vec3 _e3095 = pc_1;
                pc_1 = mix(_e3095, vec3(0.6, 0.58, 0.54), (0.75 * smoothstep(0.0, -0.3, tilt)));
                vec3 _e3106 = pc_1;
                vec3 c_41 = (_e3106 * ((_e49.amb * 0.9) + (_e49.sunc * (0.25 + (0.75 * abs(tilt))))));
                vec3 _e3119 = col_7;
                float _e3120 = cov_1;
                col_7 = mix(_e3119, c_41, (((_e3120 * min(((rad_1 / r1_2) * 1.4), 1.0)) * hid_1) * _e11));
            }
        }
    }
    if ((_e6 > NL_HIT)) {
        local_217 = (_e6 < 40.4);
    } else {
        local_217 = false;
    }
    bool _e3140 = local_217;
    if (_e3140) {
        if (false) {
            local_219 = (up_e.z >= 1024.0);
        } else {
            local_219 = true;
        }
        bool _e3150 = local_219;
        local_218 = _e3150;
    } else {
        local_218 = false;
    }
    bool _e3152 = local_218;
    if (_e3152) {
        bool loop_init_45 = true;
        while(true) {
            if (!loop_init_45) {
                int _e3257 = i_45;
                i_45 = (_e3257 + 1);
            }
            loop_init_45 = false;
            int _e3155 = i_45;
            if ((_e3155 < NL_TRAILS)) {
            } else {
                break;
            }
            {
                int _e3160 = i_45;
                uint b_38 = (NL_TRAIL + (NL_TRAIL_W * uint(_e3160)));
                float _e3166 = pl_w((b_38 + 3u));
                if (!((_e3166 <= 0.0))) {
                    local_220 = (_e6 <= _e3166);
                } else {
                    local_220 = true;
                }
                bool _e3174 = local_220;
                if (!(_e3174)) {
                    float _e3180 = pl_w((b_38 + 7u));
                    local_221 = (_e6 > _e3180);
                } else {
                    local_221 = true;
                }
                bool _e3183 = local_221;
                if (_e3183) {
                    continue;
                }
                float s_26 = (_e6 - _e3166);
                vec3 _e3185 = pl_v3_(b_38);
                vec3 _e3189 = pl_v3_((b_38 + 4u));
                vec3 P_7 = (((C_16 + _e3185) + (_e3189 * s_26)) - vec3(0.0, ((13.0 * s_26) * s_26), 0.0));
                float ta_5 = dot(rd_20, P_7);
                float r_33 = length((P_7 - (rd_20 * ta_5)));
                if ((ta_5 > 0.0)) {
                    local_222 = (r_33 < 14.0);
                } else {
                    local_222 = false;
                }
                bool _e3210 = local_222;
                if (_e3210) {
                    float _e3219 = sm_a_1;
                    float _e3220 = sm_t_1;
                    float vis_8 = ((1.0 - smoothstep(0.0, 6.0, ((ta_5 - 3.0) - scene_len_8))) * mix(1.0, _e3219, smoothstep(-24.0, 26.0, (ta_5 - _e3220))));
                    vec3 _e3228 = col_7;
                    col_7 = (_e3228 + ((((vec3(1.9, 0.62, 0.12) * ((0.28 * exp(-(pow((r_33 / 2.4), 2.0)))) + (0.1 * exp((-(r_33) / 3.5))))) * vis_8) * exp((-(s_26) / 5.0))) * _e11));
                }
            }
        }
    }
    if ((sg_1 > 0.0)) {
        vec3 _e3262 = col_7;
        vec2 _e3263 = uv_11;
        float _e3265 = sm_a_1;
        float _e3266 = sm_t_1;
        vec3 _e3267 = nl_twinkle(_e3263, rd_20, stw, sg_1, 4.2, px_a_8, scene_len_8, _e3265, _e3266);
        col_7 = (_e3262 + ((_e3267 * _e11) * fade_1));
        if ((a_36 > 11.8)) {
            local_223 = (a_36 < 18.0);
        } else {
            local_223 = false;
        }
        bool _e3278 = local_223;
        if (_e3278) {
            qa_5 = stw;
            bool loop_init_46 = true;
            while(true) {
                if (!loop_init_46) {
                    int _e3343 = i_46;
                    i_46 = (_e3343 + 1);
                }
                loop_init_46 = false;
                int _e3284 = i_46;
                if ((_e3284 < 8)) {
                } else {
                    break;
                }
                {
                    int _e3287 = i_46;
                    vec3 _e3292 = nl_star((a_36 - (0.07 * float(_e3287))), out_3, _e33);
                    vec3 qb_6 = (Cb + _e3292);
                    vec3 _e3294 = qa_5;
                    vec3 _e3295 = ray_seg(rd_20, _e3294, qb_6);
                    int _e3296 = i_46;
                    float w_27 = max((1.5 - (0.15 * float(_e3296))), (_e3295.y * px_a_8));
                    float _e3305 = sm_a_1;
                    float _e3307 = sm_t_1;
                    float vis_9 = (mix(1.0, _e3305, smoothstep(5.0, 40.0, (_e3295.y - _e3307))) * step(_e3295.y, scene_len_8));
                    float _e3317 = g_2;
                    int _e3324 = i_46;
                    vec3 _e3333 = qa_5;
                    g_2 = max(_e3317, (((exp(-(pow((_e3295.x / w_27), 2.0))) * pow((1.0 - (float(_e3324) / 8.0)), 2.0)) * min((length((qb_6 - _e3333)) / 3.0), 1.0)) * vis_9));
                    qa_5 = qb_6;
                }
            }
            vec3 _e3346 = col_7;
            float _e3351 = g_2;
            col_7 = (_e3346 + ((((vec3(1.5, 0.8, 0.26) * _e3351) * sg_1) * _e11) * fade_1));
        }
    }
    if ((_e6 > 40.85)) {
        local_224 = (_e6 < 42.85);
    } else {
        local_224 = false;
    }
    bool _e3364 = local_224;
    if (_e3364) {
        float in0_2 = (smoothstep(40.85, 41.649998, _e6) * (1.0 - smoothstep(0.0, 0.5, (_e6 - NL_GLINT))));
        float t9_ = min(_e6, NL_GLINT);
        float back_1 = (0.75 * (1.0 - smoothstep(-0.25, 0.45, (_e6 - NL_GLINT))));
        vec3 _e3390 = pl_v3_(NL_STARW);
        qa_6 = (_e3390 + C_16);
        vec3 lead_2 = qa_6;
        bool loop_init_47 = true;
        while(true) {
            if (!loop_init_47) {
                int _e3434 = i_47;
                i_47 = (_e3434 + 1);
            }
            loop_init_47 = false;
            int _e3396 = i_47;
            if ((_e3396 < 7)) {
            } else {
                break;
            }
            {
                int _e3399 = i_47;
                float v_15 = (float(_e3399) / 6.0);
                vec3 _e3405 = nl_way((t9_ - (back_1 * v_15)));
                vec3 _e3406 = nl_way(t9_);
                vec3 qb_7 = ((_e3405 - _e3406) + lead_2);
                vec3 _e3409 = qa_6;
                vec3 _e3410 = ray_seg(rd_20, _e3409, qb_7);
                float w_28 = max(0.5, ((_e3410.y * px_a_8) * 0.8));
                float _e3417 = g_3;
                g_3 = max(_e3417, (exp(-(pow((_e3410.x / w_28), 2.0))) * pow(((1.0 - v_15) + (_e3410.z / 6.0)), 2.0)));
                qa_6 = qb_7;
            }
        }
        vec3 _e3437 = col_7;
        float _e3442 = g_3;
        if (!(_e153)) {
            local_225 = (scene_len_8 > (0.6 * length(lead_2)));
        } else {
            local_225 = true;
        }
        bool _e3457 = local_225;
        col_7 = (_e3437 + ((((((vec3(1.0, 0.8, 0.5) * _e3442) * in0_2) * 0.8) * _e11) * fade_1) * (_e3457 ? 1.0 : 0.0)));
    }
    float _e3464 = pl_w(75u);
    if (!((_e3464 > 0.0))) {
        if ((_e6 > NL_GLINT)) {
            local_227 = (_e6 < 44.75);
        } else {
            local_227 = false;
        }
        bool _e3477 = local_227;
        local_226 = _e3477;
    } else {
        local_226 = true;
    }
    bool _e3479 = local_226;
    if (_e3479) {
        vec3 _e3480 = col_7;
        vec2 _e3481 = uv_11;
        vec3 _e3483 = pl_v3_(NL_STARW);
        vec3 _e3485 = nl_glint(_e3481, rd_20, (_e3483 + C_16), _e3464, _e6, seed_23);
        if (!(_e153)) {
            vec3 _e3492 = pl_v3_(NL_STARW);
            local_228 = (scene_len_8 > (0.6 * length((_e3492 + C_16))));
        } else {
            local_228 = true;
        }
        bool _e3499 = local_228;
        col_7 = (_e3480 + (((_e3485 * _e11) * fade_1) * (_e3499 ? 1.0 : 0.0)));
    }
    if ((a_36 > 1.2)) {
        local_229 = (a_36 < 17.0);
    } else {
        local_229 = false;
    }
    bool _e3512 = local_229;
    if (_e3512) {
        float _e3515 = sm_t_1;
        local_230 = (_e3515 < 50000.0);
    } else {
        local_230 = false;
    }
    bool _e3519 = local_230;
    if (_e3519) {
        float _e3522 = sm_a_1;
        local_231 = (_e3522 < 0.6);
    } else {
        local_231 = false;
    }
    bool _e3526 = local_231;
    if (_e3526) {
        float _e3527 = sm_t_1;
        vec3 gp_1 = ((rd_20 * _e3527) - Cb);
        float _e3530 = sm_t_1;
        float cs_2 = max(3.2, ((_e3530 * px_a_8) * 7.0));
        vec3 gc = floor((gp_1 / vec3(cs_2)));
        uvec3 gu = uvec3(ivec3(gc));
        uint slot_2 = uint(floor((_e6 * 14.0)));
        uint _e3551 = pcg((gu.z + (slot_2 * 7u)));
        uint _e3553 = pcg((gu.y ^ _e3551));
        uint _e3555 = pcg((gu.x ^ _e3553));
        if (((_e3555 & 127u) == 0u)) {
            vec3 gq = ((((((vec3(float(((_e3555 >> 7u) & 255u)), float(((_e3555 >> 15u) & 255u)), float(((_e3555 >> 23u) & 255u))) / vec3(255.0)) * 0.6) + vec3(0.2)) + gc) * cs_2) + Cb);
            vec3 _e3587 = project_rel(gq);
            vec2 _e3589 = uv_11;
            vec4 _e3593 = _group_0_binding_4_fs.resolution;
            float e_20 = length(((_e3587.xy - _e3589) * _e3593.xy));
            vec3 _e3597 = col_7;
            float _e3614 = sm_a_1;
            col_7 = (_e3597 + ((((((vec3(0.9, 0.97, 1.08) * exp(((-(e_20) * e_20) / 1.6))) * (0.35 + (1.5 * _e49.day))) * (1.0 - _e3614)) * smoothstep(1.2, 3.0, a_36)) * (1.0 - smoothstep(12.0, 17.0, a_36))) * _e11));
        }
    }
    vec2 _e3630 = nl_snow(rd_20, C_16, _e6, scene_len_8, px_a_8);
    vec3 _e3631 = col_7;
    col_7 = mix(_e3631, (vec3(0.8, 0.84, 0.9) * (((_e49.amb * 1.1) + (_e49.sunc * 0.35)) + vec3(0.05))), ((_e3630.x * 0.85) * _e11));
    vec3 _e3652 = col_7;
    col_7 = mix(_e3652, vec3(0.05, 0.048, 0.047), ((_e3630.y * 0.7) * _e11));
    if ((a_36 > 0.0)) {
        local_232 = (a_36 < 14.0);
    } else {
        local_232 = false;
    }
    bool _e3669 = local_232;
    if (_e3669) {
        float rc_2 = length(C_16.xz);
        float tau_3 = (a_36 - (rc_2 / NL_V));
        if ((tau_3 > -0.1)) {
            local_233 = (rc_2 > 80.0);
        } else {
            local_233 = false;
        }
        bool _e3682 = local_233;
        if (_e3682) {
            float _e3685 = pl_gref(rc_2, me_4, C_16, dme_4);
            vec2 _e3686 = pl_land(-(C_16.xz), _e3685);
            float hc2_ = (-(C_16.y) - _e3686.x);
            float there_1 = ((((smoothstep(60.0, 10.0, hc2_) * smoothstep(5000.0, 2000.0, rc_2)) * smoothstep(80.0, 180.0, rc_2)) * _e11) * fade_1);
            float E = (((smoothstep(-0.08, 0.05, tau_3) * ((0.6 * exp((-(tau_3) / 0.7))) + (0.4 * exp((-(tau_3) / 2.8))))) * there_1) * (1.0 - (0.55 * _e3686.y)));
            if ((E > 0.002)) {
                vec3 dust_c = (vec3(0.8, 0.87, 0.97) * ((_e49.sunc * 0.55) + (_e49.amb * 0.8)));
                vec3 _e3742 = col_7;
                float lum_2 = dot(_e3742, vec3(0.2126, 0.7152, 0.0722));
                vec3 _e3748 = col_7;
                col_7 = mix(_e3748, mix(vec3(lum_2), dust_c, 0.5), (0.22 * E));
                vec3 _e3755 = col_7;
                col_7 = (_e3755 * mix(vec3(1.0), vec3(0.94, 1.0, 1.08), E));
                vec2 _e3765 = pl_px;
                float _e3769 = _group_0_binding_4_fs.resolution.y;
                float _e3776 = nl_noise3_(vec3((_e3765 / vec2((0.15 * _e3769))), 3.1));
                vec2 _e3780 = pl_px;
                float _e3784 = _group_0_binding_4_fs.resolution.y;
                float _e3791 = nl_noise3_(vec3((_e3780 / vec2((0.07 * _e3784))), 7.7));
                float film = ((_e3776 * 0.8) + (_e3791 * 0.2));
                vec3 _e3795 = col_7;
                col_7 = mix(_e3795, dust_c, ((0.12 * E) * smoothstep(0.35, 0.95, film)));
            }
            if ((there_1 > 0.0)) {
                local_234 = (tau_3 > 0.2);
            } else {
                local_234 = false;
            }
            bool _e3810 = local_234;
            if (_e3810) {
                vec4 _e3813 = _group_0_binding_4_fs.resolution;
                vec2 res = _e3813.xy;
                bool loop_init_48 = true;
                while(true) {
                    if (!loop_init_48) {
                        uint _e3910 = i_48;
                        i_48 = (_e3910 + 1u);
                    }
                    loop_init_48 = false;
                    uint _e3819 = i_48;
                    if ((_e3819 < 11u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e3824 = i_48;
                        float _e3826 = mh(_e3824, seed_23, 976u);
                        float age_7 = ((tau_3 - 0.25) - (1.2 * _e3826));
                        if ((age_7 <= 0.0)) {
                            continue;
                        }
                        uint _e3832 = i_48;
                        float _e3834 = mh(_e3832, seed_23, 977u);
                        uint _e3839 = i_48;
                        float _e3841 = mh(_e3839, seed_23, 978u);
                        vec2 c_42 = (vec2((0.03 + (0.94 * _e3834)), (0.02 + (0.45 * pow(_e3841, 1.3)))) * res);
                        uint _e3850 = i_48;
                        float _e3852 = mh(_e3850, seed_23, 979u);
                        float r_34 = ((0.01 + (0.024 * _e3852)) * res.y);
                        vec2 _e3860 = pl_px;
                        vec2 dj = (_e3860 - c_42);
                        if ((dot(dj, dj) > ((3.0 * r_34) * r_34))) {
                            continue;
                        }
                        uint _e3874 = i_48;
                        float q_36 = ((length(dj) / r_34) * (1.0 + (0.06 * sin(((3.0 * atan(dj.y, dj.x)) + float(_e3874))))));
                        float life = (smoothstep(0.0, 0.1, age_7) * (1.0 - smoothstep(4.0, 9.0, age_7)));
                        float _e3892 = keep;
                        uint _e3898 = i_48;
                        float _e3900 = mh(_e3898, seed_23, 999u);
                        keep = (_e3892 * (1.0 - (((1.0 - smoothstep(0.3, 1.38, q_36)) * (0.12 + (0.28 * _e3900))) * life)));
                    }
                }
                vec3 muck = (vec3(0.86, 0.92, 1.0) * ((_e49.sunc * 0.45) + (_e49.amb * 0.9)));
                vec3 _e3925 = col_7;
                vec3 _e3926 = col_7;
                float _e3927 = keep;
                float _e3929 = keep;
                col_7 = mix(_e3925, ((_e3926 * _e3927) + ((muck * (1.0 - _e3929)) * 0.7)), there_1);
            }
        }
    }
    float af = (a_36 - (length(Pb_1) / NL_V));
    if ((a_36 > 0.0)) {
        local_235 = (af > 0.0);
    } else {
        local_235 = false;
    }
    bool _e3948 = local_235;
    if (_e3948) {
        local_236 = (af < NL_THAW);
    } else {
        local_236 = false;
    }
    bool _e3954 = local_236;
    if (_e3954) {
        vec2 _e3955 = uv_11;
        vec3 _e3956 = nl_frost(_e3955);
        float u_39 = clamp((af / NL_COLD), 0.0, 1.0);
        uint bits = uint((_e3956.z + 0.5));
        uint shade_1 = (bits & 3u);
        float own_1 = fract((sin(dot(_e3956.xy, vec2(12.99, 78.23))) * 43758.5));
        vec2 _e3975 = uv_11;
        vec2 e_21 = (abs((_e3975 - vec2(0.5))) * 2.0);
        float out2_ = pow((pow(e_21.x, 3.0) + pow(e_21.y, 3.0)), 0.33333334);
        float gone_1 = smoothstep(NL_HOLD, NL_THAW, af);
        float mist = (((((smoothstep(0.72, 1.36, out2_) * u_39) * u_39) * (3.0 - (2.0 * u_39))) * (1.0 - gone_1)) * _e11);
        float lit_3 = (((0.46 + (0.48 * _e49.day)) + (0.5 * dot(_e49.skyl, vec3(0.33)))) + (0.5 * exp((-(af) / 0.5))));
        vec3 _e4027 = col_7;
        col_7 = mix(_e4027, ((vec3(0.42, 0.62, 0.86) * lit_3) * 0.62), (0.2 * mist));
        if ((shade_1 > 0u)) {
            float since_2 = (((u_39 * (1.25 - (0.25 * u_39))) * 67.0) - float((bits >> 2u)));
            float on_9 = smoothstep(0.0, 5.0, since_2);
            float new = (on_9 * exp((-(max(since_2, 0.0)) / 9.0)));
            float off_9 = (NL_HOLD + (6.4 * clamp((((1.0 - ((float((bits >> 2u)) / 63.0) * 0.75)) - (0.25 * own_1)) + (0.06 * (float(shade_1) - 2.0))), 0.0, 1.0)));
            float keep_1 = ((1.0 - smoothstep(off_9, (off_9 + 1.6), af)) * _e11);
            if ((shade_1 == 2u)) {
                c_22 = vec3(0.36, 0.72, 0.94);
                al = 0.18;
            } else {
                if ((shade_1 == 3u)) {
                    c_22 = vec3(0.8, 0.94, 1.0);
                    al = 0.31;
                }
            }
            float gl = (pow(max(sin(((_e6 * (5.0 + (4.0 * own_1))) + (own_1 * 300.0))), 0.0), 24.0) * step(0.9, own_1));
            vec3 _e4127 = c_22;
            c_22 = (((_e4127 * (0.92 + (0.16 * own_1))) * lit_3) + ((vec3(0.55, 0.75, 0.9) * ((0.4 * new) + (0.6 * gl))) * lit_3));
            vec3 _e4146 = col_7;
            vec3 _e4147 = c_22;
            float _e4148 = al;
            col_7 = mix(_e4146, _e4147, ((_e4148 * on_9) * keep_1));
        }
    }
    if ((a_36 > 0.0)) {
        local_237 = (a_36 < 4.0);
    } else {
        local_237 = false;
    }
    bool _e4159 = local_237;
    if (_e4159) {
        if (_e53) {
            vec3 _e4160 = col_7;
            col_7 = mix(_e4160, vec3(1.0, 0.86, 0.7), (((0.3 * smoothstep(0.0, 0.45, a_36)) * exp((-(max((a_36 - 0.45), 0.0)) / 0.7))) * _e11));
        } else {
            float wo = ((0.8 * (1.0 - exp((-(a_36) / 0.03)))) * exp((-(a_36) / 0.13)));
            vec3 _e4194 = col_7;
            col_7 = (_e4194 * (1.0 + ((0.4 * exp((-(a_36) / 0.22))) * _e11)));
            float ow = (smoothstep(0.04, 0.14, a_36) * (1.0 - smoothstep(0.3, 0.7, a_36)));
            vec3 _e4214 = col_7;
            vec3 _e4215 = col_7;
            col_7 = mix(_e4214, ((_e4215 * vec3(0.92, 1.04, 1.28)) + vec3(0.05, 0.09, 0.16)), ((ow * _e11) * 0.7));
            vec3 _e4230 = col_7;
            col_7 = mix(_e4230, vec3(1.35, 1.24, 1.08), (wo * _e11));
            vec3 _e4237 = col_7;
            vec2 _e4238 = uv_11;
            vec3 _e4239 = nl_flare(_e4238, Pb_1, a_36);
            col_7 = (_e4237 + (_e4239 * _e11));
        }
    }
    vec3 _e4242 = col_7;
    vec3 _e4246 = linear_to_srgb(max(_e4242, vec3(0.0)));
    float _e4247 = capture();
    if ((_e4247 > 2.5)) {
        vec2 _e4251 = pl_px;
        vec2 sp_4 = floor(_e4251);
        float chk = fract(((sp_4.x + sp_4.y) * 0.5));
        float ycc_y = ((_e4246.y * 0.5) + ((_e4246.x + _e4246.z) * 0.25));
        float ycc_co = (_e4246.x - _e4246.z);
        float ycc_cg = (_e4246.y - ((_e4246.x + _e4246.z) * 0.5));
        return PlOut(vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0), vec4(0.0));
    }
    return PlOut(vec4(_e4246, 1.0), vec4(0.0));
}

StageIn pl_jolt(StageIn in_1) {
    float hit_3 = 0.0;
    float shud = 0.0;
    float roll = 0.0;
    vec2 ring = vec2(0.0);
    bool local_238 = false;
    bool local_239 = false;
    int i_49 = 0;
    bool local_240 = false;
    StageIn o_10 = StageIn(vec4(0.0), vec2(0.0));
    pl_px = in_1.position.xy;
    vec4 _e7 = _group_0_binding_4_fs.mod_params[3];
    vec3 me_5 = _e7.xyz;
    vec2 _e9 = anchor_xz();
    float _e11 = block_y();
    vec2 _e14 = anchor_xz();
    vec3 C_17 = vec3(_e9.x, (_e11 + 1.0), _e14.y);
    float _e17 = intensity_v();
    if ((_e17 <= 0.0)) {
        return in_1;
    }
    float _e20 = now();
    float dist_5 = length((me_5 - C_17));
    float s_27 = ((_e20 - NL_HIT) - (dist_5 / NL_V));
    if ((s_27 > 0.0)) {
        local_238 = (s_27 < 9.0);
    } else {
        local_238 = false;
    }
    bool _e44 = local_238;
    if (_e44) {
        float g_14 = clamp((1.6 / (1.0 + (dist_5 / 420.0))), 0.2, 1.0);
        hit_3 = (((0.028 * g_14) * exp((-(s_27) / 0.3))) * smoothstep(0.0, 0.02, s_27));
        shud = (((0.006 * g_14) * exp((-(s_27) / 2.4))) * smoothstep(0.1, 0.5, s_27));
        roll = ((((0.016 * g_14) * exp((-(s_27) / 0.4))) * sin(((s_27 * 37.0) + 0.9))) + (((0.003 * g_14) * exp((-(s_27) / 2.4))) * sin((s_27 * 11.0))));
    }
    if ((_e20 > 10.0)) {
        local_239 = (_e20 < 24.5);
    } else {
        local_239 = false;
    }
    bool _e108 = local_239;
    if (_e108) {
        bool loop_init_49 = true;
        while(true) {
            if (!loop_init_49) {
                int _e168 = i_49;
                i_49 = (_e168 + 1);
            }
            loop_init_49 = false;
            int _e111 = i_49;
            if ((_e111 < NL_DUD)) {
            } else {
                break;
            }
            {
                int _e116 = i_49;
                uint b_39 = (NL_THR + (5u * uint(_e116)));
                float _e123 = pl_w((b_39 + 2u));
                float _e126 = pl_w((b_39 + 3u));
                float e_22 = length(((me_5 - C_17) - vec3(_e123, 0.0, _e126)));
                float _e133 = pl_w((b_39 + 1u));
                float u_40 = ((_e20 - _e133) - (e_22 / NL_V));
                if ((u_40 > 0.0)) {
                    local_240 = (u_40 < 1.4);
                } else {
                    local_240 = false;
                }
                bool _e145 = local_240;
                if (_e145) {
                    float _e146 = hit_3;
                    hit_3 = (_e146 + (((0.0085 * clamp((1.3 / (1.0 + (e_22 / 90.0))), 0.0, 1.0)) * exp((-(u_40) / 0.2))) * smoothstep(0.0, 0.02, u_40)));
                }
            }
        }
    }
    float _e171 = hit_3;
    float _e172 = shud;
    if (((_e171 + _e172) <= 1e-5)) {
        return in_1;
    }
    ring = vec2(((0.65 * sin(((_e20 * 47.0) + 0.6))) + (0.35 * sin(((_e20 * 83.0) + 2.1)))), ((0.65 * cos(((_e20 * 41.0) + 1.3))) + (0.35 * sin(((_e20 * 71.0) + 0.4)))));
    vec2 sh_3 = vec2((((0.55 * sin(((_e20 * 17.0) + 0.3))) + (0.3 * sin(((_e20 * 29.0) + 1.9)))) + (0.15 * sin((_e20 * 53.0)))), (((0.55 * cos(((_e20 * 15.0) + 2.2))) + (0.3 * sin(((_e20 * 31.0) + 0.7)))) + (0.15 * cos((_e20 * 59.0)))));
    vec2 _e250 = ring;
    float _e251 = hit_3;
    float _e253 = shud;
    vec2 off_10 = ((_e250 * _e251) + (sh_3 * _e253));
    vec4 _e258 = _group_0_binding_4_fs.resolution;
    vec2 res_1 = _e258.xy;
    float asp = (res_1.x / res_1.y);
    float _e263 = hit_3;
    float _e264 = shud;
    float _e270 = roll;
    float zoom = ((1.0 + (2.2 * (_e263 + _e264))) + ((1.1 * abs(_e270)) * asp));
    float _e285 = roll;
    vec2 _e286 = rot2_((((in_1.uv - vec2(0.5)) * vec2(asp, 1.0)) / vec2(zoom)), _e285);
    vec2 q_37 = (_e286 + off_10);
    o_10 = in_1;
    o_10.uv = clamp(((q_37 / vec2(asp, 1.0)) + vec2(0.5)), vec2(0.0), vec2(1.0));
    vec2 _e303 = o_10.uv;
    o_10.position = vec4((_e303 * res_1), in_1.position.zw);
    StageIn _e308 = o_10;
    return _e308;
}

void main() {
    StageIn in0_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    StageIn _e3 = pl_jolt(in0_);
    PlOut _e14 = naughty(_e3, 0u, vec4(0.0, 0.0, 0.0, 1.0), vec3(60000.0, 1.0, 0.0));
    _fs2p_location0 = _e14.c;
    return;
}

