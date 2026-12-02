//! The Uplink drawn: the hub's target view and band, the blades, the orbit and the class, the arrows, the corner
//! switches, the plate and the settings page, as the game's shapes in GUI pixels from the middle of the screen.
use super::geo::{self, Back, Key, LINE, Pen, argb, edge, fade, font, pt, rect};
use super::{CLASSES, Ctx, Hit, Row, Uplink, at_extent, catalog, clock, diagram, half, mid, mix, rows, soft};
use crate::lasers::LASERS;
use horizon_mod_sdk::ui::{Align, Rect, Shape, Stroke};
use std::f32::consts::TAU;

/// The look's colours.
const INK: u32 = 0x090B0E;
const INK_A: f32 = 0.88;
const HOVER: u32 = 0xF028_2D36;
const DISC: u32 = 0x090C10;
const DARK: u32 = 0x030406;
const ON: u32 = 0x6FDC78;
const OFF: u32 = 0xF0625C;
const WARN: u32 = 0xE8B04A;
const SKY: u32 = 0x6FC8FF;
/// The gap over the plate's line about the player's view settings, stage pixels: a little more than between its rows of
/// facts, so it reads as the plate's foot and not as one of them.
pub const FAR_GAP: f32 = 10.0;
/// What a blade says of a laser never fired.
pub const UNFIRED: &str = "UNFIRED";

/// The game's name for a laser's icon as a picture, and for its key art (shipped as item textures, so the GUI atlas
/// has them: `orbital-laser-mod/assets/orbital/textures/item/`).
pub fn icon_name(key: &str) -> String {
    format!("orbital:item/{key}_icon")
}
pub fn art_name(key: &str) -> String {
    format!("orbital:item/uplink/{key}")
}
/// Laser `i`'s icon's and key art's names, said once (a copy each time one is drawn).
pub fn icon_of(i: usize) -> String {
    static NAMES: std::sync::OnceLock<Vec<String>> = std::sync::OnceLock::new();
    NAMES.get_or_init(|| LASERS.iter().map(|l| icon_name(l.key)).collect())[i].clone()
}
pub fn art_of(i: usize) -> String {
    static NAMES: std::sync::OnceLock<Vec<String>> = std::sync::OnceLock::new();
    NAMES.get_or_init(|| LASERS.iter().map(|l| art_name(l.key)).collect())[i].clone()
}
/// Icons as pictures (they fade with their blade); false draws them as items, which can't fade.
pub const ICON_PICTURES: bool = true;

fn polar(cx: f32, cy: f32, deg: f32, r: f32) -> (f32, f32) {
    let a = deg.to_radians();
    (cx + a.cos() * r, cy + a.sin() * r)
}
/// The 72 bearings the hub's and the orbit's ticks stand at, five degrees apart: each one's cosine and sine.
fn ticks() -> &'static [(f32, f32); 72] {
    static T: std::sync::OnceLock<[(f32, f32); 72]> = std::sync::OnceLock::new();
    T.get_or_init(|| {
        std::array::from_fn(|k| {
            let a = (k as f32 * 5.0).to_radians();
            (a.cos(), a.sin())
        })
    })
}
fn inside(r: &Rect, x: f32, y: f32) -> bool {
    x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h
}

impl Uplink {
    pub(super) fn paint(&mut self, c: &Ctx) -> Vec<Shape> {
        let m = self.map;
        let mut fonts = std::mem::take(&mut self.fonts);
        let mut hits: Vec<(Back, Hit)> = Vec::new();
        let hover = self.cursor.and_then(|(x, y)| self.hit(x, y));
        let cur = self.cursor;
        let mut p = Pen::new(&mut fonts, m);
        // (over the shapes of the last frame, if they were handed back: what stands still is not made again)
        match self.recycled.take() {
            Some(out) => p.again(out, std::mem::take(&mut self.kept)),
            None => {
                self.kept.clear();
                p.out.reserve(256);
            }
        }
        let cs = self.core_s;
        let wheel_o = self.core_o * (1.0 - self.sheet_o);
        let ui_o = self.ui_o * (1.0 - (self.sheet_o * 1.6).min(1.0));
        let shown = self.shown(c);
        let open = self.going().is_none() && !self.sheet;
        // ---- the plate under the wheel, first: the wheel keeps clear of where it stands this frame
        p.owner = 2;
        if ui_o > 0.01 {
            self.plate(&mut p, c, shown, ui_o, &mut hits, open);
        }
        crate::trace("paint: plate");
        let (cx, cy, z) = self.wheel();
        let hub = self.h.x * cs;
        let r0 = (self.h.x + z * m.l(geo::GAP)) * cs;
        let r1 = r0 + z * m.l(geo::BW) * cs;
        let dr = self.dr.x * cs;
        let (dx, dy) = (cx, cy + self.dy.x * cs);

        // ---- the band's rows laid out first (the pointed laser's own settings under the diagram): the strike line
        // gives way to them
        p.owner = 1;
        self.band_labs = (0, 0);
        let band = match self.hub_for {
            Some(f) if wheel_o > 0.01 => Some((f, self.band_rows(&mut p, c, f, dx, dy + dr + m.l(5.0), hub, hover))),
            _ => None,
        };
        crate::trace("paint: band rows");
        // the strike line, from the pointed blade's inner edge to the diagram's middle: under the view's labels, and
        // never across a row of settings
        let strike = (self.need_o > 0.01 && wheel_o > 0.01).then(|| {
            let from = polar(cx, cy, self.need_a, r0 - m.l(1.0));
            let keep = band.as_ref().map_or(Vec::new(), |(_, rows)| rows.iter().map(|r| r.keep).collect());
            Strike { from, o: self.need_o * wheel_o, keep }
        });
        // ---- the hub: its disc, rims and bearing ticks
        if wheel_o > 0.01 {
            p.sector(cx, cy + m.l(10.0), hub, hub + m.l(26.0), 0.0, TAU, argb(0.4 * wheel_o, 0), 0, None);
            p.sector(cx, cy, 0.0, hub, 0.0, TAU, argb(wheel_o, DISC), argb(wheel_o, DISC), None);
            p.sector(cx, cy, hub, hub + m.l(5.0), 0.0, TAU, argb(0.92 * wheel_o, DISC), argb(0.92 * wheel_o, DISC), None);
            p.ring(cx, cy, hub + m.l(0.5), m.l(1.0), argb(0.3 * wheel_o, 0xFFFFFF));
            p.ring(cx, cy, hub + m.l(5.5), m.l(1.0), argb(0.12 * wheel_o, 0xFFFFFF));
            let tick = geo::clean(Stroke { width: m.l(1.0), color: argb(0.3 * wheel_o, 0xFFFFFF), dash_on: 0.0, dash_off: 0.0 });
            let key = Key::new(1).f(cx).f(cy).f(hub).f(m.u).u(tick.map_or(0, |t| t.color));
            if !p.keep(key) {
                let from = p.part();
                for (k, &(c, s)) in ticks().iter().enumerate() {
                    let len = if k % 18 == 0 { 12.0 } else if k % 6 == 0 { 8.0 } else { 4.0 };
                    let (ra, rb) = (hub - m.l(3.0), hub - m.l(3.0 + len));
                    p.tick((cx + c * ra, cy + s * ra), (cx + c * rb, cy + s * rb), tick);
                }
                p.end(key, from);
            }
            p.solid(Back::Circle(cx, cy, hub + m.l(6.0)));
            crate::trace("paint: hub");
            self.diagram(&mut p, c, dx, dy, dr, wheel_o, strike.as_ref());
            crate::trace("paint: diagram");
        }
        // ---- the band
        if let Some((f, rows)) = &band {
            self.band(&mut p, c, *f, rows, dx, dy + dr + m.l(5.0), wheel_o, hover, &mut hits, open);
        }
        crate::trace("paint: band");
        // ---- the orbit, the blades, the class on the orbit, LOADED
        p.owner = 6;
        self.rim = None;
        self.on_orbit.clear();
        if wheel_o > 0.01 {
            self.rim = Some((cx, cy, r1 + z * m.l(15.0) + m.l(0.5)));
            let ro = r1 + z * m.l(11.0);
            p.ring(cx, cy, ro, m.l(1.0), argb(0.14 * wheel_o, 0xFFFFFF));
            let tick = geo::clean(Stroke { width: m.l(1.0), color: argb(0.3 * wheel_o, 0xFFFFFF), dash_on: 0.0, dash_off: 0.0 });
            let key = Key::new(2).f(cx).f(cy).f(ro).f(m.u).u(tick.map_or(0, |t| t.color));
            if !p.keep(key) {
                let from = p.part();
                for &(c, s) in ticks() {
                    let (ra, rb) = (ro - m.l(2.0), ro + m.l(2.0));
                    p.tick((cx + c * ra, cy + s * ra), (cx + c * rb, cy + s * rb), tick);
                }
                p.end(key, from);
            }
            p.ring(cx, cy, r1 + z * m.l(15.0), m.l(1.0), argb(0.14 * wheel_o, 0xFFFFFF));
        }
        crate::trace("paint: orbit");
        let n = self.mem.len();
        let hd = half(n);
        let blades = self.blades.clone();
        let zp = self.z_place();
        let mut loaded_at = Vec::new();
        for (j, b) in blades.iter().enumerate() {
            let o = b.o * wheel_o;
            if o < 0.01 {
                continue;
            }
            let l = &LASERS[b.i];
            let greyed = crate::unavailable(l.key).is_some();
            let mdeg = mid(j, n) + b.a;
            let (a0, a1) = ((mdeg - hd).to_radians(), (mdeg + hd).to_radians());
            let (b0r, b1r) = (r0 * b.s, r1 * b.s);
            let lit = b.hv > 0.5 && !greyed;
            let stroke = Stroke { width: m.l(1.0), color: if lit { argb(0.75 * o, l.rgb) } else { argb(0.16 * o, 0xFFFFFF) }, dash_on: 0.0, dash_off: 0.0 };
            p.sector(cx, cy, b0r, b1r, a0, a1, argb(0.9 * o, 0x0C0E13), argb(0.9 * o, 0x0C0E13), Some(stroke));
            let glow = if b.flash > 0.05 { argb(b.flash.min(1.0) * o, 0xFFFFFF) } else { argb(b.hv * 0.11 * o, if greyed { 0x8D95A3 } else { l.rgb }) };
            p.sector(cx, cy, b0r, b1r, a0, a1, glow, glow, None);
            let d = |x: f32| x.to_radians();
            p.arc(cx, cy, b1r - m.l(3.5), m.l(1.0), d(mdeg - hd + 0.8), d(mdeg + hd - 0.8), argb(0.2 * o, 0xFFFFFF));
            let lm = self.loaded_mark(b.i, c.loaded);
            // (its pass still being built: `Ctx::loading`)
            let lo = if b.i == c.loaded { self.load_o } else { 0.0 };
            if lm > 0.005 {
                // (crossing over on a load with the wheel open: the arc runs out from the blade's middle as it comes,
                // and draws in to it as it goes)
                let span = (hd - 2.0) * (0.25 + 0.75 * lm);
                let (ar, aw) = (b1r + z * m.l(7.0), m.l(2.0));
                p.arc(cx, cy, ar, aw, d(mdeg - span), d(mdeg + span), argb(o * lm * (1.0 - lo), l.rgb));
                if lo > 0.01 {
                    // (while it loads the arc is a faint track and a light runs along it one way, steadily, in at one
                    // end and out at the other: the charge ring's linework, and nothing that fills up)
                    p.arc(cx, cy, ar, aw, d(mdeg - span), d(mdeg + span), argb(0.22 * o * lm * lo, 0xFFFFFF));
                    let seg = 2.0 * span * super::overlay::ARC;
                    let mid = -span - seg / 2.0 + (2.0 * span + seg) * (self.now / super::overlay::TURN).fract();
                    let (a0, a1) = ((mid - seg / 2.0).max(-span), (mid + seg / 2.0).min(span));
                    if a1 > a0 {
                        p.arc(cx, cy, ar, aw, d(mdeg + a0), d(mdeg + a1), argb(o * lm * lo, l.rgb));
                    }
                }
            }
            if !greyed {
                p.arc(cx, cy, b0r + m.l(1.5), m.l(1.5), d(mdeg - hd + 0.5), d(mdeg + hd - 0.5), argb(b.hv * o, l.rgb));
            }
            if o > 0.5 {
                p.wedges.push(Back::Wedge { cx, cy, r0: b0r, r1: b1r, a0, a1 });
            }
            // its icon and name, where they fit
            let unfired = c.unfired(b.i);
            let pl = self.placed(&mut p, b.i, j, n, unfired, zp);
            let k = cs * b.s;
            // (placed in the blade the class's share gives, moved out to the middle of the blade as it stands: never
            // past its edges, the share now being as large or larger)
            let half_way = |z: f32| z * m.l(geo::GAP + geo::BW / 2.0);
            let grow = self.h.x - m.l(geo::BASE) + half_way(z) - half_way(zp);
            let (ur0, ur1) = (mid(j, n).to_radians().cos(), mid(j, n).to_radians().sin());
            let (ca, sa) = (b.a.to_radians().cos(), b.a.to_radians().sin());
            let at = |x: f32, y: f32| {
                let (x, y) = ((x + ur0 * grow) * k, (y + ur1 * grow) * k);
                (cx + x * ca - y * sa, cy + x * sa + y * ca)
            };
            let isz = m.l(48.0) * zp * k;
            let (ix, iy) = at(pl.ix, pl.iy);
            if ICON_PICTURES {
                p.image(icon_of(b.i), rect(ix - isz / 2.0, iy - isz / 2.0, isz, isz), argb(if greyed { 0.35 * o } else { o }, 0xFFFFFF), 0.0);
            } else if o > 0.6 {
                let sc = isz / 16.0;
                p.put(Shape::Basic(horizon_mod_sdk::ui::Draw::Item(("minecraft:paper".into(), l.icon_model.into(), pt(ix - isz / 2.0, iy - isz / 2.0), sc))));
            }
            let lh = LINE * pl.size + m.l(3.0);
            for (li, line) in pl.lines.iter().enumerate() {
                let (nx, ny) = at(pl.nx, pl.ny + li as f32 * lh);
                p.label(line, nx, ny, pl.size, argb(o, if greyed { 0x8D95A3 } else { 0xECEFF3 }), Align::Center, Back::Wedge { cx, cy, r0: b0r, r1: b1r, a0, a1 });
            }
            // (a laser never fired says so under its name, in its colour, placed with the name inside the blade)
            if unfired && let Some((sy, ss)) = pl.sub {
                let (sx, sy) = at(pl.nx, sy);
                p.label(UNFIRED, sx, sy, ss, argb(o, l.rgb), Align::Center, Back::Wedge { cx, cy, r0: b0r, r1: b1r, a0, a1 });
            }
            if lm > 0.005 {
                loaded_at.push((mdeg, b1r, o * lm, l.rgb, lo));
            }
        }
        crate::trace("paint: blades");
        // (where the class's name stands on the orbit, at the top: LOADED keeps clear of it)
        let cls_bk = self.cls_g.filter(|_| wheel_o > 0.01).map(|g| {
            let s = m.size(font::CLASS);
            let tw = p.width(CLASSES[g], s);
            let (lx, ly) = polar(cx, cy, -90.0 + self.cls_r, r1 + z * m.l(13.0));
            let th = LINE * s;
            rect(lx - tw / 2.0 - m.l(12.0), ly - th / 2.0 - m.l(4.0), tw + m.l(24.0), th + m.l(8.0))
        });
        // LOADED, a plate on the orbit at an end of the loaded blade's arc (further out if a name is in the way)
        for (mdeg, b1r, o, rgb, lo) in loaded_at {
            let s = m.size(font::LOADED);
            // (LOADING while its pass is built: the plate widens for the longer word, one word giving way to the other)
            let (w0, w1) = (p.width("LOADED", s), p.width(super::overlay::LOADING, s));
            let tw = w0 + (w1 - w0) * soft(lo);
            let (word, wo) = if lo > 0.5 { (super::overlay::LOADING, 2.0 * lo - 1.0) } else { ("LOADED", 1.0 - 2.0 * lo) };
            let th = LINE * s;
            // (its text runs straight: at the end of the arc where the orbit runs flatter, towards the top or the foot
            // of the wheel, never upright beside an arrow; further out if a name is in the way; and at the arc's other
            // end if the class's name on the orbit is, as the longer LOADING can be on the smallest GUI)
            let flat = |a: f32| a.to_radians().sin().abs();
            let mut found = None;
            for other in [false, true] {
                let mut out = 0.0;
                let (bk, lx, ly) = loop {
                    let ro = b1r + z * m.l(13.0) + out;
                    let sp = ((tw / 2.0 + m.l(10.0)) / ro).to_degrees();
                    let (cw, ccw) = (mdeg + hd - sp - 1.5, mdeg - hd + sp + 1.5);
                    let (lx, ly) = polar(cx, cy, if (flat(ccw) > flat(cw) + 0.05) != other { ccw } else { cw }, ro);
                    let bk = rect(lx - tw / 2.0 - m.l(6.0), ly - th / 2.0 - m.l(3.0), tw + m.l(12.0), th + m.l(6.0));
                    if out > m.l(40.0) || p.labs.iter().all(|l| geo::apart(&l.rect, &bk, 0.0)) {
                        break (bk, lx, ly);
                    }
                    out += m.l(2.0);
                };
                let clear = cls_bk.as_ref().is_none_or(|c| geo::apart(c, &bk, m.l(1.0)));
                if found.is_none() || clear {
                    found = Some((bk, lx, ly));
                }
                if clear {
                    break;
                }
            }
            // (neither end clear of the class's name, on the smallest GUI: along the orbit past the arc's end, as far
            // as it takes)
            if found.as_ref().is_some_and(|f: &(Rect, f32, f32)| cls_bk.as_ref().is_some_and(|c| !geo::apart(c, &f.0, m.l(1.0)))) {
                let ro = b1r + z * m.l(13.0);
                let sp = ((tw / 2.0 + m.l(10.0)) / ro).to_degrees();
                'along: for more in 1..=30 {
                    for end in [1.0, -1.0] {
                        let (lx, ly) = polar(cx, cy, mdeg + end * (hd - sp - 1.5 + more as f32), ro);
                        let bk = rect(lx - tw / 2.0 - m.l(6.0), ly - th / 2.0 - m.l(3.0), tw + m.l(12.0), th + m.l(6.0));
                        if cls_bk.as_ref().is_none_or(|c| geo::apart(c, &bk, m.l(1.0))) && p.labs.iter().all(|l| geo::apart(&l.rect, &bk, 0.0)) {
                            found = Some((bk, lx, ly));
                            break 'along;
                        }
                    }
                }
            }
            let Some((bk, lx, ly)) = found else { continue };
            p.owner = 7;
            self.on_orbit.push(bk);
            p.rounded(bk, m.l(3.0), argb(0.94 * o, DISC), Some(Stroke { width: m.l(1.0), color: argb(0.5 * o, rgb), dash_on: 0.0, dash_off: 0.0 }));
            p.label(word, lx, ly - th / 2.0, s, argb(o * wo, rgb), Align::Center, Back::Rect(bk));
        }
        // the class's name on the orbit, at the top
        if let Some(g) = self.cls_g
            && wheel_o > 0.01
        {
            let o = self.cls_o * wheel_o;
            let s = m.size(font::CLASS);
            let name = CLASSES[g];
            let tw = p.width(name, s);
            let (lx, ly) = polar(cx, cy, -90.0 + self.cls_r, r1 + z * m.l(13.0));
            let th = LINE * s;
            let bk = rect(lx - tw / 2.0 - m.l(12.0), ly - th / 2.0 - m.l(4.0), tw + m.l(24.0), th + m.l(8.0));
            p.owner = 7;
            self.on_orbit.push(bk);
            p.rounded(bk, m.l(3.0), argb(0.94 * o, DISC), edge(m.l(1.0), 0.14 * o));
            p.label(name, lx, ly - th / 2.0, s, argb(o, 0xC9CED8), Align::Center, Back::Rect(bk));
        }

        crate::trace("paint: on orbit");
        // ---- the arrows either side: the next class each way, named
        p.owner = 3;
        let ax = r1 + m.l(40.0);
        if ui_o > 0.01 {
            let s = m.size(font::ARROW);
            // (under the class's name, how many of its lasers have never been fired; room kept for it on both arrows
            // while any class has one, so they keep their size as the class turns)
            let us = m.size(font::LOADED);
            let any = (0..CLASSES.len()).any(|g| c.unfired_in(g) > 0);
            let extra = if any { LINE * us + m.l(3.0) } else { 0.0 };
            for dir in [-1i8, 1] {
                let g = (self.group as i32 + i32::from(dir)).rem_euclid(CLASSES.len() as i32) as usize;
                let name = CLASSES[g];
                let left = c.unfired_in(g);
                let count = (left > 0).then(|| format!("{left} {UNFIRED}"));
                let tw = p.width(name, s).max(count.as_ref().map_or(0.0, |t| p.width(t, us)));
                let w = m.l(78.0).max(tw + m.l(16.0));
                let h = m.l(80.0).max(m.l(12.0 + 11.0 + 8.0) + LINE * s + m.l(10.0) + extra);
                let x = if dir < 0 { cx - ax - w } else { cx + ax };
                let b = rect(x, cy - h / 2.0, w, h);
                let (hv, pr, _) = self.fx(Hit::Arrow(dir), hover, false);
                self.button(&mut p, b, hv, pr, ui_o);
                p.solid(Back::Rect(b));
                let (mx, my) = (x + w / 2.0, cy - m.l(9.0) - extra / 2.0);
                if let Some(t) = &count {
                    p.label(t, mx, my + m.l(13.0) + LINE * s + m.l(3.0), us, argb(0.8 * ui_o, 0x9AA2B0), Align::Center, Back::Rect(b));
                }
                let s6 = m.l(6.0) * f32::from(-dir);
                p.line(vec![pt(mx + s6 / 2.0 + m.l(1.0) * f32::from(dir), my - m.l(6.0)), pt(mx - s6 / 2.0, my), pt(mx + s6 / 2.0 + m.l(1.0) * f32::from(dir), my + m.l(6.0))], m.l(2.0), argb(ui_o, 0xFFFFFF), false);
                p.label(name, mx, my + m.l(6.0) + m.l(11.0) - m.l(4.0), s, argb(ui_o, 0xD3D8E0), Align::Center, Back::Rect(b));
                if open {
                    hits.push((Back::Rect(b), Hit::Arrow(dir)));
                }
            }
        }

        crate::trace("paint: arrows");
        // ---- the corner switches: terrain damage, settings; stop strike while one is under way
        p.owner = 4;
        let s = m.size(font::CORNER);
        let (padx, pady) = (m.l(14.0), m.l(8.0));
        let bh = LINE * s + 2.0 * pady;
        let top = m.top() + m.l(26.0);
        // (where the terrain switch ends, drawn or not: the stop switch sits after it)
        let mut terrain_right = {
            let state = if c.terrain { "ON" } else { "OFF" };
            m.left() + m.l(40.0) + p.width("TERRAIN DAMAGE", s) + m.l(8.0) + p.width(state, s) + 2.0 * padx
        };
        if ui_o > 0.01 {
            let state = if c.terrain { "ON" } else { "OFF" };
            let (w1, w2) = (p.width("TERRAIN DAMAGE", s), p.width(state, s));
            let b = rect(m.left() + m.l(40.0), top, w1 + m.l(8.0) + w2 + 2.0 * padx, bh);
            let (hv, pr, on) = self.fx(Hit::Terrain, hover, c.terrain);
            self.button(&mut p, b, hv, pr, ui_o);
            p.solid(Back::Rect(b));
            p.label("TERRAIN DAMAGE", b.x + padx, b.y + pady, s, argb(ui_o, 0xE6E9EF), Align::Left, Back::Rect(b));
            p.label(state, b.x + padx + w1 + m.l(8.0), b.y + pady, s, fade(mix(0xFF00_0000 | OFF, 0xFF00_0000 | ON, on), ui_o), Align::Left, Back::Rect(b));
            terrain_right = b.x + b.w;
            if open {
                hits.push((Back::Rect(b), Hit::Terrain));
            }
            let w = p.width("SETTINGS", s);
            let b = rect(m.right() - m.l(40.0) - w - 2.0 * padx, top, w + 2.0 * padx, bh);
            let (hv, pr, _) = self.fx(Hit::Settings, hover, false);
            self.button(&mut p, b, hv, pr, ui_o);
            p.solid(Back::Rect(b));
            p.label("SETTINGS", b.x + padx, b.y + pady, s, argb(ui_o, 0xE6E9EF), Align::Left, Back::Rect(b));
            if open {
                hits.push((Back::Rect(b), Hit::Settings));
            }
        }
        let stop_o = self.ui_o;
        if c.striking && stop_o > 0.01 {
            let w = p.width("STOP STRIKE", s);
            // (sliding into the terrain switch's place once that has gone)
            let x = terrain_right + m.l(16.0) + (m.left() + m.l(40.0) - terrain_right - m.l(16.0)) * soft((self.sheet_o - 0.64) / 0.36);
            let b = rect(x, top, w + 2.0 * padx, bh);
            let (hv, pr, _) = self.fx(Hit::Stop, hover, false);
            p.rounded(b, m.l(4.0), argb(stop_o, mix(mix(0xFF7A1E1E, 0xFFA02828, hv), 0xFFC84040, pr) & 0xFF_FFFF), None);
            p.solid(Back::Rect(b));
            p.label("STOP STRIKE", b.x + padx, b.y + pady, s, argb(stop_o, 0xFFFFFF), Align::Left, Back::Rect(b));
            if self.going().is_none() {
                hits.push((Back::Rect(b), Hit::Stop));
            }
        }

        crate::trace("paint: corners");
        // ---- the settings page
        if self.sheet_o > 0.01 {
            p.owner = 5;
            self.sheet_page(&mut p, c, hover, cur, &mut hits);
        }
        crate::trace("paint: page");
        self.stood = p.stood;
        let (out, labs, solids, wedges, kept) = p.finish();
        self.kept = kept;
        self.labs = labs;
        self.solids = solids;
        self.wedges = wedges;
        self.hits = hits;
        self.fonts = fonts;
        out
    }

    /// A blade's icon and name placed in the blade a hub of the design's size gives with the ring at `zp`.
    fn placed(&mut self, p: &mut Pen, i: usize, j: usize, n: usize, unfired: bool, zp: f32) -> std::rc::Rc<geo::Placed> {
        let key = (i, n, unfired, zp.to_bits());
        if let Some(pl) = self.places.get(&key) {
            return pl.clone();
        }
        let m = self.map;
        let r0 = m.l(geo::BASE) + zp * m.l(geo::GAP);
        let sub = unfired.then(|| (UNFIRED, m.size(font::LOADED)));
        let pl = std::rc::Rc::new(geo::place(p.fonts, &m, LASERS[i].title, mid(j, n).to_radians(), half(n).to_radians(), r0, r0 + zp * m.l(geo::BW), zp * m.l(48.0), m.size(font::BLADE), sub));
        self.places.insert(key, pl.clone());
        pl
    }

    /// The target view: what the laser shown does to the land, to scale.
    fn diagram(&mut self, p: &mut Pen, c: &Ctx, dx: f32, dy: f32, dr: f32, o: f32, strike: Option<&Strike>) {
        let m = self.map;
        let colour = self.colour;
        let circ = Back::Circle(dx, dy, dr);
        // the view's reach as eased: every radius by it
        let e = self.ext.x.exp();
        let sc = |blocks: f32| diagram::scale_in(blocks, e);
        // the survey grid, drifting
        let step = m.l(16.0);
        let (tx, ty) = ((self.drift * 1.28) % 64.0, (self.drift * 0.72) % 64.0);
        for axis in 0..2 {
            let off = m.l(if axis == 0 { tx } else { ty });
            for i in -20i32..=20 {
                let d = i as f32 * step + off - m.l(32.0);
                if d.abs() >= dr - 0.5 {
                    continue;
                }
                let hlen = (dr * dr - d * d).sqrt();
                let major = i.rem_euclid(4) == 0;
                let col = argb(if major { 0.085 } else { 0.045 } * o, 0xFFFFFF);
                let pts = if axis == 0 { vec![pt(dx + d, dy - hlen), pt(dx + d, dy + hlen)] } else { vec![pt(dx - hlen, dy + d), pt(dx + hlen, dy + d)] };
                p.line(pts, m.l(1.0), col, false);
            }
        }
        p.sector(dx, dy, dr * 0.55, dr, 0.0, TAU, 0, argb(0.55 * o, 0), None);
        crate::trace("diagram: grid");
        // the labelled rings, the reach, the flattened land
        let marks = self.marks.clone();
        // (one part, by everything it is made from: left standing while none of it moves)
        let mut key = Key::new(3).f(dx).f(dy).f(dr).f(o).f(e).f(m.u).u(colour).f(self.reach.x).f(self.fl.x);
        for &(mk, mo) in &marks {
            key = key.f(mk).f(mo);
        }
        for q in self.xs {
            key = key.u(q.0.map_or(u32::MAX, |i| i as u32)).f(q.1).f(q.2);
        }
        if !p.keep(key) {
            let from = p.part();
            for &(mk, mo) in &marks {
                let r = dr * sc(mk);
                if r < dr - m.l(1.0) {
                    p.circle_line(dx, dy, r, m.l(1.0), argb(0.2 * o * mo, 0xFFFFFF), m.l(2.0), m.l(3.0));
                }
            }
            let rr = dr * sc(self.reach.x).min(1.0);
            if self.reach.x > self.fl.x + 2.0 && rr > m.l(2.0) {
                p.circle_line(dx, dy, rr, m.l(1.0), argb(0.16 * o, 0xFFFFFF), m.l(1.0), m.l(3.0));
            }
            let rf = dr * sc(self.fl.x).min(1.0);
            if rf > m.l(1.0) {
                p.sector(dx, dy, 0.0, rf, 0.0, TAU, argb(0.075 * o, colour), argb(0.075 * o, colour), None);
                p.ring(dx, dy, rf, m.l(1.2), argb(o, colour));
            }
            for q in self.xs {
                if let (Some(i), xo) = (q.0, q.1 * o)
                    && xo > 0.01
                    && let Some(pr) = self.proj.get(&i)
                {
                    let f = at_extent(pr.ext, e);
                    for &(a, b) in &pr.bands {
                        p.sector(dx, dy, dr * (a * f).min(1.0) * q.2, dr * (b * f).min(1.0) * q.2, 0.0, TAU, argb(0.16 * xo, LASERS[i].rgb), argb(0.16 * xo, LASERS[i].rgb), None);
                    }
                }
            }
            p.end(key, from);
        }
        crate::trace("diagram: rings");
        // the crater, its rim tweened point by point
        let mut key = Key::new(4).f(dx).f(dy).f(dr).f(o).f(e).f(m.u).u(colour);
        for s in &self.cr {
            key = key.f(s.x);
        }
        if !p.keep(key) {
            let from = p.part();
            let round = geo::unit_circle(diagram::RIM);
            let rim: Vec<(f32, f32)> = (0..diagram::RIM)
                .map(|k| {
                    let r = sc(self.cr[k].x).min(1.0);
                    (round[k].0 * r, round[k].1 * r)
                })
                .collect();
            if rim.iter().any(|q| q.0.hypot(q.1) * dr > m.l(1.0)) {
                let pts: Vec<_> = rim.iter().map(|q| pt(dx + q.0 * dr, dy + q.1 * dr)).collect();
                p.fan(pt(dx, dy), pts.clone(), argb(o, DARK), argb(o, DARK));
                p.line(pts, m.l(1.4), argb(o, colour), true);
                for k in [0.62f32, 0.26] {
                    let pts: Vec<_> = (0..diagram::RIM)
                        .step_by(2)
                        .map(|i| {
                            let r = sc(self.cr[i].x * k).min(1.0) * dr;
                            pt(dx + round[i].0 * r, dy + round[i].1 * r)
                        })
                        .collect();
                    p.line(pts, m.l(1.0), argb(0.11 * o, 0xFFFFFF), true);
                }
            }
            p.end(key, from);
        }
        crate::trace("diagram: rim");
        // what else it leaves, crossfading as the laser changes
        let mut words = Vec::new();
        // (a Region's outlines, on the screen, with their colour: drawn after the labels, which they stop short of)
        let mut outlines: Vec<(Vec<(f32, f32)>, u32)> = Vec::new();
        for q in self.xs {
            let (Some(i), xo, k) = (q.0, q.1 * o, q.2) else { continue };
            if xo < 0.01 {
                continue;
            }
            let Some(pr) = self.proj.get(&i) else { continue };
            let lc = LASERS[i].rgb;
            // (projected for its own reach: brought to the view's, kept inside it while a bigger one shrinks away)
            let f = at_extent(pr.ext, e);
            let at = |v: &(f32, f32)| {
                let (x, y) = (v.0 * f, v.1 * f);
                // (kept inside the view: only a point at its rim or past it has its distance worked out)
                let (x, y) = if x * x + y * y > 0.99 {
                    let d = x.hypot(y);
                    if d > 1.0 { (x / d, y / d) } else { (x, y) }
                } else {
                    (x, y)
                };
                pt(dx + x * dr * k, dy + y * dr * k)
            };
            for (_, outline) in &pr.regions {
                for l in outline {
                    outlines.push((l.iter().map(at).map(|q| (q.x, q.y)).collect(), argb(xo, lc)));
                }
            }
            let key = Key::new(5).u(i as u32).f(f).f(dx).f(dy).f(dr).f(k).f(xo).f(m.u);
            if !p.keep(key) {
                let from = p.part();
                for f in &pr.fills {
                    let pts: Vec<_> = f.iter().map(at).collect();
                    let n = f.len().max(1) as f32;
                    let (sx, sy) = f.iter().fold((0.0, 0.0), |a, v| (a.0 + v.0, a.1 + v.1));
                    p.fan(at(&(sx / n, sy / n)), pts.clone(), argb(xo, DARK), argb(xo, DARK));
                    p.line(pts, m.l(1.2), argb(xo, lc), true);
                }
                for (parts, _) in &pr.regions {
                    for f in parts {
                        let n = f.len().max(1) as f32;
                        let (sx, sy) = f.iter().fold((0.0, 0.0), |a, v| (a.0 + v.0, a.1 + v.1));
                        p.fan(at(&(sx / n, sy / n)), f.iter().map(at).collect(), argb(xo, DARK), argb(xo, DARK));
                    }
                }
                for (l, closed) in &pr.lines {
                    p.line(l.iter().map(at).collect(), m.l(1.0), argb(0.8 * xo, lc), *closed);
                }
                for (l, dashed) in &pr.rings {
                    if *dashed {
                        p.dashed(l.iter().map(at).collect(), m.l(1.0), argb(0.8 * xo, lc), m.l(3.0), m.l(3.0), false);
                    } else {
                        p.line(l.iter().map(at).collect(), m.l(1.0), argb(0.8 * xo, lc), false);
                    }
                }
                if pr.shaft {
                    p.sector(dx, dy, 0.0, (dr * 0.019).max(m.l(1.5)), 0.0, TAU, argb(xo, lc), argb(xo, lc), None);
                }
                p.end(key, from);
            }
            for (w, word) in &pr.words {
                words.push((at(w), *word, xo));
            }
        }
        crate::trace("diagram: extras");
        // the target's cross, the rims
        let t5 = m.l(5.0);
        p.line(vec![pt(dx - t5, dy), pt(dx + t5, dy)], m.l(1.0), argb(0.75 * o, 0xFFFFFF), false);
        p.line(vec![pt(dx, dy - t5), pt(dx, dy + t5)], m.l(1.0), argb(0.75 * o, 0xFFFFFF), false);
        p.ring(dx, dy, dr, m.l(1.0), argb(0.28 * o, 0xFFFFFF));
        p.ring(dx, dy, dr + m.l(3.5), m.l(1.0), argb(0.09 * o, 0xFFFFFF));
        // the strike line: every label of the view lies over it on its own backing, and it stops for the band's rows
        self.strike_segs.clear();
        if let Some(st) = strike {
            for (a, b) in cut(st.from, (dx, dy), &st.keep, m.l(3.0)) {
                p.line(vec![pt(a.0, a.1), pt(b.0, b.1)], m.l(1.0), argb(0.85 * st.o, colour), false);
                self.strike_segs.push((a, b));
            }
            p.sector(dx, dy, 0.0, m.l(2.5), 0.0, TAU, argb(st.o, colour), argb(st.o, colour), None);
        }
        // the labels, each on a backing of the disc's own dark
        let s = m.size(font::RING);
        let th = LINE * s;
        let mut taken: Vec<Rect> = Vec::new();
        let mut backed = |p: &mut Pen, text: &str, x: f32, y: f32, col: u32, align: Align| -> bool {
            let w = p.width(text, s);
            let left = match align {
                Align::Left => x,
                Align::Center => x - w / 2.0,
                Align::Right => x - w,
            };
            let bk = rect(left - m.l(2.0), y - m.l(2.0), w + m.l(4.0), th + m.l(4.0));
            if taken.iter().any(|t| !geo::apart(t, &bk, 0.0)) || !circ.holds(&bk, 0.0) {
                return false;
            }
            taken.push(bk);
            p.rounded(bk, m.l(2.0), argb(o.min(1.0) * 0.96, DISC), None);
            p.label(text, x, y, s, col, align, circ);
            true
        };
        // where you stand
        let yd = (dr * sc(self.you.x)).min(dr - m.l(8.0));
        p.sector(dx, dy + yd, 0.0, m.l(3.5) + m.l(2.0), 0.0, TAU, argb(o, DISC), argb(o, DISC), None);
        p.sector(dx, dy + yd, 0.0, m.l(3.5), 0.0, TAU, argb(o, 0xFFFFFF), argb(o, 0xFFFFFF), None);
        let yt = if self.you.x > e * 1.36 { format!("YOU {}", (self.you.x / 10.0).round() as i32 * 10) } else { "YOU".to_string() };
        if !backed(p, &yt, dx + m.l(8.0), dy + yd - th / 2.0, argb(o, 0xE6E9EF), Align::Left) {
            backed(p, &yt, dx, dy + yd - m.l(8.0) - th, argb(o, 0xE6E9EF), Align::Center);
        }
        let k = dr * 0.86;
        // the rings' labels. One says the unit: the outermost that has room for it, on its ring or slid in a little off
        // the view's rim (a small view's top is too narrow for it on the ring), clear of the next ring's label
        let ring_y = |mk: f32| dy - dr * sc(mk) + m.l(2.0);
        let with_unit = |mk: f32| format!("{} BLOCKS", mk as i32);
        let want = diagram::marks(self.ext_to);
        let mut unit: Option<(f32, f32)> = None;
        for (wi, &mk) in want.iter().enumerate().rev() {
            if dr * sc(mk) > dr - m.l(2.0) || (wi == 0 && k < m.l(100.0)) {
                continue;
            }
            let w = p.width(&with_unit(mk), s);
            let floor = if wi > 0 { ring_y(want[wi - 1]) - m.l(2.0) } else { f32::INFINITY };
            let room = (0..=5).map(|d| ring_y(mk) + d as f32 * m.l(2.0)).find(|&y| {
                let bk = rect(dx - w / 2.0 - m.l(2.0), y - m.l(2.0), w + m.l(4.0), th + m.l(4.0));
                circ.holds(&bk, 0.0) && bk.y + bk.h <= floor
            });
            if let Some(y) = room {
                unit = Some((mk, y));
                break;
            }
        }
        // (the strongest first: one arriving takes its place from one leaving as it overtakes it)
        let mut order: Vec<usize> = (0..marks.len()).collect();
        order.sort_by(|&a, &b| marks[b].1.total_cmp(&marks[a].1));
        for i in order {
            let (mk, mo) = marks[i];
            let r = dr * sc(mk);
            if r > dr - m.l(2.0) || (mk == marks[0].0 && k < m.l(100.0)) || mo * o < 0.03 {
                continue;
            }
            let (text, y) = match unit {
                Some((u, y)) if u == mk => (with_unit(mk), y),
                // (a ring leaving past the view's rim keeps what it said)
                _ if !want.contains(&mk) && mk >= e * 0.999 && mo < 1.0 => (with_unit(mk), ring_y(mk)),
                _ => (format!("{}", mk as i32), ring_y(mk)),
            };
            backed(p, &text, dx, y, argb(o * mo, 0x9AA2B0), Align::Center);
        }
        for (at, word, xo) in words {
            backed(p, word, at.x, at.y - th / 2.0, argb(xo, 0xE6E9EF), Align::Center);
        }
        // a Region's outline over the labels' backings, stopping the same `gap` short of each label and of where you
        // stand on both sides, so it reads as one line with a gap left for each, not one running under it
        if !outlines.is_empty() {
            let gap = m.l(2.5);
            let ydot = m.l(5.5) + gap;
            let mut keep: Vec<Rect> = taken.iter().map(|t| rect(t.x - gap, t.y - gap, t.w + 2.0 * gap, t.h + 2.0 * gap)).collect();
            keep.push(rect(dx - ydot, dy + yd - ydot, 2.0 * ydot, 2.0 * ydot));
            let mut key = Key::new(6).f(dx).f(dy).f(dr).f(m.u);
            for r in &keep {
                key = key.f(r.x).f(r.y).f(r.w);
            }
            for (l, col) in &outlines {
                key = key.u(*col).u(l.len() as u32).f(l.first().map_or(0.0, |q| q.0));
            }
            if !p.keep(key) {
                let from = p.part();
                // (each edge its own stroke, run on half the stroke's width past each end so the corners close square:
                // as one line the game joins steps this short across their corners, in diagonal slivers)
                let w = m.l(1.2);
                for (l, col) in &outlines {
                    for k in 0..l.len() {
                        for (a, b) in cut(l[k], l[(k + 1) % l.len()], &keep, 0.0) {
                            let len = (b.0 - a.0).hypot(b.1 - a.1);
                            let (ux, uy) = ((b.0 - a.0) / len * w / 2.0, (b.1 - a.1) / len * w / 2.0);
                            p.line(vec![pt(a.0 - ux, a.1 - uy), pt(b.0 + ux, b.1 + uy)], w, *col, false);
                        }
                    }
                }
                p.end(key, from);
            }
        }
        let _ = c;
    }

    /// The band's rows laid out, at rest: a row a setting, its name over its choices, as wide as their names, at the
    /// largest size at which every row fits the hub at its height.
    #[allow(clippy::too_many_arguments)]
    fn band_rows(&mut self, p: &mut Pen, c: &Ctx, f: usize, cx: f32, top: f32, hub: f32, hover: Option<Hit>) -> Vec<BandRow> {
        let m = self.map;
        let (_, wy, _) = self.wheel();
        let rows = rows(f);
        let rh = self.row_h();
        let chord = |y: f32| {
            let r = hub - m.l(3.0);
            let d = (y - wy).abs();
            if d >= r { 0.0 } else { 2.0 * (r * r - d * d).sqrt() }
        };
        let (cpad, track) = (m.l(4.5), m.l(2.0));
        let ls = m.size(font::ROW_LABEL);
        // (one size for every row's choices: the largest at which each fits the hub at its height)
        let mut common = m.size(font::ROW_BUTTON);
        let width_of = |p: &mut Pen, row: &Row, s: f32, pad: f32| -> Vec<f32> {
            if *row == Row::Colour {
                vec![m.l(15.0) + 2.0 * m.l(5.0); row.count()]
            } else {
                row.opts().iter().map(|t| p.width(t, s) + 2.0 * pad).collect()
            }
        };
        let pad_of = |s: f32| if s < m.size(font::ROW_BUTTON) { m.l(5.0) } else { m.l(7.0) };
        for (ri, row) in rows.iter().enumerate() {
            let by = top + m.l(4.0) + ri as f32 * rh + LINE * ls + m.l(3.0);
            loop {
                let bh = LINE * common + 2.0 * cpad;
                let total: f32 = width_of(p, row, common, pad_of(common)).iter().sum::<f32>() + 2.0 * track;
                if total <= chord(by - track).min(chord(by + bh + track)) - m.l(4.0) {
                    break;
                }
                match m.smaller(common) {
                    Some(s) => common = s,
                    None => break,
                }
            }
        }
        let mut out = Vec::with_capacity(rows.len());
        let mut down = 0.0;
        for (ri, row) in rows.iter().enumerate() {
            let y = top + m.l(4.0) + ri as f32 * rh + down;
            let by = y + LINE * ls + m.l(3.0);
            // the choices, as wide as their names, shrunk till they fit the hub at that height
            let mut bs = common;
            let mut pad = pad_of(common);
            let mut more = 0.0;
            let cells = loop {
                let bh = LINE * bs + 2.0 * cpad;
                let ws = width_of(p, row, bs, pad);
                let total: f32 = ws.iter().sum();
                let room = |y: f32| chord(y - track).min(chord(y + bh + track)) - m.l(4.0) - 2.0 * track;
                let line = |ws: &[f32], y: f32| -> Vec<Rect> {
                    let mut x = cx - ws.iter().sum::<f32>() / 2.0;
                    ws.iter()
                        .map(|w| {
                            let r = rect(x, y, *w, bh);
                            x += w;
                            r
                        })
                        .collect()
                };
                if total <= room(by) {
                    break line(&ws, by);
                }
                if m.smaller(bs).is_none() {
                    // (the smallest text and still too long for the hub at this height, as on the smallest GUI: on
                    // two lines, cut where they come out most alike, the rows under it moved down)
                    let cut = (1..ws.len()).min_by(|&a, &b| {
                        let worst = |k: usize| ws[..k].iter().sum::<f32>().max(ws[k..].iter().sum::<f32>());
                        worst(a).total_cmp(&worst(b))
                    });
                    let Some(cut) = cut else { break line(&ws, by) };
                    more = bh + 2.0 * track + m.l(2.0);
                    let mut both = line(&ws[..cut], by);
                    both.extend(line(&ws[cut..], by + more));
                    break both;
                }
                bs = m.smaller(bs).unwrap_or(bs);
                pad = m.l(5.0);
            };
            // (the colours are swatches: the row's name says which one is chosen, or the one under the cursor)
            let label = match *row {
                Row::Colour => {
                    let k = match hover {
                        Some(Hit::Opt(Row::Colour, k, i)) if i == f => k,
                        _ => row.picked(c, f),
                    };
                    format!("{} {}", row.label(), crate::strike::COLOURS.get(k).map_or("", |c| c.button))
                }
                _ => row.label().to_string(),
            };
            let (left, right) = cells.iter().fold((cx, cx), |a, r| (a.0.min(r.x), a.1.max(r.x + r.w)));
            let half = (p.width(&label, ls) / 2.0).max(cx - left + track).max(right - cx + track) + m.l(5.0);
            out.push(BandRow { row: *row, label, y, cells, size: bs, keep: rect(cx - half, y - m.l(2.0), 2.0 * half, rh + more) });
            down += more;
        }
        out
    }

    /// The band under the diagram drawn: each row's name over its choices, the picked one on a pill in the laser's
    /// colour, the rows coming in one after another.
    #[allow(clippy::too_many_arguments)]
    fn band(&mut self, p: &mut Pen, c: &Ctx, f: usize, rows: &[BandRow], cx: f32, top: f32, o: f32, hover: Option<Hit>, hits: &mut Vec<(Back, Hit)>, open: bool) {
        let m = self.map;
        let (_, wy, _) = self.wheel();
        let accent = LASERS[f].rgb;
        // the line over the band
        p.line(vec![pt(cx - m.l(75.0), top), pt(cx + m.l(75.0), top)], m.l(1.0), argb(0.14 * o, 0xFFFFFF), false);
        let within = Back::Circle(cx, wy, self.h.x * self.core_s - m.l(3.0));
        let dt_now = self.now - self.rows_t;
        let cpad = m.l(4.5);
        let ls = m.size(font::ROW_LABEL);
        let first = p.labs.len();
        for (ri, br) in rows.iter().enumerate() {
            let ro = soft((dt_now - 0.08 - ri as f32 * 0.045) / 0.25);
            let ao = o * ro;
            let off = m.l(8.0) * (1.0 - ro);
            p.label(&br.label, cx, br.y + off, ls, argb(ao, 0xA9B0BD), Align::Center, within);
            let picked = br.row.picked(c, f);
            let rects: Vec<Rect> = br.cells.iter().map(|r| rect(r.x, r.y + off, r.w, r.h)).collect();
            let swatches: Vec<u32> = if br.row == Row::Colour { crate::strike::COLOUR_RGB.to_vec() } else { Vec::new() };
            let opts = br.row.opts();
            let live = open && ao > 0.5;
            let row_c = br.row;
            self.segs(p, ri as u32, &rects, &opts, &swatches, br.size, cpad, picked, &|_| accent, ao, hover, &|k| Hit::Opt(row_c, k, f), hits, live);
        }
        self.band_labs = (first, p.labs.len());
    }

    /// A row of choices as a segmented control: a track (a little lighter than what it lies on, a thin outline), a cell
    /// a choice with a faint divider between, the chosen one under a pill that slides to it (its colour `pill_of` the
    /// choice, blended as it slides), each cell lifting as the cursor comes over it and flashing as it is clicked.
    /// Colour swatches (`swatches`) in place of words: the pill a light frame round the chosen one.
    #[allow(clippy::too_many_arguments)]
    pub(super) fn segs(&mut self, p: &mut Pen, key: u32, cells: &[Rect], texts: &[&str], swatches: &[u32], size: f32, pady: f32, picked: usize, pill_of: &dyn Fn(usize) -> u32, ao: f32, hover: Option<Hit>, hit: &dyn Fn(usize) -> Hit, hits: &mut Vec<(Back, Hit)>, live: bool) {
        let m = self.map;
        if cells.is_empty() || ao < 0.004 {
            return;
        }
        // (a track a line of cells: one, or two where a long row is set on two lines)
        let t = m.l(2.0);
        let same = |a: &Rect, b: &Rect| (a.y - b.y).abs() < 0.01;
        let mut from = 0;
        for k in 1..=cells.len() {
            if k == cells.len() || !same(&cells[k], &cells[from]) {
                let (first, last) = (cells[from], cells[k - 1]);
                let tr = rect(first.x - t, first.y - t, last.x + last.w - first.x + 2.0 * t, first.h + 2.0 * t);
                p.rounded(tr, m.l(4.0), argb(0.07 * ao, 0xFFFFFF), edge(m.l(1.0), 0.18 * ao));
                from = k;
            }
        }
        let sel = cells[picked.min(cells.len() - 1)];
        let (px, pw, pd) = self.pill(key, sel.x, sel.w, sel.y - cells[0].y);
        let pill = rect(px + m.l(1.0), cells[0].y + pd + m.l(1.0), (pw - m.l(2.0)).max(0.1), sel.h - m.l(2.0));
        // (the pill's colour: between the two choices it lies between)
        let centres: Vec<f32> = cells.iter().map(|r| r.x + r.w / 2.0).collect();
        let pc = px + pw / 2.0;
        let j = centres.iter().rposition(|&c| c <= pc).unwrap_or(0).min(cells.len() - 1);
        let k2 = (j + 1).min(cells.len() - 1);
        let f = if k2 > j { ((pc - centres[j]) / (centres[k2] - centres[j])).clamp(0.0, 1.0) } else { 0.0 };
        // (how much of a cell the pill covers: across it, and down it where the row has two lines)
        let cov = |r: &Rect| ((pill.x + pill.w).min(r.x + r.w) - pill.x.max(r.x)).max(0.0) / r.w.max(0.1) * (((pill.y + pill.h).min(r.y + r.h) - pill.y.max(r.y)) / pill.h.max(0.1)).clamp(0.0, 1.0);
        let fxs: Vec<(f32, f32, f32)> = (0..cells.len()).map(|k| self.fx(hit(k), hover, false)).collect();
        // the cells' lift under the cursor and their flash as clicked
        for (k, r) in cells.iter().enumerate() {
            let (hv, pr, _) = fxs[k];
            let a = (0.11 * hv + 0.2 * pr) * ao;
            if a > 0.004 {
                p.rounded(rect(r.x + m.l(1.0), r.y + m.l(1.0), r.w - m.l(2.0), r.h - m.l(2.0)), m.l(3.0), argb(a, 0xFFFFFF), None);
            }
        }
        // the dividers, fading where the pill or a lifted cell meets them
        for k in (1..cells.len()).filter(|&k| same(&cells[k], &cells[k - 1])) {
            let x = cells[k].x;
            let near = cov(&cells[k - 1]).max(cov(&cells[k])).max(fxs[k - 1].0).max(fxs[k].0);
            p.line(vec![pt(x, cells[k].y + cells[k].h * 0.24), pt(x, cells[k].y + cells[k].h * 0.76)], m.l(1.0), argb(0.16 * ao * (1.0 - near), 0xFFFFFF), false);
        }
        let flash = fxs[picked.min(cells.len() - 1)].1;
        if swatches.is_empty() {
            let col = mix(0xFF00_0000 | pill_of(j), 0xFF00_0000 | pill_of(k2), f);
            p.rounded(pill, m.l(3.0), fade(mix(col, 0xFFFFFFFF, 0.3 * flash), ao), None);
        } else {
            p.rounded(rect(pill.x - m.l(0.5), pill.y - m.l(0.5), pill.w + m.l(1.0), pill.h + m.l(1.0)), m.l(3.0), 0, Some(Stroke { width: m.l(2.0), color: argb(ao, mix(0xFFE9ECF1, 0xFFFFFFFF, flash)), dash_on: 0.0, dash_off: 0.0 }));
        }
        for (k, r) in cells.iter().enumerate() {
            let (hv, _, _) = fxs[k];
            if let Some(&sw) = swatches.get(k) {
                let sq = (r.w - 2.0 * m.l(5.0)).min(r.h - 2.0 * m.l(4.0)) * (1.0 + 0.1 * hv);
                let b = rect(r.x + r.w / 2.0 - sq / 2.0, r.y + r.h / 2.0 - sq / 2.0, sq, sq);
                p.rounded(b, m.l(2.5), argb(ao, mix(0xFF00_0000 | sw, 0xFF00_0000 | lighten(sw), hv)), edge(m.l(1.0), 0.25 * ao));
            } else if let Some(t) = texts.get(k) {
                let rest = mix(0xFFB6BCC8, 0xFFFFFFFF, hv);
                let col = mix(rest, 0xFF0B0D10, cov(r));
                p.label(t, r.x + r.w / 2.0, r.y + pady, size, fade(col, ao), Align::Center, Back::Rect(*r));
            }
            if live {
                hits.push((Back::Rect(*r), hit(k)));
            }
        }
    }

    /// The plate: the laser's picture, its name, what it does to the player, and its facts.
    pub(super) fn plate(&mut self, p: &mut Pen, c: &Ctx, shown: usize, o: f32, hits: &mut Vec<(Back, Hit)>, open: bool) {
        let m = self.map;
        let l = &LASERS[shown];
        let pw = m.l(700.0).min(m.w - m.l(20.0));
        let x0 = -pw / 2.0;
        let pad = m.l(12.0);
        let art = m.u * m.scale >= 0.45;
        let tx = x0 + if art { m.l(156.0) } else { m.l(22.0) };
        let tw = x0 + pw - m.l(22.0) - tx;
        // what is said, and how big
        let ns = m.size(font::PLATE_NAME);
        let ts = m.size(font::PLATE_TAG);
        // (what it does to the player, as the settings stand; fading over with the facts: `plate_tag`)
        let tag: String = self.plate.tag.clone();
        let si = self.plate.stats.unwrap_or(shown);
        let stats = &facts()[si];
        let (sl, sv) = (m.size(font::STAT_LABEL), m.size(font::STAT_VALUE));
        let name_w = p.width(l.title, ns);
        let (ns, name_w) = if name_w > tw { let (_, s) = geo::fit(p.fonts, &m, l.title, tw, ns); (s, p.width(l.title, s)) } else { (ns, name_w) };
        // (the longest, the World Eater's three, a size smaller rather than on a line of its own: the plate keeps its
        // height as the laser changes, and nothing under it jumps)
        let row1 = LINE * ns.max(ts) + m.l(6.0);
        // (the tag is laid out beside the name it belongs to: as the laser changes the old tag fades out beside the new
        // name, and the plate never changes its height for that moment)
        let name_w = if si == shown {
            name_w
        } else {
            let t = LASERS[si].title;
            let w = p.width(t, m.size(font::PLATE_NAME));
            if w > tw { let s = geo::fit(p.fonts, &m, t, tw, m.size(font::PLATE_NAME)).1; p.width(t, s) } else { w }
        };
        let mut ts = ts;
        while name_w + m.l(18.0) + p.width(&tag, ts) > tw {
            match m.smaller(ts) {
                Some(s) if s >= m.size(font::STAT_LABEL) => ts = s,
                _ => break,
            }
        }
        let tag_w = p.width(&tag, ts);
        let tag_below = !tag.is_empty() && name_w + m.l(18.0) + tag_w > tw;
        let (tag_lines, ts) = if tag_below { geo::fit(p.fonts, &m, &tag, tw, ts) } else { (vec![tag.clone()], ts) };
        let tag_h = if tag_below { tag_lines.len() as f32 * (LINE * ts + m.l(3.0)) } else { 0.0 };
        // the facts: four columns, or two, or one under another
        let cols: Vec<f32> = stats.iter().map(|(a, b)| p.width(a, sl).max(p.width(b, sv))).collect();
        let gap = m.l(30.0);
        let fired_w = p.width("FIRED", sl).max(p.width("never", sv)).max(p.width("9999", sv));
        // (as many columns as every laser's facts fit in, so the plate keeps its height as the laser changes: worked
        // out once a GUI, `PlateFit`)
        let fit = match self.plate_fit {
            Some((fm, fit)) if fm == m => fit,
            _ => {
                let fit = PlateFit::of(p, tw, pw - 2.0 * pad, sl, sv, gap, fired_w);
                self.plate_fit = Some((m, fit));
                fit
            }
        };
        let per_row = fit.per_row;
        let stat_h = LINE * sl + m.l(3.0) + LINE * sv;
        let nrows = 4 / per_row;
        // (the line that says the player's view settings won't show a strike, `plate_far`: the plate's last, in the
        // small labels' size, wrapped at a space where the plate is narrow. While the settings fall short of any laser
        // the plate keeps the longest's room whichever laser it shows, so it never changes height from laser to laser;
        // with settings that show every strike there is no line and no room)
        let far_room = match (c.view, self.far_any) {
            (None, _) => false,
            (Some(v), Some((was, any))) if was == v => any,
            (Some(v), _) => {
                let any = catalog::any_far_note(v);
                self.far_any = Some((v, any));
                any
            }
        };
        // (the settings made good with the wheel open: the room stays until the line has faded out)
        let far_room = far_room || self.plate.far.is_some();
        let far_step = LINE * sl + m.l(3.0);
        let far_lines = |n: usize| if n == 0 { 0.0 } else { n as f32 * far_step - m.l(3.0) };
        // (where the text's column is too narrow for it on one line and the facts run on below the picture, the line
        // is set across the plate's foot, under the picture too: one line where the column would take two. Only the
        // smallest GUI is so narrow)
        let long = catalog::FAR_LONGEST as usize;
        let facts_h = row1 + m.l(8.0) + nrows as f32 * stat_h + (nrows as f32 - 1.0) * m.l(8.0);
        let far_across = art && fit.far_across[long].1 < fit.far[long].1 && facts_h + FAR_GAP * m.u >= m.l(72.0 + 3.0);
        let (far_fit, far_x) = if far_across { (fit.far_across, x0 + pad) } else { (fit.far, tx) };
        let far_h = if far_room { m.l(FAR_GAP) + far_lines(far_fit[long].1) } else { 0.0 };
        // (a fifth fact, how often it has been fired, where it fits without making the plate taller: a fifth column
        // in the one row, or a third beside the two; never in one column)
        let fired = ("FIRED", match c.fired(si) {
            0 => "never".to_string(),
            n => n.to_string(),
        });
        let body = row1 + tag_h + m.l(8.0) + nrows as f32 * stat_h + (nrows as f32 - 1.0) * m.l(8.0) + far_h;
        let ph = (body + 2.0 * pad).max(if art { m.l(96.0) } else { 0.0 });
        let y0 = m.bottom() - m.l(10.0) - ph;
        let plate = rect(x0, y0, pw, ph);
        // (the tallest it has stood on this GUI: the wheel moves out of its way once and stays)
        self.plate_y = Some((m, self.plate_y.filter(|q| q.0 == m).map_or(y0, |q| q.1.min(y0))));
        p.rounded(plate, m.l(5.0), argb(INK_A * o, INK), edge(m.l(1.0), 0.08 * o));
        p.solid(Back::Rect(plate));
        if open {
            hits.push((Back::Rect(plate), Hit::Plate));
        }
        let inner = Back::Rect(rect(x0 + m.l(4.0), y0 + m.l(4.0), pw - m.l(8.0), ph - m.l(8.0)));
        // the picture, crossfading
        if art {
            let ar = rect(x0 + pad, y0 + pad, m.l(128.0), m.l(72.0));
            p.rounded(ar, m.l(3.0), argb(o, 0x000000), None);
            for (slot, a) in self.plate.art {
                if let Some(i) = slot
                    && a > 0.0
                {
                    let lc = LASERS[i].rgb;
                    p.rounded(ar, m.l(3.0), argb(0.22 * a * o, lc), None);
                    p.image(art_of(i), ar, argb(a * o, 0xFFFFFF), m.l(3.0));
                    // (its pass still being built: its picture veiled, the loading ring turning over it)
                    let lo = if i == c.loaded { self.load_o * a * o } else { 0.0 };
                    if lo > 0.01 {
                        p.rounded(ar, m.l(3.0), argb(0.6 * lo, 0x000000), None);
                        super::overlay::ring_sign(p, ar.x + ar.w / 2.0, ar.y + ar.h / 2.0, m.l(13.0), m.l(2.0).max(1.0), self.now, lc, lo);
                    }
                }
            }
            p.rounded(ar, m.l(3.0), 0, edge(m.l(1.0), 0.16 * o));
            p.solid(Back::Rect(ar));
        }
        // the name, sliding in as the laser changes; the old one sliding out
        let ny = y0 + pad + (row1 - LINE * ns) / 2.0;
        let t = ((self.now - self.plate.name_t) / 0.35).clamp(0.0, 1.0);
        let k = soft(t);
        let fade_in = ((self.now - self.plate.name_t) / 0.2).clamp(0.0, 1.0);
        if let Some(old) = self.plate.old.filter(|&i| i != shown && fade_in < 1.0) {
            let ol = &LASERS[old];
            let s = if p.width(ol.title, ns) > tw { geo::fit(p.fonts, &m, ol.title, tw, ns).1 } else { ns };
            p.label(ol.title, tx, ny - m.l(8.0) * k, s, argb((1.0 - fade_in) * o, 0xFFFFFF), Align::Left, inner);
        }
        p.label(l.title, tx, ny + m.l(8.0) * (1.0 - k), ns, argb(fade_in * o, 0xFFFFFF), Align::Left, inner);
        // (a click on a laser this game can't play lights its note for a moment)
        let tag_col = if crate::unavailable(LASERS[si].key).is_some() { mix(0xFF00_0000 | WARN, 0xFFFF_FFFF, self.nudge) & 0xFF_FFFF } else { 0xD5D9E0 };
        let so = self.plate.stats_o * o;
        if !tag.is_empty() {
            if tag_below {
                for (k, line) in tag_lines.iter().enumerate() {
                    p.label(line, tx, y0 + pad + row1 + k as f32 * (LINE * ts + m.l(3.0)), ts, argb(so, tag_col), Align::Left, inner);
                }
            } else {
                p.label(&tag, x0 + pw - m.l(22.0), y0 + pad + (row1 - LINE * ts) / 2.0, ts, argb(so, tag_col), Align::Right, inner);
            }
        }
        let sy = y0 + pad + row1 + tag_h + m.l(8.0);
        let wide = fit.wide;
        let col_w = |k: usize| -> f32 {
            match per_row {
                4 => cols[k],
                2 => wide[k % 2].max(wide[k % 2 + 2]),
                _ => tw,
            }
        };
        let fired_at = match per_row {
            4 if fit.fired_row => Some((tx + cols.iter().map(|w| w + gap).sum::<f32>(), 0)),
            // (in the two columns' lower row, set to the plate's right as the tag over it is: past RANGE, the shortest)
            2 if col_w(0) + wide[3] + 2.0 * gap + fired_w <= tw => Some((tx + tw, 1)),
            _ => None,
        };
        if let Some((fx, ry)) = fired_at {
            let yy = sy + ry as f32 * (stat_h + m.l(8.0));
            let al = if per_row == 2 { Align::Right } else { Align::Left };
            p.label(fired.0, fx, yy, sl, argb(so, 0x9AA2B0), al, inner);
            p.label(&fired.1, fx, yy + LINE * sl + m.l(3.0), sv, argb(so, 0xF0F2F5), al, inner);
        }
        for (k, (a, b)) in stats.iter().enumerate() {
            let (cx, ry) = match per_row {
                4 => (tx + (0..k).map(|q| cols[q] + gap).sum::<f32>(), 0),
                2 => (tx + if k % 2 == 1 { col_w(0) + gap } else { 0.0 }, k / 2),
                _ => (tx, k),
            };
            let yy = sy + ry as f32 * (stat_h + m.l(8.0));
            p.label(a, cx, yy, sl, argb(so, 0x9AA2B0), Align::Left, inner);
            let (vl, vs) = if p.width(b, sv) > col_w(k).max(tw.min(col_w(k))) && per_row == 1 { geo::fit(p.fonts, &m, b, tw, sv) } else { (vec![b.clone()], sv) };
            p.label(&vl[0], cx, yy + LINE * sl + m.l(3.0), vs, argb(so, 0xF0F2F5), Align::Left, inner);
        }
        // what the player's view settings won't show of it, in amber: set on the plate's foot, level with the picture's
        if far_room && let Some(far) = self.plate.far {
            let (lines, n) = far_fit[far as usize];
            let fy = y0 + ph - pad - far_lines(n);
            for (k, line) in lines.iter().take(n).enumerate() {
                p.label(line, far_x, fy + k as f32 * far_step, sl, argb(so, WARN), Align::Left, inner);
            }
        }
    }

    /// The settings page: terrain damage, quality, the loaded laser's mark while playing, the flying speed, the seed. It is the hub opened
    /// out: its backing grows from the hub's circle into the page's panel (`sheet_o`, expo), and only once that is
    /// whole do its rows come in, one after another (`rows_o`); going back they go first and it draws back into the hub.
    fn sheet_page(&mut self, p: &mut Pen, c: &Ctx, hover: Option<Hit>, cur: Option<(f32, f32)>, hits: &mut Vec<(Back, Hit)>) {
        let m = self.map;
        let g = self.sheet_o.clamp(0.0, 1.0);
        let o = self.rows_o.clamp(0.0, 1.0);
        let s = m.size(font::SHEET);
        let ts = m.size(font::SHEET_TITLE);
        let bs = m.size(font::CORNER);
        let (padx, pady) = (m.l(13.0), m.l(8.0));
        let seg_w = |p: &mut Pen, opts: &[&str]| -> f32 { opts.iter().map(|t| p.width(t, s) + 2.0 * padx).sum::<f32>() + m.l(4.0) };
        let seed_text = match (&self.typing, self.seed_typing) {
            (Some(t), true) => format!("{t}_"),
            _ => c.seed.map_or("-".to_string(), |n| n.to_string()),
        };
        let fly_text = match (&self.typing, self.seed_typing) {
            (Some(t), false) => format!("{t}_"),
            _ => crate::wheel::speed_label(c.fly),
        };
        let box_w = |p: &mut Pen, t: &str| (p.width(t, s) + m.l(20.0)).max(m.l(54.0)).max(p.width("1000x_", s) + m.l(20.0));
        let bar_w = m.l(210.0);
        let rows: [(&str, f32); 5] = [
            ("TERRAIN DAMAGE", seg_w(p, &["ON", "OFF"])),
            ("QUALITY", seg_w(p, &["FULL", "FAST", "PERFORMANCE"])),
            ("SHOW LOADED LASER", seg_w(p, &["ON", "OFF"])),
            ("FLY SPEED", bar_w + m.l(12.0) + box_w(p, &fly_text)),
            ("SEED", box_w(p, &seed_text) + m.l(12.0) + seg_w(p, &["LOCKED", "RANDOM"])),
        ];
        let need = rows.iter().map(|(l, w)| p.width(l, s) + m.l(16.0) + w).fold(0.0, f32::max) + m.l(56.0);
        let sw = m.l(520.0).max(need);
        let (cx, wy) = m.centre();
        // (the hub it opens out of stands where the wheel is now)
        let (_, hy, _) = self.wheel();
        let row_h = m.l(54.0).max(LINE * s + 2.0 * pady + m.l(14.0));
        let head_h = (LINE * ts).max(LINE * bs + m.l(14.0));
        let sh = m.l(22.0) + head_h + m.l(14.0) + 5.0 * row_h + m.l(14.0);
        let y0 = (wy - m.l(204.0)).max(m.top() + m.l(8.0)).min(m.bottom() - sh - m.l(8.0));
        let x0 = cx - sw / 2.0;
        let panel = rect(x0, y0, sw, sh);
        // the backing: the hub's circle opening out into the panel
        let hr = self.h.x * self.core_s + m.l(5.0);
        let lerp = |a: f32, b: f32| a + (b - a) * g;
        let now_r = rect(lerp(cx - hr, x0), lerp(hy - hr, y0), lerp(2.0 * hr, sw), lerp(2.0 * hr, sh));
        // (round as the hub while it opens, squaring off only as it comes to rest)
        let rad = (now_r.w.min(now_r.h) / 2.0 + (m.l(6.0) - now_r.w.min(now_r.h) / 2.0) * g * g * g).max(0.0);
        let back_a = lerp(1.0, 0.94) * self.core_o.clamp(0.0, 1.0);
        p.rounded(now_r, rad, argb(back_a, if g < 0.5 { DISC } else { INK }), edge(m.l(1.0), 0.08 * g * self.core_o.clamp(0.0, 1.0)));
        p.solid(Back::Rect(now_r));
        self.sheet_rect = Some(now_r);
        if o < 0.004 {
            return;
        }
        let live = self.sheet && o > 0.5;
        if live {
            hits.push((Back::Rect(panel), Hit::Sheet));
        }
        // the rows in one after another as the page is whole; out together as it goes back
        let (opening, since) = (self.sheet, self.now - self.sheet_t);
        let stagger = move |k: usize| if opening { soft((since - k as f32 * 0.04) / 0.24) } else { 1.0 };
        let (lx, rx) = (x0 + m.l(28.0), x0 + sw - m.l(28.0));
        let ty = y0 + m.l(22.0);
        let ho = o * stagger(0);
        p.label("SETTINGS", lx, ty + (head_h - LINE * ts) / 2.0, ts, argb(ho, 0xFFFFFF), Align::Left, Back::Rect(panel));
        let bw = p.width("BACK", bs) + m.l(24.0);
        let back = rect(rx - bw, ty + (head_h - (LINE * bs + m.l(14.0))) / 2.0, bw, LINE * bs + m.l(14.0));
        let (hv, pr, _) = self.fx(Hit::Back, hover, false);
        p.rounded(back, m.l(4.0), argb((0.1 + 0.1 * hv + 0.18 * pr) * ho, 0xFFFFFF), edge(m.l(1.0), (0.16 + 0.2 * hv) * ho));
        p.label("BACK", back.x + m.l(12.0), back.y + m.l(7.0), bs, fade(mix(0xFFD6DAE2, 0xFFFFFFFF, hv), ho), Align::Left, Back::Rect(back));
        if live {
            hits.push((Back::Rect(back), Hit::Back));
        }
        let quality = if c.lite { 2 } else if c.fast { 1 } else { 0 };
        let mut y = ty + head_h + m.l(14.0);
        for (ri, (label, cw)) in rows.iter().enumerate() {
            let ro = stagger(ri + 1);
            let ao = o * ro;
            let yy = y + m.l(10.0) * (1.0 - ro);
            let row = rect(lx, yy, rx - lx, row_h);
            p.line(vec![pt(lx, yy), pt(rx, yy)], m.l(1.0), argb(0.1 * ao, 0xFFFFFF), false);
            let mid_y = yy + row_h / 2.0;
            p.label(label, lx, mid_y - LINE * s / 2.0, s, argb(ao, 0xE6E9EF), Align::Left, Back::Rect(row));
            let bh = LINE * s + 2.0 * pady;
            let by = mid_y - bh / 2.0;
            let mut x = rx - cw + m.l(2.0);
            let mut seg = |me: &mut Self, p: &mut Pen, hits: &mut Vec<(Back, Hit)>, x: &mut f32, key: u32, opts: &[&str], sel: usize, pill: &dyn Fn(usize) -> u32, hit: &dyn Fn(usize) -> Hit| {
                let cells: Vec<Rect> = opts
                    .iter()
                    .map(|t| {
                        let w = p.width(t, s) + 2.0 * padx;
                        let r = rect(*x, by, w, bh);
                        *x += w;
                        r
                    })
                    .collect();
                *x += m.l(2.0);
                me.segs(p, key, &cells, opts, &[], s, pady, sel, pill, ao, hover, hit, hits, live);
            };
            let tf = |k: usize| if k == 0 { ON } else { OFF };
            match ri {
                0 => seg(self, p, hits, &mut x, 100, &["ON", "OFF"], usize::from(!c.terrain), &tf, &|k| Hit::SheetTerrain(k == 0)),
                1 => seg(self, p, hits, &mut x, 101, &["FULL", "FAST", "PERFORMANCE"], quality, &|_| 0xE9ECF1, &|k| Hit::SheetQuality(k as u8)),
                2 => seg(self, p, hits, &mut x, 102, &["ON", "OFF"], usize::from(!c.panel), &tf, &|k| Hit::SheetPanel(k == 0)),
                3 => {
                    // the bar (1x to 40x; a click along it), its fill easing to the speed; the box a speed is typed in
                    let bar = rect(x, mid_y - m.l(8.0), bar_w, m.l(16.0));
                    let frac = |v: f32| (v.max(1.0).ln() / crate::wheel::BAR_MAX.ln()).clamp(0.0, 1.0);
                    let fill = self.fly_fill(frac(c.fly));
                    let (hv, pr, _) = self.fx(Hit::FlyBar(0.0, 0.0), hover, false);
                    let th = m.l(4.0) + m.l(2.0) * hv;
                    p.rounded(rect(bar.x, mid_y - th / 2.0, bar.w, th), th / 2.0, argb(ao, mix(0xFF2A3038, 0xFF3A424D, hv)), None);
                    if fill * bar.w > 0.2 {
                        p.rounded(rect(bar.x, mid_y - th / 2.0, fill * bar.w, th), th / 2.0, argb(ao, 0xE9ECF1), None);
                    }
                    if let Some((hx, hy)) = cur
                        && inside(&bar, hx, hy)
                    {
                        let v = crate::wheel::bar_speed((hx - bar.x) / bar.w);
                        self.bar_hover = Some(v);
                        let at = bar.x + bar.w * frac(v);
                        p.rounded(rect(at - m.l(1.0), mid_y - m.l(7.0), m.l(2.0), m.l(14.0)), m.l(1.0), argb(0.7 * hv * ao, SKY), None);
                    } else {
                        self.bar_hover = None;
                    }
                    let kx = bar.x + bar.w * fill;
                    let kr = m.l(7.0) + m.l(1.5) * hv;
                    p.sector(kx, mid_y, 0.0, kr + m.l(4.0) * pr, 0.0, TAU, argb(0.25 * pr * ao, 0xFFFFFF), argb(0.0, 0xFFFFFF), None);
                    p.sector(kx, mid_y, 0.0, kr, 0.0, TAU, argb(ao, 0xFFFFFF), argb(ao, 0xFFFFFF), None);
                    if live {
                        hits.push((Back::Rect(rect(bar.x - m.l(6.0), bar.y, bar.w + m.l(12.0), bar.h)), Hit::FlyBar(bar.x, bar.w)));
                    }
                    let bw = box_w(p, &fly_text);
                    let b = rect(rx - bw, by, bw, bh);
                    let typing = self.typing.is_some() && !self.seed_typing;
                    self.field(p, b, Hit::FlyField, &fly_text, typing, SKY, s, pady, ao, hover, hits, live);
                }
                _ => {
                    let bw = box_w(p, &seed_text);
                    let b = rect(x, by, bw, bh);
                    let typing = self.typing.is_some() && self.seed_typing;
                    self.field(p, b, Hit::SeedField, &seed_text, typing, if c.locked { WARN } else { SKY }, s, pady, ao, hover, hits, live);
                    x += bw + m.l(12.0);
                    seg(self, p, hits, &mut x, 103, &["LOCKED", "RANDOM"], usize::from(!c.locked), &|_| 0xE9ECF1, &|k| Hit::SeedLock(k == 0));
                }
            }
            y += row_h;
        }
    }

    /// A field a number is typed in: a well with an outline, lifting under the cursor; with the keyboard (`typing`,
    /// eased) its outline lit in the sky's colour, its well lighter, the text white with its caret.
    #[allow(clippy::too_many_arguments)]
    fn field(&mut self, p: &mut Pen, b: Rect, h: Hit, text: &str, typing: bool, rest: u32, s: f32, pady: f32, ao: f32, hover: Option<Hit>, hits: &mut Vec<(Back, Hit)>, live: bool) {
        let m = self.map;
        let (hv, pr, fo) = self.fx(h, hover, typing);
        let fill = argb((0.06 + 0.06 * hv + 0.1 * fo + 0.15 * pr) * ao, 0xFFFFFF);
        let line = mix(argb(0.2 + 0.15 * hv, 0xFFFFFF), 0xFF00_0000 | SKY, fo);
        p.rounded(b, m.l(3.0), fill, Some(Stroke { width: m.l(1.0) + m.l(0.5) * fo, color: fade(line, ao), dash_on: 0.0, dash_off: 0.0 }));
        p.label(text, b.x + b.w / 2.0, b.y + pady, s, fade(mix(0xFF00_0000 | rest, 0xFFFFFFFF, fo), ao), Align::Center, Back::Rect(b));
        if live {
            hits.push((Back::Rect(b), h));
        }
    }
}

impl Uplink {
    /// A dark button's backing: lightening under the cursor, a flash as it is clicked.
    fn button(&self, p: &mut Pen, b: Rect, hv: f32, pr: f32, o: f32) {
        let m = self.map;
        let fill = mix(argb(INK_A, INK), HOVER, hv);
        p.rounded(b, m.l(4.0), fade(mix(fill, 0xF0404652, 0.6 * pr), o), edge(m.l(1.0), (0.08 + 0.1 * hv) * o));
    }
}

/// The plate's facts for every laser, as it says them (said once: they never change).
fn facts() -> &'static [[(&'static str, String); 4]] {
    static FACTS: std::sync::OnceLock<Vec<[(&'static str, String); 4]>> = std::sync::OnceLock::new();
    FACTS.get_or_init(|| {
        LASERS
            .iter()
            .map(|l| {
                let e = catalog::entry(l.key);
                [
                    ("CRATER", e.crater.to_string()),
                    ("FLATTENS", if e.flattens > 0.0 { format!("{} blocks out", e.flattens.round() as i32) } else { "nothing".to_string() }),
                    ("RUNS", clock(l.length)),
                    ("RANGE", format!("{} blocks", l.range.round() as i32)),
                ]
            })
            .collect()
    })
}
/// How the plate's facts are set on a GUI, the same for every laser so the plate keeps its height and its columns as
/// the laser changes: how many a row (as many as every laser's fit in), each column's widest over every laser, and
/// whether FIRED fits as a fifth beside every laser's four. Worked out once a GUI (it measures every laser's facts).
#[derive(Clone, Copy, Debug)]
pub struct PlateFit {
    per_row: usize,
    wide: [f32; 4],
    fired_row: bool,
    /// What the plate says of the player's view settings (`catalog::Far`, by its number), wrapped to the plate's
    /// text width in the small labels' size: its lines and how many. And wrapped to the plate's whole width, for a
    /// plate whose text column is too narrow for it.
    far: [([&'static str; geo::WRAP_LINES], usize); 2],
    far_across: [([&'static str; geo::WRAP_LINES], usize); 2],
}
impl PlateFit {
    fn of(p: &mut Pen, tw: f32, across: f32, sl: f32, sv: f32, gap: f32, fired_w: f32) -> PlateFit {
        let all = facts();
        let cols: Vec<[f32; 4]> = all.iter().map(|st| [0, 1, 2, 3].map(|k| p.width(st[k].0, sl).max(p.width(&st[k].1, sv)))).collect();
        let per_row = cols
            .iter()
            .map(|c| {
                if c.iter().sum::<f32>() + 3.0 * gap <= tw {
                    4
                } else if c[0].max(c[2]) + c[1].max(c[3]) + gap <= tw {
                    2
                } else {
                    1
                }
            })
            .min()
            .unwrap_or(1);
        let wide = [0, 1, 2, 3].map(|k| cols.iter().map(|c| c[k]).fold(0.0, f32::max));
        let fired_row = cols.iter().all(|c| c.iter().sum::<f32>() + 4.0 * gap + fired_w <= tw);
        let far = [catalog::Far::Needed, catalog::Far::Recommended].map(|f| geo::wrap(p.fonts, f.label(), tw, sl));
        let far_across = [catalog::Far::Needed, catalog::Far::Recommended].map(|f| geo::wrap(p.fonts, f.label(), across, sl));
        crate::meter::spend(40_000);
        PlateFit { per_row, wide, fired_row, far, far_across }
    }
}

fn lighten(rgb: u32) -> u32 {
    let ch = |s: u32| {
        let v = ((rgb >> s) & 0xFF) as f32;
        ((v + (255.0 - v) * 0.25) as u32) << s
    };
    ch(16) | ch(8) | ch(0)
}

/// The strike line as the diagram draws it: from the blade's inner edge, its strength, and what it gives way to.
pub(super) struct Strike {
    from: (f32, f32),
    o: f32,
    keep: Vec<Rect>,
}
/// A row of the band laid out: its name, its top, its choices' cells, their text's size, and the ground it keeps clear
/// of the strike line.
pub(super) struct BandRow {
    row: Row,
    label: String,
    y: f32,
    cells: Vec<Rect>,
    size: f32,
    pub(super) keep: Rect,
}
/// The line from `a` to `b` less its parts over the rectangles `keep`: the pieces left, each at least `least` long.
pub(super) fn cut(a: (f32, f32), b: (f32, f32), keep: &[Rect], least: f32) -> Vec<((f32, f32), (f32, f32))> {
    let (dx, dy) = (b.0 - a.0, b.1 - a.1);
    let len = dx.hypot(dy);
    if !(len > 1e-3) {
        return Vec::new();
    }
    // where the line is inside each rectangle, as shares of its length
    let mut gone: Vec<(f32, f32)> = Vec::new();
    for r in keep {
        let (mut t0, mut t1) = (0.0f32, 1.0f32);
        let mut hit = true;
        for (p, d, lo, hi) in [(a.0, dx, r.x, r.x + r.w), (a.1, dy, r.y, r.y + r.h)] {
            if d.abs() < 1e-6 {
                hit &= p >= lo && p <= hi;
            } else {
                let (u, v) = ((lo - p) / d, (hi - p) / d);
                t0 = t0.max(u.min(v));
                t1 = t1.min(u.max(v));
            }
        }
        if hit && t1 > t0 {
            gone.push((t0, t1));
        }
    }
    gone.sort_by(|x, y| x.0.total_cmp(&y.0));
    let at = |t: f32| (a.0 + dx * t, a.1 + dy * t);
    let mut out = Vec::new();
    let mut from = 0.0f32;
    for (t0, t1) in gone.into_iter().chain([(1.0, 1.0)]) {
        if (t0 - from) * len >= least.max(1e-3) {
            out.push((at(from), at(t0)));
        }
        from = from.max(t1);
    }
    out
}
