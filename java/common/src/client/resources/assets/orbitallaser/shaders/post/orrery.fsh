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
struct OsSky {
    float a;
    float al;
    float av;
    float soft;
    float take;
    float wind;
    float real;
    vec3 h;
};
struct OpVol {
    vec3 rgb;
    float tr;
    float t;
};
struct OpLight {
    vec3 L;
    vec3 key;
    vec3 amb;
    vec3 S;
    float sun;
    vec3 F;
    float fire;
};
struct OpCl {
    vec4 a;
    vec4 b;
    vec4 c;
    vec4 d;
    vec4 e;
    float off;
};
struct OpPuff {
    vec4 c;
    vec4 f;
    float sq;
};
struct OpBig {
    vec3 C;
    vec3 O;
    vec3 F;
    vec3 A;
    float b;
    float R;
    float lump;
    float wide;
    float top;
    float sR;
    float hf;
    float hb;
    float heat;
    float den;
    float sden;
    float roll;
};
struct OpPose {
    float arm_l;
    float arm_r;
    float lever_l;
    float lever_r;
    float yaw;
    float pitch;
    float bend;
    float sway;
    float twist;
};
struct OpStar {
    vec3 rgb;
    float cover;
    float t;
    float heat;
    float mu;
};
struct OpSplit {
    float d;
    float h;
    float since;
};
struct OpCut {
    float floor_;
    bool crack;
    float land;
};
struct OpRay {
    vec3 rel;
    vec3 rd;
    float len;
    bool sky;
};
struct OpHalf {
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
const int OP_N = 18;
const int OP_DER = 13824;
const float OP_R = 84.0;
const float OP_SUN_H = 70.0;
const vec3 OP_GOLD = vec3(1.0, 0.72, 0.32);
const float OP_SRC_H = 1100.0;
const int OP_PUFF_AT = 508;
const int OP_SEG_AT = 832;
const int OP_BASE_AT = 1857;
const int OP_MAP_AT = 1880;
const float OP_CRACK = 2.2;
const int OP_MAP_HALF = 94;
const float OP_MAP_GAP = 2.0;
const int OP_MAP_SIDE = 95;
const float OP_MAP_SPAN = 3.2;
const uint OP_MAP_END = 4137u;
const int OP_SH_POSE = 4144;
const int OP_SH_AT = 4360;
const uint OP_SH_END = 13385u;
const int OP_MC_AT = 13392;
const int OP_MC_RODS = 40;
const int OP_MC_WHEELS_AT = 13716;
const uint OP_MC_END = 13780u;
const float OP_MC_SOFT = 0.14;
const float OP_MC_DARK = 0.88;
const float OP_SH_SOFT = 0.4;
const float OS_TAU = 6.2831855;
const float OS_GO = 5.0;
const float OS_SPIN = 22.6;
const float OS_FAST = 26.4;
const float OS_JAM = 27.5;
const float OS_PEAK = 6.2831855;
const float OS_BURST = 37.6;
const float OS_DOWN = 10.0;
const float OS_KEEP = 0.7;
const float OS_STUCK = 1.3;
const uint OS_MOON[8] = uint[8](9707520u, 9437264u, 9179216u, 11801672u, 9475074u, 9179720u, 9816363u, 9587492u);
const float OS_MOON_G[6] = float[6](0.851, 0.686, 0.565, 0.455, 0.373, 0.314);
const int OP_CL = 16;
const int OP_PUFFS = 14;
const int OP_BITS = 11;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

OpCl op_cl[16] = OpCl[16](OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0), OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0));

vec2 op_span = vec2(0.0);

vec4 op_pc0_ = vec4(0.0);

vec4 op_pf0_ = vec4(0.0);

float op_ps0_ = 0.0;

vec4 op_pc1_ = vec4(0.0);

vec4 op_pf1_ = vec4(0.0);

float op_ps1_ = 0.0;

vec4 op_pc2_ = vec4(0.0);

vec4 op_pf2_ = vec4(0.0);

float op_ps2_ = 0.0;

vec4 op_pc3_ = vec4(0.0);

vec4 op_pf3_ = vec4(0.0);

float op_ps3_ = 0.0;

vec4 op_pc4_ = vec4(0.0);

vec4 op_pf4_ = vec4(0.0);

float op_ps4_ = 0.0;

vec4 op_pc5_ = vec4(0.0);

vec4 op_pf5_ = vec4(0.0);

float op_ps5_ = 0.0;

vec4 op_pc6_ = vec4(0.0);

vec4 op_pf6_ = vec4(0.0);

float op_ps6_ = 0.0;

vec4 op_pc7_ = vec4(0.0);

vec4 op_pf7_ = vec4(0.0);

float op_ps7_ = 0.0;

vec4 op_pc8_ = vec4(0.0);

vec4 op_pf8_ = vec4(0.0);

float op_ps8_ = 0.0;

vec4 op_pc9_ = vec4(0.0);

vec4 op_pf9_ = vec4(0.0);

float op_ps9_ = 0.0;

vec4 op_pc10_ = vec4(0.0);

vec4 op_pf10_ = vec4(0.0);

float op_ps10_ = 0.0;

vec4 op_pc11_ = vec4(0.0);

vec4 op_pf11_ = vec4(0.0);

float op_ps11_ = 0.0;

vec4 op_pc12_ = vec4(0.0);

vec4 op_pf12_ = vec4(0.0);

float op_ps12_ = 0.0;

vec4 op_pc13_ = vec4(0.0);

vec4 op_pf13_ = vec4(0.0);

float op_ps13_ = 0.0;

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

float depth_at(vec2 uv) {
    float _e4 = textureLod(_group_0_binding_1_fs, orbTopDown(uv), 0.0).r;
    return _e4;
}

bool is_sky(float depth) {
    return (depth <= 0.0);
}

float linear_depth(float depth_1) {
    float n_11 = _group_0_binding_4_fs.view_params.x;
    float f_9 = _group_0_binding_4_fs.view_params.y;
    return ((n_11 * f_9) / ((depth_1 * (f_9 - n_11)) + n_11));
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
        uint _e11 = md_at(uint((_e2 - 1u)));
        local = (_e11 != 1414876741u);
    } else {
        local = true;
    }
    bool _e15 = local;
    if (!(_e15)) {
        local_1 = (slot >= TUNE_SLOTS);
    } else {
        local_1 = true;
    }
    bool _e22 = local_1;
    if (_e22) {
        return d;
    }
    uint _e29 = md_at(uint((((_e2 - 1u) - TUNE_SLOTS) + slot)));
    return uintBitsToFloat(_e29);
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
    int i_31 = int((_e5 + 0.5));
    if ((i_31 <= 0)) {
        return c_3;
    }
    switch(i_31) {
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
    vec2 i_32 = floor(p_2);
    vec2 f_10 = fract(p_2);
    vec2 u_10 = ((f_10 * f_10) * (vec2(3.0) - (2.0 * f_10)));
    float _e10 = hash21_(i_32);
    float _e15 = hash21_((i_32 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_32 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_32 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_10.x), mix(_e20, _e25, u_10.x), u_10.y);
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
    vec3 i_33 = floor(p_4);
    vec3 f_11 = fract(p_4);
    vec3 u_11 = ((f_11 * f_11) * (vec3(3.0) - (2.0 * f_11)));
    float _e10 = hash31_(i_33);
    float _e16 = hash31_((i_33 + vec3(1.0, 0.0, 0.0)));
    float a_18 = mix(_e10, _e16, u_11.x);
    float _e24 = hash31_((i_33 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_33 + vec3(1.0, 1.0, 0.0)));
    float b_12 = mix(_e24, _e30, u_11.x);
    float _e38 = hash31_((i_33 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_33 + vec3(1.0, 0.0, 1.0)));
    float c_28 = mix(_e38, _e44, u_11.x);
    float _e52 = hash31_((i_33 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_33 + vec3(1.0, 1.0, 1.0)));
    float d_15 = mix(_e52, _e58, u_11.x);
    return mix(mix(a_18, b_12, u_11.y), mix(c_28, d_15, u_11.y), u_11.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_18 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_13 = ((q_18 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_18);
    float _e22 = vnoise3_(r_13);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_5 = ((x * 747796405u) + 2891336453u);
    uint w_6 = (((s_5 >> ((s_5 >> 28u) + 4u)) ^ s_5) * 277803737u);
    return ((w_6 >> 22u) ^ w_6);
}

float fh21_(vec2 p_6) {
    uvec2 q_19 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_19.y);
    uint _e8 = pcg((q_19.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_20 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_20.z);
    uint _e9 = pcg((q_20.y ^ _e7));
    uint _e11 = pcg((q_20.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_34 = floor(p_8);
    vec2 f_12 = fract(p_8);
    vec2 u_12 = ((f_12 * f_12) * (vec2(3.0) - (2.0 * f_12)));
    float _e10 = fh21_(i_34);
    float _e15 = fh21_((i_34 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_34 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_34 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_12.x), mix(_e22, _e27, u_12.x), u_12.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_35 = floor(p_10);
    vec3 f_13 = fract(p_10);
    vec3 u_13 = ((f_13 * f_13) * (vec3(3.0) - (2.0 * f_13)));
    float _e10 = fh31_(i_35);
    float _e16 = fh31_((i_35 + vec3(1.0, 0.0, 0.0)));
    float a_19 = mix(_e10, _e16, u_13.x);
    float _e24 = fh31_((i_35 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_35 + vec3(1.0, 1.0, 0.0)));
    float b_13 = mix(_e24, _e30, u_13.x);
    float _e38 = fh31_((i_35 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_35 + vec3(1.0, 0.0, 1.0)));
    float c_29 = mix(_e38, _e44, u_13.x);
    float _e52 = fh31_((i_35 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_35 + vec3(1.0, 1.0, 1.0)));
    float d_16 = mix(_e52, _e58, u_13.x);
    return mix(mix(a_19, b_13, u_13.y), mix(c_29, d_16, u_13.y), u_13.z);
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
    float c_30 = cos(_e0);
    float s_6 = sin(_e0);
    return vec4(c_30, s_6, -(s_6), c_30);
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
    vec2 dir_2 = (ab / vec2(len_2));
    vec2 nrm = vec2(-(dir_2.y), dir_2.x);
    vec2 ap = (p_13 - a_1);
    float u_14 = clamp((dot(ap, dir_2) / len_2), 0.0, 1.0);
    float _e23 = bolt_disp(len_2, u_14, seed_1, tq_1);
    float off_1 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_2) - (u_14 * len_2));
    float d_17 = length(vec2(off_1, along));
    float w_7 = (wid * (1.0 - (0.75 * u_14)));
    float core_2 = exp(-(pow((d_17 / w_7), 2.0)));
    float g_6 = (1.0 / (1.0 + pow((d_17 / (w_7 * 3.0)), 2.0)));
    return vec3(core_2, (g_6 * g_6), u_14);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_15 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_18 = length((p_14 - (a_2 + (ab_1 * u_15))));
    float ww = (w * (1.0 - (0.65 * u_15)));
    return vec2(exp(-(pow((d_18 / ww), 2.0))), (1.0 / (1.0 + pow((d_18 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_20 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_19 = ((r * cos(a_20)) - (R * 0.5));
    return (exp(-(pow((d_19 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_21 = (d_2 * 140.0);
    vec3 f_14 = (fract(q_21) - vec3(0.5));
    float _e11 = fh31_((floor(q_21) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_14, f_14)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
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
    vec3 c_31 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_31, _e14, (sky_env * 0.94));
    }
    return c_31;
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
    float c_32 = cos(ang_1);
    float s_7 = sin(ang_1);
    return (((v_3 * c_32) + (cross(a_3, v_3) * s_7)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_32)));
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
    float s_8 = (min(ft, BH_END) - _e24);
    if ((s_8 <= 0.0)) {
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
    float ub = (s_8 / T_in);
    float l0_2 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_2) / _e32) * sqrt(((_e32 + l0_2) / _e32)));
    float u_16 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_16);
    float th = (_e31 - (((3.0 + (3.0 * _e37)) * u_16) * u_16));
    float lift = smoothstep(0.0, 0.45, u_16);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy_5 = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy_5, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy_5 - cam.y), (tgt.z - cam.z)) + (vec3(cos(th), 0.0, sin(th)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_16));
    vec3 dp = (H_1 + (((E1_ * cos(th)) + (E2_ * sin(th))) * _e89));
    c_10 = (mix(gp, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_8);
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
    float tc = dot(H_2, rd_1);
    float b_14 = length((H_2 - (rd_1 * tc)));
    float t0_3 = max((tc - infl), 0.0);
    if ((b_14 < infl)) {
        local_9 = ((tc + infl) > 0.0);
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
        int _e281;
        for (;; _e281 = i_4, i_4 = (_e281 + 1)) {
            int _e86 = i_4;
            if ((_e86 < 96)) {
            } else {
                break;
            }
            {
                vec3 _e89 = pp;
                float r_14 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_14);
                if ((r_14 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_14 > 12.5)) {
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
                float dt_1 = clamp(((r_14 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_ = (r_14 * r_14);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_14))) * dt_1)));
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
                float s1_1 = dot(_e144, n_1);
                if ((disk_env > 0.001)) {
                    local_13 = ((s0_ * s1_1) < 0.0);
                } else {
                    local_13 = false;
                }
                bool _e154 = local_13;
                if (_e154) {
                    vec3 _e155 = pp;
                    vec3 x_10 = mix(prev, _e155, (s0_ / (s0_ - s1_1)));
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
                        vec2 q_22 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_22 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_10));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_7 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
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
    vec3 i_36 = floor(p_15);
    vec3 f_15 = (p_15 - i_36);
    vec3 u_17 = (((f_15 * f_15) * f_15) * ((f_15 * ((f_15 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_36);
    float n000_ = dot(_e15, f_15);
    vec3 _e22 = grad3_((i_36 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_15 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_36 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_15 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_36 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_15 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_36 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_15 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_36 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_15 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_36 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_15 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_36 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_15 - vec3(1.0, 1.0, 1.0)));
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
    mat3x3 m_2 = mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64));
    q = p_16;
    int _e47;
    for (;; _e47 = o, o = (_e47 + 1)) {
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
    vec2 i_37 = floor(p_17);
    vec2 f_16 = (p_17 - i_37);
    vec2 u_18 = (((f_16 * f_16) * f_16) * ((f_16 * ((f_16 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_37);
    float a_21 = dot(_e15, f_16);
    vec2 _e21 = grad2_((i_37 + vec2(1.0, 0.0)));
    float b_15 = dot(_e21, (f_16 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_37 + vec2(0.0, 1.0)));
    float c_33 = dot(_e31, (f_16 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_37 + vec2(1.0, 1.0)));
    float d_20 = dot(_e41, (f_16 - vec2(1.0, 1.0)));
    return ((mix(mix(a_21, b_15, u_18.x), mix(c_33, d_20, u_18.x), u_18.y) * 0.9) + 0.5);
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
    uint i_38 = uint(fi_4);
    uint s_9 = uint(seed_11);
    float _e5 = mh(i_38, s_9, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_38, s_9, 6u);
        uint c_34 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_34, s_9, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_34, s_9, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_38, s_9, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_38, s_9, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_34, s_9, 3u);
        float _e54 = mh(i_38, s_9, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_38, s_9, 1u);
    float a_22 = (_e60 * TAU);
    float _e65 = mh(i_38, s_9, 2u);
    float r_15 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_38, s_9, 3u);
    return vec3((cos(a_22) * r_15), (sin(a_22) * r_15), (2.5 + (9.5 * _e75)));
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
    float e_16 = (elev + (((_e20 - 0.5) * 0.3) * spread));
    return vec3((cos(e_16) * cos(phi)), sin(e_16), (cos(e_16) * sin(phi)));
}

vec3 ray_seg(vec3 rd_2, vec3 a_5, vec3 b_3) {
    float s_1 = 0.0;
    vec3 ab_2 = (b_3 - a_5);
    float l2_1 = max(dot(ab_2, ab_2), 1e-6);
    float rab = dot(rd_2, ab_2);
    float den_3 = (l2_1 - (rab * rab));
    s_1 = clamp(((den_3 > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den_3) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_14 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_14) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_14) - (a_5 + (ab_2 * _e37)))), t_14, _e42);
}

float ms_sweep(float t_1) {
    float s_10 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_10 * s_10) * (3.0 - (2.0 * s_10)));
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
        float u_19 = (td / MS_OUT);
        float lead = (((MS_FAR * u_19) * u_19) * u_19);
        float lag_3 = (MS_FAR * pow(u_19, 4.5));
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
    float ta_2 = max((t_2 - MS_ARRIVE), 0.0);
    far_1 = (MS_COAST * exp((-(ta_2) / 1.3)));
    if ((style_1 == 2)) {
        float s_11 = (1.0 + (70.0 * exp((-(ta_2) * 13.0))));
        if (up_1) {
            f.sy = s_11;
        } else {
            f.sx = s_11;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_11 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_20 = clamp((ta_2 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_20), 4.0)));
            float s_12 = max((1.0 - pow((1.0 - u_20), 2.2)), 0.002);
            f.sx = s_12;
            f.sz = s_12;
            f.sy = s_12;
        } else {
            float _e99 = far_1;
            far_1 = (_e99 + (MS_FAR * pow((1.0 - clamp((ta_2 / MS_SNAP), 0.0, 1.0)), 5.0)));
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
    vec2 r_16 = (p_19 - f_1.c);
    return vec2(((((dot(r_16, f_1.ax) - f_1.shift) - f_1.px) / f_1.sx) + f_1.px), (dot(r_16, f_1.sd) / f_1.sz));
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
    int _e61;
    for (;; _e61 = i_8, i_8 = (_e61 + 1)) {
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
    vec2 pa_1 = (cam_2.xz + (rd_4.xz * ((f_4.y0_ - cam_2.y) / rd_4.y)));
    vec2 pb = (cam_2.xz + (rd_4.xz * (((f_4.y0_ + (MS_TOP * f_4.sy)) - cam_2.y) / rd_4.y)));
    vec2 ab_3 = (pb - pa_1);
    vec2 _e50 = ms_world(f_4, vec2(0.0));
    float u_21 = clamp((dot((_e50 - pa_1), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa_1 + (ab_3 * u_21)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
        MsHit _e68 = hit_2;
        return _e68;
    }
    int _e202;
    for (;; _e202 = k_5, k_5 = (_e202 + 1)) {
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
                int _e177;
                for (;; _e177 = i_9, i_9 = (_e177 + 1)) {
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
    vec2 size_1 = vec2(((_e10 > 0.45) ? 24.0 : 48.0), ((_e10 > 0.75) ? 24.0 : 48.0));
    vec2 c_35 = floor((q_6 / size_1));
    vec2 fr = (q_6 - (c_35 * size_1));
    float e_17 = min(min(fr.x, (size_1.x - fr.x)), min(fr.y, (size_1.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_17)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_35 * vec2(1.0, 1.7)) + (size_1 * 0.37)));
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
    vec3 e_18 = mix(ground_1, (grey * 1.1), smoothstep(-0.28, 0.0, r_4.y));
    vec3 glare = (((vec3(1.0, 0.88, 0.7) * pow(max(dot(r_4, normalize(vec3(sun.x, -(abs(sun.y)), sun.z))), 0.0), 24.0)) * 1.1) * day);
    return (mix(e_18, (grey * 0.9), smoothstep(0.0, 0.5, r_4.y)) + glare);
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
    vec2 q_23 = h.q;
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
    float _e78 = fh21_((floor((q_23 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_23.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_23.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_4 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_23, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_23 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_23 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_23 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_2 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_23.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_23.x * 0.015), (q_23.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_23 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_23 / _e123.zw))))) {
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
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_23.y / 2.5)) - 0.5))))), clamp((1.5 - fp_2), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_23.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_23.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_2 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_26 = (abs(q_23.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_23.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_23 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_23.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_23.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_23.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc = floor((q_23 / vec2(16.0)));
            float _e490 = fh21_((sc + vec2(5.0, 83.0)));
            vec2 dv = (q_23 - ((sc + vec2(0.5)) * 16.0));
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
        float _e579 = ms_tier(q_23, h.kind);
        float edge_1 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_23);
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
        float _e620 = ms_line((abs((fract(((q_23.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_2);
        float _e636 = fh21_(vec2(floor(((q_23.x / 120.0) + 0.5)), (floor((q_23.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_23.y) - 20.0)), 0.5, fp_2);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_23, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_2);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_4));
        if ((h.kind > 0)) {
            float row = floor((q_23.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_23.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_23.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_21 = length((q_23 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_21, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_23.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_22 = length((q_23 - vec2(lx, (sign(q_23.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_23.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_22, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_19 = (q_23 - vec2(70.0, 0.0));
            float re = length(e_19);
            float ae = atan(e_19.y, e_19.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_19 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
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
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_4));
        } else {
            if ((h.kind == 6)) {
                vec2 hq = (q_23 - vec2(-290.0, 0.0));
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
                    int k_48 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_23 + vec2(1.0, 0.0)), k_48);
                    float _e1017 = ms_tier((q_23 - vec2(1.0, 0.0)), k_48);
                    float _e1023 = ms_tier((q_23 + vec2(0.0, 1.0)), k_48);
                    float _e1028 = ms_tier((q_23 - vec2(0.0, 1.0)), k_48);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_23);
                    } else {
                        vec2 hq_1 = (q_23 - vec2(-290.0, 0.0));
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
                float u_22 = ((h.kind == 5) ? (atan(q_23.y, (q_23.x - MS_EM_X)) * MS_EYE_R) : dot(q_23, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_2 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_2));
                float _e1125 = fh21_(vec2(floor((u_22 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_22 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_22 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_22 / 3.5)) - 0.5)), 0.3));
                vec3 _e1173 = emit;
                emit = (_e1173 + (((((vec3(0.45, 1.5, 0.5) * win) * clamp((1.6 - (fp_2 / 2.5)), 0.0, 1.0)) * boost) * on_1) * ((h.kind == 7) ? 2.0 : 1.0)));
                vec3 _e1195 = emit;
                float _e1200 = ms_line((MS_TOP - h.h), 0.8, fp_2);
                emit = (_e1195 + (((green * _e1200) * glow_4) * ((h.kind == 3) ? 1.0 : 0.0)));
                if ((h.kind == 3)) {
                    float _e1217 = n2_.x;
                    local_33 = (_e1217 > 0.8);
                } else {
                    local_33 = false;
                }
                bool _e1221 = local_33;
                if (_e1221) {
                    local_34 = (q_23.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_23.y / 14.0)) - 0.5)) * 14.0);
                    float _e1238 = tone;
                    tone = (_e1238 * mix(1.0, (0.5 + (0.6 * smoothstep(1.0, 3.0, rib))), clamp((2.0 - (fp_2 / 2.0)), 0.0, 1.0)));
                    vec3 _e1254 = emit;
                    float _e1260 = ms_line(abs((h.h - 75.0)), 1.2, fp_2);
                    emit = (_e1254 + (((green * _e1260) * (0.4 + glow_4)) * 1.5));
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
                    float r_17 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_23.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_23 = length(vec2((q_23.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_36 = (d_23 < (r_17 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_23, r_17)));
                        float _e1323 = ms_line((d_23 - r_17), 1.5, fp_2);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_17 * 0.2), r_17, d_23)) * 1.2));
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
    vec3 r_18 = reflect(rd_5, n_12);
    float cosv = max(dot(-(rd_5), n_12), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_18, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_18, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_12, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_12, sun_1), 0.0)));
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
        bool up_2 = (mode_1 == 4);
        float head_1 = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_2 ? 0.0 : head_1), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_2 ? 0.0 : (head_1 - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_2 ? ((MS_TOP - head_1) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_2 ? 30000.0 : 0.0)), _e130.y) - cam_4));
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
        int _e280;
        for (;; _e280 = j, j = (_e280 + 1)) {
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
        int _e124;
        for (;; _e124 = i_10, i_10 = (_e124 + 1)) {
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
            float dc = length((focus_1 - (rdb * tc_1)));
            float R_2 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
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
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_2), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_2))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_2 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

uint op_skip(int k_9) {
    uint _e4 = md_at(uint((OP_DER + k_9)));
    return _e4;
}

float op_f(int i_11) {
    uint _e2 = md_len();
    if ((uint(i_11) >= _e2)) {
        return 0.0;
    }
    uint _e6 = md_at(uint(i_11));
    return uintBitsToFloat(_e6);
}

vec4 op_v(int i_12) {
    float _e1 = op_f(i_12);
    float _e4 = op_f((i_12 + 1));
    float _e7 = op_f((i_12 + 2));
    float _e10 = op_f((i_12 + 3));
    return vec4(_e1, _e4, _e7, _e10);
}

float op_h(uint seed_17, ivec2 c_12, uint k_10) {
    uvec2 q_24 = uvec2(c_12);
    uint _e9 = pcg((seed_17 ^ (k_10 * 2654435769u)));
    uint _e11 = pcg((q_24.y ^ _e9));
    uint _e13 = pcg((q_24.x ^ _e11));
    return (float((_e13 >> 8u)) * 5.9604645e-8);
}

float op_vn(uint seed_18, vec2 p_20, uint k_11) {
    vec2 fi_10 = floor(p_20);
    vec2 f_17 = (p_20 - fi_10);
    vec2 u_23 = ((f_17 * f_17) * (vec2(3.0) - (2.0 * f_17)));
    ivec2 i_39 = ivec2(fi_10);
    float _e13 = op_h(seed_18, i_39, k_11);
    float _e18 = op_h(seed_18, (i_39 + ivec2(1, 0)), k_11);
    float _e23 = op_h(seed_18, (i_39 + ivec2(0, 1)), k_11);
    float _e28 = op_h(seed_18, (i_39 + ivec2(1, 1)), k_11);
    return mix(mix(_e13, _e18, u_23.x), mix(_e23, _e28, u_23.x), u_23.y);
}

vec3 op_cell(uint seed_19, vec2 p_21) {
    float d1_ = 1000000000000.0;
    float d2_ = 1000000000000.0;
    vec2 s1_ = vec2(0.0);
    vec2 s2_ = vec2(1.0);
    int own = 0;
    int i_13 = 0;
    float _e6 = op_vn(seed_19, (p_21 / vec2(19.0)), 1u);
    float _e15 = op_vn(seed_19, (p_21 / vec2(7.0)), 2u);
    float _e25 = op_vn(seed_19, (p_21 / vec2(19.0)), 3u);
    float _e34 = op_vn(seed_19, (p_21 / vec2(7.0)), 4u);
    vec2 w_12 = (p_21 + vec2((((_e6 - 0.5) * 11.0) + ((_e15 - 0.5) * 1.6)), (((_e25 - 0.5) * 11.0) + ((_e34 - 0.5) * 1.6))));
    float rr_1 = length(w_12);
    if ((rr_1 > 96.0)) {
        return vec3(10000.0, -1.0, rr_1);
    }
    int _e88;
    for (;; _e88 = i_13, i_13 = (_e88 + 1)) {
        int _e62 = i_13;
        if ((_e62 < OP_N)) {
        } else {
            break;
        }
        {
            int _e65 = i_13;
            float _e70 = op_f((220 + (2 * _e65)));
            int _e71 = i_13;
            float _e76 = op_f((221 + (2 * _e71)));
            vec2 s_13 = vec2(_e70, _e76);
            vec2 e_20 = (w_12 - s_13);
            float d_24 = dot(e_20, e_20);
            float _e80 = d1_;
            if ((d_24 < _e80)) {
                float _e82 = d1_;
                d2_ = _e82;
                vec2 _e83 = s1_;
                s2_ = _e83;
                d1_ = d_24;
                s1_ = s_13;
                int _e84 = i_13;
                own = _e84;
            } else {
                float _e85 = d2_;
                if ((d_24 < _e85)) {
                    d2_ = d_24;
                    s2_ = s_13;
                }
            }
        }
    }
    float _e90 = d2_;
    float _e91 = d1_;
    vec2 _e93 = s1_;
    vec2 _e94 = s2_;
    int _e101 = own;
    return vec3(((_e90 - _e91) / (2.0 * max(distance(_e93, _e94), 1.0))), ((rr_1 >= OP_R) ? -1.0 : float(_e101)), rr_1);
}

float op_edge(uint seed_20, vec2 p_22) {
    vec3 _e2 = op_cell(seed_20, p_22);
    return min(_e2.x, abs((OP_R - _e2.z)));
}

float op_line(uint seed_21, vec2 p_23) {
    vec3 _e2 = op_cell(seed_21, p_23);
    return min(_e2.x, abs((82.6 - _e2.z)));
}

float op_when(ivec2 q_7) {
    bool local_60 = false;
    bool local_61 = false;
    bool local_62 = false;
    if (!((q_7.x < 0))) {
        local_60 = (q_7.y < 0);
    } else {
        local_60 = true;
    }
    bool _e11 = local_60;
    if (!(_e11)) {
        local_61 = (q_7.x >= OP_MAP_SIDE);
    } else {
        local_61 = true;
    }
    bool _e19 = local_61;
    if (!(_e19)) {
        local_62 = (q_7.y >= OP_MAP_SIDE);
    } else {
        local_62 = true;
    }
    bool _e27 = local_62;
    if (_e27) {
        return 99.0;
    }
    int k_49 = ((q_7.y * OP_MAP_SIDE) + q_7.x);
    uint _e39 = md_at(uint((OP_MAP_AT + (k_49 / 4))));
    uint b_16 = ((_e39 >> (8u * uint((k_49 % 4)))) & 255u);
    return ((b_16 == 255u) ? 99.0 : (float(b_16) * 0.012598425));
}

float op_arrive(vec2 p_24) {
    float sum = 0.0;
    float got = 0.0;
    int k_12 = 0;
    vec2 g_8 = ((p_24 + vec2(94.0)) / vec2(2.0));
    ivec2 i_40 = ivec2(floor(g_8));
    vec2 f_18 = (g_8 - floor(g_8));
    int _e54;
    for (;; _e54 = k_12, k_12 = (_e54 + 1)) {
        int _e17 = k_12;
        if ((_e17 < 4)) {
        } else {
            break;
        }
        {
            int _e20 = k_12;
            int _e23 = k_12;
            ivec2 o_10 = ivec2((_e20 & 1), (_e23 >> 1u));
            float w_13 = (((o_10.x == 1) ? f_18.x : (1.0 - f_18.x)) * ((o_10.y == 1) ? f_18.y : (1.0 - f_18.y)));
            float _e45 = op_when((i_40 + o_10));
            if ((_e45 < 90.0)) {
                float _e48 = sum;
                sum = (_e48 + (_e45 * w_13));
                float _e51 = got;
                got = (_e51 + w_13);
            }
        }
    }
    float _e56 = sum;
    float _e57 = got;
    float _e61 = got;
    return ((_e61 > 0.0001) ? (_e56 / max(_e57, 0.0001)) : 99.0);
}

float op_smooth(float a_8, float b_6, float x_8) {
    float u_24 = clamp(((x_8 - a_8) / (b_6 - a_8)), 0.0, 1.0);
    return ((u_24 * u_24) * (3.0 - (2.0 * u_24)));
}

vec4 op_sh_at(uint i_14, float base_3, vec2 p_25) {
    float sd = 0.0;
    float wb = 0.0;
    float wt = 0.0;
    float wm = 0.0;
    int k_13 = 0;
    uint word = 0u;
    bool local_63 = false;
    bool local_64 = false;
    bool local_65 = false;
    vec2 g_9 = ((p_25 + vec2(94.0)) / vec2(2.0));
    ivec2 c_36 = ivec2(floor(g_9));
    vec2 f_19 = (g_9 - floor(g_9));
    int _e131;
    for (;; _e131 = k_13, k_13 = (_e131 + 1)) {
        int _e23 = k_13;
        if ((_e23 < 4)) {
        } else {
            break;
        }
        {
            int _e26 = k_13;
            int _e29 = k_13;
            ivec2 o_11 = ivec2((_e26 & 1), (_e29 >> 1u));
            float w_14 = (((o_11.x == 1) ? f_19.x : (1.0 - f_19.x)) * ((o_11.y == 1) ? f_19.y : (1.0 - f_19.y)));
            ivec2 q_25 = (c_36 + o_11);
            word = 4095u;
            if ((q_25.x >= 0)) {
                local_63 = (q_25.y >= 0);
            } else {
                local_63 = false;
            }
            bool _e62 = local_63;
            if (_e62) {
                local_64 = (q_25.x < OP_MAP_SIDE);
            } else {
                local_64 = false;
            }
            bool _e69 = local_64;
            if (_e69) {
                local_65 = (q_25.y < OP_MAP_SIDE);
            } else {
                local_65 = false;
            }
            bool _e76 = local_65;
            if (_e76) {
                uint _e85 = md_at(uint(((OP_SH_AT + (q_25.y * OP_MAP_SIDE)) + q_25.x)));
                word = _e85;
            }
            uint _e86 = word;
            float e_21 = (float(((_e86 >> 5u) & 127u)) * 0.125);
            uint _e94 = word;
            bool mine = ((_e94 & 31u) == i_14);
            float _e98 = sd;
            sd = (_e98 + (w_14 * (mine ? (OP_CRACK - e_21) : (e_21 + OP_CRACK))));
            if (mine) {
                float _e106 = wb;
                uint _e107 = word;
                wb = (_e106 + (w_14 * ((float(((_e107 >> 12u) & 255u)) * 0.25) - 16.0)));
                float _e119 = wt;
                uint _e120 = word;
                wt = (_e119 + ((w_14 * float((_e120 >> 20u))) * 0.25));
                float _e128 = wm;
                wm = (_e128 + w_14);
            }
        }
    }
    float _e133 = wm;
    float r_19 = (1.0 / max(_e133, 0.001));
    float _e138 = sd;
    float _e139 = wb;
    float _e142 = wt;
    float _e145 = wm;
    return vec4(_e138, (base_3 + (_e139 * r_19)), (base_3 + (_e142 * r_19)), _e145);
}

float op_sh_dist(uint i_15, float base_4, vec3 o_1) {
    vec4 _e4 = op_sh_at(i_15, base_4, o_1.xz);
    return ((_e4.w < 0.02) ? (_e4.x + 1000.0) : max(_e4.x, max((_e4.y - o_1.y), (o_1.y - _e4.z))));
}

float op_shade(int i_16, vec3 rel, vec3 l_1, float ld, vec3 C, float sun_r) {
    bool local_66 = false;
    float t0_ = 0.0;
    float t1_ = 0.0;
    bool local_67 = false;
    int j_1 = 0;
    float worst = 1000.0;
    float at_worst = 0.0;
    float t_4 = 0.0;
    int k_14 = 0;
    float go = 0.0;
    bool local_68 = false;
    bool local_69 = false;
    float half_ = 0.0;
    int k_15 = 0;
    float side = 0.0;
    int at_2 = (OP_SH_POSE + (12 * i_16));
    vec4 _e14 = op_v((4 + (8 * i_16)));
    vec3 ic = (C + _e14.xyz);
    vec4 _e19 = op_v((at_2 + 4));
    vec4 _e22 = op_v((at_2 + 8));
    vec3 pivot = _e19.xyz;
    float base_5 = (pivot.y - 6.0);
    float rh = _e19.w;
    float hh = max(abs((_e22.x - pivot.y)), abs((_e22.y - pivot.y)));
    float rb = ((sqrt(((rh * rh) + (hh * hh))) + (0.6 * sun_r)) + 2.0);
    float s0_1 = clamp(dot((ic - rel), l_1), 0.0, ld);
    vec3 miss_1 = ((rel + (l_1 * s0_1)) - ic);
    if ((dot(miss_1, miss_1) > (rb * rb))) {
        return 0.0;
    }
    vec4 _e57 = op_v(at_2);
    vec4 qc = vec4(-(_e57.xyz), _e57.w);
    vec3 o_12 = (pivot + ((vec3(0.0) + (rel - ic)) + (2.0 * cross(qc.xyz, (cross(qc.xyz, (rel - ic)) + (qc.w * (rel - ic)))))));
    vec3 dv_1 = (l_1 + (2.0 * cross(qc.xyz, (cross(qc.xyz, l_1) + (qc.w * l_1)))));
    if ((dot((rel - ic), (rel - ic)) < (rb * rb))) {
        float _e97 = op_sh_dist(uint(i_16), base_5, o_12);
        local_66 = (_e97 < 2.5);
    } else {
        local_66 = false;
    }
    bool _e101 = local_66;
    if (_e101) {
        return 0.0;
    }
    float m_7 = ((sun_r * min(((s0_1 + rb) / ld), 1.0)) + 1.0);
    t1_ = (ld - 4.0);
    float lo_5 = (_e22.x - m_7);
    float hi_5 = (_e22.y + m_7);
    if ((abs(dv_1.y) > 0.0001)) {
        float ta_3 = ((lo_5 - o_12.y) / dv_1.y);
        float tb_1 = ((hi_5 - o_12.y) / dv_1.y);
        float _e131 = t0_;
        t0_ = max(_e131, min(ta_3, tb_1));
        float _e134 = t1_;
        t1_ = min(_e134, max(ta_3, tb_1));
    } else {
        if (!((o_12.y < lo_5))) {
            local_67 = (o_12.y > hi_5);
        } else {
            local_67 = true;
        }
        bool _e145 = local_67;
        if (_e145) {
            return 0.0;
        }
    }
    vec2 oc = (o_12.xz - pivot.xz);
    float a_25 = dot(dv_1.xz, dv_1.xz);
    float b_17 = dot(oc, dv_1.xz);
    float cc = (dot(oc, oc) - ((rh + m_7) * (rh + m_7)));
    if ((a_25 > 1e-6)) {
        float disc = ((b_17 * b_17) - (a_25 * cc));
        if ((disc < 0.0)) {
            return 0.0;
        }
        float sq_1 = sqrt(disc);
        float _e169 = t0_;
        t0_ = max(_e169, ((-(b_17) - sq_1) / a_25));
        float _e174 = t1_;
        t1_ = min(_e174, ((-(b_17) + sq_1) / a_25));
    } else {
        if ((cc > 0.0)) {
            return 0.0;
        }
    }
    float _e186 = op_f((220 + (2 * i_16)));
    float _e191 = op_f((221 + (2 * i_16)));
    vec2 mine_1 = vec2(_e186, _e191);
    int _e241;
    for (;; _e241 = j_1, j_1 = (_e241 + 1)) {
        int _e195 = j_1;
        if ((_e195 < OP_N)) {
        } else {
            break;
        }
        {
            int _e198 = j_1;
            if ((_e198 == i_16)) {
                continue;
            }
            int _e200 = j_1;
            float _e205 = op_f((220 + (2 * _e200)));
            int _e206 = j_1;
            float _e211 = op_f((221 + (2 * _e206)));
            vec2 other = vec2(_e205, _e211);
            vec2 way = normalize((other - mine_1));
            float gap = (dot((o_12.xz - (0.5 * (mine_1 + other))), way) - 6.5);
            float pace = dot(dv_1.xz, way);
            if ((pace > 1e-5)) {
                float _e227 = t1_;
                t1_ = min(_e227, (-(gap) / pace));
            } else {
                if ((pace < -1e-5)) {
                    float _e233 = t0_;
                    t0_ = max(_e233, (-(gap) / pace));
                } else {
                    if ((gap > 0.0)) {
                        return 0.0;
                    }
                }
            }
        }
    }
    float _e243 = t1_;
    float _e244 = t0_;
    if ((_e243 <= _e244)) {
        return 0.0;
    }
    float _e247 = t1_;
    float _e248 = t0_;
    float least_1 = max(((_e247 - _e248) / 11.0), 0.6);
    float _e256 = t0_;
    at_worst = _e256;
    float _e258 = t0_;
    t_4 = _e258;
    int _e320;
    for (;; _e320 = k_14, k_14 = (_e320 + 1)) {
        int _e262 = k_14;
        if ((_e262 < 13)) {
        } else {
            break;
        }
        {
            float _e268 = t_4;
            vec4 _e271 = op_sh_at(uint(i_16), base_5, (o_12.xz + (dv_1.xz * _e268)));
            float _e274 = t_4;
            float y_1 = (o_12.y + (dv_1.y * _e274));
            go = _e271.x;
            if ((_e271.w >= 0.02)) {
                float sd_1 = max(_e271.x, max((_e271.y - y_1), (y_1 - _e271.z)));
                float _e291 = t_4;
                float wide = (sd_1 / ((((OP_SH_SOFT * sun_r) * _e291) / ld) + 0.4));
                float _e297 = worst;
                if ((wide < _e297)) {
                    worst = wide;
                    float _e299 = t_4;
                    at_worst = _e299;
                }
                go = sd_1;
            }
            float _e300 = worst;
            if (!((_e300 < -1.5))) {
                float _e306 = t_4;
                float _e307 = t1_;
                local_68 = (_e306 >= _e307);
            } else {
                local_68 = true;
            }
            bool _e310 = local_68;
            if (_e310) {
                break;
            }
            float _e311 = t_4;
            float _e312 = go;
            float _e317 = t1_;
            t_4 = min((_e311 + max((0.7 * _e312), least_1)), _e317);
        }
    }
    float _e322 = worst;
    if ((_e322 > -1.5)) {
        float _e327 = worst;
        local_69 = (_e327 < 2.0);
    } else {
        local_69 = false;
    }
    bool _e331 = local_69;
    if (_e331) {
        half_ = (0.5 * least_1);
        int _e373;
        for (;; _e373 = k_15, k_15 = (_e373 + 1)) {
            int _e337 = k_15;
            if ((_e337 < 2)) {
            } else {
                break;
            }
            {
                float mid = at_worst;
                side = -1.0;
                float _e366;
                for (;; _e366 = side, side = (_e366 + 2.0)) {
                    float _e343 = side;
                    if ((_e343 < 1.5)) {
                    } else {
                        break;
                    }
                    {
                        float _e346 = side;
                        float _e347 = half_;
                        float _e350 = t0_;
                        float _e351 = t1_;
                        float u_25 = clamp((mid + (_e346 * _e347)), _e350, _e351);
                        float _e356 = op_sh_dist(uint(i_16), base_5, (o_12 + (dv_1 * u_25)));
                        float wide_1 = (_e356 / ((((OP_SH_SOFT * sun_r) * u_25) / ld) + 0.4));
                        float _e364 = worst;
                        if ((wide_1 < _e364)) {
                            worst = wide_1;
                            at_worst = u_25;
                        }
                    }
                }
                float _e369 = half_;
                half_ = (_e369 * 0.5);
            }
        }
    }
    float _e377 = worst;
    float _e378 = op_smooth(-1.45, 0.35, _e377);
    return (1.0 - _e378);
}

vec4 op_mu(int i_17) {
    uint _e2 = md_at(uint(i_17));
    uint _e7 = md_at(uint((i_17 + 1)));
    uint _e12 = md_at(uint((i_17 + 2)));
    uint _e17 = md_at(uint((i_17 + 3)));
    return vec4(uintBitsToFloat(_e2), uintBitsToFloat(_e7), uintBitsToFloat(_e12), uintBitsToFloat(_e17));
}

float op_mc_rod(vec3 P, vec3 u_7, float ld_1, vec3 a_9, vec3 b_7, float r_5, float sun_r_1, vec2 near) {
    float s_3 = 0.0;
    vec3 v_14 = (b_7 - a_9);
    vec3 w_15 = (P - a_9);
    float aa = dot(u_7, u_7);
    float bb = dot(u_7, v_14);
    float cc_1 = max(dot(v_14, v_14), 0.0001);
    float dd_1 = dot(u_7, w_15);
    float ee = dot(v_14, w_15);
    float den_4 = ((aa * cc_1) - (bb * bb));
    s_3 = ((den_4 < ((0.0001 * aa) * cc_1)) ? 0.0 : clamp((((bb * ee) - (dd_1 * cc_1)) / den_4), 0.0, 1.0));
    float _e34 = s_3;
    float t_15 = clamp(((ee + (_e34 * bb)) / cc_1), 0.0, 1.0);
    s_3 = clamp((((t_15 * bb) - dd_1) / aa), 0.0, 1.0);
    float _e47 = s_3;
    vec3 d_25 = ((w_15 + (u_7 * _e47)) - (v_14 * t_15));
    float sd_2 = (length(d_25) - (0.7 * r_5));
    float _e56 = s_3;
    float reach = (_e56 * ld_1);
    float _e60 = s_3;
    float wide_2 = (sd_2 / (((OP_MC_SOFT * sun_r_1) * _e60) + 0.35));
    float _e67 = op_smooth(-1.0, 1.0, wide_2);
    float _e72 = op_smooth(2.5, 9.0, reach);
    float _e77 = op_smooth(near.x, near.y, (ld_1 - reach));
    return (((1.0 - _e67) * _e72) * _e77);
}

float op_mc_wheel_sd(float rho, float psi, float hub, float inner, float rim, float spokes, float teeth, float phase) {
    float step_ = (6.2831855 / spokes);
    float ds_1 = (abs((fract(((psi / step_) + 0.5)) - 0.5)) * step_);
    float pitch_1 = (6.2831855 / teeth);
    float dt_2 = (abs((fract((((psi + phase) / pitch_1) + 0.5)) - 0.5)) * pitch_1);
    float sd_hub = (rho - hub);
    float sd_rim = max((inner - rho), (rho - rim));
    float sd_spoke = max(((rho * sin(ds_1)) - 1.2), max((hub - rho), (rho - inner)));
    float sd_tooth = max(((rho * sin(dt_2)) - 1.5), max(((rim - 0.5) - rho), ((rho - rim) - 2.0)));
    return min(min(sd_hub, sd_rim), min(sd_spoke, sd_tooth));
}

float op_mc_wheel(vec3 P_1, vec3 l_2, float ld_2, vec3 C_1, int k_16, float sun_r_2) {
    bool local_70 = false;
    float t0_1 = 0.0;
    float t1_1 = 0.0;
    float worst_1 = 1000.0;
    float at_worst_1 = 0.0;
    int j_2 = 0;
    int at_3 = (OP_MC_WHEELS_AT + (16 * k_16));
    vec4 _e10 = op_mu(at_3);
    vec4 _e13 = op_mu((at_3 + 4));
    vec4 _e16 = op_mu((at_3 + 8));
    vec4 _e19 = op_mu((at_3 + 12));
    vec3 c_37 = (C_1 + _e10.xyz);
    float rim_1 = _e10.w;
    vec3 axis = _e13.xyz;
    float half_1 = _e13.w;
    vec3 ex = _e16.xyz;
    vec3 ez = cross(ex, axis);
    float reach_1 = ((rim_1 + 4.0) + (0.6 * sun_r_2));
    float s0_2 = clamp(dot((c_37 - P_1), l_2), 0.0, ld_2);
    vec3 miss_2 = ((P_1 + (l_2 * s0_2)) - c_37);
    if ((dot(miss_2, miss_2) > ((reach_1 + half_1) * (reach_1 + half_1)))) {
        return 0.0;
    }
    vec3 own_1 = (P_1 - c_37);
    float y0_ = dot(own_1, axis);
    if ((abs(y0_) < (half_1 + 3.0))) {
        local_70 = ((dot(own_1, own_1) - (y0_ * y0_)) < ((rim_1 + 4.0) * (rim_1 + 4.0)));
    } else {
        local_70 = false;
    }
    bool _e63 = local_70;
    if (_e63) {
        return 0.0;
    }
    float m_8 = (((0.4 * sun_r_2) * min(((s0_2 + rim_1) / ld_2), 1.0)) + 1.0);
    float na = dot(l_2, axis);
    t1_1 = (ld_2 - 4.0);
    if ((abs(na) > 0.0001)) {
        float ta_4 = ((-((half_1 + m_8)) - y0_) / na);
        float tb_2 = (((half_1 + m_8) - y0_) / na);
        float _e90 = t0_1;
        t0_1 = max(_e90, min(ta_4, tb_2));
        float _e93 = t1_1;
        t1_1 = min(_e93, max(ta_4, tb_2));
    } else {
        if ((abs(y0_) > (half_1 + m_8))) {
            return 0.0;
        }
    }
    float _e100 = t1_1;
    float _e101 = t0_1;
    if ((_e100 <= _e101)) {
        return 0.0;
    }
    float _e106 = t0_1;
    at_worst_1 = _e106;
    int _e156;
    for (;; _e156 = j_2, j_2 = (_e156 + 1)) {
        int _e111 = j_2;
        if ((_e111 < 4)) {
        } else {
            break;
        }
        {
            float _e113 = t0_1;
            int _e114 = j_2;
            float _e120 = t1_1;
            float _e121 = t0_1;
            float t_16 = (_e113 + (((float(_e114) + 0.5) / float(4)) * (_e120 - _e121)));
            vec3 p_38 = (own_1 + (l_2 * t_16));
            float u_26 = dot(p_38, ex);
            float w_16 = dot(p_38, ez);
            uint _e139 = md_at(uint((at_3 + 15)));
            float _e141 = op_mc_wheel_sd(length(vec2(u_26, w_16)), atan(w_16, u_26), _e19.x, _e19.y, rim_1, _e19.z, _e19.w, uintBitsToFloat(_e139));
            float sd_3 = max(_e141, (abs(dot(p_38, axis)) - half_1));
            float wide_3 = (sd_3 / ((((OP_MC_SOFT * sun_r_2) * t_16) / ld_2) + 0.35));
            float _e153 = worst_1;
            if ((wide_3 < _e153)) {
                worst_1 = wide_3;
                at_worst_1 = t_16;
            }
        }
    }
    float _e160 = worst_1;
    float _e161 = op_smooth(-1.0, 1.0, _e160);
    float _e166 = at_worst_1;
    float _e167 = op_smooth(2.5, 9.0, _e166);
    float _e171 = at_worst_1;
    float _e173 = op_smooth(8.0, 26.0, (ld_2 - _e171));
    return (((1.0 - _e161) * _e167) * _e173);
}

float op_machine(vec3 rel_1, vec3 l_3, float ld_3, vec3 C_2, float sun_r_3) {
    float shade = 0.0;
    int i_18 = 0;
    int k_17 = 0;
    vec3 u_27 = (l_3 * ld_3);
    uint _e9 = md_at(13392u);
    int nr = min(int(uintBitsToFloat(_e9)), OP_MC_RODS);
    float fat = (1.0 + (0.2 * sun_r_3));
    int _e68;
    for (;; _e68 = i_18, i_18 = (_e68 + 1)) {
        int _e20 = i_18;
        if ((_e20 < nr)) {
        } else {
            break;
        }
        {
            int _e23 = i_18;
            int at_4 = (13396 + (8 * _e23));
            vec4 _e27 = op_mu(at_4);
            vec4 _e30 = op_mu((at_4 + 4));
            vec3 a_26 = (C_2 + _e27.xyz);
            vec3 b_18 = (C_2 + vec3(_e27.w, _e30.x, _e30.y));
            vec3 half_2 = (0.5 * (b_18 - a_26));
            vec3 off_2 = cross(((a_26 + half_2) - rel_1), l_3);
            float reach_2 = ((length(half_2) + _e30.z) + fat);
            if ((dot(off_2, off_2) > (reach_2 * reach_2))) {
                continue;
            }
            float _e51 = shade;
            int _e60 = i_18;
            float _e64 = op_mc_rod(rel_1, u_27, ld_3, a_26, b_18, _e30.z, sun_r_3, ((_e60 < 5) ? vec2(34.0, 70.0) : vec2(16.0, 40.0)));
            shade = max(_e51, (_e30.w * _e64));
        }
    }
    uint _e71 = md_at(13393u);
    int nw = min(int(uintBitsToFloat(_e71)), 4);
    int _e85;
    for (;; _e85 = k_17, k_17 = (_e85 + 1)) {
        int _e78 = k_17;
        if ((_e78 < nw)) {
        } else {
            break;
        }
        {
            float _e80 = shade;
            int _e81 = k_17;
            float _e82 = op_mc_wheel(rel_1, l_3, ld_3, C_2, _e81, sun_r_3);
            shade = max(_e80, _e82);
        }
    }
    float _e87 = shade;
    float _e92 = op_smooth(230.0, 320.0, ld_3);
    return ((_e87 * OP_MC_DARK) * (1.0 - _e92));
}

bool os_is_cloud(vec3 rel_2, vec3 C_3, vec3 col, vec3 want, float far_2, vec3 n_2, float wy) {
    bool local_71 = false;
    bool local_72 = false;
    bool local_73 = false;
    bool local_74 = false;
    bool local_75 = false;
    bool local_76 = false;
    int i_19 = 0;
    bool local_77 = false;
    bool local_78 = false;
    vec3 grey_1 = vec3(0.3, 0.6, 0.1);
    float lit_2 = dot(want, grey_1);
    if ((lit_2 > 0.3)) {
        local_71 = (far_2 <= 420.0);
    } else {
        local_71 = false;
    }
    bool _e19 = local_71;
    if (_e19) {
        if ((min(col.x, min(col.y, col.z)) > (0.21 * lit_2))) {
            local_73 = ((max(col.x, col.y) - col.z) < (0.3 * dot(col, grey_1)));
        } else {
            local_73 = false;
        }
        bool _e42 = local_73;
        local_72 = !(_e42);
    } else {
        local_72 = false;
    }
    bool _e45 = local_72;
    if (_e45) {
        return false;
    }
    if ((abs(n_2.y) > 0.99)) {
        local_74 = (min(abs(((wy - CLOUD_Y) - 0.33)), abs(((wy - CLOUD_Y) - 4.33))) < 0.2);
    } else {
        local_74 = false;
    }
    bool level = local_74;
    bool square = (max(abs(n_2.x), abs(n_2.z)) > 0.9995);
    float _e76 = op_f(0);
    if (!((_e76 < 1.0))) {
        float _e83 = op_f(2);
        local_75 = (_e83 < 0.5);
    } else {
        local_75 = true;
    }
    bool _e87 = local_75;
    if (!(_e87)) {
        uint _e91 = md_len();
        local_76 = (_e91 < 13385u);
    } else {
        local_76 = true;
    }
    bool _e95 = local_76;
    if (_e95) {
        return true;
    }
    int _e181;
    for (;; _e181 = i_19, i_19 = (_e181 + 1)) {
        int _e99 = i_19;
        if ((_e99 < OP_N)) {
        } else {
            break;
        }
        {
            int _e102 = i_19;
            vec4 _e107 = op_v((4 + (8 * _e102)));
            vec3 off_3 = (rel_2 - (C_3 + _e107.xyz));
            int _e112 = i_19;
            int at_5 = (OP_SH_POSE + (12 * _e112));
            vec4 _e118 = op_v((at_5 + 4));
            vec4 _e121 = op_v((at_5 + 8));
            float hh_1 = (max(abs((_e121.x - _e118.y)), abs((_e121.y - _e118.y))) + 3.0);
            if (!((_e118.w < 1.0))) {
                local_77 = (dot(off_3, off_3) > (((_e118.w + 3.0) * (_e118.w + 3.0)) + (hh_1 * hh_1)));
            } else {
                local_77 = true;
            }
            bool _e151 = local_77;
            if (_e151) {
                continue;
            }
            vec4 _e152 = op_v(at_5);
            vec3 o_13 = ((_e118.xyz + off_3) + (2.0 * cross(-(_e152.xyz), (cross(-(_e152.xyz), off_3) + (_e152.w * off_3)))));
            int _e167 = i_19;
            float _e172 = op_sh_dist(uint(_e167), (_e118.y - 6.0), o_13);
            if ((_e172 < 2.5)) {
                if (!(level)) {
                    local_78 = square;
                } else {
                    local_78 = true;
                }
                bool _e179 = local_78;
                return _e179;
            }
        }
    }
    return true;
}

vec3 op_shoulder(vec3 c_13) {
    vec3 hi_6 = (vec3(0.75) + (0.25 * (vec3(1.0) - exp((-((c_13 - vec3(0.75))) / vec3(0.25))))));
    return mix(c_13, hi_6, greaterThan(c_13, vec3(0.75)));
}

vec2 op_ball(vec3 rd_7, vec3 o_2, float r_6) {
    float b_19 = dot(rd_7, o_2);
    float h_9 = (((b_19 * b_19) - dot(o_2, o_2)) + (r_6 * r_6));
    if ((h_9 < 0.0)) {
        return vec2(1.0, -1.0);
    }
    float s_14 = sqrt(h_9);
    return vec2(max((b_19 - s_14), 0.0), (b_19 + s_14));
}

float os_rise(float t_5, float a_10, float b_8) {
    float d_26 = (b_8 - a_10);
    float u_28 = clamp(((t_5 - a_10) / d_26), 0.0, 1.0);
    return (((((d_26 * u_28) * u_28) * u_28) * (1.0 - (0.5 * u_28))) + max((t_5 - b_8), 0.0));
}

float os_ease(float u_8) {
    float x_11 = clamp(u_8, 0.0, 1.0);
    return (((x_11 * x_11) * x_11) * ((x_11 * ((x_11 * 6.0) - 15.0)) + 10.0));
}

vec3 os_plan(float a0_) {
    float d_27 = ((OS_STUCK - a0_) - 2.4);
    float slow = ((2.4 + d_27) - (OS_TAU * floor((d_27 / OS_TAU))));
    float jam = (slow + 18.849556);
    float first = (3.1415927 * 10.099998);
    float both = (3.1415927 * (10.099998 + OS_DOWN));
    float rest = (OS_TAU - ((jam + first) - (OS_TAU * floor(((jam + first) / OS_TAU)))));
    float width = (OS_TAU / both);
    float keep = ((rest / both) + (width * ceil((((OS_KEEP - (0.5 * width)) - (rest / both)) / width))));
    return vec3(slow, jam, keep);
}

float os_turn(float t_6, float a0_1) {
    vec3 _e2 = os_plan(a0_1);
    if ((t_6 < OS_JAM)) {
        float w1_ = (_e2.x / 16.0);
        float _e10 = os_rise(t_6, OS_GO, 12.0);
        float _e16 = os_rise(t_6, OS_SPIN, OS_FAST);
        return ((w1_ * _e10) + ((OS_PEAK - w1_) * _e16));
    }
    float ua = clamp(((t_6 - OS_JAM) / 10.099998), 0.0, 1.0);
    float ua2_ = (ua * ua);
    float first_1 = (63.460163 * (ua - ((((1.0 - _e2.z) * ua2_) * ua2_) * ((ua2_ - (3.0 * ua)) + 2.5))));
    float ub_1 = clamp(((t_6 - OS_BURST) / OS_DOWN), 0.0, 1.0);
    float ub2_ = (ub_1 * ub_1);
    return ((_e2.y + first_1) + (((_e2.z * OS_PEAK) * OS_DOWN) * (ub_1 - ((ub2_ * ub2_) * ((ub2_ - (3.0 * ub_1)) + 2.5)))));
}

vec3 os_hour(float a_11, float late) {
    float s_15 = cos(a_11);
    float d_28 = smoothstep((0.2 * late), (0.52 + (0.2 * late)), s_15);
    float n_13 = (1.0 - smoothstep(-0.34, 0.07, s_15));
    float k_50 = max((d_28 + n_13), 1.0);
    return vec3((d_28 / k_50), (1.0 - ((d_28 + n_13) / k_50)), (n_13 / k_50));
}

OsSky os_now(float time_4) {
    OsSky o_3 = OsSky(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, vec3(0.0));
    float a0_2 = 0.0;
    bool local_79 = false;
    bool local_80 = false;
    float _e6 = _group_0_binding_4_fs.sun.w;
    o_3.real = _e6;
    float _e8 = o_3.real;
    a0_2 = _e8;
    uint _e10 = md_len();
    if ((_e10 > 458u)) {
        float _e16 = op_f(458);
        local_79 = (_e16 < -0.5);
    } else {
        local_79 = false;
    }
    bool _e20 = local_79;
    if (_e20) {
        float _e23 = o_3.real;
        o_3.a = _e23;
        float _e26 = o_3.real;
        o_3.al = _e26;
        float _e29 = o_3.real;
        vec3 _e31 = os_hour(_e29, 0.0);
        o_3.h = _e31;
        OsSky _e32 = o_3;
        return _e32;
    }
    uint _e33 = md_len();
    if ((_e33 > 458u)) {
        float _e39 = op_f(458);
        local_80 = (_e39 > 0.5);
    } else {
        local_80 = false;
    }
    bool _e43 = local_80;
    if (_e43) {
        float _e45 = op_f(1);
        a0_2 = _e45;
    }
    float _e50 = op_smooth(2.2, 4.8, time_4);
    float _e55 = op_smooth((47.6 - 0.4), (47.6 + 2.2), time_4);
    o_3.take = (_e50 * (1.0 - _e55));
    float _e62 = op_smooth(5.0, 8.5, time_4);
    float _e67 = op_smooth((47.6 - 3.2), (47.6 - 0.2), time_4);
    o_3.wind = (_e62 * (1.0 - _e67));
    float _e71 = a0_2;
    float _e72 = os_turn(time_4, _e71);
    float _e75 = o_3.real;
    o_3.a = (_e75 + _e72);
    float _e79 = o_3.a;
    o_3.al = _e79;
    float _e83 = a0_2;
    float _e84 = os_turn((time_4 - 0.012), _e83);
    o_3.av = ((_e72 - _e84) / 0.012);
    float _e91 = op_smooth(22.9, 24.4, time_4);
    float _e95 = o_3.av;
    float _e99 = op_smooth(0.15, 0.85, (abs(_e95) / OS_PEAK));
    o_3.soft = ((time_4 >= OS_JAM) ? _e99 : _e91);
    float _e104 = o_3.al;
    float up_3 = (0.5 + (0.5 * cos(_e104)));
    vec3 swell_1 = vec3((up_3 * up_3), ((2.0 * up_3) * (1.0 - up_3)), ((1.0 - up_3) * (1.0 - up_3)));
    float _e124 = o_3.al;
    float _e126 = o_3.wind;
    vec3 _e127 = os_hour(_e124, _e126);
    float _e129 = o_3.soft;
    o_3.h = mix(_e127, swell_1, _e129);
    OsSky _e131 = o_3;
    return _e131;
}

vec3 os_land(vec3 h_1) {
    return (((h_1.x * vec3(1.0)) + (h_1.y * vec3(0.4, 0.3, 0.42))) + (h_1.z * vec3(0.125, 0.16, 0.3)));
}

vec3 os_air(vec3 rd_8, OsSky k_18) {
    vec3 zen = vec3(0.0);
    vec3 hor = vec3(0.0);
    vec3 c_14 = vec3(0.0);
    vec3 _e4 = os_hour(k_18.real, 0.0);
    vec4 _e7 = _group_0_binding_4_fs.sky_color;
    vec3 _e10 = srgb_to_linear(clamp(_e7.xyz, vec3(0.0), vec3(1.0)));
    vec4 _e13 = _group_0_binding_4_fs.fog_color;
    vec3 _e16 = srgb_to_linear(clamp(_e13.xyz, vec3(0.0), vec3(1.0)));
    vec3 zd = mix(vec3(0.188, 0.381, 1.0), _e10, _e4.x);
    vec3 hd = mix(vec3(0.45, 0.64, 1.0), _e16, _e4.x);
    vec3 zn = mix(vec3(0.0012, 0.0017, 0.0075), _e10, (_e4.z * 0.7));
    vec3 hn = mix(vec3(0.0075, 0.011, 0.033), _e16, (_e4.z * 0.7));
    zen = (((k_18.h.x * zd) + (k_18.h.y * vec3(0.012, 0.017, 0.085))) + (k_18.h.z * zn));
    hor = (((k_18.h.x * hd) + (k_18.h.y * vec3(0.17, 0.072, 0.115))) + (k_18.h.z * hn));
    vec3 _e77 = zen;
    zen = mix(_e77, vec3(0.045, 0.085, 0.27), (0.45 * k_18.soft));
    vec3 _e86 = hor;
    hor = mix(_e86, vec3(0.18, 0.18, 0.34), (0.45 * k_18.soft));
    vec3 _e95 = hor;
    vec3 _e96 = zen;
    float _e100 = op_smooth(-0.02, 0.5, rd_8.y);
    c_14 = mix(_e95, _e96, pow(_e100, 0.7));
    float s_16 = cos(k_18.al);
    float low_1 = (exp(((-(s_16) * s_16) / (0.13 + (0.25 * k_18.soft)))) * (1.0 - (0.5 * k_18.soft)));
    float side_1 = -(sin(k_18.al));
    float to = max(((rd_8.x * side_1) / max(length(rd_8.xz), 0.001)), 0.0);
    float band = exp((-(max(rd_8.y, 0.0)) / mix(0.07, 0.2, (to * to))));
    vec3 fire = mix(vec3(0.78, 0.13, 0.055), vec3(1.0, 0.43, 0.075), ((to * to) * exp((-(max(rd_8.y, 0.0)) / 0.1))));
    vec3 _e162 = c_14;
    c_14 = mix(_e162, fire, clamp(((low_1 * band) * (0.16 + (((0.8 * to) * to) * to))), 0.0, 0.92));
    vec3 _e175 = c_14;
    float _e179 = op_smooth(-0.35, 0.0, rd_8.y);
    return (_e175 * mix(0.45, 1.0, _e179));
}

vec3 os_at(vec3 rd_9, float a_12) {
    float y_2 = dot(rd_9, vec3(-(sin(a_12)), cos(a_12), 0.0));
    float x_12 = dot(rd_9, vec3(-(cos(a_12)), -(sin(a_12)), 0.0));
    return vec3(atan(x_12, y_2), (rd_9.z / max(y_2, 0.05)), y_2);
}

float os_square(vec3 q_8, float h_2, float w_4, float px_2) {
    float along_1 = clamp(((min((q_8.x + (w_4 * 0.5)), h_2) - max((q_8.x - (w_4 * 0.5)), -(h_2))) / w_4), 0.0, 1.0);
    return (along_1 * clamp((((h_2 - abs(q_8.y)) / px_2) + 0.5), 0.0, 1.0));
}

vec3 os_stars(vec3 rd_10, OsSky k_19, float px_3, float clock) {
    vec3 c_15 = vec3(0.0);
    int i_20 = 0;
    float r_20 = sqrt(max((1.0 - (rd_10.z * rd_10.z)), 0.0001));
    float phi_1 = (atan(rd_10.y, rd_10.x) - k_19.a);
    float len_3 = (sign(k_19.av) * clamp(((abs(k_19.av) * 0.03) - 0.008), 0.0, 0.11));
    float wide_4 = (OS_TAU / 104.0);
    float g_10 = (phi_1 / wide_4);
    int first_2 = int(floor(((g_10 + (min(len_3, 0.0) / wide_4)) - 0.2)));
    int last = int(floor(((g_10 + (max(len_3, 0.0) / wide_4)) + 0.2)));
    float row_1 = floor(((rd_10.z + 1.0) * 28.0));
    float size_2 = max(0.0012, (px_3 * 0.55));
    i_20 = first_2;
    int _e209;
    for (;; _e209 = i_20, i_20 = (_e209 + 1)) {
        int _e63 = i_20;
        if ((_e63 <= last)) {
        } else {
            break;
        }
        {
            int _e65 = i_20;
            int m_9 = (((_e65 % 104) + 104) % 104);
            vec3 cell_1 = vec3(float(m_9), row_1, 7.0);
            float _e75 = fh31_(cell_1);
            if ((_e75 < 0.77)) {
                continue;
            }
            int _e78 = i_20;
            float _e85 = fh31_((cell_1 + vec3(13.0)));
            float at_6 = (((float(_e78) + 0.2) + (0.6 * _e85)) * wide_4);
            float _e95 = fh31_((cell_1 + vec3(29.0)));
            float z_1 = ((((row_1 + 0.15) + (0.7 * _e95)) / 28.0) - 1.0);
            float across = (abs((rd_10.z - z_1)) / r_20);
            if ((across > (size_2 * 1.8))) {
                continue;
            }
            float behind = (((at_6 - phi_1) * ((len_3 >= 0.0) ? 1.0 : -1.0)) * r_20);
            float tail = (abs(len_3) * r_20);
            float miss_3 = max(-(behind), (behind - tail));
            float s_17 = (size_2 * (0.75 + (0.75 * fract((_e75 * 61.0)))));
            float cover = (clamp((((s_17 - across) / px_3) + 0.5), 0.0, 1.0) * clamp((((s_17 - miss_3) / px_3) + 0.5), 0.0, 1.0));
            if ((cover <= 0.0)) {
                continue;
            }
            float fade = (1.0 - ((0.8 * clamp((behind / max(tail, 0.0001)), 0.0, 1.0)) * clamp((tail / (s_17 * 4.0)), 0.0, 1.0)));
            vec3 tint_1 = mix(vec3(0.72, 0.8, 1.0), vec3(1.0, 0.86, 0.66), fract((_e75 * 37.0)));
            float tw_3 = (0.85 + (0.15 * sin(((clock * 2.0) + (_e75 * 90.0)))));
            vec3 _e187 = c_15;
            c_15 = (_e187 + (tint_1 * ((((cover * fade) * tw_3) * (0.1 + (0.95 * pow(fract((_e75 * 17.0)), 3.0)))) / (1.0 + (tail / (s_17 * 18.0))))));
        }
    }
    vec3 _e211 = c_15;
    return _e211;
}

vec3 os_sky(vec3 rd_11, OsSky k_20, float px_4, float clock_1) {
    vec3 c_16 = vec3(0.0);
    vec3 add_2 = vec3(0.0);
    float solid = 0.0;
    vec3 face = vec3(0.0);
    vec3 q_9 = vec3(0.0);
    bool local_81 = false;
    vec3 m_1 = vec3(0.0);
    bool local_82 = false;
    float lit_1 = 0.0;
    uint phase_1 = 0u;
    bool local_83 = false;
    uint lo[8] = uint[8](0u, 0u, 0u, 0u, 0u, 6u, 4u, 2u);
    uint hi[8] = uint[8](8u, 6u, 4u, 2u, 0u, 8u, 8u, 8u);
    bool local_84 = false;
    vec3 _e4 = os_air(rd_11, k_20);
    c_16 = _e4;
    float night = ((k_20.h.z + (0.18 * k_20.h.y)) * (1.0 - (0.25 * k_20.soft)));
    float _e22 = op_smooth(-0.01, 0.14, rd_11.y);
    if (((night * _e22) > 0.004)) {
        vec3 l_6 = vec3(((rd_11.x * cos(k_20.a)) + (rd_11.y * sin(k_20.a))), ((rd_11.y * cos(k_20.a)) - (rd_11.x * sin(k_20.a))), rd_11.z);
        float band_1 = exp(-(pow((dot(l_6, vec3(0.3522082, 0.5534701, -0.7547319)) / 0.17), 2.0)));
        float _e60 = gfbm3_((l_6 * 7.0), 3);
        vec3 _e61 = c_16;
        c_16 = (_e61 + (vec3(0.016, 0.013, 0.033) * (((band_1 * smoothstep(0.42, 0.8, _e60)) * night) * _e22)));
        vec3 _e74 = c_16;
        vec3 _e75 = os_stars(rd_11, k_20, px_4, clock_1);
        c_16 = (_e74 + (_e75 * (night * _e22)));
    }
    float _e90 = op_smooth(-0.07, -0.01, rd_11.y);
    float smear = clamp((abs(k_20.av) / 70.0), (px_4 * 1.4), 0.2);
    float grown = (1.0 + (0.3 * k_20.wind));
    vec3 _e105 = os_at(rd_11, k_20.a);
    q_9 = _e105;
    vec3 _e107 = q_9;
    float _e112 = q_9.z;
    q_9 = vec3((_e107.xy / vec2(grown)), _e112);
    float _e115 = q_9.z;
    if ((_e115 > 0.5)) {
        local_81 = (_e90 > 0.0);
    } else {
        local_81 = false;
    }
    bool _e123 = local_81;
    if (_e123) {
        vec3 _e124 = q_9;
        float _e126 = os_square(_e124, 0.075, smear, px_4);
        vec3 _e127 = q_9;
        float _e129 = os_square(_e127, 0.1125, smear, px_4);
        float ring_1 = (_e129 - _e126);
        vec3 _e131 = q_9;
        float _e133 = os_square(_e131, 0.0375, smear, px_4);
        float _e135 = q_9.x;
        float _e143 = q_9.y;
        float cheb = max(max((abs(_e135) - (smear * 0.5)), 0.0), abs(_e143));
        float halo = (clamp(((0.3 - cheb) / 0.19), 0.0, 1.0) * ((1.0 - _e126) - ring_1));
        float low_2 = exp(-(pow((cos(k_20.a) / 0.46), 2.0)));
        vec3 tone_2 = mix(vec3(1.0), vec3(1.0, 0.66, 0.4), (low_2 * k_20.wind));
        solid = (((_e126 * low_2) * k_20.wind) * _e90);
        vec3 _e184 = q_9;
        float _e186 = os_square(_e184, 0.0375, smear, px_4);
        face = mix(vec3(1.0, 0.56, 0.15), vec3(1.0, 0.9, 0.58), _e186);
        vec3 _e188 = add_2;
        add_2 = (_e188 + ((((((vec3(1.0, 1.0, 0.68) * _e126) + (vec3(0.0, 0.0, 0.17) * _e133)) + (vec3(0.17, 0.165, 0.065) * ring_1)) + (vec3(0.11, 0.105, 0.04) * halo)) * tone_2) * _e90));
    }
    vec3 _e218 = os_at(rd_11, (k_20.a + 3.1415927));
    m_1 = _e218;
    vec3 _e220 = m_1;
    float _e225 = m_1.z;
    m_1 = vec3((_e220.xy / vec2(grown)), _e225);
    float _e228 = m_1.z;
    if ((_e228 > 0.5)) {
        local_82 = (_e90 > 0.0);
    } else {
        local_82 = false;
    }
    bool _e236 = local_82;
    if (_e236) {
        vec3 _e237 = m_1;
        float _e239 = os_square(_e237, 0.05, smear, px_4);
        float _e241 = m_1.x;
        float _e249 = m_1.y;
        float cheb_1 = max(max((abs(_e241) - (smear * 0.5)), 0.0), abs(_e249));
        float halo_1 = (clamp(((0.16 - cheb_1) / 0.11), 0.0, 1.0) * (1.0 - _e239));
        if ((_e239 > 0.0)) {
            float _e263 = m_1.y;
            uint col_5 = uint(clamp(((_e263 + 0.05) / 0.0125), 0.0, 7.0));
            float _e273 = m_1.x;
            uint rw = uint(clamp(((_e273 + 0.05) / 0.0125), 0.0, 7.0));
            lit_1 = OS_MOON_G[min(((OS_MOON[rw] >> (3u * col_5)) & 7u), 5u)];
            uint _e296 = md_len();
            if ((_e296 > 458u)) {
                float _e302 = op_f(458);
                local_83 = (_e302 > 0.5);
            } else {
                local_83 = false;
            }
            bool _e306 = local_83;
            if (_e306) {
                float _e308 = op_f(457);
                phase_1 = (uint((_e308 + 0.5)) % 8u);
            }
            uint _e334 = phase_1;
            uint _e336 = lo[_e334];
            if (!((col_5 < _e336))) {
                uint _e341 = phase_1;
                uint _e343 = hi[_e341];
                local_84 = (col_5 >= _e343);
            } else {
                local_84 = true;
            }
            bool _e346 = local_84;
            if (_e346) {
                lit_1 = 0.055;
            }
            vec3 _e348 = add_2;
            float _e353 = lit_1;
            add_2 = (_e348 + (vec3(1.0, 1.05, 1.18) * ((_e353 * _e239) * _e90)));
        }
        vec3 _e358 = add_2;
        add_2 = (_e358 + (vec3(0.036, 0.055, 0.1) * (halo_1 * _e90)));
    }
    float _e367 = add_2.x;
    float _e369 = add_2.z;
    float _e371 = solid;
    if ((((_e367 + _e369) + _e371) > 0.001)) {
        vec3 _e375 = c_16;
        vec3 _e376 = linear_to_srgb(_e375);
        vec3 _e377 = add_2;
        vec3 _e379 = face;
        float _e380 = solid;
        vec3 _e383 = srgb_to_linear(clamp(mix((_e376 + _e377), _e379, _e380), vec3(0.0), vec3(1.0)));
        c_16 = _e383;
    }
    vec3 _e384 = c_16;
    return _e384;
}

vec3 os_cloud(vec3 h_3, float soft) {
    vec3 c_38 = (((h_3.x * vec3(0.93, 0.95, 0.98)) + (h_3.y * vec3(0.24, 0.11, 0.14))) + (h_3.z * vec3(0.01, 0.013, 0.028)));
    return mix(c_38, vec3(0.4, 0.36, 0.46), (0.5 * soft));
}

vec3 os_relight(vec3 col_1, vec3 n_3, OsSky k_21) {
    vec3 c_17 = vec3(0.0);
    vec3 _e4 = os_land(k_21.h);
    vec3 want_1 = mix(_e4, vec3(0.4, 0.34, 0.44), (0.55 * k_21.soft));
    vec3 _e17 = os_hour(k_21.real, 0.0);
    vec3 _e18 = os_land(_e17);
    vec3 ratio = mix(vec3(1.0), min((want_1 / _e18), vec3(7.0)), k_21.take);
    vec3 up_4 = ((col_1 * ratio) / (vec3(1.0) + (col_1 * max((ratio - vec3(1.0)), vec3(0.0)))));
    c_17 = mix((col_1 * ratio), up_4, greaterThan(ratio, vec3(1.0)));
    vec3 sun_2 = vec3(-(sin(k_21.al)), cos(k_21.al), 0.0);
    vec3 moon = -(sun_2);
    float low_3 = exp(-(pow(((sun_2.y - 0.1) / 0.24), 2.0)));
    vec3 ks = (mix(vec3(0.22, 0.2, 0.15), vec3(1.55, 0.58, 0.16), low_3) * smoothstep(-0.08, 0.1, sun_2.y));
    vec3 km = (vec3(0.2, 0.34, 0.8) * smoothstep(0.0, 0.3, moon.y));
    vec3 lean = vec3(0.0, 0.0, 0.18);
    vec3 key = ((ks * max(dot(n_3, normalize((sun_2 + lean))), 0.0)) + (km * max(dot(n_3, normalize((moon + lean))), 0.0)));
    float on_2 = (k_21.wind * (1.0 - (0.85 * k_21.soft)));
    vec3 _e107 = c_17;
    c_17 = (_e107 * ((vec3(1.0) + (key * on_2)) * (1.0 - (0.16 * on_2))));
    vec3 _e118 = c_17;
    return _e118;
}

float op_dome(vec3 p_26) {
    float hmax = 0.0;
    uint c_18 = 0u;
    vec3 b_20 = floor((p_26 - vec3(0.5)));
    uint _e83;
    for (;; _e83 = c_18, c_18 = (_e83 + 1u)) {
        uint _e9 = c_18;
        if ((_e9 < 8u)) {
        } else {
            break;
        }
        {
            uint _e12 = c_18;
            uint _e16 = c_18;
            uint _e22 = c_18;
            vec3 cell_2 = (b_20 + vec3(float((_e12 & 1u)), float(((_e16 >> 1u) & 1u)), float((_e22 >> 2u))));
            uvec3 q_26 = uvec3(ivec3(cell_2));
            uint _e35 = pcg((q_26.z + 81u));
            uint _e37 = pcg((q_26.y ^ _e35));
            uint _e39 = pcg((q_26.x ^ _e37));
            vec3 jit_4 = ((vec3(float((_e39 & 1023u)), float(((_e39 >> 10u) & 1023u)), float(((_e39 >> 20u) & 1023u))) * 0.00068426196) + vec3(0.15));
            float sz = (0.7 + ((0.55 * float((_e39 >> 22u))) / 1023.0));
            vec3 e_22 = ((cell_2 + jit_4) - p_26);
            float _e70 = hmax;
            hmax = max(_e70, (sz * sqrt(clamp((1.0 - ((dot(e_22, e_22) * 1.7) / (sz * sz))), 0.0, 1.0))));
        }
    }
    float _e85 = hmax;
    return _e85;
}

vec3 op_rot(int k_22, vec3 p_27) {
    if ((k_22 == 0)) {
        return (mat3x3(vec3(-0.0014, 0.9977, -0.0674), vec3(-0.2224, -0.066, -0.9727), vec3(-0.975, 0.0136, 0.222)) * p_27);
    }
    return (mat3x3(vec3(-0.6616, 0.1124, 0.7414), vec3(-0.4826, -0.8205, -0.3063), vec3(0.5739, -0.5605, 0.5971)) * p_27);
}

float op_smin(float a_13, float b_9, float k_23) {
    float h_10 = clamp((0.5 + ((0.5 * (b_9 - a_13)) / k_23)), 0.0, 1.0);
    return (mix(b_9, a_13, h_10) - ((k_23 * h_10) * (1.0 - h_10)));
}

float op_ell(vec3 l_4, vec3 r_7) {
    float k0_ = length((l_4 / r_7));
    float k1_ = length((l_4 / (r_7 * r_7)));
    return ((k0_ * (k0_ - 1.0)) / max(k1_, 1e-5));
}

vec3 op_fire(float t_7) {
    vec3 c_19 = vec3(0.0);
    float _e11 = op_smooth(0.14, 0.4, t_7);
    c_19 = mix(vec3(0.03, 0.012, 0.008), vec3(0.5, 0.045, 0.006), _e11);
    vec3 _e14 = c_19;
    float _e21 = op_smooth(0.4, 0.66, t_7);
    c_19 = mix(_e14, vec3(2.1, 0.4, 0.025), _e21);
    vec3 _e23 = c_19;
    float _e30 = op_smooth(0.66, 0.94, t_7);
    c_19 = mix(_e23, vec3(3.8, 1.55, 0.2), _e30);
    vec3 _e32 = c_19;
    float _e39 = op_smooth(0.94, 1.35, t_7);
    return mix(_e32, vec3(6.0, 4.4, 2.0), _e39);
}

float op_ground(vec3 p_28, vec3 C_4, float pit, vec4 loc) {
    float y_3 = (C_4.y + (pit * (1.0 - smoothstep(76.0, 100.0, length((p_28.xz - C_4.xz))))));
    vec2 e_23 = (p_28.xz - loc.xy);
    float w_17 = ((loc.w * exp((-(dot(e_23, e_23)) * 0.0023809525))) * (1.0 - smoothstep(9.0, 20.0, abs((loc.z - y_3)))));
    return mix(y_3, loc.z, w_17);
}

vec2 op_drum(vec3 rd_12, vec2 c_20, float r_8, float lo_1, float hi_1) {
    float t0_2 = 0.0;
    float t1_2 = 0.0;
    bool local_85 = false;
    float a_27 = max(dot(rd_12.xz, rd_12.xz), 1e-8);
    float b_21 = dot(rd_12.xz, c_20);
    float h_11 = ((b_21 * b_21) - (a_27 * (dot(c_20, c_20) - (r_8 * r_8))));
    if ((h_11 <= 0.0)) {
        return vec2(1.0, -1.0);
    }
    float s_18 = sqrt(h_11);
    t0_2 = ((b_21 - s_18) / a_27);
    t1_2 = ((b_21 + s_18) / a_27);
    if ((abs(rd_12.y) > 1e-5)) {
        float ya_1 = (lo_1 / rd_12.y);
        float yb = (hi_1 / rd_12.y);
        float _e38 = t0_2;
        t0_2 = max(_e38, min(ya_1, yb));
        float _e41 = t1_2;
        t1_2 = min(_e41, max(ya_1, yb));
    } else {
        if (!((lo_1 > 0.0))) {
            local_85 = (hi_1 < 0.0);
        } else {
            local_85 = true;
        }
        bool _e52 = local_85;
        if (_e52) {
            return vec2(1.0, -1.0);
        }
    }
    float _e56 = t0_2;
    float _e59 = t1_2;
    return vec2(max(_e56, 0.0), _e59);
}

OpVol op_none() {
    return OpVol(vec3(0.0), 1.0, 60000.0);
}

OpVol op_join(OpVol a_14, OpVol b_10) {
    OpVol near_1 = OpVol(vec3(0.0), 0.0, 0.0);
    OpVol far_3 = OpVol(vec3(0.0), 0.0, 0.0);
    near_1 = a_14;
    far_3 = b_10;
    if ((b_10.t < a_14.t)) {
        near_1 = b_10;
        far_3 = a_14;
    }
    float _e8 = near_1.tr;
    float wn = (1.0 - _e8);
    float _e12 = near_1.tr;
    float _e14 = far_3.tr;
    float wf = (_e12 * (1.0 - _e14));
    float _e19 = near_1.t;
    float _e21 = far_3.t;
    float _e24 = near_1.t;
    float _e27 = far_3.t;
    float t_17 = (((wn + wf) > 0.0001) ? (((_e24 * wn) + (_e27 * wf)) / max((wn + wf), 0.0001)) : min(_e19, _e21));
    vec3 _e39 = near_1.rgb;
    float _e41 = near_1.tr;
    vec3 _e43 = far_3.rgb;
    float _e47 = near_1.tr;
    float _e49 = far_3.tr;
    return OpVol((_e39 + (_e41 * _e43)), (_e47 * _e49), t_17);
}

OpLight op_light(vec3 C_5, float time_5) {
    OpLight o_4 = OpLight(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, vec3(0.0), 0.0);
    OsSky _e2 = os_now(time_5);
    vec3 h_12 = _e2.h;
    float sx_1 = -(sin(_e2.al));
    float sy_1 = cos(_e2.al);
    float side_2 = ((sy_1 > -0.05) ? 1.0 : -1.0);
    vec3 body = vec3((((sx_1 * side_2) * 0.55) - 0.45), ((abs(sy_1) * 0.55) + 0.3), 0.4);
    o_4.L = normalize(mix(body, vec3(-0.3, 0.9, 0.3), _e2.soft));
    o_4.key = (((h_12.x * vec3(2.1, 1.9, 1.65)) + (h_12.y * vec3(1.35, 0.98, 0.8))) + (h_12.z * vec3(0.38, 0.46, 0.8)));
    o_4.amb = (((h_12.x * vec3(0.44, 0.48, 0.58)) + (h_12.y * vec3(0.18, 0.17, 0.3))) + (h_12.z * vec3(0.06, 0.072, 0.15)));
    vec3 _e79 = o_4.key;
    o_4.key = mix(_e79, vec3(1.3, 1.1, 1.0), (0.55 * _e2.soft));
    vec3 _e90 = o_4.amb;
    o_4.amb = mix(_e90, vec3(0.22, 0.22, 0.34), (0.55 * _e2.soft));
    float _e100 = op_f(151);
    o_4.S = (C_5 + vec3(0.0, 70.0, 0.0));
    float _e110 = op_smooth(35.0, (_e100 - 0.4), time_5);
    vec3 _e113 = o_4.S;
    vec4 _e115 = op_v(4);
    o_4.S = mix(_e113, ((C_5 + _e115.xyz) - vec3(0.0, 17.0, 0.0)), _e110);
    float _e127 = op_smooth(3.6, 7.5, time_5);
    o_4.sun = (_e127 * (1.0 - step(_e100, time_5)));
    float b_22 = (time_5 - _e100);
    float _e135 = op_f(148);
    float _e137 = op_f(149);
    float _e152 = op_f(150);
    o_4.F = (C_5 + vec3(_e135, ((_e137 + 20.0) + (30.0 * (1.0 - exp((-(max(b_22, 0.0)) * 0.5))))), _e152));
    float _e162 = op_smooth(0.0, 0.1, b_22);
    o_4.fire = ((b_22 > 0.0) ? (exp((-(b_22) * 0.9)) * _e162) : 0.0);
    OpLight _e168 = o_4;
    return _e168;
}

float op_level(vec2 xz, vec3 C_6, float pit_1) {
    return (C_6.y + (pit_1 * (1.0 - smoothstep(76.0, 100.0, length((xz - C_6.xz))))));
}

int op_push(int n_4, vec3 rd_13, float tmax, OpCl cl, vec3 C_7, float pit_2) {
    bool local_86 = false;
    if ((n_4 >= OP_CL)) {
        return n_4;
    }
    vec2 _e16 = op_drum(rd_13, cl.a.xz, cl.e.x, cl.e.y, cl.e.z);
    if (!((_e16.y <= _e16.x))) {
        local_86 = (_e16.x >= tmax);
    } else {
        local_86 = true;
    }
    bool _e26 = local_86;
    if (_e26) {
        return n_4;
    }
    op_cl[n_4] = cl;
    float _e36 = op_level(cl.a.xz, C_7, pit_2);
    op_cl[n_4].off = (cl.c.x - _e36);
    float _e41 = op_span.x;
    float _e46 = op_span.y;
    op_span = vec2(min(_e41, _e16.x), max(_e46, _e16.y));
    return (n_4 + 1);
}

OpCl op_make(vec3 at, float R_1, float H_3, float rise, float sR, float sr, float stem, float heat, float den, float sden, float age, float tone_1, float id) {
    OpCl o_5 = OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0);
    float lump = max((R_1 * 0.46), 1.6);
    o_5.a = vec4((at + vec3(0.0, rise, 0.0)), R_1);
    o_5.b = vec4(H_3, sR, sr, stem);
    o_5.c = vec4(at.y, lump, heat, den);
    o_5.d = vec4(age, tone_1, id, sden);
    float wide_5 = max((max((R_1 * ((sr > 0.0) ? 1.5 : 1.0)), (stem * 1.5)) + (lump * 0.9)), ((sr > 0.0) ? ((sR * 1.4) + (sr * 2.0)) : 0.0));
    o_5.e = vec4(wide_5, (at.y - 26.0), max((((at.y + rise) + H_3) + (lump * 0.9)), ((at.y + (sr * 2.0)) + 24.0)), ((1.1 * (1.0 - exp((-(age) / 0.8)))) + (0.14 * age)));
    OpCl _e82 = o_5;
    return _e82;
}

vec2 op_lobes(vec2 dir_1, float id_1) {
    float a_28 = (sin((dot(dir_1, vec2(5.3, 2.9)) + id_1)) * sin((dot(dir_1, vec2(-2.2, 6.1)) + (id_1 * 2.3))));
    float b_23 = (sin((dot(dir_1, vec2(4.6, -3.1)) + (id_1 * 1.7))) * sin((dot(dir_1, vec2(2.0, 4.4)) + (id_1 * 3.1))));
    return vec2(((1.0 + (0.24 * a_28)) + (0.12 * b_23)), max(((1.0 + (0.3 * b_23)) - (0.22 * a_28)), 0.5));
}

vec2 op_cl_shape(OpCl cl_1, vec3 p_29, float gy) {
    float d_6 = 0.0;
    float ds = 100000.0;
    vec3 l_7 = (p_29 - cl_1.a.xyz);
    float R_3 = cl_1.a.w;
    float H_4 = cl_1.b.x;
    float _e11 = op_ell(l_7, vec3(R_3, H_4, R_3));
    d_6 = _e11;
    float stem_1 = cl_1.b.w;
    if ((cl_1.b.z > 0.0)) {
        float a_29 = (cl_1.d.z * 3.1);
        vec3 off_4 = vec3(((cos(a_29) * R_3) * 0.85), (-(H_4) * (0.15 + (0.5 * fract((cl_1.d.z * 0.37))))), ((sin(a_29) * R_3) * 0.85));
        float _e43 = d_6;
        float _e51 = op_smin(_e43, (length((l_7 - off_4)) - (R_3 * 0.58)), (R_3 * 0.3));
        d_6 = _e51;
    }
    if ((stem_1 > 0.0)) {
        float y0_1 = (cl_1.c.x - 7.0);
        float u_29 = clamp(((p_29.y - y0_1) / max((cl_1.a.y - y0_1), 1.0)), 0.0, 1.0);
        float yy = max((y0_1 - p_29.y), (p_29.y - cl_1.a.y));
        float w_18 = (stem_1 * mix(1.5, 0.75, sqrt(u_29)));
        float _e79 = d_6;
        float _e88 = op_smin(_e79, max((length(l_7.xz) - w_18), yy), max((R_3 * 0.45), 1.0));
        d_6 = _e88;
    }
    float sr_1 = cl_1.b.z;
    if ((sr_1 > 0.0)) {
        float rho_1 = max(length(l_7.xz), 0.001);
        vec2 _e104 = op_lobes((l_7.xz / vec2(rho_1)), cl_1.d.z);
        float th_1 = (sr_1 * _e104.y);
        vec2 q_27 = vec2((rho_1 - (cl_1.b.y * _e104.x)), (((p_29.y - gy) - (th_1 * 0.35)) * 1.4));
        ds = ((length(q_27) - th_1) * 0.7);
    }
    float _e124 = d_6;
    float _e125 = ds;
    return vec2(_e124, _e125);
}

vec3 op_tone(float i_21) {
    if ((i_21 < 0.5)) {
        return vec3(0.275, 0.215, 0.148);
    }
    if ((i_21 < 1.5)) {
        return vec3(0.175, 0.162, 0.15);
    }
    if ((i_21 < 2.5)) {
        return vec3(0.055, 0.048, 0.044);
    }
    return vec3(0.15, 0.092, 0.052);
}

vec4 op_billow(vec3 q_10, float t_8) {
    float _e10 = gnoise3_(((q_10 * 0.75) + vec3(0.0, -(t_8), (t_8 * 0.4))));
    vec3 _e12 = op_rot(0, q_10);
    float _e19 = op_dome((_e12 + vec3(((_e10 - 0.5) * 0.9))));
    vec3 _e23 = op_rot(1, (q_10 * 2.4));
    float _e34 = op_dome((_e23 + vec3(0.0, (-(t_8) * 1.6), ((_e10 - 0.5) * 1.2))));
    return vec4((((0.72 * (_e19 - 0.48)) + (0.34 * (_e34 - 0.46))) + (0.75 * (_e10 - 0.5))), (_e19 * (0.4 + (0.6 * _e34))), _e10, _e19);
}

OpVol op_smoke(vec3 rd_14, float tmax_1, int n_5, float jit, OpLight lt, vec3 C_8, float pit_3, vec4 loc_1) {
    OpVol out_ = OpVol(vec3(0.0), 0.0, 0.0);
    float t_9 = 0.0;
    float tw = 0.0;
    float ws = 0.0;
    float tsun = 0.5;
    int li = -1;
    int it = 0;
    bool local_87 = false;
    float gy_1 = 0.0;
    float best = 0.0;
    float bd = 0.0;
    int bi = 0;
    bool bs = false;
    float near_2 = 0.0;
    int i_22 = 0;
    float g = 0.0;
    bool local_88 = false;
    vec3 l_5 = vec3(0.0);
    float d_7 = 0.0;
    float den_1 = 0.0;
    bool local_89 = false;
    vec3 c_21 = vec3(0.0);
    OpVol _e8 = op_none();
    out_ = _e8;
    if ((n_5 == 0)) {
        OpVol _e12 = out_;
        return _e12;
    }
    float _e15 = op_span.y;
    float end_1 = min(_e15, tmax_1);
    float _e19 = op_span.x;
    t_9 = (_e19 + (jit * 2.0));
    int _e666;
    for (;; _e666 = it, it = (_e666 + 1)) {
        int _e34 = it;
        if ((_e34 < 72)) {
        } else {
            break;
        }
        {
            float _e37 = t_9;
            if (!((_e37 >= end_1))) {
                float _e43 = out_.tr;
                local_87 = (_e43 < 0.05);
            } else {
                local_87 = true;
            }
            bool _e47 = local_87;
            if (_e47) {
                break;
            }
            float _e48 = t_9;
            vec3 p_39 = (rd_14 * _e48);
            float _e51 = op_level(p_39.xz, C_8, pit_3);
            vec2 le = (p_39.xz - loc_1.xy);
            float lw = (loc_1.w * exp((-(dot(le, le)) * 0.0023809525)));
            gy_1 = _e51;
            best = 1000000.0;
            bd = 0.0;
            bi = -1;
            bs = false;
            near_2 = 1000000.0;
            i_22 = 0;
            int _e162;
            for (;; _e162 = i_22, i_22 = (_e162 + 1)) {
                int _e75 = i_22;
                if ((_e75 < n_5)) {
                } else {
                    break;
                }
                {
                    int _e78 = i_22;
                    OpCl cl_3 = op_cl[_e78];
                    float off_5 = max((length((p_39.xz - cl_3.a.xz)) - cl_3.e.x), max((p_39.y - cl_3.e.z), (cl_3.e.y - p_39.y)));
                    if ((off_5 > 0.0)) {
                        float _e101 = near_2;
                        near_2 = min(_e101, (off_5 + 0.5));
                        continue;
                    }
                    vec2 ce = (p_39.xz - cl_3.a.xz);
                    g = (_e51 + (cl_3.off * exp((-(dot(ce, ce)) * 0.0004))));
                    float _e118 = g;
                    float _e121 = g;
                    g = mix(_e118, loc_1.z, (lw * (1.0 - smoothstep(9.0, 20.0, abs((loc_1.z - _e121))))));
                    float _e131 = g;
                    vec2 _e132 = op_cl_shape(cl_3, p_39, _e131);
                    float m_10 = (cl_3.c.y * 0.75);
                    float _e139 = best;
                    if (((_e132.x - m_10) < _e139)) {
                        best = (_e132.x - m_10);
                        bd = _e132.x;
                        int _e144 = i_22;
                        bi = _e144;
                        bs = false;
                        float _e146 = g;
                        gy_1 = _e146;
                    }
                    float ms = (cl_3.b.z * 0.7);
                    float _e153 = best;
                    if (((_e132.y - ms) < _e153)) {
                        best = (_e132.y - ms);
                        bd = _e132.y;
                        int _e158 = i_22;
                        bi = _e158;
                        bs = true;
                        float _e160 = g;
                        gy_1 = _e160;
                    }
                }
            }
            int _e164 = bi;
            if (!((_e164 < 0))) {
                float _e170 = best;
                local_88 = (_e170 > 0.0);
            } else {
                local_88 = true;
            }
            bool _e174 = local_88;
            if (_e174) {
                float _e175 = t_9;
                float _e176 = near_2;
                float _e177 = best;
                float _e181 = t_9;
                t_9 = (_e175 + max((min(_e176, _e177) * 0.85), (1.0 + (_e181 * 0.003))));
                continue;
            }
            int _e189 = bi;
            OpCl cl_4 = op_cl[_e189];
            float age_2 = cl_4.d.x;
            bool _e202 = bs;
            float lump_1 = (_e202 ? max((cl_4.b.z * 0.9), 1.6) : cl_4.c.y);
            l_5 = (p_39 - cl_4.a.xyz);
            bool _e208 = bs;
            if (_e208) {
                vec3 _e209 = l_5;
                vec3 _e211 = l_5;
                vec2 dir_3 = (_e209.xz / vec2(max(length(_e211.xz), 0.001)));
                vec2 out_r = (dir_3 * min((age_2 * 5.0), (cl_4.b.y * 0.25)));
                float _e227 = l_5.x;
                float _e231 = gy_1;
                float _e237 = l_5.z;
                l_5 = vec3((_e227 - out_r.x), ((p_39.y - _e231) - (age_2 * 2.5)), (_e237 - out_r.y));
            }
            vec3 _e241 = l_5;
            vec3 q_28 = ((_e241 / vec3(lump_1)) + vec3(cl_4.d.z, ((cl_4.d.z * 1.7) - (cl_4.e.w * 0.8)), (cl_4.d.z * 0.6)));
            vec4 _e263 = op_billow(q_28, (age_2 * 0.25));
            float _e264 = bd;
            d_7 = (_e264 - (lump_1 * _e263.x));
            float _e273 = t_9;
            float st = max(max((lump_1 * 0.2), 1.0), (_e273 * 0.0052));
            float _e277 = d_7;
            if ((_e277 > (lump_1 * 0.18))) {
                float _e281 = t_9;
                float _e282 = d_7;
                t_9 = (_e281 + max((_e282 * 0.45), (st * 0.55)));
                continue;
            }
            vec3 _e292 = op_rot(0, (q_28 * 6.5));
            float _e300 = gnoise3_((_e292 + vec3(0.0, (-(age_2) * 1.1), 0.0)));
            float _e301 = d_7;
            d_7 = (_e301 - ((lump_1 * 0.12) * (_e300 - 0.5)));
            float _e308 = d_7;
            float _e313 = op_smooth(3.0, 8.0, age_2);
            float _e316 = op_smooth(0.5, 2.5, age_2);
            d_7 = (_e308 + ((lump_1 * 0.65) * max(_e313, ((cl_4.b.w <= 0.0) ? _e316 : 0.0))));
            float _e328 = op_smooth(2.0, 7.0, age_2);
            float edge_2 = (lump_1 * (0.04 + (0.22 * _e328)));
            float _e334 = d_7;
            bool _e342 = bs;
            float _e345 = t_9;
            den_1 = ((clamp((-(_e334) / edge_2), 0.0, 1.0) * (_e342 ? cl_4.d.w : cl_4.c.w)) * smoothstep(4.0, 34.0, _e345));
            float _e351 = den_1;
            float _e353 = gy_1;
            den_1 = (_e351 * clamp((((p_39.y - _e353) + 7.0) * 0.25), 0.0, 1.0));
            float _e361 = den_1;
            if ((_e361 > 0.004)) {
                float _e365 = out_.tr;
                if (!((_e365 > 0.3))) {
                    int _e371 = li;
                    int _e372 = bi;
                    local_89 = (_e371 != _e372);
                } else {
                    local_89 = true;
                }
                bool _e375 = local_89;
                if (_e375) {
                    int _e376 = bi;
                    li = _e376;
                    float kk = (lump_1 * 0.42);
                    float _e382 = gy_1;
                    vec2 _e383 = op_cl_shape(cl_4, (p_39 + (lt.L * kk)), _e382);
                    vec3 _e389 = op_rot(0, (q_28 + (lt.L * (kk / lump_1))));
                    float _e397 = op_dome((_e389 + vec3(((_e263.z - 0.5) * 0.9))));
                    bool _e400 = bs;
                    float _e408 = bd;
                    float face_1 = (((_e400 ? _e383.y : _e383.x) - ((lump_1 * 0.72) * (_e397 - 0.48))) - (_e408 - ((lump_1 * 0.72) * (_e263.w - 0.48))));
                    float _e422 = gy_1;
                    vec2 _e423 = op_cl_shape(cl_4, (p_39 + (lt.L * (lump_1 * 1.7))), _e422);
                    bool _e426 = bs;
                    float bulk = clamp(((-((_e426 ? _e423.y : _e423.x)) / (lump_1 * 0.9)) + 0.15), 0.0, 1.0);
                    tsun = (clamp((0.22 + (face_1 / (lump_1 * 0.3))), 0.0, 1.0) * (1.0 - (0.85 * bulk)));
                }
                float _e446 = bd;
                float deep = clamp((-(_e446) / (lump_1 * 1.5)), 0.0, 1.0);
                float ao = ((0.14 + (0.86 * _e263.y)) * (1.0 - (0.45 * deep)));
                float _e463 = gy_1;
                float _e467 = gy_1;
                float hy = clamp(((p_39.y - _e463) / max(((cl_4.a.y - _e467) + cl_4.b.x), 4.0)), 0.0, 1.0);
                vec3 _e478 = op_tone(cl_4.d.y);
                vec3 alb = (_e478 * (0.84 + (0.34 * _e300)));
                float _e494 = tsun;
                c_21 = (alb * (((lt.amb * (0.3 + (0.7 * hy))) * (0.35 + ao)) + ((lt.key * _e494) * (0.3 + (0.7 * ao)))));
                vec3 nrm_1 = normalize((p_39 - vec3(cl_4.a.x, (cl_4.a.y - (cl_4.b.x * 0.4)), cl_4.a.z)));
                vec3 ts = (lt.S - p_39);
                float ds2_ = dot(ts, ts);
                vec3 _e521 = c_21;
                c_21 = (_e521 + (((alb * vec3(1.7, 1.05, 0.5)) * ((lt.sun * clamp((0.25 + ((0.85 * dot(nrm_1, ts)) / sqrt(ds2_))), 0.0, 1.0)) * (7000.0 / (ds2_ + 5000.0)))) * (0.35 + ao)));
                if ((lt.fire > 0.002)) {
                    vec3 tf_1 = (lt.F - p_39);
                    float df2_ = dot(tf_1, tf_1);
                    vec3 _e553 = c_21;
                    c_21 = (_e553 + (((alb * vec3(9.0, 3.3, 0.8)) * ((lt.fire * clamp((0.3 + ((0.8 * dot(nrm_1, tf_1)) / sqrt(df2_))), 0.0, 1.0)) * (2600.0 / (df2_ + 1800.0)))) * (0.35 + ao)));
                }
                if ((cl_4.c.z > 0.03)) {
                    float heat_1 = ((cl_4.c.z * (((1.72 - (1.55 * _e263.y)) + (0.45 * deep)) + (0.5 * (_e300 - 0.5)))) * (1.0 - (0.5 * hy)));
                    vec3 _e604 = c_21;
                    vec3 _e605 = op_fire(heat_1);
                    c_21 = mix(_e604, _e605, clamp(((heat_1 - 0.16) * 2.4), 0.0, 1.0));
                }
                float _e612 = den_1;
                float _e616 = out_.tr;
                float a_30 = (1.0 - exp((((-(_e612) * st) * (1.0 + (1.4 * (1.0 - _e616)))) * 0.95)));
                vec3 _e630 = out_.rgb;
                float _e632 = out_.tr;
                vec3 _e634 = c_21;
                out_.rgb = (_e630 + ((_e632 * a_30) * _e634));
                float _e637 = tw;
                float _e639 = out_.tr;
                float _e641 = t_9;
                tw = (_e637 + ((_e639 * a_30) * _e641));
                float _e644 = ws;
                float _e646 = out_.tr;
                ws = (_e644 + (_e646 * a_30));
                float _e650 = out_.tr;
                out_.tr = (_e650 * (1.0 - a_30));
            }
            float _e654 = t_9;
            float _e656 = out_.tr;
            t_9 = (_e654 + (st * (1.0 + (1.4 * (1.0 - _e656)))));
        }
    }
    float _e668 = ws;
    if ((_e668 > 0.0)) {
        float _e672 = tw;
        float _e673 = ws;
        out_.t = (_e672 / _e673);
    }
    OpVol _e675 = out_;
    return _e675;
}

int op_gather(vec3 rd_15, float tmax_2, vec3 C_9, float pit_4, float time_6, uint seed_22, bool have) {
    int n_6 = 0;
    bool local_90 = false;
    int i_23 = 1;
    bool local_91 = false;
    bool local_92 = false;
    int e = 0;
    bool local_93 = false;
    OpCl cl_2 = OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0);
    bool local_94 = false;
    bool local_95 = false;
    bool local_96 = false;
    bool local_97 = false;
    bool local_98 = false;
    int k_24 = 0;
    bool local_99 = false;
    op_span = vec2(1000000000.0, -1.0);
    if (have) {
        local_90 = (time_6 > 28.0);
    } else {
        local_90 = false;
    }
    bool _e18 = local_90;
    if (_e18) {
        uint _e20 = op_skip(0);
        int _e235;
        for (;; _e235 = i_23, i_23 = (_e235 + 1)) {
            int _e23 = i_23;
            if ((_e23 < OP_N)) {
            } else {
                break;
            }
            {
                int _e26 = i_23;
                if ((((_e20 >> uint(_e26)) & 1u) != 0u)) {
                    continue;
                }
                int _e33 = i_23;
                vec4 _e38 = op_v((148 + (4 * _e33)));
                float tau_2 = (time_6 - _e38.w);
                if (!((tau_2 <= 0.0))) {
                    local_91 = (tau_2 > 8.5);
                } else {
                    local_91 = true;
                }
                bool _e49 = local_91;
                if (_e49) {
                    continue;
                }
                int _e50 = i_23;
                float _e54 = op_h(seed_22, ivec2(_e50, 1), 90u);
                int _e55 = i_23;
                float _e59 = op_h(seed_22, ivec2(_e55, 2), 90u);
                int _e60 = i_23;
                float _e64 = op_h(seed_22, ivec2(_e60, 3), 90u);
                int _e65 = i_23;
                float _e69 = op_h(seed_22, ivec2(_e65, 4), 90u);
                int _e70 = i_23;
                bool inner_2 = (_e70 <= 6);
                float size_3 = ((inner_2 ? 1.12 : 1.0) * (0.62 + (0.68 * _e54)));
                float _e83 = op_smooth(0.35, 0.65, _e59);
                float swell_2 = (1.0 - exp((-(tau_2) * 3.2)));
                float R_4 = (size_3 * ((3.5 + (mix(8.0, 9.0, _e83) * swell_2)) + (1.5 * sqrt(tau_2))));
                float rise_2 = (size_3 * ((0.0 + (mix(3.0, 19.0, _e83) * (1.0 - exp((-(tau_2) * 1.4))))) + (1.1 * tau_2)));
                vec2 out_xz = ((normalize((_e38.xz + vec2(0.001, 0.0))) * (1.0 + (11.0 * _e64))) * (1.0 - exp(-(tau_2))));
                vec3 at_7 = ((C_9 + _e38.xyz) + vec3(out_xz.x, 0.0, out_xz.y));
                float sR_1 = (size_3 * ((6.0 + (mix(38.0, 20.0, _e83) * (1.0 - exp((-(tau_2) * 1.3))))) + (2.2 * tau_2)));
                float sr_2 = (size_3 * (2.4 + (mix(4.2, 2.6, _e83) * (1.0 - exp((-(tau_2) * 2.4))))));
                if (!(inner_2)) {
                    local_92 = (_e69 > 0.5);
                } else {
                    local_92 = true;
                }
                bool burns = local_92;
                float heat_2 = (burns ? ((inner_2 ? 1.2 : 0.95) * exp((-(tau_2) * 1.6))) : 0.0);
                float _e189 = op_smooth(2.2, (7.5 + _e64), tau_2);
                float left = (1.0 - _e189);
                float _e196 = op_smooth(0.0, 0.1, tau_2);
                float den_5 = (((left * left) * left) * _e196);
                float _e200 = op_smooth(1.0, 4.6, tau_2);
                float sleft = (1.0 - _e200);
                float _e206 = op_smooth(0.0, 0.15, tau_2);
                float sden_1 = (((sleft * sleft) * _e206) * 0.5);
                float tone_3 = ((_e69 < 0.34) ? 1.0 : ((_e64 > 0.5) ? 3.0 : 0.0));
                int _e219 = n_6;
                int _e228 = i_23;
                OpCl _e232 = op_make(at_7, R_4, (R_4 * mix(0.55, 0.95, _e83)), rise_2, sR_1, sr_2, (R_4 * mix(0.55, 0.66, _e83)), heat_2, den_5, sden_1, tau_2, tone_3, (float(_e228) * 7.31));
                int _e233 = op_push(_e219, rd_15, tmax_2, _e232, C_9, pit_4);
                n_6 = _e233;
            }
        }
    }
    float _e238 = op_f(256);
    int events = int(clamp(_e238, 0.0, 40.0));
    e = (events - 1);
    int _e525;
    for (;; _e525 = e, e = (_e525 - 1)) {
        int _e246 = e;
        if ((_e246 >= 0)) {
        } else {
            break;
        }
        {
            int _e249 = e;
            int at_8 = (257 + (5 * _e249));
            float _e254 = op_f(at_8);
            float tau_3 = (time_6 - _e254);
            if (!((tau_3 <= 0.0))) {
                local_93 = (tau_3 > 2.6);
            } else {
                local_93 = true;
            }
            bool _e264 = local_93;
            if (_e264) {
                continue;
            }
            float _e267 = op_f((at_8 + 1));
            float _e270 = op_f((at_8 + 2));
            float _e273 = op_f((at_8 + 3));
            vec3 O_2 = (C_9 + vec3(_e267, _e270, _e273));
            float _e278 = op_f((at_8 + 4));
            int kind_1 = int((_e278 + 0.5));
            float _e282 = op_f(at_8);
            float _e287 = op_f((at_8 + 1));
            float _e293 = fh21_(vec2((_e282 * 91.0), ((_e287 * 3.0) + float(kind_1))));
            float id_3 = (_e293 * 40.0);
            float size_4 = (0.8 + (0.4 * _e293));
            float f1_ = (1.0 - exp((-(tau_3) * 4.0)));
            float f2_ = (1.0 - exp((-(tau_3) * 2.0)));
            float _e314 = op_smooth(0.7, 2.55, tau_3);
            float left_1 = (1.0 - _e314);
            float _e321 = op_smooth(0.0, 0.08, tau_3);
            float den_6 = (((left_1 * left_1) * left_1) * _e321);
            cl_2 = OpCl(vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0);
            if ((kind_1 >= 1)) {
                local_94 = (kind_1 <= 3);
            } else {
                local_94 = false;
            }
            bool _e332 = local_94;
            if (_e332) {
                float big_1 = ((kind_1 != 1) ? 1.0 : 0.55);
                float R_5 = ((size_4 * big_1) * ((1.1 + (2.6 * f1_)) + (0.9 * tau_3)));
                OpCl _e372 = op_make(O_2, R_5, (R_5 * 0.7), (1.6 * tau_3), 0.0, 0.0, 0.0, ((kind_1 != 1) ? (1.1 * exp((-(tau_3) * 4.5))) : 0.0), (den_6 * ((kind_1 != 1) ? 0.42 : 0.25)), 0.0, tau_3, 1.0, id_3);
                cl_2 = _e372;
                cl_2.c.y = (R_5 * 0.8);
                float _e379 = cl_2.e.x;
                cl_2.e.x = (_e379 + (R_5 * 0.3));
                float _e385 = cl_2.e.z;
                cl_2.e.z = (_e385 + (R_5 * 0.3));
            } else {
                if ((kind_1 == 0)) {
                    float R_6 = ((3.0 + (3.0 * f1_)) + tau_3);
                    OpCl _e417 = op_make(O_2, R_6, (R_6 * 0.7), (1.0 + (3.0 * f2_)), (13.0 + (24.0 * f2_)), (2.6 + (3.2 * f1_)), 0.0, 0.0, (den_6 * 0.4), (den_6 * 0.65), tau_3, 3.0, id_3);
                    cl_2 = _e417;
                } else {
                    if ((kind_1 == 7)) {
                        float R_7 = (size_4 * ((4.0 + (8.0 * f1_)) + (1.5 * tau_3)));
                        OpCl _e455 = op_make(O_2, R_7, (R_7 * 1.05), (size_4 * ((3.0 + (17.0 * f2_)) - ((1.6 * tau_3) * tau_3))), (size_4 * (5.0 + (17.0 * f2_))), (size_4 * (2.4 + (3.4 * f1_))), (R_7 * 0.7), 0.0, den_6, (den_6 * 0.85), tau_3, 3.0, id_3);
                        cl_2 = _e455;
                    } else {
                        float big_2 = (((kind_1 == 4) ? 1.15 : ((kind_1 == 5) ? 0.9 : 0.75)) * size_4);
                        float R_8 = (big_2 * ((3.5 + (6.0 * f1_)) + (1.4 * tau_3)));
                        float wide_6 = ((kind_1 == 5) ? 1.35 : 1.0);
                        OpCl _e520 = op_make(O_2, R_8, (R_8 * ((kind_1 == 5) ? 0.55 : 0.8)), (big_2 * (2.0 + (6.0 * f2_))), ((big_2 * wide_6) * (5.0 + (17.0 * f2_))), (big_2 * (2.4 + (3.0 * f1_))), (R_8 * 0.45), ((kind_1 == 4) ? (0.8 * exp((-(tau_3) * 4.0))) : 0.0), den_6, (den_6 * 0.75), tau_3, ((kind_1 == 6) ? 1.0 : 0.0), id_3);
                        cl_2 = _e520;
                    }
                }
            }
            int _e521 = n_6;
            OpCl _e522 = cl_2;
            int _e523 = op_push(_e521, rd_15, tmax_2, _e522, C_9, pit_4);
            n_6 = _e523;
        }
    }
    if (have) {
        float _e530 = op_f(2);
        local_95 = (_e530 > 0.5);
    } else {
        local_95 = false;
    }
    bool _e534 = local_95;
    if (_e534) {
        local_96 = (time_6 > 2.0);
    } else {
        local_96 = false;
    }
    bool _e540 = local_96;
    if (_e540) {
        local_97 = (time_6 < 8.0);
    } else {
        local_97 = false;
    }
    bool _e546 = local_97;
    if (_e546) {
        uint _e549 = md_len();
        local_98 = (_e549 >= 832u);
    } else {
        local_98 = false;
    }
    bool _e553 = local_98;
    if (_e553) {
        float _e555 = op_f(OP_PUFF_AT);
        int puffs = int(clamp(_e555, 0.0, 64.0));
        k_24 = (puffs - 1);
        int _e665;
        for (;; _e665 = k_24, k_24 = (_e665 - 1)) {
            int _e563 = k_24;
            if ((_e563 >= 0)) {
            } else {
                break;
            }
            {
                int _e567 = k_24;
                int at_9 = (509 + (5 * _e567));
                float _e571 = op_f(at_9);
                float tau_4 = (time_6 - _e571);
                if (!((tau_4 <= 0.0))) {
                    local_99 = (tau_4 > 1.5);
                } else {
                    local_99 = true;
                }
                bool _e581 = local_99;
                if (_e581) {
                    continue;
                }
                float _e584 = op_f((at_9 + 1));
                float _e587 = op_f((at_9 + 2));
                float _e590 = op_f((at_9 + 3));
                vec3 O_3 = (C_9 + vec3(_e584, _e587, _e590));
                float _e595 = op_f((at_9 + 4));
                float f1_1 = (1.0 - exp((-(tau_4) * 5.0)));
                float R_9 = (_e595 * ((0.7 + (1.5 * f1_1)) + (0.5 * tau_4)));
                float _e612 = op_smooth(0.35, 1.5, tau_4);
                float left_2 = (1.0 - _e612);
                float _e618 = op_smooth(0.0, 0.07, tau_4);
                float den_7 = (((left_2 * left_2) * _e618) * 0.4);
                int _e649 = k_24;
                int _e657 = k_24;
                OpCl _e661 = op_make(O_3, R_9, (R_9 * 0.7), (_e595 * (0.3 + (2.4 * (1.0 - exp((-(tau_4) * 2.4)))))), (_e595 * (1.0 + (3.0 * f1_1))), (_e595 * (0.6 + (0.7 * f1_1))), 0.0, 0.0, den_7, (den_7 * 0.7), tau_4, (((_e649 & 1) == 0) ? 0.0 : 3.0), (float(_e657) * 3.7));
                int _e662 = n_6;
                int _e663 = op_push(_e662, rd_15, tmax_2, _e661, C_9, pit_4);
                n_6 = _e663;
            }
        }
    }
    int _e667 = n_6;
    return _e667;
}

void op_puff(inout OpBig g_1, int i_24, vec3 c_22, float r_9, float sq, vec3 foot, float stalk) {
    switch(i_24) {
        case 0: {
            op_pc0_ = vec4(c_22, r_9);
            op_pf0_ = vec4(foot, stalk);
            op_ps0_ = sq;
            break;
        }
        case 1: {
            op_pc1_ = vec4(c_22, r_9);
            op_pf1_ = vec4(foot, stalk);
            op_ps1_ = sq;
            break;
        }
        case 2: {
            op_pc2_ = vec4(c_22, r_9);
            op_pf2_ = vec4(foot, stalk);
            op_ps2_ = sq;
            break;
        }
        case 3: {
            op_pc3_ = vec4(c_22, r_9);
            op_pf3_ = vec4(foot, stalk);
            op_ps3_ = sq;
            break;
        }
        case 4: {
            op_pc4_ = vec4(c_22, r_9);
            op_pf4_ = vec4(foot, stalk);
            op_ps4_ = sq;
            break;
        }
        case 5: {
            op_pc5_ = vec4(c_22, r_9);
            op_pf5_ = vec4(foot, stalk);
            op_ps5_ = sq;
            break;
        }
        case 6: {
            op_pc6_ = vec4(c_22, r_9);
            op_pf6_ = vec4(foot, stalk);
            op_ps6_ = sq;
            break;
        }
        case 7: {
            op_pc7_ = vec4(c_22, r_9);
            op_pf7_ = vec4(foot, stalk);
            op_ps7_ = sq;
            break;
        }
        case 8: {
            op_pc8_ = vec4(c_22, r_9);
            op_pf8_ = vec4(foot, stalk);
            op_ps8_ = sq;
            break;
        }
        case 9: {
            op_pc9_ = vec4(c_22, r_9);
            op_pf9_ = vec4(foot, stalk);
            op_ps9_ = sq;
            break;
        }
        case 10: {
            op_pc10_ = vec4(c_22, r_9);
            op_pf10_ = vec4(foot, stalk);
            op_ps10_ = sq;
            break;
        }
        case 11: {
            op_pc11_ = vec4(c_22, r_9);
            op_pf11_ = vec4(foot, stalk);
            op_ps11_ = sq;
            break;
        }
        case 12: {
            op_pc12_ = vec4(c_22, r_9);
            op_pf12_ = vec4(foot, stalk);
            op_ps12_ = sq;
            break;
        }
        case 13: {
            op_pc13_ = vec4(c_22, r_9);
            op_pf13_ = vec4(foot, stalk);
            op_ps13_ = sq;
            break;
        }
        default: {
            break;
        }
    }
    if ((r_9 >= 0.5)) {
        float _e81 = g_1.wide;
        vec3 _e84 = g_1.F;
        g_1.wide = max(_e81, (length((c_22.xz - _e84.xz)) + r_9));
        float _e92 = g_1.top;
        g_1.top = max(_e92, (c_22.y + (r_9 * sq)));
        return;
    } else {
        return;
    }
}

vec3 op_way(float a_15) {
    return vec3(cos(a_15), 0.0, sin(a_15));
}

OpBig op_big(vec3 C_10, float time_7, uint seed_23) {
    OpBig g_2 = OpBig(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    float front = 0.0;
    float turn_r0 = 0.62, turn_r1 = 2.75, turn_r2 = -1.7;
    int k_25 = 0;
    float pa_r0 = 0.0, pa_r1 = 0.0, pa_r2 = 0.0, pa_r3 = 0.0;
    float ph_r0 = 70.0, ph_r1 = 30.0, ph_r2 = 40.0, ph_r3 = 54.0;
    float pr_r0 = 0.42, pr_r1 = 1.9, pr_r2 = 1.2, pr_r3 = 0.8;
    float pw_r0 = 0.45, pw_r1 = 0.0, pw_r2 = 0.22, pw_r3 = 0.1;
    int k_26 = 0;
    float ba_r0 = 0.0, ba_r1 = 0.0, ba_r2 = 0.0;
    float bw_r0 = 1.9, bw_r1 = 2.9, bw_r2 = 4.2;
    int k_27 = 0;
    float _e5 = op_f(151);
    float b_24 = (time_7 - _e5);
    g_2.b = b_24;
    g_2.O = C_10;
    float _e10 = op_f(148);
    float _e12 = op_f(149);
    float _e14 = op_f(150);
    vec3 F = (C_10 + vec3(_e10, _e12, _e14));
    g_2.F = F;
    g_2.wide = 0.0;
    g_2.top = F.y;
    vec3 up_5 = vec3(0.0, 1.0, 0.0);
    float grow = (1.0 - exp((-(b_24) * 2.6)));
    vec4 _e35 = _group_0_binding_4_fs.mod_params[3];
    float _e37 = anchor_x();
    float _e38 = anchor_z();
    vec2 me = (_e35.xz - vec2(_e37, _e38));
    float _e45 = op_h(seed_23, ivec2(0, 0), 120u);
    front = (_e45 * TAU);
    if ((dot(me, me) > 64.0)) {
        front = atan(me.y, me.x);
    }
    float _e59 = op_h(seed_23, ivec2(1, 0), 120u);
    float side_3 = ((_e59 > 0.5) ? 1.0 : -1.0);
    float _e65 = front;
    vec3 _e69 = op_way((_e65 + (side_3 * 1.75)));
    float lean_1 = ((4.0 * grow) + (3.1 * b_24));
    float R_10 = ((12.0 + (19.0 * grow)) + (1.2 * min(b_24, 9.0)));
    float rise_3 = (((9.0 + (22.0 * grow)) + (40.0 * (1.0 - exp((-(b_24) * 0.3))))) + (1.8 * b_24));
    vec3 H_5 = ((F + (_e69 * lean_1)) + (up_5 * rise_3));
    g_2.C = H_5;
    g_2.R = R_10;
    float Rb = ((18.0 + (36.0 * grow)) + (2.3 * min(b_24, 11.0)));
    float hb = ((12.0 + (15.0 * grow)) - (0.8 * max((b_24 - 6.0), 0.0)));
    op_puff(g_2, 0, (F + (up_5 * (hb * 0.3))), Rb, (hb / Rb), F, 0.0);
    int _e223;
    for (;; _e223 = k_25, k_25 = (_e223 + 1)) {
        int _e140 = k_25;
        if ((_e140 < 3)) {
        } else {
            break;
        }
        {
            int _e143 = k_25;
            float _e147 = op_h(seed_23, ivec2(_e143, 1), 121u);
            int _e148 = k_25;
            float _e152 = op_h(seed_23, ivec2(_e148, 2), 121u);
            int _e153 = k_25;
            float _e157 = op_h(seed_23, ivec2(_e153, 3), 121u);
            int _e158 = k_25;
            float _e162 = op_h(seed_23, ivec2(_e158, 4), 121u);
            vec4 h_13 = vec4(_e147, _e152, _e157, _e162);
            float r_21 = (((13.0 + (12.0 * h_13.z)) * (0.35 + (0.65 * (1.0 - exp((-(b_24) * (0.6 + (1.6 * h_13.w)))))))) + (0.8 * min(b_24, 10.0)));
            int _e189 = k_25;
            float _e192 = front;
            int _e193 = k_25;
            float _e195;
            switch (int(_e193)) {
                case 0: _e195 = turn_r0; break;
                case 1: _e195 = turn_r1; break;
                default: _e195 = turn_r2; break;
            }
            vec3 _e203 = op_way(((_e192 + _e195) + ((h_13.x - 0.5) * 0.7)));
            op_puff(g_2, (1 + _e189), ((F + (_e203 * (Rb * (0.68 + (0.22 * h_13.y))))) + (up_5 * (r_21 * (0.45 + (0.4 * h_13.w))))), r_21, 0.8, F, 0.0);
        }
    }
    float _e228 = op_smooth(1.0, 7.0, b_24);
    float _e238 = op_smooth(1.0, 8.0, b_24);
    op_puff(g_2, 4, H_5, R_10, (0.88 - (0.22 * _e228)), (F - (up_5 * 6.0)), (R_10 * (0.46 - (0.18 * _e238))));
    float _e244 = front;
    vec3 _e248 = op_way((_e244 + (side_3 * 0.35)));
    op_puff(g_2, 5, (((H_5 + (_e248 * ((R_10 * 0.55) + (1.6 * b_24)))) - (_e69 * ((R_10 * 0.65) + (0.8 * b_24)))) + (up_5 * ((R_10 * 0.5) + (2.4 * b_24)))), (R_10 * 0.58), 0.84, F, 0.0);
    op_puff(g_2, 6, (((H_5 - (_e248 * (R_10 * 0.35))) + (_e69 * ((R_10 * 0.9) + (1.6 * b_24)))) - (up_5 * (R_10 * 0.5))), (R_10 * 0.54), 0.7, F, 0.0);
    pa_r0 = (-(side_3) * 1.75);
    pa_r1 = (side_3 * 1.15);
    pa_r2 = (-(side_3) * 2.75);
    pa_r3 = (side_3 * 2.45);
    int _e429;
    for (;; _e429 = k_26, k_26 = (_e429 + 1)) {
        int _e327 = k_26;
        if ((_e327 < 4)) {
        } else {
            break;
        }
        {
            int _e330 = k_26;
            float _e334 = op_h(seed_23, ivec2(_e330, 1), 122u);
            int _e335 = k_26;
            float _e339 = op_h(seed_23, ivec2(_e335, 2), 122u);
            int _e340 = k_26;
            float _e342;
            switch (int(_e340)) {
                case 0: _e342 = pw_r0; break;
                case 1: _e342 = pw_r1; break;
                case 2: _e342 = pw_r2; break;
                default: _e342 = pw_r3; break;
            }
            float bk = max((b_24 - _e342), 0.0);
            float gk = (1.0 - exp((-(bk) * 2.4)));
            int _e352 = k_26;
            float _e354;
            switch (int(_e352)) {
                case 0: _e354 = ph_r0; break;
                case 1: _e354 = ph_r1; break;
                case 2: _e354 = ph_r2; break;
                default: _e354 = ph_r3; break;
            }
            float tall = (_e354 * (0.85 + (0.35 * _e339)));
            float dist = (((38.0 + (20.0 * _e334)) * (0.4 + (0.6 * gk))) + (2.2 * bk));
            int _e373 = k_26;
            float _e375;
            switch (int(_e373)) {
                case 0: _e375 = pr_r0; break;
                case 1: _e375 = pr_r1; break;
                case 2: _e375 = pr_r2; break;
                default: _e375 = pr_r3; break;
            }
            float climb = (1.0 - exp((-(bk) * _e375)));
            float _e380 = front;
            int _e381 = k_26;
            float _e383;
            switch (int(_e381)) {
                case 0: _e383 = pa_r0; break;
                case 1: _e383 = pa_r1; break;
                case 2: _e383 = pa_r2; break;
                default: _e383 = pa_r3; break;
            }
            vec3 _e390 = op_way(((_e380 + _e383) + ((_e339 - 0.5) * 0.45)));
            float r_22 = (((9.5 + (8.0 * _e334)) * gk) + (0.8 * min(bk, 10.0)));
            int _e401 = k_26;
            op_puff(g_2, (7 + _e401), ((F + (_e390 * (dist + ((0.3 * tall) * climb)))) + (up_5 * ((5.0 + (tall * climb)) + (1.1 * bk)))), r_22, 0.9, ((F + (_e390 * (dist * 0.4))) - (up_5 * 4.0)), (r_22 * 0.5));
        }
    }
    ba_r0 = (side_3 * 1.2);
    ba_r1 = (-(side_3) * 1.9);
    ba_r2 = (side_3 * 2.6);
    int _e516;
    for (;; _e516 = k_27, k_27 = (_e516 + 1)) {
        int _e447 = k_27;
        if ((_e447 < 3)) {
        } else {
            break;
        }
        {
            int _e450 = k_27;
            float _e454 = op_h(seed_23, ivec2(_e450, 1), 123u);
            int _e455 = k_27;
            float _e457;
            switch (int(_e455)) {
                case 0: _e457 = bw_r0; break;
                case 1: _e457 = bw_r1; break;
                default: _e457 = bw_r2; break;
            }
            float bk_1 = max((b_24 - _e457), 0.0);
            float _e467 = op_smooth(0.0, 1.3, bk_1);
            float r_23 = (((6.5 + (4.5 * _e454)) * _e467) + (0.3 * bk_1));
            float _e472 = front;
            int _e473 = k_27;
            float _e475;
            switch (int(_e473)) {
                case 0: _e475 = ba_r0; break;
                case 1: _e475 = ba_r1; break;
                default: _e475 = ba_r2; break;
            }
            vec3 _e482 = op_way(((_e472 + _e475) + ((_e454 - 0.5) * 0.5)));
            int _e484 = k_27;
            int _e496 = k_27;
            int _e503 = k_27;
            op_puff(g_2, (OP_BITS + _e484), ((H_5 + (_e482 * ((R_10 * 0.75) + (bk_1 * (5.0 + (2.5 * _e454)))))) + (up_5 * ((R_10 * (0.5 - (0.35 * float(_e496)))) + (bk_1 * (2.8 - (1.3 * float(_e503))))))), r_23, 0.72, F, 0.0);
        }
    }
    g_2.lump = ((5.0 + (8.5 * grow)) + (0.45 * min(b_24, 9.0)));
    g_2.A = ((F + (_e69 * (lean_1 * 0.5))) + (up_5 * (rise_3 * 0.7)));
    g_2.sR = ((16.0 + (96.0 * (1.0 - exp((-(b_24) * 0.75))))) + (3.8 * b_24));
    float _e564 = op_smooth(2.5, 10.0, b_24);
    g_2.hf = ((8.0 + (11.0 * (1.0 - exp((-(b_24) * 1.6))))) * (1.0 - (0.34 * _e564)));
    float _e572 = g_2.hf;
    g_2.hb = (_e572 * 0.56);
    g_2.heat = (1.55 * exp((-(b_24) / 1.9)));
    float _e584 = op_smooth(8.0, 14.2, b_24);
    float left_3 = (1.0 - _e584);
    float _e591 = op_smooth(0.0, 0.07, b_24);
    g_2.den = ((left_3 * left_3) * _e591);
    float _e596 = op_smooth(0.03, 0.3, b_24);
    float _e599 = op_smooth(4.0, 10.4, b_24);
    float _e607 = op_smooth(10.0, 14.2, b_24);
    g_2.sden = ((_e596 * (1.0 - (0.45 * _e599))) * (1.0 - _e607));
    g_2.roll = ((1.5 * (1.0 - exp((-(b_24) / 0.9)))) - (0.13 * max((b_24 - 1.6), 0.0)));
    OpBig _e627 = g_2;
    return _e627;
}

float op_mass(vec3 p_30) {
    float d_8 = 100000.0;
    float e_1 = 0.0;
    float e_2 = 0.0;
    float e_3 = 0.0;
    float e_4 = 0.0;
    float e_5 = 0.0;
    float e_6 = 0.0;
    float e_7 = 0.0;
    float e_8 = 0.0;
    float e_9 = 0.0;
    float e_10 = 0.0;
    float e_11 = 0.0;
    float e_12 = 0.0;
    float e_13 = 0.0;
    float e_14 = 0.0;
    {
        vec4 c_39 = op_pc0_;
        if (!((c_39.w < 0.5))) {
            float sq_2 = op_ps0_;
            e_1 = ((length(((p_30 - c_39.xyz) * vec3(1.0, (1.0 / sq_2), 1.0))) - c_39.w) * sq_2);
            vec4 f_20 = op_pf0_;
            if ((f_20.w > 0.0)) {
                float u_30 = clamp(((p_30.y - f_20.y) / max((c_39.y - f_20.y), 1.0)), 0.0, 1.0);
                vec2 ax_2 = (f_20.xz + ((c_39.xz - f_20.xz) * (u_30 * u_30)));
                float _e46 = e_1;
                float _e68 = op_smin(_e46, max((length((p_30.xz - ax_2)) - (f_20.w * mix(1.7, 0.8, sqrt(u_30)))), max((f_20.y - p_30.y), (p_30.y - c_39.y))), (f_20.w * 0.6));
                e_1 = _e68;
            }
            float _e69 = d_8;
            float _e70 = e_1;
            float _e72 = op_smin(_e69, _e70, 4.5);
            d_8 = _e72;
        }
    }
    {
        vec4 c_40 = op_pc1_;
        if (!((c_40.w < 0.5))) {
            float sq_3 = op_ps1_;
            e_2 = ((length(((p_30 - c_40.xyz) * vec3(1.0, (1.0 / sq_3), 1.0))) - c_40.w) * sq_3);
            vec4 f_21 = op_pf1_;
            if ((f_21.w > 0.0)) {
                float u_31 = clamp(((p_30.y - f_21.y) / max((c_40.y - f_21.y), 1.0)), 0.0, 1.0);
                vec2 ax_3 = (f_21.xz + ((c_40.xz - f_21.xz) * (u_31 * u_31)));
                float _e116 = e_2;
                float _e138 = op_smin(_e116, max((length((p_30.xz - ax_3)) - (f_21.w * mix(1.7, 0.8, sqrt(u_31)))), max((f_21.y - p_30.y), (p_30.y - c_40.y))), (f_21.w * 0.6));
                e_2 = _e138;
            }
            float _e139 = d_8;
            float _e140 = e_2;
            float _e142 = op_smin(_e139, _e140, 4.5);
            d_8 = _e142;
        }
    }
    {
        vec4 c_41 = op_pc2_;
        if (!((c_41.w < 0.5))) {
            float sq_4 = op_ps2_;
            e_3 = ((length(((p_30 - c_41.xyz) * vec3(1.0, (1.0 / sq_4), 1.0))) - c_41.w) * sq_4);
            vec4 f_22 = op_pf2_;
            if ((f_22.w > 0.0)) {
                float u_32 = clamp(((p_30.y - f_22.y) / max((c_41.y - f_22.y), 1.0)), 0.0, 1.0);
                vec2 ax_4 = (f_22.xz + ((c_41.xz - f_22.xz) * (u_32 * u_32)));
                float _e186 = e_3;
                float _e208 = op_smin(_e186, max((length((p_30.xz - ax_4)) - (f_22.w * mix(1.7, 0.8, sqrt(u_32)))), max((f_22.y - p_30.y), (p_30.y - c_41.y))), (f_22.w * 0.6));
                e_3 = _e208;
            }
            float _e209 = d_8;
            float _e210 = e_3;
            float _e212 = op_smin(_e209, _e210, 4.5);
            d_8 = _e212;
        }
    }
    {
        vec4 c_42 = op_pc3_;
        if (!((c_42.w < 0.5))) {
            float sq_5 = op_ps3_;
            e_4 = ((length(((p_30 - c_42.xyz) * vec3(1.0, (1.0 / sq_5), 1.0))) - c_42.w) * sq_5);
            vec4 f_23 = op_pf3_;
            if ((f_23.w > 0.0)) {
                float u_33 = clamp(((p_30.y - f_23.y) / max((c_42.y - f_23.y), 1.0)), 0.0, 1.0);
                vec2 ax_5 = (f_23.xz + ((c_42.xz - f_23.xz) * (u_33 * u_33)));
                float _e256 = e_4;
                float _e278 = op_smin(_e256, max((length((p_30.xz - ax_5)) - (f_23.w * mix(1.7, 0.8, sqrt(u_33)))), max((f_23.y - p_30.y), (p_30.y - c_42.y))), (f_23.w * 0.6));
                e_4 = _e278;
            }
            float _e279 = d_8;
            float _e280 = e_4;
            float _e282 = op_smin(_e279, _e280, 4.5);
            d_8 = _e282;
        }
    }
    {
        vec4 c_43 = op_pc4_;
        if (!((c_43.w < 0.5))) {
            float sq_6 = op_ps4_;
            e_5 = ((length(((p_30 - c_43.xyz) * vec3(1.0, (1.0 / sq_6), 1.0))) - c_43.w) * sq_6);
            vec4 f_24 = op_pf4_;
            if ((f_24.w > 0.0)) {
                float u_34 = clamp(((p_30.y - f_24.y) / max((c_43.y - f_24.y), 1.0)), 0.0, 1.0);
                vec2 ax_6 = (f_24.xz + ((c_43.xz - f_24.xz) * (u_34 * u_34)));
                float _e326 = e_5;
                float _e348 = op_smin(_e326, max((length((p_30.xz - ax_6)) - (f_24.w * mix(1.7, 0.8, sqrt(u_34)))), max((f_24.y - p_30.y), (p_30.y - c_43.y))), (f_24.w * 0.6));
                e_5 = _e348;
            }
            float _e349 = d_8;
            float _e350 = e_5;
            float _e352 = op_smin(_e349, _e350, 4.5);
            d_8 = _e352;
        }
    }
    {
        vec4 c_44 = op_pc5_;
        if (!((c_44.w < 0.5))) {
            float sq_7 = op_ps5_;
            e_6 = ((length(((p_30 - c_44.xyz) * vec3(1.0, (1.0 / sq_7), 1.0))) - c_44.w) * sq_7);
            vec4 f_25 = op_pf5_;
            if ((f_25.w > 0.0)) {
                float u_35 = clamp(((p_30.y - f_25.y) / max((c_44.y - f_25.y), 1.0)), 0.0, 1.0);
                vec2 ax_7 = (f_25.xz + ((c_44.xz - f_25.xz) * (u_35 * u_35)));
                float _e396 = e_6;
                float _e418 = op_smin(_e396, max((length((p_30.xz - ax_7)) - (f_25.w * mix(1.7, 0.8, sqrt(u_35)))), max((f_25.y - p_30.y), (p_30.y - c_44.y))), (f_25.w * 0.6));
                e_6 = _e418;
            }
            float _e419 = d_8;
            float _e420 = e_6;
            float _e422 = op_smin(_e419, _e420, 4.5);
            d_8 = _e422;
        }
    }
    {
        vec4 c_45 = op_pc6_;
        if (!((c_45.w < 0.5))) {
            float sq_8 = op_ps6_;
            e_7 = ((length(((p_30 - c_45.xyz) * vec3(1.0, (1.0 / sq_8), 1.0))) - c_45.w) * sq_8);
            vec4 f_26 = op_pf6_;
            if ((f_26.w > 0.0)) {
                float u_36 = clamp(((p_30.y - f_26.y) / max((c_45.y - f_26.y), 1.0)), 0.0, 1.0);
                vec2 ax_8 = (f_26.xz + ((c_45.xz - f_26.xz) * (u_36 * u_36)));
                float _e466 = e_7;
                float _e488 = op_smin(_e466, max((length((p_30.xz - ax_8)) - (f_26.w * mix(1.7, 0.8, sqrt(u_36)))), max((f_26.y - p_30.y), (p_30.y - c_45.y))), (f_26.w * 0.6));
                e_7 = _e488;
            }
            float _e489 = d_8;
            float _e490 = e_7;
            float _e492 = op_smin(_e489, _e490, 4.5);
            d_8 = _e492;
        }
    }
    {
        vec4 c_46 = op_pc7_;
        if (!((c_46.w < 0.5))) {
            float sq_9 = op_ps7_;
            e_8 = ((length(((p_30 - c_46.xyz) * vec3(1.0, (1.0 / sq_9), 1.0))) - c_46.w) * sq_9);
            vec4 f_27 = op_pf7_;
            if ((f_27.w > 0.0)) {
                float u_37 = clamp(((p_30.y - f_27.y) / max((c_46.y - f_27.y), 1.0)), 0.0, 1.0);
                vec2 ax_9 = (f_27.xz + ((c_46.xz - f_27.xz) * (u_37 * u_37)));
                float _e536 = e_8;
                float _e558 = op_smin(_e536, max((length((p_30.xz - ax_9)) - (f_27.w * mix(1.7, 0.8, sqrt(u_37)))), max((f_27.y - p_30.y), (p_30.y - c_46.y))), (f_27.w * 0.6));
                e_8 = _e558;
            }
            float _e559 = d_8;
            float _e560 = e_8;
            float _e562 = op_smin(_e559, _e560, 4.5);
            d_8 = _e562;
        }
    }
    {
        vec4 c_47 = op_pc8_;
        if (!((c_47.w < 0.5))) {
            float sq_10 = op_ps8_;
            e_9 = ((length(((p_30 - c_47.xyz) * vec3(1.0, (1.0 / sq_10), 1.0))) - c_47.w) * sq_10);
            vec4 f_28 = op_pf8_;
            if ((f_28.w > 0.0)) {
                float u_38 = clamp(((p_30.y - f_28.y) / max((c_47.y - f_28.y), 1.0)), 0.0, 1.0);
                vec2 ax_10 = (f_28.xz + ((c_47.xz - f_28.xz) * (u_38 * u_38)));
                float _e606 = e_9;
                float _e628 = op_smin(_e606, max((length((p_30.xz - ax_10)) - (f_28.w * mix(1.7, 0.8, sqrt(u_38)))), max((f_28.y - p_30.y), (p_30.y - c_47.y))), (f_28.w * 0.6));
                e_9 = _e628;
            }
            float _e629 = d_8;
            float _e630 = e_9;
            float _e632 = op_smin(_e629, _e630, 4.5);
            d_8 = _e632;
        }
    }
    {
        vec4 c_48 = op_pc9_;
        if (!((c_48.w < 0.5))) {
            float sq_11 = op_ps9_;
            e_10 = ((length(((p_30 - c_48.xyz) * vec3(1.0, (1.0 / sq_11), 1.0))) - c_48.w) * sq_11);
            vec4 f_29 = op_pf9_;
            if ((f_29.w > 0.0)) {
                float u_39 = clamp(((p_30.y - f_29.y) / max((c_48.y - f_29.y), 1.0)), 0.0, 1.0);
                vec2 ax_11 = (f_29.xz + ((c_48.xz - f_29.xz) * (u_39 * u_39)));
                float _e676 = e_10;
                float _e698 = op_smin(_e676, max((length((p_30.xz - ax_11)) - (f_29.w * mix(1.7, 0.8, sqrt(u_39)))), max((f_29.y - p_30.y), (p_30.y - c_48.y))), (f_29.w * 0.6));
                e_10 = _e698;
            }
            float _e699 = d_8;
            float _e700 = e_10;
            float _e702 = op_smin(_e699, _e700, 4.5);
            d_8 = _e702;
        }
    }
    {
        vec4 c_49 = op_pc10_;
        if (!((c_49.w < 0.5))) {
            float sq_12 = op_ps10_;
            e_11 = ((length(((p_30 - c_49.xyz) * vec3(1.0, (1.0 / sq_12), 1.0))) - c_49.w) * sq_12);
            vec4 f_30 = op_pf10_;
            if ((f_30.w > 0.0)) {
                float u_40 = clamp(((p_30.y - f_30.y) / max((c_49.y - f_30.y), 1.0)), 0.0, 1.0);
                vec2 ax_12 = (f_30.xz + ((c_49.xz - f_30.xz) * (u_40 * u_40)));
                float _e746 = e_11;
                float _e768 = op_smin(_e746, max((length((p_30.xz - ax_12)) - (f_30.w * mix(1.7, 0.8, sqrt(u_40)))), max((f_30.y - p_30.y), (p_30.y - c_49.y))), (f_30.w * 0.6));
                e_11 = _e768;
            }
            float _e769 = d_8;
            float _e770 = e_11;
            float _e772 = op_smin(_e769, _e770, 4.5);
            d_8 = _e772;
        }
    }
    {
        vec4 c_50 = op_pc11_;
        if (!((c_50.w < 0.5))) {
            float sq_13 = op_ps11_;
            e_12 = ((length(((p_30 - c_50.xyz) * vec3(1.0, (1.0 / sq_13), 1.0))) - c_50.w) * sq_13);
            vec4 f_31 = op_pf11_;
            if ((f_31.w > 0.0)) {
                float u_41 = clamp(((p_30.y - f_31.y) / max((c_50.y - f_31.y), 1.0)), 0.0, 1.0);
                vec2 ax_13 = (f_31.xz + ((c_50.xz - f_31.xz) * (u_41 * u_41)));
                float _e816 = e_12;
                float _e838 = op_smin(_e816, max((length((p_30.xz - ax_13)) - (f_31.w * mix(1.7, 0.8, sqrt(u_41)))), max((f_31.y - p_30.y), (p_30.y - c_50.y))), (f_31.w * 0.6));
                e_12 = _e838;
            }
            float _e839 = d_8;
            float _e840 = e_12;
            d_8 = min(_e839, _e840);
        }
    }
    {
        vec4 c_51 = op_pc12_;
        if (!((c_51.w < 0.5))) {
            float sq_14 = op_ps12_;
            e_13 = ((length(((p_30 - c_51.xyz) * vec3(1.0, (1.0 / sq_14), 1.0))) - c_51.w) * sq_14);
            vec4 f_32 = op_pf12_;
            if ((f_32.w > 0.0)) {
                float u_42 = clamp(((p_30.y - f_32.y) / max((c_51.y - f_32.y), 1.0)), 0.0, 1.0);
                vec2 ax_14 = (f_32.xz + ((c_51.xz - f_32.xz) * (u_42 * u_42)));
                float _e885 = e_13;
                float _e907 = op_smin(_e885, max((length((p_30.xz - ax_14)) - (f_32.w * mix(1.7, 0.8, sqrt(u_42)))), max((f_32.y - p_30.y), (p_30.y - c_51.y))), (f_32.w * 0.6));
                e_13 = _e907;
            }
            float _e908 = d_8;
            float _e909 = e_13;
            d_8 = min(_e908, _e909);
        }
    }
    {
        vec4 c_52 = op_pc13_;
        if (!((c_52.w < 0.5))) {
            float sq_15 = op_ps13_;
            e_14 = ((length(((p_30 - c_52.xyz) * vec3(1.0, (1.0 / sq_15), 1.0))) - c_52.w) * sq_15);
            vec4 f_33 = op_pf13_;
            if ((f_33.w > 0.0)) {
                float u_43 = clamp(((p_30.y - f_33.y) / max((c_52.y - f_33.y), 1.0)), 0.0, 1.0);
                vec2 ax_15 = (f_33.xz + ((c_52.xz - f_33.xz) * (u_43 * u_43)));
                float _e954 = e_14;
                float _e976 = op_smin(_e954, max((length((p_30.xz - ax_15)) - (f_33.w * mix(1.7, 0.8, sqrt(u_43)))), max((f_33.y - p_30.y), (p_30.y - c_52.y))), (f_33.w * 0.6));
                e_14 = _e976;
            }
            float _e977 = d_8;
            float _e978 = e_14;
            d_8 = min(_e977, _e978);
        }
    }
    float _e980 = d_8;
    return _e980;
}

float op_surge(OpBig g_3, vec3 p_31, float gy_2) {
    vec2 rel_4 = (p_31.xz - g_3.O.xz);
    float rho_2 = max(length(rel_4), 0.001);
    vec2 dir_4 = (rel_4 / vec2(rho_2));
    vec2 _e13 = op_lobes(dir_4, 21.0);
    float fr_1 = (g_3.sR * _e13.x);
    vec2 m_11 = (rel_4 - (dir_4 * (min((g_3.b * 7.0), (g_3.sR * 0.3)) * clamp((rho_2 / 40.0), 0.0, 1.0))));
    float hum = ((1.0 + ((0.45 * sin((dot(m_11, vec2(0.083, 0.034)) + 1.7))) * sin(dot(m_11, vec2(-0.048, 0.074))))) + (0.24 * sin((dot(m_11, vec2(0.127, -0.101)) + 4.0))));
    float hf = ((g_3.hf * (0.4 + (0.6 * _e13.y))) * hum);
    vec2 q_29 = vec2((((rho_2 - fr_1) + (hf * 0.4)) * 0.8), ((p_31.y - gy_2) - (hf * 0.35)));
    float bank = (length(q_29) - (hf * 0.76));
    float lid = max((gy_2 + (g_3.hb * hum)), (g_3.O.y + ((g_3.hb * 0.6) * hum)));
    float blanket = max(((p_31.y - lid) * 0.8), (rho_2 - fr_1));
    float _e99 = op_smin(bank, blanket, 5.0);
    return (_e99 * 0.8);
}

float op_big_part(OpBig g_4, vec3 p_32, float gy_3, bool head) {
    if (head) {
        float _e4 = op_mass(p_32);
        return _e4;
    }
    float _e5 = op_surge(g_4, p_32, gy_3);
    return _e5;
}

OpVol op_blast(vec3 rd_16, float tmax_3, OpBig g_5, float jit_1, OpLight lt_1, float pit_5, vec4 loc_2) {
    OpVol out_1 = OpVol(vec3(0.0), 0.0, 0.0);
    float t_10 = 1000000000.0;
    float end = -1.0;
    bool local_100 = false;
    bool local_101 = false;
    bool local_102 = false;
    float tw_1 = 0.0;
    float ws_1 = 0.0;
    float tsun_1 = 0.5;
    int lk = -1;
    int it_1 = 0;
    bool local_103 = false;
    float gy_4 = 0.0;
    float sx = 0.0;
    float sy = 0.0;
    vec3 q_11 = vec3(0.0);
    float d_9 = 0.0;
    float den_2 = 0.0;
    bool local_104 = false;
    vec3 c_23 = vec3(0.0);
    OpVol _e7 = op_none();
    out_1 = _e7;
    float low_4 = ((g_5.O.y + pit_5) - 8.0);
    vec2 _e24 = op_drum(rd_16, g_5.F.xz, (g_5.wide + g_5.lump), low_4, (g_5.top + (g_5.lump * 0.8)));
    vec2 _e40 = op_drum(rd_16, g_5.O.xz, ((g_5.sR * 1.38) + g_5.hf), low_4, ((g_5.O.y + (g_5.hf * 2.0)) + 22.0));
    if ((_e24.y > _e24.x)) {
        local_100 = (g_5.den > 0.001);
    } else {
        local_100 = false;
    }
    bool _e54 = local_100;
    if (_e54) {
        t_10 = _e24.x;
        end = _e24.y;
    }
    if ((_e40.y > _e40.x)) {
        local_101 = (g_5.sden > 0.001);
    } else {
        local_101 = false;
    }
    bool _e66 = local_101;
    if (_e66) {
        float _e67 = t_10;
        t_10 = min(_e67, _e40.x);
        float _e70 = end;
        end = max(_e70, _e40.y);
    }
    float _e73 = end;
    float _e74 = t_10;
    if (!((_e73 <= _e74))) {
        float _e79 = t_10;
        local_102 = (_e79 >= tmax_3);
    } else {
        local_102 = true;
    }
    bool _e82 = local_102;
    if (_e82) {
        OpVol _e83 = out_1;
        return _e83;
    }
    float _e84 = end;
    end = min(_e84, tmax_3);
    float _e86 = t_10;
    t_10 = (_e86 + (jit_1 * 2.5));
    float _e98 = op_mass(vec3(0.0));
    float _e99 = op_smooth(-6.0, 16.0, _e98);
    float from_in = (0.2 + (0.8 * _e99));
    float _e115 = op_smooth((g_5.sR * 0.85), ((g_5.sR * 1.2) + 10.0), length(g_5.O.xz));
    float _e127 = op_smooth(g_5.hf, ((g_5.hf * 2.0) + 8.0), -(g_5.O.y));
    float in_surge = ((1.0 - _e115) * (1.0 - _e127));
    float see = (1.0 - (0.78 * in_surge));
    float _e138 = op_smooth(3.5, 11.0, g_5.b);
    float _e142 = op_smooth(7.5, 14.0, g_5.b);
    float _e147 = op_smooth(10.0, 14.4, g_5.b);
    float _e151 = op_smooth(8.0, 11.0, g_5.b);
    float _e155 = op_smooth(3.0, 9.0, g_5.b);
    float stride = ((1.0 + (0.5 * _e155)) + (0.7 * _e151));
    int _e979;
    for (;; _e979 = it_1, it_1 = (_e979 + 1)) {
        int _e169 = it_1;
        if ((_e169 < 104)) {
        } else {
            break;
        }
        {
            float _e172 = t_10;
            float _e173 = end;
            if (!((_e172 >= _e173))) {
                float _e179 = out_1.tr;
                local_103 = (_e179 < 0.05);
            } else {
                local_103 = true;
            }
            bool _e183 = local_103;
            if (_e183) {
                break;
            }
            float _e184 = t_10;
            vec3 p_40 = (rd_16 * _e184);
            float _e188 = op_level(p_40.xz, g_5.O, pit_5);
            gy_4 = _e188;
            float _e197 = op_smooth(104.0, 140.0, length((p_40.xz - g_5.O.xz)));
            if ((_e197 > 0.0)) {
                float _e200 = gy_4;
                float _e202 = op_ground(p_40, g_5.O, pit_5, loc_2);
                gy_4 = mix(_e200, _e202, _e197);
            }
            sx = 100000.0;
            float ox = max((length((p_40.xz - g_5.F.xz)) - (g_5.wide + g_5.lump)), (p_40.y - (g_5.top + (g_5.lump * 0.8))));
            if ((g_5.den > 0.001)) {
                if ((ox > 8.0)) {
                    sx = (ox + (g_5.lump * 0.8));
                } else {
                    float _e232 = op_mass(p_40);
                    sx = _e232;
                }
            }
            sy = 100000.0;
            float oy = max((length((p_40.xz - g_5.O.xz)) - ((g_5.sR * 1.38) + g_5.hf)), (p_40.y - ((g_5.O.y + (g_5.hf * 2.0)) + 22.0)));
            if ((g_5.sden > 0.001)) {
                if ((oy > 8.0)) {
                    sy = (oy + (11.0 * 0.75));
                } else {
                    float _e265 = gy_4;
                    float _e266 = op_surge(g_5, p_40, _e265);
                    sy = _e266;
                }
            }
            float _e267 = sx;
            float vh = (_e267 - (g_5.lump * 0.8));
            float _e272 = sy;
            float vs = (_e272 - (11.0 * 0.75));
            if ((min(vh, vs) > 0.0)) {
                float _e279 = t_10;
                float _e283 = t_10;
                t_10 = (_e279 + max((min(vh, vs) * 0.8), (1.2 + (_e283 * 0.003))));
                continue;
            }
            bool head_2 = (vh < vs);
            float _e291 = sy;
            float _e292 = sx;
            float bd_1 = (head_2 ? _e292 : _e291);
            float lump_2 = (head_2 ? g_5.lump : 11.0);
            q_11 = vec3(0.0);
            if (head_2) {
                float uneven = (1.0 + ((0.4 * sin((((p_40.x * 0.047) - (g_5.O.x * 0.047)) + 1.7))) * sin((((p_40.z * 0.055) - (g_5.O.z * 0.055)) + 0.4))));
                q_11 = (((p_40 - g_5.A) / vec3(lump_2)) + vec3(3.7, (1.1 - (g_5.roll * uneven)), 8.3));
            } else {
                vec3 l_8 = (p_40 - g_5.O);
                float rho_3 = max(length(l_8.xz), 0.001);
                vec2 out_r_1 = ((l_8.xz / vec2(rho_3)) * (min((g_5.b * 8.0), (g_5.sR * 0.35)) * clamp((rho_3 / 40.0), 0.0, 1.0)));
                float _e362 = gy_4;
                q_11 = ((vec3((l_8.x - out_r_1.x), ((p_40.y - _e362) - (g_5.b * 2.2)), (l_8.z - out_r_1.y)) / vec3(lump_2)) + vec3(11.0, 5.0, 2.0));
            }
            vec3 _e379 = q_11;
            vec4 _e385 = op_billow(_e379, (g_5.b * (head_2 ? 0.2 : 0.12)));
            d_9 = (bd_1 - ((lump_2 * _e385.x) * (head_2 ? 1.1 : 1.05)));
            float _e398 = t_10;
            float _e402 = t_10;
            float st_surge = ((max(max((lump_2 * 0.17), 1.8), (_e398 * 0.0062)) * mix(1.0, stride, clamp(((_e402 - 20.0) / 90.0), 0.0, 1.0))) * (1.0 + (0.7 * in_surge)));
            float _e420 = t_10;
            float st_1 = (head_2 ? (max(max((lump_2 * 0.135), 1.4), (_e420 * 0.0052)) * (1.0 + (0.7 * _e151))) : st_surge);
            float _e430 = d_9;
            if ((_e430 > (lump_2 * 0.16))) {
                float _e434 = t_10;
                float _e435 = d_9;
                t_10 = (_e434 + max((_e435 * 0.45), (st_1 * 0.6)));
                continue;
            }
            vec3 _e443 = q_11;
            vec3 _e446 = op_rot(1, (_e443 * 4.6));
            vec3 q3_1 = (_e446 + vec3(0.0, (-(g_5.b) * 0.7), 0.0));
            float _e455 = op_dome(q3_1);
            vec3 _e457 = q_11;
            vec3 _e460 = op_rot(0, (_e457 * 9.0));
            float _e469 = gnoise3_((_e460 + vec3(0.0, (-(g_5.b) * 1.3), 0.0)));
            float _e470 = d_9;
            d_9 = (_e470 - ((lump_2 * ((0.11 * (_e455 - 0.45)) + (0.09 * (_e469 - 0.5)))) * (head_2 ? 1.0 : (1.0 - (0.8 * in_surge)))));
            float _e489 = d_9;
            d_9 = (_e489 + (lump_2 * (head_2 ? (_e142 * (1.5 - (1.35 * _e385.w))) : (_e147 * (0.45 - (0.5 * _e385.w))))));
            float _e508 = op_smooth(5.0, 12.5, g_5.b);
            float edge_3 = (lump_2 * (head_2 ? (0.055 + (0.2 * _e138)) : ((0.09 + (0.34 * _e508)) * (1.0 + (4.0 * in_surge)))));
            float _e524 = d_9;
            float _e534 = t_10;
            den_2 = ((clamp((-(_e524) / edge_3), 0.0, 1.0) * (head_2 ? (g_5.den * from_in) : (g_5.sden * see))) * smoothstep(4.0, 45.0, _e534));
            float _e540 = den_2;
            float _e542 = gy_4;
            den_2 = (_e540 * clamp((((p_40.y - _e542) + 8.0) * 0.2), 0.0, 1.0));
            float _e550 = den_2;
            if ((_e550 > 0.004)) {
                int part = (head_2 ? 0 : 1);
                float _e557 = out_1.tr;
                if (!((_e557 > 0.45))) {
                    int _e563 = lk;
                    local_104 = (_e563 != part);
                } else {
                    local_104 = true;
                }
                bool _e566 = local_104;
                if (_e566) {
                    lk = part;
                    float kk_1 = (lump_2 * 0.4);
                    vec3 wv = vec3(((_e385.z - 0.5) * 0.9));
                    float _e578 = gy_4;
                    float _e579 = op_big_part(g_5, (p_40 + (lt_1.L * kk_1)), _e578, head_2);
                    vec3 _e583 = q_11;
                    vec3 _e588 = op_rot(0, (_e583 + (lt_1.L * (kk_1 / lump_2))));
                    float _e590 = op_dome((_e588 + wv));
                    float d1_2 = (_e579 - ((lump_2 * 0.72) * (_e590 - 0.48)));
                    float _e600 = gy_4;
                    float _e601 = op_big_part(g_5, (p_40 + (lt_1.L * (lump_2 * 1.6))), _e600, head_2);
                    float bulk_1 = clamp(((-(_e601) / (lump_2 * 0.9)) + 0.15), 0.0, 1.0);
                    tsun_1 = (clamp((0.22 + ((d1_2 - (bd_1 - ((lump_2 * 0.72) * (_e385.w - 0.48)))) / (lump_2 * 0.3))), 0.0, 1.0) * (1.0 - (0.82 * bulk_1)));
                }
                float deep_1 = clamp((-(bd_1) / (lump_2 * 1.4)), 0.0, 1.0);
                float ao_1 = (((0.12 + (0.62 * _e385.y)) + (0.28 * _e455)) * (1.0 - (0.4 * deep_1)));
                float _e647 = gy_4;
                float _e653 = gy_4;
                float hy_1 = clamp(((p_40.y - _e647) / max(((g_5.C.y + g_5.R) - _e653), 8.0)), 0.0, 1.0);
                float _e670 = op_smooth(1.8, 7.5, g_5.b);
                vec3 soot = mix(vec3(0.05, 0.038, 0.032), vec3(0.2, 0.15, 0.112), _e670);
                vec3 dust = mix(vec3(0.3, 0.25, 0.185), vec3(0.205, 0.172, 0.135), _e455);
                vec3 smoke = mix((dust * 0.8), mix((soot * 1.5), soot, smoothstep(0.2, 0.6, hy_1)), smoothstep(0.08, 0.42, (hy_1 + (0.5 * (_e385.z - 0.5)))));
                vec3 earth = mix(vec3(0.128, 0.086, 0.054), (dust * 0.9), smoothstep(0.32, 0.72, (_e385.z + (0.25 * (_e455 - 0.45)))));
                vec3 alb_1 = ((head_2 ? (smoke * (0.7 + (0.6 * _e385.z))) : earth) * (0.84 + (0.34 * _e469)));
                float _e730 = op_level(p_40.xz, g_5.O, pit_5);
                float sh = clamp(((p_40.y - _e730) / max(g_5.hf, 1.0)), 0.0, 1.0);
                float amb_k = (head_2 ? (0.35 + (0.65 * hy_1)) : (0.45 + (0.55 * sh)));
                float _e752 = tsun_1;
                c_23 = (alb_1 * (((lt_1.amb * amb_k) * (0.35 + ao_1)) + ((lt_1.key * _e752) * (head_2 ? ((0.28 + (0.72 * ao_1)) * 1.15) : ((0.18 + (0.82 * ao_1)) * (0.72 + (0.42 * sh)))))));
                vec3 tf_2 = (g_5.C - p_40);
                vec3 tg = ((g_5.F + vec3(0.0, 14.0, 0.0)) - p_40);
                float df2_1 = min(dot(tf_2, tf_2), dot(tg, tg));
                float glow_5 = (min(g_5.heat, 1.2) * ((g_5.R * g_5.R) / (df2_1 + ((g_5.R * g_5.R) * 0.4))));
                vec3 _e800 = c_23;
                c_23 = (_e800 + (((alb_1 * vec3(5.5, 1.7, 0.3)) * glow_5) * (head_2 ? (0.16 + (0.5 * clamp((0.5 - ((p_40.y - g_5.C.y) / g_5.R)), 0.0, 1.0))) : 0.55)));
                if (head_2) {
                    float low_h = clamp((0.55 - ((p_40.y - g_5.C.y) / (g_5.R * 1.7))), 0.0, 1.0);
                    float _e842 = op_smooth(24.0, 62.0, length((p_40.xz - g_5.F.xz)));
                    float near_3 = (1.0 - (0.55 * _e842));
                    float heat_3 = (((g_5.heat * (((1.85 - (1.9 * ((0.72 * _e385.y) + (0.28 * _e455)))) + (0.45 * deep_1)) + (0.22 * (_e469 - 0.5)))) * (0.72 + (0.55 * low_h))) * near_3);
                    vec3 _e873 = c_23;
                    vec3 _e874 = op_fire(heat_3);
                    c_23 = mix(_e873, _e874, clamp(((heat_3 - 0.17) * 2.3), 0.0, 1.0));
                    float _e897 = op_smooth(1.5, 3.0, g_5.b);
                    float seam_1 = ((((clamp(((0.3 - _e385.y) * 3.5), 0.0, 1.0) * clamp((1.0 - (g_5.b / 6.5)), 0.0, 1.0)) * _e897) * low_h) * near_3);
                    vec3 _e901 = c_23;
                    c_23 = (_e901 + ((vec3(1.25, 0.24, 0.025) * seam_1) * (0.4 + ((1.2 * _e469) * _e469))));
                }
                float _e917 = op_smooth(5.5, 12.0, g_5.b);
                float thick = (head_2 ? (0.75 * (1.0 - (0.62 * _e917))) : 0.7);
                float _e926 = den_2;
                float _e930 = out_1.tr;
                float a_31 = (1.0 - exp((((-(_e926) * st_1) * (1.0 + (1.4 * (1.0 - _e930)))) * thick)));
                vec3 _e943 = out_1.rgb;
                float _e945 = out_1.tr;
                vec3 _e947 = c_23;
                out_1.rgb = (_e943 + ((_e945 * a_31) * _e947));
                float _e950 = tw_1;
                float _e952 = out_1.tr;
                float _e954 = t_10;
                tw_1 = (_e950 + ((_e952 * a_31) * _e954));
                float _e957 = ws_1;
                float _e959 = out_1.tr;
                ws_1 = (_e957 + (_e959 * a_31));
                float _e963 = out_1.tr;
                out_1.tr = (_e963 * (1.0 - a_31));
            }
            float _e967 = t_10;
            float _e969 = out_1.tr;
            t_10 = (_e967 + (st_1 * (1.0 + (1.4 * (1.0 - _e969)))));
        }
    }
    float _e981 = ws_1;
    if ((_e981 > 0.0)) {
        float _e985 = tw_1;
        float _e986 = ws_1;
        out_1.t = (_e985 / _e986);
    }
    OpVol _e988 = out_1;
    return _e988;
}

float op_wig(uint seed_24, int k_28, float u_9) {
    float _e10 = op_vn(seed_24, vec2((u_9 / 10.0), (float(k_28) * 7.3)), 72u);
    float _e22 = op_vn(seed_24, vec2((u_9 / 2.7), (float(k_28) * 3.1)), 73u);
    return (((_e10 - 0.5) * 11.0) + ((_e22 - 0.5) * 2.4));
}

vec2 op_arm(uint seed_25, int k_29) {
    float _e6 = op_h(seed_25, ivec2(0, 0), 70u);
    float _e13 = op_h(seed_25, ivec2(k_29, 1), 71u);
    float a_32 = ((_e6 * TAU) + (((float(k_29) + (0.6 * (_e13 - 0.5))) * TAU) / 6.0));
    return vec2(cos(a_32), sin(a_32));
}

vec3 op_cracks(uint seed_26, vec2 q_12) {
    vec3 best_1 = vec3(99.0, 0.3, 0.0);
    int k_30 = 0;
    bool local_105 = false;
    float d_10 = 0.0;
    float w_5 = 0.0;
    int _e153;
    for (;; _e153 = k_30, k_30 = (_e153 + 1)) {
        int _e9 = k_30;
        if ((_e9 < 6)) {
        } else {
            break;
        }
        {
            int _e12 = k_30;
            vec2 _e13 = op_arm(seed_26, _e12);
            float u_44 = dot(q_12, _e13);
            float v_15 = ((q_12.y * _e13.x) - (q_12.x * _e13.y));
            if (!((u_44 < 3.0))) {
                local_105 = (abs(v_15) > (22.0 + (0.5 * max((u_44 - 16.0), 0.0))));
            } else {
                local_105 = true;
            }
            bool _e38 = local_105;
            if (_e38) {
                continue;
            }
            int _e39 = k_30;
            float _e43 = op_h(seed_26, ivec2(_e39, 2), 74u);
            float len_4 = (50.0 + (34.0 * _e43));
            int _e48 = k_30;
            float _e49 = op_wig(seed_26, _e48, u_44);
            d_10 = max(abs((v_15 - _e49)), (u_44 - len_4));
            float _e57 = op_smooth((len_4 * 0.3), len_4, u_44);
            w_5 = (0.88 * (1.0 - (0.65 * _e57)));
            float _e65 = d_10;
            float _e66 = w_5;
            float _e69 = best_1.x;
            float _e71 = best_1.y;
            if (((_e65 - _e66) < (_e69 - _e71))) {
                float _e74 = d_10;
                float _e75 = w_5;
                best_1 = vec3(_e74, _e75, u_44);
            }
            int _e77 = k_30;
            float _e81 = op_h(seed_26, ivec2(_e77, 3), 75u);
            float ub_2 = (16.0 + (24.0 * _e81));
            if ((u_44 > ub_2)) {
                int _e87 = k_30;
                float _e91 = op_h(seed_26, ivec2(_e87, 4), 76u);
                float slope = (((_e91 > 0.5) ? 1.0 : -1.0) * (0.38 + (0.5 * fract((_e91 * 7.0)))));
                int _e105 = k_30;
                float _e106 = op_wig(seed_26, _e105, ub_2);
                int _e112 = k_30;
                float _e118 = op_vn(seed_26, vec2((u_44 / 3.3), (float(_e112) * 11.0)), 77u);
                float vb = ((_e106 + ((u_44 - ub_2) * slope)) + ((_e118 - 0.5) * 3.6));
                d_10 = max(abs((v_15 - vb)), ((u_44 - ub_2) - 22.0));
                float _e133 = op_smooth(0.0, 22.0, (u_44 - ub_2));
                w_5 = (0.58 * (1.0 - (0.7 * _e133)));
                float _e140 = d_10;
                float _e141 = w_5;
                float _e144 = best_1.x;
                float _e146 = best_1.y;
                if (((_e140 - _e141) < (_e144 - _e146))) {
                    float _e149 = d_10;
                    float _e150 = w_5;
                    best_1 = vec3(_e149, _e150, u_44);
                }
            }
        }
    }
    vec3 _e155 = best_1;
    return _e155;
}

float op_pit_on(float time_8) {
    float _e3 = op_smooth(3.6, 6.5, time_8);
    float _e6 = op_smooth(43.0, 51.0, time_8);
    return (_e3 * (1.0 - _e6));
}

vec2 op_vent(uint seed_27, int k_31) {
    int arm = (k_31 % 6);
    vec2 _e4 = op_arm(seed_27, arm);
    float _e8 = op_h(seed_27, ivec2(k_31, 5), 78u);
    float u_45 = (12.0 + (48.0 * _e8));
    float _e13 = op_wig(seed_27, arm, u_45);
    return ((_e4 * u_45) + (vec2(-(_e4.y), _e4.x) * _e13));
}

OpVol op_fumes(vec3 rd_17, float tmax_4, vec3 C_11, float pit_6, float time_9, uint seed_28, float jit_2, OpLight lt_2) {
    OpVol out_2 = OpVol(vec3(0.0), 0.0, 0.0);
    bool local_106 = false;
    float tw_2 = 0.0;
    float ws_2 = 0.0;
    int k_32 = 0;
    int j_3 = 0;
    OpVol _e8 = op_none();
    out_2 = _e8;
    float _e10 = op_pit_on(time_9);
    if ((_e10 <= 0.001)) {
        OpVol _e13 = out_2;
        return _e13;
    }
    vec2 _e24 = op_drum(rd_17, C_11.xz, 80.0, ((C_11.y + pit_6) - 8.0), ((C_11.y + pit_6) + 52.0));
    if (!((_e24.y <= _e24.x))) {
        local_106 = (_e24.x >= tmax_4);
    } else {
        local_106 = true;
    }
    bool _e34 = local_106;
    if (_e34) {
        OpVol _e35 = out_2;
        return _e35;
    }
    int _e234;
    for (;; _e234 = k_32, k_32 = (_e234 + 1)) {
        int _e42 = k_32;
        if ((_e42 < 6)) {
        } else {
            break;
        }
        {
            int _e46 = k_32;
            vec2 _e51 = op_vent(seed_28, ((_e46 * 5) + 1));
            vec2 at_10 = (C_11.xz + _e51);
            float floor_y_1 = ((C_11.y + pit_6) - 4.0);
            vec2 _e60 = op_drum(rd_17, at_10, 11.0, floor_y_1, (floor_y_1 + 52.0));
            float t1_3 = min(_e60.y, tmax_4);
            if ((t1_3 <= _e60.x)) {
                continue;
            }
            float ds_2 = ((t1_3 - _e60.x) / 5.0);
            j_3 = 0;
            int _e231;
            for (;; _e231 = j_3, j_3 = (_e231 + 1)) {
                int _e71 = j_3;
                if ((_e71 < 5)) {
                } else {
                    break;
                }
                {
                    int _e75 = j_3;
                    float t_18 = (_e60.x + ((float(_e75) + jit_2) * ds_2));
                    vec3 p_41 = (rd_17 * t_18);
                    float y_4 = (p_41.y - floor_y_1);
                    float u_46 = clamp((y_4 / 52.0), 0.0, 1.0);
                    int _e91 = k_32;
                    int _e102 = k_32;
                    vec2 sway = ((vec2(sin((((y_4 * 0.12) - (time_9 * 0.9)) + (float(_e91) * 2.0))), cos((((y_4 * 0.09) - (time_9 * 0.7)) + float(_e102)))) * (1.0 + (6.0 * u_46))) + (((vec2(3.0, 1.5) * u_46) * u_46) * 3.0));
                    float rad = (1.6 + (6.0 * u_46));
                    float rr_2 = (length(((p_41.xz - at_10) - sway)) / rad);
                    if ((rr_2 >= 1.5)) {
                        continue;
                    }
                    vec3 q_30 = vec3((p_41.x - at_10.x), (y_4 - (time_9 * 5.0)), (p_41.z - at_10.y));
                    int _e143 = k_32;
                    float _e149 = gnoise3_(((q_30 * 0.34) + vec3((float(_e143) * 9.0))));
                    float _e164 = op_smooth(0.0, 0.08, u_46);
                    float den_8 = (((clamp((((_e149 - 0.42) - ((0.2 * rr_2) * rr_2)) * 5.0), 0.0, 1.0) * (1.0 - u_46)) * _e164) * _e10);
                    if ((den_8 <= 0.003)) {
                        continue;
                    }
                    float a_33 = ((1.0 - exp(((-(den_8) * min(ds_2, 5.0)) * 0.24))) * smoothstep(3.0, 20.0, t_18));
                    vec3 c_53 = ((vec3(0.115, 0.095, 0.085) * ((lt_2.amb * 1.2) + (lt_2.key * (0.2 + (0.6 * u_46))))) + (vec3(1.5, 0.36, 0.045) * exp((-(y_4) * 0.16))));
                    vec3 _e208 = out_2.rgb;
                    float _e210 = out_2.tr;
                    out_2.rgb = (_e208 + ((_e210 * a_33) * c_53));
                    float _e214 = tw_2;
                    float _e216 = out_2.tr;
                    tw_2 = (_e214 + ((_e216 * a_33) * t_18));
                    float _e220 = ws_2;
                    float _e222 = out_2.tr;
                    ws_2 = (_e220 + (_e222 * a_33));
                    float _e226 = out_2.tr;
                    out_2.tr = (_e226 * (1.0 - a_33));
                }
            }
        }
    }
    float _e236 = ws_2;
    if ((_e236 > 0.0)) {
        float _e240 = tw_2;
        float _e241 = ws_2;
        out_2.t = (_e240 / _e241);
    }
    OpVol _e243 = out_2;
    return _e243;
}

OpVol op_volumes(vec2 uv_4, vec3 rel_3, vec3 rd_18, float scene_len_3, bool sky_3, float jit_3) {
    bool local_107 = false;
    bool local_108 = false;
    vec4 loc_3 = vec4(0.0);
    bool local_109 = false;
    OpVol great = OpVol(vec3(0.0), 0.0, 0.0);
    bool local_110 = false;
    OpVol v_6 = OpVol(vec3(0.0), 0.0, 0.0);
    float _e6 = now();
    if (!((_e6 <= 0.0))) {
        uint _e12 = md_len();
        local_107 = (_e12 < 508u);
    } else {
        local_107 = true;
    }
    bool _e16 = local_107;
    if (_e16) {
        OpVol _e17 = op_none();
        return _e17;
    }
    float _e18 = seed_v();
    uint seed_35 = uint((_e18 + 0.5));
    float _e22 = anchor_x();
    float _e23 = block_y();
    float _e26 = anchor_z();
    vec4 _e30 = _group_0_binding_4_fs.camera_position;
    vec3 _e33 = camera_rest();
    vec3 C_12 = ((vec3(_e22, (_e23 + 1.0), _e26) - _e30.xyz) - _e33);
    float _e36 = op_f(0);
    bool have_1 = (_e36 > 1.0);
    if (have_1) {
        float _e42 = op_f(2);
        local_108 = (_e42 > 0.5);
    } else {
        local_108 = false;
    }
    bool terrain = local_108;
    float _e48 = op_f(149);
    float pit_7 = (terrain ? min(_e48, 0.0) : 0.0);
    if (!(sky_3)) {
        local_109 = (scene_len_3 < 900.0);
    } else {
        local_109 = false;
    }
    bool _e62 = local_109;
    if (_e62) {
        vec4 _e65 = _group_0_binding_4_fs.resolution;
        vec2 px_6 = (_e65.zw * 2.0);
        float _e77 = depth_at((uv_4 + vec2(px_6.x, 0.0)));
        vec3 _e78 = world_offset((uv_4 + vec2(px_6.x, 0.0)), _e77);
        vec3 a_34 = (_e78 - rel_3);
        float _e88 = depth_at((uv_4 + vec2(0.0, px_6.y)));
        vec3 _e89 = world_offset((uv_4 + vec2(0.0, px_6.y)), _e88);
        vec3 b_25 = (_e89 - rel_3);
        vec3 nr_1 = normalize(cross(a_34, b_25));
        loc_3 = vec4(rel_3.xz, rel_3.y, smoothstep(0.45, 0.8, abs(nr_1.y)));
    }
    OpLight _e101 = op_light(C_12, _e6);
    OpVol _e102 = op_none();
    great = _e102;
    if (have_1) {
        float _e105 = op_f(151);
        float b_26 = (_e6 - _e105);
        if ((b_26 > 0.0)) {
            local_110 = (b_26 < 14.3);
        } else {
            local_110 = false;
        }
        bool _e114 = local_110;
        if (_e114) {
            OpBig _e115 = op_big(C_12, _e6, seed_35);
            vec4 _e116 = loc_3;
            OpVol _e117 = op_blast(rd_18, scene_len_3, _e115, jit_3, _e101, pit_7, _e116);
            great = _e117;
        }
    }
    float _e119 = great.t;
    float _e124 = great.tr;
    float far_4 = ((_e124 < 0.12) ? min(scene_len_3, (_e119 + 12.0)) : scene_len_3);
    int _e128 = op_gather(rd_18, far_4, C_12, pit_7, _e6, seed_35, have_1);
    OpVol _e129 = great;
    vec4 _e130 = loc_3;
    OpVol _e131 = op_smoke(rd_18, far_4, _e128, jit_3, _e101, C_12, pit_7, _e130);
    OpVol _e132 = op_join(_e129, _e131);
    v_6 = _e132;
    if (terrain) {
        OpVol _e134 = v_6;
        OpVol _e135 = op_fumes(rd_18, far_4, C_12, pit_7, _e6, seed_35, jit_3, _e101);
        OpVol _e136 = op_join(_e134, _e135);
        v_6 = _e136;
    }
    OpVol _e137 = v_6;
    return _e137;
}

float op_behind(OpVol v_7, float at_1, float least) {
    float _e10 = op_smooth(-6.0, 8.0, (at_1 - v_7.t));
    return mix(1.0, mix(v_7.tr, 1.0, least), _e10);
}

vec3 op_fly(vec3 O, vec3 v_8, float s_4, float grav, float k_33) {
    float e_24 = ((1.0 - exp((-(k_33) * s_4))) / k_33);
    return ((O + ((v_8 + vec3(0.0, (grav / k_33), 0.0)) * e_24)) - vec3(0.0, ((grav / k_33) * s_4), 0.0));
}

vec3 op_throw(vec3 col_2, vec3 rd_19, vec3 O_1, float tau_1, int count, float speed, float burning, float size, uint id_2, float scene_len_4, OpVol v_9) {
    vec3 c_24 = vec3(0.0);
    int j_4 = 0;
    bool local_111 = false;
    bool local_112 = false;
    c_24 = col_2;
    float _e17 = _group_0_binding_4_fs.view_params.w;
    float _e21 = _group_0_binding_4_fs.resolution.y;
    float px_a_2 = (_e17 / _e21);
    float hot_s = max((tau_1 - 0.2475), 0.0);
    float cold_s = max((tau_1 - 0.0315), 0.0);
    float hot_e = ((1.0 - exp((-(0.34) * hot_s))) / 0.34);
    float cold_e = ((1.0 - exp((-(0.34) * cold_s))) / 0.34);
    float seed_f = fract((float((id_2 % 4096u)) * 0.1031));
    int _e320;
    for (;; _e320 = j_4, j_4 = (_e320 + 1)) {
        int _e51 = j_4;
        if ((_e51 < count)) {
        } else {
            break;
        }
        {
            int _e53 = j_4;
            float fj = float(_e53);
            float h1_ = fract(((fj * 0.618034) + (seed_f * 7.13)));
            float h2_1 = fract(((fj * 0.754878) + (seed_f * 3.77)));
            float h3_ = fract((((fj * 0.56984) + (seed_f * 5.29)) + (h1_ * 0.37)));
            int _e76 = j_4;
            float az = ((float(_e76) + h1_) * 2.399963);
            float el = (0.28 + (1.12 * h2_1));
            float sp = (speed * (0.45 + (0.65 * h3_)));
            vec3 vel = (vec3((cos(az) * cos(el)), sin(el), (sin(az) * cos(el))) * sp);
            bool hot_3 = (fract((h1_ * 13.7)) < burning);
            float lag_4 = (hot_3 ? 0.55 : 0.07);
            float e_25 = (hot_3 ? hot_e : cold_e);
            vec3 mid_1 = ((O_1 + ((vel + vec3(0.0, (24.0 / 0.34), 0.0)) * e_25)) - vec3(0.0, ((24.0 / 0.34) * (hot_3 ? hot_s : cold_s)), 0.0));
            vec3 near_4 = ((rd_19 * max(dot(rd_19, mid_1), 0.0)) - mid_1);
            float reach_3 = ((((sp + 20.0) * lag_4) * 0.6) + 5.0);
            if (!((mid_1.y < (O_1.y - 6.0)))) {
                local_111 = (dot(near_4, near_4) > (reach_3 * reach_3));
            } else {
                local_111 = true;
            }
            bool _e145 = local_111;
            if (_e145) {
                continue;
            }
            vec3 _e146 = op_fly(O_1, vel, tau_1, 24.0, 0.34);
            vec3 _e150 = op_fly(O_1, vel, max((tau_1 - lag_4), 0.0), 24.0, 0.34);
            vec3 _e151 = ray_seg(rd_19, mid_1, _e146);
            vec3 _e152 = ray_seg(rd_19, _e150, mid_1);
            vec2 sd_4 = ((_e151.x < _e152.x) ? vec2(_e151.x, _e151.y) : vec2(_e152.x, _e152.y));
            if (!((sd_4.y <= 0.0))) {
                local_112 = (sd_4.y > (scene_len_4 + 0.5));
            } else {
                local_112 = true;
            }
            bool _e174 = local_112;
            if (_e174) {
                continue;
            }
            float _e177 = op_behind(v_9, sd_4.y, 0.12);
            float back = ((_e151.x < _e152.x) ? (0.5 * (1.0 - _e151.z)) : (0.5 + (0.5 * (1.0 - _e152.z))));
            float w_19 = max(((px_a_2 * sd_4.y) * 0.85), (size * (0.55 + (0.9 * fract((h2_1 * 7.3))))));
            if (hot_3) {
                float burn = exp((-(tau_1) / (0.8 + (1.9 * h3_))));
                float sw_2 = (w_19 * (1.0 + (4.0 * back)));
                float _e232 = op_smooth(2.4, 4.6, tau_1);
                float sm = (((exp(-(pow((sd_4.x / sw_2), 2.0))) * (1.0 - (back * 0.8))) * (1.0 - _e232)) * smoothstep(0.02, 0.2, back));
                vec3 _e240 = c_24;
                c_24 = mix(_e240, vec3(0.035, 0.027, 0.023), (clamp((sm * 0.85), 0.0, 1.0) * _e177));
                float gl = ((exp(-(pow((sd_4.x / (w_19 * (1.0 - (0.55 * back)))), 2.0))) * pow((1.0 - back), 2.0)) * burn);
                vec3 _e267 = c_24;
                c_24 = (_e267 + ((mix(vec3(5.5, 2.9, 0.7), vec3(2.2, 0.45, 0.04), clamp(((back * 2.5) + (tau_1 * 0.3)), 0.0, 1.0)) * gl) * _e177));
            } else {
                float _e294 = op_smooth(1.6, 2.5, tau_1);
                float cl_5 = ((exp(-(pow((sd_4.x / w_19), 4.0))) * (1.0 - _e294)) * (1.0 - (back * 0.5)));
                vec3 _e303 = c_24;
                c_24 = mix(_e303, (vec3(0.06, 0.036, 0.02) * (0.6 + (0.8 * fract((h3_ * 5.1))))), (clamp(cl_5, 0.0, 1.0) * _e177));
            }
        }
    }
    vec3 _e322 = c_24;
    return _e322;
}

bool op_slab(vec3 o_6, vec3 d_11, vec3 lo_2, vec3 hi_2) {
    vec3 inv_1 = (vec3(1.0) / mix(d_11, vec3(1e-5), lessThan(abs(d_11), vec3(1e-5))));
    vec3 a_35 = ((lo_2 - o_6) * inv_1);
    vec3 b_27 = ((hi_2 - o_6) * inv_1);
    float t0_4 = max(max(min(a_35.x, b_27.x), min(a_35.y, b_27.y)), min(a_35.z, b_27.z));
    float t1_4 = min(min(max(a_35.x, b_27.x), max(a_35.y, b_27.y)), max(a_35.z, b_27.z));
    return (t1_4 > max(t0_4, 0.0));
}

vec3 op_swung(vec3 v_10, float a_16) {
    float s_19 = sin(a_16);
    float c_54 = cos(a_16);
    return vec3(v_10.x, ((v_10.y * c_54) - (v_10.z * s_19)), ((v_10.y * s_19) + (v_10.z * c_54)));
}

float op_jerk(float t_11, float rate, uint k_34) {
    float x_13 = (t_11 * rate);
    int i_41 = int(floor(x_13));
    float _e9 = op_smooth(0.0, 0.34, fract(x_13));
    float _e15 = op_h(913u, ivec2((i_41 - 1), 0), k_34);
    float _e19 = op_h(913u, ivec2(i_41, 0), k_34);
    return mix(_e15, _e19, _e9);
}

OpPose op_pose(float time_10) {
    OpPose o_7 = OpPose(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    float _e3 = op_smooth(35.0, 35.5, time_10);
    float t_19 = (((time_10 * 1.0) + (0.7 * (max((time_10 - 23.0), 0.0) - max((time_10 - 30.0), 0.0)))) + (1.3 * max((time_10 - 35.1), 0.0)));
    float _e28 = op_jerk(t_19, 5.3, 1u);
    float _e33 = op_jerk((t_19 + 0.093), 5.3, 2u);
    float _e36 = op_jerk(time_10, 9.0, 7u);
    float wrench = ((0.4 * (_e36 - 0.5)) * _e3);
    o_7.arm_l = ((0.55 + (1.35 * _e28)) + wrench);
    o_7.arm_r = ((0.55 + (1.35 * _e33)) - wrench);
    o_7.lever_l = (-0.75 + (1.4 * _e28));
    o_7.lever_r = (-0.75 + (1.4 * _e33));
    float _e67 = op_jerk(t_19, 2.9, 3u);
    o_7.yaw = ((floor((_e67 * 2.999)) - 1.0) * 0.95);
    float _e78 = op_jerk(t_19, 4.1, 4u);
    o_7.pitch = ((0.3 * _e78) - 0.24);
    float _e86 = op_jerk(t_19, 2.3, 5u);
    o_7.bend = ((0.06 + (0.34 * _e86)) + (0.1 * _e3));
    float _e97 = op_jerk(t_19, 1.9, 6u);
    o_7.sway = ((_e97 - 0.5) * (0.26 + (0.14 * _e3)));
    o_7.twist = ((_e28 - _e33) * 0.5);
    OpPose _e109 = o_7;
    return _e109;
}

vec3 op_trunk(vec3 v_11, OpPose q_13) {
    float c_55 = cos(q_13.twist);
    float s_20 = sin(q_13.twist);
    vec3 a_36 = vec3(((v_11.x * c_55) - (v_11.z * s_20)), v_11.y, ((v_11.x * s_20) + (v_11.z * c_55)));
    float cs = cos(q_13.sway);
    float ss = sin(q_13.sway);
    vec3 _e36 = op_swung(vec3(((a_36.x * cs) - (a_36.y * ss)), ((a_36.x * ss) + (a_36.y * cs)), a_36.z), -(q_13.bend));
    return _e36;
}

bool op_man(vec3 o_8, vec3 d_12, OpPose q_14) {
    bool local_113 = false;
    int k_35 = 0;
    bool local_114 = false;
    bool local_115 = false;
    int k_36 = 0;
    bool _e11 = op_slab(o_8, d_12, vec3(-11.0, 11.0, 8.0), vec3(11.0, 14.0, 12.5));
    if (!(_e11)) {
        bool _e23 = op_slab(o_8, d_12, vec3(-3.0, -1.0, 9.0), vec3(3.0, 11.0, 11.5));
        local_113 = _e23;
    } else {
        local_113 = true;
    }
    bool _e25 = local_113;
    if (_e25) {
        return true;
    }
    int _e77;
    for (;; _e77 = k_35, k_35 = (_e77 + 1)) {
        int _e29 = k_35;
        if ((_e29 < 2)) {
        } else {
            break;
        }
        {
            int _e32 = k_35;
            vec3 at_11 = vec3(((_e32 == 1) ? 7.0 : -7.0), 13.5, 9.5);
            int _e43 = k_35;
            float a_37 = ((_e43 == 1) ? q_14.lever_r : q_14.lever_l);
            vec3 _e49 = op_swung((o_8 - at_11), -(a_37));
            vec3 _e51 = op_swung(d_12, -(a_37));
            bool _e60 = op_slab(_e49, _e51, vec3(-0.7, 0.0, -0.7), vec3(0.7, 6.5, 0.7));
            if (!(_e60)) {
                bool _e72 = op_slab(_e49, _e51, vec3(-1.5, 5.5, -1.5), vec3(1.5, 8.5, 1.5));
                local_114 = _e72;
            } else {
                local_114 = true;
            }
            bool _e74 = local_114;
            if (_e74) {
                return true;
            }
        }
    }
    bool _e87 = op_slab(o_8, d_12, vec3(-4.1, 0.0, -2.0), vec3(-0.5, 12.0, 2.0));
    if (!(_e87)) {
        bool _e99 = op_slab(o_8, d_12, vec3(0.5, 0.0, -2.0), vec3(4.1, 12.0, 2.0));
        local_115 = _e99;
    } else {
        local_115 = true;
    }
    bool _e101 = local_115;
    if (_e101) {
        return true;
    }
    vec3 _e108 = op_trunk((o_8 - vec3(0.0, 12.0, 0.0)), q_14);
    vec3 _e109 = op_trunk(d_12, q_14);
    bool _e118 = op_slab(_e108, _e109, vec3(-4.0, 0.0, -2.0), vec3(4.0, 12.0, 2.0));
    if (_e118) {
        return true;
    }
    int _e156;
    for (;; _e156 = k_36, k_36 = (_e156 + 1)) {
        int _e122 = k_36;
        if ((_e122 < 2)) {
        } else {
            break;
        }
        {
            int _e125 = k_36;
            vec3 sh_1 = vec3(((_e125 == 1) ? 6.1 : -6.1), 10.0, 0.0);
            int _e136 = k_36;
            float a_38 = (((_e136 == 1) ? q_14.arm_r : q_14.arm_l) + q_14.bend);
            vec3 _e143 = op_swung((_e108 - sh_1), a_38);
            vec3 _e144 = op_swung(_e109, a_38);
            bool _e153 = op_slab(_e143, _e144, vec3(-1.8, -12.0, -1.8), vec3(1.8, 2.0, 1.8));
            if (_e153) {
                return true;
            }
        }
    }
    float c_56 = cos(q_14.yaw);
    float s_21 = sin(q_14.yaw);
    vec3 ho = (_e108 - vec3(0.0, 12.5, 0.0));
    vec3 hy_2 = vec3(((ho.x * c_56) - (ho.z * s_21)), ho.y, ((ho.x * s_21) + (ho.z * c_56)));
    vec3 dy = vec3(((_e109.x * c_56) - (_e109.z * s_21)), _e109.y, ((_e109.x * s_21) + (_e109.z * c_56)));
    vec3 _e192 = op_swung(hy_2, q_14.pitch);
    vec3 _e194 = op_swung(dy, q_14.pitch);
    bool _e203 = op_slab(_e192, _e194, vec3(-4.0, 0.0, -4.0), vec3(4.0, 8.0, 4.0));
    return _e203;
}

float op_figure(vec3 rd_20, vec3 S, float r_10, float time_11) {
    bool local_116 = false;
    bool local_117 = false;
    float hit_3 = 0.0;
    int k_37 = 0;
    float along_2 = dot(rd_20, S);
    if (!((r_10 < 1.0))) {
        local_116 = (along_2 <= 0.0);
    } else {
        local_116 = true;
    }
    bool _e13 = local_116;
    if (!(_e13)) {
        local_117 = (length(((rd_20 * along_2) - S)) > (r_10 * 0.97));
    } else {
        local_117 = true;
    }
    bool _e24 = local_117;
    if (_e24) {
        return 0.0;
    }
    float _e26 = wing_a();
    float face_2 = (_e26 + 1.15);
    vec3 f_34 = vec3(cos(face_2), 0.0, sin(face_2));
    vec3 side_4 = vec3(f_34.z, 0.0, -(f_34.x));
    float unit = ((r_10 * 1.42) / 32.0);
    vec3 o0_ = -(S);
    vec3 o_14 = ((vec3(dot(o0_, side_4), o0_.y, dot(o0_, f_34)) / vec3(unit)) + vec3(0.0, 17.0, 3.5));
    OpPose _e54 = op_pose(time_11);
    float _e58 = _group_0_binding_4_fs.view_params.w;
    float _e62 = _group_0_binding_4_fs.resolution.y;
    float px_a_3 = (_e58 / _e62);
    vec3 right = normalize(cross(rd_20, vec3(0.0, 1.0, 0.001)));
    vec3 top_1 = cross(right, rd_20);
    int _e118;
    for (;; _e118 = k_37, k_37 = (_e118 + 1)) {
        int _e75 = k_37;
        if ((_e75 < 4)) {
        } else {
            break;
        }
        {
            int _e78 = k_37;
            int _e86 = k_37;
            vec2 j_7 = (vec2((((_e78 & 1) == 1) ? 1.3 : -1.3), ((_e86 > 1) ? 1.3 : -1.3)) * px_a_3);
            vec3 ray = normalize(((rd_20 + (right * (j_7.x + (j_7.y * 0.3)))) + (top_1 * (j_7.y - (j_7.x * 0.3)))));
            vec3 d_29 = vec3(dot(ray, side_4), ray.y, dot(ray, f_34));
            bool _e113 = op_man(o_14, d_29, _e54);
            if (_e113) {
                float _e114 = hit_3;
                hit_3 = (_e114 + 0.25);
            }
        }
    }
    float _e120 = hit_3;
    return _e120;
}

float op_wild(float time_12) {
    float _e3 = op_smooth(22.8, 27.5, time_12);
    float _e10 = op_smooth(34.8, 36.2, time_12);
    return ((0.22 + (0.48 * _e3)) + (0.3 * _e10));
}

float op_run(float t_12, float a_17, float b_11) {
    float u_47 = clamp(((t_12 - a_17) / (b_11 - a_17)), 0.0, 1.0);
    return (((b_11 - a_17) * (((u_47 * u_47) * u_47) - ((((0.5 * u_47) * u_47) * u_47) * u_47))) + max((t_12 - b_11), 0.0));
}

float op_boil(float time_13) {
    float _e5 = op_run(time_13, 23.0, 27.0);
    float _e11 = op_run(time_13, 35.0, 36.0);
    return (((0.24 * time_13) + (0.5 * _e5)) + (0.7 * _e11));
}

vec2 op_skin(vec3 n_7, float ph_1, float wild, bool fine) {
    float h_4 = 0.0;
    float _e12 = gnoise3_(((n_7 * 1.9) + vec3((ph_1 * 0.8), 0.0, 0.0)));
    float _e22 = gnoise3_(((n_7 * 1.9) + vec3(5.2, (-(ph_1) * 0.7), 1.3)));
    vec2 w_20 = (vec2(_e12, _e22) - vec2(0.5));
    vec3 q_31 = (n_7 + (vec3(w_20.x, w_20.y, (-(w_20.x) - w_20.y)) * (0.17 + (0.08 * wild))));
    float _e50 = gnoise3_(((q_31 * 2.5) + vec3(0.0, (-(ph_1) * 0.75), (ph_1 * 0.4))));
    float _e61 = gnoise3_(((q_31 * 4.4) + vec3((-(ph_1) * 1.3), (ph_1 * 0.6), 3.0)));
    float folds = (_e61 - 0.5);
    float mid_2 = clamp(((sqrt(((folds * folds) + 0.004)) * 3.4) - 0.1), 0.0, 1.0);
    h_4 = (((_e50 - 0.5) * 2.4) + ((mid_2 - 0.45) * (0.4 + (0.25 * wild))));
    if ((wild > 0.3)) {
        float _e88 = h_4;
        float _e99 = gnoise3_(((q_31 * 8.5) + vec3((ph_1 * 2.6), (-(ph_1) * 1.9), 0.0)));
        h_4 = (_e88 + (((_e99 - 0.5) * 1.1) * (wild - 0.3)));
    }
    if (!(fine)) {
        float _e109 = h_4;
        return vec2(clamp(_e109, -1.0, 1.1), 0.0);
    }
    float _e125 = gnoise3_(((q_31 * 10.5) + vec3((ph_1 * 2.0), 0.0, (-(ph_1) * 1.6))));
    float g1_ = clamp((abs((_e125 - 0.5)) * 3.6), 0.0, 1.0);
    float _e140 = gnoise3_(((q_31 * 22.0) + vec3(0.0, (ph_1 * 3.1), 0.0)));
    float _e143 = op_smooth(0.36, 0.26, _e50);
    float spot = (_e143 * (1.0 - (0.5 * wild)));
    float heat_4 = ((((((0.4 + ((_e50 - 0.5) * 0.8)) + ((mid_2 - 0.45) * 0.26)) + ((g1_ - 0.45) * 0.36)) + ((_e140 - 0.5) * 0.5)) - (0.16 * spot)) + (0.03 * wild));
    float _e176 = h_4;
    return vec2(clamp(_e176, -1.0, 1.1), clamp(heat_4, 0.0, 1.0));
}

OpStar op_star(vec3 rd_21, vec3 S_1, float r_11, float time_14, float px_a, float tmax_5) {
    OpStar out_3 = OpStar(vec3(0.0), 0.0, 60000.0, 0.0, 0.0);
    bool local_118 = false;
    float t_13 = 0.0;
    float miss = 1000000000.0;
    vec3 n_8 = vec3(0.0, 1.0, 0.0);
    float stands = 0.0;
    int k_38 = 0;
    bool local_119 = false;
    vec3 c_25 = vec3(0.0);
    float _e14 = op_wild(time_14);
    float _e15 = op_boil(time_14);
    float amp_1 = (0.085 + (0.17 * _e14));
    vec2 _e25 = op_ball(rd_21, S_1, (r_11 * (1.0 + (amp_1 * 1.15))));
    if (!((_e25.x > _e25.y))) {
        local_118 = (_e25.x >= tmax_5);
    } else {
        local_118 = true;
    }
    bool _e35 = local_118;
    if (_e35) {
        OpStar _e36 = out_3;
        return _e36;
    }
    t_13 = _e25.x;
    int _e96;
    for (;; _e96 = k_38, k_38 = (_e96 + 1)) {
        int _e50 = k_38;
        if ((_e50 < 36)) {
        } else {
            break;
        }
        {
            float _e53 = t_13;
            vec3 v_16 = ((rd_21 * _e53) - S_1);
            float l_9 = length(v_16);
            vec3 dir_5 = (v_16 / vec3(max(l_9, 0.001)));
            vec2 _e62 = op_skin(dir_5, _e15, _e14, false);
            float h_14 = _e62.x;
            float d_30 = (l_9 - (r_11 * (1.0 + (amp_1 * h_14))));
            float _e69 = t_13;
            float _e73 = miss;
            if (((d_30 / max(_e69, 1.0)) < _e73)) {
                float _e75 = t_13;
                miss = (d_30 / max(_e75, 1.0));
                n_8 = dir_5;
                stands = h_14;
                float _e80 = t_13;
                out_3.t = _e80;
            }
            if ((d_30 < (r_11 * 0.006))) {
                miss = 0.0;
                break;
            }
            float _e85 = t_13;
            t_13 = (_e85 + max((d_30 * 0.42), (r_11 * 0.008)));
            float _e92 = t_13;
            if ((_e92 > _e25.y)) {
                break;
            }
        }
    }
    float _e101 = miss;
    out_3.cover = (1.0 - smoothstep(0.0, (px_a * 1.6), _e101));
    float _e107 = out_3.cover;
    if (!((_e107 <= 0.0))) {
        float _e114 = out_3.t;
        local_119 = (_e114 >= tmax_5);
    } else {
        local_119 = true;
    }
    bool _e117 = local_119;
    if (_e117) {
        out_3.cover = 0.0;
        OpStar _e120 = out_3;
        return _e120;
    }
    vec3 _e121 = n_8;
    vec2 _e123 = op_skin(_e121, _e15, _e14, true);
    float heat_5 = _e123.y;
    vec3 _e125 = n_8;
    float mu = max(dot(_e125, -(rd_21)), 0.0);
    out_3.heat = heat_5;
    out_3.mu = mu;
    float _e142 = op_smooth(0.08, 0.4, heat_5);
    c_25 = mix(vec3(0.55, 0.075, 0.005), vec3(1.1, 0.33, 0.022), _e142);
    vec3 _e145 = c_25;
    float _e152 = op_smooth(0.4, 0.64, heat_5);
    c_25 = mix(_e145, vec3(1.55, 0.76, 0.085), _e152);
    vec3 _e154 = c_25;
    float _e161 = op_smooth(0.64, 0.95, heat_5);
    c_25 = mix(_e154, vec3(2.7, 2.0, 0.8), _e161);
    vec3 _e163 = c_25;
    float _e170 = stands;
    c_25 = (_e163 * ((0.6 + (0.48 * pow(mu, 0.45))) * (0.94 + (0.2 * _e170))));
    vec3 _e177 = c_25;
    c_25 = (_e177 + (vec3(0.9, 0.2, 0.02) * pow((1.0 - mu), 2.0)));
    vec3 _e189 = c_25;
    out_3.rgb = _e189;
    OpStar _e190 = out_3;
    return _e190;
}

vec2 op_loops(vec3 rd_22, vec3 S_2, float r_12, float time_15, float px_a_1, float tmax_6) {
    float glow = 0.0;
    float core_1 = 0.0;
    int k_39 = 0;
    vec3 before = vec3(0.0);
    float best_2 = 0.0;
    float hot_1 = 0.0;
    int j_5 = 0;
    bool local_120 = false;
    float _e6 = op_wild(time_15);
    float _e7 = op_boil(time_15);
    vec2 _e13 = op_ball(rd_22, S_2, (r_12 * (1.9 + (1.1 * _e6))));
    if ((_e13.x > _e13.y)) {
        return vec2(0.0);
    }
    int _e301;
    for (;; _e301 = k_39, k_39 = (_e301 + 1)) {
        int _e25 = k_39;
        if ((_e25 < 7)) {
        } else {
            break;
        }
        {
            int _e28 = k_39;
            int _e37 = k_39;
            float c_57 = ((_e7 * (0.42 + (0.05 * float((_e28 % 3))))) + (float(_e37) * 0.3817));
            float age_3 = fract(c_57);
            int _e45 = k_39;
            ivec2 id_4 = ivec2(int(floor(c_57)), _e45);
            float _e49 = op_h(77u, id_4, 1u);
            float _e52 = op_h(77u, id_4, 2u);
            float _e55 = op_h(77u, id_4, 3u);
            float az_1 = (_e49 * TAU);
            float up_6 = ((_e52 * 1.7) - 0.85);
            vec3 d_31 = vec3((cos(az_1) * sqrt((1.0 - (up_6 * up_6)))), up_6, (sin(az_1) * sqrt((1.0 - (up_6 * up_6)))));
            vec3 e0_ = normalize(cross(d_31, vec3(0.31, 0.83, -0.46)));
            vec3 e_26 = ((e0_ * cos((_e55 * 3.0))) + (cross(d_31, e0_) * sin((_e55 * 3.0))));
            float _e93 = op_smooth(0.0, 0.18, age_3);
            float _e96 = op_smooth(0.62, 1.0, age_3);
            float live = (_e93 * (1.0 - _e96));
            if ((live <= 0.01)) {
                continue;
            }
            float high = ((r_12 * (0.3 + ((0.62 * _e6) * (0.4 + (0.9 * _e52))))) * (0.45 + (1.0 * age_3)));
            float half_a = (0.24 + (0.34 * _e55));
            before = S_2;
            best_2 = 0.0;
            hot_1 = 0.0;
            j_5 = 0;
            int _e290;
            for (;; _e290 = j_5, j_5 = (_e290 + 1)) {
                int _e128 = j_5;
                if ((_e128 <= 12)) {
                } else {
                    break;
                }
                {
                    int _e131 = j_5;
                    float u_48 = (float(_e131) / 12.0);
                    float a_39 = (((u_48 - 0.5) * 2.0) * half_a);
                    vec3 way_1 = ((d_31 * cos(a_39)) + (e_26 * sin(a_39)));
                    int _e147 = k_39;
                    float _e157 = gnoise3_(vec3(((u_48 * 2.2) + (float(_e147) * 9.0)), (_e7 * 2.4), float(id_4.x)));
                    float ragged = (_e157 - 0.5);
                    vec3 side_5 = ((((cross(d_31, e_26) * ragged) * r_12) * (0.2 + (0.3 * _e6))) * sin((u_48 * 3.14159)));
                    vec3 here = ((S_2 + (way_1 * ((r_12 * 0.97) + ((high * pow(sin((u_48 * 3.14159)), 0.8)) * (1.0 + (0.22 * ragged)))))) + side_5);
                    int _e189 = j_5;
                    if ((_e189 > 0)) {
                        vec3 _e192 = before;
                        vec3 _e193 = ray_seg(rd_22, _e192, here);
                        if ((_e193.y > 0.0)) {
                            local_120 = (_e193.y < tmax_6);
                        } else {
                            local_120 = false;
                        }
                        bool _e202 = local_120;
                        if (_e202) {
                            int _e203 = j_5;
                            float at_12 = ((float((_e203 - 1)) + _e193.z) / 12.0);
                            int _e216 = k_39;
                            float _e225 = gnoise3_(vec3(((at_12 * 8.0) - (_e7 * 5.0)), (float(_e216) * 3.7), (float(id_4.x) * 1.3)));
                            float thick_1 = (r_12 * ((0.022 + (0.06 * pow((abs((at_12 - 0.5)) * 2.0), 2.0))) + (0.09 * max((_e225 - 0.5), 0.0))));
                            float wd = max(thick_1, ((px_a_1 * _e193.y) * 0.8));
                            float x_14 = (_e193.x / wd);
                            float full = clamp(((_e225 * 2.6) - 0.65), 0.0, 1.0);
                            float _e257 = best_2;
                            best_2 = max(_e257, ((exp(((-(x_14) * x_14) * 0.3)) * min(((thick_1 / wd) * 1.6), 1.0)) * (0.35 + (0.65 * full))));
                            float _e275 = hot_1;
                            hot_1 = max(_e275, ((exp(((-(x_14) * x_14) * 2.2)) * min(((thick_1 / wd) * 1.4), 1.0)) * full));
                        }
                    }
                    before = here;
                }
            }
            float _e292 = glow;
            float _e293 = best_2;
            glow = (_e292 + (_e293 * live));
            float _e296 = core_1;
            float _e297 = hot_1;
            core_1 = (_e296 + (_e297 * live));
        }
    }
    float _e303 = glow;
    float _e304 = core_1;
    return vec2(_e303, _e304);
}

vec2 op_kn(uint seed_29, vec2 p_33, uint k_40) {
    vec2 v_12[4] = vec2[4](vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0));
    uint c_26 = 0u;
    vec2 fi_11 = floor(p_33);
    vec2 f_35 = (p_33 - fi_11);
    ivec2 i_42 = ivec2(fi_11);
    uvec2 q_32 = uvec2(i_42);
    uint s_22 = (seed_29 ^ (k_40 * 2654435769u));
    uint _e44;
    for (;; _e44 = c_26, c_26 = (_e44 + 1u)) {
        uint _e14 = c_26;
        if ((_e14 < 4u)) {
        } else {
            break;
        }
        {
            uint _e18 = c_26;
            uint _e23 = c_26;
            uint _e27 = pcg(s_22);
            uint _e29 = pcg(((q_32.y + (_e23 >> 1u)) ^ _e27));
            uint _e31 = pcg(((q_32.x + (_e18 & 1u)) ^ _e29));
            uint _e32 = c_26;
            v_12[_e32] = (vec2(float((_e31 & 65535u)), float((_e31 >> 16u))) * 1.5259022e-5);
        }
    }
    vec2 _e47 = v_12[0];
    vec2 _e49 = v_12[1];
    vec2 _e53 = v_12[2];
    vec2 _e55 = v_12[3];
    return mix(mix(_e47, _e49, f_35.x), mix(_e53, _e55, f_35.x), f_35.y);
}

vec2 op_jag(uint seed_30, vec2 p_34) {
    vec2 b_28 = vec2(((0.8 * p_34.x) - (0.6 * p_34.y)), ((0.6 * p_34.x) + (0.8 * p_34.y)));
    vec2 c_58 = vec2(((0.28 * p_34.x) - (0.96 * p_34.y)), ((0.96 * p_34.x) + (0.28 * p_34.y)));
    vec2 _e36 = op_kn(seed_30, (p_34 / vec2(4.3)), 100u);
    vec2 _e46 = op_kn(seed_30, (b_28 / vec2(1.5)), 101u);
    vec2 _e57 = op_kn(seed_30, (c_58 / vec2(0.55)), 102u);
    return ((((_e36 - vec2(0.5)) * 2.0) + ((_e46 - vec2(0.5)) * 0.95)) + ((_e57 - vec2(0.5)) * 0.36));
}

OpSplit op_split(vec2 qj, uint seed_31, float time_16, float age_1, float swell) {
    OpSplit best_3 = OpSplit(99.0, 0.0, 99.0);
    float score = 99.0;
    int k_41 = 0;
    bool local_121 = false;
    if ((age_1 > 0.0)) {
        float _e14 = op_line(seed_31, qj);
        float h_15 = ((0.03 + (0.34 * swell)) * pow(clamp((age_1 / 0.65), 0.0, 1.0), 0.8));
        best_3 = OpSplit(_e14, h_15, age_1);
        score = (_e14 - h_15);
    }
    float _e28 = op_f(OP_SEG_AT);
    int splits = int(clamp(_e28, 0.0, 128.0));
    int _e112;
    for (;; _e112 = k_41, k_41 = (_e112 + 1)) {
        int _e35 = k_41;
        if ((_e35 < splits)) {
        } else {
            break;
        }
        {
            int _e38 = k_41;
            int at_13 = (833 + (8 * _e38));
            float _e42 = op_f(at_13);
            float _e45 = op_f((at_13 + 1));
            vec2 a_40 = vec2(_e42, _e45);
            float _e49 = op_f((at_13 + 2));
            float _e52 = op_f((at_13 + 3));
            vec2 ab_4 = (vec2(_e49, _e52) - a_40);
            vec2 to_1 = (qj - a_40);
            if (!((abs(to_1.x) > 12.0))) {
                local_121 = (abs(to_1.y) > 12.0);
            } else {
                local_121 = true;
            }
            bool _e68 = local_121;
            if (_e68) {
                continue;
            }
            float u_49 = clamp((dot(to_1, ab_4) / max(dot(ab_4, ab_4), 0.0001)), 0.0, 1.0);
            float d_32 = length((to_1 - (ab_4 * u_49)));
            float _e80 = op_f((at_13 + 4));
            float _e83 = op_f((at_13 + 5));
            float since = (time_16 - mix(_e80, _e83, u_49));
            if ((since <= 0.0)) {
                continue;
            }
            float _e90 = op_f((at_13 + 6));
            float _e93 = op_f((at_13 + 7));
            float h_16 = ((mix(_e90, _e93, u_49) * (0.12 + (0.46 * swell))) * pow(clamp((since / 0.5), 0.0, 1.0), 0.8));
            float _e107 = score;
            if (((d_32 - h_16) < _e107)) {
                best_3 = OpSplit(d_32, h_16, since);
                score = (d_32 - h_16);
            }
        }
    }
    OpSplit _e114 = best_3;
    return _e114;
}

float op_craze(uint seed_32, vec2 p_35) {
    float d1_1 = 9.0;
    float d2_1 = 9.0;
    int y = -1;
    int x_9 = 0;
    vec2 w_21 = (p_35 / vec2(2.3));
    ivec2 i_43 = ivec2(floor(w_21));
    int _e56;
    for (;; _e56 = y, y = (_e56 + 1)) {
        int _e13 = y;
        if ((_e13 <= 1)) {
        } else {
            break;
        }
        {
            x_9 = -1;
            int _e53;
            for (;; _e53 = x_9, x_9 = (_e53 + 1)) {
                int _e18 = x_9;
                if ((_e18 <= 1)) {
                } else {
                    break;
                }
                {
                    int _e21 = x_9;
                    int _e22 = y;
                    ivec2 c_59 = (i_43 + ivec2(_e21, _e22));
                    uvec2 q_33 = uvec2(c_59);
                    uint _e30 = pcg((seed_32 ^ 1821285621u));
                    uint _e32 = pcg((q_33.y ^ _e30));
                    uint _e34 = pcg((q_33.x ^ _e32));
                    vec2 at_14 = (vec2(c_59) + (vec2(float((_e34 & 65535u)), float((_e34 >> 16u))) * 1.5259022e-5));
                    float d_33 = distance(w_21, at_14);
                    float _e47 = d1_1;
                    if ((d_33 < _e47)) {
                        float _e49 = d1_1;
                        d2_1 = _e49;
                        d1_1 = d_33;
                    } else {
                        float _e50 = d2_1;
                        if ((d_33 < _e50)) {
                            d2_1 = d_33;
                        }
                    }
                }
            }
        }
    }
    float _e58 = d2_1;
    float _e59 = d1_1;
    return ((_e58 - _e59) * 1.15);
}

OpCut op_cut(uint seed_33, vec2 c_27) {
    float floor_y = 0.0;
    vec3 _e2 = op_cell(seed_33, c_27);
    if ((_e2.y < 0.0)) {
        return OpCut(-10000.0, false, -10000.0);
    }
    float _e14 = op_f((OP_BASE_AT + int(_e2.y)));
    float e_27 = min(_e2.x, (OP_R - _e2.z));
    float _e30 = op_vn(seed_33, (c_27 / vec2(9.0)), 5u);
    float deep_2 = ((_e14 - (12.0 * smoothstep(0.0, 14.0, e_27))) - (3.0 * _e30));
    float _e45 = op_vn(seed_33, (c_27 / vec2(3.5)), 6u);
    float rim_2 = (((_e14 + 10.0) - (1.4 * (e_27 - 2.0))) + ((_e45 - 0.5) * 3.0));
    floor_y = (floor((max(deep_2, rim_2) + 0.5)) - 3.0);
    if ((e_27 < OP_CRACK)) {
        float _e70 = op_vn(seed_33, (c_27 / vec2(5.5)), 91u);
        float _e80 = op_vn(seed_33, (c_27 / vec2(1.8)), 92u);
        float split = ((max((1.0 - (e_27 / 1.9)), 0.0) * (2.0 + (7.0 * _e70))) + ((_e80 - 0.5) * 3.0));
        float _e86 = floor_y;
        floor_y = (_e86 - clamp(floor((split + 0.5)), 0.0, 8.0));
    }
    float _e94 = floor_y;
    return OpCut(_e94, (e_27 < OP_CRACK), (_e14 + 10.0));
}

vec3 op_fracture(vec3 under, vec3 p_36, vec3 rd_23, vec3 n_9, uint seed_34, float time_17, float px_5) {
    vec3 col_3 = vec3(0.0);
    bool local_122 = false;
    float inside = 0.0;
    float rise_1 = 0.0;
    float under_land = 0.0;
    bool local_123 = false;
    bool local_124 = false;
    bool local_125 = false;
    bool local_126 = false;
    col_3 = under;
    float _e9 = op_arrive(p_36.xz);
    float age_4 = (time_17 - _e9);
    if ((age_4 <= -0.05)) {
        vec3 _e13 = col_3;
        return _e13;
    }
    float _e21 = op_smooth(1.35, 2.0, (under.z / max(under.x, 0.003)));
    float _e29 = op_smooth(-0.25, -0.6, n_9.y);
    float water = max((_e21 * step(under.y, under.z)), _e29);
    if ((water > 0.99)) {
        vec3 _e33 = col_3;
        return _e33;
    }
    float grain = clamp((0.35 + (6.5 * dot(under, vec3(0.3, 0.6, 0.1)))), 0.45, 1.7);
    vec3 _e47 = op_cell(seed_34, p_36.xz);
    float e_28 = min(_e47.x, abs((OP_R - _e47.z)));
    float _e56 = op_smooth(1.5, 2.7, e_28);
    float cuttable = ((1.0 - _e56) * ((_e47.y < 0.0) ? 0.0 : 1.0));
    float _e69 = op_smooth(83.5, 86.0, _e47.z);
    float within = (1.0 - _e69);
    if ((e_28 > 9.0)) {
        local_122 = (length(p_36.xz) > 26.0);
    } else {
        local_122 = false;
    }
    bool _e81 = local_122;
    if (_e81) {
        vec3 _e82 = col_3;
        return _e82;
    }
    float _e87 = op_smooth(0.35, 0.75, abs(n_9.y));
    float side_6 = (1.0 - _e87);
    vec2 at_15 = (p_36.xz + ((side_6 * p_36.y) * vec2(0.83, -0.57)));
    vec2 _e99 = op_jag(seed_34, at_15);
    vec2 q_34 = (p_36.xz + _e99);
    float _e105 = op_vn(seed_34, (at_15 / vec2(3.4)), 103u);
    float _e112 = op_vn(seed_34, (at_15 / vec2(1.15)), 104u);
    float swell_3 = smoothstep(0.26, 0.78, ((_e105 * 0.7) + (_e112 * 0.3)));
    OpSplit _e119 = op_split(q_34, seed_34, time_17, age_4, swell_3);
    float _e129 = gnoise3_(vec3((p_36.x * 0.4), (p_36.z * 0.4), (time_17 * 3.5)));
    float flick_2 = (0.72 + (0.56 * _e129));
    float _e139 = op_vn(seed_34, (p_36.xz / vec2(0.65)), 105u);
    float _e141 = op_f(2);
    float real = ((_e141 > 0.5) ? 1.0 : 0.0);
    float _e149 = op_smooth(0.12, 0.32, age_4);
    float cut = (_e149 * real);
    if ((real > 0.0)) {
        local_123 = (e_28 < 6.0);
    } else {
        local_123 = false;
    }
    bool _e164 = local_123;
    if (_e164) {
        local_124 = (n_9.y > -0.5);
    } else {
        local_124 = false;
    }
    bool _e171 = local_124;
    if (_e171) {
        OpCut _e182 = op_cut(seed_34, floor(((p_36.xz + (n_9.xz * (0.5 * side_6))) + vec2(0.5))));
        rise_1 = (p_36.y - _e182.floor_);
        under_land = (_e182.land - p_36.y);
        float _e191 = op_smooth(1.6, 5.8, e_28);
        float near_5 = (1.0 - _e191);
        if (_e182.crack) {
            local_125 = (n_9.y > 0.5);
        } else {
            local_125 = false;
        }
        bool _e201 = local_125;
        if (_e201) {
            float _e211 = op_smooth(1.08, 1.3, (under.y / max(max(under.x, under.z), 0.002)));
            float _e214 = op_smooth(0.0, 0.06, age_4);
            float _e224 = op_smooth(0.9, 0.35, (p_36.y - min(_e182.floor_, (_e182.land - 0.9))));
            float _e228 = rise_1;
            float _e229 = op_smooth(-0.9, -0.3, _e228);
            inside = ((((_e214 * _e224) * _e229) * (1.0 - _e211)) * near_5);
        } else {
            if (_e182.crack) {
                float _e238 = rise_1;
                float _e239 = op_smooth(-1.0, 0.0, _e238);
                float _e243 = rise_1;
                float _e244 = op_smooth(1.0, 8.0, _e243);
                inside = (((cut * _e239) * (1.0 - _e244)) * near_5);
            }
        }
    }
    float _e249 = inside;
    float _e254 = op_smooth(0.9, 2.4, e_28);
    float _e261 = op_smooth(2.9, 3.6, time_17);
    float lay = (((((1.0 - _e249) * (1.0 - (cut * _e254))) * (1.0 - _e261)) * (1.0 - (0.72 * side_6))) * within);
    if ((lay > 0.001)) {
        local_126 = (_e119.h > 0.001);
    } else {
        local_126 = false;
    }
    bool _e279 = local_126;
    if (_e279) {
        float open = clamp((_e119.since / 0.6), 0.0, 1.0);
        float eff = max(_e119.h, (px_5 * 0.5));
        float cover_1 = clamp(((_e119.h / eff) * 1.15), 0.0, 1.0);
        float _e304 = op_vn(seed_34, (at_15 / vec2(0.23)), 113u);
        float x_15 = (((_e119.d / eff) + ((_e139 - 0.5) * 0.9)) + ((_e304 - 0.5) * 0.6));
        float lip = clamp(((exp(-(pow((((_e119.d - (_e119.h * 1.35)) - 0.2) / (0.4 + (_e119.h * 1.05))), 2.0))) * cover_1) * (0.2 + (1.5 * _e139))), 0.0, 1.0);
        vec3 _e334 = col_3;
        col_3 = (_e334 * (1.0 - ((0.8 * lip) * lay)));
        float _e348 = op_vn(seed_34, (p_36.xz / vec2(3.1)), 106u);
        float _e349 = op_smooth(0.42, 0.66, _e348);
        float _e366 = op_smooth(0.05, 0.5, _e119.since);
        float here_1 = ((_e349 * exp((-(max((_e119.d - _e119.h), 0.0)) / (0.8 + (1.6 * swell_3))))) * _e366);
        if ((here_1 > 0.01)) {
            float _e374 = op_craze(seed_34, q_34);
            float hair = ((((1.0 - smoothstep(0.03, (0.12 + (px_5 * 0.5)), _e374)) * here_1) * clamp((0.35 / max(px_5, 0.35)), 0.0, 1.0)) * lay);
            vec3 _e387 = col_3;
            col_3 = ((_e387 * (1.0 - (0.7 * hair))) + (((vec3(0.75, 0.19, 0.012) * hair) * (1.0 - (0.6 * clamp((_e119.d / 2.5), 0.0, 1.0)))) * flick_2));
        }
        vec3 _e409 = col_3;
        col_3 = (_e409 + ((((((under * vec3(1.2, 0.4, 0.08)) + vec3(0.045, 0.01, 0.001)) * exp((-(_e119.d) / (0.45 + (1.5 * open))))) * open) * (1.0 - (0.75 * lip))) * lay));
        float mouth = ((((1.0 - smoothstep(0.0, 1.6, x_15)) * cover_1) * lay) * cuttable);
        if ((mouth > 0.001)) {
            float _e451 = op_vn(seed_34, (at_15 / vec2(0.42)), 112u);
            float _e462 = op_smooth(0.0, 0.75, x_15);
            vec3 fire_1 = (mix(vec3(0.95, 0.2, 0.008), vec3(0.045, 0.008, 0.002), _e462) * (0.3 + (1.2 * _e451)));
            vec3 _e469 = col_3;
            col_3 = mix(_e469, ((fire_1 * (0.55 + (0.45 * flick_2))) * grain), mouth);
            vec2 down = (p_36.xz + (rd_23.xz * min((0.9 / max(-(rd_23.y), 0.25)), 2.6)));
            vec2 _e489 = op_jag(seed_34, down);
            OpSplit _e491 = op_split((down + _e489), seed_34, time_17, age_4, swell_3);
            float off_6 = (_e491.d / max((_e119.h * 0.3), (px_5 * 0.38)));
            float _e519 = op_smooth(0.15, 0.85, (_e119.h + (0.1 * swell_3)));
            float hot_4 = ((pow((1.0 + (off_6 * off_6)), -1.7) * clamp(((_e119.h * 1.6) / max(px_5, 0.3)), 0.0, 1.0)) * _e519);
            float pin = (pow((1.0 + ((7.0 * off_6) * off_6)), -2.0) * clamp((hot_4 * 3.0), 0.0, 1.0));
            vec3 _e532 = col_3;
            col_3 = (_e532 + ((((((vec3(0.74, 0.42, 0.11) * hot_4) + (vec3(0.75, 0.66, 0.36) * pin)) * mouth) * (0.4 + (0.6 * flick_2))) * (0.45 + (1.1 * _e139))) * (1.0 - (0.7 * side_6))));
        }
        float run = (_e119.d / max(0.16, (px_5 * 0.6)));
        vec3 _e567 = col_3;
        col_3 = (_e567 + (((((vec3(0.95, 0.55, 0.17) * exp(-(pow((_e119.since / 0.1), 2.0)))) * pow((1.0 + (run * run)), -1.6)) * lay) * cuttable) * (0.5 + _e139)));
    }
    float _e594 = op_smooth(3.4, 4.6, time_17);
    float live_1 = (1.0 - _e594);
    float _e597 = inside;
    if ((_e597 > 0.001)) {
        float _e602 = rise_1;
        float _e603 = op_smooth(6.0, 0.0, _e602);
        float flat_face = (1.0 - side_6);
        vec3 rock = col_3;
        vec3 _e607 = col_3;
        float _e608 = inside;
        col_3 = (_e607 * (1.0 - ((0.82 * _e608) * live_1)));
        float core_3 = ((exp(-(pow((_e119.d / (0.1 + (0.22 * _e119.h))), 2.0))) * flat_face) * (0.2 + (0.8 * swell_3)));
        float _e644 = op_vn(seed_34, ((p_36.xz / vec2(2.4)) + vec2((p_36.y * 0.37))), 108u);
        float _e651 = op_vn(seed_34, (at_15 / vec2(0.7)), 111u);
        float _e655 = op_smooth(0.25, 0.85, ((_e644 * 0.65) + (_e651 * 0.35)));
        float _e664 = under_land;
        float _e665 = op_smooth(0.8, 2.2, _e664);
        float warm = ((exp((-(_e119.d) / 0.7)) * flat_face) * _e665);
        float wall_1 = ((((side_6 * _e603) * _e603) * _e655) * (0.3 + (1.0 * swell_3)));
        float _e682 = op_vn(seed_34, (p_36.xz / vec2(4.1)), 109u);
        float _e690 = op_vn(seed_34, (p_36.xz / vec2(1.3)), 110u);
        float _e694 = op_smooth(0.22, 0.8, ((_e682 * 0.7) + (_e690 * 0.3)));
        float along_3 = (0.2 + (1.35 * _e694));
        vec3 _e699 = col_3;
        float _e726 = inside;
        col_3 = (_e699 + (((((((vec3(1.5, 0.78, 0.2) * core_3) + (((vec3(0.4, 0.068, 0.004) * warm) * grain) * grain)) + (((rock * vec3(2.4, 0.7, 0.1)) + vec3(0.02, 0.004, 0.0)) * wall_1)) * along_3) * _e726) * live_1) * flick_2));
    }
    float _e731 = inside;
    float _e737 = op_smooth(1.5, 2.4, e_28);
    float _e741 = op_smooth(2.9, 3.6, time_17);
    float rim_3 = (((((cut * (1.0 - _e731)) * _e737) * (1.0 - _e741)) * (1.0 - (0.65 * side_6))) * within);
    if ((rim_3 > 0.001)) {
        float far_5 = (max((e_28 - 3.4), 0.0) + ((_e139 - 0.5) * 1.4));
        vec3 _e762 = col_3;
        float _e767 = op_smooth(0.0, 1.8, far_5);
        col_3 = (_e762 * (1.0 - ((0.7 * rim_3) * (1.0 - _e767))));
    }
    vec3 _e774 = col_3;
    return mix(_e774, under, water);
}

vec4 op_picture(StageIn in_3, OpVol v_13) {
    vec3 col_4 = vec3(0.0);
    bool local_127 = false;
    vec3 n_10 = vec3(0.0, 1.0, 0.0);
    bool local_128 = false;
    bool local_129 = false;
    bool local_130 = false;
    bool local_131 = false;
    bool local_132 = false;
    float shadow = 0.0;
    bool local_133 = false;
    bool local_134 = false;
    int i_25 = 0;
    int i_26 = 0;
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
    float stood = 0.0;
    float in_disc = 0.0;
    bool local_145 = false;
    bool local_146 = false;
    bool local_147 = false;
    bool local_148 = false;
    bool local_149 = false;
    bool local_150 = false;
    bool local_151 = false;
    bool local_152 = false;
    bool local_153 = false;
    bool local_154 = false;
    bool local_155 = false;
    float low = 0.0;
    int i_27 = 0;
    bool local_156 = false;
    bool local_157 = false;
    vec3 light = vec3(0.0);
    float dusted = 0.0;
    int i_28 = 0;
    bool local_158 = false;
    bool local_159 = false;
    bool local_160 = false;
    bool local_161 = false;
    bool local_162 = false;
    bool local_163 = false;
    bool local_164 = false;
    bool local_165 = false;
    bool local_166 = false;
    bool local_167 = false;
    bool local_168 = false;
    float glow_1 = 0.0;
    float red = 0.0;
    vec2 arms[6] = vec2[6](vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0));
    int k_42 = 0;
    int k_43 = 0;
    vec3 q_15 = vec3(0.0);
    bool local_169 = false;
    bool local_170 = false;
    int i_29 = 0;
    bool local_171 = false;
    bool local_172 = false;
    int j_6 = 0;
    bool local_173 = false;
    bool local_174 = false;
    float glow_2 = 0.0;
    int k_44 = 0;
    bool local_175 = false;
    int sprays = 0;
    int e_15 = 0;
    bool local_176 = false;
    bool local_177 = false;
    bool local_178 = false;
    bool local_179 = false;
    bool local_180 = false;
    float glow_3 = 0.0;
    int k_45 = 0;
    bool local_181 = false;
    float figure = 0.0;
    bool local_182 = false;
    float whiteout = 0.0;
    bool local_183 = false;
    int i_30 = 0;
    bool local_184 = false;
    bool local_185 = false;
    bool local_186 = false;
    bool local_187 = false;
    bool local_188 = false;
    vec3 shown = vec3(0.0);
    vec2 uv_6 = in_3.uv;
    float _e3 = now();
    float _e4 = seed_v();
    uint seed_36 = uint((_e4 + 0.5));
    vec4 _e10 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e10.xyz;
    float _e12 = anchor_x();
    float _e13 = block_y();
    float _e16 = anchor_z();
    vec3 _e19 = camera_rest();
    vec3 C_13 = ((vec3(_e12, (_e13 + 1.0), _e16) - cam_6) - _e19);
    float _e21 = depth_at(uv_6);
    bool _e22 = is_sky(_e21);
    vec3 _e25 = world_offset(uv_6, (_e22 ? 0.5 : _e21));
    vec3 _e27 = world_offset(uv_6, RAY_DEPTH);
    vec3 rd_24 = normalize((_e22 ? _e27 : _e25));
    float scene_len_5 = (!(_e22) ? length(_e25) : 1000000000.0);
    float _e37 = _group_0_binding_4_fs.view_params.w;
    float _e41 = _group_0_binding_4_fs.resolution.y;
    float px_a_4 = (_e37 / _e41);
    vec4 _e46 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv_6)), 0.0);
    vec3 _e48 = srgb_to_linear(_e46.xyz);
    col_4 = _e48;
    if (!((_e3 <= 0.0))) {
        uint _e55 = md_len();
        local_127 = (_e55 < 508u);
    } else {
        local_127 = true;
    }
    bool _e59 = local_127;
    if (_e59) {
        vec3 _e60 = col_4;
        vec3 _e61 = linear_to_srgb(_e60);
        return vec4(_e61, 1.0);
    }
    float _e65 = op_f(0);
    bool have_2 = (_e65 > 1.0);
    vec3 p_42 = (_e25 - C_13);
    float rr_3 = length(p_42.xz);
    OsSky _e71 = os_now(_e3);
    float dim_2 = ((1.0 - _e71.h.x) * _e71.take);
    float _e79 = op_f(151);
    float _e82 = op_smooth(3.6, 7.5, _e3);
    float sun_on = (_e82 * (1.0 - step(_e79, _e3)));
    vec4 _e88 = op_v(4);
    vec3 core_at = _e88.xyz;
    float _e93 = op_smooth(35.0, (_e79 - 0.4), _e3);
    vec3 S_3 = (C_13 + mix(vec3(0.0, 70.0, 0.0), (core_at - vec3(0.0, 17.0, 0.0)), _e93));
    float _e109 = op_smooth(23.0, 28.0, _e3);
    float sun_r_4 = (((6.5 * sun_on) * (1.0 + (0.7 * _e109))) * (1.0 + (0.9 * _e93)));
    if (!(_e22)) {
        vec4 _e128 = _group_0_binding_4_fs.resolution;
        vec2 px_7 = _e128.zw;
        float _e138 = depth_at((uv_6 + vec2(px_7.x, 0.0)));
        vec3 _e139 = world_offset((uv_6 + vec2(px_7.x, 0.0)), _e138);
        vec3 a_41 = (_e139 - _e25);
        float _e149 = depth_at((uv_6 - vec2(px_7.x, 0.0)));
        vec3 _e150 = world_offset((uv_6 - vec2(px_7.x, 0.0)), _e149);
        vec3 b_29 = (_e150 - _e25);
        float _e160 = depth_at((uv_6 + vec2(0.0, px_7.y)));
        vec3 _e161 = world_offset((uv_6 + vec2(0.0, px_7.y)), _e160);
        vec3 c2_ = (_e161 - _e25);
        float _e171 = depth_at((uv_6 - vec2(0.0, px_7.y)));
        vec3 _e172 = world_offset((uv_6 - vec2(0.0, px_7.y)), _e171);
        vec3 e2_1 = (_e172 - _e25);
        vec3 ax_16 = ((dot(a_41, a_41) < dot(b_29, b_29)) ? a_41 : -(b_29));
        vec3 ay = ((dot(c2_, c2_) < dot(e2_1, e2_1)) ? c2_ : -(e2_1));
        n_10 = normalize(cross(ax_16, ay));
        vec3 _e186 = n_10;
        if ((dot(_e186, rd_24) > 0.0)) {
            vec3 _e190 = n_10;
            n_10 = -(_e190);
        }
    }
    if (_e22) {
        if ((_e71.take > 0.0)) {
            vec3 _e195 = col_4;
            vec3 _e196 = os_sky(rd_24, _e71, px_a_4, _e3);
            col_4 = mix(_e195, _e196, _e71.take);
        }
    } else {
        if ((_e71.take > 0.0)) {
            float _e202 = block_y();
            float wy_1 = ((_e202 + 1.0) + p_42.y);
            if (!((wy_1 > 400.0))) {
                float _e215 = _group_0_binding_4_fs.sun.z;
                if ((_e215 < 0.5)) {
                    local_129 = (wy_1 > 191.7);
                } else {
                    local_129 = false;
                }
                bool _e223 = local_129;
                if (_e223) {
                    local_130 = (wy_1 < 196.7);
                } else {
                    local_130 = false;
                }
                bool _e229 = local_130;
                if (_e229) {
                    vec3 _e232 = col_4;
                    vec3 _e235 = os_hour(_e71.real, 0.0);
                    vec3 _e237 = os_cloud(_e235, 0.0);
                    vec3 _e238 = n_10;
                    bool _e239 = os_is_cloud(_e25, C_13, _e232, _e237, scene_len_5, _e238, wy_1);
                    local_131 = _e239;
                } else {
                    local_131 = false;
                }
                bool _e241 = local_131;
                local_128 = _e241;
            } else {
                local_128 = true;
            }
            bool _e243 = local_128;
            if (_e243) {
                float _e245 = n_10.y;
                float _e252 = n_10.y;
                float face_3 = ((_e252 > 0.5) ? 1.0 : ((_e245 < -0.5) ? 0.72 : 0.84));
                vec3 _e258 = os_at(rd_24, _e71.a);
                vec3 _e262 = os_at(rd_24, (_e71.a + 3.1415927));
                float _e270 = op_smooth(0.09, 0.2, max(abs(_e258.x), abs(_e258.y)));
                float _e285 = op_smooth(0.06, 0.14, max(abs(_e262.x), abs(_e262.y)));
                float near_6 = max(((_e258.z > 0.5) ? (1.0 - _e270) : 0.0), ((_e262.z > 0.5) ? (1.0 - _e285) : 0.0));
                float _e296 = op_smooth(500.0, 1500.0, scene_len_5);
                float thick_2 = ((0.8 * (1.0 - _e296)) * (1.0 - ((0.7 * near_6) * _e71.wind)));
                vec3 _e308 = col_4;
                vec3 _e309 = os_sky(rd_24, _e71, px_a_4, _e3);
                vec3 _e312 = os_cloud(_e71.h, _e71.soft);
                col_4 = mix(_e308, mix(_e309, (_e312 * face_3), thick_2), _e71.take);
            } else {
                vec4 _e319 = _group_0_binding_4_fs.fog_color;
                vec3 fog_c = max(_e319.xyz, vec3(0.004));
                vec3 _e324 = col_4;
                vec3 _e325 = linear_to_srgb(_e324);
                float flat_len = max(length(_e25.xz), abs(_e25.y));
                float _e334 = _group_0_binding_4_fs.camera_position.w;
                float _e339 = _group_0_binding_4_fs.fog_color.w;
                float _e343 = _group_0_binding_4_fs.camera_position.w;
                float thick_e = clamp(((scene_len_5 - _e334) / max((_e339 - _e343), 1.0)), 0.0, 1.0);
                float _e352 = _group_0_binding_4_fs.time.z;
                float _e357 = _group_0_binding_4_fs.sky_color.w;
                float _e361 = _group_0_binding_4_fs.time.z;
                float thick_r = clamp(((flat_len - _e352) / max((_e357 - _e361), 1.0)), 0.0, 1.0);
                float most = min((_e325.x / fog_c.x), min((_e325.y / fog_c.y), (_e325.z / fog_c.z)));
                float hazed = clamp(min(max(thick_e, thick_r), most), 0.0, 1.0);
                vec3 _e390 = srgb_to_linear(clamp(((_e325 - (fog_c * hazed)) / vec3(max((1.0 - hazed), 0.04))), vec3(0.0), vec3(1.0)));
                vec3 _e392 = srgb_to_linear(clamp(fog_c, vec3(0.0), vec3(1.0)));
                vec3 _e397 = os_air(vec3(rd_24.x, 0.02, rd_24.z), _e71);
                vec3 painted = mix(_e392, _e397, _e71.take);
                vec3 _e400 = n_10;
                vec3 _e401 = os_relight(_e390, _e400, _e71);
                vec3 _e402 = linear_to_srgb(_e401);
                vec3 _e403 = linear_to_srgb(painted);
                vec3 _e405 = srgb_to_linear(mix(_e402, _e403, hazed));
                col_4 = _e405;
                vec3 _e407 = os_land(_e71.h);
                vec3 _e410 = os_hour(_e71.real, 0.0);
                vec3 _e411 = os_land(_e410);
                float off_7 = (clamp((length((_e407 - _e411)) * 1.2), 0.0, 1.0) * _e71.take);
                float _e422 = _group_0_binding_4_fs.view_params.z;
                float reach_4 = max(_e422, 128.0);
                float q_35 = (max((scene_len_5 - 40.0), 0.0) / reach_4);
                float far_6 = ((1.0 - exp((-(q_35) * q_35))) * off_7);
                if ((far_6 > 0.0)) {
                    vec3 _e438 = col_4;
                    vec3 _e443 = os_air(vec3(rd_24.x, 0.02, rd_24.z), _e71);
                    col_4 = mix(_e438, _e443, (far_6 * 0.9));
                }
            }
        }
    }
    if (!(_e22)) {
        local_132 = (sun_on > 0.001);
    } else {
        local_132 = false;
    }
    bool _e453 = local_132;
    if (_e453) {
        vec3 lv = (S_3 - _e25);
        float ld_4 = length(lv);
        vec3 l_10 = (lv / vec3(max(ld_4, 0.001)));
        if (have_2) {
            float _e465 = op_f(2);
            local_133 = (_e465 > 0.5);
        } else {
            local_133 = false;
        }
        bool _e469 = local_133;
        if (_e469) {
            local_134 = (ld_4 < 420.0);
        } else {
            local_134 = false;
        }
        bool _e475 = local_134;
        if (_e475) {
            uint _e476 = md_len();
            if ((_e476 >= OP_SH_END)) {
                int _e489;
                for (;; _e489 = i_25, i_25 = (_e489 + 1)) {
                    int _e481 = i_25;
                    if ((_e481 < OP_N)) {
                    } else {
                        break;
                    }
                    {
                        float _e484 = shadow;
                        int _e485 = i_25;
                        float _e486 = op_shade(_e485, _e25, l_10, ld_4, C_13, sun_r_4);
                        shadow = max(_e484, _e486);
                    }
                }
            } else {
                int _e555;
                for (;; _e555 = i_26, i_26 = (_e555 + 1)) {
                    int _e493 = i_26;
                    if ((_e493 < OP_N)) {
                    } else {
                        break;
                    }
                    {
                        int _e496 = i_26;
                        vec4 _e501 = op_v((4 + (8 * _e496)));
                        int _e502 = i_26;
                        vec4 _e507 = op_v((8 + (8 * _e502)));
                        vec3 ic_1 = (C_13 + _e501.xyz);
                        vec3 own_2 = (_e25 - ic_1);
                        if ((dot(own_2, own_2) < ((_e501.w + 5.0) * (_e501.w + 5.0)))) {
                            continue;
                        }
                        float den_9 = dot(l_10, _e507.xyz);
                        if ((abs(den_9) < 0.02)) {
                            continue;
                        }
                        float s_23 = (dot((ic_1 - _e25), _e507.xyz) / den_9);
                        if (!((s_23 <= 0.5))) {
                            local_135 = (s_23 >= (ld_4 - 4.0));
                        } else {
                            local_135 = true;
                        }
                        bool _e538 = local_135;
                        if (_e538) {
                            continue;
                        }
                        vec3 off_8 = ((_e25 + (l_10 * s_23)) - ic_1);
                        float _e542 = shadow;
                        float _e550 = op_smooth((_e501.w * 0.62), (_e501.w * 1.12), length(off_8));
                        shadow = max(_e542, (1.0 - _e550));
                    }
                }
            }
            uint _e557 = md_len();
            if ((_e557 >= OP_MC_END)) {
                float _e562 = shadow;
                local_136 = (_e562 < 0.9);
            } else {
                local_136 = false;
            }
            bool _e566 = local_136;
            if (_e566) {
                local_137 = (ld_4 < 320.0);
            } else {
                local_137 = false;
            }
            bool _e572 = local_137;
            if (_e572) {
                float _e573 = shadow;
                float _e574 = op_machine(_e25, l_10, ld_4, C_13, sun_r_4);
                shadow = max(_e573, _e574);
            }
        }
        float fall = (1.0 / (1.0 + ((ld_4 * ld_4) / 9025.0)));
        vec3 _e583 = n_10;
        float facing = ((max(dot(_e583, l_10), 0.0) * 0.9) + 0.1);
        float noon = (_e71.h.x * _e71.take);
        float _e603 = shadow;
        vec3 lit_3 = (vec3(1.45, 0.98, 0.52) * (((((sun_on * facing) * fall) * 2.2) * (1.0 - (0.92 * _e603))) * (1.0 - (0.6 * noon))));
        vec3 _e615 = col_4;
        float _e622 = shadow;
        col_4 = ((_e615 * (vec3(1.0) + (lit_3 * 1.35))) * (1.0 - (((0.38 * _e622) * _e71.take) * (1.0 - (0.8 * noon)))));
    }
    uint _e635 = md_len();
    bool mapped = (_e635 >= OP_MAP_END);
    if (!(_e22)) {
        local_138 = mapped;
    } else {
        local_138 = false;
    }
    bool _e642 = local_138;
    if (_e642) {
        local_139 = (_e3 > 0.38);
    } else {
        local_139 = false;
    }
    bool _e648 = local_139;
    if (_e648) {
        local_140 = (_e3 < 4.6);
    } else {
        local_140 = false;
    }
    bool _e654 = local_140;
    if (_e654) {
        local_141 = (rr_3 < 100.0);
    } else {
        local_141 = false;
    }
    bool _e660 = local_141;
    if (_e660) {
        local_142 = (p_42.y > -60.0);
    } else {
        local_142 = false;
    }
    bool _e667 = local_142;
    if (_e667) {
        local_143 = (p_42.y < 110.0);
    } else {
        local_143 = false;
    }
    bool _e674 = local_143;
    if (_e674) {
        vec3 _e675 = col_4;
        vec3 _e676 = n_10;
        vec3 _e678 = op_fracture(_e675, p_42, rd_24, _e676, seed_36, _e3, (px_a_4 * scene_len_5));
        col_4 = _e678;
    }
    if (have_2) {
        float _e682 = op_f(2);
        local_144 = (_e682 > 0.5);
    } else {
        local_144 = false;
    }
    bool terrain_1 = local_144;
    if (!(_e22)) {
        local_145 = mapped;
    } else {
        local_145 = false;
    }
    bool _e695 = local_145;
    if (_e695) {
        local_146 = (rr_3 < 96.0);
    } else {
        local_146 = false;
    }
    bool _e701 = local_146;
    if (_e701) {
        local_147 = (p_42.y < 40.0);
    } else {
        local_147 = false;
    }
    bool _e708 = local_147;
    if (_e708) {
        vec3 _e710 = op_cell(seed_36, p_42.xz);
        float _e717 = op_f((OP_BASE_AT + int(max(_e710.y, 0.0))));
        stood = ((_e710.y < 0.0) ? 0.0 : (_e717 + 10.0));
        float _e734 = op_smooth(81.5, 83.7, _e710.z);
        in_disc = (((_e710.y < 0.0) ? 0.0 : 1.0) * (1.0 - _e734));
    }
    if (!(_e22)) {
        local_148 = mapped;
    } else {
        local_148 = false;
    }
    bool _e742 = local_148;
    if (_e742) {
        local_149 = (_e3 < 6.0);
    } else {
        local_149 = false;
    }
    bool _e748 = local_149;
    if (_e748) {
        float _e751 = in_disc;
        local_150 = (_e751 > 0.001);
    } else {
        local_150 = false;
    }
    bool _e755 = local_150;
    if (_e755) {
        float _e759 = stood;
        local_151 = (p_42.y < (_e759 - 2.0));
    } else {
        local_151 = false;
    }
    bool _e764 = local_151;
    if (_e764) {
        float _e768 = op_arrive(p_42.xz);
        float _e770 = op_smooth(0.1, 0.55, (_e3 - _e768));
        float _e773 = op_smooth(3.6, 6.0, _e3);
        float _e777 = in_disc;
        float e_29 = ((_e770 * (1.0 - _e773)) * _e777);
        float _e782 = stood;
        float _e784 = op_smooth(-3.0, -22.0, (p_42.y - _e782));
        float _e798 = gnoise3_(vec3((p_42.x * 0.11), ((p_42.y * 0.2) - (_e3 * 1.3)), (p_42.z * 0.11)));
        float flick_3 = (0.72 + (0.55 * _e798));
        float _e813 = op_smooth(1.0, 2.6, _e3);
        float _e816 = op_smooth(3.0, 6.0, _e3);
        vec3 hot_5 = mix(vec3(1.0, 0.34, 0.05), vec3(1.0, 0.72, 0.3), (_e813 * (1.0 - _e816)));
        float glow_6 = (((e_29 * _e784) * flick_3) * 0.3);
        vec3 _e825 = col_4;
        vec3 _e829 = col_4;
        col_4 = (_e825 + ((hot_5 * (glow_6 * 0.5)) + ((_e829 * hot_5) * (glow_6 * 1.5))));
    }
    float _e836 = op_pit_on(_e3);
    if (!(_e22)) {
        local_152 = terrain_1;
    } else {
        local_152 = false;
    }
    bool _e841 = local_152;
    if (_e841) {
        local_153 = (_e836 > 0.001);
    } else {
        local_153 = false;
    }
    bool _e847 = local_153;
    if (_e847) {
        local_154 = (rr_3 < 88.0);
    } else {
        local_154 = false;
    }
    bool _e853 = local_154;
    if (_e853) {
        local_155 = (p_42.y < -4.0);
    } else {
        local_155 = false;
    }
    bool _e860 = local_155;
    if (_e860) {
        float _e864 = op_smooth(-4.0, -10.0, p_42.y);
        float _e868 = n_10.y;
        float _e869 = op_smooth(0.35, 0.8, _e868);
        low = (_e864 * (0.12 + (0.88 * _e869)));
        int _e910;
        for (;; _e910 = i_27, i_27 = (_e910 + 1)) {
            int _e878 = i_27;
            if ((_e878 < 7)) {
            } else {
                break;
            }
            {
                int _e881 = i_27;
                float _e886 = op_f((151 + (4 * _e881)));
                if ((_e3 > (_e886 - 0.1))) {
                    int _e890 = i_27;
                    vec4 _e895 = op_v((4 + (8 * _e890)));
                    float _e896 = low;
                    float _e907 = op_smooth((_e895.w * 0.82), (_e895.w * 1.12), length((p_42.xz - _e895.xz)));
                    low = (_e896 * _e907);
                }
            }
        }
        vec3 _e913 = op_cracks(seed_36, p_42.xz);
        if ((_e913.x < (_e913.y + 7.0))) {
            float w_22 = max(_e913.y, ((px_a_4 * scene_len_5) * 0.7));
            float _e924 = low;
            float on_3 = ((_e836 * _e924) * (_e913.y / w_22));
            vec3 _e929 = col_4;
            float _e941 = low;
            col_4 = (_e929 * (1.0 - (((0.42 * exp(-(pow((_e913.x / (w_22 * 2.8)), 2.0)))) * _e836) * _e941)));
            vec3 _e946 = col_4;
            col_4 = (_e946 + ((vec3(0.11, 0.02, 0.002) * exp((-(_e913.x) / 1.6))) * on_3));
            float mouth_1 = (1.0 - smoothstep((w_22 * 0.75), (w_22 * 1.25), _e913.x));
            if ((mouth_1 > 0.0)) {
                vec2 down_1 = (p_42.xz + (rd_24.xz * min((1.5 / max(-(rd_24.y), 0.2)), 4.0)));
                vec3 _e981 = op_cracks(seed_36, down_1);
                float deep_3 = (0.22 + (0.78 * (1.0 - smoothstep((w_22 * 0.25), (w_22 * 1.3), _e981.x))));
                float _e1003 = gnoise3_(vec3((down_1.x * 0.45), (_e3 * 0.55), (down_1.y * 0.45)));
                float _e1013 = gnoise3_(vec3((p_42.x * 0.13), (_e3 * 1.4), (p_42.z * 0.13)));
                float flick_4 = (0.45 + (0.9 * _e1013));
                vec3 fire_2 = mix(vec3(0.62, 0.055, 0.004), vec3(3.0, 0.8, 0.07), pow(clamp(((_e1003 * 2.0) - 0.5), 0.0, 1.0), 1.5));
                vec3 _e1034 = col_4;
                float _e1046 = low;
                col_4 = mix(_e1034, (vec3(0.02, 0.008, 0.005) + (((fire_2 * deep_3) * flick_4) * (_e913.y / w_22))), ((mouth_1 * _e836) * _e1046));
            }
        }
    }
    if (have_2) {
        local_156 = (_e3 > 28.0);
    } else {
        local_156 = false;
    }
    bool _e1054 = local_156;
    if (_e1054) {
        local_157 = !(_e22);
    } else {
        local_157 = false;
    }
    bool _e1059 = local_157;
    if (_e1059) {
        vec3 surface = col_4;
        uint _e1067 = op_skip(2);
        int _e1314;
        for (;; _e1314 = i_28, i_28 = (_e1314 + 1)) {
            int _e1070 = i_28;
            if ((_e1070 < OP_N)) {
            } else {
                break;
            }
            {
                int _e1073 = i_28;
                if ((((_e1067 >> uint(_e1073)) & 1u) != 0u)) {
                    continue;
                }
                int _e1080 = i_28;
                vec4 _e1085 = op_v((148 + (4 * _e1080)));
                float tau_5 = (_e3 - _e1085.w);
                int _e1088 = i_28;
                bool big_3 = (_e1088 == 0);
                if (!((tau_5 <= 0.0))) {
                    local_158 = (tau_5 > (big_3 ? 14.2 : 9.0));
                } else {
                    local_158 = true;
                }
                bool _e1101 = local_158;
                if (_e1101) {
                    continue;
                }
                vec3 dv_2 = (_e25 - ((C_13 + _e1085.xyz) + vec3(0.0, 8.0, 0.0)));
                float d2_2 = dot(dv_2, dv_2);
                vec3 _e1111 = n_10;
                float face_4 = (0.3 + (0.7 * max((-(dot(_e1111, dv_2)) / sqrt((d2_2 + 0.01))), 0.0)));
                int _e1126 = i_28;
                int _e1138 = i_28;
                float flick_5 = ((1.0 + (0.13 * sin(((_e3 * 27.0) + (float(_e1126) * 3.7))))) + (0.09 * sin(((_e3 * 43.0) + (float(_e1138) * 1.3)))));
                if (big_3) {
                    float _e1157 = op_smooth(0.1, 1.2, tau_5);
                    vec3 hue = mix(vec3(1.0, 0.72, 0.42), vec3(1.0, 0.36, 0.08), _e1157);
                    vec3 _e1159 = light;
                    float _e1182 = op_smooth(30.0, 110.0, length(C_13));
                    light = (_e1159 + (((hue * (((exp((-(tau_5) * 4.0)) * 9000.0) + ((exp((-(tau_5) * 0.75)) * 4200.0) * flick_5)) / (d2_2 + 1100.0))) * face_4) * (0.3 + (0.7 * _e1182))));
                } else {
                    vec3 _e1189 = light;
                    light = (_e1189 + ((vec3(1.0, 0.52, 0.18) * (((exp((-(tau_5) * 5.0)) * 1100.0) + ((exp((-(tau_5) * 1.7)) * 260.0) * flick_5)) / (d2_2 + 160.0))) * face_4));
                }
                float front_1 = (big_3 ? ((16.0 + (96.0 * (1.0 - exp((-(tau_5) * 0.75))))) + (3.8 * tau_5)) : (48.0 * (1.0 - exp((-(tau_5) * 1.5)))));
                float rg = length(dv_2.xz);
                if ((rg < (front_1 + 4.0))) {
                    local_159 = (abs(dv_2.y) < 34.0);
                } else {
                    local_159 = false;
                }
                bool _e1248 = local_159;
                if (_e1248) {
                    float _e1253 = op_smooth((front_1 - 8.0), (front_1 + 3.0), rg);
                    float _e1260 = op_smooth((front_1 * 0.2), (front_1 * 0.85), rg);
                    float _e1272 = op_smooth((big_3 ? 8.0 : 2.5), (big_3 ? 14.0 : 8.5), tau_5);
                    float _e1278 = op_smooth(0.0, 0.2, tau_5);
                    float thick_3 = ((((1.0 - _e1253) * max(_e1260, (big_3 ? 0.75 : 0.0))) * (1.0 - _e1272)) * _e1278);
                    float _e1280 = dusted;
                    if ((thick_3 > _e1280)) {
                        float _e1304 = gnoise3_(vec3((((p_42.x - _e1085.x) / max(rg, 4.0)) * 9.0), ((rg * 0.11) - (tau_5 * 1.2)), (((p_42.z - _e1085.z) / max(rg, 4.0)) * 9.0)));
                        float _e1305 = dusted;
                        dusted = max(_e1305, (thick_3 * clamp(((_e1304 - 0.38) * 3.0), 0.0, 1.0)));
                    }
                }
            }
        }
        vec3 _e1316 = col_4;
        float _e1325 = dusted;
        col_4 = mix(_e1316, (vec3(0.3, 0.215, 0.135) * mix(1.0, 0.65, dim_2)), (_e1325 * 0.5));
        vec3 _e1329 = col_4;
        vec3 _e1330 = light;
        col_4 = (_e1329 + (surface * _e1330));
    }
    float _e1335 = op_smooth(0.0, 0.12, _e3);
    float _e1338 = op_smooth(3.0, 4.6, _e3);
    float beam_1 = (_e1335 * (1.0 - _e1338));
    if ((beam_1 > 0.001)) {
        if (!(_e22)) {
            float _e1347 = block_y();
            local_160 = (abs(((((_e1347 + 1.0) + p_42.y) - CLOUD_Y) - 2.0)) < 5.0);
        } else {
            local_160 = false;
        }
        bool cloud = local_160;
        vec2 o2_ = -(C_13.xz);
        vec2 r2_1 = rd_24.xz;
        float tt = max((-(dot(o2_, r2_1)) / max(dot(r2_1, r2_1), 1e-7)), 0.0);
        float near_7 = length((o2_ + (r2_1 * tt)));
        float y_5 = ((rd_24.y * tt) - C_13.y);
        float _e1381 = op_smooth(0.0, 0.14, _e3);
        float head_3 = ((1.0 - _e1381) * OP_SRC_H);
        bool before_1 = (tt < (scene_len_5 + 2.0));
        float _e1393 = op_smooth(5.0, 40.0, length(C_13.xz));
        float close = (0.12 + (0.88 * _e1393));
        float stop = (cloud ? tt : min(tt, scene_len_5));
        float by = length((o2_ + (r2_1 * stop)));
        float high_1 = ((rd_24.y * stop) - C_13.y);
        float _e1411 = op_smooth((head_3 - 9.0), (head_3 - 1.0), high_1);
        if ((_e1411 > 0.0)) {
            local_161 = (high_1 < OP_SRC_H);
        } else {
            local_161 = false;
        }
        bool _e1419 = local_161;
        if (_e1419) {
            float _e1422 = op_smooth(120.0, 900.0, y_5);
            float thin = (1.0 - (0.6 * _e1422));
            float w_23 = max((((px_a_4 * tt) * 1.4) * (0.6 + (0.4 * thin))), (0.55 * thin));
            if (!(before_1)) {
                local_162 = cloud;
            } else {
                local_162 = true;
            }
            bool _e1451 = local_162;
            float _e1456 = op_smooth((head_3 - 3.0), head_3, y_5);
            float core_4 = ((_e1451 ? (exp(-(pow((near_7 / w_23), 2.0))) * (before_1 ? 1.0 : 0.75)) : 0.0) * _e1456);
            float _e1472 = gnoise3_(vec3(((y_5 * 0.06) - (_e3 * 22.0)), (by * 0.4), 3.0));
            float halo_2 = (exp((-(by) / (5.0 * thin))) * (0.55 + (0.45 * _e1472)));
            if (cloud) {
                local_163 = !(before_1);
            } else {
                local_163 = false;
            }
            bool _e1482 = local_163;
            float through = (_e1482 ? 0.75 : 1.0);
            vec3 _e1486 = col_4;
            col_4 = (_e1486 + (((((((vec3(1.0, 0.86, 0.55) * core_4) * 6.0) * (0.45 + (0.55 * close))) * (0.55 + (0.45 * thin))) + ((((OP_GOLD * halo_2) * 1.1) * close) * through)) * beam_1) * _e1411));
        }
        if (!(_e22)) {
            local_164 = cloud;
        } else {
            local_164 = true;
        }
        bool _e1518 = local_164;
        if (_e1518) {
            vec3 to_2 = normalize((C_13 + vec3(0.0, 1100.0, 0.0)));
            float a_42 = length((rd_24 - to_2));
            if ((a_42 < 0.7)) {
                vec3 e1_1 = normalize(cross(to_2, vec3(0.0, 0.0, 1.0)));
                vec3 e2_2 = cross(to_2, e1_1);
                vec2 w2_ = (vec2(dot((rd_24 - to_2), e1_1), dot((rd_24 - to_2), e2_2)) / vec2(max(a_42, 0.0001)));
                float _e1550 = gnoise3_(vec3((w2_ * 7.0), (_e3 * 0.9)));
                float rays = pow(clamp(((_e1550 * 1.8) - 0.45), 0.0, 1.0), 2.0);
                float heart = ((exp(-(pow((a_42 / 0.011), 2.0))) * 7.0) + (exp((-(a_42) / 0.03)) * 1.5));
                vec3 far_7 = ((vec3(1.0, 0.93, 0.76) * heart) + (OP_GOLD * ((exp((-(a_42) / 0.13)) * 0.45) + ((rays * exp((-(a_42) / 0.09))) * 2.2))));
                vec3 _e1595 = col_4;
                float _e1599 = op_smooth(0.0, 0.06, _e3);
                float _e1607 = op_smooth(0.45, 0.7, a_42);
                col_4 = (_e1595 + ((((far_7 * beam_1) * _e1599) * (_e22 ? 1.0 : 0.55)) * (1.0 - _e1607)));
            }
        }
        if (cloud) {
            vec3 _e1612 = col_4;
            float _e1631 = op_smooth(0.05, 0.2, _e3);
            col_4 = (_e1612 + (((OP_GOLD * ((exp((-(rr_3) / 14.0)) * 1.1) + (exp((-(rr_3) / 60.0)) * 0.3))) * beam_1) * _e1631));
        } else {
            if (!(_e22)) {
                float _e1645 = op_smooth(0.1, 1.0, _e3);
                float g_11 = exp((-(length(vec3(p_42.x, (p_42.y * 2.0), p_42.z))) / (4.0 + (9.0 * _e1645))));
                vec3 _e1652 = col_4;
                float _e1661 = op_smooth(18.0, 90.0, length(C_13));
                col_4 = (_e1652 + ((((OP_GOLD * g_11) * beam_1) * 1.6) * (0.25 + (0.75 * _e1661))));
            }
        }
    }
    vec3 _e1668 = col_4;
    col_4 = ((_e1668 * v_13.tr) + v_13.rgb);
    if (terrain_1) {
        local_165 = (_e836 > 0.001);
    } else {
        local_165 = false;
    }
    bool _e1678 = local_165;
    if (_e1678) {
        float _e1680 = op_f(149);
        float pit_8 = min(_e1680, 0.0);
        vec2 _e1693 = op_drum(rd_24, C_13.xz, 86.0, ((C_13.y + pit_8) - 6.0), ((C_13.y + pit_8) + 62.0));
        if ((_e1693.y > _e1693.x)) {
            local_166 = (_e1693.x < scene_len_5);
        } else {
            local_166 = false;
        }
        bool _e1702 = local_166;
        if (_e1702) {
            if (!((v_13.tr > 0.2))) {
                local_168 = (v_13.t > (_e1693.x + 20.0));
            } else {
                local_168 = true;
            }
            bool _e1717 = local_168;
            local_167 = _e1717;
        } else {
            local_167 = false;
        }
        bool _e1719 = local_167;
        if (_e1719) {
            int _e1736;
            for (;; _e1736 = k_42, k_42 = (_e1736 + 1)) {
                int _e1728 = k_42;
                if ((_e1728 < 6)) {
                } else {
                    break;
                }
                {
                    int _e1731 = k_42;
                    int _e1733 = k_42;
                    vec2 _e1734 = op_arm(seed_36, _e1733);
                    arms[_e1731] = _e1734;
                }
            }
            int _e1928;
            for (;; _e1928 = k_43, k_43 = (_e1928 + 1)) {
                int _e1740 = k_43;
                if ((_e1740 < 48)) {
                } else {
                    break;
                }
                {
                    int _e1743 = k_43;
                    float h1_1 = fract(((float(_e1743) * 0.618034) + 0.21));
                    int _e1750 = k_43;
                    float h2_2 = fract(((float(_e1750) * 0.754877) + 0.43));
                    float life = (3.6 + (3.4 * h1_1));
                    float tau_6 = (fract(((_e3 / life) + h2_2)) * life);
                    float u_50 = (tau_6 / life);
                    int _e1766 = k_43;
                    float rise_4 = (((3.5 + (6.0 * fract((float(_e1766) * 0.56984)))) * tau_6) * (1.0 - (0.25 * u_50)));
                    int _e1781 = k_43;
                    vec2 ax_17 = arms[(_e1781 % 6)];
                    int _e1787 = k_43;
                    vec2 at_16 = ((C_13.xz + (ax_17 * (10.0 + (50.0 * fract((float(_e1787) * 0.381966)))))) + (vec2(-(ax_17.y), ax_17.x) * ((h1_1 * 7.0) - 3.5)));
                    q_15 = vec3(at_16.x, (((C_13.y + pit_8) - 2.0) + rise_4), at_16.y);
                    float _e1818 = q_15.x;
                    q_15.x = (_e1818 + ((((((sin(((tau_6 * 1.9) + (h1_1 * 40.0))) * 1.6) + (h2_2 * 5.0)) - 2.5) * u_50) * 2.0) + ((u_50 * u_50) * 4.0)));
                    float _e1841 = q_15.z;
                    q_15.z = (_e1841 + (((((cos(((tau_6 * 1.6) + (h2_2 * 40.0))) * 1.6) + (h1_1 * 5.0)) - 2.5) * u_50) * 2.0));
                    vec3 _e1859 = q_15;
                    float along_4 = dot(rd_24, _e1859);
                    if (!((along_4 <= 2.0))) {
                        local_169 = (along_4 > scene_len_5);
                    } else {
                        local_169 = true;
                    }
                    bool _e1868 = local_169;
                    if (_e1868) {
                        continue;
                    }
                    vec3 _e1870 = q_15;
                    vec3 off_9 = ((rd_24 * along_4) - _e1870);
                    float w_24 = max(((px_a_4 * along_4) * 0.9), (0.14 + (0.12 * h1_1)));
                    float d2_3 = (((off_9.x * off_9.x) + (off_9.z * off_9.z)) + ((off_9.y * off_9.y) * 0.3));
                    if ((d2_3 > ((w_24 * w_24) * 9.0))) {
                        continue;
                    }
                    float tw_4 = (0.6 + (0.4 * sin(((tau_6 * 13.0) + (h2_2 * 60.0)))));
                    float _e1916 = op_smooth(0.0, 0.08, u_50);
                    float e_30 = (((exp((-(d2_3) / (w_24 * w_24))) * (1.0 - u_50)) * _e1916) * tw_4);
                    float _e1919 = glow_1;
                    glow_1 = (_e1919 + (e_30 * (1.0 - u_50)));
                    float _e1924 = red;
                    red = (_e1924 + (e_30 * u_50));
                }
            }
            vec3 _e1930 = col_4;
            float _e1935 = glow_1;
            float _e1941 = red;
            float _e1949 = op_behind(v_13, (_e1693.x + 30.0), 0.1);
            col_4 = (_e1930 + ((((vec3(7.0, 2.7, 0.35) * _e1935) + (vec3(3.6, 0.7, 0.05) * _e1941)) * _e836) * _e1949));
        }
    }
    if (have_2) {
        local_170 = (_e3 > 28.0);
    } else {
        local_170 = false;
    }
    bool _e1957 = local_170;
    if (_e1957) {
        uint _e1959 = op_skip(3);
        int _e2068;
        for (;; _e2068 = i_29, i_29 = (_e2068 + 1)) {
            int _e1962 = i_29;
            if ((_e1962 < OP_N)) {
            } else {
                break;
            }
            {
                int _e1965 = i_29;
                if ((((_e1959 >> uint(_e1965)) & 1u) != 0u)) {
                    continue;
                }
                int _e1972 = i_29;
                vec4 _e1977 = op_v((148 + (4 * _e1972)));
                float tau_7 = (_e3 - _e1977.w);
                int _e1980 = i_29;
                bool big_4 = (_e1980 == 0);
                if (!((tau_7 <= 0.0))) {
                    local_171 = (tau_7 > (big_4 ? 4.8 : 2.5));
                } else {
                    local_171 = true;
                }
                bool _e1993 = local_171;
                if (_e1993) {
                    continue;
                }
                vec3 O_4 = ((C_13 + _e1977.xyz) + vec3(0.0, (big_4 ? 14.0 : 2.0), 0.0));
                vec3 bc = (O_4 + vec3(0.0, (big_4 ? 40.0 : 12.0), 0.0));
                float reach_5 = (big_4 ? min(170.0, (24.0 + (78.0 * tau_7))) : 52.0);
                vec3 miss_4 = ((rd_24 * max(dot(rd_24, bc), 0.0)) - bc);
                if ((dot(miss_4, miss_4) > (reach_5 * reach_5))) {
                    continue;
                }
                if (big_4) {
                    vec3 _e2026 = col_4;
                    vec3 _e2033 = op_throw(_e2026, rd_24, O_4, tau_7, 44, 74.0, 0.75, 0.72, (seed_36 + 7u), scene_len_5, v_13);
                    col_4 = _e2033;
                } else {
                    int _e2034 = i_29;
                    int _e2040 = i_29;
                    if (!((_e2040 <= 6))) {
                        int _e2046 = i_29;
                        float _e2050 = op_h(seed_36, ivec2(_e2046, 4), 90u);
                        local_172 = (_e2050 > 0.42);
                    } else {
                        local_172 = true;
                    }
                    bool _e2054 = local_172;
                    float burning_1 = (_e2054 ? ((_e2034 <= 6) ? 0.45 : 0.22) : 0.0);
                    vec3 _e2057 = col_4;
                    int _e2061 = i_29;
                    vec3 _e2066 = op_throw(_e2057, rd_24, O_4, tau_7, 18, 31.0, burning_1, 0.4, (seed_36 + (uint(_e2061) * 53u)), scene_len_5, v_13);
                    col_4 = _e2066;
                }
            }
        }
    }
    uint _e2071 = op_skip(4);
    int _e2272;
    for (;; _e2272 = j_6, j_6 = (_e2272 + 1)) {
        int _e2074 = j_6;
        if ((_e2074 < 12)) {
        } else {
            break;
        }
        {
            int _e2077 = j_6;
            if ((((_e2071 >> uint(_e2077)) & 1u) != 0u)) {
                continue;
            }
            int _e2084 = j_6;
            vec4 _e2089 = op_v((460 + (4 * _e2084)));
            if ((_e2089.w <= 0.01)) {
                continue;
            }
            vec3 O_5 = (C_13 + _e2089.xyz);
            float along_5 = dot(rd_24, O_5);
            if (!((along_5 <= 0.0))) {
                local_173 = (length(((rd_24 * along_5) - O_5)) > 16.0);
            } else {
                local_173 = true;
            }
            bool _e2107 = local_173;
            if (!(_e2107)) {
                local_174 = (along_5 > (scene_len_5 + 10.0));
            } else {
                local_174 = true;
            }
            bool _e2115 = local_174;
            if (_e2115) {
                continue;
            }
            glow_2 = 0.0;
            k_44 = 0;
            int _e2240;
            for (;; _e2240 = k_44, k_44 = (_e2240 + 1)) {
                int _e2120 = k_44;
                if ((_e2120 < 18)) {
                } else {
                    break;
                }
                {
                    int _e2123 = k_44;
                    int _e2125 = j_6;
                    float fk = (float(_e2123) + (float(_e2125) * 37.0));
                    float rate_1 = (1.3 + (1.4 * fract((fk * 0.618))));
                    float cyc = floor(((_e3 * rate_1) + fract((fk * 0.371))));
                    float tau_8 = (fract(((_e3 * rate_1) + fract((fk * 0.371)))) / rate_1);
                    float _e2151 = fh21_(vec2(fk, cyc));
                    float _e2155 = fh21_(vec2(fk, (cyc + 71.0)));
                    float _e2159 = fh21_(vec2(fk, (cyc + 143.0)));
                    vec3 h_17 = (vec3(_e2151, _e2155, _e2159) - vec3(0.5));
                    vec3 v_17 = vec3((h_17.x * 26.0), ((h_17.y * 14.0) + 7.0), (h_17.z * 26.0));
                    vec3 p1_ = ((O_5 + (v_17 * tau_8)) + ((vec3(0.0, -17.0, 0.0) * tau_8) * tau_8));
                    vec3 p0_1 = ((O_5 + (v_17 * max((tau_8 - 0.035), 0.0))) + (vec3(0.0, -17.0, 0.0) * pow(max((tau_8 - 0.035), 0.0), 2.0)));
                    vec3 _e2203 = ray_seg(rd_24, p0_1, p1_);
                    if ((_e2203.y < (scene_len_5 + 0.5))) {
                        local_175 = (_e2203.y > 0.0);
                    } else {
                        local_175 = false;
                    }
                    bool _e2214 = local_175;
                    if (_e2214) {
                        float w_25 = max(((px_a_4 * _e2203.y) * 0.9), 0.07);
                        float _e2221 = glow_2;
                        glow_2 = (_e2221 + ((exp(-(pow((_e2203.x / w_25), 2.0))) * (1.0 - (tau_8 * rate_1))) * step(fract((fk * 0.7548)), _e2089.w)));
                    }
                }
            }
            float halo_3 = ((exp((-(length(((rd_24 * min(along_5, scene_len_5)) - O_5))) / 1.8)) * _e2089.w) * 0.35);
            vec3 _e2254 = col_4;
            float _e2259 = glow_2;
            float _e2268 = op_behind(v_13, along_5, 0.1);
            col_4 = (_e2254 + (((vec3(4.2, 2.2, 0.55) * _e2259) + (vec3(1.0, 0.55, 0.16) * halo_3)) * _e2268));
        }
    }
    float _e2275 = op_f(256);
    int events_1 = int(clamp(_e2275, 0.0, 40.0));
    e_15 = (events_1 - 1);
    int _e2555;
    for (;; _e2555 = e_15, e_15 = (_e2555 - 1)) {
        int _e2285 = e_15;
        if ((_e2285 >= 0)) {
        } else {
            break;
        }
        {
            int _e2288 = e_15;
            int at_17 = (257 + (5 * _e2288));
            float _e2293 = op_f(at_17);
            float tau_9 = (_e3 - _e2293);
            if (!((tau_9 <= 0.0))) {
                local_176 = (tau_9 > 2.6);
            } else {
                local_176 = true;
            }
            bool _e2303 = local_176;
            if (_e2303) {
                continue;
            }
            float _e2306 = op_f((at_17 + 1));
            float _e2309 = op_f((at_17 + 2));
            float _e2312 = op_f((at_17 + 3));
            vec3 O_6 = (C_13 + vec3(_e2306, _e2309, _e2312));
            float _e2317 = op_f((at_17 + 4));
            int kind_2 = int((_e2317 + 0.5));
            if ((kind_2 == 7)) {
                float along_6 = dot(rd_24, (O_6 + vec3(0.0, 12.0, 0.0)));
                int _e2329 = sprays;
                if ((_e2329 < 5)) {
                    local_177 = (length((((rd_24 * max(along_6, 0.0)) - O_6) - vec3(0.0, 12.0, 0.0))) < min(62.0, (20.0 + (40.0 * tau_9))));
                } else {
                    local_177 = false;
                }
                bool _e2352 = local_177;
                if (_e2352) {
                    int _e2353 = sprays;
                    sprays = (_e2353 + 1);
                    vec3 _e2356 = col_4;
                    int _e2361 = e_15;
                    float _e2365 = op_f(at_17);
                    vec3 _e2370 = op_throw(_e2356, rd_24, O_6, tau_9, 34, 36.0, 0.0, 0.62, ((uint(_e2361) * 131u) + uint((_e2365 * 20.0))), scene_len_5, v_13);
                    col_4 = _e2370;
                }
                continue;
            }
            if (!((kind_2 == 0))) {
                local_178 = (kind_2 == 4);
            } else {
                local_178 = true;
            }
            bool _e2379 = local_178;
            if (!(_e2379)) {
                local_179 = (kind_2 == 6);
            } else {
                local_179 = true;
            }
            bool _e2386 = local_179;
            float heavy = (_e2386 ? 2.2 : 1.0);
            if (!(_e22)) {
                vec3 dv_3 = (_e25 - O_6);
                vec3 _e2392 = col_4;
                vec3 _e2393 = col_4;
                col_4 = (_e2392 + (((_e2393 * vec3(1.0, 0.62, 0.26)) * exp((-(tau_9) * 7.0))) * ((260.0 * heavy) / (dot(dv_3, dv_3) + 40.0))));
            }
            float along_7 = dot(rd_24, O_6);
            float reach_6 = ((8.0 + (26.0 * tau_9)) * heavy);
            if (!((along_7 <= -(reach_6)))) {
                local_180 = (length(((rd_24 * max(along_7, 0.0)) - O_6)) > reach_6);
            } else {
                local_180 = true;
            }
            bool _e2430 = local_180;
            if (_e2430) {
                continue;
            }
            if ((tau_9 < 1.1)) {
                glow_3 = 0.0;
                k_45 = 0;
                int _e2536;
                for (;; _e2536 = k_45, k_45 = (_e2536 + 1)) {
                    int _e2437 = k_45;
                    if ((_e2437 < 28)) {
                    } else {
                        break;
                    }
                    {
                        int _e2440 = k_45;
                        int _e2442 = e_15;
                        float fk_1 = (float(_e2440) + (float(_e2442) * 53.0));
                        float a_43 = (fract((fk_1 * 0.618034)) * TAU);
                        float up_7 = ((fract((fk_1 * 0.754877)) * 1.5) - 0.35);
                        float sp_1 = ((14.0 + (22.0 * fract((fk_1 * 0.56984)))) * sqrt(heavy));
                        vec3 v_18 = (normalize(vec3(cos(a_43), up_7, sin(a_43))) * sp_1);
                        float t0_5 = max((tau_9 - 0.045), 0.0);
                        float drag = ((1.0 - exp((-2.4 * tau_9))) / 2.4);
                        float drag0_ = ((1.0 - exp((-2.4 * t0_5))) / 2.4);
                        vec3 p1_1 = ((O_6 + (v_18 * drag)) + ((vec3(0.0, -9.0, 0.0) * tau_9) * tau_9));
                        vec3 p0_2 = ((O_6 + (v_18 * drag0_)) + ((vec3(0.0, -9.0, 0.0) * t0_5) * t0_5));
                        vec3 _e2509 = ray_seg(rd_24, p0_2, p1_1);
                        if ((_e2509.y > 0.0)) {
                            local_181 = (_e2509.y < (scene_len_5 + 0.5));
                        } else {
                            local_181 = false;
                        }
                        bool _e2520 = local_181;
                        if (_e2520) {
                            float _e2521 = glow_3;
                            glow_3 = (_e2521 + exp(-(pow((_e2509.x / max(((px_a_4 * _e2509.y) * 1.0), 0.09)), 2.0))));
                        }
                    }
                }
                vec3 _e2538 = col_4;
                float _e2543 = glow_3;
                float _e2551 = op_behind(v_13, along_7, 0.1);
                col_4 = (_e2538 + (((vec3(4.6, 2.5, 0.7) * _e2543) * (1.0 - (tau_9 / 1.1))) * _e2551));
            }
        }
    }
    if ((sun_on > 0.001)) {
        float along_8 = dot(rd_24, S_3);
        vec3 miss_5 = ((rd_24 * max(along_8, 0.0)) - S_3);
        float near_8 = length(miss_5);
        float vis_4 = step((along_8 - sun_r_4), scene_len_5);
        OpStar _e2569 = op_star(rd_24, S_3, sun_r_4, _e3, px_a_4, scene_len_5);
        float _e2573 = op_behind(v_13, min(_e2569.t, along_8), 0.0);
        if ((_e2569.cover > 0.0)) {
            vec3 _e2577 = col_4;
            col_4 = mix(_e2577, _e2569.rgb, (_e2569.cover * _e2573));
            float _e2582 = op_figure(rd_24, S_3, sun_r_4, _e3);
            figure = (((((_e2582 * (1.0 - (0.3 * smoothstep(0.6, 0.95, _e2569.heat)))) * smoothstep(0.1, 0.6, _e2569.mu)) * _e2573) * sun_on) * _e2569.cover);
            vec3 _e2601 = col_4;
            float _e2606 = figure;
            col_4 = mix(_e2601, vec3(1.2, 0.55, 0.06), ((0.45 * _e2606) * _e2569.cover));
        }
        float _e2612 = op_boil(_e3);
        vec3 way_2 = (miss_5 / vec3(max(near_8, 0.001)));
        float out_r_2 = (near_8 / max(sun_r_4, 0.5));
        float _e2631 = gnoise3_(((way_2 * 5.5) + vec3(0.0, 0.0, ((out_r_2 * 0.3) - (_e2612 * 1.4)))));
        float _e2643 = gnoise3_(((way_2 * 13.0) + vec3(7.0, 0.0, ((out_r_2 * 0.55) - (_e2612 * 2.2)))));
        float streak_1 = ((pow(clamp(((_e2631 * 1.7) - 0.38), 0.0, 1.0), 2.0) * 1.3) + pow(clamp(((_e2643 * 1.7) - 0.45), 0.0, 1.0), 2.0));
        float crown = ((exp((-(max((near_8 - sun_r_4), 0.0)) / (sun_r_4 * (0.5 + (0.6 * streak_1))))) * (0.22 + (0.6 * streak_1))) + (exp((-(near_8) / (sun_r_4 * 5.0))) * 0.18));
        float _e2687 = op_smooth(0.75, 1.25, out_r_2);
        float over_it = mix(0.06, 1.0, _e2687);
        vec3 _e2691 = col_4;
        float _e2701 = op_behind(v_13, along_8, 0.35);
        col_4 = (_e2691 + (((((vec3(1.0, 0.52, 0.16) * crown) * over_it) * sun_on) * vis_4) * _e2701));
        if ((out_r_2 > 0.8)) {
            local_182 = (out_r_2 < 2.1);
        } else {
            local_182 = false;
        }
        bool _e2711 = local_182;
        if (_e2711) {
            float _e2712 = op_wild(_e3);
            float _e2724 = gnoise3_(((way_2 * 7.0) + vec3(0.0, 0.0, ((out_r_2 * 0.9) - (_e2612 * 2.2)))));
            float _e2736 = gnoise3_(((way_2 * 16.0) + vec3(3.0, 0.0, ((out_r_2 * 1.9) - (_e2612 * 4.0)))));
            float tongue = clamp(((((((_e2724 - 0.5) * 2.6) + ((_e2736 - 0.5) * 1.4)) + 0.3) + (0.35 * _e2712)) - ((out_r_2 - 1.0) * (3.6 - (1.7 * _e2712)))), 0.0, 1.0);
            float _e2762 = op_smooth(0.8, 1.02, out_r_2);
            float _e2767 = op_behind(v_13, along_8, 0.1);
            float a_44 = ((((tongue * _e2762) * sun_on) * vis_4) * _e2767);
            vec3 _e2769 = col_4;
            col_4 = mix(_e2769, mix(vec3(0.9, 0.2, 0.012), vec3(1.8, 0.9, 0.14), (tongue * tongue)), ((a_44 * 0.85) * (1.0 - (0.75 * _e2569.cover))));
        }
        vec2 _e2795 = op_loops(rd_24, S_3, sun_r_4, _e3, px_a_4, ((_e2569.cover > 0.5) ? min(scene_len_5, _e2569.t) : scene_len_5));
        float _e2800 = op_behind(v_13, along_8, 0.2);
        float lit_4 = ((clamp(_e2795.x, 0.0, 1.0) * sun_on) * _e2800);
        vec3 _e2802 = col_4;
        float _e2818 = op_behind(v_13, along_8, 0.2);
        col_4 = (mix(_e2802, vec3(1.15, 0.3, 0.02), (lit_4 * 0.85)) + (((vec3(1.3, 0.85, 0.3) * _e2795.y) * sun_on) * _e2818));
    }
    if (have_2) {
        local_183 = (_e3 > 28.0);
    } else {
        local_183 = false;
    }
    bool _e2828 = local_183;
    if (_e2828) {
        uint _e2830 = op_skip(1);
        int _e2883;
        for (;; _e2883 = i_30, i_30 = (_e2883 + 1)) {
            int _e2833 = i_30;
            if ((_e2833 < OP_N)) {
            } else {
                break;
            }
            {
                int _e2836 = i_30;
                if ((((_e2830 >> uint(_e2836)) & 1u) != 0u)) {
                    continue;
                }
                int _e2843 = i_30;
                vec4 _e2848 = op_v((148 + (4 * _e2843)));
                float tau_10 = (_e3 - _e2848.w);
                if (!((tau_10 <= 0.0))) {
                    local_184 = (tau_10 > 2.0);
                } else {
                    local_184 = true;
                }
                bool _e2859 = local_184;
                if (_e2859) {
                    continue;
                }
                int _e2860 = i_30;
                if ((_e2860 > 0)) {
                    float _e2863 = whiteout;
                    float _e2875 = op_smooth(20.0, 130.0, length((C_13 + _e2848.xyz)));
                    whiteout = (_e2863 + ((exp((-(tau_10) * 8.0)) * 0.05) * (0.35 + (0.65 * _e2875))));
                }
            }
        }
    }
    float b_30 = (_e3 - _e79);
    if (have_2) {
        local_185 = (b_30 > 0.0);
    } else {
        local_185 = false;
    }
    bool _e2891 = local_185;
    if (_e2891) {
        local_186 = (b_30 < 2.4);
    } else {
        local_186 = false;
    }
    bool _e2897 = local_186;
    if (_e2897) {
        float _e2899 = op_f(148);
        float _e2901 = op_f(149);
        float _e2916 = op_f(150);
        vec3 O_7 = (C_13 + vec3(_e2899, ((max(_e2901, -2.0) + 6.0) + (12.0 * (1.0 - exp((-(b_30) * 1.4))))), _e2916));
        vec2 o2_1 = -(O_7.xz);
        float tt_1 = max((-(dot(o2_1, rd_24.xz)) / max(dot(rd_24.xz, rd_24.xz), 1e-5)), 0.0);
        float near_9 = length((o2_1 + (rd_24.xz * tt_1)));
        float y_6 = ((rd_24.y * tt_1) - O_7.y);
        if ((tt_1 < (scene_len_5 + 2.0))) {
            local_187 = (y_6 > -14.0);
        } else {
            local_187 = false;
        }
        bool _e2948 = local_187;
        if (_e2948) {
            local_188 = (y_6 < 900.0);
        } else {
            local_188 = false;
        }
        bool _e2954 = local_188;
        if (_e2954) {
            float _e2957 = op_smooth(0.3, 2.2, b_30);
            float _e2962 = op_smooth(-14.0, 12.0, y_6);
            float narrow = ((1.0 - _e2957) * _e2962);
            float core_5 = exp(-(pow((near_9 / max(((px_a_4 * tt_1) * 1.4), (0.4 + (5.0 * narrow)))), 2.0)));
            float halo_4 = exp((-(near_9) / (3.0 + (16.0 * narrow))));
            vec3 _e2984 = col_4;
            float _e3000 = op_smooth(0.0, 0.08, b_30);
            float _e3003 = op_behind(v_13, tt_1, 0.3);
            col_4 = (_e2984 + ((((((vec3(1.0, 0.9, 0.62) * core_5) * 5.0) + ((OP_GOLD * halo_4) * 0.8)) * narrow) * _e3000) * _e3003));
        }
    }
    vec3 _e3006 = col_4;
    float _e3011 = whiteout;
    col_4 = (_e3006 + (vec3(1.0, 0.84, 0.6) * _e3011));
    vec3 _e3014 = col_4;
    float _e3032 = op_smooth(10.0, 60.0, length(C_13));
    col_4 = (_e3014 + (((vec3(1.0, 0.8, 0.45) * exp((-(abs((_e3 - 0.12))) * 14.0))) * 0.16) * (0.3 + (0.7 * _e3032))));
    float _e3039 = intensity_v();
    float k_51 = clamp(_e3039, 0.0, 1.0);
    vec3 _e3043 = col_4;
    vec3 _e3044 = op_shoulder(_e3043);
    shown = _e3044;
    vec3 _e3046 = shown;
    float _e3053 = figure;
    shown = (_e3046 * (vec3(1.0) - (vec3(0.09, 0.22, 0.34) * _e3053)));
    if (have_2) {
        float since_1 = (_e3 - _e79);
        float _e3060 = op_smooth(-0.02, 0.06, since_1);
        float _e3063 = op_smooth(0.3, 0.82, since_1);
        float bloom = (_e3060 * (1.0 - _e3063));
        if ((bloom > 0.0)) {
            float _e3070 = op_f(148);
            float _e3072 = op_f(150);
            vec3 to_3 = normalize((C_13 + vec3(_e3070, 4.0, _e3072)));
            float mid_3 = pow(max(dot(rd_24, to_3), 0.0), 6.0);
            vec3 gold = mix(vec3(1.0, 0.8, 0.5), vec3(1.0, 0.95, 0.82), mid_3);
            vec3 _e3091 = shown;
            shown = mix(_e3091, gold, (bloom * (0.955 + (0.04 * mid_3))));
        }
    }
    vec3 _e3098 = shown;
    col_4 = mix(_e48, _e3098, k_51);
    vec3 _e3100 = col_4;
    float _e3103 = ign(in_3.position.xy);
    col_4 = (_e3100 + vec3(((_e3103 - 0.5) / 255.0)));
    vec3 _e3110 = col_4;
    vec3 _e3111 = linear_to_srgb(_e3110);
    return vec4(_e3111, 1.0);
}

OpRay op_ray(vec2 uv_5, float d_13) {
    bool _e2 = is_sky(d_13);
    vec3 _e5 = world_offset(uv_5, (_e2 ? 0.5 : d_13));
    vec3 _e7 = world_offset(uv_5, RAY_DEPTH);
    return OpRay(_e5, normalize((_e2 ? _e7 : _e5)), (!(_e2) ? length(_e5) : 1000000000.0), _e2);
}

void main() {
    StageIn in_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    float _e5 = depth_at(in_.uv);
    OpRay _e6 = op_ray(in_.uv, _e5);
    float _e14 = ign(in_.position.xy);
    OpVol _e15 = op_volumes(in_.uv, _e6.rel, _e6.rd, _e6.len, _e6.sky, _e14);
    vec4 _e16 = op_picture(in_, _e15);
    _fs2p_location0 = _e16;
    return;
}

