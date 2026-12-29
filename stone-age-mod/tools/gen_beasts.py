"""Shapes, fur, icons, sounds and data of the wild animals and the backpack, for both editions.
Run: python tools/gen_beasts.py     (needs Pillow; with --sounds also numpy and ffmpeg)
Shapes use Java's model space: y points down, the ground is y=24, and -z is ahead."""
import json, math, random, subprocess, sys, tempfile, wave
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
ASSETS, DATA = ROOT/'java/src/main/resources/assets/living_seasons', ROOT/'java/src/main/resources/data'
BP, RP = ROOT/'bedrock/behavior', ROOT/'bedrock/resource'

# ---------------------------------------------------------------- shapes
# name, parent, pivot, rotation, [(texture part, x, y, z, w, h, d)]
def legs(top, w, x, front, back, thigh=None):
    h, out = 24 - top, []
    for side, s in (('right', -1), ('left', 1)):
        boxes = [('leg', -w/2, 0, -w/2, w, h, w)]
        out.append((f'{side}_front_leg', None, (x*s, top, front), (0, 0, 0), boxes))
        t = thigh or (w + 1, 6, w + 2)
        out.append((f'{side}_hind_leg', None, (x*s, top, back), (0, 0, 0), boxes + [('thigh', -t[0]/2, -t[1]/2 - 1, -t[2]/2, *t)]))
    return out

def ears(x, y, z, w, h, d=1, tilt=0.15):
    return [(f'{n}_ear', 'head', (x*s, y, z), (0, 0, tilt*s), [('ear', -w/2, -h, -d/2, w, h, d)]) for n, s in (('right', -1), ('left', 1))]

MODELS = {
    'dire_wolf': (128, 64, [
        ('body', None, (0, 6, 0), (0, 0, 0), [('body', -4, 0, -4, 8, 8, 13)]),
        ('mane', 'body', (0, 3.5, -5), (0, 0, 0), [('mane', -5, -5, -4, 10, 10, 8)]),
        ('tail', 'body', (0, 1, 9), (0.75, 0, 0), [('tail', -1.5, 0, -1.5, 3, 10, 3)]),
        ('head', None, (0, 7, -9), (0, 0, 0), [('head', -3.5, -4, -5, 7, 7, 6), ('snout', -1.5, 0, -10, 3, 3, 5)]),
        # Only seen on a tame one.
        ('collar', 'head', (0, 0, 0), (0, 0, 0), [('collar', -4, -4.5, -2, 8, 8, 2)]),
    ] + ears(2.2, -3.5, -1, 2, 3) + legs(14, 3, 2.4, -5, 7)),
    'sabertooth': (128, 64, [
        ('body', None, (0, 5.5, 0), (0, 0, 0), [('body', -4.5, 0, -2, 9, 9, 12)]),
        ('shoulders', 'body', (0, 4.5, -5), (0, 0, 0), [('mane', -5.5, -5.5, -4, 11, 11, 8)]),
        ('tail', 'body', (0, 2, 10), (0.6, 0, 0), [('tail', -1, 0, -1, 2, 5, 2)]),
        ('head', None, (0, 6.5, -8.5), (0, 0, 0), [('head', -4, -4, -6, 8, 7, 7), ('snout', -2.5, -1, -9, 5, 3, 3)]),
        ('fangs', 'head', (0, 2, -8), (0, 0, 0), [('fang', -2.3, 0, -0.5, 1, 5, 1), ('fang', 1.3, 0, -0.5, 1, 5, 1)]),
        # Only seen when it wears one.
        ('saddle', 'body', (0, 0, 0), (0, 0, 0), [('saddle', -5, -1, 0, 10, 7, 9), ('roll', -4, -2.5, 7, 8, 2, 2)]),
    ] + ears(3, -3.5, -2, 2, 2) + legs(14.5, 4, 3, -5, 7.5)),
    'cave_bear': (128, 128, [
        ('body', None, (0, 1, 0), (0, 0, 0), [('body', -7, 0, -8, 14, 13, 20)]),
        ('tail', 'body', (0, 4, 12), (0.3, 0, 0), [('tail', -1.5, 0, 0, 3, 3, 2)]),
        ('head', None, (0, 6, -9), (0, 0, 0), [('head', -4.5, -4, -7, 9, 9, 8), ('snout', -2.5, 0, -11, 5, 4, 4)]),
    ] + ears(3.4, -3.5, -3, 3, 3, 1, 0.1) + legs(13, 5, 4.2, -5.5, 8.5, (6, 8, 7))),
    'night_stalker': (128, 64, [
        ('body', None, (0, 5, 0), (0, 0, 0), [('body', -3, 0, -7, 6, 6, 16)]),
        ('tail', 'body', (0, 1, 9), (1.15, 0, 0), [('tail', -1, 0, -1, 2, 13, 2)]),
        ('head', None, (0, 5, -7), (0, 0, 0), [('head', -3, -3, -7, 6, 5, 7), ('snout', -2, -1, -10, 4, 3, 3)]),
    ] + ears(2, -2.5, -1, 1, 5, 1, 0.35) + legs(10, 2, 2.2, -5.5, 7, (3, 7, 4))),
    # Its back slopes down to the tail.
    'hyena': (128, 64, [
        ('body', None, (0, 6.5, 0), (-0.16, 0, 0), [('body', -3.5, 0, -7, 7, 8, 14)]),
        ('mane', 'body', (0, 0, -3), (0, 0, 0), [('mane', -1, -2, -5, 2, 3, 10)]),
        ('tail', 'body', (0, 1, 7), (0.6, 0, 0), [('tail', -1, 0, -1, 2, 7, 2)]),
        ('head', None, (0, 5.5, -8), (0, 0, 0), [('head', -3.5, -4, -5, 7, 7, 6), ('snout', -2, -1, -9, 4, 4, 4)]),
    ] + ears(2.6, -3.5, -1, 3, 3) + legs(14, 3, 2.2, -4.5, 5.5, (4, 6, 5))),
    'mammoth': (128, 256, [
        ('body', None, (0, -9, 0), (0, 0, 0), [('body', -9, 0, -11, 18, 17, 24)]),
        ('shoulders', 'body', (0, 0, -5), (0, 0, 0), [('mane', -6, -4, -6, 12, 5, 11)]),
        ('skirt', 'body', (0, 17, 0), (0, 0, 0), [('skirt', -9.5, 0, -11.5, 19, 4, 25)]),
        ('tail', 'body', (0, 3, 13), (0.25, 0, 0), [('tail', -1, 0, -1, 2, 10, 2)]),
        # Only seen when it wears them.
        ('saddle', 'body', (0, 0, 0), (0, 0, 0), [('saddle', -10, -1, 1, 20, 12, 11), ('roll', -7, -3, 9, 14, 3, 3)]),
        ('chests', 'body', (0, 0, 0), (0, 0, 0), [('chest', -14, 6, 2, 4, 8, 9), ('chest', 10, 6, 2, 4, 8, 9)]),
        ('head', None, (0, -6, -11), (0, 0, 0), [('head', -6, -8, -9, 12, 14, 10), ('mane', -4, -11, -7, 8, 4, 7)]),
        ('trunk', 'head', (0, 3, -8), (-0.12, 0, 0), [('trunk', -2, 0, -3, 4, 10, 4)]),
        ('trunk_tip', 'trunk', (0, 9.5, -1), (0.3, 0, 0), [('trunk', -1.5, 0, -1.5, 3, 9, 3)]),
        *(t for n, x in (('right', -1), ('left', 1)) for t in (
            (f'{n}_tusk', 'head', (4*x, 4, -8), (-0.55, 0, -0.25*x), [('fang', -1, 0, -1, 2, 8, 2)]),
            (f'{n}_tusk_bend', f'{n}_tusk', (0, 7.5, 0), (-0.75, 0, 0.2*x), [('fang', -1, 0, -1, 2, 7, 2)]),
            (f'{n}_tusk_tip', f'{n}_tusk_bend', (0, 6.5, 0), (-0.65, 0, 0.3*x), [('fang', -0.5, 0, -0.5, 1, 5, 1)]))),
    ] + ears(6.6, -1, -2, 1, 5, 4, -0.2) + legs(8, 7, 5, -6.5, 8.5, (8, 8, 9))),
}
# The giants of the seasons: the animals people know, far bigger, each with something of its season grown into it.
def spikes(kind, *at): return [(f'{kind}{i}', on, piv, rot, [(kind, -w/2, -h, -w/2, w, h, w)]) for i, (on, piv, rot, w, h) in enumerate(at)]
def without(name, *gone): return [p for p in MODELS[name][2] if p[0] not in gone]
MODELS.update({
    'storm_wolf': (128, 128, without('dire_wolf', 'collar') + spikes('spark', ('mane', (0, -4.5, -2), (-0.5, 0, 0), 2, 6), ('mane', (0, -4.5, 2), (-0.7, 0, 0), 2, 5), ('mane', (-3.5, -4, 0), (-0.5, 0, -0.5), 1, 5), ('mane', (3.5, -4, 0), (-0.5, 0, 0.5), 1, 5),
        ('body', (0, 0.5, 4), (-0.8, 0, 0), 2, 4), ('body', (0, 0.5, 7), (-0.9, 0, 0), 1, 3), ('head', (0, -3.5, -1), (-0.6, 0, 0), 1, 3))),
    'ember_sabertooth': (128, 128, without('sabertooth', 'saddle') + spikes('flame', ('shoulders', (0, -5, -2), (-0.3, 0, 0), 2, 5), ('shoulders', (-3, -5, 1), (-0.5, 0, -0.35), 2, 4), ('shoulders', (3, -5, 1), (-0.5, 0, 0.35), 2, 4), ('shoulders', (0, -5, 3), (-0.7, 0, 0), 2, 4),
        ('body', (0, 0.5, 5), (-0.7, 0, 0), 2, 3), ('head', (0, -3.5, -2), (-0.4, 0, 0), 2, 3))),
    'elder_bear': (128, 128, without('cave_bear') + [('moss_back', 'body', (0, 0, 0), (0, 0, 0), [('moss', -7.5, -1, -6, 15, 4, 16)]), ('moss_head', 'head', (0, 0, 0), (0, 0, 0), [('moss', -3, -5, -5, 6, 2, 5)])]
        + spikes('horn', ('body', (0, 0, -5), (-0.4, 0, 0), 2, 6), ('body', (0, 0, 0), (-0.6, 0, 0), 2, 5), ('body', (0, 0, 5), (-0.8, 0, 0), 2, 4))),
    'frost_mammoth': (128, 256, without('mammoth', 'saddle', 'chests') + spikes('ice', ('shoulders', (0, -3.5, -2), (-0.3, 0, 0), 3, 9), ('shoulders', (-4, -3.5, 1), (-0.4, 0, -0.45), 2, 7), ('shoulders', (4, -3.5, 1), (-0.4, 0, 0.45), 2, 7),
        ('body', (0, 0.5, 4), (-0.6, 0, 0), 3, 6), ('body', (-5, 0.5, 7), (-0.7, 0, -0.4), 2, 5), ('body', (5, 0.5, 7), (-0.7, 0, 0.4), 2, 5), ('head', (0, -10.5, -4), (-0.25, 0, 0), 2, 5))),
})
# Few colors each, as the game paints its own: the fur from dark to light, the muzzle, the nose, the eye.
COLORS = {
    'dire_wolf': dict(fur=['#3a3a40', '#4b4a50', '#5d5b60', '#716e71', '#878382'], muzzle=['#8d8178', '#a5978a'], nose='#17161a', white='#ffffff', eye='#e0912a', foot='#35343a'),
    'sabertooth': dict(fur=['#8f5e2c', '#ab7538', '#c48c48', '#d6a35c', '#e4bb7a'], muzzle=['#e6cfa0', '#f1e0ba'], nose='#5e2f2a', white='#ffffff', eye='#3f8a3a', foot='#7a4e26', mark='#6e4520'),
    'hyena': dict(fur=['#5a4a35', '#8a7350', '#a48a61', '#b59b70', '#c6ae83'], muzzle=['#3d3229', '#4a3d31'], nose='#14100d', white='#ffffff', eye='#c9a227', foot='#3a2f25', mark='#35281a'),
    'mammoth': dict(fur=['#3f2616', '#54331e', '#694227', '#7b5031', '#8c5f3c'], muzzle=['#5d4433', '#6b5040'], nose='#2a1a10', white='#e9e1d4', eye='#15100c', foot='#33211a'),
    'cave_bear': dict(fur=['#38241a', '#472e20', '#563827', '#654430', '#745139'], muzzle=['#8f6a4a', '#a67d59'], nose='#17100d', white='#eae4dc', eye='#120d0b', foot='#2c1c14'),
    'night_stalker': dict(fur=['#08080c', '#0d0d13', '#13131b', '#191923', '#20202c'], muzzle=['#15151d', '#1b1b25'], nose='#050507', white='#ff4a30', eye='#ff4a30', foot='#060609'),
}
COLORS.update({
    'storm_wolf': dict(fur=['#1d2438', '#2a3450', '#394667', '#4b5a7e', '#637499'], muzzle=['#8f9dba', '#aab6cf'], nose='#10131d', white='#ffffff', eye='#7fe9ff', foot='#161c2c', grown=['#4fc4f0', '#8be6ff', '#d8f8ff']),
    'ember_sabertooth': dict(fur=['#4a1710', '#6e2413', '#943517', '#b84c1c', '#d56a28'], muzzle=['#e8b072', '#f3c98e'], nose='#2a0d0a', white='#fff3c9', eye='#ffd23a', foot='#2b100c', mark='#2f0f0b', grown=['#ff7a1c', '#ffae2e', '#ffe37a']),
    'elder_bear': dict(fur=['#211a14', '#2f251c', '#3f3226', '#504131', '#63523f'], muzzle=['#8a7a62', '#a39276'], nose='#0f0c09', white='#f5f0dd', eye='#e8a33a', foot='#17120e', grown=['#4f6b2a', '#66863a', '#7f9f4b']),
    'frost_mammoth': dict(fur=['#5d7389', '#7d95aa', '#9db3c5', '#bccdda', '#dbe6ee'], muzzle=['#8398ab', '#9aafc0'], nose='#3c4d5e', white='#ffffff', eye='#58d8ff', foot='#4a5f74', grown=['#79c7f2', '#a9e1fb', '#e2f7ff']),
})
# On a person: the body reaches from y=0 at the neck to 12, and the back is z=2.
WORN = (64, 32, [('pack', None, (0, 0, 0), (0, 0, 0), [('bag', -4, 1, 2.1, 8, 10, 4), ('pocket', -3, 6, 6.1, 6, 4, 1), ('roll', -5, -1.5, 2.6, 10, 3, 3), ('strap', -3.5, -0.1, -2.6, 1, 10, 5), ('strap', 2.5, -0.1, -2.6, 1, 10, 5)])])
# Where the neck of its owner is from the seat it rides on.
SEAT = (-6.4, 0, -1.6)
GLOWS = ('dire_wolf', 'sabertooth', 'night_stalker', 'hyena', 'storm_wolf', 'ember_sabertooth', 'elder_bear', 'frost_mammoth')

def size(b): return tuple(math.ceil(v) for v in b[4:7])
def pack(parts, tw, th):
    sizes = {(b[0], *size(b)) for p in parts for b in p[4]}
    uv, x, y, row = {}, 0, 0, 0
    for key in sorted(sizes, key=lambda k: (-(k[2] + k[3]), k)):
        w, h = 2*(key[1] + key[3]), key[2] + key[3]
        if x + w > tw: x, y, row = 0, y + row, 0
        assert x + w <= tw and y + h <= th, ('texture too small', key)
        uv[key] = (x, y); x += w; row = max(row, h)
    return uv
def faces(u, v, w, h, d):
    return dict(up=(u+d, v, w, d), down=(u+d+w, v, w, d), west=(u, v+d, d, h), north=(u+d, v+d, w, h), east=(u+d+w, v+d, d, h), south=(u+2*d+w, v+d, w, h))

rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))
def gear(part, face, fw, fh, put, rnd):
    """What people put on tame animals: hide and fur, sewn with fiber, and chests of wood."""
    hide, wood = ('#623220', '#8a4a26', '#a6572c', '#b5673a'), ('#6b4a26', '#8d6534', '#a67c43', '#b98f52')
    for j in range(fh):
        for i in range(fw):
            rim = i in (0, fw - 1) or j in (0, fh - 1)
            if part == 'collar': k = '#dfc38d' if face == 'north' and j == fh - 1 and abs(i - (fw - 1)/2) < 1 else hide[rnd.randrange(2)]
            elif part == 'roll': k = '#5a3018' if i in (3, fw - 4) and fw > 5 else ('#8f7a55', '#a8936a', '#bda97e', '#cfbd94')[rnd.randrange(1, 4)]
            elif part == 'chest': k = wood[0] if rim or face in ('west', 'east') and j == 3 else '#dfc38d' if face in ('west', 'east') and j in (3, 4) and i == fw//2 else wood[1 + rnd.randrange(3)]
            else:
                k = hide[1] if rim else hide[2 + (rnd.random() < .3)]
                if face != 'up' and j == fh - 2 and i % 2: k = '#cfbd94'
                if face == 'up' and i in (2, fw - 3) and j % 2: k = '#cfbd94'
            put(i, j, k)
def paint(name, uv, tw, th):
    """The fur in short streaks of a few flat colors, and where the eyes are."""
    c, rnd = COLORS[name], random.Random(name)
    fur, img, eyes = [rgb(h) for h in c['fur']], Image.new('RGBA', (tw, th)), []
    for (part, w, h, d), (u, v) in uv.items():
        for face, (fx, fy, fw, fh) in faces(u, v, w, h, d).items():
            put = lambda i, j, k: img.putpixel((fx + i, fy + j), (*(rgb(k) if isinstance(k, str) else k), 255))
            # Dark above, light below.
            shade = {'up': 1, 'down': 3, 'north': 2, 'south': 2}.get(face, 2) + (part in ('mane', 'ear') and -1)
            streaks = [[0]*fw for _ in range(fh)]
            for _ in range(max(1, fw*fh//5)):
                i, j, by, long = rnd.randrange(fw), rnd.randrange(fh), rnd.choice((-1, 1)), rnd.randint(1, 3)
                for n in range(long):
                    if j + n < fh: streaks[j + n][i] = by
            for j in range(fh):
                for i in range(fw):
                    k = shade + streaks[j][i]
                    if face not in ('up', 'down') and part in ('body', 'mane', 'head'): k += (j >= fh - 2) - (j == 0)
                    put(i, j, fur[max(0, min(4, k))])
            if part == 'leg':
                for i in range(fw):
                    for j in range(fh if face == 'down' else 0): put(i, j, c['foot'])
                    if face not in ('up', 'down'): put(i, fh - 1, c['foot'])
            elif part == 'fang':
                for i in range(fw):
                    for j in range(fh): put(i, j, '#f4ecd2' if j < fh - 2 or face in ('up', 'down') else '#d8c89c')
            elif part == 'tail' and face not in ('up', 'down'):
                for i in range(fw):
                    for j in range(fh - 2, fh): put(i, j, fur[0])
            elif part == 'ear' and face == 'north' and fw > 1 and name != 'night_stalker':
                put(fw//2, fh - 1, c['muzzle'][0])
            elif part == 'snout':
                for i in range(fw):
                    for j in range(fh):
                        put(i, j, c['muzzle'][(i + j + rnd.randrange(2)) % 2])
                if face == 'up':
                    for i in range(fw): put(i, fh - 1, c['nose'] if abs(i - (fw - 1)/2) <= 1 else c['muzzle'][1])
                if face == 'north':
                    for i in range(fw):
                        if abs(i - (fw - 1)/2) <= 1: put(i, 0, c['nose'])
            elif part == 'trunk':
                for i in range(fw):
                    for j in range(fh): put(i, j, c['foot'] if face == 'down' else fur[0] if j % 3 == 2 and face not in ('up', 'down') and rnd.random() < .7 else c['muzzle'][(i + j//3) % 2])
            elif part == 'skirt' and face != 'up':
                # Long hair, uneven at the ends.
                for i in range(fw):
                    ends = 0 if face == 'down' else fh - rnd.randrange(3)
                    for j in range(ends, fh): img.putpixel((fx + i, fy + j), (0, 0, 0, 0))
            elif part == 'head' and face == 'north' and name.endswith('mammoth'):
                for a, b in ((1, 2), (fw - 2, fw - 3)):
                    put(a, 6, c['white']); put(b, 6, c['eye']); put(a, 5, fur[0]); put(b, 5, fur[0])
                    if name in GLOWS: eyes.append((fx + b, fy + 6))
            elif part == 'head' and face == 'north':
                for i in range(1, fw - 1):
                    for j in range(fh - 3, fh): put(i, j, c['muzzle'][(i + j) % 2])
                # The white outside, the eye itself inside.
                for a, b in ((0, 1), (fw - 1, fw - 2)):
                    if fw > 7: a, b = (1, 2) if a == 0 else (fw - 2, fw - 3)
                    put(a, 2, c['white']); put(b, 2, c['eye'])
                    eyes += [(fx + a, fy + 2), (fx + b, fy + 2)] if name == 'night_stalker' else [(fx + b, fy + 2)]
            if part in ('collar', 'saddle', 'roll', 'chest'): gear(part, face, fw, fh, put, rnd)
            if part in ('spark', 'flame', 'ice', 'moss', 'horn'):
                # What has grown on a giant: brighter towards the tip, and all but moss and horn shines.
                kinds = ('#b9ab86', '#d6caa5', '#efe6c8') if part == 'horn' else c['grown']
                for i in range(fw):
                    for j in range(fh):
                        if part == 'moss' and face not in ('up', 'down') and j >= fh - 1 - rnd.randrange(2): img.putpixel((fx + i, fy + j), (0, 0, 0, 0)); continue
                        put(i, j, kinds[rnd.randrange(3)] if part == 'moss' else kinds[2 if face == 'up' else 0 if face == 'down' else max(0, min(2, 2 - 3*j//max(1, fh) + (rnd.random() < .2)))])
                        if part not in ('moss', 'horn'): eyes.append((fx + i, fy + j))
            if 'mark' in c and part in ('body', 'mane') and face in ('up', 'west', 'east'):
                for i in range(1, fw - 1, 3):
                    for j in range(1, fh - 3, 4):
                        put(i + (j//4) % 2, j, c['mark'])
                        if rnd.random() < 0.6 and j + 1 < fh: put(i + (j//4) % 2, j + 1, c['mark'])
    return img, eyes

def paint_pack():
    """Hides sewn together, a flap with a bone toggle, and a rolled-up fur on top."""
    tw, th, parts = WORN; uv, rnd, img = pack(parts, tw, th), random.Random(4), Image.new('RGBA', (tw, th))
    hide, fur, strap = [rgb(h) for h in ('#623220', '#8a4a26', '#a6572c', '#b5673a')], [rgb(h) for h in ('#8f7a55', '#a8936a', '#bda97e', '#cfbd94')], [rgb(h) for h in ('#4a2614', '#5a3018')]
    for (part, w, h, d), (u, v) in uv.items():
        for face, (fx, fy, fw, fh) in faces(u, v, w, h, d).items():
            for j in range(fh):
                for i in range(fw):
                    if part == 'strap': k = strap[rnd.randrange(2)]
                    elif part == 'roll':
                        k = fur[min(3, max(0, 2 - j + rnd.randrange(2)))] if face in ('north', 'south') else fur[rnd.randrange(1, 4)]
                        if face in ('east', 'west'): k = fur[0] if (i, j) == (1, 1) else fur[2]
                        elif i in (2, fw - 3): k = strap[0]
                    else:
                        edge = i in (0, fw - 1) or j == fh - 1
                        k = hide[1 if edge else 2 + (rnd.random() < .25)]
                        if part == 'bag' and face == 'south' and j == 4: k = hide[0]
                        if part == 'pocket' and face == 'south' and j == 0: k = hide[0]
                        if part == 'bag' and face == 'south' and j in (3, 4) and i in (3, 4): k = rgb('#dfc38d')
                        if face == 'down': k = hide[0]
                    img.putpixel((fx + i, fy + j), (*k, 255))
    return img

# ---------------------------------------------------------------- writing
def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(data if isinstance(data, str) else json.dumps(data, indent=2, ensure_ascii=False) + '\n', encoding='utf-8', newline='\n')
def merge(path, change):
    data = json.loads(path.read_text(encoding='utf-8')); change(data); write(path, data)
num = lambda v: int(v) if float(v).is_integer() else round(v, 3)
F = lambda v: f'{float(v)}F'
def picture(img, *paths):
    for p in paths: p.parent.mkdir(parents=True, exist_ok=True); img.save(p)

def java_shapes(models=None, owner='BeastShapes', by='gen_beasts'):
    out = ['package dev.livingseasons.client;', '', *(f'import net.minecraft.client.model.geom.{n};' for n in ('PartPose', 'builders.CubeListBuilder', 'builders.LayerDefinition', 'builders.MeshDefinition', 'builders.PartDefinition')), '',
           '/** Written by tools/{by}.py. Change the shapes there, not here. */'.format(by=by), f'final class {owner} {{', f'\tprivate {owner}() {{', '\t}']
    for name, (tw, th, parts) in models or [*MODELS.items(), ('backpack', WORN)]:
        uv, camel = pack(parts, tw, th), ''.join(w.title() if i else w for i, w in enumerate(name.split('_')))
        parents = {p[1] for p in parts if p[1]}
        out += ['', f'\tstatic LayerDefinition {camel}() {{', '\t\tMeshDefinition mesh = new MeshDefinition();', '\t\tPartDefinition root = mesh.getRoot();']
        for part, parent, piv, rot, boxes in parts:
            cubes = ''.join(f'.texOffs({uv[(b[0], *size(b))][0]}, {uv[(b[0], *size(b))][1]}).addBox({", ".join(F(v) for v in b[1:7])})' for b in boxes)
            pose = f'PartPose.offsetAndRotation({", ".join(F(v) for v in (*piv, *rot))})' if any(rot) else f'PartPose.offset({", ".join(map(F, piv))})'
            out.append(f'\t\t{f"PartDefinition {part} = " if part in parents else ""}{parent or "root"}.addOrReplaceChild("{part}", CubeListBuilder.create(){cubes}, {pose});')
        out += [f'\t\treturn LayerDefinition.create(mesh, {tw}, {th});', '\t}']
    write(ROOT/'java/src/main/java/dev/livingseasons/client/{owner}.java'.format(owner=owner), '\n'.join(out + ['}', '']))

def bedrock_shape(name):
    tw, th, parts = MODELS[name]; uv, at, bones = pack(parts, tw, th), {}, []
    for part, parent, piv, rot, boxes in parts:
        p = at[part] = tuple(a + b for a, b in zip(at.get(parent, (0, 0, 0)), piv))
        bone = {'name': part, 'pivot': [num(p[0]), num(24 - p[1]), num(p[2])]}
        if parent: bone['parent'] = parent
        if any(rot): bone['rotation'] = [num(math.degrees(a)) for a in rot]
        bone['cubes'] = [{'origin': [num(p[0] + b[1]), num(24 - (p[1] + b[2] + b[5])), num(p[2] + b[3])], 'size': [num(v) for v in b[4:7]], 'uv': list(uv[(b[0], *size(b))])} for b in boxes]
        bones.append(bone)
    write(RP/f'models/entity/ls_{name}.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': f'geometry.ls.{name}', 'texture_width': tw, 'texture_height': th,
        'visible_bounds_width': 7 if name == 'mammoth' else 5, 'visible_bounds_height': 5 if name == 'mammoth' else 4, 'visible_bounds_offset': [0, 1, 0]}, 'bones': bones}]})

# ---------------------------------------------------------------- icons
# Drawn like the game's own: light from the upper left, a darker edge at the lower right, no line all around.
FANG = """
................
................
..........gg....
........gchhg...
.......becchid..
......beecbad...
.....beecbad....
.....beebad.....
....beecbad.....
....beebad......
....becbad......
....becad.......
....bebad.......
.....bad........
.....dd.........
................"""
DAGGER = """
................
.............ed.
............cebd
...........cebad
..........cebad.
.........cebad..
........cebad...
.......cebad....
...gg.cebad.....
...hggebad......
....hggad.......
....xhgg........
...xyzhgg.......
..xyz..hh.......
..yz............
................"""
MEAT = """
................
................
.......aaaa.....
.....aabbcba....
....abcddccba...
...abcdeddcba...
...acdeeddcbf...
...acdedddcaf...
...abcdddcbaf...
...aabccbbaf....
....aabbaaf.....
...bcafff.......
.bcedd..........
.ceed...........
..cbd...........
................"""
PACK = """
................
......aaaa......
.....ab..da.....
....aaaaaaaa....
...abcccccbba...
..abceeccccbbd..
..abeecccccbbd..
..abccccccbbad..
..aabbghhgbaad..
..daaaahgaaadd..
..abbbbggbbbad..
..abceccccbbad..
..abccccccbbad..
..aabbbbbbaadd..
...dddddddddd...
................"""
BONE = dict(a='#cbbf98', b='#e6dcba', c='#f1ead0', d='#8a7c5a', e='#fffbea', g='#a5713f', h='#6d4522', i='#4a2d14', x='#896727', y='#684e1e', z='#493615')
TUSK = """
................
............eb..
............ecb.
............ecbd
............ecbd
...........eccbd
...........ecbd.
..........eccbd.
.........eccbad.
..gg....eccbad..
.ghhgeeeccbad...
.ghhhcccbbad....
.ighhcbbaad.....
..ighhaadd......
...iig..........
................"""
CLUB = """
................
..........bbb...
.........becbd..
........beeccad.
.......beecccad.
......beecccbad.
......beccccad..
.....gbecccbad..
.....hgcccbad...
.....hhgbbad....
.....xhhgad.....
....xyzhhg......
...xyz..........
..xyz...........
..yz............
................"""
BOLA = """
................
..abb...........
.abcdc..........
.bcdcc..........
.bccca....abb...
..caag...abcdc..
.....hg..bcdcc..
......hg.bccca..
.......hggcaa...
........hh......
........gh......
.......hg.......
......abb.......
.....abcdc......
.....bcdcc......
......caa......."""
EGGS = {'dire_wolf': """
................
..aa........aa..
..aba.dddd.aba..
..acbdeeeedbca..
..adeeffeeedda..
..aeeffeeeedda..
..deefeeeeeddb..
..deeeeeeeeddb..
..dewyeeeeywdb..
..deeemnnmeddb..
..ddemmoommddb..
..dddmnnnmdddb..
...ddddddddbb...
....bddddbbb....
.....bbbbbb.....
................""", 'sabertooth': """
................
................
...aa.bbbb.aa...
..abdceeeecdba..
..abeexeexeeda..
..aeeexeexeedb..
..deeeeeeeeedb..
..xewyeeeeywxb..
..deeennnneddb..
..xeennoonnexb..
..deetnnnntddb..
..ddetddddtdbb..
...ddtddddtbb...
....bbbbbbbb....
................
................""", 'cave_bear': """
................
.aaa.bbbbbb.aaa.
.adbbdeeeeddbda.
.abdeeffeeeddba.
..deefffeeeeda..
.bdeffeeeeeeddb.
.beeeeeeeeeeddb.
.beeyeeeeeeyddb.
.beeeemnnmeeddb.
.bdeemnoonmeddb.
.bddemnoonmdddb.
.bdddmmnnmddddb.
..bddddddddddb..
...bbdddddbbb...
.....bbbbbb.....
................""", 'night_stalker': """
...a........a...
...ab......ba...
...ab.bbbb.ba...
...abbdeeebba...
...bdeefeeedb...
..bdeeffeeeddb..
..bdefeeeeeddb..
..byyeeeeeyydb..
..beyyeeeyyedb..
..bdeeeeeeeddb..
..bdeeemmeeddb..
..bddeemmedddb..
...bddddddddb...
....bbdddbbb....
.....bbbbbb.....
................""", 'hyena': """
................
..aaa......aaa..
..acba....abca..
..abbbddddbbba..
...addeeeedda...
...deeeffeeed...
..deexeeeexeed..
..deeeeeeeeeed..
..dewyeeeeywed..
..deeemmmmeedd..
..dxeemnnmeexd..
..ddemnoonmedd..
...ddmmoommdd...
....bdmmmmdb....
.....bbbbbb.....
................""", 'mammoth': """
.....bbbbbb.....
....bdeeeedb....
...bdeeffeedb...
...deeffffeed...
..adeeffffeeda..
.abdeeeeeeeedba.
.abdwyeeeeywdba.
.abdeeddddeedba.
..adeeeddeeeda..
...tdedeededt...
..tt.bdeedb.tt..
..tt.bdeedb.tt..
..ttt.deed.ttt..
...tt.bdeb.tt...
......bddb......
................"""}
EGGS.update({'storm_wolf': EGGS['dire_wolf'], 'ember_sabertooth': EGGS['sabertooth'], 'elder_bear': EGGS['cave_bear'], 'frost_mammoth': EGGS['mammoth']})
def egg(n):
    c = COLORS[n]; f, m = c['fur'], c['muzzle']
    edge = {'night_stalker': '#000003'}.get(n, f[0])
    return icon(EGGS[n], dict(a=edge, b=edge if n == 'night_stalker' else f[1], c=m[0], d=f[1] if n == 'night_stalker' else f[2], e=f[3], f=f[4], m=m[0], n=m[1], o=c['nose'], w=c['white'], y=c['eye'], x=c.get('mark', f[0]), t='#fffbea'))
def icon(rows, colors):
    img = Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows.strip('\n').split('\n')):
        for x, ch in enumerate(row):
            if ch != '.': img.putpixel((x, y), (*rgb(colors[ch]), 255))
    return img
# ---------------------------------------------------------------- clothes of fur
HOOD, COAT, TROUSERS, BOOTS, PELT, WOOL = """
................
.....kkkkkk.....
...kkccddcckk...
..kccdeeeedcck..
..kcdeeffeedck..
.kcdwwwwwwwwdck.
.kcwwkkkkkkwwck.
.kcwkkkkkkkkwck.
.kcwk......kwck.
.kcwk......kwck.
.kcwwk....kwwck.
.kbcwk....kwcbk.
.kbbck....kcbbk.
..kkk......kkk..
................
................""", """
................
..kkkk....kkkk..
.kccwwk..kwwcck.
kcddwwwkkwwwddck
kcdeewwwwwweedck
kcdeedwwwwdeedck
kccdkedwwdekdcck
kbckkedgwdekkcbk
kwwkkddwwddkkwwk
.kk.kcdwwdck.kk.
....khhhhhhk....
....kddgwddk....
....kcdwwdck....
....kccwwcck....
....kwwwwwwk....
.....kkkkkk.....""", """
................
...kkkkkkkkkk...
..khhhhgghhhhk..
..kddddeedddck..
..kddeeddeedck..
..kcdeekkeedck..
..kcdedkkdedck..
..kcddk..kddck..
..kcddk..kddck..
..kccdk..kdcck..
..kccdk..kdcck..
..kbcck..kccbk..
..kbbck..kcbbk..
..kwwwk..kwwwk..
...kkk....kkk...
................""", """
................
................
...kkk....kkk...
..kwwwk..kwwwk..
..kwwwk..kwwwk..
..kcddk..kddck..
..khhhk..khhhk..
..kcddk..kddck..
..kcdek..kedck..
.kccddk..kddcck.
kccdddk..kdddcck
kbccddk..kddccbk
kbbbbbk..kbbbbbk
.kkkkk....kkkkk.
................
................""", """
................
...kk......kk...
..kcck.kk.kcck..
..kcddkcckddck..
...kcdeddedck...
...kcdeffedck...
...kddeffeddk...
...kcdeffedck...
...kddeffeddk...
...kcdeeeedck...
..kcddeeeeddck..
.kcddkddddkddck.
.kcck.kddk.kcck.
..kk..kcck..kk..
.......kk.......
................""", """
................
................
......kkkk......
....kkeddekk....
...kdeccdeedk...
..kdecddeccedk..
..kecdeedcdeck..
.kdcdeccedcddbk.
.kedcecdecdecdk.
.kdedccddcedcbk.
.kcdeeddeedcdbk.
..kbcddeeddcbk..
...kbbccdcbbk...
....kkkbbkkk....
.......kk.......
................"""
SHAPES = {'helmet': HOOD, 'chestplate': COAT, 'leggings': TROUSERS, 'boots': BOOTS}
# What of, what it is called, its colors from dark to light, the trim around its edges (dark, light), what it is made of and how hard,
# how much cold one piece keeps out, how long it lasts, what it is worth as armor.
FURS = {
    'wolf_fur': dict(name='Wolf Fur', of='wolf_pelt', fur=('#33343a', '#474951', '#5d6069', '#757984', '#90949e'), trim=('#b9b4a8', '#ddd8cc'), belt=('#623220', '#8a4a26'), lasts=8, armor=(1, 4, 3, 1), from_=('dire_wolf', 1, 1)),
    'bear_fur': dict(name='Bear Fur', of='bear_pelt', fur=('#2e1b10', '#432818', '#5a3721', '#70472b', '#875a38'), trim=('#b08a5c', '#cfab7a'), belt=('#421e01', '#6b3a22'), lasts=15, armor=(2, 6, 5, 2), from_=('cave_bear', 1, 2)),
    'mammoth_wool': dict(name='Mammoth Wool', of='mammoth_wool', fur=('#4a2412', '#6b361a', '#8a4a24', '#a65f30', '#c07a44'), trim=('#dfd2b4', '#f6eedb'), belt=('#3b2415', '#5c3a20'), lasts=20, armor=(3, 7, 6, 3), from_=('mammoth', 3, 5))}
PIECES = {'helmet': ('Hood', ['PHP', 'H H'], 11), 'chestplate': ('Coat', ['P P', 'PHP', 'HHH'], 16), 'leggings': ('Trousers', ['PHP', 'H H', 'P P'], 15), 'boots': ('Boots', ['P P', 'H H'], 13)}
def fur_icon(shape, f):
    c = f['fur']; return icon(shape, dict(k=c[0], b=c[1], c=c[1], d=c[2], e=c[3], f=c[4], w=f['trim'][1], h=f['belt'][0], g='#dfc38d'))
def paint_fur(f, legs):
    """Worn: shaggy, with a light trim around the face, down the front and at the ends of the sleeves. Laid out like all armor."""
    img, rnd = Image.new('RGBA', (64, 32)), random.Random(7)
    fur, trim, belt = [rgb(h) for h in f['fur']], [rgb(h) for h in f['trim']], [rgb(h) for h in f['belt']]
    for part, (u, v, w, h, d) in {'head': (0, 0, 8, 8, 8), 'body': (16, 16, 8, 12, 4), 'arm': (40, 16, 4, 12, 4), 'leg': (0, 16, 4, 12, 4)}.items():
        if legs and part in ('head', 'arm'): continue
        for face, (fx, fy, fw, fh) in faces(u, v, w, h, d).items():
            side = face not in ('up', 'down')
            for i in range(fw):
                long = rnd.randrange(3)
                for j in range(fh):
                    # Tufts: each strand is lighter at its tip.
                    k = fur[1 + (j + long) % 3 + (rnd.random() < .22)] if side else fur[1 + rnd.randrange(3)]
                    if part == 'head':
                        if face == 'down': continue
                        if face == 'north':
                            if 0 < i < 7 and j > 2: continue
                            if j == 2 or j > 2: k = trim[(i + j) % 2]
                        elif face in ('west', 'east') and i == (7 if face == 'west' else 0) and j > 1: k = trim[j % 2]
                        elif side and j == 7: k = trim[(i + long) % 2]
                    elif part == 'body':
                        if legs:
                            if not side or j < 7: continue
                            if j in (8, 9): k = belt[j - 8]
                            if j in (8, 9) and face == 'north' and i in (3, 4): k = rgb('#dfc38d')
                        else:
                            if face == 'north' and i in (3, 4): k = trim[(j + i) % 2]
                            if face == 'north' and i == 2 and j in (3, 6, 10): k = rgb('#dfc38d')
                            if side and j == 8: k = belt[i % 2]
                            if side and j == 11 or j == 0 and side: k = trim[(i + long) % 2]
                    elif part == 'arm':
                        if face == 'down': continue
                        if side and j >= 10: k = trim[(i + j) % 2]
                        if side and j == 9: k = fur[0]
                    elif legs:
                        if face == 'down' or side and j > 9: continue
                    else:
                        if face == 'up' or side and j < 6: continue
                        if side and j in (6, 7): k = trim[(i + j) % 2]
                        if side and j == 9: k = belt[i % 2]
                        if side and j == 11 or not side: k = fur[0]
                    img.putpixel((fx + i, fy + j), (*k, 255))
    return img
CLOTHES = [f'{n}_{p}' for n in FURS for p in PIECES]
HORN = """
................
...........oo...
..........oceo..
.........ocedo..
........ocedao..
.......obceda...
......obcdda....
.o...obccda.....
oxo.obccda......
oxxobbcda.......
.oxxbcda........
..oxxda.........
...oxo..........
....o...........
................
................"""
COZY = """
................
.......f........
......fg........
.....ffgf.......
.....fgyf.f.....
....ffyygff.....
....fgyywgf.....
....fgywwyf.....
....ffyywgf.....
.....ffygf......
...lLLlLLlLL....
..LlllLlllLlL...
...dLdddLddd....
................
................
................"""
ICONS = {
    'hunting_horn': icon(HORN, dict(a='#8a7c5a', b='#a89a72', c='#e6dcba', d='#cbbf98', e='#fffbea', o='#684e1e', x='#4a2d14')),
    'bola': icon(BOLA, dict(a='#5c5c5c', b='#7a7a7a', c='#8f8f8f', d='#b0b0b0', g='#cfbd94', h='#8f7a55')),
    'fang': icon(FANG, {**BONE, 'g': '#b3a273', 'h': '#d8c99c', 'i': '#a08f62'}), 'fang_dagger': icon(DAGGER, BONE),
    'tusk': icon(TUSK, {**BONE, 'g': '#b3a273', 'h': '#d8c99c', 'i': '#a08f62'}), 'tusk_club': icon(CLUB, BONE),
    'game_meat': icon(MEAT, dict(a='#6e1420', b='#9c2430', c='#b93640', d='#cf5358', e='#e58d88', f='#430810')),
    'cooked_game_meat': icon(MEAT, dict(a='#4a2616', b='#6b3a22', c='#85502f', d='#9c6640', e='#b98458', f='#2e150a')),
    'backpack': icon(PACK, dict(a='#623220', b='#8a4a26', c='#a6572c', d='#421e01', e='#cd7b46', g='#b79963', h='#dfc38d')),
    **{n + '_spawn_egg': egg(n) for n in EGGS},
    **{f['of']: fur_icon(WOOL if n == 'mammoth_wool' else PELT, f) for n, f in FURS.items()},
    **{f'{n}_{p}': fur_icon(SHAPES[p], f) for n, f in FURS.items() for p in PIECES},
}
# The bone in the meat.
for _n in ('game_meat', 'cooked_game_meat'):
    for _x, _y, _k in ((3, 11, 'b'), (4, 11, 'e'), (1, 12, 'b'), (2, 12, 'e'), (3, 12, 'e'), (4, 12, 'a'), (5, 12, 'd'), (1, 13, 'e'), (2, 13, 'e'), (3, 13, 'a'), (4, 13, 'd'), (2, 14, 'b'), (3, 14, 'a'), (4, 14, 'd')): ICONS[_n].putpixel((_x, _y), (*rgb(BONE[_k]), 255))

SOUNDS = ('howl', 'roar', 'whisper', 'laugh', 'trumpet')
NAMES = {'dire_wolf': 'Dire Wolf', 'sabertooth': 'Sabertooth', 'cave_bear': 'Cave Bear', 'night_stalker': 'Night Stalker', 'hyena': 'Cave Hyena', 'mammoth': 'Woolly Mammoth'}
# In the order of the seasons.
GIANTS = {'storm_wolf': 'Storm Wolf', 'ember_sabertooth': 'Ember Sabertooth', 'elder_bear': 'Elder Bear', 'frost_mammoth': 'Frost Mammoth'}
NAMES.update(GIANTS)
ITEMS = {'bola': 'Bola', 'hunting_horn': 'Hunting Horn', 'fang': 'Fang', 'fang_dagger': 'Fang Dagger', 'tusk': 'Tusk', 'tusk_club': 'Tusk Club', 'game_meat': 'Raw Game Meat', 'cooked_game_meat': 'Cooked Game Meat', 'backpack': 'Backpack',
    'wolf_pelt': 'Wolf Pelt', 'bear_pelt': 'Bear Pelt', 'mammoth_wool': 'Mammoth Wool', **{f'{n}_{p}': f"{f['name']} {PIECES[p][0]}" for n, f in FURS.items() for p in PIECES}}
# item: least, most
LOOT = {'dire_wolf': [('hide', 0, 1), ('game_meat', 1, 2), ('fang', 0, 1)], 'sabertooth': [('hide', 1, 1), ('game_meat', 1, 3), ('fang', 1, 2)],
        'cave_bear': [('hide', 1, 3), ('game_meat', 2, 4), ('fang', 0, 1)], 'night_stalker': [('minecraft:bone', 0, 2), ('fang', 1, 1)],
        'hyena': [('hide', 0, 1), ('game_meat', 1, 1), ('fang', 0, 1)], 'mammoth': [('hide', 3, 5), ('game_meat', 4, 7), ('tusk', 1, 2)]}
LOOT.update({'storm_wolf': [('storm_wolf_trophy', 1, 1), ('fang', 3, 5), ('wolf_pelt', 3, 5), ('game_meat', 4, 6)], 'ember_sabertooth': [('ember_sabertooth_trophy', 1, 1), ('fang', 5, 8), ('hide', 4, 6), ('game_meat', 4, 6)],
    'elder_bear': [('elder_bear_trophy', 1, 1), ('bear_pelt', 5, 8), ('fang', 2, 4), ('game_meat', 6, 9)], 'frost_mammoth': [('frost_mammoth_trophy', 1, 1), ('mammoth_wool', 8, 12), ('tusk', 3, 4), ('game_meat', 8, 12)]})
for _f in FURS.values(): LOOT[_f['from_'][0]].append((_f['of'], *_f['from_'][1:]))
# name: rows, {sign: (Java, Bedrock)}, what unlocks it
FIBER, HIDE, FG, STICK = (['living_seasons:plant_fiber', 'minecraft:string'], ('ls:plant_fiber', 'minecraft:string')), (['living_seasons:hide', 'minecraft:leather'], ('ls:hide', 'minecraft:leather')), ('living_seasons:fang', ('ls:fang',)), ('minecraft:stick', ('minecraft:stick',))
TK = ('living_seasons:tusk', ('ls:tusk',))
STONE = ('#minecraft:stone_tool_materials', ('minecraft:cobblestone', 'minecraft:cobbled_deepslate'))
# What comes out, where that is not one of the name.
GIVES = {'bola': ('living_seasons:bola', 'ls:bola', 2), 'hide_saddle': ('minecraft:saddle', 'minecraft:saddle', 1)}
RECIPES = {'hunting_horn': (['  G', ' HG', 'F  '], {'G': FG, 'H': HIDE, 'F': FIBER}, 'fang'), 'bola': (['S S', 'FFF', ' S '], {'S': STONE, 'F': FIBER}, 'plant_fiber'), 'hide_saddle': (['HHH', 'F F'], {'F': FIBER, 'H': HIDE}, 'hide'),
    'backpack': (['FHF', 'H H', 'HHH'], {'F': FIBER, 'H': HIDE}, 'hide'), 'fang_dagger': (['G', 'F', '/'], {'G': FG, 'F': FIBER, '/': STICK}, 'fang'), 'tusk_club': (['T', 'F', '/'], {'T': TK, 'F': FIBER, '/': STICK}, 'tusk')}

RECIPES.update({f'{n}_{p}': (PIECES[p][1], {'P': (f"living_seasons:{f['of']}", (f"ls:{f['of']}",)), 'H': HIDE}, f['of']) for n, f in FURS.items() for p in PIECES})

RAW = (['living_seasons:game_meat', 'deermod:venison', *(f'minecraft:{m}' for m in ('beef', 'porkchop', 'mutton', 'chicken', 'rabbit'))], ['ls:game_meat', 'deermod:venison', *(f'minecraft:{m}' for m in ('beef', 'porkchop', 'mutton', 'chicken', 'rabbit'))])
GREENS = (['minecraft:wheat', 'minecraft:sweet_berries', 'minecraft:apple', 'minecraft:carrot'], ['minecraft:wheat', 'minecraft:sweet_berries', 'minecraft:apple', 'minecraft:carrot'])
# {n}: its name, or numbers.
WORDS = {'trust': 'Trust %s of %s', 'done': '%s is yours now', 'young': '%s is yours now. Feed it and it grows faster', 'full': 'Not hungry yet. Wait a little', 'pack': 'Not while its pack is near', 'tangle': 'It will not let you near. Tangle it with a bola first',
    'calf': 'Too old to be tamed. Only a calf gets used to people', 'herd': 'The herd saw you! Lure the calf away from it first', 'angry': 'It is too upset to eat', 'lost': 'You hurt it. It does not trust you any more',
    'stays': '%s guards this place', 'follows': '%s follows you', 'threw': 'It threw you off! Try again', 'broken': '%s lets you ride it now'}

def java_data():
    for n in ICONS:
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
        write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/handheld' if n in ('fang_dagger', 'tusk_club') else 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}})
    ls = DATA/'living_seasons'
    for name, drops in LOOT.items():
        pools = []
        for item, least, most in drops:
            item = item if ':' in item else 'living_seasons:' + item
            f = [{'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': least, 'max': most}}]
            if item.endswith('game_meat'): f.append({'function': 'minecraft:furnace_smelt', 'conditions': [{'condition': 'minecraft:entity_properties', 'entity': 'this', 'predicate': {'flags': {'is_on_fire': True}}}]})
            if not item.endswith('_trophy'): f.append({'function': 'minecraft:enchanted_count_increase', 'enchantment': 'minecraft:looting', 'count': {'type': 'minecraft:uniform', 'min': 0, 'max': 1}})
            pools.append({'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': item, 'functions': f}]})
        write(ls/f'loot_table/entities/{name}.json', {'type': 'minecraft:entity', 'pools': pools, 'random_sequence': f'living_seasons:entities/{name}'})
    def unlock(recipe, item, folder=''):
        write(ls/f'advancement/recipes/{folder}{recipe}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': item}]}, 'trigger': 'minecraft:inventory_changed'},
            'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{recipe}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{recipe}']}})
    for name, (rows, key, by) in RECIPES.items():
        write(ls/f'recipe/{name}.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'key': {k: v[0] for k, v in key.items()}, 'pattern': rows, 'result': {'count': GIVES[name][2], 'id': GIVES[name][0]} if name in GIVES else {'count': 1, 'id': f'living_seasons:{name}'}})
        unlock(name, [f'living_seasons:{by}', 'minecraft:leather'] if by == 'hide' else f'living_seasons:{by}')
    for kind, tail, time in (('smelting', '', 200), ('smoking', '_from_smoking', 100), ('campfire_cooking', '_from_campfire_cooking', 600)):
        write(ls/f'recipe/cooked_game_meat{tail}.json', {'type': f'minecraft:{kind}', 'category': 'food', 'cookingtime': time, 'experience': 0.35, 'ingredient': 'living_seasons:game_meat', 'result': {'id': 'living_seasons:cooked_game_meat'}})
        unlock('cooked_game_meat' + tail, 'living_seasons:game_meat')
    for n in ('fang', 'tusk'): write(ls/f'tags/item/repairs/{n}.json', {'values': [f'living_seasons:{n}']})
    write(ls/'tags/item/dire_wolf_food.json', {'values': RAW[0]}); write(ls/'tags/item/mammoth_food.json', {'values': GREENS[0]})
    def add(*new):
        def change(d): d['values'] += [v for v in new if v not in d['values']]
        return change
    merge(DATA/'minecraft/tags/item/meat.json', add('living_seasons:game_meat', 'living_seasons:cooked_game_meat'))
    merge(DATA/'minecraft/tags/item/swords.json', add('living_seasons:fang_dagger', 'living_seasons:tusk_club'))
    for tag, piece in (('head_armor', 'helmet'), ('chest_armor', 'chestplate'), ('leg_armor', 'leggings'), ('foot_armor', 'boots')): merge(DATA/f'minecraft/tags/item/{tag}.json', add(*(f'living_seasons:{n}_{piece}' for n in FURS)))
    merge(DATA/'minecraft/tags/item/freeze_immune_wearables.json', add(*(f'living_seasons:{c}' for c in CLOTHES)))
    for n, f in FURS.items():
        write(ls/f"tags/item/repairs/{n}.json", {'values': [f"living_seasons:{f['of']}"]})
        write(ASSETS/f'equipment/{n}.json', {'layers': {k: [{'texture': f'living_seasons:{n}'}] for k in ('humanoid', 'humanoid_leggings')}})
    def words(d):
        d.update({f'entity.living_seasons.{n}': t for n, t in NAMES.items()}); d.update({f'item.living_seasons.{n}_spawn_egg': t + ' Spawn Egg' for n, t in NAMES.items()}); d.update({f'item.living_seasons.{n}': t for n, t in ITEMS.items()})
        d.update({f'living_seasons.tame.{k}': v for k, v in WORDS.items()}); d.update({'effect.living_seasons.tangled': 'Tangled', 'entity.living_seasons.bola': 'Bola'})
        d.update({'key.living_seasons.backpack': 'Put on / take off backpack', 'living_seasons.settings.predators': 'Dangerous animals',
            'living_seasons.settings.predators.tip': 'Dire wolves, sabertooths, cave bears and hyenas hunt in the wild, and mammoths roam the snow. Wolves and hyenas keep away from a campfire and from a torch in your hand. The others do not.',
            'living_seasons.settings.nights': 'Dangerous nights', 'living_seasons.settings.nights.tip': 'More animals hunt after dark and notice you from farther away, and night stalkers come out. A stalker never steps into the light.',
            'subtitles.living_seasons.howl': 'Dire wolf howls', 'subtitles.living_seasons.roar': 'Sabertooth roars', 'subtitles.living_seasons.whisper': 'Night stalker whispers', 'subtitles.living_seasons.laugh': 'Hyena laughs', 'subtitles.living_seasons.trumpet': 'Mammoth trumpets'})
    merge(ASSETS/'lang/en_us.json', words)
    merge(ASSETS/'sounds.json', lambda d: d.update({f'beast.{s}': {'subtitle': f'subtitles.living_seasons.{s}', 'sounds': [f'living_seasons:beast_{s}']} for s in SOUNDS}))

def tangled():
    img = Image.new('RGBA', (18, 18)); img.paste(ICONS['bola'], (1, 1)); return img
def bedrock_data():
    def tex(d): d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in ICONS})
    merge(RP/'textures/item_texture.json', tex)
    def item(name, group, parts, category='items'):
        write(BP/f'items/wild/{name}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{name}', 'menu_category': {'category': category, **({'group': group} if group else {})}},
            'components': {'minecraft:icon': f'ls_{name}', 'minecraft:display_name': {'value': f'item.ls:{name}'}, **parts}}})
    for n in ('fang', 'tusk'): item(n, None, {'minecraft:max_stack_size': 64})
    for n, food, sat in (('game_meat', 3, 0.3), ('cooked_game_meat', 8, 0.8)):
        item(n, 'minecraft:itemGroup.name.' + ('rawFood' if food == 3 else 'cookedFood'), {'minecraft:max_stack_size': 64, 'minecraft:food': {'nutrition': food, 'saturation_modifier': sat, 'can_always_eat': False},
            'minecraft:use_modifiers': {'use_duration': 1.6, 'movement_modifier': 0.35}, 'minecraft:use_animation': 'eat', 'minecraft:tags': {'tags': ['minecraft:is_food', 'minecraft:is_meat']}}, 'nature')
    for n, of, lasts, hits in (('fang_dagger', 'fang', 160, 5), ('tusk_club', 'tusk', 240, 8)):
        item(n, None, {'minecraft:max_stack_size': 1, 'minecraft:hand_equipped': True, 'minecraft:tags': {'tags': ['minecraft:is_tool', 'minecraft:is_sword']}, 'minecraft:durability': {'max_durability': lasts},
            'minecraft:repairable': {'repair_items': [{'items': [f'ls:{of}'], 'repair_amount': 'query.max_durability * 0.25'}]}, 'minecraft:damage': {'value': hits}, 'minecraft:enchantable': {'slot': 'sword', 'value': 5}}, 'equipment')
    item('bola', None, {'minecraft:max_stack_size': 16, 'minecraft:throwable': {'do_swing_animation': True, 'launch_power_scale': 1, 'max_launch_power': 1}, 'minecraft:projectile': {'projectile_entity': 'ls:bola', 'minimum_critical_power': 2},
        'minecraft:cooldown': {'category': 'ls_bola', 'duration': 1.5}}, 'equipment')
    write(BP/'entities/wild/bola.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': 'ls:bola', 'is_spawnable': False, 'is_summonable': True}, 'components': {
        'minecraft:collision_box': {'width': .4, 'height': .4}, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False},
        # What it does when it hits is in scripts/taming.js.
        'minecraft:projectile': {'on_hit': {'stick_in_ground': {'shake_time': 0}}, 'power': 1.3, 'gravity': .04, 'inertia': .99, 'liquid_inertia': .6, 'uncertainty_base': 1, 'uncertainty_multiplier': 0, 'offset': [0, -.1, 0], 'anchor': 1, 'hit_sound': 'leashknot.place'},
        'minecraft:conditional_bandwidth_optimization': {}}}})
    write(RP/'entity/wild/bola.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:bola', 'materials': {'default': 'snowball'}, 'textures': {'default': 'textures/items/ls_bola'}, 'geometry': {'default': 'geometry.item_sprite'},
        'render_controllers': ['controller.render.item_sprite'], 'animations': {'flying': 'animation.actor.billboard'}, 'scripts': {'animate': ['flying']}}}})
    for n, f in FURS.items():
        item(f['of'], None, {'minecraft:max_stack_size': 64})
        for (p, (_, _, lasts)), worth, slot, kind, geo, layer in zip(PIECES.items(), f['armor'], ('head', 'chest', 'legs', 'feet'), ('head', 'torso', 'legs', 'feet'), ('helmet', 'chest', 'leg', 'boot'), (1, 1, 2, 1)):
            item(f'{n}_{p}', f'minecraft:itemGroup.name.{p}', {'minecraft:max_stack_size': 1, 'minecraft:wearable': {'slot': f'slot.armor.{slot}', 'protection': worth}, 'minecraft:durability': {'max_durability': lasts*f['lasts']},
                'minecraft:enchantable': {'slot': f'armor_{kind}', 'value': 12}, 'minecraft:repairable': {'repair_items': [{'items': [f"ls:{f['of']}"], 'repair_amount': 'q.max_durability * 0.25'}]}, 'minecraft:tags': {'tags': ['minecraft:is_armor', 'ls:warm_armor']}}, 'equipment')
            write(RP/f'attachables/ls_{n}_{p}.json', {'format_version': '1.8.0', 'minecraft:attachable': {'description': {'identifier': f'ls:{n}_{p}', 'materials': {'default': 'armor', 'enchanted': 'armor_enchanted'},
                'textures': {'default': f'textures/models/armor/ls_{n}_{layer}', 'enchanted': 'textures/misc/enchanted_actor_glint'}, 'geometry': {'default': f'geometry.humanoid.armor.{p}'}, 'scripts': {'parent_setup': f'variable.{geo}_layer_visible = 0.0;'}, 'render_controllers': ['controller.render.armor']}}})
    # What is in it is looked after by scripts/backpack.js.
    item('backpack', None, {'minecraft:max_stack_size': 1}, 'equipment')
    for name, drops in LOOT.items():
        pools = []
        for it, least, most in drops:
            it = it if ':' in it else 'ls:' + it
            f = [{'function': 'set_count', 'count': {'min': least, 'max': most}}]
            if it.endswith('game_meat'): f.append({'function': 'furnace_smelt', 'conditions': [{'condition': 'entity_properties', 'entity': 'this', 'properties': {'on_fire': True}}]})
            if not it.endswith('_trophy'): f.append({'function': 'looting_enchant', 'count': {'min': 0, 'max': 1}})
            pools.append({'rolls': 1, 'entries': [{'type': 'item', 'name': it, 'weight': 1, 'functions': f}]})
        write(BP/f'loot_tables/entities/ls_{name}.json', {'pools': pools})
    for name, (rows, key, by) in RECIPES.items():
        # Each kind of string and of leather needs its own recipe here.
        kinds = [{}]
        for k, v in key.items(): kinds = [{**d, k: {'item': o}} for d in kinds for o in v[1]]
        for i, d in enumerate(kinds):
            tail = f'_{i + 1}' if i else ''
            write(BP/f'recipes/wild/{name}{tail}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': f'ls:{name}{tail}'}, 'tags': ['crafting_table'],
                'unlock': [d[{'hide': 'H', 'fang': 'G', 'tusk': 'T', 'plant_fiber': 'F'}.get(by, 'P')]], 'pattern': rows, 'key': d, 'result': {'item': GIVES[name][1], 'count': GIVES[name][2]} if name in GIVES else {'item': f'ls:{name}', 'count': 1}}})
    write(BP/'recipes/wild/cooked_game_meat.json', {'format_version': '1.20.10', 'minecraft:recipe_furnace': {'description': {'identifier': 'ls:cooked_game_meat'}, 'unlock': [{'item': 'ls:game_meat'}],
        'tags': ['furnace', 'smoker', 'campfire', 'soul_campfire'], 'input': 'ls:game_meat', 'output': 'ls:cooked_game_meat'}})
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'item.ls:{n}': t for n, t in ITEMS.items()}, **{f'entity.ls:{n}.name': t for n, t in NAMES.items()}, **{f'item.spawn_egg.entity.ls:{n}.name': t + ' Spawn Egg' for n, t in NAMES.items()}, 'entity.ls:backpack_store.name': 'Backpack', 'entity.ls:bola.name': 'Bola'}
    # This file has Windows line ends.
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))
    bedrock_minds()
    for n in NAMES:
        write(RP/f'entity/wild/{n}.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': f'ls:{n}', 'materials': {'default': 'entity_emissive' if n in GLOWS and not n.endswith('mammoth') else 'entity_emissive_alpha' if n in GLOWS else 'entity_alphatest'},
            'textures': {'default': f'textures/entity/ls_{n}'}, 'geometry': {'default': f'geometry.ls.{n}'}, 'animations': {'walk': 'animation.ls.beast.walk', 'look': 'animation.common.look_at_target', 'crouch': 'animation.ls.beast.crouch', 'lie': 'animation.ls.beast.lie', **({'rear': 'animation.ls.giant.rear'} if n in GIANTS else {})},
            'scripts': {'animate': ['walk', 'look', {'crouch': "query.property('ls:stalking')"}] if n == 'sabertooth' else ['walk', 'look', {'lie': "query.property('ls:rests')"}] if n == 'dire_wolf' else ['walk', 'look', {'rear': "query.property('ls:rears')"}] if n in GIANTS else ['walk', 'look']},
            'render_controllers': [f'controller.render.ls.{n}' if n in ('dire_wolf', 'mammoth', 'sabertooth') else 'controller.render.ls.beast'], 'spawn_egg': {'texture': f'ls_{n}_spawn_egg', 'texture_index': 0}}}})
    swing = lambda ph: [f'math.cos(query.modified_distance_moved * 38.17 + {ph}) * 50 * query.modified_move_speed', 0, 0]
    write(RP/'animations/ls_beasts.animation.json', {'format_version': '1.8.0', 'animations': {
        'animation.ls.beast.walk': {'loop': True, 'bones': {'right_hind_leg': {'rotation': swing(0)}, 'left_hind_leg': {'rotation': swing(180)}, 'right_front_leg': {'rotation': swing(180)}, 'left_front_leg': {'rotation': swing(0)},
            'tail': {'rotation': ['math.sin(query.life_time * 90) * 6', 'math.sin(query.life_time * 130) * 10', 0]},
            'trunk': {'rotation': ['math.sin(query.life_time * 60) * 5', 0, 'math.sin(query.life_time * 45) * 4']}, 'trunk_tip': {'rotation': ['math.sin(query.life_time * 60 - 60) * 9', 0, 0]}}},
        # The game turns a rider along with what it rides, but only 85 degrees, and past 50 a fifth less. This adds what is missing.
        'animation.ls.backpack.worn': {'loop': True, 'bones': {'pack': {'rotation': [0, 'variable.missing', 0]}}},
        'animation.ls.beast.lie': {'loop': True, 'bones': {'body': {'position': [0, -7, 0]}, 'head': {'position': [0, -6, 0]}, **{f'{side}_{end}_leg': {'position': [0, -8, 0], 'rotation': [-83 if end == 'front' else -75, 0, 0]} for side in ('left', 'right') for end in ('front', 'hind')}}},
        'animation.ls.giant.rear': {'loop': True, 'bones': {'head': {'rotation': [-32, 0, 0]}, 'left_front_leg': {'rotation': [-50, 0, 0]}, 'right_front_leg': {'rotation': [-50, 0, 0]}}},
        'animation.ls.beast.crouch': {'loop': True, 'bones': {'body': {'position': [0, -2.5, 0]}, 'head': {'position': [0, -4, 0]}}}}})
    write(RP/'render_controllers/ls_beasts.render_controllers.json', {'format_version': '1.8.0', 'render_controllers': {f'controller.render.ls.{n}': {'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.default'],
        # What people put on them is only there when they wear it.
        **({'part_visibility': [{'*': True}, *({bone: f"query.property('ls:{when}')"} for bone, when in worn.items())]} if worn else {})} for n, worn in (('beast', {}), ('dire_wolf', {'collar': 'tame'}), ('sabertooth', {'saddle': 'saddled'}), ('mammoth', {'saddle': 'saddled', 'chests': 'packed'}))}})
    merge(RP/'sounds/sound_definitions.json', lambda d: d['sound_definitions'].update({f'ls.beast.{s}': {'category': 'hostile', 'max_distance': 64 if s == 'howl' else 48 if s == 'trumpet' else 24, 'sounds': [f'sounds/beasts/beast_{s}']} for s in SOUNDS}))
    def voice(ambient, hurt, death, step, pitch):
        return {'volume': 1, 'pitch': pitch, 'events': {**({'ambient': ambient} if ambient else {}), 'hurt': hurt, 'death': death, 'step': {'sound': step, 'volume': 0.15, 'pitch': 1}}}
    merge(RP/'sounds.json', lambda d: d['entity_sounds']['entities'].update({
        'ls:dire_wolf': voice('mob.wolf.growl', 'mob.wolf.hurt', 'mob.wolf.death', 'mob.wolf.step', [0.6, 0.7]), 'ls:sabertooth': voice(None, 'mob.cat.hit', 'mob.cat.hit', 'mob.wolf.step', [0.45, 0.55]),
        'ls:cave_bear': voice('mob.polarbear.idle', 'mob.polarbear.hurt', 'mob.polarbear.death', 'mob.polarbear.step', [0.7, 0.8]), 'ls:night_stalker': voice('ls.beast.whisper', 'mob.phantom.hurt', 'mob.phantom.death', 'mob.wolf.step', [0.5, 0.65]),
        'ls:hyena': voice('ls.beast.laugh', 'mob.wolf.hurt', 'mob.wolf.death', 'mob.wolf.step', [0.9, 1.05]), 'ls:mammoth': voice('mob.ravager.ambient', 'mob.ravager.hurt', 'ls.beast.trumpet', 'mob.ravager.step', [0.7, 0.8]),
        'ls:storm_wolf': voice('mob.wolf.growl', 'mob.wolf.hurt', 'ls.beast.howl', 'mob.wolf.step', [0.4, 0.45]), 'ls:ember_sabertooth': voice('ls.beast.roar', 'mob.cat.hit', 'ls.beast.roar', 'mob.wolf.step', [0.4, 0.5]),
        'ls:elder_bear': voice('mob.polarbear.idle', 'mob.polarbear.hurt', 'mob.polarbear.death', 'mob.polarbear.step', [0.5, 0.55]), 'ls:frost_mammoth': voice('mob.ravager.ambient', 'mob.ravager.hurt', 'ls.beast.trumpet', 'mob.ravager.step', [0.5, 0.6])}))

def companion(name, groups, events, props, extra, change, is_):
    """What the two that can be tamed have on top. scripts/taming.js decides when."""
    wolf, cat = name != 'mammoth', name == 'sabertooth'
    for flag in ('tame', 'young', 'rests', 'saddled', 'packed', 'broken'): props[f'ls:{flag}'] = {'type': 'bool', 'default': False, 'client_sync': True}
    person, owner = is_('player'), {'test': 'is_owner', 'subject': 'other', 'value': True}
    holds = lambda *what: {'any_of': [{'test': 'has_equipment', 'subject': 'other', 'domain': 'hand', 'value': w} for w in what]}
    # Only a button to press on a touch screen or a controller. The script does the rest.
    def button(text, *tests): return {'on_interact': {'filters': {'all_of': [person, *tests]}, 'event': 'ls:nothing', 'target': 'self'}, 'interact_text': f'action.interact.{text}'}
    food = [w.replace('minecraft:', '') for w in (RAW if wolf else GREENS)[1]]
    feed = button('feed', holds(*food))
    extra['minecraft:interact'] = {'interactions': [feed]}
    events['ls:nothing'] = {}
    # A young one does not fight, a tame one never its owner.
    away = [g for g in groups if g in ('ls:day', 'ls:night', 'ls:furious', 'ls:shy', 'ls:charging') or g.startswith('ls:pack_')]
    small = 'ls:pup' if wolf else 'ls:calf'
    if wolf: groups[small] = {'minecraft:health': {'value': 10, 'max': 10}, 'minecraft:attack': {'damage': 1}, 'minecraft:scale': {'value': .5}}
    else: groups[small]['minecraft:behavior.tempt'] = {'priority': 5, 'speed_multiplier': 1.1, 'within_radius': 10, 'items': food}
    if wolf: events['ls:young'] = change([small], away, set_property={'ls:young': True})
    else: events['ls:young'] = change([small], set_property={'ls:young': True})
    groups['ls:winning'] = {'minecraft:tameable': {'probability': 0, 'tame_items': ['barrier'], 'tame_event': {'event': 'ls:tamed', 'target': 'self'}}}
    events['ls:win'] = change(['ls:winning'], away)
    groups['ls:tame'] = {'minecraft:is_tamed': {}, 'minecraft:persistent': {}, 'minecraft:leashable': {}, 'minecraft:type_family': {'family': [name, 'beast', 'ls_tame', 'mob']},
        'minecraft:behavior.hurt_by_target': {'priority': 1, 'alert_same_type': False, 'entity_types': [{'filters': {'test': 'is_owner', 'subject': 'other', 'operator': '!=', 'value': True}}]}}
    # The stroll of the wild ones would take them away from their post.
    still = {'minecraft:behavior.random_stroll': {'priority': 9, 'speed_multiplier': .8, 'interval': 100000}}
    groups['ls:follows'] = {'minecraft:behavior.follow_owner': {'priority': 5, 'speed_multiplier': 1.25 if wolf else 1.4, 'start_distance': 8 if wolf else 10, 'stop_distance': 3 if wolf else 5, 'can_teleport': True, 'max_distance': 60}}
    groups['ls:waits'] = still
    groups['ls:guards'] = {**still, 'minecraft:behavior.nearest_attackable_target': {'priority': 3, 'must_see': True, 'reselect_targets': True, 'within_radius': 14, 'entity_types': [
        {'filters': {'all_of': [is_('monster')], 'none_of': [is_('ls_tame'), is_('creeper')]}, 'max_dist': 14}]}}
    groups['ls:tame_grown'] = {'minecraft:health': {'value': 40 if wolf else 120, 'max': 40 if wolf else 120}, 'minecraft:attack': {'damage': 5 if wolf else 12},
        'minecraft:behavior.owner_hurt_by_target': {'priority': 1, 'entity_types': [{'filters': {'none_of': [is_('ls_tame'), is_('creeper')]}}]}, 'minecraft:behavior.owner_hurt_target': {'priority': 2, 'entity_types': [{'filters': {'none_of': [is_('ls_tame'), is_('creeper')]}}]}}
    events['ls:tamed'] = change(['ls:tame', 'ls:follows'], away, set_property={'ls:tame': True})
    events['ls:tame_young'] = {}
    events['ls:tame_grown'] = change(['ls:tame_grown'] + ([] if wolf else ['ls:unsaddled']))
    events['ls:grown'] = {'remove': {'component_groups': [small]}, 'set_property': {'ls:young': False}}
    events['ls:guard'] = change(['ls:guards'], ['ls:follows', 'ls:waits'])
    events['ls:wait'] = change(['ls:waits'], ['ls:follows', 'ls:guards'])
    events['ls:follow'] = change(['ls:follows'], ['ls:guards', 'ls:waits'], set_property={'ls:rests': False})
    # Only how it looks. A speed of 0 would stay when the group goes, and it would notice nobody.
    events['ls:lie'] = {'set_property': {'ls:rests': True}}
    events['ls:rise'] = {'set_property': {'ls:rests': False}}
    sit = button('sit' if wolf else 'stand', owner)
    groups['ls:tame']['minecraft:interact'] = {'interactions': [feed, sit]}
    if cat:
        # Never young, and it lets nobody but its owner up.
        groups['ls:tame_grown'] |= {'minecraft:health': {'value': 60, 'max': 60}, 'minecraft:attack': {'damage': 9}, 'minecraft:damage_sensor': {'triggers': [{'cause': 'fall', 'deals_damage': 'no'}]}}
        groups['ls:unsaddled'] = {'minecraft:interact': {'interactions': [feed, button('saddle', holds('saddle')), sit]}}
        groups['ls:saddled'] = {'minecraft:is_saddled': {}, 'minecraft:behavior.player_ride_tamed': {'priority': 1}, 'minecraft:input_ground_controlled': {}, 'minecraft:interact': {'interactions': [feed]},
            'minecraft:rideable': {'seat_count': 1, 'family_types': ['player'], 'crouching_skip_interact': True, 'interact_text': 'action.interact.ride.horse', 'seats': [{'position': [0, .95, -.05]}]}}
        events['ls:tame_grown'] = change(['ls:tame_grown', 'ls:unsaddled'])
        events['ls:saddle'] = change(['ls:saddled'], ['ls:unsaddled'], set_property={'ls:saddled': True, 'ls:broken': True})
    if wolf: return
    saddle = lambda what, event, *more: {'on_interact': {'filters': {'all_of': [person, holds(what), *more]}, 'event': event, 'target': 'self'}, 'swing': True}
    pack = button('attachchest', holds('chest'))
    groups['ls:unsaddled'] = {'minecraft:interact': {'interactions': [feed, button('saddle', holds('saddle')), pack, sit]}}
    groups['ls:saddled'] = {'minecraft:is_saddled': {}, 'minecraft:behavior.player_ride_tamed': {'priority': 1},
        'minecraft:rideable': {'seat_count': 1, 'family_types': ['player'], 'crouching_skip_interact': True, 'interact_text': 'action.interact.ride.horse', 'seats': [{'position': [0, 2.2, -.45]}]},
        'minecraft:interact': {'interactions': [feed, pack, {**saddle('shears', 'ls:unsaddle', {'test': 'rider_count', 'subject': 'self', 'operator': 'equals', 'value': 0}), 'hurt_item': 1, 'spawn_items': {'table': 'loot_tables/entities/saddle.json'}, 'play_sounds': 'unsaddle', 'interact_text': 'action.interact.removesaddle'}]}}
    groups['ls:reins'] = {'minecraft:input_ground_controlled': {}}
    groups['ls:chest'] = {'minecraft:inventory': {'container_type': 'container', 'inventory_size': 27, 'can_be_siphoned_from': False}}
    events['ls:saddle'] = change(['ls:saddled'], ['ls:unsaddled'], set_property={'ls:saddled': True})
    events['ls:unsaddle'] = change(['ls:unsaddled'], ['ls:saddled'], set_property={'ls:saddled': False})
    events['ls:break_in'] = change(['ls:reins'], set_property={'ls:broken': True})
    events['ls:pack'] = change(['ls:chest'], set_property={'ls:packed': True})

def bedrock_minds():
    """What the animals do. Tags on people say who has a fire (ls_fire) who stands in the light (ls_lit), who carries raw meat (ls_meat) and
    who hurt a mammoth (ls_foe); beasts.js sees to them."""
    is_ = lambda what, who='other': {'test': 'is_family', 'subject': who, 'value': what}
    def hunts(far, tag=None, deer=False, smells=0):
        kinds = [{'filters': {'all_of': [is_('player')], 'none_of': [{'test': 'has_tag', 'subject': 'other', 'value': tag}]} if tag else is_('player'), 'max_dist': far, **({'reevaluate_description': True} if tag else {})}]
        if smells: kinds.append({'filters': {'all_of': [is_('player'), {'test': 'has_tag', 'subject': 'other', 'value': 'ls_meat'}], 'none_of': [{'test': 'has_tag', 'subject': 'other', 'value': tag}]}, 'max_dist': smells, 'reevaluate_description': True})
        if deer: kinds.append({'filters': {'test': 'is_family', 'subject': 'other', 'value': 'deer'}, 'max_dist': 16})
        return {'minecraft:behavior.nearest_attackable_target': {'priority': 2, 'must_see': True, 'must_see_forget_duration': 6, 'reselect_targets': True, 'within_radius': max(far, smells), 'entity_types': kinds}}
    def shy(tag, far): return {'minecraft:behavior.avoid_mob_type': {'priority': 1, 'max_dist': far, 'max_flee': 16, 'entity_types': [{'filters': {'all_of': [is_('player'), {'test': 'has_tag', 'subject': 'other', 'value': tag}]}, 'max_dist': far, 'walk_speed_multiplier': 1.3, 'sprint_speed_multiplier': 1.4}]}}
    # health, damage, speed, how far it sees, what keeps it away, hunts deer, width, height, experience
    minds = {'dire_wolf': (20, 3, .32, 20, 'ls_fire', True, .9, 1.15, 6), 'sabertooth': (36, 6, .31, 24, None, True, 1.1, 1.25, 10), 'cave_bear': (60, 9, .26, 8, None, False, 1.5, 1.6, 15), 'night_stalker': (24, 6, .3, 28, 'ls_lit', False, .8, 1.3, 8),
        'hyena': (24, 4, .32, 16, 'ls_fire', False, .9, 1.2, 6), 'mammoth': (90, 12, .22, 40, None, False, 2.2, 2.7, 20)}
    for name, (health, bite, speed, sees, fears, deer, w, h, xp) in minds.items():
        after_dark, smells = 12 if name == 'cave_bear' else round(sees*1.6), 40 if name == 'hyena' else 0
        groups = {'ls:day': hunts(sees, fears, deer, smells), 'ls:night': hunts(after_dark, fears, deer, smells), 'ls:furious': {**hunts(after_dark, None, False), 'minecraft:timer': {'looping': False, 'time': 8, 'time_down_event': {'event': 'ls:calm', 'target': 'self'}}}}
        if fears: groups['ls:shy'] = shy(fears, 8 if fears == 'ls_fire' else 10)
        change = lambda add, remove=(), **more: {'add': {'component_groups': list(add)}, **({'remove': {'component_groups': list(remove)}} if remove else {}), **more}
        calm = ['ls:day'] + (['ls:shy'] if fears else [])
        props = {'ls:furious': {'type': 'bool', 'default': False}, 'ls:dark': {'type': 'bool', 'default': False}}
        rage = lambda on: {'set_property': {'ls:furious': on}}
        peace = {'test': 'bool_property', 'domain': 'ls:furious', 'value': False}
        events = {'minecraft:entity_spawned': change(calm),
            'ls:at_night': {'sequence': [{'set_property': {'ls:dark': True}}, {'filters': peace, **change(['ls:night'], ['ls:day'])}]},
            'ls:by_day': {'sequence': [{'set_property': {'ls:dark': False}}, {'filters': peace, **change(['ls:day'], ['ls:night'])}]},
            'ls:furious': change(['ls:furious'], ['ls:day', 'ls:night'] + (['ls:shy'] if fears else []), **rage(True)),
            'ls:calm': {'sequence': [change(calm[1:], ['ls:furious'], **rage(False)) if fears else {'remove': {'component_groups': ['ls:furious']}, **rage(False)},
                {'filters': {'test': 'bool_property', 'domain': 'ls:dark', 'value': True}, 'add': {'component_groups': ['ls:night']}}, {'filters': {'test': 'bool_property', 'domain': 'ls:dark', 'value': False}, 'add': {'component_groups': ['ls:day']}}]}}
        extra = {}
        if name == 'dire_wolf':
            props['ls:leader'] = {'type': 'bool', 'default': False}
            for i in range(4):
                groups[f'ls:pack_{i}'] = {'minecraft:attack': {'damage': bite + i}}
                events[f'ls:pack_{i}'] = change([f'ls:pack_{i}'], [f'ls:pack_{k}' for k in range(4) if k != i])
            groups['ls:leader'] = {'minecraft:health': {'value': 36, 'max': 36}, 'minecraft:scale': {'value': 1.25}}
            events['ls:lead'] = change(['ls:leader'], set_property={'ls:leader': True})
        if name == 'sabertooth':
            props['ls:stalking'] = {'type': 'bool', 'default': False, 'client_sync': True}
            # Only how it looks. Its speed and its leap are up to beasts.js: a group that goes takes the speed or the bite along with it.
            events['ls:creep'] = {'set_property': {'ls:stalking': True}}
            events['ls:run'] = {'set_property': {'ls:stalking': False}}
        if name == 'cave_bear': extra['minecraft:knockback_resistance'] = {'value': .7}
        if name == 'hyena': extra['minecraft:follow_range'] = {'value': 48, 'max': 64}
        if name == 'mammoth':
            # Minds nobody until somebody hurts one of the herd.
            foe = {'test': 'has_tag', 'subject': 'other', 'value': 'ls_foe'}
            props, calf = {}, {'minecraft:health': {'value': 30, 'max': 30}, 'minecraft:attack': {'damage': 4}, 'minecraft:scale': {'value': .5}}
            groups = {'ls:calf': calf, 'ls:charging': {'minecraft:behavior.nearest_attackable_target': {'priority': 2, 'must_see': False, 'reselect_targets': True, 'within_radius': sees, 'entity_types': [{'filters': {'all_of': [is_('player'), foe]}, 'max_dist': sees, 'reevaluate_description': True}]}}}
            events = {'ls:young': change(['ls:calf']), 'ls:charge': change(['ls:charging']), 'ls:settle': {'remove': {'component_groups': ['ls:charging']}}}
            extra |= {'minecraft:type_family': {'family': ['mammoth', 'beast', 'mob']}, 'minecraft:knockback_resistance': {'value': 1}, 'minecraft:follow_range': {'value': 48, 'max': 64},
                'minecraft:behavior.melee_attack': {'priority': 4, 'speed_multiplier': 1.7, 'track_target': True}, 'minecraft:behavior.random_stroll': {'priority': 6, 'speed_multiplier': .7}}
        if name in ('dire_wolf', 'mammoth', 'sabertooth'): companion(name, groups, events, props, extra, change, is_)
        write(BP/f'entities/wild/{name}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': f'ls:{name}', 'spawn_category': 'creature' if name == 'mammoth' else 'monster', 'is_spawnable': True, 'is_summonable': True, **({'properties': props} if props else {})},
            'component_groups': groups, 'components': {
                'minecraft:type_family': {'family': [name, 'beast', 'monster', 'mob']}, 'minecraft:health': {'value': health, 'max': health}, 'minecraft:attack': {'damage': bite}, 'minecraft:movement': {'value': speed},
                'minecraft:follow_range': {'value': round(sees*1.6) if name != 'cave_bear' else 24, 'max': 64}, 'minecraft:collision_box': {'width': w, 'height': h}, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': True, 'is_pushable_by_piston': True},
                'minecraft:nameable': {}, 'minecraft:breathable': {'total_supply': 15, 'suffocate_time': 0}, 'minecraft:movement.basic': {}, 'minecraft:jump.static': {}, 'minecraft:navigation.walk': {'can_path_over_water': True, 'avoid_damage_blocks': True},
                'minecraft:variable_max_auto_step': {'base_value': 1.0625, 'jump_prevented_value': 0.5625}, 'minecraft:despawn': {'despawn_from_distance': {}}, 'minecraft:loot': {'table': f'loot_tables/entities/ls_{name}.json'},
                'minecraft:experience_reward': {'on_death': f'query.last_hit_by_player ? {xp} : 0'}, 'minecraft:behavior.float': {'priority': 0}, 'minecraft:behavior.melee_attack': {'priority': 4, 'speed_multiplier': 1.3, 'track_target': True},
                'minecraft:behavior.hurt_by_target': {'priority': 1, 'alert_same_type': name in ('dire_wolf', 'hyena', 'mammoth')}, 'minecraft:behavior.random_stroll': {'priority': 6, 'speed_multiplier': .8}, 'minecraft:behavior.look_at_player': {'priority': 7, 'look_distance': 12}, 'minecraft:behavior.random_look_around': {'priority': 8}, **extra},
            'events': events}})
    write(BP/'entities/wild/backpack_store.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': 'ls:backpack_store', 'is_spawnable': False, 'is_summonable': True}, 'components': {
        'minecraft:type_family': {'family': ['inanimate', 'ls_store']}, 'minecraft:health': {'value': 20, 'max': 20}, 'minecraft:inventory': {'container_type': 'container', 'inventory_size': 27, 'can_be_siphoned_from': False},
        'minecraft:collision_box': {'width': .1, 'height': .1}, 'minecraft:custom_hit_test': {'hitboxes': [{'width': 1.1, 'height': .7, 'pivot': [0, .35, 0]}]}, 'minecraft:physics': {'has_gravity': False, 'has_collision': False},
        'minecraft:damage_sensor': {'triggers': [{'cause': 'all', 'deals_damage': 'no'}]}, 'minecraft:knockback_resistance': {'value': 1}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:fire_immune': {}, 'minecraft:persistent': {}, 'minecraft:breathable': {'breathes_water': True}}}})
    # Rides on its owner like a tame parrot: people take nothing else on their backs.
    write(BP/'entities/wild/backpack_worn.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': 'ls:backpack_worn', 'is_spawnable': False, 'is_summonable': True}, 'components': {
        'minecraft:type_family': {'family': ['inanimate', 'parrot_tame']}, 'minecraft:health': {'value': 20, 'max': 20}, 'minecraft:collision_box': {'width': .01, 'height': .01}, 'minecraft:custom_hit_test': {'hitboxes': [{'width': 0, 'height': 0, 'pivot': [0, 100, 0]}]},
        'minecraft:physics': {'has_gravity': False, 'has_collision': False}, 'minecraft:damage_sensor': {'triggers': [{'cause': 'all', 'deals_damage': 'no'}]}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False},
        'minecraft:fire_immune': {}, 'minecraft:persistent': {}, 'minecraft:breathable': {'breathes_water': True}}}})
    write(RP/'entity/wild/backpack_worn.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:backpack_worn', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/entity/ls_backpack'}, 'geometry': {'default': 'geometry.ls.backpack'}, 'animations': {'worn': 'animation.ls.backpack.worn'}, 'scripts': {'pre_animation': ['variable.off = math.min_angle(query.ride_body_y_rotation - query.body_y_rotation);', 'variable.along = math.clamp(variable.off, -85, 85);', 'variable.missing = variable.off - variable.along + (math.abs(variable.along) > 50 ? 0.2 * variable.along : 0);'], 'animate': ['worn']}, 'render_controllers': ['controller.render.default']}}})
    tw, th, parts = WORN; uv = pack(parts, tw, th)
    write(RP/'models/entity/ls_backpack.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.backpack', 'texture_width': tw, 'texture_height': th, 'visible_bounds_width': 3, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, 0, 0]},
        'bones': [{'name': 'pack', 'pivot': [0, 0, 0], 'cubes': [{'origin': [num(b[1] + SEAT[0]), num(SEAT[1] - b[2] - b[5]), num(b[3] + SEAT[2])], 'size': list(b[4:7]), 'uv': list(uv[(b[0], *size(b))])} for b in parts[0][4]]}]}]})
    write(RP/'entity/wild/backpack_store.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:backpack_store', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/blocks/lf_fridge_white'}, 'geometry': {'default': 'geometry.lf.unseen'}, 'render_controllers': ['controller.render.default']}}})

# ---------------------------------------------------------------- the giants of the seasons
def head_boxes(name):
    """The head as it hangs on the wall: straight boxes only, which is all a block can be made of."""
    at, out = {'head': (0, 0, 0)}, []
    for part, parent, piv, rot, boxes in MODELS[name][2]:
        if part != 'head' and parent not in at or part in ('trunk_tip', 'left_tusk', 'right_tusk'): continue
        p = at[part] = (0, 0, 0) if part == 'head' else tuple(a + b for a, b in zip(at[parent], piv))
        out += [((b[0], *size(b)), [p[i] + b[1 + i] for i in range(3)], list(b[4:7])) for b in boxes]
    if name == 'frost_mammoth':
        for x in (-5, 3): out += [(('fang', 2, 8, 2), [x, 4, -10], [2, 7, 2]), (('fang', 2, 7, 2), [x, 9, -15], [2, 2, 5]), (('fang', 1, 5, 1), [x + .5, 6, -16], [1, 5, 1])]
    return out
def trophy(name, img):
    """A head on a board, for the wall. The board is behind it, at the south side of its block."""
    boxes = head_boxes(name); tw, th, parts = MODELS[name]; far = pack(parts, tw, th)
    near = pack([(None, None, None, None, [(k[0], 0, 0, 0, *k[1:]) for k in {b[0] for b in boxes}])], 64, 64)
    sheet = Image.new('RGBA', (64, 64))
    for (part, w, h, d), (u, v) in near.items():
        a, b = far[(part, w, h, d)]; sheet.paste(img.crop((a, b, a + 2*(w + d), b + h + d)), (u, v))
    picture(sheet, ASSETS/f'textures/block/{name}_trophy.png', RP/f'textures/blocks/ls_{name}_trophy.png')
    lo, hi = [min(b[1][i] for b in boxes) for i in range(3)], [max(b[1][i] + b[2][i] for b in boxes) for i in range(3)]
    s = min(1.5, 15/(hi[0] - lo[0]), 15/(hi[1] - lo[1]), 14.5/(hi[2] - lo[2]))
    place = lambda p: (8 + p[0]*s, 8 - (p[1] - (lo[1] + hi[1])/2)*s, 15 - (hi[2] - p[2])*s)
    java, cubes = [], []
    for key, p, sz in boxes:
        a, b = place(p), place([p[i] + sz[i] for i in range(3)]); lo_, hi_ = [round(min(q), 3) for q in zip(a, b)], [round(max(q), 3) for q in zip(a, b)]
        f = faces(*near[key], *key[1:]); uv = {}
        for side, face in (('north', 'north'), ('south', 'south'), ('east', 'west'), ('west', 'east'), ('up', 'up'), ('down', 'down')):
            x, y, w, h = f[face]; r = [x, y, x + w, y + h]
            if side == 'up': r = [r[2], r[3], r[0], r[1]]
            if side == 'down': r = [r[2], r[1], r[0], r[3]]
            uv[side] = r
        java.append({'from': lo_, 'to': hi_, 'faces': {k: {'uv': [q/4 for q in r], 'texture': '#fur'} for k, r in uv.items()}})
        cubes.append({'origin': [num(round(lo_[0] - 8, 3)), num(lo_[1]), num(round(lo_[2] - 8, 3))], 'size': [num(round(hi_[i] - lo_[i], 3)) for i in range(3)], 'uv': {k: {'uv': r[:2], 'uv_size': [r[2] - r[0], r[3] - r[1]]} for k, r in uv.items()}})
    write(ASSETS/f'models/block/{name}_trophy.json', {'parent': 'minecraft:block/block', 'textures': {'particle': 'minecraft:block/spruce_planks', 'board': 'minecraft:block/spruce_planks', 'fur': f'living_seasons:block/{name}_trophy'},
        'elements': [{'from': [2, 2, 15], 'to': [14, 14, 16], 'faces': {k: {'texture': '#board'} for k in ('north', 'south', 'east', 'west', 'up', 'down')}}, *java]})
    board = {k: {'uv': [2, 2] if k in ('north', 'south') else [2, 0], 'uv_size': {'north': [12, 12], 'south': [12, 12], 'east': [1, 12], 'west': [1, 12]}.get(k, [12, 1]), 'material_instance': 'wood'} for k in ('north', 'south', 'east', 'west', 'up', 'down')}
    # The board has a picture of 16 by 16, and its places count as in the one of 64.
    for f in board.values(): f['uv'], f['uv_size'] = [q*4 for q in f['uv']], [q*4 for q in f['uv_size']]
    write(RP/f'models/blocks/ls_{name}_trophy.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': f'geometry.ls.{name}_trophy', 'texture_width': 64, 'texture_height': 64, 'visible_bounds_width': 3, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, .5, 0]},
        'bones': [{'name': 'trophy', 'pivot': [0, 0, 0], 'cubes': [{'origin': [-6, 2, 7], 'size': [12, 12, 1], 'uv': board}, *cubes]}]}]})

# season, health, bite, speed, size, width and height before that, experience
GIANT = {'storm_wolf': (0, 140, 8, .33, 2.2, .9, 1.15, 60), 'ember_sabertooth': (1, 160, 9, .32, 2, 1.1, 1.25, 60), 'elder_bear': (2, 220, 11, .27, 1.8, 1.5, 1.6, 80), 'frost_mammoth': (3, 300, 13, .24, 1.6, 2.2, 2.7, 100)}
GIANT_WORDS = {
    'comes.storm_wolf': 'Thunder growls. The Storm Wolf is near!', 'comes.ember_sabertooth': 'The air burns. The Ember Sabertooth is near!', 'comes.elder_bear': 'The woods go quiet. The Elder Bear is near!', 'comes.frost_mammoth': 'The ground shakes. The Frost Mammoth is near!',
    'slain': 'The %s has fallen. No other comes until next %s', 'gone': 'Nothing answers. The %s has already fallen this %s', 'here': 'It is already out there', 'nowhere': 'The call fades away. Try it out in the open, away from fires and lights', 'off': 'The giants of the seasons are turned off', 'peaceful': 'Nothing answers. The world is at peace', 'surface': 'Blow it under the open sky',
    'season.0': 'spring', 'season.1': 'summer', 'season.2': 'fall', 'season.3': 'winter',
    'power.storm_wolf': "Wolf's Stride: you run faster", 'power.ember_sabertooth': 'Ember Hide: fire does not hurt you', 'power.elder_bear': "Bear's Strength: you hit harder", 'power.frost_mammoth': "Mammoth's Warmth: the cold takes three times as long",
    'power.off': 'The power is off', 'cozy': 'Cozy! For %s minutes wounds heal and the cold takes twice as long', 'cozy.more': 'A cozier room would do you good: %s of 3 kinds of furniture'}
def giants_data():
    ls = DATA/'living_seasons'
    def words(d):
        d.update({f'living_seasons.giant.{k}': v for k, v in GIANT_WORDS.items()}); d.update({f'block.living_seasons.{n}_trophy': t + ' Trophy' for n, t in GIANTS.items()})
        d.update({'effect.living_seasons.cozy': 'Cozy', 'effect.living_seasons.mammoth_warmth': "Mammoth's Warmth", 'living_seasons.settings.giants': 'Giants of the seasons',
            'living_seasons.settings.giants.tip': 'Every season has one giant beast. It leaves a trophy for the wall that gives you a power, and once it has fallen no other comes until next year.'})
    merge(ASSETS/'lang/en_us.json', words)
    turned = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
    for n in GIANTS:
        write(ASSETS/f'blockstates/{n}_trophy.json', {'variants': {f'facing={d}': {'model': f'living_seasons:block/{n}_trophy', **({'y': y} if y else {})} for d, y in turned.items()}})
        write(ASSETS/f'items/{n}_trophy.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:block/{n}_trophy'}})
        write(ls/f'loot_table/blocks/{n}_trophy.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'living_seasons:{n}_trophy'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
        box = {'origin': [-6, 1, -1], 'size': [12, 14, 9]}
        write(BP/f'blocks/{n}_trophy.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': f'ls:{n}_trophy', 'menu_category': {'category': 'items'}, 'traits': {'minecraft:placement_direction': {'enabled_states': ['minecraft:cardinal_direction'], 'y_rotation_offset': 180}}},
            'components': {'minecraft:geometry': f'geometry.ls.{n}_trophy', 'minecraft:material_instances': {'*': {'texture': f'ls_{n}_trophy', 'render_method': 'alpha_test'}, 'wood': {'texture': 'ls_rack_wood', 'render_method': 'alpha_test'}}, 'minecraft:display_name': f'tile.ls:{n}_trophy.name',
                'minecraft:collision_box': box, 'minecraft:selection_box': box, 'minecraft:light_dampening': 0, 'minecraft:destructible_by_mining': {'seconds_to_destroy': .8}, 'minecraft:destructible_by_explosion': False, 'minecraft:map_color': '#85613a', 'ls:trophy': {}},
            'permutations': [{'condition': f"q.block_state('minecraft:cardinal_direction') == '{d}'", 'components': {'minecraft:transformation': {'rotation': [0, y, 0]}}} for d, y in (('north', 0), ('west', 90), ('south', 180), ('east', -90))]}})
        season, health, bite, speed, big, w, h, xp = GIANT[n]
        person = {'test': 'is_family', 'subject': 'other', 'value': 'player'}
        write(BP/f'entities/wild/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': f'ls:{n}', 'spawn_category': 'monster', 'is_spawnable': True, 'is_summonable': True, 'properties': {'ls:rears': {'type': 'bool', 'default': False, 'client_sync': True}}},
            'components': {'minecraft:type_family': {'family': [n, 'giant', 'monster', 'mob']}, 'minecraft:health': {'value': health, 'max': health}, 'minecraft:attack': {'damage': bite}, 'minecraft:movement': {'value': speed}, 'minecraft:scale': {'value': big},
                'minecraft:boss': {'name': GIANTS[n], 'should_darken_sky': False, 'hud_range': 48}, 'minecraft:follow_range': {'value': 48, 'max': 64}, 'minecraft:collision_box': {'width': w, 'height': h}, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': True},
                'minecraft:nameable': {}, 'minecraft:breathable': {'total_supply': 15, 'suffocate_time': 0}, 'minecraft:movement.basic': {}, 'minecraft:jump.static': {}, 'minecraft:navigation.walk': {'can_path_over_water': True, 'avoid_damage_blocks': n != 'ember_sabertooth'},
                'minecraft:variable_max_auto_step': {'base_value': 1.5625, 'jump_prevented_value': .5625}, 'minecraft:persistent': {}, 'minecraft:loot': {'table': f'loot_tables/entities/ls_{n}.json'},
                'minecraft:experience_reward': {'on_death': f'query.last_hit_by_player ? {xp} : 0'}, 'minecraft:knockback_resistance': {'value': .9}, **({'minecraft:fire_immune': {}} if n == 'ember_sabertooth' else {}),
                'minecraft:behavior.float': {'priority': 0}, 'minecraft:behavior.hurt_by_target': {'priority': 1, 'alert_same_type': False}, 'minecraft:behavior.melee_attack': {'priority': 4, 'speed_multiplier': 1.3, 'track_target': True},
                'minecraft:behavior.nearest_attackable_target': {'priority': 2, 'must_see': True, 'must_see_forget_duration': 12, 'reselect_targets': True, 'within_radius': 32, 'entity_types': [{'filters': person, 'max_dist': 32}]},
                'minecraft:behavior.random_stroll': {'priority': 6, 'speed_multiplier': .8}, 'minecraft:behavior.look_at_player': {'priority': 7, 'look_distance': 16}, 'minecraft:behavior.random_look_around': {'priority': 8}},
            'events': {'ls:rear': {'set_property': {'ls:rears': True}}, 'ls:land': {'set_property': {'ls:rears': False}}}}})
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{n}_trophy': {'textures': f'textures/blocks/ls_{n}_trophy'} for n in GIANTS}))
    merge(RP/'blocks.json', lambda d: d.update({f'ls:{n}_trophy': {'sound': 'wood'} for n in GIANTS}))
    write(BP/'items/wild/hunting_horn.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': 'ls:hunting_horn', 'menu_category': {'category': 'equipment'}}, 'components': {'minecraft:icon': 'ls_hunting_horn', 'minecraft:display_name': {'value': 'item.ls:hunting_horn'},
        'minecraft:max_stack_size': 1, 'minecraft:cooldown': {'category': 'ls_horn', 'duration': 10}}}})
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'tile.ls:{n}_trophy.name={t} Trophy\n' for n, t in GIANTS.items() if f'tile.ls:{n}_trophy.name' not in have)).replace('\n', '\r\n').encode('utf-8'))
    # What the script says, in the same words.
    write(BP/'scripts/giantwords.js', '/** Written by tools/gen_beasts.py. Change the words there, not here. */\nexport const GIANTS = ' + json.dumps({f'ls:{n}': dict(name=t, season=GIANT[n][0]) for n, t in GIANTS.items()}, indent=2) + ';\nexport const WORDS = ' + json.dumps(GIANT_WORDS, indent=2) + ';\n')

# ---------------------------------------------------------------- sounds
def sounds():
    import numpy as np
    rate, rnd = 44100, np.random.default_rng(7)
    def soft(x, n): return np.convolve(x, np.ones(n)/n, 'same')
    def howl():
        t = np.arange(int(rate*3.4))/rate
        out = np.zeros_like(t)
        for start, pitch, loud in ((0, 1, 1), (0.55, 1.19, 0.45), (0.9, 0.84, 0.4)):
            s = np.clip(t - start, 0, None)
            f = pitch*np.interp(s, [0, .35, .8, 1.7, 2.4], [250, 430, 520, 480, 300])*(1 + 0.012*np.sin(2*np.pi*5.2*s))
            ph = 2*np.pi*np.cumsum(f)/rate
            env = np.interp(s, [0, .25, .7, 1.7, 2.45], [0, .6, 1, .75, 0])*(t > start)
            out += loud*env*(np.sin(ph) + .38*np.sin(2*ph) + .16*np.sin(3*ph) + .06*np.sin(4*ph))
        out += soft(rnd.normal(0, 1, len(t)), 12)*.1*np.interp(t, [0, .5, 2, 3.2], [0, 1, .7, 0])
        for d, g in ((.11, .3), (.23, .2), (.41, .13)): out[int(rate*d):] += g*out[:-int(rate*d)]
        return out
    def roar():
        t = np.arange(int(rate*1.5))/rate
        ph = 2*np.pi*np.cumsum(np.interp(t, [0, .2, 1.5], [70, 118, 58])*(1 + .05*soft(rnd.normal(0, 1, len(t)), 300)*10))/rate
        tone = np.tanh(3*(np.sin(ph) + .7*np.sin(2.01*ph) + .5*np.sin(3.02*ph)))
        rough = soft(rnd.normal(0, 1, len(t)), 16)*2.4
        return (tone*.6 + rough*.5*(1 + tone))*np.interp(t, [0, .12, .6, 1.5], [0, 1, .8, 0])*(.8 + .2*np.sin(2*np.pi*27*t))
    def whisper():
        t = np.arange(int(rate*1.6))/rate
        hiss = rnd.normal(0, 1, len(t)); hiss = soft(hiss, 5) - soft(hiss, 24)
        return hiss*(np.abs(np.sin(2*np.pi*2.3*t))**2*.8 + .1)*np.interp(t, [0, .3, 1.2, 1.6], [0, 1, .7, 0]) + .12*np.sin(2*np.pi*46*t)*np.interp(t, [0, .5, 1.6], [0, 1, 0])
    def laugh():
        t = np.arange(int(rate*1.9))/rate; out = np.zeros_like(t)
        at = 0
        for i, long in enumerate((.17, .15, .14, .13, .13, .14, .16, .3)):
            s = t - at; on = (s >= 0) & (s < long); k = np.clip(s/long, 0, 1); high = 1 + .09*(i % 2) + .05*min(i, 4)
            ph = 2*np.pi*np.cumsum(np.where(on, high*np.interp(k, [0, .35, 1], [430, 760, 480]), 0))/rate
            out += on*np.sin(np.pi*k)**.7*(np.sin(ph) + .45*np.sin(2*ph) + .25*np.sin(3*ph) + .12*np.sin(5*ph)); at += long + .045
        return out + soft(rnd.normal(0, 1, len(t)), 9)*.12*np.abs(out)
    def trumpet():
        t = np.arange(int(rate*1.8))/rate
        f = np.interp(t, [0, .15, .5, 1.1, 1.8], [240, 410, 520, 470, 260])*(1 + .02*np.sin(2*np.pi*9*t) + .15*soft(rnd.normal(0, 1, len(t)), 200))
        ph = 2*np.pi*np.cumsum(f)/rate
        tone = np.tanh(1.8*(np.sin(ph) + .8*np.sin(2*ph) + .6*np.sin(3*ph) + .4*np.sin(4*ph)))
        low = np.tanh(2*np.sin(2*np.pi*np.cumsum(np.interp(t, [0, 1.8], [75, 52]))/rate))*.3
        return (tone*(.85 + .15*np.sin(2*np.pi*31*t)) + low + soft(rnd.normal(0, 1, len(t)), 10)*.25)*np.interp(t, [0, .06, .3, 1.2, 1.8], [0, .7, 1, .8, 0])
    # With names after --sounds only those are made again.
    chosen = [a for a in sys.argv if a in SOUNDS] or SOUNDS
    for name, make in ((n, m) for n, m in zip(SOUNDS, (howl, roar, whisper, laugh, trumpet)) if n in chosen):
        x = make(); x = (x/np.abs(x).max()*.82*32767).astype('<i2')
        with tempfile.TemporaryDirectory() as tmp:
            raw = Path(tmp)/'a.wav'
            with wave.open(str(raw), 'wb') as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate); w.writeframes(x.tobytes())
            for out in (ASSETS/f'sounds/beast_{name}.ogg', RP/f'sounds/beasts/beast_{name}.ogg'):
                out.parent.mkdir(parents=True, exist_ok=True)
                subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', raw, '-c:a', 'libvorbis', '-q:a', '4', '-map_metadata', '-1', out], check=True)

if __name__ == '__main__':
    java_shapes()
    for name, (tw, th, parts) in MODELS.items():
        img, eyes = paint(name, pack(parts, tw, th), tw, th)
        if name in GIANTS: trophy(name, img)
        picture(img, ASSETS/f'textures/entity/{name}.png')
        if name in GLOWS:
            shine = Image.new('RGBA', (tw, th))
            for at in eyes:
                shine.putpixel(at, (*img.getpixel(at)[:3], 255))
                # Bedrock lights up what is nearly see-through.
                img.putpixel(at, (*img.getpixel(at)[:3], 3))
            picture(shine, ASSETS/f'textures/entity/{name}_eyes.png')
        picture(img, RP/f'textures/entity/ls_{name}.png')
        bedrock_shape(name)
    picture(paint_pack(), ASSETS/'textures/entity/backpack.png', RP/'textures/entity/ls_backpack.png')
    # The empty slot for it: its outline, as the game draws the other ones.
    ghost, solid = Image.new('RGBA', (16, 16)), ICONS['backpack'].getchannel('A').load()
    for y in range(16):
        for x in range(16):
            if solid[x, y] and (not all(0 <= a < 16 and 0 <= b < 16 and solid[a, b] for a, b in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1))) or y in (7, 11) and 4 < x < 11): ghost.putpixel((x, y), (85, 85, 85, 255))
    picture(ghost, ASSETS/'textures/gui/sprites/container/slot/backpack.png')
    for name, img in ICONS.items(): picture(img, ASSETS/f'textures/item/{name}.png', RP/f'textures/items/ls_{name}.png')
    for n, f in FURS.items():
        for legs, layer in ((False, 'humanoid'), (True, 'humanoid_leggings')): picture(paint_fur(f, legs), ASSETS/f'textures/entity/equipment/{layer}/{n}.png', RP/f'textures/models/armor/ls_{n}_{2 if legs else 1}.png')
    picture(tangled(), ASSETS/'textures/mob_effect/tangled.png')
    for name, img in (('cozy', icon(COZY, dict(f='#e0531a', g='#f58a1f', y='#ffc93c', w='#fff3b0', l='#6b4726', L='#85613a', d='#4a2f18'))), ('mammoth_warmth', ICONS['tusk'])):
        framed = Image.new('RGBA', (18, 18)); framed.paste(img, (1, 1)); picture(framed, ASSETS/f'textures/mob_effect/{name}.png')
    java_data(); bedrock_data(); giants_data()
    if '--sounds' in sys.argv: sounds()
