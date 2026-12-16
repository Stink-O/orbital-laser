#!/usr/bin/env python3
"""laser-keys.py: prints every laser's key, one a line, in Laser.ALL's order (the wheel's), read from common's Laser.java.
For scripts that run every laser (tools/ctest-sweep.sh): a hand-written list falls behind as lasers are added."""
import pathlib
import re
import sys

src = (pathlib.Path(__file__).resolve().parent.parent / "common/src/main/java/dev/orbital/Laser.java").read_text()
keys = dict(re.findall(r'public static final Laser ([A-Z_]+) = new Laser\("([a-z0-9]+)"', src))
m = re.search(r"List<Laser> ALL = List\.of\(([^;]*)\);", src)
if not m:
    sys.exit("laser-keys: no Laser.ALL in Laser.java")
for name in re.findall(r"[A-Z_]+", m.group(1)):
    if name not in keys:
        sys.exit(f"laser-keys: {name} in Laser.ALL has no constant")
    print(keys[name])
