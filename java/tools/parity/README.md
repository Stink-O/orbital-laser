# Rust-vs-Java parity

Proves a Java laser matches the Rust one event for event. Both sides play the laser's plan over the same synthetic land and write
one line per thing that happens (`cmd`, `sound`, `shake`, `shove`, `edit`/`run` for blocks, `read`, `survey`, `words`, `table`,
`job`, `spare`); `compare.py` counts the lines each side has that the other lacks.

```sh
python3 tools/parity/compare.py --list                 # lasers and scenarios known
python3 tools/parity/compare.py nuke --counts          # the Rust's lines per kind (no Java needed)
python3 tools/parity/compare.py nuke --java            # run the Java side (gradle parityDump), then compare
python3 tools/parity/compare.py nuke --java --offline  # the same, Gradle offline (its dependencies already cached)
python3 tools/parity/compare.py nuke near alt -n 10    # some scenarios, 10 examples a kind
python3 tools/parity/compare.py payload --rust --java  # redo both sides
```

Exit status is 1 when anything differs ("PARITY" is printed when nothing does). Lines are compared as counted sets, not in order.

## Pieces

- `compare.py`: the entry point. `LASERS` holds each laser's land and scenarios; the same scenario list goes to both sides.
- `make_land.py`: the land, deterministic (no random module). `land.txt.gz` (committed, 256 x 254 columns round the target) is the
  Payload's; `land-big.txt.gz` (`make_land.py --big`, 1,004 x 1,005, about 4.5 MB) covers the Nuke's 480-block flash reads. The big one
  is not committed: compare.py makes it when it is missing (15 s). Columns outside the file count as not loaded, on both sides.
- `rust/parity.rs`: the Rust side. compare.py `--rust` copies it into a checkout of 0.5.16 (`PARITY_RUST`, default
  `build/parity-rust`, a `git worktree add --detach` of `bc1d31f`) as `mod/src/strike/parity.rs`, adds
  `#[cfg(test)] mod parity;` to `strike.rs`, and runs `cargo test --release --offline parity_dump -- --ignored`. Never build in the
  main checkout. Rust dumps are committed (`rust-LASER[-scenario].txt`, gzipped when over 2 MB), so the Java side can be compared
  without Rust.
- `common/src/test/java/dev/orbital/parity/`: the Java side. `LaserParityTest` (tag `parity`; `./gradlew parityDump -Plaser= -Pscenarios=
  -Pland=`) calls the laser's plan as `Strike.start` does and `ParityDump` plays the events (stages when due, reads and surveys
  answered at once from `ParityLand`).

## Scenarios

`name,terrain(0|1),variant,Z`, joined with `:`. The target is block (10, 64, -3) (point 10.5, 65, -2.5), the shader seed 37 (or `PARITY_SEED` from the
environment, read by both `rust/parity.rs` and `LaserParityTest`: the committed dumps are seed 37's, so another seed needs `--rust`
as well as `--java`), the
player (10.5, 66, Z), the dimension the overworld. `variant` is the approach (Downfall, Mothership) or 1 for the Payload's and the
Nuke's alt blast. A scenario named `main` has no suffix in the file names. Usual set: near (Z 300), far (Z 2000 or more), alt,
noterrain.

## Adding the next laser

1. **Rust:** `plan()` in `strike.rs` already dispatches by `laser.key`, and `rust/parity.rs` finds the laser by key in
   `lasers::LASERS`, so it needs nothing unless the laser uses an `Act` the dump does not write (add its line to the `match` in
   `scenario`, and the same to `ParityDump.play`), or answers land reads differently (the Rust tests' own `column` answers; here
   everything is answered from the shared land).
2. **Land:** if the laser reads further than the big land reaches (`BIG` in `make_land.py`: x -492..512, z -505..499, around the
   target), widen `BIG` and regenerate; otherwise reuse `land.txt.gz` or `land-big.txt.gz` (a laser that needs terrain the land
   lacks, such as deep water or a mountain, needs a new generator branch in `make_land.py`).
3. **compare.py:** add an entry to `LASERS` (land file, scenarios).
4. **Java:** make sure `LaserParityTest.plan` has a `case` for the laser's key calling its plan as `Strike.start` does (most are
   there already).
5. `python3 tools/parity/compare.py LASER --rust --counts`, commit the dumps it writes, then `compare.py LASER --java`.

Known, accepted differences: a falling block's state is written `BlockState:{Name:".."}` by Rust and `"..."` by Java (compare.py
normalises); `playsound` is dumped as the sound it makes and `@shake` as a shake.

## What the dumps cover

The Rust `data` (shader constants) and `hand` lines have no Java counterpart yet (`Plan` has no `Data`/`Hand`); neither the Payload
nor the Nuke writes them.

## The shake table (camera jolts and shoves, every laser)

`common/src/test/resources/dev/orbital/parity/shakes-0.5.20.txt` holds, for each laser and scenario, the `shake` and `shove` lines of
Horizon **0.5.20's** (`be7bc1de`) parity dump (the other dumps in this folder are older: 0.5.16, 0.5.18, 0.5.19), and
`ShakeTableTest` (in the normal `./gradlew test`) plays each Java plan over the same land and fails on any line that differs. Every
laser but the Orrery is in it (its own dumps hold its jolts: `compare.py orrery`), with the player 40, 300 and 2,000 blocks off (the
jolts fall off with the distance), each ship laser's approach, the Nuke's and the Payload's alt blast, the Fold's patterns, and, with
terrain on, the five lasers whose jolts depend on the land (Sky Breaks, Supervolcano, World Eater, Earthquake, Unloading; those need
`land-big.txt.gz`, which `make_land.py --big` makes: a scenario on a land that is not there is skipped and counted).

To make the table again from a Horizon checkout: export `mod/` of the release to a folder (with `orbital-sounds/assets/orbital/sounds.json`
beside it, which three tests include), copy `rust/parity.rs` in as `mod/src/strike/parity.rs`, add `#[cfg(test)] mod parity;` after
`mod nuke;` in `strike.rs`, and run `PARITY_LASER=nuke PARITY_LAND=land.txt.gz PARITY_OUT=DIR PARITY_SCENARIOS=z40,0,0,40:z300,0,0,300 cargo
test --release --offline parity_dump -- --ignored` for each laser (it takes a tenth of a second a laser with terrain off). Each block of the
table is `== laser scenario terrain variant Z OX OZ land` and then that dump's `shake` and `shove` lines.

## Standalone Rust oracles (ORRERY, package C)

`rust/debris_helpers.rs` is `or_debris.rs`'s pure helpers (`kind_of`, `block_of`, `wood_block`, `skin_block`, `mat_block`, `Dice`) copied from Horizon's
branch `orrery` (86835718) with `or_h`: `rustc --edition 2024 -O debris_helpers.rs && ./debris_helpers` writes `rust-orrery-debris-helpers.txt`
(`OrDebrisTest`). `rust/powf_hash.rs` prints an FNV hash of 200,000 `f32::powf` results over the rubble's bases and exponents (`OrPowTest`).

## ORRERY's plan (package A, job A2)

`python3 tools/parity/compare.py orrery --java --offline` plays the six committed scenarios (near, far, close, noterrain, rider, core: the
dumps are Horizon's, branch `orrery`, 86835718, over the big land). Three things are special: the Java plan sends the facts a client is
told (`words` at `OrWords.FACTS_AT` = 16384 and on) and Horizon, one process, has none, so `compare.py` leaves those lines out; the dump of
Horizon's leaves 14 runs of its edit at 37.0100 s out of its lines (the edit's line counts them), which the Java dump leaves out the same
way (`LaserParityTest.ORRERY_UNLISTED_PLACED`: its plan places them since job B3a); and the landing simulation (`OrSim`, job A3: `OrLanding`, `OrPlough`) is ported, so its read, its stages (`job`), every edit it flushes, its shakes and what its ploughs and bites change in the swap are held run for run. With the ending's 14 single blocks placed (job B3a) all six scenarios are full PARITY. The swap is checked beyond that (`orrery_swap_check.py`): every difference is 0 (the old land's removal, craters and burnt ring, the star and wreck, and each island's stamp, bites included, equal to Horizon's). The walk's knocks are the golden's bit for bit (near, rider and core: 19 knocks, at most 2 an island) and its blows 37 (the facts' caps are 40 an island and 512).
`OrPlanFactsTest` holds the facts the plan sends to the server's own geo (the pass's words at twelve moments equal to the word) and to its rubble.
