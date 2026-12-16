#!/usr/bin/env python3
"""Renders one Surge XT note in a fresh process, for ui_render.Surge.render (on a cache miss).

Why a process of its own: Surge XT keeps some state across plugin instances in one process (seen 2026-12-06: round 2's
servo voice came out up to 1.4% different depending on what had been rendered before it in the same build), so a voice
rendered after others is not the voice rendered alone. Rendered alone it is the same every time.

    surge_worker.py JOB.npz OUT.npy      # JOB: surge path, norms, first (type) names, note, vel, hold, length, auto arrays
"""
import json
import sys

import dawdreamer as daw
import numpy as np

SR = 48000


def main():
    job = np.load(sys.argv[1], allow_pickle=False)
    meta = json.loads(str(job["meta"]))
    eng = daw.RenderEngine(SR, 64)
    syn = eng.make_plugin_processor("surge", meta["surge"])
    idx = {d["name"]: d["index"] for d in syn.get_parameters_description()}
    eng.load_graph([(syn, [])])
    norms = meta["norms"]
    first = [k for k in norms if k.endswith("Type")]
    for k in first:
        syn.set_parameter(idx[k], norms[k])
    eng.render(0.05)                      # let the type switches happen before their controls are set
    for k in norms:
        if k not in first:
            syn.set_parameter(idx[k], norms[k])
    eng.render(0.05)
    n = int(round(meta["length"] * SR))
    for i, k in enumerate(meta["auto"]):
        v = job[f"auto{i}"]
        a = np.full(n, v[-1])
        a[:min(n, len(v))] = v[:n]
        syn.set_automation(idx[k], a)
    syn.add_midi_note(int(meta["note"]), int(meta["vel"]), 0.0, float(meta["hold"]))
    eng.render(meta["length"])
    out = eng.get_audio().mean(axis=0).astype(np.float64)[:n]
    if not np.isfinite(out).all():
        sys.exit("surge_worker: NaN")
    np.save(sys.argv[2], out)


if __name__ == "__main__":
    main()
