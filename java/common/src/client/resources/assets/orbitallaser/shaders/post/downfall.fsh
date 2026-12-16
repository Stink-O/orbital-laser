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
struct DfGeo {
    vec2 ax;
    vec2 h0_;
    vec2 hf;
    vec2 c;
    vec2 ps;
    vec2 c0_;
    vec2 s1_;
    vec2 side;
    float y0_;
    float by;
    float roll;
    float mz;
    int mode;
};
struct DfPose {
    vec3 o;
    vec3 a;
    vec3 u;
    vec3 d;
    vec3 s;
    float px;
    float pull;
    float eat;
    vec3 hl;
    float x0_;
    float x1_;
    float crush;
    float tz;
};
struct DfRig {
    vec3 c;
    float w;
    float t;
    vec3 glow;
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
const float DF_XP = -480.0;
const float DF_CUT = 6.8;
const float DF_TURN0_ = 7.2;
const float DF_TURN1_ = 13.2;
const float DF_FIRE0_ = 8.4;
const float DF_FIRE1_ = 10.8;
const float DF_PERIOD = 0.75;
const float DF_BOLT = 1.4;
const float DF_SPLIT = 11.0;
const float DF_MV = 260.0;
const float DF_LS = 1150.0;
const float DF_ELEV = 0.3;
const float DF_MR = 34.0;
const float DF_FR = 11.0;
const float DF_ROCK = 15.4;
const float DF_MET0_ = 2.5;
const float DF_FALL0_ = 17.0;
const float DF_FALL1_ = 30.0;
const float DF_SLIDE = 2.6;
const float DF_BOW = 0.65;
const float DF_GROAN = 34.0;
const float DF_OPEN = 40.0;
const float DF_LIFE = 15.0;
const float DF_SINK0_ = 28.0;
const float DF_SETTLE = 5.5;
const float DF_EMBED = 72.0;
const float DF_THC = 0.19;
const float DF_THS = 0.05;
const float DF_THR = 0.03;
const float DF_REAL_A = 170.0;
const float DF_SLOT = 32.0;
const int DF_SHED = 48;
const int DF_SHED_PER = 6;
const float DF_SHED_T0_ = 15.9;
const float DF_SHED_DT = 1.6;
const int DF_SEC = 8;
const float DF_SWALLOW = 10.4;
const float DF_PHC = 0.12;
const float DF_PHR = 0.035;
const float DF_HOLE_H = 40.0;
const float DF_BETA = 0.111;
const float DF_RS = 13.0;
const int DFD_N = 96;
const int DF_CHUNKS = 10;
const float DF_G = 16.0;
const float DF_KEEL_W = 70.0;
const float DF_SKID_W = 60.0;
const float DF_SLOPE = 1.1;
const float DF_END = 64.0;
const float DF_REST = 38.1;
const float DF_TS = 1.4;
const float DF_BARREL = 32.0;
const float DF_RING_R = 19.0;
const float DF_RING_H = 2.5;
const float DF_FALL_U0_ = 0.3;
const float DF_FALL_K = 1.0649;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

vec2 df_aims[12] = vec2[12](vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0));

vec4 df_bear[12] = vec4[12](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));

bool df_laid = false;

float df_lay_t = 0.0;

vec3 df_lay_aim = vec3(0.0);

vec3 df_lay_mv = vec3(0.0);

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

float depth_at(vec2 uv) {
    float _e4 = textureLod(_group_0_binding_1_fs, orbTopDown(uv), 0.0).r;
    return _e4;
}

bool is_sky(float depth) {
    return (depth <= 0.0);
}

float linear_depth(float depth_1) {
    float n_6 = _group_0_binding_4_fs.view_params.x;
    float f_10 = _group_0_binding_4_fs.view_params.y;
    return ((n_6 * f_10) / ((depth_1 * (f_10 - n_6)) + n_6));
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
    vec3 lo_2 = (c_1 / vec3(12.92));
    vec3 hi_2 = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi_2, lo_2, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_3 = (c_2 * 12.92);
    vec3 hi_3 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_3, lo_3, lessThanEqual(c_2, vec3(0.0031308)));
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
    vec3 i_29 = floor(p_4);
    vec3 f_12 = fract(p_4);
    vec3 u_12 = ((f_12 * f_12) * (vec3(3.0) - (2.0 * f_12)));
    float _e10 = hash31_(i_29);
    float _e16 = hash31_((i_29 + vec3(1.0, 0.0, 0.0)));
    float a_15 = mix(_e10, _e16, u_12.x);
    float _e24 = hash31_((i_29 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_29 + vec3(1.0, 1.0, 0.0)));
    float b_9 = mix(_e24, _e30, u_12.x);
    float _e38 = hash31_((i_29 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_29 + vec3(1.0, 0.0, 1.0)));
    float c_18 = mix(_e38, _e44, u_12.x);
    float _e52 = hash31_((i_29 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_29 + vec3(1.0, 1.0, 1.0)));
    float d_9 = mix(_e52, _e58, u_12.x);
    return mix(mix(a_15, b_9, u_12.y), mix(c_18, d_9, u_12.y), u_12.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_14 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_8 = ((q_14 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_14);
    float _e22 = vnoise3_(r_8);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_5 = ((x * 747796405u) + 2891336453u);
    uint w_4 = (((s_5 >> ((s_5 >> 28u) + 4u)) ^ s_5) * 277803737u);
    return ((w_4 >> 22u) ^ w_4);
}

float fh21_(vec2 p_6) {
    uvec2 q_15 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_15.y);
    uint _e8 = pcg((q_15.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_16 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_16.z);
    uint _e9 = pcg((q_16.y ^ _e7));
    uint _e11 = pcg((q_16.x ^ _e9));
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
    float a_16 = mix(_e10, _e16, u_14.x);
    float _e24 = fh31_((i_31 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_31 + vec3(1.0, 1.0, 0.0)));
    float b_10 = mix(_e24, _e30, u_14.x);
    float _e38 = fh31_((i_31 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_31 + vec3(1.0, 0.0, 1.0)));
    float c_19 = mix(_e38, _e44, u_14.x);
    float _e52 = fh31_((i_31 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_31 + vec3(1.0, 1.0, 1.0)));
    float d_10 = mix(_e52, _e58, u_14.x);
    return mix(mix(a_16, b_10, u_14.y), mix(c_19, d_10, u_14.y), u_14.z);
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
    float c_20 = cos(_e0);
    float s_6 = sin(_e0);
    return vec4(c_20, s_6, -(s_6), c_20);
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
    vec2 nrm = vec2(-(dir_1.y), dir_1.x);
    vec2 ap = (p_13 - a_1);
    float u_15 = clamp((dot(ap, dir_1) / len_2), 0.0, 1.0);
    float _e23 = bolt_disp(len_2, u_15, seed_1, tq_1);
    float off_2 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_15 * len_2));
    float d_11 = length(vec2(off_2, along));
    float w_5 = (wid * (1.0 - (0.75 * u_15)));
    float core_2 = exp(-(pow((d_11 / w_5), 2.0)));
    float g_11 = (1.0 / (1.0 + pow((d_11 / (w_5 * 3.0)), 2.0)));
    return vec3(core_2, (g_11 * g_11), u_15);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_16 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_12 = length((p_14 - (a_2 + (ab_1 * u_16))));
    float ww = (w * (1.0 - (0.65 * u_16)));
    return vec2(exp(-(pow((d_12 / ww), 2.0))), (1.0 / (1.0 + pow((d_12 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_17 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_13 = ((r * cos(a_17)) - (R * 0.5));
    return (exp(-(pow((d_13 / w_1), 2.0))) * (1.0 - smoothstep((R * 0.98), (R * 1.04), r)));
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
    vec3 q_17 = (d_2 * 140.0);
    vec3 f_15 = (fract(q_17) - vec3(0.5));
    float _e11 = fh31_((floor(q_17) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_15, f_15)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_6 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze_6);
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
    float s_7 = sin(ang_1);
    return (((v_3 * c_22) + (cross(a_3, v_3) * s_7)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_22)));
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
    float sk_1 = sqrt(k);
    vec3 ro_1 = -(c_9);
    vec3 ro_s = (((ro_1 - (u_4 * dot(u_4, ro_1))) * sk_1) + ((u_4 * dot(u_4, ro_1)) / vec3(k)));
    vec3 rd_s = (((rd - (u_4 * dot(u_4, rd))) * sk_1) + ((u_4 * dot(u_4, rd)) / vec3(k)));
    vec3 _e30 = rot_axis(ro_s, ax, -(ang_2));
    vec3 ro_l = (_e30 / vec3(hs));
    vec3 _e34 = rot_axis(rd_s, ax, -(ang_2));
    vec3 rd_l = (_e34 / vec3(hs));
    vec3 inv = (vec3(1.0) / mix(rd_l, vec3(1e-6), lessThan(abs(rd_l), vec3(1e-6))));
    vec3 ta_2 = ((vec3(-1.0) - ro_l) * inv);
    vec3 tb_2 = ((vec3(1.0) - ro_l) * inv);
    vec3 tlo = min(ta_2, tb_2);
    vec3 thi = max(ta_2, tb_2);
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
    float u_17 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_17);
    float th_1 = (_e31 - (((3.0 + (3.0 * _e37)) * u_17) * u_17));
    float lift = smoothstep(0.0, 0.45, u_17);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th_1), 0.0, sin(th_1)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_17));
    vec3 dp = (H_1 + (((E1_ * cos(th_1)) + (E2_ * sin(th_1))) * _e89));
    c_10 = (mix(gp, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_8);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_17, lag_2);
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
    pc.tide = vec4(_e32, l0_2, u_17, lag_2);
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
    float b_11 = length((H_2 - (rd_1 * tc)));
    float t0_ = max((tc - infl), 0.0);
    if ((b_11 < infl)) {
        local_9 = ((tc + infl) > 0.0);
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
                        vec2 q_18 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_18 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens_1 = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_9));
                        float beta = (0.62 * sqrt((DISK_IN / dr)));
                        vec3 _e234 = v_4;
                        float g_12 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr), 0.85) * (0.7 + (0.4 * _e197))) * g_12) * 0.95) * hot);
                        float a_d = (clamp(((dens_1 * edge) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_12 * g_12) * g_12), 4.0)) * 1.6));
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
        float w_6 = (1.0 - smoothstep(4.2, 11.4, _e286));
        bool _e293 = captured;
        if (!(_e293)) {
            vec3 _e295 = v_4;
            vec3 dir_b = normalize(mix(rd_1, _e295, w_6));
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
            vec2 uvb = mix(uv2_, _e311.xy, w_6);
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
                local_17 = (w_6 < 0.01);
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
        L.w = w_6;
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
    vec2 i_33 = floor(p_17);
    vec2 f_17 = (p_17 - i_33);
    vec2 u_19 = (((f_17 * f_17) * f_17) * ((f_17 * ((f_17 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_33);
    float a_18 = dot(_e15, f_17);
    vec2 _e21 = grad2_((i_33 + vec2(1.0, 0.0)));
    float b_12 = dot(_e21, (f_17 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_33 + vec2(0.0, 1.0)));
    float c_23 = dot(_e31, (f_17 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_33 + vec2(1.0, 1.0)));
    float d_14 = dot(_e41, (f_17 - vec2(1.0, 1.0)));
    return ((mix(mix(a_18, b_12, u_19.x), mix(c_23, d_14, u_19.x), u_19.y) * 0.9) + 0.5);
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
    uint i_34 = uint(fi_4);
    uint s_9 = uint(seed_11);
    float _e5 = mh(i_34, s_9, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_34, s_9, 6u);
        uint c_24 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_24, s_9, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_24, s_9, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_34, s_9, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_34, s_9, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_24, s_9, 3u);
        float _e54 = mh(i_34, s_9, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_34, s_9, 1u);
    float a_19 = (_e60 * TAU);
    float _e65 = mh(i_34, s_9, 2u);
    float r_10 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_34, s_9, 3u);
    return vec3((cos(a_19) * r_10), (sin(a_19) * r_10), (2.5 + (9.5 * _e75)));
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
    float den = (l2_1 - (rab * rab));
    s_1 = clamp(((den > 1e-6) ? (((rab * dot(rd_2, a_5)) - dot(a_5, ab_2)) / den) : 0.0), 0.0, 1.0);
    float _e23 = s_1;
    float t_12 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_12) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_12) - (a_5 + (ab_2 * _e37)))), t_12, _e42);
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
    bool up_2 = (mode == 4);
    float td = (t_2 - MS_LEAVE);
    if ((td > 0.0)) {
        float u_20 = (td / MS_OUT);
        float lead = (((MS_FAR * u_20) * u_20) * u_20);
        float lag_3 = (MS_FAR * pow(u_20, 4.5));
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
        float s_11 = (1.0 + (70.0 * exp((-(ta_3) * 13.0))));
        if (up_2) {
            f.sy = s_11;
        } else {
            f.sx = s_11;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_11 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_21 = clamp((ta_3 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_21), 4.0)));
            float s_12 = max((1.0 - pow((1.0 - u_21), 2.2)), 0.002);
            f.sx = s_12;
            f.sz = s_12;
            f.sy = s_12;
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
    vec2 a_20 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_20.x - MS_HL) + inset), (((a_20.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_20.x + a_20.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_20.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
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
            float t_lo_2 = (((f_4.y0_ + (_e76 * f_4.sy)) - cam_2.y) / rd_4.y);
            int _e85 = k_5;
            float _e88 = ms_tier_h((_e85 + 1));
            float t_hi = (((f_4.y0_ + (_e88 * f_4.sy)) - cam_2.y) / rd_4.y);
            vec2 _e100 = ms_local(f_4, (cam_2.xz + (rd_4.xz * t_lo_2)));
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
                MsHit _e121 = ms_recess(f_4, cam_2, rd_4, t_lo_2, MS_HANGAR_UP, 1);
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
    float e_4 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_4)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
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
    vec2 q_19 = h.q;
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
    vec3 X_1 = (rd_5 * h.t);
    vec3 green = vec3(0.12, 1.5, 0.3);
    float _e78 = fh21_((floor((q_19 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_19.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_19.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_1 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_19, fp_3);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_19 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
        tone = (((0.55 + (0.7 * _e123.y)) * mix(1.0, 0.25, _e123.x)) * ((h.kind == 0) ? 0.85 : ((h.kind == 1) ? 1.0 : 1.1)));
        float _e175 = tone;
        float _e182 = gnoise2_(((q_19 * 0.006) + vec2(3.1, 7.7)));
        tone = (_e175 * (0.65 + (0.7 * _e182)));
        float _e198 = fh21_((floor((q_19 / vec2(6.0))) + vec2((_e123.y * 91.0), 5.0)));
        float _e199 = tone;
        tone = (_e199 * mix(1.0, (0.65 + ((0.7 * _e198) * _e198)), clamp((2.0 - (fp_3 / 3.0)), 0.0, 1.0)));
        float seam_d = (12.0 - (abs((fract((q_19.y / 24.0)) - 0.5)) * 24.0));
        float _e231 = gnoise2_(vec2((q_19.x * 0.015), (q_19.y * 0.45)));
        float streak = smoothstep(0.45, 0.75, _e231);
        float _e235 = tone;
        tone = (_e235 * (1.0 - (((0.45 * exp((-(seam_d) / 2.5))) * streak) * clamp((2.0 - (fp_3 / 2.0)), 0.0, 1.0))));
        if ((_e123.y > 0.82)) {
            vec2 rdl = vec2(dot(rd_5.xz, f_5.ax), dot(rd_5.xz, f_5.sd));
            vec2 qd = (q_19 + (rdl * (4.0 / max(rd_5.y, 0.2))));
            if (any(notEqual(floor((qd / _e123.zw)), floor((q_19 / _e123.zw))))) {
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
                tone = (_e313 * mix(1.0, (0.75 + (0.5 * smoothstep(0.15, 0.35, abs((fract((q_19.y / 2.5)) - 0.5))))), clamp((1.5 - fp_3), 0.0, 1.0)));
            } else {
                if ((_e123.y < 0.12)) {
                    float slot_1 = (step(abs((fract((q_19.x / 4.0)) - 0.5)), 0.3) * step(abs((fract((q_19.y / _e123.w)) - 0.5)), 0.3));
                    float _e356 = tone;
                    tone = (_e356 * mix(1.0, (1.0 - (0.85 * slot_1)), clamp((2.0 - (fp_3 / 1.5)), 0.0, 1.0)));
                }
            }
        }
        if ((h.kind == 1)) {
            local_26 = (abs(q_19.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_19.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_3)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_19 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_19.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_19.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_3 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_19.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc = floor((q_19 / vec2(16.0)));
            float _e490 = fh21_((sc + vec2(5.0, 83.0)));
            vec2 dv = (q_19 - ((sc + vec2(0.5)) * 16.0));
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
                float _e531 = ms_line(dd, 0.6, fp_3);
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
        float _e579 = ms_tier(q_19, h.kind);
        float edge_1 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_19);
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
        float _e620 = ms_line((abs((fract(((q_19.x / 120.0) + 0.5)) - 0.5)) * 120.0), 0.5, fp_3);
        float _e636 = fh21_(vec2(floor(((q_19.x / 120.0) + 0.5)), (floor((q_19.y / 70.0)) + 40.0)));
        s_2 = ((_e620 * 0.35) * step(0.4, _e636));
        if ((h.kind == 0)) {
            float _e644 = s_2;
            float _e651 = ms_line(abs((abs(q_19.y) - 20.0)), 0.5, fp_3);
            s_2 = (_e644 + (_e651 * 0.6));
        } else {
            float _e655 = s_2;
            float _e659 = ms_tier(q_19, (h.kind - 1));
            float _e663 = ms_line((_e659 - 1.4), 0.6, fp_3);
            s_2 = (_e655 + (_e663 * 1.3));
        }
        vec3 _e667 = emit;
        float _e668 = s_2;
        emit = (_e667 + ((green * _e668) * glow_1));
        if ((h.kind > 0)) {
            float row = floor((q_19.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_19.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_19.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_15 = length((q_19 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_15, 0.45, fp_3);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_19.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_16 = length((q_19 - vec2(lx, (sign(q_19.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_19.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_16, 1.3, fp_3);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_6 = (q_19 - vec2(70.0, 0.0));
            float re = length(e_6);
            float ae = atan(e_6.y, e_6.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_6 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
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
                vec2 hq = (q_19 - vec2(-290.0, 0.0));
                float _e937 = ms_line((abs((fract(((hq.y / 16.0) + 0.5)) - 0.5)) * 16.0), 1.2, fp_3);
                float docked = max(((abs((fract((hq.x / 30.0)) - 0.5)) * 30.0) - 9.0), ((abs((fract((hq.y / 16.0)) - 0.5)) * 16.0) - 4.0));
                float _e965 = fh21_(floor((hq / vec2(30.0))));
                tone = (0.35 * (0.8 + (0.4 * _e965)));
                rough = 0.7;
                vec3 inner = ((vec3(0.8, 1.6, 0.9) * (0.25 + (1.2 * _e937))) * on_1);
                vec3 _e983 = emit;
                emit = (_e983 + (inner * ((docked < 0.0) ? 0.1 : 1.0)));
            } else {
                if ((h.kind == 3)) {
                    int k_14 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_19 + vec2(1.0, 0.0)), k_14);
                    float _e1017 = ms_tier((q_19 - vec2(1.0, 0.0)), k_14);
                    float _e1023 = ms_tier((q_19 + vec2(0.0, 1.0)), k_14);
                    float _e1028 = ms_tier((q_19 - vec2(0.0, 1.0)), k_14);
                    n2_ = vec2((_e1012 - _e1017), (_e1023 - _e1028));
                } else {
                    if ((h.kind == 5)) {
                        n2_ = (vec2(70.0, 0.0) - q_19);
                    } else {
                        vec2 hq_1 = (q_19 - vec2(-290.0, 0.0));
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
                float u_23 = ((h.kind == 5) ? (atan(q_19.y, (q_19.x - MS_EM_X)) * MS_EYE_R) : dot(q_19, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_3 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_3));
                float _e1125 = fh21_(vec2(floor((u_23 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_23 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_23 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_23 / 3.5)) - 0.5)), 0.3));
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
                    local_34 = (q_19.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_19.y / 14.0)) - 0.5)) * 14.0);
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
                    bool big_1 = (h.h > MS_TIER_C);
                    float pitch = (big_1 ? 90.0 : 50.0);
                    float r_12 = (big_1 ? 34.0 : 14.0);
                    float zc = ((floor((q_19.y / pitch)) + 0.5) * pitch);
                    float vc = (big_1 ? 103.0 : 14.0);
                    float d_17 = length(vec2((q_19.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big_1 ? 200.0 : 160.0))) {
                        local_36 = (d_17 < (r_12 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_17, r_12)));
                        float _e1323 = ms_line((d_17 - r_12), 1.5, fp_3);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_12 * 0.2), r_12, d_17)) * 1.2));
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
    vec3 lf = (X_1 - focus);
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
            float rr_4 = length(((cam_3.xz + (rd0_.xz * t_cl)) - base_1.c));
            float ripple = (exp(-(pow(((rr_4 - (tr * 650.0)) / (40.0 + (tr * 15.0))), 2.0))) * exp((-(tr) * 0.8)));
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
            vec2 hw_1 = (vec2(_e207, _e217) - vec2(0.5));
            vec2 _e222 = off;
            off = (_e222 + (((hw_1 * 0.006) * m_6) * k_6));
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
        float head_2 = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_3 ? 0.0 : head_2), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_3 ? 0.0 : (head_2 - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_3 ? ((MS_TOP - head_2) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_3 ? 30000.0 : 0.0)), _e130.y) - cam_4));
        float w_7 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_52 = (_e151.y > scene_len_1);
        } else {
            local_52 = false;
        }
        bool _e163 = local_52;
        float vis_1 = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_7), 2.0)))) * (3.0 / w_7)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis_1) * k_7));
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
                float w_8 = max((16.0 + (30.0 * _e236.z)), (_e236.y * 0.0015));
                if (!(sky_1)) {
                    local_54 = (_e236.y > scene_len_1);
                } else {
                    local_54 = false;
                }
                bool _e252 = local_54;
                float vis_2 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_8), 2.0)))) * (16.0 / w_8)) * (1.0 - _e236.z)) * 0.8) * vis_2) * k_7));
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
                float a_21 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_21) * 30.0)), (sin(a_21) * 30.0)));
                vec3 e3_ = (vec3(_e40.x, (f_8.y0_ + MS_EYE_UP), _e40.y) - cam_5);
                vec3 _e48 = ray_seg(rdb, e3_, focus_1);
                float w_9 = max((1.2 + (0.8 * core_env)), (_e48.y * 0.0012));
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
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_9 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_9 * 2.5)), 2.0))))) * (1.2 / w_9)) * conv_env) * flick_1) * vis_3) * k_8));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_1 = dot(focus_1, rdb);
        if ((tc_1 > 0.0)) {
            float dc = length((focus_1 - (rdb * tc_1)));
            float R_3 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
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
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_3), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_3))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_3 * 5.0)))) * 0.4)) * core_env) * vis_4) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

DfGeo df_geo() {
    DfGeo g = DfGeo(vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0), 0.0, 0.0, 0.0, 0.0, 0);
    bool local_60 = false;
    vec3 _e1 = target_pos();
    vec2 _e3 = ms_axis();
    g.ax = _e3;
    float _e6 = g.ax.y;
    float _e10 = g.ax.x;
    vec2 right = vec2(-(_e6), _e10);
    int _e13 = approach();
    g.mode = _e13;
    vec2 _e16 = g.ax;
    int _e19 = g.mode;
    int _e25 = g.mode;
    vec2 _e30 = g.ax;
    int _e32 = g.mode;
    g.h0_ = ((_e32 == 1) ? _e30 : ((_e25 == 3) ? -(right) : ((_e19 == 2) ? right : -(_e16))));
    vec2 _e38 = g.h0_;
    int _e40 = g.mode;
    if (!((_e40 == 0))) {
        int _e47 = g.mode;
        local_60 = (_e47 >= 4);
    } else {
        local_60 = true;
    }
    bool _e51 = local_60;
    g.hf = (_e51 ? right : _e38);
    vec2 _e56 = g.h0_;
    g.c = (_e1.xz - (_e56 * MS_EM_X));
    vec2 _e62 = g.c;
    vec2 _e64 = g.hf;
    g.s1_ = (_e62 + (_e64 * DF_XP));
    vec2 _e71 = g.ax;
    float _e76 = _group_0_binding_4_fs.mod_params[3].z;
    g.ps = (_e1.xz + (_e71 * _e76));
    vec2 _e81 = g.ps;
    vec2 _e83 = g.ps;
    vec2 _e85 = g.s1_;
    g.c0_ = (_e81 - ((_e83 - _e85) * DF_BETA));
    g.y0_ = (_e1.y + MS_H);
    float _e95 = block_y();
    g.by = _e95;
    float _e96 = seed_v();
    uint s_13 = uint(_e96);
    vec2 _e100 = g.hf;
    float _e104 = mh(7u, s_13, 1u);
    int _e112 = g.mode;
    g.side = ((_e112 == 1) ? (right * ((_e104 < 0.5) ? 1.0 : -1.0)) : -(_e100));
    float _e118 = g.hf.y;
    float _e122 = g.ax.x;
    float _e126 = g.hf.x;
    float _e129 = g.ax.y;
    float far_2 = ((-(_e118) * _e122) + (_e126 * _e129));
    float _e135 = mh(7u, s_13, 2u);
    g.roll = ((abs(far_2) > 0.3) ? sign(far_2) : ((_e135 < 0.5) ? 1.0 : -1.0));
    float _e149 = mh(7u, s_13, 3u);
    g.mz = ((_e149 < 0.5) ? 1.0 : -1.0);
    DfGeo _e155 = g;
    return _e155;
}

vec2 df_heading(DfGeo g_1, float t_4) {
    bool local_61 = false;
    if (!((g_1.mode == 0))) {
        local_61 = (g_1.mode >= 4);
    } else {
        local_61 = true;
    }
    bool _e12 = local_61;
    if (_e12) {
        float a_22 = (-1.5707963 * smoothstep(DF_TURN0_, DF_TURN1_, t_4));
        return vec2(((g_1.h0_.x * cos(a_22)) - (g_1.h0_.y * sin(a_22))), ((g_1.h0_.x * sin(a_22)) + (g_1.h0_.y * cos(a_22))));
    }
    return g_1.h0_;
}

vec3 df_hover(DfGeo g_2, float t_5, vec3 l_1) {
    vec2 _e3 = df_heading(g_2, t_5);
    vec2 xz_1 = ((g_2.c + (_e3 * l_1.x)) + (vec2(-(_e3.y), _e3.x) * l_1.z));
    return vec3(xz_1.x, (g_2.y0_ + l_1.y), xz_1.y);
}

DfPose df_bare(vec3 o_1, vec3 a_8, vec3 u_7, vec3 d_6) {
    DfPose P = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    P.o = o_1;
    P.a = a_8;
    P.u = u_7;
    P.d = d_6;
    P.s = vec3(1.0);
    P.px = 0.0;
    P.pull = 0.0;
    P.eat = 0.0;
    P.hl = vec3(0.0);
    P.x0_ = -10000.0;
    P.x1_ = 10000.0;
    P.crush = 0.0;
    P.tz = 1.0;
    DfPose _e29 = P;
    return _e29;
}

DfPose df_from_ms(MsFrame f_9, vec3 cam_6) {
    DfPose P_1 = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    vec2 c_26 = (f_9.c + (f_9.ax * f_9.shift));
    DfPose _e28 = df_bare((vec3(c_26.x, f_9.y0_, c_26.y) - cam_6), vec3(f_9.ax.x, 0.0, f_9.ax.y), vec3(0.0, 1.0, 0.0), vec3(f_9.sd.x, 0.0, f_9.sd.y));
    P_1 = _e28;
    P_1.s = vec3(f_9.sx, f_9.sy, f_9.sz);
    P_1.px = f_9.px;
    DfPose _e37 = P_1;
    return _e37;
}

vec2 df_drop(float r_5) {
    bool local_62 = false;
    float a_23 = clamp((r_5 / 0.7), 0.0, 1.0);
    float b_13 = clamp(((r_5 - 3.2) / 0.6), 0.0, 1.0);
    float c_27 = clamp(((r_5 - 0.7) / 2.5), 0.0, 1.0);
    if ((c_27 > 0.0)) {
        local_62 = (c_27 < 1.0);
    } else {
        local_62 = false;
    }
    bool _e21 = local_62;
    float dc_1 = (_e21 ? 1.0 : 0.0);
    float f_18 = (max((r_5 - 4.0), 0.0) / 9.0);
    return vec2(((((((0.07 * a_23) * a_23) * (3.0 - (2.0 * a_23))) + (((0.05 * b_13) * b_13) * (3.0 - (2.0 * b_13)))) - (0.012 * sin((3.1415927 * c_27)))) + ((0.88 * f_18) * f_18)), ((((((0.42 * a_23) * (1.0 - a_23)) / 0.7) + (((0.3 * b_13) * (1.0 - b_13)) / 0.6)) - ((0.0150796445 * cos((3.1415927 * c_27))) * dc_1)) + ((1.76 * f_18) / 9.0)));
}

vec2 df_lurch(float r_6) {
    float free = smoothstep(0.0, 1.0, ((r_6 - 4.0) / 9.0));
    float wal = ((1.0 - smoothstep(0.0, 1.0, ((r_6 - 9.0) / 4.0))) * smoothstep(0.0, 1.0, r_6));
    return vec2(((((0.35 * smoothstep(0.0, 1.0, (r_6 / 0.8))) + (0.25 * smoothstep(0.0, 1.0, ((r_6 - 3.2) / 0.7)))) + (0.4 * free)) + ((0.16 * sin((r_6 * 1.9))) * wal)), ((((0.3 * smoothstep(0.0, 1.0, ((r_6 - 0.2) / 0.8))) + (0.3 * smoothstep(0.0, 1.0, ((r_6 - 3.3) / 0.7)))) + (0.4 * free)) + ((0.17 * sin(((r_6 * 2.3) + 1.0))) * wal)));
}

DfPose df_pose(DfGeo g_3, float t_6, vec3 cam_7) {
    vec2 s_3 = vec2(0.0);
    float y = 0.0;
    float th = 0.0;
    float ph = 0.0;
    bool local_63 = false;
    vec2 _e3 = df_heading(g_3, t_6);
    s_3 = (g_3.c + (_e3 * DF_XP));
    y = g_3.y0_;
    if ((t_6 > DF_ROCK)) {
        float r_14 = (t_6 - DF_ROCK);
        ph = ((0.07 * exp((-(r_14) * 1.1))) * sin((r_14 * 4.5)));
        th = ((0.025 * exp((-(r_14) * 1.3))) * sin((r_14 * 5.2)));
    }
    float yc = (g_3.by + 6.0);
    float yr = (g_3.by - DF_EMBED);
    if ((t_6 >= DF_FALL0_)) {
        local_63 = (t_6 < DF_FALL1_);
    } else {
        local_63 = false;
    }
    bool _e52 = local_63;
    if (_e52) {
        float u_24 = ((t_6 - DF_FALL0_) / 13.0);
        s_3 = (g_3.s1_ + ((g_3.c0_ - g_3.s1_) * pow(max(u_24, 1e-6), 1.25)));
        vec2 _e72 = df_drop((t_6 - DF_FALL0_));
        y = (g_3.y0_ - ((g_3.y0_ - yc) * _e72.x));
        vec2 _e78 = df_lurch((t_6 - DF_FALL0_));
        th = (DF_THC * _e78.x);
        float _e82 = ph;
        ph = (_e82 + ((DF_PHC * _e78.y) * g_3.roll));
    } else {
        if ((t_6 >= DF_FALL1_)) {
            float tau_2 = min(((t_6 - DF_FALL1_) / DF_SLIDE), 1.0);
            float e_7 = (1.0 - ((1.0 - tau_2) * (1.0 - tau_2)));
            float f_19 = (1.0 - pow((1.0 - clamp((((t_6 - DF_FALL1_) - DF_SLIDE) / DF_SETTLE), 0.0, 1.0)), 3.0));
            float ys = (g_3.by - DF_SINK0_);
            s_3 = (g_3.c0_ + ((g_3.ps - g_3.c0_) * e_7));
            y = ((yc + ((ys - yc) * e_7)) + ((yr - ys) * f_19));
            float b0_ = (t_6 - DF_FALL1_);
            float tp_1 = min((b0_ / DF_BOW), 1.0);
            th = ((DF_THS + (0.14 * (1.0 - (tp_1 * tp_1)))) + (-0.020000001 * f_19));
            float _e148 = ph;
            ph = (_e148 + ((DF_PHR + ((0.08499999 * (1.0 - tp_1)) * (1.0 - tp_1))) * g_3.roll));
            float bs = (b0_ - DF_BOW);
            if ((bs > 0.0)) {
                float _e165 = th;
                th = (_e165 + ((0.03 * exp((-(bs) * 2.8))) * sin((bs * 7.5))));
                float _e177 = ph;
                ph = (_e177 + (((0.02 * exp((-(bs) * 3.0))) * sin((bs * 8.0))) * g_3.roll));
            }
            float _e191 = y;
            y = (_e191 + ((1.5 * exp((-(b0_) * 1.8))) * sin((b0_ * 29.0))));
            float _e203 = th;
            th = (_e203 + ((0.004 * exp((-(b0_) * 1.8))) * sin((b0_ * 23.0))));
            float b_14 = ((t_6 - DF_FALL1_) - DF_SLIDE);
            if ((b_14 > 0.0)) {
                float _e221 = th;
                th = (_e221 + ((0.012 * exp((-(b_14) * 2.5))) * sin((b_14 * 7.0))));
            }
        }
    }
    vec3 a3_ = vec3(_e3.x, 0.0, _e3.y);
    vec3 s3_ = vec3(-(_e3.y), 0.0, _e3.x);
    float _e243 = th;
    float _e246 = th;
    float _e249 = th;
    vec3 a_24 = vec3((a3_.x * cos(_e243)), sin(_e246), (a3_.z * cos(_e249)));
    float _e255 = th;
    float _e258 = th;
    float _e262 = th;
    vec3 u1_ = vec3((-(a3_.x) * sin(_e255)), cos(_e258), (-(a3_.z) * sin(_e262)));
    float _e267 = s_3.x;
    float _e268 = y;
    float _e270 = s_3.y;
    float _e276 = ph;
    float _e279 = ph;
    float _e283 = ph;
    float _e286 = ph;
    DfPose _e290 = df_bare(((vec3(_e267, _e268, _e270) - cam_7) - (a_24 * DF_XP)), a_24, ((u1_ * cos(_e276)) + (s3_ * sin(_e279))), ((s3_ * cos(_e283)) - (u1_ * sin(_e286))));
    return _e290;
}

vec3 df_local(DfPose P_2, vec3 p_20) {
    vec3 r_15 = (p_20 - P_2.o);
    return vec3(dot(r_15, P_2.a), dot(r_15, P_2.u), dot(r_15, P_2.d));
}

vec3 df_world(DfPose P_3, vec3 l_2) {
    return (((P_3.o + (P_3.a * l_2.x)) + (P_3.u * l_2.y)) + (P_3.d * l_2.z));
}

float df_jag(float y_1, float h_1) {
    float _e10 = fvnoise(vec2((y_1 * 0.045), (floor((h_1 / 7.0)) * 1.7)));
    float _e20 = fvnoise(vec2((y_1 * 0.09), (h_1 * 0.07)));
    float _e31 = fvnoise(vec2((y_1 * 0.37), (h_1 * 0.31)));
    return (((15.0 * (_e10 - 0.5)) + (14.0 * (_e20 - 0.5))) + (6.0 * (_e31 - 0.5)));
}

vec3 df_plan(DfPose P_4, vec3 l_3) {
    vec2 q_7 = vec2(0.0);
    float gone = 0.0;
    bool local_64 = false;
    bool local_65 = false;
    q_7 = vec2((((l_3.x - P_4.px) / P_4.s.x) + P_4.px), (l_3.z / P_4.s.z));
    if ((P_4.tz < 1.0)) {
        float _e21 = q_7.y;
        float _e24 = q_7.x;
        q_7.y = (_e21 / mix(P_4.tz, 1.0, clamp(((_e24 - P_4.px) / (P_4.x1_ - P_4.x0_)), 0.0, 1.0)));
    }
    if ((P_4.crush > 0.0)) {
        vec2 _e40 = q_7;
        vec2 dq = (_e40 - P_4.hl.xz);
        float dent = (0.6 + ((0.4 * sin(((dq.x * 0.07) + (l_3.y * 0.05)))) * sin(((dq.y * 0.09) - (l_3.y * 0.04)))));
        vec2 _e65 = q_7;
        q_7 = (_e65 + (((dq * P_4.crush) * dent) * exp((-(dot(dq, dq)) / 26000.0))));
    }
    if ((P_4.eat > 0.0)) {
        gone = ((length((l_3 - P_4.hl)) < P_4.eat) ? 10000.0 : 0.0);
    }
    if (!((P_4.x0_ > -1000.0))) {
        local_64 = (P_4.x1_ < 1000.0);
    } else {
        local_64 = true;
    }
    bool _e97 = local_64;
    if (_e97) {
        float _e99 = q_7.y;
        float _e101 = df_jag(_e99, l_3.y);
        float _e102 = gone;
        float _e104 = q_7.x;
        if (!((_e104 < (P_4.x0_ + _e101)))) {
            float _e112 = q_7.x;
            local_65 = (_e112 > (P_4.x1_ + _e101));
        } else {
            local_65 = true;
        }
        bool _e117 = local_65;
        gone = max(_e102, (_e117 ? 10000.0 : 0.0));
    }
    vec2 _e122 = q_7;
    float _e123 = gone;
    return vec3(_e122, _e123);
}

vec2 df_bat_c(int i_11) {
    float x_10 = (-450.0 + (150.0 * float((i_11 % 6))));
    float _e13 = ms_half_w(x_10);
    return vec2(x_10, (((i_11 < 6) ? 1.0 : -1.0) * (_e13 - 30.0)));
}

float df_ring(vec2 q_8) {
    int i_35 = (int(clamp(floor((((q_8.x + 450.0) / 150.0) + 0.5)), 0.0, 5.0)) + ((q_8.y >= 0.0) ? 0 : 6));
    vec2 _e20 = df_bat_c(i_35);
    return (length((q_8 - _e20)) - DF_RING_R);
}

vec3 df_met_head(vec3 aim, vec3 mv, float t_7) {
    return (aim - (mv * (DF_LS + (DF_MV * (DF_SPLIT - t_7)))));
}

vec2 df_aim(DfGeo g_4, int i_12, float t_8, vec3 aim_1, vec3 mv_1) {
    float tt = min(t_8, DF_FALL0_);
    vec2 _e7 = df_bat_c(i_12);
    vec3 _e12 = df_hover(g_4, tt, vec3(_e7.x, 157.5, _e7.y));
    vec3 _e17 = df_met_head(aim_1, mv_1, min((tt + DF_BOLT), DF_SPLIT));
    vec3 at = ((tt >= DF_SPLIT) ? (aim_1 - (mv_1 * DF_LS)) : _e17);
    vec3 w_10 = (at - _e12);
    vec2 _e25 = df_heading(g_4, tt);
    vec3 l_8 = vec3(dot(w_10.xz, _e25), w_10.y, dot(w_10.xz, vec2(-(_e25.y), _e25.x)));
    float sl_2 = smoothstep(DF_CUT, 8.2, t_8);
    float el = clamp(atan(l_8.y, length(l_8.xz)), 0.04, 1.3);
    return vec2((atan(l_8.z, l_8.x) * sl_2), (mix(0.03, el, sl_2) * (1.0 - (0.9 * smoothstep(DF_FALL1_, 30.5, t_8)))));
}

void df_lay() {
    int i_13 = 0;
    bool _e1 = df_laid;
    if (_e1) {
        return;
    }
    DfGeo _e2 = df_geo();
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e37 = i_13;
            i_13 = (_e37 + 1);
        }
        loop_init_7 = false;
        int _e5 = i_13;
        if ((_e5 < 12)) {
        } else {
            break;
        }
        {
            int _e9 = i_13;
            int _e11 = i_13;
            float _e13 = df_lay_t;
            vec3 _e15 = df_lay_aim;
            vec3 _e17 = df_lay_mv;
            vec2 _e18 = df_aim(_e2, _e11, _e13, _e15, _e17);
            df_aims[_e9] = _e18;
            int _e20 = i_13;
            int _e23 = i_13;
            float _e26 = df_aims[_e23].x;
            int _e29 = i_13;
            float _e32 = df_aims[_e29].x;
            int _e34 = i_13;
            vec2 _e35 = df_bat_c(_e34);
            df_bear[_e20] = vec4(cos(_e26), sin(_e32), _e35);
        }
    }
    df_laid = true;
    return;
}

vec4 df_house(vec2 q_9) {
    float idx = clamp(floor((((q_9.x + 450.0) / 150.0) + 0.5)), 0.0, 5.0);
    int i_36 = (int(idx) + ((q_9.y >= 0.0) ? 0 : 6));
    df_lay();
    vec4 b_15 = df_bear[i_36];
    vec2 dq_1 = ((q_9 - b_15.zw) / vec2(1.4));
    vec2 f_20 = b_15.xy;
    vec2 r_16 = vec2(dot(dq_1, f_20), ((dq_1.y * f_20.x) - (dq_1.x * f_20.y)));
    float front = max(max((abs(r_16.y) - 8.0), (r_16.x - 9.0)), max(((((r_16.x - 9.0) * 0.6) + ((abs(r_16.y) - 8.0) * 0.8)) + 2.2), (-3.0 - r_16.x)));
    float back = (length((r_16 - vec2(-3.0, 0.0))) - 8.0);
    return vec4(r_16, (min(front, back) * DF_TS), float(i_36));
}

float df_turret(vec2 q_10, float h_2) {
    vec4 _e2 = df_house(q_10);
    float _e4 = df_ring(q_10);
    float t_13 = ((h_2 < 152.5) ? _e4 : _e2.z);
    float sec_1 = floor((q_10.x / 90.0));
    float _e14 = fh21_(vec2(sec_1, 71.0));
    float w_11 = (34.0 + (14.0 * _e14));
    float spine = max(max((abs(q_10.y) - w_11), (q_10.x - 300.0)), (-390.0 - q_10.x));
    return min(t_13, max(spine, (abs((q_10.x - ((sec_1 + 0.5) * 90.0))) - 42.0)));
}

float df_foot(DfPose P_5, vec3 l_4, int k_9) {
    vec3 _e3 = df_plan(P_5, l_4);
    if ((k_9 == 3)) {
        float _e11 = df_turret(_e3.xy, (l_4.y / P_5.s.y));
        return (_e11 + _e3.z);
    }
    float _e15 = ms_tier(_e3.xy, k_9);
    return (_e15 + _e3.z);
}

MsHit df_recess(DfPose P_6, vec3 o_2, vec3 v_6, float t_lo_1, float up_1, int which_1) {
    MsHit hit_3 = MsHit(0.0, vec2(0.0), 0.0, 0);
    float a_9 = 0.0;
    float b_6 = 0.0;
    int i_14 = 0;
    float t_c_1 = (((up_1 * P_6.s.y) - o_2.y) / v_6.y);
    vec3 _e16 = df_plan(P_6, (o_2 + (v_6 * t_c_1)));
    vec2 q_c = _e16.xy;
    float _e18 = ms_hangar(q_c);
    float _e19 = ms_eye(q_c);
    if ((((which_1 == 0) ? _e19 : _e18) < 0.0)) {
        hit_3.t = t_c_1;
        hit_3.q = q_c;
        hit_3.h = up_1;
        hit_3.kind = ((which_1 == 0) ? 4 : 6);
        MsHit _e34 = hit_3;
        return _e34;
    }
    a_9 = t_lo_1;
    b_6 = t_c_1;
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e58 = i_14;
            i_14 = (_e58 + 1);
        }
        loop_init_8 = false;
        int _e39 = i_14;
        if ((_e39 < 5)) {
        } else {
            break;
        }
        {
            float _e42 = a_9;
            float _e43 = b_6;
            float m_7 = (0.5 * (_e42 + _e43));
            vec3 _e49 = df_plan(P_6, (o_2 + (v_6 * m_7)));
            vec2 qm = _e49.xy;
            float _e51 = ms_hangar(qm);
            float _e52 = ms_eye(qm);
            if ((((which_1 == 0) ? _e52 : _e51) < 0.0)) {
                a_9 = m_7;
            } else {
                b_6 = m_7;
            }
        }
    }
    float _e62 = b_6;
    hit_3.t = _e62;
    float _e64 = b_6;
    vec3 _e67 = df_plan(P_6, (o_2 + (v_6 * _e64)));
    hit_3.q = _e67.xy;
    float _e72 = b_6;
    hit_3.h = ((o_2.y + (v_6.y * _e72)) / P_6.s.y);
    hit_3.kind = ((which_1 == 0) ? 5 : 7);
    MsHit _e84 = hit_3;
    return _e84;
}

MsHit df_trace(DfPose P_7, vec3 ro, vec3 rd_7) {
    MsHit hit_4 = MsHit(0.0, vec2(0.0), 0.0, 0);
    bool local_66 = false;
    bool hangar = false;
    bool local_67 = false;
    int k_10 = 0;
    bool local_68 = false;
    float ta_1 = 0.0;
    float tb = 0.0;
    bool floor_in = false;
    bool roof_in = false;
    bool local_69 = false;
    bool local_70 = false;
    bool local_71 = false;
    bool local_72 = false;
    bool local_73 = false;
    bool local_74 = false;
    bool local_75 = false;
    bool local_76 = false;
    bool local_77 = false;
    bool local_78 = false;
    float a_10 = 0.0;
    float fa = 0.0;
    int i_15 = 0;
    float lo = 0.0;
    float hi = 0.0;
    int j_1 = 0;
    float a_11 = 0.0;
    int i_16 = 0;
    float lo_1 = 0.0;
    float hi_1 = 0.0;
    int j_2 = 0;
    hit_4.t = 1000000000.0;
    hit_4.q = vec2(0.0);
    hit_4.h = 0.0;
    hit_4.kind = -1;
    vec3 _e13 = df_local(P_7, ro);
    vec3 v_9 = vec3(dot(rd_7, P_7.a), dot(rd_7, P_7.u), dot(rd_7, P_7.d));
    vec3 iv = (vec3(1.0) / mix(v_9, vec3(1e-6), lessThan(abs(v_9), vec3(1e-6))));
    vec3 lo_4 = vec3((((max(-560.0, (P_7.x0_ - 30.0)) - P_7.px) * P_7.s.x) + P_7.px), 0.0, (-302.0 * P_7.s.z));
    vec3 hi_4 = vec3((((min(560.0, (P_7.x1_ + 30.0)) - P_7.px) * P_7.s.x) + P_7.px), (162.0 * P_7.s.y), (302.0 * P_7.s.z));
    vec3 t1_ = ((lo_4 - _e13) * iv);
    vec3 t2_ = ((hi_4 - _e13) * iv);
    vec3 tmin = min(t1_, t2_);
    vec3 tmax_1 = max(t1_, t2_);
    float bx0_ = max(max(tmin.x, tmin.z), 0.0);
    float bx1_ = min(tmax_1.x, tmax_1.z);
    if (!((bx1_ < max(bx0_, max(tmin.y, 0.0))))) {
        local_66 = (tmax_1.y < bx0_);
    } else {
        local_66 = true;
    }
    bool _e95 = local_66;
    if (_e95) {
        MsHit _e96 = hit_4;
        return _e96;
    }
    if ((_e13.y < 0.0)) {
        local_67 = (v_9.y > 0.0);
    } else {
        local_67 = false;
    }
    bool below = local_67;
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            int _e518 = k_10;
            k_10 = (_e518 + 1);
        }
        loop_init_9 = false;
        int _e111 = k_10;
        if ((_e111 < 4)) {
        } else {
            break;
        }
        {
            if (below) {
                int _e117 = hit_4.kind;
                local_68 = (_e117 >= 0);
            } else {
                local_68 = false;
            }
            bool _e121 = local_68;
            if (_e121) {
                break;
            }
            int _e122 = k_10;
            float _e123 = ms_tier_h(_e122);
            int _e125 = k_10;
            float y0_ = (((_e125 == 3) ? MS_TOP : _e123) * P_7.s.y);
            int _e133 = k_10;
            float _e136 = ms_tier_h((_e133 + 1));
            int _e137 = k_10;
            int _e142 = k_10;
            float y1_ = (((_e142 == 3) ? 162.0 : ((_e137 < 2) ? _e136 : MS_TOP)) * P_7.s.y);
            ta_1 = bx0_;
            float _e151 = hit_4.t;
            tb = min(bx1_, _e151);
            floor_in = false;
            roof_in = false;
            if ((abs(v_9.y) > 1e-6)) {
                float sa = ((y0_ - _e13.y) * iv.y);
                float sb = ((y1_ - _e13.y) * iv.y);
                float _e171 = ta_1;
                if ((min(sa, sb) > _e171)) {
                    ta_1 = min(sa, sb);
                    floor_in = (v_9.y > 0.0);
                    roof_in = (v_9.y < 0.0);
                }
                float _e180 = tb;
                tb = min(_e180, max(sa, sb));
            } else {
                if (!((_e13.y < y0_))) {
                    local_69 = (_e13.y > y1_);
                } else {
                    local_69 = true;
                }
                bool _e191 = local_69;
                if (_e191) {
                    continue;
                }
            }
            float _e192 = tb;
            float _e193 = ta_1;
            if (!((_e192 <= _e193))) {
                int _e198 = k_10;
                if ((_e198 == 2)) {
                    bool _e203 = hangar;
                    local_71 = _e203;
                } else {
                    local_71 = false;
                }
                bool _e205 = local_71;
                local_70 = _e205;
            } else {
                local_70 = true;
            }
            bool _e207 = local_70;
            if (_e207) {
                continue;
            }
            float _e208 = ta_1;
            vec3 la = (_e13 + (v_9 * _e208));
            int _e211 = k_10;
            if ((_e211 == 1)) {
                bool _e216 = floor_in;
                local_72 = _e216;
            } else {
                local_72 = false;
            }
            bool _e218 = local_72;
            if (_e218) {
                vec3 _e219 = df_plan(P_7, la);
                float _e221 = ms_hangar(_e219.xy);
                if ((_e221 < 0.0)) {
                    float _e228 = ms_outline(_e219.xy, 40.0);
                    local_73 = (_e228 < 0.0);
                } else {
                    local_73 = false;
                }
                bool _e232 = local_73;
                if (_e232) {
                    local_74 = (_e219.z < 1.0);
                } else {
                    local_74 = false;
                }
                bool _e239 = local_74;
                if (_e239) {
                    hangar = true;
                    float _e241 = ta_1;
                    MsHit _e244 = df_recess(P_7, _e13, v_9, _e241, MS_HANGAR_UP, 1);
                    float _e247 = hit_4.t;
                    if ((_e244.t < _e247)) {
                        hit_4 = _e244;
                    }
                    continue;
                }
            }
            int _e249 = k_10;
            float _e250 = df_foot(P_7, la, _e249);
            if ((_e250 < 0.0)) {
                vec3 _e253 = df_plan(P_7, la);
                vec2 qa = _e253.xy;
                int _e255 = k_10;
                if ((_e255 == 0)) {
                    bool _e260 = floor_in;
                    local_75 = _e260;
                } else {
                    local_75 = false;
                }
                bool _e262 = local_75;
                if (_e262) {
                    float _e265 = ms_eye(qa);
                    local_76 = (_e265 < 0.0);
                } else {
                    local_76 = false;
                }
                bool _e269 = local_76;
                if (_e269) {
                    float _e270 = ta_1;
                    MsHit _e273 = df_recess(P_7, _e13, v_9, _e270, MS_EYE_UP, 0);
                    float _e276 = hit_4.t;
                    if ((_e273.t < _e276)) {
                        hit_4 = _e273;
                    }
                    continue;
                }
                float _e279 = ta_1;
                hit_4.t = _e279;
                hit_4.q = qa;
                float _e284 = ta_1;
                int _e292 = k_10;
                bool _e296 = roof_in;
                int _e298 = k_10;
                float _e299 = ms_tier_h(_e298);
                bool _e300 = floor_in;
                hit_4.h = (_e300 ? _e299 : (_e296 ? ((_e292 == 3) ? 162.0 : MS_TOP) : ((_e13.y + (v_9.y * _e284)) / P_7.s.y)));
                bool _e303 = roof_in;
                if (_e303) {
                    int _e306 = k_10;
                    local_77 = (_e306 == 2);
                } else {
                    local_77 = false;
                }
                bool _e310 = local_77;
                int _e314 = k_10;
                bool _e315 = floor_in;
                if (_e315) {
                    int _e318 = k_10;
                    local_78 = (_e318 < 3);
                } else {
                    local_78 = false;
                }
                bool _e322 = local_78;
                hit_4.kind = (_e322 ? _e314 : (_e310 ? 2 : 3));
                int _e326 = hit_4.kind;
                int _e327 = k_10;
                hit_4.kind = ((_e327 == 3) ? 9 : _e326);
                continue;
            }
            int _e332 = k_10;
            if ((_e332 == 3)) {
                float hl = max(length(v_9.xz), 0.0001);
                float sc_1 = min(P_7.s.x, P_7.s.z);
                float _e344 = ta_1;
                a_10 = _e344;
                float _e347 = df_foot(P_7, la, 3);
                fa = _e347;
                float yr_1 = (152.5 * P_7.s.y);
                i_15 = 0;
                bool loop_init_10 = true;
                while(true) {
                    if (!loop_init_10) {
                        int _e432 = i_15;
                        i_15 = (_e432 + 1);
                    }
                    loop_init_10 = false;
                    int _e355 = i_15;
                    if ((_e355 < 48)) {
                    } else {
                        break;
                    }
                    {
                        float _e360 = a_10;
                        float dy = (max(abs(((_e13.y + (v_9.y * _e360)) - yr_1)), 0.3) / max(abs(v_9.y), 0.0001));
                        float _e372 = a_10;
                        float _e373 = fa;
                        float _e381 = tb;
                        float b_16 = min((_e372 + min((clamp((_e373 * sc_1), 0.4, 30.0) / hl), dy)), _e381);
                        float _e386 = df_foot(P_7, (_e13 + (v_9 * b_16)), 3);
                        if ((_e386 < 0.0)) {
                            float _e389 = a_10;
                            lo = _e389;
                            hi = b_16;
                            j_1 = 0;
                            bool loop_init_11 = true;
                            while(true) {
                                if (!loop_init_11) {
                                    int _e408 = j_1;
                                    j_1 = (_e408 + 1);
                                }
                                loop_init_11 = false;
                                int _e394 = j_1;
                                if ((_e394 < 5)) {
                                } else {
                                    break;
                                }
                                {
                                    float _e397 = lo;
                                    float _e398 = hi;
                                    float m_8 = (0.5 * (_e397 + _e398));
                                    float _e405 = df_foot(P_7, (_e13 + (v_9 * m_8)), 3);
                                    if ((_e405 < 0.0)) {
                                        hi = m_8;
                                    } else {
                                        lo = m_8;
                                    }
                                }
                            }
                            float _e412 = hi;
                            hit_4.t = _e412;
                            float _e414 = hi;
                            vec3 _e417 = df_plan(P_7, (_e13 + (v_9 * _e414)));
                            hit_4.q = _e417.xy;
                            float _e422 = hi;
                            hit_4.h = ((_e13.y + (v_9.y * _e422)) / P_7.s.y);
                            hit_4.kind = 9;
                            break;
                        }
                        float _e430 = tb;
                        if ((b_16 >= _e430)) {
                            break;
                        }
                        a_10 = b_16;
                        fa = _e386;
                    }
                }
                continue;
            }
            float _e435 = tb;
            float _e436 = ta_1;
            int n_8 = min(max(int((length((v_9 * (_e435 - _e436)).xz) / 40.0)), 1), 14);
            float _e447 = ta_1;
            a_11 = _e447;
            i_16 = 1;
            bool loop_init_12 = true;
            while(true) {
                if (!loop_init_12) {
                    int _e515 = i_16;
                    i_16 = (_e515 + 1);
                }
                loop_init_12 = false;
                int _e451 = i_16;
                if ((_e451 <= n_8)) {
                } else {
                    break;
                }
                {
                    float _e453 = ta_1;
                    float _e454 = tb;
                    float _e455 = ta_1;
                    int _e457 = i_16;
                    float b_17 = (_e453 + (((_e454 - _e455) * float(_e457)) / float(n_8)));
                    int _e465 = k_10;
                    float _e466 = df_foot(P_7, (_e13 + (v_9 * b_17)), _e465);
                    if ((_e466 < 0.0)) {
                        float _e469 = a_11;
                        lo_1 = _e469;
                        hi_1 = b_17;
                        j_2 = 0;
                        bool loop_init_13 = true;
                        while(true) {
                            if (!loop_init_13) {
                                int _e488 = j_2;
                                j_2 = (_e488 + 1);
                            }
                            loop_init_13 = false;
                            int _e474 = j_2;
                            if ((_e474 < 5)) {
                            } else {
                                break;
                            }
                            {
                                float _e477 = lo_1;
                                float _e478 = hi_1;
                                float m_9 = (0.5 * (_e477 + _e478));
                                int _e484 = k_10;
                                float _e485 = df_foot(P_7, (_e13 + (v_9 * m_9)), _e484);
                                if ((_e485 < 0.0)) {
                                    hi_1 = m_9;
                                } else {
                                    lo_1 = m_9;
                                }
                            }
                        }
                        float _e492 = hi_1;
                        hit_4.t = _e492;
                        float _e494 = hi_1;
                        vec3 _e497 = df_plan(P_7, (_e13 + (v_9 * _e494)));
                        hit_4.q = _e497.xy;
                        float _e502 = hi_1;
                        hit_4.h = ((_e13.y + (v_9.y * _e502)) / P_7.s.y);
                        int _e509 = k_10;
                        hit_4.kind = ((_e509 == 3) ? 9 : 3);
                        break;
                    }
                    a_11 = b_17;
                }
            }
        }
    }
    MsHit _e521 = hit_4;
    return _e521;
}

vec3 df_vel(DfGeo g_5, float t_9) {
    bool local_79 = false;
    if (!((t_9 < DF_FALL0_))) {
        local_79 = (t_9 >= DF_FALL1_);
    } else {
        local_79 = true;
    }
    bool _e10 = local_79;
    if (_e10) {
        return vec3(0.0);
    }
    float u_25 = max(((t_9 - DF_FALL0_) / 13.0), 1e-6);
    float kk = ((1.25 * pow(u_25, 0.25)) / 13.0);
    vec2 _e38 = df_drop((t_9 - DF_FALL0_));
    return vec3(((g_5.c0_.x - g_5.s1_.x) * kk), (-(((g_5.y0_ - g_5.by) - 6.0)) * _e38.y), ((g_5.c0_.y - g_5.s1_.y) * kk));
}

float df_berm_h(float x_8, float e) {
    if ((e < 0.0)) {
        return 0.0;
    }
    return (((14.0 * exp(-(pow(((e - 14.0) / 13.0), 2.0)))) + (5.0 * exp(-(pow(((e - 52.0) / 6.0), 2.0))))) * (1.0 - ((0.35 * (x_8 + 560.0)) / 1120.0)));
}

float df_heap(float xa, float zb, int band, vec4 sk) {
    float hb = 0.0;
    float x_11 = ((band == 2) ? 560.0 : xa);
    float now_1 = (sk.x + (sk.y * x_11));
    float fr_1 = ((now_1 <= 0.0) ? 0.0 : clamp((now_1 / max((sk.z + (sk.w * x_11)), 1.0)), 0.0, 1.0));
    float rise = smoothstep(0.0, 1.0, fr_1);
    float surge = (0.3 * exp(-(pow(((fr_1 - 0.5) / 0.2), 2.0))));
    if ((band < 2)) {
        float side = ((band == 1) ? -1.0 : 1.0);
        float _e47 = ms_half_w(xa);
        float e_8 = (((side * zb) - _e47) - (18.0 * (1.0 - rise)));
        float _e54 = df_berm_h(xa, e_8);
        hb = (_e54 * step(abs(xa), 560.0));
    } else {
        hb = ((22.0 * exp(-(pow((((xa - 576.0) - (14.0 * (1.0 - rise))) / 14.0), 2.0)))) * (1.0 - smoothstep(180.0, 270.0, abs(zb))));
    }
    float _e84 = fvnoise((vec2(xa, zb) * 0.06));
    float _e92 = fvnoise((vec2(xa, zb) * 0.23));
    float lump = ((0.8 + (0.35 * _e84)) + (0.25 * (_e92 - 0.5)));
    float _e98 = hb;
    return (((_e98 * (rise + surge)) * lump) - (0.6 * (1.0 - rise)));
}

bool df_blocks(DfPose P_8, vec3 p_21) {
    int i_17 = 0;
    bool local_80 = false;
    vec3 _e4 = df_local(P_8, vec3(0.0));
    vec3 _e5 = df_local(P_8, p_21);
    vec3 e_9 = (_e5 - _e4);
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e50 = i_17;
            i_17 = (_e50 + 1);
        }
        loop_init_14 = false;
        int _e9 = i_17;
        if ((_e9 < 2)) {
        } else {
            break;
        }
        {
            int _e13 = i_17;
            float y_2 = (((_e13 == 1) ? MS_TOP : 0.0) * P_8.s.y);
            float f_21 = ((y_2 - _e4.y) / ((abs(e_9.y) < 1e-6) ? 1e-6 : e_9.y));
            if ((f_21 > 0.0)) {
                local_80 = (f_21 < 1.0);
            } else {
                local_80 = false;
            }
            bool _e38 = local_80;
            if (_e38) {
                vec3 _e41 = df_plan(P_8, (_e4 + (e_9 * f_21)));
                float _e44 = ms_outline(_e41.xy, 0.0);
                if (((_e44 + _e41.z) < 0.0)) {
                    return true;
                }
            }
        }
    }
    return false;
}

vec3 df_hit_l(int j_3, float mz) {
    vec3 l_5 = vec3(-440.0, 150.0, 40.0);
    switch(j_3) {
        case 1: {
            l_5 = vec3(-300.0, 150.0, -110.0);
            break;
        }
        case 2: {
            l_5 = vec3(-520.0, 150.0, -150.0);
            break;
        }
        case 3: {
            l_5 = vec3(-200.0, 150.0, 120.0);
            break;
        }
        case 4: {
            l_5 = vec3(-545.0, 150.0, 60.0);
            break;
        }
        case 5: {
            l_5 = vec3(-360.0, 150.0, 190.0);
            break;
        }
        default: {
            break;
        }
    }
    float _e28 = l_5.x;
    float _e30 = l_5.y;
    float _e32 = l_5.z;
    return vec3(_e28, _e30, (_e32 * mz));
}

vec3 df_met_dir(DfGeo g_6) {
    vec2 h_8 = normalize((g_6.side - (g_6.ax * 0.2)));
    return vec3((h_8.x * 0.9553365), -0.29552022, (h_8.y * 0.9553365));
}

vec2 df_slot(float a_12) {
    float wide = smoothstep(0.0, 1.0, ((62.0 - a_12) / 32.0));
    float wander = ((0.94 + (0.04 * sin(((a_12 * 0.11) + 1.3)))) + (0.02 * sin((a_12 * 0.29))));
    float end = (pow(clamp(((DF_REAL_A - a_12) / 55.0), 0.0, 1.0), 0.8) * smoothstep(0.0, 1.0, ((a_12 + 80.0) / 55.0)));
    float hw_2 = min((((70.0 + (60.0 * wide)) * wander) * (0.5 + (0.5 * end))), ((a_12 < 50.0) ? 170.0 : DF_KEEL_W));
    return vec2(hw_2, floor(((DF_SLOT * end) + 0.5)));
}

float df_step_depth(float hw, float d_7, float b_7) {
    float m_10 = ((hw - abs(b_7)) / DF_SLOPE);
    return ((d_7 <= m_10) ? d_7 : ((m_10 < 2.0) ? -1.0 : ((3.0 * floor(((m_10 - 2.0) / 3.0))) + 2.0)));
}

float df_ground(DfGeo g_7, vec2 xz) {
    float top_1 = 0.0;
    bool local_81 = false;
    bool local_82 = false;
    vec2 p_25 = (floor(xz) + vec2(0.5));
    top_1 = g_7.by;
    vec2 r_17 = (p_25 - g_7.ps);
    float a_25 = dot(r_17, g_7.hf);
    if ((a_25 >= -80.0)) {
        local_81 = (a_25 < DF_REAL_A);
    } else {
        local_81 = false;
    }
    bool _e19 = local_81;
    if (_e19) {
        vec2 _e20 = df_slot(a_25);
        float _e32 = df_step_depth(_e20.x, _e20.y, ((r_17.y * g_7.hf.x) - (r_17.x * g_7.hf.y)));
        float _e33 = top_1;
        float _e34 = top_1;
        top_1 = ((_e32 >= 0.0) ? min(_e34, ((g_7.by - _e32) - 1.0)) : _e33);
    }
    float sk_2 = length((g_7.ps - g_7.c0_));
    if ((sk_2 > 2.0)) {
        vec2 dir_2 = ((g_7.ps - g_7.c0_) / vec2(sk_2));
        vec2 r2_1 = (p_25 - g_7.c0_);
        float a2_ = dot(r2_1, dir_2);
        if ((a2_ >= 0.0)) {
            local_82 = (a2_ < sk_2);
        } else {
            local_82 = false;
        }
        bool _e63 = local_82;
        if (_e63) {
            float u_26 = (a2_ / sk_2);
            float _e92 = df_step_depth(DF_SKID_W, floor((((12.5 + (8.0 * u_26)) + (2.5 * sin(((u_26 * 19.0) + 1.0)))) + (1.5 * sin((u_26 * 41.0))))), ((r2_1.y * dir_2.x) - (r2_1.x * dir_2.y)));
            float _e93 = top_1;
            float _e94 = top_1;
            top_1 = ((_e92 >= 0.0) ? min(_e94, ((g_7.by - _e92) - 1.0)) : _e93);
        }
    }
    float _e103 = top_1;
    return _e103;
}

float df_gouge_heat(DfGeo g_8, vec3 p_22, float time_4) {
    float heat = 0.0;
    bool local_83 = false;
    bool local_84 = false;
    bool local_85 = false;
    bool local_86 = false;
    vec2 r_18 = (p_22.xz - g_8.ps);
    float a_26 = dot(r_18, g_8.hf);
    float b_18 = abs(((r_18.y * g_8.hf.x) - (r_18.x * g_8.hf.y)));
    vec2 _e20 = df_slot(a_26);
    float kw = _e20.x;
    if ((a_26 > -80.0)) {
        local_83 = (a_26 < DF_REAL_A);
    } else {
        local_83 = false;
    }
    bool _e29 = local_83;
    if (_e29) {
        local_84 = (b_18 < (kw + 4.0));
    } else {
        local_84 = false;
    }
    bool _e36 = local_84;
    if (_e36) {
        float age_1 = ((time_4 - DF_FALL1_) - DF_SLIDE);
        heat = ((age_1 > 0.0) ? (exp((-(age_1) / 12.0)) * (1.0 - smoothstep((kw - 8.0), (kw + 4.0), b_18))) : 0.0);
    }
    float sk_3 = length((g_8.ps - g_8.c0_));
    if ((sk_3 > 2.0)) {
        vec2 dir_3 = ((g_8.ps - g_8.c0_) / vec2(sk_3));
        vec2 r2_2 = (p_22.xz - g_8.c0_);
        float a2_1 = dot(r2_2, dir_3);
        float b2_ = abs(((r2_2.y * dir_3.x) - (r2_2.x * dir_3.y)));
        if ((a2_1 > 0.0)) {
            local_85 = (a2_1 < sk_3);
        } else {
            local_85 = false;
        }
        bool _e86 = local_85;
        if (_e86) {
            local_86 = (b2_ < 64.0);
        } else {
            local_86 = false;
        }
        bool _e92 = local_86;
        if (_e92) {
            float age_2 = (time_4 - (DF_FALL1_ + (DF_SLIDE * (1.0 - sqrt((1.0 - (a2_1 / sk_3)))))));
            float _e104 = heat;
            heat = max(_e104, ((age_2 > 0.0) ? (exp((-(age_2) / 9.0)) * (1.0 - smoothstep(52.0, 64.0, b2_))) : 0.0));
        }
    }
    float _e120 = heat;
    return (_e120 * clamp((((g_8.by + 1.0) - p_22.y) / 3.0), 0.0, 1.0));
}

vec4 df_torn(DfGeo g_9, int i_18, uint ks[5]) {
    uint k_15 = uint(i_18);
    uint _e6 = pcg((k_15 ^ ks[0]));
    float a_27 = (float(_e6) * 1.4629181e-9);
    uint _e12 = pcg((k_15 ^ ks[1]));
    float r_19 = (46.0 + ((36.0 * float(_e12)) * 2.3283064e-10));
    uint _e29 = pcg((k_15 ^ ks[2]));
    float t_14 = ((0.5 + ((7.0 * float(i_18)) / 96.0)) + ((0.3 * float(_e29)) * 2.3283064e-10));
    vec2 xz_2 = floor((g_9.ps + (vec2(cos(a_27), sin(a_27)) * r_19)));
    uint _e45 = pcg((k_15 ^ ks[3]));
    uint _e53 = pcg((k_15 ^ ks[4]));
    return vec4(xz_2, t_14, (((_e45 <= 1717986918u) ? 1.0 : 0.0) + ((_e53 > 3006477107u) ? 2.0 : 0.0)));
}

float df_lump(vec3 p_23, float rr, float seed_17) {
    float d_8 = 0.0;
    vec3 q_20 = (p_23 * vec3(0.71428573, 1.0, 1.1764706));
    float r_20 = length(q_20);
    vec3 n_9 = (q_20 / vec3(max(r_20, 0.0001)));
    float _e23 = gfbm3_(((n_9 * 1.4) + vec3((seed_17 * 0.37), (seed_17 * 0.11), 3.0)), 3);
    float _e35 = gfbm3_(((n_9 * 4.5) + vec3(seed_17)), 2);
    float sh_1 = ((0.8 + (0.75 * (_e23 - 0.5))) + (0.12 * (_e35 - 0.5)));
    d_8 = ((r_20 - (rr * sh_1)) * 0.7);
    vec3 c1_ = normalize(vec3(sin((seed_17 * 3.7)), cos((seed_17 * 1.3)), sin(((seed_17 * 2.9) + 1.0))));
    vec3 c2_ = normalize(vec3(cos((seed_17 * 2.2)), -0.5, sin((seed_17 * 4.1))));
    float _e68 = d_8;
    d_8 = max(_e68, (dot(p_23, c1_) - (rr * 0.78)));
    float _e74 = d_8;
    return max(_e74, (dot(p_23, c2_) - (rr * 0.9)));
}

void df_rock(inout vec3 col, inout vec3 add_2, vec3 rd_8, vec3 head, vec3 u_8, float rr_1, float len_1, float age0_, float heat_1, float seen, float scene_len_3, bool sky_3, float ship_t_1, float dim_2, float seed_18, float k_11) {
    float t_rock = 1000000000.0;
    vec3 rock_c = vec3(0.0);
    float dh = 1000000000.0;
    vec3 halo_c = vec3(0.0);
    bool local_87 = false;
    float t_10 = 0.0;
    bool met = false;
    float dmin = 1000000000.0;
    vec3 pmin = vec3(0.0);
    int i_19 = 0;
    bool local_88 = false;
    bool local_89 = false;
    bool local_90 = false;
    bool local_91 = false;
    bool local_92 = false;
    float w0_ = abs(rr_1);
    float th_2 = dot(head, rd_8);
    if ((rr_1 > 0.0)) {
        local_87 = (th_2 > 0.0);
    } else {
        local_87 = false;
    }
    bool _e35 = local_87;
    if (_e35) {
        dh = length((head - (rd_8 * th_2)));
        float rb = (rr_1 * 1.6);
        float _e42 = dh;
        float _e43 = dh;
        float hq_2 = ((rb * rb) - (_e42 * _e43));
        if ((hq_2 > 0.0)) {
            vec3 ax_3 = normalize(vec3(sin((seed_18 * 1.7)), 0.6, cos((seed_18 * 2.3))));
            float _e59 = now();
            float ang_6 = ((seed_18 * 2.1) + (_e59 * 0.18));
            vec3 _e65 = rot_axis(-(head), ax_3, -(ang_6));
            vec3 _e67 = rot_axis(rd_8, ax_3, -(ang_6));
            t_10 = max((th_2 - sqrt(hq_2)), 0.0);
            float t_end = min((th_2 + sqrt(hq_2)), min(scene_len_3, ship_t_1));
            bool loop_init_15 = true;
            while(true) {
                if (!loop_init_15) {
                    int _e111 = i_19;
                    i_19 = (_e111 + 1);
                }
                loop_init_15 = false;
                int _e86 = i_19;
                if ((_e86 < 28)) {
                } else {
                    break;
                }
                {
                    float _e89 = t_10;
                    if ((_e89 > t_end)) {
                        break;
                    }
                    float _e91 = t_10;
                    float _e94 = df_lump((_e65 + (_e67 * _e91)), rr_1, seed_18);
                    float _e95 = dmin;
                    if ((_e94 < _e95)) {
                        dmin = _e94;
                        float _e97 = t_10;
                        pmin = (_e65 + (_e67 * _e97));
                    }
                    if ((_e94 < (0.015 * rr_1))) {
                        met = true;
                        break;
                    }
                    float _e104 = t_10;
                    t_10 = (_e104 + max((_e94 * 0.8), (0.01 * rr_1)));
                }
            }
            bool _e114 = met;
            if (!(_e114)) {
                vec3 _e117 = rot_axis(u_8, ax_3, -(ang_6));
                vec3 _e118 = pmin;
                float back_1 = dot(normalize(_e118), _e117);
                vec3 _e121 = pmin;
                float _e126 = now();
                float _e131 = gnoise3_((((_e121 / vec3(rr_1)) * 3.0) + ((_e117 * _e126) * 4.0)));
                float fl_1 = (0.6 + (0.4 * _e131));
                float _e136 = dmin;
                float halo = ((exp((-(max(_e136, 0.0)) / (rr_1 * (0.1 + (0.25 * clamp(back_1, 0.0, 1.0)))))) * fl_1) * (0.5 + (0.5 * clamp((back_1 + 0.5), 0.0, 1.0))));
                vec3 _e161 = lava_ramp((0.45 + (0.4 * halo)));
                halo_c = (((_e161 * halo) * 2.2) * heat_1);
            }
            bool _e166 = met;
            if (_e166) {
                float _e169 = t_10;
                local_88 = (_e169 < t_end);
            } else {
                local_88 = false;
            }
            bool _e172 = local_88;
            if (_e172) {
                float _e173 = t_10;
                vec3 lp_1 = (_e65 + (_e67 * _e173));
                float e_10 = (0.03 * rr_1);
                float _e186 = df_lump((lp_1 + vec3(e_10, -(e_10), -(e_10))), rr_1, seed_18);
                float _e196 = df_lump((lp_1 + vec3(-(e_10), -(e_10), e_10)), rr_1, seed_18);
                float _e207 = df_lump((lp_1 + vec3(-(e_10), e_10, -(e_10))), rr_1, seed_18);
                float _e216 = df_lump((lp_1 + vec3(e_10, e_10, e_10)), rr_1, seed_18);
                vec3 nl_4 = normalize(((((vec3(1.0, -1.0, -1.0) * _e186) + (vec3(-1.0, -1.0, 1.0) * _e196)) + (vec3(-1.0, 1.0, -1.0) * _e207)) + (vec3(1.0, 1.0, 1.0) * _e216)));
                vec3 _e220 = rot_axis(nl_4, ax_3, ang_6);
                vec3 lpn = (lp_1 / vec3(rr_1));
                float front_1 = clamp(dot(_e220, -(u_8)), 0.0, 1.0);
                float _e235 = gfbm3_(((lpn * 3.0) + vec3((seed_18 * 0.7), 1.0, 2.0)), 3);
                float _e241 = gfbm3_(((lpn * 4.0) + vec3(seed_18)), 3);
                float cracks = smoothstep(0.55, 0.75, _e241);
                float _e252 = gfbm3_((lpn * 8.0), 2);
                vec3 rock = (((vec3(0.06, 0.05, 0.045) * (0.5 + _e252)) * dim_2) * (0.5 + (0.5 * clamp(dot(_e220, vec3(0.3, 0.9, 0.2)), 0.0, 1.0))));
                float melt = (pow(front_1, 2.0) * smoothstep(0.5, 0.68, (_e235 + (0.12 * front_1))));
                float edge_2 = (pow((1.0 - clamp(dot(_e220, -(rd_8)), 0.0, 1.0)), 2.5) * (0.3 + (0.7 * front_1)));
                float hot_2 = (((melt * 2.4) + (cracks * (0.15 + (0.7 * front_1)))) + (edge_2 * 1.6));
                vec3 _e325 = lava_ramp((((0.25 + (0.5 * melt)) + (0.15 * cracks)) + (0.2 * edge_2)));
                rock_c = (((rock * (1.0 - (0.6 * melt))) * (vec3(1.0) + ((vec3(2.0, 0.9, 0.4) * front_1) * heat_1))) + ((_e325 * hot_2) * heat_1));
                float _e329 = t_10;
                t_rock = _e329;
            }
        }
    }
    vec3 _e332 = ray_seg(rd_8, head, (head + (u_8 * len_1)));
    float l_9 = (_e332.z * len_1);
    float age_3 = ((l_9 / DF_MV) + age0_);
    float burn = (1.0 - smoothstep((len_1 * 0.6), len_1, l_9));
    if (!((_e332.y > ship_t_1))) {
        float _e360 = t_rock;
        local_89 = (_e332.y > _e360);
    } else {
        local_89 = true;
    }
    bool _e363 = local_89;
    float vis_5 = ((((!(sky_3) ? (1.0 - smoothstep((scene_len_3 - 2.0), (scene_len_3 + 2.0), _e332.y)) : 1.0) * (_e363 ? 0.0 : 1.0)) * burn) * seen);
    float sw_2 = ((w0_ * 1.3) + (age_3 * (3.0 + (w0_ * 0.25))));
    float swp = max(sw_2, (_e332.y * 0.004));
    if ((vis_5 > 0.0)) {
        local_90 = (_e332.x < (swp * 3.0));
    } else {
        local_90 = false;
    }
    bool _e391 = local_90;
    if (_e391) {
        float _e403 = gfbm2_(vec2(((l_9 * 0.02) - (age_3 * 0.3)), (((_e332.x / swp) * 2.0) + seed_18)));
        float sa_1 = (((((exp(-(pow((_e332.x / swp), 2.0))) * (sw_2 / swp)) * smoothstep(0.05, 0.6, age_3)) * exp((-(age_3) / 14.0))) * (0.35 + (0.65 * _e403))) * clamp((heat_1 * 2.0), 0.0, 1.0));
        vec3 _e430 = col;
        col = mix(_e430, ((vec3(0.3, 0.26, 0.23) * dim_2) * (0.5 + (0.8 * _e403))), (clamp((sa_1 * 0.9), 0.0, 1.0) * vis_5));
        float fw0_ = (w0_ * (1.0 + (age_3 * 2.5)));
        float fw = max(fw0_, (_e332.y * 0.003));
        float core_3 = ((exp(-(pow((_e332.x / (fw * 0.7)), 2.0))) * sqrt((fw0_ / fw))) * exp((-(age_3) * 1.6)));
        float _e471 = now();
        float _e477 = fvnoise(vec2((_e471 * 11.0), (seed_18 * 7.0)));
        float flick_2 = (0.75 + (0.5 * _e477));
        vec3 _e482 = add_2;
        add_2 = (_e482 + (((((mix(vec3(4.0, 3.4, 2.2), vec3(3.0, 0.9, 0.15), smoothstep(0.0, 0.8, age_3)) * core_3) * vis_5) * heat_1) * flick_2) * k_11));
        float _e511 = fh21_(vec2(floor((l_9 * 0.08)), (floor((age_3 * 9.0)) + (seed_18 * 17.0))));
        float off_3 = ((fract((_e511 * 53.0)) - 0.5) * ((w0_ * 2.0) + (age_3 * 14.0)));
        float spark = (((step(0.86, _e511) * exp(-(pow(((_e332.x - abs(off_3)) / max((w0_ * 0.12), (_e332.y * 0.0015))), 2.0)))) * exp((-(age_3) * 1.8))) * smoothstep(0.05, 0.3, age_3));
        vec3 _e549 = add_2;
        add_2 = (_e549 + ((((vec3(3.0, 1.4, 0.35) * spark) * vis_5) * heat_1) * k_11));
    }
    if ((rr_1 > 0.0)) {
        local_91 = (th_2 > 0.0);
    } else {
        local_91 = false;
    }
    bool _e566 = local_91;
    if (_e566) {
        float _e567 = dh;
        float glare_1 = (1.0 / (1.0 + pow((_e567 / ((rr_1 * 2.5) + (th_2 * 0.004))), 2.0)));
        vec3 _e580 = add_2;
        if (!(sky_3)) {
            local_92 = (scene_len_3 < th_2);
        } else {
            local_92 = false;
        }
        bool _e597 = local_92;
        float _e605 = t_rock;
        add_2 = (_e580 + (((((((vec3(2.2, 1.4, 0.7) * glare_1) * (0.4 + heat_1)) * 0.3) * seen) * ((ship_t_1 < th_2) ? 0.0 : (_e597 ? 0.05 : 1.0))) * ((_e605 < 100000000.0) ? 0.25 : 1.0)) * k_11));
    }
    vec3 _e614 = add_2;
    vec3 _e615 = halo_c;
    add_2 = (_e614 + ((_e615 * seen) * k_11));
    float _e619 = t_rock;
    if ((_e619 < 100000000.0)) {
        vec3 _e622 = col;
        vec3 _e623 = rock_c;
        col = mix(_e622, _e623, seen);
        vec3 _e625 = add_2;
        add_2 = (_e625 * (1.0 - seen));
        return;
    } else {
        return;
    }
}

vec4 df_box(vec3 c_12, vec3 rd_9, vec3 hs_1, vec3 ax_2, float ang_4) {
    bool local_93 = false;
    vec3 nl_2 = vec3(0.0);
    bool local_94 = false;
    vec3 _e7 = rot_axis(-(c_12), ax_2, -(ang_4));
    vec3 ro_2 = (_e7 / hs_1);
    vec3 _e10 = rot_axis(rd_9, ax_2, -(ang_4));
    vec3 rv = (_e10 / hs_1);
    vec3 inv_1 = (vec3(1.0) / mix(rv, vec3(1e-6), lessThan(abs(rv), vec3(1e-6))));
    vec3 ta_4 = ((vec3(-1.0) - ro_2) * inv_1);
    vec3 tb_3 = ((vec3(1.0) - ro_2) * inv_1);
    vec3 tlo_1 = min(ta_4, tb_3);
    float tn_1 = max(max(tlo_1.x, tlo_1.y), tlo_1.z);
    float tf_1 = min(min(max(ta_4.x, tb_3.x), max(ta_4.y, tb_3.y)), max(ta_4.z, tb_3.z));
    if (!((tf_1 < tn_1))) {
        local_93 = (tn_1 < 0.0);
    } else {
        local_93 = true;
    }
    bool _e54 = local_93;
    if (_e54) {
        return vec4(-1.0);
    }
    vec3 lp_2 = abs((ro_2 + (rv * tn_1)));
    nl_2 = vec3(0.0, sign((ro_2 + (rv * tn_1)).y), 0.0);
    if ((lp_2.x >= lp_2.y)) {
        local_94 = (lp_2.x >= lp_2.z);
    } else {
        local_94 = false;
    }
    bool _e77 = local_94;
    if (_e77) {
        nl_2 = vec3(sign((ro_2 + (rv * tn_1)).x), 0.0, 0.0);
    } else {
        if ((lp_2.z >= lp_2.y)) {
            nl_2 = vec3(0.0, 0.0, sign((ro_2 + (rv * tn_1)).z));
        }
    }
    vec3 _e95 = nl_2;
    vec3 _e96 = rot_axis(_e95, ax_2, ang_4);
    return vec4(tn_1, normalize(_e96));
}

vec2 df_dust(vec3 cam_8, vec3 rd_10, float scene_len_4, vec2 c_13, float R_1, float yg, float hs_2, float dens, float time_5, float seed_19) {
    float tau_1 = 0.0;
    float lit_1 = 0.0;
    int i_20 = 0;
    vec2 oc = (cam_8.xz - c_13);
    float b_19 = dot(oc, rd_10.xz);
    float a_28 = max(dot(rd_10.xz, rd_10.xz), 1e-6);
    float cq = (dot(oc, oc) - (R_1 * R_1));
    float disc = ((b_19 * b_19) - (a_28 * cq));
    if ((disc <= 0.0)) {
        return vec2(1.0, 0.0);
    }
    float sq = sqrt(disc);
    float t0_1 = max(((-(b_19) - sq) / a_28), 0.0);
    float t1_1 = min(((-(b_19) + sq) / a_28), min(scene_len_4, 6000.0));
    if ((t1_1 <= t0_1)) {
        return vec2(1.0, 0.0);
    }
    bool loop_init_16 = true;
    while(true) {
        if (!loop_init_16) {
            int _e177 = i_20;
            i_20 = (_e177 + 1);
        }
        loop_init_16 = false;
        int _e52 = i_20;
        if ((_e52 < 3)) {
        } else {
            break;
        }
        {
            int _e55 = i_20;
            float ta_5 = mix(t0_1, t1_1, (float(_e55) / 3.0));
            int _e60 = i_20;
            float tb_4 = mix(t0_1, t1_1, (float((_e60 + 1)) / 3.0));
            vec3 pm = (cam_8 + (rd_10 * (0.5 * (ta_5 + tb_4))));
            float r_21 = length((pm.xz - c_13));
            float _e82 = gfbm2_(((pm.xz * 0.012) + vec2(seed_19, (time_5 * 0.05))));
            float front_2 = exp(-(pow(((r_21 - (R_1 * 0.85)) / (R_1 * 0.09)), 2.0)));
            float h_9 = ((hs_2 * (0.4 + (1.2 * _e82))) * (1.0 + (3.0 * front_2)));
            float ea = exp((-(max(((cam_8.y + (rd_10.y * ta_5)) - yg), -(h_9))) / h_9));
            float eb = exp((-(max(((cam_8.y + (rd_10.y * tb_4)) - yg), -(h_9))) / h_9));
            float hint = ((abs(rd_10.y) > 0.001) ? ((h_9 * (ea - eb)) / rd_10.y) : (((tb_4 - ta_5) * 0.5) * (ea + eb)));
            float d_18 = (((max(hint, 0.0) * (1.0 - smoothstep((R_1 * 0.85), R_1, r_21))) * ((0.12 + (0.35 * _e82)) + (1.4 * front_2))) * (1.0 - (0.5 * smoothstep(300.0, 700.0, r_21))));
            float _e161 = tau_1;
            tau_1 = (_e161 + d_18);
            float _e163 = lit_1;
            lit_1 = (_e163 + (d_18 * clamp(((((pm.y - yg) / (h_9 * 2.0)) + 0.3) + (0.5 * _e82)), 0.0, 1.0)));
        }
    }
    float _e180 = tau_1;
    float _e184 = lit_1;
    float _e185 = tau_1;
    return vec2(exp((-(_e180) * dens)), (_e184 / max(_e185, 0.0001)));
}

DfPose df_grip(DfPose P0_, float sw, vec3 H_3) {
    DfPose P_9 = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    P_9 = P0_;
    float be = ((0.11 * sw) * sw);
    vec3 a_29 = ((P0_.a * cos(be)) - (P0_.u * sin(be)));
    vec3 u_27 = ((P0_.u * cos(be)) + (P0_.a * sin(be)));
    vec3 far_3 = (P0_.o + (P0_.a * 560.0));
    P_9.a = a_29;
    P_9.u = u_27;
    P_9.o = (far_3 - (a_29 * (560.0 + ((70.0 * sw) * sw))));
    DfPose _e37 = P_9;
    vec3 _e38 = df_local(_e37, H_3);
    P_9.hl = _e38;
    DfPose _e39 = P_9;
    return _e39;
}

vec3 df_fall_pt(vec3 p0_1, vec3 H_4, vec3 nd, float u_9, float spin) {
    vec3 rel = (p0_1 - H_4);
    float r0_3 = length(rel);
    float z0_ = dot(rel, nd);
    vec3 e1_1 = normalize(((rel - (nd * z0_)) + vec3(0.0001)));
    vec3 e2_1 = cross(nd, e1_1);
    float _e21 = bh_fall((r0_3 * DF_FALL_K), (DF_FALL_U0_ + (0.7 * u_9)));
    float z_1 = (z0_ * pow((_e21 / r0_3), 1.5));
    float th_3 = (spin * (sqrt((r0_3 / max(_e21, 6.0))) - 1.0));
    return ((H_4 + (((e1_1 * cos(th_3)) + (e2_1 * sin(th_3))) * sqrt(max(((_e21 * _e21) - (z_1 * z_1)), 0.0)))) + (nd * z_1));
}

float df_sec_spin(int k_12) {
    float _e11 = fh21_(vec2(float(k_12), 9.0));
    return ((((k_12 % 3) == 1) ? 0.3 : 0.06) * (0.7 + (0.6 * _e11)));
}

DfPose df_section(DfPose R_2, int k_13, float age, float dur, vec3 H_5, vec3 nd_1, float rs_3) {
    DfPose P_10 = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    P_10 = R_2;
    float fk = float(k_13);
    float x0_1 = (-370.0 + (116.25 * fk));
    float x1_1 = (x0_1 + 116.25);
    vec3 _e18 = df_world(R_2, vec3(x0_1, 75.0, 0.0));
    vec3 _e22 = df_world(R_2, vec3(x1_1, 75.0, 0.0));
    float ra = length((_e18 - H_5));
    float rb_1 = length((_e22 - H_5));
    float lag_4 = min(pow((rb_1 / ra), 0.6), 1.25);
    float s_14 = ((max(age, 0.0) * lag_4) / (1.25 * dur));
    float _e38 = df_sec_spin(k_13);
    vec3 _e39 = df_fall_pt(_e18, H_5, nd_1, s_14, _e38);
    vec3 _e41 = df_fall_pt(_e22, H_5, nd_1, (s_14 / lag_4), _e38);
    vec3 ab_4 = (_e41 - _e39);
    float len_3 = max(length(ab_4), 1.0);
    vec3 a_30 = (ab_4 / vec3(len_3));
    float hand = sign(dot(cross(R_2.a, R_2.u), R_2.d));
    float _e67 = fh21_(vec2(fk, 3.0));
    vec3 _e74 = rot_axis(normalize(((R_2.u - (a_30 * dot(R_2.u, a_30))) + vec3(0.0, 0.0001, 0.0))), a_30, (((0.4 + (0.8 * _e67)) * s_14) * s_14));
    P_10.a = a_30;
    P_10.u = _e74;
    P_10.d = (cross(a_30, _e74) * hand);
    float kx_1 = (len_3 / (x1_1 - x0_1));
    float wa = pow(clamp((length((_e39 - H_5)) / ra), 0.0, 1.0), 0.6);
    float wb = pow(clamp((length((_e41 - H_5)) / rb_1), 0.0, 1.0), 0.6);
    float thin = inversesqrt(max(kx_1, 1.0));
    P_10.s = vec3(kx_1, (max(wb, 0.02) * thin), (max(wb, 0.02) * thin));
    P_10.tz = clamp((wa / max(wb, 0.02)), 0.12, 0.999);
    P_10.px = x0_1;
    float _e118 = P_10.s.y;
    P_10.o = ((_e39 - (a_30 * x0_1)) - (_e74 * (75.0 * _e118)));
    P_10.x0_ = x0_1;
    P_10.x1_ = x1_1;
    DfPose _e126 = P_10;
    vec3 _e127 = df_local(_e126, H_5);
    P_10.hl = _e127;
    P_10.eat = rs_3;
    P_10.pull = (s_14 / lag_4);
    DfPose _e131 = P_10;
    return _e131;
}

vec3 df_metal(vec3 n_2, vec3 v_7, vec3 sl, vec3 haze_2, float day_2, float tone_1, float rough_1) {
    vec3 r_22 = reflect(v_7, n_2);
    float cosv_1 = max(dot(-(v_7), n_2), 0.0);
    float fres_1 = (0.3 + (0.7 * pow((1.0 - cosv_1), 5.0)));
    float _e20 = luminance(haze_2);
    vec3 grey_1 = mix(haze_2, vec3(_e20), 0.65);
    vec3 _e24 = ms_env(r_22, haze_2, sl, day_2);
    vec3 env_1 = mix(_e24, ((grey_1 * 0.55) + (vec3(0.05, 0.05, 0.045) * day_2)), (rough_1 * 0.85));
    vec3 sun_c_1 = ((vec3(2.5, 2.3, 2.0) * day_2) * step(0.0, sl.y));
    float ndl = max(dot(n_2, sl), 0.0);
    vec3 glint_1 = ((((sun_c_1 * pow(max(dot(r_22, sl), 0.0), mix(300.0, 20.0, rough_1))) * (1.0 - rough_1)) * ndl) * 3.0);
    vec3 metal_1 = (vec3(0.42, 0.43, 0.44) * tone_1);
    return ((metal_1 * ((env_1 * fres_1) + glint_1)) + (metal_1 * (((sun_c_1 * 0.07) * ndl) + (grey_1 * 0.06))));
}

DfRig df_rig(DfPose P_11, vec3 rd_11, float tmax, float time_6, float boost_1, vec3 haze_3, float day_3, vec3 sun_2) {
    DfRig out_ = DfRig(vec3(0.0), 0.0, 0.0, vec3(0.0));
    float best = 0.0;
    int ii = 0;
    vec3 A = vec3(0.0);
    vec3 B = vec3(0.0);
    float r_7 = 0.0;
    float light = 0.0;
    bool local_95 = false;
    bool local_96 = false;
    bool local_97 = false;
    bool local_98 = false;
    bool local_99 = false;
    vec3 q_11 = vec3(0.0);
    float rr_2 = 0.0;
    bool local_100 = false;
    bool local_101 = false;
    float tone_2 = 0.0;
    out_.c = vec3(0.0);
    out_.w = 0.0;
    out_.t = 1000000000.0;
    out_.glow = vec3(0.0);
    vec3 _e21 = df_local(P_11, vec3(0.0));
    vec3 v_10 = vec3(dot(rd_11, P_11.a), dot(rd_11, P_11.u), dot(rd_11, P_11.d));
    vec3 sl_3 = vec3(dot(sun_2, P_11.a), dot(sun_2, P_11.u), dot(sun_2, P_11.d));
    vec3 iv_1 = (vec3(1.0) / mix(v_10, vec3(1e-6), lessThan(abs(v_10), vec3(1e-6))));
    vec3 bx0_1 = ((vec3(-580.0, 150.0, -330.0) - _e21) * iv_1);
    vec3 bx1_1 = ((vec3(580.0, 210.0, 330.0) - _e21) * iv_1);
    float t0_2 = max(max(max(min(bx0_1.x, bx1_1.x), min(bx0_1.y, bx1_1.y)), min(bx0_1.z, bx1_1.z)), 0.0);
    float t1_2 = min(min(min(max(bx0_1.x, bx1_1.x), max(bx0_1.y, bx1_1.y)), max(bx0_1.z, bx1_1.z)), tmax);
    if ((t1_2 <= t0_2)) {
        DfRig _e84 = out_;
        return _e84;
    }
    vec3 pa_1 = (_e21 + (v_10 * t0_2));
    vec3 pb_1 = (_e21 + (v_10 * t1_2));
    vec3 lo_5 = (min(pa_1, pb_1) - vec3(30.0, 0.0, 30.0));
    vec3 hi_5 = (max(pa_1, pb_1) + vec3(30.0, 0.0, 30.0));
    float _e105 = _group_0_binding_4_fs.projection[1][1];
    float _e109 = _group_0_binding_4_fs.resolution.y;
    float pix_1 = (2.0 / (_e105 * _e109));
    best = tmax;
    float burnt = smoothstep(DF_FIRE0_, DF_FIRE1_, time_6);
    bool loop_init_17 = true;
    while(true) {
        if (!loop_init_17) {
            int _e584 = ii;
            ii = (_e584 + 1);
        }
        loop_init_17 = false;
        int _e119 = ii;
        if ((_e119 < 32)) {
        } else {
            break;
        }
        {
            A = vec3(0.0);
            B = vec3(0.0);
            r_7 = 1.2;
            light = 0.0;
            int _e132 = ii;
            int _e135 = ii;
            int _e138 = ii;
            int i_37 = ((_e138 < 24) ? (_e135 / 2) : (_e132 - 12));
            int _e142 = ii;
            if ((_e142 < 24)) {
                vec2 _e145 = df_bat_c(i_37);
                df_lay();
                vec2 ae_1 = df_aims[i_37];
                vec2 fw_1 = vec2(cos(ae_1.x), sin(ae_1.x));
                vec2 pv = (_e145 + (((fw_1 * 8.4) * DF_TS) / vec2(1.4)));
                vec3 base_4 = vec3(pv.x, 157.5, pv.y);
                if (!(any(lessThan(base_4.xz, lo_5.xz)))) {
                    local_95 = any(greaterThan(base_4.xz, hi_5.xz));
                } else {
                    local_95 = true;
                }
                bool _e178 = local_95;
                if (_e178) {
                    continue;
                }
                vec3 dir_4 = vec3((cos(ae_1.y) * fw_1.x), sin(ae_1.y), (cos(ae_1.y) * fw_1.y));
                vec3 across = vec3(-(fw_1.y), 0.0, fw_1.x);
                float ph_1 = (fract((float(i_37) * 0.618034)) * DF_PERIOD);
                float since = ((time_6 - DF_FIRE0_) - ph_1);
                float shot = (since - (DF_PERIOD * floor((since / DF_PERIOD))));
                if ((since > 0.0)) {
                    local_96 = (time_6 < 11.3);
                } else {
                    local_96 = false;
                }
                bool _e223 = local_96;
                float kick = (_e223 ? (4.0 * exp((-(shot) * 6.0))) : 0.0);
                A = (base_4 - (dir_4 * kick));
                vec3 _e228 = A;
                B = (_e228 + (dir_4 * DF_BARREL));
                r_7 = 1.4;
                int _e233 = ii;
                float sgn = (((_e233 % 2) == 0) ? 1.0 : -1.0);
                vec3 mid = (((base_4 + (dir_4 * 16.0)) + ((across * 3.0) * sgn)) - _e21);
                float tq_2 = dot(mid, v_10);
                if (!((tq_2 < 0.0))) {
                    local_97 = (length((mid - (v_10 * tq_2))) > 24.0);
                } else {
                    local_97 = true;
                }
                bool _e261 = local_97;
                if (_e261) {
                    continue;
                }
                vec3 _e262 = A;
                A = (_e262 + ((across * 3.0) * sgn));
                vec3 _e267 = B;
                B = (_e267 + ((across * 3.0) * sgn));
                light = -1.0;
            } else {
                int j_15 = (i_37 - 12);
                float side_1 = (((j_15 % 2) == 0) ? 1.0 : -1.0);
                float x_12 = ((j_15 == 7) ? 455.0 : (-470.0 + (125.0 * float(j_15))));
                float _e294 = fh21_(vec2(float(j_15), 5.0));
                float h_10 = ((j_15 == 7) ? 52.0 : (20.0 + (16.0 * _e294)));
                float _e303 = ms_half_w(x_12);
                float z_2 = ((j_15 == 7) ? 0.0 : (side_1 * (_e303 - 9.0)));
                A = vec3(x_12, MS_TOP, z_2);
                vec3 _e313 = A;
                B = (_e313 + vec3(0.0, h_10, 0.0));
                vec3 _e318 = A;
                if (!(any(lessThan(_e318.xz, lo_5.xz)))) {
                    vec3 _e326 = A;
                    local_98 = any(greaterThan(_e326.xz, hi_5.xz));
                } else {
                    local_98 = true;
                }
                bool _e332 = local_98;
                if (_e332) {
                    continue;
                }
                r_7 = 0.55;
                vec3 _e334 = A;
                vec3 mid_1 = ((_e334 + vec3(0.0, (h_10 * 0.5), 0.0)) - _e21);
                float tq_3 = dot(mid_1, v_10);
                if (!((tq_3 < 0.0))) {
                    local_99 = (length((mid_1 - (v_10 * tq_3))) > ((h_10 * 0.5) + 8.0));
                } else {
                    local_99 = true;
                }
                bool _e357 = local_99;
                if (_e357) {
                    continue;
                }
                light = (1.0 + float(j_15));
            }
            vec3 _e361 = A;
            vec3 _e362 = df_plan(P_11, _e361);
            if ((_e362.z > 0.0)) {
                continue;
            }
            vec3 _e366 = A;
            vec3 Aw = (_e366 - _e21);
            vec3 _e368 = B;
            vec3 Bw = (_e368 - _e21);
            vec3 _e370 = ray_seg(v_10, Aw, Bw);
            q_11 = _e370;
            float _e372 = r_7;
            rr_2 = _e372;
            float _e374 = light;
            if ((_e374 < 0.0)) {
                vec3 _e382 = ray_seg(v_10, (Bw - (normalize((Bw - Aw)) * 3.5)), Bw);
                float _e387 = q_11.x;
                float _e388 = rr_2;
                if (((_e382.x - 2.0) < (_e387 - _e388))) {
                    q_11 = _e382;
                    rr_2 = 2.0;
                }
            }
            float _e392 = light;
            if ((_e392 > 0.0)) {
                vec3 ax2_ = vec3(0.0, 0.0, 4.0);
                vec3 Y = (Bw - ((Bw - Aw) * 0.12));
                vec3 _e405 = ray_seg(v_10, (Y - ax2_), (Y + ax2_));
                float _e408 = q_11.x;
                if ((_e405.x < _e408)) {
                    q_11 = _e405;
                    rr_2 = 0.4;
                }
            }
            float _e412 = q_11.y;
            float pw = max((_e412 * pix_1), 0.0001);
            float _e416 = rr_2;
            float _e420 = rr_2;
            float _e425 = q_11.x;
            float _e429 = rr_2;
            float cov = ((1.0 - smoothstep((_e416 - (0.5 * pw)), (_e420 + (0.5 * pw)), _e425)) * min(1.0, ((2.0 * _e429) / pw)));
            if (!((cov <= 0.002))) {
                float _e442 = q_11.y;
                float _e443 = best;
                local_100 = (_e442 > _e443);
            } else {
                local_100 = true;
            }
            bool _e446 = local_100;
            if (_e446) {
                float _e447 = light;
                if ((_e447 > 0.0)) {
                    float tl = dot(Bw, v_10);
                    float dl = length((Bw - (v_10 * tl)));
                    float _e456 = light;
                    float _e469 = light;
                    float on_2 = ((step(0.6, fract(((time_6 * 0.8) + (_e456 * 0.37)))) * min((boost_1 * 2.0), 1.0)) * float((time_6 < (36.0 + (_e469 * 0.5)))));
                    if ((tl > 0.0)) {
                        local_101 = (tl < tmax);
                    } else {
                        local_101 = false;
                    }
                    bool _e482 = local_101;
                    if (_e482) {
                        vec3 _e485 = out_.glow;
                        vec3 _e494 = ship_tint(vec3(2.5, 3.2, 2.5));
                        float _e495 = light;
                        out_.glow = (_e485 + (((((_e495 > 7.5) ? _e494 : vec3(3.5, 0.5, 0.3)) * exp(-(pow((dl / max(0.8, ((tl * pix_1) * 1.5))), 2.0)))) * on_2) * 2.0));
                    }
                }
                continue;
            }
            float _e515 = q_11.y;
            best = _e515;
            float _e517 = q_11.y;
            vec3 P0_1 = (v_10 * _e517);
            vec3 ax_4 = normalize((Bw - Aw));
            vec3 C_1 = (Aw + (ax_4 * dot((P0_1 - Aw), ax_4)));
            vec3 pr = (P0_1 - C_1);
            vec3 side_2 = (pr - (ax_4 * dot(pr, ax_4)));
            float _e530 = q_11.x;
            float _e531 = rr_2;
            float f_22 = clamp((_e530 / _e531), 0.0, 1.0);
            vec3 tow = normalize((-(v_10) - (ax_4 * dot(-(v_10), ax_4))));
            vec3 nl_5 = normalize((((side_2 / vec3(max(length(side_2), 0.0001))) * f_22) + (tow * sqrt((1.0 - (f_22 * f_22))))));
            tone_2 = 0.5;
            float _e555 = light;
            if ((_e555 < 0.0)) {
                float _e561 = q_11.z;
                tone_2 = (0.55 * (1.0 - ((0.6 * burnt) * smoothstep(0.5, 1.0, _e561))));
            }
            vec3 _e572 = out_.c;
            float _e573 = tone_2;
            vec3 _e575 = df_metal(nl_5, v_10, sl_3, haze_3, day_3, _e573, 0.3);
            out_.c = mix(_e572, _e575, cov);
            float _e579 = out_.w;
            out_.w = max(_e579, cov);
            float _e583 = q_11.y;
            out_.t = _e583;
        }
    }
    DfRig _e587 = out_;
    return _e587;
}

void emit_spine(inout vec3 c_14, vec2 q_12, float sec, float ts, float bl, float fp_2) {
    float lx_1 = ((sec + 0.5) * 90.0);
    float d_19 = length(vec2((q_12.x - lx_1), (abs(q_12.y) - 12.0)));
    float _e20 = fh21_(vec2(sec, 77.0));
    float on_3 = step(0.45, _e20);
    float blink_1 = step(0.7, fract(((ts * 0.6) + (sec * 0.23))));
    vec3 _e31 = c_14;
    float _e37 = ms_line(d_19, 0.9, fp_2);
    c_14 = (_e31 + ((((vec3(3.2, 0.5, 0.3) * _e37) * on_3) * (0.3 + (1.7 * blink_1))) * min((bl * 2.0), 1.0)));
    return;
}

vec3 df_roof(vec2 q_13, float t_11, vec3 v_8, vec3 sl_1, vec3 haze_4, float day_4, float ts_1, float bl_1) {
    float tone_3 = 0.6;
    float rough_2 = 0.5;
    float nx = 0.0;
    float nz = 0.0;
    vec3 emit_1 = vec3(0.0);
    bool local_102 = false;
    bool local_103 = false;
    bool local_104 = false;
    bool local_105 = false;
    bool local_106 = false;
    bool local_107 = false;
    bool local_108 = false;
    bool local_109 = false;
    vec3 c_15 = vec3(0.0);
    float _e12 = _group_0_binding_4_fs.projection[1][1];
    float _e16 = _group_0_binding_4_fs.resolution.y;
    float pix_2 = (2.0 / (_e12 * _e16));
    float fp_4 = max(((t_11 * pix_2) / max(abs(v_8.y), 0.15)), 0.02);
    float af = clamp((1.5 - (fp_4 / 1.5)), 0.0, 1.0);
    float am = clamp((2.0 - (fp_4 / 5.0)), 0.0, 1.0);
    float ay = abs(q_13.y);
    float sd = sign(q_13.y);
    float _e43 = ms_half_w(q_13.x);
    float e_11 = (_e43 - ay);
    float _e46 = ms_outline(q_13, 0.0);
    float ed = -(_e46);
    float cz = (max((ay - 54.0), 0.0) / 36.0);
    float ci = floor(cz);
    float cf = fract(cz);
    float _e70 = fh21_(vec2(ci, (3.0 + sd)));
    float pl_len = (40.0 + (30.0 * _e70));
    float _e81 = fh21_(vec2(ci, sd));
    float pxx = (((q_13.x / pl_len) + (0.37 * ci)) + _e81);
    float pi = floor(pxx);
    float pf = fract(pxx);
    uvec3 _e92 = pcg3d(uvec3(ivec3(int(pi), int(ci), (int(sd) + 7))));
    vec3 hv_2 = (vec3(_e92) * 2.3283064e-10);
    if ((ay < 54.0)) {
        float pp_2 = fract((ay / 3.2));
        nz = ((((pp_2 - 0.5) * 1.2) * sd) * af);
        tone_3 = (0.42 + ((0.25 * (1.0 - (abs((pp_2 - 0.5)) * 2.0))) * af));
        float clamp_ = (1.0 - smoothstep(0.8, (0.8 + fp_4), (abs((fract((q_13.x / 14.0)) - 0.5)) * 14.0)));
        float _e134 = tone_3;
        tone_3 = mix(_e134, 0.75, (clamp_ * af));
        rough_2 = 0.35;
    } else {
        tone_3 = (0.5 + (0.18 * hv_2.x));
        rough_2 = (0.25 + (0.45 * hv_2.y));
        nx = ((hv_2.z - 0.5) * 0.07);
        nz = (((hv_2.y - 0.5) * 0.07) + (0.05 * sd));
        float shadow = exp(((-(cf) * 36.0) / max(2.5, (fp_4 * 0.7))));
        float lip = (exp(((-((1.0 - cf)) * 36.0) / max(0.8, (fp_4 * 0.7)))) * min(1.0, (1.6 / max(fp_4, 0.4))));
        float _e187 = tone_3;
        tone_3 = ((_e187 * (1.0 - (0.5 * shadow))) + (0.55 * lip));
        float jd = (min(pf, (1.0 - pf)) * pl_len);
        float _e200 = tone_3;
        tone_3 = (_e200 * (1.0 - ((0.6 * (1.0 - smoothstep(0.25, (0.25 + fp_4), jd))) * min(1.0, (0.6 / max(fp_4, 0.3))))));
        float rv_1 = length(vec2((jd - 1.2), ((fract((q_13.y / 2.0)) - 0.5) * 2.0)));
        float _e231 = tone_3;
        tone_3 = (_e231 + ((0.25 * (1.0 - smoothstep(0.3, (0.3 + fp_4), rv_1))) * af));
        vec2 lq = vec2(((pf - 0.5) * pl_len), ((cf - 0.5) * 36.0));
        if ((hv_2.x > 0.86)) {
            local_102 = (e_11 > 30.0);
        } else {
            local_102 = false;
        }
        bool _e257 = local_102;
        if (_e257) {
            float b_20 = (max(abs(lq.x), abs(lq.y)) - 5.0);
            float _e265 = tone_3;
            tone_3 = mix(_e265, 0.25, ((1.0 - smoothstep(0.0, (0.5 + fp_4), abs(b_20))) * am));
            float _e276 = tone_3;
            float _e277 = tone_3;
            tone_3 = mix(_e276, ((_e277 * 1.15) - (0.08 * step(lq.x, -3.5))), (step(b_20, 0.0) * am));
            float _e290 = tone_3;
            tone_3 = mix(_e290, 0.85, ((1.0 - smoothstep(0.3, (0.3 + fp_4), length((lq - vec2(2.8, 0.0))))) * af));
        } else {
            if ((hv_2.x > 0.74)) {
                local_103 = (e_11 > 30.0);
            } else {
                local_103 = false;
            }
            bool _e313 = local_103;
            if (_e313) {
                float inb = (step(abs(lq.x), (pl_len * 0.3)) * step(abs(lq.y), 6.0));
                float slot_2 = (1.0 - smoothstep(0.25, (0.25 + fp_4), ((abs((fract((lq.x / 1.6)) - 0.5)) * 1.6) - 0.35)));
                float _e341 = tone_3;
                tone_3 = (_e341 * mix(1.0, mix(0.35, 0.65, (1.0 - af)), (((inb * slot_2) * am) + ((inb * (1.0 - am)) * 0.35))));
                vec3 _e358 = emit_1;
                emit_1 = (_e358 + (((((((vec3(1.2, 0.5, 0.15) * inb) * slot_2) * step(0.95, hv_2.y)) * bl_1) * 0.12) * af) * af));
            } else {
                if ((hv_2.x < 0.08)) {
                    float dd_1 = length(lq);
                    if ((dd_1 < 3.5)) {
                        vec2 dv_1 = (lq / vec2(3.5));
                        nx = dv_1.x;
                        nz = dv_1.y;
                        tone_3 = 1.1;
                        rough_2 = 0.08;
                    } else {
                        float _e388 = tone_3;
                        tone_3 = (_e388 * (1.0 - ((0.45 * (1.0 - smoothstep(0.0, (0.6 + fp_4), abs((dd_1 - 4.2))))) * am)));
                    }
                }
            }
        }
        vec2 fc_1 = vec2(floor((q_13.x / 110.0)), ci);
        float _e414 = fh21_((fc_1 + vec2(13.0, (29.0 + sd))));
        if ((_e414 > 0.72)) {
            local_104 = (e_11 > 30.0);
        } else {
            local_104 = false;
        }
        bool _e422 = local_104;
        if (_e422) {
            local_105 = (abs((fract((q_13.x / 110.0)) - 0.5)) < 0.38);
        } else {
            local_105 = false;
        }
        bool _e435 = local_105;
        if (_e435) {
            local_106 = (cf > 0.15);
        } else {
            local_106 = false;
        }
        bool _e441 = local_106;
        if (_e441) {
            local_107 = (cf < 0.85);
        } else {
            local_107 = false;
        }
        bool _e447 = local_107;
        if (_e447) {
            float fin_1 = fract(((ay / 2.2) + (0.25 * sign((v_8.z * sd)))));
            float _e457 = tone_3;
            tone_3 = mix(_e457, mix(0.32, (0.32 + (0.5 * smoothstep(0.2, 0.8, fin_1))), af), am);
            rough_2 = 0.55;
        }
        float _e481 = fh21_((vec2(floor((q_13.x / 85.0)), (ci + (sd * 31.0))) + vec2(3.0, 17.0)));
        float wx_1 = floor((q_13.x / 2.5));
        float _e494 = fh21_((vec2(wx_1, (ci + (sd * 17.0))) + vec2(41.0, 5.0)));
        if ((_e481 > 0.55)) {
            local_108 = (_e494 > 0.55);
        } else {
            local_108 = false;
        }
        bool _e502 = local_108;
        if (_e502) {
            local_109 = (cf > 0.86);
        } else {
            local_109 = false;
        }
        bool _e508 = local_109;
        if (_e508) {
            float d_20 = length(vec2(((q_13.x - (wx_1 * 2.5)) - 1.25), ((cf - 0.93) * 36.0)));
            float flick_3 = (0.6 + (0.4 * step(0.2, fract(((_e494 * 13.0) + (floor((ts_1 * 0.5)) * 0.37))))));
            vec3 _e535 = emit_1;
            float _e548 = ms_line(d_20, 0.4, fp_4);
            emit_1 = (_e535 + ((((mix(vec3(0.55, 1.5, 0.6), vec3(1.4, 1.3, 1.0), step(0.85, _e494)) * _e548) * flick_3) * bl_1) * 0.55));
        }
    }
    if ((ed < 26.0)) {
        float gut = (smoothstep(4.0, 6.0, ed) * (1.0 - smoothstep(18.0, 20.0, ed)));
        float grate = (1.0 - smoothstep(0.3, (0.3 + fp_4), ((abs((fract((q_13.x / 1.5)) - 0.5)) * 1.5) - 0.3)));
        float _e583 = tone_3;
        tone_3 = mix(_e583, mix((0.3 + (0.2 * grate)), 0.38, (1.0 - af)), gut);
        float _e593 = tone_3;
        tone_3 = ((_e593 + (0.6 * (1.0 - smoothstep(0.0, (1.5 + fp_4), ed)))) + (0.35 * exp((-(abs((ed - 20.0))) / max(0.6, fp_4)))));
        float _e614 = rough_2;
        rough_2 = mix(_e614, 0.6, gut);
        float cx_1 = floor((q_13.x / 40.0));
        float lx_2 = ((cx_1 * 40.0) + 20.0);
        float d_21 = length(vec2((q_13.x - lx_2), (ed - 12.0)));
        float blink_2 = step(0.82, fract(((ts_1 * 0.9) - (cx_1 * 0.11))));
        vec3 rc_1 = ((q_13.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
        vec3 _e651 = emit_1;
        float _e658 = ms_line(d_21, 1.0, fp_4);
        emit_1 = (_e651 + (((mix(rc_1, vec3(3.5, 4.0, 3.5), blink_2) * _e658) * (0.6 + (1.4 * blink_2))) * min((bl_1 * 2.0), 1.0)));
    }
    float _e671 = tone_3;
    float _e678 = gnoise2_(((q_13 * 0.007) + vec2(3.1, 7.7)));
    tone_3 = (_e671 * (0.82 + (0.3 * _e678)));
    float _e691 = gnoise2_(vec2((q_13.x * 0.012), (q_13.y * 0.32)));
    float streak_1 = smoothstep(0.5, 0.8, _e691);
    float _e695 = tone_3;
    tone_3 = (_e695 * (1.0 - ((0.35 * streak_1) * am)));
    float _e702 = tone_3;
    float _e705 = gnoise2_((q_13 * 0.05));
    tone_3 = (_e702 * mix(1.0, (0.35 + (0.3 * _e705)), smoothstep(-420.0, -540.0, q_13.x)));
    float _e717 = tone_3;
    float _e718 = df_ring(q_13);
    tone_3 = (_e717 * (1.0 - (0.6 * exp((-(max(_e718, 0.0)) / 7.0)))));
    float _e730 = nx;
    float _e731 = nz;
    float _e735 = tone_3;
    float _e736 = rough_2;
    vec3 _e737 = df_metal(normalize(vec3(_e730, 1.0, _e731)), v_8, sl_1, haze_4, day_4, _e735, _e736);
    c_15 = _e737;
    if ((ts_1 > DF_FALL1_)) {
        float _e747 = gnoise2_(((q_13 * 0.018) + vec2(5.0, 1.0)));
        float soil = (smoothstep(0.55, 0.7, ((_e747 + (0.35 * (1.0 - smoothstep(0.0, 120.0, ed)))) - 0.1)) * smoothstep(DF_FALL1_, 32.0, ts_1));
        float _e771 = gnoise2_((q_13 * 0.35));
        vec3 sc_2 = ((vec3(0.075, 0.058, 0.04) * (0.75 + (0.5 * _e771))) * (0.25 + (0.75 * day_4)));
        vec3 _e782 = c_15;
        c_15 = mix(_e782, (sc_2 * (0.5 + (0.5 * max(sl_1.y, 0.0)))), (soil * 0.85));
    }
    float hz_1 = (1.0 - exp((-(t_11) / 3000.0)));
    vec3 _e800 = c_15;
    vec3 _e806 = emit_1;
    vec3 _e807 = ship_tint(_e806);
    return (mix(_e800, (haze_4 * 0.6), (hz_1 * 0.35)) + (_e807 * exp((-(t_11) / 3000.0))));
}

vec3 df_shade(MsHit h_3, DfPose P_12, DfGeo g_10, vec3 rd_12, vec3 X, float ts_2, float lit_2, float chase_on_1, float core_1, vec3 focus_2, vec3 haze_5, float day_5, vec3 sun_3, float boost_2, float wake_2, float eng_1, float groan, vec3 ht0_, vec3 ht1_) {
    MsFrame f0_ = MsFrame(vec2(0.0), vec2(0.0), vec2(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    vec3 c_16 = vec3(0.0);
    float bl_2 = 0.0;
    bool local_110 = false;
    float tone_4 = 0.46;
    vec3 n_3 = vec3(0.0, 1.0, 0.0);
    float tone_5 = 0.0;
    vec3 n_4 = vec3(0.0, 1.0, 0.0);
    vec3 glow = vec3(0.0);
    float tone_6 = 0.52;
    vec3 n_5 = vec3(0.0, 1.0, 0.0);
    bool local_111 = false;
    int j_4 = 0;
    bool local_112 = false;
    bool local_113 = false;
    bool local_114 = false;
    bool local_115 = false;
    bool local_116 = false;
    bool local_117 = false;
    bool local_118 = false;
    bool local_119 = false;
    vec3 inside = vec3(0.0);
    bool local_120 = false;
    vec3 v_11 = vec3(dot(rd_12, P_12.a), dot(rd_12, P_12.u), dot(rd_12, P_12.d));
    vec3 sl_4 = vec3(dot(sun_3, P_12.a), dot(sun_3, P_12.u), dot(sun_3, P_12.d));
    vec3 fl_2 = vec3(dot(focus_2, P_12.a), dot(focus_2, P_12.u), dot(focus_2, P_12.d));
    f0_.ax = vec2(1.0, 0.0);
    f0_.sd = vec2(0.0, 1.0);
    vec2 q_21 = h_3.q;
    bl_2 = boost_2;
    if ((ts_2 > DF_FALL1_)) {
        float sec_2 = floor(((q_21.x + 560.0) / 70.0));
        float _e68 = fh21_(vec2(sec_2, (sign(q_21.y) + 5.0)));
        float tf_2 = (DF_GROAN + (5.8 * ((0.25 * _e68) + ((0.75 * (q_21.x + 560.0)) / 1120.0))));
        float _e90 = fh21_(vec2(sec_2, floor((ts_2 * 7.0))));
        bl_2 = (((0.35 * float((ts_2 < tf_2))) * (0.55 + (0.45 * step(0.3, _e90)))) + (2.0 * exp(-(pow(((ts_2 - tf_2) / 0.08), 2.0)))));
    }
    float _e112 = _group_0_binding_4_fs.projection[1][1];
    float _e116 = _group_0_binding_4_fs.resolution.y;
    float pix_3 = (2.0 / (_e112 * _e116));
    if ((h_3.kind == 9)) {
        float fp_5 = max(((h_3.t * pix_3) / 0.5), 0.02);
        float af_1 = clamp((1.5 - (fp_5 / 1.5)), 0.0, 1.0);
        bool top_2 = (h_3.h > 161.5);
        vec4 _e137 = df_house(q_21);
        float burnt_1 = smoothstep(DF_FIRE0_, DF_FIRE1_, ts_2);
        float _e141 = df_ring(q_21);
        if ((h_3.h < 152.55)) {
            local_110 = (_e141 < 0.8);
        } else {
            local_110 = false;
        }
        bool _e150 = local_110;
        if (_e150) {
            vec2 _e153 = df_bat_c(int(_e137.w));
            vec2 dq_2 = (q_21 - _e153);
            float ang_7 = atan(dq_2.y, dq_2.x);
            if ((_e141 < -0.2)) {
                float lip_1 = (1.0 - smoothstep(0.0, (1.2 + fp_5), -(_e141)));
                float _e174 = tone_4;
                tone_4 = (_e174 + (0.25 * lip_1));
                float bolt = length(vec2(((((fract(((ang_7 / TAU) * 48.0)) - 0.5) * TAU) * 17.4) / 48.0), (-(_e141) - 1.6)));
                float _e196 = tone_4;
                tone_4 = (_e196 + ((0.3 * (1.0 - smoothstep(0.25, (0.25 + fp_5), bolt))) * af_1));
                float _e207 = tone_4;
                tone_4 = (_e207 * (0.3 + (0.7 * smoothstep(0.0, 2.5, max(_e137.z, 0.0)))));
            } else {
                n_3 = (vec3(dq_2.x, 0.0, dq_2.y) / vec3(max(length(dq_2), 0.001)));
                float sf = fract(((ang_7 / TAU) * 36.0));
                float _e233 = tone_4;
                tone_4 = (_e233 * (1.0 - ((0.35 * (1.0 - smoothstep(0.1, (0.1 + fp_5), (((min(sf, (1.0 - sf)) * TAU) * DF_RING_R) / 36.0)))) * af_1)));
                float _e255 = tone_4;
                tone_4 = (_e255 * (0.4 + (0.6 * smoothstep(MS_TOP, 151.6, h_3.h))));
            }
            vec3 _e265 = n_3;
            float _e266 = tone_4;
            vec3 _e273 = df_metal(_e265, v_11, sl_4, haze_5, day_5, (_e266 * (1.0 - (0.4 * burnt_1))), 0.4);
            c_16 = _e273;
        } else {
            if ((_e137.z < 0.8)) {
                vec2 r_23 = _e137.xy;
                float _e281 = fh21_(vec2(_e137.w, 3.0));
                tone_5 = (0.5 + (0.1 * _e281));
                float fpt = (fp_5 / DF_TS);
                if (top_2) {
                    float seam_1 = min((abs((fract((r_23.x / 5.0)) - 0.5)) * 5.0), abs((abs(r_23.y) - 4.0)));
                    float cup = abs((length((r_23 - vec2(-5.0, 4.0))) - 2.2));
                    float hatch = abs((max(abs((r_23.x - 1.0)), abs((r_23.y + 3.5))) - 1.8));
                    float rf = max((abs((r_23.x + 9.0)) - 0.8), (abs(r_23.y) - 9.5));
                    float _e343 = tone_5;
                    tone_5 = (_e343 * (1.0 - ((0.3 * (1.0 - smoothstep(0.15, (0.15 + fpt), seam_1))) * af_1)));
                    float _e356 = tone_5;
                    tone_5 = (_e356 * (1.0 - ((0.45 * (1.0 - smoothstep(0.3, (0.3 + fpt), min(cup, hatch)))) * af_1)));
                    float _e370 = tone_5;
                    tone_5 = mix(_e370, 0.2, ((1.0 - smoothstep(0.0, fpt, rf)) * af_1));
                    float _e378 = tone_5;
                    tone_5 = (_e378 * (1.0 - ((0.55 * burnt_1) * (1.0 - smoothstep(2.0, 10.0, length((r_23 - vec2(9.0, 0.0))))))));
                } else {
                    vec4 _e399 = df_house((q_21 + vec2(0.3, 0.0)));
                    vec4 _e404 = df_house((q_21 - vec2(0.3, 0.0)));
                    float gx = (_e399.z - _e404.z);
                    vec4 _e410 = df_house((q_21 + vec2(0.0, 0.3)));
                    vec4 _e415 = df_house((q_21 - vec2(0.0, 0.3)));
                    float gz = (_e410.z - _e415.z);
                    n_4 = normalize((vec3(gx, 0.0, gz) + vec3(0.0, 0.0001, 0.0)));
                    float ang_8 = atan(r_23.y, r_23.x);
                    float pan = (abs((fract(((r_23.x + abs(r_23.y)) / 4.0)) - 0.5)) * 4.0);
                    float _e441 = tone_5;
                    tone_5 = (_e441 * (1.0 - ((0.35 * (1.0 - smoothstep(0.12, (0.12 + fpt), pan))) * af_1)));
                    float band_1 = step(abs(((h_3.h - MS_TOP) - 5.0)), 1.2);
                    float _e462 = tone_5;
                    tone_5 = (_e462 * mix(1.0, (0.45 + (0.4 * step(0.5, fract(((ang_8 / TAU) * 70.0))))), (band_1 * af_1)));
                    float _e478 = tone_5;
                    float _e487 = gnoise2_(vec2((ang_8 * 6.0), (h_3.h * 0.15)));
                    tone_5 = (_e478 * (1.0 - (((0.5 * burnt_1) * smoothstep(0.4, 0.8, _e487)) * smoothstep(152.0, 162.0, h_3.h))));
                    float _e500 = tone_5;
                    tone_5 = (_e500 * (0.5 + (0.5 * smoothstep(152.5, 155.0, h_3.h))));
                    float _e510 = tone_5;
                    tone_5 = (_e510 * (1.0 - (0.7 * (1.0 - smoothstep(0.2, (0.2 + fp_5), abs((((h_3.h - MS_TOP) - DF_RING_H) - 0.4)))))));
                    float face = ((step(7.0, r_23.x) * (1.0 - smoothstep(0.6, (0.6 + fp_5), abs(((h_3.h - MS_TOP) - 10.0))))) * step(abs(r_23.y), 5.5));
                    vec3 _e555 = ship_tint(vec3(0.6, 3.5, 1.0));
                    glow = ((_e555 * face) * (0.15 + (0.8 * lit_2)));
                }
                vec3 _e562 = n_4;
                float _e563 = tone_5;
                vec3 _e569 = df_metal(_e562, v_11, sl_4, haze_5, day_5, _e563, (0.3 + (0.3 * float(top_2))));
                vec3 _e570 = glow;
                c_16 = (_e569 + _e570);
            } else {
                float rib_1 = (abs((fract((q_21.x / 6.0)) - 0.5)) * 6.0);
                if (top_2) {
                    float sec_3 = floor((q_21.x / 90.0));
                    float _e594 = fh21_(vec2(sec_3, 71.0));
                    float w_12 = (34.0 + (14.0 * _e594));
                    float ay_1 = abs(q_21.y);
                    float _e601 = tone_6;
                    tone_6 = (_e601 * (1.0 - (((0.35 * (1.0 - smoothstep(0.5, (0.5 + fp_5), rib_1))) * af_1) * step(ay_1, (w_12 - 10.0)))));
                    float vent = (step(ay_1, 5.0) * (1.0 - smoothstep(0.25, (0.25 + fp_5), ((abs((fract((q_21.x / 1.4)) - 0.5)) * 1.4) - 0.3))));
                    float _e638 = tone_6;
                    tone_6 = mix(_e638, 0.18, ((vent * af_1) + ((step(ay_1, 5.0) * (1.0 - af_1)) * 0.4)));
                    float pp_3 = fract(((w_12 - ay_1) / 2.6));
                    float pipes = step((w_12 - 10.0), ay_1);
                    n_5 = normalize(vec3(0.0, 1.0, (((((pp_3 - 0.5) * 1.2) * sign(q_21.y)) * pipes) * af_1)));
                    float _e670 = tone_6;
                    tone_6 = mix(_e670, (0.38 + (0.3 * (1.0 - (abs((pp_3 - 0.5)) * 2.0)))), (pipes * af_1));
                    float _e684 = bl_2;
                    emit_spine(c_16, q_21, sec_3, ts_2, _e684, fp_5);
                } else {
                    float sec_4 = floor((q_21.x / 90.0));
                    float _e691 = fh21_(vec2(sec_4, 71.0));
                    float w_13 = (34.0 + (14.0 * _e691));
                    bool along_1 = (abs((abs((q_21.x - ((sec_4 + 0.5) * 90.0))) - 42.0)) < abs((abs(q_21.y) - w_13)));
                    n_5 = (along_1 ? vec3(sign((q_21.x - ((sec_4 + 0.5) * 90.0))), 0.0, 0.0) : vec3(0.0, 0.0, sign(q_21.y)));
                    float u_28 = (along_1 ? q_21.y : q_21.x);
                    float wr = (abs((fract((u_28 / 4.0)) - 0.5)) * 4.0);
                    float _e738 = tone_6;
                    tone_6 = (_e738 * (1.0 - ((0.4 * (1.0 - smoothstep(0.4, (0.4 + fp_5), wr))) * af_1)));
                    float band_2 = step(abs(((h_3.h - MS_TOP) - 7.0)), 1.8);
                    float _e763 = fh21_(vec2(floor((u_28 / 8.0)), sec_4));
                    float hatch_1 = step(0.6, _e763);
                    float _e766 = tone_6;
                    tone_6 = (_e766 * mix(1.0, 0.4, ((band_2 * hatch_1) * af_1)));
                }
                vec3 _e773 = c_16;
                vec3 _e774 = n_5;
                float _e775 = tone_6;
                float _e780 = gnoise2_((q_21 * 0.03));
                vec3 _e789 = df_metal(_e774, v_11, sl_4, haze_5, day_5, (_e775 * (1.0 - ((0.3 * burnt_1) * smoothstep(0.5, 0.8, _e780)))), 0.4);
                c_16 = (_e773 + _e789);
            }
        }
    } else {
        if ((h_3.kind == 2)) {
            local_111 = (h_3.h >= 149.99);
        } else {
            local_111 = false;
        }
        bool _e800 = local_111;
        if (_e800) {
            float _e802 = bl_2;
            vec3 _e803 = df_roof(q_21, h_3.t, v_11, sl_4, haze_5, day_5, ts_2, _e802);
            c_16 = _e803;
        } else {
            MsFrame _e804 = f0_;
            float _e806 = bl_2;
            vec3 _e807 = ms_hull(h_3, _e804, v_11, ts_2, lit_2, chase_on_1, core_1, 0.0, fl_2, haze_5, day_5, sl_4, _e806, wake_2, eng_1);
            c_16 = _e807;
        }
    }
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            int _e1019 = j_4;
            j_4 = (_e1019 + 1);
        }
        loop_init_18 = false;
        int _e810 = j_4;
        if ((_e810 < 6)) {
        } else {
            break;
        }
        {
            int _e813 = j_4;
            vec3 _e815 = df_hit_l(_e813, g_10.mz);
            int _e816 = j_4;
            int _e822 = j_4;
            int _e826 = j_4;
            float age_4 = (ts_2 - ((_e826 < 3) ? ht0_[min(_e822, 2)] : ht1_[max((_e816 - 3), 0)]));
            if (!((age_4 <= 0.0))) {
                local_112 = (q_21.x > -60.0);
            } else {
                local_112 = true;
            }
            bool _e840 = local_112;
            if (_e840) {
                continue;
            }
            float dp_1 = length((q_21 - _e815.xz));
            bool roof = (h_3.h > 149.5);
            float up_4 = (roof ? 1.0 : 0.5);
            float R_4 = ((24.0 + (26.0 * (1.0 - exp((-(age_4) * 0.6))))) * up_4);
            if ((dp_1 < (R_4 * 2.5))) {
                int _e866 = j_4;
                float _e874 = gnoise2_(((q_21 * 0.05) + vec2((float(_e866) * 7.0), (ts_2 * 0.4))));
                float core_4 = exp(-(pow((dp_1 / (R_4 * (0.55 + (0.3 * _e874)))), 2.0)));
                vec3 _e885 = c_16;
                c_16 = (_e885 * (1.0 - (0.7 * exp(-(pow((dp_1 / (R_4 * 1.6)), 2.0))))));
                int _e906 = j_4;
                float _e911 = gnoise2_(((normalize(((q_21 - _e815.xz) + vec2(0.001))) * 3.0) + vec2(float(_e906), 2.0)));
                float rr_5 = (R_4 * (0.62 + (0.25 * _e911)));
                if ((dp_1 < (rr_5 + 2.0))) {
                    local_113 = roof;
                } else {
                    local_113 = false;
                }
                bool _e923 = local_113;
                if (_e923) {
                    float ring_1 = (abs((fract(((rr_5 - dp_1) / 6.0)) - 0.5)) * 6.0);
                    float lipc = exp((-(abs((dp_1 - rr_5))) / 1.2));
                    float deep = clamp(((rr_5 - dp_1) / rr_5), 0.0, 1.0);
                    vec3 deckc = ((vec3(0.03, 0.028, 0.026) * (0.4 + (0.6 * smoothstep(0.4, 1.4, ring_1)))) * (1.0 - (deep * 0.7)));
                    vec3 _e959 = c_16;
                    c_16 = mix(_e959, deckc, smoothstep((rr_5 + 1.5), (rr_5 - 1.0), dp_1));
                    vec3 _e966 = c_16;
                    c_16 = (_e966 + ((vec3(0.12, 0.11, 0.1) * lipc) * (0.3 + (0.7 * day_5))));
                }
                int _e989 = j_4;
                float heat_3 = (((core_4 * (0.6 + (0.4 * exp((-(age_4) * 0.3))))) * ((0.8 + (0.25 * sin(((ts_2 * 3.0) + (float(_e989) * 3.0))))) + (0.15 * _e874))) * (roof ? 1.0 : smoothstep(1.5, 4.5, age_4)));
                vec3 _e1009 = c_16;
                vec3 _e1014 = lava_ramp((0.3 + (0.65 * heat_3)));
                c_16 = (_e1009 + ((_e1014 * heat_3) * 2.6));
            }
        }
    }
    vec3 _e1022 = df_local(P_12, X);
    float dh_1 = length((_e1022 - P_12.hl));
    if (!((h_3.kind == 3))) {
        local_114 = (h_3.kind == 5);
    } else {
        local_114 = true;
    }
    bool _e1036 = local_114;
    if (!(_e1036)) {
        local_115 = (h_3.kind == 7);
    } else {
        local_115 = true;
    }
    bool _e1044 = local_115;
    if (!(_e1044)) {
        local_116 = (h_3.kind == 9);
    } else {
        local_116 = true;
    }
    bool wall_1 = local_116;
    vec2 cq_1 = (wall_1 ? vec2((q_21.x + q_21.y), (h_3.h * 1.5)) : q_21);
    if (!((groan > 0.0))) {
        local_117 = (P_12.eat > 0.0);
    } else {
        local_117 = true;
    }
    bool _e1070 = local_117;
    if (_e1070) {
        local_118 = (dh_1 < 420.0);
    } else {
        local_118 = false;
    }
    bool _e1076 = local_118;
    if (_e1076) {
        float w_14 = exp(((-(dh_1) * dh_1) / 45000.0));
        float gr = max(groan, float((P_12.eat > 0.0)));
        float _e1093 = gnoise2_(((cq_1 * 0.06) + vec2(3.0, 1.0)));
        float fold = (abs((_e1093 - 0.5)) * 2.0);
        vec3 _e1099 = c_16;
        c_16 = (_e1099 * mix(1.0, (0.3 + (0.9 * smoothstep(0.0, 0.3, fold))), (w_14 * gr)));
        float _e1117 = gnoise2_(((cq_1 * 0.045) + vec2(11.0, 4.0)));
        float th_4 = (0.74 - ((0.1 * gr) * w_14));
        float gap = (smoothstep(th_4, (th_4 + 0.02), _e1117) * w_14);
        float down = smoothstep((th_4 + 0.02), (th_4 + 0.12), _e1117);
        vec3 deep_1 = vec3(1.6, 0.42, 0.08);
        vec3 inner_1 = (((deep_1 * down) * (0.25 + ((0.9 * gr) * gr))) * (0.7 + (0.3 * sin(((ts_2 * 1.7) + (dh_1 * 0.02))))));
        vec3 _e1154 = c_16;
        c_16 = mix(_e1154, (vec3(0.006) + inner_1), (gap * min((gr * 1.5), 1.0)));
    }
    if (!((P_12.x0_ > -1000.0))) {
        local_119 = (P_12.x1_ < 1000.0);
    } else {
        local_119 = true;
    }
    bool _e1174 = local_119;
    if (_e1174) {
        float _e1177 = df_jag(q_21.y, _e1022.y);
        float edge_3 = min(abs(((q_21.x - P_12.x0_) - _e1177)), abs(((q_21.x - P_12.x1_) - _e1177)));
        if ((edge_3 < 6.0)) {
            float _e1195 = _group_0_binding_4_fs.projection[1][1];
            float _e1199 = _group_0_binding_4_fs.resolution.y;
            float pix_4 = (2.0 / (_e1195 * _e1199));
            float fpw = max(((length(X) * pix_4) / 0.6), 0.05);
            float hh = h_3.h;
            float deck_1 = (abs((fract((hh / 7.0)) - 0.5)) * 7.0);
            float dk = floor((hh / 7.0));
            float _e1223 = fh21_(vec2(dk, 5.0));
            float bw_1 = (11.0 + (9.0 * _e1223));
            float _e1232 = fh21_(vec2(dk, 6.0));
            float yb = ((q_21.y / bw_1) + _e1232);
            float cell_1 = floor(yb);
            float _e1243 = fh21_(vec2(cell_1, (dk + 40.0)));
            float bulk = ((abs((fract(yb) - 0.5)) * bw_1) * ((_e1243 > 0.6) ? 4.0 : 1.0));
            float _e1255 = fh21_((vec2(cell_1, dk) + vec2(3.0, 1.0)));
            float fy = fract((hh / 7.0));
            inside = ((vec3(0.012, 0.012, 0.014) * (0.5 + (0.8 * fy))) * (0.6 + (0.8 * _e1255)));
            float _e1282 = fvnoise(vec2(((ts_2 * 3.0) + (_e1255 * 40.0)), cell_1));
            float fire = (step(0.93, _e1255) * (0.6 + (0.4 * _e1282)));
            vec3 _e1288 = inside;
            inside = (_e1288 + (((vec3(1.1, 0.42, 0.1) * fire) * (0.25 + (0.75 * (1.0 - fy)))) * 0.5));
            float br = (abs((fract(yb) - ((_e1255 > 0.5) ? (1.0 - fy) : fy))) * 7.0);
            float brace = (((1.0 - smoothstep(0.5, (0.5 + fpw), br)) * step(0.55, fract((_e1255 * 7.3)))) * clamp((1.5 - fpw), 0.0, 1.0));
            float _e1336 = fvnoise(vec2((q_21.y * 0.08), (dk * 3.1)));
            float torn_d = step(0.25, _e1336);
            float fr_2 = max(((1.0 - smoothstep(0.55, (0.55 + fpw), deck_1)) * torn_d), ((1.0 - smoothstep(0.7, (0.7 + fpw), bulk)) * 0.8));
            float fr_a = mix(fr_2, 0.22, smoothstep(1.5, 4.0, fpw));
            float _e1372 = fh21_(vec2(cell_1, (dk + 9.0)));
            vec3 metal_2 = ((vec3(0.05, 0.05, 0.055) * (0.5 + (0.6 * day_5))) * (0.7 + (0.6 * _e1372)));
            float _e1390 = gnoise2_((vec2((q_21.y * 0.4), (hh * 0.4)) + vec2((_e1255 * 50.0))));
            float junk = (step(0.55, _e1255) * smoothstep(0.35, 0.6, _e1390));
            vec3 _e1395 = inside;
            float _e1400 = gnoise2_((vec2(q_21.y, hh) * 0.9));
            inside = mix(_e1395, (metal_2 * (0.5 + (0.6 * _e1400))), ((junk * (1.0 - fire)) * mix(1.0, 0.6, smoothstep(1.5, 4.0, fpw))));
            vec3 _e1417 = inside;
            inside = mix(_e1417, (metal_2 * 0.8), max(fr_a, (brace * 0.8)));
            float _e1425 = ms_outline(q_21, 0.0);
            float skin = (1.0 - smoothstep(2.0, 4.0, -(_e1425)));
            vec3 _e1432 = inside;
            inside = mix(_e1432, (metal_2 * 1.4), skin);
            vec3 _e1436 = c_16;
            vec3 _e1437 = inside;
            c_16 = mix(_e1436, _e1437, (1.0 - smoothstep(3.5, 6.0, edge_3)));
            float _e1445 = ms_outline(q_21, 0.0);
            float rim = (1.0 - smoothstep(0.0, 4.0, -(_e1445)));
            vec3 _e1452 = c_16;
            vec3 _e1454 = lava_ramp(0.55);
            c_16 = (_e1452 + ((((_e1454 * rim) * (1.0 - smoothstep(2.0, 6.0, edge_3))) * 1.2) * exp((-(dh_1) / 220.0))));
        }
    }
    if (!((P_12.eat > 0.0))) {
        local_120 = (P_12.x0_ > -1000.0);
    } else {
        local_120 = true;
    }
    bool _e1480 = local_120;
    if (_e1480) {
        bool sec_5 = (P_12.pull > 0.0);
        vec3 _e1484 = c_16;
        vec3 _e1485 = c_16;
        c_16 = ((_e1484 + (((_e1485 * vec3(1.6, 0.8, 0.5)) * 9000.0) / vec3(((dh_1 * dh_1) + 4000.0)))) + (vec3(600.0, 264.0, 144.0) / vec3(((dh_1 * dh_1) + 4000.0))));
        vec3 _e1509 = c_16;
        c_16 = (_e1509 + ((vec3(2.4, 0.7, 0.22) * exp((-(max((dh_1 - (sec_5 ? (P_12.eat * 1.3) : max(P_12.eat, 20.0))), 0.0)) / 14.0))) * (sec_5 ? 0.6 : 0.9)));
        vec3 _e1534 = c_16;
        vec3 _e1538 = bh_redshift(dh_1, P_12.eat);
        c_16 = (_e1534 * (sec_5 ? _e1538 : vec3(1.0)));
    }
    vec3 _e1541 = c_16;
    return _e1541;
}

vec4 downfall(StageIn in_1) {
    bool local_121 = false;
    float boost_3 = 1.0;
    float eng_2 = 0.35;
    MsFrame base_3 = MsFrame(vec2(0.0), vec2(0.0), vec2(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    DfPose P_13 = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    bool local_122 = false;
    bool local_123 = false;
    vec4 hits[6] = vec4[6](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));
    int j_5 = 0;
    vec2 off_1 = vec2(0.0);
    bool local_124 = false;
    bool local_125 = false;
    float gw = 0.0;
    bool local_126 = false;
    bool local_127 = false;
    bool local_128 = false;
    vec3 col_1 = vec3(0.0);
    vec3 flash = vec3(0.0);
    int j_6 = 0;
    bool local_129 = false;
    bool local_130 = false;
    vec3 add_3 = vec3(0.0);
    bool local_131 = false;
    bool local_132 = false;
    bool local_133 = false;
    bool local_134 = false;
    float ship_t_2 = 1000000000.0;
    MsHit dhit = MsHit(0.0, vec2(0.0), 0.0, 0);
    DfPose dP = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    float dvis = 0.0;
    bool dover = false;
    bool dsec = false;
    vec3 dust_c = vec3(0.0);
    float dust_a = 0.0;
    MsHit df_best = MsHit(0.0, vec2(0.0), 0.0, 0);
    DfPose df_bestP = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    bool local_135 = false;
    vec3 df_acc = vec3(0.0);
    float df_cover = 0.0;
    bool local_136 = false;
    DfRig df_rg = DfRig(vec3(0.0), 0.0, 0.0, vec3(0.0));
    bool df_rgon = false;
    BhLens df_L = BhLens(false, false, false, vec3(0.0), 0.0, vec3(0.0), 0.0, vec3(0.0), vec3(0.0), 0.0);
    bool df_Lon = false;
    MsHit hb_1 = MsHit(0.0, vec2(0.0), 0.0, 0);
    int j_7 = 0;
    bool t_go = false;
    DfPose t_P = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    vec3 t_ro = vec3(0.0);
    vec3 t_rd = vec3(0.0);
    float ts_3 = 0.0;
    DfPose Pi = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    int kx = 0;
    float t_k = 0.0;
    float dur_1 = 0.0;
    DfPose Pk = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    vec3 C = vec3(0.0);
    bool local_137 = false;
    bool local_138 = false;
    bool local_139 = false;
    bool local_140 = false;
    bool local_141 = false;
    bool local_142 = false;
    bool local_143 = false;
    bool local_144 = false;
    bool local_145 = false;
    MsHit hit_5 = MsHit(0.0, vec2(0.0), 0.0, 0);
    bool local_146 = false;
    bool local_147 = false;
    bool local_148 = false;
    bool local_149 = false;
    MsFrame f0_1 = MsFrame(vec2(0.0), vec2(0.0), vec2(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    vec3 hc = vec3(0.0);
    bool local_150 = false;
    float a_13 = 0.0;
    bool local_151 = false;
    bool local_152 = false;
    bool local_153 = false;
    bool local_154 = false;
    vec3 hc_w = vec3(0.0);
    vec3 hc_l = vec3(0.0);
    int s_4 = 0;
    MsHit sh = MsHit(0.0, vec2(0.0), 0.0, 0);
    DfPose sP = DfPose(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0);
    vec3 srd = vec3(0.0);
    vec3 sX = vec3(0.0);
    float s_lit = 0.0;
    float s_chase = 0.0;
    float s_core = 0.0;
    float s_boost = 0.0;
    float s_wake = 0.0;
    float s_eng = 0.0;
    float s_groan = 0.0;
    vec3 hc_1 = vec3(0.0);
    bool local_155 = false;
    bool swallowed = false;
    vec3 bent_1 = vec3(0.0);
    bool local_156 = false;
    bool local_157 = false;
    bool local_158 = false;
    int i_21 = 0;
    int j_8 = 0;
    bool local_159 = false;
    bool local_160 = false;
    bool local_161 = false;
    bool local_162 = false;
    bool local_163 = false;
    int e_1 = 0;
    bool local_164 = false;
    bool local_165 = false;
    bool local_166 = false;
    bool local_167 = false;
    bool local_168 = false;
    bool local_169 = false;
    int j_9 = -1;
    vec3 head_1 = vec3(0.0);
    vec3 u_10 = vec3(0.0);
    float rr_3 = 0.0;
    float ln = 0.0;
    float age0_1 = 0.0;
    float heat_2 = 0.0;
    bool local_170 = false;
    bool local_171 = false;
    bool local_172 = false;
    bool local_173 = false;
    bool local_174 = false;
    bool local_175 = false;
    bool local_176 = false;
    bool local_177 = false;
    bool local_178 = false;
    int j_10 = 0;
    bool local_179 = false;
    bool local_180 = false;
    bool local_181 = false;
    bool local_182 = false;
    bool local_183 = false;
    bool local_184 = false;
    int i_22 = 0;
    bool local_185 = false;
    bool local_186 = false;
    bool local_187 = false;
    bool local_188 = false;
    int j_11 = 0;
    vec3 bq = vec3(0.0);
    float bage = 0.0;
    float bw = 0.0;
    float blen = 0.0;
    vec3 bp = vec3(0.0);
    int sgm = 0;
    vec3 a_14 = vec3(0.0);
    vec3 b_8 = vec3(0.0);
    float age_a = 0.0;
    float age_b = 0.0;
    bool local_189 = false;
    float vis = 0.0;
    bool local_190 = false;
    bool local_191 = false;
    bool local_192 = false;
    bool local_193 = false;
    bool local_194 = false;
    bool local_195 = false;
    int j_12 = 0;
    float tb_1 = 0.0;
    vec3 l_6 = vec3(0.0);
    bool local_196 = false;
    bool local_197 = false;
    bool local_198 = false;
    bool local_199 = false;
    bool local_200 = false;
    bool local_201 = false;
    int j_13 = 0;
    bool local_202 = false;
    vec2 out_1 = vec2(0.0);
    vec2 base2_ = vec2(0.0);
    float big = 0.0;
    bool local_203 = false;
    bool local_204 = false;
    float best_1 = 0.0;
    bool local_205 = false;
    int i_23 = 0;
    bool local_206 = false;
    vec3 c_17 = vec3(0.0);
    float alive_1 = 0.0;
    float kt = 0.0;
    bool local_207 = false;
    bool local_208 = false;
    bool local_209 = false;
    bool local_210 = false;
    bool local_211 = false;
    bool local_212 = false;
    vec3 albedo = vec3(0.0);
    bool local_213 = false;
    vec3 cc = vec3(0.0);
    bool local_214 = false;
    int i_24 = 0;
    bool local_215 = false;
    bool local_216 = false;
    bool local_217 = false;
    bool local_218 = false;
    int e_2 = 0;
    int j_14 = 0;
    vec3 l_7 = vec3(0.0);
    vec3 nl_3 = vec3(0.0);
    vec3 hs_3 = vec3(0.0);
    bool local_219 = false;
    bool local_220 = false;
    bool local_221 = false;
    bool local_222 = false;
    bool local_223 = false;
    bool local_224 = false;
    bool local_225 = false;
    int i_25 = 0;
    bool local_226 = false;
    vec3 pos = vec3(0.0);
    vec3 pp_1 = vec3(0.0);
    int m_1 = 0;
    bool local_227 = false;
    int i_26 = 0;
    bool local_228 = false;
    bool local_229 = false;
    bool local_230 = false;
    bool local_231 = false;
    bool local_232 = false;
    bool local_233 = false;
    bool local_234 = false;
    bool local_235 = false;
    bool local_236 = false;
    bool local_237 = false;
    bool local_238 = false;
    bool local_239 = false;
    float hole_vis = 0.0;
    bool local_240 = false;
    bool local_241 = false;
    bool local_242 = false;
    bool local_243 = false;
    bool local_244 = false;
    bool local_245 = false;
    vec3 outc = vec3(0.0);
    vec3 srgb = vec3(0.0);
    vec2 uv_4 = in_1.uv;
    float _e5 = _group_0_binding_4_fs.resolution.x;
    float _e9 = _group_0_binding_4_fs.resolution.y;
    float aspect = (_e5 / _e9);
    float _e11 = now();
    vec4 _e14 = _group_0_binding_4_fs.camera_position;
    vec3 cam_9 = _e14.xyz;
    vec3 _e16 = target_pos();
    vec3 crel = (_e16 - cam_9);
    float _e18 = intensity_v();
    float _e19 = seed_v();
    uint su = uint(_e19);
    DfGeo _e21 = df_geo();
    int mode_2 = _e21.mode;
    int _e23 = arrival_style();
    float ta_6 = (_e11 - MS_ARRIVE);
    bool present_2 = (_e11 >= MS_ARRIVE);
    float stir_1 = (smoothstep(0.0, MS_ARRIVE, _e11) * float((ta_6 < 0.0)));
    float _e35 = ms_stop(_e23);
    float wake_3 = (ta_6 - _e35);
    if ((ta_6 >= 0.0)) {
        local_121 = (ta_6 < (_e35 + MS_SHUTTER));
    } else {
        local_121 = false;
    }
    bool arriving = local_121;
    float cut_t = (_e11 - DF_CUT);
    float charge = (clamp(((_e11 - T_FIRE) / 2.8000002), 0.0, 1.0) * float((cut_t < 0.0)));
    float conv_env_1 = (smoothstep(5.0, 6.5, _e11) * (1.0 - smoothstep(DF_CUT, 7.0, _e11)));
    float core_env_1 = ((smoothstep(5.5, DF_CUT, _e11) * (1.0 - smoothstep(DF_CUT, 7.25, _e11))) * (1.0 + ((0.8 * step(0.5, fract((_e11 * 23.0)))) * float((cut_t > 0.0)))));
    float firing = (smoothstep(DF_CUT, DF_FIRE0_, _e11) * (1.0 - smoothstep(11.2, 12.5, _e11)));
    float fall_u = clamp(((_e11 - DF_FALL0_) / 13.0), 0.0, 1.0);
    float crash_t = (_e11 - DF_FALL1_);
    bool crashed = (crash_t > 0.0);
    float groan_1 = (smoothstep(DF_GROAN, DF_OPEN, _e11) * float((_e11 < DF_OPEN)));
    float bt = (_e11 - DF_OPEN);
    bool opened = (bt > 0.0);
    float left = clamp(((DF_LIFE - bt) / 1.6), 0.0, 1.0);
    float life = (opened ? (smoothstep(0.0, 0.6, bt) * pow(left, 0.4)) : 0.0);
    float ef_1 = (bt - DF_LIFE);
    float evap = ((ef_1 > 0.0) ? exp((-(ef_1) * 2.6)) : 0.0);
    float open = (opened ? exp((-(bt) * 9.0)) : 0.0);
    float _e151 = fvnoise(vec2((_e11 * 9.0), 3.0));
    float flick_4 = step(0.35, _e151);
    if ((cut_t > 0.0)) {
        boost_3 = (mix(0.2, 0.8, smoothstep(0.0, 0.9, cut_t)) * (1.0 - ((0.35 * firing) * step(0.7, fract(((_e11 - DF_FIRE0_) / DF_PERIOD))))));
    }
    if ((_e11 > 15.2)) {
        boost_3 = (0.45 * (0.3 + (0.7 * flick_4)));
    }
    if ((_e11 > DF_FALL0_)) {
        boost_3 = ((0.3 - (0.25 * fall_u)) * flick_4);
    }
    if (crashed) {
        boost_3 = 1.0;
    }
    if ((_e11 > DF_FALL0_)) {
        float _e201 = fvnoise(vec2((_e11 * 5.0), 9.0));
        eng_2 = (0.3 + ((2.2 * step(0.72, _e201)) * (1.0 - (0.6 * fall_u))));
    }
    if (crashed) {
        float _e222 = fvnoise(vec2((_e11 * 4.0), 2.0));
        eng_2 = (0.06 + (((groan_1 * (1.0 - groan_1)) * 3.0) * step(0.55, _e222)));
    }
    float lit_3 = (((cut_t > 0.0) ? (0.25 + (0.5 * firing)) : charge) * float((_e11 < DF_FALL0_)));
    float chase_on_2 = ((cut_t > 0.0) ? (firing * 0.8) : charge);
    base_3.ax = _e21.h0_;
    base_3.c = _e21.c;
    base_3.sd = vec2(-(_e21.h0_.y), _e21.h0_.x);
    base_3.y0_ = _e21.y0_;
    base_3.shift = 0.0;
    base_3.sx = 1.0;
    base_3.sz = 1.0;
    base_3.sy = 1.0;
    base_3.px = 0.0;
    MsFrame _e268 = base_3;
    MsFrame _e269 = ms_frame(_e268, _e11, mode_2, _e23);
    DfPose _e270 = df_from_ms(_e269, cam_9);
    P_13 = _e270;
    if ((_e11 >= DF_TURN0_)) {
        DfPose _e274 = df_pose(_e21, _e11, cam_9);
        P_13 = _e274;
    }
    vec3 Hw = vec3(_e21.ps.x, (_e21.by + DF_HOLE_H), _e21.ps.y);
    vec3 H_6 = (Hw - cam_9);
    float sw_3 = (clamp((bt / DF_SWALLOW), 0.0, 1.0) * float(opened));
    int kc = (opened ? int(floor(((930.0 * pow(sw_3, 1.8)) / 116.25))) : 0);
    if (crashed) {
        DfPose _e300 = P_13;
        vec3 _e301 = df_local(_e300, H_6);
        P_13.hl = _e301;
        P_13.crush = (((0.32 * groan_1) * groan_1) + (0.32 * float(opened)));
    }
    if (opened) {
        DfPose _e310 = P_13;
        DfPose _e311 = df_grip(_e310, sw_3, H_6);
        P_13 = _e311;
        P_13.eat = (120.0 * smoothstep(0.0, 1.0, bt));
        P_13.x0_ = (-370.0 + (116.25 * float(kc)));
    }
    if (present_2) {
        if (!(!(opened))) {
            local_123 = (kc < DF_SEC);
        } else {
            local_123 = true;
        }
        bool _e332 = local_123;
        local_122 = _e332;
    } else {
        local_122 = false;
    }
    bool wreck_on = local_122;
    float _e337 = base_3.y0_;
    vec3 focus_3 = (vec3(_e16.x, (_e337 - MS_FOCUS), _e16.z) - cam_9);
    vec3 _e343 = df_met_dir(_e21);
    vec3 _e349 = df_hover(_e21, DF_TURN1_, vec3(-380.0, 150.0, 0.0));
    vec3 Bw_1 = (_e349 - (_e343 * DF_LS));
    df_lay_t = _e11;
    df_lay_aim = _e349;
    df_lay_mv = _e343;
    bool loop_init_19 = true;
    while(true) {
        if (!loop_init_19) {
            int _e379 = j_5;
            j_5 = (_e379 + 1);
        }
        loop_init_19 = false;
        int _e359 = j_5;
        if ((_e359 < 6)) {
        } else {
            break;
        }
        {
            int _e362 = j_5;
            vec3 _e364 = df_hit_l(_e362, _e21.mz);
            int _e365 = j_5;
            vec3 _e372 = df_hover(_e21, DF_TURN1_, _e364);
            hits[_e365] = vec4(_e364.x, _e364.y, _e364.z, (DF_SPLIT + (length((_e372 - Bw_1)) / DF_MV)));
        }
    }
    vec3 c0w = vec3(_e21.c0_.x, _e21.by, _e21.c0_.y);
    float rsw = ((150.0 * max(crash_t, 0.0)) / (1.0 + (max(crash_t, 0.0) * 0.1)));
    vec4 _e401 = _group_0_binding_4_fs.sun;
    vec3 sun_4 = _e401.xyz;
    float day_6 = clamp(((sun_4.y * 2.5) + 0.35), 0.0, 1.0);
    vec4 _e411 = _group_0_binding_4_fs.sky_color;
    vec3 _e414 = srgb_to_linear(clamp(_e411.xyz, vec3(0.0), vec3(1.0)));
    vec3 haze_7 = ((_e414 * 0.95) + vec3(0.01, 0.015, 0.03));
    float _e422 = depth_at(uv_4);
    bool _e423 = is_sky(_e422);
    vec3 _e426 = world_offset(uv_4, (_e423 ? 0.5 : _e422));
    vec3 p0_2 = (cam_9 + _e426);
    if ((_e11 < 10.0)) {
        MsFrame _e434 = base_3;
        vec2 _e435 = ms_air(uv_4, cam_9, p0_2, _e423, stir_1, (ta_6 - _e35), wake_3, _e434, _e269, _e11, _e19, _e18);
        off_1 = _e435;
    }
    if (crashed) {
        local_124 = (crash_t < 7.0);
    } else {
        local_124 = false;
    }
    bool _e441 = local_124;
    if (_e441) {
        local_125 = !(_e423);
    } else {
        local_125 = false;
    }
    bool _e446 = local_125;
    if (_e446) {
        vec3 _e448 = project_rel((c0w - cam_9));
        float m_11 = ((exp(-(pow(((length((p0_2.xz - _e21.c0_)) - rsw) / 7.0), 2.0))) * exp((-(crash_t) * 0.35))) * (1.0 - smoothstep(30.0, 70.0, abs((p0_2.y - _e21.by)))));
        vec2 dir_5 = (uv_4 - _e448.xy);
        vec2 _e477 = off_1;
        off_1 = (_e477 + (((((dir_5 / vec2(max(length(dir_5), 0.0001))) * m_11) * 0.035) * _e18) * _e448.z));
    }
    vec3 _e490 = project_rel(H_6);
    float rs_now = (DF_RS * life);
    float sdist = length(((uv_4 - _e490.xy) * vec2(aspect, 1.0)));
    if ((_e490.z > 0.0)) {
        if (opened) {
            local_126 = (bt < 3.0);
        } else {
            local_126 = false;
        }
        bool _e509 = local_126;
        if (_e509) {
            gw = (exp(-(pow(((sdist - (bt * 2.0)) / 0.07), 2.0))) * exp((-(bt) * 1.6)));
            vec2 _e524 = off_1;
            float _e531 = gw;
            off_1 = (_e524 + (((((uv_4 - _e490.xy) / vec2(max(sdist, 0.0001))) * _e531) * 0.04) * _e18));
        }
        if (!((groan_1 > 0.0))) {
            local_127 = opened;
        } else {
            local_127 = true;
        }
        bool _e543 = local_127;
        if (_e543) {
            float rw = (opened ? rs_now : ((3.5 * groan_1) * groan_1));
            float p11_ = _group_0_binding_4_fs.projection[1][1];
            float b_21 = max((((length(H_6) * sdist) * 2.0) / p11_), 1.0);
            float fade_in = (opened ? (smoothstep(((LENS_R * rw) * 0.8), ((LENS_R * rw) * 1.4), b_21) * 0.6) : 1.0);
            float mag = (min(((rw * p11_) / b_21), (0.5 * sdist)) * fade_in);
            vec2 dv_2 = (((_e490.xy - uv_4) * vec2(aspect, 1.0)) / vec2(max(sdist, 0.0001)));
            vec2 _e588 = off_1;
            off_1 = (_e588 + (((dv_2 * mag) / vec2(aspect, 1.0)) * _e18));
            float m_12 = ((exp((-(sdist) / 0.08)) * groan_1) * groan_1);
            float _e608 = gnoise2_(((uv_4 * 90.0) + vec2(0.0, (_e11 * 3.0))));
            float _e616 = gnoise2_(((uv_4 * 90.0) + vec2(13.0, (_e11 * 2.6))));
            vec2 hw_3 = (vec2(_e608, _e616) - vec2(0.5));
            vec2 _e621 = off_1;
            off_1 = (_e621 + (((hw_3 * 0.003) * m_12) * _e18));
        }
    }
    vec2 _e627 = off_1;
    vec2 uv2_1 = clamp((uv_4 + _e627), vec2(0.002), vec2(0.998));
    float _e634 = depth_at(uv2_1);
    bool _e635 = is_sky(_e634);
    vec3 _e638 = world_offset(uv2_1, (_e635 ? 0.5 : _e634));
    float scene_len_5 = (!(_e635) ? length(_e638) : 1000000000.0);
    vec3 _e644 = world_offset(uv2_1, RAY_DEPTH);
    vec3 rd_13 = normalize(_e644);
    vec3 _e647 = world_offset(uv_4, RAY_DEPTH);
    vec3 rdb_1 = normalize(_e647);
    vec3 Pg = (cam_9 + _e638);
    if (!(_e635)) {
        local_128 = (abs(((Pg.y - CLOUD_Y) - 2.0)) < 6.0);
    } else {
        local_128 = false;
    }
    bool cloud = local_128;
    float _e668 = gw;
    float ca_1 = ((((open * 0.02) + (evap * 0.015)) + (_e668 * 0.03)) * _e18);
    vec2 ca_dir = ((uv2_1 - _e490.xy) * ca_1);
    vec4 _e680 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((uv2_1 + ca_dir))), 0.0);
    vec4 _e685 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv2_1)), 0.0);
    vec4 _e691 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((uv2_1 - ca_dir))), 0.0);
    vec3 _e694 = srgb_to_linear(vec3(_e680.x, _e685.y, _e691.z));
    col_1 = _e694;
    float land = (smoothstep(_e35, (_e35 + 0.3), ta_6) * (1.0 - smoothstep(28.0, DF_FALL1_, _e11)));
    float dust_env = (smoothstep(DF_FALL1_, 35.0, _e11) * (1.0 - smoothstep(50.0, DF_END, _e11)));
    float sky_env_2 = (smoothstep(39.5, 42.5, _e11) * (1.0 - smoothstep(56.0, 62.0, _e11)));
    float met_env = (smoothstep(4.5, DF_SPLIT, _e11) * float((_e11 < DF_SPLIT)));
    float dim_3 = clamp((1.0 - ((((((0.12 * stir_1) + (0.14 * land)) + ((0.18 * charge) * charge)) + (0.3 * dust_env)) + (0.45 * sky_env_2)) * _e18)), 0.25, 1.0);
    vec3 _e751 = col_1;
    col_1 = ((_e751 * dim_3) * mix(vec3(1.0), vec3(1.1, 0.9, 0.75), ((dust_env * 0.7) * _e18)));
    vec3 _e764 = col_1;
    col_1 = (_e764 * (vec3(1.0) + ((((vec3(1.4, 0.75, 0.3) * met_env) * met_env) * 0.4) * _e18)));
    float st = (_e11 - DF_SPLIT);
    flash = (vec3(0.5, 0.4, 0.28) * ((st > 0.0) ? exp((-(st) * 2.5)) : 0.0));
    bool loop_init_20 = true;
    while(true) {
        if (!loop_init_20) {
            int _e821 = j_6;
            j_6 = (_e821 + 1);
        }
        loop_init_20 = false;
        int _e796 = j_6;
        if ((_e796 < 6)) {
        } else {
            break;
        }
        {
            int _e799 = j_6;
            float _e802 = hits[_e799].w;
            float dt_2 = (_e11 - _e802);
            vec3 _e804 = flash;
            flash = (_e804 + (vec3(1.4, 0.7, 0.3) * ((dt_2 > 0.0) ? (exp((-(dt_2) * 3.0)) * 0.5) : 0.0)));
        }
    }
    vec3 _e824 = flash;
    flash = ((_e824 + (vec3(1.5, 1.0, 0.6) * (crashed ? exp((-(crash_t) * 1.5)) : 0.0))) + (vec3(1.2, 1.0, 1.8) * (open + evap)));
    vec3 _e844 = col_1;
    vec3 _e845 = flash;
    col_1 = (_e844 * (vec3(1.0) + ((_e845 * 0.6) * _e18)));
    if (_e635) {
        float grad = pow((1.0 - uv2_1.y), 1.5);
        float _e880 = gfbm2_((((rd_13.xz / vec2(max(rd_13.y, 0.05))) * 1.5) + vec2((_e11 * 0.04), 0.0)));
        vec3 dusty = (vec3(0.2, 0.13, 0.08) + ((vec3(0.25, 0.14, 0.07) * grad) * (0.6 + (0.6 * _e880))));
        vec3 _e887 = col_1;
        col_1 = mix(_e887, (dusty * (0.35 + (0.65 * day_6))), ((dust_env * 0.55) * _e18));
        vec3 _e897 = col_1;
        vec3 _e898 = bh_sky(rd_13, _e19);
        col_1 = mix(_e897, _e898, (sky_env_2 * 0.65));
        vec3 _e904 = df_met_head(_e349, _e343, min(_e11, DF_SPLIT));
        float tow_1 = max(dot(rd_13, normalize((_e904 - cam_9))), 0.0);
        vec3 _e910 = col_1;
        col_1 = (_e910 + ((((vec3(1.6, 0.75, 0.25) * pow(tow_1, 14.0)) * met_env) * 1.4) * _e18));
    }
    if (!(_e635)) {
        local_129 = present_2;
    } else {
        local_129 = false;
    }
    bool _e927 = local_129;
    if (_e927) {
        local_130 = (_e11 < 31.0);
    } else {
        local_130 = false;
    }
    bool _e933 = local_130;
    if (_e933) {
        vec3 ls = ((sun_4.y > 0.0) ? normalize(vec3(sun_4.x, max(sun_4.y, 0.6), sun_4.z)) : vec3(0.0, 1.0, 0.0));
        DfPose _e949 = P_13;
        vec3 _e950 = df_local(_e949, _e638);
        vec3 _e952 = P_13.a;
        vec3 _e955 = P_13.u;
        vec3 _e958 = P_13.d;
        vec3 lv = vec3(dot(ls, _e952), dot(ls, _e955), dot(ls, _e958));
        if ((_e950.y < 0.0)) {
            DfPose _e964 = P_13;
            float _e968 = P_13.s.y;
            vec3 _e978 = df_plan(_e964, (_e950 + (lv * (((28.0 * _e968) - _e950.y) / max(lv.y, 0.2)))));
            float pen = (4.0 + (max(-(_e950.y), 0.0) * 0.012));
            vec3 _e987 = col_1;
            float _e991 = ms_tier(_e978.xy, 2);
            col_1 = (_e987 * (1.0 - ((((1.0 - smoothstep(-(pen), pen, (_e991 + _e978.z))) * ((0.6 * day_6) + 0.15)) * land) * _e18)));
        }
    }
    if (!(_e635)) {
        float dy_1 = (Pg.y - _e21.by);
        float on_ground = (1.0 - smoothstep(25.0, 40.0, dy_1));
        float r_24 = length((Pg.xz - _e16.xz));
        if (!((charge > 0.0))) {
            if ((cut_t > 0.0)) {
                local_132 = (cut_t < 0.8);
            } else {
                local_132 = false;
            }
            bool _e1035 = local_132;
            local_131 = _e1035;
        } else {
            local_131 = true;
        }
        bool _e1037 = local_131;
        if (_e1037) {
            float ch = ((cut_t > 0.0) ? 1.0 : charge);
            float conv = mix(60.0, 5.0, pow(ch, 1.5));
            float gl = ((((exp((-(r_24) / 14.0)) * ch) * ch) * 1.4) + ((exp(-(pow(((r_24 - conv) / 1.2), 2.0))) * ch) * 1.6));
            vec3 _e1066 = add_3;
            vec3 _e1071 = ship_tint(vec3(0.3, 1.8, 0.45));
            add_3 = (_e1066 + ((((_e1071 * gl) * on_ground) * ((cut_t > 0.0) ? exp((-(cut_t) * 7.0)) : 1.0)) * _e18));
        }
        vec3 dustc = ((vec3(0.34, 0.28, 0.21) * (0.3 + (0.7 * day_6))) * dim_3);
        float pw_1 = (_e11 - 27.6);
        if ((pw_1 > 0.0)) {
            local_133 = (pw_1 < 9.0);
        } else {
            local_133 = false;
        }
        bool _e1104 = local_133;
        if (_e1104) {
            DfPose _e1105 = P_13;
            DfPose _e1106 = P_13;
            vec3 _e1107 = df_local(_e1106, _e638);
            vec3 _e1108 = df_plan(_e1105, _e1107);
            float _e1111 = ms_outline(_e1108.xy, 0.0);
            float front_3 = ((pw_1 * 75.0) - 30.0);
            float _e1123 = gfbm2_(((Pg.xz * 0.025) + vec2((_e11 * 0.5), _e19)));
            float surge_1 = ((((1.0 - smoothstep((front_3 - 50.0), (front_3 + 15.0), _e1111)) * (0.45 + (0.9 * _e1123))) * (1.0 - smoothstep(4.0, 9.0, pw_1))) * on_ground);
            vec3 _e1143 = col_1;
            col_1 = mix(_e1143, (dustc * (0.7 + (0.5 * _e1123))), ((clamp(surge_1, 0.0, 1.0) * 0.75) * _e18));
        }
        if (crashed) {
            float rc_2 = length((Pg.xz - _e21.c0_));
            float _e1167 = gfbm2_(((Pg.xz * 0.018) + vec2((_e11 * 0.15), (_e19 + 3.0))));
            vec3 _e1168 = add_3;
            add_3 = (_e1168 + (((((vec3(1.3, 1.0, 0.7) * exp(-(pow(((rc_2 - rsw) / 6.0), 2.0)))) * exp((-(crash_t) * 0.4))) * on_ground) * 2.0) * _e18));
            float behind = ((smoothstep((rsw + 6.0), (rsw - 70.0), rc_2) * exp((-(crash_t) * 0.04))) * on_ground);
            vec3 _e1202 = col_1;
            col_1 = mix(_e1202, (dustc * (0.5 + (0.9 * _e1167))), ((behind * (0.35 + (0.35 * _e1167))) * _e18));
            float _e1215 = df_gouge_heat(_e21, Pg, _e11);
            if ((_e1215 > 0.01)) {
                float _e1226 = gfbm2_(((Pg.xz * 0.14) + vec2((Pg.y * 0.3), _e19)));
                float veins = exp(-(pow(((_e1226 - 0.5) / 0.07), 2.0)));
                float molten = mix((veins * 0.9), 1.0, (_e1215 * _e1215));
                vec3 _e1240 = add_3;
                vec3 _e1247 = lava_ramp(((_e1215 * molten) * (0.8 + (0.4 * _e1226))));
                add_3 = (_e1240 + (((_e1247 * smoothstep(0.03, 0.25, (_e1215 * molten))) * 2.2) * _e18));
                vec3 _e1257 = col_1;
                col_1 = (_e1257 * (1.0 - ((0.5 * smoothstep(0.0, 0.3, _e1215)) * (1.0 - molten))));
            }
        }
        if (opened) {
            local_134 = (ef_1 < 5.0);
        } else {
            local_134 = false;
        }
        bool _e1274 = local_134;
        if (_e1274) {
            vec2 dxg = (Pg.xz - _e21.ps);
            float rh = length(dxg);
            float ang_9 = atan(dxg.y, dxg.x);
            float lr = log(max(rh, 0.5));
            float near_y = (on_ground / (1.0 + ((dy_1 * dy_1) / 200.0)));
            float rw_1 = (bt * 65.0);
            vec3 _e1293 = add_3;
            add_3 = (_e1293 + (((((vec3(1.1, 0.7, 1.8) * exp(-(pow(((rh - rw_1) / 3.5), 2.0)))) * exp((-(bt) * 0.5))) * near_y) * 4.0) * _e18));
            vec3 _e1316 = col_1;
            col_1 = (_e1316 * (1.0 - (((exp(-(pow((((rh - rw_1) + 7.0) / 5.0), 2.0))) * exp((-(bt) * 0.5))) * near_y) * 0.6)));
            float arms = ((pow((0.5 + (0.5 * cos(((4.0 * (ang_9 - (lr * 2.6))) + (_e11 * 3.0))))), 6.0) * smoothstep(80.0, 95.0, rh)) * (1.0 - smoothstep(140.0, 160.0, rh)));
            vec3 _e1362 = add_3;
            add_3 = (_e1362 + (((((vec3(0.6, 0.2, 1.1) * arms) * life) * near_y) * 0.5) * _e18));
            float sa_2 = (ang_9 - (lr * 1.2));
            float _e1389 = gfbm2_(((vec2(cos(sa_2), sin(sa_2)) * 9.0) + vec2(((lr * 2.0) + (_e11 * 0.9)), _e19)));
            vec3 _e1390 = add_3;
            add_3 = (_e1390 + (((((((vec3(0.5, 0.15, 0.9) * smoothstep(0.55, 0.8, _e1389)) * smoothstep(20.0, 40.0, rh)) * (1.0 - smoothstep(110.0, 170.0, rh))) * life) * near_y) * 0.6) * _e18));
            vec3 lh = (H_6 - _e638);
            vec3 _e1416 = col_1;
            vec3 _e1417 = col_1;
            col_1 = (_e1416 + ((((((_e1417 * vec3(1.8, 0.85, 0.4)) * life) * 9000.0) / vec3((dot(lh, lh) + 4000.0))) * _e18) / vec3(max(dim_3, 0.25))));
        }
    }
    dhit.kind = -1;
    DfPose _e1442 = P_13;
    dP = _e1442;
    vec4 _e1450 = wing_dirs();
    vec3 nd_2 = normalize((vec3(0.0, 1.0, 0.0) + (0.32 * vec3(_e1450.x, 0.0, _e1450.y))));
    vec3 e1_2 = vec3(_e1450.z, 0.0, _e1450.w);
    vec3 e2_2 = cross(nd_2, e1_2);
    float rs_4 = ((DF_RS * life) * ((1.0 + (0.15 * exp((-(bt) * 5.0)))) + (0.03 * sin((_e11 * 5.0)))));
    float gulp = (exp(-(pow((((bt - DF_SWALLOW) - 2.625) / 0.4), 2.0))) * float(opened));
    float disk_env_1 = ((((smoothstep(0.0, 0.4, bt) * pow(left, 0.5)) * float(opened)) * (0.2 + (0.8 * smoothstep(0.05, 0.85, sw_3)))) * (1.0 + (0.8 * gulp)));
    float hot_3 = ((((1.0 + (1.6 * (1.0 - left))) + (2.2 * exp((-(max(bt, 0.0)) * 2.0)))) + (0.8 * sw_3)) + (2.0 * gulp));
    df_best.kind = -1;
    DfPose _e1547 = P_13;
    df_bestP = _e1547;
    int df_n = (wreck_on ? (arriving ? 12 : 1) : 0);
    float _e1556 = ign(in_1.position.xy);
    float df_jit = (arriving ? _e1556 : 0.0);
    if (arriving) {
        local_135 = (_e23 == 0);
    } else {
        local_135 = false;
    }
    bool df_film = local_135;
    float df_tfilm = (MS_ARRIVE + (floor((ta_6 / MS_SHUTTER)) * MS_SHUTTER));
    if (opened) {
        local_136 = (bt < DF_LIFE);
    } else {
        local_136 = false;
    }
    bool _e1582 = local_136;
    int df_secs = (_e1582 ? 4 : 0);
    hb_1.kind = -1;
    bool loop_init_21 = true;
    while(true) {
        if (!loop_init_21) {
            int _e2251 = j_7;
            j_7 = (_e2251 + 1);
        }
        loop_init_21 = false;
        int _e1597 = j_7;
        if ((_e1597 <= ((df_n + df_secs) + 1))) {
        } else {
            break;
        }
        {
            t_go = false;
            DfPose _e1604 = P_13;
            t_P = _e1604;
            t_ro = vec3(0.0);
            t_rd = rd_13;
            ts_3 = 0.0;
            DfPose _e1612 = P_13;
            Pi = _e1612;
            kx = 0;
            t_k = 0.0;
            dur_1 = 0.0;
            DfPose _e1620 = P_13;
            Pk = _e1620;
            C = vec3(0.0);
            int _e1625 = j_7;
            if ((_e1625 < df_n)) {
                int _e1627 = j_7;
                float fr_3 = ((float(_e1627) + df_jit) / float(df_n));
                ts_3 = (df_film ? (df_tfilm + (0.02085 * fr_3)) : (_e11 - (arriving ? (MS_SHUTTER * fr_3) : 0.0)));
                float _e1641 = ts_3;
                if ((_e1641 < MS_ARRIVE)) {
                    continue;
                }
                if (arriving) {
                    MsFrame _e1644 = base_3;
                    float _e1645 = ts_3;
                    MsFrame _e1646 = ms_frame(_e1644, _e1645, mode_2, _e23);
                    DfPose _e1647 = df_from_ms(_e1646, cam_9);
                    Pi = _e1647;
                }
                DfPose _e1648 = Pi;
                t_P = _e1648;
                t_go = true;
            } else {
                int _e1650 = j_7;
                if ((_e1650 == df_n)) {
                    if (wreck_on) {
                        local_137 = arriving;
                    } else {
                        local_137 = false;
                    }
                    bool _e1655 = local_137;
                    if (_e1655) {
                        float _e1656 = df_cover;
                        float a_31 = (_e1656 / float(df_n));
                        vec3 _e1659 = col_1;
                        vec3 _e1663 = df_acc;
                        col_1 = ((_e1659 * (1.0 - a_31)) + (_e1663 / vec3(float(df_n))));
                        vec3 _e1668 = add_3;
                        add_3 = (_e1668 * (1.0 - a_31));
                        float _e1672 = ship_t_2;
                        ship_t_2 = ((a_31 > 0.5) ? _e1672 : 1000000000.0);
                    }
                    float _e1678 = ship_t_2;
                    df_best.t = min(_e1678, scene_len_5);
                    continue;
                } else {
                    int _e1680 = j_7;
                    if ((_e1680 <= (df_n + df_secs))) {
                        int _e1683 = j_7;
                        kx = (kc - (_e1683 - df_n));
                        int _e1686 = kx;
                        if ((_e1686 < 0)) {
                            continue;
                        }
                        int _e1690 = kx;
                        t_k = (DF_SWALLOW * pow((float((_e1690 + 1)) / 8.0), 0.5555556));
                        int _e1699 = kx;
                        dur_1 = (2.6 - ((0.5 * float(_e1699)) / 7.0));
                        DfPose _e1707 = P_13;
                        int _e1708 = kx;
                        float _e1709 = t_k;
                        float _e1711 = dur_1;
                        DfPose _e1712 = df_section(_e1707, _e1708, (bt - _e1709), _e1711, H_6, nd_2, rs_4);
                        Pk = _e1712;
                        float _e1714 = Pk.pull;
                        if ((_e1714 >= 1.0)) {
                            continue;
                        }
                        DfPose _e1717 = Pk;
                        float _e1719 = Pk.px;
                        float _e1722 = Pk.s.y;
                        vec3 _e1727 = df_world(_e1717, vec3(_e1719, (75.0 * _e1722), 0.0));
                        C = _e1727;
                        DfPose _e1728 = Pk;
                        float _e1730 = Pk.px;
                        float _e1732 = Pk.x1_;
                        float _e1734 = Pk.x0_;
                        float _e1740 = Pk.s.x;
                        float _e1745 = Pk.s.y;
                        vec3 _e1750 = df_world(_e1728, vec3((_e1730 + ((0.5 * (_e1732 - _e1734)) * _e1740)), (75.0 * _e1745), 0.0));
                        float tc_2 = dot(_e1750, rd_13);
                        if ((tc_2 > -300.0)) {
                            float _e1763 = Pk.s.z;
                            float _e1768 = Pk.s.x;
                            local_138 = (length((_e1750 - (rd_13 * max(tc_2, 0.0)))) < (((300.0 * _e1763) + (60.0 * _e1768)) + 80.0));
                        } else {
                            local_138 = false;
                        }
                        bool _e1776 = local_138;
                        if (_e1776) {
                            DfPose _e1777 = Pk;
                            t_P = _e1777;
                            t_go = true;
                        }
                    } else {
                        int _e1780 = df_best.kind;
                        if ((_e1780 >= 0)) {
                            MsHit _e1783 = df_best;
                            dhit = _e1783;
                            DfPose _e1784 = df_bestP;
                            dP = _e1784;
                            dvis = 1.0;
                            dover = false;
                            dsec = true;
                            float _e1789 = df_best.t;
                            ship_t_2 = _e1789;
                        }
                        if (wreck_on) {
                            local_139 = !(arriving);
                        } else {
                            local_139 = false;
                        }
                        bool _e1794 = local_139;
                        if (_e1794) {
                            local_140 = present_2;
                        } else {
                            local_140 = false;
                        }
                        bool _e1798 = local_140;
                        if (_e1798) {
                            DfPose _e1799 = P_13;
                            float _e1800 = ship_t_2;
                            float _e1804 = boost_3;
                            DfRig _e1805 = df_rig(_e1799, rd_13, min(_e1800, (_e635 ? 1000000000.0 : scene_len_5)), _e11, _e1804, haze_7, day_6, sun_4);
                            df_rg = _e1805;
                            df_rgon = true;
                            float _e1807 = ship_t_2;
                            float _e1809 = df_rg.t;
                            float _e1811 = df_rg.w;
                            ship_t_2 = ((_e1811 > 0.5) ? _e1809 : _e1807);
                        }
                        if ((rs_4 > 0.02)) {
                            float _e1819 = ship_t_2;
                            local_141 = (_e1819 > (dot(H_6, rd_13) - ((LENS_R * rs_4) * 0.5)));
                        } else {
                            local_141 = false;
                        }
                        bool _e1828 = local_141;
                        if (_e1828) {
                            BhLens _e1829 = bh_lens(H_6, rs_4, rd_13, uv2_1, scene_len_5, _e635, nd_2, e1_2, e2_2, disk_env_1, hot_3, _e19, _e11, sky_env_2, dim_3);
                            df_L = _e1829;
                            df_Lon = true;
                            bool _e1832 = df_L.on;
                            if (_e1832) {
                                bool _e1836 = df_L.captured;
                                local_142 = !(_e1836);
                            } else {
                                local_142 = false;
                            }
                            bool _e1839 = local_142;
                            if (_e1839) {
                                bool _e1843 = df_L.hit;
                                local_143 = !(_e1843);
                            } else {
                                local_143 = false;
                            }
                            bool _e1846 = local_143;
                            if (_e1846) {
                                float _e1850 = df_L.w;
                                local_144 = (_e1850 > 0.01);
                            } else {
                                local_144 = false;
                            }
                            bool _e1854 = local_144;
                            if (_e1854) {
                                local_145 = wreck_on;
                            } else {
                                local_145 = false;
                            }
                            bool _e1858 = local_145;
                            if (_e1858) {
                                vec3 _e1860 = df_L.p;
                                t_ro = _e1860;
                                vec3 _e1862 = df_L.v;
                                t_rd = _e1862;
                                t_go = true;
                            }
                        }
                    }
                }
            }
            hit_5 = MsHit(0.0, vec2(0.0), 0.0, 0);
            hit_5.kind = -1;
            bool _e1868 = t_go;
            if (_e1868) {
                DfPose _e1869 = t_P;
                vec3 _e1870 = t_ro;
                vec3 _e1871 = t_rd;
                MsHit _e1872 = df_trace(_e1869, _e1870, _e1871);
                hit_5 = _e1872;
            }
            int _e1873 = j_7;
            if ((_e1873 < df_n)) {
                int _e1876 = hit_5.kind;
                if ((_e1876 < 0)) {
                    continue;
                }
                if (cloud) {
                    local_146 = (cam_9.y > 200.0);
                } else {
                    local_146 = false;
                }
                bool over = local_146;
                if (!(_e635)) {
                    float _e1893 = hit_5.t;
                    local_147 = (_e1893 < scene_len_5);
                } else {
                    local_147 = true;
                }
                bool _e1896 = local_147;
                if (!(_e1896)) {
                    local_148 = over;
                } else {
                    local_148 = true;
                }
                bool _e1901 = local_148;
                float _e1905 = hit_5.t;
                float vis_6 = ((_e1901 ? 1.0 : (cloud ? 0.3 : 0.0)) * (1.0 - smoothstep(4000.0, 20000.0, _e1905)));
                if ((vis_6 > 0.0)) {
                    local_149 = !(arriving);
                } else {
                    local_149 = false;
                }
                bool _e1918 = local_149;
                if (_e1918) {
                    MsHit _e1919 = hit_5;
                    dhit = _e1919;
                    dvis = vis_6;
                    dover = over;
                    float _e1921 = hit_5.t;
                    ship_t_2 = _e1921;
                } else {
                    if ((vis_6 > 0.0)) {
                        f0_1 = MsFrame(vec2(0.0), vec2(0.0), vec2(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
                        f0_1.ax = vec2(1.0, 0.0);
                        f0_1.sd = vec2(0.0, 1.0);
                        vec3 _e1935 = Pi.a;
                        vec3 _e1938 = Pi.u;
                        vec3 _e1941 = Pi.d;
                        vec3 vl = vec3(dot(rd_13, _e1935), dot(rd_13, _e1938), dot(rd_13, _e1941));
                        vec3 _e1945 = Pi.a;
                        vec3 _e1948 = Pi.u;
                        vec3 _e1951 = Pi.d;
                        vec3 fl_3 = vec3(dot(focus_3, _e1945), dot(focus_3, _e1948), dot(focus_3, _e1951));
                        vec3 _e1955 = Pi.a;
                        vec3 _e1958 = Pi.u;
                        vec3 _e1961 = Pi.d;
                        vec3 sl_5 = vec3(dot(sun_4, _e1955), dot(sun_4, _e1958), dot(sun_4, _e1961));
                        MsHit _e1964 = hit_5;
                        MsFrame _e1965 = f0_1;
                        float _e1966 = ts_3;
                        float _e1969 = ts_3;
                        float _e1973 = eng_2;
                        vec3 _e1974 = ms_hull(_e1964, _e1965, vl, _e1966, lit_3, chase_on_2, core_env_1, 0.0, fl_3, haze_7, day_6, sl_5, 3.0, ((_e1969 - MS_ARRIVE) - _e35), _e1973);
                        hc = _e1974;
                        if (over) {
                            float _e1979 = hit_5.t;
                            local_150 = (_e1979 > scene_len_5);
                        } else {
                            local_150 = false;
                        }
                        bool _e1982 = local_150;
                        if (_e1982) {
                            vec3 _e1983 = hc;
                            vec3 _e1984 = col_1;
                            float _e1985 = luminance(_e1984);
                            hc = mix(_e1983, vec3(_e1985), 0.3);
                        }
                        a_13 = vis_6;
                        if ((_e23 == 2)) {
                            local_151 = arriving;
                        } else {
                            local_151 = false;
                        }
                        bool _e1995 = local_151;
                        if (_e1995) {
                            float _e1998 = Pi.s.x;
                            float _e2001 = Pi.s.y;
                            float w_15 = clamp(((max(_e1998, _e2001) - 1.0) / 8.0), 0.0, 1.0);
                            float _e2010 = hit_5.q.y;
                            float _e2014 = hit_5.q.x;
                            float _e2015 = ms_half_w(_e2014);
                            float az = (abs(_e2010) / max(_e2015, 1.0));
                            float _e2043 = hit_5.q.x;
                            float smear = ((((exp(-(pow((az / 0.05), 2.0))) * 2.0) + (pow((0.5 + (0.5 * cos((az * 40.0)))), 12.0) * 0.6)) + 0.15) * (0.4 + (0.6 * clamp(((_e2043 + MS_HL) / 1120.0), 0.0, 1.0))));
                            a_13 = (vis_6 * (1.0 - (0.9 * w_15)));
                            vec3 _e2059 = hc;
                            vec3 _e2069 = ship_tint(vec3(1.2, 2.6, 1.5));
                            hc = ((_e2059 * (1.0 - (0.9 * w_15))) + ((_e2069 * smear) * w_15));
                        }
                        vec3 _e2073 = df_acc;
                        vec3 _e2074 = hc;
                        df_acc = (_e2073 + (_e2074 * vis_6));
                        float _e2077 = df_cover;
                        float _e2078 = a_13;
                        df_cover = (_e2077 + _e2078);
                        float _e2080 = ship_t_2;
                        float _e2082 = hit_5.t;
                        ship_t_2 = min(_e2080, _e2082);
                    }
                }
            } else {
                int _e2084 = j_7;
                if ((_e2084 <= (df_n + df_secs))) {
                    int _e2088 = hit_5.kind;
                    if ((_e2088 >= 0)) {
                        float _e2094 = hit_5.t;
                        float _e2096 = df_best.t;
                        local_152 = (_e2094 < _e2096);
                    } else {
                        local_152 = false;
                    }
                    bool _e2099 = local_152;
                    if (_e2099) {
                        MsHit _e2100 = hit_5;
                        df_best = _e2100;
                        DfPose _e2101 = Pk;
                        df_bestP = _e2101;
                    }
                    DfPose _e2102 = P_13;
                    float _e2104 = Pk.px;
                    vec3 _e2108 = df_world(_e2102, vec3(_e2104, 75.0, 0.0));
                    float _e2109 = t_k;
                    DfPose _e2115 = P_13;
                    float _e2117 = Pk.x1_;
                    vec3 _e2121 = df_world(_e2115, vec3(_e2117, 75.0, 0.0));
                    float _e2130 = dur_1;
                    float sp = ((max(((bt - _e2109) - 0.3), 0.0) * pow((length((_e2121 - H_6)) / length((_e2108 - H_6))), 0.6)) / (1.25 * _e2130));
                    int _e2134 = kx;
                    float _e2135 = df_sec_spin(_e2134);
                    vec3 _e2136 = df_fall_pt(_e2108, H_6, nd_2, sp, _e2135);
                    vec3 _e2137 = C;
                    vec3 _e2138 = ray_seg(rd_13, _e2137, _e2136);
                    float w_16 = max((25.0 + (50.0 * _e2138.z)), (_e2138.y * 0.002));
                    if ((_e2138.x < (w_16 * 2.0))) {
                        float _e2156 = df_best.t;
                        local_153 = (_e2138.y < min(scene_len_5, _e2156));
                    } else {
                        local_153 = false;
                    }
                    bool _e2160 = local_153;
                    if (_e2160) {
                        local_154 = (length(((rd_13 * _e2138.y) - H_6)) > rs_4);
                    } else {
                        local_154 = false;
                    }
                    bool _e2169 = local_154;
                    if (_e2169) {
                        int _e2180 = kx;
                        float _e2184 = gfbm2_(vec2(((_e2138.z * 5.0) - (bt * 2.0)), (((_e2138.x / w_16) * 2.0) + float(_e2180))));
                        float _e2203 = Pk.pull;
                        float dens_2 = ((((exp(-(pow((_e2138.x / w_16), 2.0))) * (0.25 + (0.7 * _e2184))) * (1.0 - _e2138.z)) * 0.6) * clamp((1.0 - _e2203), 0.0, 1.0));
                        float ai = clamp(dens_2, 0.0, 1.0);
                        vec3 _e2215 = lava_ramp(0.6);
                        vec3 _e2216 = C;
                        vec3 _e2231 = bh_redshift(length(((rd_13 * _e2138.y) - H_6)), rs_4);
                        vec3 ci_1 = (((vec3(0.13, 0.1, 0.09) * dim_3) + ((_e2215 * exp((-(length((_e2216 - H_6))) / 120.0))) * 0.8)) * _e2231);
                        float _e2233 = dust_a;
                        float _e2235 = dust_a;
                        float na = ((_e2233 + ai) - (_e2235 * ai));
                        vec3 _e2238 = dust_c;
                        float _e2239 = dust_a;
                        dust_c = ((((_e2238 * _e2239) * (1.0 - ai)) + (ci_1 * ai)) / vec3(max(na, 0.0001)));
                        dust_a = na;
                    }
                } else {
                    MsHit _e2250 = hit_5;
                    hb_1 = _e2250;
                }
            }
        }
    }
    int _e2261 = dhit.kind;
    s_4 = ((_e2261 < 0) ? 1 : 0);
    bool loop_init_22 = true;
    while(true) {
        if (!loop_init_22) {
            int _e2376 = s_4;
            s_4 = (_e2376 + 1);
        }
        loop_init_22 = false;
        int _e2268 = s_4;
        int _e2270 = hb_1.kind;
        if ((_e2268 < ((_e2270 >= 0) ? 2 : 1))) {
        } else {
            break;
        }
        {
            MsHit _e2277 = dhit;
            sh = _e2277;
            DfPose _e2279 = dP;
            sP = _e2279;
            srd = rd_13;
            float _e2283 = dhit.t;
            sX = (rd_13 * _e2283);
            bool _e2286 = dsec;
            s_lit = (_e2286 ? 0.0 : lit_3);
            bool _e2290 = dsec;
            s_chase = (_e2290 ? 0.0 : chase_on_2);
            bool _e2294 = dsec;
            s_core = (_e2294 ? 0.0 : core_env_1);
            float _e2298 = boost_3;
            bool _e2299 = dsec;
            s_boost = (_e2299 ? 0.0 : _e2298);
            bool _e2306 = dsec;
            s_wake = (_e2306 ? 9.0 : ((_e11 - MS_ARRIVE) - _e35));
            float _e2310 = eng_2;
            bool _e2311 = dsec;
            s_eng = (_e2311 ? 0.0 : _e2310);
            bool _e2315 = dsec;
            s_groan = (_e2315 ? 0.0 : groan_1);
            int _e2319 = s_4;
            if ((_e2319 == 1)) {
                MsHit _e2322 = hb_1;
                sh = _e2322;
                DfPose _e2323 = P_13;
                sP = _e2323;
                vec3 _e2325 = df_L.v;
                srd = _e2325;
                vec3 _e2327 = df_L.p;
                vec3 _e2329 = df_L.v;
                float _e2331 = hb_1.t;
                sX = (_e2327 + (_e2329 * _e2331));
                s_lit = 0.0;
                s_chase = 0.0;
                s_core = 0.0;
                s_boost = 0.0;
                s_wake = 9.0;
                s_eng = 0.0;
                s_groan = 0.0;
            }
            MsHit _e2341 = sh;
            DfPose _e2342 = sP;
            vec3 _e2343 = srd;
            vec3 _e2344 = sX;
            float _e2345 = s_lit;
            float _e2346 = s_chase;
            float _e2347 = s_core;
            float _e2348 = s_boost;
            float _e2349 = s_wake;
            float _e2350 = s_eng;
            float _e2351 = s_groan;
            float _e2354 = hits[0].w;
            float _e2357 = hits[1].w;
            float _e2360 = hits[2].w;
            float _e2364 = hits[3].w;
            float _e2367 = hits[4].w;
            float _e2370 = hits[5].w;
            vec3 _e2372 = df_shade(_e2341, _e2342, _e21, _e2343, _e2344, _e11, _e2345, _e2346, _e2347, focus_3, haze_7, day_6, sun_4, _e2348, _e2349, _e2350, _e2351, vec3(_e2354, _e2357, _e2360), vec3(_e2364, _e2367, _e2370));
            int _e2373 = s_4;
            if ((_e2373 == 0)) {
                hc_w = _e2372;
            } else {
                hc_l = _e2372;
            }
        }
    }
    int _e2380 = dhit.kind;
    if ((_e2380 >= 0)) {
        vec3 _e2383 = hc_w;
        hc_1 = _e2383;
        bool _e2385 = dover;
        if (_e2385) {
            float _e2389 = dhit.t;
            local_155 = (_e2389 > scene_len_5);
        } else {
            local_155 = false;
        }
        bool _e2392 = local_155;
        if (_e2392) {
            vec3 _e2393 = hc_1;
            vec3 _e2394 = col_1;
            float _e2395 = luminance(_e2394);
            hc_1 = mix(_e2393, vec3(_e2395), 0.3);
        }
        vec3 _e2399 = col_1;
        vec3 _e2400 = hc_1;
        float _e2401 = dvis;
        col_1 = mix(_e2399, _e2400, _e2401);
        vec3 _e2403 = add_3;
        float _e2404 = dvis;
        add_3 = (_e2403 * (1.0 - _e2404));
    }
    float _e2408 = dust_a;
    if ((_e2408 > 0.0)) {
        vec3 _e2411 = col_1;
        vec3 _e2412 = dust_c;
        float _e2413 = dust_a;
        col_1 = mix(_e2411, _e2412, _e2413);
    }
    bool _e2415 = df_rgon;
    if (_e2415) {
        vec3 _e2416 = col_1;
        vec3 _e2418 = df_rg.c;
        float _e2420 = df_rg.w;
        col_1 = mix(_e2416, _e2418, _e2420);
        vec3 _e2422 = add_3;
        float _e2424 = df_rg.w;
        vec3 _e2429 = df_rg.glow;
        add_3 = ((_e2422 * (1.0 - _e2424)) + (_e2429 * _e18));
    }
    bool _e2434 = df_Lon;
    if (_e2434) {
        BhLens L_1 = df_L;
        if (L_1.on) {
            vec3 _e2437 = col_1;
            bent_1 = mix(_e2437, L_1.bent, smoothstep(0.0, 0.25, L_1.w));
            int _e2446 = hb_1.kind;
            if ((_e2446 >= 0)) {
                vec3 _e2449 = col_1;
                vec3 _e2450 = hc_l;
                bent_1 = mix(_e2449, (_e2450 * dim_3), smoothstep(0.0, 0.25, L_1.w));
            }
            vec3 _e2457 = bent_1;
            col_1 = ((_e2457 * L_1.trans) + (L_1.acc * _e18));
            swallowed = L_1.captured;
            vec3 _e2464 = add_3;
            add_3 = ((_e2464 * L_1.trans) + (((((vec3(2.6, 1.7, 1.0) * exp(-(pow(((L_1.rmin - 1.52) / 0.05), 2.0)))) * disk_env_1) * (L_1.captured ? 0.0 : 1.0)) * 1.4) * _e18));
        }
    }
    float _e2491 = ship_t_2;
    float scene_lh = min(scene_len_5, _e2491);
    if (_e635) {
        float _e2495 = ship_t_2;
        local_156 = (_e2495 > 100000000.0);
    } else {
        local_156 = false;
    }
    bool sky_h = local_156;
    if ((_e11 < 4.0)) {
        vec3 _e2502 = add_3;
        MsFrame _e2503 = base_3;
        vec3 _e2504 = ms_arrival_fx(_e269, _e2503, cam_9, rd_13, sky_h, scene_lh, ta_6, mode_2, _e23, arriving, present_2, _e18);
        add_3 = (_e2502 + _e2504);
    }
    if ((_e11 > T_FIRE)) {
        local_157 = (_e11 < 7.4);
    } else {
        local_157 = false;
    }
    bool _e2513 = local_157;
    if (_e2513) {
        vec3 _e2514 = add_3;
        float _e2515 = ship_t_2;
        vec3 _e2516 = ms_charge_fx(_e269, cam_9, rdb_1, focus_3, _e635, scene_len_5, _e2515, conv_env_1, core_env_1, present_2, _e11, _e18);
        add_3 = (_e2514 + _e2516);
    }
    if ((_e11 > DF_FIRE0_)) {
        local_158 = (_e11 < 12.599999);
    } else {
        local_158 = false;
    }
    bool _e2525 = local_158;
    if (_e2525) {
        bool loop_init_23 = true;
        while(true) {
            if (!loop_init_23) {
                int _e2848 = i_21;
                i_21 = (_e2848 + 1);
            }
            loop_init_23 = false;
            int _e2528 = i_21;
            if ((_e2528 < 12)) {
            } else {
                break;
            }
            {
                int _e2531 = i_21;
                vec2 _e2532 = df_bat_c(_e2531);
                vec3 _e2537 = df_hover(_e21, _e11, vec3(_e2532.x, 157.5, _e2532.y));
                vec3 _e2539 = df_met_head(_e349, _e343, _e11);
                vec3 _e2541 = ray_seg(rd_13, (_e2537 - cam_9), (_e2539 - cam_9));
                if ((_e2541.x > (300.0 + (_e2541.y * 0.02)))) {
                    continue;
                }
                int _e2549 = i_21;
                float ph_2 = (fract((float(_e2549) * 0.618034)) * DF_PERIOD);
                float n0_ = floor((((_e11 - DF_FIRE0_) - ph_2) / DF_PERIOD));
                j_8 = 0;
                bool loop_init_24 = true;
                while(true) {
                    if (!loop_init_24) {
                        int _e2845 = j_8;
                        j_8 = (_e2845 + 1);
                    }
                    loop_init_24 = false;
                    int _e2564 = j_8;
                    if ((_e2564 < 2)) {
                    } else {
                        break;
                    }
                    {
                        int _e2569 = j_8;
                        float tf_3 = ((DF_FIRE0_ + ph_2) + ((n0_ - float(_e2569)) * DF_PERIOD));
                        float a_32 = (_e11 - tf_3);
                        if (!((tf_3 < DF_FIRE0_))) {
                            local_159 = (tf_3 > DF_FIRE1_);
                        } else {
                            local_159 = true;
                        }
                        bool _e2584 = local_159;
                        if (!(_e2584)) {
                            local_160 = (a_32 < 0.0);
                        } else {
                            local_160 = true;
                        }
                        bool _e2591 = local_160;
                        if (!(_e2591)) {
                            local_161 = (a_32 > 1.75);
                        } else {
                            local_161 = true;
                        }
                        bool _e2598 = local_161;
                        if (_e2598) {
                            continue;
                        }
                        df_lay();
                        int _e2600 = i_21;
                        vec2 ae_2 = df_aims[_e2600];
                        vec2 fw_2 = vec2(cos(ae_2.x), sin(ae_2.x));
                        int _e2608 = j_8;
                        float sgn_1 = ((fract(((n0_ - float(_e2608)) * 0.5)) < 0.25) ? 1.0 : -1.0);
                        vec2 mz_1 = (((vec2(_e2532.x, _e2532.y) + (fw_2 * 8.4)) + ((fw_2 * cos(ae_2.y)) * DF_BARREL)) + ((vec2(-(fw_2.y), fw_2.x) * 3.0) * sgn_1));
                        vec3 _e2648 = df_hover(_e21, tf_3, vec3(mz_1.x, (157.5 + (sin(ae_2.y) * DF_BARREL)), mz_1.y));
                        vec3 M = (_e2648 - cam_9);
                        vec3 _e2652 = df_met_head(_e349, _e343, (tf_3 + DF_BOLT));
                        int _e2654 = i_21;
                        float _e2657 = fh21_(vec2(float(_e2654), tf_3));
                        int _e2660 = i_21;
                        float _e2663 = fh21_(vec2(tf_3, float(_e2660)));
                        vec3 Tg = ((_e2652 - cam_9) + ((vec3((_e2657 - 0.5), (_e2663 - 0.5), 0.0) * DF_MR) * 1.2));
                        float u_29 = (a_32 / DF_BOLT);
                        if ((u_29 < 1.0)) {
                            vec3 _e2683 = ray_seg(rd_13, mix(M, Tg, u_29), mix(M, Tg, max((u_29 - 0.05), 0.0)));
                            float w_17 = max(1.4, (_e2683.y * 0.0012));
                            if (!(sky_h)) {
                                local_162 = (_e2683.y > scene_lh);
                            } else {
                                local_162 = false;
                            }
                            bool _e2695 = local_162;
                            if (!(_e2695)) {
                                float _e2700 = ship_t_2;
                                local_163 = (_e2683.y > (_e2700 + 2.0));
                            } else {
                                local_163 = true;
                            }
                            bool _e2705 = local_163;
                            float vis_7 = (_e2705 ? 0.0 : 1.0);
                            vec3 _e2709 = add_3;
                            vec3 _e2737 = ship_tint(((vec3(2.4, 6.0, 2.8) * exp(-(pow((_e2683.x / (w_17 * 0.6)), 2.0)))) + (vec3(0.15, 1.5, 0.35) * exp(-(pow((_e2683.x / (w_17 * 3.0)), 2.0))))));
                            add_3 = (_e2709 + (((_e2737 * (1.4 / w_17)) * vis_7) * _e18));
                        }
                        float fl_m = exp((-(a_32) * 14.0));
                        float fl_h = ((a_32 > DF_BOLT) ? exp((-((a_32 - DF_BOLT)) * 9.0)) : 0.0);
                        e_1 = 0;
                        bool loop_init_25 = true;
                        while(true) {
                            if (!loop_init_25) {
                                int _e2842 = e_1;
                                e_1 = (_e2842 + 1);
                            }
                            loop_init_25 = false;
                            int _e2760 = e_1;
                            if ((_e2760 < 2)) {
                            } else {
                                break;
                            }
                            {
                                int _e2763 = e_1;
                                vec3 pnt = ((_e2763 == 0) ? M : Tg);
                                int _e2767 = e_1;
                                float s_15 = ((_e2767 == 0) ? fl_m : fl_h);
                                float tp_2 = dot(pnt, rd_13);
                                if ((s_15 > 0.01)) {
                                    local_164 = (tp_2 > 0.0);
                                } else {
                                    local_164 = false;
                                }
                                bool _e2779 = local_164;
                                if (_e2779) {
                                    float dp_2 = (length((pnt - (rd_13 * tp_2))) / tp_2);
                                    DfPose _e2784 = P_13;
                                    bool _e2785 = df_blocks(_e2784, pnt);
                                    if (!(sky_h)) {
                                        local_165 = (tp_2 > scene_lh);
                                    } else {
                                        local_165 = false;
                                    }
                                    bool _e2791 = local_165;
                                    if (!(_e2791)) {
                                        local_166 = _e2785;
                                    } else {
                                        local_166 = true;
                                    }
                                    bool _e2796 = local_166;
                                    float _e2800 = ship_t_2;
                                    if (!((tp_2 > _e2800))) {
                                        if (_e2785) {
                                            float _e2807 = ship_t_2;
                                            local_168 = (_e2807 < 100000000.0);
                                        } else {
                                            local_168 = false;
                                        }
                                        bool _e2811 = local_168;
                                        local_167 = _e2811;
                                    } else {
                                        local_167 = true;
                                    }
                                    bool _e2813 = local_167;
                                    float hid = (_e2813 ? 0.0 : (_e2796 ? 0.08 : 1.0));
                                    vec3 _e2816 = add_3;
                                    vec3 _e2821 = ship_tint(vec3(1.6, 4.0, 1.8));
                                    add_3 = (_e2816 + ((((_e2821 * s_15) * ((exp(-(pow((dp_2 / 0.0025), 2.0))) * 3.0) + (exp((-(dp_2) / 0.01)) * 0.4))) * hid) * _e18));
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if ((_e11 > DF_MET0_)) {
        local_169 = (_e11 < 36.0);
    } else {
        local_169 = false;
    }
    bool _e2858 = local_169;
    if (_e2858) {
        bool split = (_e11 >= DF_SPLIT);
        bool loop_init_26 = true;
        while(true) {
            if (!loop_init_26) {
                int _e2976 = j_9;
                j_9 = (_e2976 + 1);
            }
            loop_init_26 = false;
            int _e2863 = j_9;
            if ((_e2863 < (split ? 6 : 0))) {
            } else {
                break;
            }
            {
                vec3 _e2868 = df_met_head(_e349, _e343, _e11);
                head_1 = (_e2868 - cam_9);
                u_10 = -(_e343);
                rr_3 = DF_MR;
                ln = (DF_MV * (min(_e11, DF_SPLIT) - DF_MET0_));
                age0_1 = 0.0;
                heat_2 = smoothstep(DF_MET0_, 9.0, _e11);
                int _e2888 = j_9;
                if ((_e2888 == -1)) {
                    local_170 = split;
                } else {
                    local_170 = false;
                }
                bool _e2894 = local_170;
                if (_e2894) {
                    head_1 = (Bw_1 - cam_9);
                    rr_3 = -34.0;
                    age0_1 = st;
                    heat_2 = 1.0;
                }
                int _e2898 = j_9;
                if ((_e2898 >= 0)) {
                    int _e2902 = j_9;
                    vec4 _e2904 = hits[_e2902];
                    vec3 _e2906 = df_hover(_e21, DF_TURN1_, _e2904.xyz);
                    int _e2907 = j_9;
                    float _e2910 = hits[_e2907].w;
                    float fl_4 = (_e2910 - DF_SPLIT);
                    float uu = min((st / fl_4), 1.0);
                    age0_1 = max((st - fl_4), 0.0);
                    head_1 = (mix(Bw_1, _e2906, uu) - cam_9);
                    u_10 = normalize((Bw_1 - _e2906));
                    rr_3 = ((uu < 1.0) ? DF_FR : -11.0);
                    ln = (length((_e2906 - Bw_1)) * uu);
                    float _e2931 = age0_1;
                    heat_2 = (1.0 - smoothstep(0.0, 12.0, _e2931));
                }
                int _e2940 = j_9;
                if ((_e2940 == -1)) {
                    local_171 = !(split);
                } else {
                    local_171 = false;
                }
                bool _e2947 = local_171;
                float seen_1 = (_e2947 ? smoothstep(DF_MET0_, 3.5, _e11) : 1.0);
                float _e2950 = heat_2;
                if (!((_e2950 > 0.0))) {
                    int _e2956 = j_9;
                    if ((_e2956 == -1)) {
                        local_173 = !(split);
                    } else {
                        local_173 = false;
                    }
                    bool _e2963 = local_173;
                    local_172 = _e2963;
                } else {
                    local_172 = true;
                }
                bool _e2965 = local_172;
                if (_e2965) {
                    vec3 _e2966 = head_1;
                    vec3 _e2967 = u_10;
                    float _e2968 = rr_3;
                    float _e2969 = ln;
                    float _e2970 = age0_1;
                    float _e2971 = heat_2;
                    float _e2972 = ship_t_2;
                    int _e2973 = j_9;
                    df_rock(col_1, add_3, rd_13, _e2966, _e2967, _e2968, _e2969, _e2970, _e2971, seen_1, scene_lh, sky_h, _e2972, dim_3, (_e19 + float(_e2973)), _e18);
                }
            }
        }
    }
    if ((st > 0.0)) {
        local_174 = (st < 24.0);
    } else {
        local_174 = false;
    }
    bool _e2986 = local_174;
    if (_e2986) {
        vec3 Bc = ((Bw_1 - cam_9) + (vec3(6.0, 2.0, 2.0) * st));
        float tcb = dot(Bc, rd_13);
        if ((tcb > 0.0)) {
            float db = length((Bc - (rd_13 * tcb)));
            DfPose _e3000 = P_13;
            bool _e3001 = df_blocks(_e3000, Bc);
            if (!(sky_h)) {
                local_175 = (tcb > scene_lh);
            } else {
                local_175 = false;
            }
            bool _e3011 = local_175;
            float _e3014 = ship_t_2;
            if (!((tcb > _e3014))) {
                if (_e3001) {
                    float _e3021 = ship_t_2;
                    local_177 = (_e3021 < 100000000.0);
                } else {
                    local_177 = false;
                }
                bool _e3025 = local_177;
                local_176 = _e3025;
            } else {
                local_176 = true;
            }
            bool _e3027 = local_176;
            float visb = (_e3027 ? 0.0 : (_e3011 ? (!(_e3001) ? 0.08 : 0.0) : 1.0));
            float Rf = ((85.0 * (1.0 - exp((-(st) * 3.0)))) + 8.0);
            float fire_1 = (exp(-(pow((db / Rf), 2.0))) * exp((-(st) * 1.7)));
            vec3 _e3050 = add_3;
            vec3 _e3055 = lava_ramp((0.45 + (fire_1 * 0.6)));
            add_3 = (_e3050 + (((((_e3055 * fire_1) * 4.0) + ((vec3(2.0, 1.6, 1.2) / vec3((1.0 + pow((db / (Rf * 2.5)), 2.0)))) * exp((-(st) * 3.0)))) * visb) * _e18));
            float Rs = (70.0 + (st * 7.0));
            if ((db < (Rs * 2.0))) {
                local_178 = (visb > 0.5);
            } else {
                local_178 = false;
            }
            bool _e3093 = local_178;
            if (_e3093) {
                vec3 pq = (((rd_13 * tcb) - Bc) / vec3(Rs));
                float _e3115 = gfbm2_(((vec2((pq.x + (pq.y * 0.7)), (pq.z - (pq.y * 0.6))) * 2.0) + vec2((st * 0.08), _e19)));
                float sd_1 = (((exp(-(pow((db / Rs), 2.0))) * (0.3 + (0.9 * _e3115))) * smoothstep(0.2, 1.2, st)) * (1.0 - smoothstep(8.0, 24.0, st)));
                vec3 _e3136 = col_1;
                vec3 _e3148 = lava_ramp(0.5);
                col_1 = mix(_e3136, (((vec3(0.22, 0.2, 0.19) * dim_3) * (0.6 + (0.6 * _e3115))) + ((_e3148 * exp((-(st) * 1.2))) * 0.4)), clamp((sd_1 * 0.85), 0.0, 1.0));
            }
        }
    }
    bool loop_init_27 = true;
    while(true) {
        if (!loop_init_27) {
            int _e3305 = j_10;
            j_10 = (_e3305 + 1);
        }
        loop_init_27 = false;
        int _e3163 = j_10;
        if ((_e3163 < 6)) {
        } else {
            break;
        }
        {
            int _e3166 = j_10;
            float _e3169 = hits[_e3166].w;
            float dt_3 = (_e11 - _e3169);
            if ((dt_3 > 0.0)) {
                local_179 = (dt_3 < 5.0);
            } else {
                local_179 = false;
            }
            bool _e3178 = local_179;
            if (_e3178) {
                local_180 = (_e11 < 18.0);
            } else {
                local_180 = false;
            }
            bool _e3184 = local_180;
            if (_e3184) {
                int _e3186 = j_10;
                vec4 _e3188 = hits[_e3186];
                vec3 _e3190 = df_hover(_e21, DF_TURN1_, _e3188.xyz);
                vec3 T = (_e3190 - cam_9);
                float Rf_1 = ((60.0 * (1.0 - exp((-(dt_3) * 3.5)))) + 4.0);
                vec3 C_2 = (T + vec3(0.0, ((Rf_1 * 0.5) + (dt_3 * 10.0)), 0.0));
                float tc_3 = dot(C_2, rd_13);
                if ((tc_3 > 0.0)) {
                    float dc_2 = length((C_2 - (rd_13 * tc_3)));
                    DfPose _e3217 = P_13;
                    bool _e3218 = df_blocks(_e3217, C_2);
                    if (!(sky_h)) {
                        local_181 = (tc_3 > scene_lh);
                    } else {
                        local_181 = false;
                    }
                    bool _e3228 = local_181;
                    float _e3234 = ship_t_2;
                    if (!(((tc_3 - (Rf_1 * 0.5)) > _e3234))) {
                        if (_e3218) {
                            float _e3241 = ship_t_2;
                            local_183 = (_e3241 < 100000000.0);
                        } else {
                            local_183 = false;
                        }
                        bool _e3245 = local_183;
                        local_182 = _e3245;
                    } else {
                        local_182 = true;
                    }
                    bool _e3247 = local_182;
                    float visf = (_e3247 ? 0.0 : (_e3228 ? (!(_e3218) ? 0.1 : 0.0) : 1.0));
                    int _e3254 = j_10;
                    float _e3258 = gfbm2_(vec2((dc_2 * 0.05), ((dt_3 * 2.0) + float(_e3254))));
                    float fire_2 = (exp(-(pow((dc_2 / (Rf_1 * (0.75 + (0.4 * _e3258)))), 2.0))) * exp((-(dt_3) * 0.9)));
                    vec3 _e3274 = add_3;
                    vec3 _e3279 = lava_ramp((0.5 + (0.5 * fire_2)));
                    add_3 = (_e3274 + (((((_e3279 * fire_2) * 4.0) + ((vec3(1.5, 0.8, 0.35) / vec3((1.0 + pow((dc_2 / (Rf_1 * 3.0)), 2.0)))) * exp((-(dt_3) * 2.5)))) * visf) * _e18));
                }
            }
        }
    }
    if ((_e11 > 15.5)) {
        local_184 = (_e11 < 32.0);
    } else {
        local_184 = false;
    }
    bool _e3315 = local_184;
    if (_e3315) {
        bool loop_init_28 = true;
        while(true) {
            if (!loop_init_28) {
                int _e3690 = i_22;
                i_22 = (_e3690 + 1);
            }
            loop_init_28 = false;
            int _e3318 = i_22;
            if ((_e3318 < DF_CHUNKS)) {
            } else {
                break;
            }
            {
                int _e3322 = i_22;
                float _e3325 = mh(uint(_e3322), su, 31u);
                float tb_5 = (15.599999 + (1.8 * _e3325));
                float a_33 = (_e11 - tb_5);
                if ((a_33 <= 0.0)) {
                    continue;
                }
                int _e3332 = i_22;
                float side_3 = ((_e3332 < 5) ? 1.0 : -1.0);
                int _e3338 = i_22;
                float x_13 = (-500.0 + (80.0 * float((_e3338 % 5))));
                vec2 _e3346 = df_heading(_e21, tb_5);
                vec2 nn = (vec2(-(_e3346.y), _e3346.x) * side_3);
                if ((dot(nn, _e21.ax) < -0.25)) {
                    continue;
                }
                int _e3356 = i_22;
                float _e3359 = mh(uint(_e3356), su, 32u);
                float vh = (22.0 + (14.0 * _e3359));
                int _e3364 = i_22;
                float _e3367 = mh(uint(_e3364), su, 33u);
                float vy = (8.0 + (10.0 * _e3367));
                float _e3372 = ms_half_w(x_13);
                vec3 _e3378 = df_hover(_e21, tb_5, vec3(x_13, 150.0, (side_3 * (_e3372 - 2.0))));
                vec3 p0_3 = (_e3378 - cam_9);
                float tl_1 = ((vy + sqrt(((vy * vy) + (32.0 * ((p0_3.y + cam_9.y) - _e21.by))))) / DF_G);
                vec3 pos_2 = (p0_3 + vec3(((nn.x * vh) * a_33), ((vy * a_33) - ((8.0 * a_33) * a_33)), ((nn.y * vh) * a_33)));
                if ((a_33 < tl_1)) {
                    float a1_ = max((a_33 - 1.6), 0.0);
                    vec3 tail = (p0_3 + vec3(((nn.x * vh) * a1_), ((vy * a1_) - ((8.0 * a1_) * a1_)), ((nn.y * vh) * a1_)));
                    vec3 _e3424 = ray_seg(rd_13, pos_2, tail);
                    if (!(sky_h)) {
                        local_185 = (_e3424.y > scene_lh);
                    } else {
                        local_185 = false;
                    }
                    bool _e3431 = local_185;
                    if (!(_e3431)) {
                        float _e3436 = ship_t_2;
                        local_186 = (_e3424.y > _e3436);
                    } else {
                        local_186 = true;
                    }
                    bool _e3439 = local_186;
                    float vis_8 = (_e3439 ? 0.0 : 1.0);
                    float w_18 = max((8.0 + (14.0 * _e3424.z)), (_e3424.y * 0.003));
                    if ((_e3424.x > ((w_18 * 3.0) + 10.0))) {
                        continue;
                    }
                    if ((vis_8 > 0.0)) {
                        int _e3466 = i_22;
                        float _e3470 = gfbm2_(vec2(((_e3424.z * 6.0) - a_33), ((_e3424.x / w_18) + float(_e3466))));
                        vec3 _e3471 = col_1;
                        col_1 = mix(_e3471, ((vec3(0.09, 0.085, 0.08) * dim_3) * (0.6 + (0.7 * _e3470))), (clamp(((exp(-(pow((_e3424.x / w_18), 2.0))) * (0.3 + (0.7 * _e3470))) * (8.0 / w_18)), 0.0, 1.0) * vis_8));
                        vec3 _e3499 = add_3;
                        vec3 _e3505 = lava_ramp((0.7 - (_e3424.z * 0.5)));
                        add_3 = (_e3499 + ((((((_e3505 * exp(-(pow((_e3424.x / (w_18 * 0.3)), 2.0)))) * (1.0 - _e3424.z)) * (1.0 - _e3424.z)) * (8.0 / w_18)) * vis_8) * _e18));
                    }
                    int _e3533 = i_22;
                    float _e3537 = fh21_(vec2(float(_e3533), 1.0));
                    int _e3538 = i_22;
                    float _e3542 = fh21_(vec2(float(_e3538), 2.0));
                    int _e3549 = i_22;
                    float _e3553 = fh21_(vec2(float(_e3549), 3.0));
                    vec4 _e3557 = df_box(pos_2, rd_13, vec3(14.0, 6.0, 10.0), normalize((vec3(_e3537, 0.5, _e3542) - vec3(0.3))), (a_33 * (1.0 + _e3553)));
                    if ((_e3557.x > 0.0)) {
                        float _e3564 = ship_t_2;
                        local_187 = (_e3557.x < min(scene_lh, _e3564));
                    } else {
                        local_187 = false;
                    }
                    bool _e3568 = local_187;
                    if (_e3568) {
                        float lam = (0.2 + ((0.8 * max(dot(_e3557.yzw, sun_4), 0.0)) * day_6));
                        vec3 _e3585 = lava_ramp(0.6);
                        col_1 = (((vec3(0.06, 0.065, 0.07) * lam) * dim_3) + ((_e3585 * max(dot(_e3557.yzw, -(normalize(vec3(nn.x, 0.0, nn.y)))), 0.0)) * 1.2));
                    }
                } else {
                    if (((a_33 - tl_1) < 3.0)) {
                        float ga = (a_33 - tl_1);
                        vec3 C_3 = (p0_3 + vec3(((nn.x * vh) * tl_1), 0.0, ((nn.y * vh) * tl_1)));
                        vec3 Cg = vec3(C_3.x, (((_e21.by - cam_9.y) + 4.0) + (ga * 4.0)), C_3.z);
                        float tc_4 = dot(Cg, rd_13);
                        if ((tc_4 > 0.0)) {
                            float dc_3 = length((Cg - (rd_13 * tc_4)));
                            float Rf_2 = (7.0 + (6.0 * (1.0 - exp((-(ga) * 4.0)))));
                            float visf_1 = (!(sky_h) ? smoothstep((tc_4 - Rf_2), tc_4, scene_lh) : 1.0);
                            vec3 _e3645 = add_3;
                            vec3 _e3647 = lava_ramp(0.6);
                            add_3 = (_e3645 + (((((_e3647 * exp(-(pow((dc_3 / Rf_2), 2.0)))) * exp((-(ga) * 2.2))) * 3.0) * visf_1) * _e18));
                            vec3 _e3664 = col_1;
                            col_1 = mix(_e3664, (vec3(0.28, 0.23, 0.18) * dim_3), ((((exp(-(pow((dc_3 / (Rf_2 * 1.6)), 2.0))) * smoothstep(0.1, 0.6, ga)) * (1.0 - (ga / 3.0))) * 0.7) * visf_1));
                        }
                    }
                }
            }
        }
    }
    float _e3695 = hits[0].w;
    if ((_e11 > (_e3695 - 0.5))) {
        local_188 = (_e11 < 60.0);
    } else {
        local_188 = false;
    }
    bool _e3704 = local_188;
    if (_e3704) {
        float tm = (0.5 * (DF_FALL0_ + min(_e11, 32.6)));
        DfPose _e3715 = df_pose(_e21, ((_e11 > DF_FALL0_) ? tm : DF_FALL0_), cam_9);
        float fade = (1.0 - smoothstep(DF_OPEN, 60.0, _e11));
        float burning = (1.0 - smoothstep(DF_OPEN, 41.5, _e11));
        vec3 wind = vec3(4.0, 0.0, 1.5);
        bool loop_init_29 = true;
        while(true) {
            if (!loop_init_29) {
                int _e4054 = j_11;
                j_11 = (_e4054 + 1);
            }
            loop_init_29 = false;
            int _e3732 = j_11;
            if ((_e3732 < 6)) {
            } else {
                break;
            }
            {
                int _e3735 = j_11;
                float tj = hits[_e3735].w;
                if ((_e11 < tj)) {
                    continue;
                }
                int _e3740 = j_11;
                vec4 _e3742 = hits[_e3740];
                vec3 l_10 = (_e3742.xyz + vec3(0.0, 6.0, 0.0));
                vec3 _e3750 = df_hover(_e21, DF_TURN1_, l_10);
                vec3 Wh = (_e3750 - cam_9);
                DfPose _e3752 = P_13;
                vec3 _e3753 = df_world(_e3752, l_10);
                vec3 Wn = ((_e11 > DF_FALL0_) ? _e3753 : Wh);
                vec3 _e3757 = df_world(_e3715, l_10);
                vec3 Wm = ((_e11 > DF_FALL0_) ? _e3757 : Wh);
                float up_5 = (20.0 * (min(_e11, 21.0) - tj));
                bq = vec3(1000000000.0, 0.0, 0.0);
                bage = 0.0;
                bw = 1.0;
                blen = 1.0;
                bp = vec3(0.0);
                sgm = 0;
                bool loop_init_30 = true;
                while(true) {
                    if (!loop_init_30) {
                        int _e3885 = sgm;
                        sgm = (_e3885 + 1);
                    }
                    loop_init_30 = false;
                    int _e3782 = sgm;
                    if ((_e3782 < 3)) {
                    } else {
                        break;
                    }
                    {
                        a_14 = (Wh + ((wind * (_e11 - tj)) * 0.5));
                        b_8 = ((Wh + vec3(0.0, up_5, 0.0)) + (wind * (_e11 - tj)));
                        age_a = max((_e11 - DF_FALL0_), 0.0);
                        age_b = (_e11 - tj);
                        int _e3806 = sgm;
                        if ((_e3806 == 1)) {
                            a_14 = Wn;
                            b_8 = (Wm + (wind * (_e11 - tm)));
                            age_a = 0.0;
                            age_b = (_e11 - tm);
                        } else {
                            int _e3814 = sgm;
                            if ((_e3814 == 2)) {
                                a_14 = (Wm + (wind * (_e11 - tm)));
                                b_8 = (Wh + (wind * (_e11 - DF_FALL0_)));
                                age_a = (_e11 - tm);
                                age_b = (_e11 - DF_FALL0_);
                            }
                        }
                        int _e3827 = sgm;
                        if ((_e3827 > 0)) {
                            local_189 = (_e11 <= DF_FALL0_);
                        } else {
                            local_189 = false;
                        }
                        bool _e3835 = local_189;
                        if (_e3835) {
                            continue;
                        }
                        vec3 _e3836 = a_14;
                        vec3 _e3837 = b_8;
                        vec3 _e3838 = ray_seg(rd_13, _e3836, _e3837);
                        float _e3839 = age_a;
                        float _e3840 = age_b;
                        float age_5 = mix(_e3839, _e3840, _e3838.z);
                        int _e3847 = j_11;
                        float w_19 = ((14.0 + (5.0 * age_5)) + (6.0 * float((_e3847 % 2))));
                        float _e3861 = bq.x;
                        float _e3862 = bw;
                        float _e3864 = bq.y;
                        if (((_e3838.x / max(w_19, (_e3838.y * 0.0015))) < (_e3861 / max(_e3862, (_e3864 * 0.0015))))) {
                            bq = _e3838;
                            bage = age_5;
                            bw = w_19;
                            vec3 _e3870 = b_8;
                            vec3 _e3871 = a_14;
                            int _e3876 = sgm;
                            blen = ((length((_e3870 - _e3871)) * _e3838.z) + (float(_e3876) * 400.0));
                            vec3 _e3881 = a_14;
                            vec3 _e3882 = b_8;
                            bp = mix(_e3881, _e3882, _e3838.z);
                        }
                    }
                }
                float _e3888 = bw;
                float _e3890 = bq.y;
                float wp = max(_e3888, (_e3890 * 0.0015));
                float _e3899 = bq.y;
                float _e3907 = bq.y;
                float _e3908 = ship_t_2;
                vis = ((!(sky_h) ? (1.0 - smoothstep((scene_lh - 2.0), (scene_lh + 2.0), _e3899)) : 1.0) * ((_e3907 > (_e3908 + 4.0)) ? 0.0 : 1.0));
                float _e3918 = bq.x;
                if ((_e3918 < (wp * 2.5))) {
                    float _e3924 = vis;
                    local_190 = (_e3924 > 0.0);
                } else {
                    local_190 = false;
                }
                bool _e3928 = local_190;
                if (_e3928) {
                    float _e3931 = ship_t_2;
                    local_191 = (_e3931 < 100000000.0);
                } else {
                    local_191 = false;
                }
                bool _e3935 = local_191;
                if (_e3935) {
                    float _e3936 = vis;
                    DfPose _e3937 = P_13;
                    vec3 _e3938 = bp;
                    bool _e3939 = df_blocks(_e3937, _e3938);
                    vis = (_e3939 ? 0.0 : _e3936);
                }
                float _e3943 = bq.x;
                if ((_e3943 < (wp * 2.5))) {
                    float _e3949 = vis;
                    local_192 = (_e3949 > 0.0);
                } else {
                    local_192 = false;
                }
                bool _e3953 = local_192;
                if (_e3953) {
                    float _e3954 = blen;
                    float _e3961 = bq.x;
                    int _e3965 = j_11;
                    float _e3971 = gfbm2_(vec2(((_e3954 * 0.03) - (_e11 * 0.15)), (((_e3961 / wp) * 1.5) + (float(_e3965) * 5.0))));
                    float _e3973 = bq.x;
                    float _e3979 = bw;
                    float _e3987 = bage;
                    float dens_3 = (((((exp(-(pow((_e3973 / wp), 2.0))) * (_e3979 / wp)) * (0.35 + (0.9 * _e3971))) * exp((-(_e3987) / 40.0))) * fade) * 1.1);
                    float _e3996 = bage;
                    float _e4002 = bq.x;
                    float fire_3 = ((exp((-(_e3996) * 1.5)) * exp(-(pow((_e4002 / (wp * 0.5)), 2.0)))) * burning);
                    vec3 _e4012 = col_1;
                    vec3 _e4024 = lava_ramp(0.55);
                    float _e4030 = vis;
                    col_1 = mix(_e4012, (((vec3(0.1, 0.095, 0.09) * dim_3) * (0.55 + (0.6 * _e3971))) + ((_e4024 * fire_3) * 0.8)), (clamp(dens_3, 0.0, 1.0) * _e4030));
                    vec3 _e4033 = add_3;
                    float _e4035 = vis;
                    vec3 _e4046 = lava_ramp((0.6 + (0.3 * _e3971)));
                    float _e4050 = vis;
                    add_3 = ((_e4033 * (1.0 - ((clamp(dens_3, 0.0, 1.0) * _e4035) * 0.7))) + ((((_e4046 * fire_3) * 1.5) * _e4050) * _e18));
                }
            }
        }
    }
    if (crashed) {
        local_193 = (crash_t < 6.0);
    } else {
        local_193 = false;
    }
    bool _e4062 = local_193;
    if (_e4062) {
        vec3 C_4 = ((c0w - cam_9) + vec3(0.0, (20.0 + (crash_t * 12.0)), 0.0));
        float tc_5 = dot(C_4, rd_13);
        if ((tc_5 > 0.0)) {
            float dc_4 = length((C_4 - (rd_13 * tc_5)));
            float Rf_3 = ((160.0 * (1.0 - exp((-(crash_t) * 3.5)))) + 14.0);
            float _e4113 = gfbm2_(vec2((atan(dot(((rd_13 * tc_5) - C_4), vec3(0.0, 1.0, 0.0)), dot(((rd_13 * tc_5) - C_4), vec3(rd_13.z, 0.0, -(rd_13.x)))) * 1.5), (((dc_4 / Rf_3) * 2.0) - (crash_t * 2.0))));
            float fire_4 = (exp(-(pow((dc_4 / (Rf_3 * (0.7 + (0.5 * _e4113)))), 2.0))) * exp((-(crash_t) * 0.7)));
            float _e4145 = ship_t_2;
            float visf_2 = ((!(sky_h) ? smoothstep((tc_5 - (Rf_3 * 1.2)), (tc_5 - (Rf_3 * 0.2)), scene_lh) : 1.0) * smoothstep((tc_5 - (Rf_3 * 0.25)), (tc_5 + (Rf_3 * 0.1)), _e4145));
            vec3 _e4148 = add_3;
            vec3 _e4153 = lava_ramp((0.45 + (0.55 * fire_4)));
            add_3 = (_e4148 + (((((_e4153 * fire_4) * 4.0) + ((vec3(1.6, 0.9, 0.4) / vec3((1.0 + pow((dc_4 / (Rf_3 * 2.5)), 2.0)))) * exp((-(crash_t) * 1.8)))) * visf_2) * _e18));
        }
    }
    if ((_e11 > DF_FALL0_)) {
        local_194 = (_e11 < 37.0);
    } else {
        local_194 = false;
    }
    bool _e4186 = local_194;
    if (_e4186) {
        local_195 = wreck_on;
    } else {
        local_195 = false;
    }
    bool _e4190 = local_195;
    if (_e4190) {
        bool loop_init_31 = true;
        while(true) {
            if (!loop_init_31) {
                int _e4420 = j_12;
                j_12 = (_e4420 + 1);
            }
            loop_init_31 = false;
            int _e4193 = j_12;
            if ((_e4193 < 14)) {
            } else {
                break;
            }
            {
                int _e4196 = j_12;
                float fj = float(_e4196);
                float _e4206 = fh21_(vec2(fj, 4.0));
                tb_1 = ((30.05 + (0.2 * (fj - 2.0))) + (0.1 * _e4206));
                int _e4217 = j_12;
                l_6 = vec3((-520.0 + (85.0 * (fj - 2.0))), (((_e4217 % 2) == 1) ? 145.0 : 30.0), 0.0);
                int _e4228 = j_12;
                if ((_e4228 < 2)) {
                    tb_1 = (17.05 + (3.2 * fj));
                    l_6 = vec3((-330.0 + (120.0 * fj)), 90.0, 0.0);
                }
                float _e4242 = tb_1;
                float a_34 = (_e11 - _e4242);
                if (!((a_34 <= 0.0))) {
                    local_196 = (a_34 > 4.0);
                } else {
                    local_196 = true;
                }
                bool _e4252 = local_196;
                if (_e4252) {
                    continue;
                }
                int _e4253 = j_12;
                float big_2 = ((_e4253 < 2) ? 1.6 : 1.0);
                float Rf_4 = (((55.0 * (1.0 - exp((-(a_34) * 3.2)))) + 6.0) * big_2);
                float _e4273 = fh21_(vec2(fj, 8.0));
                float _e4280 = l_6.x;
                float _e4281 = ms_half_w(_e4280);
                l_6.z = (((_e4273 < 0.5) ? 1.0 : -1.0) * (_e4281 + (Rf_4 * 0.45)));
                DfPose _e4286 = P_13;
                vec3 _e4287 = l_6;
                vec3 _e4288 = df_world(_e4286, _e4287);
                vec3 C_5 = (_e4288 + vec3(0.0, ((Rf_4 * 0.35) + (a_34 * 9.0)), 0.0));
                float tc_6 = dot(C_5, rd_13);
                if ((tc_6 <= 0.0)) {
                    continue;
                }
                float dc_5 = length((C_5 - (rd_13 * tc_6)));
                if ((dc_5 > (Rf_4 * 4.0))) {
                    continue;
                }
                float _e4328 = gfbm2_(vec2((((dc_5 / Rf_4) * 2.0) - (a_34 * 1.5)), ((fj * 3.7) + (atan(dot(((rd_13 * tc_6) - C_5), vec3(0.0, 1.0, 0.0)), 1.0) * 2.0))));
                float fire_5 = (exp(-(pow((dc_5 / (Rf_4 * (0.6 + (0.55 * _e4328)))), 2.0))) * exp((-(a_34) * 1.1)));
                float _e4350 = ship_t_2;
                float visx = (smoothstep((tc_6 - (Rf_4 * 0.4)), (tc_6 + (Rf_4 * 0.1)), _e4350) * (!(sky_h) ? smoothstep((tc_6 - Rf_4), tc_6, scene_lh) : 1.0));
                vec3 _e4358 = add_3;
                vec3 _e4363 = lava_ramp((0.4 + (0.6 * fire_5)));
                add_3 = (_e4358 + (((((_e4363 * fire_5) * 4.5) + ((vec3(1.6, 0.8, 0.3) * exp(-(pow((dc_5 / (Rf_4 * 1.6)), 2.0)))) * exp((-(a_34) * 3.0)))) * visx) * _e18));
                float sm = (((exp(-(pow((dc_5 / (Rf_4 * 1.3)), 2.0))) * smoothstep(0.3, 1.5, a_34)) * (0.4 + (0.8 * _e4328))) * (1.0 - (a_34 / 4.0)));
                vec3 _e4409 = col_1;
                col_1 = mix(_e4409, (vec3(0.07, 0.065, 0.06) * dim_3), (clamp((sm * 0.8), 0.0, 1.0) * visx));
            }
        }
    }
    if (crashed) {
        local_197 = (crash_t < 1.6);
    } else {
        local_197 = false;
    }
    bool _e4428 = local_197;
    if (_e4428) {
        vec3 Cs = (c0w - cam_9);
        float Rs_1 = (crash_t * 420.0);
        float tcs = dot(Cs, rd_13);
        float ds = length((Cs - (rd_13 * tcs)));
        vec3 pt = (rd_13 * tcs);
        if ((tcs > 0.0)) {
            local_198 = ((pt.y + cam_9.y) > _e21.by);
        } else {
            local_198 = false;
        }
        bool _e4447 = local_198;
        if (_e4447) {
            local_199 = (tcs < (scene_lh + Rs_1));
        } else {
            local_199 = false;
        }
        bool _e4453 = local_199;
        if (_e4453) {
            float _e4456 = ship_t_2;
            local_200 = (tcs < _e4456);
        } else {
            local_200 = false;
        }
        bool _e4459 = local_200;
        if (_e4459) {
            float shell = (exp(-(pow(((ds - Rs_1) / (4.0 + (Rs_1 * 0.035))), 2.0))) * (1.0 - (crash_t / 1.6)));
            vec3 _e4475 = add_3;
            add_3 = (_e4475 + (((vec3(1.0, 0.95, 0.9) * shell) * 0.5) * _e18));
            vec3 _e4485 = col_1;
            col_1 = (_e4485 * (1.0 + (shell * 0.4)));
        }
    }
    if ((_e11 > 29.0)) {
        vec2 mid_2 = (0.5 * ((_e21.c0_ + _e21.ps) + (_e21.hf * 480.0)));
        float R_5 = min((260.0 + (max(crash_t, 0.0) * 120.0)), 1000.0);
        float hs_4 = (4.0 + (12.0 * sqrt(max(crash_t, 0.0))));
        float dd_2 = (((0.009 * smoothstep(29.0, 31.5, _e11)) * exp((-(max((crash_t - 4.0), 0.0)) / 14.0))) * (1.0 - smoothstep(DF_OPEN, 43.0, _e11)));
        if ((dd_2 > 0.0)) {
            vec2 _e4540 = df_dust(cam_9, rd_13, scene_lh, mid_2, R_5, _e21.by, hs_4, dd_2, _e11, _e19);
            vec3 _e4556 = flash;
            vec3 _e4564 = lava_ramp(0.5);
            vec3 lightd = (((mix(vec3(0.16, 0.13, 0.1), vec3(0.5, 0.43, 0.34), _e4540.y) * (0.3 + (0.7 * day_6))) * (vec3(1.0) + (_e4556 * 0.4))) + (((_e4564 * 0.25) * exp((-(max(crash_t, 0.0)) / 3.0))) * (1.0 - _e4540.y)));
            vec3 _e4579 = col_1;
            col_1 = ((_e4579 * _e4540.x) + ((lightd * (1.0 - _e4540.x)) * dim_3));
            vec3 _e4588 = add_3;
            add_3 = (_e4588 * _e4540.x);
        }
    }
    if (crashed) {
        local_201 = (crash_t < 11.0);
    } else {
        local_201 = false;
    }
    bool _e4596 = local_201;
    if (_e4596) {
        vec2 hf = _e21.hf;
        vec2 sd_2 = vec2(-(hf.y), hf.x);
        bool loop_init_32 = true;
        while(true) {
            if (!loop_init_32) {
                int _e5010 = j_13;
                j_13 = (_e5010 + 1);
            }
            loop_init_32 = false;
            int _e4604 = j_13;
            if ((_e4604 < 42)) {
            } else {
                break;
            }
            {
                int _e4607 = j_13;
                float fj_1 = float(_e4607);
                float _e4611 = fh21_(vec2(fj_1, 2.0));
                float _e4614 = fh21_(vec2(fj_1, 3.0));
                int _e4615 = j_13;
                bool stern = (_e4615 < 6);
                int _e4618 = j_13;
                bool bow = (_e4618 >= 36);
                float u_30 = (stern ? 0.0 : (bow ? 1.0 : (((floor(((fj_1 - 6.0) * 0.5)) + 0.5) + (0.8 * (_e4611 - 0.5))) / 15.0)));
                float tl_2 = (stern ? (0.06 * _e4614) : (((DF_BOW * pow(u_30, 0.7)) + (0.15 * _e4614)) + (bow ? 0.3 : 0.0)));
                float a_35 = (crash_t - tl_2);
                if (!((a_35 <= 0.0))) {
                    local_202 = (a_35 > 9.0);
                } else {
                    local_202 = true;
                }
                bool _e4662 = local_202;
                if (_e4662) {
                    continue;
                }
                float tau_3 = min((tl_2 / DF_SLIDE), 1.0);
                vec2 piv = (_e21.c0_ + ((_e21.ps - _e21.c0_) * (1.0 - ((1.0 - tau_3) * (1.0 - tau_3)))));
                float x_14 = (-560.0 + (1120.0 * u_30));
                int _e4684 = j_13;
                float sg = (((_e4684 % 2) == 0) ? 1.0 : -1.0);
                out_1 = normalize(((sd_2 * sg) + ((hf * (_e4614 - 0.5)) * 0.7)));
                float _e4706 = ms_half_w(x_14);
                base2_ = ((piv + (hf * (x_14 - DF_XP))) + ((sd_2 * sg) * ((_e4706 + 12.0) + (18.0 * _e4614))));
                big = ((0.6 + (0.8 * _e4611)) * (1.0 - (0.35 * u_30)));
                if (bow) {
                    out_1 = normalize((hf + ((sd_2 * (fj_1 - 38.5)) * 0.5)));
                    base2_ = ((piv + (hf * 1080.0)) + ((sd_2 * (fj_1 - 38.5)) * 70.0));
                    big = (1.1 + (0.4 * _e4611));
                } else {
                    if (stern) {
                        float an = ((((fj_1 - 2.5) / 2.5) * 1.3) + (0.3 * (_e4611 - 0.5)));
                        out_1 = normalize(((-(hf) * cos(an)) + ((sd_2 * sin(an)) * 1.4)));
                        vec2 _e4769 = out_1;
                        base2_ = ((_e21.c0_ + (hf * -80.0)) + (_e4769 * (90.0 + (60.0 * _e4611))));
                        big = (1.4 + (0.4 * _e4614));
                    }
                }
                float _e4784 = big;
                float v0_1 = ((95.0 + (75.0 * _e4614)) * _e4784);
                float top_3 = max(((v0_1 * a_35) - ((16.0 * a_35) * a_35)), 0.0);
                float apex = ((v0_1 * v0_1) / 64.0);
                bool falling = (a_35 > (v0_1 / 32.0));
                float lo_6 = ((falling ? (apex - top_3) : 0.0) * 0.6);
                float _e4808 = big;
                float wb_1 = (((12.0 + (10.0 * _e4611)) * _e4808) + (7.0 * a_35));
                float _e4814 = out_1.x;
                float _e4816 = out_1.y;
                vec3 lean = vec3(_e4814, 0.0, _e4816);
                float _e4820 = base2_.x;
                float _e4824 = base2_.y;
                vec3 A_1 = ((vec3(_e4820, (_e21.by + lo_6), _e4824) + ((lean * a_35) * 10.0)) - cam_9);
                vec3 B_1 = ((A_1 + (lean * ((top_3 * 0.45) + (12.0 * a_35)))) + vec3(0.0, ((falling ? apex : top_3) - lo_6), 0.0));
                vec3 _e4844 = ray_seg(rd_13, A_1, B_1);
                float ww_2 = max((wb_1 * (0.5 + (0.85 * _e4844.z))), (_e4844.y * 0.002));
                if (!((_e4844.x > (ww_2 * 2.0)))) {
                    float _e4864 = ship_t_2;
                    local_203 = (_e4844.y > min((scene_lh + ww_2), _e4864));
                } else {
                    local_203 = true;
                }
                bool _e4868 = local_203;
                if (_e4868) {
                    continue;
                }
                float al_1 = ((_e4844.z * length((B_1 - A_1))) / ww_2);
                float _e4888 = gfbm2_(vec2((((al_1 * 0.6) - (a_35 * 0.8)) + fj_1), (((_e4844.x / ww_2) * 0.6) + (fj_1 * 0.37))));
                float _e4900 = gnoise2_(vec2(((al_1 * 2.0) + (fj_1 * 3.0)), (((_e4844.x / ww_2) * 2.0) - a_35)));
                float ragged = (1.0 - smoothstep(0.7, 1.0, ((_e4844.z + (0.35 * (_e4888 - 0.5))) + (0.2 * (_e4900 - 0.5)))));
                float fall = (falling ? exp((-((a_35 - (v0_1 / 32.0))) * 0.7)) : 1.0);
                float dens_4 = (((((((exp(-(pow((_e4844.x / ww_2), 2.0))) * ((0.45 + (1.1 * _e4888)) + (0.4 * _e4900))) * (1.5 - (0.8 * _e4844.z))) * ragged) * fall) * (1.0 - smoothstep(4.0, 7.0, a_35))) * smoothstep(0.0, 0.12, a_35)) * 1.2);
                float lit_4 = (0.45 + (0.55 * smoothstep(0.2, 1.0, (_e4844.z + (0.4 * _e4888)))));
                vec3 _e4988 = lava_ramp(0.5);
                vec3 dirt = (((((vec3(0.15, 0.11, 0.075) * (0.3 + (0.7 * day_6))) * lit_4) * (0.6 + (0.6 * _e4900))) * dim_3) + (((_e4988 * exp((-(a_35) * 2.5))) * (1.0 - _e4844.z)) * 0.6));
                float da = (clamp(dens_4, 0.0, 1.0) * 0.85);
                vec3 _e5004 = col_1;
                col_1 = mix(_e5004, dirt, da);
                vec3 _e5006 = add_3;
                add_3 = (_e5006 * (1.0 - da));
            }
        }
    }
    if (opened) {
        local_204 = (ef_1 < 2.5);
    } else {
        local_204 = false;
    }
    bool _e5018 = local_204;
    if (_e5018) {
        float tch = dot(H_6, rd_13);
        float _e5020 = ship_t_2;
        best_1 = min(scene_lh, _e5020);
        float rsn_1 = max(rs_4, 0.8);
        vec3 E1_1 = normalize((vec3(1.0, 0.0, 0.0) - (nd_2 * nd_2.x)));
        vec3 E2_1 = normalize(((vec3(0.0, 0.0, 1.0) - (nd_2 * nd_2.z)) - (E1_1 * dot(vec3(0.0, 0.0, 1.0), E1_1))));
        uint _e5049 = pcg(21u);
        uint _e5051 = pcg((su ^ _e5049));
        uint _e5053 = pcg(22u);
        uint _e5055 = pcg((su ^ _e5053));
        uint _e5057 = pcg(23u);
        uint _e5059 = pcg((su ^ _e5057));
        uint _e5061 = pcg(24u);
        uint _e5063 = pcg((su ^ _e5061));
        uint _e5065 = pcg(25u);
        uint _e5067 = pcg((su ^ _e5065));
        uint ks_1[5] = uint[5](_e5051, _e5055, _e5059, _e5063, _e5067);
        if ((tch > -100.0)) {
            local_205 = (length((H_6 - (rd_13 * max(tch, 0.0)))) < 100.0);
        } else {
            local_205 = false;
        }
        bool near_h = local_205;
        bool loop_init_33 = true;
        while(true) {
            if (!loop_init_33) {
                int _e5516 = i_23;
                i_23 = (_e5516 + 1);
            }
            loop_init_33 = false;
            int _e5084 = i_23;
            if ((_e5084 < DFD_N)) {
            } else {
                break;
            }
            {
                int _e5087 = i_23;
                float fi_10 = float(_e5087);
                float _e5092 = fh21_(vec2(fi_10, (_e19 + 5.0)));
                bool flung_1 = (_e5092 < 0.22);
                if (!(near_h)) {
                    local_206 = !(flung_1);
                } else {
                    local_206 = false;
                }
                bool _e5100 = local_206;
                if (_e5100) {
                    continue;
                }
                int _e5101 = i_23;
                vec4 _e5102 = df_torn(_e21, _e5101, ks_1);
                float s_16 = (min(bt, DF_LIFE) - _e5102.z);
                if ((s_16 <= 0.0)) {
                    continue;
                }
                bool big_3 = (_e5102.w >= 2.0);
                bool wreck = (fract((_e5102.w * 0.5)) > 0.25);
                float hs_5 = (big_3 ? 1.0 : 0.5);
                float _e5125 = df_ground(_e21, (_e5102.xy + vec2(0.5)));
                float y_c = ((wreck ? (_e5125 + 1.0) : (_e5125 - (big_3 ? 1.0 : 0.0))) + (big_3 ? 1.0 : 0.5));
                vec3 src_1 = (vec3((_e5102.x + (big_3 ? 0.0 : 0.5)), y_c, (_e5102.y + (big_3 ? 0.0 : 0.5))) - cam_9);
                float _e5152 = fh21_(vec2(fi_10, (_e19 + 9.0)));
                float T_in_1 = (3.2 + (1.8 * _e5152));
                float u_f_1 = (0.5 + (0.2 * _e5152));
                float ub_1 = (s_16 / T_in_1);
                float a0_ = atan(((src_1.z + cam_9.z) - _e21.ps.y), ((src_1.x + cam_9.x) - _e21.ps.x));
                float R0_ = length(((src_1.xz + cam_9.xz) - _e21.ps));
                float l0_3 = (2.0 * hs_5);
                float lag_5 = (((R0_ + l0_3) / R0_) * sqrt(((R0_ + l0_3) / R0_)));
                float u_31 = min(ub_1, (flung_1 ? u_f_1 : lag_5));
                float _e5191 = bh_fall(R0_, u_31);
                float thd = (a0_ - (((3.0 + (3.0 * _e5092)) * u_31) * u_31));
                float lift_1 = smoothstep(0.0, 0.45, u_31);
                vec3 ground_r_1 = ((vec3(_e21.ps.x, y_c, _e21.ps.y) - cam_9) + (vec3(cos(thd), 0.0, sin(thd)) * _e5191));
                vec3 gp_1 = mix(src_1, ground_r_1, smoothstep(0.0, 0.15, u_31));
                c_17 = (mix(gp_1, (H_6 + (((E1_1 * cos(thd)) + (E2_1 * sin(thd))) * _e5191)), lift_1) + vec3(0.0, (sin((lift_1 * 3.14159)) * 12.0), 0.0));
                alive_1 = smoothstep(0.0, 0.05, s_16);
                float _e5240 = bh_tide(R0_, l0_3, _e5191, u_31, lag_5);
                kt = _e5240;
                if (flung_1) {
                    local_207 = (ub_1 > u_f_1);
                } else {
                    local_207 = false;
                }
                bool _e5246 = local_207;
                if (_e5246) {
                    float dt_4 = ((ub_1 - u_f_1) * T_in_1);
                    vec3 _e5249 = c_17;
                    c_17 = (_e5249 + (((((E1_1 * sin(thd)) - (E2_1 * cos(thd))) * 70.0) + (nd_2 * 18.0)) * dt_4));
                    float _e5262 = alive_1;
                    alive_1 = (_e5262 * (1.0 - smoothstep(2.5, 4.0, dt_4)));
                    kt = 1.0;
                } else {
                    if (!(flung_1)) {
                        float _e5271 = alive_1;
                        alive_1 = (_e5271 * (1.0 - step(lag_5, ub_1)));
                    }
                }
                if ((ef_1 > 0.0)) {
                    vec3 _e5278 = c_17;
                    vec3 _e5279 = c_17;
                    c_17 = (_e5278 + ((normalize((_e5279 - H_6)) * ef_1) * 70.0));
                    float _e5286 = alive_1;
                    alive_1 = (_e5286 * (1.0 - smoothstep(1.0, 2.5, ef_1)));
                    kt = 1.0;
                }
                float _e5294 = alive_1;
                if ((_e5294 < 0.01)) {
                    continue;
                }
                vec3 _e5297 = c_17;
                vec3 ur = normalize(((_e5297 - H_6) + vec3(0.0001)));
                vec3 _e5303 = c_17;
                float _e5304 = kt;
                c_17 = (_e5303 + (ur * (hs_5 * _e5304)));
                vec3 _e5308 = c_17;
                float tq_4 = dot(_e5308, rd_13);
                if (!((tq_4 < 0.0))) {
                    vec3 _e5315 = c_17;
                    float _e5321 = kt;
                    local_208 = (length((_e5315 - (rd_13 * tq_4))) > ((hs_5 * 1.8) * _e5321));
                } else {
                    local_208 = true;
                }
                bool _e5325 = local_208;
                if (!(_e5325)) {
                    float _e5331 = kt;
                    float _e5334 = best_1;
                    local_209 = ((tq_4 - ((hs_5 * 1.8) * _e5331)) > _e5334);
                } else {
                    local_209 = true;
                }
                bool _e5337 = local_209;
                if (_e5337) {
                    continue;
                }
                float _e5340 = fh21_(vec2(fi_10, 1.0));
                float _e5343 = fh21_(vec2(fi_10, 2.0));
                float _e5346 = fh21_(vec2(fi_10, 3.0));
                vec3 ax_5 = normalize(((vec3(_e5340, _e5343, _e5346) - vec3(0.5)) + vec3(0.001)));
                float _e5357 = fh21_(vec2(fi_10, 4.0));
                float ang_10 = (s_16 * (1.5 + (3.0 * _e5357)));
                vec3 _e5363 = c_17;
                float _e5364 = kt;
                vec4 _e5365 = bh_chunk(_e5363, rd_13, ur, _e5364, hs_5, ax_5, ang_10, H_6, rs_4);
                if (!((_e5365.x < 0.0))) {
                    float _e5373 = best_1;
                    local_210 = (_e5365.x > _e5373);
                } else {
                    local_210 = true;
                }
                bool _e5376 = local_210;
                if (!(_e5376)) {
                    bool _e5380 = swallowed;
                    if (_e5380) {
                        local_212 = (_e5365.x > tch);
                    } else {
                        local_212 = false;
                    }
                    bool _e5386 = local_212;
                    local_211 = _e5386;
                } else {
                    local_211 = true;
                }
                bool _e5388 = local_211;
                if (_e5388) {
                    continue;
                }
                best_1 = _e5365.x;
                float _e5391 = kt;
                vec3 _e5392 = bh_chunk_n(_e5365.yzw, ur, _e5391, ax_5, ang_10);
                vec3 lp_3 = (_e5365.yzw * hs_5);
                vec2 px_2 = floor(((lp_3.xz + vec2(lp_3.y)) * 8.0));
                float _e5405 = fh21_(vec2(fi_10, (_e19 + 13.0)));
                int kind_1 = min(int((_e5405 * 4.0)), 3);
                vec3 _e5416 = debris_tex(kind_1, px_2, (_e5392.y > 0.5), 0.0, (_e19 + fi_10));
                vec3 _e5417 = srgb_to_linear(_e5416);
                albedo = _e5417;
                if (wreck) {
                    float _e5425 = fh21_((px_2 + vec2(fi_10)));
                    albedo = (vec3(0.05, 0.055, 0.06) * (0.7 + (0.6 * _e5425)));
                }
                float rp = length(((rd_13 * _e5365.x) - H_6));
                float rl = (rp / rsn_1);
                vec3 diskl = ((((vec3(2.2, 1.0, 0.45) * max(dot(_e5392, -(ur)), 0.0)) * disk_env_1) * 6.0) / vec3((1.0 + (rl * 0.5))));
                if (flung_1) {
                    local_213 = (ub_1 > u_f_1);
                } else {
                    local_213 = false;
                }
                bool _e5463 = local_213;
                float glow_2 = (smoothstep((rsn_1 * 4.0), (rsn_1 * 1.2), _e5191) * float(!(_e5463)));
                vec3 _e5467 = albedo;
                cc = (_e5467 * (vec3(((0.3 + ((0.7 * max(dot(_e5392, sun_4), 0.0)) * day_6)) * dim_3)) + diskl));
                vec3 _e5481 = cc;
                vec3 _e5495 = ship_tint(vec3(0.3, 2.0, 0.6));
                float _e5498 = fh21_(px_2);
                cc = ((_e5481 + (((vec3(2.6, 0.7, 0.15) * glow_2) * glow_2) * 1.5)) + ((((_e5495 * float(wreck)) * step(0.85, _e5498)) * 0.4) * (1.0 - glow_2)));
                vec3 _e5508 = cc;
                vec3 _e5509 = bh_redshift(rp, rs_4);
                float _e5511 = alive_1;
                col_1 = ((_e5508 * _e5509) * _e5511);
                vec3 _e5513 = add_3;
                add_3 = (_e5513 * 0.15);
            }
        }
    }
    if ((_e11 > 29.5)) {
        local_214 = (_e11 < DF_END);
    } else {
        local_214 = false;
    }
    bool _e5526 = local_214;
    if (_e5526) {
        vec2 hf_1 = _e21.hf;
        vec2 sd_3 = vec2(-(hf_1.y), hf_1.x);
        vec2 mw = (_e21.ps + (hf_1 * 480.0));
        if ((_e11 < 42.0)) {
            bool loop_init_34 = true;
            while(true) {
                if (!loop_init_34) {
                    int _e5686 = i_24;
                    i_24 = (_e5686 + 1);
                }
                loop_init_34 = false;
                int _e5540 = i_24;
                if ((_e5540 < 28)) {
                } else {
                    break;
                }
                {
                    int _e5543 = i_24;
                    float fi_11 = float(_e5543);
                    float _e5548 = fh21_(vec2(fi_11, 61.0));
                    float t0_3 = (30.2 + (4.0 * _e5548));
                    float a_36 = (_e11 - t0_3);
                    if (!((a_36 <= 0.0))) {
                        local_215 = (a_36 > 8.0);
                    } else {
                        local_215 = true;
                    }
                    bool _e5561 = local_215;
                    if (_e5561) {
                        continue;
                    }
                    float _e5564 = fh21_(vec2(fi_11, 63.0));
                    float side_4 = ((_e5564 < 0.5) ? 1.0 : -1.0);
                    float _e5572 = fh21_(vec2(fi_11, 65.0));
                    float xl = (-560.0 + (1120.0 * _e5572));
                    float _e5580 = ms_half_w(xl);
                    vec2 src_2 = ((mw + (hf_1 * xl)) + ((sd_3 * side_4) * (_e5580 + 6.0)));
                    float _e5587 = fh21_(vec2(fi_11, 67.0));
                    float vh_1 = (14.0 + (30.0 * _e5587));
                    float _e5594 = fh21_(vec2(fi_11, 69.0));
                    float vy_1 = (24.0 + (34.0 * _e5594));
                    vec2 dir_6 = (sd_3 * side_4);
                    vec3 pc_2 = (vec3((src_2.x + ((dir_6.x * vh_1) * a_36)), (((_e21.by + 4.0) + (vy_1 * a_36)) - ((8.0 * a_36) * a_36)), (src_2.y + ((dir_6.y * vh_1) * a_36))) - cam_9);
                    if (((pc_2.y + cam_9.y) < (_e21.by - 2.0))) {
                        continue;
                    }
                    float _e5630 = fh21_(vec2(fi_11, 71.0));
                    float sz = (2.0 + (7.0 * pow(_e5630, 2.0)));
                    float tq_5 = dot(pc_2, rd_13);
                    if ((tq_5 > 0.0)) {
                        local_216 = (length((pc_2 - (rd_13 * tq_5))) < (sz * 2.0));
                    } else {
                        local_216 = false;
                    }
                    bool _e5649 = local_216;
                    if (_e5649) {
                        vec4 _e5659 = df_box(pc_2, rd_13, vec3(sz, (sz * 0.8), sz), normalize(vec3(fi_11, 1.0, 2.0)), (a_36 * 3.0));
                        if ((_e5659.x > 0.0)) {
                            float _e5666 = ship_t_2;
                            local_217 = (_e5659.x < min(scene_lh, _e5666));
                        } else {
                            local_217 = false;
                        }
                        bool _e5670 = local_217;
                        if (_e5670) {
                            col_1 = ((vec3(0.2, 0.14, 0.09) * (0.3 + ((0.7 * max(dot(_e5659.yzw, sun_4), 0.0)) * day_6))) * dim_3);
                        }
                    }
                }
            }
        }
    }
    if ((_e11 > DF_SHED_T0_)) {
        local_218 = (_e11 < 38.0);
    } else {
        local_218 = false;
    }
    bool _e5696 = local_218;
    if (_e5696) {
        uint _e5698 = pcg(41u);
        uint _e5700 = pcg((su ^ _e5698));
        uint _e5702 = pcg(42u);
        uint _e5704 = pcg((su ^ _e5702));
        uint _e5706 = pcg(43u);
        uint _e5708 = pcg((su ^ _e5706));
        uint _e5710 = pcg(44u);
        uint _e5712 = pcg((su ^ _e5710));
        uint _e5714 = pcg(45u);
        uint _e5716 = pcg((su ^ _e5714));
        uint _e5718 = pcg(46u);
        uint _e5720 = pcg((su ^ _e5718));
        uint _e5722 = pcg(47u);
        uint _e5724 = pcg((su ^ _e5722));
        bool loop_init_35 = true;
        while(true) {
            if (!loop_init_35) {
                int _e6260 = e_2;
                e_2 = (_e6260 + 1);
            }
            loop_init_35 = false;
            int _e5727 = e_2;
            if ((_e5727 < 8)) {
            } else {
                break;
            }
            {
                int _e5732 = e_2;
                float te = (DF_SHED_T0_ + (DF_SHED_DT * float(_e5732)));
                if ((_e11 < te)) {
                    break;
                }
                if ((_e11 > (te + 13.0))) {
                    continue;
                }
                DfPose _e5740 = df_pose(_e21, te, cam_9);
                vec3 _e5741 = df_vel(_e21, te);
                float a_37 = (_e11 - te);
                vec3 _e5747 = df_world(_e5740, vec3(0.0, 75.0, 0.0));
                vec3 cen = ((_e5747 + (_e5741 * a_37)) + vec3(0.0, ((-8.0 * a_37) * a_37), 0.0));
                float tcen = dot(cen, rd_13);
                if ((length((cen - (rd_13 * max(tcen, 0.0)))) > (650.0 + (30.0 * a_37)))) {
                    continue;
                }
                j_14 = 0;
                bool loop_init_36 = true;
                while(true) {
                    if (!loop_init_36) {
                        int _e6257 = j_14;
                        j_14 = (_e6257 + 1);
                    }
                    loop_init_36 = false;
                    int _e5770 = j_14;
                    if ((_e5770 < DF_SHED_PER)) {
                    } else {
                        break;
                    }
                    {
                        int _e5773 = e_2;
                        int _e5776 = j_14;
                        uint ku = uint(((_e5773 * DF_SHED_PER) + _e5776));
                        uint _e5780 = pcg((ku ^ _e5700));
                        float x_15 = (-560.0 + (1120.0 * pow((float(_e5780) * 2.3283064e-10), 1.7)));
                        float _e5790 = ms_half_w(x_15);
                        uint _e5792 = pcg((ku ^ _e5704));
                        float h42_ = (float(_e5792) * 2.3283064e-10);
                        uint _e5797 = pcg((ku ^ _e5708));
                        float h43_ = (float(_e5797) * 2.3283064e-10);
                        uint _e5802 = pcg((ku ^ _e5712));
                        float h44_ = (float(_e5802) * 2.3283064e-10);
                        float sgn_2 = ((h43_ < 0.5) ? -1.0 : 1.0);
                        l_7 = vec3(x_15, 150.0, (sgn_2 * (_e5790 - 5.0)));
                        nl_3 = vec3(0.0, 0.6, (sgn_2 * 0.8));
                        if ((h42_ < 0.5)) {
                            l_7 = vec3(x_15, 0.0, (((h43_ - 0.5) * 2.0) * (_e5790 - 10.0)));
                            nl_3 = vec3(0.0, -1.0, 0.0);
                        } else {
                            if ((h42_ < 0.8)) {
                                l_7 = vec3(x_15, (20.0 + (120.0 * h44_)), (sgn_2 * (_e5790 - 1.0)));
                                nl_3 = vec3(0.0, 0.0, sgn_2);
                            }
                        }
                        vec3 _e5851 = l_7;
                        vec3 _e5852 = df_world(_e5740, _e5851);
                        float _e5855 = nl_3.x;
                        float _e5859 = nl_3.y;
                        float _e5864 = nl_3.z;
                        vec3 nw = (((_e5740.a * _e5855) + (_e5740.u * _e5859)) + (_e5740.d * _e5864));
                        uint _e5868 = pcg((ku ^ _e5716));
                        vec3 v_12 = ((_e5741 + (nw * (6.0 + ((14.0 * float(_e5868)) * 2.3283064e-10)))) + vec3(0.0, (4.0 * h44_), 0.0));
                        uint _e5885 = pcg((ku ^ _e5720));
                        int cls = min(int(((float(_e5885) * 2.3283064e-10) * 4.0)), 3);
                        uint _e5895 = pcg((ku ^ _e5724));
                        float size_1 = (0.6 + (float(_e5895) * 2.3283064e-10));
                        float tl_3 = ((v_12.y + sqrt(((v_12.y * v_12.y) + (32.0 * max(((_e5852.y + cam_9.y) - _e21.by), 0.0))))) / DF_G);
                        float fi_12 = float(ku);
                        if ((a_37 < tl_3)) {
                            vec3 pos_3 = ((_e5852 + (v_12 * a_37)) + vec3(0.0, ((-8.0 * a_37) * a_37), 0.0));
                            hs_3 = vec3(10.0, 1.0, 7.0);
                            if ((cls == 1)) {
                                hs_3 = vec3(16.0, 1.2, 1.2);
                            } else {
                                if ((cls == 2)) {
                                    hs_3 = vec3(6.0, 5.0, 6.0);
                                } else {
                                    if ((cls == 3)) {
                                        hs_3 = vec3(2.0, 2.0, 2.0);
                                    }
                                }
                            }
                            vec3 _e5953 = hs_3;
                            hs_3 = (_e5953 * size_1);
                            if ((cls >= 2)) {
                                float a1_1 = max((a_37 - 1.4), 0.0);
                                vec3 tail_1 = ((_e5852 + (v_12 * a1_1)) + vec3(0.0, ((-8.0 * a1_1) * a1_1), 0.0));
                                vec3 _e5970 = ray_seg(rd_13, pos_3, tail_1);
                                float _e5972 = hs_3.y;
                                float w_20 = max((_e5972 * (1.2 + (3.0 * _e5970.z))), (_e5970.y * 0.002));
                                if ((_e5970.x < (w_20 * 2.5))) {
                                    local_219 = (_e5970.y < scene_lh);
                                } else {
                                    local_219 = false;
                                }
                                bool _e5992 = local_219;
                                if (_e5992) {
                                    float _e6001 = gfbm2_(vec2(((_e5970.z * 6.0) - a_37), ((_e5970.x / w_20) + fi_12)));
                                    vec3 _e6002 = col_1;
                                    col_1 = mix(_e6002, ((vec3(0.08, 0.075, 0.07) * dim_3) * (0.6 + (0.7 * _e6001))), clamp(((exp(-(pow((_e5970.x / w_20), 2.0))) * (0.3 + (0.6 * _e6001))) * (1.0 - _e5970.z)), 0.0, 1.0));
                                    vec3 _e6030 = add_3;
                                    vec3 _e6036 = lava_ramp((0.75 - (0.5 * _e5970.z)));
                                    add_3 = (_e6030 + (((((_e6036 * exp(-(pow((_e5970.x / (w_20 * 0.35)), 2.0)))) * (1.0 - _e5970.z)) * (1.0 - _e5970.z)) * ((cls == 3) ? 1.6 : 0.6)) * _e18));
                                }
                            }
                            float tq_6 = dot(pos_3, rd_13);
                            vec3 _e6063 = hs_3;
                            float reach = length(_e6063);
                            if ((tq_6 > 0.0)) {
                                local_220 = (length((pos_3 - (rd_13 * tq_6))) < reach);
                            } else {
                                local_220 = false;
                            }
                            bool _e6074 = local_220;
                            if (_e6074) {
                                local_221 = ((tq_6 - reach) < scene_lh);
                            } else {
                                local_221 = false;
                            }
                            bool _e6080 = local_221;
                            if (_e6080) {
                                float _e6083 = fh21_(vec2(fi_12, 1.0));
                                float _e6086 = fh21_(vec2(fi_12, 2.0));
                                float _e6089 = fh21_(vec2(fi_12, 3.0));
                                vec3 ax_6 = normalize(((vec3(_e6083, _e6086, _e6089) - vec3(0.5)) + vec3(0.001)));
                                vec3 _e6098 = hs_3;
                                float _e6101 = fh21_(vec2(fi_12, 4.0));
                                vec4 _e6107 = df_box(pos_3, rd_13, _e6098, ax_6, (a_37 * (0.8 + (2.0 * _e6101))));
                                if ((_e6107.x > 0.0)) {
                                    local_222 = (_e6107.x < scene_lh);
                                } else {
                                    local_222 = false;
                                }
                                bool _e6116 = local_222;
                                if (_e6116) {
                                    vec3 n_10 = _e6107.yzw;
                                    float lam_1 = (0.2 + ((0.8 * max(dot(n_10, sun_4), 0.0)) * day_6));
                                    float glint_2 = ((pow(max(dot(reflect(rd_13, n_10), sun_4), 0.0), 40.0) * 3.0) * day_6);
                                    col_1 = (((vec3(0.07, 0.075, 0.08) * lam_1) * dim_3) + ((vec3(1.0, 0.95, 0.85) * glint_2) * ((cls >= 2) ? 0.2 : 1.0)));
                                    if ((cls == 3)) {
                                        vec3 _e6155 = col_1;
                                        vec3 _e6164 = lava_ramp((0.7 + (0.2 * sin(((_e11 * 17.0) + fi_12)))));
                                        col_1 = (_e6155 + (_e6164 * 2.5));
                                    }
                                }
                            }
                        } else {
                            if (((a_37 - tl_3) < 2.5)) {
                                local_223 = (cls != 1);
                            } else {
                                local_223 = false;
                            }
                            bool _e6176 = local_223;
                            if (_e6176) {
                                float ga_1 = (a_37 - tl_3);
                                vec3 C_6 = (_e5852 + vec3((v_12.x * tl_3), 0.0, (v_12.z * tl_3)));
                                vec3 Cg_1 = vec3(C_6.x, (((_e21.by - cam_9.y) + 3.0) + (ga_1 * 5.0)), C_6.z);
                                float tc_7 = dot(Cg_1, rd_13);
                                if ((tc_7 > 0.0)) {
                                    local_224 = (tc_7 < (scene_lh + 8.0));
                                } else {
                                    local_224 = false;
                                }
                                bool _e6205 = local_224;
                                if (_e6205) {
                                    float dc_6 = length((Cg_1 - (rd_13 * tc_7)));
                                    float Rf_5 = ((3.0 + (5.0 * (1.0 - exp((-(ga_1) * 3.0))))) * size_1);
                                    vec3 _e6220 = col_1;
                                    col_1 = mix(_e6220, (vec3(0.27, 0.22, 0.17) * dim_3), ((exp(-(pow((dc_6 / Rf_5), 2.0))) * (1.0 - (ga_1 / 2.5))) * 0.75));
                                    vec3 _e6239 = add_3;
                                    vec3 _e6241 = lava_ramp(0.6);
                                    add_3 = (_e6239 + ((((_e6241 * exp(-(pow((dc_6 / Rf_5), 2.0)))) * exp((-(ga_1) * 3.0))) * 1.5) * _e18));
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if ((_e11 > DF_GROAN)) {
        local_225 = (ef_1 < 0.5);
    } else {
        local_225 = false;
    }
    bool _e6270 = local_225;
    if (_e6270) {
        float rsn_2 = max(rs_4, 3.0);
        bool near_hole = (length((H_6 - (rd_13 * max(dot(H_6, rd_13), 0.0)))) < 290.0);
        bool loop_init_37 = true;
        while(true) {
            if (!loop_init_37) {
                int _e6442 = i_25;
                i_25 = (_e6442 + 1);
            }
            loop_init_37 = false;
            int _e6283 = i_25;
            if ((_e6283 < (near_hole ? 40 : 0))) {
            } else {
                break;
            }
            {
                int _e6288 = i_25;
                float fi_13 = float(_e6288);
                float _e6293 = fh21_(vec2(fi_13, 17.0));
                float t0_4 = (35.0 + (14.0 * _e6293));
                float _e6299 = fh21_(vec2(fi_13, 19.0));
                float dur_2 = (2.2 + (1.5 * _e6299));
                float a_38 = (_e11 - t0_4);
                if (!((a_38 < 0.0))) {
                    local_226 = (a_38 > dur_2);
                } else {
                    local_226 = true;
                }
                bool _e6312 = local_226;
                if (_e6312) {
                    continue;
                }
                float _e6315 = fh21_(vec2(fi_13, 23.0));
                float ang0_ = (_e6315 * TAU);
                float _e6320 = fh21_(vec2(fi_13, 29.0));
                float r0_4 = (70.0 + (190.0 * _e6320));
                float _e6330 = fh21_(vec2(fi_13, 31.0));
                float y0_1 = ((_e21.by + 2.0) + (60.0 * _e6330));
                pos = vec3(0.0);
                pp_1 = vec3(0.0);
                m_1 = 0;
                bool loop_init_38 = true;
                while(true) {
                    if (!loop_init_38) {
                        int _e6379 = m_1;
                        m_1 = (_e6379 + 1);
                    }
                    loop_init_38 = false;
                    int _e6342 = m_1;
                    if ((_e6342 < 2)) {
                    } else {
                        break;
                    }
                    {
                        int _e6345 = m_1;
                        float s_17 = clamp(((a_38 - (0.12 * float(_e6345))) / dur_2), 0.0, 1.0);
                        float r_25 = ((r0_4 * (1.0 - (s_17 * s_17))) + rsn_2);
                        float ang_11 = (ang0_ + ((2.5 * s_17) * s_17));
                        vec3 p_26 = (vec3((_e21.ps.x + (cos(ang_11) * r_25)), mix(y0_1, Hw.y, (s_17 * s_17)), (_e21.ps.y + (sin(ang_11) * r_25))) - cam_9);
                        int _e6376 = m_1;
                        if ((_e6376 == 0)) {
                            pos = p_26;
                        } else {
                            pp_1 = p_26;
                        }
                    }
                }
                vec3 _e6382 = pos;
                vec3 _e6383 = pp_1;
                vec3 _e6384 = ray_seg(rd_13, _e6382, _e6383);
                float w_21 = max((0.8 + ((2.5 * a_38) / dur_2)), (_e6384.y * 0.0012));
                if ((_e6384.x < (w_21 * 2.0))) {
                    local_227 = (_e6384.y < scene_lh);
                } else {
                    local_227 = false;
                }
                bool _e6403 = local_227;
                if (_e6403) {
                    vec3 _e6404 = col_1;
                    col_1 = mix(_e6404, (vec3(0.14, 0.12, 0.1) * dim_3), (exp(-(pow((_e6384.x / w_21), 2.0))) * 0.55));
                    vec3 _e6419 = add_3;
                    add_3 = (_e6419 + (((((vec3(1.4, 0.6, 1.1) * exp(-(pow((_e6384.x / w_21), 2.0)))) * smoothstep(0.6, 1.0, (a_38 / dur_2))) * float(opened)) * 0.5) * _e18));
                }
            }
        }
        bool loop_init_39 = true;
        while(true) {
            if (!loop_init_39) {
                int _e6662 = i_26;
                i_26 = (_e6662 + 1);
            }
            loop_init_39 = false;
            int _e6447 = i_26;
            if ((_e6447 < 36)) {
            } else {
                break;
            }
            {
                int _e6450 = i_26;
                float fi_14 = float(_e6450);
                int _e6452 = i_26;
                bool pre = (_e6452 < 14);
                float _e6458 = fh21_(vec2(fi_14, 41.0));
                float _e6465 = fh21_(vec2(fi_14, 41.0));
                float t0_5 = (pre ? (35.5 + (4.5 * _e6465)) : (40.5 + (9.0 * _e6458)));
                float _e6472 = fh21_(vec2(fi_14, 43.0));
                float dur_3 = (pre ? 2.4 : (1.4 + _e6472));
                float a_39 = (_e11 - t0_5);
                if (!((a_39 < 0.0))) {
                    local_228 = (a_39 > dur_3);
                } else {
                    local_228 = true;
                }
                bool _e6485 = local_228;
                if (_e6485) {
                    continue;
                }
                float s_18 = (a_39 / dur_3);
                float _e6502 = fh21_(vec2(fi_14, 45.0));
                float _e6508 = fh21_(vec2(fi_14, 45.0));
                float xs = (pre ? (-560.0 + (200.0 * _e6508)) : (((-370.0 + (930.0 * pow(clamp(((t0_5 - DF_OPEN) / DF_SWALLOW), 0.0, 1.0), 1.8))) + 15.0) + (80.0 * _e6502)));
                float _e6516 = fh21_(vec2(fi_14, 47.0));
                float _e6521 = ms_half_w(xs);
                float zs = (((_e6516 - 0.5) * 2.0) * (_e6521 - 10.0));
                DfPose _e6525 = P_13;
                vec3 _e6528 = df_world(_e6525, vec3(xs, MS_TOP, zs));
                vec3 _e6541 = rot_axis((mix(_e6528, H_6, (((pre ? 0.8 : 1.0) * s_18) * s_18)) - H_6), nd_2, (((pre ? 0.4 : 1.6) * s_18) * s_18));
                vec3 pos_4 = (H_6 + _e6541);
                if (pre) {
                    local_229 = (length((pos_4 - H_6)) < 70.0);
                } else {
                    local_229 = false;
                }
                bool _e6550 = local_229;
                if (_e6550) {
                    continue;
                }
                float tq_7 = dot(pos_4, rd_13);
                float _e6565 = fh21_(vec2(fi_14, 49.0));
                vec3 hs_6 = (vec3((5.0 * (1.0 + (((2.0 * s_18) * s_18) * s_18))), 0.6, 3.5) * (0.7 + (0.8 * _e6565)));
                if ((tq_7 > 0.0)) {
                    local_230 = (length((pos_4 - (rd_13 * tq_7))) < length(hs_6));
                } else {
                    local_230 = false;
                }
                bool _e6581 = local_230;
                if (_e6581) {
                    local_231 = ((tq_7 - length(hs_6)) < scene_lh);
                } else {
                    local_231 = false;
                }
                bool _e6588 = local_231;
                if (_e6588) {
                    float _e6591 = fh21_(vec2(fi_14, 51.0));
                    float _e6596 = fh21_(vec2(fi_14, 53.0));
                    vec3 ax_7 = normalize(vec3((_e6591 - 0.5), 0.7, (_e6596 - 0.5)));
                    vec4 _e6604 = df_box(pos_4, rd_13, hs_6, ax_7, (a_39 * 2.5));
                    if ((_e6604.x > 0.0)) {
                        local_232 = (_e6604.x < scene_lh);
                    } else {
                        local_232 = false;
                    }
                    bool _e6613 = local_232;
                    if (_e6613) {
                        vec3 n_11 = _e6604.yzw;
                        float near = exp((-(length((pos_4 - H_6))) / 90.0));
                        vec3 _e6654 = lava_ramp((0.5 + (0.5 * near)));
                        col_1 = ((((vec3(0.06, 0.065, 0.07) * (0.25 + ((0.75 * max(dot(n_11, sun_4), 0.0)) * day_6))) * dim_3) + (((vec3(1.0, 0.95, 0.85) * pow(max(dot(reflect(rd_13, n_11), sun_4), 0.0), 50.0)) * 2.5) * day_6)) + (((_e6654 * near) * 2.5) * float(!(pre))));
                    }
                }
            }
        }
    }
    if ((ef_1 > 0.0)) {
        local_233 = (ef_1 < 8.0);
    } else {
        local_233 = false;
    }
    bool _e6672 = local_233;
    if (_e6672) {
        float tcs_1 = dot(H_6, rd_13);
        float bs_1 = length((H_6 - (rd_13 * max(tcs_1, 0.0))));
        float re_1 = (ef_1 * 90.0);
        if (!((tcs_1 > 0.0))) {
            local_234 = (length(H_6) < re_1);
        } else {
            local_234 = true;
        }
        bool _e6704 = local_234;
        float shell_1 = ((exp(-(pow(((bs_1 - re_1) / (2.0 + (re_1 * 0.06))), 2.0))) * exp((-(ef_1) * 0.7))) * (_e6704 ? 1.0 : 0.0));
        vec3 _e6709 = add_3;
        add_3 = ((_e6709 + (((vec3(1.6, 1.2, 2.4) * shell_1) * 2.5) * _e18)) + ((((vec3(2.2, 2.0, 2.6) * evap) * evap) * 1.4) * _e18));
        vec3 _e6729 = add_3;
        add_3 = (_e6729 + ((((vec3(1.2, 0.9, 1.8) * exp((-(bs_1) * 0.05))) * evap) * 3.0) * _e18));
        vec3 _e6751 = axis_hit(H_6.xz, rd_13.xz, dot(rd_13.xz, rd_13.xz), cam_9.y, rd_13.y);
        if ((_e6751.x > 0.0)) {
            local_235 = (_e6751.z < Hw.y);
        } else {
            local_235 = false;
        }
        bool _e6761 = local_235;
        if (_e6761) {
            local_236 = (ef_1 < 1.2);
        } else {
            local_236 = false;
        }
        bool _e6767 = local_236;
        if (_e6767) {
            float visb_1 = (!(sky_h) ? (1.0 - smoothstep((scene_lh - 0.6), (scene_lh + 0.6), _e6751.x)) : 1.0);
            vec3 _e6779 = add_3;
            add_3 = (_e6779 + (((((vec3(3.0, 2.4, 5.0) * exp(-(pow((_e6751.y / 3.0), 2.0)))) * (1.0 - smoothstep(0.3, 1.2, ef_1))) * mix(0.3, 1.0, visb_1)) * 4.0) * _e18));
        }
    }
    if ((_e11 < DF_SPLIT)) {
        vec3 _e6810 = df_met_head(_e349, _e343, max(_e11, DF_MET0_));
        vec3 _e6812 = project_rel((_e6810 - cam_9));
        if ((_e6812.z > 0.0)) {
            DfPose _e6818 = P_13;
            vec3 _e6821 = df_met_head(_e349, _e343, max(_e11, DF_MET0_));
            bool _e6823 = df_blocks(_e6818, (_e6821 - cam_9));
            local_237 = !(_e6823);
        } else {
            local_237 = false;
        }
        bool _e6826 = local_237;
        if (_e6826) {
            vec2 dd_3 = ((uv_4 - _e6812.xy) * vec2(aspect, 1.0));
            vec3 _e6832 = add_3;
            add_3 = (_e6832 + (((((vec3(1.6, 0.9, 0.4) * met_env) * met_env) / vec3((1.0 + (dot(dd_3, dd_3) * 60.0)))) * 0.35) * _e18));
        }
    }
    if ((_e490.z > 0.0)) {
        if (!(opened)) {
            local_239 = (groan_1 > 0.0);
        } else {
            local_239 = true;
        }
        bool _e6861 = local_239;
        local_238 = _e6861;
    } else {
        local_238 = false;
    }
    bool _e6863 = local_238;
    if (_e6863) {
        vec2 dd_4 = ((uv_4 - _e490.xy) * vec2(aspect, 1.0));
        if (all(greaterThan(_e490.xy, vec2(0.0)))) {
            local_240 = all(lessThan(_e490.xy, vec2(1.0)));
        } else {
            local_240 = false;
        }
        bool _e6884 = local_240;
        if (_e6884) {
            float _e6886 = depth_at(_e490.xy);
            bool _e6887 = is_sky(_e6886);
            if (!(_e6887)) {
                vec3 _e6892 = world_offset(_e490.xy, _e6886);
                local_241 = (length(_e6892) > (length(H_6) - (rs_4 * 3.0)));
            } else {
                local_241 = true;
            }
            bool land_1 = local_241;
            if (land_1) {
                if (wreck_on) {
                    DfPose _e6905 = P_13;
                    bool _e6906 = df_blocks(_e6905, H_6);
                    local_243 = _e6906;
                } else {
                    local_243 = false;
                }
                bool _e6908 = local_243;
                local_242 = !(_e6908);
            } else {
                local_242 = false;
            }
            bool _e6911 = local_242;
            hole_vis = (_e6911 ? 1.0 : 0.0);
        }
        float near_k = mix(0.3, 1.0, smoothstep(120.0, 600.0, length(H_6)));
        vec3 _e6922 = add_3;
        add_3 = (_e6922 + (((((vec3(1.6, 1.2, 2.4) * exp(-(pow(((sdist - (bt * 2.0)) / 0.02), 2.0)))) * exp((-(max(bt, 0.0)) * 2.2))) * float(opened)) * 0.8) * _e18));
        vec3 _e6950 = add_3;
        float _e6966 = hole_vis;
        add_3 = (_e6950 + (((((((vec3(1.2, 0.6, 0.35) * disk_env_1) * hot_3) * 0.2) / vec3((1.0 + (dot(dd_4, dd_4) * 90.0)))) * _e6966) * near_k) * _e18));
        vec3 _e6971 = add_3;
        float _e6997 = hole_vis;
        add_3 = (_e6971 + (((((vec3(1.2, 0.5, 2.6) * exp((-(abs(dd_4.y)) * 240.0))) * exp((-(abs(dd_4.x)) * 2.6))) * (((disk_env_1 * 0.6) * near_k) + (evap * 2.0))) * _e6997) * _e18));
    }
    vec3 _e7002 = project_rel((c0w - cam_9));
    if ((_e7002.z > 0.0)) {
        local_244 = crashed;
    } else {
        local_244 = false;
    }
    bool _e7009 = local_244;
    if (_e7009) {
        local_245 = (crash_t < 3.0);
    } else {
        local_245 = false;
    }
    bool _e7015 = local_245;
    if (_e7015) {
        vec2 dd_5 = ((uv_4 - _e7002.xy) * vec2(aspect, 1.0));
        vec3 _e7021 = add_3;
        float _e7040 = ship_t_2;
        add_3 = (_e7021 + (((((vec3(2.0, 1.3, 0.7) * exp((-(crash_t) * 1.8))) / vec3((1.0 + (dot(dd_5, dd_5) * 25.0)))) * 0.6) * ((_e7040 > 100000000.0) ? 1.0 : 0.15)) * _e18));
    }
    vec3 _e7049 = add_3;
    float _e7065 = ship_t_2;
    add_3 = (_e7049 + ((((vec3(1.0, 0.9, 0.75) * ((st > 0.0) ? exp((-(st) * 5.0)) : 0.0)) * 0.12) * ((_e7065 > 100000000.0) ? 1.0 : 0.25)) * _e18));
    vec3 _e7074 = col_1;
    vec3 _e7075 = add_3;
    outc = (_e7074 + _e7075);
    float vg = length(((uv_4 - vec2(0.5)) * vec2(aspect, 1.0)));
    vec3 _e7085 = outc;
    outc = (_e7085 * (1.0 - ((smoothstep(0.3, 1.0, vg) * (((0.2 + (0.25 * float(present_2))) + (0.3 * sky_env_2)) + (0.15 * dust_env))) * _e18)));
    vec3 _e7105 = outc;
    vec3 _e7108 = aces((_e7105 * 0.9));
    outc = _e7108;
    vec3 _e7109 = outc;
    vec3 _e7110 = linear_to_srgb(_e7109);
    srgb = _e7110;
    vec3 _e7112 = srgb;
    vec3 _e7115 = srgb;
    srgb = mix(_e7112, (vec3(1.0) - _e7115), clamp(((open * 1.2) * _e18), 0.0, 1.0));
    float _e7122 = capture();
    if ((_e7122 > 2.5)) {
        vec2 sp_1 = floor(in_1.position.xy);
        float chk = fract(((sp_1.x + sp_1.y) * 0.5));
        float _e7135 = srgb.y;
        float _e7139 = srgb.x;
        float _e7141 = srgb.z;
        float ycc_y = ((_e7135 * 0.5) + ((_e7139 + _e7141) * 0.25));
        float _e7147 = srgb.x;
        float _e7149 = srgb.z;
        float ycc_co = (_e7147 - _e7149);
        float _e7152 = srgb.y;
        float _e7154 = srgb.x;
        float _e7156 = srgb.z;
        float ycc_cg = (_e7152 - ((_e7154 + _e7156) * 0.5));
        return vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0);
    }
    vec3 _e7171 = srgb;
    return vec4(_e7171, 1.0);
}

void main() {
    StageIn in_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    vec4 _e1 = downfall(in_);
    _fs2p_location0 = _e1;
    return;
}

