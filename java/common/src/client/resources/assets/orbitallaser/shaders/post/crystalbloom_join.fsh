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
struct Crystal {
    vec3 B;
    vec3 a;
    vec3 e1_;
    vec3 e2_;
    float R;
    float Rt;
    float Hb;
    float tip;
    vec2 apex;
    vec4 cut;
    float hue;
    float skew;
    float g;
    float s;
};
struct CbChunk {
    vec3 C0_;
    vec3 v;
    vec4 spin;
    vec4 lo;
    vec4 hi;
    vec4 sp;
    float tl;
    float tp;
    float L;
    float wid;
    vec3 A;
    float dy;
};
struct CbDL {
    vec3 crel;
    vec3 Ld;
    vec3 sky_l;
    vec3 sun_l;
    float time;
    float seed;
    float glow_k;
};
struct CbUp {
    vec4 c;
    vec4 e;
};
struct CbHalf {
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
const int CB_N = 46;
const int CB_LEADS = 6;
const float CB_FIELD = 150.0;
const float CB_SINK = 40.0;
const float CB_STUMP = 0.5;
const float CB_PUNCH0_ = 3.5;
const float CB_PUNCH_DT = 0.62;
const float CB_BULGE = 0.7;
const float CB_STRUGGLE = 0.9;
const float CB_SURGE = 1.5;
const float CB_BLOOM0_ = 7.6;
const float CB_BLOOM_V = 4.6;
const float CB_RES = 14.0;
const float CB_ORBIT = 15.6;
const float CB_DET = 22.0;
const float CB_END = 31.0;
const float CB_LATE = 59.0;
const float CB_G = 22.0;
const int CB_ORBITERS = 32;
const float CB_BOWL = 88.0;
const float CB_BOWL_D = 28.0;
const float CB_WELL = 10.0;
const float CB_DIG_V = 70.0;
const int CB_CRACKS = 9;
const float CB_CRACK_R = 205.0;
const float CB_SHOCK_V = 170.0;
const uint CB_TAB = 1024u;
const uint CB_ORB = 1056u;
const uint CB_SPB = 1152u;
const uint CB_SPW = 96u;
const uint CB_PCB = 5568u;
const uint CB_PCW = 32u;
vec2 CB_DIRS_at(int i) {
    switch (i) {
        case 0: return vec2(1.0, 0.0);
        case 1: return vec2(0.5, 0.8660254);
        case 2: return vec2(-0.5, 0.8660254);
        case 3: return vec2(-1.0, 0.0);
        case 4: return vec2(-0.5, -0.8660254);
        case 5: return vec2(0.5, -0.8660254);
        default: return vec2(0);
    }
}
const float CB_WEDGE = 0.5;
const float CB_WEDGE_K = 0.003;
const float CB_WEDGE_MAX = 0.4;
const float CB_IMPACT = 0.15;
const float CB_FADE = 0.25;
const float CB_RISE_END = 6.0;
const float CB_SURGE_END = 6.0;
const float CB_SURGE_BLOOM = 3.0;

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
    float n_3 = _group_0_binding_4_fs.view_params.x;
    float f_12 = _group_0_binding_4_fs.view_params.y;
    return ((n_3 * f_12) / ((depth_1 * (f_12 - n_3)) + n_3));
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
    vec3 lo = (c_1 / vec3(12.92));
    vec3 hi = pow(((c_1 + vec3(0.055)) / vec3(1.055)), vec3(2.4));
    return mix(hi, lo, lessThanEqual(c_1, vec3(0.04045)));
}

vec3 linear_to_srgb(vec3 c_2) {
    vec3 lo_1 = (c_2 * 12.92);
    vec3 hi_1 = ((1.055 * pow(c_2, vec3(0.41666666))) - vec3(0.055));
    return mix(hi_1, lo_1, lessThanEqual(c_2, vec3(0.0031308)));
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
    int i_37 = int((_e5 + 0.5));
    if ((i_37 <= 0)) {
        return c_3;
    }
    switch(i_37) {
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
    vec2 i_38 = floor(p_2);
    vec2 f_13 = fract(p_2);
    vec2 u_7 = ((f_13 * f_13) * (vec2(3.0) - (2.0 * f_13)));
    float _e10 = hash21_(i_38);
    float _e15 = hash21_((i_38 + vec2(1.0, 0.0)));
    float _e20 = hash21_((i_38 + vec2(0.0, 1.0)));
    float _e25 = hash21_((i_38 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_7.x), mix(_e20, _e25, u_7.x), u_7.y);
}

float fbm(vec2 p_3) {
    vec2 o_8 = vec2(17.3, 9.1);
    vec2 q1_ = ((p_3 * 2.03) + o_8);
    vec2 q2_ = ((q1_ * 2.03) + o_8);
    vec2 q3_ = ((q2_ * 2.03) + o_8);
    vec2 q4_ = ((q3_ * 2.03) + o_8);
    float _e16 = vnoise(p_3);
    float _e19 = vnoise(q1_);
    float _e23 = vnoise(q2_);
    float _e27 = vnoise(q3_);
    float _e31 = vnoise(q4_);
    return (((((0.5 * _e16) + (0.25 * _e19)) + (0.125 * _e23)) + (0.0625 * _e27)) + (0.03125 * _e31));
}

float vnoise3_(vec3 p_4) {
    vec3 i_39 = floor(p_4);
    vec3 f_14 = fract(p_4);
    vec3 u_8 = ((f_14 * f_14) * (vec3(3.0) - (2.0 * f_14)));
    float _e10 = hash31_(i_39);
    float _e16 = hash31_((i_39 + vec3(1.0, 0.0, 0.0)));
    float a_11 = mix(_e10, _e16, u_8.x);
    float _e24 = hash31_((i_39 + vec3(0.0, 1.0, 0.0)));
    float _e30 = hash31_((i_39 + vec3(1.0, 1.0, 0.0)));
    float b_7 = mix(_e24, _e30, u_8.x);
    float _e38 = hash31_((i_39 + vec3(0.0, 0.0, 1.0)));
    float _e44 = hash31_((i_39 + vec3(1.0, 0.0, 1.0)));
    float c_22 = mix(_e38, _e44, u_8.x);
    float _e52 = hash31_((i_39 + vec3(0.0, 1.0, 1.0)));
    float _e58 = hash31_((i_39 + vec3(1.0, 1.0, 1.0)));
    float d_12 = mix(_e52, _e58, u_8.x);
    return mix(mix(a_11, b_7, u_8.y), mix(c_22, d_12, u_8.y), u_8.z);
}

float fbm3_(vec3 p_5) {
    vec3 q_11 = ((p_5 * 2.07) + vec3(5.1, 1.3, 7.7));
    vec3 r_10 = ((q_11 * 2.11) + vec3(2.9, 8.3, 4.1));
    float _e15 = vnoise3_(p_5);
    float _e18 = vnoise3_(q_11);
    float _e22 = vnoise3_(r_10);
    return (((0.55 * _e15) + (0.3 * _e18)) + (0.15 * _e22));
}

uint pcg(uint x) {
    uint s_7 = ((x * 747796405u) + 2891336453u);
    uint w_4 = (((s_7 >> ((s_7 >> 28u) + 4u)) ^ s_7) * 277803737u);
    return ((w_4 >> 22u) ^ w_4);
}

float fh21_(vec2 p_6) {
    uvec2 q_12 = uvec2(ivec2(floor(p_6)));
    uint _e6 = pcg(q_12.y);
    uint _e8 = pcg((q_12.x ^ _e6));
    return (float(_e8) * 2.3283064e-10);
}

float fh31_(vec3 p_7) {
    uvec3 q_13 = uvec3(ivec3(floor(p_7)));
    uint _e7 = pcg(q_13.z);
    uint _e9 = pcg((q_13.y ^ _e7));
    uint _e11 = pcg((q_13.x ^ _e9));
    return (float(_e11) * 2.3283064e-10);
}

float fvnoise(vec2 p_8) {
    vec2 i_40 = floor(p_8);
    vec2 f_15 = fract(p_8);
    vec2 u_9 = ((f_15 * f_15) * (vec2(3.0) - (2.0 * f_15)));
    float _e10 = fh21_(i_40);
    float _e15 = fh21_((i_40 + vec2(1.0, 0.0)));
    float _e22 = fh21_((i_40 + vec2(0.0, 1.0)));
    float _e27 = fh21_((i_40 + vec2(1.0, 1.0)));
    return mix(mix(_e10, _e15, u_9.x), mix(_e22, _e27, u_9.x), u_9.y);
}

float ffbm(vec2 p_9) {
    float _e1 = fvnoise(p_9);
    float _e10 = fvnoise(((p_9 * 2.03) + vec2(17.3, 9.1)));
    float _e20 = fvnoise(((p_9 * 4.1) + vec2(3.1, 5.7)));
    return (((0.55 * _e1) + (0.3 * _e10)) + (0.15 * _e20));
}

float fvnoise3_(vec3 p_10) {
    vec3 i_41 = floor(p_10);
    vec3 f_16 = fract(p_10);
    vec3 u_10 = ((f_16 * f_16) * (vec3(3.0) - (2.0 * f_16)));
    float _e10 = fh31_(i_41);
    float _e16 = fh31_((i_41 + vec3(1.0, 0.0, 0.0)));
    float a_12 = mix(_e10, _e16, u_10.x);
    float _e24 = fh31_((i_41 + vec3(0.0, 1.0, 0.0)));
    float _e30 = fh31_((i_41 + vec3(1.0, 1.0, 0.0)));
    float b_8 = mix(_e24, _e30, u_10.x);
    float _e38 = fh31_((i_41 + vec3(0.0, 0.0, 1.0)));
    float _e44 = fh31_((i_41 + vec3(1.0, 0.0, 1.0)));
    float c_23 = mix(_e38, _e44, u_10.x);
    float _e52 = fh31_((i_41 + vec3(0.0, 1.0, 1.0)));
    float _e58 = fh31_((i_41 + vec3(1.0, 1.0, 1.0)));
    float d_13 = mix(_e52, _e58, u_10.x);
    return mix(mix(a_12, b_8, u_10.y), mix(c_23, d_13, u_10.y), u_10.z);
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
    float c_24 = cos(_e0);
    float s_8 = sin(_e0);
    return vec4(c_24, s_8, -(s_8), c_24);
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
    float u_11 = clamp((dot(ap, dir_1) / len_2), 0.0, 1.0);
    float _e23 = bolt_disp(len_2, u_11, seed_1, tq_1);
    float off_2 = (dot(ap, nrm) - _e23);
    float along = (dot(ap, dir_1) - (u_11 * len_2));
    float d_14 = length(vec2(off_2, along));
    float w_5 = (wid * (1.0 - (0.75 * u_11)));
    float core_2 = exp(-(pow((d_14 / w_5), 2.0)));
    float g_2 = (1.0 / (1.0 + pow((d_14 / (w_5 * 3.0)), 2.0)));
    return vec3(core_2, (g_2 * g_2), u_11);
}

vec2 seg_soft(vec2 p_14, vec2 a_2, vec2 b_2, float w) {
    vec2 ab_1 = (b_2 - a_2);
    float l2_ = max(dot(ab_1, ab_1), 1e-8);
    float u_12 = clamp((dot((p_14 - a_2), ab_1) / l2_), 0.0, 1.0);
    float d_15 = length((p_14 - (a_2 + (ab_1 * u_12))));
    float ww = (w * (1.0 - (0.65 * u_12)));
    return vec2(exp(-(pow((d_15 / ww), 2.0))), (1.0 / (1.0 + pow((d_15 / (ww * 4.0)), 2.0))));
}

float tri_line(float r, float ang, float R, float w_1) {
    float a_13 = (ang - (floor(((ang / 2.0943952) + 0.5)) * 2.0943952));
    float d_16 = ((r * cos(a_13)) - (R * 0.5));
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
    vec3 q_14 = (d_2 * 140.0);
    vec3 f_17 = (fract(q_14) - vec3(0.5));
    float _e11 = fh31_((floor(q_14) + vec3(seed_2)));
    float star = ((step(0.975, _e11) * exp((-(dot(f_17, f_17)) * 40.0))) * (0.5 + (4.0 * fract((_e11 * 37.0)))));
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
    vec3 c_25 = (_e10 * dim);
    float _e12 = depth_at(uvs);
    bool _e13 = is_sky(_e12);
    if (_e13) {
        vec3 _e14 = bh_sky(dir, seed_3);
        return mix(c_25, _e14, (sky_env * 0.94));
    }
    return c_25;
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
    float c_26 = cos(ang_1);
    float s_9 = sin(ang_1);
    return (((v_3 * c_26) + (cross(a_3, v_3) * s_9)) + ((a_3 * dot(a_3, v_3)) * (1.0 - c_26)));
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
    vec3 ta_2 = ((vec3(-1.0) - ro_l) * inv);
    vec3 tb_1 = ((vec3(1.0) - ro_l) * inv);
    vec3 tlo = min(ta_2, tb_1);
    vec3 thi = max(ta_2, tb_1);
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
    float u_13 = min(ub, (flung ? u_f : lag_2));
    vec3 E1_ = normalize((vec3(1.0, 0.0, 0.0) - (n * n.x)));
    vec3 E2_ = normalize(((vec3(0.0, 0.0, 1.0) - (n * n.z)) - (E1_ * dot(vec3(0.0, 0.0, 1.0), E1_))));
    float rsn = max(rs_2, 0.6);
    float _e89 = bh_fall(_e32, u_13);
    float th = (_e31 - (((3.0 + (3.0 * _e37)) * u_13) * u_13));
    float lift = smoothstep(0.0, 0.45, u_13);
    vec2 src = (floor((tgt.xz + (vec2(cos(_e31), sin(_e31)) * _e32))) + (_e33 ? vec2(0.0) : vec2(0.5)));
    float _e113 = block_y();
    float gy = (_e113 + (_e33 ? 0.0 : 0.5));
    vec3 ground = (vec3(src.x, gy, src.y) - cam);
    vec3 ground_r = (vec3((tgt.x - cam.x), (gy - cam.y), (tgt.z - cam.z)) + (vec3(cos(th), 0.0, sin(th)) * _e89));
    vec3 gp = mix(ground, ground_r, smoothstep(0.0, 0.15, u_13));
    vec3 dp_2 = (H_1 + (((E1_ * cos(th)) + (E2_ * sin(th))) * _e89));
    c_10 = (mix(gp, dp_2, lift) + vec3(0.0, (sin((lift * 3.14159)) * 7.0), 0.0));
    alive = smoothstep(0.0, 0.05, s_10);
    float _e163 = bh_tide_max(_e32, l0_2, _e89, u_13, lag_2);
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
        float dt_4 = ((ub - u_f) * T_in);
        vec3 tdir = ((E1_ * sin(th)) - (E2_ * cos(th)));
        vec3 _e187 = c_10;
        c_10 = (_e187 + (((tdir * 65.0) + (n * 16.0)) * dt_4));
        float _e195 = alive;
        alive = (_e195 * (1.0 - smoothstep(2.5, 4.0, dt_4)));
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
    pc.tide = vec4(_e32, l0_2, u_13, lag_2);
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
    float b_9 = length((H_2 - (rd_1 * tc)));
    float t0_6 = max((tc - infl), 0.0);
    if ((b_9 < infl)) {
        local_9 = ((tc + infl) > 0.0);
    } else {
        local_9 = false;
    }
    bool _e54 = local_9;
    if (_e54) {
        local_10 = (scene_len > t0_6);
    } else {
        local_10 = false;
    }
    bool _e59 = local_10;
    if (_e59) {
        L.on = true;
        pp = (((rd_1 * t0_6) - H_2) / vec3(rs_l));
        v_4 = rd_1;
        travel = t0_6;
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
                float dt_5 = clamp(((r_11 - 0.9) * 0.16), 0.03, 1.5);
                vec3 prev = pp;
                float r2_ = (r_11 * r_11);
                vec3 _e116 = v_4;
                vec3 _e119 = pp;
                v_4 = normalize((_e116 - ((((1.5 * h2_) * _e119) / vec3(((r2_ * r2_) * r_11))) * dt_5)));
                vec3 _e128 = pp;
                vec3 _e129 = v_4;
                pp = (_e128 + (_e129 * dt_5));
                float _e132 = travel;
                travel = (_e132 + (dt_5 * rs_l));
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
                    float dr_2 = length(x_12);
                    if ((dr_2 > 2.34)) {
                        local_14 = (dr_2 < DISK_OUT);
                    } else {
                        local_14 = false;
                    }
                    bool _e167 = local_14;
                    if (_e167) {
                        vec2 dx = vec2(dot(x_12, e1_), dot(x_12, e2_));
                        float rot_1 = ((-(time) * 5.5) / pow(dr_2, 1.5));
                        vec2 q_15 = vec2(((dx.x * cos(rot_1)) - (dx.y * sin(rot_1))), ((dx.x * sin(rot_1)) + (dx.y * cos(rot_1))));
                        float _e197 = fbm(((q_15 * 0.9) + vec2(seed_9, 3.0)));
                        float bands = (0.55 + (0.45 * sin(((dr_2 * 7.0) + (_e197 * 7.0)))));
                        float dens = clamp((bands * (0.35 + (1.1 * _e197))), 0.0, 1.0);
                        float edge_1 = (smoothstep(2.34, 2.9899998, dr_2) * (1.0 - smoothstep(4.9500003, DISK_OUT, dr_2)));
                        vec3 tdir_1 = normalize(cross(n_1, x_12));
                        float beta = (0.62 * sqrt((DISK_IN / dr_2)));
                        vec3 _e234 = v_4;
                        float g_3 = (sqrt((1.0 - (beta * beta))) / (1.0 - (beta * dot(tdir_1, -(_e234)))));
                        float temp = ((((pow((DISK_IN / dr_2), 0.85) * (0.7 + (0.4 * _e197))) * g_3) * 0.95) * hot);
                        float a_d = (clamp(((dens * edge_1) * 1.1), 0.0, 1.0) * disk_env);
                        vec3 _e259 = acc;
                        float _e260 = trans;
                        vec3 _e262 = disk_ramp(temp);
                        acc = (_e259 + ((((_e260 * a_d) * _e262) * min(((g_3 * g_3) * g_3), 4.0)) * 1.6));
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
    vec3 i_42 = floor(p_15);
    vec3 f_18 = (p_15 - i_42);
    vec3 u_14 = (((f_18 * f_18) * f_18) * ((f_18 * ((f_18 * 6.0) - vec3(15.0))) + vec3(10.0)));
    vec3 _e15 = grad3_(i_42);
    float n000_ = dot(_e15, f_18);
    vec3 _e22 = grad3_((i_42 + vec3(1.0, 0.0, 0.0)));
    float n100_ = dot(_e22, (f_18 - vec3(1.0, 0.0, 0.0)));
    vec3 _e34 = grad3_((i_42 + vec3(0.0, 1.0, 0.0)));
    float n010_ = dot(_e34, (f_18 - vec3(0.0, 1.0, 0.0)));
    vec3 _e46 = grad3_((i_42 + vec3(1.0, 1.0, 0.0)));
    float n110_ = dot(_e46, (f_18 - vec3(1.0, 1.0, 0.0)));
    vec3 _e58 = grad3_((i_42 + vec3(0.0, 0.0, 1.0)));
    float n001_ = dot(_e58, (f_18 - vec3(0.0, 0.0, 1.0)));
    vec3 _e70 = grad3_((i_42 + vec3(1.0, 0.0, 1.0)));
    float n101_ = dot(_e70, (f_18 - vec3(1.0, 0.0, 1.0)));
    vec3 _e82 = grad3_((i_42 + vec3(0.0, 1.0, 1.0)));
    float n011_ = dot(_e82, (f_18 - vec3(0.0, 1.0, 1.0)));
    vec3 _e94 = grad3_((i_42 + vec3(1.0, 1.0, 1.0)));
    float n111_ = dot(_e94, (f_18 - vec3(1.0, 1.0, 1.0)));
    float x0_1 = mix(mix(n000_, n100_, u_14.x), mix(n010_, n110_, u_14.x), u_14.y);
    float x1_1 = mix(mix(n001_, n101_, u_14.x), mix(n011_, n111_, u_14.x), u_14.y);
    return ((mix(x0_1, x1_1, u_14.z) * 0.75) + 0.5);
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
    vec2 i_43 = floor(p_17);
    vec2 f_19 = (p_17 - i_43);
    vec2 u_15 = (((f_19 * f_19) * f_19) * ((f_19 * ((f_19 * 6.0) - vec2(15.0))) + vec2(10.0)));
    vec2 _e15 = grad2_(i_43);
    float a_14 = dot(_e15, f_19);
    vec2 _e21 = grad2_((i_43 + vec2(1.0, 0.0)));
    float b_10 = dot(_e21, (f_19 - vec2(1.0, 0.0)));
    vec2 _e31 = grad2_((i_43 + vec2(0.0, 1.0)));
    float c_27 = dot(_e31, (f_19 - vec2(0.0, 1.0)));
    vec2 _e41 = grad2_((i_43 + vec2(1.0, 1.0)));
    float d_17 = dot(_e41, (f_19 - vec2(1.0, 1.0)));
    return ((mix(mix(a_14, b_10, u_15.x), mix(c_27, d_17, u_15.x), u_15.y) * 0.9) + 0.5);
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
    uint i_44 = uint(fi_4);
    uint s_11 = uint(seed_11);
    float _e5 = mh(i_44, s_11, 5u);
    if ((_e5 < 0.33)) {
        float _e10 = mh(i_44, s_11, 6u);
        uint c_28 = (100u + min(uint((_e10 * 6.0)), 5u));
        float _e18 = mh(c_28, s_11, 1u);
        float ca = (_e18 * TAU);
        float _e23 = mh(c_28, s_11, 2u);
        float cr = (24.0 + (90.0 * sqrt(_e23)));
        float _e29 = mh(i_44, s_11, 7u);
        float oa = (_e29 * TAU);
        float _e33 = mh(i_44, s_11, 8u);
        float orr = (3.0 + (11.0 * _e33));
        vec2 pos_1 = ((vec2(cos(ca), sin(ca)) * cr) + (vec2(cos(oa), sin(oa)) * orr));
        float _e48 = mh(c_28, s_11, 3u);
        float _e54 = mh(i_44, s_11, 9u);
        return vec3(pos_1, ((3.0 + (8.5 * _e48)) + (1.4 * _e54)));
    }
    float _e60 = mh(i_44, s_11, 1u);
    float a_15 = (_e60 * TAU);
    float _e65 = mh(i_44, s_11, 2u);
    float r_12 = (14.0 + (106.0 * sqrt(_e65)));
    float _e75 = mh(i_44, s_11, 3u);
    return vec3((cos(a_15) * r_12), (sin(a_15) * r_12), (2.5 + (9.5 * _e75)));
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
    float t_5 = max(dot(rd_2, (a_5 + (ab_2 * _e23))), 0.0);
    s_1 = clamp((dot(((rd_2 * t_5) - a_5), ab_2) / l2_1), 0.0, 1.0);
    float _e37 = s_1;
    float _e42 = s_1;
    return vec3(length(((rd_2 * t_5) - (a_5 + (ab_2 * _e37)))), t_5, _e42);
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
        float u_16 = (td / MS_OUT);
        float lead = (((MS_FAR * u_16) * u_16) * u_16);
        float lag_3 = (MS_FAR * pow(u_16, 4.5));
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
            float u_17 = clamp((ta_3 / MS_IN), 0.0, 1.0);
            float _e80 = far_1;
            far_1 = (_e80 + (MS_FAR * pow((1.0 - u_17), 4.0)));
            float s_14 = max((1.0 - pow((1.0 - u_17), 2.2)), 0.002);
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
    vec2 a_16 = abs(q_2);
    float _e11 = ms_sponson(q_2.x);
    d_3 = max(((a_16.x - MS_HL) + inset), (((a_16.y - MS_HW) - _e11) + inset));
    float _e16 = d_3;
    d_3 = max(_e16, ((((a_16.x + a_16.y) - 760.0) + (inset * 1.4142)) * 0.7071));
    float _e29 = d_3;
    return max(_e29, ((((a_16.y + (0.8181818 * (q_2.x - 340.0))) - MS_HW) / sqrt((1.0 + (0.8181818 * 0.8181818)))) + inset));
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
    vec2 pb_3 = (cam_2.xz + (rd_4.xz * (((f_4.y0_ + (MS_TOP * f_4.sy)) - cam_2.y) / rd_4.y)));
    vec2 ab_3 = (pb_3 - pa);
    vec2 _e50 = ms_world(f_4, vec2(0.0));
    float u_18 = clamp((dot((_e50 - pa), ab_3) / max(dot(ab_3, ab_3), 0.0001)), 0.0, 1.0);
    if ((length(((pa + (ab_3 * u_18)) - _e50)) > (640.0 * max(f_4.sx, f_4.sz)))) {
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
    vec2 c_29 = floor((q_6 / size));
    vec2 fr = (q_6 - (c_29 * size));
    float e_2 = min(min(fr.x, (size.x - fr.x)), min(fr.y, (size.y - fr.y)));
    float seam = ((1.0 - smoothstep((0.45 * 0.5), (0.45 + fp), e_2)) * min(1.0, ((2.0 * 0.45) / max(fp, 0.001))));
    float _e59 = fh21_(((c_29 * vec2(1.0, 1.7)) + (size * 0.37)));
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
    vec2 q_16 = h.q;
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
    float _e78 = fh21_((floor((q_16 / vec2(23.0))) + vec2(77.0, 1.0)));
    float on_at = ((0.35 + ((0.25 * (q_16.x + MS_HL)) / 1120.0)) + (0.06 * _e78));
    float on_1 = smoothstep(on_at, (on_at + 0.05), wake);
    float chase = (pow((0.5 + (0.5 * sin(((q_16.x * 0.025) - (time_1 * 7.0))))), 6.0) * chase_on);
    float glow_1 = ((((0.25 + (0.9 * lit)) + (1.6 * chase)) * boost) * on_1);
    if ((h.kind <= 2)) {
        vec4 _e123 = ms_plates(q_16, fp_2);
        uvec3 _e131 = pcg3d(uvec3(ivec3(ivec2(floor((q_16 / _e123.zw))), 9)));
        vec3 hv_1 = (vec3(_e131) * 2.3283064e-10);
        nl_1 = normalize(vec3(((hv_1.x - 0.5) * 0.45), -1.0, ((hv_1.y - 0.5) * 0.45)));
        rough = (0.15 + (0.6 * hv_1.z));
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
            local_26 = (abs(q_16.y) > 70.0);
        } else {
            local_26 = false;
        }
        bool _e379 = local_26;
        if (_e379) {
            float lz = ((abs(q_16.y) - 70.0) / 34.0);
            float fl = fract(lz);
            float _e387 = tone;
            float _e391 = fh21_(vec2(floor(lz), 61.0));
            tone = (_e387 * (0.85 + (0.3 * _e391)));
            float _e397 = tone;
            tone = ((_e397 * (1.0 - (0.5 * exp(((-(fl) * 34.0) / 2.5))))) + (0.9 * exp(((-((1.0 - fl)) * 34.0) / max(1.0, fp_2)))));
        }
        if ((h.kind == 2)) {
            vec2 fc = floor((q_16 / vec2(80.0, 60.0)));
            float _e433 = fh21_((fc + vec2(13.0, 29.0)));
            if ((_e433 > 0.62)) {
                local_27 = (abs(q_16.x) < 440.0);
            } else {
                local_27 = false;
            }
            bool _e443 = local_27;
            if (_e443) {
                float rdl_1 = dot(rd_5.xz, f_5.ax);
                float fin = smoothstep(0.3, 0.7, fract(((q_16.x / 3.0) + (0.2 * sign(rdl_1)))));
                float _e458 = tone;
                tone = (_e458 * mix(0.8, (0.45 + (0.7 * fin)), clamp((1.6 - (fp_2 / 1.5)), 0.0, 1.0)));
                rough = 0.5;
            }
        }
        if ((q_16.x > 310.0)) {
            local_28 = (h.kind > 0);
        } else {
            local_28 = false;
        }
        bool _e481 = local_28;
        if (_e481) {
            vec2 sc_2 = floor((q_16 / vec2(16.0)));
            float _e490 = fh21_((sc_2 + vec2(5.0, 83.0)));
            vec2 dv = (q_16 - ((sc_2 + vec2(0.5)) * 16.0));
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
        float _e579 = ms_tier(q_16, h.kind);
        float edge_2 = -(_e579);
        if ((h.kind == 0)) {
            float _e592 = ms_eye(q_16);
            local_31 = (_e592 < 2.0);
        } else {
            local_31 = false;
        }
        bool _e596 = local_31;
        float bevel = ((1.0 - smoothstep(0.0, (2.5 + fp_2), edge_2)) * (_e596 ? 0.0 : 1.0));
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
        emit = (_e667 + ((green * _e668) * glow_1));
        if ((h.kind > 0)) {
            float row = floor((q_16.y / 6.0));
            float _e688 = fh21_((vec2(row, floor((q_16.x / 90.0))) + vec2(3.0, 17.0)));
            float wx = floor((q_16.x / 2.0));
            float _e698 = fh21_((vec2(wx, row) + vec2(41.0, 5.0)));
            if ((_e688 > 0.64)) {
                local_32 = (_e698 > 0.72);
            } else {
                local_32 = false;
            }
            bool _e706 = local_32;
            if (_e706) {
                float d_18 = length((q_16 - vec2(((wx * 2.0) + 1.0), ((row * 6.0) + 3.0))));
                float flick = (0.6 + (0.4 * step(0.2, fract(((_e698 * 13.0) + (floor((time_1 * 0.5)) * 0.37))))));
                vec3 _e733 = emit;
                float _e739 = ms_line(d_18, 0.45, fp_2);
                emit = (_e733 + (((((vec3(0.55, 1.5, 0.6) * _e739) * flick) * boost) * on_1) * 0.6));
            }
        }
        if ((h.kind == 2)) {
            float cx_1 = floor((q_16.x / 40.0));
            float lx = ((cx_1 * 40.0) + 20.0);
            float _e760 = ms_half_w(lx);
            float d_19 = length((q_16 - vec2(lx, (sign(q_16.y) * (_e760 - 14.0)))));
            float blink = step(0.82, fract(((time_1 * 0.9) - (cx_1 * 0.11))));
            vec3 rc = ((q_16.y > 0.0) ? vec3(0.08, 1.1, 0.18) : vec3(0.4, 2.6, 0.5));
            vec3 _e787 = emit;
            float _e794 = ms_line(d_19, 1.3, fp_2);
            emit = (_e787 + (((mix(rc, vec3(3.5, 4.0, 3.5), blink) * _e794) * (0.6 + (1.4 * blink))) * boost));
        }
    } else {
        if ((h.kind == 4)) {
            vec2 e_4 = (q_16 - vec2(70.0, 0.0));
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
                vec2 hq = (q_16 - vec2(-290.0, 0.0));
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
                    int k_26 = ((h.h > MS_TIER_B) ? ((h.h > MS_TIER_C) ? 2 : 1) : 0);
                    float _e1012 = ms_tier((q_16 + vec2(1.0, 0.0)), k_26);
                    float _e1017 = ms_tier((q_16 - vec2(1.0, 0.0)), k_26);
                    float _e1023 = ms_tier((q_16 + vec2(0.0, 1.0)), k_26);
                    float _e1028 = ms_tier((q_16 - vec2(0.0, 1.0)), k_26);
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
                float u_19 = ((h.kind == 5) ? (atan(q_16.y, (q_16.x - MS_EM_X)) * MS_EYE_R) : dot(q_16, vec2(-(_e1076), _e1079)));
                float deck = (abs((fract((h.h / 5.0)) - 0.5)) * 5.0);
                float deck_l = mix(mix(0.45, 1.0, clamp(((deck - 0.3) / max((fp_2 * 0.5), 0.2)), 0.0, 1.0)), 0.93, smoothstep(0.7, 2.2, fp_2));
                float _e1125 = fh21_(vec2(floor((u_19 / 30.0)), 9.0));
                tone = ((0.8 * deck_l) * (0.75 + (0.4 * _e1125)));
                float _e1136 = fh21_(vec2(floor((u_19 / 30.0)), 19.0));
                rough = (0.3 + (0.4 * _e1136));
                vec2 wc = vec2(floor((u_19 / 3.5)), floor((h.h / 5.0)));
                float _e1153 = fh21_((wc + vec2(3.0, 51.0)));
                float win = ((step(((h.kind == 7) ? 0.55 : 0.88), _e1153) * step(1.2, deck)) * step(abs((fract((u_19 / 3.5)) - 0.5)), 0.3));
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
                    local_34 = (q_16.x > 556.0);
                } else {
                    local_34 = false;
                }
                bool _e1228 = local_34;
                if (_e1228) {
                    float rib = (abs((fract((q_16.y / 14.0)) - 0.5)) * 14.0);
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
                    float r_14 = (big ? 34.0 : 14.0);
                    float zc = ((floor((q_16.y / pitch)) + 0.5) * pitch);
                    float vc = (big ? 103.0 : 14.0);
                    float d_20 = length(vec2((q_16.y - zc), (h.h - vc)));
                    if ((abs(zc) < (big ? 200.0 : 160.0))) {
                        local_36 = (d_20 < (r_14 * 1.3));
                    } else {
                        local_36 = false;
                    }
                    bool _e1314 = local_36;
                    if (_e1314) {
                        float _e1315 = tone;
                        tone = (_e1315 * mix(1.0, 0.25, step(d_20, r_14)));
                        float _e1323 = ms_line((d_20 - r_14), 1.5, fp_2);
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
    vec3 n_4 = normalize((((vec3(f_5.ax.x, 0.0, f_5.ax.y) * _e1357) + vec3(0.0, _e1360, 0.0)) + (vec3(f_5.sd.x, 0.0, f_5.sd.y) * _e1372)));
    vec3 r_15 = reflect(rd_5, n_4);
    float cosv = max(dot(-(rd_5), n_4), 0.0);
    float fres = (0.45 + (0.55 * pow((1.0 - cosv), 5.0)));
    vec3 _e1389 = ms_env(r_15, haze_1, sun_1, day_1);
    float _e1390 = luminance(haze_1);
    float _e1404 = rough;
    vec3 env_2 = mix(_e1389, (((mix(haze_1, vec3(_e1390), 0.65) * 0.6) + (vec3(0.08, 0.085, 0.07) * day_1)) * 0.6), (_e1404 * 0.8));
    vec3 sun_c = ((vec3(2.5, 2.3, 2.0) * day_1) * step(0.0, sun_1.y));
    float _e1420 = rough;
    float _e1426 = rough;
    vec3 glint = ((((sun_c * pow(max(dot(r_15, sun_1), 0.0), mix(300.0, 20.0, _e1420))) * (1.0 - _e1426)) * max(dot(n_4, sun_1), 0.0)) * 4.0);
    float _e1440 = tone;
    vec3 metal = (vec3(0.42, 0.43, 0.44) * _e1440);
    c_11 = ((metal * ((env_2 * fres) + glint)) + (((metal * 0.04) * (haze_1 + (vec3(0.1) * day_1))) * max(dot(n_4, sun_1), 0.0)));
    vec3 lf = (X - focus);
    vec3 _e1459 = c_11;
    vec3 _e1464 = ship_tint(vec3(0.4, 2.0, 0.6));
    c_11 = (_e1459 + (((((metal * _e1464) * ((core * 0.8) + (beam * 1.6))) * 4000.0) / vec3((dot(lf, lf) + 2500.0))) * 0.3));
    float hz_1 = (1.0 - exp((-(h.t) / 3000.0)));
    vec3 _e1489 = c_11;
    vec3 _e1495 = emit;
    vec3 _e1496 = ship_tint(_e1495);
    return (mix(_e1489, (haze_1 * 0.6), (hz_1 * 0.35)) + (_e1496 * exp((-(h.t) / 3000.0))));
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
        bool up_2 = (mode_1 == 4);
        float head = (MS_HL - (30000.0 * pow(clamp((-(ta) / 0.3), 0.0, 1.0), 2.0)));
        vec2 _e123 = ms_world(base_2, vec2((up_2 ? 0.0 : head), 0.0));
        vec2 _e130 = ms_world(base_2, vec2((up_2 ? 0.0 : (head - 30000.0)), 0.0));
        float ya = (base_2.y0_ + (up_2 ? ((MS_TOP - head) + MS_HL) : 30.0));
        vec3 _e151 = ray_seg(rd_6, (vec3(_e123.x, ya, _e123.y) - cam_4), (vec3(_e130.x, (ya + (up_2 ? 30000.0 : 0.0)), _e130.y) - cam_4));
        float w_7 = max(3.0, (_e151.y * 0.0015));
        if (!(sky_1)) {
            local_52 = (_e151.y > scene_len_1);
        } else {
            local_52 = false;
        }
        bool _e163 = local_52;
        float vis = (_e163 ? 0.0 : 1.0);
        vec3 _e167 = add;
        add = (_e167 + (((((((vec3(1.2, 2.6, 1.5) * exp(-(pow((_e151.x / w_7), 2.0)))) * (3.0 / w_7)) * 2.0) * smoothstep(-0.3, -0.1, ta)) * (1.0 - smoothstep(0.0, 0.06, ta))) * vis) * k_7));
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
                float vis_1 = (_e252 ? 0.0 : 1.0);
                vec3 _e256 = add;
                add = (_e256 + ((((((vec3(0.4, 2.2, 0.6) * exp(-(pow((_e236.x / w_8), 2.0)))) * (16.0 / w_8)) * (1.0 - _e236.z)) * 0.8) * vis_1) * k_7));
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
                float a_17 = ((float(_e27) * TAU) / 6.0);
                vec2 _e40 = ms_world(f_8, vec2((MS_EM_X + (cos(a_17) * 30.0)), (sin(a_17) * 30.0)));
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
                float vis_2 = (_e72 ? 0.0 : 1.0);
                int _e78 = i_10;
                float flick_1 = (0.8 + (0.2 * sin(((time_3 * 40.0) + (float(_e78) * 2.1)))));
                vec3 _e88 = add_1;
                add_1 = (_e88 + (((((((vec3(2.6, 4.8, 2.6) * exp(-(pow((_e48.x / (w_9 * 0.5)), 2.0)))) + (vec3(0.15, 1.4, 0.3) * exp(-(pow((_e48.x / (w_9 * 2.5)), 2.0))))) * (1.2 / w_9)) * conv_env) * flick_1) * vis_2) * k_8));
            }
        }
    }
    if ((core_env > 0.001)) {
        float tc_1 = dot(focus_1, rdb);
        if ((tc_1 > 0.0)) {
            float dc = length((focus_1 - (rdb * tc_1)));
            float R_11 = ((1.0 + (3.5 * core_env)) * (1.0 + (0.08 * sin((time_3 * 33.0)))));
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
            add_1 = (_e164 + ((((((vec3(5.0, 6.0, 5.0) * exp(-(pow((dc / R_11), 2.0)))) + ((vec3(0.6, 2.6, 0.8) * exp((-(dc) / R_11))) * 0.9)) + ((vec3(0.12, 0.7, 0.2) * exp((-(dc) / (R_11 * 5.0)))) * 0.4)) * core_env) * vis_3) * k_8));
        }
    }
    vec3 _e203 = add_1;
    vec3 _e204 = ship_tint(_e203);
    return _e204;
}

uint cb_u(uint i_11) {
    uint _e2 = md_len();
    uint _e6 = md_at(min(i_11, (_e2 - 1u)));
    uint _e7 = md_len();
    return ((i_11 < _e7) ? _e6 : 0u);
}

float cb_w(uint i_12) {
    uint _e1 = cb_u(i_12);
    return uintBitsToFloat(_e1);
}

vec2 cb_w2_(uint i_13) {
    float _e1 = cb_w(i_13);
    float _e4 = cb_w((i_13 + 1u));
    return vec2(_e1, _e4);
}

vec3 cb_w3_(uint i_14) {
    float _e1 = cb_w(i_14);
    float _e4 = cb_w((i_14 + 1u));
    float _e7 = cb_w((i_14 + 2u));
    return vec3(_e1, _e4, _e7);
}

vec4 cb_w4_(uint i_15) {
    float _e1 = cb_w(i_15);
    float _e4 = cb_w((i_15 + 1u));
    float _e7 = cb_w((i_15 + 2u));
    float _e10 = cb_w((i_15 + 3u));
    return vec4(_e1, _e4, _e7, _e10);
}

uint cb_sp(int i_16) {
    return (CB_SPB + (uint(i_16) * CB_SPW));
}

vec4 cb_place(int i_17, float seed_17) {
    uint _e2 = cb_sp(i_17);
    vec4 _e3 = cb_w4_(_e2);
    return _e3;
}

vec4 cb_form(int i_18, float seed_18, vec4 p_20) {
    uint _e3 = cb_sp(i_18);
    vec4 _e6 = cb_w4_((_e3 + 4u));
    return _e6;
}

vec4 cb_break(int i_19, float seed_19, float ph) {
    uint _e3 = cb_sp(i_19);
    vec4 _e6 = cb_w4_((_e3 + 8u));
    return _e6;
}

float cb_hue_of(int i_20) {
    uint _e1 = cb_sp(i_20);
    float _e4 = cb_w((_e1 + 12u));
    return _e4;
}

vec3 cb_axis(vec4 f_9) {
    return vec3((sin(f_9.y) * cos(f_9.z)), cos(f_9.y), (sin(f_9.y) * sin(f_9.z)));
}

mat2x3 cb_frame(vec3 a_8, float rot) {
    vec3 u_20 = normalize(cross(a_8, vec3(0.0, 0.0, 1.0)));
    vec3 w_10 = cross(u_20, a_8);
    float c_30 = cos(rot);
    float s_15 = sin(rot);
    return mat2x3(((u_20 * c_30) + (w_10 * s_15)), ((-(u_20) * s_15) + (w_10 * c_30)));
}

vec2 cb_apex(int i_21, float seed_20) {
    uint _e2 = cb_sp(i_21);
    vec2 _e5 = cb_w2_((_e2 + 14u));
    return _e5;
}

float cb_ease(float x_8) {
    float y_1 = (1.0 - clamp(x_8, 0.0, 1.0));
    return (1.0 - ((y_1 * y_1) * y_1));
}

float cb_jolt(float s_3, float at, float k_9) {
    return ((s_3 > at) ? exp((-((s_3 - at)) * k_9)) : 0.0);
}

vec2 cb_grow(int i_22, float s_4, float ph_1) {
    float g = 0.0;
    if ((s_4 <= 0.0)) {
        return vec2(0.0);
    }
    if ((i_22 < CB_LEADS)) {
        if ((s_4 < 0.1)) {
            float _e15 = cb_ease((s_4 / 0.1));
            g = (0.06 * _e15);
        } else {
            if ((s_4 < 0.34)) {
                g = mix(0.06, 0.068, ((s_4 - 0.1) / 0.24));
            } else {
                if ((s_4 < 0.42)) {
                    float _e33 = cb_ease(((s_4 - 0.34) / 0.08));
                    g = mix(0.068, 0.1, _e33);
                } else {
                    if ((s_4 < 0.66)) {
                        g = mix(0.1, 0.108, ((s_4 - 0.42) / 0.24));
                    } else {
                        if ((s_4 < 0.74)) {
                            float _e52 = cb_ease(((s_4 - 0.66) / 0.08));
                            g = mix(0.108, 0.14, _e52);
                        } else {
                            if ((s_4 < CB_STRUGGLE)) {
                                g = (0.14 - (0.006 * smoothstep(0.74, CB_STRUGGLE, s_4)));
                            } else {
                                float x_13 = ((s_4 - CB_STRUGGLE) / CB_SURGE);
                                if ((x_13 < 1.0)) {
                                    g = mix(0.134, 1.03, (1.0 - pow((1.0 - x_13), 2.6)));
                                } else {
                                    float y_2 = clamp(((x_13 - 1.0) * 1.5), 0.0, 1.0);
                                    g = mix(1.03, 1.0, ((y_2 * y_2) * (3.0 - (2.0 * y_2))));
                                }
                            }
                        }
                    }
                }
            }
        }
        float strain = (smoothstep(0.75, CB_STRUGGLE, s_4) * float((s_4 < CB_STRUGGLE)));
        float _e108 = cb_jolt(s_4, 0.0, 9.0);
        float _e114 = cb_jolt(s_4, 0.34, 10.0);
        float _e120 = cb_jolt(s_4, 0.66, 10.0);
        float _e129 = cb_jolt(s_4, CB_STRUGGLE, 3.0);
        float sh_1 = ((((((0.25 * float((s_4 < CB_STRUGGLE))) + (1.6 * _e108)) + (1.2 * _e114)) + (1.3 * _e120)) + (1.4 * strain)) + (2.4 * _e129));
        float _e133 = g;
        return vec2(_e133, sh_1);
    }
    float d_21 = (1.3 + (2.2 * clamp((ph_1 / 260.0), 0.0, 1.0)));
    float x_14 = (s_4 / d_21);
    float _e145 = cb_ease((x_14 / 0.12));
    float _e152 = cb_ease(((x_14 - 0.18) / 0.3));
    float _e160 = cb_ease(((x_14 - 0.55) / 0.45));
    float g_4 = (((0.3 * _e145) + (0.4 * _e152)) + (0.3 * _e160));
    float _e166 = cb_jolt(s_4, 0.0, 8.0);
    float _e172 = cb_jolt(s_4, (0.18 * d_21), 9.0);
    float _e179 = cb_jolt(s_4, (0.55 * d_21), 9.0);
    float sh_2 = (((0.5 * _e166) + (0.3 * _e172)) + (0.2 * _e179));
    return vec2(g_4, (sh_2 * (0.5 + (ph_1 / 120.0))));
}

float cb_dig_t(float r_5) {
    return (22.1 + (r_5 / CB_DIG_V));
}

float cb_open(vec2 rel2_, float r_6, float time_4) {
    float _e5 = gnoise2_((rel2_ * 0.05));
    float n_5 = (_e5 - 0.5);
    float _e13 = cb_dig_t(((r_6 + 20.0) + (6.0 * n_5)));
    return smoothstep(0.0, 0.25, (time_4 - _e13));
}

float cb_crack_t(float r_7) {
    float shock = (22.2 + (r_7 / CB_SHOCK_V));
    float _e7 = cb_dig_t((r_7 + 20.0));
    return max(shock, (_e7 + 0.05));
}

vec2 cb_crack(int i_23, float seed_21) {
    vec2 _e7 = cb_w2_((1025u + (uint(i_23) * 2u)));
    return _e7;
}

vec4 cb_plane(Crystal c_12, int k_10) {
    if ((k_10 < 6)) {
        vec2 cs_1 = CB_DIRS_at(int(k_10));
        float tp_1 = ((c_12.R - c_12.Rt) / max((c_12.Hb + CB_SINK), 1.0));
        float sk_1 = (1.0 + (c_12.skew * (fract(((c_12.hue * 91.7) + (float(k_10) * 0.618))) - 0.5)));
        return vec4(cs_1.x, tp_1, cs_1.y, ((c_12.R - (tp_1 * CB_SINK)) * sk_1));
    }
    if ((k_10 < 12)) {
        vec2 cs_2 = CB_DIRS_at(int((k_10 - 6)));
        float m_7 = ((c_12.Rt - (dot(cs_2, c_12.apex) * c_12.Rt)) / max(c_12.tip, 0.5));
        return vec4(cs_2.x, m_7, cs_2.y, (c_12.Rt + (m_7 * c_12.Hb)));
    }
    if ((k_10 == 12)) {
        return vec4(0.0, -1.0, 0.0, 40.0);
    }
    return vec4(c_12.cut.y, 1.0, c_12.cut.z, ((c_12.cut.w > 0.5) ? c_12.cut.x : 10000000.0));
}

vec3 cb_hit(Crystal c_13, vec3 o_1, vec3 d_6) {
    float t0_ = -1000000000.0;
    float t1_ = 1000000000.0;
    int kin = 0;
    int k_11 = 0;
    bool local_60 = false;
    bool loop_init_7 = true;
    while(true) {
        if (!loop_init_7) {
            int _e39 = k_11;
            k_11 = (_e39 + 1);
        }
        loop_init_7 = false;
        int _e11 = k_11;
        if ((_e11 < 14)) {
        } else {
            break;
        }
        {
            int _e14 = k_11;
            vec4 _e15 = cb_plane(c_13, _e14);
            float dn = dot(_e15.xyz, d_6);
            float num = (_e15.w - dot(_e15.xyz, o_1));
            if ((abs(dn) < 1e-7)) {
                if ((num < 0.0)) {
                    return vec3(-1.0, -1.0, 0.0);
                }
                continue;
            }
            float t_6 = (num / dn);
            if ((dn < 0.0)) {
                float _e34 = t0_;
                if ((t_6 > _e34)) {
                    t0_ = t_6;
                    int _e36 = k_11;
                    kin = _e36;
                }
            } else {
                float _e37 = t1_;
                t1_ = min(_e37, t_6);
            }
        }
    }
    float _e42 = t0_;
    float _e43 = t1_;
    if (!((_e42 > _e43))) {
        float _e48 = t1_;
        local_60 = (_e48 < 0.0);
    } else {
        local_60 = true;
    }
    bool _e52 = local_60;
    if (_e52) {
        return vec3(-1.0, -1.0, 0.0);
    }
    float _e57 = t0_;
    float _e58 = t1_;
    int _e59 = kin;
    return vec3(_e57, _e58, float(_e59));
}

vec2 cb_exit(Crystal c_14, vec3 q_7, vec3 d_7) {
    float t1_1 = 1000000000.0;
    int kout = 0;
    int k_12 = 0;
    bool loop_init_8 = true;
    while(true) {
        if (!loop_init_8) {
            int _e26 = k_12;
            k_12 = (_e26 + 1);
        }
        loop_init_8 = false;
        int _e9 = k_12;
        if ((_e9 < 14)) {
        } else {
            break;
        }
        {
            int _e12 = k_12;
            vec4 _e13 = cb_plane(c_14, _e12);
            float dn_1 = dot(_e13.xyz, d_7);
            if ((dn_1 > 1e-7)) {
                float t_7 = ((_e13.w - dot(_e13.xyz, q_7)) / dn_1);
                float _e23 = t1_1;
                if ((t_7 < _e23)) {
                    t1_1 = t_7;
                    int _e25 = k_12;
                    kout = _e25;
                }
            }
        }
    }
    float _e29 = t1_1;
    int _e32 = kout;
    return vec2(max(_e29, 0.0), float(_e32));
}

Crystal cb_crystal(int i_24, float seed_22, float time_5, vec3 crel) {
    Crystal c_15 = Crystal(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, vec2(0.0), vec4(0.0), 0.0, 0.0, 0.0, 0.0);
    float lean = 0.0;
    vec4 _e5 = cb_place(i_24, seed_22);
    vec4 _e6 = cb_form(i_24, seed_22, _e5);
    vec2 _e10 = cb_grow(i_24, (time_5 - _e5.z), _e5.w);
    float fi_10 = float(i_24);
    c_15.s = (time_5 - _e5.z);
    c_15.g = _e10.x;
    vec3 sh_3 = ((vec3((sin(((time_5 * 41.0) + (fi_10 * 1.3))) + (0.5 * sin(((time_5 * 73.0) + fi_10)))), 0.0, (sin(((time_5 * 37.0) + (fi_10 * 2.1))) + (0.5 * sin(((time_5 * 67.0) + (fi_10 * 0.7)))))) * _e10.y) * 0.35);
    c_15.B = ((crel + vec3(_e5.x, 0.0, _e5.y)) + sh_3);
    lean = _e6.y;
    if ((i_24 < CB_LEADS)) {
        float _e66 = c_15.s;
        lean = ((_e6.y * (1.0 + (0.6 * (1.0 - smoothstep(CB_STRUGGLE, 1.7, _e66))))) + (0.003 * _e10.y));
    }
    float _e81 = lean;
    vec3 _e85 = cb_axis(vec4(_e6.x, _e81, _e6.z, _e6.w));
    c_15.a = _e85;
    vec3 _e87 = c_15.a;
    mat2x3 _e89 = cb_frame(_e87, _e6.w);
    c_15.e1_ = _e89[0];
    c_15.e2_ = _e89[1];
    float H_4 = (_e5.w * _e10.x);
    float w_11 = (0.38 + (0.62 * clamp((_e10.x * 1.15), 0.0, 1.0)));
    c_15.R = (_e6.x * w_11);
    float _e110 = c_15.R;
    c_15.Rt = (_e110 * 0.8);
    float _e115 = c_15.Rt;
    uint _e116 = cb_sp(i_24);
    float _e119 = cb_w((_e116 + 13u));
    c_15.tip = min((_e115 * (1.3 + (1.5 * _e119))), (H_4 + 20.0));
    c_15.skew = 0.35;
    float _e132 = c_15.tip;
    c_15.Hb = (H_4 - _e132);
    vec2 _e135 = cb_apex(i_24, seed_22);
    c_15.apex = _e135;
    c_15.cut = vec4(0.0);
    float _e140 = cb_hue_of(i_24);
    c_15.hue = _e140;
    Crystal _e141 = c_15;
    return _e141;
}

vec3 cb_to(Crystal c_16, vec3 x_9) {
    return vec3(dot(x_9, c_16.e1_), dot(x_9, c_16.a), dot(x_9, c_16.e2_));
}

vec3 cb_from(Crystal c_17, vec3 v_6) {
    return (((c_17.e1_ * v_6.x) + (c_17.a * v_6.y)) + (c_17.e2_ * v_6.z));
}
vec3 pal_cb_hue_at(int i) {
    switch (i) {
        case 0: return vec3(0.58, 0.32, 1.0);
        case 1: return vec3(0.92, 0.32, 0.92);
        case 2: return vec3(1.0, 0.5, 0.75);
        case 3: return vec3(0.8, 0.86, 1.0);
        case 4: return vec3(0.3, 0.8, 1.0);
        case 5: return vec3(0.32, 0.38, 1.0);
        default: return vec3(0);
    }
}

vec3 cb_hue(float x_10) {

    float h_7 = (fract(x_10) * 6.0);
    int i_45 = int(floor(h_7));
    float f_20 = smoothstep(0.0, 1.0, (h_7 - floor(h_7)));
    vec3 _e38 = pal_cb_hue_at(int(i_45));
    vec3 _e44 = pal_cb_hue_at(int(((i_45 + 1) % 6)));
    return mix(_e38, _e44, f_20);
}

vec3 cb_spectrum(float x_11) {
    float h_8 = clamp(x_11, 0.0, 1.0);
    return (clamp(vec3((1.5 - (abs((h_8 - 0.15)) * 4.5)), (1.5 - (abs((h_8 - 0.45)) * 4.5)), (1.5 - (abs((h_8 - 0.78)) * 4.5))), vec3(0.0), vec3(1.0)) + (vec3(0.5, 0.0, 0.5) * smoothstep(0.85, 1.0, h_8)));
}

vec3 cb_prism(float lat, vec3 own) {
    vec3 _e9 = cb_spectrum((0.5 + (0.5 * clamp(lat, -1.2, 1.2))));
    vec3 sp = (_e9 * vec3(1.0, 0.7, 1.0));
    return mix((own * 1.2), sp, smoothstep(0.1, 0.6, abs(lat)));
}

vec3 cb_env(vec3 v_7, vec3 sky_c, vec3 sun_2, float day_2, float dark, vec3 glow) {
    vec3 e = vec3(0.0);
    float up_3 = v_7.y;
    vec3 zen = (mix(vec3(0.01, 0.012, 0.03), (sky_c * 0.8), day_2) * (1.0 - (0.6 * dark)));
    vec3 hor = (mix(vec3(0.03, 0.035, 0.07), ((sky_c * 1.25) + vec3(0.15)), day_2) * (1.0 - (0.5 * dark)));
    e = mix(hor, zen, smoothstep(0.0, 0.6, up_3));
    vec3 ground_2 = (((vec3(0.05, 0.05, 0.045) * (0.2 + (0.8 * day_2))) * (1.0 - (0.5 * dark))) + (glow * 0.5));
    vec3 _e56 = e;
    e = mix(_e56, ground_2, smoothstep(0.02, -0.12, up_3));
    float sd = max(dot(v_7, sun_2), 0.0);
    vec3 _e64 = e;
    e = ((_e64 + ((vec3(6.0, 5.6, 5.0) * pow(sd, 900.0)) * day_2)) + (((vec3(0.6, 0.55, 0.5) * pow(sd, 18.0)) * day_2) * 0.4));
    vec3 _e85 = e;
    return _e85;
}

float cb_occ(float t_4, float scene_len_3, bool sky_3, bool cloud) {
    bool local_61 = false;
    if (!(sky_3)) {
        local_61 = (t_4 < scene_len_3);
    } else {
        local_61 = true;
    }
    bool _e12 = local_61;
    return (_e12 ? 1.0 : (cloud ? 0.5 : 0.0));
}

vec4 cb_shard(vec3 rd_7, vec3 C, float sz, float ln, vec3 ax_2, float ang_4, float tmax) {
    bool local_62 = false;
    bool local_63 = false;
    float t0_1 = -1000000000.0;
    float t1_2 = 1000000000.0;
    vec3 nin = vec3(0.0, 1.0, 0.0);
    int k_13 = 0;
    bool local_64 = false;
    bool local_65 = false;
    float tc_2 = dot(C, rd_7);
    float bound = (max(sz, ln) * 1.05);
    float dc2_ = (dot(C, C) - (tc_2 * tc_2));
    if (!((tc_2 < 0.0))) {
        local_62 = (dc2_ > (bound * bound));
    } else {
        local_62 = true;
    }
    bool _e22 = local_62;
    if (!(_e22)) {
        local_63 = ((tc_2 - bound) > tmax);
    } else {
        local_63 = true;
    }
    bool _e29 = local_63;
    if (_e29) {
        return vec4(-1.0);
    }
    vec3 _e34 = rot_axis(-(C), ax_2, -(ang_4));
    vec3 _e36 = rot_axis(rd_7, ax_2, -(ang_4));
    bool loop_init_9 = true;
    while(true) {
        if (!loop_init_9) {
            int _e93 = k_13;
            k_13 = (_e93 + 1);
        }
        loop_init_9 = false;
        int _e48 = k_13;
        if ((_e48 < 8)) {
        } else {
            break;
        }
        {
            int _e51 = k_13;
            int _e60 = k_13;
            int _e69 = k_13;
            vec3 n_6 = vec3(((((_e51 & 1) == 0) ? 1.0 : -1.0) / sz), ((((_e60 & 2) == 0) ? 1.0 : -1.0) / ln), ((((_e69 & 4) == 0) ? 1.0 : -1.0) / sz));
            float dn_2 = dot(n_6, _e36);
            float num_1 = (1.0 - dot(n_6, _e34));
            if ((abs(dn_2) < 1e-8)) {
                continue;
            }
            float t_8 = (num_1 / dn_2);
            if ((dn_2 < 0.0)) {
                float _e89 = t0_1;
                if ((t_8 > _e89)) {
                    t0_1 = t_8;
                    nin = n_6;
                }
            } else {
                float _e91 = t1_2;
                t1_2 = min(_e91, t_8);
            }
        }
    }
    float _e96 = t0_1;
    float _e97 = t1_2;
    if (!((_e96 > _e97))) {
        float _e102 = t0_1;
        local_64 = (_e102 < 0.0);
    } else {
        local_64 = true;
    }
    bool _e106 = local_64;
    if (!(_e106)) {
        float _e110 = t0_1;
        local_65 = (_e110 > tmax);
    } else {
        local_65 = true;
    }
    bool _e113 = local_65;
    if (_e113) {
        return vec4(-1.0);
    }
    float _e116 = t0_1;
    vec3 _e117 = nin;
    vec3 _e118 = rot_axis(_e117, ax_2, ang_4);
    return vec4(_e116, normalize(_e118));
}

vec3 cb_h3_(int f_10, uint k_14, float seed_23) {
    uvec3 _e6 = pcg3d(uvec3(uint(f_10), k_14, uint(seed_23)));
    return (vec3(_e6) * 2.3283064e-10);
}

int cb_nseg(float R_1, float span) {
    return min(max(int((span / (10.0 + (R_1 * 1.1)))), 2), 6);
}

float cb_cut_h(int i_25, int k_15, int nseg, float h0_, float span_1, float seed_24) {
    float tot = 0.0;
    float at_1 = 0.0;
    int j_1 = 0;
    bool loop_init_10 = true;
    while(true) {
        if (!loop_init_10) {
            int _e32 = j_1;
            j_1 = (_e32 + 1);
        }
        loop_init_10 = false;
        int _e12 = j_1;
        if ((_e12 < 6)) {
        } else {
            break;
        }
        {
            int _e15 = j_1;
            if ((_e15 >= nseg)) {
                break;
            }
            int _e19 = j_1;
            vec3 _e22 = cb_h3_(((i_25 * 16) + _e19), 501u, seed_24);
            float w_12 = (0.45 + _e22.x);
            int _e26 = j_1;
            if ((_e26 < k_15)) {
                float _e28 = at_1;
                at_1 = (_e28 + w_12);
            }
            float _e30 = tot;
            tot = (_e30 + w_12);
        }
    }
    float _e35 = at_1;
    float _e37 = tot;
    return (h0_ + ((span_1 * _e35) / _e37));
}

vec4 cb_cut_at(int i_26, int k_16, int nseg_1, float h_1, float span_2, float R_2, float seed_25) {
    vec3 _e11 = cb_h3_(((i_26 * 16) + k_16), 502u, seed_25);
    vec2 t_9 = ((_e11.xy - vec2(0.5)) * min(1.1, (((0.4 * span_2) / float(nseg_1)) / R_2)));
    return vec4(t_9.x, 1.0, t_9.y, h_1);
}

vec4 cb_cut_plane(int i_27, int k_17, int nseg_2, float h0_1, float span_3, float R_3, float seed_26) {
    float _e7 = cb_cut_h(i_27, k_17, nseg_2, h0_1, span_3, seed_26);
    vec4 _e8 = cb_cut_at(i_27, k_17, nseg_2, _e7, span_3, R_3, seed_26);
    return _e8;
}

float cb_bowl_dep(float r_8) {
    float u_21 = clamp((r_8 / CB_BOWL), 0.0, 1.0);
    return ((r_8 < CB_BOWL) ? (CB_BOWL_D * pow((1.0 - (u_21 * u_21)), 0.75)) : 0.0);
}

float cb_drop(int f_11) {
    uint i_46 = uint(f_11);
    uint _e2 = md_len();
    if ((i_46 >= _e2)) {
        return 0.0;
    }
    uint _e5 = md_at(i_46);
    float v_9 = uintBitsToFloat(_e5);
    return ((abs(v_9) <= 60.0) ? clamp(v_9, -60.0, 60.0) : 0.0);
}

CbChunk cb_chunk(int i_28, int k_18, int half_, float seed_27, vec3 F, vec3 a_9, vec3 e1_1, vec3 e2_1, float R_4, int nseg_3, float ylo, float yhi) {
    CbChunk o_2 = CbChunk(vec3(0.0), vec3(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), 0.0, 0.0, 0.0, 0.0, vec3(0.0), 0.0);
    bool local_66 = false;
    float ym = 0.0;
    vec2 cx = vec2(0.0);
    if ((R_4 > 11.0)) {
        local_66 = (k_18 < (nseg_3 - 1));
    } else {
        local_66 = false;
    }
    bool split = local_66;
    ym = ((ylo + yhi) * 0.5);
    if ((k_18 == (nseg_3 - 1))) {
        ym = (ylo + ((yhi - ylo) * 0.4));
    }
    o_2.sp = vec4(0.0, 0.0, 0.0, 10000000.0);
    o_2.wid = R_4;
    if (split) {
        vec3 _e47 = cb_h3_(((i_28 * 16) + k_18), 503u, seed_27);
        float ph_2 = (_e47.x * TAU);
        vec2 n_7 = vec2(cos(ph_2), sin(ph_2));
        float w_13 = (((_e47.y - 0.5) * R_4) * 0.5);
        o_2.sp = ((half_ == 1) ? vec4(-(n_7.x), 0.0, -(n_7.y), -(w_13)) : vec4(n_7.x, 0.0, n_7.y, w_13));
        cx = (n_7 * (w_13 + ((((half_ == 1) ? 1.0 : -1.0) * R_4) * 0.45)));
        o_2.wid = (R_4 * 0.6);
    }
    o_2.L = (yhi - ylo);
    o_2.A = a_9;
    float _e93 = cx.x;
    float _e96 = ym;
    float _e100 = cx.y;
    o_2.C0_ = (((F + (e1_1 * _e93)) + (a_9 * _e96)) + (e2_1 * _e100));
    int f_21 = (((i_28 * 16) + (k_18 * 2)) + half_);
    vec3 _e110 = cb_h3_(f_21, 504u, seed_27);
    vec3 _e112 = cb_h3_(f_21, 505u, seed_27);
    float _e115 = o_2.C0_.x;
    float _e120 = o_2.C0_.z;
    vec2 out_ = normalize(vec2((_e115 + 0.01), _e120));
    float az = ((_e110.y - 0.5) * 0.9);
    vec2 o2_ = vec2(((out_.x * cos(az)) - (out_.y * sin(az))), ((out_.x * sin(az)) + (out_.y * cos(az))));
    float vy = (6.0 + (17.0 * _e110.z));
    float _e149 = o_2.wid;
    float _e151 = o_2.L;
    float mass = (1.4 - (0.5 * clamp(((_e149 * _e151) / 600.0), 0.0, 1.0)));
    float _e162 = o_2.C0_.y;
    float y0_1 = max(_e162, 0.0);
    float tl0_ = ((vy + sqrt(((vy * vy) + (44.0 * y0_1)))) / CB_G);
    vec3 _e183 = o_2.C0_;
    float vh = min((((11.0 + (26.0 * _e110.x)) + (y0_1 * 0.08)) * mass), (max((225.0 - length(_e183.xz)), 10.0) / tl0_));
    vec3 _e193 = o_2.C0_;
    float r1_ = length((_e193.xz + ((o2_ * vh) * tl0_)));
    float _e202 = cb_bowl_dep(r1_);
    o_2.tl = ((vy + sqrt(((vy * vy) + (44.0 * (y0_1 + _e202))))) / CB_G);
    vec3 _e211 = o_2.C0_;
    float _e215 = o_2.tl;
    float rl = length((_e211.xz + ((o2_ * vh) * _e215)));
    float _e221 = o_2.tl;
    float _e223 = o_2.tl;
    float _e226 = cb_dig_t((rl + 20.0));
    float _e236 = o_2.tl;
    o_2.tp = max(((rl < 150.0) ? max(_e223, ((_e226 + 0.15) - CB_DET)) : _e221), (_e236 + 0.16));
    o_2.v = vec3((o2_.x * vh), vy, (o2_.y * vh));
    float _e247 = cb_drop(f_21);
    o_2.dy = _e247;
    float _e256 = o_2.L;
    float _e262 = o_2.wid;
    float rate = ((((0.8 + (2.6 * _e112.x)) * 14.0) / ((14.0 + (_e256 * 0.35)) + (_e262 * 0.25))) * ((_e112.y > 0.5) ? 1.0 : -1.0));
    o_2.spin = vec4(normalize(((_e112 - vec3(0.5)) + vec3(0.0, 0.01, 0.0))), rate);
    CbChunk _e285 = o_2;
    return _e285;
}

void cb_chunk_cuts(inout CbChunk o_3, int i_29, int k_19, int nseg_4, float ylo_1, float yhi_1, float span_4, float R_5, vec4 brk, float seed_28) {
    bool local_67 = false;
    if ((k_19 == 0)) {
        local_67 = (brk.x > 0.5);
    } else {
        local_67 = false;
    }
    bool _e18 = local_67;
    if (_e18) {
        o_3.lo = vec4(-(brk.z), -1.0, -(brk.w), -(brk.x));
    } else {
        vec4 _e29 = cb_cut_at(i_29, k_19, nseg_4, ylo_1, span_4, R_5, seed_28);
        o_3.lo = -(_e29);
    }
    vec4 _e34 = cb_cut_at(i_29, (k_19 + 1), nseg_4, yhi_1, span_4, R_5, seed_28);
    o_3.hi = ((k_19 == (nseg_4 - 1)) ? vec4(0.0, 1.0, 0.0, 10000000.0) : _e34);
    return;
}

vec4 cb_chunk_at(CbChunk o_4, float dt) {
    vec3 P = vec3(0.0);
    float tf_1 = min(dt, o_4.tl);
    P = ((o_4.C0_ + (o_4.v * tf_1)) - vec3(0.0, (((11.0 * tf_1) * tf_1) - ((o_4.dy * tf_1) / o_4.tl)), 0.0));
    if ((dt > o_4.tl)) {
        vec3 vl = normalize((o_4.v + vec3(0.0, ((o_4.dy / o_4.tl) - (CB_G * o_4.tl)), 0.0)));
        vec3 _e43 = rot_axis(o_4.A, o_4.spin.xyz, (o_4.spin.w * o_4.tl));
        float ay = _e43.y;
        float hv_2 = (0.25 * ((o_4.L * abs(ay)) + ((2.0 * o_4.wid) * sqrt(max((1.0 - (ay * ay)), 0.0)))));
        float wd = min((CB_WEDGE + ((CB_WEDGE_K * (o_4.L + o_4.wid)) * (o_4.L + o_4.wid))), ((CB_WEDGE_MAX * hv_2) / max(abs(vl.y), 0.3)));
        float u_22 = (1.0 - clamp(((dt - o_4.tl) / CB_IMPACT), 0.0, 1.0));
        vec3 _e87 = P;
        P = (_e87 + ((vl * wd) * (1.0 - ((u_22 * u_22) * u_22))));
    }
    vec3 _e95 = P;
    return vec4(_e95, (o_4.spin.w * tf_1));
}

float cb_chunk_scale(CbChunk o_5, float dt_1) {
    float u_23 = clamp((dt_1 / o_5.tl), 0.0, 1.0);
    return (1.0 - (((0.5 * u_23) * u_23) * (3.0 - (2.0 * u_23))));
}

vec4 cb_piece_at(uint pb, vec4 vt, float dt_2) {
    vec3 P_1 = vec3(0.0);
    float tl_1 = vt.w;
    vec3 v_10 = vt.xyz;
    uint _e7 = cb_u((pb + 3u));
    float _e9 = cb_drop(int(_e7));
    float _e12 = cb_w((pb + 11u));
    float tf_2 = min(dt_2, tl_1);
    vec3 _e14 = cb_w3_(pb);
    P_1 = ((_e14 + (v_10 * tf_2)) - vec3(0.0, (((11.0 * tf_2) * tf_2) - ((_e9 * tf_2) / tl_1)), 0.0));
    if ((dt_2 > tl_1)) {
        vec3 vl_1 = normalize((v_10 + vec3(0.0, ((_e9 / tl_1) - (CB_G * tl_1)), 0.0)));
        float _e40 = cb_w((pb + 29u));
        float _e44 = cb_w((pb + 28u));
        float wd_1 = min(_e40, ((CB_WEDGE_MAX * _e44) / max(abs(vl_1.y), 0.3)));
        float u_24 = (1.0 - clamp(((dt_2 - tl_1) / CB_IMPACT), 0.0, 1.0));
        vec3 _e58 = P_1;
        P_1 = (_e58 + ((vl_1 * wd_1) * (1.0 - ((u_24 * u_24) * u_24))));
    }
    vec3 _e66 = P_1;
    return vec4(_e66, (_e12 * tf_2));
}

float cb_piece_scale(float tl, float dt_3) {
    float u_25 = clamp((dt_3 / tl), 0.0, 1.0);
    return (1.0 - (((0.5 * u_25) * u_25) * (3.0 - (2.0 * u_25))));
}

vec4 cb_piece_plane(uint sb, uint pb_1, int k_20) {
    vec4 _e9 = cb_w4_(((sb + 40u) + (uint(k_20) * 4u)));
    vec4 _e18 = cb_w4_(((pb_1 + 12u) + (uint((k_20 - 13)) * 4u)));
    return ((k_20 >= 13) ? _e18 : _e9);
}

vec3 cb_hit_t(uint sb_1, vec3 o_6, vec3 d_8, uint pb_2) {
    float t0_2 = -1000000000.0;
    float t1_3 = 1000000000.0;
    int kin_1 = 0;
    int k_21 = 0;
    bool local_68 = false;
    bool loop_init_11 = true;
    while(true) {
        if (!loop_init_11) {
            int _e60 = k_21;
            k_21 = (_e60 + 1);
        }
        loop_init_11 = false;
        int _e12 = k_21;
        if ((_e12 < 16)) {
        } else {
            break;
        }
        {
            int _e17 = k_21;
            vec4 _e22 = cb_w4_(((sb_1 + 40u) + (uint(_e17) * 4u)));
            int _e25 = k_21;
            vec4 _e32 = cb_w4_(((pb_2 + 12u) + (uint((_e25 - 13)) * 4u)));
            int _e33 = k_21;
            vec4 pl_1 = ((_e33 >= 13) ? _e32 : _e22);
            float dn_3 = dot(pl_1.xyz, d_8);
            float num_2 = (pl_1.w - dot(pl_1.xyz, o_6));
            if ((abs(dn_3) < 1e-7)) {
                if ((num_2 < 0.0)) {
                    return vec3(-1.0, -1.0, 0.0);
                }
                continue;
            }
            float t_10 = (num_2 / dn_3);
            if ((dn_3 < 0.0)) {
                float _e55 = t0_2;
                if ((t_10 > _e55)) {
                    t0_2 = t_10;
                    int _e57 = k_21;
                    kin_1 = _e57;
                }
            } else {
                float _e58 = t1_3;
                t1_3 = min(_e58, t_10);
            }
        }
    }
    float _e63 = t0_2;
    float _e64 = t1_3;
    if (!((_e63 > _e64))) {
        float _e69 = t1_3;
        local_68 = (_e69 < 0.0);
    } else {
        local_68 = true;
    }
    bool _e73 = local_68;
    if (_e73) {
        return vec3(-1.0, -1.0, 0.0);
    }
    float _e78 = t0_2;
    float _e79 = t1_3;
    int _e80 = kin_1;
    return vec3(_e78, _e79, float(_e80));
}

vec3 cb_hit3_(Crystal c_18, vec3 o_7, vec3 d_9, vec4 x0_, vec4 x1_, vec4 x2_) {
    float t0_3 = -1000000000.0;
    float t1_4 = 1000000000.0;
    int kin_2 = 0;
    int k_22 = 0;
    vec4 pl = vec4(0.0);
    bool local_69 = false;
    bool loop_init_12 = true;
    while(true) {
        if (!loop_init_12) {
            int _e56 = k_22;
            k_22 = (_e56 + 1);
        }
        loop_init_12 = false;
        int _e14 = k_22;
        if ((_e14 < 16)) {
        } else {
            break;
        }
        {
            pl = vec4(0.0);
            int _e19 = k_22;
            if ((_e19 < 13)) {
                int _e22 = k_22;
                vec4 _e23 = cb_plane(c_18, _e22);
                pl = _e23;
            } else {
                int _e24 = k_22;
                if ((_e24 == 13)) {
                    pl = x0_;
                } else {
                    int _e27 = k_22;
                    if ((_e27 == 14)) {
                        pl = x1_;
                    } else {
                        pl = x2_;
                    }
                }
            }
            vec4 _e30 = pl;
            float dn_4 = dot(_e30.xyz, d_9);
            float _e34 = pl.w;
            vec4 _e35 = pl;
            float num_3 = (_e34 - dot(_e35.xyz, o_7));
            if ((abs(dn_4) < 1e-7)) {
                if ((num_3 < 0.0)) {
                    return vec3(-1.0, -1.0, 0.0);
                }
                continue;
            }
            float t_11 = (num_3 / dn_4);
            if ((dn_4 < 0.0)) {
                float _e51 = t0_3;
                if ((t_11 > _e51)) {
                    t0_3 = t_11;
                    int _e53 = k_22;
                    kin_2 = _e53;
                }
            } else {
                float _e54 = t1_4;
                t1_4 = min(_e54, t_11);
            }
        }
    }
    float _e59 = t0_3;
    float _e60 = t1_4;
    if (!((_e59 > _e60))) {
        float _e65 = t1_4;
        local_69 = (_e65 < 0.0);
    } else {
        local_69 = true;
    }
    bool _e69 = local_69;
    if (_e69) {
        return vec3(-1.0, -1.0, 0.0);
    }
    float _e74 = t0_3;
    float _e75 = t1_4;
    int _e76 = kin_2;
    return vec3(_e74, _e75, float(_e76));
}

vec4 cb_heave(vec2 q_8, float R_6, float H_3, float g_1, int id) {
    float d1_ = 1000000000.0;
    float d2_ = 1000000000.0;
    vec2 c1_ = vec2(0.0);
    vec3 hz = vec3(0.0);
    int j_2 = 0;
    float h_2 = 0.0;
    float cell_1 = (R_6 * 0.3);
    vec2 u_26 = (q_8 / vec2(cell_1));
    vec2 iu = floor(u_26);
    bool loop_init_13 = true;
    while(true) {
        if (!loop_init_13) {
            int _e69 = j_2;
            j_2 = (_e69 + 1);
        }
        loop_init_13 = false;
        int _e22 = j_2;
        if ((_e22 < 9)) {
        } else {
            break;
        }
        {
            int _e25 = j_2;
            int _e31 = j_2;
            vec2 o_9 = (iu + vec2(float(((_e25 % 3) - 1)), float(((_e31 / 3) - 1))));
            uvec3 _e51 = pcg3d(uvec3(ivec3((int(o_9.x) + 4096), (int(o_9.y) + 4096), (id + 77))));
            vec3 hh = (vec3(_e51) * 2.3283064e-10);
            vec2 c_31 = ((o_9 + vec2(0.15)) + (0.7 * hh.xy));
            float dd_1 = length((u_26 - c_31));
            float _e64 = d1_;
            if ((dd_1 < _e64)) {
                float _e66 = d1_;
                d2_ = _e66;
                d1_ = dd_1;
                c1_ = c_31;
                hz = hh;
            } else {
                float _e67 = d2_;
                d2_ = min(_e67, dd_1);
            }
        }
    }
    float _e72 = d2_;
    float _e73 = d1_;
    float edge_3 = (((_e72 - _e73) * 0.5) * cell_1);
    vec2 _e78 = c1_;
    vec2 cw = (_e78 * cell_1);
    float rc_1 = (length(cw) / R_6);
    float dome = clamp((1.0 - (rc_1 * rc_1)), 0.0, 1.0);
    float swell = (dome * dome);
    vec2 outd = (cw / vec2(max(length(cw), 0.5)));
    float slope = (((H_3 / R_6) * ((1.6 * sqrt(dome)) + 0.3)) * g_1);
    vec3 _e102 = hz;
    vec2 tilt = ((-(outd) * slope) + (((((_e102.xz - vec2(0.5)) * 0.35) * H_3) / vec2(R_6)) * g_1));
    float _e116 = hz.z;
    h_2 = ((((H_3 * swell) * (0.8 + (0.4 * _e116))) * g_1) + dot((q_8 - cw), tilt));
    float rq = (length(q_8) / R_6);
    float outer = clamp((1.0 - (rq * rq)), 0.0, 1.0);
    float _e138 = h_2;
    h_2 = ((rc_1 < 0.92) ? max(_e138, 0.0) : ((((H_3 * 0.12) * outer) * outer) * g_1));
    float w_14 = ((0.12 + (((cell_1 * 0.09) * g_1) * dome)) * float((rc_1 < 0.92)));
    float _e154 = h_2;
    float _e162 = hz.y;
    h_2 = (_e154 * smoothstep((w_14 * 0.5), (((w_14 * 0.5) + 0.5) + (0.25 * _e162)), edge_3));
    float _e168 = h_2;
    float _e170 = hz.z;
    return vec4(_e168, edge_3, _e170, w_14);
}

float cb_burst(float r_9, float y, float a_10, float S) {
    bool local_70 = false;
    if (!((a_10 <= 0.0))) {
        local_70 = (a_10 > 4.5);
    } else {
        local_70 = true;
    }
    bool _e12 = local_70;
    if (_e12) {
        return 0.0;
    }
    float _e16 = cb_ease((a_10 / 1.2));
    float rb = (S * (0.45 + (1.5 * _e16)));
    float _e24 = cb_ease((a_10 / 0.8));
    float hb = ((S * (0.3 + (1.9 * _e24))) * (1.0 - (0.45 * smoothstep(0.7, 3.5, a_10))));
    float rf = (rb * (0.5 + (0.5 * clamp((y / max(hb, 1.0)), 0.0, 1.0))));
    float f_22 = clamp((1.0 - length(vec2((r_9 / rf), ((y - clamp(y, 0.0, hb)) / (rb * 0.7))))), 0.0, 1.0);
    return (((((f_22 * f_22) * (3.0 - (2.0 * f_22))) * smoothstep(0.0, 0.06, a_10)) * exp((-(a_10) / 1.2))) * 2.2);
}

vec2 cb_rise(vec3 p_21, float s_5, float S_1, float R_7, float Hc, float dp) {
    float dirt = 0.0;
    float d_10 = 0.0;
    bool local_71 = false;
    bool lead_1 = (dp == 0.0);
    float r_16 = length(p_21.xz);
    float y_3 = max(p_21.y, 0.0);
    float _e13 = cb_burst(r_16, y_3, s_5, S_1);
    dirt = _e13;
    if (lead_1) {
        float _e15 = dirt;
        float _e20 = cb_burst(r_16, y_3, (s_5 - CB_STRUGGLE), (S_1 * 1.2));
        dirt = (_e15 + (1.3 * _e20));
    } else {
        float _e24 = dirt;
        float _e30 = cb_burst(r_16, y_3, (s_5 - (0.18 * dp)), (S_1 * 0.8));
        float _e39 = cb_burst(r_16, y_3, (s_5 - (0.55 * dp)), (S_1 * 0.7));
        dirt = ((_e24 + (0.6 * _e30)) + (0.45 * _e39));
    }
    if (lead_1) {
        local_71 = (s_5 < 0.3);
    } else {
        local_71 = false;
    }
    bool _e50 = local_71;
    if (_e50) {
        float sb_2 = smoothstep(-0.7, 0.05, s_5);
        d_10 = ((((sb_2 * sb_2) * smoothstep((R_7 + (S_1 * 0.9)), (R_7 * 0.5), r_16)) * smoothstep((S_1 * 0.6), 0.0, y_3)) * 0.9);
    }
    float sc_3 = (lead_1 ? (s_5 - CB_STRUGGLE) : s_5);
    if ((sc_3 > -0.2)) {
        float up_4 = ((smoothstep(-0.2, 0.5, sc_3) * exp((-(max((sc_3 - 1.0), 0.0)) / 4.5))) * (1.0 - smoothstep(4.0, CB_RISE_END, sc_3)));
        float _e96 = cb_ease((sc_3 / 4.0));
        float rc_2 = (((R_7 * 1.02) + (S_1 * (0.3 + (0.55 * _e96)))) + (y_3 * 0.16));
        float body = (smoothstep(rc_2, (R_7 * 0.85), r_16) * smoothstep(Hc, (Hc * 0.3), y_3));
        float hh_1 = (Hc * 0.82);
        float fh = clamp((1.0 - length(vec2((r_16 / (rc_2 * 1.35)), ((y_3 - hh_1) / (rc_2 * 0.9))))), 0.0, 1.0);
        float _e127 = d_10;
        d_10 = (_e127 + ((max(body, ((fh * fh) * (3.0 - (2.0 * fh)))) * up_4) * 1.4));
    }
    float _e139 = d_10;
    float _e140 = dirt;
    float _e142 = dirt;
    return vec2((_e139 + _e140), _e142);
}

vec3 cb_surge_at(float sc, float S_2, float R_8) {
    float _e5 = cb_ease((sc / 3.6));
    float _e19 = cb_ease((sc / 3.0));
    return vec3((R_8 + (S_2 * (0.3 + (3.4 * _e5)))), (S_2 * (0.4 + (0.7 * _e5))), (S_2 * (0.45 + (0.6 * _e19))));
}

float cb_surge(vec3 p_22, float sc_1, float S_3, float R_9, float end) {
    vec3 _e5 = cb_surge_at(sc_1, S_3, R_9);
    float r_17 = length(p_22.xz);
    float ring_1 = (exp(-(pow(((r_17 - _e5.x) / _e5.y), 2.0))) + (0.2 * smoothstep(_e5.x, R_9, r_17)));
    return (((((ring_1 * smoothstep(_e5.z, (_e5.z * 0.05), max(p_22.y, 0.0))) * smoothstep(-0.2, 0.3, sc_1)) * exp((-(max(sc_1, 0.0)) / 3.4))) * (1.0 - smoothstep((end * 0.6), end, sc_1))) * 1.6);
}

float cb_wn3_(vec3 p_23) {
    float a_18 = ((sin((p_23.x + (1.1 * sin(((p_23.z * 0.73) + 1.3))))) * sin(((p_23.y * 1.13) + (1.2 * sin((p_23.x * 0.81)))))) * sin(((p_23.z * 0.91) + sin(((p_23.y * 0.62) + 2.0)))));
    vec3 q_17 = (((mat3x3(vec3(0.0, 0.8, 0.6), vec3(-0.8, 0.36, -0.48), vec3(-0.6, -0.48, 0.64)) * p_23) * 2.1) + vec3(1.7, 9.2, 5.3));
    float b_11 = ((sin((q_17.x + (1.1 * sin(((q_17.z * 0.77) + 0.4))))) * sin(((q_17.y * 1.07) + (1.1 * sin(((q_17.x * 0.69) + 2.2)))))) * sin(((q_17.z * 0.95) + sin(((q_17.y * 0.58) + 0.7)))));
    return clamp(((0.5 + (0.62 * a_18)) + (0.3 * b_11)), 0.0, 1.0);
}

vec4 cb_dshade(float env, float dirt_1, vec3 glw, vec3 qt, CbDL L_1) {
    if ((env < 0.12)) {
        return vec4(0.0);
    }
    vec3 np = ((qt * 0.07692308) + vec3(((L_1.seed * 0.37) - (L_1.time * 0.12)), (-(L_1.time) * 0.32), (L_1.time * 0.06)));
    float _e27 = cb_wn3_(np);
    float _e37 = cb_wn3_(((np * 2.3) + vec3(11.0, 3.0, 7.0)));
    float n_8 = ((_e27 * 0.68) + (_e37 * 0.32));
    float er = clamp(((env - ((1.0 - n_8) * 1.5)) * 2.4), 0.0, 1.0);
    float dens_1 = (((er * er) * (3.0 - (2.0 * er))) * (0.55 + (0.45 * min(env, 2.0))));
    if ((dens_1 < 0.003)) {
        return vec4(0.0);
    }
    float _e70 = cb_wn3_((np + (L_1.Ld * 0.35)));
    float lit_1 = clamp((0.5 + ((_e27 - _e70) * 3.5)), 0.0, 1.0);
    float occ = (0.5 + (0.5 * exp((-(env) * 0.45))));
    float tops = (0.7 + (0.3 * clamp((qt.y / 60.0), 0.0, 1.0)));
    vec3 alb = mix(vec3(0.62, 0.55, 0.47), vec3(0.36, 0.29, 0.22), clamp((dirt_1 / env), 0.0, 1.0));
    vec3 li_1 = ((alb * ((((L_1.sky_l * (0.3 + (0.7 * lit_1))) * occ) * tops) + (((L_1.sun_l * lit_1) * lit_1) * occ))) + (((glw / vec3(env)) * (0.55 + (0.45 * (1.0 - lit_1)))) * L_1.glow_k));
    return vec4(li_1, dens_1);
}

vec2 cb_cyl(vec3 rd_8, vec3 C_1, float R_10, float y0_, float y1_) {
    float t0_4 = 0.0;
    float t1_5 = 0.0;
    bool local_72 = false;
    float a_19 = max(dot(rd_8.xz, rd_8.xz), 1e-8);
    float b_12 = -(dot(rd_8.xz, C_1.xz));
    float c_32 = (dot(C_1.xz, C_1.xz) - (R_10 * R_10));
    float disc = ((b_12 * b_12) - (a_19 * c_32));
    if ((disc <= 0.0)) {
        return vec2(1.0, 0.0);
    }
    t0_4 = ((-(b_12) - sqrt(disc)) / a_19);
    t1_5 = ((-(b_12) + sqrt(disc)) / a_19);
    if ((abs(rd_8.y) > 1e-5)) {
        float ya_1 = ((C_1.y + y0_) / rd_8.y);
        float yb = ((C_1.y + y1_) / rd_8.y);
        float _e49 = t0_4;
        t0_4 = max(_e49, min(ya_1, yb));
        float _e52 = t1_5;
        t1_5 = min(_e52, max(ya_1, yb));
    } else {
        if (!(((C_1.y + y0_) > 0.0))) {
            local_72 = ((C_1.y + y1_) < 0.0);
        } else {
            local_72 = true;
        }
        bool _e67 = local_72;
        if (_e67) {
            return vec2(1.0, 0.0);
        }
    }
    float _e71 = t0_4;
    float _e74 = t1_5;
    return vec2(max(_e71, 0.0), _e74);
}

vec4 cb_dseg(vec3 rd_9, float t0_5, float t1_6, int kind_1, int N, vec3 F_1, vec4 v_8, float dp_1, vec3 gc, CbDL L_2, float jit) {
    float T = 1.0;
    vec3 acc_1 = vec3(0.0);
    int k_23 = 0;
    float env_1 = 0.0;
    float dirt_2 = 0.0;
    vec3 glw_1 = vec3(0.0);
    float stp = ((t1_6 - t0_5) / float(N));
    bool loop_init_14 = true;
    while(true) {
        if (!loop_init_14) {
            int _e189 = k_23;
            k_23 = (_e189 + 1);
        }
        loop_init_14 = false;
        int _e21 = k_23;
        if ((_e21 < N)) {
        } else {
            break;
        }
        {
            int _e23 = k_23;
            vec3 x_15 = (rd_9 * (t0_5 + ((float(_e23) + jit) * stp)));
            vec3 p_25 = (x_15 - F_1);
            vec3 qt_1 = (x_15 - L_2.crel);
            env_1 = 0.0;
            dirt_2 = 0.0;
            glw_1 = vec3(0.0);
            if ((kind_1 == 2)) {
                float rr_1 = length(qt_1.xz);
                float ang_6 = atan(qt_1.z, qt_1.x);
                float hw_1 = (v_8.z * (0.7 + ((0.3 * sin(((ang_6 * 5.0) + L_2.seed))) * sin((((ang_6 * 3.0) - 1.3) + (L_2.seed * 0.7))))));
                env_1 = ((exp(-(pow(((rr_1 - v_8.x) / v_8.y), 2.0))) * smoothstep(hw_1, (hw_1 * 0.1), qt_1.y)) * v_8.w);
                vec3 _e91 = cb_hue((((ang_6 / TAU) + (rr_1 * 0.002)) + (L_2.time * 0.02)));
                float _e92 = env_1;
                glw_1 = (((_e91 * _e92) * 0.25) * exp((-(max(qt_1.y, 0.0)) / 15.0)));
            } else {
                if ((kind_1 == 0)) {
                    vec2 _e110 = cb_rise(p_25, v_8.x, v_8.y, v_8.z, v_8.w, dp_1);
                    env_1 = _e110.x;
                    dirt_2 = _e110.y;
                } else {
                    float _e127 = cb_surge(p_25, ((dp_1 == 0.0) ? (v_8.x - CB_STRUGGLE) : v_8.x), v_8.y, v_8.z, ((dp_1 > 0.0) ? CB_SURGE_BLOOM : CB_SURGE_END));
                    env_1 = _e127;
                }
                float rr_2 = length(p_25.xz);
                float _e130 = env_1;
                float _e131 = dirt_2;
                glw_1 = (((gc * (_e130 - (0.7 * _e131))) * exp((-(max((rr_2 - v_8.z), 0.0)) / (v_8.y * 1.1)))) * (0.35 + (0.65 * exp((-(max(p_25.y, 0.0)) / (v_8.y * 2.0))))));
            }
            float _e161 = env_1;
            float _e162 = dirt_2;
            vec3 _e163 = glw_1;
            vec4 _e164 = cb_dshade(_e161, _e162, _e163, qt_1, L_2);
            if ((_e164.w > 0.0)) {
                float al_1 = (1.0 - exp(((-(_e164.w) * 0.11) * stp)));
                vec3 _e176 = acc_1;
                float _e177 = T;
                acc_1 = (_e176 + ((_e177 * al_1) * _e164.xyz));
                float _e182 = T;
                T = (_e182 * (1.0 - al_1));
                float _e186 = T;
                if ((_e186 < 0.02)) {
                    break;
                }
            }
        }
    }
    vec3 _e192 = acc_1;
    float _e193 = T;
    return vec4(_e192, _e193);
}

vec4 half_px_picture(ivec2 q_9) {
    vec4 _e13 = texelFetch(_group_0_binding_6_fs, ivec2(q_9.x, ((int(uvec2(textureSize(_group_0_binding_6_fs, 0).xy).y) - 1) - q_9.y)), 0);
    return _e13;
}

vec4 half_px_extra(ivec2 q_10) {
    vec4 _e13 = texelFetch(_group_0_binding_7_fs, ivec2(q_10.x, ((int(uvec2(textureSize(_group_0_binding_7_fs, 0).xy).y) - 1) - q_10.y)), 0);
    return _e13;
}

CbUp cb_up(vec2 pos, float len_1) {
    vec4 acc_2 = vec4(0.0);
    vec3 acce = vec3(0.0);
    float sw = 0.0;
    float near_dz = 1000000000.0;
    vec4 near_c = vec4(0.0, 0.0, 0.0, 1.0);
    vec3 near_e = vec3(0.0);
    int k_24 = 0;
    int k_25 = 0;
    ivec2 hs_1 = ivec2(uvec2(textureSize(_group_0_binding_6_fs, 0).xy));
    vec2 h_9 = ((floor(pos) * 0.5) - vec2(0.25));
    ivec2 i0_ = ivec2(floor(h_9));
    vec2 f_23 = (h_9 - floor(h_9));
    float lp_2 = min(len_1, 60000.0);
    bool loop_init_15 = true;
    while(true) {
        if (!loop_init_15) {
            int _e97 = k_24;
            k_24 = (_e97 + 1);
        }
        loop_init_15 = false;
        int _e38 = k_24;
        if ((_e38 < 4)) {
        } else {
            break;
        }
        {
            int _e41 = k_24;
            int _e44 = k_24;
            ivec2 o_10 = ivec2((_e41 & 1), (_e44 >> 1u));
            ivec2 q_18 = min(max((i0_ + o_10), ivec2(0)), (hs_1 - ivec2(1)));
            vec4 _e55 = half_px_picture(q_18);
            vec4 _e56 = half_px_extra(q_18);
            float bw = (((o_10.x == 1) ? f_23.x : (1.0 - f_23.x)) * ((o_10.y == 1) ? f_23.y : (1.0 - f_23.y)));
            float dz = (abs((_e56.x - lp_2)) / max(lp_2, 1.0));
            float w_15 = (bw * exp((-(dz) * 24.0)));
            vec4 _e85 = acc_2;
            acc_2 = (_e85 + (_e55 * w_15));
            vec3 _e88 = acce;
            acce = (_e88 + (_e56.yzw * w_15));
            float _e92 = sw;
            sw = (_e92 + w_15);
            float _e94 = near_dz;
            if ((dz < _e94)) {
                near_dz = dz;
                near_c = _e55;
                near_e = _e56.yzw;
            }
        }
    }
    float _e100 = sw;
    if ((_e100 < 0.001)) {
        bool loop_init_16 = true;
        while(true) {
            if (!loop_init_16) {
                int _e137 = k_25;
                k_25 = (_e137 + 1);
            }
            loop_init_16 = false;
            int _e105 = k_25;
            if ((_e105 < 16)) {
            } else {
                break;
            }
            {
                int _e108 = k_25;
                int _e113 = k_25;
                ivec2 q_19 = min(max((i0_ + ivec2(((_e108 & 3) - 1), ((_e113 >> 2u) - 1))), ivec2(0)), (hs_1 - ivec2(1)));
                vec4 _e126 = half_px_extra(q_19);
                float dz_1 = (abs((_e126.x - lp_2)) / max(lp_2, 1.0));
                float _e133 = near_dz;
                if ((dz_1 < _e133)) {
                    near_dz = dz_1;
                    vec4 _e135 = half_px_picture(q_19);
                    near_c = _e135;
                    near_e = _e126.yzw;
                }
            }
        }
        vec4 _e140 = near_c;
        vec3 _e141 = near_e;
        return CbUp(_e140, vec4(lp_2, _e141));
    }
    vec4 _e144 = acc_2;
    float _e145 = sw;
    vec3 _e148 = acce;
    float _e149 = sw;
    return CbUp((_e144 / vec4(_e145)), vec4(lp_2, (_e148 / vec3(_e149))));
}

vec4 crystal_bloom(StageIn in_1) {
    vec2 off_1 = vec2(0.0);
    float sh = 0.0;
    int i_30 = 0;
    bool local_73 = false;
    bool local_74 = false;
    bool local_75 = false;
    bool sky_4 = false;
    bool solid = false;
    float scene_len_4 = 0.0;
    bool local_76 = false;
    bool cloud_1 = false;
    vec3 col = vec3(0.0);
    vec3 add_2 = vec3(0.0);
    bool heaved = false;
    int i_31 = 0;
    bool local_77 = false;
    bool local_78 = false;
    float tprev = 0.0;
    float thit = 0.0;
    int m_1 = 0;
    float a0_ = 0.0;
    float a1_ = 0.0;
    int b_6 = 0;
    bool local_79 = false;
    bool local_80 = false;
    vec3 gc_1 = vec3(0.0);
    bool local_81 = false;
    bool local_82 = false;
    vec3 lc = vec3(0.0);
    int best = -1;
    float best_t = 0.0;
    float best_k = 0.0;
    float best_out = 0.0;
    vec4 lp_1[16] = vec4[16](vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0), vec4(0.0));
    vec3 lc_1[16] = vec3[16](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    int li[16] = int[16](0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    vec3 ltip[16] = vec3[16](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    vec3 lax[16] = vec3[16](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    vec3 le1_[16] = vec3[16](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    int nl_2 = 0;
    float near_glint = 0.0;
    vec3 near_col = vec3(0.0);
    int i_32 = 0;
    vec4 brk_1 = vec4(0.0);
    bool local_83 = false;
    Crystal c_19 = Crystal(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, vec2(0.0), vec4(0.0), 0.0, 0.0, 0.0, 0.0);
    bool local_84 = false;
    bool local_85 = false;
    bool local_86 = false;
    bool local_87 = false;
    bool local_88 = false;
    Crystal c_20 = Crystal(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, vec2(0.0), vec4(0.0), 0.0, 0.0, 0.0, 0.0);
    vec3 inner = vec3(0.0);
    float path = 0.0;
    float core_1 = 0.0;
    float kout_1 = 0.0;
    int ch = 0;
    vec3 dr = vec3(0.0);
    vec3 vo = vec3(0.0);
    int fk = 0;
    vec3 cc = vec3(0.0);
    float edge = 1000000000.0;
    int kk = 0;
    bool local_89 = false;
    bool local_90 = false;
    bool local_91 = false;
    float crk = 0.0;
    int kk_1 = 1;
    bool local_92 = false;
    float da = 0.0;
    bool local_93 = false;
    vec3 lt = vec3(0.0);
    int j_3 = 0;
    bool local_94 = false;
    bool local_95 = false;
    bool local_96 = false;
    vec3 cs = vec3(0.0);
    int ch_1 = 0;
    bool local_97 = false;
    bool local_98 = false;
    bool local_99 = false;
    bool local_100 = false;
    bool local_101 = false;
    float crack = 0.0;
    int i_33 = 0;
    float da_1 = 0.0;
    float ta_1 = 0.0;
    float tb = 0.0;
    bool local_102 = false;
    bool local_103 = false;
    vec3 lt_1 = vec3(0.0);
    int j_4 = 0;
    bool local_104 = false;
    bool local_105 = false;
    vec3 acc_3 = vec3(0.0);
    int l_1 = 0;
    int i_34 = 0;
    bool local_106 = false;
    bool local_107 = false;
    int j_5 = 0;
    bool local_108 = false;
    bool local_109 = false;
    int i_35 = CB_LEADS;
    bool local_110 = false;
    int j_6 = 0;
    float sh_t = 0.0;
    vec3 sh_n = vec3(0.0);
    float sh_hue = 0.0;
    float sh_glow = 0.0;
    bool local_111 = false;
    int j_7 = 0;
    Crystal c_21 = Crystal(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, vec2(0.0), vec4(0.0), 0.0, 0.0, 0.0, 0.0);
    bool local_112 = false;
    float sh_brk = 0.0;
    int sh_pc = -1;
    int sh_kin = 0;
    bool local_113 = false;
    int i_36 = 0;
    uint n_2 = 0u;
    bool local_114 = false;
    bool local_115 = false;
    bool local_116 = false;
    bool local_117 = false;
    bool local_118 = false;
    float sh_edge = 0.0;
    vec3 sh_thru = vec3(-1.0);
    float sh_path = 0.0;
    float sh_sheet = 0.0;
    float e1_2 = 1000000000.0;
    float e2_2 = 1000000000.0;
    int kk_2 = 0;
    vec3 dr_1 = vec3(0.0);
    float tout = 1000000000.0;
    int kout_2 = 0;
    int kk_3 = 0;
    vec3 vo_1 = vec3(0.0);
    int fk_1 = 0;
    vec3 cc_1 = vec3(0.0);
    bool local_119 = false;
    int s_6 = 0;
    int side = 0;
    bool local_120 = false;
    bool local_121 = false;
    bool local_122 = false;
    bool local_123 = false;
    int l_2 = 0;
    bool local_124 = false;
    vec3 outc = vec3(0.0);
    vec2 uv_4 = in_1.uv;
    float _e5 = _group_0_binding_4_fs.resolution.x;
    float _e9 = _group_0_binding_4_fs.resolution.y;
    float aspect = (_e5 / _e9);
    float _e11 = now();
    vec4 _e14 = _group_0_binding_4_fs.camera_position;
    vec3 cam_6 = _e14.xyz;
    vec3 _e16 = target_pos();
    vec3 crel_1 = (_e16 - cam_6);
    float _e18 = intensity_v();
    float _e19 = seed_v();
    float _e23 = _group_0_binding_4_fs.view_params.w;
    float _e27 = _group_0_binding_4_fs.resolution.y;
    float px_a = (_e23 / _e27);
    float wake_2 = smoothstep(0.2, 3.0, _e11);
    float dt_6 = (_e11 - CB_DET);
    bool det = (dt_6 > 0.0);
    float dark_1 = ((smoothstep(0.0, 3.0, _e11) * (0.8 + (0.15 * smoothstep(CB_RES, CB_DET, _e11)))) * (1.0 - smoothstep(25.0, CB_END, _e11)));
    float res = (smoothstep(CB_RES, 21.6, _e11) * float(!(det)));
    float breath = (smoothstep(21.68, 21.88, _e11) * float(!(det)));
    float pulse_f = (0.5 + ((6.5 * res) * res));
    float pulse_ph = ((_e11 * 0.5) + ((((6.5 * max((_e11 - CB_RES), 0.0)) * res) * res) * 0.6));
    float hue_t = ((_e11 * 0.02) + (((res * res) * (_e11 - CB_RES)) * 0.08));
    float flash = (det ? ((exp((-(dt_6) * 6.0)) * 1.2) + (exp((-(dt_6) * 25.0)) * 1.8)) : 0.0);
    float after = (1.0 - smoothstep(28.0, CB_END, _e11));
    vec4 _e114 = _group_0_binding_4_fs.sun;
    vec3 sun_3 = _e114.xyz;
    float day_3 = clamp(((sun_3.y * 2.5) + 0.35), 0.0, 1.0);
    vec4 _e124 = _group_0_binding_4_fs.sky_color;
    vec3 _e126 = srgb_to_linear(_e124.xyz);
    vec3 _e127 = project_rel(crel_1);
    vec3 heart = (crel_1 + vec3(0.0, 150.0, 0.0));
    vec3 _e133 = project_rel(heart);
    float _e134 = depth_at(uv_4);
    bool _e135 = is_sky(_e134);
    vec3 _e137 = world_offset(uv_4, RAY_DEPTH);
    vec3 rd0_1 = normalize(_e137);
    vec3 _e141 = world_offset(uv_4, (_e135 ? 0.5 : _e134));
    vec3 p0_1 = (cam_6 + _e141);
    if ((res > 0.01)) {
        bool loop_init_17 = true;
        while(true) {
            if (!loop_init_17) {
                int _e197 = i_30;
                i_30 = (_e197 + 1);
            }
            loop_init_17 = false;
            int _e152 = i_30;
            if ((_e152 < CB_LEADS)) {
            } else {
                break;
            }
            {
                int _e155 = i_30;
                vec4 _e156 = cb_place(_e155, _e19);
                int _e157 = i_30;
                vec4 _e158 = cb_form(_e157, _e19, _e156);
                vec3 A = (crel_1 + vec3(_e156.x, 0.0, _e156.y));
                vec3 _e164 = cb_axis(_e158);
                vec3 _e168 = ray_seg(rd0_1, A, (A + (_e164 * _e156.w)));
                float _e169 = sh;
                if (!(_e135)) {
                    local_73 = (_e168.y > (length((p0_1 - cam_6)) + 20.0));
                } else {
                    local_73 = false;
                }
                bool _e191 = local_73;
                sh = (_e169 + (exp((-(max((_e168.x - _e158.x), 0.0)) / (_e158.x * 1.5))) * (_e191 ? 0.0 : 1.0)));
            }
        }
        float _e210 = gnoise2_(((uv_4 * vec2(70.0, 30.0)) + vec2(0.0, (-(_e11) * 3.0))));
        float _e221 = gnoise2_(((uv_4 * vec2(70.0, 30.0)) + vec2(31.0, (-(_e11) * 2.6))));
        vec2 hw_2 = (vec2(_e210, _e221) - vec2(0.5));
        vec2 _e226 = off_1;
        float _e229 = sh;
        off_1 = (_e226 + (((((hw_2 * 0.007) * clamp(_e229, 0.0, 1.0)) * res) * (0.5 + (0.5 * sin(((_e11 * pulse_f) * 6.0))))) * _e18));
    }
    if (det) {
        local_74 = (dt_6 < 4.0);
    } else {
        local_74 = false;
    }
    bool _e249 = local_74;
    if (_e249) {
        local_75 = (_e127.z > 0.0);
    } else {
        local_75 = false;
    }
    bool _e256 = local_75;
    if (_e256) {
        float rs_3 = (CB_SHOCK_V * dt_6);
        if (!(_e135)) {
            float r0_3 = length((p0_1.xz - _e16.xz));
            vec2 _e264 = off_1;
            off_1 = (_e264 + ((((normalize(((uv_4 - _e127.xy) + vec2(1e-5))) * exp(-(pow(((r0_3 - rs_3) / 8.0), 2.0)))) * exp((-(dt_6) * 0.7))) * 0.02) * _e18));
        }
        float tcs = dot(heart, rd0_1);
        float dcs = length(((rd0_1 * max(tcs, 0.0)) - heart));
        float Rs = (40.0 + (260.0 * (1.0 - exp((-(dt_6) * 1.4)))));
        vec2 _e304 = off_1;
        off_1 = (_e304 + (((((normalize(((uv_4 - _e133.xy) + vec2(1e-5))) * exp(-(pow(((dcs - Rs) / 10.0), 2.0)))) * exp((-(dt_6) * 1.2))) * 0.012) * float((tcs > 0.0))) * _e18));
    }
    vec2 _e332 = off_1;
    vec2 uv2_1 = clamp((uv_4 + _e332), vec2(0.002), vec2(0.998));
    float _e339 = depth_at(uv2_1);
    bool _e340 = is_sky(_e339);
    sky_4 = _e340;
    bool _e344 = sky_4;
    vec3 _e347 = world_offset(uv2_1, (_e344 ? 0.5 : _e339));
    bool _e349 = sky_4;
    scene_len_4 = (!(_e349) ? length(_e347) : 1000000000.0);
    vec3 _e355 = world_offset(uv2_1, RAY_DEPTH);
    vec3 rd_10 = normalize(_e355);
    vec3 P_2 = (cam_6 + _e347);
    bool _e358 = sky_4;
    if (!(_e358)) {
        local_76 = (abs(((P_2.y - CLOUD_Y) - 2.0)) < 6.0);
    } else {
        local_76 = false;
    }
    bool _e371 = local_76;
    cloud_1 = _e371;
    float ca_1 = (((flash * 0.02) + ((res * res) * 0.004)) * _e18);
    vec2 ca_dir = ((uv2_1 - vec2(0.5)) * ca_1);
    vec4 _e388 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((uv2_1 + ca_dir))), 0.0);
    vec4 _e393 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(uv2_1)), 0.0);
    vec4 _e399 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2((uv2_1 - ca_dir))), 0.0);
    vec3 _e402 = srgb_to_linear(vec3(_e388.x, _e393.y, _e399.z));
    col = _e402;
    vec3 night = (vec3(0.008, 0.008, 0.03) + ((vec3(0.05, 0.03, 0.12) * exp((-(abs(rd_10.y)) / 0.1))) * wake_2));
    bool _e421 = sky_4;
    if (_e421) {
        vec3 _e422 = col;
        col = mix(_e422, night, (dark_1 * _e18));
    } else {
        vec3 _e425 = col;
        col = (_e425 * (1.0 - ((0.7 * dark_1) * _e18)));
    }
    vec3 amb_c = (mix(vec3(0.012, 0.014, 0.035), vec3(0.22, 0.25, 0.32), day_3) * (1.0 - (0.6 * dark_1)));
    vec3 sun_c_1 = ((vec3(1.6, 1.5, 1.35) * day_3) * (1.0 - (0.7 * dark_1)));
    vec4 _e461 = _group_0_binding_4_fs.fog_color;
    vec3 _e463 = srgb_to_linear(_e461.xyz);
    vec3 hazec = ((_e463 * (0.3 + (0.7 * day_3))) * (1.0 - (0.7 * dark_1)));
    bool loop_init_18 = true;
    while(true) {
        if (!loop_init_18) {
            int _e909 = i_31;
            i_31 = (_e909 + 1);
        }
        loop_init_18 = false;
        int _e478 = i_31;
        if ((_e478 < CB_LEADS)) {
        } else {
            break;
        }
        {
            int _e481 = i_31;
            vec4 _e482 = cb_place(_e481, _e19);
            float s_16 = (_e11 - _e482.z);
            if (!((s_16 < -0.7))) {
                local_77 = (s_16 > 0.35);
            } else {
                local_77 = true;
            }
            bool _e493 = local_77;
            if (_e493) {
                continue;
            }
            float sb_3 = smoothstep(-0.7, 0.0, s_16);
            float g_5 = ((sb_3 * (0.8 + (0.2 * sb_3))) + (0.25 * clamp((s_16 * 4.0), 0.0, 1.0)));
            int _e508 = i_31;
            vec4 _e509 = cb_form(_e508, _e19, _e482);
            vec3 S0_ = (crel_1 + vec3(_e482.x, 0.0, _e482.y));
            float Rd = (_e509.x * 1.55);
            float Hm = (_e509.x * 0.32);
            int _e523 = i_31;
            int _e529 = i_31;
            vec2 shk = ((vec2(sin(((_e11 * 43.0) + float(_e523))), sin(((_e11 * 37.0) + (float(_e529) * 2.0)))) * 0.12) * sb_3);
            vec2 _e544 = cb_cyl(rd_10, S0_, Rd, -0.5, ((Hm * 1.4) + 1.0));
            if (!((_e544.y <= _e544.x))) {
                float _e552 = scene_len_4;
                local_78 = (_e544.x > (_e552 + 2.0));
            } else {
                local_78 = true;
            }
            bool _e557 = local_78;
            if (_e557) {
                continue;
            }
            float dtm = ((_e544.y - _e544.x) / float(40));
            tprev = _e544.x;
            thit = -1.0;
            m_1 = 0;
            bool loop_init_19 = true;
            while(true) {
                if (!loop_init_19) {
                    int _e612 = m_1;
                    m_1 = (_e612 + 1);
                }
                loop_init_19 = false;
                int _e570 = m_1;
                if ((_e570 <= 40)) {
                } else {
                    break;
                }
                {
                    int _e573 = m_1;
                    float tm = (_e544.x + (dtm * float(_e573)));
                    vec3 X_1 = ((rd_10 * tm) - S0_);
                    int _e581 = i_31;
                    vec4 _e582 = cb_heave((X_1.xz + shk), Rd, Hm, g_5, _e581);
                    if ((X_1.y < _e582.x)) {
                        float _e586 = tprev;
                        a0_ = _e586;
                        a1_ = tm;
                        b_6 = 0;
                        bool loop_init_20 = true;
                        while(true) {
                            if (!loop_init_20) {
                                int _e608 = b_6;
                                b_6 = (_e608 + 1);
                            }
                            loop_init_20 = false;
                            int _e591 = b_6;
                            if ((_e591 < 6)) {
                            } else {
                                break;
                            }
                            {
                                float _e594 = a0_;
                                float _e595 = a1_;
                                float am = ((_e594 + _e595) * 0.5);
                                vec3 Xm = ((rd_10 * am) - S0_);
                                int _e604 = i_31;
                                vec4 _e605 = cb_heave((Xm.xz + shk), Rd, Hm, g_5, _e604);
                                if ((Xm.y < _e605.x)) {
                                    a1_ = am;
                                } else {
                                    a0_ = am;
                                }
                            }
                        }
                        float _e611 = a1_;
                        thit = _e611;
                        break;
                    }
                    tprev = tm;
                }
            }
            float _e615 = thit;
            if (!((_e615 < 0.0))) {
                float _e621 = thit;
                float _e622 = scene_len_4;
                local_79 = (_e621 > (_e622 + 1.5));
            } else {
                local_79 = true;
            }
            bool _e627 = local_79;
            if (_e627) {
                continue;
            }
            float _e628 = thit;
            vec3 X_2 = ((rd_10 * _e628) - S0_);
            vec2 q_20 = (X_2.xz + shk);
            int _e633 = i_31;
            vec4 _e634 = cb_heave(q_20, Rd, Hm, g_5, _e633);
            if ((_e634.x < 0.04)) {
                local_80 = (_e634.y > _e634.w);
            } else {
                local_80 = false;
            }
            bool _e644 = local_80;
            if (_e644) {
                continue;
            }
            int _e649 = i_31;
            vec4 _e650 = cb_heave((q_20 + vec2(0.35, 0.0)), Rd, Hm, g_5, _e649);
            float hx = _e650.x;
            int _e655 = i_31;
            vec4 _e656 = cb_heave((q_20 + vec2(0.0, 0.35)), Rd, Hm, g_5, _e655);
            float hz_2 = _e656.x;
            vec3 nrm_1 = normalize(vec3((_e634.x - hx), 0.35, (_e634.x - hz_2)));
            vec3 _e669 = project_rel((S0_ + vec3(q_20.x, 0.0, q_20.y)));
            vec3 _e670 = col;
            gc_1 = _e670;
            if ((_e669.z > 0.0)) {
                local_81 = all(greaterThan(_e669.xy, vec2(0.0)));
            } else {
                local_81 = false;
            }
            bool _e683 = local_81;
            if (_e683) {
                local_82 = all(lessThan(_e669.xy, vec2(1.0)));
            } else {
                local_82 = false;
            }
            bool _e692 = local_82;
            if (_e692) {
                vec4 _e697 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(_e669.xy)), 0.0);
                vec3 _e699 = srgb_to_linear(_e697.xyz);
                gc_1 = (_e699 * (1.0 - ((0.7 * dark_1) * _e18)));
            }
            vec3 Ls = normalize(((sun_3.y > 0.05) ? sun_3 : vec3(0.3, 1.0, 0.2)));
            float lam = ((0.45 + (0.75 * max(dot(nrm_1, Ls), 0.0))) / (0.45 + (0.75 * max(Ls.y, 0.0))));
            vec3 _e730 = gc_1;
            lc = (((_e730 * lam) * (1.0 - (0.3 * sb_3))) * (0.85 + (0.3 * _e634.z)));
            vec3 dirt_3 = ((vec3(0.075, 0.055, 0.04) * (0.35 + (0.65 * day_3))) * (1.0 - (0.5 * dark_1)));
            float steep = (1.0 - nrm_1.y);
            float _e769 = hash21_(floor(((q_20 * 2.5) + vec2(0.0, (_e11 * 6.0)))));
            float torn = (clamp(((steep * 2.2) + (smoothstep((_e634.w * 3.5), (_e634.w * 1.2), _e634.y) * (0.6 + (0.4 * _e769)))), 0.0, 1.0) * sb_3);
            vec3 _e788 = lc;
            lc = mix(_e788, (dirt_3 * (0.6 + (0.6 * _e769))), torn);
            int _e795 = i_31;
            vec3 _e800 = cb_hue(((float(_e795) * 0.17) + hue_t));
            float _e801 = thit;
            float pw = (_e801 * px_a);
            float in_crack = (smoothstep((_e634.w + pw), max((_e634.w - pw), 0.0), _e634.y) * step(0.01, _e634.w));
            float leak = (exp((-(max((_e634.y - _e634.w), 0.0)) / (0.25 + (_e634.w * 0.6)))) * exp((-(max(X_2.y, 0.0)) / (0.6 + _e634.w))));
            float rq_1 = (length(q_20) / Rd);
            float bright = (((0.6 + ((2.4 * sb_3) * sb_3)) * (0.85 + (0.15 * sin(((_e11 * 30.0) + (_e634.z * 20.0)))))) * (1.0 - (0.5 * rq_1)));
            int _e876 = i_31;
            float _e880 = gnoise2_(((q_20 * 1.3) + vec2((_e11 * 3.0), float(_e876))));
            float seam_1 = (exp((-(_e634.y) / max(((_e634.w * 0.3) + pw), 0.05))) * (0.6 + (0.4 * _e880)));
            vec3 _e886 = lc;
            col = mix(_e886, (dirt_3 * 0.25), in_crack);
            add_2 = (((_e800 * ((((seam_1 * in_crack) * 2.4) + (in_crack * 0.12)) + ((leak * 0.5) * (1.0 - in_crack)))) * bright) * _e18);
            float _e905 = thit;
            scene_len_4 = _e905;
            heaved = true;
            sky_4 = false;
            cloud_1 = false;
        }
    }
    float _e914 = scene_len_4;
    best_t = _e914;
    bool loop_init_21 = true;
    while(true) {
        if (!loop_init_21) {
            int _e1187 = i_32;
            i_32 = (_e1187 + 1);
        }
        loop_init_21 = false;
        int _e934 = i_32;
        if ((_e934 < CB_N)) {
        } else {
            break;
        }
        {
            brk_1 = vec4(0.0);
            if (det) {
                int _e940 = i_32;
                vec4 _e941 = cb_place(_e940, _e19);
                int _e942 = i_32;
                vec4 _e944 = cb_break(_e942, _e19, _e941.w);
                brk_1 = _e944;
                float _e946 = brk_1.x;
                if (!((_e946 < 0.5))) {
                    int _e954 = i_32;
                    vec4 _e955 = cb_form(_e954, _e19, _e941);
                    float _e961 = brk_1.x;
                    float _e967 = cb_dig_t((((length(_e941.xy) + (_e955.x * 1.3)) + (_e961 * 0.8)) + 20.0));
                    local_83 = (_e11 > (_e967 + 0.15));
                } else {
                    local_83 = true;
                }
                bool _e972 = local_83;
                if (_e972) {
                    continue;
                }
            }
            int _e973 = i_32;
            Crystal _e974 = cb_crystal(_e973, _e19, _e11, crel_1);
            c_19 = _e974;
            float _e977 = c_19.s;
            if ((_e977 <= 0.0)) {
                continue;
            }
            float _e981 = c_19.s;
            float glow_i = (((0.5 + (0.5 * smoothstep(0.0, 1.5, _e981))) * (1.0 + (2.0 * res))) * (1.0 - (breath * 0.85)));
            float _e1000 = c_19.Hb;
            float _e1002 = c_19.tip;
            float H_5 = (_e1000 + _e1002);
            if (det) {
                float _e1006 = brk_1.x;
                float _e1008 = brk_1.z;
                float _e1010 = brk_1.w;
                c_19.cut = vec4(_e1006, _e1008, _e1010, 1.0);
                float _e1015 = c_19.R;
                c_19.R = (_e1015 * CB_STUMP);
                float _e1020 = c_19.R;
                c_19.Rt = (_e1020 * 0.8);
            }
            int _e1023 = i_32;
            if (!((_e1023 < CB_LEADS))) {
                int _e1029 = i_32;
                local_84 = (((_e1029 - 6) % 4) == 0);
            } else {
                local_84 = true;
            }
            bool _e1037 = local_84;
            if (_e1037) {
                int _e1040 = nl_2;
                local_85 = (_e1040 < 16);
            } else {
                local_85 = false;
            }
            bool _e1044 = local_85;
            if (_e1044) {
                local_86 = !(det);
            } else {
                local_86 = false;
            }
            bool _e1049 = local_86;
            if (_e1049) {
                int _e1050 = nl_2;
                vec3 _e1053 = c_19.B;
                vec3 _e1055 = c_19.a;
                float _e1061 = c_19.g;
                lp_1[_e1050] = vec4((_e1053 + ((_e1055 * H_5) * 0.45)), ((glow_i * clamp(_e1061, 0.0, 1.0)) * (0.25 + (H_5 / 300.0))));
                int _e1070 = nl_2;
                float _e1073 = c_19.hue;
                vec3 _e1075 = cb_hue((_e1073 + hue_t));
                lc_1[_e1070] = _e1075;
                int _e1076 = nl_2;
                int _e1078 = i_32;
                li[_e1076] = _e1078;
                int _e1079 = nl_2;
                vec3 _e1082 = c_19.B;
                vec3 _e1084 = c_19.a;
                ltip[_e1079] = (_e1082 + (_e1084 * H_5));
                int _e1087 = nl_2;
                vec3 _e1090 = c_19.a;
                lax[_e1087] = _e1090;
                int _e1091 = nl_2;
                vec3 _e1094 = c_19.e1_;
                le1_[_e1091] = _e1094;
                int _e1095 = nl_2;
                nl_2 = (_e1095 + 1);
            }
            vec3 _e1099 = c_19.B;
            vec3 _e1101 = c_19.a;
            vec3 _e1106 = c_19.B;
            vec3 _e1108 = c_19.a;
            vec3 _e1111 = ray_seg(rd_10, (_e1099 - (_e1101 * 6.0)), (_e1106 + (_e1108 * H_5)));
            float _e1112 = near_glint;
            float _e1115 = c_19.R;
            float _e1121 = c_19.R;
            float _e1131 = scene_len_4;
            bool _e1132 = sky_4;
            bool _e1133 = cloud_1;
            float _e1134 = cb_occ(_e1111.y, _e1131, _e1132, _e1133);
            float _e1137 = c_19.g;
            near_glint = (_e1112 + (((((exp((-(max((_e1111.x - _e1115), 0.0)) / ((_e1121 * 0.7) + 2.0))) * glow_i) * res) * _e1134) * clamp(_e1137, 0.0, 1.0)) * 0.06));
            float _e1145 = c_19.R;
            if (!((_e1111.x > ((_e1145 * 1.2) + 1.0)))) {
                float _e1156 = c_19.R;
                float _e1160 = best_t;
                local_87 = ((_e1111.y - (_e1156 * 2.0)) > _e1160);
            } else {
                local_87 = true;
            }
            bool _e1163 = local_87;
            if (_e1163) {
                continue;
            }
            Crystal _e1164 = c_19;
            Crystal _e1165 = c_19;
            vec3 _e1167 = c_19.B;
            vec3 _e1169 = cb_to(_e1165, -(_e1167));
            Crystal _e1170 = c_19;
            vec3 _e1171 = cb_to(_e1170, rd_10);
            vec3 _e1172 = cb_hit(_e1164, _e1169, _e1171);
            if ((_e1172.x > 0.0)) {
                float _e1179 = best_t;
                local_88 = (_e1172.x < _e1179);
            } else {
                local_88 = false;
            }
            bool _e1182 = local_88;
            if (_e1182) {
                int _e1183 = i_32;
                best = _e1183;
                best_t = _e1172.x;
                best_k = _e1172.z;
                best_out = _e1172.y;
            }
        }
    }
    int _e1190 = best;
    if ((_e1190 >= 0)) {
        int _e1193 = best;
        Crystal _e1194 = cb_crystal(_e1193, _e19, _e11, crel_1);
        c_20 = _e1194;
        if (det) {
            int _e1196 = best;
            int _e1197 = best;
            vec4 _e1198 = cb_place(_e1197, _e19);
            vec4 _e1200 = cb_break(_e1196, _e19, _e1198.w);
            c_20.cut = vec4(_e1200.x, _e1200.z, _e1200.w, 1.0);
            float _e1209 = c_20.R;
            c_20.R = (_e1209 * CB_STUMP);
            float _e1214 = c_20.R;
            c_20.Rt = (_e1214 * 0.8);
        }
        float _e1217 = best_t;
        vec3 X_3 = (rd_10 * _e1217);
        Crystal _e1219 = c_20;
        vec3 _e1221 = c_20.B;
        vec3 _e1223 = cb_to(_e1219, (X_3 - _e1221));
        Crystal _e1224 = c_20;
        vec3 _e1225 = cb_to(_e1224, rd_10);
        Crystal _e1226 = c_20;
        float _e1227 = best_k;
        vec4 _e1229 = cb_plane(_e1226, int(_e1227));
        vec3 nlc = normalize(_e1229.xyz);
        Crystal _e1232 = c_20;
        vec3 _e1233 = cb_from(_e1232, nlc);
        vec3 n_9 = normalize(_e1233);
        float _e1236 = c_20.Hb;
        float _e1238 = c_20.tip;
        float H_6 = (_e1236 + _e1238);
        float _e1241 = c_20.hue;
        vec3 _e1243 = cb_hue((_e1241 + hue_t));
        float burst_w = smoothstep(21.4, CB_DET, _e11);
        vec3 glow_c = mix(_e1243, vec3(1.0, 0.97, 1.0), (burst_w * 0.7));
        float cosi = max(dot(-(rd_10), n_9), 0.0);
        float fres_1 = (0.045 + (0.955 * pow((1.0 - cosi), 5.0)));
        vec3 lglow = ((_e1243 * 0.15) * (1.0 + (2.0 * res)));
        vec3 _e1274 = cb_env(reflect(rd_10, n_9), _e126, sun_3, day_3, dark_1, lglow);
        bool loop_init_22 = true;
        while(true) {
            if (!loop_init_22) {
                int _e1423 = ch;
                ch = (_e1423 + 1);
            }
            loop_init_22 = false;
            int _e1286 = ch;
            if ((_e1286 < 3)) {
            } else {
                break;
            }
            {
                int _e1289 = ch;
                float eta = (1.0 / (1.52 + (0.025 * float(_e1289))));
                dr = refract(_e1225, nlc, eta);
                vec3 _e1299 = dr;
                vec3 _e1300 = dr;
                if ((dot(_e1299, _e1300) < 1e-6)) {
                    dr = reflect(_e1225, nlc);
                }
                vec3 _e1305 = dr;
                dr = normalize(_e1305);
                Crystal _e1307 = c_20;
                vec3 _e1308 = dr;
                vec3 _e1312 = dr;
                vec2 _e1313 = cb_exit(_e1307, (_e1223 + (_e1308 * 0.01)), _e1312);
                Crystal _e1314 = c_20;
                vec4 _e1317 = cb_plane(_e1314, int(_e1313.y));
                vec3 n2_2 = normalize(_e1317.xyz);
                vec3 _e1320 = dr;
                int _e1322 = ch;
                vo = refract(_e1320, -(n2_2), (1.52 + (0.025 * float(_e1322))));
                vec3 _e1330 = vo;
                vec3 _e1331 = vo;
                if ((dot(_e1330, _e1331) < 1e-6)) {
                    vec3 _e1335 = dr;
                    vo = reflect(_e1335, -(n2_2));
                }
                Crystal _e1338 = c_20;
                vec3 _e1339 = vo;
                vec3 _e1340 = cb_from(_e1338, _e1339);
                vec3 vw = normalize(_e1340);
                vec3 _e1342 = cb_env(vw, _e126, sun_3, day_3, dark_1, lglow);
                int _e1343 = ch;
                int _e1345 = ch;
                inner[_e1343] = _e1342[_e1345];
                int _e1347 = ch;
                if ((_e1347 == 1)) {
                    path = _e1313.x;
                    kout_1 = _e1313.y;
                    vec3 _e1352 = dr;
                    vec3 mid = (_e1223 + ((_e1352 * _e1313.x) * 0.5));
                    float _e1362 = c_20.R;
                    core_1 = exp((-(length(mid.xz)) / (_e1362 * 0.5)));
                    fk = 0;
                    bool loop_init_23 = true;
                    while(true) {
                        if (!loop_init_23) {
                            int _e1420 = fk;
                            fk = (_e1420 + 1);
                        }
                        loop_init_23 = false;
                        int _e1369 = fk;
                        if ((_e1369 < 3)) {
                        } else {
                            break;
                        }
                        {
                            int _e1372 = best;
                            int _e1375 = fk;
                            vec3 _e1378 = cb_h3_(((_e1372 * 3) + _e1375), 777u, _e19);
                            vec3 fn = normalize(((_e1378 - vec3(0.5)) + vec3(0.0, 0.2, 0.0)));
                            float _e1392 = c_20.R;
                            float off_3 = (((_e1378.x - 0.5) * _e1392) * 0.8);
                            float a0_1 = (dot(_e1223, fn) - off_3);
                            vec3 _e1398 = dr;
                            float a1_1 = (dot((_e1223 + (_e1398 * _e1313.x)), fn) - off_3);
                            float _e1404 = core_1;
                            vec3 _e1405 = dr;
                            core_1 = (_e1404 + (((a0_1 * a1_1) < 0.0) ? (0.55 * (0.4 + (0.6 * abs(dot(_e1405, fn))))) : 0.0));
                        }
                    }
                }
            }
        }
        vec3 deepc = (_e1243 * _e1243);
        float _e1427 = path;
        float _e1430 = c_20.R;
        vec3 absorb = exp((((-(_e1427) / (_e1430 * 1.6)) * (vec3(1.0) - (deepc * 0.9))) * 2.5));
        float _e1443 = kout_1;
        int _e1446 = best;
        float facet = (0.35 + (1.3 * pow(fract((sin(((_e1443 * 12.9898) + (float(_e1446) * 3.7))) * 43758.5)), 2.0)));
        float yw = ((X_3.y + cam_6.y) - _e16.y);
        float pls = ((pow((0.5 + (0.5 * sin(((yw * 0.045) - (pulse_ph * TAU))))), 10.0) * res) * 3.0);
        float _e1482 = c_20.s;
        float wakeg = ((0.3 + (0.7 * smoothstep(0.0, 1.6, _e1482))) * (1.0 - (breath * 0.9)));
        float _e1495 = core_1;
        float _e1498 = core_1;
        float _e1502 = core_1;
        float lit_up = (((((0.12 + ((0.9 * _e1495) * _e1498)) + (pls * (0.3 + _e1502))) * wakeg) * (1.0 + (1.5 * res))) + ((burst_w * 2.0) * float(!(det))));
        vec3 _e1519 = inner;
        cc = (((((_e1519 * absorb) * facet) * 0.35) + ((((glow_c * lit_up) * facet) * absorb) * 1.6)) + (((glow_c * glow_c) * 0.03) * wakeg));
        bool loop_init_24 = true;
        while(true) {
            if (!loop_init_24) {
                int _e1559 = kk;
                kk = (_e1559 + 1);
            }
            loop_init_24 = false;
            int _e1540 = kk;
            if ((_e1540 < 14)) {
            } else {
                break;
            }
            {
                int _e1543 = kk;
                float _e1544 = best_k;
                if ((_e1543 == int(_e1544))) {
                    continue;
                }
                Crystal _e1547 = c_20;
                int _e1548 = kk;
                vec4 _e1549 = cb_plane(_e1547, _e1548);
                float _e1550 = edge;
                edge = min(_e1550, ((_e1549.w - dot(_e1549.xyz, _e1223)) / length(_e1549.xyz)));
            }
        }
        float _e1562 = best_t;
        float ew = max(0.15, ((_e1562 * px_a) * 0.8));
        float _e1568 = edge;
        float edg = (exp((-(max(_e1568, 0.0)) / ew)) * min(1.0, ((0.15 / ew) * 2.0)));
        vec3 _e1581 = cc;
        cc = (_e1581 + (((_e1274 * 0.5) + ((glow_c * (0.5 + (1.8 * res))) * wakeg)) * edg));
        vec3 _e1593 = cc;
        cc = ((_e1593 + ((_e1274 * fres_1) * 1.1)) + ((sun_c_1 * pow(max(dot(n_9, normalize((sun_3 - rd_10))), 0.0), 300.0)) * 3.0));
        int _e1609 = best;
        vec4 _e1610 = cb_place(_e1609, _e19);
        if (!(det)) {
            local_89 = (_e11 > 19.4);
        } else {
            local_89 = false;
        }
        bool _e1617 = local_89;
        if (_e1617) {
            int _e1620 = best;
            if (!((_e1620 < CB_LEADS))) {
                local_91 = (_e1610.w > 150.0);
            } else {
                local_91 = true;
            }
            bool _e1630 = local_91;
            local_90 = _e1630;
        } else {
            local_90 = false;
        }
        bool _e1632 = local_90;
        if (_e1632) {
            int _e1633 = best;
            vec4 _e1635 = cb_break(_e1633, _e19, _e1610.w);
            float h0_2 = ((_e1635.x > 0.5) ? _e1635.x : 0.0);
            float _e1643 = c_20.R;
            int _e1645 = cb_nseg(_e1643, (H_6 - h0_2));
            float ang_7 = atan(_e1223.z, _e1223.x);
            float _e1649 = best_t;
            float ew_1 = max(0.08, ((_e1649 * px_a) * 0.7));
            bool loop_init_25 = true;
            while(true) {
                if (!loop_init_25) {
                    int _e1773 = kk_1;
                    kk_1 = (_e1773 + 1);
                }
                loop_init_25 = false;
                int _e1659 = kk_1;
                if ((_e1659 < 6)) {
                } else {
                    break;
                }
                {
                    int _e1662 = kk_1;
                    if ((_e1662 >= _e1645)) {
                        break;
                    }
                    int _e1664 = best;
                    int _e1667 = kk_1;
                    vec3 _e1670 = cb_h3_(((_e1664 * 16) + _e1667), 507u, _e19);
                    float g_6 = (_e11 - (19.6 + (_e1670.y * 1.7)));
                    if (!((_e1670.x > 0.5))) {
                        local_92 = (g_6 < 0.0);
                    } else {
                        local_92 = true;
                    }
                    bool _e1686 = local_92;
                    if (_e1686) {
                        continue;
                    }
                    int _e1687 = best;
                    int _e1688 = kk_1;
                    float _e1691 = c_20.R;
                    vec4 _e1692 = cb_cut_plane(_e1687, _e1688, _e1645, h0_2, (H_6 - h0_2), _e1691, _e19);
                    float dpl = ((dot(_e1692.xyz, _e1223) - _e1692.w) / length(_e1692.xyz));
                    da = (ang_7 - (_e1670.z * TAU));
                    float _e1705 = da;
                    float _e1707 = da;
                    da = (_e1705 - (TAU * floor(((_e1707 / TAU) + 0.5))));
                    float _e1716 = c_20.R;
                    int _e1720 = kk_1;
                    float _e1725 = gnoise2_(vec2(((ang_7 * _e1716) * 0.3), (float(_e1720) * 7.1)));
                    float _e1731 = c_20.R;
                    int _e1735 = kk_1;
                    float _e1740 = gnoise2_(vec2(((ang_7 * _e1731) * 1.1), (float(_e1735) * 3.3)));
                    float wig = (((_e1725 - 0.5) * 2.4) + ((_e1740 - 0.5) * 0.7));
                    float _e1747 = c_20.R;
                    float _e1748 = da;
                    float arc = (_e1747 * abs(_e1748));
                    float mask = smoothstep((2.0 + (7.0 * g_6)), (0.5 + (4.0 * g_6)), arc);
                    float _e1760 = crk;
                    crk = (_e1760 + ((exp((-(abs((dpl - wig))) / ew_1)) * min(1.0, (0.1 / ew_1))) * mask));
                }
            }
            int _e1778 = best;
            float flick_2 = (0.6 + (0.4 * sin(((_e11 * 37.0) + float(_e1778)))));
            vec3 _e1786 = cc;
            float _e1791 = crk;
            cc = (_e1786 + (((mix(glow_c, vec3(1.0), 0.6) * clamp(_e1791, 0.0, 1.0)) * (1.5 + (2.5 * flick_2))) * (1.0 - (breath * 0.5))));
        }
        float _e1806 = c_20.s;
        float _e1820 = c_20.cut.w;
        float earth = (smoothstep(4.0, -2.0, (yw - ((1.0 - clamp((_e1806 * 0.35), 0.0, 1.0)) * 10.0))) * float((_e1820 < 0.5)));
        vec3 _e1825 = cc;
        cc = mix(_e1825, ((vec3(0.07, 0.058, 0.045) * (0.3 + (0.6 * day_3))) * (1.0 - (0.4 * dark_1))), (earth * 0.85));
        float _e1843 = best_t;
        float haze_3 = (1.0 - exp((-(_e1843) / 3000.0)));
        vec3 _e1850 = cc;
        vec3 _e1852 = col;
        col = mix(((_e1850 * _e18) + (_e1852 * (1.0 - _e18))), hazec, (haze_3 * 0.7));
        add_2 = vec3(0.0);
        float _e1862 = best_t;
        scene_len_4 = _e1862;
        sky_4 = false;
        cloud_1 = false;
        solid = true;
    }
    vec3 _e1866 = add_2;
    float _e1867 = near_glint;
    add_2 = (_e1866 + ((_e1867 * vec3(0.7, 0.6, 1.0)) * _e18));
    float _e1877 = scene_len_4;
    bool _e1878 = sky_4;
    CbUp _e1883 = cb_up(in_1.position.xy, min((_e1878 ? 1000000000.0 : _e1877), 60000.0));
    vec2 rel2_1 = (P_2.xz - _e16.xz);
    float r_18 = length(rel2_1);
    float dy = (P_2.y - _e16.y);
    bool _e1891 = sky_4;
    if (!(_e1891)) {
        bool _e1895 = solid;
        local_93 = !(_e1895);
    } else {
        local_93 = false;
    }
    bool _e1898 = local_93;
    if (_e1898) {
        float on_ground = (1.0 - smoothstep(20.0, 40.0, dy));
        bool loop_init_26 = true;
        while(true) {
            if (!loop_init_26) {
                int _e1935 = j_3;
                j_3 = (_e1935 + 1);
            }
            loop_init_26 = false;
            int _e1909 = j_3;
            int _e1910 = nl_2;
            if ((_e1909 < _e1910)) {
            } else {
                break;
            }
            {
                int _e1912 = j_3;
                vec4 _e1914 = lp_1[_e1912];
                vec3 L_3 = (_e1914.xyz - (P_2 - cam_6));
                float dd_2 = dot(L_3, L_3);
                vec3 _e1919 = lt;
                int _e1920 = j_3;
                vec3 _e1922 = lc_1[_e1920];
                int _e1923 = j_3;
                float _e1926 = lp_1[_e1923].w;
                lt = (_e1919 + (((_e1922 * _e1926) * 9000.0) / vec3((dd_2 + 3000.0))));
            }
        }
        vec3 _e1938 = lt;
        vec3 _e1939 = lt;
        float _e1940 = luminance(_e1939);
        vec3 ltc = (_e1938 / vec3((1.0 + (_e1940 * 0.5))));
        vec3 _e1947 = col;
        vec3 _e1948 = col;
        col = (_e1947 + (((_e1948 * ltc) * 0.6) * _e18));
        vec3 _e1954 = add_2;
        add_2 = (_e1954 + (((ltc * 0.002) * on_ground) * _e18));
        if (!(det)) {
            local_94 = (_e11 > CB_BLOOM0_);
        } else {
            local_94 = false;
        }
        bool _e1966 = local_94;
        if (_e1966) {
            local_95 = (on_ground > 0.01);
        } else {
            local_95 = false;
        }
        bool _e1972 = local_95;
        if (_e1972) {
            float _e1973 = scene_len_4;
            float cf = clamp((1.5 - ((_e1973 * px_a) * 1.2)), 0.0, 1.0);
            float near = smoothstep(170.0, 30.0, r_18);
            if ((near > 0.01)) {
                local_96 = (cf > 0.01);
            } else {
                local_96 = false;
            }
            bool _e1990 = local_96;
            if (_e1990) {
                float tt = (_e11 * 0.5);
                bool loop_init_27 = true;
                while(true) {
                    if (!loop_init_27) {
                        int _e2045 = ch_1;
                        ch_1 = (_e2045 + 1);
                    }
                    loop_init_27 = false;
                    int _e1998 = ch_1;
                    if ((_e1998 < 3)) {
                    } else {
                        break;
                    }
                    {
                        int _e2003 = ch_1;
                        int _e2007 = ch_1;
                        vec2 q_21 = ((rel2_1 * 0.075) + vec2((float(_e2003) * 0.03), (float(_e2007) * 0.014)));
                        float _e2018 = gnoise2_((q_21 + vec2(tt, (-(tt) * 0.7))));
                        float _e2031 = gnoise2_((((q_21 * 1.6) + vec2((-(tt) * 0.8), (tt * 0.55))) + vec2(3.1, _e19)));
                        int _e2032 = ch_1;
                        cs[_e2032] = pow(clamp((1.0 - (abs(((_e2018 + _e2031) - 1.0)) * 3.5)), 0.0, 1.0), 8.0);
                    }
                }
                vec3 _e2048 = add_2;
                vec3 _e2049 = cs;
                add_2 = (_e2048 + ((((((((ltc * _e2049) * cf) * near) * (0.25 + (0.9 * res))) * (1.0 - breath)) * on_ground) * 1.0) * _e18));
            }
        }
        float front = ((190.0 * smoothstep(0.0, 3.6, _e11)) * (0.6 + (0.4 * smoothstep(3.0, 9.6, _e11))));
        float _e2084 = gnoise2_(((rel2_1 * 0.013) + vec2(_e19, 1.7)));
        float _e2092 = gnoise2_(((rel2_1 * 0.041) + vec2(4.1, _e19)));
        float en = (((_e2084 * 0.65) + (_e2092 * 0.35)) - 0.5);
        float rw = min(75.0, ((front * 0.45) + 4.0));
        float reach = smoothstep(front, (front - rw), (r_18 + ((rw * 1.1) * en)));
        if ((reach > 0.01)) {
            local_97 = !(det);
        } else {
            local_97 = false;
        }
        bool _e2116 = local_97;
        if (_e2116) {
            local_98 = (on_ground > 0.01);
        } else {
            local_98 = false;
        }
        bool _e2122 = local_98;
        if (_e2122) {
            bool _e2125 = heaved;
            local_99 = !(_e2125);
        } else {
            local_99 = false;
        }
        bool _e2128 = local_99;
        if (_e2128) {
            float _e2129 = scene_len_4;
            float pw_1 = (_e2129 * px_a);
            float w1_ = max(0.004, (pw_1 * 0.05));
            float _e2140 = gnoise2_(((rel2_1 * 0.011) + vec2(3.0, _e19)));
            float _e2146 = gnoise2_(((rel2_1 * 0.011) + vec2(_e19, 7.0)));
            vec2 warp = (vec2(_e2140, _e2146) * 40.0);
            float _e2157 = gnoise2_((((rel2_1 + warp) * 0.022) + vec2((_e19 * 0.37))));
            float cn1_ = abs((_e2157 - 0.5));
            float _e2169 = gnoise2_((((rel2_1 + (warp * 0.6)) * 0.07) + vec2(5.0, _e19)));
            float cn2_ = abs((_e2169 - 0.5));
            float crk_1 = (((exp((-(cn1_) / w1_)) * min(1.0, (0.016 / w1_))) + (((0.5 * exp((-(cn2_) / (w1_ * 0.8)))) * min(1.0, (0.008 / w1_))) * smoothstep(1.0, 3.0, _e11))) * reach);
            float throb = ((0.7 + (0.3 * sin(((_e11 * 2.2) - (r_18 * 0.04))))) + ((1.2 * res) * pow((0.5 + (0.5 * sin(((pulse_ph * TAU) - (r_18 * 0.03))))), 6.0)));
            vec3 _e2234 = cb_hue((((atan(rel2_1.y, rel2_1.x) / TAU) + (r_18 * 0.002)) + hue_t));
            vec3 _e2235 = add_2;
            add_2 = (_e2235 + ((((((((_e2234 * crk_1) * (0.6 + (1.4 * wake_2))) * throb) * (1.0 - (breath * 0.8))) * (1.0 + (0.5 * exp((-(r_18) / 40.0))))) * on_ground) * 4.5) * _e18));
            vec3 _e2262 = add_2;
            add_2 = (_e2262 + ((((((_e2234 * exp((-(cn1_) / 0.07))) * reach) * 0.12) * wake_2) * on_ground) * _e18));
        }
        if (det) {
            float rs_4 = ((CB_SHOCK_V * dt_6) * (1.0 - (0.18 * clamp((dt_6 / 2.5), 0.0, 1.0))));
            float fr_1 = ((exp(-(pow(((r_18 - rs_4) / 5.0), 2.0))) * exp((-(dt_6) * 1.4))) * on_ground);
            vec3 _e2298 = add_2;
            vec3 _e2309 = cb_spectrum(clamp((((r_18 - rs_4) / 16.0) + 0.5), 0.0, 1.0));
            add_2 = (_e2298 + (((mix(vec3(0.95, 0.9, 1.05), _e2309, 0.18) * fr_1) * 1.3) * _e18));
            vec3 _e2317 = col;
            col = mix(_e2317, ((vec3(0.32, 0.29, 0.3) * (0.3 + (0.7 * day_3))) * (1.0 - (0.4 * dark_1))), ((((exp(-(pow((((r_18 - rs_4) + 9.0) / 14.0), 2.0))) * 0.5) * exp((-(dt_6) * 0.4))) * on_ground) * _e18));
            float _e2351 = cb_open(rel2_1, r_18, _e11);
            if ((_e2351 > 0.0)) {
                local_100 = (r_18 < 110.0);
            } else {
                local_100 = false;
            }
            bool _e2359 = local_100;
            if (_e2359) {
                float _e2367 = gfbm2_(((rel2_1 * 0.07) + vec2((P_2.y * 0.15), _e19)));
                float rim = smoothstep(107.36, 74.8, (r_18 + (30.0 * (_e2367 - 0.5))));
                float veins = exp(-(pow(((_e2367 - 0.5) / 0.05), 2.0)));
                float deep = clamp((-(dy) / CB_BOWL_D), 0.0, 1.0);
                float _e2388 = cb_dig_t(r_18);
                float fresh = exp((-(max((_e11 - _e2388), 0.0)) / 6.0));
                vec3 _e2404 = cb_hue(((atan(rel2_1.y, rel2_1.x) / TAU) + (0.02 * r_18)));
                vec3 _e2405 = add_2;
                add_2 = (_e2405 + ((((((_e2404 * (((veins * (0.5 + (1.2 * fresh))) + ((0.5 * fresh) * deep)) + (smoothstep(16.0, 0.0, r_18) * 2.0))) * _e2351) * rim) * after) * 1.3) * _e18));
                float late = ((1.0 - after) * (1.0 - smoothstep(47.0, CB_LATE, _e11)));
                float wp = (smoothstep(26.0, 3.0, r_18) * (0.5 + (0.5 * deep)));
                vec3 _e2445 = add_2;
                add_2 = (_e2445 + ((((mix(_e2404, vec3(0.85, 0.8, 1.0), 0.4) * (((veins * 0.2) * smoothstep(CB_BOWL, 39.6, (r_18 + (20.0 * (_e2367 - 0.5))))) + ((wp * 1.6) * (0.85 + (0.15 * sin((_e11 * 1.7))))))) * _e2351) * late) * _e18));
            }
            float ang_8 = atan(rel2_1.y, rel2_1.x);
            if ((r_18 > 70.4)) {
                local_101 = (r_18 < 215.0);
            } else {
                local_101 = false;
            }
            bool _e2489 = local_101;
            if (_e2489) {
                bool loop_init_28 = true;
                while(true) {
                    if (!loop_init_28) {
                        int _e2595 = i_33;
                        i_33 = (_e2595 + 1);
                    }
                    loop_init_28 = false;
                    int _e2494 = i_33;
                    if ((_e2494 < CB_CRACKS)) {
                    } else {
                        break;
                    }
                    {
                        int _e2497 = i_33;
                        vec2 _e2498 = cb_crack(_e2497, _e19);
                        if ((r_18 > _e2498.y)) {
                            continue;
                        }
                        int _e2504 = i_33;
                        int _e2515 = i_33;
                        float a_20 = ((_e2498.x + (0.08 * sin(((r_18 * 0.05) + (float(_e2504) * 3.0))))) + (0.04 * sin(((r_18 * 0.13) + float(_e2515)))));
                        da_1 = (ang_8 - a_20);
                        float _e2524 = da_1;
                        float _e2526 = da_1;
                        da_1 = (_e2524 - (TAU * floor(((_e2526 / TAU) + 0.5))));
                        float _e2534 = da_1;
                        float lat_1 = (abs(_e2534) * r_18);
                        float hw_3 = (1.0 + (2.2 * (1.0 - ((r_18 - CB_BOWL) / (_e2498.y - CB_BOWL)))));
                        float _e2549 = cb_crack_t(r_18);
                        float opened = smoothstep(0.0, 0.2, (_e11 - _e2549));
                        int _e2560 = i_33;
                        float tap = (smoothstep(_e2498.y, (_e2498.y - 35.0), (r_18 + (10.0 * sin(((r_18 * 0.21) + (float(_e2560) * 2.3)))))) * smoothstep(70.4, 86.240005, r_18));
                        float _e2574 = crack;
                        crack = max(_e2574, ((((1.0 - smoothstep(((hw_3 * tap) - 0.3), ((hw_3 * tap) + 0.7), lat_1)) + (exp((-(lat_1) / (hw_3 * 2.0))) * 0.3)) * opened) * tap));
                    }
                }
                float fade = (0.35 + (0.65 * exp((-(max((dt_6 - 1.5), 0.0)) / 5.0))));
                vec3 _e2610 = add_2;
                vec3 _e2615 = cb_hue(((ang_8 / TAU) + 0.3));
                float _e2616 = crack;
                add_2 = (_e2610 + ((((((_e2615 * _e2616) * fade) * on_ground) * after) * 1.8) * _e18));
            }
        }
    }
    if (!(det)) {
        float front_1 = (190.0 * smoothstep(0.0, 3.6, _e11));
        float Hh = (14.0 + (30.0 * smoothstep(CB_BLOOM0_, CB_RES, _e11)));
        float y0_2 = ((_e16.y - 40.0) - cam_6.y);
        float y1_1 = ((_e16.y + Hh) - cam_6.y);
        float _e2649 = scene_len_4;
        bool _e2650 = sky_4;
        tb = (_e2650 ? 10000.0 : _e2649);
        if ((abs(rd_10.y) > 0.0001)) {
            ta_1 = max(min((y0_2 / rd_10.y), (y1_1 / rd_10.y)), 0.0);
            float _e2665 = tb;
            tb = min(_e2665, max((y0_2 / rd_10.y), (y1_1 / rd_10.y)));
        } else {
            if (!((cam_6.y < (_e16.y - 40.0)))) {
                local_102 = (cam_6.y > (_e16.y + Hh));
            } else {
                local_102 = true;
            }
            bool _e2685 = local_102;
            if (_e2685) {
                tb = -1.0;
            }
        }
        float _e2687 = tb;
        float _e2688 = ta_1;
        if ((_e2687 > _e2688)) {
            float _e2699 = ta_1;
            float _e2700 = tb;
            float tcl = clamp((dot(crel_1.xz, rd_10.xz) / max(dot(rd_10.xz, rd_10.xz), 1e-6)), _e2699, _e2700);
            vec3 mid_1 = ((rd_10 * tcl) - crel_1);
            float rm = length(mid_1.xz);
            float m_8 = (smoothstep(front_1, (front_1 * 0.4), rm) * exp((-(rm) / 90.0)));
            vec3 _e2716 = cb_hue((hue_t + 0.1));
            vec3 _e2723 = cb_hue(((atan(mid_1.z, mid_1.x) / TAU) + hue_t));
            vec3 hc = mix(_e2716, _e2723, smoothstep(20.0, 120.0, rm));
            float _e2728 = tb;
            float _e2729 = ta_1;
            float path_1 = min((_e2728 - _e2729), 400.0);
            float throb_1 = ((0.75 + (0.25 * sin((_e11 * 2.2)))) + ((0.6 * res) * pow((0.5 + (0.5 * sin((pulse_ph * TAU)))), 4.0)));
            vec3 _e2753 = add_2;
            add_2 = (_e2753 + (((((((hc * (1.0 - exp((-(path_1) / 160.0)))) * m_8) * wake_2) * throb_1) * (1.0 - breath)) * 0.6) * _e18));
        }
    }
    bool _e2771 = cloud_1;
    if (_e2771) {
        int _e2774 = nl_2;
        local_103 = (_e2774 > 0);
    } else {
        local_103 = false;
    }
    bool _e2778 = local_103;
    if (_e2778) {
        bool loop_init_29 = true;
        while(true) {
            if (!loop_init_29) {
                int _e2810 = j_4;
                j_4 = (_e2810 + 1);
            }
            loop_init_29 = false;
            int _e2784 = j_4;
            int _e2785 = nl_2;
            if ((_e2784 < _e2785)) {
            } else {
                break;
            }
            {
                int _e2787 = j_4;
                vec4 _e2789 = lp_1[_e2787];
                vec3 L_4 = (_e2789.xyz - (P_2 - cam_6));
                vec3 _e2793 = lt_1;
                int _e2794 = j_4;
                vec3 _e2796 = lc_1[_e2794];
                int _e2797 = j_4;
                float _e2800 = lp_1[_e2797].w;
                lt_1 = (_e2793 + (((_e2796 * _e2800) * 30000.0) / vec3((dot(L_4, L_4) + 30000.0))));
            }
        }
        vec3 _e2813 = add_2;
        vec3 _e2814 = lt_1;
        add_2 = (_e2813 + ((_e2814 * 0.06) * _e18));
    }
    vec3 _e2819 = add_2;
    add_2 = (_e2819 + _e1883.e.yzw);
    float aur_k = (((smoothstep(12.0, 19.0, _e11) * (1.0 - smoothstep(CB_DET, 29.0, _e11))) * (1.0 - ((0.6 * day_3) * (1.0 - dark_1)))) * _e18);
    if ((aur_k > 0.001)) {
        bool _e2845 = sky_4;
        local_104 = _e2845;
    } else {
        local_104 = false;
    }
    bool _e2847 = local_104;
    if (_e2847) {
        local_105 = (rd_10.y > 0.0);
    } else {
        local_105 = false;
    }
    bool _e2854 = local_105;
    if (_e2854) {
        float ya_2 = ((_e16.y + 400.0) - cam_6.y);
        float yb_1 = ((_e16.y + 680.0) - cam_6.y);
        float t0_7 = max((ya_2 / rd_10.y), 0.0);
        float t1_7 = min(max((yb_1 / rd_10.y), 0.0), (t0_7 + 2600.0));
        float _e2881 = ign(in_1.position.xy);
        bool loop_init_30 = true;
        while(true) {
            if (!loop_init_30) {
                int _e2991 = l_1;
                l_1 = (_e2991 + 1);
            }
            loop_init_30 = false;
            int _e2884 = l_1;
            if ((_e2884 < 10)) {
            } else {
                break;
            }
            {
                int _e2887 = l_1;
                float t_12 = mix(t0_7, t1_7, ((float(_e2887) + _e2881) / 10.0));
                vec3 pw3_ = ((cam_6 + (rd_10 * t_12)) - _e16);
                vec2 pxz = pw3_.xz;
                float fl_1 = clamp(((pw3_.y - 400.0) / 280.0), 0.0, 1.0);
                float R_12 = length(pxz);
                float _e2913 = gnoise2_(((pxz * 0.003) + vec2((-(_e11) * 0.04), (2.0 + _e19))));
                float _e2920 = gnoise2_(((pxz * 0.0011) + vec2((_e11 * 0.01), _e19)));
                float line = (_e2920 + (0.2 * _e2913));
                float band = exp(-(pow(((line - 0.5) / 0.03), 2.0)));
                float rays = (0.6 + (0.4 * sin(((((pxz.x * 0.03) + (pxz.y * 0.021)) + (_e2913 * 9.0)) + (_e11 * 1.3)))));
                vec3 colr = mix(mix(vec3(0.25, 0.9, 0.85), vec3(0.6, 0.4, 1.0), smoothstep(0.0, 0.45, fl_1)), vec3(1.0, 0.4, 0.85), smoothstep(0.45, 1.0, fl_1));
                vec3 _e2970 = acc_3;
                acc_3 = (_e2970 + (((((((colr * band) * rays) * pow((1.0 - fl_1), 1.5)) * smoothstep(2800.0, 800.0, R_12)) * (t1_7 - t0_7)) / vec3(10.0)) / vec3(120.0)));
            }
        }
        vec3 _e2994 = add_2;
        vec3 _e2995 = acc_3;
        add_2 = (_e2994 + (((_e2995 * aur_k) * (0.35 + (0.4 * res))) * (0.8 + (0.2 * sin((_e11 * 0.9))))));
    }
    bool loop_init_31 = true;
    while(true) {
        if (!loop_init_31) {
            int _e3206 = i_34;
            i_34 = (_e3206 + 1);
        }
        loop_init_31 = false;
        int _e3013 = i_34;
        if ((_e3013 < CB_LEADS)) {
        } else {
            break;
        }
        {
            int _e3016 = i_34;
            vec4 _e3017 = cb_place(_e3016, _e19);
            float s_17 = (_e11 - _e3017.z);
            if (!((s_17 < 0.0))) {
                local_106 = (s_17 > 5.0);
            } else {
                local_106 = true;
            }
            bool _e3028 = local_106;
            if (!(_e3028)) {
                local_107 = det;
            } else {
                local_107 = true;
            }
            bool _e3033 = local_107;
            if (_e3033) {
                continue;
            }
            int _e3034 = i_34;
            vec4 _e3035 = cb_form(_e3034, _e19, _e3017);
            vec3 F_2 = (crel_1 + vec3(_e3017.x, 0.0, _e3017.y));
            vec3 _e3046 = ray_seg(rd_10, F_2, (F_2 + vec3(0.0, 120.0, 0.0)));
            if ((_e3046.x > ((_e3035.x * 6.0) + 40.0))) {
                continue;
            }
            j_5 = 0;
            bool loop_init_32 = true;
            while(true) {
                if (!loop_init_32) {
                    int _e3203 = j_5;
                    j_5 = (_e3203 + 1);
                }
                loop_init_32 = false;
                int _e3056 = j_5;
                if ((_e3056 < 12)) {
                } else {
                    break;
                }
                {
                    int _e3059 = j_5;
                    int _e3061 = i_34;
                    uvec3 _e3065 = pcg3d(uvec3(uint(_e3059), uint(_e3061), uint(_e19)));
                    vec3 hv_3 = (vec3(_e3065) * 2.3283064e-10);
                    int _e3070 = j_5;
                    float t_th = (((_e3070 % 2) == 1) ? CB_STRUGGLE : 0.0);
                    float a_21 = (s_17 - t_th);
                    if (!((a_21 < 0.0))) {
                        local_108 = (a_21 > 4.0);
                    } else {
                        local_108 = true;
                    }
                    bool _e3086 = local_108;
                    if (_e3086) {
                        continue;
                    }
                    float az_1 = (hv_3.x * TAU);
                    float vh_1 = (8.0 + (30.0 * hv_3.y));
                    float vy_1 = (18.0 + ((40.0 * hv_3.z) * hv_3.z));
                    vec3 s3_ = ((F_2 + ((vec3(cos(az_1), 0.0, sin(az_1)) * _e3035.x) * 1.1)) + vec3(0.0, 2.0, 0.0));
                    float a1_2 = max((a_21 - 0.05), 0.0);
                    vec3 pa_1 = (s3_ + vec3(((cos(az_1) * vh_1) * a_21), ((vy_1 * a_21) - ((16.0 * a_21) * a_21)), ((sin(az_1) * vh_1) * a_21)));
                    vec3 pb_4 = (s3_ + vec3(((cos(az_1) * vh_1) * a1_2), ((vy_1 * a1_2) - ((16.0 * a1_2) * a1_2)), ((sin(az_1) * vh_1) * a1_2)));
                    if ((pa_1.y < (F_2.y - 2.0))) {
                        continue;
                    }
                    vec3 _e3151 = ray_seg(rd_10, pa_1, pb_4);
                    float wj = (0.6 + (1.6 * hv_3.y));
                    float cov = (smoothstep(1.0, 0.5, (_e3151.x / max(wj, (_e3151.y * px_a)))) * (wj / max(wj, (_e3151.y * px_a))));
                    float _e3170 = scene_len_4;
                    float _e3173 = scene_len_4;
                    bool _e3180 = sky_4;
                    float vj = (!(_e3180) ? (1.0 - smoothstep((_e3170 - 0.5), (_e3173 + 0.5), _e3151.y)) : 1.0);
                    vec3 _e3184 = col;
                    col = mix(_e3184, (vec3(0.045, 0.038, 0.032) * (0.4 + (0.6 * day_3))), (cov * vj));
                    vec3 _e3196 = add_2;
                    add_2 = (_e3196 * (1.0 - ((cov * vj) * 0.8)));
                }
            }
        }
    }
    if (!(det)) {
        local_109 = (_e11 > 7.5);
    } else {
        local_109 = false;
    }
    bool _e3215 = local_109;
    if (_e3215) {
        bool loop_init_33 = true;
        while(true) {
            if (!loop_init_33) {
                int _e3382 = i_35;
                i_35 = (_e3382 + 1);
            }
            loop_init_33 = false;
            int _e3218 = i_35;
            if ((_e3218 < CB_N)) {
            } else {
                break;
            }
            {
                int _e3221 = i_35;
                vec4 _e3222 = cb_place(_e3221, _e19);
                float s_18 = (_e11 - _e3222.z);
                if (!((s_18 < 0.0))) {
                    local_110 = (s_18 > 2.2);
                } else {
                    local_110 = true;
                }
                bool _e3233 = local_110;
                if (_e3233) {
                    continue;
                }
                vec3 F_3 = (crel_1 + vec3(_e3222.x, 0.0, _e3222.y));
                vec3 _e3244 = ray_seg(rd_10, F_3, (F_3 + vec3(0.0, 40.0, 0.0)));
                if ((_e3244.x > 45.0)) {
                    continue;
                }
                int _e3248 = i_35;
                vec4 _e3249 = cb_form(_e3248, _e19, _e3222);
                j_6 = 0;
                bool loop_init_34 = true;
                while(true) {
                    if (!loop_init_34) {
                        int _e3379 = j_6;
                        j_6 = (_e3379 + 1);
                    }
                    loop_init_34 = false;
                    int _e3252 = j_6;
                    if ((_e3252 < 6)) {
                    } else {
                        break;
                    }
                    {
                        int _e3255 = j_6;
                        int _e3257 = i_35;
                        uvec3 _e3263 = pcg3d(uvec3(uint(_e3255), (uint(_e3257) + 77u), uint(_e19)));
                        vec3 hv_4 = (vec3(_e3263) * 2.3283064e-10);
                        float az_2 = (hv_4.x * TAU);
                        float vh_2 = (6.0 + (18.0 * hv_4.y));
                        float vy_2 = (12.0 + (22.0 * hv_4.z));
                        vec3 s3_1 = ((F_3 + (vec3(cos(az_2), 0.0, sin(az_2)) * _e3249.x)) + vec3(0.0, 1.0, 0.0));
                        float a1_3 = max((s_18 - 0.05), 0.0);
                        vec3 pa_2 = (s3_1 + vec3(((cos(az_2) * vh_2) * s_18), ((vy_2 * s_18) - ((16.0 * s_18) * s_18)), ((sin(az_2) * vh_2) * s_18)));
                        vec3 pb_5 = (s3_1 + vec3(((cos(az_2) * vh_2) * a1_3), ((vy_2 * a1_3) - ((16.0 * a1_3) * a1_3)), ((sin(az_2) * vh_2) * a1_3)));
                        if ((pa_2.y < (F_3.y - 1.0))) {
                            continue;
                        }
                        vec3 _e3327 = ray_seg(rd_10, pa_2, pb_5);
                        float wj_1 = (0.4 + (0.8 * hv_4.y));
                        float cov_1 = (smoothstep(1.0, 0.5, (_e3327.x / max(wj_1, (_e3327.y * px_a)))) * (wj_1 / max(wj_1, (_e3327.y * px_a))));
                        float _e3346 = scene_len_4;
                        float _e3349 = scene_len_4;
                        bool _e3356 = sky_4;
                        float vj_1 = (!(_e3356) ? (1.0 - smoothstep((_e3346 - 0.5), (_e3349 + 0.5), _e3327.y)) : 1.0);
                        vec3 _e3360 = col;
                        col = mix(_e3360, (vec3(0.05, 0.042, 0.035) * (0.4 + (0.6 * day_3))), (cov_1 * vj_1));
                        vec3 _e3372 = add_2;
                        add_2 = (_e3372 * (1.0 - ((cov_1 * vj_1) * 0.8)));
                    }
                }
            }
        }
    }
    vec3 _e3385 = col;
    vec3 _e3393 = col;
    col = (((_e3385 * _e1883.c.w) + (_e1883.c.xyz * _e18)) + ((_e3393 * (1.0 - _e18)) * (1.0 - _e1883.c.w)));
    vec3 _e3403 = add_2;
    add_2 = (_e3403 * mix(1.0, _e1883.c.w, 0.85));
    float _e3410 = scene_len_4;
    sh_t = _e3410;
    if ((_e11 > CB_ORBIT)) {
        local_111 = !(det);
    } else {
        local_111 = false;
    }
    bool _e3425 = local_111;
    if (_e3425) {
        bool loop_init_35 = true;
        while(true) {
            if (!loop_init_35) {
                int _e3651 = j_7;
                j_7 = (_e3651 + 1);
            }
            loop_init_35 = false;
            int _e3428 = j_7;
            if ((_e3428 < CB_ORBITERS)) {
            } else {
                break;
            }
            {
                int _e3432 = j_7;
                vec3 _e3437 = cb_w3_((CB_ORB + (uint(_e3432) * 3u)));
                int _e3438 = j_7;
                int pi = (_e3438 % 16);
                int _e3441 = nl_2;
                if ((pi >= _e3441)) {
                    continue;
                }
                float born_1 = (CB_ORBIT + (4.0 * _e3437.x));
                float ot = (_e11 - born_1);
                if ((ot < 0.0)) {
                    continue;
                }
                int si = li[pi];
                vec4 _e3453 = cb_place(si, _e19);
                vec4 _e3454 = cb_form(si, _e19, _e3453);
                vec3 _e3455 = cb_axis(_e3454);
                vec3 B = (crel_1 + vec3(_e3453.x, 0.0, _e3453.y));
                float ro_1 = ((_e3454.x * (1.4 + (1.6 * _e3437.z))) + (4.0 * clamp((ot * 0.7), 0.0, 1.0)));
                float y0_3 = (_e3453.w * (0.25 + (0.6 * _e3437.y)));
                vec3 _e3489 = ray_seg(rd_10, (B + (_e3455 * (y0_3 - 4.0))), (B + (_e3455 * (y0_3 + 4.0))));
                if ((_e3489.x > (ro_1 + 8.0))) {
                    continue;
                }
                mat2x3 _e3495 = cb_frame(_e3455, _e3454.w);
                c_21 = Crystal(vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0), 0.0, 0.0, 0.0, 0.0, vec2(0.0), vec4(0.0), 0.0, 0.0, 0.0, 0.0);
                c_21.B = B;
                c_21.a = _e3455;
                c_21.e1_ = _e3495[0];
                c_21.e2_ = _e3495[1];
                float _e3505 = cb_hue_of(si);
                c_21.hue = _e3505;
                float w_16 = (((0.5 + (0.8 * _e3437.z)) * (1.0 + ((3.0 * res) * res))) * ((_e3437.x > 0.5) ? 1.0 : -1.0));
                float ph_3 = (((_e3437.y * TAU) + (w_16 * ot)) + ((((0.6 * res) * res) * ot) * ot));
                vec3 _e3536 = c_21.B;
                vec3 _e3538 = c_21.a;
                vec3 A_1 = (_e3536 + (_e3538 * (y0_3 + (3.0 * sin(((_e11 * 1.3) + (_e3437.x * 9.0)))))));
                vec3 _e3552 = c_21.e1_;
                vec3 _e3556 = c_21.e2_;
                vec3 Cs = (A_1 + (((_e3552 * cos(ph_3)) + (_e3556 * sin(ph_3))) * ro_1));
                float _e3572 = c_21.R;
                float sz_1 = (((0.6 + (1.2 * _e3437.z)) * smoothstep(0.0, 0.4, ot)) * (1.0 + ((0.15 * _e3572) / 10.0)));
                float _e3597 = sh_t;
                vec4 _e3598 = cb_shard(rd_10, Cs, sz_1, (sz_1 * 2.4), normalize(((_e3437 - vec3(0.5)) + vec3(0.0, 0.01, 0.0))), (_e11 * (2.0 + (4.0 * _e3437.x))), _e3597);
                if ((_e3598.x > 0.0)) {
                    float _e3605 = sh_t;
                    local_112 = (_e3598.x < _e3605);
                } else {
                    local_112 = false;
                }
                bool _e3608 = local_112;
                if (_e3608) {
                    sh_t = _e3598.x;
                    sh_n = _e3598.yzw;
                    float _e3612 = c_21.hue;
                    sh_hue = _e3612;
                    sh_glow = (1.0 + (2.0 * res));
                }
                vec3 _e3622 = ray_seg(rd_10, Cs, (Cs + vec3(0.0, 0.01, 0.0)));
                vec3 _e3623 = add_2;
                float _e3625 = c_21.hue;
                vec3 _e3627 = cb_hue((_e3625 + hue_t));
                float _e3644 = scene_len_4;
                bool _e3645 = sky_4;
                bool _e3646 = cloud_1;
                float _e3647 = cb_occ(_e3622.y, _e3644, _e3645, _e3646);
                add_2 = (_e3623 + (((((_e3627 * exp((-(_e3622.x) / max((sz_1 * 1.5), ((_e3622.y * px_a) * 2.0))))) * 0.08) * res) * _e3647) * _e18));
            }
        }
    }
    if (det) {
        local_113 = (dt_6 < 12.0);
    } else {
        local_113 = false;
    }
    bool _e3665 = local_113;
    if (_e3665) {
        bool loop_init_36 = true;
        while(true) {
            if (!loop_init_36) {
                int _e3874 = i_36;
                i_36 = (_e3874 + 1);
            }
            loop_init_36 = false;
            int _e3668 = i_36;
            if ((_e3668 < CB_N)) {
            } else {
                break;
            }
            {
                int _e3671 = i_36;
                uint _e3672 = cb_sp(_e3671);
                vec4 _e3673 = cb_w4_(_e3672);
                vec4 _e3676 = cb_w4_((_e3672 + 4u));
                vec3 F_4 = vec3(_e3673.x, 0.0, _e3673.y);
                vec3 Fc = (crel_1 + F_4);
                float reach_1 = ((((_e3676.x * 1.5) + (_e3673.w * sin(_e3676.y))) + ((40.0 + (_e3673.w * 0.06)) * min(dt_6, 6.0))) + 10.0);
                vec3 _e3713 = ray_seg(rd_10, (Fc - vec3(0.0, 32.0, 0.0)), (Fc + vec3(0.0, (_e3673.w + 30.0), 0.0)));
                if ((_e3713.x > reach_1)) {
                    continue;
                }
                vec3 _e3718 = cb_w3_((_e3672 + 22u));
                vec3 _e3721 = cb_w3_((_e3672 + 25u));
                vec3 _e3724 = cb_w3_((_e3672 + 28u));
                uint _e3727 = cb_u((_e3672 + 31u));
                uint _e3730 = cb_u((_e3672 + 32u));
                uint p1_ = (_e3727 + _e3730);
                n_2 = _e3727;
                bool loop_init_37 = true;
                while(true) {
                    if (!loop_init_37) {
                        uint _e3871 = n_2;
                        n_2 = (_e3871 + 1u);
                    }
                    loop_init_37 = false;
                    uint _e3733 = n_2;
                    if ((_e3733 < p1_)) {
                    } else {
                        break;
                    }
                    {
                        uint _e3736 = n_2;
                        uint pb_6 = (CB_PCB + (_e3736 * CB_PCW));
                        vec4 _e3742 = cb_w4_((pb_6 + 24u));
                        if ((dt_6 > _e3742.x)) {
                            float _e3751 = _group_0_binding_4_fs.mod_params[3].z;
                            local_114 = (_e3751 >= ((CB_DET + _e3742.x) - 0.01));
                        } else {
                            local_114 = false;
                        }
                        bool _e3759 = local_114;
                        if (_e3759) {
                            float fu = ((dt_6 - _e3742.x) / CB_FADE);
                            if (!((fu >= 1.0))) {
                                local_115 = (fract((sin((dot(rd_10, vec3(127.1, 311.7, 74.7)) * 1000.0)) * 43758.55)) < fu);
                            } else {
                                local_115 = true;
                            }
                            bool _e3782 = local_115;
                            if (_e3782) {
                                continue;
                            }
                        }
                        vec4 _e3785 = cb_w4_((pb_6 + 4u));
                        vec4 _e3786 = cb_piece_at(pb_6, _e3785, dt_6);
                        float _e3788 = cb_piece_scale(_e3785.w, dt_6);
                        vec3 Cw = (crel_1 + _e3786.xyz);
                        float bnd = (_e3742.w * _e3788);
                        float tc_3 = dot(Cw, rd_10);
                        if (!((tc_3 < -(bnd)))) {
                            float _e3800 = sh_t;
                            local_116 = ((tc_3 - bnd) > _e3800);
                        } else {
                            local_116 = true;
                        }
                        bool _e3803 = local_116;
                        if (!(_e3803)) {
                            local_117 = ((dot(Cw, Cw) - (tc_3 * tc_3)) > (bnd * bnd));
                        } else {
                            local_117 = true;
                        }
                        bool _e3813 = local_117;
                        if (_e3813) {
                            continue;
                        }
                        vec4 _e3816 = cb_w4_((pb_6 + 8u));
                        vec3 _e3817 = cb_w3_(pb_6);
                        vec3 _e3822 = rot_axis(-(Cw), _e3816.xyz, -(_e3786.w));
                        vec3 oo = ((_e3817 + (_e3822 / vec3(_e3788))) - F_4);
                        vec3 _e3830 = rot_axis(rd_10, _e3816.xyz, -(_e3786.w));
                        vec3 dd_3 = (_e3830 / vec3(_e3788));
                        vec3 _e3841 = cb_hit_t(_e3672, vec3(dot(oo, _e3721), dot(oo, _e3718), dot(oo, _e3724)), vec3(dot(dd_3, _e3721), dot(dd_3, _e3718), dot(dd_3, _e3724)), pb_6);
                        if ((_e3841.x > 0.0)) {
                            float _e3848 = sh_t;
                            local_118 = (_e3841.x < _e3848);
                        } else {
                            local_118 = false;
                        }
                        bool _e3851 = local_118;
                        if (_e3851) {
                            int kin_3 = int(_e3841.z);
                            vec4 _e3854 = cb_piece_plane(_e3672, pb_6, kin_3);
                            vec3 nl_3 = _e3854.xyz;
                            sh_t = _e3841.x;
                            vec3 _e3867 = rot_axis((((_e3721 * nl_3.x) + (_e3718 * nl_3.y)) + (_e3724 * nl_3.z)), _e3816.xyz, _e3786.w);
                            sh_n = normalize(_e3867);
                            uint _e3869 = n_2;
                            sh_pc = int(_e3869);
                            sh_kin = kin_3;
                        }
                    }
                }
            }
        }
    }
    int _e3886 = sh_pc;
    if ((_e3886 >= 0)) {
        int _e3890 = sh_pc;
        uint pb_7 = (CB_PCB + (uint(_e3890) * CB_PCW));
        uint _e3897 = cb_u((pb_7 + 31u));
        int i_47 = int(_e3897);
        uint _e3901 = cb_u((pb_7 + 3u));
        int f_24 = int(_e3901);
        uint _e3903 = cb_sp(i_47);
        vec4 _e3906 = cb_w4_((pb_7 + 4u));
        vec4 _e3909 = cb_w4_((pb_7 + 24u));
        vec4 _e3912 = cb_w4_((pb_7 + 8u));
        float _e3913 = cb_hue_of(i_47);
        sh_hue = _e3913;
        int _e3914 = sh_kin;
        sh_brk = float((_e3914 >= 13));
        vec3 _e3919 = cb_h3_(f_24, 508u, _e19);
        float u_27 = clamp((dt_6 / _e3906.w), 0.0, 1.0);
        float _e3933 = gnoise2_(vec2((dt_6 * (2.5 + (6.0 * _e3919.x))), (_e3919.y * 61.0)));
        float _e3944 = gnoise2_(vec2((dt_6 * 17.0), (_e3919.z * 43.0)));
        float flk = clamp(((0.25 + (0.95 * _e3933)) + (0.3 * (_e3944 - 0.5))), 0.0, 1.0);
        float _e3959 = sh_brk;
        sh_glow = (((((0.15 + (1.2 * exp((-(dt_6) * 1.8)))) * (1.0 + (_e3959 * 0.6))) * (1.0 - u_27)) * (1.0 - u_27)) * flk);
        float _e3972 = sh_t;
        float _e3973 = scene_len_4;
        if ((_e3972 < _e3973)) {
            vec3 _e3977 = cb_w3_((_e3903 + 22u));
            vec3 _e3980 = cb_w3_((_e3903 + 25u));
            vec3 _e3983 = cb_w3_((_e3903 + 28u));
            float _e3984 = cb_w(_e3903);
            float _e3987 = cb_w((_e3903 + 1u));
            vec3 F_5 = vec3(_e3984, 0.0, _e3987);
            vec3 _e3990 = cb_w3_(pb_7);
            vec4 _e3991 = cb_piece_at(pb_7, _e3906, dt_6);
            float _e3993 = cb_piece_scale(_e3906.w, dt_6);
            float _e3994 = sh_t;
            vec3 _e4002 = rot_axis((((rd_10 * _e3994) - crel_1) - _e3991.xyz), _e3912.xyz, -(_e3991.w));
            vec3 Xo = ((_e3990 + (_e4002 / vec3(_e3993))) - F_5);
            vec3 ql = vec3(dot(Xo, _e3980), dot(Xo, _e3977), dot(Xo, _e3983));
            vec3 _e4014 = rot_axis(rd_10, _e3912.xyz, -(_e3991.w));
            vec3 dl = vec3(dot(_e4014, _e3980), dot(_e4014, _e3977), dot(_e4014, _e3983));
            bool loop_init_38 = true;
            while(true) {
                if (!loop_init_38) {
                    int _e4045 = kk_2;
                    kk_2 = (_e4045 + 1);
                }
                loop_init_38 = false;
                int _e4025 = kk_2;
                if ((_e4025 < 16)) {
                } else {
                    break;
                }
                {
                    int _e4028 = kk_2;
                    vec4 _e4029 = cb_piece_plane(_e3903, pb_7, _e4028);
                    float dpk = (max(((_e4029.w - dot(_e4029.xyz, ql)) / length(_e4029.xyz)), 0.0) * _e3993);
                    float _e4040 = e1_2;
                    if ((dpk < _e4040)) {
                        float _e4042 = e1_2;
                        e2_2 = _e4042;
                        e1_2 = dpk;
                    } else {
                        float _e4043 = e2_2;
                        e2_2 = min(_e4043, dpk);
                    }
                }
            }
            int _e4048 = sh_kin;
            vec4 _e4049 = cb_piece_plane(_e3903, pb_7, _e4048);
            vec3 nin_1 = normalize(_e4049.xyz);
            float _e4052 = sh_t;
            float ew_2 = max(0.06, ((_e4052 * px_a) * 0.6));
            float _e4070 = gnoise2_(vec2((dot(ql, vec3(0.9, 0.6, 0.7)) * 0.8), (float(i_47) + (dt_6 * 2.0))));
            float glint_1 = (0.5 + ((1.5 * pow(_e4070, 6.0)) * 6.0));
            float _e4079 = e2_2;
            sh_edge = ((exp((-(_e4079) / ew_2)) * min(1.0, ((0.1 / ew_2) * 2.0))) * glint_1);
            dr_1 = refract(dl, nin_1, 0.65789473);
            vec3 _e4094 = dr_1;
            vec3 _e4095 = dr_1;
            if ((dot(_e4094, _e4095) < 1e-6)) {
                dr_1 = reflect(dl, nin_1);
            }
            vec3 _e4100 = dr_1;
            dr_1 = normalize(_e4100);
            bool loop_init_39 = true;
            while(true) {
                if (!loop_init_39) {
                    int _e4126 = kk_3;
                    kk_3 = (_e4126 + 1);
                }
                loop_init_39 = false;
                int _e4108 = kk_3;
                if ((_e4108 < 16)) {
                } else {
                    break;
                }
                {
                    int _e4111 = kk_3;
                    vec4 _e4112 = cb_piece_plane(_e3903, pb_7, _e4111);
                    vec3 _e4114 = dr_1;
                    float dn_5 = dot(_e4112.xyz, _e4114);
                    if ((dn_5 > 1e-6)) {
                        float t_13 = ((_e4112.w - dot(_e4112.xyz, ql)) / dn_5);
                        float _e4123 = tout;
                        if ((t_13 < _e4123)) {
                            tout = t_13;
                            int _e4125 = kk_3;
                            kout_2 = _e4125;
                        }
                    }
                }
            }
            float _e4129 = tout;
            tout = clamp(_e4129, 0.0, 200.0);
            int _e4133 = kout_2;
            vec4 _e4134 = cb_piece_plane(_e3903, pb_7, _e4133);
            vec3 nout = normalize(_e4134.xyz);
            vec3 _e4137 = dr_1;
            vo_1 = refract(_e4137, -(nout), 1.52);
            vec3 _e4142 = vo_1;
            vec3 _e4143 = vo_1;
            if ((dot(_e4142, _e4143) < 1e-6)) {
                vec3 _e4147 = dr_1;
                vo_1 = reflect(_e4147, -(nout));
            }
            vec3 _e4150 = vo_1;
            vec3 von = normalize(_e4150);
            vec3 _e4162 = rot_axis((((_e3980 * von.x) + (_e3977 * von.y)) + (_e3983 * von.z)), _e3912.xyz, _e3991.w);
            float _e4163 = sh_t;
            float _e4166 = dr_1.x;
            float _e4169 = dr_1.y;
            float _e4173 = dr_1.z;
            vec3 _e4178 = rot_axis((((_e3980 * _e4166) + (_e3977 * _e4169)) + (_e3983 * _e4173)), _e3912.xyz, _e3991.w);
            float _e4179 = tout;
            vec3 Xe = ((rd_10 * _e4163) + ((_e4178 * _e4179) * _e3993));
            float _e4183 = scene_len_4;
            bool _e4184 = sky_4;
            float _e4187 = sh_t;
            vec3 behind = (Xe + (_e4162 * clamp(((_e4184 ? 300.0 : _e4183) - _e4187), 3.0, 300.0)));
            vec3 _e4194 = project_rel(behind);
            if ((_e4194.z > 0.0)) {
                vec2 ub_1 = clamp(_e4194.xy, vec2(0.002), vec2(0.998));
                vec4 _e4207 = textureLod(_group_0_binding_0_fs, orbTopDown(vec2(ub_1)), 0.0);
                vec3 _e4209 = srgb_to_linear(_e4207.xyz);
                float _e4218 = depth_at(ub_1);
                bool _e4219 = is_sky(_e4218);
                sh_thru = (_e4219 ? mix(_e4209, night, (dark_1 * _e18)) : (_e4209 * (1.0 - ((0.7 * dark_1) * _e18))));
            } else {
                vec3 _e4223 = cb_env(_e4162, _e126, sun_3, day_3, dark_1, vec3(0.0));
                sh_thru = _e4223;
            }
            float _e4224 = tout;
            sh_path = (_e4224 * _e3993);
            vec3 C0l = (_e3990 - F_5);
            bool loop_init_40 = true;
            while(true) {
                if (!loop_init_40) {
                    int _e4277 = fk_1;
                    fk_1 = (_e4277 + 1);
                }
                loop_init_40 = false;
                int _e4229 = fk_1;
                if ((_e4229 < 2)) {
                } else {
                    break;
                }
                {
                    int _e4233 = fk_1;
                    vec3 _e4236 = cb_h3_(f_24, (777u + uint(_e4233)), _e19);
                    vec3 fn_1 = normalize((_e4236 - vec3(0.5)));
                    float a0_2 = ((dot(ql, fn_1) - dot(vec3(dot(C0l, _e3980), dot(C0l, _e3977), dot(C0l, _e3983)), fn_1)) - (((_e4236.x - 0.5) * _e3909.z) * 0.6));
                    vec3 _e4256 = dr_1;
                    float _e4258 = tout;
                    float a1_4 = (a0_2 + (dot(_e4256, fn_1) * _e4258));
                    float _e4261 = sh_sheet;
                    vec3 _e4262 = dr_1;
                    sh_sheet = (_e4261 + (((a0_2 * a1_4) < 0.0) ? (0.5 * (0.4 + (0.6 * abs(dot(_e4262, fn_1))))) : 0.0));
                }
            }
        }
    }
    float _e4280 = sh_t;
    float _e4281 = scene_len_4;
    if ((_e4280 < _e4281)) {
        float _e4283 = sh_hue;
        vec3 _e4285 = cb_hue((_e4283 + hue_t));
        vec3 _e4287 = sh_n;
        float cosi_1 = max(dot(-(rd_10), _e4287), 0.0);
        float fres_2 = (0.045 + (0.955 * pow((1.0 - cosi_1), 5.0)));
        vec3 _e4299 = sh_n;
        vec3 _e4303 = cb_env(reflect(rd_10, _e4299), _e126, sun_3, day_3, dark_1, (_e4285 * 0.2));
        vec3 _e4304 = sh_n;
        vec3 _e4309 = cb_env(refract(rd_10, _e4304, 0.66), _e126, sun_3, day_3, dark_1, (_e4285 * 0.2));
        vec3 _e4310 = sh_n;
        float facet_1 = (0.6 + (0.8 * fract((sin(dot(_e4310, vec3(12.9, 78.2, 37.7))) * 43758.5))));
        vec3 deep_1 = (_e4285 * _e4285);
        float _e4329 = sh_brk;
        vec3 glw_c = mix(deep_1, mix(_e4285, vec3(1.0), 0.15), (_e4329 * 0.8));
        vec3 _e4333 = sh_n;
        vec3 _e4343 = cb_spectrum(fract((dot(_e4333, vec3(3.1, 1.7, 2.3)) + (dt_6 * 0.2))));
        float _e4346 = sh_thru.x;
        if ((_e4346 >= 0.0)) {
            float _e4349 = sh_path;
            vec3 absorb_1 = exp((((-(_e4349) / 9.0) * (vec3(1.0) - (deep_1 * 0.9))) * 1.6));
            vec3 tint_1 = mix(vec3(1.0), (_e4285 * 1.3), 0.55);
            vec3 _e4368 = sh_thru;
            float _e4381 = sh_glow;
            float _e4392 = sh_glow;
            float _e4401 = sh_sheet;
            float _e4403 = sh_glow;
            vec3 _e4422 = sh_n;
            cc_1 = ((((((((((_e4368 * absorb_1) * tint_1) * (1.0 - fres_2)) * 0.95) + (((_e4309 * deep_1) * facet_1) * 0.12)) + ((((glw_c * _e4381) * 0.6) * facet_1) * absorb_1)) + ((((deep_1 * _e4343) * 0.1) * facet_1) * (0.3 + _e4392))) + (((mix(_e4285, vec3(1.0), 0.6) * _e4401) * (0.04 + (0.25 * _e4403))) * ((0.3 + (0.7 * day_3)) + (0.3 * dark_1)))) + ((_e4303 * fres_2) * 1.3)) + ((sun_c_1 * pow(max(dot(_e4422, normalize((sun_3 - rd_10))), 0.0), 200.0)) * 3.0));
            vec3 _e4434 = cc_1;
            float _e4441 = sh_glow;
            float _e4448 = sh_edge;
            cc_1 = (_e4434 + (((_e4303 * 0.6) + (mix(_e4285, vec3(1.0), 0.6) * (0.12 + (_e4441 * 0.5)))) * _e4448));
        } else {
            float _e4455 = sh_glow;
            vec3 _e4465 = sh_n;
            float _e4481 = sh_glow;
            cc_1 = (((((((_e4309 * deep_1) * facet_1) * 0.5) + (((glw_c * _e4455) * 0.6) * facet_1)) + ((_e4303 * fres_2) * 1.3)) + ((sun_c_1 * pow(max(dot(_e4465, normalize((sun_3 - rd_10))), 0.0), 160.0)) * 3.0)) + ((((deep_1 * _e4343) * 0.12) * facet_1) * _e4481));
            vec3 _e4484 = cc_1;
            float _e4491 = sh_glow;
            float _e4498 = sh_edge;
            cc_1 = (_e4484 + (((_e4303 * 0.5) + (mix(_e4285, vec3(1.0), 0.4) * (0.3 + (_e4491 * 0.5)))) * _e4498));
        }
        float _e4501 = sh_t;
        float haze_4 = (1.0 - exp((-(_e4501) / 3000.0)));
        vec3 _e4508 = cc_1;
        vec3 _e4510 = col;
        col = mix(((_e4508 * _e18) + (_e4510 * (1.0 - _e18))), hazec, (haze_4 * 0.7));
        vec3 _e4518 = add_2;
        add_2 = (_e4518 * 0.1);
        float _e4521 = sh_t;
        scene_len_4 = _e4521;
        sky_4 = false;
    }
    if (det) {
        local_119 = (dt_6 < 10.0);
    } else {
        local_119 = false;
    }
    bool _e4528 = local_119;
    if (_e4528) {
        vec3 fallc = vec3(0.0, (((-4.5 * dt_6) * dt_6) * 0.35), 0.0);
        bool loop_init_41 = true;
        while(true) {
            if (!loop_init_41) {
                int _e4768 = s_6;
                s_6 = (_e4768 + 1);
            }
            loop_init_41 = false;
            int _e4539 = s_6;
            if ((_e4539 < 5)) {
            } else {
                break;
            }
            {
                int _e4542 = s_6;
                float fs = float(_e4542);
                float Rg = ((35.0 + (48.0 * fs)) * (0.25 + ((1.0 - exp((-(dt_6) * (1.6 - (0.15 * fs))))) * (1.1 + (0.3 * fs)))));
                vec3 C_2 = ((heart - vec3(0.0, (60.0 + (10.0 * fs)), 0.0)) + (fallc * (1.0 + (0.2 * fs))));
                float tc_4 = dot(C_2, rd_10);
                float dc2_1 = (dot(C_2, C_2) - (tc_4 * tc_4));
                if ((dc2_1 > (Rg * Rg))) {
                    continue;
                }
                float hq_2 = sqrt(((Rg * Rg) - dc2_1));
                side = 0;
                bool loop_init_42 = true;
                while(true) {
                    if (!loop_init_42) {
                        int _e4765 = side;
                        side = (_e4765 + 1);
                    }
                    loop_init_42 = false;
                    int _e4590 = side;
                    if ((_e4590 < 2)) {
                    } else {
                        break;
                    }
                    {
                        int _e4594 = side;
                        float th_1 = (tc_4 + ((_e4594 == 1) ? hq_2 : -(hq_2)));
                        if (!((th_1 < 0.0))) {
                            float _e4604 = scene_len_4;
                            local_120 = (th_1 > _e4604);
                        } else {
                            local_120 = true;
                        }
                        bool _e4607 = local_120;
                        if (_e4607) {
                            continue;
                        }
                        vec3 Q = ((rd_10 * th_1) - C_2);
                        vec3 v_11 = (Q / vec3(Rg));
                        int _e4620 = s_6;
                        float lon = (atan(v_11.z, v_11.x) + ((dt_6 * (0.1 + (0.05 * fs))) * (((_e4620 % 2) == 0) ? 1.0 : -1.0)));
                        float lat_2 = asin(clamp(v_11.y, -1.0, 1.0));
                        float ncell = (55.0 + (14.0 * fs));
                        vec2 g2_ = vec2(((lon * ncell) / TAU), (((lat_2 * ncell) / TAU) * 2.0));
                        vec2 cid = floor(g2_);
                        int _e4651 = s_6;
                        uvec3 _e4658 = pcg3d(uvec3(uvec2(ivec2(cid)), (uint(_e4651) + (uint(_e19) * 7u))));
                        vec3 hv_5 = (vec3(_e4658) * 2.3283064e-10);
                        if ((hv_5.z > 0.3)) {
                            continue;
                        }
                        vec2 star_1 = ((cid + vec2(0.2, 0.2)) + (hv_5.xy * 0.6));
                        vec2 dd_4 = ((g2_ - star_1) * vec2((((Rg * cos(lat_2)) * TAU) / ncell), (((Rg * TAU) / ncell) * 0.5)));
                        float w_17 = max(0.25, ((th_1 * px_a) * 0.7));
                        float tw = pow((0.5 + (0.5 * sin(((_e11 * (9.0 + (14.0 * hv_5.x))) + (hv_5.y * 40.0))))), 3.0);
                        float lum = ((exp((-(dot(dd_4, dd_4)) / (w_17 * w_17))) * min(1.0, (0.25 / w_17))) * (0.2 + ((3.0 * tw) * tw)));
                        float dens_2 = ((smoothstep(-1.0, -0.3, (v_11.y + ((0.25 * dt_6) / 3.0))) * exp((-(dt_6) / (2.5 + (0.4 * fs))))) * smoothstep(0.0, 0.2, dt_6));
                        vec3 _e4745 = add_2;
                        vec3 _e4753 = cb_spectrum(fract(((hv_5.x * 3.7) + (dt_6 * 0.3))));
                        add_2 = (_e4745 + (((((_e4753 * mix(1.0, 0.4, hv_5.y)) * lum) * dens_2) * 2.4) * _e18));
                    }
                }
            }
        }
    }
    if (det) {
        local_121 = (dt_6 < 6.0);
    } else {
        local_121 = false;
    }
    bool _e4776 = local_121;
    if (_e4776) {
        float Rs_1 = (40.0 + (260.0 * (1.0 - exp((-(dt_6) * 1.4)))));
        float tcs_1 = dot(heart, rd_10);
        vec3 ps = ((rd_10 * max(tcs_1, 0.0)) - heart);
        float dcs_1 = length(ps);
        float wpx = max((6.0 + (10.0 * dt_6)), (max(tcs_1, 1.0) * 0.002));
        float limb = exp(-(pow(((dcs_1 - Rs_1) / wpx), 2.0)));
        vec3 _e4808 = add_2;
        vec3 _e4820 = cb_spectrum(clamp((((dcs_1 - Rs_1) / (wpx * 2.0)) + 0.5), 0.0, 1.0));
        float _e4831 = scene_len_4;
        bool _e4832 = sky_4;
        bool _e4833 = cloud_1;
        float _e4834 = cb_occ(tcs_1, _e4831, _e4832, _e4833);
        add_2 = (_e4808 + (((((mix(vec3(0.8, 0.85, 1.0), _e4820, 0.15) * limb) * exp((-(dt_6) * 2.5))) * 0.18) * _e4834) * _e18));
        float ball = ((exp((-(dcs_1) / (30.0 + (40.0 * dt_6)))) * exp((-(dt_6) * 2.2))) * 3.0);
        vec3 _e4852 = add_2;
        vec3 _e4861 = cb_hue(((hue_t + (dcs_1 * 0.006)) + (dt_6 * 0.4)));
        float _e4876 = scene_len_4;
        bool _e4877 = sky_4;
        bool _e4878 = cloud_1;
        float _e4879 = cb_occ((tcs_1 - 30.0), _e4876, _e4877, _e4878);
        add_2 = (_e4852 + (((mix(vec3(1.0), _e4861, (0.25 + (0.5 * clamp((dcs_1 / (40.0 + (60.0 * dt_6))), 0.0, 1.0)))) * ball) * _e4879) * _e18));
    }
    if (det) {
        local_122 = (dt_6 > 1.0);
    } else {
        local_122 = false;
    }
    bool _e4888 = local_122;
    if (_e4888) {
        local_123 = (_e11 < CB_LATE);
    } else {
        local_123 = false;
    }
    bool _e4894 = local_123;
    if (_e4894) {
        float mk = ((smoothstep(1.0, 5.0, dt_6) * (1.0 - smoothstep(31.0, CB_LATE, _e11))) * _e18);
        bool loop_init_43 = true;
        while(true) {
            if (!loop_init_43) {
                int _e5070 = l_2;
                l_2 = (_e5070 + 1);
            }
            loop_init_43 = false;
            int _e4907 = l_2;
            if ((_e4907 < 5)) {
            } else {
                break;
            }
            {
                int _e4912 = l_2;
                float ph_4 = fract(((_e11 * 0.03) + (float(_e4912) * 0.2)));
                float y_4 = (-28.0 + (ph_4 * 80.0));
                float t_14 = (((_e16.y + y_4) - cam_6.y) / rd_10.y);
                if (!((t_14 <= 0.0))) {
                    float _e4933 = scene_len_4;
                    local_124 = (t_14 > _e4933);
                } else {
                    local_124 = true;
                }
                bool _e4936 = local_124;
                if (_e4936) {
                    continue;
                }
                vec2 Q_1 = ((cam_6 + (rd_10 * t_14)) - _e16).xz;
                float rq_2 = length(Q_1);
                if ((rq_2 > 125.0)) {
                    continue;
                }
                int _e4947 = l_2;
                int _e4951 = l_2;
                vec2 g_7 = ((Q_1 / vec2(6.0)) + vec2((float(_e4947) * 13.1), (float(_e4951) * 7.7)));
                vec2 cid_1 = floor(g_7);
                int _e4960 = l_2;
                uvec3 _e4969 = pcg3d(uvec3(uvec2(ivec2(cid_1)), ((uint(_e4960) + (uint(_e19) * 5u)) + 900u)));
                vec3 hv_6 = (vec3(_e4969) * 2.3283064e-10);
                if ((hv_6.z > 0.16)) {
                    continue;
                }
                vec2 star_2 = (((cid_1 + vec2(0.2)) + (hv_6.xy * 0.6)) + (0.12 * vec2(sin(((_e11 * 0.4) + (hv_6.x * 20.0))), cos(((_e11 * 0.33) + (hv_6.y * 17.0))))));
                vec2 dd_5 = ((g_7 - star_2) * 6.0);
                float w_18 = max(0.12, ((t_14 * px_a) * 0.8));
                float tw_1 = (0.55 + (0.45 * sin(((_e11 * (0.8 + (1.6 * hv_6.x))) + (hv_6.y * 30.0)))));
                float lum_1 = ((exp((-(dot(dd_5, dd_5)) / (w_18 * w_18))) * min(1.0, (0.18 / w_18))) * tw_1);
                float _e5039 = gnoise2_(((Q_1 * 0.02) + vec2(_e19)));
                float edge_4 = smoothstep(125.0, 50.0, (rq_2 + (25.0 * (_e5039 - 0.5))));
                vec3 _e5048 = add_2;
                int _e5050 = l_2;
                vec3 _e5055 = cb_hue((hv_6.x + (float(_e5050) * 0.13)));
                add_2 = (_e5048 + (((((mix(_e5055, vec3(1.0), 0.35) * lum_1) * sin((ph_4 * 3.1415927))) * edge_4) * mk) * 3.0));
            }
        }
    }
    if ((_e133.z > 0.0)) {
        vec2 dd_6 = ((uv_4 - _e133.xy) * vec2(aspect, 1.0));
        float dl_1 = length(dd_6);
        float l_3 = ((((res * res) * 0.4) * (1.0 - breath)) + (det ? (exp((-(dt_6) * 1.2)) * 1.5) : 0.0));
        vec3 _e5097 = add_2;
        vec3 _e5102 = cb_hue(hue_t);
        add_2 = (_e5097 + ((((mix(vec3(0.9, 0.8, 1.0), _e5102, 0.4) * l_3) / vec3((1.0 + ((dl_1 * dl_1) * 300.0)))) * 0.3) * _e18));
    }
    vec3 _e5117 = add_2;
    add_2 = (_e5117 + ((((mix(vec3(1.0), vec3(1.0, 0.85, 1.1), 0.5) * flash) * flash) * 0.5) * _e18));
    vec3 _e5132 = col;
    vec3 _e5133 = add_2;
    outc = ((_e5132 + _e5133) * (1.0 - ((breath * 0.35) * _e18)));
    float vg = length(((uv_4 - vec2(0.5)) * vec2(aspect, 1.0)));
    vec3 _e5149 = outc;
    outc = (_e5149 * (1.0 - ((smoothstep(0.3, 1.0, vg) * (0.2 + (0.3 * dark_1))) * _e18)));
    vec3 _e5162 = outc;
    float _e5165 = luminance((_e5162 * 0.9));
    float lum_o = max(_e5165, 1e-5);
    vec3 _e5168 = outc;
    vec3 _e5172 = aces(vec3(lum_o));
    vec3 hue = ((_e5168 * 0.9) * (_e5172.x / lum_o));
    vec3 _e5176 = outc;
    vec3 _e5179 = aces((_e5176 * 0.9));
    outc = mix(_e5179, (hue / vec3(max(1.0, max(hue.x, max(hue.y, hue.z))))), 0.45);
    vec3 _e5191 = outc;
    vec3 _e5192 = linear_to_srgb(_e5191);
    float _e5193 = capture();
    if ((_e5193 > 2.5)) {
        vec2 sp_1 = floor(in_1.position.xy);
        float chk = fract(((sp_1.x + sp_1.y) * 0.5));
        float ycc_y = ((_e5192.y * 0.5) + ((_e5192.x + _e5192.z) * 0.25));
        float ycc_co = (_e5192.x - _e5192.z);
        float ycc_cg = (_e5192.y - ((_e5192.x + _e5192.z) * 0.5));
        return vec4(ycc_y, ((((chk < 0.25) ? ycc_co : ycc_cg) * 0.5) + 0.5), 0.0, 1.0);
    }
    return vec4(_e5192, 1.0);
}

void main() {
    StageIn in_ = StageIn(vec4(_vs2fs_location0 * _group_0_binding_4_fs.resolution.xy, gl_FragCoord.zw), _vs2fs_location0);
    uint _e2 = md_len_read();
    md_len_v = _e2;
    vec4 _e3 = crystal_bloom(in_);
    _fs2p_location0 = _e3;
    return;
}

