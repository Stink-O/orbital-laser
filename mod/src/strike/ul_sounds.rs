//! The Unloading's sounds' schedule (strike/unloading.rs plays it; tools/sounds_unloading.py builds the files and mixes
//! what `ul_write_cues` here writes: this is the only schedule). Every time is taken from strike/unloading.rs's clock:
//! none is kept here. All of them follow the player (`at: None`): the game plays such a voice dead centre, so a level
//! here is what is heard; what is far off is the far take of its sound, late by the distance.
//!
//! The player may be anywhere up to 1,000 blocks from the last chunk, and may be carried to it (src/void.rs), so each
//! part is worked out as it comes due (a stage: `stage`), for wherever they are by then (`live`):
//!
//!   scan        at 0: the scan, its twelfth pulse on `UL_SCAN`
//!   drop        with `drop_sub`, their blow on `UL_SCAN`: the world lets go (two files: two voices carry more than one)
//!   horizon     `HORIZON_AT`: the far land going, under the slabs
//!   slab_*      (`slabs`) the great squares of far land nearest the player, as each goes: `_near` beside them, `_mid`,
//!               `_far` by the distance, late by it; never two within `SLAB_GAP`
//!   land        `LAND_AT`: the real chunks that have no cue of their own, quieter the further off
//!   tear1-5     (`window`, a second of the schedule a stage) a real chunk within `REACH` of the player, its blow
//!               `LEAD` into the file: the nearest first, louder nearer, never two within `GAP`, no take twice running
//!   thud1-3     the same further off (to `THUD_REACH`), late by the distance, never two within `THUD_GAP`
//!   sky1-3      a plate of the sky over the player coming down (the pass's ul_sky_when), `SKY_GAP` apart
//!   ring1-4     the first seven of the eight round the last, a step lower and louder each time; `ring_far` far off
//!   last        the eighth, with `last_sub`; `last_far` far off
//!   hold        `HOLD_LEAD` before `UL_T1`: the last chunk in the void, nothing else until the reload
//!   reload      on `UL_RELOAD`: the world arriving back
//!   finale      on `FINALE_AT` (`UL_FIN`, the reload's end): the wave running in from the horizon, gathered into the seat (no beats)
//!   seat        with `seat_sub`, on `SEAT_AT` (`UL_FIN_GO + UL_FIN_RUN`): the last hit; `seat_far` far off, a little late
//!   chime       on `SEAT_AT` (`CHIME_LEAD` into its file): the scan's chime answered as the wave closes on the aimed block, at full from anywhere
//!   done        on `DONE_AT` (a moment after the seat, as the wall of light leaves): the end's own sound, at full from anywhere
//!   pass        as that wall reaches the player (`pass_after` their distance from the last chunk): its air going by, their land back on
//! The void's own (`unloading.caught`, a player caught and carried) is src/void.rs's.
use super::unloading::{UL_FIN, UL_FIN_GO, UL_FIN_RUN, UL_RC, UL_RELOAD, UL_SCAN, UL_T0, UL_T1, ul_h, ul_tile, ul_when};
use super::*;
use std::cell::RefCell;
use std::rc::Rc;

/// A hit's blow is this far into its file; the finale's wave begins this far into its.
const LEAD: f32 = 0.06;
const FINALE_LEAD: f32 = 0.06;
/// When the finale's wave plays (the reload's end), and when it seats: the strike's last hit. The seat's far take is
/// late by the distance, but never more than `SEAT_LATE` (it is over by the strike's end).
pub(super) const FINALE_AT: f32 = UL_FIN;
pub(super) const SEAT_AT: f32 = UL_FIN_GO + UL_FIN_RUN;
const SEAT_LATE: f32 = 0.4;
/// When the world checks out (the last scan leaves the seat): its own sound, heard the same from anywhere.
pub(super) const DONE_AT: f32 = SEAT_AT + 0.1;
/// The wall of light that leaves then (the pass's `ul_swp_at`: `SWP_A * (exp(SWP_K * s) - 1)` blocks out s seconds on)
/// reaches the player `pass_after` their distance: its own sound (`pass`), its moment `PASS_LEAD` into a file `PASS_LEN` long.
const SWP_A: f32 = 80.0;
const SWP_K: f32 = 1.4;
const PASS_LEAD: f32 = 0.4;
const PASS_LEN: f32 = 2.6;
/// The chime on the seat, as the inward wave closes on the aimed block: its note `CHIME_LEAD` into a file `CHIME_LEN` long.
const CHIME_LEAD: f32 = 0.6;
const CHIME_LEN: f32 = 2.6;
/// When the long ones start.
const HORIZON_AT: f32 = UL_SCAN + 0.1;
const LAND_AT: f32 = UL_T0 - 0.4;
const HOLD_LEAD: f32 = 0.3;
/// Sound's speed (blocks a second), and the most a sound is ever late (the picture is not left behind).
const SPEED: f32 = 343.0;
const LATE: f32 = 1.5;
/// The far take of what happens at the last chunk: none of it within `FAR0` blocks, all of it past `FAR1`.
const FAR0: f32 = 250.0;
const FAR1: f32 = 600.0;
/// Tears: for a chunk within `REACH` chunks of the player (middle to where they stand), `TEAR_VOL` within `FULL`,
/// `FAR_DB` under that at the reach; never two within `GAP` seconds.
const REACH: f32 = 5.0;
const FULL: f32 = 1.5;
const FAR_DB: f32 = -12.0;
const TEAR_VOL: f32 = 0.72;
const GAP: f32 = 0.45;
/// Thuds: for a chunk past that and within `THUD_REACH` chunks, `THUD_VOL` falling to `THUD_VOL_FAR`; never two within
/// `THUD_GAP`, none within `THUD_CLEAR` of a tear.
const THUD_REACH: f32 = 30.0;
const THUD_VOL: f32 = 0.5;
const THUD_VOL_FAR: f32 = 0.25;
const THUD_GAP: f32 = 0.6;
const THUD_CLEAR: f32 = 0.2;
/// The sky's plates: how near the player (chunks), how far apart (s), the volume at the reach and overhead.
const SKY_REACH: f32 = 6.5;
const SKY_GAP: f32 = 1.4;
const SKY_VOL0: f32 = 0.5;
const SKY_VOL1: f32 = 0.75;
/// The slabs: far land's squares within `SLAB_REACH` blocks of the player (to the square's edge), never two heard
/// within `SLAB_GAP`, `SLAB_MOST` at most; beside the player within `SLAB_NEAR`, the far take past `SLAB_FAR`.
const SLAB_REACH: f32 = 1300.0;
const SLAB_GAP: f32 = 0.55;
const SLAB_MOST: usize = 14;
const SLAB_NEAR: f32 = 120.0;
const SLAB_FAR: f32 = 450.0;
/// The first seven of the eight round the last, in the order they go: the take of each, the first's pitch and how much
/// lower each next one is, the first's volume (dB) and how much louder each next one is.
const RING_TAKES: [u8; 7] = [1, 2, 3, 4, 1, 2, 3];
const RING_PITCH0: f32 = 1.12;
const RING_PITCH_STEP: f32 = 0.035;
const RING_DB0: f32 = -3.2;
const RING_DB_STEP: f32 = 0.5;
/// How much of that the far take plays at (seven of them roll into each other).
const RING_FAR: f32 = 0.8;

fn gain(db: f32) -> f32 {
    10f32.powf(db / 20.0)
}
fn smooth(x: f32) -> f32 {
    let x = x.clamp(0.0, 1.0);
    x * x * (3.0 - 2.0 * x)
}
/// How late a sound from `d` blocks off is.
fn late(d: f32) -> f32 {
    (d / SPEED).min(LATE)
}
/// How long after it leaves the wall of light is `d` blocks out (no later than the horizon's 2 s).
fn pass_after(d: f32) -> f32 {
    ((1.0 + d / SWP_A).ln() / SWP_K).min(2.0)
}
/// Where the player is now, or was as it fired if the game can't say.
fn live(me: [f64; 3]) -> [f64; 3] {
    crate::sdk::game::get_player().map_or(me, |p| [p.x, p.y, p.z])
}
/// Where `p` is from the last chunk's low corner, in chunks, and how far from its middle, in blocks.
fn place(cc: (i32, i32), p: [f64; 3]) -> (f32, f32, f32) {
    let (x, z) = ((p[0] / 16.0 - f64::from(cc.0)) as f32, (p[2] / 16.0 - f64::from(cc.1)) as f32);
    (x, z, (x - 0.5).hypot(z - 0.5) * 16.0)
}
/// How much of the near take and of the far take of what happens at the last chunk is heard `d` blocks from it (the
/// two are the same sound: they cross by power).
fn tiers(d: f32) -> (f32, f32) {
    let w = smooth((d - FAR0) / (FAR1 - FAR0)) * std::f32::consts::FRAC_PI_2;
    (w.cos(), w.sin())
}
fn play(ev: &mut Vec<(f32, Act)>, t: f32, name: &str, volume: f32, pitch: f32) {
    if volume >= 0.05 {
        ev.push((t.max(0.0), Act::Sound { event: format!("orbital:unloading.{name}"), at: None, volume: volume.min(1.0), pitch }));
    }
}
/// Part of the schedule worked out when it is due (at `at`, a little before its first sound).
fn stage(at: f32, f: impl FnOnce(&mut Vec<(f32, Act)>) + 'static) -> (f32, Act) {
    let job = move || {
        let mut ev = Vec::new();
        f(&mut ev);
        ev.sort_by(|a, b| a.0.total_cmp(&b.0));
        ev
    };
    (at.max(0.0), Act::Later(Box::new(job)))
}

/// The sky's plates over the real chunks (the pass's ul_sky_when): (the second it goes, its tile), a plate two chunks
/// a side, in the order they go.
fn sky_plates(seed: u32) -> Vec<(f32, i32, i32)> {
    let r = UL_RC.ceil() as i32 + 2;
    let mut out: Vec<(f32, i32, i32)> = Vec::new();
    for j in -r..=r {
        for i in -r..=r {
            let (l, qi, qj, d) = ul_tile(i, j, 1);
            if l != 1 || d > UL_RC || out.iter().any(|o| (o.1, o.2) == (qi, qj)) {
                continue;
            }
            let u = 1.0 - (d / UL_RC).powf(1.0 / super::unloading::UL_P);
            out.push(((UL_T0 + 0.35 + (UL_T1 - 0.9 - UL_T0) * u + 0.8 * (ul_h(qi, qj, seed, 16 + 7) - 0.5)).min(UL_T1 - 0.4), qi, qj));
        }
    }
    out.sort_by(|a, b| a.0.total_cmp(&b.0).then(a.1.cmp(&b.1)).then(a.2.cmp(&b.2)));
    out
}

/// A slab to play: when it is heard, how far the square's edge is from the player (blocks), its square.
#[derive(Clone, Copy, Debug)]
struct Slab {
    t: f32,
    d: f32,
    l: i32,
    qi: i32,
    qj: i32,
}
/// The slabs for a player at `p`: the far land's squares (the pass's tiles of 2, 4 and 8 chunks) nearest them, each
/// heard as it goes (late by the distance), the nearest taken first while there is room (`SLAB_GAP`, `SLAB_MOST`); in
/// time order.
fn slabs(seed: u32, cc: (i32, i32), p: [f64; 3]) -> Vec<Slab> {
    let (px, pz, _) = place(cc, p);
    let mut cand: Vec<Slab> = Vec::new();
    for l in 1..=3 {
        let side = (1 << l) as f32;
        let reach = (SLAB_REACH / 16.0 / side).ceil() as i32 + 1;
        let (ci, cj) = ((px / side).floor() as i32, (pz / side).floor() as i32);
        crate::meter::spend(200 * (2 * reach as u64 + 1).pow(2));
        for qj in cj - reach..=cj + reach {
            for qi in ci - reach..=ci + reach {
                let (i, j) = (qi << l, qj << l);
                if ul_tile(i, j, 0).0 != l {
                    continue;
                }
                let (x0, z0) = (i as f32, j as f32);
                let d = (px - px.clamp(x0, x0 + side)).hypot(pz - pz.clamp(z0, z0 + side)) * 16.0;
                if d <= SLAB_REACH {
                    cand.push(Slab { t: ul_when(i, j, seed).out + late(d), d, l, qi, qj });
                }
            }
        }
    }
    cand.sort_by(|a, b| a.d.total_cmp(&b.d).then(a.t.total_cmp(&b.t)).then(a.l.cmp(&b.l)).then(a.qi.cmp(&b.qi)).then(a.qj.cmp(&b.qj)));
    let mut took: Vec<Slab> = Vec::new();
    for c in cand {
        if took.len() >= SLAB_MOST {
            break;
        }
        if took.iter().all(|o| (c.t - o.t).abs() >= SLAB_GAP) {
            took.push(c);
        }
    }
    took.sort_by(|a, b| a.t.total_cmp(&b.t));
    took
}
fn play_slabs(ev: &mut Vec<(f32, Act)>, seed: u32, cc: (i32, i32), p: [f64; 3]) {
    for (n, s) in slabs(seed, cc, p).iter().enumerate() {
        let (tier, volume) = if s.d < SLAB_NEAR {
            ("near", 1.0 - 0.3 * s.d / SLAB_NEAR)
        } else if s.d < SLAB_FAR {
            ("mid", 0.75 - 0.3 * (s.d - SLAB_NEAR) / (SLAB_FAR - SLAB_NEAR))
        } else {
            ("far", 0.65 - 0.35 * (s.d - SLAB_FAR) / (SLAB_REACH - SLAB_FAR))
        };
        play(ev, s.t - LEAD, &format!("slab_{tier}{}", 1 + n % 2), volume, 0.9 + 0.2 * ul_h(s.qi, s.qj, seed, 26 + s.l as u32));
    }
}

/// What the windows remember of each other: when the last tears, thuds and plates were heard, and their last takes.
#[derive(Default)]
struct Heard {
    tears: Vec<f32>,
    thuds: Vec<f32>,
    sky: Vec<f32>,
    tear_take: u32,
    thud_take: u32,
    sky_n: u32,
}
/// A second of the real chunks going (from `w`), for a player at `p`: a tear for each chunk near them and a thud for
/// each further off, the nearest first while there is room, and the sky's plates over them.
fn window(ev: &mut Vec<(f32, Act)>, h: &mut Heard, w: f32, seed: u32, cc: (i32, i32), p: [f64; 3], real: &[(i32, i32, f32)]) {
    let (px, pz, _) = place(cc, p);
    let mut cand: Vec<(f32, f32, i32, i32)> = real.iter().filter(|c| c.2 >= w && c.2 < w + 1.0 && c.0.abs().max(c.1.abs()) > 1).map(|&(i, j, t)| ((i as f32 + 0.5 - px).hypot(j as f32 + 0.5 - pz), t, i, j)).collect();
    cand.sort_by(|a, b| a.0.total_cmp(&b.0).then(a.1.total_cmp(&b.1)).then(a.2.cmp(&b.2)).then(a.3.cmp(&b.3)));
    let (mut tears, mut thuds): (Vec<(f32, f32, i32, i32)>, Vec<(f32, f32, i32, i32)>) = (Vec::new(), Vec::new());
    for (d, t, i, j) in cand {
        if d <= REACH {
            if h.tears.iter().all(|o| (t - o).abs() >= GAP) {
                h.tears.push(t);
                tears.push((t, d, i, j));
            }
        } else if d <= THUD_REACH {
            let at = t + late(d * 16.0);
            if h.thuds.iter().all(|o| (at - o).abs() >= THUD_GAP) && h.tears.iter().all(|o| (at - o).abs() >= THUD_CLEAR) {
                h.thuds.push(at);
                thuds.push((at, d, i, j));
            }
        }
    }
    tears.sort_by(|a, b| a.0.total_cmp(&b.0));
    for (t, d, i, j) in tears {
        let mut take = 1 + ((ul_h(i, j, seed, 21) * 5.0) as u32).min(4);
        if take == h.tear_take {
            take = take % 5 + 1;
        }
        h.tear_take = take;
        play(ev, t - LEAD, &format!("tear{take}"), TEAR_VOL * gain(FAR_DB * ((d - FULL) / (REACH - FULL)).clamp(0.0, 1.0)), 0.9 + 0.2 * ul_h(i, j, seed, 22));
    }
    thuds.sort_by(|a, b| a.0.total_cmp(&b.0));
    for (at, d, i, j) in thuds {
        let mut take = 1 + ((ul_h(i, j, seed, 27) * 3.0) as u32).min(2);
        if take == h.thud_take {
            take = take % 3 + 1;
        }
        h.thud_take = take;
        play(ev, at - LEAD, &format!("thud{take}"), THUD_VOL + (THUD_VOL_FAR - THUD_VOL) * ((d - REACH) / (THUD_REACH - REACH)).clamp(0.0, 1.0), 0.9 + 0.2 * ul_h(i, j, seed, 28));
    }
    // the sky's plates over the player, the nearest first, well apart
    let mut sk: Vec<(f32, f32, i32, i32)> = sky_plates(seed).into_iter().filter(|s| s.0 >= w && s.0 < w + 1.0).map(|(t, qi, qj)| (((2 * qi) as f32 + 1.0 - px).hypot((2 * qj) as f32 + 1.0 - pz), t, qi, qj)).collect();
    sk.sort_by(|a, b| a.0.total_cmp(&b.0).then(a.1.total_cmp(&b.1)).then(a.2.cmp(&b.2)).then(a.3.cmp(&b.3)));
    for (d, t, qi, qj) in sk {
        if d <= SKY_REACH && h.sky.iter().all(|o| (t - o).abs() >= SKY_GAP) {
            h.sky.push(t);
            h.sky_n += 1;
            play(ev, t - LEAD, &format!("sky{}", 1 + h.sky_n % 3), SKY_VOL1 + (SKY_VOL0 - SKY_VOL1) * (d / SKY_REACH).min(1.0), 0.9 + 0.22 * ul_h(qi, qj, seed, 25));
        }
    }
    for v in [&mut h.tears, &mut h.thuds, &mut h.sky] {
        v.retain(|&o| o > w - 2.0);
    }
}

/// The eight round the last, one at a time, and the hold after them, for a player `d` blocks from the last chunk:
/// near, the blows themselves; far off, their far takes, late.
fn eight(ev: &mut Vec<(f32, Act)>, seed: u32, d: f32, real: &[(i32, i32, f32)]) {
    let (near, far) = tiers(d);
    for (k, &(i, j, t)) in real.iter().filter(|c| c.0.abs().max(c.1.abs()) == 1).enumerate().take(8) {
        if k == 7 {
            play(ev, t - LEAD, "last", near, 1.0);
            play(ev, t - LEAD, "last_sub", near, 1.0);
            play(ev, t - LEAD + late(d), "last_far", far, 1.0);
        } else {
            let pitch = RING_PITCH0 - RING_PITCH_STEP * k as f32 + 0.02 * (ul_h(i, j, seed, 23) - 0.5);
            let v = gain(RING_DB0 + RING_DB_STEP * k as f32);
            play(ev, t - LEAD, &format!("ring{}", RING_TAKES[k]), v * near, pitch);
            play(ev, t - LEAD + late(d), "ring_far", RING_FAR * v * far, pitch);
        }
    }
    play(ev, UL_T1 - HOLD_LEAD, "hold", 1.0, 1.0);
}

/// Every sound of a strike of `laser`: `real` its real chunks ((i, j) from the last chunk's and the second each goes,
/// in the order they go), `cc` the last chunk's index, `me` where the player stood as it fired (the world's blocks).
/// Sorted by time; most of it stages, each worked out as it comes due for wherever the player is then. The void's own
/// (a player caught and carried) are src/void.rs's.
pub(super) fn ul_cues(laser: &'static Laser, seed: u32, cc: (i32, i32), me: [f64; 3], real: &[(i32, i32, f32)]) -> Vec<(f32, Act)> {
    let _ = laser;
    let mut ev: Vec<(f32, Act)> = Vec::new();
    let d = place(cc, me).2;
    // the scan (quieter a long way from the target), the world letting go (heard everywhere: all of it goes), the horizon
    play(&mut ev, 0.0, "scan", 1.0 - 0.3 * smooth((d - 300.0) / 700.0), 1.0);
    play(&mut ev, UL_SCAN - LEAD, "drop", 1.0, 1.0);
    play(&mut ev, UL_SCAN - LEAD, "drop_sub", 1.0, 1.0);
    play(&mut ev, HORIZON_AT, "horizon", 1.0, 1.0);
    ev.push(stage(UL_SCAN + 0.05, move |ev| play_slabs(ev, seed, cc, live(me))));
    ev.push(stage(LAND_AT - 0.2, move |ev| play(ev, LAND_AT, "land", 1.0 - 0.15 * smooth((place(cc, live(me)).2 - 200.0) / 600.0), 1.0)));
    // the real chunks, a second a stage
    let real: Rc<Vec<(i32, i32, f32)>> = Rc::new(real.to_vec());
    let heard = Rc::new(RefCell::new(Heard::default()));
    let mut w = UL_T0 - 0.7;
    while w < UL_T1 - 2.8 + 0.01 {
        let (real, heard) = (real.clone(), heard.clone());
        ev.push(stage(w - 0.3, move |ev| window(ev, &mut heard.borrow_mut(), w, seed, cc, live(me), &real)));
        w += 1.0;
    }
    ev.push(stage(UL_T1 - 2.4 - 0.3, move |ev| eight(ev, seed, place(cc, live(me)).2, &real)));
    // the world back, and seated
    play(&mut ev, UL_RELOAD - LEAD, "reload", 1.0, 1.0);
    play(&mut ev, FINALE_AT - FINALE_LEAD, "finale", 1.0, 1.0);
    ev.push(stage(SEAT_AT - 0.5, move |ev| {
        let d = place(cc, live(me)).2;
        let (near, far) = tiers(d);
        play(ev, SEAT_AT - LEAD, "seat", near, 1.0);
        play(ev, SEAT_AT - LEAD, "seat_sub", near, 1.0);
        play(ev, SEAT_AT - LEAD + late(d).min(SEAT_LATE), "seat_far", far, 1.0);
        // (beside the aimed block the burst itself is the wall: less of its passing there)
        play(ev, DONE_AT + pass_after(d) - PASS_LEAD, "pass", 0.4 + 0.6 * smooth((d - 8.0) / 50.0), 1.0);
    }));
    play(&mut ev, SEAT_AT - CHIME_LEAD, "chime", 1.0, 1.0);
    play(&mut ev, DONE_AT - LEAD, "done", 1.0, 1.0);
    ev.sort_by(|a, b| a.0.total_cmp(&b.0));
    ev
}

#[cfg(test)]
mod tests {
    use super::super::unloading::{UL_LEN, ul_real};
    use super::*;

    const SEEDS: [u32; 6] = [1, 37, 123, 500, 777, 997];
    /// Where the player stands, from the last chunk's low corner (blocks): on it, 60 and 104 off, beside it, askew,
    /// and far off: 300, 500 and 800 blocks.
    const PLACES: [[f64; 2]; 10] = [[8.0, 8.0], [68.0, 8.0], [8.0, -52.0], [112.0, 8.0], [-40.0, 70.0], [30.0, 30.0], [20.0, 96.0], [308.0, 8.0], [-340.0, 380.0], [8.0, 808.0]];
    const CC: (i32, i32) = (3, -7);

    fn laser() -> &'static Laser {
        crate::lasers::LASERS.iter().find(|l| l.key == "unloading").expect("the unloading")
    }
    fn me(p: [f64; 2]) -> [f64; 3] {
        [f64::from(CC.0 * 16) + p[0], 65.0, f64::from(CC.1 * 16) + p[1]]
    }
    fn away(p: [f64; 2]) -> f32 {
        ((p[0] - 8.0).hypot(p[1] - 8.0)) as f32
    }
    /// A strike's cues: (seconds, event, volume, pitch), every stage worked out in the order it comes due, the player
    /// where `at` puts them by then (none: where they stood as it fired).
    fn cues_as(seed: u32, p: [f64; 2], at: Option<&dyn Fn(f32) -> [f64; 2]>) -> Vec<(f32, String, f32, f32)> {
        let mut ev = ul_cues(laser(), seed, CC, me(p), &ul_real(seed));
        let mut out = Vec::new();
        while !ev.is_empty() {
            let k = (0..ev.len()).min_by(|&a, &b| ev[a].0.total_cmp(&ev[b].0)).unwrap();
            let (t, a) = ev.remove(k);
            match a {
                Act::Sound { event, at, volume, pitch } => {
                    assert!(at.is_none(), "{event} follows the player");
                    out.push((t, event, volume, pitch));
                }
                Act::Later(job) => {
                    if let Some(at) = at {
                        let q = me(at(t));
                        crate::sdk::fake::with(|w| w.player = Some(crate::sdk::game::Player { x: q[0], y: q[1], z: q[2], yaw: 0.0, pitch: 0.0, health: 20.0, food: 20, dimension: "minecraft:overworld".into() }));
                    }
                    let got = job();
                    crate::sdk::fake::with(|w| w.player = None);
                    assert!(got.iter().all(|e| e.0 >= t - 1e-3), "a stage at {t} gives a sound before it");
                    ev.extend(got);
                }
                _ => panic!("a cue that isn't a sound"),
            }
        }
        out.sort_by(|a, b| a.0.total_cmp(&b.0));
        out
    }
    fn cues(seed: u32, p: [f64; 2]) -> Vec<(f32, String, f32, f32)> {
        cues_as(seed, p, None)
    }
    fn of<'a>(c: &'a [(f32, String, f32, f32)], kind: &str) -> Vec<&'a (f32, String, f32, f32)> {
        c.iter().filter(|e| e.1.starts_with(&format!("orbital:unloading.{kind}"))).collect()
    }
    fn root() -> std::path::PathBuf {
        std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("../orbital-sounds/assets/orbital")
    }
    /// A file's length in seconds, from its last Ogg page's granule position (44.1 kHz).
    fn len_of(name: &str) -> f32 {
        let b = std::fs::read(root().join(format!("sounds/unloading/{name}.ogg"))).unwrap_or_else(|_| panic!("{name} has no file"));
        let i = (0..b.len() - 14).rev().find(|&i| &b[i..i + 4] == b"OggS").expect("an Ogg page");
        u64::from_le_bytes(b[i + 6..i + 14].try_into().unwrap()) as f32 / 44_100.0
    }
    fn all() -> impl Iterator<Item = (u32, [f64; 2])> {
        SEEDS.into_iter().flat_map(|s| PLACES.into_iter().map(move |p| (s, p)))
    }

    /// Every one this laser's own (no other laser's event), following the player, its volume one the game plays as it
    /// is and its pitch within what the files were built for; the long ones once each; the plan itself in time order.
    #[test]
    fn ul_cues_are_sorted_and_its_own() {
        for (seed, p) in all() {
            let plan = ul_cues(laser(), seed, CC, me(p), &ul_real(seed));
            assert!(plan.windows(2).all(|w| w[0].0 <= w[1].0), "seed {seed} {p:?}: the plan in time order");
            let c = cues(seed, p);
            for (t, event, v, pitch) in &c {
                assert!(event.starts_with("orbital:unloading."), "{event}: another laser's sound");
                assert!(*t >= 0.0 && *v >= 0.05 && *v <= 1.0, "{event} at {t}: volume {v}");
                assert!((0.85..=1.15).contains(pitch), "{event}: pitch {pitch}");
            }
            for long in ["scan", "drop", "drop_sub", "horizon", "land", "hold", "reload", "finale"] {
                assert_eq!(c.iter().filter(|e| e.1 == format!("orbital:unloading.{long}")).count(), 1, "{long}");
            }
        }
    }

    /// Every event is in sounds.json with its file and a subtitle, and every file is over by the strike's end as it
    /// is cued (a file at pitch p lasts 1 / p as long); the void's catch too, at the latest it can come.
    #[test]
    fn ul_every_cue_has_its_file_and_ends_by_the_end() {
        let events = std::fs::read_to_string(root().join("sounds.json")).unwrap();
        let lang = std::fs::read_to_string(root().join("../../../orbital-laser-mod/assets/orbital/lang/en_us.json")).unwrap();
        let mut played: std::collections::BTreeSet<String> = Default::default();
        for (seed, p) in all() {
            for (t, event, _, pitch) in cues(seed, p) {
                let name = event.strip_prefix("orbital:unloading.").unwrap();
                assert!(events.contains(&format!("\"unloading.{name}\"")) && events.contains(&format!("\"orbital:unloading/{name}\"")), "{name} not in sounds.json");
                assert!(lang.contains(&format!("\"subtitles.orbital.unloading.{name}\"")), "{name} has no subtitle");
                let end = t + len_of(name) / pitch;
                assert!(len_of(name) > 0.5 && end <= UL_LEN, "seed {seed} {p:?}: {name} at {t} ends at {end}");
                played.insert(name.to_string());
            }
        }
        // (src/void.rs plays the catch at pitch 1, until the reload at the latest)
        let void = include_str!("../void.rs");
        assert!(void.contains("\"orbital:unloading.caught\"") && !void.contains("orbital:fold."), "the void's catch is this laser's own");
        assert!(events.contains("\"unloading.caught\"") && lang.contains("\"subtitles.orbital.unloading.caught\""));
        assert!(void.contains("(\"orbital:unloading.caught\".into(), 0.9, 1.0)"), "the catch's volume and pitch are what the file was built for");
        assert!(UL_RELOAD + len_of("caught") <= UL_LEN, "the catch ends at {}", UL_RELOAD + len_of("caught"));
        // (nothing in the folder that no cue plays, and every file played somewhere)
        played.insert("caught".into());
        for f in std::fs::read_dir(root().join("sounds/unloading")).unwrap() {
            let f = f.unwrap().file_name().into_string().unwrap();
            assert!(played.contains(f.trim_end_matches(".ogg")), "{f} is no sound of it");
        }
        assert_eq!(played.len(), 40);
    }

    /// The tears: never two together, only for chunks near the player, louder nearer, no take twice running, each on
    /// its chunk's tick; the thuds for chunks further off, late, well apart; the sky's plates ones that really go
    /// then; far from all of it, none of them.
    #[test]
    fn ul_tears_are_near_and_thuds_are_far() {
        for (seed, p) in all() {
            let real = ul_real(seed);
            let c = cues(seed, p);
            let (tears, thuds, sky) = (of(&c, "tear"), of(&c, "thud"), of(&c, "sky"));
            assert!(tears.windows(2).all(|w| w[1].0 - w[0].0 >= GAP - 1e-4 && w[0].1 != w[1].1), "seed {seed} {p:?}: two tears together, or one take twice");
            assert!(thuds.windows(2).all(|w| w[1].0 - w[0].0 >= THUD_GAP - 1e-4 && w[0].1 != w[1].1), "seed {seed} {p:?}: two thuds together");
            assert!(tears.iter().all(|e| e.2 >= TEAR_VOL * gain(FAR_DB) - 1e-4 && e.2 <= TEAR_VOL + 1e-4 && real.iter().any(|r| (r.2 - LEAD - e.0).abs() < 1e-4)), "a tear for a chunk that doesn't go then");
            assert!(thuds.iter().all(|e| e.2 >= THUD_VOL_FAR - 1e-4 && e.2 <= THUD_VOL + 1e-4 && e.0 > UL_T0 - 0.7));
            assert!(tears.iter().chain(&thuds).all(|e| e.0 < UL_T1 - 2.8 + LATE));
            let plates = sky_plates(seed);
            assert!(sky.windows(2).all(|w| w[1].0 - w[0].0 >= SKY_GAP - 1e-4 && w[0].1 != w[1].1), "seed {seed} {p:?}: plates together");
            assert!(sky.iter().all(|e| plates.iter().any(|pl| (pl.0 - LEAD - e.0).abs() < 1e-4) && e.2 >= SKY_VOL0 - 1e-6 && e.2 <= SKY_VOL1 + 1e-6));
            if away(p) <= 112.0 {
                assert!(tears.len() >= 8 && sky.len() >= 3 && thuds.len() >= 6, "seed {seed} {p:?}: {} tears, {} thuds, {} plates", tears.len(), thuds.len(), sky.len());
                assert!(tears.iter().any(|e| e.2 > 0.8 * TEAR_VOL), "seed {seed} {p:?}: no tear close by");
            } else if away(p) > 700.0 {
                assert!(tears.is_empty() && thuds.is_empty() && sky.is_empty(), "seed {seed} {p:?}: a chunk's sound 800 blocks off");
            }
        }
        // (the player's own chunk, when it is one of them, is at full volume)
        let c = cues(37, [68.0, 8.0]);
        let own = ul_real(37).iter().find(|r| (r.0, r.1) == (4, 0)).unwrap().2;
        assert!(of(&c, "tear").iter().any(|e| (e.0 - (own - LEAD)).abs() < 1e-4 && e.2 > TEAR_VOL - 1e-4), "their own chunk's tear");
    }

    /// The slabs: the far land's squares nearest the player, each as it goes and late by the distance, well apart,
    /// the takes in turn; beside a player far out they are the near take at its fullest, for one on the last chunk
    /// only the mid and far ones.
    #[test]
    fn ul_slabs_are_the_far_land_nearest_the_player() {
        for (seed, p) in all() {
            let s = slabs(seed, CC, me(p));
            assert!((5..=SLAB_MOST).contains(&s.len()), "seed {seed} {p:?}: {} slabs", s.len());
            assert!(s.windows(2).all(|w| w[1].t - w[0].t >= SLAB_GAP - 1e-4), "seed {seed} {p:?}: slabs together");
            for q in &s {
                let w = ul_when(q.qi << q.l, q.qj << q.l, seed);
                assert!(!w.real && (q.t - w.out - late(q.d)).abs() < 1e-4 && q.d <= SLAB_REACH && q.t < UL_T0 + 0.3 + LATE, "{q:?}");
            }
            let c = cues(seed, p);
            let played = of(&c, "slab_");
            assert_eq!(played.len(), s.len());
            assert!(played.windows(2).all(|w| w[0].1[w[0].1.len() - 1..] != w[1].1[w[1].1.len() - 1..]), "seed {seed}: the takes in turn");
            let near = played.iter().filter(|e| e.1.contains("slab_near")).count();
            if away(p) < 20.0 {
                assert_eq!(near, 0, "seed {seed} {p:?}: far land beside one on the last chunk");
            } else if away(p) > 280.0 {
                assert!(near >= 2 && played.iter().any(|e| e.1.contains("slab_near") && e.2 > 0.99), "seed {seed} {p:?}: {near} slabs beside them");
            }
        }
    }

    /// The eight round the last: one blow each on its tick, lower and louder each time, no take twice running, the
    /// eighth with its boom at full volume; far off their far takes, late by the distance; in between both, crossing.
    #[test]
    fn ul_the_eight_round_the_last_rise_to_the_heaviest() {
        for (seed, p) in all() {
            let ring: Vec<f32> = ul_real(seed).iter().filter(|c| c.0.abs().max(c.1.abs()) == 1).map(|c| c.2).collect();
            assert_eq!(ring.len(), 8);
            let c = cues(seed, p);
            let d = away(p);
            let (near, far) = tiers(d);
            let r: Vec<&(f32, String, f32, f32)> = of(&c, "ring").into_iter().filter(|e| !e.1.ends_with("ring_far")).collect();
            let rf = of(&c, "ring_far");
            if near >= 0.1 {
                assert_eq!(r.len(), 7, "seed {seed} {p:?}");
                assert!(r.iter().zip(&ring).all(|(e, t)| (e.0 - (t - LEAD)).abs() < 1e-4), "seed {seed}: on their ticks");
                assert!(r.windows(2).all(|w| w[1].2 > w[0].2 && w[1].1 != w[0].1 && w[1].3 < w[0].3), "seed {seed}: louder and lower each time, no take twice");
                for name in ["last", "last_sub"] {
                    let e = c.iter().find(|e| e.1 == format!("orbital:unloading.{name}")).unwrap();
                    assert!((e.0 - (ring[7] - LEAD)).abs() < 1e-4 && (e.2 - near).abs() < 1e-5 && e.3 == 1.0 && e.2 > r[6].2, "seed {seed}: {name}");
                }
            }
            if far >= 0.1 {
                assert_eq!(rf.len(), 7, "seed {seed} {p:?}");
                assert!(rf.iter().zip(&ring).all(|(e, t)| (e.0 - (t - LEAD + late(d))).abs() < 1e-4) && rf.windows(2).all(|w| w[1].2 > w[0].2 && w[1].3 < w[0].3));
                let e = c.iter().find(|e| e.1 == "orbital:unloading.last_far").unwrap();
                assert!((e.0 - (ring[7] - LEAD + late(d))).abs() < 1e-4 && (e.2 - far).abs() < 1e-5);
            }
            assert!(near >= 0.1 || far >= 0.99);
        }
        assert_eq!(tiers(60.0), (1.0, 0.0));
        assert!(tiers(800.0).0 < 1e-6 && tiers(800.0).1 > 0.999 && (late(800.0) - 1.5).abs() < 1e-6 && late(300.0) < 0.9);
    }

    /// The shape: the scan runs into the drop; each long sound hands over to the next under it up to the eighth; then
    /// the hold is held (nothing starts between the eighth's far take and the reload); the reload breaks it, the
    /// finale's wave starts on the reload's end and runs to the seat, the last thing cued: near, the seat and its
    /// boom on `SEAT_AT`; far off, its far take, a little late.
    #[test]
    fn ul_it_builds_holds_and_comes_back() {
        for (seed, p) in all() {
            let c = cues(seed, p);
            let span = |name: &str| {
                let e = c.iter().find(|e| e.1 == format!("orbital:unloading.{name}")).unwrap();
                (e.0, e.0 + len_of(name))
            };
            let (scan, drop, horizon, land, hold, reload, finale) = (span("scan"), span("drop"), span("horizon"), span("land"), span("hold"), span("reload"), span("finale"));
            assert_eq!(scan.0, 0.0);
            assert!(scan.1 > UL_SCAN + 0.2 && (drop.0 - (UL_SCAN - LEAD)).abs() < 1e-5 && span("drop_sub").0 == drop.0, "the scan runs into the drop");
            assert!(horizon.0 + 0.6 < drop.1 && land.0 + 0.6 < horizon.1 && horizon.1 > UL_T0, "the horizon is in under the drop, the land under the horizon's end");
            assert!(land.1 > UL_T1 - 2.4 && land.1 < UL_T1 - 0.3 && hold.0 < UL_T1, "the land runs into the eight; the hold is in under the eighth");
            let first_back = c.iter().find(|e| e.0 > UL_T1 + LATE + 0.1).unwrap();
            assert!(first_back.1 == "orbital:unloading.reload" && (first_back.0 - (UL_RELOAD - LEAD)).abs() < 1e-5, "seed {seed} {p:?}: {} at {} breaks the hold", first_back.1, first_back.0);
            assert!(hold.1 > UL_RELOAD + 0.3 && hold.1 < UL_RELOAD + 1.5, "the hold ends under the reload");
            assert!(reload.1 > FINALE_AT && (finale.0 - (FINALE_AT - FINALE_LEAD)).abs() < 1e-5 && finale.1 > SEAT_AT && finale.1 < SEAT_AT + 0.5);
            let seats = of(&c, "seat");
            let (near, far) = tiers(away(p));
            assert!(seats.iter().all(|e| e.0 >= SEAT_AT - LEAD - 1e-5 && e.0 <= SEAT_AT - LEAD + SEAT_LATE + 1e-5) && c.iter().all(|e| e.0 <= seats[seats.len() - 1].0 || e.1.ends_with(".done") || e.1.ends_with(".pass")), "the seat is the last thing cued but the end's sound and the wall's passing");
            let pass = of(&c, "pass");
            assert!(pass.len() == 1 && (pass[0].0 - (DONE_AT + pass_after(away(p)) - PASS_LEAD)).abs() < 1e-4 && pass[0].2 >= 0.4, "seed {seed} {p:?}: the wall passes them once, when the picture's does");
            assert_eq!(c.iter().filter(|e| e.1.ends_with(".chime") && (e.0 - (SEAT_AT - CHIME_LEAD)).abs() < 1e-5 && e.2 == 1.0).count(), 1, "the chime on the seat, once, at full");
            assert_eq!(c.iter().filter(|e| e.1.ends_with(".done") && (e.0 - (DONE_AT - LEAD)).abs() < 1e-5 && e.2 == 1.0).count(), 1, "the world checks out, once, at full");
            assert_eq!(seats.iter().filter(|e| !e.1.ends_with("seat_far")).count(), if near >= 0.05 { 2 } else { 0 }, "seed {seed} {p:?}: the seat and its boom");
            assert_eq!(seats.iter().filter(|e| e.1.ends_with("seat_far")).count(), usize::from(far >= 0.05));
        }
    }

    /// The wall of light's law is the pass's.
    #[test]
    fn ul_the_wall_of_light_is_the_pass_s() {
        let src = include_str!("../../shaders/unloading.wgsl");
        assert!(src.contains(&format!("const UL_SWP_A: f32 = {SWP_A:?};")) && src.contains(&format!("const UL_SWP_K: f32 = {SWP_K:?};")));
        assert!(pass_after(0.0) == 0.0 && (pass_after(244.0) - 1.0).abs() < 0.01 && pass_after(5000.0) == 2.0);
    }

    /// One carried in from far off (the void) gets what is near them by then: slabs beside them as their land goes,
    /// then the tears and the eight's own blows at the last chunk, not their far takes.
    #[test]
    fn ul_one_carried_in_hears_what_is_near_them_by_then() {
        let from = [8.0, 808.0];
        let at = |t: f32| [8.0, 8.0 + 800.0 * f64::from(1.0 - ((t - 7.0) / 14.0).clamp(0.0, 1.0))];
        let c = cues_as(37, from, Some(&at));
        assert!(of(&c, "slab_near").len() >= 2);
        assert!(of(&c, "tear").iter().any(|e| e.0 > 21.0) && of(&c, "ring_far").is_empty() && of(&c, "last_far").is_empty());
        assert!(of(&c, "ring").len() == 7 && c.iter().any(|e| e.1 == "orbital:unloading.last" && e.2 == 1.0));
        let stay = cues(37, from);
        assert!(of(&stay, "tear").is_empty() && of(&stay, "ring_far").len() == 7 && stay.iter().any(|e| e.1 == "orbital:unloading.last_far"));
    }

    /// Writes a strike's cues for tools/sounds_unloading.py's `--cues` (`UL_CUES` the file; `CB_SEED`; `UL_ME` the
    /// player's `x z` in blocks from the last chunk's low corner, its middle `8 8`; `UL_CARRY` set: they are carried
    /// to the last chunk from 2 s after their land goes, 56 blocks a second; `UL_CATCH` set: with the void's catch as
    /// their chunk goes): a line `seconds event volume pitch`.
    #[test]
    #[ignore]
    fn ul_write_cues() {
        let seed: u32 = std::env::var("CB_SEED").map_or(37, |v| v.parse().unwrap());
        let p: Vec<f64> = std::env::var("UL_ME").map_or(vec![68.0, 8.0], |v| v.split_whitespace().map(|n| n.parse().unwrap()).collect());
        let p = [p[0], p[1]];
        let (i, j) = (((p[0].floor() as i32) >> 4), ((p[1].floor() as i32) >> 4));
        let t0 = ul_when(i, j, seed).out + 2.0;
        let d = (p[0] - 8.0).hypot(p[1] - 8.0);
        let at = move |t: f32| {
            let u = (f64::from(t - t0) * 56.0 / d.max(1.0)).clamp(0.0, 1.0);
            [p[0] + (8.0 - p[0]) * u, p[1] + (8.0 - p[1]) * u]
        };
        let carried = std::env::var("UL_CARRY").is_ok();
        let mut c = cues_as(seed, p, if carried { Some(&at) } else { None });
        if std::env::var("UL_CATCH").is_ok() {
            // (src/void.rs's catch: some eight ticks after their chunk has gone from under them)
            let w = ul_when(i, j, seed);
            c.push((w.out + if w.real { 0.5 } else { 1.8 }, "orbital:unloading.caught".into(), 0.9, 1.0));
            c.sort_by(|a, b| a.0.total_cmp(&b.0));
        }
        let text: String = c.iter().map(|(t, e, v, pitch)| format!("{t} {e} {v} {pitch}\n")).collect();
        std::fs::write(std::env::var("UL_CUES").unwrap(), text).unwrap();
    }
}
