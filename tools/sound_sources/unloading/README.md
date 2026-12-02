# Recordings used by tools/sounds_unloading.py (the Unloading's land, and its designed voice)

All are CC0 (public domain dedication) on Freesound, used here as the MP3 previews Freesound serves. The long ones are
excerpts cut on MP3 frames (a stream copy: nothing re-encoded); the seconds below are of the original. The builder also
reads `../earthquake/rockcrack03_489905.mp3`, `../earthquake/rock_destroy_524312.mp3` (every rock break: `grains`, 4 ms
before each onset to 0.28 s on or the next break; also the grain of the designed voice's breaks, `rock_grain`) and
`../skybreak/glass_pane_675853.mp3` (the sky's plates: its breaks played 3.2 to 4.4 times as long, nothing left over
1.8 kHz).

The designed voice in the mod (`VOICE` 2: the scan's twelve beats, every switch-off and switch-on, the last scan's read-out, the seat's last beat, the catch's three) is the land's own sound failing as an audio buffer does, never an
oscillator: a grain of the rumble with stone moving in it (`land_grain`, `stone`: a stretch taken at random from
`slab_door`, `rock_moved`, `rock_sliding` or `cracking`, played 1.3 to 2.2 times as long) or of a rock break
(`rock_grain`), repeated tighter, slower or quicker, played once whole, turned round into itself or held frozen, its
sample rate and depth dropped, nothing of it left over about 2 kHz (`gesture`, `stutter`, `crush`). Wherever a second
or more of `rock_sliding`, `slab_door`, `rock_moved`, `stone_slab` or `cracking` is used it is played 1.8 to 2.7 times
as long (`DEEP`): deeper and slower. Real weight (`heavy`: the seat, the reload's turn and seatings, the head of the
end's sound) is single blows of heavy stone from `slab_door` (`THUMPS`), slowed, with the breaks' own lows. What is
synthesised: the boom under the drop and the eighth (far down under slabs and rings: `BOOM_TRIM`), the catch's soft
low, the chime the scan opens with (`CHIME`) and its answer on the seat (`FULCRUM`).

The builder can also build two other voices and other chimes for listening only (`--voice`, `--chime`, `--done` with
`--scratch`): the struck voice cuts single blows from `rock_moved`, `slab_door`, `stone_slab`, `glass_pane` and
`../skybreak/glass_windows_487138.mp3` (`KNOCKS`, `RINGS_`, `GLASS`; `THUMPS` also serves `heavy`, which ships).
Of those, only `THUMPS` is in the shipped files.

| File | Title | Author | Source | Licence | Excerpt | What it is in |
|---|---|---|---|---|---|---|
| cracking_222521.mp3 | Cracking Earthquake (cracking soil, cracking stone) | uagadugu | https://freesound.org/s/222521/ | CC0 | whole | the land cracking on under the drop; `tear2`, the earth take of a chunk (`tear4`), `ring4`, `last`; the voice's grains |
| rock_moved_88496.mp3 | DéplacementRoche.wav | davidou | https://freesound.org/s/88496/ | CC0 | whole | stone tearing loose (`tear1`, `ring1`, `ring2`, `slab` 2, `last`, `seat`); the near land in `land`; the voice's grains |
| rock_sliding_799521.mp3 | Rock sliding | Throndronis | https://freesound.org/s/799521/ | CC0 | 13.5 to 40.5 s | what pours away after a chunk, a ring, a slab, the eighth; the far collapses in `horizon`; the body of `land`; the voice's grains; with the waterfall, the air of the wall of light (`done`, `pass`) |
| slab_door_844329.mp3 | Stone Slab Door Grinding - Heavy Rock Scrape | NahuelMartinez | https://freesound.org/s/844329/ | CC0 | whole | the mass tearing loose: `drop`, `tear3`, `ring3`, `slab` 1; the voice's grains |
| stone_slab_593489.mp3 | Stone slab.wav | Scottrex05 | https://freesound.org/s/593489/ | CC0 | whole | rock seating on rock (`reload`, `finale`); `ring3`, `tear3`; the sky's plates sliding |
| tree_fall_494071.mp3 | Big Tree Fall in Forest | Kinoton | https://freesound.org/s/494071/ | CC0 | whole | the tree's fall in `tear5` |
| dead_tree_869103.mp3 | Tall dead tree splintering then falling to ground | ozymandias37 | https://freesound.org/s/869103/ | CC0 | whole | the tree splintering in `tear5`; `ring4` |
| waterfall_760050.mp3 | Rushing Waterfall (Aira Force) | Colonnades | https://freesound.org/s/760050/ | CC0 | 5 to 20 s | air, never water: its body under 1.7 kHz as the air of a mass falling away, the void's floor, the air coming back (`reload`), the finale's wave, the catch's rush; whole under about 2 kHz, its pitch moved, with the rock sliding: the air of the wall of light (`done`, `pass`) |
| long_rumble_483287.mp3 | R29-03-Long Rumble for Earthquake or Explosion | craigsmith | https://freesound.org/s/483287/ | CC0 | 2.5 to 21 s | under 220 Hz only: the rumble in `drop`, `horizon`, `land`, `reload` |
| earth_quake_438690.mp3 | G43-11-Earth Quake.wav | craigsmith | https://freesound.org/s/438690/ | CC0 | 10 to 30 s | under 140 Hz only: the same rumble's sub |

The cuts are `seg`, `grains`, `breaks`, `stone`, `falling_air` and `rumble` in tools/sounds_unloading.py.
