# The Payload's plan, Rust to Java

| Rust (`mod/src/strike/payload.rs`) | Java (`dev.orbital.payload`) |
|---|---|
| `payload_plan` (all but `if terrain`) | `PayloadPlan.plan` |
| `if terrain { ... }` | `PayloadLand.schedule(p, laser, geo.seed)` (the land agent's), called after the plan's own random numbers are drawn |
| `PlGeo`, `PL_SEEN/TURN/HIT`, `PL_GROUND_V` | `PlGeo` |
| `pcg`, `mh`, `vnoise`, `pk_load_rows` and Rust's number handling | `dev.orbital.util.RustMath` |
| `pl_table`, `pl_puffs`, `pl_fragments`, `pl_debris_words`, `PL_*` offsets | `PlTable` |
| `pl_hf_reach/columns/ground/shelter/pack` | `PlTable.hfReach/hfColumns/hfGround/hfShelter/hfPack` |
| `pl_hf_step` | `PayloadPlan.hfStep` |
| `pl_jolt`, `pl_far` | `PayloadPlan.jolt`, `PayloadPlan.far` |
| `Act::Table`, `Act::Words`, `Act::Survey` | `Plan.Table`, `Plan.Words`, `Plan.Survey` |
| `Act::Shake` | `Plan.shake` (`@shake`) |
| `Act::Sound` (no position) | `Plan.csound` with no listener set: `playsound ... master @s ~ ~ ~` |
| `ground::new_tag/ready/at/water` | `Columns.newTag`, `Columns.ground(tag)` (null until answered) |

The table is sent in three parts, as in the Rust: 0.05 s the 848-word table and the debris words (`PL_DB`), 0.1 s the
survey, 0.4 s the heightfield stages (`PL_HF`). Offsets: `PL_P` 16, `PL_PF` 400, `PL_FR` 560, `PL_HF` 1024, `PL_DB` 10496.

The Payload has no screen flashes and no chat bars, so the plan has none.

## Checking against the Rust

`java/tools/PlCheck.java` compares the Java plan (every command, sound, shake, table and word hash, with the stages
worked out) and the whole table, heightfield and debris words with what the Rust writes, bit for bit. The Rust side is
`tools/PlDump.rs.txt` (appended to payload.rs) and the existing `pl_write_table` ignored test. See PlCheck's header.
