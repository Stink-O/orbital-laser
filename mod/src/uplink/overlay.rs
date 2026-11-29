//! Over the game while playing (`ui.overlay`): the loaded laser's mark over the hotbar while the designator is in
//! hand, the charge ring round the crosshair while it designates (with the countdown's words over the mark), and a
//! short line such as NO TARGET IN RANGE. Whether the next strike leaves the land as it is or not is said under the
//! mark's name, and while the designator charges under the countdown's words (the mark shown or not: that is the moment
//! the strike is made). Sent only when it changes or moves.
//!
//! While the loaded laser's pass is being built (the game builds it on a thread of its own, for up to most of a minute
//! the first time the graphics driver sees a big one) the same plate says so: the laser's icon drawn smaller inside a
//! ring in the charge ring's linework, an arc of it turning steadily (the wait's length is unknown: nothing fills up),
//! and LOADING under its name where the terrain line stands. It comes in only once the wait has lasted `MOMENT`, so a
//! load of a few frames never flashes, or at once when the designator is pressed (the answer to why nothing charges);
//! once shown it stays long enough to read, and it eases out as the pass is ready, the mark taking its place if the
//! mark shows. It shows whether or not the mark is switched on.
//!
//! When the player's view settings won't show the loaded laser's strike (`catalog::far_note`: it needs LOD Distance,
//! or is better with it or a higher render distance), the mark says so on its second line for `FAR_SECS` after that
//! laser is loaded, in the terrain line's place and then gives it back; and the countdown says it under its words
//! while the designator is held. Never for good, and nothing with settings that show the strike.
use super::geo::{Fonts, LINE, Lab, Map, Pen, argb, edge, font, rect};
use super::{draw::icon_of, ease, soft};
use crate::catalog::Far;
use crate::lasers::LASERS;
use horizon_mod_sdk::ui::{Align, Shape};
use std::f32::consts::TAU;

const INK: u32 = 0x090B0E;
/// The most dots the countdown's words end in (lib.rs: one more every fifth of a second of the charge).
pub const DOTS: usize = 4;
/// How dark the ring under the charge is.
const RING_UNDER: f32 = 0.5;
/// Seconds a laser's icon and name take to give way to another's on the plate.
const FACE: f32 = 0.26;
/// The terrain damage switch's words and colours, as the wheel's own switch says them.
const TERRAIN: &str = "TERRAIN DAMAGE";
const ON: u32 = 0x6FDC78;
const OFF: u32 = 0xF0625C;
fn state(terrain: bool) -> (&'static str, u32) {
    if terrain { ("ON", ON) } else { ("OFF", OFF) }
}
/// How far over the screen's foot the plate stands, GUI pixels: over the hotbar, the hearts and armour, and the held
/// item's name the game draws for two seconds after a switch (its text 59 over the foot in survival, its backdrop two
/// more), which the plate never sits on.
pub const FOOT: f32 = 64.0;
/// What the plate says under the laser's name while its pass is built.
pub const LOADING: &str = "LOADING";
/// A load shorter than this is never said (seconds): a pass the game holds, or one its driver has seen before.
pub const MOMENT: f32 = 0.35;
/// Once said, LOADING stays this long, so it reads and never blinks.
const LOAD_MIN: f32 = 0.8;
/// The ring's arc: the seconds a turn takes, and its share of the ring.
pub const TURN: f32 = 1.6;
pub const ARC: f32 = 0.26;
/// How much smaller the icon is drawn inside the ring.
const ICON_IN: f32 = 0.36;
/// How long the mark says what the player's view settings won't show of a laser newly loaded (seconds, once its
/// words are in), and how long the line takes to come and to go: the terrain line out and the plate to its width
/// in the first half, the words in the second.
pub const FAR_SECS: f32 = 4.0;
pub const FAR_EASE: f32 = 0.6;
/// The line's colour (the wheel's amber).
const AMBER: u32 = 0xE8B04A;

/// The loaded laser's pass being built: which laser, for how many seconds, and whether to say so at once (the designator
/// was pressed).
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Load {
    pub laser: usize,
    pub t: f32,
    pub now: bool,
}

/// The loading ring, in the charge ring's linework: a faint ring and an arc of it in `rgb`, turning steadily with
/// `now` (seconds). `o` its opacity.
pub fn ring_sign(p: &mut Pen, cx: f32, cy: f32, r: f32, w: f32, now: f32, rgb: u32, o: f32) {
    if o < 0.01 {
        return;
    }
    p.ring(cx, cy, r, w, argb(0.22 * o, 0xFFFFFF));
    let a = -TAU / 4.0 + TAU * (now / TURN).fract();
    p.arc(cx, cy, r, w, a, a + TAU * ARC, argb(o, rgb));
}

#[derive(Default)]
pub struct Overlay {
    now: f32,
    /// The designator's charge (0 to 1) as the ticks say and as drawn, while held; and what the countdown says.
    aim: Option<f32>,
    drawn: f32,
    words: Option<(String, u32)>,
    /// When the strike fired (the ring flies out and fades).
    fired: Option<f32>,
    /// A line said, its colour, and when.
    said: Option<(String, u32, f32)>,
    mark_o: f32,
    /// The charge's presence, eased: the terrain state moves from under the mark's name to under the countdown.
    aim_o: f32,
    /// LOADING's presence, eased; since when it shows; and the laser the plate shows now, the one it showed before
    /// (dissolving out) and when that changed.
    load_o: f32,
    load_since: Option<f32>,
    face: Option<usize>,
    face_old: Option<usize>,
    face_t: f32,
    /// What the player's view settings won't show of the loaded laser (`far`, set as the settings are read); the laser
    /// the mark named last and the seconds its line still has to show; the line's presence (0 to 1, `FAR_EASE`) and
    /// what it says while it shows.
    far: Option<Far>,
    far_for: Option<usize>,
    far_left: f32,
    far_o: f32,
    far_said: Option<Far>,
    /// The plate's width as drawn (it widens at once and narrows eased) and the last frame's seconds.
    plate_w: f32,
    dt: f32,
    fonts: Fonts,
    /// The labels the last paint drew (for the tests), and the plate's rectangle if it was drawn.
    pub labs: Vec<Lab>,
    pub plate: Option<horizon_mod_sdk::ui::Rect>,
    /// Whether the last overlay sent was empty, and whether it was still moving.
    sent_empty: bool,
    moving: bool,
    last: Option<(usize, bool, u32, bool, u32, u32, u32, u32)>,
}

impl Overlay {
    /// The designator held for `p` of its charge (none: let go), saying `words` in a colour.
    pub fn aim(&mut self, p: Option<f32>, words: Option<(String, u32)>) {
        if p.is_some() && self.aim.is_none() {
            self.drawn = 0.0;
            self.fired = None;
        }
        self.aim = p;
        self.words = words;
    }
    /// The line said last, while it shows.
    #[cfg(test)]
    pub fn said(&self) -> Option<&str> {
        self.said.as_ref().map(|s| s.0.as_str())
    }
    pub fn fired(&mut self) {
        self.aim = None;
        self.words = None;
        self.fired = Some(self.now);
    }
    pub fn say(&mut self, text: &str, rgb: u32) {
        self.said = Some((text.to_string(), rgb, self.now));
        self.fired = None;
    }
    /// What the player's view settings won't show of the loaded laser, if anything (`catalog::far_note`): the mark
    /// says it for a few seconds after the laser is loaded, the countdown while the designator is held.
    pub fn far(&mut self, far: Option<Far>) {
        self.far = far;
    }
    /// How much of the far terrain's line shows on the mark (0 to 1), and the seconds it still has.
    #[cfg(test)]
    pub fn far_o(&self) -> (f32, f32) {
        (self.far_o, self.far_left)
    }
    /// How much of LOADING shows (0 to 1).
    pub fn load_o(&self) -> f32 {
        self.load_o
    }
    /// A frame: the shapes to send, or none when nothing changed. `mark`: the loaded laser while its mark shows;
    /// `terrain`: whether terrain damage is on (said under the mark and the countdown); `load`: the loaded laser's
    /// pass being built, while that is to be said.
    pub fn frame(&mut self, dt: f32, mark: Option<usize>, terrain: bool, load: Option<Load>, map: Map) -> Option<Vec<Shape>> {
        let dt = dt.clamp(0.0, 0.25);
        self.now += dt;
        self.dt = dt;
        // LOADING: said once the wait has lasted a moment (or at once, asked for), kept while it lasts, and once said
        // for long enough to read
        let showing = self.load_o > 0.01;
        let want = match load {
            Some(l) => l.now || l.t >= MOMENT || showing,
            None => self.load_since.is_some_and(|t| self.now - t < LOAD_MIN),
        };
        if want && self.load_since.is_none() {
            self.load_since = Some(self.now);
        }
        let rate = if !want {
            0.07
        } else if load.is_some_and(|l| l.now) {
            0.35
        } else {
            0.14
        };
        self.load_o = ease(self.load_o, if want { 1.0 } else { 0.0 }, rate, dt);
        if !want && self.load_o < 0.01 {
            self.load_o = 0.0;
            self.load_since = None;
        }
        // the laser the plate shows: the one being loaded, or the mark's; a change dissolves over
        let present = self.mark_o.max(self.load_o);
        match load.filter(|_| want).map(|l| l.laser).or(mark) {
            Some(i) if self.face != Some(i) => {
                if present > 0.05 && self.face.is_some() {
                    self.face_old = self.face;
                    self.face_t = self.now;
                } else {
                    self.face_old = None;
                }
                self.face = Some(i);
            }
            // (nothing to show and nothing left of it: the charge ring is no laser's colour)
            None if present < 0.01 => self.face = None,
            _ => {}
        }
        if self.now - self.face_t >= FACE {
            self.face_old = None;
        }
        // what the settings won't show of the laser, on the mark: for `FAR_SECS` from when the mark first names a
        // laser, its clock running only while its words are in (not while LOADING has the line, nor while the
        // countdown says it instead); a change of what it says goes out first
        if let Some(i) = mark
            && self.far_for != Some(i)
        {
            self.far_for = Some(i);
            self.far_left = FAR_SECS;
        }
        if self.far_o <= 0.0 {
            self.far_said = self.far;
        }
        // (it starts as LOADING lets go of the line, so the terrain line never shows between the two; and on a mark
        // only now coming in the plate comes at the words' width, with no terrain line first)
        let far_on = self.far.is_some() && self.far_said == self.far && mark.is_some() && self.far_left > 0.0 && load.is_none();
        if far_on && self.mark_o < 0.05 {
            self.far_o = self.far_o.max(0.5);
        }
        self.far_o = (self.far_o + if far_on { dt } else { -dt } / FAR_EASE).clamp(0.0, 1.0);
        if far_on && self.far_o >= 1.0 && self.aim.is_none() {
            self.far_left = (self.far_left - dt).max(0.0);
        }
        self.mark_o = ease(self.mark_o, if mark.is_some() { 1.0 } else { 0.0 }, 0.2, dt);
        self.aim_o = ease(self.aim_o, if self.aim.is_some() { 1.0 } else { 0.0 }, 0.25, dt);
        if let Some(t) = self.aim {
            self.drawn = ease(self.drawn, t, 0.35, dt);
        }
        let ring_t = self.fired.map(|t| self.now - t).filter(|t| *t < 0.7);
        let say_t = self.said.as_ref().map(|s| self.now - s.2).filter(|t| *t < 2.3);
        if say_t.is_none() {
            self.said = None;
        }
        let far_key = self.far.map_or(0, |f| 1 + f as u32) + 4 * self.far_said.map_or(0, |f| 1 + f as u32);
        let key = (self.face.unwrap_or(usize::MAX), self.aim.is_some(), (self.mark_o * 100.0) as u32, terrain, (self.aim_o * 100.0) as u32, (self.load_o * 100.0) as u32, far_key, (self.far_o * 1000.0) as u32);
        // (LOADING's arc turns for as long as it shows)
        let moving = self.aim.is_some() || ring_t.is_some() || say_t.is_some() || (self.mark_o > 0.005 && self.mark_o < 0.995) || (self.aim_o > 0.005 && self.aim_o < 0.995) || self.load_o > 0.005 || self.face_old.is_some() || (self.far_o > 0.0 && self.far_o < 1.0);
        if !moving && !self.moving && self.last == Some(key) {
            return None;
        }
        self.moving = moving;
        self.last = Some(key);
        let shapes = self.paint(terrain, map, ring_t, say_t);
        if shapes.is_empty() && self.sent_empty {
            return None;
        }
        self.sent_empty = shapes.is_empty();
        Some(shapes)
    }
    fn paint(&mut self, terrain: bool, map: Map, ring_t: Option<f32>, say_t: Option<f32>) -> Vec<Shape> {
        let m = map;
        let mut fonts = std::mem::take(&mut self.fonts);
        let mut p = Pen::new(&mut fonts, m);
        p.out.reserve(24);
        let shown = self.face;
        // the plate over the hotbar: the loaded laser's icon and name, the mark; while its pass is built, LOADING
        let s = m.size(font::CHIP);
        let ts = m.size(font::STAT_LABEL);
        let (st, sc) = state(terrain);
        let gap = m.l(6.0);
        let mut top = m.bottom() - FOOT;
        let o = self.mark_o.max(self.load_o);
        self.plate = None;
        if let Some(i) = shown
            && o > 0.01
        {
            let lo = self.load_o;
            // (a laser taking another's place: the one before fades out, then it fades in, never one over the other)
            let k = ((self.now - self.face_t) / FACE).clamp(0.0, 1.0);
            let old = self.face_old.filter(|&j| j != i && k < 1.0);
            let isz = m.l(28.0).max(8.0);
            // (its name, and under it the terrain damage switch's words: quiet, giving way to the countdown's while it
            // charges, and to LOADING while its pass is built)
            let tw = p.width(LASERS[i].title, s).max(old.map_or(0.0, |j| p.width(LASERS[j].title, s)));
            let t1 = p.width(TERRAIN, ts);
            let tline = t1 + gap + p.width(st, ts);
            let (pl, pr, pv) = (m.l(8.0), m.l(14.0), m.l(6.0));
            let lg = m.l(3.0);
            let text_h = LINE * s + lg + LINE * ts;
            let h = isz.max(text_h) + 2.0 * pv;
            // (as wide as the widest it says, so it keeps its width as LOADING gives way to the terrain line; a longer
            // name widens it at once, a shorter one narrows it eased)
            let want_w = pl + isz + m.l(10.0) + tw.max(tline).max(p.width(LOADING, ts)) + pr;
            self.plate_w = if self.plate_w < want_w || o < 0.05 || (self.plate_w - want_w).abs() < 0.25 { want_w } else { ease(self.plate_w, want_w, 0.2, self.dt) };
            // (the far terrain's line is longer than a name: the plate eases out to it before its words come in, and
            // back once they have gone, so they are never off it and it never jumps)
            let fo = self.far_o;
            let far_w = self.far_said.map_or(0.0, |f| pl + isz + m.l(10.0) + p.width(f.label(), ts) + pr);
            let w = self.plate_w + (far_w - self.plate_w).max(0.0) * soft(2.0 * fo);
            let far_in = soft(2.0 * fo - 1.0);
            let b = rect(-w / 2.0, m.bottom() - FOOT - h, w, h);
            top = b.y;
            self.plate = Some(b);
            p.rounded(b, m.l(4.0), argb(0.88 * o, INK), edge(m.l(1.0), 0.08 * o));
            let (icx, icy) = (b.x + pl + isz / 2.0, b.y + h / 2.0);
            let (x, y) = (b.x + pl + isz + m.l(10.0), b.y + (h - text_h) / 2.0);
            // (the icon smaller inside the ring while it loads, its own size again once it has)
            let isd = isz * (1.0 - ICON_IN * lo);
            for (j, a) in [(old, soft(1.0 - 2.0 * k)), (Some(i), if old.is_some() { soft(2.0 * k - 1.0) } else { 1.0 })] {
                let Some(j) = j else { continue };
                let l = &LASERS[j];
                p.image(icon_of(j), rect(icx - isd / 2.0, icy - isd / 2.0, isd, isd), argb(a * o * (1.0 - 0.15 * lo), 0xFFFFFF), 0.0);
                p.label(l.title, x, y, s, argb(a * o, l.rgb), Align::Left, super::geo::Back::Rect(b));
            }
            let rw = m.l(2.0).max(1.0);
            // (the arc in the colour of the laser named: the one before until its name has gone)
            let named = old.filter(|_| k < 0.5).unwrap_or(i);
            ring_sign(&mut p, icx, icy, isz / 2.0 - rw / 2.0, rw, self.now, LASERS[named].rgb, lo);
            let y = y + LINE * s + lg;
            // (the terrain line out before LOADING is in, and back after it has gone: one line at a time)
            let to = self.mark_o * (1.0 - self.aim_o) * soft(1.0 - 2.0 * lo) * soft(1.0 - 2.0 * fo);
            if to > 0.01 {
                p.label(TERRAIN, x, y, ts, argb(0.8 * to, 0x9AA2B0), Align::Left, super::geo::Back::Rect(b));
                p.label(st, x + t1 + gap, y, ts, argb(to, sc), Align::Left, super::geo::Back::Rect(b));
            }
            let said = (lo + (soft(2.0 * lo - 1.0) - lo) * self.mark_o) * soft(1.0 - 2.0 * fo);
            if said > 0.01 {
                p.label(LOADING, x, y, ts, argb(said, 0xC9CED8), Align::Left, super::geo::Back::Rect(b));
            }
            // (what the settings won't show of it, in the terrain line's place for a few seconds)
            let fa = self.mark_o * (1.0 - self.aim_o) * far_in;
            if let Some(f) = self.far_said
                && fa > 0.01
            {
                p.label(f.label(), x, y, ts, argb(fa, AMBER), Align::Left, super::geo::Back::Rect(b));
            }
        }
        // the line over it: the countdown's words, or what was said
        let ss = m.size(font::SAY);
        let line = match (&self.words, &self.said, say_t) {
            (Some((t, c)), _, _) => Some((t.clone(), *c, 1.0)),
            (None, Some((t, c, _)), Some(st)) => Some((t.clone(), *c, soft((st / 0.15).min((2.3 - st) / 0.3)))),
            _ => None,
        };
        if let Some((t, c, o)) = line {
            // (the countdown's dots count up: its box is as wide as its most, the words set from its left, so they
            // stand still while the dots grow)
            let counting = self.words.is_some() && t.ends_with('.');
            let widest = if counting { format!("{}{}", t.trim_end_matches('.'), ".".repeat(DOTS)) } else { t.clone() };
            // (while it charges, under its words: whether the strike will leave the land as it is, at their size)
            let charging = self.words.is_some();
            let t1 = p.width(TERRAIN, ss);
            let tline = if charging { t1 + gap + p.width(st, ss) } else { 0.0 };
            // (and under that, quieter, what the player's view settings won't show of the strike, if anything)
            let far = self.far.filter(|_| charging);
            let tw = p.width(&widest, ss).max(p.width(&t, ss)).max(tline).max(far.map_or(0.0, |f| p.width(f.label(), ts)));
            let lg = m.l(4.0);
            let h = LINE * ss + m.l(12.0) + if charging { lg + LINE * ss } else { 0.0 } + if far.is_some() { lg + LINE * ts } else { 0.0 };
            let b = rect(-tw / 2.0 - m.l(12.0), top - m.l(8.0) - h, tw + m.l(24.0), h);
            p.rounded(b, m.l(4.0), argb(0.88 * o, INK), edge(m.l(1.0), 0.08 * o));
            if counting || charging {
                p.label(&t, -tw / 2.0, b.y + m.l(6.0), ss, argb(o, c), Align::Left, super::geo::Back::Rect(b));
            } else {
                p.label(&t, 0.0, b.y + m.l(6.0), ss, argb(o, c), Align::Center, super::geo::Back::Rect(b));
            }
            if charging {
                let y = b.y + m.l(6.0) + LINE * ss + lg;
                p.label(TERRAIN, -tw / 2.0, y, ss, argb(o, 0xE6E9EF), Align::Left, super::geo::Back::Rect(b));
                p.label(st, -tw / 2.0 + t1 + gap, y, ss, argb(o, sc), Align::Left, super::geo::Back::Rect(b));
                if let Some(f) = far {
                    p.label(f.label(), -tw / 2.0, y + LINE * ss + lg, ts, argb(o, AMBER), Align::Left, super::geo::Back::Rect(b));
                }
            }
        }
        // the charge ring round the crosshair, and its flight outward as it fires
        let r = m.l(32.0).max(10.0);
        let w = m.l(3.0).max(1.0);
        // (on a dark ring a little wider than itself: a pale laser's charge reads against a bright sky or snow too)
        let under = w + 2.0 * m.l(1.5).max(1.0);
        if self.aim.is_some() {
            let col = shown.map_or(0xFFFFFF, |i| LASERS[i].rgb);
            p.ring(0.0, 0.0, r, under, argb(RING_UNDER, INK));
            p.ring(0.0, 0.0, r, w, argb(0.22, 0xFFFFFF));
            let a = -TAU / 4.0;
            p.arc(0.0, 0.0, r, w, a, a + TAU * self.drawn.clamp(0.0, 1.0), argb(1.0, col));
        } else if let Some(t) = ring_t {
            let col = shown.map_or(0xFFFFFF, |i| LASERS[i].rgb);
            let k = 1.0 - (1.0 - t / 0.7).powi(3);
            p.ring(0.0, 0.0, r * (1.0 + 1.4 * k), under, argb(RING_UNDER * (1.0 - k), INK));
            p.ring(0.0, 0.0, r * (1.0 + 1.4 * k), w, argb(1.0 - k, col));
        }
        let Pen { out, labs, .. } = p;
        self.labs = labs;
        self.fonts = fonts;
        out
    }
}
