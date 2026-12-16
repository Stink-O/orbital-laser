# The Crystal Bloom's plan, Rust to Java

| Rust (`mod/src/strike/crystal.rs`) | Java (`dev.orbital.crystalbloom`) |
|---|---|
| `crystalbloom_plan` (all but `if terrain`) | `CbPlan.plan` |
| `if terrain { ... }` | `CbLandPlan.schedule` |
| `cb_place/form/break/hue/frame/crack*/dig_t/depth/well_r/bowl_dep`, `CB_*` | `CbGeo` |
| `CbChunk`, `cb_chunks`, `cb_faces`, `cb_cut_at`, `rot_axis` | `CbChunk` |
| `CbSolid`, `cb_stump`, `cb_hex`, `cb_cluster` | `CbSolid` |
| `cb_punch*`, `cb_dig_cell`, `cb_fissure`, `cb_strew` | `CbDig` |
| `CbLand`, `CbGrid`, `cb_rest_on`, `cb_rested_blocks`, `cb_draped_blocks`, `cb_footprint`, stump boxes | `CbRest` |
| `cb_land_piece`, `cb_landed` | `CbLanded` |
| `ground::at/ready` (every answer kept in one map) | `CbGround` (`Columns.ground(tag)` taken in as a stage looks) |
| `cb_table`, `CB_TAB/ORB/SPB/SPW/PCB/PCW` | `CbTable` (the same constants, public) |
| `tidy`, `Col` | `dev.orbital.Tidy` (shared by every laser) |
| `pcg3d` | `CbUtil` |
| `mh`, `vnoise`, `pk_cells`, `pk_load_rows`, `rem_euclid`, `round` | `dev.orbital.util.RustMath` |

The pass reads `mod_data`: the table from `CB_TAB` (1024), the pieces' landing heights below it (word `i * 16 + k * 2 + half` =
the piece's `id`, `f32` bits). The Rust gives the table with the strike (lib.rs) and each landing as `Act::Data`; the Java plan sends
the table as `Plan.Table` at 0 s and each landing as a one-word `Plan.Words` at `id`. The words under `CB_TAB` are zero in the table,
so a `Table` first and the `Words` after it (the plan's order) keeps them.

`Act::Soon` (a stage ahead of those waiting) is `Plan.later` here: `Plan` has no priority between stages. Stages are not metered in
Java, so none needs splitting for fuel; they are cut as the Rust cuts them so the same stages happen at the same times.

## Checking against the Rust

`python3 tools/parity/compare.py crystalbloom --java` (the Rust dumps are committed: `rust-crystalbloom-near.txt.gz` with terrain,
`-far` and `-noterrain` without). It compares every command, sound, shake, edit and run (962,431 runs), read, survey, table and word,
with the pieces' landings written as one-word `words` on the Java side and as `data` on the Rust's (compare.py brings both to one
form). The Rust side writes the table at 0 s itself (`rust/parity.rs`), as lib.rs gives it with the strike.
