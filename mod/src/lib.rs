//! Orbital Laser, a Horizon mod. Hold the Orbital Laser Designator on a target
//! and the strike lands there: a beam from orbit, a crater to bedrock, and what
//! each laser leaves behind. Press R with the designator in hand for the laser
//! wheel (rebind R in Options > Controls). `/orbital give` hands you the designator.
//!
//! It uses the game's mod capabilities: `input` (the designator's right-click,
//! the wheel's key and what is typed on it), `ui` (the wheel), `render` (the
//! strike's post pass, shaders/strike.wgsl, and the downfall's and the planet
//! killer's own), `world` (aiming, the crater's block
//! changes, the sounds and the flying speed), `hud` (the status panel), `storage`
//! (the chosen laser and the settings) and
//! `registries` (the items, their textures and the sounds, in assets/ and data/).
#[allow(dead_code)]
mod catalog;
mod carry;
mod columns;
#[allow(dead_code)]
mod diagram;
mod fallgov;
mod follow;
mod ground;
mod lasers;
mod mem;
mod meter;
mod pace;
mod perf;
mod sdk;
mod strike;
mod surge;
mod eq_ride;
mod tune;
mod void;
mod wheel;
mod uplink;

use horizon_mod_sdk::{
    Mod, Registration,
    input::{self, Event},
};
use sdk::{chat, game, log, render, storage, ui, world};
use lasers::{LASERS, is_ship};
use strike::{APPROACHES, ARRIVALS, Act, COLOURS, FIRE, Target};

const DESIGNATOR: &str = "orbital:laser_designator";
/// Ticks of holding the designator on a target before it fires.
const LOCK_TICKS: u32 = 14;
// Every post pass, built ahead of time from the shader files by build.rs (src/passbuild.rs): PASS_OWN (the other
// lasers', strike.wgsl itself, then the downfall's, the planet killer's, the crystal bloom's and the sinkhole's: strike.wgsl
// up to its fs_main less the other lasers' own functions, then shaders/downfall.wgsl ...), PASS_PAYLOAD, PASS_NUKE and PASS_ROD (at
// QUALITY FULL and FAST). A switch only picks one: building a pass of some 200 KB in the
// game took the mod past its fuel in one call.
include!(concat!(env!("OUT_DIR"), "/passes.rs"));
#[cfg(test)]
mod passbuild;
/// The Payload's pass at QUALITY FULL or FAST: FAST keeps its half-size stage (`[half stage]` in payload.wgsl: the
/// smoke drawn at half the width and height, on a game with mod passes' half-size stage; a game without it draws the
/// pass's `fs_main`, at full size), FULL leaves it out.
fn payload_pass(fast: bool) -> &'static str {
    PASS_PAYLOAD[usize::from(fast)]
}
/// The Nuke's, the same way (nuke.wgsl's `[half stage]`: its cloud, dust and trail at half size).
fn nuke_pass(fast: bool) -> &'static str {
    PASS_NUKE[usize::from(fast)]
}
/// The Rod from God's, the same way (rod.wgsl's `[half stage]`: its dust column, dust ring and trail at half size).
fn rod_pass(fast: bool) -> &'static str {
    PASS_ROD[usize::from(fast)]
}
/// The Supercell's, the same way (supercell.wgsl's `[half stage]`: its storm cloud, rain and funnels at half size).
fn supercell_pass(fast: bool) -> &'static str {
    PASS_SUPERCELL[usize::from(fast)]
}
/// The Hurricane's, the same way (hurricane.wgsl's `[half stage]`: its cloud, rain and dust at half size, the blocks and
/// trees it carries found there and drawn sharp at full size).
fn hurricane_pass(fast: bool) -> &'static str {
    PASS_HURRICANE[usize::from(fast)]
}
/// The Supervolcano's, the same way (volcano.wgsl's `[half stage]`: its cloud at half size, the bolts and the lava
/// bombs' heads drawn sharp at full size).
fn volcano_pass(fast: bool) -> &'static str {
    PASS_VOLCANO[usize::from(fast)]
}
/// The Tsunami's, the same way (tsunami.wgsl's `[half stage]`, if it has one).
fn tsunami_pass(fast: bool) -> &'static str {
    PASS_TSUNAMI[usize::from(fast)]
}
/// The Sky Breaks', the same way (skybreak.wgsl's `[half stage]`: its dust at half size, the cracks, the void and the
/// panes sharp at full size).
fn skybreak_pass(fast: bool) -> &'static str {
    PASS_SKYBREAK[usize::from(fast)]
}
/// The Carpet Bomb's, the same way (carpetbomb.wgsl's `[half stage]`: its blasts' smoke and the line's dust at half
/// size, the bombs, the rings, the flashes and the debris sharp at full size).
fn carpet_pass(fast: bool) -> &'static str {
    PASS_CARPET[usize::from(fast)]
}
/// The World Eater's, the same way (worldeater.wgsl's `[half stage]`; the pass is worldeater_path.wgsl, with its
/// constants from strike/we_path.rs, worldeater_body.wgsl and worldeater.wgsl, after strike.wgsl up to its fs_main).
/// `/orbital perf nopass`: a pass that only copies the world's picture.
const PASS_NULL: &str = "@fragment\nfn fs_main(in: StageIn) -> @location(0) vec4<f32> {\n    return textureLoad(scene_color, vec2<i32>(in.position.xy), 0);\n}\n";
/// The Convergence's, the same way (convergence.wgsl's `[half stage]`: the columns' glow and the rift at half size,
/// the cores, the rings, the burst and the lens sharp at full size).
fn convergence_pass(fast: bool) -> &'static str {
    PASS_CONVERGENCE[usize::from(fast)]
}
/// The Earthquake's, the same way (earthquake.wgsl's `[half stage]`: the dust beside its fault lines at half size, the
/// lines and the jolt at full size; its plates' motion is its world warp, PASS_EQ_WARP).
fn earthquake_pass(fast: bool) -> &'static str {
    PASS_EARTHQUAKE[usize::from(fast)]
}
/// The Six Stars', the same way (sixstars.wgsl's `[half stage]`: the smoke, the trail and the dust at half size).
fn sixstars_pass(fast: bool) -> &'static str {
    PASS_SIXSTARS[usize::from(fast)]
}
/// The Colossi's, the same way (colossi.wgsl's `[half stage]`: its giants traced at half size, joined to the land's depth).
fn colossi_pass(fast: bool) -> &'static str {
    PASS_COLOSSI[usize::from(fast)]
}
fn worldeater_pass(fast: bool) -> &'static str {
    PASS_WORLDEATER[usize::from(fast)]
}
/// [World Eater, perf] Whether the dome over a breach (its middle `at`, level, from the origin `origin`; WE_DOME_R 45
/// across its cracks) can be on screen: within 420 of the player and inside their view (generously: the widest view a
/// player has, and the dome's own size), or close enough to stand under. No player known: yes.
fn we_dome_seen(origin: [f32; 2], at: [f32; 2], p: Option<&game::Player>) -> bool {
    let Some(p) = p else { return true };
    let (dx, dz) = (f64::from(origin[0] + at[0]) - p.x, f64::from(origin[1] + at[1]) - p.z);
    let d = dx.hypot(dz);
    if d < 90.0 {
        return true;
    }
    if d > 420.0 {
        return false;
    }
    let yaw = f64::from(p.yaw).to_radians();
    let (fx, fz) = (-yaw.sin(), yaw.cos());
    let cos = (dx * fx + dz * fz) / d;
    // (half the widest horizontal view, ~70 degrees at FOV 110, and the dome's own angle, and a margin)
    let half = 70f64.to_radians() + (60.0 / d).atan() + 10f64.to_radians();
    cos > half.min(std::f64::consts::PI).cos()
}
/// [World Eater, perf] the most chunk units (`pace::cost`) of its edits that aren't urgent a tick, by QUALITY tier.
fn we_edit_cap(tier: u8) -> u32 {
    match tier {
        2 => 48,
        1 => 24,
        _ => 12,
    }
}
/// Which of the post passes a laser's strike runs (`Orbital::passes`).
/// The Fold's world warp: the world's own vertices bent (the fork's `render.set-warp`).
const FOLD_WARP: &str = include_str!("../shaders/fold_warp.wgsl");

fn pass_of(l: &lasers::Laser) -> usize {
    match l.key {
        "downfall" => 1,
        "planetkiller" => 2,
        "crystalbloom" => 3,
        "sinkhole" => 4,
        "payload" => 5,
        "nuke" => 6,
        "rod" => 7,
        "supercell" => 8,
        "hurricane" => 9,
        "fold" => 10,
        "supervolcano" => 11,
        "tsunami" => 12,
        "skybreak" => 13,
        "carpetbomb" => 14,
        "worldeater" => 15,
        "convergence" => 16,
        "earthquake" => 17,
        "sixstars" => 18,
        "colossi" => 19,
        "unloading" => 20,
        _ => 0,
    }
}
/// Why laser `key` can't be played on this game, or none. On the fork every laser plays; the native build's SDK names
/// the lasers whose calls it can't make yet (native/engine-shim/horizon_sdk.rs's `native_build`, which
/// native/assemble.sh puts in place of `native_unavailable`). Such a laser shows greyed out in the wheel with the note,
/// and can't be loaded or fired; `/orbital <laser>` answers the note.
pub fn unavailable(key: &str) -> Option<&'static str> {
    #[cfg(test)]
    if UNAVAILABLE.with(|u| u.borrow().contains(&key)) {
        return Some("Not on the native build yet");
    }
    native_unavailable(key)
}
fn native_unavailable(_key: &str) -> Option<&'static str> {
    None
}
#[cfg(test)]
thread_local! {
    /// The lasers a test plays as a build that can't (`unavailable`).
    static UNAVAILABLE: std::cell::RefCell<Vec<&'static str>> = const { std::cell::RefCell::new(Vec::new()) };
}
const SETTINGS: &str = "settings";
/// The storage key holding how many strikes each laser has fired, a `key=N` line each (`Fired`).
const FIRED: &str = "fired";
/// The storage key that says which pass the game is building while it builds one (`Orbital::hand_post`).
const BUILDING: &str = "building";
/// The storage key holding the forceload removes the strike under way owes the world, with its dimension and the
/// world clock it fired at (`hold_forceloads`): if the game closes or the player leaves the world mid-strike, they are
/// run the next time that world is played (`release_held`), so a save is never left with the strike's chunks
/// forceloaded.
const FORCELOADS: &str = "forceloads";
/// The storage key that says the player knows how to get the Designator (they ran `/orbital give`, or held one): the
/// join hint (`HINT`) is no longer shown.
const KNOWS: &str = "knows-give";
/// The first line on joining a world, until the player knows how to get the Designator (`KNOWS`): shown in chat as
/// `[Orbital Laser] Type /orbital give ...` (`chat::show`, only the player sees it).
const HINT: &str = "Type /orbital give for the Designator. Hold it and press R to pick a laser.";
/// Ticks after joining before the hint goes out, so it comes after the world's own lines.
const HINT_AFTER: u32 = 20;
/// Whether the player holds the Designator (in the tests, as the stand-in world says: `sdk::fake`).
fn holding_designator() -> bool {
    #[cfg(not(test))]
    return input::held().is_some_and(|h| h.id == DESIGNATOR);
    #[cfg(test)]
    return sdk::fake::with(|w| w.holding);
}
/// Game ticks (of the world's clock) a reopened world may be off from where it was left and still be taken for the
/// same play (`tick`): a pause, or a save and quit, keeps the clock where it was; another world's is elsewhere.
const SAME_PLAY: u64 = 40;
/// A jump of the world's clock is another world only if the game was somewhere else meanwhile (`in_world`): more than
/// AWAY seconds of frames since the last tick, each frame counting at most AWAY_FRAME (one stalled frame is no time
/// away), or the player over AWAY_ROOM blocks from where they were a tick ago.
const AWAY: f32 = 0.75;
/// How far the clock may move from one tick to the next and still be the same world, however it moved: single player's
/// server thread running behind puts the clock back as far as it fell behind, a client that hung sees it jump on.
const SAME_WORLD: u64 = 1_200;
const AWAY_FRAME: f32 = 0.25;
const AWAY_ROOM: f64 = 16.0;
/// Ticks of play (in a world, not paused) before the loaded laser's pass is given to the game to build ahead of its
/// first strike (`warm`): not as the game starts, so a pass the game can't build stops nothing but that laser.
const WARM_AFTER: u64 = 10;
/// A pass still not ready this many seconds of play after it was handed to the game is waited for no longer (`warm`):
/// the designator is let go, so a build that hangs never locks the player out; the strike shows once the pass does.
const LOAD_GIVE_UP: f32 = 240.0;
/// Seconds LOADING stays over the hotbar after the designator was pressed while a pass loads.
const LOAD_NAG: f32 = 1.6;
/// Ticks between two reads of how far the player's settings draw the world (`read_drawn`): two seconds.
const DRAWN_EVERY: u64 = 40;
/// The most a tick may have spent and still make one of the wheel's target views (`uplink::warm`).
const WARM_ROOM: u64 = 6_000_000;
/// The world warp a laser's strike bends the land with, built with its pass (`warm`).
fn warp_of(key: &str) -> Option<&'static str> {
    match key {
        "fold" => Some(FOLD_WARP),
        "worldeater" => Some(PASS_WE_WARP),
        "earthquake" => Some(PASS_EQ_WARP),
        _ => None,
    }
}

/// How many strikes each laser has fired, kept in the mod's storage under `FIRED` as `key=N` lines, apart from the
/// settings. A key the list doesn't know is kept as it was (a laser of another version) and counts for nothing here.
#[derive(Clone, Debug, Default, PartialEq)]
struct Fired {
    /// By the laser's place in `LASERS`.
    counts: Vec<u32>,
    /// The lines for keys not in `LASERS`, kept.
    other: Vec<String>,
}
impl Fired {
    fn parse(text: &str) -> Fired {
        let mut f = Fired { counts: vec![0; LASERS.len()], other: Vec::new() };
        for line in text.lines().map(str::trim).filter(|l| !l.is_empty()) {
            let Some((k, v)) = line.split_once('=') else { continue };
            match (LASERS.iter().position(|l| l.key == k.trim()), v.trim().parse::<u32>()) {
                (Some(i), Ok(n)) => f.counts[i] = n,
                (None, Ok(_)) => f.other.push(line.to_string()),
                _ => {}
            }
        }
        f
    }
    fn text(&self) -> String {
        let mut t = String::new();
        for (i, n) in self.counts.iter().enumerate().filter(|e| *e.1 > 0) {
            t += &format!("{}={n}\n", LASERS[i].key);
        }
        for l in &self.other {
            t += l;
            t.push('\n');
        }
        t
    }
    fn load() -> Fired {
        Fired::parse(&storage::get(FIRED).map(|b| String::from_utf8_lossy(&b).into_owned()).unwrap_or_default())
    }
    /// A strike fired with laser `i`: counted and kept.
    fn add(&mut self, i: usize) {
        if let Some(n) = self.counts.get_mut(i) {
            *n = n.saturating_add(1);
        }
        if let Err(e) = storage::set(FIRED, self.text().as_bytes()) {
            log::write(log::Level::Warn, &format!("fired counts not saved: {e}"));
        }
    }
}
/// The wheel's keybind, by the mod's name for it (`input::register_key`; R until the player binds another in
/// Controls). While playing its press comes as `key-down` and opens the wheel; on the wheel's own screen it comes
/// through `input.poll-screen-keys` (`sdk::poll_screen_keys`) and closes it, whatever key it is bound to.
const WHEEL_KEY: &str = "wheel";
/// Vanilla's flying speed (creative flight), which the wheel's speeds multiply.
const VANILLA_FLY: f32 = 0.05;
/// Blocks a tick's world changes may touch (see `strike::block_cost`): more waits for the next tick, so a big strike
/// carves its crater over a few seconds instead of freezing the game for one.
const BLOCK_BUDGET: u64 = 20_000;
/// [World Eater, land] the most pace units (`pace::cost`) of urgent edits a tick, whatever the frame time; and how far
/// behind (ticks) dressing (`Blocks::shed`) is left out.
const URGENT_UNITS: u32 = 64;
const SHED_LATE: u64 = 30;
const SHED_PER_TICK: usize = 48;
const EDIT_RUNS_TICK: usize = 16_000;
/// At most this many world-changing commands a tick, however few blocks each changes: each is parsed and run on its
/// own, and thousands of small ones in one tick (a planet killer's fissures, cut a column at a time, with its crater's
/// walls) hitch the game as surely as too many blocks. Every other laser stays under it.
pub(crate) const CARVE_CMDS: usize = 400;
/// What a world-changing command costs the mod to hand over (`meter`), roughly.
const CMD_COST: u64 = 3_000;
/// What a stage of a plan costs at the least (`meter`): what it counts of itself, if more, instead.
const STAGE_COST: u64 = 2_000_000;
/// How quickly the light on the player's hand follows its strike's steady part (seconds: `hand_frame`).
const HAND_EASE: f32 = 0.15;
/// What working out a strike's plan as it fires costs (`meter`), about.
const FIRE_COST: u64 = 8_000_000;
/// What an edit costs the mod to hand over (`meter`): its runs copied and written out for the game, roughly.
fn edit_cost(b: &strike::Blocks) -> u64 {
    3_000 + 600 * b.runs.len() as u64
}

/// A part of a strike's plan a stage gave (`Strike::more`): in order of time, then of when it was given.
struct Given {
    t: f32,
    seq: u64,
    act: Act,
}
impl PartialEq for Given {
    fn eq(&self, o: &Self) -> bool {
        self.cmp(o) == std::cmp::Ordering::Equal
    }
}
impl Eq for Given {}
impl PartialOrd for Given {
    fn partial_cmp(&self, o: &Self) -> Option<std::cmp::Ordering> {
        Some(self.cmp(o))
    }
}
impl Ord for Given {
    // (reversed: the heap gives the earliest first)
    fn cmp(&self, o: &Self) -> std::cmp::Ordering {
        o.t.total_cmp(&self.t).then(o.seq.cmp(&self.seq))
    }
}

struct Strike {
    /// The plan as it fired, in order, and how far through it the strike is.
    plan: Vec<(f32, Act)>,
    next: usize,
    /// What its stages gave since, earliest first (a heap: a stage's few acts go in without the rest of the plan being
    /// gone through again, which in a long plan cost more than the stage).
    more: std::collections::BinaryHeap<Given>,
    given: u64,
    ticks: u32,
    /// Seconds it runs (the laser's `length`).
    length: f32,
    /// What the post pass reads; [3] is the strike clock, set each frame.
    params: [f32; 16],
    /// The Fold's question about the land round the target, until it is answered (its tag, the target's block).
    level: Option<(u32, [i32; 3])>,
    /// Stages due that wait for a tick of their own (`tick_strike` works out one a tick).
    waiting: std::collections::VecDeque<strike::Stage>,
    /// Those that go before them (`Act::Soon`), in order.
    urgent: std::collections::VecDeque<strike::Stage>,
    /// What the pass reads as `mod_data` (`Act::Data`), and whether it changed since it was last sent.
    data: Vec<u32>,
    data_sent: bool,
    /// Started this far in (`/orbital skip`): commands, sounds and jolts due before then are left out.
    skipped: f32,
    /// Ticks still to go before the clock reaches 0, which it starts this far under (the Fold's FD_LEAD): only a plan's events
    /// before 0 are due while it runs down.
    wait: u32,
    /// The sounds it has played, to cut them short if it is stopped.
    sounds: std::collections::BTreeSet<String>,
    /// Its laser, and the game's textures as they were when its table packed them (`atlas.resources-version`: the
    /// Hurricane's blocks drawn with them are packed again when it changes).
    key: &'static str,
    sprites: u64,
    /// The light on the player's hand its plan gave (`Act::Hand`), and the seconds of frames since the last tick.
    hand: Option<Box<dyn strike::HandLight>>,
    hand_t: f32,
}

/// Whether a strike tints the first-person hand (`render.set-hand-tint`). Off for now: under the Supervolcano it went
/// far too dark in the game. The hand stays as the game draws it.
const HAND_TINT: bool = false;

/// The Rod's impact frames' looks, by rod.wgsl's RD_IF_STYLE number, and the order the wheel shows them in.
const IMPACT_STYLES: [&str; 3] = ["blackflash", "kanada", "cinematic"];
const IMPACT_ORDER: [u8; 3] = [1, 0, 2];

thread_local! {
    /// The Earthquake's sounds this session: synthesized (true, the default) or the earlier set (`/orbital quakesound`).
    static QUAKE_SYNTH: std::cell::Cell<bool> = const { std::cell::Cell::new(true) };
}
/// Whether the Earthquake plays its synthesized sounds (strike/eq_sounds.rs).
pub(crate) fn quake_synth() -> bool {
    QUAKE_SYNTH.with(std::cell::Cell::get)
}

/// `/orbital`'s words, as paths after it ("orbital give", "orbital terrain on"): a fork from orbital-mod-api-12 offers
/// them as the chat fills in (a registered command with spaces in it is a path under its first word); the command
/// itself is still `/orbital`, which gets the whole line.
fn command_paths() -> Vec<String> {
    let mut p: Vec<String> = Vec::new();
    let mut add = |words: &[&str]| p.push(format!("orbital {}", words.join(" ")));
    for w in ["give", "wheel", "stop", "skip", "hold", "meter", "foldpattern", "foldstop"] {
        add(&[w]);
    }
    for w in ["terrain", "hud", "knockback", "follow", "shadow", "impactframes", "perf"] {
        add(&[w, "on"]);
        add(&[w, "off"]);
    }
    for s in IMPACT_STYLES {
        add(&["impactframes", s]);
    }
    add(&["follow", "distance"]);
    for v in ["full", "fast", "performance"] {
        add(&["quality", v]);
    }
    for v in ["random", "lock"] {
        add(&["seed", v]);
    }
    add(&["flyspeed", "reset"]);
    add(&["tune", "reset"]);
    for v in strike::WORMGROUND {
        add(&["wormground", v]);
    }
    for v in ["synth", "real"] {
        add(&["quakesound", v]);
    }
    for v in ["turn", "still"] {
        add(&["carryview", v]);
    }
    for v in ["hunt", "scripted"] {
        add(&["worldeater", v]);
    }
    for a in strike::APPROACHES.iter() {
        add(&["approach", a.key]);
    }
    for a in strike::ARRIVALS.iter() {
        add(&["arrival", a.key]);
    }
    for c in strike::COLOURS.iter() {
        add(&["colour", c.key]);
    }
    for s in wheel::SOUND_LASERS {
        add(&[s.1, "main"]);
        add(&[s.1, "alt"]);
    }
    for l in LASERS.iter() {
        add(&[l.key]);
    }
    p
}

/// How many looks a strike's seed picks from (1 to SEEDS).
const SEEDS: u32 = 997;

/// A blast front's knockback for a player standing at `at` (`Act::Shove`): their velocity's kick, blocks a tick, away
/// from `from` along the ground at `out` and up at `up`, as much of it as `strike::knock_share` gives (the lift a third
/// of it at the least); none past its reach. The game adds it to the player's motion (`world.push-player`): they are
/// thrown, collide as they go and fall back under gravity, as from an explosion.
fn knockback(from: [f64; 3], at: [f64; 3], out: f32, up: f32, reach: f32) -> Option<[f32; 3]> {
    let (dx, dz) = (at[0] - from[0], at[2] - from[2]);
    let d = dx.hypot(dz);
    let k = strike::knock_share(d, reach);
    if k < 0.03 {
        return None;
    }
    // (straight out from under the middle; right under it, any way)
    let (ux, uz) = if d > 0.5 { ((dx / d) as f32, (dz / d) as f32) } else { (0.0, 1.0) };
    Some([ux * out * k, up * (0.35 + 0.65 * k.min(1.0)), uz * out * k])
}
impl Strike {
    /// Work out a stage of the plan, what it gives due after what was due before it at the same time.
    fn work_out(&mut self, job: strike::Stage) {
        let before = meter::spent();
        let out = job();
        let depth = u64::from(64 - (self.more.len() as u64 + out.len() as u64).leading_zeros());
        meter::spend(out.len() as u64 * (100 + 30 * depth));
        // (and what it made: the work of a stage that counts little of itself shows in the runs and commands it gives,
        // so the rest of the tick waits for it)
        let made: u64 = out.iter().map(|(_, a)| match a {
            Act::Blocks(b) => 1_000 * b.runs.len() as u64,
            Act::Cmd(_) | Act::Spare(_) => 1_000,
            _ => 0,
        }).sum();
        meter::spend(made);
        for (t, act) in out {
            self.given += 1;
            self.more.push(Given { t, seq: self.given, act });
        }
        // (a stage counts as some work however little of it it counts itself: `meter`)
        let own = meter::spent().saturating_sub(before);
        meter::spend(STAGE_COST.saturating_sub(own));
    }
    /// When what falls due next does: the plan's next act or a stage's.
    /// The strike's clock, seconds: under 0 while `wait` runs down.
    fn clock(&self) -> f32 {
        (self.ticks as f32 - self.wait as f32) * 0.05
    }
    fn next_due(&self) -> Option<f32> {
        match (self.plan.get(self.next).map(|e| e.0), self.more.peek().map(|g| g.t)) {
            (Some(a), Some(b)) => Some(a.min(b)),
            (a, b) => a.or(b),
        }
    }
    /// What falls due next, taken: the plan's first when the two are due together.
    fn take_due(&mut self) -> Option<(f32, Act)> {
        let from_plan = match (self.plan.get(self.next).map(|e| e.0), self.more.peek().map(|g| g.t)) {
            (Some(a), Some(b)) => a <= b,
            (Some(_), None) => true,
            (None, Some(_)) => false,
            (None, None) => return None,
        };
        if from_plan {
            let e = std::mem::replace(&mut self.plan[self.next], (0.0, Act::Cmd(String::new())));
            self.next += 1;
            Some(e)
        } else {
            self.more.pop().map(|g| (g.t, g.act))
        }
    }
}

/// What is kept between sessions.
struct Settings {
    laser: usize,
    terrain: bool,
    hud: bool,
    approach: usize,
    arrival: usize,
    page: usize,
    colours: Vec<usize>,
    fly: f32,
    blast_alt: [bool; 2],
    fast: bool,
    lite: bool,
    impact: bool,
    knock: bool,
    follow: bool,
    follow_distance: f64,
    seed_lock: Option<u32>,
    impact_style: u8,
    fold_pattern: usize,
    carry_turn: bool,
    /// The World Eater's take (`/orbital worldeater hunt|scripted`; HUNT, false, the default).
    we_scripted: bool,
}

/// A ship laser's colour until one is picked (strike::COLOURS): the Mothership green, the Downfall red.
fn default_colour(i: usize) -> usize {
    usize::from(LASERS[i].key == "downfall")
}

/// The world under the open wheel: blurred as the game's menus blur it, and darkened (`ui.backdrop`), coming in as the
/// wheel opens. Under a wheel leaving over the game, what is left of them as it fades (`ui.linger`). Both by
/// `Uplink::veil`, in `paint_wheel`.
const WHEEL_BLUR: f32 = 1.0;
const WHEEL_DIM: f32 = 0.55;

/// The last change of the loaded laser as watched for the log: from, to, the seconds of frames since, the longest frame,
/// how many ran over 50 and over 250 ms, how long its pass was not ready, how long LOADING showed (over the game or on
/// the wheel), how long after it was handed over the pass was ready, and how many new passes were handed to the game.
struct Swap {
    from: usize,
    to: usize,
    t: f32,
    max: f32,
    n50: u32,
    n250: u32,
    loading: f32,
    sign: f32,
    ready: Option<f32>,
    handed: u32,
}

/// The loaded laser's pass is not ready (`Orbital::warm`): which laser, the seconds of play since its pass was handed to
/// the game, and whether the player asked for it (a pick: LOADING shows whatever they hold; a load nobody asked for, as
/// a world is joined, only with the designator in hand).
#[derive(Clone, Copy, Debug, PartialEq)]
struct Loading {
    laser: usize,
    t: f32,
    picked: bool,
}

struct Orbital {
    /// The post passes (0 the other lasers', 1 the downfall's, 2 the planet killer's, 3 the crystal bloom's, 4 the
    /// sinkhole's, 5 the payload's, 6 the nuke's, 7 the rod's, 8 the supercell's, 9 the hurricane's, 10 the fold's, 11 the supervolcano's, 12 the tsunami's, 13 the sky breaks', 14 the carpet bomb's, 15 the world eater's, 16 the convergence's, 17 the earthquake's, 18 the six stars', 19 the colossi's, 20 the unloading's), the one the
    /// game last compiled, and whether it is being now, ahead of a strike (see `frame`).
    passes: [&'static str; 21],
    compiled: Option<usize>,
    warming: bool,
    /// The loaded laser's pass is not ready yet (the game builds it on a thread of its own, `render.post-ready`): LOADING
    /// over the game and on the wheel, and the designator held back, till it is (`warm`).
    loading: Option<Loading>,
    /// The loaded laser changed (a pick): the load that follows is one the player asked for.
    load_asked: bool,
    /// The designator pressed while a pass loads: still held, and the seconds LOADING stays after it.
    load_press: bool,
    load_nag: f32,
    /// Seconds of frames since the last tick in a world: a load's clock runs only while the game plays.
    load_idle: f32,
    /// How far the player's settings draw the world (`read_drawn`; none: not known yet), and the tick it was asked.
    drawn: Option<catalog::View>,
    drawn_at: u64,
    /// The laser whose world warp the game was last given, whether the warp is on for its build, and a pass given up
    /// waiting for (`LOAD_GIVE_UP`).
    warp_given: Option<usize>,
    warp_warming: bool,
    gave_up: Option<usize>,
    /// The last change of the loaded laser, watched for a while for the log (`uplink-swap:` lines): `swap_watch`.
    swap: Option<Swap>,
    /// Seconds of frames since the mod started (for the log's times).
    frame_clock: f64,
    /// How many strikes each laser has fired (the wheel says which never have).
    fired_counts: Fired,
    /// Frames since a pass new to the game was handed to it, while the storage says it is being built (`hand_post`).
    building: Option<u8>,
    /// The laser whose pass the game stopped building last time, to tell the player of once they are in a world
    /// (`recover`).
    broke: Option<usize>,
    /// World changes waiting for room in a tick's block budget, in order; they outlive the strike that made them.
    carving: std::collections::VecDeque<(u64, String)>,
    /// World changes that wait for spare block budget (`Act::Spare`): what stands high over a blast.
    spare: std::collections::VecDeque<(u64, String)>,
    /// Block edits waiting for room in a tick's budget (`pace`), in order, each with its cost and the tick it was due
    /// (`edit_ticks`); they outlive the strike that made them too.
    edits: std::collections::VecDeque<(u32, u64, Box<strike::Blocks>)>,
    /// Whether edits went in on the tick before, how many a tick may go in, by the frame time, the ticks counted, and
    /// the most ticks an edit has waited since the queue was last empty.
    edited: bool,
    edit_ticks: u64,
    edits_late: u64,
    /// [World Eater, land] dressing edits left out since the queue was last empty (`edit`).
    edits_shed: usize,
    /// [World Eater, perf] the falling blocks it summons, capped (`fallgov`).
    falls: fallgov::FallGov,
    /// `/orbital perf caps off`: the World Eater's falling-block and edit caps left off (to measure them; not kept).
    we_uncapped: bool,
    /// `/orbital perf nowarp`: the World Eater's world warp (the mound and the dome) never turned on (to measure it).
    we_nowarp: bool,
    /// The Earthquake's hold on the terrain: whether it held on the last frame, the frames since it let go, and the frames'
    /// seconds it has been held (strike::eq_frame).
    eq_held: bool,
    eq_lag: u8,
    eq_held_secs: f32,
    /// The Earthquake's falling trees as last given the warp (strike/eq_trees.rs's count; u32::MAX none), and the copy
    /// of the land round them the warp turns them in (anchor, radius), with the plates they are worked out from.
    eq_trees_sent: u32,
    eq_copy: Option<([f64; 3], f32)>,
    /// Whether the slabs of the strike under way have been given their sounds.
    eq_slabs_cued: bool,
    eq_pl: Option<strike::EqPlates>,
    /// How far the linear memory had grown when that was last logged (`tick`).
    heap_logged: usize,
    pace: pace::Pace,
    laser: usize,
    terrain: bool,
    /// Whether the status panel shows at the top right while the player holds one of the items.
    hud: bool,
    /// Which way the ship lasers' ship comes in (strike::APPROACHES), and how it arrives (strike::ARRIVALS).
    approach: usize,
    arrival: usize,
    /// The wheel's page last shown.
    page: usize,
    /// Each laser's ship colour (strike::COLOURS; only the ship lasers use theirs).
    colours: Vec<usize>,
    /// Whether each of wheel::SOUND_LASERS plays its alternative blast (`/orbital payloadsound`, `/orbital nukesound`;
    /// the Payload's thump through the ground swaps with it).
    blast_alt: [bool; 2],
    /// Which crease pattern the next Fold folds on (strike::FD_PATTERNS; `/orbital foldpattern`, the wheel's FOLD row).
    fold_pattern: usize,
    /// How the Fold's droplet stops (fold.wgsl's fd_stop; `/orbital foldstop N`, a dev command for trying them, not kept).
    fold_stop: usize,
    /// While the Fold's sphere is shut round the player (`strike::FD_STAY`): their flight kept to vanilla's at most.
    fly_held: bool,
    /// The player's flying speed, in times vanilla's (the wheel's bar and field, `/orbital flyspeed`).
    fly: f32,
    /// QUALITY FAST: the Payload's smoke drawn at half size (`payload_pass`; the wheel's switch, `/orbital quality`).
    fast: bool,
    /// QUALITY PERFORMANCE (with `fast`): the World Eater's pass at its lightest (`we_tier`); the other lasers as FAST.
    lite: bool,
    /// The Rod from God's impact frames (`/orbital impactframes`, the wheel's IMPACT FX switch): its stark full-screen
    /// flash frames as it strikes, on (the default) or off.
    impact: bool,
    /// Which look the Rod's impact frames take (rod.wgsl's RD_IF_STYLE numbering: 0 Black Flash, 1 Kanada, 2
    /// cinematic), `/orbital impactframes kanada|blackflash|cinematic`, the wheel's IMPACT FX row.
    impact_style: u8,
    /// The Nuke's and the Rod's knockback on the player (`/orbital knockback`, the wheel's KNOCKBACK switch): off leaves
    /// out their `Act::Shove` (the camera's jolt stays).
    knock: bool,
    /// The follow camera (`/orbital follow`, the wheel's FOLLOW switch): the Nuke's and the Payload's bomb chased down
    /// (`follow.rs`), and the one under way.
    follow: bool,
    following: Option<follow::Follow>,
    /// The Hurricane's carry of the player (`carry.rs`), while its strike is under way and the knockback is on.
    carrying: Option<carry::Carry>,
    /// The game's last answer to a carry (`world.carry-player`): whether the one before held the player.
    carry_held: bool,
    /// The Tsunami's surge carrying the player (`surge.rs`), while its strike is under way and the knockback is on.
    surging: Option<surge::Surge>,
    /// The Unloading's void catching a player whose chunk went out from under them (`void.rs`), while its strike is
    /// under way with the terrain and the knockback on.
    voiding: Option<void::Void>,
    /// The Unloading's anchor: where the player is, eased, which the pass's falling plates keep clear of
    /// (strike/unloading.rs's `UlAnchor`).
    anchoring: Option<strike::UlAnchor>,
    /// The Earthquake's walk (`eq_ride.rs`): the player on a moving plate sees it from where it is drawn while they
    /// walk where it really is, and is handed over onto it before the land at rest goes in under them.
    quaking: Option<eq_ride::EqRide>,
    /// The frames' seconds since the last tick (the Earthquake's view at the warp's partial tick).
    since_tick: f32,
    /// Whether the view's offset was last left at nothing.
    view_clear: bool,
    /// Whether the carry turns the player's view a little with them round the storm and sways it with the gusts
    /// (`/orbital carryview turn|still`; turn, the default).
    carry_turn: bool,
    /// The World Eater's take: the scripted one-arch show, or (false, the default) the hunt (`/orbital worldeater`).
    we_scripted: bool,
    /// The follow camera's orbit distance (`/orbital follow distance N`).
    follow_distance: f64,
    /// A strike's look held fixed (`/orbital seed N|lock|random`, the wheel's SEED switch): the same trail, cloud and
    /// crater every time from the same spot, for repeat takes. None, a fresh seed every strike (the default).
    seed_lock: Option<u32>,
    /// The last strike's seed (`/orbital seed lock` keeps it), once one has been fired this session.
    last_seed: u32,
    fired: bool,
    /// Ticks the designator has been held, while it is.
    aiming: Option<u32>,
    /// Seconds the next strike starts in at (`/orbital skip`, for looking at one moment of it; terrain off only).
    skip: f32,
    /// A strike's clock held at this second (`/orbital hold SECONDS`, 0 lets it go): for looking at one moment from anywhere.
    hold: f32,
    /// The Payload's and the Nuke's cloud shadows on the land left out (`/orbital shadow off`: for looking at them
    /// side by side; not kept).
    shadow_off: bool,
    /// What a stopped strike still has to do (`Act::Cleanup`), a stage a tick, its edits queued with the rest.
    cleanup: std::collections::VecDeque<strike::Stage>,
    strike: Option<Strike>,
    /// The light on the player's hand (`hand_frame`): its steady part as eased so far, and the tint last sent (none: the
    /// hand as the game draws it).
    hand: [f32; 3],
    hand_sent: Option<[f32; 3]>,
    wheel: Option<uplink::Uplink>,
    /// What is drawn over the game while playing: the loaded laser's mark, the designator's charge, a line said.
    overlay: uplink::overlay::Overlay,
    /// Whether the old status panel is to be cleared (a game that kept it from before).
    panel_clear: bool,
    /// `/orbital meter N`: each tick whose work (`meter`) comes to N instructions or more is logged.
    meter_log: Option<u64>,
    /// `/orbital perf`: frames drawn since the last line, and the longest (seconds).
    perf_frames: (u32, f32),
    ticks: u64,
    /// The world's clock (game time) at the last tick in a world, none while out of one (`tick`).
    clock: Option<u64>,
    /// Where the player was last tick, and the seconds of frames since it (`AWAY_FRAME`): `in_world`.
    place: Option<[f64; 3]>,
    away: f32,
    /// The longest frame since the last tick: a far jump of the clock with one is a stall, with none another world.
    stalled: f32,
    /// The forceload removes in storage are the strike under way's (`FORCELOADS`): deleted once it and the world
    /// changes it left waiting are done.
    owes: bool,
    /// Ticks since joining a world while the join hint is still to go out (`HINT`), and whether the player knows how to
    /// get the Designator (`KNOWS`; read from storage the first time it's asked).
    hint: Option<u32>,
    knows: Option<bool>,
    /// Ticks in a world since the mod started or the player came back to one: the stored forceload removes of a
    /// strike broken off are looked at once they have settled (`release_held`).
    settled: Option<u32>,
}

thread_local! {
    /// `/orbital meter trace`: each part of a strike's tick logged with what the meter says by then (`fuel:`, which the
    /// fork's soak harness tells the fuel used by then of).
    static TRACE: std::cell::Cell<bool> = const { std::cell::Cell::new(false) };
}
pub(crate) fn trace(what: &str) {
    if TRACE.with(std::cell::Cell::get) {
        log::write(log::Level::Info, &format!("fuel: {what} (meter {:.2}M)", meter::spent() as f64 / 1e6));
    }
}

impl Orbital {
    /// The mod's state with these settings, nothing under way.
    fn new(settings: Settings) -> Orbital {
        let Settings { laser, terrain, hud, approach, arrival, page, colours, fly, blast_alt, fast, lite, impact, knock, follow, follow_distance, seed_lock, impact_style, fold_pattern, carry_turn, we_scripted } = settings;
        Orbital {
            passes: [PASS_OWN[0], PASS_OWN[1], PASS_OWN[2], PASS_OWN[3], PASS_OWN[4], payload_pass(fast), nuke_pass(fast), rod_pass(fast), supercell_pass(fast), hurricane_pass(fast), PASS_FOLD, volcano_pass(fast), tsunami_pass(fast), skybreak_pass(fast), carpet_pass(fast), worldeater_pass(fast), convergence_pass(fast), earthquake_pass(fast), sixstars_pass(fast), colossi_pass(fast), PASS_UNLOADING],
            compiled: None,
            warming: false,
            loading: None,
            load_asked: false,
            load_press: false,
            load_nag: 0.0,
            load_idle: 0.0,
            drawn: None,
            drawn_at: 0,
            warp_given: None,
            warp_warming: false,
            gave_up: None,
            swap: None,
            frame_clock: 0.0,
            fired_counts: Fired::load(),
            building: None,
            broke: None,
            carving: std::collections::VecDeque::new(),
            spare: std::collections::VecDeque::new(),
            edits: std::collections::VecDeque::new(),
            edited: false,
            edit_ticks: 0,
            edits_late: 0,
            edits_shed: 0,
            falls: Default::default(),
            we_uncapped: false,
            we_nowarp: false,
            eq_held: false,
            eq_lag: 0,
            eq_held_secs: 0.0,
            eq_trees_sent: u32::MAX,
            eq_copy: None,
            eq_slabs_cued: false,
            eq_pl: None,
            heap_logged: 0,
            pace: pace::Pace::default(),
            laser,
            terrain,
            hud,
            approach,
            arrival,
            page,
            colours,
            fly,
            fly_held: false,
            blast_alt,
            fast,
            lite,
            impact,
            impact_style,
            fold_pattern,
            fold_stop: 4,
            knock,
            follow,
            following: None,
            carrying: None,
            carry_held: true,
            surging: None,
            voiding: None,
            anchoring: None,
            quaking: None,
            since_tick: 0.0,
            view_clear: true,
            carry_turn,
            we_scripted,
            follow_distance,
            seed_lock,
            last_seed: 1,
            fired: false,
            aiming: None,
            skip: 0.0,
            hold: 0.0,
            shadow_off: false,
            cleanup: Default::default(),
            strike: None,
            hand: [1.0; 3],
            hand_sent: None,
            wheel: None,
            overlay: Default::default(),
            panel_clear: true,
            meter_log: None,
            perf_frames: (0, 0.0),
            ticks: 0,
            clock: None,
            place: None,
            away: 0.0,
            stalled: 0.0,
            owes: false,
            hint: None,
            knows: None,
            settled: Some(0),
        }
    }
    fn save(&self) {
        let text = format!(
            "laser={}\nterrain={}\nhud={}\napproach={}\narrival={}\npage={}\nflyspeed={}\npayloadsound={}\nnukesound={}\nquality={}\nimpactframes={}\nfoldpattern={}\nknockback={}\ncarryview={}\nworldeater={}\nfollow={}\nfollowdistance={}\nseed={}\n",
            LASERS[self.laser].key,
            u8::from(self.terrain),
            u8::from(self.hud),
            APPROACHES[self.approach].key,
            ARRIVALS[self.arrival].key,
            self.page,
            self.fly,
            if self.blast_alt[0] { "alt" } else { "main" },
            if self.blast_alt[1] { "alt" } else { "main" },
            if self.lite { "performance" } else if self.fast { "fast" } else { "full" },
            if self.impact { IMPACT_STYLES[usize::from(self.impact_style.min(2))] } else { "off" },
            strike::FD_PATTERNS[self.fold_pattern.min(2)].0,
            if self.knock { "on" } else { "off" },
            if self.carry_turn { "turn" } else { "still" },
            if self.we_scripted { "scripted" } else { "hunt" },
            if self.follow { "on" } else { "off" },
            self.follow_distance,
            self.seed_lock.map_or("random".to_string(), |s| s.to_string())
        );
        let mut text = text;
        for (i, l) in LASERS.iter().enumerate() {
            if is_ship(l) {
                text += &format!("colour_{}={}\n", l.key, COLOURS[self.colours[i]].key);
            }
        }
        if let Err(e) = storage::set(SETTINGS, text.as_bytes()) {
            log::write(log::Level::Warn, &format!("settings not saved: {e}"));
        }
    }
    fn load() -> Settings {
        let text = storage::get(SETTINGS).map(|b| String::from_utf8_lossy(&b).into_owned()).unwrap_or_default();
        Self::parse(&text)
    }
    /// The game stopped last time while it built a pass (the storage still says which: `hand_post`): Apple's Metal
    /// shader compiler has brought it down on the Downfall's and the Nuke's. If that is the loaded laser's, the Plasma
    /// is loaded instead (and kept), so the game doesn't stop again on every start; which laser it was, to tell the
    /// player of.
    fn recover(settings: &mut Settings) -> Option<usize> {
        let pass = storage::get(BUILDING).and_then(|b| String::from_utf8_lossy(&b).trim().parse::<usize>().ok());
        storage::delete(BUILDING);
        let pass = pass?;
        log::write(log::Level::Warn, &format!("the game stopped last time while it built post pass {pass}"));
        let broke = settings.laser;
        (pass != 0 && pass_of(LASERS[broke]) == pass).then(|| {
            settings.laser = 0;
            broke
        })
    }
    fn parse(text: &str) -> Settings {
        let mut laser = 0;
        let mut terrain = true;
        let mut hud = true;
        let mut approach = 0;
        let mut arrival = 0;
        let mut page = 0;
        let mut fly = 1.0;
        let mut blast_alt = [false; 2];
        let mut fast = true;
        let mut lite = false;
        let mut impact = true;
        let mut impact_style = 1u8;
        let mut fold_pattern = 0;
        let mut knock = true;
        let mut carry_turn = true;
        let mut we_scripted = false;
        let mut follow = false;
        let mut follow_distance = follow::DISTANCE;
        let mut seed_lock = None;
        let mut colours: Vec<usize> = (0..LASERS.len()).map(default_colour).collect();
        for line in text.lines() {
            match line.split_once('=') {
                Some(("laser", k)) => laser = LASERS.iter().position(|l| l.key == k && unavailable(k).is_none()).unwrap_or(0),
                Some(("terrain", v)) => terrain = v != "0",
                Some(("hud", v)) => hud = v != "0",
                Some(("approach", k)) => approach = APPROACHES.iter().position(|a| a.key == k).unwrap_or(0),
                Some(("arrival", k)) => arrival = ARRIVALS.iter().position(|a| a.key == k).unwrap_or(0),
                Some(("page", v)) => page = v.parse::<usize>().unwrap_or(0).min(catalog::CLASSES.len() - 1),
                Some(("flyspeed", v)) => fly = wheel::parse_speed(v).unwrap_or(1.0),
                Some((k, v)) if wheel::SOUND_LASERS.iter().any(|s| s.1 == k) => {
                    blast_alt[wheel::SOUND_LASERS.iter().position(|s| s.1 == k).unwrap_or(0)] = v == "alt";
                }
                Some(("quality", v)) => {
                    fast = v != "full";
                    lite = v == "performance";
                }
                Some(("impactframes", v)) => {
                    impact = v != "off";
                    if let Some(i) = IMPACT_STYLES.iter().position(|&s| s == v) {
                        impact_style = i as u8;
                    }
                }
                Some(("foldpattern", v)) => fold_pattern = strike::FD_PATTERNS.iter().position(|p| p.0 == v).unwrap_or(0),
                Some(("knockback", v)) => knock = v != "off",
                Some(("carryview", v)) => carry_turn = v != "still",
                Some(("worldeater", v)) => we_scripted = v == "scripted",
                Some(("follow", v)) => follow = v == "on",
                Some(("followdistance", v)) => {
                    follow_distance = v.parse::<f64>().ok().filter(|d| d.is_finite()).map_or(follow::DISTANCE, |d| d.clamp(follow::DISTANCE_MIN, follow::DISTANCE_MAX));
                }
                Some(("seed", v)) => seed_lock = v.parse::<u32>().ok().filter(|s| (1..=SEEDS).contains(s)),
                Some((k, v)) if k.starts_with("colour_") => {
                    if let (Some(i), Some(c)) = (LASERS.iter().position(|l| l.key == &k[7..]), COLOURS.iter().position(|c| c.key == v)) {
                        colours[i] = c;
                    }
                }
                _ => {}
            }
        }
        Settings { laser, terrain, hud, approach, arrival, page, colours, fly, blast_alt, fast, lite, impact, knock, follow, follow_distance, seed_lock, impact_style, fold_pattern, carry_turn, we_scripted }
    }

    /// The one line over the hotbar: the designator has nothing in range to aim at (`fire`), drawn over the game.
    fn say(&mut self, text: &str) {
        self.overlay.say(text, 0xC9CED8);
    }
    /// The designator can't fire while a strike is under way: a dull click at the player.
    fn refuse() {
        world::play_sound("minecraft:block.dispenser.fail", None, 0.5, 1.2);
    }

    // ---- the flying speed ----
    /// Hands the game the flying speed (vanilla's at 1x). The game keeps it through respawns and worlds until it is
    /// changed, so this is needed only when it changes and as the mod starts.
    fn apply_fly(&self) {
        let m = if self.fly_held { self.fly.min(1.0) } else { self.fly };
        let speed = ((m - 1.0).abs() > 1e-4).then_some(VANILLA_FLY * m);
        world::set_flying_speed(speed);
    }
    fn set_fly(&mut self, m: f32) {
        self.fly = m.clamp(0.01, wheel::FLY_MAX);
        self.apply_fly();
        self.save();
    }
    /// What was typed on the wheel: into the field that has the keyboard (the flying speed's or the seed's); Enter sets
    /// it (`set_typed`), Backspace takes a character off.
    /// With no field to type into, the wheel's own keys (`wheel_key`).
    fn typed(&mut self, t: input::Typed) {
        let seed = self.wheel.as_ref().is_some_and(|w| w.seed_typing);
        let Some(field) = self.wheel.as_mut().and_then(|w| w.typing.as_mut()) else {
            self.wheel_key(t);
            return;
        };
        match t {
            input::Typed::Text(s) if seed => wheel::type_seed(field, &s),
            input::Typed::Text(s) => wheel::type_into(field, &s),
            input::Typed::Key(k) if k == "key.keyboard.backspace" => {
                field.pop();
            }
            input::Typed::Key(k) if k == "key.keyboard.enter" || k == "key.keyboard.keypad.enter" => {
                let typed = std::mem::take(field);
                if let Some(w) = &mut self.wheel {
                    w.typing = None;
                    w.seed_typing = false;
                }
                self.set_typed(&typed, seed, true);
            }
            input::Typed::Key(_) => return,
        }
        self.show_wheel();
    }
    /// A key on the wheel while no field has the keyboard: the arrows left and right turn the class (as its arrows do,
    /// at most a turn every `uplink::TURN_GAP` while held) and Enter loads the laser shown (as a click on its blade).
    /// What a key types closes nothing: the wheel's own key closes it by its binding (`screen_keys`).
    fn wheel_key(&mut self, t: input::Typed) {
        if !self.wheel.as_ref().is_some_and(|w| w.left.is_none()) {
            return;
        }
        match t {
            input::Typed::Key(k) if k == "key.keyboard.left" => self.key_turn(-1),
            input::Typed::Key(k) if k == "key.keyboard.right" => self.key_turn(1),
            input::Typed::Key(k) if k == "key.keyboard.enter" || k == "key.keyboard.keypad.enter" => {
                let ctx = self.wheel_ctx();
                let Some(w) = self.wheel.as_mut() else { return };
                let group = w.group;
                match w.enter(&ctx) {
                    uplink::Act::Load(i) => self.wheel_loads(i, group, "enter"),
                    uplink::Act::Refused => world::play_sound("minecraft:ui.button.click", None, 0.6, 0.6),
                    _ => {}
                }
            }
            _ => {}
        }
    }
    fn key_turn(&mut self, dir: i32) {
        let Some(w) = self.wheel.as_mut() else { return };
        if w.key_turn(dir) {
            self.page = w.group;
            world::play_sound("minecraft:ui.button.click", None, 0.5, 1.2);
            self.save();
            self.show_wheel();
        }
    }
    /// A tick's keys on the wheel's screen: the mod's own keybinds pressed on it (`pressed`, by name:
    /// `sdk::poll_screen_keys`) and what was typed (`input::poll_typed`).
    ///
    /// The wheel's key, whatever the player has bound it to in Controls, closes the wheel as Escape does. The game
    /// hands over a press only (never a held key's repeats, so the key still down from opening the wheel does
    /// nothing), and only the bound key's (R closes nothing once the wheel is bound elsewhere). With a field holding
    /// the keyboard the key only types, as any other does. A press that closes the wheel takes what it typed with it
    /// (bound to an arrow or Enter, it closes the wheel rather than turning or loading).
    fn screen_keys(&mut self, pressed: &[String], typed: Vec<input::Typed>) {
        let closes = pressed.iter().any(|k| k == WHEEL_KEY) && self.wheel.as_ref().is_some_and(|w| w.left.is_none() && w.typing.is_none());
        if closes {
            self.wheel_screen_closed();
            return;
        }
        for t in typed {
            self.typed(t);
        }
    }
    /// What was typed into a field, set (Enter, or a click away from the field): a seed is held from then on, as
    /// `/orbital seed N` holds it (one typed and not held would do nothing); a speed is the flying speed. Nothing typed
    /// leaves things as they were; a bad number says so with a low click (`sound`: a click away makes its own).
    fn set_typed(&mut self, typed: &str, seed: bool, sound: bool) {
        let click = |pitch: f32| {
            if sound {
                world::play_sound("minecraft:ui.button.click", None, 0.6, pitch);
            }
        };
        if seed {
            match typed.parse::<u32>().ok().filter(|n| (1..=SEEDS).contains(n)) {
                Some(n) => {
                    self.last_seed = n;
                    self.fired = true;
                    self.seed_lock = Some(n);
                    self.save();
                    click(1.6);
                }
                None if !typed.is_empty() => click(0.6),
                None => {}
            }
            return;
        }
        match wheel::parse_speed(typed) {
            Some(m) => {
                self.set_fly(m);
                click(1.6);
            }
            None if !typed.is_empty() => click(0.6),
            None => {}
        }
    }

    // ---- the wheel ----
    /// The settings the wheel shows.
    fn wheel_ctx(&self) -> uplink::Ctx {
        uplink::Ctx {
            loaded: self.laser,
            terrain: self.terrain,
            panel: self.hud,
            fast: self.fast,
            lite: self.lite,
            fly: self.fly,
            seed: self.seed_lock.or(self.fired.then_some(self.last_seed)),
            locked: self.seed_lock.is_some(),
            striking: self.strike.is_some(),
            knock: self.knock,
            follow: self.follow,
            blast_alt: self.blast_alt,
            impact: if self.impact { 1 + IMPACT_ORDER.iter().position(|&s| s == self.impact_style).unwrap_or(0) } else { 0 },
            pattern: self.fold_pattern,
            worm_scripted: self.we_scripted,
            approach: self.approach,
            arrival: self.arrival,
            colours: self.colours.clone(),
            fired: self.fired_counts.counts.clone(),
            loading: self.loading.map(|l| l.t),
            view: self.drawn,
        }
    }
    /// How far the player's settings draw the world, asked of the game (`render.distances`): as the wheel opens and
    /// every `DRAWN_EVERY` ticks, never every frame. Nothing before a world is drawn (the game answers 0).
    fn read_drawn(&mut self) {
        let d = render::distances();
        self.drawn = (d.render > 0).then_some(catalog::View { render: d.render, far: d.far });
        self.drawn_at = self.ticks;
    }
    /// A tick's part in it: asked again once `DRAWN_EVERY` ticks have passed (the player may have changed it in the
    /// game's options), and at once while it isn't known.
    fn drawn_tick(&mut self) {
        if self.drawn.is_none() || self.ticks >= self.drawn_at + DRAWN_EVERY {
            self.read_drawn();
        }
    }
    /// What the player's view settings won't show of the loaded laser's strike, if anything (the mark and the
    /// countdown say it: `uplink::overlay`).
    fn loaded_far(&self) -> Option<catalog::Far> {
        if unavailable(LASERS[self.laser].key).is_some() {
            return None;
        }
        self.drawn.and_then(|v| catalog::far_note(self.laser, v))
    }
    /// The wheel drawn again at once (as it is changed; the frames draw it as it moves).
    fn show_wheel(&mut self) {
        self.paint_wheel(0.0);
    }
    /// The wheel moved on by `dt` seconds and drawn; closed once a pick's motion is over.
    ///
    /// The game can close the wheel's screen without the mod asking (Escape is the game's key; the death screen takes
    /// its place without a word), and `paint` opens the screen again: so a wheel whose screen the game has closed is
    /// never painted again. The game says so on the next tick (`Event::ScreenClosed`), but a frame or two comes first:
    /// here the cursor tells, as the game answers it only while the mod's screen is shown. A wheel so closed (and one
    /// a pick closed: `wheel_loads`) plays its leaving over the game the player has back: its shapes go where its
    /// screen was (`ui.linger`), over what is left of the screen's blur and dim, which ease out with it
    /// (`Uplink::veil`); it goes once that is over (`drop_wheel`). The game drops what lingers by itself if the mod
    /// stops giving it, so a wheel that never finished leaving leaves nothing over the world.
    fn paint_wheel(&mut self, dt: f32) {
        let ctx = self.wheel_ctx();
        let map = uplink::geo::Map::now();
        let cursor = ui::cursor().map(|c| (c.x, c.y));
        let Some(w) = self.wheel.as_mut() else { return };
        if w.left.is_none() {
            match cursor {
                Some(_) => w.seen = true,
                None if w.seen => self.wheel_screen_closed(),
                None => {}
            }
        }
        let Some(w) = self.wheel.as_mut() else { return };
        let gone = w.left.is_some();
        // (nothing on a screen to draw again at once: the frames draw its leaving)
        if gone && dt <= 0.0 {
            return;
        }
        if dt > 0.0 && !gone {
            w.scroll(sdk::poll_scroll());
        }
        trace("wheel: ctx");
        let shapes = w.frame(dt, &ctx, map, if gone { None } else { cursor });
        trace("wheel: built");
        if w.finished() {
            if !gone {
                ui::close();
            }
            self.drop_wheel();
            return;
        }
        if gone {
            let veil = w.veil();
            ui::linger(&shapes, WHEEL_BLUR * veil, WHEEL_DIM * veil);
            return;
        }
        let veil = w.veil();
        ui::paint(&shapes);
        // (the world blurred and darkened under it, by as much as has come in with the opening wheel)
        ui::backdrop(WHEEL_BLUR * veil, WHEEL_DIM * veil);
        // (handed back as they were: the next frame leaves standing what has not moved)
        if let Some(w) = self.wheel.as_mut() {
            w.recycle(shapes);
        }
    }
    /// The game closed the wheel's screen (Escape, another screen, the player dying): the wheel leaves over the game
    /// and is never painted on a screen again. The mod's own side of the screen is closed too, for the death screen,
    /// which takes the screen's place without closing it (the next `paint` would not open it again otherwise).
    fn wheel_screen_closed(&mut self) {
        if let Some(w) = &mut self.wheel
            && w.left.is_none()
        {
            w.leave();
            ui::close();
        }
    }
    /// The wheel gone; if it was leaving over the game, what lingered of it (and of its blur and dim) is taken away
    /// at once.
    fn drop_wheel(&mut self) {
        if self.wheel.take().is_some_and(|w| w.left.is_some()) {
            ui::linger(&[], 0.0, 0.0);
        }
    }
    fn open_wheel(&mut self) {
        self.read_drawn();
        let ctx = self.wheel_ctx();
        // (a wheel still leaving over the game: its blur and dim go on under the new one from what is left of them)
        let lingers = self.wheel.as_ref().filter(|w| w.left.is_some()).map_or(0.0, |w| w.veil());
        self.drop_wheel();
        // (opened while the loaded laser's pass is still being built: its blade and the plate say so, `Ctx::loading`)
        let mut wheel = uplink::Uplink::open(&ctx, uplink::geo::Map::now());
        wheel.veil_from(lingers);
        self.wheel = Some(wheel);
        // (its screen, and the world's blur and dim under it, which come in with it: `Uplink::veil`)
        self.paint_wheel(0.0);
        world::play_sound("minecraft:ui.button.click", None, 0.5, 1.4);
    }
    /// A laser loaded from the wheel (a click on its blade, or Enter) in class `group`. The game is handed back at once
    /// (the screen closes, the mouse is the player's again) and the pick's motion finishes over the game, as Escape's
    /// leaving does. If its pass isn't built yet the game builds it on a thread of its own, the frames going on, and
    /// LOADING says so over the hotbar until it is (`warm`, `uplink::overlay`).
    fn wheel_loads(&mut self, i: usize, group: usize, how: &'static str) {
        let was = self.laser;
        self.laser = i;
        self.page = group;
        self.note_swap(was, how);
        self.save();
        if let Some(w) = &mut self.wheel {
            w.leave();
            ui::close();
        }
        world::play_sound("minecraft:block.beacon.activate", None, 0.5, 1.6);
    }
    /// The wheel's class turned (`dir` 1 the next, -1 the one before), as a right-click does.
    fn turn_page(&mut self, dir: i32) {
        // (not under the settings page, nor as a pick closes the wheel)
        let Some(w) = self.wheel.as_mut().filter(|w| w.left.is_none() && w.can_turn()) else { return };
        w.turn(dir);
        self.page = w.group;
        world::play_sound("minecraft:ui.button.click", None, 0.5, 1.2);
        self.save();
        self.show_wheel();
    }
    fn wheel_click(&mut self, x: f32, y: f32) {
        let ctx = self.wheel_ctx();
        let Some(w) = &mut self.wheel else { return };
        let typed = w.typing.clone().map(|t| (t, w.seed_typing));
        let act = w.click(x, y, &ctx);
        let group = w.group;
        // (a click away from a field with something typed in it sets it, as Enter does: nothing typed is lost)
        let left = typed.filter(|(_, seed)| w.typing.is_none() || w.seed_typing != *seed);
        if let Some((text, seed)) = left {
            self.set_typed(&text, seed, false);
        }
        let click = |pitch: f32| world::play_sound("minecraft:ui.button.click", None, 0.6, pitch);
        let on = |b: bool| if b { 1.6 } else { 1.0 };
        match act {
            uplink::Act::Nothing => {}
            uplink::Act::Turned => {
                if group != self.page {
                    self.page = group;
                    self.save();
                }
                world::play_sound("minecraft:ui.button.click", None, 0.5, 1.2);
            }
            // (a laser this game can't play stays greyed out, its note on the plate: `unavailable`)
            uplink::Act::Refused => click(0.6),
            uplink::Act::Load(i) => self.wheel_loads(i, group, "blade click"),
            uplink::Act::Terrain(t) => {
                self.terrain = t;
                self.save();
                click(on(t));
            }
            uplink::Act::Quality(q) => {
                self.set_quality_tier(q >= 1, q == 2);
                click(if self.lite { 2.0 } else if self.fast { 1.6 } else { 1.0 });
            }
            uplink::Act::Panel(p) => {
                self.hud = p;
                self.save();
                click(on(p));
            }
            uplink::Act::Fly(v) => {
                self.set_fly(v);
                world::play_sound("minecraft:ui.button.click", None, 0.5, 1.2 + 0.4 * (self.fly.ln() / wheel::BAR_MAX.ln()).clamp(0.0, 1.0));
            }
            uplink::Act::Field => world::play_sound("minecraft:ui.button.click", None, 0.5, 1.4),
            uplink::Act::SeedLock(l) => {
                self.seed_lock = if l { Some(self.seed_lock.unwrap_or(self.last_seed)) } else { None };
                self.save();
                click(on(l));
            }
            uplink::Act::Stop => {
                if self.strike.is_some() {
                    click(0.8);
                    self.stop_strike();
                }
            }
            uplink::Act::Opt(row, k, i) => {
                use uplink::Row;
                match row {
                    Row::Sound(s) => {
                        if let Some(a) = self.blast_alt.get_mut(s) {
                            *a = k == 1;
                        }
                        self.save();
                    }
                    Row::Knock => {
                        self.knock = k == 0;
                        self.save();
                    }
                    Row::Follow => self.set_follow(k == 0),
                    Row::Impact => {
                        if k > 0 {
                            self.impact_style = IMPACT_ORDER[(k - 1).min(2)];
                        }
                        self.set_impact(k > 0);
                    }
                    Row::Flash => self.set_impact(k == 0),
                    Row::Crease => {
                        self.fold_pattern = k.min(strike::FD_PATTERNS.len() - 1);
                        self.save();
                    }
                    Row::Worm => {
                        self.we_scripted = k == 1;
                        self.save();
                    }
                    Row::Approach => {
                        self.approach = k.min(APPROACHES.len() - 1);
                        self.save();
                    }
                    Row::Arrival => {
                        self.arrival = k.min(ARRIVALS.len() - 1);
                        self.save();
                    }
                    Row::Colour => {
                        if let Some(c) = self.colours.get_mut(i) {
                            *c = k.min(COLOURS.len() - 1);
                        }
                        self.save();
                    }
                }
                click(1.3);
                // (a setting changed under a laser pointed at loads that laser, the wheel staying open; shared settings
                // too, knockback and the follow camera: from the player's side they set that laser up)
                if i != self.laser {
                    self.wheel_loads_here(i, group);
                }
            }
        }
        if self.wheel.is_some() {
            self.show_wheel();
        }
    }
    /// Laser `i` loaded by a click on one of its settings: all a pick does but close the wheel. Stored, the pick's sound,
    /// the wheel showing the load on its blade (`Uplink::loaded_here`), its blade and the plate saying LOADING while its
    /// pass is built if it needs one (`warm`, `Ctx::loading`; the wheel stays usable).
    fn wheel_loads_here(&mut self, i: usize, group: usize) {
        if i == self.laser || unavailable(LASERS[i].key).is_some() {
            return;
        }
        let was = self.laser;
        self.laser = i;
        self.page = group;
        self.save();
        self.note_swap(was, "setting click");
        if let Some(w) = &mut self.wheel {
            w.loaded_here(was, i);
        }
        world::play_sound("minecraft:block.beacon.activate", None, 0.5, 1.6);
    }
    /// The loaded laser changed from `was` (`how`: a blade click, a setting click, Enter, a command): said in the log,
    /// and watched (`swap_watch`) for two seconds of frames and until its pass is ready, for the frames a swap costs
    /// and how long its pass takes.
    fn note_swap(&mut self, was: usize, how: &'static str) {
        if was == self.laser {
            return;
        }
        // (a pick: the load it starts is one the player asked for, and LOADING says so whatever they hold)
        self.load_asked = true;
        // (a watch still running, its pass never ready: said as far as it got)
        self.swap_said("cut short by the next swap");
        let (a, b) = (pass_of(LASERS[was]), pass_of(LASERS[self.laser]));
        let hands = self.compiled != Some(b) && self.strike.is_none();
        let tier = if self.lite { "performance" } else if self.fast { "fast" } else { "full" };
        log::write(
            log::Level::Info,
            &format!(
                "uplink-swap: t={:.2}s tick={} {} -> {} by {how}: pass {a} ({} bytes) -> pass {b} ({} bytes), held pass {:?}, a new pass handed to the game: {}, quality {tier}",
                self.frame_clock,
                self.ticks,
                LASERS[was].key,
                LASERS[self.laser].key,
                self.passes[a].len(),
                self.passes[b].len(),
                self.compiled,
                if hands { "yes" } else { "no" },
            ),
        );
        self.swap = Some(Swap { from: was, to: self.laser, t: 0.0, max: 0.0, n50: 0, n250: 0, loading: 0.0, sign: 0.0, ready: None, handed: 0 });
    }
    /// A frame of `seconds` in the watch of the last swap; its line in the log once two seconds have run and its pass
    /// is ready.
    fn swap_watch(&mut self, seconds: f32) {
        let loading = self.loading.is_some();
        let sign = self.overlay.load_o() > 0.05 || self.wheel.as_ref().is_some_and(|w| w.left.is_none() && w.load_o() > 0.05);
        let Some(w) = &mut self.swap else { return };
        w.t += seconds;
        w.max = w.max.max(seconds);
        w.n50 += u32::from(seconds > 0.05);
        w.n250 += u32::from(seconds > 0.25);
        if loading {
            w.loading += seconds;
        }
        if sign {
            w.sign += seconds;
        }
        if w.t >= 2.0 && !loading {
            self.swap_said("");
        }
    }
    /// The watch's line in the log (`note`: why it ends early, if it does), and the watch over.
    fn swap_said(&mut self, note: &str) {
        let Some(w) = self.swap.take() else { return };
        let built = match w.ready {
            Some(t) => format!("its pass ready {t:.2} s after it was handed to the game"),
            None if w.handed == 0 => "its pass already held".to_string(),
            None => "its pass not ready yet".to_string(),
        };
        log::write(
            log::Level::Info,
            &format!(
                "uplink-swap: t={:.2}s after {} -> {}: longest frame {:.0} ms, {} over 50 ms, {} over 250 ms in {:.1} s; {built}; LOADING showed {:.2} s; passes handed to the game {}{}{note}",
                self.frame_clock,
                LASERS[w.from].key,
                LASERS[w.to].key,
                w.max * 1000.0,
                w.n50,
                w.n250,
                w.t,
                w.sign,
                w.handed,
                if note.is_empty() { "" } else { "; " },
            ),
        );
    }

    /// QUALITY FAST or FULL: the Payload's pass built again for it, and given to the game at once if a Payload strike
    /// is drawing it (else compiled ahead of the next, as the passes are).
    fn set_quality(&mut self, fast: bool) {
        self.set_quality_tier(fast, false);
    }
    /// QUALITY FULL, FAST or (`lite`) PERFORMANCE: the passes are FAST's for both of the last two; PERFORMANCE only
    /// lowers the World Eater's DETAIL (`we_tier`), at once for a strike under way.
    fn set_quality_tier(&mut self, fast: bool, lite: bool) {
        let lite = lite && fast;
        if lite != self.lite {
            self.lite = lite;
            if fast == self.fast {
                self.save();
                self.update_panel();
            }
        }
        if fast == self.fast {
            return;
        }
        self.fast = fast;
        self.save();
        self.rebuild("payload", payload_pass(fast));
        self.rebuild("nuke", nuke_pass(fast));
        self.rebuild("rod", rod_pass(fast));
        self.rebuild("supercell", supercell_pass(fast));
        self.rebuild("hurricane", hurricane_pass(fast));
        self.rebuild("supervolcano", volcano_pass(fast));
        self.rebuild("tsunami", tsunami_pass(fast));
        self.rebuild("skybreak", skybreak_pass(fast));
        self.rebuild("carpetbomb", carpet_pass(fast));
        self.rebuild("worldeater", worldeater_pass(fast));
        self.rebuild("convergence", convergence_pass(fast));
        self.rebuild("earthquake", earthquake_pass(fast));
        self.rebuild("sixstars", sixstars_pass(fast));
        self.rebuild("colossi", colossi_pass(fast));
        self.update_panel();
    }
    /// The Rod's impact frames on or off, kept, and at once for a strike under way.
    fn set_impact(&mut self, on: bool) {
        self.impact = on;
        self.save();
        // (at once for a strike under way that reads it: the Rod's, the Six Stars' (the Convergence's flags carry its terrain too: from its next strike))
        if let Some(i) = self.strike.as_ref().map(|s| s.params[7] as u32)
            && LASERS.iter().any(|l| l.index == i && matches!(l.key, "rod" | "sixstars" | "colossi"))
        {
            let flags = self.flags_of(i);
            if let Some(s) = &mut self.strike {
                s.params[15] = flags;
            }
        }
    }
    /// The follow camera on or off, kept; off ends the one under way at once (the player put back).
    fn set_follow(&mut self, on: bool) {
        self.follow = on;
        self.save();
        if !on {
            self.unfollow();
        }
    }
    /// The follow camera under way ended: the player back where they stood (their view as it is).
    fn unfollow(&mut self) {
        if let Some(f) = self.following.take() {
            world::run_commands(&f.finish());
        }
    }
    /// The follow camera's kicks this tick (`follow.rs`): the player moved by the game itself onto the orbit round the
    /// bomb, the way they look setting the angle; never turned.
    fn follow_tick(&mut self) {
        let Some(t) = self.strike.as_ref().map(|s| f64::from(s.ticks) * 0.05) else { return };
        let Some(f) = &mut self.following else { return };
        if f.over(t) {
            self.unfollow();
            return;
        }
        let Some(p) = game::get_player() else { return };
        for [x, y, z] in f.tick(t, [p.x, p.y, p.z], follow::look(p.yaw, p.pitch)) {
            world::push_player(x, y, z);
        }
    }
    /// The Hurricane's carry this tick (`carry.rs`): the player carried along their path round the storm once its wind
    /// has them, their view turning a little with them unless `/orbital carryview still`.
    fn carry_tick(&mut self) {
        let Some(t) = self.strike.as_ref().map(|s| f64::from(s.ticks) * 0.05) else { return };
        let Some(c) = &mut self.carrying else { return };
        if c.over(t) {
            self.carrying = None;
            return;
        }
        let Some(p) = game::get_player() else { return };
        let o = c.tick(t, [p.x, p.y, p.z], self.carry_held, game::player_flying(), self.carry_turn);
        // (thrown: a push while carried is the throw the game lets them go with as the carry stops)
        if let Some([x, y, z]) = o.throw {
            world::push_player(x, y, z);
        }
        if !o.cmds.is_empty() {
            world::run_commands(&o.cmds);
        }
        // (the game's answer: whether the carry it was asked for before held them)
        let held = match o.carry {
            Some([x, y, z]) => world::carry_player(x, y, z, o.turn),
            None => true,
        };
        self.carry_held = held;
        for (event, volume, pitch) in o.sounds {
            world::play_sound(&event, None, volume, pitch);
        }
    }
    /// The Tsunami's surge this tick (`surge.rs`): the player carried along with the water once it has them.
    fn surge_tick(&mut self) {
        let Some(t) = self.strike.as_ref().map(|s| f64::from(s.ticks) * 0.05) else { return };
        let Some(c) = &mut self.surging else { return };
        if c.over(t) {
            // (still held as the strike ends: set down, as the water does, not left flying)
            if let Some([x, y, z]) = c.set_down().filter(|_| c.lifted()) {
                world::push_player(x, y, z);
            }
            self.surging = None;
            return;
        }
        let Some(p) = game::get_player() else { return };
        let o = c.tick(t, [p.x, p.y, p.z], f64::from(p.yaw), self.carry_held, game::player_flying(), self.carry_turn);
        // (set down: a push while carried is what the game lets them go with, out of flight)
        if let Some([x, y, z]) = o.throw {
            world::push_player(x, y, z);
        }
        if !o.cmds.is_empty() {
            world::run_commands(&o.cmds);
        }
        // (the game's answer: whether the carry it was asked for before held them)
        let held = match o.carry {
            Some([x, y, z]) => world::carry_player(x, y, z, o.turn),
            None => true,
        };
        self.carry_held = held;
        for (event, volume, pitch) in o.sounds {
            world::play_sound(&event, None, volume, pitch);
        }
    }
    /// The Unloading's void this tick (`void.rs`): a player who fell with their chunk caught and carried to the last one.
    fn void_tick(&mut self) {
        let Some(t) = self.strike.as_ref().map(|s| f64::from(s.ticks) * 0.05) else { return };
        let Some(c) = &mut self.voiding else { return };
        if c.over(t) {
            self.voiding = None;
            return;
        }
        let Some(p) = game::get_player() else { return };
        let o = c.tick(t, [p.x, p.y, p.z], self.carry_held, game::player_flying(), f64::from(p.yaw), self.carry_turn);
        // (put down: a push while carried is what the game lets them go with, out of flight)
        if let Some([x, y, z]) = o.throw {
            world::push_player(x, y, z);
            log::write(log::Level::Info, &format!("unloading: the void put the player down at {:.1} {:.1} {:.1}, {t:.2} s in", p.x, p.y, p.z));
        }
        if !o.cmds.is_empty() {
            world::run_commands(&o.cmds);
            log::write(log::Level::Info, &format!("unloading: the void caught the player at {:.1} {:.1} {:.1}, {t:.2} s in", p.x, p.y, p.z));
        }
        // (the game's answer: whether the carry it was asked for before held them)
        let held = match o.carry {
            Some([x, y, z]) => world::carry_player(x, y, z, o.turn),
            None => true,
        };
        self.carry_held = held;
        for (event, volume, pitch) in o.sounds {
            world::play_sound(&event, None, volume, pitch);
        }
    }
    /// The Earthquake's walk this tick (`eq_ride.rs`): the plate under the player's real feet found (the frame draws the
    /// view from it), and before the land at rest goes in under them, handed over: put where they are seen and held
    /// there with their plate until the real land is swapped in at rest.
    fn quake_tick(&mut self) {
        self.since_tick = 0.0;
        let Some(t) = self.strike.as_ref().map(|s| f64::from(s.clock())) else { return };
        let Some(c) = &mut self.quaking else { return };
        if c.over(t) {
            if let Some([x, y, z]) = c.set_down() {
                world::push_player(x, y, z);
            }
            self.quaking = None;
            strike::eq_walker(None);
            render::set_view_offset(0.0, 0.0, 0.0);
            self.view_clear = true;
            return;
        }
        let Some(p) = game::get_player() else {
            c.gone();
            strike::eq_walker(None);
            return;
        };
        strike::eq_walker(Some([p.x, p.z]));
        let swapped = t >= f64::from(strike::EQ_REST) && !self.eq_held;
        let o = c.tick(t, [p.x, p.y, p.z], self.carry_held, game::player_flying(), swapped, &strike::eq_chunk_due);
        // (handed over: the view's offset back to nothing and the player put where they were seen, in the same call)
        if let Some([x, y, z]) = o.shift {
            render::set_view_offset(0.0, 0.0, 0.0);
            self.view_clear = true;
            if !world::shift_player(x, y, z) {
                log::write(log::Level::Warn, "earthquake: the player could not be put where they were seen");
            }
            log::write(log::Level::Info, &format!("earthquake: the player handed over at {t:.2} s, put {x:.2} {y:.2} {z:.2} where they were seen"));
        }
        let o = o.carry;
        // (set down: a push while carried is what the game lets them go with, out of flight)
        if let Some([x, y, z]) = o.throw {
            world::push_player(x, y, z);
        }
        if !o.cmds.is_empty() {
            world::run_commands(&o.cmds);
        }
        // (the game's answer: whether the carry it was asked for before held them)
        let held = match o.carry {
            Some([x, y, z]) => world::carry_player(x, y, z, o.turn),
            None => true,
        };
        self.carry_held = held;
    }
    /// The land's own heights under the Earthquake's dust (strike/eq_ground.rs), into the pass's words on the tick the
    /// world has answered.
    fn quake_ground(&mut self) {
        let Some(s) = self.strike.as_mut().filter(|s| s.key == "earthquake") else { return };
        let Some((index, words)) = strike::eq_ground_take(s.clock()) else { return };
        let i = index as usize;
        if s.data.len() < i + words.len() {
            s.data.resize(i + words.len(), 0);
        }
        s.data[i..i + words.len()].copy_from_slice(&words);
        s.data_sent = false;
    }
    /// What the smoke lasers' pass reads in params[15] (laser `index`'s): 1 if the cloud shadows are off (`/orbital
    /// shadow off`), and for the Rod from God 2 more if its impact frames are.
    /// The World Eater's DETAIL tier, its pass's params[15] (`frame.mod_params[3].w`; worldeater_path.wgsl's `we_tier`
    /// and `we_detail`): 2 FULL, 1 FAST, 0 PERFORMANCE.
    fn we_tier(&self) -> f32 {
        if !self.fast {
            2.0
        } else if self.lite {
            0.0
        } else {
            1.0
        }
    }
    fn flags_of(&self, index: u32) -> f32 {
        if LASERS.iter().any(|l| l.index == index && l.key == "fold") {
            return self.fold_stop as f32;
        }
        // (the Rod's and the Convergence's impact frames: 2 off, else 4 times one more than the look picked)
        // (the Colossi's too: 2 softens its flashes, no impact frames: colossi.wgsl's cl_soft)
        let impact = index == 11 || LASERS.iter().any(|l| l.index == index && (l.key == "convergence" || l.key == "sixstars" || l.key == "colossi"));
        f32::from(u8::from(self.shadow_off)) + if impact { if self.impact { 4.0 * f32::from(1 + self.impact_style) } else { 2.0 } } else { 0.0 }
    }
    /// Laser `key`'s pass is `pass` from now on: given to the game at once if its strike is drawing it (else compiled
    /// ahead of the next, as the passes are).
    fn rebuild(&mut self, key: &str, pass: &'static str) {
        let pl = pass_of(LASERS.iter().find(|l| l.key == key).expect("the laser"));
        self.passes[pl] = pass;
        if self.compiled == Some(pl) {
            self.compiled = None;
            if self.strike.is_some() {
                self.hand_post(pl);
            }
        }
    }
    /// Whether the loaded laser's pass (and its world warp, if it has one) is built: a strike fired now is drawn from
    /// its first frame. The game says (`render.post-ready`, `render.warp-ready`: true too for one whose build failed, so
    /// nothing waits for a pass that will not come).
    fn pass_ready(&self) -> bool {
        let l = LASERS[self.laser];
        let pass = pass_of(l);
        if self.gave_up == Some(pass) {
            return true;
        }
        self.compiled == Some(pass) && render::post_ready() && (warp_of(l.key).is_none() || (self.warp_given == Some(self.laser) && render::warp_ready()))
    }
    /// A frame's part in building the passes (`hand_post`).
    ///
    /// The loaded laser's pass is given to the game ahead of its first strike, with no strike clock and the lowest
    /// intensity (all but invisible), and so is its world warp. The game builds a pass new to it on a thread of its own,
    /// its frames going on (some 60 ms for one its driver has seen, up to most of a minute for the biggest the first
    /// time), from the first frame that has it: so it is given every frame until the game says it is ready
    /// (`pass_ready`), then cleared; the game keeps what it built. Until then `loading` is set: LOADING over the game
    /// and on the wheel, and the designator held back (`tick`), since a strike fired before its pass is ready would
    /// run unseen. Only once in a world for `WARM_AFTER` ticks, never as the game starts, and only the pass that is
    /// needed: loading another laser has that one built the same way, the newest asked for first.
    fn warm(&mut self, seconds: f32) {
        // (the storage's note of the pass being built, for a game the build brings down: Apple's Metal compiler has, and
        // there the frame that first has the pass waits for it; a few frames on, it was built and the game is still up)
        if let Some(n) = &mut self.building {
            *n += 1;
            if *n >= 3 {
                storage::delete(BUILDING);
                self.building = None;
            }
        }
        self.load_idle += seconds;
        self.load_nag = (self.load_nag - seconds).max(0.0);
        if self.strike.is_some() {
            // (a strike draws with its own pass, handed over as it fired)
            self.warming = false;
            self.warp_warming = false;
            self.loading = None;
            return;
        }
        let laser = self.laser;
        let want = pass_of(LASERS[laser]);
        let off = || render::warp_on(false, 0.0, 0.0, 0.0, 0, 0.0);
        if self.pass_ready() {
            if self.warming {
                render::clear_post();
                off();
                self.warming = false;
                self.warp_warming = false;
            }
            if let Some(l) = self.loading.take()
                && let Some(w) = &mut self.swap
                && w.to == l.laser
            {
                w.ready = Some(l.t);
            }
            self.load_asked = false;
            self.load_press = false;
            return;
        }
        // not ready: said from now on, the load one the player asked for if a pick started it
        let asked = std::mem::take(&mut self.load_asked);
        match &mut self.loading {
            Some(l) if l.laser == laser => l.picked |= asked,
            _ => self.loading = Some(Loading { laser, t: 0.0, picked: asked }),
        }
        if self.ticks < WARM_AFTER {
            return;
        }
        // (given again whenever it is no longer set: a strike's end or the world left cleared it)
        if self.compiled != Some(want) || !self.warming {
            self.hand_post(want);
            render::set_params(&[0.0; 16]);
        }
        // (the Fold's, the World Eater's and the Earthquake's world warps are built the same way, with their passes:
        // from the first frame the warp is on, so on until it is built and no longer, since nothing is culled while
        // one is on; their params all 0, nothing moves)
        match warp_of(LASERS[laser].key) {
            Some(warp) => {
                if self.warp_given != Some(laser) {
                    render::set_warp(warp);
                    self.warp_given = Some(laser);
                }
                let on = !render::warp_ready();
                if on || self.warp_warming {
                    render::warp_on(on, 0.0, 0.0, 0.0, 0, 0.0);
                }
                self.warp_warming = on;
            }
            None if self.warp_warming => {
                off();
                self.warp_warming = false;
            }
            None => {}
        }
        self.warming = true;
        // (the load's clock: seconds of play, not of a pause or the title screen, where the game builds nothing new)
        if self.load_idle < 0.5
            && let Some(l) = &mut self.loading
        {
            l.t += seconds;
            if l.t > LOAD_GIVE_UP {
                log::write(log::Level::Warn, &format!("the {}'s pass was not ready {LOAD_GIVE_UP:.0} s after it was handed to the game: no longer waited for", LASERS[laser].key));
                self.gave_up = Some(want);
            }
        }
    }
    /// Pass `pass` given to the game. One it doesn't hold yet is built as the frame is drawn (about a second the first
    /// time; the driver keeps it after), and should that bring the game down, as Apple's Metal compiler has on the
    /// biggest passes, the storage says which it was (`BUILDING`, until a few frames later: `warm`), so the next start
    /// doesn't load that laser again (`recover`).
    fn hand_post(&mut self, pass: usize) {
        if self.compiled != Some(pass)
            && let Some(w) = &mut self.swap
        {
            w.handed += 1;
        }
        if self.compiled != Some(pass) && storage::set(BUILDING, pass.to_string().as_bytes()).is_ok() {
            self.building = Some(0);
        }
        if self.compiled != Some(pass) {
            self.gave_up = None;
        }
        render::set_post(self.passes[pass]);
        self.compiled = Some(pass);
    }

    // ---- the designator ----
    /// The designator pressed (right-click held on it): its charge starts, unless a strike is under way or the loaded
    /// laser's pass is still being built.
    fn designator_down(&mut self) {
        if self.strike.is_some() {
            // one strike at a time: a dull click
            Self::refuse();
        } else if !self.pass_ready() {
            // its pass still being built: nothing charges (a strike fired now would run unseen); LOADING says why at
            // once, and a dull click. A press held until the pass is ready fires nothing either: the next press does.
            self.load_press = true;
            self.load_nag = LOAD_NAG;
            Self::refuse();
        } else {
            self.aiming = Some(0);
        }
    }
    /// The designator let go: the charge with it.
    fn designator_up(&mut self) {
        self.aiming = None;
        self.load_press = false;
        self.overlay.aim(None, None);
    }
    /// A tick of the designator's charge: its countdown, and the strike once it is full.
    fn aim_tick(&mut self) {
        if let Some(n) = self.aiming {
            if !self.pass_ready() {
                // (another laser loaded as it charged, by a command: the charge is let go, LOADING says why)
                self.aiming = None;
                self.overlay.aim(None, None);
                self.load_nag = LOAD_NAG;
                Self::refuse();
            } else if n >= LOCK_TICKS {
                self.aiming = None;
                self.overlay.fired();
                self.fire();
            } else {
                // the designator's countdown over the hotbar while it is held: what it is doing, a dot more every
                // fifth of a second, and the laser loaded
                {
                    let l = LASERS[self.laser];
                    // (the sinkhole comes from nothing overhead: it reads the ground under the crosshair instead)
                    let what = match l.key {
                        "sinkhole" => "SEISMIC SCAN",
                        "payload" | "nuke" | "rod" => "DESIGNATING",
                        "hurricane" => "TRACKING STORM",
                        "tsunami" => "READING THE SEA",
                        "fold" => "ATTUNING",
                        "supervolcano" => "BREACHING CRUST",
                        "skybreak" => "STRAINING THE SKY",
                        "carpetbomb" => "CLEARING THE RUN",
                        "convergence" => "WORLDS STIRRING",
                        "earthquake" => "READING FAULTS",
                        "sixstars" => "HEAT RISING",
                        "colossi" => "WAKING THE GIANTS",
                        "unloading" => "SAVING CHUNKS",
                        "worldeater" => "STIRRING THE DEEP",
                        _ => "ACQUIRING TARGET",
                    };
                    self.overlay.aim(Some((n + 1) as f32 / LOCK_TICKS as f32), Some((format!("{what} {}", ".".repeat((1 + n as usize / 4).min(uplink::overlay::DOTS))), l.rgb)));
                }
                self.aiming = Some(n + 1);
            }
        }
    }

    // ---- the strike ----
    fn fire(&mut self) {
        let laser = LASERS[self.laser];
        if let Some(note) = unavailable(laser.key) {
            self.say(&note.to_uppercase());
            return;
        }
        let Some(mut hit) = world::raycast(laser.range) else {
            self.say("NO TARGET IN RANGE");
            return;
        };
        let player = game::get_player();
        let dimension = player.as_ref().map_or("minecraft:overworld".to_string(), |p| p.dimension.clone());
        let me = player.as_ref().map_or([hit.x, hit.y, hit.z + 1.0], |p| [p.x, p.y, p.z]);
        // (the Supervolcano's vent at least so far in front of the player, along the way they aimed)
        if laser.key == "supervolcano" {
            let [dx, dz] = strike::vc_vent([hit.x, hit.y, hit.z], me);
            hit.x += dx;
            hit.z += dz;
            hit.block_x = hit.x.floor() as i32;
            hit.block_z = hit.z.floor() as i32;
        }
        // (the Unloading's last chunk is the one aimed at, however far: one standing on far land is fetched by the void)
        if laser.key == "unloading" {
            log::write(log::Level::Info, &format!("unloading: aimed at {:.1} {:.1} {:.1} from {:.1} {:.1} {:.1}", hit.x, hit.y, hit.z, me[0], me[1], me[2]));
        }
        let target = Target { block: [hit.block_x, hit.block_y, hit.block_z], point: [hit.x, hit.y, hit.z] };
        let clock = game::get_clock().map_or(0, |c| c.game_time);
        // a fresh look every strike, unless one is held (`/orbital seed`)
        let seed = self.seed_lock.unwrap_or((clock % u64::from(SEEDS)) as u32 + 1);
        self.last_seed = seed;
        self.fired = true;
        let seed = seed as f32;
        ground::clear();
        columns::clear();
        mem::reset_peak();
        // (the ship lasers take their approach; the Payload and the Nuke which blast they play, 1 for the alternative)
        let option = if laser.key == "fold" {
            self.fold_pattern
        } else if laser.key == "worldeater" {
            // (its take and whether it may knock, carry and swallow the player)
            (if self.we_scripted { strike::WE_OPT_SCRIPTED } else { 0 }) | (if self.knock { 0 } else { strike::WE_OPT_NO_KNOCK })
        } else { wheel::sound_of(laser.key).map_or(self.approach, |s| usize::from(self.blast_alt[s])) };
        let plan = strike::plan(laser, &target, self.terrain, &dimension, seed, me, option);
        // (the World Eater's length is its take's)
        let length = if laser.key == "worldeater" { strike::we_length(option) } else { laser.length };
        // (the Fold asks how low the land lies round the target; `tick` takes the answer in)
        let level_tag = (laser.key == "fold").then(|| {
            let tag = ground::new_tag();
            ground::ask(tag, strike::fd_survey(target.block));
            tag
        });
        meter::spend(FIRE_COST);
        let mut params = [0.0f32; 16];
        params[..3].copy_from_slice(&[hit.x as f32, hit.y as f32, hit.z as f32]);
        params[4] = hit.block_x as f32 + 0.5;
        params[5] = hit.block_z as f32 + 0.5;
        params[6] = strike::wing_angle(target.point, me);
        params[7] = laser.index as f32;
        params[8] = seed;
        params[9] = 1.0;
        params[11] = hit.block_y as f32;
        if laser.key == "fold" {
            params[10] = strike::fd_lie(0.0, strike::fd_pin(target.point, me, seed), self.fold_pattern);
        }
        if is_ship(laser) {
            params[12] = self.approach as f32;
            params[13] = self.arrival as f32;
            params[15] = self.colours[self.laser] as f32;
        }
        if laser.key == "crystalbloom" {
            // (the latest landed piece's blocks in: none yet; with the terrain left alone there are none to wait for)
            params[14] = if self.terrain { 0.0 } else { 1.0e6 };
        }
        if laser.key == "downfall" {
            params[14] = strike::df_reach(target.point, me);
        }
        if laser.key == "payload" || laser.key == "nuke" || laser.key == "rod" || laser.key == "supercell" || laser.key == "hurricane" || laser.key == "tsunami" || laser.key == "fold" || laser.key == "supervolcano" || laser.key == "skybreak" || laser.key == "carpetbomb" || laser.key == "convergence" || laser.key == "worldeater" || laser.key == "sixstars" {
            // (where the player stood as it fired: the shockwave's dust follows the land from the target's ground to theirs)
            params[12..15].copy_from_slice(&[me[0] as f32, me[1] as f32, me[2] as f32]);
            params[15] = self.flags_of(laser.index);
            if laser.key == "worldeater" {
                params[15] = self.we_tier();
            }
            // (the Fold's warp lifts the real land only if there is any: fold_warp.wgsl's fw_real_land; the Convergence's
            // pass digs its cracks' trenches itself only where the land is not cut: convergence_cracks.wgsl)
            if (laser.key == "fold" || laser.key == "convergence") && self.terrain {
                params[15] += 0.25;
            }
        }
        if laser.key == "earthquake" {
            // (what its world warp reads: the plates' make, the zone's shift, the rider's plate, the knobs;
            // shaders/earthquake_warp.wgsl)
            for (i, v) in strike::eq_params(&target, me, seed, self.terrain) {
                params[i] = v;
            }
            // (a quarter more when the plates come to rest displaced: the real land moved under them)
            params[15] = self.flags_of(laser.index) + if self.terrain && strike::EQ_REAL_LAND { 0.25 } else { 0.0 };
        }
        self.hand_post(pass_of(laser));
        render::set_params(&params);
        if laser.key == "fold" {
            // (the world's own vertices go through the warp: shaders/fold_warp.wgsl)
            render::set_warp(FOLD_WARP);
            self.warp_given = Some(self.laser);
            // (on only from strike::FD_WARP_START: the droplet's seconds keep the game's own culling: `frame`)
            // (the pass is built by the game as the first frame draws it; "a mod's post pass did not compile" in its log
            // means it was skipped: this line says the mod handed it over)
            log::write(log::Level::Info, &format!("fold: pass {} handed over, intensity {}", pass_of(laser), params[9]));
        }
        if laser.key == "worldeater" {
            // (the wormsign bends the world's own land: shaders/worldeater_warp.wgsl, on only while it does: `frame`)
            render::set_warp(PASS_WE_WARP);
            self.warp_given = Some(self.laser);
        }
        if laser.key == "earthquake" {
            // (the plates move the world's own vertices: shaders/earthquake_warp.wgsl, on only while they move: `frame`)
            render::set_warp(PASS_EQ_WARP);
            self.warp_given = Some(self.laser);
        }
        log::write(log::Level::Info, &format!("strike [{}] at {} {} {}", laser.key, hit.block_x, hit.block_y, hit.block_z));
        // (started part way in: what was due before then is left out, sounds and world changes alike; but the stages and
        // the pass's tables due before then are worked out on the first ticks, as the pass needs them, what they give
        // that was due before then left out too)
        let ticks = (self.skip.min(laser.length - 1.0) * 20.0) as u32;
        let wait = if ticks == 0 && laser.key == "fold" { (strike::FD_LEAD * 20.0) as u32 } else { 0 };
        let skipped = if wait > 0 { -strike::FD_LEAD } else { ticks as f32 * 0.05 };
        let mut plan = plan;
        plan.retain(|e| e.0 >= skipped || matches!(e.1, Act::Later(_) | Act::Soon(_) | Act::Cleanup(_) | Act::Table(_) | Act::Words { .. } | Act::Data { .. } | Act::Survey { .. } | Act::Hand(_)));
        let next = 0;
        self.skip = 0.0;
        // (the crystal bloom's spires and pieces, worked out once for the pass: strike::cb_table)
        // (the sinkhole's slabs, rings and rim come on the tick after: strike::sh_table, as Act::Table)
        let data = if laser.key == "crystalbloom" { strike::cb_table(seed) } else { Vec::new() };
        tune::send(&data, laser.key);
        (self.eq_held, self.eq_lag, self.eq_held_secs) = (false, 0, 0.0);
        self.fired_counts.add(self.laser);
        self.strike = Some(Strike { plan, next, more: Default::default(), given: 0, ticks, length, params, level: level_tag.map(|t| (t, target.block)), waiting: Default::default(), urgent: Default::default(), data, data_sent: true, skipped, wait, sounds: Default::default(), key: laser.key, sprites: if laser.key == "hurricane" { sdk::atlas::resources_version() } else { 0 }, hand: None, hand_t: 0.0 });
        self.hold_forceloads(&dimension, clock, length + wait as f32 * 0.05);
        // (the Hurricane's wind carrying the player off once it reaches them, with the knockback on)
        self.carrying = (laser.key == "hurricane" && self.knock && player.is_some()).then(|| carry::Carry::new([hit.block_x as f64 + 0.5, hit.block_y as f64 + 1.0, hit.block_z as f64 + 0.5]));
        // (the Tsunami's surge carrying the player along once the water has them, with the knockback on)
        self.surging = (laser.key == "tsunami" && self.knock && player.is_some()).then(|| surge::Surge::new(strike::TsGeo::new(&target, me, seed)));
        // (the Unloading's void catching the player when their chunk goes, with the terrain and the knockback on; the
        // last chunk's top asked of the world for where it puts them down)
        self.voiding = (laser.key == "unloading" && self.knock && self.terrain && player.is_some()).then(|| {
            let geo = strike::UlGeo::new(&target, seed);
            ground::ask(ground::new_tag(), geo.top_columns());
            void::Void::new(geo, me)
        });
        // (the Unloading's anchor, which its falling plates keep clear of: always, since a plate is never to touch them)
        self.anchoring = (laser.key == "unloading" && player.is_some()).then(|| strike::UlAnchor::new(&target));
        // (the Earthquake's walk on the plate under the player: always, the KNOCKBACK switch or not, since the land they
        // stand on moves)
        self.quaking = (laser.key == "earthquake" && player.is_some()).then(|| eq_ride::EqRide::new(strike::eq_plates(&target, me, seed, self.terrain)));
        if laser.key == "earthquake" {
            // (where its faults lie, for pictures and checks: the main fault's direction, the zone's shift along and
            // across it, the rider's plate, where the crack ends toward the player)
            let pl = strike::eq_plates(&target, me, seed, self.terrain);
            log::write(log::Level::Info, &format!("earthquake: fault {:.4} {:.4} shift {} {} rider {} crack_end {:.1}", pl.fdir[0], pl.fdir[1], pl.shift[0], pl.shift[1], pl.ride, pl.crack_end));
            self.eq_pl = Some(pl);
            self.eq_copy = None;
            self.eq_slabs_cued = false;
        }
        // (the follow camera: an orbit round the bomb on the path the pass draws it on)
        self.unfollow();
        if self.follow
            && player.is_some()
            && let Some(path) = strike::bomb_path(laser.key, &target, seed, me)
        {
            self.following = Some(follow::Follow::new(path, me, self.follow_distance));
        }
    }
    /// One tick of the strike: everything due by now, in one batch.
    /// While the Fold's sphere is shut round the player: flight kept to vanilla's at most, whatever they had set, and if
    /// they get too far from where they fired, brought back (nothing shows of it: fold_warp's fw_stay takes all of it off by
    /// then) so that the land on its walls stays loaded. All of it let go as it opens, the strike stops or they leave.
    fn fold_stay(&mut self) {
        let at = self.strike.as_ref().filter(|s| s.key == "fold").map(|s| (s.ticks as f32 * 0.05, [s.params[12], s.params[13], s.params[14]]));
        let held = at.is_some_and(|(t, _)| strike::FD_STAY.contains(&t));
        if held != self.fly_held {
            self.fly_held = held;
            self.apply_fly();
        }
        let Some((t, me)) = at else { return };
        if !held || t < strike::FD_TETHER_ON {
            return;
        }
        let Some(p) = game::get_player() else { return };
        let (dx, dy, dz) = (p.x - f64::from(me[0]), p.y - f64::from(me[1]), p.z - f64::from(me[2]));
        let far = (dx * dx + dy * dy + dz * dz).sqrt();
        if far > strike::FD_TETHER {
            let k = (strike::FD_TETHER - 8.0) / far;
            let at = [f64::from(me[0]) + dx * k, f64::from(me[1]) + dy * k, f64::from(me[2]) + dz * k];
            world::run_commands(&[format!("tp @s {:.2} {:.2} {:.2}", at[0], at[1], at[2])]);
        }
    }

    fn tick_strike(&mut self) {
        self.fold_stay();
        // (the world's answers to the ground asked for, before the stages that read them)
        ground::poll();
        columns::poll();
        if let Some(s) = &mut self.strike
            && let Some((tag, block)) = s.level
            && ground::ready(tag)
        {
            let tops: Vec<Option<i32>> = strike::fd_survey(block).iter().map(|&(x, z)| ground::at(x, z).map(|g| g + ground::water(x, z).unwrap_or(0))).collect();
            let level = strike::fd_level(block[1], &tops);
            s.params[10] += level;
            s.level = None;
            log::write(log::Level::Info, &format!("fold: the land's level {level} from the target"));
        }
        trace("polled");
        let carved = self.carve(CARVE_CMDS);
        trace("carved");
        // (what a stopped strike still has to do: a stage a tick, its edits queued)
        if !meter::full()
            && let Some(job) = self.cleanup.pop_front()
        {
            let before = meter::spent();
            for (_, a) in job() {
                match a {
                    Act::Blocks(b) => {
                        meter::spend(60 * b.runs.len() as u64);
                        self.edits.push_back((pace::cost(&b.runs), self.edit_ticks, b));
                    }
                    // (more of what has to be finished, a stage a tick)
                    Act::Cleanup(next) => self.cleanup.push_back(next),
                    _ => {}
                }
            }
            meter::spend(STAGE_COST.saturating_sub(meter::spent().saturating_sub(before)));
        }
        let Some(s) = &mut self.strike else {
            self.edit();
            return;
        };
        if s.wait > 0 {
            s.wait -= 1;
        } else if self.hold <= 0.0 || (s.ticks as f32) * 0.05 < self.hold {
            s.ticks += 1;
        }
        let now = s.clock();
        strike::set_clock(now);
        let mut cmds = Vec::new();
        let mut jolts: Vec<(f32, f32)> = Vec::new();
        // one stage worked out a tick at most (each is a tick's worth of work, and a tick has a fuel limit): when more
        // fall due together, the rest wait for the ticks after, while everything else goes on time (each is due a
        // little before its own events)
        // (the stages that must not wait, `Act::Soon`, go before the rest: a landed piece's blocks must be in on the tick
        // it lands however much else waits)
        // (and none once the tick's work is over the meter's mark: `meter`; the stages and edits it leaves wait)
        let mut worked_out = false;
        if !meter::full()
            && let Some(job) = s.urgent.pop_front().or_else(|| s.waiting.pop_front())
        {
            s.work_out(job);
            worked_out = true;
            trace("stage");
        }
        while let Some(t) = s.next_due() {
            // (what is due waits a tick once the tick has done all it should: `meter`)
            if t > now || meter::over() {
                break;
            }
            meter::spend(300);
            let Some((t, act)) = s.take_due() else { break };
            if t < s.skipped && matches!(act, Act::Cmd(_) | Act::Sound { .. } | Act::SoundFrom { .. } | Act::Shake { .. } | Act::Shove { .. } | Act::Spare(_) | Act::Blocks(_)) {
                continue;
            }
            match act {
                Act::Cmd(c) => match strike::block_cost(&c) {
                    Some(cost) => self.carving.push_back((cost, c)),
                    None => cmds.push(c),
                },
                Act::Sound { event, at, volume, pitch } => {
                    world::play_sound(&event, at.map(|[x, y, z]| (x, y, z)), volume, pitch);
                    s.sounds.insert(event);
                }
                Act::SoundFrom { event, from, to, volume, pitch, band } => {
                    // (where it is made, for where they are now; how much of this file is heard from that far)
                    if let Some(p) = game::get_player() {
                        let ([x, y, z], d) = strike::sound_from_line([p.x, p.y + 1.6, p.z], from, to);
                        let v = volume * strike::band_weight(band, d);
                        if v > 0.002 {
                            world::play_sound(&event, Some((x, y, z)), v, pitch);
                            s.sounds.insert(event);
                        }
                    }
                }
                Act::Shake { strength, seconds } => jolts.push((strength, seconds)),
                Act::Shove { from, out, up, reach } => {
                    // (none while the follow camera moves them)
                    if self.knock
                        && self.following.is_none()
                        && let Some(p) = game::get_player()
                        && let Some([x, y, z]) = knockback(from, [p.x, p.y, p.z], out, up, reach)
                    {
                        world::push_player(x, y, z);
                    }
                }
                Act::Spare(c) => self.spare.push_back((strike::block_cost(&c).unwrap_or(1), c)),
                // (a landed piece's blocks in on the tick it lands, whatever waits: the pass may then let it go)
                Act::Blocks(b) if b.landing.is_some() => {
                    meter::spend(edit_cost(&b));
                    world::edit_blocks(&b.edit());
                    if let Some(t) = b.landing {
                        s.params[14] = s.params[14].max(t);
                    }
                }
                // the rest in order, as many a tick as the frame time allows (`edit`)
                // [World Eater, land] an urgent edit ahead of all that aren't (`edit`)
                Act::Blocks(b) if b.urgent => {
                    meter::spend(60 * b.runs.len() as u64);
                    let at = self.edits.iter().take_while(|e| e.2.urgent).count();
                    self.edits.insert(at, (pace::cost(&b.runs), self.edit_ticks, b))
                }
                Act::Blocks(b) => {
                    meter::spend(60 * b.runs.len() as u64);
                    self.edits.push_back((pace::cost(&b.runs), self.edit_ticks, b))
                }
                Act::Survey { tag, columns } => ground::ask(tag, columns),
                Act::Read { tag, columns, below, above } => columns::ask(tag, columns, below, above),
                Act::Words { index, words } => {
                    let i = index as usize;
                    if s.data.len() < i + words.len() {
                        s.data.resize(i + words.len(), 0);
                    }
                    s.data[i..i + words.len()].copy_from_slice(&words);
                    s.data_sent = false;
                }
                Act::Table(words) => {
                    if s.data.len() < words.len() {
                        s.data.resize(words.len(), 0);
                    }
                    s.data[..words.len()].copy_from_slice(&words);
                    s.data_sent = false;
                }
                Act::Data { index, value } => {
                    let i = index as usize;
                    if s.data.len() <= i {
                        s.data.resize(i + 1, 0);
                    }
                    s.data[i] = value.to_bits();
                    s.data_sent = false;
                }
                Act::Hand(h) => s.hand = Some(h),
                Act::Soon(job) if worked_out || meter::full() => s.urgent.push_back(job),
                Act::Later(job) | Act::Cleanup(job) if worked_out || meter::full() => s.waiting.push_back(job),
                Act::Later(job) | Act::Soon(job) | Act::Cleanup(job) => {
                    // more of the plan, worked out now it is due
                    s.work_out(job);
                    worked_out = true;
                    trace("due stage");
                }
            }
        }
        trace("due");
        // (the edits due go in before the tick's commands, as they always have)
        self.edit();
        trace("edits");
        let Some(s) = &mut self.strike else {
            return;
        };
        if !cmds.is_empty() {
            world::run_commands(&cmds);
        }
        // (the game's textures loaded anew under a Hurricane: a resource pack turned on or off moves their layers)
        if s.key == "hurricane" {
            let v = sdk::atlas::resources_version();
            if v != s.sprites {
                s.sprites = v;
                strike::hu_repack(&mut s.data);
                s.data_sent = false;
            }
        }
        // (the World Eater's pieces in the air, worked out once a tick for the pass: strike/we_fx.rs)
        if s.key == "worldeater" {
            meter::spend(strike::we_pieces_tick(&mut s.data, now, s.params[8]));
            s.data_sent = false;
        }
        // (the Unloading's anchor, a tick on: its words in the pass's table, sent when they change)
        if s.key == "unloading"
            && let Some(a) = &mut self.anchoring
            && let Some(p) = game::get_player()
        {
            let w = a.tick(s.ticks, [p.x, p.y + 1.62, p.z]);
            let at = strike::ULA_WORD;
            if s.data.len() < at + w.len() {
                s.data.resize(at + w.len(), 0);
            }
            if s.data[at..at + w.len()] != w {
                s.data[at..at + w.len()].copy_from_slice(&w);
                s.data_sent = false;
            }
        }
        if !s.data_sent || tune::dirty() {
            tune::send(&s.data, s.key);
            s.data_sent = true;
        }
        // (the light on the player's hand: what is dear in it a tick at a time, `hand_frame` the rest)
        s.hand_t = 0.0;
        if let Some(h) = &mut s.hand
            && let Some(p) = game::get_player()
        {
            h.tick(now, [p.x, p.y, p.z]);
        }
        if !jolts.is_empty() {
            // the jolts due this tick as one (the game adds jolts up the same way, and takes only so many a call)
            let strength = jolts.iter().map(|j| j.0 * j.0).sum::<f32>().sqrt().min(1.0);
            let seconds = jolts.iter().map(|j| j.1).fold(0.0, f32::max);
            render::shake(strength, seconds);
        }
        if now >= s.length {
            self.end_strike();
        }
        self.carve(CARVE_CMDS.saturating_sub(carved));
        trace("end");
    }
    /// Each frame: the light on the player's hand (`render.set-hand-tint`; the game draws the hand after the post pass)
    /// as the strike's `HandLight` has it: its steady part eased (`HAND_EASE`), its quick part on top. Sent only when it
    /// changes; none of it, the hand as it was.
    fn hand_frame(&mut self, seconds: f32) {
        if !HAND_TINT {
            self.hand_reset();
            return;
        }
        let Some((steady, quick)) = self.strike.as_mut().and_then(|s| {
            s.hand_t = (s.hand_t + seconds).min(0.05);
            let t = s.ticks as f32 * 0.05 + s.hand_t;
            s.hand.as_ref().map(|h| h.frame(t))
        }) else {
            self.hand_reset();
            return;
        };
        let a = seconds.clamp(0.0, 0.25) / (seconds.clamp(0.0, 0.25) + HAND_EASE);
        let mut tint = [1.0; 3];
        for i in 0..3 {
            self.hand[i] += (steady[i] - self.hand[i]) * a;
            tint[i] = (self.hand[i] * quick[i]).clamp(0.0, 8.0);
        }
        if self.hand_sent.is_none_or(|s| (0..3).any(|i| (s[i] - tint[i]).abs() > 0.002 * s[i].max(0.05))) {
            render::set_hand_tint(tint[0], tint[1], tint[2]);
            self.hand_sent = Some(tint);
        }
    }
    /// The hand back as the game draws it (1, 1, 1), if a strike tinted it.
    fn hand_reset(&mut self) {
        self.hand = [1.0; 3];
        if self.hand_sent.take().is_some() {
            render::set_hand_tint(1.0, 1.0, 1.0);
        }
    }
    /// The strike is over: its pass off, what it asked of the world forgotten.
    fn end_strike(&mut self) {
        if self.falls.made + self.falls.dropped > 0 {
            log::write(log::Level::Info, &format!("falling blocks: {} summoned, {} left out (fallgov)", self.falls.made, self.falls.dropped));
        }
        self.falls = Default::default();
        self.unfollow();
        self.carrying = None;
        self.surging = None;
        // (the Unloading's void stopped with them in its hands: let go out of flight; Resistance V spares the fall)
        if let Some(v) = self.voiding.take()
            && let Some([x, y, z]) = v.set_down()
        {
            world::push_player(x, y, z);
        }
        // (the Earthquake's walk stopped part way: the view back where they are, let go out of flight if held,
        // Resistance V spares the fall)
        if let Some(q) = self.quaking.take() {
            if let Some([x, y, z]) = q.set_down() {
                world::push_player(x, y, z);
            }
            render::set_view_offset(0.0, 0.0, 0.0);
            self.view_clear = true;
            strike::eq_walker(None);
        }
        render::clear_post();
        // (a pass given to be built is cleared with it: `warm` gives it again)
        self.warming = false;
        self.warp_warming = false;
        self.hand_reset();
        let had = self.strike.is_some();
        render::warp_on(false, 0.0, 0.0, 0.0, 0, 0.0);
        // (the Earthquake's trees: the warp's table emptied, so the next warp built ahead reads none)
        if self.eq_trees_sent != u32::MAX {
            render::set_warp_data(&[]);
            self.eq_trees_sent = u32::MAX;
            self.eq_copy = None;
            self.eq_pl = None;
        }
        self.strike = None;
        ground::clear();
        columns::clear();
        if had {
            log::write(log::Level::Info, &format!("memory: strike's peak {:.1} MB, {:.1} MB held after it, heap {:.1} MB", mem::mb(mem::peak()), mem::mb(mem::live()), mem::mb(mem::heap())));
        }
        if self.wheel.is_some() {
            self.show_wheel();
        }
    }
    /// Stop the strike under way: the rest of its plan and the world changes still waiting are dropped and its sounds
    /// cut short, but the chunks it force-loaded are let go (what it has already done to the world stays).
    fn stop_strike(&mut self) {
        let Some(s) = &mut self.strike else { return };
        let mut cmds: Vec<String> = s.sounds.iter().map(|e| format!("stopsound @s * {e}")).collect();
        let more = std::mem::take(&mut s.more).into_vec().into_iter().map(|g| (g.t, g.act));
        // (what must still be done goes on after it: the edits and stages marked so, `Act::Cleanup`)
        let mut keep = Vec::new();
        let rest: Vec<String> = s
            .plan
            .drain(s.next..)
            .chain(more)
            .filter_map(|(_, a)| match a {
                Act::Cmd(c) | Act::Spare(c) => Some(c),
                Act::Cleanup(job) => {
                    self.cleanup.push_back(job);
                    None
                }
                Act::Blocks(b) if b.cleanup => {
                    keep.push(b);
                    None
                }
                _ => None,
            })
            .collect();
        self.edits.retain(|e| e.2.cleanup);
        for b in keep {
            self.edits.push_back((pace::cost(&b.runs), self.edit_ticks, b));
        }
        self.edits_late = 0;
        self.edited = false;
        let queued = self.carving.drain(..).chain(self.spare.drain(..)).map(|(_, c)| c);
        cmds.extend(rest.into_iter().chain(queued).filter(|c| c.starts_with("forceload remove")));
        world::run_commands(&cmds);
        self.end_strike();
        self.owes = false;
        storage::delete(FORCELOADS);
        log::write(log::Level::Info, "strike stopped");
    }
    /// Keep the strike's forceload removes in storage as it fires (`FORCELOADS`): each run in its dimension, with the
    /// world clock it fired at and its length, so the next play of this world can tell it is the same one.
    fn hold_forceloads(&mut self, dimension: &str, clock: u64, length: f32) {
        let Some(s) = &self.strike else { return };
        let removes: Vec<String> = s
            .plan
            .iter()
            .filter_map(|(_, a)| match a {
                Act::Cmd(c) | Act::Spare(c) if c.starts_with("forceload remove") => Some(format!("execute in {dimension} run {c}")),
                _ => None,
            })
            .collect();
        self.owes = !removes.is_empty();
        if !self.owes {
            storage::delete(FORCELOADS);
            return;
        }
        let end = clock + (length * 20.0) as u64;
        let text = format!("{clock}\n{end}\n{}\n", removes.join("\n"));
        if let Err(e) = storage::set(FORCELOADS, text.as_bytes()) {
            log::write(log::Level::Warn, &format!("the strike's forceloads not kept: {e}"));
        }
    }
    /// The player has left the world the strike is in (back to the title screen, or into another world): end it there
    /// and then, nothing of it carried into the next world. Its sounds are cut (the game stops every sound as a world
    /// closes; `stopsound` too, in case), its plan and every world change still waiting are dropped (what must be done
    /// whatever happens, `Act::Cleanup`, too: that world is gone), the wheel is closed and the pass cleared. The chunks it
    /// forceloaded are let go the next time that world is played (`release_held`).
    fn left_world(&mut self) {
        let sounds: Vec<String> = self.strike.as_ref().map_or(Vec::new(), |s| s.sounds.iter().map(|e| format!("stopsound @s * {e}")).collect());
        let live = self.strike.is_some() || !self.edits.is_empty() || !self.carving.is_empty() || !self.spare.is_empty() || !self.cleanup.is_empty();
        if self.strike.is_some() {
            log::write(log::Level::Info, "left the world mid-strike: strike ended");
        }
        self.end_strike();
        self.edits.clear();
        self.carving.clear();
        self.spare.clear();
        self.cleanup.clear();
        self.edits_late = 0;
        self.edited = false;
        self.aiming = None;
        if self.wheel.is_some() {
            self.drop_wheel();
            ui::close();
        }
        if live && !sounds.is_empty() {
            world::run_commands(&sounds);
        }
        self.owes = false;
        self.settled = Some(0);
    }
    /// Once the strike and the world changes it left waiting are done (its forceload removes among them), the kept
    /// removes are dropped.
    fn paid(&mut self) {
        if self.owes && self.strike.is_none() && self.spare.is_empty() && self.carving.is_empty() {
            self.owes = false;
            storage::delete(FORCELOADS);
        }
    }
    /// Whether this tick is in a world, and the same one as the last. The API has no hook for leaving a world, so: a
    /// tick with no player (and so no world clock) is the game between worlds, and a world clock somewhere else than it
    /// was is another world (a pause, or this world saved and opened again, keeps it where it was). Either way a strike
    /// under way ends there (`left_world`).
    fn in_world(&mut self) -> bool {
        let player = game::get_player();
        let clock = player.as_ref().and(game::get_clock()).map(|c| c.game_time);
        let place = player.map(|p| [p.x, p.y, p.z]);
        let jumped = matches!((self.clock, clock), (Some(was), Some(now)) if now + SAME_PLAY < was || now > was + SAME_PLAY);
        // (a stall jumps the clock too, either way: the game's frames stop while the world runs on, and it catches up.
        // Nothing but a stalled frame has passed since the last tick and the player is where they were, so it is this
        // world. Between worlds the frames run on with no ticks, and the fork has no tick with no player to say so.)
        let moved = matches!((self.place, place), (Some(a), Some(b)) if (a[0] - b[0]).hypot(a[2] - b[2]).hypot(a[1] - b[1]) > AWAY_ROOM);
        // (and a clock off by more than `SAME_WORLD` with no stalled frame to explain it is another world)
        let far = matches!((self.clock, clock), (Some(was), Some(now)) if now + SAME_WORLD < was || now > was + SAME_WORLD);
        let elsewhere = (far && self.stalled < AWAY_FRAME) || (jumped && (self.away > AWAY || moved));
        if jumped && self.strike.is_some() {
            let said = if elsewhere { "another world" } else { "a stall: the strike goes on" };
            log::write(log::Level::Info, &format!("the world's clock went from {:?} to {clock:?} ({:.2} s of frames, moved: {moved}): {said}", self.clock, self.away));
        }
        self.place = place;
        self.away = 0.0;
        self.stalled = 0.0;
        if clock.is_none() || elsewhere {
            if self.strike.is_some() {
                log::write(log::Level::Info, &format!("the world's clock went from {:?} to {clock:?}", self.clock));
            }
            self.left_world();
        }
        // (joined: this world's first tick, or another's after a tick out of one)
        if clock.is_some() && (self.clock.is_none() || elsewhere) {
            self.hint = Some(0);
        }
        self.clock = clock;
        clock.is_some()
    }
    /// A frame's part in telling time away from a stall (`in_world`).
    /// `/orbital perf on`: a line every second of a strike (`perf.rs`).
    fn perf_tick(&mut self) {
        if !perf::on() {
            return;
        }
        perf::tick_spent(meter::spent());
        let Some(s) = self.strike.as_ref() else {
            perf::take();
            self.perf_frames = (0, 0.0);
            return;
        };
        if s.ticks % 20 != 0 {
            return;
        }
        let c = perf::take();
        let (frames, worst) = std::mem::take(&mut self.perf_frames);
        log::write(
            log::Level::Info,
            &format!(
                "perf: t {:.0} edits {} runs {} blocks {} chunk_sends {} busiest_edit_chunks {} cmds {} summon {} fill {} forceload {} clone {} tp {} reads {} read_cols {} surveys {} meter_max {:.2}M queued_edits {} queued_cmds {} stages_waiting {} frames {} worst_frame_ms {:.1}",
                s.ticks as f32 * 0.05, c.edits, c.runs, c.blocks, c.chunks, c.busiest_edit_chunks, c.cmds, c.summon, c.fill, c.forceload, c.clone, c.tp,
                c.reads, c.read_cols, c.surveys, c.meter_max as f64 / 1e6, self.edits.len(), self.carving.len() + self.spare.len(),
                s.waiting.len() + s.urgent.len(), frames, worst * 1000.0
            ),
        );
    }
    fn count_frame(&mut self, seconds: f32) {
        self.away += seconds.min(AWAY_FRAME);
        self.stalled = self.stalled.max(seconds);
    }
    /// The first line on joining a world (`HINT`), a second in, until the player knows how to get the Designator: they
    /// ran `/orbital give` or hold one (`KNOWS`).
    fn join_hint(&mut self) {
        if holding_designator() {
            self.learned();
        }
        let Some(n) = self.hint else { return };
        if n < HINT_AFTER {
            self.hint = Some(n + 1);
            return;
        }
        self.hint = None;
        if !self.knows() {
            chat::show(HINT);
        }
    }
    /// Whether the player knows how to get the Designator (`KNOWS`).
    fn knows(&mut self) -> bool {
        *self.knows.get_or_insert_with(|| storage::get(KNOWS).is_some())
    }
    /// The player knows how to get the Designator: the join hint stops (`KNOWS`).
    fn learned(&mut self) {
        if !self.knows() {
            self.knows = Some(true);
            if let Err(e) = storage::set(KNOWS, b"1") {
                log::write(log::Level::Warn, &format!("could not keep that the hint was learned: {e}"));
            }
        }
    }
    /// A strike broken off by the game closing or the player leaving left its forceload removes in storage
    /// (`hold_forceloads`): once settled in a world, run them if this is that world, played on from where it was left
    /// (its clock within the strike's span, a little either side); another world's leaves them for when it comes back.
    fn release_held(&mut self) {
        let Some(n) = self.settled else { return };
        if n < 40 {
            self.settled = Some(n + 1);
            return;
        }
        self.settled = None;
        if self.owes || self.strike.is_some() {
            return;
        }
        let Some(text) = storage::get(FORCELOADS).map(|b| String::from_utf8_lossy(&b).into_owned()) else { return };
        let mut lines = text.lines();
        let (Some(from), Some(to)) = (lines.next().and_then(|l| l.parse::<u64>().ok()), lines.next().and_then(|l| l.parse::<u64>().ok())) else {
            storage::delete(FORCELOADS);
            return;
        };
        let Some(now) = self.clock else { return };
        if now + SAME_PLAY < from || now > to + SAME_PLAY {
            return;
        }
        let cmds: Vec<String> = lines.filter(|l| l.starts_with("execute in ") && l.contains(" run forceload remove ")).map(str::to_string).collect();
        log::write(log::Level::Info, &format!("let go of the {} forceloads a strike broken off left", cmds.len()));
        world::run_commands(&cmds);
        storage::delete(FORCELOADS);
    }
    /// Make the waiting block edits, in order, as many as this tick's budget allows (`pace`: all of them while the
    /// frames are quick, at least one).
    fn edit(&mut self) {
        let budget = self.pace.tick(self.edited || !self.edits.is_empty());
        // [World Eater, perf] its edits' chunks a tick capped by the QUALITY tier (each is resent whole and worked out
        // again by the client: a burst of them is a long frame), and only the urgent in the second round the swallow
        // and the spit
        let budget = match self.strike.as_ref().filter(|s| s.key == "worldeater" && !self.we_uncapped) {
            Some(s) => {
                let quiet = strike::we_quiet(&s.data, s.clock());
                let cap = if quiet { 0 } else { we_edit_cap(self.we_tier() as u8) };
                Some(budget.unwrap_or(u32::MAX).min(cap))
            }
            None => budget,
        };
        // [World Eater, land] the urgent edits first, whatever the budget (up to URGENT_UNITS a tick), and dressing that
        // has fallen SHED_LATE behind left out, not counted against it
        let (mut urgent, mut shed) = (0u32, 0usize);
        while let Some((c, due, b)) = self.edits.front() {
            if b.shed && !b.urgent && self.edit_ticks - due > SHED_LATE {
                // (a dropped edit freed run by run: counted so, and no more than SHED_PER_TICK a tick; hundreds of them at
                // once, as frames run long, were a tick's half its fuel)
                if shed >= SHED_PER_TICK || meter::full() {
                    break;
                }
                meter::spend(3_000 + 40 * b.runs.len() as u64);
                self.edits.pop_front();
                shed += 1;
                continue;
            }
            if !b.urgent || urgent + c > URGENT_UNITS && urgent > 0 || meter::over() || meter::spent() >= meter::EDITS {
                break;
            }
            let (c, due, b) = self.edits.pop_front().unwrap_or_else(|| unreachable!());
            urgent += c;
            self.edits_late = self.edits_late.max(self.edit_ticks - due);
            meter::spend(edit_cost(&b));
            world::edit_blocks(&b.edit());
            if let Some(n) = &b.sent {
                n.set(n.get() + 1);
            }
        }
        if shed > 0 {
            self.edits_shed += shed;
        }
        let budget = budget.map(|b| b.saturating_sub(urgent).max(pace::FLOOR / 2));
        let n = pace::Pace::release(budget, self.edits.iter().take_while(|e| !(e.2.shed && self.edit_ticks - e.1 > SHED_LATE)).map(|e| e.0)).min(self.edits.len());
        // (and no more than the tick's work allows, `meter`: however long the queue, a tick hands the game only so
        // many runs; the first goes in unless the tick has already done all it should)
        let mut m = 0;
        let mut runs = 0;
        while m < n {
            if meter::over() || ((m > 0 || urgent > 0) && meter::spent() >= meter::EDITS) {
                break;
            }
            // (dressing too far behind waits to be dropped next tick, never made)
            if self.edits[m].2.shed && self.edit_ticks - self.edits[m].1 > SHED_LATE {
                break;
            }
            // [World Eater, land] (and no more than EDIT_RUNS_TICK runs a tick: a backlog let go at once as the frames
            // come back quick is the game's work as much as the mod's)
            if (m > 0 || urgent > 0) && runs + self.edits[m].2.runs.len() > EDIT_RUNS_TICK {
                break;
            }
            runs += self.edits[m].2.runs.len();
            let (_, due, b) = &self.edits[m];
            self.edits_late = self.edits_late.max(self.edit_ticks - due);
            meter::spend(edit_cost(b));
            // (what is laid down never where the player is)
            match game::get_player().filter(|_| b.clear_of_player) {
                Some(p) => world::edit_blocks(&b.edit_clear_of([p.x, p.y, p.z])),
                None => world::edit_blocks(&b.edit()),
            }
            if let Some(c) = &b.sent {
                c.set(c.get() + 1);
            }
            m += 1;
        }
        self.edits.drain(..m);
        self.edited = m > 0 || urgent > 0;
        self.edit_ticks += 1;
        if self.edits.is_empty() && self.edits_late > 0 {
            log::write(log::Level::Info, &format!("block edits paced: the last went in {:.2} s late", self.edits_late as f32 * 0.05));
            self.edits_late = 0;
        }
        if self.edits.is_empty() && self.edits_shed > 0 {
            log::write(log::Level::Info, &format!("block edits paced: {} edits of dressing left out, too far behind", self.edits_shed));
            self.edits_shed = 0;
        }
    }
    /// Run the waiting world changes, in order, as far as this tick's block budget goes (at least one), and no more
    /// than `room` commands; then, with what is left of it, the ones that wait for spare budget. How many it ran.
    fn carve(&mut self, room: usize) -> usize {
        if room == 0 {
            return 0;
        }
        let mut spent = 0;
        let mut cmds = Vec::new();
        // (PERFORMANCE only: in the game the falling blocks' own cost stayed small, tick_falling and entity_geometry
        // at most ~5 ms at 370 alive, so FULL and FAST keep every one)
        let falls = self.strike.as_ref().is_some_and(|s| s.key == "worldeater" && !self.we_uncapped && self.lite).then(|| fallgov::limits(self.we_tier() as u8, self.pace.slow()));
        while let Some((cost, _)) = self.carving.front() {
            if !cmds.is_empty() && (spent + cost > BLOCK_BUDGET || cmds.len() >= room || meter::full()) {
                break;
            }
            if meter::over() {
                break;
            }
            meter::spend(CMD_COST);
            spent += cost;
            if let Some((_, c)) = self.carving.pop_front() {
                if let Some(l) = falls
                    && fallgov::is_falling(&c)
                    && !self.falls.allow(self.ticks, l)
                {
                    continue;
                }
                cmds.push(c);
            }
        }
        // (nor while edits wait: the spare budget's forceloads must not let their chunks go under them)
        while self.carving.is_empty()
            && self.edits.is_empty()
            && let Some((cost, _)) = self.spare.front()
        {
            if (spent + cost > BLOCK_BUDGET || cmds.len() >= room || meter::full()) && (spent > 0 || !cmds.is_empty()) {
                break;
            }
            if meter::over() {
                break;
            }
            meter::spend(CMD_COST);
            spent += cost;
            if let Some((_, c)) = self.spare.pop_front() {
                cmds.push(c);
            }
        }
        if !cmds.is_empty() {
            world::run_commands(&cmds);
        }
        cmds.len()
    }

    /// The old status panel, cleared once (the loaded laser's mark is drawn over the game now: `frame`).
    fn update_panel(&mut self) {
        if std::mem::take(&mut self.panel_clear) {
            #[cfg(not(test))]
            horizon_mod_sdk::hud::clear();
        }
    }
}

impl Mod for Orbital {
    fn init() -> Result<(Self, Registration), String> {
        input::claim_items(&[DESIGNATOR.to_string()]);
        input::register_key(WHEEL_KEY, "Open the laser wheel", "key.keyboard.r");
        let mut settings = Orbital::load();
        let broke = Orbital::recover(&mut settings);
        let mut state = Orbital::new(settings);
        if broke.is_some() {
            state.broke = broke;
            state.save();
        }
        // the game keeps the flying speed from here on, in every world
        state.apply_fly();
        let mut reg = Registration::new().command("orbital");
        for path in command_paths() {
            reg = reg.command(&path);
        }
        Ok((state, reg.on_tick().on_frame()))
    }

    fn tick(&mut self, _tick: u64) {
        meter::reset();
        self.ticks += 1;
        strike::we_set_tier(self.we_tier() as u8);
        if !self.in_world() {
            return;
        }
        self.load_idle = 0.0;
        self.drawn_tick();
        self.join_hint();
        // (once the player is in the world and settled: a batch sent before the server has placed them is dropped)
        if self.ticks >= 100
            && game::get_player().is_some()
            && let Some(i) = self.broke.take()
        {
            let text = format!(
                "Orbital Laser: the game closed last time while it was building the {0}'s effects, so the Plasma laser is loaded instead. Pick the {0} on the wheel to try it again.",
                LASERS[i].title
            );
            world::run_commands(&[format!(r#"tellraw @s {{"text":"{text}","color":"yellow"}}"#)]);
        }
        for event in input::poll() {
            match event {
                Event::UseStart(u) if u.item.id == DESIGNATOR => self.designator_down(),
                Event::UseStop(u) if u.item.id == DESIGNATOR => self.designator_up(),
                // (the wheel's key only with the designator in hand: with anything else it is left to the game)
                Event::KeyDown(k) if k == WHEEL_KEY && input::held().is_some_and(|h| h.id == DESIGNATOR) => self.open_wheel(),
                Event::ScreenClick(c) if c.button == 0 => self.wheel_click(c.x, c.y),
                Event::ScreenClick(c) if c.button == 1 => self.turn_page(1),
                Event::ScreenClosed => self.wheel_screen_closed(),
                _ => {}
            }
        }
        let pressed = sdk::poll_screen_keys();
        self.screen_keys(&pressed, input::poll_typed());
        self.aim_tick();
        self.tick_strike();
        self.follow_tick();
        self.carry_tick();
        self.surge_tick();
        self.void_tick();
        self.quake_tick();
        self.quake_ground();
        self.update_panel();
        self.paid();
        self.release_held();
        // (the wheel's target views, one laser's a tick while the tick has done little else, until every one is made:
        // the dearest takes a third of a frame's fuel, so a frame never makes one unless the wheel is opened first)
        if meter::spent() < WARM_ROOM {
            uplink::warm();
        }
        meter::end(self.ticks);
        self.perf_tick();
        // (the linear memory only grows: each 4 MB of it logged, with what's held then)
        if mem::heap() >= self.heap_logged + (4 << 20) {
            self.heap_logged = mem::heap();
            // (a warning past 48 of the 64 MB: `tools/game_check.py` fails on one)
            let level = if self.heap_logged >= 48 << 20 { log::Level::Warn } else { log::Level::Info };
            log::write(level, &format!("memory: heap {:.1} MB, {:.1} MB held, tick {} of the strike", mem::mb(mem::heap()), mem::mb(mem::live()), self.strike.as_ref().map_or(0, |s| s.ticks)));
        }
        if let Some(n) = self.meter_log
            && meter::spent() >= n
        {
            let (q, c) = (self.edits.len(), self.carving.len() + self.spare.len());
            let w = self.strike.as_ref().map_or(0, |s| s.waiting.len() + s.urgent.len());
            log::write(log::Level::Info, &format!("meter: tick {} spent {:.2}M ({q} edits, {c} commands, {w} stages waiting)", self.ticks, meter::spent() as f64 / 1e6));
        }
    }

    fn frame(&mut self, seconds: f32) {
        meter::reset();
        if perf::on() {
            self.perf_frames.0 += 1;
            self.perf_frames.1 = self.perf_frames.1.max(seconds);
        }
        self.count_frame(seconds);
        self.frame_clock += f64::from(seconds);
        self.swap_watch(seconds);
        self.pace.frame(seconds);
        if seconds > 0.5 && self.strike.is_some() {
            log::write(log::Level::Info, &format!("a frame of {seconds:.2} s, {:.1} s into the strike", self.strike.as_ref().map_or(0.0, |s| s.ticks as f32 * 0.05)));
        }
        #[cfg(test)]
        sdk::fake::with(|w| w.frames += 1);
        self.warm(seconds);
        self.since_tick += seconds;
        let we_tier = self.we_tier();
        let nowarp = self.we_nowarp;
        let player = if self.strike.as_ref().is_some_and(|s| s.key == "worldeater") { game::get_player() } else { None };
        if let Some(s) = &mut self.strike {
            // (whole ticks: the pass adds the frame's partial tick, the camera's own, `now` in strike.wgsl)
            s.params[3] = s.clock();
            // (the World Eater's mound as its head runs under the land, and the dome over its next breach: the warp's params
            // 0, 1, 2, 10, 6; strike/worldeater.rs's we_warp_params)
            let we_warp = if s.key == "worldeater" { strike::we_warp_params(&s.data, s.params[3], s.params[6]) } else { None };
            if s.key == "worldeater" {
                s.params[15] = we_tier;
                let [x, h, z, dome, a] = we_warp.unwrap_or([s.params[0], 0.0, s.params[2], 0.0, s.params[6]]);
                (s.params[0], s.params[1], s.params[2], s.params[10], s.params[6]) = (x, h, z, dome, a);
            }
            render::set_params(&s.params);
            // (the warp on for its span only: before and after it the frame keeps its culling)
            self.pace.hidden = s.key == "fold" && strike::FD_HIDDEN.contains(&s.params[3]);
            self.pace.spiky = s.key == "worldeater" && !self.we_uncapped;
            if s.key == "worldeater" {
                // (the wormsign and the dome over the target: the land itself lifted, till the breach)
                // [perf] while the warp is on the game culls nothing (every resident section drawn: ~8 ms at 1440p), and
                // since round 5 the warp only paints the dome's cracks: so on only while a dome is up, near enough to
                // be seen and in front of the camera
                let on = we_warp.is_some_and(|w| w[3] > 0.01 && we_dome_seen([s.params[4], s.params[5]], [w[0], w[2]], player.as_ref()));
                render::warp_on(on && !nowarp, 0.0, 0.0, 0.0, 0, 0.0);
                if perf::on() && perf::warp_changed(on) {
                    log::write(log::Level::Info, &format!("perf: warp {} at {:.2}", if on { "on" } else { "off" }, s.params[3]));
                }
            }
            if s.key == "earthquake" {
                // (the plates moving: the warp on from just before the first heave to rest; with the land really moved
                // (terrain on: a quarter in params[15]) the terrain held from just before the first edit, and the land
                // swapped in at rest once every edit is in: the hold lets go and the warp a frame after it)
                let p = &s.params;
                let real = p[15].fract() > 0.2;
                let (hold, warp, lag) = strike::eq_frame(p[3], real, strike::eq_land_in(), self.eq_held_secs, (self.eq_held, self.eq_lag));
                // (the terrain left alone: the plates ease back home after rest, the warp on till they are)
                let warp = warp || (!real && (strike::EQ_WARP_START..strike::EQ_BACK_END).contains(&p[3]));
                // (the walk: the camera drawn from the plate under the player's real feet as the warp draws it at this
                // frame's partial tick, and that plate kept from rocking; params 13 and 14 given again at once)
                let view = self.quaking.as_ref().map(|q| q.frame(f64::from(p[3]) + f64::from(self.since_tick.min(0.05)), warp));
                if let Some(v) = view {
                    (s.params[13], s.params[14]) = (v.p13, v.p14);
                    render::set_params(&s.params);
                }
                let off = view.map_or([0.0; 3], |v| v.offset);
                let clear = off == [0.0; 3];
                if !(clear && self.view_clear) {
                    render::set_view_offset(off[0], off[1], off[2]);
                }
                self.view_clear = clear;
                let p = &s.params;
                if hold {
                    self.eq_held_secs += seconds;
                }
                if self.eq_held && !hold {
                    log::write(log::Level::Info, &format!("earthquake: the land swapped in at {:.2} s, held {:.1} s{}", p[3], self.eq_held_secs, if strike::eq_land_in() { "" } else { ", some of it not in" }));
                }
                (self.eq_held, self.eq_lag) = (hold, lag);
                // (the trees that fall, once the land's work has found them: their table for the warp, given again only
                // when it changes, and the land round them drawn again as the copy they turn in)
                let (ver, trees, origin) = strike::eq_trees_now();
                if ver != self.eq_trees_sent {
                    let slabs = strike::eq_slabs_now();
                    render::set_warp_data(&strike::eq_tree_data(&trees, &slabs, origin));
                    self.eq_copy = self.eq_pl.as_ref().and_then(|pl| strike::eq_trees_copy(&trees, &slabs, pl));
                    self.eq_trees_sent = ver;
                    // (each slab's sound, at the slab, once)
                    if !slabs.is_empty() && !self.eq_slabs_cued {
                        self.eq_slabs_cued = true;
                        if let Some(me) = game::get_player() {
                            for (t, act) in strike::eq_slab_cues(&slabs, [me.x, me.y + 1.6, me.z]) {
                                s.given += 1;
                                s.more.push(Given { t, seq: s.given, act });
                            }
                        }
                    }
                    if !trees.is_empty() {
                        // (each one's sound, at its trunk, for where the player is now)
                        let mut cues = 0;
                        if let Some(me) = game::get_player() {
                            for (t, act) in strike::eq_tree_cues(&trees, [me.x, me.y + 1.6, me.z]) {
                                s.given += 1;
                                s.more.push(Given { t, seq: s.given, act });
                                cues += 1;
                            }
                        }
                        log::write(log::Level::Info, &format!("earthquake: {} trees given the warp, the copy {:?}, {cues} sound cues", trees.len(), self.eq_copy));
                    }
                }
                // (and before the plates move, while the land beside each crack heaves as the crack passes it)
                let lips = (strike::EQ_LIPS..strike::EQ_WARP_START).contains(&p[3]);
                match self.eq_copy.filter(|_| warp) {
                    Some((a, r)) => render::warp_on(true, a[0], a[1], a[2], 1, r),
                    None => render::warp_on(warp || lips, 0.0, 0.0, 0.0, 0, 0.0),
                }
                render::hold_world(hold);
                if hold {
                    render::hold_world_within(&[strike::eq_hold_within(p)]);
                }
                self.pace.hidden = hold;
            }
            if s.key == "fold" {
                let on = (strike::FD_WARP_START..strike::FD_WARP_END).contains(&s.params[3]);
                let p = &s.params;
                let copies = if strike::FD_COPY_ON.contains(&p[3]) { strike::FD_COPIES } else { 0 };
                render::warp_on(on, f64::from(p[0]), f64::from(p[1]), f64::from(p[2]), copies, strike::FD_COPY_R);
                // (the crater made behind what is on screen, and all shown on one frame; the terrain off, nothing to hold)
                render::hold_world(self.pace.hidden && self.terrain);
                if self.pace.hidden && self.terrain {
                    let (p, t) = (&s.params, s.params[3]);
                    render::hold_world_within(&strike::fd_hold_areas(t, [f64::from(p[0]), f64::from(p[2])], [f64::from(p[12]), f64::from(p[14])]));
                }
            }
        }
        self.hand_frame(seconds);
        trace("frame: strike");
        // (the wheel on its screen, or its leaving over the game once the screen is the game's again)
        if self.wheel.is_some() {
            self.paint_wheel(seconds);
        }
        trace("frame: wheel");
        // over the game: the loaded laser's mark while the designator is in hand (the PANEL switch), its charge
        let holding = holding_designator();
        let mark = (self.hud && holding && self.wheel.is_none()).then_some(self.laser);
        // (its pass being built: LOADING in the mark's place, the mark switched on or not; for a load the player asked for
        // whatever they hold, else with the designator in hand, and at once when it is pressed. An open wheel says it
        // itself, on the blade and the plate)
        let pressed = self.load_press || self.load_nag > 0.0;
        let wheel_up = self.wheel.as_ref().is_some_and(|w| w.left.is_none());
        let load = self
            .loading
            .filter(|l| !wheel_up && (l.picked || holding || pressed))
            .map(|l| uplink::overlay::Load { laser: l.laser, t: l.t, now: pressed });
        self.overlay.far(self.loaded_far());
        if let Some(shapes) = self.overlay.frame(seconds, mark, self.terrain, load, uplink::geo::Map::now()) {
            ui::overlay(&shapes);
        }
        trace("frame: end");
    }

    fn command(&mut self, _name: &str, args: &str) -> Result<Option<String>, String> {
        meter::reset();
        let mut words = args.split_whitespace();
        match (words.next(), words.next()) {
            (Some("give"), _) => {
                self.learned();
                world::run_commands(&[format!("give @s {DESIGNATOR}")]);
                Ok(Some("Orbital Laser Designator added to your inventory (R with it in hand: the laser wheel)".into()))
            }
            (Some("wheel"), _) => {
                self.open_wheel();
                Ok(None)
            }
            // (for a host that knows when the player leaves the world: the native build's glue, on the client level
            // unloading; the fork has no such hook, and the mod finds out on the next tick in a world, `in_world`)
            (Some("left-world"), _) => {
                self.left_world();
                self.clock = None;
                self.place = None;
                Ok(None)
            }
            (Some("approach"), Some(k)) if APPROACHES.iter().any(|a| a.key == k) => {
                self.approach = APPROACHES.iter().position(|a| a.key == k).unwrap_or(0);
                self.save();
                Ok(Some(format!("The ship comes in {}", APPROACHES[self.approach].label)))
            }
            (Some("arrival"), Some(k)) if ARRIVALS.iter().any(|a| a.key == k) => {
                self.arrival = ARRIVALS.iter().position(|a| a.key == k).unwrap_or(0);
                self.save();
                Ok(Some(format!("The ship {}", ARRIVALS[self.arrival].label)))
            }
            (Some("terrain"), Some(v @ ("on" | "off"))) => {
                self.terrain = v == "on";
                self.save();
                Ok(Some(format!("Terrain damage {v}")))
            }
            (Some("colour" | "color"), Some(k)) if COLOURS.iter().any(|c| c.key == k) => {
                let l = LASERS[self.laser];
                if !is_ship(l) {
                    return Err("The colour is the ship's: load the Mothership or the Downfall first".into());
                }
                self.colours[self.laser] = COLOURS.iter().position(|c| c.key == k).unwrap_or(0);
                self.save();
                Ok(Some(format!("The {} is lit {k}", l.title)))
            }
            (Some("meter"), Some("trace")) => {
                TRACE.with(|t| t.set(!t.get()));
                Ok(Some(format!("Tracing the strike's ticks: {}", TRACE.with(std::cell::Cell::get))))
            }
            (Some("meter"), v) => {
                self.meter_log = v.and_then(|v| v.parse::<f64>().ok()).map(|m| (m * 1e6) as u64);
                let (peak, tick) = meter::take_peak();
                Ok(Some(format!("Busiest tick since the last look: {:.2}M (tick {tick}); logging ticks over {}", peak as f64 / 1e6, self.meter_log.map_or("none".into(), |m| format!("{:.2}M", m as f64 / 1e6)))))
            }
            (Some("stop"), _) => {
                if self.strike.is_none() {
                    return Err("No strike under way".into());
                }
                self.stop_strike();
                Ok(Some("Strike stopped".into()))
            }
            (Some("skip"), Some(v)) => {
                let t: f32 = v.parse().map_err(|_| "/orbital skip SECONDS (0 to start at the beginning)".to_string())?;
                if self.terrain && t > 0.0 {
                    return Err("Skipping leaves out what the strike does to the land before then: /orbital terrain off first".into());
                }
                self.skip = t.max(0.0);
                Ok(Some(format!("The next strike starts {t} s in")))
            }
            (Some("hold"), Some(v)) => {
                self.hold = v.parse().map_err(|_| "/orbital hold SECONDS (0 lets it go)".to_string())?;
                Ok(Some(format!("Strikes held at {} s", self.hold)))
            }
            (Some("flyspeed"), Some("reset")) => {
                self.set_fly(1.0);
                Ok(Some("Flying speed back to vanilla's (1x)".into()))
            }
            (Some("flyspeed"), Some(v)) => {
                let m = wheel::parse_speed(v).ok_or("/orbital flyspeed N (times vanilla's, over 0, up to 1000) or reset")?;
                self.set_fly(m);
                Ok(Some(format!("Flying speed {}", wheel::speed_label(self.fly))))
            }
            (Some("flyspeed"), None) => Ok(Some(format!("Flying speed {} (/orbital flyspeed N, or reset)", wheel::speed_label(self.fly)))),
            (Some("hud"), Some(v @ ("on" | "off"))) => {
                self.hud = v == "on";
                self.save();
                self.update_panel();
                Ok(Some(format!("Status panel {v}")))
            }
            (Some("impactframes"), Some(v @ ("on" | "off"))) => {
                self.set_impact(v == "on");
                Ok(Some(format!("Impact frames {v} (the Rod from God's stark flash frames as it strikes)")))
            }
            (Some("impactframes"), Some(v)) if IMPACT_STYLES.contains(&v) => {
                self.impact_style = IMPACT_STYLES.iter().position(|&s| s == v).unwrap_or(1) as u8;
                self.set_impact(true);
                Ok(Some(format!("Impact frames: {v}")))
            }
            (Some("seed"), Some("random")) => {
                self.seed_lock = None;
                self.save();
                Ok(Some("Seed: random (a fresh look every strike)".to_string()))
            }
            (Some("seed"), Some("lock")) => {
                self.seed_lock = Some(self.last_seed);
                self.save();
                Ok(Some(format!("Seed: held at {} (the last strike's look, every strike; /orbital seed random to free it)", self.last_seed)))
            }
            (Some("seed"), Some(v)) => match v.parse::<u32>() {
                Ok(n) if (1..=SEEDS).contains(&n) => {
                    self.seed_lock = Some(n);
                    self.save();
                    Ok(Some(format!("Seed: held at {n} (the same look every strike; /orbital seed random to free it)")))
                }
                _ => Err(format!("/orbital seed 1-{SEEDS} | lock | random")),
            },
            (Some("seed"), None) => Ok(Some(match self.seed_lock {
                Some(n) => format!("Seed: held at {n} (/orbital seed random | lock | N)"),
                None => format!("Seed: random, the last strike's was {} (/orbital seed lock to keep it)", self.last_seed),
            })),
            (Some("perf"), Some(v @ ("nopass" | "pass"))) => {
                // (the World Eater's pass swapped for one that only copies the picture: what the game costs without it)
                let pass = if v == "nopass" { PASS_NULL } else { worldeater_pass(self.fast) };
                self.rebuild("worldeater", pass);
                Ok(Some(format!("Perf: the World Eater's pass {}", if v == "nopass" { "replaced by a copy" } else { "back" })))
            }
            (Some("perf"), Some(v @ ("warp" | "nowarp"))) => {
                self.we_nowarp = v == "nowarp";
                Ok(Some(format!("Perf: the World Eater's world warp {}", if self.we_nowarp { "off" } else { "on" })))
            }
            (Some("perf"), Some(v @ ("caps" | "nocaps"))) => {
                self.we_uncapped = v == "nocaps";
                Ok(Some(format!("Perf: the World Eater's caps {}", if self.we_uncapped { "off" } else { "on" })))
            }
            (Some("perf"), Some("dump")) => {
                // (the strike's params and mod_data as the pass has them now, for tools/preview: `perfdump:` lines)
                let Some(s) = &self.strike else { return Err("No strike under way".into()) };
                log::write(log::Level::Info, &format!("perfdump: clock {} params {}", s.clock(), s.params.iter().map(|p| p.to_string()).collect::<Vec<_>>().join(" ")));
                for (i, c) in s.data.chunks(512).enumerate() {
                    log::write(log::Level::Info, &format!("perfdump: data {} {}", i * 512, c.iter().map(|w| format!("{w:x}")).collect::<Vec<_>>().join(" ")));
                }
                log::write(log::Level::Info, &format!("perfdump: end {}", s.data.len()));
                Ok(Some("Perf: dumped".into()))
            }
            (Some("tune"), a) => tune::command(LASERS[self.laser].key, a, words.next()).map(Some),
            (Some("perf"), Some(v @ ("on" | "off"))) => {
                perf::set(v == "on");
                Ok(Some(format!("Perf log: {v} (a line a second of a strike: what the mod asked of the game)")))
            }
            (Some("knockback"), Some(v @ ("on" | "off"))) => {
                self.knock = v == "on";
                self.save();
                Ok(Some(format!("Knockback {v} (the Nuke's and the Rod's push on you)")))
            }
            (Some("knockback"), None) => Ok(Some(format!("Knockback: {} (/orbital knockback on or off)", if self.knock { "on" } else { "off" }))),
            (Some("carryview"), Some(v @ ("turn" | "still"))) => {
                self.carry_turn = v == "turn";
                self.save();
                Ok(Some(format!("Carry view: {v} (the Hurricane's carry {} your view)", if self.carry_turn { "turns and sways" } else { "leaves alone" })))
            }
            (Some("worldeater"), Some(v @ ("hunt" | "scripted"))) => {
                self.we_scripted = v == "scripted";
                self.save();
                Ok(Some(format!("World Eater: {} (the next strike)", if self.we_scripted { "SCRIPTED, the one-arch show" } else { "HUNT, it comes after you" })))
            }
            (Some("carryview"), None) => Ok(Some(format!("Carry view: {} (/orbital carryview turn or still)", if self.carry_turn { "turn" } else { "still" }))),
            (Some("follow"), Some(v @ ("on" | "off"))) => {
                self.set_follow(v == "on");
                Ok(Some(format!("Follow camera {v} (an orbit round the Nuke's or the Payload's bomb as it comes in, the mouse turning it; then the fireball and the cloud)")))
            }
            (Some("follow"), Some("distance")) => match words.next().map(str::parse::<f64>) {
                Some(Ok(d)) if d.is_finite() => {
                    self.follow_distance = d.clamp(follow::DISTANCE_MIN, follow::DISTANCE_MAX);
                    self.save();
                    Ok(Some(format!("Follow camera orbits {} blocks from the bomb", self.follow_distance)))
                }
                None => Ok(Some(format!("Follow camera distance: {} blocks (/orbital follow distance N, {} to {})", self.follow_distance, follow::DISTANCE_MIN, follow::DISTANCE_MAX))),
                _ => Err(format!("/orbital follow distance N ({} to {} blocks)", follow::DISTANCE_MIN, follow::DISTANCE_MAX)),
            },
            (Some("follow"), None) => Ok(Some(format!("Follow camera: {}, {} blocks out (/orbital follow on|off, /orbital follow distance N)", if self.follow { "on" } else { "off" }, self.follow_distance))),
            (Some("impactframes"), None) => Ok(Some(format!("Impact frames: {} (/orbital impactframes kanada, blackflash, cinematic or off)", if self.impact { IMPACT_STYLES[usize::from(self.impact_style.min(2))] } else { "off" }))),
            // (the World Eater's ground under the land, for this session: the three pass takes, round 12's loop, none)
            (Some("wormground"), Some(v)) if strike::WORMGROUND.contains(&v) => {
                strike::set_wormground(strike::WORMGROUND.iter().position(|w| *w == v).unwrap_or(0) as u8);
                Ok(Some(format!("World Eater ground: {v} (from the next strike, this session)")))
            }
            (Some("wormground"), _) => Ok(Some(format!("World Eater ground: {} (/orbital wormground a, b, c, old or off)", strike::WORMGROUND[usize::from(strike::wormground())]))),
            // (the Earthquake's sounds, for this session: synthesized, or the earlier set shaped from recordings)
            (Some("quakesound"), Some(v @ ("synth" | "real"))) => {
                QUAKE_SYNTH.with(|q| q.set(v == "synth"));
                Ok(Some(format!("Earthquake sounds: {v} (from the next strike, this session)")))
            }
            (Some("quakesound"), _) => Ok(Some(format!("Earthquake sounds: {} (/orbital quakesound synth|real)", if quake_synth() { "synth" } else { "real" }))),
            (Some("shadow"), Some(v @ ("on" | "off"))) => {
                self.shadow_off = v == "off";
                let flags = |o: &Self, i: f32| o.flags_of(i as u32);
                if let Some(i) = self.strike.as_ref().map(|s| s.params[7]) {
                    let f = flags(self, i);
                    if let Some(s) = &mut self.strike {
                        // (the quarter over it is the strike's own: whether its land is real)
                        s.params[15] = f + s.params[15].fract();
                    }
                }
                Ok(Some(format!("Cloud shadows {v}")))
            }
            (Some(c), v) if wheel::SOUND_LASERS.iter().any(|s| s.1 == c) => {
                let s = wheel::SOUND_LASERS.iter().position(|s| s.1 == c).unwrap_or(0);
                let name = wheel::SOUND_LASERS[s].2;
                let said = |alt: bool| if alt { "alternative" } else { "main" };
                match v {
                    Some(v @ ("main" | "alt")) => {
                        self.blast_alt[s] = v == "alt";
                        self.save();
                        Ok(Some(format!("{name} blast: {}", said(self.blast_alt[s]))))
                    }
                    None => Ok(Some(format!("{name} blast: {} (/orbital {c} main or alt)", said(self.blast_alt[s])))),
                    Some(_) => Err(format!("/orbital {c} main or alt")),
                }
            }
            (Some("foldpattern"), v) => {
                let names = |k: usize| strike::FD_PATTERNS[k].1.to_lowercase();
                match v.and_then(|v| strike::FD_PATTERNS.iter().position(|p| p.0 == v || p.1.to_lowercase() == v)) {
                    Some(k) => {
                        self.fold_pattern = k;
                        self.save();
                        Ok(Some(format!("Fold pattern: {} (the next strike's)", names(k))))
                    }
                    None if v.is_none() => Ok(Some(format!("Fold pattern: {} (/orbital foldpattern a, b or c)", names(self.fold_pattern)))),
                    None => Err("/orbital foldpattern a|b|c (umbrella, waterbomb, diagonal)".to_string()),
                }
            }
            (Some("foldstop"), v) => {
                const STOPS: [&str; 7] = ["the wake", "air pond", "shock", "squash", "overrun", "mushroom", "stutter"];
                match v.and_then(|v| v.parse::<usize>().ok()).filter(|&n| n < STOPS.len()) {
                    Some(n) => {
                        self.fold_stop = n;
                        Ok(Some(format!("Fold stop {n}: {} (the next strike's)", STOPS[n])))
                    }
                    None => Ok(Some(format!("Fold stop {}: {} (/orbital foldstop 0 to 6)", self.fold_stop, STOPS[self.fold_stop]))),
                }
            }
            (Some("quality"), Some("performance" | "perf")) => {
                self.set_quality_tier(true, true);
                Ok(Some("Quality performance: as fast, and the World Eater drawn at its lightest".into()))
            }
            (Some("quality"), Some(v @ ("full" | "fast"))) => {
                self.set_quality(v == "fast");
                Ok(Some(format!("Quality {}", if self.fast { "fast: the Payload's, the Nuke's and the Rod's smoke at half size" } else { "full: every pixel" })))
            }
            (Some("quality"), None) => Ok(Some(format!(
                "Quality: {} (/orbital quality full, fast or performance)",
                if self.lite { "performance" } else if self.fast { "fast" } else { "full" }
            ))),
            (Some(key), None) if unavailable(key).is_some() => {
                let title = LASERS.iter().find(|l| l.key == key).map_or(key, |l| l.title);
                Ok(Some(format!("{title}: {}", unavailable(key).unwrap_or_default())))
            }
            (Some(key), None) if LASERS.iter().any(|l| l.key == key) => {
                let was = self.laser;
                self.laser = LASERS.iter().position(|l| l.key == key).unwrap_or(0);
                self.note_swap(was, "command");
                self.save();
                Ok(Some(format!("{} loaded", LASERS[self.laser].title)))
            }
            _ => Err(format!(
                "/orbital give | wheel | terrain on|off | hud on|off | quality full|fast | impactframes kanada|blackflash|cinematic|off | foldpattern a|b|c | foldstop 0-6 | knockback on|off | carryview turn|still | worldeater hunt|scripted | follow on|off|distance N | seed N|lock|random | payloadsound|nukesound main|alt | flyspeed N|reset | stop | skip SECONDS | approach {} | arrival {} | colour {} | {}",
                APPROACHES.iter().map(|a| a.key).collect::<Vec<_>>().join("|"),
                ARRIVALS.iter().map(|a| a.key).collect::<Vec<_>>().join("|"),
                COLOURS.iter().map(|a| a.key).collect::<Vec<_>>().join("|"),
                LASERS.iter().map(|l| l.key).collect::<Vec<_>>().join(" | ")
            )),
        }
    }
}

horizon_mod_sdk::export_mod!(Orbital);

// The shader runs the impact at FIRE seconds into the strike.
const _: () = {
    let mut i = 0;
    while i < LASERS.len() {
        assert!(FIRE < LASERS[i].length);
        i += 1;
    }
};

#[cfg(test)]
mod tests {
    /// The game gives the entities' shader a warp's source up to its first `// [fragments]` line: `world_warp` must stand
    /// before that line, and the line must not be written anywhere before it (a comment would cut the source short).
    #[test]
    fn every_warp_has_its_vertex_part_before_the_fragments_line() {
        for (name, warp) in [("fold", super::FOLD_WARP), ("worldeater", super::PASS_WE_WARP), ("earthquake", super::PASS_EQ_WARP)] {
            let head = warp.split("// [fragments]").next().unwrap_or("");
            assert!(head.contains("fn world_warp("), "{name}: no world_warp before the first `// [fragments]`");
            assert!(warp.contains("fn world_fragment(") && !head.contains("fn world_fragment("), "{name}: world_fragment belongs after `// [fragments]`");
        }
    }
    #[test]
    fn own_passes_are_whole_and_small() {
        // the downfall's and the planet killer's passes leave out the other lasers' own functions and fs_main, keep what
        // they use, and are under the game's 256 KiB
        for (p, kept) in [
            (super::PASS_OWN[1], &["fn bh_lens(", "fn ms_hull(", "fn ms_frame(", "fn downfall(", "fn ms_air("][..]),
            (super::PASS_OWN[2], &["fn ray_seg(", "fn bolt_line(", "fn mh(", "fn planet_killer(", "fn lava_ramp("][..]),
            (super::PASS_OWN[3], &["fn ray_seg(", "fn mh(", "fn gfbm3(", "fn crystal_bloom(", "fn rot_axis("][..]),
            (super::PASS_OWN[4], &["fn mh(", "fn vnoise3(", "fn sinkhole(", "fn rot_axis(", "fn ign("][..]),
            (super::payload_pass(false), &["fn mh(", "fn gnoise3(", "fn payload(", "fn ign("][..]),
            (super::nuke_pass(false), &["fn mh(", "fn gnoise3(", "fn nuke(", "fn ign("][..]),
            (super::rod_pass(false), &["fn mh(", "fn gnoise3(", "fn rod(", "fn ign("][..]),
        ] {
            for gone in ["fn singularity(", "fn meteor_storm(", "fn mothership(", "fn fs_main(in: StageIn) -> @location(0) vec4<f32> {\n    if (th_is"] {
                assert!(!p.contains(gone), "{gone}");
            }
            for kept in kept {
                assert!(p.contains(kept), "{kept}");
            }
            assert_eq!(p.matches("@fragment").count(), 1);
            assert!(p.len() <= 256 << 10);
        }
        // the payload's at QUALITY FULL is the one above; at FAST it keeps its half-size stage, still under 256 KiB
        let fast = super::payload_pass(true);
        assert_eq!(fast.matches("@fragment").count(), 3);
        assert!(fast.contains("fn fs_half(") && fast.contains("fn fs_join(") && fast.len() <= 256 << 10);
        assert!(!super::payload_pass(false).contains("half_picture"));
        for fast in [false, true] {
            let p = super::nuke_pass(fast);
            assert_eq!(p.matches("@fragment").count(), if fast { 3 } else { 1 });
            assert_eq!(p.contains("fn fs_half(") && p.contains("fn fs_join("), fast);
            assert!(p.len() <= 256 << 10);
            assert!(!p.contains("half_picture") || fast);
            assert_eq!(p.matches("    // ---- the mushroom cloud: raymarched").count(), 1);
            assert!(p.contains("fn nuke(") && p.contains("// ---- the bomb") && !p.contains("v10_"));
            let r = super::rod_pass(fast);
            assert_eq!(r.matches("@fragment").count(), if fast { 3 } else { 1 });
            assert!(r.len() <= 256 << 10 && r.contains("fn rod(") && !r.contains("fn nuke("));
            let h = super::hurricane_pass(fast);
            assert_eq!(h.matches("@fragment").count(), if fast { 3 } else { 1 });
            assert!(h.len() <= 256 << 10 && h.contains("fn hurricane(") && h.contains("fn hu_debris(") && !h.contains("fn rod("));
            assert_eq!(h.contains("half_picture"), fast);
            // (the Tsunami's has no half-size stage: both qualities are the same pass)
            let t = super::tsunami_pass(fast);
            assert_eq!(t.matches("@fragment").count(), 1);
            assert!(t.len() <= 256 << 10 && t.contains("fn tsunami(") && t.contains("fn ts_under(") && !t.contains("fn hurricane("));
            let k = super::skybreak_pass(fast);
            assert_eq!(k.matches("@fragment").count(), if fast { 3 } else { 1 });
            assert!(k.len() <= 256 << 10 && k.contains("fn skybreak(") && !k.contains("fn tsunami("));
            assert_eq!(k.contains("half_picture"), fast);
            let w = super::worldeater_pass(fast);
            assert_eq!(w.matches("@fragment").count(), if fast { 3 } else { 1 });
            assert!(w.len() <= 256 << 10 && w.contains("fn we_body_hit(") && w.contains("fn we_head(") && !w.contains("fn carpetbomb("));
            assert!(w.contains("const WE_LEN: f32 = 1836.0;"), "the path's constants generated from we_path.rs");
            assert!(w.contains("const WE_STANDIN_MOUND: bool = false;") && !w.contains("const WE_STANDIN_MOUND: bool = true;"), "the stand-in mound is the preview's only");
            assert_eq!(w.contains("half_picture"), fast);
        }
        assert!(super::PASS_WE_WARP.contains("fn world_warp(") && super::PASS_WE_WARP.contains("const WE_SIGN: f32") && !super::PASS_WE_WARP.contains("&mod_data"));
        assert!(super::PASS_OWN[0].len() <= 256 << 10);
        assert!(!super::PASS_OWN[2].contains("fn downfall("));
        assert!(!super::PASS_OWN[3].contains("fn planet_killer("));
        assert!(!super::PASS_OWN[4].contains("fn crystal_bloom("));
        assert!(!super::payload_pass(false).contains("fn sinkhole("));
    }
    #[test]
    fn switching_quality_costs_nothing() {
        // a switch picks a ready-made pass (build.rs): no building, microseconds for every one of them back to back
        let t0 = std::time::Instant::now();
        let mut n = 0usize;
        for _ in 0..1000 {
            for fast in [false, true] {
                n += super::nuke_pass(fast).len() + super::payload_pass(fast).len();
            }
        }
        let each = t0.elapsed().as_secs_f64() * 1.0e6 / 2000.0;
        println!("a switch: {each:.3} us ({n})");
        assert!(each < 5.0, "{each} us");
    }
}

#[cfg(test)]
mod shove_tests {
    use super::knockback;

    #[test]
    fn the_knockback_throws_the_player_back_and_up_fading_with_distance() {
        let from = [0.0, 76.0, 0.0];
        let mut last = f32::MAX;
        for d in [0.0, 50.0, 200.0, 300.0, 400.0, 500.0, 540.0] {
            let [x, y, z] = knockback(from, [d * 0.6, 64.0, d * 0.8], 0.8, 0.55, 600.0).unwrap();
            let h = x.hypot(z);
            assert!(h <= last + 1e-6 && h <= 0.95 && y > 0.18 && y <= 0.6, "{d}: {x} {y} {z}");
            if d > 0.0 {
                assert!(x > 0.0 && z > 0.0 && (x / z - 0.75).abs() < 1e-4);
            }
            last = h;
        }
        assert!((knockback(from, [120.0, 64.0, 160.0], 0.8, 0.55, 600.0).unwrap()[1] - 0.55).abs() < 1e-6);
        assert!(knockback(from, [600.0, 64.0, 0.0], 0.8, 0.55, 600.0).is_none());
    }
    #[test]
    fn the_nuke_shoves_once_as_its_front_arrives() {
        use crate::strike::{Act, Target};
        let target = Target { block: [10, 64, -3], point: [10.5, 65.0, -2.5] };
        let nuke = crate::lasers::LASERS.iter().find(|l| l.key == "nuke").unwrap();
        let mut ev = crate::strike::plan(nuke, &target, false, "minecraft:overworld", 7.0, [10.5, 66.0, 297.0], 0);
        let (mut shoves, mut jolt) = (Vec::new(), f32::MAX);
        while let Some((t, act)) = ev.pop() {
            match act {
                Act::Shove { out, reach, .. } => shoves.push((t, out, reach)),
                Act::Shake { strength, .. } if strength > 0.9 => jolt = jolt.min(t),
                Act::Later(job) | Act::Soon(job) => ev.extend(job()),
                _ => {}
            }
        }
        assert_eq!(shoves.len(), 1);
        assert!((shoves[0].0 - jolt).abs() < 0.01, "{shoves:?} {jolt}");
    }
}

/// Strikes played through the mod's own playback (`tick_strike`, `edit`, `carve`, `stop_strike`, `fire`) against the
/// stand-in world of sdk.rs: fired again and again at one spot, stopped part way and fired again at once, the world's
/// answers to the reads coming at once, late, all together or never, the frames now quick and now slow (the edits
/// paced down and piling up). No tick may do more work (`meter`, which the fork's fuel harness ties to the game's
/// fuel) than a fair share of a tick's fuel, and a stop leaves nothing queued for the next strike to start on.
#[cfg(test)]
mod stress {
    use super::*;
    use horizon_mod_sdk::{
        game::Player,
        world::{ColumnBlocks, Hit, SurfaceHeights},
    };
    use sdk::fake;

    /// The most work a tick may do: well under the 50 million instructions of a tick's fuel.
    const CAP: u64 = 32_000_000;

    struct Rng(u64);
    impl Rng {
        fn next(&mut self) -> u64 {
            self.0 ^= self.0 << 13;
            self.0 ^= self.0 >> 7;
            self.0 ^= self.0 << 17;
            self.0
        }
        fn below(&mut self, n: u64) -> u64 {
            self.next() % n.max(1)
        }
    }

    /// The land round the target: hills, now and then deep craters of earlier strikes with water in their floor and
    /// lava under it, and trees.
    fn ground(x: i32, z: i32, cratered: bool) -> i32 {
        let (fx, fz) = (f64::from(x), f64::from(z));
        let mut h = 66.0 + 8.0 * (fx / 37.0).sin() * (fz / 53.0).cos();
        if cratered {
            let r = (fx - 1000.0).hypot(fz + 2000.0);
            if r < 110.0 {
                h -= 45.0 * (1.0 - (r / 110.0).powi(2));
            }
        }
        h as i32
    }
    fn column(x: i32, z: i32, below: u32, above: u32, cratered: bool) -> (i32, Vec<&'static str>) {
        let g = ground(x, z, cratered);
        let tree = (x.wrapping_mul(73_856_093) ^ z.wrapping_mul(19_349_663)) % 40 == 0;
        let wet = cratered && g < 40;
        let top = if tree { g + 7 } else if wet { 41 } else { g + 1 };
        let blocks = (top - below as i32..top + above as i32)
            .map(|y| match y {
                _ if y < g - 30 && cratered && (x + z) % 5 == 0 => "minecraft:lava",
                _ if y < g - 3 => "minecraft:stone",
                _ if y < g => "minecraft:dirt",
                _ if y == g => "minecraft:grass_block",
                _ if wet && y <= 40 => "minecraft:water",
                _ if tree && y <= g + 5 => "minecraft:oak_log",
                _ if tree && y <= g + 7 => "minecraft:oak_leaves",
                _ => "minecraft:air",
            })
            .collect();
        (top, blocks)
    }
    /// Which of the world's chunks are loaded: those round the player, and those forceloaded once they have been
    /// generated (a while after: far off, in the far terrain's LOD, the land under a target is not loaded until then).
    struct Loaded {
        me: (i32, i32),
        view: i32,
        forced: std::collections::HashMap<(i32, i32), u64>,
        /// How slowly the forceloaded chunks come (times the usual; 0: not while the strike lasts).
        slow: u64,
        now: u64,
    }
    impl Loaded {
        fn has(&self, x: i32, z: i32) -> bool {
            let (cx, cz) = (x >> 4, z >> 4);
            (cx - (self.me.0 >> 4)).abs() <= self.view && (cz - (self.me.1 >> 4)).abs() <= self.view || self.forced.get(&(cx, cz)).is_some_and(|&t| t <= self.now)
        }
        fn command(&mut self, c: &str) {
            let w: Vec<&str> = c.split_whitespace().collect();
            let n: Vec<i32> = w.iter().skip(2).filter_map(|v| v.parse().ok()).collect();
            if n.len() < 2 {
                return;
            }
            let (x1, z1) = if n.len() >= 4 { (n[2], n[3]) } else { (n[0], n[1]) };
            for cx in (n[0].min(x1) >> 4)..=(n[0].max(x1) >> 4) {
                for cz in (n[1].min(z1) >> 4)..=(n[1].max(z1) >> 4) {
                    if w[1] == "add" {
                        let h = (cx.wrapping_mul(73_856_093) ^ cz.wrapping_mul(19_349_663)).unsigned_abs() as u64 % 140;
                        let at = if self.slow == 0 { u64::MAX } else { self.now + (10 + h) * self.slow };
                        self.forced.entry((cx, cz)).or_insert(at);
                    } else {
                        self.forced.remove(&(cx, cz));
                    }
                }
            }
        }
    }
    fn answer(tag: u32, cols: &[(i32, i32)], below: u32, above: u32, cratered: bool, loaded: &Loaded) -> ColumnBlocks {
        let mut palette: Vec<String> = Vec::new();
        let (mut bases, mut blocks) = (Vec::new(), Vec::new());
        for &(x, z) in cols {
            if !loaded.has(x, z) {
                bases.push(None);
                blocks.extend(std::iter::repeat_n(0u16, (below + above) as usize));
                continue;
            }
            let (top, names) = column(x, z, below, above, cratered);
            bases.push(Some(top));
            for n in names {
                let i = palette.iter().position(|p| p == n).unwrap_or_else(|| {
                    palette.push(n.to_string());
                    palette.len() - 1
                });
                blocks.push(i as u16);
            }
        }
        let tints = cols.iter().flat_map(|_| [0x91BD59, 0x77AB2F, 0x3F76E4]).collect();
        ColumnBlocks { tag, palette, bases, blocks, tints }
    }

    /// How the world answers a sequence's reads.
    #[derive(Clone, Copy, Debug)]
    enum Answers {
        Next,
        Late(u64),
        /// Held, then all at once every so many ticks.
        Bunched(u64),
        /// Not at all (the land not loaded, the reads lost).
        Never,
    }

    struct Soak {
        o: Orbital,
        rng: Rng,
        tick: u64,
        answers: Answers,
        cratered: bool,
        reads: Vec<(u64, u32, Vec<(i32, i32)>, u32, u32)>,
        surveys: Vec<(u64, u32, Vec<(i32, i32)>)>,
        frame: f32,
        worst: (u64, String),
        loaded: Loaded,
        /// The spot the strikes are round (moved far off for a fresh one).
        home: (i32, i32),
        /// The most a tick took past what its counted work explains (release builds: work the meter does not count
        /// shows here), and where.
        slowest: (std::time::Duration, String),
    }
    impl Soak {
        fn new(seed: u64) -> Self {
            fake::with(|w| *w = fake::Fake::default());
            let mut o = Orbital::new(Orbital::parse(""));
            o.terrain = true;
            let loaded = Loaded { me: (1000, -1850), view: 12, forced: Default::default(), slow: 1, now: 0 };
            Soak { o, rng: Rng(seed.wrapping_mul(0x9E37_79B9_7F4A_7C15) | 1), tick: 0, answers: Answers::Next, cratered: false, reads: Vec::new(), surveys: Vec::new(), frame: 0.016, worst: (0, String::new()), loaded, home: (1000, -2000), slowest: Default::default() }
        }
        fn due(&mut self) -> u64 {
            match self.answers {
                Answers::Next => self.tick + 1,
                Answers::Late(n) => self.tick + 1 + self.rng.below(n),
                Answers::Bunched(n) => (self.tick / n + 1) * n,
                Answers::Never => u64::MAX,
            }
        }
        /// One tick: the world's answers due handed over, the frames drawn, the strike's tick played.
        fn step(&mut self, what: &str) {
            self.tick += 1;
            let (reads, surveys) = fake::with(|w| (std::mem::take(&mut w.reads), std::mem::take(&mut w.surveys)));
            for (tag, cols, below, above) in reads {
                let due = self.due();
                self.reads.push((due, tag, cols, below, above));
            }
            for (tag, cols) in surveys {
                let due = self.due();
                self.surveys.push((due, tag, cols));
            }
            let now = self.tick;
            self.loaded.now = now;
            for c in fake::with(|w| std::mem::take(&mut w.forceloads)) {
                self.loaded.command(&c);
            }
            let cratered = self.cratered;
            let (ready, wait): (Vec<_>, Vec<_>) = std::mem::take(&mut self.reads).into_iter().partition(|r| r.0 <= now);
            self.reads = wait;
            let (sready, swait): (Vec<_>, Vec<_>) = std::mem::take(&mut self.surveys).into_iter().partition(|r| r.0 <= now);
            self.surveys = swait;
            fake::with(|w| {
                for (_, tag, cols, below, above) in ready {
                    w.columns.push(answer(tag, &cols, below, above, cratered, &self.loaded));
                }
                // (the game keeps 16 answers for a mod between its polls, the latest)
                let n = w.columns.len();
                w.columns.drain(..n.saturating_sub(16));
                for (_, tag, cols) in sready {
                    let heights = cols.iter().map(|&(x, z)| self.loaded.has(x, z).then(|| ground(x, z, cratered) + 1)).collect();
                    w.heights.push(SurfaceHeights { tag, heights });
                }
            });
            // (the frames: quick, or slow for a while)
            if self.rng.below(60) == 0 {
                self.frame = [0.007, 0.016, 0.016, 0.045, 0.09, 0.2][self.rng.below(6) as usize];
            }
            for _ in 0..3 {
                self.o.pace.frame(self.frame);
            }
            meter::reset();
            let began = thread_time();
            self.o.tick_strike();
            let took = thread_time().saturating_sub(began);
            let spent = meter::spent();
            // (how much longer it took than the work the meter counted would: a natively built instruction is well
            // under half a nanosecond)
            let over = took.saturating_sub(std::time::Duration::from_nanos(spent / 2));
            if over > self.slowest.0 {
                let t = self.o.strike.as_ref().map_or(-1.0, |s| s.ticks as f32 * 0.05);
                self.slowest = (over, format!("{what} at {t:.2} s, {:.1} ms for {:.2}M counted", took.as_secs_f64() * 1e3, spent as f64 / 1e6));
            }
            if spent > self.worst.0 {
                let t = self.o.strike.as_ref().map_or(-1.0, |s| s.ticks as f32 * 0.05);
                self.worst = (spent, format!("{what} at {t:.2} s ({} edits, {} commands waiting)", self.o.edits.len(), self.o.carving.len() + self.o.spare.len()));
            }
        }
        fn fire(&mut self, laser: usize, at: (i32, i32)) {
            let g = ground(at.0, at.1, self.cratered);
            fake::with(|w| {
                w.hit = Some(Hit { block_x: at.0, block_y: g, block_z: at.1, x: f64::from(at.0) + 0.5, y: f64::from(g + 1), z: f64::from(at.1) + 0.5, block: "minecraft:grass_block".into() });
                w.player = Some(Player { x: f64::from(self.loaded.me.0) + 0.5, y: f64::from(g) + 40.0, z: f64::from(self.loaded.me.1) + 0.5, yaw: 180.0, pitch: 15.0, health: 20.0, food: 20, dimension: "minecraft:overworld".into() });
                w.clock = 1000 + self.tick;
            });
            self.o.laser = laser;
            // (as the mod's tick fires it: in the tick, before the strike's playback)
            self.tick += 1;
            meter::reset();
            self.o.fire();
            self.o.tick_strike();
            let spent = meter::spent();
            if spent > self.worst.0 {
                self.worst = (spent, format!("{} firing", LASERS[laser].key));
            }
        }
        fn stop(&mut self) {
            meter::reset();
            self.o.stop_strike();
            // nothing left for the next strike to start on
            // (but what must still be done, the Supercell's fires put out: `Act::Cleanup`)
            assert!(self.o.strike.is_none() && self.o.edits.iter().all(|e| e.2.cleanup) && self.o.carving.is_empty() && self.o.spare.is_empty());
            assert!(!self.o.edited);
        }
    }

    /// The CPU time this thread has used: what a tick's own work took, whatever else the machine is busy with. A tick
    /// timed by the clock on the wall is failed by a game, a build or the other tests taking its core away.
    #[cfg(target_os = "linux")]
    fn thread_time() -> std::time::Duration {
        #[repr(C)]
        struct Timespec {
            sec: i64,
            nsec: i64,
        }
        unsafe extern "C" {
            fn clock_gettime(clock: i32, t: *mut Timespec) -> i32;
        }
        const CLOCK_THREAD_CPUTIME_ID: i32 = 3;
        let mut t = Timespec { sec: 0, nsec: 0 };
        // SAFETY: `t` is a timespec of the 64-bit layout, alive for the call, and the call only writes it.
        assert_eq!(unsafe { clock_gettime(CLOCK_THREAD_CPUTIME_ID, &mut t) }, 0);
        std::time::Duration::new(t.sec as u64, t.nsec as u32)
    }
    /// (elsewhere the clock on the wall, from the first call: such a run wants the test alone, or `ORBITAL_NO_TIMING`)
    #[cfg(not(target_os = "linux"))]
    fn thread_time() -> std::time::Duration {
        static START: std::sync::OnceLock<std::time::Instant> = std::sync::OnceLock::new();
        START.get_or_init(std::time::Instant::now).elapsed()
    }

    /// `bound`: the most CPU time a tick may take past what its counted work explains (release builds only).
    fn soak(sequences: u64, seed: u64, bound: f64) -> (u64, String) {
        let (worst, at, slow, slow_at) = soak_timed(sequences, seed);
        eprintln!("most uncounted in a tick: {:.2} ms ({slow_at})", slow.as_secs_f64() * 1e3);
        // (in a release build, where a tick's time says something of its work: work the meter does not count, as a
        // scan over every column not yet loaded asked for each job, shows here even though the meter cannot see it)
        if !cfg!(debug_assertions) && std::env::var_os("ORBITAL_NO_TIMING").is_none() {
            assert!(slow.as_secs_f64() < bound, "a tick took {:.2} ms more than its counted work: {slow_at}", slow.as_secs_f64() * 1e3);
        }
        (worst, at)
    }
    fn soak_timed(sequences: u64, seed: u64) -> (u64, String, std::time::Duration, String) {
        let mut s = Soak::new(seed);
        let lasers: Vec<usize> = ["nuke", "nuke", "nuke", "rod", "rod", "payload", "planetkiller", "crystalbloom", "sinkhole", "downfall", "blackhole", "supercell", "hurricane", "tsunami", "fold", "supervolcano", "skybreak", "carpetbomb", "worldeater", "convergence", "earthquake"]
            .iter()
            .map(|k| LASERS.iter().position(|l| l.key == *k).expect("a laser"))
            // (`ORBITAL_SOAK_LASERS=worldeater,nuke`: only those)
            .filter(|&i| std::env::var("ORBITAL_SOAK_LASERS").map_or(true, |v| v.split(',').any(|k| k == LASERS[i].key)))
            .collect();
        for n in 0..sequences {
            let laser = lasers[s.rng.below(lasers.len() as u64) as usize];
            s.cratered = s.rng.below(2) == 0;
            s.answers = match s.rng.below(5) {
                0 => Answers::Next,
                1 => Answers::Late(10),
                2 => Answers::Late(60),
                3 => Answers::Bunched(10 + s.rng.below(60)),
                _ => Answers::Never,
            };
            // at and round the same spot, or (a third of the time) at a fresh one far off, never loaded: its land in the
            // far terrain's LOD, only the player's surroundings loaded and the target's chunks coming as they are
            // forceloaded, slowly or not at all; the player by it, some hundreds of blocks off, or near the
            // designator's reach
            if s.rng.below(3) == 0 {
                s.home = (s.home.0 + 3000 + s.rng.below(5000) as i32, s.home.1 - 2000 + s.rng.below(4000) as i32);
                s.loaded.view = [6, 8, 12][s.rng.below(3) as usize];
            }
            s.loaded.slow = [1, 1, 4, 20, 0][s.rng.below(5) as usize];
            let off = if s.rng.below(4) == 0 { 120 } else { 16 };
            let at = (s.home.0 + s.rng.below(2 * off + 1) as i32 - off as i32, s.home.1 + s.rng.below(2 * off + 1) as i32 - off as i32);
            let d = [150, 400 + s.rng.below(200) as i32, 500 + s.rng.below(500) as i32][s.rng.below(3) as usize];
            let a = s.rng.below(360) as f64 * std::f64::consts::PI / 180.0;
            s.loaded.me = (at.0 + (a.cos() * f64::from(d)) as i32, at.1 + (a.sin() * f64::from(d)) as i32);
            s.fire(laser, at);
            // stopped at once, soon, in the land read's first seconds, round the burst, late or never; fired again at
            // once or a little later
            let ticks = match s.rng.below(8) {
                0 => 1 + s.rng.below(5),
                1 => 5 + s.rng.below(60),
                2 => 60 + s.rng.below(300),
                3 => 300 + s.rng.below(500),
                4 => 20 + s.rng.below(40),
                5 => 210 + s.rng.below(100),
                _ => (LASERS[laser].length * 20.0) as u64 + 40,
            };
            let what = format!("#{n} {} {:?} from {d} off, chunks x{}", LASERS[laser].key, s.answers, s.loaded.slow);
            for _ in 0..ticks {
                s.step(&what);
                if s.o.strike.is_none() {
                    break;
                }
            }
            if s.o.strike.is_some() {
                s.stop();
            }
            for _ in 0..[0, 0, 1, 3, 20][s.rng.below(5) as usize] {
                s.step(&what);
            }
        }
        (s.worst.0, s.worst.1, s.slowest.0, s.slowest.1)
    }

    /// A Nuke called in on land far off, in the far terrain's LOD (none of it loaded as it fires, the player 800 blocks
    /// away): its land's work waits for the chunks it forceloads, a few steps a tick, and its terrain goes in once they
    /// have loaded, late; if they never do, it is left out (and said so) and nothing stalls.
    #[test]
    fn a_nuke_on_far_unloaded_land_waits_for_it_cheaply() {
        let nuke = LASERS.iter().position(|l| l.key == "nuke").expect("the nuke");
        for slow in [4, 20, 0] {
            let mut s = Soak::new(3);
            s.loaded = Loaded { me: (1800, -2000), view: 8, forced: Default::default(), slow, now: 0 };
            s.fire(nuke, (1000, -2000));
            let mut ticks = 0;
            while s.o.strike.is_some() {
                s.step("far");
                ticks += 1;
                assert!(ticks < 2200, "it never ended");
            }
            let (edits, logs) = fake::with(|w| (w.edits, w.logs.clone()));
            let left = logs.iter().any(|l| l.contains("never loaded"));
            eprintln!("chunks x{slow}: worst tick {:.2}M ({}), {edits} edits, {}", s.worst.0 as f64 / 1e6, s.worst.1, if left { "land left out" } else { "all of it in" });
            assert!(s.worst.0 <= CAP, "a tick of {:.2}M: {}", s.worst.0 as f64 / 1e6, s.worst.1);
            if slow == 0 {
                assert!(left, "the land never loaded and nothing said so");
            } else {
                // (the crater dug once the land came: thousands of edits; all of it when it came within the time, the
                // slowest some of it given up on and said so)
                assert!(edits > 1000, "the crater never went in ({edits} edits)");
                assert!(slow > 4 || !left, "the land came but was left out");
            }
        }
    }

    /// The Rod from God called in on land far off, as the Nuke is (`a_nuke_on_far_unloaded_land_waits_for_it_cheaply`):
    /// its land waits for the chunks, cheaply, and what never loads is left out and said so.
    #[test]
    fn a_rod_on_far_unloaded_land_waits_for_it_cheaply() {
        let rod = LASERS.iter().position(|l| l.key == "rod").expect("the rod");
        for slow in [4, 20, 0] {
            let mut s = Soak::new(3);
            s.loaded = Loaded { me: (1800, -2000), view: 8, forced: Default::default(), slow, now: 0 };
            s.fire(rod, (1000, -2000));
            let mut ticks = 0;
            while s.o.strike.is_some() {
                s.step("far");
                ticks += 1;
                assert!(ticks < 2200, "it never ended");
            }
            let (edits, logs) = fake::with(|w| (w.edits, w.logs.clone()));
            let left = logs.iter().any(|l| l.contains("never loaded"));
            eprintln!("chunks x{slow}: worst tick {:.2}M ({}), {edits} edits, {}", s.worst.0 as f64 / 1e6, s.worst.1, if left { "land left out" } else { "all of it in" });
            assert!(s.worst.0 <= CAP, "a tick of {:.2}M: {}", s.worst.0 as f64 / 1e6, s.worst.1);
            if slow == 0 {
                assert!(left, "the land never loaded and nothing said so");
            } else {
                // (the crater dug once the land came: thousands of edits; all of it when it came within the time, the
                // slowest some of it given up on and said so)
                assert!(edits > 1000, "the crater never went in ({edits} edits)");
                assert!(slow > 4 || !left, "the land came but was left out");
            }
        }
    }

    /// What a Supervolcano holds in memory (a mod has 64 MB): its peak well under it however late or bunched the world's
    /// answers, however slow the frames (the edits piling up behind them), all of it let go when it ends or is stopped,
    /// and one strike after another the same.
    #[test]
    fn a_supervolcano_stays_in_its_memory() {
        let sv = LASERS.iter().position(|l| l.key == "supervolcano").expect("the supervolcano");
        for (answers, slow, frame, stop) in [(Answers::Next, 1, 0.016, 0), (Answers::Bunched(40), 1, 0.016, 0), (Answers::Late(60), 4, 0.2, 0), (Answers::Next, 1, 0.2, 0), (Answers::Next, 1, 0.016, 180), (Answers::Bunched(16), 0, 0.016, 60)] {
            let mut s = Soak::new(9);
            s.answers = answers;
            let base = mem::live();
            for round in 0..3 {
                s.loaded = Loaded { me: (1000, -3000), view: 12, forced: Default::default(), slow, now: s.tick };
                mem::reset_peak();
                s.fire(sv, (1000, -2000));
                let mut ticks = 0;
                let mut most = 0;
                while s.o.strike.is_some() {
                    // (the frames going slow once the edits begin: before then they are what the machine is like)
                    s.frame = if ticks < 1060 { 0.016 } else { frame };
                    s.step("memory");
                    most = most.max(s.o.edits.len());
                    ticks += 1;
                    assert!(ticks < 2000, "it never ended");
                    if stop > 0 && ticks == stop {
                        s.stop();
                    }
                }
                // (its edits still waiting go on in after it)
                s.frame = 0.016;
                while !s.o.edits.is_empty() {
                    s.step("memory");
                }
                let peak = mem::peak();
                s.reads.clear();
                s.surveys.clear();
                fake::with(|w| {
                    w.columns.clear();
                    w.heights.clear();
                });
                eprintln!("{answers:?} chunks x{slow} frames {frame}: round {round}, peak {:.1} MB, held after {:.1} MB, {most} edits waiting at most", mem::mb(peak), mem::mb(mem::live().saturating_sub(base)));
                assert!(peak < 30 << 20, "a peak of {:.1} MB", mem::mb(peak));
                assert!(mem::live() < base + (2 << 20), "{:.1} MB held after it", mem::mb(mem::live() - base));
            }
        }
    }

    /// The Supervolcano's ten big plates (strike/vc_lodge.rs): on land that loads they go in as blocks and only then does
    /// the pass let them go; stopped with one half built, it is finished, and no other starts.
    #[test]
    fn the_plates_that_stay_go_in_whole() {
        let sv = LASERS.iter().position(|l| l.key == "supervolcano").expect("the supervolcano");
        let gone = |s: &Soak| (0..10).map(|i| s.o.strike.as_ref().map_or(0.0, |k| k.data.get(strike::vl_gone_word(i)).map_or(0.0, |w| f32::from_bits(*w)))).collect::<Vec<f32>>();
        // (all of it, to the end)
        let mut s = Soak::new(5);
        s.loaded = Loaded { me: (1000, -3000), view: 40, forced: Default::default(), slow: 1, now: s.tick };
        s.fire(sv, (1000, -2000));
        let mut ticks = 0;
        while ticks < 1300 {
            s.step("plates");
            ticks += 1;
        }
        let g = gone(&s);
        assert!(g.iter().filter(|t| **t > 29.0 && **t < 65.0).count() >= 8, "{g:?}");
        // (stopped just after the first has struck)
        let mut s = Soak::new(6);
        s.loaded = Loaded { me: (1000, -3000), view: 40, forced: Default::default(), slow: 1, now: s.tick };
        s.fire(sv, (1000, -2000));
        let mut ticks = 0;
        while ticks < 700 {
            s.step("plates");
            ticks += 1;
        }
        assert!(gone(&s).iter().all(|t| *t == 0.0), "{:?}", gone(&s));
        s.stop();
        let before = fake::with(|w| w.edits);
        let mut left = 0;
        while (!s.o.cleanup.is_empty() || !s.o.edits.is_empty()) && left < 2000 {
            s.step("plates");
            left += 1;
        }
        let after = fake::with(|w| w.edits);
        assert!(left < 2000, "it never finished");
        assert!((60..1800).contains(&(after - before)), "{} edits to finish it", after - before);
    }

    /// The Supervolcano's caldera is dug to its middle before the strike is over, the plates' work going on beside it:
    /// its land's stages wait their turn with theirs, and the strike's clock doesn't.
    #[test]
    fn the_caldera_is_dug_to_its_middle() {
        let sv = LASERS.iter().position(|l| l.key == "supervolcano").expect("the supervolcano");
        let mut s = Soak::new(5);
        s.loaded = Loaded { me: (1000, -3000), view: 40, forced: Default::default(), slow: 1, now: s.tick };
        fake::with(|w| w.keep_chunks = true);
        s.fire(sv, (1000, -2000));
        for tick in 0..1900 {
            fake::with(|w| w.tick = tick);
            s.step("caldera");
        }
        let (cx, cz) = (1000_i32 >> 4, -2000_i32 >> 4);
        let chunks = fake::with(|w| std::mem::take(&mut w.chunks));
        let inner: Vec<_> = (-14..=14).flat_map(|z| (-14..=14).map(move |x| (x, z))).filter(|(x, z)| x * x + z * z <= 14 * 14).collect();
        let left: Vec<_> = inner.iter().filter(|(x, z)| !chunks.contains_key(&(cx + x, cz + z))).collect();
        assert!(left.is_empty(), "{} of {} chunks of the caldera never dug: {:?}", left.len(), inner.len(), &left[..left.len().min(12)]);
        let last = inner.iter().map(|(x, z)| chunks[&(cx + x, cz + z)]).max().unwrap_or(0);
        assert!(last < 84 * 20, "the caldera's last chunk went in at {} s", last as f32 / 20.0);
    }

    /// The Earthquake's walk through lib.rs's own playback: a player on the plate that rises, standing still or walking
    /// off the land kept for last, is handed over (`world.shift-player`) before any edit at rest goes into the chunks
    /// round their real feet; a stop mid-strike puts the view back and lets the walk go.
    #[test]
    fn eq_walk_through_playback_hands_over_before_the_land_goes_in() {
        let eq = LASERS.iter().position(|l| l.key == "earthquake").expect("the earthquake");
        for (walking, stop) in [(false, false), (true, false), (false, true)] {
            let mut s = Soak::new(7);
            s.loaded = Loaded { me: (1000, -1890), view: 24, forced: Default::default(), slow: 1, now: s.tick };
            fake::with(|w| w.keep_chunks = true);
            s.fire(eq, (1000, -2000));
            fake::with(|w| {
                if let Some(p) = &mut w.player {
                    p.y = f64::from(ground(1000, -1890, false) + 1);
                }
            });
            assert!(s.o.quaking.is_some(), "a walk for the player");
            let hold = (9.6 * 20.0) as u64;
            let mut handed = None;
            for tick in 0..1000u64 {
                fake::with(|w| w.tick = tick);
                s.step("earthquake");
                if stop && tick == 400 {
                    fake::with(|w| w.view_offset = [1.0; 3]);
                    s.stop();
                    assert!(s.o.quaking.is_none() && fake::with(|w| w.view_offset) == [0.0; 3], "stopped: the walk let go, the view back");
                    break;
                }
                let t = s.o.strike.as_ref().map_or(99.0, |st| st.clock());
                if walking && handed.is_none() && t > 6.0 {
                    fake::with(|w| {
                        if let Some(p) = &mut w.player {
                            p.x += 0.4;
                        }
                    });
                }
                let feet = fake::with(|w| w.player.as_ref().map(|p| (p.x, p.z)).unwrap());
                s.o.quake_tick();
                if handed.is_none() && fake::with(|w| !w.shifts.is_empty()) {
                    handed = Some(t);
                }
                if handed.is_none() {
                    // (nothing at rest gone into a chunk round their real feet while they walk the unmoved land)
                    // (the chunks within a block of their feet)
                    let ch = |v: f64| (v.floor() as i32) >> 4;
                    let (a0, a1, b0, b1) = (ch(feet.0 - 1.0), ch(feet.0 + 1.0), ch(feet.1 - 1.0), ch(feet.1 + 1.0));
                    let hit = fake::with(|w| (a0..=a1).flat_map(|i| (b0..=b1).map(move |j| (i, j))).find(|c| w.chunks.get(c).is_some_and(|&k| k >= hold)));
                    assert!(hit.is_none(), "walking {walking}: chunk {hit:?} edited at rest under them at {t:.2} s, before the hand-over");
                }
                if s.o.strike.is_none() {
                    break;
                }
            }
            if stop {
                continue;
            }
            let at = handed.expect("handed over");
            let shift = fake::with(|w| w.shifts[0]);
            eprintln!("walking {walking}: handed over at {at:.2} s, shifted {shift:?}");
            assert!(at < strike::EQ_RIDER_FROM, "handed over at {at}");
            if !walking {
                assert!(shift[1] > 20.0, "put up on the plate that rose: {shift:?}");
                assert!(at > strike::EQ_RIDER_FROM - 0.3, "handed over at {at}");
            }
            assert!(s.o.quaking.is_none() && fake::with(|w| w.view_offset) == [0.0; 3], "over: the view back");
        }
    }

    /// The follow camera: a Nuke fired with it on moves the player by kicks to their velocity once the bomb comes
    /// near (never a teleport, never a turn of their view, never their game mode), and puts them back where they stood
    /// once it is over (their view kept); the knockback left out meanwhile. Off, nothing of it.
    /// A strike fired counts for its laser (terrain on or off), kept in its own storage apart from the settings and read
    /// back as the mod starts again; a fire with nothing in range counts nothing; a laser key the list doesn't know is
    /// kept and ignored; the wheel is told the counts.
    #[test]
    fn strikes_fired_are_counted_and_kept() {
        fake::with(|w| *w = fake::Fake::default());
        let plasma = LASERS.iter().position(|l| l.key == "plasma").unwrap();
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        let _ = storage::set(FIRED, b"nuke=4\nsomeday_laser=7\nbroken line\n");
        let mut o = Orbital::new(Orbital::parse("terrain=0\n"));
        assert_eq!(o.fired_counts.counts[nuke], 4);
        assert_eq!(o.fired_counts.counts[plasma], 0);
        o.laser = plasma;
        o.fire();
        assert!(o.strike.is_none());
        assert_eq!(o.fired_counts.counts[plasma], 0, "a fire with nothing in range counted");
        for k in 0..2 {
            o.strike = None;
            fake::with(|w| {
                w.hit = Some(horizon_mod_sdk::world::Hit { block_x: 10, block_y: 64, block_z: -3, x: 10.5, y: 65.0, z: -2.5, block: "minecraft:grass_block".into() });
                w.player = Some(horizon_mod_sdk::game::Player { x: 10.5, y: 66.0, z: 97.5, yaw: 180.0, pitch: 15.0, health: 20.0, food: 20, dimension: "minecraft:overworld".into() });
            });
            o.fire();
            assert!(o.strike.is_some(), "fire {k}");
        }
        assert_eq!(o.fired_counts.counts[plasma], 2);
        assert_eq!(o.wheel_ctx().fired(plasma), 2);
        assert!(!o.wheel_ctx().unfired(plasma) && o.wheel_ctx().unfired(LASERS.iter().position(|l| l.key == "rod").unwrap()));
        // read back as the mod starts again; the settings untouched; the unknown key kept
        let again = Fired::load();
        assert_eq!(again, o.fired_counts);
        assert_eq!((again.counts[plasma], again.counts[nuke]), (2, 4));
        let text = String::from_utf8(storage::get(FIRED).unwrap()).unwrap();
        assert!(text.contains("someday_laser=7") && !text.contains("broken"), "{text}");
        assert!(!String::from_utf8(storage::get(SETTINGS).unwrap_or_default()).unwrap().contains("plasma="), "the counts in the settings file");
    }
    /// Nothing goes over the hotbar but the designator's NO TARGET IN RANGE: no strike plans a message, an old
    /// settings file's `messages` line is let be (the rest of it kept), and NO TARGET IN RANGE shows whatever it said.
    #[test]
    fn only_no_target_goes_over_the_hotbar() {
        let target = Target { block: [10, 64, -3], point: [10.5, 65.0, -2.5] };
        for l in LASERS {
            for approach in 0..2 {
                let plan = strike::plan(l, &target, false, "minecraft:overworld", 7.0, [10.5, 66.0, 97.0], approach);
                assert!(!plan.iter().any(|(_, a)| matches!(a, Act::Cmd(c) if c.starts_with("title "))), "{}", l.key);
            }
        }
        let old = Orbital::parse("terrain=0\nmessages=0\nhud=0\nquality=full\n");
        assert!(!old.terrain && !old.hud && !old.fast);
        let mut o = Orbital::new(old);
        fake::with(|w| {
            *w = fake::Fake::default();
            w.keep_commands = true;
        });
        o.fire();
        let ran = fake::with(|w| std::mem::take(&mut w.ran));
        assert!(ran.is_empty(), "{ran:?}");
        assert_eq!(o.overlay.said(), Some("NO TARGET IN RANGE"));
        assert!(o.strike.is_none());
    }
    /// Every control the old wheel had is a click somewhere on the Uplink: each laser's own settings in the hub's band
    /// (pointed at, in its class), terrain damage, and on the settings page the quality, the in-play mark, the flying
    /// speed (the bar and a typed one) and the seed's lock; and every setting so set is kept as before (`save`, `parse`).
    #[test]
    fn every_wheel_control_is_a_click_and_is_kept() {
        use uplink::{Hit, geo::Back};
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        let click = |o: &mut Orbital, want: &dyn Fn(&Hit) -> bool| -> bool {
            for _ in 0..40 {
                o.paint_wheel(1.0 / 60.0);
            }
            let Some(w) = o.wheel.as_ref() else { return false };
            let Some((Back::Rect(r), _)) = w.hits().iter().find(|h| want(&h.1)).copied() else { return false };
            o.wheel_click(r.x + r.w / 2.0, r.y + r.h / 2.0);
            true
        };
        for i in 0..LASERS.len() {
            fake::with(|w| w.cursor = None);
            o.open_wheel();
            let w = o.wheel.as_mut().unwrap();
            w.set_group(catalog::entry(LASERS[i].key).class, 1.0);
            for _ in 0..60 {
                o.paint_wheel(1.0 / 60.0);
            }
            let p = uplink::tests::at_blade(o.wheel.as_ref().unwrap(), i);
            fake::with(|w| w.cursor = Some(p));
            for row in uplink::rows_of(i) {
                for k in (0..row.count()).rev() {
                    assert!(click(&mut o, &|h| *h == Hit::Opt(row, k, i)), "{} {row:?} {k}", LASERS[i].key);
                    assert_eq!(row.picked(&o.wheel_ctx(), i), k, "{} {row:?}", LASERS[i].key);
                }
            }
            // a click on its blade (where it stands now the hub has grown) loads it, and the wheel closes as the pick's
            // motion ends
            let p = uplink::tests::at_blade(o.wheel.as_ref().unwrap(), i);
            fake::with(|w| w.cursor = Some(p));
            o.paint_wheel(1.0 / 60.0);
            o.wheel_click(p.0, p.1);
            assert_eq!(o.laser, i);
            for _ in 0..60 {
                o.paint_wheel(1.0 / 60.0);
            }
            assert!(o.wheel.is_none(), "{}: closed", LASERS[i].key);
        }
        fake::with(|w| w.cursor = None);
        o.open_wheel();
        assert!(click(&mut o, &|h| *h == Hit::Terrain));
        assert!(!o.terrain);
        assert!(click(&mut o, &|h| *h == Hit::Settings));
        for q in [0u8, 2, 1] {
            assert!(click(&mut o, &|h| *h == Hit::SheetQuality(q)));
            assert_eq!((o.fast, o.lite), (q >= 1, q == 2));
        }
        assert!(click(&mut o, &|h| *h == Hit::SheetTerrain(true)));
        assert!(o.terrain);
        assert!(click(&mut o, &|h| *h == Hit::SheetPanel(false)));
        assert!(!o.hud);
        assert!(click(&mut o, &|h| matches!(h, Hit::FlyBar(..))));
        assert!(o.fly > 1.0);
        assert!(click(&mut o, &|h| *h == Hit::FlyField));
        o.typed(input::Typed::Text("12.5".into()));
        o.typed(input::Typed::Key("key.keyboard.enter".into()));
        assert_eq!(o.fly, 12.5);
        assert!(click(&mut o, &|h| *h == Hit::SeedField));
        o.typed(input::Typed::Text("42".into()));
        o.typed(input::Typed::Key("key.keyboard.enter".into()));
        assert!(click(&mut o, &|h| *h == Hit::SeedLock(true)));
        assert_eq!(o.seed_lock, Some(42));
        assert!(click(&mut o, &|h| *h == Hit::Back));
        // a strike under way: the stop switch is there
        o.paint_wheel(0.0);
        assert!(!o.wheel.as_ref().unwrap().hits().iter().any(|h| h.1 == Hit::Stop));
        // kept: what was saved reads back the same
        let text = fake::with(|w| w.stored.get(SETTINGS).cloned()).map(|b| String::from_utf8(b).unwrap()).unwrap();
        let back = Orbital::new(Orbital::parse(&text));
        // (but for how far the world is drawn: the game's own setting, read as the wheel opens, never kept)
        let ctx = |o: &Orbital| format!("{:?}", uplink::Ctx { view: None, ..o.wheel_ctx() });
        assert_eq!(ctx(&back), ctx(&o));
        assert_eq!(back.page, o.page);
    }
    /// A wheel open on the game's screen with the cursor on it, after a few frames (`Mod::frame`, as the game calls it).
    fn wheel_up(o: &mut Orbital) {
        fake::with(|w| w.cursor = Some((-300.0, -170.0)));
        o.open_wheel();
        for _ in 0..30 {
            Mod::frame(o, 1.0 / 60.0);
        }
        assert!(o.wheel.as_ref().is_some_and(|w| w.seen && w.left.is_none()));
        assert!(fake::with(|w| w.screen), "the wheel's screen is open");
    }
    /// What lingers of the wheel over the game now (`ui.linger`): how many shapes, and the blur and the dim under them.
    fn lingering() -> Option<(usize, f32, f32)> {
        fake::with(|w| w.linger.as_ref().map(|(s, blur, dim)| (s.len(), *blur, *dim)))
    }
    /// The frames after the wheel's screen closed (the game closed it, or a pick did): never a paint (it would open the
    /// screen again), the wheel's leaving drawn over the game where its screen was (`ui.linger`, never in the overlay,
    /// which lies under the HUD), and nothing of it left once it is over. Under it the blur and the dim ease out with
    /// it (`eased_out`).
    fn leaves_over_the_game(o: &mut Orbital) {
        // (what had come of the backdrop as the wheel went: all of it, but for a wheel that went as it opened)
        let from = o.wheel.as_ref().map_or(1.0, |w| w.veil());
        let paints = fake::with(|w| w.paints);
        fake::with(|w| w.lingered.clear());
        let mut most = 0;
        for k in 0..60 {
            Mod::frame(o, 1.0 / 60.0);
            if k == 10 {
                // (the game's word comes on the next tick, after the frames saw it)
                o.wheel_screen_closed();
                o.show_wheel();
            }
            most = most.max(lingering().map_or(0, |l| l.0));
            let over = fake::with(|w| w.overlay.len());
            assert!(over < 20, "the leaving wheel in the overlay ({over} shapes)");
        }
        assert_eq!(fake::with(|w| w.paints), paints, "painted after the screen closed");
        assert!(!fake::with(|w| w.screen), "the screen opened again");
        assert!(most > 50, "the wheel's leaving drawn over the game ({most} shapes)");
        assert!(o.wheel.is_none(), "the wheel gone once its leaving is over");
        assert_eq!(lingering(), None, "the wheel's leaving left over the game");
        eased_out(1.0 / 60.0, from);
    }
    /// The blur and the dim under a leaving wheel, as `ui.linger` was given them frame after frame (frames of `dt`
    /// seconds) since `lingered` was last cleared: on the first frame all the screen had (`from` of the whole: nothing
    /// cuts as the screen closes), never rising, no step a frame bigger than the wheel's own fading takes (nothing
    /// pops), next to nothing by the time the wheel goes, and taken away with it.
    fn eased_out(dt: f32, from: f32) {
        let given = fake::with(|w| std::mem::take(&mut w.lingered));
        assert!(given.len() > 20, "the leaving was given {} times", given.len());
        let (first, last) = (given[0], given[given.len() - 1]);
        assert!((first.0 - WHEEL_BLUR * from).abs() <= WHEEL_BLUR * 0.001 && (first.1 - WHEEL_DIM * from).abs() <= WHEEL_DIM * 0.001, "the backdrop cut as the screen closed: {first:?} from {from}");
        assert_eq!(last, (0.0, 0.0), "the backdrop left up once the wheel had gone");
        // (the wheel's fading keeps 0.86 of itself a sixtieth of a second: `Uplink::step`)
        let step = 1.0 - 0.86f32.powf(dt * 60.0) + 1e-4;
        for pair in given[..given.len() - 1].windows(2) {
            let (a, b) = (pair[0], pair[1]);
            assert!(b.0 <= a.0 && b.1 <= a.1, "the backdrop came back: {a:?} then {b:?}");
            assert!(a.0 - b.0 <= WHEEL_BLUR * step && a.1 - b.1 <= WHEEL_DIM * step, "the backdrop jumped: {a:?} then {b:?}");
            // (the blur and the dim go together, each its share of the one amount)
            assert!((b.0 * WHEEL_DIM - b.1 * WHEEL_BLUR).abs() < 1e-4, "{b:?}");
        }
        let end = given[given.len() - 2];
        assert!(end.0 <= WHEEL_BLUR * 0.05 && end.1 <= WHEEL_DIM * 0.05, "the backdrop cut as the wheel went: {end:?}");
    }
    fn click_on(o: &mut Orbital, want: uplink::Hit) {
        let Some((uplink::geo::Back::Rect(r), _)) = o.wheel.as_ref().unwrap().hits().iter().find(|h| h.1 == want).copied() else { panic!("no {want:?}") };
        o.wheel_click(r.x + r.w / 2.0, r.y + r.h / 2.0);
        for _ in 0..30 {
            Mod::frame(o, 1.0 / 60.0);
        }
    }
    /// A pick hands the game back at once: the screen closes on the click and is never painted again, while the pick's
    /// motion is drawn over the game where the screen was, the screen's blur and dim easing out under it
    /// (`leaves_over_the_game`), and all of it goes once the motion is over.
    #[test]
    fn a_pick_hands_the_game_back_at_once() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        wheel_up(&mut o);
        o.wheel.as_mut().unwrap().set_group(catalog::entry("nuke").class, 1.0);
        for _ in 0..40 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        let p = uplink::tests::at_blade(o.wheel.as_ref().unwrap(), nuke);
        fake::with(|w| w.cursor = Some(p));
        Mod::frame(&mut o, 1.0 / 60.0);
        o.wheel_click(p.0, p.1);
        assert_eq!(o.laser, nuke);
        assert!(!fake::with(|w| w.screen), "the screen still open after the pick");
        assert_eq!(fake::with(|w| w.backdrop), (0.0, 0.0), "the screen's backdrop left up");
        assert!(o.wheel.as_ref().is_some_and(|w| w.left.is_some() && w.picked.is_some()));
        leaves_over_the_game(&mut o);
    }
    /// The blur and the dim never cut, however the wheel comes and goes. They come in with the opening wheel from none,
    /// by no more a frame than its own ease takes; a pick made while the wheel is still opening lets them go from what
    /// had come; frames of uneven lengths ease no worse; and a wheel opened again while the last one is still leaving
    /// takes what lingered away at once, its own screen's backdrop going on from what was left of it.
    #[test]
    fn the_backdrop_eases_out_with_the_leaving_wheel() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        // it comes in with the opening wheel
        fake::with(|w| w.cursor = Some((-300.0, -170.0)));
        o.open_wheel();
        assert_eq!(fake::with(|w| (w.screen, w.backdrop)), (true, (0.0, 0.0)), "the backdrop popped in with the screen");
        let mut was = (0.0f32, 0.0f32);
        for k in 0..40 {
            Mod::frame(&mut o, 1.0 / 60.0);
            let b = fake::with(|w| w.backdrop);
            let step = uplink::VEIL_IN + 0.006;
            assert!(b.0 >= was.0 && b.1 >= was.1 && b.0 - was.0 <= WHEEL_BLUR * step && b.1 - was.1 <= WHEEL_DIM * step, "the backdrop jumped as the wheel opened: {was:?} then {b:?}, frame {k}");
            assert!((b.0 * WHEEL_DIM - b.1 * WHEEL_BLUR).abs() < 1e-4, "{b:?}");
            was = b;
        }
        assert_eq!(was, (WHEEL_BLUR, WHEEL_DIM), "all of the backdrop once the wheel is up");
        fake::game_closes_screen();
        for _ in 0..80 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        assert!(o.wheel.is_none() && lingering().is_none());
        // picked three frames after it opened
        o.open_wheel();
        for _ in 0..3 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        assert!(o.wheel.as_ref().is_some_and(|w| w.veil() > 0.3 && w.veil() < 0.7), "part of the backdrop three frames in");
        o.wheel_loads(nuke, catalog::entry("nuke").class, "test");
        assert!(!fake::with(|w| w.screen));
        leaves_over_the_game(&mut o);
        // Escape, then frames now long and now short: no step bigger than the longest frame's
        wheel_up(&mut o);
        fake::game_closes_screen();
        fake::with(|w| w.lingered.clear());
        for k in 0..200 {
            Mod::frame(&mut o, [1.0 / 144.0, 1.0 / 30.0, 1.0 / 60.0][k % 3]);
        }
        assert!(o.wheel.is_none() && lingering().is_none());
        eased_out(1.0 / 30.0, 1.0);
        // opened again part way through its leaving
        wheel_up(&mut o);
        fake::game_closes_screen();
        for _ in 0..12 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        let (shapes, blur, dim) = lingering().expect("the wheel is leaving over the game");
        assert!(shapes > 50 && blur > 0.0 && blur < WHEEL_BLUR && dim > 0.0 && dim < WHEEL_DIM, "{shapes} shapes, {blur}, {dim}");
        o.open_wheel();
        assert_eq!(lingering(), None, "the old wheel's leaving under the new wheel");
        let (screen, now) = fake::with(|w| (w.screen, w.backdrop));
        assert!(screen && (now.0 - blur).abs() < 1e-4 && (now.1 - dim).abs() < 1e-4, "the backdrop stepped as the wheel opened again: {blur}, {dim} then {now:?}");
        for _ in 0..40 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        assert_eq!(fake::with(|w| w.backdrop), (WHEEL_BLUR, WHEEL_DIM));
    }
    /// The wheel's key closes the wheel as Escape does, whatever the player has bound it to: the game hands the mod the
    /// bind's press on its screen by the bind's name (`input.poll-screen-keys`), never the letter. So R typed closes
    /// nothing (the wheel bound elsewhere, or R still held from opening it, whose repeats the game only types), nor
    /// does another bind's press; with a field holding the keyboard the wheel's key only types into it; and bound to
    /// a key the wheel uses itself (an arrow), it closes the wheel rather than turning it.
    #[test]
    fn the_wheels_key_closes_the_wheel_whatever_it_is_bound_to() {
        use input::Typed;
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        let up = |o: &Orbital| o.wheel.as_ref().is_some_and(|w| w.left.is_none()) && fake::with(|w| w.screen);
        // (a tick's part: what the game has for the mod's screen, as `Mod::tick` takes it)
        let tick = |o: &mut Orbital, typed: Vec<Typed>| {
            let pressed = sdk::poll_screen_keys();
            o.screen_keys(&pressed, typed);
            for _ in 0..3 {
                Mod::frame(o, 1.0 / 60.0);
            }
        };
        wheel_up(&mut o);
        // R, tick after tick (held from opening the wheel, or the wheel bound to another key): typed, nothing more
        for _ in 0..10 {
            tick(&mut o, vec![Typed::Text("r".into())]);
            tick(&mut o, vec![Typed::Text("R".into()), Typed::Text("r".into())]);
        }
        assert!(up(&o), "R closed a wheel it is not bound to");
        // another of the mod's keys
        fake::key_on_screen("other");
        tick(&mut o, vec![]);
        assert!(up(&o));
        // a field has the keyboard: the wheel's key (bound to 5, say) types and closes nothing
        click_on(&mut o, uplink::Hit::Settings);
        for _ in 0..60 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        click_on(&mut o, uplink::Hit::SeedField);
        assert!(o.wheel.as_ref().is_some_and(|w| w.typing.is_some() && w.seed_typing));
        fake::key_on_screen(WHEEL_KEY);
        tick(&mut o, vec![Typed::Text("5".into())]);
        assert!(up(&o), "the wheel's key closed the wheel from a text field");
        assert_eq!(o.wheel.as_ref().and_then(|w| w.typing.clone()).as_deref(), Some("5"), "and did not type");
        tick(&mut o, vec![Typed::Key("key.keyboard.enter".into())]);
        assert_eq!(o.seed_lock, Some(5));
        assert!(up(&o) && o.wheel.as_ref().is_some_and(|w| w.typing.is_none()));
        // no field: it closes the wheel (the settings page open or not), and what it typed goes with it
        fake::key_on_screen(WHEEL_KEY);
        tick(&mut o, vec![Typed::Text("5".into())]);
        assert!(o.wheel.as_ref().is_none_or(|w| w.left.is_some()), "the wheel's key did not close the wheel");
        assert!(!fake::with(|w| w.screen), "the screen still open");
        leaves_over_the_game(&mut o);
        // a press left over from a screen that has closed is never handed on: the next wheel stays up
        wheel_up(&mut o);
        tick(&mut o, vec![]);
        assert!(up(&o));
        // bound to an arrow: the wheel closes, its class not turned
        let page = o.page;
        fake::key_on_screen(WHEEL_KEY);
        tick(&mut o, vec![Typed::Key("key.keyboard.right".into())]);
        assert!(!fake::with(|w| w.screen) && o.page == page, "page {} then {}", page, o.page);
        // and the game's word of a press is only for an open screen
        for _ in 0..60 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        fake::key_on_screen(WHEEL_KEY);
        assert!(sdk::poll_screen_keys().is_empty());
    }
    /// The wheel up on laser `i`'s class with `i` pointed at, its settings in the hub.
    fn pointed_at(o: &mut Orbital, i: usize) {
        o.wheel.as_mut().unwrap().set_group(catalog::entry(LASERS[i].key).class, 1.0);
        for _ in 0..40 {
            Mod::frame(o, 1.0 / 60.0);
        }
        let p = uplink::tests::at_blade(o.wheel.as_ref().unwrap(), i);
        fake::with(|w| w.cursor = Some(p));
        for _ in 0..40 {
            Mod::frame(o, 1.0 / 60.0);
        }
        assert!(o.wheel.as_ref().is_some_and(|w| w.focus == Some(i)), "{} pointed at", LASERS[i].key);
    }
    const BEACON: &str = "minecraft:block.beacon.activate";
    fn beacons() -> usize {
        fake::with(|w| w.sounds.iter().filter(|s| *s == BEACON).count())
    }
    /// A setting clicked under a laser pointed at (not the loaded one) loads that laser as a pick does, but the wheel
    /// stays open and usable: the setting set, the laser stored, the pick's sound, its blade flashing and the loaded
    /// marks crossing over to it, its pass being built meanwhile (LOADING on the wheel if that takes longer than a
    /// moment: `the_wheel_opened_while_a_pass_loads_says_so_and_stays_usable`), and the log saying what was swapped.
    /// Escape after closes the wheel with the laser still loaded.
    #[test]
    fn a_setting_of_a_pointed_laser_loads_it_and_keeps_the_wheel() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = WARM_AFTER;
        let plasma = LASERS.iter().position(|l| l.key == "plasma").unwrap();
        let mothership = LASERS.iter().position(|l| l.key == "mothership").unwrap();
        o.laser = plasma;
        wheel_up(&mut o);
        // (the loaded laser's pass held, as after a while in the game)
        for _ in 0..10 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        assert_eq!(o.compiled, Some(pass_of(LASERS[plasma])));
        pointed_at(&mut o, mothership);
        let before = beacons();
        let row = uplink::Row::Arrival;
        let Some((uplink::geo::Back::Rect(r), _)) = o.wheel.as_ref().unwrap().hits().iter().find(|h| h.1 == uplink::Hit::Opt(row, 2, mothership)).copied() else { panic!("no arrival choice") };
        o.wheel_click(r.x + r.w / 2.0, r.y + r.h / 2.0);
        assert_eq!(o.arrival, 2, "the setting set");
        assert_eq!(o.laser, mothership, "the pointed laser loaded");
        assert_eq!(beacons(), before + 1, "the pick's sound");
        let kept = Orbital::parse(&fake::with(|w| w.stored.get(SETTINGS).cloned()).map(|b| String::from_utf8(b).unwrap()).unwrap());
        assert_eq!(kept.laser, mothership, "and kept");
        assert!(fake::with(|w| w.logs.iter().any(|l| l.starts_with("uplink-swap:") && l.contains("plasma -> mothership by setting click"))), "logged");
        let needs_pass = pass_of(LASERS[mothership]) != pass_of(LASERS[plasma]);
        {
            let w = o.wheel.as_ref().unwrap();
            assert!(w.left.is_none() && w.picked.is_none(), "the wheel stays open");
            assert!(fake::with(|w| w.screen));
        }
        // the marks cross over: on the old blade going, on the new one coming, then only on the new
        Mod::frame(&mut o, 1.0 / 60.0);
        assert_eq!(o.loading.is_some(), needs_pass, "its pass being built");
        let w = o.wheel.as_ref().unwrap();
        let (new, old) = (w.loaded_mark(mothership, o.laser), w.loaded_mark(plasma, o.laser));
        assert!(new < 0.5 && old > 0.5, "crossing over ({new}, {old})");
        for _ in 0..60 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        let w = o.wheel.as_ref().unwrap();
        assert_eq!((w.loaded_mark(mothership, o.laser), w.loaded_mark(plasma, o.laser)), (1.0, 0.0), "crossed over");
        assert!(w.load_o() == 0.0 && o.loading.is_none(), "no LOADING once the pass is built");
        assert_eq!(o.compiled, Some(pass_of(LASERS[mothership])));
        assert!(w.left.is_none(), "still open");
        assert_eq!(w.labs.iter().filter(|l| l.text == "LOADED").count(), 1, "LOADED once, on the new blade");
        // the wheel still usable: another setting of it changes only that
        let before = beacons();
        click_on(&mut o, uplink::Hit::Opt(row, 0, mothership));
        assert_eq!((o.arrival, o.laser, beacons()), (0, mothership, before), "the loaded laser's setting: nothing loaded");
        // Escape closes it, the laser kept
        fake::game_closes_screen();
        leaves_over_the_game(&mut o);
        assert_eq!(o.laser, mothership);
        let watched: Vec<String> = fake::with(|w| w.logs.iter().filter(|l| l.starts_with("uplink-swap:")).cloned().collect());
        assert!(watched.len() == 2 && watched[1].contains("longest frame") && watched[1].contains("LOADING showed"), "the watch's line two seconds on {watched:#?}");
        if std::env::var("UPLINK_SWAP_SHOW").is_ok() {
            println!("{}", watched.join("\n"));
        }
    }
    /// A setting shared between lasers (knockback, the follow camera) clicked under a pointed laser loads that laser
    /// too; while its pass is still being built the wheel takes clicks; Enter after it only closes the wheel.
    #[test]
    fn a_shared_setting_under_a_pointed_laser_loads_it_too() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = WARM_AFTER;
        let plasma = LASERS.iter().position(|l| l.key == "plasma").unwrap();
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        let payload = LASERS.iter().position(|l| l.key == "payload").unwrap();
        o.laser = plasma;
        wheel_up(&mut o);
        for _ in 0..10 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        pointed_at(&mut o, nuke);
        let knock = o.knock;
        let k = if knock { 1 } else { 0 };
        let Some((uplink::geo::Back::Rect(r), _)) = o.wheel.as_ref().unwrap().hits().iter().find(|h| h.1 == uplink::Hit::Opt(uplink::Row::Knock, k, nuke)).copied() else { panic!("no knockback choice") };
        o.wheel_click(r.x + r.w / 2.0, r.y + r.h / 2.0);
        assert_eq!((o.knock, o.laser), (!knock, nuke), "knockback set and the Nuke loaded");
        // (its pass takes a while to build)
        fake::with(|w| w.build_frames = 100_000);
        Mod::frame(&mut o, 1.0 / 60.0);
        assert_eq!(o.loading.map(|l| l.laser), Some(nuke), "the Nuke's pass being built");
        // (at once, its pass still being built: the Payload's follow camera, a click that goes through, and loads the Payload)
        let p = uplink::tests::at_blade(o.wheel.as_ref().unwrap(), payload);
        fake::with(|w| w.cursor = Some(p));
        for _ in 0..30 {
            o.paint_wheel(1.0 / 60.0);
        }
        let follow = o.follow;
        let k = if follow { 1 } else { 0 };
        let Some((uplink::geo::Back::Rect(r), _)) = o.wheel.as_ref().unwrap().hits().iter().find(|h| h.1 == uplink::Hit::Opt(uplink::Row::Follow, k, payload)).copied() else { panic!("no follow choice") };
        o.wheel_click(r.x + r.w / 2.0, r.y + r.h / 2.0);
        assert_eq!(o.laser, payload, "a click taken while a pass was being built");
        Mod::frame(&mut o, 1.0 / 60.0);
        assert_eq!(o.loading.map(|l| l.laser), Some(payload), "the Payload's pass takes the Nuke's place");
        fake::with(|w| w.build_frames = 0);
        for _ in 0..40 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        assert!(o.wheel.as_ref().is_some_and(|w| w.left.is_none() && w.load_o() == 0.0) && o.loading.is_none());
        // Enter: the shown laser is the loaded one; the wheel closes, nothing else changes
        o.typed(input::Typed::Key("key.keyboard.enter".into()));
        assert_eq!(o.laser, payload);
        assert!(o.wheel.as_ref().is_some_and(|w| w.left.is_some()), "Enter closes the wheel");
    }
    /// A laser the build can't play shows no settings to click: nothing can load it that way.
    #[test]
    fn a_laser_the_game_cannot_play_has_no_settings_to_click() {
        fake::with(|w| *w = fake::Fake::default());
        UNAVAILABLE.with(|u| *u.borrow_mut() = vec!["nuke"]);
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        wheel_up(&mut o);
        pointed_at(&mut o, nuke);
        let any = o.wheel.as_ref().unwrap().hits().iter().any(|h| matches!(h.1, uplink::Hit::Opt(_, _, i) if i == nuke));
        UNAVAILABLE.with(|u| u.borrow_mut().clear());
        assert!(!any, "no settings for a laser the game can't play");
        assert!(uplink::rows_of(nuke).is_empty() || !any);
    }

    /// Escape on the wheel: the game closes its screen and the mod never opens it again by painting.
    #[test]
    fn escape_on_the_wheel_closes_it_for_good() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        wheel_up(&mut o);
        fake::game_closes_screen();
        leaves_over_the_game(&mut o);
        // and it opens again as ever
        wheel_up(&mut o);
        assert!(fake::with(|w| w.painted.is_some()));
    }
    /// Escape on the settings page closes the whole wheel, as the old wheel's did (the game's key: the screen is gone
    /// and can't be kept for the wheel under it); it opens again on the wheel, not the page.
    #[test]
    fn escape_on_the_settings_page_closes_the_wheel() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        wheel_up(&mut o);
        click_on(&mut o, uplink::Hit::Settings);
        assert!(o.wheel.as_ref().unwrap().sheet);
        fake::game_closes_screen();
        leaves_over_the_game(&mut o);
        wheel_up(&mut o);
        assert!(!o.wheel.as_ref().unwrap().sheet);
    }
    /// Escape while a field has the keyboard: what was typed is dropped, nothing set, nothing painted.
    #[test]
    fn escape_while_typing_drops_what_was_typed() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        let fly = o.fly;
        wheel_up(&mut o);
        click_on(&mut o, uplink::Hit::Settings);
        click_on(&mut o, uplink::Hit::FlyField);
        o.typed(input::Typed::Text("12".into()));
        assert!(o.wheel.as_ref().unwrap().typing.is_some());
        fake::game_closes_screen();
        Mod::frame(&mut o, 1.0 / 60.0);
        o.typed(input::Typed::Key("key.keyboard.enter".into()));
        assert_eq!(o.fly, fly);
        leaves_over_the_game(&mut o);
    }
    /// A click away from a field sets what was typed in it, as Enter does: a speed by a click on the page, a seed by a
    /// click on the other field; a seed typed is held from then on (as `/orbital seed N` holds it) and RANDOM lets it
    /// go; a field left with nothing typed, or with a bad number, changes nothing.
    #[test]
    fn a_click_away_from_a_field_sets_what_was_typed() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        wheel_up(&mut o);
        click_on(&mut o, uplink::Hit::Settings);
        click_on(&mut o, uplink::Hit::FlyField);
        o.typed(input::Typed::Text("12".into()));
        // (the seed's field takes the keyboard: the speed typed is set)
        click_on(&mut o, uplink::Hit::SeedField);
        assert_eq!(o.fly, 12.0);
        assert!(o.wheel.as_ref().is_some_and(|w| w.seed_typing && w.typing.as_deref() == Some("")));
        assert_eq!(o.seed_lock, None);
        o.typed(input::Typed::Text("77".into()));
        // (a click on the page, off every control)
        click_on(&mut o, uplink::Hit::Sheet);
        assert_eq!(o.seed_lock, Some(77), "a seed typed is held");
        assert!(o.wheel_ctx().locked && o.wheel_ctx().seed == Some(77));
        assert!(o.wheel.as_ref().is_some_and(|w| w.typing.is_none() && w.sheet));
        assert!(Orbital::parse(&fake::with(|w| w.stored.get(SETTINGS).cloned()).map(|b| String::from_utf8(b).unwrap()).unwrap()).seed_lock == Some(77), "and kept");
        click_on(&mut o, uplink::Hit::SeedLock(false));
        assert_eq!(o.seed_lock, None);
        // Enter holds it too
        click_on(&mut o, uplink::Hit::SeedField);
        o.typed(input::Typed::Text("5".into()));
        o.typed(input::Typed::Key("key.keyboard.enter".into()));
        assert_eq!(o.seed_lock, Some(5));
        // nothing typed, or no seed at all: as it was
        click_on(&mut o, uplink::Hit::SeedField);
        click_on(&mut o, uplink::Hit::Sheet);
        assert_eq!(o.seed_lock, Some(5));
        click_on(&mut o, uplink::Hit::SeedField);
        o.typed(input::Typed::Text("999".into()));
        click_on(&mut o, uplink::Hit::FlyField);
        assert_eq!(o.seed_lock, Some(5), "999 is no seed");
        click_on(&mut o, uplink::Hit::Back);
        assert_eq!(o.fly, 12.0);
        assert!(o.wheel.as_ref().is_some_and(|w| !w.sheet && w.typing.is_none()));
    }
    /// A right-click turns the class on the wheel, and does nothing under the settings page (no class turning unseen
    /// behind it).
    #[test]
    fn a_right_click_under_the_settings_page_turns_nothing() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        wheel_up(&mut o);
        let group = o.wheel.as_ref().unwrap().group;
        o.turn_page(1);
        assert_ne!(o.wheel.as_ref().unwrap().group, group);
        let group = o.wheel.as_ref().unwrap().group;
        click_on(&mut o, uplink::Hit::Settings);
        o.turn_page(1);
        assert_eq!(o.wheel.as_ref().unwrap().group, group);
        assert_eq!(o.page, group);
        click_on(&mut o, uplink::Hit::Back);
        o.turn_page(1);
        assert_ne!(o.wheel.as_ref().unwrap().group, group);
    }
    /// The game's word first (`Event::ScreenClosed` before a frame saw the cursor go), or a setting changed by a
    /// command as the wheel leaves: still never a paint.
    #[test]
    fn the_screen_closed_event_first_and_commands_after_never_paint() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        wheel_up(&mut o);
        fake::game_closes_screen();
        o.wheel_screen_closed();
        let _ = o.command("orbital", "terrain off");
        o.turn_page(1);
        leaves_over_the_game(&mut o);
    }
    /// The death screen takes the wheel's place without closing it: the wheel leaves, the mod closes its side of the
    /// screen (so the next wheel opens), and paints nothing over it.
    #[test]
    fn the_player_dying_closes_the_wheel() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        wheel_up(&mut o);
        fake::game_covers_screen();
        let paints = fake::with(|w| w.paints);
        Mod::frame(&mut o, 1.0 / 60.0);
        assert!(o.wheel.as_ref().is_some_and(|w| w.left.is_some()));
        assert!(!fake::with(|w| w.screen), "the mod's side of the screen closed");
        assert_eq!(fake::with(|w| w.paints), paints);
        leaves_over_the_game(&mut o);
    }
    /// Leaving the world as the wheel leaves: gone at once, nothing of it (nor of its blur and dim) left over the game.
    #[test]
    fn leaving_the_world_as_the_wheel_leaves() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = 1;
        wheel_up(&mut o);
        fake::game_closes_screen();
        for _ in 0..5 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        assert!(lingering().is_some_and(|l| l.0 > 50), "the wheel is leaving over the game");
        let paints = fake::with(|w| w.paints);
        o.left_world();
        assert!(o.wheel.is_none());
        assert_eq!(lingering(), None, "the wheel's leaving left over the game");
        Mod::frame(&mut o, 1.0 / 60.0);
        assert_eq!(lingering(), None);
        assert!(fake::with(|w| w.overlay.len()) < 20);
        assert_eq!(fake::with(|w| w.paints), paints);
        // left with the wheel up: closed by the mod
        wheel_up(&mut o);
        o.left_world();
        assert!(o.wheel.is_none() && !fake::with(|w| w.screen));
    }
    /// What the overlay last sent says: a label's opacity (0 to 255), if it is there.
    fn overlay_says(text: &str) -> Option<u32> {
        fake::with(|w| {
            w.overlay.iter().find_map(|s| match s {
                ui::Shape::Label((t, _, st)) if t == text => Some(st.color >> 24),
                _ => None,
            })
        })
    }
    /// Frames as the game plays them (its ticks going on between).
    fn play(o: &mut Orbital, frames: usize) {
        for _ in 0..frames {
            o.load_idle = 0.0;
            Mod::frame(o, 1.0 / 60.0);
        }
    }
    /// A mod a while into a world, the Plasma loaded and its pass built, the designator in hand.
    fn in_play(hud: bool) -> Orbital {
        fake::with(|w| *w = fake::Fake::default());
        fake::with(|w| w.holding = true);
        let mut o = Orbital::new(Orbital::parse(""));
        o.ticks = WARM_AFTER;
        o.hud = hud;
        o.laser = LASERS.iter().position(|l| l.key == "plasma").unwrap();
        play(&mut o, 10);
        assert!(o.loading.is_none() && o.pass_ready() && !fake::with(|w| w.post_set), "the loaded laser's pass built and cleared");
        o
    }
    /// Laser `i` picked on the wheel by a click on its blade.
    fn pick(o: &mut Orbital, i: usize) {
        wheel_up(o);
        o.wheel.as_mut().unwrap().set_group(catalog::entry(LASERS[i].key).class, 1.0);
        play(o, 40);
        let p = uplink::tests::at_blade(o.wheel.as_ref().unwrap(), i);
        fake::with(|w| w.cursor = Some(p));
        play(o, 1);
        o.wheel_click(p.0, p.1);
        assert_eq!(o.laser, i);
    }
    /// A pick whose pass takes seconds to build: the game handed back at once and the wheel gone with its leaving, never
    /// held; the pass given to the game until it says it is ready; LOADING with the laser's name over the hotbar all
    /// that while, nothing of it in chat or as a title; the designator pressed meanwhile charges nothing and fires
    /// nothing, not even held until the pass is ready; once it is, LOADING eases out into the mark, the pass is
    /// cleared, the next press charges, and the log says how long the pass took.
    #[test]
    fn a_pick_whose_pass_takes_seconds_says_loading_until_it_is_built() {
        let mut o = in_play(true);
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        fake::with(|w| {
            w.build_frames = 600;
            w.keep_commands = true;
            w.hit = Some(horizon_mod_sdk::world::Hit { x: 0.5, y: 64.0, z: 300.5, block_x: 0, block_y: 63, block_z: 300, block: "minecraft:grass_block".into() });
        });
        let handed = fake::with(|w| w.handed);
        pick(&mut o, nuke);
        assert!(!fake::with(|w| w.screen), "the game handed back at the pick");
        play(&mut o, 60);
        assert!(o.wheel.is_none(), "the wheel held over the game");
        assert_eq!(o.loading.map(|l| (l.laser, l.picked)), Some((nuke, true)));
        assert!(fake::with(|w| w.post_set) && fake::with(|w| w.handed) == handed + 1, "its pass given to the game");
        assert_eq!(overlay_says("LOADING"), Some(255), "LOADING over the game");
        assert!(overlay_says(LASERS[nuke].title).is_some_and(|a| a >= 250), "the laser named");
        // the designator: nothing charges, nothing fires, LOADING stays
        let fails = || fake::with(|w| w.sounds.iter().filter(|s| *s == "minecraft:block.dispenser.fail").count());
        let before = fails();
        o.designator_down();
        assert!(o.aiming.is_none() && fails() == before + 1, "the designator charged while its pass was being built");
        for _ in 0..40 {
            o.aim_tick();
            play(&mut o, 3);
        }
        assert!(o.strike.is_none() && o.aiming.is_none(), "a strike fired before its pass was ready");
        // (still held as the pass is ready: nothing fires then either)
        play(&mut o, 600);
        assert!(o.loading.is_none() && o.pass_ready(), "ready once the game says so");
        assert!(!fake::with(|w| w.post_set), "the pass cleared once built");
        for _ in 0..40 {
            o.aim_tick();
            play(&mut o, 3);
        }
        assert!(o.strike.is_none(), "a press from before the pass was ready fired");
        assert_eq!(overlay_says("LOADING"), None, "LOADING left over");
        assert!(overlay_says("TERRAIN DAMAGE").is_some_and(|a| a > 190), "the mark back");
        // nothing of it in the old ways: no chat line, no title, no action bar
        assert!(fake::with(|w| !w.ran.iter().any(|c| c.starts_with("chat ") || c.contains("title ") || c.contains("actionbar"))), "{:?}", fake::with(|w| w.ran.clone()));
        // the next press charges, and fires
        o.designator_up();
        o.designator_down();
        assert_eq!(o.aiming, Some(0));
        for _ in 0..=LOCK_TICKS + 1 {
            o.aim_tick();
        }
        assert!(o.strike.is_some(), "the strike fired once its pass was ready");
        let watched: Vec<String> = fake::with(|w| w.logs.iter().filter(|l| l.starts_with("uplink-swap:")).cloned().collect());
        let line = watched.iter().find(|l| l.contains("longest frame")).expect("the watch's line");
        assert!(line.contains("its pass ready 10.0") && line.contains("LOADING showed 9.") || line.contains("LOADING showed 10."), "{line}");
    }
    /// A pick whose pass the game builds in a moment (one it holds, or its driver has seen): LOADING never shows.
    #[test]
    fn a_pass_built_in_a_moment_never_says_loading() {
        for frames in [0, 2, 12] {
            let mut o = in_play(true);
            let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
            fake::with(|w| w.build_frames = frames);
            pick(&mut o, nuke);
            for _ in 0..150 {
                play(&mut o, 1);
                assert_eq!(overlay_says("LOADING"), None, "a load of {frames} frames said LOADING");
            }
            assert!(o.loading.is_none() && o.pass_ready());
            o.designator_down();
            assert_eq!(o.aiming, Some(0), "ready: the designator charges");
        }
    }
    /// LOADING shows with the mark switched off too (SHOW LOADED LASER off), and without the designator in hand after a
    /// pick; once the pass is ready nothing is left over the game. A load nobody asked for (the loaded laser's pass as a
    /// world is joined) shows only with the designator in hand, and at once when it is pressed.
    #[test]
    fn loading_shows_with_the_mark_switched_off() {
        let mut o = in_play(false);
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        fake::with(|w| {
            w.build_frames = 300;
            w.holding = false;
        });
        pick(&mut o, nuke);
        play(&mut o, 100);
        assert!(overlay_says("LOADING").is_some_and(|a| a >= 250), "no LOADING with the mark off");
        assert!(overlay_says(LASERS[nuke].title).is_some_and(|a| a >= 250));
        assert_eq!(overlay_says("TERRAIN DAMAGE"), None, "the mark's line with the mark off");
        play(&mut o, 400);
        assert!(o.loading.is_none());
        assert!(fake::with(|w| w.overlay.is_empty()), "left over the game once ready: {} shapes", fake::with(|w| w.overlay.len()));
        // as a world is joined: the loaded laser's pass, nobody having asked
        fake::with(|w| *w = fake::Fake::default());
        fake::with(|w| w.build_frames = 100_000);
        let mut o = Orbital::new(Orbital::parse(""));
        o.hud = false;
        o.ticks = WARM_AFTER;
        play(&mut o, 120);
        assert_eq!(o.loading.map(|l| l.picked), Some(false));
        assert_eq!(overlay_says("LOADING"), None, "said with nothing in hand, nobody having asked");
        fake::with(|w| w.holding = true);
        play(&mut o, 40);
        assert!(overlay_says("LOADING").is_some_and(|a| a >= 250), "the designator in hand");
        // pressed: at once, even put away since
        fake::with(|w| *w = fake::Fake::default());
        fake::with(|w| w.build_frames = 100_000);
        let mut o = Orbital::new(Orbital::parse(""));
        o.hud = false;
        o.ticks = WARM_AFTER;
        play(&mut o, 5);
        o.designator_down();
        play(&mut o, 12);
        assert!(overlay_says("LOADING").is_some_and(|a| a > 200), "LOADING a fifth of a second after the press");
        assert!(o.aiming.is_none());
    }
    /// What the player's view settings won't show of a strike reaches the wheel's plate, the mark and the countdown
    /// from what the game answers of them (`render.distances`), which is asked as the wheel opens and every
    /// `DRAWN_EVERY` ticks and never by a frame. With settings that show every strike nothing is said anywhere. Short
    /// of the loaded laser's, the mark says so for a few seconds and gives the line back, the countdown says it while
    /// the designator is held, and the strike fires all the same. The mod only reads the settings.
    #[test]
    fn the_view_settings_are_read_now_and_then_and_said_where_they_fall_short() {
        use catalog::{Far, View};
        let mut o = in_play(true);
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        let said = |f: Far| overlay_says(f.label());
        fake::with(|w| w.hit = Some(horizon_mod_sdk::world::Hit { x: 0.5, y: 64.0, z: 300.5, block_x: 0, block_y: 63, block_z: 300, block: "minecraft:grass_block".into() }));
        // settings that show every strike (the far terrain on, far enough): nothing said
        o.drawn_tick();
        assert_eq!(o.drawn, Some(View { render: 32, far: 1024 }));
        pick(&mut o, nuke);
        assert_eq!(uplink::plate_far(&o.wheel_ctx(), nuke), None);
        for _ in 0..300 {
            play(&mut o, 1);
            assert!(said(Far::Needed).is_none() && said(Far::Recommended).is_none(), "said with settings that show the strike");
        }
        assert!(overlay_says("TERRAIN DAMAGE").is_some_and(|a| a > 190));
        // the game's own defaults: a render distance of 12, LOD Distance off. Not asked by a frame
        fake::with(|w| w.view = Some((12, 0)));
        let asked = fake::with(|w| w.views_asked);
        play(&mut o, 300);
        assert_eq!(fake::with(|w| w.views_asked), asked, "asked by a frame");
        assert!(said(Far::Recommended).is_none());
        // nor by a tick before its time; then by one
        o.ticks += DRAWN_EVERY - 1;
        o.drawn_tick();
        assert_eq!(fake::with(|w| w.views_asked), asked, "asked again before {DRAWN_EVERY} ticks");
        o.ticks += 1;
        o.drawn_tick();
        assert_eq!(fake::with(|w| w.views_asked), asked + 1);
        assert_eq!(o.drawn, Some(View { render: 12, far: 0 }));
        // the mark says it for a few seconds, in the terrain line's place, and gives the line back
        play(&mut o, 80);
        assert!(said(Far::Recommended).is_some_and(|a| a > 200), "the mark silent: {:?}", said(Far::Recommended));
        assert!(overlay_says("TERRAIN DAMAGE").is_none_or(|a| a < 8), "the terrain line under the words");
        play(&mut o, (60.0 * (uplink::overlay::FAR_SECS + 2.0)) as usize);
        assert!(said(Far::Recommended).is_none(), "the mark still says it");
        assert!(overlay_says("TERRAIN DAMAGE").is_some_and(|a| a > 190), "the terrain line not back");
        // the wheel: asked once as it opens, said on the plate of the lasers it is true of, never asked by its frames
        let asked = fake::with(|w| w.views_asked);
        wheel_up(&mut o);
        assert_eq!(fake::with(|w| w.views_asked), asked + 1, "asked as the wheel opens");
        play(&mut o, 200);
        assert_eq!(fake::with(|w| w.views_asked), asked + 1, "asked by the wheel's frames");
        assert_eq!(uplink::tests::far_said(&o.wheel.as_ref().unwrap().labs), Some(Far::Recommended.label()), "the Nuke's plate");
        let fold = LASERS.iter().position(|l| l.key == "fold").unwrap();
        o.wheel.as_mut().unwrap().set_group(catalog::entry("fold").class, 1.0);
        play(&mut o, 60);
        let p = uplink::tests::at_blade(o.wheel.as_ref().unwrap(), fold);
        fake::with(|w| w.cursor = Some(p));
        play(&mut o, 120);
        assert_eq!(uplink::tests::far_said(&o.wheel.as_ref().unwrap().labs), Some(Far::Needed.label()), "the Fold's plate");
        // shut again (Escape): the designator held says it under the countdown, and the strike fires all the same
        fake::game_closes_screen();
        play(&mut o, 90);
        assert!(o.wheel.is_none());
        o.designator_down();
        assert_eq!(o.aiming, Some(0), "the designator held back");
        o.aim_tick();
        play(&mut o, 2);
        assert_eq!(said(Far::Recommended), Some(255), "the countdown silent");
        for _ in 0..=LOCK_TICKS + 1 {
            o.aim_tick();
        }
        assert!(o.strike.is_some(), "the strike held back");
        play(&mut o, 30);
        assert!(said(Far::Recommended).is_none(), "said after the strike fired");
    }
    /// Another laser loaded (by command, the wheel shut) while the first's pass is still being built takes its place:
    /// the new pass handed to the game (the newest wins there), LOADING staying up whole with the new laser's name, the
    /// designator held back until the new one is ready; then it charges for the new laser.
    #[test]
    fn a_second_pick_while_one_loads_takes_its_place() {
        let mut o = in_play(true);
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        let worm = LASERS.iter().position(|l| l.key == "worldeater").unwrap();
        fake::with(|w| w.build_frames = 100_000);
        pick(&mut o, nuke);
        play(&mut o, 120);
        assert_eq!(overlay_says("LOADING"), Some(255));
        let handed = fake::with(|w| w.handed);
        Mod::command(&mut o, "orbital", "worldeater").expect("the command");
        assert_eq!(o.laser, worm);
        for k in 0..120 {
            play(&mut o, 1);
            assert_eq!(overlay_says("LOADING"), Some(255), "LOADING dipped {k} frames after the second pick");
        }
        assert_eq!(o.loading.map(|l| (l.laser, l.picked)), Some((worm, true)));
        assert_eq!(fake::with(|w| w.handed), handed + 1, "the second pass handed to the game");
        assert!(overlay_says(LASERS[worm].title).is_some_and(|a| a >= 250) && overlay_says(LASERS[nuke].title).is_none());
        o.designator_down();
        assert!(o.aiming.is_none());
        o.designator_up();
        fake::with(|w| w.build_frames = 0);
        play(&mut o, 90);
        assert!(o.loading.is_none() && o.pass_ready());
        assert_eq!(overlay_says("LOADING"), None);
        o.designator_down();
        assert_eq!(o.aiming, Some(0));
        let cut: Vec<String> = fake::with(|w| w.logs.iter().filter(|l| l.contains("cut short by the next swap")).cloned().collect());
        assert!(cut.iter().any(|l| l.contains("nuke") && l.contains("its pass not ready yet")), "{cut:#?}");
    }
    /// The wheel opened again while a pass is still being built: a fresh wheel on its screen, the loaded blade's plate
    /// and the wheel's plate saying LOADING (nothing of it over the game under the wheel), every control taking clicks;
    /// a pick of another laser there loads that one, its pass taking the first's place; and once that is built the
    /// wheel opened again says LOADED.
    #[test]
    fn the_wheel_opened_while_a_pass_loads_says_so_and_stays_usable() {
        let mut o = in_play(true);
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        let payload = LASERS.iter().position(|l| l.key == "payload").unwrap();
        fake::with(|w| w.build_frames = 100_000);
        pick(&mut o, nuke);
        play(&mut o, 90);
        assert_eq!(overlay_says("LOADING"), Some(255));
        wheel_up(&mut o);
        play(&mut o, 60);
        let said = |o: &Orbital, t: &str| o.wheel.as_ref().unwrap().labs.iter().filter(|l| l.text == t).count();
        assert_eq!((said(&o, "LOADING"), said(&o, "LOADED")), (2, 0), "LOADING on the blade's plate and the wheel's plate");
        assert_eq!(overlay_says("LOADING"), None, "LOADING over the game under the open wheel");
        assert!(fake::with(|w| w.screen) && o.wheel.as_ref().is_some_and(|w| w.left.is_none()));
        // usable: the terrain switch
        let terrain = o.terrain;
        click_on(&mut o, uplink::Hit::Terrain);
        assert_eq!(o.terrain, !terrain, "a switch clicked while a pass loads");
        // another laser picked: its pass takes the first's place
        let p = uplink::tests::at_blade(o.wheel.as_ref().unwrap(), payload);
        fake::with(|w| w.cursor = Some(p));
        play(&mut o, 2);
        o.wheel_click(p.0, p.1);
        assert_eq!(o.laser, payload);
        play(&mut o, 2);
        assert_eq!(o.loading.map(|l| l.laser), Some(payload));
        fake::with(|w| w.build_frames = 0);
        play(&mut o, 90);
        assert!(o.loading.is_none() && o.wheel.is_none());
        wheel_up(&mut o);
        play(&mut o, 60);
        assert_eq!((said(&o, "LOADING"), said(&o, "LOADED")), (0, 1));
    }
    /// A pass the game never says is ready (a build that hangs) is waited for no longer after `LOAD_GIVE_UP` seconds of
    /// play: the designator is let go. Time away from play (the title screen, a pause: no ticks) does not count.
    #[test]
    fn a_pass_that_never_comes_does_not_lock_the_designator() {
        let mut o = in_play(true);
        let nuke = LASERS.iter().position(|l| l.key == "nuke").unwrap();
        fake::with(|w| w.build_frames = u64::MAX / 2);
        pick(&mut o, nuke);
        // (minutes of frames with no tick: the title screen)
        for _ in 0..(LOAD_GIVE_UP as usize + 60) * 4 {
            Mod::frame(&mut o, 0.25);
        }
        assert!(o.loading.is_some() && !o.pass_ready(), "given up on while away from play");
        for _ in 0..(LOAD_GIVE_UP as usize + 2) * 4 {
            o.load_idle = 0.0;
            Mod::frame(&mut o, 0.25);
        }
        assert!(o.loading.is_none() && o.pass_ready(), "still waiting after {LOAD_GIVE_UP} s of play");
        o.designator_down();
        assert_eq!(o.aiming, Some(0));
    }
    #[test]
    fn the_stop_switch_shows_while_a_strike_is_under_way() {
        fake::with(|w| *w = fake::Fake::default());
        let mut c = uplink::tests::ctx(0);
        let m = uplink::geo::Map::now();
        let mut u = uplink::Uplink::open(&c, m);
        uplink::tests::settle(&mut u, &c, m, None);
        assert!(!u.hits().iter().any(|h| h.1 == uplink::Hit::Stop));
        c.striking = true;
        uplink::tests::settle(&mut u, &c, m, None);
        let Some((uplink::geo::Back::Rect(r), _)) = u.hits().iter().find(|h| h.1 == uplink::Hit::Stop).copied() else { panic!("no stop switch") };
        assert_eq!(u.click(r.x + 1.0, r.y + 1.0, &c), uplink::Act::Stop);
    }
    /// A laser the game can't play (the native build's, `unavailable`) is shown greyed out in the wheel with its note,
    /// and can't be loaded (a click, `/orbital <laser>`, the settings file) or fired; the others are as ever.
    #[test]
    fn a_laser_the_game_cannot_play_is_greyed_out_and_never_fires() {
        let fold = LASERS.iter().position(|l| l.key == "fold").expect("the Fold");
        let plasma = LASERS.iter().position(|l| l.key == "plasma").expect("the plasma");
        // (on the fork, every laser plays; on the native build, as its SDK says)
        let fork_build = native_unavailable("fold").is_none();
        assert!(!fork_build || LASERS.iter().all(|l| unavailable(l.key).is_none()));
        UNAVAILABLE.with(|u| *u.borrow_mut() = vec!["fold"]);
        assert_eq!(unavailable("fold"), Some("Not on the native build yet"));
        assert!(unavailable("rod").is_none());
        // the settings file's laser: the first instead
        assert_eq!(Orbital::parse("laser=fold\n").laser, 0);
        assert_eq!(Orbital::parse("laser=rod\n").laser, LASERS.iter().position(|l| l.key == "rod").unwrap());
        // the wheel: greyed out, its note on the plate while pointed at, no rows of its own
        assert!(uplink::rows_of(fold).is_empty());
        let mut o = Orbital::new(Orbital::parse(""));
        fake::with(|w| {
            *w = fake::Fake::default();
            w.keep_commands = true;
        });
        o.laser = plasma;
        o.open_wheel();
        let m = uplink::geo::Map::now();
        let w = o.wheel.as_mut().unwrap();
        w.set_group(catalog::entry("fold").class, 1.0);
        let ctx = o.wheel_ctx();
        let w = o.wheel.as_mut().unwrap();
        uplink::tests::settle(w, &ctx, m, None);
        let (x, y) = uplink::tests::at_blade(w, fold);
        uplink::tests::settle(w, &ctx, m, Some((x, y)));
        assert!(w.labs.iter().any(|l| l.text == "NOT ON THE NATIVE BUILD YET"), "the note on the plate");
        // a click on it, and the command: not loaded
        o.wheel_click(x, y);
        assert_eq!(o.laser, plasma);
        assert!(o.wheel.as_ref().is_some_and(|w| w.picked.is_none()), "the wheel stays up");
        // (its note lights at the click, and settles back)
        let note = |o: &Orbital| o.wheel.as_ref().unwrap().note_lit();
        assert!(note(&o) > 0.9);
        for _ in 0..90 {
            o.paint_wheel(1.0 / 60.0);
        }
        assert!(note(&o) < 0.05);
        assert_eq!(o.command("orbital", "fold"), Ok(Some(format!("{}: Not on the native build yet", LASERS[fold].title))));
        assert_eq!(o.laser, plasma);
        assert_eq!(o.command("orbital", "rod"), Ok(Some(format!("{} loaded", LASERS.iter().find(|l| l.key == "rod").unwrap().title))));
        // and if it were loaded all the same, the Designator says so and nothing fires
        o.laser = fold;
        fake::with(|w| {
            w.ran.clear();
            w.hit = Some(horizon_mod_sdk::world::Hit { block_x: 0, block_y: 64, block_z: 0, x: 0.5, y: 65.0, z: 0.5, block: "minecraft:stone".into() });
        });
        o.fire();
        assert!(o.strike.is_none());
        let ran = fake::with(|w| std::mem::take(&mut w.ran));
        assert!(ran.is_empty(), "{ran:?}");
        assert_eq!(o.overlay.said(), Some("NOT ON THE NATIVE BUILD YET"));
        UNAVAILABLE.with(|u| u.borrow_mut().clear());
        assert_eq!(unavailable("fold").is_none(), fork_build);
    }
    /// The join hint is the first line in each world joined, once a join, until the player runs `/orbital give` (or
    /// holds a Designator): then never again, the game restarted or not (`KNOWS` in storage).
    #[test]
    fn the_join_hint_shows_each_join_until_the_player_knows() {
        let mut o = Orbital::new(Orbital::parse(""));
        let player = Player { x: 0.5, y: 100.0, z: 0.5, yaw: 0.0, pitch: 0.0, health: 20.0, food: 20, dimension: "minecraft:overworld".into() };
        fake::with(|w| {
            *w = fake::Fake::default();
            w.keep_commands = true;
        });
        let hints = |o: &mut Orbital, clock: Option<u64>, ticks: u32| {
            for t in 0..ticks {
                fake::with(|w| {
                    w.player = clock.map(|_| player.clone());
                    w.clock = clock.map_or(0, |c| c + u64::from(t));
                });
                o.ticks += 1;
                if o.in_world() {
                    o.join_hint();
                }
            }
            fake::with(|w| std::mem::take(&mut w.ran)).iter().filter(|c| c.contains(HINT)).count()
        };
        assert_eq!(hints(&mut o, Some(1000), 10), 0, "not at once");
        assert_eq!(hints(&mut o, Some(1010), 50), 1, "a second into the world");
        assert_eq!(hints(&mut o, Some(1060), 60), 0, "once a join");
        assert_eq!(hints(&mut o, None, 5), 0);
        assert_eq!(hints(&mut o, Some(5000), 60), 1, "the next world joined");
        o.command("orbital", "give").unwrap();
        assert_eq!(hints(&mut o, None, 5) + hints(&mut o, Some(9000), 60), 0, "known: never again");
        // (a new start of the game reads it back from storage)
        let mut again = Orbital::new(Orbital::parse(""));
        assert_eq!(hints(&mut again, None, 5) + hints(&mut again, Some(20000), 60), 0);
        // (holding a Designator says they know as well)
        fake::with(|w| {
            w.stored.clear();
            w.holding = true;
        });
        let mut held = Orbital::new(Orbital::parse(""));
        assert_eq!(hints(&mut held, Some(30000), 120), 0, "holding one");
        fake::with(|w| w.holding = false);
        assert_eq!(hints(&mut held, None, 5) + hints(&mut held, Some(40000), 60), 0, "and after");
    }
    /// A stall is not another world: the frames stop, the world runs on and the clock jumps (forwards, or back by what the
    /// client had run ahead), the player where they were, and the strike goes on. Another world's jump has seconds of
    /// frames before it, or the player somewhere else, and ends it.
    #[test]
    fn a_stall_is_not_another_world() {
        let player = Player { x: 0.5, y: 100.0, z: 400.5, yaw: 180.0, pitch: 15.0, health: 20.0, food: 20, dimension: "minecraft:overworld".into() };
        let start = |o: &mut Orbital| {
            fake::with(|w| {
                *w = fake::Fake::default();
                w.hit = Some(Hit { block_x: 0, block_y: 64, block_z: 0, x: 0.5, y: 65.0, z: 0.5, block: "minecraft:grass_block".into() });
                w.player = Some(player.clone());
                w.clock = 5000;
            });
            assert!(o.in_world());
            o.fire();
            assert!(o.strike.is_some(), "no strike");
        };
        let tick = |o: &mut Orbital, clock: u64, z: f64| {
            fake::with(|w| {
                w.clock = clock;
                if let Some(p) = w.player.as_mut() {
                    p.z = z;
                }
            });
            o.in_world()
        };
        for jump in [5000 + 25 * 20, 5000 + 75 * 20, 5000 + 3600 * 20, 4929] {
            let mut o = Orbital::new(Orbital::parse("terrain=0\nlaser=nuke\n"));
            start(&mut o);
            o.count_frame(0.016);
            o.count_frame(70.0);
            assert!(tick(&mut o, jump, 400.5) && o.strike.is_some(), "a jump to {jump} ended it");
            assert!(tick(&mut o, jump + 1, 400.5) && o.strike.is_some());
        }
        // (the title screen's frames, then a world with a clock of its own, forwards or back)
        for jump in [9000, 1000] {
            let mut o = Orbital::new(Orbital::parse("terrain=0\nlaser=nuke\n"));
            start(&mut o);
            for _ in 0..120 {
                o.count_frame(0.016);
            }
            assert!(tick(&mut o, jump, 400.5));
            assert!(o.strike.is_none(), "a world at {jump} left it going");
        }
        // (no frames seen, but the player somewhere else)
        let mut o = Orbital::new(Orbital::parse("terrain=0\nlaser=nuke\n"));
        start(&mut o);
        assert!(tick(&mut o, 9000, 2400.5));
        assert!(o.strike.is_none());
        // (a jump within the same play is nothing; a tick with no player still ends it)
        let mut o = Orbital::new(Orbital::parse("terrain=0\nlaser=nuke\n"));
        start(&mut o);
        for _ in 0..120 {
            o.count_frame(0.016);
        }
        assert!(tick(&mut o, 5030, 400.5) && o.strike.is_some());
        fake::with(|w| w.player = None);
        assert!(!o.in_world());
        assert!(o.strike.is_none());
    }

    /// Leaving the world mid-strike ends it there (nothing of it goes on into the next world), and its forceloads are
    /// let go the next time that world is played, not in another one; a strike that runs its course leaves none kept.
    /// Single player's clock is put back by the server thread running behind, or thrown on by the client hanging: the
    /// world is the same, and the strike goes on. A clock far off is another world; a tick with no player has left.
    #[test]
    fn the_server_running_behind_does_not_end_a_strike() {
        let mut o = Orbital::new(Orbital::parse("terrain=0\nlaser=plasma\n"));
        let player = Player { x: 0.5, y: 100.0, z: 400.5, yaw: 180.0, pitch: 15.0, health: 20.0, food: 20, dimension: "minecraft:overworld".into() };
        let mut into = |clock: Option<u64>| {
            fake::with(|w| {
                w.player = clock.map(|_| player.clone());
                w.clock = clock.unwrap_or(0);
            });
            o.in_world();
            let on = o.strike.is_some();
            if !on {
                fake::with(|w| w.player = Some(player.clone()));
                o.fire();
            }
            on
        };
        fake::with(|w| {
            *w = fake::Fake::default();
            w.hit = Some(Hit { block_x: 0, block_y: 64, block_z: 0, x: 0.5, y: 65.0, z: 0.5, block: "minecraft:grass_block".into() });
        });
        into(Some(50_000));
        for clock in [50_100, 49_900, 49_970, 50_400, 50_401] {
            assert!(into(Some(clock)), "ended at clock {clock}");
        }
        assert!(!into(Some(60_000)), "another world");
        assert!(into(Some(60_001)));
        assert!(!into(None), "out of the world");
    }

    /// The light on the player's hand (`hand_frame`, `render.set-hand-tint`): left alone before a Supervolcano, dark under
    /// its sheet, near black in its wall of ash, lit up now and then by its lightning, and given back whole as it ends, is
    /// stopped or the player leaves the world.
    #[test]
    #[ignore = "the hand tint is off for now (HAND_TINT): it went far too dark in the game"]
    fn the_hand_goes_dark_under_the_supervolcano_and_comes_back() {
        let mut o = Orbital::new(Orbital::parse("terrain=0\nlaser=supervolcano\n"));
        let player = Player { x: 0.5, y: 70.0, z: 0.5, yaw: 180.0, pitch: 0.0, health: 20.0, food: 20, dimension: "minecraft:overworld".into() };
        fake::with(|w| {
            *w = fake::Fake::default();
            w.hit = Some(Hit { block_x: 0, block_y: 64, block_z: -1000, x: 0.5, y: 65.0, z: -999.5, block: "minecraft:grass_block".into() });
            w.player = Some(player.clone());
            w.clock = 5000;
        });
        let tint = || fake::with(|w| w.hand_tint);
        let lum = |c: [f32; 3]| 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
        for _ in 0..10 {
            o.hand_frame(0.016);
        }
        assert_eq!(tint(), None, "left alone before a strike");
        o.fire();
        assert!(o.strike.is_some());
        let (mut sheet, mut wall, mut jump, mut last) = (1.0f32, 1.0f32, 1.0f32, 1.0f32);
        while let Some(t) = o.strike.as_ref().map(|s| s.ticks as f32 * 0.05) {
            fake::with(|w| w.clock += 1);
            meter::reset();
            o.tick_strike();
            for _ in 0..3 {
                o.hand_frame(0.0167);
                let l = tint().map_or(1.0, lum);
                if (44.0..50.0).contains(&t) {
                    sheet = sheet.min(l);
                }
                if (60.0..75.0).contains(&t) {
                    wall = wall.min(l);
                }
                if (26.0..75.0).contains(&t) {
                    jump = jump.max(l / last.max(1.0e-4));
                }
                last = l;
            }
        }
        assert!(sheet < 0.12, "dark under the sheet: {sheet}");
        assert!(wall < 0.4 * sheet, "near black in the wall: {wall} (under the sheet {sheet})");
        assert!(jump > 1.15, "lit up by the lightning: {jump}");
        assert_eq!(tint(), Some([1.0; 3]), "given back as it ends");
        // (stopped part way: given back)
        o.fire();
        for _ in 0..900 {
            fake::with(|w| w.clock += 1);
            meter::reset();
            o.tick_strike();
            o.hand_frame(0.05);
        }
        assert!(tint().is_some_and(|c| lum(c) < 0.2), "dark by 45 s: {:?}", tint());
        o.stop_strike();
        assert_eq!(tint(), Some([1.0; 3]), "given back when stopped");
        let sent = fake::with(|w| w.hand_tints);
        o.hand_frame(0.016);
        assert_eq!(fake::with(|w| w.hand_tints), sent, "and not sent again");
        // (left the world part way: given back)
        o.fire();
        for _ in 0..900 {
            fake::with(|w| w.clock += 1);
            meter::reset();
            o.tick_strike();
            o.hand_frame(0.05);
        }
        assert!(tint().is_some_and(|c| lum(c) < 0.2), "dark again: {:?}", tint());
        o.left_world();
        assert_eq!(tint(), Some([1.0; 3]), "given back on leaving the world");
    }
    #[test]
    fn leaving_mid_strike_ends_it_and_lets_its_forceloads_go_later() {
        let mut o = Orbital::new(Orbital::parse("terrain=1\nlaser=nuke\n"));
        let player = Player { x: 0.5, y: 100.0, z: 400.5, yaw: 180.0, pitch: 15.0, health: 20.0, food: 20, dimension: "minecraft:overworld".into() };
        let into = |o: &mut Orbital, clock: Option<u64>| {
            fake::with(|w| {
                w.player = clock.map(|_| player.clone());
                w.clock = clock.unwrap_or(0);
            });
            o.in_world()
        };
        fake::with(|w| {
            *w = fake::Fake::default();
            w.hit = Some(Hit { block_x: 0, block_y: 64, block_z: 0, x: 0.5, y: 65.0, z: 0.5, block: "minecraft:grass_block".into() });
            w.keep_commands = true;
        });
        assert!(into(&mut o, Some(5000)));
        o.fire();
        assert!(o.strike.is_some() && o.owes);
        for t in 1..100 {
            assert!(into(&mut o, Some(5000 + t)));
            o.tick_strike();
        }
        assert!(o.strike.is_some() && fake::with(|w| w.stored.contains_key(FORCELOADS)));
        // (out to the title screen: the strike and all it had waiting are gone, its forceloads kept to let go)
        assert!(!into(&mut o, None));
        assert!(o.strike.is_none() && o.edits.is_empty() && o.carving.is_empty() && o.spare.is_empty() && o.cleanup.is_empty());
        assert!(fake::with(|w| w.stored.contains_key(FORCELOADS)));
        // (another world: they stay kept)
        fake::with(|w| w.ran.clear());
        for t in 0..60 {
            assert!(into(&mut o, Some(90_000 + t)));
            o.release_held();
        }
        assert!(fake::with(|w| w.stored.contains_key(FORCELOADS) && !w.ran.iter().any(|c| c.contains("forceload"))));
        // (that world again, where it was left: let go, in its dimension)
        assert!(!into(&mut o, None));
        for t in 0..60 {
            assert!(into(&mut o, Some(5099 + t)));
            o.release_held();
        }
        let ran = fake::with(|w| std::mem::take(&mut w.ran));
        assert!(!ran.is_empty() && ran.iter().all(|c| c.starts_with("execute in minecraft:overworld run forceload remove ")), "{ran:?}");
        assert!(!fake::with(|w| w.stored.contains_key(FORCELOADS)));
        // (a strike played through: nothing kept once it is done)
        o.laser = LASERS.iter().position(|l| l.key == "plasma").unwrap_or(0);
        o.terrain = false;
        o.fire();
        let mut t = 6000;
        while o.strike.is_some() || !o.spare.is_empty() || !o.carving.is_empty() {
            t += 1;
            assert!(into(&mut o, Some(t)) && t < 20_000);
            o.tick_strike();
            o.paid();
        }
        assert!(!o.owes && !fake::with(|w| w.stored.contains_key(FORCELOADS)));
    }
    #[test]
    fn the_follow_camera_orbits_and_puts_the_player_back() {
        let kept = Orbital::parse("knockback=off\nfollow=on\nfollowdistance=90\n");
        assert!(!kept.knock && kept.follow && kept.follow_distance == 90.0);
        let plain = Orbital::parse("followdistance=nonsense");
        assert_eq!(Orbital::parse("seed=412").seed_lock, Some(412));
        let o = Orbital::new(Orbital::parse("impactframes=cinematic"));
        assert!(o.impact && o.impact_style == 2 && o.flags_of(11) == 12.0);
        let o = Orbital::new(Orbital::parse("impactframes=off"));
        assert!(!o.impact && o.impact_style == 1 && o.flags_of(11) == 2.0);
        assert_eq!(Orbital::parse("impactframes=on").impact_style, 1);
        assert_eq!(Orbital::parse("seed=random").seed_lock, None);
        assert_eq!(Orbital::parse("seed=5000").seed_lock, None);
        assert!(plain.knock && !plain.follow && plain.follow_distance == follow::DISTANCE);
        let nuke = LASERS.iter().position(|l| l.key == "nuke").expect("the nuke");
        for on in [true, false] {
            let mut s = Soak::new(3);
            s.o.follow = on;
            s.o.knock = true;
            fake::with(|w| w.keep_commands = true);
            s.fire(nuke, (1000, -2000));
            let mut ticks = 0;
            while s.o.strike.is_some() && ticks < 1000 {
                s.step("follow");
                s.o.follow_tick();
                ticks += 1;
            }
            let (ran, pushes) = fake::with(|w| (std::mem::take(&mut w.ran), w.pushes));
            assert!(!ran.iter().any(|c| c.contains("gamemode")));
            let tps: Vec<&String> = ran.iter().filter(|c| c.starts_with("tp @s")).collect();
            if on {
                assert!(pushes > 20 * 20, "{pushes} kicks");
                assert_eq!(tps.len(), 1, "{tps:?}");
                assert!(tps[0].ends_with(" ~ ~"));
                assert!(s.o.following.is_none());
            } else {
                assert!(tps.is_empty());
            }
        }
    }

    /// A Supercell called in on land far off, none of it loaded as it fires (the player 800 blocks away): its bolts'
    /// pits, its funnels' tracks and its fire sweeps go in as edits whatever has loaded (the game leaves out what has
    /// not), no tick overworks, and it ends on time; stopped part way, its fires are still put out.
    #[test]
    fn a_supercell_on_far_unloaded_land_stays_light() {
        let sc = LASERS.iter().position(|l| l.key == "supercell").expect("the supercell");
        for slow in [4, 0] {
            let mut s = Soak::new(5);
            s.loaded = Loaded { me: (1800, -2000), view: 8, forced: Default::default(), slow, now: 0 };
            s.fire(sc, (1000, -2000));
            let mut ticks = 0;
            while s.o.strike.is_some() {
                s.step("far");
                ticks += 1;
                assert!(ticks < 1400, "it never ended");
            }
            let edits = fake::with(|w| w.edits);
            eprintln!("chunks x{slow}: worst tick {:.2}M ({}), {edits} edits, {ticks} ticks", s.worst.0 as f64 / 1e6, s.worst.1);
            assert!(s.worst.0 <= CAP, "a tick of {:.2}M: {}", s.worst.0 as f64 / 1e6, s.worst.1);
            assert!(edits > 50, "the pits went in ({edits} edits)");
        }
        // (stopped in the storm: nothing of it left waiting, its fires left burning)
        let mut s = Soak::new(6);
        s.fire(sc, (0, 0));
        for _ in 0..400 {
            s.step("stop");
        }
        s.stop();
        for _ in 0..200 {
            s.step("after");
        }
        assert!(s.o.cleanup.is_empty() && s.o.edits.is_empty());
        assert!(s.worst.0 <= CAP, "a tick of {:.2}M: {}", s.worst.0 as f64 / 1e6, s.worst.1);
    }

    /// A Tsunami called in on land far off, none of it loaded as it fires (the player 800 blocks away): it waits for the
    /// land cheaply, its edits go in as it loads (or are left out where it never does), no tick overworks, it ends on time;
    /// and one close by carries the player along (carry-player and pushes of the surge) with the knockback on, never with
    /// it off.
    #[test]
    fn a_tsunami_on_far_unloaded_land_stays_light() {
        let ts = LASERS.iter().position(|l| l.key == "tsunami").expect("the tsunami");
        for slow in [4, 0] {
            let mut s = Soak::new(5);
            s.loaded = Loaded { me: (1800, -2000), view: 8, forced: Default::default(), slow, now: 0 };
            s.fire(ts, (1000, -2000));
            let mut ticks = 0;
            while s.o.strike.is_some() {
                s.step("far");
                ticks += 1;
                assert!(ticks < 1400, "it never ended");
            }
            let edits = fake::with(|w| w.edits);
            eprintln!("chunks x{slow}: worst tick {:.2}M ({}), {edits} edits, {ticks} ticks", s.worst.0 as f64 / 1e6, s.worst.1);
            assert!(s.worst.0 <= CAP, "a tick of {:.2}M: {}", s.worst.0 as f64 / 1e6, s.worst.1);
            if slow > 0 {
                assert!(edits > 50, "the land swept as it loaded ({edits} edits)");
            }
        }
        for knock in [true, false] {
            let mut s = Soak::new(7);
            s.o.knock = knock;
            fake::with(|w| w.pushes = 0);
            s.fire(ts, (0, 0));
            // (the player 100 blocks off the target, where the water reaches them by 12 s)
            fake::with(|w| {
                if let Some(p) = w.player.as_mut() {
                    p.x = 0.5;
                    p.z = 100.5;
                }
            });
            for _ in 0..(40 * 20) {
                s.step("surge");
                s.o.surge_tick();
            }
            let carries = fake::with(|w| w.pushes);
            assert_eq!(carries > 100, knock, "{carries} carries with the knockback {knock}");
        }
    }

    /// A Hurricane called in on land far off, none of it loaded as it fires (the player 800 blocks away): it waits for
    /// the land cheaply, its edits go in as it loads (or are left out where it never does), no tick overworks, and it
    /// ends on time; and one close by carries the player off (pushes) with the knockback on, never with it off.
    #[test]
    fn a_hurricane_on_far_unloaded_land_stays_light() {
        let hu = LASERS.iter().position(|l| l.key == "hurricane").expect("the hurricane");
        for slow in [4, 0] {
            let mut s = Soak::new(5);
            s.loaded = Loaded { me: (1800, -2000), view: 8, forced: Default::default(), slow, now: 0 };
            s.fire(hu, (1000, -2000));
            let mut ticks = 0;
            while s.o.strike.is_some() {
                s.step("far");
                ticks += 1;
                assert!(ticks < 1400, "it never ended");
            }
            let edits = fake::with(|w| w.edits);
            eprintln!("chunks x{slow}: worst tick {:.2}M ({}), {edits} edits, {ticks} ticks", s.worst.0 as f64 / 1e6, s.worst.1);
            assert!(s.worst.0 <= CAP, "a tick of {:.2}M: {}", s.worst.0 as f64 / 1e6, s.worst.1);
            if slow > 0 {
                assert!(edits > 50, "the land torn up as it loaded ({edits} edits)");
            }
        }
        for knock in [true, false] {
            let mut s = Soak::new(7);
            s.o.knock = knock;
            fake::with(|w| w.pushes = 0);
            s.fire(hu, (0, 0));
            // (the player 110 blocks off the eye, where the wind reaches by 27 s)
            fake::with(|w| {
                if let Some(p) = w.player.as_mut() {
                    p.x = 110.5;
                    p.z = 0.5;
                }
            });
            for _ in 0..(40 * 20) {
                s.step("carry");
                s.o.carry_tick();
            }
            let pushes = fake::with(|w| w.pushes);
            assert_eq!(pushes > 100, knock, "{pushes} pushes with the knockback {knock}");
        }
    }

    /// The Sky Breaks called in on land far off (the player 800 blocks away, the panes' sites force-loaded as it fires and
    /// coming slowly, or never): no tick overworks, the panes whose land came are laid (thousands of edits) and said so,
    /// those whose land never came stay drawn and are said so; and close by, on land that is there, every pane is laid.
    #[test]
    fn a_sky_breaks_on_far_unloaded_land_stays_light() {
        let sb = LASERS.iter().position(|l| l.key == "skybreak").expect("the sky breaks");
        for (slow, me) in [(4, (1800, -2000)), (20, (1800, -2000)), (0, (1800, -2000)), (1, (1000, -1700))] {
            let mut s = Soak::new(11);
            s.loaded = Loaded { me, view: 8, forced: Default::default(), slow, now: 0 };
            fake::with(|w| w.logs.clear());
            s.fire(sb, (1000, -2000));
            let mut ticks = 0;
            while s.o.strike.is_some() {
                s.step("far");
                ticks += 1;
                assert!(ticks < 1200, "it never ended");
            }
            let (edits, logs) = fake::with(|w| (w.edits, w.logs.clone()));
            let laid = logs.iter().filter(|l| l.contains("in the world")).count();
            let drawn = logs.iter().filter(|l| l.contains("stays drawn")).count();
            eprintln!("chunks x{slow}: worst tick {:.2}M ({}), {edits} edits, {laid} panes laid, {drawn} left drawn, {ticks} ticks", s.worst.0 as f64 / 1e6, s.worst.1);
            for l in logs.iter().filter(|l| l.contains("skybreak") || l.contains("strike")) { eprintln!("  {l}"); }
            assert!(s.worst.0 <= CAP, "a tick of {:.2}M: {}", s.worst.0 as f64 / 1e6, s.worst.1);
            if slow == 0 {
                assert!(laid == 0 && drawn > 0, "the land never loaded: {laid} laid, {drawn} drawn");
            } else if slow <= 4 {
                assert!(edits > 500 && laid > 0, "no pane went in ({edits} edits, {laid} laid)");
            }
            assert!(laid + drawn > 0, "nothing said of the panes");
            if slow == 1 {
                assert_eq!(drawn, 0, "on land that is there every pane is laid: {logs:?}");
            }
        }
    }

    #[test]
    fn no_tick_overworks_through_fire_stop_and_refire() {
        let (worst, at) = soak(40, 1, 0.02);
        eprintln!("worst tick: {:.2}M ({at})", worst as f64 / 1e6);
        assert!(worst <= CAP, "a tick of {:.2}M: {at}", worst as f64 / 1e6);
    }

    #[test]
    fn hundreds_of_edits_of_dressing_too_late_are_dropped_a_few_a_tick() {
        // ([World Eater, land] int R11L: 433 dropped in one tick were half its fuel)
        let mut o = Orbital::new(Orbital::parse(""));
        for _ in 0..500 {
            let mut b = strike::Blocks::default();
            b.shed = true;
            b.runs = (0..300).map(|i| horizon_mod_sdk::world::BlockRun { x: i, z: 0, y: 0, height: 1, surface: None, block: 0, only: None }).collect();
            o.edits.push_back((1, 0, Box::new(b)));
        }
        o.edit_ticks = 100;
        meter::reset();
        o.edit();
        assert_eq!(o.edits.len(), 500 - SHED_PER_TICK, "dropped this tick");
        assert!(meter::spent() < 2_000_000, "{}", meter::spent());
        let mut ticks = 1;
        while !o.edits.is_empty() {
            meter::reset();
            o.edit();
            ticks += 1;
            assert!(ticks < 20);
        }
    }

    /// `/orbital worldeater` still loads the World Eater; `/orbital worldeater hunt|scripted` picks its take, kept.
    #[test]
    fn the_world_eaters_take_is_a_setting_and_its_key_still_loads_it() {
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        assert!(!o.we_scripted, "the hunt by default");
        let we = LASERS.iter().position(|l| l.key == "worldeater").expect("the World Eater");
        assert_eq!(o.command("orbital", "worldeater"), Ok(Some(format!("{} loaded", LASERS[we].title))));
        assert_eq!(o.laser, we);
        assert!(o.command("orbital", "worldeater scripted").is_ok());
        assert!(o.we_scripted && Orbital::load().we_scripted, "kept");
        assert!(o.command("orbital", "worldeater hunt").is_ok());
        assert!(!o.we_scripted && !Orbital::load().we_scripted);
        assert_eq!(strike::we_length(strike::WE_OPT_SCRIPTED), 46.0);
        assert_eq!(strike::we_length(0), LASERS[we].length);
    }

    /// `ORBITAL_SOAK=N cargo test --release thousands_of_strikes -- --ignored --nocapture`: N sequences (default 2000),
    /// and no tick more than 3 ms past what its counted work explains (the Nuke's old scan over every column not loaded
    /// for each job, uncounted, took 5 ms over: in the game 50M fuel, the mod stopped).
    #[test]
    #[ignore]
    fn thousands_of_strikes() {
        let n = std::env::var("ORBITAL_SOAK").ok().and_then(|v| v.parse().ok()).unwrap_or(2000);
        let (worst, at) = soak(n, 7, 0.003);
        eprintln!("{n} sequences, worst tick: {:.2}M ({at})", worst as f64 / 1e6);
        assert!(worst <= CAP, "a tick of {:.2}M: {at}", worst as f64 / 1e6);
    }

    #[test]
    fn an_artificially_heavy_stage_slows_the_strike_and_never_overworks_a_tick() {
        // a plan of stages each far more work than a tick should do (counted as such), with edits due beside them:
        // the stages wait a tick each, the edits and commands wait while the tick is full, and all of it goes in
        fake::with(|w| *w = fake::Fake::default());
        let mut o = Orbital::new(Orbital::parse(""));
        let heavy = |k: u32| -> strike::Stage {
            Box::new(move || {
                meter::spend(meter::SOFT - 1);
                (0..400).map(|i| (0.05 * f32::from(k as u16), Act::Cmd(format!("setblock {i} {k} 0 minecraft:stone")))).collect()
            })
        };
        let mut plan: Vec<(f32, Act)> = (0..60).map(|k| (0.05, Act::Later(heavy(k)))).collect();
        plan.extend((0..3000).map(|i| (0.05, Act::Cmd(format!("setblock {i} 1 1 minecraft:stone")))));
        o.strike = Some(Strike { plan, next: 0, more: Default::default(), given: 0, ticks: 0, length: 1000.0, params: [0.0; 16], level: None, waiting: Default::default(), urgent: Default::default(), data: Vec::new(), data_sent: true, skipped: 0.0, wait: 0, sounds: Default::default(), key: "", sprites: 0, hand: None, hand_t: 0.0 });
        let mut worst = 0;
        let mut ticks = 0;
        while o.strike.as_ref().is_some_and(|s| s.next < s.plan.len() || !s.more.is_empty() || !s.waiting.is_empty()) || !o.carving.is_empty() {
            meter::reset();
            o.tick_strike();
            worst = worst.max(meter::spent());
            ticks += 1;
            assert!(ticks < 2000, "it never finished");
        }
        let ran = fake::with(|w| w.commands);
        assert_eq!(ran, 60 * 400 + 3000, "every command ran");
        assert!(ticks > 60, "a stage a tick at most: {ticks}");
        assert!(worst <= meter::HARD + 2 * meter::SOFT, "a tick of {:.2}M", worst as f64 / 1e6);
    }

    /// No pass is given to the game as it starts: the loaded laser's only a few seconds into play, and while the game
    /// builds one the storage says which. Should the game stop there (Apple's Metal compiler has, on the Downfall's and
    /// the Nuke's), the next start loads the Plasma instead of crashing again, and says so once in a world.
    #[test]
    fn a_pass_the_game_cannot_build_never_stops_every_start() {
        fake::with(|w| *w = fake::Fake::default());
        let nuke = LASERS.iter().position(|l| l.key == "nuke").expect("the nuke");
        let mut o = Orbital::new(Orbital::parse("laser=nuke"));
        for _ in 0..30 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        assert_eq!(o.compiled, None, "a pass handed over before any play");
        o.ticks = WARM_AFTER;
        Mod::frame(&mut o, 1.0 / 60.0);
        assert_eq!(o.compiled, Some(pass_of(LASERS[nuke])));
        let noted = fake::with(|w| w.stored.get(BUILDING).cloned());
        assert_eq!(noted.as_deref(), Some(b"6".as_slice()), "the pass being built not noted");
        for _ in 0..4 {
            Mod::frame(&mut o, 1.0 / 60.0);
        }
        assert!(fake::with(|w| !w.stored.contains_key(BUILDING)), "the note outlived the build");
        // (the next frames: nothing handed over again; a strike of the same laser needs nothing new built)
        assert!(o.building.is_none() && !o.warming);
        // the game stopped while it built the Nuke's: the next start loads the Plasma, and says why once
        fake::with(|w| w.stored.insert(BUILDING.into(), b"6".to_vec()));
        let mut settings = Orbital::parse("laser=nuke");
        assert_eq!(Orbital::recover(&mut settings), Some(nuke));
        assert_eq!(settings.laser, 0);
        assert!(fake::with(|w| !w.stored.contains_key(BUILDING)));
        // another laser's pass (one loaded and dropped): the loaded laser stays
        fake::with(|w| w.stored.insert(BUILDING.into(), b"1".to_vec()));
        let mut settings = Orbital::parse("laser=payload");
        assert_eq!(Orbital::recover(&mut settings), None);
        assert_eq!(LASERS[settings.laser].key, "payload");
        let mut settings = Orbital::parse("laser=nuke");
        assert_eq!(Orbital::recover(&mut settings), None, "nothing noted, nothing changed");
        assert_eq!(settings.laser, nuke);
    }
}
