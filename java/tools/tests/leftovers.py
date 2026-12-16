#!/usr/bin/env python3
"""tools/tests/leftovers.py check|record|table [REPORT.md ...] [--baseline tools/tests/leftovers.tsv]

The server game tests (`./gradlew runGameTest`, build/tests/report.md) fail on what a strike leaves: floating pieces, falling blocks
still alive, columns whose sky light is wrong, and so on. Some lasers leave some of that every run (the Meteor Storm's 18 pieces, the
Planet Killer's ~125, the Plasma's 4), so the suite is red before any change and a red result means nothing. This keeps a recorded
baseline of what each laser leaves (tools/tests/leftovers.tsv) and judges a run against it: a change is the failure, not the count.

  check   (default) each laser of the report(s) against the baseline: AS BEFORE (within the tolerance), WORSE (more than the
          baseline allows), NEW (a failure the baseline does not have: always counts), BETTER (less than recorded: say so, and
          record again once it holds). Exit 1 if any laser is WORSE or NEW.
  record  writes the baseline from one or more reports (several runs of the same build: the most each one left), keeping the
          notes of lines already there.
  table   BEFORE.md AFTER.md [...]: a Markdown table of each laser's leftovers and ticks in two (or more) reports side by side:
          floating pieces/blocks, pieces of leaves only, falling blocks left, the worst tick and the ticks over 50 ms, and what the
          strike's own sweep took away (world/Leftovers), for a change's before/after numbers.

Tolerance: a count may exceed the baseline's by 25% plus 2 (pieces: plus 20 blocks) before it is WORSE; `--tol 0` makes it exact.
"""
import argparse
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
JAVA = HERE.parent.parent
DEFAULT_BASELINE = HERE / "leftovers.tsv"

# What a failure line of StrikeRun's says, as a kind and its numbers (count, and blocks where it has them). Anything else is "other".
KINDS = [
    ("floating", re.compile(r"^(\d+) floating pieces \((\d+) blocks")),
    ("falling", re.compile(r"^(\d+) falling block entities still alive")),
    ("throws", re.compile(r"^(\d+) instanced throws still in flight")),
    ("skylight", re.compile(r"^(\d+) columns with the sky light not 15")),
    ("heightmap", re.compile(r"^(\d+) heightmap and (\d+) sky-light source values")),
]


def parse(report):
    """{laser: {"result": pass|FAIL, "fails": {kind: (count, blocks)}, "other": [line, ...]}} of a report.md."""
    text = Path(report).read_text(encoding="utf-8")
    out = {}
    for m in re.finditer(r"^\| (\w+) \| (\*\*FAIL\*\*|pass) \|", text, re.M):
        out[m.group(1)] = {"result": "FAIL" if "FAIL" in m.group(2) else "pass", "fails": {}, "other": []}
    for sec in re.split(r"^## ", text, flags=re.M)[1:]:
        laser = sec.split(" ", 1)[0].strip()
        if laser not in out:
            continue
        block = re.search(r"Failed because:\n\n((?:- .*\n)+)", sec)
        if not block:
            continue
        for line in block.group(1).splitlines():
            line = line[2:].strip()
            for kind, rx in KINDS:
                k = rx.match(line)
                if k:
                    nums = [int(g) for g in k.groups()]
                    count = nums[0] if kind != "heightmap" else nums[0] + nums[1]
                    blocks = nums[1] if kind == "floating" else 0
                    out[laser]["fails"][kind] = (count, blocks)
                    break
            else:
                out[laser]["other"].append(line)
    return out


def other_key(line):
    """A non-leftover failure as a kind: its words without numbers ("crater too small: radius N, documented N")."""
    return "other:" + re.sub(r"\d+(\.\d+)?", "N", line)[:120]


def read_baseline(path):
    base = {}
    if not Path(path).exists():
        return base
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#") or line.startswith("laser\t"):
            continue
        p = line.split("\t")
        p += [""] * (6 - len(p))
        base.setdefault(p[0], {})[p[1]] = {"count": int(p[2] or 0), "blocks": int(p[3] or 0), "runs": p[4], "note": p[5]}
    return base


def check(reports, baseline, tol):
    base = read_baseline(baseline)
    worst = 0
    rows = []
    for rep in reports:
        for laser, r in parse(rep).items():
            b = base.get(laser, {})
            seen = set()
            verdicts = []
            for kind, (count, blocks) in r["fails"].items():
                seen.add(kind)
                if kind not in b:
                    verdicts.append(f"NEW {kind} {count}" + (f" ({blocks} blocks)" if blocks else ""))
                    continue
                allow = b[kind]["count"] * (1 + tol) + (2 if tol else 0)
                allow_b = b[kind]["blocks"] * (1 + tol) + (20 if tol else 0)
                if count > allow or (kind == "floating" and blocks > allow_b):
                    verdicts.append(f"WORSE {kind} {count}/{blocks} (baseline {b[kind]['count']}/{b[kind]['blocks']})")
                elif count < b[kind]["count"]:
                    verdicts.append(f"BETTER {kind} {count} (baseline {b[kind]['count']})")
                else:
                    verdicts.append(f"as before: {kind} {count}" + (f"/{blocks}" if kind == "floating" else ""))
            for line in r["other"]:
                k = other_key(line)
                seen.add(k)
                verdicts.append(("as before: " if k in b else "NEW ") + line)
            for kind in b:
                if kind not in seen and b[kind]["count"] > 0:
                    verdicts.append(f"BETTER {kind.split(':')[0]}: none (baseline {b[kind]['count']})")
            bad = any(v.startswith(("NEW", "WORSE")) for v in verdicts)
            worst = max(worst, 1 if bad else 0)
            state = "REGRESSION" if bad else ("BETTER" if any(v.startswith("BETTER") for v in verdicts) else "AS BEFORE")
            rows.append((laser, r["result"], state, "; ".join(verdicts) or "nothing left"))
    print("| laser | suite says | against the baseline | what |\n|---|---|---|---|")
    for row in rows:
        print("| " + " | ".join(row) + " |")
    return worst


def record(reports, baseline):
    old = read_baseline(baseline)
    merged = {}
    lasers = {}
    for rep in reports:
        for laser, r in parse(rep).items():
            lasers[laser] = lasers.get(laser, 0) + 1
            m = merged.setdefault(laser, {})
            for kind, (count, blocks) in r["fails"].items():
                c, bl, n = m.get(kind, (0, 0, 0))
                m[kind] = (max(c, count), max(bl, blocks), n + 1)
            for line in r["other"]:
                k = other_key(line)
                c, bl, n = m.get(k, (0, 0, 0))
                m[k] = (1, 0, n + 1)
    lines = ["# The server game tests' leftovers, per laser (tools/tests/leftovers.py record): the most each kind came to over the runs",
             "# recorded. `leftovers.py check` fails a run only where it is worse than this or new. A laser with no line left nothing.",
             "# runs: in how many of the recorded runs the kind showed. note: why it is accepted, kept across records.",
             "laser\tkind\tcount\tblocks\truns\tnote"]
    for laser in sorted(lasers):
        for kind, (c, bl, n) in sorted(merged.get(laser, {}).items()):
            note = old.get(laser, {}).get(kind, {}).get("note", "")
            lines.append(f"{laser}\t{kind}\t{c}\t{bl}\t{n}/{lasers[laser]}\t{note}")
    Path(baseline).write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"wrote {baseline}: {sum(len(v) for v in merged.values())} kinds over {len(lasers)} lasers from {len(reports)} report(s)")
    return 0


def details(report):
    """{laser: {...}} of a report.md: the summary row's ticks and each section's leftover numbers (0 where it says nothing)."""
    text = Path(report).read_text(encoding="utf-8")
    out = {}
    for m in re.finditer(r"^\| (\w+) \| (?:\*\*FAIL\*\*|pass) \| [^|]* \| [^|]* \| ([\d.]+) \| (\d+) \|", text, re.M):
        out[m.group(1)] = {"worst": float(m.group(2)), "over50": int(m.group(3)), "pieces": 0, "blocks": 0, "leafp": 0, "leafb": 0,
                           "falling": 0, "swept": 0, "sweptb": 0}
    for sec in re.split(r"^## ", text, flags=re.M)[1:]:
        laser = sec.split(" ", 1)[0].strip()
        d = out.get(laser)
        if d is None:
            continue
        m = re.search(r"standing over the ground's solid mass: \*\*(\d+)\*\* \((\d+) blocks", sec)
        if m:
            d["pieces"], d["blocks"] = int(m.group(1)), int(m.group(2))
        m = re.search(r"Not counted: (\d+) of leaves only \((\d+) blocks", sec)
        if m:
            d["leafp"], d["leafb"] = int(m.group(1)), int(m.group(2))
        m = re.search(r"falling block entities left: (\d+)", sec)
        if m:
            d["falling"] = int(m.group(1))
        m = re.search(r"world/Leftovers, [A-Za-z]+\): (\d+) pieces \((\d+) blocks", sec)
        if m:
            d["swept"], d["sweptb"] = int(m.group(1)), int(m.group(2))
    return out


def table(reports):
    runs = [details(r) for r in reports]
    lasers = []
    for r in runs:
        for k in r:
            if k not in lasers:
                lasers.append(k)
    arrow = lambda vals: " / ".join(vals)
    print("| laser | floating pieces (blocks) | of leaves only | falling left | worst tick ms | ticks > 50 ms | swept (blocks) |")
    print("|---|---|---|---|---|---|---|")
    for k in lasers:
        cells = [[], [], [], [], [], []]
        for r in runs:
            d = r.get(k)
            if d is None:
                for c in cells:
                    c.append("-")
                continue
            cells[0].append(f"{d['pieces']} ({d['blocks']})")
            cells[1].append(f"{d['leafp']} ({d['leafb']})")
            cells[2].append(str(d["falling"]))
            cells[3].append(f"{d['worst']:.1f}")
            cells[4].append(str(d["over50"]))
            cells[5].append(f"{d['swept']} ({d['sweptb']})")
        print("| " + k + " | " + " | ".join(arrow(c) for c in cells) + " |")
    return 0


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("mode", nargs="?", default="check", choices=["check", "record", "table"])
    ap.add_argument("reports", nargs="*", type=Path)
    ap.add_argument("--baseline", type=Path, default=DEFAULT_BASELINE)
    ap.add_argument("--tol", type=float, default=0.25)
    a = ap.parse_args()
    reports = a.reports or [JAVA / "build" / "tests" / "report.md"]
    for r in reports:
        if not r.exists():
            sys.exit(f"no report at {r}: run the game tests first (tools/tests/check.sh)")
    if a.mode == "table":
        return table(reports)
    return check(reports, a.baseline, a.tol) if a.mode == "check" else record(reports, a.baseline)


if __name__ == "__main__":
    sys.exit(main())
