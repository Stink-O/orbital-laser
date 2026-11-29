//! The Uplink's measures: the design's 1280 x 720 stage mapped onto the game's GUI (`Map`), text sizes snapped to whole
//! screen pixels a font pixel, the pen that turns parts into the game's shapes (and keeps, for the layout audit, where
//! every label lies and what it must stay inside), and where a blade's icon and name sit.
use crate::sdk::ui;
use horizon_mod_sdk::ui::{Align, LabelStyle, Point, Rect, Sector, Shape, Stroke};
use std::collections::HashMap;
use std::f32::consts::TAU;

/// The stage's middle, and the wheel's middle on it.
pub const STAGE_W: f32 = 1280.0;
pub const STAGE_H: f32 = 720.0;
pub const WHEEL_Y: f32 = 308.0;
/// A blade's depth, the gap between the hub and the blades, and the hub's radius with no settings rows.
pub const BW: f32 = 92.0;
pub const GAP: f32 = 10.0;
pub const BASE: f32 = 134.0;
/// A label's height at size 1 (the game's font: 8 pixels a line).
pub const LINE: f32 = 8.0;

/// The design's stage on the game's GUI: `u` GUI pixels a stage pixel (the stage fitted whole), `scale` screen pixels a
/// GUI pixel. Coordinates are GUI pixels from the middle of the screen.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Map {
    pub w: f32,
    pub h: f32,
    pub scale: f32,
    pub u: f32,
}
impl Map {
    pub fn new(w: f32, h: f32, scale: f32) -> Map {
        let (w, h, scale) = (w.max(64.0), h.max(64.0), scale.max(0.25));
        Map { w, h, scale, u: (w / STAGE_W).min(h / STAGE_H) }
    }
    pub fn now() -> Map {
        let m = ui::metrics();
        Map::new(m.width, m.height, m.scale)
    }
    /// A length on the stage, in GUI pixels.
    pub fn l(&self, x: f32) -> f32 {
        x * self.u
    }
    /// A label's size for text whose font pixel is `f` stage pixels: the nearest whole number of screen pixels, at least
    /// one.
    pub fn size(&self, f: f32) -> f32 {
        (f * self.u * self.scale).round().max(1.0) / self.scale
    }
    /// The next size down, if there is one.
    pub fn smaller(&self, size: f32) -> Option<f32> {
        let k = (size * self.scale).round();
        (k > 1.0).then(|| (k - 1.0) / self.scale)
    }
    /// The wheel's middle.
    pub fn centre(&self) -> (f32, f32) {
        (0.0, (WHEEL_Y - STAGE_H / 2.0) * self.u)
    }
    pub fn top(&self) -> f32 {
        -self.h / 2.0
    }
    pub fn bottom(&self) -> f32 {
        self.h / 2.0
    }
    pub fn left(&self) -> f32 {
        -self.w / 2.0
    }
    pub fn right(&self) -> f32 {
        self.w / 2.0
    }
}

/// Text sizes, as the stage's font pixel of each kind of text (from the design's type sizes).
pub mod font {
    pub const BLADE: f32 = 1.5;
    pub const PLATE_NAME: f32 = 2.67;
    pub const PLATE_TAG: f32 = 1.45;
    pub const STAT_LABEL: f32 = 1.17;
    pub const STAT_VALUE: f32 = 1.6;
    pub const CLASS: f32 = 1.33;
    pub const RING: f32 = 1.17;
    pub const ROW_LABEL: f32 = 1.17;
    pub const ROW_BUTTON: f32 = 1.39;
    pub const ARROW: f32 = 1.33;
    pub const CORNER: f32 = 1.5;
    pub const LOADED: f32 = 1.17;
    pub const SHEET_TITLE: f32 = 3.33;
    pub const SHEET: f32 = 1.67;
    pub const CHIP: f32 = 1.9;
    pub const SAY: f32 = 1.6;
}

/// Widths of labels as drawn, asked of the game once each.
#[derive(Default)]
pub struct Fonts {
    widths: HashMap<u64, f32, std::hash::BuildHasherDefault<Hashed>>,
    map: Option<Map>,
}
/// A key that is already a hash, as it is.
#[derive(Default)]
pub struct Hashed(u64);
impl std::hash::Hasher for Hashed {
    fn finish(&self) -> u64 {
        self.0
    }
    fn write(&mut self, bytes: &[u8]) {
        for &b in bytes {
            self.0 = (self.0 ^ u64::from(b)).wrapping_mul(0x100_0000_01b3);
        }
    }
    fn write_u64(&mut self, n: u64) {
        self.0 = n;
    }
}
impl Fonts {
    pub fn width(&mut self, text: &str, size: f32) -> f32 {
        let mut h: u64 = 0xcbf2_9ce4_8422_2325 ^ u64::from(size.to_bits());
        for b in text.bytes() {
            h = (h ^ u64::from(b)).wrapping_mul(0x100_0000_01b3);
        }
        *self.widths.entry(h).or_insert_with(|| ui::text_width(text, size))
    }
    /// Forget the widths when the GUI's scale changes.
    pub fn at(&mut self, map: Map) {
        if self.map.is_none_or(|m| m.scale != map.scale) {
            self.widths.clear();
        }
        self.map = Some(map);
    }
}

/// What a label must stay inside.
#[derive(Clone, Copy, Debug)]
pub enum Back {
    Rect(Rect),
    Circle(f32, f32, f32),
    /// A blade: its centre, radii and bearings (radians, clockwise from +x).
    Wedge { cx: f32, cy: f32, r0: f32, r1: f32, a0: f32, a1: f32 },
}
impl Back {
    pub fn holds(&self, r: &Rect, slack: f32) -> bool {
        let corners = [(r.x, r.y), (r.x + r.w, r.y), (r.x, r.y + r.h), (r.x + r.w, r.y + r.h)];
        match *self {
            Back::Rect(b) => r.x >= b.x - slack && r.y >= b.y - slack && r.x + r.w <= b.x + b.w + slack && r.y + r.h <= b.y + b.h + slack,
            Back::Circle(cx, cy, rad) => corners.iter().all(|&(x, y)| (x - cx).hypot(y - cy) <= rad + slack),
            Back::Wedge { cx, cy, r0, r1, a0, a1 } => corners.iter().chain([(r.x + r.w / 2.0, r.y), (r.x + r.w / 2.0, r.y + r.h)].iter()).all(|&(x, y)| {
                let (dx, dy) = (x - cx, y - cy);
                let d = dx.hypot(dy);
                let a = dy.atan2(dx);
                let off = (a - (a0 + a1) / 2.0 + TAU * 1.5).rem_euclid(TAU) - TAU / 2.0;
                d >= r0 - slack && d <= r1 + slack && off.abs() <= (a1 - a0) / 2.0 + slack / d.max(1.0)
            }),
        }
    }
    pub fn overlaps(&self, r: &Rect, slack: f32) -> bool {
        match *self {
            Back::Rect(b) => !apart(&b, r, slack),
            Back::Circle(cx, cy, rad) => {
                let nx = cx.clamp(r.x, r.x + r.w);
                let ny = cy.clamp(r.y, r.y + r.h);
                (nx - cx).hypot(ny - cy) < rad - slack
            }
            Back::Wedge { .. } => false,
        }
    }
}
pub fn apart(a: &Rect, b: &Rect, slack: f32) -> bool {
    a.x + a.w <= b.x + slack || b.x + b.w <= a.x + slack || a.y + a.h <= b.y + slack || b.y + b.h <= a.y + slack
}

/// A label drawn: its text, its box, and the backing it must stay on.
#[derive(Clone, Debug)]
pub struct Lab {
    /// What it says (kept for the tests only: a copy of every label's words every frame is work for nothing).
    #[cfg(test)]
    pub text: String,
    pub rect: Rect,
    pub back: Back,
    /// What it belongs to (`Pen::owner`): a label may lie on its own group's solids, never on another's.
    pub owner: u8,
}

/// 0xAARRGGBB from an opacity and 0xRRGGBB.
pub fn argb(a: f32, rgb: u32) -> u32 {
    ((a.clamp(0.0, 1.0) * 255.0).round() as u32) << 24 | (rgb & 0xFF_FFFF)
}
/// An 0xAARRGGBB colour's opacity scaled.
pub fn fade(c: u32, k: f32) -> u32 {
    let a = ((c >> 24) as f32 * k.clamp(0.0, 1.0)).round() as u32;
    a << 24 | (c & 0xFF_FFFF)
}
pub fn pt(x: f32, y: f32) -> Point {
    Point { x, y }
}
pub fn rect(x: f32, y: f32, w: f32, h: f32) -> Rect {
    Rect { x, y, w, h }
}

/// What a part of the picture goes by, as one number: the part and every number its shapes are made from, mixed. Two
/// frames giving a part the same key give it the same shapes (`Pen::keep`).
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Key(u64);
impl Key {
    pub fn new(part: u32) -> Key {
        Key(0xcbf2_9ce4_8422_2325).u(part)
    }
    pub fn u(self, v: u32) -> Key {
        let s = (self.0 ^ u64::from(v)).wrapping_mul(0x9E37_79B9_7F4A_7C15);
        Key(s ^ (s >> 29))
    }
    pub fn f(self, v: f32) -> Key {
        self.u(v.to_bits())
    }
}

/// Turns the parts into shapes, and keeps where the labels went.
///
/// The shapes can be the last frame's list written over (`again`): each shape made takes the next place in it, and a
/// part whose key and place are what they were last frame is left standing where it is (`keep`), not made again, so
/// a wheel at rest makes only what moves. `finish` cuts the list to what this frame put in it.
pub struct Pen<'a> {
    /// The shapes: this frame's so far in `out[..at]`; past that, what is left of the last frame's.
    pub out: Vec<Shape>,
    at: usize,
    /// The last frame's kept parts (key, first shape, how many), and this frame's.
    old: Vec<(Key, u32, u32)>,
    kept: Vec<(Key, u32, u32)>,
    /// How many shapes were left standing this frame.
    pub stood: usize,
    pub labs: Vec<Lab>,
    /// Things a label must not lie under (but its own backing): the corner switches, the arrows, the plate, the hub.
    pub solids: Vec<(Back, u8)>,
    /// The blades as drawn, for the audit (none may lie under a solid).
    pub wedges: Vec<Back>,
    pub fonts: &'a mut Fonts,
    pub map: Map,
    /// The group the labels drawn now belong to.
    pub owner: u8,
}
impl<'a> Pen<'a> {
    pub fn new(fonts: &'a mut Fonts, map: Map) -> Self {
        fonts.at(map);
        Pen { out: Vec::new(), at: 0, old: Vec::new(), kept: Vec::new(), stood: 0, labs: Vec::new(), solids: Vec::new(), wedges: Vec::new(), fonts, map, owner: 0 }
    }
    /// Over the last frame's shapes, untouched since `finish` gave them, and its kept parts.
    pub fn again(&mut self, out: Vec<Shape>, old: Vec<(Key, u32, u32)>) {
        self.out = out;
        self.at = 0;
        self.old = old;
    }
    /// The next shape.
    pub fn put(&mut self, s: Shape) {
        if self.at < self.out.len() {
            self.out[self.at] = s;
        } else {
            self.out.push(s);
        }
        self.at += 1;
    }
    /// Whether the part keyed `key` stands here already, from the last frame, shape for shape: then it is left as it
    /// is and the pen moves past it. If not, its shapes are made, between `part` and `end`.
    pub fn keep(&mut self, key: Key) -> bool {
        let here = self.at as u32;
        let Some(&(_, _, n)) = self.old.iter().find(|e| e.0 == key && e.1 == here) else { return false };
        if self.at + n as usize > self.out.len() {
            return false;
        }
        self.at += n as usize;
        self.stood += n as usize;
        self.kept.push((key, here, n));
        true
    }
    /// Where a part's shapes start; and, once they are made, the part noted for the next frame's `keep`.
    pub fn part(&self) -> usize {
        self.at
    }
    pub fn end(&mut self, key: Key, from: usize) {
        self.kept.push((key, from as u32, (self.at - from) as u32));
    }
    /// The frame's shapes, its labels, solids and blades, and its kept parts.
    #[allow(clippy::type_complexity)]
    pub fn finish(mut self) -> (Vec<Shape>, Vec<Lab>, Vec<(Back, u8)>, Vec<Back>, Vec<(Key, u32, u32)>) {
        self.out.truncate(self.at);
        (self.out, self.labs, self.solids, self.wedges, self.kept)
    }
    pub fn width(&mut self, text: &str, size: f32) -> f32 {
        self.fonts.width(text, size)
    }
    /// A label: `x` the left, middle or right by `align`, `y` its top; kept for the audit unless all but invisible.
    pub fn label(&mut self, text: &str, x: f32, y: f32, size: f32, color: u32, align: Align, back: Back) {
        if color >> 24 < 6 || text.is_empty() || !(size > 0.0) || !x.is_finite() || !y.is_finite() {
            return;
        }
        let w = self.width(text, size);
        let left = match align {
            Align::Left => x,
            Align::Center => x - w / 2.0,
            Align::Right => x - w,
        };
        if color >> 24 >= 40 {
            self.labs.push(Lab {
                #[cfg(test)]
                text: text.to_string(),
                rect: rect(left, y, w, LINE * size),
                back,
                owner: self.owner,
            });
        }
        self.put(Shape::Label((text.to_string(), pt(x, y), LabelStyle { size, color, align, shadow: false })));
    }
    pub fn solid(&mut self, b: Back) {
        self.solids.push((b, self.owner));
    }
    pub fn sector(&mut self, cx: f32, cy: f32, inner: f32, outer: f32, start: f32, end: f32, inner_c: u32, outer_c: u32, stroke: Option<Stroke>) {
        let inner = inner.max(0.0);
        // (never a sector of no width or no angle, nor one the game can't draw)
        if (inner_c >> 24 == 0 && outer_c >> 24 == 0 && stroke.is_none()) || !(outer > inner + 1e-3) || !(end > start + 1e-4) || ![cx, cy, inner, outer, start, end].iter().all(|v| v.is_finite()) {
            return;
        }
        let stroke = stroke.and_then(clean);
        self.put(Shape::Sector((Sector { center: pt(cx, cy), inner, outer, start, end: end.min(start + TAU) }, inner_c, outer_c, stroke)));
    }
    /// A ring's line: radius `r`, `w` wide.
    pub fn ring(&mut self, cx: f32, cy: f32, r: f32, w: f32, c: u32) {
        if c >> 24 == 0 || r <= 0.0 {
            return;
        }
        self.sector(cx, cy, r - w / 2.0, r + w / 2.0, 0.0, TAU, c, c, None);
    }
    /// An arc's line from bearing `a0` to `a1`.
    pub fn arc(&mut self, cx: f32, cy: f32, r: f32, w: f32, a0: f32, a1: f32, c: u32) {
        if c >> 24 == 0 {
            return;
        }
        self.sector(cx, cy, r - w / 2.0, r + w / 2.0, a0, a1, c, c, None);
    }
    /// A dashed or solid circle as a line (dashes `on`/`off` GUI pixels; `on` 0 for solid).
    pub fn circle_line(&mut self, cx: f32, cy: f32, r: f32, w: f32, c: u32, on: f32, off: f32) {
        if c >> 24 == 0 || !(r > 0.5) {
            return;
        }
        let n = ((r * 0.6) as usize).clamp(24, 96);
        let round = unit_circle(n);
        let pts = round.iter().map(|&(c, s)| pt(cx + r * c, cy + r * s));
        self.dashed(pts.collect(), w, c, on, off, true);
    }
    pub fn line(&mut self, pts: Vec<Point>, w: f32, c: u32, closed: bool) {
        self.dashed(pts, w, c, 0.0, 0.0, closed);
    }
    /// A straight stroke from `a` to `b`, its stroke already cleaned (`clean`: none draws nothing): what `line` gives
    /// for two points, for the bearing ticks, seventy-two at a time with one stroke between them.
    pub fn tick(&mut self, a: (f32, f32), b: (f32, f32), st: Option<Stroke>) {
        let Some(st) = st else { return };
        if !(a.0.is_finite() && a.1.is_finite() && b.0.is_finite() && b.1.is_finite()) {
            return;
        }
        self.put(Shape::Line((vec![pt(a.0, a.1), pt(b.0, b.1)], st, false)));
    }
    pub fn dashed(&mut self, pts: Vec<Point>, w: f32, c: u32, on: f32, off: f32, closed: bool) {
        if c >> 24 == 0 || pts.len() < 2 || pts.len() > MAX_POINTS || !pts.iter().all(|p| p.x.is_finite() && p.y.is_finite()) {
            return;
        }
        let Some(st) = clean(Stroke { width: w, color: c, dash_on: on, dash_off: off }) else { return };
        self.put(Shape::Line((pts, st, closed)));
    }
    pub fn rounded(&mut self, r: Rect, radius: f32, fill: u32, stroke: Option<Stroke>) {
        let stroke = stroke.and_then(clean);
        if (fill >> 24 == 0 && stroke.is_none()) || !ok_rect(&r) || !(radius >= 0.0) {
            return;
        }
        self.put(Shape::Rounded((r, radius.min(r.w.min(r.h) / 2.0), fill, stroke)));
    }
    pub fn fan(&mut self, c: Point, rim: Vec<Point>, cc: u32, rc: u32) {
        if (cc >> 24 == 0 && rc >> 24 == 0) || rim.len() < 3 || rim.len() > MAX_POINTS || !rim.iter().chain([&c]).all(|p| p.x.is_finite() && p.y.is_finite()) {
            return;
        }
        self.put(Shape::Fan((c, rim, cc, rc)));
    }
    pub fn image(&mut self, name: String, r: Rect, tint: u32, radius: f32) {
        if tint >> 24 == 0 || !ok_rect(&r) || !(radius >= 0.0) {
            return;
        }
        self.put(Shape::Image((name, r, tint, radius)));
    }
}

thread_local! {
    /// `unit_circle`'s, once made.
    static ROUND: std::cell::RefCell<Vec<Option<std::rc::Rc<[(f32, f32)]>>>> = const { std::cell::RefCell::new(Vec::new()) };
}
/// A circle of radius 1 in `n` points (at most 128), from +x round towards +y: each one's cosine and sine, made once
/// for each `n` (a sine is a hundred instructions or so of the mod's own arithmetic; the wheel draws some six hundred
/// points of circles a frame).
pub fn unit_circle(n: usize) -> std::rc::Rc<[(f32, f32)]> {
    let n = n.clamp(1, 128);
    ROUND.with(|all| {
        let mut all = all.borrow_mut();
        if all.len() <= n {
            all.resize(n + 1, None);
        }
        all[n]
            .get_or_insert_with(|| {
                (0..n)
                    .map(|k| {
                        let a = k as f32 / n as f32 * TAU;
                        (a.cos(), a.sin())
                    })
                    .collect()
            })
            .clone()
    })
}

/// The most points a line or a fan is sent with.
pub const MAX_POINTS: usize = 512;
/// A rectangle the game can draw: finite, of some size.
pub fn ok_rect(r: &Rect) -> bool {
    [r.x, r.y, r.w, r.h].iter().all(|v| v.is_finite()) && r.w > 0.05 && r.h > 0.05
}
/// A stroke the game can draw: some width, finite, its dashes none or each at least a GUI pixel; none if it can't be.
pub fn clean(s: Stroke) -> Option<Stroke> {
    if !(s.width > 0.01 && s.width.is_finite() && s.dash_on.is_finite() && s.dash_off.is_finite()) || s.color >> 24 == 0 {
        return None;
    }
    let dashed = s.dash_on > 0.0 || s.dash_off > 0.0;
    Some(Stroke { dash_on: if dashed { s.dash_on.max(1.0) } else { 0.0 }, dash_off: if dashed { s.dash_off.max(1.0) } else { 0.0 }, ..s })
}
/// A thin hairline round a box (the panels' inner edge).
pub fn edge(w: f32, a: f32) -> Option<Stroke> {
    Some(Stroke { width: w, color: argb(a, 0xFFFFFF), dash_on: 0.0, dash_off: 0.0 })
}

// ---- where a blade's icon and name go ------------------------------------------------------------------------------

/// A blade's icon and name, placed: the icon's middle and the name's lines' tops (each centred on `nx`), relative to the
/// wheel's middle for a blade whose inner radius is `r0`; `size` the name's.
#[derive(Clone, Debug, PartialEq)]
pub struct Placed {
    pub ix: f32,
    pub iy: f32,
    pub nx: f32,
    pub ny: f32,
    pub lines: Vec<String>,
    pub size: f32,
    pub widths: Vec<f32>,
    /// The line under the name, if asked for (`place`'s `sub`): its top and size (centred on `nx`).
    pub sub: Option<(f32, f32)>,
}

/// The offsets tried round a blade's middle, nearest first (stage pixels: along the radius, across it).
#[cfg(test)]
fn offsets() -> Vec<(f32, f32)> {
    let mut v = Vec::new();
    for i in -14..=14 {
        for j in -24..=24 {
            v.push((i as f32 * 3.0, j as f32 * 4.0));
        }
    }
    v.sort_by(|a, b| (a.0 * a.0 + a.1 * a.1).total_cmp(&(b.0 * b.0 + b.1 * b.1)));
    v
}
#[cfg(test)]
thread_local! {
    static OFFSETS: Vec<(f32, f32)> = offsets();
}

/// The name's ways of being set: whole, or split at its best space (or as `breaks` says, for one long word).
pub fn name_lines(name: &str) -> Vec<Vec<String>> {
    let mut out = vec![vec![name.to_string()]];
    let words: Vec<&str> = name.split(' ').collect();
    let mut best: Option<(usize, Vec<String>)> = None;
    for k in 1..words.len() {
        let (a, b) = (words[..k].join(" "), words[k..].join(" "));
        let m = a.len().max(b.len());
        if best.as_ref().is_none_or(|(bm, _)| m < *bm) {
            best = Some((m, vec![a, b]));
        }
    }
    if let Some((_, l)) = best {
        out.push(l);
    }
    out
}
/// One long word broken in two, as a last resort.
fn hyphenated(name: &str) -> Option<Vec<String>> {
    const BREAKS: [(&str, usize); 4] = [("SUPERVOLCANO", 5), ("MOTHERSHIP", 6), ("CONVERGENCE", 6), ("EARTHQUAKE", 5)];
    BREAKS.iter().find(|b| b.0 == name).map(|&(n, cut)| vec![format!("{}-", &n[..cut]), n[cut..].to_string()])
}

/// Where a blade's icon (`isz` across) and name go: wholly inside the blade (`mid` its bearing, `half` its half-angle,
/// radii r0..r1), icon over name where they stack, one beside the other where it leans, as near its middle as fits; at a
/// smaller size if they don't fit at `size`. `sub`: a line under the name (its text and size, never larger than the
/// name's), placed with it, as wholly inside.
///
/// Of the offsets round the blade's middle (`OFF_R` by `OFF_T` of them each way, 3 by 4 stage pixels apart) it takes
/// the nearest at which everything fits, the earliest of those equally near (along the radius first, then across it),
/// for each way of setting the name and each of the three arrangements, and of those the cheapest. It does not try
/// them all: a row of offsets is first cut to where the blade's two edges and its outer and inner arcs can hold the
/// group at all (`Reach`, with `SLACK` to spare, so nothing that fits is ever left out), and only what is left is
/// tried, the nearest first. `place_slow` (the tests') tries every one; `place_is_the_slow_search` holds this to it.
#[allow(clippy::too_many_arguments)]
pub fn place(fonts: &mut Fonts, map: &Map, name: &str, mid: f32, half: f32, r0: f32, r1: f32, isz: f32, mut size: f32, sub: Option<(&str, f32)>) -> Placed {
    let m = map.l(2.5);
    let (ur, ut) = ((mid.cos(), mid.sin()), (-mid.sin(), mid.cos()));
    // the blade's two edges' inward normals
    let (e0, e1) = (mid - half, mid + half);
    let n0 = (-e0.sin(), e0.cos());
    let n1 = (e1.sin(), -e1.cos());
    let inside = |x: f32, y: f32| {
        let d2 = x * x + y * y;
        d2 >= (r0 + m) * (r0 + m) && d2 <= (r1 - m) * (r1 - m) && x * n0.0 + y * n0.1 >= m && x * n1.0 + y * n1.1 >= m
    };
    let rm = (r0 + r1) / 2.0;
    let (c0x, c0y) = (ur.0 * rm, ur.1 * rm);
    let gap = map.l(4.0);
    let mut sets = name_lines(name);
    sets.extend(hyphenated(name));
    // (the blade in its own frame, for `Reach`: along its middle and across it)
    let frame = Frame {
        ur: (f64::from(ur.0), f64::from(ur.1)),
        ut: (f64::from(ut.0), f64::from(ut.1)),
        sh: f64::from(half).sin(),
        ch: f64::from(half).cos(),
        rm: f64::from(rm),
        u: f64::from(map.u),
        m: f64::from(m),
        rin: f64::from(r0 + m),
        rout: f64::from(r1 - m),
    };
    loop {
        let lh = LINE * size + map.l(3.0);
        let mut best: Option<(f32, Placed)> = None;
        let sub_at = sub.map(|(t, s)| {
            let s = s.min(size);
            (fonts.width(t, s), s)
        });
        // (the sub line's gap over it and its height)
        let sub_h = sub_at.map_or(0.0, |(_, s)| map.l(2.0) + LINE * s);
        for (si, lines) in sets.iter().enumerate() {
            let widths: Vec<f32> = lines.iter().map(|l| fonts.width(l, size)).collect();
            let nw = widths.iter().cloned().fold(0.0, f32::max).max(sub_at.map_or(0.0, |s| s.0));
            let names_h = lines.len() as f32 * lh - map.l(3.0);
            let nh = names_h + sub_h;
            let hi = isz / 2.0;
            // (0 stacked, 1 the name right of the icon, 2 left of it)
            for kind in 0..3 {
                let pen = si as f32 * 6.0 + [0.0, 22.0, 22.0][kind];
                if best.as_ref().is_some_and(|b| b.0 <= pen) {
                    continue;
                }
                // everything at the offset (dr, dt), if it all lies inside the blade
                let at = |dr: f32, dt: f32| -> Option<Placed> {
                    let (gx, gy) = (c0x + ur.0 * map.l(dr) + ut.0 * map.l(dt), c0y + ur.1 * map.l(dr) + ut.1 * map.l(dt));
                    let (ix, iy, nx, ny) = match kind {
                        0 => {
                            let th = isz + gap + nh;
                            (gx, gy - th / 2.0 + hi, gx, gy - th / 2.0 + isz + gap)
                        }
                        1 => {
                            let tw = isz + gap + nw;
                            (gx - tw / 2.0 + hi, gy, gx - tw / 2.0 + isz + gap + nw / 2.0, gy - nh / 2.0)
                        }
                        _ => {
                            let tw = isz + gap + nw;
                            (gx + tw / 2.0 - hi, gy, gx - tw / 2.0 + nw / 2.0, gy - nh / 2.0)
                        }
                    };
                    let icon_ok = [(-1.0, -1.0), (1.0, -1.0), (-1.0, 1.0), (1.0, 1.0)].iter().all(|&(a, b)| inside(ix + a * hi, iy + b * hi));
                    let fits = |w: f32, y: f32, h: f32| {
                        let (w, y1) = (w / 2.0 + map.l(1.0), y + h);
                        inside(nx - w, y) && inside(nx + w, y) && inside(nx - w, y1) && inside(nx + w, y1) && inside(nx, y) && inside(nx, y1)
                    };
                    let name_ok = icon_ok && lines.iter().enumerate().all(|(k, _)| fits(widths[k], ny + k as f32 * lh, LINE * size));
                    let sub = sub_at.map(|(_, s)| (ny + names_h + map.l(2.0), s));
                    let sub_ok = match (sub_at, sub) {
                        (Some((w, s)), Some((y, _))) => fits(w, y, LINE * s),
                        _ => true,
                    };
                    (name_ok && sub_ok).then(|| Placed { ix, iy, nx, ny, lines: lines.clone(), size, widths: widths.clone(), sub })
                };
                // the group's points from its middle (as `at` lays them out), for how far it reaches
                let (icx, icy, nxo, nyo) = match kind {
                    0 => {
                        let th = isz + gap + nh;
                        (0.0, -th / 2.0 + hi, 0.0, -th / 2.0 + isz + gap)
                    }
                    1 => {
                        let tw = isz + gap + nw;
                        (-tw / 2.0 + hi, 0.0, -tw / 2.0 + isz + gap + nw / 2.0, -nh / 2.0)
                    }
                    _ => {
                        let tw = isz + gap + nw;
                        (tw / 2.0 - hi, 0.0, -tw / 2.0 + nw / 2.0, -nh / 2.0)
                    }
                };
                let mut reach = Reach::new(&frame);
                reach.rect(icx - hi, icy - hi, icx + hi, icy + hi, false);
                for (k, w) in widths.iter().enumerate() {
                    let (w, y) = (w / 2.0 + map.l(1.0), nyo + k as f32 * lh);
                    reach.rect(nxo - w, y, nxo + w, y + LINE * size, true);
                }
                if let Some((w, s)) = sub_at {
                    let (w, y) = (w / 2.0 + map.l(1.0), nyo + names_h + map.l(2.0));
                    reach.rect(nxo - w, y, nxo + w, y + LINE * s, true);
                }
                // (nothing dearer than the best so far is of use: only offsets nearer than that)
                let within = best.as_ref().map_or(f64::INFINITY, |b| f64::from(b.0 - pen) + SLACK);
                if let Some((dr, dt, p)) = reach.nearest(within, at) {
                    let cost = (dr * dr + dt * dt).sqrt() + pen;
                    if !best.as_ref().is_some_and(|b| b.0 <= cost) {
                        best = Some((cost, p));
                    }
                }
            }
        }
        if let Some((_, p)) = best {
            return p;
        }
        match map.smaller(size) {
            Some(s) => size = s,
            None => {
                let lines = vec![name.to_string()];
                let widths = vec![fonts.width(name, size)];
                return Placed { ix: c0x, iy: c0y - isz / 2.0, nx: c0x, ny: c0y + isz / 2.0, lines, size, widths, sub: None };
            }
        }
    }
}

/// The offsets tried round a blade's middle: `OFF_R` each way along the radius, 3 stage pixels apart, `OFF_T` each way
/// across it, 4 apart.
const OFF_R: i32 = 14;
const OFF_T: i32 = 24;
/// What `Reach` leaves to spare (GUI pixels): far more than the arithmetic of `place`'s own test can be off by, and far
/// less than an offset's step, so it never leaves out an offset at which the group fits and seldom keeps one in vain.
const SLACK: f64 = 0.02;

/// A blade in its own frame: the unit vectors along its middle and across it, its half-angle's sine and cosine, its
/// middle radius, GUI pixels a stage pixel, the margin, and the inner and outer arcs less the margin.
struct Frame {
    ur: (f64, f64),
    ut: (f64, f64),
    sh: f64,
    ch: f64,
    rm: f64,
    u: f64,
    m: f64,
    rin: f64,
    rout: f64,
}
/// How far a group of points (an icon's and a name's corners, from the group's middle) reaches towards each bound of
/// its blade: enough to say, for a row of offsets, which of them could hold it at all.
struct Reach<'a> {
    f: &'a Frame,
    /// The least of (along sin + across cos) and of (along sin - across cos) over the points: what the two edges bear on.
    h0: f64,
    h1: f64,
    /// The furthest out along the blade's middle.
    out: f64,
    /// The points furthest out, and furthest in, three ways each (straight, and leaning either way): (along, across).
    far: [(f64, f64); 3],
    near: [(f64, f64); 3],
    far_at: [f64; 3],
    near_at: [f64; 3],
}
/// The leanings the furthest points are picked by (their cosine and sine).
const LEAN: [(f64, f64); 3] = [(1.0, 0.0), (0.825_335_614_909_678_3, 0.564_642_473_395_035_4), (0.825_335_614_909_678_3, -0.564_642_473_395_035_4)];
impl<'a> Reach<'a> {
    fn new(f: &'a Frame) -> Self {
        Reach { f, h0: f64::INFINITY, h1: f64::INFINITY, out: f64::NEG_INFINITY, far: [(0.0, 0.0); 3], near: [(0.0, 0.0); 3], far_at: [f64::NEG_INFINITY; 3], near_at: [f64::INFINITY; 3] }
    }
    fn point(&mut self, x: f64, y: f64) {
        let f = self.f;
        let (a, b) = (x * f.ur.0 + y * f.ur.1, x * f.ut.0 + y * f.ut.1);
        self.h0 = self.h0.min(a * f.sh + b * f.ch);
        self.h1 = self.h1.min(a * f.sh - b * f.ch);
        self.out = self.out.max(a);
        for (k, (c, s)) in LEAN.iter().enumerate() {
            let v = a * c + b * s;
            if v > self.far_at[k] {
                (self.far_at[k], self.far[k]) = (v, (a, b));
            }
            if v < self.near_at[k] {
                (self.near_at[k], self.near[k]) = (v, (a, b));
            }
        }
    }
    /// A rectangle's corners (and, for a line of text, the middles of its top and foot, as `place` tests them).
    fn rect(&mut self, x0: f32, y0: f32, x1: f32, y1: f32, text: bool) {
        let (x0, y0, x1, y1) = (f64::from(x0), f64::from(y0), f64::from(x1), f64::from(y1));
        for (x, y) in [(x0, y0), (x1, y0), (x0, y1), (x1, y1)] {
            self.point(x, y);
        }
        if text {
            let xm = (x0 + x1) / 2.0;
            self.point(xm, y0);
            self.point(xm, y1);
        }
    }
    /// The nearest offset within `within` stage pixels at which `at` holds the group, the earliest of those equally
    /// near as the offsets are listed (along the radius first, then across): the offset and what `at` gave.
    fn nearest(&self, within: f64, mut at: impl FnMut(f32, f32) -> Option<Placed>) -> Option<(f32, f32, Placed)> {
        let f = self.f;
        // (as squares of whole stage pixels: 9 i^2 + 16 j^2)
        let mut lim = if within.is_finite() { (within.max(0.0) * within.max(0.0)).floor() as i64 } else { i64::MAX };
        let mut found: Option<(i64, i32, f32, f32, Placed)> = None;
        let mut tried = 0u64;
        'rows: for step in 0..=2 * OFF_R {
            // (rows nearest first: 0, -1, 1, -2, 2, ...)
            let i = if step == 0 {
                0
            } else if step % 2 == 1 {
                -((step + 1) / 2)
            } else {
                step / 2
            };
            let di = i64::from(9 * i * i);
            if di > lim {
                break 'rows;
            }
            // the group's middle along the blade at this row
            let x = f.rm + f.u * f64::from(3 * i);
            if x + self.out > f.rout + SLACK {
                continue;
            }
            // across it (GUI pixels): between the two edges
            let (mut lo, mut hi) = (f64::NEG_INFINITY, f64::INFINITY);
            if f.ch > 1e-6 {
                lo = (f.m - SLACK - self.h0 - x * f.sh) / f.ch;
                hi = (x * f.sh + self.h1 - f.m + SLACK) / f.ch;
            }
            // inside the outer arc
            for &(a, b) in &self.far {
                let q = (f.rout + SLACK) * (f.rout + SLACK) - (x + a) * (x + a);
                if q < 0.0 {
                    continue 'rows;
                }
                let r = q.sqrt();
                lo = lo.max(-r - b);
                hi = hi.min(r - b);
            }
            if lo > hi {
                continue;
            }
            // outside the inner arc: what it shuts out
            let mut shut = [(0.0f64, 0.0f64); 3];
            for (k, &(a, b)) in self.near.iter().enumerate() {
                let q = (f.rin - SLACK) * (f.rin - SLACK) - (x + a) * (x + a);
                if q > 0.0 {
                    let r = q.sqrt();
                    shut[k] = (-r - b, r - b);
                }
            }
            let step_t = 4.0 * f.u;
            let (j0, j1) = (((lo / step_t).ceil().max(f64::from(-OFF_T))) as i32, ((hi / step_t).floor().min(f64::from(OFF_T))) as i32);
            // (across, nearest first: 0, -1, 1, ...)
            for across in 0..=2 * OFF_T {
                let j = if across == 0 {
                    0
                } else if across % 2 == 1 {
                    -((across + 1) / 2)
                } else {
                    across / 2
                };
                let d2 = di + i64::from(16 * j * j);
                if d2 > lim {
                    break;
                }
                if j < j0 || j > j1 {
                    continue;
                }
                let t = step_t * f64::from(j);
                if shut.iter().any(|&(a, b)| t > a && t < b) {
                    continue;
                }
                let order = (i + OFF_R) * (2 * OFF_T + 1) + (j + OFF_T);
                if found.as_ref().is_some_and(|b| d2 == b.0 && order > b.1) {
                    continue;
                }
                let (dr, dt) = (i as f32 * 3.0, j as f32 * 4.0);
                tried += 1;
                if let Some(p) = at(dr, dt) {
                    found = Some((d2, order, dr, dt, p));
                    lim = d2;
                }
            }
        }
        crate::meter::spend(600 + 300 * tried);
        found.map(|(_, _, dr, dt, p)| (dr, dt, p))
    }
}

/// `place` as it was first written, trying every offset in turn: what `place` must answer, for the tests.
///
/// Where a blade's icon (`isz` across) and name go: wholly inside the blade (`mid` its bearing, `half` its half-angle,
/// radii r0..r1), icon over name where they stack, one beside the other where it leans, as near its middle as fits; at a
/// smaller size if they don't fit at `size`. `sub`: a line under the name (its text and size, never larger than the
/// name's), placed with it, as wholly inside.
#[cfg(test)]
#[allow(clippy::too_many_arguments)]
pub fn place_slow(fonts: &mut Fonts, map: &Map, name: &str, mid: f32, half: f32, r0: f32, r1: f32, isz: f32, mut size: f32, sub: Option<(&str, f32)>) -> Placed {
    let m = map.l(2.5);
    let (ur, ut) = ((mid.cos(), mid.sin()), (-mid.sin(), mid.cos()));
    // the blade's two edges' inward normals
    let (e0, e1) = (mid - half, mid + half);
    let n0 = (-e0.sin(), e0.cos());
    let n1 = (e1.sin(), -e1.cos());
    let inside = |x: f32, y: f32| {
        let d2 = x * x + y * y;
        d2 >= (r0 + m) * (r0 + m) && d2 <= (r1 - m) * (r1 - m) && x * n0.0 + y * n0.1 >= m && x * n1.0 + y * n1.1 >= m
    };
    let rm = (r0 + r1) / 2.0;
    let (c0x, c0y) = (ur.0 * rm, ur.1 * rm);
    let gap = map.l(4.0);
    let mut sets = name_lines(name);
    sets.extend(hyphenated(name));
    loop {
        let lh = LINE * size + map.l(3.0);
        let mut best: Option<(f32, Placed)> = None;
        let sub_at = sub.map(|(t, s)| {
            let s = s.min(size);
            (fonts.width(t, s), s)
        });
        // (the sub line's gap over it and its height)
        let sub_h = sub_at.map_or(0.0, |(_, s)| map.l(2.0) + LINE * s);
        for (si, lines) in sets.iter().enumerate() {
            let widths: Vec<f32> = lines.iter().map(|l| fonts.width(l, size)).collect();
            let nw = widths.iter().cloned().fold(0.0, f32::max).max(sub_at.map_or(0.0, |s| s.0));
            let names_h = lines.len() as f32 * lh - map.l(3.0);
            let nh = names_h + sub_h;
            let hi = isz / 2.0;
            // (0 stacked, 1 the name right of the icon, 2 left of it)
            for kind in 0..3 {
                let pen = si as f32 * 6.0 + [0.0, 22.0, 22.0][kind];
                if best.as_ref().is_some_and(|b| b.0 <= pen) {
                    continue;
                }
                let found = OFFSETS.with(|offs| {
                    offs.iter().find_map(|&(dr, dt)| {
                        let cost = (dr * dr + dt * dt).sqrt() + pen;
                        if best.as_ref().is_some_and(|b| b.0 <= cost) {
                            return Some(None);
                        }
                        let (gx, gy) = (c0x + ur.0 * map.l(dr) + ut.0 * map.l(dt), c0y + ur.1 * map.l(dr) + ut.1 * map.l(dt));
                        let (ix, iy, nx, ny) = match kind {
                            0 => {
                                let th = isz + gap + nh;
                                (gx, gy - th / 2.0 + hi, gx, gy - th / 2.0 + isz + gap)
                            }
                            1 => {
                                let tw = isz + gap + nw;
                                (gx - tw / 2.0 + hi, gy, gx - tw / 2.0 + isz + gap + nw / 2.0, gy - nh / 2.0)
                            }
                            _ => {
                                let tw = isz + gap + nw;
                                (gx + tw / 2.0 - hi, gy, gx - tw / 2.0 + nw / 2.0, gy - nh / 2.0)
                            }
                        };
                        let icon_ok = [(-1.0, -1.0), (1.0, -1.0), (-1.0, 1.0), (1.0, 1.0)].iter().all(|&(a, b)| inside(ix + a * hi, iy + b * hi));
                        let fits = |w: f32, y: f32, h: f32| {
                            let (w, y1) = (w / 2.0 + map.l(1.0), y + h);
                            inside(nx - w, y) && inside(nx + w, y) && inside(nx - w, y1) && inside(nx + w, y1) && inside(nx, y) && inside(nx, y1)
                        };
                        let name_ok = icon_ok && lines.iter().enumerate().all(|(k, _)| fits(widths[k], ny + k as f32 * lh, LINE * size));
                        let sub = sub_at.map(|(_, s)| (ny + names_h + map.l(2.0), s));
                        let sub_ok = match (sub_at, sub) {
                            (Some((w, s)), Some((y, _))) => fits(w, y, LINE * s),
                            _ => true,
                        };
                        (name_ok && sub_ok).then(|| Some((cost, Placed { ix, iy, nx, ny, lines: lines.clone(), size, widths: widths.clone(), sub })))
                    })
                });
                if let Some(Some(p)) = found {
                    best = Some(p);
                }
            }
        }
        if let Some((_, p)) = best {
            return p;
        }
        match map.smaller(size) {
            Some(s) => size = s,
            None => {
                let lines = vec![name.to_string()];
                let widths = vec![fonts.width(name, size)];
                return Placed { ix: c0x, iy: c0y - isz / 2.0, nx: c0x, ny: c0y + isz / 2.0, lines, size, widths, sub: None };
            }
        }
    }
}

/// The most lines `wrap` gives.
pub const WRAP_LINES: usize = 3;
/// A fixed text wrapped at its spaces at one size, on as few lines as `max_w` allows: its lines as pieces of the text
/// itself (no copies, so a part kept from one GUI to the next costs nothing) and how many. Never more than `WRAP_LINES`:
/// the last takes what is left.
pub fn wrap(fonts: &mut Fonts, text: &'static str, max_w: f32, size: f32) -> ([&'static str; WRAP_LINES], usize) {
    let mut lines = [""; WRAP_LINES];
    let mut n = 0;
    // (where the line being filled starts, and where it ends so far)
    let (mut from, mut to) = (0, 0);
    let mut at = 0;
    for w in text.split(' ') {
        let end = at + w.len();
        if to > from && n + 1 < WRAP_LINES && fonts.width(&text[from..end], size) > max_w {
            lines[n] = &text[from..to];
            n += 1;
            from = at;
        }
        to = end;
        at = end + 1;
    }
    if to > from {
        lines[n] = &text[from..to];
        n += 1;
    }
    (lines, n)
}

/// Text fitted to a width: the largest size from `size` down at which it fits on one line, else wrapped at its spaces
/// onto as few lines as fit at the smallest size.
pub fn fit(fonts: &mut Fonts, map: &Map, text: &str, max_w: f32, mut size: f32) -> (Vec<String>, f32) {
    loop {
        if fonts.width(text, size) <= max_w {
            return (vec![text.to_string()], size);
        }
        match map.smaller(size) {
            Some(s) => size = s,
            None => break,
        }
    }
    let mut lines: Vec<String> = Vec::new();
    for w in text.split(' ') {
        match lines.last_mut() {
            Some(l) if fonts.width(&format!("{l} {w}"), size) <= max_w => {
                l.push(' ');
                l.push_str(w);
            }
            _ => lines.push(w.to_string()),
        }
    }
    (lines, size)
}
