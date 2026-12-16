#!/bin/bash
# waitok.sh [LOAD]: returns once no Horizon game of the owner's is open and the 1-minute load is under LOAD (default 12, COMMON.md's
# limit; a lower one for a measuring run), checking every 30 s.
while :; do
  if ! pgrep -x horizon-client >/dev/null && python3 -c 'import sys; sys.exit(0 if float(open("/proc/loadavg").read().split()[0]) < float(sys.argv[1]) else 1)' "${1:-12}"; then
    exit 0
  fi
  sleep 30
done
