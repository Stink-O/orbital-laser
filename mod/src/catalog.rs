//! The wheel's plate for each laser: its class, what it leaves, how far it flattens the land and what it does to the
//! player. Plain data, taken from the strikes' own numbers (`strike.rs`, `strike/*.rs`); `diagram.rs` draws the same
//! strikes to scale and reads `flattens` from here, so the two never disagree.
use crate::lasers::LASERS;
use crate::strike;

/// The wheel's classes, in the order the arrows turn through them.
pub const CLASSES: [&str; 5] = ["BEAMS", "ORBIT", "BOMBS", "STORMS", "EARTH"];
const BEAMS: usize = 0;
const ORBIT: usize = 1;
const BOMBS: usize = 2;
const STORMS: usize = 3;
const EARTH: usize = 4;

/// What a strike does to the player, shown as plain words on the plate.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Effect {
    Pushes,
    Carries,
    Swallows,
    Moves,
    Flashing,
}
impl Effect {
    pub fn label(self) -> &'static str {
        match self {
            Effect::Pushes => "PUSHES YOU",
            Effect::Carries => "CARRIES YOU",
            Effect::Swallows => "SWALLOWS YOU",
            Effect::Moves => "MOVES YOU",
            Effect::Flashing => "FLASHING LIGHT",
        }
    }
}

pub struct Entry {
    /// Index into CLASSES.
    pub class: usize,
    /// The plate's facts, as short plain text: what it leaves ("200 wide, 40 deep", "none", "a trench 100 long").
    pub crater: &'static str,
    /// Blocks out from the target that everything standing is flattened (0 if it flattens nothing).
    pub flattens: f32,
    pub effects: &'static [Effect],
}

use Effect::{Carries, Flashing, Moves, Pushes, Swallows};

// What each does to the player, from the code:
// - Pushes: every laser whose plan pushes an `Act::Shove` (lib.rs plays it with KNOCKBACK on): the Nuke, the Rod, the
//   Supercell's finale (storm.rs: 0.7 out, 0.5 up, to 450), the Fold,
//   the Supervolcano, the Carpet Bomb, the World Eater, the Convergence, the Earthquake and the Six Stars.
// - Carries: the Hurricane (carry.rs), the Tsunami (surge.rs) and the Unloading (void.rs), through `world.carry-player`.
// - Swallows: the World Eater (`Catch`).
// - Moves: the Earthquake (eq_ride.rs: the player walks their moving plate).
// - Flashing: the lasers docs/LASERS.md gives a photosensitivity note: the Rod, the Hurricane, the Tsunami, the Fold,
//   the Supervolcano, the Sky Breaks, the Carpet Bomb, the World Eater, the Convergence, the Six Stars and the Colossi.
const NONE: &[Effect] = &[];

/// A laser's entry by its key (`Laser::key`); a key the table does not know gets a default (class EARTH, "?" crater,
/// its `bowl_r` doubled if the caller has it, no effects), so a new laser shows up in the wheel with no UI change.
pub fn entry(key: &str) -> Entry {
    let e = |class: usize, crater: &'static str, flattens: f64, effects: &'static [Effect]| Entry { class, crater, flattens: flattens as f32, effects };
    match key {
        // strike.rs's plan: everything above ground blown away within 44 blocks, 52 for the black hole (`blast_r`)
        "plasma" => e(BEAMS, "64 wide, to bedrock", 44.0, NONE),
        "godly" => e(BEAMS, "56 wide, to bedrock", 44.0, NONE),
        "blackhole" => e(BEAMS, "68 wide, to bedrock", 52.0, NONE),
        // strike.rs's extinction: the land cleared out to 100 (`p.disc(100, ...)`, `clear_above(.., 100, ..)`)
        "meteor" => e(ORBIT, "124 wide, to bedrock", 100.0, NONE),
        // mothership_crater: the blast's discs, 34 round
        "mothership" => e(ORBIT, "44 wide, a trench 100 long", 34.0, NONE),
        // The Downfall flattens nothing round the target itself: its wreck crushes the land under it, its black hole's
        // crater lies where the stern rests (diagram.rs draws both where they lie)
        "downfall" => e(ORBIT, "a wreck 1,120 long", 0.0, NONE),
        "planetkiller" => e(BEAMS, "480 wide, 80 deep", strike::PK_BLAST, NONE),
        "crystalbloom" => e(BEAMS, "176 wide, 28 deep", strike::crystal::CB_BLAST, NONE),
        // everything over the pit goes, nothing past it: the pit's mean radius
        "sinkhole" => e(EARTH, "224 wide, to bedrock", strike::sinkhole::SH_R, NONE),
        "payload" => e(BOMBS, "42 wide, 9 deep", strike::payload::PL_FLAT, NONE),
        "nuke" => e(BOMBS, "200 wide, 40 deep", strike::nuke::NK_FLAT, &[Pushes]),
        "rod" => e(ORBIT, "120 wide, 50 deep", strike::rod::RD_FLAT, &[Pushes, Flashing]),
        // storm.rs's finale: the trees round it blasted out to 95 (`if r < 95.0`)
        "supercell" => e(STORMS, "70 wide, 24 deep", 95.0, &[Pushes]),
        // hurricane.rs: everything built taken out to HU_R_LIFT, nothing past it
        "hurricane" => e(STORMS, "none", strike::hurricane::HU_R_LIFT, &[Carries, Flashing]),
        // tsunami.rs: the swath, TS_HALF each side of the wave's line
        "tsunami" => e(STORMS, "none, a swath 690 wide", strike::tsunami::TS_HALF, &[Carries, Flashing]),
        "fold" => e(EARTH, "530 wide, to bedrock", strike::fold_land::FD_FLAT, &[Pushes, Flashing]),
        // vc_land.rs: the trees felled out to VC_FELLED round the vent
        "supervolcano" => e(EARTH, "560 wide, 90 deep", strike::vc_land::VC_FELLED, &[Pushes, Flashing]),
        "skybreak" => e(ORBIT, "140 wide, 20 deep", skybreak_flat(), &[Flashing]),
        "carpetbomb" => e(BOMBS, "13 craters in a row", carpet_flat(), &[Pushes, Flashing]),
        // we_land.rs's `Hole`: the breach fells the trees out to 120 (`fell: 120.0`)
        "worldeater" => e(EARTH, "holes to bedrock, a trench 50 wide", 120.0, &[Swallows, Pushes, Flashing]),
        "convergence" => e(BEAMS, "168 wide, 42 deep", strike::convergence::CV_FLAT, &[Pushes, Flashing]),
        // nothing flattened: the land is moved, not blown away
        "earthquake" => e(EARTH, "a cliff 54 high", 0.0, &[Moves, Pushes]),
        "sixstars" => e(ORBIT, "a star 340 wide, 40 deep", strike::sixstars::SS_FLAT, &[Pushes, Flashing]),
        "colossi" => e(EARTH, "317 wide, 62 deep", colossi_flat(), &[Flashing]),
        // unloading.rs: every chunk within UL_RC of the last deleted to bedrock (the rim ragged by UL_RAG, about 350
        // across), the last chunk left standing in it; the void carries a player whose chunk goes (KNOCKBACK)
        "unloading" => e(EARTH, "350 wide, to bedrock", f64::from(strike::UL_RC) * 16.0, &[Carries]),
        _ => Entry {
            class: EARTH,
            crater: "?",
            flattens: LASERS.iter().find(|l| l.key == key).map_or(0.0, |l| 2.0 * l.bowl_r as f32),
            effects: NONE,
        },
    }
}

/// The Sky Breaks: sb_hand.rs's bowl (its larger radius, across the hand: SB_BOWL[1] times SB_SC), the earth heaped round
/// it out to SB_RIM of that, then SB_BAND more swept off and the trees laid flat.
pub(crate) fn skybreak_flat() -> f64 {
    use strike::sb_hand::{SB_BAND, SB_BOWL, SB_RIM, SB_SC};
    SB_BOWL[1] * SB_SC * SB_RIM + SB_BAND
}
/// The Carpet Bomb's last, biggest blast: carpet.rs's `Blast::flat_r` (71 a size for the big one) times CP_BIG.
pub(crate) fn carpet_flat() -> f64 {
    71.0 * strike::carpet::CP_BIG
}
/// The Colossi: the trees felled lying out to BD_FELL past the crater's edge (colossi.rs).
pub(crate) fn colossi_flat() -> f64 {
    strike::colossi::CRATER_R + strike::colossi::BD_FELL
}

/// The lasers of a class, as indices into `lasers::LASERS`, in LASERS' order.
pub fn members(class: usize) -> Vec<usize> {
    members_of(class).to_vec()
}
/// The same, worked out once (the wheel asks every frame).
pub fn members_of(class: usize) -> &'static [usize] {
    static ALL: std::sync::OnceLock<Vec<Vec<usize>>> = std::sync::OnceLock::new();
    let all = ALL.get_or_init(|| (0..CLASSES.len()).map(|c| (0..LASERS.len()).filter(|&i| entry(LASERS[i].key).class == c).collect()).collect());
    all.get(class).map_or(&[], Vec::as_slice)
}

// ---- the far terrain ----------------------------------------------------------------------------------------------
// The game draws the world's own blocks out to the render distance, and past it only with LOD Distance on (the far
// terrain). The wheel says so, in one line on its plate, of a laser whose strike the player's settings won't show:
// NEEDED of one drawn on the far terrain itself, RECOMMENDED of one that lies or is seen further off than the render
// distance draws. Nothing is said while the settings show it.

/// How far the player's settings draw the world, in chunks (the game's `render.distances`): the render distance, and
/// the far terrain's (LOD Distance), 0 when it is off.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub struct View {
    pub render: u32,
    pub far: u32,
}
impl View {
    /// Blocks out the world's own blocks are drawn, and the far terrain.
    fn near(self) -> f32 {
        self.render as f32 * 16.0
    }
    fn far(self) -> f32 {
        self.far as f32 * 16.0
    }
}

/// What the wheel says of a laser the player's view settings fall short of.
#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Far {
    Needed,
    Recommended,
}
impl Far {
    pub fn label(self) -> &'static str {
        match self {
            Far::Needed => "NEEDS LOD DISTANCE ON",
            Far::Recommended => "LOD DISTANCE OR A HIGHER RENDER DISTANCE RECOMMENDED",
        }
    }
}
/// The longest thing said (the plate keeps room for it).
pub const FAR_LONGEST: Far = Far::Recommended;

/// The lasers drawn on the far terrain itself, which no render distance stands in for (a key a line):
/// - the Fold: its bending land is the game's terrain through the world warp, most of it the far terrain's tiles.
pub const NEEDS_FAR: &[&str] = &["fold"];

/// The strikes seen from further off than the land they mark, and how far, blocks (a key a line):
/// - the Hurricane: its storm is some 3,500 across and 450 high over land it strips only out to 175; it is seen from
///   as far as the designator reaches.
const SEEN_FROM: &[(&str, f32)] = &[("hurricane", 1000.0)];

/// How far past what a strike flattens the player stands to be clear of it, blocks (diagram.rs's `clear_of`).
const STAND_CLEAR: f32 = 60.0;

/// How far from its target a strike marks the land or lies, blocks: the furthest thing of its footprint (diagram.rs:
/// its reach, its rim, its wreck, panes, arches, faults, statues), as `the_marks_are_the_footprints` holds each. A key
/// the table does not know gets what it flattens.
pub fn marks(key: &str) -> f32 {
    match key {
        "plasma" => 46.0,
        "godly" => 44.0,
        "blackhole" => 52.0,
        "meteor" => 250.0,
        "mothership" => 100.0,
        "downfall" => 1065.0,
        "planetkiller" => 391.0,
        "crystalbloom" => 235.0,
        "sinkhole" => 125.0,
        "payload" => 109.0,
        "nuke" => 480.0,
        "rod" => 250.0,
        "supercell" => 120.0,
        "hurricane" => 175.0,
        "tsunami" => 575.0,
        "fold" => 404.0,
        "supervolcano" => 1050.0,
        "skybreak" => 333.0,
        "carpetbomb" => 315.0,
        "worldeater" => 421.0,
        "convergence" => 250.0,
        "earthquake" => 261.0,
        "sixstars" => 268.0,
        "colossi" => 419.0,
        "unloading" => 193.7,
        _ => entry(key).flattens,
    }
}

/// How far the world must be drawn for a laser's strike to show whole, blocks: as far as the strike lies from its
/// target (`marks`), or as far off as the player stands to be clear of it (`STAND_CLEAR` past what it flattens), or as
/// far as it is seen from (`SEEN_FROM`), whichever is furthest; never past the laser's range, the furthest a target
/// can be.
pub fn sight(key: &str) -> f32 {
    let seen = SEEN_FROM.iter().find(|s| s.0 == key).map_or(0.0, |s| s.1);
    let most = marks(key).max(entry(key).flattens + STAND_CLEAR).max(seen);
    LASERS.iter().find(|l| l.key == key).map_or(most, |l| most.min(l.range))
}
/// `sight` of laser `i` of LASERS, worked out once (the wheel asks every frame).
pub fn sight_of(i: usize) -> f32 {
    static ALL: std::sync::OnceLock<Vec<f32>> = std::sync::OnceLock::new();
    ALL.get_or_init(|| LASERS.iter().map(|l| sight(l.key)).collect()).get(i).copied().unwrap_or(0.0)
}

/// What the wheel says of laser `i` with the world drawn as `view` has it, if the settings fall short of it:
/// - NEEDED, for a laser of `NEEDS_FAR`, with the far terrain off or shorter than its `sight`;
/// - RECOMMENDED, for any other whose `sight` is past the render distance, with the far terrain off or shorter than it.
pub fn far_note(i: usize, view: View) -> Option<Far> {
    let l = LASERS.get(i)?;
    let sight = sight_of(i);
    if view.far() >= sight {
        return None;
    }
    if NEEDS_FAR.contains(&l.key) {
        Some(Far::Needed)
    } else {
        (sight > view.near()).then_some(Far::Recommended)
    }
}
/// Whether the settings fall short of any laser (the plate then keeps a line's room, whichever laser it shows).
pub fn any_far_note(view: View) -> bool {
    (0..LASERS.len()).any(|i| far_note(i, view).is_some())
}

/// Every key with an entry of its own (the tests hold LASERS to it).
#[cfg(test)]
pub(crate) const KNOWN: [&str; 25] = [
    "plasma", "godly", "blackhole", "meteor", "mothership", "downfall", "planetkiller", "crystalbloom", "sinkhole", "payload", "nuke", "rod",
    "supercell", "hurricane", "tsunami", "fold", "supervolcano", "skybreak", "carpetbomb", "worldeater", "convergence", "earthquake", "sixstars", "colossi",
    "unloading",
];

#[cfg(test)]
mod tests {
    use super::*;
    use crate::lasers;

    #[test]
    fn every_laser_has_its_own_entry() {
        for l in LASERS {
            assert!(KNOWN.contains(&l.key), "{} has no entry", l.key);
            assert_ne!(entry(l.key).crater, "?", "{} falls to the default", l.key);
        }
        assert_eq!(KNOWN.len(), LASERS.len());
        let d = entry("no-such-laser");
        assert_eq!((d.class, d.crater, d.flattens), (EARTH, "?", 0.0));
    }

    #[test]
    fn the_classes_cover_every_laser_once() {
        let mut seen = vec![0; LASERS.len()];
        for c in 0..CLASSES.len() {
            let m = members(c);
            assert!(!m.is_empty(), "{} is empty", CLASSES[c]);
            for i in m {
                seen[i] += 1;
            }
        }
        assert!(seen.iter().all(|&n| n == 1));
        let names = |c: usize| members(c).into_iter().map(|i| LASERS[i].key).collect::<Vec<_>>();
        assert_eq!(names(BEAMS), ["plasma", "godly", "blackhole", "planetkiller", "crystalbloom", "convergence"]);
        assert_eq!(names(ORBIT), ["meteor", "mothership", "downfall", "rod", "skybreak", "sixstars"]);
        assert_eq!(names(BOMBS), ["payload", "nuke", "carpetbomb"]);
        assert_eq!(names(STORMS), ["supercell", "hurricane", "tsunami"]);
        assert_eq!(names(EARTH), ["sinkhole", "fold", "supervolcano", "worldeater", "earthquake", "colossi", "unloading"]);
    }

    #[test]
    fn flattens_is_finite_and_never_negative() {
        for l in LASERS {
            let f = entry(l.key).flattens;
            assert!(f.is_finite() && f >= 0.0, "{}: {f}", l.key);
        }
    }

    /// "N wide" on a round crater's plate is twice the radius the land work digs.
    #[test]
    fn the_plates_widths_are_the_codes() {
        let wide = |key: &str| -> f64 { entry(key).crater.split(" wide").next().unwrap().replace(',', "").trim().parse().unwrap() };
        assert_eq!(wide("plasma"), 2.0 * f64::from(lasers::PLASMA.bowl_r));
        assert_eq!(wide("godly"), 2.0 * f64::from(lasers::GODLY.bowl_r));
        assert_eq!(wide("blackhole"), 2.0 * f64::from(lasers::BLACK_HOLE.bowl_r));
        assert_eq!(wide("meteor"), 2.0 * f64::from(lasers::METEOR.bowl_r));
        assert_eq!(wide("mothership"), 2.0 * f64::from(lasers::MOTHERSHIP.bowl_r));
        assert_eq!(wide("planetkiller"), 2.0 * strike::PK_BOWL);
        assert_eq!(wide("crystalbloom"), 2.0 * strike::crystal::CB_BOWL);
        assert_eq!(wide("payload"), 2.0 * strike::payload::PL_CRATER_R);
        assert_eq!(wide("nuke"), 2.0 * strike::nuke::NK_CRATER_R);
        assert_eq!(wide("rod"), 2.0 * strike::rod::RD_CRATER_R);
        assert_eq!(wide("supercell"), 2.0 * strike::storm::FC_R);
        assert_eq!(wide("convergence"), 2.0 * strike::convergence::CV_CRATER_R);
        assert_eq!(wide("supervolcano"), 2.0 * strike::volcano::VC_RING);
        assert_eq!(wide("colossi"), (2.0 * strike::colossi::CRATER_R).round());
        // (the Sky Breaks' bowl: SB_BOWL by SB_SC across, 134 to 143)
        let sb = wide("skybreak");
        assert!(sb >= 2.0 * strike::sb_hand::SB_BOWL[0] * strike::sb_hand::SB_SC && sb <= 2.0 * strike::sb_hand::SB_BOWL[1] * strike::sb_hand::SB_SC);
        // (the Sinkhole's rim wanders about its mean SH_R)
        assert_eq!(wide("sinkhole"), 2.0 * strike::sinkhole::SH_R);
        // (the Fold's crater: the fourth ring's chords, 228 to 353 out, about 530 across its corners and flats)
        assert_eq!(wide("fold"), 530.0);
    }

    /// The furthest anything of a footprint lies from its target, blocks.
    fn furthest(f: &crate::diagram::Footprint) -> f32 {
        use crate::diagram::Extra;
        let d = |p: &(f32, f32)| p.0.hypot(p.1);
        let mut m = f.rim.iter().fold(f.reach.max(f.flattens), |m, r| m.max(*r));
        for e in &f.extras {
            m = m.max(match e {
                Extra::Fill(v) | Extra::Line(v, _) => v.iter().map(d).fold(0.0, f32::max),
                Extra::Region(_, v) => v.iter().flatten().map(d).fold(0.0, f32::max),
                Extra::Ring(c, r, _) => d(c) + r,
                Extra::Band(_, b) => *b,
                Extra::Word(..) => 0.0,
            });
        }
        m
    }

    #[test]
    fn the_marks_are_the_footprints() {
        for l in LASERS {
            let far = furthest(&crate::diagram::footprint(l.key));
            assert!((marks(l.key) - far).abs() <= 1.0, "{}: marks {} but its footprint lies out to {far:.1}", l.key, marks(l.key));
        }
        // (a key the table does not know: what it flattens)
        assert_eq!(marks("no-such-laser"), 0.0);
    }

    /// Which lasers the wheel says need the far terrain, and which it recommends it or a higher render distance for,
    /// with the far terrain off, at render distances of 8, 12, 16 and 32 chunks.
    #[test]
    fn the_far_terrain_notes_at_each_render_distance() {
        let noted = |render: u32, far: u32, what: Far| -> Vec<&'static str> {
            (0..LASERS.len()).filter(|&i| far_note(i, View { render, far }) == Some(what)).map(|i| LASERS[i].key).collect()
        };
        // the Fold needs it whatever the render distance
        for render in [2, 8, 12, 16, 32, 64] {
            assert_eq!(noted(render, 0, Far::Needed), ["fold"], "render distance {render}");
        }
        assert_eq!(
            noted(8, 0, Far::Recommended),
            [
                "meteor", "downfall", "planetkiller", "crystalbloom", "sinkhole", "payload", "nuke", "rod", "supercell", "hurricane", "tsunami", "supervolcano", "skybreak",
                "carpetbomb", "worldeater", "convergence", "earthquake", "sixstars", "colossi", "unloading"
            ]
        );
        assert_eq!(
            noted(12, 0, Far::Recommended),
            [
                "meteor", "downfall", "planetkiller", "crystalbloom", "nuke", "rod", "hurricane", "tsunami", "supervolcano", "skybreak", "carpetbomb", "worldeater", "convergence",
                "earthquake", "sixstars", "colossi", "unloading"
            ]
        );
        assert_eq!(
            noted(16, 0, Far::Recommended),
            ["downfall", "planetkiller", "nuke", "rod", "hurricane", "tsunami", "supervolcano", "skybreak", "carpetbomb", "worldeater", "earthquake", "sixstars", "colossi"]
        );
        assert_eq!(noted(32, 0, Far::Recommended), ["downfall", "hurricane", "tsunami", "supervolcano"]);
        // the small beams never, at the least render distance the game has
        for key in ["plasma", "godly", "blackhole", "mothership"] {
            let i = LASERS.iter().position(|l| l.key == key).unwrap();
            assert_eq!(far_note(i, View { render: 8, far: 0 }), None, "{key}");
        }
    }

    /// With the far terrain on and far enough nothing is said of any laser, whatever the render distance; with it on
    /// but short, only of the lasers it is short of.
    #[test]
    fn good_settings_say_nothing() {
        for render in [2, 8, 12, 32] {
            let view = View { render, far: 64 };
            assert!(!any_far_note(view), "render distance {render}, the far terrain 64 chunks");
            for i in 0..LASERS.len() {
                assert_eq!(far_note(i, view), None, "{}", LASERS[i].key);
            }
        }
        // (the far terrain out to 512 blocks: past the Fold's 404, short of the Supervolcano's vent)
        let short = View { render: 12, far: 32 };
        let noted: Vec<_> = (0..LASERS.len()).filter_map(|i| far_note(i, short).map(|n| (LASERS[i].key, n))).collect();
        assert_eq!(noted, [("downfall", Far::Recommended), ("hurricane", Far::Recommended), ("tsunami", Far::Recommended), ("supervolcano", Far::Recommended)]);
        assert!(any_far_note(short));
        // (and shorter than the Fold's)
        let fold = LASERS.iter().position(|l| l.key == "fold").unwrap();
        assert_eq!(far_note(fold, View { render: 32, far: 16 }), Some(Far::Needed));
        assert_eq!(far_note(fold, View { render: 32, far: 26 }), None);
    }

    /// A strike is never seen from further than the designator reaches, and every pinned key is a laser.
    #[test]
    fn sight_keeps_within_the_range() {
        for (i, l) in LASERS.iter().enumerate() {
            let s = sight_of(i);
            assert!(s > 0.0 && s <= l.range, "{}: {s}", l.key);
            assert_eq!(s, sight(l.key));
        }
        for key in NEEDS_FAR.iter().chain(SEEN_FROM.iter().map(|s| &s.0)) {
            assert!(LASERS.iter().any(|l| l.key == *key), "{key} is no laser");
        }
        assert!(Far::Needed.label().len() <= FAR_LONGEST.label().len());
    }

    #[test]
    fn the_effects_follow_the_code() {
        // (the lasers the wheel gives a KNOCKBACK switch, `uplink::knocks`: each pushes or carries the player)
        for key in ["nuke", "rod", "supercell", "hurricane", "tsunami", "fold", "supervolcano", "carpetbomb", "worldeater", "convergence", "earthquake", "sixstars", "unloading"] {
            let e = entry(key).effects;
            assert!(e.contains(&Pushes) || e.contains(&Carries), "{key} has a KNOCKBACK switch");
        }
        assert!(entry("worldeater").effects.contains(&Swallows));
        assert!(entry("earthquake").effects.contains(&Moves));
        assert!(entry("payload").effects.is_empty());
    }

    /// The Unloading's plate and its target view: the real chunks' hole, its rim from 150 to 200 out, its furthest
    /// point the marks, the last chunk standing in it.
    #[test]
    fn the_unloadings_plate_is_its_hole() {
        let e = entry("unloading");
        assert_eq!((e.class, e.crater, e.flattens, e.effects), (EARTH, "350 wide, to bedrock", 176.0, &[Carries][..]));
        let f = crate::diagram::footprint("unloading");
        assert!(!f.shaft);
        // (no round rim: the hole is the chunks themselves, one stepped outline on the chunk grid)
        assert!(f.rim.iter().all(|r| *r == 0.0));
        // (its hole: one clean stepped outline, checked in diagram.rs at both grains; its furthest corner the marks)
        let outlines: Vec<&Vec<(f32, f32)>> = f.extras.iter().filter_map(|e| if let crate::diagram::Extra::Region(_, v) = e { Some(v) } else { None }).flatten().collect();
        assert_eq!(f.reach, outlines.iter().copied().flatten().map(|p| p.0.hypot(p.1)).fold(0.0f32, f32::max));
        assert!((marks("unloading") - f.reach).abs() <= 1.0, "marks {} reach {}", marks("unloading"), f.reach);
        assert!(crate::uplink::knocks("unloading"));
    }
}
