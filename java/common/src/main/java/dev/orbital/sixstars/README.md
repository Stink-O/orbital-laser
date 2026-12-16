# The Six Stars' plan, Rust to Java

From 0.5.18's `mod/src/strike/sixstars.rs` (new in 0.5.17). Its land is the Rod's land work over a star-shaped crater, so most of
this package follows `dev.orbital.rod`, copied rather than shared (the Rod's classes are package-private and read 256 in 48 rings;
the Six Stars reads 272 in 52).

| Rust (`mod/src/strike/sixstars.rs`) | Java (`dev.orbital.sixstars`) |
|---|---|
| `sixstars_plan` (all of it), `ss_jolt`, `ss_tiers`, `ss_play`, `ss_sounds`, `ss_hf_step` | `SixStarsPlan` |
| `SS_*` clock, `SsGeo`, `ss_puffs`, `ss_fragments`, `ss_table`, `ss_debris_words`, `ss_hf_reach/columns/shelter/pack` | `SsGeo` (the heightfield's columns, ground and packing are the Payload's `PlTable`; its shelter its own: from 40 out, 10 up) |
| `star_edge`, `Shape`, `bowl`, `heap`, `crack`, `scorched`, `ejecta`, `burnt`, `charred`, `band`, `knocked`, `new_ground`, `floor_of`, `seal_lo`, `ss_tip`, `plough_t`, `wreck`, `wreck_block` | `SsShape` |
| `Wave`, `ss_carve_cost`, `ss_cost` | `SsWave` (rod.rs's `Sector`, `sectors`: `dev.orbital.land.Wave`) |
| `ss_blast_col`, `ss_blast_part`, `ss_fell`, `ss_rubble`, `ss_thrown` | `SsBlast` (rod.rs's `Due`: `dev.orbital.land.Due`) |
| `Work`, `Job`, `ss_work` | `SsWork` (the read: `dev.orbital.land.LandRead`; the loop: `Chain`) |
| rod.rs's `Kind`, `Column`, `Land`, `ring_columns`, `take_in_grid`, `wet_near` | `dev.orbital.land.Land` (SS_READ, SS_BELOW, SS_ABOVE, SS_PARTS: `SsLand`) |
| strike.rs's `tidy` | `dev.orbital.Tidy` (shared by every laser) |
| `mh`, `vnoise`, `pk_load_rows` and Rust's number handling | `dev.orbital.util.RustMath` |
| `Act::Table`, `Act::Words`, `Act::Survey`, `Act::Read`, `Act::Shove` | `Plan.Table`, `Plan.Words`, `Plan.Survey`, `Plan.Read`, `Plan.Shove` |
| `Act::Sound` with no point | `Plan.csound` (no listener set: in the player's ears, late by the distance as the Rust's) |

What differs from the Rust:

- The Rust's fuel meter (`meter::full`, `meter::room`) is not ported: the land's chain packs its stages by `BUDGET` alone, so it can
  run fewer stage ticks than the Rust (`job` lines, accepted in `compare.py`'s `FEWER_JOBS`). Every event the stages make is timed by
  the strike's clock.
- The pass's flashes are softened by the wheel's FLASHES row or `/orbital impactframes off` (params[15] bit 2, as the Rust's `flags_of`).

Check against the Rust with `python3 tools/parity/compare.py sixstars --rust --java` (`PARITY_RUST` a checkout of 0.5.18).
