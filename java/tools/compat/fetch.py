#!/usr/bin/env python3
"""tools/compat/fetch.py [--adopt DIR ...] [--approved] [SLUG[@VERSION] ...]

Puts the mods of tools/compat/mods.lock.tsv in the harness's own folder, $ORBITAL_COMPAT/jars/SLUG/VERSION/FILE (outside
every game folder and the repo), each checked against the lock's size and sha512 and then made read-only. Nothing is run from
there: the runners copy a jar into a fresh run folder's mods (Gradle's -Pextramods, tools/ctest.sh's mods=).

  --adopt DIR   take any jar in DIR whose sha512 is in the lock (the jars already on disk: the Gradle cache, the test folders).
                No download.
  --approved    download what is still missing from Modrinth's CDN (the lock's URL). Only once the owner has said yes to downloading
                third-party mods: without it nothing is downloaded, and what is missing is listed.
  SLUG[@VER]    only these (default: every line of the lock with a version).

A file whose size or hash does not match is deleted and reported; the exit code is 1 if any did, or if anything asked for is missing.
"""
import argparse
import hashlib
import os
import shutil
import stat
import sys
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = Path(os.environ.get("ORBITAL_COMPAT", Path.home() / ".cache" / "orbital-compat"))
AGENT = "orbital-laser-compat-harness/1"
ALLOWED_HOSTS = ("https://cdn.modrinth.com/",)


def lock_rows(path):
    rows = []
    cols = None
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.startswith("#") or not line.strip():
            continue
        parts = line.split("\t")
        if cols is None:
            cols = parts
            continue
        rows.append(dict(zip(cols, parts)))
    return rows


def sha512(p):
    h = hashlib.sha512()
    with open(p, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def place(row):
    return ROOT / "jars" / row["slug"] / row["version"] / row["file"]


def good(p, row):
    return p.is_file() and p.stat().st_size == int(row["size"]) and sha512(p) == row["sha512"]


def seal(p):
    p.chmod(stat.S_IRUSR | stat.S_IRGRP | stat.S_IROTH)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("only", nargs="*")
    ap.add_argument("--lock", type=Path, default=HERE / "mods.lock.tsv")
    ap.add_argument("--adopt", type=Path, action="append", default=[])
    ap.add_argument("--approved", action="store_true")
    a = ap.parse_args()
    rows = [r for r in lock_rows(a.lock) if r["version"] != "none"]
    if a.only:
        rows = [r for r in rows if r["slug"] in a.only or r["slug"] + "@" + r["version"] in a.only]
    by_hash = {r["sha512"]: r for r in rows}
    bad = 0
    # (adopt the jars already on disk, by their hash alone: a name proves nothing)
    for d in a.adopt:
        for jar in sorted(Path(d).expanduser().rglob("*.jar")):
            h = sha512(jar)
            r = by_hash.get(h)
            if r is None:
                continue
            dest = place(r)
            if not good(dest, r):
                dest.parent.mkdir(parents=True, exist_ok=True)
                if dest.exists():
                    dest.chmod(stat.S_IWUSR | stat.S_IRUSR)
                    dest.unlink()
                shutil.copyfile(jar, dest)
                seal(dest)
                print(f"adopted {r['slug']} {r['version']} from {jar}")
    missing = []
    for r in rows:
        dest = place(r)
        if good(dest, r):
            print(f"ok      {r['slug']:16} {r['version']:32} {dest}")
            continue
        if dest.exists():
            dest.chmod(stat.S_IWUSR | stat.S_IRUSR)
            dest.unlink()
            print(f"BAD     {r['slug']} {r['version']}: size or sha512 not the lock's; deleted")
            bad += 1
        if not a.approved:
            missing.append(r)
            continue
        if not r["url"].startswith(ALLOWED_HOSTS):
            print(f"REFUSED {r['slug']}: {r['url']} is not Modrinth's CDN")
            bad += 1
            continue
        dest.parent.mkdir(parents=True, exist_ok=True)
        tmp = dest.with_suffix(".part")
        req = urllib.request.Request(r["url"], headers={"User-Agent": AGENT})
        with urllib.request.urlopen(req, timeout=120) as resp, open(tmp, "wb") as out:
            shutil.copyfileobj(resp, out)
        if good(tmp, r):
            tmp.rename(dest)
            seal(dest)
            print(f"fetched {r['slug']:16} {r['version']:32} {dest}")
        else:
            tmp.unlink()
            print(f"BAD     {r['slug']} {r['version']}: the download's size or sha512 is not the lock's; deleted")
            bad += 1
    if missing:
        print("\nnot here (downloading third-party mods waits on Kyle's yes; then run with --approved):")
        for r in missing:
            print(f"  {r['slug']:16} {r['version']:32} {int(r['size']) / 1e6:6.1f} MB  {r['url']}")
    return 1 if bad or (missing and a.only) else 0


if __name__ == "__main__":
    sys.exit(main())
