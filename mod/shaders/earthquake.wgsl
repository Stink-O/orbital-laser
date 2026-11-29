// Orbital Laser's post pass for the Earthquake (laser 21). The mod builds it from shaders/strike.wgsl up to its fs_main
// less the other lasers' own functions, then shaders/earthquake_plates.wgsl (the plates, shared with the world warp),
// then this file, and sets it for an earthquake strike only. Validate with tools/check-shader.sh.
//
// The land itself moves through the world warp (shaders/earthquake_warp.wgsl): the game's own blocks, trees and water;
// the faults are cut open in real blocks (strike/eq_land.rs). This pass draws what is laid over the picture: a short hard
// jolt of the picture at the blow, the first heave, each lurch and the climax (the hardest; the game's shake tops out at
// a few degrees), shaped as the Payload's and the Nuke's (their passes' pl_jolt), and nothing between them.
//
// The file is laid out to be split later: the shared head (`[eq shared]`: the table, the view of the pixel), then the
// stages (`[eq stages]`: fs_main, and at QUALITY FAST fs_half and fs_join), each built only from what it draws. The dust
// in the air (shaders/earthquake_dust.wgsl) is joined in at the `[eq stages]` line: fs_half marches it at QUALITY FAST,
// fs_main at FULL, and fs_join lays the half-size stage over the picture. The fissure eruption along the lake from the
// climax (`[eq erupt]`): its clots and bombs at full size, its glow and smoke with the dust.

// ==== [eq shared] =====================================================================================================
// The table (mod_data from word 0, strike/earthquake.rs's eq_table): word 0 EQ_MAGIC once it is in; 1-2 the main fault's
// direction as integers about 256 long (fx, fz); 3 the reach; 4 the pace; 5-6 slip and heave, hundredths; 7 whether
// the plates rest displaced (1) or ease back (0); 8 the plate the player rides (-1 none); 9-11 where the player stood
// as it fired; 12 the jolts' strength there (the knob `jolt` and the distance); 13 how many jolts follow; 14-15 the
// fault coordinates' origin (u0, v0); 16 where the main crack ends along the fault (u, blocks); at 17 the jolts, two
// words each: when it reaches the player, strike seconds, and how hard (0 to 1).
const EQ_MAGIC: f32 = 5151.0;
const EQ_T_EV: u32 = 17u;
const EQ_EV_MAX: u32 = 16u;

fn eq_w(i: u32) -> f32 {
    if (i >= arrayLength(&mod_data)) {
        return 0.0;
    }
    return bitcast<f32>(mod_data[i]);
}
fn eq_ready() -> bool {
    return abs(eq_w(0u) - EQ_MAGIC) < 0.5;
}
fn eq_cfg() -> EqCfg {
    let fi = vec2<i32>(i32(round(eq_w(1u))), i32(round(eq_w(2u))));
    var c: EqCfg;
    c.seed = u32(max(seed_v(), 0.0) + 0.5);
    c.reach = eq_w(3u);
    c.pace = eq_w(4u);
    c.fdir = vec2<f32>(fi) / max(length(vec2<f32>(fi)), 1.0);
    c.fi = fi;
    c.slip_q = i32(round(eq_w(5u)));
    c.heave_q = i32(round(eq_w(6u)));
    c.rest = eq_w(7u) > 0.5;
    c.rider = i32(round(eq_w(8u)));
    c.rider_k = 1.0;
    c.prev = -1;
    c.prev_k = 0.0;
    c.shift = vec2<f32>(round(eq_w(14u)), round(eq_w(15u)));
    return c;
}
// The strike's clock.
fn eq_clock() -> f32 {
    return now();
}
// The target block's corner (the land one over it), camera-relative.
fn eq_origin() -> vec3<f32> {
    let anc = anchor_xz();
    return vec3<f32>(anc.x - 0.5, block_y() + 1.0, anc.y - 0.5) - frame.camera_position.xyz;
}

// What the parts read about the pixel.
struct EqView {
    t: f32,
    rel: vec3<f32>,           // the scene point under the pixel, camera-relative
    sky: bool,
    O: vec3<f32>,             // the target block's corner, camera-relative
    day: f32,
}
// ==== [end eq shared] =================================================================================================

// ==== [eq stages] =====================================================================================================
// The knob (`/orbital tune`: dust), read once a pixel by eq_view: a tune_knob call at each place a value is used slows
// the whole pass several times over.
var<private> eq_tune: f32 = 1.0;
fn eq_k_dust() -> f32 { return eq_tune; }

// The view of the pixel, at full size (stage 0, 2) or for the half-size stage's two by two (stage 1: alternately the
// nearest and the farthest of their depths).
fn eq_view(in: StageIn, stage: u32) -> EqView {
    var uv = in.uv;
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
    eq_tune = tune_knob(0u, 1.0);
    var v: EqView;
    v.t = eq_clock();
    v.sky = is_sky(d);
    v.rel = world_offset(uv, select(d, 0.5, v.sky));
    v.O = eq_origin();
    v.day = saturate(frame.sun.y * 2.5 + 0.35);
    return v;
}
// Nothing to draw: the table is not in yet, or the strike is over.
fn eq_idle() -> bool {
    return !eq_ready() || intensity_v() <= 0.0;
}
// The jolt on the picture: each beat in the table as it reaches the player, a hard hit swinging fast and dying in under
// a second, then a short shudder (longer and heavier the bigger the beat: the climax's some two seconds); shifted only,
// never turned, and zoomed in just enough that no edge shows. Nothing between the beats.
fn eq_jolt(in: StageIn) -> StageIn {
    let res = frame.resolution.xy;
    let asp = res.x / res.y;
    var o = in;
    let t = eq_clock();
    if (!eq_ready() || t <= 0.0 || t >= EQ_LEN) {
        return o;
    }
    let g0 = eq_w(12u);
    if (g0 <= 0.0) {
        return o;
    }
    var off = vec2<f32>(0.0);
    var hitz = 0.0;
    let n = min(u32(eq_w(13u) + 0.5), EQ_EV_MAX);
    for (var i = 0u; i < n; i = i + 1u) {
        let s = t - eq_w(EQ_T_EV + 2u * i);
        if (s > 0.0 && s < 4.0) {
            let k = eq_w(EQ_T_EV + 2u * i + 1u);
            let g = g0 * k;
            let fi = f32(i);
            // (the hit: a slam, then swinging hard and fast three or four times)
            let hit = 0.03 * g * exp(-s / (0.2 + 0.1 * k)) * smoothstep(0.0, 0.02, s);
            let ring = vec2<f32>(0.65 * sin(s * 47.0 + 0.6 + fi) + 0.35 * sin(s * 83.0 + 2.1 * fi), 0.65 * cos(s * 41.0 + 1.3 * fi) + 0.35 * sin(s * 71.0 + 0.4));
            // (the shudder: heavier and slower, the ground still heaving, gone in a second or two)
            let shud = 0.0065 * g * exp(-s / (0.35 + 0.6 * k)) * smoothstep(0.08, 0.35, s);
            let sh = vec2<f32>(0.55 * sin(s * 17.0 + 0.3 * fi) + 0.3 * sin(s * 29.0 + 1.9) + 0.15 * sin(s * 53.0), 0.55 * cos(s * 15.0 + 2.2 + fi) + 0.3 * sin(s * 31.0 + 0.7) + 0.15 * cos(s * 59.0));
            off = off + ring * hit + sh * shud;
            hitz = hitz + hit + shud;
        }
    }
    if (hitz <= 1.0e-5) {
        return o;
    }
    let zoom = 1.0 + 2.2 * hitz;
    let q = (o.uv - 0.5) * vec2<f32>(asp, 1.0) / zoom + off;
    o.uv = clamp(q / vec2<f32>(asp, 1.0) + 0.5, vec2<f32>(0.0), vec2<f32>(1.0));
    o.position = vec4<f32>(o.uv * res, in.position.zw);
    return o;
}
// ---- the water the main fault cut into, pouring into it (strike/eq_land.rs's falls, from word EQ_WF of the table:
//      the count, three spares, the middle of them all (x, z from the target block's corner) and how far round it;
//      from EQ_WF + 8, EQ_WF_STRIDE words a fall: its two ends along the edge (x, z), the water's surface and where it
//      lands (over the target's ground), its plate (-1 none), when it starts, which side of its line it falls to, its
//      ends' fault coordinates, whether each end is the water's own, the plate what it lands on goes with and one
//      more (0: it lands on what stays where it is), how deep the water behind it stands. The Sinkhole's waterfall (shaders/sinkhole.wgsl)
//      along a straight edge that goes with its plate: from the water's own surface over a lip, falling faster and
//      faster a little out from the wall, in strands of the water's blue with darker gaps, breaking white lower down,
//      steam where it meets the lava. -----------------------------------------------------------------------------------
const EQ_WF: u32 = 4608u;
const EQ_WF_STRIDE: u32 = 16u;
const EQ_WF_MAX: u32 = 64u;
// How far out from its edge the water has come, d blocks down.
fn eq_fall_out(d: f32) -> f32 {
    return 0.55 * sqrt(d) + 0.012 * d;
}
// ---- the crack itself, ahead of the cut: the land's cut goes in a chunk at a time, blocks gone at once, so the eye
//      is given the fracture first. A hairline races out along every fault a little ahead of the crack's time
//      (`eqd_arrive`), jagged, on the land's own top, and widens toward the cut's width as the cut is made under it;
//      dark, with the lava's glow deep in the main fault's; gone a moment after, when the real cut stands open. Drawn
//      on quarter blocks, as the game's textures are.
const EQ_LINE_LEAD: f32 = 0.9;
fn eq_crack(col: vec3<f32>, v: EqView) -> vec3<f32> {
    let t = v.t;
    if (v.sky || t < EQ_CRACK - EQ_LINE_LEAD || t > EQ_CRACK_BY + 2.2) {
        return col;
    }
    let x = eqd_ctx(v);
    let c = x.c;
    let P = v.rel - v.O;
    let R = c.reach;
    if (max(abs(P.x), abs(P.z)) > 2.2 * R + abs(x.cend) + 40.0) {
        return col;
    }
    let pq = (floor(P.xz * 4.0) + 0.5) * 0.25;
    let q = eq_bent(c, pq);
    let w = eq_uv(c, q);
    let cl = eq_cell(c, w, eq_rim(c, q));
    let main_ext = cl.plate < 0 && w.x > 0.0 && w.x < x.cend && abs(w.y) < 14.0;
    let kind = select(cl.kind, 0, main_ext);
    let e = select(cl.edge, abs(w.y), main_ext);
    if (e > 4.0) {
        return col;
    }
    // (no crack where neither side moves: the rim of a plate that stays)
    if (!(cl.plate >= 0 || main_ext || eqd_nb(R, w, cl) >= 0)) {
        return col;
    }
    let ta = eqd_arrive(x, w, kind);
    let s = t - (ta - EQ_LINE_LEAD);
    let gone = 1.0 - smoothstep(ta + 0.5, ta + 1.7, t);
    if (s <= 0.0 || gone <= 0.0) {
        return col;
    }
    // (on the land, not on what stands over it)
    if (x.hon && P.y > eqd_land(x, pq) + 3.5) {
        return col;
    }
    let along = select(w.y, w.x, kind == 0 || kind == 1);
    let n = 0.65 * fvnoise(vec2<f32>(along * 0.5, f32(kind) * 3.1 + 1.7)) + 0.35 * fvnoise(vec2<f32>(along * 1.9, 9.0 + f32(kind)));
    let grow = smoothstep(0.0, EQ_LINE_LEAD + 0.4, s);
    let hw = mix(0.2, select(1.1, 1.7, kind == 0), grow * grow) * (0.45 + 1.1 * n);
    if (e > hw + 1.4) {
        return col;
    }
    let is_main = select(0.0, 1.0, kind == 0);
    let flick = 0.8 + 0.2 * sin(t * 9.0 + along * 0.7);
    // (the dark of it, and the lava's glow at its heart and a little on its lips)
    let body = 1.0 - smoothstep(hw * 0.6, hw, e);
    let heart = exp(-e / (0.3 * hw + 0.06)) * is_main * flick * smoothstep(0.15, 0.7, s);
    var o = mix(col, vec3<f32>(0.012, 0.01, 0.01) + vec3<f32>(1.0, 0.3, 0.05) * 1.6 * heart, body * gone);
    let lip = (1.0 - smoothstep(hw, hw + 1.4, e)) * (1.0 - body) * is_main * grow;
    o = o + vec3<f32>(1.0, 0.35, 0.08) * 0.22 * lip * flick * gone;
    return o;
}
// A plate's motion for the falls: how far it has gone, and its rock (its tilt a block across the fault's coordinates,
// about its middle).
struct EqFallPlate {
    mo: vec3<f32>,
    tl: vec4<f32>,
}
fn eq_fall_plate(c: EqCfg, plate: i32, t: f32) -> EqFallPlate {
    let m = eq_motion(c, plate, t);
    return EqFallPlate(vec3<f32>(eq_offset(c, plate)) * (select(EQ_OFF_SCALE, 1.0, c.rest) * m.x), vec4<f32>(m.z * eq_rock_dir(c, plate), eq_mid(c, plate)));
}
fn eq_falls(col0: vec3<f32>, rd: vec3<f32>, scene_len: f32, t: f32, O: vec3<f32>, px: vec2<f32>) -> vec3<f32> {
    let n = min(u32(eq_w(EQ_WF) + 0.5), EQ_WF_MAX);
    if (n == 0u || t >= EQ_LEN) {
        return col0;
    }
    // (none of them near this ray: nothing more is worked out)
    let hd = max(length(rd.xz), 1.0e-5);
    let mid = O.xz + vec2<f32>(eq_w(EQ_WF + 4u), eq_w(EQ_WF + 5u));
    let reach = eq_w(EQ_WF + 6u) + 80.0;
    if (abs(mid.x * rd.z - mid.y * rd.x) / hd > reach || (dot(mid, rd.xz) < 0.0 && length(mid) > reach)) {
        return col0;
    }
    var col = col0;
    let c = eq_cfg();
    let sy = frame.sun.y;
    let sunc = mix(vec3<f32>(1.0, 0.5, 0.25), vec3<f32>(1.0, 0.95, 0.86), smoothstep(0.0, 0.45, sy)) * 1.2 * smoothstep(-0.06, 0.12, sy);
    let amb = srgb_to_linear(frame.sky_color.rgb) * 0.45 + vec3<f32>(0.02, 0.022, 0.03);
    let blue0 = srgb_to_linear(vec3<f32>(0.247, 0.463, 0.894) * 0.62);
    let px_a = frame.view_params.w / frame.resolution.y;
    // (thinning away as the strike ends: the water the land lets in for real has taken its place by then)
    let fade = 1.0 - smoothstep(EQ_LEN - 9.0, EQ_LEN - 1.0, t);
    // (the plates whose falls this ray comes near: each one's motion worked out once)
    var pid = array<i32, 8>(-2, -2, -2, -2, -2, -2, -2, -2);
    var pls: array<EqFallPlate, 8>;
    var pn = 0;
    for (var i = 0u; i < n; i = i + 1u) {
        let b = EQ_WF + 8u + i * EQ_WF_STRIDE;
        let s = t - eq_w(b + 7u);
        if (s <= 0.0) {
            continue;
        }
        let a0 = vec2<f32>(eq_w(b), eq_w(b + 1u));
        let b0 = vec2<f32>(eq_w(b + 2u), eq_w(b + 3u));
        // (well clear of where the fall may be drawn, moved as far as a plate goes: left out)
        let m0 = O.xz + 0.5 * (a0 + b0);
        let half = 0.5 * length(b0 - a0);
        if (abs(m0.x * rd.z - m0.y * rd.x) / hd > half + 78.0) {
            continue;
        }
        // (its own plate, and the one what it lands on goes with)
        var two: array<EqFallPlate, 2>;
        for (var w = 0; w < 2; w = w + 1) {
            let plate = select(i32(round(eq_w(b + 6u))), i32(round(eq_w(b + 14u))) - 1, w == 1);
            if (plate < 0) {
                continue;
            }
            var k = 0;
            while (k < pn && pid[k] != plate) {
                k = k + 1;
            }
            if (k == pn) {
                two[w] = eq_fall_plate(c, plate, t);
                if (pn < 8) {
                    pid[pn] = plate;
                    pls[pn] = two[w];
                    pn = pn + 1;
                }
            } else {
                two[w] = pls[k];
            }
        }
        let mo = two[0].mo;
        let tl = two[0].tl;
        let wa = vec2<f32>(eq_w(b + 9u), eq_w(b + 10u));
        let wb = vec2<f32>(eq_w(b + 11u), eq_w(b + 12u));
        // (its two ends where its plate has taken them: the edge the water comes over)
        let A = O + vec3<f32>(a0.x, eq_w(b + 4u), a0.y) + mo + vec3<f32>(0.0, dot(wa - tl.zw, tl.xy), 0.0);
        let B = O + vec3<f32>(b0.x, eq_w(b + 4u), b0.y) + mo + vec3<f32>(0.0, dot(wb - tl.zw, tl.xy), 0.0);
        let L = max(length(B.xz - A.xz), 1.0e-3);
        let e = (B.xz - A.xz) / L;
        let nn = eq_w(b + 8u) * vec2<f32>(-e.y, e.x);
        let dr = dot(rd.xz, nn);
        if (abs(dr) < 1.0e-4) {
            continue;
        }
        // (where it lands: the lake's lava or the crack's floor, which stay where they are, or the lower side of a
        // step, which goes with its own plate)
        let foot = O.y + eq_w(b + 5u) + two[1].mo.y + dot(0.5 * (wa + wb) - two[1].tl.zw, two[1].tl.xy);
        // (nothing to pour down yet where the two sides are still level)
        let open = smoothstep(0.4, 2.5, 0.5 * (A.y + B.y) - foot);
        if (open <= 0.0) {
            continue;
        }
        let drop = max(0.5 * (A.y + B.y) - foot, 1.0);
        // (its front falling, faster and faster)
        let fall = min(0.5 * 30.0 * s * s, drop);
        let hot = select(0.0, 1.0, eq_w(b + 14u) < 0.5);
        // (from 4 up, its water's tint where the world has said it: six bits a channel)
        let ew = u32(eq_w(b + 13u) + 0.5);
        let ends = i32(ew & 3u);
        let tw = ew >> 2u;
        let blue = select(blue0, srgb_to_linear(vec3<f32>(f32((tw >> 12u) & 63u), f32((tw >> 6u) & 63u), f32(tw & 63u)) / 63.0 * 0.62), tw > 0u);
        // (how much water stands behind it: a deep lake's fall is thicker and stands further off its wall)
        let thick = clamp(eq_w(b + 15u) / 3.0, 0.45, 1.3);
        let pix = px_a;
        // ---- the spill: the water's own surface run on to the edge (the column at the edge is sealed with a block that
        //      draws nothing, so the game's water ends a block short of it), drawn down a little and quickening
        //      toward the lip, streaked the way it runs
        if (abs(rd.y) > 1.0e-4) {
            let ys = 0.5 * (A.y + B.y);
            let ts = ys / rd.y;
            if (ts > 0.0 && ts <= scene_len + 0.25) {
                let Xs = rd * ts;
                let p = dot(Xs.xz - A.xz, nn);
                let al = dot(Xs.xz - A.xz, e);
                if (p > -1.6 && p < 0.12 && al > -0.5 && al < L + 0.5) {
                    let aus = mix(wa.x, wb.x, clamp(al / L, 0.0, 1.0));
                    var eg = smoothstep(-1.6, -0.95, p) * open;
                    if ((ends & 1) != 0) {
                        eg = eg * smoothstep(-0.4, 0.6, al);
                    }
                    if ((ends & 2) != 0) {
                        eg = eg * smoothstep(-0.4, 0.6, L - al);
                    }
                    let run = fvnoise(vec2<f32>(aus * 1.4, p * 1.1 - t * 2.4)) * 0.6 + fvnoise(vec2<f32>(aus * 4.0 + 5.0, p * 2.6 - t * 4.2)) * 0.4;
                    let brink = smoothstep(-0.7, 0.05, p);
                    let ws = mix(blue * 1.05, vec3<f32>(0.85, 0.88, 0.9), saturate(0.55 * brink * smoothstep(0.45, 0.8, run) + 0.25 * brink)) * (amb * 1.4 + sunc * 0.75);
                    col = mix(col, ws, saturate(eg * mix(0.55, 0.9, brink)) * fade);
                }
            }
        }
        // ---- the fall: two sheets, the back one against the wall and the front one off it by the water's depth, so it
        //      has a thickness seen from the side and the strands of one show through the gaps of the other
        for (var layer = 0; layer < 2; layer = layer + 1) {
            let off = select(0.02, 0.02 + 0.6 * thick, layer == 1);
            let spread = select(0.8, 1.0 + 0.25 * thick, layer == 1);
            var tt = (dot(A.xz, nn) + off) / dr;
            if (tt <= 0.0) {
                continue;
            }
            for (var it = 0; it < 4; it = it + 1) {
                let X = rd * tt;
                let al = clamp(dot(X.xz - A.xz, e) / L, 0.0, 1.0);
                let d = max(mix(A.y, B.y, al) - X.y, 0.0);
                let f = dot(X.xz - A.xz, nn) - off - spread * eq_fall_out(d);
                let slope = dr + spread * (0.275 / sqrt(d + 0.08) + 0.012) * rd.y;
                tt = tt - f / select(slope, sign(slope + 1.0e-6) * 0.05, abs(slope) < 0.05);
            }
            if (tt <= 0.0 || tt > scene_len + 0.25) {
                continue;
            }
            let X = rd * tt;
            let along = dot(X.xz - A.xz, e);
            let top = mix(A.y, B.y, clamp(along / L, 0.0, 1.0));
            let d = top - X.y;
            if (along < -0.6 || along > L + 0.6 || d < -0.05 || d > fall) {
                continue;
            }
            // (along the fault, the same from one piece of an edge to the next)
            let au = mix(wa.x, wb.x, clamp(along / L, 0.0, 1.0)) + f32(layer) * 3.7;
            // (an end that is the water's own: ragged, narrowing a little as it falls)
            let rag = 0.5 + 0.9 * fvnoise(vec2<f32>(d * 0.08, f32(i) * 3.0)) + 0.5 * (fvnoise(vec2<f32>(d * 0.5 - t * 3.0, f32(i) * 7.0)) - 0.5) + 0.01 * d;
            var edge = 1.0;
            if ((ends & 1) != 0) {
                edge = edge * smoothstep(-0.4, rag, along);
            }
            if ((ends & 2) != 0) {
                edge = edge * smoothstep(-0.4, rag, L - along);
            }
            // (strands of different widths, sliding down faster as it falls; their gaps darker, showing through)
            let q = 4.0 * sqrt(max(d, 0.0)) - t * (5.5 - 0.8 * f32(layer));
            let fine = saturate(1.5 - tt * pix * 3.0);
            let st1 = fvnoise(vec2<f32>(au * 0.9, q * 0.35));
            let st2 = fvnoise(vec2<f32>(au * 2.6 + 7.0, q * 0.9));
            let st3 = fvnoise(vec2<f32>(au * 6.0 + 3.0, q * 2.2)) * fine;
            let strand = 0.5 * st1 + 0.32 * st2 + 0.18 * (st3 + 0.5 * (1.0 - fine));
            // (whole over the lip, breaking up into strands and then into drops the further it has fallen)
            let broken = smoothstep(4.0, 60.0, d) * (1.1 - 0.4 * thick);
            let body = smoothstep(0.2 + 0.3 * broken, 0.55 + 0.3 * broken, strand + 0.25 * (1.0 - smoothstep(0.0, 3.0, d)));
            // (white where it breaks up, lower down, and on the strands' crests)
            let foam = smoothstep(5.0, 36.0, d) * smoothstep(0.5, 0.78, strand) + 0.35 * smoothstep(0.7, 0.9, st3) * smoothstep(1.0, 8.0, d) + 0.5 * (1.0 - smoothstep(0.0, 0.9, d)) * smoothstep(0.4, 0.75, st2);
            let lip = 1.0 - smoothstep(0.0, 1.2, d);
            var wc = mix(blue * mix(0.72, 1.02, lip) * select(0.8, 1.0, layer == 1), vec3<f32>(0.85, 0.88, 0.9) * 0.9, saturate(foam)) * (amb * 1.4 + sunc * 0.75);
            // (lit from under by the lava it falls to)
            let low = 1.0 - smoothstep(0.0, 26.0, drop - d);
            wc = wc + vec3<f32>(0.5, 0.17, 0.04) * 0.22 * low * low * hot;
            var alpha = mix(0.22, select(0.8, 0.9, layer == 1), body) * edge * open;
            // (its front ragged as it first pours; thinning to spray far down)
            alpha = alpha * smoothstep(fall, fall - 6.0 - 4.0 * st1, d + select(0.0, 6.0, fall >= drop)) * (1.0 - 0.45 * smoothstep(40.0, 110.0, d));
            col = mix(col, wc, saturate(alpha) * fade);
            // (where it lands: the water thrown up white, boiling off as steam over the lava; drifting up a little way)
            if (layer == 1) {
                let reached = smoothstep(drop - 2.0, drop, fall);
                let up = drop - d;
                let churn = reached * (1.0 - smoothstep(0.0, select(5.0, 10.0, hot > 0.5) + 5.0 * st2, up)) * (0.45 + 0.55 * fvnoise(vec2<f32>(au * 0.35 + t * 0.4, up * 0.3 - t * 1.6)));
                let mc = vec3<f32>(0.8, 0.83, 0.86) * (amb * 1.6 + sunc * 0.6) + vec3<f32>(0.3, 0.1, 0.03) * 0.15 * hot;
                col = mix(col, mc, saturate(churn * mix(0.6, 0.85, hot) * edge) * fade * open * min(thick + 0.3, 1.0));
            }
        }
    }
    return col;
}
// ==== [eq erupt] ======================================================================================================
// The fissure eruption (strike/eq_erupt.rs gives its words, from word EQE of the table: a head, the vents, the bombs):
// from EQE_ON a curtain of lava fountains lights along the main fault's lake, out from the target both ways at EQE_V,
// down to spatter by EQE_SPATTER, a surge at the aftershock (EQ_AFTER), dead by EQE_DEAD and nothing of it drawn from
// EQE_END. Everything is in the fault's level frame at rest (u along the fault, v across it; `eqe_world`), where the
// lake lies once its halves have parted.
//   The clots (full size, `eqe_clots`): each of a vent's EQE_SLOTS slots throws a clump of one to three blocks or parts
//     of one about once a second (so the fountain answers the eruption's strength at once; its last EQE_GENS throws
//     may be in the air), up at the speed its vent's strength gave as it left (`eqe_vent_p`: the eruption's strength,
//     the vent's own slow pulse; most go about six tenths of the vent's height), a little outward, falling back
//     under EQE_G into the lake; lava as the game's (sixteen texels a block) while hot, crusting over texel by texel
//     as it cools. Opaque, world-aligned, hidden by the land in front.
//   The bombs (`eqe_bomb`): a block each on its own arc onto the land either side, a short glowing wake behind it,
//     hidden by the land as it comes down (so it lands where the land really is), its glow dying on the land there
//     (`eqe_splat`).
//   The soft part (half size at QUALITY FAST, `eqe_soft`): each fountain's incandescent spray as a glow about its
//     axis, worked out along the ray in one step, toned by how much of it the ray crosses (never white); the smoke
//     over the curtain, sampled only where the ray crosses its wall, each height of it as thick as the eruption was
//     when it left the lake (so the surge rises through it and it lifts off and thins once the vents die); the
//     heat's shimmer over the fountains.
//   The light (`eqe_light`): the land and the cliff's face near the curtain lit warm by it, most in the dark.
// Cost: a ray is clipped to the box the fountains stand in before anything else; only the vents along the ray's own
// stretch of the lake are looked at, at most EQE_EVALS of them in full, and a clot is dropped by the height it can be
// at before anything else of it is worked out. The half-size stage also says where a clot comes near a ray (the same
// walk, `eqe_clots`) and which bombs are near (`eqe_bomb_mask`): the join tries them only there, and works out
// nothing of the eruption for the rest of the picture. The light, the glow and the smoke are at half size; a bomb's
// glow on the land is the join's, where that bomb is near. What is left of the cost is mostly those two walks at
// half size: fewer slots (EQE_SLOTS), vents a ray (EQE_EVALS) or bombs (strike/eq_erupt.rs) make it cheaper.
// The dust the fault throws up (shaders/earthquake_dust.wgsl) is taken as half before the fountains and half behind
// them (`eqe_amid`), so they show through it and light it.
const EQE: u32 = 8192u;
const EQE_HEAD: u32 = 16u;
const EQE_VENTS: u32 = 64u;
const EQE_VENT_W: u32 = 6u;
const EQE_BOMBS: u32 = 64u;
const EQE_BOMB_W: u32 = 8u;
// The blocks of the low side that go into the lake (strike/eq_erupt.rs's `eqe_calve_words`): four words each (its
// middle along the lake, half its length, when it begins to go, when its last piece gives way; none: zeros).
const EQE_CALVE: u32 = 9104u;
const EQE_CALVES: u32 = 4u;
const EQE_CALVE_W: u32 = 4u;
const EQE_CALVE_LOW: f32 = 0.15;
const EQE_CALVE_PRE: f32 = 0.5;
const EQE_CALVE_IN: f32 = 1.5;
const EQE_CALVE_UNDER: f32 = 2.3;
const EQE_CALVE_FADE: f32 = 0.7;
const EQE_CALVE_EDGE: f32 = 5.0;
const EQE_ON: f32 = 18.9;
const EQE_V: f32 = 60.0;
const EQE_FULL: f32 = 22.0;
const EQE_SPATTER: f32 = 24.0;
const EQE_LOW: f32 = 0.14;
const EQ_AFTER: f32 = 25.5;
const EQE_SURGE: f32 = 0.7;
const EQE_SURGE_UP: f32 = 0.4;
const EQE_SURGE_HOLD: f32 = 1.1;
const EQE_SURGE_DOWN: f32 = 1.9;
const EQE_DIE: f32 = 27.6;
const EQE_DEAD: f32 = 28.8;
const EQE_END: f32 = 30.5;
const EQE_G: f32 = 45.0;
const EQE_BOMB_G: f32 = 26.0;
const EQE_SPLAT: f32 = 1.2;          // how long a bomb's glow takes to die on the land
const EQE_SLOTS: u32 = 9u;          // a vent's slots: each throws every EQE_P seconds
const EQE_GENS: u32 = 4u;            // and its last four throws may still be in the air
const EQE_P: f32 = 1.1;
const EQE_Q: f32 = 0.75;              // the step the strength a clot left by is kept to, seconds
const EQE_EVALS: u32 = 3u;           // vents a ray looks at in full, at most
const EQE_RISE: f32 = 19.0;          // the smoke's rise, blocks a second
const EQE_STEPS: u32 = 5u;          // the smoke's samples a ray at half size (twice as many at full size)

struct EqeCtx {
    on: bool,
    t: f32,
    O: vec3<f32>,
    fdir: vec2<f32>,
    perp: vec2<f32>,
    shift: vec2<f32>,
    n: u32,
    nb: u32,
    v: vec2<f32>,       // the lowest and the highest v of any vent
    u: vec2<f32>,       // and u
    y: vec2<f32>,       // the lowest and the highest base
    hmax: f32,
    ro: vec3<f32>,      // the eye in the fault's frame (u, the height over the target's land, v)
    fade: f32,          // everything's fade at the end
    seed: u32,
}
// How hard the fissure erupts at t, 0 to 1 (strike/eq_erupt.rs's `eqe_env`).
fn eqe_env(t: f32) -> f32 {
    if (t < EQE_ON || t >= EQE_DEAD) {
        return 0.0;
    }
    let base = mix(1.0, EQE_LOW, smoothstep(EQE_FULL, EQE_SPATTER, t));
    let s = smoothstep(EQ_AFTER, EQ_AFTER + EQE_SURGE_UP, t) * (1.0 - smoothstep(EQ_AFTER + EQE_SURGE_HOLD, EQ_AFTER + EQE_SURGE_DOWN, t));
    return mix(base, EQE_SURGE, s) * (1.0 - smoothstep(EQE_DIE, EQE_DEAD, t));
}
// Everything left of it fading out just before EQE_END (by then only thin smoke and dying glow are left to fade).
fn eqe_out(t: f32) -> f32 {
    return 1.0 - smoothstep(EQE_END - 0.6, EQE_END - 0.05, t);
}
fn eqe_ctx(v: EqView) -> EqeCtx {
    var x: EqeCtx;
    x.on = false;
    x.t = v.t;
    if (v.t < EQE_ON || v.t >= EQE_END || eq_w(EQE) < 0.5) {
        return x;
    }
    let c = eq_cfg();
    x.n = min(u32(eq_w(EQE + 1u) + 0.5), EQE_VENTS);
    if (x.n < 2u) {
        return x;
    }
    x.on = true;
    x.nb = min(u32(eq_w(EQE + 2u) + 0.5), EQE_BOMBS);
    x.O = v.O;
    x.fdir = c.fdir;
    x.perp = vec2<f32>(-c.fdir.y, c.fdir.x);
    x.shift = c.shift;
    x.v = vec2<f32>(eq_w(EQE + 3u), eq_w(EQE + 4u));
    x.y = select(vec2<f32>(eq_w(EQE + 5u), eq_w(EQE + 6u)), vec2<f32>(0.0), EQD_STILL_LAND);
    x.hmax = eq_w(EQE + 7u);
    x.u = vec2<f32>(eq_w(EQE + 8u), eq_w(EQE + 9u));
    x.ro = vec3<f32>(dot(-v.O.xz, x.fdir) - x.shift.x, -v.O.y, dot(-v.O.xz, x.perp) - x.shift.y);
    x.fade = eqe_out(v.t);
    x.seed = c.seed;
    return x;
}
// A direction in the fault's frame; a frame point from the eye, in the world's axes.
fn eqe_dir(x: EqeCtx, rd: vec3<f32>) -> vec3<f32> {
    return vec3<f32>(dot(rd.xz, x.fdir), rd.y, dot(rd.xz, x.perp));
}
fn eqe_world(x: EqeCtx, f: vec3<f32>) -> vec3<f32> {
    let p = x.fdir * (f.x + x.shift.x) + x.perp * (f.z + x.shift.y);
    return x.O + vec3<f32>(p.x, f.y, p.y);
}
// A vent's base over the target's land (the preview's still land: on it).
fn eqe_base(b: u32) -> f32 {
    return select(eq_w(b + 2u), 0.0, EQD_STILL_LAND);
}
// The stretch of a ray inside a box (x: where it enters, y: where it leaves; none when y <= x).
fn eqe_box(ro: vec3<f32>, rd: vec3<f32>, lo: vec3<f32>, hi: vec3<f32>) -> vec2<f32> {
    let inv = 1.0 / select(rd, vec3<f32>(1.0e-6), abs(rd) < vec3<f32>(1.0e-6));
    let a = (lo - ro) * inv;
    let b = (hi - ro) * inv;
    let tn = min(a, b);
    let tf = max(a, b);
    return vec2<f32>(max(max(tn.x, tn.y), max(tn.z, 0.0)), min(tf.x, min(tf.y, tf.z)));
}
// The vents along the stretch of the lake a ray crosses between ta and tb: the first and the last of them.
fn eqe_span(x: EqeCtx, rf: vec3<f32>, ta: f32, tb: f32) -> vec2<i32> {
    let k = f32(x.n - 1u) / max(x.u.y - x.u.x, 1.0);
    let ua = (x.ro.x + rf.x * ta - x.u.x) * k;
    let ub = (x.ro.x + rf.x * tb - x.u.x) * k;
    let last = i32(x.n) - 1;
    return vec2<i32>(clamp(i32(floor(min(ua, ub))) - 3, 0, last), clamp(i32(ceil(max(ua, ub))) + 3, 0, last));
}
// When the curtain reaches vent word block b.
fn eqe_ton(b: u32) -> f32 {
    return EQE_ON + abs(eq_w(b + 5u)) / EQE_V;
}
// The block of the low side that goes into the lake before the vent at u along it (strike/eq_erupt.rs's
// `eqe_calve_words`): how much the vent is its (1 before it, less past its ends; 0: none), when it begins to go, when
// its last piece gives way.
fn eqe_calve(u: f32) -> vec3<f32> {
    var r = vec3<f32>(0.0);
    for (var k = 0u; k < EQE_CALVES; k = k + 1u) {
        let b = EQE_CALVE + k * EQE_CALVE_W;
        let half = eq_w(b + 1u);
        let w = 1.0 - smoothstep(half, half + EQE_CALVE_EDGE, abs(u - eq_w(b)));
        if (half > 0.0 && w > r.x) {
            r = vec3<f32>(w, eq_w(b + 2u), eq_w(b + 3u));
        }
    }
    return r;
}
// How hard a vent throws at t where a block goes into the lake before it (`cv`: `eqe_calve`): the eruption's strength
// held down while the block gives way, so it is seen going, then a burst as it goes under, as strong as the
// aftershock's surge and dying with it (strike/eq_erupt.rs's `eqe_calve_p`).
fn eqe_calve_p(env: f32, t: f32, cv: vec3<f32>) -> f32 {
    if (cv.x <= 0.0 || cv.z <= 0.0) {
        return env;
    }
    let lull = smoothstep(cv.y - EQE_CALVE_PRE, cv.y, t) * (1.0 - smoothstep(cv.y + EQE_CALVE_IN - 0.2, cv.y + EQE_CALVE_IN + 0.1, t));
    let burst = smoothstep(cv.y + EQE_CALVE_IN - 0.1, cv.y + EQE_CALVE_IN + 0.15, t) * (1.0 - smoothstep(cv.z + EQE_CALVE_UNDER, cv.z + EQE_CALVE_UNDER + EQE_CALVE_FADE, t));
    let cap = EQE_SURGE * (1.0 - smoothstep(EQ_AFTER + EQE_SURGE_HOLD, EQ_AFTER + EQE_SURGE_DOWN, t));
    return max(env * (1.0 - (1.0 - EQE_CALVE_LOW) * cv.x * lull), cv.x * burst * cap);
}
// A vent's own hash, and how hard it throws at te (0 to 1): the eruption's strength then (`env`; where a block goes
// into the lake before it, `eqe_calve_p`) once the curtain has reached it, times its own slow pulse (two swells of its
// own, never in step with the next vent's).
fn eqe_vent_h(x: EqeCtx, i: i32) -> u32 {
    return pcg(x.seed ^ (u32(i) * 0x9e3779b9u + 0x51u));
}
fn eqe_vent_p(env: f32, te: f32, ton: f32, hv: u32, cv: vec3<f32>) -> f32 {
    let e = eqe_calve_p(env, te, cv) * smoothstep(0.0, 0.35, te - ton);
    if (e <= 0.0) {
        return 0.0;
    }
    let p1 = f32(hv & 255u) * (6.2831853 / 255.0);
    let p2 = f32((hv >> 8u) & 255u) * (6.2831853 / 255.0);
    let w1 = 0.9 + f32((hv >> 16u) & 255u) * (1.0 / 255.0);
    let w2 = 2.3 + f32(hv >> 24u) * (1.8 / 255.0);
    return e * (0.82 + 0.11 * sin(te * w1 + p1) + 0.07 * sin(te * w2 + p2));
}
// Lava by how hot it is (1 as it leaves the vent, 0 cold): white-yellow, orange, red, a dull ember.
fn eqe_hot(k: f32) -> vec3<f32> {
    let a = vec3<f32>(0.36, 0.045, 0.01);
    let b = vec3<f32>(0.9, 0.17, 0.02);
    let c = vec3<f32>(1.2, 0.42, 0.045);
    let d = vec3<f32>(1.35, 0.68, 0.11);
    return mix(mix(a, b, smoothstep(0.0, 0.35, k)), mix(c, d, smoothstep(0.65, 1.0, k)), smoothstep(0.3, 0.7, k));
}
// As far from its axis as any clot of a vent that throws H high gets (the widest of them land so; a clump's own reach
// in it), and as far as any gets at height y over its base or higher: the fountain narrows upward.
fn eqe_reach(H: f32) -> f32 {
    return 3.1 + 1.9 * sqrt(2.0 * H / EQE_G);
}
fn eqe_reach_at(R: f32, H: f32, y: f32) -> f32 {
    return mix(R, 5.3, saturate(y / (0.7 * H)));
}
// A block of it at the eye: what a ray hits.
struct EqeHit {
    t: f32,             // along the ray; under 0: none
    n: vec3<f32>,       // the face
    lp: vec3<f32>,      // where on the block, from its middle
    hs: f32,            // half its size
    heat: f32,          // how hot it still is, 1 to 0
    h: u32,             // its own hash
}
// A ray from the eye against the block of half size hs with its middle at C: where it enters (under 0: it misses, or
// the eye is in it) and the face it enters by.
fn eqe_cube(C: vec3<f32>, rd: vec3<f32>, inv: vec3<f32>, hs: f32) -> vec4<f32> {
    let m = inv * C;
    let k = abs(inv) * hs;
    let t1 = m - k;
    let t2 = m + k;
    let tn = max(max(t1.x, t1.y), t1.z);
    let tf = min(min(t2.x, t2.y), t2.z);
    if (tn > tf || tn <= 0.0) {
        return vec4<f32>(0.0, 0.0, 0.0, -1.0);
    }
    return vec4<f32>(-sign(rd) * step(t1.yzx, t1.xyz) * step(t1.zxy, t1.xyz), tn);
}
// A hit block's colour: the game's lava while it is hot (sixteen texels a block, lighter veins), a dark crust taking
// it texel by texel as it cools, lit as the world's blocks are by the face; `fine`: how much of the texels shows (none
// far off, where they would only shimmer).
fn eqe_shade(hit: EqeHit, rd: vec3<f32>, fine: f32) -> vec4<f32> {
    let n = hit.n;
    let q = hit.lp + vec3<f32>(hit.hs);
    let uv = select(select(q.xy, q.xz, abs(n.y) > 0.5), q.zy, abs(n.x) > 0.5);
    let tx = floor(uv * 16.0);
    let fseed = f32(hit.h & 4095u) + 7.0 * (n.x + 2.0 * n.y + 3.0 * n.z);
    let r1 = fh21(tx + vec2<f32>(fseed, 3.0));
    let r2 = fh21(floor(tx * 0.25) + vec2<f32>(11.0, fseed));
    let vein = mix(0.5, 0.62 * r1 + 0.38 * r2, fine);
    let heat = hit.heat;
    // (the crust: none while it is hot, most of it once it is cold, the texels going in their own order)
    let crust = 0.92 * (1.0 - smoothstep(0.08, 0.6, heat));
    let dark = select(0.0, 1.0, mix(0.5, 0.7 * r1 + 0.3 * r2, max(fine, 0.35)) < crust);
    let hot = eqe_hot(saturate(heat * (0.78 + 0.5 * vein))) * (0.8 + 0.45 * vein);
    // (the crust lit as the world: the sky and the sun by the face, and the fountain's own light from under)
    let sy = frame.sun.y;
    let sunc = mix(vec3<f32>(1.0, 0.5, 0.25), vec3<f32>(1.0, 0.95, 0.86), smoothstep(0.0, 0.45, sy)) * smoothstep(-0.06, 0.12, sy);
    let amb = srgb_to_linear(frame.sky_color.rgb) * 0.45 + vec3<f32>(0.02);
    let face = select(select(0.8, 0.6, abs(n.x) > 0.5), select(0.5, 1.0, n.y > 0.0), abs(n.y) > 0.5);
    let rock = vec3<f32>(0.085, 0.07, 0.072) * (0.75 + 0.5 * r2) * (face * (amb + sunc * max(dot(n, normalize(frame.sun.xyz)), 0.0) * 0.9) + vec3<f32>(1.0, 0.34, 0.06) * (0.25 + 0.75 * max(-n.y, 0.0)) * 0.9);
    // (in w how much it glows: what glows shows through the dust far better than what is only lit)
    return vec4<f32>(mix(hot, rock + eqe_hot(0.0) * 0.5 * smoothstep(0.0, 0.3, heat), dark), (1.0 - dark) * smoothstep(0.05, 0.45, heat));
}
// The clots of the vents a ray passes, the nearest it hits before `tmax`. With `wide` 0 or more it only says whether
// any clot comes within the width of the pixels the ray stands for (`wide` a block off; t = 1 then): the half-size
// stage's word to the join, which walks the same vents in the same order.
fn eqe_clots(x: EqeCtx, rd: vec3<f32>, tmax: f32, wide: f32) -> EqeHit {
    var hit: EqeHit;
    hit.t = -1.0;
    let flag = wide >= 0.0;
    let rf = eqe_dir(x, rd);
    let tb = eqe_box(x.ro, rf, vec3<f32>(x.u.x - 8.0, x.y.x - 0.8, x.v.x - 8.0), vec3<f32>(x.u.y + 8.0, x.y.y + x.hmax + 2.0, x.v.y + 8.0));
    if (min(tb.y, tmax) <= tb.x) {
        return hit;
    }
    var best = tmax;
    let span = eqe_span(x, rf, tb.x, min(tb.y, tmax));
    let cnt = span.y - span.x + 1;
    let hd2 = max(rf.x * rf.x + rf.z * rf.z, 1.0e-8);
    let inv = 1.0 / select(rd, vec3<f32>(1.0e-6), abs(rd) < vec3<f32>(1.0e-6));
    // (the eruption's strength each EQE_Q seconds back as far as a clot can still be in the air: a clot keeps the
    // strength of the moment it left by)
    let tq = floor(x.t / EQE_Q);
    var envq: array<f32, 6>;
    for (var j = 0; j < 6; j = j + 1) {
        envq[j] = eqe_env((tq - f32(j)) * EQE_Q);
    }
    // (every slot throws each EQE_P seconds, each on its own beat: how far into its beat the newest throw is)
    let beat = x.t / EQE_P;
    let rmax = eqe_reach(x.hmax);
    var evals = 0u;
    // (the vents in the order the ray passes them)
    for (var q = 0; q < i32(EQE_VENTS); q = q + 1) {
        if (q >= cnt || evals >= EQE_EVALS) {
            break;
        }
        let i = select(span.y - q, span.x + q, rf.x >= 0.0);
        let b = EQE + EQE_HEAD + u32(i) * EQE_VENT_W;
        let du = eq_w(b) - x.ro.x;
        let dv = eq_w(b + 1u) - x.ro.z;
        let tca = (du * rf.x + dv * rf.z) / hd2;
        let pad = select(0.0, 1.0 + max(tca, 0.0) * wide, flag);
        let d2 = du * du + dv * dv - tca * tca * hd2;
        if (d2 > (rmax + pad) * (rmax + pad)) {
            continue;
        }
        let ton = eqe_ton(b);
        if (x.t <= ton) {
            continue;
        }
        let H = eq_w(b + 3u);
        let R = eqe_reach(H) + pad;
        if (d2 > R * R) {
            continue;
        }
        let hc = sqrt((R * R - d2) / hd2);
        let ta = max(tca - hc, 0.0);
        let te1 = min(tca + hc, best);
        if (te1 <= ta) {
            continue;
        }
        let base = eqe_base(b);
        let ya = x.ro.y + rf.y * ta - base;
        let yb = x.ro.y + rf.y * te1 - base;
        // (the heights over its base the ray passes it at, and a clump's reach; the fountain is narrower higher up)
        let ylo = min(ya, yb) - 1.6 - pad;
        let yhi = max(ya, yb) + 1.6 + pad;
        let Rh = eqe_reach_at(R - pad, H, ylo) + pad;
        if (yhi < -0.8 || ylo > H + 1.0 || d2 > Rh * Rh) {
            continue;
        }
        evals = evals + 1u;
        let Bw = eqe_world(x, vec3<f32>(eq_w(b), base, eq_w(b + 1u)));
        let hv = eqe_vent_h(x, i);
        // (the root of how hard it threw at each of those moments)
        var sq: array<f32, 6>;
        let cv = eqe_calve(eq_w(b));
        for (var j = 0; j < 6; j = j + 1) {
            sq[j] = sqrt(eqe_vent_p(envq[j], (tq - f32(j)) * EQE_Q, ton, hv, cv));
        }
        let Vm = sqrt(2.0 * EQE_G * H);
        let vph = f32(hv & 1023u) * (1.0 / 1023.0);
        for (var k = 0u; k < EQE_SLOTS * EQE_GENS; k = k + 1u) {
            // (the slot's beat and how high it throws of its vent's most, and which of its last throws this is: by the
            // height it can be at now, at its fastest and its slowest, it is dropped before anything else of it is
            // worked out)
            let slot = f32(k / EQE_GENS);
            let cq = beat - fract(slot * 0.6180340 + vph);
            let cy = floor(cq) - f32(k % EQE_GENS);
            let a = (cq - cy) * EQE_P;
            let rS = sq[u32(clamp(tq - floor((x.t - a) / EQE_Q), 0.0, 5.0))];
            let r0 = fract(slot * 0.7548777 + 3.0 * vph);
            let f = 0.7 + 0.3 * r0 * (1.35 - 0.35 * r0);
            let Vf = Vm * f * rS;
            let fall = 0.5 * EQE_G * a * a;
            if (rS < 0.06 || Vf * a - fall < ylo || 0.9 * Vf * a - fall > yhi) {
                continue;
            }
            // (this throw of it)
            let hk = pcg(hv + (k / EQE_GENS) * 0x85ebca6bu);
            let hc2 = pcg(hk ^ (u32(i32(cy)) * 0xc2b2ae35u));
            let V = Vf * (0.9 + 0.1 * f32(hc2 & 255u) * (1.0 / 255.0));
            if (a * EQE_G >= 2.0 * V || f32((hc2 >> 8u) & 255u) > 255.0 * (0.3 + 0.7 * rS * rS)) {
                continue;
            }
            // (from within a block of the vent's middle, outward: the low ones wide, the tall jet near upright)
            let dir = vec2<f32>(f32((hc2 >> 16u) & 255u), f32(hc2 >> 24u)) * (2.0 / 255.0) - 1.0;
            let lat = dir * (2.0 - 1.5 * f);
            let C = Bw + vec3<f32>(dir.x * 0.6 + lat.x * a, V * a - fall, dir.y * 0.6 + lat.y * a);
            // (a clump of one to three blocks or parts of one, side by side)
            let big = hk & 3u;
            let hs = select(select(0.25, 0.375, big == 2u), 0.5, big < 2u);
            let cn = 1u + ((hk >> 2u) & 3u) % 3u;
            let rb = hs * select(1.75, 3.8, cn > 1u);
            let tc = dot(C, rd);
            let rr = rb + pad;
            if (dot(C, C) - tc * tc > rr * rr || tc - rr > best || tc + rr < 0.0) {
                continue;
            }
            if (flag) {
                hit.t = 1.0;
                return hit;
            }
            for (var m = 0u; m < cn; m = m + 1u) {
                // (the second beside the first, the third over or under it)
                let ax = (hk >> (4u + 2u * m)) & 3u;
                let sg = 2.0 * hs * select(-1.0, 1.0, ((hk >> (8u + m)) & 1u) == 0u);
                let off = select(vec3<f32>(0.0), select(select(vec3<f32>(sg, 0.0, 0.0), vec3<f32>(0.0, 0.0, sg), (ax & 1u) == 1u), vec3<f32>(0.0, sg, 0.0), m == 2u), m > 0u);
                let h4 = eqe_cube(C + off, rd, inv, hs);
                if (h4.w <= 0.0 || h4.w >= best) {
                    continue;
                }
                best = h4.w;
                hit.t = h4.w;
                hit.n = h4.xyz;
                hit.lp = rd * h4.w - C - off;
                hit.hs = hs;
                // (cooling from the moment it leaves: the big ones slower)
                let cool = 1.0 - saturate(a / ((1.8 + 4.5 * hs) * (0.75 + 0.5 * f32((hk >> 12u) & 255u) * (1.0 / 255.0))));
                hit.heat = cool * sqrt(cool);
                hit.h = hc2 + m;
            }
        }
    }
    return hit;
}
// Where bomb word block b is at s seconds after it was thrown, in the frame.
fn eqe_bomb_at(b: u32, s: f32) -> vec3<f32> {
    let y0 = select(eq_w(b + 3u), 1.0, EQD_STILL_LAND);
    return vec3<f32>(eq_w(b + 1u) + eq_w(b + 4u) * s, y0 + eq_w(b + 6u) * s - 0.5 * EQE_BOMB_G * s * s, eq_w(b + 2u) + eq_w(b + 5u) * s);
}
// How long bomb b is drawn: its flight and a while more, for land that lies lower than its plate's level.
fn eqe_bomb_live(b: u32) -> f32 {
    return eq_w(b + 7u) + 0.7;
}
// Whether a ray comes anywhere near where the bombs fly: over the lake and the land some way either side of it.
fn eqe_bombs_near(x: EqeCtx, rd: vec3<f32>) -> bool {
    if (x.nb == 0u || x.t > EQ_AFTER + 6.0) {
        return false;
    }
    let tb = eqe_box(x.ro, eqe_dir(x, rd), vec3<f32>(x.u.x - 45.0, x.y.x - 4.0, x.v.x - 85.0), vec3<f32>(x.u.y + 45.0, x.y.y + 175.0, x.v.y + 85.0));
    return tb.y > tb.x;
}
// The bombs near a ray (the pixels it stands for `spread` wide a block off): 0 none, one bomb's number and one, or 100
// for more than one. The half-size stage's, for the join.
fn eqe_bomb_mask(x: EqeCtx, rd: vec3<f32>, spread: f32) -> f32 {
    var m = 0.0;
    if (!eqe_bombs_near(x, rd)) {
        return m;
    }
    let rf = eqe_dir(x, rd);
    for (var j = 0u; j < EQE_BOMBS; j = j + 1u) {
        if (j >= x.nb) {
            break;
        }
        let b = EQE + EQE_HEAD + EQE_VENTS * EQE_VENT_W + j * EQE_BOMB_W;
        let s = x.t - eq_w(b);
        // (they are in the order they are thrown: none after this one is in the air yet)
        if (s <= 0.0) {
            break;
        }
        let fly = eq_w(b + 7u);
        if (s > fly + 0.7 + EQE_SPLAT) {
            continue;
        }
        // (round it and its wake, as long as it is fast)
        let M = eqe_bomb_at(b, max(s - 0.15, 0.0)) - x.ro;
        let tc = dot(M, rf);
        let r = 2.4 + 0.17 * (length(vec2<f32>(eq_w(b + 4u), eq_w(b + 5u))) + abs(eq_w(b + 6u) - EQE_BOMB_G * s)) + max(tc, 0.0) * spread;
        var near = s <= fly + 0.7 && tc > -r && dot(M, M) - tc * tc < r * r;
        // (and along the last of its path, where its glow lies on the land once it is down)
        if (!near && s > fly - 0.3) {
            let A = eqe_bomb_at(b, fly - 1.0) - x.ro;
            let u = eqe_bomb_at(b, fly + 0.7) - x.ro - A;
            let bb = dot(u, rf);
            let k = saturate((bb * dot(rf, A) - dot(u, A)) / max(dot(u, u) - bb * bb, 1.0e-4));
            let Q = A + u * k;
            let tq = dot(Q, rf);
            let rq = 2.8 + max(tq, 0.0) * spread;
            near = tq > -rq && dot(Q, Q) - tq * tq < rq * rq;
        }
        if (!near) {
            continue;
        }
        if (m > 0.0) {
            return 100.0;
        }
        m = f32(j + 1u);
    }
    return m;
}
// Bomb j over the picture: its block (the nearest hit kept in `hit`) and its wake's glow (returned, to add).
fn eqe_bomb(x: EqeCtx, j: u32, rd: vec3<f32>, inv: vec3<f32>, tmax: f32, hit: ptr<function, EqeHit>) -> vec3<f32> {
    let b = EQE + EQE_HEAD + EQE_VENTS * EQE_VENT_W + j * EQE_BOMB_W;
    let s = x.t - eq_w(b);
    if (s <= 0.0 || s > eqe_bomb_live(b)) {
        return vec3<f32>(0.0);
    }
    let C = eqe_world(x, eqe_bomb_at(b, s));
    let hs = 0.5 + 0.125 * f32(j & 1u);
    let best = select(tmax, (*hit).t, (*hit).t > 0.0);
    let h4 = eqe_cube(C, rd, inv, hs);
    if (h4.w > 0.0 && h4.w < best) {
        (*hit).t = h4.w;
        (*hit).n = h4.xyz;
        (*hit).lp = rd * h4.w - C;
        (*hit).hs = hs;
        // (a big block: hot all its flight, a crust starting on it as it comes down)
        (*hit).heat = 1.0 - 0.62 * smoothstep(0.3, 1.0, s / max(eq_w(b + 7u), 0.5));
        (*hit).h = pcg(j + 77u);
    }
    // (its wake: the air it has just come through, glowing, a quarter second long and thinning back along it)
    let B = eqe_world(x, eqe_bomb_at(b, max(s - 0.3, 0.0)));
    let u = B - C;
    let a = max(dot(u, u), 1.0e-4);
    let bb = dot(u, rd);
    let k = saturate((bb * dot(rd, C) - dot(u, C)) / max(a - bb * bb, 1.0e-4));
    let Q = C + u * k;
    let tc = dot(Q, rd);
    if (tc <= 0.0 || tc > tmax) {
        return vec3<f32>(0.0);
    }
    let w = 0.4 + 0.5 * k;
    let glow = exp(-(dot(Q, Q) - tc * tc) / (w * w)) * (1.0 - k) * (1.0 - k);
    return vec3<f32>(1.0, 0.42, 0.09) * glow * 0.8;
}
// Everything solid of the eruption over the picture `col0`: the clots (where `clots` says a ray of this pixel may meet
// one) and the bombs, each with its glow on the land where it came down (`mask`: what the half-size stage found near
// this pixel, `eqe_bomb_mask`; 100: every bomb is tried), seen through `thru` of the dust (they stand in the middle
// of it).
fn eqe_solid(col0: vec3<f32>, x: EqeCtx, v: EqView, rd: vec3<f32>, tmax: f32, clots: bool, mask: f32, thru: f32) -> vec3<f32> {
    var hit: EqeHit;
    hit.t = -1.0;
    if (clots) {
        hit = eqe_clots(x, rd, tmax, -1.0);
    }
    var glow = vec3<f32>(0.0);
    var down = 0.0;
    if (mask > 0.5) {
        let inv = 1.0 / select(rd, vec3<f32>(1.0e-6), abs(rd) < vec3<f32>(1.0e-6));
        // (the land under the pixel, on eighths of a block, in the frame: where a bomb's glow lies)
        let cam = frame.camera_position.xyz;
        let p = (floor((v.rel + cam) * 8.0) + 0.5) * 0.125 - cam - x.O;
        let pf = vec3<f32>(dot(p.xz, x.fdir) - x.shift.x, p.y, dot(p.xz, x.perp) - x.shift.y);
        if (mask > 99.5) {
            if (eqe_bombs_near(x, rd)) {
                for (var j = 0u; j < EQE_BOMBS; j = j + 1u) {
                    if (j >= x.nb) {
                        break;
                    }
                    glow = glow + eqe_bomb(x, j, rd, inv, tmax, &hit);
                    down = down + eqe_splat(j, x.t, pf);
                }
            }
        } else {
            let j = u32(mask + 0.5) - 1u;
            glow = glow + eqe_bomb(x, j, rd, inv, tmax, &hit);
            down = eqe_splat(j, x.t, pf);
        }
        down = select(down, 0.0, v.sky);
    }
    // (a bomb's glow on the land lies under all the dust)
    var col = col0 + eqe_hot(saturate(down) * 0.8) * (min(down, 1.0) * 1.2 * x.fade * thru * thru);
    if (hit.t > 0.0) {
        let px_a = frame.view_params.w / frame.resolution.y;
        let fine = saturate(1.6 - hit.t * px_a * 16.0 * 1.4);
        let c4 = eqe_shade(hit, rd, fine);
        // (the game's fog over it)
        let rdist = max(frame.view_params.z, 64.0);
        let c = mix(c4.rgb, srgb_to_linear(frame.fog_color.rgb), smoothstep(0.55 * rdist, 1.05 * rdist, hit.t) * 0.85);
        col = mix(col, c, x.fade * mix(thru, saturate(thru * 5.0), c4.w));
    }
    return col + glow * (x.fade * saturate(thru * 5.0));
}
// The curtain's light on the land and the cliff under the pixel, whose colour is `col`: what it adds. Warm, falling off
// with the distance from the glowing band over the lake's line, as bright along the lake as the fountains there stand.
// (Not by the way each face looks: a face's slope taken from the depth beside the pixel is noise far off.)
fn eqe_light(col: vec3<f32>, x: EqeCtx, v: EqView) -> vec3<f32> {
    if (v.sky) {
        return vec3<f32>(0.0);
    }
    let p = v.rel - x.O;
    let pf = vec3<f32>(dot(p.xz, x.fdir) - x.shift.x, p.y, dot(p.xz, x.perp) - x.shift.y);
    if (pf.z < x.v.x - 110.0 || pf.z > x.v.y + 110.0 || pf.x < x.u.x - 60.0 || pf.x > x.u.y + 60.0 || pf.y < x.y.x - 8.0 || pf.y > x.y.y + 150.0) {
        return vec3<f32>(0.0);
    }
    // (the lake's line and the fountains there)
    let k = f32(x.n - 1u) / max(x.u.y - x.u.x, 1.0);
    let fi = clamp((pf.x - x.u.x) * k, 0.0, f32(x.n) - 1.001);
    let b = EQE + EQE_HEAD + u32(fi) * EQE_VENT_W;
    let mid = mix(eq_w(b + 4u), eq_w(b + EQE_VENT_W + 4u), fract(fi));
    let ton = eqe_ton(b);
    let hh = eq_w(b + 3u);
    let base = x.y.x;
    // (what is thrown now and what is still in the air; wavering a little along the lake)
    let s = 0.5 * (eqe_env(x.t) * smoothstep(0.0, 0.7, x.t - ton) + eqe_env(x.t - 1.3) * smoothstep(0.0, 0.7, x.t - 1.3 - ton));
    let ends = 1.0 - smoothstep(0.0, 40.0, max(x.u.x - pf.x, pf.x - x.u.y));
    let amt = s * ends * (0.9 + 0.1 * sin(pf.x * 0.21 + x.t * 2.3) * sin(pf.x * 0.073 - x.t * 1.1));
    if (amt <= 0.003) {
        return vec3<f32>(0.0);
    }
    // (the nearest of the glowing band over the lake's line to this point)
    let yl = clamp(pf.y, base + 1.0, base + 3.0 + 0.6 * hh * sqrt(s));
    let to = vec3<f32>(0.0, yl - pf.y, mid - pf.z);
    let d = length(to);
    let e = min(amt * 14.0 / pow(1.0 + d * (1.0 / 14.0), 1.5), 4.5);
    if (e < 0.004) {
        return vec3<f32>(0.0);
    }
    // (what it is lit: the picture's own hue there, lifted)
    let hue = col / max(max(col.x, max(col.y, col.z)), 0.03);
    let alb = mix(vec3<f32>(0.3), hue * 0.5, 0.65);
    // (strongest in the dark: by day the sun has most of the say)
    return vec3<f32>(1.0, 0.36, 0.07) * alb * (e * (0.62 - 0.3 * v.day) * x.fade);
}
// Smoke's lumps: value noise with one hash a lattice point, 0 to 1.
fn eqe_h3(i: vec3<i32>) -> f32 {
    return f32(pcg((bitcast<u32>(i.x) * 0x8da6b343u) ^ (bitcast<u32>(i.y) * 0xd8163841u) ^ (bitcast<u32>(i.z) * 0xcb1ab31fu)) >> 8u) * (1.0 / 16777216.0);
}
fn eqe_n3(p: vec3<f32>) -> f32 {
    let fl = floor(p);
    let i = vec3<i32>(fl);
    let f = p - fl;
    let u = f * f * (3.0 - 2.0 * f);
    let a = mix(eqe_h3(i), eqe_h3(i + vec3<i32>(1, 0, 0)), u.x);
    let b = mix(eqe_h3(i + vec3<i32>(0, 1, 0)), eqe_h3(i + vec3<i32>(1, 1, 0)), u.x);
    let c = mix(eqe_h3(i + vec3<i32>(0, 0, 1)), eqe_h3(i + vec3<i32>(1, 0, 1)), u.x);
    let d = mix(eqe_h3(i + vec3<i32>(0, 1, 1)), eqe_h3(i + vec3<i32>(1, 1, 1)), u.x);
    return mix(mix(a, b, u.y), mix(c, d, u.y), u.z);
}
// The soft part along a ray: the smoke as premultiplied colour and transmittance (c), the fountains' glow behind it,
// their light on the dust before them, and the heat's shimmer over the picture there (e.x).
struct EqeSoft {
    c: vec4<f32>,
    e: vec3<f32>,
    halo: vec3<f32>,    // the fountains' light on the dust before them
    glow: vec3<f32>,    // the fountains' own glow, behind the smoke
}
fn eqe_soft(x: EqeCtx, v: EqView, rd: vec3<f32>, tmax: f32, jit: f32, steps: u32) -> EqeSoft {
    var o: EqeSoft;
    o.c = vec4<f32>(0.0, 0.0, 0.0, 1.0);
    o.e = vec3<f32>(0.0);
    o.halo = vec3<f32>(0.0);
    o.glow = vec3<f32>(0.0);
    let t = x.t;
    let rf = eqe_dir(x, rd);
    let hd2 = max(rf.x * rf.x + rf.z * rf.z, 1.0e-8);
    let hd = sqrt(hd2);
    let kk = f32(x.n - 1u) / max(x.u.y - x.u.x, 1.0);
    // ---- the fountains' glow: each a column of spray about its axis, widening as it climbs, white-yellow at its foot
    var glow = vec2<f32>(0.0);
    var halo = 0.0;
    let tb = eqe_box(x.ro, rf, vec3<f32>(x.u.x - 11.0, x.y.x - 6.0, x.v.x - 11.0), vec3<f32>(x.u.y + 11.0, x.y.y + x.hmax * 1.5 + 8.0, x.v.y + 11.0));
    if (min(tb.y, tmax + 16.0) > tb.x) {
        let span = eqe_span(x, rf, tb.x, min(tb.y, tmax + 16.0));
        let cnt = span.y - span.x + 1;
        let env = eqe_env(t - 0.35);
        for (var q = 0; q < i32(EQE_VENTS); q = q + 1) {
            if (q >= cnt) {
                break;
            }
            let i = span.x + q;
            let b = EQE + EQE_HEAD + u32(i) * EQE_VENT_W;
            let du = eq_w(b) - x.ro.x;
            let dv = eq_w(b + 1u) - x.ro.z;
            var tca = (du * rf.x + dv * rf.z) / hd2;
            let d2 = max(du * du + dv * dv - tca * tca * hd2, 0.0);
            if (d2 > 110.0) {
                continue;
            }
            let ton = eqe_ton(b);
            if (t <= ton) {
                continue;
            }
            let H = eq_w(b + 3u);
            if (tca - 16.0 > tmax) {
                continue;
            }
            let hv = eqe_vent_h(x, i);
            // (as high as what it threw a little while ago stands)
            let s = eqe_vent_p(env, t - 0.35, ton, hv, eqe_calve(eq_w(b)));
            let Hc = H * s;
            if (Hc < 0.4) {
                continue;
            }
            let base = eqe_base(b);
            // (a ray down its axis: where it crosses the fountain's lower part)
            if (hd < 0.12) {
                tca = (base + 0.3 * Hc - x.ro.y) / select(rf.y, 1.0e-4, abs(rf.y) < 1.0e-4);
            }
            if (tca <= 0.0) {
                continue;
            }
            let yy = (x.ro.y + rf.y * tca - base) / Hc;
            let occ = saturate((tmax - tca) / 2.0 + 0.5);
            // (its light on the dust and the smoke round it)
            halo = halo + exp(-d2 * (1.0 / 50.0)) * smoothstep(-0.5, 0.1, yy) * (1.0 - smoothstep(0.4, 1.3, yy)) * sqrt(s) * occ * 0.2;
            let w = 1.2 + 2.6 * saturate(yy);
            let prof = smoothstep(-0.1, 0.03, yy) * (1.0 - smoothstep(0.5, 1.05, yy));
            if (prof <= 0.0 || d2 > 60.0) {
                continue;
            }
            // (wavering as it climbs, streaks rushing up it)
            let hy = yy * Hc;
            let side = sign(du * rf.z - dv * rf.x) * sqrt(d2) + (fvnoise(vec2<f32>(f32(i) * 3.3, hy * 0.22 - t * 2.6)) - 0.5) * 4.5 * saturate(yy * 1.6);
            let st = fvnoise(vec2<f32>(f32(i) * 7.1 + side * 0.9, hy * 0.42 - t * 7.0));
            // (and the spatter thick about its foot)
            let foot = 0.8 * exp(-side * side * (1.0 / 14.0)) * (1.0 - smoothstep(0.0, 0.3, yy)) * smoothstep(-0.1, 0.0, yy);
            let a = 1.0 - exp(-(exp(-side * side / (w * w)) * prof + foot) * (0.3 + 0.7 * sqrt(s)) * min(w / max(hd, 0.3), 5.0) * 0.42 * (0.45 + 1.1 * st));
            // (how much of it, and how much of that is the hot foot)
            glow = glow + vec2<f32>(1.0, 1.0 - smoothstep(0.0, 0.8, yy)) * (a * occ);
        }
    }
    // ---- the smoke over the curtain, and the heat's shimmer ---------------------------------------------------------
    let age0 = t - EQE_ON - 0.5;
    var sc = vec3<f32>(0.0);
    var tr = 1.0;
    var haze = 0.0;
    if (age0 > 0.0) {
        // (the dust's wind, in the frame: u, v a second)
        let wa = 6.2831853 * eq_u(eq_h(x.seed, 300u, 1u));
        let wd = vec2<f32>(cos(wa), sin(wa)) * 2.2;
        let wind = vec2<f32>(dot(wd, x.fdir), dot(wd, x.perp));
        let top = min(EQE_RISE * age0, 165.0) + 12.0;
        let W = 18.0 + 0.24 * top;
        let sb = eqe_box(x.ro, rf, vec3<f32>(x.u.x - 16.0, x.y.x + 1.0, x.v.x - W), vec3<f32>(x.u.y + 16.0, x.y.y + top, x.v.y + W));
        let s1 = min(sb.y, tmax);
        if (s1 > sb.x) {
            // (the smoke stands as a wall over the lake's line, leaning with the wind as it climbs: the samples are
            // spent where the ray crosses that wall, not on the air either side of it)
            let lean = wind.y * 1.6 / EQE_RISE;
            let slope = rf.z - lean * rf.y;
            var a0 = sb.x;
            var a1 = s1;
            if (abs(slope) > 0.05) {
                var tc = (0.5 * (x.v.x + x.v.y) - x.ro.z) / slope;
                for (var k = 0; k < 2; k = k + 1) {
                    let Pc = x.ro + rf * tc;
                    let fc = clamp((Pc.x - x.u.x) * kk, 0.0, f32(x.n) - 1.001);
                    let bc = EQE + EQE_HEAD + u32(fc) * EQE_VENT_W;
                    let midc = mix(eq_w(bc + 4u), eq_w(bc + EQE_VENT_W + 4u), fract(fc));
                    tc = tc - (Pc.z - midc - lean * (Pc.y - x.y.x)) / slope;
                }
                let hw = (1.8 * (5.5 + 0.16 * clamp(x.ro.y + rf.y * tc - x.y.x, 0.0, top)) + 5.0) / abs(slope);
                a0 = max(a0, tc - hw);
                a1 = min(a1, tc + hw);
            }
            if (a1 > a0) {
                // (more of them where the ray runs along the wall a long way)
                let nst = clamp(u32(ceil((a1 - a0) * (1.0 / 16.0))), steps, 2u * EQE_STEPS);
                let dt = (a1 - a0) / f32(nst);
                let sy = frame.sun.y;
                let sunc = mix(vec3<f32>(1.0, 0.5, 0.25), vec3<f32>(1.0, 0.95, 0.86), smoothstep(0.0, 0.45, sy)) * 1.3 * smoothstep(-0.06, 0.12, sy);
                let amb = srgb_to_linear(frame.sky_color.rgb) * 0.4 + vec3<f32>(0.02);
                let gone = 1.0 - smoothstep(EQE_DEAD - 0.2, EQE_END - 0.2, t);
                let env0 = eqe_env(t);
                let glows = sqrt(max(env0, eqe_env(t - 1.0)));
                // (it gathers over the fountains, not about them)
                let foot = 0.26 * x.hmax;
                for (var i = 0u; i < 2u * EQE_STEPS; i = i + 1u) {
                    if (i >= nst) {
                        break;
                    }
                    let ts = a0 + (f32(i) + jit) * dt;
                    let P = x.ro + rf * ts;
                    let fi = clamp((P.x - x.u.x) * kk, 0.0, f32(x.n) - 1.001);
                    let b = EQE + EQE_HEAD + u32(fi) * EQE_VENT_W;
                    let fr = fract(fi);
                    let ton = mix(eqe_ton(b), eqe_ton(b + EQE_VENT_W), fr);
                    let h = P.y - x.y.x;
                    // (this height of it left the lake at te)
                    let te = t - h / EQE_RISE;
                    if (h < 0.0 || te <= ton + 0.3) {
                        continue;
                    }
                    let ends = 1.0 - smoothstep(0.0, 14.0, max(x.u.x - P.x, P.x - x.u.y));
                    let dv = P.z - mix(eq_w(b + 4u), eq_w(b + EQE_VENT_W + 4u), fr) - lean * h;
                    // (the shimmer: low over the fountains, while they stand)
                    haze = haze + ends * env0 * exp(-dv * dv * (1.0 / 90.0)) * (1.0 - smoothstep(14.0, 60.0, h)) * dt * 0.03;
                    let w = 5.5 + 0.16 * h;
                    let shape = sqrt(eqe_env(te)) * smoothstep(ton + 0.3, ton + 1.4, te) * ends * exp(-dv * dv / (w * w)) * smoothstep(foot, foot + 14.0, h);
                    if (shape < 0.02) {
                        continue;
                    }
                    // (lumps that rise with it, boiling slowly)
                    let n = eqe_n3(vec3<f32>(P.x - wind.x * t, P.y - EQE_RISE * t, P.z - wind.y * t) * vec3<f32>(1.0 / 12.0, 1.0 / 9.0, 1.0 / 12.0) + vec3<f32>(0.0, 0.0, 0.06 * t));
                    let dens = shape * saturate((n - 0.5 + 0.3 * shape) * 2.4) * gone;
                    if (dens <= 1.0e-3) {
                        continue;
                    }
                    let a = 1.0 - exp(-dens * 0.07 * dt);
                    // (dark, its tops and its fuller lumps lit by the day, its underside by the fountains)
                    let lit = saturate(n * 1.7 - 0.55) * saturate(0.3 + h / 45.0);
                    let under = vec3<f32>(1.0, 0.36, 0.07) * 3.0 * exp(-max(h - foot, 0.0) * (1.0 / 18.0)) * glows;
                    let lc = vec3<f32>(0.1, 0.092, 0.09) * (amb * 0.9 + sunc * lit * 0.8 + under);
                    sc = sc + tr * a * lc;
                    tr = tr * (1.0 - a);
                    if (tr < 0.03) {
                        break;
                    }
                }
            }
        }
    }
    // (the smoke in front of the glow: it stands over the fountains)
    let rdist = max(frame.view_params.z, 64.0);
    let far = 1.0 - 0.8 * smoothstep(0.55 * rdist, 1.05 * rdist, max(tb.x, 0.0));
    // (never white however many fountains stand behind one another: by how much of it there is, from a dull red where
    // it is thin to the lava's own yellow at its thickest foot)
    let gi = 1.0 - exp(-glow.x * 1.1);
    o.glow = eqe_hot(0.22 + 0.5 * gi + 0.28 * gi * glow.y / max(glow.x, 1.0e-3)) * (gi * far * tr * x.fade);
    o.c = vec4<f32>(sc * x.fade, mix(1.0, tr, x.fade));
    o.e.x = min(haze, 1.0) * x.fade;
    o.halo = vec3<f32>(1.0, 0.3, 0.045) * ((1.0 - exp(-halo)) * far * x.fade);
    return o;
}
// Bomb j's glow where it came down, on the land point pf (in the frame): as bright as it passed near, dying over
// EQE_SPLAT.
fn eqe_splat(j: u32, t: f32, pf: vec3<f32>) -> f32 {
    let b = EQE + EQE_HEAD + EQE_VENTS * EQE_VENT_W + j * EQE_BOMB_W;
    let s = t - eq_w(b);
    let fly = eq_w(b + 7u);
    if (s < fly - 1.0 || s > fly + 0.7 + EQE_SPLAT) {
        return 0.0;
    }
    // (when it was nearest over this point, level)
    let vel = vec2<f32>(eq_w(b + 4u), eq_w(b + 5u));
    let sh = clamp(dot(pf.xz - vec2<f32>(eq_w(b + 1u), eq_w(b + 2u)), vel) / max(dot(vel, vel), 1.0e-3), fly - 1.0, min(s, fly + 0.7));
    let dd = eqe_bomb_at(b, sh) - pf;
    let d2 = dot(dd, dd);
    if (d2 > 3.2) {
        return 0.0;
    }
    let age = s - sh;
    return (1.0 - d2 * (1.0 / 3.2)) * exp(-age * 2.4) * (1.0 - smoothstep(0.6 * EQE_SPLAT, EQE_SPLAT, age));
}
// The dust (premultiplied colour and transmittance) with the eruption's soft part in the middle of it: the fountains
// stand in the dust the fault throws up, half of it before them and half behind, and light what is before them.
// `land`: what the eruption adds on the land itself under the pixel (its light, a bomb's glow), behind all of it.
fn eqe_amid(dust: vec4<f32>, soft: EqeSoft, land: vec3<f32>) -> vec4<f32> {
    let ah = sqrt(saturate(dust.a));
    let half = dust.rgb / (1.0 + ah);
    // (what glows is far brighter than the dust is: it shows through all but the thickest of it)
    let g = soft.glow * saturate(ah * 5.0);
    let gl = saturate(max(g.x, g.y));
    return vec4<f32>(half * (1.0 - 0.65 * gl) + soft.halo * (0.7 * (1.0 - ah)) + g + ah * (soft.c.rgb + soft.c.a * (half + ah * land)), dust.a * soft.c.a * (1.0 - 0.8 * gl));
}
// The heat's shimmer: the picture read a little off where it is, by `amt`.
fn eqe_shimmer(uv: vec2<f32>, amt: f32, t: f32) -> vec2<f32> {
    if (amt <= 0.004) {
        return uv;
    }
    let asp = frame.resolution.x / frame.resolution.y;
    let q = uv * vec2<f32>(asp, 1.0) * 85.0;
    let n = vec2<f32>(fvnoise(q + vec2<f32>(0.0, t * 5.0)), fvnoise(q + vec2<f32>(37.0, t * 5.0 + 11.0))) - 0.5;
    return uv + vec2<f32>(n.x / asp, n.y) * (amt * 0.0045);
}
// ==== [end eq erupt] ==================================================================================================
fn eq_out(in: StageIn, col: vec3<f32>) -> vec4<f32> {
    return vec4<f32>(linear_to_srgb(max(col, vec3<f32>(0.0))), 1.0);
}
@fragment
fn fs_main(in0: StageIn) -> @location(0) vec4<f32> {
    let in = eq_jolt(in0);
    if (eq_idle()) {
        return textureSampleLevel(scene_color, linear_sampler, in.uv, 0.0);
    }
    let v = eq_view(in, 0u);
    let len0 = select(length(v.rel), 1.0e9, v.sky);
    let rd = normalize(v.rel);
    // (the eruption's soft part at full size, the picture read through its heat)
    let x = eqe_ctx(v);
    var soft: EqeSoft;
    var uv = in.uv;
    if (x.on) {
        soft = eqe_soft(x, v, rd, len0, ign(in.position.xy), 2u * EQE_STEPS);
        uv = eqe_shimmer(in.uv, soft.e.x, x.t);
    }
    var col = eq_falls(eq_crack(srgb_to_linear(textureSampleLevel(scene_color, linear_sampler, uv, 0.0).rgb), v), rd, len0, v.t, v.O, in.position.xy);
    // (the dust in the air at full size: shaders/earthquake_dust.wgsl)
    let dust = eqd_march(v, rd, len0, ign(in.position.xy));
    if (x.on) {
        col = eqd_over(col, eqe_amid(dust, soft, eqe_light(col, x, v)));
        return eq_out(in, eqe_solid(col, x, v, rd, len0, true, 100.0, sqrt(dust.a)));
    }
    return eq_out(in, eqd_over(col, dust));
}

// [half stage]
// QUALITY FAST (mod/src/lib.rs keeps this only then): on a game with mod passes' half-size stage, the soft part (the
// dust) is drawn at half the width and height by fs_half and laid over the full-size picture by fs_join; a game
// without it compiles these too and draws fs_main alone, at full size.
@group(0) @binding(6) var half_picture: texture_2d<f32>;
@group(0) @binding(7) var half_extra: texture_2d<f32>;

struct EqHalf {
    @location(0) c: vec4<f32>,
    @location(1) e: vec4<f32>,
}
@fragment
fn fs_half(in: StageIn) -> EqHalf {
    if (eq_idle()) {
        return EqHalf(vec4<f32>(0.0, 0.0, 0.0, 1.0), vec4<f32>(1.0e9, 0.0, 0.0, 0.0));
    }
    // (the dust in the air at half size, marched to alternately the nearest and the farthest depth of its two by two:
    // shaders/earthquake_dust.wgsl); beside it how far its ray went, for the join
    let v = eq_view(in, 1u);
    let len = select(length(v.rel), 1.0e9, v.sky);
    // (each of a two by two of its pixels marches a quarter of a stride on from the last: the join lays every pixel of
    // the picture over a whole two by two of them, so the four phases are one ray sampled four times as finely and no
    // grain is left to show)
    let hq = vec2<i32>(floor(in.position.xy));
    let phase = f32(((hq.x & 1) * 2) ^ ((hq.y & 1) * 3));
    // (and each two by two starts its own way into the stride, so what the four still miss is a soft grain, not bands)
    let jit = (phase + ign(vec2<f32>(hq >> vec2<u32>(1u)))) * 0.25;
    let rd = normalize(v.rel);
    let dust = eqd_march(v, rd, len, jit);
    // (the eruption's soft part under the dust; beside the ray's length the heat's shimmer and the bombs near the ray)
    let x = eqe_ctx(v);
    if (x.on) {
        // (its smoke's few samples a ray nearly at the same places for every pixel, moved only a little from one to the
        // next: over far land seen low the join takes one of this stage's pixels alone, and samples a quarter stride
        // apart from pixel to pixel showed there as dots; with none moved at all the samples' own layers show)
        let soft = eqe_soft(x, v, rd, len, 0.5 + 0.4 * (ign(vec2<f32>(hq)) - 0.5), EQE_STEPS);
        // (where the join is to try the solid part, whatever land is in front: the bombs near a ray of these pixels,
        // and 128 where a clot comes near one. Said for every pixel of this stage: saying it for fewer saves the card
        // nothing, the pixels it works on side by side all wait for the slowest)
        let wide = 2.0 * frame.view_params.w / frame.resolution.y;
        let m = eqe_bomb_mask(x, rd, wide) + select(0.0, 128.0, eqe_clots(x, rd, 1.0e9, wide).t > 0.0);
        // (the curtain's light on the land under these pixels, by the picture's own colour there)
        let under = srgb_to_linear(textureSampleLevel(scene_color, linear_sampler, (vec2<f32>(hq) * 2.0 + 1.0) * frame.resolution.zw, 0.0).rgb);
        return EqHalf(eqe_amid(dust, soft, eqe_light(under, x, v)), vec4<f32>(min(len, 6.0e4), soft.e.x, m, dust.a));
    }
    return EqHalf(dust, vec4<f32>(min(len, 6.0e4), 0.0, 0.0, 0.0));
}
// The half-size stage at this pixel (whose ray goes `len` blocks): the nine of its pixels round it, each weighed by how
// much of a box two of them wide round this pixel it covers (always a whole two by two: the march's four phases in
// equal shares, so they never show as a stipple) and by how near the depth it was marched to is to this pixel's, so
// across the edge of a cliff or against the sky only those on this pixel's side count; if none is, the nearest in
// depth of them.
fn eq_up(pos: vec2<f32>, len: f32) -> vec4<f32> {
    let hs = vec2<i32>(textureDimensions(half_picture));
    let h = floor(pos) * 0.5 - 0.25;
    let i0 = vec2<i32>(floor(h + 0.5));
    let lp = min(len, 6.0e4);
    var acc = vec4<f32>(0.0);
    var sw = 0.0;
    var near_dz = 1.0e9;
    var near_c = vec4<f32>(0.0, 0.0, 0.0, 1.0);
    for (var k = 0; k < 9; k = k + 1) {
        let o = vec2<i32>(k % 3, k / 3) - vec2<i32>(1);
        let q = clamp(i0 + o, vec2<i32>(0), hs - vec2<i32>(1));
        let c = textureLoad(half_picture, q, 0);
        let e = textureLoad(half_extra, q, 0);
        let dq = h - vec2<f32>(i0);
        let bw = select(0.5 + f32(o.x) * dq.x, 1.0, o.x == 0) * select(0.5 + f32(o.y) * dq.y, 1.0, o.y == 0);
        let dz = abs(e.x - lp) / max(lp, 1.0);
        let w = bw * exp(-dz * 24.0);
        acc = acc + c * w;
        sw = sw + w;
        if (dz < near_dz) {
            near_dz = dz;
            near_c = c;
        }
    }
    if (sw < 1.0e-3) {
        return near_c;
    }
    return acc / sw;
}
@fragment
fn fs_join(in0: StageIn) -> @location(0) vec4<f32> {
    let in = eq_jolt(in0);
    if (eq_idle()) {
        return textureSampleLevel(scene_color, linear_sampler, in.uv, 0.0);
    }
    let d = depth_at(in.uv);
    let rel = world_offset(in.uv, select(d, 0.5, is_sky(d)));
    let len0 = select(length(rel), 1.0e9, is_sky(d));
    var v: EqView;
    v.t = eq_clock();
    v.sky = is_sky(d);
    v.rel = rel;
    v.O = eq_origin();
    v.day = saturate(frame.sun.y * 2.5 + 0.35);
    // (the eruption: the picture read through its heat; its clots and bombs only where the half-size stage found that a
    // ray near this pixel may meet one, so nothing of it is worked out for the rest of the picture)
    let t = eq_clock();
    let erupts = t >= EQE_ON && t < EQE_END && eq_w(EQE) > 0.5;
    var uv = in.uv;
    var near = 0.0;
    var thru = 1.0;
    if (erupts) {
        let hs = vec2<i32>(textureDimensions(half_extra));
        near = textureLoad(half_extra, clamp(vec2<i32>(floor(in.position.xy * 0.5)), vec2<i32>(0), hs - vec2<i32>(1)), 0).z;
        let e = textureSampleLevel(half_extra, linear_sampler, in.uv, 0.0);
        thru = sqrt(saturate(e.w));
        uv = eqe_shimmer(in.uv, e.y, t);
    }
    var col = eq_falls(eq_crack(srgb_to_linear(textureSampleLevel(scene_color, linear_sampler, uv, 0.0).rgb), v), normalize(rel), len0, v.t, v.O, in.position.xy);
    let dust = eq_up(in.position.xy, len0);
    if (near > 0.5) {
        let x = eqe_ctx(v);
        if (x.on) {
            let clots = near > 127.5;
            return eq_out(in, eqe_solid(eqd_over(col, dust), x, v, normalize(rel), len0, clots, near - select(0.0, 128.0, clots), thru));
        }
    }
    return eq_out(in, eqd_over(col, dust));
}
// [end half stage]
// ==== [end eq stages] =================================================================================================
