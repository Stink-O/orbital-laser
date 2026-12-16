#!/usr/bin/env python3
"""netbytes.py SERVER_PORT [RUN_FOLDER]   (job W3) What the server has sent each client's connection so far, bytes, as the kernel counts them (`ss`: after the
game's own compression, as the network carries it), one line per client: `A 12345678` (the client is named by its folder: the run's A/ or B/ is the java process's
working directory). Without a run folder the clients are named by their port."""
import os
import re
import subprocess
import sys


def ss(*args):
    return subprocess.run(["ss", *args], capture_output=True, text=True, timeout=10).stdout


def main():
    sport = sys.argv[1]
    # the clients' sockets (their process, and the port they connect from)
    owner = {}
    for line in ss("-tnpH", f"( dport = :{sport} )").splitlines():
        f = line.split()
        if len(f) < 5:
            continue
        lport = f[3].rsplit(":", 1)[1]
        m = re.search(r"pid=(\d+)", line)
        name = lport
        if m:
            try:
                cwd = os.readlink(f"/proc/{m.group(1)}/cwd")
                name = os.path.basename(cwd.rstrip("/"))
            except OSError:
                pass
        owner[lport] = name
    # the server's side of each: the bytes it has sent
    lines = ss("-tinH", f"( sport = :{sport} )").splitlines()
    for i, line in enumerate(lines):
        if not line.startswith(("ESTAB",)):
            continue
        f = line.split()
        peer = f[4].rsplit(":", 1)[1]
        info = lines[i + 1] if i + 1 < len(lines) else ""
        m = re.search(r"bytes_sent:(\d+)", info)
        print(owner.get(peer, peer), m.group(1) if m else "?")


main()
