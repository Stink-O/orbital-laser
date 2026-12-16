# The Rod from God's plan, Rust to Java

| Rust (`mod/src/strike/rod.rs`) | Java (`dev.orbital.rod`) |
|---|---|
| `rod_plan` (all but `if terrain`) | `RodPlan.plan` |
| `if terrain { ... }` | `RodLand.schedule(p, laser, geo)`, called after the plan's own random numbers are drawn |
| `RdGeo`, `RD_SEEN/HIT/BURST`, `RD_GROUND_V` | `RdGeo` (fields `seed`, `dir`, `wind`) |
| `pcg`, `mh`, `vnoise`, `pk_load_rows` and Rust's number handling | `dev.orbital.util.RustMath` |
| `rd_table`, `rd_debris_words`, `RD_*` offsets, `rd_hf_reach` | `RdTable` |
| `rd_hf_columns/ground/shelter/pack` (the Payload's code) | `PlTable.hfColumns/hfGround/hfShelter/hfPack` |
| `rd_hf_step` | `RodPlan.hfStep` |
| `rd_jolt`, `rd_far` | `RodPlan.jolt`, `RodPlan.far` |
| `Kind`, `Column`, `Land`, `take_in`, `read_columns`, `ring_columns`, `take_in_grid`, `wet_near` | `dev.orbital.land.Land` (RD_READ, RD_BELOW, RD_ABOVE, RD_PARTS: `RdLand`) |
| `Shape`, `bowl`, `heap`, `scorched`, `ejecta`, `charred`, `blessed_flower`, `new_ground`, `seal_lo` | `RdLandShape` |
| `Wave` (the carve and the lining), `rd_carve_cost`, `rd_cost` | `RdWave` (`Sector`, `sectors`: `dev.orbital.land.Wave`) |
| `rd_rod_col`, `rd_rod_base`, `rd_heave` | `RdRod` |
| `rd_blast_col`, `rd_blast_part`, `rd_fell`, `rd_rubble`, `rd_thrown` | `RdBlast` |
| `Work`, `Job`, `rd_work` | `RdWaveWork` (the read: `dev.orbital.land.LandRead`; the loop: `Chain`; `Due`: `dev.orbital.land.Due`) |
| `tidy` | `dev.orbital.Tidy` (shared by every laser) |
| `Act::Shove` | `Plan.Shove` |
| `Act::Sound` with a point (the rod's hum) | `playsound EVENT block @s X Y Z V P`, sent by `StrikeViewers.followingSound` as a sound packet to the firer, fading with distance as Horizon's |

The sounds are plain `csound`s with no listener (`playsound ... master @s ~ ~ ~`), late by the distance from the impact (343 blocks a
second), as the Rust's `Act::Sound` with no position. The Rod has no screen flashes and no chat bars. Its impact frames are the
shader's (`rod.fsh`), switched by `ClientState.impactFlags()` through the pass's params[15] (`/orbital impactframes`).
