//! The target view's shapes: what each strike does to the land, to scale, from the strikes' own numbers. In blocks,
//! the target at the origin, +y towards where the player stands, +x to the player's right as they face the target
//! (a world (x, z) with the player due south of the target maps straight onto it, so the strikes' world bearings carry
//! over unchanged). Each footprint is worked out only when it is asked for; nothing here runs at start-up.
//!
//! Where a strike's layout hangs on its seed (the Meteor Storm's meteors, the Planet Killer's and the Crystal Bloom's
//! fissures, the Carpet Bomb's stick, the Sky Breaks' panes, the World Eater's side), it is drawn for the one seed `SEED`
//! through the strike's own functions. Where a rim wanders by noise in the game, it wanders here by a fixed sum of sines
//! of the same size (`wob`), never by chance.
use crate::catalog;
use crate::lasers::{self, LASERS, Laser};
use crate::strike::{self, Target};
use std::f64::consts::{PI, TAU};

/// Bearings the crater's outline is sampled at.
pub const RIM: usize = 96;
/// The labelled rings, blocks.
pub const MARKS: [f32; 4] = [50.0, 100.0, 200.0, 400.0];

pub struct Footprint {
    /// The main crater's rim: its radius in blocks at each of RIM bearings (index 0 at +x, going round towards +y);
    /// all zero for a strike that leaves no crater. The wheel tweens between two lasers' rims point by point.
    pub rim: [f32; RIM],
    /// True when the crater's middle goes to bedrock (drawn as a shaft dot).
    pub shaft: bool,
    /// Blocks out that everything standing is flattened; and the furthest the strike marks the land at all (char,
    /// rubble), for a fainter ring. 0 for none.
    pub flattens: f32,
    pub reach: f32,
    /// Where the player typically stands when it strikes, blocks from the target (drawn as the YOU dot, on +y).
    pub you: f32,
    /// Everything else, drawn over the rim and cross-faded when the laser changes.
    pub extras: Vec<Extra>,
}

#[derive(Clone, Debug, PartialEq)]
pub enum Extra {
    /// A closed filled shape (a second crater, a wreck, a statue's base): its outline points in blocks.
    Fill(Vec<(f32, f32)>),
    /// A filled shape that would fold over its middle if fanned from it (the Unloading's chunks, notched by its ragged
    /// rim): drawn as a Fill is, but filled piece by piece (each fans from its own middle) and outlined along each of
    /// `.1`'s closed loops.
    Region(Vec<Vec<(f32, f32)>>, Vec<Vec<(f32, f32)>>),
    /// An open or closed line (a trench, a fault, the edge of a swath); the bool closes it.
    Line(Vec<(f32, f32)>, bool),
    /// A ring about a point (an eye wall, a stripped band's edge): centre, radius, dashed or not.
    Ring((f32, f32), f32, bool),
    /// A band between two radii about the target (a stripped or charred ring).
    Band(f32, f32),
    /// A short word placed at a point ("TRENCH", "WRECK", "EYE", "SWATH", "FAULT"); used sparingly.
    Word((f32, f32), &'static str),
}

/// Where a distance in blocks falls on the target view, as a share of its radius: a square-root scale with
/// 400 blocks at 0.92, so a 44-block strike and a 440-block one can be compared by eye. The labelled rings are
/// drawn at MARKS.
pub fn scale(blocks: f32) -> f32 {
    0.92 * (blocks.max(0.0) / 400.0).sqrt()
}

/// How far out the target view reaches for a strike, blocks: 400 for most, further for the few whose land, reach or
/// player lie past it (`everything_lies_inside_its_extent` holds each to it).
pub fn extent(key: &str) -> f32 {
    match key {
        "fold" | "colossi" | "nuke" | "worldeater" => 500.0,
        "tsunami" => 600.0,
        "downfall" | "supervolcano" => 1200.0,
        _ => 400.0,
    }
}

/// `scale` for a view reaching `extent` blocks: the same square-root scale with `extent` at 0.92.
pub fn scale_in(blocks: f32, extent: f32) -> f32 {
    0.92 * (blocks.max(0.0) / extent.max(1.0)).sqrt()
}

/// The labelled rings for a view reaching `extent` (MARKS at 400), increasing, the last the extent itself.
pub fn marks(extent: f32) -> &'static [f32] {
    if extent <= 400.0 {
        &MARKS
    } else if extent <= 500.0 {
        &[50.0, 100.0, 250.0, 500.0]
    } else if extent <= 600.0 {
        &[50.0, 150.0, 300.0, 600.0]
    } else if extent <= 800.0 {
        &[100.0, 200.0, 400.0, 800.0]
    } else {
        &[100.0, 300.0, 600.0, 1200.0]
    }
}

// ---- where the player stands ------------------------------------------------------------------------------------
// lasers.rs's `range`: the first three and the Meteor Storm reach 200 blocks, the rest 1000 (past the render distance
// only with LOD Distance). Nothing else places the player for most of them, so `you` is a choice, said here once:
// two-thirds of the way out for a 200-block laser; 200 for a 1000-block one, inside the render distance and clear of
// what most of them flatten; and for one that flattens further, the first ten past 60 beyond that (`clear_of`). The
// strikes with their own placement rule use it: the Supervolcano's vent is moved VC_NEAR in front of the player, the
// Tsunami's land work is laid out for a strike from 300 (AGENTS.md), and the Downfall's and the Carpet Bomb's layouts are
// worked out from `you` itself.
const YOU_NEAR: f64 = 200.0 * 2.0 / 3.0;
const YOU: f64 = 200.0;
fn clear_of(flat: f64) -> f64 {
    YOU.max(((flat + 60.0) / 10.0).ceil() * 10.0)
}
/// The seed the seeded layouts are drawn for (a shader seed, 1-997; odd, so the World Eater's line runs to the right).
const SEED: f32 = 7.0;

// ---- shapes ------------------------------------------------------------------------------------------------------
/// Bearing i of RIM, radians.
fn bearing(i: usize) -> f64 {
    i as f64 * TAU / RIM as f64
}
fn rim_of(f: impl Fn(f64) -> f64) -> [f32; RIM] {
    std::array::from_fn(|i| f(bearing(i)).max(0.0) as f32)
}
fn pt(x: f64, y: f64) -> (f32, f32) {
    (x as f32, y as f32)
}
fn polar(r: f64, a: f64) -> (f32, f32) {
    pt(r * a.cos(), r * a.sin())
}
/// A closed outline round (cx, cy), its radius at each bearing from `f`, n points.
fn outline(cx: f64, cy: f64, n: usize, f: impl Fn(f64) -> f64) -> Vec<(f32, f32)> {
    (0..n)
        .map(|k| {
            let a = k as f64 * TAU / n as f64;
            pt(cx + f(a) * a.cos(), cy + f(a) * a.sin())
        })
        .collect()
}
fn circle(cx: f64, cy: f64, r: f64) -> Vec<(f32, f32)> {
    outline(cx, cy, if r < 16.0 { 12 } else { 32 }, |_| r)
}
fn ring(r: f64, dashed: bool) -> Extra {
    Extra::Ring((0.0, 0.0), r as f32, dashed)
}
fn band(a: f64, b: f64) -> Extra {
    Extra::Band(a as f32, b as f32)
}
/// The fixed phases the wandering rims are drawn with (the game's come from each strike's seed).
const PH: [f64; 5] = [0.6, 2.4, 4.1, 5.3, 1.7];
/// The crater edges' wobble the Payload, the Nuke, the Rod, the Carpet Bomb and the Convergence share (their `wob`):
/// 1 + a0 sin(3a) + a1 sin(5a) + a2 sin(9a).
fn wob(a: f64, amp: [f64; 3]) -> f64 {
    1.0 + amp[0] * (3.0 * a + PH[0]).sin() + amp[1] * (5.0 * a + PH[1]).sin() + amp[2] * (9.0 * a + PH[2]).sin()
}
/// The Payload's, the Nuke's and the Carpet Bomb's wobble (payload.rs, nuke.rs, carpet.rs `wob`).
const WOB_BOMB: [f64; 3] = [0.1, 0.06, 0.035];
/// The Rod's and the Convergence's (rod.rs, convergence.rs `wob`).
const WOB_ROD: [f64; 3] = [0.06, 0.04, 0.025];
/// lasers.rs's `bowl_rough` as a wobble of that size at most.
fn rough(a: f64, r: f32) -> f64 {
    let r = f64::from(r);
    wob(a, [0.55 * r, 0.3 * r, 0.15 * r])
}
/// The angle from b to a, in -PI..PI.
fn wrap(a: f64) -> f64 {
    (a + PI).rem_euclid(TAU) - PI
}
fn max_rim(rim: &[f32; RIM]) -> f64 {
    rim.iter().fold(0.0f32, |m, r| m.max(*r)).into()
}

fn base(key: &str, rim: [f32; RIM], shaft: bool, reach: f64, you: f64) -> Footprint {
    let flattens = catalog::entry(key).flattens;
    Footprint { rim, shaft, flattens, reach: (reach as f32).max(flattens), you: you as f32, extras: Vec::new() }
}

/// The first three lasers' strike (strike.rs's plan): the bowl `bowl_r` round, roughened by `bowl_rough`, a shaft when
/// `shaft_r` is set, the ground scorched out to the widest of `scorch`.
fn classic(l: &Laser) -> Footprint {
    let rim = rim_of(|a| f64::from(l.bowl_r) * rough(a, l.bowl_rough));
    let scorch = l.scorch.iter().map(|s| s.0).max().unwrap_or(0);
    base(l.key, rim, l.shaft_r > 0, f64::from(scorch), YOU_NEAR)
}

// ---- the strikes -------------------------------------------------------------------------------------------------
fn godly() -> Footprint {
    let mut f = classic(&lasers::GODLY);
    // (godly_aftermath: two gold rings, bowl_r + 3 and PILLAR_R round, and a hexagram joining alternate pillars)
    f.extras.push(ring(f64::from(lasers::GODLY.bowl_r + 3), false));
    f.extras.push(ring(strike::PILLAR_R, false));
    let v = |k: usize| polar(strike::PILLAR_R, strike::PILLAR_A0 + k as f64 * PI / 3.0);
    f.extras.push(Extra::Line(vec![v(0), v(2), v(4)], true));
    f.extras.push(Extra::Line(vec![v(1), v(3), v(5)], true));
    f
}

fn meteor() -> Footprint {
    let l = &lasers::METEOR;
    let rim = rim_of(|a| f64::from(l.bowl_r) * rough(a, l.bowl_rough));
    // (extinction: the ejecta land as far as 250 out)
    let mut f = base(l.key, rim, true, 250.0, YOU_NEAR);
    f.extras.push(ring(strike::MET_SPAN, true));
    // (the 72 meteors where met_where puts them; meteor_crater digs (r + 1) round, r 3, 6 or 11 by met_class)
    for i in 0..strike::MET_N {
        let (x, z, _) = strike::met_where(i, SEED);
        let r = [3.0, 6.0, 11.0][strike::met_class(i, SEED)] + 1.0;
        f.extras.push(Extra::Fill(circle(x, z, r)));
    }
    f
}

fn mothership() -> Footprint {
    let l = &lasers::MOTHERSHIP;
    let rim = rim_of(|a| f64::from(l.bowl_r) * rough(a, l.bowl_rough));
    let scorch = l.scorch.iter().map(|s| s.0).max().unwrap_or(0);
    let mut f = base(l.key, rim, true, f64::from(scorch), YOU);
    // (ms_axis: the trench runs TRENCH_L from the target away from the player; `trench`'s widest step is 7 each side)
    let hw = 7.0;
    let len = strike::TRENCH_L;
    f.extras.push(Extra::Fill(vec![pt(-hw, 0.0), pt(hw, 0.0), pt(hw, -len), pt(-hw, -len)]));
    f.extras.push(Extra::Word(pt(hw + 10.0, -0.6 * len), "TRENCH"));
    f
}

fn downfall() -> Footprint {
    use strike::{DF_CRATER_R, DF_MIN, DF_NEAR, DF_XP, ms_half_w};
    let you = YOU;
    // (DfGeo, the default approach from ahead: the ship comes about broadside on, its bow to the player's right (`hf`),
    // and comes to rest with its stern's pivot `df_reach` downrange of the target, away from the player. The hull runs
    // from -560 to 560 along itself, its pivot at DF_XP, ms_half_w(x) to each side: 250, narrowing over its last 220 to
    // 70 at the bow (its sponsons, 32 more over 140 in two places, left out of the outline). The black hole takes the
    // hull at the end and leaves the land under it crushed to a shallow valley, the outline drawn here; df_berms heaps the
    // ground it shoved aside along both its sides, df_berm_h's pressure ridge 52 out from its edge, from 80 behind the
    // pivot to DF_BERM_END (990) along; the black hole's crater, DF_CRATER_R round, its four spiral arms from 86 out to
    // 150 (df_hole_arms) and its shaft to bedrock are where the stern rests.)
    let py = -(DF_NEAR - you).max(DF_MIN);
    let at = |x: f64, z: f64| pt(x - DF_XP, py + z);
    let (stern, bow, neck) = (-560.0, 560.0, 340.0);
    let w = ms_half_w(stern);
    let wb = ms_half_w(bow);
    let hull = vec![at(stern, -w), at(neck, -w), at(bow, -wb), at(bow, wb), at(neck, w), at(stern, w)];
    let mut f = base("downfall", [0.0; RIM], false, 0.0, you);
    f.extras.push(Extra::Fill(hull));
    // (the berms' ridge, along each side, following the bow's taper)
    for side in [-1.0, 1.0] {
        let e = 52.0;
        let end = 990.0 + DF_XP;
        f.extras.push(Extra::Line(vec![at(-80.0 + DF_XP, side * (w + e)), at(neck, side * (w + e)), at(end, side * (ms_half_w(end) + e))], false));
    }
    f.extras.push(Extra::Word(at(180.0, 0.0), "WRECK"));
    // (the black hole's crater where the stern rests, its arms and its shaft)
    let (hx, hy) = (0.0, py);
    f.extras.push(Extra::Fill(outline(hx, hy, 48, |a| DF_CRATER_R * rough(a, lasers::DOWNFALL.bowl_rough))));
    for arm in 0..4 {
        let a0 = PH[0] + f64::from(arm) * PI / 2.0;
        // (drawn from the crater's edge out, where they show)
        let pts = (0..=8).map(|k| {
            let rr = DF_CRATER_R + (150.0 - DF_CRATER_R) * f64::from(k) / 8.0;
            let a = a0 + (rr / 86.0).ln() * 2.6;
            pt(hx + rr * a.cos(), hy + rr * a.sin())
        });
        f.extras.push(Extra::Line(pts.collect(), false));
    }
    f.extras.push(Extra::Fill(circle(hx, hy, f64::from(lasers::DOWNFALL.shaft_r))));
    f
}

fn planetkiller() -> Footprint {
    use strike::{PK_BOWL, PK_CHAR, PK_CRACKS, PK_RIM, PK_SHAFT};
    // (pk_depth: the edge PK_BOWL round, wandering 7% and 3% more; drawn with a fixed wobble of that size)
    let edge = |a: f64| PK_BOWL * wob(a, [0.05, 0.02, 0.03]);
    let rim = rim_of(edge);
    let mut f = base("planetkiller", rim, true, PK_CHAR, clear_of(strike::PK_BLAST));
    // (pk_depth0's walls: from the edge in to the floor's edge, PK_FLOOR of PK_BOWL, falling PK_WALL_D (60) in terraces,
    // the depth there 60 (1 - u^2); a contour 30 down, and the floor's own edge, 60 down; the floor sagging on to 80 at
    // the open shaft's lip, PK_SHAFT round, which drops to bedrock)
    let (floor, wall) = (strike::PK_FLOOR / PK_BOWL, strike::PK_WALL_D);
    for d in [30.0, wall] {
        let k = floor + (1.0 - floor) * (1.0 - d / wall).sqrt();
        f.extras.push(Extra::Line(outline(0.0, 0.0, RIM, |a| edge(a) * k), true));
    }
    f.extras.push(Extra::Fill(circle(0.0, 0.0, PK_SHAFT)));
    // (pk_rim heaps the broken rim out to PK_BLAST, the flattened ring the wheel draws)
    // (the twelve chasms, from PK_RIM out along pk_crack's heading for its length past it (110 to 160), pk_fissure's
    // half-width 1 + 4.5 of the way left, so 5.5 by the crater and 1 at the end; their wander, under 0.06 radians
    // either way every PK_SEG, left out)
    for i in 0..PK_CRACKS {
        let (a, len) = strike::pk_crack(i, SEED);
        let (c, s) = (a.cos(), a.sin());
        let p = |r: f64, h: f64| pt(r * c - h * s, r * s + h * c);
        let r0 = PK_RIM.min(edge(a) - 6.0);
        f.extras.push(Extra::Fill(vec![p(r0, -5.5), p(PK_RIM + len, -1.0), p(PK_RIM + len, 1.0), p(r0, 5.5)]));
    }
    f
}

fn crystalbloom() -> Footprint {
    use strike::crystal::{CB_BOWL, CB_CRACKS, CB_N, CB_STREW, CB_WELL, cb_break, cb_crack, cb_crack_a, cb_form, cb_place};
    let l = &lasers::CRYSTAL_BLOOM;
    let rim = rim_of(|a| CB_BOWL * rough(a, l.bowl_rough));
    let mut f = base(l.key, rim, true, CB_STREW, YOU);
    // (the well to bedrock where the heart stood, CB_WELL round)
    f.extras.push(Extra::Fill(outline(0.0, 0.0, 32, |_| CB_WELL)));
    // (the nine fissures, from the crater's edge out to cb_crack's reach, along cb_crack_a's path at four points (its
    // short ripple, 0.04 radians, smoothed away))
    for i in 0..CB_CRACKS {
        let (a0, end) = cb_crack(i, SEED);
        let r0 = CB_BOWL * rough(a0, l.bowl_rough);
        let pts = (0..=3).map(|j| {
            let r = r0 + (end - r0) * f64::from(j) / 3.0;
            polar(r, cb_crack_a(i, r, SEED))
        });
        f.extras.push(Extra::Line(pts.collect(), false));
    }
    // (the stumps: every spire cb_break leaves standing, where cb_place stands it, half its radius (cb_stump's CB_STUMP),
    // as a crystal seen from above: a pointed shard along the way it leans (cb_form's heading), its ridge down the middle)
    for i in 0..CB_N {
        let p = cb_place(i, SEED);
        if cb_break(i, SEED, p[3])[0] <= 0.0 {
            continue;
        }
        let fm = cb_form(i, SEED, p);
        let r = fm[0] * 0.5;
        let (c, s) = (fm[2].cos(), fm[2].sin());
        let q = |u: f64, v: f64| pt(p[0] + r * (u * c - v * s), p[1] + r * (u * s + v * c));
        f.extras.push(Extra::Fill(vec![q(1.9, 0.0), q(0.2, 0.8), q(-0.9, 0.0), q(0.2, -0.8)]));
        f.extras.push(Extra::Line(vec![q(-0.9, 0.0), q(1.9, 0.0)], false));
    }
    // (the three longest lengths of spire lying where they came down (cb_lying): long thin shapes along how they lie)
    for (x, z, ax, len, wid) in cb_lying(3) {
        let (c, s) = (ax.cos(), ax.sin());
        let (h, w) = (len / 2.0, wid / 2.0);
        let q = |u: f64, v: f64| pt(x + u * c - v * s, z + u * s + v * c);
        f.extras.push(Extra::Fill(vec![q(-h, -w), q(h - w, -w), q(h, 0.0), q(h - w, w), q(-h, w)]));
    }
    f
}

/// The Crystal Bloom's `n` longest pieces lying where they came down for SEED, as the pass lays them (`CbChunk::rest`:
/// shrunk by CB_LAND_SCALE, turned as they tumbled), longest over the ground first: each one's middle (x, z off the
/// target), the bearing of its long axis over the ground, its length over the ground and its width.
fn cb_lying(n: usize) -> Vec<(f64, f64, f64, f64, f64)> {
    use strike::crystal::{CB_LAND_SCALE, cb_chunks, rot_axis};
    let mut v: Vec<(f64, f64, f64, f64, f64)> = cb_chunks(SEED)
        .iter()
        .map(|c| {
            let (p, _) = c.rest();
            let ax = rot_axis(c.a, c.spin.0, c.spin.1 * c.tl);
            (p[0], p[2], ax[2].atan2(ax[0]), c.len * CB_LAND_SCALE * ax[0].hypot(ax[2]), c.wid * CB_LAND_SCALE)
        })
        .collect();
    v.sort_by(|a, b| b.3.total_cmp(&a.3));
    v.truncate(n);
    v
}

fn sinkhole() -> Footprint {
    use strike::sinkhole::SH_R;
    // (ShGeo::rim, its four phases fixed)
    let rim = rim_of(|a| SH_R * (1.0 + 0.07 * (3.0 * a + PH[0]).sin() + 0.04 * (5.0 * a + PH[1]).sin() + 0.025 * (11.0 * a + PH[2]).sin() + 0.012 * (23.0 * a + PH[3]).sin()));
    let reach = max_rim(&rim);
    base("sinkhole", rim, true, reach, YOU)
}

fn payload() -> Footprint {
    use strike::payload::{PL_BAND, PL_CHAR, PL_CRATER_R, PL_FLAT, PL_RIM, PL_RUBBLE};
    let rim = rim_of(|a| PL_CRATER_R * wob(a, WOB_BOMB));
    let mut f = base("payload", rim, false, (PL_FLAT + PL_BAND).max(PL_CHAR).max(PL_RUBBLE), YOU);
    f.extras.push(band(PL_FLAT, PL_FLAT + PL_BAND));
    f.extras.push(ring(PL_RIM * PL_CRATER_R, true));
    f
}

fn nuke() -> Footprint {
    use strike::nuke::{NK_BAND, NK_CRATER_R, NK_FLASH, NK_FLAT, NK_RIM};
    let rim = rim_of(|a| NK_CRATER_R * wob(a, WOB_BOMB));
    // (its flash scorches what faces the fireball out to NK_FLASH: the furthest it marks the land)
    let mut f = base("nuke", rim, false, f64::from(NK_FLASH), clear_of(NK_FLAT));
    f.extras.push(band(NK_FLAT, NK_FLAT + NK_BAND));
    f.extras.push(ring(NK_RIM * NK_CRATER_R, true));
    f
}

fn rod() -> Footprint {
    use strike::rod::{RD_BAND, RD_CRATER_R, RD_FLAT, RD_HEAVE_R, RD_RIM, RD_ROD_R2, RD_RUBBLE};
    let rim = rim_of(|a| RD_CRATER_R * wob(a, WOB_ROD));
    let mut f = base("rod", rim, false, RD_RUBBLE.max(RD_FLAT + RD_BAND), clear_of(RD_FLAT));
    f.extras.push(band(RD_FLAT, RD_FLAT + RD_BAND));
    f.extras.push(ring(RD_RIM * RD_CRATER_R, true));
    f.extras.push(ring(RD_HEAVE_R, false));
    // (the rod left standing: rd_rod_col's cells within RD_ROD_R2, squared, of its axis)
    f.extras.push(Extra::Fill(circle(0.0, 0.0, f64::from(RD_ROD_R2).sqrt())));
    f
}

fn supercell() -> Footprint {
    use strike::storm::{FC_R, FC_RIM, FC_SCORCH, SC_REACH};
    // (the finale's crater FC_R round, its edge wandering a tenth either way: `wob`, 0.9 to 1.1)
    let rim = rim_of(|a| FC_R * rough(a, 0.1));
    let mut f = base("supercell", rim, false, FC_SCORCH.max(SC_REACH), YOU);
    f.extras.push(ring(FC_R + FC_RIM, true));
    // (the bolts come down out to SC_REACH)
    f.extras.push(ring(SC_REACH, true));
    f
}

fn hurricane() -> Footprint {
    use strike::hurricane::{HU_DIG0, HU_DIG1, HU_R_LIFT, HU_R_PLANTS, HU_R_W};
    let mut f = base("hurricane", [0.0; RIM], false, HU_R_PLANTS, YOU);
    // (the land's own top torn up from HU_DIG0 to HU_DIG1; the calm eye; the eyewall; everything built gone to HU_R_LIFT)
    f.extras.push(band(HU_DIG0, HU_DIG1));
    f.extras.push(ring(strike::HU_R_EYE, true));
    f.extras.push(ring(HU_R_W, false));
    f.extras.push(ring(HU_R_LIFT, false));
    f.extras.push(Extra::Word((0.0, 0.0), "EYE"));
    f
}

fn tsunami() -> Footprint {
    use strike::tsunami::{TS_HALF, TS_UP};
    let you = 300.0;
    // (TsGeo: the wave moves from the target towards the player; its land work runs from TS_UP upstream of the target
    // to `send`, 160 past the player and at most 720 past the target, TS_HALF either side)
    let target = Target { block: [0, 0, 0], point: [0.5, 1.0, 0.5] };
    let send = strike::TsGeo::new(&target, [0.5, 1.0, 0.5 + you], 0.0).send;
    let mut f = base("tsunami", [0.0; RIM], false, TS_HALF, you);
    f.extras.push(Extra::Fill(vec![pt(-TS_HALF, -TS_UP), pt(TS_HALF, -TS_UP), pt(TS_HALF, send), pt(-TS_HALF, send)]));
    f.extras.push(Extra::Word(pt(0.0, -0.6 * TS_UP), "SWATH"));
    f
}

fn fold() -> Footprint {
    use strike::fold::{FD_N, FdWedge, fd_wedge};
    use strike::fold_land::{FD_RUBBLE, FD_SHAFT};
    // (Shape::edge: the crease pattern's fourth ring, chord by chord; the pattern turned 0)
    let rim = rim_of(|a| 1.0 / fd_wedge(a, 0.0).ix(3));
    let mut f = base("fold", rim, true, FD_RUBBLE, clear_of(strike::fold_land::FD_FLAT));
    f.extras.push(ring(FD_SHAFT, false));
    // (the twelve creases across the crater, and the first three rings' chords between them)
    for k in 0..FD_N {
        f.extras.push(Extra::Line(vec![(0.0, 0.0), polar(FdWedge::node(k, 3), FdWedge::bearing(k, 0.0))], false));
    }
    for i in 0..3 {
        f.extras.push(Extra::Line((0..FD_N).map(|k| polar(FdWedge::node(k, i), FdWedge::bearing(k, 0.0))).collect(), true));
    }
    f
}

fn supervolcano() -> Footprint {
    use strike::vc_land::{VC_FAR, VC_IGN, VC_RING_F};
    // (vc_land.rs's `edge`, its five phases fixed)
    let rim = rim_of(|a| {
        VC_RING_F + 9.0 * (3.0 * a + PH[0]).sin() + 7.0 * (5.0 * a + PH[1]).sin() + 4.5 * (11.0 * a + PH[2]).sin() + 2.5 * (23.0 * a + PH[3]).sin()
            - 12.0 * (7.0 * a + PH[4]).sin().abs()
    });
    // (the dust goes on to VC_FAR wherever the land is loaded; the deposit's edge is VC_IGN)
    let mut f = base("supervolcano", rim, false, VC_FAR, strike::volcano::VC_NEAR);
    f.extras.push(ring(VC_IGN, true));
    f
}

/// The Sky Breaks' panes where `sb_shards` lays them for SEED with the player YOU from the target: their sites, and
/// their corners from their middles. `sb_panes_are_the_plans` holds it to the plan.
const SB_PANES: [([f64; 2], &[[f64; 2]]); 7] = [
    ([-42.48, -156.44], &[[-54.67, -40.27], [41.35, -30.20], [43.62, 38.16], [-24.64, 40.17]]),
    ([203.84, -59.79], &[[57.27, -32.04], [29.31, 9.28], [-48.91, 23.36], [-58.07, 7.88]]),
    ([-235.27, -16.49], &[[-61.69, 28.51], [-21.68, -34.33], [48.18, -26.12], [44.08, 25.37]]),
    ([-119.87, -66.78], &[[-37.73, 20.50], [15.79, -42.34], [30.92, -27.49], [1.51, 36.12]]),
    ([242.59, 99.87], &[[72.80, 6.37], [22.63, 31.00], [-54.36, -6.29], [-63.54, -34.19]]),
    ([86.15, -47.43], &[[5.95, -31.70], [36.53, 7.38], [-20.56, 27.14], [-30.93, -1.30]]),
    ([-152.17, 84.43], &[[-37.93, 40.21], [-18.82, -12.18], [31.03, -29.72], [37.47, -8.48]]),
];

fn skybreak() -> Footprint {
    use strike::sb_hand::{SB_BOWL, SB_RIM, SB_SC};
    // (sb_hand.rs's bowl: SB_BOWL[0] along the back of the fist, which faces side on to the player, SB_BOWL[1] across,
    // times SB_SC; ragged by a tenth)
    let (ax, ay) = (SB_BOWL[0] * SB_SC, SB_BOWL[1] * SB_SC);
    let rim = rim_of(|a| ax * ay / ((ay * a.cos()).powi(2) + (ax * a.sin()).powi(2)).sqrt() * rough(a, 0.1));
    let mut f = base("skybreak", rim, false, catalog::skybreak_flat(), YOU);
    f.extras.push(ring(SB_RIM * ay, true));
    for (site, poly) in SB_PANES {
        f.extras.push(Extra::Fill(poly.iter().map(|v| pt(site[0] + v[0], site[1] + v[1])).collect()));
    }
    f
}

fn carpetbomb() -> Footprint {
    let you = YOU;
    // (CpGeo: the stick for SEED, the last bomb on the target. Carpet.rs's `Blast`: a crater 12.5 a size round (21 for the
    // last), the grass charred to 55 a size (110 for the last); the edge's wobble `wob`)
    let g = strike::carpet::CpGeo::new(SEED, [0.0, 0.0, you]);
    let n = strike::carpet::CP_N;
    let last = g.bombs[n - 1];
    let big = |b: usize| b == n - 1;
    let crater = |b: usize| g.bombs[b].s * if big(b) { 21.0 } else { 12.5 };
    let char_r = |b: usize| g.bombs[b].s * if big(b) { 110.0 } else { 55.0 };
    let rim = rim_of(|a| {
        let p = (last.x + crater(n - 1) * wob(a, WOB_BOMB) * a.cos(), last.z + crater(n - 1) * wob(a, WOB_BOMB) * a.sin());
        p.0.hypot(p.1)
    });
    let reach = (0..n).map(|b| g.bombs[b].x.hypot(g.bombs[b].z) + char_r(b)).fold(0.0, f64::max);
    let mut f = base("carpetbomb", rim, false, reach, you);
    f.extras.push(Extra::Line((0..n).map(|b| pt(g.bombs[b].x, g.bombs[b].z)).collect(), false));
    for b in 0..n - 1 {
        let r = crater(b);
        f.extras.push(Extra::Fill(outline(g.bombs[b].x, g.bombs[b].z, 24, |a| r * wob(a + b as f64, WOB_BOMB))));
    }
    f
}

fn worldeater() -> Footprint {
    use strike::we_land::TR_W;
    use strike::we_path::{WE_SIGN, WE_SPAN, we_dir_rule};
    use strike::worldeater::{R_BITE, R_BREACH, RF_BITE};
    let you = YOU;
    // (drawn as the scripted take: the hunt's arches follow the player. we_geo: the breach on the target, the dive hole
    // WE_SPAN along `dir`, across the player's view; the wormsign's run from WE_SIGN back the other way, its land sinking
    // into a trench TR_W each side. we_land.rs's `Hole`: the breach heaps its rim out to 112 and fells to 120; a dive
    // fells to 80 (worldeater.rs's `heap(.., 80.0, ..)`))
    let dir = we_dir_rule([0.0, 0.0, you], SEED as u32);
    let d = (dir[0] * WE_SPAN, dir[1] * WE_SPAN);
    let w0 = (-dir[0] * WE_SIGN, -dir[1] * WE_SIGN);
    let side = (-dir[1] * TR_W, dir[0] * TR_W);
    let mut f = base("worldeater", rim_of(|_| R_BREACH), true, 120.0, you);
    f.extras.push(Extra::Fill(vec![pt(w0.0 + side.0, w0.1 + side.1), pt(side.0, side.1), pt(-side.0, -side.1), pt(w0.0 - side.0, w0.1 - side.1)]));
    f.extras.push(Extra::Word(pt(0.55 * w0.0, 0.55 * w0.1 - TR_W - 12.0), "TRENCH"));
    f.extras.push(ring(112.0, true));
    f.extras.push(Extra::Fill(circle(d.0, d.1, R_BITE)));
    f.extras.push(Extra::Ring(pt(d.0, d.1), RF_BITE as f32, true));
    f.extras.push(Extra::Ring(pt(d.0, d.1), 80.0, true));
    f
}

fn convergence() -> Footprint {
    use strike::convergence::{CV_BAND, CV_CRATER_R, CV_FLAT, CV_RIM, CV_RUBBLE};
    let rim = rim_of(|a| CV_CRATER_R * wob(a, WOB_ROD));
    let mut f = base("convergence", rim, false, CV_RUBBLE, clear_of(CV_FLAT));
    f.extras.push(band(CV_FLAT, CV_FLAT + CV_BAND));
    f.extras.push(ring(CV_RIM * CV_CRATER_R, true));
    // (cv_seam: the seam through the target along the line from the player to it, one half Nether, one the Aether)
    f.extras.push(Extra::Line(vec![pt(0.0, -CV_RUBBLE), pt(0.0, CV_RUBBLE)], false));
    f
}

fn earthquake() -> Footprint {
    use strike::earthquake::{EQ_CAP, EQ_DN_E1, EQ_DN_E2, EQ_SEG, EQ_UP_E1, EQ_UP_E2, EQ_UP_E3};
    let you = YOU;
    // (EqPlates for SEED, the player YOU south of the target: the main fault through the target heading for the player,
    // passing them on the side that rises (v > 0); the zone a capsule EQ_CAP * reach long each way and reach round,
    // cut into seven bands across the fault and three segments along it. Drawn in fault coordinates without the land's
    // bend (`bent`, some 18 blocks), through `world_of`.)
    let target = Target { block: [0, 0, 0], point: [0.5, 1.0, 0.5] };
    let pl = strike::eq_plates(&target, [0.5, 1.0, you + 0.5], SEED, true);
    let r = f64::from(pl.reach);
    let w = |u: f64, v: f64| {
        let p = pl.world_of([u as f32, v as f32]);
        pt(p[0], p[1])
    };
    let cap = f64::from(EQ_CAP) * r;
    let half = |v: f64| cap + (r * r - v * v).max(0.0).sqrt();
    let uz = (f64::from(EQ_CAP) + 1.07) * r;
    let mut f = base("earthquake", [0.0; RIM], false, uz, you);
    let mut zone = Vec::new();
    for k in 0..=24 {
        let a = -PI / 2.0 + PI * f64::from(k) / 24.0;
        zone.push(w(cap + r * a.cos(), r * a.sin()));
    }
    for k in 0..=24 {
        let a = PI / 2.0 + PI * f64::from(k) / 24.0;
        zone.push(w(-cap + r * a.cos(), r * a.sin()));
    }
    f.extras.push(Extra::Line(zone, true));
    for e in [EQ_UP_E1, EQ_UP_E2, EQ_UP_E3, -EQ_DN_E1, -EQ_DN_E2] {
        let v = f64::from(e) * r;
        f.extras.push(Extra::Line(vec![w(-half(v), v), w(half(v), v)], false));
    }
    for s in [-1.0, 1.0] {
        let u = s * f64::from(EQ_SEG) * r;
        let vm = (r * r - (u.abs() - cap).powi(2)).max(0.0).sqrt();
        f.extras.push(Extra::Line(vec![w(u, -vm), w(u, vm)], false));
    }
    // (the main fault, from the rim on the far side to `crack_end`, past the zone towards the player)
    f.extras.push(Extra::Line(vec![w(-uz, 0.0), w(f64::from(pl.crack_end), 0.0)], false));
    f.extras.push(Extra::Word(w(-0.5 * r, 0.1 * r), "RISES 54"));
    f.extras.push(Extra::Word(w(-0.5 * r, -0.12 * r), "DROPS 38"));
    f.extras.push(Extra::Word(w(-uz * 0.92, -0.05 * r), "FAULT"));
    f
}

fn sixstars() -> Footprint {
    use strike::sixstars::{SS_BAND, SS_BURN, SS_FLAT, SS_IN, SS_RUBBLE, SS_TIP, star_edge};
    // (Shape: five points, the first along `yaw`, away from the player; the edge wandering a little)
    let yaw = -PI / 2.0;
    let edge = |a: f64| {
        let rel = (a - yaw).rem_euclid(TAU);
        let k = (rel / (TAU / 5.0)).round();
        star_edge((rel - k * TAU / 5.0).abs(), SS_TIP, SS_IN)
    };
    let rim = rim_of(|a| edge(a) * (1.0 + 0.025 * (3.0 * a + PH[0]).sin()));
    let mut f = base("sixstars", rim, false, SS_RUBBLE, clear_of(SS_FLAT));
    f.extras.push(band(SS_FLAT, SS_FLAT + SS_BAND));
    // (the black band out to SS_BURN of the edge)
    let pts = (0..RIM * 2).map(|i| {
        let a = i as f64 * TAU / (RIM * 2) as f64;
        polar(SS_BURN * edge(a), a)
    });
    f.extras.push(Extra::Line(pts.collect(), true));
    f
}

/// The Colossi's statues' blocks: each one's box (x0, z0, x1, z1, inclusive) from the target's block, as colossi.rs's
/// `corner` and the statues' `pgrid` and `pshift` lay them. `colossi_statues_are_the_assets` holds it to statues.bin.
const CL_STATUES: [[i32; 4]; 5] = [[-56, -404, 58, -252], [248, -155, 360, -61], [144, 176, 230, 349], [-225, 192, -151, 329], [-374, -170, -238, -42]];

fn colossi() -> Footprint {
    use strike::colossi::{BD_R, BD_SNAP, CR_LOBE, CR_LOBE_W, CRATER_R, RING_DEG};
    // (Crater: CRATER_R round, pulled out in lobes along the five blows (CR_LOBE times 0.6 to 1, here its middle, 0.8),
    // each with a smaller one beside it; the edge wandering 9%)
    let main = RING_DEG.map(|d| d.to_radians());
    let rim = rim_of(|a| {
        let l: f64 = (0..5)
            .map(|k| {
                let da = wrap(a - main[k]) / CR_LOBE_W;
                let db = (wrap(a - main[k]) - 0.28 * if k % 2 == 0 { 1.0 } else { -1.0 }) / (0.6 * CR_LOBE_W);
                0.8 * CR_LOBE * ((-da * da).exp() + 0.45 * (-db * db).exp())
            })
            .sum();
        CRATER_R * (1.0 + l) * wob(a, [0.05, 0.03, 0.01])
    });
    let mut f = base("colossi", rim, false, BD_R, clear_of(catalog::colossi_flat()));
    f.extras.push(band(catalog::colossi_flat(), CRATER_R + BD_SNAP));
    // (the fissures towards the giants' blows, from 8 out to CRATER_R + 100)
    for a in main {
        f.extras.push(Extra::Line(vec![polar(8.0, a), polar(CRATER_R + 100.0, a)], false));
    }
    for b in CL_STATUES {
        let (x0, z0, x1, z1) = (f64::from(b[0]), f64::from(b[1]), f64::from(b[2] + 1), f64::from(b[3] + 1));
        f.extras.push(Extra::Fill(vec![pt(x0, z0), pt(x1, z0), pt(x1, z1), pt(x0, z1)]));
    }
    f
}

/// The Unloading's hole: the real chunks (unloading.rs's `ul_real`, for the one seed `SEED`) and the last chunk, (0, 0),
/// standing in their middle, each chunk a square 16 blocks a side, the target in the last chunk's middle (chunk (i, j)
/// spans 16 i - 8 to 16 i + 8 across, 16 j - 8 to 16 j + 8 towards the player).
fn ul_hole() -> std::collections::HashSet<(i32, i32)> {
    let mut real: std::collections::HashSet<(i32, i32)> = strike::ul_real(SEED as u32).into_iter().map(|(i, j, _)| (i, j)).collect();
    real.insert((0, 0));
    real
}
/// How coarse the hub draws the Unloading's hole, in chunks: 1, every chunk as it goes; 2, on a grid of 2 by 2 chunks
/// (a square of the grid in if two or more of its chunks are), for drawing only. 1 is the default.
pub const UL_HUB_GRAIN: i32 = 1;
/// The most the hub moves a corner of the hole's outline to keep each step square on its square-root scale, in shares
/// of the view's radius (where the scale squeezes along the radius twice what it does across it, near 45 degrees, a
/// step drawn between its true corners leans by up to 20 degrees).
#[cfg(test)]
const UL_SQUARED: f32 = 0.04;
/// The hole as drawn, in squares of `grain` chunks (square (I, J) the chunks grain I to grain I + grain - 1 across, the
/// same down): every square of the hole, and every square the hole closes round (chunks left standing inside it are
/// drawn as the hole, so its outline is its outer edge alone).
fn ul_hole_drawn(grain: i32) -> std::collections::HashSet<(i32, i32)> {
    use std::collections::{HashMap, HashSet};
    let hole = ul_hole();
    let mut count: HashMap<(i32, i32), i32> = HashMap::new();
    for &(i, j) in &hole {
        *count.entry((i.div_euclid(grain), j.div_euclid(grain))).or_default() += 1;
    }
    let need = if grain == 1 { 1 } else { (grain * grain + 1) / 2 };
    let cells: HashSet<(i32, i32)> = count.into_iter().filter(|&(_, n)| n >= need).map(|(c, _)| c).collect();
    // (what the outside reaches, side to side, from a frame one square round the hole: the rest is in it)
    let lo = cells.iter().fold((i32::MAX, i32::MAX), |m, c| (m.0.min(c.0), m.1.min(c.1)));
    let hi = cells.iter().fold((i32::MIN, i32::MIN), |m, c| (m.0.max(c.0), m.1.max(c.1)));
    let (lo, hi) = ((lo.0 - 1, lo.1 - 1), (hi.0 + 1, hi.1 + 1));
    let mut out: HashSet<(i32, i32)> = HashSet::new();
    let mut todo = vec![lo];
    while let Some(c) = todo.pop() {
        if c.0 < lo.0 || c.1 < lo.1 || c.0 > hi.0 || c.1 > hi.1 || cells.contains(&c) || !out.insert(c) {
            continue;
        }
        todo.extend([(c.0 + 1, c.1), (c.0 - 1, c.1), (c.0, c.1 + 1), (c.0, c.1 - 1)]);
    }
    (lo.0..=hi.0).flat_map(|i| (lo.1..=hi.1).map(move |j| (i, j))).filter(|c| !out.contains(c)).collect()
}
/// The outline of a set of squares `size` chunks a side (square (i, j) from chunk corner (size i, size j)), square edge
/// by square edge, as closed loops of corners in blocks, going round anticlockwise in x and y, only the corners where it
/// turns. Where two squares touch only at a corner it turns there towards the other (clockwise), so the outline runs on
/// round both as one loop touching itself at that corner, never two loops side by side.
fn chunk_outline(cells: &std::collections::HashSet<(i32, i32)>, size: i32) -> Vec<Vec<(i32, i32)>> {
    use std::collections::HashMap;
    // every square's edges, anticlockwise, in square corners; an edge two squares share goes both ways and cancels
    let mut next: HashMap<(i32, i32), Vec<(i32, i32)>> = HashMap::new();
    for &(i, j) in cells {
        for (a, b, n) in [((i, j), (i + 1, j), (i, j - 1)), ((i + 1, j), (i + 1, j + 1), (i + 1, j)), ((i + 1, j + 1), (i, j + 1), (i, j + 1)), ((i, j + 1), (i, j), (i - 1, j))] {
            if !cells.contains(&n) {
                next.entry(a).or_default().push(b);
            }
        }
    }
    // (the way on from `at`, come in from `from`: the one turning furthest clockwise)
    let take = |next: &mut HashMap<(i32, i32), Vec<(i32, i32)>>, from: (i32, i32), at: (i32, i32)| {
        let outs = next.get_mut(&at)?;
        let din = (at.0 - from.0, at.1 - from.1);
        let turn = |o: &(i32, i32)| {
            let d = (o.0 - at.0, o.1 - at.1);
            // (clockwise -1, straight 0, anticlockwise 1, back 2)
            let cross = din.0 * d.1 - din.1 * d.0;
            let dot = din.0 * d.0 + din.1 * d.1;
            if cross < 0 { -1 } else if cross > 0 { 1 } else if dot > 0 { 0 } else { 2 }
        };
        let k = (0..outs.len()).min_by_key(|&k| turn(&outs[k]))?;
        let out = outs.swap_remove(k);
        if outs.is_empty() {
            next.remove(&at);
        }
        Some(out)
    };
    let mut loops = Vec::new();
    while let Some(&start) = next.keys().min() {
        let first = next.get_mut(&start).and_then(Vec::pop).unwrap();
        if next.get(&start).is_some_and(Vec::is_empty) {
            next.remove(&start);
        }
        let mut lp = vec![start];
        let (mut prev, mut at) = (start, first);
        while at != start {
            lp.push(at);
            let Some(n) = take(&mut next, prev, at) else { break };
            (prev, at) = (at, n);
        }
        let n = lp.len();
        let turns: Vec<(i32, i32)> = (0..n)
            .filter(|&k| {
                let (p, c, q) = (lp[(k + n - 1) % n], lp[k], lp[(k + 1) % n]);
                (c.0 - p.0) * (q.1 - c.1) - (c.1 - p.1) * (q.0 - c.0) != 0
            })
            .map(|k| (lp[k].0 * 16 * size - 8, lp[k].1 * 16 * size - 8))
            .collect();
        loops.push(turns);
    }
    loops
}

/// The Unloading: no round rim (`rim` all zero) but the hole as the chunks it deletes, stepped on the chunk grid
/// (`ul_hole_drawn` at `UL_HUB_GRAIN`, `chunk_outline`): its outer edge alone (chunks left standing inside it drawn as
/// the hole), filled a few squares of a row at a time (so no piece folds over its middle where the ragged rim notches
/// it, nor on the view's square-root scale) and outlined as a filled shape is; to bedrock everywhere but the last
/// chunk, which stands in its middle (outlined); nothing past the hole is marked. `flattens` is the catalog's: UL_RC
/// chunks.
fn unloading() -> Footprint {
    unloading_at(UL_HUB_GRAIN)
}
pub(crate) fn unloading_at(grain: i32) -> Footprint {
    let hole = ul_hole_drawn(grain);
    let loops = chunk_outline(&hole, grain);
    let reach = loops.iter().flatten().map(|&(x, y)| f64::from(x).hypot(f64::from(y))).fold(0.0, f64::max);
    // (the player in the hole, where the void catches whoever its chunks go from under)
    let mut f = base("unloading", [0.0; RIM], false, reach, 150.0);
    // (a row's squares side by side, UL_RUN chunks at most to a piece and spanning at most UL_SPAN radians seen from
    // the target: longer or wider, a piece folds on the view's square-root scale)
    const UL_RUN: i32 = 4;
    const UL_SPAN: f64 = 0.4;
    let side = 16 * grain;
    let corners = |i0: i32, i1: i32, j: i32| [(i0 * side - 8, j * side - 8), ((i1 + 1) * side - 8, j * side - 8), ((i1 + 1) * side - 8, (j + 1) * side - 8), (i0 * side - 8, (j + 1) * side - 8)].map(|(x, y)| (f64::from(x), f64::from(y)));
    let span = |i0: i32, i1: i32, j: i32| {
        let c = corners(i0, i1, j);
        let mut most: f64 = 0.0;
        for a in c {
            for b in c {
                let cos = (a.0 * b.0 + a.1 * b.1) / (a.0.hypot(a.1) * b.0.hypot(b.1));
                most = most.max(cos.clamp(-1.0, 1.0).acos());
            }
        }
        most
    };
    let mut cells: Vec<(i32, i32)> = hole.into_iter().collect();
    cells.sort_by_key(|&(i, j)| (j, i));
    let mut pieces = Vec::new();
    let mut k = 0;
    while k < cells.len() {
        let (i0, j) = cells[k];
        let mut i1 = i0;
        while k + 1 < cells.len() && cells[k + 1] == (i1 + 1, j) && (i1 - i0 + 2) * grain <= UL_RUN && span(i0, i1 + 1, j) <= UL_SPAN {
            k += 1;
            i1 += 1;
        }
        pieces.push(corners(i0, i1, j).map(|(x, y)| pt(x, y)).to_vec());
        k += 1;
    }
    let outlines = loops.into_iter().map(|lp| lp.into_iter().map(|(x, y)| pt(f64::from(x), f64::from(y))).collect()).collect();
    f.extras.push(Extra::Region(pieces, outlines));
    f.extras.push(Extra::Line(vec![pt(8.0, 8.0), pt(-8.0, 8.0), pt(-8.0, -8.0), pt(8.0, -8.0)], true));
    f
}

/// A laser's footprint by its key; an unknown key gets a plain disc from its `bowl_r` and no extras.
pub fn footprint(key: &str) -> Footprint {
    match key {
        "plasma" => classic(&lasers::PLASMA),
        "godly" => godly(),
        "blackhole" => classic(&lasers::BLACK_HOLE),
        "meteor" => meteor(),
        "mothership" => mothership(),
        "downfall" => downfall(),
        "planetkiller" => planetkiller(),
        "crystalbloom" => crystalbloom(),
        "sinkhole" => sinkhole(),
        "payload" => payload(),
        "nuke" => nuke(),
        "rod" => rod(),
        "supercell" => supercell(),
        "hurricane" => hurricane(),
        "tsunami" => tsunami(),
        "fold" => fold(),
        "supervolcano" => supervolcano(),
        "skybreak" => skybreak(),
        "carpetbomb" => carpetbomb(),
        "worldeater" => worldeater(),
        "convergence" => convergence(),
        "earthquake" => earthquake(),
        "sixstars" => sixstars(),
        "colossi" => colossi(),
        "unloading" => unloading(),
        _ => {
            let r = LASERS.iter().find(|l| l.key == key).map_or(0.0, |l| l.bowl_r as f32);
            let flattens = catalog::entry(key).flattens;
            Footprint { rim: [r; RIM], shaft: false, flattens, reach: flattens.max(r), you: YOU as f32, extras: Vec::new() }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn all() -> Vec<(&'static str, Footprint)> {
        LASERS.iter().map(|l| (l.key, footprint(l.key))).collect()
    }

    #[test]
    fn every_laser_has_its_own_footprint() {
        for l in LASERS {
            assert!(catalog::KNOWN.contains(&l.key), "{} falls to the default", l.key);
        }
        // (the default: a plain disc, no extras)
        let d = footprint("no-such-laser");
        assert!(d.extras.is_empty() && d.rim.iter().all(|r| *r == 0.0));
    }

    /// The Unloading's hole as the hub draws it, at either grain: one loop round its outer edge (no edge inside it, none
    /// twice, chunks touching only at a corner taken round in the same loop), every corner on the grid and every edge
    /// square, its fill exactly what the loop closes, every chunk the strike deletes inside it, nothing far outside;
    /// and on the hub's scale every step still square.
    #[test]
    fn the_unloadings_hole_is_one_clean_stepped_edge() {
        let deleted: Vec<(i32, i32)> = strike::ul_real(SEED as u32).into_iter().map(|(i, j, _)| (i, j)).collect();
        let shoelace = |v: &Vec<(f32, f32)>| (0..v.len()).map(|k| v[k].0 * v[(k + 1) % v.len()].1 - v[(k + 1) % v.len()].0 * v[k].1).sum::<f32>() / 2.0;
        for grain in [1, 2] {
            let f = unloading_at(grain);
            assert!(f.rim.iter().all(|r| *r == 0.0));
            let Some(Extra::Region(pieces, loops)) = f.extras.iter().find(|e| matches!(e, Extra::Region(..))) else { panic!("no hole") };
            assert_eq!(loops.len(), 1, "grain {grain}: one loop");
            let lp = &loops[0];
            let side = 16.0 * grain as f32;
            let on = |v: f32| (v + 8.0).rem_euclid(side) == 0.0;
            let mut seen = std::collections::HashSet::new();
            for k in 0..lp.len() {
                let (a, b) = (lp[k], lp[(k + 1) % lp.len()]);
                assert!(on(a.0) && on(a.1), "grain {grain}: {a:?} off the grid");
                assert!((a.0 == b.0) != (a.1 == b.1), "grain {grain}: {a:?} {b:?} not square");
                // (each grid edge of it once)
                let steps = ((b.0 - a.0).abs() + (b.1 - a.1).abs()) / side;
                for s in 0..steps as i32 {
                    let t = |u: f32, v: f32, s: i32| u + (v - u) * s as f32 / steps;
                    let (p, q) = ((t(a.0, b.0, s), t(a.1, b.1, s)), (t(a.0, b.0, s + 1), t(a.1, b.1, s + 1)));
                    let e = (p.0.min(q.0) as i32, p.1.min(q.1) as i32, a.0 == b.0);
                    assert!(seen.insert(e), "grain {grain}: an edge twice at {e:?}");
                }
            }
            assert!(shoelace(lp) > 0.0, "anticlockwise");
            assert_eq!(pieces.iter().map(shoelace).sum::<f32>(), shoelace(lp), "grain {grain}: the fill is what the loop closes");
            // (every chunk it deletes inside the loop, at grain 1; at 2 most of them: a square half in is in)
            let inside = |x: f32, y: f32| {
                let mut c = false;
                for k in 0..lp.len() {
                    let (a, b) = (lp[k], lp[(k + 1) % lp.len()]);
                    if (a.1 > y) != (b.1 > y) && x < a.0 + (y - a.1) * (b.0 - a.0) / (b.1 - a.1) {
                        c = !c;
                    }
                }
                c
            };
            let n_in = deleted.iter().filter(|&&(i, j)| inside(16.0 * i as f32 + 0.5, 16.0 * j as f32 + 0.5)).count();
            if grain == 1 {
                assert_eq!(n_in, deleted.len());
            } else {
                assert!(n_in as f32 >= 0.95 * deleted.len() as f32, "{n_in} of {}", deleted.len());
            }
            assert!(shoelace(lp) <= 1.08 * 256.0 * (deleted.len() + 1) as f32, "grain {grain}: little drawn that stands");
            // (onto the hub: still square, each step one edge; the corners moved a little to keep it so, at most
            // UL_SQUARED of the view's radius; no two edges crossing; and its fill there the rectangles it closes)
            let q = crate::uplink::squared(lp, extent("unloading"));
            assert_eq!(q.len(), lp.len());
            for k in 0..q.len() {
                let (a, b) = (q[k], q[(k + 1) % q.len()]);
                assert!((a.0 - b.0).abs() < 1e-6 || (a.1 - b.1).abs() < 1e-6, "grain {grain}: {a:?} {b:?} tilted on the hub");
                let (p, r) = (crate::uplink::project(lp[k].0, lp[k].1, extent("unloading")), a);
                assert!((p.0 - r.0).hypot(p.1 - r.1) < UL_SQUARED, "grain {grain}: a corner moved {:?} {:?}", p, r);
            }
            let n = q.len();
            for k in 0..n {
                for l in k + 2..n {
                    if (l + 1) % n == k {
                        continue;
                    }
                    let (a, b, c, d) = (q[k], q[(k + 1) % n], q[l], q[(l + 1) % n]);
                    let within = |v: f32, s: f32, t: f32| v > s.min(t) + 1e-6 && v < s.max(t) - 1e-6;
                    // (an edge across and one along crossing inside both)
                    let crosses = if (a.1 - b.1).abs() < 1e-6 && (c.0 - d.0).abs() < 1e-6 {
                        within(c.0, a.0, b.0) && within(a.1, c.1, d.1)
                    } else if (a.0 - b.0).abs() < 1e-6 && (c.1 - d.1).abs() < 1e-6 {
                        within(a.0, c.0, d.0) && within(c.1, a.1, b.1)
                    } else {
                        false
                    };
                    assert!(!crosses, "grain {grain}: edges {k} and {l} cross on the hub");
                }
            }
            let rects = crate::uplink::rect_pieces(std::slice::from_ref(&q));
            let area: f32 = rects.iter().map(|r| (r[1].0 - r[0].0) * (r[2].1 - r[1].1)).sum();
            assert!((area - shoelace(&q)).abs() < 1e-4, "grain {grain}: the hub's fill {area} the outline's {}", shoelace(&q));
        }
    }

    #[test]
    fn every_value_is_finite_and_never_negative() {
        for (key, f) in all() {
            for r in f.rim {
                assert!(r.is_finite() && r >= 0.0, "{key}: rim {r}");
            }
            for v in [f.flattens, f.reach, f.you] {
                assert!(v.is_finite() && v >= 0.0, "{key}: {v}");
            }
            assert!(f.reach >= f.flattens, "{key}");
            assert!(f.you > 0.0, "{key}");
            for e in &f.extras {
                let ok = |p: &(f32, f32)| p.0.is_finite() && p.1.is_finite();
                match e {
                    Extra::Fill(v) => assert!(v.len() >= 3 && v.iter().all(ok), "{key}"),
                    Extra::Region(parts, v) => assert!(!v.is_empty() && v.iter().chain(parts).all(|p| p.len() >= 3 && p.iter().all(ok)), "{key}"),
                    Extra::Line(v, _) => assert!(v.len() >= 2 && v.iter().all(ok), "{key}"),
                    Extra::Ring(c, r, _) => assert!(ok(c) && r.is_finite() && *r > 0.0, "{key}"),
                    Extra::Band(a, b) => assert!(a.is_finite() && b.is_finite() && 0.0 <= *a && a < b, "{key}"),
                    Extra::Word(c, w) => assert!(ok(c) && !w.is_empty(), "{key}"),
                }
            }
        }
    }

    #[test]
    fn the_scale_rises_and_puts_400_at_0_92() {
        assert!((scale(400.0) - 0.92).abs() < 1e-6);
        assert_eq!(scale(0.0), 0.0);
        let mut last = -1.0;
        for b in 0..=2000 {
            let s = scale(b as f32);
            assert!(s > last, "{b}");
            last = s;
        }
        assert!(MARKS.windows(2).all(|w| w[0] < w[1]));
    }

    /// The furthest anything of a footprint lies from the target, blocks.
    fn furthest(f: &Footprint) -> f32 {
        let d = |p: &(f32, f32)| p.0.hypot(p.1);
        let mut m = f.rim.iter().fold(f.reach.max(f.flattens).max(f.you), |m, r| m.max(*r));
        for e in &f.extras {
            m = m.max(match e {
                Extra::Fill(v) | Extra::Line(v, _) => v.iter().map(d).fold(0.0, f32::max),
                Extra::Region(_, v) => v.iter().flatten().map(d).fold(0.0, f32::max),
                Extra::Ring(c, r, _) => d(c) + r,
                Extra::Band(_, b) => *b,
                Extra::Word(c, _) => d(c),
            });
        }
        m
    }

    #[test]
    fn scale_in_is_scale_at_400_and_the_marks_end_at_the_extent() {
        for b in [0.0, 1.0, 44.0, 200.0, 400.0, 1000.0] {
            assert!((scale_in(b, 400.0) - scale(b)).abs() < 1e-6);
        }
        assert_eq!(marks(400.0), &MARKS);
        for l in LASERS {
            let e = extent(l.key);
            assert!((scale_in(e, e) - 0.92).abs() < 1e-6);
            let m = marks(e);
            assert!(m.len() <= 5 && m.windows(2).all(|w| w[0] < w[1]) && m[m.len() - 1] == e, "{}", l.key);
        }
    }

    #[test]
    fn everything_lies_inside_its_extent() {
        for (key, f) in all() {
            let far = furthest(&f);
            assert!(far <= extent(key) + 0.5, "{key}: {far} past {}", extent(key));
        }
    }

    /// The wheel fills a shape as a fan from the mean of its points as drawn: every fill must turn one way round it.
    #[test]
    fn every_fill_fans_from_its_middle() {
        for (key, f) in all() {
            let ext = extent(key);
            // (a Fill fans from its middle, and so does each piece of a Region)
            let shapes: Vec<&Vec<(f32, f32)>> = f
                .extras
                .iter()
                .flat_map(|e| match e {
                    Extra::Fill(v) => vec![v],
                    Extra::Region(parts, _) => parts.iter().collect(),
                    _ => vec![],
                })
                .collect();
            for v in shapes {
                // (cut every 8 blocks, as the wheel draws it)
                let mut cut = Vec::new();
                for i in 0..v.len() {
                    let (a, b) = (v[i], v[(i + 1) % v.len()]);
                    let k = ((b.0 - a.0).hypot(b.1 - a.1) / 8.0).ceil().clamp(1.0, 64.0) as usize;
                    cut.extend((0..k).map(|j| (a.0 + (b.0 - a.0) * j as f32 / k as f32, a.1 + (b.1 - a.1) * j as f32 / k as f32)));
                }
                let p: Vec<(f32, f32)> = cut
                    .iter()
                    .map(|q| {
                        let d = q.0.hypot(q.1);
                        let k = if d > 0.0 { scale_in(d, ext) / d } else { 0.0 };
                        (q.0 * k, q.1 * k)
                    })
                    .collect();
                let n = p.len() as f32;
                let c = p.iter().fold((0.0, 0.0), |a, q| (a.0 + q.0 / n, a.1 + q.1 / n));
                let turns: Vec<f32> = (0..p.len())
                    .map(|i| {
                        let (a, b) = (p[i], p[(i + 1) % p.len()]);
                        (a.0 - c.0) * (b.1 - c.1) - (a.1 - c.1) * (b.0 - c.0)
                    })
                    .collect();
                assert!(turns.iter().all(|t| *t >= -1e-7) || turns.iter().all(|t| *t <= 1e-7), "{key}: a fill folds over its middle");
            }
        }
    }

    #[test]
    #[ignore]
    fn print_furthest() {
        for (key, f) in all() {
            println!("{key}: {:.0} (extent {})", furthest(&f), extent(key));
        }
    }

    #[test]
    fn flattens_is_the_catalogs() {
        for (key, f) in all() {
            assert_eq!(f.flattens, catalog::entry(key).flattens, "{key}");
        }
    }

    /// A rim's widest and narrowest, blocks.
    fn span(f: &Footprint) -> (f32, f32) {
        (f.rim.iter().fold(f32::MAX, |m, r| m.min(*r)), f.rim.iter().fold(0.0, |m, r| m.max(*r)))
    }

    #[test]
    fn the_rims_are_the_strikes() {
        let near = |key: &str, lo: f64, hi: f64| {
            let (a, b) = span(&footprint(key));
            assert!(f64::from(a) >= lo - 0.5 && f64::from(b) <= hi + 0.5, "{key}: {a}..{b} not in {lo}..{hi}");
        };
        let classic = |l: &Laser| (f64::from(l.bowl_r) * (1.0 - f64::from(l.bowl_rough)), f64::from(l.bowl_r) * (1.0 + f64::from(l.bowl_rough)));
        for l in [&lasers::PLASMA, &lasers::GODLY, &lasers::BLACK_HOLE, &lasers::METEOR, &lasers::MOTHERSHIP] {
            let (lo, hi) = classic(l);
            near(l.key, lo, hi);
        }
        near("payload", strike::payload::PL_CRATER_R * 0.8, strike::payload::PL_CRATER_R * 1.2);
        near("nuke", strike::nuke::NK_CRATER_R * 0.8, strike::nuke::NK_CRATER_R * 1.2);
        near("rod", strike::rod::RD_CRATER_R * 0.87, strike::rod::RD_CRATER_R * 1.13);
        near("convergence", strike::convergence::CV_CRATER_R * 0.87, strike::convergence::CV_CRATER_R * 1.13);
        near("planetkiller", strike::PK_BOWL * 0.9, strike::PK_EDGE);
        near("crystalbloom", strike::crystal::CB_BOWL * 0.95, strike::crystal::CB_BOWL * 1.05);
        near("sinkhole", strike::sinkhole::SH_R * 0.85, strike::sinkhole::SH_R * 1.15);
        near("supercell", strike::storm::FC_R * 0.9, strike::storm::FC_R * 1.1);
        near("worldeater", strike::worldeater::R_BREACH, strike::worldeater::R_BREACH);
        // (the Fold's crater, 228 to 353 out: AGENTS.md)
        near("fold", 225.0, 356.0);
        // (the Six Stars' tips SS_TIP, its inner corners SS_IN, the edge wandering 2.5%)
        near("sixstars", strike::sixstars::SS_IN * 0.97, strike::sixstars::SS_TIP * 1.03);
        // (the Supervolcano's ring VC_RING_F, its wander at most 23 out and 35 in)
        near("supervolcano", strike::vc_land::VC_RING_F - 35.0, strike::vc_land::VC_RING_F + 23.0);
        near("colossi", strike::colossi::CRATER_R * 0.91, strike::colossi::CRATER_R * (1.0 + 1.45 * strike::colossi::CR_LOBE) * 1.09);
        for key in ["downfall", "hurricane", "tsunami", "earthquake"] {
            assert!(footprint(key).rim.iter().all(|r| *r == 0.0), "{key} leaves no crater on the target");
        }
        // (the Six Stars' first point away from the player: bearing -y, RIM * 3 / 4)
        let six = footprint("sixstars");
        let tip = (0..RIM).max_by(|a, b| six.rim[*a].total_cmp(&six.rim[*b])).unwrap();
        assert!([RIM * 3 / 4, RIM * 3 / 4 - 1, RIM * 3 / 4 + 1].contains(&tip) || six.rim[RIM * 3 / 4] > 0.97 * six.rim[tip], "first point at {tip}");
    }

    #[test]
    fn the_shafts_are_the_strikes() {
        for l in [&lasers::PLASMA, &lasers::GODLY, &lasers::BLACK_HOLE, &lasers::METEOR, &lasers::MOTHERSHIP] {
            assert_eq!(footprint(l.key).shaft, l.shaft_r > 0, "{}", l.key);
        }
        for key in ["planetkiller", "crystalbloom", "sinkhole", "fold", "worldeater"] {
            assert!(footprint(key).shaft, "{key}");
        }
        for key in ["payload", "nuke", "rod", "supercell", "convergence", "sixstars", "colossi", "carpetbomb", "skybreak", "supervolcano"] {
            assert!(!footprint(key).shaft, "{key}");
        }
    }

    #[test]
    fn the_placements_are_the_strikes() {
        // (the Supervolcano's vent at least VC_NEAR in front of the player)
        assert_eq!(f64::from(footprint("supervolcano").you), strike::volcano::VC_NEAR);
        // (the Downfall's black hole where the stern rests, DF_NEAR in front of the player)
        let df = footprint("downfall");
        // (its shaft, the last fill, in the middle of the hole)
        let shaft = df.extras.iter().rev().find_map(|e| if let Extra::Fill(v) = e { Some(v.clone()) } else { None }).unwrap();
        let n = shaft.len() as f32;
        let hole = shaft.iter().fold((0.0, 0.0), |a, p| (a.0 + p.0 / n, a.1 + p.1 / n));
        assert!((f64::from(df.you - hole.1) - strike::DF_NEAR).abs() < 1e-3 && hole.0.abs() < 1e-3, "{hole:?}");
        // (the Carpet Bomb's last on the target, the stick its thirteen)
        let cp = footprint("carpetbomb");
        let line = cp.extras.iter().find_map(|e| if let Extra::Line(v, false) = e { Some(v.clone()) } else { None }).unwrap();
        assert_eq!(line.len(), strike::carpet::CP_N);
        assert!(line[line.len() - 1].0.hypot(line[line.len() - 1].1) < 1e-3);
        assert_eq!(cp.extras.iter().filter(|e| matches!(e, Extra::Fill(_))).count(), strike::carpet::CP_N - 1);
        // (the Tsunami's swath 160 past the player)
        let ts = footprint("tsunami");
        let Extra::Fill(sw) = &ts.extras[0] else { panic!() };
        assert!((sw[2].1 - (ts.you + 160.0)).abs() < 1e-3 && (f64::from(sw[1].0) - strike::tsunami::TS_HALF).abs() < 1e-3);
        // (the Earthquake's words, its first band's rise and the first band down's drop)
        assert_eq!(strike::earthquake::EQ_RISE[0], 54);
        assert_eq!(strike::earthquake::EQ_RISE[4], -38);
    }

    #[test]
    fn sb_panes_are_the_plans() {
        let me = [0.0, 0.0, YOU];
        let mesh = strike::skybreak::Mesh::new(SEED as u32, me);
        let shards = strike::skybreak::sb_shards(&mesh, SEED as u32, me);
        assert_eq!(shards.len(), SB_PANES.len());
        for (s, (site, poly)) in shards.iter().zip(SB_PANES.iter()) {
            assert!((s.site[0] - site[0]).abs() < 0.05 && (s.site[1] - site[1]).abs() < 0.05);
            assert_eq!(s.poly.len(), poly.len());
            for (a, b) in s.poly.iter().zip(poly.iter()) {
                assert!((a[0] - b[0]).abs() < 0.05 && (a[1] - b[1]).abs() < 0.05);
            }
        }
    }

    fn statue_boxes() -> [[i32; 4]; 5] {
        let st = strike::colossi::statues();
        std::array::from_fn(|g| {
            let s = &st[g];
            let th = strike::colossi::RING_DEG[g].to_radians();
            let (cx, cz) = (0.5 + strike::colossi::RING_R * th.cos(), 0.5 + strike::colossi::RING_R * th.sin());
            let (ox, oz) = ((cx - f64::from(s.grid[0]) / 2.0).round() as i32, (cz - f64::from(s.grid[2]) / 2.0).round() as i32);
            let (ox, oz) = (ox + i32::from(s.pshift[0]), oz + i32::from(s.pshift[2]));
            [ox, oz, ox + i32::from(s.pgrid[0]) - 1, oz + i32::from(s.pgrid[2]) - 1]
        })
    }

    #[test]
    fn colossi_statues_are_the_assets() {
        assert_eq!(statue_boxes(), CL_STATUES);
    }

    /// Prints the tables the footprints keep of the plan's seeded and loaded layouts.
    #[test]
    #[ignore]
    fn print_tables() {
        println!("CL_STATUES: {:?}", statue_boxes());
        let me = [0.0, 0.0, YOU];
        let mesh = strike::skybreak::Mesh::new(SEED as u32, me);
        for s in strike::skybreak::sb_shards(&mesh, SEED as u32, me) {
            let poly: Vec<String> = s.poly.iter().map(|v| format!("[{:.2}, {:.2}]", v[0], v[1])).collect();
            println!("([{:.2}, {:.2}], &[{}]),", s.site[0], s.site[1], poly.join(", "));
        }
    }

    /// Writes every footprint as an SVG to dist/diagram-svg/ in the repository (the target view: its rings, the rim,
    /// the extras, the YOU dot), to look at.
    #[test]
    #[ignore]
    fn write_svgs() {
        use std::fmt::Write as _;
        // (DIAGRAM_SVG_DIR: where to write, default dist/diagram-svg; DIAGRAM_KEYS: only these)
        let dir = std::env::var("DIAGRAM_SVG_DIR").map(std::path::PathBuf::from).unwrap_or_else(|_| std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../dist/diagram-svg"));
        std::fs::create_dir_all(&dir).unwrap();
        let only = std::env::var("DIAGRAM_KEYS").ok();
        const R: f32 = 180.0;
        for (n, (key, f)) in all().into_iter().enumerate() {
            if only.as_ref().is_some_and(|o| !o.split(',').any(|k| k == key)) {
                continue;
            }
            let ext = extent(key);
            let scale = |b: f32| scale_in(b, ext);
            let map = |p: (f32, f32)| {
                let d = p.0.hypot(p.1);
                let k = if d > 0.0 { scale(d) * R / d } else { 0.0 };
                (200.0 + p.0 * k, 210.0 + p.1 * k)
            };
            let mut s = String::new();
            let _ = write!(s, r##"<svg xmlns="http://www.w3.org/2000/svg" width="400" height="420" viewBox="0 0 400 420"><rect width="400" height="420" fill="#06080b"/>"##);
            let _ = write!(s, r##"<text x="10" y="18" fill="#cfd8e0" font-family="monospace" font-size="13">{n:02} {key}  {}</text>"##, catalog::entry(key).crater);
            let circ = |s: &mut String, c: (f32, f32), r: f32, style: &str| {
                let mut pts = String::new();
                for k in 0..=96 {
                    let a = k as f32 * std::f32::consts::TAU / 96.0;
                    let q = map((c.0 + r * a.cos(), c.1 + r * a.sin()));
                    let _ = write!(pts, "{:.1},{:.1} ", q.0, q.1);
                }
                let _ = write!(s, r##"<polyline points="{pts}" {style}/>"##);
            };
            let _ = write!(s, r##"<circle cx="200" cy="210" r="{R}" fill="#0b1016" stroke="#26313c"/>"##);
            for &m in marks(ext) {
                let _ = write!(s, r##"<circle cx="200" cy="210" r="{:.1}" fill="none" stroke="#1d2731"/><text x="{:.1}" y="208" fill="#3c4a57" font-family="monospace" font-size="9">{m}</text>"##, scale(m) * R, 202.0 + scale(m) * R);
            }
            if f.reach > 0.0 {
                circ(&mut s, (0.0, 0.0), f.reach, r##"fill="none" stroke="#5a6470" stroke-dasharray="2 3""##);
            }
            if f.flattens > 0.0 {
                circ(&mut s, (0.0, 0.0), f.flattens, r##"fill="#ffffff10" stroke="#9aa6b2""##);
            }
            for e in &f.extras {
                match e {
                    Extra::Band(a, b) => {
                        circ(&mut s, (0.0, 0.0), (a + b) / 2.0, &format!(r##"fill="none" stroke="#e0a04a40" stroke-width="{:.1}""##, (scale(*b) - scale(*a)) * R));
                    }
                    _ => {}
                }
            }
            // (as the wheel draws it: the extras in the laser's colour, each straight piece cut every 8 blocks, the fills
            // dark with an outline, the crater's two faint contours at 0.62 and 0.26 of its rim, the shaft a dot)
            let lc = format!("#{:06x}", LASERS.iter().find(|l| l.key == key).map_or(0xffb03a, |l| l.rgb & 0xFF_FFFF));
            let cut = |v: &[(f32, f32)], closed: bool| {
                let n = v.len();
                let mut out = Vec::new();
                for i in 0..if closed { n } else { n - 1 } {
                    let (a, b) = (v[i], v[(i + 1) % n]);
                    let k = ((b.0 - a.0).hypot(b.1 - a.1) / 8.0).ceil().clamp(1.0, 64.0) as usize;
                    for j in 0..k {
                        let t = j as f32 / k as f32;
                        out.push(map((a.0 + (b.0 - a.0) * t, a.1 + (b.1 - a.1) * t)));
                    }
                }
                if !closed {
                    out.push(map(v[n - 1]));
                }
                out.iter().map(|q| format!("{:.1},{:.1}", q.0, q.1)).collect::<Vec<_>>().join(" ")
            };
            if f.rim.iter().any(|r| *r > 0.0) {
                for k in [1.0, 0.62, 0.26] {
                    let mut pts = String::new();
                    for i in 0..RIM {
                        let q = map(polar(f64::from(f.rim[i] * k), bearing(i)));
                        let _ = write!(pts, "{:.1},{:.1} ", q.0, q.1);
                    }
                    let style = if k == 1.0 { format!(r##"fill="#030406" stroke="{lc}" stroke-width="1.5""##) } else { r##"fill="none" stroke="#ffffff1c" stroke-width="1""##.to_string() };
                    let _ = write!(s, r##"<polygon points="{pts}" {style}/>"##);
                }
            }
            for e in &f.extras {
                if let Extra::Fill(v) = e {
                    let _ = write!(s, r##"<polygon points="{}" fill="#030406" stroke="{lc}" stroke-width="1.2"/>"##, cut(v, true));
                }
                if let Extra::Region(parts, v) = e {
                    for p in parts {
                        let _ = write!(s, r##"<polygon points="{}" fill="#030406" stroke="#030406" stroke-width="0.6"/>"##, cut(p, true));
                    }
                    for v in v {
                        let _ = write!(s, r##"<polygon points="{}" fill="none" stroke="{lc}" stroke-width="1.2"/>"##, cut(v, true));
                    }
                }
            }
            for e in &f.extras {
                if let Extra::Line(v, closed) = e {
                    let tag = if *closed { "polygon" } else { "polyline" };
                    let _ = write!(s, r##"<{tag} points="{}" fill="none" stroke="{lc}" stroke-opacity="0.8" stroke-width="1"/>"##, cut(v, *closed));
                }
            }
            for e in &f.extras {
                if let Extra::Ring(c, r, dashed) = e {
                    let style = format!(r##"fill="none" stroke="{lc}" stroke-opacity="0.8"{}"##, if *dashed { r##" stroke-dasharray="3 3""## } else { "" });
                    circ(&mut s, *c, *r, &style);
                }
            }
            if f.shaft {
                let _ = write!(s, r##"<circle cx="200" cy="210" r="3.4" fill="{lc}"/>"##);
            }
            for e in &f.extras {
                if let Extra::Word(c, w) = e {
                    let q = map(*c);
                    let _ = write!(s, r##"<text x="{:.1}" y="{:.1}" fill="#ffffff" font-family="monospace" font-size="10" text-anchor="middle">{w}</text>"##, q.0, q.1 + 3.5);
                }
            }
            let y = 210.0 + scale(f.you).min(1.0) * R;
            let _ = write!(s, r##"<circle cx="200" cy="{y:.1}" r="4" fill="#fff"/><text x="208" y="{:.1}" fill="#fff" font-family="monospace" font-size="10">YOU {}</text>"##, y + 4.0, f.you);
            let _ = write!(s, r##"<text x="10" y="412" fill="#8a96a2" font-family="monospace" font-size="10">flat {:.0}  reach {:.0}  you {:.0}</text></svg>"##, f.flattens, f.reach, f.you);
            std::fs::write(dir.join(format!("{n:02}-{key}.svg")), s).unwrap();
        }
    }
}
