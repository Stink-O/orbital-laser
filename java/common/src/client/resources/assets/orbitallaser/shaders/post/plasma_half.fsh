#version 330
// Hand-written (no WGSL source): the Plasma. Its words are PsTable's, its numbers PsGeo's: keep them in step.
#extension GL_ARB_separate_shader_objects : require
// Which program this is: 0 the whole pass (QUALITY FULL); QUALITY FAST draws the smoke and the dust alone at half the width and height
// (1, plasma_half.fsh), then the rest at full size with those laid over it (2, plasma_join.fsh). The other two files are this one with
// another number here, written by tools/plasma_stages.py: edit this one, then run it (PlasmaStagesTest fails while they differ).
#define STAGE 1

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
    vec4 mod_params[4];     // [0] target xyz, strike clock; [1] block x+0.5, z+0.5, wing angle, laser index; [2] seed, 1, 0, block y
    vec4 camera_rest;
    mat4x4 previous_view;
    mat4x4 previous_projection;
    vec4 previous_camera_position;
};

uniform sampler2D _group_0_binding_0_fs;
uniform sampler2D _group_0_binding_1_fs;
layout(std140) uniform Frame_block_0Fragment { Frame frame; };
uniform usampler2D _group_0_binding_5_fs;
layout(location = 0) in vec2 _vs2fs_location0;
layout(location = 0) out vec4 _fs2p_location0; // (STAGE 1: the smoke's light, and how much of what is behind it comes through)
#if STAGE == 1
layout(location = 1) out vec4 _fs2p_location1; // (how far its ray went; how much of the glows and of the lightning come through)
#endif
#if STAGE == 2
uniform sampler2D _group_0_binding_6_fs;
uniform sampler2D _group_0_binding_7_fs;
#endif

const float HIT = 2.5, LOCK = 11.0, UP = 13.0, REVEAL = UP + 4.0, DISCHARGE = .35, END = 32.0, CRATER_R = 44.0, STEP = .05;
const int COUNT = 0, PATH = 16, BEAM = 8, CENTRE = 1, LOCKED = 4, TERRAIN = 6, GROUND = 1024, GRID = 81, HEAT = 8192, HEAT_N = 160, BOLTS = HEAT + HEAT_N * HEAT_N, GROUP = 12, CHUNKS = BOLTS + 4 + 12 * GROUP, CHUNK = 36; // (PsBolts has the layout)
const int CROWN = 36864, CROWN_N = 160, CROWN_H = 64, CROWN_BASE = 10, COARSE = CROWN + CROWN_N * CROWN_N * CROWN_H / 32;

// The pointer's pulses, on the charge's own beats (the sound's: pulse23.py times(); keep the two in step).
const int BEATS_N = 13;
const float BEATS[BEATS_N] = float[](0.0, .4426, .8122, 1.1209, 1.3786, 1.5937, 1.7734, 1.9234, 2.0487, 2.1533, 2.2406, 2.3253, 2.41);

uint word(int i) { return texelFetch(_group_0_binding_5_fs, ivec2(i & 4095, i >> 12), 0).x; }
float f(int i) { return uintBitsToFloat(word(i)); }
bool whole() { ivec2 s = textureSize(_group_0_binding_5_fs, 0); return s.y * 4096 > COARSE; }

vec3 offset(vec2 ndc, float depth) {
    vec4 p = frame.inverse_projection * vec4(ndc, depth, 1.0);
    return (frame.inverse_view * vec4(p.xyz / p.w, 1.0)).xyz;
}
vec3 lin(vec3 c) { return mix(pow((c + 0.055) / 1.055, vec3(2.4)), c / 12.92, lessThanEqual(c, vec3(0.04045))); }
vec3 gam(vec3 c) { return mix(1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, c * 12.92, lessThanEqual(c, vec3(0.0031308))); }

float h1(float n) { return fract(sin(n * 127.1) * 43758.5453); }
float h2(vec2 p) { vec3 a = fract(vec3(p.xyx) * .1031); a += dot(a, a.yzx + 33.33); return fract((a.x + a.y) * a.z); }
float h3(vec3 p) { p = fract(p * .1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
float n2(vec2 p) {
    vec2 i = floor(p), u = fract(p);
    u = u * u * (3.0 - 2.0 * u);
    return mix(mix(h2(i), h2(i + vec2(1, 0)), u.x), mix(h2(i + vec2(0, 1)), h2(i + vec2(1, 1)), u.x), u.y);
}
float n3(vec3 p) {
    vec3 i = floor(p), u = fract(p);
    u = u * u * (3.0 - 2.0 * u);
    return mix(mix(mix(h3(i), h3(i + vec3(1, 0, 0)), u.x), mix(h3(i + vec3(0, 1, 0)), h3(i + vec3(1, 1, 0)), u.x), u.y),
               mix(mix(h3(i + vec3(0, 0, 1)), h3(i + vec3(1, 0, 1)), u.x), mix(h3(i + vec3(0, 1, 1)), h3(i + vec3(1, 1, 1)), u.x), u.y), u.z);
}
float ramp(float a, float b, float x) { return smoothstep(a, b, x); }
// Noise in octaves, each turned off the last's grid so no lines show.
float fbm(vec3 p, int oct) {
    const mat3 m = mat3(0.0, .80, .60, -.80, .36, -.48, -.60, -.48, .64) * 2.03;
    float s = 0.0, a = .5, w = 0.0;
    for (int i = 0; i < oct; i++) { s += a * n3(p); w += a; p = m * p; a *= .5; }
    return s / w;
}
// The land's height over the target at xz (GROUND's words, PsGeo.ground's way).
float gnd(vec2 xz) {
    vec2 g = clamp(xz / 4.0 + float(GRID / 2), vec2(0), vec2(float(GRID) - 1.001)), a = fract(g);
    ivec2 i = ivec2(g);
    int at = GROUND + i.y * GRID + i.x;
    return mix(mix(f(at), f(at + 1), a.x), mix(f(at + GRID), f(at + GRID + 1), a.x), a.y);
}
// Where the beam's foot was at strike time s (the path's samples), and whether it had got there.
vec4 footAt(float s) {
    float n = f(COUNT), u = clamp((s - HIT) / STEP, 0.0, max(n - 1.0, 0.0));
    int i = int(u), j = min(i + 1, int(max(n - 1.0, 0.0)));
    vec3 a = vec3(f(PATH + 3 * i), f(PATH + 3 * i + 1), f(PATH + 3 * i + 2)), b = vec3(f(PATH + 3 * j), f(PATH + 3 * j + 1), f(PATH + 3 * j + 2));
    return vec4(mix(a, b, fract(u)), step(.5, n) * step((s - HIT) / STEP, n + .5));
}
// The dust a blow at X throws out along the ground, `age` seconds on: a ragged wall rolling out and slowing, its reach `big`.
// Returns the light it gives the eye and how much it lets through.
vec4 dust(vec3 o, vec3 d, float dist, vec3 X, float age, float big, float strength, float jitter, vec3 amb, vec3 B, float power) {
    float R = big * (1.0 - exp(-age * 1.5)), w = 2.0 + big * .05 + age * 1.6, h = 1.1 + big * .028 * (1.0 - exp(-age * 1.2));
    float life = strength * exp(-age / (.45 + big * .011)) * ramp(0.0, .08, age);
    if (life < .01) return vec4(0, 0, 0, 1);
    float Rb = R + 2.2 * w;
    vec2 oc = o.xz - X.xz;
    float a2 = dot(d.xz, d.xz), b2 = dot(oc, d.xz), c2 = dot(oc, oc) - Rb * Rb, disc = b2 * b2 - a2 * c2;
    if (disc <= 0.0 || a2 < 1e-8) return vec4(0, 0, 0, 1);
    float sq = sqrt(disc), t0 = (-b2 - sq) / a2, t1 = (-b2 + sq) / a2;
    float top = X.y + 4.0 * h + 6.0, bot = X.y - 10.0, iy = 1.0 / (abs(d.y) < 1e-5 ? 1e-5 : d.y);
    float ya = (bot - o.y) * iy, yb = (top - o.y) * iy;
    t0 = max(max(t0, min(ya, yb)), 0.0);
    t1 = min(min(t1, max(ya, yb)), dist);
    if (t0 >= t1) return vec4(0, 0, 0, 1);
    const int N = 10;
    float ds = (t1 - t0) / float(N), tr = 1.0;
    vec3 sum = vec3(0);
    for (int i = 0; i < N && tr > .03; i++) {
        vec3 q = o + d * (t0 + ds * (float(i) + jitter));
        vec2 v = q.xz - X.xz;
        float r = length(v);
        vec2 dir = v / max(r, .01);
        float Rr = R * (1.0 + .16 * (n3(vec3(dir * 2.6, age * .25 + X.x * .01)) - .5));
        float g = gnd(q.xz), hy = q.y - g;
        float wall = exp(-pow((r - Rr) / w, 2.0)) + .10 * ramp(Rr, Rr * .35, r) * ramp(0.0, .6, age);
        float vert = exp(-max(hy, 0.0) / h) * ramp(-3.0, .3, hy);
        float den = wall * vert;
        if (den < .01) continue;
        float nz = fbm(vec3(q.x, q.y * 1.6 - age * 3.0, q.z) * .16 + vec3(X.x * .05, 0, X.z * .05), 3);
        den *= ramp(.30, .70, nz) * life * .55;
        float ab = 1.0 - exp(-den * ds);
        float Db = length(q.xz - B.xz);
        vec3 lit = amb * (.7 + .5 * clamp(hy / (3.0 * h), 0.0, 1.0)) + vec3(.40, .52, 1.0) * power * 7.0 / (Db + 22.0) + vec3(2.0, .7, .2) * exp(-age * 3.5) * exp(-r / 14.0);
        sum += tr * ab * lit;
        tr *= 1.0 - ab;
    }
    return vec4(sum, tr);
}

// What something at heat h (0 cold to 1 white hot) gives off.
// How hard the pointer is pulsing at t: a kick on each beat, harder toward the hit, let go before the next.
float beat(float t) {
    float k = 0.0;
    for (int i = 0; i < BEATS_N; i++) {
        float a = t - BEATS[i], gap = (i + 1 < BEATS_N ? BEATS[i + 1] : HIT) - BEATS[i];
        if (a >= 0.0) k = max(k, ramp(-.004, .014, a) * exp(-a / (.24 * gap + .018)) * (.8 + .2 * BEATS[i] / HIT));
    }
    return k;
}
vec3 hot(float h) {
    h = max(h, 0.0);
    return vec3(3.2 * h * h + .5 * h, 1.5 * h * h * h + .05 * h, .75 * h * h * h * h * h);
}

// The land under (x, z): how near the beam came (blocks) and how long ago (seconds), eased between its cells.
vec2 passed(vec2 p, float t) {
    vec2 g = clamp(p / 2.0 + float(HEAT_N / 2) - .5, vec2(0), vec2(float(HEAT_N) - 1.01)), a = fract(g);
    ivec2 i = ivec2(g);
    float d = 0.0, w = 0.0, s = 0.0;
    for (int k = 0; k < 4; k++) {
        ivec2 c = i + ivec2(k & 1, k >> 1);
        uint v = word(HEAT + c.y * HEAT_N + c.x);
        float q = ((k & 1) == 1 ? a.x : 1.0 - a.x) * (k > 1 ? a.y : 1.0 - a.y);
        d += q * min(float(v >> 16) / 1024.0, 40.0);
        if ((v & 0xffffu) != 0u) { s += q * float(v & 0xffffu) / 1000.0; w += q; }
    }
    return vec2(d, t - HIT - s / max(w, 1e-4));
}

bool solid(ivec3 c) {
    if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(CROWN_N, CROWN_H, CROWN_N)))) return false;
    int at = (c.y * CROWN_N + c.z) * CROWN_N + c.x;
    return (word(CROWN + (at >> 5)) >> uint(at & 31) & 1u) != 0u;
}
bool some(ivec3 c) {
    if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(CROWN_N / 4, CROWN_H / 4, CROWN_N / 4)))) return false;
    int at = (c.y * (CROWN_N / 4) + c.z) * (CROWN_N / 4) + c.x;
    return (word(COARSE + (at >> 5)) >> uint(at & 31) & 1u) != 0u;
}

// How far up the splash has come: it builds as the beam stops and grows (from LOCK + .6, its crater carved first), quicker as it gathers, whole just after UP (the real blocks go in from UP + 2.3). With no land to change it falls back again.
float risen(float t, bool land) {
    float u = clamp((t - LOCK - .6) / (UP + .15 - LOCK - .6), 0.0, 1.0), s = pow(u, 1.3);
    if (!land) { float q = clamp((t - UP - 1.5) / 1.7, 0.0, 1.0); s *= 1.0 - q * q; }
    return s;
}
// When the block c of the crown is there: low blocks first, each spike on its own time, a little out of order.
float due(ivec3 c) {
    vec2 xz = vec2(c.xz - CROWN_N / 2) + .5;
    return clamp(float(c.y) / float(CROWN_H) * .62 + .18 * n3(vec3(xz * .09, 5.0)) + .12 * h3(vec3(c)) + .08 * clamp(length(xz) / 60.0, 0.0, 1.0), 0.0, 1.0);
}
bool there(ivec3 c, float s) { return s >= 1.0 || due(c) < s; }

// How hot the crown is at height y over its ground: it freezes from its tips down, its foot last: still orange low down when the discharge
// shows it, dark within seven seconds more.
float crownHeat(vec3 p, float t) {
    float front = 66.0 - 54.0 * ramp(UP + .8, REVEAL, t) - 28.0 * ramp(REVEAL, REVEAL + 7.0, t);
    float h = clamp((front - p.y + 9.0 * (n3(p * .16) - .5)) / 20.0, 0.0, 1.0);
    h *= mix(1.0, .78, ramp(UP, UP + 2.0, t));
    float seam = 1.0 - smoothstep(.0, .12, abs(n3(p * vec3(.33, .12, .33) + 7.0) - .5));
    return max(h, seam * .55 * exp(-max(p.y, 0.0) / 12.0) * (1.0 - ramp(UP + 6.0, END - 2.0, t)));
}

// ---- the crater's smoke and the plume out of it: one mass, marched as the Payload's column is ------------------------------------
// A body (an ellipsoid over the beam's foot, then the crater; the discharge blows it out into a ring that rises and spreads overhead; the
// plume a column out of it, its foot lifting off after the discharge) bulged in lumps on lumps (big domes, middling ones on them, a fine
// fray at the edge), crisp in places and loose in others. Lit from inside by the arcs, the discharge and the still-hot floor and spikes.
vec3 smO;
float smReach, smRoof, smM, smRr, smYr, smWr, smWy, smPush, smRise, smHt, smLift, smWide, smUp, smT, smSig, smK, smAs, smLob;
vec2 smT1, smT2; // (where it was heaped up a moment ago, and before that, from smO: it is left lying along the beam's way, not carried with it)
float smTail = 0.0;
bool smCol;
vec4 smL[6];
int smN;
const vec2 WIND = vec2(.75, .45);
const mat3 ROT0 = mat3(-0.0014, 0.9977, -0.0674, -0.2224, -0.0660, -0.9727, -0.9750, 0.0136, 0.2220);
const mat3 ROT1 = mat3(-0.6616, 0.1124, 0.7414, -0.4826, -0.8205, -0.3063, 0.5739, -0.5605, 0.5971);
const mat3 ROT2 = mat3(-0.9891, -0.1223, 0.0816, 0.0968, -0.9594, -0.2651, 0.1107, -0.2543, 0.9608);
// The discharge's light `a` seconds into it (PsBolts.discharge).
float discharge(float a) {
    if (a < 0.0 || a >= DISCHARGE) return 0.0;
    float s = exp(-a / .05) + (a > .10 ? .85 * exp(-(a - .10) / .05) : 0.0) + (a > .19 ? .7 * exp(-(a - .19) / .06) : 0.0);
    return 1.25 * s * (1.0 - smoothstep(DISCHARGE - .08, DISCHARGE, a));
}
float smin_(float a, float b, float k) { float h = clamp(.5 + .5 * (b - a) / k, 0.0, 1.0); return mix(b, a, h) - k * h * (1.0 - h); }
// Round lumps packed in cells: how far up one the point is (0 between them).
float dome(vec3 p) {
    vec3 b = floor(p - .5);
    float hm = 0.0;
    for (int c = 0; c < 8; c++) {
        vec3 cell = b + vec3(c & 1, (c >> 1) & 1, c >> 2);
        float h = h3(cell * .713 + 17.1);
        vec3 e = cell + fract(h * vec3(13.71, 71.37, 157.13)) * .7 + .15 - p;
        float sz = .7 + .55 * fract(h * 311.7);
        hm = max(hm, sz * sqrt(clamp(1.0 - dot(e, e) * 1.7 / (sz * sz), 0.0, 1.0)));
    }
    return hm;
}
// The thrown-off ring's shape over the place xz (from smO), for smBase at any height there: worked out once a step, and its sines from the
// place itself by the multiple-angle rules, so no atan and no sin (it is the smoke's dearest part, a hundred times a pixel).
// (it is no even hoop: blown downwind, fat on some sides and thin to nothing on others, some sides risen far ahead of the rest, its
// billows heaped on top and leaning out or in, so its edge against the sky is uneven all round)
vec2 smPhB, smPhC; // (cos and sin of its two slow turnings, worked out once a pixel)
float smRx, smRa, smYa, smWrq, smWyq, smG3;
const vec2 PH1 = vec2(cos(2.1), sin(2.1)), PH2 = vec2(cos(5.3), sin(5.3)), PH4 = vec2(cos(.4), sin(.4)), PH5 = vec2(cos(3.9), sin(3.9));
void smRing(vec2 at) {
    smLob = .5;
    if (smM <= 0.0) return;
    vec2 xz = at - WIND * smAs * 14.0;
    smRx = length(xz);
    vec2 a1 = xz.yx / max(smRx, 1e-4), a2 = vec2(2.0 * a1.x * a1.y, a1.y * a1.y - a1.x * a1.x); // (sin, cos of the angle, of twice it ...)
    vec2 a3 = vec2(a1.x * a2.y + a1.y * a2.x, a1.y * a2.y - a1.x * a2.x), a4 = vec2(2.0 * a2.x * a2.y, a2.y * a2.y - a2.x * a2.x);
    vec2 a5 = vec2(a2.x * a3.y + a2.y * a3.x, a2.y * a3.y - a2.x * a3.x), a7 = vec2(a3.x * a4.y + a3.y * a4.x, a3.y * a4.y - a3.x * a4.x);
    float g1 = .5 + .32 * dot(a1, PH1) + .18 * dot(a2, PH2);
    float g2 = .5 + .3 * dot(a3, smPhB) + .2 * dot(a4, PH4);
    float g3 = .5 + .28 * dot(a5, PH5) + .22 * dot(a7, smPhC);
    float lob = clamp(g1 * .55 + g2 * .3 + g3 * .15, 0.0, 1.0);
    smLob = lob; smG3 = g3;
    smRa = smRr * (1.0 + smAs * (.36 * (g2 - .5) + .16 * (g3 - .5)));
    smYa = smYr + smAs * (58.0 * (g1 - .5) + 26.0 * (g3 - .5)); // (tipped: one side well up, and lobes risen on it)
    smWrq = smWr * mix(1.0, mix(.22, 1.55, lob), smAs);
    smWyq = smWy * mix(1.0, mix(.3, 1.8, lob), smAs);
}
// Its body without the lumps at q (from smO), over the place smRing was last asked for: blocks outside it, below 0 inside.
float smBase(vec3 q) {
    float r = length(q.xz), y = q.y;
    if (smTail > .5) {
        vec2 ab = smT1, bc = smT2 - smT1, p = q.xz - smT1;
        float k1 = clamp(dot(q.xz, ab) / max(dot(ab, ab), 1e-2), 0.0, 1.0), k2 = clamp(dot(p, bc) / max(dot(bc, bc), 1e-2), 0.0, 1.0);
        r = min(length(q.xz - ab * k1) * (1.0 + .2 * k1), length(p - bc * k2) * (1.2 + .8 * k2)); // (sinking and thinning further back)
    }
    float d = (length(vec2(r / smReach, y / (y > 0.0 ? smRoof : 24.0))) - 1.0) * min(smReach, smRoof);
    if (smM > 0.0) {
        float yu = y - smYa;
        float wy = smWyq * (yu > 0.0 ? 1.0 + smAs * (.4 + 1.8 * smG3 * smG3 * smLob) : 1.0 - .35 * smAs); // (heaped on top in towers of its own heights, flatter under)
        float ra = smRa + yu * smAs * .7 * (smG3 - .45);         // (leaning out or in)
        d = mix(d, (length(vec2((smRx - ra) / smWrq, yu / wy)) - 1.0) * min(smWrq, wy), smM);
    }
    if (smCol) {
        float yy = max(y, 0.0);
        vec2 xz = q.xz - WIND * yy * .22;
        float wide = smWide + .26 * yy, cap = exp(-pow((y - smHt * .82) / (smHt * .16 + 4.0), 2.0));
        wide *= 1.0 + 1.1 * cap * ramp(1.0, 6.0, smUp);
        d = smin_(d, max(length(xz) - wide, max(smLift - y, y - smHt)), 12.0);
    }
    return d;
}
// With its lumps: .x the surface, .y how far up a lump (0 in a crease), .z how soft its edge is there (blocks), .w the fray.
vec4 smSdf(vec3 q, float d0) {
    float r = length(q.xz);
    vec3 n = q;
    n.xz -= q.xz / max(r, 1.0) * smPush; // (the lumps carried out with the blast, and up)
    n.xz += smO.xz; // (its lumps stand where they are: the bank grows over new land and thins behind, it does not slide)
    n.y -= smRise + smT * 1.3;
    float w = n3(ROT1 * n / 38.0 + vec3(0, -.03 * smT, 0)), w2 = n3(ROT2 * n / 17.0 + vec3(9.2, -.06 * smT, 4.4));
    float b1 = dome(ROT0 * n / 15.0 + vec3(3.1, 0, 7.7) + .3 * (w2 - .5));
    float bA = mix(1.0, mix(.45, 1.7, smLob), smAs); // (thrown off: big billows on its fat sides, small ones on its thin)
    float b2 = dome(ROT1 * n / 6.0 + vec3(0, -.13 * smT, 1.3));
    float d = d0 - (15.0 * bA * (b1 - .45) + 5.5 * (b2 - .45) + 14.0 * mix(1.0, 1.3, smAs) * (w - .5) + 6.0 * (w2 - .5)) * smK; // (smK: smaller lumps on a small bank)
    float ew = smoothstep(.6, .82, w2), fray = .5;
    if (d < 6.0 && d > -1.8 - mix(.9, 3.5, ew)) { // (deeper in than its edge is soft they change nothing)
        float b3 = dome(ROT2 * n / 2.6 + vec3(1.7, -.3 * smT, -2.1));
        d -= 1.8 * (b3 - .45);
        fray = n3(ROT0 * n / 1.2 + vec3(5.0, 1.0, -.8 * smT));
        d -= 1.6 * (fray - .5) * (.25 + .75 * ew);
    }
    return vec4(d, b1 * (.45 + .55 * b2), mix(.9, 3.5, ew), fray);
}
// How much of the crown is round w (from the crater's middle): its 4x4x4 cells eased between, so its spikes are soft shapes.
float crownOcc(vec3 w) {
    vec3 g = (w + vec3(float(CROWN_N / 2) + .5, float(CROWN_BASE), float(CROWN_N / 2) + .5)) / 4.0 - .5;
    ivec3 i = ivec3(floor(g));
    vec3 a = g - vec3(i);
    float s = 0.0;
    for (int k = 0; k < 8; k++) {
        ivec3 e = ivec3(k & 1, (k >> 1) & 1, k >> 2);
        if (some(i + e)) s += mix(1.0 - a.x, a.x, float(e.x)) * mix(1.0 - a.y, a.y, float(e.y)) * mix(1.0 - a.z, a.z, float(e.z));
    }
    return s;
}

// ---- what plays round the beam -------------------------------------------------------------------------------------------------
// Every piece is a real point (or a jagged line) in the air round the beam, found by its distance from the ray, so it has depth and
// parallax from any side. Only the pieces in the slices of height the ray passes near the beam are looked at.
// The ray's nearest pass to the segment p (tail) to q (head): how far off, how far along the ray, where on it (0 tail, 1 head).
vec3 nearSeg(vec3 o, vec3 d, vec3 p, vec3 q) {
    vec3 s = q - p, r = o - p;
    float ss = max(dot(s, s), 1e-4), ds = dot(d, s), rs = dot(r, s), rd = dot(r, d);
    float k = clamp((rs - rd * ds) / max(ss - ds * ds, 1e-3), 0.0, 1.0);
    float z = max(0.0, dot(p + s * k - o, d));
    return vec3(length(o + d * z - p - s * k), z, k);
}
float cross_ = 0.0; // (how much of the beam what passes in front of it covers)

// ---- what goes round the beam: clouds of thin glowing gas torn off it, each with its own sparks ------------------------------------------------------------------------------------------------
const float WILD = 1.4; // (how far they are thrown, and how many)
// What a light at `s` along the ray gives past or before the beam: hidden behind it, a dark violet edge before it.
vec3 lit4(vec3 c, float cov, float s, float sa, float bb, float R) {
    float over = s < sa ? ramp(R * 1.1, R * .9, bb) : 0.0;
    if (s > sa && bb < R * .92) return vec3(0);
    cross_ = max(cross_, min(cov, 1.0) * mix(.60, .80, over));
    return mix(c, min(c, vec3(1.1, .28, 3.0)) * .5, over);
}
// One torn cloud at C, along the ray: how much of it there is, how much of that is its bright heart, and the step. Drawn out along `ax`, never a
// ball, longer one way than the other, turned over as it goes; `thin` how much of it is torn away.
vec3 rag(vec3 o, vec3 d, vec3 C, vec3 ax, float rp, float lng, float id, float u, float age, float sp, float thin, float jit, float dist, float sB, float bB, float R) {
    vec3 oc = C - o, oe = -oc - ax * dot(-oc, ax) * (1.0 - 1.0 / lng), de = d - ax * dot(d, ax) * (1.0 - 1.0 / lng);
    float qa = dot(de, de), qb = dot(oe, de), qc = dot(oe, oe) - rp * rp, disc = qb * qb - qa * qc;
    if (disc <= 0.0) return vec3(0);
    float a0 = max((-qb - sqrt(disc)) / qa, .4), a1 = min((-qb + sqrt(disc)) / qa, dist);
    if (a1 <= a0) return vec3(0);
    const int N = 7;
    float ds = (a1 - a0) / float(N), sum = 0.0, heat = 0.0, cs = cos(sp), sn = sin(sp);
    for (int i = 0; i < N; i++) {
        float s = a0 + (float(i) + jit) * ds;
        if (s > sB && bB < R * .92) continue; // (behind the beam)
        vec3 q = (oe + de * s) / rp;
        float rr = dot(q, q);
        q = (o + d * s - C) / rp;
        q = vec3(q.x * cs - q.z * sn, q.y, q.x * sn + q.z * cs);
        vec3 w = q * 1.25 + id;
        w += (vec3(n3(w * 1.1 + age * .5), n3(w * 1.1 + 31.0), n3(w * 1.1 + 57.0 - age * .4)) - .5) * (1.5 + 1.2 * u);
        float n = n3(w * 1.3) * .56 + n3(w * 3.0 + 11.0) * .28 + n3(w * 6.7 + 23.0) * .14 + .03;
        float den = ramp(thin, thin + .20, n * (1.0 - rr * .22)) * ramp(1.0, .15, rr);
        sum += den; heat += den * ramp(.06, .26, n - thin);
    }
    return vec3(sum, heat, ds);
}
// The sparks a cloud takes with it: each a short streak the way it flies, slowing, falling a little, winking out on its own time.
vec3 spray(vec3 o, vec3 d, vec3 start, vec3 dir, vec3 with_, int K, float id, float age, float L, float t, float dist, float show, float grow, float pix, float sB, float bB, float R) {
    vec3 em = vec3(0);
    for (int j = 0; j < K; j++) {
        float fj = float(j) * 7.7 + id, j1 = h1(fj + 2.1), j2 = h1(fj + 4.9), j3 = h1(fj + 8.3), j4 = h1(fj + 11.9), Lj = (.35 + .65 * j1) * L;
        if (age > Lj) continue;
        float z_ = j2 * 2.0 - 1.0, fa = j3 * 6.2832, fl = sqrt(1.0 - z_ * z_), drag = 1.2 + 2.6 * j4, sl = (1.0 - exp(-age * drag)) / drag;
        vec3 v0 = dir * (5.0 + 10.0 * j4) * WILD + vec3(fl * cos(fa), z_, fl * sin(fa)) * (4.0 + 12.0 * j1) * WILD + with_;
        float a_ = age * (3.0 + 4.0 * j3) + fa;
        vec3 pj = start + v0 * sl + vec3(sin(a_), cos(a_ * .8), cos(a_ * 1.1)) * .8 * age - vec3(0, 3.0 * age * age * j2, 0), vj = v0 * exp(-age * drag) * .030;
        // (nearest the ray)
        vec3 w0 = pj - o - vj; float A_ = dot(vj * 2.0, vj * 2.0), dv = dot(vj * 2.0, d), wd = dot(w0, d), wv = dot(w0, vj * 2.0);
        float k_ = clamp((wd * dv - wv) / max(A_ - dv * dv, 1e-5), 0.0, 1.0);
        vec3 q = w0 + vj * 2.0 * k_; float s = dot(q, d);
        if (s < .5 || s > dist) continue;
        float px = s * pix * .85, big = j4 * j4 * j4, sz = min(.035 + .075 * big, px * 4.0), wj = max(sz * (.25 + .75 * k_), px), u2 = (dot(q, q) - s * s) / (wj * wj);
        if (u2 > 9.0) continue;
        float wink = .5 + .5 * sin(t * (9.0 + 17.0 * j3) + j2 * 40.0), li = (.55 + 1.3 * big) * (.25 + 1.0 * wink * wink) * ramp(Lj, Lj * .45, age) * show * min(1.0, sz / px * .8 + .22);
        vec3 l = (mix(vec3(.50, .18, 2.0), vec3(.25, .60, 2.3), j3) * 1.9 * exp(-u2 * .8) + vec3(5.4, 5.1, 7.0) * exp(-u2 * 2.6)) * li;
        em += lit4(l * (2.0 + 1.4 * grow), exp(-u2) * li, s, sB, bB, R);
    }
    return em;
}
// While it burns: clouds of it, torn off the beam one by one, here and there up its length with bare beam between. Each is let go at one place and
// stays in the world: thrown out sideways, slowing, swelling, turning over, thinning to rags and gone, wherever the beam is by then. Each takes a
// spray of sparks with it, which fly out further, every one its own way.
vec3 clouds(vec3 o, vec3 d, vec3 B, float R, float grow, float t, float dist, float dl, float show) {
    vec3 em = vec3(0);
    const float E = .24, CY = 6.5, LMAX = 1.9;
    vec2 dh = d.xz;
    float sB = dot(B.xz - o.xz, dh) / dl, bB = length(B.xz - o.xz - dh * sB), cov = 0.0, jit = h2(gl_FragCoord.xy + fract(t) * 61.0), pix = frame.resolution.w;
    int e1 = int(floor(t / E)), e0 = max(int(floor((t - LMAX) / E)), int(floor(HIT / E)));
    for (int e = e0; e <= e1; e++) {
        float te = float(e) * E, old = t - te;
        if (te > UP) break;
        vec3 Xa = footAt(te - .1).xyz, Xb = footAt(min(te + E, t) - .1).xyz, X = (Xa + Xb) * .5;
        float far_ = R * 1.1 + 5.0 + 13.0 * WILD * (1.0 - exp(-old * 1.8)) + length((Xb - Xa).xz) * .5;
        vec2 oh = X.xz - o.xz;
        float sx = dot(oh, dh) / dl, bx = length(oh - dh * sx);
        if (bx > far_) continue;
        float hc = sqrt((far_ * far_ - bx * bx) / dl), s0 = max(sx - hc, 0.0), s1 = min(sx + hc, dist);
        if (s1 <= s0) continue;
        float ya = o.y + d.y * s0 - X.y, yb = o.y + d.y * s1 - X.y, pad = 6.0 + 6.0 * old;
        int c0 = int(floor((max(min(ya, yb) - pad, -2.0)) / CY)), c1 = min(int(floor((min(max(ya, yb) + pad, 230.0)) / CY)), c0 + 26);
        for (int c = c0; c <= c1; c++) {
            float id = float(c) * 3.1 + float(e) * 17.3, k0 = h3(vec3(float(c), float(e), 3.0)), y0 = (float(c) + h3(vec3(float(c), float(e), 5.0))) * CY;
            // (thick low down, fewer up it; more as it grows)
            if (k0 > (.20 + .42 * exp(-max(y0, 0.0) / 42.0)) * WILD * (1.0 + .8 * grow)) continue;
            float k1 = h1(id + 1.7), k2 = h1(id + 5.3), k3 = h1(id + 9.1), k4 = h1(id + 13.9), k5 = h1(id + 21.7), born = te + k1 * E, age = t - born, L = .85 + 1.0 * k2;
            if (age <= 0.0 || age > L || born < HIT + .05 || born > UP) continue;
            vec3 A = footAt(born - .1).xyz, V = (A - footAt(born - .2).xyz) * 10.0;
            float th = k3 * 6.2832, slow = (1.0 - exp(-age * 2.3)) / 2.3, bend = (k4 - .5) * 2.6 * slow, u = age / L;
            vec3 out_ = vec3(cos(th + bend), 0, sin(th + bend)), start = A + vec3(cos(th), 0, sin(th)) * R * .72 + vec3(0, y0, 0);
            vec3 C = start + out_ * (6.0 + 17.0 * k5 * k5) * WILD * slow + vec3(0, (k4 * 1.5 - .45) * 13.0 * slow, 0) + vec3(V.x, 0, V.z) * .30 * slow + vec3(sin(age * 3.1 + id), sin(age * 2.3 + id * 2.0), cos(age * 2.7 + id)) * .9 * age;
            float rp = (1.5 + 2.6 * k2 * k2 + .10 * R) * (1.0 + 2.1 * (1.0 - exp(-age * 1.7))), spread = 2.0 + 15.0 * WILD * slow, lng = 1.5 + .9 * k5 + 1.1 * exp(-age * 3.0), rb = max(rp * lng, spread);
            vec3 oc = C - o; float sc = dot(oc, d), dd = dot(oc, oc) - sc * sc;
            if (sc < -rb || dd > rb * rb) continue;
            if (dd < rp * rp * lng * lng) {
                vec3 ax = normalize(out_ + vec3((k1 - .5) * 1.4, (k3 * 2.0 - 1.0) * 1.5, (k2 - .5) * 1.4)), g_ = rag(o, d, C, ax, rp, lng, id, u, age, (k1 - .5) * 5.0 * slow, .43 + .20 * u, jit, dist, sB, bB, R);
                float sum = g_.x, heat = g_.y, ds = g_.z;
                if (sum > 0.0) {
                    float over = sB > sc && bB < R ? ramp(R * 1.1, R * .4, bB) : 0.0, li = ramp(0.0, .10, age) * (1.0 - u) * (1.0 - u) * show * exp(-max(t - UP, 0.0) * 2.0) * (1.0 - .92 * over) * ds * (3.4 / rp);
                    vec3 c_ = mix(mix(vec3(.30, .10, 1.15), vec3(.18, .34, 1.5), k5), vec3(.85, .62, 2.6), min(heat / max(sum, .01), 1.0) * (.9 - .6 * u));
                    em += c_ * sum * li * .46; cov += sum * li * .05;
                }
            }
            em += spray(o, d, start, vec3(cos(th), .15, sin(th)), vec3(V.x, 0, V.z) * .3, 5 + int(k4 * 7.0), id, age, L, t, dist, show, grow, pix, sB, bB, R);
        }
    }
    cross_ = max(cross_, min(cov, .35));
    return em;
}
// The beam out: the air falls into the hole it leaves. Clouds torn off all round where it stood, up its whole height, rush in and through each other,
// so for a moment they fill it, then each goes on out the far side its own way, turning, swelling and tearing to nothing, some soon, some late.
vec3 fallin(vec3 o, vec3 d, vec3 B, float RR, float t, float dist, float dl, float show) {
    vec3 em = vec3(0);
    const float CY = 5.2;
    float gone = t - UP, pix = frame.resolution.w, jit = h2(gl_FragCoord.xy + fract(t) * 61.0), cov = 0.0, far_ = RR + 10.0 + 24.0 * WILD * (1.0 - exp(-gone * .9));
    vec2 dh = d.xz, oh = B.xz - o.xz;
    float sx = dot(oh, dh) / dl, bx = length(oh - dh * sx);
    if (bx > far_) return em;
    float hc = sqrt((far_ * far_ - bx * bx) / dl), s0 = max(sx - hc, 0.0), s1 = min(sx + hc, dist);
    if (s1 <= s0) return em;
    float ya = o.y + d.y * s0 - B.y, yb = o.y + d.y * s1 - B.y, pad = 8.0 + 8.0 * gone;
    int c0 = int(floor(max(min(ya, yb) - pad, -2.0) / CY)), c1 = min(int(floor(min(max(ya, yb) + pad, 230.0) / CY)), c0 + 30);
    for (int c = c0; c <= c1; c++) {
        float full = n3(vec3(float(c) * .31, 7.0, 3.0)); // (thick at some heights, near bare at others)
        for (int j = 0; j < 4; j++) {
            float id = float(c) * 5.3 + float(j) * 23.9 + 400.0, k0 = h1(id + .7), k1 = h1(id + 1.7), k2 = h1(id + 5.3), k3 = h1(id + 9.1), k4 = h1(id + 13.9), k5 = h1(id + 21.7);
            if (k0 > .30 + 1.0 * full) continue;
            float y0 = (float(c) + k5) * CY, age = gone - .16 * k1, L = 1.0 + 1.7 * k2 * k2 + .35 * k4;
            if (age <= 0.0 || age > L) continue;
            float th = (float(j) + k3) * 1.5708 + float(c) * 2.4, a_ = 1.0 - exp(-age * (2.6 + 1.6 * k4)), u = age / L, side = (k1 - .5) * 1.5;
            // (in, across and out: how far past the middle is each one's own)
            vec3 in_ = -vec3(cos(th), 0, sin(th)), go = normalize(in_ + vec3(-in_.z, 0, in_.x) * side + vec3(0, (k4 - .42) * 1.5, 0));
            vec3 start = B + vec3(0, y0 - 2.0, 0) - in_ * RR * (.70 + .55 * k5), C = start + go * (RR * (.70 + .55 * k5) + (3.0 + 27.0 * k2 * k5) * WILD) * a_ + go * 2.2 * age + vec3(sin(age * 2.1 + id), sin(age * 1.7 + id * 2.0) * 1.4, cos(age * 1.9 + id)) * 1.3 * age;
            float rp = (1.9 + 4.4 * k4 * k4 + .11 * RR) * (.75 + 1.5 * (1.0 - exp(-age * 1.3))), lng = 1.4 + .9 * k5 + .9 * exp(-age * 3.0), rb = max(rp * lng, 5.0 + 20.0 * WILD * a_);
            vec3 oc = C - o; float sc = dot(oc, d), dd = dot(oc, oc) - sc * sc;
            if (sc < -rb || dd > rb * rb) continue;
            if (dd < rp * rp * lng * lng) {
                vec3 ax = normalize(go + vec3((k1 - .5) * 1.6, (k3 * 2.0 - 1.0) * 1.8, (k2 - .5) * 1.6)), g_ = rag(o, d, C, ax, rp, lng, id, u, age, (k1 - .5) * 4.0 * a_, .40 + .25 * u, jit, dist, 1e9, 1e9, 0.0);
                if (g_.x > 0.0) {
                    float li = ramp(0.0, .09, age) * (1.0 - u) * (1.0 - .5 * u) * show * exp(-max(y0, 0.0) / 120.0) * g_.z * (3.4 / rp) * (.55 + .65 * exp(-age * 3.0));
                    vec3 c_ = mix(mix(vec3(.30, .10, 1.15), vec3(.18, .34, 1.5), k5), vec3(.85, .62, 2.6), min(g_.y / g_.x, 1.0) * (1.0 - .75 * u));
                    em += c_ * g_.x * li * .30; cov += g_.x * li * .05;
                }
            }
            em += spray(o, d, start, go, vec3(0), 4 + int(k4 * 5.0), id, age, L, t, dist, show, 1.0, pix, 1e9, 1e9, 0.0);
        }
    }
    cross_ = max(cross_, min(cov, .35));
    return em;
}
vec3 around(vec3 o, vec3 d, vec3 B, float R, float grow, float t, float dist, float sa, float bb, float power) {
    float gone = max(t - UP, 0.0), dl = max(dot(d.xz, d.xz), 1e-6), show = ramp(HIT + .05, HIT + .5, t) * ramp(2.8, 1.3, gone) * (.85 + .6 * grow), RR = max(R, 4.6 + 3.8 * ramp(HIT + .3, UP - .2, t) + 3.0 * ramp(LOCK, UP - .15, t));
    if (show < .01) return vec3(0);
    float Rn = R * ramp(.10, .0, gone);
    vec3 e = clouds(o, d, B, gone > 0.0 ? Rn : max(R, RR * .72), grow, t, dist, dl, show);
    if (gone > 0.0) e += fallin(o, d, B, RR, t, dist, dl, show);
    return e;
}
// ---- the threads round the beam as it grows ----------------------------------------------------------------------------------------
// As the beam stands still and charges, a few fine threads of plasma wind up its skin, all one way round and at one pace that quickens
// with it, as a field's lines would have it. Each is drawn on from below by a spark climbing it, sits a little off the skin, begins to
// writhe, and is let go from its foot up; those still there as the beam goes out are slung off, opening, and die. Kept few and faint.
const int THREADS = 8;
float threadAngle(float t) { // (how far round they have been carried: the pace runs up, then runs down once the beam is out)
    float T = UP - LOCK, u = clamp(t - LOCK, 0.0, T), over = max(t - UP, 0.0);
    return 1.6 * u + 5.2 * u * u * u / (3.0 * T * T) + 6.8 * .28 * (1.0 - exp(-over / .28));
}
struct Th { vec3 X; float y, H, turn, tw, r0, lift, kink, k1, p1, k2, p2; };
vec3 threadAt(Th h, float s) {
    float e = s * (1.0 - s) * 4.0; // (its ends keep to the skin)
    float a = h.turn + h.tw * s, wr = h.kink * e, r = h.r0 + h.lift * (.35 + .65 * e) + wr * sin(s * h.k1 + h.p1);
    a += wr * .10 * sin(s * h.k2 + h.p2);
    return h.X + vec3(cos(a) * r, h.y + h.H * s + wr * .8 * cos(s * h.k1 + h.p1), sin(a) * r);
}
vec3 threads(vec3 o, vec3 d, vec3 B, float R, float t, float dist, float sa, float bb) {
    vec3 em = vec3(0);
    vec2 dh = d.xz, oh = B.xz - o.xz;
    float dl = max(dot(dh, dh), 1e-6), sx = dot(oh, dh) / dl, bx = length(oh - dh * sx), over = max(t - UP, 0.0), fly = 1.0 - exp(-over * 3.2);
    float span = UP - LOCK, g = ramp(LOCK, UP - .15, t), Rb = 4.6 + 3.8 * ramp(HIT + .3, UP - .2, min(t, UP)) + 3.0 * g;
    bool lit = t < UP; // (the beam still there to hide what is behind it)
    float px0 = frame.resolution.w * 1.4;
    if (bx > Rb + 11.0 + 10.0 * fly) return em;
    for (int i = 0; i < THREADS; i++) {
        float fi = float(i) + floor(mod(f(7), 61.0)) * 13.0;
        vec4 q = vec4(h1(fi * 1.7 + 1.0), h1(fi * 2.3 + 2.0), h1(fi * 3.1 + 3.0), h1(fi * 4.3 + 4.0));
        // (one, then another, then quicker and quicker)
        float born = LOCK + .12 + (span - .30) * sqrt((float(i) + .7 * q.x) / float(THREADS)), age = t - born, L = 1.0 + .7 * q.y;
        if (age < 0.0) continue;
        bool slung = born + L > UP;
        if (slung ? over > .8 : age > L) continue;
        float on_ = min(age, UP - born), k = on_ / L, lift = .5 + 3.6 * k * k * (.5 + q.w) + (4.0 + 5.0 * q.z) * fly;
        float H = (26.0 + 26.0 * q.w) * (1.0 + .25 * fly), y0 = 6.0 + 74.0 * fract(float(i) * .618 + .3 * q.z) + 9.0 * age;
        float kink = .2 + 1.9 * k * k + .8 * fly, most = Rb * 1.03 + lift + kink + 2.5;
        if (bx > most) continue;
        float hc = sqrt(max(most * most - bx * bx, 0.0) / dl), s0 = max(sx - hc, 0.0), s1 = min(sx + hc, dist + 1.0);
        if (s1 <= s0) continue;
        float ya = o.y + d.y * s0 - B.y, yb = o.y + d.y * s1 - B.y;
        if (min(ya, yb) > y0 + H + 3.0 || max(ya, yb) < y0 - 3.0) continue;
        Th h = Th(B, y0, H, 6.2832 * (float(i) * .382 + .25 * q.y) - threadAngle(t) * (.9 + .2 * q.x), 2.2 + 1.5 * q.y, Rb * 1.03, lift,
            kink, 7.0 + 4.0 * q.x, -t * (4.0 + 2.0 * q.w), 11.0 + 5.0 * q.z, t * 3.1 + 6.0 * q.x);
        // (the nearest place on it: roughly, then finely round there)
        vec3 pv = threadAt(h, 0.0);
        float best = 1e9, at = 0.0, bz = 0.0;
        for (int m = 1; m <= 12; m++) {
            vec3 P = threadAt(h, float(m) / 12.0), n = nearSeg(o, d, pv, P);
            if (lit && n.y > sa && bb < Rb) n.x += 40.0; // (behind the beam: not seen, so the near side is looked for)
            if (n.x < best) { best = n.x; at = (float(m - 1) + n.z) / 12.0; bz = n.y; }
            pv = P;
        }
        if (best > 3.4 + .01 * bz) continue;
        float a0 = max(at - .085, 0.0), a1 = min(at + .085, 1.0);
        best = 1e9;
        pv = threadAt(h, a0);
        for (int m = 1; m <= 8; m++) {
            vec3 P = threadAt(h, mix(a0, a1, float(m) / 8.0)), n = nearSeg(o, d, pv, P);
            if (n.x < best) { best = n.x; bz = n.y; at = mix(a0, a1, (float(m - 1) + n.z) / 8.0); }
            pv = P;
        }
        if (bz < .5 || bz > dist + .3) continue;
        bool front = lit && bb < Rb * .97;
        if (front && bz > sa) continue;
        // Drawn on from below by a spark; let go from its foot up (slung ones fray out all along).
        float head = 1.25 * (1.0 - pow(1.0 - clamp(on_ / .42, 0.0, 1.0), 2.0)), tail = slung ? 0.0 : 1.2 * ramp(.55, 1.0, k);
        float there = ramp(head, head - .16, at) * ramp(tail - .16, tail, at + .001) * ramp(0.0, .10, at) * ramp(1.0, .80, at);
        if (slung && over > 0.0) there *= .55 * ramp((i & 1) == 0 ? .8 : .22, .0, over) * ramp(over * 1.7 - .30, over * 1.7 + .12, .15 + .85 * n2(vec2(at * 9.0 + fi, 4.0)));
        if (there <= .002) continue;
        float spark = exp(-pow((at - head) * 11.0, 2.0)) * step(on_, .55);
        // Light running up it, unevenly; its body a hair, thicker where the light is, thin at both ends.
        float run = n2(vec2(at * 5.0 - t * 5.5, fi)), knot = ramp(.50, .95, run), px = max(bz, .5) * px0;
        float w = (.10 + .10 * q.w + .12 * knot + .16 * spark) * (.35 + .65 * sin(3.14159 * clamp(at, 0.0, 1.0))), wp = max(w, .62 * px), x = best / wp;
        float core = exp(-x * x) * min(1.0, w / wp + .10), glow = exp(-best / (.55 + .45 * knot + px));
        float heat = clamp(.30 + .60 * knot + .8 * spark + .8 * exp(-over * 5.0) * step(UP, t) - .7 * fly, 0.0, 1.0);
        vec3 c = mix(vec3(1.7, .55, 4.6), vec3(7.0, 6.4, 10.0), heat * heat);
        float near_ = ramp(.5, 8.0, bz);
        if (front) {
            float soft = exp(-best * best / (w * w * 9.0 + .10 + px * px * 2.0));
            // (before the white of the beam: a violet strand on it)
            cross_ = max(cross_, there * near_ * min(core + soft * .75, 1.0) * .90);
            em += (vec3(.62, .20, 2.3) * soft + vec3(1.1, .8, 1.6) * core * (.3 + .7 * heat)) * there * near_;
        } else {
            em += (c * core * .85 + vec3(.55, .18, 1.7) * glow * (.30 + .5 * heat)) * there * near_;
        }
    }
    return em;
}

// ---- the molten rock at the beam's foot ---------------------------------------------------------------------------------------------
// Where the beam meets the land the rock melts, as metal does where a blade of light cuts into a wall: a white-orange rim heaped
// against the beam's skin that wells up, bulges and sags, and thick gobbets that tear off it, droop and fall a short way. Each is
// fluid only for a moment as it tears (its neck drawn out and snapping, its body wobbling), then it stiffens, skins over and darkens;
// it lands as a heavy lump that slumps a little and stops, its glow gone within the second, and sinks into the melt later on. Every
// gobbet is its own: two or three lumps of its own sizes, long or round, a sagging second lump, some broken in two. They come in heaves
// (MG groups, each a few gobbets thrown one way), more and harder as the beam's power builds. Returns its light and how much it hides.
const float MGRAV = 26.0;
const int MG = 8, MJ = 3;
vec3 mpos(vec3 E, vec2 k, float vh, float vy, float a) { return E + vec3(k.x * vh * a, vy * a - .5 * MGRAV * a * a, k.y * vh * a); }
// A lump: the ray against an ellipsoid round c, b across and a along the unit axis u. Returns how far outside its skin the ray passes
// (blocks; below 0 it goes through), where along the ray it meets it (z) and its normal there.
float lump(vec3 o, vec3 d, vec3 c, vec3 u, float a, float b, out float z, out vec3 n) {
    vec3 ro = o - c;
    float sc = b / max(a, 1e-3) - 1.0;
    vec3 r2 = ro + u * dot(ro, u) * sc, d2 = d + u * dot(d, u) * sc;
    float A = max(dot(d2, d2), 1e-6), tm = -dot(r2, d2) / A;
    float dc = length(r2 + d2 * tm), disc = b * b - dc * dc;
    z = tm - (disc > 0.0 ? sqrt(disc / A) : 0.0);
    vec3 hs = r2 + d2 * z;
    n = normalize(hs + u * dot(hs, u) * sc + vec3(0, 1e-5, 0));
    return dc - b;
}
vec4 melt(vec3 o, vec3 d, float dist, vec3 p, bool ground, vec3 B, float R, float grow, float bore, float power, float t, float sa, float bb, float dl) {
    vec3 em = vec3(0);
    float occ = 0.0;
    if (bb > 150.0) return vec4(0);
    bool behind = bb < R * .92 && dist > sa; // (the land seen through the beam's own body)
    float pon = ramp(0.0, .4, power), push = .5 + .8 * grow + .7 * bore;
    if (pon > 0.0) {
        // The melt on the land: where the beam has just been (the land's own record of its passing, so it stays where it is and is
        // left behind as the beam moves on, never a disc carried with it), the ground runs molten a moment, skins over and dulls.
        if (ground && !behind && max(abs(p.x), abs(p.z)) < 156.0 && abs(p.y - B.y) < 8.0 && p.y - gnd(p.xz) < 1.3) { // (the land, not the trees on it)
            vec2 w = passed(p.xz, t);
            if (w.y >= 0.0 && w.x < R * 1.1 + 6.0) {
                float fresh = exp(-w.y / .6);
                float wv = n3(vec3(p.xz * .33, t * .5)), fine = n3(vec3(p.xz * 1.2, 3.0));
                float edge = R * .95 + 1.0 + 2.2 * push * (.3 + .7 * wv);
                float m = ramp(edge, edge - 2.2, w.x + 1.6 * (fine - .5)) * fresh * ramp(6.0, 2.5, abs(p.y - B.y));
                float skin = ramp(.42, .64, n3(vec3(p.xz * .7, 9.0)) * .7 + .3 * fine + .45 * (1.0 - fresh));
                float h = (.55 + .30 * wv) * (1.0 - .65 * skin) * (.55 + .45 * fresh);
                em += hot(h) * 1.15 * m * pon;
                occ = max(occ, m * .6 * pon);
            }
        }
        // Its rim: the melt heaped up against the beam's skin, welling up in bulges that swell, sag back down it and swell again,
        // white where it touches the beam, orange and skinning over at its top.
        float Rc = R * 1.06 + .3;
        if (bb < Rc && sa > 0.0) {
            float hc = sqrt(max(Rc * Rc - bb * bb, 0.0) / dl);
            for (int e = 0; e < 2; e++) {
                if (e == 1 && bb < R * .93) break;
                float z = e == 0 ? sa - hc : sa + hc;
                if (z < .3 || z > dist + .2) continue;
                vec3 w = o + d * z - B;
                vec2 k = normalize(w.xz + vec2(1e-5, 0));
                float lob = n3(vec3(k * 2.6, t * .7)), sag = n3(vec3(k * 5.0, w.y * .5 + t * 1.5)); // (sliding down, not licking up)
                float H = (.7 + 2.4 * lob * lob * push) * (.7 + .6 * sag), y = w.y + .6; // (low: a lip, not a collar)
                if (y < 0.0 || y > H) continue;
                float m = ramp(H, H * .62, y) * ramp(.42, .60, sag + .25 * (1.0 - y / H));
                float skin = ramp(.55, .75, n3(vec3(k * 9.0, w.y * 1.3 + t * 1.5))) * ramp(.3, .9, y / H);
                em += hot((1.10 - .55 * y / H - .2 * (1.0 - sag)) * (1.0 - .5 * skin)) * .9 * m * pon * (1.0 - occ);
                occ = max(occ, m * .6 * pon);
            }
        }
    }
    // The gobbets.
    float day = clamp(frame.sun.y * 3.0 + .15, .06, 1.0);
    vec3 Lb = B + vec3(0, 12.0, 0);
    for (int g = 0; g < MG; g++) {
        float fg = float(g), hg = h1(fg * 7.3 + 1.7), Lg = 3.0 + .8 * h1(fg + 3.1);
        float ph = t / Lg + hg, cyc = floor(ph), t0 = (cyc - hg) * Lg, into = t - t0;
        float gaz = 6.2832 * h3(vec3(fg, cyc, 3.0)), gpow = .75 + .25 * h3(vec3(fg, cyc, 5.0));
        float gone = ramp(Lg, Lg - .5, into), sink = ramp(Lg - 1.3, Lg, into);
        for (int j = 0; j < MJ; j++) {
            float fj = float(j), fi = fg * 13.7 + fj * 3.3 + cyc * 7.1;
            vec4 hh = vec4(h3(vec3(fg, cyc, fj + 11.0)), h3(vec3(cyc, fj + 12.0, fg)), h3(vec3(fj + 13.0, fg, cyc)), h3(vec3(cyc + 14.0, fg, fj)));
            vec3 hk = vec3(h3(vec3(fg, cyc, fj + 21.0)), h3(vec3(cyc, fj + 22.0, fg)), h3(vec3(fj + 23.0, fg, cyc)));
            float born = t0 + .9 * hh.x, age = t - born;
            if (age < 0.0 || born < HIT + .12 || born > UP - .05) continue;
            float gb = ramp(HIT + .3, UP - .2, born), ob = ramp(LOCK, UP - .15, born);
            if (hh.y > .5 + .45 * gb + .3 * ob) continue; // (few at first, all of them as it bores)
            float Rb = 4.6 + 3.8 * gb + 3.0 * ob, kick = min((.8 + .3 * gb + .3 * ob) * gpow, 1.3);
            float az = gaz + (hh.z - .5) * 1.4;
            vec2 k = vec2(cos(az), sin(az)), kt = vec2(-k.y, k.x);
            float vh = (2.2 + 4.0 * hh.w) * kick, vy = (6.5 + 5.5 * hk.x) * kick; // (short heavy throws)
            float s = (.5 + .7 * hk.z) * (.85 + .35 * gb + .3 * ob);
            vec3 E = footAt(born).xyz + vec3(k.x, 0, k.y) * Rb * 1.04 + vec3(0, .5 + 1.5 * hk.y, 0);
            float a1 = 2.0 * vy / MGRAV, top = vy * vy / (2.0 * MGRAV);
            vec3 L1 = mpos(E, k, vh, vy, a1);
            // (a rough look first: does the ray come anywhere near its arc?)
            vec3 mid = (E + L1) * .5 + vec3(0, top * .5, 0) - o;
            float rad = length(L1 - E) * .5 + top * .5 + s * 3.0 + 3.0, ms = dot(mid, d);
            if (ms < -rad || ms > dist + rad || dot(mid, mid) - ms * ms > rad * rad) continue;
            float gl = gnd(L1.xz), a2 = (vy + sqrt(max(vy * vy - 2.0 * MGRAV * (gl - E.y), 0.0))) / MGRAV;
            bool flying = age < a2, broken = hk.y > .62;
            float since = max(age - a2, 0.0), set_ = 1.0 - exp(-since * 9.0) * (1.0 + since * 9.0); // (it slumps and stops)
            float heat = flying ? .5 + .5 * exp(-age / .45) : (.5 + .5 * exp(-a2 / .45)) * exp(-since / .3);
            vec3 P, u, P2, u2;
            float a, b, a_2, b_2, fl = 0.0;
            if (flying) {
                P = mpos(E, k, vh, vy, age);
                u = normalize(vec3(k.x * vh, vy - MGRAV * age, k.y * vh));
                fl = exp(-age / .14);
                float wob = exp(-age * 7.0) * sin(age * 31.0 + fi), el = 1.0 + .8 * hk.y * hk.y + .9 * fl + .25 * wob;
                a = s * el; b = s * inversesqrt(el) * (1.0 + .1 * hh.w);
                // (a smaller lump hanging off it behind, sagging; a broken one's drifting away from it)
                u2 = normalize(u - vec3(0, .7 + .5 * hh.z, 0));
                P2 = P - u * a * (.55 + .3 * hh.z) + vec3(kt.x, 0, kt.y) * s * .45 * (hk.x - .5) - vec3(0, s * .25, 0) - (broken ? u * age * 2.2 : vec3(0));
                a_2 = s * (.55 + .3 * hh.w) * (1.0 + .5 * fl); b_2 = s * (.42 + .2 * hh.w);
            } else {
                vec3 Lp = mpos(E, k, vh, vy, a2);
                float hgt = s * mix(.9, .5, set_), wid = s * mix(1.0, 1.4, set_);
                P = Lp + vec3(k.x, 0, k.y) * s * .5 * set_ + vec3(0, hgt * (.3 - 1.3 * sink), 0);
                u = vec3(0, 1, 0); a = hgt; b = wid;
                P2 = P - vec3(k.x, 0, k.y) * s * (broken ? 1.7 : .85) + vec3(kt.x, 0, kt.y) * s * .5 * (hk.x - .5) - vec3(0, hgt * .2, 0);
                u2 = u; a_2 = hgt * .7; b_2 = wid * .62;
            }
            float cover = 0.0, zb = 1e9, xm = 1e9;
            vec3 nb = vec3(0, 1, 0);
            for (int q = 0; q < 3; q++) {
                vec3 c = P, uq = u;
                float aq = a, bq = b;
                if (q == 1) { c = P2; uq = u2; aq = a_2; bq = b_2; }
                if (q == 2) {
                    // (its neck: drawn out back to the rim as it tears off, thinning, then snapping)
                    if (!flying || age > .2) break;
                    vec3 Tp = E - vec3(k.x, 0, k.y) * .3 - vec3(0, .4, 0);
                    c = (P + Tp) * .5; uq = normalize(P - Tp + vec3(0, 1e-4, 0)); aq = length(P - Tp) * .5; bq = s * .34 * (1.0 - age / .2);
                    if (aq < bq) continue;
                }
                float zq; vec3 nq;
                float xq = lump(o, d, c, uq, aq, bq, zq, nq);
                if (zq < .5 || zq > dist + .4 || (bb < R * .92 && zq > sa)) continue;
                if (xq < aq * .5) { vec3 at = (o + d * zq - c) / s; xq += s * (.75 * (n3(at * 1.7 + fi) - .5) + .4 * (n3(at * 4.1 + fi) - .5)); }
                xm = min(xm, xq);
                float px = max(zq, .5) * frame.resolution.w * 1.4;
                float cq = clamp(.5 - xq / max(px, 1e-4), 0.0, 1.0) * ramp(-.3, .15, dist - zq) * (zq < sa ? mix(1.0, ramp(R * .85, R * 1.25, bb), pon) : 1.0);
                if (cq > cover + .02 || (cq > .98 && zq < zb)) { cover = max(cover, cq); zb = zq; nb = nq; }
            }
            if (cover > 0.0) {
                vec3 at = o + d * zb;
                float rag = n3(at * 2.3 + fi) * .6 + n3(at * 5.1 + fi) * .4;
                float crust = ramp(.75 * heat + .12, .75 * heat + .32, rag); // (a dark skin in rags, closing over it as it cools)
                float face = clamp(dot(nb, -d), 0.0, 1.0);
                float h = heat * (.72 + .28 * face) * (1.0 - .85 * crust);
                vec3 tl = Lb - at;
                float rl = length(tl);
                vec3 rock = vec3(.050, .042, .046) * (.25 + .7 * day * max(nb.y, 0.0) + power * max(dot(nb, tl / rl), 0.0) * 14.0 / (6.0 + rl));
                em += (rock + hot(h) * 1.6) * cover * gone * (1.0 - occ * .7);
                occ = max(occ, cover * gone);
            }
            if (xm < s * 4.0) em += vec3(2.0, .6, .12) * exp(-max(xm, 0.0) / (s * .8)) * heat * heat * heat * .22 * (1.0 - cover) * gone * (1.0 - occ * .7); // (the air round it, while it is hot)
        }
    }
    return vec4(em, occ);
}

vec3 eye(vec2 uv, ivec2 px) { // (view space, from the depth there; far off where there is only sky)
    float z = texelFetch(_group_0_binding_1_fs, clamp(px, ivec2(0), ivec2(frame.resolution.xy) - 1), 0).x;
    vec4 q = frame.inverse_projection * vec4(uv * 2.0 - 1.0, max(z, 2.0e-5), 1.0);
    return q.xyz / q.w;
}
// The face at this pixel: of each pair of neighbours the one nearer in depth, so no seams along outlines.
vec3 facing(vec2 uv, vec3 far) {
    ivec2 c = ivec2(gl_FragCoord.xy);
    vec2 px = frame.resolution.zw;
    vec3 m = (frame.view * vec4(far, 1.0)).xyz;
    vec3 a = eye(uv + vec2(px.x, 0), c + ivec2(1, 0)) - m, b = m - eye(uv - vec2(px.x, 0), c - ivec2(1, 0));
    vec3 e = eye(uv + vec2(0, px.y), c + ivec2(0, 1)) - m, g = m - eye(uv - vec2(0, px.y), c - ivec2(0, 1));
    vec3 n = cross(abs(a.z) < abs(b.z) ? a : b, abs(e.z) < abs(g.z) ? e : g);
    return normalize((frame.inverse_view * vec4(n, 0.0)).xyz + vec3(0, 1e-9, 0));
}
// How much of a light toward L reaches v (from the camera): what stands between, looked for in the picture's own depth.
float reaches(vec3 v, vec3 n, vec3 L, float len, float jitter) {
    const int N = 20;
    float dist = length(v), hid = 0.0;
    v += n * (.06 + dist * .0012);
    for (int i = 0; i < N; i++) {
        float q = (float(i) + jitter) / float(N);
        vec4 c = frame.projection * (frame.view * vec4(v + L * (.15 + len * q * sqrt(q)), 1.0));
        if (c.w <= .05) break;
        vec2 uv = c.xy / c.w * .5 + .5;
        if (any(lessThan(uv, vec2(0))) || any(greaterThan(uv, vec2(1)))) break;
        float z = texelFetch(_group_0_binding_1_fs, ivec2(uv * frame.resolution.xy), 0).x;
        if (z <= 0.0) continue;
        vec4 e = frame.inverse_projection * vec4(c.xy / c.w, z, 1.0);
        float over = c.w + e.z / e.w, least = .05 + dist * .0015;
        if (over > least && over < 5.0 + dist * .012) hid = max(hid, ramp(least, least * 3.0, over) * (1.0 - .6 * q * q));
        if (hid > .97) break;
    }
    return 1.0 - hid;
}

#if STAGE == 2
// The half-size smoke at this pixel, whose ray goes `len` blocks: the nine of its pixels round it, each weighed by how near it is (a smooth
// bump, so neither their grid nor their grain shows) and by how near the depth it was marched to is to this one's, so across an edge only
// the ones on this pixel's side count; if none is, the nearest in depth of them (as for a speck of sky through leaves).
void smokeAt(float len, out vec4 c, out vec4 e) {
    ivec2 hs = textureSize(_group_0_binding_6_fs, 0), px = ivec2(gl_FragCoord.xy), i0 = px >> 1;
    vec2 a = vec2(px & 1) * .5 - .25; // (from the middle of the nearest)
    vec2 wx[3] = vec2[](.5 * (.5 - a) * (.5 - a), .75 - a * a, .5 * (.5 + a) * (.5 + a));
    float lp = min(len, 6.0e4), sw = 0.0, near = 1e9;
    ivec2 at = i0;
    c = vec4(0); e = vec4(0);
    for (int k = 0; k < 9; k++) {
        ivec2 g = ivec2(k % 3, k / 3), q = clamp(i0 + g - 1, ivec2(0), hs - 1);
        vec4 ke = texelFetch(_group_0_binding_7_fs, q, 0);
        float dz = abs(ke.x - lp) / max(lp, 1.0), w = wx[g.x].x * wx[g.y].y * exp(-dz * 24.0);
        c += texelFetch(_group_0_binding_6_fs, q, 0) * w; e += ke * w; sw += w;
        if (dz < near) { near = dz; at = q; }
    }
    if (sw >= 1e-3) { c /= sw; e /= sw; return; }
    c = texelFetch(_group_0_binding_6_fs, at, 0); e = texelFetch(_group_0_binding_7_fs, at, 0);
}
#endif

void main() {
#if STAGE == 1
    // (through the middle of its two by two pixels, to by turns the nearest and the farthest of their depths, so that at an edge both sides
    // have smoke marched to them for the join to pick from; the depth is 1 near, 0 far)
    ivec2 px = ivec2(gl_FragCoord.xy) * 2, most_ = ivec2(frame.resolution.xy) - 1;
    vec2 uv = (vec2(px) + 1.0) * frame.resolution.zw, ndc = uv * 2.0 - 1.0;
    float da = texelFetch(_group_0_binding_1_fs, min(px, most_), 0).x, db = texelFetch(_group_0_binding_1_fs, min(px + ivec2(1, 0), most_), 0).x;
    float dc = texelFetch(_group_0_binding_1_fs, min(px + ivec2(0, 1), most_), 0).x, de = texelFetch(_group_0_binding_1_fs, min(px + ivec2(1, 1), most_), 0).x;
    ivec2 hp = ivec2(gl_FragCoord.xy);
    float depth = ((hp.x + hp.y) & 1) == 0 ? max(max(da, db), max(dc, de)) : min(min(da, db), min(dc, de));
    vec3 raw = vec3(0);
    _fs2p_location0 = vec4(0, 0, 0, 1);
    _fs2p_location1 = vec4(0, 1, 1, 0);
    if (frame.mod_params[0].w < HIT || frame.mod_params[0].w > END) return;
#else
    vec2 uv = gl_FragCoord.xy * frame.resolution.zw, ndc = uv * 2.0 - 1.0;
    float depth = texelFetch(_group_0_binding_1_fs, ivec2(gl_FragCoord.xy), 0).x;
    vec3 raw = texelFetch(_group_0_binding_0_fs, ivec2(gl_FragCoord.xy), 0).rgb;
#endif
    float t = frame.mod_params[0].w;
    bool table = whole();
    float shock = 0.0;
#if STAGE != 1
    if (t < 0.0 || t > END) { _fs2p_location0 = vec4(raw, 1); return; }
    if (table && t > HIT && t < UP + .1) {
        // (the air round the beam boils, more as it grows: the picture shimmers near its column)
        vec3 Bq = vec3(f(BEAM), f(BEAM + 1), f(BEAM + 2));
        vec3 oo = frame.camera_position.xyz - vec3(frame.mod_params[1].x, frame.mod_params[2].w + 1.0, frame.mod_params[1].y) + frame.camera_rest.xyz;
        vec3 dd = normalize(offset(ndc, depth <= 0.0 ? 2.0e-5 : depth));
        vec2 oh2 = Bq.xz - oo.xz;
        float dl2 = max(dot(dd.xz, dd.xz), 1e-7), sa2 = dot(oh2, dd.xz) / dl2, bb2 = length(oh2 - dd.xz * sa2);
        float g2 = ramp(HIT, UP - .3, t), R2 = 6.0 + 4.0 * g2;
        float near = ramp(R2 * 4.5, R2 * 1.1, bb2) * ramp(R2 * .8, R2 * 1.15, bb2) * step(0.0, sa2) * ramp(Bq.y - 6.0, Bq.y + 4.0, oo.y + dd.y * sa2) * (60.0 / (60.0 + sa2));
        if (near > .001) {
            vec2 wob = vec2(n3(vec3(gl_FragCoord.xy * .045, t * 9.0)), n3(vec3(gl_FragCoord.xy * .045 + 17.0, t * 9.0))) - .5;
            raw = texelFetch(_group_0_binding_0_fs, clamp(ivec2(gl_FragCoord.xy + wob * near * (5.0 + 10.0 * g2) * frame.resolution.y / 720.0), ivec2(0), ivec2(frame.resolution.xy) - 1), 0).rgb;
        }
    }
#endif
    vec3 col = lin(raw), em = vec3(0), emB = vec3(0); // (emB: the lightning's own light, which shows through smoke more)
    bool sky = depth <= 0.0;
    vec3 far = offset(ndc, sky ? 2.0e-5 : depth), d = normalize(far);
    float dist = sky ? 1.0e5 : length(far);
    vec3 o = frame.camera_position.xyz - vec3(frame.mod_params[1].x, frame.mod_params[2].w + 1.0, frame.mod_params[1].y) + frame.camera_rest.xyz;
    vec3 p = o + d * min(dist, 4000.0);
    vec3 B = table ? vec3(f(BEAM), f(BEAM + 1), f(BEAM + 2)) : vec3(0);
    bool locked = table && f(LOCKED) > 0.0, land = table && f(TERRAIN) > 0.0;
    vec3 C = locked ? vec3(f(CENTRE), f(CENTRE + 1) - 1.0, f(CENTRE + 2)) : B;
    float day = clamp(frame.sun.y * 3.0 + .15, .06, 1.0), dither = h2(gl_FragCoord.xy + fract(t) * 61.0);
#if STAGE == 1
    // (evenly spread over any three by three pixels, which are what the join lays together: so the marches' grain goes and is not doubled)
    dither = fract(52.9829189 * fract(dot(gl_FragCoord.xy + 5.588238 * floor(fract(t) * 61.0), vec2(.06711056, .00583715))));
#endif

    float up = t - UP;
    float on = ramp(HIT, HIT + .07, t) * (1.0 - ramp(UP - .04, UP + .16, t)), bore = ramp(LOCK, UP - .15, t);
    float grow = ramp(HIT + .3, UP - .2, t);
    bool steady = table && f(15) < 1.5; // (the wheel's VERSION: the default's steady line, not the alternate's pulsing one)
    float kick = !steady && t < HIT + .1 ? beat(t) * (1.0 - ramp(HIT, HIT + .1, t)) : 0.0;
    float R = (4.6 + 3.8 * grow + 3.0 * bore + 3.0 * exp(-(t - HIT) * 5.0) * on) * on;
    float power = on * (.6 + 1.4 * grow + 1.8 * bore * bore + 1.6 * exp(-(t - HIT) * 4.0));
    float burst = up > 0.0 ? exp(-up * 2.1) : 0.0, molten = up > 0.0 ? exp(-up * .42) : 0.0;

    // ---- the splash ---------------------------------------------------------------------------------------------------------
    float shown = land ? ramp(UP + 3.9, UP + 2.9, t) : 1.0, glassy = 0.0;
    vec3 normal = vec3(0, 1, 0);
    bool crown = false;
    float s = t > LOCK + .6 ? risen(t, land) : 0.0;
    if (locked && t > LOCK + .6 && shown > 0.0 && s > .01) {
        vec3 low = C + vec3(-.5 - float(CROWN_N / 2), -float(CROWN_BASE), -.5 - float(CROWN_N / 2));
        vec3 q = o - low, inv = 1.0 / mix(d, vec3(1e-6), lessThan(abs(d), vec3(1e-6)));
        vec3 size = vec3(CROWN_N, CROWN_H, CROWN_N);
        vec3 a = -q * inv, b = (size - q) * inv, mn = min(a, b), mx = max(a, b);
        float t0 = max(max(mn.x, mn.y), max(mn.z, 0.0)), t1 = min(min(mx.x, mx.y), min(mx.z, dist + .06));
        if (t0 < t1) {
            float at = t0 + .0005;
            vec3 face = vec3(equal(vec3(t0), mn));
            ivec3 c = ivec3(floor(q + d * at)), st = ivec3(sign(d));
            for (int i = 0; i < 330 && at < t1; i++) {
                int step_ = 1;
                if (s == 1.0 && !any(lessThan(c, ivec3(0))) && !any(greaterThanEqual(c, ivec3(CROWN_N, CROWN_H, CROWN_N)))) {
                    if (!some(c >> 2)) step_ = 4;
                }
                if (step_ == 1 && solid(c) && there(c, s)) { crown = true; break; }
                vec3 lo = step_ == 4 ? vec3((c >> 2) * 4) : vec3(c), edge = (lo + float(step_) * step(vec3(0), d) - q) * inv;
                float next = min(edge.x, min(edge.y, edge.z));
                face = edge.x == next ? vec3(1, 0, 0) : edge.y == next ? vec3(0, 1, 0) : vec3(0, 0, 1);
                at = next;
                if (step_ == 1) {
                    c += ivec3(face) * st;
                } else {
                    c = ivec3(floor(q + d * (at + .002)));
                }
            }
#if STAGE == 1
            if (crown && at < t1) { dist = min(dist, at); p = o + d * at; sky = false; }
#else
            if (crown && at < t1) {
                normal = -face * sign(d);
                vec3 w = o + d * at - C, in_ = w - normal * .5;
                vec3 fr = abs(fract(w + .5) - .5), e = mix(fr, vec3(0), face);
                float edge = smoothstep(.44, .5, max(e.x, max(e.y, e.z))) * exp(-at / 70.0);
                float h = crownHeat(in_, t), g = h3(floor(in_ + .5));
                h = max(h, exp(-max(s - due(ivec3(floor(in_ + .5)) + ivec3(CROWN_N / 2, CROWN_BASE, CROWN_N / 2)), 0.0) * 2.2 / .4) * step(s, .999)); // (each block white hot as it goes in)
                vec3 base = mix(vec3(.011, .009, .019), vec3(.035, .022, .06), g * g) * (1.0 - .45 * edge);
                float lit = max(dot(normal, frame.sun.xyz), 0.0) * day;
                vec3 refl = reflect(d, normal);
                float fres = .05 + .75 * pow(1.0 - abs(dot(d, normal)), 4.0);
                vec3 skyc = mix(lin(clamp(frame.fog_color.rgb, 0.0, 1.0)), lin(clamp(frame.sky_color.rgb, 0.0, 1.0)), clamp(refl.y, 0.0, 1.0)) * .75;
                vec3 surf = base * (lit * 2.2 + .9 * day + .15) + skyc * fres * step(-.2, refl.y) + vec3(1.0, .9, .75) * pow(max(dot(refl, frame.sun.xyz), 0.0), 60.0) * .6 * day;
                // (molten: dark skin over it in rags, streaked the way it was thrown, hottest low down)
                float run = n3(in_ * vec3(.26, .085, .26) - vec3(0, up * 1.6, 0)) * .65 + n3(in_ * vec3(.7, .22, .7) - vec3(0, up * 2.6, 0)) * .35;
                vec3 hc = hot(h * (.20 + .72 * ramp(.30, .74, run) + .20 * exp(-max(in_.y, 0.0) / 10.0)) * (1.0 - .30 * edge));
                col = mix(col, surf * (1.0 - .8 * h), shown);
                em += hc * shown;
                dist = min(dist, at);
                p = o + d * at;
                glassy = shown;
                sky = false;
            } else crown = false;
#endif
        }
    }

    const float CB = 190.0, CT = 300.0; // (the storm deck, over the target)
    float above_ = 1.0;                 // (what is over it, seen through it)
    // ---- the land lit, and where it burns -------------------------------------------------------------------------------------
    float dark = ramp(0.0, 2.3, t) * (1.0 - ramp(UP + 5.0, END - 1.5, t));
#if STAGE != 1
    float side = dot(d, normalize(vec3(B.x, B.y + 90.0, B.z) - o)) * .5 + .5;
    float deep = dark * (.85 + .10 * side * side * side);
    if (glassy <= 0.0) col = mix(col, col * vec3(.074, .040, .105) + vec3(.006, .002, .013), deep * (sky ? 1.0 : max(ramp(260.0, 1500.0, dist), ramp(90.0, 200.0, dist) * (1.0 - smoothstep(.03, .22, distance(raw, frame.fog_color.rgb)))))); // (far land is mostly the sky's haze)
    if (!sky) {
        vec3 n = glassy > 0.0 ? normal : facing(uv, far);
        if (dot(n, d) > 0.0) n = -n;
        // (what it gives back: its own colour, bleached a little, as anything is under light this strong)
        vec3 alb = mix(col, vec3(dot(col, vec3(.3, .6, .1))), .35);
        alb *= 1.0 - .85 * ramp(.22, .5, col.r - col.b); // (lava and fire give their own light)
        float near = exp(-length(p.xz - B.xz) / 260.0);
        if (glassy < 1.0) col *= mix(vec3(1), mix(vec3(.66, .61, .78), vec3(.25, .215, .37), near), dark);

        // The beam: a line of light from the land to the sky, so it falls off as 1 / distance and not its square.
        vec2 tb = B.xz - p.xz;
        float D = max(length(tb), 1.0), beamLit = power * 78.0 / (D + 7.0) * exp(-D / 420.0);
        vec3 side3 = vec3(tb.x, 0, tb.y) / D;
        // The molten land, then the splash: a wide low light.
        vec3 tc = C + vec3(0, 7.0 + 9.0 * ramp(0.0, 1.0, up), 0) - p;
        float rc = length(tc), poolLit = (burst * 7.0 + molten * 2.3 + (up > 0.0 ? 0.0 : .8 * bore * on)) * 900.0 / (500.0 + rc * rc) * exp(-rc / 300.0);
        float most = max(beamLit, poolLit), open_ = 1.0;
        if (most > .03 && dist < 700.0 && dist > 1.5) {
            vec3 L = beamLit > poolLit ? normalize(side3 + vec3(0, .62, 0)) : tc / rc;
            float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715))));
            float len = min(beamLit > poolLit ? D * 1.1 : rc, 34.0);
            open_ = dot(n, L) > -.1 ? reaches(far + (glassy > 0.0 ? p - o - far : vec3(0)), n, L, len, grain) : 1.0;
        }
        float kept = mix(.16, 1.0, open_);
        em += alb * vec3(.62, .88, 1.65) * beamLit * (.14 + .86 * clamp(.5 * max(n.y, 0.0) + max(dot(n, side3), 0.0), 0.0, 1.0)) * kept;
        em += alb * vec3(2.1, .66, .15) * poolLit * mix(1.0, .45, glassy) * (.16 + .84 * max(dot(n, tc) / rc, 0.0)) * kept;
        if (glassy > 0.0) em += vec3(1.6, .42, .08) * molten * pow(clamp(dot(reflect(d, n), tc / rc), 0.0, 1.0), 5.0) * .5 * glassy; // (the pool in the glass)
        if (table && t > HIT && t < UP + 10.0) {
            int n_ = int(f(BOLTS));
            for (int b = 0; b < n_; b++) { // (each stroke lights the land round where it lands)
                int at = BOLTS + 4 + b * GROUP;
                float lum = f(at + 11);
                if (lum <= .01) continue;
                vec3 tl = vec3(f(at + 8), f(at + 9) + 5.0, f(at + 10)) - p;
                float rl = length(tl);
                em += alb * vec3(1.15, 1.05, 2.1) * lum * 420.0 / (50.0 + rl * rl) * (.3 + .7 * max(dot(n, tl) / rl, 0.0));
            }
        }
        if (table && glassy < 1.0 && dist < 900.0) {
            float h = 0.0;
            if (max(abs(p.x), abs(p.z)) < 156.0 && p.y < 60.0) {
                vec2 w = passed(p.xz, t);
                float low = ramp(16.0, 3.0, p.y - B.y - 2.0);
                float cool = up > 0.0 ? mix(.9, 1.0, 0.0) * exp(-up / 7.0) : mix(exp(-max(w.y, 0.0) / 5.5), 1.0, .75 * bore);
                h = (1.0 - ramp(3.0, 12.5, w.x)) * cool * low;
                h += .25 * (1.0 - ramp(8.0, 20.0, w.x)) * cool * cool * low;
                // (the trench's glow on its banks and the trees along it)
                em += alb * vec3(2.3, .62, .12) * cool * exp(-w.x / 9.0) * ramp(39.0, 26.0, w.x) * exp(-max(p.y - B.y, 0.0) / 14.0) * 2.4 * step(HIT, t);
            }
            if (up > 0.0 && locked) {
                float r = length(p.xz - C.xz);
                h = max(h, (1.0 - ramp(CRATER_R - 5.0, CRATER_R + 5.0, r)) * exp(-up / 8.0) * (1.0 - .8 * ramp(REVEAL, REVEAL + 9.0, t)) * ramp(20.0, 2.0, p.y - C.y));
                if (land && up > 1.2) {
                    vec3 in_ = p - n * .35 - C;
                    if (solid(ivec3(floor(in_ + .5)) + ivec3(CROWN_N / 2, 0, CROWN_N / 2) + ivec3(0, CROWN_BASE, 0) - ivec3(0, in_.y < floor(in_.y + .5) ? 1 : 0, 0))) h = max(0.0, crownHeat(in_, t));
                }
            }
            if (t < HIT) h = 0.0;
            if (h > .003) {
                // Molten where it is hottest; a skin with bright cracks as it cools.
                float q = n3(p * .42 + vec3(0, t * .15, 0)), v = n3(p * .17 - vec3(0, t * .1, 0));
                float crack = 1.0 - smoothstep(.0, .05 + .5 * h * h, abs(mix(q, v, .5) - .5));
                float heat = h * mix(.55, 1.0, v) * mix(crack, 1.0, smoothstep(.5, 1.0, h));
                em += hot(heat) * (.75 + .25 * max(n.y, 0.0));
                col *= 1.0 - .75 * clamp(h * 1.5, 0.0, 1.0);
            }
        }
        if (t < HIT + .2) {
            // The mark: the ground under the line reddens, then burns.
            float r = length(p - B), q = t / HIT, hit = exp(-r * r / (2.0 + 26.0 * q * q * q));
            em += (vec3(1.6, .06, .03) * (.5 + q) + hot(q * q) * q) * hit * ramp(0.0, .12, t) * (1.0 - ramp(HIT, HIT + .2, t)) * (.6 + .4 * n3(p * 1.7)) * (steady ? 1.0 : .4 + .3 * q * q + 1.7 * kick);
            // (each pulse kicks: the land round it lit red, and a ring thrown out over the ground)
            col += alb * vec3(1.7, .07, .045) * kick * (.75 + .25 * q) * 90.0 / (70.0 + r * r) * (.35 + .65 * max(n.y, 0.0));
            for (int i = 0; i < BEATS_N && !steady; i++) {
                float a = t - BEATS[i];
                if (a < 0.0 || a > .7) continue;
                float rr = 1.0 + 62.0 * a * (1.0 - .35 * a), wd = .35 + 2.6 * a, e = (r - rr) / wd;
                em += (vec3(1.5, .07, .035) + vec3(.9, .5, .3) * exp(-a * 14.0)) * exp(-e * e) * exp(-a * 6.5) * (.6 + .4 * BEATS[i] / HIT) * (.55 + .45 * n3(p * 1.3)) * max(n.y, .15);
            }
            col += alb * vec3(1.5, .06, .04) * 12.0 * q * (steady ? 1.0 : .6 + .4 * q + .8 * kick) / (12.0 + r * r) * (1.0 - ramp(HIT, HIT + .2, t));
        }
    } else {
        col += (dither - .5) * .0016;
    }
    {
        // The sky goes violet and dark round it; a deep storm deck gathers (a slab of cloud, marched), turning slowly round the beam, which
        // comes down through it, its billows lit from within there.
        float iy = 1.0 / max(d.y, 1e-4);
        float a = max((CB - o.y) * iy, 0.0), b = (CT - o.y) * iy;
        float cd = (o + d * min(dist, 9000.0)).y > 150.0 ? 1.0e5 : dist; // (the haze far off has a depth of its own: it is sky here)
        if (d.y > .0 && b > 0.0 && a < min(cd, 9000.0) && glassy <= 0.0) {
            b = min(min(b, a + 900.0), cd);
            const int N = 12;
            float ds = (b - a) / float(N), tr = 1.0, cover = ramp(-.01, .24, d.y) * dark;
            float close_ = ramp(HIT - .4, HIT + .6, t);
            vec3 sum = vec3(0), inside = mix(vec3(.62, .84, 1.7), vec3(1.0, .80, 1.8), grow) * power * close_;
            float flash = table ? f(BOLTS + 1) : 0.0;
            for (int i = 0; i < N && tr > .03; i++) {
                vec3 q = o + d * (a + ds * (float(i) + dither));
                vec2 c = q.xz - B.xz;
                float r = length(c), th = t * (.025 + .14 * exp(-r / 240.0));
                vec2 cr = mat2(cos(th), sin(th), -sin(th), cos(th)) * c;
                float h = (q.y - CB) / (CT - CB);
                vec3 m = vec3(cr.x, q.y * 1.8, cr.y) * .0046 + vec3(0, 0, t * .02);
                float nz = fbm(m, 5);
                // (a flat dark base, billows heaped on top, deeper over the beam's side)
                float shape = ramp(0.0, .10, h) * ramp(1.0, .35 + .45 * nz, h);
                float den = ramp(.53 - .14 * shape, .70 - .10 * shape, nz + .08 * exp(-r / 400.0) + .34 * close_ * exp(-r * r / 6000.0)) * shape;
                if (den < .01) continue;
                den *= .030;
                float ab = 1.0 - exp(-den * ds);
                // (lit from under: the beam, the land's glow, the lightning; the deeper in, the darker)
                float under = exp(-h * 3.2) * (.35 + .65 * ramp(.75, .45, nz));
                float lit = power * (exp(-r / 80.0) * 1.3 + 20.0 / (r + 50.0) * exp(-r / 900.0)) + .22 * ramp(.5, HIT, t) * exp(-r / 60.0) * (1.0 - ramp(UP, UP + 1.0, t))
                    + flash * .25 * exp(-r / 500.0);
                vec3 lc = vec3(.010, .008, .020) * (1.0 + 1.2 * h) + vec3(.30, .38, 1.0) * lit * under + inside * (exp(-r / 14.0) * 3.00 + exp(-r / 40.0) * 0.80) * (.10 + .90 * ramp(.72, .40, nz) * ramp(.72, .40, nz)) + vec3(1.3, .38, .10) * (burst * .35 + molten * .10) * exp(-r / 200.0) * under
                    + vec3(1.0, .045, .03) * kick * .30 * exp(-r / 110.0) * under;
                sum += tr * ab * lc;
                tr *= 1.0 - ab;
            }
            // (far off it fades into the haze, never to an edge)
            float cov_ = cover * ramp(4200.0, 700.0, a);
            col = mix(col, col * tr + sum, cov_);
            above_ = mix(1.0, tr, cov_);
        }
    }

#endif

    // ---- the line, then the beam ----------------------------------------------------------------------------------------------
    vec2 dh = d.xz, oh = B.xz - o.xz;
    float dl = max(dot(dh, dh), 1e-7), sa = dot(oh, dh) / dl, bb = length(oh - dh * sa);
#if STAGE != 1
    float ya = o.y + d.y * sa;
    if (sa > 0.0 && t < HIT + .05) {
        float w = (.07 + sa * .0011) * (1.0 + 1.5 * kick), vis = step(sa, dist + .3) * step(B.y - .2, ya), core = exp(-bb * bb / (w * w));
        if (steady) em += vis * (vec3(2.6, .22, .14) * core + vec3(.5, .02, .012) * exp(-bb / (.5 + .004 * sa))) * ramp(0.0, .05, t) * (.75 + .6 * t / HIT);
        // (dim between the pulses at first; as they close up it holds, till it is one glare)
        float q = t / HIT, held = .30 + .45 * q * q, slug = 0.0;
        for (int i = 1; i < BEATS_N; i++) {              // (each pulse comes down the line and lands on its beat)
            float a = BEATS[i] - t, len = 70.0;
            if (a > 0.0 && a < min(.14, .45 * (BEATS[i] - BEATS[i - 1]))) { float e = (ya - B.y - a * 1500.0) / len; slug = max(slug, exp(-e * e) * (.7 + .3 * q)); }
        }
        float k = max(kick, slug * .8);
        if (!steady) em += vis * ((vec3(2.6, .22, .14) + vec3(1.6, .75, .5) * k * k) * core * (held + 1.7 * k)
            + vec3(.5, .02, .012) * exp(-bb / ((.5 + .004 * sa) * (1.0 + 2.2 * k))) * (held + 1.6 * k)) * ramp(0.0, .03, t);
    }
    if (on > 0.0) {
        // (over the deck it is behind the cloud, which burns there instead; from far across the land it still stands through it)
        float near2 = ramp(330.0, 150.0, length(oh)) * step(o.y, CB) * dark, low_ = o.y + d.y * max(sa, 0.0), over_ = ramp(CB - 6.0, CB + 52.0, low_ + 34.0 * (n2(d.xz / max(d.y, .05) * 14.0 + t * .4) - .5)), veil_ = (1.0 - near2 * ramp(3000.0, 20000.0, low_)) * (1.0 - .45 * near2 * over_ * (1.0 - above_));
        // (the glows round it spread and sink into the cloud by how high the ray is where the beam stands, whichever way it looks: no edge overhead)
        float high_ = near2 * ramp(300.0, 2200.0, o.y + d.y * length(oh) / sqrt(dl));
        float seen = ramp(-4.0, 5.0, dist - sa) , grounded = ramp(B.y - 7.0, B.y - 1.0, ya + R * abs(d.y) * 2.0);
        float half_ = sqrt(max(R * R * 1.35 - bb * bb, 0.0) / dl), sh = sa - half_;
        if (bb < R * 1.16 && sh < dist && sa > 0.0) {
            vec3 w = o + d * max(sh, 0.0);
            float ang = atan(w.z - B.z, w.x - B.x), fall = w.y * .035 + t * 9.0 + max(t - HIT, 0.0) * 16.0 * grow * grow;
            vec2 k = vec2(cos(ang), sin(ang));
            float thread = n3(vec3(k * 3.4, fall)), fine = n3(vec3(k * 8.0, fall * 1.7 + 4.0));
            float ragged = R * (.93 + .20 * (thread - .5) + .10 * (fine - .5));
            float body = ramp(ragged, ragged * .86, bb) * ramp(B.y - 8.0, B.y - 2.0, w.y + 2.0) * veil_, q = bb / max(ragged, .01);
            float core = 1.0 - ramp(.30, .86, q), veins = ramp(.38, .62, thread * .6 + fine * .4);
            vec3 c = mix(vec3(.10, .10, .95) + vec3(.22, .75, 1.9) * veins, vec3(3.6, 4.2, 5.2), core * (.80 + .20 * veins));
            c = mix(c, mix(vec3(4.4, 4.8, 5.6), vec3(4.9, 3.5, 6.2), grow), grow * grow * .55 * (1.0 - q * .6)); // (its core goes a little purple as it grows)
            em = mix(em, c * (1.0 + .6 * grow + .8 * bore), body);
            col *= 1.0 - body;
        }
        float halo = exp(-max(bb - R * .8, 0.0) / (3.2 + 1.5 * power)) * .5 * seen * grounded * ramp(0.0, 14.0, sa * sqrt(dl)) * veil_, rh = max(bb, 6.0) / sqrt(dl);
        halo += (1.0 - high_) * (.09 + .12 * grow) * exp(-max(bb - R, 0.0) / (20.0 + 26.0 * grow)) * max(atan((min(dist, 1.0e5) - sa) / rh) + atan(sa / rh), 0.0) / 3.1416 * exp(-max(B.y - 1.0 - low_, 0.0) / 40.0);
        em += mix(vec3(.14, .30, 1.0), vec3(.34, .24, 1.0), grow) * halo * (1.0 + .5 * grow) * power;
        // (its far end, straight up along it: no point, but light, the source high over the clouds shining down through them)
        if (d.y > 0.0) {
            float off_ = sqrt(dl) / d.y;
            em += mix(vec3(.42, .60, 1.40), vec3(.72, .60, 1.45), grow) * (1.3 * exp(-off_ / .05) + .40 * exp(-off_ / .20)) * power * near2 * step(5000.0, dist) * ramp(HIT - .1, HIT + .5, t);
        }
        float ld = sqrt(dl), wide = sqrt(bb * bb + 30.0 + 2500.0 * high_);
        // (thinner the higher: summed up the ray to two heights, not dimmed by how high it passes the beam, which overhead is any height at all and
        // drew a hard edge across the sky there)
        float far_ = min(dist, 2500.0), up_ = 1.0 / max(d.y, 1e-4), s1 = d.y > 0.0 ? min(far_, max(230.0 - o.y, 0.0) * up_ + 40.0) : far_, s2 = d.y > 0.0 ? min(far_, max(650.0 - o.y, 0.0) * up_ + 40.0) : far_, a0 = atan(sa * ld / wide);
        float air = (.6 * atan((s1 - sa) * ld / wide) + .4 * atan((s2 - sa) * ld / wide) + a0) / (wide * ld);
        em += vec3(.16, .25, .78) * max(air, 0.0) * power * .95;
        // Where it strikes: spray and glare, hot against its blue.
        vec3 tf = B + vec3(0, 1.0, 0) - o;
        float sf = dot(tf, d), rf = length(tf - d * sf);
        if (sf > 0.0) em += (vec3(1.6, .62, .18) * exp(-rf / 3.0) * .25 + vec3(2.0, 2.2, 2.6) * exp(-rf * rf / (14.0 + 24.0 * grow)) * .6) * power * ramp(-12.0, 3.0, dist - sf); // (kept small: no ring carried round with it)
    }

    // ---- the molten rock it melts at its foot and flings round ---------------------------------------------------------------------
    if (table && t > HIT && t < UP + 4.3) {
        vec4 ml = melt(o, d, dist, p, !sky && !crown, B, R, grow, bore, power, t, sa, bb, dl);
        col *= 1.0 - ml.w;
        em = em * (1.0 - .8 * ml.w) + ml.xyz;
    }

    if (table && t > HIT && t < UP + 2.9) {
        vec3 wk = around(o, d, B, R, grow, t, dist, sa, bb, power);
        if (t > LOCK && t < UP + .8) wk += threads(o, d, B, R, t, dist, sa, bb);
        em = em * (1.0 - cross_) + wk;
    }

    // ---- lightning --------------------------------------------------------------------------------------------------------------
    if (table && t > HIT && t < UP + 10.0) {
        float distb = dist;
        vec3 db = d;
        int n_ = int(f(BOLTS));
        for (int b = 0; b < n_; b++) {
            int at = BOLTS + 4 + b * GROUP;
            vec3 m = vec3(f(at), f(at + 1), f(at + 2)) - o;
            float kind = f(at + 7), reach = kind > .5 ? 1.5 : 9.0, rad = f(at + 3) + reach, along = dot(m, db);
            if (along < -rad || dot(m, m) - along * along > rad * rad) continue;
            int first = int(f(at + 4)), last = first + int(f(at + 5));
            float core = 0.0, best = 1e9, glow = 0.0;
            vec3 hotc = vec3(0);
            for (int c = first; c < last; c++) {
                int q = CHUNKS + c * CHUNK;
                vec3 cm = vec3(f(q), f(q + 1), f(q + 2)) - o;
                float cr = f(q + 3) + reach, ca = dot(cm, db);
                if (ca < -cr || dot(cm, cm) - ca * ca > cr * cr) continue;
                float lum = f(q + 4), w0 = f(q + 5), w1 = f(q + 6);
                vec3 p0 = vec3(f(q + 8), f(q + 9), f(q + 10)) - o;
                for (int i = 1; i < 9; i++) {
                    vec3 p1 = vec3(f(q + 8 + 3 * i), f(q + 9 + 3 * i), f(q + 10 + 3 * i)) - o;
                    if (kind < .5 || (i & 1) == 1) {
                        vec3 e = p1 - p0;
                        float ed = dot(e, db), ee = dot(e, e), pd = dot(p0, db), pe = dot(p0, e);
                        float u = clamp((ed * pd - pe) / max(ee - ed * ed, 1e-5), 0.0, 1.0);
                        vec3 v = p0 + e * u;
                        float z = dot(v, db);
                        if (z > .3 && z < distb + .6) {
                            float r = length(v - db * z);
                            if (kind < .5) {
                                float wide = mix(w0, w1, (float(i) - 1.0 + u) / 8.0) * .11 + z * .00095, x = r / wide;
                                core = max(core, lum * min(w0 + .25, 1.0) * exp(-x * x));
                                glow = max(glow, lum * w0 * (.95 / (1.0 + r * r * 1.1) + .26 / (1.0 + r * r * .10)) * (1.0 - ramp(reach * .35, reach, r)));
                            } else {
                                float thin = w1 * .45, wide = max(thin, z * .0011), x = r / wide; // (w0: how far it has cooled; thin and sharp, a pixel at least)
                                vec3 sc = mix(mix(vec3(5.0, 4.4, 3.6), vec3(4.2, 2.2, .7), smoothstep(0.0, .35, w0)), vec3(2.2, .40, .05), smoothstep(.35, .8, w0));
                                hotc += lum * (1.0 - .55 * u) * (thin / wide) * sc * (exp(-x * x * 1.6) * 1.5 + .06 / (1.0 + x * x * .6) * (1.0 - ramp(.2, .8, r)));
                            }
                        }
                    }
                    p0 = p1;
                }
            }
            emB += vec3(4.6, 4.7, 5.6) * core + vec3(.42, .34, 1.25) * glow + hotc;
            // (the glare where it lands)
            float struck = f(at + 11);
            if (struck > .01 && kind < .5) {
                vec3 tf = vec3(f(at + 8), f(at + 9) + .6, f(at + 10)) - o;
                float sf = dot(tf, db), rf = length(tf - db * sf);
                if (sf > 0.0) emB += struck * (vec3(1.6, 1.6, 2.6) * exp(-rf * rf / 2.2) + vec3(.30, .26, .9) * exp(-rf / 3.5)) * ramp(-3.0, 1.5, distb - sf);
            }
        }
    }

    // ---- the burst, then the steam ------------------------------------------------------------------------------------------------
    if (up > 0.0 && locked) {
        vec3 tf = C + vec3(0, 6.0 + 18.0 * ramp(0.0, .5, up), 0) - o;
        float sf = dot(tf, d), rf = length((tf - d * sf) * vec3(1, .6, 1));
        em += vec3(1.5, .42, .10) * exp(-up / .5) * .22 * exp(-rf / 46.0) * ramp(-60.0, 20.0, dist - sf);
        em += vec3(3.0, 1.25, .35) * exp(-rf / (9.0 + 20.0 * up)) * exp(-up * 7.0) * 1.5 * ramp(-40.0, 10.0, dist - sf); // (a brief flash)

    }

#endif

#if STAGE == 2
    if (table && t > HIT) {
        vec4 sc, se;
        smokeAt(dist, sc, se);
        col = col * sc.w + sc.xyz;
        em *= se.y;
        emB *= se.z;
    }
#else
#if STAGE == 1
    col = vec3(0); em = vec3(1); emB = vec3(1);
    float through = 1.0; // (how much of what is behind it all comes through)
#endif
    // ---- the trench smoulders: smoke rises where the beam has been, leaning in the wind ----------------------------------------------
    if (table && t > HIT + .8 && t < END - 1.0) {
        float iy = 1.0 / (abs(d.y) < 1e-5 ? 1e-5 : d.y), gy = B.y;
        float y0 = (gy - 6.0 - o.y) * iy, y1 = (gy + 52.0 - o.y) * iy;
        vec2 bx0 = (vec2(-158.0) - o.xz) / mix(d.xz, vec2(1e-5), lessThan(abs(d.xz), vec2(1e-5))), bx1 = (vec2(158.0) - o.xz) / mix(d.xz, vec2(1e-5), lessThan(abs(d.xz), vec2(1e-5)));
        float a = max(max(min(y0, y1), 0.0), max(min(bx0.x, bx1.x), min(bx0.y, bx1.y)));
        float b = min(min(max(y0, y1), dist), min(min(max(bx0.x, bx1.x), max(bx0.y, bx1.y)), a + 220.0));
        if (a < b) {
            const int N = STAGE == 1 ? 20 : 12;
            float ds = (b - a) / float(N), tr = 1.0, fade = 1.0 - ramp(UP + 8.0, END - 1.0, t);
            vec3 sum = vec3(0), amb = (lin(clamp(frame.fog_color.rgb, 0.0, 1.0)) * .40 + .025) * mix(vec3(1), vec3(.52, .48, .62), dark) * mix(.35, 1.0, day);
            for (int i = 0; i < N && tr > .05; i++) {
                vec3 q = o + d * (a + ds * (float(i) + dither));
                float g = gnd(q.xz), hy = q.y - g;
                if (hy < -2.0 || hy > 52.0) continue;
                vec2 w = passed(q.xz - vec2(.75, .45) * max(hy, 0.0) * .5, t);
                if (w.x > 20.0 || w.y < 0.0) continue;
                float rise = 4.0 + w.y * 3.2;
                float den = exp(-w.x / (5.0 + w.y * .6)) * ramp(.08, .9, w.y) * exp(-w.y / 18.0) * exp(-max(hy, 0.0) / rise) * fade;
                den *= ramp(.47, .76, fbm(vec3(q.x, q.y - t * 3.0, q.z) * .11, 3)) * .60;
                if (den < .002) continue;
                float ab = 1.0 - exp(-den * ds);
                vec3 glow = vec3(1.4, .40, .09) * exp(-w.y / 6.0) * exp(-max(hy, 0.0) / 6.0) * .8;
                sum += tr * ab * (amb * .30 * vec3(.85, .80, .80) + glow);
                tr *= 1.0 - ab;
            }
            col = col * tr + sum;
            em *= tr;
            emB *= sqrt(tr);
#if STAGE == 1
            through *= tr;
#endif
        }
    }

    // ---- the crater's smoke: it gathers from when the beam's power starts to climb, a low bank round its foot at first (trailing it while
    // it is dragged), heaping up into one big dark mass over the crater by the time it stops and bores; the plume boils up out of it as the
    // beam cuts off. Then the crater sits hidden in it: the arcs leaping tip to tip light it from inside, each a flash that shows the spikes
    // as black shapes against it, the floor and the spikes' feet still glowing through it in soft shapes. The discharge (REVEAL) throws it
    // out and up in a ring that lifts off the land like a curtain and spreads overhead, thinning only as it spreads; the plume's foot lifts.
    if (table && t > HIT + 1.6 && t < END - .3) {
        float acc = ramp(HIT + 1.6, LOCK + 1.2, t), bite = ramp(LOCK - .3, UP, t), after = max(up, 0.0), sp = 1.0 - exp(-after / 3.0);
        float a_ = t - REVEAL;
        smO = footAt(t - .7).xyz - vec3(0, 1, 0);
        float tl = 1.0 - ramp(LOCK, UP - .1, t); // (drawn in over the crater as the beam bores there)
        smT1 = (footAt(t - 1.7).xz - smO.xz) * tl; smT2 = (footAt(t - 3.2).xz - smO.xz) * tl;
        smTail = max(length(smT1), length(smT2));
        smT = t; smUp = up;
        smReach = 10.0 + 30.0 * acc + 16.0 * bite + 2.0 * sp;
        smRoof = 5.0 + 12.0 * acc + 26.0 * bite + 14.0 * sp;
        smK = clamp(min(smReach, smRoof * 1.6) / 40.0, .3, 1.0);
        smSig = (.05 + .065 * bite) * ramp(0.0, .2, acc) * (1.0 - ramp(END - 7.0, END - .5, t));
        smPhB = vec2(cos(1.7 + .05 * t), sin(1.7 + .05 * t)); smPhC = vec2(cos(1.1 - .04 * t), sin(1.1 - .04 * t));
        smM = 0.0; smAs = 0.0; smPush = 0.0; smRise = 0.0; smLift = 0.0; smCol = up > 0.0;
        smRr = 0.0; smYr = 0.0; smWr = 1.0; smWy = 1.0;
        smHt = 22.0 + 140.0 * (1.0 - exp(-after / 5.5));
        smWide = 10.0 + 10.0 * ramp(0.0, 5.0, up);
        if (a_ > 0.0) {
            float e = 1.0 - exp(-a_ / .45), e2 = 1.0 - exp(-a_ / 5.0);
            smM = smoothstep(0.0, .3, a_); smAs = smM * (.75 + .25 * e2);
            smRr = 28.0 + 44.0 * e + 26.0 * e2; smYr = 18.0 + 24.0 * e + 40.0 * e2 + 1.2 * a_;
            smWr = 22.0 + 18.0 * e2; smWy = 16.0;
            smPush = (smRr - 28.0) * smM; smRise = (smYr - 18.0) * smM;
            smLift = 50.0 * e + 40.0 * e2; smWide += 24.0 * e2;
            smSig *= clamp(9856.0 / (smRr * smWr * smWy), .1, 1.0); // (thinner only as it spreads)
        }
        float RB = smReach * 1.1 + 22.0 + smTail, YT = smRoof * 1.1 + 22.0;
        if (smM > 0.0) { RB = max(RB, smRr * (1.0 + .26 * smAs) + smWr * (1.0 + .5 * smAs) + 34.0 * smAs + 34.0); YT = max(YT, smYr + 31.0 * smAs + smWy * (1.0 + 4.5 * smAs) + 34.0); }
        if (smCol) { RB = max(RB, (smWide + .26 * smHt) * 2.1 + .22 * smHt + 24.0); YT = max(YT, smHt + 24.0); }
        vec2 co = o.xz - smO.xz;
        float dq = max(dot(d.xz, d.xz), 1e-7), B_ = dot(co, d.xz), C_ = dot(co, co) - RB * RB, disc = B_ * B_ - dq * C_;
        if (disc > 0.0 && smSig > 1e-4) {
            float sq = sqrt(disc), ta = (-B_ - sq) / dq, tb = (-B_ + sq) / dq, iy = 1.0 / (abs(d.y) < 1e-5 ? 1e-5 : d.y);
            float y0 = (smO.y - 26.0 - o.y) * iy, y1 = (smO.y + YT - o.y) * iy;
            ta = max(max(ta, min(y0, y1)), 0.0);
            tb = min(min(tb, max(y0, y1)), dist);
            if (ta < tb) {
                // (the lights in it: the arcs, each round where it is; the discharge, a ring of light through every tip)
                smN = 0;
                if (t > UP && t < REVEAL + 5.0) {
                    int n_ = int(f(BOLTS));
                    for (int b = 0; b < n_ && smN < 6; b++) {
                        int at = BOLTS + 4 + b * GROUP;
                        float lum = f(at + 11);
                        if (f(at + 7) > .5 || lum < .02) continue;
                        smL[smN++] = vec4(f(at + 8), f(at + 9), f(at + 10), lum);
                    }
                }
                float dis = discharge(a_);
                vec2 ring = vec2(f(BOLTS + 2), f(BOLTS + 3));
                if (ring.x < 1.0) ring = vec2(52.0, 22.0);
                float floorH = up > 0.0 ? exp(-after / 8.0) * (1.0 - .8 * ramp(REVEAL, REVEAL + 9.0, t)) : 0.0;
                float glowOn = up > 0.0 ? 1.0 - ramp(REVEAL + 4.0, REVEAL + 8.0, t) : 0.0;
                float pon = ramp(0.0, .4, power), hole = mix(3.0, 2.0, bite), under = up > 0.0 ? 0.0 : bite;
                vec3 amb = (lin(clamp(frame.fog_color.rgb, 0.0, 1.0)) * .40 + .025) * mix(vec3(1), vec3(.52, .48, .62), dark) * mix(.35, 1.0, day);
                float tt = ta + 1.5 * dither, tr = 1.0, tear = .9 * ramp(REVEAL + .8, REVEAL + 7.0, t);
                vec3 sum = vec3(0);
                for (int i = 0; i < 72 && tt < tb && tr > .02; i++) {
                    vec3 w = o + d * tt, q = w - smO;
                    smRing(q.xz);
                    float d0 = smBase(q);
                    if (d0 > 30.0 + 8.0 * smAs) { tt += d0 - 24.0 - 8.0 * smAs; continue; } // (empty air: leap on, short of where a lump could reach)
                    float st = max(2.5, tt * .016) * (.75 + .5 * dither);
#if STAGE == 1
                    st *= 1.3 * mix(1.8, 1.0, smoothstep(.1, .6, tr)); // (longer steps where little more can show; the join lays the grain of it flat)
#endif
                    vec4 sd = smSdf(q, d0);
                    float rd = clamp(-sd.x / sd.z, 0.0, 1.0);
                    float den = rd * mix(clamp(.15 + 1.7 * sd.w, 0.0, 1.0), 1.0, rd * rd) * ramp(3.0, 26.0, tt); // (thin round the eye)
                    float rb = length(w.xz - B.xz), rax = max(rb - R * .8, 0.0);
                    den *= mix(1.0, mix(.12, 1.0, ramp(R, R * hole + 2.0, rb)), pon); // (the beam's heat holds it off itself)
                    if (tear > 0.0 && den > .002) {
                        // (spread overhead, it tears into clots and wisps with the sky between, never a flat ceiling)
                        float mt = n3(w / 13.0 + vec3(t * .05, -t * .04, 0)) * .65 + n3(w / 5.0 - vec3(0, t * .1, 0)) * .35;
                        den *= mix(1.0, clamp(2.2 * mt - .55, 0.0, 1.0), min(tear * mix(1.3, .7, smLob), 1.0)); // (torn most on its thin sides)
                    }
                    if (smAs > 0.0 && den > .002) // (thick and dark on its fat sides, thin veils on its thin; denser cores and lighter patches through it)
                        den *= mix(1.0, mix(.3, 1.0, smoothstep(.06, .4, smLob)) * mix(.6, 1.3, smLob) * (.5 + n3(w / 26.0 + vec3(1.3, -t * .06, 4.2))), smAs);
                    if (den > .002) {
                        vec3 qc = w - C;
                        float rc = length(qc.xz), yy = max(q.y, 0.0), rq = length(q.xz);
                        // (lit from over it: its tops and the outsides of its lumps; deep in it and in its creases dark)
                        float sky_ = exp(-clamp((8.0 - smBase(q + vec3(0, 12, 0))) / 24.0, 0.0, 1.0) * 2.2);
                        float ao = (.55 + .45 * sd.y) * (1.0 - .5 * clamp(-d0 / 30.0, 0.0, 1.0));
                        vec3 c = amb * vec3(.30, .27, .29) * (.35 + .85 * sky_) * ao;
                        vec3 L = vec3(0);
                        for (int k = 0; k < smN; k++) {
                            vec3 v = smL[k].xyz - w;
                            float q2 = dot(v, v);
                            L += vec3(.95, 1.0, 1.9) * smL[k].w * 1500.0 / (150.0 + q2) * exp(-sqrt(q2) * .015) / (1.0 + 4.0 * dis); // (in the discharge, the ring's light below has them)
                        }
                        if (dis > 0.0) {
                            float dr = length(vec2(rc - ring.x, qc.y - ring.y));
                            L += vec3(1.0, 1.05, 2.0) * dis * 320.0 / (80.0 + dr * dr) * exp(-dr * .03);
                        }
                        // (the floor still molten under it, and the spikes still hot: their light spread through it in soft shapes)
                        L += vec3(1.5, .48, .12) * floorH * (exp(-max(qc.y + 3.0, 0.0) / 12.0) * (1.0 - smoothstep(CRATER_R - 14.0, CRATER_R + 6.0, rc)) * 1.8
                            + 2200.0 / (2500.0 + dot(qc, qc)) * .22 * (1.0 - .6 * sky_) * smM); // (and once it is thrown off, its underside lit by the crater's glow)
                        if (glowOn > 0.0 && rc > 24.0 && rc < 86.0 && qc.y > -12.0 && qc.y < 56.0) {
                            float oc = crownOcc(qc);
                            if (oc > .01) L += hot(crownHeat(qc, t)) * oc * 3.5 * glowOn;
                        }
                        // (while the beam is on: its light, violet near it; the molten floor's orange low down; the burst)
                        if (pon > 0.0 || burst > .01 || under > 0.0) {
                            L += vec3(1.1, .84, 2.5) * power * (exp(-rax / 5.0) * .7 + exp(-rax / 18.0) * .22 + .8 / (rax + 14.0)) * exp(-max(q.y - 2.0, 0.0) / (smRoof * 1.4));
                            L += vec3(3.0, .96, .24) * (under * exp(-yy / 6.0) * ramp(smReach, smReach * .4, rq) * .7 + pon * exp(-rax / 7.0) * exp(-yy / 5.0) * .5)
                                + vec3(3.2, 1.0, .24) * burst * exp(-rq / 40.0) * exp(-yy / 20.0);
                        }
                        c += L * .5 * (.4 + .6 * sd.y);
                        float al = 1.0 - exp(-den * smSig * st);
                        sum += tr * al * c;
                        tr *= 1.0 - al;
                    }
                    // (outside it, closing in on its edge in short steps, so its fine edge is not lost as grain; through it, the long ones)
                    tt += sd.x > 0.0 ? max(.55 * sd.x, .3 * st + .25) : st;
                }
                // (the beam's light coming through it from inside: a wide soft violet over where the beam stands in it)
                sum += vec3(.34, .26, .85) * power * (1.0 - tr) * exp(-bb / (R * 2.2 + 6.0)) * .16 * ramp(0.0, 40.0, sa * sqrt(dl)) * exp(-max(sa - dist, 0.0) / 24.0) * exp(-max(B.y - o.y - d.y * sa, 0.0) / 24.0) * exp(-max(o.y + d.y * sa - smO.y - smRoof, 0.0) / 12.0);
                col = col * tr + sum;
                em *= mix(1.0, tr, .92);
                emB *= sqrt(tr);
#if STAGE == 1
                through *= tr;
#endif
            }
        }
    }

    // ---- the dust thrown along the ground: by the blow as it lands, softer ones as the beam is dragged, the eruption's ----------------
    if (table && t > HIT && t < UP + 7.0) {
        vec3 amb = (lin(clamp(frame.fog_color.rgb, 0.0, 1.0)) * .40 + .03) * mix(vec3(1), vec3(.55, .50, .62), dark) * mix(.35, 1.0, day) * vec3(.95, .88, .80);
        vec4 r = dust(o, d, dist, footAt(HIT).xyz, t - HIT, 95.0, .7, dither, amb, B, power);
        col = col * r.w + r.xyz;
#if STAGE == 1
        through *= r.w;
#endif
        em *= r.w;
        for (int k = 0; k < 3; k++) {
            float k0 = floor((t - HIT - .9) / .7) - float(k), s0 = HIT + .9 + .7 * k0;
            if (k0 < 0.0 || s0 > LOCK - .5) continue;
            vec4 X = footAt(s0);
            if (X.w < .5) continue;
            r = dust(o, d, dist, X.xyz, t - s0, 30.0, .3, fract(dither + .37 * float(k)), amb, B, power);
            col = col * r.w + r.xyz;
#if STAGE == 1
            through *= r.w;
#endif
            em *= r.w;
        }
        if (locked && up > 0.0) {
            r = dust(o, d, dist, C, up, 150.0, .8, fract(dither + .61), amb, B, power);
            col = col * r.w + r.xyz;
#if STAGE == 1
            through *= r.w;
#endif
            em *= r.w;
            emB *= r.w;
        }
    }
    // (the discharge's blast along the ground: a low ring of dust and ash thrown out from under the crown)
    if (table && locked && t > REVEAL && t < REVEAL + 6.0) {
        vec3 amb = (lin(clamp(frame.fog_color.rgb, 0.0, 1.0)) * .40 + .03) * mix(vec3(1), vec3(.55, .50, .62), dark) * mix(.35, 1.0, day) * vec3(.85, .82, .80);
        vec4 r = dust(o, d, dist, C, (t - REVEAL) * 1.6, 120.0, .55, fract(dither + .23), amb, B, 0.0);
        col = col * r.w + r.xyz;
#if STAGE == 1
        through *= r.w;
#endif
        em *= r.w;
        emB *= r.w;
    }
#endif
#if STAGE == 1
    _fs2p_location0 = vec4(col, through);
    _fs2p_location1 = vec4(min(dist, 6.0e4), em.x, emB.x, 0);
#else
    // ---- the lens: the beam is far brighter than the eye or a camera can take, so while it is on it flares in the glass; a kick as it
    // strikes, a low steady glare as it is steered, then more and more as it stops and grows, breaking up as it overloads; gone with it ----
    if (table && t > HIT && t < UP + .15) {
        float gw = ramp(LOCK - .3, UP - .1, t), kick_ = exp(-(t - HIT) * 5.5), off = 1.0 - ramp(UP - .04, UP + .12, t);
        float g = gw * gw * off;
        vec3 S0 = (locked ? C : B) + vec3(0, 2.5 + 4.0 * gw, 0) - o;
        // Bloom: a swelling light round the foot, washing over the crater and the spikes building in it.
        float sS = dot(S0, d), rS = length(S0 - d * sS);
        if (sS > 0.0 && g > 0.0) {
            float near_ = ramp(-30.0, 10.0, dist - sS + 20.0), behind_ = crown ? 1.0 - .84 * ramp(1.0, 9.0, sS - dist) : 1.0; // (behind the spikes: they stand dark against it, only a little of it spilling round them)
            float gb_ = g * behind_ * ramp(0.0, .35 * length(S0), sS); // (gone by degrees towards the back of the eye, not cut)
            vec3 bc = mix(vec3(.55, .42, 1.7), vec3(1.7, 1.35, 2.6), gw);
            em += bc * gb_ * (exp(-rS / (3.0 + 6.0 * gw)) * 2.0 + exp(-rS / (8.0 + 9.0 * gw)) * .30) * mix(.55, 1.0, near_);
            col = mix(col, col * .45 + vec3(.55, .45, 1.0) * .40, gb_ * .40 * exp(-rS / (6.0 + 8.0 * gw)));
        }
        // Where it flares from and how much of it shows: worked out by the game (PsFlare), which remembers it from frame to frame, so it glides
        // up and down the beam and dims by degrees as trees, ridges and the spikes pass before it. Looked for here it could only jump.
        float asp = frame.resolution.x / frame.resolution.y, seenS = f(14);
        vec4 cs = frame.projection * (frame.view * vec4(S0.x, f(13) + 4.0 * gw - o.y, S0.z, 1.0));
        vec2 sp = cs.xy / max(cs.w, 1e-3);
        seenS *= cs.w > 0.0 ? ramp(1.0, .86, max(abs(sp.x), abs(sp.y))) : 0.0;
        if (seenS > .004) {
            float over = ramp(.55, 1.0, gw), fk = floor(t * 34.0);
            // (its strength: it breathes with the beam, and stutters as it overloads)
            float fl = off * seenS * (.36 + .18 * grow + .9 * kick_ + 1.5 * gw * gw) * (1.0 + (.10 + .10 * over) * (n2(vec2(t * 13.0, 3.0)) * 2.0 - 1.0)) * (1.0 - .22 * over * step(.78, h1(fk)));
            vec2 dv = (ndc - sp) * vec2(asp, 1.0);
            float rr = length(dv), ax = abs(dv.x), px_ = 2.0 * frame.resolution.w;
            vec3 lf = vec3(1.7, 1.5, 2.4) * exp(-rr * (26.0 - 14.0 * gw)) * (crown && gw > 0.0 ? .45 : 1.0);
            // The streak an anamorphic lens draws across: not a line but a spindle of light, thick and soft where it leaves the glare and drawing
            // to nothing, made of fine strands that come and go along it, the two sides uneven, its colours parted a little up and down.
            // (a straight line there looks flat)
            float side_ = dv.x < 0.0 ? 1.0 : 2.0, reach = (.26 + .30 * grow + .85 * gw * gw + .7 * kick_) * mix(1.0, .75 + .5 * h1(side_ + 77.0 + floor(mod(f(7), 61.0))), ramp(0.0, .25, ax)), u = ax / reach;
            if (u < 3.6) {
                float thick = (.034 + .040 * gw + .015 * kick_) * exp(-u * .85) + 1.2 * px_, y_ = dv.y;
                // (strands: noise drawn out along it, each fading in and out on its way, spreading from the glare)
                float yn = y_ / thick, s1 = n2(vec2(yn * 3.1 + 40.0, dv.x * 3.0 + side_ * 9.0 + t * .15)), s2 = n2(vec2(yn * 6.7 + 90.0, dv.x * 6.0 - side_ * 5.0 - t * .25));
                float strand = mix(1.0, .25 + 1.5 * ramp(.25, .80, s1 * .6 + s2 * .4), .85 * ramp(.0, .25, u));
                vec3 e = (vec3(yn) + vec3(-1.0, 0.0, 1.0) * .45 * ramp(.05, .8, u));
                vec3 sheet = exp(-e * e * 1.6) * .42 + exp(-e * e * 14.0) * .5 * exp(-u * 3.4);
                vec3 run = mix(vec3(1.7, 1.6, 2.3), mix(vec3(.34, .46, 1.9), vec3(.70, .24, 1.45), ramp(.4, 1.6, u)), ramp(.0, .30, u));
                lf += run * sheet * strand * exp(-u * 1.7) * ramp(3.6, 2.0, u) * .85;
            }
            // The star: a short, soft, uneven spread of light close round the core (no thin lines across the picture; broad enough that none reads as one, on black ground too).
            float an = atan(dv.y, dv.x) + .10 * sp.x, half_a = .13 + .10 * exp(-rr * 9.0);
            vec3 star = vec3(0);
            float near_k = floor(an / .448799 + .5);
            for (int k = -1; k < 2; k++) {      // (fourteen of them; only those this side of it can reach here)
                float a = mod(near_k + float(k) + 14.0, 14.0), th = (a + .7 * (h1(a + 40.0) - .5)) * .448799, dA = abs(mod(an - th + 3.14159265, 6.2831853) - 3.14159265);
                float len = (.07 + .20 * h1(a + 60.0)) * (.30 + .25 * grow + .85 * gw + .4 * kick_) * (.88 + .24 * n2(vec2(t * 5.0, a * 7.0)));
                float e = dA / half_a;
                star += exp(-e * e) * (.35 + .65 * h1(a + 80.0)) * exp(-vec3(rr) / (len * vec3(1.18, .98, .86)) * 2.6);
            }
            lf += vec3(1.0, .88, 1.7) * star * .085;
            if (fl > .02) {
                // A ring of colours round it, only some of it catching.
                float rg = .52 + .10 * gw, some_ = ramp(.35, .8, n2(vec2(an * 1.6 + 9.0, 2.0)));
                vec3 rx = (vec3(rr) - rg * vec3(1.035, 1.0, .965)) / .020;
                lf += exp(-rx * rx) * vec3(.55, .42, 1.0) * some_ * .07;
                // Ghosts: the iris itself, thrown back between the lens's glasses along the line through the picture's middle, seven-sided, brighter
                // at the rim, their edges parted into colours.
                for (int k = 0; k < 6; k++) {
                    float a = float(k), at2 = k == 0 ? .52 : k == 1 ? -.28 : k == 2 ? -.46 : k == 3 ? -.83 : k == 4 ? -1.22 : -1.75, sz = k == 0 ? .035 : k == 1 ? .022 : k == 2 ? .075 : k == 3 ? .040 : k == 4 ? .150 : .260;
                    vec2 gv = (ndc - sp * at2) * vec2(asp, 1.0);
                    float gl = length(gv);
                    if (gl > sz * 1.3) continue;
                    float ga = mod(atan(gv.y, gv.x) + .3, .8975979) - .44879895, gr = gl * cos(ga) / (sz * .901);
                    vec3 e = vec3(gr) * vec3(.965, 1.0, 1.035), disc = 1.0 - smoothstep(vec3(.66), vec3(1.06), e), rim = disc * smoothstep(vec3(.35), vec3(.90), e);
                    vec3 tint = mix(vec3(.30, .34, 1.1), vec3(.85, .38, 1.1), h1(a + 9.0));
                    lf += tint * (disc * .45 + rim * .8) * (k > 3 ? .026 : .062);
                }
                // What is on the glass, far out of focus: a few flecks in uneven clusters, no two alike (each its own size, stretch, turn, lumpy
                // outline, blur and strength; the big ones the faintest), and the haze of an old wipe. They light up where the glare is on
                // them, on the side it comes from. Other flecks every strike.
                vec2 pg = ndc * vec2(asp, 1.0);
                float sd = floor(mod(f(7), 61.0)) * 5.0;
                vec3 glass = vec3(0);
                for (int k = 0; k < 27; k++) {
                    float a = float(k), m = float(k / 3) * 11.0 + sd;
                    bool own_ = k % 3 == 0;
                    vec2 c = vec2((h1(m + 101.0) - .5) * 2.1 * asp, (h1(m + 102.0) - .5) * 2.1);
                    if (own_ && dot(pg - c, pg - c) > .18) { k += 2; continue; } // (none of this cluster reaches here)
                    float b = a * 7.0 + sd, z = h1(b + 201.0), r0 = own_ ? .030 + .080 * z * z * z : .011 + .030 * z * z;
                    if (!own_) { float w = 6.2831853 * h1(b + 202.0); c += vec2(cos(w), sin(w)) * (.03 + .30 * h1(b + 203.0) * h1(b + 204.0)); }
                    vec2 v = pg - c;
                    if (dot(v, v) > 4.4 * r0 * r0) continue;
                    float w = 6.2831853 * h1(b + 205.0), cw = cos(w), sw = sin(w), sq = h1(b + 206.0), sx = 1.0 + (own_ ? .30 : .55) * sq * sq;
                    vec2 e = vec2((v.x * cw + v.y * sw) / sx, (v.y * cw - v.x * sw) * mix(1.0, sx, .4)) / r0;
                    float th = atan(e.y, e.x), p1 = 6.2831853 * h1(b + 207.0);
                    float q = length(e) * (1.0 + .11 * sin(2.0 * th + p1) + .08 * sin(3.0 * th - 2.3 * p1) + .045 * sin(5.0 * th + 4.1 * p1));
                    if (q > 1.5) continue;
                    float body = 1.0 - smoothstep(-.1 + .55 * h1(b + 208.0), 1.5, q);
                    body *= mix(1.0, .78 + .34 * smoothstep(.0, .9, q), h1(b + 209.0)) * (.68 + .64 * n2(e * 1.0 + a * 9.7));
                    float lit = .80 + .20 * dot(v, sp * vec2(asp, 1.0) - c) / (r0 * max(length(sp * vec2(asp, 1.0) - c), .05));
                    float op = (.22 + .78 * h1(b + 210.0) * h1(b + 211.0)) * mix(1.0, .50, ramp(.015, .09, r0));
                    glass += mix(vec3(.34, .36, 1.0), vec3(.66, .40, .86), h1(b + 212.0)) * body * op * max(lit, .15);
                }
                vec2 wp = vec2(pg.x * .87 + pg.y * .5, pg.y * .87 - pg.x * .5);
                float wipe = ramp(.46, .95, n2(vec2(wp.x * 1.1 + sd, wp.y * 3.6)) * .75 + n2(wp * 2.3 + 11.0 + sd) * .25);
                lf += (glass * .68 + vec3(.40, .35, .95) * wipe * .035) * exp(-rr * 1.25);
            }
            em += lf * fl;
            col = mix(col, vec3(.30, .26, .55), min(fl, 1.2) * .03 * exp(-rr * .6)); // (the veil: the picture loses a little contrast to it)
        }
    }
    if (table && locked) shock = discharge(t - REVEAL) * 1.1; // (the discharge: the payoff's one sudden beat, its light over everything)
    em += vec3(.6, .7, 1.0) * shock * .12 + emB;

    col = 1.0 - (1.0 - clamp(col, 0.0, 1.0)) * exp(-em);
    _fs2p_location0 = vec4(gam(col), 1.0);
#endif
}
