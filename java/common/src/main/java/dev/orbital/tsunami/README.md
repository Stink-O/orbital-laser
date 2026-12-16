# The Tsunami's plan, Rust to Java

| Rust (`mod/src/strike/tsunami.rs`, `ts_sounds.rs`, `surge.rs`) | Java (`dev.orbital.tsunami`) |
|---|---|
| `TsGeo`, `TS_*` (the model the pass shares) | `TsGeo` |
| `tsunami_plan`, `mask`, `swath_chunks`, `load_rows` | `TsPlan` |
| `ts_sounds` | `TsSounds` |
| `table_words`, `map_cell`, `TS_KINDS`, `TSB`/`TSM` | `TsTable` |
| `HU_BLOCKS`, `hu_block`, `bk_words`, `kind_of`, `stays`, `soil_of`, `wreck_ok` | `TsBlocks` (over `dev.orbital.util.BlockTable`, which reads `assets/orbitallaser/data/tsunami_blocks.txt`, the table made from `hu_blocks.rs`, for the Tsunami, the Hurricane and the Sky Breaks; the words carry the blocks' colours, the client fills in the textures) |
| `ts_work`, `ts_chunk`, `ts_ponds`, `ponds`, `scoured`, `coherent` | `TsLand` |
| `fvnoise`, `meter::spend` | `TsUtil` (`Meter` counts the Rust's work, so a stage works as many chunks as the Rust's) |
| `smooth`, `pcg`, `mh` | `dev.orbital.util.RustMath` |
| `surge.rs` | `TsSurge` (the logic, as surge.rs), `TsCarrier` (plays it on the firer each server tick), the carries' link (`CarryLink`, `CarryFollow`, `client/CarryClient`, `CarryNet`) |

The land: every chunk of a swath about 700 across is read (`Plan.Read`, 96 chunks a read, three out at a time) in the order the
front reaches it, then changed on one tick (`Plan.Edit`) a second after its water is deep. The meter is reset as each stage begins
(the Rust's tests do the same); the Rust's real game keeps it across a tick's other work.

The carry is the one thing the Rust does through a fork call the port has no equivalent of (`world.carry-player`). The port's
(shared by every carry, `dev.orbital.CarryLink`, `CarryFollow`, `client/CarryClient`): each server tick the plan's move is worked
out from where the firer's client said the moves before left them plus the moves sent since (`CarryNet.Ack`), and sent
(`CarryNet.Carry`, numbered); their client makes the moves one a tick, in order, in the player's own travel in place of their own
movement (collision move, no gravity, no drag, no water's push, out of creative flight) before the tick's position goes to the
server, and turns their view; a late move is guessed and set right when it comes. The end goes the same way, the throw with it
(as the Rust's `world.push-player` while carried).

Check against the Rust with `python3 tools/parity/compare.py tsunami --rust --java`, and `./gradlew test --tests 'dev.orbital.tsunami.*'`.
