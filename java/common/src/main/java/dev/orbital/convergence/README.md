# The Convergence's plan, Rust to Java

| Rust (`mod/src/strike/convergence.rs`) | Java (`dev.orbital.convergence`) |
|---|---|
| `CV_*` (the beats and the geometry the pass shares), `cv_meet_y`, `cv_seam`/`cv_face_seam`/`cv_side`, `cv_table`, `cv_crack_line`, `cv_crack_columns`, `cv_crack`, `cv_pillars`, `cv_islands` | `CvGeo` (the seam lives in the instance, laid once per strike: the Rust keeps it in a thread-local) |
| `convergence_plan`, `cv_jolt`, `cv_crack_step`, `cv_surge_dist`, `cv_surge_felt` | `CvPlan` |
| `cv_sounds`, `cv_tiers`, `cv_gain*`, `cv_file`, `cv_boost`, `cv_play` | `CvSounds` |
| `Kind`, `Column`, `Land`, `take_in`, `read_columns` | `dev.orbital.land.Land` (CV_READ, CV_BELOW, CV_ABOVE, CV_PARTS: `CvLand`) |
| `Shape`, `bowl`, `heap`, `scorched`, `ejecta`, `charred`, `nether_top`, `pale_top`, `seam_block`, `new_ground`, `water_near`/`lava_near`, `lava_worked`, `seal_lo` | `CvLandShape` (`wet_near`: `Land.wetNear`) |
| `Wave`, `cv_carve_cost`, `cv_cost` | `CvWave` (`Sector`, `sectors`: `dev.orbital.land.Wave`) |
| `cv_blast_col`, `cv_blast_part`, `cv_fell`, `cv_rubble`, `cv_after_pillars`, `cv_thrown` | `CvBlast` (`Due`: `dev.orbital.land.Due`) |
| `cv_pre_part`, `cv_islands_part` | `CvPre` |
| `Work`, `Job`, `cv_work` | `CvWaveWork` (the read: `dev.orbital.land.LandRead`; the loop: `Chain`) |
| `tidy` | `dev.orbital.Tidy` (shared by every laser); `mh`, `vnoise`, `pk_load_rows` and Rust's number handling: `dev.orbital.util.RustMath` |
| `Act::Table`, `Act::Words` | `Plan.Table`, `Plan.Words` (the plan uses no `Act::Data`) |
| `Act::Shove` | `Plan.Shove` |
| `Act::Sound` with no point | `Plan.csound` (no listener set: the sounds follow the player, as the Rust's) |

What differs from the Rust:

- `/orbital tune` (crater, depth, turn, knock, jolt, islands) has no port: its defaults (84, 42, 220, 1, 1, 7) are fixed.
- The islands' block sprites (`cv_sprites`, the game's atlas) are not in the server's table (word 48 stays 0): the client fills them as the
  table arrives (`client/BlockAtlas`), so the pass draws the game's own textures.
- The Rust's fuel meter (`CV_STAGE_SOFT`) is not ported: the land's chain of stages packs by `BUDGET` alone, so it takes about half as many ticks
  (`job` lines in the parity dumps, accepted in `compare.py`'s `FEWER_JOBS`). Every event the stages make is timed by the strike's clock.
- The pass reads the terrain bit (`params[15] += 0.25`: its cracks' trenches are dug in the picture only where the land is not cut) from
  the strike's `arrival` field, which the Convergence's strike fills with 1 for terrain on (`Strike`), as no other non-ship laser uses it.

Check against the Rust with `python3 tools/parity/compare.py convergence --rust --java`.
