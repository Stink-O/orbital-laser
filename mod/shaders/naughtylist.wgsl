// Orbital Laser's post pass for the Naughty List (laser 26). As nuke.wgsl: built from shaders/strike.wgsl up to its
// fs_main less the other lasers' own functions, followed by this file, and set for this strike only. Its smoke is the
// Nuke's grown into something else. Validate with tools/check-shader.sh.
// [lean pass]

// ---- laser 26: the naughty list ----------------------------------------------------------------------------------
// The sleigh, Santa, the reindeer, the presents, the star and the big debris are real geometry the game draws first
// (client/NlClient): they are in the picture and the depth this reads, and never drawn here. What is: the moon they cross
// and the evening that comes over the land; nine beams at once, each its own colour, their land burning and cooling;
// the sleigh's furnace smoke; the thrown presents' blasts; the last one's fall and its burst, a mushroom like any bomb's
// for six seconds, whose stem then winds itself into red and white and whose cap lets its skirts down one under another
// into a burning fir tree, baubles alight inside the smoke; the star's glow; ash and snow coming down.
// The clock is NlClock.java's and the words are NlWords.java's and NlTable.java's: NlTableTest holds these to them.
const NL_LEN: f32 = 52.0;
const NL_MOON: f32 = 1.0;
const NL_MOON_IN: f32 = -1.75;       // (the clock starts at -3: NlClock.LEAD)
const NL_MOON_UP: f32 = -0.45;
const NL_DROP: f32 = 23.8;
const NL_HIT: f32 = 27.4;
const NL_BURST: f32 = 12.0;
const NL_STAR: f32 = 43.9;
const NL_TREE_H: f32 = 114.0;
const NL_STAR_Y: f32 = 78.5;       // the star's middle on the tree, over the target's ground (NlTree.star)
const NL_ARM: f32 = 210.0;
const NL_CRATER_R: f32 = 100.0;
const NL_V: f32 = 343.0;
const NL_G: f32 = 26.0;
const NL_THROWS: i32 = 10;
const NL_DUD: i32 = 9;
// The words: the live ones,
const NL_SLEIGH: u32 = 64u;
const NL_LAST: u32 = 68u;
const NL_STARW: u32 = 72u;
const NL_BEAM: u32 = 80u;
const NL_BEAM_W: u32 = 12u;
const NL_THROWN: u32 = 192u;
const NL_THROW_Y: u32 = 240u;
const NL_TRAIL: u32 = 304u;
const NL_TRAIL_W: u32 = 8u;
const NL_TRAILS: i32 = 24;
// and the pass's own (NlTable): the header (words 0 to 63), the land's heights, the sleigh's way, the last present's
// fall, the cuts, the throws, the baubles, the small debris.
const PL_HF: u32 = 512u;
const NL_WAY: u32 = 9736u;
const NL_FALL: u32 = 10600u;
const NL_CUT: u32 = 10744u;
const NL_CUT_W: u32 = 8u;
const NL_CUTS: i32 = 27;
const NL_ORN: u32 = 10960u;
const NL_ORNS: i32 = 32;
const NL_DB: u32 = 11088u;
const NL_DW: u32 = 8u;
const NL_DEBRIS: i32 = 165;
const NL_CLUMP: i32 = 5;
const NL_CLUMPS: i32 = 33;
const NL_DC: u32 = 12408u;
const NL_DC_W: u32 = 9u;
// The throws' times, places and sizes are in the header from here, five words each: t0, t1, x, z, size.
const NL_THR: u32 = 13u;

const PL_DM: f32 = 44.0;           // the most the cloud's lumps stand out of its smooth body
const PL_CHURN: f32 = 6.0;         // its lumps carried this long before they are let go
const NL_SC: f32 = 1.12;           // the size of its lumps

fn pl_w(i: u32) -> f32 {
    if (i >= arrayLength(&mod_data)) {
        return 0.0;
    }
    return bitcast<f32>(mod_data[i]);
}
// Whether the ray passes within `more` times its way off of ball `b` (NlNear), from the target at C.
fn nl_by(b: u32, C: vec3<f32>, rd: vec3<f32>, more: f32) -> bool {
    let r0 = pl_w(b + 3u);
    if (r0 <= 0.0) {
        return false;
    }
    let m = C + pl_v3(b);
    let r = r0 + more * (length(m) + r0);
    let q = m - rd * max(dot(rd, m), 0.0);
    return dot(q, q) < r * r;
}
fn pl_v3(i: u32) -> vec3<f32> {
    return vec3<f32>(pl_w(i), pl_w(i + 1u), pl_w(i + 2u));
}
fn pl_wind() -> vec3<f32> {
    return vec3<f32>(pl_w(3u), 0.0, pl_w(4u));
}
// The two sides of the strike's flags (Look's `.impact()`): 1 the cloud's shadow off, 2 the hard flashes off.
fn nl_flags() -> u32 {
    return u32(frame.mod_params[3].w + 0.5);
}
fn nl_soft() -> bool {
    return (nl_flags() & 2u) != 0u || pl_w(NL_STARW + 4u) > 0.5;
}
fn nl_rgb(c: u32) -> vec3<f32> {
    return srgb_to_linear(vec3<f32>(f32((c >> 16u) & 255u), f32((c >> 8u) & 255u), f32(c & 255u)) / 255.0);
}
fn nl_word(i: u32) -> u32 {
    if (i >= arrayLength(&mod_data)) {
        return 0u;
    }
    return mod_data[i];
}
fn smin(a: f32, b: f32, k: f32) -> f32 {
    let h = saturate(0.5 + 0.5 * (b - a) / k);
    return mix(b, a, h) - k * h * (1.0 - h);
}
fn smax(a: f32, b: f32, k: f32) -> f32 {
    return -smin(-a, -b, k);
}
fn ease5(u0: f32) -> f32 {
    let u = saturate(u0);
    return u * u * u * (u * (u * 6.0 - 15.0) + 10.0);
}
fn step5(a: f32, b: f32, x: f32) -> f32 {
    return ease5((x - a) / (b - a));
}
fn rot2(v: vec2<f32>, a: f32) -> vec2<f32> {
    let c = cos(a);
    let s = sin(a);
    return vec2<f32>(v.x * c - v.y * s, v.x * s + v.y * c);
}
// A ray against a box, camera-relative: the entry and exit distances.
fn pl_box(rd: vec3<f32>, lo: vec3<f32>, hi: vec3<f32>) -> vec2<f32> {
    let inv = 1.0 / select(rd, vec3<f32>(1.0e-6), abs(rd) < vec3<f32>(1.0e-6));
    let ta = lo * inv;
    let tb = hi * inv;
    let tmin = min(ta, tb);
    let tmax = max(ta, tb);
    return vec2<f32>(max(max(tmin.x, tmin.y), max(tmin.z, 0.0)), min(min(tmax.x, tmax.y), tmax.z));
}
// A ray against a ball: entry and exit, the exit before the entry when it misses.
fn nl_ball(rd: vec3<f32>, c: vec3<f32>, r: f32) -> vec2<f32> {
    let b = dot(rd, c);
    let q = c - rd * b;
    let h = r * r - dot(q, q);
    if (h <= 0.0) {
        return vec2<f32>(1.0, 0.0);
    }
    let s = sqrt(h);
    return vec2<f32>(max(b - s, 0.0), b + s);
}

// ---- the ways ----------------------------------------------------------------------------------------------------
fn nl_cr(p0: vec3<f32>, p1: vec3<f32>, p2: vec3<f32>, p3: vec3<f32>, f: f32) -> vec3<f32> {
    let f2 = f * f;
    let f3 = f2 * f;
    return 0.5 * (2.0 * p1 + (p2 - p0) * f + (2.0 * p0 - 5.0 * p1 + 4.0 * p2 - p3) * f2 + (3.0 * p1 - p0 - 3.0 * p2 + p3) * f3);
}
fn nl_samp(at: u32, n: i32, i: i32) -> vec3<f32> {
    return pl_v3(at + 3u * u32(clamp(i, 0, n - 1)));
}
// Where the sleigh was at t; and the last present on its way down.
fn nl_way(t: f32) -> vec3<f32> {
    let n = i32(pl_w(0u) + 0.5);
    let u = (t - pl_w(1u)) / max(pl_w(2u), 1.0e-3);
    let i = i32(floor(u));
    return nl_cr(nl_samp(NL_WAY, n, i - 1), nl_samp(NL_WAY, n, i), nl_samp(NL_WAY, n, i + 1), nl_samp(NL_WAY, n, i + 2), u - floor(u));
}
fn nl_fall(t: f32) -> vec3<f32> {
    let n = i32(pl_w(5u) + 0.5);
    let u = (t - pl_w(6u)) / max(pl_w(7u), 1.0e-3);
    let i = i32(floor(u));
    return nl_cr(nl_samp(NL_FALL, n, i - 1), nl_samp(NL_FALL, n, i), nl_samp(NL_FALL, n, i + 1), nl_samp(NL_FALL, n, i + 2), u - floor(u));
}
// Thrown present i's way: a parabola from the sleigh to where it lands.
fn nl_thrown(i: i32, t: f32) -> vec3<f32> {
    let b = NL_THR + 5u * u32(i);
    let t0 = pl_w(b);
    let t1 = pl_w(b + 1u);
    let p0 = nl_way(t0);
    let p1 = vec3<f32>(pl_w(b + 2u), pl_w(NL_THROW_Y + u32(i)), pl_w(b + 3u));
    let u = clamp((t - t0) / max(t1 - t0, 0.1), 0.0, 1.0);
    let T = t1 - t0;
    // (over the ground it is carried on by the sleigh's speed, the air holding it back: NlGeo.carried)
    let c = (1.0 - exp(-0.35 * u * T)) / (1.0 - exp(-0.35 * T));
    return vec3<f32>(mix(p0.x, p1.x, c), mix(p0.y, p1.y, u) + 17.0 * T * T * u * (1.0 - u), mix(p0.z, p1.z, c));
}
// The colour of present i's blast.
fn nl_pcol(i: i32) -> vec3<f32> {
    let k = i % 5;
    if (k == 0) {
        return vec3<f32>(1.0, 0.05, 0.04);
    }
    if (k == 1) {
        return vec3<f32>(0.05, 0.8, 0.2);
    }
    if (k == 2) {
        return vec3<f32>(1.0, 0.55, 0.08);
    }
    if (k == 3) {
        return vec3<f32>(0.12, 0.42, 1.0);
    }
    return vec3<f32>(0.85, 0.1, 0.6);
}

// ---- the land ----------------------------------------------------------------------------------------------------
fn pl_gref(r: f32, me: vec3<f32>, C: vec3<f32>, dme: f32) -> f32 {
    return mix(0.0, me.y - C.y, smoothstep(0.0, max(dme, 1.0), r));
}
// The land at q (level, from the target): its ground (from the target's) and how sheltered it is from the blast by the
// land between (0 to 1), from the heightfield, smoothly between its cells; `gref` until it is in.
fn pl_land(q: vec2<f32>, gref: f32) -> vec2<f32> {
    let nf = pl_w(PL_HF);
    if (nf < 2.0) {
        return vec2<f32>(gref, 0.0);
    }
    let n = u32(nf + 0.5);
    if (arrayLength(&mod_data) < PL_HF + 8u + n * n) {
        return vec2<f32>(gref, 0.0);
    }
    let R = pl_w(PL_HF + 1u);
    let step = 2.0 * R / (nf - 1.0);
    let fc = clamp((q + R) / step, vec2<f32>(0.0), vec2<f32>(nf - 1.001));
    let i0 = vec2<u32>(floor(fc));
    let t = fc - floor(fc);
    let b = PL_HF + 8u + i0.y * n + i0.x;
    let c = vec4<u32>(mod_data[b], mod_data[b + 1u], mod_data[b + n], mod_data[b + n + 1u]);
    let hv = vec4<f32>(c & vec4<u32>(0xffffu)) / 8.0 - 512.0;
    let sv = vec4<f32>((c >> vec4<u32>(16u)) & vec4<u32>(0xffu)) / 255.0;
    let g = mix(mix(hv.x, hv.y, t.x), mix(hv.z, hv.w, t.x), t.y);
    let sh = mix(mix(sv.x, sv.y, t.x), mix(sv.z, sv.w, t.x), t.y);
    let e = smoothstep(-step, 3.0 * step, max(abs(q.x), abs(q.y)) - R);
    return vec2<f32>(g, sh * (1.0 - e));
}
// The ground under the burst (from the target's), never over it.
fn pl_g0() -> f32 {
    return pl_w(NL_NEAR_G0);
}

// ---- the snow the front leaves lying as it goes over the land, till the real blocks are there (NlSnow lays them, a chunk at a time, some
// seconds later): drawn on what the picture shows of the land, in the same places and as deep, so all that changes as a chunk's own
// snow comes is that it stands up. NlSnowIn says which chunks have theirs. ------------------------------------------------------------
const NL_SNOWLIT: u32 = 232u;      // the light at full sky, as the game's lightmap has it (srgb; 0 0 0 not known)
const NL_SNOWHAZE: u32 = 235u;     // Distant Horizons' haze: its colour (0xRRGGBB + 1, 0 none), how far off (level) its land begins, and how much lies 32, 160 and 320 blocks past there
const NL_CAME: u32 = 22784u;       // a byte a chunk, NL_CHUNKS by NL_CHUNKS round the target's: 0 none yet, else when its own came
const NL_CHUNKS: i32 = 44;
// The client's own, once a frame (NlNear): the land's height under the burst; the sleigh's trail (the step its newest piece is on, a
// ball round it all, one round every six pieces, the pieces' ends); a ball round each smoking piece's trail; and round every four clumps
// of the small debris, each clump and each piece (.w 0: none of it).
const NL_NEAR_G0: u32 = 23268u;
const NL_NEAR_STEP: u32 = 23269u;
const NL_NEAR_TRAIL: u32 = 23270u;
const NL_NEAR_SIX: u32 = 23274u;
const NL_NEAR_NODE: u32 = 23298u;
const NL_NEAR_SMOKING: u32 = 23400u;
const NL_NEAR_FOUR: u32 = 23496u;
const NL_NEAR_CLUMP: u32 = 23532u;
const NL_NEAR_BIT: u32 = 23664u;
const NL_CAME_T0: f32 = 27.0;
const NL_CAME_DT: f32 = 0.1;
const NL_SNOW_R: f32 = 310.0;
// NlSnow's noise (RustMath.vnoise): the same for a block's column.
fn nl_vl(i: vec2<i32>, seed: u32) -> f32 {
    let u = bitcast<vec2<u32>>(i);
    return mh((u.x * 73856093u) ^ (u.y * 19349663u), seed, 77u);
}
fn nl_vn(b: vec2<i32>, scale: f32, seed: u32) -> f32 {
    let f = vec2<f32>(b) / scale;
    let i = floor(f);
    let t = f - i;
    let s = t * t * (3.0 - 2.0 * t);
    let c = vec2<i32>(i);
    return mix(mix(nl_vl(c, seed), nl_vl(c + vec2<i32>(1, 0), seed), s.x), mix(nl_vl(c + vec2<i32>(0, 1), seed), nl_vl(c + vec2<i32>(1, 1), seed), s.x), s.y);
}
// How thick the snow lies on column `b` (blocks from the target's), `r` from the middle: .x under 0 none (NlSnow.column's `edge`), .y the same
// of its broad noise alone, for land too far off to show a block.
fn nl_lies(b: vec2<i32>, r: f32, seed: u32) -> vec2<f32> {
    let w = b + vec2<i32>(floor(anchor_xz()));
    let u = bitcast<vec2<u32>>(w);
    let broad = nl_vn(w, 15.0, seed ^ 0x511u);
    let n = 0.62 * broad + 0.38 * nl_vn(w, 4.5, seed ^ 0x512u);
    let k = mh(u.x * 7919u + u.y * 104729u, seed, 0x513u);
    var cover = (0.80 + 0.12 * smoothstep(118.0, 150.0, r)) * (1.0 - smoothstep(215.0, NL_SNOW_R, r) * 0.80);
    cover = mix(0.66, cover, smoothstep(90.0, 104.0, r));
    return cover - (0.5 + (vec2<f32>(n + 0.16 * (k - 0.5), 0.62 * broad + 0.19) - 0.5) * 1.75);
}
// How much of the drawn snow is left on the chunk of column `b`.
fn nl_owed(b: vec2<i32>, time: f32) -> f32 {
    let t = vec2<i32>(floor(anchor_xz()));
    let c = ((b + t) >> vec2<u32>(4u)) - (t >> vec2<u32>(4u)) + NL_CHUNKS / 2;
    if (min(c.x, c.y) < 0 || max(c.x, c.y) >= NL_CHUNKS || arrayLength(&mod_data) < NL_CAME + u32(NL_CHUNKS * NL_CHUNKS / 4)) {
        return 1.0;
    }
    let i = u32(c.y * NL_CHUNKS + c.x);
    let v = (mod_data[NL_CAME + (i >> 2u)] >> (8u * (i & 3u))) & 255u;
    // (its blocks known here, their mesh is a few frames behind them)
    return select(1.0, 1.0 - smoothstep(0.5, 1.9, time - NL_CAME_T0 - NL_CAME_DT * f32(v)), v > 0u);
}
// Which way the land faces at `uv`, from the depths beside it (each way the nearer of its two neighbours, so an edge bends nothing).
fn nl_facing(uv: vec2<f32>, rel: vec3<f32>) -> vec3<f32> {
    let e = frame.resolution.zw;
    let x0 = rel - world_offset(uv - vec2<f32>(e.x, 0.0), depth_at(uv - vec2<f32>(e.x, 0.0)));
    let x1 = world_offset(uv + vec2<f32>(e.x, 0.0), depth_at(uv + vec2<f32>(e.x, 0.0))) - rel;
    let y0 = rel - world_offset(uv - vec2<f32>(0.0, e.y), depth_at(uv - vec2<f32>(0.0, e.y)));
    let y1 = world_offset(uv + vec2<f32>(0.0, e.y), depth_at(uv + vec2<f32>(0.0, e.y))) - rel;
    let n = cross(select(x1, x0, dot(x0, x0) < dot(x1, x1)), select(y1, y0, dot(y0, y0) < dot(y1, y1)));
    return normalize(select(n, -n, dot(n, rel) > 0.0) + vec3<f32>(0.0, 1.0e-9, 0.0));
}
// How level the land lies round `uv`, its single steps and the odd leaf left out: the way it faces over `k` pixels each way.
fn nl_level(uv: vec2<f32>, k: f32) -> f32 {
    let e = frame.resolution.zw * k;
    let x0 = uv - vec2<f32>(e.x, 0.0);
    let x1 = uv + vec2<f32>(e.x, 0.0);
    let y0 = uv - vec2<f32>(0.0, e.y);
    let y1 = uv + vec2<f32>(0.0, e.y);
    let n = cross(world_offset(x1, depth_at(x1)) - world_offset(x0, depth_at(x0)), world_offset(y1, depth_at(y1)) - world_offset(y0, depth_at(y0)));
    return abs(n.y) / max(length(n), 1.0e-9);
}
// How much of Distant Horizons' haze lies over a point of its land `d` off (level).
fn nl_haze(d: f32) -> f32 {
    if (pl_w(NL_SNOWHAZE) < 0.5) {
        return 0.0;
    }
    let h = pl_v3(NL_SNOWHAZE + 2u);
    let e = d - pl_w(NL_SNOWHAZE + 1u);
    return clamp(select(select(h.y + (h.z - h.y) * (e - 160.0) / 160.0, mix(h.x, h.y, (e - 32.0) / 128.0), e < 160.0), h.x * saturate(e / 32.0), e < 32.0), 0.0, 1.0);
}
// The snow at a pixel of the land, `rel` from the eye: its colour (linear, lit as the game lights the land), and how much of it covers the pixel.
fn nl_lay(uv: vec2<f32>, rel: vec3<f32>, C: vec3<f32>, me: vec3<f32>, dme: f32, scene: vec3<f32>, a: f32, seed: u32, day: f32, px_a: f32) -> vec4<f32> {
    let q = rel - C;
    let r = length(q.xz);
    let late = a - r / NL_V - 1.9 * (1.0 - smoothstep(80.0, 130.0, r));
    let there = step(0.5, pl_w(79u)) * (1.0 - step5(NL_LEN - 3.2, NL_LEN - 0.2, a + NL_HIT)) * step(r, NL_SNOW_R + 8.0);
    if (late <= 0.0 || there <= 0.0) {
        return vec4<f32>(0.0);
    }
    // (on the land and what stands on it, not on what flies over it)
    let up = q.y - pl_land(q.xz, pl_gref(r, me, C, dme)).x;
    let sl = pl_v3(NL_SLEIGH) + C;
    if (up > 26.0 || (up > 7.0 && pl_w(NL_SLEIGH + 3u) > 0.0 && length(sl - rel) < 46.0)) {
        return vec4<f32>(0.0);
    }
    let n = nl_facing(uv, rel);
    let top = n.y > 0.75;
    let len = length(rel);
    // (from far off or high up a block's side is a pixel or less, there one frame and gone the next as the eye moves; and Distant Horizons
    // draws its land a part of a pixel aside each frame, for its smoothing, so there it is even with the eye still. So past where the
    // blocks are plain to see it lies by the land's own lie, over its steps and its leaves, none of it hanging on one pixel's side.)
    let far = smoothstep(0.07, 0.17, px_a * len);
    if (!top && n.y < -0.35 && far <= 0.0) {
        return vec4<f32>(0.0);
    }
    var level = 1.0;
    if (far > 0.0) {
        level = nl_level(uv, clamp(1.6 / (px_a * len), 3.0, 14.0));
    }
    let yf = q.y - floor(q.y + 0.004);
    // (the block whose snow this is: on a side, the one before it, whose snow stands against its foot)
    let side = select(vec3<f32>(0.0, 0.0, sign(n.z)), vec3<f32>(sign(n.x), 0.0, 0.0), abs(n.x) > abs(n.z));
    let at = select(q + side * 0.4, q - vec3<f32>(n.x, 0.0, n.z) * 0.02, top);
    let b = vec2<i32>(floor(at.xz + 0.5));
    let on = nl_lies(b, r, seed);
    // (whole numbers this big have no halves: nothing taken off before it is one)
    let hc = max(u32(max(pl_w(NL_SNOWHAZE), 0.0)), 1u) - 1u;
    let haze = vec4<f32>(vec3<f32>(vec3<u32>(hc >> 16u, hc >> 8u, hc) & vec3<u32>(255u)) / 255.0, nl_haze(length(rel.xz)));
    // (how blue the land is, for water, less the haze over it)
    let bare = max(scene - srgb_to_linear(haze.rgb) * haze.w, vec3<f32>(1.0e-3));
    let sea = smoothstep(1.5, 2.2, bare.b / bare.g) * (1.0 - smoothstep(0.5, 0.85, haze.w));
    // (it settles as the powder comes down behind the front: the deep places first, then all of it)
    let less = 1.15 * (1.0 - smoothstep(0.15, 3.0, late));
    var cov = smoothstep(0.0, 0.09, on.x - less);
    if (top) {
        // (land whose blocks are finer than the picture: how much of it is white, not which)
        let foot = px_a * len / max(abs(dot(n, rel / len)), 0.04);
        cov = mix(cov, smoothstep(-0.16, 0.20, on.y - less), smoothstep(0.25, 1.2, foot));
        // (none on water: its top lies a ninth under a block's)
        cov = cov * (1.0 - step(abs(yf - 0.8889), 0.006)) * (1.0 - sea);
    } else {
        let deep = clamp((1.0 + floor(on.x * 6.5 + 0.4)) / 8.0, 0.125, 1.0) * smoothstep(0.0, 0.3, on.x - less);
        // (only where the land before it is seen to lie at its foot)
        let g = rel + side * 0.35 - vec3<f32>(0.0, yf, 0.0);
        let gp = project_rel(g);
        var foot = 0.0;
        if (far < 1.0 && cov > 0.0 && n.y >= -0.35 && yf <= deep && gp.z >= 0.0 && min(gp.x, gp.y) >= 0.0 && max(gp.x, gp.y) <= 1.0) {
            let gd = world_offset(gp.xy, depth_at(gp.xy)) - g;
            foot = step(abs(gd.y), 0.13) * step(length(gd), 0.3 + 0.012 * len);
        }
        let over = mix(cov, smoothstep(-0.16, 0.20, on.y - less), smoothstep(0.25, 1.2, px_a * len)) * (1.0 - sea);
        cov = mix(cov * foot, over, far);
    }
    // (a cliff keeps its face bare)
    cov = cov * mix(1.0, smoothstep(0.3, 0.6, level), far);
    cov = cov * nl_owed(b, a + NL_HIT) * there;
    if (cov <= 0.0) {
        return vec4<f32>(0.0);
    }
    var lit = pl_v3(NL_SNOWLIT);
    if (lit.x + lit.y + lit.z <= 0.0) {
        lit = mix(vec3<f32>(0.24, 0.26, 0.38), vec3<f32>(1.0), day);
    }
    // (the grain of the block's own texture, sixteen squares across, gone where they are too fine to see)
    let px = vec3<i32>(floor((q + 0.5) * 16.0 + 0.01));
    let grain = (mh(bitcast<u32>(px.x * 7919 + px.z * 104729 + px.y * 31), seed, 0x51bu) - 0.5) * 0.045 * (1.0 - smoothstep(0.03, 0.09, px_a * len));
    let shade = mix(select(select(0.8, 0.6, abs(n.x) > abs(n.z)), 1.0, top), 0.75 + 0.25 * level, far);
    // (what gives its own light keeps clear of it)
    let own = dot(scene, vec3<f32>(0.33)) / max(dot(srgb_to_linear(lit), vec3<f32>(0.33)), 1.0e-3);
    return vec4<f32>(srgb_to_linear(mix(vec3<f32>(0.955, 0.985, 0.99) * lit * shade * (1.0 + grain), haze.rgb, haze.w)), cov * (1.0 - smoothstep(1.15, 1.8, own)));
}

// ---- the dust of the shockwave: a low wall racing out over the land, rising and hanging behind it (the Nuke's) ---
fn pl_dust(p: vec3<f32>, C: vec3<f32>, a: f32, me: vec3<f32>, dme: f32, side: f32, loc: vec4<f32>) -> vec2<f32> {
    let q = p - C;
    let r = length(q.xz);
    let land = pl_land(q.xz, pl_gref(r, me, C, dme));
    let dl = q.xz - loc.xy;
    let h = q.y - land.x - loc.z * exp(-dot(dl, dl) / loc.w);
    let sh = land.y;
    if (h > 120.0 || h < -4.0) {
        return vec2<f32>(0.0, h);
    }
    let rf = NL_V * a;
    let n1 = nl_noise3(q * vec3<f32>(1.0 / 9.0, 1.0 / 6.0, 1.0 / 9.0) + vec3<f32>(0.0, -1.2 * a, 0.0));
    var n2 = 0.5;
    if (rf - r - 0.25 * max(h, 0.0) - 22.0 * sh < 170.0) {
        n2 = nl_noise3(q * (1.0 / 3.5) + vec3<f32>(5.0, -2.0 * a, 1.0));
    }
    let s = rf - r + (n1 - 0.5) * 14.0 + (n2 - 0.5) * 5.0 - 0.25 * max(h, 0.0) - 22.0 * sh;
    if (s < -3.0) {
        return vec2<f32>(0.0, h);
    }
    let since = max(s, 0.0) / NL_V;
    let n3 = nl_noise3(q * (1.0 / 38.0) + vec3<f32>(0.0, -0.3 * a, 9.0));
    let rise = 1.0 + 0.8 * smoothstep(0.0, 25.0, s) - 0.7 * smoothstep(30.0, 140.0, s);
    let hw = (8.0 + 0.01 * r) * rise * (0.35 + 1.2 * n1) * (0.6 + 0.8 * n3) + 1.5 * min(since, 6.0);
    let up = smoothstep(hw, hw * 0.35, h) * smoothstep(-4.0, 0.0, h);
    let lead = smoothstep(-3.0, 1.5, s);
    let wall = 1.5 * exp(-s / (18.0 + 0.02 * r)) * (0.75 + 0.25 * side) * (1.0 - 0.6 * sh);
    let haze = (0.009 * exp(-since / 2.0) + 0.002 * exp(-since / 4.5)) * (0.5 + n2);
    let mid = smoothstep(60.0, 170.0, r);
    let low = 0.2 * (1.0 - 0.45 * sh) * exp(-since / 2.4) * smoothstep(0.0, 30.0, s) * exp(-max(h, 0.0) / (2.5 + 2.0 * n1)) * smoothstep(0.35, 0.7, n3);
    return vec2<f32>(((wall * saturate(1.5 * n1 + 0.25 * n2) * (0.35 + 1.3 * n3) + haze * (1.0 - 0.4 * sh)) * up + low) * lead * mid, h);
}

// ---- noise --------------------------------------------------------------------------------------------------------
// The meteor storm's gradient noise (gnoise3, grad3, pcg3d), to the bit: its eight corners' hashes share what they have in common.
fn nl_corner(vx: u32, y: u32, z: u32, yz: u32, f: vec3<f32>) -> f32 {
    var v = vec3<u32>(vx + yz, y, z);
    v.y = v.y + v.z * v.x;
    v.z = v.z + v.x * v.y;
    v = v ^ (v >> vec3<u32>(16u));
    v.x = v.x + v.y * v.z;
    v.y = v.y + v.z * v.x;
    v.z = v.z + v.x * v.y;
    return dot(vec3<f32>(v) * (2.0 / 4294967295.0) - 1.0, f);
}
fn nl_noise3(p: vec3<f32>) -> f32 {
    let i = floor(p);
    let f = p - i;
    let u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    let a = bitcast<vec3<u32>>(vec3<i32>(i)) * 1664525u + 1013904223u;
    let b = a + 1664525u;
    let g = f - 1.0;
    let aa = a.y * a.z;
    let ba = b.y * a.z;
    let ab = a.y * b.z;
    let bb = b.y * b.z;
    let n000 = nl_corner(a.x, a.y, a.z, aa, f);
    let n100 = nl_corner(b.x, a.y, a.z, aa, vec3<f32>(g.x, f.y, f.z));
    let n010 = nl_corner(a.x, b.y, a.z, ba, vec3<f32>(f.x, g.y, f.z));
    let n110 = nl_corner(b.x, b.y, a.z, ba, vec3<f32>(g.x, g.y, f.z));
    let n001 = nl_corner(a.x, a.y, b.z, ab, vec3<f32>(f.x, f.y, g.z));
    let n101 = nl_corner(b.x, a.y, b.z, ab, vec3<f32>(g.x, f.y, g.z));
    let n011 = nl_corner(a.x, b.y, b.z, bb, vec3<f32>(f.x, g.y, g.z));
    let n111 = nl_corner(b.x, b.y, b.z, bb, g);
    let x0 = mix(mix(n000, n100, u.x), mix(n010, n110, u.x), u.y);
    let x1 = mix(mix(n001, n101, u.x), mix(n011, n111, u.x), u.y);
    return mix(x0, x1, u.z) * 0.75 + 0.5;
}

// ---- the lumps ---------------------------------------------------------------------------------------------------
// Cauliflower lumps: domes over a jittered lattice, each its own size, rounded on top and meeting in creases: about 1 on
// a big dome's crown, 0 in a crease.
// One lattice cell's dome at p: `h` the cell's hash.
fn pl_dome1(cell: vec3<f32>, h: u32, p: vec3<f32>) -> f32 {
    let jit = vec3<f32>(f32(h & 1023u), f32((h >> 10u) & 1023u), f32((h >> 20u) & 1023u)) * (0.7 / 1023.0) + 0.15;
    let sz = 0.7 + 0.55 * f32(pcg(h) & 1023u) / 1023.0;
    let e = cell + jit - p;
    return sz * sqrt(saturate(1.0 - dot(e, e) * 1.7 / (sz * sz)));
}
fn pl_dome(p: vec3<f32>) -> f32 {
    let b = floor(p - 0.5);
    let q = bitcast<vec3<u32>>(vec3<i32>(b));
    // (a cell's hash is x ^ (y ^ z) hashed in turn: the z's and the y's shared by the cells that have them in common)
    let z0 = pcg(q.z + 0x51u);
    let z1 = pcg(q.z + 0x52u);
    let y0 = pcg(q.y ^ z0);
    let y1 = pcg((q.y + 1u) ^ z0);
    let y2 = pcg(q.y ^ z1);
    let y3 = pcg((q.y + 1u) ^ z1);
    let x1 = q.x + 1u;
    let m0 = max(pl_dome1(b, pcg(q.x ^ y0), p), pl_dome1(b + vec3<f32>(1.0, 0.0, 0.0), pcg(x1 ^ y0), p));
    let m1 = max(pl_dome1(b + vec3<f32>(0.0, 1.0, 0.0), pcg(q.x ^ y1), p), pl_dome1(b + vec3<f32>(1.0, 1.0, 0.0), pcg(x1 ^ y1), p));
    let m2 = max(pl_dome1(b + vec3<f32>(0.0, 0.0, 1.0), pcg(q.x ^ y2), p), pl_dome1(b + vec3<f32>(1.0, 0.0, 1.0), pcg(x1 ^ y2), p));
    let m3 = max(pl_dome1(b + vec3<f32>(0.0, 1.0, 1.0), pcg(q.x ^ y3), p), pl_dome1(b + vec3<f32>(1.0, 1.0, 1.0), pcg(x1 ^ y3), p));
    return max(max(m0, m1), max(m2, m3));
}
fn pl_rot(k: i32, p: vec3<f32>) -> vec3<f32> {
    if (k == 0) {
        return mat3x3<f32>(-0.0014, 0.9977, -0.0674, -0.2224, -0.0660, -0.9727, -0.9750, 0.0136, 0.2220) * p;
    }
    if (k == 1) {
        return mat3x3<f32>(-0.6616, 0.1124, 0.7414, -0.4826, -0.8205, -0.3063, 0.5739, -0.5605, 0.5971) * p;
    }
    return mat3x3<f32>(-0.9891, -0.1223, 0.0816, 0.0968, -0.9594, -0.2651, 0.1107, -0.2543, 0.9608) * p;
}

// ---- the cloud: a fir tree of powder snow, from its first moment -----------------------------------------------------
struct NlCol {
    a: f32,
    C: vec3<f32>,
    wind: vec3<f32>,
    // (how much of its size it has; how far it is from the blast's rolling to its own quiet: its lumps smaller, its colours cold)
    grown: f32,
    calm: f32,
    // (the trunk: its top, and its radii at the foot, in the middle and at the top; the base surge: radius, width, height)
    st: f32,
    sr: vec3<f32>,
    surge: vec3<f32>,
    // (the thinning's clock)
    bare: f32,
    // (the tree's skirts, the lowest first: the height of its point, its rim's radius and height, how thick its rim is)
    k0: vec4<f32>,
    k1: vec4<f32>,
    k2: vec4<f32>,
    k3: vec4<f32>,
    lo: vec3<f32>,
    hi: vec3<f32>,
}
const NL_TOP: f32 = 206.0;         // the tree's point
// How much of its height the tree has `a` seconds after the burst: thrown up hard, still climbing as it slows.
fn nl_grown(a: f32) -> f32 {
    return 0.09 + 0.91 * (1.0 - exp(-max(a, 0.0) / 1.5)) * (1.0 - 0.10 * exp(-max(a, 0.0) / 3.5));
}
// A skirt as it opens: let go of the trunk as the tree's head goes by, `late` after the burst, thrown out past its reach and
// drawn in again, its rim dropping from beside its point to where it hangs, thick and rolling at first.
fn nl_skirt(fin: vec4<f32>, late: f32, a: f32, g: f32) -> vec4<f32> {
    let x = max(a - late, 0.0);
    let out = 1.0 - exp(-x / 0.85);
    let past = 0.20 * (x / 1.4) * exp(1.0 - x / 1.4);
    let y = fin.y * min(max(out + past, 0.58), 1.12) * mix(g, 1.0, smoothstep(0.7, 1.0, g));
    let pt = fin.x * g;
    let hang = fin.z * g - 5.0 * past / 0.20 * g;
    return vec4<f32>(pt, y, mix(pt - 0.42 * (fin.x - fin.z) * g, hang, saturate(out * 1.08)), fin.w * (0.35 + 0.65 * g) * (1.0 + 0.45 * exp(-x / 1.2)));
}
fn nl_cloud(a: f32, C: vec3<f32>) -> NlCol {
    var o: NlCol;
    o.a = a;
    o.C = C;
    o.wind = pl_wind();
    let g = nl_grown(a);
    o.grown = g;
    o.calm = smoothstep(0.7, 4.6, a);
    o.st = 0.80 * NL_TOP * g;
    o.sr = vec3<f32>(27.0, 17.0, 14.0) * (0.25 + 0.75 * g);
    o.surge = vec3<f32>(26.0 + 178.0 * (1.0 - exp(-a / 3.4)), 15.0 + 0.9 * min(a, 14.0), 4.5 + 5.5 * saturate(a / 5.0));
    o.bare = a - 12.6;
    let sway = 0.8 * sin(a * 0.7);
    o.k0 = nl_skirt(vec4<f32>(103.0, 73.0 + sway, 38.0, 9.0), 0.0, a, g);
    o.k1 = nl_skirt(vec4<f32>(139.0, 57.0 - sway, 80.0, 8.0), 0.10, a, g);
    o.k2 = nl_skirt(vec4<f32>(173.0, 41.0 + sway, 119.0, 7.0), 0.20, a, g);
    o.k3 = nl_skirt(vec4<f32>(NL_TOP, 26.0 - sway, 154.0, 6.0), 0.30, a, g);
    let w = max(1.25 * o.k0.y, o.surge.x + o.surge.y) + 40.0;
    let lean = o.wind * a;
    o.lo = C + vec3<f32>(-w + min(lean.x, 0.0), -20.0, -w + min(lean.z, 0.0));
    o.hi = C + vec3<f32>(w + max(lean.x, 0.0), o.k3.x + 36.0, w + max(lean.z, 0.0));
    return o;
}
fn nl_lean(col: ptr<function, NlCol>, hy: f32) -> vec3<f32> {
    return (*col).wind * ((*col).a * pow(saturate(hy / NL_TOP), 1.5));
}
// One skirt at (rho, y): a cone from its point out to a thick rolled rim, drawn in a little under its slope, its underside
// rising to the trunk; `bough`: how its rim is pulled out and in round it, as boughs.
fn nl_skirt_d(q: vec2<f32>, k: vec4<f32>, bough: f32) -> f32 {
    let R = k.y * (1.0 + bough);
    let rise = max(k.x - k.z, 1.0);
    let len = sqrt(rise * rise + R * R);
    let n = vec2<f32>(rise, R) / len;
    let u = saturate(q.x / R);
    // (its slope hollow, sweeping out to the rim)
    var ds = dot(q - vec2<f32>(0.0, k.x), n) + 1.25 * k.w * u * (1.0 - u);
    let db = k.z + 0.22 * (R - q.x) - q.y - 0.12 * R * bough;
    ds = smax(ds, q.y - k.x + 12.0, 10.0);
    let rim = length(q - vec2<f32>(R - 0.62 * k.w, k.z + 0.45 * k.w)) - 0.72 * k.w;
    return smin(smax(ds, db, 0.7 * k.w), rim, 0.7 * k.w);
}
// How much of its smoke is left at height `hy`: it comes apart where it stands, each part of it (`n`, a broad noise) in its own
// time, the lower ones a little sooner.
fn nl_left(late: f32, hy: f32, n: f32) -> f32 {
    let from0 = 2.3 * saturate(hy / NL_TOP) + 3.2 * saturate((n - 0.25) * 2.0);
    return 1.0 - smoothstep(from0, from0 + 2.4, late);
}
// The cloud's smooth body at p: its distance.
fn nl_body(col: ptr<function, NlCol>, p: vec3<f32>) -> f32 {
    let a = (*col).a;
    let g = (*col).grown;
    let hy0 = p.y - (*col).C.y;
    let q = p - (*col).C - nl_lean(col, hy0);
    let hy = q.y;
    let rho = length(q.xz);
    // (boughs: each skirt pulled out in uneven fingers)
    let ph = atan2(q.z, q.x);
    let w = smoothstep(0.4, 3.0, a);
    let q2 = vec2<f32>(rho, hy);
    // (of the four only those near its height)
    let on3 = hy > (*col).k3.z - 30.0;
    let on2 = abs(hy - 0.5 * ((*col).k2.x + (*col).k2.z)) < 82.0;
    let on1 = abs(hy - 0.5 * ((*col).k1.x + (*col).k1.z)) < 86.0;
    let on0 = hy < (*col).k0.x + 45.0;
    var b = 0.0;
    var b2 = 0.0;
    if (on0 || on2) {
        b = (0.075 * sin(9.0 * ph + 0.6) + 0.06 * sin(14.0 * ph + 2.0)) * w;
    }
    if (on1 || on3) {
        b2 = (0.075 * sin(8.0 * ph + 3.9) + 0.06 * sin(13.0 * ph + 0.4)) * w;
    }
    var d = 1.0e3;
    if (on3) {
        d = nl_skirt_d(q2, (*col).k3, 0.8 * b2);
    }
    if (on2) {
        d = smin(d, nl_skirt_d(q2, (*col).k2, b), 3.0);
    }
    if (on1) {
        d = smin(d, nl_skirt_d(q2, (*col).k1, b2), 3.0);
    }
    if (on0) {
        d = smin(d, nl_skirt_d(q2, (*col).k0, b), 3.0);
    }
    // (the trunk, winding itself up: two strands of it standing proud of the other two)
    let u = saturate(hy / max((*col).st, 1.0));
    let sr = (*col).sr;
    var rs = mix(mix(sr.x, sr.y, smoothstep(0.0, 0.3, u)), sr.z, smoothstep(0.65, 1.0, u)) * (0.94 + 0.12 * sin(hy * 0.06 + 1.3));
    if (rho < 2.0 * sr.x) {
        rs = rs + 2.6 * g * nl_stripe(ph, hy, a) * smoothstep(3.0, 9.0, rho);
    }
    d = smin(d, max(rho - rs, max(hy - (*col).st, -hy - 20.0)), 9.0);
    // (the base surge: a low roll of powder racing out round the foot, and a sheet inside it)
    let sg = (*col).surge;
    if (a > 0.1 && hy < 60.0) {
        // (its rim run out in tongues, some of it sunk away long before the rest)
        let tn = 0.5 * sin(5.0 * ph + 1.1 + 0.05 * a) + 0.35 * sin(11.0 * ph + 3.7) + 0.25 * sin(19.0 * ph - 0.08 * a);
        let e = vec2<f32>((rho - sg.x * (1.0 + 0.09 * tn)) / (sg.y * (1.0 + 0.22 * sin(7.0 * ph + 0.4))), (hy - 0.3 * sg.z) / sg.z);
        let settle = 34.0 * smoothstep(3.6, 11.0, a + 0.9 * sin(5.0 * ph + 2.3) + 0.8 * sin(13.0 * ph) + 0.5 * sin(23.0 * ph + 1.0)) + 40.0 * (1.0 - smoothstep(0.1, 1.2, a));
        d = smin(d, (length(e) - 1.0) * min(sg.y, sg.z) + 14.0 * smoothstep(0.0, 0.6, max(sg.x - rho, 0.0) / (sg.x * 0.9)) + settle, 7.0);
        d = smin(d, max(rho - sg.x, abs(hy - 0.2 * sg.z) - 0.40 * sg.z) + 3.0 + 0.6 * settle, 6.0);
    }
    return d;
}
// The stem's winding: 1 in the middle of a red strand, -1 of a white one, carried up it as it boils.
// (`ph` which way round it, `y` how far up it)
fn nl_stripe(ph: f32, y: f32, a: f32) -> f32 {
    return sin(2.0 * ph + (y - 4.5 * min(a, 14.0)) * 0.088);
}
// The cloud's surface at p: its smooth body bulged out in lumps on lumps, the lumps thrown out with the tree as it grows, carried
// up the trunk, and out and down over its skirts. .x the distance, .y how far up a dome it lies, .z how soft its edge is, .w
// the fine fray.
fn nl_smoke(col: ptr<function, NlCol>, p: vec3<f32>, d0: f32, fine: bool) -> vec4<f32> {
    let a = (*col).a;
    let calm = (*col).calm;
    let hy = p.y - (*col).C.y;
    var q = p - (*col).C - nl_lean(col, hy);
    // (looked up as the tree will be when it is grown: every lump goes out with the blast that throws it)
    let g = (*col).grown;
    q = q / vec3<f32>(mix(g, 1.0, smoothstep(0.75, 1.3, length(q.xz) / max((*col).k0.y, 1.0)) * (1.0 - smoothstep(20.0, 50.0, hy))));
    let rho = max(length(q.xz), 1.0e-3);
    let dir = q.xz / rho;
    let ph = fract(a / PL_CHURN);
    let wA = 1.0 - abs(2.0 * ph - 1.0);
    let trunk = 1.0 - smoothstep(22.0, 41.0, rho);
    q.y = q.y - 4.5 * min(a, 14.0) * trunk;
    // (the skirts' powder pouring out and down over them)
    let pour = (1.0 - trunk) * (11.0 * exp(-a / 3.0) + 2.4);
    let S = NL_SC * mix(1.0, 0.78, calm);
    let w = nl_noise3(pl_rot(1, q * (1.0 / (55.0 * NL_SC))));
    let w2 = nl_noise3(pl_rot(2, q * (1.0 / (23.0 * NL_SC)) + vec3<f32>(9.2, -0.07 * a, 4.4)));
    var b1 = 0.0;
    let kd = select(0, 1, wA < 0.5);
    var wsum = 0.0;
    for (var k = select(kd, 0, fine); k < select(kd + 1, 2, fine); k = k + 1) {
        let tk = fract(ph + 0.5 * f32(k)) * PL_CHURN;
        let out = pour * (tk - 0.5 * PL_CHURN);
        let r2 = rho - 0.62 * out;
        let qk = vec3<f32>(dir.x * r2, q.y + 0.8 * out, dir.y * r2);
        let cyc = floor(a / PL_CHURN + 0.5 * f32(k));
        let wk = select(1.0 - wA, wA, k == 0);
        wsum = wsum + wk;
        b1 = b1 + wk * pl_dome(pl_rot(0, qk * (1.0 / (36.0 * NL_SC)) + vec3<f32>(3.1 + 7.3 * cyc, 0.0, 7.7 - 4.1 * cyc + 2.9 * f32(k)) + 0.3 * vec3<f32>(w2 - 0.5)));
    }
    b1 = select(b1 / max(wsum, 1.0e-3), 0.62 + (b1 - 0.62) / sqrt(wA * wA + (1.0 - wA) * (1.0 - wA)), fine);
    let b2 = pl_dome(pl_rot(1, q * (1.0 / (14.0 * NL_SC)) + vec3<f32>(0.0, -0.18 * a, 1.3)));
    let up = smoothstep(20.0, 120.0, hy);
    // (big and rolling as it bursts, smaller as it stands: the skirts keep their shape)
    let big = mix(0.40, 0.2, calm) * (0.4 + 0.6 * g);
    var d = d0 - (24.0 * (b1 - 0.45) * (0.5 + 0.5 * up) * big + 9.0 * (b2 - 0.45) * mix(0.9, 0.7, calm) * (0.4 + 0.6 * g)
        + 16.0 * (w - 0.5) * big + 8.0 * (w2 - 0.5) * mix(0.8, 0.5, calm) * g);
    let ew = smoothstep(0.6, 0.82, w2);
    let edge = mix(1.3, 5.0, ew) + 7.0 * (1.0 - smoothstep(0.0, 45.0, hy)) * mix(0.8, 0.4, calm);
    var fray = 0.5;
    if (fine && d < 16.0) {
        let b3 = pl_dome(pl_rot(2, q * (1.0 / (5.5 * S)) + vec3<f32>(1.7, -0.3 * a, -2.1)));
        d = d - 4.2 * (b3 - 0.45) * (0.4 + 0.6 * g);
        fray = nl_noise3(pl_rot(0, q * (1.0 / (1.8 * S))) + vec3<f32>(5.0, 1.0, -0.4 * a));
        d = d - 3.2 * (fray - 0.5) * (0.35 + 0.65 * ew);
    }
    let bump = max(d0 - d, 0.0);
    d = d0 - bump / sqrt(sqrt(1.0 + pow(bump / PL_DM, 4.0))) + max(d - d0, 0.0);
    return vec4<f32>(d, b1 * (0.45 + 0.55 * b2), edge, fray);
}
// How much of the sun's light reaches land point `o` through the cloud. 1 in full sun.
fn nl_shadow(o: vec3<f32>, L: vec3<f32>, a: f32, C: vec3<f32>, j: f32) -> f32 {
    var cs = nl_cloud(a, C);
    let tb = pl_box(L, cs.lo - o, cs.hi - o);
    if (tb.y <= tb.x || cs.bare > 6.31) {
        return 1.0;        // (by then it lets all of it through: nl_left)
    }
    let wide = 1.25 * cs.k0.y + 30.0;
    let n = 10;
    let dt = (tb.y - tb.x) / f32(n);
    var tau = 0.0;
    for (var i = 0; i < n; i = i + 1) {
        let p = o + L * (tb.x + (f32(i) + j) * dt);
        // (over the surge and clear of the skirts there is none of it)
        let q = p - C - nl_lean(&cs, p.y - C.y);
        if (q.y > 62.0 && dot(q.xz, q.xz) > wide * wide) {
            continue;
        }
        let d = nl_body(&cs, p);
        tau = tau + saturate(0.35 - d / 38.0) * nl_left(cs.bare, p.y - C.y, 0.5);
    }
    return exp(-tau * dt * 0.026 * smoothstep(0.3, 2.0, a));
}

// ---- the star: the fireball's last core, up inside the tree and out of its top; it hangs there, then swings out and down
// round the tree and onto the black one standing in the crater ---------------------------------------------------------
// (from the cloud's foot, `g0` over the target's ground: its place on the tree is counted from the target's, as the tree's blocks are)
fn nl_star(a: f32, out: vec2<f32>, g0: f32) -> vec3<f32> {
    let up = NL_TOP * nl_grown(a) + 10.0 * smoothstep(0.0, 2.0, a);
    let u = saturate((a - 12.0) / (NL_STAR - NL_HIT - 12.0));
    let down = u * u * (3.0 - 2.0 * u);
    let y = mix(up, NL_STAR_Y - g0, down);
    let r = (0.5 * max(NL_TOP - y, 0.0) + 28.0) * smoothstep(0.0, 0.3, u) * (1.0 - smoothstep(0.55, 1.0, u));
    let q = rot2(out, 1.25 * sin(6.2832 * down)) * r;
    return vec3<f32>(q.x, y, q.y) + pl_wind() * (a * pow(saturate(up / NL_TOP), 1.5) * (1.0 - down));
}
fn nl_star_on(a: f32) -> f32 {
    let on = a - (NL_STAR - NL_HIT);
    return step5(0.9, 3.0, a) * (1.0 + 1.3 * exp(-abs(on) * select(2.0, 6.0, on < 0.0))) * (1.0 - 0.35 * smoothstep(0.0, 3.0, on));
}

// ---- the baubles: where each hangs on its skirt (.w its height), how much it is alight ------------------------------------------------
fn nl_bauble(col: ptr<function, NlCol>, i: i32) -> vec4<f32> {
    let b = NL_ORN + 4u * u32(i);
    let w = pl_w(b + 2u);
    let tier = i32(w);
    var k = (*col).k0;
    if (tier == 1) {
        k = (*col).k1;
    } else if (tier == 2) {
        k = (*col).k2;
    } else if (tier == 3) {
        k = (*col).k3;
    }
    // (up the skirt's slope by its own share, hung out at the tips of its smoke)
    let u = fract(w);
    let r = k.y * (1.0 - 0.75 * u) + 5.0;
    let y = mix(k.z + 0.5 * k.w, k.x, 0.75 * u) - 1.0;
    return vec4<f32>((*col).C + vec3<f32>(pl_w(b) * r, y, pl_w(b + 1u) * r) + nl_lean(col, y), y);
}
fn nl_bauble_lit(col: ptr<function, NlCol>, i: i32, y: f32) -> f32 {
    let on = (*col).a - pl_w(NL_ORN + 4u * u32(i) + 3u);
    return smoothstep(0.0, 1.6, on) * pow(nl_left((*col).bare, y, 0.15 + 0.5 * fract(7.31 * f32(i))), 1.5);
}
fn nl_bauble_c(i: i32) -> vec3<f32> {
    let k = i % 5;
    if (k == 0) {
        return vec3<f32>(1.0, 0.03, 0.03);
    }
    if (k == 1) {
        return vec3<f32>(1.0, 0.45, 0.04);
    }
    if (k == 2) {
        return vec3<f32>(0.04, 0.85, 0.16);
    }
    if (k == 3) {
        return vec3<f32>(0.06, 0.36, 1.0);
    }
    return vec3<f32>(0.9, 0.06, 0.5);
}

// ---- a trail of smoke: one piece of it from qa (laid ageA ago) to qb (ageB), its radius r0 and growing. The ray's own way
// through: how thick, and its lumps. Pieces are joined by the thickest, so they show no beads where they meet. ----------
// (`best`: the strongest piece so far, `fade`: how fast the caller's share of it dies with age; one that cannot be stronger is 0)
fn nl_piece(best: f32, fade: f32, rd: vec3<f32>, qa: vec3<f32>, qb: vec3<f32>, ages: vec2<f32>, r0: f32, grow: f32, far: f32, ct: f32, C: vec3<f32>, wind: vec3<f32>, px_a: f32) -> vec4<f32> {
    let h = ray_seg(rd, qa, qb);
    let age = mix(ages.x, ages.y, h.z);
    let rad0 = r0 + grow * sqrt(max(age, 0.0));
    let rad = max(rad0, h.y * px_a * 0.9);
    if (h.x > rad * 2.2 || h.y > far + rad || h.y > ct + 12.0) {
        return vec4<f32>(0.0);
    }
    let thru = 1.0 / max(length(cross(rd, (qb - qa) / max(length(qb - qa), 1.0e-3))), 0.35);
    let x0 = h.x / (rad * 1.85);
    if (rad0 * thru * (rad0 / rad) * exp(-x0 * x0 * 1.5 - age / fade) < best) {
        return vec4<f32>(0.0);
    }
    let cp = rd * h.y - C - wind * age;
    let n1 = nl_noise3(cp * (1.0 / (1.3 * r0 + 2.4 * grow)) + vec3<f32>(0.0, -0.3 * age, 0.0));
    let n2 = nl_noise3(cp * (2.7 / (1.3 * r0 + 2.4 * grow)) + vec3<f32>(3.0, -0.5 * age, 1.0));
    let puff = 0.62 * n1 + 0.38 * n2;
    let x = h.x / (rad * (0.5 + 0.9 * puff));
    let dens = exp(-x * x * 1.5) * smoothstep(2.0, 1.2, x) * saturate((puff - 0.22 - 0.03 * age) * 3.4);
    // (going into the great cloud it is lost in it bit by bit)
    let into = 1.0 - smoothstep(ct - 34.0, ct + 12.0, h.y);
    return vec4<f32>(into * dens * rad0 * thru * (rad0 / rad), puff, h.y, age);
}

// ---- the burst of a thrown present: at `q` from its foot, `s` seconds on. .x the smoke's distance, .y the crown of earth's --
fn nl_pop_body(q: vec3<f32>, s: f32, sz: f32) -> vec2<f32> {
    let rho = length(q.xz);
    let rb = sz * (15.0 * (1.0 - exp(-s / 0.2)) + 9.0 * (1.0 - exp(-s / 2.6)));
    let hb = sz * (6.0 + 40.0 * (1.0 - exp(-s / 3.4)));
    let Rt = sz * 11.0 * (1.0 - exp(-s / 1.6));
    let tq = vec2<f32>(rho - Rt, (q.y - hb) * 1.15);
    var d = length(tq) - 0.78 * rb;
    d = smin(d, length(vec3<f32>(q.x, (q.y - hb - 0.2 * rb) * 1.2, q.z)) - 0.8 * rb, 0.4 * rb);
    // (its foot on the land while it is young, and what it draws up after it)
    let rs = sz * (9.0 - 3.5 * smoothstep(0.6, 3.0, s)) * smoothstep(0.0, 0.25, s);
    d = smin(d, max(rho - rs - 0.12 * max(12.0 * sz - q.y, 0.0), max(q.y - hb, -q.y - 4.0)), 7.0 * sz);
    // (the ring of dust along the land)
    let rr = sz * 46.0 * (1.0 - exp(-s / 0.9));
    let hr = sz * (2.5 + 2.2 * min(s, 2.0));
    d = smin(d, (length(vec2<f32>((rho - rr) / (2.2 * hr), (q.y - 0.4 * hr) / hr)) - 1.0) * hr + 9.0 * smoothstep(1.2, 4.5, s), 5.0);
    return vec2<f32>(d, rho);
}
struct NlPop {
    P: vec3<f32>,
    s: f32,
    sz: f32,
    c: vec3<f32>,
    // (how long its smoke lasts; how far aside it has drifted, higher up)
    T: f32,
    aside: vec3<f32>,
}
fn nl_pop(i: i32, time: f32, C: vec3<f32>) -> NlPop {
    var o: NlPop;
    let b = NL_THR + 5u * u32(i);
    o.s = time - pl_w(b + 1u);
    o.sz = pl_w(b + 4u);
    o.P = C + vec3<f32>(pl_w(b + 2u), pl_w(NL_THROW_Y + u32(i)), pl_w(b + 3u));
    o.c = nl_pcol(i);
    o.T = NL_POP_T;
    o.aside = vec3<f32>(0.0);
    if (i == NL_DUD - 1) {
        // (the last before the drop, close by: its smoke thin and soon blown aside, away from between the player and the target)
        let m = (frame.mod_params[3].xyz - frame.camera_position.xyz - camera_rest() - C).xz;
        let n = normalize(vec2<f32>(-m.y, m.x) + vec2<f32>(1.0e-3, 0.0));
        let sd = select(-1.0, 1.0, dot(n, (o.P - C).xz) >= 0.0);
        o.T = 1.8;
        let u = max(o.s, 0.0);
        o.aside = vec3<f32>(n.x, 0.0, n.y) * (sd * 11.0 * u * u / (u + 0.7));
    }
    return o;
}
fn nl_pop_q(p: vec3<f32>, P: NlPop) -> vec3<f32> {
    let q = p - P.P;
    return q - P.aside * smoothstep(0.0, 45.0, q.y);
}
const NL_POP_T: f32 = 6.6;         // a blast's smoke is gone by this

// ---- the cuts ------------------------------------------------------------------------------------------------------
// When the beam passed the share u of cut `b` (a side branch is whipped out: NlBeams.ease turned round, near enough).
fn nl_cut_t(b: u32, u: f32) -> f32 {
    let t0 = pl_w(b + 4u);
    let t1 = pl_w(b + 5u);
    return t0 + (t1 - t0) * select(0.85 * u + 0.15 * pow(u, 8.0), u, pl_w(b + 6u) > 5.0);
}

// What a stage of the pass gives: the picture (the whole pass and the join), or the half-size stage's (premultiplied
// colour and transmittance) and beside it how far its ray went, how far off its smoke is, and the debris near it.
struct PlOut {
    c: vec4<f32>,
    e: vec4<f32>,
}
fn pl_over(h: ptr<function, vec4<f32>>, c: vec3<f32>, x: f32) {
    *h = vec4<f32>((*h).rgb * (1.0 - x) + c * x, (*h).a * (1.0 - x));
}
var<private> pl_px: vec2<f32>;

// The light, worked out once a pixel: the scene's own, under the strike's evening.
struct NlLight {
    L: vec3<f32>,
    sunc: vec3<f32>,
    amb: vec3<f32>,
    skyl: vec3<f32>,
    haze: vec3<f32>,
    day: f32,
    warm: f32,
    sun_up: f32,
}
// How far the evening has come over the land (0 to 1).
fn nl_eve(time: f32) -> f32 {
    return step5(-1.9, 1.2, time) * (1.0 - step5(NL_LEN - 6.5, NL_LEN - 0.3, time));
}
fn nl_light(time: f32) -> NlLight {
    var o: NlLight;
    let sun = frame.sun.xyz;
    o.day = saturate(sun.y * 2.5 + 0.35);
    o.sun_up = smoothstep(-0.12, 0.06, sun.y);
    o.warm = (1.0 - smoothstep(0.02, 0.4, sun.y)) * smoothstep(-0.2, -0.02, sun.y);
    let moon = smoothstep(-0.02, -0.2, sun.y);
    o.L = normalize(select(-sun, sun, sun.y > -0.04) + vec3<f32>(0.0, 0.03, 0.0));
    // (by night the light is the strike's own moon's)
    if (sun.y < -0.04 && pl_w(12u) > 0.0) {
        o.L = normalize(pl_v3(9u) + vec3<f32>(0.0, 0.12, 0.0));
    }
    var skyl = srgb_to_linear(frame.sky_color.rgb);
    var nsk = 1.0;
    for (var s = 0; s < 3; s = s + 1) {
        let su = vec2<f32>(0.2 + 0.3 * f32(s), 0.04);
        if (is_sky(depth_at(su))) {
            skyl = skyl + srgb_to_linear(textureSampleLevel(scene_color, linear_sampler, su, 0.0).rgb);
            nsk = nsk + 1.0;
        }
    }
    let ev = nl_eve(time);
    skyl = skyl / nsk * mix(vec3<f32>(1.0), vec3<f32>(0.5, 0.52, 0.62), ev);
    o.skyl = skyl;
    o.amb = mix(vec3<f32>(0.03, 0.035, 0.05), skyl * 0.85 + vec3<f32>(0.03), o.day);
    o.sunc = (mix(vec3<f32>(1.35, 1.24, 1.06), mix(vec3<f32>(1.5, 0.68, 0.3), vec3<f32>(1.3, 0.38, 0.14), smoothstep(0.0, -0.1, sun.y)), o.warm) * o.sun_up
        + vec3<f32>(0.15, 0.18, 0.25) * moon) * mix(vec3<f32>(1.0), vec3<f32>(0.66, 0.6, 0.62), ev);
    o.haze = mix(vec3<f32>(0.02, 0.025, 0.04), skyl * 1.05, o.day);
    return o;
}

// ---- the smoke near the land: the thrown presents' blasts, and what rises out of the cuts, along one ray in the order it
// meets them ------------------------------------------------------------------------------------------------------------
fn nl_low(rd: vec3<f32>, C: vec3<f32>, time: f32, scene_len: f32, li: NlLight, j: f32) -> array<vec4<f32>, 2> {
    var none = array<vec4<f32>, 2>(vec4<f32>(0.0, 0.0, 0.0, 1.0), vec4<f32>(6.0e4, 0.0, 0.0, 0.0));
    if (time < 6.9 || time > 30.0) {
        return none;
    }
    // (the blasts alive that this ray passes through, three at most, the nearest first)
    var bi = vec3<i32>(-1);
    var bt = vec3<f32>(1.0e9);
    var be = vec3<f32>(-1.0);
    for (var i = 0; i < NL_DUD; i = i + 1) {
        let p = nl_pop(i, time, C);
        if (p.s <= 0.0 || p.s > p.T) {
            continue;
        }
        let r = p.sz * 62.0 * min(1.0, 0.35 + p.s) + 6.0 + 0.5 * length(p.aside);
        let h = nl_ball(rd, p.P + vec3<f32>(0.0, 16.0 * p.sz, 0.0) + 0.5 * p.aside, r);
        if (h.y <= h.x || h.x > scene_len) {
            continue;
        }
        if (h.x < bt.x) {
            bi = vec3<i32>(i, bi.x, bi.y);
            bt = vec3<f32>(h.x, bt.x, bt.y);
            be = vec3<f32>(h.y, be.x, be.y);
        } else if (h.x < bt.y) {
            bi = vec3<i32>(bi.x, i, bi.y);
            bt = vec3<f32>(bt.x, h.x, bt.y);
            be = vec3<f32>(be.x, h.y, be.y);
        } else if (h.x < bt.z) {
            bi.z = i;
            bt.z = h.x;
            be.z = h.y;
        }
    }
    // (and the cuts still smoking near it, the four it passes closest to)
    var ci = vec4<i32>(-1);
    var cd = vec4<f32>(1.0e9);
    var s0 = 1.0e9;
    var s1 = -1.0;
    let across = vec2<f32>(-rd.z, rd.x) / max(length(rd.xz), 1.0e-6);
    if (time < 26.2) {
        for (var i = 0; i < NL_CUTS; i = i + 1) {
            let b = NL_CUT + NL_CUT_W * u32(i);
            let t0 = pl_w(b + 4u);
            if (t0 > time) {
                break;
            }
            if (time - pl_w(b + 5u) > 6.5) {
                continue;
            }
            let ea = vec2<f32>(pl_w(b), pl_w(b + 1u));
            let eb = vec2<f32>(pl_w(b + 2u), pl_w(b + 3u));
            // (seen from above already well to one side of it)
            let la = dot(across, C.xz + ea);
            let lb = dot(across, C.xz + eb);
            if (la * lb > 0.0 && min(abs(la), abs(lb)) > 24.5) {
                continue;
            }
            let A = C + vec3<f32>(ea.x, pl_land(ea, 0.0).x + 9.0, ea.y);
            let B = C + vec3<f32>(eb.x, pl_land(eb, 0.0).x + 9.0, eb.y);
            let h = ray_seg(rd, A, B);
            if (h.x > 24.0 || h.y > scene_len + 24.0) {
                continue;
            }
            let ab = normalize(B - A);
            let half = min(24.0 / max(length(cross(rd, ab)), 0.12), 150.0);
            s0 = min(s0, h.y - half);
            s1 = max(s1, h.y + half);
            if (h.x < cd.x) {
                ci = vec4<i32>(i, ci.xyz);
                cd = vec4<f32>(h.x, cd.xyz);
            } else if (h.x < cd.y) {
                ci = vec4<i32>(ci.x, i, ci.yz);
                cd = vec4<f32>(cd.x, h.x, cd.yz);
            } else if (h.x < cd.z) {
                ci = vec4<i32>(ci.xy, i, ci.z);
                cd = vec4<f32>(cd.xy, h.x, cd.z);
            } else if (h.x < cd.w) {
                ci.w = i;
                cd.w = h.x;
            }
        }
    }
    s0 = max(s0, 0.0);
    s1 = min(s1, scene_len);
    if (bi.x < 0 && s1 <= s0) {
        return none;
    }
    // (the beams that light the smoke: the two that end nearest this ray)
    var l0 = vec4<f32>(0.0, 0.0, 0.0, 0.0);
    var l1 = l0;
    var lc0 = vec3<f32>(0.0);
    var lc1 = lc0;
    var ld = vec2<f32>(50.0);
    for (var i = 0u; i < 9u; i = i + 1u) {
        let b = NL_BEAM + NL_BEAM_W * i;
        let pw = pl_w(b + 3u);
        if (pw <= 0.0) {
            continue;
        }
        let B = C + pl_v3(b + 4u) + vec3<f32>(0.0, 3.0, 0.0);
        let r = length(B - rd * max(dot(rd, B), 0.0));
        if (r < ld.x) {
            l1 = l0;
            lc1 = lc0;
            l0 = vec4<f32>(B, pw);
            lc0 = pl_v3(b + 8u);
            ld = vec2<f32>(r, ld.x);
        } else if (r < ld.y) {
            l1 = vec4<f32>(B, pw);
            lc1 = pl_v3(b + 8u);
            ld.y = r;
        }
    }
    var P0 = nl_pop(max(bi.x, 0), time, C);
    var P1 = nl_pop(max(bi.y, 0), time, C);
    var P2 = nl_pop(max(bi.z, 0), time, C);
    var tr = 1.0;
    var acc = vec3<f32>(0.0);
    var tm = 0.0;
    var wm = 0.0;
    var t = min(bt.x, select(1.0e9, s0, s1 > s0)) + j * 1.5;
    let sst = max((s1 - s0) / 30.0, 2.5);
    let wind = pl_wind();
    for (var n = 0; n < 90; n = n + 1) {
        if (tr < 0.03) {
            break;
        }
        // (which of them this point is in; between them, on to the next)
        let in0 = t >= bt.x && t < be.x;
        let in1 = t >= bt.y && t < be.y;
        let in2 = t >= bt.z && t < be.z;
        let ins = t >= s0 && t < s1;
        if (!in0 && !in1 && !in2 && !ins) {
            var nx = 1.0e9;
            if (bt.x > t) {
                nx = min(nx, bt.x);
            }
            if (bt.y > t) {
                nx = min(nx, bt.y);
            }
            if (bt.z > t) {
                nx = min(nx, bt.z);
            }
            if (s1 > s0 && s0 > t) {
                nx = min(nx, s0);
            }
            if (nx > scene_len) {
                break;
            }
            t = nx + j * 1.5;
            continue;
        }
        if (t > scene_len) {
            break;
        }
        let p = rd * t;
        var st = 1.0e3;
        var den = 0.0;
        var c = vec3<f32>(0.0);
        if (in0 || in1 || in2) {
            // (the one of them it is deepest in)
            var P = P0;
            var d0 = 1.0e3;
            if (in0) {
                d0 = nl_pop_body(nl_pop_q(p, P0), P0.s, P0.sz).x;
            }
            if (in1) {
                let d1 = nl_pop_body(nl_pop_q(p, P1), P1.s, P1.sz).x;
                if (d1 < d0) {
                    d0 = d1;
                    P = P1;
                }
            }
            if (in2) {
                let d1 = nl_pop_body(nl_pop_q(p, P2), P2.s, P2.sz).x;
                if (d1 < d0) {
                    d0 = d1;
                    P = P2;
                }
            }
            let s = P.s;
            let q = nl_pop_q(p, P);
            let rho = length(q.xz);
            st = max(1.6, t * 0.008) * (0.8 + 0.4 * j);
            var d = d0;
            var way = d0;      // (how far off its smoke is before it is worn through: what the stride goes by)
            var bm = 0.5;
            // (the crown of earth: a torn cup of it thrown up and out, falling back)
            var dirt = 0.0;
            if (s < 2.8) {
                let ph = atan2(q.z, q.x);
                let jet = gnoise2(vec2<f32>(ph * 3.2, 7.0 * P.sz)) * 0.6 + 0.4 * gnoise2(vec2<f32>(ph * 8.0, 3.0));
                let hc = P.sz * (52.0 * s - 21.0 * s * s) * (0.25 + 1.5 * jet);
                let rc = P.sz * (5.0 + 9.0 * min(s, 1.6)) + q.y * (0.42 + 0.25 * jet);
                let dc = max(abs(rho - rc) - P.sz * 2.4 * saturate(1.1 - q.y / max(hc, 1.0)), max(q.y - hc, -q.y - 2.0));
                if (dc < 6.0) {
                    let cn = nl_noise3(q * vec3<f32>(0.42, 0.2, 0.42) + vec3<f32>(0.0, -7.0 * s, 0.0));
                    dirt = saturate((2.6 * (cn - 0.42) * 2.0 - dc) * 0.5) * (1.0 - smoothstep(min(1.4, 0.35 * P.T), min(2.8, 0.82 * P.T), s));
                }
                d = min(d, dc + 1.5);
            }
            if (d0 < 11.0) {
                let qb = q - wind * s * 0.5 - vec3<f32>(0.0, 7.0 * s * exp(-s / 3.0), 0.0);
                let b1 = pl_dome(pl_rot(0, qb * (1.0 / (10.5 * P.sz)) + vec3<f32>(f32(bi.x) * 0.0 + P.sz * 31.0, -0.35 * s, P.P.x - C.x)));
                let b2 = pl_dome(pl_rot(1, qb * (1.0 / 4.6) + vec3<f32>(1.0, -0.6 * s, 4.0)));
                let fr = nl_noise3(qb * 0.55 + vec3<f32>(0.0, -1.2 * s, 2.0));
                d = d0 - 9.0 * P.sz * (b1 - 0.45) - 3.6 * (b2 - 0.45) - 2.6 * (fr - 0.5);
                bm = b1 * (0.45 + 0.55 * b2);
                way = d;
                // (worn through from its thin places as it goes)
                let old = smoothstep(0.23 * P.T, P.T, s);
                if (old > 0.0) {
                    let br = nl_noise3(qb * (0.075 / P.sz) + vec3<f32>(P.P.z - C.z, -0.12 * s, 3.0));
                    d = d + old * (5.0 + 12.0 * (1.0 - fr) + 34.0 * P.sz * smoothstep(0.3, 0.75, br));
                }
                den = saturate(-d / (1.6 + 9.0 * old)) * (1.0 - 0.75 * old) * (1.0 - smoothstep(select(0.6, 0.4, P.T < 3.0) * P.T, P.T, s));
            }
            if (den + dirt > 0.003) {
                let lam = saturate(0.45 + 0.09 * (nl_pop_body(q + li.L * 7.0, s, P.sz).x - d0));
                let up = saturate(q.y / (50.0 * P.sz));
                // (dark smoke, brown low down, dyed all through with its present's wrapping, and more so as it thins)
                let dye = P.c * 0.26 + 0.035;
                var alb = mix(vec3<f32>(0.2, 0.155, 0.12), vec3<f32>(0.075, 0.066, 0.064), smoothstep(0.05, 0.35, up));
                alb = mix(alb, dye, (0.5 + 0.3 * smoothstep(1.0, 4.0, s)) * smoothstep(0.03, 0.3, up)) * (0.5 + 1.0 * bm);
                alb = mix(alb, vec3<f32>(0.13, 0.095, 0.07), dirt / max(den + dirt, 1.0e-3));
                c = alb * (li.sunc * (0.25 + 0.85 * lam) + li.amb * (0.45 + 0.55 * up));
                // (alight inside: white, then orange in its creases, then embers of its own colour deep in it)
                let fire = exp(-s / 0.16) * 6.0 + 2.6 * exp(-s / 0.6) + 0.5 * exp(-s / 1.5);
                let core = saturate(-d0 / (9.0 * P.sz) + 0.25);
                let cre = (1.0 - bm) * (1.0 - bm);
                let hot = mix(mix(vec3<f32>(1.4, 0.24, 0.04), P.c * 1.5, 0.35 + 0.4 * smoothstep(0.7, 2.5, s)), vec3<f32>(3.2, 2.3, 1.3), saturate(exp(-s / 0.22) * 1.3));
                let lowk = 1.0 - smoothstep(12.0, 40.0, rho / P.sz);
                c = c + hot * fire * (0.12 + 1.6 * cre + 0.8 * core * exp(-s / 0.5)) * lowk * den / max(den + dirt, 1.0e-3);
                den = min(den * 0.85 + dirt * 0.5, 1.0);
            }
            way = select(way, min(way, d), s < 2.8);
            st = select(st, max(0.55 * way, 0.6 * st), way > 0.0) * (1.0 + 3.0 * smoothstep(0.55 * P.T, 0.8 * P.T, s));
        }
        if (ins) {
            // (what rises out of the cuts: dirty and thick where the beam has just been, soon a thin drifting haze)
            var sm = 0.0;
            var young = 0.0;
            let q = p - C;
            for (var e = 0; e < 4; e = e + 1) {
                var id = ci.x;
                if (e == 1) {
                    id = ci.y;
                } else if (e == 2) {
                    id = ci.z;
                } else if (e == 3) {
                    id = ci.w;
                }
                if (id < 0) {
                    break;
                }
                let b = NL_CUT + NL_CUT_W * u32(id);
                let A = vec2<f32>(pl_w(b), pl_w(b + 1u));
                let AB = vec2<f32>(pl_w(b + 2u), pl_w(b + 3u)) - A;
                let u = saturate(dot(q.xz - A, AB) / dot(AB, AB));
                let age = time - nl_cut_t(b, u);
                if (age <= 0.0 || age > 6.5) {
                    continue;
                }
                let off = q.xz - A - AB * u - wind.xz * age * 0.6;
                let w = pl_w(b + 6u) * 0.7 + 2.6 * sqrt(age);
                let h = q.y - pl_land(A + AB * u, 0.0).x;
                let top = 5.0 + 11.0 * pow(age, 0.6);
                let k = exp(-dot(off, off) / (w * w)) * smoothstep(top, 0.15 * top, h) * smoothstep(-9.0, -2.0, h)
                    * (0.9 * exp(-age / 0.35) + 0.3 * exp(-age / 1.7)) * (1.0 - smoothstep(4.0, 6.5, age));
                sm = sm + k;
                young = max(young, k * exp(-age / 0.3));
            }
            sm = sm * (1.0 - smoothstep(24.6, 26.2, time));
            if (sm > 0.002) {
                let n1 = nl_noise3(q * (1.0 / 7.0) + vec3<f32>(0.0, -0.9 * time, 0.0) - wind * time * 0.09);
                let n2 = nl_noise3(q * (1.0 / 2.6) + vec3<f32>(4.0, -2.0 * time, 0.0));
                let den2 = sm * saturate((0.65 * n1 + 0.35 * n2 - 0.36) * 4.5);
                if (den2 > 0.002) {
                    var c2 = mix(vec3<f32>(0.3, 0.29, 0.29), vec3<f32>(0.14, 0.115, 0.095), saturate(young * 2.0)) * (li.sunc * (0.35 + 0.6 * n1) + li.amb * 0.8);
                    let a0 = p - l0.xyz;
                    let a1 = p - l1.xyz;
                    c2 = c2 + (lc0 * l0.w / (1.0 + dot(a0, a0) / 40.0) + lc1 * l1.w / (1.0 + dot(a1, a1) / 40.0)) * 1.5 * (0.4 + n2);
                    c = (c * den + c2 * den2) / (den + den2);
                    den = den + den2;
                }
            }
            st = min(st, sst * (0.8 + 0.4 * j));
        }
        if (den > 0.002) {
            let al = 1.0 - exp(-den * st * 0.42);
            acc = acc + tr * al * c;
            tm = tm + tr * al * t;
            wm = wm + tr * al;
            tr = tr * (1.0 - al);
        }
        t = t + st;
    }
    if (wm <= 0.0) {
        return none;
    }
    let tmean = tm / wm;
    let ap = (1.0 - exp(-tmean / 4000.0)) * 0.6;
    return array<vec4<f32>, 2>(vec4<f32>(mix(acc, li.haze * (1.0 - tr), ap), tr), vec4<f32>(tmean, 0.0, 0.0, 0.0));
}

// ---- the great cloud along one ray: premultiplied colour, transmittance; and how far off it is ------------------------------
fn nl_great(rd: vec3<f32>, C: vec3<f32>, a: f32, scene_len: f32, li: NlLight, j: f32) -> array<vec4<f32>, 2> {
    var none = array<vec4<f32>, 2>(vec4<f32>(0.0, 0.0, 0.0, 1.0), vec4<f32>(6.0e4, 0.0, 0.0, 0.0));
    if (a > 20.6) {
        return none;       // (all of it has come apart by then, its last baubles with it: nl_left)
    }
    var cl = nl_cloud(a, C);
    let tb = pl_box(rd, cl.lo, cl.hi);
    let t1 = min(tb.y, scene_len);
    let sg = ray_seg(rd, C, C + vec3<f32>(0.0, cl.k3.x, 0.0) + nl_lean(&cl, NL_TOP));
    if (t1 <= tb.x || sg.x > max(1.25 * cl.k0.y, cl.surge.x + cl.surge.y) + 40.0) {
        return none;
    }
    // (the baubles this ray passes near, the three nearest it)
    var o0 = vec4<f32>(0.0);
    var o1 = o0;
    var o2 = o0;
    var oi = vec3<i32>(0);
    var od = vec3<f32>(30.0);
    // (they hang on its skirts: none near a ray that passes well clear of those)
    if (a > 2.6 && a < 22.0 && sg.x < max(cl.k0.y, cl.k1.y) + 60.0) {
        for (var i = 0; i < NL_ORNS; i = i + 1) {
            var b = nl_bauble(&cl, i);
            let r = length(b.xyz - rd * dot(rd, b.xyz));
            if (r >= od.z) {
                continue;
            }
            b.w = nl_bauble_lit(&cl, i, b.w);
            if (b.w <= 0.003) {
                continue;
            }
            if (r < od.x) {
                o2 = o1;
                o1 = o0;
                o0 = b;
                oi = vec3<i32>(i, oi.x, oi.y);
                od = vec3<f32>(r, od.x, od.y);
            } else if (r < od.y) {
                o2 = o1;
                o1 = b;
                oi = vec3<i32>(oi.x, i, oi.y);
                od = vec3<f32>(od.x, r, od.y);
            } else if (r < od.z) {
                o2 = b;
                oi.z = i;
                od.z = r;
            }
        }
    }
    let oc0 = nl_bauble_c(oi.x) * o0.w;
    let oc1 = nl_bauble_c(oi.y) * o1.w;
    let oc2 = nl_bauble_c(oi.z) * o2.w;
    let ot = vec3<f32>(dot(rd, o0.xyz), dot(rd, o1.xyz), dot(rd, o2.xyz));
    let core = C + nl_star(a, vec2<f32>(1.0, 0.0), 0.0);
    let ember = exp(-a / 0.55);
    let glow = (1.0 - smoothstep(1.4, 3.8, a)) + 0.06 * exp(-a / 6.0);
    let hot = 1.0 - smoothstep(1.2, 3.2, a);
    let coreg = smoothstep(0.6, 1.8, a) * (1.0 - smoothstep(4.5, 8.0, a));
    // (someone standing under it or in it: a clear pocket round their eyes, the air under the skirts let clear, its fire low)
    let inw = 1.0 - smoothstep(95.0, 190.0, length(C.xz));
    let clear_low = inw * smoothstep(2.6, 4.6, a);
    var t = max(tb.x, 14.0 + 3.0 * j);
    var tr = 1.0;
    var acc = vec3<f32>(0.0);
    let ph = 0.8 + (0.5 + 1.6 * li.warm) * pow(saturate(dot(rd, li.L)), 5.0);
    var tmid = 0.0;
    var wmid = 0.0;
    var nl = 0;
    var lit_d = 0.0;
    var lc_face = 0.0;
    var lc_bulk = 1.0;
    var sky_occ = 0.0;
    var flat_up = 0.0;
    var em_y = 0.5;
    var em_n = 0.5;
    var em_g = 0.5;
    var em_k = 0.0;
    // (how far its lumps stand out, and how much of the way to them a stride may go: the tree's are smaller)
    let reach = mix(27.0, 22.0, cl.calm);
    let near = mix(0.68, 0.78, cl.calm);
    // (first on through the air to its skin, then in through it sample by sample: so neighbouring pixels, whose ways to it are each
    // their own length, light it together, which the card does far faster. No more than 96 steps in all.)
    var i = 0;
    loop {
        var p = vec3<f32>(0.0);
        var d0 = 0.0;
        var st = 0.0;
        var den = 0.0;
        var sd = vec4<f32>(0.0);
        var hy = 0.0;
        var ql = vec3<f32>(0.0);
        var rho = 0.0;
        var adv = 0.0;
        var done = true;
        for (; i < 96; i = i + 1) {
            if (t > t1 || tr < 0.06) {
                break;
            }
            p = rd * t;
            d0 = nl_body(&cl, p);
            if (d0 > reach + 10.0) {
                t = t + (d0 - reach - 3.0) * 0.8;
                continue;
            }
            st = max(clamp(t * 0.045, 2.2, 4.4), t * 0.012) * (0.75 + 0.5 * j);
            den = 0.0;
            sd = vec4<f32>(d0, 0.5, 4.0, 0.5);
            hy = p.y - C.y;
            // (the air let clear under the skirts)
            let low = clear_low * (1.0 - smoothstep(20.0, 46.0, hy));
            if (low > 0.98) {
                t = t + max(2.0 * st, (20.0 - hy) / max(rd.y, 0.12));
                continue;
            }
            // (its smoke thinning: let go of from the land up, eaten through from its thin places)
            var left = 1.0;
            if (cl.bare > 0.0) {
                // (as nl_left has it: whole still, or gone, whatever its noise)
                let from0 = 2.3 * saturate(hy / NL_TOP);
                if (cl.bare >= from0 + 5.61) {
                    left = 0.0;
                } else if (cl.bare > from0) {
                    let lq = (p - C - nl_lean(&cl, hy)) * (1.0 / 34.0) + vec3<f32>(7.0, -0.05 * a, 2.0);
                    left = nl_left(cl.bare, hy, 0.75 * nl_noise3(lq) + 0.25 * nl_noise3(lq * 2.7));
                }
            }
            if (left <= 0.0) {
                t = t + 2.0 * st;
                continue;
            }
            // (longer strides where it is thin, or the ray deep in it)
            st = st * (1.0 + 1.3 * (1.0 - left) + (0.6 + 1.2 * inw) * saturate(-d0 / 24.0) + 0.35 * inw);
            if (d0 < -PL_DM - 6.0) {
                sd = vec4<f32>(d0, 0.45, 4.0, 0.5);
                den = 1.0;
            } else if (d0 < reach + 3.0) {
                // (well off it the coarse lumps alone say how far)
                sd = nl_smoke(&cl, p, d0, d0 < 0.6 * reach);
                sd.z = sd.z + 3.5 * (1.0 - smoothstep(60.0, 170.0, t));
                let ramp = saturate(-(sd.x + (1.0 - left) * (3.0 + 24.0 * (1.0 - sd.w))) / (sd.z + 30.0 * (1.0 - left)));
                den = ramp * mix(saturate(0.15 + 1.7 * sd.w), 1.0, ramp * ramp);
            }
            den = den * exp(-5.0 * (1.0 - left)) * smoothstep(0.0, 0.12, left);
            ql = p - C - nl_lean(&cl, hy);
            rho = length(ql.xz);
            let sw = (1.0 - smoothstep(9.0, 28.0, hy)) * smoothstep(0.8 * cl.sr.x, 1.6 * cl.sr.x, rho);
            den = den * (1.0 - (0.62 + 0.30 * smoothstep(1.5, 6.0, a)) * sw) * smoothstep(5.0, 48.0, t) * (1.0 - low);
            adv = select(st, max(near * sd.x, (0.26 * st + 0.3) * min(1.0 + 0.07 * f32(i), 3.0)), sd.x > 0.0);
            // (a bauble's own light where the ray passes it, seen through what smoke is before it)
            if (o0.w > 0.0) {
                if (ot.x >= t && ot.x < t + adv) {
                    acc = acc + tr * oc0 * (6.0 * exp(-pow(od.x / 1.7, 2.0)) + 0.3 * exp(-od.x / 3.2));
                }
                if (ot.y >= t && ot.y < t + adv) {
                    acc = acc + tr * oc1 * (6.0 * exp(-pow(od.y / 1.7, 2.0)) + 0.3 * exp(-od.y / 3.2));
                }
                if (ot.z >= t && ot.z < t + adv) {
                    acc = acc + tr * oc2 * (6.0 * exp(-pow(od.z / 1.7, 2.0)) + 0.3 * exp(-od.z / 3.2));
                }
            }
            if (den > 0.002 || nl > 0) {
                done = false;
                break;
            }
            t = t + adv;
        }
        if (done) {
            break;
        }
        i = i + 1;
        if (den > 0.002) {
            if (nl == 0) {
                em_y = sd.y;
                em_n = nl_noise3(ql * (1.0 / 52.0) + vec3<f32>(6.1, -0.02 * a, 1.7));
                em_g = nl_noise3(ql * (1.0 / 25.0) + vec3<f32>(1.3, -0.02 * a, 9.2));
                em_k = smoothstep(0.42, 0.68, nl_noise3(ql * (1.0 / 40.0) + vec3<f32>(2.3, -0.03 * a, 5.1)));
            }
            // (close by, also wherever it has gone deeper since: the light of its skin held on into it showed as dots)
            let again = nl == 0 || (tr > 0.3 && nl % 3 == 0);
            if (again || (tr > 0.4 && t < 150.0 && abs(sd.x - lit_d) > 1.5)) {
                lit_d = sd.x;
                let fp = p + li.L * 6.5;
                lc_face = nl_smoke(&cl, fp, nl_body(&cl, fp), false).x - sd.x;
            }
            if (again) {
                let s1 = saturate((8.0 - nl_body(&cl, p + li.L * 15.0)) / 25.0);
                let s2 = saturate((8.0 - nl_body(&cl, p + li.L * 42.0)) / 34.0);
                lc_bulk = exp(-(s1 * 9.0 + s2 * 22.0) * 0.3);
                let du = nl_body(&cl, p + vec3<f32>(0.0, 14.0, 0.0));
                flat_up = saturate((du - d0) / 14.0);
                sky_occ = saturate((10.0 - du) / 30.0);
            }
            nl = nl + 1;
            let lam = saturate(0.25 + lc_face / 5.0);
            let tsun = lc_bulk * lam;
            let hh = saturate(hy / 230.0);
            let deep = saturate(-d0 / 45.0);
            let ao = (0.30 + 0.70 * sd.y) * (1.0 - 0.6 * deep) * (1.0 - 0.5 * sky_occ);
            let kb = em_k * saturate(1.5 - 1.6 * em_y);
            let mv = (0.9 + 0.2 * (sd.w - 0.5) + 0.25 * (sd.y - 0.5)) * (1.0 - 0.2 * kb);
            // (what the burst burnt freezes as it goes: its crowns first, then down into the folds)
            let froze = smoothstep(0.35, 1.5, a + 1.5 * (sd.y - 0.6) + 0.8 * (em_n - 0.5));
            // (powder snow, heaped on the boughs' tops; under them and in between the fir's own green, frosted)
            let heap = smoothstep(0.10, 0.62, flat_up * (0.6 + 0.6 * sd.y) + 0.22 * (sd.w - 0.5) + 0.16 * (sd.y - 0.4));
            let bough = smoothstep(14.0 * cl.grown, 30.0 * cl.grown, hy) * smoothstep(0.6, 1.8, a);
            var alb = mix(vec3<f32>(0.24, 0.17, 0.13), mix(vec3<f32>(0.80, 0.85, 0.92), mix(vec3<f32>(0.075, 0.24, 0.15), vec3<f32>(0.90, 0.93, 0.97), heap), bough), froze) * mv;
            // (the trunk wound in red and white, the strands' edges torn)
            let stemw = smoothstep(0.8, 2.4, a) * (1.0 - smoothstep(1.15 * cl.sr.y + 4.0, 1.6 * cl.sr.y + 12.0, rho)) * (1.0 - smoothstep(cl.k0.z + 2.0, cl.k0.z + 26.0, hy)) * smoothstep(-2.0, 14.0, hy);
            if (stemw > 0.01) {
                let sp = nl_stripe(atan2(ql.z, ql.x), ql.y, a) + 1.3 * (sd.w - 0.5) + 0.7 * (sd.y - 0.45);
                alb = mix(alb, mix(vec3<f32>(0.88, 0.90, 0.94), vec3<f32>(0.46, 0.018, 0.022), smoothstep(-0.28, 0.28, sp)) * (0.7 + 0.6 * sd.y), stemw * 0.94);
            }
            // (lit as snow is: white where the light falls, a clear blue in its shade, light coming through its thin edges)
            let mu = saturate(dot(rd, li.L));
            let thin = exp(min(d0, 0.0) / 9.0);
            let through = (0.35 + 0.5 * thin * pow(mu, 3.0) * 2.4);
            var c = alb * (li.skyl * vec3<f32>(0.74, 0.96, 1.26) * (0.80 * ao * (0.5 + 0.5 * hh)) + vec3<f32>(0.13, 0.20, 0.33) * (li.day * 0.95 * ao)
                + vec3<f32>(0.042, 0.066, 0.118) * ((1.0 - li.day) * ao * (0.6 + 0.8 * hh))
                + li.sunc * vec3<f32>(0.98, 0.96, 0.92) * (0.66 * tsun * (0.70 + ph * 0.32 + through * 0.4)));
            // (the burst's own heat: white, then gold on its lumps' crowns, and the last of it deep in the folds)
            let capw = hot * (1.0 - 0.8 * stemw) * smoothstep(-8.0, 6.0, hy);
            let inner = 1.0 - exp(min(d0, 0.0) / 14.0);
            let surf = 1.5 * (1.0 - smoothstep(1.4, 3.6, a)) + 0.6 * exp(-a / 1.0);
            let e = (ember * 5.0 + surf + glow * (0.06 + 3.2 * inner * inner * (exp(-a / 4.0) + 0.12)) * (0.3 + 1.4 * (1.0 - flat_up))) * capw
                * mix(0.1 + 2.3 * (1.0 - sd.y) * (1.0 - sd.y), (0.05 + 0.75 * smoothstep(0.2, 1.0, em_y)) * (1.0 - 0.6 * kb), smoothstep(0.3, 1.1, a));
            let tcol = mix(mix(vec3<f32>(0.9, 0.12, 0.03), vec3<f32>(2.8, 0.9, 0.15), saturate(glow * 1.3 + 0.15 * inner)), vec3<f32>(3.4, 3.0, 2.4), ember);
            let lowlit = (1.0 - capw) * (ember * 2.0 + 0.42 * glow * exp(-rho / 60.0)) * exp(-max(hy, 0.0) / 70.0) * 0.4 * (0.35 + 1.3 * (1.0 - sd.y));
            let whole = smoothstep(0.2, 0.9, a);
            let la = a * (0.6 + 1.6 * saturate((em_n - 0.25) * 2.0)) * (0.55 + 0.9 * sd.y);
            let ht = exp(-la / 0.8);
            let hue = mix(vec3<f32>(1.25, 0.24, 0.05), vec3<f32>(0.9, 0.12, 0.05), smoothstep(0.54, 0.68, em_g));
            let fc = mix(mix(hue, vec3<f32>(2.5, 0.62, 0.07), smoothstep(0.16, 0.45, ht)), vec3<f32>(3.2, 2.1, 0.85), smoothstep(0.5, 0.95, ht));
            let fold = pow(1.0 - sd.y, 2.0) * smoothstep(0.4, 1.2, a) * (1.0 - smoothstep(1.8, 3.6, a));
            let fe = (1.25 * ht * ht + 0.12 * ht + 0.8 * fold) * hot;
            let en = e * (1.0 + 1.6 * (1.0 - li.day)) * (1.0 - whole);
            c = c * (1.0 - saturate(en * 1.2 + fe * whole)) + tcol * (en * 0.6 + lowlit) + fc * (fe * whole * 0.62);
            // (what is left of the fire going up inside it, warm in its creases; then a cold light deep in the snow)
            {
                let cre = (1.0 - sd.y) * (1.0 - sd.y);
                let dc = p - core;
                let g = coreg * exp(-dot(dc, dc) / 900.0) * (0.35 + 1.2 * cre);
                let gone = 1.0 - smoothstep(0.5, 4.0, cl.bare);
                let warm = smoothstep(1.2, 2.6, a) * exp(-max(a - 2.2, 0.0) / 1.9) * cre * (0.5 + 0.9 * em_k);
                let ice = smoothstep(2.4, 5.5, a) * cre * (0.35 + 0.65 * em_n) * gone * (1.0 - 0.7 * stemw);
                c = c + vec3<f32>(1.9, 0.52, 0.09) * warm * 0.42 + vec3<f32>(2.6, 1.7, 0.75) * g * 0.9 + vec3<f32>(0.10, 0.26, 0.46) * ice * mix(0.30, 0.42, li.day);
                // (and lit by the baubles in it)
                let e0 = p - o0.xyz;
                let e1 = p - o1.xyz;
                let e2 = p - o2.xyz;
                c = c + (oc0 / (1.0 + dot(e0, e0) / 7.0) + oc1 / (1.0 + dot(e1, e1) / 7.0) + oc2 / (1.0 + dot(e2, e2) / 7.0)) * (0.35 + 0.65 * sd.y) * 0.5;
            }
            let al = 1.0 - exp(-den * 0.42 * st);
            acc = acc + tr * al * c;
            tmid = tmid + tr * al * t;
            wmid = wmid + tr * al;
            tr = tr * (1.0 - al);
        }
        t = t + adv;
    }
    if (tr > 0.999 && wmid <= 0.0 && o0.w <= 0.0) {
        return none;
    }
    let dist = select(sg.y, tmid / max(wmid, 1.0e-4), wmid > 1.0e-3);
    let ap = (1.0 - exp(-dist / 4000.0)) * 0.7 * mix(0.25, 1.0, smoothstep(2.0, 5.0, a));
    return array<vec4<f32>, 2>(vec4<f32>(mix(acc, li.haze * (1.0 - tr), ap), tr), vec4<f32>(dist, 0.0, 0.0, 0.0));
}

// How far off the smoke of a pixel is, by how much of what is seen each of two has: one at `t0` letting `a0` through, one at `t1`
// letting `a1` (a wisp in front moves it hardly at all: taken as the nearer of the two it flipped from pixel to pixel).
fn nl_depth(t0: f32, a0: f32, t1: f32, a1: f32) -> f32 {
    if (t0 > 5.9e4) {
        return t1;
    }
    let near1 = t1 < t0;
    let w0 = (1.0 - a0) * select(1.0, a1, near1);
    let w1 = (1.0 - a1) * select(a0, 1.0, near1);
    return (t0 * w0 + t1 * w1) / max(w0 + w1, 1.0e-5);
}

// ---- the trails: the sleigh's smoke, the presents' fuses, the last one's fall, the big debris' -----------------------------
// (laid over what the half-size stage has; what lies behind the great cloud, `col_t` off, left out)
var<private> nl_ember: bool;
fn nl_trails(hc: ptr<function, vec4<f32>>, rd: vec3<f32>, C: vec3<f32>, time: f32, far: f32, ct: f32, li: NlLight, px_a: f32) {
    let wind = pl_wind();
    // (the sleigh's: a thin black ribbon off its furnace, lit red where it leaves it, hanging along its way for a while)
    // (and once he has gone into his star it thins away where he left it)
    let since = max(time - NL_GLINT, 0.0);
    let sl = select(pl_v3(NL_SLEIGH), pl_v3(NL_STARW), since > 0.0);
    let eng = pl_w(NL_SLEIGH + 3u);
    if (pl_w(0u) > 1.0 && time > -0.8 && (eng > 0.0 || (since > 0.0 && since < 5.3)) && nl_by(NL_NEAR_TRAIL, C, rd, 2.0 * px_a)) {
        let dt = 0.16;
        let k0 = pl_w(NL_NEAR_STEP);
        var qa = C + sl + vec3<f32>(0.0, -2.0 + 0.5 * since, 0.0) + wind * since;
        var agea = since;
        var best = vec4<f32>(0.0);
        var skip = false;
        for (var i = 0; i < 34; i = i + 1) {
            let te = (k0 - f32(i)) * dt;
            if (te < -1.0) {
                break;
            }
            let age = time - te;
            // (six pieces of it at a time: none of them looked at where the ray passes well clear of them all)
            if (i % 6 == 0) {
                skip = !nl_by(NL_NEAR_SIX + 4u * u32(i / 6), C, rd, 2.0 * px_a);
            }
            if (skip && i % 6 != 5) {
                continue;
            }
            // (each hangs where it left him, blown about and rising: NlNear)
            let qb = C + pl_v3(NL_NEAR_NODE + 3u * u32(i));
            if (skip) {
                qa = qb;
                agea = age;
                continue;
            }
            let v = nl_piece(best.x, 1.9, rd, qa, qb, vec2<f32>(agea, age), 1.1, 1.7, far, ct, C, wind, px_a);
            let k = v.x * exp(-v.w / 1.9) * (1.0 - smoothstep(3.6, 5.3, v.w)) * smoothstep(0.02, 0.12, v.w) * smoothstep(-1.0, 0.9, time - v.w);
            if (k > best.x) {
                best = vec4<f32>(k, v.yzw);
            }
            qa = qb;
            agea = age;
        }
        if (best.x > 0.0) {
            let al = 1.0 - exp(-best.x * 0.5);
            let c = vec3<f32>(0.055, 0.05, 0.05) * (li.sunc * (0.4 + 0.8 * best.y) + li.amb) + vec3<f32>(2.4, 0.5, 0.06) * exp(-best.w / 0.16) * best.y * eng;
            pl_over(hc, mix(c, li.haze, (1.0 - exp(-best.z / 3000.0)) * 0.7), al);
        }
    }
    // (the thrown presents': a fuse's smoke, thin and white, gone within a second or two)
    if (time > 8.6 && time < 26.0) {
        for (var i = 0; i < NL_THROWS; i = i + 1) {
            let b = NL_THR + 5u * u32(i);
            let t0 = pl_w(b);
            let t1 = pl_w(b + 1u);
            if (time < t0 || time > t1 + 1.6) {
                continue;
            }
            let te1 = min(time, t1);
            let live = pl_w(NL_THROWN + 4u * u32(i) + 3u) > 0.5;
            var fix = vec3<f32>(0.0);
            if (live) {
                fix = pl_v3(NL_THROWN + 4u * u32(i)) - nl_thrown(i, time);
            }
            let pa = nl_thrown(i, t0);
            let pb = nl_thrown(i, te1);
            let mid = C + 0.5 * (pa + pb);
            let r = 0.6 * length(pb - pa) + 14.0;
            if (length(mid - rd * max(dot(mid, rd), 0.0)) > r) {
                continue;
            }
            var qa = C + pb + fix;
            var best = vec4<f32>(0.0);
            for (var s = 1; s <= 10; s = s + 1) {
                let te = mix(te1, t0, f32(s) / 10.0);
                let qb = C + nl_thrown(i, te) + fix * exp(-(te1 - te) * 4.0) + wind * (time - te);
                let v = nl_piece(best.x, 0.7, rd, qa, qb, vec2<f32>(time - mix(te1, t0, f32(s - 1) / 10.0), time - te), 0.5, 1.5, far, ct, C, wind, px_a);
                let k = v.x * exp(-v.w / 0.7);
                if (k > best.x) {
                    best = vec4<f32>(k, v.yzw);
                }
                qa = qb;
            }
            if (best.x > 0.0) {
                pl_over(hc, vec3<f32>(0.4, 0.39, 0.38) * (li.sunc * (0.4 + 0.6 * best.y) + li.amb * 0.8) + vec3<f32>(2.0, 0.7, 0.15) * exp(-best.w / 0.1) * 0.6, 1.0 - exp(-best.x * 0.35));
            }
        }
    }
    // (the last one's: thick and long)
    if (time > NL_DROP && time < NL_HIT + 3.4) {
        let te1 = min(time, NL_HIT);
        let sz = pl_w(NL_LAST + 3u);
        let bb = nl_fall(NL_DROP) + C;
        let be = nl_fall(te1) + C;
        let h = ray_seg(rd, bb, be);
        if (h.x < 40.0) {
            var fix = vec3<f32>(0.0);
            if (sz > 0.0) {
                fix = pl_v3(NL_LAST) - nl_fall(time);
            }
            var qa = be + fix;
            var agea = time - te1;
            var best = vec4<f32>(0.0);
            let n = 30;
            for (var s = 1; s <= n; s = s + 1) {
                let u = f32(s) / f32(n);
                let te = mix(te1, NL_DROP + 0.12, u);
                if (te > te1) {
                    break;
                }
                let age = time - te;
                let wob = vec3<f32>(sin(te * 9.1), 0.0, cos(te * 7.7)) * min(age, 2.0) * 0.8;
                let qb = C + nl_fall(te) + fix * exp(-(te1 - te) * 3.0) + wind * age + wob;
                let v = nl_piece(best.x, 2.6, rd, qa, qb, vec2<f32>(agea, age), 1.8, 2.6, far, ct, C, wind, px_a);
                let k = v.x * exp(-v.w / 2.6) * smoothstep(0.0, 0.1, v.w);
                if (k > best.x) {
                    best = vec4<f32>(k, v.yzw);
                }
                qa = qb;
                agea = age;
            }
            if (best.x > 0.0) {
                let c = vec3<f32>(0.16, 0.145, 0.14) * (li.sunc * (0.35 + 0.8 * best.y) + li.amb * 0.9) + vec3<f32>(2.6, 0.75, 0.14) * exp(-best.w / 0.22) * (0.3 + best.y) * step(time, NL_HIT);
                pl_over(hc, mix(c, li.haze, (1.0 - exp(-best.z / 3000.0)) * 0.7), (1.0 - exp(-best.x * 0.4)) * exp(-max(time - NL_HIT, 0.0) / 1.1) * (1.0 - smoothstep(2.0, 3.4, time - NL_HIT)));
            }
        }
    }
    // (the big debris that burns: each its parabola, black smoke off it)
    if (time > NL_HIT && time < NL_HIT + 16.0) {
        for (var i = 0; i < NL_TRAILS; i = i + 1) {
            if (!nl_by(NL_NEAR_SMOKING + 4u * u32(i), C, rd, 8.0 * px_a)) {
                continue;
            }
            let b = NL_TRAIL + NL_TRAIL_W * u32(i);
            let t0 = pl_w(b + 3u);
            let t1 = pl_w(b + 7u);
            if (t0 <= 0.0 || time <= t0 || time > t1 + 3.0) {
                continue;
            }
            let p0 = pl_v3(b);
            let v0 = pl_v3(b + 4u);
            let s1 = min(time, t1) - t0;
            let s0 = max(time - t0 - 3.0, 0.0);
            if (s0 >= s1) {
                continue;
            }
            // (and whether the ember it is itself is near, for the join: nl_ember)
            if (time <= t1) {
                let P = C + p0 + v0 * (time - t0) - vec3<f32>(0.0, 0.5 * NL_G * (time - t0) * (time - t0), 0.0);
                nl_ember = nl_ember || length(P - rd * dot(rd, P)) < 14.0 + 6.0 * px_a * length(P);
            }
            let qe = C + p0 + v0 * s1 - vec3<f32>(0.0, 0.5 * NL_G * s1 * s1, 0.0);
            let qs = C + p0 + v0 * s0 - vec3<f32>(0.0, 0.5 * NL_G * s0 * s0, 0.0);
            let sm = 0.5 * (s0 + s1);
            let qm = C + p0 + v0 * sm - vec3<f32>(0.0, 0.5 * NL_G * sm * sm, 0.0);
            // (none of its pieces looked at where the ray passes clear of its two halves, or they lie behind the cloud)
            let h0 = ray_seg(rd, qs + wind * (time - t0 - s0), qm + wind * (time - t0 - sm));
            let h1 = ray_seg(rd, qm + wind * (time - t0 - sm), qe + wind * (time - t0 - s1));
            let r = 11.0 + NL_G * (s1 - s0) * (s1 - s0) / 32.0;
            if (min(h0.x, h1.x) > max(r, r * px_a * 0.25 * min(h0.y, h1.y)) || min(h0.y, h1.y) > ct + 40.0) {
                continue;
            }
            var qa = qe;
            var best = vec4<f32>(0.0);
            for (var s = 1; s <= 9; s = s + 1) {
                let se = mix(s1, s0, f32(s) / 9.0);
                let age = time - t0 - se;
                let qb = C + p0 + v0 * se - vec3<f32>(0.0, 0.5 * NL_G * se * se - 0.6 * age, 0.0) + wind * age;
                let v = nl_piece(best.x, 1.1, rd, qa, qb, vec2<f32>(time - t0 - mix(s1, s0, f32(s - 1) / 9.0), age), 0.9, 1.5, far, ct, C, wind, px_a);
                let k = v.x * exp(-v.w / 1.1) * (1.0 - smoothstep(1.8, 3.0, v.w));
                if (k > best.x) {
                    best = vec4<f32>(k, v.yzw);
                }
                qa = qb;
            }
            if (best.x > 0.0) {
                let c = vec3<f32>(0.1, 0.09, 0.085) * (li.sunc * (0.4 + 0.8 * best.y) + li.amb * 0.9) + vec3<f32>(2.4, 0.6, 0.08) * exp(-best.w / 0.14) * step(time, t1);
                pl_over(hc, mix(c, li.haze, (1.0 - exp(-best.z / 3000.0)) * 0.7), 1.0 - exp(-best.x * 0.4));
            }
        }
    }
}

// ---- the moon ------------------------------------------------------------------------------------------------------
// Drawn as the frost on the picture is: big squares in a few cold tones, NL_MOON_N of them across, nothing smooth but the light round it.
const NL_MOON_N: f32 = 48.0;
// Which of its four tones the ground has at square `c`: broad dark seas, a few craters, one step darker down its far side.
fn nl_moon_tone(c: vec2<f32>) -> f32 {
    let p = (c + 0.5) / (0.5 * NL_MOON_N) - 1.0;
    let n = vec3<f32>(p, sqrt(max(1.0 - dot(p, p), 0.0)));
    let sea = gfbm3(pl_rot(1, n * 1.5) + vec3<f32>(3.7, 1.2, 0.4), 3);
    var a = 3.0 - step(0.47, sea) - step(0.56, sea);
    for (var i = 0u; i < 7u; i = i + 1u) {
        let h = vec3<f32>(mh(i, 41u, 3u), mh(i, 41u, 4u), mh(i, 41u, 5u));
        let q = c - floor((0.5 + 0.40 * vec2<f32>(cos(h.x * 6.2831853), sin(h.x * 6.2831853)) * sqrt(h.y)) * NL_MOON_N);
        let r = 1.3 + 2.4 * h.z * h.z;
        let d = length(q);
        // (a dark floor, its lit wall up and to the left)
        a = a - step(d, r) + step(r, d) * step(d, r + 0.9) * step(q.x - q.y, -1.5);
    }
    return clamp(a - step(0.93, length(p - vec2<f32>(-0.13, 0.13))), 0.0, 3.0);
}
// The snowflake across its face, square by square: six arms, the slanting ones two along for one up, each with two pairs of branches.
fn nl_moon_flake(c: vec2<f32>) -> bool {
    let q = floor(abs(c + 0.5 - 0.5 * NL_MOON_N));
    let h = floor(q.x * 0.5);
    let up = q.y - h;
    let up9 = q.y - 4.0 + floor((q.x - 9.0) * 0.5);
    let up14 = q.y - 7.0 + floor((q.x - 14.0) * 0.5);
    return (q.x < 0.5 && q.y < 21.5)
        || (q.x < 19.5 && up > -0.5 && up < 1.5)
        || (abs(up - 8.0) < 0.5 && q.x < 8.5) || (abs(up - 13.0) < 0.5 && q.x < 6.5)
        || (abs(q.x - 9.0) < 0.5 && q.y > 3.5 && q.y < 9.5) || (abs(q.x - 14.0) < 0.5 && q.y > 6.5 && q.y < 11.5)
        || (q.x > 8.5 && q.x < 16.5 && abs(up9) < 0.5) || (q.x > 13.5 && q.x < 20.5 && abs(up14) < 0.5);
}
// Which square of it `v` (its face from -1 to 1) lies in; and that square's colour, linear, .w 0 off it.
fn nl_moon_sq(v: vec2<f32>) -> vec2<f32> {
    return floor((v * 0.5 + 0.5) * NL_MOON_N);
}
fn nl_moon_at(c: vec2<f32>) -> vec4<f32> {
    let p = (c + 0.5) / (0.5 * NL_MOON_N) - 1.0;
    if (dot(p, p) > 1.0) {
        return vec4<f32>(0.0);
    }
    let t = nl_moon_tone(c);
    var col = vec3<f32>(0.40, 0.46, 0.60) + vec3<f32>(0.10, 0.1033, 0.0867) * t;
    if (nl_moon_flake(c)) {
        col = mix(col, vec3<f32>(0.93, 0.97, 1.0), 0.72);
    }
    return vec4<f32>(srgb_to_linear(col), 1.0);
}
// It stands there the strike long (the game's own is hidden: NlClient.gameMoon), and goes as the evening lifts.
fn nl_moon_on(time: f32) -> f32 {
    return step5(NL_MOON_IN, NL_MOON_UP, time) * (1.0 - step5(NL_LEN - 3.5, NL_LEN - 0.3, time)) * step(1.0e-6, pl_w(12u));
}
// The moon in the sky's own light `col`: huge, low behind the team as they cross it.
fn nl_moon(col: vec3<f32>, rd: vec3<f32>, time: f32, li: NlLight, px_a: f32) -> vec3<f32> {
    let m = pl_v3(9u);
    let R = pl_w(12u);
    let on = nl_moon_on(time);
    if (R <= 0.0 || on <= 0.0) {
        return col;
    }
    if (dot(rd, m) < 0.6) {
        return col;
    }
    let ux = normalize(cross(m, vec3<f32>(0.0, 1.0, 0.0)));
    let uy = cross(ux, m);
    let v = vec2<f32>(dot(rd, ux), dot(rd, uy)) / R;
    let r = length(v);
    // (its light in the air round it)
    let halo = 0.26 * exp(-max(r - 0.95, 0.0) / 0.17) + 0.12 * exp(-max(r - 0.95, 0.0) / 0.85);
    var o = col + vec3<f32>(0.42, 0.62, 1.0) * halo * on * (1.0 - 0.5 * li.day);
    if (r < 1.05) {
        // (four looks a pixel: its squares' edges, a little off level, crawled as the view turned)
        let e = 0.25 * px_a / R;
        // (nearly always all in one square: then it is worked out once)
        let c0 = nl_moon_sq(v + vec2<f32>(e, 0.4 * e));
        let c1 = nl_moon_sq(v + vec2<f32>(-0.4 * e, e));
        let c2 = nl_moon_sq(v + vec2<f32>(-e, -0.4 * e));
        let c3 = nl_moon_sq(v + vec2<f32>(0.4 * e, -e));
        var mc = vec4<f32>(0.0);
        var last = vec4<f32>(0.0);
        var had = vec2<f32>(-1.0e3);
        for (var i = 0; i < 4; i = i + 1) {
            let c = select(select(c0, c1, i == 1), select(c2, c3, i == 3), i > 1);
            if (any(c != had)) {
                last = nl_moon_at(c);
                had = c;
            }
            mc = mc + 0.25 * last;
        }
        o = o * (1.0 - mc.w * on) + (mc.rgb + col * 0.12 * mc.w) * on;
    }
    return o;
}

// ---- the beams ---------------------------------------------------------------------------------------------------------
struct NlBeamOut {
    core: vec4<f32>,
    glow: vec3<f32>,
    light: vec3<f32>,
}
fn nl_beams(rd: vec3<f32>, rel: vec3<f32>, sky: bool, scene_len: f32, C: vec3<f32>, time: f32, seed: u32, px_a: f32, up_a: f32, up_t: f32) -> NlBeamOut {
    var o: NlBeamOut;
    o.core = vec4<f32>(0.0);
    o.glow = vec3<f32>(0.0);
    o.light = vec3<f32>(0.0);
    for (var i = 0u; i < 9u; i = i + 1u) {
        let b = NL_BEAM + NL_BEAM_W * i;
        let pw = pl_w(b + 3u);
        let ch = pl_w(b + 11u);
        if (pw <= 0.0 && ch <= 0.0) {
            continue;
        }
        let A = C + pl_v3(b);
        let c = pl_v3(b + 8u);
        let cm = c / max(max(c.r, max(c.g, c.b)), 1.0e-3);
        let hot = mix(cm, vec3<f32>(1.0), 0.6);
        // ---- at the antlers: light gathered in, then the root of the beam
        let ta = dot(rd, A);
        let ra = length(A - rd * ta);
        if (ta > 0.0 && ra < 16.0) {
            let va = 1.0 - smoothstep(-1.0, 3.0, ta - scene_len);
            let sva = mix(1.0, up_a, smoothstep(-4.0, 10.0, ta - up_t));
            let rw = max(0.55 + 0.5 * pw, ta * px_a * 1.3);
            let lit = (0.7 * ch * ch + 1.4 * pw) * va * sva;
            o.glow = o.glow + (hot * 2.6 * exp(-pow(ra / rw, 2.0)) + cm * 0.5 / (1.0 + pow(ra / (2.2 * rw), 2.0)) * exp(-ra / 6.0)) * lit;
            if (ch > 0.02) {
                for (var s = 0u; s < 9u; s = s + 1u) {
                    let hs = mh(i * 16u + s, seed, 0x611u);
                    let run = time * (1.5 + hs) + hs * 9.0;
                    let f = fract(run);
                    let e = u32(floor(run)) * 9u + s;
                    let y = 2.0 * mh(e, seed, 0x612u + i) - 1.0;
                    let an = TAU * mh(e, seed, 0x632u + i) + 1.6 * f;
                    let dir = vec3<f32>(cos(an) * sqrt(1.0 - y * y), y, sin(an) * sqrt(1.0 - y * y));
                    let r1 = 9.0 * (1.0 - f) * (1.0 - f);
                    let h = ray_seg(rd, A + dir * r1, A + dir * (r1 + 0.5 + 2.6 * f * (1.0 - f)));
                    let w = max(0.05, h.y * px_a * 0.8);
                    o.glow = o.glow + mix(cm, vec3<f32>(1.0), 0.45) * exp(-pow(h.x / w, 2.0)) * (0.05 / w) * 9.0 * f * (1.0 - f) * ch * va;
                }
            }
        }
        if (pw <= 0.0) {
            continue;
        }
        let B = C + pl_v3(b + 4u);
        let hw = pl_w(b + 7u);
        let AB = B - A;
        let len = max(length(AB), 1.0);
        let d = AB / len;
        let h = ray_seg(rd, A, B);
        let vis = 1.0 - smoothstep(-1.0, 5.0, h.y - scene_len);
        let sv = mix(1.0, up_a, smoothstep(-6.0, 14.0, h.y - up_t));
        let s = h.z * len;
        // (drawn in at the antlers, a little wider where it lands)
        let w0 = hw * 0.36 * (0.32 + 0.68 * smoothstep(0.0, 34.0, s)) * (0.6 + 0.4 * pw);
        let w = max(w0, h.y * px_a * 1.1);
        if (h.x < w * 22.0 && vis > 0.0) {
            let sq = normalize(cross(rd, d) + vec3<f32>(0.0, 1.0e-5, 0.0));
            let lat = dot(rd * h.y - (A + AB * h.z), sq);
            // (past its ends the ray's nearest point is the end itself: how far off then, not across)
            let x = select(lat, h.x * sign(lat + 1.0e-6), h.z <= 0.0 || h.z >= 1.0) / w;
            // (none of it on the eye itself as one passes close by)
            let k = (w0 / w) * vis * sv * pw * smoothstep(1.0, 22.0, h.y);
            var core = 0.0;
            var sheath = 0.0;
            var strand = 0.0;
            if (abs(x) < 4.0) {
                // (what flows down it: long torn streaks of it, faster than the eye can hold)
                let f1 = gnoise2(vec2<f32>(x * 0.8 + f32(i) * 7.3, s / (hw * 5.0) - time * 21.0));
                let f2 = gnoise2(vec2<f32>(x * 2.4 + f32(i) * 3.1, s / (hw * 1.9) - time * 47.0));
                let xw = x + (f1 - 0.5) * 0.55;
                core = exp(-pow(xw / 0.36, 2.0)) * (0.72 + 0.6 * f2);
                sheath = exp(-xw * xw * 0.55) * (0.25 + 1.5 * f1 * (0.4 + f2));
                // (three strands of it wound round the core, in front and behind)
                for (var e = 0; e < 3; e = e + 1) {
                    let ph = s / (hw * 2.4) - time * 26.0 + 2.0944 * f32(e) + 2.4 * (f1 - 0.5);
                    let off = (1.15 + 0.55 * f1) * sin(ph);
                    strand = strand + exp(-pow((x - off) / 0.24, 2.0)) * (0.5 + 0.5 * cos(ph)) * (0.4 + 1.2 * f2);
                }
            }
            let air = 0.34 / (1.0 + pow(x / 2.6, 2.0)) + 0.05 / (1.0 + pow(x / 9.0, 2.0)) * (1.0 - smoothstep(12.0, 22.0, abs(x)));
            let cc = saturate(core * k * 1.15);
            o.core = vec4<f32>(o.core.rgb * (1.0 - cc) + mix(hot, vec3<f32>(1.0), 0.5) * 1.35 * cc, o.core.a + (1.0 - o.core.a) * cc);
            o.glow = o.glow + (cm * (1.15 * sheath + 1.0 * strand) + c * 1.5 * air) * k;
        }
        // ---- where it meets the land
        let rb = length(B - rd * max(dot(rd, B), 0.0));
        let tb = dot(rd, B);
        if (!sky) {
            let dl = length(rel - B);
            o.light = o.light + cm * pw * (4.5 / (1.0 + pow(dl / (1.5 * hw), 2.0)) + 0.55 / (1.0 + pow(dl / 30.0, 2.0)));
            if (dl < 4.0 * hw) {
                // (the land molten round it, thrown out in tongues)
                let v = rel - B;
                let an = atan2(v.z, v.x);
                let n = gnoise2(vec2<f32>(an * 2.6 + f32(i) * 5.0, dl / 2.6 - time * 13.0));
                let m = exp(-pow(dl / (hw * (0.7 + 1.1 * n)), 2.0));
                o.glow = o.glow + mix(cm, vec3<f32>(1.0, 0.95, 0.85), m * m * 0.8) * m * 2.1 * pw * sv;
            }
        }
        if (tb > 0.0 && rb < 40.0) {
            let vb = 1.0 - smoothstep(0.0, 8.0, tb - scene_len - hw);
            let sb = mix(1.0, up_a, 0.6 * smoothstep(-6.0, 14.0, tb - up_t));
            o.glow = o.glow + cm * (0.7 * exp(-pow(rb / (1.3 * hw), 2.0)) + 0.26 * exp(-rb / (2.4 * hw))) * pw * vb * sb;
            // (sparks thrown up and back out of it)
            let back = normalize(vec3<f32>(A.x - B.x, 0.0, A.z - B.z) + vec3<f32>(1.0e-3, 0.0, 0.0));
            for (var e = 0u; e < 12u; e = e + 1u) {
                let hs = mh(i * 16u + e, seed, 0x651u);
                let run = time * (1.7 + 0.9 * hs) + hs * 17.0;
                let f = fract(run);
                let id = u32(floor(run)) * 12u + e;
                let an = TAU * mh(id, seed, 0x652u + i);
                let sp = 9.0 + 26.0 * mh(id, seed, 0x662u + i);
                let v = (vec3<f32>(cos(an), 0.0, sin(an)) + 0.7 * back) * sp + vec3<f32>(0.0, 13.0 + 25.0 * mh(id, seed, 0x672u + i), 0.0);
                let T = f / (1.7 + 0.9 * hs);
                let T2 = max(T - 0.035, 0.0);
                let p1 = B + v * T - vec3<f32>(0.0, 38.0 * T * T, 0.0);
                let p2 = B + v * T2 - vec3<f32>(0.0, 38.0 * T2 * T2, 0.0);
                let q = ray_seg(rd, p1, p2);
                if (q.y < scene_len + 1.0) {
                    let wd = max(0.13, q.y * px_a * 0.75);
                    o.glow = o.glow + mix(vec3<f32>(1.0, 0.9, 0.7), cm, saturate(f * 1.7)) * exp(-pow(q.x / wd, 2.0)) * (0.13 / wd) * 5.0 * (1.0 - f) * (1.0 - f) * pw;
                }
            }
        }
    }
    // (nine of them add up without going white: the sum held down by its brightest channel, its hue kept)
    let gm = max(o.glow.r, max(o.glow.g, o.glow.b));
    o.glow = o.glow / (1.0 + 0.42 * gm);
    let lm = max(o.light.r, max(o.light.g, o.light.b));
    o.light = o.light / (1.0 + 0.16 * lm);
    return o;
}
// The cuts in the land still glowing: molten, then a crust with its colour alive in the cracks.
fn nl_scars(q: vec3<f32>, time: f32) -> vec3<f32> {
    if (time < 6.9 || time > 26.0 || length(q.xz) > NL_ARM + 16.0) {
        return vec3<f32>(0.0);
    }
    var hot = vec3<f32>(0.0);
    var cool = vec3<f32>(0.0);
    let fr = gnoise2(q.xz * 0.23);
    for (var i = 0; i < NL_CUTS; i = i + 1) {
        let b = NL_CUT + NL_CUT_W * u32(i);
        if (pl_w(b + 4u) > time) {
            break;
        }
        if (time - pl_w(b + 5u) > 9.0) {
            continue;
        }
        let A = vec2<f32>(pl_w(b), pl_w(b + 1u));
        let AB = vec2<f32>(pl_w(b + 2u), pl_w(b + 3u)) - A;
        let u = saturate(dot(q.xz - A, AB) / dot(AB, AB));
        let off = q.xz - A - AB * u;
        let w = pl_w(b + 6u) * (0.75 + 0.5 * fr);
        let d2 = dot(off, off) / (w * w);
        if (d2 > 6.0) {
            continue;
        }
        let age = time - nl_cut_t(b, u);
        if (age < 0.0 || age > 9.0) {
            continue;
        }
        let c = nl_rgb(nl_word(b + 7u));
        let cm = c / max(max(c.r, max(c.g, c.b)), 1.0e-3);
        let k = exp(-1.4 * d2);
        hot = hot + mix(cm, vec3<f32>(1.0, 0.9, 0.75), 0.7 * exp(-age / 0.22)) * k * 1.8 * exp(-age / 0.42);
        cool = cool + mix(cm, vec3<f32>(1.0, 0.16, 0.03), 0.35 * smoothstep(0.5, 4.0, age)) * k * (0.95 * exp(-age / 1.7) + 0.16 * exp(-age / 3.6)) * (1.0 - smoothstep(6.0, 9.0, age));
    }
    if (cool.r + cool.g + cool.b < 0.004) {
        return hot;
    }
    let n = nl_noise3(q * 0.42);
    let n2 = nl_noise3(q * 1.1 + 5.0);
    let crack = exp(-pow((n - 0.5) * 11.0, 2.0)) + 0.6 * exp(-pow((n2 - 0.5) * 9.0, 2.0));
    return hot + cool * (0.22 + 1.3 * crack) * (1.0 - smoothstep(24.8, 26.0, time));
}

// ---- the small debris: coal, wrapping paper, ribbon, sparks (NlTable.debris: worked out once, in clumps) --
struct NlBit {
    p: vec3<f32>,
    v: vec3<f32>,
    s: f32,
    kind: f32,
    live: f32,
}
fn nl_bit(i: i32, a: f32, C: vec3<f32>) -> NlBit {
    var o: NlBit;
    let b = NL_DB + NL_DW * u32(i);
    let tau = a - pl_w(b + 5u);
    o.kind = floor(pl_w(b + 6u) * 0.25);
    o.s = pl_w(b + 6u) - 4.0 * o.kind;
    o.live = 0.0;
    if (tau <= 0.0) {
        return o;
    }
    let dir = vec3<f32>(pl_w(b), 0.0, pl_w(b + 1u));
    let vh = pl_w(b + 3u);
    let vy = pl_w(b + 4u);
    var k = 0.08;
    if (o.kind > 2.5) {
        k = 0.4;
        o.live = 1.0 - smoothstep(1.4, 3.6, tau * (0.7 + 0.6 * o.s));
    } else {
        o.live = 1.0;
        if (o.kind > 0.5) {
            k = 1.05;
        }
    }
    let ek = exp(-k * tau);
    let e = (1.0 - ek) / k;
    let g = select(14.0, 6.5, o.kind > 0.5 && o.kind < 2.5);
    o.p = C + dir * (pl_w(b + 2u) + vh * e) + vec3<f32>(0.0, 6.0 + vy * e - g * (tau - e) / k, 0.0);
    o.v = dir * (vh * ek) + vec3<f32>(0.0, (vy + g / k) * ek - g / k, 0.0);
    if (o.kind > 0.5 && o.kind < 2.5) {
        // (paper and ribbon swing from side to side as they come down, and go with the wind)
        let f = 1.0 - ek;
        let w = 2.1 + f32(i % 7) * 0.23;
        o.p = o.p + pl_wind() * tau * f * 2.0 + vec3<f32>(sin(w * tau + f32(i)), 0.35 * sin(2.0 * w * tau + 2.0 * f32(i)), cos(0.83 * w * tau + 1.7 * f32(i))) * 2.6 * f;
    }
    return o;
}
fn nl_bit_up(ch: NlBit, C: vec3<f32>, me: vec3<f32>, dme: f32) -> f32 {
    let r = length((ch.p - C).xz);
    var gref = C.y + pl_gref(r, me, C, dme);
    if (ch.p.y < max(gref, C.y + pl_w(PL_HF + 3u)) + 3.0) {
        gref = C.y + pl_land((ch.p - C).xz, gref - C.y).x;
    }
    return smoothstep(gref - 0.6, gref + 0.6, ch.p.y);
}
// Whether this ray may pass near clump c of them: the ball round it, as wide as its pieces have spread.
// The first and the last of them that may show at `pxy` (1 and up; 0 none).
fn nl_bits_at(pxy: vec2<f32>, a: f32, C: vec3<f32>, rd: vec3<f32>, px_a: f32, fpx: f32) -> vec2<f32> {
    var o = vec2<f32>(0.0);
    // (a pixel is this wide at the picture's middle: a few of them round each)
    let more = 9.0 / fpx;
    for (var c = 0; c < NL_CLUMPS; c = c + 1) {
        if (c % 4 == 0 && !nl_by(NL_NEAR_FOUR + u32(c), C, rd, more)) {
            c = c + 3;
            continue;
        }
        if (!nl_by(NL_NEAR_CLUMP + 4u * u32(c), C, rd, more)) {
            continue;
        }
        for (var i = c * NL_CLUMP; i < (c + 1) * NL_CLUMP; i = i + 1) {
            if (!nl_by(NL_NEAR_BIT + 4u * u32(i), C, rd, more)) {
                continue;
            }
            let ch = nl_bit(i, a, C);
            if (ch.live <= 0.0) {
                continue;
            }
            let s0 = project_rel(ch.p);
            if (s0.z < 0.0 || length(pxy - s0.xy * frame.resolution.xy) > nl_bit_reach(ch, length(ch.p), fpx) + 3.0) {
                continue;
            }
            o.x = select(o.x, f32(i + 1), o.x == 0.0);
            o.y = f32(i + 1);
        }
    }
    return o;
}
// How far from it, in pixels, a bit can show.
fn nl_bit_reach(ch: NlBit, dist: f32, fpx: f32) -> f32 {
    return max(ch.s * fpx / dist, 0.6) * 1.9 + select(0.0, length(ch.v) * select(0.05, 0.34, ch.kind < 0.5) * fpx / dist, ch.kind > 2.5 || ch.kind < 0.5) + 2.0;
}
const NL_BITS_T: f32 = 17.0;

// A star's light at P, its core `size` blocks across: glow, and four thin rays, no more than a lens gives.
fn nl_twinkle(uv: vec2<f32>, rd: vec3<f32>, P: vec3<f32>, on: f32, size: f32, px_a: f32, scene_len: f32, sm_a: f32, sm_t: f32) -> vec3<f32> {
    if (dot(rd, P) <= 0.0) {
        return vec3<f32>(0.0);
    }
    let ds = length(P);
    var vis = mix(1.0, sm_a, smoothstep(5.0, 40.0, ds - sm_t));
    if (scene_len < 1.0e8) {
        vis = vis * (1.0 - smoothstep(4.0, 14.0, ds - scene_len));
    }
    let pr = project_rel(P);
    let dq = (uv - pr.xy) * vec2<f32>(frame.resolution.x / frame.resolution.y, 1.0);
    let sa = max(size / ds, px_a * 3.0) * 0.72;
    let r = length(dq) / sa;
    let rays = exp(-abs(dq.x) / (0.07 * sa)) * exp(-abs(dq.y) / (1.7 * sa)) + exp(-abs(dq.y) / (0.07 * sa)) * exp(-abs(dq.x) / (1.3 * sa));
    return (vec3<f32>(1.0, 0.92, 0.72) * 1.3 * exp(-r * r * 1.5) + vec3<f32>(1.0, 0.68, 0.28) * (0.5 * exp(-r * r * 0.4) + 0.16 / (1.0 + r * r * 0.35) * exp(-r / 9.0) + 0.45 * rays)) * on * vis;
}

// ---- snow and ash round the player: flakes fixed in the air, each falling its own way, a cell of it at a time along the ray ---
fn nl_snow(rd: vec3<f32>, C: vec3<f32>, time: f32, scene_len: f32, px_a: f32) -> vec2<f32> {
    let on = step5(28.6, 31.4, time) * (1.0 - step5(47.0, 51.4, time));
    if (on <= 0.0) {
        return vec2<f32>(0.0);
    }
    var sum = vec2<f32>(0.0);
    for (var lay = 0; lay < 2; lay = lay + 1) {
        let cs = select(3.6, 8.5, lay == 1);
        let fall = vec3<f32>(pl_w(3u) * 0.4 + 0.5, select(-2.1, -3.0, lay == 1), pl_w(4u) * 0.4 + 0.35) * time;
        // (the eye in the falling lattice, from the target: exact far from the world's middle)
        let eye = (-C - fall) / cs;
        var cell = floor(eye);
        let inv = 1.0 / select(rd, vec3<f32>(1.0e-5), abs(rd) < vec3<f32>(1.0e-5));
        let stp = sign(inv);
        var tn = (cell + 0.5 + 0.5 * stp - eye) * inv;
        let td = abs(inv);
        let n = select(16, 13, lay == 1);
        for (var i = 0; i < n; i = i + 1) {
            let u = bitcast<vec3<u32>>(vec3<i32>(cell));
            let h = pcg(u.x ^ pcg(u.y ^ pcg(u.z + 0x91u + u32(lay))));
            if ((h & 3u) != 0u) {
                let r = vec3<f32>(f32((h >> 2u) & 1023u), f32((h >> 12u) & 1023u), f32((h >> 22u) & 1023u)) / 1023.0;
                let sw = 0.16 * vec3<f32>(sin(time * (0.9 + r.y) + r.x * 40.0), 0.0, cos(time * (0.8 + r.x) + r.z * 40.0));
                let q = (cell + 0.2 + 0.6 * r + sw - eye) * cs;
                let t = dot(q, rd);
                if (t > 1.5 && t < scene_len) {
                    let off = length(q - rd * t);
                    let w0 = 0.028 + 0.035 * r.y;
                    let w = max(w0, t * px_a * 0.7);
                    let f = exp(-pow(off / w, 2.0)) * min(1.0, 2.2 * (w0 / w) * (w0 / w)) * smoothstep(1.5, 4.0, t);
                    let away = 1.0 - smoothstep(0.6, 1.0, t / (f32(n) * cs * 0.6));
                    // (one in ten an ash, dark; the rest snow)
                    if (r.x < 0.10) {
                        sum.y = sum.y + f * away;
                    } else {
                        sum.x = sum.x + f * away;
                    }
                }
            }
            if (tn.x < tn.y && tn.x < tn.z) {
                cell.x = cell.x + stp.x;
                tn.x = tn.x + td.x;
            } else if (tn.y < tn.z) {
                cell.y = cell.y + stp.y;
                tn.y = tn.y + td.y;
            } else {
                cell.z = cell.z + stp.z;
                tn.z = tn.z + td.z;
            }
        }
    }
    return min(sum, vec2<f32>(1.0)) * on;
}

// ---- the cold the burst lets go: ice shoots in from the picture's edges as its front reaches the eye, thin enough to see through, and melts slowly ----
const NL_COLD: f32 = 0.75;         // (how long it takes to grow; it starts to go NL_HOLD after the front has come and is gone at NL_THAW)
const NL_HOLD: f32 = 3.0;
const NL_THAW: f32 = 11.0;
// The frost over the picture, a square of it at a time as the game's own is in powder snow: grown for this strike by NlFrost (its
// words from NL_FROST: a byte a square, when it freezes in the top six bits, how white it is in the low two).
const NL_FROST: u32 = 13568u;
const NL_FROST_W: i32 = 256;
const NL_FROST_H: i32 = 144;
// The square this point of the picture is in: .xy its number (each half counted from its own side), .z its byte.
fn nl_frost(uv: vec2<f32>) -> vec3<f32> {
    let cell = frame.resolution.y / f32(NL_FROST_H);
    let wide = frame.resolution.x / cell;
    let y = clamp(i32(floor(uv.y * f32(NL_FROST_H))), 0, NL_FROST_H - 1);
    let right = uv.x >= 0.5;
    let x0 = clamp(i32(floor(select(uv.x, 1.0 - uv.x, right) * wide)), 0, 10000);
    if (x0 >= NL_FROST_W / 2) {
        return vec3<f32>(f32(x0), f32(y), 0.0);
    }
    let x = select(x0, NL_FROST_W - 1 - x0, right);
    let i = u32(y * NL_FROST_W + x);
    let b = (mod_data[NL_FROST + (i >> 2u)] >> (8u * (i & 3u))) & 255u;
    return vec3<f32>(f32(x), f32(y), f32(b));
}
// The burst's first light: the Christmas star, four long rays and four short, wide as the sky for half a second.
fn nl_flare(uv: vec2<f32>, Pb: vec3<f32>, a: f32) -> vec3<f32> {
    let pb = project_rel(Pb);
    if (pb.z < 0.0) {
        return vec3<f32>(0.0);
    }
    let q = (uv - pb.xy) * vec2<f32>(frame.resolution.x / frame.resolution.y, 1.0);
    let r = length(q);
    let open = 1.0 - exp(-a / 0.055);
    let on = exp(-max(a - 0.10, 0.0) / 0.30) * (1.0 - smoothstep(1.3, 1.9, a));
    // (a ray thins away from its root, and draws in as it dies)
    let L = vec2<f32>(0.62, 0.95) * open * (0.35 + 0.65 * on);
    let w = 0.0030 + 0.010 * on;
    let ray = exp(-abs(q.y) / (w * exp(-abs(q.x) / (0.5 * L.x)) + 5.0e-4)) * exp(-pow(abs(q.x) / L.x, 2.0) * 1.6)
        + exp(-abs(q.x) / (w * exp(-abs(q.y) / (0.5 * L.y)) + 5.0e-4)) * exp(-pow(abs(q.y) / L.y, 2.0) * 1.6);
    let d = vec2<f32>(q.x + q.y, q.x - q.y) * 0.7071;
    let S = 0.26 * open * (0.35 + 0.65 * on);
    let short_ = exp(-abs(d.y) / (0.6 * w * exp(-abs(d.x) / (0.5 * S)) + 4.0e-4)) * exp(-pow(abs(d.x) / S, 2.0) * 2.0)
        + exp(-abs(d.x) / (0.6 * w * exp(-abs(d.y) / (0.5 * S)) + 4.0e-4)) * exp(-pow(abs(d.y) / S, 2.0) * 2.0);
    let core = exp(-pow(r / (0.05 + 0.05 * on), 2.0));
    let glow = 0.10 / (0.05 + r) * exp(-r / 0.5);
    return (vec3<f32>(1.0, 0.95, 0.82) * (2.6 * core + 1.9 * ray + 0.9 * short_) + vec3<f32>(1.0, 0.70, 0.34) * (0.9 * ray + glow)) * on;
}
// The star the sleigh leaves in: it opens over him, so he is lost in its light and never seen to go. Long hair-thin rays that taper to
// nothing, their tips parted into colour, short ones between them, a halo of fine streaks, and a pinch of glitter let go of it.
// `on`: how bright (NlClock.glint); `P` where he is, then where he went.
const NL_GLINT: f32 = 42.35;
fn nl_ray(x: f32, y: f32, L: f32, w: f32) -> f32 {
    let u = saturate(1.0 - abs(x) / max(L, 1.0e-5));
    return exp(-abs(y) / (w * u + 1.0e-5)) * u * u * u;
}
fn nl_glint(uv: vec2<f32>, rd: vec3<f32>, P: vec3<f32>, on: f32, time: f32, seed: u32) -> vec3<f32> {
    if (dot(rd, P) <= 0.0) {
        return vec3<f32>(0.0);
    }
    let pr = project_rel(P);
    let q0 = (uv - pr.xy) * vec2<f32>(frame.resolution.x / frame.resolution.y, 1.0);
    let r = length(q0);
    if (r > 0.55) {
        return vec3<f32>(0.0);
    }
    let px = 1.0 / frame.resolution.y;
    let s = time - NL_GLINT;
    let b = min(on, 1.25);
    // (it turns a little as it opens, and hangs on the air as starlight does)
    let an = 0.16 - 0.22 * smoothstep(-0.5, 1.4, s);
    let q = vec2<f32>(q0.x * cos(an) - q0.y * sin(an), q0.x * sin(an) + q0.y * cos(an));
    let sc = 0.90 + 0.10 * sin(time * 31.0) * sin(time * 17.0 + 1.0);
    let L = (0.018 + 0.200 * pow(b, 0.8)) * sc;
    let w = max(0.0009 + 0.0026 * b, 0.9 * px);
    var c = vec3<f32>(0.0);
    let part = vec3<f32>(0.90, 1.0, 1.12);
    for (var i = 0; i < 3; i = i + 1) {
        let l = L * part[i];
        c[i] = nl_ray(q.x, q.y, 0.78 * l, w) + nl_ray(q.y, q.x, 1.25 * l, w);
    }
    let d = vec2<f32>(q.x + q.y, q.x - q.y) * 0.7071;
    let sh = nl_ray(d.x, d.y, 0.36 * L, 0.7 * w) + nl_ray(d.y, d.x, 0.36 * L, 0.7 * w);
    let th = atan2(q.y, q.x);
    let streak = 0.55 + 0.9 * pow(gnoise2(vec2<f32>(th * 14.0 + 60.0, 3.0 + s * 0.4)), 2.0);
    let halo = exp(-r / (0.012 + 0.030 * b)) * streak;
    let core = exp(-pow(r / (0.0022 + 0.0062 * b), 2.0));
    var o = c * vec3<f32>(1.0, 0.95, 0.84) * 1.5 + sh * vec3<f32>(0.75, 0.86, 1.0) * 0.8 + vec3<f32>(1.0, 0.98, 0.93) * 3.4 * core
        + mix(vec3<f32>(1.0, 0.72, 0.36), vec3<f32>(0.55, 0.74, 1.0), smoothstep(0.0, 0.05, r)) * 0.42 * halo;
    o = o * b;
    // (glitter, let go of as it opens, falling slowly and winking as it turns)
    if (s > -0.05 && s < 2.4) {
        let u = s + 0.05;
        for (var i = 0u; i < 18u; i = i + 1u) {
            let h1 = mh(i, seed, 0x7a1u);
            let h2 = mh(i, seed, 0x7a2u);
            let dir = 6.2832 * h1;
            let go = (0.018 + 0.060 * h2) * (1.0 - exp(-2.6 * u));
            let m = q0 - vec2<f32>(cos(dir) * go, sin(dir) * go * 0.8 + 0.016 * u * u * (0.5 + h1));
            let wink = pow(0.5 + 0.5 * sin(time * (11.0 + 9.0 * h1) + 40.0 * h2), 3.0);
            let live = smoothstep(0.0, 0.1, u) * (1.0 - smoothstep(0.7 + 1.0 * h2, 1.2 + 1.2 * h2, u));
            let mw = max(0.0011, 0.8 * px);
            let rm = length(m);
            if (live > 0.0 && rm < 0.02) {
                o = o + mix(vec3<f32>(1.0, 0.80, 0.45), vec3<f32>(0.72, 0.87, 1.0), h2) * (1.5 * exp(-pow(rm / mw, 2.0)) + 0.6 * (nl_ray(m.x, m.y, 0.011 * wink, 0.6 * mw) + nl_ray(m.y, m.x, 0.011 * wink, 0.6 * mw))) * wink * live;
            }
        }
    }
    return o;
}
// The pass, in one of three stages: 0 the whole of it at full size (fs_main); 1 the half-size stage (fs_half: all the
// smoke, over a two by two of the picture's pixels, marched to alternately the nearest and the farthest of their
// depths), returned as premultiplied colour and transmittance; 2 the join (fs_join: the rest, sharp, at full size, with
// the half-size stage's `up` laid over the picture; `up_e`: how far off that smoke is, and the first and last of the
// debris that may be near this pixel, each one more than its number (0: none)).
fn naughty(in: StageIn, stage: u32, up: vec4<f32>, up_e: vec3<f32>) -> PlOut {
    var uv = in.uv;
    let time = now();
    let cam = frame.camera_position.xyz;
    let k = intensity_v();
    let seed = u32(seed_v());
    let px_a = frame.view_params.w / frame.resolution.y;      // (the angle a pixel spans)
    let anc = anchor_xz();
    let C = vec3<f32>(anc.x, block_y() + 1.0, anc.y) - cam - camera_rest();     // the strike's point, on the target's ground
    let g0 = pl_g0();
    let Cb = C + vec3<f32>(0.0, g0, 0.0);              // the ground under the burst (the cloud's foot)
    let me = frame.mod_params[3].xyz - cam - camera_rest();
    let dme = length((me - C).xz);
    let li = nl_light(time);
    let L = li.L;
    let ev = nl_eve(time) * k;
    let soft = nl_soft();

    var d = 0.0;
    if (stage == 1u) {
        let full = vec2<i32>(frame.resolution.xy);
        let q = vec2<i32>(floor(in.position.xy)) * 2;
        let q1 = min(q + vec2<i32>(1), full - vec2<i32>(1));
        let d0 = depth_at((vec2<f32>(q) + 0.5) * frame.resolution.zw);
        let d1 = depth_at((vec2<f32>(f32(q1.x), f32(q.y)) + 0.5) * frame.resolution.zw);
        let d2 = depth_at((vec2<f32>(f32(q.x), f32(q1.y)) + 0.5) * frame.resolution.zw);
        let d3 = depth_at((vec2<f32>(q1) + 0.5) * frame.resolution.zw);
        let hq = vec2<i32>(floor(in.position.xy));
        d = select(min(min(d0, d1), min(d2, d3)), max(max(d0, d1), max(d2, d3)), ((hq.x + hq.y) & 1) == 0);
        uv = (vec2<f32>(q) + 1.0) * frame.resolution.zw;
    } else {
        d = depth_at(uv);
    }
    let sky = is_sky(d);
    let rel = world_offset(uv, select(d, 0.5, sky));
    let scene_len = select(1.0e9, length(rel), !sky);
    let rd = normalize(world_offset(uv, 0.5));
    let fade = 1.0 - step5(NL_LEN - 3.0, NL_LEN - 0.2, time);
    let a = time - NL_HIT;                                    // seconds since the last one burst
    let have = pl_w(0u) > 1.0;
    let jit = ign(in.position.xy + vec2<f32>(fract(time * 7.0) * 37.0, fract(time * 5.0) * 53.0));
    // (what the smoke hides: how much of what is behind it shows, and how far off it is)
    var sm_a = up.a;
    var sm_t = up_e.x;

    // ==== the smoke ==================================================================================================
    var hc = vec4<f32>(0.0, 0.0, 0.0, 1.0);
    if (stage != 2u && have) {
        var col_t = 6.0e4;
        // ---- the shockwave's dust, behind the cloud or before it
        if (a > 0.0 && a < 20.0) {
            let g = nl_great(rd, Cb, a, scene_len, li, jit);
            hc = g[0];
            if (hc.a < 0.97) {
                col_t = g[1].x;
            }
            let lim = select(6.0e4, col_t, hc.a < 0.5);
            let rf = NL_V * a;
            var ylo = min(C.y, me.y) - 6.0;
            var yhi = max(C.y, me.y) + 80.0;
            if (pl_w(PL_HF) > 1.0) {
                ylo = min(ylo, C.y + pl_w(PL_HF + 2u) - 6.0);
                yhi = max(yhi, C.y + pl_w(PL_HF + 3u) + 80.0);
            }
            var loc = vec4<f32>(0.0, 0.0, 0.0, 1.0);
            if (!sky) {
                let sq = rel - C;
                let off = sq.y - pl_land(sq.xz, pl_gref(length(sq.xz), me, C, dme)).x;
                let stp = 2.0 * max(pl_w(PL_HF + 1u), 260.0) / 95.0;
                loc = vec4<f32>(sq.xz, clamp(off, -30.0, 2.5 + 0.1 * max(off - 2.5, 0.0)), stp * stp * 0.6);
            }
            var t0 = 0.0;
            var t1 = min(min(scene_len, lim), 2600.0);
            if (abs(rd.y) > 1.0e-5) {
                let ya = ylo / rd.y;
                let yb = yhi / rd.y;
                t0 = max(t0, min(ya, yb));
                t1 = min(t1, max(ya, yb));
            } else if (ylo > 0.0 || yhi < 0.0) {
                t1 = -1.0;
            }
            let a2 = max(dot(rd.xz, rd.xz), 1.0e-8);
            let bb = -dot(rd.xz, C.xz);
            let cc = dot(C.xz, C.xz);
            let Ro = rf + 20.0;
            let Ri = max(rf - 110.0, 0.0);
            let dout = bb * bb - a2 * (cc - Ro * Ro);
            let din = bb * bb - a2 * (cc - Ri * Ri);
            if (t1 > t0 && dout > 0.0) {
                let oa = (-bb - sqrt(dout)) / a2;
                let ob = (-bb + sqrt(dout)) / a2;
                var seg = array<vec2<f32>, 3>(vec2<f32>(oa, ob), vec2<f32>(0.0, -1.0), vec2<f32>(0.0, -1.0));
                var ns = array<i32, 3>(14, 0, 0);
                if (din > 0.0 && Ri > 0.0) {
                    let ia = (-bb - sqrt(din)) / a2;
                    let ib = (-bb + sqrt(din)) / a2;
                    seg[0] = vec2<f32>(oa, ia);
                    seg[1] = vec2<f32>(ib, ob);
                    seg[2] = vec2<f32>(ia, ib);
                    ns = array<i32, 3>(11, 9, 6);
                }
                let mid_t = clamp(-bb / a2, t0, t1);
                let pm = rd * mid_t - C;
                let side = saturate(abs(dot(normalize(rd.xz), pm.xz / max(length(pm.xz), 1.0))) * 1.6);
                var tr = 1.0;
                var acc = vec3<f32>(0.0);
                var tm = 0.0;
                var wm = 0.0;
                var order = array<i32, 3>(0, 2, 1);
                for (var si = 0; si < 3; si = si + 1) {
                    let k2 = order[si];
                    let sa = max(seg[k2].x, t0);
                    let sb = min(seg[k2].y, t1);
                    let n = ns[k2];
                    if (n == 0 || sb <= sa || tr < 0.02) {
                        continue;
                    }
                    for (var i = 0; i < n; i = i + 1) {
                        let u0 = (f32(i) + jit) / f32(n);
                        let u1 = (f32(i) + jit + 1.0) / f32(n);
                        let t = sa + (sb - sa) * u0 * u0;
                        let dt = (sb - sa) * (u1 * u1 - u0 * u0);
                        let p = rd * t;
                        let dh = pl_dust(p, C, a, me, dme, side, loc);
                        let den = dh.x * smoothstep(2.0, 30.0, t);
                        if (den <= 0.001) {
                            continue;
                        }
                        let al = 1.0 - exp(-den * dt * 0.3);
                        let bl = nl_noise3((p - C) * vec3<f32>(1.0 / 9.0, 1.0 / 6.0, 1.0 / 9.0) + vec3<f32>(0.0, -1.2 * a + 0.5, 0.0));
                        let lo = (0.45 + 0.55 * saturate(dh.y / 8.0)) * (0.55 + 0.7 * bl);
                        // (lit red by the fireball behind it as it goes)
                        let dc = vec3<f32>(0.80, 0.86, 0.94) * (li.sunc * 0.7 * lo + li.amb * 0.62 + vec3<f32>(1.6, 0.5, 0.12) * exp(-a / 0.9) * 0.5);
                        acc = acc + tr * al * dc;
                        tm = tm + tr * al * t;
                        wm = wm + tr * al;
                        tr = tr * (1.0 - al);
                        if (tr < 0.02) {
                            break;
                        }
                    }
                }
                if (wm > 0.003) {
                    let td = tm / wm;
                    let col_t0 = col_t;
                    // (before the cloud or behind it)
                    col_t = nl_depth(col_t, hc.a, td, tr);
                    if (td < col_t0) {
                        hc = vec4<f32>(hc.rgb * tr + acc, hc.a * tr);
                    } else {
                        hc = vec4<f32>(hc.rgb + acc * hc.a, hc.a * tr);
                    }
                }
            }
        } else if (a >= 20.0) {
            let g = nl_great(rd, Cb, a, scene_len, li, jit);
            hc = g[0];
            if (hc.a < 0.97) {
                col_t = g[1].x;
            }
        }
        let low = nl_low(rd, C, time, scene_len, li, jit);
        if (low[0].a < 0.999) {
            if (low[1].x < col_t) {
                col_t = nl_depth(col_t, hc.a, low[1].x, low[0].a);
                hc = vec4<f32>(hc.rgb * low[0].a + low[0].rgb, hc.a * low[0].a);
            } else {
                hc = vec4<f32>(hc.rgb + low[0].rgb * hc.a, hc.a * low[0].a);
            }
        }
        nl_trails(&hc, rd, C, time, min(scene_len, 6.0e4), col_t + 3000.0 * smoothstep(0.35, 0.95, hc.a), li, px_a);
        let kf = k * fade;
        hc = vec4<f32>(hc.rgb * kf, 1.0 - kf + kf * hc.a);
        sm_a = hc.a;
        sm_t = col_t;
    }
    if (stage == 1u) {
        // (whether a bit of the debris still in the air passes near here: the join looks only among those that are)
        var near = vec2<f32>(0.0);
        if (a > 0.0 && a < NL_BITS_T && have) {
            near = nl_bits_at(floor(in.position.xy) * 2.0 + 1.0, a, C, rd, px_a, frame.resolution.y / (2.0 * tan(frame.view_params.w * 0.5)));
        }
        // (its length under 0 where one of the burning pieces' own embers is near)
        return PlOut(hc, vec4<f32>(min(scene_len, 6.0e4) * select(1.0, -1.0, nl_ember), min(sm_t, 6.0e4), near));
    }

    // ==== the picture =================================================================================================
    let sl = pl_v3(NL_SLEIGH) + C;
    let eng = pl_w(NL_SLEIGH + 3u);
    let dsl = length(sl);
    let rsl = length(sl - rd * dot(rd, sl));
    var suv = uv;
    // (the air shaking over the sleigh's furnace)
    if (eng > 0.0 && dot(rd, sl) > 0.0 && rsl < 13.0 && scene_len > dsl - 4.0) {
        let q = (rd * dsl - sl) * 0.55;
        let n = vec2<f32>(nl_noise3(q + vec3<f32>(0.0, -time * 5.0, 0.0)), nl_noise3(q + vec3<f32>(9.0, -time * 5.6, 3.0))) - 0.5;
        suv = uv + n * (0.55 / max(dsl, 20.0)) * (1.0 - smoothstep(3.0, 13.0, rsl)) * eng;
    }
    // (leaves and grass whipped as the blast's front goes through them)
    var scene = srgb_to_linear(textureSampleLevel(scene_color, linear_sampler, suv, 0.0).rgb);
    if (!sky && a > 0.0 && a < 5.0) {
        let e = NL_V * a - length((rel - C).xz);
        let gust = exp(-pow(e / 14.0, 2.0)) + 0.4 * exp(-max(e, 0.0) / 50.0) * step(0.0, e);
        if (gust > 0.03 && scene.g > scene.r * 1.1 && scene.g > scene.b * 1.05) {
            let fpx0 = frame.resolution.y / (2.0 * tan(frame.view_params.w * 0.5));
            let amp = min(0.45 * fpx0 / max(scene_len, 1.0), 7.0) * gust;
            let ph = dot(floor(in.position.xy / 6.0), vec2<f32>(0.37, 0.71));
            let off = vec2<f32>(sin(time * 29.0 + ph * 5.0), cos(time * 23.0 + ph * 3.0)) * amp;
            let s2 = srgb_to_linear(textureSampleLevel(scene_color, linear_sampler, uv + off * frame.resolution.zw, 0.0).rgb);
            if (s2.g > s2.r * 1.1 && s2.g > s2.b * 1.05) {
                scene = s2;
            }
        }
    }
    let scene0 = scene;
    // ---- the snow it leaves on the land, till the land's own is there
    var laid = 0.0;
    if (!sky && a > 0.0 && have) {
        let w = nl_lay(uv, rel, C, me, dme, scene, a, seed, li.day, px_a);
        laid = w.a * k;
        scene = mix(scene, w.rgb, laid);
    }
    // ---- the evening: the sky darker and colder over the land, a dull red left along the horizon; and the moon ----------
    if (sky) {
        let lum = dot(scene, vec3<f32>(0.2126, 0.7152, 0.0722));
        let hz = exp(-max(rd.y, 0.0) / 0.16);
        let dusk = mix(scene, vec3<f32>(lum), 0.35) * mix(vec3<f32>(0.31, 0.34, 0.47), mix(vec3<f32>(0.55, 0.33, 0.33), vec3<f32>(0.34, 0.40, 0.56), 1.0 - smoothstep(-0.12, 0.0, frame.sun.y)), hz);
        // (at night it is dark already: it only cools)
        scene = mix(scene, dusk, ev * mix(0.3, 1.0, li.day));
        // (the red along the horizon is the evening's; by night the moon's own cold light fills the air instead)
        let dark = 1.0 - smoothstep(-0.12, 0.0, frame.sun.y);
        scene = scene + mix(vec3<f32>(0.05, 0.006, 0.004) * hz * (0.4 + 0.6 * li.day), vec3<f32>(0.0055, 0.0095, 0.024) * (0.5 + 1.7 * hz), dark) * ev;
        scene = nl_moon(scene, rd, time, li, px_a);
    } else {
        let lum = dot(scene, vec3<f32>(0.2126, 0.7152, 0.0722));
        let far = 1.0 - exp(-scene_len / 700.0);
        scene = mix(scene, mix(scene, vec3<f32>(lum), 0.28) * mix(vec3<f32>(0.52, 0.52, 0.64), vec3<f32>(0.42, 0.38, 0.48), far), ev * mix(0.25, 1.0, li.day));
        // (the moon's light on it while it stands there)
        scene = scene * mix(vec3<f32>(1.0), mix(vec3<f32>(1.38, 1.52, 1.82), vec3<f32>(1.1), li.day), nl_moon_on(time));
    }
    var col = scene;

    // ---- the shockwave: a shell racing out from the burst, bending the light along its edge, white with condensation ------
    let Pb = Cb + vec3<f32>(0.0, NL_BURST, 0.0);
    if (a > 0.0 && a < 7.0) {
        let Rs = NL_V * a;
        let bq = dot(rd, Pb);
        let disc = bq * bq - (dot(Pb, Pb) - Rs * Rs);
        if (disc > 0.0) {
            let sq = sqrt(disc);
            var th = bq - sq;
            if (th < 0.0) {
                th = bq + sq;
            }
            let hp = rd * th;
            if (th > 0.0 && th < scene_len + 4.0 && hp.y > Cb.y - 4.0) {
                let edge = exp(-sq / (0.045 * Rs + 8.0));
                let sf = (1.0 - smoothstep(3.0, 7.0, a)) * k;
                let pb = project_rel(Pb);
                var dirs = uv - pb.xy;
                if (pb.z < 0.0) {
                    dirs = -dirs;
                }
                let off = normalize(dirs + vec2<f32>(1.0e-5)) * (0.012 * edge + 0.003 * exp(-sq / (0.25 * Rs))) * sf;
                let sc = srgb_to_linear(textureSampleLevel(scene_color, linear_sampler, uv - off, 0.0).rgb);
                col = mix(col, sc * scene / max(scene0, vec3<f32>(1.0e-4)), saturate(edge * 4.0 + 0.5) * sf * (1.0 - laid));
                col = col + vec3<f32>(0.9, 0.93, 1.0) * (0.22 * edge + 0.03 * exp(-sq / (0.3 * Rs))) * exp(-a / 1.5) * sf * (0.3 + 0.7 * li.day);
            }
        }
    }
    // ---- the flash's light on the land and the sky, and the glow that stays under the cloud
    let as_ = max(a, 0.0);
    if (a > 0.0) {
        let hard = select(9.0 * exp(-as_ / 0.15) + 1.0 * exp(-a / 1.2), 0.9 * smoothstep(0.0, 0.5, a) * exp(-a / 1.6), soft);
        let fl = (hard + 0.14 * exp(-a / 5.0)) * fade;
        let Pf = Cb + vec3<f32>(0.0, NL_BURST + 60.0 * saturate(a / 10.0), 0.0);
        let df = length(Pf);
        let cth = dot(rd, Pf / df);
        let th = sqrt(max(2.0 * (1.0 - cth), 0.0));
        let fire_c = mix(vec3<f32>(3.0, 1.2, 0.36), vec3<f32>(3.2, 3.0, 2.8), exp(-a / 0.6));
        col = col + fire_c * fl * (0.05 / (1.0 + pow(th / 0.08, 2.0)) + 0.012 * exp(-th / 0.7)) * k;
        if (sky) {
            col = col + vec3<f32>(1.0, 0.72, 0.48) * (0.25 * exp(-a / 0.8) * select(1.0, 0.3, soft) + 0.02 * exp(-a / 5.0)) * (0.35 + 0.65 * (1.0 - li.day)) * k * fade;
        } else {
            let dl = length(rel - Pf);
            col = col + scene * fire_c * fl * 0.9 / (1.0 + pow(dl / 280.0, 2.0)) * k;
            let rg = length((rel - Cb).xz);
            let rtg = 46.0 * (1.0 - exp(-a / 0.42));
            let hot = (2.0 * exp(-a / 0.8) + 0.5 * exp(-a / 3.0)) * (1.0 - smoothstep(0.9 * rtg + 6.0, 1.7 * rtg + 24.0, rg)) * (1.0 - smoothstep(10.0, 40.0, abs(rel.y - Cb.y)));
            col = col + scene * vec3<f32>(3.0, 1.1, 0.3) * hot * k * fade;
            // (the tree's fire on the land under it, and the star's)
            let tl = step5(1.0, 3.0, a) * (1.0 - step5(3.5, 9.0, a));
            col = col + scene * vec3<f32>(1.5, 0.5, 0.16) * tl * 0.55 / (1.0 + pow(rg / 120.0, 2.0)) * k;
        }
    }
    let out = normalize((me - C).xz + vec2<f32>(1.0e-3, 0.0));
    let sg = nl_star_on(a) * step(0.0, a);
    let stw = Cb + nl_star(a, out, g0);
    if (!sky && sg > 0.0) {
        let dl = length(rel - stw);
        col = col + scene * vec3<f32>(1.6, 1.05, 0.5) * sg * 1.2 / (1.0 + pow(dl / 60.0, 2.0)) * k * fade;
    }
    // ---- the cloud's shadow on the land
    if (!sky && have && a > 0.3 && a < 23.0 && L.y > 0.02 && (nl_flags() & 1u) == 0u) {
        let T = nl_shadow(rel, L, a, Cb, jit);
        col = col * (1.0 - 0.6 * (1.0 - T) * li.sun_up * k * fade);
    }
    // ---- the land lit by the thrown presents' blasts, and the cuts glowing in it
    if (!sky && time > 6.9 && time < 27.0) {
        for (var i = 0; i < NL_DUD; i = i + 1) {
            let p = nl_pop(i, time, C);
            if (p.s > 0.0 && p.s < 3.0) {
                let dl = length(rel - p.P - vec3<f32>(0.0, 9.0, 0.0)) / p.sz;
                col = col + scene * mix(mix(vec3<f32>(3.0, 1.1, 0.3), p.c * 3.0, 0.4), vec3<f32>(3.2, 2.8, 2.2), exp(-p.s / 0.2)) * (select(3.0, 0.8, soft) * exp(-p.s / 0.14) + 0.8 * exp(-p.s / 0.6)) / (1.0 + pow(dl / 45.0, 2.0)) * k;
            }
        }
        let q = rel - C;
        let h = q.y - pl_land(q.xz, pl_gref(length(q.xz), me, C, dme)).x;
        let sc = nl_scars(q, time) * (1.0 - smoothstep(3.0, 7.0, h));
        col = col + sc * k * (0.9 + 0.5 * scene);
    }
    // ---- the beams
    var bm: NlBeamOut;
    var beams = false;
    if (time > 5.5 && time < 21.5) {
        beams = true;
        bm = nl_beams(rd, rel, sky, scene_len, C, time, seed, px_a, sm_a, sm_t);
        col = col + (scene + 0.012) * bm.light * 1.25 * k;
    }
    // ==== the smoke over it
    if (stage == 2u) {
        col = col * up.a + up.rgb;
    } else {
        col = col * hc.a + hc.rgb;
    }
    if (beams) {
        // (before the smoke or behind it: each has been dimmed by what is in front of it)
        col = col + bm.glow * k;
        col = mix(col, bm.core.rgb / max(bm.core.a, 1.0e-3), bm.core.a * k);
    }
    // ---- the sleigh's furnace, and embers off it
    if (eng > 0.0 && dot(rd, sl) > 0.0) {
        let vis = (1.0 - smoothstep(-2.0, 9.0, dsl - scene_len)) * mix(1.0, sm_a, smoothstep(0.0, 20.0, dsl - sm_t));
        col = col + vec3<f32>(1.7, 0.42, 0.06) * eng * (0.42 * exp(-pow(rsl / 2.6, 2.0)) + 0.16 * exp(-rsl / 5.5)) * vis * k;
        if (time > -0.3) {
            let far = nl_way(time - 0.9) + C;
            let hb = ray_seg(rd, sl, far);
            if (hb.x < 9.0 + hb.y * px_a * 2.0) {
                var em = 0.0;
                for (var i = 0u; i < 26u; i = i + 1u) {
                    let hs = mh(i, seed, 0x6a1u);
                    let run = time * (0.8 + 0.5 * hs) + hs * 11.0;
                    let f = fract(run);
                    let id = u32(floor(run)) * 26u + i;
                    let age = f / (0.8 + 0.5 * hs);
                    if (age > time + 0.4) {
                        continue;
                    }
                    let o = vec3<f32>(mh(id, seed, 0x6a2u), mh(id, seed, 0x6a3u), mh(id, seed, 0x6a4u)) - 0.5;
                    let te = time - age;
                    let p = C + mix(sl - C, nl_way(te), saturate(age * 6.0)) + o * (2.0 + 9.0 * age) - vec3<f32>(0.0, 2.0 + 5.0 * age * age, 0.0);
                    let r = length(p - rd * dot(rd, p));
                    let dist = length(p);
                    if (dist < scene_len) {
                        let w = max(0.16, dist * px_a * 0.75);
                        em = em + exp(-pow(r / w, 2.0)) * (0.16 / w) * (1.0 - f) * (1.0 - f) * 3.0;
                    }
                }
                col = col + vec3<f32>(2.2, 0.75, 0.16) * em * eng * k;
            }
        }
    }
    // ---- a fuse on each thrown present, fizzing; the last one's glint and fire
    if (time > 8.5 && time < NL_HIT + 0.05) {
        for (var i = 0; i < NL_THROWS + 1; i = i + 1) {
            var P = vec3<f32>(0.0);
            var on = 0.0;
            var size = 1.0;
            if (i < NL_THROWS) {
                on = pl_w(NL_THROWN + 4u * u32(i) + 3u);
                P = pl_v3(NL_THROWN + 4u * u32(i)) + C;
            } else if (time > NL_DROP + 0.1) {
                size = 2.6;
                on = step(0.01, pl_w(NL_LAST + 3u)) * smoothstep(NL_DROP + 0.1, NL_DROP + 0.7, time);
                P = pl_v3(NL_LAST) + C;
            }
            let dist = length(P);
            let ca = dot(rd, P);
            if (on <= 0.0 || ca < 0.0) {
                continue;
            }
            let r = length(P - rd * ca);
            if (r > 14.0 * size) {
                continue;
            }
            let vis = on * (1.0 - smoothstep(1.0, 7.0, dist - 3.0 * size - scene_len)) * mix(1.0, sm_a, smoothstep(0.0, 20.0, dist - sm_t));
            var g = 0.22 * exp(-r / (1.6 * size)) + 0.05 * exp(-r / (4.0 * size));
            // (its way, a moment back)
            var vb = vec3<f32>(0.0, 1.0, 0.0);
            if (i < NL_THROWS) {
                vb = nl_thrown(i, time - 0.12) - nl_thrown(i, time);
            } else {
                vb = nl_fall(time - 0.12) - nl_fall(min(time, NL_HIT));
            }
            for (var s = 0u; s < 10u; s = s + 1u) {
                let hs = mh(s + 32u * u32(i), seed, 0x6b1u);
                let run = time * (2.6 + hs) + 7.0 * hs;
                let f = fract(run);
                let id = u32(floor(run)) * 10u + s + 500u * u32(i);
                let o = vec3<f32>(mh(id, seed, 0x6b2u), mh(id, seed, 0x6b3u), mh(id, seed, 0x6b4u)) - 0.5;
                let p1 = P + vb * f * 1.9 + o * (1.0 + 7.0 * f) * size;
                let h = ray_seg(rd, p1, p1 + (vb * 0.16 + o * 0.7 * size));
                let w = max(0.11 * size, h.y * px_a * 0.75);
                g = g + exp(-pow(h.x / w, 2.0)) * (0.11 * size / w) * (1.0 - f) * (1.0 - f) * 3.2;
            }
            col = col + vec3<f32>(2.0, 0.95, 0.32) * g * vis * k;
        }
        // (a point of white at the last one, swelling as it comes down on the land)
        let pin = pow(saturate((time - (NL_HIT - 0.2)) / 0.2), 3.0);
        if (pin > 0.0 && !soft) {
            let P = pl_v3(NL_LAST) + C;
            let cth = dot(rd, normalize(P));
            let th = sqrt(max(2.0 * (1.0 - cth), 0.0));
            col = col + vec3<f32>(1.0, 0.96, 0.9) * 1.6 / (1.0 + pow(th / (0.014 * pin + 0.002), 2.0)) * pin * (0.12 + 0.88 * step(length(P) - 22.0, scene_len)) * k;
        }
    }
    // ---- what the thrown presents' blasts fling: clods, sparks, scraps of their paper
    if (time > 8.0 && time < 27.0) {
        for (var i = 0; i < NL_DUD; i = i + 1) {
            let P = nl_pop(i, time, C);
            if (P.s <= 0.0 || P.s > 3.2) {
                continue;
            }
            let h0 = nl_ball(rd, P.P + vec3<f32>(0.0, 14.0, 0.0), (14.0 + 34.0 * min(P.s, 2.0)) * P.sz + 6.0);
            if (h0.y <= h0.x || h0.x > scene_len) {
                continue;
            }
            for (var s = 0u; s < 26u; s = s + 1u) {
                let id = s + 40u * u32(i);
                let kind = s % 3u;
                let an = TAU * mh(id, seed, 0x6c1u);
                let sp = (8.0 + 27.0 * mh(id, seed, 0x6c2u)) * P.sz;
                let vy = (16.0 + 36.0 * mh(id, seed, 0x6c3u)) * P.sz;
                let dr = select(0.15, 1.2, kind == 2u);
                let e = (1.0 - exp(-dr * P.s)) / dr;
                let g = select(24.0, 9.0, kind == 2u);
                let p = P.P + vec3<f32>(cos(an) * sp * e, 1.0 + vy * e - g * (P.s - e) / dr, sin(an) * sp * e);
                if (p.y < P.P.y - 1.0) {
                    continue;
                }
                let v = vec3<f32>(cos(an) * sp, vy, sin(an) * sp) * exp(-dr * P.s) - vec3<f32>(0.0, g * (1.0 - exp(-dr * P.s)) / dr, 0.0);
                let h = ray_seg(rd, p, p - v * 0.03);
                let hid = mix(1.0, sm_a, smoothstep(-2.0, 10.0, h.y - sm_t));
                if (h.y > scene_len + 1.0) {
                    continue;
                }
                if (kind == 0u) {
                    let w = max(0.16, h.y * px_a * 0.75);
                    col = col + mix(vec3<f32>(3.0, 1.4, 0.4), P.c * 3.0, 0.45) * exp(-pow(h.x / w, 2.0)) * (0.16 / w) * exp(-P.s / 0.6) * hid * k;
                } else {
                    let sz = select(0.45, 0.75, kind == 1u) * (0.5 + mh(id, seed, 0x6c4u));
                    let w = max(sz * select(1.0, 0.3 + 0.7 * abs(sin(P.s * 9.0 + an * 3.0)), kind == 2u), h.y * px_a * 0.6);
                    let cov = (1.0 - smoothstep(0.8 * w, 1.15 * w, h.x)) * min(sz / w, 1.0) * hid * (1.0 - smoothstep(2.4, 3.2, P.s));
                    let alb = select(P.c * 0.45 + 0.03, vec3<f32>(0.07, 0.05, 0.035), kind == 1u);
                    col = mix(col, alb * (li.sunc * 0.7 + li.amb), cov * k);
                }
            }
        }
    }

    // ---- the small debris of the last one: coal, wrapping paper turning as it falls, ribbon, sparks ------------------------
    if ((stage == 0u || up_e.y > 0.0) && a > 0.0 && a < NL_BITS_T && have) {
        let fpx = frame.resolution.y / (2.0 * tan(frame.view_params.w * 0.5));
        let pxy = in.position.xy;
        var two = vec2<f32>(up_e.y, up_e.z - select(0.0, 1024.0, up_e.z >= 1024.0));
        if (stage == 0u) {
            two = nl_bits_at(pxy, a, C, rd, px_a, fpx);
        }
        for (var n = 0; n < 2; n = n + 1) {
            let i = i32(select(two.x, two.y, n == 1) + 0.5) - 1;
            if (i < 0 || (n == 1 && two.y == two.x)) {
                continue;
            }
            let ch = nl_bit(i, a, C);
            if (ch.live <= 0.0) {
                continue;
            }
            let dist = length(ch.p);
            if (dist > scene_len || dist < 1.0) {
                continue;
            }
            let s0 = project_rel(ch.p);
            if (s0.z < 0.0) {
                continue;
            }
            let q0 = s0.xy * frame.resolution.xy;
            let dq = pxy - q0;
            if (length(dq) > nl_bit_reach(ch, dist, fpx)) {
                continue;
            }
            let hid = mix(1.0, sm_a, smoothstep(-5.0, 15.0, dist - sm_t)) * nl_bit_up(ch, C, me, dme) * (1.0 - smoothstep(NL_BITS_T - 3.0, NL_BITS_T, a)) * ch.live;
            if (hid <= 0.0) {
                continue;
            }
            let rad = ch.s * fpx / dist;
            let turn = pl_w(NL_DB + NL_DW * u32(i) + 7u);
            if (ch.kind > 2.5 || ch.kind < 0.5) {
                // (coal, or a spark: along its blur)
                let s1 = project_rel(ch.p - ch.v * 0.035);
                let ab = s1.xy * frame.resolution.xy - q0;
                let w = saturate(dot(dq, ab) / max(dot(ab, ab), 1.0e-4));
                let e = length(dq - ab * w);
                if (ch.kind > 2.5) {
                    let ws = max(rad * 0.4, 0.75);
                    col = col + mix(vec3<f32>(2.6, 0.8, 0.14), vec3<f32>(3.0, 2.0, 1.0), ch.live) * exp(-pow(e / ws, 2.0)) * min(rad * 0.4 / ws + 0.15, 1.0) * (1.0 - 0.8 * w) * hid * k;
                } else {
                    let r1 = max(rad, 0.6);
                    let th = atan2(dq.y, dq.x);
                    let lump = 1.0 + 0.2 * sin(th * 3.0 + f32(i) + a * turn) + 0.12 * sin(th * 5.0 - a * turn);
                    let cov = saturate(r1 * lump + 0.5 - e) * min(rad / r1, 1.0) * saturate(r1 / max(length(ab) * 0.5, r1));
                    // (its edges still alight for a while)
                    let c = vec3<f32>(0.016, 0.015, 0.017) * (li.amb * 1.5 + li.sunc * 0.6) + vec3<f32>(1.6, 0.3, 0.04) * exp(-a / 1.6) * smoothstep(0.3, 1.0, e / r1) * 0.7;
                    // (the smoke and the last sparks it draws after it, unevenly)
                    let s2 = project_rel(ch.p - ch.v * 0.3);
                    let tl = s2.xy * frame.resolution.xy - q0;
                    let v = saturate(dot(dq, tl) / max(dot(tl, tl), 1.0e-4));
                    let tw = max(rad * (0.35 + 1.1 * v), 0.9);
                    let te = exp(-pow(length(dq - tl * v) / tw, 2.0)) * (1.0 - v) * smoothstep(0.0, 0.1, v) * smoothstep(0.35, 0.6, ch.s) * hid * k * min(rad / tw * 1.6, 1.0);
                    col = mix(col, vec3<f32>(0.05, 0.046, 0.045) * (li.amb * 1.4 + li.sunc * 0.5), 0.6 * te * smoothstep(0.1, 0.5, v + 0.3 * sin(f32(i))));
                    col = col + vec3<f32>(2.2, 0.55, 0.07) * te * pow(1.0 - v, 3.0) * exp(-a / 2.2) * 0.9;
                    col = mix(col, c, cov * hid * k);
                }
                continue;
            }
            // (a scrap of paper, or a ribbon's curl: turned over and over, seen flat and then edge on)
            let r1 = max(rad, 1.0);
            let sp = a * turn + f32(i) * 2.4;
            let q = rot2(dq / r1, sp * 0.43);
            let tilt = cos(sp);
            var cov = 0.0;
            if (ch.kind < 1.5) {
                let edge = 0.12 * sin(q.x * 7.0 + f32(i));
                let ex = max(abs(q.x + 0.25 * q.y) - 0.85, abs(q.y) - (0.1 + 0.62 * abs(tilt)) - edge * 0.6);
                cov = saturate(0.5 - ex * r1);
            } else {
                let y = q.y - 0.42 * sin(q.x * 4.4 + sp) * (0.4 + 0.6 * abs(tilt));
                cov = saturate(0.5 - (abs(y) - 0.17) * r1) * saturate(0.5 - (abs(q.x) - 1.5) * r1);
            }
            let ck = i % 6;
            var pc = vec3<f32>(0.55, 0.02, 0.03);
            if (ck == 1) {
                pc = vec3<f32>(0.02, 0.3, 0.09);
            } else if (ck == 2) {
                pc = vec3<f32>(0.75, 0.72, 0.68);
            } else if (ck == 3) {
                pc = vec3<f32>(0.7, 0.42, 0.06);
            } else if (ck == 4) {
                pc = vec3<f32>(0.6, 0.02, 0.03);
            } else if (ck == 5) {
                pc = vec3<f32>(0.05, 0.2, 0.5);
            }
            // (some with stripes, some with their pale back turned; lit as they face the light)
            if (i % 3 == 0 && fract(q.x * 1.6 + 0.8 * q.y) > 0.5) {
                pc = vec3<f32>(0.72, 0.7, 0.66);
            }
            pc = mix(pc, vec3<f32>(0.6, 0.58, 0.54), 0.75 * smoothstep(0.0, -0.3, tilt));
            let c = pc * (li.amb * 0.9 + li.sunc * (0.25 + 0.75 * abs(tilt)));
            col = mix(col, c, cov * min(rad / r1 * 1.4, 1.0) * hid * k);
        }
    }
    // ---- embers off the burning debris
    if (time > NL_HIT && time < NL_HIT + 13.0 && (stage != 2u || up_e.z >= 1024.0)) {
        for (var i = 0; i < NL_TRAILS; i = i + 1) {
            let b = NL_TRAIL + NL_TRAIL_W * u32(i);
            let t0 = pl_w(b + 3u);
            if (t0 <= 0.0 || time <= t0 || time > pl_w(b + 7u)) {
                continue;
            }
            let s = time - t0;
            let P = C + pl_v3(b) + pl_v3(b + 4u) * s - vec3<f32>(0.0, 0.5 * NL_G * s * s, 0.0);
            let ta = dot(rd, P);
            let r = length(P - rd * ta);
            if (ta > 0.0 && r < 14.0) {
                let vis = (1.0 - smoothstep(0.0, 6.0, ta - 3.0 - scene_len)) * mix(1.0, sm_a, smoothstep(-24.0, 26.0, ta - sm_t));
                col = col + vec3<f32>(1.9, 0.62, 0.12) * (0.28 * exp(-pow(r / 2.4, 2.0)) + 0.1 * exp(-r / 3.5)) * vis * exp(-s / 5.0) * k;
            }
        }
    }
    // ---- the star: a white-gold core, its glow and four thin rays, a tail of sparks as it swings down
    if (sg > 0.0) {
        col = col + nl_twinkle(uv, rd, stw, sg, 4.2, px_a, scene_len, sm_a, sm_t) * k * fade;
        if (a > 11.8 && a < 18.0) {
            var g = 0.0;
            var qa = stw;
            for (var i = 1; i < 8; i = i + 1) {
                let qb = Cb + nl_star(a - 0.07 * f32(i), out, g0);
                let h = ray_seg(rd, qa, qb);
                let w = max(1.5 - 0.15 * f32(i), h.y * px_a);
                let vis = mix(1.0, sm_a, smoothstep(5.0, 40.0, h.y - sm_t)) * step(h.y, scene_len);
                g = max(g, exp(-pow(h.x / w, 2.0)) * pow(1.0 - f32(i) / 8.0, 2.0) * min(length(qb - qa) / 3.0, 1.0) * vis);
                qa = qb;
            }
            col = col + vec3<f32>(1.5, 0.8, 0.26) * g * sg * k * fade;
        }
    }
    // (and the sleigh gone into a star far off: the last of its way a thread of light, drawn up into it)
    if (time > NL_GLINT - 1.5 && time < NL_GLINT + 0.5) {
        let in0 = smoothstep(NL_GLINT - 1.5, NL_GLINT - 0.7, time) * (1.0 - smoothstep(0.0, 0.5, time - NL_GLINT));
        let t9 = min(time, NL_GLINT);
        let back = 0.75 * (1.0 - smoothstep(-0.25, 0.45, time - NL_GLINT));
        var g = 0.0;
        var qa = pl_v3(NL_STARW) + C;
        let lead = qa;
        for (var i = 1; i < 7; i = i + 1) {
            let v = f32(i) / 6.0;
            let qb = nl_way(t9 - back * v) - nl_way(t9) + lead;
            let h = ray_seg(rd, qa, qb);
            let w = max(0.5, h.y * px_a * 0.8);
            g = max(g, exp(-pow(h.x / w, 2.0)) * pow(1.0 - v + h.z / 6.0, 2.0));
            qa = qb;
        }
        col = col + vec3<f32>(1.0, 0.80, 0.50) * g * in0 * 0.8 * k * fade * select(0.0, 1.0, sky || scene_len > 0.6 * length(lead));
    }
    let gl = pl_w(NL_STARW + 3u);
    if (gl > 0.0 || (time > NL_GLINT && time < NL_GLINT + 2.4)) {
        col = col + nl_glint(uv, rd, pl_v3(NL_STARW) + C, gl, time, seed) * k * fade * select(0.0, 1.0, sky || scene_len > 0.6 * length(pl_v3(NL_STARW) + C));
    }
    // ---- the tree's snow catching the light: a grain here and there, for a frame or three
    if (a > 1.2 && a < 17.0 && sm_t < 5.0e4 && sm_a < 0.6) {
        let gp = rd * sm_t - Cb;
        let cs = max(3.2, sm_t * px_a * 7.0);
        let gc = floor(gp / cs);
        let gu = bitcast<vec3<u32>>(vec3<i32>(gc));
        let slot = u32(floor(time * 14.0));
        let gh = pcg(gu.x ^ pcg(gu.y ^ pcg(gu.z + slot * 7u)));
        if ((gh & 127u) == 0u) {
            let gq = (vec3<f32>(f32((gh >> 7u) & 255u), f32((gh >> 15u) & 255u), f32((gh >> 23u) & 255u)) / 255.0 * 0.6 + 0.2 + gc) * cs + Cb;
            let sp = project_rel(gq);
            let e = length((sp.xy - uv) * frame.resolution.xy);
            col = col + vec3<f32>(0.90, 0.97, 1.08) * exp(-e * e / 1.6) * (0.35 + 1.5 * li.day) * (1.0 - sm_a) * smoothstep(1.2, 3.0, a) * (1.0 - smoothstep(12.0, 17.0, a)) * k;
        }
    }
    // ---- snow and ash
    let sn = nl_snow(rd, C, time, scene_len, px_a);
    col = mix(col, vec3<f32>(0.8, 0.84, 0.9) * (li.amb * 1.1 + li.sunc * 0.35 + 0.05), sn.x * 0.85 * k);
    col = mix(col, vec3<f32>(0.05, 0.048, 0.047), sn.y * 0.7 * k);

    // ---- the dust at the eye as the front washes over it, and what it throws on the lens
    if (a > 0.0 && a < 14.0) {
        let rc = length(C.xz);
        let tau = a - rc / NL_V;
        if (tau > -0.1 && rc > 80.0) {
            let land = pl_land(-C.xz, pl_gref(rc, me, C, dme));
            let hc2 = -C.y - land.x;
            let there = smoothstep(60.0, 10.0, hc2) * smoothstep(5000.0, 2000.0, rc) * smoothstep(80.0, 180.0, rc) * k * fade;
            let E = smoothstep(-0.08, 0.05, tau) * (0.6 * exp(-tau / 0.7) + 0.4 * exp(-tau / 2.8)) * there * (1.0 - 0.55 * land.y);
            if (E > 0.002) {
                let dust_c = vec3<f32>(0.80, 0.87, 0.97) * (li.sunc * 0.55 + li.amb * 0.8);
                let lum = dot(col, vec3<f32>(0.2126, 0.7152, 0.0722));
                col = mix(col, mix(vec3<f32>(lum), dust_c, 0.5), 0.22 * E);
                col = col * mix(vec3<f32>(1.0), vec3<f32>(0.94, 1.0, 1.08), E);
                let film = nl_noise3(vec3<f32>(pl_px / (0.15 * frame.resolution.y), 3.1)) * 0.8 + nl_noise3(vec3<f32>(pl_px / (0.07 * frame.resolution.y), 7.7)) * 0.2;
                col = mix(col, dust_c, 0.12 * E * smoothstep(0.35, 0.95, film));
            }
            if (there > 0.0 && tau > 0.2) {
                let res = frame.resolution.xy;
                var keep = 1.0;
                for (var i = 0u; i < 11u; i = i + 1u) {
                    let age = tau - 0.25 - 1.2 * mh(i, seed, 0x3d0u);
                    if (age <= 0.0) {
                        continue;
                    }
                    let c = vec2<f32>(0.03 + 0.94 * mh(i, seed, 0x3d1u), 0.02 + 0.45 * pow(mh(i, seed, 0x3d2u), 1.3)) * res;
                    let r = (0.010 + 0.024 * mh(i, seed, 0x3d3u)) * res.y;
                    let dj = pl_px - c;
                    if (dot(dj, dj) > 3.0 * r * r) {
                        continue;
                    }
                    let q = length(dj) / r * (1.0 + 0.06 * sin(3.0 * atan2(dj.y, dj.x) + f32(i)));
                    let life = smoothstep(0.0, 0.1, age) * (1.0 - smoothstep(4.0, 9.0, age));
                    keep = keep * (1.0 - (1.0 - smoothstep(0.3, 1.38, q)) * (0.12 + 0.28 * mh(i, seed, 0x3e7u)) * life);
                }
                let muck = vec3<f32>(0.86, 0.92, 1.0) * (li.sunc * 0.45 + li.amb * 0.9);
                col = mix(col, col * keep + muck * (1.0 - keep) * 0.7, there);
            }
        }
    }
    // ---- the burst on the picture: the frost its front leaves on it, the star, and a breath of overexposure; or, with the hard flashes off, one slow swell of light
    let af = a - length(Pb) / NL_V;                           // (seconds since the front reached the eye)
    if (a > 0.0 && af > 0.0 && af < NL_THAW) {
        let fr = nl_frost(uv);
        let u = saturate(af / NL_COLD);
        let bits = u32(fr.z + 0.5);
        let shade = bits & 3u;
        let own = fract(sin(dot(fr.xy, vec2<f32>(12.99, 78.23))) * 43758.5);
        let e = abs(uv - 0.5) * 2.0;
        let out2 = pow(pow(e.x, 3.0) + pow(e.y, 3.0), 1.0 / 3.0);
        // (breath on the glass round the edges, soft, the ice standing on it)
        let gone = smoothstep(NL_HOLD, NL_THAW, af);
        let mist = smoothstep(0.72, 1.36, out2) * u * u * (3.0 - 2.0 * u) * (1.0 - gone) * k;
        // (lit by the sky it hangs in front of: bright by day, moonlit by night, and by the burst as it comes)
        let lit = 0.46 + 0.48 * li.day + 0.5 * dot(li.skyl, vec3<f32>(0.33)) + 0.5 * exp(-af / 0.5);
        col = mix(col, vec3<f32>(0.42, 0.62, 0.86) * lit * 0.62, 0.20 * mist);
        if (shade > 0u) {
            // (each square freezes on its own beat, brighter for a moment as it does; what froze last goes first, each thinning away in its own time)
            let since = u * (1.25 - 0.25 * u) * 67.0 - f32(bits >> 2u);
            let on = smoothstep(0.0, 5.0, since);
            let new_ = on * exp(-max(since, 0.0) / 9.0);
            let off = NL_HOLD + (NL_THAW - NL_HOLD - 1.6) * saturate(1.0 - f32(bits >> 2u) / 63.0 * 0.75 - 0.25 * own + 0.06 * (f32(shade) - 2.0));
            let keep = (1.0 - smoothstep(off, off + 1.6, af)) * k;
            var c = vec3<f32>(0.20, 0.42, 0.68);
            var al = 0.09;
            if (shade == 2u) {
                c = vec3<f32>(0.36, 0.72, 0.94);
                al = 0.18;
            } else if (shade == 3u) {
                c = vec3<f32>(0.80, 0.94, 1.0);
                al = 0.31;
            }
            // (now and then one of them catches the light)
            let gl = pow(max(sin(time * (5.0 + 4.0 * own) + own * 300.0), 0.0), 24.0) * step(0.9, own);
            c = c * (0.92 + 0.16 * own) * lit + vec3<f32>(0.55, 0.75, 0.9) * (0.4 * new_ + 0.6 * gl) * lit;
            col = mix(col, c, al * on * keep);
        }
    }
    if (a > 0.0 && a < 4.0) {
        if (soft) {
            col = mix(col, vec3<f32>(1.0, 0.86, 0.7), 0.3 * smoothstep(0.0, 0.45, a) * exp(-max(a - 0.45, 0.0) / 0.7) * k);
        } else {
            let wo = 0.80 * (1.0 - exp(-a / 0.03)) * exp(-a / 0.13);
            col = col * (1.0 + 0.4 * exp(-a / 0.22) * k);
            let ow = smoothstep(0.04, 0.14, a) * (1.0 - smoothstep(0.3, 0.7, a));
            col = mix(col, col * vec3<f32>(0.92, 1.04, 1.28) + vec3<f32>(0.05, 0.09, 0.16), ow * k * 0.7);
            col = mix(col, vec3<f32>(1.35, 1.24, 1.08), wo * k);
            col = col + nl_flare(uv, Pb, a) * k;
        }
    }
    let srgb = linear_to_srgb(max(col, vec3<f32>(0.0)));
    if (capture() > 2.5) {
        let sp = floor(pl_px);
        let chk = fract((sp.x + sp.y) * 0.5);
        let ycc_y = srgb.g * 0.5 + (srgb.r + srgb.b) * 0.25;
        let ycc_co = srgb.r - srgb.b;
        let ycc_cg = srgb.g - (srgb.r + srgb.b) * 0.5;
        return PlOut(vec4<f32>(ycc_y, select(ycc_cg, ycc_co, chk < 0.25) * 0.5 + 0.5, 0.0, 1.0), vec4<f32>(0.0));
    }
    return PlOut(vec4<f32>(srgb, 1.0), vec4<f32>(0.0));
}

// ---- the jolt on the picture as the burst's front reaches the player (the Nuke's), a small one for each thrown present -----
fn pl_jolt(in: StageIn) -> StageIn {
    pl_px = in.position.xy;
    let me = frame.mod_params[3].xyz;
    let C = vec3<f32>(anchor_xz().x, block_y() + 1.0, anchor_xz().y);
    if (intensity_v() <= 0.0) {
        return in;
    }
    let time = now();
    var hit = 0.0;
    var shud = 0.0;
    var roll = 0.0;
    var ring = vec2<f32>(0.0);
    let dist = length(me - C);
    let s = time - NL_HIT - dist / NL_V;
    if (s > 0.0 && s < 9.0) {
        let g = clamp(1.6 / (1.0 + dist / 420.0), 0.2, 1.0);
        hit = 0.028 * g * exp(-s / 0.3) * smoothstep(0.0, 0.02, s);
        shud = 0.006 * g * exp(-s / 2.4) * smoothstep(0.1, 0.5, s);
        roll = 0.016 * g * exp(-s / 0.4) * sin(s * 37.0 + 0.9) + 0.003 * g * exp(-s / 2.4) * sin(s * 11.0);
    }
    if (time > 10.0 && time < 24.5) {
        for (var i = 0; i < NL_DUD; i = i + 1) {
            let b = NL_THR + 5u * u32(i);
            let e = length(me - C - vec3<f32>(pl_w(b + 2u), 0.0, pl_w(b + 3u)));
            let u = time - pl_w(b + 1u) - e / NL_V;
            if (u > 0.0 && u < 1.4) {
                hit = hit + 0.0085 * clamp(1.3 / (1.0 + e / 90.0), 0.0, 1.0) * exp(-u / 0.2) * smoothstep(0.0, 0.02, u);
            }
        }
    }
    if (hit + shud <= 1.0e-5) {
        return in;
    }
    ring = vec2<f32>(0.65 * sin(time * 47.0 + 0.6) + 0.35 * sin(time * 83.0 + 2.1), 0.65 * cos(time * 41.0 + 1.3) + 0.35 * sin(time * 71.0 + 0.4));
    let sh = vec2<f32>(0.55 * sin(time * 17.0 + 0.3) + 0.3 * sin(time * 29.0 + 1.9) + 0.15 * sin(time * 53.0),
        0.55 * cos(time * 15.0 + 2.2) + 0.3 * sin(time * 31.0 + 0.7) + 0.15 * cos(time * 59.0));
    let off = ring * hit + sh * shud;
    let res = frame.resolution.xy;
    let asp = res.x / res.y;
    let zoom = 1.0 + 2.2 * (hit + shud) + 1.1 * abs(roll) * asp;
    let q = rot2((in.uv - 0.5) * vec2<f32>(asp, 1.0) / zoom, roll) + off;
    var o = in;
    o.uv = clamp(q / vec2<f32>(asp, 1.0) + 0.5, vec2<f32>(0.0), vec2<f32>(1.0));
    o.position = vec4<f32>(o.uv * res, in.position.zw);
    return o;
}
@fragment
fn fs_main(in0: StageIn) -> @location(0) vec4<f32> {
    let in = pl_jolt(in0);
    return naughty(in, 0u, vec4<f32>(0.0, 0.0, 0.0, 1.0), vec3<f32>(6.0e4, 1.0, 0.0)).c;
}

// [half stage]
// QUALITY FAST: the smoke drawn at half the width and height by fs_half and laid over the full-size picture by fs_join
// (nuke.wgsl's).
@group(0) @binding(6) var half_picture: texture_2d<f32>;
@group(0) @binding(7) var half_extra: texture_2d<f32>;

struct PlHalf {
    @location(0) c: vec4<f32>,
    @location(1) e: vec4<f32>,
}
@fragment
fn fs_half(in: StageIn) -> PlHalf {
    pl_px = in.position.xy;
    let o = naughty(in, 1u, vec4<f32>(0.0, 0.0, 0.0, 1.0), vec3<f32>(6.0e4, 1.0, 0.0));
    return PlHalf(o.c, o.e);
}

// The half-size stage's smoke at this pixel (whose ray goes `len` blocks): the four nearest of its pixels, each weighed by
// how near it is and by how near the depth it was marched to is to this pixel's; if none is on this pixel's side of an
// edge, the nearest in depth round it. In .x of the second how far off the smoke is, in .y and .z the first and the last of
// the debris near any of the four.
fn pl_up(pos: vec2<f32>, len: f32) -> PlOut {
    let hs = vec2<i32>(textureDimensions(half_picture));
    let h = floor(pos) * 0.5 - 0.25;
    let i0 = vec2<i32>(floor(h));
    let f = h - floor(h);
    let lp = min(len, 6.0e4);
    var acc = vec4<f32>(0.0);
    var sw = 0.0;
    var best_w = -1.0;
    var best_t = 6.0e4;
    var at = vec2<f32>(0.0);
    var near_dz = 1.0e9;
    var near_c = vec4<f32>(0.0, 0.0, 0.0, 1.0);
    var near_t = 6.0e4;
    var debris = 1.0e4;
    var debris_hi = 0.0;
    var ember = 0.0;
    for (var k = 0; k < 4; k = k + 1) {
        let o = vec2<i32>(k & 1, k >> 1u);
        let q = clamp(i0 + o, vec2<i32>(0), hs - vec2<i32>(1));
        let c = textureLoad(half_picture, q, 0);
        let e = textureLoad(half_extra, q, 0);
        let bw = select(1.0 - f.x, f.x, o.x == 1) * select(1.0 - f.y, f.y, o.y == 1);
        let dz = abs(abs(e.x) - lp) / max(lp, 1.0);
        if (e.x < 0.0) {
            ember = 1024.0;
        }
        if (e.z > 0.5) {
            debris = min(debris, e.z);
            debris_hi = max(debris_hi, e.w);
        }
        let w = bw * exp(-dz * 24.0);
        acc = acc + c * w;
        sw = sw + w;
        if (w > best_w) {
            best_w = w;
            best_t = e.y;
        }
        // (how far off it is, by how much of it each has)
        at = at + vec2<f32>(min(e.y, 6.0e4), 1.0) * (w * (1.0 - c.a) + 1.0e-7);
        if (dz < near_dz) {
            near_dz = dz;
            near_c = c;
            near_t = e.y;
        }
    }
    debris = select(0.0, debris, debris_hi > 0.5);
    if (sw < 1.0e-3) {
        for (var k = 0; k < 16; k = k + 1) {
            let q = clamp(i0 + vec2<i32>((k & 3) - 1, (k >> 2u) - 1), vec2<i32>(0), hs - vec2<i32>(1));
            let e = textureLoad(half_extra, q, 0);
            let dz = abs(abs(e.x) - lp) / max(lp, 1.0);
            if (dz < near_dz) {
                near_dz = dz;
                near_c = textureLoad(half_picture, q, 0);
                near_t = e.y;
            }
        }
        return PlOut(near_c, vec4<f32>(near_t, debris, debris_hi + ember, 0.0));
    }
    return PlOut(acc / sw, vec4<f32>(select(best_t, at.x / max(at.y, 1.0e-9), best_t < 5.0e4), debris, debris_hi + ember, 0.0));
}

@fragment
fn fs_join(in0: StageIn) -> @location(0) vec4<f32> {
    let in = pl_jolt(in0);
    let d = depth_at(in.uv);
    let len = select(1.0e9, length(world_offset(in.uv, d)), !is_sky(d));
    let u = pl_up(in.position.xy, len);
    return naughty(in, 2u, u.c, u.e.xyz).c;
}
// [end half stage]
