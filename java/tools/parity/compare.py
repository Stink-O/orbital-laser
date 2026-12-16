#!/usr/bin/env python3
"""Compares a Java laser's dump with the Rust one, scenario by scenario.

    python3 tools/parity/compare.py nuke                 # the dumps already made, every scenario of the laser
    python3 tools/parity/compare.py nuke --java          # run `./gradlew parityDump -Plaser=nuke ...` first
    python3 tools/parity/compare.py nuke --java --offline   # the same with Gradle offline (no network: its dependencies cached)
    python3 tools/parity/compare.py nuke --rust          # redo the Rust dumps first (cargo, in the Rust copy below)
    python3 tools/parity/compare.py nuke near alt -n 10  # only those scenarios, 10 examples a kind
    python3 tools/parity/compare.py nuke --counts        # only the Rust's lines per kind (no Java dump needed)
    python3 tools/parity/compare.py --list               # the lasers and scenarios known

A dump is one line a thing that happens (see rust/parity.rs and common/src/test/.../ParityDump.java): `kind time rest`. Both
sides write the same format, so a difference is a line one side has and the other lacks. Lines are compared as sets
(counted), not in order, since lines at the same instant may come in either order. Exit status 1 if anything differs.

The scenarios of a laser are in LASERS below and go to both sides as `name,terrain(0|1),variant,Z` (the player stands at
(10.5, 66, Z); the target is block (10, 64, -3); variant is the approach, 1 the Payload's and the Nuke's alt blast).
The Rust copy is a checkout of 0.5.16 (`PARITY_RUST`, default build/parity-rust) that --rust adds
rust/parity.rs and `mod parity;` to. See README.md for adding a laser.
"""
import argparse, collections, gzip, os, re, shutil, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.dirname(os.path.dirname(HERE))
RUST_COPY = os.path.expanduser(os.environ.get("PARITY_RUST", "build/parity-rust"))

# laser key -> its land file (in this folder) and its scenarios: name -> (terrain, variant, the player's Z).
# `main` has no suffix in the file names (rust-payload.txt).
SMALL, BIG, VILLAGE = "land.txt.gz", "land-big.txt.gz", "land-village.txt.gz"
LASERS = {
    "payload": (SMALL, {"main": (1, 0, 300), "alt": (1, 1, 300), "noterrain": (0, 0, 300), "far": (1, 0, 2500)}),
    # the Meteor Storm reads no land (its plan is commands that measure from the ground in the game), so the small land will do
    "meteor": (SMALL, {"near": (1, 0, 300), "far": (1, 0, 2000), "noterrain": (0, 0, 300)}),
    # the Nuke reads out to 480 round the target, so it gets the big land (square, 502 round the target)
    # the standard three share one plan (StandardPlan); no reads, so the small land will do
    "plasma": (SMALL, {"near": (1, 0, 300), "far": (1, 0, 2500), "noterrain": (0, 0, 300)}),
    "godly": (SMALL, {"near": (1, 0, 300), "far": (1, 0, 2500), "noterrain": (0, 0, 300)}),
    "blackhole": (SMALL, {"near": (1, 0, 300), "far": (1, 0, 2500), "noterrain": (0, 0, 300)}),
    # the Planet Killer clears, charrs and force-loads out to 400 round the target: the big land (500 round it)
    "planetkiller": (BIG, {"near": (1, 0, 300), "far": (0, 0, 2000), "close": (0, 0, 40), "noterrain": (0, 0, 300)}),
    # (the land does not depend on where the player stands: only `near` has terrain, 3.2 million runs; the others check the sounds)
    # the Downfall reads no land (it only schedules commands), so the small one serves; the variant is the approach (0 ahead, 1 behind, 2 left, 3 right, 4 overhead)
    "downfall": (SMALL, {"main": (1, 0, 300), "behind": (1, 1, 300), "left": (1, 2, 300), "right": (1, 3, 300), "overhead": (1, 4, 300),
                         "far": (1, 0, 2500), "noterrain": (0, 0, 300)}),
    "nuke": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "alt": (1, 1, 300), "noterrain": (0, 0, 300)}),
    # the Mothership's plan takes the player's side only through its position (the beam sweeps away from them): near and far
    # on each side of the target, one scenario per approach (variant) and the light run
    "mothership": (SMALL, {"main": (1, 0, 300), "behind": (1, 1, -300), "left": (1, 2, 300), "right": (1, 3, -2000), "above": (1, 4, 2000), "noterrain": (0, 0, 300)}),
    # the Sinkhole reads the 269-block square round the target (x -124..144, z -137..131), past the small land's edge: the big land
    "sinkhole": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 20), "noterrain": (0, 0, 300)}),
    # the Rod reads 256 round the target and its sounds are the Nuke's kind: the big land
    "rod": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "noterrain": (0, 0, 300)}),
    # the Tsunami's swath runs ~1000 blocks from the target towards the player and 700 across: the big land covers x -492..512, z -505..499,
    # so the player stands 300 off for the swath inside it (near), 2000 off (far: most of it not loaded, read again and left) and 40 (close)
    "tsunami": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 40), "noterrain": (0, 0, 300)}),
    # the Hurricane reads 180 round the target and tears at it out to 175: the big land (the player 300 off, 2000 off (its sounds and
    # thunder only: the land does not depend on them) and 40 off, in the storm: the cracks of the trees torn up near them)
    # (the village land: houses to tear apart among the trees, and its west edge not loaded, so some of the land is read late and some never)
    "hurricane": (VILLAGE, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 40), "noterrain": (0, 0, 300)}),
    # the Crystal Bloom's land goes out to 240 and its fissures to ~205: the big land too
    "crystalbloom": (BIG, {"near": (1, 0, 300), "far": (0, 0, 2000), "noterrain": (0, 0, 300)}),
    # the Supercell reads the ground under its bolts and funnels (out to ~150 round the target), all inside the small land
    "supercell": (SMALL, {"near": (1, 0, 300), "far": (1, 0, 2000), "noterrain": (0, 0, 300)}),
    # the Carpet Bomb's line runs from the target out towards the player, its blasts' land work (reach ~170) out to ~460: the big land.
    # close: the player aimed closer than CP_MIN_ME (the stick drawn back); behind: the player on the other side
    "carpetbomb": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 20), "behind": (1, 0, -300), "noterrain": (0, 0, 300)}),
    # the Convergence reads 256 round the target (the Rod's land work) and its sounds go by distance (three tiers past 500): the big land;
    # close: the player standing near the target (the blast's jolt and shove at full strength)
    "convergence": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 40), "noterrain": (0, 0, 300)}),
    # the Sky Breaks: the island (24 square), the panes out to ~440 and each one's ground out to 150 more, the fist's crater: the big land (the panes reach x -492..512 at most)
    # the Fold reads 410 round the target (the big land reaches 492 west, 502 east, 505 north, 499 south: all of it); the variant is its crease
    # pattern (0 umbrella, 1 waterbomb, 2 diagonal); close: the player in the crater's middle (the underfoot sound); only near has terrain on the three patterns
    "fold": (BIG, {"near": (1, 0, 300), "waterbomb": (1, 1, 300), "diagonal": (1, 2, 300), "far": (1, 0, 2000), "close": (1, 0, 40), "noterrain": (0, 0, 300)}),
    "skybreak": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 40), "noterrain": (0, 0, 300)}),
    # the Supervolcano: the vent is moved to at least 1,000 in front of the player, so the player stands 1,500 off (not moved); its land reads out to ~620 round the vent and
    # the plates out to ~860 (the big land reaches x -492..512, z -505..499; what lies past it counts as not loaded on both sides); "close" has the vent moved
    "supervolcano": (BIG, {"near": (1, 0, 1500), "far": (1, 0, 3000), "close": (1, 0, 300), "noterrain": (0, 0, 1500)}),
    # the World Eater's hunt reads the land round its arches: the big land; close: the player under the first breach
    # the Six Stars reads 272 round the target (its land) and surveys its heightfield out to 500+ round it (what lies past the big land
    # counts as not loaded on both sides): the big land; close: the player by the target (the front's shove and jolt at full strength);
    # behind: the player on the other side, so the star (its first point away from the player) lies the other way round
    "sixstars": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 40), "behind": (1, 0, -300), "noterrain": (0, 0, 300)}),
    "worldeater": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 40), "noterrain": (0, 0, 300)}),
    # the Earthquake's zone is ~160 round the target (the plates out to ~260, the land's disc read out to ~290): the big land. near: the
    # player 300 off, outside the zone (the fault passes them 30 to their side); ride: 150 off, inside it, riding the cliff's band up;
    # close: 40 off (the fault across their view); far: 2000 off (the sounds' tiers); noterrain: the plates ease back home
    # farout: near moved ~96,000 from the world's origin (the played world is ~97,000 out; the beds' dip was measured from the origin before
    # fa713e10 and shifted the strata off their table out there)
    "earthquake": (BIG, {"near": (1, 0, 300), "ride": (1, 0, 150), "close": (1, 0, 40), "far": (1, 0, 2000), "noterrain": (0, 0, 300),
                         "farout": (1, 0, 300, 3230, -96317), "wet": (1, 1, 300)}),
    # (its surveys carry the water over the ground on both sides; wet: variant 1, a made-up lake 4 deep over the land on one side of the
    # target, so the cut seals water beside it and draws falls into the faults: ParityLand.water, rust/parity.rs's `wet`)
    # the Colossi (0.5.18: dump from a copy of 682d9c71, PARITY_RUST): five giants 300 round the target, their torn land out to ~415
    # and the blast field to 384, forceloads to 400: the big land; close: the player in the crater's middle (the blast's sounds near)
    "colossi": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 40), "noterrain": (0, 0, 300)}),
    # ORRERY (from the Horizon dumps in this folder): close is just outside the 84-block disc, rider puts the player on island 16,
    # core on the middle island; the star's fittings are left out of the dumps
    "orrery": (BIG, {"near": (1, 0, 300), "far": (1, 0, 2000), "close": (1, 0, 100), "noterrain": (0, 0, 300), "rider": (1, 0, 60), "core": (1, 0, 0)}),
    # the Unloading (not released on Horizon: dump from a copy of its branch at 6fd95b47, PARITY_RUST): it reads the chunks within 16 of
    # the target's (272 blocks: the big land) and deletes those within ~11. near: the player 300 off, on far land (its slabs beside
    # them, the eight's far takes crossing in); close: 40 off, in the hole (tears, the camera's shakes as chunks go by them); on: on the
    # last chunk; far: 2000 off (past the horizon: no chunk's own sound); noterrain; farout: near moved 5.3 million blocks from the
    # world's origin, where the played test world is (the schedule and the sounds' distances must not lose their fractions out there)
    "unloading": (BIG, {"near": (1, 0, 300), "close": (1, 0, 40), "on": (1, 0, 0), "far": (1, 0, 2000), "noterrain": (0, 0, 300),
                        "farout": (1, 0, 300, 2608, 5323600)}),
}
# Lasers whose land work the Rust spreads over more stages than the port needs: the Convergence's chain of stages (cv_work) also stops a
# stage when the wasm fuel meter reads over CV_STAGE_SOFT, which the port (no fuel limit) has no counterpart of, so the Rust runs ~260
# more stage ticks (`job` lines) in the seconds after the clash begins. Every stage the port runs is one the Rust runs too; the events the
# stages produce (edits, runs, commands, reads) are timed by the strike's clock and match line for line.
FEWER_JOBS = {"convergence", "nuke", "rod", "fold", "worldeater", "sixstars"}
GZIP_OVER = 2 * 1024 * 1024  # a Rust dump over this is committed gzipped


def spec(scens, names):
    # (a fourth and fifth number move the scenario that far from the world's origin: target, player and land)
    return ":".join(f"{n},{scens[n][0]},{scens[n][1]},{scens[n][2]}" + (f",{scens[n][3]},{scens[n][4]}" if len(scens[n]) > 3 else "") for n in names)


def ensure_land(land):
    path = os.path.join(HERE, land)
    if not os.path.exists(path):
        print(f"making {land} (deterministic, a few seconds)")
        subprocess.run([sys.executable, os.path.join(HERE, "make_land.py")] + (["--big"] if land == BIG else ["--village"] if land == VILLAGE else []), check=True)
    return path


def name(side, laser, scen):
    return f"{side}-{laser}.txt" if scen == "main" else f"{side}-{laser}-{scen}.txt"


def read(path):
    for p in (path, path + ".gz"):
        if os.path.exists(p):
            op = gzip.open if p.endswith(".gz") else open
            with op(p, "rt") as f:
                # a "#" line is a header (the scenario and seed a dump says it is), not an event
                return [l for l in f.read().splitlines() if not l.startswith("#")]
    return None


# The Rust writes a falling block's state as Horizon reads it ({Name:"..."}); Minecraft 26.3 takes "..." (and
# {id:"...",properties:{...}}), so the Java writes that. Both are brought to the Rust's form before comparing.
FALLING = re.compile(r'BlockState:"([^"]+)"')


PROPS = re.compile(r'BlockState:\{id:"([^"]+)",properties:\{([^}]*)\}\}')
DATA = re.compile(r"^data (\S+) index=(\d+) bits=([0-9a-f]{8})$")


def fnv(words):
    h = 0xcbf29ce484222325
    for w in words:
        for b in w.to_bytes(4, "little"):
            h = ((h ^ b) * 0x100000001b3) & 0xFFFFFFFFFFFFFFFF
    return f"{h:016x}"


def fnv1a(bs):
    h = 0xcbf29ce484222325
    for b in bs:
        h = ((h ^ b) * 0x100000001b3) & 0xFFFFFFFFFFFFFFFF
    return f"{h:016x}"


PROPS = re.compile(r'BlockState:\{id:"([^"]+)",properties:\{([^}]*)\}\}')


def props(m):
    kv = ",".join(p.replace(':"', "=").rstrip('"') for p in m.group(2).split(",")) if m.group(2) else ""
    return 'BlockState:{Name:"%s[%s]"}' % (m.group(1), kv)


def norm(l):
    # (the port's namespace is `orbitallaser`, Horizon's mod id `orbital`: the same sound events)
    l = l.replace("orbitallaser:", "orbital:")
    # (a state with properties: Java's {id:"..",properties:{k:"v"}} is the Rust's {Name:"..[k=v]"})
    l = PROPS.sub(props, l)
    # (the Rust's one-word `data` is the Java's one-word `words`)
    m = DATA.match(l)
    if m:
        l = f"words {m.group(1)} index={m.group(2)} n=1 hash={fnv([int(m.group(3), 16)])}"
    l = PROPS.sub(lambda m: 'BlockState:{Name:"%s[%s]"}' % (m.group(1), ",".join(f"{a}={b}" for a, b in re.findall(r'(\w+):"([^"]*)"', m.group(2)))), l)
    return FALLING.sub(r'BlockState:{Name:"\1"}', l)


# The ORRERY's facts: the Java server tells its clients what only it can work out as table words from this index on (OrWords.FACTS_AT).
# Horizon is one process and has no such words, so a `words` line at or past it is Java's alone and is left out of the comparison.
FACTS_AT = 16384
WORDS = re.compile(r"^words \S+ index=(\d+) ")


def parse(lines, facts_apart=False):
    out = collections.defaultdict(collections.Counter)
    for l in map(norm, lines):
        if facts_apart:
            m = WORDS.match(l)
            if m and int(m.group(1)) >= FACTS_AT:
                continue
        # (the Rust's `Act::Cleanup` (a stopped strike finishing a half-built pane, due at 1e9 s) has no Java counterpart)
        if l == "job 1000000000.0000":
            continue
        kind, _, rest = l.partition(" ")
        out[kind][rest] += 1
    return out


def tkey(line):
    try:
        return (float(line.split(" ", 1)[0]), line)
    except ValueError:
        return (0.0, line)


def show(title, items, n):
    items = sorted(items, key=tkey)
    print(f"      {title}: {len(items)}")
    for l in items[:n]:
        print(f"        {l[:200]}")
    if len(items) > n:
        print(f"        ... {len(items) - n} more")


def compare(laser, scen, rust_dir, java_dir, n):  # noqa: C901
    r = read(os.path.join(rust_dir, name("rust", laser, scen)))
    j = read(os.path.join(java_dir, name("java", laser, scen)))
    print(f"\n=== scenario {scen} " + "=" * 50)
    if r is None or j is None:
        print(f"  missing: {'rust dump ' if r is None else ''}{'java dump' if j is None else ''}")
        return None
    rp, jp = parse(r), parse(j, facts_apart=laser == "orrery")
    bad = 0
    print(f"  {'kind':8} {'rust':>8} {'java':>8}   result")
    for kind in sorted(set(rp) | set(jp)):
        rc, jc = rp.get(kind, collections.Counter()), jp.get(kind, collections.Counter())
        nr, nj = sum(rc.values()), sum(jc.values())
        only_r, only_j = rc - jc, jc - rc
        same = not only_r and not only_j
        if kind == "job" and laser in FEWER_JOBS and only_r and not only_j:
            print(f"  {kind:8} {nr:8} {nj:8}   accepted ({sum(only_r.values())} stage ticks only in rust: its fuel meter splits the land work finer; see FEWER_JOBS)")
            continue
        print(f"  {kind:8} {nr:8} {nj:8}   {'same' if same else f'DIFFERENT ({sum(only_r.values())} only in rust, {sum(only_j.values())} only in java)'}")
        if not same:
            bad += 1
    for kind in sorted(set(rp) | set(jp)):
        rc, jc = rp.get(kind, collections.Counter()), jp.get(kind, collections.Counter())
        only_r, only_j = rc - jc, jc - rc
        if not only_r and not only_j:
            continue
        if kind == "job" and laser in FEWER_JOBS and not only_j:
            continue
        print(f"\n  -- {kind}")
        rl = list(only_r.elements())
        jl = list(only_j.elements())
        # (a run's differences, grouped by instant: which times differ most)
        if kind == "run" and (rl or jl):
            by = collections.Counter(l.split(" ", 1)[0] for l in rl)
            by2 = collections.Counter(l.split(" ", 1)[0] for l in jl)
            ts = sorted(set(by) | set(by2), key=float)
            print(f"      instants that differ: {len(ts)}; the first ones (only-rust/only-java runs):")
            for t in ts[:8]:
                print(f"        t={t}: {by.get(t, 0)} / {by2.get(t, 0)}")
        show("only in rust", rl, n)
        show("only in java", jl, n)
    return bad


def counts(laser, scen, rust_dir):
    r = read(os.path.join(rust_dir, name("rust", laser, scen)))
    print(f"\n=== {laser} {scen}: the Rust's lines per kind " + "=" * 20)
    if r is None:
        print("  missing rust dump")
        return
    c = collections.Counter(l.split(" ", 1)[0] for l in r)
    print("  " + ", ".join(f"{k} {v}" for k, v in sorted(c.items())))


def capped(cmd):
    """cmd under tools/capped.sh: a memory cap (PARITY_MEM, default 12G), a time limit (PARITY_SECONDS, default 1800) and the
    port's shared slice, so a dump that runs away is killed alone (an uncapped one took the whole machine, and the desktop
    with it, three times on 2026-11-16). Refuses to run without it."""
    tool = os.path.join(JAVA, "tools", "capped.sh")
    return [tool, "-m", os.environ.get("PARITY_MEM", "12G"), "-t", os.environ.get("PARITY_SECONDS", "1800"), "--"] + cmd


def run_rust(laser, land, scens, names, rust_dir):
    if not os.path.isdir(os.path.join(RUST_COPY, "mod", "src", "strike")):
        sys.exit(f"no Rust copy at {RUST_COPY}: git worktree add --detach {RUST_COPY} bc1d31f")
    strike = os.path.join(RUST_COPY, "mod", "src", "strike.rs")
    shutil.copy(os.path.join(HERE, "rust", "parity.rs"), os.path.join(RUST_COPY, "mod", "src", "strike", "parity.rs"))
    text = open(strike).read()
    if "mod parity;" not in text:
        open(strike, "w").write(text.replace("mod nuke;\n", "mod nuke;\n#[cfg(test)]\nmod parity;\n", 1))
    tmp = os.path.join(RUST_COPY, "parity-out")
    shutil.rmtree(tmp, ignore_errors=True)
    os.makedirs(tmp)
    env = dict(os.environ, PARITY_LASER=laser, PARITY_LAND=ensure_land(land), PARITY_OUT=tmp, PARITY_SCENARIOS=spec(scens, names))
    # (under a memory cap, so a dump that runs away is killed alone: an uncapped one took the whole machine, and the desktop with
    # it, three times; PARITY_MEM sets the cap, default 12G)
    cargo = capped(["cargo", "test", "--release", "--offline", "parity_dump", "--", "--ignored", "--nocapture"])
    subprocess.run(cargo, cwd=os.path.join(RUST_COPY, "mod"), env=env, check=True)
    for f in sorted(os.listdir(tmp)):
        src = os.path.join(tmp, f)
        for old in (f, f + ".gz"):
            if os.path.exists(os.path.join(rust_dir, old)):
                os.remove(os.path.join(rust_dir, old))
        if os.path.getsize(src) > GZIP_OVER:
            with open(src, "rb") as i, gzip.GzipFile(os.path.join(rust_dir, f + ".gz"), "wb", compresslevel=9, mtime=0) as o:
                shutil.copyfileobj(i, o)
        else:
            shutil.copy(src, os.path.join(rust_dir, f))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("laser", nargs="?")
    ap.add_argument("scenarios", nargs="*")
    ap.add_argument("-n", type=int, default=5, help="examples shown a kind (default 5)")
    ap.add_argument("--java", action="store_true", help="run ./gradlew parityDump first")
    ap.add_argument("--offline", action="store_true", help="with --java: Gradle --offline")
    ap.add_argument("--rust", action="store_true", help="redo the Rust dumps first (writes into tools/parity)")
    ap.add_argument("--counts", action="store_true", help="only the Rust's lines per kind")
    ap.add_argument("--list", action="store_true", help="list the lasers and their scenarios")
    ap.add_argument("--rust-dir", default=HERE)
    ap.add_argument("--java-dir", default=os.path.join(JAVA, "build", "parity"))
    a = ap.parse_args()
    if a.list or not a.laser:
        for k, (land, sc) in LASERS.items():
            print(f"{k}: land {land}; scenarios {', '.join(sc)}")
        sys.exit(0 if a.list else "give a laser (--list shows them)")
    if a.laser not in LASERS:
        sys.exit(f"{a.laser} has no entry in LASERS (see README.md); known: {', '.join(LASERS)}")
    land, scens = LASERS[a.laser]
    names = a.scenarios or list(scens)
    for n in names:
        if n not in scens:
            sys.exit(f"{a.laser} has no scenario {n}: {', '.join(scens)}")
    if a.rust:
        run_rust(a.laser, land, scens, names, a.rust_dir)
    if a.counts:
        for s in names:
            counts(a.laser, s, a.rust_dir)
        return
    if a.java:
        ensure_land(land)
        gradle = ["./gradlew", "parityDump", "--no-daemon", "-q"] + (["--offline"] if a.offline else [])
        # (PARITY_FLUIDCOLS=off: the land read and the craters' lava as the Rust has them, Land.FLUID_COLS)
        if os.environ.get("PARITY_FLUIDCOLS"):
            gradle.append("-Pfluidcols=" + os.environ["PARITY_FLUIDCOLS"])
        subprocess.run(capped(gradle + [f"-Plaser={a.laser}", f"-Pland={land}", f"-Pscenarios={spec(scens, names)}"]), cwd=JAVA, check=True)
    results = [compare(a.laser, s, a.rust_dir, a.java_dir, a.n) for s in names]
    print()
    if any(r is None for r in results):
        print("some dumps are missing")
        sys.exit(2)
    total = sum(results)
    print("PARITY" if total == 0 else f"{total} kinds differ")
    sys.exit(1 if total else 0)


if __name__ == "__main__":
    main()
