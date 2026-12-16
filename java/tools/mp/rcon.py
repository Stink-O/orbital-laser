#!/usr/bin/env python3
"""rcon.py [--port N] [--password P] COMMAND...   One command to a Minecraft server's console over RCON (the server's
`enable-rcon=true`, `rcon.port`, `rcon.password` in server.properties), its reply printed. For the multiplayer test
(tools/mp/mptest.sh): ops, teleports, `/orbital ticks`, `/reload`, `stop`. Port and password also from MP_RCON_PORT and
MP_RCON_PASSWORD."""
import os
import socket
import struct
import sys


def packet(rid, kind, body):
    data = struct.pack("<ii", rid, kind) + body.encode("utf-8") + b"\x00\x00"
    return struct.pack("<i", len(data)) + data


def read(s):
    def exact(n):
        buf = b""
        while len(buf) < n:
            chunk = s.recv(n - len(buf))
            if not chunk:
                raise ConnectionError("rcon: the server closed the connection")
            buf += chunk
        return buf
    (n,) = struct.unpack("<i", exact(4))
    data = exact(n)
    rid, kind = struct.unpack("<ii", data[:8])
    return rid, kind, data[8:-2].decode("utf-8", "replace")


def run(port, password, command, timeout=30):
    with socket.create_connection(("127.0.0.1", port), timeout=timeout) as s:
        s.sendall(packet(1, 3, password))
        rid, _, _ = read(s)
        if rid == -1:
            raise PermissionError("rcon: wrong password")
        s.sendall(packet(2, 2, command))
        _, _, body = read(s)
        return body


def main():
    args = sys.argv[1:]
    port = int(os.environ.get("MP_RCON_PORT", "25591"))
    password = os.environ.get("MP_RCON_PASSWORD", "orbital-mp-test")
    while args and args[0] in ("--port", "--password"):
        if args[0] == "--port":
            port = int(args[1])
        else:
            password = args[1]
        args = args[2:]
    if not args:
        print(__doc__)
        return 2
    try:
        print(run(port, password, " ".join(args)))
    except OSError as e:
        print(f"error {e}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
