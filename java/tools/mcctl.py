#!/usr/bin/env python3
"""Drive a running Fabric game with the mod in it, as horizon-ctl drives Horizon.

The game must have been started with -Dorbital.ctl=PORT (tools/game.sh does it: port 25599 by default); the mod then listens on
127.0.0.1 only (client/OrbitalCtl.java). Each request is one line, each answer one line ("ok ..." or "error ...").

    tools/mcctl.py state                          # where the player is, the strikes on and their clocks, the frame rate
    tools/mcctl.py command "orbital terrain off"  # any command, as the player (no slash needed)
    tools/mcctl.py command "orbital nuke"         # load a laser; fire it with `command "orbital fire"` if the port has one
    tools/mcctl.py command "orbital skip 20"      # the next strike starts 20 s in (terrain off)
    tools/mcctl.py look 90 -10                    # turn the view (yaw, pitch)
    tools/mcctl.py screenshot /path/shot.png      # the finished frame, effects and hand included
    tools/mcctl.py hud off                        # hide the HUD (F1)
    tools/mcctl.py window 1920 1006               # resize the game's window (as a player maximising it does)
    tools/mcctl.py wheel point rod                # the laser wheel on the Rod's class, pointing at its blade; `wheel` opens it,
                                                  # `wheel click LASER` loads one, `wheel class NAME`, `wheel settings`, `wheel back`,
                                                  # `wheel close` shuts it
    tools/mcctl.py wheel state                    # what the wheel is doing (class, settings page, field typed in, settings);
                                                  # `wheel hits` its click regions, `wheel where TARGET` one's middle in GUI pixels
    tools/mcctl.py mouse 640 360                  # real input through the game's handlers: the cursor to GUI pixels (640, 360);
                                                  # `press left|right`, `scroll -1`, `key escape|enter|left|right|backspace|r` (`key c down`, `key c up`: held), `type 123`
                                                  # `press left down` holds the button, `press left up` lets go (a drag: down, `mouse X Y`..., up)
    tools/mcctl.py use on                         # hold the use button down (the Orbital Override's countdown, then it fires); `use off` lets go
    tools/mcctl.py frames 2                       # the last 2 seconds' frames: how many, their lengths' mean, median, p95, longest (ms)
    tools/mcctl.py spans on                       # measure the card's time over the strike passes and Distant Horizons' drawing;
                                                  # `spans` then gives each one's mean since last asked (ms)
    tools/mcctl.py gpu on                         # time the card over each whole frame and its strike passes (timestamps);
                                                  # `gpu 2` then gives the last 2 seconds': count, mean, median, p95, longest
    tools/mcctl.py aim                            # where `orbital fire` would strike now, how far off and how far below
    tools/mcctl.py ticks                          # the integrated server's last 100 ticks: their lengths' median, p99 and longest (ms),
                                                  # then the whole tick's (the strikes' own work in it) and the gap between ticks' starts
    tools/mcctl.py tickstats reset                # forget the whole ticks kept; `tickstats` then gives every one since: count,
                                                  # p50/p95/p99/max, how many over 50 and 100 ms, and the same for the gaps
    tools/mcctl.py wait-strike 12.5               # wait until a strike's clock reaches 12.5 s (polls state), then return
    tools/mcctl.py copy                           # what the Orrery's saved copy of the land holds (`copy grid`: the far land's clip as a map of chunks, `copy mask`:
                                                  # its bits, `copy clear`; for a picture's diagnosis `copy noclip on|off` the far land's clip left out, `copy nodraw on|off`
                                                  # the copy's own drawing left out: docs/orrery-port/W3-copy-faults.md)
    tools/mcctl.py warpcull zone off              # the culling under a world warp, for measuring: `zone on|off` (off: nothing culled,
                                                  # the old way), `copy near|all|off` (the Earthquake's copy near its trees, whole, none)
    tools/mcctl.py dhwarp off                     # Distant Horizons' far land left still under a world warp (on, off, all); also
                                                  # `dhwarp reach 1024`, `dhwarp cull off`, `dhwarp plain 1 0`, for measuring
    tools/mcctl.py foldlite dhq low               # the Fold's look-similar far land options (FoldLite, all off by default): `dhq
                                                  # off|low|lowest` (Distant Horizons' quality while the warp is on), `reach BLOCKS`
                                                  # (0: off), `cut on|off` (its land past the warp's own end of it not drawn)
    tools/mcctl.py foldcull lean 1                # the Fold's ripple-phase work, for measuring: `cull on|off` (culling by the warp's
                                                  # bound), `lean 0|1|2` (Sodium's solid layer without the discard / and its backs),
                                                  # `earlyclip on|off` (Distant Horizons' clip before the warp's paint),
                                                  # `phases on|off` (the later phases' programs, FoldPhase), `cullafter on|off`
                                                  # (the bound after the last slam); no args: state
    tools/mcctl.py pbdump /abs/dir 03             # the next strike draw's inputs as tools/passbench reads them (dir/03.color,
                                                  # .depth, .frame, .words, .size, and .eye: the walking bob's shift of the eye, the
                                                  # world's axes): the pass timed offscreen on the game's own scene
    tools/mcctl.py hold forward on                # a movement key held down as a player holds it (forward|back|left|right|jump|sneak|
                                                  # sprint, on|off): walking, with the view's bob
    tools/mcctl.py bob off                        # the game's view bobbing off (or on), for comparing a walk with and without it
    tools/mcctl.py burst /abs/dir 60              # the next 60 frames' finished pictures (dir/000.png...) and dir/burst.txt, a line a frame:
                                                  # time, camera, player, view, and the bob's shift of the eye (tools/sweep/ts-wet-strip.py)
    tools/mcctl.py eyefix off                     # the Tsunami's pass not told where the bob has the eye (on: told; the default), for
                                                  # comparing the wet ground's flashing in step with each step (docs/round-2026-12-14-tsunami-wet)
    tools/mcctl.py orrery lead start|on|off|alt   # how the Orrery's frame clock is taken (OrClient): start = once at the head of the frame
                                                  # (the default), on = the old way (the end of the frame, a frame's lead guessed), off = the
                                                  # old way with no lead, alt = start and on in turn (with -Dorbital.orrery.clocklog); no args: state
    tools/mcctl.py clock trace /abs/file.txt      # the strikes' picture clock: every server tick as it comes and each frame's clocks
                                                  # (tools/sweep/clock-trace.py reads it; `clock trace off` closes it); `clock
                                                  # smooth|server`: which clock pictures follow (StrikeClock)

--port N (or ORBITAL_CTL) picks the port.
"""
import os
import re
import socket
import sys
import time


def ask(port, line, timeout=10):
    with socket.create_connection(("127.0.0.1", port), timeout=timeout) as s:
        s.sendall((line + "\n").encode())
        buf = b""
        while not buf.endswith(b"\n"):
            chunk = s.recv(4096)
            if not chunk:
                break
            buf += chunk
    return buf.decode().strip()


def main():
    args = sys.argv[1:]
    port = int(os.environ.get("ORBITAL_CTL", "25599"))
    if len(args) >= 2 and args[0] == "--port":
        port = int(args[1])
        args = args[2:]
    if not args or args[0] in ("-h", "--help"):
        print(__doc__)
        return 2
    if args[0] == "wait-strike":
        want = float(args[1])
        deadline = time.time() + float(args[2]) if len(args) > 2 else time.time() + 600
        while time.time() < deadline:
            a = ask(port, "state")
            m = re.search(r"strikes (\S+)", a)
            clocks = [float(x.split("@")[1]) for x in m.group(1).split(",")] if m and m.group(1) != "none" else []
            if clocks and max(clocks) >= want:
                print(a)
                return 0
            time.sleep(0.05)
        print("error timed out waiting for the strike's clock")
        return 1
    a = ask(port, " ".join(args), timeout=180 if args[:2] in (["terrain", "audit"], ["terrain", "census"]) else 10)
    print(a)
    return 0 if a.startswith("ok") else 1


if __name__ == "__main__":
    sys.exit(main())
