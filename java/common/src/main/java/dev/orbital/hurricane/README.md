# The Hurricane's plan, Rust to Java

| Rust (`mod/src/strike/hurricane.rs`, `hu_blocks.rs`, `carry.rs`) | Java (`dev.orbital.hurricane`) |
|---|---|
| `HU_*`, `spin`, `spin_int`, `wind_shape`, `omega`, `front_t`, the rings' numbers, `TreeRec` and its path, `tree_landing`, `tree_cells` | `HuGeo` |
| `HU_BLOCKS`, `hu_block`, `bk_rgb`, `bk_words`, `stays`, `whole`, `Kinds` | `HuBlocks` (over `dev.orbital.util.BlockTable`, which reads `assets/orbitallaser/data/tsunami_blocks.txt` once for the Tsunami, the Hurricane and the Sky Breaks), `HuLand.Kinds` |
| `read_columns`, `take_in`, `Col`, `Land`, `Pal`, `dig_at`, `torn`, `col_top`, `left_top`, `hu_sectors`, `sector_cells`, `chunk_t`, `wall_delay` | `HuLand` |
| `hu_column`, `house_piece`, `land_it` | `HuColumn` |
| `Work`, `hu_work`, `table_words`, `hu_landings` | `HuWork` |
| `hu_flash_list`, `hu_thunder` | `HuThunder` |
| `hurricane_plan`, `mob_second`, `hu_table_empty` | `HuPlan` |
| `carry.rs` | `HuCarry` (the logic), `HuCarrier` (plays it on the firer each server tick), the carries' link (`CarryLink` on the server, `CarryFollow` and `client/CarryClient` on their client, `CarryNet.Carry`/`Ack`) |
| `meter::spend`, `vnoise` | `HuUtil` (`Meter` counts the Rust's work, so a stage works as many columns as the Rust's) |
| `pk_load_rows`, `pcg`, `mh` | `dev.orbital.util.RustMath` |

The land: every column out to 180 is read (`Plan.Read`, 24 rings), then worked in rings from the middle out as the wind's front
reaches them (`HuWork.work`), each chunk's edits on one tick (`Plan.Edit`). The pass's table (`Plan.Table`, then `Plan.Words`) is
the Rust's: the block types' words, the trees' records, the rings' colours, the land's height. The Rust's one-word `Act::Data` is a
one-word `Plan.Words`. The words that name a block's sprites stay 0 in the server's table; the client fills them from the game's
block atlas as the words arrive (`client/BlockAtlas`, `tools/build_shader.py`'s [atlas]), so the pass draws the game's own textures,
and the block's average colour far off, as the Rust's (`-Dorbital.atlas=off` draws the average colours everywhere).

The meter is reset as each stage begins (the Rust's tests do the same). The Rust asks the game for a block's sprites the first time
the block goes in the table, which counts 40,000 of its meter: the port counts it too (`HuBlocks.words`), once a block for the
JVM's life as the Rust does for the process's, so a stage ends where the Rust's does. Run all of a laser's parity scenarios together.

The carry is the one thing the Rust does through a fork call the port has no equivalent of (`world.carry-player`), done as the
Tsunami's surge does it: each tick the server sends the move, the firer's client makes it at the end of its tick and turns their
view; the end sends the throw (`Net.Push`, the Rust's `world.push-player`). The game's answer to a carry ("they broke free") is
the sneak counted on the server (half a second).

Check against the Rust with `python3 tools/parity/compare.py hurricane --rust --java`, and `./gradlew test --tests 'dev.orbital.hurricane.*'`.
