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
struct ScFlash {
    vec4 p[3];
};
struct VxFunnel {
    vec3 foot;
    vec3 top;
    vec2 vel;
    float low;
    float touch;
    float debris;
    float rope;
    float r;
    float spin;
};
struct ScVol {
    vec4 c;
    float t;
};
struct PlOut {
    vec4 c;
    vec4 e;
};
struct PlHalf {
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
const float SC_FORMED = 6.5;
const float SC_STORM0_ = 4.0;
const float SC_WAVES = 15.0;
const float SC_CONV = 24.0;
const float SC_STORM1_ = 27.85;
const float SC_FINALE = 29.0;
const float SC_CLEAR = 32.5;
const float SC_LEN = 42.0;
const uint SC_B = 16u;
const uint SC_BW = 4u;
const uint SC_NB = 140u;
const uint SC_F = 576u;
const uint VX_W = 148u;
const float VX_DT = 0.5;
const float VX_DOWN = 3.5;
const uint SC_K = 1024u;
const uint SC_I = 1192u;
const uint SC_NI = 64u;
const float SC_BASE = 80.0;
const float SC_WALL = 46.0;
const float SC_TOP = 150.0;
const float SC_TOWER = 315.0;
const float SC_ANV0_ = 270.0;
const float SC_ANV1_ = 335.0;
const float SC_LEAD = 0.09;
const float SC_SUCK = 0.16;
const float VX_ROPE = 4.0;
const float VX_RT = 11.0;

uniform sampler2D _group_0_binding_0_fs;

uniform sampler2D _group_0_binding_1_fs;

vec2 orbTopDown(vec2 uv) { return vec2(uv.x, 1.0 - uv.y); }

layout(std140) uniform Frame_block_0Fragment { Frame _group_0_binding_4_fs; };

uniform usampler2D _group_0_binding_5_fs;

uint md_len_v = 0u;

uniform sampler2D _group_0_binding_6_fs;

uniform sampler2D _group_0_binding_7_fs;

layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0;

uint md_len_read() {
    uvec2 d_8 = uvec2(textureSize(_group_0_binding_5_fs, 0).xy);
    uvec4 _e10 = texelFetch(_group_0_binding_5_fs, ivec2(0, (int(d_8.y) - 1)), 0);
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
    float f_18 = _group_0_binding_4_fs.view_params.y;
    return ((n_6 * f_18) / ((depth_1 * (f_18 - n_6)) + n_6));
}

vec3 view_position(vec2 uv_1, float depth_2) {
    vec4 ndc = vec4(((uv_1.x * 2.0) - 1.0), (1.0 - (uv_1.y * 2.0)), depth_2, 1.0);
    mat4x4 _e16 = _group_0_binding_4_fs.inverse_projection;
    vec4 p_25 = (_e16 * ndc);
    return (p_25.xyz / vec3(p_25.w));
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
    vec3 hi_1 = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi_1, lo_2, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_3 = (c_2 * 12.92);
    vec3 hi_2 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_2, lo_3, lessThanEqual(c_2, vec3(0.0031308)));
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
    vec2 f_19 = fract(p_2);
    vec2 u_8 = ((f_19 * f_19) * (vec2(3.0) - (2.0 * f_19)));
    float _e10 = hash21_(i_28);
    float _e15 = hash21_((i_28 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_28 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_28 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_8.x), mix(_e20, _e25, u_8.x), u_8.y);
}

float fbm(vec2 p_3) {
    vec2 o_4 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_4);
    vec2 q2_ = ((q1_ * 2.03) + o_4);
    vec2 q3_ = ((q2_ * 2.03) + o_4);
    vec2 q4_ = ((q3_ * 2.03) + o_4);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_29 = floor(p_4);
    vec3 f_20 = fract(p_4);
    vec3 u_9 = ((f_20 * f_20) * (vec3(3.0) - (2.0 * f_20)));
    float _e10 = hash31_(i_29);
    float _e16 = hash31_((i_29 + vec3(1.0, 0.0, 0.0)));
    float a_15 = mix(_e10, _e16, u_9.x);
    float _e24 = hash31_((i_29 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_29 + vec3(1.0, 1.0, 0.0)));
    float b_9 = mix(_e24, _e30, u_9.x);
    float _e38 = hash31_((i_29 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_29 + vec3(1.0, 0.0, 1.0)));
    float c_15 = mix(_e38, _e44, u_9.x);
    float _e52 = hash31_((i_29 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_29 + vec3(1.0, 1.0, 1.0)));
    float d_9 = mix(_e52, _e58, u_9.x);
    return mix(mix(a_15, b_9, u_9.y), mix(c_15, d_9, u_9.y), u_9.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_12 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_6 = ((q_12 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_12);
    float _e22 = vnoise3_(r_6);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_10 = ((x * 747796405u) + 2891336453u);
    uint w_5 = (((s_10 >> ((s_10 >> 28u) + 4u)) ^ s_10) * 277803737u);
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
    vec2 i_30 = floor(p_8);
    vec2 f_21 = fract(p_8);
    vec2 u_10 = ((f_21 * f_21) * (vec2(3.0) - (2.0 * f_21)));
    float _e10 = fh21_(i_30);
    float _e15 = fh21_((i_30 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_30 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_30 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_10.x), mix(_e22, _e27, u_10.x), u_10.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_31 = floor(p_10);
    vec3 f_22 = fract(p_10);
    vec3 u_11 = ((f_22 * f_22) * (vec3(3.0) - (2.0 * f_22)));
    float _e10 = fh31_(i_31);
    float _e16 = fh31_((i_31 + vec3(1.0, 0.0, 0.0)));
    float a_16 = mix(_e10, _e16, u_11.x);
    float _e24 = fh31_((i_31 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_31 + vec3(1.0, 1.0, 0.0)));
    float b_10 = mix(_e24, _e30, u_11.x);
    float _e38 = fh31_((i_31 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_31 + vec3(1.0, 0.0, 1.0)));
    float c_16 = mix(_e38, _e44, u_11.x);
    float _e52 = fh31_((i_31 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_31 + vec3(1.0, 1.0, 1.0)));
    float d_10 = mix(_e52, _e58, u_11.x);
    return mix(mix(a_16, b_10, u_11.y), mix(c_16, d_10, u_11.y), u_11.z);
}

float ffbm3_(vec3 p_11) {
    float _e1 = fvnoise3_(p_11);
    float _e11 = fvnoise3_(((p_11 * 2.07) + vec3(5.1, 1.3, 7.7)));
    return ((0.62 * _e1) + (0.38 * _e11));
}

vec3 lava_ramp(float x_1) {
    vec3 c_4 = vec3(0.0);
    float h_2 = clamp(x_1, 0.0, 1.0);
    c_4 = mix(vec3(0.02, 0.0, 0.0), vec3(0.7, 0.05, 0.0), smoothstep(0.0, 0.3, h_2));
    vec3 _e15 = c_4;
    c_4 = mix(_e15, vec3(1.0, 0.38, 0.02), smoothstep(0.25, 0.55, h_2));
    vec3 _e24 = c_4;
    c_4 = mix(_e24, vec3(1.0, 0.85, 0.35), smoothstep(0.5, 0.8, h_2));
    vec3 _e33 = c_4;
    c_4 = mix(_e33, vec3(1.0, 1.0, 1.0), smoothstep(0.8, 1.0, h_2));
    vec3 _e42 = c_4;
    return _e42;
}

vec3 gold_ramp(float x_2) {
    vec3 c_5 = vec3(0.0);
    float h_3 = clamp(x_2, 0.0, 1.0);
    c_5 = mix(vec3(0.12, 0.05, 0.0), vec3(0.85, 0.45, 0.05), smoothstep(0.0, 0.3, h_3));
    vec3 _e15 = c_5;
    c_5 = mix(_e15, vec3(1.0, 0.82, 0.3), smoothstep(0.25, 0.6, h_3));
    vec3 _e24 = c_5;
    c_5 = mix(_e24, vec3(1.0, 0.98, 0.9), smoothstep(0.6, 1.0, h_3));
    vec3 _e33 = c_5;
    return _e33;
}

vec3 plasma_ramp(float x_3) {
    vec3 c_6 = vec3(0.0);
    float h_4 = clamp(x_3, 0.0, 1.0);
    c_6 = mix(vec3(0.0), vec3(0.35, 0.08, 0.6), smoothstep(0.05, 0.3, h_4));
    vec3 _e13 = c_6;
    c_6 = mix(_e13, vec3(0.3, 0.6, 2.2), smoothstep(0.25, 0.55, h_4));
    vec3 _e22 = c_6;
    c_6 = mix(_e22, vec3(1.2, 2.0, 3.0), smoothstep(0.5, 0.8, h_4));
    vec3 _e31 = c_6;
    c_6 = mix(_e31, vec3(4.0, 4.0, 4.2), smoothstep(0.8, 1.0, h_4));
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
    float c_17 = cos(_e0);
    float s_11 = sin(_e0);
    return vec4(c_17, s_11, -(s_11), c_17);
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
    float u_12 = clamp((dot(ap, dir_1) / len_2), 0.0, 1.0);
    float _e23 = bolt_disp(len_2, u_12, seed_1, tq_1);
    float off_1 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_12 * len_2));
    float d_11 = length(vec2(off_1, along));
    float w_6 = (wid * (1.0 - (0.75 * u_12)));
    float core_3 = exp(-(pow((d_11 / w_6), 2.0)));
    float g = (1.0 / (1.0 + pow((d_11 / (w_6 * 3.0)), 2.0)));
    return vec3(core_3, (g * g), u_12);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_13 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_12 = length((p_14 - (a_2 + (ab_1 * u_13))));
    float ww = (w * (1.0 - (0.65 * u_13)));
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
    vec3 q_15 = (d_2 * 140.0);
    vec3 f_23 = (fract(q_15) - vec3(0.5));
    float _e11 = fh31_((floor(q_15) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_23, f_23)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
    vec3 tint = mix(vec3(0.7, 0.8, 1.25), vec3(1.25, 0.9, 0.7), fract((_e11 * 91.0)));
    float _e46 = ffbm3_(((d_2 * 2.6) + vec3((seed_2 * 0.01))));
    float _e54 = ffbm3_(((d_2 * 6.0) - vec3(2.0, 0.0, 1.0)));
    vec3 haze_2 = ((vec3(0.1, 0.02, 0.17) * smoothstep(0.4, 0.85, _e46)) + (vec3(0.02, 0.04, 0.13) * smoothstep(0.5, 0.9, _e54)));
    return ((tint * star) + haze_2);
}

vec3 disk_ramp(float x_5) {
    vec3 c_8 = vec3(0.0);
    float h_5 = clamp(x_5, 0.0, 1.0);
    c_8 = mix(vec3(0.0), vec3(0.7, 0.07, 0.02), smoothstep(0.0, 0.25, h_5));
    vec3 _e13 = c_8;
    c_8 = mix(_e13, vec3(2.4, 0.75, 0.12), smoothstep(0.2, 0.5, h_5));
    vec3 _e22 = c_8;
    c_8 = mix(_e22, vec3(3.4, 2.5, 1.35), smoothstep(0.45, 0.75, h_5));
    vec3 _e31 = c_8;
    c_8 = mix(_e31, vec3(3.2, 3.6, 5.0), smoothstep(0.75, 1.0, h_5));
    vec3 _e40 = c_8;
    return _e40;
}

vec3 bh_scene(vec2 uvs, vec3 dir, float seed_3, float sky_env, float dim) {
    vec4 _e8 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uvs)), 0.0);
    vec3 _e10 = srgb_to_linear(_e8.xyz);
    vec3 c_18 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_18, _e14, (sky_env * 0.94));
    }
    return c_18;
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
    float c_19 = cos(ang_1);
    float s_12 = sin(ang_1);
    return (((v_3 * c_19) + (cross(a_3, v_3) * s_12)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_19)));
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
    float s_13 = (min(ft, BH_END) - _e24);
    if ((s_13 <= 0.0)) {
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
    float ub = (s_13 / T_in);
    float l0_2 = (_e33 ? 2.0 : 1.0);
    float lag_2 = (((_e32 + l0_2) / _e32) * sqrt(((_e32 + l0_2) / _e32)));
    float u_14 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_14);
    float th = (_e31 - (((3.0 + (3.0 * _e37)) * u_14) * u_14));
    float lift = smoothstep(0.0, 0.45, u_14);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th), 0.0, sin(th)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_14));
    vec3 dp = (H_1 + (((E1_ * cos(th)) + (E2_ * sin(th))) * _e89));
    c_10 = (mix(gp, dp, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_13);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_14, lag_2);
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
        vec3 tdir = ((E1_ * sin(th)) - (E2_ * cos(th)));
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
    pc.tide = vec4(_e32, l0_2, u_14, lag_2);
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
    float t0_1 = max((tc - infl), 0.0);
    if ((b_11 < infl)) {
        local_9 = ((tc + infl) > 0.0);
    } else {
        local_9 = false;
    }
    bool _e54 = local_9;
    if (_e54) {
        local_10 = (scene_len > t0_1);
    } else {
        local_10 = false;
    }
    bool _e59 = local_10;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_1) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_1;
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
                float r_7 = length(_e89);
                float _e91 = rmin;
                rmin = min(_e91, r_7);
                if ((r_7 < 1.0)) {
                    captured = true;
                    break;
                }
                if ((r_7 > 12.5)) {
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
                float dt_2 = clamp(((r_7 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_ = (r_7 * r_7);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_7))) * dt_2)));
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
                    vec3 x_10 = mix(prev, _e155, (s0_ / (s0_ - s1_)));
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
                        vec2 q_16 = vec2(((dx.x * cos(rot)) - (dx.y * sin(rot))), ((dx.x * sin(rot)) + (dx.y * cos(rot))));
                        float _e197 = fbm(((q_16 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge = (smoothstep(2.34, 2.9899998, dr) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr)));
                        vec3 tdir_1 = normalize(cross(n_1, x_10));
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
    vec3 i_32 = floor(p_15);
    vec3 f_24 = (p_15 - i_32);
    vec3 u_15 = (((f_24 * f_24) * f_24) * ((f_24 * ((f_24 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_32);
    float n000_ = dot(_e15, f_24);
    vec3 _e22 = grad3_((i_32 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_24 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_32 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_24 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_32 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_24 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_32 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_24 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_32 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_24 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_32 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_24 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_32 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_24 - vec3(1.0, 1.0, 1.0)));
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
    vec2 i_33 = floor(p_17);
    vec2 f_25 = (p_17 - i_33);
    vec2 u_16 = (((f_25 * f_25) * f_25) * ((f_25 * ((f_25 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_33);
    float a_18 = dot(_e15, f_25);
    vec2 _e21 = grad2_((i_33 + vec2(1.0, 0.0)));
    float b_12 = dot(_e21, (f_25 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_33 + vec2(0.0, 1.0)));
    float c_20 = dot(_e31, (f_25 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_33 + vec2(1.0, 1.0)));
    float d_14 = dot(_e41, (f_25 - vec2(1.0, 1.0)));
    return ((mix(mix(a_18, b_12, u_16.x), mix(c_20, d_14, u_16.x), u_16.y) * 0.9) + 0.5);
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
    uint i_34 = uint(fi_4);
    uint s_14 = uint(seed_11);
    float _e5 = mh(i_34, s_14, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_34, s_14, 6u);
        uint c_21 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_21, s_14, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_21, s_14, 2u);
        float cr_1 = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_34, s_14, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_34, s_14, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr_1) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_21, s_14, 3u);
        float _e54 = mh(i_34, s_14, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_34, s_14, 1u);
    float a_19 = (_e60 * TAU);
    float _e65 = mh(i_34, s_14, 2u);
    float r_8 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_34, s_14, 3u);
    return vec3((cos(a_19) * r_8), (sin(a_19) * r_8), (2.5 + (9.5 * _e75)));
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
    float t_23 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_23) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_23) - (a_5 + (ab_2 * _e37)))), t_23, _e42);
}

float ms_sweep(float t_1) {
    float s_15 = clamp(((t_1 - MS_SWEEP0_) / 9.0), 0.0, 1.0);
    return ((s_15 * s_15) * (3.0 - (2.0 * s_15)));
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
        float lead_1 = (((MS_FAR * u_17) * u_17) * u_17);
        float lag_3 = (MS_FAR * pow(u_17, 4.5));
        if (up_2) {
            float _e23 = f.y0_;
            f.y0_ = (_e23 + lag_3);
            f.sy = (1.0 + ((lead_1 - lag_3) / MS_TOP));
        } else {
            f.shift = lag_3;
            f.px = -560.0;
            f.sx = (1.0 + ((lead_1 - lag_3) / 1120.0));
        }
        MsFrame _e40 = f;
        return _e40;
    }
    float ta_2 = max((t_2 - MS_ARRIVE), 0.0);
    far_1 = (MS_COAST * exp((-(ta_2) / 1.3)));
    if ((style_1 == 2)) {
        float s_16 = (1.0 + (70.0 * exp((-(ta_2) * 13.0))));
        if (up_2) {
            f.sy = s_16;
        } else {
            f.sx = s_16;
            f.px = MS_HL;
            f.sz = (1.0 / (1.0 + ((s_16 - 1.0) * 0.3)));
        }
    } else {
        if ((style_1 == 1)) {
            float u_18 = clamp((ta_2 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_18), 4.0)));
            float s_17 = max((1.0 - pow((1.0 - u_18), 2.2)), 0.002);
            f.sx = s_17;
            f.sz = s_17;
            f.sy = s_17;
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
    vec2 size = vec2(((_e10 > 0.45) ? 24.0 : 48.0), ((_e10 > 0.75) ? 24.0 : 48.0));
    vec2 c_22 = floor((q_6 / size));
    vec2 fr = (q_6 - (c_22 * size));
    float e_2 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_2)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_22 * vec2(1.0, 1.7)) + (size * 0.37)));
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
    float glow_2 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_17, fp_3);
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
            float fl_4 = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl_4) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl_4)) * 34.0) / max(1.0, fp_3)))));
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
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin_1)), clamp((1.6 - (fp_3 / 1.5)), 0.0, 1.0)));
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
        emit = (_e667 + ((green * _e668) * glow_2));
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
                float d_15 = length((q_17 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_15, 0.45, fp_3);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx = floor((q_17.x / 40.0));
            float lx = ((cx * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_16 = length((q_17 - vec2(lx, (sign(q_17.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx * 0.11))));
            vec3 rc = ((q_17.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_16, 1.3, fp_3);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_4 = (q_17 - vec2(70.0, 0.0));
            float re = length(e_4);
            float ae = atan(e_4.y, e_4.x);
            float ke = floor(((ae / 1.0471976) + 0.5));
            float de = length((e_4 - (vec2(cos((ke * 1.0471976)), sin((ke * 1.0471976))) * 30.0)));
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
            emit = (_e905 + ((green * (_e909 + _e913)) * glow_2));
        } else {
            if ((h.kind == 6)) {
                vec2 hq = (q_17 - vec2(-290.0, 0.0));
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
                    int k_16 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_17 + vec2(1.0, 0.0)), k_16);
                    float _e1017 = ms_tier((q_17 - vec2(1.0, 0.0)), k_16);
                    float _e1023 = ms_tier((q_17 + vec2(0.0, 1.0)), k_16);
                    float _e1028 = ms_tier((q_17 - vec2(0.0, 1.0)), k_16);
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
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_3 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_3));
                float _e1125 = fh21_(vec2(floor((u_20 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_20 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_20 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_20 / 3.5)) - 0.5)), 0.3));
                vec3 _e1173 = emit;
                emit = (_e1173 + (((((vec3(0.45, 1.5, 0.5) * win) * clamp((1.6 - (fp_3 / 2.5)), 0.0, 1.0)) * boost) * on_1) * ((h.kind == 7) ? 2.0 : 1.0)));
                vec3 _e1195 = emit;
                float _e1200 = ms_line((MS_TOP - h.h), 0.8, fp_3);
                emit = (_e1195 + (((green * _e1200) * glow_2) * ((h.kind == 3) ? 1.0 : 0.0)));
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
                    emit = (_e1254 + (((green * _e1260) * (0.4 + glow_2)) * 1.5));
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
                    float r_10 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_17.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_17 = length(vec2((q_17.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_36 = (d_17 < (r_10 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_17, r_10)));
                        float _e1323 = ms_line((d_17 - r_10), 1.5, fp_3);
                        float bell = ((_e1323 * 1.5) + ((1.0 - smoothstep((r_10 * 0.2), r_10, d_17)) * 1.2));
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
    vec3 r_11 = reflect(rd_5, n_7);
    float cosv = max(dot(-(rd_5), n_7), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_11, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_11, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_7, sun_1), 0.0)) * 4.0);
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
                float a_21 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_21) * 30.0)), (sin(a_21) * 30.0)));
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
            float vis_3 = (_e160 ? 0.2 : 1.0);
            vec3 _e164 = add_1;
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_1), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_1))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_1 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

float sc_w(uint i_11) {
    uint _e1 = md_len();
    if ((i_11 >= _e1)) {
        return 0.0;
    }
    uint _e4 = md_at(i_11);
    return uintBitsToFloat(_e4);
}

bool sc_have() {
    uint _e0 = md_len();
    return (_e0 > SC_K);
}

float smin(float a_8, float b_6, float k_9) {
    float h_6 = clamp((0.5 + ((0.5 * (b_6 - a_8)) / k_9)), 0.0, 1.0);
    return (mix(b_6, a_8, h_6) - ((k_9 * h_6) * (1.0 - h_6)));
}

vec3 pl_ray_seg(vec3 rd_7, vec3 a_9, vec3 b_7, float lo, float hi) {
    float s_3 = 0.0;
    vec3 ab_4 = (b_7 - a_9);
    float l2_2 = max(dot(ab_4, ab_4), 1e-6);
    float rab_1 = dot(rd_7, ab_4);
    float den_2 = (l2_2 - (rab_1 * rab_1));
    s_3 = clamp(((den_2 > 1e-6) ? (((rab_1 * dot(rd_7, a_9)) - dot(a_9, ab_4)) / den_2) : 0.0), lo, hi);
    float _e23 = s_3;
    float t_24 = max(dot(rd_7, (a_9 + (ab_4 * _e23))), 0.0);
    s_3 = clamp((dot(((rd_7 * t_24) - a_9), ab_4) / l2_2), lo, hi);
    float _e35 = s_3;
    float _e40 = s_3;
    return vec3(length(((rd_7 * t_24) - (a_9 + (ab_4 * _e35)))), t_24, _e40);
}

float pl_dome(vec3 p_20) {
    float hmax = 0.0;
    uint c_12 = 0u;
    vec3 b_13 = floor((p_20 - vec3(0.5)));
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
            vec3 cell_1 = (b_13 + o_5);
            uvec3 q_18 = uvec3(ivec3(cell_1));
            uint _e35 = pcg((q_18.z + 81u));
            uint _e37 = pcg((q_18.y ^ _e35));
            uint _e39 = pcg((q_18.x ^ _e37));
            vec3 jit = ((vec3(float((_e39 & 1023u)), float(((_e39 >> 10u) & 1023u)), float(((_e39 >> 20u) & 1023u))) * 0.00068426196) + vec3(0.15));
            uint _e59 = pcg(_e39);
            float sz = (0.7 + ((0.55 * float((_e59 & 1023u))) / 1023.0));
            vec3 e_5 = ((cell_1 + jit) - p_20);
            float _e71 = hmax;
            hmax = max(_e71, (sz * sqrt(clamp((1.0 - ((dot(e_5, e_5) * 1.7) / (sz * sz))), 0.0, 1.0))));
        }
    }
    float _e86 = hmax;
    return _e86;
}

vec3 pl_rot(int k_10, vec3 p_21) {
    if ((k_10 == 0)) {
        return (mat3x3(vec3(-0.0014, 0.9977, -0.0674), vec3(-0.2224, -0.066, -0.9727), vec3(-0.975, 0.0136, 0.222)) * p_21);
    }
    return (mat3x3(vec3(-0.6616, 0.1124, 0.7414), vec3(-0.4826, -0.8205, -0.3063), vec3(0.5739, -0.5605, 0.5971)) * p_21);
}

vec2 rot2_(vec2 v_6, float a_10) {
    float c_23 = cos(a_10);
    float s_18 = sin(a_10);
    return vec2(((c_23 * v_6.x) - (s_18 * v_6.y)), ((s_18 * v_6.x) + (c_23 * v_6.y)));
}

float sc_form(float t_4) {
    return smoothstep(0.0, SC_FORMED, t_4);
}

float sc_fade(float t_5) {
    return (1.0 - smoothstep(SC_CLEAR, 41.0, t_5));
}

float sc_deck_r(float t_6) {
    return (70.0 + (230.0 * smoothstep(0.2, 8.0, t_6)));
}

float sc_anvil_r(float t_7) {
    return (-40.0 + (340.0 * smoothstep(3.5, 13.0, t_7)));
}

float sc_rain(float t_8) {
    return (smoothstep(3.5, 8.0, t_8) * (1.0 - smoothstep(31.5, 35.5, t_8)));
}

float sc_base(float r_5) {
    return mix(SC_BASE, SC_WALL, (1.0 - smoothstep(28.0, 70.0, r_5)));
}

float sc_shape(vec3 q_7, float t_9) {
    float r_12 = length(q_7.xz);
    float _e4 = sc_form(t_9);
    float _e5 = sc_base(r_12);
    float base_3 = (_e5 + (14.0 * (1.0 - _e4)));
    float tower = (1.0 - smoothstep(80.0, 175.0, r_12));
    float full = mix(SC_TOP, SC_TOWER, (tower * smoothstep(1.0, 6.2, t_9)));
    float top_1 = (base_3 + ((full - base_3) * (0.3 + (0.7 * smoothstep(0.0, 4.4, t_9)))));
    float _e40 = sc_deck_r(t_9);
    float deck_1 = min((min((q_7.y - base_3), (top_1 - q_7.y)) / 14.0), ((_e40 - r_12) / 45.0));
    vec2 qa = (q_7.xz - vec2((80.0 * _e4), (10.0 * _e4)));
    float ra = length((qa * vec2(0.8, 1.0)));
    float _e57 = sc_anvil_r(t_9);
    float sag = (18.0 * (1.0 - smoothstep(0.0, _e57, ra)));
    float anv = (min((min((q_7.y - ((SC_ANV0_ + (12.0 * smoothstep(0.3, 1.0, (ra / _e57)))) - sag)), ((SC_ANV1_ - (14.0 * smoothstep(0.4, 1.0, (ra / _e57)))) - q_7.y)) / 12.0), ((_e57 - ra) / 60.0)) - (3.0 * (1.0 - smoothstep(3.5, 5.8, t_9))));
    float _e109 = sc_fade(t_9);
    return ((max(deck_1, anv) - (1.8 * (1.0 - smoothstep(0.0, 3.0, t_9)))) - (9.0 * pow((1.0 - _e109), 1.3)));
}

vec2 sc_den(vec3 q_8, float t_10, bool fine) {
    float d_6 = 0.0;
    float crown = 0.5;
    bool local_60 = false;
    bool local_61 = false;
    float _e3 = sc_shape(q_8, t_10);
    if ((_e3 < -2.6)) {
        return vec2(0.0, 0.0);
    }
    float r_13 = length(q_8.xz);
    float low = (1.0 - smoothstep(SC_TOP, SC_ANV0_, q_8.y));
    float ang_5 = ((((0.12 * t_10) * 60.0) / (60.0 + r_13)) * low);
    vec2 _e27 = rot2_(q_8.xz, -(ang_5));
    vec3 qr = vec3(_e27, q_8.y).xzy;
    vec3 boil = vec3(0.0, (-0.9 * t_10), 0.0);
    vec3 _e39 = pl_rot(0, (qr * 0.013333334));
    float _e43 = gnoise3_((_e39 + (boil * 0.013333334)));
    vec3 _e47 = pl_rot(1, (qr * 0.037037037));
    float _e54 = gnoise3_((_e47 + vec3(3.1, (-0.03 * t_10), 7.7)));
    d_6 = ((_e3 + ((_e43 - 0.5) * 2.6)) + ((_e54 - 0.5) * 1.2));
    float tw = ((1.0 - smoothstep(80.0, 180.0, r_13)) * smoothstep(130.0, 170.0, q_8.y));
    if (fine) {
        float _e80 = d_6;
        local_60 = (_e80 > -1.2);
    } else {
        local_60 = false;
    }
    bool _e84 = local_60;
    if (_e84) {
        float _e87 = d_6;
        local_61 = (_e87 < 1.0);
    } else {
        local_61 = false;
    }
    bool _e91 = local_61;
    if (_e91) {
        if ((tw > 0.01)) {
            vec3 _e100 = pl_rot(0, ((qr + (boil * 1.3)) * 0.041666668));
            float _e101 = pl_dome(_e100);
            crown = _e101;
            float _e102 = d_6;
            float _e103 = crown;
            d_6 = (_e102 + (((_e103 - 0.45) * 1.8) * tw));
        }
        float _e118 = gnoise3_(((qr * 0.125) + vec3(0.0, (-0.12 * t_10), 0.0)));
        float _e119 = d_6;
        d_6 = (_e119 + ((_e118 - 0.5) * 0.7));
    }
    float _e125 = sc_base(r_13);
    float scud = (((1.0 - smoothstep(30.0, 110.0, r_13)) * smoothstep((_e125 - 26.0), (_e125 - 4.0), q_8.y)) * (1.0 - smoothstep((_e125 - 4.0), (_e125 + 4.0), q_8.y)));
    if ((scud > 0.01)) {
        vec2 _e157 = rot2_(q_8.xz, (((-0.3 * t_10) * 50.0) / (50.0 + r_13)));
        vec3 qs = vec3(_e157, q_8.y).xzy;
        float _e168 = gnoise3_(((qs * 0.071428575) + vec3(5.0, 0.0, 1.0)));
        float _e169 = d_6;
        float _e175 = sc_form(t_10);
        d_6 = max(_e169, ((((_e168 - 0.62) * 6.0) * scud) * _e175));
    }
    float _e178 = d_6;
    float _e182 = sc_fade(t_10);
    float _e184 = crown;
    return vec2((clamp((_e178 * 0.9), 0.0, 1.0) * _e182), _e184);
}

void sc_keep(inout ScFlash fl, vec4 fp_2) {
    int lo_1 = 0;
    float _e7 = fl.p[1].w;
    int _e9 = lo_1;
    float _e12 = fl.p[_e9].w;
    if ((_e7 < _e12)) {
        lo_1 = 1;
    }
    float _e18 = fl.p[2].w;
    int _e20 = lo_1;
    float _e23 = fl.p[_e20].w;
    if ((_e18 < _e23)) {
        lo_1 = 2;
    }
    int _e28 = lo_1;
    float _e31 = fl.p[_e28].w;
    if ((fp_2.w > _e31)) {
        vec4 _e37 = fl.p[0];
        int _e38 = lo_1;
        fl.p[0] = ((_e38 == 0) ? fp_2 : _e37);
        vec4 _e46 = fl.p[1];
        int _e47 = lo_1;
        fl.p[1] = ((_e47 == 1) ? fp_2 : _e46);
        vec4 _e55 = fl.p[2];
        int _e56 = lo_1;
        fl.p[2] = ((_e56 == 2) ? fp_2 : _e55);
        return;
    } else {
        return;
    }
}

float sc_stroke(float a_11, uint n_2) {
    bool local_62 = false;
    float s_4 = 0.0;
    float ts = 0.0;
    uint k_11 = 0u;
    if (!((a_11 < 0.0))) {
        local_62 = (a_11 > 1.0);
    } else {
        local_62 = true;
    }
    bool _e10 = local_62;
    if (_e10) {
        return 0.0;
    }
    uint count = (2u + (n_2 % 3u));
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            uint _e68 = k_11;
            k_11 = (_e68 + 1u);
        }
        loop_init_8 = false;
        uint _e22 = k_11;
        if ((_e22 <= count)) {
        } else {
            break;
        }
        {
            uint _e26 = k_11;
            uint _e28 = pcg(((n_2 * 13u) + _e26));
            float h_7 = (float((_e28 & 1023u)) / 1023.0);
            uint _e38 = k_11;
            float dk = ((_e38 == 0u) ? 0.0 : (0.05 + (0.1 * h_7)));
            float _e43 = ts;
            ts = (_e43 + dk);
            float _e45 = s_4;
            uint _e50 = k_11;
            float _e55 = ts;
            float _e64 = ts;
            s_4 = (_e45 + ((((_e50 == 0u) ? 1.0 : (0.55 + (0.35 * h_7))) * exp((-(max((a_11 - _e55), 0.0)) / 0.045))) * step(_e64, a_11)));
        }
    }
    float _e71 = s_4;
    return (_e71 + (0.1 * exp((-(a_11) / 0.35))));
}

float sc_snap(float a_12, uint n_3) {
    bool local_63 = false;
    if (!((a_12 < 0.0))) {
        local_63 = (a_12 > 0.5);
    } else {
        local_63 = true;
    }
    bool _e10 = local_63;
    if (_e10) {
        return 0.0;
    }
    float re_1 = (((((n_3 & 3u) == 0u) ? 0.5 : 0.0) * exp((-(max((a_12 - 0.055), 0.0)) / 0.025))) * step(0.055, a_12));
    return ((exp((-(a_12) / 0.03)) + re_1) + (0.12 * exp((-(a_12) / 0.1))));
}

bool sc_is_run(float t_11) {
    return (t_11 > SC_STORM1_);
}

float sc_hush(float t_12) {
    float tf_1 = (t_12 - SC_FINALE);
    return ((tf_1 < 0.0) ? smoothstep(-0.16, -0.13, tf_1) : 0.0);
}

float sc_hushcut(float t_13) {
    return (1.0 - smoothstep(28.84, 28.87, t_13));
}

bool sc_arc(uint i_12, uint seed_17) {
    float _e3 = mh(i_12, seed_17, 122u);
    return (_e3 < 0.4);
}

vec3 sc_arc_root(vec3 f_9, uint i_13, uint seed_18) {
    float _e7 = mh(i_13, seed_18, 123u);
    float a_22 = (atan(f_9.z, f_9.x) + (0.8 * (_e7 - 0.5)));
    float _e14 = mh(i_13, seed_18, 124u);
    float rr_1 = (50.0 + (35.0 * _e14));
    float _e21 = sc_base(rr_1);
    return vec3((cos(a_22) * rr_1), (_e21 + 2.0), (sin(a_22) * rr_1));
}

vec3 sc_arc_bend(vec3 f_10, vec3 root, uint i_14, uint seed_19) {
    float _e5 = mh(i_14, seed_19, 125u);
    float k_17 = (0.3 + (0.2 * _e5));
    float _e16 = mh(i_14, seed_19, 126u);
    return vec3(mix(f_10.x, root.x, k_17), mix(f_10.y, root.y, (0.7 + (0.15 * _e16))), mix(f_10.z, root.z, k_17));
}

float sc_leader(float a_13) {
    return clamp(((a_13 + SC_LEAD) / SC_LEAD), 0.0, 1.0);
}

vec4 sc_bolt(uint i_15) {
    uint o_6 = (SC_B + (SC_BW * i_15));
    float _e7 = sc_w((o_6 + 1u));
    float _e10 = sc_w((o_6 + 3u));
    float _e13 = sc_w((o_6 + 2u));
    float _e14 = sc_w(o_6);
    return vec4(_e7, _e10, _e13, _e14);
}

uint sc_first(float t_14) {
    uint s_19 = uint(clamp(floor(t_14), 0.0, 63.0));
    uint _e8 = md_len();
    if (((SC_I + s_19) >= _e8)) {
        return 0u;
    }
    uint _e13 = md_at((SC_I + s_19));
    return _e13;
}

float sc_size(float t_15) {
    return (mix(0.45, 1.0, smoothstep(SC_STORM0_, SC_WAVES, t_15)) * (1.0 + (0.2 * smoothstep(SC_CONV, SC_FINALE, t_15))));
}

float sc_conv(float t_16) {
    return smoothstep(SC_CONV, SC_FINALE, t_16);
}

bool sc_positive(uint i_16, uint seed_20) {
    float _e3 = mh(i_16, seed_20, 90u);
    return (_e3 < 0.08);
}

vec3 sc_root(vec3 f_11, uint i_17, uint seed_21, float t_17) {
    vec3 root_1 = vec3(0.0);
    float _e6 = mh(i_17, seed_21, 81u);
    float a_23 = (TAU * _e6);
    float r_14 = length(f_11.xz);
    float _e15 = mh(i_17, seed_21, 82u);
    float _e18 = sc_base(r_14);
    float _e26 = mh(i_17, seed_21, 82u);
    root_1 = vec3((f_11.x + ((22.0 * cos(a_23)) * _e15)), (_e18 + 4.0), (f_11.z + ((22.0 * sin(a_23)) * _e26)));
    bool _e31 = sc_positive(i_17, seed_21);
    if (_e31) {
        vec2 out_ = (f_11.xz / vec2(max(r_14, 1.0)));
        root_1 = vec3((f_11.x + (out_.x * 45.0)), 262.0, (f_11.z + (out_.y * 45.0)));
    }
    vec3 knot = vec3((9.0 * cos(a_23)), 54.0, (9.0 * sin(a_23)));
    vec3 _e57 = root_1;
    float _e58 = sc_conv(t_17);
    return mix(_e57, knot, (0.9 * pow(_e58, 1.2)));
}

float sc_lin(float x_8, float s_5) {
    float i_35 = floor(x_8);
    float f_26 = (x_8 - i_35);
    float _e5 = fh21_(vec2(i_35, s_5));
    float _e9 = fh21_(vec2((i_35 + 1.0), s_5));
    return ((mix(_e5, _e9, f_26) * 2.0) - 1.0);
}

float sc_kink(float u_7, float s_6, float fq) {
    float v_7 = (u_7 * fq);
    float _e6 = sc_lin((v_7 * 4.0), s_6);
    float _e13 = sc_lin((v_7 * 11.0), (s_6 + 1.7));
    float _e21 = sc_lin((v_7 * 29.0), (s_6 + 3.1));
    float _e29 = sc_lin((v_7 * 70.0), (s_6 + 5.3));
    return (((((0.11 * _e6) + (0.05 * _e13)) + (0.024 * _e21)) + (0.011 * _e29)) / sqrt(fq));
}

vec3 sc_channel(vec2 px_2, vec2 sa, vec2 sb, float s_7, float w_4, bool pin, float fq_1) {
    vec2 ab_5 = (sb - sa);
    float L_2 = max(length(ab_5), 1.0);
    vec2 dir_2 = (ab_5 / vec2(L_2));
    vec2 nrm_1 = vec2(-(dir_2.y), dir_2.x);
    vec2 ap_1 = (px_2 - sa);
    float u_21 = clamp((dot(ap_1, dir_2) / L_2), 0.0, 1.0);
    float env_1 = ((pin ? (sqrt(max((1.0 - u_21), 0.0)) * 1.15) : 1.0) * smoothstep(0.0, 0.04, u_21));
    float _e36 = sc_kink(u_21, s_7, fq_1);
    float k0_ = (_e36 * env_1);
    float _e40 = sc_kink((u_21 + 0.002), s_7, fq_1);
    float k1_ = (_e40 * env_1);
    float slope = ((k1_ - k0_) / 0.002);
    float off_2 = ((dot(ap_1, nrm_1) - (k0_ * L_2)) / sqrt((1.0 + (slope * slope))));
    float along_1 = (dot(ap_1, dir_2) - (u_21 * L_2));
    float d_18 = length(vec2(off_2, along_1));
    float core_4 = exp(-(pow((d_18 / w_4), 2.0)));
    float g_2 = (1.0 / (1.0 + pow((d_18 / (w_4 * 9.0)), 2.0)));
    return vec3(core_4, (g_2 * g_2), u_21);
}

vec2 sc_draw_bolt(vec2 px_3, vec3 a_14, vec3 b_8, float seed_22, float wmul, float lead, float scene_len_3) {
    bool local_64 = false;
    float core_1 = 0.0;
    float glow = 0.0;
    int j_1 = 0;
    vec3 _e7 = project_rel(a_14);
    vec3 _e8 = project_rel(b_8);
    if (!((_e7.z < 0.0))) {
        local_64 = (_e8.z < 0.0);
    } else {
        local_64 = true;
    }
    bool _e19 = local_64;
    if (_e19) {
        return vec2(0.0);
    }
    vec4 _e24 = _group_0_binding_4_fs.resolution;
    vec2 res = _e24.xy;
    vec2 sa_1 = (_e7.xy * res);
    vec2 sb_1 = (_e8.xy * res);
    vec2 ab_6 = (sb_1 - sa_1);
    float L_3 = max(length(ab_6), 1.0);
    float dist = length((0.5 * (a_14 + b_8)));
    float _e42 = _group_0_binding_4_fs.view_params.w;
    float focal = (res.y / (2.0 * tan((_e42 * 0.5))));
    float w_11 = (clamp(((0.35 * focal) / dist), 0.7, 4.0) * wmul);
    float u0_ = clamp((dot((px_3 - sa_1), ab_6) / (L_3 * L_3)), 0.0, 1.0);
    if ((length((px_3 - (sa_1 + (ab_6 * u0_)))) > ((0.45 * L_3) + (40.0 * w_11)))) {
        return vec2(0.0);
    }
    float la = length(a_14);
    float lb = length(b_8);
    float fq_2 = max((length((a_14 - b_8)) / 100.0), 1.0);
    vec3 _e82 = sc_channel(px_3, sa_1, sb_1, seed_22, w_11, true, fq_2);
    float seen = (((scene_len_3 > (mix(la, lb, _e82.z) - 3.0)) ? 1.0 : 0.0) * smoothstep((lead + 0.01), (lead - 0.01), _e82.z));
    core_1 = (_e82.x * seen);
    glow = (_e82.y * seen);
    vec2 dir_3 = (ab_6 / vec2(L_3));
    vec2 nrm_2 = vec2(-(dir_3.y), dir_3.x);
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            int _e234 = j_1;
            j_1 = (_e234 + 1);
        }
        loop_init_9 = false;
        int _e112 = j_1;
        if ((_e112 < 5)) {
        } else {
            break;
        }
        {
            int _e115 = j_1;
            float fj = float(_e115);
            float hu = fract(((seed_22 * 0.618) + (fj * 0.377)));
            float u_22 = (0.1 + (0.62 * fract((hu + (fj * 0.21)))));
            if ((u_22 > lead)) {
                continue;
            }
            float _e134 = sc_kink(u_22, seed_22, fq_2);
            vec2 root_3 = ((sa_1 + (ab_6 * u_22)) + ((((nrm_2 * _e134) * sqrt((1.0 - u_22))) * 1.15) * L_3));
            float side = ((fract(((seed_22 * 0.71) + (fj * 0.53))) > 0.5) ? 1.0 : -1.0);
            vec2 bdir = normalize((dir_3 + ((nrm_2 * side) * (0.55 + (0.6 * fract(((seed_22 * 1.3) + (fj * 0.7))))))));
            float len_3 = ((L_3 * (0.12 + (0.22 * fract(((seed_22 * 0.9) + (fj * 0.77)))))) * (1.0 - (0.5 * u_22)));
            vec3 _e195 = sc_channel(px_3, root_3, (root_3 + (bdir * len_3)), ((seed_22 + 7.0) + (fj * 3.3)), (w_11 * 0.55), false, fq_2);
            float grown = smoothstep((_e195.z - 0.02), (_e195.z + 0.02), ((lead - u_22) * 3.0));
            float fade = pow((1.0 - _e195.z), 1.6);
            float fs = ((((scene_len_3 > (mix(la, lb, (u_22 + (_e195.z * 0.25))) - 3.0)) ? 1.0 : 0.0) * grown) * fade);
            float _e224 = core_1;
            core_1 = (_e224 + (_e195.x * fs));
            float _e228 = glow;
            glow = (_e228 + ((_e195.y * fs) * 0.7));
        }
    }
    float _e237 = core_1;
    float _e238 = glow;
    return vec2(_e237, _e238);
}

VxFunnel vx_at(uint k_12, float t_18, vec3 C) {
    VxFunnel f_12 = VxFunnel(vec3(0.0), vec3(0.0), vec2(0.0), 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    bool local_65 = false;
    uint o_7 = (SC_F + (VX_W * k_12));
    float _e8 = sc_w(o_7);
    float _e11 = sc_w((o_7 + 1u));
    float _e14 = sc_w((o_7 + 2u));
    int n_8 = max(int((_e14 + 0.5)), 1);
    float u_23 = clamp(((t_18 - _e8) / VX_DT), 0.0, float((n_8 - 1)));
    int i_36 = min(int(floor(u_23)), max((n_8 - 2), 0));
    float fr_1 = (u_23 - float(i_36));
    uint a_24 = ((o_7 + 4u) + (3u * uint(i_36)));
    uint b_14 = ((o_7 + 4u) + (3u * uint(min((i_36 + 1), (n_8 - 1)))));
    float _e54 = sc_w(a_24);
    float _e57 = sc_w((a_24 + 2u));
    float _e60 = sc_w((a_24 + 1u));
    vec3 pa_1 = vec3(_e54, _e57, _e60);
    float _e62 = sc_w(b_14);
    float _e65 = sc_w((b_14 + 2u));
    float _e68 = sc_w((b_14 + 1u));
    vec3 pb_1 = vec3(_e62, _e65, _e68);
    vec3 p_26 = mix(pa_1, pb_1, fr_1);
    f_12.foot = (C + p_26);
    f_12.vel = ((pb_1.xz - pa_1.xz) / vec2(0.5));
    vec2 _e84 = f_12.vel;
    vec2 top_xz = ((p_26.xz * 0.85) + (_e84 * 1.2));
    float _e91 = sc_base(length(top_xz));
    f_12.top = (C + vec3(top_xz.x, (_e91 + 3.0), top_xz.y));
    float down = smoothstep(_e8, (_e8 + VX_DOWN), t_18);
    float lift_1 = smoothstep((_e11 - 1.6), _e11, t_18);
    f_12.low = max((1.0 - down), lift_1);
    f_12.touch = (smoothstep((_e8 + 2.8), (_e8 + VX_DOWN), t_18) * (1.0 - smoothstep((_e11 - 1.8), (_e11 - 1.2), t_18)));
    f_12.debris = (smoothstep((_e8 + 1.5749999), (_e8 + VX_DOWN), t_18) * (1.0 - smoothstep((_e11 - 2.0), (_e11 - 0.6), t_18)));
    f_12.rope = smoothstep((_e11 - VX_ROPE), (_e11 - 1.2), t_18);
    float _e144 = sc_w((o_7 + 3u));
    f_12.r = _e144;
    f_12.spin = (float(k_12) * 2.1);
    if (!((t_18 < _e8))) {
        local_65 = (t_18 > _e11);
    } else {
        local_65 = true;
    }
    bool _e155 = local_65;
    if (_e155) {
        f_12.low = 1.0;
        f_12.debris = 0.0;
    }
    VxFunnel _e160 = f_12;
    return _e160;
}

float vx_radius(VxFunnel f_13, float s_8) {
    float foot = ((1.0 + (0.4 * f_13.r)) * mix(1.0, 0.55, f_13.rope));
    float cone = mix(VX_RT, 3.85, f_13.rope);
    float tip = smoothstep((f_13.low - 0.02), (f_13.low + 0.3), s_8);
    return (mix(foot, cone, pow(s_8, mix(3.5, 5.0, f_13.rope))) * mix(0.25, 1.0, tip));
}

vec3 vx_axis(VxFunnel f_14, float s_9, float t_19) {
    vec3 along_2 = mix(f_14.foot, f_14.top, s_9);
    vec3 side_1 = normalize((vec3(-((f_14.top - f_14.foot).z), 0.0, (f_14.top - f_14.foot).x) + vec3(0.001, 0.0, 0.0)));
    float amp_1 = ((mix(3.0, 10.0, f_14.rope) * sin((3.14159 * s_9))) * (1.0 - (0.7 * f_14.low)));
    float w1_ = (sin((((s_9 * 5.0) - (t_19 * 0.9)) + f_14.spin)) * amp_1);
    float w2_ = ((cos((((s_9 * 3.0) - (t_19 * 0.6)) + (f_14.spin * 1.3))) * amp_1) * 0.6);
    return ((along_2 + (side_1 * w1_)) + (vec3(side_1.z, 0.0, -(side_1.x)) * w2_));
}

float vx_bound(VxFunnel f_15) {
    return (25.0 + (3.0 * f_15.r));
}

vec4 vx_den(VxFunnel f_16, vec3 p_22, float t_20) {
    float dust = 0.0;
    bool local_66 = false;
    float H_3 = max((f_16.top.y - f_16.foot.y), 10.0);
    float s_20 = clamp(((p_22.y - f_16.foot.y) / H_3), 0.0, 1.0);
    vec3 _e16 = vx_axis(f_16, s_20, t_20);
    vec2 e_6 = (p_22 - _e16).xz;
    float d_19 = length(e_6);
    float th_1 = atan(e_6.y, e_6.x);
    float w_12 = mix(9.0, 2.5, s_20);
    float thr = ((th_1 - (w_12 * t_20)) - f_16.spin);
    float stri = (0.5 + (0.5 * sin(((6.0 * thr) + (p_22.y * 0.55)))));
    float _e57 = gnoise3_((vec3((cos(thr) * 2.0), (sin(thr) * 2.0), ((p_22.y * 0.09) - (t_20 * 1.4))) + vec3(f_16.spin)));
    float _e58 = vx_radius(f_16, s_20);
    float rs_3 = (_e58 * ((0.9 + (0.12 * stri)) + (0.18 * (_e57 - 0.5))));
    float vis_4 = smoothstep((f_16.low - 0.03), (f_16.low + 0.03), s_20);
    float fun = ((smoothstep(rs_3, (rs_3 * 0.8), d_19) * (0.75 + (0.25 * stri))) * vis_4);
    float hy = (p_22.y - f_16.foot.y);
    if ((f_16.debris > 0.01)) {
        local_66 = (hy < 26.0);
    } else {
        local_66 = false;
    }
    bool _e99 = local_66;
    if (_e99) {
        float dd_1 = length((p_22 - f_16.foot).xz);
        float thd = ((atan((p_22 - f_16.foot).z, (p_22 - f_16.foot).x) - (7.0 * t_20)) - f_16.spin);
        float _e135 = gnoise3_(vec3((cos(thd) * 1.8), (sin(thd) * 1.8), (((hy * 0.12) - (t_20 * 0.6)) + f_16.spin)));
        float rd0_1 = ((5.0 + (2.6 * f_16.r)) * (0.8 + (0.45 * _e135)));
        float top_2 = (7.0 + (14.0 * smoothstep(rd0_1, 0.0, dd_1)));
        dust = (((smoothstep(rd0_1, (rd0_1 * 0.45), dd_1) * smoothstep(top_2, (top_2 * 0.3), hy)) * smoothstep(-1.5, 1.0, hy)) * f_16.debris);
        float _e160 = dust;
        dust = ((_e160 * (0.55 + (0.45 * sin(((3.0 * thd) + (hy * 0.4)))))) * 1.7);
    }
    float _e174 = dust;
    return vec4(fun, _e174, clamp((d_19 / max(rs_3, 0.5)), 0.0, 1.0), stri);
}

float vx_pieces(vec2 px_4, VxFunnel f_17, float t_21, float scene_len_4) {
    float cover = 0.0;
    uint i_18 = 0u;
    if ((f_17.debris < 0.02)) {
        return 0.0;
    }
    vec4 _e10 = _group_0_binding_4_fs.resolution;
    vec2 res_1 = _e10.xy;
    float _e16 = _group_0_binding_4_fs.view_params.w;
    float focal_1 = (res_1.y / (2.0 * tan((_e16 * 0.5))));
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            uint _e169 = i_18;
            i_18 = (_e169 + 1u);
        }
        loop_init_10 = false;
        uint _e27 = i_18;
        if ((_e27 < 16u)) {
        } else {
            break;
        }
        {
            uint _e30 = i_18;
            uint _e35 = pcg(((_e30 * 3u) + 1u));
            uint _e39 = i_18;
            uint _e44 = pcg(((_e39 * 3u) + 2u));
            uint _e48 = i_18;
            uint _e53 = pcg(((_e48 * 3u) + 3u));
            vec3 h_8 = (vec3(float((_e35 & 1023u)), float((_e44 & 1023u)), float((_e53 & 1023u))) / vec3(1023.0));
            float life = fract(((t_21 * (0.25 + (0.2 * h_8.x))) + h_8.y));
            float r_15 = (((4.0 + (2.5 * f_17.r)) * (0.7 + (0.6 * h_8.z))) + (((10.0 * life) * life) * step(0.7, h_8.x)));
            float a_25 = (((TAU * h_8.x) + (t_21 * (5.0 - (2.5 * h_8.z)))) + f_17.spin);
            float y = ((1.0 + ((26.0 * life) * (0.4 + (0.6 * h_8.y)))) - (30.0 * max((life - 0.75), 0.0)));
            vec3 q_19 = (f_17.foot + vec3((cos(a_25) * r_15), y, (sin(a_25) * r_15)));
            vec3 _e125 = project_rel(q_19);
            if ((_e125.z < 0.0)) {
                continue;
            }
            float dq = length(q_19);
            float sz_1 = max((((0.28 * focal_1) / dq) * (0.4 + (0.8 * h_8.z))), 0.5);
            float dpx = length((px_4 - (_e125.xy * res_1)));
            float _e145 = cover;
            cover = max(_e145, ((((smoothstep((sz_1 + 0.7), (sz_1 - 0.3), dpx) * ((scene_len_4 > dq) ? 1.0 : 0.0)) * f_17.debris) * smoothstep(0.0, 0.08, life)) * (1.0 - smoothstep(0.9, 1.0, life))));
        }
    }
    float _e172 = cover;
    return _e172;
}

float sc_rain_lines(vec3 rd_8, vec3 cq, vec3 vel, float near, float time_4) {
    float sum = 0.0;
    int k_13 = 0;
    vec2 last = vec2(0.0);
    int n_4 = 0;
    vec2 p_23 = vec2(0.0);
    float ts_1 = 0.0;
    bool local_67 = false;
    float spd = length(vel);
    vec3 w_13 = (vel / vec3(max(spd, 0.001)));
    vec3 e1_1 = normalize(cross(w_13, ((abs(w_13.x) < 0.9) ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 0.0, 1.0))));
    vec3 e2_1 = cross(w_13, e1_1);
    vec2 c2_ = vec2(dot(cq, e1_1), dot(cq, e2_1));
    vec2 r2_1 = vec2(dot(rd_8, e1_1), dot(rd_8, e2_1));
    float rr_2 = dot(r2_1, r2_1);
    float rw = dot(rd_8, w_13);
    float aw0_ = dot(cq, w_13);
    float _e38 = _group_0_binding_4_fs.resolution.y;
    float _e42 = _group_0_binding_4_fs.view_params.w;
    float focal_2 = (_e38 / (2.0 * tan((_e42 * 0.5))));
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e353 = k_13;
            k_13 = (_e353 + 1);
        }
        loop_init_11 = false;
        int _e53 = k_13;
        if ((_e53 < 5)) {
        } else {
            break;
        }
        {
            int _e56 = k_13;
            float fk = float(_e56);
            float cell_2 = (0.45 * pow(1.9, fk));
            float ta_3 = (1.3 * pow(1.9, fk));
            float tb_1 = min((ta_3 * 1.9), near);
            if ((ta_3 >= tb_1)) {
                break;
            }
            vec2 pa_2 = (c2_ + (r2_1 * ta_3));
            vec2 pb_2 = (c2_ + (r2_1 * tb_1));
            last = vec2(1000000000.0);
            n_4 = 0;
            bool loop_init_12 = true;
            while(true) {
                if (!loop_init_12) {
                    int _e350 = n_4;
                    n_4 = (_e350 + 1);
                }
                loop_init_12 = false;
                int _e79 = n_4;
                if ((_e79 < 6)) {
                } else {
                    break;
                }
                {
                    int _e82 = n_4;
                    vec2 g_3 = floor((mix(pa_2, pb_2, ((float(_e82) + 0.5) / 6.0)) / vec2(cell_2)));
                    vec2 _e92 = last;
                    if (all(equal(g_3, _e92))) {
                        continue;
                    }
                    last = g_3;
                    int _e105 = k_13;
                    uint _e110 = pcg(((uint(int(g_3.y)) * 2246822507u) ^ (uint(_e105) * 668265263u)));
                    uint _e112 = pcg(((uint(int(g_3.x)) * 2654435761u) ^ _e110));
                    float _e124 = vnoise((((g_3 * cell_2) * 0.02631579) + vec2(0.0, (((time_4 * 0.9) * spd) / 38.0))));
                    if (((float((_e112 & 65535u)) / 65535.0) > ((0.4 + (0.12 * fk)) * (0.25 + ((1.5 * _e124) * _e124))))) {
                        continue;
                    }
                    uint _e141 = pcg(_e112);
                    p_23 = (((g_3 + vec2(0.15, 0.15)) + ((0.7 * vec2(float((_e141 & 65535u)), float((_e141 >> 16u)))) / vec2(65535.0))) * cell_2);
                    vec2 _e164 = p_23;
                    ts_1 = clamp(((rr_2 > 1e-6) ? (dot((_e164 - c2_), r2_1) / rr_2) : (0.5 * (ta_3 + tb_1))), ta_3, tb_1);
                    vec2 tilt = (((vec2(float(((_e141 >> 3u) & 255u)), float(((_e141 >> 11u) & 255u))) / vec2(255.0)) - vec2(0.5)) * 0.14);
                    vec2 _e192 = p_23;
                    float _e193 = ts_1;
                    p_23 = (_e192 + (tilt * (aw0_ + (rw * _e193))));
                    vec2 _e201 = p_23;
                    ts_1 = clamp(((rr_2 > 1e-6) ? (dot((_e201 - c2_), r2_1) / rr_2) : (0.5 * (ta_3 + tb_1))), ta_3, tb_1);
                    float _e209 = ts_1;
                    vec2 _e212 = p_23;
                    float d_20 = length(((c2_ + (r2_1 * _e209)) - _e212));
                    float _e216 = ts_1;
                    float px_5 = ((d_20 * focal_2) / _e216);
                    float wpx = (0.55 + (1.1 / (1.0 + fk)));
                    if ((px_5 > (3.0 * wpx))) {
                        continue;
                    }
                    uint _e229 = pcg((_e141 ^ 81u));
                    float period = (cell_2 * (1.6 + ((2.4 * float((_e229 & 255u))) / 255.0)));
                    float hl = (float(((_e229 >> 8u) & 255u)) / 255.0);
                    float len_4 = (((cell_2 * (0.15 + ((0.9 * hl) * hl))) + (spd * 0.008)) / (1.0 + (0.3 * fk)));
                    float _e261 = ts_1;
                    float half_t = min((((wpx * _e261) / focal_2) / max(sqrt(rr_2), 0.001)), (0.5 * (tb_1 - ta_3)));
                    float _e272 = ts_1;
                    float x0_1 = ((((aw0_ + (rw * (_e272 - half_t))) - ((spd * (0.9 + ((0.2 * float(((_e229 >> 16u) & 255u))) / 255.0))) * time_4)) / period) + (float((_e229 >> 24u)) / 255.0));
                    float x1_1 = (x0_1 + (((2.0 * abs(rw)) * half_t) / period));
                    float lf_1 = (len_4 / period);
                    float fx = fract(x0_1);
                    if (!((floor(x1_1) != floor(x0_1)))) {
                        local_67 = ((x1_1 - x0_1) >= 1.0);
                    } else {
                        local_67 = true;
                    }
                    bool _e323 = local_67;
                    float on_2 = (_e323 ? 0.7 : (step(fx, lf_1) * (0.25 + (0.75 * smoothstep(0.0, lf_1, fx)))));
                    float hb2_ = (float((_e141 & 255u)) / 255.0);
                    float _e331 = sum;
                    sum = (_e331 + (((on_2 * exp(((-(px_5) * px_5) / (wpx * wpx)))) * (0.6 - (0.07 * fk))) * (0.3 + ((1.2 * hb2_) * hb2_))));
                }
            }
        }
    }
    float _e356 = sum;
    return _e356;
}

void sc_over(inout vec4 h_1, vec3 c_13, float x_9) {
    vec4 _e3 = h_1;
    float _e11 = h_1.w;
    h_1 = vec4(((_e3.xyz * (1.0 - x_9)) + (c_13 * x_9)), (_e11 * (1.0 - x_9)));
    return;
}

float sc_flash_at(ScFlash fl_1, vec3 p_24) {
    float e = 0.0;
    int j_2 = 0;
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e26 = j_2;
            j_2 = (_e26 + 1);
        }
        loop_init_13 = false;
        int _e6 = j_2;
        if ((_e6 < 3)) {
        } else {
            break;
        }
        {
            int _e10 = j_2;
            vec4 f_27 = fl_1.p[_e10];
            if ((f_27.w > 0.001)) {
                vec3 d_21 = (p_24 - f_27.xyz);
                float _e17 = e;
                e = (_e17 + (f_27.w / (1.0 + (dot(d_21, d_21) * 0.0003125))));
            }
        }
    }
    float _e29 = e;
    return _e29;
}

ScVol sc_volume(vec3 rd_9, float scene_len_5, vec3 C_1, float time_5, float j_3, ScFlash fl_2, vec3 L_1, vec3 amb, vec3 sunc, bool fine_1) {
    vec4 acc_1 = vec4(0.0, 0.0, 0.0, 1.0);
    float tmid = 0.0;
    float wmid = 0.0;
    float t0_ = 0.0;
    float t1_ = 0.0;
    bool local_68 = false;
    bool local_69 = false;
    bool local_70 = false;
    float dt = 0.0;
    float t_22 = 0.0;
    int i_19 = 0;
    bool local_71 = false;
    float sun_t = 0.0;
    bool local_72 = false;
    float r0_3 = 0.0;
    float r1_ = 0.0;
    bool local_73 = false;
    float tr_1 = 1.0;
    vec3 cr = vec3(0.0);
    int i_20 = 0;
    float den = 0.0;
    bool local_74 = false;
    uint k_14 = 0u;
    bool local_75 = false;
    vec4 fa = vec4(0.0);
    float ftm = 0.0;
    int i_21 = 0;
    bool local_76 = false;
    ScVol o_1 = ScVol(vec4(0.0), 0.0);
    vec3 fc_1 = vec3(0.75, 0.8, 1.15);
    float _e24 = sc_form(time_5);
    float _e25 = sc_fade(time_5);
    float _e26 = sc_deck_r(time_5);
    float _e27 = sc_anvil_r(time_5);
    float reach = (max(_e26, (_e27 + 110.0)) + 40.0);
    float ylo = ((C_1.y + SC_WALL) - 30.0);
    float yhi = ((C_1.y + SC_ANV1_) + 15.0);
    t1_ = scene_len_5;
    if ((abs(rd_9.y) > 1e-5)) {
        float ta_4 = ((ylo - 0.0) / rd_9.y);
        float tb_2 = ((yhi - 0.0) / rd_9.y);
        float _e58 = t0_;
        t0_ = max(_e58, min(ta_4, tb_2));
        float _e61 = t1_;
        t1_ = min(_e61, max(ta_4, tb_2));
    } else {
        if (!((0.0 < ylo))) {
            local_68 = (0.0 > yhi);
        } else {
            local_68 = true;
        }
        bool _e72 = local_68;
        if (_e72) {
            t1_ = -1.0;
        }
    }
    vec2 oc = -(C_1.xz);
    vec2 dxz = rd_9.xz;
    float qa_1 = dot(dxz, dxz);
    float qb = dot(oc, dxz);
    float qc = (dot(oc, oc) - (reach * reach));
    float disc = ((qb * qb) - (qa_1 * qc));
    if (!((disc <= 0.0))) {
        local_69 = (qa_1 < 1e-8);
    } else {
        local_69 = true;
    }
    bool _e93 = local_69;
    if (_e93) {
        if ((qc > 0.0)) {
            t1_ = -1.0;
        }
    } else {
        float sq = sqrt(disc);
        float _e98 = t0_;
        t0_ = max(_e98, ((-(qb) - sq) / qa_1));
        float _e103 = t1_;
        t1_ = min(_e103, ((-(qb) + sq) / qa_1));
    }
    float _e108 = t1_;
    float _e109 = t0_;
    if ((_e108 > _e109)) {
        local_70 = ((_e24 * _e25) > 0.001);
    } else {
        local_70 = false;
    }
    bool _e117 = local_70;
    if (_e117) {
        int n_9 = (fine_1 ? 56 : 36);
        float _e121 = t1_;
        float _e122 = t0_;
        float span = (_e121 - _e122);
        float dt0_ = clamp((span / float(n_9)), 2.5, 7.0);
        dt = dt0_;
        float _e130 = t0_;
        float _e131 = dt;
        t_22 = (_e130 + (_e131 * j_3));
        float ph = (0.75 + (0.6 * pow(clamp(dot(rd_9, L_1), 0.0, 1.0), 6.0)));
        bool loop_init_14 = true;
        while(true) {
            if (!loop_init_14) {
                int _e349 = i_19;
                i_19 = (_e349 + 1);
            }
            loop_init_14 = false;
            int _e145 = i_19;
            if ((_e145 < 96)) {
            } else {
                break;
            }
            {
                float _e148 = t_22;
                float _e149 = t1_;
                if (!((_e148 > _e149))) {
                    float _e155 = acc_1.w;
                    local_71 = (_e155 < 0.03);
                } else {
                    local_71 = true;
                }
                bool _e159 = local_71;
                if (_e159) {
                    break;
                }
                float _e160 = t_22;
                vec3 p_27 = (rd_9 * _e160);
                vec3 q_20 = (p_27 - C_1);
                float _e163 = sc_shape(q_20, time_5);
                if ((_e163 < -3.0)) {
                    float _e166 = t_22;
                    float _e167 = dt;
                    t_22 = (_e166 + max(_e167, ((-(_e163) - 2.6) * 11.0)));
                    continue;
                }
                vec2 _e175 = sc_den(q_20, time_5, fine_1);
                float _e176 = t_22;
                vec2 dn = (_e175 * vec2(smoothstep(12.0, 70.0, _e176), 1.0));
                if ((dn.x > 0.003)) {
                    float r_16 = length(q_20.xz);
                    float _e188 = sc_base(r_16);
                    float tower_1 = (1.0 - smoothstep(80.0, 175.0, r_16));
                    float top_3 = mix(SC_TOP, SC_TOWER, tower_1);
                    float h01_ = clamp(((q_20.y - _e188) / max((top_3 - _e188), 1.0)), 0.0, 1.0);
                    sun_t = exp((-(min(max((top_3 - q_20.y), 0.0), 110.0)) * 0.022));
                    if (fine_1) {
                        vec3 q2_2 = (q_20 + (L_1 * 16.0));
                        float _e218 = sun_t;
                        float _e219 = sc_shape(q2_2, time_5);
                        sun_t = (_e218 * exp((-(clamp((_e219 + 0.5), 0.0, 1.0)) * 1.4)));
                    }
                    float anvil = smoothstep(240.0, 280.0, q_20.y);
                    float _e232 = sun_t;
                    sun_t = max(_e232, (anvil * 0.7));
                    vec3 alb = (mix(mix(vec3(0.1, 0.14, 0.11), vec3(0.3, 0.33, 0.31), smoothstep(0.0, 0.35, h01_)), vec3(0.6, 0.61, 0.63), smoothstep(0.35, 1.0, h01_)) * (0.85 + (0.3 * dn.y)));
                    float _e262 = sc_flash_at(fl_2, p_27);
                    vec3 ambg = mix(amb, vec3(dot(amb, vec3(0.2126, 0.7152, 0.0722))), 0.65);
                    float _e279 = sun_t;
                    vec3 c_24 = ((alb * (((ambg * (0.45 + (0.55 * h01_))) * (2.0 - _e25)) + (((sunc * mix(0.6, _e279, _e25)) * 0.85) * ph))) + ((fc_1 * _e262) * (vec3(0.5) + (0.5 * alb))));
                    float _e299 = dt;
                    float ext = (((dn.x * 0.07) * _e299) * (0.35 + (0.65 * _e25)));
                    float al_1 = (1.0 - exp(-(ext)));
                    sc_over(acc_1, c_24, al_1);
                    float _e310 = tmid;
                    float _e312 = acc_1.w;
                    float _e314 = t_22;
                    tmid = (_e310 + ((_e312 * al_1) * _e314));
                    float _e317 = wmid;
                    float _e319 = acc_1.w;
                    wmid = (_e317 + (_e319 * al_1));
                }
                int _e322 = i_19;
                if ((dn.x < 0.003)) {
                    local_72 = (_e163 < -1.0);
                } else {
                    local_72 = false;
                }
                bool _e341 = local_72;
                dt = ((dt0_ * (0.8 + (0.4 * fract((j_3 + (float(_e322) * 0.618)))))) * (_e341 ? 2.0 : 1.0));
                float _e346 = t_22;
                float _e347 = dt;
                t_22 = (_e346 + _e347);
            }
        }
    }
    float _e352 = sc_rain(time_5);
    float rk = (_e352 * _e25);
    if ((rk > 0.001)) {
        float _e356 = sc_deck_r(time_5);
        float rr_3 = (_e356 * 0.78);
        float yb = (C_1.y + SC_BASE);
        r1_ = scene_len_5;
        if ((abs(rd_9.y) > 1e-5)) {
            float ta_5 = ((C_1.y - 4.0) / rd_9.y);
            float tb_3 = (yb / rd_9.y);
            float _e376 = r0_3;
            r0_3 = max(_e376, min(ta_5, tb_3));
            float _e379 = r1_;
            r1_ = min(_e379, max(ta_5, tb_3));
        }
        float qc2_ = (dot(oc, oc) - (rr_3 * rr_3));
        float disc2_ = ((qb * qb) - (qa_1 * qc2_));
        if ((disc2_ > 0.0)) {
            local_73 = (qa_1 > 1e-8);
        } else {
            local_73 = false;
        }
        bool _e395 = local_73;
        if (_e395) {
            float sq_1 = sqrt(disc2_);
            float _e397 = r0_3;
            r0_3 = max(_e397, ((-(qb) - sq_1) / qa_1));
            float _e402 = r1_;
            r1_ = min(_e402, ((-(qb) + sq_1) / qa_1));
        } else {
            if ((qc2_ > 0.0)) {
                r1_ = -1.0;
            }
        }
        float _e410 = r1_;
        float _e411 = r0_3;
        r1_ = min(_e410, (_e411 + 700.0));
        float _e415 = r1_;
        float _e416 = r0_3;
        if ((_e415 > _e416)) {
            float _e419 = r1_;
            float _e420 = r0_3;
            float dtr = ((_e419 - _e420) / float(10));
            bool loop_init_15 = true;
            while(true) {
                if (!loop_init_15) {
                    int _e575 = i_20;
                    i_20 = (_e575 + 1);
                }
                loop_init_15 = false;
                int _e431 = i_20;
                if ((_e431 < 10)) {
                } else {
                    break;
                }
                {
                    float _e433 = r0_3;
                    int _e434 = i_20;
                    float t_25 = (_e433 + ((float(_e434) + j_3) * dtr));
                    vec3 p_28 = (rd_9 * t_25);
                    vec3 q_21 = (p_28 - C_1);
                    float r_17 = length(q_21.xz);
                    vec2 sx = (q_21.xz + vec2(((0.3 * q_21.y) + (3.0 * time_5)), 0.0));
                    float _e458 = gnoise3_(vec3((sx * 0.03846154), (time_5 * 0.06)));
                    float _e472 = gnoise3_(vec3((sx.x * 0.33333334), ((q_21.y + (32.0 * time_5)) * 0.045454547), (sx.y * 0.33333334)));
                    float _e486 = gnoise3_(vec3((sx.x * 0.14285715), ((q_21.y + (20.0 * time_5)) * 0.011111111), (sx.y * 0.14285715)));
                    den = (((((rk * smoothstep(0.46, 0.64, _e458)) * smoothstep(0.38, 0.62, _e486)) * (0.55 + (0.9 * smoothstep(0.45, 0.75, _e472)))) * (1.0 - smoothstep((rr_3 * 0.6), rr_3, r_17))) * smoothstep(18.0, 50.0, length((q_21.xz - vec2(-20.0, 0.0)))));
                    float _e520 = den;
                    float _e526 = sc_base(r_17);
                    float _e529 = sc_base(r_17);
                    den = ((_e520 * smoothstep(-4.0, 6.0, q_21.y)) * (1.0 - smoothstep((_e526 - 10.0), _e529, q_21.y)));
                    float _e535 = den;
                    den = (_e535 * smoothstep(40.0, 140.0, t_25));
                    float _e540 = den;
                    if ((_e540 > 0.001)) {
                        float _e543 = sc_flash_at(fl_2, p_28);
                        vec3 c_25 = ((vec3(0.36, 0.39, 0.42) * ((amb * 0.8) + (sunc * 0.15))) + ((fc_1 * _e543) * 0.35));
                        float _e558 = den;
                        float al_2 = (1.0 - exp(((-(_e558) * 0.05) * dtr)));
                        vec3 _e566 = cr;
                        float _e567 = tr_1;
                        cr = (_e566 + ((_e567 * al_2) * c_25));
                        float _e571 = tr_1;
                        tr_1 = (_e571 * (1.0 - al_2));
                    }
                }
            }
            float _e578 = tr_1;
            float keep = max(_e578, 0.55);
            vec3 _e581 = cr;
            float _e585 = tr_1;
            cr = ((_e581 * (1.0 - keep)) / vec3(max((1.0 - _e585), 0.0001)));
            vec3 _e592 = cr;
            vec4 _e593 = acc_1;
            float _e598 = acc_1.w;
            acc_1 = vec4((_e592 + (keep * _e593.xyz)), (keep * _e598));
            float _e601 = tr_1;
            if ((_e601 < 0.98)) {
                float _e606 = wmid;
                local_74 = (_e606 < 0.001);
            } else {
                local_74 = false;
            }
            bool _e610 = local_74;
            if (_e610) {
                float _e611 = r0_3;
                float _e612 = r1_;
                tmid = (0.5 * (_e611 + _e612));
                wmid = 1.0;
            }
        }
    }
    bool _e617 = sc_have();
    if (_e617) {
        float _e619 = sc_w(2u);
        uint nf = uint((_e619 + 0.5));
        bool loop_init_16 = true;
        while(true) {
            if (!loop_init_16) {
                uint _e912 = k_14;
                k_14 = (_e912 + 1u);
            }
            loop_init_16 = false;
            uint _e625 = k_14;
            if ((_e625 < min(nf, 4u))) {
            } else {
                break;
            }
            {
                uint _e629 = k_14;
                VxFunnel _e630 = vx_at(_e629, time_5, C_1);
                if ((_e630.low >= 0.999)) {
                    continue;
                }
                float _e634 = vx_bound(_e630);
                vec3 _e639 = pl_ray_seg(rd_9, _e630.foot, _e630.top, 0.0, 1.0);
                if (!((_e639.x > _e634))) {
                    local_75 = ((_e639.y - _e634) > scene_len_5);
                } else {
                    local_75 = true;
                }
                bool _e649 = local_75;
                if (_e649) {
                    continue;
                }
                float _e651 = vx_radius(_e630, _e639.z);
                float half_ = (((_e651 * 1.3) + 4.0) + ((_e639.z < 0.4) ? (6.0 + (3.0 * _e630.r)) : 0.0));
                float ft0_ = max((_e639.y - half_), 0.0);
                float ft1_ = min((_e639.y + half_), scene_len_5);
                int nn = (fine_1 ? 26 : 18);
                float fdt = ((ft1_ - ft0_) / float(nn));
                fa = vec4(0.0, 0.0, 0.0, 1.0);
                ftm = 0.0;
                i_21 = 0;
                bool loop_init_17 = true;
                while(true) {
                    if (!loop_init_17) {
                        int _e838 = i_21;
                        i_21 = (_e838 + 1);
                    }
                    loop_init_17 = false;
                    int _e690 = i_21;
                    if ((_e690 < nn)) {
                    } else {
                        break;
                    }
                    {
                        int _e692 = i_21;
                        float t_26 = (ft0_ + ((float(_e692) + j_3) * fdt));
                        vec3 p_29 = (rd_9 * t_26);
                        vec3 qb_1 = (p_29 - C_1);
                        vec4 _e699 = vx_den(_e630, p_29, time_5);
                        float _e701 = sc_shape(qb_1, time_5);
                        float _e708 = sc_base(length(qb_1.xz));
                        float _e713 = sc_base(length(qb_1.xz));
                        vec2 dd_2 = ((_e699.xy * smoothstep(0.4, -0.6, _e701)) * smoothstep((_e708 + 1.0), (_e713 - 6.0), qb_1.y));
                        float den_3 = (dd_2.x + dd_2.y);
                        if ((den_3 > 0.002)) {
                            float _e724 = sc_flash_at(fl_2, p_29);
                            float s01_ = clamp(((p_29.y - _e630.foot.y) / max((_e630.top.y - _e630.foot.y), 1.0)), 0.0, 1.0);
                            vec3 _e738 = vx_axis(_e630, s01_, time_5);
                            vec3 nrm_3 = normalize((vec3((p_29 - _e738).x, 0.0, (p_29 - _e738).z) + vec3(0.0, 0.001, 0.0)));
                            float lit_1 = (0.55 + (0.45 * dot(nrm_3, normalize((vec3(L_1.x, 0.0, L_1.z) + vec3(0.001, 0.0, 0.0))))));
                            float rim = smoothstep(0.55, 1.0, _e699.z);
                            vec3 fcol = ((mix(vec3(0.16, 0.18, 0.18), vec3(0.27, 0.29, 0.3), ((s01_ * 0.5) + (0.5 * rim))) * (0.8 + (0.25 * _e699.w))) * (1.0 - (0.4 * smoothstep(0.7, 1.0, s01_))));
                            vec3 dcol = vec3(0.36, 0.3, 0.22);
                            vec3 alb_1 = (((fcol * dd_2.x) + (dcol * dd_2.y)) / vec3(den_3));
                            vec3 c_26 = ((alb_1 * ((amb * (0.75 + (0.6 * lit_1))) + ((sunc * 0.15) * lit_1))) + (((fc_1 * _e724) * 0.5) * alb_1));
                            float al_3 = (1.0 - exp(((-(den_3) * 0.9) * fdt)));
                            sc_over(fa, c_26, al_3);
                            float _e831 = ftm;
                            ftm = (_e831 + (t_26 * al_3));
                            float _e835 = fa.w;
                            if ((_e835 < 0.03)) {
                                break;
                            }
                        }
                    }
                }
                float _e842 = fa.w;
                if ((_e842 < 0.999)) {
                    float _e845 = ftm;
                    float _e847 = fa.w;
                    float ftd = (_e845 / max((1.0 - _e847), 0.001));
                    float _e853 = tmid;
                    float _e854 = wmid;
                    float mid = (_e853 / max(_e854, 0.0001));
                    float _e858 = wmid;
                    if (!((_e858 < 0.001))) {
                        local_76 = (ftd < mid);
                    } else {
                        local_76 = true;
                    }
                    bool _e866 = local_76;
                    if (_e866) {
                        vec4 _e867 = fa;
                        float _e870 = fa.w;
                        vec4 _e871 = acc_1;
                        float _e876 = fa.w;
                        float _e878 = acc_1.w;
                        acc_1 = vec4((_e867.xyz + (_e870 * _e871.xyz)), (_e876 * _e878));
                    } else {
                        vec4 _e881 = acc_1;
                        float _e884 = acc_1.w;
                        vec4 _e885 = fa;
                        float _e890 = fa.w;
                        float _e892 = acc_1.w;
                        acc_1 = vec4((_e881.xyz + (_e884 * _e885.xyz)), (_e890 * _e892));
                    }
                    float _e895 = tmid;
                    float _e897 = fa.w;
                    tmid = (_e895 + ((ftd * (1.0 - _e897)) * 4.0));
                    float _e904 = wmid;
                    float _e906 = fa.w;
                    wmid = (_e904 + ((1.0 - _e906) * 4.0));
                }
            }
        }
    }
    vec4 _e917 = acc_1;
    o_1.c = _e917;
    float _e919 = tmid;
    float _e920 = wmid;
    float _e924 = wmid;
    o_1.t = ((_e924 > 0.0001) ? (_e919 / max(_e920, 0.0001)) : 1000000000.0);
    ScVol _e929 = o_1;
    return _e929;
}

PlOut supercell(StageIn in_1, uint stage_given, vec4 up_1) {
    vec2 uv_4 = vec2(0.0);
    float d_7 = 0.0;
    vec3 col = vec3(0.0);
    vec3 skyl = vec3(0.0);
    ScFlash fl_3 = ScFlash(vec4[3](vec4(0.0), vec4(0.0), vec4(0.0)));
    vec3 gflash = vec3(0.0);
    float sky_flash = 0.0;
    uint i_22 = 0u;
    float I = 0.0;
    vec3 root_2 = vec3(0.0);
    bool local_77 = false;
    uint i_23 = 0u;
    bool local_78 = false;
    float fin = 0.0;
    bool local_79 = false;
    int n_5 = 0;
    bool local_80 = false;
    bool local_81 = false;
    float vol_t = 1000000000.0;
    float vol_a = 1.0;
    uint kf = 0u;
    float core_2 = 0.0;
    float glow_1 = 0.0;
    uint i_24 = 0u;
    uint i_25 = 0u;
    bool local_82 = false;
    bool local_83 = false;
    uint i_26 = 0u;
    bool local_84 = false;
    bool local_85 = false;
    uv_4 = in_1.uv;
    float _e5 = now();
    float _e6 = intensity_v();
    float _e7 = seed_v();
    uint seed_23 = uint(_e7);
    vec2 _e9 = anchor_xz();
    vec4 _e12 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e12.xyz;
    float _e14 = block_y();
    float gy_1 = (_e14 + 1.0);
    vec3 C_2 = (vec3(_e9.x, gy_1, _e9.y) - cam_6);
    vec4 _e23 = _group_0_binding_4_fs.sun;
    vec3 sun_2 = _e23.xyz;
    float day_2 = clamp(((sun_2.y * 2.5) + 0.35), 0.0, 1.0);
    float sun_up = smoothstep(-0.12, 0.06, sun_2.y);
    float warm = ((1.0 - smoothstep(0.02, 0.4, sun_2.y)) * smoothstep(-0.2, -0.02, sun_2.y));
    float moon = smoothstep(-0.02, -0.2, sun_2.y);
    vec3 L_4 = normalize((((sun_2.y > -0.04) ? sun_2 : -(sun_2)) + vec3(0.0, 0.03, 0.0)));
    if (false) {
        vec4 _e66 = _group_0_binding_4_fs.resolution;
        ivec2 full_1 = ivec2(_e66.xy);
        ivec2 q_22 = (ivec2(floor(in_1.position.xy)) * 2);
        ivec2 q1_2 = min((q_22 + ivec2(1)), (full_1 - ivec2(1)));
        vec4 _e88 = _group_0_binding_4_fs.resolution;
        float _e91 = depth_at(((vec2(q_22) + vec2(0.5)) * _e88.zw));
        vec4 _e102 = _group_0_binding_4_fs.resolution;
        float _e105 = depth_at(((vec2(float(q1_2.x), float(q_22.y)) + vec2(0.5)) * _e102.zw));
        vec4 _e116 = _group_0_binding_4_fs.resolution;
        float _e119 = depth_at(((vec2(float(q_22.x), float(q1_2.y)) + vec2(0.5)) * _e116.zw));
        vec4 _e126 = _group_0_binding_4_fs.resolution;
        float _e129 = depth_at(((vec2(q1_2) + vec2(0.5)) * _e126.zw));
        ivec2 hq_2 = ivec2(floor(in_1.position.xy));
        d_7 = ((((hq_2.x + hq_2.y) & 1) == 0) ? max(max(_e91, _e105), max(_e119, _e129)) : min(min(_e91, _e105), min(_e119, _e129)));
        vec4 _e154 = _group_0_binding_4_fs.resolution;
        uv_4 = ((vec2(q_22) + vec2(1.0)) * _e154.zw);
    } else {
        vec2 _e157 = uv_4;
        float _e158 = depth_at(_e157);
        d_7 = _e158;
    }
    float _e159 = d_7;
    bool _e160 = is_sky(_e159);
    vec2 _e161 = uv_4;
    float _e162 = d_7;
    vec3 _e165 = world_offset(_e161, (_e160 ? 0.5 : _e162));
    float scene_len_6 = (!(_e160) ? length(_e165) : 1000000000.0);
    vec2 _e170 = uv_4;
    vec3 _e172 = world_offset(_e170, RAY_DEPTH);
    vec3 rd_10 = normalize(_e172);
    vec2 _e176 = uv_4;
    vec4 _e178 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e176)), 0.0);
    vec3 _e180 = srgb_to_linear(_e178.xyz);
    col = _e180;
    float _e182 = sc_form(_e5);
    float _e183 = sc_fade(_e5);
    float form = (_e182 * _e183);
    bool _e185 = sc_have();
    vec4 _e188 = _group_0_binding_4_fs.sky_color;
    vec3 _e190 = srgb_to_linear(_e188.xyz);
    skyl = _e190;
    vec3 _e196 = skyl;
    vec3 amb0_ = mix(vec3(0.02, 0.025, 0.035), ((_e196 * 0.55) + vec3(0.03)), day_2);
    vec3 amb_1 = (amb0_ * mix(1.0, 0.55, form));
    vec3 sunc_1 = (((mix(vec3(1.25, 1.18, 1.05), vec3(1.4, 0.62, 0.3), warm) * sun_up) + (vec3(0.05, 0.07, 0.11) * moon)) * mix(1.0, 0.6, form));
    fl_3.p[0] = vec4(0.0);
    fl_3.p[1] = vec4(0.0);
    fl_3.p[2] = vec4(0.0);
    float tf_2 = (_e5 - SC_FINALE);
    if (_e185) {
        float _e248 = sc_w(0u);
        uint nb = min(uint((_e248 + 0.5)), SC_NB);
        uint _e254 = sc_first(_e5);
        i_22 = _e254;
        bool loop_init_18 = true;
        while(true) {
            if (!loop_init_18) {
                uint _e353 = i_22;
                i_22 = (_e353 + 1u);
            }
            loop_init_18 = false;
            uint _e256 = i_22;
            if ((_e256 < nb)) {
            } else {
                break;
            }
            {
                uint _e258 = i_22;
                vec4 _e259 = sc_bolt(_e258);
                float a_26 = (_e5 - _e259.w);
                if ((a_26 < 0.0)) {
                    break;
                }
                if ((a_26 > 1.0)) {
                    continue;
                }
                bool _e267 = sc_is_run(_e259.w);
                uint _e268 = i_22;
                uint _e270 = pcg((_e268 ^ seed_23));
                float _e271 = sc_stroke(a_26, _e270);
                uint _e272 = i_22;
                bool _e273 = sc_positive(_e272, seed_23);
                float _e279 = sc_size(_e259.w);
                I = ((_e271 * (_e273 ? 1.6 : 1.0)) * _e279);
                uint _e283 = i_22;
                vec3 _e285 = sc_root(_e259.xyz, _e283, seed_23, _e259.w);
                root_2 = (C_2 + _e285);
                if (_e267) {
                    uint _e288 = i_22;
                    uint _e290 = pcg((_e288 ^ seed_23));
                    float _e291 = sc_snap(a_26, _e290);
                    float _e292 = sc_hushcut(_e5);
                    float _e295 = sc_size(_e259.w);
                    I = (((_e291 * _e292) * _e295) * 1.1);
                    uint _e299 = i_22;
                    bool _e300 = sc_arc(_e299, seed_23);
                    if (_e300) {
                        uint _e302 = i_22;
                        vec3 _e303 = sc_arc_root(_e259.xyz, _e302, seed_23);
                        root_2 = (C_2 + _e303);
                    }
                }
                vec3 foot_1 = (C_2 + _e259.xyz);
                vec3 _e307 = root_2;
                float _e313 = I;
                vec4 fp_4 = vec4((_e307 + vec3(0.0, 20.0, 0.0)), (_e313 * 2.5));
                sc_keep(fl_3, fp_4);
                if (true) {
                    local_77 = !(_e160);
                } else {
                    local_77 = false;
                }
                bool _e322 = local_77;
                if (_e322) {
                    float dl = length((_e165 - foot_1));
                    vec3 _e325 = gflash;
                    float _e330 = I;
                    gflash = (_e325 + (((vec3(0.8, 0.85, 1.1) * _e330) * 5.0) / vec3((1.0 + ((dl * dl) / 300.0)))));
                }
                float _e342 = sky_flash;
                float _e343 = I;
                sky_flash = (_e342 + ((_e343 * 0.5) / (1.0 + (length(foot_1) / 300.0))));
            }
        }
        float _e357 = sc_w(3u);
        uint nk = uint((_e357 + 0.5));
        bool loop_init_19 = true;
        while(true) {
            if (!loop_init_19) {
                uint _e447 = i_23;
                i_23 = (_e447 + 1u);
            }
            loop_init_19 = false;
            uint _e363 = i_23;
            if ((_e363 < min(nk, 64u))) {
            } else {
                break;
            }
            {
                uint _e369 = i_23;
                uint o_8 = (SC_K + (3u * _e369));
                float _e372 = sc_w(o_8);
                float a_27 = (_e5 - _e372);
                if (!((a_27 < 0.0))) {
                    local_78 = (a_27 > 0.7);
                } else {
                    local_78 = true;
                }
                bool _e382 = local_78;
                if (_e382) {
                    continue;
                }
                float _e417 = sc_hush(_e5);
                float I_1 = ((((exp((-(a_27) / 0.06)) + ((0.7 * exp((-(max((a_27 - 0.14), 0.0)) / 0.05))) * step(0.14, a_27))) + ((0.5 * exp((-(max((a_27 - 0.33), 0.0)) / 0.06))) * step(0.33, a_27))) * 1.6) * (1.0 - _e417));
                float _e423 = sc_w((o_8 + 1u));
                uint _e425 = i_23;
                float _e427 = mh(_e425, seed_23, 97u);
                float _e433 = sc_w((o_8 + 2u));
                vec3 p_30 = (C_2 + vec3(_e423, (120.0 + (60.0 * _e427)), _e433));
                vec4 fp_5 = vec4(p_30, I_1);
                sc_keep(fl_3, fp_5);
                float _e437 = sky_flash;
                sky_flash = (_e437 + ((I_1 * 0.12) / (1.0 + (length(p_30) / 300.0))));
            }
        }
    }
    if ((tf_2 > 0.0)) {
        local_79 = (tf_2 < 3.0);
    } else {
        local_79 = false;
    }
    bool _e459 = local_79;
    if (_e459) {
        fin = ((0.4 * (1.0 - smoothstep(1.6, 2.4, tf_2))) * (0.75 + (0.25 * sin((tf_2 * 41.0)))));
        bool loop_init_20 = true;
        while(true) {
            if (!loop_init_20) {
                int _e508 = n_5;
                n_5 = (_e508 + 1);
            }
            loop_init_20 = false;
            int _e477 = n_5;
            if ((_e477 < 7)) {
            } else {
                break;
            }
            {
                int _e488 = n_5;
                float ts_2 = float[7](0.0, 0.12, 0.3, 0.52, 0.8, 1.12, 1.5)[_e488];
                float _e490 = fin;
                int _e491 = n_5;
                fin = (_e490 + (((1.0 - (0.09 * float(_e491))) * exp((-(max((tf_2 - ts_2), 0.0)) / 0.08))) * step(ts_2, tf_2)));
            }
        }
        float _e518 = fin;
        fl_3.p[0] = vec4((C_2 + vec3(0.0, 60.0, 0.0)), (_e518 * 2.2));
        if (true) {
            local_80 = !(_e160);
        } else {
            local_80 = false;
        }
        bool _e527 = local_80;
        if (_e527) {
            float dl_1 = length((_e165 - C_2));
            vec3 _e530 = gflash;
            float _e535 = fin;
            gflash = (_e530 + (((vec3(0.85, 0.88, 1.1) * _e535) * 18.0) / vec3((1.0 + ((dl_1 * dl_1) / 2500.0)))));
        }
        float _e547 = sky_flash;
        float _e548 = fin;
        sky_flash = (_e547 + ((_e548 * 0.6) / (1.0 + (length(C_2) / 400.0))));
    }
    if (true) {
        if (!(_e160)) {
            float rr_4 = length((_e165 - C_2).xz);
            float _e563 = sc_deck_r(_e5);
            float _e566 = sc_deck_r(_e5);
            float cover_1 = (form * (1.0 - smoothstep((_e563 * 0.75), (_e566 * 1.05), rr_4)));
            float _e573 = sc_rain(_e5);
            float _e574 = sc_fade(_e5);
            float _e576 = sc_deck_r(_e5);
            float _e579 = sc_deck_r(_e5);
            float wet = ((_e573 * _e574) * (1.0 - smoothstep((_e576 * 0.55), (_e579 * 0.8), rr_4)));
            float _e586 = sc_deck_r(_e5);
            float _e587 = sc_deck_r(_e5);
            float shade = (form * (1.0 - smoothstep(_e586, (_e587 * 1.9), rr_4)));
            vec3 _e594 = col;
            col = ((((_e594 * ((1.0 - (0.3 * form)) - (0.42 * cover_1))) * (1.0 - ((0.3 * shade) * (1.0 - cover_1)))) * mix(vec3(1.0), vec3(0.9, 1.0, 0.94), max(cover_1, (0.6 * shade)))) * mix(vec3(1.0), vec3(0.84, 0.86, 0.9), wet));
            vec3 _e630 = col;
            vec3 _e631 = gflash;
            col = (_e630 + ((_e180 * _e631) * _e6));
            if ((tf_2 > 0.0)) {
                local_81 = (tf_2 < 5.0);
            } else {
                local_81 = false;
            }
            bool _e642 = local_81;
            if (_e642) {
                float front = (140.0 * tf_2);
                float e_7 = (rr_4 - front);
                float ring_1 = (exp(-(pow((e_7 / 6.0), 2.0))) * exp((-(tf_2) / 1.6)));
                float behind = ((smoothstep(4.0, -30.0, e_7) * exp((-(tf_2) / 2.2))) * smoothstep(0.0, 25.0, rr_4));
                vec3 _e669 = col;
                col = (_e669 + ((((_e180 * 2.2) + vec3(0.25, 0.22, 0.18)) * ring_1) * _e6));
                vec3 _e680 = col;
                col = mix(_e680, (vec3(0.2, 0.18, 0.16) * ((amb0_ * 2.0) + vec3(0.08))), ((0.45 * behind) * _e6));
                vec3 _e695 = col;
                col = (_e695 + (((vec3(2.6, 0.9, 0.25) * exp((-(max((rr_4 - 6.0), 0.0)) / 9.0))) * exp((-(tf_2) / 1.8))) * _e6));
            }
        } else {
            vec3 _e716 = col;
            float lum = dot(_e716, vec3(0.2126, 0.7152, 0.0722));
            vec3 _e722 = col;
            col = (mix(_e722, (vec3(lum) * vec3(0.92, 1.0, 0.95)), (0.6 * form)) * (1.0 - (0.62 * form)));
        }
        vec3 _e737 = col;
        float _e751 = sky_flash;
        col = (_e737 + (((((((_e180 * 0.5) + (amb0_ * 0.4)) + vec3(0.01)) * vec3(0.8, 0.85, 1.1)) * min(_e751, 2.5)) * (_e160 ? 1.0 : 0.5)) * _e6));
    }
    if (true) {
        vec3 _e766 = col;
        col = ((_e766 * up_1.w) + up_1.xyz);
        vol_a = up_1.w;
    } else {
        if ((_e5 < SC_LEN)) {
            float _e784 = ign((in_1.position.xy + vec2((fract((_e5 * 7.0)) * 37.0), 0.0)));
            ScFlash _e785 = fl_3;
            ScVol _e787 = sc_volume(rd_10, scene_len_6, C_2, _e5, _e784, _e785, L_4, amb_1, sunc_1, true);
            vol_t = _e787.t;
            vol_a = _e787.c.w;
            if (false) {
                vec3 _e792 = col;
                col = ((_e792 * mix(1.0, _e787.c.w, _e6)) + (_e787.c.xyz * _e6));
            } else {
                vec4 srgb_h = _e787.c;
                return PlOut(vec4((srgb_h.xyz * _e6), mix(1.0, srgb_h.w, _e6)), vec4(min(scene_len_6, 60000.0), ((_e787.t < 100000000.0) ? _e787.t : 1000000000.0), 0.0, 0.0));
            }
        }
    }
    float cam_above = smoothstep(((C_2.y + SC_TOP) - 20.0), ((C_2.y + SC_TOP) + 20.0), 0.0);
    float _e833 = vol_a;
    float behind_1 = mix(1.0, _e833, cam_above);
    float _e836 = sc_hush(_e5);
    vec3 _e837 = col;
    col = (_e837 * (1.0 - ((0.32 * _e836) * _e6)));
    if (_e185) {
        float _e845 = sc_w(2u);
        uint nf_1 = uint((_e845 + 0.5));
        bool loop_init_21 = true;
        while(true) {
            if (!loop_init_21) {
                uint _e891 = kf;
                kf = (_e891 + 1u);
            }
            loop_init_21 = false;
            uint _e851 = kf;
            if ((_e851 < min(nf_1, 4u))) {
            } else {
                break;
            }
            {
                uint _e855 = kf;
                VxFunnel _e856 = vx_at(_e855, _e5, C_2);
                if ((_e856.debris < 0.02)) {
                    continue;
                }
                vec3 _e869 = pl_ray_seg(rd_10, _e856.foot, (_e856.foot + vec3(0.0, 30.0, 0.0)), 0.0, 1.0);
                if ((_e869.x < (14.0 + (3.0 * _e856.r)))) {
                    float _e879 = vx_pieces(in_1.position.xy, _e856, _e5, scene_len_6);
                    vec3 _e880 = col;
                    col = mix(_e880, (vec3(0.07, 0.06, 0.05) * (amb0_ + vec3(0.05))), (_e879 * _e6));
                }
            }
        }
    }
    if (_e185) {
        vec2 px_6 = in_1.position.xy;
        float _e897 = sc_w(0u);
        uint nb_1 = min(uint((_e897 + 0.5)), SC_NB);
        uint _e907 = sc_first(_e5);
        i_24 = _e907;
        bool loop_init_22 = true;
        while(true) {
            if (!loop_init_22) {
                uint _e1041 = i_24;
                i_24 = (_e1041 + 1u);
            }
            loop_init_22 = false;
            uint _e909 = i_24;
            if ((_e909 < nb_1)) {
            } else {
                break;
            }
            {
                uint _e911 = i_24;
                vec4 _e912 = sc_bolt(_e911);
                float a_28 = (_e5 - _e912.w);
                if ((a_28 < -0.09)) {
                    break;
                }
                if ((a_28 > 1.0)) {
                    continue;
                }
                uint _e919 = i_24;
                bool _e920 = sc_positive(_e919, seed_23);
                uint _e922 = i_24;
                vec3 _e924 = sc_root(_e912.xyz, _e922, seed_23, _e912.w);
                vec3 root_4 = (C_2 + _e924);
                vec3 foot_2 = (C_2 + _e912.xyz);
                uint _e928 = i_24;
                uint _e932 = pcg(((_e928 * 7u) + seed_23));
                float sd = ((float((_e932 % 1000u)) * 0.13) + 3.0);
                float _e941 = sc_size(_e912.w);
                bool _e943 = sc_is_run(_e912.w);
                if (_e943) {
                    uint _e944 = i_24;
                    uint _e946 = pcg((_e944 ^ seed_23));
                    float _e947 = sc_snap(a_28, _e946);
                    float _e948 = sc_hushcut(_e5);
                    float I_2 = ((_e947 * _e948) * 1.3);
                    if ((I_2 < 0.004)) {
                        continue;
                    }
                    uint _e954 = i_24;
                    bool _e955 = sc_arc(_e954, seed_23);
                    if (_e955) {
                        uint _e957 = i_24;
                        vec3 _e958 = sc_arc_root(_e912.xyz, _e957, seed_23);
                        vec3 ra_1 = (C_2 + _e958);
                        uint _e962 = i_24;
                        vec3 _e963 = sc_arc_bend(_e912.xyz, (ra_1 - C_2), _e962, seed_23);
                        vec3 bend = (C_2 + _e963);
                        vec2 _e970 = sc_draw_bolt(px_6, ra_1, bend, (sd + 1.9), (0.9 * _e941), 1.0, scene_len_6);
                        vec2 _e974 = sc_draw_bolt(px_6, bend, foot_2, sd, (1.15 * _e941), 1.0, scene_len_6);
                        float _e975 = core_2;
                        core_2 = (_e975 + ((_e970.x + _e974.x) * I_2));
                        float _e981 = glow_1;
                        glow_1 = (_e981 + ((_e970.y + _e974.y) * I_2));
                    } else {
                        vec2 _e990 = sc_draw_bolt(px_6, root_4, foot_2, sd, (1.15 * _e941), 1.0, scene_len_6);
                        float _e991 = core_2;
                        core_2 = (_e991 + (_e990.x * I_2));
                        float _e995 = glow_1;
                        glow_1 = (_e995 + (_e990.y * I_2));
                    }
                    continue;
                }
                if ((a_28 < 0.0)) {
                    float _e1003 = sc_leader(a_28);
                    vec2 _e1004 = sc_draw_bolt(px_6, root_4, foot_2, sd, (0.6 * _e941), _e1003, scene_len_6);
                    float _e1005 = core_2;
                    core_2 = (_e1005 + (_e1004.x * 0.12));
                    float _e1010 = glow_1;
                    glow_1 = (_e1010 + (_e1004.y * 0.1));
                    continue;
                }
                uint _e1015 = i_24;
                uint _e1017 = pcg((_e1015 ^ seed_23));
                float _e1018 = sc_stroke(a_28, _e1017);
                float I_3 = ((_e1018 * (_e920 ? 1.5 : 1.0)) * mix(0.6, 1.0, _e941));
                vec2 _e1032 = sc_draw_bolt(px_6, root_4, foot_2, sd, ((_e920 ? 1.6 : 1.0) * _e941), 1.0, scene_len_6);
                float _e1033 = core_2;
                core_2 = (_e1033 + (_e1032.x * I_3));
                float _e1037 = glow_1;
                glow_1 = (_e1037 + (_e1032.y * I_3));
            }
        }
        float _e1045 = sc_w(3u);
        uint nk_1 = uint((_e1045 + 0.5));
        bool loop_init_23 = true;
        while(true) {
            if (!loop_init_23) {
                uint _e1163 = i_25;
                i_25 = (_e1163 + 1u);
            }
            loop_init_23 = false;
            uint _e1051 = i_25;
            if ((_e1051 < min(nk_1, 64u))) {
            } else {
                break;
            }
            {
                uint _e1055 = i_25;
                float _e1057 = mh(_e1055, seed_23, 98u);
                if ((_e1057 > 0.5)) {
                    continue;
                }
                uint _e1062 = i_25;
                uint o_9 = (SC_K + (3u * _e1062));
                float _e1065 = sc_w(o_9);
                float a_29 = (_e5 - _e1065);
                if (!((a_29 < 0.0))) {
                    local_82 = (a_29 > 0.5);
                } else {
                    local_82 = true;
                }
                bool _e1075 = local_82;
                if (_e1075) {
                    continue;
                }
                float _e1078 = sc_w((o_9 + 1u));
                float _e1081 = sc_w((o_9 + 2u));
                vec3 p0_1 = vec3(_e1078, 0.0, _e1081);
                uint _e1085 = i_25;
                float _e1087 = mh(_e1085, seed_23, 99u);
                float ang_6 = (TAU * _e1087);
                uint _e1089 = i_25;
                float _e1091 = mh(_e1089, seed_23, 100u);
                float len_5 = (60.0 + (80.0 * _e1091));
                vec3 p1_ = (p0_1 + vec3((cos(ang_6) * len_5), 0.0, (sin(ang_6) * len_5)));
                float _e1106 = sc_base(length(p0_1.xz));
                vec3 ra_2 = (C_2 + vec3(p0_1.x, (_e1106 - 2.0), p0_1.z));
                float _e1115 = sc_base(length(p1_.xz));
                vec3 rb = (C_2 + vec3(p1_.x, (_e1115 - 2.0), p1_.z));
                float I_4 = (((exp((-(a_29) / 0.07)) + ((0.6 * exp((-(max((a_29 - 0.15), 0.0)) / 0.06))) * step(0.15, a_29))) * 0.6) * (1.0 - _e836));
                uint _e1144 = i_25;
                vec2 _e1154 = sc_draw_bolt(px_6, ra_2, rb, ((float(_e1144) * 3.7) + 11.0), 0.7, clamp((a_29 / 0.12), 0.0, 1.0), scene_len_6);
                float _e1155 = core_2;
                core_2 = (_e1155 + (_e1154.x * I_4));
                float _e1159 = glow_1;
                glow_1 = (_e1159 + (_e1154.y * I_4));
            }
        }
        vec3 main_root = (C_2 + vec3(0.0, 52.0, 0.0));
        float main_sd = float((seed_23 % 13u));
        if ((tf_2 > -0.16)) {
            local_83 = (tf_2 < 0.0);
        } else {
            local_83 = false;
        }
        bool _e1181 = local_83;
        if (_e1181) {
            float lead_2 = pow(clamp(((tf_2 + SC_SUCK) / SC_SUCK), 0.0, 1.0), 1.5);
            vec2 _e1190 = sc_draw_bolt(px_6, main_root, C_2, main_sd, 1.2, lead_2, scene_len_6);
            float _e1191 = core_2;
            core_2 = (_e1191 + (_e1190.x * 0.14));
            float _e1196 = glow_1;
            glow_1 = (_e1196 + (_e1190.y * 0.08));
        }
        float _e1201 = fin;
        if ((_e1201 > 0.0)) {
            vec2 _e1206 = sc_draw_bolt(px_6, main_root, C_2, main_sd, 6.5, 1.0, scene_len_6);
            float _e1207 = core_2;
            float _e1209 = fin;
            core_2 = (_e1207 + (_e1206.x * _e1209));
            float _e1212 = glow_1;
            float _e1214 = fin;
            glow_1 = (_e1212 + (_e1206.y * _e1214));
            float sp = (exp((-(tf_2) / 0.08)) * step(tf_2, 0.4));
            if ((sp > 0.01)) {
                bool loop_init_24 = true;
                while(true) {
                    if (!loop_init_24) {
                        uint _e1299 = i_26;
                        i_26 = (_e1299 + 1u);
                    }
                    loop_init_24 = false;
                    uint _e1228 = i_26;
                    if ((_e1228 < 9u)) {
                    } else {
                        break;
                    }
                    {
                        uint _e1232 = i_26;
                        uint _e1234 = i_26;
                        float _e1236 = mh(_e1234, seed_23, 113u);
                        float a_30 = (((TAU * (float(_e1232) + (0.4 * _e1236))) / 9.0) + float((seed_23 % 7u)));
                        uint _e1247 = i_26;
                        float _e1249 = mh(_e1247, seed_23, 114u);
                        float rr_5 = (50.0 + (35.0 * _e1249));
                        float _e1256 = sc_base(rr_5);
                        vec3 root_5 = (C_2 + vec3((cos(a_30) * rr_5), (_e1256 + 2.0), (sin(a_30) * rr_5)));
                        uint _e1263 = i_26;
                        float _e1265 = mh(_e1263, seed_23, 115u);
                        vec3 hit_3 = (C_2 + vec3(0.0, (12.0 + (28.0 * _e1265)), 0.0));
                        uint _e1274 = i_26;
                        vec2 _e1286 = sc_draw_bolt(px_6, root_5, hit_3, (((float(_e1274) * 23.1) + 5.0) + float((seed_23 % 11u))), 2.2, 1.0, scene_len_6);
                        float _e1287 = core_2;
                        core_2 = (_e1287 + ((_e1286.x * sp) * 1.6));
                        float _e1293 = glow_1;
                        glow_1 = (_e1293 + ((_e1286.y * sp) * 1.4));
                    }
                }
            }
        }
        vec3 _e1302 = col;
        float _e1307 = core_2;
        float _e1317 = glow_1;
        col = (_e1302 + (((((vec3(2.4, 2.4, 3.2) * min(_e1307, 3.0)) * 2.4) + ((vec3(0.42, 0.4, 1.0) * _e1317) * 1.2)) * behind_1) * _e6));
    }
    if ((tf_2 > 0.0)) {
        local_84 = (tf_2 < 1.5);
    } else {
        local_84 = false;
    }
    bool _e1332 = local_84;
    if (_e1332) {
        float near_1 = (1.0 / (1.0 + (length(C_2) / 350.0)));
        float wo = ((((0.65 * exp((-(tf_2) / 0.08))) + (0.2 * exp((-(tf_2) / 0.6)))) * near_1) * _e6);
        vec3 _e1355 = col;
        col = mix(_e1355, vec3(1.3, 1.32, 1.45), clamp(wo, 0.0, 1.0));
    }
    float _e1362 = sc_rain(_e5);
    float _e1363 = sc_fade(_e5);
    float rk_1 = (_e1362 * _e1363);
    if ((rk_1 > 0.01)) {
        local_85 = true;
    } else {
        local_85 = false;
    }
    bool _e1371 = local_85;
    if (_e1371) {
        vec4 _e1374 = _group_0_binding_4_fs.resolution;
        vec2 res_2 = _e1374.xy;
        vec2 _e1376 = uv_4;
        float edge_2 = mix(0.3, 1.0, smoothstep(0.12, 0.48, length(((_e1376 - vec2(0.5)) * vec2((res_2.x / res_2.y), 1.0)))));
        vec3 cq_1 = -(C_2);
        float _e1394 = sc_deck_r(_e5);
        float _e1397 = sc_deck_r(_e5);
        float _e1407 = sc_base(length(cq_1.xz));
        float _e1412 = sc_base(length(cq_1.xz));
        float under = ((1.0 - smoothstep((_e1394 * 0.6), (_e1397 * 0.8), length(cq_1.xz))) * (1.0 - smoothstep((_e1407 - 20.0), _e1412, cq_1.y)));
        float _e1422 = sc_rain_lines(rd_10, cq_1, vec3(2.2, -16.0, 0.8), scene_len_6, _e5);
        float streak_1 = ((_e1422 * under) * 0.8);
        vec3 _e1426 = col;
        float _e1441 = sky_flash;
        col = (_e1426 + (((((vec3(0.62, 0.66, 0.72) * streak_1) * rk_1) * edge_2) * (((amb0_ * 0.7) + vec3(0.02)) + (vec3(0.7) * min(_e1441, 2.0)))) * _e6));
    }
    vec3 _e1449 = col;
    vec3 _e1453 = linear_to_srgb(max(_e1449, vec3(0.0)));
    float _e1454 = capture();
    if ((_e1454 > 2.5)) {
        vec2 sp_1 = floor(in_1.position.xy);
        float chk = fract(((sp_1.x + sp_1.y) * 0.5));
        float ycc_y = ((_e1453.y * 0.5) + ((_e1453.x + _e1453.z) * 0.25));
        float ycc_co = (_e1453.x - _e1453.z);
        float ycc_cg = (_e1453.y - ((_e1453.x + _e1453.z) * 0.5));
        return PlOut(vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0), vec4(0.0));
    }
    return PlOut(vec4(_e1453, 1.0), vec4(0.0));
}

vec2 sc_heard() {
    vec2 _e0 = anchor_xz();
    float _e2 = block_y();
    vec2 _e5 = anchor_xz();
    vec3 C_3 = vec3(_e0.x, (_e2 + 1.0), _e5.y);
    float _e12 = _group_0_binding_4_fs.mod_params[3].x;
    float _e17 = _group_0_binding_4_fs.mod_params[3].y;
    float _e22 = _group_0_binding_4_fs.mod_params[3].z;
    vec3 me = vec3(_e12, _e17, _e22);
    float dist_1 = length((me - C_3));
    float _e26 = now();
    return vec2((((_e26 - SC_FINALE) - 0.05) - (dist_1 / 343.0)), clamp((1.5 / (1.0 + (dist_1 / 350.0))), 0.2, 1.0));
}

StageIn sc_jolt(StageIn in_2) {
    bool local_86 = false;
    bool local_87 = false;
    vec2 q_9 = vec2(0.0);
    StageIn o_2 = StageIn(vec4(0.0), vec2(0.0));
    vec2 _e1 = sc_heard();
    float s_21 = _e1.x;
    if (!((s_21 <= 0.0))) {
        local_86 = (s_21 > 6.0);
    } else {
        local_86 = true;
    }
    bool _e11 = local_86;
    if (!(_e11)) {
        float _e15 = intensity_v();
        local_87 = (_e15 <= 0.0);
    } else {
        local_87 = true;
    }
    bool _e19 = local_87;
    if (_e19) {
        return in_2;
    }
    float g_4 = _e1.y;
    float hit_4 = (((0.034 * g_4) * exp((-(s_21) / 0.22))) * smoothstep(0.0, 0.015, s_21));
    vec2 ring_2 = vec2(((0.65 * sin(((s_21 * 53.0) + 0.6))) + (0.35 * sin(((s_21 * 89.0) + 2.1)))), ((0.65 * cos(((s_21 * 47.0) + 1.3))) + (0.35 * sin(((s_21 * 77.0) + 0.4)))));
    float shud = (((0.005 * g_4) * exp((-(s_21) / 1.8))) * smoothstep(0.08, 0.4, s_21));
    vec2 sh = vec2((((0.55 * sin(((s_21 * 17.0) + 0.3))) + (0.3 * sin(((s_21 * 29.0) + 1.9)))) + (0.15 * sin((s_21 * 53.0)))), (((0.55 * cos(((s_21 * 15.0) + 2.2))) + (0.3 * sin(((s_21 * 31.0) + 0.7)))) + (0.15 * cos((s_21 * 59.0)))));
    vec2 off_3 = ((ring_2 * hit_4) + (sh * shud));
    float roll = ((((0.018 * g_4) * exp((-(s_21) / 0.3))) * sin(((s_21 * 41.0) + 0.9))) + (((0.0025 * g_4) * exp((-(s_21) / 1.8))) * sin((s_21 * 11.0))));
    vec4 _e147 = _group_0_binding_4_fs.resolution;
    vec2 res_3 = _e147.xy;
    float asp = (res_3.x / res_3.y);
    float zoom = ((1.0 + (2.2 * (hit_4 + shud))) + ((1.1 * abs(roll)) * asp));
    q_9 = (((in_2.uv - vec2(0.5)) * vec2(asp, 1.0)) / vec2(zoom));
    float _e173 = q_9.x;
    float _e177 = q_9.y;
    float _e182 = q_9.x;
    float _e186 = q_9.y;
    q_9 = (vec2(((_e173 * cos(roll)) - (_e177 * sin(roll))), ((_e182 * sin(roll)) + (_e186 * cos(roll)))) + off_3);
    o_2 = in_2;
    vec2 _e194 = q_9;
    o_2.uv = clamp(((_e194 / vec2(asp, 1.0)) + vec2(0.5)), vec2(0.0), vec2(1.0));
    vec2 _e208 = o_2.uv;
    o_2.position = vec4((_e208 * res_3), in_2.position.zw);
    StageIn _e213 = o_2;
    return _e213;
}

vec3 sc_press(vec3 c_14, vec2 uv_5) {
    bool local_88 = false;
    bool local_89 = false;
    vec3 o_3 = vec3(0.0);
    vec2 _e2 = sc_heard();
    float s_22 = _e2.x;
    if (!((s_22 < -0.21))) {
        local_88 = (s_22 > 3.0);
    } else {
        local_88 = true;
    }
    bool _e12 = local_88;
    if (!(_e12)) {
        float _e16 = intensity_v();
        local_89 = (_e16 <= 0.0);
    } else {
        local_89 = true;
    }
    bool _e20 = local_89;
    if (_e20) {
        return c_14;
    }
    float g_5 = _e2.y;
    vec4 _e24 = _group_0_binding_4_fs.resolution;
    vec2 res_4 = _e24.xy;
    float r_18 = length(((uv_5 - vec2(0.5)) * vec2((res_4.x / res_4.y), 1.0)));
    o_3 = c_14;
    float suck = (smoothstep(-0.21, -0.02, s_22) * (1.0 - smoothstep(0.0, 0.03, s_22)));
    vec3 _e46 = o_3;
    float lum_1 = dot(_e46, vec3(0.2126, 0.7152, 0.0722));
    vec3 _e52 = o_3;
    o_3 = (mix(_e52, vec3(lum_1), ((0.35 * suck) * g_5)) * (1.0 - (((0.55 * suck) * g_5) * smoothstep(0.25, 0.85, r_18))));
    float punch = ((g_5 * smoothstep(0.0, 0.012, s_22)) * exp((-(max(s_22, 0.0)) / 0.09)));
    vec3 _e79 = o_3;
    vec3 _e84 = o_3;
    o_3 = (_e79 + (((vec3(0.95, 0.97, 1.05) - (_e84 * 0.3)) * punch) * (1.0 - (0.45 * smoothstep(0.1, 0.9, r_18)))));
    float haze_3 = ((g_5 * smoothstep(0.03, 0.25, s_22)) * exp((-(max((s_22 - 0.25), 0.0)) / 1.2)));
    vec3 _e111 = o_3;
    o_3 = mix(_e111, (vec3(0.42, 0.4, 0.37) * (0.6 + (0.4 * lum_1))), (0.22 * haze_3));
    vec3 _e124 = o_3;
    return max(_e124, vec3(0.0));
}

vec4 half_px_picture(ivec2 q_10) {
    vec4 _e13 = texelFetch(_group_0_binding_6_fs, ivec2(q_10.x, ((int(uvec2(textureSize(_group_0_binding_6_fs, 0).xy).y) - 1) - q_10.y)), 0);
    return _e13;
}

vec4 half_px_extra(ivec2 q_11) {
    vec4 _e13 = texelFetch(_group_0_binding_7_fs, ivec2(q_11.x, ((int(uvec2(textureSize(_group_0_binding_7_fs, 0).xy).y) - 1) - q_11.y)), 0);
    return _e13;
}

vec4 sc_up(vec2 pos, float len_1) {
    vec4 acc_2 = vec4(0.0);
    float sw = 0.0;
    float near_dz = 1000000000.0;
    vec4 near_c = vec4(0.0, 0.0, 0.0, 1.0);
    int k_15 = 0;
    ivec2 hs_1 = ivec2(uvec2(textureSize(_group_0_binding_6_fs, 0).xy));
    vec2 h_9 = ((floor(pos) * 0.5) - vec2(0.25));
    ivec2 i0_ = ivec2(floor(h_9));
    vec2 f_28 = (h_9 - floor(h_9));
    float lp_1 = min(len_1, 60000.0);
    bool loop_init_25 = true;
    while(true) {
        if (!loop_init_25) {
            int _e86 = k_15;
            k_15 = (_e86 + 1);
        }
        loop_init_25 = false;
        int _e32 = k_15;
        if ((_e32 < 4)) {
        } else {
            break;
        }
        {
            int _e35 = k_15;
            int _e38 = k_15;
            ivec2 o_10 = ivec2((_e35 & 1), (_e38 >> 1u));
            ivec2 q_23 = min(max((i0_ + o_10), ivec2(0)), (hs_1 - ivec2(1)));
            vec4 _e49 = half_px_picture(q_23);
            vec4 _e50 = half_px_extra(q_23);
            float bw = (((o_10.x == 1) ? f_28.x : (1.0 - f_28.x)) * ((o_10.y == 1) ? f_28.y : (1.0 - f_28.y)));
            float dz = (abs((_e50.x - lp_1)) / max(lp_1, 1.0));
            float w_14 = (bw * exp((-(dz) * 24.0)));
            vec4 _e79 = acc_2;
            acc_2 = (_e79 + (_e49 * w_14));
            float _e82 = sw;
            sw = (_e82 + w_14);
            float _e84 = near_dz;
            if ((dz < _e84)) {
                near_dz = dz;
                near_c = _e49;
            }
        }
    }
    float _e89 = sw;
    if ((_e89 < 0.001)) {
        vec4 _e92 = near_c;
        return _e92;
    }
    vec4 _e93 = acc_2;
    float _e94 = sw;
    return (_e93 / vec4(_e94));
}

void main() {
    StageIn in0_1 = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    StageIn _e3 = sc_jolt(in0_1);
    float _e5 = depth_at(_e3.uv);
    vec3 _e7 = world_offset(_e3.uv, _e5);
    bool _e9 = is_sky(_e5);
    float len_6 = (!(_e9) ? length(_e7) : 1000000000.0);
    vec4 _e16 = sc_up(_e3.position.xy, len_6);
    PlOut _e17 = supercell(_e3, 2u, _e16);
    vec4 o_11 = _e17.c;
    vec3 _e21 = sc_press(o_11.xyz, in0_1.uv);
    _fs2p_location0 = vec4(_e21, o_11.w);
    return;
}

