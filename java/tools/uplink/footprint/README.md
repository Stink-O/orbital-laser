# The wheel's target views, measured from the real land

The laser wheel's target view (`uplink/Diagram`) draws each strike's footprint from `footprints.txt`, which the Rust writes
from hand-modelled shapes (`diagram::footprint`, `../README.md`). Hand-modelled shapes drift from what a strike really does
(the Unloading's hole drawn round while it deletes whole chunks). These tools measure what each laser really leaves and
write `footprints-measured.txt` in the same vocabulary, so nobody draws these by hand.

```sh
tools/uplink/footprint/regen.sh                  # every laser: fire, measure, check, draw, page (about 30 minutes)
tools/uplink/footprint/regen.sh OUT nuke         # one laser again (the others keep their entries)
SKIP_GAME=1 tools/uplink/footprint/regen.sh OUT  # re-measure lands already in OUT/lands (after changing measure.py)
```

The wheel draws the measured table by default (since 2026-12-02, the owner's approval); `-Dorbital.footprints=old` brings back
Horizon's hand-modelled one (`Diagram.OLD`, `Diagram.use`). The measuring itself reads the old table for where the player
stands and how much land to build, so it never feeds on its own output. Nothing is measured in the game.

## How it measures (`fabric/src/gametest/.../Footprint.java`, `-Pfootprint=1`)

The headless strike tests (docs/TESTING.md) with three changes: the player stands due south of the target (+z), as far
off as the old table's YOU, facing it, so a world (dx, dz) is the view's (x, y) as diagram.rs draws it; the strike's seed
is held at 7 (the Rust diagram's `SEED`; `-Porbital.test.footprint.seed=N` for another); and the land is grown to hold
everything the old footprint claims plus 40 blocks (`-Porbital.test.footprint.margin`), at most 7,300 chunks
(`-Porbital.test.footprint.maxchunks`), with no pond or lava pool (their sealing read as the strike's marks) and the
target in the middle of its chunk. Every column's ground (the first solid block down that is not a log or leaves), what
stands on it, any fluid, the ground block and what kind of thing stands there are written before the strike and after
it has finished its land work and settled (`footprint-LASER.bin.gz`).

## How it draws (`measure.py`, `geom.py`, `fpdata.py`)

Each column is classed: **crater** (ground 3 or more lower), **raised** (2 or more higher), **flattened** (something 4 or
more tall stood there, nothing over 2 does now), **changed** (any other change; grass dying to dirt under a tree while the
land settles is not counted), or untouched. Then:

- `rim`: the crater round the target, as its furthest reach along 96 bearings, when 96 straight steps trace it within 20%
  of its area. A chain of craters run together (the Carpet Bomb's) is cut at its necks so the target's crater stays the rim.
- a crater on the chunk grid, or one the rim can't trace, is a `region` with its real outline (block-exact on the chunk
  grid). A `region` is new to the Java wheel (Horizon's `Extra::Region`, 37b1036b): pieces each fanned from their own
  middle, then the outlines over them.
- `fill`: every other crater, and every heap (wreck, statue, pane, stump) standing 3 or more higher, not the berm round a
  crater; a `region` when a fan from its middle would fold on the view's square-root scale.
- `line 1`: something standing inside the rim (the Unloading's last chunk, the Rod's rod, the Colossi's hammers), or the
  swath: the outline of the thickly marked land when it is far from round and not mostly crater (the Tsunami's).
- `shaft`: the ground within 6 of the target reaches the bottom of the world. `flattens`: the median over 24 bearings
  of how far half or more of the tall things are gone. `reach`: the furthest 4-block ring with 0.3% of its columns
  marked. `you`: where the test's player stood.

Outlines are simplified as the wheel sees them (on its square-root scale), smoothed by what a few tenths of a percent of
the view is at that distance, and shapes under 2.5% of the view across are left out. A laser's shapes are simplified
further, then the smallest left out, until its drawing costs no more than 1.5 times the old entry's (or 1,200 points).
`compare.py` scores old against measured (`tables`) and one seed's land against another's (`seeds`); `maps.py` draws a
land's classes with the shapes over them; `page.py` writes the side-by-side page.

## Per-laser choices (`tune.json`, the owner's round 2)

The measured shape is used for the crater and the swept land, where it is the truth; each laser's signature marks are
drawn over it as before. `keep_old` carries marks from the old table as they were (the Earthquake's fissures, the
Fold's crease pattern, the Meteor Storm's meteors and ring, the Hurricane's eye and EYE, the Colossi's statue boxes);
`detail`, `min_seen` and `max_shapes` thin the scraps the hub can't show (Tsunami, Sky Breaks, Crystal Bloom, Hurricane);
`level` counts only ground left under the target's own height as crater (the Godly levels the land round its bowl, and
hills cut down to that terrace had read as crater); `rim_core` cuts a crater's lobes off its rim (the Meteor Storm);
`rim_smooth` widens the rim's median (Six Stars); `word_on_longest` labels the longest crater shape (the World Eater's
TRENCH); `reach_in_view` keeps the old view's reach when the measured reach only just passes it (the World Eater:
debris to ~520 on a 500 view). `round.json` (copied into OUT) names what a round changed, for the page.

## The checks (`common/src/test/.../FootprintMeasuredTest.java`)

Every measured outline is one simple closed loop (no point twice, no edge crossing or touching another, a region's loops
never crossing each other); every fill and region piece fans from its middle without folding as the wheel draws it
(`UplinkState.projectLine`, cut every 8 blocks, on the square-root scale); no piece past the Pen's points; no frame of
the wheel with the measured table draws more points than the old table's dearest frame (the Meteor Storm's), and none
more shapes than `Kit.MAX_SHAPES`. With `FOOTPRINT_PICTURES=DIR` it draws every laser's hub, old and measured, through the
wheel's own code into DIR. `UplinkGoldenTest` (the wheel against Horizon's own frames) and `CatalogTest`'s checks that the
diagram's flattened land is the catalog's are held to the old table, which Horizon draws; the plate's FLATTENS reads the
table the wheel draws, so the plate and the hub's ring agree.
