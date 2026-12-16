# The Java port's documents

For players, the top of `java/`: [README.md](../README.md) (what the mod is, the wheel, the lasers, the commands) and
[INSTALL.md](../INSTALL.md) (installing it, the optional mods, server and pack settings). For working on it, start with
[AGENTS.md](../AGENTS.md) and [PARITY.md](../PARITY.md), then:

| Document | What it is for |
|---|---|
| [DESIGN.md](DESIGN.md) | How the port works: a strike from the hold to its end, plans, the land, passes, the world warp, sound, settings |
| [BUILD-AND-TEST.md](BUILD-AND-TEST.md) | Building it, starting the game, the tests in brief, and what to check before a change is done |
| [TESTING.md](TESTING.md) | Every test tool in full: memory caps, the headless server tests, the offscreen client test, driving the game, play tests |
| [PARITY-CHECKLIST.md](PARITY-CHECKLIST.md) | The Horizon version's features one by one (lasers, items, the wheel, commands, settings), and where the port stands |
| [MINECRAFT-26.3-NOTES.md](MINECRAFT-26.3-NOTES.md) | What the port relies on in Minecraft 26.3 and its loaders: the GPU API, depth, shaders, items, chunk tickets |
| [../tools/README.md](../tools/README.md) | The tools: making the shaders, testing, measuring |
| [SOUND-CREDITS.md](SOUND-CREDITS.md) | Where the Orbital Override's own sounds come from |
| [footprints-measured.md](footprints-measured.md) | The wheel's target views measured against strikes fired headless |

Older notes elsewhere may point to `docs/round-*` and other working reports by date: those were the reports of each round of
work on the port and are not part of the published source.
