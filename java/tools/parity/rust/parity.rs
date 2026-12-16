//! The Java port's parity dump: plays a laser's plan over a fixed synthetic land (tools/parity/land*.txt.gz in the Java
//! port's branch) and writes one line per event. Installed as `mod/src/strike/parity.rs` of a copy of 0.5.16 with
//! `#[cfg(test)] mod parity;` added to strike.rs (compare.py --rust does both):
//!
//!     PARITY_LASER=nuke PARITY_LAND=land-big.txt.gz PARITY_OUT=dir PARITY_SCENARIOS=near,1,0,300:far,1,0,2000 \
//!         cargo test --release parity_dump -- --ignored --nocapture
//!
//! A scenario is `name,terrain(0|1),variant,Z` (the player stands at (10.5, 66, Z); variant is the approach, 1 the Payload's and the Nuke's alt blast); scenarios are joined with `:`.
//! An optional `,OX,OZ` moves the whole scenario (target, player and land) that far from the world's origin.
//! The files are `rust-LASER[-name].txt` (a scenario named `main` has no suffix).
use crate::strike::{plan, Act, Target};

use std::collections::{BTreeMap, HashMap};
use std::fmt::Write as _;

struct Col {
    top: i32,
    runs: Vec<(i32, &'static str)>,
}
/// The test's land, loaded once and read from every scenario's thread (see parity_dump).
static LAND: std::sync::OnceLock<HashMap<(i32, i32), Col>> = std::sync::OnceLock::new();
/// How far the scenario running is moved from the land file's place (its OX, OZ): the land's column (x, z) is the file's (x - OX, z - OZ).
static OFF: [std::sync::atomic::AtomicI32; 2] = [std::sync::atomic::AtomicI32::new(0), std::sync::atomic::AtomicI32::new(0)];
fn off() -> (i32, i32) {
    (OFF[0].load(std::sync::atomic::Ordering::Relaxed), OFF[1].load(std::sync::atomic::Ordering::Relaxed))
}
fn is_plant(n: &str) -> bool {
    ["short_grass", "poppy", "fern", "tall_grass", "dead_bush"].iter().any(|p| n.ends_with(p))
}
fn block(c: &Col, y: i32) -> &'static str {
    if y >= c.top {
        return "minecraft:air";
    }
    c.runs.iter().rev().find(|r| r.0 <= y).map_or("minecraft:stone", |r| r.1)
}
/// One above the highest block that is not air, a plant, leaves or a fluid (logs count).
fn ground(x: i32, z: i32) -> Option<i32> {
    (|| {
        let l = LAND.get()?;
        let (ox, oz) = off();
        let c = l.get(&(x - ox, z - oz))?;
        for y in (c.runs[0].0..c.top).rev() {
            let n = block(c, y);
            if n.ends_with("air") || n.ends_with("_leaves") || n.ends_with("water") || n.ends_with("lava") || is_plant(n) {
                continue;
            }
            return Some(y + 1);
        }
        Some(c.runs[0].0)
    })()
}
/// Whether a made-up lake lies over the land (the Earthquake's variant 1): WET_DEEP deep over every column within WET_R of
/// the target with (x + z) from it over WET_EDGE, its blocks still the land's (ParityLand.water on the Java side).
static LAKE: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
const WET_DEEP: i32 = 4;
const WET_R: i64 = 110;
const WET_EDGE: i32 = 15;
/// How deep the water over column (x, z)'s ground stands (ground.rs's `water`: the height without leaves over the bed), where
/// there is any: the Earthquake's surveys are answered with it (`set_test_wet`).
fn wet(x: i32, z: i32) -> Option<i32> {
    let l = LAND.get()?;
    let (ox, oz) = off();
    let c = l.get(&(x - ox, z - oz))?;
    let g = ground(x, z)?;
    let mut top = c.runs[0].0;
    for y in (c.runs[0].0..c.top).rev() {
        let n = block(c, y);
        if n.ends_with("air") || n.ends_with("_leaves") || is_plant(n) {
            continue;
        }
        top = y + 1;
        break;
    }
    let mut d = (top - g).max(0);
    let (dx, dz) = (x - 10 - ox, z + 3 - oz);
    if LAKE.load(std::sync::atomic::Ordering::Relaxed) && dx + dz > WET_EDGE && i64::from(dx) * i64::from(dx) + i64::from(dz) * i64::from(dz) <= WET_R * WET_R {
        d = d.max(WET_DEEP);
    }
    (d > 0).then_some(d)
}
fn load(path: &str) {
    let out = std::process::Command::new("gzip").args(["-dc", path]).output().expect("gzip");
    let text = String::from_utf8(out.stdout).unwrap();
    let mut names: HashMap<String, &'static str> = HashMap::new();
    let mut l = HashMap::new();
    {
        for line in text.lines() {
            let mut it = line.split(' ');
            let (x, z, top): (i32, i32, i32) = (it.next().unwrap().parse().unwrap(), it.next().unwrap().parse().unwrap(), it.next().unwrap().parse().unwrap());
            let runs = it
                .map(|r| {
                    let (y, n) = r.split_once(':').unwrap();
                    let n = *names.entry(n.to_string()).or_insert_with(|| Box::leak(n.to_string().into_boxed_str()));
                    (y.parse().unwrap(), n)
                })
                .collect();
            l.insert((x, z), Col { top, runs });
        }
    }
    let _ = LAND.set(l);
}
fn answer(x: i32, z: i32, below: u32, above: u32) -> Option<(i32, Vec<&'static str>)> {
    (|| {
        let l = LAND.get()?;
        let (ox, oz) = off();
        let c = l.get(&(x - ox, z - oz))?;
        Some((c.top, (c.top - below as i32..c.top + above as i32).map(|y| block(c, y)).collect()))
    })()
}

fn fnv(words: &[u32]) -> String {
    let mut h: u64 = 0xcbf29ce484222325;
    for w in words {
        for b in w.to_le_bytes() {
            h = (h ^ u64::from(b)).wrapping_mul(0x100000001b3);
        }
    }
    format!("{h:016x}")
}
fn hash_cols(c: &[(i32, i32)]) -> String {
    let w: Vec<u32> = c.iter().flat_map(|&(x, z)| [x as u32, z as u32]).collect();
    fnv(&w)
}
/// A time to 4 places (-0.0000 as 0.0000).
fn ft(t: f32) -> String {
    let s = format!("{:.4}", f64::from(t));
    if s == "-0.0000" { "0.0000".into() } else { s }
}
/// A `playsound` command as the sound line it stands for: `sound E vol pitch at` (at `-` near the player).
fn cmd_line(ts: &str, c: &str) -> String {
    let t: Vec<&str> = c.split(' ').collect();
    if t[0] != "playsound" {
        return format!("cmd {ts} {c}");
    }
    let n = |s: &str| format!("{:.3}", s.parse::<f64>().unwrap());
    let p = |s: &str| format!("{:.2}", s.parse::<f64>().unwrap());
    let at = |a: &[&str]| format!("{:.2},{:.2},{:.2}", a[0].parse::<f64>().unwrap(), a[1].parse::<f64>().unwrap(), a[2].parse::<f64>().unwrap());
    if t[4] == "~" {
        format!("sound {ts} {} {} {} -", t[1], n(t[7]), p(t[8]))
    } else if t[2] == "block" {
        format!("sound {ts} {} {} {} {}", t[1], n(t[7]), p(t[8]), at(&t[4..7]))
    } else {
        format!("sound {ts} {} {} {} {} far", t[1], n(t[9]), p(t[8]), at(&t[4..7]))
    }
}
fn key(t: f32) -> u32 {
    let b = t.to_bits();
    if b >> 31 == 1 { !b } else { b | 0x8000_0000 }
}
/// A fill as `run x z y0 y1 S|A block only` (S: from the surface).
fn norm_fill(f: &str) -> String {
    let f = f.strip_suffix(" strict").unwrap_or(f);
    let (surface, xz, rest) = match f.strip_prefix("execute positioned ") {
        Some(r) => {
            let (pre, rest) = r.split_once(" run ").unwrap();
            let t: Vec<&str> = pre.split(' ').collect();
            (true, Some((t[0].to_string(), t[2].to_string())), rest)
        }
        None => (false, None, f),
    };
    let t: Vec<&str> = rest.split(' ').collect();
    let (x, z) = xz.unwrap_or_else(|| (t[1].to_string(), t[3].to_string()));
    let only = if t.len() > 9 { t[9] } else { "-" };
    format!("{x} {z} {} {} {} {} {only}", t[2].trim_start_matches('~'), t[5].trim_start_matches('~'), if surface { "S" } else { "A" }, t[7])
}

/// The shader seed: 37, or PARITY_SEED from the environment (the Java side, LaserParityTest.seed, reads the same).
fn seed() -> f32 {
    std::env::var("PARITY_SEED").ok().and_then(|v| v.parse().ok()).unwrap_or(37.0)
}

fn scenario(laser: &'static crate::lasers::Laser, name: &str, terrain: bool, me: [f64; 3], variant: usize, out_dir: &str) {
    let (ox, oz) = off();
    let target = Target { block: [10 + ox, 64, -3 + oz], point: [10.5 + f64::from(ox), 65.0, -2.5 + f64::from(oz)] };
    let me = [me[0] + f64::from(ox), me[1], me[2] + f64::from(oz)];
    crate::columns::clear();
    crate::ground::set_test(Some(ground));
    // (the Earthquake's surveys carry the water over the ground, as in the game; its variant 1 a made-up lake too: `wet`)
    if laser.key == "earthquake" {
        LAKE.store(variant == 1, std::sync::atomic::Ordering::Relaxed);
        crate::ground::set_test_wet(Some(wet));
    }
    let mut ev: BTreeMap<(u32, u64), (f32, Act)> = BTreeMap::new();
    let mut seq = 0u64;
    let mut add = |ev: &mut BTreeMap<(u32, u64), (f32, Act)>, v: Vec<(f32, Act)>| {
        for e in v {
            ev.insert((key(e.0), seq), e);
            seq += 1;
        }
    };
    // (written to the file line by line, never held whole: a big laser's dump is gigabytes, and a plan that keeps scheduling more
    // work under the test's instant answers must not take the machine down; it stops at the strike's length plus CUT_AFTER s or
    // MAX_PENDING events waiting, and says where)
    let file = if name == "main" { format!("rust-{}.txt", laser.key) } else { format!("rust-{}-{name}.txt", laser.key) };
    let mut s = Lines { out: std::io::BufWriter::new(std::fs::File::create(format!("{out_dir}/{file}")).unwrap()), kinds: BTreeMap::new(), cur: String::new(), bytes: 0 };
    const CUT_AFTER: f32 = 120.0;
    const MAX_PENDING: usize = 3_000_000;
    // (and a size and a wall-clock bound, as the Java dump has: PARITY_MAX_BYTES, default 4 GiB; PARITY_MAX_SECONDS, default 900)
    let max_bytes: u64 = std::env::var("PARITY_MAX_BYTES").ok().and_then(|v| v.parse().ok()).unwrap_or(4 << 30);
    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(std::env::var("PARITY_MAX_SECONDS").ok().and_then(|v| v.parse().ok()).unwrap_or(900));
    let mut n = 0u64;
    let mut cut: Option<String> = None;
    // (the Crystal Bloom's table goes in with the strike, not from its plan: lib.rs gives it as `data`; the Java plan sends it as a Table at 0 s)
    if laser.key == "crystalbloom" {
        let w = crate::strike::cb_table(seed());
        writeln!(s, "table 0.0000 n={} hash={}", w.len(), fnv(&w)).unwrap();
    }
    let mut first = plan(laser, &target, terrain, "minecraft:overworld", seed(), me, variant);
    first.sort_by(|a, b| a.0.total_cmp(&b.0));
    add(&mut ev, first);
    let mut tags: HashMap<u32, usize> = HashMap::new();
    while let Some((_, (t, a))) = ev.pop_first() {
        // (a Cleanup at 1e9 is not a time but 'once the strike is over': it runs)
        if (t > laser.length + CUT_AFTER && t < 1.0e8) || ev.len() > MAX_PENDING {
            cut = Some(format!("cut at {t:.2} s ({} events waiting): the plan kept going past its end", ev.len()));
            break;
        }
        n += 1;
        if s.bytes > max_bytes || (n % 1024 == 0 && std::time::Instant::now() > deadline) {
            cut = Some(format!("cut at {t:.2} s ({} MB written): the dump's size or time limit", s.bytes >> 20));
            break;
        }
        let ts = ft(t);
        match a {
            Act::Cmd(c) => writeln!(s, "{}", cmd_line(&ts, &c)).unwrap(),
            Act::Spare(c) => writeln!(s, "spare {ts} {c}").unwrap(),
            Act::Sound { event, at, volume, pitch } => {
                let at = at.map_or("-".to_string(), |a| format!("{:.2},{:.2},{:.2}", a[0], a[1], a[2]));
                writeln!(s, "sound {ts} {event} {volume:.3} {pitch:.2} {at}").unwrap()
            }
            // (0.5.17's sound carried along a line, the Earthquake's: where it starts and ends, its distance band; the format its dumps and ParityDump use)
            Act::SoundFrom { event, from, to, volume, pitch, band } => writeln!(
                s,
                "soundfrom {ts} {event} {:.2},{:.2},{:.2} {:.2},{:.2},{:.2} {volume:.3} {pitch:.2} {:.1},{:.1},{:.1},{:.1}",
                from[0], from[1], from[2], to[0], to[1], to[2], band[0], band[1], band[2], band[3]
            )
            .unwrap(),
            Act::Shake { strength, seconds } => writeln!(s, "shake {ts} {strength:.2} {seconds:.2}").unwrap(),
            Act::Shove { from, out, up, reach } => writeln!(s, "shove {ts} {} {} {} {} {} {}", ft(from[0] as f32), ft(from[1] as f32), ft(from[2] as f32), ft(out), ft(up), ft(reach)).unwrap(),
            Act::Later(job) | Act::Soon(job) | Act::Cleanup(job) => {
                writeln!(s, "job {ts}").unwrap();
                let more = job();
                let mut more = more;
                more.sort_by(|a, b| a.0.total_cmp(&b.0));
                add(&mut ev, more);
            }
            Act::Blocks(b) => {
                let fills = b.as_fills();
                let fl = |o: Option<f32>| o.map_or("-".to_string(), |v| format!("{v:.4}"));
                writeln!(s, "edit {ts} {} landing={} cleanup={} clear={} urgent={} shed={}", fills.len(), fl(b.landing), b.cleanup as u8, b.clear_of_player as u8, b.urgent as u8, b.shed as u8).unwrap();
                for f in &fills {
                    writeln!(s, "run {ts} {}", norm_fill(f)).unwrap();
                }
                // (a piece waiting for its edit to go in (the Sky Breaks' panes) sees it in at once)
                if let Some(c) = &b.sent {
                    c.set(c.get() + 1);
                }
            }
            Act::Survey { tag, columns } => {
                let n = tags.len();
                tags.entry(tag).or_insert(n);
                writeln!(s, "survey {ts} n={} depth=- hash={}", columns.len(), hash_cols(&columns)).unwrap();
                crate::ground::test_answer(tag, &columns);
            }
            Act::Read { tag, columns, below, above } => {
                writeln!(s, "read {ts} n={} depth={below}+{above} hash={}", columns.len(), hash_cols(&columns)).unwrap();
                crate::columns::test_answer(tag, &columns, below, above, &|x, z| answer(x, z, below, above));
            }
            Act::Words { index, words } => {
                writeln!(s, "words {ts} index={index} n={} hash={}", words.len(), fnv(&words)).unwrap();
                // (PARITY_WORDS=DIR: every Words of PARITY_WORDS_MIN words or more (default 256) also written out a word a line, as
                // ParityDump.wordsFile does: two hashes that differ say nothing of where, a `diff` of the two files does)
                if let Ok(dir) = std::env::var("PARITY_WORDS") {
                    let min: usize = std::env::var("PARITY_WORDS_MIN").ok().and_then(|v| v.parse().ok()).unwrap_or(256);
                    if words.len() >= min {
                        let text: String = words.iter().map(|w| format!("{w:08x}\n")).collect();
                        std::fs::write(format!("{dir}/rust-words-{index}-{ts}.txt"), text).unwrap();
                    }
                }
            }
            Act::Data { index, value } => writeln!(s, "data {ts} index={index} bits={:08x}", value.to_bits()).unwrap(),
            Act::Table(w) => writeln!(s, "table {ts} n={} hash={}", w.len(), fnv(&w)).unwrap(),
            Act::Hand(_) => writeln!(s, "hand {ts}").unwrap(),
        }
    }
    use std::io::Write as _;
    s.out.flush().unwrap();
    println!("{name}: {:?}{}", s.kinds, cut.map_or(String::new(), |c| format!(" -- {c}")));
}

/// The dump's lines, straight to its file a line at a time, with a count of each kind (`writeln!` writes into it as into a String).
struct Lines {
    out: std::io::BufWriter<std::fs::File>,
    kinds: BTreeMap<String, usize>,
    cur: String,
    bytes: u64,
}

impl std::fmt::Write for Lines {
    fn write_str(&mut self, t: &str) -> std::fmt::Result {
        use std::io::Write as _;
        for c in t.chars() {
            self.cur.push(c);
            if c == '\n' {
                let k = self.cur.split(' ').next().unwrap_or("").trim_end().to_string();
                *self.kinds.entry(k).or_default() += 1;
                self.bytes += self.cur.len() as u64;
                self.out.write_all(self.cur.as_bytes()).map_err(|_| std::fmt::Error)?;
                self.cur.clear();
            }
        }
        Ok(())
    }
}

#[test]
#[ignore]
fn parity_dump() {
    load(&std::env::var("PARITY_LAND").unwrap());
    let out = std::env::var("PARITY_OUT").unwrap_or_else(|_| ".".into());
    let key = std::env::var("PARITY_LASER").unwrap_or_else(|_| "payload".into());
    let laser = crate::lasers::LASERS.iter().copied().find(|l| l.key == key).unwrap_or_else(|| panic!("no laser {key}"));
    // (each scenario on a thread of its own: mem.rs counts what is held per thread, and the plans gate work on `mem::live`
    // (the Supervolcano's land waits while it is over 20 MB, as the mod's 64 MB heap must); counted on this thread, the test's
    // land of hundreds of MB held that gate shut for good, and its land work rescheduled itself every tick for ever)
    for spec in std::env::var("PARITY_SCENARIOS").expect("PARITY_SCENARIOS").split(':') {
        let spec = spec.to_string();
        let out = out.clone();
        std::thread::Builder::new()
            .stack_size(256 << 20)
            .spawn(move || {
                let f: Vec<&str> = spec.split(',').collect();
                let o: [i32; 2] = if f.len() >= 6 { [f[4].parse().unwrap(), f[5].parse().unwrap()] } else { [0, 0] };
                OFF[0].store(o[0], std::sync::atomic::Ordering::Relaxed);
                OFF[1].store(o[1], std::sync::atomic::Ordering::Relaxed);
                scenario(laser, f[0], f[1] == "1", [10.5, 66.0, f[3].parse().unwrap()], f[2].parse().unwrap(), &out);
            })
            .unwrap()
            .join()
            .unwrap();
    }
}
