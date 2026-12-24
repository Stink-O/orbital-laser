#!/usr/bin/env python3
"""The Orbital Override in the hand, as a spark gap: an orange grip, a dark block and two steel rails with orange clamps, the
loaded laser's light arcing between them. Its colours are the original flat icon's (orange, greys, near-black, the glow).

The model is written in PARTS (models/item/override/*.json), each an ordinary cuboid model; the game bakes them and the
mod's own item model type (client/item/OverrideModel, "orbitallaser:override") moves each one every frame from the holder's
state: the rails spread and lean, the clamps ride the arc up, the collar turns, the pommel draws out, shutters open, lights
step on, the ember breathes. Sizes that the Java reads are marked [java]: keep OverrideModel's constants in step.

Writes the item definition, every part and every texture (all drawn here, nothing borrowed):
    python3 tools/item/override_fork.py [ASSETS_DIR]
Axis-aligned cuboids only, on the pixel grid.
"""
import json, os, sys, hashlib, glob
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
R = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '../../common/src/main/resources/assets/orbitallaser')
N = 'orbital_override'
ATLAS = 64                    # texels; one texel is one pixel of the model
K = 16 / ATLAS
FOOT_Y, RUN_Y0, RUN, TOP_Y = 8, 9, 8, 19      # [java] the rails' feet, the clamps' run up the rails, the rails' top
LINE_TOP = TOP_Y - 0.5                         # [java] the linings' top

# ---- materials: (light, mid, dark, darkest); the original icon's orange, greys and near-black ----
MAT = {
    'orange': [(255, 176, 72), (255, 138, 0), (214, 100, 6), (156, 66, 12)],
    'steel':  [(224, 229, 238), (172, 180, 196), (122, 131, 150), (85, 94, 110)],
    'dark':   [(85, 94, 110), (51, 58, 71), (36, 40, 52), (24, 26, 34)],
    'line':   [(40, 44, 56), (30, 33, 43), (24, 26, 34), (18, 19, 25)],
    'red':    [(255, 96, 84), (226, 52, 48), (168, 30, 36), (110, 18, 28)],
    'glass':  [(255, 255, 255), (232, 238, 247), (198, 210, 230), (160, 174, 202)],   # neutral: the laser's colour tints it
}

def h01(*a):
    return hashlib.md5(repr(a).encode()).digest()[0] / 255

def texel(mat, face, wx, wy, wz):
    """The colour of one texel of a face, from where it is on the model (so faces agree with their neighbours)."""
    p = MAT[mat]
    n = h01(mat, face, round(wx * 2), round(wy * 2), round(wz * 2))
    t = 1
    if mat == 'orange':
        if n > 0.84: t = 0
        elif n < 0.14: t = 2
        if 1 <= wy < 5 and int(wy) % 2 == 0 and face not in ('up', 'down'): t = 2      # the grip's wrap
        if face == 'down': t = 3
    elif mat == 'steel':
        if n > 0.93: t = 0
        if wy >= RUN_Y0 and int(wy - RUN_Y0) % 4 == 3 and face in ('east', 'west'): t = 2   # a faint graduation on the rails
        if face == 'down': t = 3
    elif mat == 'dark':
        t = 1 if n > 0.35 else 2
        if n > 0.9: t = 0
    elif mat == 'line':
        t = 1 if n > 0.5 else 2
    elif mat == 'red':
        t = 0 if n > 0.6 else 1
    elif mat == 'glass':
        t = 2 if face in ('east', 'west') else 1
        if face == 'up': t = 0
        if face == 'down': t = 3
    return p[min(t, 3)]

class Atlas:
    def __init__(self):
        self.im = Image.new('RGBA', (ATLAS, ATLAS), (0, 0, 0, 0))
        self.x = self.y = self.rowh = 0
        self.cache = {}
        self.sw = {}          # flat swatches (4x4 each, the uv takes the inner 2x2): white, soft white, dim
        for i, (k, c) in enumerate([('white', (255, 255, 255)), ('soft', (214, 226, 240)), ('dim', (120, 136, 160))]):
            for a in range(4):
                for b in range(4):
                    self.im.putpixel((ATLAS - 4 * (i + 1) + a, ATLAS - 4 + b), c + (255,))
            self.sw[k] = [(ATLAS - 4 * (i + 1) + 1) * K, (ATLAS - 3) * K, (ATLAS - 4 * (i + 1) + 3) * K, (ATLAS - 1) * K]
    def rect(self, w, h):
        if self.x + w > ATLAS:
            self.x = 0; self.y += self.rowh; self.rowh = 0
        assert self.y + h <= ATLAS - 4, 'atlas full'
        r = (self.x, self.y); self.x += w; self.rowh = max(self.rowh, h)
        return r

A = Atlas()

def box(f, t, mat=None, lit=None, tint=False, glow=0, tex='#b'):
    """A cuboid. mat: painted from the atlas; lit: a flat swatch (white/soft/dim), optionally tinted and glowing."""
    e = {'from': list(f), 'to': list(t), 'faces': {}}
    if glow: e['light_emission'] = glow
    x0, y0, z0 = f; x1, y1, z1 = t
    dims = {'north': (x1 - x0, y1 - y0), 'south': (x1 - x0, y1 - y0), 'east': (z1 - z0, y1 - y0), 'west': (z1 - z0, y1 - y0),
            'up': (x1 - x0, z1 - z0), 'down': (x1 - x0, z1 - z0)}
    for face, (w, h) in dims.items():
        if lit:
            fc = {'uv': A.sw[lit] if tex == '#b' else [0, 0, 16, 16], 'texture': tex}
            if tint: fc['tintindex'] = 0
            e['faces'][face] = fc
            continue
        tw, th = max(1, round(w)), max(1, round(h))
        key = (mat, face, tuple(f), tuple(t))
        if key not in A.cache:
            rx, ry = A.rect(tw, th)
            for j in range(th):
                for i in range(tw):
                    # where this texel is on the model (uv runs left to right, top to bottom, as the game maps a face)
                    if face == 'north': w3 = (x1 - 1 - i, y1 - 1 - j, z0)
                    elif face == 'south': w3 = (x0 + i, y1 - 1 - j, z1)
                    elif face == 'east': w3 = (x1, y1 - 1 - j, z1 - 1 - i)
                    elif face == 'west': w3 = (x0, y1 - 1 - j, z0 + i)
                    elif face == 'up': w3 = (x0 + i, y1, z0 + j)
                    else: w3 = (x0 + i, y0, z1 - 1 - j)
                    A.im.putpixel((rx + i, ry + j), texel(mat, face, *w3) + (255,))
            A.cache[key] = [rx * K, ry * K, (rx + tw) * K, (ry + th) * K]
        e['faces'][face] = {'uv': A.cache[key], 'texture': tex}
        if tint: e['faces'][face]['tintindex'] = 0
    return e

LIGHTS = [(5.25, 6.25), (5.25, 7.25), (10.25, 7.25), (10.25, 6.25)]     # the four step lights, in the order they come on

def drop(e, *faces):
    """(Round 4: no face is left out any more. A face judged "never seen" was seen once a part moved; every box keeps
    all six, and tools/item/zfight_check.py checks that.)"""
    return e

def cross(y0, y1, mat):
    """A plus-shaped ring of three boxes that meet without overlapping (one bar and two stubs)."""
    return [box((6, y0, 7), (10, y1, 9), mat), box((7, y0, 6), (9, y1, 7), mat), box((7, y0, 9), (9, y1, 10), mat)]

def glint(e, faces=('north', 'south')):
    """The original icon's glint on a glass face: its upper left texel white, the two beside it pale."""
    for f in faces:
        u0, v0, u1, v1 = e['faces'][f]['uv']
        x, y = round(u0 / K), round(v0 / K)
        A.im.putpixel((x, y), (255, 255, 255, 255))
    return e

def parts():
    P = {}
    # the body: the grip, the block (orange at its ends, as the icon's bands), the lights' dark sockets, and between the
    # rails the terminal the arc starts from: a steel plate, a dark riser, a contact post each side (the bulb is its own part)
    P['body'] = [box((7, 1, 7), (9, 5, 9), 'orange'),
                 box((6, 6, 6), (10, 8, 10), 'dark'), box((5, 6, 7), (6, 8, 9), 'orange'), box((10, 6, 7), (11, 8, 9), 'orange'),
                 box((6.5, 8, 7), (9.5, 8.4, 9), 'steel'), box((7, 8.4, 7.25), (9, 8.6, 8.75), 'dark'),
                 box((6.5, 8.4, 7.75), (7, 8.7, 8.25), 'steel'), box((9, 8.4, 7.75), (9.5, 8.7, 8.25), 'steel')]
    for x, y in LIGHTS:
        P['body'] += [box((x, y, 6.8), (x + 0.5, y + 0.5, 7.02), 'line'), box((x, y, 8.98), (x + 0.5, y + 0.5, 9.2), 'line')]
    # the terminal's bulb: a steady light in the laser's colour; it sinks into the riser while the arc is up the rails
    # (the posts stop just under the clamps' electrodes, which rest over them: they meet, they don't cross)
    P['bulb'] = [box((7.6, 8.2, 7.6), (8.4, 9.2, 8.4), 'glass', tint=True, glow=15)]
    # the pommel on its stem (drawn out as it charges), the collar (it turns), the trigger (pressed while the button is)
    P['pommel'] = cross(0, 1, 'steel') + [drop(box((7.5, 1, 7.5), (8.5, 2.75, 8.5), 'line'), 'up', 'down')]
    P['collar'] = cross(5, 6, 'steel')
    P['trigger'] = [box((7.5, 2.5, 6.5), (8.5, 3.5, 7.02), 'red')]
    # the light inside the block and the shutters over it, front and back
    P['core'] = [drop(box((7, 6.5, 5.75), (9, 7.5, 6), lit='soft', tint=True, glow=15), 'south'), drop(box((7, 6.5, 10), (9, 7.5, 10.25), lit='soft', tint=True, glow=15), 'north')]
    P['shutter_l'] = [drop(box((6, 6, 5.5), (8, 8, 6), 'dark'), 'south'), drop(box((6, 6, 10), (8, 8, 10.5), 'dark'), 'north')]
    P['shutter_r'] = [drop(box((8, 6, 5.5), (10, 8, 6), 'dark'), 'south'), drop(box((8, 6, 10), (10, 8, 10.5), 'dark'), 'north')]
    for i, (x, y) in enumerate(LIGHTS):
        P[f'light{i}'] = [box((x - .1, y - .1, 6.65), (x + .6, y + .6, 7.05), lit='white', tint=True, glow=15),
                          box((x - .1, y - .1, 8.95), (x + .6, y + .6, 9.35), lit='white', tint=True, glow=15)]
    # the rails, each with its foot and the arm that holds the lens; an orange cap on each tip; an orange clamp round each
    # (wider than the rail and its lining on every side: no face of it lies on one of theirs) with its electrode
    for s, xi in (('l', 6), ('r', 10)):
        xo = xi - 1 if s == 'l' else xi                      # the rail's own pixel column
        aa, ab = (xi, xi + 2.4) if s == 'l' else (xi - 2.4, xi)    # (long enough to stay in the lens when the rails spring wide)
        P[f'rail_{s}'] = [drop(box((xo, FOOT_Y, 7), (xo + 1, RUN_Y0, 9), 'dark'), 'up', 'down'), drop(box((xo, RUN_Y0, 7), (xo + 1, TOP_Y, 9), 'steel'), 'up', 'down'),
                          box((aa, TOP_Y - 0.5, 7.6), (ab, TOP_Y + 0.5, 8.4), 'steel')]
        P[f'cap_{s}'] = [box((xo, TOP_Y, 7), (xo + 1, TOP_Y + 1, 9), 'orange'), drop(box((xo + 0.1, TOP_Y - 0.5, 7.1), (xo + 0.9, TOP_Y + 0.5, 8.9), 'line'), 'up', 'down')]
        ca, cb = (xi - 1.5, xi + 0.3) if s == 'l' else (xi - 0.3, xi + 1.5)
        na, nb = (xi + 0.3, xi + 0.7) if s == 'l' else (xi - 0.7, xi - 0.3)
        P[f'clamp_{s}'] = [box((ca, RUN_Y0 - 0.5, 6.5), (cb, RUN_Y0 + 0.5, 9.5), 'orange'), box((na, RUN_Y0 - 0.25, 7.6), (nb, RUN_Y0 + 0.25, 8.4), 'steel')]
        # the lining, in two parts the Java stretches so they meet and never overlap: lit from the foot up to the arc,
        # dark from there to the top [java: each one pixel tall]
        la, lb = (xi, xi + 0.25) if s == 'l' else (xi - 0.25, xi)
        P[f'lit_{s}'] = [drop(box((la, RUN_Y0, 7.5), (lb, RUN_Y0 + 1, 8.5), lit='soft', tint=True, glow=15), 'up', 'down')]
        P[f'lining_{s}'] = [drop(box((la, LINE_TOP - 1, 7.5), (lb, LINE_TOP, 8.5), 'line'), 'up', 'down')]
    # the lens between the tips, where the light leaves: the original icon's, glass in the laser's colour with its glint
    P['lens'] = [glint(box((7, TOP_Y - 1, 7.25), (9, TOP_Y + 1, 8.75), 'glass', tint=True, glow=15))]
    P['lens_hot'] = [box((7, TOP_Y - 1, 7.25), (9, TOP_Y + 1, 8.75), lit='white', glow=15)]
    # the arc, four shapes about y = 0 (the Java puts one between the clamps): the ends the laser's colour, the middle white-hot
    xs = [6.7, 7.35, 8, 8.65, 9.3]
    for n, zig in enumerate(([0, 1, 0, 1], [1, 0, 1, 0], [0, 1, 1, 0], [1, 0, 0, 1])):
        P[f'arc{n}'] = [box((xs[i], zig[i] - 1, 7.5), (xs[i + 1], zig[i], 8.5), lit='white', tint=i in (0, 3), glow=15) for i in range(4)]
    # the bolt that leaves the lens (one pixel tall at y = 0; the Java stretches it and sends it up): a white core in a sheath
    P['beam'] = [box((7.5, 0, 7.5), (8.5, 1, 8.5), lit='white', glow=15)]
    g = box((7, 0, 7), (9, 1, 9), lit='white', tint=True, glow=15, tex='#s'); g['shade'] = False
    P['beam_glow'] = [g]
    return P

DISPLAY = {
    'thirdperson_righthand': {'rotation': [24, 0, 0], 'translation': [0, 4.5, 0.25], 'scale': [0.72, 0.72, 0.72]},
    'thirdperson_lefthand': {'rotation': [24, 0, 0], 'translation': [0, 4.5, 0.25], 'scale': [0.72, 0.72, 0.72]},
    'firstperson_righthand': {'rotation': [0, -62, 14], 'translation': [1.13, 3.4, 1.13], 'scale': [0.44, 0.44, 0.44]},
    # (the same numbers as the right hand's: the game mirrors a left hand's transform itself, its y and z turns and x shift negated
    # (ItemTransform.apply's left-hand fix), and the model is symmetric about x 8, so the off hand shows the main hand's mirror.
    # Vanilla's flat items write their left hand's turns negated because a flat sprite lies in the mirror plane; a 3D model
    # given those turned the same way in both hands, facing out instead of in, the off-hand fault the owner saw on 2026-12-06)
    'firstperson_lefthand': {'rotation': [0, -62, 14], 'translation': [1.13, 3.4, 1.13], 'scale': [0.44, 0.44, 0.44]},
}

def soft_tex(name, fn):
    im = Image.new('RGBA', (16, 16), (255, 255, 255, 0))
    for y in range(16):
        for x in range(16):
            im.putpixel((x, y), (255, 255, 255, int(fn(x, y))))
    im.save(f'{R}/textures/item/{name}.png')

def build():
    os.makedirs(f'{R}/models/item/override', exist_ok=True)
    for old in glob.glob(f'{R}/models/item/{N}_fork*.json') + glob.glob(f'{R}/models/item/override/*.json') + glob.glob(f'{R}/textures/item/{N}_fork_halo*.png'):
        os.remove(old)
    P = parts()
    tex = {'b': f'orbitallaser:item/{N}_fork', 's': f'orbitallaser:item/{N}_fork_sheath',
           'particle': f'orbitallaser:item/{N}_fork'}
    json.dump({'textures': tex, 'gui_light': 'front', 'display': DISPLAY}, open(f'{R}/models/item/override/base.json', 'w'), indent='\t')
    for name, els in P.items():
        json.dump({'parent': 'orbitallaser:item/override/base', 'elements': els}, open(f'{R}/models/item/override/{name}.json', 'w'), separators=(',', ':'))
    A.im.save(f'{R}/textures/item/{N}_fork.png')
    soft_tex(f'{N}_fork_sheath', lambda x, y: 110 * max(0.0, 1 - abs(x - 7.5) / 8) ** 1.3)
    # the line into the sky, in the world (OverrideBeamMixin draws it as the beacon's beam is drawn): pale, faintly streaked
    os.makedirs(f'{R}/textures/entity', exist_ok=True)
    bm = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            v = 236 + int(19 * h01('beam', x, y // 2))
            bm.putpixel((x, y), (v, v, v, 255))
    bm.save(f'{R}/textures/entity/override_beam.png')
    return P

def item_json(P):
    tint = [{'type': 'orbitallaser:laser_glow'}]
    part = {name: {'type': 'minecraft:model', 'model': f'orbitallaser:item/override/{name}', 'tints': tint} for name in P}
    d = {'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context',
                   'cases': [{'when': ['gui', 'ground', 'fixed', 'on_shelf'],
                              'model': {'type': 'minecraft:model', 'model': f'orbitallaser:item/{N}',
                                        'tints': [{'type': 'minecraft:constant', 'value': -1}, {'type': 'orbitallaser:laser_glow'},
                                                  {'type': 'minecraft:constant', 'value': -1}]}}],
                   'fallback': {'type': 'orbitallaser:override', 'parts': part}}}
    json.dump(d, open(f'{R}/items/{N}.json', 'w'), indent='\t'); open(f'{R}/items/{N}.json', 'a').write('\n')

# ---- the flat icon (GUI, ground, frames): 16 x 16, drawn here pixel by pixel on the diagonal as the game's tools are;
# layer 1 is the lens, tinted with the laser's colour; layer 2 its glint ----
def icon():
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    g = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    og = MAT['orange']; st = MAT['steel']; dk = MAT['dark']
    for y in range(16):
        for x in range(16):
            u, v = x + y, x - y            # u: across the item, v: along it (the pommel low, the tips high)
            c = None
            if 14 <= u <= 16 and -13 <= v <= -6:                      # the grip, its pommel and collar
                if v <= -12: c = st[1] if u < 16 else st[2]
                elif v >= -7: c = st[0] if u == 14 else st[1] if u == 15 else st[2]
                else: c = og[0] if u == 14 else og[1] if u == 15 else og[2]
                if -11 <= v <= -8 and u == 15 and v % 2 == 1: c = og[2]
            elif 12 <= u <= 18 and -5 <= v <= -3:                     # the block, orange at its ends
                c = og[1] if u <= 13 else dk[1] if u <= 16 else og[2]
                if u == 12: c = og[0]
                if v == -3 and 14 <= u <= 16: c = st[1]               # the seat
            elif u in (12, 13, 17, 18) and -2 <= v <= 11:             # the rails, an orange cap on each tip
                c = {12: st[1], 13: st[0], 17: st[1], 18: st[2]}[u]
                if v >= 10: c = og[0] if u < 15 else og[1]
            if c: im.putpixel((x, y), c + (255,))
            # the lens between the tips
            if (u, v) in ((14, 10), (15, 11), (16, 10), (15, 9)): g.putpixel((x, y), (255, 255, 255, 255))
    # a dark edge round it, as the game's own tools have (not inside the gap between the rails)
    edge = {}
    for y in range(16):
        for x in range(16):
            if im.getpixel((x, y))[3] or (14 <= x + y <= 16 and -2 <= x - y <= 12): continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if 0 <= x + dx < 16 and 0 <= y + dy < 16 and im.getpixel((x + dx, y + dy))[3]:
                    edge[(x, y)] = (24, 26, 34)
    for (x, y), c in edge.items(): im.putpixel((x, y), c + (255,))
    im.save(f'{R}/textures/item/{N}_fork_icon.png')
    g.save(f'{R}/textures/item/{N}_fork_icon_arc.png')
    w = Image.new('RGBA', (16, 16), (0, 0, 0, 0)); w.putpixel((12, 2), (255, 255, 255, 255))   # the lens's glint, untinted
    w.save(f'{R}/textures/item/{N}_fork_icon_hot.png')
    json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': f'orbitallaser:item/{N}_fork_icon', 'layer1': f'orbitallaser:item/{N}_fork_icon_arc',
                                                                   'layer2': f'orbitallaser:item/{N}_fork_icon_hot'}},
              open(f'{R}/models/item/{N}.json', 'w'), indent='\t'); open(f'{R}/models/item/{N}.json', 'a').write('\n')

if __name__ == '__main__':
    P = build(); item_json(P); icon()
    print('ok', len(P), 'parts,', sum(len(v) for v in P.values()), 'boxes')
