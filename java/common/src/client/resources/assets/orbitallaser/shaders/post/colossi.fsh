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
struct ClInst {
    mat3x3 r;
    vec3 p;
    float s;
    uint mesh;
    uint kind;
    uint g;
    vec3 c;
    float rad;
};
struct ClP {
    float fu;
    float kn;
    float dy;
    float dz;
    float pyaw;
    float ppitch;
    float proll;
    float syaw;
    float spitch;
    float sroll;
    float hyaw;
    float hpitch;
    vec3 hb;
    vec3 hu;
    vec3 he;
    float sl;
    float hold;
    float px;
    vec3 lf;
    vec3 rf;
    float act;
    float arc;
};
struct ClH {
    vec3 b;
    float th;
    float ps;
    float sl;
};
struct Xf {
    mat3x3 r;
    vec3 t;
};
struct ClLeg {
    Xf thigh;
    Xf shin;
    Xf foot;
};
struct ClArm {
    Xf upper;
    Xf fore;
};
struct ClCut {
    float d;
    float hot;
    float sweep;
};
struct ClHit {
    float t;
    uint tri;
    vec2 uv;
};
struct ClSurf {
    vec3 n;
    vec3 ng;
    vec3 col;
    float glow;
    float ao;
};
struct ClFr {
    float c;
    float nr;
    float x;
    float ring;
    float p;
    float p2_;
    float ramp;
    float dj;
};
struct ClM {
    vec2 o;
    vec2 ax;
    vec2 az;
    vec3 f[4];
    float gr;
    float sc;
    float gy;
    uint seed;
    vec2 hc;
    vec2 sq;
    vec2 hs;
    float slam;
    vec2 o2_;
    float r2_;
    float cut;
    float real;
    uint g;
    float sy;
};
struct ClCol {
    float H;
    float Rh;
    float rb;
    float rs;
    float sk;
    float top;
    float R;
    float gone;
    float tt;
};
struct ClOut {
    vec4 c;
    vec4 e;
};
struct ClBs {
    mat3x3 hr;
    vec3 hp;
    float hs;
    vec3 w[2];
    vec3 e[2];
    vec3 s[2];
};
struct ClPc {
    vec3 p;
    mat3x3 r0_;
    vec3 sax;
    float an;
    vec3 e;
    float v;
    float age;
    float tl;
    vec3 vel;
    float L;
    uint mesh;
};
struct ClCuts {
    vec4 q[4];
    vec4 out_;
};
struct ClVx {
    float t;
    vec3 n;
};
struct ClDb {
    vec3 n;
    float t;
    float heat;
    vec3 lp;
    vec3 col;
    float fr;
    float a;
    float dust;
    float v;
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
const uint CL_MESH = 16u;
const uint CL_RIG = 448u;
const uint CL_RIGS = 96u;
const uint CL_INST = 640u;
const uint CL_REC = 64u;
const float CL_SETTLE = 24.3;
const vec3 CL_FRONT = vec3(1.0, 0.0, 5.3);
const uint CL_NG = 5u;
const uint CL_NB = 13u;
const uint CL_NP = 14u;
const float CL_BIG = 1e30;
const float CL_HIT = 20.0;
const float CL_K = 4.4;
const float CL_WAVE = 240.0;
const float CL_SWEEP = 4.5;
const float CL_RISE = 6.5;
const float CL_CHARGE = 20.9;
const float CL_BURST = 22.4;
const float CL_CRATER = 158.40001;
const float CL_RELAX1_ = 24.9;
const float CL_BURY = 9.0;
const float CL_HL = 25.0;
const uint CL_HV_COL = 1008u;
const float CL_T2_ = 18.0;
const float CL_FR_N = 9.0;
const float CL_FR_RING = 3.6;
const vec2 CL_PL_WIND = vec2(0.62, 0.31);
const uint CL_DBN = 40u;
const float CL_DBG = 28.0;
const int CL_DBV = 4;
const uint CL_PC_PORT = 258048u;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

vec2 cl_px = vec2(0.0);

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

float depth_at(vec2 uv) {
    float _e4 = textureLod(_group_0_binding_1_fs, orbTopDown(uv), 0.0).r;
    return _e4;
}

bool is_sky(float depth) {
    return (depth <= 0.0);
}

float linear_depth(float depth_1) {
    float n_12 = _group_0_binding_4_fs.view_params.x;
    float f_10 = _group_0_binding_4_fs.view_params.y;
    return ((n_12 * f_10) / ((depth_1 * (f_10 - n_12)) + n_12));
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
    vec3 hi_2 = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi_2, lo_1, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_2 = (c_2 * 12.92);
    vec3 hi_3 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_3, lo_2, lessThanEqual(c_2, vec3(0.0031308)));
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
    int i_29 = int((_e5 + 0.5));
    if ((i_29 <= 0)) {
        return c_3;
    }
    switch(i_29) {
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
    vec2 i_30 = floor(p_2);
    vec2 f_11 = fract(p_2);
    vec2 u_10 = ((f_11 * f_11) * (vec2(3.0) - (2.0 * f_11)));
    float _e10 = hash21_(i_30);
    float _e15 = hash21_((i_30 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_30 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_30 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_10.x), mix(_e20, _e25, u_10.x), u_10.y);
}

float fbm(vec2 p_3) {
    vec2 o_22 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_22);
    vec2 q2_ = ((q1_ * 2.03) + o_22);
    vec2 q3_ = ((q2_ * 2.03) + o_22);
    vec2 q4_ = ((q3_ * 2.03) + o_22);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_31 = floor(p_4);
    vec3 f_12 = fract(p_4);
    vec3 u_11 = ((f_12 * f_12) * (vec3(3.0) - (2.0 * f_12)));
    float _e10 = hash31_(i_31);
    float _e16 = hash31_((i_31 + vec3(1.0, 0.0, 0.0)));
    float a_18 = mix(_e10, _e16, u_11.x);
    float _e24 = hash31_((i_31 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_31 + vec3(1.0, 1.0, 0.0)));
    float b_14 = mix(_e24, _e30, u_11.x);
    float _e38 = hash31_((i_31 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_31 + vec3(1.0, 0.0, 1.0)));
    float c_31 = mix(_e38, _e44, u_11.x);
    float _e52 = hash31_((i_31 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_31 + vec3(1.0, 1.0, 1.0)));
    float d_12 = mix(_e52, _e58, u_11.x);
    return mix(mix(a_18, b_14, u_11.y), mix(c_31, d_12, u_11.y), u_11.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_12 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_10 = ((q_12 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_12);
    float _e22 = vnoise3_(r_10);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_13 = ((x * 747796405u) + 2891336453u);
    uint w_10 = (((s_13 >> ((s_13 >> 28u) + 4u)) ^ s_13) * 277803737u);
    return ((w_10 >> 22u) ^ w_10);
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
    vec2 i_32 = floor(p_8);
    vec2 f_13 = fract(p_8);
    vec2 u_12 = ((f_13 * f_13) * (vec2(3.0) - (2.0 * f_13)));
    float _e10 = fh21_(i_32);
    float _e15 = fh21_((i_32 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_32 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_32 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_12.x), mix(_e22, _e27, u_12.x), u_12.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_33 = floor(p_10);
    vec3 f_14 = fract(p_10);
    vec3 u_13 = ((f_14 * f_14) * (vec3(3.0) - (2.0 * f_14)));
    float _e10 = fh31_(i_33);
    float _e16 = fh31_((i_33 + vec3(1.0, 0.0, 0.0)));
    float a_19 = mix(_e10, _e16, u_13.x);
    float _e24 = fh31_((i_33 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_33 + vec3(1.0, 1.0, 0.0)));
    float b_15 = mix(_e24, _e30, u_13.x);
    float _e38 = fh31_((i_33 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_33 + vec3(1.0, 0.0, 1.0)));
    float c_32 = mix(_e38, _e44, u_13.x);
    float _e52 = fh31_((i_33 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_33 + vec3(1.0, 1.0, 1.0)));
    float d_13 = mix(_e52, _e58, u_13.x);
    return mix(mix(a_19, b_15, u_13.y), mix(c_32, d_13, u_13.y), u_13.z);
}

float ffbm3_(vec3 p_11) {
    float _e1 = fvnoise3_(p_11);
    float _e11 = fvnoise3_(((p_11 * 2.07) + vec3(5.1, 1.3, 7.7)));
    return ((0.62 * _e1) + (0.38 * _e11));
}

vec3 lava_ramp(float x_1) {
    vec3 c_4 = vec3(0.0);
    float h_4 = clamp(x_1, 0.0, 1.0);
    c_4 = mix(vec3(0.02, 0.0, 0.0), vec3(0.7, 0.05, 0.0), smoothstep(0.0, 0.3, h_4));
    vec3 _e15 = c_4;
    c_4 = mix(_e15, vec3(1.0, 0.38, 0.02), smoothstep(0.25, 0.55, h_4));
    vec3 _e24 = c_4;
    c_4 = mix(_e24, vec3(1.0, 0.85, 0.35), smoothstep(0.5, 0.8, h_4));
    vec3 _e33 = c_4;
    c_4 = mix(_e33, vec3(1.0, 1.0, 1.0), smoothstep(0.8, 1.0, h_4));
    vec3 _e42 = c_4;
    return _e42;
}

vec3 gold_ramp(float x_2) {
    vec3 c_5 = vec3(0.0);
    float h_5 = clamp(x_2, 0.0, 1.0);
    c_5 = mix(vec3(0.12, 0.05, 0.0), vec3(0.85, 0.45, 0.05), smoothstep(0.0, 0.3, h_5));
    vec3 _e15 = c_5;
    c_5 = mix(_e15, vec3(1.0, 0.82, 0.3), smoothstep(0.25, 0.6, h_5));
    vec3 _e24 = c_5;
    c_5 = mix(_e24, vec3(1.0, 0.98, 0.9), smoothstep(0.6, 1.0, h_5));
    vec3 _e33 = c_5;
    return _e33;
}

vec3 plasma_ramp(float x_3) {
    vec3 c_6 = vec3(0.0);
    float h_6 = clamp(x_3, 0.0, 1.0);
    c_6 = mix(vec3(0.0), vec3(0.35, 0.08, 0.6), smoothstep(0.05, 0.3, h_6));
    vec3 _e13 = c_6;
    c_6 = mix(_e13, vec3(0.3, 0.6, 2.2), smoothstep(0.25, 0.55, h_6));
    vec3 _e22 = c_6;
    c_6 = mix(_e22, vec3(1.2, 2.0, 3.0), smoothstep(0.5, 0.8, h_6));
    vec3 _e31 = c_6;
    c_6 = mix(_e31, vec3(4.0, 4.0, 4.2), smoothstep(0.8, 1.0, h_6));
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
    float c_33 = cos(_e0);
    float s_14 = sin(_e0);
    return vec4(c_33, s_14, -(s_14), c_33);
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
    float len_1 = max(length(ab), 0.0001);
    vec2 dir_1 = (ab / vec2(len_1));
    vec2 nrm_1 = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_14 = clamp((dot(ap, dir_1) / len_1), 0.0, 1.0);
    float _e23 = bolt_disp(len_1, u_14, seed_1, tq_1);
    float off_1 = (dot(ap, nrm_1) - _e23);
    float along = (dot(ap, dir_1) - (u_14 * len_1));
    float d_14 = length(vec2(off_1, along));
    float w_11 = (wid * (1.0 - (0.75 * u_14)));
    float core_1 = exp(-(pow((d_14 / w_11), 2.0)));
    float g_32 = (1.0 / (1.0 + pow((d_14 / (w_11 * 3.0)), 2.0)));
    return vec3(core_1, (g_32 * g_32), u_14);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_15 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_15 = length((p_14 - (a_2 + (ab_1 * u_15))));
    float ww = (w * (1.0 - (0.65 * u_15)));
    return vec2(exp(-(pow((d_15 / ww), 2.0))), (1.0 / (1.0 + pow((d_15 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_20 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_16 = ((r * cos(a_20)) - (R * 0.5));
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
    vec3 q_15 = (d_2 * 140.0);
    vec3 f_15 = (fract(q_15) - vec3(0.5));
    float _e11 = fh31_((floor(q_15) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_15, f_15)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_2 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze_2);
}

vec3 disk_ramp(float x_5) {
    vec3 c_8 = vec3(0.0);
    float h_7 = clamp(x_5, 0.0, 1.0);
    c_8 = mix(vec3(0.0), vec3(0.7, 0.07, 0.02), smoothstep(0.0, 0.25, h_7));
    vec3 _e13 = c_8;
    c_8 = mix(_e13, vec3(2.4, 0.75, 0.12), smoothstep(0.2, 0.5, h_7));
    vec3 _e22 = c_8;
    c_8 = mix(_e22, vec3(3.4, 2.5, 1.35), smoothstep(0.45, 0.75, h_7));
    vec3 _e31 = c_8;
    c_8 = mix(_e31, vec3(3.2, 3.6, 5.0), smoothstep(0.75, 1.0, h_7));
    vec3 _e40 = c_8;
    return _e40;
}

vec3 bh_scene(vec2 uvs, vec3 dir, float seed_3, float sky_env, float dim) {
    vec4 _e8 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uvs)), 0.0);
    vec3 _e10 = srgb_to_linear(_e8.xyz);
    vec3 c_34 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_34, _e14, (sky_env * 0.94));
    }
    return c_34;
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
    float c_35 = cos(ang_1);
    float s_15 = sin(ang_1);
    return (((v_3 * c_35) + (cross(a_3, v_3) * s_15)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_35)));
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
    vec3 ro_20 = -(c_9);
    vec3 ro_s = (((ro_20 - (u_4 * dot(u_4, ro_20))) * sk) + ((u_4 * dot(u_4, ro_20)) / vec3(k)));
    vec3 rd_s = (((rd - (u_4 * dot(u_4, rd))) * sk) + ((u_4 * dot(u_4, rd)) / vec3(k)));
    vec3 _e30 = rot_axis(ro_s, ax, -(ang_2));
    vec3 ro_l = (_e30 / vec3(hs));
    vec3 _e34 = rot_axis(rd_s, ax, -(ang_2));
    vec3 rd_l = (_e34 / vec3(hs));
    vec3 inv_1 = (vec3(1.0) / mix(rd_l, vec3(1e-6), lessThan(abs(rd_l), vec3(1e-6))));
    vec3 ta_1 = ((vec3(-1.0) - ro_l) * inv_1);
    vec3 tb = ((vec3(1.0) - ro_l) * inv_1);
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
    float u_16 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_16);
    float th_1 = (_e31 - (((3.0 + (3.0 * _e37)) * u_16) * u_16));
    float lift = smoothstep(0.0, 0.45, u_16);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy_10 = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy_10, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy_10 - cam.y), (tgt.z - cam.z)) + (vec3(cos(th_1), 0.0, sin(th_1)) * _e89));
    vec3 gp_1 = mix(ground, ground_r, smoothstep(0.0, 0.15, u_16));
    vec3 dp = (H_1 + (((E1_ * cos(th_1)) + (E2_ * sin(th_1))) * _e89));
    c_10 = (mix(gp_1, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_16);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_16, lag_2);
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
        float dt_1 = ((ub - u_f) * T_in);
        vec3 tdir = ((E1_ * sin(th_1)) - (E2_ * cos(th_1)));
        vec3 _e187 = c_10;
        c_10 = (_e187 + (((tdir * 65.0) + (n * 16.0)) * dt_1));
        float _e195 = alive;
        alive = (_e195 * (1.0 - smoothstep(2.5, 4.0, dt_1)));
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
    pc.tide = vec4(_e32, l0_2, u_16, lag_2);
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
    float tc_2 = dot(H_2, rd_1);
    float b_16 = length((H_2 - (rd_1 * tc_2)));
    float t0_ = max((tc_2 - infl), 0.0);
    if ((b_16 < infl)) {
        local_9 = ((tc_2 + infl) > 0.0);
    } else {
        local_9 = false;
    }
    bool _e54 = local_9;
    if (_e54) {
        local_10 = (scene_len > t0_);
    } else {
        local_10 = false;
    }
    bool _e59 = local_10;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_;
        vec3 _e69 = pp;
        vec3 _e70 = v_4;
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
                float r_11 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_11);
                if ((r_11 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_11 > 12.5)) {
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
                float dt_2 = clamp(((r_11 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_1 = (r_11 * r_11);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_1 * r2_1) * r_11))) * dt_2)));
                vec3 _e128 = pp;
                vec3 _e129 = v_4;
                pp = (_e128 + (_e129 * dt_2));
                float _e132 = travel;
                travel = (_e132 + (dt_2 * rs_l));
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
                float s0_4 = dot(prev, n_1);
                vec3 _e144 = pp;
                float s1_2 = dot(_e144, n_1);
                if ((disk_env > 0.001)) {
                    local_13 = ((s0_4 * s1_2) < 0.0);
                } else {
                    local_13 = false;
                }
                bool _e154 = local_13;
                if (_e154) {
                    vec3 _e155 = pp;
                    vec3 x_15 = mix(prev, _e155, (s0_4 / (s0_4 - s1_2)));
                    float dr = length(x_15);
                    if ((dr > 2.34)) {
                        local_14 = (dr < DISK_OUT);
                    } else {
                        local_14 = false;
                    }
                    bool _e167 = local_14;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_15, e1_), dot(x_15, e2_));
                        float rot = ((-(time) * 5.5) / pow(dr, 1.5));
                        vec2 q_16 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_16 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens_1 = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_15));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_33 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_33) * 0.95) * hot);
                        float a_d = (clamp(((dens_1 * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_33 * g_33) * g_33), 4.0)) * 1.6));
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
        float w_12 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_4;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_12));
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
            vec2 uvb = mix(uv2_, _e311.xy, w_12);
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
                local_17 = (w_12 < 0.01);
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
        L.w = w_12;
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
    vec3 i_34 = floor(p_15);
    vec3 f_16 = (p_15 - i_34);
    vec3 u_17 = (((f_16 * f_16) * f_16) * ((f_16 * ((f_16 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_34);
    float n000_ = dot(_e15, f_16);
    vec3 _e22 = grad3_((i_34 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_16 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_34 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_16 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_34 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_16 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_34 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_16 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_34 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_16 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_34 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_16 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_34 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_16 - vec3(1.0, 1.0, 1.0)));
    float x0_ = mix(mix(n000_, n100_, u_17.x), mix(n010_, n110_, u_17.x), u_17.y);
    float x1_ = mix(mix(n001_, n101_, u_17.x), mix(n011_, n111_, u_17.x), u_17.y);
    return ((mix(x0_, x1_, u_17.z) * 0.75) + 0.5);
}

float gfbm3_(vec3 p_16, int octaves) {
    vec3 q = vec3(0.0);
    float a_4 = 0.5;
    float s = 0.0;
    float w_2 = 0.0;
    int o = 0;
    mat3x3 m_8 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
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
            q = (((m_8 * _e35) * 2.03) + vec3(1.7, 9.2, 5.3));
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
    vec2 i_35 = floor(p_17);
    vec2 f_17 = (p_17 - i_35);
    vec2 u_18 = (((f_17 * f_17) * f_17) * ((f_17 * ((f_17 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_35);
    float a_21 = dot(_e15, f_17);
    vec2 _e21 = grad2_((i_35 + vec2(1.0, 0.0)));
    float b_17 = dot(_e21, (f_17 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_35 + vec2(0.0, 1.0)));
    float c_36 = dot(_e31, (f_17 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_35 + vec2(1.0, 1.0)));
    float d_17 = dot(_e41, (f_17 - vec2(1.0, 1.0)));
    return ((mix(mix(a_21, b_17, u_18.x), mix(c_36, d_17, u_18.x), u_18.y) * 0.9) + 0.5);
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

float mh(uint i_7, uint seed_10, uint k_2) {
    uint _e3 = pcg(k_2);
    uint _e5 = pcg((seed_10 ^ _e3));
    uint _e7 = pcg((i_7 ^ _e5));
    return (float(_e7) * 2.3283064e-10);
}

vec3 met_where(float fi_4, float seed_11) {
    uint i_36 = uint(fi_4);
    uint s_17 = uint(seed_11);
    float _e5 = mh(i_36, s_17, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_36, s_17, 6u);
        uint c_37 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_37, s_17, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_37, s_17, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_36, s_17, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_36, s_17, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_37, s_17, 3u);
        float _e54 = mh(i_36, s_17, 9u);
        return vec3(pos, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_36, s_17, 1u);
    float a_22 = (_e60 * TAU);
    float _e65 = mh(i_36, s_17, 2u);
    float r_12 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_36, s_17, 3u);
    return vec3((cos(a_22) * r_12), (sin(a_22) * r_12), (2.5 + (9.5 * _e75)));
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
    float e_6 = (elev + (((_e20 - 0.5) * 0.3) * spread));
    return vec3((cos(e_6) * cos(phi)), sin(e_6), (cos(e_6) * sin(phi)));
}

vec3 ray_seg(vec3 rd_2, vec3 a_5, vec3 b_3) {
    float s_1 = 0.0;
    vec3 ab_2 = (b_3 - a_5);
    float l2_1 = max(dot(ab_2, ab_2), 1e-6);
    float rab = dot(rd_2, ab_2);
    float den_1 = (l2_1 - (rab * rab));
    s_1 = clamp(((den_1 > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den_1) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_30 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_30) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_30) - (a_5 + (ab_2 * _e37)))), t_30, _e42);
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
        float u_19 = (td / MS_OUT);
        float lead = (((MS_FAR * u_19) * u_19) * u_19);
        float lag_3 = (MS_FAR * pow(u_19, 4.5));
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
        float s_19 = (1.0 + (70.0 * exp((-(ta_2) * 13.0))));
        if (up_2) {
            f.sy = s_19;
        } else {
            f.sx = s_19;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_19 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_20 = clamp((ta_2 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_20), 4.0)));
            float s_20 = max((1.0 - pow((1.0 - u_20), 2.2)), 0.002);
            f.sx = s_20;
            f.sz = s_20;
            f.sy = s_20;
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
    vec2 r_13 = (p_19 - f_1.c);
    return vec2(((((dot(r_13, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_13, f_1.sd) / f_1.sz));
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
            float m_10 = (0.5 * (_e44 + _e45));
            vec2 _e53 = ms_local(f_3, (cam_1.xz + (rd_3.xz * m_10)));
            float _e54 = ms_hangar(_e53);
            float _e55 = ms_eye(_e53);
            if ((((which == 0) ? _e55 : _e54) < 0.0)) {
                a_6 = m_10;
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
    float u_21 = clamp((dot((_e50 - pa), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa + (ab_3 * u_21)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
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
                        float m_11 = (0.5 * (_e163 + _e164));
                        vec2 _e172 = ms_local(f_4, (cam_2.xz + (rd_4.xz * m_11)));
                        int _e173 = k_5;
                        float _e174 = ms_tier(_e172, _e173);
                        if ((_e174 < 0.0)) {
                            b_5 = m_11;
                        } else {
                            a_7 = m_11;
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
    vec2 c_38 = floor((q_6 / size));
    vec2 fr = (q_6 - (c_38 * size));
    float e_7 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_7)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_38 * vec2(1.0, 1.7)) + (size * 0.37)));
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
    vec3 e_8 = mix(ground_1, (grey * 1.1), smoothstep(-0.28, 0.0, r_4.y));
    vec3 glare = (((vec3(1.0, 0.88, 0.7) * pow(max(dot(r_4, normalize(vec3(sun.x, -(abs(sun.y)), sun.z))), 0.0), 24.0)) * 1.1) * day);
    return (mix(e_8, (grey * 0.9), smoothstep(0.0, 0.5, r_4.y)) + glare);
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
    float fp_3 = ((h.t * pix) / (wall ? 0.6 : max(rd_5.y, 0.12)));
    vec3 X = (rd_5 * h.t);
    vec3 green = vec3(0.12, 1.5, 0.3);
    float _e78 = fh21_((floor((q_17 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_17.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_17.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_1 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_17, fp_3);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_17 / _e123.zw))), 9)));
        vec3 hv_2 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_2.x - 0.5) * 0.45), -1.0, ((hv_2.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_2.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_17 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_17 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_3 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_17.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_17.x * 0.015), (q_17.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_3 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_17 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_17 / _e123.zw))))) {
                float _e277 = tone;
                tone = (_e277 * 0.3);
            } else {
                vec2 gd = (abs((fract((qd / vec2(3.0))) - vec2(0.5))) * 3.0);
                float _e290 = tone;
                tone = (_e290 * mix(0.45, 0.7, clamp((min(gd.x, gd.y) / max(fp_3, 0.4)), 0.0, 1.0)));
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
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_17.y / 2.5)) - 0.5))))), clamp((1.5 - fp_3), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_17.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_17.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_3 / 1.5)), 0.0, 1.0)));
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
            float fl_1 = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl_1) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl_1)) * 34.0) / max(1.0, fp_3)))));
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
                float fin = smoothstep(0.3, 0.7, fract(((q_17.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_3 / 1.5)), 0.0, 1.0)));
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
            vec2 sc_3 = floor((q_17 / vec2(16.0)));
            float _e490 = fh21_((sc_3 + vec2(5.0, 83.0)));
            vec2 dv = (q_17 - ((sc_3 + vec2(0.5)) * 16.0));
            float dd_1 = length(dv);
            if ((_e490 > 0.45)) {
                local_29 = (dd_1 < 5.0);
            } else {
                local_29 = false;
            }
            bool _e505 = local_29;
            if (_e505) {
                nl_1 = normalize(vec3((dv.x / 5.0), -(sqrt(max((1.0 - ((dd_1 * dd_1) / 25.0)), 0.05))), (dv.y / 5.0)));
                tone = 1.3;
                rough = 0.1;
                vec3 _e525 = emit;
                float _e531 = ms_line(dd_1, 0.6, fp_3);
                emit = (_e525 + (((vec3(0.4, 2.6, 0.5) * _e531) * step(0.75, _e490)) * step(0.6, fract(((time_1 * 0.7) + (_e490 * 9.0))))));
            } else {
                if ((_e490 > 0.3)) {
                    local_30 = (dd_1 < 6.0);
                } else {
                    local_30 = false;
                }
                bool _e553 = local_30;
                if (_e553) {
                    float _e554 = tone;
                    tone = (_e554 * (0.4 + (0.6 * smoothstep(0.5, 1.0, (abs((fract((dd_1 / 2.0)) - 0.5)) * 2.0)))));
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
        float bevel = ((1.0 - smoothstep(0.0, (2.5 + fp_3), edge_1)) * (_e596 ? 0.0 : 1.0));
        float _e601 = tone;
        tone = (_e601 + (1.2 * bevel));
        float _e605 = rough;
        rough = mix(_e605, 0.1, bevel);
        float _e620 = ms_line((abs((fract(((q_17.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_3);
        float _e636 = fh21_(vec2(floor(((q_17.x / 120.0) + 0.5)), (floor((q_17.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_17.y) - 20.0)), 0.5, fp_3);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_17, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_3);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_1));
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
                float d_18 = length((q_17 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_18, 0.45, fp_3);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_17.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_19 = length((q_17 - vec2(lx, (sign(q_17.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_17.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_19, 1.3, fp_3);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_9 = (q_17 - vec2(70.0, 0.0));
            float re = length(e_9);
            float ae = atan(e_9.y, e_9.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_9 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
            float ribs = smoothstep(0.2, 0.6, (abs((fract(((ae / 1.0471976) * 4.0)) - 0.5)) * 2.0));
            tone = (0.45 + (0.4 * ribs));
            rough = 0.5;
            vec3 hot_1 = mix(vec3(0.15, 1.8, 0.35), vec3(3.5, 5.0, 3.6), core);
            vec3 _e854 = emit;
            emit = (_e854 + (hot_1 * (((1.0 - smoothstep(5.0, (5.0 + fp_3), de)) * (((0.3 * on_1) + (7.0 * core)) + (6.0 * beam))) + (exp((-(de) / 6.0)) * ((0.2 * on_1) + (2.5 * core))))));
            vec3 _e883 = emit;
            emit = (_e883 + ((vec3(4.5, 6.0, 4.5) * (1.0 - smoothstep(9.0, (9.0 + fp_3), re))) * (((0.2 * on_1) + (10.0 * core)) + (10.0 * beam))));
            vec3 _e905 = emit;
            float _e909 = ms_line((re - 18.0), 0.6, fp_3);
            float _e913 = ms_line((re - 42.0), 0.8, fp_3);
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_1));
        } else {
            if ((h.kind == 6)) {
                vec2 hq_1 = (q_17 - vec2(-290.0, 0.0));
                float _e937 = ms_line((abs((fract(((hq_1.y / 16.0) + 0.5)) - 0.5)) * 16.0), 1.2, fp_3);
                float docked = max(((abs((fract((hq_1.x / 30.0)) - 0.5)) * 30.0) - 9.0), ((abs((fract((hq_1.y / 16.0)) - 0.5)) * 16.0) - 4.0));
                float _e965 = fh21_(floor((hq_1 / vec2(30.0))));
                tone = (0.35 * (0.8 + (0.4 * _e965)));
                rough = 0.7;
                vec3 inner = ((vec3(0.8, 1.6, 0.9) * (0.25 + (1.2 * _e937))) * on_1);
                vec3 _e983 = emit;
                emit = (_e983 + (inner * ((docked < 0.0) ? 0.1 : 1.0)));
            } else {
                if ((h.kind == 3)) {
                    int k_27 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_17 + vec2(1.0, 0.0)), k_27);
                    float _e1017 = ms_tier((q_17 - vec2(1.0, 0.0)), k_27);
                    float _e1023 = ms_tier((q_17 + vec2(0.0, 1.0)), k_27);
                    float _e1028 = ms_tier((q_17 - vec2(0.0, 1.0)), k_27);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_17);
                    } else {
                        vec2 hq_2 = (q_17 - vec2(-290.0, 0.0));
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
                float u_22 = ((h.kind == 5) ? (atan(q_17.y, (q_17.x - MS_EM_X)) * MS_EYE_R) : dot(q_17, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_3 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_3));
                float _e1125 = fh21_(vec2(floor((u_22 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_22 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_22 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_22 / 3.5)) - 0.5)), 0.3));
                vec3 _e1173 = emit;
                emit = (_e1173 + (((((vec3(0.45, 1.5, 0.5) * win) * clamp((1.6 - (fp_3 / 2.5)), 0.0, 1.0)) * boost) * on_1) * ((h.kind == 7) ? 2.0 : 1.0)));
                vec3 _e1195 = emit;
                float _e1200 = ms_line((MS_TOP - h.h), 0.8, fp_3);
                emit = (_e1195 + (((green * _e1200) * glow_1) * ((h.kind == 3) ? 1.0 : 0.0)));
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
                    tone = (_e1238 * mix(1.0, (0.5 + (0.6 * smoothstep(1.0, 3.0, rib))), clamp((2.0 - (fp_3 / 2.0)), 0.0, 1.0)));
                    vec3 _e1254 = emit;
                    float _e1260 = ms_line(abs((h.h - 75.0)), 1.2, fp_3);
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
                    float r_14 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_17.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_20 = length(vec2((q_17.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_36 = (d_20 < (r_14 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_20, r_14)));
                        float _e1323 = ms_line((d_20 - r_14), 1.5, fp_3);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_14 * 0.2), r_14, d_20)) * 1.2));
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
    vec3 r_15 = reflect(rd_5, n_13);
    float cosv = max(dot(-(rd_5), n_13), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_15, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env_2 = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_15, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_13, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env_2 * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_13, sun_1), 0.0)));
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
        float m_12 = (exp(-(pow((_e184 / 18.0), 2.0))) * (1.0 - (wake_1 / 1.2)));
        if ((m_12 > 0.01)) {
            float _e207 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(0.0, (time_2 * 6.0))));
            float _e217 = gnoise2_(((uv_3 * vec2(120.0, 60.0)) + vec2(17.0, (time_2 * 5.0))));
            vec2 hw_1 = (vec2(_e207, _e217) - vec2(0.5));
            vec2 _e222 = off;
            off = (_e222 + (((hw_1 * 0.006) * m_12) * k_6));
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
        float w_13 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_52 = (_e151.y > scene_len_1);
        } else {
            local_52 = false;
        }
        bool _e163 = local_52;
        float vis = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_13), 2.0)))) * (3.0 / w_13)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis) * k_7));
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
                float w_14 = max((16.0 + (30.0 * _e236.z)), (_e236.y * 0.0015));
                if (!(sky_1)) {
                    local_54 = (_e236.y > scene_len_1);
                } else {
                    local_54 = false;
                }
                bool _e252 = local_54;
                float vis_1 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_14), 2.0)))) * (16.0 / w_14)) * (1.0 - _e236.z)) * 0.8) * vis_1) * k_7));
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
                float w_15 = max((1.2 + (0.8 * core_env)), (_e48.y * 0.0012));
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
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_15 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_15 * 2.5)), 2.0))))) * (1.2 / w_15)) * conv_env) * flick_1) * vis_2) * k_8));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_3 = dot(focus_1, rdb);
        if ((tc_3 > 0.0)) {
            float dc = length((focus_1 - (rdb * tc_3)));
            float R_4 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
            if (!(sky_2)) {
                local_58 = (tc_3 > scene_len_2);
            } else {
                local_58 = false;
            }
            bool _e152 = local_58;
            if (!(_e152)) {
                local_59 = (tc_3 > (ship_t + 2.0));
            } else {
                local_59 = true;
            }
            bool _e160 = local_59;
            float vis_3 = (_e160 ? 0.2 : 1.0);
            vec3 _e164 = add_1;
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_4), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_4))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_4 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

uint cl_dyn(uint n_2) {
    uint _e2 = md_at(2u);
    return min(n_2, (_e2 * 4096u));
}

float cl_f(uint i_11) {
    uint _e1 = md_at(i_11);
    return uintBitsToFloat(_e1);
}

vec3 cl_v3_(uint i_12) {
    float _e1 = cl_f(i_12);
    float _e4 = cl_f((i_12 + 1u));
    float _e7 = cl_f((i_12 + 2u));
    return vec3(_e1, _e4, _e7);
}

mat3x3 cl_ry(float a_8) {
    float c_39 = cos(a_8);
    float s_21 = sin(a_8);
    return mat3x3(vec3(c_39, 0.0, -(s_21)), vec3(0.0, 1.0, 0.0), vec3(s_21, 0.0, c_39));
}

mat3x3 cl_rx(float a_9) {
    float c_40 = cos(a_9);
    float s_22 = sin(a_9);
    return mat3x3(vec3(1.0, 0.0, 0.0), vec3(0.0, c_40, s_22), vec3(0.0, -(s_22), c_40));
}

mat3x3 cl_rz(float a_10) {
    float c_41 = cos(a_10);
    float s_23 = sin(a_10);
    return mat3x3(vec3(c_41, s_23, 0.0), vec3(-(s_23), c_41, 0.0), vec3(0.0, 0.0, 1.0));
}

mat3x3 cl_arc(vec3 a_11, vec3 b_6) {
    float c_42 = dot(a_11, b_6);
    vec3 v_9 = cross(a_11, b_6);
    float k_28 = (1.0 / max((1.0 + c_42), 0.001));
    mat3x3 vx = mat3x3(vec3(0.0, v_9.z, -(v_9.y)), vec3(-(v_9.z), 0.0, v_9.x), vec3(v_9.y, -(v_9.x), 0.0));
    return ((mat3x3(vec3(1.0, 0.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, 1.0)) + vx) + ((vx * vx) * k_28));
}

mat3x3 cl_a(uint g) {
    uint b_18 = (CL_INST + (CL_REC * g));
    float _e7 = cl_f((b_18 + 1u));
    float _e22 = cl_f((b_18 + 3u));
    mat3x3 _e23 = cl_ry(_e22);
    return (mat3x3(vec3(_e7, 0.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, 1.0)) * _e23);
}

vec3 cl_j(uint d_6, uint n_3) {
    vec3 _e9 = cl_v3_(((CL_RIG + (CL_RIGS * d_6)) + (3u * n_3)));
    return _e9;
}

float cl_tb(uint g_1) {
    return (CL_BURST + (0.15 * float(g_1)));
}

uint cl_mask(uint g_2) {
    uint _e7 = md_at(((CL_INST + (CL_REC * g_2)) + 47u));
    return (_e7 | 8192u);
}

bool cl_gone(uint g_3, uint k_9, float t_4) {
    bool local_60 = false;
    float _e3 = cl_tb(g_3);
    if ((t_4 > (_e3 + 0.45))) {
        uint _e9 = cl_mask(g_3);
        local_60 = (((_e9 >> k_9) & 1u) == 1u);
    } else {
        local_60 = false;
    }
    bool _e16 = local_60;
    return _e16;
}

float cl_imp(float x_8, float w_4) {
    return ((x_8 > 0.0) ? ((w_4 * x_8) * exp((1.0 - (w_4 * x_8)))) : 0.0);
}

float cl_pt(float a_12, float b_7, float x_9) {
    return smoothstep(a_12, b_7, x_9);
}

float cl_spring(float dt) {
    return ((dt > 0.0) ? (exp((-2.7 * dt)) * sin((6.0 * dt))) : 0.0);
}

float cl_grind(float p_20, float n_4) {
    float x_16 = (p_20 * n_4);
    return mix(p_20, ((floor(x_16) + smoothstep(0.3, 1.0, fract(x_16))) / n_4), 0.55);
}

vec2 cl_step(float k_10) {
    return vec2(smoothstep(0.0, 0.85, k_10), sin((3.14159 * pow(k_10, 1.7))));
}

vec2 cl_stomps(uint g_4) {
    uint b_19 = (CL_INST + (CL_REC * g_4));
    float _e7 = cl_f((b_19 + 10u));
    float _e10 = cl_f((b_19 + 26u));
    float _e16 = cl_f((b_19 + 23u));
    float _e19 = cl_f((b_19 + 27u));
    return vec2((_e7 - (3.2 * _e10)), (_e16 - (3.2 * _e19)));
}

float cl_rise(uint g_5, float t_5) {
    float _e9 = cl_f(((CL_INST + (CL_REC * g_5)) + 9u));
    float _e14 = cl_grind(smoothstep(0.0, CL_RISE, (t_5 - _e9)), 5.0);
    return _e14;
}

ClH cl_hground(float gr, float kick, vec3 jp, vec3 sm, float gy0_, float hsr) {
    ClH o_1 = ClH(vec3(0.0), 0.0, 0.0, 0.0);
    o_1.th = (mix(-0.7, -0.12, gr) + kick);
    float hz_1 = mix((jp.z + 26.5), sm.z, gr);
    float hx = mix(jp.x, sm.x, gr);
    float gy_11 = mix(gy0_, sm.y, clamp(((hz_1 - jp.z) / max((sm.z - jp.z), 1.0)), 0.0, 1.0));
    float _e34 = o_1.th;
    float _e40 = o_1.th;
    float hy = ((gy_11 + (hsr * ((9.25 * abs(cos(_e34))) + (6.0 * abs(sin(_e40)))))) - mix(1.2, 3.0, gr));
    float _e57 = o_1.th;
    float _e60 = o_1.th;
    o_1.b = (vec3(hx, hy, hz_1) - ((CL_HL * hsr) * vec3(0.0, sin(_e57), cos(_e60))));
    o_1.ps = 0.0;
    o_1.sl = mix(8.0, 4.0, gr);
    ClH _e72 = o_1;
    return _e72;
}

float cl_nz(float t_6, float s_3) {
    return (((0.5 * sin(((t_6 * 0.37) + s_3))) + (0.3 * sin(((t_6 * 0.83) + (s_3 * 2.3))))) + (0.2 * sin(((t_6 * 1.71) + (s_3 * 4.1)))));
}

float cl_look(float t_7, float s_4, float per) {
    float x_17 = ((t_7 + (s_4 * 1.7)) / per);
    float k_29 = floor(x_17);
    float a_25 = ((fract((sin(((k_29 * 12.9898) + (s_4 * 78.233))) * 43758.547)) * 2.0) - 1.0);
    float c_43 = ((fract((sin((((k_29 + 1.0) * 12.9898) + (s_4 * 78.233))) * 43758.547)) * 2.0) - 1.0);
    return mix(a_25, c_43, smoothstep(0.62, 1.0, fract(x_17)));
}

ClP cl_pose(uint g_6, float t_8, vec3 jp_1, vec3 sm_1, float gy0_1, float hsr_1) {
    ClP o_2 = ClP(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), vec3(0.0), 0.0, 0.0);
    vec3 hb = vec3(0.0);
    float th = 0.0;
    float ps = 0.0;
    float sl = 0.0;
    float c_12 = 0.0;
    float e = 0.0;
    float tw = 0.0;
    bool local_61 = false;
    uint b_20 = (CL_INST + (CL_REC * g_6));
    float _e12 = cl_f((b_20 + 9u));
    float _e15 = cl_f((b_20 + 10u));
    float _e18 = cl_f((b_20 + 23u));
    float _e21 = cl_f((b_20 + 25u));
    float _e24 = cl_f((b_20 + 28u));
    float _e27 = cl_f((b_20 + 29u));
    float _e30 = cl_f((b_20 + 30u));
    float _e33 = cl_f((b_20 + 31u));
    float _e36 = cl_f((b_20 + 32u));
    float _e39 = cl_f((b_20 + 33u));
    float _e42 = cl_f((b_20 + 34u));
    float _e46 = cl_f((b_20 + 27u));
    bool second = (t_8 > max((_e18 - (3.75 * _e46)), _e15));
    float ti = (second ? _e18 : _e15);
    float _e57 = cl_f((b_20 + (second ? 27u : 26u)));
    float _e60 = cl_f((b_20 + 24u));
    float sw_1 = min(_e60, max((1.4 * _e57), 1.15));
    float g0_ = (second ? 1.0 : 0.0);
    bool pre = (t_8 < ti);
    float dt_3 = (t_8 - ((t_8 >= _e18) ? _e18 : _e15));
    float _e79 = cl_pt((ti - (3.75 * _e57)), (ti - (3.15 * _e57)), t_8);
    float _e86 = cl_pt((ti - (3.15 * _e57)), (ti - (2.45 * _e57)), t_8);
    float prep = (_e79 * (1.0 - _e86));
    float _e96 = cl_pt((ti - (3.2 * _e57)), (ti - (2.15 * _e57)), t_8);
    float ar = (pre ? _e96 : 1.0);
    float _e100 = cl_grind(ar, 4.0);
    float _e107 = cl_pt((ti - (2.5 * _e57)), (ti - (2.15 * _e57)), t_8);
    float _e114 = cl_pt((ti - (2.1 * _e57)), (ti - (1.7 * _e57)), t_8);
    float cat = (_e107 * (1.0 - _e114));
    float _e127 = cl_pt((ti - (2.15 * _e57)), (ti - max((1.4 * _e57), (sw_1 + 0.1))), t_8);
    float br = (pre ? _e127 : 1.0);
    float _e131 = cl_grind(br, 3.0);
    float _e141 = cl_pt((ti - max((1.5 * _e57), (sw_1 + 0.05))), ((ti - sw_1) + 0.25), t_8);
    float hang = (pre ? _e141 : 1.0);
    float s_24 = clamp(((t_8 - (ti - sw_1)) / sw_1), 0.0, 1.0);
    ClH _e151 = cl_hground(g0_, 0.0, jp_1, sm_1, gy0_1, hsr_1);
    float kick_1 = ((dt_3 > 0.0) ? ((0.07 * sin(min((9.0 * dt_3), 3.14159))) * exp((-3.0 * dt_3))) : 0.0);
    ClH _e168 = cl_hground(1.0, kick_1, jp_1, sm_1, gy0_1, hsr_1);
    vec3 bc = vec3((jp_1.x - 1.5), (jp_1.y + 8.5), (jp_1.z + 9.5));
    vec3 bt = vec3((jp_1.x - 4.0), ((46.4 + (0.8 * hang)) + (3.0 * (_e27 - 1.0))), (((jp_1.z + 5.0) - (2.4 * hang)) - (2.0 * (_e27 - 1.0))));
    float tht = (((2.16 + (0.26 * hang)) + (0.05 * _e21)) + (0.25 * (_e27 - 1.0)));
    hb = mix(mix(_e151.b, bc, _e100), bt, _e131);
    float _e221 = hb.z;
    hb.z = (_e221 + (2.0 * sin((3.14159 * _e131))));
    th = mix(mix(_e151.th, 0.8, pow(_e100, 0.85)), tht, _e131);
    ps = (((0.35 * _e30) + (0.2 * (_e27 - 1.0))) * _e131);
    float t_top = (ti - max((1.4 * _e57), (sw_1 + 0.1)));
    float _e251 = cl_spring((t_8 - t_top));
    float sag = (pre ? _e251 : 0.0);
    float _e256 = hb.y;
    hb.y = (_e256 - (2.4 * sag));
    float _e270 = cl_pt((ti - (3.7 * _e57)), (ti - (3.15 * _e57)), t_8);
    sl = mix(_e151.sl, mix(17.0, 13.0, _e131), (pre ? _e270 : 1.0));
    float sp_1 = pow(s_24, 1.9);
    vec3 _e277 = hb;
    hb = mix(_e277, _e168.b, pow(s_24, 2.4));
    float _e282 = th;
    th = mix(_e282, _e168.th, pow(s_24, 2.8));
    float _e287 = ps;
    ps = (_e287 * (1.0 - sp_1));
    float _e291 = sl;
    sl = mix(_e291, _e168.sl, sp_1);
    float cg = mix(0.12, 0.9, g0_);
    c_12 = mix((mix((cg + (0.3 * prep)), 0.04, _e100) + ((0.17 * cat) * (1.0 - _e131))), 1.0, pow(s_24, 2.0));
    float _e319 = cl_pt(((ti - sw_1) - 0.45), ((ti - sw_1) - 0.05), t_8);
    float _e324 = cl_pt((ti - sw_1), ((ti - sw_1) + 0.25), t_8);
    float wind = ((_e319 * (1.0 - _e324)) * (pre ? 1.0 : 0.0));
    float _e340 = cl_pt(0.0, 0.6, s_24);
    e = (((_e131 + (0.35 * hang)) + (0.35 * wind)) * (1.0 - _e340));
    float _e347 = cl_pt(0.2, 1.0, _e131);
    float _e350 = cl_pt(0.0, 0.7, s_24);
    tw = (_e347 * (1.0 - _e350));
    float _e355 = e;
    e = (_e355 * _e27);
    float _e357 = tw;
    tw = (_e357 * _e30);
    float lb = (sin((3.14159 * ar)) * (pre ? 1.0 : 0.0));
    float bmo = (0.9 * (1.0 - _e42));
    float _e374 = cl_pt((18.5 + bmo), (19.7 + bmo), t_8);
    if (!(pre)) {
        c_12 = ((0.9 - ((0.1 + (0.35 * (_e42 - 0.6))) * _e374)) - ((0.18 * (_e39 - 1.0)) * _e374));
        e = 0.0;
        tw = 0.0;
    }
    float hitk = ((dt_3 > 0.0) ? 1.0 : 0.0);
    float _e398 = c_12;
    c_12 = (_e398 + ((hitk * 0.1) * exp((-2.5 * max(dt_3, 0.0)))));
    float dip = ((hitk * (1.0 - exp((-14.0 * max(dt_3, 0.0))))) * exp((-2.4 * max(dt_3, 0.0))));
    float _e422 = cl_spring(dt_3);
    float _e423 = c_12;
    c_12 = min((_e423 * _e24), 1.12);
    float u_23 = ((t_8 - _e12) / CL_RISE);
    float ru = (0.1 * (_e42 - 1.0));
    float _e438 = cl_pt((0.28 - ru), (0.84 - ru), u_23);
    float _e440 = cl_grind(_e438, 4.0);
    float _e446 = cl_pt((0.42 + (0.05 * _e33)), 0.93, u_23);
    float _e454 = cl_grind(_e446, (3.0 + roundEven(((2.0 * _e39) - 0.5))));
    float _e463 = cl_pt((0.6 + (0.12 * _e33)), (1.02 + (0.06 * _e33)), u_23);
    float _e465 = cl_grind(_e463, 3.0);
    float _e466 = c_12;
    c_12 = (_e466 + (0.4 * (1.0 - _e440)));
    float ph = (((t_8 * 1.15) * (0.8 + (0.2 * _e39))) + (float(g_6) * 2.1));
    float ph2_ = (((t_8 * 0.57) * (0.75 + (0.25 * _e39))) + (float(g_6) * 1.3));
    float uc = clamp(u_23, 0.0, 1.0);
    o_2.act = clamp(max(max(((4.0 * uc) * (1.0 - uc)), ((4.0 * ar) * (1.0 - ar))), max(((4.0 * br) * (1.0 - br)), ((4.0 * s_24) * (1.0 - s_24)))), 0.0, 1.0);
    float _e530 = o_2.act;
    float shud = (((0.006 * sin(((47.0 * t_8) + float(g_6)))) * _e530) * (1.0 - step(0.001, s_24)));
    float _e538 = c_12;
    float _e543 = e;
    o_2.dy = (((max(((0.5 + (8.3 * _e538)) - (0.5 * _e543)), 0.0) + (0.16 * sin(ph2_))) + (1.2 * dip)) - (0.25 * _e374));
    float _e560 = c_12;
    float _e563 = e;
    o_2.dz = ((((-3.2 * _e560) + (1.3 * _e563)) - (1.1 * lb)) + (0.25 * _e422));
    float sw1_ = sin(((ph2_ * 0.7) + float(g_6)));
    float _e579 = tw;
    o_2.pyaw = ((-0.1 * _e579) + ((0.022 * _e39) * sin((ph2_ + 1.0))));
    float _e590 = c_12;
    float _e593 = e;
    o_2.ppitch = (((((0.36 * _e590) - (0.1 * _e593)) - (0.05 * lb)) + (0.03 * _e422)) + (0.04 * _e33));
    o_2.proll = ((((0.012 * _e39) * sin(ph2_)) + shud) + ((0.02 * _e39) * sw1_));
    float _e617 = tw;
    o_2.syaw = (((-0.26 * _e617) - ((0.018 * _e39) * sin((ph2_ + 1.0)))) + ((0.05 + (0.6 * _e374)) * _e36));
    float _e634 = c_12;
    float _e637 = e;
    o_2.spitch = (((((((((0.72 * _e634) - (0.27 * _e637)) - (0.15 * lb)) + (0.3 * (1.0 - _e454))) + ((0.014 * _e39) * sin(ph))) + (0.06 * _e422)) + shud) - (0.07 * _e374)) + (0.12 * _e33));
    float _e665 = tw;
    o_2.sroll = ((0.03 * _e665) + ((0.025 * _e39) * sin(((ph2_ * 1.3) + 2.0))));
    float _e678 = tw;
    o_2.hyaw = (((0.288 * _e678) + ((0.05 * _e39) * sin((ph2_ * 0.8)))) + (_e36 * (1.0 - (0.6 * _e374))));
    float _e695 = c_12;
    float _e698 = e;
    o_2.hpitch = (((((((-0.45 * _e695) - (0.04 * _e698)) + (0.1 * lb)) + (0.42 * (1.0 - _e465))) + (0.012 * sin((ph + 0.6)))) - (0.34 * _e374)) - (0.08 * _e33));
    float sarc = (sin((3.14159 * s_24)) * (pre ? 1.0 : 0.0));
    float _e731 = o_2.spitch;
    o_2.spitch = (_e731 + (0.1 * sarc));
    float _e737 = o_2.hpitch;
    o_2.hpitch = (_e737 - (0.22 * sarc));
    float _e743 = o_2.spitch;
    float _e746 = cl_spring((dt_3 - 0.05));
    o_2.spitch = ((_e743 + (0.16 * _e746)) + (0.05 * sag));
    float _e755 = o_2.hpitch;
    float _e758 = cl_spring((dt_3 - 0.14));
    o_2.hpitch = ((_e755 + (0.3 * _e758)) + (0.1 * sag));
    float _e767 = o_2.sroll;
    float _e774 = cl_spring((dt_3 - 0.1));
    o_2.sroll = (_e767 + ((0.07 * (_e21 - 0.5)) * _e774));
    float _e779 = o_2.dy;
    o_2.dy = (_e779 + (0.9 * sag));
    float _e785 = o_2.hpitch;
    o_2.hpitch = (_e785 - (0.12 * wind));
    float gs = ((float(g_6) * 7.31) + (_e21 * 13.0));
    float r2_2 = (0.35 + (0.65 * _e39));
    float _e800 = o_2.act;
    if ((s_24 > 0.0)) {
        local_61 = pre;
    } else {
        local_61 = false;
    }
    bool _e811 = local_61;
    float _e818 = cl_pt(0.85, 1.05, u_23);
    float idle = ((((1.0 - _e800) * (1.0 - _e374)) * (_e811 ? 0.0 : 1.0)) * _e818);
    float _e822 = o_2.pyaw;
    float _e825 = cl_nz(t_8, gs);
    o_2.pyaw = (_e822 + ((0.03 * r2_2) * _e825));
    float _e830 = o_2.proll;
    float _e837 = cl_nz((t_8 * 1.2), (gs + 1.0));
    o_2.proll = (_e830 + ((0.012 * r2_2) * _e837));
    float _e842 = o_2.syaw;
    float _e849 = cl_nz((t_8 * 0.9), (gs + 2.0));
    o_2.syaw = (_e842 + ((0.05 * r2_2) * _e849));
    float _e854 = o_2.sroll;
    float _e861 = cl_nz((t_8 * 1.1), (gs + 3.0));
    o_2.sroll = (_e854 + ((0.03 * r2_2) * _e861));
    float _e866 = o_2.spitch;
    float _e873 = cl_nz((t_8 * 0.8), (gs + 4.0));
    o_2.spitch = ((_e866 + ((0.025 * r2_2) * _e873)) + (0.018 * sin((ph * (0.7 + (0.25 * _e39))))));
    float _e887 = o_2.hyaw;
    float _e890 = cl_nz(t_8, (gs + 5.0));
    float _e897 = cl_look(t_8, gs, (2.2 + (2.6 / _e39)));
    o_2.hyaw = (_e887 + ((((0.05 * _e890) + (0.38 * _e897)) * r2_2) * idle));
    float _e906 = o_2.hpitch;
    float _e911 = cl_nz((t_8 * 1.3), (gs + 6.0));
    float _e920 = cl_look(t_8, (gs + 3.0), (3.1 + (2.0 / _e39)));
    o_2.hpitch = (_e906 + ((((0.03 * _e911) + (0.1 * _e920)) * r2_2) * idle));
    float _e929 = o_2.syaw;
    float _e936 = cl_look(t_8, gs, (2.2 + (2.6 / _e39)));
    o_2.syaw = (_e929 + (((0.12 * r2_2) * _e936) * idle));
    float _e942 = cl_f((b_20 + 4u));
    float _e945 = cl_f((b_20 + 6u));
    float wd_1 = length(vec2(_e942, _e945));
    float tb_1 = (CL_HIT + (wd_1 / CL_WAVE));
    float _e952 = cl_tb(g_6);
    float _e955 = cl_imp((t_8 - tb_1), 4.0);
    float _e960 = cl_imp((t_8 - _e952), 5.0);
    float bp = (_e42 * ((0.4 * _e955) + _e960));
    float _e967 = cl_imp(((t_8 - tb_1) - 0.07), 3.6);
    float _e974 = cl_imp(((t_8 - _e952) - 0.07), 4.4);
    float btr = (_e42 * ((0.4 * _e967) + _e974));
    float _e981 = cl_imp(((t_8 - tb_1) - 0.15), 3.2);
    float _e988 = cl_imp(((t_8 - _e952) - 0.15), 3.8);
    float bhd = (_e42 * ((0.4 * _e981) + _e988));
    float _e993 = cl_pt(20.699999, 21.6, t_8);
    float _e996 = cl_pt(_e952, (_e952 + 0.3), t_8);
    float chg = (_e993 * (1.0 - _e996));
    float _e1002 = o_2.hpitch;
    o_2.hpitch = (_e1002 + (0.5 * chg));
    float _e1008 = o_2.spitch;
    float _e1013 = cl_nz((t_8 * 9.0), (gs + 9.0));
    float _e1018 = cl_pt(CL_CHARGE, _e952, t_8);
    o_2.spitch = (_e1008 + (((0.02 * _e1013) * chg) * _e1018));
    float _e1023 = o_2.dz;
    o_2.dz = (_e1023 - (1.5 * bp));
    float _e1029 = o_2.dy;
    o_2.dy = (_e1029 + (0.4 * bp));
    float _e1035 = o_2.ppitch;
    o_2.ppitch = (_e1035 - (0.08 * bp));
    float _e1041 = o_2.spitch;
    o_2.spitch = (_e1041 - (0.3 * btr));
    float _e1047 = o_2.sroll;
    o_2.sroll = (_e1047 + ((0.05 * (_e21 - 0.5)) * btr));
    float _e1056 = o_2.hpitch;
    float _e1064 = cl_pt(tb_1, (tb_1 + 0.8), t_8);
    o_2.hpitch = ((_e1056 + (0.2 * bhd)) + ((0.3 * _e374) * _e1064));
    float _e1068 = o_2.hpitch;
    float back = min((_e1068 + 0.06), 0.0);
    float _e1075 = o_2.hpitch;
    o_2.hpitch = (_e1075 - back);
    float _e1079 = o_2.spitch;
    o_2.spitch = (_e1079 + (0.7 * back));
    vec2 _e1083 = cl_stomps(g_6);
    float k1_ = clamp(((t_8 - (_e1083.x - 0.95)) / 0.95), 0.0, 1.0);
    float k2_ = clamp(((t_8 - (_e1083.y - 0.95)) / 0.95), 0.0, 1.0);
    vec2 _e1102 = cl_step(k1_);
    vec2 _e1103 = cl_step(k2_);
    o_2.lf = vec3((2.0 + (0.5 * _e1102.x)), (5.2 * _e1102.y), (3.4 * _e1102.x));
    o_2.rf = vec3(-((2.0 + (0.9 * _e1103.x))), (4.6 * _e1103.y), (-2.4 * _e1103.x));
    float up1_ = sin((3.14159 * k1_));
    float up2_ = sin((3.14159 * k2_));
    o_2.px = ((((-1.5 * up1_) + (1.5 * up2_)) + (0.25 * (_e1102.x - _e1103.x))) + ((0.55 * (_e39 - 0.4)) * sw1_));
    float _e1157 = o_2.proll;
    o_2.proll = (_e1157 + (0.035 * (up1_ - up2_)));
    float _e1164 = o_2.dz;
    o_2.dz = ((_e1164 + (1.0 * _e1102.x)) - (0.5 * _e1103.x));
    float j1_ = max((t_8 - _e1083.x), 0.0);
    float j2_ = max((t_8 - _e1083.y), 0.0);
    float _e1183 = o_2.dy;
    o_2.dy = (_e1183 + (0.7 * (((1.0 - exp((-16.0 * j1_))) * exp((-3.2 * j1_))) + ((1.0 - exp((-16.0 * j2_))) * exp((-3.2 * j2_))))));
    float _e1209 = cl_pt((_e952 + 0.2), CL_SETTLE, t_8);
    float _e1211 = cl_grind(_e1209, 3.0);
    float w_16 = pow(_e1211, 0.8);
    float _e1216 = cl_f((b_20 + 59u));
    float _e1219 = cl_f((b_20 + 60u));
    float _e1222 = cl_f((b_20 + 61u));
    vec3 kf = vec3(_e1216, _e1219, _e1222);
    float _e1226 = cl_pt(0.36, 0.95, w_16);
    float _e1230 = cl_pt(0.45, 0.95, w_16);
    o_2.kn = _e1230;
    float kl = (2.5 * sin((3.14159 * _e1226)));
    float _e1238 = cl_pt(0.0, 0.42, w_16);
    float _e1241 = cl_f((b_20 + 62u));
    if ((_e1241 < 0.5)) {
        vec3 _e1246 = o_2.rf;
        o_2.rf = (mix(_e1246, kf, _e1226) + vec3(0.0, kl, 0.0));
        vec3 _e1254 = o_2.lf;
        o_2.lf = (mix(_e1254, vec3(-1.0, 0.0, 5.3), _e1238) + vec3(0.0, (3.0 * sin((3.14159 * _e1238))), 0.0));
    } else {
        vec3 _e1271 = o_2.lf;
        o_2.lf = (mix(_e1271, kf, _e1226) + vec3(0.0, kl, 0.0));
        vec3 _e1279 = o_2.rf;
        o_2.rf = (mix(_e1279, CL_FRONT, _e1238) + vec3(0.0, (3.0 * sin((3.14159 * _e1238))), 0.0));
    }
    o_2.fu = _e1238;
    float _e1294 = o_2.dy;
    float _e1296 = o_2.dy;
    float _e1299 = cl_f((b_20 + 48u));
    float _e1303 = cl_pt(0.0, 0.12, w_16);
    float _e1307 = cl_f((b_20 + 48u));
    o_2.dy = mix(mix(_e1294, max(_e1296, _e1299), _e1303), _e1307, w_16);
    float _e1311 = o_2.dz;
    float _e1314 = cl_f((b_20 + 49u));
    o_2.dz = mix(_e1311, _e1314, w_16);
    float _e1318 = o_2.px;
    float _e1321 = cl_f((b_20 + 50u));
    float _e1325 = cl_f((b_20 + 62u));
    o_2.px = (mix(_e1318, _e1321, w_16) + ((((_e1325 < 0.5) ? -1.0 : 1.0) * 1.1) * sin((3.14159 * _e1238))));
    float _e1340 = o_2.ppitch;
    float _e1343 = cl_f((b_20 + 51u));
    o_2.ppitch = mix(_e1340, _e1343, w_16);
    float _e1347 = o_2.pyaw;
    float _e1350 = cl_f((b_20 + 52u));
    o_2.pyaw = mix(_e1347, _e1350, w_16);
    float _e1354 = o_2.proll;
    float _e1357 = cl_f((b_20 + 53u));
    o_2.proll = mix(_e1354, _e1357, w_16);
    float _e1361 = o_2.spitch;
    float _e1364 = cl_f((b_20 + 54u));
    o_2.spitch = mix(_e1361, _e1364, w_16);
    float _e1368 = o_2.syaw;
    float _e1371 = cl_f((b_20 + 55u));
    o_2.syaw = mix(_e1368, _e1371, w_16);
    float _e1375 = o_2.sroll;
    float _e1378 = cl_f((b_20 + 56u));
    o_2.sroll = mix(_e1375, _e1378, w_16);
    float _e1382 = o_2.hpitch;
    float _e1385 = cl_f((b_20 + 57u));
    o_2.hpitch = mix(_e1382, _e1385, w_16);
    float _e1389 = o_2.hyaw;
    float _e1392 = cl_f((b_20 + 58u));
    o_2.hyaw = mix(_e1389, _e1392, w_16);
    float shk = ((smoothstep(0.45, 0.85, w_16) * (1.0 - w_16)) * 4.0);
    float sf_1 = ((t_8 * 34.0) + (float(g_6) * 3.7));
    float _e1410 = o_2.spitch;
    o_2.spitch = (_e1410 + ((0.035 * shk) * sin(sf_1)));
    float _e1418 = o_2.sroll;
    o_2.sroll = (_e1418 + ((0.03 * shk) * sin(((sf_1 * 1.31) + 1.0))));
    float _e1430 = o_2.pyaw;
    o_2.pyaw = (_e1430 + ((0.02 * shk) * sin(((sf_1 * 0.87) + 2.0))));
    float _e1442 = o_2.hpitch;
    o_2.hpitch = (_e1442 + ((0.05 * shk) * sin(((sf_1 * 1.17) + 0.5))));
    float _e1454 = o_2.hyaw;
    o_2.hyaw = (_e1454 + ((0.04 * shk) * sin(((sf_1 * 0.93) + 3.0))));
    float _e1466 = o_2.dy;
    o_2.dy = (_e1466 + ((0.35 * shk) * sin((sf_1 * 1.53))));
    float _e1474 = ps;
    float _e1476 = ps;
    vec3 hh = vec3(sin(_e1474), 0.0, cos(_e1476));
    vec3 _e1481 = hb;
    o_2.hb = _e1481;
    float _e1483 = th;
    float _e1486 = th;
    o_2.hu = ((hh * cos(_e1483)) + vec3(0.0, sin(_e1486), 0.0));
    float _e1494 = th;
    float _e1497 = th;
    o_2.he = ((-(hh) * sin(_e1494)) + vec3(0.0, cos(_e1497), 0.0));
    float _e1504 = sl;
    o_2.sl = _e1504;
    o_2.arc = (smoothstep(0.0, 0.3, s_24) * (1.0 - smoothstep(0.72, 1.0, s_24)));
    float _e1518 = cl_pt(_e952, (_e952 + 1.2), t_8);
    o_2.hold = (1.0 - _e1518);
    ClP _e1521 = o_2;
    return _e1521;
}

Xf cl_xf_id() {
    return Xf(mat3x3(vec3(1.0, 0.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, 1.0)), vec3(0.0));
}

Xf cl_about(Xf pr, vec3 c_13, mat3x3 rl) {
    return Xf((pr.r * rl), ((pr.r * (c_13 - (rl * c_13))) + pr.t));
}

vec3 cl_pos(Xf x_10, vec3 p_21) {
    return ((x_10.r * p_21) + x_10.t);
}

mat3x3 cl_frame(vec3 ax_2, vec3 n_5) {
    vec3 nn = normalize((n_5 - (ax_2 * dot(n_5, ax_2))));
    return mat3x3(ax_2, nn, cross(ax_2, nn));
}

ClLeg cl_leg(Xf pel, vec3 h0_, vec3 k0_, vec3 a0_, vec3 goal, float kn, float up_1, float sx) {
    vec3 fwd = vec3(0.0);
    ClLeg o_3 = ClLeg(Xf(mat3x3(0.0), vec3(0.0)), Xf(mat3x3(0.0), vec3(0.0)), Xf(mat3x3(0.0), vec3(0.0)));
    vec3 _e8 = cl_pos(pel, h0_);
    float l1_ = length((k0_ - h0_));
    float l2_2 = length((a0_ - k0_));
    vec3 e0_3 = (goal - _e8);
    float d_21 = clamp(length(e0_3), (0.35 * (l1_ + l2_2)), (l1_ + l2_2));
    vec3 e_10 = normalize(e0_3);
    float a_26 = ((((l1_ * l1_) - (l2_2 * l2_2)) + (d_21 * d_21)) / (2.0 * d_21));
    float h_8 = sqrt(max(((l1_ * l1_) - (a_26 * a_26)), 0.0));
    fwd = ((pel.r * vec3(0.0, 0.0, 1.0)) + vec3(0.0, up_1, 0.0));
    vec3 so = (pel.r * vec3(sx, 0.0, 0.0));
    float es = dot(e_10, so);
    vec3 _e52 = fwd;
    vec3 _e54 = fwd;
    float l0_3 = (dot(_e52, so) - (es * dot(_e54, e_10)));
    vec3 _e58 = fwd;
    fwd = (_e58 + (so * (max(-(l0_3), 0.0) / max((1.0 - (es * es)), 0.2))));
    vec3 _e70 = fwd;
    vec3 _e71 = fwd;
    vec3 pv = normalize((_e70 - (e_10 * dot(_e71, e_10))));
    vec3 kw = ((_e8 + (e_10 * a_26)) + (pv * h_8));
    vec3 aw = (_e8 + (e_10 * d_21));
    vec3 n_14 = cross(e_10, pv);
    vec3 n0_ = cross(normalize((a0_ - h0_)), vec3(0.0, 0.0, 1.0));
    mat3x3 _e92 = cl_frame(normalize((kw - _e8)), n_14);
    mat3x3 _e95 = cl_frame(normalize((k0_ - h0_)), n0_);
    mat3x3 rt_1 = (_e92 * transpose(_e95));
    mat3x3 _e100 = cl_frame(normalize((aw - kw)), n_14);
    mat3x3 _e103 = cl_frame(normalize((a0_ - k0_)), n0_);
    mat3x3 rs_3 = (_e100 * transpose(_e103));
    o_3.thigh = Xf(rt_1, (_e8 - (rt_1 * h0_)));
    o_3.shin = Xf(rs_3, (kw - (rs_3 * k0_)));
    vec3 s0_5 = normalize((a0_ - k0_));
    mat3x3 _e124 = cl_frame(normalize(mix(s0_5, normalize((aw - kw)), mix(0.35, 1.0, kn))), n_14);
    mat3x3 _e125 = cl_frame(s0_5, n0_);
    mat3x3 _e130 = cl_rx((1.2 * kn));
    mat3x3 rf_2 = ((_e124 * transpose(_e125)) * _e130);
    o_3.foot = Xf(rf_2, (aw - (rf_2 * a0_)));
    ClLeg _e136 = o_3;
    return _e136;
}

mat3x3 cl_axis(vec3 f_9, float a_13) {
    float c_44 = cos(a_13);
    float s_25 = sin(a_13);
    float k_30 = (1.0 - c_44);
    return mat3x3(vec3((c_44 + ((k_30 * f_9.x) * f_9.x)), (((k_30 * f_9.x) * f_9.y) + (s_25 * f_9.z)), (((k_30 * f_9.x) * f_9.z) - (s_25 * f_9.y))), vec3((((k_30 * f_9.x) * f_9.y) - (s_25 * f_9.z)), (c_44 + ((k_30 * f_9.y) * f_9.y)), (((k_30 * f_9.y) * f_9.z) + (s_25 * f_9.x))), vec3((((k_30 * f_9.x) * f_9.z) + (s_25 * f_9.y)), (((k_30 * f_9.y) * f_9.z) - (s_25 * f_9.x)), (c_44 + ((k_30 * f_9.z) * f_9.z))));
}

ClArm cl_arm(Xf xt, vec3 s0_, vec3 e0_, vec3 w0_, vec3 goal_1, vec3 pole, vec3 ax0_, vec3 gu, float w_5) {
    mat3x3 rf = mat3x3(0.0);
    bool local_62 = false;
    ClArm o_4 = ClArm(Xf(mat3x3(0.0), vec3(0.0)), Xf(mat3x3(0.0), vec3(0.0)));
    vec3 _e9 = cl_pos(xt, s0_);
    float l1_1 = length((e0_ - s0_));
    float l2_3 = length((w0_ - e0_));
    vec3 e_11 = (goal_1 - _e9);
    float d_22 = clamp(length(e_11), (0.3 * (l1_1 + l2_3)), (0.999 * (l1_1 + l2_3)));
    vec3 dir_2 = normalize(e_11);
    float a_27 = ((((l1_1 * l1_1) - (l2_3 * l2_3)) + (d_22 * d_22)) / (2.0 * d_22));
    float h_9 = sqrt(max(((l1_1 * l1_1) - (a_27 * a_27)), 0.0));
    vec3 pv_1 = normalize((pole - (dir_2 * dot(pole, dir_2))));
    vec3 kw_1 = ((_e9 + (dir_2 * a_27)) + (pv_1 * h_9));
    vec3 ww_2 = (_e9 + (dir_2 * d_22));
    vec3 f_18 = normalize((ww_2 - kw_1));
    mat3x3 _e54 = cl_arc(normalize((e0_ - s0_)), normalize((kw_1 - _e9)));
    mat3x3 _e57 = cl_arc(normalize((w0_ - e0_)), f_18);
    rf = _e57;
    mat3x3 _e59 = rf;
    vec3 a1_1 = (_e59 * ax0_);
    vec3 ap_1 = (a1_1 - (f_18 * dot(a1_1, f_18)));
    vec3 bp_1 = (gu - (f_18 * dot(gu, f_18)));
    float wt = (w_5 * smoothstep(0.02, 0.2, dot(bp_1, bp_1)));
    if ((wt > 0.0)) {
        local_62 = (dot(ap_1, ap_1) > 0.0001);
    } else {
        local_62 = false;
    }
    bool _e80 = local_62;
    if (_e80) {
        vec3 an = normalize(ap_1);
        vec3 bn = normalize(bp_1);
        mat3x3 _e88 = cl_axis(f_18, (wt * atan(dot(cross(an, bn), f_18), dot(an, bn))));
        mat3x3 _e89 = rf;
        rf = (_e88 * _e89);
    }
    o_4.upper = Xf(_e54, (_e9 - (_e54 * s0_)));
    mat3x3 _e97 = rf;
    mat3x3 _e98 = rf;
    o_4.fore = Xf(_e97, (kw_1 - (_e98 * e0_)));
    ClArm _e102 = o_4;
    return _e102;
}

vec3 cl_rest_pole(vec3 s0_1, vec3 e0_1, vec3 w0_1) {
    vec3 dir_3 = normalize((w0_1 - s0_1));
    vec3 v_10 = (e0_1 - s0_1);
    return normalize(((v_10 - (dir_3 * dot(v_10, dir_3))) + vec3(0.0, 0.0, -0.001)));
}

ClInst cl_piece(uint g_7, uint d_7, uint b_8, Xf x_11, vec3 p0_1, mat3x3 am, float sc) {
    ClInst o_5 = ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0);
    o_5.g = g_7;
    o_5.kind = 0u;
    o_5.mesh = ((CL_NB * d_7) + b_8);
    o_5.s = sc;
    o_5.r = (am * x_11.r);
    o_5.p = (p0_1 + (am * (x_11.t * sc)));
    uint _e27 = o_5.mesh;
    uint hb_2 = (CL_MESH + (16u * _e27));
    vec3 _e32 = cl_v3_((hb_2 + 7u));
    vec3 _e35 = o_5.p;
    mat3x3 _e37 = o_5.r;
    vec3 _e40 = cl_v3_((hb_2 + 4u));
    o_5.c = (_e35 + (_e37 * ((_e40 + (_e32 * 0.5)) * sc)));
    float _e53 = cl_f((hb_2 + 14u));
    o_5.rad = ((sc * ((0.5 * length(_e32)) + _e53)) + 0.5);
    ClInst _e58 = o_5;
    return _e58;
}

void cl_rig(uint g_8, float t_9, inout ClInst pi[14]) {
    vec3 p0_2 = vec3(0.0);
    Xf xp = Xf(mat3x3(0.0), vec3(0.0));
    Xf xt_1 = Xf(mat3x3(0.0), vec3(0.0));
    int it = 0;
    float drop = 0.0;
    uint k_11 = 0u;
    ClInst o_6 = ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0);
    uint b_21 = (CL_INST + (CL_REC * g_8));
    uint _e7 = md_at(b_21);
    float _e10 = cl_f((b_21 + 2u));
    vec3 _e13 = cl_v3_((b_21 + 4u));
    p0_2 = _e13;
    mat3x3 _e15 = cl_a(g_8);
    float _e18 = cl_f((b_21 + 36u));
    vec3 _e20 = cl_j(_e7, 0u);
    vec3 _e22 = cl_j(_e7, 1u);
    vec3 _e24 = cl_j(_e7, 2u);
    vec3 _e26 = cl_j(_e7, 3u);
    vec3 _e28 = cl_j(_e7, 4u);
    vec3 _e30 = cl_j(_e7, 5u);
    vec3 _e32 = cl_j(_e7, 6u);
    vec3 _e34 = cl_j(_e7, 7u);
    vec3 _e36 = cl_j(_e7, 8u);
    vec3 _e39 = cl_v3_((b_21 + 44u));
    vec3 _e40 = p0_2;
    vec3 sm_2 = (((_e39 - _e40) * _e15) / vec3(_e10));
    ClP _e47 = cl_pose(g_8, t_9, _e20, sm_2, (CL_BURY / _e10), _e18);
    float _e48 = cl_rise(g_8, t_9);
    float _e51 = p0_2.y;
    p0_2.y = (_e51 - ((56.0 * _e10) * (1.0 - _e48)));
    Xf _e58 = cl_xf_id();
    mat3x3 _e60 = cl_rz(_e47.proll);
    mat3x3 _e62 = cl_rx(_e47.ppitch);
    mat3x3 _e65 = cl_ry(_e47.pyaw);
    Xf _e67 = cl_about(_e58, _e20, ((_e60 * _e62) * _e65));
    xp = _e67;
    vec3 _e71 = xp.t;
    xp.t = (_e71 + vec3(_e47.px, -(_e47.dy), _e47.dz));
    Xf _e78 = xp;
    mat3x3 _e80 = cl_rz(_e47.sroll);
    mat3x3 _e82 = cl_rx(_e47.spitch);
    mat3x3 _e85 = cl_ry(_e47.syaw);
    Xf _e87 = cl_about(_e78, _e22, ((_e80 * _e82) * _e85));
    xt_1 = _e87;
    vec3 fl0_ = (_e36 + (normalize((_e36 - _e34)) * 2.5));
    float lreach = (0.97 * (length((_e34 - _e32)) + length((fl0_ - _e34))));
    Xf _e101 = xt_1;
    vec3 _e105 = cl_pos(_e101, (0.5 * (_e26 + _e32)));
    vec3 dv_1 = (_e47.hb - _e105);
    mat3x3 _e110 = xt_1.r;
    vec3 od_1 = normalize((normalize(dv_1) + (_e110 * vec3(0.0, 0.25, 0.8))));
    vec3 phb = (_e47.hb + (od_1 * (max(((0.86 * lreach) - length(dv_1)), 0.0) * _e47.arc)));
    Xf _e129 = xt_1;
    vec3 _e130 = cl_pos(_e129, _e32);
    vec3 dl_1 = (phb - _e130);
    vec3 sh = (dl_1 * (max((1.0 - (lreach / max(length(dl_1), 0.01))), 0.0) * _e47.hold));
    vec3 _e145 = xp.t;
    xp.t = (_e145 + sh);
    vec3 _e149 = xt_1.t;
    xt_1.t = (_e149 + sh);
    float rreach = (0.97 * (length((_e28 - _e26)) + length((_e30 - _e28))));
    Xf _e158 = xt_1;
    vec3 _e159 = cl_pos(_e158, _e26);
    vec3 m_13 = (phb - _e159);
    float mu = dot(m_13, _e47.hu);
    float q2_2 = sqrt(max((((mu * mu) - dot(m_13, m_13)) + (rreach * rreach)), 0.0));
    float lo_3 = max((-(mu) - q2_2), 4.0);
    float slr = clamp(_e47.sl, lo_3, max((-(mu) + q2_2), lo_3));
    vec3 gpr = (phb + (_e47.hu * slr));
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e306 = it;
            it = (_e306 + 1);
        }
        loop_init_7 = false;
        int _e185 = it;
        if ((_e185 < 3)) {
        } else {
            break;
        }
        {
            Xf _e188 = xt_1;
            vec3 _e189 = cl_pos(_e188, _e26);
            vec3 er = (gpr - _e189);
            vec3 s1_3 = (er * (max((1.0 - (rreach / max(length(er), 0.01))), 0.0) * _e47.hold));
            vec3 _e204 = xp.t;
            xp.t = (_e204 + s1_3);
            vec3 _e208 = xt_1.t;
            xt_1.t = (_e208 + s1_3);
            Xf _e210 = xt_1;
            vec3 _e211 = cl_pos(_e210, _e32);
            vec3 el = (phb - _e211);
            vec3 s2_ = (el * (max((1.0 - (lreach / max(length(el), 0.01))), 0.0) * _e47.hold));
            vec3 _e226 = xp.t;
            xp.t = (_e226 + s2_);
            vec3 _e230 = xt_1.t;
            xt_1.t = (_e230 + s2_);
            drop = 0.0;
            k_11 = 0u;
            bool loop_init_8 = true;
            while(true) {
                if (!loop_init_8) {
                    uint _e281 = k_11;
                    k_11 = (_e281 + 1u);
                }
                loop_init_8 = false;
                uint _e236 = k_11;
                if ((_e236 < 2u)) {
                } else {
                    break;
                }
                {
                    uint _e241 = k_11;
                    vec3 _e245 = cl_j(_e7, ((_e241 == 0u) ? 9u : 12u));
                    uint _e248 = k_11;
                    vec3 _e252 = cl_j(_e7, ((_e248 == 0u) ? 10u : 13u));
                    uint _e255 = k_11;
                    vec3 _e259 = cl_j(_e7, ((_e255 == 0u) ? 11u : 14u));
                    uint _e262 = k_11;
                    vec3 a0_1 = (_e259 + ((_e262 == 0u) ? _e47.rf : _e47.lf));
                    float _e267 = drop;
                    Xf _e268 = xp;
                    vec3 _e269 = cl_pos(_e268, _e245);
                    drop = max(_e267, (length((a0_1 - _e269)) - (0.995 * (length((_e252 - _e245)) + length((_e259 - _e252))))));
                }
            }
            float _e288 = xp.t.y;
            float _e289 = drop;
            xp.t.y = (_e288 - (1.1 * max(_e289, 0.0)));
            float _e299 = xt_1.t.y;
            float _e300 = drop;
            xt_1.t.y = (_e299 - (1.1 * max(_e300, 0.0)));
        }
    }
    Xf _e309 = xt_1;
    mat3x3 _e311 = cl_rx(_e47.hpitch);
    mat3x3 _e313 = cl_ry(_e47.hyaw);
    Xf _e315 = cl_about(_e309, _e24, (_e311 * _e313));
    Xf _e316 = xt_1;
    vec3 _e317 = cl_pos(_e316, _e30);
    vec3 gr_1 = mix(_e317, gpr, _e47.hold);
    Xf _e320 = xt_1;
    vec3 _e321 = cl_pos(_e320, fl0_);
    vec3 glow_l = mix(_e321, phb, _e47.hold);
    mat3x3 _e325 = xt_1.r;
    vec3 _e326 = cl_rest_pole(_e26, _e28, _e30);
    mat3x3 _e329 = xt_1.r;
    vec3 pr_1 = normalize(mix((_e325 * _e326), (_e329 * vec3(-0.82956135, -0.51847583, -0.20739034)), _e47.hold));
    mat3x3 _e339 = xt_1.r;
    vec3 _e340 = cl_rest_pole(_e32, _e34, fl0_);
    mat3x3 _e343 = xt_1.r;
    vec3 pl = normalize(mix((_e339 * _e340), (_e343 * vec3(0.82956135, -0.51847583, -0.20739034)), _e47.hold));
    Xf _e352 = xt_1;
    ClArm _e359 = cl_arm(_e352, _e26, _e28, _e30, gr_1, pr_1, vec3(0.0, 1.0, 0.0), _e47.hu, _e47.hold);
    Xf _e360 = xt_1;
    ClArm _e367 = cl_arm(_e360, _e32, _e34, fl0_, glow_l, pl, vec3(0.0, 0.0, 1.0), _e47.hu, _e47.hold);
    float _e374 = cl_f(((CL_INST + (CL_REC * g_8)) + 62u));
    float kr = ((_e374 < 0.5) ? 1.0 : 0.0);
    Xf _e380 = xp;
    vec3 _e382 = cl_j(_e7, 9u);
    vec3 _e384 = cl_j(_e7, 10u);
    vec3 _e386 = cl_j(_e7, 11u);
    vec3 _e388 = cl_j(_e7, 11u);
    ClLeg _e398 = cl_leg(_e380, _e382, _e384, _e386, (_e388 + _e47.rf), (_e47.kn * kr), (_e47.fu * (1.0 - kr)), -1.0);
    Xf _e399 = xp;
    vec3 _e401 = cl_j(_e7, 12u);
    vec3 _e403 = cl_j(_e7, 13u);
    vec3 _e405 = cl_j(_e7, 14u);
    vec3 _e407 = cl_j(_e7, 14u);
    ClLeg _e417 = cl_leg(_e399, _e401, _e403, _e405, (_e407 + _e47.lf), (_e47.kn * (1.0 - kr)), (_e47.fu * kr), 1.0);
    Xf _e420 = xp;
    vec3 _e421 = p0_2;
    ClInst _e422 = cl_piece(g_8, _e7, 0u, _e420, _e421, _e15, _e10);
    pi[0] = _e422;
    Xf _e425 = xt_1;
    vec3 _e426 = p0_2;
    ClInst _e427 = cl_piece(g_8, _e7, 1u, _e425, _e426, _e15, _e10);
    pi[1] = _e427;
    vec3 _e430 = p0_2;
    ClInst _e431 = cl_piece(g_8, _e7, 2u, _e315, _e430, _e15, _e10);
    pi[2] = _e431;
    vec3 _e435 = p0_2;
    ClInst _e436 = cl_piece(g_8, _e7, 3u, _e359.upper, _e435, _e15, _e10);
    pi[3] = _e436;
    vec3 _e440 = p0_2;
    ClInst _e441 = cl_piece(g_8, _e7, 4u, _e359.fore, _e440, _e15, _e10);
    pi[4] = _e441;
    vec3 _e445 = p0_2;
    ClInst _e446 = cl_piece(g_8, _e7, 5u, _e367.upper, _e445, _e15, _e10);
    pi[5] = _e446;
    vec3 _e450 = p0_2;
    ClInst _e451 = cl_piece(g_8, _e7, 6u, _e367.fore, _e450, _e15, _e10);
    pi[6] = _e451;
    vec3 _e455 = p0_2;
    ClInst _e456 = cl_piece(g_8, _e7, 7u, _e398.thigh, _e455, _e15, _e10);
    pi[7] = _e456;
    vec3 _e460 = p0_2;
    ClInst _e461 = cl_piece(g_8, _e7, 8u, _e398.shin, _e460, _e15, _e10);
    pi[8] = _e461;
    vec3 _e465 = p0_2;
    ClInst _e466 = cl_piece(g_8, _e7, 9u, _e417.thigh, _e465, _e15, _e10);
    pi[9] = _e466;
    vec3 _e470 = p0_2;
    ClInst _e471 = cl_piece(g_8, _e7, 10u, _e417.shin, _e470, _e15, _e10);
    pi[10] = _e471;
    vec3 _e475 = p0_2;
    ClInst _e476 = cl_piece(g_8, _e7, 11u, _e398.foot, _e475, _e15, _e10);
    pi[11] = _e476;
    vec3 _e480 = p0_2;
    ClInst _e481 = cl_piece(g_8, _e7, 12u, _e417.foot, _e480, _e15, _e10);
    pi[12] = _e481;
    uint hb_3 = (CL_MESH + (16u * 26u));
    vec3 _e489 = cl_v3_((hb_3 + 7u));
    mat3x3 q_18 = mat3x3(_e47.he, _e47.hu, cross(_e47.he, _e47.hu));
    o_6.g = g_8;
    o_6.kind = 1u;
    o_6.mesh = 26u;
    o_6.s = (_e10 * _e18);
    o_6.r = (_e15 * q_18);
    vec3 _e506 = p0_2;
    o_6.p = (_e506 + (_e15 * (_e10 * (phb - (_e18 * (q_18 * vec3(9.25, 7.0, 4.0)))))));
    vec3 _e519 = o_6.p;
    mat3x3 _e521 = o_6.r;
    vec3 _e524 = cl_v3_((hb_3 + 4u));
    float _e529 = o_6.s;
    o_6.c = (_e519 + (_e521 * ((_e524 + (_e489 * 0.5)) * _e529)));
    float _e535 = o_6.s;
    o_6.rad = (((_e535 * 0.5) * length(_e489)) + 0.5);
    ClInst _e543 = o_6;
    pi[13] = _e543;
    return;
}

uint cl_h3_(uint seed_17, int ix, int iy, int iz) {
    uint x_12 = 0u;
    x_12 = (((seed_17 ^ (uint(ix) * 2376512323u)) ^ (uint(iy) * 3625334849u)) ^ (uint(iz) * 3407524639u));
    uint _e17 = x_12;
    uint _e18 = x_12;
    x_12 = (_e17 ^ (_e18 >> 16u));
    uint _e22 = x_12;
    x_12 = (_e22 * 2146121005u);
    uint _e25 = x_12;
    uint _e26 = x_12;
    x_12 = (_e25 ^ (_e26 >> 15u));
    uint _e30 = x_12;
    x_12 = (_e30 * 2221713035u);
    uint _e33 = x_12;
    uint _e34 = x_12;
    x_12 = (_e33 ^ (_e34 >> 16u));
    uint _e38 = x_12;
    return _e38;
}

float cl_unit(uint seed_18, int ix_1, int iy_1, int iz_1) {
    uint _e4 = cl_h3_(seed_18, ix_1, iy_1, iz_1);
    return (float(_e4) * 2.3283064e-10);
}

float cl_vn(uint s_5, vec3 p_22) {
    float o_7 = 0.0;
    uint k_12 = 0u;
    vec3 f_19 = floor(p_22);
    vec3 t0_1 = (p_22 - f_19);
    vec3 t_31 = ((t0_1 * t0_1) * (vec3(3.0) - (2.0 * t0_1)));
    ivec3 i_37 = ivec3(f_19);
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            uint _e66 = k_12;
            k_12 = (_e66 + 1u);
        }
        loop_init_9 = false;
        uint _e16 = k_12;
        if ((_e16 < 8u)) {
        } else {
            break;
        }
        {
            uint _e19 = k_12;
            int dx_1 = int((_e19 & 1u));
            uint _e23 = k_12;
            int dy_1 = int(((_e23 >> 1u) & 1u));
            uint _e29 = k_12;
            int dz = int((_e29 >> 2u));
            float w_17 = ((((dx_1 == 1) ? t_31.x : (1.0 - t_31.x)) * ((dy_1 == 1) ? t_31.y : (1.0 - t_31.y))) * ((dz == 1) ? t_31.z : (1.0 - t_31.z)));
            float _e56 = o_7;
            float _e63 = cl_unit(s_5, (i_37.x + dx_1), (i_37.y + dy_1), (i_37.z + dz));
            o_7 = (_e56 + (w_17 * _e63));
        }
    }
    float _e69 = o_7;
    return ((_e69 * 2.0) - 1.0);
}

float cl_damage(uint b_9, vec3 gp) {
    float m_1 = CL_BIG;
    uint i_13 = 0u;
    uint _e4 = md_at((b_9 + 7u));
    vec3 _e7 = cl_v3_((b_9 + 12u));
    uint _e10 = md_at((b_9 + 15u));
    uint cuts = min(_e10, 8u);
    float _e15 = cl_f((b_9 + 16u));
    float _e18 = cl_f((b_9 + 17u));
    float _e21 = cl_f((b_9 + 18u));
    float _e24 = cl_f((b_9 + 19u));
    float grain = max((_e7.y / 16.0), 1.0);
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            uint _e120 = i_13;
            i_13 = (_e120 + 1u);
        }
        loop_init_10 = false;
        uint _e34 = i_13;
        if ((_e34 < cuts)) {
        } else {
            break;
        }
        {
            uint _e36 = i_13;
            int ii = int(_e36);
            float _e40 = cl_unit(_e4, ii, 0, 7001);
            float _e43 = cl_unit(_e4, ii, 1, 7001);
            float _e46 = cl_unit(_e4, ii, 2, 7001);
            float _e49 = cl_unit(_e4, ii, 3, 7001);
            vec3 c_45 = vec3(((0.1 + (0.8 * _e40)) * _e7.x), ((_e21 + ((_e24 - _e21) * _e43)) * _e7.y), ((0.1 + (0.8 * _e46)) * _e7.z));
            float radius = ((_e15 * _e7.y) * (0.6 + (0.8 * _e49)));
            float dd_2 = length((gp - c_45));
            float reach = (radius * (1.0 + (_e18 * 0.75)));
            if ((dd_2 > (reach + 1.0))) {
                float _e85 = m_1;
                m_1 = min(_e85, (dd_2 - reach));
                continue;
            }
            vec3 p_29 = (gp / vec3(grain));
            uint _e92 = i_13;
            uint s_26 = ((_e4 * 31u) + _e92);
            float _e97 = cl_vn(s_26, (p_29 + vec3(17.0)));
            float _e107 = cl_vn((s_26 + 1000u), ((p_29 * 2.0) + vec3(53.0)));
            float n_15 = ((0.65 * _e97) + (0.35 * _e107));
            float _e111 = m_1;
            m_1 = min(_e111, (dd_2 - (radius * (1.0 + ((_e18 * 0.75) * n_15)))));
        }
    }
    float _e123 = m_1;
    return _e123;
}

vec2 cl_chain(ClInst ins, vec3 u_7) {
    bool local_63 = false;
    if ((ins.kind == 1u)) {
        return vec2((1.0 - ((u_7.y - 7.0) / CL_HL)), 1.0);
    }
    uint _e19 = md_at((CL_INST + (CL_REC * ins.g)));
    uint bone = (ins.mesh - (CL_NB * _e19));
    if (!((bone < 3u))) {
        local_63 = (bone > 6u);
    } else {
        local_63 = true;
    }
    bool _e32 = local_63;
    if (_e32) {
        return vec2(99.0, 0.0);
    }
    uint fore = ((bone - 3u) & 1u);
    uint j0_ = (3u + (3u * ((bone - 3u) >> 1u)));
    vec3 _e51 = cl_j(_e19, ((j0_ + 1u) + fore));
    vec3 _e53 = cl_j(_e19, (j0_ + fore));
    float f_20 = (dot((u_7 - _e51), (_e53 - _e51)) / dot((_e53 - _e51), (_e53 - _e51)));
    uint _e70 = cl_mask(ins.g);
    return vec2(((1.5 - (0.5 * float(fore))) + (0.5 * f_20)), float(((_e70 >> bone) & 1u)));
}

ClCut cl_cut(ClInst ins_1, vec3 u_8, float t_10, uint flags, bool lit_1) {
    ClCut o_8 = ClCut(0.0, 0.0, 0.0);
    bool local_64 = false;
    bool local_65 = false;
    bool local_66 = false;
    bool local_67 = false;
    float ds = CL_BIG;
    bool local_68 = false;
    bool local_69 = false;
    uint k_13 = 0u;
    bool local_70 = false;
    bool local_71 = false;
    o_8.d = CL_BIG;
    o_8.hot = 0.0;
    o_8.sweep = 0.0;
    if ((t_10 < CL_BURST)) {
        ClCut _e14 = o_8;
        return _e14;
    }
    vec3 wp_3 = (ins_1.p + (ins_1.r * (u_8 * ins_1.s)));
    uint b_22 = (CL_INST + (CL_REC * ins_1.g));
    float _e27 = cl_tb(ins_1.g);
    float tg_2 = (t_10 - _e27);
    vec2 _e29 = cl_chain(ins_1, u_8);
    if ((_e29.y > 0.5)) {
        local_64 = (tg_2 > 0.0);
    } else {
        local_64 = false;
    }
    bool _e38 = local_64;
    if (_e38) {
        float _e43 = vnoise3_((wp_3 * 0.08));
        o_8.d = (((((_e29.x + ((_e43 - 0.5) * 0.35)) + 0.4) - (tg_2 * 7.5)) * 20.0) * ins_1.s);
        o_8.hot = 1.0;
        ClCut _e60 = o_8;
        return _e60;
    }
    if (lit_1) {
        local_65 = (tg_2 > 0.1);
    } else {
        local_65 = false;
    }
    bool _e66 = local_65;
    if (_e66) {
        local_66 = (ins_1.kind == 0u);
    } else {
        local_66 = false;
    }
    bool _e73 = local_66;
    if (_e73) {
        local_67 = (_e29.y < 0.5);
    } else {
        local_67 = false;
    }
    bool _e80 = local_67;
    if (_e80) {
        uint _e81 = md_at(b_22);
        uint bone_1 = (ins_1.mesh - (CL_NB * _e81));
        uint _e87 = cl_mask(ins_1.g);
        float _e99 = vnoise3_(((floor((wp_3 * 0.33)) * 0.22) + vec3((float(ins_1.g) * 5.0))));
        float _e107 = vnoise3_(((wp_3 * 0.05) + vec3(3.0)));
        float _e117 = hash31_((floor((wp_3 * 0.5)) + vec3(9.0)));
        float rag = (((0.45 * _e99) + (0.35 * _e107)) + (0.2 * _e117));
        if (!((bone_1 == 3u))) {
            local_68 = (bone_1 == 5u);
        } else {
            local_68 = true;
        }
        bool _e131 = local_68;
        if (_e131) {
            local_69 = (((_e87 >> (bone_1 + 1u)) & 1u) == 1u);
        } else {
            local_69 = false;
        }
        bool _e142 = local_69;
        if (_e142) {
            ds = max(((((_e29.x - 1.5) - (0.012 + (0.04 * rag))) * 30.0) * ins_1.s), 0.0);
        } else {
            if ((bone_1 == 1u)) {
                bool loop_init_11 = true;
                while(true) {
                    if (!loop_init_11) {
                        uint _e193 = k_13;
                        k_13 = (_e193 + 1u);
                    }
                    loop_init_11 = false;
                    uint _e161 = k_13;
                    if ((_e161 < 2u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e166 = k_13;
                        if ((((_e87 >> (3u + (2u * _e166))) & 1u) == 1u)) {
                            float _e174 = ds;
                            uint _e177 = k_13;
                            vec3 _e180 = cl_j(_e81, (3u + (3u * _e177)));
                            ds = min(_e174, max(((length((u_8 - _e180)) - (0.4 + (1.8 * rag))) * ins_1.s), 0.0));
                        }
                    }
                }
            }
        }
        float _e196 = ds;
        float _e198 = o_8.d;
        if ((_e196 < _e198)) {
            float _e201 = ds;
            o_8.d = (_e201 + (max((tg_2 - 0.6), 0.0) * 3.0));
            o_8.hot = clamp((1.0 - ((tg_2 - 0.1) * 0.6)), 0.0, 1.0);
        }
    }
    vec3 _e221 = cl_v3_((b_22 + 44u));
    float fr_1 = ((tg_2 - 0.1) - (length((wp_3 - _e221)) / 260.0));
    if ((fr_1 > 0.0)) {
        local_70 = (ins_1.kind == 0u);
    } else {
        local_70 = false;
    }
    bool _e235 = local_70;
    if (_e235) {
        local_71 = ((flags & 1u) != 0u);
    } else {
        local_71 = false;
    }
    bool _e243 = local_71;
    if (_e243) {
        mat3x3 _e245 = cl_a(ins_1.g);
        vec3 _e251 = cl_v3_((b_22 + 20u));
        vec3 gp_2 = ((ins_1.s * (_e245 * u_8)) + _e251);
        float _e253 = cl_damage(b_22, gp_2);
        float _e255 = o_8.d;
        if ((_e253 < _e255)) {
            o_8.d = _e253;
            o_8.hot = clamp((1.0 - (fr_1 * 0.7)), 0.0, 1.0);
        }
    }
    float _e266 = cl_f((b_22 + 11u));
    if ((t_10 > _e266)) {
        float y_2 = (ins_1.s * u_8.y);
        float _e273 = cl_f((b_22 + 13u));
        float gone = smoothstep((_e266 + CL_SWEEP), ((_e266 + CL_SWEEP) + 0.6), t_10);
        float yl = ((_e273 * (1.0 - clamp(((t_10 - _e266) / CL_SWEEP), 0.0, 1.0))) - (80.0 * gone));
        float ds_1 = (yl - y_2);
        float _e295 = o_8.d;
        if ((ds_1 < _e295)) {
            o_8.d = ds_1;
            o_8.hot = 0.0;
        }
        o_8.sweep = ((1.0 - smoothstep(0.0, 5.0, abs(ds_1))) * (1.0 - gone));
    }
    ClCut _e310 = o_8;
    return _e310;
}

vec3 cl_q(uint w_6) {
    return vec3(float((w_6 & 1023u)), float(((w_6 >> 10u) & 1023u)), float(((w_6 >> 20u) & 1023u)));
}

float cl_slab(uint nb, vec3 bmin, vec3 qs, vec3 ro, vec3 inv, float best, float ylim) {
    vec3 hi = vec3(0.0);
    uint _e7 = md_at(nb);
    vec3 _e8 = cl_q(_e7);
    vec3 lo_4 = (bmin + (_e8 * qs));
    uint _e13 = md_at((nb + 1u));
    vec3 _e14 = cl_q(_e13);
    hi = (bmin + (_e14 * qs));
    if ((lo_4.y > ylim)) {
        return CL_BIG;
    }
    float _e23 = hi.y;
    hi.y = min(_e23, ylim);
    vec3 t0_2 = ((lo_4 - ro) * inv);
    vec3 _e27 = hi;
    vec3 t1_ = ((_e27 - ro) * inv);
    vec3 tn_2 = min(t0_2, t1_);
    vec3 tf_1 = max(t0_2, t1_);
    float a_28 = max(max(tn_2.x, tn_2.y), max(tn_2.z, 0.0));
    float b_23 = min(min(tf_1.x, tf_1.y), min(tf_1.z, best));
    return ((a_28 <= b_23) ? a_28 : CL_BIG);
}

ClHit cl_trace(ClInst ins_2, vec3 ro_1, vec3 rd_7, float tmax, bool any_, float t_11, uint flags_1) {
    bool local_72 = false;
    float ylim_1 = CL_BIG;
    bool local_73 = false;
    ClHit h_1 = ClHit(0.0, 0u, vec2(0.0));
    bool local_74 = false;
    bool local_75 = false;
    bool local_76 = false;
    uint stack[24] = uint[24](0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u, 0u);
    float dist[24] = float[24](0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    uint sp = 0u;
    uint cur = 0u;
    uint next = 0u;
    uint i_14 = 0u;
    bool local_77 = false;
    bool local_78 = false;
    bool local_79 = false;
    bool local_80 = false;
    bool local_81 = false;
    vec3 rl_1 = (((ro_1 - ins_2.p) * ins_2.r) / vec3(ins_2.s));
    vec3 rdl_2 = ((rd_7 * ins_2.r) / vec3(ins_2.s));
    uint hb_4 = (CL_MESH + (16u * ins_2.mesh));
    uint _e24 = md_at(hb_4);
    uint _e27 = md_at((hb_4 + 1u));
    uint _e30 = md_at((hb_4 + 3u));
    vec3 _e33 = cl_v3_((hb_4 + 4u));
    vec3 _e36 = cl_v3_((hb_4 + 7u));
    vec3 qs_1 = (_e36 * 0.0009775171);
    vec3 safe = mix(rdl_2, vec3(1e-9), lessThan(abs(rdl_2), vec3(1e-9)));
    vec3 inv_2 = (vec3(1.0) / safe);
    if (!((t_11 >= CL_BURST))) {
        local_72 = ((flags_1 & 4u) != 0u);
    } else {
        local_72 = true;
    }
    bool cutting = local_72;
    float _e69 = cl_f(((CL_INST + (CL_REC * ins_2.g)) + 11u));
    if (cutting) {
        local_73 = (t_11 > _e69);
    } else {
        local_73 = false;
    }
    bool _e74 = local_73;
    if (_e74) {
        float gone_1 = smoothstep((_e69 + CL_SWEEP), ((_e69 + CL_SWEEP) + 0.6), t_11);
        float _e89 = cl_f(((CL_INST + (CL_REC * ins_2.g)) + 13u));
        ylim_1 = ((((_e89 * (1.0 - clamp(((t_11 - _e69) / CL_SWEEP), 0.0, 1.0))) - (80.0 * gone_1)) / ins_2.s) + 0.001);
    }
    h_1.t = tmax;
    h_1.tri = 0u;
    h_1.uv = vec2(0.0);
    float _e115 = cl_f((hb_4 + 14u));
    if ((_e115 > 0.0)) {
        vec3 _e120 = cl_v3_((hb_4 + 10u));
        vec3 oc = (rl_1 - _e120);
        float aa = dot(rdl_2, rdl_2);
        float bb = dot(oc, rdl_2);
        float disc = ((bb * bb) - (aa * (dot(oc, oc) - (_e115 * _e115))));
        if ((disc > 0.0)) {
            float tb_2 = ((-(bb) - sqrt(disc)) / aa);
            if ((tb_2 > 0.002)) {
                float _e141 = h_1.t;
                local_74 = (tb_2 < _e141);
            } else {
                local_74 = false;
            }
            bool _e144 = local_74;
            if (_e144) {
                if (cutting) {
                    ClCut _e152 = cl_cut(ins_2, (rl_1 + (rdl_2 * tb_2)), t_11, flags_1, false);
                    local_76 = (_e152.d < 0.0);
                } else {
                    local_76 = false;
                }
                bool _e157 = local_76;
                local_75 = !(_e157);
            } else {
                local_75 = false;
            }
            bool _e160 = local_75;
            if (_e160) {
                h_1.t = tb_2;
                h_1.tri = 1u;
                if (any_) {
                    ClHit _e164 = h_1;
                    return _e164;
                }
            }
        }
    }
    float _e166 = h_1.t;
    float _e167 = ylim_1;
    float _e168 = cl_slab(_e24, _e33, qs_1, rl_1, inv_2, _e166, _e167);
    if ((_e168 >= CL_BIG)) {
        ClHit _e171 = h_1;
        return _e171;
    }
    while(true) {
        uint _e178 = cur;
        uint _e184 = md_at(((_e24 + (_e178 * 3u)) + 2u));
        uint cnt = (_e184 >> 28u);
        uint l_1 = (_e184 & 268435455u);
        next = 4294967295u;
        if ((cnt > 0u)) {
            i_14 = 0u;
            bool loop_init_12 = true;
            while(true) {
                if (!loop_init_12) {
                    uint _e294 = i_14;
                    i_14 = (_e294 + 1u);
                }
                loop_init_12 = false;
                uint _e195 = i_14;
                if ((_e195 < cnt)) {
                } else {
                    break;
                }
                {
                    uint _e197 = i_14;
                    uint tb_3 = (_e27 + ((l_1 + _e197) * 2u));
                    uint _e202 = md_at(tb_3);
                    uint _e208 = md_at((_e30 + ((_e202 & 65535u) * 3u)));
                    vec3 _e209 = cl_q(_e208);
                    vec3 v0_1 = (_e33 + (_e209 * qs_1));
                    uint _e217 = md_at((_e30 + ((_e202 >> 16u) * 3u)));
                    vec3 _e218 = cl_q(_e217);
                    vec3 e1_1 = ((_e33 + (_e218 * qs_1)) - v0_1);
                    uint _e224 = md_at((tb_3 + 1u));
                    uint _e230 = md_at((_e30 + ((_e224 & 65535u) * 3u)));
                    vec3 _e231 = cl_q(_e230);
                    vec3 e2_1 = ((_e33 + (_e231 * qs_1)) - v0_1);
                    vec3 pv_2 = cross(rdl_2, e2_1);
                    float det = dot(e1_1, pv_2);
                    if ((abs(det) < 1e-9)) {
                        continue;
                    }
                    float id = (1.0 / det);
                    vec3 tv = (rl_1 - v0_1);
                    float u_24 = (dot(tv, pv_2) * id);
                    if (!((u_24 < 0.0))) {
                        local_77 = (u_24 > 1.0);
                    } else {
                        local_77 = true;
                    }
                    bool _e253 = local_77;
                    if (_e253) {
                        continue;
                    }
                    vec3 qv = cross(tv, e1_1);
                    float v_11 = (dot(rdl_2, qv) * id);
                    if (!((v_11 < 0.0))) {
                        local_78 = ((u_24 + v_11) > 1.0);
                    } else {
                        local_78 = true;
                    }
                    bool _e266 = local_78;
                    if (_e266) {
                        continue;
                    }
                    float th_2 = (dot(e2_1, qv) * id);
                    if ((th_2 > 0.002)) {
                        float _e274 = h_1.t;
                        local_79 = (th_2 < _e274);
                    } else {
                        local_79 = false;
                    }
                    bool _e277 = local_79;
                    if (_e277) {
                        if (cutting) {
                            ClCut _e283 = cl_cut(ins_2, (rl_1 + (rdl_2 * th_2)), t_11, flags_1, false);
                            local_80 = (_e283.d < 0.0);
                        } else {
                            local_80 = false;
                        }
                        bool _e288 = local_80;
                        if (_e288) {
                            continue;
                        }
                        h_1.t = th_2;
                        h_1.tri = tb_3;
                        h_1.uv = vec2(u_24, v_11);
                        if (any_) {
                            ClHit _e293 = h_1;
                            return _e293;
                        }
                    }
                }
            }
        } else {
            float _e301 = h_1.t;
            float _e302 = ylim_1;
            float _e303 = cl_slab((_e24 + (l_1 * 3u)), _e33, qs_1, rl_1, inv_2, _e301, _e302);
            float _e310 = h_1.t;
            float _e311 = ylim_1;
            float _e312 = cl_slab((_e24 + ((l_1 + 1u) * 3u)), _e33, qs_1, rl_1, inv_2, _e310, _e311);
            if ((_e303 < CL_BIG)) {
                local_81 = (_e312 < CL_BIG);
            } else {
                local_81 = false;
            }
            bool _e320 = local_81;
            if (_e320) {
                bool near_l = (_e303 <= _e312);
                next = (near_l ? l_1 : (l_1 + 1u));
                uint _e325 = sp;
                stack[_e325] = (near_l ? (l_1 + 1u) : l_1);
                uint _e330 = sp;
                dist[_e330] = (near_l ? _e312 : _e303);
                uint _e333 = sp;
                sp = (_e333 + 1u);
            } else {
                if ((_e303 < CL_BIG)) {
                    next = l_1;
                } else {
                    if ((_e312 < CL_BIG)) {
                        next = (l_1 + 1u);
                    }
                }
            }
        }
        uint _e342 = next;
        if ((_e342 == 4294967295u)) {
            while(true) {
                uint _e345 = sp;
                if ((_e345 == 0u)) {
                    break;
                }
                uint _e348 = sp;
                sp = (_e348 - 1u);
                uint _e351 = sp;
                float _e353 = dist[_e351];
                float _e355 = h_1.t;
                if ((_e353 < _e355)) {
                    uint _e357 = sp;
                    uint _e359 = stack[_e357];
                    next = _e359;
                    break;
                }
            }
            uint _e360 = next;
            if ((_e360 == 4294967295u)) {
                break;
            }
        }
        uint _e363 = next;
        cur = _e363;
    }
    ClHit _e364 = h_1;
    return _e364;
}

vec3 cl_oct(uint w_7) {
    vec3 n_6 = vec3(0.0);
    vec2 f_21 = ((vec2(float((w_7 & 4095u)), float(((w_7 >> 12u) & 4095u))) * 0.0004884005) - vec2(1.0));
    n_6 = vec3(f_21.x, f_21.y, ((1.0 - abs(f_21.x)) - abs(f_21.y)));
    float _e27 = n_6.z;
    float k_31 = max(-(_e27), 0.0);
    float _e33 = n_6.x;
    float _e36 = n_6.x;
    n_6.x = (_e33 + ((_e36 >= 0.0) ? -(k_31) : k_31));
    float _e43 = n_6.y;
    float _e46 = n_6.y;
    n_6.y = (_e43 + ((_e46 >= 0.0) ? -(k_31) : k_31));
    vec3 _e51 = n_6;
    return normalize(_e51);
}

vec4 cl_rgba(uint w_8) {
    return (vec4(float((w_8 & 255u)), float(((w_8 >> 8u) & 255u)), float(((w_8 >> 16u) & 255u)), float((w_8 >> 24u))) * 0.003921569);
}

ClSurf cl_surf(uint hb_1, uint tri, vec2 uv_4) {
    ClSurf o_9 = ClSurf(vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0);
    uint _e5 = md_at((hb_1 + 3u));
    uint _e6 = md_at(tri);
    uint a_29 = (_e5 + ((_e6 & 65535u) * 3u));
    uint b_24 = (_e5 + ((_e6 >> 16u) * 3u));
    uint _e19 = md_at((tri + 1u));
    uint c_46 = (_e5 + ((_e19 & 65535u) * 3u));
    vec3 w_18 = vec3(((1.0 - uv_4.x) - uv_4.y), uv_4.x, uv_4.y);
    vec3 _e35 = cl_v3_((hb_1 + 7u));
    uint _e36 = md_at(a_29);
    vec3 _e37 = cl_q(_e36);
    vec3 p0_4 = (_e37 * _e35);
    uint _e41 = md_at(b_24);
    vec3 _e42 = cl_q(_e41);
    uint _e45 = md_at(c_46);
    vec3 _e46 = cl_q(_e45);
    o_9.ng = normalize(cross(((_e42 * _e35) - p0_4), ((_e46 * _e35) - p0_4)));
    uint _e53 = md_at((a_29 + 1u));
    uint _e56 = md_at((b_24 + 1u));
    uint _e59 = md_at((c_46 + 1u));
    vec3 _e61 = cl_oct(_e53);
    vec3 _e64 = cl_oct(_e56);
    vec3 _e68 = cl_oct(_e59);
    o_9.n = normalize((((_e61 * w_18.x) + (_e64 * w_18.y)) + (_e68 * w_18.z)));
    o_9.ao = ((((float((_e53 >> 24u)) * w_18.x) + (float((_e56 >> 24u)) * w_18.y)) + (float((_e59 >> 24u)) * w_18.z)) * 0.003921569);
    uint _e95 = md_at((a_29 + 2u));
    vec4 _e96 = cl_rgba(_e95);
    uint _e101 = md_at((b_24 + 2u));
    vec4 _e102 = cl_rgba(_e101);
    uint _e108 = md_at((c_46 + 2u));
    vec4 _e109 = cl_rgba(_e108);
    vec4 k_32 = (((_e96 * w_18.x) + (_e102 * w_18.y)) + (_e109 * w_18.z));
    o_9.col = k_32.xyz;
    o_9.glow = k_32.w;
    ClSurf _e117 = o_9;
    return _e117;
}

vec2 cl_run(float a1_, float t_12, float t2_) {
    bool local_82 = false;
    float s1_4 = (clamp((a1_ / 2.4), 0.0, 1.0) * 2.35);
    float s2_1 = (clamp(((t_12 - t2_) / (CL_HIT - t2_)), 0.0, 1.0) * 4.35);
    float p1_ = ((floor(s1_4) + smoothstep(0.0, 0.35, fract(s1_4))) / 3.0);
    float p2_ = ((floor(s2_1) + smoothstep(0.0, 0.35, fract(s2_1))) / 5.0);
    if ((t_12 >= t2_)) {
        local_82 = (t_12 < CL_HIT);
    } else {
        local_82 = false;
    }
    bool _e54 = local_82;
    float fresh = (_e54 ? exp((-(fract(s2_1)) * 4.0)) : (exp((-(fract(s1_4)) * 5.0)) * step(s1_4, 2.349)));
    return vec2(((0.32 * p1_) + (0.68 * p2_)), ((a1_ <= 0.0) ? 0.0 : fresh));
}

float cl_vs(uint s_6, vec2 p_23) {
    vec2 f_22 = floor(p_23);
    vec2 u0_ = (p_23 - f_22);
    vec2 u_25 = ((u0_ * u0_) * (vec2(3.0) - (2.0 * u0_)));
    ivec2 i_38 = ivec2(f_22);
    float _e15 = cl_unit(s_6, i_38.x, 6, i_38.y);
    float _e21 = cl_unit(s_6, (i_38.x + 1), 6, i_38.y);
    float _e29 = cl_unit(s_6, i_38.x, 6, (i_38.y + 1));
    float _e37 = cl_unit(s_6, (i_38.x + 1), 6, (i_38.y + 1));
    return mix(mix(_e15, _e21, u_25.x), mix(_e29, _e37, u_25.x), u_25.y);
}

int cl_fr_id(float k_14) {
    return (((int(k_14) % 9) + 9) % 9);
}

ClFr cl_frac(uint s_7, vec2 q_7) {
    ClFr o_10 = ClFr(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    int sub = 0;
    int n_7 = 0;
    bool local_83 = false;
    float st = 0.0;
    float half_ = 0.0;
    float at = 0.0;
    float nr = 0.0;
    bool local_84 = false;
    bool local_85 = false;
    bool local_86 = false;
    float d_23 = max(length(q_7), 0.001);
    float arc = ((6.2831855 * d_23) / CL_FR_N);
    float _e11 = cl_vs(s_7, (q_7 * 0.11));
    float _e20 = cl_vs((s_7 + 97u), (q_7 * 0.5));
    float warp = (((3.4 * (_e11 - 0.5)) + (0.7 * (_e20 - 0.5))) * min((d_23 / 7.0), 1.0));
    float u_26 = (((atan(q_7.y, q_7.x) / 6.2831855) * CL_FR_N) + (warp / arc));
    float k0_1 = floor(u_26);
    o_10.c = 0.0;
    o_10.nr = 0.0;
    o_10.x = 99.0;
    o_10.ring = 99.0;
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e239 = n_7;
            n_7 = (_e239 + 1);
        }
        loop_init_13 = false;
        int _e54 = n_7;
        if ((_e54 < 4)) {
        } else {
            break;
        }
        {
            int _e57 = n_7;
            if (!((_e57 == 1))) {
                int _e63 = n_7;
                local_83 = (_e63 == 3);
            } else {
                local_83 = true;
            }
            bool _e67 = local_83;
            float kk = (k0_1 + (_e67 ? 1.0 : 0.0));
            int _e72 = n_7;
            int _e78 = n_7;
            float side = ((_e78 < 2) ? 0.0 : ((_e72 == 2) ? 1.0 : -1.0));
            int _e83 = cl_fr_id(kk);
            float _e86 = cl_unit(s_7, _e83, 7, 9);
            float jit_3 = (0.56 * (_e86 - 0.5));
            st = 0.0;
            half_ = 0.0;
            at = 0.0;
            nr = 0.0;
            if ((side == 0.0)) {
                float _e103 = cl_unit(s_7, _e83, 7, 2);
                float d0_ = (2.2 + _e103);
                float _e108 = cl_unit(s_7, _e83, 7, 1);
                float l_2 = (12.0 + (9.0 * _e108));
                st = (smoothstep(d0_, (d0_ + 1.2), d_23) * (1.0 - smoothstep((0.6 * l_2), l_2, d_23)));
                nr = (1.0 - smoothstep(d0_, 13.0, d_23));
                float _e126 = nr;
                half_ = (0.5 + (1.1 * _e126));
                at = (kk + jit_3);
            } else {
                int b_25 = ((side > 0.0) ? 3 : 4);
                float _e138 = cl_unit(s_7, _e83, 7, b_25);
                if ((_e138 < 0.3)) {
                    continue;
                }
                float _e144 = cl_unit(s_7, _e83, 7, (b_25 + 2));
                float ds_2 = (4.0 + (7.0 * _e144));
                float _e154 = cl_unit(s_7, _e83, 7, (b_25 + 4));
                float l_3 = ((ds_2 + 4.0) + (7.0 * _e154));
                float veer = (0.4 * smoothstep(ds_2, (ds_2 + 5.0), d_23));
                at = ((kk + jit_3) + (side * veer));
                if ((d_23 > (ds_2 + 0.5))) {
                    local_84 = (d_23 < l_3);
                } else {
                    local_84 = false;
                }
                bool _e173 = local_84;
                if (_e173) {
                    float _e176 = at;
                    float _e178 = at;
                    local_85 = ((side > 0.0) ? (u_26 > _e178) : (_e176 > u_26));
                } else {
                    local_85 = false;
                }
                bool _e184 = local_85;
                if (_e184) {
                    int _e185 = sub;
                    sub = (_e185 | ((side > 0.0) ? 1 : 2));
                }
                st = (smoothstep(ds_2, (ds_2 + 1.0), d_23) * (1.0 - smoothstep((0.5 * (ds_2 + l_3)), l_3, d_23)));
                nr = (1.0 - smoothstep(ds_2, 16.0, d_23));
                float _e206 = nr;
                half_ = (0.4 + (0.5 * _e206));
            }
            float _e211 = st;
            if ((_e211 < 0.02)) {
                continue;
            }
            float _e214 = at;
            float _e220 = half_;
            float x_18 = (((abs((u_26 - _e214)) * arc) * CL_K) / _e220);
            float _e222 = st;
            float c_47 = (_e222 * (1.0 - x_18));
            float _e227 = o_10.c;
            if ((c_47 > _e227)) {
                o_10.c = c_47;
                float _e231 = nr;
                o_10.nr = _e231;
            }
            float _e232 = st;
            if ((_e232 > 0.3)) {
                float _e237 = o_10.x;
                o_10.x = min(_e237, x_18);
            }
        }
    }
    int _e242 = cl_fr_id(k0_1);
    int _e245 = sub;
    int pid = ((_e242 * 4) + _e245);
    float _e249 = cl_unit(s_7, pid, 11, 0);
    float _e254 = cl_vs((s_7 + 5u), (q_7 * 0.14));
    float v_12 = (((d_23 + (3.2 * (_e254 - 0.5))) / CL_FR_RING) + _e249);
    float j_1 = floor(v_12);
    float fr_2 = (v_12 - j_1);
    if ((d_23 > 3.0)) {
        float _e274 = cl_unit(s_7, pid, 8, int(floor((v_12 + 0.5))));
        local_86 = (_e274 > 0.45);
    } else {
        local_86 = false;
    }
    bool _e278 = local_86;
    if (_e278) {
        o_10.ring = ((min(fr_2, (1.0 - fr_2)) * CL_FR_RING) * CL_K);
    }
    float _e290 = cl_unit(s_7, pid, 9, int(j_1));
    o_10.p = _e290;
    float _e294 = cl_unit(s_7, pid, 10, int(j_1));
    o_10.p2_ = _e294;
    float _e300 = o_10.p2_;
    float _e305 = o_10.p2_;
    o_10.ramp = ((_e305 < 0.4) ? fr_2 : ((_e300 < 0.8) ? (1.0 - fr_2) : (u_26 - k0_1)));
    o_10.dj = (((j_1 + 0.5) - _e249) * CL_FR_RING);
    ClFr _e315 = o_10;
    return _e315;
}

float cl_surge_r(float tt) {
    return ((470.0 * (1.0 - exp((-(tt) * 0.8)))) + (12.0 * tt));
}

float cl_surge_k(vec2 xz, float tt_1) {
    float _e2 = seed_v();
    float s_27 = (fract((_e2 * 0.6180339)) * 61.0);
    vec2 dir_4 = (xz / vec2(max(length(xz), 1.0)));
    float _e19 = vnoise(((dir_4 * 1.15) + vec2(s_27, (3.0 + s_27))));
    float _e28 = vnoise(((dir_4 * 3.3) + vec2((7.0 - s_27), s_27)));
    float lobe = ((_e19 * 0.65) + (_e28 * 0.35));
    float _e45 = vnoise((((xz * 0.03) + (dir_4 * 2.0)) + vec2((s_27 * 1.3), (9.0 - (tt_1 * 0.15)))));
    return ((0.74 + (0.52 * lobe)) + ((0.1 * (_e45 - 0.5)) * smoothstep(0.2, 1.5, tt_1)));
}

vec3 cl_ground(vec3 w0_2, float t_13) {
    vec3 col = vec3(0.0);
    uint g_9 = 0u;
    bool local_87 = false;
    bool local_88 = false;
    bool local_89 = false;
    bool local_90 = false;
    bool local_91 = false;
    bool local_92 = false;
    bool local_93 = false;
    vec3 w_19 = (w0_2 / vec3(4.4));
    float _e15 = _group_0_binding_4_fs.sun.y;
    vec3 dust = (vec3(0.62, 0.52, 0.4) * (0.06 + (0.94 * clamp(((_e15 * 2.5) + 0.35), 0.0, 1.0))));
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            uint _e652 = g_9;
            g_9 = (_e652 + 1u);
        }
        loop_init_14 = false;
        uint _e28 = g_9;
        if ((_e28 < CL_NG)) {
        } else {
            break;
        }
        {
            uint _e33 = g_9;
            uint b_26 = (CL_INST + (CL_REC * _e33));
            float _e38 = cl_f((b_26 + 10u));
            float _e41 = cl_f((b_26 + 23u));
            float _e44 = cl_f((b_26 + 9u));
            float uni = step(_e41, t_13);
            float big_1 = (1.0 + (0.6 * uni));
            float a1_2 = (t_13 - _e38);
            float a_30 = (t_13 - ((t_13 >= _e41) ? _e41 : _e38));
            uint _e54 = md_at(b_26);
            vec3 _e56 = cl_j(_e54, 11u);
            vec3 _e58 = cl_j(_e54, 14u);
            vec3 fm = (0.5 * (_e56 + _e58));
            uint _e62 = g_9;
            mat3x3 _e63 = cl_a(_e62);
            float _e70 = cl_f((b_26 + 2u));
            vec3 _e75 = cl_v3_((b_26 + 4u));
            vec3 foot = (((_e63 * (vec3(fm.x, 0.0, fm.z) * _e70)) + _e75) / vec3(4.4));
            float d_24 = length((w_19.xz - foot.xz));
            vec3 _e86 = cl_v3_((b_26 + 44u));
            vec3 pt_1 = (_e86 / vec3(4.4));
            float dp_1 = length((w_19.xz - pt_1.xz));
            if ((a_30 > 0.0)) {
                local_87 = (a_30 < 3.0);
            } else {
                local_87 = false;
            }
            bool _e101 = local_87;
            if (_e101) {
                float r_16 = (4.0 + (((24.0 * big_1) * a_30) * (1.0 - (0.2 * a_30))));
                float ring_1 = exp(-(pow(((dp_1 - r_16) / (1.8 + (1.2 * a_30))), 2.0)));
                vec3 _e122 = col;
                uint _e135 = g_9;
                float _e139 = vnoise(((w_19.xz * 0.4) - vec2(float(_e135))));
                col = (_e122 + (((((dust * ring_1) * (1.0 - (a_30 / 3.0))) * 0.4) * big_1) * (0.6 + (0.8 * _e139))));
            }
            uint _e146 = g_9;
            float _e147 = cl_tb(_e146);
            float ab_4 = (t_13 - _e147);
            if ((ab_4 > 0.0)) {
                local_88 = (ab_4 < 3.0);
            } else {
                local_88 = false;
            }
            bool _e156 = local_88;
            if (_e156) {
                float r_17 = (4.0 + ((46.0 * ab_4) * (1.0 - (0.2 * ab_4))));
                float ring_2 = exp(-(pow(((dp_1 - r_17) / (2.2 + (1.6 * ab_4))), 2.0)));
                vec3 _e176 = col;
                uint _e188 = g_9;
                float _e192 = vnoise(((w_19.xz * 0.4) - vec2(float(_e188))));
                col = ((_e176 + ((((dust * ring_2) * (1.0 - (ab_4 / 3.0))) * 0.8) * (0.6 + (0.8 * _e192)))) + (vec3(0.1, 1.0, 0.4) * ((1.0 * exp((-(dp_1) / 13.0))) * exp((-(ab_4) * 1.4)))));
            }
            if ((a1_2 > 0.0)) {
                float tl = clamp((a1_2 / 1.1), 0.0, 1.0);
                float front = ((34.0 * (1.0 - exp((-(a1_2) * 1.8)))) + ((14.0 * uni) * (1.0 - exp((-(a_30) * 1.8)))));
                vec2 q_19 = (w_19.xz - pt_1.xz);
                uint _e246 = g_9;
                float _e252 = vnoise(((q_19 * 0.22) + vec2((float(_e246) * 7.0))));
                float n1_1 = abs(((_e252 * 2.0) - 1.0));
                uint _e260 = g_9;
                float _e266 = vnoise(((q_19 * 0.5) - vec2((float(_e260) * 3.0))));
                float n2_2 = abs(((_e266 * 2.0) - 1.0));
                float fan = ((exp(((-(n1_1) * n1_1) * 90.0)) * 0.85) + (exp(((-(n2_2) * n2_2) * 260.0)) * 0.5));
                vec3 _e287 = col;
                col = (_e287 + (((((vec3(0.1, 1.0, 0.4) * fan) * smoothstep(front, (front * 0.5), dp_1)) * exp((-(dp_1) / 22.0))) * (0.55 + ((2.2 * big_1) * exp((-(a_30) * 1.6))))) * tl));
                vec2 ax_4 = -(pt_1.xz);
                float len_2 = max(length(ax_4), 1.0);
                vec2 u_27 = (ax_4 / vec2(len_2));
                vec2 rel = (w_19.xz - pt_1.xz);
                float sp_2 = dot(rel, u_27);
                uint _e332 = g_9;
                float _e337 = vnoise(vec2((sp_2 * 0.18), (float(_e332) * 5.0)));
                float off_2 = (dot(rel, vec2(-(u_27.y), u_27.x)) - ((_e337 - 0.5) * 7.0));
                vec2 _e344 = cl_run(a1_2, t_13, CL_T2_);
                float grow = (_e344.x * len_2);
                if ((sp_2 > 0.0)) {
                    local_89 = (sp_2 < grow);
                } else {
                    local_89 = false;
                }
                bool _e353 = local_89;
                if (_e353) {
                    float w0_3 = (0.85 + (0.45 * sin((sp_2 * 0.7))));
                    float tip = exp((-((grow - sp_2)) * 0.16));
                    float hot_2 = ((((0.9 + ((2.4 * tip) * (0.35 + _e344.y))) + (1.5 * _e344.y)) + ((1.6 * uni) * exp((-(a_30) * 1.6)))) + ((2.5 * step(CL_HIT, t_13)) * exp((-((t_13 - CL_HIT)) * 1.1))));
                    float fk = floor((sp_2 / 9.0));
                    float fs_1 = (sp_2 - (fk * 9.0));
                    uint _e404 = g_9;
                    float _e409 = hash21_(vec2(fk, (float(_e404) + 3.0)));
                    float sgn = ((_e409 > 0.5) ? 1.0 : -1.0);
                    uint _e421 = g_9;
                    float _e427 = vnoise(vec2((fs_1 * 0.5), (fk + (float(_e421) * 9.0))));
                    float fo = ((off_2 - ((sgn * fs_1) * 0.75)) - ((_e427 - 0.5) * 2.0));
                    float fork = (((exp(((-(fo) * fo) / 0.2)) * (1.0 - smoothstep(3.0, 8.0, fs_1))) * step(((fk * 9.0) + 8.0), grow)) * 0.7);
                    vec3 _e452 = col;
                    col = (_e452 + ((((mix(vec3(0.1, 1.0, 0.45), vec3(0.6, 1.0, 0.75), clamp((tip * _e344.y), 0.0, 1.0)) * exp(((-(off_2) * off_2) / (w0_3 * w0_3)))) + (vec3(0.1, 1.0, 0.45) * (fork + (0.12 * exp(((-(off_2) * off_2) / ((w0_3 * w0_3) * 30.0))))))) * hot_2) * (0.75 + (0.25 * sin(((t_13 * 3.0) - (sp_2 * 0.3)))))));
                }
            }
            float a2_ = (t_13 - _e44);
            if ((a2_ > -0.4)) {
                local_90 = (a2_ < 9.5);
            } else {
                local_90 = false;
            }
            bool _e508 = local_90;
            if (_e508) {
                float up_4 = (smoothstep(-0.4, 0.8, a2_) * (1.0 - smoothstep(6.0, 9.5, a2_)));
                vec2 q_20 = (w_19.xz - foot.xz);
                uint _e521 = g_9;
                float _e522 = cl_rise(_e521, t_13);
                float reach_1 = (7.0 + (17.0 * _e522));
                if ((d_24 < reach_1)) {
                    uint _e529 = g_9;
                    ClFr _e531 = cl_frac((11u + _e529), q_20);
                    float glow_2 = ((1.3 * clamp((_e531.c * 3.0), 0.0, 1.0)) + (0.3 * exp((-(_e531.x) * 0.9))));
                    float early = (smoothstep(-0.4, 0.3, a2_) * (1.0 - smoothstep(1.2, 4.0, a2_)));
                    vec3 _e555 = col;
                    col = (_e555 + ((((vec3(0.1, 1.0, 0.4) * ((glow_2 * (1.0 + (1.6 * early))) + ((1.1 * early) * exp(((-(d_24) / (0.6 * reach_1)) - (0.4 * _e531.x)))))) * smoothstep(reach_1, (reach_1 * 0.35), d_24)) * up_4) * (1.1 + (0.4 * sin(((t_13 * 4.0) + (d_24 * 0.5)))))));
                }
            }
            uint _e596 = g_9;
            vec2 _e597 = cl_stomps(_e596);
            float js = (t_13 - ((t_13 >= _e597.y) ? _e597.y : _e597.x));
            if ((js > 0.0)) {
                local_91 = (js < 2.0);
            } else {
                local_91 = false;
            }
            bool _e611 = local_91;
            if (_e611) {
                float r_18 = (4.0 + ((13.0 * js) * (1.0 - (0.2 * js))));
                vec3 _e621 = col;
                uint _e641 = g_9;
                float _e645 = vnoise(((w_19.xz * 0.5) + vec2(float(_e641))));
                col = (_e621 + ((((dust * exp(-(pow(((d_24 - r_18) / (1.5 + js)), 2.0)))) * (1.0 - (js / 2.0))) * 0.3) * (0.6 + (0.8 * _e645))));
            }
        }
    }
    float tt_6 = (t_13 - CL_HIT);
    float d_25 = length(w_19.xz);
    if ((tt_6 > -1.4)) {
        local_92 = (tt_6 <= 0.0);
    } else {
        local_92 = false;
    }
    bool _e666 = local_92;
    if (_e666) {
        local_93 = (d_25 < 40.0);
    } else {
        local_93 = false;
    }
    bool _e672 = local_93;
    if (_e672) {
        float b_27 = smoothstep(-1.4, 0.0, tt_6);
        float _e683 = vnoise(((w_19.xz * 0.42) + vec2(3.0, 7.0)));
        float n1_2 = abs(((_e683 * 2.0) - 1.0));
        float _e696 = vnoise(((w_19.xz * 1.1) - vec2(5.0, 1.0)));
        float n2_3 = abs(((_e696 * 2.0) - 1.0));
        float web = (exp(((-(n1_2) * n1_2) * 70.0)) + (0.6 * exp(((-(n2_3) * n2_3) * 160.0))));
        float reach_2 = (4.0 + (18.0 * b_27));
        float fl_2 = (0.8 + (0.2 * sin(((t_13 * 31.0) + (d_25 * 0.9)))));
        vec3 _e729 = col;
        col = (_e729 + (vec3(0.2, 1.0, 0.5) * ((((web * smoothstep(reach_2, (reach_2 * 0.3), d_25)) * (0.6 + ((3.0 * b_27) * b_27))) * fl_2) + ((((exp((-(d_25) / (2.0 + (5.0 * b_27)))) * 4.0) * b_27) * b_27) * b_27))));
    }
    if ((tt_6 > 0.0)) {
        float pulse = (0.7 + (0.3 * sin(((t_13 * 1.3) - (d_25 * 0.25)))));
        float pit = ((exp((-(d_25) / 6.0)) * (1.6 * max(exp((-(tt_6) * 0.25)), (0.35 * pulse)))) + ((exp((-(d_25) / 12.0)) * 3.0) * exp((-(tt_6) * 1.6))));
        float _e806 = vnoise(((w_19.xz * 0.3) + vec2(11.0, 4.0)));
        float vn = abs(((_e806 * 2.0) - 1.0));
        float veins = ((((exp(((-(vn) * vn) * 120.0)) * smoothstep(36.0, (36.0 * 0.4), d_25)) * 0.9) * max(exp((-(tt_6) * 0.22)), (0.3 * pulse))) * (0.75 + (0.25 * sin(((t_13 * 2.2) + (d_25 * 0.4))))));
        vec3 _e842 = col;
        col = (_e842 + ((vec3(0.15, 1.0, 0.45) * (pit + veins)) * smoothstep(0.0, 0.08, tt_6)));
        if ((tt_6 < 8.0)) {
            float _e856 = cl_surge_r(tt_6);
            float _e858 = cl_surge_k(w0_2.xz, tt_6);
            float r_19 = ((_e856 * _e858) / CL_K);
            float ring_3 = exp(-(pow(((d_25 - r_19) / (3.0 + (2.2 * tt_6))), 2.0)));
            float _e880 = fbm(((w_19.xz * 0.06) + vec2((tt_6 * 0.3), 0.0)));
            float n_16 = (0.45 + (0.8 * _e880));
            vec3 _e885 = col;
            float _e891 = _group_0_binding_4_fs.sun.y;
            col = (_e885 + (((((mix(dust, (vec3(1.0) * (0.06 + (0.94 * clamp(((_e891 * 2.5) + 0.35), 0.0, 1.0)))), 0.12) * ring_3) * n_16) * (1.0 - smoothstep(3.0, 8.0, tt_6))) * smoothstep(0.05, 0.3, tt_6)) * 0.5));
        }
    }
    vec3 _e919 = col;
    return (_e919 * (1.0 - smoothstep(31.0, 33.9, t_13)));
}

float cl_puff(vec3 ro_2, vec3 rd_8, float tmax_1, vec3 c_14, float R_1, float flat_, float env, float seed_19, float tm) {
    bool local_94 = false;
    vec3 k_33 = vec3(1.0, (1.0 / flat_), 1.0);
    vec3 o_23 = ((ro_2 - c_14) * k_33);
    vec3 dd_3 = (rd_8 * k_33);
    float aa_1 = dot(dd_3, dd_3);
    float b_28 = dot(o_23, dd_3);
    float disc_1 = ((b_28 * b_28) - (aa_1 * (dot(o_23, o_23) - (R_1 * R_1))));
    if (!((env <= 0.002))) {
        local_94 = (disc_1 <= 0.0);
    } else {
        local_94 = true;
    }
    bool _e33 = local_94;
    if (_e33) {
        return 0.0;
    }
    float sq = sqrt(disc_1);
    float t0_3 = max(((-(b_28) - sq) / aa_1), 0.0);
    float t1_1 = min(((-(b_28) + sq) / aa_1), tmax_1);
    if ((t1_1 <= t0_3)) {
        return 0.0;
    }
    float ch = (((t1_1 - t0_3) * sqrt(aa_1)) / (2.0 * R_1));
    vec3 pm = (ro_2 + (rd_8 * (0.5 * (t0_3 + t1_1))));
    float _e67 = fbm3_(((pm * 0.036363635) + vec3(seed_19, (-(tm) * 0.3), (seed_19 * 1.7))));
    float e_12 = clamp((((ch * 1.7) - 0.2) + ((_e67 - 0.5) * 1.7)), 0.0, 1.0);
    return ((((e_12 * e_12) * (3.0 - (2.0 * e_12))) * (0.55 + (0.45 * _e67))) * env);
}

vec2 cl_cyl(vec3 ro_3, vec3 rd_9, vec2 c_15, float R_2, float y0_, float y1_) {
    vec2 oc_1 = (ro_3.xz - c_15);
    float a_31 = max(dot(rd_9.xz, rd_9.xz), 1e-8);
    float b_29 = dot(oc_1, rd_9.xz);
    float disc_2 = ((b_29 * b_29) - (a_31 * (dot(oc_1, oc_1) - (R_2 * R_2))));
    if ((disc_2 <= 0.0)) {
        return vec2(1.0, 0.0);
    }
    float sq_1 = sqrt(disc_2);
    float ry = ((abs(rd_9.y) < 1e-6) ? 1e-6 : rd_9.y);
    float ya_1 = ((y0_ - ro_3.y) / ry);
    float yb = ((y1_ - ro_3.y) / ry);
    return vec2(max(max(((-(b_29) - sq_1) / a_31), 0.0), min(ya_1, yb)), min(((-(b_29) + sq_1) / a_31), max(ya_1, yb)));
}

float cl_hug(vec3 p_24, float gy, vec4 lp_1) {
    vec2 dl_2 = (p_24.xz - lp_1.xz);
    return (gy + (((lp_1.y - gy) * lp_1.w) * exp((-(dot(dl_2, dl_2)) / 6400.0))));
}

float cl_jit(float salt) {
    vec2 _e2 = cl_px;
    float _e6 = _group_0_binding_4_fs.time.x;
    float _e13 = _group_0_binding_4_fs.time.x;
    float _e24 = fh31_(vec3(_e2, (floor((_e6 * 60.0)) - (1024.0 * floor((floor((_e13 * 60.0)) / 1024.0))))));
    return fract((_e24 + salt));
}

vec4 cl_gc(vec3 ro_4, vec3 rd_10, float tmax_2, vec3 c_16, float rf_1, float hw, float a_14, float env_1, float grn, float seed_20, vec4 lp_2, vec3 L_1, vec3 lt) {
    vec3 acc_1 = vec3(0.0);
    float tr_1 = 1.0;
    int i_15 = 0;
    bool local_95 = false;
    if ((env_1 < 0.003)) {
        return vec4(0.0);
    }
    float lo_5 = (min(c_16.y, ((lp_2.w > 0.5) ? lp_2.y : c_16.y)) - 32.0);
    float hi_4 = (max(c_16.y, ((lp_2.w > 0.5) ? lp_2.y : c_16.y)) + (hw * 3.2));
    vec2 _e43 = cl_cyl(ro_4, rd_10, c_16.xz, ((rf_1 * 1.36) + 4.0), lo_5, hi_4);
    float t0_4 = _e43.x;
    float t1_2 = min(_e43.y, tmax_2);
    if ((t1_2 <= t0_4)) {
        return vec4(0.0);
    }
    int n_17 = min(max(int(((t1_2 - t0_4) / 10.0)), 6), 14);
    float dt_4 = ((t1_2 - t0_4) / float(n_17));
    float _e63 = cl_jit(fract((seed_20 * 0.37)));
    float jit_4 = (0.5 + (0.7 * (_e63 - 0.5)));
    vec2 Lx = normalize((L_1.xz + vec2(0.0001)));
    vec3 sk_1 = vec3((seed_20 * 17.0), 0.0, (seed_20 * 9.0));
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            int _e348 = i_15;
            i_15 = (_e348 + 1);
        }
        loop_init_15 = false;
        int _e88 = i_15;
        if ((_e88 < n_17)) {
        } else {
            break;
        }
        {
            int _e90 = i_15;
            vec3 p_30 = (ro_4 + (rd_10 * (t0_4 + (dt_4 * (float(_e90) + jit_4)))));
            vec3 q_21 = (p_30 - c_16);
            float r_20 = length(q_21.xz);
            float _e102 = cl_hug(p_30, c_16.y, lp_2);
            float h_10 = (p_30.y - _e102);
            if (!((h_10 < -32.0))) {
                local_95 = (h_10 > (hw * 3.2));
            } else {
                local_95 = true;
            }
            bool _e113 = local_95;
            if (_e113) {
                continue;
            }
            if (((((1.335 * rf_1) - r_20) - (0.3 * max(h_10, 0.0))) < 0.0)) {
                continue;
            }
            vec2 out_1 = (((q_21.xz / vec2(max(r_20, 1.0))) * rf_1) * 0.18);
            vec3 w_20 = ((p_30 - vec3(out_1.x, 0.0, out_1.y)) + sk_1);
            float _e149 = vnoise3_(((w_20 * vec3(0.05263158, 0.083333336, 0.05263158)) + vec3(0.0, (-0.5 * a_14), 0.0)));
            float _e158 = vnoise3_(((w_20 * 0.024390243) + vec3(3.0, (-0.25 * a_14), 9.0)));
            float _e167 = vnoise3_(((w_20 * 0.14285715) + vec3(7.0, (-0.9 * a_14), 2.0)));
            float s_28 = (((((rf_1 - r_20) + (((_e149 - 0.5) * 0.3) * rf_1)) + (((_e158 - 0.5) * 0.25) * rf_1)) + (((_e167 - 0.5) * 0.07) * rf_1)) - (0.3 * max(h_10, 0.0)));
            if ((s_28 < (-0.06 * rf_1))) {
                continue;
            }
            float top_1 = ((((hw * (0.35 + (1.0 * _e149))) * (0.55 + (0.9 * _e158))) * (1.0 + (0.6 * smoothstep(0.0, (0.25 * rf_1), s_28)))) * (0.88 + (0.24 * _e167)));
            float up_5 = smoothstep(top_1, (top_1 * 0.6), h_10);
            float wall_1 = ((1.3 * smoothstep((-0.04 * rf_1), (0.07 * rf_1), s_28)) * exp((-(s_28) / ((0.16 * rf_1) + 3.0))));
            float haze_3 = ((0.16 + (0.12 * _e158)) * exp((-(max(h_10, 0.0)) / ((0.16 * hw) + 4.0))));
            float d_26 = ((env_1 * ((((wall_1 * clamp((((1.6 * _e149) - 0.2) + (0.6 * (_e167 - 0.5))), 0.0, 1.0)) * (0.5 + _e158)) * up_5) + (haze_3 * _e149))) * smoothstep((-0.06 * rf_1), (0.05 * rf_1), s_28));
            if ((d_26 < 0.004)) {
                continue;
            }
            float al_1 = (1.0 - exp(((-(d_26) * dt_4) * 0.12)));
            float deep = max((top_1 - h_10), 0.0);
            float side_1 = dot((q_21.xz / vec2(max(r_20, 1.0))), Lx);
            float li = (exp((-(deep) * 0.045)) * (0.7 + (0.3 * side_1)));
            vec3 col_5 = (((lt * (0.42 + (0.9 * li))) * mix(vec3(0.22, 0.19, 0.165), vec3(0.46, 0.38, 0.28), li)) + ((((vec3(0.1, 1.0, 0.4) * grn) * exp((-(max(h_10, 0.0)) / 5.0))) * smoothstep(rf_1, (0.2 * rf_1), r_20)) * 0.6));
            vec3 _e336 = acc_1;
            float _e338 = tr_1;
            acc_1 = (_e336 + ((col_5 * al_1) * _e338));
            float _e341 = tr_1;
            tr_1 = (_e341 * (1.0 - al_1));
            float _e345 = tr_1;
            if ((_e345 < 0.03)) {
                break;
            }
        }
    }
    vec3 _e351 = acc_1;
    float _e352 = tr_1;
    return vec4(_e351, (1.0 - _e352));
}

vec4 cl_plumes(uint g_10, float t_14, vec3 ro_5, vec3 rd_11, float tmax_3, float gy_1, vec3 L_2, vec3 lt_1) {
    bool local_96 = false;
    vec3 jp_2[3] = vec3[3](vec3(0.0), vec3(0.0), vec3(0.0));
    float ja[3] = float[3](0.0, 0.0, 0.0);
    float jh[3] = float[3](0.0, 0.0, 0.0);
    float jr[3] = float[3](0.0, 0.0, 0.0);
    vec2 jl[3] = vec2[3](vec2(0.0), vec2(0.0), vec2(0.0));
    vec4 jq[3] = vec4[3](vec4(0.0), vec4(0.0), vec4(0.0));
    vec2 mid = vec2(0.0);
    uint k_15 = 0u;
    vec2 lo = vec2(1000000000.0);
    vec2 hi_1 = vec2(-1000000000.0);
    float Hb = 0.0;
    uint k_16 = 0u;
    bool local_97 = false;
    float tr_2 = 1.0;
    vec3 acc_2 = vec3(0.0);
    float st_1 = 0.0;
    int i_16 = 0;
    bool local_98 = false;
    float dmin = 0.0;
    float dsum = 0.0;
    float lit_2 = 0.0;
    uint k_17 = 0u;
    bool local_99 = false;
    float dk = 0.0;
    bool local_100 = false;
    uint b_30 = (CL_INST + (CL_REC * g_10));
    float _e14 = cl_f((b_30 + 9u));
    float a0_2 = (t_14 - _e14);
    if (!((a0_2 < 0.2))) {
        local_96 = (a0_2 > 11.0);
    } else {
        local_96 = true;
    }
    bool _e24 = local_96;
    if (_e24) {
        return vec4(0.0);
    }
    uint _e27 = md_at(b_30);
    float _e30 = cl_f((b_30 + 2u));
    mat3x3 _e31 = cl_a(g_10);
    vec3 _e34 = cl_v3_((b_30 + 4u));
    uint _e37 = md_at((b_30 + 7u));
    uint ks[3] = uint[3](2u, 3u, 6u);
    vec3 _e49 = cl_j(_e27, 1u);
    vec2 body = ((_e31 * (_e49 * _e30)) + _e34).xz;
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            uint _e242 = k_15;
            k_15 = (_e242 + 1u);
        }
        loop_init_16 = false;
        uint _e59 = k_15;
        if ((_e59 < 3u)) {
        } else {
            break;
        }
        {
            uint _e62 = k_15;
            vec3 _e64 = cl_j(_e27, ks[_e62]);
            uint _e65 = k_15;
            jp_2[_e65] = ((_e31 * (_e64 * _e30)) + _e34);
            vec2 _e70 = mid;
            uint _e71 = k_15;
            vec3 _e73 = jp_2[_e71];
            mid = (_e70 + (_e73.xz / vec2(3.0)));
            uint _e81 = k_15;
            float _e83 = cl_unit(_e37, int(g_10), 41, int(_e81));
            uint _e86 = k_15;
            float _e88 = cl_unit(_e37, int(g_10), 42, int(_e86));
            uint _e91 = k_15;
            float _e93 = cl_unit(_e37, int(g_10), 43, int(_e91));
            uint _e96 = k_15;
            float _e98 = cl_unit(_e37, int(g_10), 44, int(_e96));
            vec4 u_28 = vec4(_e83, _e88, _e93, _e98);
            uint _e103 = k_15;
            float hj = ((_e103 == 0u) ? 50.0 : (_e64.y - 1.0));
            float x_19 = clamp((1.0 - (((hj * _e30) - CL_BURY) / (56.0 * _e30))), 0.0, 1.0);
            uint _e119 = k_15;
            uint _e142 = k_15;
            ja[_e119] = ((a0_2 - (CL_RISE * (0.5 - sin((asin((1.0 - (2.0 * x_19))) / 3.0))))) + ((_e142 == 0u) ? (0.6 + (0.6 * u_28.x)) : (-0.6 * u_28.x)));
            uint _e147 = k_15;
            uint _e159 = k_15;
            jh[_e147] = (_e30 * ((_e159 == 0u) ? (27.0 + (15.0 * u_28.y)) : (9.0 + (13.0 * u_28.y))));
            uint _e164 = k_15;
            uint _e176 = k_15;
            jr[_e164] = (_e30 * ((_e176 == 0u) ? (2.6 + (1.4 * u_28.z)) : (1.6 + (1.3 * u_28.z))));
            uint _e181 = k_15;
            vec3 _e183 = jp_2[_e181];
            vec2 away = (_e183.xz - body);
            uint _e196 = k_15;
            vec2 dir_5 = normalize((((CL_PL_WIND * (0.5 + u_28.w)) + ((away / vec2(max(length(away), 1.0))) * ((_e196 == 0u) ? 0.5 : 1.2))) + vec2((u_28.x - 0.5), (u_28.z - 0.5))));
            uint _e213 = k_15;
            jl[_e213] = (dir_5 * (0.08 + (0.22 * u_28.w)));
            uint _e221 = k_15;
            jq[_e221] = vec4((0.35 + (0.4 * u_28.z)), (6.2832 * u_28.w), (0.15 + (0.25 * u_28.x)), ((u_28.y - 0.5) * 0.06));
        }
    }
    bool loop_init_17 = true;
    while(true) {
        if (!loop_init_17) {
            uint _e331 = k_16;
            k_16 = (_e331 + 1u);
        }
        loop_init_17 = false;
        uint _e255 = k_16;
        if ((_e255 < 3u)) {
        } else {
            break;
        }
        {
            uint _e258 = k_16;
            float _e260 = ja[_e258];
            if ((_e260 > 0.0)) {
                uint _e265 = k_16;
                float _e267 = ja[_e265];
                local_97 = (_e267 < 8.5);
            } else {
                local_97 = false;
            }
            bool _e271 = local_97;
            if (_e271) {
                uint _e272 = k_16;
                float _e274 = jh[_e272];
                uint _e275 = k_16;
                float _e277 = ja[_e275];
                float hf = (_e274 * (1.0 - exp((-(_e277) * 2.2))));
                uint _e285 = k_16;
                float _e287 = jr[_e285];
                uint _e288 = k_16;
                float _e290 = ja[_e288];
                float r_21 = (_e287 * (3.6 + (0.5 * _e290)));
                uint _e296 = k_16;
                vec3 _e298 = jp_2[_e296];
                uint _e300 = k_16;
                vec2 _e302 = jl[_e300];
                vec2 top_2 = (_e298.xz + (_e302 * hf));
                vec2 _e305 = lo;
                uint _e306 = k_16;
                vec3 _e308 = jp_2[_e306];
                lo = min(_e305, (min(_e308.xz, top_2) - vec2(r_21)));
                vec2 _e314 = hi_1;
                uint _e315 = k_16;
                vec3 _e317 = jp_2[_e315];
                hi_1 = max(_e314, (max(_e317.xz, top_2) + vec2(r_21)));
                float _e323 = Hb;
                uint _e324 = k_16;
                float _e326 = jr[_e324];
                Hb = max(_e323, (hf + (_e326 * 6.0)));
            }
        }
    }
    float _e334 = Hb;
    if ((_e334 <= 0.0)) {
        return vec4(0.0);
    }
    vec2 _e339 = lo;
    vec2 _e340 = hi_1;
    vec2 cb = (0.5 * (_e339 + _e340));
    vec2 _e344 = hi_1;
    vec2 _e345 = lo;
    float _e352 = Hb;
    vec2 _e354 = cl_cyl(ro_5, rd_11, cb, (0.5 * length((_e344 - _e345))), (gy_1 - 2.0), (gy_1 + _e352));
    float t0_5 = _e354.x;
    float t1_3 = min(_e354.y, tmax_3);
    if ((t1_3 <= t0_5)) {
        return vec4(0.0);
    }
    float _e369 = cl_jit((float(g_10) * 0.29));
    vec2 Lx_1 = normalize((L_2.xz + vec2(0.0001)));
    st_1 = t0_5;
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            int _e879 = i_16;
            i_16 = (_e879 + 1);
        }
        loop_init_18 = false;
        int _e378 = i_16;
        if ((_e378 < 48)) {
        } else {
            break;
        }
        {
            float _e381 = st_1;
            if (!((_e381 >= t1_3))) {
                float _e386 = tr_2;
                local_98 = (_e386 < 0.03);
            } else {
                local_98 = true;
            }
            bool _e390 = local_98;
            if (_e390) {
                break;
            }
            float _e393 = st_1;
            float _e397 = st_1;
            float dt_5 = min(max((_e30 + 1.0), (_e393 * 0.006)), (t1_3 - _e397));
            float _e400 = st_1;
            vec3 p_31 = (ro_5 + (rd_11 * (_e400 + (dt_5 * _e369))));
            float h_11 = (p_31.y - gy_1);
            dmin = 1000000000.0;
            dsum = 0.0;
            lit_2 = 0.0;
            k_17 = 0u;
            bool loop_init_19 = true;
            while(true) {
                if (!loop_init_19) {
                    uint _e818 = k_17;
                    k_17 = (_e818 + 1u);
                }
                loop_init_19 = false;
                uint _e415 = k_17;
                if ((_e415 < 3u)) {
                } else {
                    break;
                }
                {
                    uint _e418 = k_17;
                    float a_32 = ja[_e418];
                    if (!((a_32 <= 0.0))) {
                        local_99 = (a_32 > 8.5);
                    } else {
                        local_99 = true;
                    }
                    bool _e429 = local_99;
                    if (_e429) {
                        continue;
                    }
                    uint _e430 = k_17;
                    float H_3 = jh[_e430];
                    float hf_1 = ((H_3 * (1.0 - exp((-(a_32) * 2.2)))) * (1.0 - (0.5 * smoothstep(1.2, 5.5, a_32))));
                    float peak = (H_3 * (1.0 - exp((-(a_32) * 2.2))));
                    uint _e455 = k_17;
                    float _e457 = jr[_e455];
                    if ((h_11 > (peak + (_e457 * 6.0)))) {
                        float _e462 = dmin;
                        uint _e464 = k_17;
                        float _e466 = jr[_e464];
                        dmin = min(_e462, ((h_11 - peak) - (_e466 * 6.0)));
                        continue;
                    }
                    float u_29 = clamp((h_11 / max(hf_1, 1.0)), 0.0, 1.0);
                    uint _e476 = k_17;
                    vec3 _e478 = jp_2[_e476];
                    uint _e481 = k_17;
                    vec2 _e483 = jl[_e481];
                    vec2 q_22 = ((p_31.xz - _e478.xz) - (_e483 * max(h_11, 0.0)));
                    float lq = length(q_22);
                    uint _e492 = k_17;
                    float _e495 = jq[_e492].w;
                    float ang_5 = (atan(q_22.y, q_22.x) + (_e495 * h_11));
                    uint _e498 = k_17;
                    float _e501 = jq[_e498].x;
                    uint _e502 = k_17;
                    float _e505 = jq[_e502].y;
                    uint _e515 = k_17;
                    float _e518 = jq[_e515].z;
                    uint _e521 = k_17;
                    float _e524 = jq[_e521].y;
                    float lobe_1 = ((1.0 + ((_e501 * cos((ang_5 - _e505))) * smoothstep(0.1, 0.7, u_29))) + (_e518 * cos(((2.0 * ang_5) - (1.7 * _e524)))));
                    uint _e531 = k_17;
                    float _e533 = jr[_e531];
                    uint _e534 = k_17;
                    float _e537 = jq[_e534].x;
                    float rad = ((_e533 * ((0.85 + (((1.3 + (0.9 * _e537)) * u_29) * sqrt(u_29))) + (0.45 * a_32))) * lobe_1);
                    float fall = smoothstep(1.0, 2.5, a_32);
                    if ((lq > (rad * (1.55 + (0.5 * fall))))) {
                        float _e561 = dmin;
                        uint _e562 = k_17;
                        float _e564 = jr[_e562];
                        uint _e565 = k_17;
                        float _e568 = jq[_e565].x;
                        uint _e577 = k_17;
                        float _e580 = jq[_e577].x;
                        uint _e583 = k_17;
                        float _e586 = jq[_e583].z;
                        dmin = min(_e561, (lq - (((_e564 * ((2.15 + (0.9 * _e568)) + (0.45 * a_32))) * ((1.0 + _e580) + _e586)) * (1.55 + (0.5 * fall)))));
                        continue;
                    }
                    dmin = 0.0;
                    uint _e597 = k_17;
                    vec3 w_21 = (p_31 + vec3(((float(_e597) * 31.0) + (float(g_10) * 13.0)), (-(peak) * 0.6), (float(g_10) * 17.0)));
                    float _e617 = vnoise3_((w_21 / vec3((2.2 * _e30))));
                    float _e638 = vnoise3_(((w_21 * vec3((1.0 / (1.6 * _e30)), (1.0 / (3.6 * _e30)), (1.0 / (1.6 * _e30)))) + vec3(5.0, (a_32 * 1.8), 1.0)));
                    float _e649 = vnoise3_(((w_21 / vec3((0.8 * _e30))) + vec3(2.0, (a_32 * 2.5), 4.0)));
                    float rr_1 = ((((lq / rad) + ((_e617 - 0.5) * 0.85)) + ((_e638 - 0.5) * 0.4)) + ((_e649 - 0.5) * 0.35));
                    float life = ((smoothstep(0.0, 0.12, a_32) * (1.0 - smoothstep(2.2, 7.0, a_32))) * (1.0 - ((0.6 * smoothstep(1.2, 4.0, a_32)) * u_29)));
                    uint _e684 = k_17;
                    float _e686 = jr[_e684];
                    uint _e690 = k_17;
                    float _e692 = jr[_e690];
                    uint _e698 = k_17;
                    float _e700 = jr[_e698];
                    uint _e707 = k_17;
                    float _e709 = jr[_e707];
                    float cap = smoothstep((hf_1 + (_e686 * 1.5)), (hf_1 - (_e692 * 2.5)), ((h_11 + (((_e638 - 0.5) * _e700) * 5.0)) + (((_e617 - 0.5) * _e709) * 3.0)));
                    dk = ((((smoothstep(1.0, 0.5, rr_1) * (0.6 + (0.8 * _e617))) * cap) * life) * (2.4 - (1.4 * u_29)));
                    float band = (smoothstep(1.55, 1.15, rr_1) * smoothstep(0.75, 1.05, rr_1));
                    float drop_1 = (peak - ((26.0 * max((a_32 - 1.2), 0.0)) * max((a_32 - 1.2), 0.0)));
                    uint _e755 = k_17;
                    float _e757 = jr[_e755];
                    uint _e761 = k_17;
                    float _e763 = jr[_e761];
                    uint _e769 = k_17;
                    float _e771 = jr[_e769];
                    uint _e773 = k_17;
                    float _e775 = jr[_e773];
                    float curtain = (((((fall * band) * smoothstep(0.55, 0.8, _e638)) * smoothstep((drop_1 - (_e757 * 2.0)), (drop_1 + (_e763 * 2.0)), h_11)) * smoothstep((peak + _e771), (peak - (_e775 * 2.0)), h_11)) * (1.0 - smoothstep(4.0, 8.0, a_32)));
                    float _e787 = dk;
                    dk = (_e787 + (1.2 * curtain));
                    float _e791 = dsum;
                    float _e792 = dk;
                    dsum = (_e791 + _e792);
                    float _e794 = lit_2;
                    float _e795 = dk;
                    lit_2 = (_e794 + (_e795 * clamp(((0.55 + ((0.45 * dot((q_22 / vec2(max(lq, 1.0))), Lx_1)) * min(rr_1, 1.0))) - (0.25 * (1.0 - min(rr_1, 1.0)))), 0.0, 1.0)));
                }
            }
            float _e821 = dsum;
            if (!((_e821 < 0.004))) {
                local_100 = (h_11 < -2.0);
            } else {
                local_100 = true;
            }
            bool _e830 = local_100;
            if (_e830) {
                float _e831 = st_1;
                float _e833 = dmin;
                st_1 = (_e831 + max(dt_5, ((dt_5 * _e369) + (0.7 * _e833))));
                continue;
            }
            float _e839 = st_1;
            st_1 = (_e839 + dt_5);
            float _e841 = lit_2;
            float _e842 = dsum;
            float li_1 = (_e841 / _e842);
            float _e844 = dsum;
            float al_2 = (1.0 - exp(((-(_e844) * dt_5) * 0.09)));
            vec3 col_6 = ((lt_1 * (0.25 + (0.85 * li_1))) * mix(vec3(0.13, 0.12, 0.115), vec3(0.38, 0.3, 0.22), li_1));
            vec3 _e867 = acc_2;
            float _e869 = tr_2;
            acc_2 = (_e867 + ((col_6 * al_2) * _e869));
            float _e872 = tr_2;
            tr_2 = (_e872 * (1.0 - al_2));
            float _e876 = tr_2;
            if ((_e876 < 0.03)) {
                break;
            }
        }
    }
    vec3 _e882 = acc_2;
    float _e883 = tr_2;
    return vec4(_e882, (1.0 - _e883));
}

uint cl_flags() {
    uint _e2 = md_at(3u);
    uint _e3 = md_len();
    return ((_e3 > 3u) ? _e2 : 3u);
}

ClM cl_mound(uint g_11, float t_15) {
    ClM m_2 = ClM(vec2(0.0), vec2(0.0), vec2(0.0), vec3[4](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0)), 0.0, 0.0, 0.0, 0u, vec2(0.0), vec2(0.0), vec2(0.0), 0.0, vec2(0.0), 0.0, 0.0, 0.0, 0u, 0.0);
    uint b_31 = (CL_INST + (CL_REC * g_11));
    uint _e6 = md_at(b_31);
    m_2.g = g_11;
    float _e12 = cl_f((b_31 + 2u));
    m_2.sc = _e12;
    mat3x3 _e13 = cl_a(g_11);
    vec3 _e15 = cl_j(_e6, 11u);
    vec3 _e17 = cl_j(_e6, 14u);
    vec3 fm_1 = (0.5 * (_e15 + _e17));
    float _e27 = m_2.sc;
    float _e33 = cl_f((b_31 + 4u));
    float _e36 = cl_f((b_31 + 6u));
    m_2.o = ((_e13 * (vec3(fm_1.x, 0.0, fm_1.z) * _e27)).xz + vec2(_e33, _e36));
    float _e47 = m_2.sc;
    m_2.ax = ((_e13 * vec3(1.0, 0.0, 0.0)).xz / vec2(_e47));
    float _e58 = m_2.sc;
    m_2.az = ((_e13 * vec3(0.0, 0.0, 1.0)).xz / vec2(_e58));
    float _e61 = cl_rise(g_11, t_15);
    m_2.gr = smoothstep(0.0, 0.6, _e61);
    float up_6 = smoothstep(0.45, 1.0, _e61);
    vec2 _e69 = cl_stomps(g_11);
    vec2 l_4 = ((_e17.xz - fm_1.xz) + vec2(0.0, 1.6));
    vec2 r_22 = ((_e15.xz - fm_1.xz) + vec2(0.0, 1.6));
    m_2.f[0] = vec3((l_4 + vec2(2.0, 0.0)), up_6);
    m_2.f[1] = vec3((r_22 - vec2(2.0, 0.0)), up_6);
    m_2.f[2] = vec3((l_4 + vec2(2.5, 3.4)), smoothstep(0.0, 0.3, (t_15 - _e69.x)));
    m_2.f[3] = vec3((r_22 - vec2(2.9, 2.4)), smoothstep(0.0, 0.3, (t_15 - _e69.y)));
    float _e125 = cl_f((b_31 + 5u));
    m_2.gy = (_e125 + CL_BURY);
    uint _e131 = md_at((b_31 + 7u));
    m_2.seed = _e131;
    float _e134 = cl_f((b_31 + 36u));
    vec3 _e136 = cl_j(_e6, 0u);
    vec3 _e139 = cl_v3_((b_31 + 44u));
    vec3 _e142 = cl_v3_((b_31 + 4u));
    float _e146 = m_2.sc;
    vec3 sm_3 = (((_e139 - _e142) * _e13) / vec3(_e146));
    m_2.hc = (vec2(_e136.x, (_e136.z + 26.5)) - fm_1.xz);
    m_2.sq = (sm_3.xz - fm_1.xz);
    float _e163 = cl_f(441u);
    m_2.hs = vec2(((0.5 * _e163) * _e134), _e134);
    float _e171 = cl_f((b_31 + 10u));
    m_2.slam = smoothstep(0.0, 0.25, (t_15 - _e171));
    m_2.cut = min((max(((t_15 - CL_HIT) - 0.15), 0.0) * 140.0), 160.40001);
    uint _e188 = cl_flags();
    m_2.real = (((_e188 & 8u) != 0u) ? 1.0 : 0.0);
    float _e199 = cl_f((b_31 + 45u));
    m_2.sy = _e199;
    float _e202 = m_2.sq.y;
    float zhi = ((_e202 + (6.0 * _e134)) + 3.5);
    float _e210 = m_2.hc.x;
    float _e213 = m_2.sq.x;
    vec2 qc = vec2((0.5 * (_e210 + _e213)), (0.5 * (16.0 + zhi)));
    vec2 _e224 = m_2.o;
    float _e226 = m_2.sc;
    float _e228 = m_2.sc;
    vec2 _e231 = m_2.ax;
    vec2 _e235 = m_2.az;
    m_2.o2_ = (_e224 + ((_e226 * _e228) * ((_e231 * qc.x) + (_e235 * qc.y))));
    float _e243 = m_2.sc;
    float _e246 = m_2.hs.x;
    float _e251 = m_2.hc.x;
    float _e254 = m_2.sq.x;
    m_2.r2_ = ((_e243 * length(vec2(((_e246 + 3.5) + (0.5 * abs((_e251 - _e254)))), (0.5 * (zhi - 16.0))))) + 2.0);
    ClM _e269 = m_2;
    return _e269;
}

vec4 cl_over(vec4 a_15, vec4 b_10) {
    return vec4((a_15.xyz + ((1.0 - a_15.w) * b_10.xyz)), (a_15.w + ((1.0 - a_15.w) * b_10.w)));
}

vec4 cl_earth(vec3 ro_6, vec3 rd_12, float t_16, float tmax_4, vec4 lp_3, vec3 L_3, vec3 lt_2) {
    vec4 o_11 = vec4(0.0);
    float od = 1000000000.0;
    uint g_12 = 0u;
    vec4 v_6 = vec4(0.0);
    bool local_101 = false;
    bool local_102 = false;
    bool local_103 = false;
    bool local_104 = false;
    if ((t_16 > 24.5)) {
        vec4 _e14 = o_11;
        return _e14;
    }
    bool loop_init_20 = true;
    while(true) {
        if (!loop_init_20) {
            uint _e308 = g_12;
            g_12 = (_e308 + 1u);
        }
        loop_init_20 = false;
        uint _e17 = g_12;
        if ((_e17 < CL_NG)) {
        } else {
            break;
        }
        {
            uint _e22 = g_12;
            uint b_32 = (CL_INST + (CL_REC * _e22));
            float _e27 = cl_f((b_32 + 2u));
            uint _e28 = g_12;
            ClM _e29 = cl_mound(_e28, t_16);
            float gy_12 = _e29.gy;
            uint _e31 = g_12;
            float fg = float(_e31);
            float _e35 = cl_f((b_32 + 9u));
            float a2_1 = (t_16 - _e35);
            v_6 = vec4(0.0);
            if ((a2_1 > 0.0)) {
                local_101 = (a2_1 < 13.0);
            } else {
                local_101 = false;
            }
            bool _e47 = local_101;
            if (_e47) {
                float env_3 = (smoothstep(0.0, 1.2, a2_1) * (1.0 - smoothstep(7.5, 13.0, a2_1)));
                float rf_3 = (_e27 * (11.0 + (24.0 * (1.0 - exp((-(a2_1) * 0.32))))));
                float grn_1 = (exp((-(a2_1) * 0.45)) * 1.4);
                vec4 _e74 = v_6;
                uint _e80 = g_12;
                float _e81 = cl_rise(_e80, t_16);
                vec4 _e89 = cl_gc(ro_6, rd_12, tmax_4, vec3(_e29.o.x, gy_12, _e29.o.y), rf_3, (_e27 * (4.0 + (6.0 * _e81))), a2_1, env_3, grn_1, (fg * 3.1), lp_3, L_3, lt_2);
                vec4 _e90 = cl_over(_e74, _e89);
                v_6 = _e90;
                vec2 hcw = (_e29.o + ((_e29.sc * _e29.sc) * ((_e29.ax * _e29.hc.x) + (_e29.az * _e29.hc.y))));
                float ah = (a2_1 - 1.5);
                float eh = ((smoothstep(0.0, 1.5, ah) * (1.0 - smoothstep(6.0, 11.0, ah))) * 0.85);
                if ((ah > 0.0)) {
                    vec4 _e121 = v_6;
                    float _e125 = cl_f((b_32 + 45u));
                    vec4 _e153 = cl_gc(ro_6, rd_12, tmax_4, vec3(hcw.x, mix(gy_12, _e125, 0.66), hcw.y), (_e27 * (7.0 + (13.0 * (1.0 - exp((-(ah) * 0.4)))))), (_e27 * 3.2), ah, eh, (0.3 * exp((-(ah) * 0.5))), ((fg * 5.7) + 1.0), lp_3, L_3, lt_2);
                    vec4 _e154 = cl_over(_e121, _e153);
                    v_6 = _e154;
                }
                vec4 _e155 = v_6;
                uint _e156 = g_12;
                vec4 _e157 = cl_plumes(_e156, t_16, ro_6, rd_12, tmax_4, gy_12, L_3, lt_2);
                vec4 _e158 = cl_over(_e155, _e157);
                v_6 = _e158;
            }
            uint _e159 = g_12;
            vec2 _e160 = cl_stomps(_e159);
            float js_1 = (t_16 - ((t_16 >= _e160.y) ? _e160.y : _e160.x));
            if ((js_1 > 0.0)) {
                local_102 = (js_1 < 4.0);
            } else {
                local_102 = false;
            }
            bool _e174 = local_102;
            if (_e174) {
                float env_4 = ((smoothstep(0.0, 0.25, js_1) * (1.0 - smoothstep(1.5, 4.0, js_1))) * 0.75);
                vec4 _e186 = v_6;
                vec4 _e210 = cl_gc(ro_6, rd_12, tmax_4, vec3(_e29.o.x, gy_12, _e29.o.y), (_e27 * (5.0 + (12.0 * (1.0 - exp((-(js_1) * 1.4)))))), (_e27 * 2.2), js_1, env_4, 0.0, ((fg * 5.3) + 2.0), lp_3, L_3, lt_2);
                vec4 _e211 = cl_over(_e186, _e210);
                v_6 = _e211;
            }
            float _e214 = cl_f((b_32 + 10u));
            float _e217 = cl_f((b_32 + 23u));
            float ab_5 = (t_16 - ((t_16 >= _e217) ? _e217 : _e214));
            if ((ab_5 > 0.0)) {
                local_103 = (ab_5 < 6.5);
            } else {
                local_103 = false;
            }
            bool _e228 = local_103;
            if (_e228) {
                uint _e231 = g_12;
                float _e232 = cl_tb(_e231);
                local_104 = (t_16 < _e232);
            } else {
                local_104 = false;
            }
            bool _e235 = local_104;
            if (_e235) {
                float big_2 = ((t_16 >= _e217) ? 1.35 : 1.0);
                float env_5 = (smoothstep(0.0, 0.12, ab_5) * (1.0 - smoothstep(2.5, 6.5, ab_5)));
                vec3 _e251 = cl_v3_((b_32 + 44u));
                vec4 _e252 = v_6;
                vec4 _e287 = cl_gc(ro_6, rd_12, tmax_4, _e251, ((_e27 * big_2) * (5.0 + (20.0 * (1.0 - exp((-(ab_5) * 1.1)))))), ((_e27 * big_2) * (3.0 + (1.5 * (1.0 - exp((-(ab_5) * 2.0)))))), ab_5, env_5, (0.8 * exp((-(ab_5) * 1.5))), ((fg * 7.7) + 4.0), lp_3, L_3, lt_2);
                vec4 _e288 = cl_over(_e252, _e287);
                v_6 = _e288;
            }
            float _e290 = v_6.w;
            if ((_e290 > 0.0)) {
                float dn_1 = length((_e29.o - ro_6.xz));
                vec4 _e297 = o_11;
                vec4 _e298 = v_6;
                vec4 _e299 = cl_over(_e297, _e298);
                vec4 _e300 = v_6;
                vec4 _e301 = o_11;
                vec4 _e302 = cl_over(_e300, _e301);
                float _e303 = od;
                o_11 = ((dn_1 < _e303) ? _e302 : _e299);
                float _e306 = od;
                od = min(_e306, dn_1);
            }
        }
    }
    vec4 _e311 = o_11;
    return _e311;
}

float cl_smin(float a_16, float b_11, float k_18) {
    float h_12 = clamp((0.5 + ((0.5 * (b_11 - a_16)) / k_18)), 0.0, 1.0);
    return (mix(b_11, a_16, h_12) - ((k_18 * h_12) * (1.0 - h_12)));
}

vec2 cl_cyl2_(vec2 o_12, vec2 d_8, float r_5) {
    float a_33 = dot(d_8, d_8);
    float c_48 = (dot(o_12, o_12) - (r_5 * r_5));
    if ((a_33 < 1e-8)) {
        return ((c_48 < 0.0) ? vec2(-1000000000.0, 1000000000.0) : vec2(1000000000.0, -1000000000.0));
    }
    float b_33 = dot(o_12, d_8);
    float disc_3 = ((b_33 * b_33) - (a_33 * c_48));
    if ((disc_3 <= 0.0)) {
        return vec2(1000000000.0, -1000000000.0);
    }
    float sq_2 = sqrt(disc_3);
    return vec2(((-(b_33) - sq_2) / a_33), ((-(b_33) + sq_2) / a_33));
}

vec2 cl_yband(float oy, float dy, float ylo, float yhi) {
    bool local_105 = false;
    if ((abs(dy) < 1e-6)) {
        if ((oy > ylo)) {
            local_105 = (oy < yhi);
        } else {
            local_105 = false;
        }
        bool _e18 = local_105;
        return (_e18 ? vec2(-1000000000.0, 1000000000.0) : vec2(1000000000.0, -1000000000.0));
    }
    float a_34 = ((ylo - oy) / dy);
    float b_34 = ((yhi - oy) / dy);
    return vec2(min(a_34, b_34), max(a_34, b_34));
}

vec2 cl_drift(float h_2, float tt_2) {
    return (vec2(0.92, 0.38) * (((9.0 * max((tt_2 - 1.5), 0.0)) * pow(clamp((h_2 / 520.0), 0.0, 1.0), 1.3)) + ((1.5 * max((tt_2 - 3.0), 0.0)) * clamp((h_2 / 60.0), 0.0, 1.0))));
}

ClCol cl_col(float tt_3) {
    ClCol c_17 = ClCol(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    c_17.tt = tt_3;
    c_17.H = (20.0 + (480.0 * (1.0 - exp((-(tt_3) / 2.4)))));
    c_17.Rh = ((40.0 + (160.0 * (1.0 - exp((-(tt_3) / 2.8))))) + (3.5 * tt_3));
    c_17.rb = ((35.0 + (130.0 * (1.0 - exp((-(tt_3) * 1.6))))) + (1.5 * tt_3));
    c_17.rs = ((30.0 + (105.0 * (1.0 - exp((-(tt_3) / 1.8))))) + (2.0 * tt_3));
    c_17.sk = ((16.0 + (30.0 * (1.0 - exp((-(tt_3) / 2.0))))) + (2.0 * tt_3));
    float _e72 = c_17.H;
    float _e74 = c_17.Rh;
    c_17.top = ((_e72 + (0.8 * _e74)) + 95.0);
    float _e82 = c_17.Rh;
    float _e84 = c_17.rb;
    float _e91 = c_17.rs;
    float _e96 = c_17.top;
    vec2 _e97 = cl_drift(_e96, tt_3);
    c_17.R = (((max(_e82, (_e84 * 1.3)) + 95.0) + (0.6 * _e91)) + length(_e97));
    c_17.gone = smoothstep(4.5, 13.0, tt_3);
    ClCol _e104 = c_17;
    return _e104;
}

vec2 cl_col_d(ClCol c_18, vec3 q0_) {
    float h_13 = q0_.y;
    float u_30 = clamp((h_13 / max(c_18.H, 1.0)), 0.0, 1.0);
    float _e8 = seed_v();
    float sd = (fract((_e8 * 0.6180339)) * 61.0);
    float la = (sd * 1.7);
    vec2 lean = ((vec2(cos(la), sin(la)) * (((c_18.rs * 0.4) * sin((u_30 * 2.4))) * smoothstep(0.0, 1.0, c_18.tt))) + (vec2(-(sin(la)), cos(la)) * ((c_18.rs * 0.18) * sin(((u_30 * 5.1) + sd)))));
    vec3 q_23 = vec3((q0_.x - lean.x), h_13, (q0_.z - lean.y));
    float rho = length(q_23.xz);
    vec3 eh_1 = (vec3(q_23.x, (h_13 - c_18.H), q_23.z) / vec3(c_18.Rh, (c_18.Rh * ((h_13 < c_18.H) ? 0.55 : 0.8)), c_18.Rh));
    float dh = (((length(eh_1) - 1.0) * c_18.Rh) * 0.6);
    float ph_1 = ((h_13 * 0.009) + sd);
    float side_2 = (dot(q_23.xz, vec2(cos(ph_1), sin(ph_1))) / max(rho, 1.0));
    float neck = ((1.0 - ((0.2 * smoothstep(0.35, 0.75, u_30)) * (0.6 + (0.4 * sin(((h_13 * 0.021) + (sd * 2.3))))))) + (0.09 * sin(((h_13 * 0.047) + sd))));
    float r_23 = ((mix(mix(c_18.rb, c_18.rs, smoothstep(0.0, 0.3, u_30)), (0.75 * c_18.Rh), smoothstep(0.7, 1.0, u_30)) * neck) * (1.0 + (0.16 * side_2)));
    float ds_3 = max((rho - r_23), max((h_13 - c_18.H), (-(h_13) - 12.0)));
    float dk_1 = ((length(vec2((rho / (c_18.rb * 1.3)), (h_13 / c_18.sk))) - 1.0) * min(c_18.sk, c_18.rb));
    float _e160 = cl_smin(dh, ds_3, ((0.3 * c_18.Rh) + 10.0));
    return vec2(_e160, dk_1);
}

vec3 cl_col_q(ClCol c_19, vec3 p_25) {
    vec2 _e4 = cl_drift(p_25.y, c_19.tt);
    return vec3((p_25.x - _e4.x), p_25.y, (p_25.z - _e4.y));
}

vec2 cl_col_rho_at(ClCol c_20, vec3 q_8, vec2 b_12, bool fine) {
    bool local_106 = false;
    bool local_107 = false;
    bool local_108 = false;
    bool local_109 = false;
    float dd = 0.0;
    bool local_110 = false;
    float dens = 0.0;
    bool local_111 = false;
    bool local_112 = false;
    float tt_7 = c_20.tt;
    float rho_1 = length(q_8.xz);
    float late = smoothstep(2.5, 7.0, tt_7);
    float hd = smoothstep((c_20.H - (1.1 * c_20.Rh)), c_20.H, q_8.y);
    float a1_3 = mix((0.38 * c_20.rs), (0.3 * c_20.Rh), hd);
    float er_1 = (c_20.gone * mix((0.8 * c_20.rs), (0.8 * c_20.Rh), hd));
    if (((((b_12.x - (0.7 * a1_3)) - 12.8) + (0.2 * er_1)) > 0.0)) {
        local_106 = (b_12.y > 16.8);
    } else {
        local_106 = false;
    }
    bool _e51 = local_106;
    if (_e51) {
        if (!((late <= 0.0))) {
            local_108 = (rho_1 > (c_20.rb * 1.15));
        } else {
            local_108 = true;
        }
        bool _e64 = local_108;
        if (!(_e64)) {
            local_109 = (q_8.y > 260.0);
        } else {
            local_109 = true;
        }
        bool _e72 = local_109;
        local_107 = _e72;
    } else {
        local_107 = false;
    }
    bool _e74 = local_107;
    if (_e74) {
        return vec2(0.0);
    }
    float _e77 = seed_v();
    float s_29 = (fract((_e77 * 0.6180339)) * 61.0);
    float gro = mix(1.0, (c_20.Rh / 130.0), hd);
    float rise = ((((1.0 - hd) * 34.0) * tt_7) + ((hd * 9.0) * tt_7));
    vec3 qn = ((vec3(q_8.x, (q_8.y - rise), q_8.z) / vec3(max(gro, 0.4))) + vec3(s_29, 0.0, (s_29 * 0.7)));
    float _e121 = vnoise3_(((qn * 0.008) + vec3(0.0, (-(tt_7) * 0.12), (tt_7 * 0.05))));
    vec3 qw = (qn + vec3(((_e121 - 0.5) * 80.0)));
    float _e130 = gnoise3_((qw * 0.0165));
    float b1_ = abs(((_e130 * 2.0) - 1.0));
    float _e144 = gnoise3_(((qw * 0.043) + vec3(3.1, (tt_7 * 0.06), 1.7)));
    float b2_ = abs(((_e144 * 2.0) - 1.0));
    dd = ((b_12.x - (a1_3 * (b1_ - 0.3))) - (14.0 * (b2_ - 0.3)));
    if (fine) {
        float _e163 = dd;
        local_110 = (_e163 < 16.0);
    } else {
        local_110 = false;
    }
    bool _e167 = local_110;
    if (_e167) {
        float _e168 = dd;
        float _e178 = vnoise3_(((qw * 0.13) + vec3(0.0, (-(tt_7) * 0.6), 0.0)));
        dd = (_e168 - (6.0 * (_e178 - 0.5)));
    }
    if ((er_1 > 0.0)) {
        float _e194 = vnoise3_(((q_8 * 0.0065) + vec3(s_29, (-(tt_7) * 0.05), 0.0)));
        float _e195 = dd;
        dd = (_e195 + ((0.2 + (1.1 * _e194)) * er_1));
    }
    float _e202 = dd;
    dens = ((clamp((-(_e202) / 16.0), 0.0, 1.0) * (0.5 + (0.5 * b1_))) * (1.0 - (0.7 * c_20.gone)));
    float dk_2 = ((b_12.y - (14.0 * (b2_ - 0.3))) - (10.0 * (b1_ - 0.3)));
    float _e230 = dens;
    dens = max(_e230, (((clamp((-(dk_2) / 10.0), 0.0, 1.0) * 0.55) * smoothstep(0.0, 0.6, tt_7)) * (1.0 - (0.5 * smoothstep(3.0, 10.0, tt_7)))));
    if ((late > 0.0)) {
        local_111 = (rho_1 < (c_20.rb * 1.15));
    } else {
        local_111 = false;
    }
    bool _e259 = local_111;
    if (_e259) {
        local_112 = (q_8.y < 260.0);
    } else {
        local_112 = false;
    }
    bool _e266 = local_112;
    if (_e266) {
        float _e282 = vnoise3_((vec3((q_8.x * 0.03), ((q_8.y * 0.007) - (tt_7 * 0.22)), (q_8.z * 0.03)) + vec3(s_29)));
        float _e283 = dens;
        dens = max(_e283, ((((smoothstep(0.6, 0.85, _e282) * exp((-(max(q_8.y, 0.0)) / 100.0))) * smoothstep((c_20.rb * 1.15), (c_20.rb * 0.55), rho_1)) * 0.4) * late));
    }
    float _e307 = dens;
    return vec2((_e307 * (1.0 - smoothstep(11.5, 13.9, tt_7))), b1_);
}

float cl_col_skip_at(ClCol c_21, vec3 q_9, vec2 b_13) {
    float d_9 = 0.0;
    float a1_4 = max((0.38 * c_21.rs), (0.3 * c_21.Rh));
    float er_2 = ((c_21.gone * 0.8) * min(c_21.rs, c_21.Rh));
    d_9 = min((((b_13.x - (0.7 * a1_4)) - 12.8) + (0.2 * er_2)), (b_13.y - 16.8));
    if ((c_21.tt > 2.5)) {
        float _e34 = d_9;
        d_9 = min(_e34, max((length(q_9.xz) - (c_21.rb * 1.15)), (q_9.y - 260.0)));
    }
    float _e46 = d_9;
    return _e46;
}

float cl_col_bulk(ClCol c_22, vec3 p_26) {
    vec3 _e2 = cl_col_q(c_22, p_26);
    vec2 _e3 = cl_col_d(c_22, _e2);
    return (clamp((0.4 - (_e3.x / 45.0)), 0.0, 1.0) + (0.5 * clamp((0.3 - (_e3.y / 20.0)), 0.0, 1.0)));
}

bool cl_soft() {
    float _e4 = _group_0_binding_4_fs.mod_params[3].w;
    return ((uint((_e4 + 0.01)) & 2u) != 0u);
}

vec2 cl_blast_glow(float t_17) {
    float i_17 = 0.0;
    bool local_113 = false;
    float tt_8 = (t_17 - CL_HIT);
    if ((tt_8 > -1.4)) {
        local_113 = (tt_8 <= 0.0);
    } else {
        local_113 = false;
    }
    bool _e12 = local_113;
    if (_e12) {
        float b_35 = smoothstep(-1.4, 0.0, tt_8);
        i_17 = (((0.7 * b_35) * b_35) * b_35);
    } else {
        if ((tt_8 > 0.0)) {
            bool _e22 = cl_soft();
            i_17 = (((((_e22 ? 2.0 : 10.0) * exp((-(tt_8) / 0.08))) + (2.6 * exp((-(tt_8) / 0.6)))) + (0.9 * exp((-(tt_8) / 2.6)))) + (0.14 * (0.75 + (0.25 * sin((t_17 * 1.9))))));
            float _e55 = i_17;
            i_17 = (_e55 * (1.0 - smoothstep(31.0, 33.9, t_17)));
        }
    }
    float _e62 = i_17;
    return vec2(_e62, (12.0 + (140.0 * (1.0 - exp((-(max(tt_8, 0.0)) / 1.3))))));
}

float cl_blast_lit(vec3 wp, vec3 n_8, float t_18, float gy_2, float wrap) {
    vec2 _e5 = cl_blast_glow(t_18);
    if ((_e5.x <= 0.0)) {
        return 0.0;
    }
    vec3 lp_4 = (vec3(0.0, (gy_2 + _e5.y), 0.0) - wp);
    float d2_ = dot(lp_4, lp_4);
    float ndl = clamp(((dot(n_8, (lp_4 * inversesqrt(max(d2_, 1.0)))) + wrap) / (1.0 + wrap)), 0.0, 1.0);
    return (((_e5.x * 28900.0) / (28900.0 + d2_)) * ndl);
}

float cl_blast_shade(vec3 wp_1, vec3 L_4, float t_19, float gy_3) {
    bool local_114 = false;
    bool local_115 = false;
    float tau_1 = 0.0;
    int i_18 = 0;
    float tt_9 = (t_19 - CL_HIT);
    if (!((tt_9 <= 0.3))) {
        local_114 = (tt_9 > 13.9);
    } else {
        local_114 = true;
    }
    bool _e14 = local_114;
    if (!(_e14)) {
        local_115 = (L_4.y < 0.2);
    } else {
        local_115 = true;
    }
    bool _e22 = local_115;
    if (_e22) {
        return 0.0;
    }
    ClCol _e24 = cl_col(tt_9);
    float s_lo = max(((gy_3 - wp_1.y) / L_4.y), 0.0);
    float s_hi = max((((gy_3 + _e24.top) - wp_1.y) / L_4.y), 0.0);
    vec2 la_1 = (wp_1.xz + (L_4.xz * s_lo));
    vec2 lb_1 = (wp_1.xz + (L_4.xz * s_hi));
    vec2 ab_6 = (lb_1 - la_1);
    vec2 _e51 = cl_drift((0.6 * _e24.top), tt_9);
    vec2 ce = (_e51 * 0.5);
    float u_31 = clamp((dot((ce - la_1), ab_6) / max(dot(ab_6, ab_6), 0.001)), 0.0, 1.0);
    if ((length(((la_1 + (ab_6 * u_31)) - ce)) > (_e24.R + 40.0))) {
        return 0.0;
    }
    float _e70 = seed_v();
    float sd_1 = (fract((_e70 * 0.6180339)) * 61.0);
    bool loop_init_21 = true;
    while(true) {
        if (!loop_init_21) {
            int _e155 = i_18;
            i_18 = (_e155 + 1);
        }
        loop_init_21 = false;
        int _e80 = i_18;
        if ((_e80 < 6)) {
        } else {
            break;
        }
        {
            int _e84 = i_18;
            float h_14 = (_e24.top * (0.08 + (0.16 * float(_e84))));
            float s_30 = (((gy_3 + h_14) - wp_1.y) / L_4.y);
            if ((s_30 > 0.0)) {
                vec3 p_32 = (wp_1 + (L_4 * s_30));
                vec3 _e103 = cl_col_q(_e24, vec3(p_32.x, h_14, p_32.z));
                vec2 _e104 = cl_col_d(_e24, _e103);
                if ((min(_e104.x, _e104.y) < (90.0 + (0.12 * s_30)))) {
                    int _e116 = i_18;
                    float _e125 = vnoise(((_e103.xz * 0.018) + vec2((sd_1 + (float(_e116) * 3.7)), (tt_9 * 0.12))));
                    float nz = (_e125 - 0.5);
                    float soft = (55.0 + (0.12 * s_30));
                    float _e132 = tau_1;
                    tau_1 = ((_e132 + clamp((0.45 - ((_e104.x + (70.0 * nz)) / soft)), 0.0, 1.0)) + (0.5 * clamp((0.3 - ((_e104.y + (30.0 * nz)) / (0.5 * soft))), 0.0, 1.0)));
                }
            }
        }
    }
    float _e158 = tau_1;
    return (((((1.0 - exp((-(_e158) * 0.9))) * smoothstep(0.2, 0.4, L_4.y)) * (1.0 - (0.75 * _e24.gone))) * smoothstep(0.3, 1.5, tt_9)) * (1.0 - smoothstep(11.5, 13.9, tt_9)));
}

vec4 cl_crown_at(vec3 ro_7, vec3 rd_13, float s_8, float tmax_5, float gy_4, float tt_4, float rb, float hc, float k_19, vec3 L_5, float lum) {
    bool local_116 = false;
    bool local_117 = false;
    if (!((s_8 <= 0.0))) {
        local_116 = (s_8 >= tmax_5);
    } else {
        local_116 = true;
    }
    bool _e18 = local_116;
    if (_e18) {
        return vec4(0.0);
    }
    vec3 p_33 = (ro_7 + (rd_13 * s_8));
    float h_15 = (p_33.y - gy_4);
    if (!((h_15 < 0.0))) {
        local_117 = (h_15 > (hc * 1.4));
    } else {
        local_117 = true;
    }
    bool _e34 = local_117;
    if (_e34) {
        return vec4(0.0);
    }
    float u_32 = (h_15 / max(hc, 1.0));
    float _e40 = seed_v();
    float sd_2 = (fract((_e40 * 0.6180339)) * 61.0);
    float _e59 = vnoise3_(vec3(((p_33.x * 0.02) + sd_2), ((h_15 * 0.0045) - (tt_4 * 0.35)), (p_33.z * 0.02)));
    float _e78 = vnoise3_((vec3((p_33.x * 0.06), ((h_15 * 0.013) - (tt_4 * 0.8)), ((p_33.z * 0.06) + sd_2)) + vec3(7.3, 0.0, 2.1)));
    float _e88 = vnoise3_(vec3((p_33.x * 0.011), (4.0 + sd_2), (p_33.z * 0.011)));
    float reach_3 = (0.55 + (0.6 * _e88));
    float m_14 = ((0.65 * _e59) + (0.35 * _e78));
    float dens_2 = ((smoothstep((0.36 + (0.3 * u_32)), (0.7 + (0.2 * u_32)), m_14) * (1.0 - smoothstep((0.35 * reach_3), reach_3, (u_32 + ((_e78 - 0.5) * 0.4))))) * smoothstep(0.0, 6.0, h_15));
    float fade = (1.0 - smoothstep(1.8, 4.5, (tt_4 + (0.6 * (_e59 - 0.5)))));
    vec3 nrm_2 = normalize(vec3(p_33.x, (-(k_19) * length(p_33.xz)), p_33.z));
    float al_3 = (((dens_2 * fade) * 0.85) * mix(0.5, 1.0, (1.0 - abs(dot(nrm_2, rd_13)))));
    float sl_2 = (0.4 + (0.6 * max(dot(nrm_2, L_5), 0.0)));
    vec3 alb_3 = mix(vec3(0.2, 0.16, 0.12), vec3(0.3, 0.29, 0.27), _e59);
    vec3 green_1 = vec3(0.12, 1.0, 0.42);
    float heat = (exp((-(tt_4) * 1.3)) * exp((-(h_15) / 90.0)));
    float gap = ((((((1.0 - dens_2) * exp((-(tt_4) * 1.5))) * exp((-(h_15) / 40.0))) * fade) * 0.3) * clamp((1.0 - u_32), 0.0, 1.0));
    return vec4((((((alb_3 * lum) * sl_2) + ((green_1 * heat) * 0.6)) * al_3) + (green_1 * gap)), al_3);
}

vec4 cl_surge_seg(vec3 ro_8, vec3 rd_14, float s0_2, float s1_, float gy_5, float tt_5, float jit, float lum_1, inout vec2 gxz[5]) {
    vec3 acc_3 = vec3(0.0);
    float tr_3 = 1.0;
    int i_19 = 0;
    float gb = 0.0;
    uint g_13 = 0u;
    if ((s1_ <= s0_2)) {
        return vec4(0.0);
    }
    float _e12 = cl_surge_r(tt_5);
    float ws = (22.0 + (14.0 * tt_5));
    float hs_2 = (26.0 + (44.0 * (1.0 - exp((-(tt_5) * 0.8)))));
    float fade_1 = (smoothstep(0.05, 0.35, tt_5) * (1.0 - smoothstep(5.0, 11.0, tt_5)));
    vec3 green_2 = vec3(0.12, 1.0, 0.42);
    int n_18 = min(max(int(ceil(((s1_ - s0_2) / 90.0))), 7), 10);
    float w_22 = mix(1.0, 1.8, smoothstep(0.25, 0.7, -(rd_14.y)));
    float sl_3 = (s1_ - s0_2);
    bool loop_init_22 = true;
    while(true) {
        if (!loop_init_22) {
            int _e285 = i_19;
            i_19 = (_e285 + 1);
        }
        loop_init_22 = false;
        int _e64 = i_19;
        if ((_e64 < n_18)) {
        } else {
            break;
        }
        {
            int _e66 = i_19;
            float u_33 = (1.0 - ((float(_e66) + jit) / float(n_18)));
            float ds_4 = (((sl_3 * w_22) * pow(u_33, (w_22 - 1.0))) / float(n_18));
            vec3 p_34 = (ro_8 + (rd_14 * (s1_ - (sl_3 * pow(u_33, w_22)))));
            float rr_2 = max(length(p_34.xz), 1.0);
            gb = 0.0;
            g_13 = 0u;
            bool loop_init_23 = true;
            while(true) {
                if (!loop_init_23) {
                    uint _e108 = g_13;
                    g_13 = (_e108 + 1u);
                }
                loop_init_23 = false;
                uint _e93 = g_13;
                if ((_e93 < CL_NG)) {
                } else {
                    break;
                }
                {
                    uint _e97 = g_13;
                    vec2 _e99 = gxz[_e97];
                    vec2 e_13 = (p_34.xz - _e99);
                    float _e101 = gb;
                    gb = max(_e101, exp((-(dot(e_13, e_13)) / 6400.0)));
                }
            }
            float _e115 = gb;
            if (((p_34.y - gy_5) >= ((hs_2 * 1.2) * (1.0 + (1.7 * _e115))))) {
                continue;
            }
            float _e123 = cl_surge_k(p_34.xz, tt_5);
            float Rf = (_e12 * _e123);
            float _e125 = gb;
            gb = (_e125 * smoothstep((Rf + ws), (Rf - (0.5 * ws)), rr_2));
            float x_20 = ((rr_2 - Rf) / ws);
            float _e134 = gb;
            float hl = ((hs_2 * (1.0 + (1.7 * _e134))) * (0.6 + (0.6 * exp((-((x_20 + 0.4)) * (x_20 + 0.4))))));
            float v_13 = ((p_34.y - gy_5) / hl);
            float front_1 = ((x_20 > 0.0) ? exp(((-(x_20) * x_20) * 2.6)) : exp(((-(x_20) * x_20) * 0.55)));
            float _e180 = gb;
            float shape = (((front_1 + ((0.22 * smoothstep(Rf, (Rf * 0.5), rr_2)) * smoothstep((Rf * 0.25), (Rf * 0.45), rr_2))) + (0.5 * _e180)) * pow(clamp((1.0 - v_13), 0.0, 1.0), 1.3));
            if ((shape > 0.01)) {
                float _e202 = vnoise3_(((p_34 * 0.022) + vec3(0.0, (-(tt_5) * 0.5), (tt_5 * 0.3))));
                float _e215 = vnoise3_(((p_34 * 0.061) + vec3((tt_5 * 0.4), (-(tt_5) * 0.9), 0.0)));
                float nz_1 = ((0.6 * _e202) + (0.4 * _e215));
                float e0_4 = max((((shape * (0.15 + (1.7 * nz_1))) - 0.2) - (0.3 * clamp(x_20, 0.0, 1.0))), 0.0);
                float dens_3 = (min(((e0_4 * e0_4) / (e0_4 + 0.12)), 1.0) * fade_1);
                float a_35 = (1.0 - exp(((-(dens_3) * ds_4) * 0.035)));
                vec3 c_49 = (((vec3(0.4, 0.35, 0.29) * lum_1) * (0.55 + (0.5 * clamp(v_13, 0.0, 1.0)))) + (green_2 * (((1.2 * exp((-(tt_5) * 1.1))) * exp((-(clamp(v_13, 0.0, 1.0)) * 2.5))) * exp((-(rr_2) / 170.0)))));
                vec3 _e276 = acc_3;
                float _e278 = tr_3;
                acc_3 = (_e276 + ((c_49 * a_35) * _e278));
                float _e281 = tr_3;
                tr_3 = (_e281 * (1.0 - a_35));
            }
        }
    }
    vec3 _e288 = acc_3;
    float _e289 = tr_3;
    return vec4(_e288, (1.0 - _e289));
}

vec4 cl_blast(vec3 ro_9, vec3 rd_15, float t_20, float tmax_6, float gy_6, float jit_1) {
    bool local_118 = false;
    vec4 near = vec4(0.0);
    vec4 far_2 = vec4(0.0);
    bool local_119 = false;
    vec4 colm = vec4(0.0);
    vec2 sc_1 = vec2(0.0);
    vec3 acc_4 = vec3(0.0);
    float tr_4 = 1.0;
    float s_9 = 0.0;
    float thin = 1.0;
    int i_20 = 0;
    bool local_120 = false;
    vec4 sn = vec4(0.0);
    vec4 sf = vec4(0.0);
    vec2 gxz_1[5] = vec2[5](vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0));
    uint g_14 = 0u;
    float hg = 1.25;
    uint g_15 = 0u;
    float tt_10 = (t_20 - CL_HIT);
    if (!((tt_10 <= 0.0))) {
        local_118 = (tt_10 > 14.0);
    } else {
        local_118 = true;
    }
    bool _e16 = local_118;
    if (_e16) {
        return vec4(0.0);
    }
    vec4 _e21 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = _e21.xyz;
    vec3 L_7 = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    float day_2 = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    float lum_2 = (0.14 + (0.95 * day_2));
    vec3 green_3 = vec3(0.12, 1.0, 0.42);
    if ((tt_10 < 4.5)) {
        float rb_1 = (30.0 + (140.0 * (1.0 - exp((-(tt_10) * 3.0)))));
        float hc_1 = (330.0 * (1.0 - exp((-(tt_10) * 2.4))));
        float a0_3 = (rb_1 + (0.62 * (ro_9.y - gy_6)));
        float qa = (((rd_15.x * rd_15.x) + (rd_15.z * rd_15.z)) - (((0.62 * 0.62) * rd_15.y) * rd_15.y));
        float qb = (2.0 * (((ro_9.x * rd_15.x) + (ro_9.z * rd_15.z)) - ((a0_3 * 0.62) * rd_15.y)));
        float qc_1 = (((ro_9.x * ro_9.x) + (ro_9.z * ro_9.z)) - (a0_3 * a0_3));
        float disc_4 = ((qb * qb) - ((4.0 * qa) * qc_1));
        if ((disc_4 > 0.0)) {
            local_119 = (abs(qa) > 1e-5);
        } else {
            local_119 = false;
        }
        bool _e127 = local_119;
        if (_e127) {
            float sq_3 = sqrt(disc_4);
            float sa = ((-(qb) - sq_3) / (2.0 * qa));
            float sb = ((-(qb) + sq_3) / (2.0 * qa));
            vec4 _e140 = cl_crown_at(ro_9, rd_15, min(sa, sb), tmax_6, gy_6, tt_10, rb_1, hc_1, 0.62, L_7, lum_2);
            near = _e140;
            vec4 _e142 = cl_crown_at(ro_9, rd_15, max(sa, sb), tmax_6, gy_6, tt_10, rb_1, hc_1, 0.62, L_7, lum_2);
            far_2 = _e142;
        }
    }
    ClCol _e146 = cl_col(tt_10);
    vec3 ro_l_1 = vec3(ro_9.x, (ro_9.y - gy_6), ro_9.z);
    vec2 _e155 = cl_cyl2_(ro_9.xz, rd_15.xz, _e146.R);
    sc_1 = _e155;
    vec2 _e161 = cl_yband(ro_l_1.y, rd_15.y, -6.0, _e146.top);
    float _e163 = sc_1.x;
    float s0_6 = max(max(_e163, _e161.x), 0.0);
    float _e169 = sc_1.y;
    float s1_5 = min(min(_e169, _e161.y), tmax_6);
    if ((s1_5 > s0_6)) {
        float yc = (25.0 + (90.0 * (1.0 - exp((-(tt_10) / 1.2)))));
        float lr = (50.0 + (110.0 * (1.0 - exp((-(tt_10) / 1.5)))));
        float ic = (((7.0 * exp((-(tt_10) / 0.5))) + (1.1 * exp((-(tt_10) / 1.2)))) + ((0.12 * exp((-(tt_10) / 3.5))) * (0.8 + (0.2 * sin((t_20 * 1.9))))));
        vec3 hot_3 = mix(green_3, vec3(0.8, 1.0, 0.86), exp((-(tt_10) / 0.45)));
        s_9 = s0_6;
        bool loop_init_24 = true;
        while(true) {
            if (!loop_init_24) {
                int _e404 = i_20;
                i_20 = (_e404 + 1);
            }
            loop_init_24 = false;
            int _e241 = i_20;
            if ((_e241 < 44)) {
            } else {
                break;
            }
            {
                float _e244 = s_9;
                if (!((_e244 >= s1_5))) {
                    float _e249 = tr_4;
                    local_120 = (_e249 < 0.01);
                } else {
                    local_120 = true;
                }
                bool _e253 = local_120;
                if (_e253) {
                    break;
                }
                float _e254 = s_9;
                float _e259 = thin;
                float _e265 = s_9;
                float ds_5 = min((max(9.0, (_e254 * 0.006)) * (1.0 + (1.6 * _e259))), (s1_5 - _e265));
                float _e268 = s_9;
                vec3 p_35 = (ro_l_1 + (rd_15 * (_e268 + (ds_5 * jit_1))));
                vec3 _e273 = cl_col_q(_e146, p_35);
                vec2 _e274 = cl_col_d(_e146, _e273);
                float _e275 = cl_col_skip_at(_e146, _e273, _e274);
                if ((_e275 > 10.0)) {
                    float _e278 = s_9;
                    s_9 = ((_e278 + (ds_5 * jit_1)) + max((_e275 * 0.6), 6.0));
                    thin = 1.0;
                    continue;
                }
                float _e287 = s_9;
                s_9 = (_e287 + ds_5);
                vec2 _e290 = cl_col_rho_at(_e146, _e273, _e274, true);
                thin = (1.0 - clamp((_e290.x * 6.0), 0.0, 1.0));
                if ((_e290.x > 0.002)) {
                    float a_36 = (1.0 - exp(((-(_e290.x) * ds_5) * 0.05)));
                    float _e311 = cl_col_bulk(_e146, (p_35 + (L_7 * 30.0)));
                    float _e317 = cl_col_bulk(_e146, (p_35 + (L_7 * 95.0)));
                    float tau_2 = ((_e311 * 30.0) + (_e317 * 65.0));
                    float sh_1 = exp(((-(tau_2) * 0.035) * (1.0 - (0.6 * _e146.gone))));
                    vec3 alb_4 = (mix(vec3(0.16, 0.135, 0.11), vec3(0.29, 0.265, 0.235), clamp((p_35.y / 480.0), 0.0, 1.0)) * (0.7 + (0.4 * _e290.y)));
                    float amb = (0.32 + (0.12 * clamp((p_35.y / 400.0), 0.0, 1.0)));
                    float dc_1 = length((p_35 - vec3(0.0, yc, 0.0)));
                    vec3 em = ((((hot_3 * ic) * exp((-(dc_1) / lr))) * exp((-(max((p_35.y - yc), 0.0)) / (90.0 + (40.0 * tt_10))))) * (0.4 + (0.6 * (1.0 - clamp(_e290.x, 0.0, 1.0)))));
                    vec3 _e389 = acc_4;
                    float _e397 = tr_4;
                    acc_4 = (_e389 + (((((alb_4 * lum_2) * (amb + (0.85 * sh_1))) + em) * a_36) * _e397));
                    float _e400 = tr_4;
                    tr_4 = (_e400 * (1.0 - a_36));
                }
            }
        }
        vec3 _e407 = acc_4;
        float _e408 = tr_4;
        colm = vec4(_e407, (1.0 - _e408));
    }
    if ((tt_10 < 11.0)) {
        bool loop_init_25 = true;
        while(true) {
            if (!loop_init_25) {
                uint _e437 = g_14;
                g_14 = (_e437 + 1u);
            }
            loop_init_25 = false;
            uint _e423 = g_14;
            if ((_e423 < CL_NG)) {
            } else {
                break;
            }
            {
                uint _e426 = g_14;
                uint _e430 = g_14;
                vec3 _e435 = cl_v3_(((CL_INST + (CL_REC * _e430)) + 4u));
                gxz_1[_e426] = _e435.xz;
            }
        }
        float _e440 = cl_surge_r(tt_10);
        float ws_1 = (22.0 + (14.0 * tt_10));
        float hs_3 = (26.0 + (44.0 * (1.0 - exp((-(tt_10) * 0.8)))));
        vec2 _e462 = cl_cyl2_(ro_9.xz, rd_15.xz, ((_e440 * 1.31) + (1.6 * ws_1)));
        vec2 _e470 = cl_cyl2_(ro_9.xz, rd_15.xz, max(((_e440 * 0.2) - ws_1), 1.0));
        vec2 _e478 = cl_yband(ro_9.y, rd_15.y, (gy_6 - 4.0), (gy_6 + (hs_3 * 3.4)));
        vec2 xa = (ro_9.xz + (rd_15.xz * max(max(_e462.x, _e478.x), 0.0)));
        vec2 xb = (ro_9.xz + (rd_15.xz * max(min(min(_e462.y, _e478.y), tmax_6), 0.0)));
        bool loop_init_26 = true;
        while(true) {
            if (!loop_init_26) {
                uint _e522 = g_15;
                g_15 = (_e522 + 1u);
            }
            loop_init_26 = false;
            uint _e502 = g_15;
            if ((_e502 < CL_NG)) {
            } else {
                break;
            }
            {
                uint _e505 = g_15;
                vec2 _e507 = gxz_1[_e505];
                vec2 e_14 = (_e507 - xa);
                vec2 ab_7 = (xb - xa);
                if ((length((e_14 - (ab_7 * clamp((dot(e_14, ab_7) / max(dot(ab_7, ab_7), 0.001)), 0.0, 1.0)))) < 240.0)) {
                    hg = 3.4;
                }
            }
        }
        float _e529 = hg;
        vec2 _e532 = cl_yband(ro_9.y, rd_15.y, (gy_6 - 4.0), (gy_6 + (hs_3 * _e529)));
        float a0_4 = max(max(_e462.x, _e532.x), 0.0);
        float a1_5 = min(min(_e462.y, _e532.y), tmax_6);
        float qa_1 = dot(rd_15.xz, rd_15.xz);
        float smid = ((qa_1 < 1e-8) ? 0.0 : (-(dot(ro_9.xz, rd_15.xz)) / qa_1));
        float m0_ = ((_e470.y > _e470.x) ? min(_e470.x, smid) : smid);
        float m1_ = ((_e470.y > _e470.x) ? max(_e470.y, smid) : smid);
        vec4 _e567 = cl_surge_seg(ro_9, rd_15, a0_4, min(a1_5, m0_), gy_6, tt_10, jit_1, lum_2, gxz_1);
        sn = _e567;
        vec4 _e569 = cl_surge_seg(ro_9, rd_15, max(a0_4, m1_), a1_5, gy_6, tt_10, jit_1, lum_2, gxz_1);
        sf = _e569;
    }
    vec4 _e570 = near;
    vec4 _e571 = sn;
    vec4 _e572 = colm;
    vec4 _e573 = sf;
    vec4 _e574 = far_2;
    vec4 _e575 = cl_over(_e573, _e574);
    vec4 _e576 = cl_over(_e572, _e575);
    vec4 _e577 = cl_over(_e571, _e576);
    vec4 _e578 = cl_over(_e570, _e577);
    return _e578;
}

float cl_n2_(uint s_10, vec2 p_27) {
    vec2 f_23 = floor(p_27);
    vec2 u_34 = (p_27 - f_23);
    ivec2 i_39 = ivec2(f_23);
    float _e8 = cl_unit(s_10, i_39.x, 5, i_39.y);
    float _e14 = cl_unit(s_10, (i_39.x + 1), 5, i_39.y);
    float _e22 = cl_unit(s_10, i_39.x, 5, (i_39.y + 1));
    float _e30 = cl_unit(s_10, (i_39.x + 1), 5, (i_39.y + 1));
    return mix(mix(_e8, _e14, u_34.x), mix(_e22, _e30, u_34.x), u_34.y);
}

vec3 cl_mshape(ClM m_3, vec2 w_9) {
    vec2 q_24 = vec2(dot(w_9, m_3.ax), dot(w_9, m_3.az));
    float _e12 = cl_n2_((m_3.seed ^ 81u), (q_24 * 0.45));
    float pn = (_e12 - 0.5);
    vec2 pa_1 = (q_24 - m_3.hc);
    vec2 ba = (abs(pa_1) - vec2(m_3.hs.x, (7.5 * m_3.hs.y)));
    float boxa = ((length(max(ba, vec2(0.0))) + min(max(ba.x, ba.y), 0.0)) + ((0.6 * m_3.hs.x) * smoothstep((-2.0 * m_3.hs.y), (7.5 * m_3.hs.y), pa_1.y)));
    float da_1 = (min(boxa, (length(vec2(pa_1.x, (pa_1.y - clamp(pa_1.y, (-24.0 * m_3.hs.y), 0.0)))) - (1.6 * m_3.hs.y))) + (1.4 * pn));
    vec2 bb_1 = (abs((q_24 - m_3.sq)) - vec2(m_3.hs.x, (6.0 * m_3.hs.y)));
    float db_2 = ((length(max(bb_1, vec2(0.0))) + min(max(bb_1.x, bb_1.y), 0.0)) + (1.2 * pn));
    return vec3(length(q_24), da_1, db_2);
}

vec3 cl_heapcol(uint fam, uint k_20) {
    vec3 tab[24] = vec3[24](vec3(0.3, 0.3, 0.31), vec3(0.33, 0.33, 0.35), vec3(0.42, 0.43, 0.38), vec3(0.49, 0.49, 0.49), vec3(0.45, 0.45, 0.45), vec3(0.53, 0.53, 0.52), vec3(0.42, 0.43, 0.38), vec3(0.49, 0.49, 0.49), vec3(0.3, 0.3, 0.31), vec3(0.47, 0.33, 0.23), vec3(0.53, 0.38, 0.26), vec3(0.51, 0.48, 0.47), vec3(0.56, 0.41, 0.31), vec3(0.47, 0.33, 0.23), vec3(0.53, 0.38, 0.26), vec3(0.56, 0.42, 0.31), vec3(0.47, 0.33, 0.23), vec3(0.56, 0.41, 0.31), vec3(0.51, 0.48, 0.47), vec3(0.47, 0.33, 0.23), vec3(0.45, 0.45, 0.45), vec3(0.53, 0.38, 0.26), vec3(0.47, 0.33, 0.23), vec3(0.56, 0.41, 0.31));
    vec3 _e108 = tab[((min(fam, 7u) * 3u) + min(k_20, 2u))];
    return _e108;
}

float cl_mbase(ClM m_4, float r_6, float da, float db) {
    return ((m_4.sy - m_4.gy) * clamp((((min((r_6 - 13.0), da) - db) / 6.0) + 0.5), 0.0, 1.0));
}

float cl_mh(ClM m_5, ivec2 c_23) {
    bool local_121 = false;
    bool local_122 = false;
    bool local_123 = false;
    bool local_124 = false;
    float hr = 0.0;
    float hs_1 = 0.0;
    int k_21 = 0;
    bool local_125 = false;
    float h_3 = 0.0;
    vec2 w_23 = (((vec2(c_23) * 2.0) + vec2(1.0)) - m_5.o);
    vec3 _e10 = cl_mshape(m_5, w_23);
    vec2 q_25 = vec2(dot(w_23, m_5.ax), dot(w_23, m_5.az));
    float r_24 = _e10.x;
    float da_2 = _e10.y;
    float db_3 = _e10.z;
    float rc_1 = length(((vec2(c_23) * 2.0) + vec2(1.0)));
    if ((r_24 > 19.5)) {
        local_121 = (min(da_2, db_3) > 3.5);
    } else {
        local_121 = false;
    }
    bool _e34 = local_121;
    if (!(_e34)) {
        local_122 = (rc_1 < m_5.cut);
    } else {
        local_122 = true;
    }
    bool _e41 = local_122;
    if (!(_e41)) {
        if ((m_5.real > 0.5)) {
            local_124 = (rc_1 >= 160.40001);
        } else {
            local_124 = false;
        }
        bool _e53 = local_124;
        local_123 = _e53;
    } else {
        local_123 = true;
    }
    bool _e55 = local_123;
    if (_e55) {
        return -1000.0;
    }
    float _e61 = cl_n2_(m_5.seed, (vec2(c_23) * 0.21));
    float _e68 = cl_vs((m_5.seed ^ 47u), (vec2(c_23) * 0.4));
    float _e75 = cl_unit(m_5.seed, c_23.x, 9, c_23.y);
    float n0_1 = ((0.75 * _e68) + (0.25 * _e75));
    if ((r_24 <= 19.5)) {
        float rr_3 = (((r_24 - 13.0) - (5.0 * (_e61 - 0.5))) / 2.7);
        hr = (m_5.gr * (((1.0 + ((4.6 * _e61) * _e61)) * exp((-(rr_3) * rr_3))) + (((0.32 * n0_1) * step(0.45, n0_1)) * (1.0 - smoothstep(8.0, 13.0, r_24)))));
        bool loop_init_27 = true;
        while(true) {
            if (!loop_init_27) {
                int _e157 = k_21;
                k_21 = (_e157 + 1);
            }
            loop_init_27 = false;
            int _e119 = k_21;
            if ((_e119 < 4)) {
            } else {
                break;
            }
            {
                int _e123 = k_21;
                float e_15 = length(((q_25 - m_5.f[_e123].xy) / vec2(3.3, 5.2)));
                int _e133 = k_21;
                float v_14 = ((m_5.f[_e133].z * ((2.1 + (2.2 * _e61)) + (0.6 * n0_1))) * (1.0 - smoothstep(0.7, 1.45, e_15)));
                int _e150 = k_21;
                if ((_e150 < 2)) {
                    float _e153 = hr;
                    hr = max(_e153, v_14);
                } else {
                    float _e155 = hs_1;
                    hs_1 = max(_e155, v_14);
                }
            }
        }
    }
    if ((da_2 <= 3.5)) {
        float ra = (((da_2 - 1.2) - (1.6 * (_e61 - 0.5))) / 1.5);
        float _e171 = hr;
        hr = max(_e171, ((m_5.gr * (((1.0 + ((3.8 * _e61) * _e61)) * exp((-(ra) * ra))) + (((0.36 * n0_1) * step(0.4, n0_1)) * step(da_2, 0.0)))) * (1.0 - smoothstep(1.5, 3.5, da_2))));
    }
    if ((db_3 <= 3.5)) {
        float rb_2 = (((db_3 - 1.2) - (1.6 * (_e61 - 0.5))) / 1.5);
        float _e210 = hs_1;
        hs_1 = max(_e210, (((m_5.slam * (1.0 + ((4.2 * _e61) * _e61))) * exp((-(rb_2) * rb_2))) * (1.0 - smoothstep(1.5, 3.5, db_3))));
    }
    float _e229 = hr;
    float _e230 = hs_1;
    if ((max(_e229, _e230) <= 0.0)) {
        return -1000.0;
    }
    ClFr _e241 = cl_frac((11u + m_5.g), (w_23 / vec2(4.4)));
    if (!((_e241.c > 0.0))) {
        local_125 = (_e241.ring < 0.8);
    } else {
        local_125 = true;
    }
    bool _e252 = local_125;
    if (_e252) {
        return -1000.0;
    }
    float _e254 = hr;
    if ((_e254 > 0.05)) {
        float _e257 = hr;
        float _e265 = hr;
        hr = (_e257 + (((0.12 + (0.5 * _e241.p)) * _e241.ramp) * smoothstep(0.45, 1.6, _e265)));
    }
    float _e271 = hr;
    float _e272 = hs_1;
    h_3 = max(_e271, _e272);
    if ((m_5.real > 0.5)) {
        float _e278 = h_3;
        h_3 = (_e278 * (1.0 - smoothstep(148.40001, 160.40001, rc_1)));
    }
    float _e285 = h_3;
    float hb_5 = floor(((_e285 * m_5.sc) + (0.6 * n0_1)));
    float _e292 = cl_mbase(m_5, r_24, da_2, db_3);
    return ((hb_5 > 0.0) ? (hb_5 + floor(_e292)) : -1000.0);
}

bool cl_mair(ClM m_6, ivec2 c_24, vec3 ro_10) {
    bool local_126 = false;
    bool local_127 = false;
    vec2 rc_2 = ((vec2(c_24) * 2.0) + vec2(1.0));
    vec3 _e11 = cl_mshape(m_6, (rc_2 - m_6.o));
    float _e17 = cl_mbase(m_6, _e11.x, _e11.y, _e11.z);
    vec3 foot_1 = (vec3(rc_2.x, ((m_6.gy + floor(_e17)) - 3.0), rc_2.y) - ro_10);
    vec3 _e25 = project_rel(foot_1);
    if (!((_e25.z < 0.0))) {
        local_126 = any(lessThan(_e25.xy, vec2(0.0)));
    } else {
        local_126 = true;
    }
    bool _e38 = local_126;
    if (!(_e38)) {
        local_127 = any(greaterThan(_e25.xy, vec2(1.0)));
    } else {
        local_127 = true;
    }
    bool _e48 = local_127;
    if (_e48) {
        return false;
    }
    float _e51 = depth_at(_e25.xy);
    float lf_1 = length(foot_1);
    vec3 _e54 = world_offset(_e25.xy, _e51);
    bool _e56 = is_sky(_e51);
    return ((!(_e56) ? length(_e54) : 1000000000.0) > ((lf_1 * 1.03) + 4.0));
}

vec4 cl_mtrace(ClM m_7, vec2 o_13, float R_3, vec3 ro_11, vec3 rd_16, float tmax_7) {
    bool local_128 = false;
    bool local_129 = false;
    ivec2 c_25 = ivec2(0);
    vec2 tn = vec2(0.0);
    float tc = 0.0;
    vec3 nrm = vec3(0.0, 1.0, 0.0);
    int i_21 = 0;
    float at_1 = 0.0;
    vec3 n_9 = vec3(0.0);
    bool local_130 = false;
    vec4 none = vec4(0.0, 1.0, 0.0, 1e30);
    vec2 oc_2 = (ro_11.xz - o_13);
    float a_37 = dot(rd_16.xz, rd_16.xz);
    float bq = dot(oc_2, rd_16.xz);
    float disc_5 = ((bq * bq) - (a_37 * (dot(oc_2, oc_2) - (R_3 * R_3))));
    if (!((m_7.gr <= 0.0))) {
        local_128 = (a_37 < 1e-8);
    } else {
        local_128 = true;
    }
    bool _e33 = local_128;
    if (!(_e33)) {
        local_129 = (disc_5 <= 0.0);
    } else {
        local_129 = true;
    }
    bool _e40 = local_129;
    if (_e40) {
        return none;
    }
    float sq_4 = sqrt(disc_5);
    float ry_1 = ((abs(rd_16.y) < 1e-6) ? 1e-6 : rd_16.y);
    float ylo_1 = (min(m_7.gy, m_7.sy) - 6.0);
    float ya_2 = ((ylo_1 - ro_11.y) / ry_1);
    float yb_1 = (((max(m_7.gy, m_7.sy) + 24.0) - ro_11.y) / ry_1);
    float t0_6 = max(max(((-(bq) - sq_4) / a_37), 0.0), min(ya_2, yb_1));
    float t1_4 = min(min(((-(bq) + sq_4) / a_37), tmax_7), max(ya_2, yb_1));
    if ((t1_4 <= t0_6)) {
        return none;
    }
    vec2 p_36 = ((ro_11.xz + (rd_16.xz * t0_6)) * 0.5);
    c_25 = ivec2(floor(p_36));
    bvec2 pos_1 = greaterThan(rd_16.xz, vec2(0.0));
    ivec2 st_2 = ivec2(mix(vec2(-1.0), vec2(1.0), pos_1));
    vec2 inv_3 = (vec2(2.0) / max(abs(rd_16.xz), vec2(1e-6)));
    tn = (vec2(t0_6) + (mix((p_36 - floor(p_36)), (vec2(1.0) - (p_36 - floor(p_36))), pos_1) * inv_3));
    tc = t0_6;
    bool loop_init_28 = true;
    while(true) {
        if (!loop_init_28) {
            int _e224 = i_21;
            i_21 = (_e224 + 1);
        }
        loop_init_28 = false;
        int _e126 = i_21;
        if ((_e126 < 110)) {
        } else {
            break;
        }
        {
            float _e130 = tn.x;
            float _e132 = tn.y;
            float te = min(min(_e130, _e132), t1_4);
            ivec2 _e135 = c_25;
            float _e136 = cl_mh(m_7, _e135);
            if ((_e136 > -999.0)) {
                float top_3 = (m_7.gy + _e136);
                at_1 = -1.0;
                vec3 _e143 = nrm;
                n_9 = _e143;
                float _e146 = tc;
                if (((ro_11.y + (ry_1 * _e146)) <= top_3)) {
                    float _e151 = tc;
                    if (((ro_11.y + (ry_1 * _e151)) > (ylo_1 - 0.5))) {
                        float _e157 = tc;
                        at_1 = _e157;
                    }
                } else {
                    if (((ro_11.y + (ry_1 * te)) <= top_3)) {
                        at_1 = ((top_3 - ro_11.y) / ry_1);
                        n_9 = vec3(0.0, 1.0, 0.0);
                    }
                }
                float _e169 = at_1;
                if ((_e169 >= 0.0)) {
                    ivec2 _e174 = c_25;
                    bool _e175 = cl_mair(m_7, _e174, ro_11);
                    local_130 = !(_e175);
                } else {
                    local_130 = false;
                }
                bool _e178 = local_130;
                if (_e178) {
                    vec3 _e179 = n_9;
                    float _e180 = at_1;
                    return vec4(_e179, _e180);
                }
            }
            if ((te >= t1_4)) {
                break;
            }
            float _e184 = tn.x;
            float _e186 = tn.y;
            if ((_e184 < _e186)) {
                float _e189 = tn.x;
                tc = _e189;
                float _e192 = tn.x;
                tn.x = (_e192 + inv_3.x);
                int _e197 = c_25.x;
                c_25.x = (_e197 + st_2.x);
                nrm = vec3(-(float(st_2.x)), 0.0, 0.0);
            } else {
                float _e207 = tn.y;
                tc = _e207;
                float _e210 = tn.y;
                tn.y = (_e210 + inv_3.y);
                int _e215 = c_25.y;
                c_25.y = (_e215 + st_2.y);
                nrm = vec3(0.0, 0.0, -(float(st_2.y)));
            }
        }
    }
    return none;
}

bool cl_coarse(uint g_16, float t_21, vec3 ro_12, vec3 rd_17, float tmax_8) {
    vec3 c_26 = vec3(0.0);
    bool local_131 = false;
    bool local_132 = false;
    uint b_36 = (CL_INST + (CL_REC * g_16));
    uint _e9 = md_at(b_36);
    float _e12 = cl_f((b_36 + 2u));
    float _e13 = cl_rise(g_16, t_21);
    vec3 _e16 = cl_v3_((b_36 + 4u));
    mat3x3 _e17 = cl_a(g_16);
    vec3 _e19 = cl_j(_e9, 0u);
    c_26 = (_e16 + (_e17 * (_e19 * _e12)));
    float _e26 = c_26.y;
    c_26.y = (_e26 - ((56.0 * _e12) * (1.0 - _e13)));
    float _e35 = cl_f((b_36 + 10u));
    float _e42 = cl_tb(g_16);
    float rad_1 = (_e12 * ((t_21 > (_e42 + 0.45)) ? 44.0 : ((t_21 < (_e35 - 3.2)) ? 48.0 : 64.0)));
    vec3 _e49 = c_26;
    vec3 oc_3 = (ro_12 - _e49);
    float bb_2 = dot(oc_3, rd_17);
    float disc_6 = ((bb_2 * bb_2) - (dot(oc_3, oc_3) - (rad_1 * rad_1)));
    if ((disc_6 >= 0.0)) {
        local_131 = ((-(bb_2) + sqrt(disc_6)) >= 0.0);
    } else {
        local_131 = false;
    }
    bool _e67 = local_131;
    if (_e67) {
        local_132 = ((-(bb_2) - sqrt(disc_6)) <= tmax_8);
    } else {
        local_132 = false;
    }
    bool _e75 = local_132;
    return _e75;
}

float cl_shadow(vec3 wp_2, vec3 L_6, float t_22, uint flags_2) {
    ClInst pieces[14] = ClInst[14](ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0));
    uint g_17 = 0u;
    uint k_22 = 0u;
    bool local_133 = false;
    bool loop_init_29 = true;
    while(true) {
        if (!loop_init_29) {
            uint _e58 = g_17;
            g_17 = (_e58 + 1u);
        }
        loop_init_29 = false;
        uint _e7 = g_17;
        if ((_e7 < CL_NG)) {
        } else {
            break;
        }
        {
            uint _e10 = g_17;
            bool _e12 = cl_coarse(_e10, t_22, wp_2, L_6, 1760.0);
            if (!(_e12)) {
                continue;
            }
            uint _e14 = g_17;
            cl_rig(_e14, t_22, pieces);
            k_22 = 0u;
            bool loop_init_30 = true;
            while(true) {
                if (!loop_init_30) {
                    uint _e55 = k_22;
                    k_22 = (_e55 + 1u);
                }
                loop_init_30 = false;
                uint _e17 = k_22;
                if ((_e17 < CL_NP)) {
                } else {
                    break;
                }
                {
                    uint _e20 = g_17;
                    uint _e21 = k_22;
                    bool _e22 = cl_gone(_e20, _e21, t_22);
                    if (_e22) {
                        continue;
                    }
                    uint _e23 = k_22;
                    ClInst ins_3 = pieces[_e23];
                    vec3 oc_4 = (wp_2 - ins_3.c);
                    float b_37 = dot(oc_4, L_6);
                    float disc_7 = ((b_37 * b_37) - (dot(oc_4, oc_4) - (ins_3.rad * ins_3.rad)));
                    if (!((disc_7 < 0.0))) {
                        local_133 = ((-(b_37) + sqrt(disc_7)) < 0.0);
                    } else {
                        local_133 = true;
                    }
                    bool _e47 = local_133;
                    if (_e47) {
                        continue;
                    }
                    ClHit _e50 = cl_trace(ins_3, wp_2, L_6, 1760.0, true, t_22, flags_2);
                    if ((_e50.tri != 0u)) {
                        return 1.0;
                    }
                }
            }
        }
    }
    return 0.0;
}

ClBs cl_bsrc(uint g_18) {
    ClBs o_14 = ClBs(mat3x3(0.0), vec3(0.0), 0.0, vec3[2](vec3(0.0), vec3(0.0)), vec3[2](vec3(0.0), vec3(0.0)), vec3[2](vec3(0.0), vec3(0.0)));
    Xf xp_1 = Xf(mat3x3(0.0), vec3(0.0));
    vec3 sr = vec3(0.0);
    vec3 sl_1 = vec3(0.0);
    int it_1 = 0;
    int k_23 = 0;
    uint b_38 = (CL_INST + (CL_REC * g_18));
    uint _e6 = md_at(b_38);
    float _e9 = cl_f((b_38 + 2u));
    vec3 _e12 = cl_v3_((b_38 + 4u));
    mat3x3 _e13 = cl_a(g_18);
    float _e16 = cl_f((b_38 + 36u));
    vec3 _e18 = cl_j(_e6, 0u);
    vec3 _e21 = cl_v3_((b_38 + 44u));
    vec3 sm_4 = (((_e21 - _e12) * _e13) / vec3(_e9));
    ClH _e30 = cl_hground(1.0, 0.0, _e18, sm_4, (CL_BURY / _e9), _e16);
    vec3 hu = vec3(0.0, sin(_e30.th), cos(_e30.th));
    vec3 he = vec3(0.0, cos(_e30.th), -(sin(_e30.th)));
    o_14.hr = (_e13 * mat3x3(he, hu, cross(he, hu)));
    o_14.hs = (_e9 * _e16);
    o_14.hp = (_e12 + (_e13 * (_e9 * _e30.b)));
    float _e57 = cl_f((b_38 + 34u));
    float _e68 = cl_f((b_38 + 33u));
    float _e76 = cl_f((b_38 + 28u));
    float c_50 = min((((0.9 - (0.1 + (0.35 * (_e57 - 0.6)))) - (0.18 * (_e68 - 1.0))) * _e76), 1.12);
    float _e82 = cl_f((b_38 + 31u));
    Xf _e83 = cl_xf_id();
    mat3x3 _e89 = cl_rx(((0.36 * c_50) + (0.04 * _e82)));
    Xf _e90 = cl_about(_e83, _e18, _e89);
    xp_1 = _e90;
    vec3 _e94 = xp_1.t;
    xp_1.t = (_e94 + vec3(0.0, -((0.25 + (8.3 * c_50))), (0.5 - (3.2 * c_50))));
    Xf _e107 = xp_1;
    vec3 _e109 = cl_j(_e6, 1u);
    mat3x3 _e117 = cl_rx((((0.72 * c_50) - 0.07) + (0.12 * _e82)));
    Xf _e118 = cl_about(_e107, _e109, _e117);
    vec3 _e120 = cl_j(_e6, 3u);
    vec3 _e121 = cl_pos(_e118, _e120);
    sr = _e121;
    vec3 _e124 = cl_j(_e6, 6u);
    vec3 _e125 = cl_pos(_e118, _e124);
    sl_1 = _e125;
    vec3 glow_l_1 = _e30.b;
    vec3 gr_2 = (_e30.b + (hu * 4.0));
    vec3 _e133 = cl_j(_e6, 4u);
    vec3 _e135 = cl_j(_e6, 3u);
    float l1r = length((_e133 - _e135));
    vec3 _e139 = cl_j(_e6, 5u);
    vec3 _e141 = cl_j(_e6, 4u);
    float l2r = length((_e139 - _e141));
    vec3 _e145 = cl_j(_e6, 7u);
    vec3 _e147 = cl_j(_e6, 6u);
    float l1l = length((_e145 - _e147));
    vec3 _e151 = cl_j(_e6, 8u);
    vec3 _e153 = cl_j(_e6, 7u);
    float l2l = (length((_e151 - _e153)) + 2.5);
    bool loop_init_31 = true;
    while(true) {
        if (!loop_init_31) {
            int _e199 = it_1;
            it_1 = (_e199 + 1);
        }
        loop_init_31 = false;
        int _e160 = it_1;
        if ((_e160 < 2)) {
        } else {
            break;
        }
        {
            vec3 _e163 = sl_1;
            vec3 dl_3 = (glow_l_1 - _e163);
            vec3 s1_6 = (dl_3 * max((1.0 - ((0.97 * (l1l + l2l)) / max(length(dl_3), 0.01))), 0.0));
            vec3 _e177 = sl_1;
            sl_1 = (_e177 + s1_6);
            vec3 _e179 = sr;
            sr = (_e179 + s1_6);
            vec3 _e181 = sr;
            vec3 dr_1 = (gr_2 - _e181);
            vec3 s2_2 = (dr_1 * max((1.0 - ((0.97 * (l1r + l2r)) / max(length(dr_1), 0.01))), 0.0));
            vec3 _e195 = sl_1;
            sl_1 = (_e195 + s2_2);
            vec3 _e197 = sr;
            sr = (_e197 + s2_2);
        }
    }
    bool loop_init_32 = true;
    while(true) {
        if (!loop_init_32) {
            int _e292 = k_23;
            k_23 = (_e292 + 1);
        }
        loop_init_32 = false;
        int _e204 = k_23;
        if ((_e204 < 2)) {
        } else {
            break;
        }
        {
            vec3 _e207 = sl_1;
            vec3 _e208 = sr;
            int _e209 = k_23;
            vec3 s0_7 = ((_e209 == 0) ? _e208 : _e207);
            int _e213 = k_23;
            vec3 w0_4 = ((_e213 == 0) ? gr_2 : glow_l_1);
            int _e217 = k_23;
            float l1_2 = ((_e217 == 0) ? l1r : l1l);
            int _e221 = k_23;
            float l2_4 = ((_e221 == 0) ? l2r : l2l);
            vec3 ev = (w0_4 - s0_7);
            float dd_4 = clamp(length(ev), (0.3 * (l1_2 + l2_4)), (0.999 * (l1_2 + l2_4)));
            vec3 dir_6 = normalize(ev);
            float a_38 = ((((l1_2 * l1_2) - (l2_4 * l2_4)) + (dd_4 * dd_4)) / (2.0 * dd_4));
            int _e244 = k_23;
            vec3 pole_1 = (_e118.r * normalize(vec3(((_e244 == 0) ? -0.8 : 0.8), -0.5, -0.2)));
            vec3 pv_3 = normalize(((pole_1 - (dir_6 * dot(pole_1, dir_6))) + vec3(0.0, -0.001, 0.0)));
            vec3 el_1 = ((s0_7 + (dir_6 * a_38)) + (pv_3 * sqrt(max(((l1_2 * l1_2) - (a_38 * a_38)), 0.0))));
            int _e275 = k_23;
            o_14.s[_e275] = (_e12 + (_e13 * (_e9 * s0_7)));
            int _e281 = k_23;
            o_14.e[_e281] = (_e12 + (_e13 * (_e9 * el_1)));
            int _e287 = k_23;
            o_14.w[_e287] = (_e12 + (_e13 * (_e9 * w0_4)));
        }
    }
    ClBs _e295 = o_14;
    return _e295;
}

float cl_dbland(vec2 xz_1, float gy_7) {
    uint _e2 = cl_flags();
    if (((_e2 & 8u) == 0u)) {
        return gy_7;
    }
    float u_35 = (length(xz_1) / CL_CRATER);
    float _e11 = cl_f(4u);
    float fl_3 = (_e11 - (61.600002 * pow(max((1.0 - (u_35 * u_35)), 0.0), 0.8)));
    return mix(fl_3, gy_7, smoothstep(0.92, 1.05, u_35));
}

vec3 cl_dbh(uint i_22, uint g_19, uint k_24) {
    uvec3 _e6 = pcg3d(uvec3(i_22, (g_19 + 17u), k_24));
    return (vec3(_e6) * 2.3283064e-10);
}

ClPc cl_pc(uint g_20, uint i_23, float tg, ClBs bs, float gy_8) {
    ClPc o_15 = ClPc(vec3(0.0), mat3x3(0.0), vec3(0.0), 0.0, vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0u);
    uint part = 2u;
    vec3 p0_3 = vec3(0.0);
    float x_13 = 0.0;
    bool local_134 = false;
    vec3 u_9 = vec3(0.0);
    vec3 shp = vec3(0.85, 1.0, 0.7);
    vec3 _e7 = cl_dbh(i_23, g_20, 81u);
    vec3 _e9 = cl_dbh(i_23, g_20, 82u);
    vec3 _e11 = cl_dbh(i_23, g_20, 83u);
    uint cls = ((i_23 < 4u) ? 0u : ((i_23 < 16u) ? 1u : 2u));
    if ((cls == 0u)) {
        part = ((i_23 == 3u) ? 1u : 0u);
    } else {
        if ((cls == 1u)) {
            part = ((i_23 < 10u) ? 0u : ((i_23 < 13u) ? 1u : 2u));
        } else {
            part = ((_e7.x < 0.35) ? 0u : ((_e7.x < 0.55) ? 1u : 2u));
        }
    }
    uint _e56 = md_at((CL_INST + (CL_REC * g_20)));
    uint _e62 = part;
    if ((_e62 == 2u)) {
        uint k_34 = ((_e7.y < 0.5) ? 0u : 1u);
        if ((_e7.z < 0.45)) {
            uint _e76 = cl_mask(g_20);
            local_134 = (((_e76 >> (3u + (2u * k_34))) & 1u) == 1u);
        } else {
            local_134 = false;
        }
        bool upper = local_134;
        float s_31 = (0.12 + (0.8 * _e9.x));
        vec3 a_39 = (upper ? bs.s[k_34] : bs.e[k_34]);
        vec3 bb_3 = (upper ? bs.e[k_34] : bs.w[k_34]);
        p0_3 = (mix(a_39, bb_3, s_31) + ((_e11 - vec3(0.5)) * 8.0));
        x_13 = ((upper ? 1.5 : 1.0) + (0.5 * (1.0 - s_31)));
        mat3x3 _e125 = cl_arc(vec3(0.0, 1.0, 0.0), normalize((bb_3 - a_39)));
        o_15.r0_ = _e125;
        o_15.mesh = ((((CL_NB * _e56) + 3u) + (2u * k_34)) + (upper ? 0u : 1u));
    } else {
        vec3 _e141 = cl_v3_((432u + 4u));
        vec3 _e144 = cl_v3_((432u + 7u));
        float hh_1 = max(((_e141.y + _e144.y) - 32.0), 3.0);
        u_9 = vec3((9.25 + ((_e11.x - 0.5) * 1.2)), mix((_e141.y + 1.0), (32.0 - (1.1 * hh_1)), _e9.y), (4.0 + ((_e11.z - 0.5) * 1.2)));
        uint _e177 = part;
        if ((_e177 == 0u)) {
            u_9 = vec3((_e141.x + (_e144.x * (0.15 + (0.7 * _e9.x)))), (32.0 + (hh_1 * ((1.4 * _e9.y) - 0.7))), (_e141.z + (_e144.z * (0.15 + (0.7 * _e9.z)))));
        }
        vec3 _e209 = u_9;
        p0_3 = (bs.hp + (bs.hr * ((_e209 - vec3(9.25, 7.0, 4.0)) * bs.hs)));
        float _e220 = u_9.y;
        x_13 = (1.0 - ((_e220 - 7.0) / CL_HL));
        o_15.r0_ = bs.hr;
        o_15.mesh = 26u;
    }
    float _e232 = x_13;
    o_15.age = (tg - max((((_e232 + 0.4) / 7.5) + (0.04 * _e11.y)), 0.0));
    o_15.L = ((cls == 0u) ? (22.0 + (14.0 * _e7.z)) : ((cls == 1u) ? (8.0 + (8.0 * _e7.z)) : (2.0 + ((4.0 * _e9.z) * _e9.z))));
    uint _e273 = part;
    if ((_e273 == 0u)) {
        shp = vec3(1.0, (0.5 + (0.35 * _e11.x)), (0.7 + (0.3 * _e11.z)));
    } else {
        uint _e288 = part;
        if ((_e288 == 1u)) {
            shp = vec3((0.4 + (0.15 * _e11.x)), 1.0, (0.4 + (0.15 * _e11.z)));
        }
    }
    float _e305 = o_15.L;
    vec3 _e308 = shp;
    o_15.e = ((0.5 * _e305) * _e308);
    float _e313 = o_15.e.x;
    float _e316 = o_15.e.y;
    float _e319 = o_15.e.z;
    o_15.v = max(1.0, ceil(((max(_e313, max(_e316, _e319)) / 5.0) - 0.01)));
    if ((cls == 2u)) {
        vec3 _e333 = o_15.e;
        o_15.e = max(floor((_e333 + vec3(0.5))), vec3(0.5));
    }
    vec3 rnd = normalize((((_e11 * 2.0) - vec3(1.0)) + vec3(0.0, 0.35, 0.0)));
    vec3 axw = o_15.r0_[1];
    vec3 side_3 = normalize(((rnd - (axw * (0.85 * dot(rnd, axw)))) + vec3(0.0, 0.001, 0.0)));
    float spd = ((cls == 0u) ? (3.5 + (5.0 * _e7.y)) : ((cls == 1u) ? (10.0 + (15.0 * _e7.y)) : (20.0 + (34.0 * _e7.y))));
    float vy = (((cls == 0u) ? (4.0 + (6.0 * _e9.x)) : ((cls == 1u) ? (8.0 + (14.0 * _e9.x)) : (12.0 + (26.0 * _e9.x)))) + ((0.4 * abs(side_3.y)) * spd));
    vec2 vh = (side_3.xz * spd);
    float _e418 = o_15.e.x;
    float _e421 = o_15.e.y;
    float _e424 = o_15.e.z;
    float me = min(_e418, min(_e421, _e424));
    float _e430 = p0_3.y;
    float tl0_ = ((vy + sqrt(((vy * vy) + (56.0 * max((_e430 - gy_8), 0.0))))) / CL_DBG);
    vec3 _e440 = p0_3;
    float _e444 = cl_dbland((_e440.xz + (vh * tl0_)), gy_8);
    float yc_1 = (_e444 + (0.1 * me));
    float _e452 = p0_3.y;
    o_15.tl = ((vy + sqrt(((vy * vy) + (56.0 * max((_e452 - yc_1), 0.0))))) / CL_DBG);
    float _e463 = p0_3.y;
    float _e465 = o_15.tl;
    float _e470 = o_15.tl;
    float _e473 = o_15.tl;
    float _e478 = o_15.tl;
    float corr = ((yc_1 - ((_e463 + (vy * _e465)) - ((14.0 * _e470) * _e473))) / _e478);
    float _e481 = o_15.age;
    float _e483 = o_15.tl;
    float a_40 = clamp(_e481, 0.0, _e483);
    vec3 _e487 = p0_3;
    o_15.p = (_e487 + vec3((vh.x * a_40), (((vy * a_40) - ((14.0 * a_40) * a_40)) + (corr * a_40)), (vh.y * a_40)));
    float _e512 = o_15.age;
    float _e514 = o_15.tl;
    o_15.vel = ((_e512 < _e514) ? vec3(vh.x, ((vy + corr) - (CL_DBG * a_40)), vh.y) : vec3(0.0));
    float _e518 = o_15.age;
    float _e520 = o_15.tl;
    if ((_e518 > _e520)) {
        float _e523 = o_15.age;
        float _e525 = o_15.tl;
        float s_32 = (1.0 - exp((-((_e523 - _e525)) * 5.0)));
        float lv = length(vh);
        vec3 _e536 = o_15.p;
        float _e544 = o_15.L;
        o_15.p = ((_e536 + (vec3(vh.x, 0.0, vh.y) * ((min((lv * 0.12), (0.35 * _e544)) / max(lv, 0.001)) * s_32))) - vec3(0.0, ((0.15 * me) * s_32), 0.0));
    }
    o_15.sax = normalize(((_e9 - vec3(0.5)) + vec3(0.0, 0.001, 0.0)));
    o_15.an = ((((cls == 0u) ? (0.45 + (0.6 * _e11.y)) : ((cls == 1u) ? (1.2 + (2.0 * _e11.y)) : (3.0 + (5.0 * _e11.y)))) * ((_e7.x > 0.3) ? 1.0 : -1.0)) * a_40);
    ClPc _e601 = o_15;
    return _e601;
}

mat3x3 cl_pc_r(ClPc pc_1) {
    vec3 _e7 = rot_axis(vec3(1.0, 0.0, 0.0), pc_1.sax, pc_1.an);
    vec3 _e14 = rot_axis(vec3(0.0, 1.0, 0.0), pc_1.sax, pc_1.an);
    vec3 _e21 = rot_axis(vec3(0.0, 0.0, 1.0), pc_1.sax, pc_1.an);
    mat3x3 rs_4 = mat3x3(_e7, _e14, _e21);
    return (pc_1.r0_ * rs_4);
}

ClCuts cl_pc_cuts(uint g_21, uint i_24, vec3 e_1) {
    ClCuts o_16 = ClCuts(vec4[4](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0)), vec4(0.0));
    uint c_27 = 0u;
    bool loop_init_33 = true;
    while(true) {
        if (!loop_init_33) {
            uint _e38 = c_27;
            c_27 = (_e38 + 1u);
        }
        loop_init_33 = false;
        uint _e6 = c_27;
        if ((_e6 < 4u)) {
        } else {
            break;
        }
        {
            uint _e10 = c_27;
            vec3 _e12 = cl_dbh(i_24, g_21, (90u + _e10));
            vec3 n_19 = normalize(((_e12 - vec3(0.5)) + vec3(0.001, 0.0, 0.0)));
            uint _e23 = c_27;
            o_16.q[_e23] = vec4(n_19, ((i_24 >= 16u) ? CL_BIG : ((0.4 + (0.42 * _e12.x)) * dot(abs(n_19), e_1))));
        }
    }
    vec3 _e42 = cl_dbh(i_24, g_21, 85u);
    uint ox = (((_e42.x > 0.5) ? 1u : 0u) + ((_e42.x > 0.8) ? 1u : 0u));
    o_16.out_ = vec4((mix(vec3(0.0), vec3(1.0), equal(uvec3(ox), uvec3(0u, 1u, 2u))) * ((_e42.y > 0.5) ? 1.0 : -1.0)), 0.0);
    ClCuts _e77 = o_16;
    return _e77;
}

ClVx cl_vox(vec3 o_17, vec3 d_10, vec3 e_2, float v_7, ClCuts cu, float tmax_9) {
    ClVx r_7 = ClVx(0.0, vec3(0.0));
    bool local_135 = false;
    uint ax_3 = 0u;
    vec3 cell = vec3(0.0);
    vec3 tnext = vec3(0.0);
    float tc_1 = 0.0;
    int s_11 = 0;
    bool local_136 = false;
    bool local_137 = false;
    bool local_138 = false;
    r_7.t = CL_BIG;
    vec3 nb_1 = clamp(floor(((e_2 / vec3(v_7)) + vec3(0.5))), vec3(1.0), vec3(5.0));
    vec3 B_1 = (nb_1 * v_7);
    vec3 sd_3 = mix(d_10, vec3(1e-6), lessThan(abs(d_10), vec3(1e-6)));
    vec3 inv_4 = (vec3(1.0) / sd_3);
    vec3 ta_3 = ((-(B_1) - o_17) * inv_4);
    vec3 tb_4 = ((B_1 - o_17) * inv_4);
    vec3 tn_3 = min(ta_3, tb_4);
    vec3 tf_2 = max(ta_3, tb_4);
    float t0_7 = max(max(tn_3.x, tn_3.y), max(tn_3.z, 0.0));
    float t1_5 = min(min(tf_2.x, tf_2.y), min(tf_2.z, tmax_9));
    if ((t0_7 >= t1_5)) {
        ClVx _e52 = r_7;
        return _e52;
    }
    if ((tn_3.x >= tn_3.y)) {
        local_135 = (tn_3.x >= tn_3.z);
    } else {
        local_135 = false;
    }
    bool _e69 = local_135;
    ax_3 = (_e69 ? 0u : ((tn_3.y >= tn_3.z) ? 1u : 2u));
    vec3 st_3 = sign(sd_3);
    cell = clamp(floor(((o_17 + (d_10 * (t0_7 + (0.001 * v_7)))) / vec3(v_7))), -(nb_1), (nb_1 - vec3(1.0)));
    vec3 tdel = abs((v_7 * inv_4));
    vec3 _e89 = cell;
    tnext = ((((_e89 + max(st_3, vec3(0.0))) * v_7) - o_17) * inv_4);
    tc_1 = t0_7;
    bool loop_init_34 = true;
    while(true) {
        if (!loop_init_34) {
            int _e241 = s_11;
            s_11 = (_e241 + 1);
        }
        loop_init_34 = false;
        int _e101 = s_11;
        if ((_e101 < 30)) {
        } else {
            break;
        }
        {
            vec3 _e104 = cell;
            vec3 c_51 = ((_e104 + vec3(0.5)) * v_7);
            float m_15 = min(min((cu.q[0].w - dot(cu.q[0].xyz, c_51)), (cu.q[1].w - dot(cu.q[1].xyz, c_51))), min((cu.q[2].w - dot(cu.q[2].xyz, c_51)), (cu.q[3].w - dot(cu.q[3].xyz, c_51))));
            if ((m_15 >= 0.0)) {
                float _e147 = tc_1;
                r_7.t = _e147;
                uint _e154 = ax_3;
                r_7.n = (-(st_3) * mix(vec3(0.0), vec3(1.0), equal(uvec3(_e154), uvec3(0u, 1u, 2u))));
                ClVx _e163 = r_7;
                return _e163;
            }
            float _e165 = tnext.x;
            float _e167 = tnext.y;
            if ((_e165 <= _e167)) {
                float _e172 = tnext.x;
                float _e174 = tnext.z;
                local_136 = (_e172 <= _e174);
            } else {
                local_136 = false;
            }
            bool _e177 = local_136;
            if (_e177) {
                ax_3 = 0u;
                float _e180 = tnext.x;
                tc_1 = _e180;
                float _e183 = tnext.x;
                tnext.x = (_e183 + tdel.x);
                float _e188 = cell.x;
                cell.x = (_e188 + st_3.x);
            } else {
                float _e192 = tnext.y;
                float _e194 = tnext.z;
                if ((_e192 <= _e194)) {
                    ax_3 = 1u;
                    float _e198 = tnext.y;
                    tc_1 = _e198;
                    float _e201 = tnext.y;
                    tnext.y = (_e201 + tdel.y);
                    float _e206 = cell.y;
                    cell.y = (_e206 + st_3.y);
                } else {
                    ax_3 = 2u;
                    float _e211 = tnext.z;
                    tc_1 = _e211;
                    float _e214 = tnext.z;
                    tnext.z = (_e214 + tdel.z);
                    float _e219 = cell.z;
                    cell.z = (_e219 + st_3.z);
                }
            }
            float _e222 = tc_1;
            if (!((_e222 > t1_5))) {
                vec3 _e227 = cell;
                local_137 = any(lessThan(_e227, -(nb_1)));
            } else {
                local_137 = true;
            }
            bool _e232 = local_137;
            if (!(_e232)) {
                vec3 _e236 = cell;
                local_138 = any(greaterThanEqual(_e236, nb_1));
            } else {
                local_138 = true;
            }
            bool _e240 = local_138;
            if (_e240) {
                break;
            }
        }
    }
    ClVx _e244 = r_7;
    return _e244;
}

ClBs cl_bs_now(uint g_22) {
    ClBs o_18 = ClBs(mat3x3(0.0), vec3(0.0), 0.0, vec3[2](vec3(0.0), vec3(0.0)), vec3[2](vec3(0.0), vec3(0.0)), vec3[2](vec3(0.0), vec3(0.0)));
    uint q_26 = (CL_PC_PORT + (32u * g_22));
    vec3 _e7 = cl_v3_(q_26);
    o_18.hp = _e7;
    float _e11 = cl_f((q_26 + 3u));
    o_18.hs = _e11;
    vec3 _e17 = cl_v3_((q_26 + 4u));
    o_18.hr = mat3x3(vec3(0.0), _e17, vec3(0.0));
    vec3 _e25 = cl_v3_((q_26 + 8u));
    o_18.s[0] = _e25;
    vec3 _e30 = cl_v3_((q_26 + 12u));
    o_18.s[1] = _e30;
    ClBs _e31 = o_18;
    return _e31;
}

ClPc cl_pc_at(uint q_10) {
    ClPc o_19 = ClPc(vec3(0.0), mat3x3(0.0), vec3(0.0), 0.0, vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0u);
    vec3 _e3 = cl_v3_(q_10);
    o_19.p = _e3;
    float _e7 = cl_f((q_10 + 3u));
    o_19.age = _e7;
    float _e11 = cl_f((q_10 + 4u));
    o_19.tl = _e11;
    float _e15 = cl_f((q_10 + 5u));
    o_19.L = _e15;
    vec3 _e19 = cl_v3_((q_10 + 8u));
    o_19.vel = _e19;
    float _e23 = cl_f((q_10 + 11u));
    o_19.v = _e23;
    vec3 _e27 = cl_v3_((q_10 + 12u));
    o_19.e = _e27;
    uint _e31 = md_at((q_10 + 15u));
    o_19.mesh = _e31;
    vec3 _e35 = cl_v3_((q_10 + 16u));
    vec3 _e38 = cl_v3_((q_10 + 20u));
    vec3 _e41 = cl_v3_((q_10 + 24u));
    o_19.r0_ = mat3x3(_e35, _e38, _e41);
    ClPc _e43 = o_19;
    return _e43;
}

ClDb cl_debris(vec3 ro_13, vec3 rd_18, float t_23, float tmax_10) {
    ClDb o_20 = ClDb(vec3(0.0), 0.0, 0.0, vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    float tr_5 = 1.0;
    ClPc hp = ClPc(vec3(0.0), mat3x3(0.0), vec3(0.0), 0.0, vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0u);
    ClVx hv = ClVx(0.0, vec3(0.0));
    mat3x3 hr_1 = mat3x3(vec3(1.0, 0.0, 0.0), vec3(0.0, 1.0, 0.0), vec3(0.0, 0.0, 1.0));
    vec4 ho = vec4(0.0);
    ClCuts hcu = ClCuts(vec4[4](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0)), vec4(0.0));
    bool found = false;
    uint hq = 0u;
    int walks = 0;
    uint g_23 = 0u;
    bool local_139 = false;
    bool local_140 = false;
    bool local_141 = false;
    bool local_142 = false;
    bool local_143 = false;
    bool local_144 = false;
    uint i_25 = 0u;
    bool local_145 = false;
    bool local_146 = false;
    bool local_147 = false;
    bool local_148 = false;
    bool local_149 = false;
    float brk = 0.0;
    uint c_28 = 0u;
    o_20.t = tmax_10;
    o_20.dust = 0.0;
    o_20.a = (1.0 - smoothstep(33.0, 33.95, t_23));
    float _e15 = o_20.a;
    if ((_e15 <= 0.0)) {
        ClDb _e18 = o_20;
        return _e18;
    }
    bool loop_init_35 = true;
    while(true) {
        if (!loop_init_35) {
            uint _e435 = g_23;
            g_23 = (_e435 + 1u);
        }
        loop_init_35 = false;
        uint _e49 = g_23;
        if ((_e49 < CL_NG)) {
        } else {
            break;
        }
        {
            uint _e52 = g_23;
            float _e53 = cl_tb(_e52);
            float tg_3 = (t_23 - _e53);
            if ((tg_3 <= 0.0)) {
                continue;
            }
            uint _e59 = g_23;
            uint b_39 = (CL_INST + (CL_REC * _e59));
            vec3 _e64 = cl_v3_((b_39 + 44u));
            vec3 _e67 = cl_v3_((b_39 + 4u));
            vec3 cc = (ro_13 - (mix(_e64, vec3(_e67.x, _e64.y, _e67.z), 0.4) + vec3(0.0, 40.0, 0.0)));
            float cb_1 = dot(cc, rd_18);
            float cr_1 = (150.0 + (90.0 * min(tg_3, 2.5)));
            float cq = (((cb_1 * cb_1) - dot(cc, cc)) + (cr_1 * cr_1));
            if (!((cq < 0.0))) {
                local_139 = ((-(cb_1) + sqrt(cq)) < 0.0);
            } else {
                local_139 = true;
            }
            bool _e103 = local_139;
            if (!(_e103)) {
                local_140 = ((-(cb_1) - sqrt(cq)) > tmax_10);
            } else {
                local_140 = true;
            }
            bool _e112 = local_140;
            if (_e112) {
                continue;
            }
            float _e115 = cl_f((b_39 + 5u));
            float gy_13 = (_e115 + CL_BURY);
            float _e119 = cl_f(4u);
            float ylo_2 = (min(gy_13, (_e119 - 61.600002)) - 30.0);
            float ta_4 = max((tg_3 - 0.5), 0.0);
            float yhi_1 = (gy_13 + max(((215.0 + (60.0 * max(tg_3, 0.0))) - ((14.0 * tg_3) * tg_3)), max(((215.0 + (60.0 * ta_4)) - ((14.0 * ta_4) * ta_4)), ((tg_3 < 10.5) ? 80.0 : 40.0))));
            vec2 _e157 = cl_yband(ro_13.y, rd_18.y, ylo_2, yhi_1);
            if (!((_e157.x > _e157.y))) {
                local_141 = (_e157.y < 0.0);
            } else {
                local_141 = true;
            }
            bool _e168 = local_141;
            if (!(_e168)) {
                local_142 = (_e157.x > tmax_10);
            } else {
                local_142 = true;
            }
            bool _e175 = local_142;
            if (_e175) {
                continue;
            }
            uint _e178 = g_23;
            uint pb_1 = ((CL_PC_PORT + (32u * _e178)) + 16u);
            vec3 _e183 = cl_v3_(pb_1);
            vec3 pbc = (ro_13 - _e183);
            float _e187 = cl_f((pb_1 + 3u));
            float pbb = dot(pbc, rd_18);
            float pbq = (((pbb * pbb) - dot(pbc, pbc)) + (_e187 * _e187));
            if (!((pbq < 0.0))) {
                local_143 = ((-(pbb) + sqrt(pbq)) < 0.0);
            } else {
                local_143 = true;
            }
            bool _e205 = local_143;
            if (!(_e205)) {
                local_144 = ((-(pbb) - sqrt(pbq)) > tmax_10);
            } else {
                local_144 = true;
            }
            bool _e214 = local_144;
            if (_e214) {
                continue;
            }
            i_25 = 0u;
            bool loop_init_36 = true;
            while(true) {
                if (!loop_init_36) {
                    uint _e432 = i_25;
                    i_25 = (_e432 + 1u);
                }
                loop_init_36 = false;
                uint _e217 = i_25;
                if ((_e217 < CL_DBN)) {
                } else {
                    break;
                }
                {
                    uint _e222 = g_23;
                    uint _e224 = i_25;
                    uint pq = (258208u + (((CL_DBN * _e222) + _e224) * 32u));
                    float _e231 = cl_f((pq + 3u));
                    vec3 _e232 = cl_v3_(pq);
                    float _e235 = cl_f((pq + 4u));
                    float _e238 = cl_f((pq + 5u));
                    float _e241 = cl_f((pq + 6u));
                    if ((_e231 <= 0.0)) {
                        continue;
                    }
                    vec3 oc_5 = (ro_13 - _e232);
                    float bb_4 = dot(oc_5, rd_18);
                    if ((_e231 < _e235)) {
                        float back_1 = min(_e231, 0.45);
                        vec3 _e251 = cl_v3_((pq + 8u));
                        vec3 pa_2 = ((_e232 - (_e251 * back_1)) - vec3(0.0, ((14.0 * back_1) * back_1), 0.0));
                        vec3 _e263 = ray_seg(rd_18, (pa_2 - ro_13), (_e232 - ro_13));
                        float w_24 = (((0.3 * _e238) + 0.8) + (2.5 * (1.0 - _e263.z)));
                        if ((_e263.x < (2.5 * w_24))) {
                            local_145 = (_e263.y < tmax_10);
                        } else {
                            local_145 = false;
                        }
                        bool _e283 = local_145;
                        if (_e283) {
                            float _e284 = tr_5;
                            tr_5 = (_e284 * (1.0 - (((0.3 * exp(((-(_e263.x) * _e263.x) / (w_24 * w_24)))) * _e263.z) * smoothstep(0.0, 0.3, _e231))));
                        }
                    } else {
                        uint _e303 = i_25;
                        if ((_e303 < 16u)) {
                            local_146 = ((_e231 - _e235) < 4.0);
                        } else {
                            local_146 = false;
                        }
                        bool _e312 = local_146;
                        if (_e312) {
                            float la_2 = (_e231 - _e235);
                            uint _e322 = i_25;
                            float env_6 = ((smoothstep(0.0, 0.08, la_2) * exp((-(la_2) * 0.9))) * ((_e322 < 4u) ? 0.75 : 0.45));
                            float R_5 = (_e238 * (0.7 + (1.3 * (1.0 - exp((-(la_2) * 2.2))))));
                            float _e340 = tr_5;
                            uint _e348 = i_25;
                            uint _e352 = g_23;
                            float _e357 = cl_puff(ro_13, rd_18, tmax_10, (_e232 + vec3(0.0, (0.25 * R_5), 0.0)), R_5, 0.42, env_6, ((float(_e348) * 1.7) + (float(_e352) * 9.1)), t_23);
                            tr_5 = (_e340 * (1.0 - _e357));
                        }
                    }
                    float q_27 = (((bb_4 * bb_4) - dot(oc_5, oc_5)) + (_e241 * _e241));
                    if (!((q_27 < 0.0))) {
                        float _e375 = o_20.t;
                        local_147 = ((-(bb_4) - sqrt(q_27)) > _e375);
                    } else {
                        local_147 = true;
                    }
                    bool _e378 = local_147;
                    if (!(_e378)) {
                        local_148 = ((-(bb_4) + sqrt(q_27)) < 0.0);
                    } else {
                        local_148 = true;
                    }
                    bool _e388 = local_148;
                    if (!(_e388)) {
                        int _e392 = walks;
                        local_149 = (_e392 >= CL_DBV);
                    } else {
                        local_149 = true;
                    }
                    bool _e396 = local_149;
                    if (_e396) {
                        continue;
                    }
                    int _e397 = walks;
                    walks = (_e397 + 1);
                    vec3 _e402 = cl_v3_((pq + 12u));
                    vec3 _e405 = cl_v3_((pq + 16u));
                    vec3 _e408 = cl_v3_((pq + 20u));
                    vec3 _e411 = cl_v3_((pq + 24u));
                    mat3x3 r_25 = mat3x3(_e405, _e408, _e411);
                    uint _e413 = g_23;
                    uint _e414 = i_25;
                    ClCuts _e415 = cl_pc_cuts(_e413, _e414, _e402);
                    float _e420 = cl_f((pq + 11u));
                    float _e422 = o_20.t;
                    ClVx _e423 = cl_vox((oc_5 * r_25), (rd_18 * r_25), _e402, _e420, _e415, _e422);
                    float _e426 = o_20.t;
                    if ((_e423.t < _e426)) {
                        o_20.t = _e423.t;
                        hq = pq;
                        hv = _e423;
                        hr_1 = r_25;
                        ho = _e415.out_;
                        hcu = _e415;
                        found = true;
                    }
                }
            }
        }
    }
    float _e439 = tr_5;
    o_20.dust = (1.0 - _e439);
    bool _e442 = found;
    if (_e442) {
        uint _e443 = hq;
        ClPc _e444 = cl_pc_at(_e443);
        hp = _e444;
        mat3x3 _e446 = hr_1;
        vec3 _e448 = hv.n;
        o_20.n = normalize((_e446 * _e448));
        vec3 _e453 = hp.p;
        float _e456 = o_20.t;
        mat3x3 _e459 = hr_1;
        o_20.lp = (((ro_13 - _e453) + (rd_18 * _e456)) * _e459);
        vec3 _e462 = o_20.lp;
        float _e464 = hp.v;
        vec3 _e468 = hv.n;
        float _e477 = hp.v;
        vec3 cc_1 = ((floor(((_e462 / vec3(_e464)) - (_e468 * 0.5))) + vec3(0.5)) * _e477);
        bool loop_init_37 = true;
        while(true) {
            if (!loop_init_37) {
                uint _e518 = c_28;
                c_28 = (_e518 + 1u);
            }
            loop_init_37 = false;
            uint _e483 = c_28;
            if ((_e483 < 4u)) {
            } else {
                break;
            }
            {
                uint _e487 = c_28;
                vec4 qn_1 = hcu.q[_e487];
                if ((qn_1.w < 1e29)) {
                    float _e493 = brk;
                    vec3 _e495 = hv.n;
                    float _e502 = hp.v;
                    float _e506 = hp.v;
                    brk = max(_e493, (smoothstep(0.3, 0.6, dot(_e495, qn_1.xyz)) * (1.0 - smoothstep((0.7 * _e502), (1.6 * _e506), (qn_1.w - dot(qn_1.xyz, cc_1))))));
                }
            }
        }
        float _e522 = brk;
        vec3 _e524 = hv.n;
        vec4 _e525 = ho;
        float _e536 = hcu.q[0].w;
        o_20.fr = ((_e536 >= 1e29) ? ((dot(_e524, _e525.xyz) < -0.5) ? 1.0 : 0.0) : _e522);
        float _e542 = hp.age;
        o_20.heat = exp((-(_e542) * 0.85));
        float _e549 = hp.v;
        o_20.v = _e549;
        uint _e553 = hp.mesh;
        uint hb_6 = (CL_MESH + (16u * _e553));
        uint _e558 = md_at((hb_6 + 2u));
        uint ntri = max(_e558, 1u);
        uint _e563 = md_at((hb_6 + 1u));
        float _e565 = hp.L;
        uint _e570 = hp.mesh;
        uint _e574 = pcg((uint((_e565 * 977.0)) + (_e570 * 131u)));
        uint tri_1 = (_e563 + ((_e574 % ntri) * 2u));
        uint _e581 = md_at((hb_6 + 3u));
        uint _e582 = md_at(tri_1);
        uint _e590 = md_at(((_e581 + ((_e582 & 65535u) * 3u)) + 2u));
        vec4 _e591 = cl_rgba(_e590);
        float gr_3 = dot(_e591.xyz, vec3(0.3, 0.5, 0.2));
        float gx = clamp(((_e591.y - max(_e591.x, _e591.z)) * 5.0), 0.0, 1.0);
        o_20.col = (mix(_e591.xyz, vec3(gr_3), max((0.35 + (0.4 * _e591.w)), gx)) * 0.9);
    }
    ClDb _e618 = o_20;
    return _e618;
}

vec3 cl_bsden(vec3 q_11, vec3 A, vec3 B, vec3 C, float tg_1, float sc_2, bool fine_1) {
    float den = 0.0;
    vec3 ab_8 = (B - A);
    float u1_ = clamp((dot((q_11 - A), ab_8) / max(dot(ab_8, ab_8), 1.0)), 0.0, 1.0);
    float d1_ = length(((q_11 - A) - (ab_8 * u1_)));
    vec3 bc_1 = (C - B);
    float u2_ = clamp((dot((q_11 - B), bc_1) / max(dot(bc_1, bc_1), 1.0)), 0.0, 1.0);
    float d2_1 = length(((q_11 - B) - (bc_1 * u2_)));
    float x_21 = ((d1_ < d2_1) ? u1_ : (1.0 + u2_));
    float a_41 = (tg_1 - ((x_21 + 0.4) / 7.5));
    if ((a_41 <= 0.0)) {
        return vec3(0.0, a_41, 1.0);
    }
    float R_6 = ((sc_2 * ((1.5 + (6.5 * (1.0 - exp((-(a_41) * 2.4))))) + (1.2 * a_41))) * (1.0 + (0.45 * (1.0 - min(x_21, 1.0)))));
    float _e84 = gfbm3_(((q_11 * (0.2 / sc_2)) + vec3(0.0, (-0.35 * a_41), 0.0)), (fine_1 ? 3 : 1));
    float dd_5 = ((min(d1_, d2_1) + (((_e84 - 0.5) * R_6) * 1.25)) / R_6);
    if ((dd_5 > 1.0)) {
        return vec3(0.0, a_41, dd_5);
    }
    den = (smoothstep(1.0, 0.72, dd_5) * (0.2 + (0.8 * smoothstep(0.2, 0.8, dd_5))));
    if (fine_1) {
        float _e118 = gnoise3_(((q_11 * (0.32 / sc_2)) + vec3(3.0, (-0.8 * a_41), 7.0)));
        float _e119 = den;
        den = (_e119 * clamp((((_e118 - 0.22) - (0.3 * (1.0 - exp((-(a_41) * 0.5))))) * 3.0), 0.0, 1.0));
    }
    float _e135 = den;
    return vec3(((_e135 * exp((-(a_41) * 0.45))) * (1.0 - smoothstep(4.5, 7.5, a_41))), a_41, dd_5);
}

vec4 cl_bsmoke(vec3 ro_14, vec3 rd_19, float t_24, float tmax_11, float jit_2, inout float dist_1) {
    vec4 acc_5 = vec4(0.0);
    float dw = 0.0;
    float dn0_ = 0.0;
    uint g_24 = 0u;
    bool local_150 = false;
    float s0_3 = 0.0;
    float s1_1 = 0.0;
    float tr_6 = 0.0;
    vec3 col_1 = vec3(0.0);
    int i_26 = 0;
    vec3 c_29 = vec3(0.0);
    vec4 _e15 = _group_0_binding_4_fs.sun;
    vec3 sun_3 = _e15.xyz;
    vec3 L_8 = normalize((((sun_3.y > -0.04) ? sun_3 : -(sun_3)) + vec3(0.0, 0.03, 0.0)));
    float day_3 = clamp(((sun_3.y * 2.5) + 0.35), 0.0, 1.0);
    vec3 wind_1 = vec3(0.85, 0.0, 0.5);
    bool loop_init_38 = true;
    while(true) {
        if (!loop_init_38) {
            uint _e408 = g_24;
            g_24 = (_e408 + 1u);
        }
        loop_init_38 = false;
        uint _e40 = g_24;
        if ((_e40 < CL_NG)) {
        } else {
            break;
        }
        {
            uint _e43 = g_24;
            float _e44 = cl_tb(_e43);
            float tg_4 = (t_24 - _e44);
            if (!((tg_4 <= 0.0))) {
                local_150 = (tg_4 > 7.8);
            } else {
                local_150 = true;
            }
            bool _e54 = local_150;
            if (_e54) {
                continue;
            }
            uint _e57 = g_24;
            uint b_40 = (CL_INST + (CL_REC * _e57));
            float _e62 = cl_f((b_40 + 2u));
            float _e65 = cl_f((b_40 + 5u));
            float gy_14 = (_e65 + CL_BURY);
            vec3 _e70 = cl_v3_((b_40 + 44u));
            vec3 _e73 = cl_v3_((b_40 + 4u));
            vec3 dr_2 = ((wind_1 * (4.0 * tg_4)) + vec3(0.0, ((_e62 * 1.6) * tg_4), 0.0));
            vec3 ce_1 = ((mix(_e70, vec3(_e73.x, _e70.y, _e73.z), 0.4) + vec3(0.0, 35.0, 0.0)) + dr_2);
            float cr_2 = (110.0 + ((_e62 * 16.0) * min(tg_4, 4.0)));
            vec3 oc_6 = (ro_14 - ce_1);
            float bb_5 = dot(oc_6, rd_19);
            float q0_1 = (((bb_5 * bb_5) - dot(oc_6, oc_6)) + (cr_2 * cr_2));
            if ((q0_1 <= 0.0)) {
                continue;
            }
            if ((max((-(bb_5) - sqrt(q0_1)), 0.0) >= min((-(bb_5) + sqrt(q0_1)), tmax_11))) {
                continue;
            }
            uint _e122 = g_24;
            ClBs _e123 = cl_bs_now(_e122);
            vec3 A_1 = (_e123.hp + (_e123.hr[1] * (25.0 * _e123.hs)));
            vec3 B_2 = _e123.hp;
            vec3 C_1 = (0.5 * (_e123.s[0] + _e123.s[1]));
            vec3 dm = ((wind_1 * (tg_4 * (3.0 + (0.05 * max(((0.5 * (B_2.y + C_1.y)) - gy_14), 0.0))))) + vec3(0.0, ((_e62 * 1.6) * tg_4), 0.0));
            float Rm = ((((_e62 * (8.0 + (1.2 * tg_4))) * 1.45) * 1.4) + 6.0);
            vec3 _e176 = ray_seg(rd_19, ((A_1 + dm) - ro_14), ((B_2 + dm) - ro_14));
            vec3 _e181 = ray_seg(rd_19, ((B_2 + dm) - ro_14), ((C_1 + dm) - ro_14));
            float sa_1 = (sqrt(max(((Rm * Rm) - (_e176.x * _e176.x)), 0.0)) / max(length(cross(rd_19, normalize((B_2 - A_1)))), 0.35));
            float sb_1 = (sqrt(max(((Rm * Rm) - (_e181.x * _e181.x)), 0.0)) / max(length(cross(rd_19, normalize((C_1 - B_2)))), 0.35));
            s0_3 = 1000000000.0;
            s1_1 = 0.0;
            if ((_e176.x < Rm)) {
                s0_3 = (_e176.y - sa_1);
                s1_1 = (_e176.y + sa_1);
            }
            if ((_e181.x < Rm)) {
                float _e224 = s0_3;
                s0_3 = min(_e224, (_e181.y - sb_1));
                float _e228 = s1_1;
                s1_1 = max(_e228, (_e181.y + sb_1));
            }
            float _e232 = s0_3;
            s0_3 = max(_e232, 0.0);
            float _e235 = s1_1;
            s1_1 = min(_e235, tmax_11);
            float _e237 = s1_1;
            float _e238 = s0_3;
            if ((_e237 <= _e238)) {
                continue;
            }
            float _e240 = s1_1;
            float _e241 = s0_3;
            float ds_6 = ((_e240 - _e241) / 14.0);
            tr_6 = 1.0;
            col_1 = vec3(0.0);
            i_26 = 0;
            bool loop_init_39 = true;
            while(true) {
                if (!loop_init_39) {
                    int _e384 = i_26;
                    i_26 = (_e384 + 1);
                }
                loop_init_39 = false;
                int _e252 = i_26;
                if ((_e252 < 14)) {
                } else {
                    break;
                }
                {
                    float _e255 = s0_3;
                    int _e256 = i_26;
                    vec3 p_37 = (ro_14 + (rd_19 * (_e255 + (ds_6 * (float(_e256) + jit_2)))));
                    float hgt = max((p_37.y - gy_14), 0.0);
                    vec3 q_28 = ((p_37 - (wind_1 * (tg_4 * (3.0 + (0.05 * hgt))))) - vec3(0.0, ((_e62 * 1.6) * tg_4), 0.0));
                    vec3 _e282 = cl_bsden(q_28, A_1, B_2, C_1, tg_4, _e62, true);
                    if ((_e282.x <= 0.002)) {
                        continue;
                    }
                    vec3 _e291 = cl_bsden((q_28 + (L_8 * (_e62 * 5.0))), A_1, B_2, C_1, tg_4, _e62, false);
                    float sh_2 = _e291.x;
                    float lit_5 = exp((-(sh_2) * 2.6));
                    float a_42 = (1.0 - exp(((-(_e282.x) * ds_6) * 0.09)));
                    vec3 alb_5 = (vec3(0.25, 0.22, 0.185) * (0.75 + (0.25 * smoothstep(0.2, 0.9, _e282.z))));
                    c_29 = ((alb_5 * ((0.1 + (0.16 * day_3)) + ((0.85 * day_3) * lit_5))) + (vec3(0.01, 0.012, 0.016) * (1.0 - day_3)));
                    vec3 _e336 = c_29;
                    c_29 = (_e336 + (vec3(0.12, 1.0, 0.45) * ((2.6 * exp((-(_e282.y) * 6.0))) * (1.0 - smoothstep(0.1, 0.9, _e282.z)))));
                    vec3 _e357 = col_1;
                    vec3 _e358 = c_29;
                    float _e360 = tr_6;
                    col_1 = (_e357 + ((_e358 * a_42) * _e360));
                    float _e363 = dw;
                    float _e364 = tr_6;
                    dw = (_e363 + (a_42 * _e364));
                    float _e367 = dn0_;
                    float _e368 = tr_6;
                    float _e370 = s0_3;
                    int _e371 = i_26;
                    dn0_ = (_e367 + ((a_42 * _e368) * (_e370 + (ds_6 * float(_e371)))));
                    float _e377 = tr_6;
                    tr_6 = (_e377 * (1.0 - a_42));
                    float _e381 = tr_6;
                    if ((_e381 < 0.02)) {
                        break;
                    }
                }
            }
            vec4 _e387 = acc_5;
            vec3 _e389 = col_1;
            float _e391 = acc_5.w;
            float _e397 = acc_5.w;
            float _e399 = acc_5.w;
            float _e402 = tr_6;
            acc_5 = vec4((_e387.xyz + (_e389 * (1.0 - _e391))), (_e397 + ((1.0 - _e399) * (1.0 - _e402))));
        }
    }
    float _e412 = dn0_;
    float _e413 = dw;
    float _e417 = dw;
    dist_1 = ((_e417 > 0.0) ? (_e412 / max(_e413, 0.0001)) : CL_BIG);
    vec4 _e421 = acc_5;
    return _e421;
}

vec3 cl_flash(vec3 ro_15, vec3 rd_20, float t_25, float scene_len_3) {
    vec3 col_2 = vec3(0.0);
    uint g_25 = 0u;
    bool local_151 = false;
    bool local_152 = false;
    bool local_153 = false;
    vec3 pt = vec3(0.0);
    float r_8 = 0.0;
    float amp = 0.0;
    bool local_154 = false;
    float amp_1 = 0.0;
    float r_9 = 1.0;
    float y = 0.0;
    bool loop_init_40 = true;
    while(true) {
        if (!loop_init_40) {
            uint _e271 = g_25;
            g_25 = (_e271 + 1u);
        }
        loop_init_40 = false;
        uint _e9 = g_25;
        if ((_e9 < CL_NG)) {
        } else {
            break;
        }
        {
            uint _e14 = g_25;
            uint b_41 = (CL_INST + (CL_REC * _e14));
            float _e19 = cl_f((b_41 + 23u));
            float _e22 = cl_f((b_41 + 10u));
            float tt_11 = (t_25 - ((t_25 >= _e19) ? _e19 : _e22));
            uint _e26 = g_25;
            float _e27 = cl_tb(_e26);
            float tg_5 = (t_25 - _e27);
            if (!((tt_11 < 0.0))) {
                if ((tt_11 > 1.2)) {
                    local_152 = (t_25 < CL_CHARGE);
                } else {
                    local_152 = false;
                }
                bool _e41 = local_152;
                local_151 = _e41;
            } else {
                local_151 = true;
            }
            bool _e43 = local_151;
            if (!(_e43)) {
                local_153 = (tg_5 > 1.6);
            } else {
                local_153 = true;
            }
            bool _e50 = local_153;
            if (_e50) {
                continue;
            }
            vec3 _e53 = cl_v3_((b_41 + 44u));
            pt = _e53;
            r_8 = (14.0 + (90.0 * (1.0 - exp((-(tt_11) * 9.0)))));
            amp = ((((t_25 >= _e19) ? 1.25 : 2.0) * exp((-(tt_11) * 3.6))) * smoothstep(0.0, 0.03, tt_11));
            if ((t_25 > CL_CHARGE)) {
                uint _e84 = g_25;
                float _e85 = cl_tb(_e84);
                float x_22 = clamp(((t_25 - CL_CHARGE) / (_e85 - CL_CHARGE)), 0.0, 1.0);
                float _e92 = cl_f((b_41 + 2u));
                if ((tg_5 <= 0.0)) {
                    vec3 _e97 = cl_v3_((b_41 + 4u));
                    uint _e98 = g_25;
                    mat3x3 _e99 = cl_a(_e98);
                    uint _e100 = md_at(b_41);
                    vec3 _e102 = cl_j(_e100, 0u);
                    vec3 pv_4 = ((_e97 + (_e99 * (_e102 * _e92))) - ro_15);
                    vec3 ds_7 = (pv_4 - (rd_20 * clamp(dot(pv_4, rd_20), 0.0, scene_len_3)));
                    if ((length(ds_7) > (_e92 * (64.0 + (3.0 * (4.0 + (5.0 * x_22))))))) {
                        continue;
                    }
                }
                uint _e123 = g_25;
                ClBs _e124 = cl_bs_now(_e123);
                vec3 A_2 = (_e124.hp + (_e124.hr[1] * (25.0 * _e124.hs)));
                vec3 C_2 = (0.5 * (_e124.s[0] + _e124.s[1]));
                float pr_2 = (-0.4 + (((2.6 * x_22) * x_22) * (3.0 - (2.0 * x_22))));
                pt = ((pr_2 < 1.0) ? mix(A_2, _e124.hp, clamp(pr_2, 0.0, 1.0)) : mix(_e124.hp, C_2, clamp((pr_2 - 1.0), 0.0, 1.0)));
                r_8 = (_e92 * (4.0 + (5.0 * x_22)));
                amp = (((0.55 * x_22) * x_22) * (1.0 - step(0.0, tg_5)));
                if ((tg_5 > 0.0)) {
                    float wl = (_e92 * (2.5 + (9.0 * (1.0 - exp((-(tg_5) * 10.0))))));
                    vec3 _e190 = ray_seg(rd_20, (A_2 - ro_15), (_e124.hp - ro_15));
                    vec3 _e194 = ray_seg(rd_20, (_e124.hp - ro_15), (C_2 - ro_15));
                    float dl_4 = min(((_e190.y < scene_len_3) ? _e190.x : 1000000000.0), ((_e194.y < scene_len_3) ? _e194.x : 1000000000.0));
                    vec3 _e206 = col_2;
                    col_2 = (_e206 + ((vec3(0.75, 1.0, 0.8) * ((1.5 * exp((-(tg_5) * 9.0))) * smoothstep(0.0, 0.03, tg_5))) * exp(((-(dl_4) * dl_4) / (wl * wl)))));
                    r_8 = (_e92 * (10.0 + (14.0 * (1.0 - exp((-(tg_5) * 6.0))))));
                    amp = (0.5 * exp((-(tg_5) * 4.0)));
                    pt = _e124.hp;
                }
            }
            vec3 _e247 = pt;
            vec3 oc_7 = (ro_15 - _e247);
            float bb_6 = dot(oc_7, rd_20);
            vec3 pc_3 = (oc_7 + (rd_20 * clamp(-(bb_6), 0.0, scene_len_3)));
            vec3 _e255 = col_2;
            float _e260 = amp;
            float _e264 = r_8;
            float _e265 = r_8;
            col_2 = (_e255 + ((vec3(0.8, 1.0, 0.75) * _e260) * exp((-(dot(pc_3, pc_3)) / (_e264 * _e265)))));
        }
    }
    float th_3 = (t_25 - CL_HIT);
    if ((th_3 > -1.0)) {
        local_154 = (th_3 < 7.0);
    } else {
        local_154 = false;
    }
    bool _e283 = local_154;
    if (_e283) {
        float _e285 = cl_f(4u);
        float _e289 = _group_0_binding_4_fs.sun.y;
        float expo = (0.3 + (0.7 * clamp(((_e289 * 2.5) + 0.35), 0.0, 1.0)));
        y = (_e285 + 8.0);
        if ((th_3 <= 0.0)) {
            float b_42 = (1.0 + th_3);
            amp_1 = (((0.9 * b_42) * b_42) * b_42);
            r_9 = (25.0 + (45.0 * b_42));
        } else {
            amp_1 = (((1.5 * exp((-(th_3) * 1.1))) * (0.85 + (0.15 * sin((th_3 * 23.0))))) * smoothstep(0.0, 0.05, th_3));
            r_9 = (60.0 + (70.0 * (1.0 - exp((-(th_3) * 2.0)))));
            y = ((_e285 + 20.0) + (25.0 * (1.0 - exp(-(th_3)))));
            vec3 ofl = (ro_15 - vec3(0.0, (_e285 + 30.0), 0.0));
            vec3 pf = (ofl + (rd_20 * clamp(-(dot(ofl, rd_20)), 0.0, scene_len_3)));
            float d2_2 = dot(pf, pf);
            float rc_3 = (50.0 + (90.0 * (1.0 - exp((-(th_3) * 10.0)))));
            float rg = (220.0 + (360.0 * (1.0 - exp((-(th_3) * 12.0)))));
            vec3 _e388 = col_2;
            bool _e397 = cl_soft();
            col_2 = (_e388 + (((vec3(0.85, 1.0, 0.9) * smoothstep(0.0, 0.02, th_3)) * (_e397 ? 0.2 : 1.0)) * (((6.0 * exp((-(th_3) / 0.09))) * exp((-(d2_2) / (rc_3 * rc_3)))) + ((((0.9 * expo) * expo) * exp((-(th_3) / 0.07))) * exp((-(d2_2) / (rg * rg)))))));
        }
        float _e429 = y;
        vec3 oc_8 = (ro_15 - vec3(0.0, _e429, 0.0));
        vec3 pc_4 = (oc_8 + (rd_20 * clamp(-(dot(oc_8, rd_20)), 0.0, scene_len_3)));
        vec3 _e440 = col_2;
        float _e445 = amp_1;
        float _e450 = r_9;
        float _e451 = r_9;
        col_2 = (_e440 + (((vec3(0.3, 1.0, 0.55) * _e445) * expo) * exp((-(dot(pc_4, pc_4)) / (_e450 * _e451)))));
    }
    vec3 _e457 = col_2;
    return _e457;
}

vec3 cl_motes(vec3 ro_16, vec3 rd_21, float t_26, float scene_len_4) {
    bool local_155 = false;
    bool local_156 = false;
    vec3 col_3 = vec3(0.0);
    int i_27 = 0;
    float tt_12 = (t_26 - CL_HIT);
    if (!((tt_12 < 0.8))) {
        local_155 = (tt_12 > 13.9);
    } else {
        local_155 = true;
    }
    bool _e14 = local_155;
    if (_e14) {
        return vec3(0.0);
    }
    float _e18 = cl_f(4u);
    vec2 _e26 = cl_cyl(ro_16, rd_21, vec2(0.0), 175.0, (_e18 - 10.0), (_e18 + 100.0));
    if (!((_e26.y <= _e26.x))) {
        local_156 = (_e26.x > scene_len_4);
    } else {
        local_156 = true;
    }
    bool _e36 = local_156;
    if (_e36) {
        return vec3(0.0);
    }
    bool loop_init_41 = true;
    while(true) {
        if (!loop_init_41) {
            int _e150 = i_27;
            i_27 = (_e150 + 1);
        }
        loop_init_41 = false;
        int _e44 = i_27;
        if ((_e44 < 24)) {
        } else {
            break;
        }
        {
            int _e47 = i_27;
            float fi_10 = float(_e47);
            float per_1 = (4.0 + (2.5 * fract((fi_10 * 0.618034))));
            float ph_2 = (((tt_12 - 0.8) / per_1) + fract((fi_10 * 0.381966)));
            float a_43 = fract(ph_2);
            if (((tt_12 - 0.8) < (a_43 * per_1))) {
                continue;
            }
            float cyc = floor(ph_2);
            float _e72 = hash21_(vec2(fi_10, (cyc + 3.0)));
            float _e76 = hash21_(vec2((cyc + 11.0), fi_10));
            float r0_3 = (135.0 * sqrt(_e72));
            float an_1 = (_e76 * TAU);
            float up_7 = ((a_43 * per_1) * (5.0 + (7.0 * _e76)));
            vec2 _e88 = cl_drift(up_7, tt_12);
            vec2 w_25 = ((_e88 * 0.5) + (vec2(sin(((a_43 * 5.0) + fi_10)), cos(((a_43 * 4.0) + (fi_10 * 1.7)))) * 6.0));
            vec3 pm_1 = vec3(((cos(an_1) * r0_3) + w_25.x), ((_e18 + 3.0) + up_7), ((sin(an_1) * r0_3) + w_25.y));
            vec3 oc_9 = (ro_16 - pm_1);
            float s_33 = clamp(-(dot(oc_9, rd_21)), 0.0, scene_len_4);
            vec3 e_16 = (oc_9 + (rd_21 * s_33));
            float rad_2 = max(0.9, (s_33 * 0.0022));
            vec3 _e128 = col_3;
            col_3 = (_e128 + (vec3(0.35, 1.0, 0.55) * (((1.3 * exp((-(dot(e_16, e_16)) / (rad_2 * rad_2)))) * (0.81 / (rad_2 * rad_2))) * sin((a_43 * 3.14159)))));
        }
    }
    vec3 _e153 = col_3;
    return (_e153 * (1.0 - smoothstep(31.5, 33.9, t_26)));
}

float cl_age(uint g_26, float t_27, float y_1) {
    uint b_43 = (CL_INST + (CL_REC * g_26));
    float _e9 = cl_f((b_43 + 2u));
    float span = (56.0 * _e9);
    float _e14 = cl_f((b_43 + 5u));
    float _e21 = cl_rise(g_26, t_27);
    float x_23 = clamp(((1.0 - (((y_1 - _e14) - CL_BURY) / span)) - (1.0 - _e21)), 0.0, 1.0);
    float _e30 = cl_f((b_43 + 9u));
    return ((t_27 - _e30) - (CL_RISE * (0.5 - sin((asin((1.0 - (2.0 * x_23))) / 3.0)))));
}

vec2 cl_strm(vec3 ro_17, vec3 rd_22, vec3 e_3, vec2 e0_2, float gy_9, float a_17, float dur, float wd, float seed_21, float h0_1) {
    bool local_157 = false;
    bool local_158 = false;
    bool local_159 = false;
    bool local_160 = false;
    float late_1 = max((a_17 - dur), 0.0);
    float top_4 = (e_3.y - (((0.5 * 26.0) * late_1) * late_1));
    float bot = max(((e_3.y - h0_1) - (((0.5 * 26.0) * a_17) * a_17)), gy_9);
    float aa_2 = dot(rd_22.xz, rd_22.xz);
    if (!((a_17 <= 0.0))) {
        local_157 = (top_4 <= bot);
    } else {
        local_157 = true;
    }
    bool _e38 = local_157;
    if (!(_e38)) {
        local_158 = (aa_2 < 1e-5);
    } else {
        local_158 = true;
    }
    bool _e45 = local_158;
    if (_e45) {
        return vec2(0.0, 1000000000.0);
    }
    float s1_7 = (dot((e_3.xz - ro_17.xz), rd_22.xz) / aa_2);
    float tau1_ = (a_17 - sqrt(((2.0 * max((((e_3.y - ro_17.y) - (rd_22.y * s1_7)) - h0_1), 0.0)) / 26.0)));
    vec2 c_52 = mix(e0_2, e_3.xz, clamp((tau1_ / max(a_17, 0.001)), 0.0, 1.0));
    float s_34 = (dot((c_52 - ro_17.xz), rd_22.xz) / aa_2);
    float y_3 = (ro_17.y + (rd_22.y * s_34));
    if (!((s_34 <= 0.0))) {
        local_159 = (y_3 > top_4);
    } else {
        local_159 = true;
    }
    bool _e91 = local_159;
    if (!(_e91)) {
        local_160 = (y_3 < bot);
    } else {
        local_160 = true;
    }
    bool _e97 = local_160;
    if (_e97) {
        return vec2(0.0, 1000000000.0);
    }
    float d_27 = (e_3.y - y_3);
    float land = ((bot <= (gy_9 + 0.01)) ? exp((-((y_3 - gy_9)) / (7.0 * wd))) : 0.0);
    float w_26 = ((wd * min((0.5 + (0.016 * d_27)), 1.8)) * (1.0 + (2.2 * land)));
    float _e131 = vnoise3_(vec3((d_27 * 0.045), seed_21, (a_17 * 0.5)));
    float _e139 = vnoise3_(vec3(seed_21, (d_27 * 0.045), ((a_17 * 0.5) + 9.0)));
    vec2 sway = (vec2(_e131, _e139) - vec2(0.5));
    float dx_2 = length(((((ro_17.xz + (rd_22.xz * s_34)) - c_52) - ((sway * min((d_27 * 0.09), 7.0)) * wd)) - (vec2(0.035, 0.02) * d_27)));
    if ((dx_2 > (3.6 * w_26))) {
        return vec2(0.0, 1000000000.0);
    }
    float tau_3 = (a_17 - sqrt(((2.0 * max((d_27 - h0_1), 0.0)) / 26.0)));
    float _e184 = vnoise3_(vec3((tau_3 * 3.3), (seed_21 * 7.1), ((d_27 * 0.07) + seed_21)));
    float fed = (smoothstep(0.0, 0.35, tau_3) * (1.0 - smoothstep((0.25 * dur), dur, tau_3)));
    float thin_1 = (1.0 / (1.0 + (0.014 * sqrt(((2.0 * 26.0) * d_27)))));
    float ends = (clamp(((top_4 - y_3) * 0.4), 0.0, 1.0) * clamp((((y_3 - bot) * 0.3) + ((bot <= (gy_9 + 0.01)) ? 1.0 : 0.0)), 0.0, 1.0));
    float q_29 = ((dx_2 * dx_2) / (w_26 * w_26));
    return vec2(min(((((((exp(-(q_29)) * (0.35 + (0.65 * _e184))) + (0.4 * exp((-(q_29) * 0.16)))) * fed) * (thin_1 + (0.5 * land))) * ends) * 1.4), 0.95), s_34);
}

float cl_strm_side(vec3 ro_18, vec3 rd_23, vec3 e_4, float s_12) {
    vec2 off_3 = ((ro_18.xz + (rd_23.xz * s_12)) - e_4.xz);
    vec4 _e12 = _group_0_binding_4_fs.sun;
    vec3 sun_4 = _e12.xyz;
    vec3 L_9 = ((sun_4.y > -0.04) ? sun_4 : -(sun_4));
    return dot((off_3 / vec2(max(length(off_3), 0.3))), normalize((L_9.xz + vec2(0.0001))));
}

vec4 cl_falls(uint g_27, float t_28, inout ClInst pi_1[14], vec3 ro_19, vec3 rd_24, float tmax_12) {
    float tr_s = 1.0;
    float near_1 = 1000000000.0;
    float lsum = 0.0;
    float lw = 0.0;
    vec2 dl = vec2(0.0);
    bool local_161 = false;
    uint i_28 = 0u;
    uint k_25 = 0u;
    vec3 v_8 = vec3(0.0);
    vec3 e_5 = vec3(0.0);
    bool local_162 = false;
    bool local_163 = false;
    bool local_164 = false;
    bool local_165 = false;
    bool local_166 = false;
    bool local_167 = false;
    vec2 r1_ = vec2(0.0);
    vec2 r2_ = vec2(0.0);
    bool local_168 = false;
    bool local_169 = false;
    uint b_44 = (CL_INST + (CL_REC * g_27));
    uint _e10 = md_at(b_44);
    float _e13 = cl_f((b_44 + 2u));
    float _e16 = cl_f((b_44 + 5u));
    float gy_15 = (_e16 + CL_BURY);
    float _e21 = cl_f((b_44 + 10u));
    float _e24 = cl_f((b_44 + 23u));
    float fg_1 = float(g_27);
    float blow = ((t_28 >= _e24) ? _e24 : _e21);
    float _e34 = cl_f((b_44 + 26u));
    float _e42 = cl_f((b_44 + 26u));
    float quiet1_ = (1.0 - smoothstep(((_e21 - (3.75 * _e34)) - 0.6), ((_e21 - (3.75 * _e42)) + 0.1), t_28));
    float _e53 = cl_f((b_44 + 27u));
    float tm_1 = max((_e24 - (3.75 * _e53)), _e21);
    float quiet2_ = ((t_28 >= _e24) ? 1.0 : (1.0 - smoothstep((tm_1 - 0.2), (tm_1 + 0.4), t_28)));
    float _e71 = cl_f((b_44 + 34u));
    float tb_5 = (18.5 + (0.9 * (1.0 - _e71)));
    float quiet3_ = (1.0 - smoothstep((tb_5 - 0.3), (tb_5 + 0.4), t_28));
    float wd_2 = (0.8 * _e13);
    if ((t_28 >= _e21)) {
        bool _e97 = cl_gone(g_27, 13u, t_28);
        local_161 = !(_e97);
    } else {
        local_161 = false;
    }
    bool _e100 = local_161;
    if (_e100) {
        ClInst hm = pi_1[13];
        vec3 _e116 = cl_v3_((b_44 + 44u));
        dl = ((hm.p + (hm.r * (vec3(9.25, 34.9, 4.0) * hm.s))).xz - _e116.xz);
    }
    bool loop_init_42 = true;
    while(true) {
        if (!loop_init_42) {
            uint _e488 = i_28;
            i_28 = (_e488 + 1u);
        }
        loop_init_42 = false;
        uint _e121 = i_28;
        if ((_e121 < 23u)) {
        } else {
            break;
        }
        {
            k_25 = 13u;
            uint _e126 = i_28;
            v_8 = vec3(9.25, (7.0 + (5.0 * float(_e126))), 4.0);
            uint _e136 = i_28;
            uint j_2 = (_e136 - 15u);
            uint _e139 = i_28;
            if ((_e139 >= 15u)) {
                v_8 = vec3((((j_2 & 1u) == 1u) ? 17.3 : 1.2), (((j_2 & 2u) == 2u) ? 37.5 : 32.3), (((j_2 & 4u) == 4u) ? 7.0 : 1.0));
            }
            uint _e164 = i_28;
            switch(_e164) {
                case 4u: {
                    v_8 = vec3(3.2, 32.0, 4.0);
                    break;
                }
                case 5u: {
                    v_8 = vec3(15.3, 32.0, 4.0);
                    break;
                }
                case 6u: {
                    v_8 = vec3(9.25, 32.0, 4.0);
                    break;
                }
                case 7u: {
                    k_25 = 3u;
                    vec3 _e179 = cl_j(_e10, 3u);
                    vec3 _e181 = cl_j(_e10, 4u);
                    v_8 = (0.5 * (_e179 + _e181));
                    break;
                }
                case 8u: {
                    k_25 = 4u;
                    vec3 _e187 = cl_j(_e10, 4u);
                    v_8 = _e187;
                    break;
                }
                case 9u: {
                    k_25 = 4u;
                    vec3 _e190 = cl_j(_e10, 4u);
                    vec3 _e192 = cl_j(_e10, 5u);
                    v_8 = (0.5 * (_e190 + _e192));
                    break;
                }
                case 10u: {
                    k_25 = 4u;
                    vec3 _e198 = cl_j(_e10, 5u);
                    v_8 = _e198;
                    break;
                }
                case 11u: {
                    k_25 = 5u;
                    vec3 _e201 = cl_j(_e10, 6u);
                    vec3 _e203 = cl_j(_e10, 7u);
                    v_8 = (0.5 * (_e201 + _e203));
                    break;
                }
                case 12u: {
                    k_25 = 6u;
                    vec3 _e209 = cl_j(_e10, 7u);
                    v_8 = _e209;
                    break;
                }
                case 13u: {
                    k_25 = 6u;
                    vec3 _e212 = cl_j(_e10, 7u);
                    vec3 _e214 = cl_j(_e10, 8u);
                    v_8 = (0.5 * (_e212 + _e214));
                    break;
                }
                case 14u: {
                    k_25 = 2u;
                    break;
                }
                default: {
                    break;
                }
            }
            uint _e219 = k_25;
            bool _e220 = cl_gone(g_27, _e219, t_28);
            if (_e220) {
                continue;
            }
            uint _e221 = k_25;
            ClInst ins_4 = pi_1[_e221];
            vec3 _e226 = v_8;
            e_5 = (ins_4.p + (ins_4.r * (_e226 * ins_4.s)));
            uint _e232 = i_28;
            if ((_e232 == 14u)) {
                e_5 = ins_4.c;
            }
            float _e241 = e_5.y;
            float up_8 = smoothstep((gy_15 + 1.0), (gy_15 + 7.0), _e241);
            if ((up_8 <= 0.0)) {
                continue;
            }
            uint _e245 = k_25;
            if (!((_e245 == 3u))) {
                uint _e251 = k_25;
                local_162 = (_e251 == 5u);
            } else {
                local_162 = true;
            }
            bool _e255 = local_162;
            uint _e259 = k_25;
            if (!((_e259 == 4u))) {
                uint _e265 = k_25;
                local_163 = (_e265 == 6u);
            } else {
                local_163 = true;
            }
            bool _e269 = local_163;
            uint _e272 = k_25;
            float wk = ((_e272 == 13u) ? 1.0 : (_e269 ? 0.85 : (_e255 ? 0.5 : 0.25)));
            vec3 _e277 = e_5;
            vec2 _e279 = dl;
            vec2 e0_5 = (_e277.xz - (_e279 * wk));
            vec3 _e282 = e_5;
            float sx_1 = (dot((_e282.xz - ro_19.xz), rd_24.xz) / max(dot(rd_24.xz, rd_24.xz), 1e-5));
            if (!((sx_1 <= 0.0))) {
                float _e304 = e_5.y;
                local_164 = ((ro_19.y + (rd_24.y * sx_1)) > _e304);
            } else {
                local_164 = true;
            }
            bool _e307 = local_164;
            if (!(_e307)) {
                vec3 _e315 = e_5;
                vec2 _e323 = dl;
                local_165 = (length(((ro_19.xz + (rd_24.xz * sx_1)) - _e315.xz)) > (((14.0 * wd_2) + 8.0) + (length(_e323) * wk)));
            } else {
                local_165 = true;
            }
            bool _e329 = local_165;
            if (_e329) {
                continue;
            }
            uint _e332 = i_28;
            float sd_4 = ((fg_1 * 5.0) + float(_e332));
            float _e338 = hash31_(vec3(sd_4, 1.37, 0.5));
            uint _e339 = i_28;
            if ((_e339 >= 4u)) {
                uint _e344 = i_28;
                local_166 = (_e344 <= 6u);
            } else {
                local_166 = false;
            }
            bool _e348 = local_166;
            if (!(_e348)) {
                uint _e352 = i_28;
                local_167 = (_e352 >= 15u);
            } else {
                local_167 = true;
            }
            bool head_1 = local_167;
            uint _e360 = i_28;
            float h0_2 = (_e13 * ((_e360 >= 15u) ? 0.8 : (head_1 ? 3.2 : 1.0)));
            uint _e366 = i_28;
            float wdi = (wd_2 * ((_e366 >= 15u) ? 0.75 : 1.0));
            r1_ = vec2(0.0, 1000000000.0);
            if ((quiet1_ > 0.0)) {
                vec3 _e379 = e_5;
                vec3 _e380 = e_5;
                float _e383 = e_5.y;
                float _e384 = cl_age(g_27, t_28, _e383);
                vec2 _e392 = cl_strm(ro_19, rd_24, _e379, _e380.xz, gy_15, (_e384 - (0.25 * _e338)), (4.5 + (4.5 * _e338)), wdi, sd_4, h0_2);
                r1_ = _e392;
            }
            float a2_2 = (t_28 - blow);
            float dur2_ = (0.9 + (0.7 * _e338));
            uint _e398 = k_25;
            float k2_1 = (0.85 * ((t_28 >= _e24) ? ((_e398 == 13u) ? 1.0 : quiet3_) : quiet2_));
            r2_ = vec2(0.0, 1000000000.0);
            if ((k2_1 > 0.0)) {
                vec3 _e413 = e_5;
                vec2 _e416 = cl_strm(ro_19, rd_24, _e413, e0_5, gy_15, a2_2, dur2_, wdi, (sd_4 + 31.0), h0_2);
                r2_ = _e416;
            }
            float _e418 = r1_.x;
            uint _e425 = i_28;
            float x1_1 = ((((_e418 * quiet1_) * up_8) * (head_1 ? 1.25 : 1.0)) * ((_e425 >= 15u) ? 0.8 : 1.0));
            float _e433 = r2_.x;
            float x2_ = ((_e433 * up_8) * k2_1);
            if ((x1_1 > 0.0)) {
                float _e441 = r1_.y;
                local_168 = (_e441 < tmax_12);
            } else {
                local_168 = false;
            }
            bool _e444 = local_168;
            if (_e444) {
                float _e445 = tr_s;
                tr_s = (_e445 * (1.0 - x1_1));
                float _e449 = near_1;
                float _e451 = r1_.y;
                near_1 = min(_e449, _e451);
                float _e453 = lsum;
                vec3 _e454 = e_5;
                float _e456 = r1_.y;
                float _e457 = cl_strm_side(ro_19, rd_24, _e454, _e456);
                lsum = (_e453 + (x1_1 * _e457));
                float _e460 = lw;
                lw = (_e460 + x1_1);
            }
            if ((x2_ > 0.0)) {
                float _e467 = r2_.y;
                local_169 = (_e467 < tmax_12);
            } else {
                local_169 = false;
            }
            bool _e470 = local_169;
            if (_e470) {
                float _e471 = tr_s;
                tr_s = (_e471 * (1.0 - x2_));
                float _e475 = near_1;
                float _e477 = r2_.y;
                near_1 = min(_e475, _e477);
                float _e479 = lsum;
                vec3 _e480 = e_5;
                float _e482 = r2_.y;
                float _e483 = cl_strm_side(ro_19, rd_24, _e480, _e482);
                lsum = (_e479 + (x2_ * _e483));
                float _e486 = lw;
                lw = (_e486 + x2_);
            }
        }
    }
    float _e491 = tr_s;
    float _e494 = near_1;
    float _e495 = lsum;
    float _e496 = lw;
    return vec4((1.0 - _e491), _e494, 0.0, (_e495 / max(_e496, 0.0001)));
}

float cl_mcface(vec3 n_10) {
    vec3 q_30 = (n_10 * n_10);
    float s_35 = (((q_30.x * 0.6) + (q_30.z * 0.8)) + (q_30.y * ((n_10.y > 0.0) ? 1.0 : 0.5)));
    return pow(s_35, 2.2);
}

ClOut cl_render(vec2 uv_5, float t_29, uint flags_3) {
    ClOut out_ = ClOut(vec4(0.0), vec4(0.0));
    bool local_170 = false;
    float best_1 = 0.0;
    uint hit_k = 99u;
    uint hit_tri = 0u;
    vec2 hit_uv = vec2(0.0);
    ClInst hit_ins = ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0);
    ClInst pieces_1[14] = ClInst[14](ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0), ClInst(mat3x3(0.0), vec3(0.0), 0.0, 0u, 0u, 0u, vec3(0.0), 0.0));
    vec3 mn = vec3(0.0);
    vec4 falls[5] = vec4[5](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));
    uint g_28 = 0u;
    uint mc = 0u;
    vec4 mh_1 = vec4(0.0);
    bool local_171 = false;
    vec3 glow = vec3(0.0);
    ClDb db_1 = ClDb(vec3(0.0), 0.0, 0.0, vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    vec3 cl_grd = vec3(0.0);
    uint cl_ph = 0u;
    vec3 cl_sh_o = vec3(0.0);
    float cl_sh_v = -1.0;
    bool cl_sh_go = false;
    bool local_172 = false;
    float stm = 0.0;
    bool shit = false;
    uint g_29 = 0u;
    uint k_26 = 0u;
    bool local_173 = false;
    bool local_174 = false;
    bool local_175 = false;
    bool local_176 = false;
    bool local_177 = false;
    bool local_178 = false;
    bool local_179 = false;
    uint gn = 0u;
    float dn = 0.0;
    uint g_30 = 0u;
    uint fam_1 = 0u;
    vec3 alb = vec3(0.0);
    bool local_180 = false;
    bool local_181 = false;
    bool local_182 = false;
    float lit_3 = 0.0;
    bool local_183 = false;
    bool local_184 = false;
    vec3 alb_1 = vec3(0.0);
    vec3 nl_2 = vec3(0.0);
    vec3 ngl = vec3(0.0);
    vec3 albs = vec3(0.0);
    float gmask = 0.0;
    float ao = 0.0;
    float rough_1 = 0.0;
    vec3 n_11 = vec3(0.0);
    vec3 alb_2 = vec3(0.0);
    float lit_4 = 0.0;
    bool local_185 = false;
    bool local_186 = false;
    float soil = 0.0;
    bool local_187 = false;
    bool local_188 = false;
    bool local_189 = false;
    vec3 col_4 = vec3(0.0);
    float bh = 0.0;
    bool local_190 = false;
    bool local_191 = false;
    bool local_192 = false;
    bool local_193 = false;
    bool local_194 = false;
    bool local_195 = false;
    bool local_196 = false;
    bool local_197 = false;
    float fs = 1.0;
    float fp_2 = 1.0;
    float fl = 0.0;
    uint g_31 = 0u;
    vec3 c3_ = vec3(0.0);
    vec4 ball = vec4(0.0);
    float bsd = CL_BIG;
    out_.c = vec4(0.0);
    out_.e = vec4(1000000000.0, 0.0, 1000000000.0, 0.0);
    uint _e13 = md_len();
    if (!((_e13 < 512u))) {
        uint _e20 = md_at(0u);
        local_170 = (_e20 != 3222295824u);
    } else {
        local_170 = true;
    }
    bool _e24 = local_170;
    if (_e24) {
        ClOut _e25 = out_;
        return _e25;
    }
    float _e26 = depth_at(uv_5);
    bool _e27 = is_sky(_e26);
    float _e32 = _group_0_binding_4_fs.mod_params[1].x;
    float _e37 = _group_0_binding_4_fs.mod_params[1].y;
    vec3 anchor = vec3(_e32, 0.0, _e37);
    vec4 _e42 = _group_0_binding_4_fs.camera_position;
    vec3 ro_21 = (_e42.xyz - anchor);
    vec3 _e46 = world_offset(uv_5, RAY_DEPTH);
    vec3 rd_25 = normalize(_e46);
    vec3 _e48 = world_offset(uv_5, _e26);
    float scene_len_5 = (!(_e27) ? length(_e48) : 1000000000.0);
    out_.e.z = scene_len_5;
    float _e56 = cl_f(4u);
    best_1 = scene_len_5;
    bool loop_init_43 = true;
    while(true) {
        if (!loop_init_43) {
            uint _e134 = g_28;
            g_28 = (_e134 + 1u);
        }
        loop_init_43 = false;
        uint _e73 = g_28;
        if ((_e73 < CL_NG)) {
        } else {
            break;
        }
        {
            uint _e76 = g_28;
            ClM _e77 = cl_mound(_e76, t_29);
            float r1_1 = ((19.5 * _e77.sc) + 2.0);
            mc = 0u;
            bool loop_init_44 = true;
            while(true) {
                if (!loop_init_44) {
                    uint _e131 = mc;
                    mc = (_e131 + 1u);
                }
                loop_init_44 = false;
                uint _e85 = mc;
                uint _e87 = cl_dyn(2u);
                if ((_e85 < _e87)) {
                } else {
                    break;
                }
                {
                    uint _e91 = mc;
                    vec2 mo = ((_e91 == 1u) ? _e77.o2_ : _e77.o);
                    uint _e96 = mc;
                    float mr = ((_e96 == 1u) ? _e77.r2_ : r1_1);
                    mh_1 = vec4(0.0, 1.0, 0.0, 1e30);
                    if (!((_e77.real < 0.5))) {
                        local_171 = ((length(mo) - mr) < 160.40001);
                    } else {
                        local_171 = true;
                    }
                    bool _e117 = local_171;
                    if (_e117) {
                        float _e118 = best_1;
                        vec4 _e121 = cl_mtrace(_e77, mo, mr, ro_21, rd_25, (_e118 - 0.3));
                        mh_1 = _e121;
                    }
                    float _e123 = mh_1.w;
                    float _e124 = best_1;
                    if ((_e123 < _e124)) {
                        float _e127 = mh_1.w;
                        best_1 = _e127;
                        hit_k = 98u;
                        vec4 _e129 = mh_1;
                        mn = _e129.xyz;
                    }
                }
            }
        }
    }
    vec4 _e139 = _group_0_binding_4_fs.sun;
    vec3 sun_5 = _e139.xyz;
    vec3 L_10 = normalize((((sun_5.y > -0.04) ? sun_5 : -(sun_5)) + vec3(0.0, 0.03, 0.0)));
    float day_4 = clamp(((sun_5.y * 2.5) + 0.35), 0.0, 1.0);
    vec4 _e167 = _group_0_binding_4_fs.sky_color;
    vec3 _e169 = srgb_to_linear(_e167.xyz);
    vec3 skyc = mix(vec3(0.02, 0.025, 0.035), ((_e169 * 0.7) + vec3(0.03)), day_4);
    vec3 sunc = (vec3(1.3, 1.22, 1.08) * smoothstep(-0.12, 0.06, sun_5.y));
    vec3 nightc = (vec3(0.075, 0.09, 0.13) * (1.0 - smoothstep(-0.2, 0.1, sun_5.y)));
    float dl_5 = smoothstep(-0.2, 0.25, sun_5.y);
    while(true) {
        uint _e213 = cl_ph;
        if (!((_e213 == 0u))) {
            bool _e219 = cl_sh_go;
            local_172 = _e219;
        } else {
            local_172 = true;
        }
        bool _e221 = local_172;
        if (_e221) {
            uint _e222 = cl_ph;
            bool sp_3 = (_e222 != 0u);
            vec3 _e225 = cl_sh_o;
            vec3 sro = (sp_3 ? _e225 : ro_21);
            vec3 srd = (sp_3 ? L_10 : rd_25);
            float _e228 = best_1;
            stm = (sp_3 ? 1760.0 : _e228);
            shit = false;
            g_29 = 0u;
            bool loop_init_45 = true;
            while(true) {
                if (!loop_init_45) {
                    uint _e313 = g_29;
                    g_29 = (_e313 + 1u);
                }
                loop_init_45 = false;
                uint _e236 = g_29;
                if ((_e236 < CL_NG)) {
                } else {
                    break;
                }
                {
                    uint _e239 = g_29;
                    float _e240 = stm;
                    bool _e241 = cl_coarse(_e239, t_29, sro, srd, _e240);
                    if (!(_e241)) {
                        continue;
                    }
                    uint _e243 = g_29;
                    cl_rig(_e243, t_29, pieces_1);
                    k_26 = 0u;
                    bool loop_init_46 = true;
                    while(true) {
                        if (!loop_init_46) {
                            uint _e297 = k_26;
                            k_26 = (_e297 + 1u);
                        }
                        loop_init_46 = false;
                        uint _e246 = k_26;
                        if ((_e246 < CL_NP)) {
                        } else {
                            break;
                        }
                        {
                            uint _e249 = g_29;
                            uint _e250 = k_26;
                            bool _e251 = cl_gone(_e249, _e250, t_29);
                            if (_e251) {
                                continue;
                            }
                            uint _e252 = k_26;
                            ClInst ins_5 = pieces_1[_e252];
                            vec3 oc_10 = (sro - ins_5.c);
                            float b_45 = dot(oc_10, srd);
                            float disc_8 = ((b_45 * b_45) - (dot(oc_10, oc_10) - (ins_5.rad * ins_5.rad)));
                            if ((disc_8 < 0.0)) {
                                continue;
                            }
                            float sq_5 = sqrt(disc_8);
                            if (!(((-(b_45) + sq_5) < 0.0))) {
                                if (!(sp_3)) {
                                    float _e280 = stm;
                                    local_174 = ((-(b_45) - sq_5) > _e280);
                                } else {
                                    local_174 = false;
                                }
                                bool _e283 = local_174;
                                local_173 = _e283;
                            } else {
                                local_173 = true;
                            }
                            bool _e285 = local_173;
                            if (_e285) {
                                continue;
                            }
                            float _e286 = stm;
                            ClHit _e287 = cl_trace(ins_5, sro, srd, _e286, sp_3, t_29, flags_3);
                            if ((_e287.tri != 0u)) {
                                if (sp_3) {
                                    shit = true;
                                    break;
                                }
                                best_1 = _e287.t;
                                float _e293 = best_1;
                                stm = _e293;
                                uint _e294 = k_26;
                                hit_k = _e294;
                                hit_tri = _e287.tri;
                                hit_uv = _e287.uv;
                                hit_ins = ins_5;
                            }
                        }
                    }
                    bool _e300 = shit;
                    if (_e300) {
                        break;
                    }
                    if (!(sp_3)) {
                        local_175 = (t_29 < 24.0);
                    } else {
                        local_175 = false;
                    }
                    bool _e307 = local_175;
                    if (_e307) {
                        uint _e308 = g_29;
                        uint _e310 = g_29;
                        float _e311 = best_1;
                        vec4 _e312 = cl_falls(_e310, t_29, pieces_1, ro_21, rd_25, _e311);
                        falls[_e308] = _e312;
                    }
                }
            }
            if (sp_3) {
                bool _e316 = shit;
                cl_sh_v = (_e316 ? 1.0 : 0.0);
                cl_sh_go = false;
            } else {
                cl_ph = 1u;
                float _e322 = best_1;
                ClDb _e323 = cl_debris(ro_21, rd_25, t_29, _e322);
                db_1 = _e323;
                float _e325 = db_1.t;
                float _e326 = best_1;
                if ((_e325 < _e326)) {
                    float _e329 = db_1.t;
                    best_1 = _e329;
                    hit_k = 97u;
                }
                float _e331 = best_1;
                vec3 cl_gwp = (ro_21 + (rd_25 * _e331));
                uint _e334 = hit_k;
                if (!((_e334 == 98u))) {
                    uint _e340 = hit_k;
                    if ((_e340 >= 99u)) {
                        local_177 = !(_e27);
                    } else {
                        local_177 = false;
                    }
                    bool _e347 = local_177;
                    if (_e347) {
                        local_178 = (t_29 < 34.0);
                    } else {
                        local_178 = false;
                    }
                    bool _e353 = local_178;
                    if (_e353) {
                        local_179 = (length(cl_gwp.xz) < 1144.0);
                    } else {
                        local_179 = false;
                    }
                    bool _e361 = local_179;
                    local_176 = _e361;
                } else {
                    local_176 = true;
                }
                bool _e363 = local_176;
                if (_e363) {
                    vec3 _e364 = cl_ground(cl_gwp, t_29);
                    cl_grd = _e364;
                }
            }
        }
        uint _e365 = hit_k;
        if ((_e365 == 98u)) {
            float _e368 = best_1;
            vec3 wp_4 = (ro_21 + (rd_25 * _e368));
            vec3 _e371 = mn;
            vec3 bp_2 = floor((wp_4 - (_e371 * 0.5)));
            gn = 0u;
            dn = CL_BIG;
            g_30 = 0u;
            bool loop_init_47 = true;
            while(true) {
                if (!loop_init_47) {
                    uint _e400 = g_30;
                    g_30 = (_e400 + 1u);
                }
                loop_init_47 = false;
                uint _e382 = g_30;
                if ((_e382 < CL_NG)) {
                } else {
                    break;
                }
                {
                    uint _e388 = g_30;
                    vec3 _e393 = cl_v3_(((CL_INST + (CL_REC * _e388)) + 4u));
                    float dg = length((wp_4.xz - _e393.xz));
                    float _e397 = dn;
                    if ((dg < _e397)) {
                        dn = dg;
                        uint _e399 = g_30;
                        gn = _e399;
                    }
                }
            }
            uint _e403 = gn;
            ClM _e404 = cl_mound(_e403, t_29);
            vec2 hw_2 = (wp_4.xz - _e404.o);
            uint _e409 = gn;
            ClFr _e414 = cl_frac((11u + _e409), (hw_2 / vec2(4.4)));
            vec3 _e425 = cl_mshape(_e404, hw_2);
            float near_2 = max((0.22 + (0.73 * (1.0 - smoothstep(4.0, 12.0, _e414.dj)))), (0.6 * (1.0 - smoothstep(0.0, 3.5, _e425.y))));
            float p4_ = fract(((_e414.p * 31.7) + (_e414.p2_ * 17.3)));
            fam_1 = (3u + min(uint((fract((p4_ * 7.1)) * 5.0)), 4u));
            if ((_e414.x < 1.8)) {
                fam_1 = 0u;
            } else {
                if ((_e414.ring < 0.9)) {
                    fam_1 = ((near_2 > 0.5) ? 0u : 2u);
                } else {
                    if ((p4_ < near_2)) {
                        fam_1 = min(uint((_e414.p2_ * 3.0)), 2u);
                    }
                }
            }
            float _e479 = cl_vs((_e404.seed ^ 65u), (bp_2.xz * 0.3));
            float _e485 = hash31_((bp_2 + vec3(3.0)));
            float mi = ((0.8 * _e479) + (0.2 * _e485));
            uint _e489 = fam_1;
            vec3 _e499 = cl_heapcol(_e489, ((mi < 0.5) ? 0u : ((mi < 0.75) ? 1u : 2u)));
            alb = (_e499 * 0.85);
            uint _e505 = gn;
            uint _e508 = md_at((CL_HV_COL + (2u * _e505)));
            uint _e511 = gn;
            uint _e516 = md_at(((CL_HV_COL + (2u * _e511)) + 1u));
            uvec2 lw_1 = uvec2(_e508, _e516);
            if (((lw_1.x >> 24u) == 255u)) {
                vec3 su = (vec3(float((lw_1.x & 255u)), float(((lw_1.x >> 8u) & 255u)), float(((lw_1.x >> 16u) & 255u))) / vec3(255.0));
                vec3 un = (vec3(float((lw_1.y & 255u)), float(((lw_1.y >> 8u) & 255u)), float(((lw_1.y >> 16u) & 255u))) / vec3(255.0));
                vec3 _e565 = mn;
                float _e574 = cl_mh(_e404, ivec2(floor(((wp_4.xz - (_e565.xz * 0.01)) * 0.5))));
                float ctop = (_e404.gy + _e574);
                float _e577 = mn.y;
                if (!((_e577 > 0.5))) {
                    local_180 = (wp_4.y > (ctop - 1.0));
                } else {
                    local_180 = true;
                }
                bool is_top = local_180;
                vec3 _e589 = alb;
                uint _e597 = fam_1;
                if (is_top) {
                    float _e609 = mn.y;
                    local_181 = (_e609 > -0.5);
                } else {
                    local_181 = false;
                }
                bool _e613 = local_181;
                if (_e613) {
                    uint _e616 = fam_1;
                    local_182 = (_e616 >= 3u);
                } else {
                    local_182 = false;
                }
                bool _e620 = local_182;
                alb = (_e620 ? (su * 0.9) : mix(_e589, ((un * 0.85) * (0.8 + (0.4 * mi))), ((_e597 < 3u) ? 0.3 : 0.6)));
            }
            vec3 _e622 = mn;
            float _e629 = hash31_(floor(((wp_4 - (_e622 * 0.01)) * 4.0)));
            vec3 _e630 = alb;
            float _e631 = best_1;
            vec3 _e644 = srgb_to_linear((_e630 * (0.86 + (0.24 * mix(0.5, _e629, (1.0 - smoothstep(150.0, 500.0, _e631)))))));
            alb = _e644;
            vec3 _e645 = mn;
            lit_3 = max(dot(_e645, L_10), 0.0);
            float _e650 = lit_3;
            if ((_e650 > 0.0)) {
                local_183 = (sun_5.y > -0.12);
            } else {
                local_183 = false;
            }
            bool _e659 = local_183;
            if (_e659) {
                local_184 = ((flags_3 & 2u) != 0u);
            } else {
                local_184 = false;
            }
            bool _e667 = local_184;
            if (_e667) {
                float _e668 = cl_sh_v;
                if ((_e668 < 0.0)) {
                    vec3 _e671 = mn;
                    cl_sh_o = (wp_4 + (_e671 * 0.3));
                    cl_sh_go = true;
                    continue;
                }
                float _e676 = lit_3;
                float _e677 = cl_sh_v;
                lit_3 = (_e676 * (1.0 - _e677));
            }
            float _e682 = mn.y;
            float _e688 = mn.z;
            vec3 amb_1 = ((skyc * mix(0.5, 1.0, _e682)) * (0.55 + (0.45 * abs(_e688))));
            vec3 _e695 = alb;
            vec3 _e696 = mn;
            float _e697 = cl_mcface(_e696);
            float _e699 = lit_3;
            float _e706 = mn.y;
            float _e713 = mn.z;
            vec3 _e723 = cl_grd;
            vec3 _e737 = alb;
            vec3 _e743 = mn;
            float _e745 = cl_blast_lit(wp_4, _e743, t_29, _e56, 0.2);
            vec3 col_7 = (((_e695 * (vec3(((_e697 * dl_5) * (0.85 + (0.2 * _e699)))) + ((nightc * (0.55 + (0.45 * _e706))) * (0.8 + (0.2 * abs(_e713)))))) + ((_e723 * 0.35) * exp((-(max((wp_4.y - _e404.gy), 0.0)) / 3.0)))) + ((_e737 * vec3(0.55, 1.0, 0.7)) * _e745));
            vec4 _e751 = _group_0_binding_4_fs.fog_color;
            vec3 _e753 = srgb_to_linear(_e751.xyz);
            float _e754 = best_1;
            out_.c = vec4(mix(col_7, _e753, (1.0 - exp((-(_e754) * 0.0003)))), 1.0);
            float _e766 = best_1;
            out_.e.x = _e766;
        } else {
            uint _e767 = hit_k;
            if ((_e767 == 97u)) {
                vec3 lp_5 = db_1.lp;
                float _e772 = best_1;
                float _e776 = _group_0_binding_4_fs.view_params.w;
                float _e781 = _group_0_binding_4_fs.resolution.y;
                float px_2 = ((_e772 * _e776) / _e781);
                vec3 fb = fract(lp_5);
                vec3 _e789 = db_1.n;
                vec3 fq = (min(fb, (vec3(1.0) - fb)) + (abs(_e789) * 9.0));
                float _e795 = db_1.v;
                vec3 fc_1 = fract((lp_5 / vec3(_e795)));
                vec3 _e804 = db_1.n;
                vec3 fe = (min(fc_1, (vec3(1.0) - fc_1)) + (abs(_e804) * 9.0));
                float _e810 = db_1.v;
                float ke_1 = (1.0 - smoothstep(0.04, 0.14, (px_2 / _e810)));
                float kq = (1.0 - smoothstep(0.04, 0.14, px_2));
                float kg = (1.0 - smoothstep(0.3, 1.0, px_2));
                float edge_2 = (mix(1.0, mix(0.78, 1.0, smoothstep(0.0, 0.08, min(fe.x, min(fe.y, fe.z)))), ke_1) * mix(1.0, mix(0.92, 1.0, smoothstep(0.0, 0.06, min(fq.x, min(fq.y, fq.z)))), kq));
                vec3 _e855 = db_1.n;
                vec3 gq = floor((lp_5 - (_e855 * 0.5)));
                vec3 _e861 = db_1.col;
                vec3 _e862 = srgb_to_linear(_e861);
                float _e866 = hash31_((gq + vec3(3.0)));
                alb_1 = ((_e862 * (0.72 + (0.4 * mix(0.5, _e866, kg)))) * edge_2);
                vec3 _e876 = alb_1;
                vec3 _e877 = alb_1;
                float _e884 = db_1.fr;
                alb_1 = mix(_e876, ((_e877 * 1.2) + vec3(0.008)), (_e884 * 0.5));
                vec3 _e888 = alb_1;
                vec3 _e890 = db_1.n;
                float _e891 = cl_mcface(_e890);
                vec3 _e894 = db_1.n;
                vec3 col0_ = (_e888 * (vec3(((_e891 * dl_5) * (0.85 + (0.2 * max(dot(_e894, L_10), 0.0))))) + (nightc * 0.5)));
                float _e911 = db_1.v;
                float _e916 = gnoise3_(((lp_5 * 0.3) + vec3((_e911 * 7.0))));
                float vq = abs((_e916 - 0.5));
                float vw = (0.06 + ((0.5 * px_2) * 0.3));
                float vein = ((1.0 - smoothstep(0.0, vw, vq)) * (0.06 / vw));
                float _e934 = db_1.fr;
                float _e936 = db_1.heat;
                float hot_4 = (_e934 * ((_e936 * (0.14 + (0.85 * vein))) + ((0.04 * vein) * (1.0 - smoothstep(0.0, 6.0, (t_29 - CL_BURST))))));
                float _e969 = db_1.heat;
                float _e971 = db_1.heat;
                float _e974 = db_1.heat;
                vec3 col_8 = ((col0_ * (1.0 - (0.35 * clamp(hot_4, 0.0, 1.0)))) + ((mix(vec3(0.03, 0.6, 0.2), vec3(0.45, 1.0, 0.65), ((_e969 * _e971) * _e974)) * hot_4) * 1.4));
                vec4 _e984 = _group_0_binding_4_fs.fog_color;
                vec3 _e986 = srgb_to_linear(_e984.xyz);
                float _e987 = best_1;
                float _e996 = db_1.a;
                float _e999 = db_1.a;
                out_.c = vec4((mix(col_8, _e986, (1.0 - exp((-(_e987) * 0.0003)))) * _e996), _e999);
                float _e1003 = best_1;
                out_.e.x = _e1003;
            } else {
                uint _e1004 = hit_k;
                if ((_e1004 < 99u)) {
                    ClInst ins_6 = hit_ins;
                    uint hb_7 = (CL_MESH + (16u * ins_6.mesh));
                    float _e1013 = best_1;
                    vec3 wp_5 = (ro_21 + (rd_25 * _e1013));
                    vec3 pl_1 = (((wp_5 - ins_6.p) * ins_6.r) / vec3(ins_6.s));
                    vec3 pb_2 = (pl_1 * ins_6.s);
                    vec3 rdl_3 = (rd_25 * ins_6.r);
                    nl_2 = vec3(0.0, 1.0, 0.0);
                    vec3 _e1032 = nl_2;
                    ngl = _e1032;
                    albs = vec3(0.4);
                    gmask = 0.0;
                    ao = 1.0;
                    rough_1 = 0.5;
                    uint _e1043 = hit_tri;
                    if ((_e1043 == 1u)) {
                        vec3 _e1048 = cl_v3_((hb_7 + 10u));
                        nl_2 = normalize((pl_1 - _e1048));
                        vec3 _e1051 = nl_2;
                        ngl = _e1051;
                        vec3 cq_1 = ((pl_1 * 0.55) + vec3((float(ins_6.mesh) * 7.3)));
                        float _e1060 = gnoise3_(cq_1);
                        float _e1069 = gnoise3_(((cq_1 * 2.3) + vec3(19.0)));
                        float ck = min(abs((_e1060 - 0.5)), (abs((_e1069 - 0.5)) * 1.6));
                        albs = vec3(0.33, 0.34, 0.33);
                        gmask = mix(0.72, 0.0, smoothstep(0.0, 0.035, ck));
                        ao = 0.75;
                        rough_1 = 1.3;
                    } else {
                        uint _e1088 = hit_tri;
                        vec2 _e1089 = hit_uv;
                        ClSurf _e1090 = cl_surf(hb_7, _e1088, _e1089);
                        nl_2 = _e1090.n;
                        ngl = _e1090.ng;
                        albs = _e1090.col;
                        gmask = _e1090.glow;
                        ao = _e1090.ao;
                    }
                    vec3 _e1096 = ngl;
                    if ((dot(_e1096, rdl_3) > 0.0)) {
                        vec3 _e1100 = ngl;
                        ngl = -(_e1100);
                    }
                    vec3 _e1102 = nl_2;
                    vec3 _e1103 = ngl;
                    if ((dot(_e1102, _e1103) < 0.0)) {
                        vec3 _e1107 = nl_2;
                        nl_2 = -(_e1107);
                    }
                    vec3 q1_2 = (pb_2 * 0.2);
                    float _e1116 = gnoise3_((q1_2 + vec3(11.3, 0.0, 0.0)));
                    float _e1122 = gnoise3_((q1_2 + vec3(0.0, 23.7, 0.0)));
                    float _e1128 = gnoise3_((q1_2 + vec3(0.0, 0.0, 37.1)));
                    vec3 bump = (vec3(_e1116, _e1122, _e1128) - vec3(0.5));
                    vec3 q2_3 = (pb_2 * 0.62);
                    float _e1140 = vnoise3_((q2_3 + vec3(5.3, 0.0, 0.0)));
                    float _e1146 = vnoise3_((q2_3 + vec3(0.0, 9.7, 0.0)));
                    float _e1152 = vnoise3_((q2_3 + vec3(0.0, 0.0, 3.1)));
                    vec3 fine_2 = (vec3(_e1140, _e1146, _e1152) - vec3(0.5));
                    float _e1157 = best_1;
                    float far_fade = (1.0 - smoothstep(500.0, 1400.0, _e1157));
                    vec3 _e1163 = nl_2;
                    float _e1170 = rough_1;
                    nl_2 = normalize((_e1163 + (((bump * 1.1) + ((fine_2 * 0.5) * far_fade)) * _e1170)));
                    float _e1182 = fbm3_(((pb_2 * 0.04) + vec3((float(ins_6.g) * 13.0))));
                    float _e1184 = hash31_(floor(pb_2));
                    float grain_1 = mix(0.5, _e1184, (0.6 * far_fade));
                    vec3 _e1190 = nl_2;
                    n_11 = normalize((ins_6.r * _e1190));
                    bool hammer = (ins_6.kind == 1u);
                    vec3 _e1198 = ngl;
                    vec3 ngw = normalize((ins_6.r * _e1198));
                    vec3 _e1201 = albs;
                    vec3 _e1202 = srgb_to_linear(_e1201);
                    alb_2 = ((_e1202 * (0.66 + (0.62 * _e1182))) * (0.9 + (0.2 * grain_1)));
                    float _e1214 = ao;
                    float _e1215 = ao;
                    float _e1217 = ao;
                    float open = ((_e1214 * _e1215) * (3.0 - (2.0 * _e1217)));
                    float _e1229 = n_11.y;
                    vec3 amb_2 = (mix((skyc * vec3(0.42, 0.4, 0.34)), skyc, ((_e1229 * 0.5) + 0.5)) * mix(0.18, 1.0, open));
                    vec3 _e1239 = n_11;
                    float ndl_1 = max(dot(_e1239, L_10), 0.0);
                    lit_4 = (ndl_1 * mix(0.55, 1.0, open));
                    float _e1248 = lit_4;
                    if ((_e1248 > 0.0)) {
                        local_185 = (sun_5.y > -0.12);
                    } else {
                        local_185 = false;
                    }
                    bool _e1257 = local_185;
                    if (_e1257) {
                        local_186 = ((flags_3 & 2u) != 0u);
                    } else {
                        local_186 = false;
                    }
                    bool _e1265 = local_186;
                    if (_e1265) {
                        float _e1266 = cl_sh_v;
                        if ((_e1266 < 0.0)) {
                            cl_sh_o = ((wp_5 + (ngw * 0.45)) + (L_10 * 0.2));
                            cl_sh_go = true;
                            continue;
                        }
                        float _e1276 = lit_4;
                        float _e1277 = cl_sh_v;
                        lit_4 = (_e1276 * (1.0 - _e1277));
                    }
                    uint gg = ins_6.g;
                    uint gb_1 = (CL_INST + (CL_REC * gg));
                    soil = 0.0;
                    float _e1289 = cl_age(gg, t_29, wp_5.y);
                    if ((_e1289 < 11.0)) {
                        local_187 = (t_29 < 24.0);
                    } else {
                        local_187 = false;
                    }
                    bool _e1297 = local_187;
                    if (_e1297) {
                        float _e1299 = n_11.y;
                        float upf = clamp(((_e1299 * 0.6) + 0.4), 0.0, 1.0);
                        float hold = max((upf * upf), (0.7 * (1.0 - open)));
                        float keep = (1.0 - smoothstep(0.4, (2.2 + (8.0 * hold)), _e1289));
                        float _e1325 = hash31_((floor((pb_2 * 0.5)) + vec3(7.0)));
                        float pat = ((0.6 * _e1325) + (0.4 * _e1182));
                        soil = (smoothstep(0.0, 0.14, (((keep * (0.3 + (0.7 * hold))) * 1.25) - pat)) * mix(1.0, 0.75, (1.0 - far_fade)));
                        float _e1361 = vnoise3_(vec3((wp_5.x * 0.7), ((wp_5.y * 0.05) + (t_29 * 1.6)), (wp_5.z * 0.7)));
                        float _e1362 = soil;
                        soil = max(_e1362, (((smoothstep(0.62, 0.8, _e1361) * (1.0 - upf)) * (1.0 - smoothstep(0.5, 5.0, _e1289))) * 0.55));
                        vec3 _e1378 = alb_2;
                        vec3 _e1388 = srgb_to_linear((vec3(0.36, 0.27, 0.19) * (0.8 + (0.4 * grain_1))));
                        float _e1389 = soil;
                        alb_2 = mix(_e1378, _e1388, (_e1389 * 0.9));
                    }
                    if (hammer) {
                        float _e1397 = cl_f((gb_1 + 10u));
                        local_188 = (t_29 > _e1397);
                    } else {
                        local_188 = false;
                    }
                    bool _e1400 = local_188;
                    if (_e1400) {
                        float _e1405 = cl_f((gb_1 + 23u));
                        local_189 = (t_29 < _e1405);
                    } else {
                        local_189 = false;
                    }
                    bool _e1408 = local_189;
                    if (_e1408) {
                        vec2 _e1409 = cl_chain(ins_6, pl_1);
                        float cx_1 = _e1409.x;
                        float _e1418 = cl_f((gb_1 + 23u));
                        float _e1423 = cl_f((gb_1 + 10u));
                        float caked = ((1.0 - smoothstep(0.0, 0.22, cx_1)) * (1.0 - smoothstep(2.0, 5.5, (t_29 - max((_e1418 - 3.7), (_e1423 + 0.6))))));
                        float _e1442 = hash31_((floor((pb_2 * 0.5)) + vec3(7.0)));
                        float s2_3 = smoothstep(0.0, 0.14, ((caked * 0.72) - (((0.6 * _e1442) + (0.4 * _e1182)) * 0.9)));
                        vec3 _e1454 = alb_2;
                        vec3 _e1464 = srgb_to_linear((vec3(0.36, 0.27, 0.19) * (0.8 + (0.4 * grain_1))));
                        alb_2 = mix(_e1454, _e1464, (s2_3 * 0.9));
                        float _e1468 = soil;
                        soil = max(_e1468, s2_3);
                    }
                    vec3 _e1470 = alb_2;
                    vec3 _e1471 = n_11;
                    float _e1472 = cl_mcface(_e1471);
                    float _e1474 = lit_4;
                    float _e1489 = n_11.y;
                    col_4 = (_e1470 * (vec3(((((_e1472 * dl_5) * (1.0 + (0.3 * _e1474))) * mix(0.62, 1.0, open)) * 1.45)) + (((nightc * 1.6) * (0.6 + (0.4 * _e1489))) * mix(0.5, 1.0, open))));
                    vec3 _e1503 = col_4;
                    vec3 _e1504 = alb_2;
                    vec3 _e1510 = n_11;
                    float _e1512 = cl_blast_lit(wp_5, _e1510, t_29, _e56, 0.1);
                    col_4 = (_e1503 + (((_e1504 * vec3(0.55, 1.0, 0.7)) * _e1512) * mix(0.6, 1.0, open)));
                    float _e1521 = cl_f((gb_1 + 8u));
                    float _e1522 = cl_rise(gg, t_29);
                    float _e1525 = cl_f((gb_1 + 10u));
                    float _e1528 = cl_f((gb_1 + 23u));
                    float _e1531 = cl_f((gb_1 + 27u));
                    float gti = ((t_29 > max((_e1528 - (3.75 * _e1531)), _e1525)) ? _e1528 : _e1525);
                    float strain = (smoothstep((gti - 3.3), (gti - 1.2), t_29) * (1.0 - smoothstep((gti - 0.25), gti, t_29)));
                    float gdt = (t_29 - ((t_29 >= _e1528) ? _e1528 : _e1525));
                    float flare = (((gdt > 0.0) ? exp((-2.0 * gdt)) : 0.0) * ((t_29 >= _e1528) ? 1.5 : 1.0));
                    float _e1564 = gmask;
                    float em_1 = clamp(((((_e1564 * 255.0) - (hammer ? 170.0 : 96.0)) * (hammer ? 4.0 : 1.9)) / 255.0), 0.0, 1.0);
                    float _e1585 = gnoise3_(((pb_2 * 0.085) + vec3(3.0, 17.0, 5.0)));
                    float v1_ = abs((_e1585 - 0.5));
                    float _e1596 = gnoise3_(((pb_2 * 0.21) + vec3(41.0, 7.0, 13.0)));
                    float v2_1 = abs((_e1596 - 0.5));
                    float vein_1 = max((1.0 - smoothstep(0.0, 0.035, v1_)), (0.7 * (1.0 - smoothstep(0.0, 0.05, v2_1))));
                    float core_2 = clamp(((em_1 * (0.25 + (1.5 * vein_1))) + (smoothstep(0.55, 1.0, em_1) * 0.6)), 0.0, 1.0);
                    vec2 _e1625 = cl_chain(ins_6, pl_1);
                    float _e1626 = cl_tb(gg);
                    bh = 0.0;
                    if ((_e1625.x < 50.0)) {
                        local_190 = (t_29 > CL_CHARGE);
                    } else {
                        local_190 = false;
                    }
                    bool _e1637 = local_190;
                    if (_e1637) {
                        local_191 = (t_29 < (_e1626 + 0.5));
                    } else {
                        local_191 = false;
                    }
                    bool _e1644 = local_191;
                    if (_e1644) {
                        float x_24 = clamp(((t_29 - CL_CHARGE) / (_e1626 - CL_CHARGE)), 0.0, 1.0);
                        float pr_3 = (-0.4 + (((2.6 * x_24) * x_24) * (3.0 - (2.0 * x_24))));
                        bh = clamp(((pr_3 - _e1625.x) * 6.0), 0.0, 1.0);
                        float fl_4 = (0.75 + (0.25 * sin(((t_29 * 37.0) + (_e1625.x * 9.0)))));
                        vec3 _e1677 = glow;
                        float _e1709 = bh;
                        glow = ((_e1677 + (vec3(0.5, 1.0, 0.65) * ((1.6 * exp(-(pow(((_e1625.x - pr_3) * 9.0), 2.0)))) * (1.0 - step(_e1626, t_29))))) + (mix(vec3(0.04, 0.6, 0.22), vec3(0.6, 1.0, 0.7), pow(x_24, 14.0)) * ((_e1709 * fl_4) * (0.03 + (0.3 * pow(x_24, 4.0))))));
                    }
                    float _e1740 = bh;
                    float pulse_1 = (((((0.45 + (0.8 * _e1522)) + (0.25 * sin(((t_29 * 2.6) + (float(gg) * 1.7))))) + (0.9 * strain)) + (2.4 * flare)) + (5.0 * _e1740));
                    float _e1751 = soil;
                    float emis = (((_e1521 * pulse_1) * ((core_2 * 1.5) + (em_1 * 0.22))) * (1.0 - (0.7 * _e1751)));
                    vec3 _e1757 = col_4;
                    col_4 = (_e1757 * (1.0 - (0.5 * core_2)));
                    ClCut _e1764 = cl_cut(ins_6, pl_1, t_29, flags_3, true);
                    if ((_e1764.d < 1e29)) {
                        float rim = (1.0 - smoothstep(0.0, 2.2, _e1764.d));
                        vec3 _e1774 = glow;
                        glow = (_e1774 + ((rim * mix(vec3(0.22000001, 2.2, 0.88000005), vec3(2.0, 4.0, 2.48), _e1764.hot)) * (1.0 - _e1764.sweep)));
                        vec3 _e1791 = glow;
                        glow = (_e1791 + ((_e1764.sweep * vec3(0.5, 1.0, 0.7)) * 3.5));
                    }
                    float tt_13 = (t_29 - CL_HIT);
                    if ((tt_13 > 0.0)) {
                        local_192 = (ins_6.kind == 0u);
                    } else {
                        local_192 = false;
                    }
                    bool _e1811 = local_192;
                    if (_e1811) {
                        vec3 _e1825 = cl_v3_((gb_1 + 44u));
                        float near_3 = (exp(-(pow((((length(wp_5.xz) / CL_WAVE) - tt_13) * 9.0), 2.0))) + exp(-(pow((((length((wp_5 - _e1825)) / 260.0) - (t_29 - _e1626)) * 9.0), 2.0))));
                        vec3 _e1839 = glow;
                        glow = (_e1839 + ((vec3(0.5, 0.9, 0.6) * near_3) * 0.22));
                    }
                    vec3 _e1848 = col_4;
                    col_4 = (_e1848 + (mix(vec3(0.05, 1.0, 0.3), vec3(0.55, 1.0, 0.7), clamp((core_2 * core_2), 0.0, 1.0)) * emis));
                    vec4 _e1864 = _group_0_binding_4_fs.fog_color;
                    vec3 _e1866 = srgb_to_linear(_e1864.xyz);
                    vec3 _e1867 = col_4;
                    float _e1868 = best_1;
                    col_4 = mix(_e1867, _e1866, (1.0 - exp((-(_e1868) * 0.0003))));
                    vec3 _e1877 = col_4;
                    vec3 _e1878 = glow;
                    out_.c = vec4((_e1877 + _e1878), 1.0);
                    float _e1884 = best_1;
                    out_.e.x = -(_e1884);
                } else {
                    if (!(_e27)) {
                        local_193 = ((flags_3 & 2u) != 0u);
                    } else {
                        local_193 = false;
                    }
                    bool _e1894 = local_193;
                    if (_e1894) {
                        local_194 = (t_29 < 38.0);
                    } else {
                        local_194 = false;
                    }
                    bool _e1900 = local_194;
                    if (_e1900) {
                        vec3 wp_6 = (ro_21 + (rd_25 * scene_len_5));
                        if ((length(wp_6.xz) < 396.0)) {
                            float _e1907 = cl_sh_v;
                            if ((_e1907 < 0.0)) {
                                cl_sh_o = (wp_6 + (L_10 * 0.1));
                                cl_sh_go = true;
                                continue;
                            }
                            float sh_3 = cl_sh_v;
                            out_.e.y = sh_3;
                        }
                    }
                }
            }
        }
        break;
    }
    uint _e1917 = hit_k;
    if ((_e1917 >= 99u)) {
        float _e1920 = best_1;
        vec3 wp_7 = (ro_21 + (rd_25 * _e1920));
        if (!(_e27)) {
            local_195 = (t_29 < 34.0);
        } else {
            local_195 = false;
        }
        bool _e1929 = local_195;
        if (_e1929) {
            local_196 = (length(wp_7.xz) < 1144.0);
        } else {
            local_196 = false;
        }
        bool _e1937 = local_196;
        if (_e1937) {
            vec4 _e1940 = out_.c;
            vec3 _e1942 = cl_grd;
            float _e1946 = out_.c.w;
            out_.c = vec4((_e1940.xyz + _e1942), _e1946);
        }
        if (!(_e27)) {
            float _e1954 = cl_blast_lit(wp_7, vec3(0.0, 1.0, 0.0), t_29, _e56, 0.6);
            out_.e.w = _e1954;
            vec4 _e1959 = out_.c;
            float _e1974 = out_.c.w;
            out_.c = vec4((_e1959.xyz + (((vec3(0.55, 1.0, 0.7) * _e1954) * 0.012) * (1.0 - day_4))), _e1974);
            if ((sun_5.y > 0.02)) {
                local_197 = ((flags_3 & 2u) != 0u);
            } else {
                local_197 = false;
            }
            bool _e1986 = local_197;
            if (_e1986) {
                float _e1991 = out_.e.y;
                float _e1992 = cl_blast_shade(wp_7, L_10, t_29, _e56);
                out_.e.y = max(_e1991, _e1992);
            }
        }
    }
    vec4 _e1996 = out_.c;
    float _e1998 = best_1;
    vec3 _e1999 = cl_flash(ro_21, rd_25, t_29, _e1998);
    float _e2001 = best_1;
    vec3 _e2002 = cl_motes(ro_21, rd_25, t_29, _e2001);
    float _e2006 = out_.c.w;
    out_.c = vec4(((_e1996.xyz + _e1999) + _e2002), _e2006);
    bool loop_init_48 = true;
    while(true) {
        if (!loop_init_48) {
            uint _e2050 = g_31;
            g_31 = (_e2050 + 1u);
        }
        loop_init_48 = false;
        uint _e2016 = g_31;
        if ((_e2016 < CL_NG)) {
        } else {
            break;
        }
        {
            uint _e2019 = g_31;
            float _e2022 = falls[_e2019].x;
            uint _e2023 = g_31;
            float _e2026 = falls[_e2023].y;
            float _e2027 = best_1;
            float x_25 = ((_e2026 < _e2027) ? _e2022 : 0.0);
            float _e2031 = fs;
            fs = (_e2031 * (1.0 - x_25));
            float _e2035 = fp_2;
            uint _e2036 = g_31;
            float _e2039 = falls[_e2036].z;
            fp_2 = (_e2035 * (1.0 - _e2039));
            float _e2043 = fl;
            uint _e2044 = g_31;
            float _e2047 = falls[_e2044].w;
            fl = (_e2043 + (x_25 * _e2047));
        }
    }
    float _e2053 = fp_2;
    float _e2055 = db_1.dust;
    fp_2 = (_e2053 * (1.0 - _e2055));
    float _e2059 = fs;
    float _e2060 = fp_2;
    if (((_e2059 * _e2060) < 0.999)) {
        float _e2067 = _group_0_binding_4_fs.sun.y;
        float dday = clamp(((_e2067 * 2.5) + 0.35), 0.0, 1.0);
        float lum_3 = (0.22 + (0.95 * dday));
        float _e2077 = fs;
        float fa = (1.0 - _e2077);
        float _e2080 = fp_2;
        float pa_3 = (1.0 - _e2080);
        float _e2083 = fl;
        float side_4 = (_e2083 / max(fa, 0.001));
        vec4 _e2088 = out_.c;
        float _e2090 = fs;
        c3_ = ((_e2088.xyz * _e2090) + ((mix(vec3(0.14, 0.11, 0.08), vec3(0.29, 0.23, 0.165), clamp((0.45 + (0.55 * side_4)), 0.0, 1.0)) * lum_3) * fa));
        vec3 _e2110 = c3_;
        float _e2111 = fp_2;
        c3_ = ((_e2110 * _e2111) + ((vec3(0.215, 0.185, 0.145) * lum_3) * pa_3));
        float _e2120 = fs;
        float _e2121 = fp_2;
        float al_4 = (1.0 - (_e2120 * _e2121));
        vec3 _e2126 = c3_;
        float _e2129 = out_.c.w;
        float _e2132 = out_.c.w;
        out_.c = vec4(_e2126, (_e2129 + ((1.0 - _e2132) * al_4)));
    }
    if ((t_29 < 24.5)) {
        vec4 lp_6 = vec4((ro_21 + (rd_25 * min(scene_len_5, 100000.0))), (!(_e27) ? 1.0 : 0.0));
        float _e2149 = best_1;
        vec4 _e2158 = cl_earth(ro_21, rd_25, t_29, _e2149, lp_6, L_10, (vec3((0.1 + (0.95 * dl_5))) + (nightc * 2.0)));
        if ((_e2158.w > 0.0)) {
            vec4 _e2164 = out_.c;
            float _e2174 = out_.c.w;
            float _e2177 = out_.c.w;
            out_.c = vec4(((_e2164.xyz * (1.0 - _e2158.w)) + _e2158.xyz), (_e2174 + ((1.0 - _e2177) * _e2158.w)));
        }
    }
    float _e2184 = best_1;
    float _e2186 = cl_jit(0.0);
    vec4 _e2187 = cl_blast(ro_21, rd_25, t_29, _e2184, _e56, _e2186);
    ball = _e2187;
    float _e2191 = best_1;
    float _e2193 = cl_jit(0.5);
    vec4 _e2194 = cl_bsmoke(ro_21, rd_25, t_29, _e2191, _e2193, bsd);
    float _e2195 = bsd;
    if ((_e2195 < -(dot(ro_21, rd_25)))) {
        vec4 _e2200 = ball;
        float _e2208 = ball.w;
        float _e2210 = ball.w;
        ball = vec4((_e2194.xyz + (_e2200.xyz * (1.0 - _e2194.w))), (_e2208 + ((1.0 - _e2210) * _e2194.w)));
    } else {
        vec4 _e2217 = ball;
        float _e2221 = ball.w;
        float _e2227 = ball.w;
        float _e2229 = ball.w;
        ball = vec4((_e2217.xyz + (_e2194.xyz * (1.0 - _e2221))), (_e2227 + ((1.0 - _e2229) * _e2194.w)));
    }
    float _e2237 = ball.w;
    if ((_e2237 > 0.0)) {
        vec4 _e2242 = out_.c;
        float _e2245 = ball.w;
        vec4 _e2249 = ball;
        float _e2254 = out_.c.w;
        float _e2256 = ball.w;
        out_.c = vec4(((_e2242.xyz * (1.0 - _e2245)) + _e2249.xyz), max(_e2254, _e2256));
    }
    ClOut _e2259 = out_;
    return _e2259;
}

vec4 cl_compose(vec3 scene, ClOut o_21) {
    vec3 land_1 = ((scene * (1.0 - (0.55 * o_21.e.y))) * (vec3(1.0) + (vec3(0.55, 1.0, 0.7) * o_21.e.w)));
    vec3 _e31 = linear_to_srgb(max(((land_1 * (1.0 - o_21.c.w)) + o_21.c.xyz), vec3(0.0)));
    return vec4(_e31, 1.0);
}

float cl_hash(float x_14) {
    return fract((sin((x_14 * 12.9898)) * 43758.547));
}

vec3 cl_if(vec3 c_30, vec2 uv_6, float sol, float spk) {
    bool local_198 = false;
    bool local_199 = false;
    float ink = 0.0;
    float _e8 = _group_0_binding_4_fs.mod_params[0].w;
    float k_35 = (_e8 - CL_HIT);
    if (!((k_35 < 0.0))) {
        local_198 = (k_35 > 0.5);
    } else {
        local_198 = true;
    }
    bool _e19 = local_198;
    if (!(_e19)) {
        bool _e23 = cl_soft();
        local_199 = _e23;
    } else {
        local_199 = true;
    }
    bool _e25 = local_199;
    if (_e25) {
        return c_30;
    }
    vec4 _e28 = _group_0_binding_4_fs.camera_position;
    float _e34 = _group_0_binding_4_fs.mod_params[1].x;
    float _e39 = _group_0_binding_4_fs.mod_params[1].y;
    vec3 ro_22 = (_e28.xyz - vec3(_e34, 0.0, _e39));
    float _e46 = _group_0_binding_4_fs.resolution.x;
    float _e50 = _group_0_binding_4_fs.resolution.y;
    vec2 asp = vec2((_e46 / _e50), 1.0);
    float _e57 = _group_0_binding_4_fs.resolution.y;
    float px_3 = (1.5 / _e57);
    float fk_1 = floor((k_35 * 25.0));
    float _e64 = cl_f(4u);
    vec3 _e71 = project_rel((vec3(0.0, (_e64 + 60.0), 0.0) - ro_22));
    vec2 d_28 = ((uv_6 - _e71.xy) * asp);
    float r_26 = length(d_28);
    float ab_9 = (((atan(d_28.y, d_28.x) / 6.2832) + 0.5) * 64.0);
    float _e89 = cl_hash((floor(ab_9) + (fk_1 * 91.0)));
    float _e97 = cl_hash((_e89 * 7.7));
    float wb = (((0.004 + ((0.02 * _e89) * _e89)) * smoothstep((0.2 + (0.5 * _e97)), 1.3, r_26)) * step(0.72, _e89));
    float ob = (((abs((fract(ab_9) - 0.5)) * 6.2832) / 64.0) * r_26);
    float _e127 = vnoise(vec2((ab_9 * 7.0), (r_26 * 9.0)));
    ink = max(((1.0 - smoothstep((wb - px_3), (wb + px_3), ob)) * (0.75 + (0.25 * _e127))), spk);
    vec2 q_31 = ((uv_6 * asp) * 80.0);
    float _e146 = cl_hash((dot(floor(q_31), vec2(1.0, 157.0)) + (fk_1 * 17.0)));
    float _e149 = cl_hash((_e146 * 91.0));
    float rq = (0.12 + (0.3 * _e149));
    float _e154 = ink;
    ink = max(_e154, (((step(0.96, _e146) * (1.0 - smoothstep((rq - 0.08), (rq + 0.08), length((fract(q_31) - vec2(0.5)))))) * step(0.1, r_26)) * step(r_26, 0.55)));
    float _e182 = vnoise(vec2((ab_9 * 12.0), (r_26 * 6.0)));
    float dry = smoothstep(0.72, 0.8, _e182);
    float _e186 = ink;
    float m_16 = max(_e186, (sol * (1.0 - (0.15 * dry))));
    if ((k_35 < 0.067)) {
        return mix(vec3(0.97, 0.97, 0.95), vec3(0.02), m_16);
    }
    if ((k_35 < 0.133)) {
        return mix(((vec3(1.0) - c_30) * vec3(0.4, 1.0, 0.6)), vec3(0.75, 1.0, 0.82), m_16);
    }
    if ((k_35 < 0.2)) {
        return mix(vec3(0.74, 1.0, 0.8), vec3(0.02), m_16);
    }
    return mix(vec3(1.0, 1.0, 0.95), c_30, smoothstep(0.2, 0.5, k_35));
}

void main() {
    StageIn in_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    cl_px = in_.position.xy;
    float _e11 = _group_0_binding_4_fs.mod_params[0].w;
    uint _e12 = cl_flags();
    ClOut _e13 = cl_render(in_.uv, _e11, _e12);
    vec4 _e18 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(in_.uv)), 0.0);
    vec3 _e20 = srgb_to_linear(_e18.xyz);
    vec4 _e21 = cl_compose(_e20, _e13);
    vec3 _e29 = cl_if(_e21.xyz, in_.uv, step(_e13.e.x, 60000.0), 0.0);
    _fs2p_location0 = vec4(_e29, 1.0);
    return;
}

