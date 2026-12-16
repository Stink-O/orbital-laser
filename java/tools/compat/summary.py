#!/usr/bin/env python3
"""tools/compat/summary.py RESULTS_DIR   The compatibility runs' table (server.sh's and client.sh's results folder): for each mod and
laser, whether the game started, crashed or failed the test, what the mod's mixin audit said (features lost: dev.orbital.MixinAudit's
WARN, once its hooks are in), Mixin's own errors, and the leftovers against the bare run (or the recorded baseline). Writes
RESULTS_DIR/summary.md and prints it.
"""
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
JAVA = HERE.parent.parent

MIXIN_ERRORS = re.compile(r"(Mixin apply.*failed|Critical injection failure|InvalidInjectionException|InvalidMixinException|"
                          r"Mixin transformation of .* failed|Error loading class|mixin.*could not be applied|NoSuchMethodError|NoSuchFieldError)", re.I)
CRASH = re.compile(r"(---- Minecraft Crash Report ----|Exception in thread \"(Server thread|Render thread|main)\"|A fatal error has been detected)")
AUDIT = re.compile(r"orbital: \d+ features? (is|are) off.*")
AUDIT_OK = re.compile(r"orbital: mixins: (\d+) took whole, (\d+) lost, (\d+) whose")


def first(rx, text):
    m = rx.search(text)
    return m.group(0)[:200] if m else ""


def leftovers(report, baseline):
    if not report.exists():
        return ""
    r = subprocess.run([sys.executable, str(JAVA / "tools/tests/leftovers.py"), "check", str(report), "--baseline", str(baseline)],
                       capture_output=True, text=True)
    rows = [l for l in r.stdout.splitlines() if l.startswith("| ") and not l.startswith("| laser") and not l.startswith("|---")]
    return "; ".join(l.split(" | ")[2] + ": " + l.split(" | ")[3].rstrip(" |") for l in rows)


def main():
    res = Path(sys.argv[1])
    rows = []
    # the bare runs, as this run's own baseline for leftovers (else the recorded one)
    bare = sorted((res / "bare").glob("*/report.md")) if (res / "bare").exists() else []
    baseline = JAVA / "tools/tests/leftovers.tsv"
    if bare:
        own = res / "bare-leftovers.tsv"
        subprocess.run([sys.executable, str(JAVA / "tools/tests/leftovers.py"), "record", *map(str, bare), "--baseline", str(own)], capture_output=True)
        baseline = own
    for d in sorted(p for p in res.iterdir() if p.is_dir()):
        runs = [d] if (d / "exit").exists() or (d / "skipped").exists() else sorted(p for p in d.iterdir() if p.is_dir())
        if (d / "skipped").exists() and not (d / "exit").exists():
            rows.append((d.name, "-", "skipped: " + (d / "skipped").read_text().strip(), "", "", ""))
            continue
        for run in runs:
            if (run / "skipped").exists():
                rows.append((d.name, run.name if run != d else "-", "skipped: " + (run / "skipped").read_text().strip(), "", "", ""))
                continue
            log = ""
            for name in ("latest.log", "run.log"):
                if (run / name).exists():
                    log += (run / name).read_text(encoding="utf-8", errors="replace")
            gradle = (run / "gradle.txt").read_text(encoding="utf-8", errors="replace") if (run / "gradle.txt").exists() else ""
            code = (run / "exit").read_text().strip() if (run / "exit").exists() else "?"
            crashed = first(CRASH, log + gradle) or ("crash report" if list(run.glob("crash-reports/*.txt")) or list(run.glob("crash-*.txt")) else "") \
                or ("hs_err (native crash)" if list(run.glob("hs_err_pid*.log")) else "")
            report = run / "report.md"
            verdict = ""
            if report.exists():
                t = report.read_text(encoding="utf-8")
                m = re.search(r"^\| \w+ \| (\*\*FAIL\*\*|pass) \|", t, re.M)
                verdict = ("FAIL" if m and "FAIL" in m.group(1) else "pass") if m else ("PASS" if re.search(r"^PASS$", t, re.M) else "FAIL")
            started = "crashed: " + crashed if crashed else (verdict or ("no report (exit " + code + ")"))
            audit = first(AUDIT, log)
            ok = AUDIT_OK.search(log)
            audit = audit or (f"{ok.group(2)} lost, {ok.group(1)} whole" if ok else "(no audit line: hooks not in this build)")
            mixin = first(MIXIN_ERRORS, log)
            rows.append((d.name, run.name if run != d else "-", started, audit, mixin, leftovers(report, baseline) if "client-" not in d.name else ""))
    out = ["| mod / set | laser | started / test | mixin audit | Mixin's own errors | leftovers against bare |", "|---|---|---|---|---|---|"]
    out += ["| " + " | ".join(c.replace("|", "/") for c in r) + " |" for r in rows]
    text = "\n".join(out) + "\n"
    (res / "summary.md").write_text(text, encoding="utf-8")
    print(text)


if __name__ == "__main__":
    main()
