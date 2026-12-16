#!/usr/bin/env python3
"""Checks the Orbital Override's parts (the spark gap) through its whole animation, three ways:

  faces      every box has all six faces (a face left out as "never seen" was seen once a part moved);
  planes     no two faces that point the same way lie on the same plane and overlap where either could be seen
             (z-fighting). "Could be seen": the spot just in front of the face is not inside any box;
  crossings  no two boxes cut through each other. They may touch, clear each other, or sleeve one another: one box
             going into or through another with its whole cross-section inside (a rod in a socket, a clamp round a
             rail). Anything else, two boxes overlapping at a corner or an edge, is a crossing.

The parts are moved as client/item/OverrideModel moves them (pose() below follows its update(): keep the two in step),
over several thousand poses: the hold from 0 to 1, the fire and the cooling, the clamps falling back, the rails
springing wider, the caps' jump, the pommel, the trigger, and the laser swap (OverrideSwap). The rails' lean (at most about 3 degrees, out
from their feet) is taken as a sideways shift that grows with height, each box kept upright, and judged only between
a rail's parts and everything not on that rail (a rail's own parts turn together). Left out: the collar's turn
(it sits between two flat faces and touches nothing else).

    python3 tools/item/zfight_check.py        # prints what it finds, or "none"; exit status 1 if anything
"""
import json, math, os, itertools, sys
HERE = os.path.dirname(os.path.abspath(__file__))
R = os.path.join(HERE, '../../common/src/main/resources/assets/orbitallaser/models/item/override')
EPS = 0.021          # pixels: closer than this counts as the same plane
RUN_Y0, RUN, LINE_TOP, GAP, BULB_SINK, ARC_FROM = 9.0, 8.0, 18.5, 3.5, 0.5, 0.06     # OverrideModel's

_cache = {}
def load(n):
    if n not in _cache:
        _cache[n] = [(e['from'][:], e['to'][:], frozenset(e['faces'])) for e in json.load(open(f'{R}/{n}.json'))['elements']]
    return _cache[n]
def moved(els, dx=0, dy=0, dz=0, sx=None, px=0, sy=None, py=0):
    """Boxes shifted, and stretched in x about px or in y about py."""
    out = []
    for f, t, faces in els:
        f, t = f[:], t[:]
        if sx is not None: f[0] = px + (f[0] - px) * sx; t[0] = px + (t[0] - px) * sx
        if sy is not None: f[1] = py + (f[1] - py) * sy; t[1] = py + (t[1] - py) * sy
        for k in range(3):
            if f[k] > t[k]: f[k], t[k] = t[k], f[k]
        out.append(([f[0] + dx, f[1] + dy, f[2] + dz], [t[0] + dx, t[1] + dy, t[2] + dz], faces))
    return out
def smooth(x):
    x = max(0.0, min(1.0, x)); return x * x * (3 - 2 * x)

def pose(charging, charge, slider, open_, hot, press, cap, plunger, shape, leaning=False, sw=None):
    """The parts where OverrideModel.update puts them for this state (the collar's turn left out)."""
    P = {'body': load('body'), 'pommel': moved(load('pommel'), dy=-1.6 * max(0, plunger)), 'collar': load('collar'),
         'trigger': moved(load('trigger'), dz=0.4 * max(0, min(1, press))), 'core': load('core'), 'lens': load('lens')}
    if sw:   # the lens's swell about its centre (8, 19, 8)
        k = sw['lensSwell']
        P['lens'] = [([8 + (f[0] - 8) * k, 19 + (f[1] - 19) * k, 8 + (f[2] - 8) * k], [8 + (t[0] - 8) * k, 19 + (t[1] - 19) * k, 8 + (t[2] - 8) * k], fc) for f, t, fc in load('lens')]
    shut = 0.95 * max(smooth(charge * 1.15), smooth(hot * 2.2))
    if sw: shut = max(shut, sw['shut'])
    P['shutter_l'] = moved(load('shutter_l'), dx=-shut); P['shutter_r'] = moved(load('shutter_r'), dx=shut)
    for i in range(4):
        on = (charge - (i + 0.6) / 4.6) * 9 if charging else (hot - 0.12 - 0.11 * (3 - i)) * 10 if hot > 0.02 else 0
        if on > 0.05: P[f'light{i}'] = load(f'light{i}')
    slide = max(max(0, slider) * RUN, sw['slide'] if sw else 0)
    span = LINE_TOP - RUN_Y0
    fill = span if hot > 0.03 else min(span, slide) if charge > 0.01 else 0
    if sw: fill = max(0, min(span, sw['fill']))
    for s, sign in (('l', -1), ('r', 1)):
        d = sign * 0.55 * open_
        def lean(els):
            # the rail's lean out from its foot, taken as a sideways shift that grows with height (each box stays upright)
            k = sign * math.tan(math.radians(4.2 * open_)) if leaning else 0
            return [([f[0] + k * ((f[1] + t[1]) / 2 - 8), f[1], f[2]], [t[0] + k * ((f[1] + t[1]) / 2 - 8), t[1], t[2]], fc) for f, t, fc in els]
        P[f'rail_{s}'] = lean(moved(load(f'rail_{s}'), dx=d))
        P[f'cap_{s}'] = lean(moved(load(f'cap_{s}'), dx=d, dy=1.4 * max(0, cap) + (sw['cap'] if sw else 0)))
        P[f'clamp_{s}'] = lean(moved(load(f'clamp_{s}'), dx=d, dy=slide))
        if fill > 0.02: P[f'lit_{s}'] = lean(moved(load(f'lit_{s}'), dx=d, sy=fill, py=RUN_Y0))
        if span - fill > 0.02: P[f'lining_{s}'] = lean(moved(load(f'lining_{s}'), dx=d, sy=span - fill, py=LINE_TOP))
    sunk = max(smooth(charge * 12), smooth(hot * 2.5))
    if sw: sunk = max(0, min(1, sw['sunk']))
    P['bulb'] = moved(load('bulb'), dy=-BULB_SINK * sunk)
    if charging and charge > ARC_FROM:
        wide = (GAP + 1.1 * open_) / GAP; grow = 0.3 + 0.7 * smooth(charge * 4)
        P['arc'] = moved(moved(load(f'arc{shape}'), sx=wide, px=8, sy=grow, py=0), dy=RUN_Y0 + slide)
    return P

def ease_out(x):
    x = 1 - max(0.0, min(1.0, x)); return 1 - x * x * x
def bump(x):
    return 0.0 if x <= 0 or x >= 1 else math.sin(math.pi * x)
def swap(t):
    """client/item/OverrideSwap.at: what the laser swap (the re-arm) adds to the parts at t ticks."""
    rack = ease_out(t / 3) if t < 3 else 1 if t < 4 else 1 - (t - 4) * (t - 4) / 4 if t < 6 else 0
    slide = 3 * rack
    return {'slide': slide, 'fill': slide if slide > 0.05 else -1, 'sunk': rack, 'cap': 0.35 * bump((t - 6) / 3),
            'shut': 0.5 * bump((t - 6) / 4.5), 'lensSwell': 1 + 0.1 * (1 - smooth((t - 6) / 3)) if t >= 6 else 1}

FACE = {'west': (0, 0), 'east': (0, 1), 'down': (1, 0), 'up': (1, 1), 'north': (2, 0), 'south': (2, 1)}
def buried(p, boxes):
    return any(all(f[k] + 1e-4 < p[k] < t[k] - 1e-4 for k in range(3)) for f, t, _ in boxes)
def rail_side(n):
    """'l' or 'r' for a part that is fixed to that rail and leans with it, else None."""
    return n[-1] if n.split('_')[0] in ('rail', 'cap', 'clamp', 'lit', 'lining') else None
def check(P, leaning=False):
    """leaning: P has the rails leaned (as a shift by height, which is only right between a rail's parts and the rest):
    then only pairs with one part on a rail and the other not on that rail are judged."""
    found = set()
    items = [(n, b) for n, els in P.items() for b in els]
    boxes = [b for _, b in items]
    for (na, a), (nb, b) in itertools.combinations(items, 2):
        if leaning and rail_side(na) == rail_side(nb): continue
        lo = [max(a[0][k], b[0][k]) for k in range(3)]; hi = [min(a[1][k], b[1][k]) for k in range(3)]
        ov = [hi[k] - lo[k] for k in range(3)]
        # crossings: the two boxes share some volume, and neither goes into the other with its whole cross-section
        if min(ov) > 0.03:
            full_a = sum(1 for k in range(3) if a[0][k] >= b[0][k] - 1e-6 and a[1][k] <= b[1][k] + 1e-6)
            full_b = sum(1 for k in range(3) if b[0][k] >= a[0][k] - 1e-6 and b[1][k] <= a[1][k] + 1e-6)
            if full_a < 2 and full_b < 2: found.add(('crossing', na, nb, ''))
        # planes: two faces the same way on one plane, overlapping, somewhere that can be seen
        for face, (ax, top) in FACE.items():
            pa, pb = (a[1] if top else a[0])[ax], (b[1] if top else b[0])[ax]
            if abs(pa - pb) > EPS: continue
            o = [k for k in range(3) if k != ax]
            if ov[o[0]] <= 0.02 or ov[o[1]] <= 0.02: continue
            out = (max(pa, pb) + 0.01) if top else (min(pa, pb) - 0.01)
            for i in range(5):
                for j in range(5):
                    p = [0, 0, 0]; p[ax] = out
                    p[o[0]] = lo[o[0]] + ov[o[0]] * (i + 0.5) / 5; p[o[1]] = lo[o[1]] + ov[o[1]] * (j + 0.5) / 5
                    if not buried(p, boxes): found.add(('same plane', na, nb, face))
    return found

def poses():
    hold = [i / 40 for i in range(41)]
    # the hold: the rails spread with it (a spring: tried a little behind and a little ahead), every arc shape
    for c in hold:
        for o in (0.12 + 0.5 * c, 0.5 * (0.12 + 0.5 * c), 0.22 + 0.5 * c, 0):
            for shape in range(4):
                yield (True, c, c, o, 0, 1, 0, c, shape)
    # let go part way: the charge sinks, the clamps with it, the rails closing, the pommel going home
    for c in hold:
        for o in (0.3 * c, 0, -0.05):
            for pl in (c, 0.5 * c, 0):
                yield (False, c, c, o, 0, 0.5, 0, pl, 0)
    # the fire and the cooling: hot from 1 down, the clamps at the top then falling, the rails sprung wide, the caps up
    for hot in (1, 0.9, 0.7, 0.5, 0.45, 0.3, 0.2, 0.1, 0.04, 0.03, 0.02, 0.01, 0):
        for sl in (1, 0.8, 0.5, 0.25, 0.1, 0.03, 0):
            for o in (0.8, 0.5, 0.2, 0, -0.07):
                for cap in (0, 0.25, 0.55):
                    yield (False, 0, sl, o, hot, 1, cap, 0, 0)
    # at rest, and the pinch as the laser changes
    for o in (0, -0.06, -0.12, -0.2, -0.35):
        for press in (0, 0.5, 1):
            for cap in (0, 0.12, 0.25):
                yield (False, 0, 0, o, 0, press, cap, 0, 0)

def swap_poses():
    """The laser swap, every twentieth of a tick, at rest (it does not play over a hold or a fire)."""
    for i in range(0, 221):
        yield (False, 0, 0, 0, 0, 0, 0, 0, 0), swap(i / 20)

def main():
    bad = set()
    names = sorted(f[:-5] for f in os.listdir(R) if f.endswith('.json') and f != 'base.json')
    for n in names:
        for f, t, faces in load(n):
            if all(t[k] - f[k] > 1e-6 for k in range(3)) and len(faces) != 6:
                bad.add(('face left out', n, ','.join(sorted(set(FACE) - faces)), ''))
    count = 0
    for p in poses():
        bad |= check(pose(*p)); count += 1
        if abs(p[3]) > 1e-6: bad |= check(pose(*p, leaning=True), leaning=True)
    for p, sw in swap_poses():
        bad |= check(pose(*p, sw=sw)); count += 1
    for b in sorted(bad): print(*[x for x in b if x != ''])
    print(f'{count} poses, {len(names)} parts:', f'{len(bad)} problems' if bad else 'none')
    return 1 if bad else 0

if __name__ == '__main__':
    sys.exit(main())
