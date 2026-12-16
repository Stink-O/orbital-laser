# The wheel's answers from the Rust

The laser wheel (`common/src/main/java/dev/orbital/uplink/`, drawn by `client/wheel/UplinkPaint`) is a port of Horizon 0.5.19's
Uplink (`mod/src/uplink/`, `catalog.rs`, `diagram.rs`). Three things here come straight from the Rust's own code, written by
one ignored test added to a copy of it, `java_golden.rs.txt`:

| File | What it is | Used by |
|---|---|---|
| `common/src/main/resources/assets/orbitallaser/uplink/footprints.txt` | every laser's target view in blocks (`diagram::footprint`: the crater's rim, what it flattens, its reach, where the player stands, trenches, wrecks, rings, words) | the game (`uplink/Diagram`) |
| `common/src/test/resources/uplink/catalog.txt` | every laser's class, crater, flattened land, effects, marks, sight, length, range, name | `CatalogTest` |
| `common/src/test/resources/uplink/place.txt.gz` | where every blade's icon and name go, at every GUI size | `GeoTest` |
| `common/src/test/resources/uplink/frames.txt.gz`, `overlay.txt.gz` | every shape of 80 frames of the wheel (26 lasers) and 21 of the overlay, in their states, at three GUI sizes | `UplinkGoldenTest` |

(The goldens are Horizon's own branch with the Orrery, `tools/parity/orrery-wheel/`: its 26 lasers, the Unloading and the Orrery with them.)

The footprints are worked out in the Rust from the strikes' own functions for one fixed seed (the Meteor Storm's meteors, the
fissures, the Carpet Bomb's stick, the Sky Breaks' panes, the Colossi's statues); they never change with a setting, so the port
keeps their answers rather than the code. A laser added to the port alone has no line there: it shows as a plain disc from its
bowl until it gives its own (`Diagram.register`), and the catalog gives it a default (class EARTH) until it has a line in
`uplink/Catalog.entry`. `LaserUiTest` fails until it has its lines in `Catalog.entry` and `uplink/LaserUi` (its own rows on
the wheel, its reference frame time), a plate picture and a blade icon (`uplink/package-info.java` lists the steps).

**Measured footprints (a dev-time step, nothing runs in players' games).** Whoever adds or changes a laser runs
`tools/uplink/footprint/regen.sh` once (it fires every laser headless and measures its finished land; `regen.sh OUT LASER`
redoes one laser) and commits the regenerated `footprints-measured.txt` with the change. The wheel only reads that static
file, the default since 2026-12-02 (the owner's approval); Horizon's hand-modelled table is `-Dorbital.footprints=old`. `footprint/README.md` says how
it measures.

To write them again (only if the Rust's wheel changes):

```sh
cp -r RUST_CHECKOUT /somewhere/copy                 # never edit the reference checkout
cat java/tools/uplink/java_golden.rs.txt >> /somewhere/copy/mod/src/uplink/tests.rs
cd /somewhere/copy/mod && UPLINK_GOLDEN=/somewhere/out \\
    cargo test --lib uplink::tests::java_golden -- --ignored
cp /somewhere/out/footprints.txt java/common/src/main/resources/assets/orbitallaser/uplink/
gzip -9 /somewhere/out/{frames,place,overlay}.txt && cp /somewhere/out/{catalog.txt,*.gz} java/common/src/test/resources/uplink/
```

The Rust's tests use a stand-in font (every character six font pixels wide); the Java tests use the same (`Kit.FONT`), so the
two sides' shapes are compared number for number (to 0.02 of a GUI pixel: their sines and powers differ in the last bits).
The golden test plays with Horizon's words for the view settings (`Catalog.HORIZON_FAR_WORDS`), which the port says
differently; `UplinkLayoutTest` audits the port's own. QUALITY's three choices are Horizon's own since 2026-12-01.

## Driving the wheel in the game

`drive.sh OUTDIR PORT [GUISCALE]` against a held client test (`tools/ctest.sh earthquake hold=1 orbital.ctl=PORT w=2560 h=1440`,
`glcache=fresh` to see LOADING last): it waits for the test's scene (`LOG=` its run.log), takes a picture of every overlay state
and of the wheel on each class, then runs `input.sh`, which works the wheel with real input (`mcctl.py mouse|press|scroll|key|type`
through the game's own handlers) and writes every step's `wheel state` to `OUTDIR/input.txt`. Both have this worktree's path in `J`.
