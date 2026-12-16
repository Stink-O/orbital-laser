#!/usr/bin/env python3
"""Set Orbital Laser up and start it. One command, safe to run again: a step that is done is skipped.

  python3 orbital-setup.py [WORLD]        (./play.sh runs this by itself when something is missing)

  1. the game     finds the Orbital Laser build of Horizon, or downloads it: it says what and from where, and asks
  2. resources    uses Horizon's prepared resources if you have them, else makes them from your own Minecraft 26.3
  3. the mod      installs it into Horizon's game folder, or updates it (with the game closed)
  4. play         starts the game on a creative test world (default OrbitalTest)

  --check               only say what is there and what is missing; change nothing
  --yes                 don't ask before downloading the game build
  --no-play             set up, don't start the game
  --desktop             add Orbital Laser to the applications menu (Linux)
  --build DIR           the folder with the build's horizon-client and horizon-ctl (default: $HORIZON_ORBITAL,
                        ~/horizon-orbital, a source build in ~/horizon-src/target)
  --archive FILE        a horizon-orbital-linux-x86_64.tar.gz you downloaded yourself, instead of downloading it
  --resources DIR       prepared resources to use (default: $HORIZON_RESOURCES, the build's own, another Horizon's)
  --home DIR            Horizon's game folder (default: $HORIZON_HOME, then the usual place for your system)
  --minecraft-dir DIR   your Minecraft launcher's game folder, if it isn't found
  --server-jar FILE     the Minecraft server jar, if it isn't found

Minecraft is not downloaded or included: the resources are made from your own copy, played once from your launcher,
and from the server jar of the same version, which you download yourself (step 2 says where from).
The only thing this downloads is the game build, from Stink-O/horizon's releases, after asking. It is a ready-made
download for Linux x86-64 only: elsewhere see docs/SETUP.md.
"""
import argparse, hashlib, json, os, platform, shutil, subprocess, sys, tarfile, tempfile, time, urllib.request
from pathlib import Path

# The Orbital Laser build of Horizon this version of the mod needs. A release sets these.
FORK_REPO = "Stink-O/horizon"
FORK_RELEASE = os.environ.get("ORBITAL_FORK_RELEASE", "orbital-mod-api-14")
FORK_ASSET = "horizon-orbital-linux-x86_64.tar.gz"
FORK_SHA256 = os.environ.get("ORBITAL_FORK_SHA256",     # of that file; empty: GitHub's own checksum for it is used
                             "8f3ff12b8d0da5d47586452d71755d4fc63682c5e870418a81aed4f8e9789b04")
FORK_MARK = b"read-column-states"       # the newest mod interface the mod uses: a build without it is too old
MINECRAFT = "26.3"                      # when the build has no research-lock.json to say
SCHEMA = 7                              # the layout of prepared resources this build reads

HERE = Path(__file__).resolve().parent
HOME = Path.home()
WIN, MAC = sys.platform == "win32", sys.platform == "darwin"
EXE = ".exe" if WIN else ""

ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
ap.add_argument("world", nargs="?", default="OrbitalTest")
for flag in ("--check", "--yes", "--no-play", "--desktop"):
    ap.add_argument(flag, action="store_true")
for flag in ("--build", "--archive", "--resources", "--home", "--minecraft-dir", "--server-jar"):
    ap.add_argument(flag)
args = ap.parse_args()


def step(n, text):
    print(f"[{n}/4] {text}", flush=True)


def say(*lines):
    for line in lines:
        print(f"      {line}", flush=True)


def stop(*lines, code=1):
    """Say what is in the way and what to do about it, then end."""
    print()
    for line in lines:
        print(f"  {line}")
    print()
    sys.exit(code)


def short(path):
    """A path as a player would type it."""
    try:
        return "~/" + str(Path(path).relative_to(HOME)) if not WIN else str(path)
    except ValueError:
        return str(path)


def ask(question):
    if args.yes:
        return True
    if not sys.stdin.isatty():
        stop("That needs your yes, and this isn't running in a terminal.",
             "Run it in a terminal, or with --yes to go ahead without the question.")
    return input(f"      {question} [Y/n] ").strip().lower() in ("", "y", "yes")


def digest(path, kind):
    h = hashlib.new(kind)
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def read_json(path):
    try:
        return json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def data_home():
    if WIN:
        return Path(os.environ.get("APPDATA", HOME / "AppData/Roaming"))
    if MAC:
        return HOME / "Library/Application Support"
    return Path(os.environ.get("XDG_DATA_HOME") or HOME / ".local/share")


# ---------------------------------------------------------------------------------------------- 1. the game build

def build_state(d):
    """ok, or why not: none (no game there), no-ctl, no-mods (built without the mod runtime), old."""
    client = d / f"horizon-client{EXE}"
    if not client.is_file():
        return "none"
    if not (d / f"horizon-ctl{EXE}").is_file():
        return "no-ctl"
    if os.environ.get("ORBITAL_NO_CHECK") == "1":
        return "ok"
    data = client.read_bytes()
    if b"has no mod runtime" in data:
        return "no-mods"
    return "ok" if FORK_MARK in data else "old"


def release_url():
    return os.environ.get("ORBITAL_FORK_URL") or \
        f"https://github.com/{FORK_REPO}/releases/download/{FORK_RELEASE}/{FORK_ASSET}"


def github_checksum():
    """What GitHub says of the release's file: (sha256, size), or (None, None) if it can't be asked."""
    try:
        api = f"https://api.github.com/repos/{FORK_REPO}/releases/tags/{FORK_RELEASE}"
        with urllib.request.urlopen(urllib.request.Request(api, headers={"User-Agent": "orbital-setup"}), timeout=20) as r:
            for asset in json.load(r).get("assets", []):
                if asset.get("name") == FORK_ASSET:
                    sha = (asset.get("digest") or "").partition("sha256:")[2] or None
                    return sha, asset.get("size")
    except (OSError, ValueError):
        pass
    return None, None


def fetch(url, dest):
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "orbital-setup"}), timeout=60) as r, \
            open(dest, "wb") as out:
        total, got, shown = int(r.headers.get("Content-Length") or 0), 0, -1
        while True:
            block = r.read(1 << 18)
            if not block:
                break
            out.write(block)
            got += len(block)
            mb = got >> 20
            if sys.stdout.isatty() and mb != shown:
                shown = mb
                print(f"\r      {mb} MB" + (f" of {total >> 20}" if total else ""), end="", flush=True)
        if sys.stdout.isatty():
            print("\r" + " " * 40 + "\r", end="")


def unpack(archive, dest):
    """Put the archive's horizon-orbital/ into dest, over what is there. Only plain files and folders inside
    that folder are taken; anything dest holds besides (its prepared resources in .local) is left alone."""
    with tarfile.open(archive) as tar:
        members = []
        for m in tar.getmembers():
            parts = Path(m.name).parts
            if not parts or parts[0] != "horizon-orbital" or ".." in parts or m.name.startswith("/"):
                stop(f"{archive} isn't the Orbital Laser build's download (it holds {m.name}).")
            if m.isdir() or len(parts) == 1:
                continue
            if not m.isfile():
                stop(f"{archive} holds something that isn't a plain file ({m.name}): not unpacking it.")
            members.append((m, Path(*parts[1:])))
        dest.mkdir(parents=True, exist_ok=True)
        for m, rel in members:
            target = dest / rel
            target.parent.mkdir(parents=True, exist_ok=True)
            part = target.with_name(target.name + ".part")
            with tar.extractfile(m) as src, open(part, "wb") as out:
                shutil.copyfileobj(src, out)
            os.chmod(part, 0o755 if m.mode & 0o100 else 0o644)
            os.replace(part, target)        # a game still running from the old file keeps running


def get_build():
    named = args.build or os.environ.get("HORIZON_ORBITAL")
    cands = [Path(named).expanduser()] if named else \
        [HOME / "horizon-orbital", HOME / "horizon-src/target/release", HOME / "horizon-src/target/fast"]
    states = [(d, build_state(d)) for d in cands]
    for d, state in states:
        if state == "ok":
            step(1, f"The game: the Orbital Laser build of Horizon is in {short(d)}.")
            return d
    dest, state = states[0]
    why = {"none": f"There is no Orbital Laser build of Horizon in {short(dest)}.",
           "no-ctl": f"{short(dest)} has horizon-client but no horizon-ctl, which starts the game.",
           "no-mods": f"The Horizon in {short(dest)} was built without the mod runtime, so it can't run the mod.",
           "old": f"The Horizon in {short(dest)} is stock Horizon or an Orbital Laser build older than {FORK_RELEASE}."}[state]
    release = dest.joinpath("README-ORBITAL.txt").is_file() or not dest.exists() or not any(dest.iterdir())
    if state != "none" and not release:
        # A build someone made themselves: never unpack a download over it.
        stop(why, "Build it again from the branch mod-api-input-ui-render-world of",
             f"https://github.com/{FORK_REPO}:  cargo build --release -p horizon-client --features mods",
             "or let this fetch the ready-made build instead: run it without --build and HORIZON_ORBITAL.")
    step(1, "The game: " + why)
    if args.check:
        say(f"It would be downloaded ({FORK_ASSET}, release {FORK_RELEASE}) and unpacked there.")
        return None
    archive, expected, downloaded = args.archive, FORK_SHA256 or None, False
    if not archive:
        if not (sys.platform.startswith("linux") and platform.machine().lower() in ("x86_64", "amd64")):
            stop("The ready-made build is for Linux x86-64 only.",
                 "On Windows there is a test build: orbital-laser-windows-test.zip, with its README-WINDOWS.txt, on",
                 "https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.20",
                 "Elsewhere build Horizon from the branch mod-api-input-ui-render-world of",
                 f"https://github.com/{FORK_REPO}:  cargo build --release -p horizon-client --features mods",
                 "then run this again with --build pointing at the folder that holds horizon-client and horizon-ctl.")
        url = release_url()
        local = Path(url).expanduser() if "://" not in url else None
        size = None
        if not expected and not local:
            expected, size = github_checksum()
        if local:
            archive = local
        else:
            say("It can be downloaded now. It is a program: Horizon, the Rust rewrite of Minecraft Java, built with the",
                "mod interfaces Orbital Laser needs. Nothing from Minecraft is in it.",
                f"  from  {url}" + (f"  ({size >> 20} MB)" if size else ""),
                f"  to    {short(dest)}",
                f"  checked against its SHA-256 {expected}" if expected else
                "  its SHA-256 will be shown, not checked: none is known for it")
            if not ask("Download it?"):
                stop("Not downloaded. To do it by hand: download that file, unpack it so the folder is",
                     f"{short(dest)}, and run this again. (--archive FILE unpacks one you downloaded.)")
            dest.parent.mkdir(parents=True, exist_ok=True)
            fd, tmp = tempfile.mkstemp(prefix=".horizon-orbital-", suffix=".tar.gz", dir=dest.parent)
            os.close(fd)
            archive, downloaded = Path(tmp), True
            try:
                fetch(url, archive)
            except OSError as e:
                archive.unlink(missing_ok=True)
                stop(f"The download failed: {e}", f"Is release {FORK_RELEASE} published? {url}",
                     "Download it by hand and run this again with --archive FILE.")
    archive = Path(archive).expanduser()
    if not archive.is_file():
        stop(f"There is no file {archive}.")
    try:
        got = digest(archive, "sha256")
        if expected and got != expected:
            stop(f"{archive} isn't the file expected: its SHA-256 is", f"  {got}", f"and release {FORK_RELEASE}'s is",
                 f"  {expected}", "Nothing was unpacked. Download it again.")
        say(f"SHA-256 {got}" + (": as expected." if expected else " (not checked: no checksum is known for it)."))
        unpack(archive, dest)
    finally:
        if downloaded:
            archive.unlink(missing_ok=True)
    state = build_state(dest)
    if state != "ok":
        stop(f"What was unpacked to {short(dest)} isn't a build new enough for this mod ({state}).",
             f"The mod needs release {FORK_RELEASE} or newer: https://github.com/{FORK_REPO}/releases")
    say(f"Unpacked to {short(dest)}.")
    return dest


# ---------------------------------------------------------------------------------------------- 2. the resources

def horizon_folders(build):
    """Other Horizons on this computer, the newest first: an earlier Orbital Laser build, the Horizon launcher's
    versions, upstream's archive unpacked in Downloads."""
    found = [HOME / "horizon-orbital", HOME / "Downloads/horizon-linux-x86_64"]
    versions = data_home() / "horizon-launcher/versions"
    if versions.is_dir():
        found += sorted((d for d in versions.iterdir() if d.is_dir()), key=lambda d: d.stat().st_mtime, reverse=True)
    return [d for d in found if d.is_dir() and d != build]


def resources_ok(d, version):
    """Prepared resources this build can read: made for the same Minecraft, in the same layout."""
    manifest = read_json(Path(d) / "horizon-resources.json")
    return bool(manifest) and manifest.get("minecraft") == version and manifest.get("schema") == SCHEMA


def minecraft_dirs():
    launcher = read_json(data_home() / "horizon-launcher/settings.json") or {}
    cands = [args.minecraft_dir, os.environ.get("HORIZON_MINECRAFT_DIR"), launcher.get("minecraft_dir")]
    if WIN:
        cands += [data_home() / ".minecraft", data_home() / "PrismLauncher"]
    elif MAC:
        cands += [data_home() / "minecraft", data_home() / "PrismLauncher"]
    else:
        cands += [HOME / ".minecraft", HOME / ".var/app/com.mojang.Minecraft/.minecraft",
                  data_home() / "PrismLauncher", HOME / ".var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher",
                  data_home() / "multimc"]
    return [Path(c).expanduser() for c in cands if c]


def find_server_jar(build, version, sha1):
    """The server jar of that version, by its checksum: one named, one imported before, the Horizon launcher's,
    or one lying in Downloads, here, or beside this script. None if there isn't one."""
    named = args.server_jar or os.environ.get("HORIZON_SERVER_JAR")
    if named:
        named = Path(named).expanduser()
        if not named.is_file():
            stop(f"There is no file {named} (the server jar you named).")
        if digest(named, "sha1") != sha1:
            stop(f"{named} isn't the Minecraft {version} server jar (its checksum is another's).")
        return named
    cands = [(prepare_root(build) or build) / f".local/minecraft/{version}/jars/server.jar",
             data_home() / f"horizon-launcher/server-jars/{version}.jar"]
    for folder in (HOME / "Downloads", Path.cwd(), HERE, HOME):
        try:
            jars = [p for p in folder.glob("*.jar") if "server" in p.name.lower() or version in p.name]
        except OSError:
            continue
        cands += sorted(jars, key=lambda p: p.stat().st_mtime, reverse=True)[:8]
    for jar in cands:
        try:
            if jar.is_file() and 1 << 20 < jar.stat().st_size < 400 << 20 and digest(jar, "sha1") == sha1:
                return jar
        except OSError:
            pass
    return None


def accept_version_file(lock, lock_path, version_file, manifest, version):
    """Mojang republishes a version's small version file now and then (translations change; the game doesn't), and
    horizon-prepare refuses one that research-lock.json doesn't list. If the player's isn't listed but names the very
    jars the lock pins, list it: the jars, which are the game, are still checked against the pins, and every library
    and asset against the checksums the file gives. Anything else is left for horizon-prepare to refuse."""
    pinned = lock["minecraft"]
    sha = digest(version_file, "sha1")
    if sha == pinned.get("manifest_sha1") or sha in pinned.get("accepted_manifest_sha1", []):
        return
    jar = lambda side: ((manifest.get("downloads") or {}).get(side) or {}).get("sha1")
    if manifest.get("id") != version or not jar("client") or jar("client") != pinned.get("client_sha1") \
            or jar("server") != pinned.get("server_sha1"):
        return
    say("Your Minecraft's version file is one Mojang republished after this build was made. It names the same game",
        "files, which are still checked one by one" + (": it would be added to the build's list (research-lock.json)."
                                                         if args.check else ", so it is added to the build's list (research-lock.json)."))
    if args.check:
        return
    backup = lock_path.with_name("research-lock.json.orig")
    if not backup.exists():
        shutil.copy2(lock_path, backup)
    pinned.setdefault("accepted_manifest_sha1", []).append(sha)
    lock_path.write_text(json.dumps(lock, indent=2) + "\n")


def prepare_root(build):
    """The folder horizon-prepare works in: the one with research-lock.json, which is the build's own folder for a
    download and the checkout above it for a build someone made (target/release). None if there isn't one."""
    return next((d for d in (build, *build.parents) if (d / "research-lock.json").is_file()), None)


def run_prepare(build, root, what, minecraft, server_jar=None):
    """Run the build's horizon-prepare, its lines shown as they come. Returns (it worked, its output)."""
    cmd = [str(build / f"horizon-prepare{EXE}")] + what + ["--root", str(root), "--minecraft-dir", str(minecraft)]
    if server_jar:
        cmd += ["--server-jar", str(server_jar)]
    lines = []
    with subprocess.Popen(cmd, cwd=root, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace") as p:
        for line in p.stdout:
            lines.append(line.rstrip())
            print(f"        {lines[-1]}", flush=True)
    return p.returncode == 0, "\n".join(lines)


def java_hint():
    os_release = Path("/etc/os-release").read_text(errors="replace") if Path("/etc/os-release").is_file() else ""
    ids = " ".join(l.partition("=")[2].strip('"') for l in os_release.splitlines() if l.startswith(("ID=", "ID_LIKE=")))
    for names, command in ((("fedora", "rhel"), "sudo dnf install java-25-openjdk-devel"),
                           (("debian", "ubuntu"), "sudo apt install openjdk-25-jdk"),
                           (("arch",), "sudo pacman -S jdk-openjdk"), (("suse",), "sudo zypper install java-25-openjdk-devel")):
        if any(n in ids.split() for n in names):
            return f"On this system:  {command}"
    return "Any Java 25 JDK does, for one Eclipse Temurin 25: https://adoptium.net"


def get_resources(build):
    root = prepare_root(build)
    lock_path = (root or build) / "research-lock.json"
    lock = read_json(lock_path)
    version = (lock or {}).get("minecraft", {}).get("version") or MINECRAFT
    own = (root or build) / f".local/horizon-client/{version}"
    pointer = build / "orbital-resources.txt"          # play.sh reads it: resources that aren't in <build>/.local

    def note(d):
        """Tell play.sh where the resources are, unless they are where it looks by itself."""
        if d == build / f".local/horizon-client/{version}":
            pointer.unlink(missing_ok=True)
        elif not pointer.is_file() or pointer.read_text().strip() != str(d):
            pointer.write_text(f"{d}\n")

    named = args.resources or os.environ.get("HORIZON_RESOURCES")
    if named:
        named = Path(named).expanduser()
        if not (named / "horizon-resources.json").is_file():
            stop(f"{named} isn't a folder of prepared resources (no horizon-resources.json in it).")
        step(2, f"Resources: using {short(named)}, as you said.")
        return named
    if resources_ok(own, version):
        step(2, f"Resources: prepared, in {short(own)}.")
        if not args.check:
            note(own)
        get_sounds(build, root, own, version, lock)
        return own
    elsewhere = [Path(pointer.read_text().strip())] if pointer.is_file() else []
    elsewhere += [d / f".local/horizon-client/{version}" for d in horizon_folders(build)]
    for d in elsewhere:
        if resources_ok(d, version):
            step(2, f"Resources: using the ones another Horizon prepared, in {short(d)}.")
            if not args.check:
                note(d)
            if not (d / "assets/minecraft/sounds").is_dir():
                say("They have no sounds, so the game will be silent: that Horizon's `horizon-prepare sounds` adds them.")
            return d

    # None to reuse: make them with the build's own horizon-prepare, from the player's Minecraft.
    step(2, f"Resources: none prepared yet. Horizon makes them once from your own Minecraft {version}.")
    exporters = (root or build) / "mods/horizon/src/test/java"
    if not (build / f"horizon-prepare{EXE}").is_file() or lock is None or not exporters.is_dir():
        stop(f"The build in {short(build)} can't make them: it has no " +
             ("horizon-prepare." if not (build / f"horizon-prepare{EXE}").is_file() else
              "research-lock.json beside it." if lock is None else
              "mods/horizon/src/test/java beside it (what horizon-prepare runs)."),
             f"The build's download has all three from release {FORK_RELEASE} on. Get it again: move",
             f"{short(build)} away and run this again, or run this with --archive FILE on one you downloaded.",
             "A build you made yourself has them in its checkout.",
             "If another Horizon on this computer has resources prepared, --resources FOLDER uses those.")
    pin = lock["minecraft"]
    minecraft = next((d for d in minecraft_dirs() if (d / f"versions/{version}/{version}.json").is_file()), None)
    if minecraft is None:
        stop(f"Can't find Minecraft Java Edition {version} on this computer.",
             f"Play {version} once from your Minecraft launcher, so it downloads the game, then run this again.",
             "If your launcher keeps the game somewhere unusual, pass --minecraft-dir PATH (the folder with versions/).",
             "Minecraft isn't included and this doesn't download it: you need your own copy.")
    say(f"Minecraft {version}: {short(minecraft)}")
    version_file = minecraft / f"versions/{version}/{version}.json"
    manifest = read_json(version_file) or {}

    accept_version_file(lock, lock_path, version_file, manifest, version)
    jar = find_server_jar(build, version, pin.get("server_sha1"))
    if jar is None:
        url = ((manifest.get("downloads") or {}).get("server") or {}).get("url")
        stop(f"The Minecraft {version} server jar isn't on this computer. Horizon needs it once to make its resources.",
             "It is Minecraft's own free server download, and it is yours to download: this doesn't download Minecraft.",
             *([f"    {url}", f"(that address is from your own Minecraft: versions/{version}/{version}.json, downloads.server.url)"]
               if url else [f"Its address is downloads.server.url in your launcher's versions/{version}/{version}.json."]),
             "Save it in your Downloads folder and run this again, or pass --server-jar FILE.", code=2)
    say(f"Server jar: {short(jar)}")
    if args.check:
        say("They would be made now (a minute or two), then the sounds copied (about 380 MB).")
        return None
    say("Making them: a minute or two, once.")
    began = time.time()
    worked, out = run_prepare(build, root, ["--prepare"], minecraft, jar)
    if not worked:
        more = []
        if "Java" in out and "is needed" in out:
            more = ["Horizon makes the resources with Java 25 (a JDK). Minecraft's launcher brings one once you have played",
                    f"{version} from it; otherwise install one and run this again.", java_hint()]
        elif "does not know yet" in out:
            more = ["docs/TROUBLESHOOTING.md says what to do (\"a 26.3 version file Horizon does not know yet\")."]
        stop("horizon-prepare stopped: its last lines are above.", *more)
    say(f"Made in {int(time.time() - began)} s: {short(own)}")
    get_sounds(build, root, own, version, lock, minecraft)
    note(own)
    return own


def get_sounds(build, root, own, version, lock, minecraft=None):
    """The game's sounds, copied from the player's launcher into resources in the build's own folder."""
    if (own / "assets/minecraft/sounds").is_dir():
        return
    if minecraft is None:
        minecraft = next((d for d in minecraft_dirs() if (d / f"versions/{version}/{version}.json").is_file()), None)
    if minecraft is None or lock is None or root is None or not (build / f"horizon-prepare{EXE}").is_file():
        say("They have no sounds, so the game will be silent (horizon-prepare sounds adds them).")
        return
    if args.check:
        say("The sounds would be copied from your Minecraft (about 380 MB).")
        return
    say("Copying the sounds from your Minecraft (about 380 MB).")
    worked, _ = run_prepare(build, root, ["sounds"], minecraft)
    if not worked:
        say("The sounds couldn't be copied, so the game will be silent. Everything else is ready.",
            "Play Minecraft once from the official launcher so it has them, then run this again.")


# ---------------------------------------------------------------------------------------------- 3. the mod

def game_home():
    """Horizon's game folder: the one named, else the usual one for the system (made by the game or by this)."""
    named = args.home or os.environ.get("HORIZON_HOME")
    if named:
        return Path(named).expanduser()
    cands = [data_home() / "horizon"]
    if WIN:
        cands.append(Path(os.environ.get("LOCALAPPDATA", HOME / "AppData/Local")) / "horizon")
    elif MAC:
        cands.append(HOME / ".local/share/horizon")
    return next((c for c in cands if c.is_dir()), cands[0])


def files_of(folder):
    return {p.relative_to(folder).as_posix(): p.stat().st_size for p in folder.rglob("*") if p.is_file()}


def mod_version(folder):
    try:
        for line in (folder / "horizon-mod.toml").read_text(encoding="utf-8").splitlines():
            if line.replace(" ", "").startswith("version="):
                return line.split("=", 1)[1].strip().strip('"')
    except OSError:
        pass
    return "?"


def game_running(home):
    """Is a Horizon running on that game folder? (Linux: by /proc. Elsewhere: not known, taken as no.)"""
    for comm in Path("/proc").glob("[0-9]*/comm"):
        try:
            if comm.read_text().strip() == "horizon-client" and Path(os.readlink(comm.parent / "cwd")) == home.resolve():
                return True
        except OSError:
            pass
    return False


def get_mod(home):
    src = next((c for c in (HERE / "orbital", HERE / "dist/orbital") if (c / "mod.wasm").is_file()), None)
    dest = home / "horizon-mods/orbital"
    mods_txt = home / "horizon-mods.txt"
    on = mods_txt.is_file() and "mod.orbital:true" in mods_txt.read_text(errors="replace").split()
    have = (dest / "mod.wasm").is_file()
    if have and on and (src is None or (files_of(src) == files_of(dest) and
                                        (src / "mod.wasm").read_bytes() == (dest / "mod.wasm").read_bytes())):
        step(3, f"The mod: Orbital Laser {mod_version(dest)} is installed in {short(home)} and switched on.")
        return True
    if src is None and not (HERE / "tools/build_mod.py").is_file():
        stop("There is no built mod beside this script (the folder orbital/ of the release zip).",
             "Download orbital-laser-vX.Y.Z.zip from https://github.com/Stink-O/orbital-laser/releases/tag/v0.5.20",
             "and run the orbital-setup.py in it.")
    if not have:
        what = "isn't installed yet"
    elif src is not None and (files_of(src) != files_of(dest) or (src / "mod.wasm").read_bytes() != (dest / "mod.wasm").read_bytes()):
        what = f"{mod_version(dest)} is installed, and this folder has " + \
            (mod_version(src) if mod_version(src) != mod_version(dest) else "another build of it")
    else:
        what = "is installed but switched off"
    step(3, f"The mod: Orbital Laser {what}.")
    if args.check:
        say(f"It would be installed into {short(home)}.")
        return False
    if game_running(home):
        stop("Horizon is running on that game folder, and it rewrites its settings when it closes.",
             "Close the game, then run this again.")
    home.mkdir(parents=True, exist_ok=True)
    done = subprocess.run([sys.executable, str(HERE / "install.py"), "--home", str(home)],
                          stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    if done.returncode != 0:
        stop("install.py stopped:", *done.stdout.splitlines())
    say(f"Installed Orbital Laser {mod_version(dest)} into {short(home)} and switched it on.")
    return True


# ---------------------------------------------------------------------------------------------- the menu entry

def desktop_entry(build, home):
    if not sys.platform.startswith("linux"):
        say("--desktop is for Linux: nothing added.")
        return
    quote = lambda s: '"' + str(s).replace("\\", "\\\\\\\\").replace('"', '\\"').replace("`", "\\`").replace("$", "\\$").replace("%", "%%") + '"'
    env = []
    if build != HOME / "horizon-orbital":
        env.append(f"HORIZON_ORBITAL={build}")
    if home != data_home() / "horizon":
        env.append(f"HORIZON_HOME={home}")
    run = " ".join(quote(s) for s in (["env"] + env if env else []) + [HERE / "play.sh"])
    icon = next((p for p in (home / "horizon-mods/orbital/assets/orbital/textures/item/laser_designator.png",) if p.is_file()), None)
    entry = data_home() / "applications/orbital-laser.desktop"
    entry.parent.mkdir(parents=True, exist_ok=True)
    entry.write_text("[Desktop Entry]\nType=Application\nName=Orbital Laser\n"
                     "Comment=Horizon with the Orbital Laser mod, on a creative test world\n"
                     f"Exec={run}\nPath={HERE}\n" + (f"Icon={icon}\n" if icon else "") + "Terminal=false\nCategories=Game;\n")
    say(f"Added Orbital Laser to the applications menu ({short(entry)}).",
        "It starts play.sh from this folder: keep the folder where it is, or run this again with --desktop after moving it.")


# ---------------------------------------------------------------------------------------------- all of it

def main():
    build = get_build()
    resources = get_resources(build) if build else None
    if build is None:
        step(2, "Resources: looked at once the game build is there.")
    home = game_home()
    installed = get_mod(home)
    if args.check:
        ready = bool(build and resources and installed)
        step(4, "Play: everything is ready. ./play.sh starts the game." if ready else
             "Play: not ready yet. Run this without --check to set up what is missing.")
        sys.exit(0 if ready else 1)
    if args.desktop:
        desktop_entry(build, home)
    how = ["In the game:  /orbital give  for the Designator. Hold it and press R to pick a laser, then hold right-click",
           "on a target to fire. Strikes wreck the land for good:  /orbital terrain off  first for light and sound only."]
    if args.no_play:
        step(4, "Play: ready. Start the game with ./play.sh, from this folder, every time.")
        say(*how)
        return
    step(4, f"Play: starting Horizon on the creative world {args.world}. Next time: ./play.sh")
    say(*how)
    cmd = [str(build / f"horizon-ctl{EXE}"), "launch", "--world", args.world, "--creative", "--wait",
           "--game", str(build / f"horizon-client{EXE}"), "--resources", str(resources)]
    os.chdir(home)                  # the game keeps saves, options and mods in the folder it starts in
    # the build would tell Horizon's own server once a minute that someone is playing: not from here
    os.environ.setdefault("HORIZON_TELEMETRY_URL", "off")
    sys.stdout.flush()
    if WIN:
        sys.exit(subprocess.run(cmd).returncode)
    os.execv(cmd[0], cmd)


try:
    main()
except KeyboardInterrupt:
    stop("Stopped. Run it again to carry on: what is done is kept.", code=130)
except BrokenPipeError:
    os._exit(1)                     # its output was cut off (piped into head, say): nothing more to tell
