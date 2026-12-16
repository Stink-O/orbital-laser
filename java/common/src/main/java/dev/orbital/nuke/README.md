# The Nuke's plan, Rust to Java

| Rust (`mod/src/strike/nuke.rs`) | Java (`dev.orbital.nuke`) |
|---|---|
| `nuke_plan` (all but `if terrain`) | `NukePlan.plan` |
| `if terrain { ... }` | `NukeLand.schedule(p, laser, geo)` (the land agent's), called after the plan's own random numbers are drawn |
| `NkGeo`, `NK_SEEN/TURN/HIT/BURST/COOL`, `NK_GROUND_V` | `NkGeo` (fields `seed`, `path`, `wind`) |
| `pcg`, `mh`, `vnoise`, `pk_load_rows` and Rust's number handling | `dev.orbital.util.RustMath` |
| `nk_table`, `nk_puffs`, `nk_fragments`, `nk_debris_words`, `NK_*` offsets, `nk_hf_reach` | `NkTable` |
| `nk_hf_columns/ground/shelter/pack` (the same code as the Payload's) | `PlTable.hfColumns/hfGround/hfShelter/hfPack` |
| `nk_hf_step` | `NukePlan.hfStep` |
| `nk_jolt`, `nk_far`, `nk_shock_vol` | `NukePlan.jolt`, `far`, `shockVol` |
| `Act::Shove` | `Plan.Shove` |

The sounds are plain `csound`s with no listener (`playsound ... master @s ~ ~ ~`), late by the distance from the burst point
(343 blocks a second), as the Rust's `Act::Sound` with no position. The Nuke has no screen flashes and no chat bars.

Check against the Rust with `java/tools/NkCheck.java` (its header says how; the Rust side is `tools/NkDump.rs.txt`).
