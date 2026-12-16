# The wheel's target views, measured (2026-12-02)

`tools/uplink/footprint/` (README there) fires every laser headless with terrain on, measures the finished land against
the land before, and writes `common/src/main/resources/assets/orbitallaser/uplink/footprints-measured.txt` in the target
view's vocabulary. One command does it all: `tools/uplink/footprint/regen.sh` (about 45 minutes, most of it the test
server saving its world on the way out). Since 2026-12-02 (at the owner's word) the wheel draws the measured
table by default; `-Dorbital.footprints=old` brings back Horizon's hand-modelled `footprints.txt`. It is a dev-time step:
nothing is measured in the game; whoever adds or changes a laser runs regen.sh and commits the file. Nothing here changes a laser.

## Round 2 (the owner's notes on the hubs)

The measured shape is kept for the crater and swept-area outlines; each laser's signature marks are drawn over it
(`tools/uplink/footprint/tune.json`). Changed in round 2: Earthquake (old fissure lines over the measured drop and
thrust; the fissures are cracks a few blocks wide and the plates slide sideways without changing height, which the
measuring can't draw), Fold (old crease pattern), Meteor Storm (old separate meteors and ring; the main crater measured
without their lobes), Hurricane (eye and EYE back, the torn ring smoothed into one), Colossi (statue boxes back), World
Eater (TRENCH label on the measured trench; the view back at 500: its debris lands to ~520, which had pushed the view to
600), Tsunami, Sky Breaks and Crystal Bloom (thinned to a few readable shapes), Godly (the dent was the measuring: it
levels the land to the target's height out to ~44, and hills cut down to that terrace read as crater; now a clean bowl
26 across), Six Stars (rim smoothed, rays' outline dropped). Dearest frame now the Meteor Storm's 2,803 (old 2,812).

## Made the default (2026-12-02)

The owner approved it as the default. `Diagram` reads `footprints-measured.txt` unless `-Dorbital.footprints=old`. The plate's
FLATTENS now reads the table the hub draws, so the two agree (the Nuke's says 274, Horizon's 230); its CRATER words stay
Horizon's. `UplinkGoldenTest` is held to the old table: it compares the wheel with Horizon's own frames, which draw
Horizon's views, and with the measured table every frame that shows a laser's target view would differ by design (no
golden file was changed). `CatalogTest`'s "the diagram's flattened land is the catalog's" checks are held to the old
table too, with a check that the measured Unloading is its chunk region. `UplinkLayoutTest` reads the Nuke's FLATTENS from
the footprint. The World Eater's TRENCH label was moved clear of YOU (placed by distance on the wheel's own scale). Its
YOU and the Earthquake's had come out at 253 and 203: the test read the player's place after the strike, which these
two knock or carry; it now records where they stood as it fired (both re-measured), and the measuring reads the old
table for where to stand, so it never feeds on its own output.

## Horizon too (2026-12-02)

Horizon's wheel draws the same table, baked at build time (`horizon-footprints` 7892da5e, on 0.5.20). Its frame meter
charges each shape, so `measure.py` also keeps each laser's measured shapes to 1.5 times its old entry's, at least 24
(the Planet Killer drops six small rim heaps, the Carpet Bomb, Tsunami, Sky Breaks and World Eater are a little
simpler, the Downfall smoother). A crater on the chunk grid (the Unloading) is now whole chunks outlined exactly on
the grid; the Java wheel squares such steps and fills them with rectangles as Horizon 0.5.20 does
(`UplinkState.squared`, `rectPieces`), so its frame went from 2,026 to 857 points. The measured Unloading matches
Horizon's approved outline (a954b595) but for five edge chunks that stand in the land (notches) and the last chunk.

## Checks

`FootprintMeasuredTest` (in `./gradlew :common:test`): every outline simple and closed, every fill and region piece
fans from its middle without folding on the view's scale, no shape past the Pen's 512 points (a longer one is silently
not drawn), no frame dearer than the old table's dearest. All uplink tests pass with both tables; the golden tests still
run on the old one.

Frame cost (points drawn by the whole wheel open on that laser, old -> measured): the dearest frame was the Meteor Storm's
2,812 and is now the Downfall's 2,570. Dearer than before: Downfall 1,614 -> 2,570, Sky Breaks 1,461 -> 2,160, Crystal Bloom
1,624 -> 2,115, World Eater 1,464 -> 2,111, Colossi 1,689 -> 2,077, Supervolcano 1,272 -> 2,070, Unloading 887 -> 2,026
(chunk-exact, like Horizon's own fix), Earthquake 1,188 -> 2,021, Six Stars 1,182 -> 1,939. Cheaper: Meteor 2,812 -> 1,316,
Fold 1,617 -> 885, Nuke, Supercell, Rod's base. Shapes per frame at most 444 (limit 1,200).

## What changed noticeably

Marked area overlap under 70%, or flattened or reach radius moved by more than a fifth (and 15 blocks):

- Meteor Storm: the 72 separate meteor craters run together on the real land into one big crater (80 across on average,
  lobes to 124); nothing lands past ~150 (drawn 250).
- Crystal Bloom: the crater is bigger (129 vs 88 on average); the stumps and spires show where they stand.
- Sky Breaks: trees flattened to ~260 (drawn 124), land marked to ~400; the panes where they really lie.
- World Eater: both holes, the trench and a reach of ~520 (drawn 120: only the near hole).
- Earthquake, Hurricane, Tsunami: the old views were lines (plates, eye, swath); the measured ones are what the land
  keeps: the dropped side and the thrust side; the torn ring round the eyewall; the swept land's outline.
- Downfall: the wreck's crushed swath and the black hole's crater are one shape; flattened to ~170, marked to ~1,060.
- Plasma, Godly, Black Hole: craters a little wider than drawn; rubble lands out to ~88-100 (reach drawn 44-52).
- Mothership: debris to ~100 (drawn 40). Supercell: trees gone to ~58 (drawn 95). Carpet Bomb: trees to ~140 (110).
  Colossi: trees to ~340 (240).
- Sinkhole: the pit's floor ends ~17 blocks over bedrock under the cave-in's rubble, so no shaft dot. The docs say it
  goes to bedrock: worth a look whether Horizon does the same.

About the same: Planet Killer, Payload, Nuke, Rod, Fold, Supervolcano (on a 1,750-wide land; its ash still reaches the
edge, so reach 1,056 is a lower bound), Convergence, Six Stars, Unloading (now exact on the chunk grid).

## What varies (seed 7 against seed 301)

Identical: Plasma, Godly, Mothership, Colossi. Hardly: Black Hole, Six Stars, Rod, Payload, Nuke, Sinkhole (its pit
follows the land it reads). Some: Meteor (the meteors' small craters), Planet Killer, Fold, Supervolcano (plates),
World Eater, Convergence, Earthquake, Unloading (which rim chunks go), Downfall (crushed land in detail). Most: Crystal
Bloom (stumps, spires and fissures, 54% of the crater the same), Sky Breaks (panes, 24%), Carpet Bomb (the line's
direction is the seed's), Hurricane (its torn ring closes round the eye with seed 301 and is then drawn as a rim). From
the player: the Downfall's, Tsunami's, Earthquake's and Mothership's directions, the Supervolcano's vent. The land
itself: what is flattened depends on where trees stand.

## Could Horizon use the same file?

Yes, in the format: it is the Rust's own `java_golden` output plus `region`/`piece`/`loop` lines for
`Extra::Region` (on `release-0.5.20-unloading`, 37b1036b). `diagram::footprint` could parse it from an `include_str!`
once and keep the answers, at a small one-off fuel cost (the file is ~90 KB). Its tests would need the same deliberate
update (`every_fill_fans_from_its_middle` already checks what this file's test checks). The measurements come from the
Java strikes, which match Horizon's plans (PARITY), so the shapes should hold for Horizon too, but anything Java does
differently (the Sinkhole floor, if Horizon reaches bedrock) would carry over. Not done: the Horizon side is unchanged.

## The Orrery (2026-12-11, job C3)

Measured with `regen.sh OUT orrery` on its real land (seed 7, terrain on, the player 200 blocks south): the crater's rim 84 to 117 blocks out (the land within 84 torn up and flown, the islands' bites running
on past it; the pit in its middle has a radius of 34), the land flattened to 102 (median over 24 bearings), the islands' crown raised
out to 128. Horizon's hand-modelled view is a ring at 84 with flattens 125 and reach 125 (catalog.rs: "a crown 250 wide"). The wheel's
golden files are now the 26-laser ones, and with them the old table's Unloading is Horizon's chunk region (`region P L`, `rp`, `rl`
lines, which `Diagram` reads as well as `piece` and `loop`): the hub draws no round ring over a region and draws a region's outlines
after the labels, edge by edge, with a gap for each label and for YOU, as Horizon 0.5.20 does.
