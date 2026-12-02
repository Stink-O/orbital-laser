//! The Uplink: the laser wheel as a view from orbit. One class of lasers at a time as blades round a hub; the hub a
//! to-scale target view of what the pointed laser does to the land (`diagram`), its own settings in a band under it;
//! the plate under the wheel says what it leaves and what it does to the player (`catalog`). Point at a laser to see
//! it, click to load it (the wheel closes); arrows either side and the scroll wheel turn the class; SETTINGS opens a page
//! of the rest. Drawn each frame through the game's `ui.paint` (`draw.rs`) from the state here, every motion frame-rate
//! independent; `overlay.rs` draws the loaded laser and the designator's charge over the game.
pub mod draw;
pub mod geo;
pub mod overlay;
#[cfg(test)]
pub mod tests;
#[cfg(test)]
mod same;

use crate::catalog::{self, CLASSES};
use crate::diagram::{self, Extra, RIM};
use crate::lasers::{LASERS, is_ship};
use geo::{Back, Fonts, Key, LINE, Lab, Map, Pen, Placed};
use horizon_mod_sdk::ui::{Rect, Shape};
use std::cell::RefCell;
use std::collections::HashMap;
use std::rc::Rc;

/// The settings the wheel shows, as lib.rs holds them.
#[derive(Clone, Debug, Default)]
pub struct Ctx {
    pub loaded: usize,
    pub terrain: bool,
    /// The in-play mark of the loaded laser (the old status panel's switch).
    pub panel: bool,
    pub fast: bool,
    pub lite: bool,
    pub fly: f32,
    pub seed: Option<u32>,
    pub locked: bool,
    pub striking: bool,
    pub knock: bool,
    pub follow: bool,
    pub blast_alt: [bool; 2],
    /// The impact frames: 0 off, then KANADA, BLACK FLASH, CINEMATIC.
    pub impact: usize,
    pub pattern: usize,
    pub worm_scripted: bool,
    pub approach: usize,
    pub arrival: usize,
    pub colours: Vec<usize>,
    /// Each laser's strikes fired, by its place in `LASERS` (one missing: none).
    pub fired: Vec<u32>,
    /// The loaded laser's pass is being built (the game builds it on a thread of its own): for how many seconds. Its
    /// blade and the plate say LOADING (`Uplink::load_o`); the wheel stays usable, and loading another laser takes
    /// its place.
    pub loading: Option<f32>,
    /// How far the player's settings draw the world (the game's `render.distances`, read as the wheel opens and now
    /// and then; none: not known, and nothing is said). The plate says of a laser the settings fall short of that it
    /// needs LOD Distance, or is better with it or a higher render distance (`plate_far`).
    pub view: Option<catalog::View>,
}
impl Ctx {
    /// How many strikes laser `i` has fired.
    pub fn fired(&self, i: usize) -> u32 {
        self.fired.get(i).copied().unwrap_or(0)
    }
    /// Laser `i` is one this game can play and has never been fired: its blade says UNFIRED.
    pub fn unfired(&self, i: usize) -> bool {
        self.fired(i) == 0 && crate::unavailable(LASERS[i].key).is_none()
    }
    /// Class `g`'s lasers that can be played and have never been fired.
    pub fn unfired_in(&self, g: usize) -> usize {
        catalog::members_of(g).iter().filter(|&&i| self.unfired(i)).count()
    }
}

/// A laser's own settings, a row each in the hub's band.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Row {
    /// The blast sound of wheel::SOUND_LASERS[n].
    Sound(usize),
    Knock,
    Follow,
    Impact,
    Flash,
    Crease,
    Worm,
    Approach,
    Arrival,
    Colour,
}
pub const IMPACT_FX: [&str; 4] = ["OFF", "KANADA", "BLACK FLASH", "CINEMATIC"];
impl Row {
    pub fn label(self) -> &'static str {
        match self {
            Row::Sound(_) => "BLAST SOUND",
            Row::Knock => "KNOCKBACK",
            Row::Follow => "FOLLOW CAMERA",
            Row::Impact => "IMPACT FRAMES",
            Row::Flash => "FLASHES",
            Row::Crease => "PATTERN",
            Row::Worm => "TAKE",
            Row::Approach => "APPROACH",
            Row::Arrival => "ARRIVAL",
            Row::Colour => "COLOUR",
        }
    }
    /// Its choices' names (none for the colours' swatches: `swatches`).
    pub fn opts(self) -> &'static [&'static str] {
        use std::sync::OnceLock;
        static CREASE: OnceLock<Vec<&'static str>> = OnceLock::new();
        static APPROACH: OnceLock<Vec<&'static str>> = OnceLock::new();
        static ARRIVAL: OnceLock<Vec<&'static str>> = OnceLock::new();
        match self {
            Row::Sound(_) => &crate::wheel::SOUNDS,
            Row::Knock => &["ON", "OFF"],
            Row::Follow => &["ON", "OFF"],
            Row::Impact => &IMPACT_FX,
            Row::Flash => &["FULL", "SOFT"],
            Row::Crease => CREASE.get_or_init(|| crate::strike::FD_PATTERNS.iter().map(|p| p.1).collect()),
            Row::Worm => &["HUNT", "SCRIPTED"],
            Row::Approach => APPROACH.get_or_init(|| crate::strike::APPROACHES.iter().map(|a| a.button).collect()),
            Row::Arrival => ARRIVAL.get_or_init(|| crate::strike::ARRIVALS.iter().map(|a| a.button).collect()),
            Row::Colour => &[],
        }
    }
    pub fn count(self) -> usize {
        if self == Row::Colour { crate::strike::COLOUR_RGB.len() } else { self.opts().len() }
    }
    /// The choice picked, for laser `i`.
    pub fn picked(self, c: &Ctx, i: usize) -> usize {
        match self {
            Row::Sound(s) => usize::from(c.blast_alt.get(s).copied().unwrap_or(false)),
            Row::Knock => usize::from(!c.knock),
            Row::Follow => usize::from(!c.follow),
            Row::Impact => c.impact.min(3),
            Row::Flash => usize::from(c.impact == 0),
            Row::Crease => c.pattern,
            Row::Worm => usize::from(c.worm_scripted),
            Row::Approach => c.approach,
            Row::Arrival => c.arrival,
            Row::Colour => c.colours.get(i).copied().unwrap_or(0),
        }
    }
}

/// The lasers that push or carry the player, with a KNOCKBACK switch: every one the plate says PUSHES YOU or CARRIES
/// YOU of (the Supercell's finale pushes too, by the same switch).
pub fn knocks(key: &str) -> bool {
    matches!(key, "nuke" | "rod" | "supercell" | "hurricane" | "tsunami" | "fold" | "supervolcano" | "carpetbomb" | "worldeater" | "convergence" | "earthquake" | "sixstars" | "unloading")
}
/// What the plate says laser `i` does to the player, as the settings stand, so it never says what will not happen: no
/// push, carry or swallow with KNOCKBACK off, no swallow without terrain damage (the World Eater takes the player only
/// with both); for a laser this game can't play, its note.
pub fn plate_tag(c: &Ctx, i: usize) -> String {
    use catalog::Effect;
    let key = LASERS[i].key;
    if let Some(note) = crate::unavailable(key) {
        return note.to_uppercase();
    }
    // (the loaded laser's pass still being built, for longer than a moment: the plate says that of it instead)
    if i == c.loaded && c.loading.is_some_and(|t| t >= overlay::MOMENT) {
        return overlay::LOADING.to_string();
    }
    let happens = |e: &&Effect| match e {
        Effect::Pushes | Effect::Carries => c.knock,
        Effect::Swallows => c.knock && c.terrain,
        Effect::Moves | Effect::Flashing => true,
    };
    catalog::entry(key).effects.iter().filter(happens).map(|e| e.label()).collect::<Vec<_>>().join(", ")
}
/// What the plate says of laser `i` when the player's view settings won't show its strike (`catalog::far_note`): that
/// it needs LOD Distance on, or that LOD Distance or a higher render distance is recommended. Nothing with settings
/// that show it, nor of a laser this game can't play (its note says that), nor while the settings aren't known.
pub fn plate_far(c: &Ctx, i: usize) -> Option<catalog::Far> {
    if crate::unavailable(LASERS[i].key).is_some() {
        return None;
    }
    c.view.and_then(|v| catalog::far_note(i, v))
}
/// Laser `i`'s own settings, in the order the band shows them (none for one this game can't play).
pub fn rows_of(i: usize) -> Vec<Row> {
    rows(i).to_vec()
}
/// The same, worked out once a laser (the wheel asks every frame).
pub fn rows(i: usize) -> &'static [Row] {
    static ALL: std::sync::OnceLock<Vec<Vec<Row>>> = std::sync::OnceLock::new();
    if crate::unavailable(LASERS[i].key).is_some() {
        return &[];
    }
    &ALL.get_or_init(|| (0..LASERS.len()).map(rows_made).collect())[i]
}
/// Laser `i`'s own settings as a game that can play it shows them.
fn rows_made(i: usize) -> Vec<Row> {
    let l = &LASERS[i];
    if is_ship(l) {
        return vec![Row::Approach, Row::Arrival, Row::Colour];
    }
    let mut v = Vec::new();
    if let Some(s) = crate::wheel::sound_of(l.key) {
        v.push(Row::Sound(s));
    }
    match l.key {
        "rod" | "convergence" => v.push(Row::Impact),
        "sixstars" | "colossi" => v.push(Row::Flash),
        "fold" => v.push(Row::Crease),
        "worldeater" => v.push(Row::Worm),
        _ => {}
    }
    if knocks(l.key) {
        v.push(Row::Knock);
    }
    if matches!(l.key, "nuke" | "payload") {
        v.push(Row::Follow);
    }
    v
}

/// What a click on the wheel asks of lib.rs.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Act {
    Nothing,
    /// Load this laser (the wheel closes).
    Load(usize),
    /// A laser this game can't play was clicked.
    Refused,
    Terrain(bool),
    /// 0 FULL, 1 FAST, 2 PERFORMANCE.
    Quality(u8),
    Panel(bool),
    Fly(f32),
    /// A field took the keyboard (the speed's or the seed's).
    Field,
    SeedLock(bool),
    Stop,
    /// A laser's setting: the row, the choice, the laser.
    Opt(Row, usize, usize),
    /// The class turned, or the settings page opened or shut.
    Turned,
}

/// What a click lands on.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Hit {
    Terrain,
    Settings,
    Stop,
    Arrow(i8),
    Opt(Row, usize, usize),
    Back,
    /// The settings page's panel itself (a click on it outside its controls does nothing).
    Sheet,
    SheetTerrain(bool),
    SheetQuality(u8),
    SheetPanel(bool),
    /// The flying speed's bar: its left and width.
    FlyBar(f32, f32),
    FlyField,
    SeedField,
    SeedLock(bool),
    /// The plate (a click on it does nothing).
    Plate,
}

/// A critically damped spring: a soft start and a soft stop, no overshoot from rest.
#[derive(Clone, Copy, Default, Debug)]
pub struct Spring {
    pub x: f32,
    pub v: f32,
}
impl Spring {
    pub fn at(x: f32) -> Self {
        Spring { x, v: 0.0 }
    }
    pub fn to(&mut self, t: f32, w: f32, dt: f32) {
        let (x0, v0) = (self.x - t, self.v);
        let e = memo(Memo::Exp, -w * dt, 0.0);
        self.x = t + (x0 + (v0 + w * x0) * dt) * e;
        self.v = (v0 - w * (v0 + w * x0) * dt) * e;
    }
}
/// How fast the backdrop comes in as the wheel opens: the share of what is still to come that a sixtieth of a second
/// brings (the wheel's own opening's, `core_o`).
pub const VEIL_IN: f32 = 0.2;
/// What opens closes on its target without passing it, at the same speed at any frame rate.
pub fn ease(x: f32, t: f32, rate: f32, dt: f32) -> f32 {
    x + (t - x) * (1.0 - pow60(1.0 - rate, dt))
}
/// `base` to the power of `dt` seconds' sixtieths: what is left after `dt` of something that keeps `base` of itself
/// each sixtieth of a second.
pub fn pow60(base: f32, dt: f32) -> f32 {
    memo(Memo::Pow, base, dt * 60.0)
}
#[derive(Clone, Copy, PartialEq)]
enum Memo {
    Exp,
    Pow,
}
thread_local! {
    /// `memo`'s answers: what was asked (which, its two numbers' bits) and the answer.
    static MEMO: RefCell<[(u8, u32, u32, f32); 32]> = const { RefCell::new([(0, 0, 0, 0.0); 32]) };
}
/// `a.exp()` or `a.powf(b)`, remembered: a frame eases dozens of things at a handful of rates, all over the same
/// `dt`, and each power is a few hundred instructions of the mod's own arithmetic. The same numbers give the same
/// answer, worked out the same way.
fn memo(which: Memo, a: f32, b: f32) -> f32 {
    let key = (which as u8 + 1, a.to_bits(), b.to_bits());
    let slot = (key.1 ^ (key.1 >> 15) ^ key.2.wrapping_mul(0x9E37_79B9) ^ (key.2 >> 11) ^ u32::from(key.0)) as usize % 32;
    MEMO.with(|m| {
        let e = &mut m.borrow_mut()[slot];
        if (e.0, e.1, e.2) == key {
            return e.3;
        }
        let v = match which {
            Memo::Exp => a.exp(),
            Memo::Pow => a.powf(b),
        };
        *e = (key.0, key.1, key.2, v);
        v
    })
}
/// A soft ease of a share 0..1.
pub fn soft(p: f32) -> f32 {
    let p = p.clamp(0.0, 1.0);
    p * p * (3.0 - 2.0 * p)
}

/// A blade's motion: its turn (degrees), scale and opacity, the pointer's light on it and the pick's flash, moving to
/// targets that take effect at `at`.
#[derive(Clone, Copy, Debug)]
pub struct Blade {
    pub i: usize,
    pub a: f32,
    pub s: f32,
    pub o: f32,
    pub hv: f32,
    pub flash: f32,
    pub go: Option<(f32, f32, f32, f32)>,
    pub ta: f32,
    pub ts: f32,
    pub to: f32,
}

/// A footprint projected onto the target view: the rim in blocks (tweened point by point), the rest in shares of the
/// view's radius, cut at its edge.
pub struct Proj {
    pub rim: [f32; RIM],
    pub shaft: bool,
    pub flattens: f32,
    pub reach: f32,
    pub you: f32,
    pub fills: Vec<Vec<(f32, f32)>>,
    /// The filled shapes drawn piece by piece (`Extra::Region`): the pieces, and the outline.
    pub regions: Vec<(Vec<Vec<(f32, f32)>>, Vec<Vec<(f32, f32)>>)>,
    pub lines: Vec<(Vec<(f32, f32)>, bool)>,
    pub rings: Vec<(Vec<(f32, f32)>, bool)>,
    pub bands: Vec<(f32, f32)>,
    pub words: Vec<((f32, f32), &'static str)>,
    /// The view's reach these are projected for (`diagram::extent`): drawn in a view reaching `e`, every share is
    /// times sqrt(ext / e), the square-root scale's own way (`at_extent`).
    pub ext: f32,
}
/// What a share of a view reaching `from` is in a view reaching `to`.
pub fn at_extent(from: f32, to: f32) -> f32 {
    (from / to.max(1.0)).sqrt()
}
/// A point in blocks onto the view, as a share of its radius.
pub fn project(x: f32, y: f32, e: f32) -> (f32, f32) {
    let d = x.hypot(y);
    if d < 1e-4 {
        return (0.0, 0.0);
    }
    let k = diagram::scale_in(d, e) / d;
    (x * k, y * k)
}
/// A closed outline of square steps (every edge across or along, turning each corner) onto the view, each step one
/// straight edge and still square there: each edge across stands at its two ends' projected heights' mean, each edge
/// along at their mean across, and each corner where its two edges meet (on the square-root scale a step's two ends
/// lie at different distances, so projected as they are it would tilt). Any other outline: its corners projected.
pub fn squared(pts: &[(f32, f32)], e: f32) -> Vec<(f32, f32)> {
    let n = pts.len();
    let p: Vec<(f32, f32)> = pts.iter().map(|&(x, y)| project(x, y, e)).collect();
    let across = |k: usize| pts[k].1 == pts[(k + 1) % n].1;
    let square = n >= 4 && n % 2 == 0 && (0..n).all(|k| across(k) != across((k + 1) % n) && (across(k) || pts[k].0 == pts[(k + 1) % n].0));
    if !square {
        return p;
    }
    // (edge k runs from corner k to corner k + 1: its level, across or along)
    let level = |k: usize| {
        let (a, b) = (p[k], p[(k + 1) % n]);
        if across(k) { (a.1 + b.1) / 2.0 } else { (a.0 + b.0) / 2.0 }
    };
    (0..n)
        .map(|k| {
            let (before, after) = ((k + n - 1) % n, k);
            if across(after) { (level(before), level(after)) } else { (level(after), level(before)) }
        })
        .collect()
}
/// The rectangles that fill closed outlines of square steps (even-odd: inside one loop and not another's): in slabs
/// between each two heights a corner stands at, each slab's spans between the edges along that cross it, a span that
/// runs on unchanged into the next slab taken on in the same rectangle. Each as its four corners.
pub fn rect_pieces(loops: &[Vec<(f32, f32)>]) -> Vec<Vec<(f32, f32)>> {
    let mut along: Vec<(f32, f32, f32)> = Vec::new();
    let mut ys: Vec<f32> = Vec::new();
    for v in loops {
        for k in 0..v.len() {
            let (a, b) = (v[k], v[(k + 1) % v.len()]);
            ys.push(a.1);
            if a.0 == b.0 && a.1 != b.1 {
                along.push((a.0, a.1.min(b.1), a.1.max(b.1)));
            }
        }
    }
    ys.sort_by(f32::total_cmp);
    ys.dedup();
    let mut out: Vec<Vec<(f32, f32)>> = Vec::new();
    // (the rectangles still open: their span and where they began)
    let mut open: Vec<((f32, f32), f32)> = Vec::new();
    for w in ys.windows(2) {
        let (y0, y1) = (w[0], w[1]);
        let mid = (y0 + y1) / 2.0;
        let mut xs: Vec<f32> = along.iter().filter(|e| e.1 < mid && e.2 > mid).map(|e| e.0).collect();
        xs.sort_by(f32::total_cmp);
        let spans: Vec<(f32, f32)> = xs.chunks_exact(2).map(|c| (c[0], c[1])).collect();
        let mut still = Vec::new();
        for (span, from) in open.drain(..) {
            if spans.contains(&span) {
                still.push((span, from));
            } else {
                out.push(vec![(span.0, from), (span.1, from), (span.1, y0), (span.0, y0)]);
            }
        }
        for s in spans {
            if !still.iter().any(|o: &((f32, f32), f32)| o.0 == s) {
                still.push((s, y0));
            }
        }
        open = still;
    }
    let top = ys.last().copied().unwrap_or(0.0);
    for (span, from) in open {
        out.push(vec![(span.0, from), (span.1, from), (span.1, top), (span.0, top)]);
    }
    out
}
/// A line in blocks onto the view: cut into steps of 8 blocks so it bends as the scale does.
fn project_line(pts: &[(f32, f32)], closed: bool, e: f32) -> Vec<(f32, f32)> {
    let n = pts.len();
    let mut out = Vec::new();
    let segs = if closed { n } else { n.saturating_sub(1) };
    for i in 0..segs {
        let (a, b) = (pts[i], pts[(i + 1) % n]);
        let k = (((b.0 - a.0).hypot(b.1 - a.1)) / 8.0).ceil().clamp(1.0, 64.0) as usize;
        for s in 0..k {
            let t = s as f32 / k as f32;
            out.push(project(a.0 + (b.0 - a.0) * t, a.1 + (b.1 - a.1) * t, e));
        }
    }
    if !closed && let Some(&l) = pts.last() {
        out.push(project(l.0, l.1, e));
    }
    out
}
/// A line cut at the unit circle into the pieces inside it.
fn clip(pts: &[(f32, f32)], closed: bool) -> Vec<Vec<(f32, f32)>> {
    let inside = |p: (f32, f32)| p.0 * p.0 + p.1 * p.1 <= 1.0;
    let cross = |a: (f32, f32), b: (f32, f32)| {
        // where a-b meets the circle
        let (dx, dy) = (b.0 - a.0, b.1 - a.1);
        let (qa, qb, qc) = (dx * dx + dy * dy, 2.0 * (a.0 * dx + a.1 * dy), a.0 * a.0 + a.1 * a.1 - 1.0);
        let disc = (qb * qb - 4.0 * qa * qc).max(0.0).sqrt();
        let t1 = ((-qb - disc) / (2.0 * qa)).clamp(0.0, 1.0);
        let t2 = ((-qb + disc) / (2.0 * qa)).clamp(0.0, 1.0);
        let t = if inside(a) { t2 } else { t1 };
        (a.0 + dx * t, a.1 + dy * t)
    };
    if pts.iter().all(|&p| inside(p)) {
        return vec![pts.to_vec()];
    }
    let mut out = Vec::new();
    let mut cur: Vec<(f32, f32)> = Vec::new();
    let n = pts.len();
    let segs = if closed { n } else { n.saturating_sub(1) };
    if n > 0 && inside(pts[0]) {
        cur.push(pts[0]);
    }
    for i in 0..segs {
        let (a, b) = (pts[i], pts[(i + 1) % n]);
        match (inside(a), inside(b)) {
            (true, true) => cur.push(b),
            (true, false) => {
                cur.push(cross(a, b));
                out.push(std::mem::take(&mut cur));
            }
            (false, true) => {
                cur.push(cross(a, b));
                cur.push(b);
            }
            (false, false) => {}
        }
    }
    if !cur.is_empty() {
        out.push(cur);
    }
    out.retain(|p| p.len() >= 2);
    out
}
thread_local! {
    /// Every laser's footprint projected, once made (`Proj::get`): they never change (`diagram::footprint` goes by the
    /// laser alone, no setting: one that did would have to be kept by that setting too), and some take a good part of
    /// a frame's fuel to make (the Crystal Bloom's some 3 M of a frame's 10, laying out its pieces).
    static PROJS: RefCell<Vec<Option<Rc<Proj>>>> = const { RefCell::new(Vec::new()) };
}
/// What making one laser's `Proj` counts on the meter: as much as the dearest takes.
const PROJ_COST: u64 = 3_500_000;
/// One more laser's target view made ahead of the wheel wanting it (a tick's work, never a frame's: lib.rs's `tick`
/// calls this while the tick has room): whether there was one left to make.
pub fn warm() -> bool {
    let next = PROJS.with(|p| {
        let p = p.borrow();
        (0..LASERS.len()).find(|&i| p.get(i).is_none_or(Option::is_none))
    });
    match next {
        Some(i) => {
            Proj::get(i);
            true
        }
        None => false,
    }
}
impl Proj {
    /// Laser `i`'s, made once and kept.
    pub fn get(i: usize) -> Rc<Proj> {
        if let Some(p) = PROJS.with(|p| p.borrow().get(i).cloned().flatten()) {
            return p;
        }
        let made = Rc::new(Proj::of(LASERS[i].key));
        crate::meter::spend(PROJ_COST);
        PROJS.with(|p| {
            let mut p = p.borrow_mut();
            if p.len() < LASERS.len() {
                p.resize(LASERS.len(), None);
            }
            p[i] = Some(made.clone());
        });
        made
    }
    pub fn of(key: &str) -> Proj {
        let f = diagram::footprint(key);
        crate::trace("proj: footprint");
        let ext = diagram::extent(key);
        let mut p = Proj { rim: f.rim, shaft: f.shaft, flattens: f.flattens, reach: f.reach, you: f.you, fills: Vec::new(), regions: Vec::new(), lines: Vec::new(), rings: Vec::new(), bands: Vec::new(), words: Vec::new(), ext };
        for e in &f.extras {
            match e {
                Extra::Fill(pts) => {
                    let pr: Vec<(f32, f32)> = project_line(pts, true, ext)
                        .into_iter()
                        .map(|(x, y)| {
                            let d = x.hypot(y);
                            if d > 1.0 { (x / d, y / d) } else { (x, y) }
                        })
                        .collect();
                    p.fills.push(pr);
                }
                Extra::Region(parts, pts) => {
                    let inside = |v: Vec<(f32, f32)>| -> Vec<(f32, f32)> {
                        v.into_iter()
                            .map(|(x, y)| {
                                let d = x.hypot(y);
                                if d > 1.0 { (x / d, y / d) } else { (x, y) }
                            })
                            .collect()
                    };
                    let outlines: Vec<Vec<(f32, f32)>> = pts.iter().map(|v| inside(squared(v, ext))).collect();
                    // (outlines of square steps on the view too: filled with the rectangles they close, so the fill
                    // keeps to them exactly; any other, its pieces projected)
                    let square = outlines.iter().all(|v| (0..v.len()).all(|k| {
                        let (a, b) = (v[k], v[(k + 1) % v.len()]);
                        a.0 == b.0 || a.1 == b.1
                    }));
                    let parts = if square { rect_pieces(&outlines) } else { parts.iter().map(|q| inside(project_line(q, true, ext))).collect() };
                    p.regions.push((parts, outlines));
                }
                Extra::Line(pts, closed) => {
                    for piece in clip(&project_line(pts, *closed, ext), *closed) {
                        let whole = *closed && piece.len() > pts.len();
                        p.lines.push((piece, whole));
                    }
                }
                Extra::Ring((cx, cy), r, dashed) => {
                    let circle: Vec<(f32, f32)> = (0..48)
                        .map(|k| {
                            let a = k as f32 / 48.0 * std::f32::consts::TAU;
                            (cx + r * a.cos(), cy + r * a.sin())
                        })
                        .collect();
                    let pr = project_line(&circle, true, ext);
                    let all_in = pr.iter().all(|q| q.0 * q.0 + q.1 * q.1 <= 1.0);
                    for piece in clip(&pr, true) {
                        p.rings.push((piece, *dashed && all_in || *dashed));
                    }
                }
                Extra::Band(a, b) => p.bands.push((diagram::scale_in(*a, ext).min(1.0), diagram::scale_in(*b, ext).min(1.0))),
                Extra::Word((x, y), w) => p.words.push((project(*x, *y, ext), w)),
            }
        }
        // (a footprint drawn square step by square step, the Unloading's chunks, is itself what it flattens: no round
        // ring for that over it, peeping out between its steps; the plate still says how far)
        if !p.regions.is_empty() {
            p.flattens = 0.0;
        }
        p
    }
}

/// The plate's motion: the name sliding as it changes, the facts fading over, the picture's two slots crossfading.
#[derive(Default)]
struct Plate {
    name: Option<usize>,
    old: Option<usize>,
    name_t: f32,
    stats: Option<usize>,
    stats_o: f32,
    /// What it says the laser does to the player (`plate_tag`), as shown: it fades over with the facts when a
    /// setting changes it.
    tag: String,
    /// What it says of the player's view settings (`plate_far`), as shown: it fades over with the facts too.
    far: Option<catalog::Far>,
    art: [(Option<usize>, f32); 2],
    art_on: usize,
}

pub struct Uplink {
    /// The class shown, the laser pointed at.
    pub group: usize,
    pub focus: Option<usize>,
    /// The fields' typing: what has been typed while one has the keyboard, and whether it is the seed's.
    pub typing: Option<String>,
    pub seed_typing: bool,
    /// How much the loaded laser's blade and the plate say LOADING (its pass being built: `Ctx::loading`), eased: in
    /// only once the wait has lasted a moment (`overlay::MOMENT`), so a load of a few frames never flashes.
    load_o: f32,
    /// The laser picked, and when: the wheel closes as its motion ends (`finished`).
    pub picked: Option<(usize, f32)>,
    /// When the game closed the wheel's screen itself (Escape, another screen, the player dying): from then the wheel
    /// is never painted on a screen again, only its leaving drawn over the game (`leave`).
    pub left: Option<f32>,
    /// Whether the screen has been seen open (the game gave a cursor on it): a cursor gone after that is the game
    /// having closed it.
    pub seen: bool,
    /// A laser this game can't play was clicked: its note on the plate lights for a moment (1, fading to 0).
    pub(super) nudge: f32,
    /// The settings page: open, its opacity, when it opened.
    pub sheet: bool,
    /// The settings page's opening: how far the hub's circle has opened out into its panel (0 the hub, 1 the page),
    /// its rows' opacity (they come in once the panel is whole and go before it draws back), and when they came.
    sheet_o: f32,
    sheet_t: f32,
    rows_o: f32,
    /// The page's backing as drawn last (for the tests: nothing of the page outside it).
    pub sheet_rect: Option<Rect>,
    /// Each control's hover, press and state, eased (`fx`), and the sliding pills of the choice rows (a key a row:
    /// the band's rows from 0, the page's from 100), their left, width and how far under the row's first line (a row
    /// too long for a small hub takes two).
    fx: Vec<(Hit, f32, f32, f32)>,
    pills: Vec<(u32, Spring, Spring, Spring)>,
    /// The flying speed's bar: where its fill ends, eased (0 to 1 along it).
    fly_s: Spring,
    /// The target view's reach, eased (its log, so a step from 400 to 1200 takes as long as one back), where it goes,
    /// and its labelled rings, each with its opacity (fading out as it leaves, in as it arrives).
    ext: Spring,
    ext_to: f32,
    marks: Vec<(f32, f32)>,
    now: f32,
    core_s: f32,
    core_o: f32,
    /// How much of the backdrop is there (`veil`): rising from none as the wheel opens, 1 while it is up, then fading
    /// as the wheel does.
    veil: f32,
    ui_o: f32,
    mem: Vec<usize>,
    blades: Vec<Blade>,
    /// A class turning: when the next one comes in, which, and which way.
    turning: Option<(f32, usize, f32)>,
    scrolled: f32,
    h: Spring,
    /// The ring outside the hub (the gap, the blades, the orbit) as a share of its design size, eased (`fit`).
    z: Spring,
    z_to: f32,
    /// A load with the wheel staying open (a setting clicked under a pointed laser): the laser loaded before, and when
    /// (`loaded_here`): the loaded marks cross over from its blade to the new one.
    load_from: Option<usize>,
    load_t: f32,
    /// The plate's top as last drawn, and on which GUI: the wheel keeps clear of it.
    pub plate_y: Option<(Map, f32)>,
    /// The shapes the last frame gave, handed back once drawn (`recycle`), the parts of them that stand as long as
    /// their keys do (`Pen::keep`), how many shapes that frame gave, and how many of this frame's were left standing.
    recycled: Option<Vec<Shape>>,
    pub(super) kept: Vec<(Key, u32, u32)>,
    given: (usize, usize),
    pub stood: usize,
    /// `wheel`'s answer, for what it goes by (the GUI, the hub's radius, the ring's share, the room).
    wheel_at: std::cell::Cell<Option<((Map, u32, u32, u32, u32), (f32, f32, f32))>>,
    /// How the plate's facts are set on this GUI (`draw::PlateFit`).
    pub(super) plate_fit: Option<(Map, draw::PlateFit)>,
    /// Whether the player's view settings fall short of any laser (`catalog::any_far_note`), for the settings last
    /// asked about: the plate then keeps a line's room whichever laser it shows.
    pub(super) far_any: Option<(catalog::View, bool)>,
    dr: Spring,
    dy: Spring,
    fl: Spring,
    reach: Spring,
    you: Spring,
    cr: Vec<Spring>,
    colour: u32,
    target_of: Option<usize>,
    /// The extras' two slots (a laser, opacity, scale, fading in or out).
    xs: [(Option<usize>, f32, f32, f32); 2],
    xs_on: usize,
    cls_g: Option<usize>,
    cls_o: f32,
    cls_r: f32,
    cls_dir: f32,
    need_a: f32,
    need_o: f32,
    /// The laser whose rows the band shows, since when, and each row's pill (its left and width).
    hub_for: Option<usize>,
    rows_t: f32,
    /// What is pointed at as the cursor crosses the blades: since when, and what was before a run of brief crossings
    /// (a blade crossed only on the way into the hub doesn't count: `point`).
    focus_t: f32,
    focus_was: Option<usize>,
    /// The laser shown, and since when (the band follows it once it has held `BRIEF`).
    shown_last: Option<usize>,
    shown_t: f32,
    plate: Plate,
    drift: f32,
    dt: f32,
    cursor: Option<(f32, f32)>,
    /// The speed a click on the bar would give, while the cursor is on it.
    pub bar_hover: Option<f32>,
    pub map: Map,
    fonts: Fonts,
    places: HashMap<(usize, usize, bool, u32), Rc<Placed>>,
    places_map: Option<Map>,
    proj: HashMap<usize, Rc<Proj>>,
    /// What the last paint drew where: the regions a click can land on (the last on top), and for the tests its labels,
    /// solids and blades.
    hits: Vec<(Back, Hit)>,
    pub labs: Vec<Lab>,
    pub solids: Vec<(Back, u8)>,
    pub wedges: Vec<Back>,
    /// The wheel's outermost line as drawn (its middle and radius) and the plates on its orbit (LOADED, the class's
    /// name), for the audit: nothing else may come near them.
    pub rim: Option<(f32, f32, f32)>,
    pub on_orbit: Vec<Rect>,
    /// The strike line's pieces as drawn last, and which of `labs` are the band's (for the tests: none of its pieces
    /// over a row of settings).
    pub strike_segs: Vec<((f32, f32), (f32, f32))>,
    pub band_labs: (usize, usize),
}

impl Uplink {
    /// The wheel opening on the loaded laser's class.
    pub fn open(c: &Ctx, map: Map) -> Uplink {
        let group = catalog::entry(LASERS[c.loaded].key).class;
        let mut u = Uplink {
            group,
            focus: None,
            typing: None,
            seed_typing: false,
            load_o: 0.0,
            picked: None,
            left: None,
            seen: false,
            nudge: 0.0,
            sheet: false,
            sheet_o: 0.0,
            sheet_t: 0.0,
            rows_o: 0.0,
            sheet_rect: None,
            fx: Vec::new(),
            pills: Vec::new(),
            fly_s: Spring::at(f32::NAN),
            ext: Spring::at(diagram::extent(LASERS[c.loaded].key).ln()),
            ext_to: diagram::extent(LASERS[c.loaded].key),
            marks: diagram::marks(diagram::extent(LASERS[c.loaded].key)).iter().map(|&k| (k, 1.0)).collect(),
            now: 0.0,
            core_s: 0.82,
            core_o: 0.0,
            veil: 0.0,
            ui_o: 0.0,
            mem: Vec::new(),
            blades: Vec::new(),
            turning: None,
            scrolled: -1.0,
            h: Spring::at(map.l(geo::BASE) * 0.7),
            z: Spring::at(1.0),
            z_to: 1.0,
            load_from: None,
            load_t: -1.0,
            plate_y: None,
            recycled: None,
            kept: Vec::new(),
            given: (0, 0),
            stood: 0,
            wheel_at: std::cell::Cell::new(None),
            plate_fit: None,
            far_any: None,
            dr: Spring::at(map.l(geo::BASE - 10.0)),
            dy: Spring::at(0.0),
            fl: Spring::at(0.0),
            reach: Spring::at(0.0),
            you: Spring::at(0.0),
            cr: vec![Spring::default(); RIM],
            colour: LASERS[c.loaded].rgb,
            target_of: None,
            xs: [(None, 0.0, 1.0, 0.0); 2],
            xs_on: 0,
            cls_g: None,
            cls_o: 0.0,
            cls_r: 0.0,
            cls_dir: 1.0,
            need_a: -90.0,
            need_o: 0.0,
            hub_for: Some(c.loaded).filter(|&i| !rows(i).is_empty()),
            rows_t: 0.0,
            focus_t: 0.0,
            focus_was: None,
            shown_last: Some(c.loaded),
            shown_t: 0.0,
            plate: Plate::default(),
            drift: 0.0,
            dt: 1.0 / 60.0,
            cursor: None,
            bar_hover: None,
            map,
            fonts: Fonts::default(),
            places: HashMap::new(),
            places_map: None,
            proj: HashMap::new(),
            hits: Vec::new(),
            labs: Vec::new(),
            solids: Vec::new(),
            wedges: Vec::new(),
            rim: None,
            on_orbit: Vec::new(),
            strike_segs: Vec::new(),
            band_labs: (0, 0),
        };
        u.build(group, -55.0);
        u.open_blades();
        u.target(c.loaded, true);
        // (the plate measured once, so the wheel opens already clear of it)
        u.measure_plate(c);
        u.z_to = u.z_for(c);
        u.z = Spring::at(u.z_to);
        u
    }
    /// The laser shown: the one pointed at, or the loaded one.
    pub fn shown(&self, c: &Ctx) -> usize {
        self.focus.unwrap_or(c.loaded)
    }
    /// Since when the wheel is going (a pick, or the game having closed its screen), if it is.
    fn going(&self) -> Option<f32> {
        self.picked.map(|(_, t)| t).or(self.left)
    }
    /// The pick's or the leaving's motion is over: the screen can close, the wheel go.
    pub fn finished(&self) -> bool {
        self.going().is_some_and(|t| self.now - t >= 0.56)
    }
    /// The game closed the wheel's screen: the wheel leaves as a pick does (the blades shut, it fades out), drawn over
    /// the game from now on; the keyboard and the settings page let go.
    pub fn leave(&mut self) {
        if self.left.is_some() {
            return;
        }
        self.left = Some(self.now);
        self.typing = None;
        self.seed_typing = false;
        self.sheet = false;
        if self.picked.is_none() {
            self.focus = None;
            let now = self.now;
            for (j, b) in self.blades.iter_mut().enumerate() {
                b.go = Some((now + 0.04 + j as f32 * 0.012, 55.0, 0.15, 0.0));
            }
        }
    }
    /// The plate measured as it will stand, for the wheel's room.
    fn measure_plate(&mut self, c: &Ctx) {
        let i = self.shown(c);
        self.plate.tag = plate_tag(c, i);
        self.plate.far = plate_far(c, i);
        self.plate.stats = Some(i);
        let mut fonts = std::mem::take(&mut self.fonts);
        let mut p = Pen::new(&mut fonts, self.map);
        let mut hits = Vec::new();
        self.plate(&mut p, c, i, 1.0, &mut hits, false);
        drop(p);
        self.fonts = fonts;
    }
    fn build(&mut self, g: usize, rot: f32) {
        self.mem = catalog::members(g);
        self.blades = self.mem.iter().map(|&i| Blade { i, a: rot, s: 0.15, o: 0.0, hv: 0.0, flash: 0.0, go: None, ta: rot, ts: 0.15, to: 0.0 }).collect();
    }
    fn open_blades(&mut self) {
        let now = self.now;
        for (j, b) in self.blades.iter_mut().enumerate() {
            b.go = Some((now + 0.04 + j as f32 * 0.026, 0.0, 1.0, 1.0));
        }
    }
    fn shut(&mut self, rot: f32) {
        let now = self.now;
        for (j, b) in self.blades.iter_mut().enumerate() {
            b.go = Some((now + j as f32 * 0.012, rot, 0.15, 0.0));
        }
    }
    /// Turn to class `g` (`dir` the way the arrows went).
    pub fn set_group(&mut self, g: usize, dir: f32) {
        let n = CLASSES.len();
        let g = g % n;
        if g == self.group {
            return;
        }
        self.group = g;
        self.focus = None;
        self.focus_was = None;
        self.cls_dir = dir;
        self.shut(dir * 55.0);
        self.turning = Some((self.now + 0.21, g, dir));
    }
    pub fn turn(&mut self, dir: i32) {
        let n = CLASSES.len() as i32;
        self.set_group(((self.group as i32 + dir).rem_euclid(n)) as usize, dir as f32);
    }
    /// How lit the note of a laser this game can't play is, after a click on it (1 at the click, fading to 0).
    pub fn note_lit(&self) -> f32 {
        self.nudge
    }
    /// Whether the class can turn now: not under the settings page, nor as the wheel goes.
    pub fn can_turn(&self) -> bool {
        !self.sheet && self.going().is_none()
    }
    /// The scroll wheel's notches: a class a turn (at most one every `TURN_GAP`).
    pub fn scroll(&mut self, notches: f32) {
        if notches.abs() < 0.5 {
            return;
        }
        self.key_turn(if notches > 0.0 { -1 } else { 1 });
    }
    /// The class turned by a key or the scroll wheel (`dir` -1 the one before, as the left arrow): at most one every
    /// `TURN_GAP`, however fast a held key repeats, so each turn is seen. Whether it turned.
    pub fn key_turn(&mut self, dir: i32) -> bool {
        if !self.can_turn() || self.now - self.scrolled < TURN_GAP {
            return false;
        }
        self.scrolled = self.now;
        self.turn(dir);
        true
    }
    /// Enter: the laser shown (the one pointed at, else the loaded one) loaded, as a click on its blade loads it; on
    /// the wheel only (not under the settings page, nor as it goes).
    pub fn enter(&mut self, c: &Ctx) -> Act {
        if !self.can_turn() {
            return Act::Nothing;
        }
        let i = self.shown(c);
        if crate::unavailable(LASERS[i].key).is_some() {
            return Act::Refused;
        }
        self.pick(i);
        Act::Load(i)
    }
    /// The diagram's, the plate's and the band's targets for the laser shown.
    fn target(&mut self, i: usize, at_once: bool) {
        if self.target_of == Some(i) && !at_once {
            return;
        }
        self.target_of = Some(i);
        let p = self.proj.entry(i).or_insert_with(|| Proj::get(i));
        for (k, s) in self.cr.iter_mut().enumerate() {
            if at_once {
                *s = Spring::at(p.rim[k]);
            }
        }
        if at_once {
            self.fl = Spring::at(p.flattens);
            self.reach = Spring::at(p.reach);
            self.you = Spring::at(p.you);
        }
        self.colour = LASERS[i].rgb;
        self.ext_to = diagram::extent(LASERS[i].key);
        if at_once {
            self.ext = Spring::at(self.ext_to.ln());
        }
        if self.xs[self.xs_on].0 != Some(i) {
            self.xs[self.xs_on].3 = 0.0;
            self.xs_on ^= 1;
            self.xs[self.xs_on] = (Some(i), 0.0, 0.94, 1.0);
        }
        if at_once {
            self.xs[self.xs_on].1 = 1.0;
            self.xs[self.xs_on].2 = 1.0;
        }
    }
    /// Where the cursor is: what is pointed at follows it (over the hub it stays, so the band's settings can be
    /// reached; away from the wheel, nothing).
    fn point(&mut self, x: f32, y: f32) {
        if self.sheet || self.going().is_some() {
            return;
        }
        let (cx, cy, z) = self.wheel();
        let r = (x - cx).hypot(y - cy);
        let h = self.h.x * self.core_s;
        if r < h - self.map.l(2.0) {
            // over the hub what is pointed at stays; a blade only crossed on the way in gives way to what was before
            if self.focus != self.focus_was && self.now - self.focus_t < BRIEF {
                self.focus = self.focus_was;
                self.focus_t = self.now - BRIEF;
            }
            return;
        }
        let r1 = h + z * self.core_s * self.map.l(geo::GAP + geo::BW);
        let f = (r <= r1 + self.map.l(REACH)).then(|| self.blade_at(x, y)).flatten();
        if f != self.focus {
            if self.now - self.focus_t >= BRIEF {
                self.focus_was = self.focus;
            }
            self.focus_t = self.now;
            self.focus = f;
        }
    }
    /// The laser whose blade lies towards (x, y). As the class turns it is the class coming in that answers, where its
    /// blades will stand: a quick click after a turn never loads a laser of the class just left.
    fn blade_at(&self, x: f32, y: f32) -> Option<usize> {
        let (cx, cy, _) = self.wheel();
        let a = (y - cy).atan2(x - cx).to_degrees();
        let mem: &[usize] = self.turning.map_or(&self.mem[..], |(_, g, _)| catalog::members_of(g));
        let n = mem.len();
        (0..n)
            .min_by(|&p, &q| {
                let d = |j: usize| ((mid(j, n) - a + 540.0).rem_euclid(360.0) - 180.0).abs();
                d(p).total_cmp(&d(q))
            })
            .map(|j| mem[j])
    }
    /// The regions a click can land on, from the last paint (the last on top).
    pub fn hits(&self) -> &[(Back, Hit)] {
        &self.hits
    }
    /// What lies under the cursor, from the last paint: a control, or a blade.
    pub fn hit(&self, x: f32, y: f32) -> Option<Hit> {
        self.hits.iter().rev().find(|(b, _)| b.holds(&Rect { x, y, w: 0.0, h: 0.0 }, 0.0)).map(|(_, h)| *h)
    }
    /// A click at (x, y).
    pub fn click(&mut self, x: f32, y: f32, c: &Ctx) -> Act {
        if self.going().is_some() {
            return Act::Nothing;
        }
        let hit = self.hit(x, y);
        if let Some(h) = hit {
            self.press(h);
        }
        // (a click anywhere but the field takes the keyboard from it)
        let field = if self.seed_typing { Hit::SeedField } else { Hit::FlyField };
        if self.typing.is_some() && hit != Some(field) {
            self.typing = None;
            self.seed_typing = false;
        }
        match hit {
            Some(Hit::Terrain) => Act::Terrain(!c.terrain),
            Some(Hit::Settings) => {
                self.open_sheet();
                Act::Turned
            }
            Some(Hit::Back) => {
                self.shut_sheet();
                Act::Turned
            }
            Some(Hit::Stop) => Act::Stop,
            Some(Hit::Arrow(d)) => {
                self.turn(i32::from(d));
                Act::Turned
            }
            Some(Hit::Opt(row, k, i)) => Act::Opt(row, k, i),
            Some(Hit::Sheet | Hit::Plate) => Act::Nothing,
            Some(Hit::SheetTerrain(on)) => Act::Terrain(on),
            Some(Hit::SheetQuality(q)) => Act::Quality(q),
            Some(Hit::SheetPanel(on)) => Act::Panel(on),
            Some(Hit::FlyBar(x0, w)) => Act::Fly(crate::wheel::bar_speed((x - x0) / w)),
            Some(Hit::FlyField) => {
                if self.seed_typing {
                    self.typing = None;
                }
                self.seed_typing = false;
                self.typing.get_or_insert_with(String::new);
                Act::Field
            }
            Some(Hit::SeedField) => {
                if !self.seed_typing {
                    self.typing = None;
                }
                self.seed_typing = true;
                self.typing.get_or_insert_with(String::new);
                Act::Field
            }
            Some(Hit::SeedLock(on)) => Act::SeedLock(on),
            None if self.sheet => {
                self.shut_sheet();
                Act::Turned
            }
            None => {
                let (cx, cy, z) = self.wheel();
                let r = (x - cx).hypot(y - cy);
                let h = self.h.x * self.core_s;
                let r1 = h + z * self.core_s * self.map.l(geo::GAP + geo::BW);
                // (as far out as a blade lights under the pointer: a lit blade is one a click loads)
                if r < h - self.map.l(2.0) || r > r1 + self.map.l(REACH) {
                    return Act::Nothing;
                }
                match self.blade_at(x, y) {
                    Some(i) if crate::unavailable(LASERS[i].key).is_some() => {
                        self.nudge = 1.0;
                        Act::Refused
                    }
                    Some(i) => {
                        self.pick(i);
                        Act::Load(i)
                    }
                    None => Act::Nothing,
                }
            }
        }
    }
    /// The settings page opening: the blades fold into the hub as its circle opens out into the page.
    fn open_sheet(&mut self) {
        self.sheet = true;
        self.focus = None;
        let now = self.now;
        for (j, b) in self.blades.iter_mut().enumerate() {
            b.go = Some((now + j as f32 * 0.012, 0.0, 0.62, 0.0));
        }
    }
    /// The page going back: its rows go, it draws back into the hub, and the blades come out again.
    fn shut_sheet(&mut self) {
        if !self.sheet {
            return;
        }
        self.sheet = false;
        self.typing = None;
        self.seed_typing = false;
        let now = self.now;
        for (j, b) in self.blades.iter_mut().enumerate() {
            b.go = Some((now + 0.3 + j as f32 * 0.026, 0.0, 1.0, 1.0));
        }
    }
    /// A control's eased hover (towards the cursor being on it), press (a flash at the click, fading) and state
    /// (towards `on`: a switch on, a field with the keyboard), moved on by this frame.
    pub(super) fn fx(&mut self, h: Hit, hover: Option<Hit>, on: bool) -> (f32, f32, f32) {
        let h = fx_key(h);
        let lit = hover.map(fx_key) == Some(h);
        let dt = self.dt;
        let k = match self.fx.iter().position(|e| e.0 == h) {
            Some(k) => k,
            None => {
                self.fx.push((h, 0.0, 0.0, if on { 1.0 } else { 0.0 }));
                self.fx.len() - 1
            }
        };
        let e = &mut self.fx[k];
        e.1 = ease(e.1, if lit { 1.0 } else { 0.0 }, 0.22, dt);
        e.2 = ease(e.2, 0.0, 0.1, dt);
        e.3 = ease(e.3, if on { 1.0 } else { 0.0 }, 0.2, dt);
        (e.1, e.2, e.3)
    }
    fn press(&mut self, h: Hit) {
        let h = fx_key(h);
        match self.fx.iter_mut().find(|e| e.0 == h) {
            Some(e) => e.2 = 1.0,
            None => self.fx.push((h, 0.0, 1.0, 0.0)),
        }
    }
    /// A row's pill (its left, its width, how far under the row's first line), sliding to the choice at `x`, `w`,
    /// `down`; where it is now.
    pub(super) fn pill(&mut self, key: u32, x: f32, w: f32, down: f32) -> (f32, f32, f32) {
        let dt = self.dt;
        let k = match self.pills.iter().position(|e| e.0 == key) {
            Some(k) => k,
            None => {
                self.pills.push((key, Spring::at(x), Spring::at(w), Spring::at(down)));
                self.pills.len() - 1
            }
        };
        let (_, px, pw, pd) = &mut self.pills[k];
        px.to(x, 18.0, dt);
        pw.to(w, 18.0, dt);
        pd.to(down, 18.0, dt);
        (px.x, pw.x, pd.x)
    }
    /// The page's eased fill of the flying speed's bar (0 to 1), towards `t`.
    pub(super) fn fly_fill(&mut self, t: f32) -> f32 {
        if self.fly_s.x.is_nan() {
            self.fly_s = Spring::at(t);
        }
        self.fly_s.to(t, 16.0, self.dt);
        self.fly_s.x
    }
    /// How much of the backdrop (the world's blur and dim under the wheel) is there: none as the wheel opens, coming
    /// in with it (the wheel's own ease, `VEIL_IN`), all of it while the wheel is up, then fading exactly as the wheel
    /// itself does (a pick or the leaving taking it: the same moment's wait, the same ease), to next to none as the
    /// wheel is gone. A wheel that goes while it is still opening lets go from what had come, with no step; once it
    /// is going it never rises again.
    pub fn veil(&self) -> f32 {
        self.veil
    }
    /// A wheel opened while the last one's leaving still lingered: its backdrop goes on from what was left of that
    /// one's (`v`), never from none.
    pub fn veil_from(&mut self, v: f32) {
        self.veil = v.clamp(0.0, 1.0);
    }
    /// Laser `i` loaded with the wheel staying open (a setting of it clicked while it was pointed at): its blade flashes
    /// as a pick's does, and the loaded marks (the arc and LOADED) cross over to it from `was`'s blade (`loaded_mark`).
    pub fn loaded_here(&mut self, was: usize, i: usize) {
        self.load_from = Some(was);
        self.load_t = self.now;
        if let Some(b) = self.blades.iter_mut().find(|b| b.i == i) {
            b.flash = 0.85;
        }
    }
    /// How much of the loaded marks laser `i`'s blade carries now (the loaded one 1, the rest 0; across a load with the
    /// wheel open, the new one's coming in as the old one's go).
    pub fn loaded_mark(&self, i: usize, loaded: usize) -> f32 {
        let k = soft((self.now - self.load_t) / LOAD_CROSS);
        if i == loaded {
            if self.load_from.is_some() { k } else { 1.0 }
        } else if self.load_from == Some(i) {
            1.0 - k
        } else {
            0.0
        }
    }
    /// How much the wheel says LOADING (0 to 1).
    pub fn load_o(&self) -> f32 {
        self.load_o
    }
    /// A laser picked: it flashes, the blades shut and the wheel fades out.
    pub fn pick(&mut self, i: usize) {
        self.picked = Some((i, self.now));
        self.focus = None;
        self.typing = None;
        // (picked as the class turned: the one coming in stays away, the wheel is going)
        self.turning = None;
        if let Some(b) = self.blades.iter_mut().find(|b| b.i == i) {
            b.flash = 1.0;
        }
        let now = self.now;
        for (j, b) in self.blades.iter_mut().enumerate() {
            b.go = Some((now + 0.15 + j as f32 * 0.012, 55.0, 0.15, 0.0));
        }
    }

    /// A frame: the motion moved on by `dt` seconds with the cursor where it is, and the shapes to paint.
    pub fn frame(&mut self, dt: f32, c: &Ctx, map: Map, cursor: Option<(f32, f32)>) -> Vec<Shape> {
        let dt = dt.clamp(0.0, 0.25);
        self.now += dt;
        if map != self.map {
            self.map = map;
        }
        if self.places_map != Some(map) || self.places.len() > 400 {
            self.places.clear();
            self.places_map = Some(map);
        }
        if let Some((x, y)) = cursor
            && self.cursor != Some((x, y))
        {
            self.cursor = Some((x, y));
            self.point(x, y);
        }
        if let Some((t, g, dir)) = self.turning
            && self.now >= t
        {
            self.turning = None;
            self.build(g, -dir * 55.0);
            self.open_blades();
        }
        let shown = self.shown(c);
        self.target(shown, false);
        crate::trace("wheel: target");
        self.step(dt, c);
        crate::trace("wheel: step");
        let shapes = self.paint(c);
        self.given = (shapes.as_ptr() as usize, shapes.len());
        // (a shape made is some 900 instructions, with the game's taking it in; one left standing only that, some 300)
        crate::meter::spend((shapes.len() - self.stood) as u64 * 900 + self.stood as u64 * 300);
        shapes
    }
    /// The shapes `frame` last gave, handed back once they are drawn, exactly as they were given (that very list, not
    /// a copy, with nothing added or changed): the next frame writes over them, and leaves standing the parts that
    /// have not moved, so a wheel at rest makes a third of its shapes. Without them the next frame makes every shape,
    /// as the first does.
    pub fn recycle(&mut self, shapes: Vec<Shape>) {
        if (shapes.as_ptr() as usize, shapes.len()) == self.given {
            self.recycled = Some(shapes);
        }
    }

    /// The motion: everything eased towards where it should be.
    fn step(&mut self, dt: f32, c: &Ctx) {
        let m = self.map;
        // the wheel opening (expo), the pick fading it out, the settings page over it
        let picked = self.going().map(|t| self.now - t);
        match picked {
            Some(p) if p > 0.12 => {
                self.core_s = ease(self.core_s, 0.9, 0.09, dt);
                self.core_o = ease(self.core_o, 0.0, 0.14, dt);
                // (the backdrop with it: `veil`)
                self.veil = ease(self.veil, 0.0, 0.14, dt);
            }
            Some(_) => {}
            None => {
                self.core_s = ease(self.core_s, 1.0, 0.1, dt);
                self.core_o = ease(self.core_o, 1.0, 0.2, dt);
                // (the backdrop comes in with it, and is whole from there)
                self.veil = ease(self.veil, 1.0, VEIL_IN, dt);
                if self.veil > 0.995 {
                    self.veil = 1.0;
                }
            }
        }
        self.ui_o = ease(self.ui_o, if picked.is_some() { 0.0 } else { 1.0 }, 0.2, dt);
        self.nudge = ease(self.nudge, 0.0, 0.06, dt);
        // the settings page: the hub opens out into it (expo), then its rows come in; going back the rows go first and
        // then it draws back into the hub
        let whole = self.sheet && self.sheet_o > 0.97;
        if whole && self.rows_o < 0.001 {
            self.sheet_t = self.now;
        }
        self.rows_o = ease(self.rows_o, if whole { 1.0 } else { 0.0 }, if self.sheet { 0.2 } else { 0.32 }, dt);
        if self.sheet {
            self.sheet_o = ease(self.sheet_o, 1.0, 0.2, dt);
        } else if self.rows_o < 0.02 {
            self.sheet_o = ease(self.sheet_o, 0.0, 0.18, dt);
        }
        // the hub and the diagram, for the rows the laser shown has (the pointed one, or with nothing pointed at the
        // loaded one: its settings are always there to reach)
        let shown = self.shown(c);
        if self.shown_last != Some(shown) {
            self.shown_last = Some(shown);
            self.shown_t = self.now;
        }
        let n = self.hub_for.map_or(0, |f| rows(f).len());
        let (th, tdr, tdy) = self.hub_layout(n);
        self.h.to(th, 15.0, dt);
        self.z_to = self.z_for(c);
        self.z.to(self.z_to, 15.0, dt);
        self.dr.to(tdr, 15.0, dt);
        self.dy.to(tdy, 15.0, dt);
        if let Some(i) = self.target_of
            && let Some(p) = self.proj.get(&i)
        {
            self.fl.to(p.flattens, 12.0, dt);
            self.reach.to(p.reach, 12.0, dt);
            self.you.to(p.you, 12.0, dt);
            for (k, s) in self.cr.iter_mut().enumerate() {
                s.to(p.rim[k], 12.0, dt);
            }
        }
        // the view's reach, and its rings coming and going with it
        self.ext.to(self.ext_to.ln(), 12.0, dt);
        let want = diagram::marks(self.ext_to);
        for &k in want {
            if !self.marks.iter().any(|e| e.0 == k) {
                self.marks.push((k, 0.0));
            }
        }
        for e in self.marks.iter_mut() {
            e.1 = ease(e.1, if want.contains(&e.0) { 1.0 } else { 0.0 }, 0.12, dt);
        }
        self.marks.retain(|e| want.contains(&e.0) || e.1 > 0.01);
        self.marks.sort_by(|a, b| a.0.total_cmp(&b.0));
        for q in self.xs.iter_mut() {
            q.1 = ease(q.1, q.3, 0.12, dt);
            q.2 = ease(q.2, if q.3 > 0.5 { 1.0 } else { 0.94 }, 0.12, dt);
        }
        // the band's rows
        // (after `BRIEF`, so a blade crossed on the way into the hub never flips the settings under the cursor)
        let rows_for = Some(shown).filter(|&i| !rows(i).is_empty());
        if rows_for != self.hub_for && self.now - self.shown_t >= BRIEF {
            self.hub_for = rows_for;
            self.rows_t = self.now;
            self.pills.retain(|e| e.0 >= 100);
        }
        // the blades
        let now = self.now;
        let focus = self.focus;
        for b in self.blades.iter_mut() {
            if let Some((t, a, s, o)) = b.go
                && now >= t
            {
                (b.ta, b.ts, b.to) = (a, s, o);
                b.go = None;
            }
            b.a = ease(b.a, b.ta, 0.15, dt);
            b.s = ease(b.s, b.ts, 0.17, dt);
            b.o = ease(b.o, b.to, 0.2, dt);
            b.hv = ease(b.hv, if focus == Some(b.i) { 1.0 } else { 0.0 }, 0.16, dt);
            b.flash *= pow60(0.9, dt);
        }
        // the class's name on the orbit: it slides out along it and the next slides in
        if self.cls_g != Some(self.group) && self.cls_o < 0.02 {
            self.cls_g = Some(self.group);
            self.cls_r = -self.cls_dir * 5.0;
        }
        let here = self.cls_g == Some(self.group);
        self.cls_o = ease(self.cls_o, if here { 1.0 } else { 0.0 }, 0.18, dt);
        self.cls_r = ease(self.cls_r, if here { 0.0 } else { self.cls_dir * 5.0 }, 0.14, dt);
        // the strike line from the pointed blade; with nothing pointed at, a quieter one from the loaded laser's blade
        // (if it is in the class shown), tying the view and the settings under it to that blade
        let n = self.mem.len();
        let tied = focus.or(Some(c.loaded)).filter(|i| self.mem.contains(i));
        if let Some(j) = tied.and_then(|f| self.mem.iter().position(|&i| i == f)) {
            if self.need_o < 0.02 {
                self.need_a = mid(j, n);
            }
            let d = (mid(j, n) - self.need_a + 540.0).rem_euclid(360.0) - 180.0;
            self.need_a += d * (1.0 - pow60(0.84, dt));
        }
        let want = match tied {
            _ if self.going().is_some() || self.turning.is_some() => 0.0,
            Some(_) if focus.is_some() => 1.0,
            // (coming in with its blade as the wheel opens or the class turns)
            Some(i) => QUIET_LINE * self.blades.iter().find(|b| b.i == i).map_or(0.0, |b| soft((b.o - 0.5) / 0.5)),
            None => 0.0,
        };
        self.need_o = ease(self.need_o, want, 0.16, dt);
        // the plate: its name slides, its facts fade over, its picture crossfades
        let shown = self.shown(c);
        if self.plate.name != Some(shown) {
            self.plate.old = self.plate.name;
            self.plate.name = Some(shown);
            self.plate.name_t = now;
        }
        // LOADING on the loaded blade and the plate: in once the wait has lasted a moment, out as the pass is ready
        let loading = c.loading.is_some_and(|t| t >= overlay::MOMENT || self.load_o > 0.01);
        self.load_o = ease(self.load_o, if loading { 1.0 } else { 0.0 }, 0.15, dt);
        if !loading && self.load_o < 0.01 {
            self.load_o = 0.0;
        }
        let tag = plate_tag(c, shown);
        let far = plate_far(c, shown);
        if self.plate.stats != Some(shown) || self.plate.tag != tag || self.plate.far != far {
            self.plate.stats_o = ease(self.plate.stats_o, 0.0, 0.3, dt);
            if self.plate.stats_o < 0.03 || self.plate.stats.is_none() {
                self.plate.stats = Some(shown);
                self.plate.tag = tag;
                self.plate.far = far;
            }
        } else {
            self.plate.stats_o = ease(self.plate.stats_o, 1.0, 0.25, dt);
        }
        let on = self.plate.art_on;
        if self.plate.art[on].0 != Some(shown) {
            self.plate.art_on ^= 1;
            self.plate.art[self.plate.art_on] = (Some(shown), 0.0);
        }
        let on = self.plate.art_on;
        self.plate.art[on].1 = (self.plate.art[on].1 + dt / 0.35).min(1.0);
        self.plate.art[on ^ 1].1 = (self.plate.art[on ^ 1].1 - dt / 0.35).max(0.0);
        self.drift = (self.drift + dt) % 5000.0;
        self.dt = dt;
        let _ = m;
    }

    /// The hub's radius and the diagram's radius and middle for `n` rows of settings (GUI pixels): the hub grows a
    /// little for each row, the diagram shrinks into its top and the rows take the band under it.
    pub fn hub_layout(&self, n: usize) -> (f32, f32, f32) {
        let m = &self.map;
        if n == 0 {
            let h = m.l(geo::BASE);
            return (h, h - m.l(10.0), 0.0);
        }
        let rh = self.row_h();
        let n = n as f32;
        let h = m.l(geo::BASE) + n * (m.l(16.0) + (rh - m.l(44.0)));
        let b1 = h * 0.68;
        let b0 = b1 - n * rh - m.l(4.0);
        let (top, bot) = (-h + m.l(10.0), b0 - m.l(4.0));
        (h, (bot - top) / 2.0, (top + bot) / 2.0)
    }
    /// The room the wheel has: from `TOP_ROOM` under the screen's top to `PLATE_ROOM` over the plate (GUI pixels).
    pub fn room(&self) -> (f32, f32) {
        let m = &self.map;
        let plate = match self.plate_y {
            Some((pm, y)) if pm == *m => y,
            // (before the plate is measured: as tall as it ever is)
            _ => m.bottom() - m.l(10.0) - m.l(130.0),
        };
        (m.top() + m.l(TOP_ROOM), plate - m.l(PLATE_ROOM))
    }
    /// How far the wheel reaches over and under its middle with a hub of radius `h` and the ring outside it at `z`: over
    /// it the class's name on the orbit, under it the orbit's outer line or LOADED on it.
    pub fn reach_of(&self, h: f32, z: f32) -> (f32, f32) {
        let m = &self.map;
        let rest = h + z * m.l(geo::GAP + geo::BW);
        let ring = rest + z * m.l(15.0) + m.l(0.5);
        let on_orbit = rest + z * m.l(13.0);
        let cls = on_orbit + LINE * m.size(geo::font::CLASS) / 2.0 + m.l(4.0);
        let loaded = on_orbit + LINE * m.size(geo::font::LOADED) / 2.0 + m.l(3.0);
        (ring.max(cls), ring.max(loaded))
    }
    /// The largest share of its design size the ring outside a hub of radius `h` can have and still fit the room.
    pub fn z_fit(&self, h: f32) -> f32 {
        let (top, bot) = self.room();
        let fits = |z: f32| {
            let (up, down) = self.reach_of(h, z);
            up + down <= bot - top
        };
        if fits(1.0) {
            return 1.0;
        }
        let (mut lo, mut hi) = (Z_LOW, 1.0);
        for _ in 0..16 {
            let mid = (lo + hi) / 2.0;
            if fits(mid) { lo = mid } else { hi = mid }
        }
        lo
    }
    /// The ring's share for the class shown (and the one leaving, and the loaded laser, whose settings the hub may show):
    /// what its laser with the most rows needs, so the blades keep their size whichever is pointed at.
    pub fn z_for(&self, c: &Ctx) -> f32 {
        let n = catalog::members_of(self.group).iter().chain(self.mem.iter()).chain([&c.loaded]).map(|&i| rows(i).len()).max().unwrap_or(0);
        self.z_fit(self.hub_layout(n).0)
    }
    /// The share the blades' icons and names are placed at: the class's, or the eased share while that is still
    /// smaller (a step of `1/32` at a time, so each placing is kept and reused).
    pub fn z_place(&self) -> f32 {
        let (_, _, z) = self.wheel();
        (self.z_to.min(z) * 32.0).floor().max(1.0) / 32.0
    }
    /// The wheel as it stands this frame: its middle and the ring's share. The share is the eased one, but never more
    /// than fits round the hub as it is now; the middle is the design's, moved only as far as it must be to keep the
    /// wheel in its room (between the two when it can't be).
    pub fn wheel(&self) -> (f32, f32, f32) {
        // (asked a dozen times a frame, each fitting the ring to its room: worked out once for what it goes by)
        let room = self.room();
        let key = (self.map, self.h.x.to_bits(), self.z.x.to_bits(), room.0.to_bits(), room.1.to_bits());
        if let Some((k, at)) = self.wheel_at.get()
            && k == key
        {
            return at;
        }
        let (cx, cy0) = self.map.centre();
        let h = self.h.x;
        let z = self.z.x.min(self.z_fit(h));
        let (up, down) = self.reach_of(h, z);
        let (top, bot) = room;
        let (lo, hi) = (top + up, bot - down);
        let cy = if lo <= hi { cy0.clamp(lo, hi) } else { (lo + hi) / 2.0 };
        self.wheel_at.set(Some((key, (cx, cy, z))));
        (cx, cy, z)
    }
    /// A settings row's height.
    pub fn row_h(&self) -> f32 {
        let m = &self.map;
        let (ls, bs) = (m.size(geo::font::ROW_LABEL), m.size(geo::font::ROW_BUTTON));
        m.l(44.0).max(geo::LINE * ls + m.l(3.0) + geo::LINE * bs + 2.0 * m.l(4.5) + 2.0 * m.l(2.0) + m.l(6.0))
    }
}

/// The least room over the wheel under the screen's top, and between the wheel and the plate (stage pixels); the
/// least share of its size the ring outside the hub is ever given.
pub const TOP_ROOM: f32 = 8.0;
/// How long the loaded marks take to cross from one blade to another on a load with the wheel open (seconds).
pub const LOAD_CROSS: f32 = 0.4;
pub const PLATE_ROOM: f32 = 8.0;
pub const Z_LOW: f32 = 0.6;

/// How long a blade must be pointed at before the band takes its settings; a blade crossed for less on the way into the
/// hub gives way to what was pointed at before (seconds).
pub const BRIEF: f32 = 0.15;
/// How far outside the blades the pointer still lights the nearest one, and a click there loads it (stage pixels).
pub const REACH: f32 = 40.0;
/// The least time between two turns of the class by a key or the scroll wheel (seconds): about as long as a turn's
/// blades take to go and the next class's to come.
pub const TURN_GAP: f32 = 0.28;
/// The strike line's strength from the loaded laser's blade while nothing is pointed at (a pointed blade's is 1).
pub const QUIET_LINE: f32 = 0.4;

/// A control as its motion is kept: the bar by itself, wherever it lies.
fn fx_key(h: Hit) -> Hit {
    match h {
        Hit::FlyBar(..) => Hit::FlyBar(0.0, 0.0),
        h => h,
    }
}
/// A colour 0xAARRGGBB between `a` and `b`.
pub fn mix(a: u32, b: u32, t: f32) -> u32 {
    let t = t.clamp(0.0, 1.0);
    let ch = |s: u32| {
        let (x, y) = (((a >> s) & 255) as f32, ((b >> s) & 255) as f32);
        ((x + (y - x) * t).round() as u32) << s
    };
    ch(24) | ch(16) | ch(8) | ch(0)
}

/// Blade j of n's middle bearing, degrees (the first at the top, then clockwise).
pub fn mid(j: usize, n: usize) -> f32 {
    -90.0 + j as f32 * 360.0 / n.max(1) as f32
}
/// A blade's half-angle, degrees.
pub fn half(n: usize) -> f32 {
    (180.0 / n.max(1) as f32 - 1.1).min(29.0)
}
/// A run's length as m:ss.
pub fn clock(s: f32) -> String {
    let s = s.round() as u32;
    format!("{}:{:02}", s / 60, s % 60)
}
