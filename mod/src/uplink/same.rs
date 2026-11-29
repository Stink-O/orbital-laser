//! The same picture: a long scripted play of the wheel and the overlay, every shape sent written to a file or held to
//! one written before, for a change that must leave what the player sees exactly as it was (`the_same_picture`).
use super::geo::{Back, Map};
use super::tests::{SIZES, SMALLEST, at_blade, background, centre, ctx, gui};
use super::*;

/// A shape as a line of text: its numbers as they are, its colours as `#AARRGGBB`.
fn shape_line(out: &mut String, s: &horizon_mod_sdk::ui::Shape) {
    use horizon_mod_sdk::ui::{Shape, Stroke};
    use std::fmt::Write;
    let stroke = |st: &Option<Stroke>| st.map_or("-".to_string(), |s| format!("{} #{:08x} {} {}", s.width, s.color, s.dash_on, s.dash_off));
    let _ = match s {
        Shape::Basic(d) => write!(out, "B {d:?}"),
        Shape::Sector((s, a, b, st)) => write!(out, "S {} {} {} {} {} {} #{a:08x} #{b:08x} {}", s.center.x, s.center.y, s.inner, s.outer, s.start, s.end, stroke(st)),
        Shape::Line((pts, st, closed)) => {
            let _ = write!(out, "L {closed} {} {}", pts.len(), stroke(&Some(*st)));
            for p in pts {
                let _ = write!(out, " {} {}", p.x, p.y);
            }
            Ok(())
        }
        Shape::Fan((c, rim, a, b)) => {
            let _ = write!(out, "F {} {} #{a:08x} #{b:08x} {}", c.x, c.y, rim.len());
            for p in rim {
                let _ = write!(out, " {} {}", p.x, p.y);
            }
            Ok(())
        }
        Shape::Rounded((r, rad, fill, st)) => write!(out, "R {} {} {} {} {rad} #{fill:08x} {}", r.x, r.y, r.w, r.h, stroke(st)),
        Shape::Image((name, r, tint, rad)) => write!(out, "I {name} {} {} {} {} #{tint:08x} {rad}", r.x, r.y, r.w, r.h),
        Shape::Label((t, p, st)) => write!(out, "T \"{}\" {} {} {} #{:08x} {:?}", t.replace(' ', "_"), p.x, p.y, st.size, st.color, st.align),
    };
    out.push('\n');
}

/// The play: the wheel at every GUI size opened on several lasers, every blade pointed at, the class turned, the
/// settings page and its controls, a strike under way, a pass loading, a load with the wheel open, a pick, the game
/// closing the screen; and the overlay's mark, charge, line and LOADING. Frames of uneven lengths. Every shape of the
/// frames written and every region a click lands on, as text; and how many frames. `recycle`: each frame's shapes
/// handed back to the wheel once written, as lib.rs hands them back once drawn (`Uplink::recycle`); and then how many
/// shapes in all were left standing from one frame to the next.
fn play_all(recycle: bool) -> (String, usize, usize) {
    use std::fmt::Write;
    let key = |k: &str| LASERS.iter().position(|l| l.key == k).unwrap();
    let dts = [1.0 / 60.0, 1.0 / 144.0, 0.031, 1.0 / 60.0, 0.0069, 0.1, 1.0 / 60.0, 1.0 / 60.0];
    let mut out = String::new();
    let mut frames = 0usize;
    let mut stood = 0usize;
    for s in SIZES.into_iter().chain([SMALLEST]) {
        let m: Map = gui(s);
        let mut tick = 0usize;
        let mut play = |out: &mut String, u: &mut Uplink, c: &Ctx, cur: Option<(f32, f32)>, what: &str, n: usize, every: usize| {
            for k in 0..n {
                tick += 1;
                let shapes = u.frame(dts[tick % dts.len()], c, m, cur);
                stood += u.stood;
                if k % every == 0 || k + 1 == n {
                    frames += 1;
                    let _ = writeln!(out, "== {s:?} {what} frame {tick}: {} shapes, focus {:?}", shapes.len(), u.focus);
                    for sh in &shapes {
                        shape_line(out, sh);
                    }
                    for (b, h) in u.hits() {
                        let _ = match b {
                            Back::Rect(r) => writeln!(out, "H {} {} {} {} {h:?}", r.x, r.y, r.w, r.h),
                            b => writeln!(out, "H {b:?} {h:?}"),
                        };
                    }
                }
                if recycle {
                    u.recycle(shapes);
                }
            }
        };
        for loaded in ["nuke", "plasma", "downfall", "meteor", "worldeater", "colossi"] {
            let mut c = ctx(key(loaded));
            if loaded != "plasma" {
                c.fired = (0..LASERS.len()).map(|i| if i % 3 == 0 { 2 } else { 0 }).collect();
            }
            let mut u = Uplink::open(&c, m);
            play(&mut out, &mut u, &c, Some(background(m)), &format!("{loaded} opening"), 36, 1);
            play(&mut out, &mut u, &c, Some(background(m)), &format!("{loaded} settled"), 60, 30);
            for g in 0..CLASSES.len() {
                for i in catalog::members(g) {
                    if u.group != g {
                        continue;
                    }
                    let p = at_blade(&u, i);
                    play(&mut out, &mut u, &c, Some(p), &format!("{loaded} pointing at {}", LASERS[i].key), 14, 3);
                }
                // over the hub's band, then the class turned
                let (cx, cy, _) = u.wheel();
                play(&mut out, &mut u, &c, Some((cx + m.l(10.0), cy + m.l(40.0))), &format!("{loaded} over the hub"), 8, 4);
                if loaded == "nuke" || g < 2 {
                    u.turn(if g % 2 == 0 { 1 } else { -1 });
                    play(&mut out, &mut u, &c, Some(background(m)), &format!("{loaded} turning from {g}"), 30, 2);
                }
            }
        }
        // the settings page, a strike under way: opened, its controls pointed at and clicked, a speed typed, back
        let mut c = ctx(key("nuke"));
        c.striking = true;
        let mut u = Uplink::open(&c, m);
        play(&mut out, &mut u, &c, Some(background(m)), "striking", 50, 5);
        let at = |u: &Uplink, want: Hit| {
            u.hits().iter().find(|h| h.1 == want).map(|h| match h.0 {
                Back::Rect(r) => centre(&r),
                _ => (0.0, 0.0),
            })
        };
        let p = at(&u, Hit::Settings).expect("the settings switch");
        assert_eq!(u.click(p.0, p.1, &c), Act::Turned);
        play(&mut out, &mut u, &c, Some(p), "page opening", 50, 1);
        let controls: Vec<(f32, f32)> = u
            .hits()
            .iter()
            .filter(|h| !matches!(h.1, Hit::Sheet))
            .map(|h| match h.0 {
                Back::Rect(r) => centre(&r),
                _ => (0.0, 0.0),
            })
            .collect();
        for p in controls {
            play(&mut out, &mut u, &c, Some(p), "page pointing", 6, 3);
            match u.click(p.0, p.1, &c) {
                Act::Terrain(on) => c.terrain = on,
                Act::Quality(q) => (c.fast, c.lite) = (q >= 1, q == 2),
                Act::Panel(on) => c.panel = on,
                Act::SeedLock(on) => c.locked = on,
                Act::Fly(v) => c.fly = v,
                Act::Field => u.typing = Some("12".into()),
                _ => {}
            }
            play(&mut out, &mut u, &c, Some(p), "page clicked", 10, 2);
        }
        if let Some(p) = at(&u, Hit::Back) {
            u.click(p.0, p.1, &c);
        }
        play(&mut out, &mut u, &c, Some(background(m)), "page going back", 60, 2);
        // a pass loading, the wheel open; a setting clicked under a pointed laser loading it
        let mut c = ctx(key("nuke"));
        let mut u = Uplink::open(&c, m);
        for k in 0..70 {
            c.loading = Some(k as f32 * 0.03);
            play(&mut out, &mut u, &c, Some(background(m)), "loading", 1, 1);
        }
        c.loading = None;
        let payload = key("payload");
        let p = at_blade(&u, payload);
        play(&mut out, &mut u, &c, Some(p), "loaded, pointing", 20, 4);
        let was = c.loaded;
        c.loaded = payload;
        u.loaded_here(was, payload);
        play(&mut out, &mut u, &c, Some(p), "loaded here", 40, 2);
        // a pick; and the game closing the screen
        assert_eq!(u.click(p.0, p.1, &c), Act::Load(payload));
        let mut k = 0;
        while !u.finished() && k < 200 {
            play(&mut out, &mut u, &c, Some(p), "picked", 1, 1);
            k += 1;
        }
        let mut u = Uplink::open(&c, m);
        play(&mut out, &mut u, &c, Some(background(m)), "before leaving", 40, 20);
        u.leave();
        let mut k = 0;
        while !u.finished() && k < 200 {
            play(&mut out, &mut u, &c, None, "leaving", 1, 1);
            k += 1;
        }
        // over the game: the mark, the charge, a line said, a pass loading
        let mut o = overlay::Overlay::default();
        let mut t = 0usize;
        let mut over = |out: &mut String, o: &mut overlay::Overlay, mark: Option<usize>, terrain: bool, load: Option<overlay::Load>, what: &str| {
            t += 1;
            if let Some(shapes) = o.frame(dts[t % dts.len()], mark, terrain, load, m) {
                frames += 1;
                let _ = writeln!(out, "== {s:?} over the game, {what}, frame {t}: {} shapes", shapes.len());
                for sh in &shapes {
                    shape_line(out, sh);
                }
            }
        };
        for _ in 0..30 {
            over(&mut out, &mut o, Some(key("nuke")), true, None, "the mark");
        }
        for k in 0..24 {
            o.aim(Some((k + 1) as f32 / 24.0), Some((format!("ACQUIRING TARGET {}", ".".repeat(1 + k / 6)), 0xFFCC66)));
            over(&mut out, &mut o, Some(key("nuke")), k < 12, None, "charging");
            over(&mut out, &mut o, Some(key("nuke")), k < 12, None, "charging");
        }
        o.fired();
        for _ in 0..50 {
            over(&mut out, &mut o, Some(key("nuke")), false, None, "fired");
        }
        o.say("NO TARGET IN RANGE", 0xC9CED8);
        for _ in 0..40 {
            over(&mut out, &mut o, None, true, None, "said");
        }
        for k in 0..80 {
            let load = (k < 60).then(|| overlay::Load { laser: key("worldeater"), t: k as f32 * 0.03, now: k > 30 });
            over(&mut out, &mut o, (k % 40 < 30).then_some(key("rod")), true, load, "loading");
        }
    }
    (out, frames, stood)
}

/// Shapes left standing from one frame to the next (`Pen::keep`) are exactly what making them again would give: the
/// whole play gives the same shapes, to the last digit, with every frame's shapes handed back and with none. And a
/// good share of them is left standing.
#[test]
fn what_stands_is_what_would_be_made() {
    let (fresh, frames, none) = play_all(false);
    let (kept, _, stood) = play_all(true);
    assert_eq!(none, 0);
    assert!(stood > 100_000, "only {stood} shapes left standing over the play ({frames} frames written)");
    if fresh != kept {
        let at = fresh.lines().zip(kept.lines()).position(|(a, b)| a != b);
        let head = at.and_then(|n| kept.lines().take(n + 1).filter(|l| l.starts_with("==")).last().map(str::to_string));
        panic!("the shapes differ at line {at:?} ({head:?})");
    }
}

/// `UPLINK_SAME=write:FILE` (or `check:FILE`) `cargo test --release --lib uplink::same::the_same_picture -- --ignored
/// --nocapture`: the play written to a file, or held to one written before. Numbers may differ by 0.02 (GUI pixels,
/// radians); colours, words and the number of shapes not at all.
#[test]
#[ignore]
fn the_same_picture() {
    let Ok(how) = std::env::var("UPLINK_SAME") else {
        println!("UPLINK_SAME=write:FILE or check:FILE");
        return;
    };
    let (mode, path) = how.split_once(':').expect("write:FILE or check:FILE");
    let (out, frames, stood) = play_all(true);
    println!("{frames} frames, {} MB; {stood} shapes left standing", out.len() / 1_000_000);
    if mode == "write" {
        std::fs::write(path, &out).unwrap();
        return;
    }
    let before = std::fs::read_to_string(path).unwrap();
    let (mut near, mut worst, mut wrong) = (0usize, 0.0f32, Vec::new());
    let (mut a, mut b) = (before.lines(), out.lines());
    let mut n = 0;
    let mut head = String::new();
    let clip = |l: &str| l.chars().take(220).collect::<String>();
    loop {
        n += 1;
        let (x, y) = match (a.next(), b.next()) {
            (None, None) => break,
            (Some(x), Some(y)) => (x, y),
            (x, y) => {
                wrong.push(format!("line {n}: one play ends before the other ({:?} / {:?})", x.map(clip), y.map(clip)));
                break;
            }
        };
        if y.starts_with("==") {
            head = y.to_string();
        }
        if x == y {
            continue;
        }
        let cut = |c: char| c == ' ' || c == ',' || c == '(' || c == ')';
        let (mut p, mut q) = (x.split(cut), y.split(cut));
        let mut bad = None;
        loop {
            match (p.next(), q.next()) {
                (None, None) => break,
                (Some(v), Some(w)) if v == w => {}
                (Some(v), Some(w)) => match (v.parse::<f32>(), w.parse::<f32>()) {
                    (Ok(v), Ok(w)) if (v - w).abs() <= 0.02 => worst = worst.max((v - w).abs()),
                    _ => {
                        bad = Some(format!("{v} / {w}"));
                        break;
                    }
                },
                _ => {
                    bad = Some("a different number of parts".into());
                    break;
                }
            }
        }
        match bad {
            Some(why) if wrong.len() < 40 => wrong.push(format!("line {n} ({head}): {why}\n   was {}\n   now {}", clip(x), clip(y))),
            Some(_) => wrong.push(String::new()),
            None => near += 1,
        }
    }
    println!("{n} lines: {near} within 0.02 (the furthest off by {worst}), {} different", wrong.len());
    assert!(wrong.is_empty(), "{} lines differ:\n{}", wrong.len(), wrong.iter().take(40).cloned().collect::<Vec<_>>().join("\n"));
}
