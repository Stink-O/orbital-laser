#!/usr/bin/env python3
"""tools/compat/resolve.py [--game 26.3] [--out tools/compat/mods.lock.tsv]

Pins every mod of tools/compat/mods.txt to one exact Modrinth version for the game version, from Modrinth's API (metadata only:
nothing is downloaded), and writes the lock: slug, side, loader, version_number, version id, file name, URL, size, sha512, and the
projects it requires. fetch.py downloads exactly what the lock names and checks each file's size and sha512 against it.

A pin that is an exact version_number must exist for the game and loader; `latest` takes the newest of any kind, `latest-release`
the newest release (else the newest of any kind, said so). A mod with no version for the game is written with version `none`.
"""
import argparse
import json
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
API = "https://api.modrinth.com/v2"
# (a plain client name: no user or project details go to the API)
AGENT = "orbital-laser-compat-harness/1"


def get(path, **query):
    q = "&".join(k + "=" + urllib.parse.quote(json.dumps(v) if isinstance(v, list) else str(v)) for k, v in query.items())
    req = urllib.request.Request(API + path + ("?" + q if q else ""), headers={"User-Agent": AGENT})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=30) as r:
                return json.load(r)
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return None
            if attempt == 2:
                raise
        except urllib.error.URLError:
            if attempt == 2:
                raise
        time.sleep(2)


def read_mods(path):
    mods = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split(None, 4)
        slug, side, loader, pin = parts[:4]
        mods.append({"slug": slug, "side": side, "loader": loader, "pin": pin, "why": parts[4] if len(parts) > 4 else ""})
    return mods


def pick(versions, pin):
    if not versions:
        return None, "no version for this game and loader"
    if pin == "latest":
        return versions[0], ""
    if pin == "latest-release":
        rel = [v for v in versions if v["version_type"] == "release"]
        return (rel[0], "") if rel else (versions[0], "no release: newest " + versions[0]["version_type"])
    for v in versions:
        if v["version_number"] == pin:
            return v, ""
    return None, "pinned " + pin + " not found for this game and loader"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--game", default="26.3")
    ap.add_argument("--mods", type=Path, default=HERE / "mods.txt")
    ap.add_argument("--out", type=Path, default=HERE / "mods.lock.tsv")
    a = ap.parse_args()
    rows = []
    names = {}
    for m in read_mods(a.mods):
        versions = get("/project/" + m["slug"] + "/version", game_versions=[a.game], loaders=[m["loader"]]) or []
        v, note = pick(versions, m["pin"])
        if v is None:
            rows.append([m["slug"], m["side"], m["loader"], "none", "-", "-", "-", "0", "-", "-", note])
            print(f"{m['slug']:16} {m['loader']:8} none ({note})")
            continue
        f = next((x for x in v["files"] if x.get("primary")), v["files"][0])
        deps = []
        for d in v.get("dependencies", []):
            if d.get("dependency_type") != "required" or not d.get("project_id"):
                continue
            pid = d["project_id"]
            if pid not in names:
                p = get("/project/" + pid)
                names[pid] = p["slug"] if p else pid
            deps.append(names[pid])
        rows.append([m["slug"], m["side"], m["loader"], v["version_number"], v["id"], f["filename"], f["url"], str(f["size"]), f["hashes"]["sha512"],
                     ",".join(deps) or "-", note or v["version_type"] + " " + v["date_published"][:10]])
        print(f"{m['slug']:16} {m['loader']:8} {v['version_number']:32} {f['size']:>9} needs {','.join(deps) or '-'} {note}")
    head = "# tools/compat/resolve.py --game " + a.game + " (" + time.strftime("%Y-%m-%d") + "): Modrinth's metadata, one exact file a line. fetch.py downloads these.\n"
    cols = "slug\tside\tloader\tversion\tversion_id\tfile\turl\tsize\tsha512\trequires\tnote\n"
    a.out.write_text(head + cols + "".join("\t".join(r) + "\n" for r in rows), encoding="utf-8")
    print("wrote " + str(a.out))


if __name__ == "__main__":
    sys.exit(main())
