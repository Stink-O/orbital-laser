//! The Unloading (laser 24; the pass shaders/unloading.wgsl): the world stops being a world. Its chunks switch off in
//! grid squares from the horizon inward, the sky comes down in plates, and behind both is the void; the
//! target's chunk is the last one left. Then the world loads back in, less the chunks within `UL_RC` of the target,
//! which are really gone (terrain on): a hole in the world on the chunk grid, down to the bottom layer of bedrock, the
//! last chunk standing in its middle.
//!
//! The pass switches every chunk off by `ul_when`, the same schedule this file takes the real ones out by, so the two
//! agree to the tick: keep the `UL_*` constants and `ul_h`, `ul_tile` and `ul_when` in step with the pass
//! (`ul_pass_in_step`).
use super::*;

/// The pass's table (`ul_table`): word 0 this once it is in.
pub(super) const UL_MAGIC: u32 = 0x554E_4C44;
/// The clock: the sweep in from past the horizon, the far land (seen only), the real chunks, the last chunk alone, the
/// world loading back.
pub(super) const UL_SCAN: f32 = 3.2;
pub(super) const UL_SWEEP0: f32 = 3.5;
pub(super) const UL_FAR0: f32 = 4.1;
pub(super) const UL_T0: f32 = 9.2;
pub(super) const UL_T1: f32 = 27.2;
pub(super) const UL_RELOAD: f32 = 32.2;
pub(super) const UL_RELOAD_LEN: f32 = 4.55;
pub(super) const UL_LEN: f32 = 46.3;
/// How the world comes back (the pass's UL_BACK0, UL_BACK_MID, UL_BACK_GAP, UL_BACK_D, UL_BACK_LAND and ul_back): a
/// wave from the middle outward. The sky's tiles over the middle (within `UL_BACK_MID` chunks) are back in their
/// place from `UL_BACK0` after `UL_RELOAD`, nothing further out for `UL_BACK_GAP` more, then ring after ring outward,
/// quickening, the furthest by the reload's end; the land under each `UL_BACK_LAND` after its sky.
pub(super) const UL_BACK0: f32 = 0.95;
pub(super) const UL_BACK_MID: f32 = 2.3;
pub(super) const UL_BACK_GAP: f32 = 0.45;
pub(super) const UL_BACK_D: f32 = 22.0;
pub(super) const UL_BACK_LAND: f32 = 0.12;
pub(super) fn ul_back(d: f32) -> f32 {
    let run = UL_RELOAD_LEN - 0.1 - UL_BACK0 - UL_BACK_GAP;
    UL_RELOAD + UL_BACK0 + if d > UL_BACK_MID { UL_BACK_GAP } else { 0.0 } + run * d / (d + UL_BACK_D)
}
/// The finale (the pass's UL_FIN, UL_FIN_GO, UL_FIN_RUN): the horizon lights as the last far land seats, a wave leaves
/// it and comes back in over the land and the sky, and closes on the aimed block `UL_FIN_RUN` later.
pub(super) const UL_FIN: f32 = 36.75;
pub(super) const UL_FIN_GO: f32 = 37.05;
pub(super) const UL_FIN_RUN: f32 = 2.6;
/// Chunks: the real zone's radius, the horizon's, how ragged the real zone's rim is, the front's easing.
pub(crate) const UL_RC: f32 = 11.0;
pub(super) const UL_DF: f32 = 70.0;
pub(super) const UL_RAG: f32 = 1.8;
pub(super) const UL_P: f32 = 1.3;

/// How a chunk falls once it has let go, `s` seconds ago (the pass's UL_GIVE, UL_G, UL_FALL and ul_drop).
pub(super) const UL_GIVE: f32 = 0.15;
pub(super) const UL_G: f32 = 17.0;
pub(super) const UL_FALL: f32 = 5.6;
pub(super) fn ul_drop(s: f32) -> f32 {
    let u = (s - UL_GIVE).max(0.0);
    0.5 * UL_G * u * u
}
/// Where the falling land's own table begins in the pass's words (strike/ul_land.rs; the pass's UL_LAND).
pub(super) const UL_LAND: usize = 16;

fn ul_pcg(x: u32) -> u32 {
    let s = x.wrapping_mul(747_796_405).wrapping_add(2_891_336_453);
    let w = ((s >> ((s >> 28) + 4)) ^ s).wrapping_mul(277_803_737);
    (w >> 22) ^ w
}
/// A number in 0..1 for tile (i, j) of the strike's seed (the pass's ul_h).
pub(super) fn ul_h(i: i32, j: i32, seed: u32, salt: u32) -> f32 {
    let x = ul_pcg(i as u32 ^ ul_pcg(j as u32 ^ ul_pcg(seed ^ salt.wrapping_mul(0x9E37_79B9))));
    (x >> 8) as f32 / 16_777_216.0
}
/// The tile chunk (i, j) (from the target's) goes in: its level (0 a chunk, then 2, 4 and 8 chunks a side), the
/// tile's own index and how far its middle is from the target's chunk, in chunks.
pub(super) fn ul_tile(i: i32, j: i32, least: i32) -> (i32, i32, i32, f32) {
    for l in (1..=3).rev() {
        let (qi, qj) = (i >> l, j >> l);
        let side = (1 << l) as f32;
        let d = ((qi as f32 + 0.5) * side - 0.5).hypot((qj as f32 + 0.5) * side - 0.5);
        let from = [0.0, 14.0, 26.0, 50.0][l as usize];
        if d >= from || l == least {
            return (l, qi, qj, d);
        }
    }
    (0, i, j, (i as f32).hypot(j as f32))
}
/// When a chunk goes and when it is back (strike seconds), and whether it is one of the real ones.
#[derive(Clone, Copy, Debug)]
pub(super) struct When {
    pub out: f32,
    pub back: f32,
    pub real: bool,
}
fn ul_far(dd: f32, h: f32) -> When {
    let u = (dd.max(UL_RC) / UL_RC).ln() / (UL_DF / UL_RC).ln();
    let back = ul_back(dd) + UL_BACK_LAND + 0.15 * (h - 0.5);
    if u <= 1.0 {
        When { out: UL_T0 - (UL_T0 - UL_FAR0) * u + 0.5 * (h - 0.5) * (1.0 - 0.5 * u), back, real: false }
    } else {
        let k = ((dd - UL_DF) / 100.0).clamp(0.0, 1.0);
        When { out: UL_FAR0 - (UL_FAR0 - UL_SWEEP0) * k + 0.15 * (h - 0.5), back, real: false }
    }
}
/// Chunk (i, j) from the target's (the pass's ul_when). The target's own never goes.
pub(super) fn ul_when(i: i32, j: i32, seed: u32) -> When {
    if i == 0 && j == 0 {
        return When { out: 1.0e9, back: 0.0, real: false };
    }
    let (l, qi, qj, d) = ul_tile(i, j, 0);
    let h = ul_h(qi, qj, seed, l as u32 * 16 + 2);
    let dd = if l == 0 { d + UL_RAG * (ul_h(i, j, seed, 1) - 0.5) } else { d };
    if l > 0 || dd > UL_RC {
        return ul_far(dd, h);
    }
    let out = if i.abs().max(j.abs()) == 1 {
        // (the eight round the last: one at a time, in an order of the seed's)
        let a = (j as f32).atan2(i as f32);
        let k = ((a / std::f32::consts::FRAC_PI_4).round() as i32 + 8) % 8;
        let rank = (k * 3 + (seed % 8) as i32) % 8;
        UL_T1 - 2.4 + 0.3 * rank as f32
    } else {
        let u = 1.0 - (dd.max(0.0) / UL_RC).powf(1.0 / UL_P);
        let mut t = UL_T0 + (UL_T1 - UL_T0) * u + 1.2 * (h - 0.5);
        if ul_h(i, j, seed, 3) < 0.05 {
            t += 1.5 + 2.5 * ul_h(i, j, seed, 4);
        }
        t.clamp(UL_T0 - 0.6, UL_T1 - 2.8)
    };
    When { out, back: ul_back(dd.max(0.0)) + UL_BACK_LAND, real: true }
}
/// The real chunks of a strike of `seed`, each (i, j) from the target's with the second it goes, in the order they go.
pub(crate) fn ul_real(seed: u32) -> Vec<(i32, i32, f32)> {
    let r = (UL_RC + UL_RAG).ceil() as i32 + 1;
    let mut out = Vec::new();
    for j in -r..=r {
        for i in -r..=r {
            let w = ul_when(i, j, seed);
            if w.real {
                out.push((i, j, w.out));
            }
        }
    }
    out.sort_by(|a, b| a.2.total_cmp(&b.2));
    out
}

/// The pass's table: `dirt` the dirt block's layer in the game's block sprites, if it has them; word 2 is 1 when the
/// terrain is on (the real chunks are really gone, and do not come back as the world reloads).
pub(super) fn ul_table(dirt: Option<u32>, terrain: bool) -> Vec<u32> {
    let mut w = vec![0u32; UL_LAND];
    (w[0], w[1], w[2]) = (UL_MAGIC, dirt.unwrap_or(u32::MAX), u32::from(terrain));
    w
}

/// The anchor (the pass's ULA_*): where the player is, eased, for the sky's falling plates to keep clear of
/// (unloading_void.wgsl's `ulv_dodge`). A plate moved aside from the live camera slides as the player moves; one moved
/// aside from this drifts at most as fast as this does. Words `ULA_WORD` to 15 of the pass's table, written by the mod
/// every tick: `ULA_MAGIC` with how much of the dodge is on in its low byte (0 to 255); how many places have been kept;
/// the anchor's height (the player's eye, f32); where it is; where they will be `ULA_AHEAD` seconds on at the speed
/// they are going; and the eight places last kept, one every `ULA_EVERY` ticks (where they were heading as tick
/// `ULA_EVERY * k` came, in word `8 + k % 8`): a plate takes the side of it they were on from the place kept just
/// after it let go, and keeps to that. A place is x and z from the last chunk's low corner in sixteenths of a block, 16 bits each.
pub(crate) const ULA_MAGIC: u32 = 0x554C_4100;
pub(crate) const ULA_WORD: usize = 3;
pub(crate) const ULA_EVERY: u32 = 40;
const ULA_AHEAD: f64 = 3.0;
/// It follows the player with this time constant and no faster than `ULA_TOP` blocks a second (a walk or a sprint it keeps up
/// with, a flight it falls behind), its own speed eased over `ULA_EASE`; their speed is taken smoothed over
/// `ULA_SPEED` and no more than `ULA_TOP_SPEED`. Further than `ULA_FAR` from them (they were carried, or flew off) it
/// lets the dodge go over `ULA_OFF` seconds, is put where they are while nothing is dodged, and brings the dodge back
/// over `ULA_ON`: it never jumps with a plate moved by it.
const ULA_TAU: f64 = 1.0;
const ULA_TOP: f64 = 5.8;
const ULA_EASE: f64 = 0.35;
const ULA_SPEED: f64 = 0.8;
const ULA_TOP_SPEED: f64 = 6.0;
const ULA_FAR: f64 = 24.0;
const ULA_BACK: f64 = 12.0;
const ULA_OFF: f64 = 1.0;
const ULA_ON: f64 = 1.0;
/// Where they are heading is itself eased, over `ULA_AHEAD_EASE`, and moves no faster than `ULA_AHEAD_TOP` (a
/// player who dithers does not swing it about).
const ULA_AHEAD_EASE: f64 = 0.6;
const ULA_AHEAD_TOP: f64 = 7.0;
pub(crate) struct UlAnchor {
    cc: (i32, i32),
    /// Where it is (x, the eye's height, z), how fast it is going, the player's own speed smoothed, where they were
    /// last tick.
    at: [f64; 3],
    going: [f64; 2],
    speed: [f64; 2],
    last: [f64; 3],
    /// Where they are taken to be heading (x, z).
    ahead: [f64; 2],
    /// How much of the dodge is on (0 to 1), whether it is being let go, and the places kept.
    on: f64,
    letting_go: bool,
    kept: [u32; 8],
    begun: bool,
}
impl UlAnchor {
    pub fn new(target: &Target) -> UlAnchor {
        UlAnchor { cc: (target.block[0] >> 4, target.block[2] >> 4), at: [0.0; 3], going: [0.0; 2], speed: [0.0; 2], last: [0.0; 3], ahead: [0.0; 2], on: 1.0, letting_go: false, kept: [0; 8], begun: false }
    }
    fn place(&self, x: f64, z: f64) -> u32 {
        let f = |v: f64, c: i32| ((v - f64::from(c * 16)) * 16.0).round().clamp(-32768.0, 32767.0) as i16 as u16 as u32;
        f(x, self.cc.0) | f(z, self.cc.1) << 16
    }
    /// A tick (the strike's tick `ticks`, the player's eye at `eye`): the words from `ULA_WORD`.
    pub fn tick(&mut self, ticks: u32, eye: [f64; 3]) -> [u32; 13] {
        const DT: f64 = 0.05;
        if !self.begun {
            (self.at, self.last, self.ahead, self.begun) = (eye, eye, [eye[0], eye[2]], true);
            self.kept = [self.place(eye[0], eye[2]); 8];
        }
        // their own speed: a step too long to be a walk or a flight (they were put somewhere else) is none
        let step = [eye[0] - self.last[0], eye[2] - self.last[2]];
        self.last = eye;
        let raw = if step[0].hypot(step[1]) > 1.5 { [0.0; 2] } else { [step[0] / DT, step[1] / DT] };
        for k in 0..2 {
            self.speed[k] += (raw[k] - self.speed[k]) * DT / ULA_SPEED;
        }
        let m = self.speed[0].hypot(self.speed[1]);
        if m > ULA_TOP_SPEED {
            self.speed = [self.speed[0] / m * ULA_TOP_SPEED, self.speed[1] / m * ULA_TOP_SPEED];
        }
        // too far behind them: the dodge let go, the anchor put where they are, the dodge brought back
        let d = [eye[0] - self.at[0], eye[2] - self.at[2]];
        let far = d[0].hypot(d[1]);
        self.letting_go = far > ULA_FAR || (self.letting_go && far > ULA_BACK);
        if self.letting_go {
            self.on = (self.on - DT / ULA_OFF).max(0.0);
            if self.on == 0.0 {
                (self.at, self.going, self.speed, self.letting_go, self.ahead) = (eye, [0.0; 2], [0.0; 2], false, [eye[0], eye[2]]);
            }
        } else {
            self.on = (self.on + DT / ULA_ON).min(1.0);
        }
        // after them, eased
        let d = [eye[0] - self.at[0], eye[2] - self.at[2]];
        let mut want = [d[0] / ULA_TAU, d[1] / ULA_TAU];
        let m = want[0].hypot(want[1]);
        if m > ULA_TOP {
            want = [want[0] / m * ULA_TOP, want[1] / m * ULA_TOP];
        }
        for k in 0..2 {
            self.going[k] += (want[k] - self.going[k]) * DT / ULA_EASE;
        }
        self.at[0] += self.going[0] * DT;
        self.at[2] += self.going[1] * DT;
        self.at[1] += ((eye[1] - self.at[1]) / 0.8).clamp(-12.0, 12.0) * DT;
        // where they are heading, eased after where their speed would take them
        let to = [self.at[0] + self.speed[0] * ULA_AHEAD - self.ahead[0], self.at[2] + self.speed[1] * ULA_AHEAD - self.ahead[1]];
        let m = to[0].hypot(to[1]) / ULA_AHEAD_EASE;
        let k = if m > ULA_AHEAD_TOP { ULA_AHEAD_TOP / m } else { 1.0 } * DT / ULA_AHEAD_EASE;
        self.ahead = [self.ahead[0] + to[0] * k, self.ahead[1] + to[1] * k];
        if ticks % ULA_EVERY == 0 {
            self.kept[(ticks / ULA_EVERY) as usize % 8] = self.place(self.ahead[0], self.ahead[1]);
        }
        let on = self.on * self.on * (3.0 - 2.0 * self.on);
        let mut w = [0u32; 13];
        w[0] = ULA_MAGIC | (on * 255.0).round() as u32;
        w[1] = ticks / ULA_EVERY;
        w[2] = (self.at[1] as f32).to_bits();
        w[3] = self.place(self.at[0], self.at[2]);
        w[4] = self.place(self.ahead[0], self.ahead[1]);
        w[5..].copy_from_slice(&self.kept);
        w
    }
}

/// Every chunk within this of the last one is a real one (blocks; the test holds the schedule to it).
#[cfg(test)]
const UL_NEAR: f64 = 104.0;

/// What the carry of a player who fell with their chunk reads (src/void.rs): the schedule and the last chunk.
#[derive(Clone, Debug)]
pub(crate) struct UlGeo {
    /// The last chunk's index, and the strike's seed.
    pub cc: (i32, i32),
    pub seed: u32,
    /// The target's ground: where the last chunk's top is taken to be until the world says.
    pub gy: f64,
}
impl UlGeo {
    pub fn new(target: &Target, seed: f32) -> UlGeo {
        UlGeo { cc: (target.block[0] >> 4, target.block[2] >> 4), seed: seed as u32, gy: f64::from(target.block[1]) + 1.0 }
    }
    /// Whether the chunk over (x, z) is one of the real ones and has gone by `t` (a moment after: its edit is in).
    pub fn gone(&self, x: f64, z: f64, t: f64) -> bool {
        let (i, j) = (((x.floor() as i32) >> 4) - self.cc.0, ((z.floor() as i32) >> 4) - self.cc.1);
        let w = ul_when(i, j, self.seed);
        w.real && t >= f64::from(w.out) + 0.1
    }
    /// Whether the land over (x, z) is far land, seen to go but never taken out, and gone from the picture at `t`: one
    /// standing on it stands on nothing they can see (the void takes them from it too).
    pub fn far_gone(&self, x: f64, z: f64, t: f64) -> bool {
        let (i, j) = (((x.floor() as i32) >> 4) - self.cc.0, ((z.floor() as i32) >> 4) - self.cc.1);
        let w = ul_when(i, j, self.seed);
        !w.real && (i, j) != (0, 0) && t >= f64::from(w.out) + f64::from(UL_FALL) * 0.25 && t < f64::from(w.back)
    }
    /// The middle of the last chunk (x, z).
    pub fn last(&self) -> [f64; 2] {
        [f64::from(self.cc.0 * 16 + 8), f64::from(self.cc.1 * 16 + 8)]
    }
    /// Every column of the last chunk (asked of the world for its ground).
    pub fn top_columns(&self) -> Vec<(i32, i32)> {
        (0..16).flat_map(|z| (0..16).map(move |x| (x, z))).map(|(x, z)| (self.cc.0 * 16 + x, self.cc.1 * 16 + z)).collect()
    }
    /// The last chunk's top at its middle: the highest of its four middle columns' ground, once the world has answered
    /// (`ground`), the target's until then.
    pub fn top(&self) -> f64 {
        let (x, z) = (self.cc.0 * 16 + 7, self.cc.1 * 16 + 7);
        [(x, z), (x + 1, z), (x, z + 1), (x + 1, z + 1)].iter().filter_map(|&(x, z)| crate::ground::at(x, z)).max().map_or(self.gy, f64::from)
    }
    /// Where on the last chunk someone coming from `from` (x, z) is put down, and the ground there: at its brink on
    /// their side (BRINK from its middle, so they look out over what is left and not up into its trees), or the nearest
    /// dry, level ground to that (a pond or a trunk there is stepped round).
    pub fn put_down(&self, from: [f64; 2]) -> [f64; 3] {
        const BRINK: f64 = 5.5;
        let [lx, lz] = self.last();
        let (dx, dz) = (from[0] - lx, from[1] - lz);
        let m = dx.abs().max(dz.abs());
        let (ix, iz) = if m < 1e-6 { (lx + BRINK, lz) } else { (lx + dx / m * BRINK, lz + dz / m * BRINK) };
        let (bx, bz) = (ix.floor() as i32, iz.floor() as i32);
        let (x0, z0) = (self.cc.0 * 16, self.cc.1 * 16);
        // every column of the chunk but its outermost: dry ground before water, level ground before a trunk or a pit
        // (within two of the dry ground's middle height), then the nearest to the brink on their side
        let mut cols: Vec<(i32, i32, i32, Option<i32>)> = Vec::new();
        for z in z0 + 1..=z0 + 14 {
            for x in x0 + 1..=x0 + 14 {
                if let Some(y) = crate::ground::at(x, z) {
                    cols.push((x, z, y, crate::ground::water(x, z)));
                }
            }
        }
        let mut dry: Vec<i32> = cols.iter().filter(|c| c.3.is_none()).map(|c| c.2).collect();
        dry.sort_unstable();
        let mid = dry.get(dry.len() / 2).copied();
        let best = cols.iter().min_by_key(|&&(x, z, y, wet)| (wet.is_some(), mid.is_some_and(|m| (y - m).abs() > 2), (x - bx).pow(2) + (z - bz).pow(2)));
        match best {
            // (in water: put down at its surface, not on its bed)
            Some(&(x, z, y, wet)) => [f64::from(x) + 0.5, f64::from(y + wet.unwrap_or(0)), f64::from(z) + 0.5],
            None => [ix, self.top(), iz],
        }
    }
    /// Until when the carry may still take them.
    pub fn until(&self) -> f64 {
        f64::from(UL_RELOAD + UL_BACK0)
    }
}

/// The chunks force-loaded while it runs, as boxes of whole rows (x0, z0, x1, z1 in blocks; a forceload takes 256
/// chunks at most).
fn ul_load_rows(cc: (i32, i32)) -> Vec<[i32; 4]> {
    let r = (UL_RC + UL_RAG).ceil() as i32 + 1;
    let rows = (256 / (2 * r + 1)).max(1);
    let mut out = Vec::new();
    let mut j = -r;
    while j <= r {
        let j1 = (j + rows - 1).min(r);
        out.push([(cc.0 - r) * 16, (cc.1 + j) * 16, (cc.0 + r) * 16 + 15, (cc.1 + j1) * 16 + 15]);
        j = j1 + 1;
    }
    out
}

/// One real chunk taken out of the world: every column of it air from just over the world's bottom layer to the build
/// limit. Nothing round it is told (as `fill ... strict`): its neighbours stand with their sides bare, and water and
/// lava at them stand as walls until something disturbs them.
fn ul_chunk(cx: i32, cz: i32, y0: i32, y1: i32) -> Blocks {
    let mut b = Blocks::default();
    for z in 0..16 {
        for x in 0..16 {
            b.run(cx * 16 + x, cz * 16 + z, y0, y1, "minecraft:air");
        }
    }
    b.runs.shrink_to_fit();
    b
}

pub(super) fn unloading_plan(laser: &'static Laser, target: &Target, terrain: bool, dimension: &str, shader_seed: f32, me: [f64; 3]) -> Vec<(f32, Act)> {
    let [bx, by, bz] = target.block;
    let seed_i = (bx as i64).wrapping_mul(73_856_093) ^ (bz as i64).wrapping_mul(19_349_663) ^ by as i64;
    let mut p = Plan { laser, ev: Vec::new(), rng: Rng::new(seed_i as u64), bx, by, bz };
    let seed = shader_seed as u32;
    let cc = (bx >> 4, bz >> 4);
    // the pass's table, on the tick after it fires
    p.later(0.05, move |q| q.ev.push((0.05, Act::Table(ul_table(None, terrain)))));

    // ---- the real chunks: each taken out on the tick the pass switches it off, what lives on it going with it ----------
    let real = ul_real(seed);
    // ---- the falling land the pass draws (the real chunks' own colours, read from the world): strike/ul_land.rs
    super::ul_land::ul_land_plan(&mut p, cc, seed, &real, terrain);
    // ---- the sounds: strike/ul_sounds.rs
    p.ev.extend(super::ul_sounds::ul_cues(laser, seed, cc, me, &real));
    let (y0, y1) = (bedrock_top(dimension) - 4, sky_top(dimension));
    let my = (((me[0].floor() as i32) >> 4) - cc.0, ((me[2].floor() as i32) >> 4) - cc.1);
    let mut ticks: std::collections::BTreeMap<i32, Vec<(i32, i32)>> = Default::default();
    for &(i, j, t) in &real {
        ticks.entry((t / 0.05).round() as i32).or_default().push((i, j));
        let near = f64::from(i - my.0).hypot(f64::from(j - my.1));
        let ring = i.abs().max(j.abs()) == 1;
        // (the eight round the last, one at a time, are felt; and any that goes close by the player)
        if ring || (terrain && near < 2.6) {
            p.shake(t, if near < 1.5 { 0.22 } else { 0.12 }, 0.3);
        }
    }
    // (the finale: a faint tremor as the horizon lights and the wave leaves it, a jolt as it closes on the aimed block;
    // then the boot (the pass's UL_SWP, a tenth of a second on): a harder jolt as it leaves, two aftershocks as the
    // first pillars come up round the player, and the land humming under its front until that has run out of sight)
    p.shake(UL_FIN, 0.06, UL_FIN_GO - UL_FIN + 0.5);
    let seat = UL_FIN_GO + UL_FIN_RUN;
    p.shake(seat, 0.2, 0.12);
    p.shake(seat + 0.1, 0.42, 0.3);
    p.shake(seat + 0.3, 0.2, 0.16);
    p.shake(seat + 0.46, 0.13, 0.16);
    p.shake(seat + 0.6, 0.07, 1.5);
    if terrain {
        let load = ul_load_rows(cc);
        for [x0, z0, x1, z1] in &load {
            p.at(0.0, format!("forceload add {x0} {z0} {x1} {z1}"));
        }
        for [x0, z0, x1, z1] in &load {
            p.ev.push((laser.length - 1.0, Act::Spare(format!("forceload remove {x0} {z0} {x1} {z1}"))));
        }
        for (k, chunks) in ticks {
            let t = k as f32 * 0.05;
            p.later(t - 0.05, move |q| {
                for (i, j) in chunks {
                    let (cx, cz) = (cc.0 + i, cc.1 + j);
                    q.ev.push((t, Act::Blocks(Box::new(ul_chunk(cx, cz, y0, y1)))));
                    q.at(t, format!("kill @e[type=!minecraft:player,x={},y={},z={},dx=15,dy={},dz=15]", cx * 16, y0 - 1, cz * 16, y1 - y0 + 2));
                }
            });
        }
    }
    p.ev.sort_by(|a, b| a.0.total_cmp(&b.0));
    p.ev
}

#[cfg(test)]
mod write {
    /// Writes the table for tools/preview.py (`CB_OUT`, a line `index value` a word; `UL_DIRT` the dirt's layer in the
    /// preview's stand-in atlas) and the real chunks (`UL_CHUNKS`, a line `x z t` a chunk: its low corner's block and
    /// the second it goes), the target at the preview's (0.5 65 0.5).
    #[test]
    #[ignore]
    fn ul_write_table() {
        let seed: f32 = std::env::var("CB_SEED").map_or(37.0, |v| v.parse().unwrap());
        let dirt = std::env::var("UL_DIRT").ok().and_then(|v| v.parse().ok());
        let w = super::ul_table(dirt, std::env::var("UL_TERRAIN").map_or(true, |v| v != "0"));
        let text: String = w.iter().enumerate().map(|(i, v)| format!("{i} {v}u\n")).collect();
        std::fs::write(std::env::var("CB_OUT").unwrap(), text).unwrap();
        if let Ok(p) = std::env::var("UL_CHUNKS") {
            let text: String = super::ul_real(seed as u32).iter().map(|(i, j, t)| format!("{} {} {t}\n", i * 16, j * 16)).collect();
            std::fs::write(p, text).unwrap();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::strike::plan;

    fn laser() -> &'static Laser {
        crate::lasers::LASERS.iter().find(|l| l.key == "unloading").expect("the unloading")
    }
    fn played(terrain: bool) -> crate::strike::sim::Played {
        let target = Target { block: [10, 64, -3], point: [10.5, 65.0, -2.5] };
        let ev = plan(laser(), &target, terrain, "minecraft:overworld", 37.0, [40.5, 65.0, 30.5], 0);
        assert!(ev.windows(2).all(|w| w[0].0 <= w[1].0), "the plan in time order");
        crate::strike::sim::play(ev, laser().length, &|_, _, _, _| None)
    }
    /// The pass's clock and sizes are this file's.
    #[test]
    fn ul_pass_in_step() {
        let src = include_str!("../../shaders/unloading.wgsl");
        let num = |name: &str| -> f32 {
            let at = src.find(&format!("const {name}: f32 = ")).unwrap_or_else(|| panic!("{name} in the pass"));
            let rest = &src[at..];
            rest[rest.find("= ").unwrap() + 2..rest.find(';').unwrap()].parse().unwrap()
        };
        for (name, v) in [("UL_SCAN", UL_SCAN), ("UL_GIVE", UL_GIVE), ("UL_G", UL_G), ("UL_FALL", UL_FALL), ("UL_SWEEP0", UL_SWEEP0), ("UL_FAR0", UL_FAR0), ("UL_T0", UL_T0), ("UL_T1", UL_T1), ("UL_RELOAD", UL_RELOAD), ("UL_RELOAD_LEN", UL_RELOAD_LEN), ("UL_LEN", UL_LEN), ("UL_FIN", UL_FIN), ("UL_FIN_GO", UL_FIN_GO), ("UL_FIN_RUN", UL_FIN_RUN), ("UL_BACK0", UL_BACK0), ("UL_BACK_MID", UL_BACK_MID), ("UL_BACK_GAP", UL_BACK_GAP), ("UL_BACK_D", UL_BACK_D), ("UL_BACK_LAND", UL_BACK_LAND), ("UL_RC", UL_RC), ("UL_DF", UL_DF), ("UL_RAG", UL_RAG), ("UL_P", UL_P)] {
            assert_eq!(num(name), v, "{name}");
        }
        assert!(src.contains(&format!("const UL_MAGIC: u32 = 0x{UL_MAGIC:X}u;")));
        assert_eq!(UL_LEN, laser().length);
    }
    /// The real chunks: a few hundred round the target's, never its own, each within the rim's reach, the eight round
    /// the last going one at a time at the end, every one gone before the last stands alone.
    #[test]
    fn the_real_chunks_close_in_on_the_last() {
        for seed in [1, 37, 500, 997] {
            let real = ul_real(seed);
            assert!((300..=460).contains(&real.len()), "seed {seed}: {} real chunks", real.len());
            assert!(real.iter().all(|&(i, j, _)| (i, j) != (0, 0)), "the last chunk stays");
            assert!(real.iter().all(|&(i, j, t)| f64::from(i).hypot(f64::from(j)) <= f64::from(UL_RC + UL_RAG) && t >= UL_T0 - 0.7 && t <= UL_T1));
            let ring: Vec<f32> = real.iter().filter(|c| c.0.abs().max(c.1.abs()) == 1).map(|c| c.2).collect();
            assert_eq!(ring.len(), 8, "seed {seed}: the eight round the last are all real");
            let mut r = ring.clone();
            r.sort_by(f32::total_cmp);
            assert!(r.windows(2).all(|w| w[1] - w[0] > 0.25), "one at a time: {r:?}");
            assert!(real.iter().filter(|c| c.0.abs().max(c.1.abs()) > 1).all(|c| c.2 < r[0]), "the rest gone before them");
            // (the front comes in: the chunks further out go sooner, on the whole)
            let mean = |a: f32, b: f32| {
                let v: Vec<f32> = real.iter().filter(|c| (a..b).contains(&(c.0 as f32).hypot(c.1 as f32))).map(|c| c.2).collect();
                v.iter().sum::<f32>() / v.len() as f32
            };
            assert!(mean(8.0, 11.0) < mean(5.0, 8.0) && mean(5.0, 8.0) < mean(2.0, 5.0), "seed {seed}");
            // (a chunk the player may stand on, within UL_NEAR of the last, is always real)
            let near = (UL_NEAR / 16.0).ceil() as i32;
            for j in -near..=near {
                for i in -near..=near {
                    if (i, j) != (0, 0) && f64::from(i).hypot(f64::from(j)) * 16.0 <= UL_NEAR + 16.0 {
                        assert!(ul_when(i, j, seed).real, "seed {seed}: chunk {i} {j}");
                    }
                }
            }
        }
    }
    /// Far land goes in bigger squares, every chunk of a square at once, sooner the further out; all of it back by the end.
    #[test]
    fn the_far_land_goes_in_squares_and_comes_back() {
        let seed = 37;
        for (i, j) in [(40, 3), (-70, 22), (16, -20), (100, 100), (-300, 5)] {
            let (l, qi, qj, _) = ul_tile(i, j, 0);
            assert!(l >= 1, "{i} {j}");
            let w = ul_when(i, j, seed);
            for dj in 0..(1 << l) {
                for di in 0..(1 << l) {
                    let o = ul_when((qi << l) + di, (qj << l) + dj, seed);
                    assert!(!o.real && o.out == w.out && o.back == w.back, "the square of {i} {j} goes as one");
                }
            }
            assert!(w.out < UL_T0 + 0.3 && w.back > UL_RELOAD && w.back < UL_LEN, "{i} {j}: {w:?}");
        }
        assert!(ul_when(60, 0, seed).out < ul_when(30, 0, seed).out && ul_when(30, 0, seed).out < ul_when(15, 0, seed).out);
        assert!(ul_when(400, 0, seed).out < UL_FAR0);
    }
    /// With the terrain on every real chunk is taken out once, whole, on its tick, the last chunk never touched, what
    /// lives on each killed with it, and its chunks force-loaded and let go. With it off nothing is changed.
    #[test]
    fn every_real_chunk_is_taken_out_once_and_the_last_is_left() {
        let p = played(true);
        let real = ul_real(37);
        let cc = (10 >> 4, -3 >> 4);
        assert_eq!(p.edits.len(), real.len());
        let mut seen: std::collections::HashSet<(i32, i32)> = Default::default();
        for (now, due, b) in &p.edits {
            assert!(now - due < 0.11, "an edit {} late", now - due);
            let (cx, cz) = (b.runs[0].x >> 4, b.runs[0].z >> 4);
            assert!(seen.insert((cx, cz)), "chunk {cx} {cz} edited twice");
            assert_ne!((cx, cz), cc, "the last chunk is left");
            assert_eq!(b.runs.len(), 256);
            assert!(b.runs.iter().all(|r| r.x >> 4 == cx && r.z >> 4 == cz && r.y == -63 && r.y + r.height as i32 - 1 == 319));
            assert_eq!(b.as_fills()[0].split_whitespace().nth(7), Some("minecraft:air"));
            let t = real.iter().find(|c| (c.0 + cc.0, c.1 + cc.1) == (cx, cz)).expect("a real chunk").2;
            assert!((due - t).abs() < 0.051, "chunk {cx} {cz} due {due}, the pass switches it off at {t}");
        }
        let kills = p.cmds.iter().filter(|c| c.1.starts_with("kill @e[type=!minecraft:player,x=")).count();
        assert_eq!(kills, real.len());
        let adds = p.cmds.iter().filter(|c| c.1.starts_with("forceload add")).count();
        assert!(adds > 0 && adds == p.cmds.iter().filter(|c| c.1.starts_with("forceload remove")).count());
        for (_, c) in p.cmds.iter().filter(|c| c.1.starts_with("forceload add")) {
            let n: Vec<i32> = c.split_whitespace().skip(2).map(|v| v.parse().unwrap()).collect();
            assert!(((n[2] - n[0] + 1) / 16) * ((n[3] - n[1] + 1) / 16) <= 256, "{c}");
        }
        let off = played(false);
        assert!(off.edits.is_empty() && off.cmds.is_empty(), "terrain off: light and sound only");
    }
    /// The anchor's words are where the pass reads them, and its sizes the pass's.
    #[test]
    fn ul_anchor_in_step() {
        let src = include_str!("../../shaders/unloading_void.wgsl");
        assert!(src.contains(&format!("const ULA_MAGIC: u32 = 0x{ULA_MAGIC:X}u;")), "ULA_MAGIC");
        assert!(src.contains(&format!("const ULA_WORD: u32 = {ULA_WORD}u;")), "ULA_WORD");
        assert!(src.contains(&format!("const ULA_EVERY: f32 = {:?};", ULA_EVERY as f32 * 0.05)), "ULA_EVERY");
        assert!(ULA_WORD + 13 == UL_LAND, "the anchor's words end where the land's begin");
    }
    fn anchor_place(w: u32) -> [f64; 2] {
        [f64::from(w as u16 as i16) / 16.0, f64::from((w >> 16) as u16 as i16) / 16.0]
    }
    /// The anchor never jumps while anything is dodged, whatever the player does: it goes after them no faster than
    /// its top speed, settles on one who stands, and one who is put far off it finds with the dodge let go.
    #[test]
    fn ul_anchor_never_jumps() {
        let target = Target { block: [10, 64, -3], point: [10.5, 65.0, -2.5] };
        let mut a = UlAnchor::new(&target);
        let mut p = [3.0, 66.62, 5.0];
        let mut before: Option<([f64; 2], f64)> = None;
        let mut lowest = 1.0f64;
        let mut before_ahead: Option<([f64; 2], f64)> = None;
        for tick in 0..2400u32 {
            let t = f64::from(tick) * 0.05;
            // a walk, a stand, a sprint in circles, a flight, steps side to side every tick, and at 60 s a carry of 150
            // blocks at the void's 64 blocks a second
            match tick {
                0..=199 => p[0] += 4.3 * 0.05,
                200..=399 => {}
                400..=699 => (p[0], p[2]) = (p[0] + 5.6 * 0.05 * (t * 0.7).cos(), p[2] + 5.6 * 0.05 * (t * 0.7).sin()),
                700..=899 => p[2] -= 10.9 * 0.05,
                900..=1199 => p[0] += if tick % 2 == 0 { 0.9 } else { -0.9 },
                1200..=1246 => p[0] -= 3.2,
                _ => {}
            }
            let w = a.tick(tick, p);
            assert_eq!(w[0] & !255, ULA_MAGIC);
            assert_eq!(w[1], tick / ULA_EVERY);
            let on = f64::from(w[0] & 255) / 255.0;
            let at = anchor_place(w[3]);
            let ahead = anchor_place(w[4]);
            if let Some((was, on_was)) = before {
                let moved = (at[0] - was[0]).hypot(at[1] - was[1]);
                assert!(moved <= ULA_TOP * 0.05 + 0.13 || (on == 0.0 && on_was < 0.02), "tick {tick}: the anchor moved {moved:.2} with the dodge {on:.2} on");
                assert!((on - on_was).abs() < 0.14, "tick {tick}: the dodge went from {on_was:.2} to {on:.2}");
            }
            assert!((ahead[0] - at[0]).hypot(ahead[1] - at[1]) <= ULA_TOP_SPEED * ULA_AHEAD + 0.2);
            if let Some((was, _)) = before_ahead {
                let moved = (ahead[0] - was[0]).hypot(ahead[1] - was[1]);
                assert!(moved <= ULA_AHEAD_TOP * 0.05 + 0.13 || on == 0.0, "tick {tick}: where they are heading moved {moved:.2}");
            }
            before_ahead = Some((ahead, on));
            if tick % ULA_EVERY == 0 {
                assert_eq!(w[5 + (tick / ULA_EVERY) as usize % 8], w[4], "the place kept at tick {tick}");
            }
            if (1200..1300).contains(&tick) {
                lowest = lowest.min(on);
            }
            // (one who has stood for five seconds has it on them, the dodge full on)
            if tick == 399 || tick == 2399 {
                let (x, z) = (p[0] - f64::from((10 >> 4) * 16), p[2] - f64::from((-3 >> 4) * 16));
                assert!((at[0] - x).hypot(at[1] - z) < 0.3 && on == 1.0, "tick {tick}: {at:?} for {x:.1} {z:.1}, {on:.2} on");
                assert!((ahead[0] - at[0]).hypot(ahead[1] - at[1]) < 0.3, "one who stands is going nowhere");
                assert!((f64::from(f32::from_bits(w[2])) - p[1]).abs() < 0.05);
            }
            // (a walker it keeps up with, to within what the pass allows round it)
            if tick == 199 {
                let x = p[0] - f64::from((10 >> 4) * 16);
                assert!(x - at[0] < 5.5 && x - at[0] > 2.0 && ahead[0] > x, "a walker is {:.1} ahead of it, taken to be at {:.1}", x - at[0], ahead[0]);
            }
            before = Some((at, on));
        }
        assert_eq!(lowest, 0.0, "carried far off, the dodge is let go before the anchor is put where they are");
    }
    /// Far land is gone from the picture a moment after its time and back by the reload; real chunks and the last are
    /// never far land.
    #[test]
    fn far_land_is_gone_for_one_standing_on_it() {
        let g = UlGeo { cc: (0, 0), seed: 7, gy: 64.0 };
        let (x, z) = (40.0 * 16.0 + 8.0, 8.0);
        let w = ul_when(40, 0, 7);
        assert!(!w.real && !g.far_gone(x, z, f64::from(w.out)) && g.far_gone(x, z, f64::from(w.out) + 2.0));
        assert!(g.far_gone(x, z, f64::from(UL_RELOAD)) && !g.far_gone(x, z, f64::from(w.back)) && !g.gone(x, z, 20.0));
        assert!(!g.far_gone(8.0, 8.0, 20.0) && !g.far_gone(24.0, 8.0, 30.0));
    }
}
