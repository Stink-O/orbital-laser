//! The Unloading's falling land: what the pass (shaders/unloading_fall.wgsl) needs to draw the land falling once it has
//! let go. Three things, all in the pass's words from `UL_LAND`:
//!
//! * **When every tile goes and is back** (`ulf_dirs`): the schedule (`ul_when`) written out once as the strike fires,
//!   a directory a level of tiles, so the pass reads a word where it would work the schedule out for every tile its ray
//!   passes. A real chunk's `back` is never when the terrain is on (it is deleted and stays gone).
//! * **The materials** (`ulf_mats`): strike/sh_land.rs's colours, and where the game has them (the `atlas` capability)
//!   each one's own textures, which the pass draws a falling chunk's faces with close to.
//! * **The single chunks' own columns** (`ul_col`): the real chunks' and those of the far land's single chunks round
//!   them (`ul_read`), read from the world as the strike starts (`world.read-columns`, 32
//!   blocks under each column's top), `GROUP` chunks a query in the order they go, two queries out at a time, each
//!   worked out in a stage of its own: every column's top, how far under it its ground is (under a tree's crown, a
//!   pond, snow), what both are made of (strike/sh_land.rs's materials), how thick the crown and whether a trunk stands
//!   under it. A chunk is given to the pass whole (`ULF_CHUNK` words) and its directory entry pointed at it; until
//!   then, and if its columns never come (not loaded: asked again every half second until `LAND_BY`, a second before
//!   the first real chunk goes), the pass drops a real chunk as a plain prism in the land's middling colour and draws
//!   a far one from the game's picture, as it does the far squares.
//!
//! The layout is the pass's (`ULF_*` there): keep the two in step (`ul_land_in_step`).
use super::sh_land::{Class, MATS, TINT_FOLIAGE, TINT_GRASS, mat_words, material, rgb565};
use super::unloading::{UL_LAND, ul_tile, ul_when};
use super::*;
use std::cell::RefCell;
use std::collections::VecDeque;
use std::rc::Rc;

/// The table (absolute words; shaders/unloading_fall.wgsl's): its own first word once it is in, the materials, the
/// chunks' directory (`ULF_R0` either way of the last, three words each), the tiles' of levels 1 to 3 (`ULF_QN` either
/// way, two words each), then the chunks' columns as they come in, `ULF_CHUNK` words a chunk.
pub(super) const ULF_MAGIC: u32 = 0x554C_4631;
pub(super) const ULF_MAT: usize = 32;
pub(super) const ULF_D0: usize = 288;
pub(super) const ULF_R0: i32 = 16;
pub(super) const ULF_DN: usize = 3568;
pub(super) const ULF_QN: i32 = 16;
pub(super) const ULF_COLS: usize = 9728;
pub(super) const ULF_CHUNK: usize = 258;
/// How deep under each column's top it is read, the chunks asked about in a query, and the queries out at once (their
/// answers wait in the mod's memory: 48 chunks are 0.8 MB).
const READ_BELOW: u32 = 32;
const GROUP: usize = 48;
const IN_FLIGHT: usize = 2;
/// A chunk is asked about only this long before it goes or earlier (with the terrain on a later answer would read the
/// hole it left), and one not loaded is asked again this often.
const ASK_BY: f32 = 0.35;
const AGAIN: f32 = 0.5;
/// The land is given up on at this second: from then the stages are the real chunks' going, a tick each, and nothing
/// of this may stand in their way (a stage a tick is all a strike has).
const LAND_BY: f32 = super::unloading::UL_T0 - 1.0;

/// The directories: when each chunk within `ULF_R0` of the last and each tile of levels 1 to 3 goes and is back, the
/// pass's words from `ULF_D0` to `ULF_COLS`. A cell that is no tile of its level (or the last chunk, which never goes)
/// says 0xFFFFFFFF. A chunk's third word: 0 a real chunk, 1 a far one (until its columns are in: then where they are).
pub(super) fn ulf_dirs(seed: u32, terrain: bool) -> Vec<u32> {
    crate::meter::spend(1_800_000);
    let mut w = vec![0u32; ULF_COLS - ULF_D0];
    let mut o = 0;
    for j in -ULF_R0..=ULF_R0 {
        for i in -ULF_R0..=ULF_R0 {
            let when = ul_when(i, j, seed);
            w[o] = u32::MAX;
            if ul_tile(i, j, 0).0 == 0 && (i, j) != (0, 0) {
                w[o] = when.out.to_bits();
                w[o + 1] = if when.real && terrain { 1.0e9f32 } else { when.back }.to_bits();
                w[o + 2] = u32::from(!when.real);
            }
            o += 3;
        }
    }
    for l in 1..=3 {
        let mut o = ULF_DN - ULF_D0 + (l as usize - 1) * (8 * ULF_QN * ULF_QN) as usize;
        for qj in -ULF_QN..ULF_QN {
            for qi in -ULF_QN..ULF_QN {
                w[o] = u32::MAX;
                if ul_tile(qi << l, qj << l, 0).0 == l {
                    let when = ul_when(qi << l, qj << l, seed);
                    (w[o], w[o + 1]) = (when.out.to_bits(), when.back.to_bits());
                }
                o += 2;
            }
        }
    }
    w
}
/// Where chunk (i, j)'s third word is (where its columns are), if it is in the directory.
fn ulf_slot(i: i32, j: i32) -> Option<usize> {
    (i.abs().max(j.abs()) <= ULF_R0).then(|| ULF_D0 + ((j + ULF_R0) * (2 * ULF_R0 + 1) + i + ULF_R0) as usize * 3 + 2)
}

/// A block of each material (strike/sh_land.rs's MATS, in their order) whose textures stand for it: its top's and its
/// side's. None for water and lava (the game moves theirs).
const TEX: [&str; 63] = [
    "", "grass_block", "dirt", "coarse_dirt", "podzol", "rooted_dirt", "mud", "dirt_path", "farmland", "mycelium", "snow_block", "ice", "stone",
    "cobblestone", "andesite", "diorite", "granite", "tuff", "deepslate", "calcite", "gravel", "sand", "red_sand", "clay", "terracotta", "", "",
    "moss_block", "oak_log", "spruce_log", "birch_log", "dark_oak_log", "jungle_log", "oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves",
    "cherry_leaves", "oak_planks", "spruce_planks", "stone_bricks", "bricks", "glass", "hay_block", "bedrock", "blackstone", "basalt", "netherrack",
    "obsidian", "sandstone", "red_sandstone", "packed_mud", "smooth_stone", "mossy_cobblestone", "white_wool", "azalea_leaves",
    "orange_poplar_leaves", "red_poplar_leaves", "yellow_poplar_leaves", "pale_oak_leaves", "poplar_log", "pale_oak_log", "cherry_log",
];
/// The materials as the pass reads them, four words each: their colours (`mat_words`), then the top's and the side's
/// texture in the game's block sprites (0 none: its colour; else 1, cut out << 1, the layer << 2), if the game has them.
fn ulf_mats() -> Vec<u32> {
    use crate::sdk::atlas;
    crate::meter::spend(60_000 * TEX.len() as u64);
    let names: Vec<String> = TEX.iter().map(|n| format!("minecraft:{n}")).collect();
    let got = atlas::block_sprites(&names);
    let colours = mat_words();
    let mut w = Vec::with_capacity(4 * TEX.len());
    for (m, name) in TEX.iter().enumerate() {
        let face = |side: usize| -> u32 {
            let f = got.get(m).and_then(|g| g.as_ref()).and_then(|b| b.sides.get(side)).and_then(|s| s.iter().find(|f| f.inset < 0.01));
            match f {
                Some(f) if !name.is_empty() && f.sprite.array == 0 && f.sprite.layer < 1 << 13 && !f.translucent && !f.sprite.animated => 1 | u32::from(f.sprite.cutout) << 1 | f.sprite.layer << 2,
                _ => 0,
            }
        };
        w.extend([colours[2 * m], colours[2 * m + 1], face(1), face(2)]);
    }
    w
}

/// Which wood a trunk is, for the pass: 0 oak's brown, 1 dark (spruce, dark oak), 2 birch, 3 the others'.
fn wood_of(m: u8) -> u32 {
    match m {
        28 => 0,
        29 | 31 => 1,
        30 => 2,
        _ => 3,
    }
}
/// A column as the pass draws it falling, from its blocks (`stack`, bottom first, the highest at `base` - 1; `below` of
/// them): its top (+64) in 9 bits, how far under it its ground is in 5 (0: bare ground), the top's material and the
/// ground's in 6 each, a crown's thickness in 3 (0: what stands on the ground is solid: water, snow, a bare log), a
/// trunk under the crown in 1, the trunk's wood in 2.
pub(super) fn ul_col(stack: &[u16], base: i32, below: i32, mats: &[(u8, Class)]) -> u32 {
    #[derive(PartialEq)]
    enum St {
        Start,
        Crown,
        Under,
        Cover,
    }
    let y0 = base - below;
    let at = |i: usize| mats.get(stack[i] as usize).copied().unwrap_or((0, Class::Ground));
    let (mut yt, mut mt, mut crown, mut trunk, mut wood) = (base, 0u8, 0u32, false, 0u32);
    let (mut yg, mut mg) = (None, 12u8);
    let mut st = St::Start;
    let mut i = stack.len();
    while i > 0 {
        i -= 1;
        let (m, class) = at(i);
        let y = y0 + i as i32;
        match st {
            St::Start => match class {
                Class::Air => {}
                // (snow lying on leaves is left to them)
                Class::Snow if i > 0 && at(i - 1).1 != Class::Ground => {}
                Class::Ground => {
                    (yt, mt, yg, mg) = (y + 1, m, Some(y + 1), m);
                    break;
                }
                Class::Leaves => {
                    (yt, mt, crown) = (y + 1, m, 1);
                    st = St::Crown;
                }
                Class::Snow | Class::Water | Class::Log => {
                    (yt, mt) = (y + 1, m);
                    st = St::Cover;
                }
            },
            St::Crown | St::Under => match class {
                Class::Leaves if st == St::Crown => crown = (crown + 1).min(7),
                Class::Ground | Class::Water => {
                    (yg, mg) = (Some(y + 1), m);
                    break;
                }
                Class::Log => {
                    if !trunk {
                        (trunk, wood) = (true, wood_of(m));
                    }
                    st = St::Under;
                }
                _ => st = St::Under,
            },
            St::Cover => {
                if class == Class::Ground {
                    (yg, mg) = (Some(y + 1), m);
                    break;
                }
            }
        }
    }
    if st == St::Start && yg.is_none() {
        // (nothing but air read: the world's bottom)
        return (base + 64).clamp(1, 511) as u32;
    }
    // (ground deeper than was read, or than the word holds: taken as that far down)
    let d = (yt - yg.unwrap_or(y0)).clamp(0, 31);
    let crown = crown.min(d as u32);
    (yt + 64).clamp(1, 511) as u32 | (d as u32) << 9 | u32::from(mt) << 14 | u32::from(mg) << 20 | crown << 26 | u32::from(trunk) << 29 | wood << 30
}
/// A material's colour on a block's top as the game shows it (its tint in), for the land's middling colour.
fn top_rgb(m: u8, grass: u32, foliage: u32) -> [u32; 3] {
    let (top, _, _, kind) = MATS[(m as usize).min(MATS.len() - 1)];
    let tint = if kind & TINT_GRASS != 0 {
        if grass == 0 { 0x91BD59 } else { grass }
    } else if kind & TINT_FOLIAGE != 0 {
        if foliage == 0 { 0x77AB2F } else { foliage }
    } else {
        0xFF_FFFF
    };
    [0, 1, 2].map(|k| u32::from(top[k]) * ((tint >> (16 - 8 * k)) & 255) / 255)
}

/// The land as it comes in.
struct Land {
    cc: (i32, i32),
    /// The chunks read (`ul_read`: (i, j) from the last, the second each goes), in the order they go.
    real: Vec<(i32, i32, f32)>,
    /// Those not asked about yet, the queries out (tag, chunks), and those not loaded when asked (asked again from `again_at`).
    queue: VecDeque<usize>,
    flight: VecDeque<(u32, Vec<usize>)>,
    again: Vec<usize>,
    again_at: f32,
    /// How many chunks' columns the pass has, and their tops' colours summed (r, g, b, columns).
    held: usize,
    sum: [u64; 4],
    never: usize,
}
impl Land {
    /// An answer worked out: each chunk's columns handed to the pass (the stage's events `ev`, at `now`), or the chunk
    /// kept to ask again where it was not loaded.
    fn take_in(&mut self, ev: &mut Vec<(f32, Act)>, a: &crate::columns::Answer, chunks: &[usize], now: f32) {
        let mats: Vec<(u8, Class)> = a.palette.iter().map(|n| material(n)).collect();
        crate::meter::spend(3_000 * a.palette.len() as u64 + 330 * a.columns.len() as u64);
        for (k, &ci) in chunks.iter().enumerate() {
            let (i, j, out) = self.real[ci];
            // (gone already: it is falling as a plain prism, and stays one)
            if out <= now {
                self.never += 1;
                continue;
            }
            let cols = k * 256..(k + 1) * 256;
            if cols.clone().any(|c| a.column(c).is_none()) {
                self.again.push(ci);
                continue;
            }
            let (grass, foliage) = a.tints(k * 256 + 136);
            let mut w = Vec::with_capacity(ULF_CHUNK);
            w.extend([0, rgb565(grass) | rgb565(foliage) << 16]);
            let mut top = 0;
            for c in cols {
                let (base, stack) = a.column(c).expect("loaded");
                let word = ul_col(stack, base, a.below, &mats);
                top = top.max(word & 511);
                let rgb = top_rgb(((word >> 14) & 63) as u8, grass, foliage);
                for k in 0..3 {
                    self.sum[k] += u64::from(rgb[k]);
                }
                self.sum[3] += 1;
                w.push(word);
            }
            w[0] = top;
            let at = ULF_COLS + self.held * ULF_CHUNK;
            self.held += 1;
            ev.push((now, Act::Words { index: at as u32, words: w }));
            if let Some(slot) = ulf_slot(i, j) {
                ev.push((now, Act::Words { index: slot as u32, words: vec![at as u32] }));
            }
        }
        if self.sum[3] > 0 {
            let [r, g, b] = [0, 1, 2].map(|k| (self.sum[k] / self.sum[3]) as u32);
            ev.push((now, Act::Words { index: UL_LAND as u32 + 1, words: vec![r | g << 8 | b << 16 | 0xFF << 24, self.held as u32] }));
        }
    }
    /// The columns of `chunks`, a chunk after another, x then z.
    fn columns(&self, chunks: &[usize]) -> Vec<(i32, i32)> {
        let mut out = Vec::with_capacity(chunks.len() * 256);
        for &ci in chunks {
            let (x0, z0) = ((self.cc.0 + self.real[ci].0) * 16, (self.cc.1 + self.real[ci].1) * 16);
            out.extend((0..256).map(|k| (x0 + k % 16, z0 + k / 16)));
        }
        out
    }
}

/// A stage a tick while there is land to read: the oldest answer in is worked out, and the next chunks asked about.
fn ul_land_step(q: &mut Plan, land: Rc<RefCell<Land>>, at: f32) {
    let now = at.max(clock());
    let mut l = land.borrow_mut();
    if let Some(a) = l.flight.front().and_then(|f| crate::columns::take(f.0)) {
        let (_, chunks) = l.flight.pop_front().expect("in flight");
        l.take_in(&mut q.ev, &a, &chunks, now);
    }
    if now >= LAND_BY {
        // (what has not come by now is left: those chunks fall as plain prisms)
        let left = l.queue.len() + l.again.len() + l.flight.iter().map(|f| f.1.len()).sum::<usize>();
        for (tag, _) in l.flight.drain(..) {
            crate::columns::forget(tag);
        }
        l.queue.clear();
        l.again.clear();
        l.never += left;
    } else if l.flight.len() < IN_FLIGHT {
        if l.queue.is_empty() && !l.again.is_empty() && now >= l.again_at {
            let again = std::mem::take(&mut l.again);
            l.queue.extend(again);
            l.again_at = now + AGAIN;
        }
        let mut chunks = Vec::new();
        while chunks.len() < GROUP
            && let Some(ci) = l.queue.pop_front()
        {
            if l.real[ci].2 > now + ASK_BY {
                chunks.push(ci);
            } else {
                l.never += 1;
            }
        }
        if !chunks.is_empty() {
            let tag = crate::columns::new_tag();
            crate::meter::spend(40 * 256 * chunks.len() as u64);
            q.ev.push((now, Act::Read { tag, columns: l.columns(&chunks), below: READ_BELOW, above: 0 }));
            l.flight.push_back((tag, chunks));
        }
    }
    if l.queue.is_empty() && l.flight.is_empty() && l.again.is_empty() {
        if l.never > 0 {
            crate::sdk::log::write(crate::sdk::log::Level::Info, &format!("unloading: {} chunks' columns never loaded; they fall as plain prisms", l.never));
        }
        return;
    }
    // (the next: a tick on while an answer is awaited or more is to ask, else when the chunks not loaded are asked again)
    let next = if l.flight.is_empty() && l.queue.is_empty() { l.again_at.max(now + 0.05).min(LAND_BY) } else { now + 0.05 };
    drop(l);
    q.later(next, move |q| ul_land_step(q, land, next));
}

/// The chunks whose columns are read, in the order they go: the real ones (`real`) and the far land's single chunks
/// round them (every chunk that goes by itself and is no real one: out to where the far land goes in squares, some
/// 14 chunks from the last). Those are never taken out of the world, but they fall in the picture a chunk at a time
/// right beside the real ones, and are drawn as they are: by their own columns. Read off the game's picture, as the
/// far squares are, a chunk seen from close by changed its height and its shape as the eye moved (the picture has
/// only what the eye sees of it, from where it is). One whose columns never come is still drawn from the picture.
pub(super) fn ul_read(seed: u32, real: &[(i32, i32, f32)]) -> Vec<(i32, i32, f32)> {
    let mut out = real.to_vec();
    for j in -ULF_R0..=ULF_R0 {
        for i in -ULF_R0..=ULF_R0 {
            if (i, j) != (0, 0) && ul_tile(i, j, 0).0 == 0 {
                let w = ul_when(i, j, seed);
                if !w.real {
                    out.push((i, j, w.out));
                }
            }
        }
    }
    out.sort_by(|a, b| a.2.total_cmp(&b.2));
    out
}

/// Its part of the plan: `cc` the last chunk's index, `real` the real chunks ((i, j) from the last chunk's and the
/// second each goes, in the order they go). With the terrain off the chunks are not deleted, but the pass still draws
/// them falling, so the land is read either way.
pub(super) fn ul_land_plan(p: &mut Plan, cc: (i32, i32), seed: u32, real: &[(i32, i32, f32)], terrain: bool) {
    let real = ul_read(seed, real);
    // (on the tick after it fires, with the pass's own table: the directories; then the land, a stage a tick)
    p.later(0.05, move |q| {
        let mut w = vec![0u32; ULF_D0 - UL_LAND];
        w[0] = ULF_MAGIC;
        let mats = ulf_mats();
        w[ULF_MAT - UL_LAND..ULF_MAT - UL_LAND + mats.len()].copy_from_slice(&mats);
        w.extend(ulf_dirs(seed, terrain));
        // (a word past the directories, so the pass sees a table that long)
        w.push(0);
        q.ev.push((0.05, Act::Words { index: UL_LAND as u32, words: w }));
        let land = Land { cc, queue: (0..real.len()).collect(), real, flight: VecDeque::new(), again: Vec::new(), again_at: 0.0, held: 0, sum: [0; 4], never: 0 };
        let land = Rc::new(RefCell::new(land));
        q.later(0.1, move |q| ul_land_step(q, land, 0.1));
    });
}

#[cfg(test)]
pub(super) mod tests {
    use super::super::unloading::ul_real;
    use super::*;

    /// A plan's land part played out against a world that answers `answer` (none: not loaded) a tick after it is
    /// asked: the pass's words as they stand at the end, the worst stage's metered work and the most answers held.
    pub struct Table {
        pub words: Vec<u32>,
        pub worst: u64,
        pub stages: usize,
        pub last_in: f32,
    }
    pub fn play(seed: u32, terrain: bool, until: f32, answer: &dyn Fn(i32, i32, f32) -> Option<(i32, Vec<&'static str>)>) -> Table {
        let laser = crate::lasers::LASERS.iter().find(|l| l.key == "unloading").expect("the unloading");
        let mut p = Plan { laser, ev: Vec::new(), rng: Rng::new(7), bx: 0, by: 64, bz: 0 };
        ul_land_plan(&mut p, (0, 0), seed, &ul_real(seed), terrain);
        crate::columns::clear();
        let mut out = Table { words: Vec::new(), worst: 0, stages: 0, last_in: 0.0 };
        let mut plan = p.ev;
        let mut asked: Vec<(f32, u32, Vec<(i32, i32)>, u32, u32)> = Vec::new();
        let mut now = 0.0f32;
        while now < until {
            now += 0.05;
            set_clock(now);
            // (what was asked a tick ago is answered)
            let (due, rest): (Vec<_>, Vec<_>) = asked.drain(..).partition(|a| a.0 + 0.049 <= now);
            asked = rest;
            for (_, tag, columns, below, above) in due {
                crate::columns::test_answer(tag, &columns, below, above, &|x, z| answer(x, z, now));
            }
            plan.sort_by(|a, b| a.0.total_cmp(&b.0));
            let mut staged = false;
            let mut k = 0;
            while k < plan.len() {
                if plan[k].0 > now {
                    break;
                }
                match &plan[k].1 {
                    Act::Later(_) | Act::Soon(_) if staged => k += 1,
                    _ => match plan.remove(k).1 {
                        Act::Later(job) | Act::Soon(job) => {
                            staged = true;
                            let more = job();
                            out.worst = out.worst.max(crate::meter::spent());
                            out.stages += 1;
                            plan.extend(more);
                            plan.sort_by(|a, b| a.0.total_cmp(&b.0));
                            k = 0;
                        }
                        Act::Read { tag, columns, below, above } => asked.push((now, tag, columns, below, above)),
                        Act::Words { index, words } => {
                            let i = index as usize;
                            if out.words.len() < i + words.len() {
                                out.words.resize(i + words.len(), 0);
                            }
                            out.words[i..i + words.len()].copy_from_slice(&words);
                            if i >= ULF_COLS {
                                out.last_in = now;
                            }
                        }
                        _ => {}
                    },
                }
            }
        }
        set_clock(0.0);
        out
    }
    /// A column as the pass reads it back (the shader's own decoding): its top, its ground's top, the two materials,
    /// the crown's thickness, the trunk.
    fn read(w: u32) -> (i32, i32, u8, u8, u32, bool) {
        let top = (w & 511) as i32 - 64;
        (top, top - ((w >> 9) & 31) as i32, ((w >> 14) & 63) as u8, ((w >> 20) & 63) as u8, (w >> 26) & 7, (w >> 29) & 1 == 1)
    }
    fn col(names: &[&str], base: i32) -> (i32, i32, u8, u8, u32, bool) {
        let mats: Vec<(u8, Class)> = names.iter().map(|n| material(n)).collect();
        let stack: Vec<u16> = (0..names.len() as u16).collect();
        read(ul_col(&stack, base, names.len() as i32, &mats))
    }
    /// Rolling land with a pond and a wood on it: grass over earth over stone, oaks with a trunk and a crown.
    pub fn land(x: i32, z: i32) -> (i32, Vec<&'static str>) {
        let g = 66 + ((x as f32 * 0.05).sin() * 5.0 + (z as f32 * 0.04).cos() * 4.0) as i32;
        let h = |a: i32, b: i32| ((a.wrapping_mul(73_856_093) ^ b.wrapping_mul(19_349_663)) as u32 >> 7) % 97;
        let (tx, tz) = (x.div_euclid(9), z.div_euclid(9));
        let tree = h(tx, tz) < 30;
        let (dx, dz) = ((x - tx * 9 - 4).abs(), (z - tz * 9 - 4).abs());
        let top = if g < 62 { 63 } else if tree && dx.max(dz) <= 2 { g + 7 } else { g + 1 };
        let block = |y: i32| -> &'static str {
            if y < g - 3 {
                "minecraft:stone"
            } else if y < g {
                "minecraft:dirt"
            } else if y == g {
                if g < 62 { "minecraft:gravel" } else { "minecraft:grass_block" }
            } else if g < 62 {
                "minecraft:water"
            } else if tree && dx == 0 && dz == 0 && y <= g + 5 {
                "minecraft:oak_log"
            } else if tree && dx.max(dz) <= 2 && y >= g + 4 {
                "minecraft:oak_leaves"
            } else {
                "minecraft:air"
            }
        };
        (top, (top - READ_BELOW as i32..top).map(block).collect())
    }

    /// The pass's layout and this file's are one.
    #[test]
    fn ul_land_in_step() {
        let src = include_str!("../../shaders/unloading_fall.wgsl");
        let num = |name: &str| -> String {
            let at = src.find(&format!("const {name}: ")).unwrap_or_else(|| panic!("{name} in the pass"));
            let rest = &src[at..];
            rest[rest.find("= ").unwrap() + 2..rest.find(';').unwrap()].trim_end_matches('u').to_string()
        };
        for (name, v) in [("UL_LAND", UL_LAND), ("ULF_MAT", ULF_MAT), ("ULF_D0", ULF_D0), ("ULF_DN", ULF_DN), ("ULF_COLS", ULF_COLS), ("ULF_CHUNK", ULF_CHUNK), ("ULF_R0", ULF_R0 as usize), ("ULF_QN", ULF_QN as usize)] {
            assert_eq!(num(name), v.to_string(), "{name}");
        }
        assert_eq!(num("ULF_MAGIC"), format!("0x{ULF_MAGIC:X}"));
        // (the directories and the materials fit where they are put; the pass decodes a column as `read` does)
        assert!(ULF_MAT + 4 * MATS.len() <= ULF_D0 && MATS.len() <= 64 && TEX.len() == MATS.len() && ulf_mats().len() == 4 * MATS.len());
        // (each material's stand-in block is that material)
        for (m, name) in TEX.iter().enumerate().filter(|t| !t.1.is_empty()) {
            assert_eq!(material(name).0 as usize, m, "{name}");
        }
        assert!(ULF_D0 + 3 * ((2 * ULF_R0 + 1) * (2 * ULF_R0 + 1)) as usize <= ULF_DN);
        assert!(ULF_DN + 3 * (8 * ULF_QN * ULF_QN) as usize <= ULF_COLS && ULF_COLS + 700 * ULF_CHUNK < 262_144);
        for part in ["(w >> 9u) & 31u", "(w >> 26u) & 7u", "(w >> 29u) & 1u", "(w >> 14u) & 63u", "(w >> 20u) & 63u", "w >> 30u", "cz * 16 + cx", "data + 2u", "ULF_MAT + 4u * m"] {
            assert!(src.contains(part), "the pass reads a column's `{part}`");
        }
    }
    /// The directories say what `ul_when` says, for every chunk and tile; the last chunk never goes; a real chunk is
    /// never back with the terrain on.
    #[test]
    fn ul_land_directories_are_the_schedule() {
        for seed in [37, 500] {
            let d = ulf_dirs(seed, true);
            let at = |i: usize| d[i - ULF_D0];
            for (i, j, t) in ul_real(seed) {
                let o = ulf_slot(i, j).expect("a real chunk in the directory") - 2;
                assert_eq!((f32::from_bits(at(o)), f32::from_bits(at(o + 1)), at(o + 2)), (t, 1.0e9, 0), "chunk {i} {j}");
            }
            assert_eq!(at(ulf_slot(0, 0).unwrap() - 2), u32::MAX, "the last chunk stays");
            let off = ulf_dirs(seed, false);
            let (mut far0, mut tiles) = (0, [0; 4]);
            for j in -140..140 {
                for i in -140..140 {
                    let (l, qi, qj, _) = ul_tile(i, j, 0);
                    let w = ul_when(i, j, seed);
                    let o = if l == 0 {
                        ulf_slot(i, j).expect("every single chunk in the directory") - 2
                    } else if qi.min(qj) < -ULF_QN || qi.max(qj) >= ULF_QN {
                        continue;
                    } else {
                        ULF_DN + (l as usize - 1) * 2048 + ((qj + ULF_QN) * 2 * ULF_QN + qi + ULF_QN) as usize * 2
                    };
                    if (i, j) == (0, 0) {
                        continue;
                    }
                    assert_eq!((f32::from_bits(off[o - ULF_D0]), f32::from_bits(off[o + 1 - ULF_D0])), (w.out, w.back), "{i} {j} level {l}");
                    if l == 0 && !w.real {
                        assert_eq!(at(o + 2), 1);
                        far0 += 1;
                    }
                    tiles[l as usize] += 1;
                }
            }
            assert!(far0 > 50 && tiles[1] > 400 && tiles[2] > 1000 && tiles[3] > 10_000, "{far0} {tiles:?}");
            // (a cell of the wrong level says so)
            assert_eq!(at(ULF_DN + ((ULF_QN * 2 * ULF_QN + ULF_QN) * 2) as usize), u32::MAX, "the middle is no level-1 tile");
        }
    }
    /// A column's blocks to its word: bare ground, snow on it, a pond, a crown over air, the trunk under it, a tree too
    /// tall for what was read.
    #[test]
    fn ul_land_columns() {
        let (grass, dirt, stone, air) = ("minecraft:grass_block", "minecraft:dirt", "minecraft:stone", "minecraft:air");
        let (leaves, log) = ("minecraft:oak_leaves", "minecraft:spruce_log");
        assert_eq!(col(&[stone, dirt, grass], 70), (70, 70, 1, 1, 0, false));
        // (a flower on it is nothing; snow lying on it is a block of snow)
        assert_eq!(col(&[stone, dirt, grass, "minecraft:poppy"], 71), (70, 70, 1, 1, 0, false));
        assert_eq!(col(&[stone, dirt, grass, "minecraft:snow"], 71), (71, 70, 10, 1, 0, false));
        assert_eq!(col(&[stone, "minecraft:sand", "minecraft:water", "minecraft:water"], 63), (63, 61, 25, 21, 0, false));
        assert_eq!(col(&[dirt, grass, air, air, leaves, leaves, "minecraft:snow"], 80), (79, 75, 33, 1, 2, false));
        assert_eq!(col(&[dirt, grass, log, log, log, leaves], 80), (80, 76, 33, 1, 1, true));
        let tall: Vec<&str> = std::iter::repeat_n(log, 40).chain([leaves]).collect();
        assert_eq!(col(&tall, 120), (120, 89, 33, 12, 1, true));
        assert_eq!(col(&[air, air], -62), (-62, -62, 0, 0, 0, false));
    }
    /// The land is all in well before the first real chunk goes, a stage never near half a tick's fuel, every chunk
    /// whole and where its directory entry says, its columns the world's.
    #[test]
    fn ul_land_is_in_before_the_first_chunk_goes() {
        for seed in [37u32, 997] {
            let real = ul_real(seed);
            let all = ul_read(seed, &real);
            let t = play(seed, true, 4.0, &|x, z, _| Some(land(x, z)));
            println!("seed {seed}: {} real chunks and {} far ones, the heaviest stage {} metered instructions, {} stages, the last chunk in at {} s", real.len(), all.len() - real.len(), t.worst, t.stages, t.last_in);
            // (every chunk that goes by itself is read: the real ones and the far land's single chunks round them)
            assert!(all.len() > real.len() + 150 && all.len() < 700, "{} chunks read", all.len());
            assert!(t.worst < crate::meter::SOFT / 2, "seed {seed}: a stage of {} of a tick's 50,000,000", t.worst);
            assert!(t.last_in < real[0].2 - 2.0, "seed {seed}: the last chunk in at {} s, the first goes at {}", t.last_in, real[0].2);
            assert_eq!(t.words[UL_LAND], ULF_MAGIC);
            assert_eq!(t.words[UL_LAND + 2] as usize, all.len());
            assert!(t.words.len() <= ULF_COLS + all.len() * ULF_CHUNK && t.words.len() < 262_144);
            let mut seen = std::collections::HashSet::new();
            for &(i, j, _) in &all {
                let at = t.words[ulf_slot(i, j).unwrap()] as usize;
                assert!(at >= ULF_COLS && (at - ULF_COLS) % ULF_CHUNK == 0 && seen.insert(at), "chunk {i} {j} at {at}");
                let mut top = i32::MIN;
                for k in [0usize, 17, 136, 255] {
                    let (x, z) = (i * 16 + (k % 16) as i32, j * 16 + (k / 16) as i32);
                    let (yt, yg, mt, mg, crown, _) = read(t.words[at + 2 + k]);
                    let (base, stack) = land(x, z);
                    assert_eq!(yt, base, "column {x} {z}");
                    let g = stack.iter().rposition(|n| matches!(*n, "minecraft:grass_block" | "minecraft:gravel")).unwrap() as i32 + base - READ_BELOW as i32 + 1;
                    assert_eq!(yg, g, "column {x} {z}'s ground");
                    assert_eq!(mg, material(stack[(g - 1 - (base - READ_BELOW as i32)) as usize]).0);
                    assert_eq!(mt, material(stack[READ_BELOW as usize - 1]).0);
                    assert!(crown <= 3);
                }
                for k in 0..256 {
                    top = top.max(read(t.words[at + 2 + k]).0);
                }
                assert_eq!((t.words[at] & 511) as i32 - 64, top, "its highest top");
            }
            // (the land's middling colour: grass, leaves and a little water)
            let c = t.words[UL_LAND + 1];
            assert!(c >> 24 == 0xFF && (c >> 8) & 255 > (c >> 16) & 255 && c & 255 > 40, "{c:08x}");
        }
    }
    /// Chunks not loaded are asked again until they come or are about to go; one that never comes stays a plain prism
    /// (its entry 0), and nothing is asked about a chunk once it has gone.
    #[test]
    fn ul_land_waits_for_chunks_not_loaded() {
        let seed = 37;
        let real = ul_real(seed);
        // (west of x -64 the land loads only at 3 s; east of 96 never)
        let t = play(seed, true, 26.0, &|x, z, now| if x >= 96 || (x < -64 && now < 3.0) { None } else { Some(land(x, z)) });
        assert!(t.worst < crate::meter::SOFT / 2, "a stage of {}", t.worst);
        let (mut late, mut never) = (0, 0);
        for &(i, j, _) in &real {
            let at = t.words[ulf_slot(i, j).unwrap()];
            if i >= 6 {
                assert_eq!(at, 0, "chunk {i} {j} never loaded");
                never += 1;
            } else {
                assert!(at as usize >= ULF_COLS, "chunk {i} {j} came in");
                late += usize::from(i < -4);
            }
        }
        assert!(late > 30 && never > 30, "{late} {never}");
        assert!(t.last_in > 3.0 && t.last_in < 3.8, "the late land in at {}", t.last_in);
        // (it stops asking a second before the first real chunk goes: few stages, none after)
        assert!(t.stages < 140, "{} stages", t.stages);
    }
}

#[cfg(test)]
mod write {
    use super::*;
    // tools/preview/src/main.rs's land (`hills=H flush=1 trees=1 unl=1`): its hash, its hills and its wood.
    fn hash(x: i32, z: i32) -> f32 {
        let mut h = (x as u32).wrapping_mul(374_761_393) ^ (z as u32).wrapping_mul(668_265_263);
        h = (h ^ (h >> 13)).wrapping_mul(1_274_126_177);
        ((h ^ (h >> 16)) & 0xFFFF) as f32 / 65535.0
    }
    fn hills_h(x: f32, z: f32, ty: f32, h: f32) -> f32 {
        ty + h * (0.5 * (x * 0.045 + 0.7).sin() * (z * 0.038).cos() + 0.5 * (x * 0.013 - z * 0.017).sin())
    }
    /// A tree's height over the ground at block (bx, bz), if one stands there, and whether it is its trunk.
    fn tree(bx: i32, bz: i32) -> Option<(i32, bool)> {
        let (x, z) = (bx as f32, bz as f32);
        // (none where the preview's cameras stand)
        if (x - 0.0).hypot(z - 62.0) < 28.0 || (x - 6.0).hypot(z - 10.0) < 22.0 {
            return None;
        }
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
        Some(((7.0 + (hash(cx + 2, cz + 7) * 6.0).floor() - (dx + dz) as f32 * 0.5).floor() as i32, dx + dz == 0))
    }
    /// Writes the land's part of the table for tools/preview.py (`UL_LAND_OUT`, a line `index value` a word), over the
    /// preview's own land (`UL_HILLS` its hills' height), the target at the preview's (0.5 65 0.5): what a strike of
    /// `CB_SEED` gives the pass once every chunk is in. `UL_NEVER=1`: the chunks east of x 64 never load.
    #[test]
    #[ignore]
    fn ul_land_write() {
        let seed: f32 = std::env::var("CB_SEED").map_or(37.0, |v| v.parse().unwrap());
        let hills: f32 = std::env::var("UL_HILLS").map_or(14.0, |v| v.parse().unwrap());
        let terrain = std::env::var("UL_TERRAIN").map_or(true, |v| v != "0");
        let never = std::env::var("UL_NEVER").is_ok_and(|v| v == "1");
        let flush = hills_h(0.5, 0.5, 65.0, hills) - 65.0;
        let t = tests::play(seed as u32, terrain, 5.0, &|x, z, _| {
            if never && x >= 64 {
                return None;
            }
            let g = (hills_h(x as f32 + 0.5, z as f32 + 0.5, 65.0, hills) - flush).floor() as i32;
            let tr = tree(x, z);
            let top = g + tr.map_or(0, |t| t.0);
            let block = |y: i32| -> &'static str {
                if y < g - 4 {
                    "minecraft:stone"
                } else if y < g - 1 {
                    "minecraft:dirt"
                } else if y == g - 1 {
                    "minecraft:grass_block"
                } else if tr.is_some_and(|t| t.1) && y < top - 1 {
                    "minecraft:oak_log"
                } else if y >= (top - 4).max(g + 2) {
                    "minecraft:oak_leaves"
                } else {
                    "minecraft:air"
                }
            };
            Some((top, (top - READ_BELOW as i32..top).map(block).collect()))
        });
        // (the tests' world answers with a forest's odd tints east of x 40: the preview's land has the plain ones)
        let mut words = t.words;
        // (`UL_FAR_PICTURE=1`: the far land's single chunks without their columns, as when those never loaded: the
        // pass draws them from the picture, as it does the far squares)
        if std::env::var("UL_FAR_PICTURE").is_ok_and(|v| v == "1") {
            let real = super::super::unloading::ul_real(seed as u32);
            for (i, j, _) in ul_read(seed as u32, &real) {
                if !real.iter().any(|r| (r.0, r.1) == (i, j)) {
                    words[ulf_slot(i, j).unwrap()] = 1;
                }
            }
        }
        words[UL_LAND + 1] = 0;
        for at in (ULF_COLS + 1..words.len()).step_by(ULF_CHUNK) {
            words[at] = 0;
        }
        let text: String = words.iter().enumerate().skip(UL_LAND).map(|(i, v)| format!("{i} {v}u\n")).collect();
        std::fs::write(std::env::var("UL_LAND_OUT").unwrap(), text).unwrap();
    }
}
