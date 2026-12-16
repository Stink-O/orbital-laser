# The Fold's plan, Rust to Java

| Rust (`mod/src/strike/fold.rs`, `fold_land.rs`) | Java (`dev.orbital.fold`) |
|---|---|
| `fold_plan` (the sounds, jolts, the eruption's push), `land_plan`, `load_rows` | `FdPlan` |
| the beats `FD_*`, `FdWedge`, `fd_wedge`, `fd_turn`, `fd_pin`, `fd_lie`, `fd_survey`, `fd_level`, `fd_front`, `fd_hold_areas` | `FdGeo` |
| `mandala`, `Shape`, `facet`, `panel_crack`, `kite_drop`, `bowl`, `plate`, `fate`, `shift`, `fissure`, `ring_crack`, `fd_cut` and what it makes (`Cut`, `Zone`), `charred`, `ejecta` | `FdShape` |
| `Wave`, `fd_tick`, `fd_cost` | `FdWave` (rod.rs's `Sector`, `sectors`: `dev.orbital.land.Wave`) |
| `fd_col`, `fd_part`, `fd_fell`, `fd_rubble`, `fd_heaps`, `fd_thrown`, `fd_peel`, `fd_embers`, `cut_of`, `bared`, `wall` | `FdBlast` (rod.rs's `Due`: `dev.orbital.land.Due`) |
| `Work`, `Job`, `fd_work` (the chain of stages) | `FdWork` (the read: `dev.orbital.land.LandRead`; its own loop, with the meter) |
| rod.rs's `Column`, `Land`, `ring_columns`, `take_in_grid` (with `tall`) | `dev.orbital.land.Land` (FD_READ, FD_BELOW, FD_ABOVE, FD_PARTS, `tall`: `FdLand`) |
| `strike.rs`'s `mh`, `vnoise` | `dev.orbital.util.RustMath` |
| `strike.rs`'s `tidy` | `dev.orbital.Tidy` (shared by every laser) |
| lib.rs: the land's level survey and `params[10]` | `FdLevel` (asked and handed over by `Strike`) |
| lib.rs: `render::set_warp`, `warp_on`, `hold_world`, `hold_world_within` | `client/FoldWarp` (calls `client/warp/WorldWarp`) |

The stages keep the Rust's cadence where it shows in the plan: the 15 stages the Rust spends filling its land's square before the first
read (`FdWork.GROW_STAGES`), two reads asked a stage while fewer than eight are in flight, one answer taken in a stage (the Rust's fuel
meter lets one in: `Land.takeIn` returns what it counts), so the reads go out at the Rust's times. The Rust's meter splits the later
stages finer than the port needs (`FEWER_JOBS` in `tools/parity/compare.py`).

Check against the Rust with `python3 tools/parity/compare.py fold --rust --java`.
