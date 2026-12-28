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
    ] + ears(2.2, -3.5, -1, 2, 3) + legs(14, 3, 2.4, -5, 7)),
    'sabertooth': (128, 64, [
        ('body', None, (0, 5.5, 0), (0, 0, 0), [('body', -4.5, 0, -2, 9, 9, 12)]),
        ('shoulders', 'body', (0, 4.5, -5), (0, 0, 0), [('mane', -5.5, -5.5, -4, 11, 11, 8)]),
        ('tail', 'body', (0, 2, 10), (0.6, 0, 0), [('tail', -1, 0, -1, 2, 5, 2)]),
        ('head', None, (0, 6.5, -8.5), (0, 0, 0), [('head', -4, -4, -6, 8, 7, 7), ('snout', -2.5, -1, -9, 5, 3, 3)]),
        ('fangs', 'head', (0, 2, -8), (0, 0, 0), [('fang', -2.3, 0, -0.5, 1, 5, 1), ('fang', 1.3, 0, -0.5, 1, 5, 1)]),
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
    'mammoth': (128, 128, [
        ('body', None, (0, -9, 0), (0, 0, 0), [('body', -9, 0, -11, 18, 17, 24)]),
        ('shoulders', 'body', (0, 0, -5), (0, 0, 0), [('mane', -6, -4, -6, 12, 5, 11)]),
        ('skirt', 'body', (0, 17, 0), (0, 0, 0), [('skirt', -9.5, 0, -11.5, 19, 4, 25)]),
        ('tail', 'body', (0, 3, 13), (0.25, 0, 0), [('tail', -1, 0, -1, 2, 10, 2)]),
        ('head', None, (0, -6, -11), (0, 0, 0), [('head', -6, -8, -9, 12, 14, 10), ('mane', -4, -11, -7, 8, 4, 7)]),
        ('trunk', 'head', (0, 3, -8), (-0.12, 0, 0), [('trunk', -2, 0, -3, 4, 10, 4)]),
        ('trunk_tip', 'trunk', (0, 9.5, -1), (0.3, 0, 0), [('trunk', -1.5, 0, -1.5, 3, 9, 3)]),
        *(t for n, x in (('right', -1), ('left', 1)) for t in (
            (f'{n}_tusk', 'head', (4*x, 4, -8), (-0.55, 0, -0.25*x), [('fang', -1, 0, -1, 2, 8, 2)]),
            (f'{n}_tusk_bend', f'{n}_tusk', (0, 7.5, 0), (-0.75, 0, 0.2*x), [('fang', -1, 0, -1, 2, 7, 2)]),
            (f'{n}_tusk_tip', f'{n}_tusk_bend', (0, 6.5, 0), (-0.65, 0, 0.3*x), [('fang', -0.5, 0, -0.5, 1, 5, 1)]))),
    ] + ears(6.6, -1, -2, 1, 5, 4, -0.2) + legs(8, 7, 5, -6.5, 8.5, (8, 8, 9))),
}
# Few colors each, as the game paints its own: the fur from dark to light, the muzzle, the nose, the eye.
COLORS = {
    'dire_wolf': dict(fur=['#3a3a40', '#4b4a50', '#5d5b60', '#716e71', '#878382'], muzzle=['#8d8178', '#a5978a'], nose='#17161a', white='#ffffff', eye='#e0912a', foot='#35343a'),
    'sabertooth': dict(fur=['#8f5e2c', '#ab7538', '#c48c48', '#d6a35c', '#e4bb7a'], muzzle=['#e6cfa0', '#f1e0ba'], nose='#5e2f2a', white='#ffffff', eye='#3f8a3a', foot='#7a4e26', mark='#6e4520'),
    'hyena': dict(fur=['#5a4a35', '#8a7350', '#a48a61', '#b59b70', '#c6ae83'], muzzle=['#3d3229', '#4a3d31'], nose='#14100d', white='#ffffff', eye='#c9a227', foot='#3a2f25', mark='#35281a'),
    'mammoth': dict(fur=['#3f2616', '#54331e', '#694227', '#7b5031', '#8c5f3c'], muzzle=['#5d4433', '#6b5040'], nose='#2a1a10', white='#e9e1d4', eye='#15100c', foot='#33211a'),
    'cave_bear': dict(fur=['#38241a', '#472e20', '#563827', '#654430', '#745139'], muzzle=['#8f6a4a', '#a67d59'], nose='#17100d', white='#eae4dc', eye='#120d0b', foot='#2c1c14'),
    'night_stalker': dict(fur=['#08080c', '#0d0d13', '#13131b', '#191923', '#20202c'], muzzle=['#15151d', '#1b1b25'], nose='#050507', white='#ff4a30', eye='#ff4a30', foot='#060609'),
}
# On a person: the body reaches from y=0 at the neck to 12, and the back is z=2.
WORN = (64, 32, [('pack', None, (0, 0, 0), (0, 0, 0), [('bag', -4, 1, 2.1, 8, 10, 4), ('pocket', -3, 6, 6.1, 6, 4, 1), ('roll', -5, -1.5, 2.6, 10, 3, 3), ('strap', -3.5, -0.1, -2.6, 1, 10, 5), ('strap', 2.5, -0.1, -2.6, 1, 10, 5)])])
# Where the neck of its owner is from the seat it rides on.
SEAT = (-6.4, 0, -1.6)
GLOWS = ('dire_wolf', 'sabertooth', 'night_stalker', 'hyena')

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
            elif part == 'head' and face == 'north' and name == 'mammoth':
                for a, b in ((1, 2), (fw - 2, fw - 3)):
                    put(a, 6, c['white']); put(b, 6, c['eye']); put(a, 5, fur[0]); put(b, 5, fur[0])
            elif part == 'head' and face == 'north':
                for i in range(1, fw - 1):
                    for j in range(fh - 3, fh): put(i, j, c['muzzle'][(i + j) % 2])
                # The white outside, the eye itself inside.
                for a, b in ((0, 1), (fw - 1, fw - 2)):
                    if fw > 7: a, b = (1, 2) if a == 0 else (fw - 2, fw - 3)
                    put(a, 2, c['white']); put(b, 2, c['eye'])
                    eyes += [(fx + a, fy + 2), (fx + b, fy + 2)] if name == 'night_stalker' else [(fx + b, fy + 2)]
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

def java_shapes():
    out = ['package dev.livingseasons.client;', '', *(f'import net.minecraft.client.model.geom.{n};' for n in ('PartPose', 'builders.CubeListBuilder', 'builders.LayerDefinition', 'builders.MeshDefinition', 'builders.PartDefinition')), '',
           '/** Written by tools/gen_beasts.py. Change the shapes there, not here. */', 'final class BeastShapes {', '\tprivate BeastShapes() {', '\t}']
    for name, (tw, th, parts) in [*MODELS.items(), ('backpack', WORN)]:
        uv, camel = pack(parts, tw, th), ''.join(w.title() if i else w for i, w in enumerate(name.split('_')))
        parents = {p[1] for p in parts if p[1]}
        out += ['', f'\tstatic LayerDefinition {camel}() {{', '\t\tMeshDefinition mesh = new MeshDefinition();', '\t\tPartDefinition root = mesh.getRoot();']
        for part, parent, piv, rot, boxes in parts:
            cubes = ''.join(f'.texOffs({uv[(b[0], *size(b))][0]}, {uv[(b[0], *size(b))][1]}).addBox({", ".join(F(v) for v in b[1:7])})' for b in boxes)
            pose = f'PartPose.offsetAndRotation({", ".join(F(v) for v in (*piv, *rot))})' if any(rot) else f'PartPose.offset({", ".join(map(F, piv))})'
            out.append(f'\t\t{f"PartDefinition {part} = " if part in parents else ""}{parent or "root"}.addOrReplaceChild("{part}", CubeListBuilder.create(){cubes}, {pose});')
        out += [f'\t\treturn LayerDefinition.create(mesh, {tw}, {th});', '\t}']
    write(ROOT/'java/src/main/java/dev/livingseasons/client/BeastShapes.java', '\n'.join(out + ['}', '']))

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
ICONS = {
    'fang': icon(FANG, {**BONE, 'g': '#b3a273', 'h': '#d8c99c', 'i': '#a08f62'}), 'fang_dagger': icon(DAGGER, BONE),
    'tusk': icon(TUSK, {**BONE, 'g': '#b3a273', 'h': '#d8c99c', 'i': '#a08f62'}), 'tusk_club': icon(CLUB, BONE),
    'game_meat': icon(MEAT, dict(a='#6e1420', b='#9c2430', c='#b93640', d='#cf5358', e='#e58d88', f='#430810')),
    'cooked_game_meat': icon(MEAT, dict(a='#4a2616', b='#6b3a22', c='#85502f', d='#9c6640', e='#b98458', f='#2e150a')),
    'backpack': icon(PACK, dict(a='#623220', b='#8a4a26', c='#a6572c', d='#421e01', e='#cd7b46', g='#b79963', h='#dfc38d')),
    **{n + '_spawn_egg': egg(n) for n in EGGS},
}
# The bone in the meat.
for _n in ('game_meat', 'cooked_game_meat'):
    for _x, _y, _k in ((3, 11, 'b'), (4, 11, 'e'), (1, 12, 'b'), (2, 12, 'e'), (3, 12, 'e'), (4, 12, 'a'), (5, 12, 'd'), (1, 13, 'e'), (2, 13, 'e'), (3, 13, 'a'), (4, 13, 'd'), (2, 14, 'b'), (3, 14, 'a'), (4, 14, 'd')): ICONS[_n].putpixel((_x, _y), (*rgb(BONE[_k]), 255))

SOUNDS = ('howl', 'roar', 'whisper', 'laugh', 'trumpet')
NAMES = {'dire_wolf': 'Dire Wolf', 'sabertooth': 'Sabertooth', 'cave_bear': 'Cave Bear', 'night_stalker': 'Night Stalker', 'hyena': 'Cave Hyena', 'mammoth': 'Woolly Mammoth'}
ITEMS = {'fang': 'Fang', 'fang_dagger': 'Fang Dagger', 'tusk': 'Tusk', 'tusk_club': 'Tusk Club', 'game_meat': 'Raw Game Meat', 'cooked_game_meat': 'Cooked Game Meat', 'backpack': 'Backpack'}
# item: least, most
LOOT = {'dire_wolf': [('hide', 0, 1), ('game_meat', 1, 2), ('fang', 0, 1)], 'sabertooth': [('hide', 1, 1), ('game_meat', 1, 3), ('fang', 1, 2)],
        'cave_bear': [('hide', 1, 3), ('game_meat', 2, 4), ('fang', 0, 1)], 'night_stalker': [('minecraft:bone', 0, 2), ('fang', 1, 1)],
        'hyena': [('hide', 0, 1), ('game_meat', 1, 1), ('fang', 0, 1)], 'mammoth': [('hide', 3, 5), ('game_meat', 4, 7), ('tusk', 1, 2)]}
# name: rows, {sign: (Java, Bedrock)}, what unlocks it
FIBER, HIDE, FG, STICK = (['living_seasons:plant_fiber', 'minecraft:string'], ('ls:plant_fiber', 'minecraft:string')), (['living_seasons:hide', 'minecraft:leather'], ('ls:hide', 'minecraft:leather')), ('living_seasons:fang', ('ls:fang',)), ('minecraft:stick', ('minecraft:stick',))
TK = ('living_seasons:tusk', ('ls:tusk',))
RECIPES = {'backpack': (['FHF', 'H H', 'HHH'], {'F': FIBER, 'H': HIDE}, 'hide'), 'fang_dagger': (['G', 'F', '/'], {'G': FG, 'F': FIBER, '/': STICK}, 'fang'), 'tusk_club': (['T', 'F', '/'], {'T': TK, 'F': FIBER, '/': STICK}, 'tusk')}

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
            f.append({'function': 'minecraft:enchanted_count_increase', 'enchantment': 'minecraft:looting', 'count': {'type': 'minecraft:uniform', 'min': 0, 'max': 1}})
            pools.append({'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': item, 'functions': f}]})
        write(ls/f'loot_table/entities/{name}.json', {'type': 'minecraft:entity', 'pools': pools, 'random_sequence': f'living_seasons:entities/{name}'})
    def unlock(recipe, item, folder=''):
        write(ls/f'advancement/recipes/{folder}{recipe}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': item}]}, 'trigger': 'minecraft:inventory_changed'},
            'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{recipe}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{recipe}']}})
    for name, (rows, key, by) in RECIPES.items():
        write(ls/f'recipe/{name}.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'key': {k: v[0] for k, v in key.items()}, 'pattern': rows, 'result': {'count': 1, 'id': f'living_seasons:{name}'}})
        unlock(name, [f'living_seasons:{by}', 'minecraft:leather'] if by == 'hide' else f'living_seasons:{by}')
    for kind, tail, time in (('smelting', '', 200), ('smoking', '_from_smoking', 100), ('campfire_cooking', '_from_campfire_cooking', 600)):
        write(ls/f'recipe/cooked_game_meat{tail}.json', {'type': f'minecraft:{kind}', 'category': 'food', 'cookingtime': time, 'experience': 0.35, 'ingredient': 'living_seasons:game_meat', 'result': {'id': 'living_seasons:cooked_game_meat'}})
        unlock('cooked_game_meat' + tail, 'living_seasons:game_meat')
    for n in ('fang', 'tusk'): write(ls/f'tags/item/repairs/{n}.json', {'values': [f'living_seasons:{n}']})
    def add(*new):
        def change(d): d['values'] += [v for v in new if v not in d['values']]
        return change
    merge(DATA/'minecraft/tags/item/meat.json', add('living_seasons:game_meat', 'living_seasons:cooked_game_meat'))
    merge(DATA/'minecraft/tags/item/swords.json', add('living_seasons:fang_dagger', 'living_seasons:tusk_club'))
    def words(d):
        d.update({f'entity.living_seasons.{n}': t for n, t in NAMES.items()}); d.update({f'item.living_seasons.{n}_spawn_egg': t + ' Spawn Egg' for n, t in NAMES.items()}); d.update({f'item.living_seasons.{n}': t for n, t in ITEMS.items()})
        d.update({'key.living_seasons.backpack': 'Put on / take off backpack', 'living_seasons.settings.predators': 'Dangerous animals',
            'living_seasons.settings.predators.tip': 'Dire wolves, sabertooths, cave bears and hyenas hunt in the wild, and mammoths roam the snow. Wolves and hyenas keep away from a campfire and from a torch in your hand. The others do not.',
            'living_seasons.settings.nights': 'Dangerous nights', 'living_seasons.settings.nights.tip': 'More animals hunt after dark and notice you from farther away, and night stalkers come out. A stalker never steps into the light.',
            'subtitles.living_seasons.howl': 'Dire wolf howls', 'subtitles.living_seasons.roar': 'Sabertooth roars', 'subtitles.living_seasons.whisper': 'Night stalker whispers', 'subtitles.living_seasons.laugh': 'Hyena laughs', 'subtitles.living_seasons.trumpet': 'Mammoth trumpets'})
    merge(ASSETS/'lang/en_us.json', words)
    merge(ASSETS/'sounds.json', lambda d: d.update({f'beast.{s}': {'subtitle': f'subtitles.living_seasons.{s}', 'sounds': [f'living_seasons:beast_{s}']} for s in SOUNDS}))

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
    # What is in it is looked after by scripts/backpack.js.
    item('backpack', None, {'minecraft:max_stack_size': 1}, 'equipment')
    for name, drops in LOOT.items():
        pools = []
        for it, least, most in drops:
            it = it if ':' in it else 'ls:' + it
            f = [{'function': 'set_count', 'count': {'min': least, 'max': most}}]
            if it.endswith('game_meat'): f.append({'function': 'furnace_smelt', 'conditions': [{'condition': 'entity_properties', 'entity': 'this', 'properties': {'on_fire': True}}]})
            f.append({'function': 'looting_enchant', 'count': {'min': 0, 'max': 1}})
            pools.append({'rolls': 1, 'entries': [{'type': 'item', 'name': it, 'weight': 1, 'functions': f}]})
        write(BP/f'loot_tables/entities/ls_{name}.json', {'pools': pools})
    for name, (rows, key, by) in RECIPES.items():
        # Each kind of string and of leather needs its own recipe here.
        kinds = [{}]
        for k, v in key.items(): kinds = [{**d, k: {'item': o}} for d in kinds for o in v[1]]
        for i, d in enumerate(kinds):
            tail = f'_{i + 1}' if i else ''
            write(BP/f'recipes/wild/{name}{tail}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': f'ls:{name}{tail}'}, 'tags': ['crafting_table'],
                'unlock': [d[{'hide': 'H', 'fang': 'G', 'tusk': 'T'}[by]]], 'pattern': rows, 'key': d, 'result': {'item': f'ls:{name}', 'count': 1}}})
    write(BP/'recipes/wild/cooked_game_meat.json', {'format_version': '1.20.10', 'minecraft:recipe_furnace': {'description': {'identifier': 'ls:cooked_game_meat'}, 'unlock': [{'item': 'ls:game_meat'}],
        'tags': ['furnace', 'smoker', 'campfire', 'soul_campfire'], 'input': 'ls:game_meat', 'output': 'ls:cooked_game_meat'}})
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'item.ls:{n}': t for n, t in ITEMS.items()}, **{f'entity.ls:{n}.name': t for n, t in NAMES.items()}, **{f'item.spawn_egg.entity.ls:{n}.name': t + ' Spawn Egg' for n, t in NAMES.items()}, 'entity.ls:backpack_store.name': 'Backpack'}
    # This file has Windows line ends.
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))
    bedrock_minds()
    for n in NAMES:
        write(RP/f'entity/wild/{n}.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': f'ls:{n}', 'materials': {'default': 'entity_emissive' if n in GLOWS else 'entity_alphatest'},
            'textures': {'default': f'textures/entity/ls_{n}'}, 'geometry': {'default': f'geometry.ls.{n}'}, 'animations': {'walk': 'animation.ls.beast.walk', 'look': 'animation.common.look_at_target', 'crouch': 'animation.ls.beast.crouch'},
            'scripts': {'animate': ['walk', 'look', {'crouch': "query.property('ls:stalking')"}] if n == 'sabertooth' else ['walk', 'look']},
            'render_controllers': ['controller.render.ls.beast'], 'spawn_egg': {'texture': f'ls_{n}_spawn_egg', 'texture_index': 0}}}})
    swing = lambda ph: [f'math.cos(query.modified_distance_moved * 38.17 + {ph}) * 50 * query.modified_move_speed', 0, 0]
    write(RP/'animations/ls_beasts.animation.json', {'format_version': '1.8.0', 'animations': {
        'animation.ls.beast.walk': {'loop': True, 'bones': {'right_hind_leg': {'rotation': swing(0)}, 'left_hind_leg': {'rotation': swing(180)}, 'right_front_leg': {'rotation': swing(180)}, 'left_front_leg': {'rotation': swing(0)},
            'tail': {'rotation': ['math.sin(query.life_time * 90) * 6', 'math.sin(query.life_time * 130) * 10', 0]},
            'trunk': {'rotation': ['math.sin(query.life_time * 60) * 5', 0, 'math.sin(query.life_time * 45) * 4']}, 'trunk_tip': {'rotation': ['math.sin(query.life_time * 60 - 60) * 9', 0, 0]}}},
        # The game turns a rider along with what it rides, but only 85 degrees, and past 50 a fifth less. This adds what is missing.
        'animation.ls.backpack.worn': {'loop': True, 'bones': {'pack': {'rotation': [0, 'variable.missing', 0]}}},
        'animation.ls.beast.crouch': {'loop': True, 'bones': {'body': {'position': [0, -2.5, 0]}, 'head': {'position': [0, -4, 0]}}}}})
    write(RP/'render_controllers/ls_beasts.render_controllers.json', {'format_version': '1.8.0', 'render_controllers': {'controller.render.ls.beast': {'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.default']}}})
    merge(RP/'sounds/sound_definitions.json', lambda d: d['sound_definitions'].update({f'ls.beast.{s}': {'category': 'hostile', 'max_distance': 64 if s == 'howl' else 48 if s == 'trumpet' else 24, 'sounds': [f'sounds/beasts/beast_{s}']} for s in SOUNDS}))
    def voice(ambient, hurt, death, step, pitch):
        return {'volume': 1, 'pitch': pitch, 'events': {**({'ambient': ambient} if ambient else {}), 'hurt': hurt, 'death': death, 'step': {'sound': step, 'volume': 0.15, 'pitch': 1}}}
    merge(RP/'sounds.json', lambda d: d['entity_sounds']['entities'].update({
        'ls:dire_wolf': voice('mob.wolf.growl', 'mob.wolf.hurt', 'mob.wolf.death', 'mob.wolf.step', [0.6, 0.7]), 'ls:sabertooth': voice(None, 'mob.cat.hit', 'mob.cat.hit', 'mob.wolf.step', [0.45, 0.55]),
        'ls:cave_bear': voice('mob.polarbear.idle', 'mob.polarbear.hurt', 'mob.polarbear.death', 'mob.polarbear.step', [0.7, 0.8]), 'ls:night_stalker': voice('ls.beast.whisper', 'mob.phantom.hurt', 'mob.phantom.death', 'mob.wolf.step', [0.5, 0.65]),
        'ls:hyena': voice('ls.beast.laugh', 'mob.wolf.hurt', 'mob.wolf.death', 'mob.wolf.step', [0.9, 1.05]), 'ls:mammoth': voice('mob.ravager.ambient', 'mob.ravager.hurt', 'ls.beast.trumpet', 'mob.ravager.step', [0.7, 0.8])}))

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
            groups |= {'ls:creeping': {'minecraft:movement': {'value': .16}}, 'ls:leaping': {'minecraft:attack': {'damage': 10}, 'minecraft:timer': {'looping': False, 'time': 1, 'time_down_event': {'event': 'ls:land', 'target': 'self'}}}}
            events['ls:creep'] = change(['ls:creeping'], ['ls:leaping'], set_property={'ls:stalking': True})
            events['ls:run'] = {'remove': {'component_groups': ['ls:creeping']}, 'set_property': {'ls:stalking': False}}
            events['ls:leap'] = change(['ls:leaping'], ['ls:creeping'], set_property={'ls:stalking': False})
            events['ls:land'] = {'remove': {'component_groups': ['ls:leaping']}}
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
        picture(img, ASSETS/f'textures/entity/{name}.png')
        if name in GLOWS:
            shine = Image.new('RGBA', (tw, th))
            for at in eyes:
                shine.putpixel(at, img.getpixel(at))
                # Bedrock lights up what is nearly see-through.
                img.putpixel(at, (*rgb(COLORS[name]['eye']), 3))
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
    java_data(); bedrock_data()
    if '--sounds' in sys.argv: sounds()
