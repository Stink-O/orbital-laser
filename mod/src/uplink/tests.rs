//! The Uplink's layout audit and its controls, at the GUI sizes the game gives.
use super::geo::{Back, Lab, Map, apart};
use super::*;
use horizon_mod_sdk::ui::Rect;

/// The GUI sizes it must lay out cleanly at (width, height, scale), and the smallest the game allows.
/// (2560 / 3 by 480 at 3 is 2560 x 1440 full screen at GUI scale 3.)
pub const SIZES: [(f32, f32, f32); 6] = [(427.0, 240.0, 6.0), (640.0, 360.0, 4.0), (853.0, 480.0, 3.0), (2560.0 / 3.0, 480.0, 3.0), (960.0, 540.0, 2.0), (1280.0, 720.0, 2.0)];
pub const SMALLEST: (f32, f32, f32) = (320.0, 240.0, 2.0);

pub fn ctx(loaded: usize) -> Ctx {
    Ctx { loaded, terrain: true, panel: true, fast: true, fly: 1.0, seed: Some(201), knock: true, colours: vec![0; LASERS.len()], ..Default::default() }
}
pub fn gui(s: (f32, f32, f32)) -> Map {
    crate::sdk::fake::with(|w| w.gui = Some(s));
    Map::new(s.0, s.1, s.2)
}
pub fn settle(u: &mut Uplink, c: &Ctx, m: Map, cursor: Option<(f32, f32)>) {
    for k in 0..150 {
        let shapes = u.frame(1.0 / 60.0, c, m, cursor);
        validate(&shapes, m, &format!("frame {k}"));
    }
}

/// The most shapes one call sends.
pub const MAX_SHAPES: usize = 1200;
/// Every shape sane for the game to draw: numbers finite, sizes positive and of the screen's order, sectors with some
/// width and angle, dashes none or each at least a GUI pixel, point lists short, and not too many shapes.
pub fn validate(shapes: &[horizon_mod_sdk::ui::Shape], m: Map, what: &str) {
    use horizon_mod_sdk::ui::{Draw, Point, Shape, Stroke};
    let big = 4.0 * m.w.max(m.h);
    assert!(shapes.len() <= MAX_SHAPES, "{what}: {} shapes", shapes.len());
    let fin = |v: f32, n: &str, sh: &Shape| assert!(v.is_finite() && v.abs() <= big, "{what}: {n} = {v} in {sh:?}");
    let pt = |p: &Point, sh: &Shape| {
        fin(p.x, "x", sh);
        fin(p.y, "y", sh);
    };
    let stroke = |st: &Stroke, sh: &Shape| {
        fin(st.width, "width", sh);
        assert!(st.width > 0.0, "{what}: stroke width {} in {sh:?}", st.width);
        assert!((st.dash_on == 0.0 && st.dash_off == 0.0) || (st.dash_on >= 1.0 && st.dash_off >= 1.0), "{what}: dashes in {sh:?}");
    };
    let rect = |r: &horizon_mod_sdk::ui::Rect, sh: &Shape| {
        for v in [r.x, r.y, r.w, r.h] {
            fin(v, "rect", sh);
        }
        assert!(r.w > 0.0 && r.h > 0.0, "{what}: an empty rect in {sh:?}");
    };
    for sh in shapes {
        match sh {
            Shape::Basic(Draw::Fill((r, _))) | Shape::Basic(Draw::Sprite((_, r, _))) => rect(r, sh),
            Shape::Basic(Draw::Item((_, _, p, k))) => {
                pt(p, sh);
                assert!(*k > 0.0 && *k < 64.0, "{what}: item scale {k}");
            }
            Shape::Basic(Draw::Quad((ps, _))) => ps.iter().for_each(|p| pt(p, sh)),
            Shape::Basic(Draw::Text((t, p, _, _))) => {
                pt(p, sh);
                assert!(!t.is_empty() && t.len() < 200);
            }
            Shape::Sector((sec, _, _, st)) => {
                pt(&sec.center, sh);
                for v in [sec.inner, sec.outer, sec.start, sec.end] {
                    fin(v, "sector", sh);
                }
                assert!(sec.inner >= 0.0 && sec.outer > sec.inner, "{what}: a sector of no width {sh:?}");
                assert!(sec.end > sec.start && sec.end - sec.start <= std::f32::consts::TAU + 1e-3, "{what}: a sector of no angle {sh:?}");
                if let Some(st) = st {
                    stroke(st, sh);
                }
            }
            Shape::Line((ps, st, _)) => {
                assert!(ps.len() >= 2 && ps.len() <= geo::MAX_POINTS, "{what}: a line of {} points", ps.len());
                ps.iter().for_each(|p| pt(p, sh));
                stroke(st, sh);
            }
            Shape::Fan((c, rim, _, _)) => {
                pt(c, sh);
                assert!(rim.len() >= 3 && rim.len() <= geo::MAX_POINTS, "{what}: a fan of {} points", rim.len());
                rim.iter().for_each(|p| pt(p, sh));
            }
            Shape::Rounded((r, rad, _, st)) => {
                rect(r, sh);
                assert!(*rad >= 0.0 && *rad <= r.w.min(r.h) / 2.0 + 1e-3, "{what}: radius {rad} in {sh:?}");
                if let Some(st) = st {
                    stroke(st, sh);
                }
            }
            Shape::Image((n, r, _, rad)) => {
                rect(r, sh);
                assert!(!n.is_empty() && *rad >= 0.0);
            }
            Shape::Label((t, p, st)) => {
                pt(p, sh);
                assert!(!t.is_empty() && t.len() < 200, "{what}: label {t:?}");
                assert!(st.size > 0.0 && st.size < 64.0, "{what}: label size {}", st.size);
            }
        }
    }
}

/// The in-play overlay: the mark appearing as a laser is loaded with the designator in hand, the charge from nothing to
/// full, the fire, and NO TARGET IN RANGE, every frame sane, at every GUI size. `UPLINK_OVERLAY_DUMP=FILE` writes what
/// was sent frame by frame.
#[test]
fn the_overlay_sends_only_sane_shapes() {
    let dump = std::env::var("UPLINK_OVERLAY_DUMP").ok();
    let mut log = String::new();
    let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        let mut o = overlay::Overlay::default();
        let mut step = |o: &mut overlay::Overlay, what: &str, mark: Option<usize>, log: &mut String| {
            if let Some(sh) = o.frame(1.0 / 60.0, mark, true, None, m) {
                validate(&sh, m, what);
                if s.0 == 640.0 {
                    log.push_str(&format!("{what}: {sh:?}\n"));
                }
            }
        };
        for k in 0..30 {
            step(&mut o, &format!("mark {k}"), Some(nuke), &mut log);
        }
        // (the countdown's words stand still as its dots count up: one box, the words' left where it was)
        let mut stood: Option<(f32, f32, f32)> = None;
        for n in 0..=14 {
            o.aim(Some(n as f32 / 14.0), Some((format!("DESIGNATING {}", ".".repeat((1 + n / 4).min(overlay::DOTS))), LASERS[nuke].rgb)));
            for k in 0..3 {
                step(&mut o, &format!("charge {n}/14 frame {k}"), Some(nuke), &mut log);
            }
            let sent = o.frame(1.0 / 60.0, Some(nuke), true, None, m).expect("the charge is drawn every frame");
            let words = sent.iter().find_map(|sh| match sh {
                horizon_mod_sdk::ui::Shape::Label((t, p, _)) if t.starts_with("DESIGNATING") => Some(p.x),
                _ => None,
            });
            let boxes: Vec<(f32, f32)> = sent.iter().filter_map(|sh| match sh { horizon_mod_sdk::ui::Shape::Rounded((r, ..)) => Some((r.x, r.w)), _ => None }).collect();
            let now = (words.expect("the countdown's words"), boxes.last().unwrap().0, boxes.last().unwrap().1);
            assert_eq!(*stood.get_or_insert(now), now, "{s:?} charge {n}: the countdown's words moved");
        }
        // (the charge lies on a dark ring wider than itself, so it reads on a bright sky: under it, never over)
        let sent = o.frame(1.0 / 60.0, Some(nuke), true, None, m).expect("the charge is drawn every frame");
        let rings: Vec<(f32, u32)> = sent
            .iter()
            .filter_map(|sh| match sh {
                horizon_mod_sdk::ui::Shape::Sector((sec, c, _, _)) if sec.center.x == 0.0 && sec.center.y == 0.0 => Some((sec.outer - sec.inner, *c)),
                _ => None,
            })
            .collect();
        assert!(rings.len() >= 3, "{s:?}: the charge's rings {rings:?}");
        assert!(rings[0].1 & 0xFF_FFFF == 0x090B0E && rings[0].1 >> 24 >= 100 && rings[0].0 > rings[1].0 + 1.0, "{s:?}: a dark ring under the charge, wider than it {rings:?}");
        o.aim(Some(0.0), Some(("DESIGNATING .".into(), LASERS[nuke].rgb)));
        step(&mut o, "charge 0", Some(nuke), &mut log);
        o.fired();
        for k in 0..50 {
            step(&mut o, &format!("fired {k}"), Some(nuke), &mut log);
        }
        o.say("NO TARGET IN RANGE", 0xC9CED8);
        for k in 0..160 {
            step(&mut o, &format!("said {k}"), Some(nuke), &mut log);
        }
        for k in 0..30 {
            step(&mut o, &format!("put away {k}"), None, &mut log);
        }
    }
    if let Some(f) = dump {
        std::fs::write(f, log).unwrap();
    }
}
/// The words of the terrain damage state the last overlay sent, in order (TERRAIN DAMAGE, then ON or OFF), with their
/// opacities.
fn terrain_words(sent: &[horizon_mod_sdk::ui::Shape]) -> Vec<(String, u32)> {
    let mut v = Vec::new();
    let mut after = false;
    for sh in sent {
        if let horizon_mod_sdk::ui::Shape::Label((t, _, st)) = sh {
            if t == "TERRAIN DAMAGE" {
                after = true;
                v.push((t.clone(), st.color >> 24));
            } else if after && (t == "ON" || t == "OFF") {
                v.push((t.clone(), st.color >> 24));
                after = false;
            }
        }
    }
    v
}
/// The terrain damage state over the game: under the mark's name while it shows, under the countdown's words while the
/// designator charges (with the mark switched off too), right after a switch by command; every label on its backing,
/// on the screen and clear of the others, at every GUI size, for every laser's name.
#[test]
fn the_overlay_says_whether_the_land_is_damaged() {
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        let screen = Rect { x: m.left(), y: m.top(), w: m.w, h: m.h };
        let check = |o: &overlay::Overlay, what: &str| {
            for (k, l) in o.labs.iter().enumerate() {
                assert!(l.back.holds(&l.rect, 0.6), "{s:?} {what}: \"{}\" leaves its backing", l.text);
                assert!(Back::Rect(screen).holds(&l.rect, 0.0), "{s:?} {what}: \"{}\" off the screen", l.text);
                for q in &o.labs[k + 1..] {
                    assert!(apart(&l.rect, &q.rect, 0.3), "{s:?} {what}: \"{}\" and \"{}\" overlap", l.text, q.text);
                }
            }
        };
        for i in 0..LASERS.len() {
            for terrain in [true, false] {
                let want = if terrain { "ON" } else { "OFF" };
                for hud in [true, false] {
                    let what = format!("{} terrain {want} mark {hud}", LASERS[i].key);
                    let mark = hud.then_some(i);
                    let mut o = overlay::Overlay::default();
                    let mut last = None;
                    for _ in 0..40 {
                        last = o.frame(1.0 / 60.0, mark, terrain, None, m).or(last);
                    }
                    let words = terrain_words(&last.clone().unwrap_or_default());
                    if hud {
                        assert_eq!(words.iter().map(|w| w.0.as_str()).collect::<Vec<_>>(), ["TERRAIN DAMAGE", want], "{s:?} {what}: under the mark");
                        assert!(words.iter().all(|w| w.1 > 150), "{s:?} {what}: the mark's terrain words faint {words:?}");
                    } else {
                        assert!(words.is_empty(), "{s:?} {what}: terrain words with no mark");
                    }
                    check(&o, &format!("{what}, the mark"));
                    // charging: said under the countdown's words, at their full strength; the mark's own gone
                    o.aim(Some(0.5), Some(("BREACHING CRUST ....".into(), LASERS[i].rgb)));
                    let mut sent = Vec::new();
                    for _ in 0..40 {
                        sent = o.frame(1.0 / 60.0, mark, terrain, None, m).expect("the charge is drawn every frame");
                    }
                    let words = terrain_words(&sent);
                    let shown: Vec<_> = words.iter().filter(|w| w.1 > 3).collect();
                    assert_eq!(shown.iter().map(|w| w.0.as_str()).collect::<Vec<_>>(), ["TERRAIN DAMAGE", want], "{s:?} {what}: under the countdown {words:?}");
                    assert!(shown.iter().all(|w| w.1 == 255), "{s:?} {what}: the countdown's terrain words not at full strength");
                    check(&o, &format!("{what}, charging"));
                    // switched by command while charging: said at once
                    let sent = o.frame(1.0 / 60.0, mark, !terrain, None, m).expect("the charge is drawn every frame");
                    let other = if terrain { "OFF" } else { "ON" };
                    assert!(terrain_words(&sent).iter().any(|w| w.0 == other && w.1 == 255), "{s:?} {what}: not said at once after a switch");
                }
            }
        }
        // switched by command with only the mark showing: sent again at once
        let mut o = overlay::Overlay::default();
        for _ in 0..40 {
            o.frame(1.0 / 60.0, Some(0), true, None, m);
        }
        assert!(o.frame(1.0 / 60.0, Some(0), true, None, m).is_none(), "{s:?}: sent with nothing changed");
        let sent = o.frame(1.0 / 60.0, Some(0), false, None, m).expect("sent again as the switch changes");
        assert!(terrain_words(&sent).iter().any(|w| w.0 == "OFF"), "{s:?}: the mark not saying OFF");
    }
}

/// How strongly the last overlay sent says `text` (its label's opacity, 0 to 255), if it does.
fn overlay_label(sent: &[horizon_mod_sdk::ui::Shape], text: &str) -> Option<(u32, horizon_mod_sdk::ui::LabelStyle)> {
    sent.iter().find_map(|sh| match sh {
        horizon_mod_sdk::ui::Shape::Label((t, _, st)) if t == text => Some((st.color >> 24, *st)),
        _ => None,
    })
}
/// Over the game, what the player's view settings won't show of the loaded laser: on the mark's second line for about
/// four seconds after the laser is loaded, in the terrain line's place (one line at a time, each fading, the plate
/// easing out to the words before they come and back after they go, never a jump), then the terrain line again and
/// never the words again for that laser; under the countdown's words while the designator is held, as often as it
/// is; nothing at all with settings that show the strike. Every label on its backing, on the screen and clear of the
/// others at every frame, at every GUI size, in both wordings.
#[test]
fn the_mark_says_what_the_settings_wont_show_for_a_few_seconds() {
    use catalog::Far;
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        let screen = Rect { x: m.left(), y: m.top(), w: m.w, h: m.h };
        let check = |o: &overlay::Overlay, what: &str| {
            for (k, l) in o.labs.iter().enumerate() {
                assert!(l.back.holds(&l.rect, 0.6), "{s:?} {what}: \"{}\" leaves its backing {:?} at {:?}", l.text, l.back, l.rect);
                assert!(Back::Rect(screen).holds(&l.rect, 0.0), "{s:?} {what}: \"{}\" off the screen", l.text);
                for q in &o.labs[k + 1..] {
                    assert!(apart(&l.rect, &q.rect, 0.3), "{s:?} {what}: \"{}\" and \"{}\" overlap", l.text, q.text);
                }
            }
            if let Some(p) = o.plate {
                assert!(Back::Rect(screen).holds(&p, 0.0), "{s:?} {what}: the mark's plate off the screen");
            }
        };
        for (laser, far) in [("fold", Far::Needed), ("supervolcano", Far::Recommended), ("godly", Far::Recommended)] {
            let i = key(laser);
            let what = format!("{laser} {far:?}");
            let mut o = overlay::Overlay::default();
            o.far(Some(far));
            let mut last: Vec<horizon_mod_sdk::ui::Shape> = Vec::new();
            // (frame by frame from the mark's first: when the words are in, when the terrain line is back, how the
            // plate's width moves)
            let (mut first_in, mut last_in, mut back) = (None, None, None);
            let mut width: Option<f32> = None;
            let (mut widest, mut narrowest, mut step) = (0.0f32, f32::MAX, 0.0f32);
            for k in 0..(60.0 * (overlay::FAR_SECS + 4.0)) as usize {
                if let Some(sent) = o.frame(1.0 / 60.0, Some(i), true, None, m) {
                    validate(&sent, m, &format!("{what} frame {k}"));
                    last = sent;
                }
                check(&o, &format!("{what} frame {k}"));
                let t = k as f32 / 60.0;
                let said = overlay_label(&last, far.label()).map_or(0, |l| l.0);
                let terrain = overlay_label(&last, "TERRAIN DAMAGE").map_or(0, |l| l.0);
                assert!(said < 8 || terrain < 8, "{s:?} {what} at {t:.2} s: the words ({said}) over the terrain line ({terrain})");
                // (a mark coming in with the words to say never shows the terrain line first)
                assert!(terrain < 40 || first_in.is_some(), "{s:?} {what} at {t:.2} s: the terrain line ({terrain}) before the words");
                if said > 200 {
                    first_in.get_or_insert(t);
                    last_in = Some(t);
                }
                if first_in.is_some() && said == 0 && terrain > 150 {
                    back.get_or_insert(t);
                }
                if let Some(p) = o.plate {
                    // (it comes in with the mark at the name's width; from then on it only eases)
                    if let Some(w) = width
                        && k > 30
                    {
                        step = step.max((p.w - w).abs());
                    }
                    narrowest = narrowest.min(p.w);
                    width = Some(p.w);
                    widest = widest.max(p.w);
                }
            }
            // (the plate eases out to the words and back: no frame takes more than a tenth of the way)
            assert!(step <= 0.1 * (widest - narrowest) + 0.01, "{s:?} {what}: the mark's plate jumped {step} of the {} it widens by", widest - narrowest);
            let (first_in, last_in, back) = (first_in.expect("the words never came in"), last_in.unwrap(), back.expect("the terrain line never came back"));
            assert!(first_in < 1.2, "{s:?} {what}: the words in only at {first_in:.2} s");
            let shown = last_in - first_in;
            assert!((overlay::FAR_SECS - 0.4..=overlay::FAR_SECS + 0.4).contains(&shown), "{s:?} {what}: the words shown for {shown:.2} s");
            assert!(back < last_in + 1.0, "{s:?} {what}: the terrain line back only at {back:.2} s, the words gone at {last_in:.2}");
            // at rest again: the terrain line, the plate back at its width, nothing sent
            assert!(overlay_label(&last, far.label()).is_none(), "{s:?} {what}: still said");
            assert!(o.frame(1.0 / 60.0, Some(i), true, None, m).is_none(), "{s:?} {what}: sent with nothing changing");
            assert!((width.unwrap() - narrowest).abs() < 0.01, "{s:?} {what}: the plate stayed wide ({} of {narrowest} to {widest})", width.unwrap());
            // the designator put away and taken up again, the wheel opened and shut on the same laser: not said again
            for _ in 0..60 {
                o.frame(1.0 / 60.0, None, true, None, m);
            }
            for k in 0..200 {
                if let Some(sent) = o.frame(1.0 / 60.0, Some(i), true, None, m) {
                    assert!(overlay_label(&sent, far.label()).is_none(), "{s:?} {what}: said again at frame {k}");
                }
            }
            // held: the countdown says it, under its words and the terrain's, quieter than they are, at full strength
            o.aim(Some(0.5), Some(("BREACHING CRUST ....".into(), LASERS[i].rgb)));
            let mut sent = Vec::new();
            for k in 0..40 {
                sent = o.frame(1.0 / 60.0, Some(i), true, None, m).expect("the charge is drawn every frame");
                validate(&sent, m, &format!("{what} charging {k}"));
                check(&o, &format!("{what} charging {k}"));
            }
            let (a, st) = overlay_label(&sent, far.label()).expect("the countdown says it");
            assert_eq!(a, 255, "{s:?} {what}: the countdown's line faint");
            assert_eq!(st.color & 0xFF_FFFF, 0xE8B04A);
            let words = overlay_label(&sent, "BREACHING CRUST ....").unwrap().1;
            assert!(st.size <= words.size, "{s:?} {what}: louder than the countdown's words");
            // let go: gone with the countdown
            o.aim(None, None);
            for _ in 0..40 {
                if let Some(sh) = o.frame(1.0 / 60.0, Some(i), true, None, m) {
                    sent = sh;
                }
            }
            assert!(overlay_label(&sent, far.label()).is_none(), "{s:?} {what}: said after the designator was let go");
            // another laser loaded, with the same thing to say of it: said again, for it
            let j = key("tsunami");
            let mut said = false;
            for _ in 0..120 {
                if let Some(sh) = o.frame(1.0 / 60.0, Some(j), true, None, m) {
                    said |= overlay_label(&sh, far.label()).is_some_and(|l| l.0 > 200);
                }
                check(&o, &format!("{what} then the Tsunami"));
            }
            assert!(said, "{s:?} {what}: not said of the laser loaded next");
        }
        // settings that show the strike: never a word of it, on the mark or under the countdown
        let i = key("fold");
        let mut o = overlay::Overlay::default();
        o.far(None);
        for k in 0..400 {
            if k == 200 {
                o.aim(Some(0.5), Some(("ATTUNING ...".into(), LASERS[i].rgb)));
            }
            if let Some(sent) = o.frame(1.0 / 60.0, Some(i), true, None, m) {
                for f in [Far::Needed, Far::Recommended] {
                    assert!(overlay_label(&sent, f.label()).is_none(), "{s:?}: said with settings that show the strike");
                }
            }
        }
        // with the mark switched off: nothing over the hotbar, the countdown still says it
        let mut o = overlay::Overlay::default();
        o.far(Some(Far::Needed));
        for _ in 0..120 {
            assert!(o.frame(1.0 / 60.0, None, true, None, m).is_none_or(|sent| sent.is_empty()), "{s:?}: something drawn with the mark off");
        }
        o.aim(Some(0.3), Some(("ATTUNING ..".into(), LASERS[i].rgb)));
        let sent = o.frame(1.0 / 60.0, None, true, None, m).expect("the charge is drawn every frame");
        assert!(overlay_label(&sent, Far::Needed.label()).is_some(), "{s:?}: the countdown silent with the mark off");
        check(&o, "the mark off, charging");
    }
}
/// While the loaded laser's pass is still being built the mark's second line is LOADING's: what the settings won't
/// show is said once the pass is ready, for its few seconds, never both at once.
#[test]
fn the_far_terrain_line_waits_for_loading() {
    use catalog::Far;
    let m = gui((640.0, 360.0, 4.0));
    let fold = LASERS.iter().position(|l| l.key == "fold").unwrap();
    let far = Far::Needed;
    let mut o = overlay::Overlay::default();
    o.far(Some(far));
    let mut last = Vec::new();
    let mut t = 0.0;
    // six seconds of LOADING
    for k in 0..360 {
        t += 1.0 / 60.0;
        if let Some(sent) = o.frame(1.0 / 60.0, Some(fold), true, Some(overlay::Load { laser: fold, t, now: false }), m) {
            last = sent;
        }
        assert!(overlay_label(&last, far.label()).is_none_or(|l| l.0 < 8), "said while it loads (frame {k})");
    }
    assert!(overlay_label(&last, overlay::LOADING).is_some_and(|l| l.0 > 200));
    assert_eq!(o.far_o().1, overlay::FAR_SECS, "its seconds run while LOADING has the line");
    // ready: LOADING out, then the words, for their seconds
    let mut shown = 0;
    for k in 0..(60.0 * (overlay::FAR_SECS + 4.0)) as usize {
        if let Some(sent) = o.frame(1.0 / 60.0, Some(fold), true, None, m) {
            last = sent;
        }
        let said = overlay_label(&last, far.label()).map_or(0, |l| l.0);
        let loading = overlay_label(&last, overlay::LOADING).map_or(0, |l| l.0);
        assert!(said < 8 || loading < 8, "frame {k}: the words ({said}) over LOADING ({loading})");
        // (and the terrain line never shows between LOADING and the words: only once they have gone)
        let terrain = overlay_label(&last, "TERRAIN DAMAGE").map_or(0, |l| l.0);
        assert!(terrain < 40 || shown > 0, "frame {k}: the terrain line ({terrain}) between LOADING and the words");
        if said > 200 {
            shown += 1;
        }
    }
    let secs = shown as f32 / 60.0;
    assert!((overlay::FAR_SECS - 0.4..=overlay::FAR_SECS + 0.4).contains(&secs), "shown for {secs:.2} s after the load");
    assert!(overlay_label(&last, "TERRAIN DAMAGE").is_some_and(|l| l.0 > 150), "the terrain line not back");
}

/// Where to point at laser `i`'s blade (it must be in the class shown).
pub fn at_blade(u: &Uplink, i: usize) -> (f32, f32) {
    let n = u.mem.len();
    let j = u.mem.iter().position(|&k| k == i).expect("in the class shown");
    let (cx, cy, z) = u.wheel();
    let r = u.h.x * u.core_s + z * u.core_s * u.map.l(geo::GAP + geo::BW / 2.0);
    let a = mid(j, n).to_radians();
    (cx + a.cos() * r, cy + a.sin() * r)
}
pub fn centre(r: &Rect) -> (f32, f32) {
    (r.x + r.w / 2.0, r.y + r.h / 2.0)
}

/// Every label on its backing, on the screen, clear of the others and of every other group's solids; no blade under a
/// switch, an arrow or the plate.
fn audit(u: &Uplink, state: &str, out: &mut Vec<String>) {
    audit_geometry(u, state, out);
    let m = u.map;
    let screen = Rect { x: m.left(), y: m.top(), w: m.w, h: m.h };
    for (k, l) in u.labs.iter().enumerate() {
        if !l.back.holds(&l.rect, 0.6) {
            out.push(format!("{state}: \"{}\" leaves its backing {:?} at {:?}", l.text, l.back, l.rect));
        }
        if !Back::Rect(screen).holds(&l.rect, 0.0) {
            out.push(format!("{state}: \"{}\" off the screen", l.text));
        }
        for o in &u.labs[k + 1..] {
            if !apart(&l.rect, &o.rect, 0.3) {
                out.push(format!("{state}: \"{}\" and \"{}\" overlap", l.text, o.text));
            }
        }
        for (s, owner) in &u.solids {
            if *owner != l.owner && s.overlaps(&l.rect, 0.5) {
                out.push(format!("{state}: \"{}\" under {:?}", l.text, s));
            }
        }
    }
    for w in &u.wedges {
        let Back::Wedge { cx, cy, r0, r1, a0, a1 } = *w else { continue };
        for k in 0..=8 {
            let a = a0 + (a1 - a0) * k as f32 / 8.0;
            for r in [r0, r1] {
                let (x, y) = (cx + a.cos() * r, cy + a.sin() * r);
                let p = Rect { x, y, w: 0.0, h: 0.0 };
                if !Back::Rect(screen).holds(&p, 0.0) {
                    out.push(format!("{state}: a blade off the screen"));
                }
                for (s, owner) in &u.solids {
                    if matches!(owner, 2..=4) && s.holds(&p, -0.5) {
                        out.push(format!("{state}: a blade under {s:?}"));
                    }
                }
            }
        }
    }
}

/// The least gap between the wheel (its outer line, LOADED and the class's name on its orbit) and anything else, or the
/// screen's edge (stage pixels).
pub const CLEAR: f32 = 4.0;
/// The wheel's geometry clear of the plate, the arrows, the corner switches and the screen's edges by `CLEAR`, and the
/// plate wholly on the screen with room round it.
fn audit_geometry(u: &Uplink, state: &str, out: &mut Vec<String>) {
    let m = u.map;
    let g = m.l(CLEAR);
    let inner = Rect { x: m.left() + g, y: m.top() + g, w: m.w - 2.0 * g, h: m.h - 2.0 * g };
    let others: Vec<(Rect, &str)> = u
        .solids
        .iter()
        .filter_map(|(b, o)| match (b, o) {
            (Back::Rect(r), 2) => Some((*r, "the plate")),
            (Back::Rect(r), 3) => Some((*r, "an arrow")),
            (Back::Rect(r), 4) => Some((*r, "a corner switch")),
            _ => None,
        })
        .collect();
    // (the plate's own picture is a solid of the plate's too: only the outermost plate box is the plate)
    if let Some((cx, cy, r)) = u.rim {
        let ring = Rect { x: cx - r, y: cy - r, w: 2.0 * r, h: 2.0 * r };
        if !Back::Rect(inner).holds(&ring, 0.0) {
            out.push(format!("{state}: the wheel's outer line within {CLEAR} of the screen's edge ({ring:?})"));
        }
        for (o, what) in &others {
            let nx = cx.clamp(o.x, o.x + o.w);
            let ny = cy.clamp(o.y, o.y + o.h);
            if (nx - cx).hypot(ny - cy) < r + g {
                out.push(format!("{state}: the wheel's outer line within {CLEAR} of {what}"));
            }
        }
    } else if u.core_o > 0.5 && u.sheet_o < 0.01 {
        out.push(format!("{state}: no outer line drawn"));
    }
    for t in &u.on_orbit {
        if !Back::Rect(inner).holds(t, 0.0) {
            out.push(format!("{state}: a plate on the orbit within {CLEAR} of the screen's edge"));
        }
        for (o, what) in &others {
            if !apart(t, o, -g) {
                out.push(format!("{state}: a plate on the orbit within {CLEAR} of {what}"));
            }
        }
    }
    for (o, what) in &others {
        if *what == "the plate" && !Back::Rect(inner).holds(o, 0.0) {
            out.push(format!("{state}: the plate not wholly on the screen with room round it ({o:?})"));
        }
    }
}

fn audit_size(s: (f32, f32, f32)) -> Vec<String> {
    audit_size_with(s, None)
}
/// The same with the world drawn as `view` has it: the plate says of each laser the settings fall short of what they
/// won't show (`plate_far`), and of no other.
fn audit_size_with(s: (f32, f32, f32), view: Option<catalog::View>) -> Vec<String> {
    let m = gui(s);
    let mut out = Vec::new();
    let tag = match view {
        Some(v) => format!("{}x{}@{} drawn {} far {}", s.0, s.1, s.2, v.render, v.far),
        None => format!("{}x{}@{}", s.0, s.1, s.2),
    };
    let ctx = |loaded: usize| Ctx { view, ..ctx(loaded) };
    // (what the plate says of the settings is what the catalog says of the laser it shows, whole, in its words)
    let far = |u: &Uplink, c: &Ctx, i: usize, state: &str, out: &mut Vec<String>| {
        let want = plate_far(c, i).map(|f| f.label());
        let said = far_said(&u.labs);
        if said != want {
            out.push(format!("{state}: the plate says {said:?} of the settings, not {want:?}"));
        }
    };
    // every class, nothing pointed at; every laser pointed at
    for loaded in [LASERS.iter().position(|l| l.key == "nuke").unwrap()] {
        let mut c = ctx(loaded);
        let mut u = Uplink::open(&c, m);
        for g in 0..CLASSES.len() {
            u.set_group(g, 1.0);
            settle(&mut u, &c, m, Some((m.right() - 1.0, m.top() + 1.0)));
            audit(&u, &format!("{tag} {} none pointed", CLASSES[g]), &mut out);
            for i in catalog::members(g) {
                let p = at_blade(&u, i);
                settle(&mut u, &c, m, Some(p));
                assert_eq!(u.focus, Some(i), "{tag}: pointing at {}", LASERS[i].key);
                audit(&u, &format!("{tag} {} pointed", LASERS[i].key), &mut out);
                far(&u, &c, i, &format!("{tag} {} pointed", LASERS[i].key), &mut out);
            }
            // off the wheel again: the loaded laser's settings back
            settle(&mut u, &c, m, Some(background(m)));
            audit(&u, &format!("{tag} {} back off the wheel", CLASSES[g]), &mut out);
        }
        // a strike under way
        c.striking = true;
        settle(&mut u, &c, m, Some((m.right() - 1.0, m.top() + 1.0)));
        audit(&u, &format!("{tag} striking"), &mut out);
    }
    // every laser loaded
    for i in 0..LASERS.len() {
        let c = ctx(i);
        let mut u = Uplink::open(&c, m);
        settle(&mut u, &c, m, Some((m.right() - 1.0, m.top() + 1.0)));
        audit(&u, &format!("{tag} {} loaded", LASERS[i].key), &mut out);
        far(&u, &c, i, &format!("{tag} {} loaded", LASERS[i].key), &mut out);
    }
    // every laser loaded, its pass still being built: LOADING on its blade's plate and the wheel's plate
    for i in 0..LASERS.len() {
        let mut c = ctx(i);
        c.loading = Some(5.0);
        let mut u = Uplink::open(&c, m);
        settle(&mut u, &c, m, Some((m.right() - 1.0, m.top() + 1.0)));
        if !u.labs.iter().any(|l| l.text == overlay::LOADING && l.owner == 7) || u.labs.iter().any(|l| l.text == "LOADED") {
            out.push(format!("{tag} {} loading: its blade does not say so", LASERS[i].key));
        }
        audit(&u, &format!("{tag} {} loading", LASERS[i].key), &mut out);
    }
    // the settings page, a strike under way
    let mut c = ctx(0);
    c.striking = true;
    let mut u = Uplink::open(&c, m);
    settle(&mut u, &c, m, None);
    let b = u.hits.iter().find(|h| h.1 == Hit::Settings).map(|h| h.0).expect("the settings switch");
    let Back::Rect(r) = b else { panic!() };
    assert_eq!(u.click(centre(&r).0, centre(&r).1, &c), Act::Turned);
    settle(&mut u, &c, m, None);
    audit(&u, &format!("{tag} settings page"), &mut out);
    out
}

/// What the plate's labels say of the player's view settings: one of `catalog::Far`'s lines, whole, across the labels
/// it was wrapped onto.
pub fn far_said(labs: &[Lab]) -> Option<&'static str> {
    for f in [catalog::Far::Needed, catalog::Far::Recommended] {
        let want = f.label();
        for from in 0..labs.len() {
            let mut said = String::new();
            for l in &labs[from..] {
                if !said.is_empty() {
                    said.push(' ');
                }
                said.push_str(&l.text);
                if said == want {
                    return Some(want);
                }
                if !want.starts_with(&said) {
                    break;
                }
            }
        }
    }
    None
}

/// The layout with the player's view settings falling short: the game's own defaults (a render distance of 12, LOD
/// Distance off), where the Fold's plate says it needs LOD Distance and sixteen others' that it or a higher render
/// distance is recommended, and the far terrain on but short of the furthest strikes. Every laser pointed at and
/// loaded, at every GUI size: the line on the plate's backing, wrapped where the plate is narrow, clear of every other
/// label, and the wheel clear of the plate.
#[test]
fn the_layout_is_clean_with_the_far_terrain_warned_of() {
    let mut out = Vec::new();
    for s in SIZES {
        for view in [catalog::View { render: 12, far: 0 }, catalog::View { render: 12, far: 32 }] {
            out.extend(audit_size_with(s, Some(view)));
        }
    }
    out.dedup();
    assert!(out.is_empty(), "{} problems:\n{}", out.len(), out.iter().take(60).cloned().collect::<Vec<_>>().join("\n"));
    // the smallest GUI: its text whole, the line wrapped onto the plate and said in full
    let out = audit_size_with(SMALLEST, Some(catalog::View { render: 12, far: 0 }));
    let far_lines = |s: &&String| [catalog::Far::Needed, catalog::Far::Recommended].iter().any(|f| f.label().split(' ').any(|w| w.len() > 3 && s.contains(&format!("\"{w}"))));
    let bad: Vec<_> = out.iter().filter(|s| s.contains("off the screen") || s.contains("overlap") || s.contains("of the settings") || (s.contains("leaves its backing") && far_lines(s))).collect();
    assert!(bad.is_empty(), "{bad:#?}");
    // (and it takes no more from the smallest GUI's wheel than a line of the plate's height: no more names off their
    // blades or against the hub than without it)
    let plain = audit_size(SMALLEST);
    for kind in ["leaves its backing", "\" under ", "within", "not wholly", "a blade"] {
        let (was, now) = (plain.iter().filter(|s| s.contains(kind)).count(), out.iter().filter(|s| s.contains(kind)).count());
        assert!(now <= was, "the smallest GUI with the line: {now} of \"{kind}\", {was} without it");
    }
}

#[test]
fn the_layout_is_clean_at_every_gui_size() {
    let mut out = Vec::new();
    for s in SIZES {
        out.extend(audit_size(s));
    }
    out.dedup();
    assert!(out.is_empty(), "{} problems:\n{}", out.len(), out.iter().take(60).cloned().collect::<Vec<_>>().join("\n"));
}

/// The wheel keeps clear of the plate, the arrows, the corner switches and the screen's edges at every frame: as it
/// opens, and as the hub grows and shrinks from no rows to each laser's (three for the Downfall, the Mothership and the
/// Nuke) and back, in every class, with a laser with no settings loaded and with one with three, at every GUI size and
/// the smallest. The blades keep their size within a class (only the hub moves them) and the class's largest hub fits.
#[test]
fn the_wheel_keeps_clear_as_the_hub_grows() {
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let mut out = Vec::new();
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        let tag = format!("{}x{}@{}", s.0, s.1, s.2);
        for loaded in ["skybreak", "downfall", "nuke"] {
            let c = ctx(key(loaded));
            let mut u = Uplink::open(&c, m);
            for k in 0..60 {
                u.frame(1.0 / 60.0, &c, m, Some(background(m)));
                audit_geometry(&u, &format!("{tag} {loaded} loaded, opening frame {k}"), &mut out);
            }
            for g in 0..CLASSES.len() {
                u.set_group(g, 1.0);
                for k in 0..40 {
                    u.frame(1.0 / 60.0, &c, m, Some(background(m)));
                    audit_geometry(&u, &format!("{tag} {loaded} loaded, turning to {} frame {k}", CLASSES[g]), &mut out);
                }
                settle(&mut u, &c, m, Some(background(m)));
                let z = u.wheel().2;
                for i in catalog::members(g) {
                    let p = at_blade(&u, i);
                    for k in 0..50 {
                        u.frame(1.0 / 60.0, &c, m, Some(p));
                        audit_geometry(&u, &format!("{tag} {loaded} loaded, to {} frame {k} (wheel {:?}, plate top {:?})", LASERS[i].key, u.wheel(), u.plate_y.map(|p| p.1)), &mut out);
                    }
                    assert_eq!(u.focus, Some(i), "{tag}: pointing at {}", LASERS[i].key);
                    assert!((u.wheel().2 - z).abs() < 1e-3, "{tag}: the blades changed size pointing at {}", LASERS[i].key);
                    for k in 0..30 {
                        u.frame(1.0 / 60.0, &c, m, Some(background(m)));
                        audit_geometry(&u, &format!("{tag} {loaded} loaded, from {} frame {k} (wheel {:?}, plate top {:?})", LASERS[i].key, u.wheel(), u.plate_y.map(|p| p.1)), &mut out);
                    }
                }
            }
        }
    }
    out.dedup();
    assert!(out.is_empty(), "{} problems:\n{}", out.len(), out.iter().take(40).cloned().collect::<Vec<_>>().join("\n"));
}

#[test]
fn the_smallest_gui_keeps_its_text_whole() {
    let out = audit_size(SMALLEST);
    let bad: Vec<_> = out.iter().filter(|s| s.contains("off the screen") || s.contains("overlap")).collect();
    assert!(bad.is_empty(), "{bad:#?}");
}

/// The settings page is the hub opened out: its backing starts as the hub's circle and grows without a jump, nothing of
/// the page shows outside it at any frame, opening or going back, and going back ends on the wheel again.
#[test]
fn the_settings_page_opens_out_of_the_hub() {
    for s in SIZES {
        let m = gui(s);
        let c = ctx(0);
        let mut u = Uplink::open(&c, m);
        settle(&mut u, &c, m, None);
        let Some((Back::Rect(r), _)) = u.hits.iter().find(|h| h.1 == Hit::Settings).copied() else { panic!() };
        u.click(centre(&r).0, centre(&r).1, &c);
        let mut last: Option<Rect> = None;
        let mut check = |u: &Uplink, k: usize, what: &str, last: &mut Option<Rect>| {
            let Some(b) = u.sheet_rect else { return };
            if let Some(l) = *last {
                let d = (b.x - l.x).abs().max((b.y - l.y).abs()).max((b.w - l.w).abs()).max((b.h - l.h).abs());
                assert!(d < m.l(60.0), "{s:?} {what} frame {k}: the page's backing jumped {d}");
            } else {
                let hr = u.h.x * u.core_s + m.l(5.0);
                assert!((b.w - 2.0 * hr).abs() < m.l(50.0), "{s:?}: the page starts as the hub ({} against {})", b.w, 2.0 * hr);
            }
            *last = Some(b);
            for l in u.labs.iter().filter(|l| l.owner == 5) {
                assert!(Back::Rect(b).holds(&l.rect, 0.6), "{s:?} {what} frame {k}: \"{}\" outside the page's backing", l.text);
            }
        };
        for k in 0..90 {
            u.frame(1.0 / 60.0, &c, m, None);
            check(&u, k, "opening", &mut last);
        }
        assert!(u.rows_o > 0.95 && u.sheet_o > 0.99);
        let Some((Back::Rect(r), _)) = u.hits.iter().find(|h| h.1 == Hit::Back).copied() else { panic!("no BACK") };
        u.click(centre(&r).0, centre(&r).1, &c);
        for k in 0..120 {
            u.frame(1.0 / 60.0, &c, m, None);
            check(&u, k, "going back", &mut last);
        }
        assert!(u.sheet_o < 0.01 && u.blades.iter().all(|b| b.o > 0.9), "{s:?}: back on the wheel");
    }
}

/// A row's pill slides to the newly chosen cell: its position moves without a jump and comes to rest on the choice,
/// on the hub's band and on the settings page.
#[test]
fn the_pills_slide() {
    let m = gui((640.0, 360.0, 4.0));
    let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
    let mut c = ctx(nuke);
    let mut u = Uplink::open(&c, m);
    settle(&mut u, &c, m, None);
    let p = at_blade(&u, nuke);
    settle(&mut u, &c, m, Some(p));
    let row = rows_of(nuke)[0];
    let cell = |u: &Uplink, k: usize| match u.hits.iter().find(|h| h.1 == Hit::Opt(row, k, nuke)).copied() {
        Some((Back::Rect(r), _)) => r,
        _ => panic!("no cell {k}"),
    };
    let was = row.picked(&c, nuke);
    let to = if was == 0 { 1 } else { 0 };
    let target = cell(&u, to);
    assert!(matches!(u.click(target.x + 1.0, target.y + 1.0, &c), Act::Opt(..)));
    // (lib.rs sets it; here by hand)
    match row {
        Row::Sound(s) => c.blast_alt[s] = to == 1,
        _ => panic!("the Nuke's first row is its blast sound"),
    }
    let mut prev = u.pills.iter().find(|e| e.0 == 0).unwrap().1.x;
    for k in 0..60 {
        u.frame(1.0 / 60.0, &c, m, Some(p));
        let x = u.pills.iter().find(|e| e.0 == 0).unwrap().1.x;
        assert!((x - prev).abs() < target.w * 0.5, "frame {k}: the pill jumped {}", x - prev);
        prev = x;
    }
    assert!((prev - target.x).abs() < 0.5, "the pill at rest on the choice");
}

/// Off the wheel: a point on the background, clear of every control.
pub fn background(m: Map) -> (f32, f32) {
    (m.right() - 1.0, m.top() + 1.0)
}
/// The band's cells for laser `i`, as the last paint left them clickable: (row, choice, where).
fn band_cells(u: &Uplink, i: usize) -> Vec<(Row, usize, Rect)> {
    u.hits
        .iter()
        .filter_map(|h| match h {
            (Back::Rect(r), Hit::Opt(row, k, f)) if *f == i => Some((*row, *k, *r)),
            _ => None,
        })
        .collect()
}
/// The band shows laser `i`'s settings, every row's every choice clickable, and a click on one asks for that laser's
/// setting; or, for a laser with none, no band at all and the view at its full size.
fn band_is_for(u: &mut Uplink, c: &Ctx, i: usize, what: &str) {
    let rows = rows_of(i);
    let cells = band_cells(u, i);
    assert!(u.hits.iter().all(|h| !matches!(h.1, Hit::Opt(_, _, f) if f != i)), "{what}: another laser's settings in the band");
    if rows.is_empty() {
        assert_eq!(u.hub_for, None, "{what}: a band for a laser with no settings");
        assert!(cells.is_empty(), "{what}: cells for a laser with no settings");
        let (h, _, _) = u.hub_layout(0);
        assert!((u.h.x - h).abs() < u.map.l(1.0), "{what}: the hub not at its plain size");
        return;
    }
    assert_eq!(u.hub_for, Some(i), "{what}: the band for {}", LASERS[i].key);
    for row in &rows {
        for k in 0..row.count() {
            assert!(cells.iter().any(|e| e.0 == *row && e.1 == k), "{what}: {} choice {k} not clickable", row.label());
        }
    }
    let (row, k, r) = cells[cells.len() - 1];
    assert_eq!(u.click(r.x + r.w / 2.0, r.y + r.h / 2.0, c), Act::Opt(row, k, i), "{what}: a click on the band");
}

/// With nothing pointed at, the band is the loaded laser's: there as the wheel opens (arriving with it), back as the
/// cursor leaves the blades for the background, under the class turned to another one, after the settings page, in a
/// wheel opened again after a pick; and none for a laser with no settings or one the build can't play.
#[test]
fn the_loaded_lasers_settings_show_with_nothing_pointed() {
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        let bg = background(m);
        for i in 0..LASERS.len() {
            let tag = format!("{s:?} {} loaded", LASERS[i].key);
            let c = ctx(i);
            let mut u = Uplink::open(&c, m);
            // opening: the band is the loaded laser's from the first frame, its rows in while the wheel opens
            u.frame(1.0 / 60.0, &c, m, Some(bg));
            assert_eq!(u.hub_for, Some(i).filter(|&i| !rows_of(i).is_empty()), "{tag}: the band from the first frame");
            for _ in 0..30 {
                u.frame(1.0 / 60.0, &c, m, Some(bg));
            }
            if !rows_of(i).is_empty() {
                assert!(!band_cells(&u, i).is_empty(), "{tag}: the band not in by half a second");
            }
            settle(&mut u, &c, m, Some(bg));
            assert_eq!(u.focus, None);
            band_is_for(&mut u, &c, i, &format!("{tag}, opened"));
            assert!(u.need_o > QUIET_LINE * 0.9 && u.need_o < QUIET_LINE * 1.1, "{tag}: the quiet line from its blade ({})", u.need_o);
        }
        // pointed at another, then off to the background: back to the loaded laser's
        let (nuke, payload, rod) = (key("nuke"), key("payload"), key("rod"));
        let c = ctx(payload);
        let mut u = Uplink::open(&c, m);
        settle(&mut u, &c, m, Some(bg));
        assert_eq!(catalog::entry("nuke").class, u.group);
        let p = at_blade(&u, nuke);
        settle(&mut u, &c, m, Some(p));
        assert_eq!(u.hub_for, Some(nuke));
        assert!(u.need_o > 0.95);
        settle(&mut u, &c, m, Some(bg));
        band_is_for(&mut u, &c, payload, &format!("{s:?} back off the wheel"));
        // (the Payload in another class: the band, the view and the plate stay the loaded laser's, with no line)
        let rod_class = catalog::entry("rod").class;
        assert_ne!(rod_class, u.group);
        u.set_group(rod_class, 1.0);
        settle(&mut u, &c, m, Some(bg));
        let p = at_blade(&u, rod);
        settle(&mut u, &c, m, Some(p));
        assert_eq!(u.hub_for, Some(rod));
        settle(&mut u, &c, m, Some(bg));
        band_is_for(&mut u, &c, payload, &format!("{s:?} back off the wheel, the loaded laser in another class"));
        assert!(u.need_o < 0.02, "{s:?}: a line to a blade not the loaded laser's");
        // the settings page and back
        u.set_group(catalog::entry("payload").class, -1.0);
        settle(&mut u, &c, m, Some(bg));
        band_is_for(&mut u, &c, payload, &format!("{s:?} the class turned back"));
        let Some((Back::Rect(r), _)) = u.hits.iter().find(|h| h.1 == Hit::Settings).copied() else { panic!() };
        u.click(centre(&r).0, centre(&r).1, &c);
        settle(&mut u, &c, m, Some(centre(&r)));
        assert!(band_cells(&u, payload).is_empty(), "{s:?}: the band clickable under the page");
        let Some((Back::Rect(r), _)) = u.hits.iter().find(|h| h.1 == Hit::Back).copied() else { panic!("no BACK") };
        u.click(centre(&r).0, centre(&r).1, &c);
        settle(&mut u, &c, m, Some(bg));
        band_is_for(&mut u, &c, payload, &format!("{s:?} after the settings page"));
        // a pick, and the wheel opened again at once on the laser picked
        let p = at_blade(&u, payload);
        settle(&mut u, &c, m, Some(p));
        assert!(matches!(u.click(p.0, p.1, &c), Act::Load(_)));
        let c = ctx(nuke);
        let mut u = Uplink::open(&c, m);
        settle(&mut u, &c, m, Some(bg));
        band_is_for(&mut u, &c, nuke, &format!("{s:?} opened again after a pick"));
    }
    // a laser the build can't play: no band
    let fold = key("fold");
    crate::UNAVAILABLE.with(|u| *u.borrow_mut() = vec!["fold"]);
    let m = gui((640.0, 360.0, 4.0));
    let c = ctx(fold);
    let mut u = Uplink::open(&c, m);
    settle(&mut u, &c, m, Some(background(m)));
    band_is_for(&mut u, &c, fold, "a loaded laser the build can't play");
    crate::UNAVAILABLE.with(|u| u.borrow_mut().clear());
}

/// From the background into the hub across another laser's blade, quickly: the band never takes that laser's settings
/// and the loaded laser's stay, reachable and still, over the hub. Resting on the blade on the way makes it the one
/// pointed at, and over the hub it stays.
#[test]
fn a_blade_crossed_on_the_way_in_leaves_the_settings_alone() {
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let (nuke, payload) = (key("nuke"), key("payload"));
    for s in SIZES {
        let m = gui(s);
        let c = ctx(payload);
        let mut u = Uplink::open(&c, m);
        let bg = background(m);
        settle(&mut u, &c, m, Some(bg));
        assert_eq!(catalog::entry("nuke").class, u.group, "the Nuke and the Payload in one class");
        let blade = at_blade(&u, nuke);
        let (cx, cy, _) = u.wheel();
        // a straight sweep in over 0.1 s, through the Nuke's blade, to just inside the hub towards it
        let hub_in = (cx + (blade.0 - cx) * 0.3, cy + (blade.1 - cy) * 0.3);
        for k in 0..=6 {
            let t = k as f32 / 6.0;
            let p = (bg.0 + (blade.0 - bg.0) * t, bg.1 + (blade.1 - bg.1) * t);
            u.frame(1.0 / 60.0, &c, m, Some(p));
            assert_ne!(u.hub_for, Some(nuke), "{s:?} sweeping in, frame {k}: the band flipped to the Nuke");
        }
        for _ in 0..150 {
            u.frame(1.0 / 60.0, &c, m, Some(hub_in));
            assert_eq!(u.hub_for, Some(payload), "{s:?}: the band left the Payload over the hub");
        }
        assert_eq!(u.focus, None, "{s:?}: a blade only crossed stays pointed at");
        band_is_for(&mut u, &c, payload, &format!("{s:?} in over the hub"));
        // resting on the Nuke's blade, then into the hub: the Nuke's, and it stays
        settle(&mut u, &c, m, Some(bg));
        let blade = at_blade(&u, nuke);
        settle(&mut u, &c, m, Some(blade));
        assert_eq!(u.hub_for, Some(nuke));
        let (cx, cy, _) = u.wheel();
        let hub_in = (cx + (blade.0 - cx) * 0.3, cy + (blade.1 - cy) * 0.3);
        settle(&mut u, &c, m, Some(hub_in));
        assert_eq!(u.focus, Some(nuke), "{s:?}: the pointed laser stays over the hub");
        assert_eq!(u.hub_for, Some(nuke));
    }
}

/// Which lasers have never been fired: UNFIRED under the name of each such playable laser, inside its blade, at every
/// GUI size in every class (nothing fired yet, the most words; on the smallest the game allows, only where it fits); the arrows saying how many each next class has; the
/// plate's FIRED fact where it fits, never at the cost of another; nothing of it once every laser has been fired, and
/// nothing on a laser the build can't play. The layout audit holds in each.
#[test]
fn the_wheel_says_which_lasers_were_never_fired() {
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let words = |u: &Uplink| u.labs.iter().filter(|l| l.text == draw::UNFIRED).count();
    let counts = |u: &Uplink| u.labs.iter().filter(|l| l.text.ends_with(" UNFIRED")).map(|l| l.text.clone()).collect::<Vec<_>>();
    let has = |u: &Uplink, t: &str| u.labs.iter().any(|l| l.text == t);
    crate::UNAVAILABLE.with(|u| *u.borrow_mut() = vec!["fold"]);
    let mut out = Vec::new();
    let mut fired_shown = Vec::new();
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        let tag = format!("{}x{}@{}", s.0, s.1, s.2);
        for all_fired in [false, true] {
            let mut c = ctx(key("nuke"));
            if all_fired {
                c.fired = vec![3; LASERS.len()];
            }
            let mut u = Uplink::open(&c, m);
            for g in 0..CLASSES.len() {
                u.set_group(g, 1.0);
                settle(&mut u, &c, m, Some(background(m)));
                let want = if all_fired { 0 } else { c.unfired_in(g) };
                // (on the smallest GUI the game allows, where a blade may have no room for it, the word may go: never
                // the name)
                if *s == SMALLEST {
                    assert!(words(&u) <= want, "{tag} {}: UNFIRED words", CLASSES[g]);
                } else {
                    assert_eq!(words(&u), want, "{tag} {}: UNFIRED words (all fired {all_fired})", CLASSES[g]);
                }
                for l in u.labs.iter().filter(|l| l.text == draw::UNFIRED) {
                    assert!(matches!(l.back, Back::Wedge { .. }), "{tag}: UNFIRED off its blade");
                }
                let n = CLASSES.len();
                let mut want: Vec<String> = [(g + n - 1) % n, (g + 1) % n].iter().map(|&h| c.unfired_in(h)).filter(|&k| k > 0).map(|k| format!("{k} UNFIRED")).collect();
                let mut got = counts(&u);
                want.sort();
                got.sort();
                assert_eq!(got, want, "{tag} {}: the arrows' counts", CLASSES[g]);
                audit(&u, &format!("{tag} {} all fired {all_fired}", CLASSES[g]), &mut out);
                // the plate: FIRED and its value, or (where it doesn't fit) all four of the others
                if has(&u, "FIRED") {
                    assert!(has(&u, if all_fired { "3" } else { "never" }), "{tag}: the FIRED fact's value");
                    if g == 0 && !all_fired {
                        fired_shown.push(tag.clone());
                    }
                }
                assert!(["CRATER", "FLATTENS", "RUNS", "RANGE"].iter().all(|t| has(&u, t)), "{tag}: a fact dropped before FIRED");
            }
        }
    }
    crate::UNAVAILABLE.with(|u| u.borrow_mut().clear());
    out.dedup();
    let bad: Vec<_> = out.iter().filter(|o| !o.starts_with("320x240") || o.contains("off the screen") || o.contains("overlap")).collect();
    assert!(bad.is_empty(), "{} problems:\n{}", bad.len(), bad.iter().take(40).map(|s| s.as_str()).collect::<Vec<_>>().join("\n"));
    assert!(fired_shown.iter().any(|t| t.starts_with("1280x720")), "FIRED not on the plate at 1280x720: {fired_shown:?}");
    println!("FIRED on the plate at {fired_shown:?}");
}

/// The target view's reach eases from one strike's to the next's: no jump in it from frame to frame, its rings fading
/// in and out rather than appearing, and at rest the next strike's rings and nothing else.
#[test]
fn the_view_reach_eases_between_strikes() {
    let m = gui((640.0, 360.0, 4.0));
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let (a, b) = (key("payload"), key("downfall"));
    for (from, to) in [(a, b), (b, a)] {
        let c = ctx(from);
        let mut u = Uplink::open(&c, m);
        settle(&mut u, &c, m, None);
        assert!((u.ext.x.exp() - diagram::extent(LASERS[from].key)).abs() < 1.0);
        let mut last = u.ext.x;
        let mut rings = u.marks.clone();
        for k in 0..120 {
            u.focus = Some(to);
            u.frame(1.0 / 60.0, &c, m, None);
            assert!((u.ext.x - last).abs() < 0.12, "frame {k}: the reach jumped");
            last = u.ext.x;
            for &(mk, o) in &u.marks {
                let was = rings.iter().find(|r| r.0 == mk).map_or(0.0, |r| r.1);
                assert!((o - was).abs() < 0.2, "frame {k}: ring {mk} popped ({was} to {o})");
            }
            rings = u.marks.clone();
        }
        let want = diagram::marks(diagram::extent(LASERS[to].key));
        assert!((u.ext.x.exp() - diagram::extent(LASERS[to].key)).abs() < 2.0);
        assert_eq!(u.marks.iter().map(|r| r.0).collect::<Vec<_>>(), want.to_vec());
    }
}

/// The view's rings say their unit: one label with BLOCKS on it for every laser shown, however small the view (three
/// rows of settings shrink it), at every GUI size; and no ring's number is lost to make room for it.
#[test]
fn the_view_always_says_its_unit() {
    for s in SIZES {
        let m = gui(s);
        for i in 0..LASERS.len() {
            let c = ctx(i);
            let mut u = Uplink::open(&c, m);
            settle(&mut u, &c, m, Some(background(m)));
            let units: Vec<&str> = u.labs.iter().filter(|l| l.text.ends_with(" BLOCKS")).map(|l| l.text.as_str()).collect();
            assert_eq!(units.len(), 1, "{s:?} {}: the view's unit {units:?}", LASERS[i].key);
            // (every ring's number that is shown is there once, the unit's among them)
            let marks = diagram::marks(diagram::extent(LASERS[i].key));
            let shown: Vec<f32> = u.labs.iter().filter_map(|l| l.text.trim_end_matches(" BLOCKS").parse::<f32>().ok()).filter(|v| marks.contains(v)).collect();
            assert!(shown.len() >= 2, "{s:?} {}: rings labelled {shown:?}", LASERS[i].key);
            assert!(shown.contains(&marks[marks.len() - 1]) || units[0] != format!("{} BLOCKS", marks[marks.len() - 1] as i32), "{s:?} {}", LASERS[i].key);
        }
    }
}

/// The strike line never runs across a row of settings: none of its pieces over a row's name or a choice, for every
/// laser with settings pointed at, and loaded with nothing pointed at, at every GUI size; and it still reaches the
/// view's middle.
#[test]
fn the_strike_line_crosses_no_setting() {
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        for i in 0..LASERS.len() {
            if rows_of(i).is_empty() {
                continue;
            }
            for pointed in [true, false] {
                let c = ctx(i);
                let mut u = Uplink::open(&c, m);
                let cur = if pointed { at_blade(&u, i) } else { background(m) };
                settle(&mut u, &c, m, Some(cur));
                let what = format!("{s:?} {} {}", LASERS[i].key, if pointed { "pointed at" } else { "loaded" });
                assert!(!u.strike_segs.is_empty(), "{what}: no strike line");
                let (first, last) = u.band_labs;
                assert!(last > first, "{what}: no band");
                for l in &u.labs[first..last] {
                    let r = Rect { x: l.rect.x - 0.5, y: l.rect.y - 0.5, w: l.rect.w + 1.0, h: l.rect.h + 1.0 };
                    for &(a, b) in &u.strike_segs {
                        let left: f32 = super::draw::cut(a, b, &[r], 0.0).iter().map(|(p, q)| (q.0 - p.0).hypot(q.1 - p.1)).sum();
                        assert!(left > (b.0 - a.0).hypot(b.1 - a.1) - 0.01, "{what}: the strike line runs across \"{}\"", l.text);
                    }
                }
            }
        }
    }
}

/// LOADED runs straight, so its plate sits where the orbit runs flatter: towards the top or the foot of the wheel for
/// every laser loaded, never upright at the side by an arrow; one plate, with the class's name the only other one on
/// the orbit.
#[test]
fn loaded_sits_where_the_orbit_runs_flat() {
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        for i in 0..LASERS.len() {
            let c = ctx(i);
            let mut u = Uplink::open(&c, m);
            settle(&mut u, &c, m, Some(background(m)));
            let (cx, cy, _) = u.wheel();
            let tags: Vec<&Lab> = u.labs.iter().filter(|l| l.text == "LOADED").collect();
            assert_eq!(tags.len(), 1, "{s:?} {}: LOADED once", LASERS[i].key);
            let r = tags[0].rect;
            let (x, y) = (r.x + r.w / 2.0 - cx, r.y + r.h / 2.0 - cy);
            // (a class of seven, EARTH with the Unloading, has blades whose flatter end is itself near the side: there
            // LOADED is held to that end, never the other)
            let class = catalog::entry(LASERS[i].key).class;
            let members = catalog::members_of(class);
            let j = members.iter().position(|&k| k == i).unwrap();
            let (md, hd) = (mid(j, members.len()), half(members.len()));
            let flat_end = (md - hd).to_radians().sin().abs().max((md + hd).to_radians().sin().abs());
            let want = if flat_end > 0.75 { 0.6 } else { flat_end - 0.2 };
            assert!(y.abs() / x.hypot(y) > want, "{s:?} {}: LOADED at the wheel's side ({x}, {y})", LASERS[i].key);
        }
    }
}

/// Every choice of the band lies inside the hub, for every laser with settings, at every GUI size and the smallest:
/// none under a blade. At the sizes it is designed for each row is one line; on the smallest GUI a row too long for
/// the hub (the impact frames' four, the Fold's patterns) takes two, and its pill glides between them.
#[test]
fn the_bands_choices_stay_inside_the_hub() {
    let mut two_lines = 0;
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        for i in 0..LASERS.len() {
            let rows = rows_of(i);
            if rows.is_empty() {
                continue;
            }
            let mut c = ctx(i);
            let mut u = Uplink::open(&c, m);
            let cur = at_blade(&u, i);
            settle(&mut u, &c, m, Some(cur));
            let (cx, cy, _) = u.wheel();
            let hub = u.h.x * u.core_s;
            let cells = band_cells(&u, i);
            assert_eq!(cells.len(), rows.iter().map(|r| r.count()).sum::<usize>(), "{s:?} {}: every choice there", LASERS[i].key);
            for (row, k, r) in &cells {
                for (x, y) in [(r.x, r.y), (r.x + r.w, r.y), (r.x, r.y + r.h), (r.x + r.w, r.y + r.h)] {
                    assert!((x - cx).hypot(y - cy) <= hub, "{s:?} {}: {} choice {k} outside the hub", LASERS[i].key, row.label());
                }
            }
            for row in &rows {
                let ys: Vec<f32> = cells.iter().filter(|e| e.0 == *row).map(|e| e.2.y).collect();
                let lines = 1 + ys.windows(2).filter(|w| (w[1] - w[0]).abs() > 0.01).count();
                if *s != SMALLEST {
                    assert_eq!(lines, 1, "{s:?} {}: {} on one line", LASERS[i].key, row.label());
                } else if lines == 2 {
                    two_lines += 1;
                    if *row != Row::Impact {
                        continue;
                    }
                    // its pill from the first line's first choice to the second line's last: no jump, at rest on it
                    let (first, last) = (cells.iter().find(|e| e.0 == *row && e.1 == 0).unwrap().2, cells.iter().find(|e| e.0 == *row && e.1 == 3).unwrap().2);
                    let key = rows.iter().position(|r| r == row).unwrap() as u32;
                    c.impact = 0;
                    settle(&mut u, &c, m, Some(cur));
                    c.impact = 3;
                    let mut was = u.pills.iter().find(|e| e.0 == key).unwrap().3.x;
                    assert!(was.abs() < 0.05, "the pill on the first line");
                    for f in 0..90 {
                        u.frame(1.0 / 60.0, &c, m, Some(cur));
                        let now = u.pills.iter().find(|e| e.0 == key).unwrap().3.x;
                        assert!((now - was).abs() < first.h * 0.4, "{s:?} frame {f}: the pill jumped a line");
                        was = now;
                    }
                    assert!((was - (last.y - first.y)).abs() < 0.2, "the pill at rest on the second line");
                } else {
                    assert_eq!(lines, 1);
                }
            }
        }
    }
    assert!(two_lines >= 2, "the Rod's and the Convergence's impact frames, on the smallest GUI");
}

/// The plate says only what will happen to the player as the settings stand: no push, carry or swallow with KNOCKBACK
/// off, no swallow without terrain damage; every laser it says pushes or carries of has the KNOCKBACK switch in its
/// band, and no other; and switching it off on the wheel fades the words over, never cutting them.
#[test]
fn the_plate_says_only_what_will_happen() {
    use catalog::Effect;
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let mut c = ctx(key("nuke"));
    assert_eq!(plate_tag(&c, key("nuke")), "PUSHES YOU");
    assert_eq!(plate_tag(&c, key("worldeater")), "SWALLOWS YOU, PUSHES YOU, FLASHING LIGHT");
    assert_eq!(plate_tag(&c, key("payload")), "");
    c.terrain = false;
    assert_eq!(plate_tag(&c, key("worldeater")), "PUSHES YOU, FLASHING LIGHT");
    c.knock = false;
    assert_eq!(plate_tag(&c, key("nuke")), "");
    assert_eq!(plate_tag(&c, key("worldeater")), "FLASHING LIGHT");
    assert_eq!(plate_tag(&c, key("hurricane")), "FLASHING LIGHT");
    assert_eq!(plate_tag(&c, key("supercell")), "");
    assert_eq!(plate_tag(&c, key("earthquake")), "MOVES YOU");
    for (i, l) in LASERS.iter().enumerate() {
        let moved = catalog::entry(l.key).effects.iter().any(|e| matches!(e, Effect::Pushes | Effect::Carries | Effect::Swallows));
        assert_eq!(rows_of(i).contains(&Row::Knock), moved, "{}: KNOCKBACK in its band", l.key);
    }
    // on the wheel
    let m = gui((640.0, 360.0, 4.0));
    let nuke = key("nuke");
    let mut c = ctx(nuke);
    let mut u = Uplink::open(&c, m);
    settle(&mut u, &c, m, Some(background(m)));
    let says = |u: &Uplink| u.labs.iter().any(|l| l.text == "PUSHES YOU");
    assert!(says(&u));
    c.knock = false;
    u.frame(1.0 / 60.0, &c, m, Some(background(m)));
    assert!(says(&u), "the words fade, not cut");
    settle(&mut u, &c, m, Some(background(m)));
    assert!(!says(&u));
    c.knock = true;
    settle(&mut u, &c, m, Some(background(m)));
    assert!(says(&u));
}

/// The plate keeps its height whichever laser is shown and whatever its switches say, at every GUI size it is designed
/// for: nothing under the wheel jumps as the pointer moves along the blades.
#[test]
fn the_plate_keeps_its_height() {
    for s in SIZES {
        let m = gui(s);
        let mut first: Option<f32> = None;
        for i in 0..LASERS.len() {
            for knock in [true, false] {
                let mut c = ctx(i);
                c.knock = knock;
                let mut u = Uplink::open(&c, m);
                settle(&mut u, &c, m, Some(background(m)));
                let Some((Back::Rect(r), _)) = u.hits.iter().find(|h| h.1 == Hit::Plate).copied() else { panic!() };
                let h = *first.get_or_insert(r.h);
                assert!((r.h - h).abs() < 0.01, "{s:?} {}: the plate {} high, {h} for the others", LASERS[i].key, r.h);
            }
        }
    }
}

/// With the player's view settings falling short the plate still has one height whichever laser it shows, one that
/// needs LOD Distance, one better with it or one the line is not said of: it keeps the line's room for all while any
/// laser has it. With settings that show every strike it is exactly as tall as with the settings not known: no room
/// kept for a line nobody sees. The line costs the plate a line's height and no more, on the smallest GUI too, where
/// its long words are set across the plate's foot rather than on two lines of its narrow column.
#[test]
fn the_plate_keeps_its_height_with_the_far_terrain_warned_of() {
    let plate = |c: &Ctx, m: Map| -> f32 {
        let mut u = Uplink::open(c, m);
        settle(&mut u, c, m, Some(background(m)));
        let Some((Back::Rect(r), _)) = u.hits.iter().find(|h| h.1 == Hit::Plate).copied() else { panic!() };
        r.h
    };
    for s in SIZES.iter() {
        let m = gui(*s);
        let plain = plate(&ctx(0), m);
        let good = plate(&Ctx { view: Some(catalog::View { render: 12, far: 64 }), ..ctx(0) }, m);
        assert!((good - plain).abs() < 0.01, "{s:?}: room kept on the plate with settings that show every strike ({good} high, {plain} without)");
        for view in [catalog::View { render: 12, far: 0 }, catalog::View { render: 32, far: 0 }, catalog::View { render: 12, far: 32 }] {
            let mut first: Option<f32> = None;
            for i in 0..LASERS.len() {
                let h = plate(&Ctx { view: Some(view), ..ctx(i) }, m);
                let was = *first.get_or_insert(h);
                assert!((h - was).abs() < 0.01, "{s:?} {view:?} {}: the plate {h} high, {was} for the others", LASERS[i].key);
            }
            let h = first.unwrap();
            // (at most the line's own height more)
            let line = super::geo::LINE * m.size(super::geo::font::STAT_LABEL) + m.l(draw::FAR_GAP);
            assert!(h >= plain - 0.01 && h <= plain + line + 0.01, "{s:?} {view:?}: the plate {h} high with the line, {plain} without");
        }
    }
    // the smallest GUI: a line more and no more, the long words across the plate's foot rather than on two lines
    let m = gui(SMALLEST);
    let plain = plate(&ctx(0), m);
    let warned = plate(&Ctx { view: Some(catalog::View { render: 12, far: 0 }), ..ctx(0) }, m);
    let line = super::geo::LINE * m.size(super::geo::font::STAT_LABEL) + m.l(draw::FAR_GAP);
    assert!((warned - plain - line).abs() < 0.01, "{SMALLEST:?}: the plate {warned} high with the line, {plain} without");
}

/// The plate says what the player's view settings won't show of the laser it shows, and only that: nothing with the
/// settings not known or good, nothing of a small beam, nothing of a laser this game can't play. As the laser or the
/// settings change the words fade over with the facts, never cut.
#[test]
fn the_plate_says_what_the_settings_wont_show() {
    use catalog::{Far, View};
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let short = View { render: 12, far: 0 };
    let c = Ctx { view: Some(short), ..ctx(key("plasma")) };
    assert_eq!(plate_far(&c, key("fold")), Some(Far::Needed));
    assert_eq!(plate_far(&c, key("supervolcano")), Some(Far::Recommended));
    assert_eq!(plate_far(&c, key("plasma")), None);
    assert_eq!(plate_far(&ctx(0), key("fold")), None, "said with the settings not known");
    assert_eq!(plate_far(&Ctx { view: Some(View { render: 12, far: 64 }), ..ctx(0) }, key("fold")), None, "said with the far terrain on");
    crate::UNAVAILABLE.with(|u| *u.borrow_mut() = vec!["fold"]);
    assert_eq!(plate_far(&c, key("fold")), None, "said of a laser this game can't play");
    crate::UNAVAILABLE.with(|u| u.borrow_mut().clear());
    // on the wheel
    let m = gui((640.0, 360.0, 4.0));
    for (laser, want) in [("fold", Some(Far::Needed)), ("nuke", Some(Far::Recommended)), ("tsunami", Some(Far::Recommended)), ("payload", None), ("godly", None)] {
        let mut c = Ctx { view: Some(short), ..ctx(key(laser)) };
        let mut u = Uplink::open(&c, m);
        settle(&mut u, &c, m, Some(background(m)));
        assert_eq!(far_said(&u.labs), want.map(|f| f.label()), "{laser}");
        // the far terrain switched on in the game's options, the wheel still open: the words fade out
        c.view = Some(View { render: 12, far: 64 });
        u.frame(1.0 / 60.0, &c, m, Some(background(m)));
        assert_eq!(far_said(&u.labs), want.map(|f| f.label()), "{laser}: the words cut as the settings changed");
        settle(&mut u, &c, m, Some(background(m)));
        assert_eq!(far_said(&u.labs), None, "{laser}: said with the far terrain on");
        // and off again
        c.view = Some(short);
        settle(&mut u, &c, m, Some(background(m)));
        assert_eq!(far_said(&u.labs), want.map(|f| f.label()), "{laser}: back");
    }
    // from one laser to another: each says its own
    let c = Ctx { view: Some(short), ..ctx(key("fold")) };
    let mut u = Uplink::open(&c, m);
    settle(&mut u, &c, m, Some(background(m)));
    assert_eq!(far_said(&u.labs), Some(Far::Needed.label()));
    let p = at_blade(&u, key("supervolcano"));
    settle(&mut u, &c, m, Some(p));
    assert_eq!(u.focus, Some(key("supervolcano")));
    assert_eq!(far_said(&u.labs), Some(Far::Recommended.label()));
    let p = at_blade(&u, key("sinkhole"));
    settle(&mut u, &c, m, Some(p));
    assert_eq!(far_said(&u.labs), None, "the Sinkhole is seen whole at a render distance of 12");
    // the line is amber, in the small labels' size, on the plate's foot under the facts
    let p = at_blade(&u, key("fold"));
    settle(&mut u, &c, m, Some(p));
    let sent = u.frame(1.0 / 60.0, &c, m, Some(p));
    let (at, style) = sent
        .iter()
        .find_map(|sh| match sh {
            horizon_mod_sdk::ui::Shape::Label((t, p, st)) if t == Far::Needed.label() => Some((*p, *st)),
            _ => None,
        })
        .expect("the line");
    assert_eq!(style.color & 0xFF_FFFF, 0xE8B04A);
    assert!(style.color >> 24 > 240, "the line faint: {:x}", style.color);
    assert_eq!(style.size, m.size(super::geo::font::STAT_LABEL));
    let lowest = sent.iter().filter_map(|sh| match sh { horizon_mod_sdk::ui::Shape::Label((t, p, _)) if t == "CRATER" || t == "RANGE" => Some(p.y), _ => None }).fold(f32::MIN, f32::max);
    assert!(at.y > lowest + 8.0 * style.size, "the line not under the facts ({} against {lowest})", at.y);
}

/// A blade lit under the pointer is one a click loads: out to the same reach past the blades, and no further.
#[test]
fn a_lit_blade_is_one_a_click_loads() {
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        let c = ctx(nuke);
        for (out, lit) in [(REACH - 4.0, true), (REACH + 4.0, false)] {
            let mut u = Uplink::open(&c, m);
            settle(&mut u, &c, m, Some(background(m)));
            let (cx, cy, z) = u.wheel();
            let j = u.mem.iter().position(|&i| i == nuke).unwrap();
            let a = mid(j, u.mem.len()).to_radians();
            let r = u.h.x * u.core_s + z * m.l(geo::GAP + geo::BW) + m.l(out);
            let p = (cx + a.cos() * r, cy + a.sin() * r);
            // (clear of every control there)
            assert_eq!(u.hit(p.0, p.1), None, "{s:?}");
            settle(&mut u, &c, m, Some(p));
            assert_eq!(u.focus.is_some(), lit, "{s:?}: lit {out} past the blades");
            assert_eq!(u.click(p.0, p.1, &c), if lit { Act::Load(nuke) } else { Act::Nothing }, "{s:?}: a click {out} past the blades");
        }
    }
}

/// As the class turns, the pointer and a click go by the class coming in, where its blades will stand: a quick click
/// after a turn loads what the player is about to see there, never a laser of the class just left; and the wheel then
/// goes without the new class opening over it.
#[test]
fn a_click_as_the_class_turns_goes_by_the_class_coming_in() {
    let m = gui((640.0, 360.0, 4.0));
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let c = ctx(key("nuke"));
    let mut u = Uplink::open(&c, m);
    settle(&mut u, &c, m, Some(background(m)));
    let was = u.group;
    u.turn(1);
    let coming = catalog::members(u.group);
    assert!(!coming.contains(&key("nuke")));
    // three frames in (the old blades still shutting), at the top: where the coming class's first blade will stand
    let (cx, cy, z) = u.wheel();
    let top = (cx, cy - (u.h.x + z * m.l(geo::GAP + geo::BW / 2.0)));
    for _ in 0..3 {
        u.frame(1.0 / 60.0, &c, m, Some(top));
    }
    assert!(u.turning.is_some() && u.mem == catalog::members(was), "the class still turning");
    assert_eq!(u.focus, Some(coming[0]), "the pointer goes by the class coming in");
    assert_eq!(u.click(top.0, top.1, &c), Act::Load(coming[0]));
    for _ in 0..60 {
        u.frame(1.0 / 60.0, &c, m, Some(top));
    }
    assert!(u.finished() && u.blades.iter().all(|b| b.o < 0.05), "the wheel goes, no class opening over it");
}

/// `cut`: a line less what lies over rectangles.
#[test]
fn a_line_is_cut_where_it_crosses() {
    let r = |x: f32, y: f32, w: f32, h: f32| Rect { x, y, w, h };
    let len = |v: &[((f32, f32), (f32, f32))]| v.iter().map(|(p, q)| (q.0 - p.0).hypot(q.1 - p.1)).sum::<f32>();
    // clear of everything: whole
    assert_eq!(super::draw::cut((0.0, 0.0), (10.0, 0.0), &[r(0.0, 5.0, 10.0, 2.0)], 0.0).len(), 1);
    // straight through one: two pieces, the crossing gone
    let v = super::draw::cut((0.0, 0.0), (10.0, 0.0), &[r(4.0, -1.0, 2.0, 2.0)], 0.0);
    assert_eq!(v.len(), 2);
    assert!((len(&v) - 8.0).abs() < 1e-4);
    // two that overlap count once; a vertical line; a piece too short to draw is dropped
    let v = super::draw::cut((0.0, 0.0), (0.0, 10.0), &[r(-1.0, 2.0, 2.0, 3.0), r(-1.0, 4.0, 2.0, 3.0)], 0.0);
    assert!((len(&v) - 5.0).abs() < 1e-4);
    let v = super::draw::cut((0.0, 0.0), (10.0, 0.0), &[r(1.0, -1.0, 9.5, 2.0)], 3.0);
    assert!(v.is_empty());
    // ending inside one: only the way in is left
    let v = super::draw::cut((0.0, 0.0), (10.0, 10.0), &[r(5.0, 5.0, 10.0, 10.0)], 0.0);
    assert_eq!(v.len(), 1);
    assert!((v[0].1.0 - 5.0).abs() < 1e-4);
}

// ---- pictures: the shapes as SVG, for looking at offscreen --------------------------------------------------------
fn rgba(c: u32) -> String {
    format!("rgba({},{},{},{:.3})", (c >> 16) & 255, (c >> 8) & 255, c & 255, (c >> 24) as f32 / 255.0)
}
fn b64(d: &[u8]) -> String {
    const T: &[u8] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    let mut o = String::new();
    for c in d.chunks(3) {
        let n = (u32::from(c[0]) << 16) | (u32::from(*c.get(1).unwrap_or(&0)) << 8) | u32::from(*c.get(2).unwrap_or(&0));
        for k in 0..4 {
            o.push(if k <= c.len() { T[(n >> (18 - 6 * k) & 63) as usize] as char } else { '=' });
        }
    }
    o
}
fn esc(t: &str) -> String {
    t.replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;")
}
/// The shapes as an SVG of the screen (`m.scale` screen pixels a GUI pixel), over `bg` if given, darkened by `dim`.
pub fn svg_over(shapes: &[horizon_mod_sdk::ui::Shape], m: Map, bg: Option<&str>, dim: f32) -> String {
    use horizon_mod_sdk::ui::{Align, Draw, Shape};
    use std::fmt::Write;
    let (w, h) = (m.w * m.scale, m.h * m.scale);
    let mut s = format!(r#"<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" width="{w}" height="{h}" viewBox="{} {} {} {}">"#, -m.w / 2.0, -m.h / 2.0, m.w, m.h);
    if let Some(bg) = bg {
        let _ = write!(s, r#"<image href="data:image/jpeg;base64,{}" x="{}" y="{}" width="{}" height="{}" preserveAspectRatio="xMidYMid slice"/><rect x="{}" y="{}" width="{}" height="{}" fill="rgba(0,0,0,{dim})"/>"#, b64(&std::fs::read(bg).unwrap()), -m.w / 2.0, -m.h / 2.0, m.w, m.h, -m.w / 2.0, -m.h / 2.0, m.w, m.h);
    }
    let stroke = |st: &Option<horizon_mod_sdk::ui::Stroke>| match st {
        Some(st) => format!(r#" stroke="{}" stroke-width="{}"{}"#, rgba(st.color), st.width, if st.dash_on > 0.0 { format!(r#" stroke-dasharray="{} {}""#, st.dash_on, st.dash_off) } else { String::new() }),
        None => String::new(),
    };
    let mut gid = 0;
    for sh in shapes {
        match sh {
            Shape::Basic(Draw::Fill((r, c))) => {
                let _ = write!(s, r#"<rect x="{}" y="{}" width="{}" height="{}" fill="{}"/>"#, r.x, r.y, r.w, r.h, rgba(*c));
            }
            Shape::Basic(Draw::Item((_, model, p, k))) => {
                let _ = write!(s, r##"<rect x="{}" y="{}" width="{}" height="{}" fill="#888"><title>{model}</title></rect>"##, p.x, p.y, 16.0 * k, 16.0 * k);
            }
            Shape::Basic(_) => {}
            Shape::Sector((sec, ci, co, st)) => {
                let (cx, cy) = (sec.center.x, sec.center.y);
                let fill = if ci == co {
                    rgba(*ci)
                } else {
                    gid += 1;
                    let off = if sec.outer > 0.0 { sec.inner / sec.outer } else { 0.0 };
                    let _ = write!(s, r#"<defs><radialGradient id="g{gid}" gradientUnits="userSpaceOnUse" cx="{cx}" cy="{cy}" r="{}"><stop offset="{off}" stop-color="{}"/><stop offset="1" stop-color="{}"/></radialGradient></defs>"#, sec.outer, rgba(*ci), rgba(*co));
                    format!("url(#g{gid})")
                };
                let d = if sec.end - sec.start >= std::f32::consts::TAU - 1e-3 {
                    let (o, i) = (sec.outer, sec.inner);
                    format!("M{} {cy}A{o} {o} 0 1 1 {} {cy}A{o} {o} 0 1 1 {} {cy}Z{}", cx + o, cx - o, cx + o, if i > 0.0 { format!("M{} {cy}A{i} {i} 0 1 0 {} {cy}A{i} {i} 0 1 0 {} {cy}Z", cx + i, cx - i, cx + i) } else { String::new() })
                } else {
                    let p = |a: f32, r: f32| (cx + a.cos() * r, cy + a.sin() * r);
                    let large = if sec.end - sec.start > std::f32::consts::PI { 1 } else { 0 };
                    let (a, b, c2, d2) = (p(sec.start, sec.outer), p(sec.end, sec.outer), p(sec.end, sec.inner), p(sec.start, sec.inner));
                    format!("M{} {}A{o} {o} 0 {large} 1 {} {}L{} {}A{i} {i} 0 {large} 0 {} {}Z", a.0, a.1, b.0, b.1, c2.0, c2.1, d2.0, d2.1, o = sec.outer, i = sec.inner)
                };
                let _ = write!(s, r#"<path d="{d}" fill="{fill}" fill-rule="evenodd"{}/>"#, stroke(st));
            }
            Shape::Line((pts, st, closed)) => {
                let ps: Vec<String> = pts.iter().map(|p| format!("{},{}", p.x, p.y)).collect();
                let _ = write!(s, r#"<{} points="{}" fill="none" stroke-linejoin="round" stroke-linecap="round"{}/>"#, if *closed { "polygon" } else { "polyline" }, ps.join(" "), stroke(&Some(*st)));
            }
            Shape::Fan((_, rim, _, rc)) => {
                let ps: Vec<String> = rim.iter().map(|p| format!("{},{}", p.x, p.y)).collect();
                let _ = write!(s, r#"<polygon points="{}" fill="{}"/>"#, ps.join(" "), rgba(*rc));
            }
            Shape::Rounded((r, rad, fill, st)) => {
                let _ = write!(s, r#"<rect x="{}" y="{}" width="{}" height="{}" rx="{rad}" fill="{}"{}/>"#, r.x, r.y, r.w.max(0.0), r.h.max(0.0), rgba(*fill), stroke(st));
            }
            Shape::Image((name, r, tint, rad)) => {
                let file = name.strip_prefix("orbital:item/").map(|n| format!("{}/../orbital-laser-mod/assets/orbital/textures/item/{n}.png", env!("CARGO_MANIFEST_DIR")));
                match file.filter(|f| std::path::Path::new(f).exists()) {
                    Some(f) => {
                        let _ = write!(s, r#"<image href="data:image/png;base64,{}" x="{}" y="{}" width="{}" height="{}" preserveAspectRatio="xMidYMid slice" opacity="{:.3}" style="image-rendering:pixelated"/>"#, b64(&std::fs::read(&f).unwrap()), r.x, r.y, r.w, r.h, (*tint >> 24) as f32 / 255.0);
                    }
                    None => {
                        let _ = write!(s, r#"<rect x="{}" y="{}" width="{}" height="{}" rx="{rad}" fill="rgba(120,120,120,{:.3})"/>"#, r.x, r.y, r.w, r.h, (*tint >> 24) as f32 / 510.0);
                    }
                }
            }
            Shape::Label((t, p, st)) => {
                let k = (st.size * m.scale).round().max(1.0) / m.scale;
                let w = 6.0 * k * t.chars().count() as f32;
                let x = match st.align {
                    Align::Left => p.x,
                    Align::Center => p.x - w / 2.0,
                    Align::Right => p.x - w,
                };
                let _ = write!(s, r#"<text x="{x}" y="{}" font-family="monospace" font-weight="bold" font-size="{}" textLength="{}" lengthAdjust="spacingAndGlyphs" fill="{}">{}</text>"#, p.y + 7.0 * k, 9.0 * k, w - k, rgba(st.color), esc(t));
            }
        }
    }
    s.push_str("</svg>");
    s
}

/// `UPLINK_PICS=DIR cargo test --lib uplink::tests::pictures -- --ignored`: the wheel in every state at each GUI size
/// (`UPLINK_SIZES=1280x720,320x240` picks sizes, `UPLINK_ONLY=settings,mark` states by a part of their name), as SVG and
/// PNG (with ImageMagick), for looking at without the game: the opening, each class, a laser with no rows of settings
/// and with one, two and three, the ships' swatches, one the build can't play, the loaded laser in another class, a
/// strike under way, terrain off, LOADING, the settings page (opening, at rest, typing), and over the game the mark,
/// the charge and NO TARGET IN RANGE.
#[test]
#[ignore]
fn pictures() {
    let dir = std::env::var("UPLINK_PICS").unwrap_or_else(|_| "/tmp/uplink".into());
    std::fs::create_dir_all(&dir).unwrap();
    let bg = std::env::var("UPLINK_BG").ok();
    let only = std::env::var("UPLINK_SIZES").ok();
    let names = std::env::var("UPLINK_ONLY").ok();
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let wanted = |name: &str| names.as_ref().is_none_or(|o| o.split(',').any(|x| name.contains(x)));
    let write = |tag: &str, name: &str, shapes: &[horizon_mod_sdk::ui::Shape], m: Map, dim: f32| {
        let file = format!("{dir}/{tag}-{name}");
        std::fs::write(format!("{file}.svg"), svg_over(shapes, m, bg.as_deref(), dim)).unwrap();
        let _ = std::process::Command::new("magick").args([format!("{file}.svg"), format!("{file}.png")]).status();
    };
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let tag = format!("{}x{}", s.0, s.1);
        if only.as_ref().is_some_and(|o| !o.split(',').any(|x| x == tag)) {
            continue;
        }
        let m = gui(*s);
        // (a name, the laser loaded, the laser whose class is shown, the laser pointed at, a strike under way, terrain)
        let states: [(&str, &str, &str, Option<&str>, bool, bool); 19] = [
            ("class-beams", "nuke", "plasma", None, false, true),
            ("class-orbit", "nuke", "rod", None, false, true),
            ("class-bombs", "nuke", "nuke", None, false, true),
            ("class-storms", "nuke", "tsunami", None, false, true),
            ("class-earth", "nuke", "fold", None, false, true),
            ("rows0-skybreak", "nuke", "skybreak", Some("skybreak"), false, true),
            ("rows1-carpetbomb", "nuke", "carpetbomb", Some("carpetbomb"), false, true),
            ("rows2-payload", "nuke", "payload", Some("payload"), false, true),
            ("rows3-nuke", "nuke", "nuke", Some("nuke"), false, true),
            ("rows2-rod", "plasma", "rod", Some("rod"), false, true),
            ("rows2-fold", "plasma", "fold", Some("fold"), false, true),
            ("rows2-worldeater", "plasma", "worldeater", Some("worldeater"), false, true),
            ("ship-mothership", "downfall", "mothership", Some("mothership"), false, true),
            ("ship-downfall", "downfall", "downfall", None, false, true),
            ("big-planetkiller", "plasma", "planetkiller", Some("planetkiller"), false, true),
            ("striking", "colossi", "colossi", None, true, true),
            ("striking-rows3", "nuke", "nuke", Some("nuke"), true, false),
            ("terrain-off", "sixstars", "sixstars", Some("sixstars"), false, false),
            ("tsunami", "hurricane", "tsunami", Some("tsunami"), false, true),
        ];
        for (name, loaded, class, point, striking, terrain) in states {
            if !wanted(name) {
                continue;
            }
            let mut c = ctx(key(loaded));
            c.striking = striking;
            c.terrain = terrain;
            let mut u = Uplink::open(&c, m);
            settle(&mut u, &c, m, Some(background(m)));
            u.set_group(catalog::entry(class).class, 1.0);
            settle(&mut u, &c, m, Some(background(m)));
            let cur = point.map(|p| at_blade(&u, key(p))).unwrap_or(background(m));
            settle(&mut u, &c, m, Some(cur));
            let shapes = u.frame(1.0 / 60.0, &c, m, Some(cur));
            write(&tag, name, &shapes, m, 0.55);
        }
        // the wheel opening, frame by frame
        if wanted("opening") {
            let c = ctx(key("nuke"));
            let mut u = Uplink::open(&c, m);
            for k in 1..=40 {
                let shapes = u.frame(1.0 / 60.0, &c, m, Some(background(m)));
                if [2, 5, 9, 14, 20, 30].contains(&k) {
                    write(&tag, &format!("opening{k:02}"), &shapes, m, 0.55);
                }
            }
        }
        // a laser the build can't play, pointed at
        if wanted("unavailable") {
            crate::UNAVAILABLE.with(|u| *u.borrow_mut() = vec!["fold", "earthquake"]);
            let c = ctx(key("plasma"));
            let mut u = Uplink::open(&c, m);
            u.set_group(catalog::entry("fold").class, 1.0);
            settle(&mut u, &c, m, Some(background(m)));
            let cur = at_blade(&u, key("fold"));
            settle(&mut u, &c, m, Some(cur));
            let shapes = u.frame(1.0 / 60.0, &c, m, Some(cur));
            write(&tag, "unavailable", &shapes, m, 0.55);
            crate::UNAVAILABLE.with(|u| u.borrow_mut().clear());
        }
        // LOADING while the loaded laser's pass is built. Over the game: the sign easing in after a moment, at rest
        // at three moments of its arc, with the mark switched off, a second laser taking the first's place, and easing
        // out into the mark as the pass is ready. On the wheel opened meanwhile: the loaded blade and the plate.
        if wanted("loading") {
            let (we, sky) = (key("worldeater"), key("skybreak"));
            let mut o = overlay::Overlay::default();
            let mut last = Vec::new();
            let mut t = 0.0;
            let mut run = |o: &mut overlay::Overlay, n: usize, mark: Option<usize>, laser: Option<usize>, t: &mut f32, last: &mut Vec<horizon_mod_sdk::ui::Shape>| {
                for _ in 0..n {
                    *t += 1.0 / 60.0;
                    let load = laser.map(|laser| overlay::Load { laser, t: *t, now: false });
                    if let Some(sh) = o.frame(1.0 / 60.0, mark, true, load, m) {
                        *last = sh;
                    }
                }
            };
            // (the mark of the laser before, then the pick)
            run(&mut o, 60, Some(we), None, &mut t, &mut last);
            t = 0.0;
            for (frames, name) in [(22, "loading-game-0.37s-moment"), (6, "loading-game-0.47s-in"), (12, "loading-game-0.67s-in"), (80, "loading-game-2s"), (600, "loading-game-12s"), (1810, "loading-game-42s")] {
                run(&mut o, frames, Some(we), Some(we), &mut t, &mut last);
                write(&tag, name, &last, m, 0.0);
            }
            // a second pick while it loads: the Sky Breaks takes its place
            t = 0.0;
            for (frames, name) in [(4, "loading-second-pick-04"), (5, "loading-second-pick-09"), (7, "loading-second-pick-16"), (60, "loading-second-pick-rest")] {
                run(&mut o, frames, Some(sky), Some(sky), &mut t, &mut last);
                write(&tag, name, &last, m, 0.0);
            }
            // its pass ready: LOADING eases out, the mark's terrain line back
            for (frames, name) in [(4, "loading-ready-04"), (8, "loading-ready-12"), (40, "loading-ready-rest")] {
                run(&mut o, frames, Some(sky), None, &mut t, &mut last);
                write(&tag, name, &last, m, 0.0);
            }
            // with the mark switched off (SHOW LOADED LASER off): the sign alone, then nothing
            let mut o = overlay::Overlay::default();
            t = 0.0;
            run(&mut o, 240, None, Some(we), &mut t, &mut last);
            write(&tag, "loading-mark-off", &last, m, 0.0);
            // the designator pressed as it loads: said at once
            let mut o = overlay::Overlay::default();
            for _ in 0..8 {
                if let Some(sh) = o.frame(1.0 / 60.0, None, true, Some(overlay::Load { laser: sky, t: 0.05, now: true }), m) {
                    last = sh;
                }
            }
            write(&tag, "loading-pressed-0.13s", &last, m, 0.0);
            // the wheel opened while it loads: nothing pointed, then another laser pointed at
            let mut c = ctx(we);
            c.loading = Some(6.0);
            let mut u = Uplink::open(&c, m);
            settle(&mut u, &c, m, Some(background(m)));
            let shapes = u.frame(1.0 / 60.0, &c, m, Some(background(m)));
            write(&tag, "loading-wheel", &shapes, m, 0.55);
            let cur = at_blade(&u, key("fold"));
            settle(&mut u, &c, m, Some(cur));
            let shapes = u.frame(1.0 / 60.0, &c, m, Some(cur));
            write(&tag, "loading-wheel-other-pointed", &shapes, m, 0.55);
            // (and built: LOADED again)
            c.loading = None;
            for k in 1..=40 {
                let shapes = u.frame(1.0 / 60.0, &c, m, Some(background(m)));
                if [6, 40].contains(&k) {
                    write(&tag, &format!("loading-wheel-ready{k:02}"), &shapes, m, 0.55);
                }
            }
        }
        // what the player's view settings won't show (`UPLINK_ONLY=lod`). On the wheel, at the game's defaults (a
        // render distance of 12, LOD Distance off): the Fold's plate (needs it), the Supervolcano's and the Nuke's
        // (recommended), the Plasma's (nothing said). Over the game: the mark as the line comes in, at rest, as it
        // goes and after; the countdown with it, in both wordings.
        if wanted("lod") {
            let short = catalog::View { render: 12, far: 0 };
            for (name, loaded, point) in [("lod-needed-fold", "plasma", "fold"), ("lod-recommended-supervolcano", "plasma", "supervolcano"), ("lod-recommended-nuke", "nuke", "nuke"), ("lod-none-plasma", "plasma", "plasma"), ("lod-recommended-worldeater", "plasma", "worldeater")] {
                let c = Ctx { view: Some(short), ..ctx(key(loaded)) };
                let mut u = Uplink::open(&c, m);
                settle(&mut u, &c, m, Some(background(m)));
                u.set_group(catalog::entry(point).class, 1.0);
                settle(&mut u, &c, m, Some(background(m)));
                let cur = at_blade(&u, key(point));
                settle(&mut u, &c, m, Some(cur));
                let shapes = u.frame(1.0 / 60.0, &c, m, Some(cur));
                write(&tag, name, &shapes, m, 0.55);
            }
            // (the same plate with settings that show every strike, to lay beside it)
            let c = Ctx { view: Some(catalog::View { render: 12, far: 64 }), ..ctx(key("plasma")) };
            let mut u = Uplink::open(&c, m);
            u.set_group(catalog::entry("fold").class, 1.0);
            settle(&mut u, &c, m, Some(background(m)));
            let cur = at_blade(&u, key("fold"));
            settle(&mut u, &c, m, Some(cur));
            let shapes = u.frame(1.0 / 60.0, &c, m, Some(cur));
            write(&tag, "lod-good-settings-fold", &shapes, m, 0.55);
            for (laser, far, words) in [("fold", catalog::Far::Needed, "ATTUNING ..."), ("supervolcano", catalog::Far::Recommended, "BREACHING CRUST ...")] {
                let i = key(laser);
                let mut o = overlay::Overlay::default();
                o.far(Some(far));
                let mut last = Vec::new();
                let mut run = |o: &mut overlay::Overlay, n: usize, last: &mut Vec<horizon_mod_sdk::ui::Shape>| {
                    for _ in 0..n {
                        if let Some(sh) = o.frame(1.0 / 60.0, Some(i), true, None, m) {
                            *last = sh;
                        }
                    }
                };
                for (frames, at) in [(6, "0.10s"), (9, "0.25s"), (9, "0.40s"), (9, "0.55s"), (87, "2s"), (168, "4.8s"), (12, "5.0s"), (12, "5.2s"), (60, "6.2s-after")] {
                    run(&mut o, frames, &mut last);
                    write(&tag, &format!("lod-mark-{laser}-{at}"), &last, m, 0.0);
                }
                o.aim(Some(0.6), Some((words.to_string(), LASERS[i].rgb)));
                run(&mut o, 30, &mut last);
                write(&tag, &format!("lod-charge-{laser}"), &last, m, 0.0);
            }
        }
        // the settings page: opening out of the hub, at rest, a strike under way, its fields with the keyboard
        if wanted("settings") {
            let mut c = ctx(key("nuke"));
            let mut u = Uplink::open(&c, m);
            settle(&mut u, &c, m, Some(background(m)));
            let Some((Back::Rect(r), _)) = u.hits.iter().find(|h| h.1 == Hit::Settings).copied() else { panic!() };
            u.click(r.x + 2.0, r.y + 2.0, &c);
            for k in 1..=30 {
                let shapes = u.frame(1.0 / 60.0, &c, m, Some(background(m)));
                if [3, 6, 10, 16, 24].contains(&k) {
                    write(&tag, &format!("settings-open{k:02}"), &shapes, m, 0.55);
                }
            }
            settle(&mut u, &c, m, Some(background(m)));
            let shapes = u.frame(1.0 / 60.0, &c, m, Some(background(m)));
            write(&tag, "settings", &shapes, m, 0.55);
            let at = |u: &Uplink, h: Hit| match u.hits.iter().find(|e| e.1 == h).copied() {
                Some((Back::Rect(r), _)) => centre(&r),
                _ => panic!("no {h:?}"),
            };
            let p = at(&u, Hit::FlyField);
            u.click(p.0, p.1, &c);
            u.typing = Some("12.5".into());
            settle(&mut u, &c, m, Some(p));
            let shapes = u.frame(1.0 / 60.0, &c, m, Some(p));
            write(&tag, "settings-typing-speed", &shapes, m, 0.55);
            let p = at(&u, Hit::SeedField);
            u.click(p.0, p.1, &c);
            c.striking = true;
            c.locked = true;
            c.terrain = false;
            c.fly = 12.0;
            c.lite = true;
            settle(&mut u, &c, m, Some(p));
            let shapes = u.frame(1.0 / 60.0, &c, m, Some(p));
            write(&tag, "settings-typing-seed-striking", &shapes, m, 0.55);
        }
        // over the game: the mark, the charge with its words, the fire, NO TARGET IN RANGE
        if wanted("mark") {
            for (name, laser) in [("mark-nuke", "nuke"), ("mark-skybreak", "skybreak")] {
                let i = key(laser);
                let mut o = overlay::Overlay::default();
                let mut last = Vec::new();
                let run = |o: &mut overlay::Overlay, n: usize, last: &mut Vec<horizon_mod_sdk::ui::Shape>| {
                    for _ in 0..n {
                        if let Some(sh) = o.frame(1.0 / 60.0, Some(i), true, None, m) {
                            *last = sh;
                        }
                    }
                };
                run(&mut o, 60, &mut last);
                write(&tag, name, &last, m, 0.0);
                o.aim(Some(0.6), Some((if laser == "nuke" { "DESIGNATING ...".to_string() } else { "STRAINING THE SKY ...".to_string() }, LASERS[i].rgb)));
                run(&mut o, 30, &mut last);
                write(&tag, &format!("{name}-charge"), &last, m, 0.0);
                o.fired();
                run(&mut o, 12, &mut last);
                write(&tag, &format!("{name}-fired"), &last, m, 0.0);
                o.say("NO TARGET IN RANGE", 0xC9CED8);
                run(&mut o, 40, &mut last);
                write(&tag, &format!("{name}-no-target"), &last, m, 0.0);
            }
        }
    }
}

/// `cargo test --release --lib uplink::tests::frame_cost -- --ignored --nocapture`: a frame's shapes and time natively,
/// pointed at the Nuke (three rows), with the class turning.
#[test]
#[ignore]
fn frame_cost() {
    let m = gui((640.0, 360.0, 4.0));
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let c = ctx(key("nuke"));
    let mut u = Uplink::open(&c, m);
    settle(&mut u, &c, m, None);
    let p = at_blade(&u, key("nuke"));
    settle(&mut u, &c, m, Some(p));
    let t = std::time::Instant::now();
    let mut n = 0;
    for k in 0..600 {
        if k % 100 == 50 {
            u.turn(1);
        }
        n += u.frame(1.0 / 60.0, &c, m, Some(p)).len();
    }
    let per = t.elapsed().as_secs_f64() / 600.0;
    let pts: usize = u.frame(1.0 / 60.0, &c, m, Some(p)).iter().map(|s| match s { horizon_mod_sdk::ui::Shape::Line((p, ..)) | horizon_mod_sdk::ui::Shape::Fan((_, p, ..)) => p.len(), _ => 1 }).sum();
    println!("frame: {:.1} us natively, {} shapes on average, {} points now", per * 1e6, n / 600, pts);
}

/// What the overlay last sent says: a label's opacity (0 to 255), if it is there.
fn says(sent: &[horizon_mod_sdk::ui::Shape], text: &str) -> Option<u32> {
    sent.iter().find_map(|sh| match sh {
        horizon_mod_sdk::ui::Shape::Label((t, _, st)) if t == text => Some(st.color >> 24),
        _ => None,
    })
}
/// The loading ring in what the overlay sent: its arc's start and sweep (the sector that is not a whole ring).
fn ring_arc(sent: &[horizon_mod_sdk::ui::Shape]) -> Option<(f32, f32)> {
    sent.iter().find_map(|sh| match sh {
        horizon_mod_sdk::ui::Shape::Sector((sec, ..)) if sec.end - sec.start < std::f32::consts::TAU - 0.01 => Some((sec.start, sec.end - sec.start)),
        _ => None,
    })
}
/// Frames of the overlay with a pass loading for `secs` more seconds from `t` (none: no load), each checked sane, every
/// label on its backing and on the screen; what each sent.
fn load_frames(o: &mut overlay::Overlay, m: Map, mark: Option<usize>, laser: Option<usize>, t: &mut f32, secs: f32, now: bool, what: &str) -> Vec<Vec<horizon_mod_sdk::ui::Shape>> {
    let screen = Rect { x: m.left(), y: m.top(), w: m.w, h: m.h };
    let mut out = Vec::new();
    let mut last = Vec::new();
    for k in 0..(secs * 60.0).round() as usize {
        *t += 1.0 / 60.0;
        let load = laser.map(|laser| overlay::Load { laser, t: *t, now });
        if let Some(sh) = o.frame(1.0 / 60.0, mark, true, load, m) {
            validate(&sh, m, &format!("{what} frame {k}"));
            for l in &o.labs {
                assert!(l.back.holds(&l.rect, 0.6), "{what} frame {k}: \"{}\" leaves its backing", l.text);
                assert!(Back::Rect(screen).holds(&l.rect, 0.0), "{what} frame {k}: \"{}\" off the screen", l.text);
            }
            for (i, l) in o.labs.iter().enumerate() {
                for q in &o.labs[i + 1..] {
                    assert!(apart(&l.rect, &q.rect, 0.3), "{what} frame {k}: \"{}\" and \"{}\" overlap", l.text, q.text);
                }
            }
            last = sh;
        }
        out.push(last.clone());
    }
    out
}

/// A load shorter than a moment is never said: no LOADING, no ring, the mark as it was. One just past the moment is
/// said for long enough to read and never blinks: its opacity only rises, then only falls, a small step a frame.
#[test]
fn a_load_of_a_moment_never_flashes() {
    let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        for mark in [Some(nuke), None] {
            let mut o = overlay::Overlay::default();
            let mut t = 0.0;
            load_frames(&mut o, m, mark, None, &mut t, 0.5, false, "before");
            t = 0.0;
            let mut sent = load_frames(&mut o, m, mark, Some(nuke), &mut t, overlay::MOMENT - 0.05, false, "a short load");
            sent.extend(load_frames(&mut o, m, mark, None, &mut t, 1.0, false, "after a short load"));
            assert!(sent.iter().all(|f| says(f, overlay::LOADING).is_none() && ring_arc(f).is_none()), "{s:?}: a load under a moment was said");
            assert_eq!(o.load_o(), 0.0);
            // just past the moment: said, read, gone
            t = 0.0;
            let mut sent = load_frames(&mut o, m, mark, Some(nuke), &mut t, overlay::MOMENT + 0.05, false, "a load just past a moment");
            sent.extend(load_frames(&mut o, m, mark, None, &mut t, 2.5, false, "after it"));
            let a: Vec<u32> = sent.iter().map(|f| says(f, overlay::LOADING).unwrap_or(0)).collect();
            let peak = a.iter().position(|&x| x == *a.iter().max().unwrap()).unwrap();
            assert!(a[peak] >= 250, "{s:?}: it never came in whole ({})", a[peak]);
            assert!(a[..=peak].windows(2).all(|w| w[1] >= w[0]) && a[peak..].windows(2).all(|w| w[1] <= w[0]), "{s:?}: LOADING blinked {a:?}");
            assert!(a.windows(2).all(|w| w[0].abs_diff(w[1]) <= 48), "{s:?}: LOADING popped {a:?}");
            assert!(a.iter().filter(|&&x| x >= 200).count() >= 30, "{s:?}: too short to read {a:?}");
            assert_eq!(*a.last().unwrap(), 0, "{s:?}: still said at the end");
            assert_eq!(o.load_o(), 0.0);
        }
    }
}

/// A load of many seconds: the plate names the laser and says LOADING under its name, its ring's arc turning at one
/// steady speed and never growing (nothing that looks like progress), for as long as it lasts; it stands clear of the
/// held item's name over the hotbar; with the mark on it keeps its place and size as LOADING gives way to the terrain
/// line, and with the mark off it shows all the same and nothing is left once the pass is ready.
#[test]
fn loading_names_the_laser_and_turns_steadily_until_the_pass_is_ready() {
    use std::f32::consts::TAU;
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        for i in 0..LASERS.len() {
            for mark in [Some(i), None] {
                let mut o = overlay::Overlay::default();
                let mut t = 0.0;
                load_frames(&mut o, m, mark, None, &mut t, 0.5, false, "before");
                let before = o.plate;
                t = 0.0;
                load_frames(&mut o, m, mark, Some(i), &mut t, 1.5, false, "coming in");
                let sent = load_frames(&mut o, m, mark, Some(i), &mut t, if i == 0 { 45.0 } else { 2.0 }, false, "loading");
                let what = format!("{s:?} {} mark {}", LASERS[i].key, mark.is_some());
                for f in &sent {
                    assert_eq!(says(f, overlay::LOADING), Some(255), "{what}: LOADING not whole");
                    assert_eq!(says(f, LASERS[i].title), Some(255), "{what}: the laser not named");
                    assert!(says(f, "TERRAIN DAMAGE").is_none(), "{what}: the terrain line under LOADING");
                }
                // the arc: one sweep, one speed
                let arcs: Vec<(f32, f32)> = sent.iter().map(|f| ring_arc(f).expect("the ring's arc")).collect();
                let step = TAU / overlay::TURN / 60.0;
                for w in arcs.windows(2) {
                    assert!((w[1].1 - TAU * overlay::ARC).abs() < 1e-3, "{what}: the arc's length changed");
                    let d = (w[1].0 - w[0].0).rem_euclid(TAU);
                    assert!((d - step).abs() < 0.02, "{what}: the arc turned {d} in a frame, not {step}");
                }
                // clear of the held item's name (59 GUI pixels over the foot, its backdrop two more)
                let b = o.plate.expect("the plate");
                assert!(b.y + b.h <= m.bottom() - 62.0, "{what}: the plate over the held item's name");
                if mark.is_some() {
                    assert_eq!(before.map(|r| (r.x, r.y, r.w, r.h)), Some((b.x, b.y, b.w, b.h)), "{what}: the plate moved as LOADING came");
                }
                // ready: it eases out; the mark's own line back in its place, or nothing left
                let sent = load_frames(&mut o, m, mark, None, &mut t, 2.0, false, "ready");
                let a: Vec<u32> = sent.iter().map(|f| says(f, overlay::LOADING).unwrap_or(0)).collect();
                assert!(a.windows(2).all(|w| w[1] <= w[0] && w[0] - w[1] <= 48), "{what}: LOADING did not ease out {a:?}");
                assert_eq!(*a.last().unwrap(), 0);
                let end = sent.last().unwrap();
                if mark.is_some() {
                    assert_eq!(says(end, "TERRAIN DAMAGE").map(|a| a > 190), Some(true), "{what}: the terrain line not back");
                    assert_eq!(o.plate.map(|r| (r.x, r.y, r.w, r.h)), Some((b.x, b.y, b.w, b.h)), "{what}: the plate moved as LOADING went");
                    assert!(ring_arc(end).is_none(), "{what}: the ring left over");
                } else {
                    assert!(end.is_empty(), "{what}: {} shapes left with the mark off", end.len());
                }
            }
        }
    }
}

/// The designator pressed while a pass loads: LOADING at once, however short the wait so far.
#[test]
fn the_designator_pressed_says_loading_at_once() {
    let fold = LASERS.iter().position(|l| l.key == "fold").unwrap();
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        for mark in [Some(fold), None] {
            let mut o = overlay::Overlay::default();
            let mut t = 0.0;
            load_frames(&mut o, m, mark, None, &mut t, 0.5, false, "before");
            t = 0.0;
            let sent = load_frames(&mut o, m, mark, Some(fold), &mut t, 0.2, true, "pressed");
            assert!(o.load_o() > 0.9, "{s:?}: {} of LOADING a fifth of a second after the press", o.load_o());
            assert!(says(sent.last().unwrap(), overlay::LOADING).is_some_and(|a| a > 200));
        }
    }
}

/// Another laser loaded while the first's pass is still being built takes its place on the sign: LOADING stays whole,
/// the first's name goes and the second's comes, never one over the other, and soon only the second's.
#[test]
fn a_second_laser_takes_the_firsts_place_on_the_sign() {
    let (a, b) = (LASERS.iter().position(|l| l.key == "worldeater").unwrap(), LASERS.iter().position(|l| l.key == "rod").unwrap());
    for s in SIZES.iter().chain([SMALLEST].iter()) {
        let m = gui(*s);
        for mark in [true, false] {
            let mut o = overlay::Overlay::default();
            let mut t = 0.0;
            load_frames(&mut o, m, mark.then_some(a), Some(a), &mut t, 3.0, false, "the first");
            t = 0.0;
            let sent = load_frames(&mut o, m, mark.then_some(b), Some(b), &mut t, 1.0, false, "the second");
            for f in &sent {
                assert_eq!(says(f, overlay::LOADING), Some(255), "{s:?}: LOADING dipped as the second took over");
                assert!(ring_arc(f).is_some());
                assert!(says(f, LASERS[a].title).is_none() || says(f, LASERS[b].title).is_none(), "{s:?}: both names at once");
            }
            let soon = &sent[20];
            assert!(says(soon, LASERS[a].title).is_none() && says(soon, LASERS[b].title).is_some_and(|x| x > 200), "{s:?}: the second not named a third of a second on");
        }
    }
}

/// The wheel opened while the loaded laser's pass is being built: its blade's plate on the orbit says LOADING (not
/// LOADED) and so does the plate, in once the wait has lasted a moment; the wheel takes clicks all the while (another
/// laser's blade loads it); and once the pass is ready LOADED is back.
#[test]
fn the_wheel_says_loading_on_the_blade_and_the_plate_and_stays_usable() {
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    for s in SIZES {
        let m = gui(s);
        let nuke = key("nuke");
        let mut c = ctx(nuke);
        let mut u = Uplink::open(&c, m);
        // a load of under a moment: LOADED as ever
        c.loading = Some(0.1);
        settle(&mut u, &c, m, Some(background(m)));
        let texts = |u: &Uplink| -> Vec<String> { u.labs.iter().map(|l| l.text.clone()).collect() };
        assert!(texts(&u).iter().any(|t| t == "LOADED") && !texts(&u).iter().any(|t| t == overlay::LOADING), "{s:?}: a short load said");
        assert_eq!(u.load_o(), 0.0);
        // of seconds: LOADING on the orbit and on the plate
        c.loading = Some(4.0);
        settle(&mut u, &c, m, Some(background(m)));
        let said = u.labs.iter().filter(|l| l.text == overlay::LOADING).count();
        assert_eq!(said, 2, "{s:?}: LOADING on the blade's plate and the wheel's plate ({:?})", texts(&u));
        assert!(!texts(&u).iter().any(|t| t == "LOADED"), "{s:?}: LOADED while it loads");
        assert!(u.load_o() > 0.99);
        // another laser pointed at: the plate is that laser's; the loaded blade still says LOADING
        let p = at_blade(&u, key("payload"));
        settle(&mut u, &c, m, Some(p));
        assert_eq!(u.labs.iter().filter(|l| l.text == overlay::LOADING).count(), 1, "{s:?}: {:?}", texts(&u));
        // usable: a click on that blade loads it
        assert_eq!(u.click(p.0, p.1, &c), Act::Load(key("payload")), "{s:?}: the wheel took no click while loading");
        // ready: LOADED again
        let mut u = Uplink::open(&c, m);
        settle(&mut u, &c, m, Some(background(m)));
        c.loading = None;
        settle(&mut u, &c, m, Some(background(m)));
        assert!(texts(&u).iter().any(|t| t == "LOADED") && !texts(&u).iter().any(|t| t == overlay::LOADING), "{s:?}: still LOADING once ready");
        assert_eq!(u.load_o(), 0.0);
    }
}

/// `geo::place` answers exactly what the search it replaced does (`geo::place_slow`, which tries every offset in
/// turn): every laser's name in its blade, in every class size, with the UNFIRED line and without, at every share of
/// the ring the wheel is ever drawn at, at every GUI size and a few odd ones. And it tries few offsets doing so.
#[test]
fn place_is_the_slow_search() {
    let odd = [(500.0, 281.0, 3.0), (1920.0, 1080.0, 1.0), (2560.0, 1440.0, 1.0), (711.0, 400.0, 5.0)];
    let (mut n_all, mut worst) = (0u64, 0u64);
    for s in SIZES.into_iter().chain([SMALLEST]).chain(odd) {
        let m = gui(s);
        let mut fonts = geo::Fonts::default();
        fonts.at(m);
        for g in 0..CLASSES.len() {
            let mem = catalog::members(g);
            for n in [mem.len(), 4, 5, 6] {
                for (j, &i) in mem.iter().enumerate().take(n) {
                    for unfired in [false, true] {
                        for step in 0..=13 {
                            let zp = (Z_LOW * 32.0).floor() / 32.0 + step as f32 / 32.0;
                            if zp > 1.0 {
                                continue;
                            }
                            let r0 = m.l(geo::BASE) + zp * m.l(geo::GAP);
                            let sub = unfired.then(|| (draw::UNFIRED, m.size(geo::font::LOADED)));
                            let args = (mid(j, n).to_radians(), half(n).to_radians(), r0, r0 + zp * m.l(geo::BW), zp * m.l(48.0), m.size(geo::font::BLADE));
                            crate::meter::reset();
                            let fast = geo::place(&mut fonts, &m, LASERS[i].title, args.0, args.1, args.2, args.3, args.4, args.5, sub);
                            let cost = crate::meter::spent();
                            let slow = geo::place_slow(&mut fonts, &m, LASERS[i].title, args.0, args.1, args.2, args.3, args.4, args.5, sub);
                            assert_eq!(fast, slow, "{s:?}: {} as blade {j} of {n}, unfired {unfired}, the ring at {zp}", LASERS[i].key);
                            n_all += 1;
                            worst = worst.max(cost);
                            assert!(cost < 60_000, "{s:?}: {} as blade {j} of {n}, unfired {unfired}, the ring at {zp}: placing it counted {cost}", LASERS[i].key);
                        }
                    }
                }
            }
        }
    }
    println!("{n_all} placings the same; the dearest counted {worst}");
}

/// What a frame of the wheel did, as a test can count it: what it counted on the meter, how many times it asked the
/// allocator for memory, how many label widths it asked the game for, its shapes and how many of them stood from the
/// frame before. The shapes are handed back as lib.rs hands them back (`Uplink::recycle`).
#[derive(Clone, Copy, Debug, Default)]
struct Cost {
    meter: u64,
    allocs: u64,
    widths: u64,
    shapes: usize,
    stood: usize,
}
impl Cost {
    fn max(self, o: Cost) -> Cost {
        Cost { meter: self.meter.max(o.meter), allocs: self.allocs.max(o.allocs), widths: self.widths.max(o.widths), shapes: self.shapes.max(o.shapes), stood: self.stood.min(o.stood) }
    }
}
fn costed(u: &mut Uplink, c: &Ctx, m: Map, cursor: Option<(f32, f32)>, dt: f32) -> Cost {
    let asked = crate::sdk::fake::with(|w| w.widths_asked);
    crate::meter::reset();
    let before = crate::mem::allocs();
    let shapes = u.frame(dt, c, m, cursor);
    let allocs = crate::mem::allocs() - before;
    let cost = Cost { meter: crate::meter::spent(), allocs, widths: crate::sdk::fake::with(|w| w.widths_asked) - asked, shapes: shapes.len(), stood: u.stood };
    u.recycle(shapes);
    cost
}
/// The most a frame of the wheel at rest may count on the meter and ask the allocator for; and the same for a frame
/// of a wheel in motion (opening, a blade newly pointed at, the class turning, the hub growing). Each is about a
/// quarter over what the wheel does now (at rest 202,000 and 220 at most over every laser and GUI size; in motion
/// 421,000 and 540). In the game a frame's fuel runs at one to one and a half times what the meter counts (the fork's
/// `mod_soak` plays the real mod: some 0.2 M at rest and 0.7 M at most in motion, of a frame's 10 M); an allocation
/// is a few hundred instructions. The wheel as first built spent 1.3 M at rest and up to 6.5 M in motion.
const REST_METER: u64 = 260_000;
const REST_ALLOCS: u64 = 290;
const MOVING_METER: u64 = 560_000;
const MOVING_ALLOCS: u64 = 720;

/// A frame of the wheel is cheap, and stays so: at rest (every laser loaded, at every GUI size) it asks the game for no
/// label's width, makes under `REST_ALLOCS` allocations, counts under `REST_METER` on the meter and leaves at least
/// half its shapes standing from the frame before (all but the odd frame in which a line of the survey grid comes
/// into the view or leaves it); in motion (as it opens, as each blade of its class is pointed at, as the class turns)
/// it stays under `MOVING_METER` and `MOVING_ALLOCS`. What would break this: something measured or formatted again
/// every frame, a search or a table made in a frame, a part of the picture that stands still but is not left standing
/// (`Pen::keep`).
#[test]
fn a_frame_of_the_wheel_is_cheap() {
    // (the target views are made a tick at a time, ahead of the wheel: as after the first second in a world)
    while warm() {}
    let mut worst = (Cost { stood: usize::MAX, ..Default::default() }, Cost::default());
    for s in SIZES {
        let m = gui(s);
        let tag = format!("{}x{}@{}", s.0, s.1, s.2);
        for loaded in 0..LASERS.len() {
            // (every other laser with the game's own view settings, a render distance of 12 and LOD Distance off: the
            // plate's line about them, where it is said, costs a label)
            let c = Ctx { view: (loaded % 2 == 0).then_some(catalog::View { render: 12, far: 0 }), ..ctx(loaded) };
            let name = LASERS[loaded].key;
            let mut u = Uplink::open(&c, m);
            let moving = |cost: Cost, what: &str| {
                assert!(cost.meter <= MOVING_METER, "{tag} {name} {what}: a frame counted {} on the meter ({cost:?})", cost.meter);
                assert!(cost.allocs <= MOVING_ALLOCS, "{tag} {name} {what}: a frame made {} allocations ({cost:?})", cost.allocs);
            };
            // opening, frames of uneven lengths
            for k in 0..120 {
                let cost = costed(&mut u, &c, m, Some(background(m)), [1.0 / 60.0, 1.0 / 144.0, 0.03][k % 3]);
                moving(cost, "opening");
                worst.1 = worst.1.max(cost);
            }
            // at rest: some seconds on, nothing moves but the survey grid (a line of it now and then comes into the view
            // or leaves it, and for that one frame the parts drawn over it are made again)
            for k in 0..400 {
                costed(&mut u, &c, m, Some(background(m)), [1.0 / 60.0, 1.0 / 144.0, 0.03, 0.1][k % 4]);
            }
            let mut standing = 0;
            for k in 0..60 {
                let cost = costed(&mut u, &c, m, Some(background(m)), [1.0 / 60.0, 1.0 / 144.0, 0.03][k % 3]);
                assert_eq!(cost.widths, 0, "{tag} {name} at rest: label widths asked of the game again ({cost:?})");
                moving(cost, "at rest");
                if cost.stood * 2 >= cost.shapes {
                    standing += 1;
                    assert!(cost.allocs <= REST_ALLOCS, "{tag} {name} at rest: a frame made {} allocations ({cost:?})", cost.allocs);
                    assert!(cost.meter <= REST_METER, "{tag} {name} at rest: a frame counted {} on the meter ({cost:?})", cost.meter);
                    worst.0 = worst.0.max(cost);
                }
            }
            assert!(standing >= 54, "{tag} {name} at rest: only {standing} frames of 60 left half their shapes standing");
            // each blade of its class pointed at, then the class turned and back
            if loaded % 4 == 0 || rows(loaded).len() == 3 {
                for i in u.mem.clone() {
                    let p = at_blade(&u, i);
                    for _ in 0..25 {
                        let cost = costed(&mut u, &c, m, Some(p), 1.0 / 60.0);
                        moving(cost, "pointing");
                        worst.1 = worst.1.max(cost);
                    }
                }
                for dir in [1, -1] {
                    u.turn(dir);
                    for _ in 0..45 {
                        let cost = costed(&mut u, &c, m, Some(background(m)), 1.0 / 60.0);
                        moving(cost, "turning");
                        worst.1 = worst.1.max(cost);
                    }
                }
            }
        }
    }
    println!("at rest, the most of each over every laser and GUI (the least left standing): {:?}\nin motion: {:?}", worst.0, worst.1);
}

/// The backdrop's share (`veil`, what lib.rs gives the game as the blur and the dim under the wheel): none as the
/// wheel opens, coming in with it by no more a frame than the opening's own ease takes, never falling while the wheel
/// is up, and whole within half a second; from a pick or the leaving it holds for the moment the wheel itself
/// does, then falls with it and never rises, by no more a frame than the wheel's own fading takes, to next to nothing
/// as the wheel is gone. A wheel that goes while it is still opening lets go from what had come, with no step.
#[test]
fn the_veil_goes_with_the_wheel() {
    let m = gui((640.0, 360.0, 4.0));
    let c = ctx(0);
    for (opened, pick, dt) in [(150, false, 1.0 / 60.0), (150, true, 1.0 / 60.0), (3, false, 1.0 / 60.0), (0, false, 1.0 / 60.0), (150, false, 1.0 / 144.0), (40, true, 0.03)] {
        let what = format!("{opened} frames open, pick {pick}, frames of {dt}");
        let mut u = Uplink::open(&c, m);
        assert_eq!(u.veil(), 0.0, "{what}: as it opens");
        // (the opening brings `VEIL_IN` of what is still to come a sixtieth of a second, and the last 0.005 at once)
        let rise = VEIL_IN + 0.005 + 1e-4;
        let mut was = 0.0f32;
        for k in 0..opened {
            u.frame(1.0 / 60.0, &c, m, Some(background(m)));
            let v = u.veil();
            assert!(v >= was && v - was <= rise && v <= 1.0, "{what}: {was} then {v}, frame {k} of the opening");
            assert!(k < 30 || v == 1.0, "{what}: {v} of the backdrop {k} frames in");
            was = v;
        }
        if pick {
            let p = at_blade(&u, u.mem[0]);
            u.frame(1.0 / 60.0, &c, m, Some(p));
            assert!(matches!(u.click(p.0, p.1, &c), Act::Load(_)), "{what}");
        }
        u.leave();
        let from = u.veil();
        assert!(from >= was, "{what}: {was} then {from} as it went");
        let (mut was, mut t, mut frames) = (from, 0.0f32, 0);
        let step = 1.0 - 0.86f32.powf(dt * 60.0) + 1e-4;
        while !u.finished() && frames < 400 {
            u.frame(dt, &c, m, None);
            (t, frames) = (t + dt, frames + 1);
            let v = u.veil();
            assert!((0.0..=1.0).contains(&v) && v <= was && was - v <= step, "{what}: {was} then {v}, {t} s in");
            if t < 0.11 {
                assert_eq!(v, from, "{what}: {t} s in, the wheel itself has not begun to fade");
            }
            was = v;
        }
        assert!(u.finished() && was < 0.05, "{what}: {was} of the backdrop left as the wheel is gone");
    }
}
