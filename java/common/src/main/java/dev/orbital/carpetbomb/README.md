# The Carpet Bomb's plan, Rust to Java

| Rust (`mod/src/strike/carpet.rs`) | Java (`dev.orbital.carpetbomb`) |
|---|---|
| `carpet_plan` | `CpPlan.plan` |
| `CpGeo`, `Bomb`, `CP_*`, `cp_bomb_words`, `cp_debris_words` | `CpGeo` (`bombWords`, `debrisWords`) |
| `Blast` (its shapes) | `CpBlast` |
| `payload::scorched`, `payload::ejecta` | `payload/PlShape.scorched`, `PlShape.ejecta` |
| `Land`, `cp_read_columns`, `cp_land_step` | `CpLand` |
| `cp_blast_rows`, `cp_tidy`, `cp_felled`, `cp_rubble_and_thrown` | `CpStages` |
| `cp_load_boxes`, `cp_sounds`, `cue`, `cp_hf_step`, `nearest` | `CpPlan` |
| `payload::Column`, `take_in_each` | `payload/PlLand.Column`, `PlLand.takeInEach` (the Payload's, as carpet.rs uses payload.rs's) |
| `tidy` | `dev.orbital.Tidy` (shared by every laser) |
| `mh`, `vnoise` | `dev.orbital.util.RustMath` |
| `Act::Table`, `Act::Words`, `Act::Survey`, `Act::Read`, `Act::Shove`, `Act::Spare`, `Act::Blocks` | `Plan.Table`, `Plan.Words`, `Plan.Survey`, `Plan.Read`, `Plan.Shove`, `Plan.Spare`, `Plan.Edit` |
| `Act::Sound` (no point) | `playsound orbitallaser:EVENT master @s ~ ~ ~ VOL PITCH` (`CpPlan.cue`; other lasers' events: `payload.*`, `nuke.blast_alt`) |

The pass is `carpetbomb.wgsl`, built by `tools/build_shader.py carpetbomb` into `carpetbomb.fsh` (QUALITY FULL) and
`carpetbomb_half.fsh` / `carpetbomb_join.fsh` (QUALITY FAST), drawn from laser index 18. The table is sent as the Rust does: 0.05 s the header and
the bombs (`bombWords(null)`) and the debris (`CP_DB`), 0.1 s the survey, 0.4 s the heightfield (`PL_HF`) with the bombs' real ground heights.

Check against the Rust with `python3 tools/parity/compare.py carpetbomb --rust --java` (a Rust copy in `PARITY_RUST`).
