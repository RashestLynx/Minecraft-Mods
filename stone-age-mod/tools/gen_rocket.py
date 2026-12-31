"""The rocket, the moon, the space suit and the moon base, for both editions.
Run: python tools/gen_rocket.py [--sounds]     (after gen_aircraft.py and gen_desert.py, whose workbench and drawing it uses; numpy and ffmpeg for --sounds)"""
import json, math, random, subprocess, sys, tempfile, wave
import gen_aircraft as A
import gen_beasts as G
import gen_desert as D
import gen_ferals as T
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture, rgb
from gen_camp import noise
LS = DATA/'living_seasons'

PARTS = {'rocket_nose': 'Rocket Nose Cone', 'rocket_hull': 'Rocket Hull', 'rocket_tank': 'Rocket Fuel Tank', 'rocket_engine': 'Rocket Engine', 'rocket_fins': 'Rocket Fins'}
SUIT = {'space_helmet': 'Space Helmet', 'space_chestplate': 'Space Suit', 'space_leggings': 'Space Suit Pants', 'space_boots': 'Moon Boots'}
ITEMS = {**PARTS, 'rocket': 'Rocket', 'rocket_fuel': 'Can of Rocket Fuel', 'air_tank': 'Suit Air Tank', 'satellite': 'Satellite', **SUIT}
GROUND = {'moon_dust': 'Moon Dust', 'dark_moon_dust': 'Dark Moon Dust', 'moon_rock': 'Moon Rock', 'moon_ice': 'Moon Ice', 'moon_titanium_ore': 'Moon Titanium Ore', 'moon_iron_ore': 'Moon Iron Ore', 'moon_aluminum_ore': 'Moon Aluminum Ore', 'moon_silicon_ore': 'Moon Silicon Ore'}
BASE = {'launch_pad': 'Launch Pad', 'hull_panel': 'Hull Panel', 'hull_window': 'Hull Window', 'airlock_door': 'Airlock Door', 'oxygenator': 'Oxygenator', 'solar_panel': 'Solar Panel', 'power_cell': 'Power Cell', 'oxygen_tether': 'Oxygen Tether'}
BLOCKS = {**GROUND, **BASE}
DROPS = {'moon_titanium_ore': 'raw_titanium', 'moon_iron_ore': 'minecraft:raw_iron', 'moon_aluminum_ore': 'raw_aluminum', 'moon_silicon_ore': 'silicon'}
WORDS = {'fuel': 'It needs two cans of rocket fuel for one flight. Use a can of jet fuel on an oxygenator to make it', 'wrong': 'This flies on rocket fuel. Use a can of jet fuel on an oxygenator to make it', 'full': 'The tank is full', 'fueled': 'Rocket fuel: %s of 4 cans. One flight takes two',
    'ready': 'Rocket fuel: %s of 4 cans. Jump to launch!', 'roof': 'Something is in the way above the rocket', 'where': 'The rocket only flies between Earth and the moon', 'nosuit': 'Put on a full space suit and bring a filled air tank first! There is no air up there. Jump again to go anyway',
    'count': 'Launch in %s', 'liftoff': 'Liftoff!', 'rise': 'Height %s   Speed %s', 'land': 'Landing. Height %s   Speed %s', 'loaded': 'Satellites on board: %s of 4. Fly up, or sneak and use an empty hand on the rocket to launch it without you', 'sat_full': 'There are already four satellites on board', 'orbit': 'Satellites in orbit: %s. GPS works now! Autopilot needs four', 'orbit_all': 'Satellites in orbit: %s. GPS and autopilot work!', 'alone': 'Load satellites first, then it can launch without you', 'moon': 'Welcome to the moon', 'earth': 'Welcome home',
    'low': 'Oxygen is low: %s%%. Go back to your base or the rocket!', 'empty': 'Out of oxygen!', 'vacuum': 'There is no air here! Get into a suit, a sealed room or the rocket', 'nofire': 'Nothing burns without air', 'nogrow': 'Nothing grows without air', 'noair': 'Its engine needs air to run',
    'status': 'Oxygen %s%%   Power %s%%   %s', 'sealed': 'Room sealed: %s blocks of air', 'open': 'No sealed room. Close it in with hull panels and an airlock', 'unpowered': 'No power! Put solar panels or a charged power cell within 8 blocks', 'dry': 'No oxygen! Use moon ice on it', 'earthly': 'Fills air tanks and makes rocket fuel here',
    'leak': 'The air is leaking out!', 'tank': 'Air tank filled', 'more_ice': 'It takes two moon ice worth of oxygen to make rocket fuel out of ice', 'iced': 'It is full of ice', 'pad': 'Launch pad ready. A rocket that comes back lands right on it', 'pad_part': 'Lay these three by three, and they become a pad that rockets land on', 'cell': 'Power cell: %s%%', 'sun': 'Making power', 'dark': 'No sun, no power', 'tether_on': 'Carries oxygen and power', 'tether_off': 'Not connected to a running oxygenator within 8 blocks', 'bed': 'You can only rest here. A night on the moon lasts four days'}

# ---------------------------------------------------------------- the rocket. As people are drawn: ahead is -z, the ground is y=24.
ROCKET = (256, 256, [
    ('hull', None, (0, 0, 0), (0, 0, 0), [('hull', -14, -88, -14, 28, 92, 28), ('cone', -11, -102, -11, 22, 14, 22), ('cone_up', -7, -114, -7, 14, 12, 14), ('tip', -2, -124, -2, 4, 10, 4), ('skirt', -9, 4, -9, 18, 5, 18), ('bell', -11, 9, -11, 22, 7, 22)]),
    ('fins', None, (0, 0, 0), (0, 0, 0), [q for s in (-1, 1) for q in (('fin_x', 14 if s > 0 else -26, -14, -1, 12, 34, 2), ('foot', s*24 - 2, 20, -2, 4, 4, 4), ('fin_z', -1, -14, 14 if s > 0 else -26, 2, 34, 12), ('foot', -2, 20, s*24 - 2, 4, 4, 4))]),
    ('flame', None, (0, 15, 0), (0, 0, 0), [('fire', -7, 0, -7, 14, 22, 14), ('fire_low', -4, 22, -4, 8, 18, 8)])])
WHITE, BLACK, RED, STEEL, DARK, GOLD = (232, 234, 238), (44, 46, 52), (186, 48, 38), (142, 146, 154), (72, 74, 82), (214, 168, 62)
def color(part, side, i, j, fw, fh, rnd):
    rim = i in (0, fw - 1) or j in (0, fh - 1); flat = side in ('up', 'down')
    if part.startswith('fire'):
        mid = abs(i - (fw - 1)/2)/(fw/2); k = j/fh + mid*.5 + rnd.random()*.25
        return (255, 246, 214) if k < .35 else (255, 208, 92) if k < .7 else (246, 138, 40) if k < 1.05 else (214, 74, 30) if k < 1.35 else None
    if part == 'hull':
        if flat: return DARK
        if side == 'north' and 14 <= j <= 34 and 4 <= i <= 23:            # what the pilot looks out of
            edge = i in (4, 5, 22, 23) or j in (14, 15, 33, 34); return STEEL if edge else (196, 226, 240) if i + j in (24, 25, 28) else None
        if side in ('east', 'west') and (i - 13.5)**2 + (j - 24)**2 < 30: return STEEL if (i - 13.5)**2 + (j - 24)**2 > 16 else None
        if j < 6: return RED
        if 44 <= j < 60: return BLACK if (i//7 + (j - 44)//8 + (side in ('east', 'west')))%2 else WHITE
        if j in (43, 60) or j == 78: return STEEL
        if j > 78: return DARK if (i + j)%9 else STEEL
        return tuple(int(c*.93) for c in WHITE) if i in (0, 27) or j % 18 == 11 else WHITE
    if part == 'cone': return DARK if side == 'down' else RED if j > fh - 4 and not flat else tuple(int(c*.93) for c in WHITE) if rim else WHITE
    if part == 'cone_up': return RED if j < 4 or flat else WHITE
    if part == 'tip': return RED
    if part in ('fin_x', 'fin_z'): return WHITE if 14 <= j <= 18 and max(fw, fh) > 11 else tuple(int(c*.86) for c in RED) if rim else RED
    if part == 'skirt': return DARK
    return (GOLD if j in (0, 1) and not flat else DARK if side == 'down' else STEEL)
def skin():
    tw, th, parts = ROCKET; uv, rnd, img = G.pack(parts, tw, th), random.Random(9), Image.new('RGBA', (tw, th))
    for (part, w, h, d), (u, v) in uv.items():
        for side, (x0, y0, fw, fh) in G.faces(u, v, w, h, d).items():
            for j in range(int(fh)):
                for i in range(int(fw)):
                    c = color(part, side, i, j, fw, fh, rnd)
                    if c: img.putpixel((x0 + i, y0 + j), noise(rnd, c, 4))
    picture(img, ASSETS/'textures/entity/rocket.png', RP/'textures/entity/ls_rocket.png')

# ---------------------------------------------------------------- blocks
def dust(name, tones, pits):
    rnd = random.Random(name); img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16): img.putpixel((x, y), noise(rnd, tones[rnd.randint(0, len(tones) - 1)], 4))
    for k in range(pits):
        x, y = rnd.randint(1, 13), rnd.randint(1, 13); a, b = tuple(int(c*.86) for c in tones[0]), tuple(min(255, int(c*1.1)) for c in tones[-1])
        for dx, dy, c in ((0, 0, a), (1, 0, a), (0, 1, a), (1, 1, b)): img.putpixel((x + dx, y + dy), (*c, 255))
    return img
def ore(rock, tones, name):
    rnd, img = random.Random(name), rock.copy()
    for cx, cy in ((3, 3), (10, 2), (6, 8), (12, 9), (3, 12), (10, 13)):
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1), (-1, 1), (2, 0)):
            if rnd.random() < .8: img.putpixel(((cx + dx) % 16, (cy + dy) % 16), (*rgb(tones[0 if dx + dy <= 0 else 1 if dx + dy == 1 else 2]), 255))
    return img
def plate(base, rivets, line=None):
    img, rnd = Image.new('RGBA', (16, 16)), random.Random(3)
    for y in range(16):
        for x in range(16):
            k = 1.08 if x == 0 or y == 0 else .78 if x == 15 or y == 15 else 1
            c = tuple(min(255, int(v*k)) for v in base)
            if (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)): c = rivets
            if line and y in (7, 8) and 0 < x < 15: c = line if y == 7 else tuple(int(v*.8) for v in line)
            img.putpixel((x, y), noise(rnd, c, 3))
    return img
def textures():
    out = {'moon_dust': dust('moon_dust', [(150, 149, 147), (158, 157, 154), (165, 164, 161)], 4), 'dark_moon_dust': dust('dark', [(98, 98, 101), (105, 105, 108), (112, 112, 114)], 4), 'moon_rock': dust('rock', [(112, 111, 111), (124, 123, 122), (134, 133, 131)], 7),
        'moon_ice': dust('ice', [(168, 200, 220), (186, 214, 230), (208, 230, 240)], 3)}
    for n, t in (('titanium', ('#e8ecf4', '#b9c2d4', '#7f889c')), ('iron', ('#e8c4a8', '#d8a482', '#a87454')), ('aluminum', ('#f4f0ea', '#d8cfc6', '#a89c94')), ('silicon', ('#8fa4c8', '#5d7099', '#3c4a6c'))): out[f'moon_{n}_ore'] = ore(out['moon_rock'], t, n)
    out['sp_hull'] = plate((222, 225, 230), (150, 154, 162)); out['sp_steel'] = plate((150, 154, 162), (96, 100, 108)); out['sp_dark'] = plate((66, 69, 77), (40, 42, 48)); out['sp_door'] = plate((200, 204, 210), (120, 124, 130), (222, 150, 40)); out['sp_cell'] = plate((206, 158, 52), (120, 90, 30), (58, 60, 68))
    w = Image.new('RGBA', (16, 16)); rnd = random.Random(1)
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15): w.putpixel((x, y), noise(rnd, (206, 210, 216), 3))
            elif x + y in (9, 10, 13): w.putpixel((x, y), (226, 242, 250, 255))
    out['hull_window'] = w
    s = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16): s.putpixel((x, y), (*((188, 194, 204) if x % 8 == 0 or y % 8 == 0 else (40, 62, 128) if (x + y) % 5 else (74, 104, 176)), 255))
    out['sp_solar'] = s
    for n, c in (('sp_on', (92, 226, 246)), ('sp_off', (70, 84, 96))):
        i = Image.new('RGBA', (16, 16)); r = random.Random(n)
        for y in range(16):
            for x in range(16): i.putpixel((x, y), noise(r, c, 8))
        out[n] = i
    big, rnd = Image.new('RGBA', (48, 48)), random.Random(5)
    for y in range(48):
        for x in range(48):
            d, edge = math.hypot(x - 23.5, y - 23.5), min(x, y, 47 - x, 47 - y)
            c = ((226, 180, 44) if (x + y)//4 % 2 else (40, 41, 46)) if edge < 3 else (232, 234, 238) if 16.5 < d < 19.5 else (232, 234, 238) if 19 <= y <= 28 and x in (19, 20, 27, 28) or 17 <= y <= 30 and x in (19, 20, 27, 28) or y in (23, 24) and 19 <= x <= 28 else (104, 106, 112) if x % 16 in (0, 15) or y % 16 in (0, 15) else (122, 124, 130)
            if 4 <= edge and (x in (5, 6, 41, 42) and y in (5, 6, 41, 42)): c = (255, 92, 60)
            big.putpixel((x, y), noise(rnd, c, 3))
    for k in range(9): out[f'pad_{k + 1}'] = big.crop((k % 3*16, k//3*16, k % 3*16 + 16, k//3*16 + 16))
    out['pad_0'] = plate((122, 124, 130), (226, 180, 44))
    for n, img in out.items(): picture(img, ASSETS/f'textures/block/{n}.png', RP/f'textures/blocks/ls_{n}.png')
    return list(out)
H, M, K, S, ON, OFF, V = 'sp_hull', 'sp_steel', 'sp_dark', 'sp_solar', 'sp_on', 'sp_off', 'sp_cell'
def oxygenator(on):
    g = ON if on else OFF
    return [(0, 0, 0, 16, 3, 16, K), (1, 3, 1, 15, 11, 15, H), (0.5, 6, 3, 15.5, 8, 13, g), (3, 6, 0.5, 13, 8, 15.5, g), (0, 11, 0, 16, 13, 16, M), (3, 13, 3, 7, 16, 7, M), (9, 13, 3, 13, 16, 7, M), (4, 13, 9, 12, 15, 13, g)]
def tether(on): return [(5, 0, 5, 11, 1, 11, K), (7, 1, 7, 9, 12, 9, M), (6, 12, 6, 10, 15, 10, ON if on else OFF), (6.5, 15, 6.5, 9.5, 16, 9.5, K)]
SHAPES = {'launch_pad': [(0, 0, 0, 16, 3, 16, 'pad_0')], **{f'launch_pad_{k}': [(0, 0, 0, 16, 3, 16, f'pad_{k}')] for k in range(1, 10)}, 'airlock_door': [(0, 0, 0, 16, 16, 16, 'sp_door')], 'airlock_door_open': [(x, 0, z, x + 1, 16, z + 1, 'sp_door') for x in (0, 15) for z in (0, 15)], 'oxygenator': oxygenator(False), 'oxygenator_lit': oxygenator(True), 'oxygen_tether': tether(False), 'oxygen_tether_lit': tether(True),
    'solar_panel': [(4, 0, 4, 12, 1, 12, K), (7, 1, 7, 9, 10, 9, M), (0, 10, 0, 16, 11, 16, M), (0, 11, 0, 16, 11.5, 16, S)], 'power_cell': [(0, 0, 0, 16, 2, 16, K), (1, 2, 1, 15, 14, 15, V), (0, 14, 0, 16, 16, 16, K)]}

# ---------------------------------------------------------------- the suit and the pictures of items
def worn(part, face, i, j, legs, rnd):
    white, shade, grey, flat = (236, 238, 242), (212, 215, 222), (120, 124, 134), face in ('up', 'down')
    if part == 'head':
        if face == 'north' and 1 <= i <= 6 and 1 <= j <= 6: return (255, 226, 140) if (i, j) in ((2, 2), (3, 2), (2, 3)) else (206, 148, 48) if j > 4 else (234, 180, 70)
        return grey if not flat and j == 7 else shade if (i + j) % 5 == 0 else white
    if part == 'body':
        if legs: return None if flat or j < 7 else grey if j == 8 else white
        if face == 'south' and 1 <= i <= 6 and 1 <= j <= 9: return RED if j == 3 else shade if i in (1, 6) or j in (1, 9) else (198, 202, 210)
        if face == 'north' and 2 <= i <= 5 and 4 <= j <= 7: return {(2, 4): RED, (5, 4): (70, 150, 220), (3, 6): (90, 210, 110)}.get((i, j), DARK if j in (5, 6) else grey)
        return grey if not flat and j == 11 else shade if (i*3 + j) % 7 == 0 else white
    if part == 'arm': return grey if not flat and j in (5, 10) else DARK if j > 10 and not flat or face == 'down' else RED if not flat and j == 2 else shade if (i + j) % 5 == 0 else white
    if legs: return None if face == 'down' or not flat and j > 9 else grey if not flat and j == 5 else shade if (i + j) % 5 == 0 else white
    return None if face == 'up' or not flat and j < 7 else DARK if face == 'down' or j == 11 else grey if j == 7 else white
# Drawn the way the game draws its own: a nearly black rim, a few tones, light from the upper left.
INK = {'#': '#26272c', 'W': '#ffffff', 'w': '#e2e4e8', 'v': '#c2c5cc', 'u': '#989ca6', 'd': '#6c707a', 'k': '#43464e', 'R': '#e8473a', 'r': '#bd2c26', 'q': '#7e1a1c', 'Q': '#3f0e12', 'Y': '#ffe88a', 'y': '#f2bc3c', 'o': '#c07f22', 'O': '#5a3510', 'B': '#c8f2fc', 'b': '#6fc8e6', 'c': '#3a8db8', 'C': '#17405c', 'S': '#5f86d8', 's': '#34549c', 'n': '#22376c', 'F': '#ff9a2e', 'g': '#5ad26e'}
PICTURES = {
    'rocket_nose': """
.......##.......
......#Rr#......
......#Rr#......
.....#RRrq#.....
.....#RRrq#.....
....#WwRrqv#....
....#WwwvvU#....
...#WwwwvvuU#...
...#WwwwvvuU#...
...#WwwwvvuU#...
..#WwwwwvvuuU#..
..#WwwwwvvuuU#..
..#dvwwvvvuuk#..
..##dduuuudk##..
....########....
................""",
    'rocket_hull': """
....########....
..##vwwwvvuu##..
.#duuuuuuuuddk#.
.#Wdddddddddku#.
.#WwwwvvvvuuuU#.
.#Www####vuuuU#.
.#Ww#BBbc#uuuU#.
.#Ww#Bbbc#uuuU#.
.#Ww#bbcc#uuuU#.
.#Wwv####uuuuU#.
.#WwwwvvvvuuuU#.
.#kkkwwwkkkuuU#.
.#WwwkkkvvvkkU#.
.#duuuuuuuuddk#.
..##dddddddk##..
....########....""",
    'rocket_tank': """
.....######.....
...##YYyyoo##...
..#YYYyyyyooo#..
.#YWYyyyyyoooO#.
.#YWYyyyyyoooO#.
.#oooooooooOOO#.
.#YWYyyyyyoooO#.
.#YWYyyyyyoooO#.
.#YWYyyyyyoooO#.
.#YWYyyyyyoooO#.
.#oooooooooOOO#.
.#YWYyyyyyoooO#.
.#YYYyyyyyoooO#.
..#yyyyyyoooO#..
...##oooooO##...
.....######.....""",
    'rocket_engine': """
.....######.....
....#vwvuud#....
....#dduudk#....
...#YYyyyooO#...
...##########...
....#wvuud#.....
....#wvuudk#....
...#wwvvuudk#...
...#wvvuuudk#...
..#wwvvuuuddk#..
..#wvvvuuuddk#..
.#wwvvvuuuuddk#.
.#dduuuuuudddk#.
.#F#YYyFFyF#rk#.
..############..
................""",
    'rocket_fins': """
......####......
......#wu#......
.....##wu##.....
....#R#wu#q#....
....#R#wu#q#....
...#RR#wu#rq#...
...#Rr#wu#rq#...
..#RRr#wu#rrq#..
..#Rrr#wu#rrq#..
.#RRrr#wu#rrqq#.
.#Rrrr#wu#rrqq#.
.#Rrr##wu##rqq#.
.#rr#.#wu#.#qq#.
.#r#..#dk#..#q#.
.##...####...##.
................""",
    'rocket': """
...........####.
.........##RRr#.
........#wRRrr#.
.......#Wwvrrq#.
......#Wwwvuq#..
..####WwCbvu#...
.#RR#WwwbBu#....
.#Rr#wwwvu#.....
#Rrr#kwvu#......
#Rr#wwkku##.....
#r##dvuuqrr#....
.#.#kd##rrq#....
..#Fy#..#qq#....
.#FYF#...##.....
.#yF#...........
..##............""",
    'rocket_fuel': """
.........####...
....####.#kk#...
...#wvuu##kk#...
...#w####ud#....
..##u#..#ud##...
.#WwwwwwvvvuU#..
.#WwwwFwvvuuU#..
.#WwwFFwvvuuU#..
.#WwFFFFwvuuU#..
.#WwFyyFFvuuU#..
.#WFFYyyFvuuU#..
.#WFyYYyFvuuU#..
.#WwFYYFwvuuU#..
.#vvvvvuuuudk#..
..###########...
................""",
    'satellite': """
............##..
.###.......#rr#.
#Sss##....#ur#..
#sSsns#..#d##...
.#sSsns##w#.....
.#ssSsn#wWv#....
..#sns#YyWvu#...
...###YyyovU#...
....#wYyoou###..
.....#vooud#Ss#.
......#uud#Ssns#
.....#wv##sSsns#
....#wvu#.#sSsn#
....#vud#..#sns#
.....###....###.
................""",
    'air_tank': """
......####......
.....#kddk#.....
......#uk#......
.....#vuuk#.....
....#BbbbcC#....
...#BWbbbccC#...
...#BWbbbccC#...
...#BWbbbccC#...
...#WWwwvvuu#...
...#WWwwvvuu#...
...#BWbbbccC#...
...#BWbbbccC#...
...#BWbbbccC#...
...#BbbbccCC#...
....#bcccCC#....
.....######.....""",
    'space_helmet': """
................
.....######.....
...##WWwwvv##...
..#WWWwwwvvvu#..
..#WWwwwwvvvu#..
.#WWw######vuu#.
.#Ww#YYyyyo#uu#.
.#Ww#YWyyyo#uu#.
.#Ww#YyyyoO#uu#.
.#wv#yyyooO#ud#.
.#wvv######uud#.
..#vvvvuuuudd#..
...#rrrqqqqq#...
...##kkkkkk##...
.....######.....
................""",
    'space_chestplate': """
................
.####......####.
#WWwv######vuud#
#Wwwwvvuuuuvuud#
#RrwwwwvvvuuuqQ#
#Wwv#wkkkku#uud#
#vu##wkRgkud##d#
.##.#wkkkkud#.#.
....#wwvvuud#...
....#Wwvvuud#...
....#Wwvvuud#...
....#Wwvvuud#...
....#kkkkkkk#...
....#wvvuudd#...
.....#######....
................""",
    'space_leggings': """
................
...##########...
...#WwwvvuuU#...
...#kkkYykkk#...
...#WwwvvuuU#...
...#Www##uuU#...
...#Wwv##uuU#...
...#Wwv##uuU#...
...#Rrr##rqq#...
...#Wwv##uuU#...
...#Wwv##uuU#...
...#Wwv##uuU#...
...#wvu##udd#...
...####..####...
................
................""",
    'space_boots': """
................
................
...####..####...
...#Wv#..#vu#...
...#Wv#..#vu#...
...#rr#..#qq#...
...#Wv#..#vu#...
...#Wv#..#vu#...
..#Wwv#..#vuu#..
.#Wwvv#..#vuud#.
.#wvvu#..#uudd#.
.#kkkk#..#kkkk#.
.######..######.
................
................
................"""}
def icons():
    out = {}
    for n, rows in PICTURES.items():
        rows = rows.strip('\n').split('\n'); assert len(rows) == 16 and all(len(r) == 16 for r in rows), (n, [len(r) for r in rows])
        img = Image.new('RGBA', (16, 16))
        for y, row in enumerate(rows):
            for x, k in enumerate(row):
                if k != '.': img.putpixel((x, y), (*rgb(INK['u' if k == 'U' else k]), 255))
        out[n] = img
    return out

# The first sign unlocks it. V: at the vehicle workbench.
own = A.own; Ti, Al, St, X, Gl, Rs, Cu, Pl, Ru, Ba, Si = own('titanium_ingot'), A.A, A.S, A.X, ('minecraft:glass',)*2, A.R, ('minecraft:copper_ingot',)*2, own('plastic'), own('rubber'), own('battery'), own('silicon')
RECIPES = {'rocket_nose': (1, [' T ', 'TGT', 'AAA'], {'T': Ti, 'G': X, 'A': Al}, 1), 'rocket_hull': (1, ['TAT', 'A A', 'TAT'], {'T': Ti, 'A': Al}, 1), 'rocket_tank': (1, ['TST', 'S S', 'TST'], {'T': Ti, 'S': St}, 1), 'rocket_engine': (1, ['TET', 'SCS', 'T T'], {'T': Ti, 'E': own('engine'), 'S': St, 'C': Cu}, 1), 'rocket_fins': (1, ['T T', 'TST'], {'T': Ti, 'S': St}, 1),
    'rocket': (1, ['HNH', 'TCT', 'FEF'], {'H': own('rocket_hull'), 'N': own('rocket_nose'), 'T': own('rocket_tank'), 'C': own('aircraft_controls'), 'F': own('rocket_fins'), 'E': own('rocket_engine')}, 1),
    'satellite': (1, ['ACA', 'PBP', ' D '], {'A': Al, 'C': ('minecraft:compass',)*2, 'P': own('solar_panel'), 'B': Ba, 'D': Cu}, 1), 'air_tank': (0, [' R ', 'AGA', 'AAA'], {'A': Al, 'R': Ru, 'G': X}, 1), 'space_helmet': (0, ['PPP', 'PXP', 'UOU'], {'P': Pl, 'X': X, 'U': Ru, 'O': ('minecraft:gold_ingot',)*2}, 1), 'space_chestplate': (0, ['P P', 'PBP', 'UAU'], {'P': Pl, 'B': Ba, 'U': Ru, 'A': Al}, 1), 'space_leggings': (0, ['PUP', 'P P', 'P P'], {'P': Pl, 'U': Ru}, 1), 'space_boots': (0, ['P P', 'U U'], {'P': Pl, 'U': Ru}, 1),
    'launch_pad': (0, ['CCC', 'SRS', 'CCC'], {'S': St, 'C': ('minecraft:smooth_stone',)*2, 'R': Rs}, 9), 'hull_panel': (0, ['AAA', 'A A', 'AAA'], {'A': Al}, 16), 'hull_window': (0, ['AGA', 'GGG', 'AGA'], {'A': Al, 'G': Gl}, 8), 'airlock_door': (0, ['AAA', 'ARA', 'AAA'], {'A': Al, 'R': Rs}, 4), 'oxygenator': (0, ['SXS', 'CRC', 'SBS'], {'S': St, 'X': X, 'C': Cu, 'R': Rs, 'B': Ba}, 1), 'solar_panel': (0, ['XXX', 'III', 'RSR'], {'I': Si, 'X': X, 'R': Rs, 'S': St}, 1),
    'power_cell': (0, ['SRS', 'BBB', 'SRS'], {'B': Ba, 'S': St, 'R': Rs}, 1), 'oxygen_tether': (0, ['R', 'C', 'S'], {'C': Cu, 'R': Rs, 'S': St}, 8)}
FIRST = {'rocket_nose': 'T', 'air_tank': 'A'}

PHASES = ('full_moon', 'waning_gibbous', 'third_quarter', 'waning_crescent', 'new_moon', 'waxing_crescent', 'first_quarter', 'waxing_gibbous')
def earth():
    """Eight phases, drawn like the moon in the game's sky. Black adds nothing to the sky, so the dark side is just not there."""
    n, r = 32, 15.2; rnd = random.Random(12); land = [(rnd.uniform(-1, 1), rnd.uniform(-.75, .75), rnd.uniform(.16, .42)) for _ in range(9)]; cloud = [(rnd.uniform(-1, 1), rnd.uniform(-.9, .9), rnd.uniform(.3, .6)) for _ in range(9)]
    for k, name in enumerate(PHASES):
        img = Image.new('RGBA', (n, n), (0, 0, 0, 255)); turn = k/8*2*math.pi
        for y in range(n):
            for x in range(n):
                a, b = (x - 15.5)/r, (y - 15.5)/r; d = a*a + b*b
                if d > 1: continue
                z = math.sqrt(1 - d); lit = z*math.cos(turn) - a*math.sin(turn)*SIDE
                if lit < -.03: continue
                green = any((a - p)**2 + (b - q)**2 < s*s*(1 + .3*math.sin(x*1.7 + y)) for p, q, s in land); white = abs(b) > .86 or any(abs(b - q + .12*math.sin(a*5 + p*9)) < .045 and abs(a - p) < s for p, q, s in cloud)
                c = (236, 240, 246) if white else ((92, 132, 62) if (x*3 + y) % 5 else (150, 132, 84)) if green else (38, 92, 178) if (x + y) % 3 else (46, 106, 192)
                f = min(1, .35 + max(0, lit)*.9) * (.8 + .2*z); img.putpixel((x, y), (*(int(v*f) for v in c), 255))
        picture(img, ASSETS/f'textures/environment/celestial/earth/{name}.png')
SIDE = 1

def worldgen():
    clear = {'minecraft:visual/sky_color': '#000000', 'minecraft:visual/fog_color': '#000000', 'minecraft:visual/cloud_color': '#00000000', 'minecraft:visual/star_brightness': 1.0, 'minecraft:visual/moon_angle': 38.0, 'minecraft:gameplay/water_evaporates': True, 'minecraft:gameplay/respawn_anchor_works': False,
        'minecraft:gameplay/bed_rule': {'can_set_spawn': 'always', 'can_sleep': 'never', 'error_message': {'translate': 'living_seasons.space.bed'}}, 'minecraft:gameplay/can_start_raid': False}
    write(LS/'dimension_type/moon.json', {'ambient_light': 0.03, 'attributes': clear, 'coordinate_scale': 1.0, 'has_ceiling': False, 'has_skylight': True, 'height': 256, 'infiniburn': '#minecraft:infiniburn_overworld', 'logical_height': 256, 'min_y': 0, 'monster_spawn_block_light_limit': 0, 'monster_spawn_light_level': 0, 'timelines': 'living_seasons:moon_day'})
    # Eight days around, as long as the moon in the game's sky takes. At full moon it is noon there, and the Earth is dark.
    f = lambda *at: {'keyframes': [{'ticks': t, 'value': v} for t, v in at], 'modifier': 'multiply'}
    write(LS/'timeline/moon_day.json', {'period_ticks': 192000, 'tracks': {'minecraft:visual/sun_angle': {'keyframes': [{'ticks': 18000, 'value': 360.0}, {'ticks': 18000, 'value': 0.0}]}, 'minecraft:visual/star_angle': {'keyframes': [{'ticks': 18000, 'value': 360.0}, {'ticks': 18000, 'value': 0.0}]},
        'minecraft:visual/moon_phase': {'ease': 'constant', 'keyframes': [{'ticks': i*24000, 'value': PHASES[(i + 4) % 8]} for i in range(8)]}, 'minecraft:visual/sky_light_factor': f((64500, 1.0), (67500, .16), (160500, .16), (163500, 1.0)), 'minecraft:visual/sky_light_color': f((64500, '#ffffff'), (67500, '#8fa0d8'), (160500, '#8fa0d8'), (163500, '#ffffff')), 'minecraft:gameplay/sky_light_level': f((64500, 1.0), (67500, .27), (160500, .27), (163500, 1.0))}})
    write(LS/'dimension/moon.json', {'type': 'living_seasons:moon', 'generator': {'type': 'minecraft:noise', 'settings': 'living_seasons:moon', 'biome_source': {'type': 'minecraft:fixed', 'biome': 'living_seasons:moon'}}})
    write(LS/'worldgen/noise_settings/moon.json', {'aquifers_enabled': False, 'default_block': {'Name': 'living_seasons:moon_rock'}, 'default_fluid': {'Name': 'minecraft:air'}, 'disable_mob_generation': True, 'legacy_random_source': False, 'noise': {'height': 256, 'min_y': 0, 'size_horizontal': 1, 'size_vertical': 1}, 'ore_veins_enabled': False, 'sea_level': 0, 'spawn_target': [],
        'noise_router': {**{k: 0.0 for k in ('barrier', 'continents', 'depth', 'erosion', 'fluid_level_floodedness', 'fluid_level_spread', 'lava', 'preliminary_surface_level', 'ridges', 'temperature', 'vegetation', 'vein_gap', 'vein_ridged', 'vein_toggle')},
            'final_density': {'type': 'minecraft:add', 'argument1': {'type': 'minecraft:cache_2d', 'argument': {'type': 'living_seasons:moon_height'}}, 'argument2': {'type': 'minecraft:y_clamped_gradient', 'from_y': 0, 'to_y': 256, 'from_value': 0.0, 'to_value': -256.0}}},
        'surface_rule': {'type': 'minecraft:condition', 'if_true': {'type': 'minecraft:vertical_gradient', 'random_name': 'living_seasons:moon_floor', 'true_at_and_below': {'above_bottom': 0}, 'false_at_and_above': {'above_bottom': 3}}, 'then_run': {'type': 'minecraft:block', 'result_state': {'Name': 'minecraft:bedrock'}}}})
    write(LS/'worldgen/configured_feature/moon.json', {'type': 'living_seasons:moon', 'config': {}}); write(LS/'worldgen/placed_feature/moon.json', {'feature': 'living_seasons:moon', 'placement': []})
    write(LS/'worldgen/biome/moon.json', {'attributes': {}, 'carvers': [], 'downfall': 0.0, 'effects': {'water_color': '#3f76e4'}, 'features': [['living_seasons:moon']], 'has_precipitation': False, 'spawn_costs': {}, 'spawners': {}, 'temperature': 0.5})
    write(LS/'damage_type/vacuum.json', {'message_id': 'living_seasons.vacuum', 'scaling': 'never', 'exhaustion': 0, 'effects': 'drowning'})

def add(path, ids):
    """Puts names into a tag and leaves the rest of the file the way it was written."""
    if not path.exists(): return write(path, {'replace': False, 'values': ids})
    raw = path.read_bytes().decode('utf-8'); d = json.loads(raw); new = [i for i in ids if i not in d['values']]
    if new: d['values'] += new; path.write_bytes((json.dumps(d, indent='\t' if '\n\t' in raw else 2, ensure_ascii=False) + '\n').replace('\n', '\r\n' if '\r\n' in raw else '\n').encode('utf-8'))

def java():
    G.java_shapes([('rocket', ROCKET)], 'RocketShapes', 'gen_rocket'); worldgen()
    item = lambda n: write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}})
    for n in ITEMS: item(n); write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
    write(ASSETS/'equipment/space.json', {'layers': {k: [{'texture': 'living_seasons:space'}] for k in ('humanoid', 'humanoid_leggings')}})
    for n, boxes in SHAPES.items(): T.model(n, boxes)
    m = lambda n: {'model': f'living_seasons:block/{n}'}
    for n in BLOCKS:
        if n not in SHAPES: write(ASSETS/f'models/block/{n}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'living_seasons:block/{"sp_hull" if n == "hull_panel" else n}'}})
        state = {'airlock_door': ('open', 'airlock_door_open'), 'oxygenator': ('lit', 'oxygenator_lit'), 'oxygen_tether': ('lit', 'oxygen_tether_lit')}.get(n)
        write(ASSETS/f'blockstates/{n}.json', {'variants': {f'part={k}': m(f'launch_pad_{k}' if k else n) for k in range(10)} if n == 'launch_pad' else {f'{state[0]}=false': m(n), f'{state[0]}=true': m(state[1])} if state else {'': m(n)}})
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:block/{n}'}})
        drop = DROPS.get(n, n); drop = drop if ':' in drop else f'living_seasons:{drop}'
        entry = {'type': 'minecraft:item', 'name': drop, **({'functions': [{'function': 'minecraft:apply_bonus', 'enchantment': 'minecraft:fortune', 'formula': 'minecraft:ore_drops'}, {'function': 'minecraft:explosion_decay'}]} if n in DROPS else {})}
        write(LS/f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [entry], **({} if n in DROPS else {'conditions': [{'condition': 'minecraft:survives_explosion'}]})}]})
    ids = lambda ns: [f'living_seasons:{n}' for n in ns]
    for path, v in (('mineable/pickaxe', ids(n for n in BLOCKS if 'dust' not in n)), ('mineable/shovel', ids(('moon_dust', 'dark_moon_dust'))), ('needs_iron_tool', ids(('moon_titanium_ore',))), ('needs_stone_tool', ids(('moon_iron_ore', 'moon_aluminum_ore', 'moon_silicon_ore')))): add(DATA/f'minecraft/tags/block/{path}.json', v)
    for t, p in (('head_armor', 'helmet'), ('chest_armor', 'chestplate'), ('leg_armor', 'leggings'), ('foot_armor', 'boots')): add(DATA/f'minecraft/tags/item/{t}.json', [f'living_seasons:space_{p}'])
    write(LS/'tags/item/repairs/space.json', {'values': ['living_seasons:plastic']}); write(LS/'tags/item/space_suit.json', {'values': ids(SUIT)})
    for n, (bench, rows, keys, many) in RECIPES.items():
        write(LS/f'recipe/{n}.json', {'type': 'living_seasons:vehicle_building' if bench else 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': rows, 'key': {k: v[0] for k, v in keys.items()}, 'result': {'count': many, 'id': f'living_seasons:{n}'}})
        if not bench: write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': next(iter(keys.values()))[0]}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{n}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{n}']}})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({**{f'item.living_seasons.{n}': t for n, t in ITEMS.items()}, **{f'block.living_seasons.{n}': t for n, t in BLOCKS.items()}, **{f'living_seasons.space.{k}': v for k, v in WORDS.items()}, 'entity.living_seasons.rocket': 'Rocket', 'biome.living_seasons.moon': 'The Moon', 'death.attack.living_seasons.vacuum': '%1$s ran out of air', 'death.attack.living_seasons.vacuum.player': '%1$s ran out of air',
        'subtitles.living_seasons.rocket': 'Rocket roars', 'subtitles.living_seasons.suit_breath': 'Breathing in a helmet'}))
    merge(ASSETS/'sounds.json', lambda d: d.update({n: {'subtitle': f'subtitles.living_seasons.{n}', 'sounds': [f'living_seasons:{n}']} for n in ('rocket', 'suit_breath')}))

# The dial of the air tank, on the left edge of the visor. All of it is measured in the 320 by 180 dots of the visor, and stretched with it.
LEVELS, DIAL = 20, (4, 36, 36, 124)
DIGIT, FIGURES = (4, 6), {'0': '111101101101111', '1': '010110010010111', '2': '111001111100111', '3': '111001111001111', '4': '101101111001001', '5': '111100111001111', '6': '111100111101111', '7': '111001001001001', '8': '111101111101111', '9': '111101111001111', ':': '000010000010000'}
# Where the figures of 12:34 stand. The colon is the third.
TIME_X, TIME_Y = (30, 34, 37, 40, 44), 147
AIR_COLORS = [(84, 214, 250), (250, 200, 60), (250, 66, 58)]

def gauge(visor_):
    """Two pictures for both games: the dial at each of its levels side by side, and the figures in the three colors."""
    edge = lambda y: next(x for x in range(160) if visor_.getpixel((x, y))[3] < 255)
    left, top_, w, h = DIAL; dials = Image.new('RGBA', (w*(LEVELS + 1), h), (0, 0, 0, 0)); tank = Image.open(RP/'textures/items/ls_air_tank.png').convert('RGBA'); top, bottom, rim = 38, 138, (96, 104, 120, 255)
    for n in range(LEVELS + 1):
        o = Image.new('RGBA', (320, 180), (0, 0, 0, 0)); c = AIR_COLORS[0 if n > 7 else 1 if n > 3 else 2]; bright, dim = tuple(min(255, i + 70) for i in c), tuple(int(i*.62) for i in c)
        for y in range(top - 2, bottom + 1):
            e = edge(y) + 2
            for x in range(8): o.putpixel((e + x, y), rim if x == 0 or y in (top - 2, bottom) else (58, 64, 78, 255) if x == 7 else (16, 19, 27, 235))
        for i in range(LEVELS):
            for k in range(4):
                y = bottom - 2 - i*5 - k; e = edge(y) + 4
                for x in range(4): o.putpixel((e + x, y), (*(bright if x == 0 else dim if x == 3 else c), 255) if i < n else (36, 42, 55, 255))
        for i in (5, 10, 15):
            y = bottom - 1 - i*5
            for x in range(3): o.putpixel((edge(y) + 10 + x, y), (150, 160, 176, 255))
        o.alpha_composite(tank, (TIME_X[0] - 17, bottom + 3)); dials.paste(o.crop((left, top_, left + w, top_ + h)), (n*w, 0))
    dw, dh = DIGIT; figures = Image.new('RGBA', (dw*len(FIGURES), dh*3), (0, 0, 0, 0))
    for r, c in enumerate(AIR_COLORS):
        for q, dots in enumerate(FIGURES.values()):
            for off, ink in ((1, (10, 12, 18, 255)), (0, (*c, 255))):
                for i, dot in enumerate(dots):
                    if dot == '1': figures.putpixel((q*dw + i % 3 + off, r*dh + i//3 + off), ink)
    for img, n in ((dials, 'air_dial'), (figures, 'air_figures')): picture(img, ASSETS/f'textures/gui/{n}.png'); picture(img, RP/f'textures/ui/ls_{n}.png')

def air_gauge():
    """On Bedrock more blank signs in the same title say what to show: E950 and on the level, E966 and on the color, E970, E980, E990 and E9A0 and on the four figures. See scripts/moon.js."""
    def part(at, uv, size, *signs):
        x, y = at; has = ["(not ((#hud_title_text_string - '%s') = #hud_title_text_string))" % chr(s) for s in signs]; name = has[0]
        for i in has[1:]: name = f'({name} and {i})'
        return {'type': 'image', 'texture': 'textures/ui/ls_air_dial' if size == DIAL[2:] else 'textures/ui/ls_air_figures', 'uv': list(uv), 'uv_size': list(size), 'size': [f'{size[0]/3.2:.4f}%', f'{size[1]/1.8:.4f}%'], 'offset': [f'{x/3.2:.4f}%', f'{y/1.8:.4f}%'], 'anchor_from': 'top_left', 'anchor_to': 'top_left', 'keep_ratio': False, 'layer': 1,
                'bindings': [{'binding_name': '#hud_title_text_string'}, {'binding_type': 'view', 'source_property_name': name, 'target_property_name': '#visible'}]}
    all_ = [{f'dial_{n}': part(DIAL[:2], (n*DIAL[2], 0), DIAL[2:], 0xE950 + n)} for n in range(LEVELS + 1)]
    for c in range(3):
        for k, x in enumerate(TIME_X):
            for n in ([10] if k == 2 else range(10)):
                all_.append({f'figure_{c}_{k}_{n}': part((x, TIME_Y), (n*DIGIT[0], c*DIGIT[1]), DIGIT, 0xE966 + c, *([] if k == 2 else [0xE970 + 16*(k - (k > 2)) + n]))})
    return {'type': 'panel', 'size': ['100%', '100%'], 'layer': 1, 'controls': all_}

def visor():
    """What one sees with the helmet on: its padded rim, and a little of the gold on the glass."""
    w, h = 320, 180; img = Image.new('RGBA', (w, h), (0, 0, 0, 0)); rnd = random.Random(5)
    for y in range(h):
        for x in range(w):
            u, v = abs(x + .5 - w/2)/(w/2 - 5), (y + .5 - h/2)/(h/2 - (7 if y > h/2 else 5)); d = (u**4.2 + abs(v)**4.2)**(1/4.2); top = v < 0
            if d < 1:
                a = 0
                if d > .93: c, a = (10, 12, 18), int(110*(d - .93)/.07)
                elif top and d > .8: c, a = (255, 190, 70), int(46*(d - .8)/.13*min(1, -v*1.8))
                s = x + y*.75
                if d < .97 and (58 < s < 74 or 79 < s < 84) and y < 96: c, a = (255, 255, 255), max(a, int(26*(1 - y/96)) + 4)
                if a: img.putpixel((x, y), (*c, a))
                continue
            k = (d - 1)*60
            c = (24, 26, 32) if k < 1.6 else (214, 160, 52) if k < 3 else (150, 104, 30) if k < 4 else (38, 41, 49) if k < 7 else (126, 131, 142) if k < 8.5 else (196, 201, 210) if top else (168, 173, 184)
            if k >= 8.5:
                # Quilted, as such things are.
                q = (int((x + y)/2) % 11 == 0) or (int((x - y)/2) % 11 == 0); n = rnd.randint(-4, 4); c = tuple(max(0, i - (26 if q else 0) + n) for i in c)
            img.putpixel((x, y), (*c, 255))
    picture(img, ASSETS/'textures/misc/space_visor.png'); picture(img, RP/'textures/ui/ls_space_visor.png')
    gauge(img)
    def hud(d):
        # A title of one blank sign puts it on. Unlike the line above the hotbar nothing else is written there all the time.
        d['ls_visor'] = {'type': 'image', 'texture': 'textures/ui/ls_space_visor', 'size': ['100%', '100%'], 'layer': 0, 'keep_ratio': False, 'bindings': [{'binding_name': '#hud_title_text_string'}, {'binding_type': 'view', 'source_property_name': "(not ((#hud_title_text_string - '\ue940') = #hud_title_text_string))", 'target_property_name': '#visible'}]}
        d['ls_air'] = air_gauge()
        d['root_panel'] = {'modifications': [{'array_name': 'controls', 'operation': 'insert_front', 'value': [{'ls_visor@hud.ls_visor': {}}, {'ls_air@hud.ls_air': {}}]}]}
    p = RP/'ui/hud_screen.json'; d = json.loads(p.read_text(encoding='utf-8')); hud(d); p.write_text(json.dumps(d, indent=2, ensure_ascii=True) + '\n', encoding='utf-8', newline='\n')

def moon_sky():
    """On Bedrock the sky itself cannot be changed, so a black box with stars goes with everybody up there. 64 to the block here, drawn 64 times as large."""
    img, rnd = Image.new('RGBA', (512, 512), (0, 0, 0, 255)), random.Random(21)
    for _ in range(1500):
        x, y, b = rnd.randint(0, 511), rnd.randint(0, 319), rnd.choice((90, 120, 150, 190, 255)); img.putpixel((x, y), (b, b, min(255, b + rnd.choice((0, 0, 14))), 255))
    for k, n in enumerate(PHASES): img.paste(Image.open(ASSETS/f'textures/environment/celestial/earth/{n}.png'), (k*32, 320))
    for y in range(32):
        for x in range(32):
            d = max(abs(x - 15.5), abs(y - 15.5)); img.putpixel((256 + x, 320 + y), (255, 255, 246, 255) if d < 9 else (255, 240, 190, 255) if d < 10 else (0, 0, 0, 0))
    for y in range(352):
        for x in range(256):
            if y >= 320 and img.getpixel((x, y))[:3] == (0, 0, 0): img.putpixel((x, y), (0, 0, 0, 0))
    picture(img, RP/'textures/entity/ls_moon_sky.png')
    r, low = 100*16, 9*16; side = lambda u, v: {'uv': [u, v], 'uv_size': [128, 128]}
    wall = lambda o, s, faces: {'origin': o, 'size': s, 'uv': faces}
    box = [wall([-r, low, -r], [2*r, r, 0], {'north': side(0, 0), 'south': side(0, 0)}), wall([-r, low, r], [2*r, r, 0], {'north': side(128, 0), 'south': side(128, 0)}), wall([-r, low, -r], [0, r, 2*r], {'east': side(256, 0), 'west': side(256, 0)}), wall([r, low, -r], [0, r, 2*r], {'east': side(384, 0), 'west': side(384, 0)}), wall([-r, low + r, -r], [2*r, 0, 2*r], {'up': {'uv': [128, 128], 'uv_size': [192, 192]}, 'down': {'uv': [128, 128], 'uv_size': [192, 192]}})]
    disc = lambda far, size, u: [wall([-size, far, -size], [2*size, 0, 2*size], {k: {'uv': [u, 320], 'uv_size': [32, 32]} for k in ('up', 'down')})]
    bones = [{'name': 'stars', 'pivot': [0, 0, 0], 'cubes': box}, {'name': 'sun', 'pivot': [0, 0, 0], 'cubes': disc(88*16, 8*16, 256)}] + [{'name': f'earth{k}', 'pivot': [0, 0, 0], 'rotation': [0, 0, -52], 'cubes': disc(86*16, 15*16, k*32)} for k in range(8)]
    write(RP/'models/entity/ls_moon_sky.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.moon_sky', 'texture_width': 512, 'texture_height': 512, 'visible_bounds_width': 400, 'visible_bounds_height': 400, 'visible_bounds_offset': [0, 0, 0]}, 'bones': bones}]})
    write(RP/'animations/ls_moon_sky.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.moon_sky.turns': {'loop': True, 'bones': {'sun': {'rotation': [0, 0, "-q.property('ls:sun')"]}}}}})
    write(RP/'render_controllers/ls_moon_sky.render_controllers.json', {'format_version': '1.8.0', 'render_controllers': {'controller.render.ls.moon_sky': {'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.default'], 'ignore_lighting': True, 'part_visibility': [{'*': "q.property('ls:seen')"}] + [{f'earth{k}': f"q.property('ls:seen') && q.property('ls:phase') == {k}"} for k in range(8)]}}})
    write(RP/'entity/wild/moon_sky.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:moon_sky', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/entity/ls_moon_sky'}, 'geometry': {'default': 'geometry.ls.moon_sky'}, 'animations': {'turns': 'animation.ls.moon_sky.turns'}, 'scripts': {'animate': ['turns']}, 'render_controllers': ['controller.render.ls.moon_sky']}}})
    write(BP/'entities/wild/moon_sky.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': 'ls:moon_sky', 'is_spawnable': False, 'is_summonable': True, 'properties': {'ls:seen': {'type': 'bool', 'default': False, 'client_sync': True}, 'ls:phase': {'type': 'int', 'range': [0, 7], 'default': 0, 'client_sync': True}, 'ls:sun': {'type': 'float', 'range': [-181.0, 361.0], 'default': 0.0, 'client_sync': True}}},
        'components': {'minecraft:type_family': {'family': ['inanimate', 'ls_moon_sky']}, 'minecraft:health': {'value': 1, 'max': 1}, 'minecraft:collision_box': {'width': 0, 'height': 0}, 'minecraft:custom_hit_test': {'hitboxes': [{'pivot': [0, -100, 0], 'width': 0, 'height': 0}]}, 'minecraft:physics': {'has_gravity': False, 'has_collision': False}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:breathable': {'breathes_water': True}, 'minecraft:damage_sensor': {'triggers': [{'cause': 'all', 'deals_damage': 'no'}]}}}})
    d = json.loads((RP/'particles/footprint_full.json').read_text(encoding='utf-8')); e = d['particle_effect']; e['description']['identifier'] = 'ls:footprint_moon'
    c = e['components']; c.pop('minecraft:particle_expire_if_in_blocks', None); c['minecraft:particle_appearance_tinting']['color'] = [.5, .46, .38, 1]
    write(RP/'particles/footprint_moon.json', d)

def moon_dust():
    grain = {'format_version': '1.10.0', 'particle_effect': {'description': {'identifier': 'ls:moon_dust', 'basic_render_parameters': {'material': 'particles_alpha', 'texture': 'textures/particle/ls_grain'}}, 'components': {
        'minecraft:emitter_rate_instant': {'num_particles': 'variable.many'}, 'minecraft:emitter_lifetime_once': {'active_time': 0.1},
        'minecraft:emitter_shape_box': {'half_dimensions': ['variable.wide', 0, 'variable.wide'], 'direction': ['variable.dx * 0.8 + math.random(-0.7, 0.7)', '1.5', 'variable.dz * 0.8 + math.random(-0.7, 0.7)']},
        'minecraft:particle_initial_speed': '1.1 + v.particle_random_3 * 1.7', 'minecraft:particle_lifetime_expression': {'max_lifetime': 2.5},
        'minecraft:particle_motion_dynamic': {'linear_acceleration': [0, -5.3, 0]}, 'minecraft:particle_motion_collision': {'collision_radius': 0.02, 'expire_on_contact': True},
        'minecraft:particle_appearance_billboard': {'size': ['0.02 + v.particle_random_1 * 0.035']*2, 'facing_camera_mode': 'rotate_xyz', 'uv': {'texture_width': 4, 'texture_height': 4, 'uv': [0, 0], 'uv_size': [4, 4]}},
        'minecraft:particle_appearance_tinting': {'color': ['variable.shade + v.particle_random_4 * 0.2']*3 + [1]}, 'minecraft:particle_appearance_lighting': {}}}}
    write(RP/'particles/moon_dust.json', grain)
    # What the wheels of a rover throw up flies higher, and half as fast ahead as the rover (variable.fast).
    up, go = '(0.12 + v.particle_random_1 * 0.33)', '(0.2 + v.particle_random_2 * 0.4)'
    c = grain['particle_effect']['components']
    grain['particle_effect']['description']['identifier'] = 'ls:rover_dust'
    c['minecraft:emitter_shape_box']['direction'] = [f'variable.dx * {go} + (v.particle_random_3 - 0.5) * 0.08', up, f'variable.dz * {go} + (v.particle_random_4 - 0.5) * 0.08']
    c['minecraft:particle_initial_speed'] = f'variable.fast * math.sqrt({up} * {up} + {go} * {go})'
    write(RP/'particles/rover_dust.json', grain)
    # A grain is a plain little square, like the bits that fly off a block.
    write(ASSETS/'particles/moon_dust.json', {'textures': ['living_seasons:moon_dust']})
    for p in (RP/'textures/particle/ls_grain.png', ASSETS/'textures/particle/moon_dust.png'): Image.new('RGBA', (4, 4), (255, 255, 255, 255)).save(p)

def bedrock():
    moon_dust()
    visor()
    moon_sky()
    G.MODELS['rocket'] = ROCKET; G.bedrock_shape('rocket')
    merge(RP/'models/entity/ls_rocket.geo.json', lambda d: d['minecraft:geometry'][0]['description'].update({'visible_bounds_width': 8, 'visible_bounds_height': 24, 'visible_bounds_offset': [0, 4, 0]}))
    write(RP/'animations/ls_rocket.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.rocket.burns': {'loop': True, 'bones': {'flame': {'scale': ['1 + 0.08 * math.sin(q.life_time * 2600)', "q.property('ls:phase') == 1 ? 0.5 : 1 + 0.15 * math.sin(q.life_time * 3100)", '1 + 0.08 * math.sin(q.life_time * 2300)']}}}}})
    write(RP/'render_controllers/ls_rocket.render_controllers.json', {'format_version': '1.8.0', 'render_controllers': {'controller.render.ls.rocket': {'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.default'], 'part_visibility': [{'*': True}, {'flame': "q.property('ls:burns')"}]}}})
    write(RP/'entity/wild/rocket.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:rocket', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/entity/ls_rocket'}, 'geometry': {'default': 'geometry.ls.rocket'}, 'animations': {'burns': 'animation.ls.rocket.burns'}, 'scripts': {'animate': ['burns']}, 'render_controllers': ['controller.render.ls.rocket']}}})
    sensor = {'triggers': [{'on_damage': {'filters': {'test': 'is_family', 'subject': 'other', 'value': 'player'}}, 'deals_damage': 'no'}, {'cause': 'all', 'deals_damage': 'no'}]}
    write(BP/'entities/wild/rocket.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': 'ls:rocket', 'is_spawnable': False, 'is_summonable': True, 'properties': {'ls:phase': {'type': 'int', 'range': [0, 3], 'default': 0, 'client_sync': True}, 'ls:burns': {'type': 'bool', 'default': False, 'client_sync': True}}}, 'components': {
        'minecraft:type_family': {'family': ['inanimate', 'ls_rocket']}, 'minecraft:health': {'value': 20, 'max': 20}, 'minecraft:collision_box': {'width': 2, 'height': 8}, 'minecraft:physics': {'has_gravity': False}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:persistent': {}, 'minecraft:breathable': {'breathes_water': True}, 'minecraft:fire_immune': {}, 'minecraft:knockback_resistance': {'value': 1}, 'minecraft:damage_sensor': sensor, 'minecraft:conditional_bandwidth_optimization': {},
        'minecraft:rideable': {'seat_count': 2, 'family_types': ['player', 'ls_worker', 'wolf'], 'interact_text': 'action.interact.mount', 'seats': [{'position': [0, 4.2, .15], 'third_person_camera_radius': 18}, {'position': [0, 2.6, 0], 'third_person_camera_radius': 18}]}}}})
    for n, name in ITEMS.items():
        if n in SUIT: continue
        extra = {'minecraft:durability': {'max_durability': 1200}} if n == 'air_tank' else {}
        write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'items'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 16 if n in PARTS or n == 'rocket_fuel' else 4 if n == 'satellite' else 1, **extra}}})
    for p, (slot, kind, _, lasts, worth) in D.KINDS.items():
        n = f'space_{p}'
        write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'equipment', 'group': f'minecraft:itemGroup.name.{p}'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 1, 'minecraft:wearable': {'slot': f'slot.armor.{slot}', 'protection': worth}, 'minecraft:durability': {'max_durability': lasts*20},
            'minecraft:enchantable': {'slot': f'armor_{kind}', 'value': 10}, 'minecraft:repairable': {'repair_items': [{'items': ['ls:plastic'], 'repair_amount': 'q.max_durability * 0.25'}]}, 'minecraft:tags': {'tags': ['minecraft:is_armor']}}}})
        D.attachable(RP/f'attachables/ls_{n}.json', f'ls:{n}', f'textures/models/armor/ls_space_{2 if p == "leggings" else 1}', p)
    for n, (bench, rows, keys, many) in RECIPES.items():
        A.recipe(n, rows, keys, A.BENCH if bench else 'crafting_table')
        merge(BP/f'recipes/wild/{n}.json', lambda d: d['minecraft:recipe_shaped']['result'].update({'count': many}))
    stuff = lambda t: {'texture': f'ls_{t}', 'render_method': 'alpha_test' if t == 'hull_window' else 'opaque'}
    inst = lambda name: {'*': stuff(SHAPES[name][0][6]), **{b[6]: stuff(b[6]) for b in SHAPES[name]}}
    for n in SHAPES: T.geo(n, {'all': SHAPES[n]})
    # Bedrock looks at a block's top from the other side.
    turned = lambda d: d['minecraft:geometry'][0]['bones'][0]['cubes'][0]['uv']['up'].update({'uv': [16, 16], 'uv_size': [-16, -16]})
    for k in range(1, 10): merge(RP/f'models/blocks/ls_launch_pad_{k}.geo.json', turned)
    hard = {'moon_dust': .6, 'dark_moon_dust': .6, 'moon_rock': 2.0, 'moon_ice': 1.0, 'hull_panel': 2.5, 'hull_window': 1.0, 'airlock_door': 2.5, 'oxygen_tether': .5}
    for n in BLOCKS:
        full = n not in SHAPES; tool = 'shovel' if 'dust' in n else 'pickaxe'; time = hard.get(n, 4.0 if 'ore' in n else 2.5)
        tier = {'moon_titanium_ore': "'minecraft:iron_tier', 'minecraft:diamond_tier', 'minecraft:netherite_tier'"}.get(n)
        parts = {'minecraft:geometry': 'minecraft:geometry.full_block' if full else f'geometry.ls.{n}', 'minecraft:material_instances': {'*': stuff('sp_hull' if n == 'hull_panel' else n)} if full else inst(n), 'minecraft:display_name': f'tile.ls:{n}.name', 'minecraft:destructible_by_mining': {'seconds_to_destroy': time, 'item_specific_speeds': [{'item': {'tags': f"q.any_tag('minecraft:is_{tool}')" + (f' && q.any_tag({tier})' if tier else '')}, 'destroy_speed': time/4}]},
            'minecraft:destructible_by_explosion': {'explosion_resistance': 6}, 'minecraft:map_color': '#9d9c99' if n in GROUND else '#d0d4da', **({'minecraft:light_dampening': 0} if not full or n == 'hull_window' else {}), **({'minecraft:loot': f'loot_tables/blocks/ls_{n}.json'} if n in DROPS else {}), f'tag:minecraft:is_{tool}_item_destructible': {}}
        if n in DROPS: d = DROPS[n]; write(BP/f'loot_tables/blocks/ls_{n}.json', {'pools': [{'rolls': 1, 'entries': [{'type': 'item', 'name': d if ':' in d else f'ls:{d}', 'weight': 1}]}]})
        block = {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'nature' if n in GROUND else 'items'}}, 'components': parts}
        state = {'airlock_door': ('ls:open', 'airlock_door_open'), 'oxygenator': ('ls:lit', 'oxygenator_lit'), 'oxygen_tether': ('ls:lit', 'oxygen_tether_lit')}.get(n)
        if state:
            block['description']['states'] = {state[0]: [False, True]}
            block['permutations'] = [{'condition': f"q.block_state('{state[0]}') == true", 'components': {'minecraft:geometry': f'geometry.ls.{state[1]}', 'minecraft:material_instances': inst(state[1]), **({'minecraft:collision_box': False} if 'open' in state[0] else {'minecraft:light_emission': 12 if 'tether' in n else 9})}}]
        if n == 'launch_pad':
            block['description']['states'] = {'ls:part': list(range(10))}; parts['minecraft:collision_box'] = parts['minecraft:selection_box'] = {'origin': [-8, 0, -8], 'size': [16, 3, 16]}
            block['permutations'] = [{'condition': f"q.block_state('ls:part') == {k}", 'components': {'minecraft:geometry': f'geometry.ls.launch_pad_{k}', 'minecraft:material_instances': inst(f'launch_pad_{k}'), **({'minecraft:light_emission': 10} if k in (1, 3, 7, 9) else {})}} for k in range(1, 10)]
        if n == 'oxygen_tether': parts['minecraft:collision_box'] = parts['minecraft:selection_box'] = {'origin': [-3, 0, -3], 'size': [6, 16, 6]}
        write(BP/f'blocks/space/{n}.json', {'format_version': '1.21.120', 'minecraft:block': block})
    names = textures()
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in names}))
    merge(RP/'blocks.json', lambda d: d.update({f'ls:{n}': {'sound': 'sand' if 'dust' in n else 'glass' if n in ('moon_ice', 'hull_window') else 'stone' if n in GROUND else 'metal'} for n in BLOCKS}))
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in ITEMS}))
    merge(RP/'sounds/sound_definitions.json', lambda d: d['sound_definitions'].update({'ls.rocket': {'category': 'neutral', 'min_distance': 48, 'max_distance': 200, 'sounds': ['sounds/aircraft/rocket']}, 'ls.suit_breath': {'category': 'player', 'sounds': ['sounds/aircraft/suit_breath']}}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'item.ls:{n}': t for n, t in ITEMS.items()}, **{f'tile.ls:{n}.name': t for n, t in BLOCKS.items()}, 'entity.ls:rocket.name': 'Rocket'}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))
    write(BP/'scripts/spacewords.js', '/** Written by tools/gen_rocket.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n')
    black = {k: {'fog_start': .92, 'fog_end': 1.0, 'fog_color': '#000000', 'render_distance_type': 'render'} for k in ('air', 'weather')}
    write(RP/'fogs/ls_moon.json', {'format_version': '1.16.100', 'minecraft:fog_settings': {'description': {'identifier': 'ls:moon'}, 'distance': black}})

def sounds():
    import numpy as np
    r, rate = np.random.default_rng(7), 44100
    def soft(x, n): return np.convolve(np.concatenate([x[-n:], x, x[:n]]), np.ones(n)/n, 'same')[n:-n]
    def save(x, *outs):
        with tempfile.TemporaryDirectory() as t:
            w = wave.open(t + '/a.wav', 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate); w.writeframes((np.clip(x/np.abs(x).max(), -1, 1)*26000).astype('<i2').tobytes()); w.close()
            for out in outs: out.parent.mkdir(parents=True, exist_ok=True); subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', t + '/a.wav', '-c:a', 'libvorbis', '-q:a', '3', str(out)], check=True)
    n = 2*rate; t = np.arange(n)/rate; h = r.standard_normal(n); roar = soft(h, 220)*9 + soft(h, 50)*3 + soft(h, 9)*.6*(1 + .5*np.sin(2*np.pi*17*t)) + np.sin(2*np.pi*36*t)*.35
    save(roar, ASSETS/'sounds/rocket.ogg'); k = int(.8*rate); save(roar[:k]*np.clip(np.minimum(t[:k], .8 - t[:k])/.12, 0, 1), RP/'sounds/aircraft/rocket.ogg')
    n = int(3.2*rate); t = np.arange(n)/rate; h = r.standard_normal(n); inn = np.clip(np.sin(np.pi*t/1.2), 0, 1)*(t < 1.2); out = np.clip(np.sin(np.pi*(t - 1.6)/1.5), 0, 1)*(t > 1.6)
    save((soft(h, 14) - soft(h, 60))*inn*1.2 + (soft(h, 30) - soft(h, 140))*out*1.5, ASSETS/'sounds/suit_breath.ogg', RP/'sounds/aircraft/suit_breath.ogg')

if __name__ == '__main__':
    skin(); textures(); earth()
    for n, img in icons().items(): picture(img, ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
    for k, folder in enumerate(('humanoid', 'humanoid_leggings')): picture(D.worn(k, worn), ASSETS/f'textures/entity/equipment/{folder}/space.png', RP/f'textures/models/armor/ls_space_{k + 1}.png')
    java(); bedrock()
    if '--sounds' in sys.argv: sounds()
