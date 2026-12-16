# Sound credits: the Orbital Override's own sounds

The held Orbital Override's sounds (`common/src/main/resources/assets/orbitallaser/sounds/override/`) are cut from the
recordings below and shaped by `tools/sounds/override_samples.py` (trimmed, slowed, filtered, layered, faded and
level-matched; nothing synthesised, nothing from the game). Every recording is CC0 1.0 (public domain dedication,
https://creativecommons.org/publicdomain/zero/1.0/), checked on its page on 2026-12-03; none needs attribution, and they
are credited here and in NOTICE as a courtesy. The Freesound recordings were taken from each sound's HQ preview (an MP3 of
the whole recording). The recordings themselves are not in the repository: `override_samples.py` lists where each one
comes from and reads them from `build/override-samples/raw` (or `--raw DIR`).

## In the mod

| File | Recording | Author | Source | What of it |
|---|---|---|---|---|
| `spark_charge.ogg` | BowedCymbal.wav | thecoug | https://freesound.org/s/436678/ | 76-84 s, an octave down, low-passed: the bowed steel of the arc's swell (a loop) |
| `spark_charge.ogg` | blowtorch light and run flame good detail on off2.flac | kyles | https://freesound.org/s/453408/ | 12-22 s, the steady flame an octave down, low-passed: the low roar under it, 5 dB down |
| `spark_fire.ogg` | Heavy steal door closing and locking.WAV | Sandermotions | https://freesound.org/s/275441/ | the slam at 2.36 s, slowed to 0.85: the steel hit |
| `spark_fire.ogg` | Big Structure Collision Heard from Inside | Osvoldon | https://freesound.org/s/653294/ | its first 1.6 s, low-passed at 300 Hz: the weight under the hit |
| `spark_release.ogg` | impactPunch_medium_001 (Impact Sounds 1.0) | Kenney | https://kenney.nl/assets/impact-sounds | slowed to 0.8, dark: the rails settling |
| `spark_switch.ogg` | impactMetal_heavy_004 (Impact Sounds 1.0) | Kenney | https://kenney.nl/assets/impact-sounds | an octave down, low-passed: a low steel touch |

Kenney's Impact Sounds pack (1.0, 2019) is "Created/distributed by Kenney (www.kenney.nl)" under CC0 1.0, as its
License.txt says.

## Used only in the takes not picked

The remote's own sounds (`remote_*.ogg`) left the mod with the remote on 2026-12-06 (the Orbital Override is always the spark
gap); their takes are still built for listening. What each was cut from:

| File | Recording | Author | Source | What of it |
|---|---|---|---|---|
| `remote_charge.ogg` | Motor starting up slowly | Mxsmanic | https://freesound.org/s/139663/ | its steady run, 5.8-10.8 s, slowed to 0.55, low-passed: the mast's motor (a loop) |
| `remote_fire.ogg` | Kill Switch (Large Breaker Switch) .WAV | EchoCinematics | https://freesound.org/s/131599/ | the throw at 0.3 s, slowed to 0.78: the key slammed home |
| `remote_fire.ogg` | impactPunch_heavy_000 (Impact Sounds 1.0) | Kenney | https://kenney.nl/assets/impact-sounds | slowed to 0.8, low-passed: the body under it |
| `remote_release.ogg` | impactPunch_medium_003 (Impact Sounds 1.0) | Kenney | https://kenney.nl/assets/impact-sounds | slowed to 0.75, dark: the mast back on its stop |
| `remote_switch.ogg` | rotary_switches_boiler_room.WAV | xdrav | https://freesound.org/s/113750/ | one notch at 3.8 s, slowed to 0.6, low-passed: a heavy detent |

`override_samples.py` also builds other takes of each sound for listening (`--out DIR`). Besides the recordings above,
they use (all CC0 1.0):

- "Electric Scooter" by IENBA, https://freesound.org/s/697379/ (remote charge B, C)
- "Heavy Metal Thud on Ground" by 7of9Designs, https://freesound.org/s/640204/ (spark fire B, remote fire B)
- "Switch.Big.Power.wav" by jessepash, https://freesound.org/s/139970/ (remote fire B)
- "switch big breaker metal click on, off.flac" by kyles, https://freesound.org/s/451933/ (remote fire C)
- "Small Thuds" by Nightflame, https://freesound.org/s/397601/ (the B releases, spark switch B)
- "Heavy Button" by TommyListens, https://freesound.org/s/839839/ (remote switch B)
- impactPlate_heavy_001 and impactMetal_heavy_001 from Kenney's Impact Sounds (spark fire B, C)

To swap a take in, set it in `PICK` and run `python3 tools/sounds/override_samples.py --install`, then add its
recordings to the table above and to NOTICE.
