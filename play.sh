#!/usr/bin/env bash
# Start the Horizon build that runs Orbital Laser (Horizon with the input, ui, render and world mod interfaces:
# https://github.com/Stink-O/horizon/releases) on your own game folder, so it sees your worlds, settings and mods.
# Stock Horizon can't run the mod: start the game with this script, from a terminal.
#
#   ./play.sh [WORLD]          default world: OrbitalTest (made if it doesn't exist; creative, cheats on)
#
# The first time, or after a new version of the mod, something is missing: the build, its prepared resources, or the
# mod in your game folder. Started in a terminal, play.sh then hands over to orbital-setup.py beside it, which puts
# that right (it asks before it downloads anything) and starts the game. Without a terminal it says what is missing.
#
# Where things are (each can be set in the environment):
#   HORIZON_ORBITAL    the folder with that build's horizon-client and horizon-ctl
#                      default: ~/horizon-orbital, else a source build in ~/horizon-src/target/{release,fast}
#   HORIZON_RESOURCES  prepared resources (horizon-prepare makes them)
#                      default: $HORIZON_ORBITAL/.local/horizon-client/26.3, else the ones orbital-setup.py found in
#                      another Horizon (it notes them in $HORIZON_ORBITAL/orbital-resources.txt)
#   HORIZON_HOME       your game folder (options.txt, saves/, horizon-mods/); default ~/.local/share/horizon
#   ORBITAL_NO_CHECK=1 start the build even if it doesn't look like the Orbital Laser build or the mod isn't installed
#   ORBITAL_NO_SETUP=1 never hand over to orbital-setup.py: only say what is missing
set -euo pipefail
RELEASES="https://github.com/Stink-O/horizon/releases"
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
args=("$@")

# Something orbital-setup.py can put right is missing. In a terminal, with Python there, it takes over from here and
# starts the game itself; otherwise this returns and the caller says what is missing.
set_up() {
  [ "${ORBITAL_NO_SETUP:-}" != 1 ] && [ -t 0 ] && [ -t 1 ] && [ -f "$here/orbital-setup.py" ] \
    && command -v python3 >/dev/null 2>&1 || return 0
  printf 'play.sh: %s Setting it up (orbital-setup.py):\n\n' "$1"
  exec python3 "$here/orbital-setup.py" ${args[@]+"${args[@]}"}
}
SETUP_HINT="Or run  python3 orbital-setup.py  in a terminal, from this folder: it sets all of it up and asks before it downloads."

# Say what went wrong and stop. Started without a terminal (double-clicked in a file manager), the message would go
# nowhere, so it is also shown in a dialog if there is a way to, and written to play-error.txt beside this script.
fail() {
  local msg
  msg="$(printf '%s\n' "$@")"
  printf '\nplay.sh: %s\n\n' "$msg" >&2
  if [ ! -t 2 ]; then
    printf '%s\n' "$msg" > "$here/play-error.txt" 2>/dev/null || true
    if command -v zenity >/dev/null 2>&1; then
      zenity --error --title "Orbital Laser" --no-markup --text "$msg" 2>/dev/null || true
    elif command -v kdialog >/dev/null 2>&1; then
      kdialog --title "Orbital Laser" --error "$msg" 2>/dev/null || true
    elif command -v osascript >/dev/null 2>&1; then
      osascript -e 'on run argv' -e 'display alert "Orbital Laser" message (item 1 of argv) as critical' \
        -e 'end run' "$msg" >/dev/null 2>&1 || true
    elif command -v notify-send >/dev/null 2>&1; then
      notify-send "Orbital Laser" "$msg" 2>/dev/null || true
    fi
  fi
  exit 1
}

first_dir_with() {   # first folder among the rest that holds file $1 (none: nothing, and no error, for set -e)
  local f="$1"; shift
  for d in "$@"; do [ -n "$d" ] && [ -x "$d/$f" ] && { echo "$d"; return 0; }; done
  return 0
}
if [ -n "${HORIZON_ORBITAL:-}" ]; then
  bin="$HORIZON_ORBITAL"
  searched="$bin (HORIZON_ORBITAL)"
else
  bin="$(first_dir_with horizon-client "$HOME/horizon-orbital" "$HOME/horizon-src/target/release" "$HOME/horizon-src/target/fast")"
  searched="~/horizon-orbital, ~/horizon-src/target/release and ~/horizon-src/target/fast"
fi
if [ -z "$bin" ] || [ ! -x "$bin/horizon-client" ]; then
  set_up "The Orbital Laser build of Horizon isn't here yet."
  fail "Can't find the Orbital Laser build of Horizon (no horizon-client in $searched)." \
    "" \
    "Orbital Laser needs that build: stock Horizon can't run the mod (its Mods screen says" \
    "\"Can't be read: horizon-mod.toml: capability world is for server mods\")." \
    "" \
    "Download it from $RELEASES (release orbital-mod-api-14 or newer)," \
    "unpack it to ~/horizon-orbital (or set HORIZON_ORBITAL to its folder), then run ./play.sh again from a terminal." \
    "$SETUP_HINT"
fi
if [ ! -x "$bin/horizon-ctl" ]; then
  fail "$bin has horizon-client but no horizon-ctl, which play.sh starts the game with." \
    "Unpack the whole Orbital Laser build of Horizon there ($RELEASES), or set HORIZON_ORBITAL to the folder that has both."
fi
# A cheap look inside the program (skipped without grep): a build made without --features mods says it has no mod
# runtime, and the fork's build knows the mod interfaces Orbital Laser uses (world.read-column-states is the newest it needs),
# which stock Horizon doesn't.
if [ "${ORBITAL_NO_CHECK:-}" != 1 ] && command -v grep >/dev/null 2>&1; then
  if LC_ALL=C grep -q -a -F 'has no mod runtime' "$bin/horizon-client"; then
    fail "$bin/horizon-client was built without the mod runtime, so the mod can't start (/orbital is unknown)." \
      "Build it again with:  cargo build --release -p horizon-client --features mods" \
      "or download the ready-made build from $RELEASES."
  fi
  if ! LC_ALL=C grep -q -a -F 'read-column-states' "$bin/horizon-client"; then
    set_up "The Horizon in $bin is too old for this version of the mod."
    fail "$bin/horizon-client isn't the Orbital Laser build of Horizon (stock Horizon, or a fork build older than" \
      "release orbital-mod-api-14), so it can't run the mod." \
      "Download the build from $RELEASES and unpack it to ~/horizon-orbital (or set HORIZON_ORBITAL to its folder)." \
      "(ORBITAL_NO_CHECK=1 ./play.sh starts it anyway.)" \
      "$SETUP_HINT"
  fi
fi
res="${HORIZON_RESOURCES:-}"
if [ -z "$res" ]; then
  noted=""
  [ -f "$bin/orbital-resources.txt" ] && IFS= read -r noted < "$bin/orbital-resources.txt" || true
  for d in "$bin/.local/horizon-client/26.3" "$noted" "$HOME/Downloads/horizon-linux-x86_64/.local/horizon-client/26.3"; do
    [ -n "$d" ] && [ -f "$d/horizon-resources.json" ] && { res="$d"; break; }
  done
fi
if [ -z "$res" ]; then
  set_up "Horizon's resources aren't prepared yet."
  fail "No prepared resources found. Run once, in $bin:  ./horizon-prepare --prepare --server-jar PATH/TO/server.jar" \
    "(Orbital Laser's docs/SETUP.md says what it needs), or set HORIZON_RESOURCES to resources already prepared." \
    "$SETUP_HINT"
fi
home="${HORIZON_HOME:-${XDG_DATA_HOME:-$HOME/.local/share}/horizon}"
# The mod itself: not in the game folder yet, or (started from a release's folder, with orbital/ beside this script)
# not the version this folder holds.
if [ "${ORBITAL_NO_CHECK:-}" != 1 ]; then
  mod="$home/horizon-mods/orbital/mod.wasm"
  if [ ! -f "$mod" ]; then
    set_up "Orbital Laser isn't installed in your game folder yet."
    fail "Orbital Laser isn't installed in $home." \
      "With the game closed, run  python3 install.py  from this folder, then ./play.sh again." "$SETUP_HINT"
  elif [ -f "$here/orbital/mod.wasm" ] && command -v cmp >/dev/null 2>&1 && ! cmp -s "$here/orbital/mod.wasm" "$mod"; then
    set_up "The Orbital Laser in your game folder isn't the version in this folder."
    fail "The Orbital Laser installed in $home isn't the version in this folder." \
      "With the game closed, run  python3 install.py  from this folder, then ./play.sh again." \
      "(ORBITAL_NO_CHECK=1 ./play.sh starts the game with the one installed.)"
  fi
fi
mkdir -p "$home"
cd "$home"   # the game keeps saves, options and mods in the folder it starts in
# The build would tell Horizon's own server once a minute that someone is playing. Not from here, unless you set
# HORIZON_TELEMETRY_URL yourself.
export HORIZON_TELEMETRY_URL="${HORIZON_TELEMETRY_URL:-off}"
exec "$bin/horizon-ctl" launch --world "${1:-OrbitalTest}" --creative --wait \
  --game "$bin/horizon-client" --resources "$res"
