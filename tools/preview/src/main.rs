//! Renders Orbital Laser's post pass offscreen over a synthetic scene (sky, gently rolling ground, a cloud layer at
//! y 192), so a strike's look can be checked in seconds without the game. Not part of the mod: tools/preview.py runs it.
//!   preview SHADER OUTDIR key=value... [-- key=value...]...
//! The pass (the game's prelude goes before it) is compiled once, then each shot (the keys before the first `--`, then
//! each `--` group's over them) is drawn to OUTDIR/NN.png. Keys: t, laser, cx cy cz (the eye), yaw pitch fov, tx ty tz
//! (the target), lx ly lz (a point to look at, in place of yaw and pitch), mx mz (the player, by default the eye), seed,
//! mode, style, colour, night, sunel sunaz (the sun's height and bearing, degrees), clouds, w h (the first shot's for all), frames (timed, the median printed),
//! gpu (part of the adapter's name), flat, hills (the land rolling that high round the target, `hills_h`), vox (blocks
//! from $PREVIEW_VOXELS), crater.
//! A pass with a half-size stage (`fs_half` and `fs_join`, as the Horizon fork's orbital-mod-api-7 draws it) is drawn
//! in its two stages, as the game does (the time printed is both together); with PREVIEW_WHOLE=1 in the environment,
//! as a game without the stages does: `fs_main` alone.
//! The pass's `mod_data` (the mod's `render.set-data`) is read from $PREVIEW_DATA if set: a line `index value` a word,
//! the value a float (its bits) or, with a trailing `u`, a word as it is; one word, 0, otherwise, as in the game.
use std::collections::HashMap;

fn hash(x: i32, z: i32) -> f32 {
    let mut h = (x as u32).wrapping_mul(374761393) ^ (z as u32).wrapping_mul(668265263);
    h = (h ^ (h >> 13)).wrapping_mul(1274126177);
    ((h ^ (h >> 16)) & 0xFFFF) as f32 / 65535.0
}
fn ground_h(x: f32, z: f32) -> f32 {
    64.0 + 3.0 * (x * 0.031).sin() * (z * 0.027).cos() + 6.0 * (x * 0.009 + 1.0).sin() * (z * 0.011).sin()
}
/// With `hills=H`: rolling hills and valleys round the target, H high, the target's ground at `ty` (the Crystal Bloom's
/// pieces come down on slopes; strike/crystal.rs's tests rest them on the same land).
pub fn hills_h(x: f32, z: f32, ty: f32, h: f32) -> f32 {
    ty + h * (0.5 * (x * 0.045 + 0.7).sin() * (z * 0.038).cos() + 0.5 * (x * 0.013 - z * 0.017).sin())
}
/// With `crater=1`, the planet killer's crater dug into it round the target (strike.rs's pk_depth0, smoothly, with the
/// rim thrown up round it), to look at its aftermath against the shape the strike leaves.
fn crater_h(x: f32, z: f32, on: bool) -> f32 {
    let g = ground_h(x, z);
    if !on {
        return g;
    }
    let r = (x - 0.5).hypot(z - 0.5);
    let d = if r < 40.0 {
        123.0
    } else if r < 145.0 {
        60.0 + 20.0 * (145.0 - r) / 105.0
    } else if r < 240.0 {
        let u = (r - 145.0) / 95.0;
        60.0 * (1.0 - u * u)
    } else {
        -15.0 * (240.0 / r).powi(3) * ((340.0 - r) / 70.0).clamp(0.0, 1.0)
    };
    if r < 240.0 { 64.0 - d } else { g - d }
}

/// With `pit=1`, the sinkhole's pit dug into the land where its collapse has reached by time `t` (strike/sinkhole.rs's
/// rim and sh_front, roughly: its phases are not the strike's), 25 deep until it is dug on to bedrock from 16 s.
fn pit_h(x: f32, z: f32, ty: f32, t: f32) -> Option<f32> {
    let (dx, dz) = (x - 0.5, z - 0.5);
    let r = dx.hypot(dz);
    let a = dz.atan2(dx);
    let rim = 112.0 * (1.0 + 0.07 * (3.0 * a + 1.0).sin() + 0.04 * (5.0 * a + 2.0).sin() + 0.025 * (11.0 * a + 3.0).sin());
    let front = if r < 30.0 { 8.6 + 0.9 * r / 30.0 } else { 10.6 + 4.4 * ((r - 30.0) / 82.0).clamp(0.0, 1.4).powf(0.75) };
    if r >= rim || t < front + 0.3 {
        return None;
    }
    let deep = if t < 16.5 { 25.0 } else { 123.0 };
    // (the walls stepped in a few ledges, the floor heaped with rubble)
    let wall = ((rim - r) / 3.0).floor() * 9.0;
    let rub = if deep > 30.0 { 3.0 + 6.0 * hash((x / 5.0).floor() as i32, (z / 5.0).floor() as i32) + 8.0 * (1.0 - r / rim) } else { 0.0 };
    Some(ty - wall.min(deep) .max(6.0).min(deep) + if wall >= deep { rub } else { 0.0 })
}

struct Shot {
    w: u32,
    h: u32,
    color: Vec<u8>,
    depth: Vec<f32>,
    u: Vec<f32>,
    frames: u32,
    /// `hist=N`: the N frames before this one (every `hdt` seconds of strike time, the camera still) drawn first, each
    /// the history of the next, for a pass with a history (the fork's `render.set-history`: binding 17)
    hist: u32,
    hdt: f32,
}

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let shader_path = &args[1];
    let out = &args[2];
    let mut gpu = String::new();
    let mut groups: Vec<HashMap<String, f32>> = vec![HashMap::new()];
    for a in &args[3..] {
        if a == "--" {
            groups.push(groups[0].clone());
            continue;
        }
        let (k, v) = a.split_once('=').expect("key=value");
        if k == "gpu" {
            gpu = v.to_string();
        } else {
            let n = groups.len() - 1;
            groups[n].insert(k.to_string(), v.parse().expect("a number"));
        }
    }
    if groups.len() > 1 {
        groups.remove(0);
    }
    // (the scenes are marched on the CPU: each shot's on a thread of its own)
    let shots: Vec<Shot> = std::thread::scope(|sc| {
        let hs: Vec<_> = groups.iter().map(|g| sc.spawn(move || shot(g))).collect();
        hs.into_iter().map(|h| h.join().unwrap()).collect()
    });
    std::fs::create_dir_all(out).unwrap();
    pollster::block_on(run(shader_path, out, &shots, &gpu));
}

fn shot(kv: &HashMap<String, f32>) -> Shot {
    let g = |k: &str, d: f32| *kv.get(k).unwrap_or(&d);
    let (w, h) = (g("w", 960.0) as u32, g("h", 540.0) as u32);
    let cam = [g("cx", 0.0), g("cy", 70.0), g("cz", 60.0)];
    let (mut yaw, mut pitch) = (g("yaw", -90.0).to_radians(), g("pitch", 20.0).to_radians());
    // (or looking at lx ly lz)
    if kv.contains_key("lx") {
        let d = [g("lx", 0.0) - cam[0], g("ly", 0.0) - cam[1], g("lz", 0.0) - cam[2]];
        yaw = d[2].atan2(d[0]);
        pitch = d[1].atan2((d[0] * d[0] + d[2] * d[2]).sqrt());
    }
    let tgt = [g("tx", 0.5), g("ty", 65.0), g("tz", 0.5)];
    let me = [g("mx", cam[0]), g("mz", cam[2])];
    let time = g("t", 10.0);
    let laser = g("laser", 4.0);
    let frames = g("frames", 1.0) as u32;
    let fov = g("fov", 70.0).to_radians();

    // the camera: forward from yaw (0 = +x, -90 = -z) and pitch (up positive)
    let fwd = [pitch.cos() * yaw.cos(), pitch.sin(), pitch.cos() * yaw.sin()];
    let norm = |v: [f32; 3]| {
        let l = (v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).sqrt();
        [v[0] / l, v[1] / l, v[2] / l]
    };
    let cross = |a: [f32; 3], b: [f32; 3]| [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
    let right = norm(cross(fwd, [0.0, 1.0, 0.0]));
    let up = cross(right, fwd);
    // view: rows right, up, -forward (column-major for WGSL)
    let view = [
        right[0], up[0], -fwd[0], 0.0, right[1], up[1], -fwd[1], 0.0, right[2], up[2], -fwd[2], 0.0, 0.0, 0.0, 0.0, 1.0,
    ];
    let inv_view = [
        right[0], right[1], right[2], 0.0, up[0], up[1], up[2], 0.0, -fwd[0], -fwd[1], -fwd[2], 0.0, 0.0, 0.0, 0.0, 1.0,
    ];
    let (near, far) = (0.05f32, 4096.0f32);
    let aspect = w as f32 / h as f32;
    let fy = 1.0 / (fov / 2.0).tan();
    let fx = fy / aspect;
    let a = near / (far - near);
    let b = near * far / (far - near);
    // reversed z: depth 1 at the near plane, 0 at the far
    let proj = [fx, 0.0, 0.0, 0.0, 0.0, fy, 0.0, 0.0, 0.0, 0.0, a, -1.0, 0.0, 0.0, b, 0.0];
    let inv_proj = [1.0 / fx, 0.0, 0.0, 0.0, 0.0, 1.0 / fy, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0 / b, 0.0, 0.0, -1.0, a / b];

    // ---- the synthetic scene ----
    // (`flat=1`: the ground level at the target's height; `vox=1`: blocks standing on it, read from the file
    // $PREVIEW_VOXELS, a line `x y z r g b` a block, colours 0-1: what a strike builds, to put beside what its pass draws)
    let flat = g("flat", 0.0) > 0.5;
    let mut vox: std::collections::HashMap<(i32, i32, i32), [f32; 3]> = Default::default();
    if g("vox", 0.0) > 0.5 {
        let text = std::fs::read_to_string(std::env::var("PREVIEW_VOXELS").expect("PREVIEW_VOXELS")).unwrap();
        for l in text.lines() {
            let v: Vec<f32> = l.split_whitespace().map(|x| x.parse().unwrap()).collect();
            if v.len() == 6 {
                vox.insert((v[0] as i32, v[1] as i32, v[2] as i32), [v[3], v[4], v[5]]);
            }
        }
    }
    // (`vox=2`: the land is dug where the blocks are: each column's ground is just under its highest block, the mandala
    // crater of strike/fold.rs's fl_dump_land)
    let mut tops: HashMap<(i32, i32), i32> = Default::default();
    if g("vox", 0.0) > 1.5 {
        for k in vox.keys() {
            let e = tops.entry((k.0, k.2)).or_insert(i32::MIN);
            *e = (*e).max(k.1);
        }
    }
    let (mut vlo, mut vhi) = ([i32::MAX; 3], [i32::MIN; 3]);
    for k in vox.keys() {
        let k = [k.0, k.1, k.2];
        for j in 0..3 {
            vlo[j] = vlo[j].min(k[j]);
            vhi[j] = vhi[j].max(k[j] + 1);
        }
    }
    // (`holet=T`: from T on, the columns in $PREVIEW_HOLE (a line `x z y` each) dug down to y: a strike's hole, as the
    // Sky Breaks' island leaves it, strike/sb_lift.rs's lf_preview)
    let mut hole: HashMap<(i32, i32), f32> = Default::default();
    // (a line `x z y r g b`: that column's top in that colour, and every such file's steps drawn as rock: the
    // Earthquake's land at rest, its lake, strike/eq_erupt.rs's eqe_write_scene)
    let mut hole_top: HashMap<(i32, i32), [f32; 3]> = Default::default();
    let mut hole_walls = false;
    if let (Some(ht), Ok(path)) = (kv.get("holet"), std::env::var("PREVIEW_HOLE")) {
        if time >= *ht {
            for l in std::fs::read_to_string(path).unwrap_or_default().lines() {
                let v: Vec<f32> = l.split_whitespace().filter_map(|x| x.parse().ok()).collect();
                if v.len() == 3 || v.len() == 6 {
                    hole.insert((v[0] as i32, v[1] as i32), v[2]);
                }
                if v.len() == 6 {
                    hole_top.insert((v[0] as i32, v[1] as i32), [v[3], v[4], v[5]]);
                    hole_walls = true;
                }
            }
        }
    }
    // (`unl=1`: the Unloading's real chunks, $PREVIEW_UNLOAD a line `x z t` each (its low corner's block, the second
    // it goes: strike/unloading.rs's ul_write_table), gone down to the bottom layer of bedrock from then)
    let mut unload: HashMap<(i32, i32), f32> = Default::default();
    if g("unl", 0.0) > 0.5 {
        if let Ok(path) = std::env::var("PREVIEW_UNLOAD") {
            for l in std::fs::read_to_string(path).unwrap_or_default().lines() {
                let v: Vec<f32> = l.split_whitespace().filter_map(|x| x.parse().ok()).collect();
                if v.len() == 3 {
                    unload.insert(((v[0] as i32).div_euclid(16), (v[1] as i32).div_euclid(16)), v[2]);
                }
            }
        }
    }
    let unl = !unload.is_empty();
    let unloaded = |x: f32, z: f32| unl && unload.get(&((x.floor() as i32).div_euclid(16), (z.floor() as i32).div_euclid(16))).is_some_and(|t| time >= *t);
    let hills = g("hills", 0.0);
    let flush = g("flush", 0.0) > 0.5;
    let pit = g("pit", 0.0) > 0.5;
    // (`trees=1`: a wood of blocky trees, as a heightfield (their crowns reach the ground), none within 45 of the eye)
    let trees = g("trees", 0.0) > 0.5;
    let leafholes = g("leafholes", 0.0) > 0.5;
    // (`hustrip=1`: the trees the hurricane's front has reached by `t` torn up: strike/hurricane.rs's front_t)
    let hustrip = g("hustrip", 0.0) > 0.5;
    let hu_front = |r: f32| -> f32 {
        if !(32.0..=150.0).contains(&r) {
            return 1.0e9;
        }
        if r < 62.0 { 15.0 + 3.0 * (62.0 - r) / 30.0 } else { 15.0 + 20.0 * ((r - 62.0) / 88.0).powf(1.25) }
    };
    let tree_h = |x: f32, z: f32| -> Option<f32> {
        // (`unl`: none where the Unloading's views stand, wherever this one is: its land is one for them all, as
        // strike/ul_land.rs's ul_land_write has it)
        let near = if unl { (x.floor() - 0.0).hypot(z.floor() - 62.0) < 28.0 || (x.floor() - 6.0).hypot(z.floor() - 10.0) < 22.0 } else { (x - cam[0]).hypot(z - cam[2]) < 45.0 };
        if !trees || near {
            return None;
        }
        if hustrip && hu_front((x.floor() + 0.5 - tgt[0]).hypot(z.floor() + 0.5 - tgt[2])) <= time {
            return None;
        }
        let (bx, bz) = (x.floor() as i32, z.floor() as i32);
        let (cx, cz) = (bx.div_euclid(7), bz.div_euclid(7));
        if hash(cx, cz + 911) < 0.62 {
            return None;
        }
        let ox = cx * 7 + 1 + (hash(cx + 5, cz) * 4.0) as i32;
        let oz = cz * 7 + 1 + (hash(cx, cz + 5) * 4.0) as i32;
        let rr = 2 + (hash(cx + 9, cz + 3) * 1.6) as i32;
        let (dx, dz) = ((bx - ox).abs(), (bz - oz).abs());
        if dx.max(dz) > rr || dx + dz > rr + 1 {
            return None;
        }
        Some(7.0 + (hash(cx + 2, cz + 7) * 6.0).floor() - (dx + dz) as f32 * 0.5)
    };
    // (`rdpit=1`: the rod from god's crater, once it struck (7 s): 120 across and 50 deep, a punch, its rim heaped, the
    // rod standing in its middle, 13 wide, its top 80 over the land (strike/rod.rs's bowl, heap and rod); `rdrod=0, 1
    // or 2` its blocks: polished blackstone banded in gold and carved blackstone, polished deepslate banded in copper
    // and carved deepslate, iron banded in gold and carved quartz)
    let rdpit = g("rdpit", 0.0) > 0.5 && time > 7.1;
    let ground = |x: f32, z: f32, crater: bool| {
        if let Some(t) = tops.get(&(x.floor() as i32, z.floor() as i32)) {
            return *t as f32 - 2.0;
        }
        if let Some(y) = hole.get(&(x.floor() as i32, z.floor() as i32)) {
            return *y;
        }
        if rdpit {
            let (dx, dz) = (x - tgt[0], z - tgt[2]);
            let (fx, fz) = ((x.floor() - tgt[0].floor()), (z.floor() - tgt[2].floor()));
            if fx * fx + fz * fz <= 37.0 {
                return tgt[1] + 80.0;
            }
            let u = dx.hypot(dz) / 60.0;
            if u < 1.0 {
                return tgt[1] - (50.0 * (1.0 - u.powi(5)).powf(0.6)).round();
            }
            if u < 1.5 {
                return tgt[1] + (9.0 * (-(u - 1.05).powi(2) / 0.004).exp() + 3.5 * (1.0 - (u - 1.0) / 0.5)).round();
            }
        }
        if let Some(h) = pit.then(|| pit_h(x, z, tgt[1], time)).flatten() {
            h
        } else if flat {
            tgt[1]
        } else if hills != 0.0 {
            // (`flush=1`: the hills moved down or up so the target's own ground is at `ty`, as the designator hits it)
            hills_h(x, z, tgt[1], hills) - if flush { hills_h(tgt[0], tgt[2], tgt[1], hills) - tgt[1] } else { 0.0 }
        } else {
            crater_h(x, z, crater)
        }
    };
    // (`unl`: the land in blocks, a height a column, as the falling chunks carry it)
    let ground = |x: f32, z: f32, crater: bool| if unl { ground(x.floor() + 0.5, z.floor() + 0.5, crater).floor() } else { ground(x, z, crater) } + if hole.contains_key(&(x.floor() as i32, z.floor() as i32)) { 0.0 } else { tree_h(x, z).map_or(0.0, |h| h.floor()) };
    let land = ground;
    let ground = |x: f32, z: f32, crater: bool| if unloaded(x, z) { -63.0 } else { land(x, z, crater) };
    let night = g("night", 0.0) > 0.5;
    // (sunel=DEGREES: the sun that high (below the horizon if negative), sunaz=DEGREES round from +x towards +z: the
    // sky reddens towards it near the horizon and darkens as it sets)
    let sunel = kv.get("sunel").copied();
    let sun = match sunel {
        Some(el) => {
            let (el, az) = (el.to_radians(), g("sunaz", 35.5).to_radians());
            [el.cos() * az.cos(), el.sin(), el.cos() * az.sin()]
        }
        None if night => norm([0.35, -0.6, 0.25]),
        None => norm([0.35, 0.8, 0.25]),
    };
    // (how much daylight, and how warm the low sun's light: as the shader works them out)
    let sstep = |a: f32, b: f32, x: f32| {
        let u = ((x - a) / (b - a)).clamp(0.0, 1.0);
        u * u * (3.0 - 2.0 * u)
    };
    let dayk = if sunel.is_some() { (sun[1] * 2.5 + 0.35).clamp(0.0, 1.0) } else if night { 0.0 } else { 1.0 };
    let warm = if sunel.is_some() { (1.0 - sstep(0.02, 0.4, sun[1])) * sstep(-0.15, 0.0, sun[1]) } else { 0.0 };
    let nk = 0.08 + 0.92 * dayk;
    let mut color = vec![0u8; (w * h * 4) as usize];
    let mut depth = vec![0f32; (w * h) as usize];
    let srgb = |c: f32| (c.clamp(0.0, 1.0).powf(1.0 / 2.2) * 255.0) as u8;
    for py in 0..h {
        for px in 0..w {
            let nx = (px as f32 + 0.5) / w as f32 * 2.0 - 1.0;
            let ny = 1.0 - (py as f32 + 0.5) / h as f32 * 2.0;
            let d = norm([
                fwd[0] + right[0] * nx / fx + up[0] * ny / fy,
                fwd[1] + right[1] * nx / fx + up[1] * ny / fy,
                fwd[2] + right[2] * nx / fx + up[2] * ny / fy,
            ]);
            let mut c = {
                let hz = (1.0 - d[1].max(0.0)).powf(3.0);
                let mut c = [0.25 + 0.45 * hz, 0.42 + 0.4 * hz, 0.85 + 0.12 * hz];
                if warm > 0.0 {
                    // (the glow of the low sun along the horizon, strongest towards it, red-orange; under it all the
                    // sky dimming and bluer)
                    let sh = norm([sun[0], 0.0, sun[2]]);
                    let to = ((d[0] * sh[0] + d[2] * sh[2]) / (d[0] * d[0] + d[2] * d[2]).sqrt().max(1e-4)).max(0.0);
                    let gl = warm * hz.powf(2.0) * (0.35 + 0.65 * to.powf(3.0)) / nk;
                    c = [c[0] * (1.0 - 0.5 * warm) + 1.3 * gl, c[1] * (1.0 - 0.5 * warm) + 0.55 * gl, c[2] * (1.0 - 0.3 * warm) + 0.15 * gl];
                }
                c
            };
            let mut hit_t = -1.0f32;
            // the ground: march
            // (looking up higher too where the rod stands over the land: 80 high; the march left once over its top)
            if d[1] < if rdpit || hole_walls { 0.7 } else { 0.2 } {
                let mut t = 0.5;
                let crater = g("crater", 0.0) > 0.5;
                let mut prev = cam[1] - ground(cam[0], cam[2], crater);
                let mut last_step = 0.5f32;
                while t < 3500.0 {
                    let p = [cam[0] + d[0] * t, cam[1] + d[1] * t, cam[2] + d[2] * t];
                    if d[1] > 0.2 && p[1] > tgt[1] + 82.0 {
                        break;
                    }
                    let s = p[1] - ground(p[0], p[2], crater);
                    if s < 0.0 {
                        let tt = t - s / (s - prev) * -1.0 * 0.0;
                        // (`unl`: a chunk's bare side is sheer; the step that crossed it is halved back onto it)
                        let (mut t, mut p) = (t, p);
                        if unl {
                            let (mut lo, mut hi) = (t - last_step, t);
                            for _ in 0..12 {
                                let m = 0.5 * (lo + hi);
                                let q = [cam[0] + d[0] * m, cam[1] + d[1] * m, cam[2] + d[2] * m];
                                if q[1] - ground(q[0], q[2], crater) < 0.0 { hi = m } else { lo = m }
                            }
                            t = hi;
                            p = [cam[0] + d[0] * t, cam[1] + d[1] * t, cam[2] + d[2] * t];
                        }
                        let tt = if unl { t } else { tt };
                        hit_t = tt;
                        let bx = p[0].floor() as i32;
                        let bz = p[2].floor() as i32;
                        let n = hash(bx, bz);
                        // (on hills, lit by the slope towards the sun, so their shape reads)
                        let lit = if hills != 0.0 {
                            let e = 1.5;
                            let gx = (ground(p[0] + e, p[2], crater) - ground(p[0] - e, p[2], crater)) / (2.0 * e);
                            let gz = (ground(p[0], p[2] + e, crater) - ground(p[0], p[2] - e, crater)) / (2.0 * e);
                            let nl = (gx * gx + 1.0 + gz * gz).sqrt();
                            0.35 + 0.65 * ((-gx * sun[0] + sun[1] - gz * sun[2]) / nl).max(0.0)
                        } else {
                            0.55 + 0.45 * sun[1]
                        };
                        c = [(0.18 + 0.06 * n) * lit, (0.36 + 0.1 * n) * lit, (0.12 + 0.04 * n) * lit];
                        if tree_h(p[0], p[2]).is_some() {
                            c = [(0.07 + 0.03 * n) * lit, (0.17 + 0.06 * n) * lit, (0.06 + 0.02 * n) * lit];
                        }
                        if unl {
                            // (the game's own grass and leaves, a block a colour, tops lit flat: what the falling
                            // chunks are made of)
                            let k = if tree_h(p[0], p[2]).is_some() { [0.263f32, 0.379, 0.104] } else { [0.329, 0.427, 0.2] };
                            let v = 1.0 + 0.3 * (n - 0.5);
                            c = [(k[0] * v).powf(2.2), (k[1] * v).powf(2.2), (k[2] * v).powf(2.2)];
                        }
                        let (fx, fz) = ((p[0].floor() - tgt[0].floor()), (p[2].floor() - tgt[2].floor()));
                        if rdpit && fx * fx + fz * fz <= 37.0 && p[1] > tgt[1] - 81.0 {
                            // (the rod: its body, bands and cap as strike/rod.rs's rd_rod_col lays them, in the look of
                            // the blocks of `rdrod`)
                            let opt = g("rdrod", 0.0) as usize;
                            let y = p[1].floor() - (tgt[1] - 51.0);
                            let top = 129.0;
                            let outer = fx * fx + fz * fz >= 26.0;
                            let band = if !outer { 0 } else if y == top - 2.0 || y == top - 5.0 || y == 1.0 || y == 2.0 { 1 } else if y >= 4.0 && y < top - 8.0 && (y - 4.0) % 9.0 == 0.0 { if ((y / 9.0) as i32) % 3 == 1 { 1 } else { 2 } } else { 0 };
                            let body = [[0.09, 0.085, 0.1], [0.2, 0.2, 0.22], [0.62, 0.62, 0.62]][opt.min(2)];
                            let metal = [[0.85, 0.65, 0.2], [0.75, 0.42, 0.28], [0.85, 0.65, 0.2]][opt.min(2)];
                            let carved = [[0.16, 0.15, 0.17], [0.3, 0.3, 0.32], [0.88, 0.86, 0.82]][opt.min(2)];
                            let k = if p[1] > tgt[1] + 79.5 { [1.4, 1.1, 0.6] } else { match band { 1 => metal, 2 => carved, _ => body } };
                            c = [k[0] * (0.45 + 0.55 * lit), k[1] * (0.45 + 0.55 * lit), k[2] * (0.45 + 0.55 * lit)];
                        } else if rdpit && p[1] < tgt[1] - 1.5 && (p[0] - tgt[0]).hypot(p[2] - tgt[2]) < 66.0 {
                            // (its lining: quartz and calcite, gold in veins, now and then a light)
                            let h2 = hash(p[0].floor() as i32 * 7 + p[1].floor() as i32 * 131, p[2].floor() as i32);
                            let k = if h2 > 0.93 { [0.85, 0.65, 0.2] } else if h2 > 0.91 { [1.6, 1.3, 0.7] } else if h2 < 0.25 { [0.62, 0.6, 0.56] } else { [0.78, 0.76, 0.72] };
                            c = [k[0] * (0.6 + 0.4 * lit), k[1] * (0.6 + 0.4 * lit), k[2] * (0.6 + 0.4 * lit)];
                        } else if hole_walls && hole.contains_key(&(bx, bz)) {
                            // (the land at rest: a step's face rock in bands, soil at its top; a top given a colour in it)
                            let top = hole[&(bx, bz)];
                            let band = hash((p[1] / 3.0).floor() as i32, 7);
                            if top - p[1] > 1.0 {
                                let k = if top - p[1] < 4.0 { [0.27, 0.19, 0.13] } else { [0.36, 0.35, 0.35] };
                                let side = 0.62 + 0.3 * hash(bx, bz + 31);
                                c = [k[0] * (0.85 + 0.3 * band) * lit * side, k[1] * (0.85 + 0.3 * band) * lit * side, k[2] * (0.85 + 0.3 * band) * lit * side];
                            } else if let Some(k) = hole_top.get(&(bx, bz)) {
                                c = [k[0] * (0.85 + 0.3 * n), k[1] * (0.85 + 0.3 * n), k[2] * (0.85 + 0.3 * n)];
                            }
                        } else if p[1] < tgt[1] - 1.5 && hills == 0.0 {
                            // (rock laid open: dirt near the top, stone in bands, deepslate deep down)
                            let band = hash((p[1] / 3.0).floor() as i32, 7);
                            let dep = tgt[1] - p[1];
                            let k = if dep < 4.0 { [0.27, 0.19, 0.13] } else if dep > 70.0 { [0.2, 0.2, 0.22] } else { [0.4, 0.39, 0.38] };
                            c = [k[0] * (0.85 + 0.3 * band) * lit, k[1] * (0.85 + 0.3 * band) * lit, k[2] * (0.85 + 0.3 * band) * lit];
                        }
                        if unl {
                            // (a chunk's bare side: grass, dirt, stone in beds, deepslate under 0, bedrock at the foot)
                            let dep = land(p[0], p[2], crater) - p[1];
                            if dep > 0.6 {
                                let bed = hash((p[1] / 2.0).floor() as i32, 7 + (p[0] / 5.0).floor() as i32 + (p[2] / 5.0).floor() as i32);
                                let k = if p[1] < -62.0 { [0.09, 0.09, 0.09] } else if tree_h(p[0], p[2]).is_some_and(|h| dep < h.floor()) { [0.05, 0.11, 0.012] } else if dep < 1.0 { [0.1, 0.16, 0.03] } else if dep < 4.5 { [0.24, 0.115, 0.053] } else if p[1] < 2.0 { [0.078, 0.078, 0.083] } else { [0.208, 0.208, 0.208] };
                                let side = if d[0].abs() > d[2].abs() { 0.33 } else { 0.61 };
                                c = [k[0] * (0.82 + 0.3 * bed) * side, k[1] * (0.82 + 0.3 * bed) * side, k[2] * (0.82 + 0.3 * bed) * side];
                            }
                            if p[1] < -62.5 {
                                c = [0.1, 0.1, 0.1];
                            }
                            // (`leafholes=1`: the trees' leaves cut out as the game's are: through a third of their
                            // texels the pixel shows a face a block or so behind, darker)
                            if leafholes && tree_h(p[0], p[2]).is_some() {
                                let (tx, ty, tz) = ((p[0] * 16.0).floor() as i32, (p[1] * 16.0).floor() as i32, (p[2] * 16.0).floor() as i32);
                                if hash(tx.wrapping_mul(31) ^ ty.wrapping_mul(131), tz ^ ty.wrapping_mul(7)) < 0.35 {
                                    hit_t = tt + 0.9 + hash(tx ^ tz, ty) * 0.8;
                                    c = [c[0] * 0.55, c[1] * 0.55, c[2] * 0.55];
                                }
                            }
                        }
                        // (`unl`: the game's fog, none until far off: near land is as clear as the falling chunks)
                        let fog = 1.0 - (-if unl { (t - 420.0).max(0.0) } else { t } / 1800.0).exp();
                        c = [c[0] + (0.6 - c[0]) * fog, c[1] + (0.72 - c[1]) * fog, c[2] + (0.95 - c[2]) * fog];
                        break;
                    }
                    prev = s;
                    last_step = (s * 0.5).max(0.2).min(4.0);
                    t += last_step;
                }
            }
            // the blocks: through the grid of them (a DDA), the nearest in front of the ground
            if !vox.is_empty() {
                // (into their box)
                let (mut t0, mut t1) = (0.0f32, 1.0e9f32);
                for j in 0..3 {
                    if d[j].abs() < 1e-9 {
                        if cam[j] < vlo[j] as f32 || cam[j] > vhi[j] as f32 { t1 = -1.0; }
                        continue;
                    }
                    let (a0, a1) = ((vlo[j] as f32 - cam[j]) / d[j], (vhi[j] as f32 - cam[j]) / d[j]);
                    t0 = t0.max(a0.min(a1));
                    t1 = t1.min(a0.max(a1));
                }
                if t0 <= t1 {
                    let t = t0 + 1e-4;
                    let p = [cam[0] + d[0] * t, cam[1] + d[1] * t, cam[2] + d[2] * t];
                    let mut cell = [p[0].floor() as i32, p[1].floor() as i32, p[2].floor() as i32];
                    let step = [d[0].signum() as i32, d[1].signum() as i32, d[2].signum() as i32];
                    let mut tmax = [0.0f32; 3];
                    let mut tdel = [0.0f32; 3];
                    for j in 0..3 {
                        tdel[j] = if d[j].abs() < 1e-9 { 1e30 } else { 1.0 / d[j].abs() };
                        let edge = if step[j] > 0 { cell[j] as f32 + 1.0 } else { cell[j] as f32 };
                        tmax[j] = if d[j].abs() < 1e-9 { 1e30 } else { t + (edge - p[j]) / d[j] };
                    }
                    let mut tc = t;
                    let mut face = 1usize;
                    for _ in 0..600 {
                        if tc > t1 + 1.0 || (hit_t > 0.0 && tc > hit_t) {
                            break;
                        }
                        if let Some(col) = vox.get(&(cell[0], cell[1], cell[2])) {
                            hit_t = tc;
                            // (lit by its face: the top brightest, then the sides; its edges a little darker, as the
                            // game's shading and its blocks' textures set them apart)
                            let hp = [cam[0] + d[0] * tc, cam[1] + d[1] * tc, cam[2] + d[2] * tc];
                            let e = (0..3).filter(|&j| j != face).map(|j| { let f = hp[j] - hp[j].floor(); f.min(1.0 - f) }).fold(1.0f32, f32::min);
                            let nf = -(step[face] as f32);
                            let k = (0.42 + 0.58 * (nf * sun[face]).max(0.0)) * [0.85, 1.0, 0.8][face] * if e < 0.06 { 0.72 } else { 1.0 };
                            c = [col[0] * k, col[1] * k, col[2] * k];
                            break;
                        }
                        let j = if tmax[0] < tmax[1] { if tmax[0] < tmax[2] { 0 } else { 2 } } else if tmax[1] < tmax[2] { 1 } else { 2 };
                        tc = tmax[j];
                        tmax[j] += tdel[j];
                        cell[j] += step[j];
                        face = j;
                    }
                }
            }
            // the clouds: a layer of 12-block cells at 192
            if hit_t < 0.0 && d[1].abs() > 1e-4 && *kv.get("clouds").unwrap_or(&1.0) > 0.5 {
                let t = (192.0 - cam[1]) / d[1];
                if t > 0.0 && t < 2000.0 {
                    let p = [cam[0] + d[0] * t, cam[2] + d[2] * t];
                    let cx = (p[0] / 12.0).floor() as i32;
                    let cz = (p[1] / 12.0).floor() as i32;
                    if hash(cx, cz) > 0.62 {
                        hit_t = t;
                        c = [0.92, 0.93, 0.95];
                    }
                }
            }
            let i = (py * w + px) as usize;
            color[i * 4] = srgb(c[0] * nk);
            color[i * 4 + 1] = srgb(c[1] * nk);
            color[i * 4 + 2] = srgb(c[2] * nk * 1.3);
            color[i * 4 + 3] = 255;
            if hit_t > 0.0 {
                // view-space z of the point is -hit_t * dot(d, fwd)
                let zv = -hit_t * (d[0] * fwd[0] + d[1] * fwd[1] + d[2] * fwd[2]);
                depth[i] = (a * zv + b) / -zv;
            }
        }
    }

    // ---- the frame uniform (the prelude's Frame) ----
    let wing = (me[1] - tgt[2]).atan2(me[0] - tgt[0]);
    let mut u: Vec<f32> = Vec::new();
    u.extend_from_slice(&view);
    u.extend_from_slice(&proj);
    u.extend_from_slice(&inv_view);
    u.extend_from_slice(&inv_proj);
    u.extend_from_slice(&[cam[0], cam[1], cam[2], 1.0]);
    u.extend_from_slice(&[w as f32, h as f32, 1.0 / w as f32, 1.0 / h as f32]);
    u.extend_from_slice(&[time, if sun[1] < 0.0 { 0.6 } else { 0.25 }, 0.0, 0.0]);
    u.extend_from_slice(&[sun[0], sun[1], sun[2], 0.0]);
    if sunel.is_some() {
        // (the sky's and the fog's colours as the game's go at that hour: the fog reddened by a low sun)
        let m = |a: f32, b: f32| a + (b - a) * dayk;
        u.extend_from_slice(&[m(0.03, 0.47), m(0.04, 0.65), m(0.08, 1.0), 1.0]);
        u.extend_from_slice(&[m(0.04, 0.7) + 0.35 * warm * dayk, m(0.05, 0.8) - 0.15 * warm * dayk, m(0.09, 1.0) - 0.45 * warm * dayk, 1.0]);
    } else {
        if night { u.extend_from_slice(&[0.03, 0.04, 0.08, 1.0]); } else { u.extend_from_slice(&[0.47, 0.65, 1.0, 1.0]); }
        u.extend_from_slice(&[0.7, 0.8, 1.0, 1.0]);
    }
    u.extend_from_slice(&[near, far, 512.0, fov]);
    u.extend_from_slice(&[tgt[0], tgt[1], tgt[2], time]);
    u.extend_from_slice(&[tgt[0].floor() + 0.5, tgt[2].floor() + 0.5, wing, laser]);
    u.extend_from_slice(&[g("seed", 37.0), 1.0, 0.0, (tgt[1] - 1.0e-3).floor()]);
    // (strike.rs's df_reach)
    let reach = (360.0 - ((me[0] - tgt[0]).powi(2) + (me[1] - tgt[2]).powi(2)).sqrt()).max(40.0);
    u.extend_from_slice(&[g("mode", 0.0), g("style", 0.0), g("reach", reach), g("colour", 0.0)]);
    // (camera_rest: none, the camera near the origin)
    u.extend_from_slice(&[0.0; 4]);
    // (the previous frame's camera: the same, the history valid)
    u.extend_from_slice(&view);
    u.extend_from_slice(&proj);
    u.extend_from_slice(&[cam[0], cam[1], cam[2], 1.0]);

    let _ = nk;
    Shot { w, h, color, depth, u, frames, hist: g("hist", 0.0) as u32, hdt: g("hdt", 0.05) }
}

async fn run(shader_path: &str, out: &str, shots: &[Shot], gpu: &str) {
    let (w, h) = (shots[0].w, shots[0].h);
    let instance = wgpu::Instance::new(wgpu::InstanceDescriptor { backends: wgpu::Backends::VULKAN, ..wgpu::InstanceDescriptor::new_without_display_handle() });
    let adapters = instance.enumerate_adapters(wgpu::Backends::VULKAN).await;
    // (`gpu=cpu`: the CPU's own (lavapipe; with VK_ICD_FILENAMES on its icd alone the real GPU is never touched), for
    // previews while the game has the GPU; otherwise a real GPU if there is one, else, as with VK_ICD_FILENAMES set to
    // lavapipe's while the game has the GPU, the CPU's)
    let cpu = gpu == "cpu";
    let pick = |soft: bool| {
        adapters
            .iter()
            .find(|a| if cpu { a.get_info().device_type == wgpu::DeviceType::Cpu } else { a.get_info().name.contains(gpu) && (soft || a.get_info().device_type != wgpu::DeviceType::Cpu) })
            .cloned()
    };
    let adapter = pick(false).or_else(|| pick(true)).expect("no such gpu");
    eprintln!("adapter: {}", adapter.get_info().name);
    let (device, queue) = adapter
        // (as many texture layers as the GPU takes: the game's block sprite arrays hold every block texture)
        .request_device(&wgpu::DeviceDescriptor {
            required_features: wgpu::Features::TIMESTAMP_QUERY | wgpu::Features::CLEAR_TEXTURE,
            required_limits: wgpu::Limits { max_texture_array_layers: adapter.limits().max_texture_array_layers, ..Default::default() },
            ..Default::default()
        })
        .await
        .unwrap();
    let prelude = include_str!("../../wgslcheck/prelude.wgsl");
    let src = format!("{prelude}\n{}", std::fs::read_to_string(shader_path).unwrap());
    let src_has_half = src.contains("fn fs_half(");
    let t_compile = std::time::Instant::now();
    let module = device.create_shader_module(wgpu::ShaderModuleDescriptor { label: None, source: wgpu::ShaderSource::Wgsl(src.into()) });
    let size = wgpu::Extent3d { width: w, height: h, depth_or_array_layers: 1 };
    let mk = |format, usage| {
        device.create_texture(&wgpu::TextureDescriptor { label: None, size, mip_level_count: 1, sample_count: 1, dimension: wgpu::TextureDimension::D2, format, usage, view_formats: &[] })
    };
    let scene = mk(wgpu::TextureFormat::Rgba8Unorm, wgpu::TextureUsages::TEXTURE_BINDING | wgpu::TextureUsages::COPY_DST);
    let dsrc = mk(wgpu::TextureFormat::R32Float, wgpu::TextureUsages::TEXTURE_BINDING | wgpu::TextureUsages::COPY_DST);
    let dtex = mk(wgpu::TextureFormat::Depth32Float, wgpu::TextureUsages::TEXTURE_BINDING | wgpu::TextureUsages::RENDER_ATTACHMENT);
    let target = mk(wgpu::TextureFormat::Rgba8Unorm, wgpu::TextureUsages::RENDER_ATTACHMENT | wgpu::TextureUsages::COPY_SRC);
    let hist = mk(wgpu::TextureFormat::Rgba8Unorm, wgpu::TextureUsages::TEXTURE_BINDING | wgpu::TextureUsages::COPY_DST);
    let hview = hist.create_view(&Default::default());

    // depth: written from the R32 texture through frag_depth
    let dshader = device.create_shader_module(wgpu::ShaderModuleDescriptor {
        label: None,
        source: wgpu::ShaderSource::Wgsl(
            r#"
@group(0) @binding(0) var src: texture_2d<f32>;
@vertex fn vs(@builtin(vertex_index) i: u32) -> @builtin(position) vec4<f32> {
    let p = vec2<f32>(f32((i << 1u) & 2u), f32(i & 2u));
    return vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
@fragment fn fs(@builtin(position) pos: vec4<f32>) -> @builtin(frag_depth) f32 {
    return textureLoad(src, vec2<i32>(pos.xy), 0).r;
}"#
            .into(),
        ),
    });
    let dpipe = device.create_render_pipeline(&wgpu::RenderPipelineDescriptor {
        label: None,
        layout: None,
        vertex: wgpu::VertexState { module: &dshader, entry_point: Some("vs"), compilation_options: Default::default(), buffers: &[] },
        fragment: Some(wgpu::FragmentState { module: &dshader, entry_point: Some("fs"), compilation_options: Default::default(), targets: &[] }),
        primitive: Default::default(),
        depth_stencil: Some(wgpu::DepthStencilState {
            format: wgpu::TextureFormat::Depth32Float,
            depth_write_enabled: Some(true),
            depth_compare: Some(wgpu::CompareFunction::Always),
            stencil: Default::default(),
            bias: Default::default(),
        }),
        multisample: Default::default(),
        multiview_mask: None,
        cache: None,
    });
    let dbg = device.create_bind_group(&wgpu::BindGroupDescriptor {
        label: None,
        layout: &dpipe.get_bind_group_layout(0),
        entries: &[wgpu::BindGroupEntry { binding: 0, resource: wgpu::BindingResource::TextureView(&dsrc.create_view(&Default::default())) }],
    });
    let dview = dtex.create_view(&Default::default());
    let ubuf = device.create_buffer(&wgpu::BufferDescriptor { label: None, size: (shots[0].u.len() * 4) as u64, usage: wgpu::BufferUsages::UNIFORM | wgpu::BufferUsages::COPY_DST, mapped_at_creation: false });
    let tex_entry = |binding, sample_type| wgpu::BindGroupLayoutEntry {
        binding,
        visibility: wgpu::ShaderStages::FRAGMENT,
        ty: wgpu::BindingType::Texture { sample_type, view_dimension: wgpu::TextureViewDimension::D2, multisampled: false },
        count: None,
    };
    let entries = [
            tex_entry(0, wgpu::TextureSampleType::Float { filterable: true }),
            tex_entry(1, wgpu::TextureSampleType::Depth),
            wgpu::BindGroupLayoutEntry { binding: 2, visibility: wgpu::ShaderStages::FRAGMENT, ty: wgpu::BindingType::Sampler(wgpu::SamplerBindingType::Filtering), count: None },
            wgpu::BindGroupLayoutEntry { binding: 3, visibility: wgpu::ShaderStages::FRAGMENT, ty: wgpu::BindingType::Sampler(wgpu::SamplerBindingType::NonFiltering), count: None },
            wgpu::BindGroupLayoutEntry {
                binding: 4,
                visibility: wgpu::ShaderStages::FRAGMENT | wgpu::ShaderStages::VERTEX,
                ty: wgpu::BindingType::Buffer { ty: wgpu::BufferBindingType::Uniform, has_dynamic_offset: false, min_binding_size: None },
                count: None,
            },
            wgpu::BindGroupLayoutEntry {
                binding: 5,
                visibility: wgpu::ShaderStages::FRAGMENT,
                ty: wgpu::BindingType::Buffer { ty: wgpu::BufferBindingType::Storage { read_only: true }, has_dynamic_offset: false, min_binding_size: None },
                count: None,
            },
            // (the half-size stage's pictures, for the join)
            tex_entry(6, wgpu::TextureSampleType::Float { filterable: true }),
            tex_entry(7, wgpu::TextureSampleType::Float { filterable: true }),
        ];
    // (the history, binding 17 of a pass that asked for it: the previous frame's picture)
    let history_entry = tex_entry(17, wgpu::TextureSampleType::Float { filterable: true });
    // (the game's block sprite arrays, as a mod with the atlas capability has them at bindings 8 and 9 (the fork's API
    // 10): $PREVIEW_ATLAS, tools/hu_atlas.py's stand-in made from the player's own resources, or one white layer)
    let atlas_entries = [
        wgpu::BindGroupLayoutEntry {
            binding: 8,
            visibility: wgpu::ShaderStages::FRAGMENT,
            ty: wgpu::BindingType::Texture { sample_type: wgpu::TextureSampleType::Float { filterable: true }, view_dimension: wgpu::TextureViewDimension::D2Array, multisampled: false },
            count: None,
        },
        wgpu::BindGroupLayoutEntry { binding: 9, visibility: wgpu::ShaderStages::FRAGMENT, ty: wgpu::BindingType::Sampler(wgpu::SamplerBindingType::Filtering), count: None },
    ];
    let main_entries: Vec<wgpu::BindGroupLayoutEntry> = entries[..6].iter().chain(&atlas_entries).chain(std::iter::once(&history_entry)).cloned().collect();
    let join_entries: Vec<wgpu::BindGroupLayoutEntry> = entries.iter().chain(&atlas_entries).chain(std::iter::once(&history_entry)).cloned().collect();
    let bgl = device.create_bind_group_layout(&wgpu::BindGroupLayoutDescriptor { label: None, entries: &main_entries });
    let bgl_join = device.create_bind_group_layout(&wgpu::BindGroupLayoutDescriptor { label: None, entries: &join_entries });
    let (atlas_w, atlas_layers, atlas_levels, atlas_bytes) = match std::env::var("PREVIEW_ATLAS") {
        Ok(path) => {
            let b = std::fs::read(path).expect("PREVIEW_ATLAS");
            let u = |i: usize| u32::from_le_bytes([b[4 * i], b[4 * i + 1], b[4 * i + 2], b[4 * i + 3]]);
            (u(0), u(2), u(3), b[16..].to_vec())
        }
        Err(_) => (1, 1, 1, vec![255u8; 4]),
    };
    let atlas = device.create_texture(&wgpu::TextureDescriptor {
        label: None,
        size: wgpu::Extent3d { width: atlas_w, height: atlas_w, depth_or_array_layers: atlas_layers },
        mip_level_count: atlas_levels,
        sample_count: 1,
        dimension: wgpu::TextureDimension::D2,
        format: wgpu::TextureFormat::Rgba8Unorm,
        usage: wgpu::TextureUsages::TEXTURE_BINDING | wgpu::TextureUsages::COPY_DST,
        view_formats: &[],
    });
    {
        let mut at = 0usize;
        for lv in 0..atlas_levels {
            let s = (atlas_w >> lv).max(1);
            let n = (s * s * 4 * atlas_layers) as usize;
            queue.write_texture(
                wgpu::TexelCopyTextureInfo { texture: &atlas, mip_level: lv, origin: wgpu::Origin3d::ZERO, aspect: wgpu::TextureAspect::All },
                &atlas_bytes[at..at + n],
                wgpu::TexelCopyBufferLayout { offset: 0, bytes_per_row: Some(4 * s), rows_per_image: Some(s) },
                wgpu::Extent3d { width: s, height: s, depth_or_array_layers: atlas_layers },
            );
            at += n;
        }
    }
    let atlas_view = atlas.create_view(&wgpu::TextureViewDescriptor { dimension: Some(wgpu::TextureViewDimension::D2Array), ..Default::default() });
    let atlas_sampler = device.create_sampler(&wgpu::SamplerDescriptor {
        address_mode_u: wgpu::AddressMode::Repeat,
        address_mode_v: wgpu::AddressMode::Repeat,
        ..Default::default()
    });
    // (the mod's data, as render.set-data gives it: $PREVIEW_DATA, or the one word 0 the game binds without it)
    let mut words: Vec<u32> = vec![0];
    let read_words = |path: &str, words: &mut Vec<u32>| {
        for l in std::fs::read_to_string(path).unwrap().lines() {
            let mut it = l.split_whitespace();
            let (Some(i), Some(v)) = (it.next(), it.next()) else { continue };
            let i: usize = i.parse().unwrap();
            if words.len() <= i {
                words.resize(i + 1, 0);
            }
            words[i] = match v.strip_suffix('u') {
                Some(u) => u.parse().unwrap(),
                None => v.parse::<f32>().unwrap().to_bits(),
            };
        }
    };
    if let Ok(path) = std::env::var("PREVIEW_DATA") {
        read_words(&path, &mut words);
    }
    // (and with $PREVIEW_DATA_SHOTS a folder: shot n's own words laid over those from its NN.txt, if there is one, as
    // a tick's words the game gives (the World Eater's pieces, strike/we_fx.rs))
    let per_shot: Vec<Vec<u32>> = (0..shots.len())
        .map(|n| {
            let mut w = words.clone();
            if let Ok(dir) = std::env::var("PREVIEW_DATA_SHOTS") {
                let f = format!("{dir}/{n:02}.txt");
                if std::path::Path::new(&f).exists() {
                    read_words(&f, &mut w);
                }
            }
            w
        })
        .collect();
    let dlen = per_shot.iter().map(Vec::len).max().unwrap_or(1).max(words.len());
    let dbuf = {
        use wgpu::util::DeviceExt;
        let mut w0 = per_shot.first().cloned().unwrap_or(words.clone());
        w0.resize(dlen, 0);
        device.create_buffer_init(&wgpu::util::BufferInitDescriptor { label: None, contents: bytemuck::cast_slice(&w0), usage: wgpu::BufferUsages::STORAGE | wgpu::BufferUsages::COPY_DST })
    };
    let lin = device.create_sampler(&wgpu::SamplerDescriptor { mag_filter: wgpu::FilterMode::Linear, min_filter: wgpu::FilterMode::Linear, ..Default::default() });
    let nea = device.create_sampler(&Default::default());
    let sview = scene.create_view(&Default::default());
    // (the half-size stage's pictures, as the game makes them: half the width and height, rounded up)
    let half_size = wgpu::Extent3d { width: w.div_ceil(2), height: h.div_ceil(2), depth_or_array_layers: 1 };
    let half_tex = || {
        device
            .create_texture(&wgpu::TextureDescriptor {
                label: None,
                size: half_size,
                mip_level_count: 1,
                sample_count: 1,
                dimension: wgpu::TextureDimension::D2,
                format: wgpu::TextureFormat::Rgba16Float,
                usage: wgpu::TextureUsages::RENDER_ATTACHMENT | wgpu::TextureUsages::TEXTURE_BINDING,
                view_formats: &[],
            })
            .create_view(&Default::default())
    };
    let halves = [half_tex(), half_tex()];
    let mut bentries = vec![
        wgpu::BindGroupEntry { binding: 0, resource: wgpu::BindingResource::TextureView(&sview) },
        wgpu::BindGroupEntry { binding: 1, resource: wgpu::BindingResource::TextureView(&dview) },
        wgpu::BindGroupEntry { binding: 2, resource: wgpu::BindingResource::Sampler(&lin) },
        wgpu::BindGroupEntry { binding: 3, resource: wgpu::BindingResource::Sampler(&nea) },
        wgpu::BindGroupEntry { binding: 4, resource: ubuf.as_entire_binding() },
        wgpu::BindGroupEntry { binding: 5, resource: dbuf.as_entire_binding() },
        wgpu::BindGroupEntry { binding: 8, resource: wgpu::BindingResource::TextureView(&atlas_view) },
        wgpu::BindGroupEntry { binding: 9, resource: wgpu::BindingResource::Sampler(&atlas_sampler) },
        wgpu::BindGroupEntry { binding: 17, resource: wgpu::BindingResource::TextureView(&hview) },
    ];
    let bg = device.create_bind_group(&wgpu::BindGroupDescriptor { label: None, layout: &bgl, entries: &bentries });
    bentries.push(wgpu::BindGroupEntry { binding: 6, resource: wgpu::BindingResource::TextureView(&halves[0]) });
    bentries.push(wgpu::BindGroupEntry { binding: 7, resource: wgpu::BindingResource::TextureView(&halves[1]) });
    let bg_join = device.create_bind_group(&wgpu::BindGroupDescriptor { label: None, layout: &bgl_join, entries: &bentries });
    let pl = device.create_pipeline_layout(&wgpu::PipelineLayoutDescriptor { label: None, bind_group_layouts: &[Some(&bgl)], immediate_size: 0 });
    let pl_join = device.create_pipeline_layout(&wgpu::PipelineLayoutDescriptor { label: None, bind_group_layouts: &[Some(&bgl_join)], immediate_size: 0 });
    let target_of = |format| Some(wgpu::ColorTargetState { format, blend: None, write_mask: wgpu::ColorWrites::ALL });
    let pipeline = |layout, entry: &str, targets: &[Option<wgpu::ColorTargetState>]| {
        device.create_render_pipeline(&wgpu::RenderPipelineDescriptor {
            label: None,
            layout: Some(layout),
            vertex: wgpu::VertexState { module: &module, entry_point: Some("horizon_mod_post_vertex"), compilation_options: Default::default(), buffers: &[] },
            fragment: Some(wgpu::FragmentState { module: &module, entry_point: Some(entry), compilation_options: Default::default(), targets }),
            primitive: Default::default(),
            depth_stencil: None,
            multisample: Default::default(),
            multiview_mask: None,
            cache: None,
        })
    };
    // (the two stages when the pass has them, unless a game without them is asked for; the half-size stage writes both
    // its pictures here, as the payload's does)
    let split = src_has_half && std::env::var("PREVIEW_WHOLE").is_err();
    let pipe = if split {
        pipeline(&pl_join, "fs_join", &[target_of(wgpu::TextureFormat::Rgba8Unorm)])
    } else {
        pipeline(&pl, "fs_main", &[target_of(wgpu::TextureFormat::Rgba8Unorm)])
    };
    let half_pipe = split.then(|| pipeline(&pl, "fs_half", &[target_of(wgpu::TextureFormat::Rgba16Float), target_of(wgpu::TextureFormat::Rgba16Float)]));
    eprintln!("compile: {:.0} ms", t_compile.elapsed().as_secs_f64() * 1000.0);
    let qs = device.create_query_set(&wgpu::QuerySetDescriptor { label: None, ty: wgpu::QueryType::Timestamp, count: 4 });
    let qbuf = device.create_buffer(&wgpu::BufferDescriptor { label: None, size: 32, usage: wgpu::BufferUsages::QUERY_RESOLVE | wgpu::BufferUsages::COPY_SRC, mapped_at_creation: false });
    let qread = device.create_buffer(&wgpu::BufferDescriptor { label: None, size: 32, usage: wgpu::BufferUsages::MAP_READ | wgpu::BufferUsages::COPY_DST, mapped_at_creation: false });
    let tview = target.create_view(&Default::default());
    let mut warm = shots.iter().any(|s| s.frames > 1);
    for (n, sh) in shots.iter().enumerate() {
    {
        let mut w = per_shot[n].clone();
        w.resize(dlen, 0);
        queue.write_buffer(&dbuf, 0, bytemuck::cast_slice(&w));
    }
    queue.write_texture(scene.as_image_copy(), &sh.color, wgpu::TexelCopyBufferLayout { offset: 0, bytes_per_row: Some(w * 4), rows_per_image: None }, size);
    queue.write_texture(dsrc.as_image_copy(), bytemuck::cast_slice(&sh.depth), wgpu::TexelCopyBufferLayout { offset: 0, bytes_per_row: Some(w * 4), rows_per_image: None }, size);
    queue.write_buffer(&ubuf, 0, bytemuck::cast_slice(&sh.u));
    {
        let mut enc = device.create_command_encoder(&Default::default());
        {
            let mut pass = enc.begin_render_pass(&wgpu::RenderPassDescriptor {
                label: None,
                color_attachments: &[],
                depth_stencil_attachment: Some(wgpu::RenderPassDepthStencilAttachment {
                    view: &dview,
                    depth_ops: Some(wgpu::Operations { load: wgpu::LoadOp::Clear(0.0), store: wgpu::StoreOp::Store }),
                    stencil_ops: None,
                }),
                ..Default::default()
            });
            pass.set_pipeline(&dpipe);
            pass.set_bind_group(0, &dbg, &[]);
            pass.draw(0..3, 0..1);
        }
        queue.submit([enc.finish()]);
    }

    // (the history: the frames before this one, each drawn with the one before it as its history; the first has none)
    if sh.hist > 0 {
        let mut u = sh.u.clone();
        let clock = u[91];
        // (a clear history)
        let mut enc = device.create_command_encoder(&Default::default());
        enc.clear_texture(&hist, &Default::default());
        queue.submit([enc.finish()]);
        for k in (1..=sh.hist).rev() {
            u[91] = clock - k as f32 * sh.hdt;
            u[143] = if k == sh.hist { 0.0 } else { 1.0 };
            queue.write_buffer(&ubuf, 0, bytemuck::cast_slice(&u));
            let mut enc = device.create_command_encoder(&Default::default());
            {
                let at = Some(wgpu::RenderPassColorAttachment { view: &tview, depth_slice: None, resolve_target: None, ops: wgpu::Operations { load: wgpu::LoadOp::Clear(wgpu::Color::BLACK), store: wgpu::StoreOp::Store } });
                let mut pass = enc.begin_render_pass(&wgpu::RenderPassDescriptor { label: None, color_attachments: &[at], ..Default::default() });
                pass.set_pipeline(&pipe);
                pass.set_bind_group(0, &bg, &[]);
                pass.draw(0..3, 0..1);
            }
            enc.copy_texture_to_texture(target.as_image_copy(), hist.as_image_copy(), size);
            queue.submit([enc.finish()]);
        }
        queue.write_buffer(&ubuf, 0, bytemuck::cast_slice(&sh.u));
    }
    let mut times = Vec::new();
    // (timing: the GPU's clocks brought up first, so the first shot's numbers are not a cold card's)
    let draws = sh.frames.max(1) + if warm { 40 } else { 0 };
    warm = false;
    for _ in 0..draws {
        let mut enc = device.create_command_encoder(&Default::default());
        let attach = |view| {
            Some(wgpu::RenderPassColorAttachment {
                view,
                depth_slice: None,
                resolve_target: None,
                ops: wgpu::Operations { load: wgpu::LoadOp::Clear(wgpu::Color::BLACK), store: wgpu::StoreOp::Store },
            })
        };
        if let Some(half_pipe) = &half_pipe {
            let mut pass = enc.begin_render_pass(&wgpu::RenderPassDescriptor {
                label: None,
                color_attachments: &[attach(&halves[0]), attach(&halves[1])],
                timestamp_writes: Some(wgpu::RenderPassTimestampWrites { query_set: &qs, beginning_of_pass_write_index: Some(0), end_of_pass_write_index: Some(2) }),
                ..Default::default()
            });
            pass.set_pipeline(half_pipe);
            pass.set_bind_group(0, &bg, &[]);
            pass.draw(0..3, 0..1);
        }
        {
            let mut pass = enc.begin_render_pass(&wgpu::RenderPassDescriptor {
                label: None,
                color_attachments: &[attach(&tview)],
                timestamp_writes: Some(wgpu::RenderPassTimestampWrites {
                    query_set: &qs,
                    beginning_of_pass_write_index: Some(if split { 3 } else { 0 }),
                    end_of_pass_write_index: Some(1),
                }),
                ..Default::default()
            });
            pass.set_pipeline(&pipe);
            pass.set_bind_group(0, if split { &bg_join } else { &bg }, &[]);
            pass.draw(0..3, 0..1);
        }
        enc.resolve_query_set(&qs, 0..if split { 4 } else { 2 }, &qbuf, 0);
        enc.copy_buffer_to_buffer(&qbuf, 0, &qread, 0, 32);
        queue.submit([enc.finish()]);
        qread.slice(..).map_async(wgpu::MapMode::Read, |_| {});
        device.poll(wgpu::PollType::wait_indefinitely()).unwrap();
        let ts: Vec<u64> = bytemuck::cast_slice(&qread.slice(..).get_mapped_range().unwrap()).to_vec();
        qread.unmap();
        let ms = |a: u64, b: u64| b.wrapping_sub(a) as f64 * queue.get_timestamp_period() as f64 / 1.0e6;
        times.push((ms(ts[0], ts[1]), if split { ms(ts[0], ts[2]) } else { 0.0 }, if split { ms(ts[3], ts[1]) } else { 0.0 }));
    }
    let keep = times.len() - sh.frames.max(1) as usize;
    let times = &mut times[keep..];
    times.sort_by(|a, b| a.0.total_cmp(&b.0));
    let (all, half, join) = times[times.len() / 2];
    if split {
        eprintln!("{n:02}: pass {all:.2} ms (median of {}; the half-size stage {half:.2}, the join {join:.2})", times.len());
    } else {
        eprintln!("{n:02}: pass {all:.2} ms (median of {})", times.len());
    }

    let pad = (w * 4).div_ceil(256) * 256;
    let rb = device.create_buffer(&wgpu::BufferDescriptor { label: None, size: (pad * h) as u64, usage: wgpu::BufferUsages::MAP_READ | wgpu::BufferUsages::COPY_DST, mapped_at_creation: false });
    let mut enc = device.create_command_encoder(&Default::default());
    enc.copy_texture_to_buffer(
        target.as_image_copy(),
        wgpu::TexelCopyBufferInfo { buffer: &rb, layout: wgpu::TexelCopyBufferLayout { offset: 0, bytes_per_row: Some(pad), rows_per_image: None } },
        size,
    );
    queue.submit([enc.finish()]);
    rb.slice(..).map_async(wgpu::MapMode::Read, |_| {});
    device.poll(wgpu::PollType::wait_indefinitely()).unwrap();
    let data = rb.slice(..).get_mapped_range().unwrap();
    let mut img = Vec::with_capacity((w * h * 4) as usize);
    for y in 0..h {
        img.extend_from_slice(&data[(y * pad) as usize..(y * pad + w * 4) as usize]);
    }
    drop(data);
    rb.unmap();
    let f = std::fs::File::create(format!("{out}/{n:02}.png")).unwrap();
    let mut e = png::Encoder::new(std::io::BufWriter::new(f), w, h);
    e.set_color(png::ColorType::Rgba);
    e.set_depth(png::BitDepth::Eight);
    e.write_header().unwrap().write_image_data(&img).unwrap();
}
}
