# The Planet Killer's plan, Rust to Java

| Rust (`mod/src/strike.rs`, `pk_*`) | Java (`dev.orbital.planetkiller`) |
|---|---|
| `planetkiller_plan` | `PkPlan.plan` (sounds, shakes, particles, kills, forceloads, then the land) |
| `PK_*`, `pk_emitter/crack/crack_at/crack_time`, `pk_depth`, `pk_vol`, `pk_dig_t/land_t/flat_t/queue_t`, `pk_cells`, `pk_forceload` | `PkGeo` |
| `pk_stone`, `pk_heat`, `pk_floor_top`, `pk_bowl`, `pk_shaft_r`, `pk_ray`, `pk_on_crack` | `PkStone` |
| `pk_dig_cell`, `pk_clear`, `pk_tidy_edge`, `pk_crater` | `PkDig` |
| `pk_rim`, `pk_char`, `pk_rubble`, `pk_fissure`, `pk_ejecta`, `pk_sector_box` | `PkRim` |
| `mh`, `vnoise`, `pk_load_rows`, Rust rounding and `{:.N}` | `dev.orbital.util.RustMath` |
| `tidy` | `dev.orbital.Tidy` (shared by every laser) |

The pass reads no `mod_data` table (the Rust sends none: its towers and cracks the shader works out from the same hashes), so the
plan sends no `Plan.Table` or `Plan.Words`.

Check: `python3 tools/parity/compare.py planetkiller --java` (the `near` scenario, with terrain, is 3.2 million runs; the others
are the sounds from other distances without terrain). `./gradlew parityDump --tests '*PkStageTimes*' -i` prints the stages' work
per tick, warm.
