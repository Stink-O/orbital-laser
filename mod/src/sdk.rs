//! The game's mod interfaces the strike's playback calls: the SDK's own in the mod, and in the tests (which run
//! natively, where the SDK's calls into the game don't exist) a stand-in world that records what is asked of it and
//! answers the reads when a test says (`fake`), so the tests can play strikes through lib.rs's own playback.
#[cfg(not(test))]
pub use horizon_mod_sdk::{atlas, chat, game, log, render, storage, ui};
/// The scroll wheel's notches on the mod's screen since the last call (`input.poll-scroll`).
#[cfg(not(test))]
pub fn poll_scroll() -> f32 {
    horizon_mod_sdk::input::poll_scroll()
}
#[cfg(test)]
pub fn poll_scroll() -> f32 {
    fake::with(|w| std::mem::take(&mut w.scroll))
}
/// The mod's own keybinds pressed on its open screen since the last call, by name, whatever the player bound them to
/// (`input.poll-screen-keys`; a held key's repeats are left out by the game).
#[cfg(not(test))]
pub fn poll_screen_keys() -> Vec<String> {
    horizon_mod_sdk::input::poll_screen_keys()
}
#[cfg(test)]
pub fn poll_screen_keys() -> Vec<String> {
    fake::with(|w| std::mem::take(&mut w.screen_keys))
}
/// The game's world calls, counted for `/orbital perf` (`perf.rs`) on the way.
#[cfg(not(test))]
pub mod world {
    pub use horizon_mod_sdk::world::*;
    pub fn run_commands(commands: &[String]) {
        crate::perf::commands(commands);
        horizon_mod_sdk::world::run_commands(commands)
    }
    pub fn edit_blocks(edit: &BlockEdit) {
        crate::perf::edit(&edit.runs);
        horizon_mod_sdk::world::edit_blocks(edit)
    }
    pub fn read_columns(tag: u32, columns: &[(i32, i32)], heightmap: Heightmap, below: u32, above: u32) {
        crate::perf::read(columns.len());
        horizon_mod_sdk::world::read_columns(tag, columns, heightmap, below, above)
    }
    pub fn read_column_states(tag: u32, columns: &[(i32, i32)], heightmap: Heightmap, below: u32, above: u32, states: &[String]) {
        crate::perf::read(columns.len());
        horizon_mod_sdk::world::read_column_states(tag, columns, heightmap, below, above, states)
    }
    pub fn surface_height(tag: u32, columns: &[(i32, i32)], heightmap: Heightmap) {
        crate::perf::survey();
        horizon_mod_sdk::world::surface_height(tag, columns, heightmap)
    }
}
#[cfg(test)]
pub use fake::{atlas, chat, game, log, render, storage, ui, world};

#[cfg(test)]
pub mod fake {
    use std::cell::RefCell;

    /// What the playback asked of the world, and what it will be told.
    #[derive(Default)]
    pub struct Fake {
        pub hit: Option<horizon_mod_sdk::world::Hit>,
        pub player: Option<horizon_mod_sdk::game::Player>,
        pub clock: u64,
        /// The reads asked and not yet answered: (tag, columns, below, above), and the surveys: (tag, columns).
        pub reads: Vec<(u32, Vec<(i32, i32)>, u32, u32)>,
        pub surveys: Vec<(u32, Vec<(i32, i32)>)>,
        /// The answers the next polls hand over.
        pub columns: Vec<horizon_mod_sdk::world::ColumnBlocks>,
        pub heights: Vec<horizon_mod_sdk::world::SurfaceHeights>,
        /// Edits made (and their runs), commands run.
        pub edits: u64,
        pub runs: u64,
        /// The chunks edits went into and the tick of the last, while a test asks for them (`keep_chunks`).
        pub keep_chunks: bool,
        pub tick: u64,
        pub chunks: std::collections::HashMap<(i32, i32), u64>,
        pub commands: u64,
        /// The forceload commands run (the stress test loads the chunks they name a while later).
        pub forceloads: Vec<String>,
        /// Every command run, while a test asks for them (`keep_commands`).
        pub keep_commands: bool,
        pub ran: Vec<String>,
        /// The kicks given the player (`push-player`).
        pub pushes: u64,
        pub logs: Vec<String>,
        /// The sounds played, by their event (`world.play-sound`).
        pub sounds: Vec<String>,
        /// Whether the player holds the Designator (`holding_designator` in lib.rs).
        pub holding: bool,
        /// The mod's storage (`storage`), key to value.
        pub stored: std::collections::HashMap<String, Vec<u8>>,
        /// The hand's tint last set (`render.set-hand-tint`; none: never), and how many times it was.
        pub hand_tint: Option<[f32; 3]>,
        pub hand_tints: u64,
        /// The view's offset last set (`render.set-view-offset`), and the shifts asked (`world.shift-player`).
        pub view_offset: [f64; 3],
        pub shifts: Vec<[f64; 3]>,
        /// The warp's data last set (`render.set-warp-data`) and how many times; its copies and their radius last asked
        /// while it was on (`render.warp-on`).
        pub warp_data: Vec<f32>,
        pub warp_datas: u64,
        pub warp_copies: (u32, f32),
        /// The GUI's size and scale `ui.metrics` answers (`gui`, none: 640 x 360 at 4), the cursor, the scroll wheel's
        /// notches waiting, and what the screen and the overlay were last given (none: closed or removed).
        pub gui: Option<(f32, f32, f32)>,
        pub cursor: Option<(f32, f32)>,
        pub scroll: f32,
        pub painted: Option<Vec<horizon_mod_sdk::ui::Shape>>,
        pub overlay: Vec<horizon_mod_sdk::ui::Shape>,
        pub backdrop: (f32, f32),
        pub paints: u64,
        /// What `ui.linger` was last given (a closed screen's leaving over the game: its shapes, blur and dim; none:
        /// removed, or the screen opened again), every blur and dim it was given since a test last cleared them, and
        /// the mod's keys pressed on its open screen and not yet polled (`input.poll-screen-keys`).
        pub linger: Option<(Vec<horizon_mod_sdk::ui::Shape>, f32, f32)>,
        pub lingered: Vec<(f32, f32)>,
        pub screen_keys: Vec<String>,
        /// How many times `ui.text-width` was asked.
        pub widths_asked: u64,
        /// Whether the mod's screen is open as the game's mod runtime holds it (`paint` opens it, `close` and the game
        /// closing it, `game_closes_screen`, shut it), and whether the game shows another screen over it without telling
        /// the mod (the death screen: `game_covers_screen`). The cursor is answered only while it is open and shown,
        /// as the game answers it.
        pub screen: bool,
        pub covered: bool,
        /// The post pass handed to the game (its source's hash; 0: none yet), the frame it was first handed on, the
        /// passes built so far, how many frames a pass new to the game takes to build (0: built by the next frame),
        /// how many different passes were handed over, and the frames so far (lib.rs's `frame` counts them):
        /// `render::post_ready` answers from these, as the game's build thread would.
        pub post: u64,
        pub post_at: u64,
        pub built: std::collections::HashSet<u64>,
        pub build_frames: u64,
        pub handed: u64,
        pub frames: u64,
        /// Whether a pass is set now (given and not cleared), and whether the world warp is on.
        pub post_set: bool,
        pub warp_is_on: bool,
        /// What `render.distances` answers: the render distance and the far terrain's, in chunks (none: 32 and 1024,
        /// settings no laser falls short with), and how many times it was asked.
        pub view: Option<(u32, u32)>,
        pub views_asked: u64,
    }
    /// The game closing the mod's screen itself (Escape on it, or another screen taking its place): its backdrop gone,
    /// the cursor no longer answered.
    pub fn game_closes_screen() {
        with(|w| {
            w.screen = false;
            w.painted = None;
            w.backdrop = (0.0, 0.0);
            w.screen_keys.clear();
        });
    }
    /// One of the mod's keys pressed on its open screen (the game hands it over only while the screen is open and
    /// shown).
    pub fn key_on_screen(name: &str) {
        with(|w| {
            if w.screen && !w.covered {
                w.screen_keys.push(name.to_string());
            }
        });
    }
    /// The game showing another screen in place of the mod's without closing it (the player dying).
    pub fn game_covers_screen() {
        with(|w| w.covered = true);
    }
    thread_local! {
        pub static FAKE: RefCell<Fake> = RefCell::new(Fake::default());
    }
    pub fn with<R>(f: impl FnOnce(&mut Fake) -> R) -> R {
        FAKE.with(|w| f(&mut w.borrow_mut()))
    }

    pub mod game {
        pub use horizon_mod_sdk::game::*;
        pub fn get_player() -> Option<Player> {
            super::with(|w| w.player.clone())
        }
        pub fn get_clock() -> Option<Clock> {
            super::with(|w| Some(Clock { game_time: w.clock, day_time: 6000 }))
        }
        pub fn player_flying() -> bool {
            false
        }
    }
    pub mod chat {
        /// A line only the player sees: kept as `chat <text>` among the commands run (`ran`), while a test asks.
        pub fn show(text: &str) {
            super::with(|w| {
                if w.keep_commands {
                    w.ran.push(format!("chat {text}"));
                }
            });
        }
    }
    pub mod log {
        pub use horizon_mod_sdk::log::*;
        pub fn write(_level: Level, message: &str) {
            super::with(|w| w.logs.push(message.to_string()));
        }
    }
    pub mod storage {
        pub fn get(key: &str) -> Option<Vec<u8>> {
            super::with(|w| w.stored.get(key).cloned())
        }
        pub fn set(key: &str, value: &[u8]) -> Result<(), String> {
            super::with(|w| w.stored.insert(key.to_string(), value.to_vec()));
            Ok(())
        }
        pub fn delete(key: &str) {
            super::with(|w| w.stored.remove(key));
        }
    }
    /// The screen: what it is given is kept (`painted`, `overlay`); a label's width is 6 GUI pixels a character at
    /// size 1, its size snapped to whole screen pixels as the game snaps it.
    pub mod ui {
        pub use horizon_mod_sdk::ui::*;
        pub fn metrics() -> GuiMetrics {
            super::with(|w| {
                let (width, height, scale) = w.gui.unwrap_or((640.0, 360.0, 4.0));
                GuiMetrics { width, height, scale }
            })
        }
        pub fn text_width(text: &str, size: f32) -> f32 {
            super::with(|w| w.widths_asked += 1);
            let scale = metrics().scale;
            let snapped = (size * scale).round().max(1.0) / scale;
            6.0 * snapped * text.chars().count() as f32
        }
        pub fn paint(shapes: &[Shape]) {
            super::with(|w| {
                // (the screen opening drops what lingered of its last leaving, as the game does)
                if !w.screen {
                    w.linger = None;
                }
                w.screen = true;
                w.painted = Some(shapes.to_vec());
                w.paints += 1;
            });
        }
        /// A closed screen's leaving over the game: kept as given, removed by an empty one with no blur and no dim.
        pub fn linger(shapes: &[Shape], blur: f32, dim: f32) {
            super::with(|w| {
                w.lingered.push((blur, dim));
                w.linger = (!shapes.is_empty() || blur > 0.0 || dim > 0.0).then(|| (shapes.to_vec(), blur, dim));
            });
        }
        pub fn overlay(shapes: &[Shape]) {
            super::with(|w| w.overlay = shapes.to_vec());
        }
        pub fn backdrop(blur: f32, dim: f32) {
            super::with(|w| w.backdrop = (blur, dim));
        }
        pub fn close() {
            super::with(|w| {
                w.painted = None;
                w.screen = false;
                w.covered = false;
                w.backdrop = (0.0, 0.0);
                w.screen_keys.clear();
            });
        }
        pub fn cursor() -> Option<Point> {
            super::with(|w| if w.screen && !w.covered { w.cursor.map(|(x, y)| Point { x, y }) } else { None })
        }
    }
    pub mod render {
        #[allow(unused_imports)]
        pub use horizon_mod_sdk::render::*;
        pub fn set_post(wgsl: &str) {
            use std::hash::{Hash, Hasher};
            let mut h = std::collections::hash_map::DefaultHasher::new();
            wgsl.hash(&mut h);
            let v = h.finish() | 1;
            super::with(|w| {
                w.post_set = true;
                if w.post != v {
                    w.post = v;
                    w.post_at = w.frames;
                    w.handed += 1;
                }
            });
        }
        /// Whether the pass last handed over is built: `build_frames` frames after it was first handed over, and from
        /// then on (the game keeps what it built).
        pub fn post_ready() -> bool {
            super::with(|w| {
                if w.post == 0 {
                    return false;
                }
                if !w.built.contains(&w.post) && w.frames > w.post_at + w.build_frames {
                    w.built.insert(w.post);
                }
                w.built.contains(&w.post)
            })
        }
        pub fn warp_ready() -> bool {
            true
        }
        pub fn distances() -> ViewDistances {
            super::with(|w| {
                w.views_asked += 1;
                let (render, far) = w.view.unwrap_or((32, 1024));
                ViewDistances { render, far }
            })
        }
        pub fn set_params(_params: &[f32]) {}
        pub fn set_warp(_wgsl: &str) {}
        pub fn warp_on(on: bool, _x: f64, _y: f64, _z: f64, copies: u32, radius: f32) {
            super::with(|w| w.warp_is_on = on);
            if on {
                super::with(|w| w.warp_copies = (copies, radius));
            }
        }
        pub fn set_warp_data(data: &[f32]) {
            super::with(|w| {
                w.warp_datas += 1;
                w.warp_data = data.to_vec();
            });
        }
        pub fn hold_world(_on: bool) {}
        pub fn hold_world_within(_areas: &[(f64, f64, f64)]) {}
        pub fn clear_post() {
            super::with(|w| w.post_set = false);
        }
        pub fn set_history(_on: bool) {}
        pub fn set_data(_words: &[u32]) {}
        pub fn shake(_strength: f32, _seconds: f32) {}
        pub fn set_view_offset(x: f64, y: f64, z: f64) {
            super::with(|w| w.view_offset = [x, y, z]);
        }
        pub fn set_hand_tint(r: f32, g: f32, b: f32) {
            super::with(|w| {
                w.hand_tints += 1;
                w.hand_tint = Some([r, g, b]);
            });
        }
    }
    /// The block sprites, as tools/hu_atlas.py describes them from the player's prepared resources (`HU_ATLAS_JSON`:
    /// for each block its sides' faces), so the tests and the preview's table use real layers; none without it.
    pub mod atlas {
        pub use horizon_mod_sdk::atlas::*;
        use std::collections::HashMap;
        thread_local! {
            static TABLE: std::cell::RefCell<Option<HashMap<String, BlockFaces>>> = const { std::cell::RefCell::new(None) };
        }
        fn load() -> HashMap<String, BlockFaces> {
            let Ok(path) = std::env::var("HU_ATLAS_JSON") else { return HashMap::new() };
            let text = std::fs::read_to_string(path).expect("HU_ATLAS_JSON");
            // (a line a block: name, then six sides each `|`-separated faces `layer,cutout,tint,u0,v0,duu,duv,dvu,dvv`
            // joined by `;`)
            let mut out = HashMap::new();
            for line in text.lines() {
                let mut parts = line.split('|');
                let Some(name) = parts.next() else { continue };
                let sides: Vec<Vec<Face>> = parts
                    .map(|side| {
                        side.split(';')
                            .filter(|f| !f.is_empty())
                            .map(|f| {
                                let v: Vec<&str> = f.split(',').collect();
                                let n = |i: usize| v[i].parse::<f32>().unwrap_or(0.0);
                                let tint = match v[2] {
                                    "grass" => Tint::Grass,
                                    "foliage" => Tint::Foliage,
                                    "water" => Tint::Water,
                                    t if t.starts_with('#') => Tint::Fixed(u32::from_str_radix(&t[1..], 16).unwrap_or(0xFFFFFF)),
                                    _ => Tint::None,
                                };
                                Face {
                                    // (`1` cut out, `2` translucent)
                                    sprite: Sprite { array: 0, layer: v[0].parse().unwrap_or(0), animated: false, cutout: v[1] == "1" },
                                    rect: (0.0, 0.0, 1.0, 1.0),
                                    inset: 0.0,
                                    uv: (n(3), n(4), n(5), n(6), n(7), n(8)),
                                    tint,
                                    translucent: v[1] == "2",
                                }
                            })
                            .collect()
                    })
                    .collect();
                out.insert(name.to_string(), BlockFaces { sides, particle: None, cube: true });
            }
            out
        }
        pub fn block_sprites(names: &[String]) -> Vec<Option<BlockFaces>> {
            TABLE.with(|t| {
                let mut t = t.borrow_mut();
                let t = t.get_or_insert_with(load);
                names.iter().map(|n| t.get(n).cloned()).collect()
            })
        }
        pub fn resources_version() -> u64 {
            1
        }
    }
    pub mod world {
        pub use horizon_mod_sdk::world::*;
        pub fn raycast(_distance: f32) -> Option<Hit> {
            super::with(|w| w.hit.clone())
        }
        pub fn run_commands(commands: &[String]) {
            crate::perf::commands(commands);
            super::with(|w| {
                w.commands += commands.len() as u64;
                w.forceloads.extend(commands.iter().filter(|c| c.starts_with("forceload")).cloned());
                if w.keep_commands {
                    w.ran.extend(commands.iter().cloned());
                }
            });
        }
        pub fn play_sound(event: &str, _at: Option<(f64, f64, f64)>, _volume: f32, _pitch: f32) {
            super::with(|w| w.sounds.push(event.to_string()));
        }
        pub fn set_flying_speed(_speed: Option<f32>) {}
        pub fn push_player(_x: f32, _y: f32, _z: f32) {
            super::with(|w| w.pushes += 1);
        }
        pub fn carry_player(_x: f32, _y: f32, _z: f32, _turn: f32) -> bool {
            super::with(|w| w.pushes += 1);
            true
        }
        pub fn shift_player(x: f64, y: f64, z: f64) -> bool {
            super::with(|w| {
                w.shifts.push([x, y, z]);
                if let Some(p) = &mut w.player {
                    (p.x, p.y, p.z) = (p.x + x, p.y + y, p.z + z);
                }
            });
            true
        }
        pub fn edit_blocks(edit: &BlockEdit) {
            crate::perf::edit(&edit.runs);
            super::with(|w| {
                w.edits += 1;
                w.runs += edit.runs.len() as u64;
                if w.keep_chunks {
                    let tick = w.tick;
                    for r in &edit.runs {
                        w.chunks.insert((r.x >> 4, r.z >> 4), tick);
                    }
                }
            });
        }
        pub fn surface_height(tag: u32, columns: &[(i32, i32)], _heightmap: Heightmap) {
            super::with(|w| w.surveys.push((tag, columns.to_vec())));
        }
        pub fn poll_surface_heights() -> Vec<SurfaceHeights> {
            super::with(|w| std::mem::take(&mut w.heights))
        }
        pub fn read_columns(tag: u32, columns: &[(i32, i32)], _heightmap: Heightmap, below: u32, above: u32) {
            super::with(|w| w.reads.push((tag, columns.to_vec(), below, above)));
        }
        pub fn read_column_states(tag: u32, columns: &[(i32, i32)], heightmap: Heightmap, below: u32, above: u32, _states: &[String]) {
            read_columns(tag, columns, heightmap, below, above);
        }
        pub fn poll_columns() -> Vec<ColumnBlocks> {
            super::with(|w| std::mem::take(&mut w.columns))
        }
    }
}
