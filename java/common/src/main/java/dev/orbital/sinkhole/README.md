# The Sinkhole's plan, Rust to Java

| Rust (`mod/src/strike/`) | Java (`dev.orbital.sinkhole`) |
|---|---|
| `sinkhole_plan` | `ShPlan.plan` |
| `ShGeo`, `ShRing`, `ShSlab`, `sh_front`, the walls' bands (`sh_bands`, `band_*`) | `ShGeo` |
| `sh_table`, `sh_spurts`, the `SH_*` offsets | `ShTable` |
| `sh_give`, `sh_top`, `sh_deep`, `sh_rubble` | `ShDig` |
| `sh_land.rs`: `material`, `MATS`, `mat_words` | `ShMats` |
| `sh_land.rs`: `ColInfo`, `col_info`, `Land`, `read_columns`, `work` | `ShLand` |
| `sh_land_step`, `sh_land_done`, `sh_heights`, `sh_fit`, the survey, `sh_spurt_fx`, `sh_slab_fx` | `ShPlan` |
| `mh`, `vnoise`, `pk_cells`, `pk_load_rows` | `dev.orbital.util.RustMath` (`ShUtil.cells`: `pk_cells` as x0, z0) |
| `tidy` | `dev.orbital.Tidy` (shared by every laser) |
| `Act::Data { index, value }` | a one-word `Plan.Words` (the f32's bits) |
| `Act::Read`, `Survey`, `Words`, `Table`, `Spare`, `Blocks` | `Plan.Read`, `Survey`, `Words`, `Table`, `Spare`, `Edit` |
| `columns::get`, `ground::ready/at` | `Columns.get`, `Columns.ground(tag)` (by the survey's column order) |

The plan draws its random numbers in the Rust's order (a stage's seed is drawn when it is scheduled), so every sound, shake and
particle falls at the same time and place. Parity is proved by `tools/parity/compare.py sinkhole --rust --java` (near, far, close,
noterrain, on the big land: the read reaches 134 blocks round the target).

## Differences from the Rust

- **Biome tints.** The Rust's read answers carry each column's grass, foliage and water tint; `Columns.Answer` has none, so
  `ShPlan.tints` (default: none known, the pass uses its own plains colours and vanilla water) stands in. To use real ones, give
  `Columns.Answer` `int[] tints` (three a column: grass, foliage, water, 0xRRGGBB, 0 unknown) and set `ShPlan.tints` to read them.
- **Waterfalls.** The Rust asks the world how deep the water standing over each surveyed column is (`ground::water`); `Columns`
  keeps only the lower of the two heights, so `ShPlan.water` (default: dry everywhere) stands in. To pour the waterfalls, have
  `Columns` keep, per survey tag, one number a column (the height without leaves less the ocean floor's, where positive, else 0) and set
  `ShPlan.water` to it.
- **Fuel.** There is no fuel meter; the stages are cut as in the Rust (a slab's, a chunk pair's, 3,000 columns a tick).
- The materials' colours in `ShMats.MATS` are numbers (the Rust mod's averages of the game's textures); no game file is in the repo.
