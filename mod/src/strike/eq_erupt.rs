//! The Earthquake's fissure eruption: a curtain of lava fountains along the main fault's lake from `EQE_ON`, lit out
//! from the target both ways at `EQE_V` blocks a second, down to spatter by `EQE_SPATTER`, a surge at the aftershock
//! (`EQ_AFTER`), dead and gone by `EQE_END`. The pass draws all of it (shaders/earthquake.wgsl's `[eq erupt]`); this
//! file gives it its words and sets the bombs' blocks down.
//!
//! Its words, from word `EQE` of the table (`eqe_extend`), in the fault's own level frame at rest (u along the fault
//! from the target, v across it, the land's bending in them: `EqPlates::world_of`): a head of `EQE_HEAD` words (1 once
//! in, the vents' count, the bombs' count, the lowest and the highest v of any vent, the lowest and the highest base,
//! the tallest fountain), then `EQE_VENT_W` words a vent (u, v, its base over the target's land, its fountain's height,
//! the lake's middle there (v), the fault's own coordinate along it: when it lights), then from `EQE + EQE_HEAD +
//! EQE_VENTS * EQE_VENT_W` `EQE_BOMB_W` words a bomb (when it is thrown, where from (u, v, y), how fast (u, v, y a
//! second), how long it flies to the land's level where it comes down), every bomb's words there whether thrown or
//! not, then from `EQE_CALVE` `EQE_CALVE_W` words for each of the `EQE_CALVES` blocks of the low side that go into the
//! lake (strike/eq_trees.rs's `EqBay`; `eqe_calve_words`, written once the land's work knows them: its middle along
//! the lake (u), half its length, when it begins to go, when its last piece gives way; none: zeros). The vents
//! before a block are held down while it gives way, so it is seen going, and burst as it goes under
//! (`eqe_calve_p`). Keep the layout and the beats in step with the pass (`eqe_in_step`).
//!
//! The vents stand on the lake as it lies at rest: the lake's two halves have parted with their plates by the climax's
//! thrust (the plates are within a block or two of rest from `EQE_ON`), so nothing here moves. With the terrain left
//! alone there is no lake and no eruption (nor its sounds: strike/eq_sounds.rs).
//!
//! The bombs fly in the pass, never as entities: the game draws an entity through the world warp, moved with the plate
//! under where it really is, and the real land under the hold is not where the picture has it, so a real falling block
//! would be seen tens of blocks from its path. Each bomb's block (magma, blackstone, basalt) is set down on the land
//! where it came down as the real land is swapped in (`EQ_REST`), on the surface as it is then, never by a player.
// (the beats the pass keeps are held to it by the tests: `eqe_in_step`)
#![cfg_attr(not(test), allow(dead_code))]
use super::earthquake::{EQ_AFTER, EQ_REST, EqPlates, eq_h};
use super::{Act, Plan};

/// Where the eruption's words start: past the waterfalls' (strike/eq_land.rs: EQ_WF + 8 + 64 x 16 = 5640).
pub(crate) const EQE: usize = 8192;
pub(crate) const EQE_HEAD: usize = 16;
pub(crate) const EQE_VENTS: usize = 64;
pub(crate) const EQE_VENT_W: usize = 6;
pub(crate) const EQE_BOMBS: usize = 64;
pub(crate) const EQE_BOMB_W: usize = 8;
/// Where the blocks' words start, how many blocks, how many words each.
pub(crate) const EQE_CALVE: usize = EQE + EQE_HEAD + EQE_VENTS * EQE_VENT_W + EQE_BOMBS * EQE_BOMB_W;
pub(crate) const EQE_CALVES: usize = 4;
pub(crate) const EQE_CALVE_W: usize = 4;
/// A block's vents: held down to `EQE_CALVE_LOW` of the eruption's strength from `EQE_CALVE_PRE` before it begins to
/// go, bursting from `EQE_CALVE_IN` after it began (its first pieces half under) until `EQE_CALVE_UNDER` after its
/// last piece gave way, then back over `EQE_CALVE_FADE`; the vents within `EQE_CALVE_EDGE` past its ends join in less
/// and less. A burst is as strong as the aftershock's surge and no stronger, and dies with the surge: a clot it
/// throws is down as soon as one of the surge's would be.
const EQE_CALVE_LOW: f32 = 0.15;
const EQE_CALVE_PRE: f32 = 0.5;
const EQE_CALVE_IN: f32 = 1.5;
const EQE_CALVE_UNDER: f32 = 2.3;
const EQE_CALVE_FADE: f32 = 0.7;
const EQE_CALVE_EDGE: f32 = 5.0;
/// The curtain lights at the target, and runs out along the lake this fast.
pub(crate) const EQE_ON: f32 = 18.9;
pub(crate) const EQE_V: f32 = 60.0;
/// Full until here, down to spatter (`EQE_LOW`) by `EQE_SPATTER`.
const EQE_FULL: f32 = 22.0;
pub(crate) const EQE_SPATTER: f32 = 24.0;
const EQE_LOW: f32 = 0.14;
/// The aftershock's surge: up to this over `EQE_SURGE_UP`, held to `EQE_SURGE_HOLD` after it, back down by
/// `EQE_SURGE_DOWN` after it.
const EQE_SURGE: f32 = 0.7;
const EQE_SURGE_UP: f32 = 0.4;
const EQE_SURGE_HOLD: f32 = 1.1;
const EQE_SURGE_DOWN: f32 = 1.9;
/// The vents die from here to here; the pass draws nothing of the eruption from `EQE_END`.
const EQE_DIE: f32 = 27.6;
const EQE_DEAD: f32 = 28.8;
pub(crate) const EQE_END: f32 = 30.5;
/// A clot's fall, blocks a second a second, and a bomb's.
const EQE_G: f32 = 45.0;
const EQE_BOMB_G: f32 = 26.0;
/// The fountains' heights over the lake, blocks: the tallest near the target. The lake lies some 25 blocks under the
/// low side's lip and the fountains must stand over it to be seen from the land: this is the most a vent throws at
/// its hardest, and most of its clots go about six tenths as high (the pass's slots and the vent's pulse), so a tall
/// fountain's body stands some 30 over the lip and its highest clots twice that.
const H_MIN: f32 = 55.0;
const H_MAX: f32 = 90.0;
/// How far apart the vents stand along the lake, about.
const SPACING: f32 = 5.3;
/// Bombs thrown in the curtain and in the surge, at most (the pass looks at every one in the air for every pixel of
/// its half-size stage: each costs).
const BOMBS_CURTAIN: usize = 22;
const BOMBS_SURGE: usize = 8;
/// No bomb comes down this near where the player stood as it fired, blocks; and none of their blocks is set down
/// within `CLEAR` of a player then.
const KEEP_OFF: f64 = 9.0;
const CLEAR: i32 = 6;
/// How long a bomb's glow on the land takes to die where it came down (the pass's EQE_SPLAT), and a little. (The pass
/// draws a bomb for 0.7 s past its flight, for land lower than its plate's level.)
const GLOW: f32 = 1.3;
/// Blocks set down a tick.
const PER_TICK: usize = 10;

fn unit(h: u32) -> f32 {
    (h >> 8) as f32 / 16_777_216.0
}
fn smooth(a: f32, b: f32, x: f32) -> f32 {
    let u = ((x - a) / (b - a)).clamp(0.0, 1.0);
    u * u * (3.0 - 2.0 * u)
}

/// How hard the fissure erupts at strike second t, 0 to 1, the lighting along the lake aside (the pass's `eqe_env`).
pub(crate) fn eqe_env(t: f32) -> f32 {
    if !(EQE_ON..EQE_DEAD).contains(&t) {
        return 0.0;
    }
    let base = 1.0 + (EQE_LOW - 1.0) * smooth(EQE_FULL, EQE_SPATTER, t);
    let s = smooth(EQ_AFTER, EQ_AFTER + EQE_SURGE_UP, t) * (1.0 - smooth(EQ_AFTER + EQE_SURGE_HOLD, EQ_AFTER + EQE_SURGE_DOWN, t));
    (base + (EQE_SURGE - base) * s) * (1.0 - smooth(EQE_DIE, EQE_DEAD, t))
}
/// How hard a vent throws at t where a block of the low side goes into the lake before it: the eruption's strength
/// `env` held down, then the burst (the pass's `eqe_calve_p`). `w`: how much the vent is the block's (1 before it, less
/// past its ends), `t0` when the block begins to go, `t1` when its last piece gives way.
pub(crate) fn eqe_calve_p(env: f32, t: f32, w: f32, t0: f32, t1: f32) -> f32 {
    if w <= 0.0 || t1 <= 0.0 {
        return env;
    }
    let lull = smooth(t0 - EQE_CALVE_PRE, t0, t) * (1.0 - smooth(t0 + EQE_CALVE_IN - 0.2, t0 + EQE_CALVE_IN + 0.1, t));
    let burst = smooth(t0 + EQE_CALVE_IN - 0.1, t0 + EQE_CALVE_IN + 0.15, t) * (1.0 - smooth(t1 + EQE_CALVE_UNDER, t1 + EQE_CALVE_UNDER + EQE_CALVE_FADE, t));
    let cap = EQE_SURGE * (1.0 - smooth(EQ_AFTER + EQE_SURGE_HOLD, EQ_AFTER + EQE_SURGE_DOWN, t));
    (env * (1.0 - (1.0 - EQE_CALVE_LOW) * w * lull)).max(w * burst * cap)
}
/// The blocks' words for the pass (`EQE_CALVE` on): each block of the low side's middle along the lake and half its
/// length in the fault's level frame at rest (as the vents': where its plate has carried it), when it begins to go
/// and when its last piece gives way.
pub(crate) fn eqe_calve_words(pl: &EqPlates, slabs: &[super::eq_trees::EqSlab]) -> Vec<u32> {
    let mut out = vec![0.0f32; EQE_CALVES * EQE_CALVE_W];
    for (k, s) in slabs.iter().filter(|s| s.is_bay()).take(EQE_CALVES).enumerate() {
        crate::meter::spend(2_000);
        let o = framed(pl, pl.offset(s.plate));
        let u = |x: i32, z: i32| (x - pl.block[0]) as f32 * pl.fdir[0] + (z - pl.block[2]) as f32 * pl.fdir[1] - pl.shift[0] as f32 + o[0];
        let us = [u(s.lo[0], s.lo[1]), u(s.hi[0] + 1, s.lo[1]), u(s.lo[0], s.hi[1] + 1), u(s.hi[0] + 1, s.hi[1] + 1)];
        let (lo, hi) = (us.iter().copied().fold(f32::MAX, f32::min), us.iter().copied().fold(f32::MIN, f32::max));
        out[k * EQE_CALVE_W..(k + 1) * EQE_CALVE_W].copy_from_slice(&[0.5 * (lo + hi), 0.5 * (hi - lo), s.t0, s.last().0]);
    }
    out.iter().map(|v| v.to_bits()).collect()
}
/// How long a clot thrown `h` high at most, at strength `s`, is in the air (the pass's clots: up at the speed that
/// reaches s x h, down again to the lake).
fn clot_flight(h: f32, s: f32) -> f32 {
    2.0 * (2.0 * h * s / EQE_G).sqrt()
}

/// A vent, in the fault's level frame at rest.
#[derive(Clone, Copy, Debug)]
pub(crate) struct Vent {
    pub u: f32,
    pub v: f32,
    /// Its base over the target's land (the lake's surface).
    pub y: f32,
    /// How high its fountain throws at most.
    pub h: f32,
    /// The lake's middle here (v), and half its width.
    pub mid: f32,
    pub half: f32,
    /// The fault's own coordinate along it (bent): the curtain reaches it at EQE_ON + |ub| / EQE_V.
    pub ub: f32,
}
/// A bomb: thrown at `t0` from (u, v, y) at `vel` (u, v, y a second), `fly` seconds to where it comes down.
#[derive(Clone, Copy, Debug)]
pub(crate) struct Bomb {
    pub t0: f32,
    pub from: [f32; 3],
    pub vel: [f32; 3],
    pub fly: f32,
    /// Where it comes down (u, v), and which block it leaves.
    pub to: [f32; 2],
    pub block: &'static str,
}

/// The level point (from the target block's corner) of fault frame point (u, v), the bending left out.
fn level(pl: &EqPlates, u: f32, v: f32) -> [f32; 2] {
    let (a, b) = (u + pl.shift[0] as f32, v + pl.shift[1] as f32);
    [a * pl.fdir[0] - b * pl.fdir[1], a * pl.fdir[1] + b * pl.fdir[0]]
}
/// A level offset (x, z) in the fault's frame (along, across).
fn framed(pl: &EqPlates, o: [i32; 3]) -> [f32; 2] {
    let (x, z) = (o[0] as f32, o[2] as f32);
    [x * pl.fdir[0] + z * pl.fdir[1], -x * pl.fdir[1] + z * pl.fdir[0]]
}

/// The vents along the lake, in order along the fault: none where there is no lake.
pub(crate) fn eqe_vents(pl: &EqPlates) -> Vec<Vent> {
    let Some(lake) = pl.lake().map(|l| l as f32 + 0.9 - (pl.block[1] + 1) as f32) else { return Vec::new() };
    let (_, end) = pl.fault();
    let n = ((2.0 * end / SPACING).round() as usize).clamp(8, EQE_VENTS);
    let step = 2.0 * end * 0.96 / (n - 1) as f32;
    let mut out = Vec::with_capacity(n);
    for i in 0..n {
        let us = -0.96 * end + step * i as f32;
        // (the fault's own line here: where the bent point's v is none; the bending's slope is under a half)
        let mut vs = 0.0f32;
        let mut w = [us, 0.0];
        for _ in 0..8 {
            w = pl.fault_uv(level(pl, us, vs));
            vs -= w[1];
        }
        let ub = w[0];
        let hw = pl.main_half(ub);
        // (the plates either side of it, and how far each has gone at rest)
        let side = |sign: f32| {
            let p = level(pl, us, vs + sign * (hw + 4.0));
            pl.plate_of(p[0], p[1]).map_or([0; 3], |k| pl.offset(k))
        };
        let (up, dn) = (side(1.0), side(-1.0));
        let (fu, fd) = (framed(pl, up), framed(pl, dn));
        let h = |salt: u32| unit(eq_h(pl.seed, 0xe7a0 + i as u32, salt));
        // (how far across the lake it stands, from its low edge (0) to its high edge (1))
        let lam = 0.14 + 0.72 * h(1);
        let (lo, hi) = (vs - hw + fd[1], vs + hw + fu[1]);
        let taper = 1.0 - 0.55 * (ub.abs() / end).min(1.0).powf(1.3);
        let r = h(2);
        out.push(Vent {
            u: us + fd[0] + (fu[0] - fd[0]) * lam + (h(3) - 0.5) * 0.5 * step,
            v: lo + (hi - lo) * lam,
            y: lake,
            h: (H_MIN + (H_MAX - H_MIN) * taper * (0.4 + 0.6 * r)).clamp(H_MIN, H_MAX),
            mid: 0.5 * (lo + hi),
            half: 0.5 * (hi - lo),
            ub,
        });
    }
    // (the two sides slip opposite ways along the fault, so a vent near one edge may pass its neighbour near the other)
    out.sort_by(|a, b| a.u.total_cmp(&b.u));
    out
}

/// The bombs: thrown from the stronger vents onto the land either side while the curtain stands and in the surge, none
/// to come down near where the player stood as it fired.
pub(crate) fn eqe_bombs(pl: &EqPlates, vents: &[Vent], me: [f64; 3]) -> Vec<Bomb> {
    let mut out = Vec::new();
    if vents.is_empty() {
        return out;
    }
    let (_, end) = pl.fault();
    for k in 0..BOMBS_CURTAIN + BOMBS_SURGE {
        let h = |salt: u32| unit(eq_h(pl.seed, 0xb0b0 + k as u32, salt));
        let surge = k >= BOMBS_CURTAIN;
        // (from the inner three quarters of the lake, the nearer the target the likelier)
        let pick = ((0.5 + (h(1) - 0.5) * (0.35 + 0.4 * h(2))) * vents.len() as f32) as usize;
        let ve = vents[pick.min(vents.len() - 1)];
        if ve.ub.abs() > 0.85 * end {
            continue;
        }
        // (the surge's all onto the low side: the cliff is too high for them to be down in time)
        let high = !surge && h(3) < 0.32;
        let out_by = if high { 6.0 + 34.0 * h(4) } else { 8.0 + 52.0 * h(4) * h(4).sqrt() };
        let to = [ve.u + (h(5) - 0.5) * 50.0, ve.mid + if high { ve.half + out_by } else { -ve.half - out_by }];
        // (the land's level where it comes down: its plate's, at rest; the land's own relief is not known here)
        let rest = level(pl, to[0], to[1]);
        let side = pl.plate_of(rest[0], rest[1]);
        let off = side.map_or([0; 3], |i| pl.offset(i));
        let home = pl.plate_of(rest[0] - off[0] as f32, rest[1] - off[2] as f32);
        let Some(land) = home.filter(|&i| i == side.unwrap_or(usize::MAX)).map(|i| pl.offset(i)[1] as f32) else { continue };
        let from = [ve.u, ve.v, ve.y + 1.0];
        let top = land.max(from[2]) + if surge { 5.0 + 7.0 * h(6) } else if high { 6.0 + 9.0 * h(6) } else { 9.0 + 22.0 * h(6) };
        let vy = (2.0 * EQE_BOMB_G * (top - from[2])).sqrt();
        let fly = vy / EQE_BOMB_G + (2.0 * (top - land) / EQE_BOMB_G).sqrt();
        let lit = EQE_ON + ve.ub.abs() / EQE_V;
        let t0 = if surge { EQ_AFTER + 0.1 + 0.6 * h(7) } else { lit + 0.45 + (EQE_SPATTER - 1.25 - lit).max(0.5) * h(7) * (0.4 + 0.6 * h(8)) };
        // (down, and its glow on the land gone, before the eruption's end)
        if t0 + fly > EQE_END - GLOW {
            continue;
        }
        let w = pl.world_of(to);
        if (w[0] - me[0]).hypot(w[1] - me[2]) < KEEP_OFF {
            continue;
        }
        let block = ["minecraft:magma_block", "minecraft:blackstone", "minecraft:basalt", "minecraft:magma_block", "minecraft:blackstone"][(eq_h(pl.seed, 0xb0b0 + k as u32, 9) % 5) as usize];
        out.push(Bomb { t0, from, vel: [(to[0] - from[0]) / fly, (to[1] - from[1]) / fly, vy], fly, to, block });
    }
    out.truncate(EQE_BOMBS);
    // (in the order they are thrown: the pass stops at the first not yet in the air)
    out.sort_by(|a, b| a.t0.total_cmp(&b.t0));
    out
}

/// The table's words (floats) padded out to `EQE`, then the eruption's.
pub(crate) fn eqe_extend(w: &mut Vec<f32>, pl: &EqPlates, me: [f64; 3]) {
    debug_assert!(w.len() <= EQE);
    // (the vents' places: each some thousands of instructions of the plates' own lookups; the bombs' the same)
    crate::meter::spend(700_000);
    let vents = eqe_vents(pl);
    let bombs = eqe_bombs(pl, &vents, me);
    w.resize(EQE, 0.0);
    let fold = |f: fn(f32, f32) -> f32, pick: fn(&Vent) -> f32, z: f32| if vents.is_empty() { 0.0 } else { vents.iter().map(pick).fold(z, f) };
    let mut head = [0.0f32; EQE_HEAD];
    head[0] = if vents.len() >= 2 { 1.0 } else { 0.0 };
    // (`EQE_OFF=1` with tools/preview.py: the table without the eruption, to time the pass against)
    #[cfg(test)]
    if std::env::var("EQE_OFF").is_ok() {
        head[0] = 0.0;
    }
    head[1] = vents.len() as f32;
    head[2] = bombs.len() as f32;
    head[3] = fold(f32::min, |v| v.v, f32::MAX);
    head[4] = fold(f32::max, |v| v.v, f32::MIN);
    head[5] = fold(f32::min, |v| v.y, f32::MAX);
    head[6] = fold(f32::max, |v| v.y, f32::MIN);
    head[7] = fold(f32::max, |v| v.h, 0.0);
    head[8] = fold(f32::min, |v| v.u, f32::MAX);
    head[9] = fold(f32::max, |v| v.u, f32::MIN);
    head[10] = fold(f32::max, |v| v.half, 0.0);
    w.extend_from_slice(&head);
    for i in 0..EQE_VENTS {
        match vents.get(i) {
            Some(v) => w.extend_from_slice(&[v.u, v.v, v.y, v.h, v.mid, v.ub]),
            None => w.extend_from_slice(&[0.0; EQE_VENT_W]),
        }
    }
    for b in &bombs {
        w.extend_from_slice(&[b.t0, b.from[0], b.from[1], b.from[2], b.vel[0], b.vel[1], b.vel[2], b.fly]);
    }
    // (the blocks of the low side: none until the land's work knows them, `eqe_calve_words`)
    w.resize(EQE_CALVE + EQE_CALVES * EQE_CALVE_W, 0.0);
}

/// The bombs' blocks, set down on the land as it is swapped in at rest: a few a tick, each on the surface where its
/// bomb came down, never within `CLEAR` blocks of a player.
pub(super) fn eqe_land(p: &mut Plan, pl: &EqPlates, me: [f64; 3]) {
    crate::meter::spend(700_000);
    let bombs = eqe_bombs(pl, &eqe_vents(pl), me);
    for (k, b) in bombs.iter().enumerate() {
        let w = pl.world_of(b.to);
        let (x, z) = (w[0].floor() as i32, w[1].floor() as i32);
        let at = EQ_REST + 0.05 + 0.05 * (k / PER_TICK) as f32;
        crate::meter::spend(2_500);
        p.ev.push((
            at,
            Act::Cmd(format!(
                "execute positioned {x} 0 {z} positioned over motion_blocking_no_leaves unless entity @a[distance=..{CLEAR}] run setblock ~ ~ ~ {} keep",
                b.block
            )),
        ));
    }
}

#[cfg(test)]
mod tests {
    use super::super::earthquake::{EQ_CLIMAX, EQ_STILL, EqTune};
    use super::super::eq_land::{EQ_WF, EQ_WF_MAX, EQ_WF_STRIDE};
    use super::super::{Target, plan};
    use super::*;

    fn tune0() -> EqTune {
        EqTune { reach: 160.0, slip: 1.0, heave: 1.0, pace: 1.0, knock: 1.0, jolt: 1.0 }
    }
    fn target() -> Target {
        Target { block: [10, 64, -3], point: [10.5, 65.0, -2.5] }
    }
    fn me_at(d: f64, deg: f64) -> [f64; 3] {
        let a = deg.to_radians();
        [10.5 + d * a.cos(), 66.0, -2.5 + d * a.sin()]
    }
    fn plates(seed: u32, rest: bool, me: [f64; 3]) -> EqPlates {
        EqPlates::new(&target(), me, seed, rest, &tune0())
    }

    /// The pass reads the words where they are put, and keeps the beats.
    #[test]
    fn eqe_in_step() {
        let pass = std::fs::read_to_string(concat!(env!("CARGO_MANIFEST_DIR"), "/shaders/earthquake.wgsl")).unwrap();
        for (name, v) in [("EQE", EQE), ("EQE_HEAD", EQE_HEAD), ("EQE_VENTS", EQE_VENTS), ("EQE_VENT_W", EQE_VENT_W), ("EQE_BOMBS", EQE_BOMBS), ("EQE_BOMB_W", EQE_BOMB_W)] {
            assert!(pass.contains(&format!("const {name}: u32 = {v}u;")), "{name}");
        }
        for (name, v) in [
            ("EQE_ON", EQE_ON),
            ("EQE_V", EQE_V),
            ("EQE_FULL", EQE_FULL),
            ("EQE_SPATTER", EQE_SPATTER),
            ("EQE_LOW", EQE_LOW),
            ("EQ_AFTER", EQ_AFTER),
            ("EQE_SURGE", EQE_SURGE),
            ("EQE_SURGE_UP", EQE_SURGE_UP),
            ("EQE_SURGE_HOLD", EQE_SURGE_HOLD),
            ("EQE_SURGE_DOWN", EQE_SURGE_DOWN),
            ("EQE_DIE", EQE_DIE),
            ("EQE_DEAD", EQE_DEAD),
            ("EQE_END", EQE_END),
            ("EQE_G", EQE_G),
            ("EQE_BOMB_G", EQE_BOMB_G),
        ] {
            assert!(pass.contains(&format!("const {name}: f32 = {v:?};")), "{name} = {v:?}");
        }
        // (clear of the waterfalls' words, and the words fit their room)
        assert!(EQE >= EQ_WF + 8 + EQ_WF_MAX * EQ_WF_STRIDE);
        let me = me_at(250.0, 90.0);
        let mut w = vec![0.0f32; 100];
        eqe_extend(&mut w, &plates(37, true, me), me);
        assert!(w.len() == EQE_CALVE + EQE_CALVES * EQE_CALVE_W && w[EQE] == 1.0 && w[EQE_CALVE..].iter().all(|&x| x == 0.0));
        // (the blocks of the low side: their words and their beats)
        for (name, v) in [("EQE_CALVE", EQE_CALVE), ("EQE_CALVES", EQE_CALVES), ("EQE_CALVE_W", EQE_CALVE_W)] {
            assert!(pass.contains(&format!("const {name}: u32 = {v}u;")), "{name}");
        }
        for (name, v) in [("EQE_CALVE_LOW", EQE_CALVE_LOW), ("EQE_CALVE_PRE", EQE_CALVE_PRE), ("EQE_CALVE_IN", EQE_CALVE_IN), ("EQE_CALVE_UNDER", EQE_CALVE_UNDER), ("EQE_CALVE_FADE", EQE_CALVE_FADE), ("EQE_CALVE_EDGE", EQE_CALVE_EDGE)] {
            assert!(pass.contains(&format!("const {name}: f32 = {v:?};")), "{name} = {v:?}");
        }
        for line in [
            "let lull = smoothstep(cv.y - EQE_CALVE_PRE, cv.y, t) * (1.0 - smoothstep(cv.y + EQE_CALVE_IN - 0.2, cv.y + EQE_CALVE_IN + 0.1, t));",
            "let burst = smoothstep(cv.y + EQE_CALVE_IN - 0.1, cv.y + EQE_CALVE_IN + 0.15, t) * (1.0 - smoothstep(cv.z + EQE_CALVE_UNDER, cv.z + EQE_CALVE_UNDER + EQE_CALVE_FADE, t));",
            "let cap = EQE_SURGE * (1.0 - smoothstep(EQ_AFTER + EQE_SURGE_HOLD, EQ_AFTER + EQE_SURGE_DOWN, t));",
            "return max(env * (1.0 - (1.0 - EQE_CALVE_LOW) * cv.x * lull), cv.x * burst * cap);",
            "let w = 1.0 - smoothstep(half, half + EQE_CALVE_EDGE, abs(u - eq_w(b)));",
        ] {
            assert!(pass.contains(line), "the pass has no `{line}`");
        }
        assert_eq!(EQ_AFTER, 25.5);
        assert!(EQE_ON > EQ_CLIMAX && EQE_ON < EQ_STILL && EQE_END < EQ_REST);
    }

    /// The vents stand on the lake, in order along it, the tallest fountains near the target, none two alike.
    #[test]
    fn eqe_vents_stand_on_the_lake() {
        for seed in [1, 37, 123, 500, 997] {
            for me in [me_at(250.0, 90.0), me_at(40.0, 200.0), me_at(700.0, 10.0)] {
                for rest in [true, false] {
                    let pl = plates(seed, rest, me);
                    let v = eqe_vents(&pl);
                    let (_, end) = pl.fault();
                    if !rest {
                        // (no lake: no eruption, and the pass is told so)
                        let mut w = Vec::new();
                        eqe_extend(&mut w, &pl, me);
                        assert!(v.is_empty() && eqe_bombs(&pl, &v, me).is_empty() && w[EQE] == 0.0 && w.iter().all(|x| x.is_finite()));
                        continue;
                    }
                    assert!(v.len() >= 8 && v.len() <= EQE_VENTS, "seed {seed}: {} vents", v.len());
                    assert!(v.windows(2).all(|w| w[0].u < w[1].u), "seed {seed}: in order along the fault");
                    assert!(v.iter().all(|x| (H_MIN..=H_MAX).contains(&x.h) && x.ub.abs() <= end && x.half > 0.0));
                    assert!(v.windows(2).all(|w| (w[0].h - w[1].h).abs() > 1.0e-3), "seed {seed}: two alike side by side");
                    let mean = |f: &dyn Fn(&Vent) -> bool| {
                        let s: Vec<f32> = v.iter().filter(|x| f(x)).map(|x| x.h).collect();
                        s.iter().sum::<f32>() / s.len().max(1) as f32
                    };
                    assert!(mean(&|x| x.ub.abs() < 0.3 * end) > mean(&|x| x.ub.abs() > 0.7 * end) + 2.0, "seed {seed}: the tallest near the target");
                    // (on the lake: over its lava's surface, inside its two edges at rest, a block and more from each)
                    let lake = pl.lake().unwrap() as f32 + 0.9 - (pl.block[1] + 1) as f32;
                    for x in &v {
                        assert!((x.y - lake).abs() < 1.0e-3 && (x.v - x.mid).abs() < x.half - 1.0, "seed {seed}: {x:?}");
                        // (and where it stood before the plates parted is the trench, or the gap between its halves)
                        let home = level(&pl, x.u, x.mid);
                        let w = pl.fault_uv(home);
                        assert!(w[1].abs() < x.half + 4.0, "seed {seed}: {x:?} off the fault's line by {}", w[1]);
                    }
                    // (the curtain is all lit by about 21.7 and the middle 96 blocks each way by 20.5)
                    assert!(v.iter().all(|x| EQE_ON + x.ub.abs() / EQE_V < 22.0));
                }
            }
        }
    }

    /// The bombs: some dozens, thrown while the curtain stands and in the surge, onto both sides, down before the
    /// eruption ends, none near the player; their blocks set down at rest, a few a tick; none with the terrain left alone.
    #[test]
    fn eqe_bombs_count_and_timing() {
        for seed in [1, 37, 123, 500, 997] {
            for me in [me_at(250.0, 90.0), me_at(30.0, 200.0), me_at(700.0, 10.0)] {
                let pl = plates(seed, true, me);
                let vents = eqe_vents(&pl);
                let b = eqe_bombs(&pl, &vents, me);
                assert!(b.len() >= 16 && b.len() <= EQE_BOMBS, "seed {seed}: {} bombs", b.len());
                let (mut high, mut low, mut surge) = (0, 0, 0);
                for x in &b {
                    assert!(x.t0 >= EQE_ON + 0.4 && x.t0 <= EQ_AFTER + 0.75 && x.fly > 1.0 && x.t0 + x.fly <= EQE_END - GLOW, "seed {seed}: {x:?}");
                    assert!(x.vel.iter().all(|v| v.is_finite() && v.abs() < 110.0), "seed {seed}: {x:?}");
                    // (it comes down where it was sent, at its plate's level)
                    let at = |i: usize| x.from[i] + x.vel[i] * x.fly;
                    assert!((at(0) - x.to[0]).abs() < 0.05 && (at(1) - x.to[1]).abs() < 0.05);
                    let y = x.from[2] + x.vel[2] * x.fly - 0.5 * EQE_BOMB_G * x.fly * x.fly;
                    let p = level(&pl, x.to[0], x.to[1]);
                    let plate = pl.plate_of(p[0], p[1]).expect("on a plate");
                    assert!((y - pl.offset(plate)[1] as f32).abs() < 0.1, "seed {seed}: down at {y}, the land at {}", pl.offset(plate)[1]);
                    // (on the land, clear of the lake)
                    let mid = vents.iter().min_by(|a, c| (a.u - x.to[0]).abs().total_cmp(&(c.u - x.to[0]).abs())).unwrap();
                    assert!((x.to[1] - mid.mid).abs() > mid.half + 2.0, "seed {seed}: into the lake {x:?}");
                    let w = pl.world_of(x.to);
                    assert!((w[0] - me[0]).hypot(w[1] - me[2]) >= KEEP_OFF);
                    if x.to[1] > mid.mid { high += 1 } else { low += 1 }
                    surge += usize::from(x.t0 >= EQ_AFTER);
                }
                assert!(high >= 2 && low >= 8 && surge >= 3, "seed {seed}: {high} onto the cliff, {low} onto the low side, {surge} in the surge");
                // (as the plan gives them)
                let ev = plan(&crate::lasers::EARTHQUAKE, &target(), true, "minecraft:overworld", seed as f32, me, 0);
                let cmds: Vec<(f32, &String)> = ev.iter().filter_map(|(t, a)| if let Act::Cmd(c) = a { c.contains("unless entity @a[distance=..6] run setblock").then_some((*t, c)) } else { None }).collect();
                assert_eq!(cmds.len(), b.len(), "seed {seed}");
                assert!(cmds.len() < 90 && cmds.iter().all(|c| c.0 >= EQ_REST && c.0 < EQ_REST + 0.5));
                for c in &cmds {
                    assert!(cmds.iter().filter(|d| (d.0 - c.0).abs() < 0.02).count() < 12, "seed {seed}: over a dozen a tick");
                    assert!(c.1.ends_with(" keep") && ["magma_block", "blackstone", "basalt"].iter().any(|n| c.1.contains(n)));
                }
                let off = plan(&crate::lasers::EARTHQUAKE, &target(), false, "minecraft:overworld", seed as f32, me, 0);
                assert!(!off.iter().any(|(_, a)| matches!(a, Act::Cmd(_))));
            }
        }
    }

    /// `EQE_SCENE=FILE [CB_SEED=37] [PL_ME=x,y,z] cargo test --release eqe_write_scene -- --ignored --nocapture`: the
    /// land at rest as columns for tools/preview ($PREVIEW_HOLE, `--set holet=0 eqmoved=1`, the table made with
    /// EQ_LAKE=1; the target at 0.5 65 0.5 on level land): every plate's columns where they come to rest, at their
    /// height, the main fault's gap down to the lake (its top as lava and crust), the other gaps a little under their
    /// lower side. It prints where things lie, for picking views.
    #[test]
    #[ignore]
    fn eqe_write_scene() {
        let seed: u32 = std::env::var("CB_SEED").map_or(37, |v| v.parse().unwrap());
        let me: Vec<f64> = std::env::var("PL_ME").map_or("0,65,250".into(), |v| v).split(',').map(|v| v.parse().unwrap()).collect();
        let me = [me[0], me[1], me[2]];
        let t = Target { block: [0, 64, 0], point: [0.5, 65.0, 0.5] };
        let pl = EqPlates::new(&t, me, seed, true, &tune0());
        let vents = eqe_vents(&pl);
        let (mid, r) = pl.zone();
        let r = r as i32 + 24;
        let (cx, cz) = (mid[0].round() as i32, mid[1].round() as i32);
        let mut top: std::collections::HashMap<(i32, i32), i32> = Default::default();
        for z in cz - r..=cz + r {
            for x in cx - r..=cx + r {
                if let Some(i) = pl.column(x, z) {
                    let o = pl.offset(i);
                    // (a cut column stays open: the gap takes it)
                    if pl.fault_at(x, z).is_some() {
                        continue;
                    }
                    let e = top.entry((x + o[0], z + o[2])).or_insert(i32::MIN);
                    *e = (*e).max(65 + o[1]);
                }
            }
        }
        let lake = pl.lake().unwrap() + 1;
        let mut out = String::new();
        let mut gaps = Vec::new();
        for z in cz - r..=cz + r {
            for x in cx - r..=cx + r {
                if let Some(y) = top.get(&(x, z)) {
                    out += &format!("{x} {z} {y}\n");
                } else if pl.column(x, z).is_some() || [(-12, 0), (12, 0), (0, -12), (0, 12)].iter().any(|&(a, b)| top.contains_key(&(x + a, z + b))) {
                    gaps.push((x, z));
                }
            }
        }
        for (x, z) in gaps {
            // (in the fault's frame at rest: between the lake's two edges, the lake)
            let p = [x as f32 + 0.5, z as f32 + 0.5];
            let u = p[0] * pl.fdir[0] + p[1] * pl.fdir[1] - pl.shift[0] as f32;
            let v = -p[0] * pl.fdir[1] + p[1] * pl.fdir[0] - pl.shift[1] as f32;
            let near = vents.iter().min_by(|a, c| (a.u - u).abs().total_cmp(&(c.u - u).abs())).unwrap();
            if (v - near.mid).abs() <= near.half + 1.5 && (near.u - u).abs() < 12.0 {
                let c = pl.crust(x, z);
                let col = if c >= 0.6 { "0.07 0.06 0.07" } else if c >= 0.56 { "0.5 0.16 0.05" } else { "1.6 0.62 0.12" };
                out += &format!("{x} {z} {lake} {col}\n");
                continue;
            }
            let low = (-6..=6).flat_map(|a| (-6..=6).map(move |b| (a, b))).filter_map(|(a, b)| top.get(&(x + a, z + b))).min();
            if let Some(low) = low {
                out += &format!("{x} {z} {}\n", low - 3);
            }
        }
        std::fs::write(std::env::var("EQE_SCENE").unwrap(), out).unwrap();
        let w = |u: f32, v: f32| pl.world_of([u, v]);
        eprintln!("fdir {:?} shift {:?} lake top {lake} (y), vents {}", pl.fdir, pl.shift, vents.len());
        for ve in vents.iter().step_by(8) {
            eprintln!("vent u {:.0} at {:?}, mid {:?} half {:.1} h {:.0}", ve.u, w(ve.u, ve.v), w(ve.u, ve.mid), ve.half, ve.h);
        }
        for d in [-120.0f32, -60.0, -25.0, 25.0, 60.0, 120.0] {
            let p = w(0.0, vents[vents.len() / 2].mid + d);
            eprintln!("across {d}: {:?} top {:?}", p, top.get(&(p[0].floor() as i32, p[1].floor() as i32)));
        }
    }

    /// Nothing of it is left by the end: the vents are dead and every clot they threw is back in the lake well before
    /// `EQE_END`, at any strength the pass may give one; the curtain is full while it should be and the surge comes.
    /// A block of the low side's words: where its plate carries it along the lake, in the frame the vents are in.
    #[test]
    fn eqe_calve_words_lie_along_the_lake() {
        use super::super::eq_trees::{EqBay, EqSlab};
        for seed in [1, 37, 500] {
            let me = me_at(250.0, 90.0);
            let pl = plates(seed, true, me);
            let mut slabs = Vec::new();
            let mut want = Vec::new();
            for (k, u0) in [-70.0f32, -24.0, 24.0, 70.0, 116.0].into_iter().enumerate() {
                // (a column of the low side by the trench, where it stands before the plates move)
                let side = [-1.0f32, 1.0].into_iter().find_map(|sg| {
                    let p = level(&pl, u0, sg * (pl.main_half(u0) + 9.0));
                    pl.plate_of(p[0], p[1]).filter(|&i| pl.offset(i)[1] < 0).map(|i| (p, i))
                });
                let Some((p, plate)) = side else { continue };
                let c = [pl.block[0] + p[0].floor() as i32, pl.block[2] + p[1].floor() as i32];
                let plan = EqBay { w: 7, shear: 0, rows: [4, 5], lava: 3, fronts: [0; 4] };
                slabs.push(EqSlab { lo: [c[0] - 12, c[1] - 12], hi: [c[0] + 12, c[1] + 12], yb: 3, dir: 0, plate, t0: 21.8 + 0.6 * k as f32, amax: plan.pack_fronts(), fall: plan.pack() });
                want.push(u0 + framed(&pl, pl.offset(plate))[0]);
            }
            assert!(slabs.len() >= 4, "seed {seed}: {} of the low side", slabs.len());
            // (a slab of the lip between them is none of the eruption's)
            slabs.insert(1, EqSlab { fall: 3.0, amax: 40.0, ..slabs[0] });
            let w: Vec<f32> = eqe_calve_words(&pl, &slabs).into_iter().map(f32::from_bits).collect();
            assert_eq!(w.len(), EQE_CALVES * EQE_CALVE_W);
            let bays: Vec<&EqSlab> = slabs.iter().filter(|s| s.is_bay()).collect();
            for k in 0..EQE_CALVES {
                let b = &w[k * EQE_CALVE_W..];
                // (its middle within a block or two of where the frame has it, the box's half diagonal at most)
                assert!((b[0] - want[k]).abs() < 2.0 && b[1] >= 12.0 && b[1] <= 18.5, "seed {seed}: block {k} at {} (wanted {}), half {}", b[0], want[k], b[1]);
                assert!(b[2] == bays[k].t0 && b[3] == bays[k].last().0 && b[3] > b[2]);
            }
            assert!(eqe_calve_words(&pl, &[]).iter().all(|&x| x == 0));
        }
    }
    #[test]
    fn eqe_nothing_is_drawn_after_the_end() {
        let mut last = 0.0f32;
        let mut t = EQE_ON;
        while t < EQE_END + 1.0 {
            let s = eqe_env(t);
            assert!((0.0..=1.0).contains(&s), "{t}: {s}");
            if s > 0.0 {
                // (the tallest fountain, a clot thrown at the vent's full strength then)
                last = last.max(t + clot_flight(H_MAX, s));
            }
            t += 0.01;
        }
        assert!(last < EQE_END - 0.25, "the last clot lands at {last}");
        // (a block of the low side going into the lake: its vents held down, then a burst no stronger than the surge
        // and gone with it, whenever the block goes; its last clot down as soon)
        for k in 0..40 {
            let t0 = EQ_STILL + 0.1 * k as f32;
            let t1 = t0 + 1.2;
            let (mut low, mut high, mut down) = (f32::MAX, 0.0f32, 0.0f32);
            let mut t = EQE_ON;
            while t < EQE_END + 1.0 {
                let s = eqe_calve_p(eqe_env(t), t, 1.0, t0, t1);
                assert!((0.0..=1.0).contains(&s) && eqe_calve_p(eqe_env(t), t, 0.0, t0, t1) == eqe_env(t), "{t}: {s}");
                if s > 0.0 {
                    down = down.max(t + clot_flight(H_MAX, s));
                }
                if t > t0 && t < t0 + EQE_CALVE_IN - 0.25 {
                    low = low.min(s / eqe_env(t));
                }
                if t > t0 + EQE_CALVE_IN + 0.2 && t < t1 + EQE_CALVE_UNDER {
                    high = high.max(s);
                }
                t += 0.01;
            }
            assert!(down < EQE_END - 0.25 && low < EQE_CALVE_LOW + 0.01, "a block from {t0}: its last clot lands at {down}, held to {low}");
            // (one that goes under before the surge has died bursts as hard as the surge)
            assert!(t0 + EQE_CALVE_IN > EQ_AFTER + EQE_SURGE_HOLD - 0.5 || high >= EQE_SURGE - 1.0e-3, "a block from {t0} bursts to {high}");
        }
        assert_eq!(eqe_env(EQE_DEAD), 0.0);
        assert_eq!(eqe_env(EQE_ON - 0.01), 0.0);
        assert!(eqe_env(20.5) > 0.99 && eqe_env(EQE_FULL) > 0.99, "full");
        assert!((eqe_env(EQE_SPATTER + 0.5) - EQE_LOW).abs() < 1.0e-3, "spatter");
        assert!((eqe_env(EQ_AFTER + 0.8) - EQE_SURGE).abs() < 1.0e-3, "the surge");
        assert!(eqe_env(EQ_AFTER + 2.3) <= EQE_LOW);
        eprintln!("the last clot lands at {last:.2}");
        // (the pass leaves at EQE_END, and fades what is left of its light and smoke out before it)
        let pass = std::fs::read_to_string(concat!(env!("CARGO_MANIFEST_DIR"), "/shaders/earthquake.wgsl")).unwrap();
        assert!(pass.contains("t >= EQE_END"));
        assert!(pass.contains("fn eqe_out(t: f32) -> f32"));
    }
}
