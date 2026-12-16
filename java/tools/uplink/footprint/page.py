#!/usr/bin/env python3
"""The side-by-side page: every laser's hub as the hand-made table draws it and as the measured one does, the measured
land beside them, the lasers that changed noticeably first.

    page.py OUT_DIR      (reads OUT_DIR/compare.json, hubs/, maps/, and seeds.json and vary.json when there)
"""
import html
import json
import os
import sys

NAMES = {"plasma": "Plasma", "godly": "Godly", "blackhole": "Black Hole", "meteor": "Meteor Storm", "mothership": "Mothership",
         "downfall": "Downfall", "planetkiller": "Planet Killer", "crystalbloom": "Crystal Bloom", "sinkhole": "Sinkhole",
         "payload": "Payload", "nuke": "Nuke", "rod": "Rod from God", "supercell": "Supercell", "hurricane": "Hurricane",
         "tsunami": "Tsunami", "fold": "Fold", "supervolcano": "Supervolcano", "skybreak": "Sky Breaks", "carpetbomb": "Carpet Bomb",
         "worldeater": "World Eater", "convergence": "Convergence", "earthquake": "Earthquake", "sixstars": "Six Stars",
         "colossi": "Colossi", "unloading": "Unloading"}


def main():
    out = sys.argv[1]
    cmp = json.load(open(os.path.join(out, "compare.json")))
    seeds = json.load(open(os.path.join(out, "seeds.json"))) if os.path.exists(os.path.join(out, "seeds.json")) else {}
    vary = json.load(open(os.path.join(out, "vary.json"))) if os.path.exists(os.path.join(out, "vary.json")) else {}
    notes = json.load(open(os.path.join(out, "notes.json"))) if os.path.exists(os.path.join(out, "notes.json")) else {}
    keys = list(cmp.keys())
    # (a round of changes: round.json names what changed in it, laser by laser; those come first, the rest after)
    rnd = json.load(open(os.path.join(out, "round.json"))) if os.path.exists(os.path.join(out, "round.json")) else None
    if rnd:
        changed = [k for k in keys if k in rnd]
        same = [k for k in keys if k not in rnd]
    else:
        changed = [k for k in keys if cmp[k]["changed"]]
        same = [k for k in keys if not cmp[k]["changed"]]

    def card(k, big):
        c = cmp[k]
        what = "; ".join(c["changed"]) if c["changed"] else f"about the same as the old view (marked area overlaps {c['iou']:.0%})"
        if rnd and k in rnd:
            what = rnd[k]
        v = vary.get(k, "")
        if k in seeds:
            s = seeds[k]
            v = (v + " " if v else "") + f"(another seed: crater {s['crater']:.0%} the same, marked land {s['marked']:.0%})"
        n = notes.get(k, "")
        img = "hub" if big else "hub small"
        return f"""<section class="laser{' small' if not big else ''}">
<h2>{html.escape(NAMES.get(k, k))}</h2>
<p class="what">{html.escape(what)}</p>
{f'<p class="note">{html.escape(n)}</p>' if n else ''}
<div class="row">
<figure><img class="{img}" src="hubs/old-{k}.png" alt="old {k}"><figcaption>hand-made (now)</figcaption></figure>
<figure><img class="{img}" src="hubs/measured-{k}.png" alt="measured {k}"><figcaption>measured</figcaption></figure>
<figure><a href="maps/land-{k}.png"><img class="{img} land" src="maps/land-{k}.png" alt="land {k}"></a><figcaption>the real land, top down</figcaption></figure>
</div>
{f'<p class="vary">Varies: {html.escape(v)}</p>' if v else ''}
</section>"""

    intro = (f"Round 2: the measured crater and swept-area outlines with each laser's signature marks drawn over them. The {len(changed)} lasers changed "
             "this round come first; the rest are as in round 1.") if rnd else f"{len(changed)} of {len(keys)} lasers changed noticeably; they come first."
    body = "\n".join(card(k, True) for k in changed)
    rest = "\n".join(card(k, False) for k in same)
    head = """<title>Measured Wheel Views</title>
<meta name="claude:viewport-fit-sides" content="cover">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Inter:wght@400;600&family=Space+Grotesk:wght@500;600&display=swap">
<style>
/* layout: one column of laser cards, each a row of three square pictures (old hub, measured hub, the real land) */
:root { --bg:#0f1216; --card:#171b21; --line:#29303a; --fg:#e4e8ee; --dim:#97a1b0; --hi:#e9b44c; color-scheme:dark;
  --display:"Space Grotesk", "Inter", system-ui, sans-serif; --body:"Inter", system-ui, sans-serif; }
@media (prefers-color-scheme: light) { :root:not([data-theme="dark"]) { --bg:#f3f4f6; --card:#ffffff; --line:#d8dce3; --fg:#14181e; --dim:#566070; --hi:#8f5f00; color-scheme:light; } }
:root[data-theme="light"] { --bg:#f3f4f6; --card:#ffffff; --line:#d8dce3; --fg:#14181e; --dim:#566070; --hi:#8f5f00; color-scheme:light; }
body { background:var(--bg); color:var(--fg); font:15px/1.5 var(--body); margin:0;
  padding-left:max(16px, env(safe-area-inset-left, 0px)); padding-right:max(16px, env(safe-area-inset-right, 0px)); padding-block:20px 40px; }
main { max-width:1180px; margin:0 auto; display:flex; flex-direction:column; gap:14px; }
h1, h2 { font-family:var(--display); text-wrap:balance; margin:0; }
h1 { font-size:26px; font-weight:600; } h2 { font-size:18px; font-weight:600; }
.lead { color:var(--dim); max-width:68ch; margin:0; }
.legend { display:flex; flex-wrap:wrap; gap:6px 14px; color:var(--dim); font-size:13px; margin:0; }
.legend i { display:inline-block; width:11px; height:11px; border-radius:2px; vertical-align:-1px; margin-right:5px; }
.laser { background:var(--card); border:1px solid var(--line); border-radius:8px; padding:12px 14px; display:flex; flex-direction:column; gap:6px; }
.what { color:var(--hi); margin:0; font-variant-numeric:tabular-nums; }
.note, .vary { color:var(--dim); margin:0; font-size:14px; max-width:90ch; }
.row { display:grid; grid-template-columns:repeat(auto-fit, minmax(220px, 1fr)); gap:10px; }
.small .row { grid-template-columns:repeat(auto-fit, minmax(160px, 220px)); }
figure { margin:0; min-width:0; } figure img { width:100%; max-width:100%; height:auto; aspect-ratio:1; object-fit:cover; border-radius:6px; display:block; background:#000; }
figure img.land { object-fit:contain; }
figcaption { color:var(--dim); font-size:12px; margin-top:3px; letter-spacing:0.02em; }
a:focus-visible { outline:2px solid var(--hi); outline-offset:2px; }
code { font-size:13px; }
.section { margin-top:18px; }
</style>
"""
    legend = ("""<p class="legend"><span><i style="background:#4682f0"></i>crater (ground 3+ lower)</span><span><i style="background:#be50be"></i>raised 2+</span>"""
              """<span><i style="background:#46965a"></i>trees and tall things gone</span><span><i style="background:#b08c46"></i>surface changed</span>"""
              """<span><i style="background:#22242a;outline:1px solid #555"></i>untouched</span><span>rings: green flattens, grey reach; white dot YOU</span></p>""")
    body_html = f"""<main>
<h1>The wheel's target views, measured</h1>
<p class="lead">Each laser fired headless with terrain on, from due south at the wheel's YOU, seed 7, on a fresh land. Its finished land is
compared column by column with the land before and drawn in the wheel's own shapes by the wheel's own code. The wheel's default since 2026-12-02;
<code>-Dorbital.footprints=old</code> brings back Horizon's. {intro}</p>
{legend}
{body}
<h1 class="section">{"As in round 1" if rnd else "About the same"}</h1>
{rest}
</main>
"""
    open(os.path.join(out, "artifact.html"), "w", encoding="utf-8").write(head + body_html)
    page = "<!doctype html>\n<html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1, viewport-fit=cover\">\n" + head + "</head><body>\n" + body_html + "</body></html>\n"
    open(os.path.join(out, "index.html"), "w", encoding="utf-8").write(page)


if __name__ == "__main__":
    main()
