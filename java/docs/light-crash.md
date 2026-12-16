# The light thread's crash (job X1, 2026-12-11)

`java.lang.NullPointerException: Cannot invoke "DataLayer.get(int, int, int)" because "layer" is null` at
`LayerLightSectionStorage.getStoredLevel(97) <- LightEngine.propagateIncreases(183) <- runLightUpdates <- ThreadedLevelLightEngine.runUpdate`,
on a worker thread. In single player the game dies ("Exception on worker thread"); headless the light thread is gone and no later block edit's
light ever finishes. Seen in the Convergence after the Sky Breaks (2 of 8 server suites, 2026-12-04), once with instanced debris landing at the
loaded land's edge (2026-12-01) and, 2026-12-11, in an ORRERY strike's swap aimed at a pit an earlier strike had cut to y -47 (Sodium, Iris and
Distant Horizons; seven later strikes on fresh land did not crash).

## The cause (proven: it is made to happen at will, and does not once the port's task and the guard are in)

The game's light engine keeps a light layer only for a section it has been told holds blocks, and for the 26 sections round one. A section is
told so by `updateSectionStatus`. Nearly every way light reaches a section asks first (`storingLightForSection`), and `checkBlock`'s task does
too. One does not: **`BlockLightEngine.propagateLightSources`** (the game's own use of it is lighting a chunk it generated, which no one is
editing) enqueues every light block its chunk holds, as an increase, with no question asked, and `LightEngine.propagateIncreases` then reads the
stored level of each increase's origin through `getStoredLevel`, which reads the section's layer without a null check. The task finds the
emitters by scanning **the chunk's blocks as they are when the light thread gets to it**, not as they were when it was queued.

The port queues that task for every chunk it finishes (`ActiveEdit.finish0`: the sky light straight down every open column, and the chunk's
emitters, in one task), and tells the engine a section went from empty to holding blocks **at the same finish**, which `FinishBatch` can carry
ticks after the blocks went in (its flush stops at the tick's edit time). So:

1. edit E1 finishes chunk C: its tasks are queued, one of them the light sources of C (P1);
2. before the light thread has run P1, edit E2 puts a light block (glowstone, lava, a lantern...) into a section of C that was empty, with no
   non-empty section within one of it (the engine has no layer there): high over the land, or in a pit the land was cut out of;
3. the light thread runs P1, finds E2's light block, enqueues it, and the engine reads a layer it does not have. E2's own finish, which would have
   told it the section is not empty, is queued behind P1.

The 2026-12-01 sighting with instanced debris at the loaded land's edge is the same race with the game's own `setBlock` putting the block in (a landing is a light block or opens a section) while a
finish's task of the port already waited in the light thread's list: **read, not reproduced** (the game's call tells the engine of the section in the same call, but behind the task). The new task and the guard
cover it alike. The game never meets this without the port: its own block changes tell the engine of an empty section filling in the same call as the change, before a light
check can see the block, and it queues `propagateLightSources` only for a chunk being generated. It is also why every sighting is a strike that
puts land into the air or deep holes (the Sky Breaks and the Convergence's pieces in the air by design, the ORRERY's islands and a pit cut down to
-47): over ground, a section being filled always has a neighbour with blocks, so it has a layer, and nothing is read that is not there. The
ORRERY's swap since 2026-12-11 (`OrLandGate`: `BlockEdits.hidden(true, 300)`, a dozen edits each over most of the disc, `Resend` up to 512 chunks in
flight) only widened the window: more finishes per tick, a light thread further behind.

Ruled out on the way (the code read; each is in the list the job was asked for):

- **Calls off the light thread**: every call into the light engine (`checkBlock`, `updateSectionStatus`, `propagateLightSources`,
  `waitForPendingTasks`, `ColumnFix.checkAll`'s task, `CmdLight.flush`, `Oracle`) is made on the server thread and queued; the engine's own work
  is on its thread. `hasLightWork()` is read from the server thread and read only.
- **`swapSectionMap`**: the port never calls it. The engine drops a section's layer at the end of the batch it was told the section is empty in
  (`markNewInconsistencies`), so within one batch a section keeps its layer: the crash needs the report and the scan in different batches, or the
  report not made yet, which is the case above.
- **Section emptiness reported late or wrongly**: `ActiveEdit.setRun` records a section's emptiness at its first touch (`ChunkWork.touched`) and
  reports a flip at the finish. Right unless the game's own `setBlock` flips the same section between (a block put in and taken out of a section the
  edit emptied or filled): then the engine's idea is the game's last report and the finish compares with the first touch. The task below
  tells the engine every section as it is whenever the chunk's light sources are asked for again, which makes the engine right again at the
  next finish.
- **Sections emptied at the world's bottom**: the floor layer is kept (`FloorKept`); a section emptied above it is an ordinary one.
- **A chunk at the edge of what is loaded, or unloading**: not found to cause it (the game's own task asks `getChunkForLighting`, which an unloading chunk no longer answers, and the engine
  keeps a section's layer to the end of the batch that was told it is empty). The finish skips a chunk that is no longer the loaded one (2026-12-05). The task now also
  checks, on the light thread, that the chunk it was queued for is still the engine's (`getChunkForLighting`, the same call the game's own task
  makes), and `FinishBatch.peek` drops the work of a chunk loaded again as another (its edit's blocks went into the old chunk).
- **The priority queue in front of the light thread** (`ChunkTaskPriorityQueue`): tasks of one chunk at different levels are popped by level,
  not in the order queued. `updateSectionStatus` has level 0 and is popped before a task queued earlier at the chunk's own level, which helps
  while the dispatcher still holds both; it cannot help for a task already handed to the light thread's list, which is the case above.

## What was done

### The reproduction

`LightStressTests` (`fabric/src/gametest`, `-Porbital.test.lightstress=race|stress|plain`, `tools/tests/lightstress.sh`):

- `race`: the order above made on purpose. A task of the test's holds the light thread inside its batch, an edit of the port's puts a glowstone
  into chunk C (finished: P1 queued), the thread is made to begin the batch, a second edit puts a glowstone into an empty section high over
  the land (finished), the thread is let go.
- `stress`: the port's edits over 8 x 8 chunks, rounds of several random edits a tick (floating blobs with light blocks, whole sections filled and
  emptied, pits to the bottom, light blocks put and taken away, a swap's worth over most of a few chunks), the chunks of the region's ring and
  some inside unloaded and loaded again meanwhile, plain `setBlock`s of the game's into sections the edits have not finished, the Orrery's wide mode
  on, and every 100 rounds the light of six chunks compared with a full relight (`Oracle`).
- `plain`: the same blocks changed by the game's own `setBlock`, none of the port's edit or light code.

### What the reproduction showed

All on Fabric, the game's own light engine, 26.3, this machine (other jobs on it besides). "Old" is what the port did until now (`-Dorbital.edit.propagate=vanilla -Dorbital.lightguard=off`),
"new" is what is built.

**`race`** (the order made on purpose, the same each time; four runs of it):

| the finish's light sources | guard | result |
|---|---|---|
| the game's task (old) | off | **the light thread dies**, in the pilot's own trace (`getStoredLevel(97) <- propagateIncreases(183) <- runLightUpdates(167) <- LevelLightEngine.runLightUpdates(58) <- ThreadedLevelLightEngine.runUpdate(184)`), the moment the thread is let go |
| the game's task (old) | on | lives; 1 increase skipped (section 120, 12, 120: the glowstone's, y 200), 1 chunk repair; the glowstone's light 15 with 14 beside it; the oracle finds the light round it as a full relight does |
| the port's task (new) | off | lives; nothing skipped; 15 and 14 |
| the port's task (new) | on | lives; nothing skipped; 15 and 14 |

**`stress`** (the port's own edits over 8 x 8 chunks, 1,500 rounds of 1-4 edits each a run, the Orrery's wide mode on, chunks of the ring unloaded and loaded again, a plain
`setBlock` now and then; seeds 1-5; a light thread made to lag by tasks of the test's of up to 60 ms, as the swap's thousands of checks make it, where it says "lag"):

| config | runs | result |
|---|---|---|
| old, lag | seeds 1, 2, 3 | **crashed in rounds 30, 8 and 14** (the pilot's NullPointerException each time) |
| old, no lag | ring churn, oracle audits: seed 1; rounds 40 ms apart: seeds 3 and 5 | **crashed in rounds 47, 5 and 1,370** (nothing of the test's holds the light thread: its own work and the game's fall behind enough) |
| old, no lag, region's chunks unloaded too | seed 1 | 1,500 rounds, no crash (the same seed as the first of the row above: the crash is by timing) |
| new, lag | seeds 1, 2, 3 (4,888, 6,741, 5,139 light-source tasks queued) | 1,500 rounds each, no crash, nothing skipped, none found its chunk gone |
| new, lag, middle of the region audited | seeds 1, 2, 4 | 1,500 rounds each, **every audit's light (19.2-19.7 million values) matched a full relight: 0 differ** |
| guard only (old task, guard on), lag | seeds 1, 2 | no crash; 8 and 1 increases skipped, 6 and 1 chunk repairs |
| guard only, lag, middle audited | seed 1 (22 skipped, 10 repairs) | 0 of 19.2 million light values differ from a full relight |
| the game's own `setBlock` alone (`plain`), lag | seeds 1, 2, 3 (3,142, 4,321 and 3,020 edits) | 1,500 rounds each, no crash, nothing ever reaches the guard |

**The plain game does not do it alone**: the same blocks through `setBlock` (which tells the engine a section is no longer empty in the same call, and never asks for a chunk's light
sources) 4,500 rounds without a skip. The crash needs the port's task (`propagateLightSources` on a chunk that is being edited); the game uses it only on a chunk it has just made.

**A real client** (Fabric 26.3, Sodium 0.9.2, Iris 1.11.7 without a pack, Distant Horizons 3.3.4, a copy of the pilot's world, render distance 12, terrain on; three ORRERY strikes from one
glass platform at the same ground, `tools/sweep/lightcrash-driver.sh`):

- old: the **third strike crashed the light thread 36 s in (the swap's moment), then the client** ("Exception on worker thread"; the trace above with `lambda$addTask$0(108)` as the pilot's
  had; crash report kept outside the repo with the run). One run.
- new: four strikes at the same ground, no crash, nothing in the log.
- guard only (the old task, the guard on): three strikes at the same ground, no crash; no increase was skipped in that run (the race did not happen in it: the old path's crash is by timing, one strike in
  three here and one in the pilot's eight).
- old, a second run (four strikes): no crash. So the old path crashed in 1 of 2 real runs (1 of 7 strikes); the race is by timing.

**Other engines**: ScalableLux (0.3.0-alpha.0.7): the guard's mixin stood down ("gave way {LightStorageGuardMixin=ScalableLux}"), the light checks went one by one as before, 500 rounds, the
oracle's 6.5 million values matched. Moonrise 1.2.2: the guard's mixin stood down ("gave way {LightStorageGuardMixin=Moonrise}"), the finish asks for no light sources of it (`StarlightRelight`), 500 rounds, no crash (its light has
no oracle: skipped).

**NeoForge** was built (`./gradlew build`), not run: the mixin config is common's and shared; no game of it was started (it needs the card or the dedicated server's EULA).

### About the light the oracle found different

Compared with a full relight (`Oracle`: a chunk's own cells and a block round it, both layers, after the edits have settled):

- In runs where the region's own chunks were unloaded and loaded again (`churn=all`), and at the region's edge next to a ring chunk, thousands of values differ whatever the code: the game
  leaves light that a neighbour spilled over a chunk's edge stale while that neighbour is unloaded and edited. The test tells these and does not fail on them; its oracle audits only the
  sixteen chunks in the middle of the region, whose neighbours are never unloaded (churn of the ring alone, the default).
- Audited so, the new path matched a full relight in seeds 1, 2 and 4 (19.2-19.7 million values each: 0 differ) and not in seeds 3 and 5 (280 and 1,574 values of 19.7 and 17.7 million; 1,494 with
  no plain `setBlock` between). The same 280 of seed 3 come out of every config that was run on it: the old task with the guard on (33 increases skipped and 8 chunk repairs, no plain
  `setBlock`: 280; with them 280 and 653), the new with `openEdges` off (300), **the old way of checking every skin with no light-source task at all** (`-Dorbital.edit.light=legacy`: 300), and
  the new at a slower pace and no lag (280). So they are not the new task's, not the guard's, nor a skip's: the edits of that seed leave a few dim values (1-3) in the open air that a full relight
  does not have, or lack some it has (0 against 1-3 the other way in other chunks), next to light blocks the edits removed or put in. Not looked into further; it is what the port's skin of light checks has always
  left in these (seed 4's 6 values on a chunk's border under the guard-only path are the same kind).
- After a guarded skip the light is what it would have been without one: the race's chunk (1 skipped, 1 repair) matches a full relight (0 of 248,832 values differ); seed 1 (22 skipped, 10 repairs) 0 of 19.2 million
  differ; and where the seed has its own differences the count is the same with and without skips: seed 3 with 33 skipped and 8 repairs 280, with none 280; seed 5 with 4 skipped and 3 repairs 1,494, with none 1,494 (no plain
  `setBlock` in either pair).

### The cure, in two levels

(a) **The cause, in the port** (`ColumnFix.propagate`): the finish's light sources are queued as one task of the same place in the queue that first
tells the engine every section's emptiness as it is *when the task runs* (the sections the scan will then find), then does what the game's task does.
It is the game's `propagateLightSources` with the engine told what it is about to read. A chunk no longer the engine's by then is left out.
`-Dorbital.edit.propagate=vanilla` queues the game's own task again (for comparing). Engines of other mods (ScalableLux, Starlight, Phosphor,
Moonrise) get the game's call, as everything of the finish does for them.

(b) **A guard that holds whatever the cause** (`mixin/LightStorageGuardMixin`, `world/edit/LightGuard`): the one layer lookup in
`getStoredLevel` is handed a layer of level 16 where there is none. The engine drops the increase as it drops any stale one (the origin's level
does not equal the level the increase carries), nothing is read or written, and the thread lives. Every other read and write in that path was
checked: `checkNode` (both engines), `propagateIncrease` and `propagateDecrease`, the sky engine's sources and its empty-section walk each ask
`storingLightForSection` (or `getDataLayerToWrite`) before they read or write a layer, and the sky engine's `propagateLightSources` does too;
`propagateIncreases` reading the origin is the only unguarded read, and it is the only one that the guard changes. The cost is the comparison against null the
method made anyway (it dereferenced the layer): the hook is one `INVOKE` redirect, with the miss path out of line. `require = 0`, in `MixinAudit`'s
features, standing down where the engine is not the game's (ScalableLux, Starlight, Phosphor, Moonrise). A miss is counted, logged once a session
at INFO with the section (`light engine: a block light increase was handed to section (x, y, z), which holds no light ...`) and the chunk queued
again by `LightGuard.repair` (the server thread, once a tick, from `BlockEdits.tick`: the same task as a finish's, so the engine is told each
section first), a chunk at most 6 times until 200 ticks pass without a skip.

`-Dorbital.lightguard=off` hands the engine null again (the crash back: a test hook).

## Numbers

### Server ticks and edit speed, before and after (the server game test, terrain on, the oracle on; one pair of runs a laser, other jobs on the machine)

Before = `-Porbital.edit.propagate=vanilla -Porbital.lightguard=off` (the finish's light sources as the game queues them, nothing hooked), after = as built. The edit engine's own summary:

| laser | | worst tick ms | ticks over 50 ms | edit ticks (ms in them) | chunk finishes (ms) | light-source tasks queued synced |
|---|---|---|---|---|---|---|
| Orrery | before | 145.8 | 3 | 387 (315) | 4,657 (131) | 0 |
| Orrery | after | 165.0 | 5 | 392 (442) | 4,883 (164) | 4,075 |
| Convergence | before | 160.9 | 5 | 442 (398) | 4,214 (183) | 0 |
| Convergence | after | 121.8 | 4 | 527 (270) | 3,982 (120) | 3,514 |
| Earthquake | before | 184.5 | 5 | 495 (933) | 1,431 (243) | 0 |
| Earthquake | after | 143.3 | 5 | 509 (735) | 1,431 (206) | 1,399 |

The differences go both ways between the pairs (the Orrery's edit time and finish time up a little, the Convergence's and the Earthquake's down), and are what two runs of the same build differ by
on this shared machine; none of the three laser tests changes its result. (The Convergence fails its test in both for its 18-20 pieces left in the air by design, as `leftovers.tsv` records.) Per
finish the new task costs the server thread what the game's did: it queues one task of the same kind (`ADD_TASK` in place of `propagateLightSources`'s own) and takes the chunk's section array;
on the light thread it makes 24 `updateSectionStatus` calls (a map lookup each, nothing changing when the section is as the engine thinks it) before the same work. The guard is a null
comparison on the light thread's one hot read; a light-thread time of it was not measured apart (nothing in the light engine's work shows in the server's tick).

## What is left

- The cause is proven for the pilot's trace (the identical one made at will in the game's server, in 8 of 9 old-path headless runs, and in a real client with the pilot's mods);
  that it is the only way to that trace is the best reading (the engine's one unguarded enqueue is the only one found, and the guard covers any other).
- The real client's old path crashed in 1 of 2 runs (1 of 7 strikes); the new path ran 4 strikes, the guard-only 3, without a crash. Three runs of a timing fault prove little alone; the headless
  runs (old path: 8 crashes in 9 runs; new: none in 22 runs, 18 stress and 4 race, of 1,500 rounds each for the stress; guard only: none in 13) and the engine-level unit test are what the cure stands on.
- Not tried: NeoForge in a running game (built only), Windows, macOS, a dedicated server with players, Voxy, Iris with a pack, other game versions (the guard's `require = 0` and `MixinTargetsTest` say what a
  version that moves the call does: the hook is off and `MixinAudit` says so).
- Not measured apart: the light thread's own time with the guard (one comparison against null in the hook).
- The few dim stale light values the oracle finds in some seeds (above) are not this job's and are not understood.

## Files

`common/src/main/java/dev/orbital/world/edit/LightGuard.java`, `ColumnFix.java` (`propagate`), `ActiveEdit.java` (one call), `FinishBatch.java` (`peek`), `Tuning.java`, `Oracle.java` (`record` public),
`world/BlockEdits.java` (the repair each tick, the summary line), `mixin/LightStorageGuardMixin.java`, `MixinAudit.java` (feature, stand-down), `orbitallaser.mixins.json`;
tests: `common/src/test/.../world/edit/LightGuardTest.java` (the engine's throw and the guard's skip on the real `BlockLightEngine`), `fabric/src/gametest/.../LightStressTests.java`,
`tools/tests/lightstress.sh`, `tools/sweep/lightcrash-driver.sh`; `AGENTS.md`, `docs/TESTING.md`.
