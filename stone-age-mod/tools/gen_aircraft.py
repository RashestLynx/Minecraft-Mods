"""The plane, the helicopter and the bomb that hangs under them, for both editions.
Run: python tools/gen_aircraft.py [java] [bedrock] [--sounds]     (needs Pillow, and numpy and ffmpeg for --sounds; run gen_beasts.py first)"""
import json, math, random, subprocess, sys, tempfile, wave
from pathlib import Path
import gen_beasts as G
import gen_ferals as T
from PIL import ImageDraw
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture, faces, pack, rgb
from gen_camp import draw, noise

LS = DATA/'living_seasons'
PARTS = {'engine': 'Engine', 'propeller': 'Propeller', 'aircraft_wing': 'Aircraft Wing', 'plane_body': 'Plane Body', 'aircraft_tail': 'Aircraft Tail', 'landing_gear': 'Landing Gear', 'aircraft_controls': 'Aircraft Controls', 'bomb_rack': 'Bomb Rack',
    'helicopter_cabin': 'Helicopter Cabin', 'rotor_blade': 'Rotor Blade', 'main_rotor': 'Main Rotor', 'tail_rotor': 'Tail Rotor', 'landing_skids': 'Landing Skids'}
NAMES = {'propeller_plane': 'Plane', 'helicopter': 'Helicopter', **PARTS}
WORDS = {'fuel': 'It needs jet fuel. A refinery makes it out of crude oil', 'wrong': 'This flies on jet fuel. A refinery makes it out of crude oil', 'full': 'The tank is full', 'fueled': 'Fuel: %s%%', 'loaded': '%s loaded. Sneak and use an empty hand to take it off', 'has_bomb': 'There is already a bomb under it',
    'ground': 'Take off first', 'sure': 'Hit again to drop it!', 'away': 'Bomb away! Get out of here!', 'plane': 'Look where you want to fly. Forward: faster. Look up to take off', 'helicopter': 'Jump: up. Look down and go forward: down. Let go to hover',
    'bench': 'Made at this workbench (the finished vehicles last, from their parts):', 'hud': 'Height %s   Speed %s   Fuel %s%%', 'hud_low': 'Height %s   Speed %s   Fuel %s%%   %s: too low, climb to %s', 'hud_bomb': 'Height %s   Speed %s   Fuel %s%%   %s: hit to drop'}

# As people and animals are drawn: ahead is -z, the ground is y=24.
# What fits under them: how wide, high and long. The number of a bomb is its place in here, from 1.
LOADS = {'bomb': (8, 8, 13), 'hbomb': (8, 8, 13), 'mini': (6, 6, 8), 'neutron': (8, 8, 13), 'giant': (10, 9, 20)}
def BOMBS(y):
    def one(n, w, h, l): return (n, None, (0, y, 0), (0, 0, 0), [(n, -w/2, 0, -8, w, h, l), (n + '_nose', 1 - w/2, 1, -10, w - 2, h - 2, 2), (n + '_tail', 1.5 - w/2, 1.5, l - 8, w - 3, h - 3, 4), (n + '_fin', -w/2 - 1, h/2 - .5, l - 7, w + 2, 1, 4), (n + '_fin_up', -.5, -1 if h < 9 else 0, l - 7, 1, h + 2 if h < 9 else h + 1, 4)])
    return [one(n, *v) for n, v in LOADS.items()]
def wheel(n, x, y, z, s): return (n, None, (x, y, z), (0, 0, 0), [('wheel', -1, -s/2, -s/2, 2, s, s)])
PLANE = (256, 256, [
    ('hull', None, (0, 0, 0), (0, 0, 0), [('hull', -6, 2, -22, 12, 12, 36), ('tail', -4, 3, 14, 8, 8, 18), ('engine', -5, 3, -28, 10, 10, 6), ('screen', -5, -4, -17, 10, 6, 1), ('rest', -4, -1, 13, 8, 3, 1), ('fin', -1, -9, 25, 2, 12, 7), ('stabilizer', -14, 4, 26, 28, 1, 7)]),
    ('right_wing', None, (-6, 11, -8), (0, 0, .06), [('wing', -30, 0, -6, 30, 2, 13), ('tip', -34, .5, -5, 4, 1, 11)]),
    ('left_wing', None, (6, 11, -8), (0, 0, -.06), [('wing', 0, 0, -6, 30, 2, 13), ('tip', 30, .5, -5, 4, 1, 11)]),
    ('propeller', None, (0, 8, -28.5), (0, 0, 0), [('spinner', -1.5, -1.5, -2, 3, 3, 3), ('blade', -14, -1.5, -1, 28, 3, 1), ('blade_up', -1.5, -14, -1, 3, 28, 1)]),
    ('gear', None, (0, 0, 0), (0, 0, 0), [('strut', -8, 13, -13, 1, 9, 2), ('strut', 7, 13, -13, 1, 9, 2), ('skid', -.5, 11, 28, 1, 10, 2)]),
    wheel('right_wheel', -9, 21.5, -12, 5), wheel('left_wheel', 9, 21.5, -12, 5), wheel('tail_wheel', 0, 22.5, 29, 3), *BOMBS(14)])
HELI = (256, 256, [
    ('cabin', None, (0, 0, 0), (0, 0, 0), [('cabin', -9, -12, -16, 18, 26, 24), ('top', -5, -17, -8, 10, 5, 16), ('panel', -8, 5, -15, 16, 8, 3), ('bench', -8, -3, 5, 16, 16, 2), ('mast', -1, -21, -1, 2, 4, 2), ('boom', -3, -9, 8, 6, 6, 30), ('hfin', -1, -17, 33, 2, 14, 6), ('hstab', -8, -7, 30, 16, 1, 5)]),
    ('rotor', None, (0, -21, 0), (0, 0, 0), [('hub', -2, -1.5, -2, 4, 2, 4), ('rblade', -36, -1, -1.5, 72, 1, 3), ('rblade_across', -1.5, -1, -36, 3, 1, 72)]),
    ('tail_rotor', None, (2, -12, 36), (0, 0, 0), [('trotor', -1, -8, -1, 1, 16, 2), ('trotor_across', -1, -1, -8, 1, 2, 16)]),
    ('skids', None, (0, 0, 0), (0, 0, 0), [('skid_bar', s*10 - 1, 22.5, -17, 2, 1.5, 30) for s in (-1, 1)] + [('skid_leg', s*9 - .5, 13, z, 1, 10, 2) for s in (-1, 1) for z in (-11, 3)]), *BOMBS(14)])
MODELS = {'propeller_plane': PLANE, 'helicopter': HELI, 'falling_bomb': (128, 128, BOMBS(8))}

CREAM, RED, STEEL, DARK, WOOD, OLIVE, TIRE = (222, 212, 184), (178, 52, 40), (128, 130, 134), (58, 60, 66), (140, 98, 56), (92, 104, 66), (38, 38, 42)
def color(part, side, i, j, fw, fh, rnd):
    """One pixel of a side of a part, seen from outside."""
    rim = i in (0, fw - 1) or j in (0, fh - 1); rivet = (i + j) % 4 == 0
    if part.split('_')[0] in LOADS:
        kind = part.split('_')[0]; base, band = {'bomb': ((84, 96, 72), (222, 184, 54)), 'hbomb': ((150, 44, 40), (222, 184, 54)), 'mini': ((84, 96, 72), (178, 52, 40)), 'neutron': ((150, 154, 160), (74, 150, 220)), 'giant': ((58, 60, 66), (222, 184, 54))}[kind]
        if 'nose' in part: return band if kind in ('mini', 'neutron') else (214, 178, 52)
        if 'fin' in part or 'tail' in part: return RED if kind == 'giant' else DARK
        along = j if side in ('up', 'down') else i
        if side in ('north', 'south'): return base
        if along in (4, 5) or kind == 'giant' and along in (14, 15): return band
        return G.rgb('#8fe04a') if side in ('east', 'west') and along in ((6, 7) if kind == 'mini' else (8, 9)) and j in ((2, 3) if kind == 'mini' else (3, 4)) else base
    if part == 'wheel': return STEEL if side in ('east', 'west') and not rim else TIRE
    if part in ('strut', 'skid', 'mast', 'hub', 'spinner', 'skid_bar', 'skid_leg'): return RED if part == 'spinner' else DARK
    if part.startswith('blade'): return (222, 184, 54) if min(i if fw > fh else j, (fw - 1 - i) if fw > fh else (fh - 1 - j)) < 2 and max(fw, fh) > 20 else WOOD
    if part.startswith(('rblade', 'trotor')): return (222, 184, 54) if min(i if fw > fh else j, (fw - 1 - i) if fw > fh else (fh - 1 - j)) < 3 and max(fw, fh) > 12 else (70, 72, 78)
    if part == 'screen': return None if not rim and side in ('north', 'south') else STEEL
    if part == 'panel': return (232, 232, 224) if side == 'south' and j in (2, 3, 4) and i % 5 in (1, 2, 3) else DARK
    if part in ('rest', 'bench'): return (120, 70, 44)
    if part == 'engine': return DARK if side == 'north' and (i // 2 + j // 2) % 2 else STEEL
    if part == 'hull':
        if side == 'up' and 2 <= i <= fw - 3 and (3 <= j - fh*.18 <= 26): return (64, 46, 34)
        if side in ('east', 'west') and 5 <= j <= 6: return RED
        return tuple(int(c*.9) for c in CREAM) if rim or rivet and j == 1 else CREAM
    if part in ('tail', 'wing', 'stabilizer', 'tip', 'fin'):
        if part in ('fin', 'tip') or part == 'tail' and side in ('east', 'west') and j == 3: return RED
        return tuple(int(c*.9) for c in CREAM) if rim or part == 'wing' and i % 10 == 5 else CREAM
    dark = tuple(int(c*.8) for c in OLIVE)
    if part == 'cabin':
        glass = side == 'north' and 2 <= j <= 17 and 1 <= i <= fw - 2 or side in ('east', 'west') and 3 <= j <= 15 and (2 <= i <= 10 or 13 <= i <= 21)
        if glass:
            edge = i in (1, fw - 2) or j in (2, 17) if side == 'north' else j in (3, 15) or i in (2, 10, 13, 21)
            return (74, 80, 88) if edge else (196, 226, 236) if i + j in (8, 10) and j < 8 else None
        if side in ('east', 'west') and j == 19: return (222, 184, 54)
        return dark if rim or side in ('east', 'west') and i in (11, 12) else OLIVE
    if part == 'top' and side in ('north', 'south'): return DARK if j % 2 else STEEL
    return (222, 184, 54) if part == 'boom' and side in ('east', 'west') and i in (12, 13) else dark if rim else OLIVE

def skins():
    for name, (tw, th, parts) in MODELS.items():
        uv, rnd, img = pack(parts, tw, th), random.Random(name), Image.new('RGBA', (tw, th))
        for (part, w, h, d), (u, v) in uv.items():
            for side, (x0, y0, fw, fh) in faces(u, v, w, h, d).items():
                for j in range(fh):
                    for i in range(fw):
                        c = color(part, side, i, j, fw, fh, rnd)
                        if c: img.putpixel((x0 + i, y0 + j), noise(rnd, c, 5))
        picture(img, ASSETS/f'textures/entity/{name}.png', RP/f'textures/entity/ls_{name}.png')

ICONS = {'propeller_plane': """
................
................
..d.............
..d..........rr.
..d.........rRr.
.dgg..ss...rRr..
.dgGcs..s.ccc...
.sggccccccccc...
.dgGccrrrrcc....
.dggcccccc......
..d.wwwwwww.....
..d..wWWWWWww...
..d.kk..WWWWw...
...ktk..........
....k...........
................""", 'helicopter': """
................
.yddddddddddddy.
.......k........
.....oooo.......
...oooooooo...yk
..obbobbooo..k..
.obbbobboooooOo.
.obbbobbooOOOooy
.oooooooooo..k..
.oyyyyyyyyo.....
..OOOOOOOO......
...k....k.......
...k....k.......
.kkkkkkkkkk.....
................
................""", 'engine': """
................
.......kk.......
......kssk......
..kk..kddk..kk..
.kssk.kssk.kssk.
.kddskkddkksddk.
..kssdksskdssk..
....kkgggGkk....
....ksgyyGsk....
....kkgyyGkk....
..kssdkGGkdssk..
.kddskkddkksddk.
.kssk.kssk.kssk.
..kk..kddk..kk..
......kssk......
.......kk......."""}
INKS = dict(c='#ded4b8', s='#8a8c90', d='#5a5c62', g='#9a9ca0', G='#6e7076', r='#b23428', R='#d2503e', w='#c9bf9f', W='#ded4b8', k='#33343a', t='#808286', y='#deb836', o='#5c6842', O='#46502f', b='#bfe0ea')
def part(*what):
    """An icon out of lines and boxes: (kind, points, color)."""
    img = Image.new('RGBA', (16, 16)); d = ImageDraw.Draw(img)
    for kind, at, c in what: getattr(d, kind)(at, fill=(*rgb(c), 255))
    # A darker edge below and to the right, as the game's own have it.
    for y in range(16):
        for x in range(16):
            q = img.getpixel((x, y))
            if q[3] and (x == 15 or y == 15 or not img.getpixel((x, min(15, y + 1)))[3] or not img.getpixel((min(15, x + 1), y))[3]): img.putpixel((x, y), (*(int(v*.68) for v in q[:3]), 255))
    return img
def icons():
    a, A, k, w, o, y, r = '#cfd3d8', '#aab0b8', '#4a4c54', '#a87644', '#66774a', '#deb836', '#b23428'
    return {**{n: draw(v, INKS) for n, v in ICONS.items()},
        'propeller': part(('polygon', [(2, 2), (4, 1), (8, 7), (6, 9)], w), ('polygon', [(8, 7), (10, 6), (14, 13), (12, 14)], w), ('point', [(2, 2), (3, 2), (13, 13), (12, 13)], y), ('rectangle', [6, 6, 9, 9], r)),
        'aircraft_wing': part(('polygon', [(1, 12), (12, 1), (15, 4), (4, 15)], '#ded4b8'), ('line', [(4, 10), (6, 12)], '#b9ae90'), ('line', [(8, 6), (10, 8)], '#b9ae90'), ('polygon', [(12, 1), (13, 1), (15, 3), (14, 5)], r)),
        'plane_body': part(('polygon', [(1, 6), (9, 5), (15, 7), (15, 9), (9, 11), (1, 11)], '#ded4b8'), ('rectangle', [4, 5, 8, 6], '#4a3426'), ('line', [(1, 8), (14, 8)], r)),
        'aircraft_tail': part(('polygon', [(1, 9), (11, 8), (11, 11), (1, 12)], '#ded4b8'), ('polygon', [(9, 8), (12, 2), (14, 2), (14, 9)], r), ('line', [(8, 11), (15, 11)], '#c9bf9f')),
        'landing_gear': part(('line', [(4, 9), (7, 3)], A), ('line', [(11, 9), (8, 3)], A), ('line', [(6, 3), (9, 3)], a), ('rectangle', [2, 9, 5, 13], k), ('rectangle', [10, 9, 13, 13], k), ('point', [(3, 11), (4, 11), (11, 11), (12, 11)], a)),
        'aircraft_controls': part(('rectangle', [1, 2, 14, 8], k), ('rectangle', [2, 3, 5, 6], '#e8e8e0'), ('rectangle', [7, 3, 10, 6], '#e8e8e0'), ('point', [(3, 4), (4, 5), (8, 5), (9, 4)], r), ('point', [(12, 4)], y), ('point', [(12, 6)], '#6fce4a'), ('line', [(7, 9), (7, 13)], A), ('line', [(5, 13), (10, 13)], k)),
        'bomb_rack': part(('rectangle', [1, 3, 14, 5], A), ('rectangle', [3, 6, 4, 11], k), ('rectangle', [11, 6, 12, 11], k), ('line', [(5, 11), (6, 11)], k), ('line', [(9, 11), (10, 11)], k), ('point', [(7, 4), (8, 4)], y)),
        'helicopter_cabin': part(('polygon', [(1, 9), (4, 3), (13, 3), (14, 5), (14, 12), (3, 12)], o), ('polygon', [(3, 8), (5, 5), (7, 5), (7, 8)], '#bfe0ea'), ('rectangle', [9, 5, 12, 8], '#bfe0ea'), ('line', [(3, 11), (13, 11)], y)),
        'rotor_blade': part(('polygon', [(1, 13), (12, 2), (14, 4), (3, 15)], '#6e7178'), ('polygon', [(12, 2), (13, 1), (15, 3), (14, 4)], y), ('rectangle', [1, 13, 3, 14], k)),
        'main_rotor': part(('line', [(1, 1), (14, 14)], '#6e7178'), ('line', [(2, 1), (14, 13)], '#7c7f86'), ('line', [(14, 1), (1, 14)], '#6e7178'), ('line', [(13, 1), (1, 13)], '#7c7f86'), ('point', [(1, 1), (14, 14), (14, 1), (1, 14)], y), ('rectangle', [6, 6, 9, 9], k)),
        'tail_rotor': part(('rectangle', [7, 2, 8, 13], '#7c7f86'), ('rectangle', [2, 7, 13, 8], '#7c7f86'), ('point', [(7, 2), (8, 2), (7, 13), (8, 13), (2, 7), (2, 8), (13, 7), (13, 8)], y), ('rectangle', [6, 6, 9, 9], r)),
        'landing_skids': part(('line', [(4, 3), (3, 10)], A), ('line', [(11, 3), (12, 10)], A), ('line', [(4, 3), (11, 3)], a), ('rectangle', [1, 10, 14, 11], k), ('point', [(0, 9), (0, 10)], k))}

# At the workbench: pattern, its letters for Java and for Bedrock. The last two are put together from the parts.
S, I, A = ('living_seasons:steel_ingot', 'ls:steel_ingot'), ('minecraft:iron_ingot',)*2, ('living_seasons:aluminum_ingot', 'ls:aluminum_ingot')
L, R, X = ('minecraft:leather',)*2, ('minecraft:redstone',)*2, ('minecraft:glass_pane',)*2
W, own = ('#minecraft:planks', '#minecraft:planks'), lambda n: (f'living_seasons:{n}', f'ls:{n}')
RECIPES = {'engine': (['SPS', 'PBP', 'URU'], {'S': S, 'U': own('rubber'), 'P': ('minecraft:piston',)*2, 'B': own('battery'), 'R': R}), 'propeller': (['W  ', ' S ', '  W'], {'W': W, 'S': S}), 'aircraft_wing': (['AAA', 'WWW'], {'A': A, 'W': W}),
    'plane_body': (['AAA', 'ALA', 'AAA'], {'A': A, 'L': L}), 'aircraft_tail': (['  A', 'AAA'], {'A': A}), 'landing_gear': (['SIS', 'U U'], {'S': S, 'I': I, 'U': own('rubber')}), 'aircraft_controls': (['XCX', 'RSR'], {'X': X, 'C': ('minecraft:compass',)*2, 'R': R, 'S': S}),
    'bomb_rack': (['SSS', 'I I'], {'S': S, 'I': I}), 'helicopter_cabin': (['XXX', 'XLA', 'AAA'], {'X': X, 'L': L, 'A': A}), 'rotor_blade': (['SAA'], {'S': S, 'A': A}), 'main_rotor': (['B B', ' S ', 'B B'], {'B': own('rotor_blade'), 'S': S}),
    'tail_rotor': (['A', 'S', 'A'], {'A': A, 'S': S}), 'landing_skids': (['I I', 'SSS'], {'I': I, 'S': S}),
    'propeller_plane': (['EPR', 'WBW', 'GTC'], {'E': own('engine'), 'P': own('propeller'), 'R': own('bomb_rack'), 'W': own('aircraft_wing'), 'B': own('plane_body'), 'G': own('landing_gear'), 'T': own('aircraft_tail'), 'C': own('aircraft_controls')}),
    'helicopter': (['EMR', 'OKC', 'TS '], {'E': own('engine'), 'M': own('main_rotor'), 'R': own('bomb_rack'), 'O': own('tail_rotor'), 'K': own('helicopter_cabin'), 'C': own('aircraft_controls'), 'T': own('aircraft_tail'), 'S': own('landing_skids')})}
BENCH, TABLE = 'vehicle_workbench', (['SSS', 'WCW', 'S S'], {'S': S, 'W': W, 'C': ('minecraft:crafting_table',)*2})
BENCH_SHAPE = [(0, 11, 0, 16, 13, 16, 'air_steel'), (1, 0, 1, 3, 11, 3, 'air_dark'), (13, 0, 1, 15, 11, 3, 'air_dark'), (1, 0, 13, 3, 11, 15, 'air_dark'), (13, 0, 13, 15, 11, 15, 'air_dark'), (2, 3, 2, 14, 4, 14, 'air_steel'),
    (1, 13, 2, 10, 13.2, 11, 'air_plan'), (11, 13, 9, 15, 15.5, 14, 'air_red'), (12, 15.5, 11, 14, 16, 12, 'air_dark'), (11.5, 13, 3, 14.5, 13.6, 4, 'rough_bark'), (11.5, 13, 6, 14.5, 13.6, 6.8, 'air_dark'), (4, 4, 4, 9, 8, 9, 'air_dark'), (5, 4, 9, 8, 7, 12, 'air_red')]

def bench():
    T.dots('air_steel', [(150, 154, 160), (138, 142, 148), (162, 166, 172)], lambda x, y, r: (y + r.randint(0, 1)) % 3)
    T.dots('air_dark', [(62, 64, 70), (54, 56, 62), (72, 74, 80)], lambda x, y, r: r.randint(0, 2))
    T.dots('air_red', [(172, 48, 38), (156, 40, 32), (188, 60, 48)], lambda x, y, r: r.randint(0, 2))
    lines = {(x, 6) for x in range(2, 9)} | {(5, y) for y in range(3, 11)} | {(4, 10), (6, 10), (2, 5), (8, 5)}
    T.dots('air_plan', [(48, 92, 160), (54, 100, 170), (226, 236, 246)], lambda x, y, r: 2 if (x, y) in lines else (x + y) % 2)

def java():
    G.java_shapes(MODELS.items(), 'AircraftShapes', 'gen_aircraft')
    for n in NAMES:
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
        write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}})
        rows, keys = RECIPES[n]
        write(LS/f'recipe/{n}.json', {'type': 'living_seasons:vehicle_building', 'category': 'misc', 'pattern': rows, 'key': {k: v[0] for k, v in keys.items()}, 'result': {'count': 1, 'id': f'living_seasons:{n}'}})
    T.model(BENCH, BENCH_SHAPE)
    write(ASSETS/f'blockstates/{BENCH}.json', {'variants': {f'facing={d}': {'model': f'living_seasons:block/{BENCH}', **({'y': y} if y else {})} for d, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    write(ASSETS/f'items/{BENCH}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:block/{BENCH}'}})
    write(LS/f'loot_table/blocks/{BENCH}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'living_seasons:{BENCH}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    merge(DATA/'minecraft/tags/block/mineable/pickaxe.json', lambda d: d['values'].append(f'living_seasons:{BENCH}') if f'living_seasons:{BENCH}' not in d['values'] else None)
    write(LS/f'recipe/{BENCH}.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'key': {k: v[0] for k, v in TABLE[1].items()}, 'pattern': TABLE[0], 'result': {'count': 1, 'id': f'living_seasons:{BENCH}'}})
    write(LS/f'advancement/recipes/{BENCH}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': S[0]}]}, 'trigger': 'minecraft:inventory_changed'},
        'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{BENCH}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{BENCH}']}})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({**{f'item.living_seasons.{n}': t for n, t in NAMES.items()}, f'block.living_seasons.{BENCH}': 'Vehicle Workbench', f'container.living_seasons.{BENCH}': 'Vehicle Workbench', 'entity.living_seasons.propeller_plane': 'Plane', 'entity.living_seasons.helicopter': 'Helicopter', 'entity.living_seasons.falling_bomb': 'Falling Bomb',
        'subtitles.living_seasons.propeller': 'Propeller hums', 'subtitles.living_seasons.rotor': 'Rotor beats', 'subtitles.living_seasons.bomb_falls': 'Bomb whistles', **{f'living_seasons.aircraft.{k}': v for k, v in WORDS.items()}}))
    merge(ASSETS/'sounds.json', lambda d: d.update({n: {'subtitle': f'subtitles.living_seasons.{n}', 'sounds': [f'living_seasons:{n}']} for n in SOUNDS}))

def bedrock():
    for n in MODELS:
        G.MODELS[n] = MODELS[n]; G.bedrock_shape(n); p = RP/f'models/entity/ls_{n}.geo.json'
        merge(p, lambda d: d['minecraft:geometry'][0]['description'].update({'visible_bounds_width': 8, 'visible_bounds_height': 6}))
    # The nose goes up and down and the wings lean; what turns, turns faster under power.
    spin = lambda axis, fast: {'rotation': [f"q.property('ls:runs') ? math.mod(q.life_time * {fast}, 360) : 0" if a == axis else 0 for a in 'xyz']}
    for n, turns in {'propeller_plane': {'propeller': spin('z', 1700)}, 'helicopter': {'rotor': spin('y', 1300), 'tail_rotor': spin('x', 1900)}}.items():
        merge(RP/f'models/entity/ls_{n}.geo.json', lambda d: put_root(d))
        write(RP/f'animations/ls_{n}.animation.json', {'format_version': '1.8.0', 'animations': {f'animation.ls.{n}.flies': {'loop': True, 'bones': {'all': {'rotation': ['v.pitch', 0, 'v.roll']}, **turns}}}})
    see = [{'*': True}, *({n: f"q.property('ls:bomb') == {i}"} for i, n in enumerate(LOADS, 1))]
    write(RP/'render_controllers/ls_aircraft.render_controllers.json', {'format_version': '1.8.0', 'render_controllers': {'controller.render.ls.aircraft': {'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.default'], 'part_visibility': see}}})
    for n in MODELS:
        flies = n != 'falling_bomb'
        write(RP/f'entity/wild/{n}.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': f'ls:{n}', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': f'textures/entity/ls_{n}'}, 'geometry': {'default': f'geometry.ls.{n}'},
            **({'animations': {'flies': f'animation.ls.{n}.flies'}, 'scripts': {'initialize': ['v.pitch = 0;', 'v.roll = 0;'], 'pre_animation': ["v.pitch = math.lerp(v.pitch, q.property('ls:pitch'), math.min(1, q.delta_time * 9));", "v.roll = math.lerp(v.roll, q.property('ls:roll'), math.min(1, q.delta_time * 9));"], 'animate': ['flies']}} if flies else {}), 'render_controllers': ['controller.render.ls.aircraft']}}})
        props = {'ls:bomb': {'type': 'int', 'range': [0, len(LOADS)], 'default': 0, 'client_sync': True}, **({'ls:runs': {'type': 'bool', 'default': False, 'client_sync': True}, 'ls:pitch': {'type': 'float', 'range': [-90.0, 90.0], 'default': 0.0, 'client_sync': True}, 'ls:roll': {'type': 'float', 'range': [-60.0, 60.0], 'default': 0.0, 'client_sync': True}} if flies else {})}
        seats = {'propeller_plane': [[0, .25, .62], [0, .25, -.3]], 'helicopter': [[0, .28, .45], [0, .28, -.15]]}.get(n)
        parts = {'minecraft:type_family': {'family': ['inanimate', 'ls_aircraft' if flies else 'ls_bomb']}, 'minecraft:health': {'value': 20, 'max': 20}, 'minecraft:collision_box': {'width': 1.8 if flies else .6, 'height': 1.5 if n == 'propeller_plane' else 2.2 if flies else .6},
            'minecraft:physics': {'has_gravity': False}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:persistent': {}, 'minecraft:breathable': {'breathes_water': True}, 'minecraft:fire_immune': {}, 'minecraft:knockback_resistance': {'value': 1},
            'minecraft:damage_sensor': {'triggers': [{'on_damage': {'filters': {'test': 'is_family', 'subject': 'other', 'value': 'player'}}, 'deals_damage': 'no'}, {'cause': 'all', 'deals_damage': 'no'}]}, 'minecraft:conditional_bandwidth_optimization': {}}
        if seats: parts['minecraft:rideable'] = {'seat_count': 2, 'family_types': ['player', 'ls_worker', 'wolf'], 'interact_text': 'action.interact.mount', 'seats': [{'position': q, 'third_person_camera_radius': 10} for q in seats]}; parts['minecraft:variable_max_auto_step'] = {'base_value': 1.0625, 'controlled_value': 1.0625, 'jump_prevented_value': 1.0625}
        write(BP/f'entities/wild/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': f'ls:{n}', 'is_spawnable': False, 'is_summonable': True, 'properties': props}, 'components': parts}})
    for n in NAMES:
        write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'items'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 16 if n in PARTS else 1}}})
        recipe(n, *RECIPES[n], BENCH)
    recipe(BENCH, *TABLE, 'crafting_table')
    T.geo(BENCH, {'bench': BENCH_SHAPE}); stuff = {t: {'texture': f'ls_{t}', 'render_method': 'alpha_test'} for t in sorted({b[6] for b in BENCH_SHAPE})}
    write(BP/f'blocks/{BENCH}.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': f'ls:{BENCH}', 'menu_category': {'category': 'items'}, 'traits': {'minecraft:placement_direction': {'enabled_states': ['minecraft:cardinal_direction'], 'y_rotation_offset': 180}}},
        'components': {'minecraft:geometry': f'geometry.ls.{BENCH}', 'minecraft:material_instances': {'*': stuff['air_steel'], **stuff}, 'minecraft:display_name': f'tile.ls:{BENCH}.name', 'minecraft:light_dampening': 0, 'minecraft:destructible_by_mining': {'seconds_to_destroy': 2.5}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 6}, 'minecraft:map_color': '#969aa0',
            'minecraft:crafting_table': {'table_name': 'Vehicle Workbench', 'crafting_tags': ['crafting_table', BENCH]}},
        'permutations': [{'condition': f"q.block_state('minecraft:cardinal_direction') == '{d}'", 'components': {'minecraft:transformation': {'rotation': [0, y, 0]}}} for d, y in (('north', 0), ('west', 90), ('south', 180), ('east', -90))]}})
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in stuff if t[:3] == 'air'})); merge(RP/'blocks.json', lambda d: d.update({f'ls:{BENCH}': {'sound': 'metal'}}))
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in NAMES}))
    merge(RP/'sounds/sound_definitions.json', lambda d: d['sound_definitions'].update({f'ls.{n}': {'category': 'neutral', 'min_distance': 24, 'max_distance': 96, 'sounds': [f'sounds/aircraft/{n}']} for n in SOUNDS}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'item.ls:{n}': t for n, t in NAMES.items()}, f'tile.ls:{BENCH}.name': 'Vehicle Workbench', 'entity.ls:propeller_plane.name': 'Plane', 'entity.ls:helicopter.name': 'Helicopter', 'entity.ls:falling_bomb.name': 'Falling Bomb'}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))
    write(BP/'scripts/flightwords.js', '/** Written by tools/gen_aircraft.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n')

def recipe(n, rows, keys, at):
    key = {k: {'tag': v[1][1:]} if v[1][0] == '#' else {'item': v[1]} for k, v in keys.items()}
    write(BP/f'recipes/wild/{n}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': f'ls:{n}'}, 'tags': [at], 'pattern': rows, 'key': key, 'unlock': [key[rows[-1].strip()[0]]], 'result': {'item': f'ls:{n}', 'count': 1}}})

def put_root(d):
    bones = d['minecraft:geometry'][0]['bones']
    if bones[0]['name'] == 'all': return
    for b in bones: b.setdefault('parent', 'all')
    bones.insert(0, {'name': 'all', 'pivot': [0, 14, 0]})

SOUNDS = ('propeller', 'rotor', 'bomb_falls')
def sounds():
    import numpy as np
    r, rate = np.random.default_rng(4), 44100
    def soft(x, n): return np.convolve(np.concatenate([x[-n:], x, x[:n]]), np.ones(n)/n, 'same')[n:-n]
    def save(n, x):
        with tempfile.TemporaryDirectory() as t:
            w = wave.open(t + '/a.wav', 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate); w.writeframes((np.clip(x/np.abs(x).max(), -1, 1)*26000).astype('<i2').tobytes()); w.close()
            for out in (ASSETS/f'sounds/{n}.ogg',) if n[-4:] != '_bit' else (RP/f'sounds/aircraft/{n[:-4]}.ogg',):
                out.parent.mkdir(parents=True, exist_ok=True); subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', t + '/a.wav', '-c:a', 'libvorbis', '-q:a', '3', str(out)], check=True)
    # Whole beats in two seconds, so that they can go round and round.
    t = np.arange(2*rate)/rate; hiss = r.standard_normal(len(t))
    hum = sum(np.sin(2*np.pi*70*k*t + k)*a for k, a in ((1, 1), (2, .7), (3, .45), (4, .25), (6, .15)))
    save('propeller', hum*(.75 + .25*np.sin(2*np.pi*23*t)) + soft(hiss, 12)*.9)
    # Bedrock leaves a sound where it began, so there it comes in short pieces that run into one another.
    def bit(n, x): save(n + '_bit', x[:int(.72*rate)]*np.clip(np.minimum(t[:int(.72*rate)], .72 - t[:int(.72*rate)])/.12, 0, 1))
    bit('propeller', hum*(.75 + .25*np.sin(2*np.pi*23*t)) + soft(hiss, 12)*.9)
    beat = np.exp(-((t*9) % 1)*5)
    save('rotor', soft(hiss, 60)*beat*9 + np.sin(2*np.pi*48*t)*beat*1.1 + soft(hiss, 8)*.18)
    bit('rotor', soft(hiss, 60)*beat*9 + np.sin(2*np.pi*48*t)*beat*1.1 + soft(hiss, 8)*.18)
    # The car: eight dull beats for every turn of the motor.
    motor = sum(np.sin(2*np.pi*42*k*t + k*k)*a for k, a in ((1, 1), (2, .8), (3, .5), (5, .3), (7, .15)))*(.6 + .4*np.sin(2*np.pi*21*t)) + soft(hiss, 24)*1.4
    save('car_engine', motor); bit('car_engine', motor)
    t = np.arange(int(3.5*rate))/rate; f = 1500 - 260*t
    save('bomb_falls', np.sin(2*np.pi*np.cumsum(f)/rate)*np.minimum(1, t*2)*np.minimum(1, (3.5 - t)*4) + r.standard_normal(len(t))*.03); (RP/'sounds/aircraft/bomb_falls.ogg').write_bytes((ASSETS/'sounds/bomb_falls.ogg').read_bytes())

if __name__ == '__main__':
    what = [a for a in sys.argv[1:] if a[0] != '-'] or ['java', 'bedrock']
    skins()
    bench()
    for n, img in icons().items(): picture(img, ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
    if 'java' in what: java()
    if 'bedrock' in what: bedrock()
    if '--sounds' in sys.argv: sounds()
