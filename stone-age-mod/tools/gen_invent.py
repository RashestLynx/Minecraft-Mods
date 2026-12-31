"""What people invented, age by age, for both editions: plow, sundial, steam engine, telegraph, generator, light bulb, radio, security camera, computer and scout drone.
Run: python tools/gen_invent.py"""
import json, random
import gen_aircraft as A
import gen_ferals as T
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture, rgb
from gen_camp import noise
from gen_rocket import add
LS = DATA/'living_seasons'

ITEMS = {'plow': 'Plow', 'scout_drone': 'Scout Drone'}
BLOCKS = {'sundial': 'Sundial', 'steam_engine': 'Steam Engine', 'telegraph': 'Telegraph', 'generator': 'Power Generator', 'light_bulb': 'Light Bulb', 'radio': 'Radio', 'security_camera': 'Security Camera', 'computer': 'Computer'}
LASTS = {'plow': 900, 'scout_drone': 60}
TIPS = {'plow': 'Tills three rows at once. Sneak for one block', 'scout_drone': 'Flies up and tells you which enemies are around', 'sundial': 'Shows the time while the sun is on it', 'steam_engine': 'Hold raw metal and use it: twice the ingots for a bit of coal', 'telegraph': 'Use it and all the others tick. Hold something with a name to send that name',
    'generator': 'Burns coal. Lights every bulb within 24 blocks', 'light_bulb': 'Hangs from the ceiling. Needs a running Power Generator within 24 blocks', 'radio': 'Use it to change the station', 'security_camera': 'Tells you when something dangerous comes within 12 blocks of it', 'computer': 'Shows what your cameras saw, your power and what is around. Needs a running Power Generator'}
WORDS = {'time': 'It is about %s', 'no_sun': 'There is no sun on it', 'raw': 'Hold raw metal, up to 8 at a time', 'coal': 'It needs coal or charcoal', 'steam_busy': 'It is still running', 'sent': 'Sent to %s telegraphs', 'alone': 'There is no other telegraph. Build one more', 'wire': 'Telegraph: %s', 'sos': 'Help at %s %s %s!',
    'fuel': 'It runs for %s more minutes', 'no_fuel': 'It is out of fuel. Use it with coal', 'dark': 'It needs a running Power Generator within 24 blocks', 'playing': 'Now playing: %s', 'radio_off': 'Radio off', 'camera': 'Your camera at %s %s %s sees: %s', 'camera_on': 'It watches for you now', 'computer': 'Computer', 'power': 'Generators running nearby: %s. Fuel for %s more minutes', 'no_seen': 'Your cameras saw nothing yet',
    'seen': 'Seen: %s, at %s %s %s', 'clear': 'No enemies within %s blocks', 'enemies': 'Enemies within %s blocks: %s', 'one': '%s, %s blocks %s', 'roof': 'The drone needs open sky', 'n': 'north', 'ne': 'northeast', 'e': 'east', 'se': 'southeast', 's': 'south', 'sw': 'southwest', 'w': 'west', 'nw': 'northwest'}

INK = {'#': '#26282e', 'W': '#eef1f5', 'w': '#c4cad3', 'v': '#8f97a5', 'k': '#4c525e', 'B': '#f0bc74', 'b': '#c98a42', 'c': '#8e5a26', 'T': '#a9764a', 't': '#7a5030', 'R': '#e8473a', 'G': '#62d86a', 'S': '#7fd0f0'}
PICTURES = {'plow': """
................
.##........##...
#TT#......#TT#..
#tTT#....#TTt#..
.#tTT#..#TTt#...
..#tTT##TTt#....
...#tTTTTt#.....
....#tTTt###....
....#TTTT#bB#...
...#TTt#TT#bB#..
..#TTt#c#TT#bB#.
.#TTt#.#c#T#bB#.
.#Tt#...#cbbbB#.
..##.....#cbbB#.
..........#cb#..
...........##...""", 'scout_drone': """
................
.wwwww....wwwww.
...#........#...
...##......##...
....#k####k#....
.....#WWwv#.....
....#WWwwvv#....
....#Ww##vv#....
....#Ww#S#v#....
....#kww#vk#....
.....#kkkR#.....
....#k####k#....
...##......##...
...#........#...
.wwwww....wwwww.
................"""}
def icon(rows):
    rows = rows.strip('\n').split('\n'); assert len(rows) == 16 and all(len(r) == 16 for r in rows), [len(r) for r in rows]
    img = Image.new('RGBA', (16, 16))
    for y, r in enumerate(rows):
        for x, c in enumerate(r):
            if c != '.': img.putpixel((x, y), (*rgb(INK[c]), 255))
    return img

def tiles():
    out, rnd = {}, random.Random(77)
    def tile(n, f): out[n] = Image.new('RGBA', (16, 16)); [out[n].putpixel((x, y), noise(rnd, f(x, y), 4)) for x in range(16) for y in range(16)]
    metal = lambda a, b, c: lambda x, y: c if y == 15 or x == 15 else a if y == 0 or x == 0 else c if (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)) else b
    tile('in_iron', metal((150, 154, 162), (98, 103, 112), (58, 62, 70))); tile('in_dark', metal((74, 78, 88), (46, 49, 57), (28, 30, 36))); tile('in_red', metal((214, 84, 70), (172, 46, 38), (112, 26, 24))); tile('in_white', metal((244, 246, 248), (222, 225, 230), (176, 181, 190)))
    tile('in_brass', metal((250, 214, 130), (208, 158, 70), (142, 98, 36))); tile('in_stone', lambda x, y: (150, 148, 144) if (x*5 + y*3) % 11 < 4 else (132, 130, 127) if y % 8 else (112, 110, 107))
    tile('in_wood', lambda x, y: (92, 56, 30) if y % 5 == 4 else (132, 84, 46) if (x + y//5*3) % 7 else (112, 70, 38)); tile('in_cloth', lambda x, y: (186, 160, 112) if (x + y) % 2 else (142, 116, 76))
    # Twelve lines around the middle
    tile('in_dial', lambda x, y: (96, 62, 24) if abs(x - 7.5) > 5 and abs(y - 7.5) < 1 or abs(y - 7.5) > 5 and abs(x - 7.5) < 1 or abs(abs(x - 7.5) - abs(y - 7.5)) < .1 and abs(x - 7.5) > 3 else (208, 158, 70) if (x - 7.5)**2 + (y - 7.5)**2 < 56 else (166, 118, 48))
    tile('in_bulb', lambda x, y: (150, 152, 140) if (x + y) % 5 else (176, 178, 166)); tile('in_bulb_lit', lambda x, y: (255, 240, 170) if (x + y) % 5 else (255, 252, 224))
    tile('in_screen', lambda x, y: (92, 232, 120) if y in (3, 5, 7, 10, 12) and 1 < x < 5 + y*7 % 9 else (12, 34, 22)); tile('in_keys', lambda x, y: (60, 64, 74) if x % 3 == 2 or y % 3 == 2 else (196, 200, 208))
    tile('in_fire', lambda x, y: (255, 206, 72) if (x*7 + y*3) % 5 == 0 else (226, 92, 14) if (x + y*2) % 3 else (250, 150, 30)); tile('in_lens', lambda x, y: (150, 220, 250) if (x, y) in ((5, 5), (6, 5), (5, 6)) else (24, 34, 52))
    return out
I, K, R, W, B, S, D, C = 'in_iron', 'in_dark', 'in_red', 'in_white', 'in_brass', 'in_stone', 'in_wood', 'in_cloth'
ENGINE = [(1, 0, 2, 4, 3, 5, K), (12, 0, 2, 15, 3, 5, K), (1, 0, 11, 4, 3, 14, K), (12, 0, 11, 15, 3, 14, K), (2, 3, 2, 14, 11, 14, I), (1.6, 4, 4, 14.4, 5, 12, B), (1.6, 9, 4, 14.4, 10, 12, B), (3, 11, 3, 13, 12.5, 13, I), (4, 12, 4, 7, 21, 7, K), (3.5, 20, 3.5, 7.5, 22, 7.5, B), (10, 12.5, 7, 12, 15, 9, B), (14, 1, 4, 16, 9, 12, R), (13.5, 4, 7, 16.5, 6, 9, B)]
GEN = [(0, 0, 2, 2, 14, 3, K), (0, 0, 13, 2, 14, 14, K), (14, 0, 2, 16, 14, 3, K), (14, 0, 13, 16, 14, 14, K), (0, 13, 2, 16, 14, 3, K), (0, 13, 13, 16, 14, 14, K), (2, 1, 3, 14, 7, 13, I), (3, 9, 3.5, 13, 13, 12.5, R), (3, 7, 5, 8, 9, 11, K), (10, 7, 9, 12, 12, 13.5, K)]
SHAPES = {'sundial': [(3, 0, 3, 13, 2, 13, S), (5, 2, 5, 11, 9, 11, S), (3, 9, 3, 13, 10.5, 13, S), (3.5, 10.5, 3.5, 12.5, 11, 12.5, 'in_dial'), (7.5, 11, 5, 8.5, 12.5, 11, B), (7.5, 12.5, 7, 8.5, 14, 11, B), (7.5, 14, 9, 8.5, 15.5, 11, B)],
    'steam_engine': [*ENGINE, (5, 4, 13.8, 11, 8, 14.3, K)], 'steam_engine_lit': [*ENGINE, (5, 4, 13.8, 11, 8, 14.3, 'in_fire')],
    'telegraph': [(2, 0, 3, 14, 2, 13, D), (3, 2, 4, 6, 6, 7, B), (10, 2, 4, 13, 6, 7, B), (3.5, 6, 4.5, 5.5, 7, 6.5, K), (10.5, 6, 4.5, 12.5, 7, 6.5, K), (7, 3, 5, 9, 4, 12, I), (7.3, 2, 8, 8.7, 3, 9.5, K), (6.5, 4, 10, 9.5, 5.5, 13, K)],
    'generator': [*GEN, (3, 3, 12.8, 6, 6, 13.3, K)], 'generator_lit': [*GEN, (3, 3, 12.8, 6, 6, 13.3, 'in_bulb_lit')],
    'light_bulb': [(5.5, 14.5, 5.5, 10.5, 16, 10.5, K), (7, 11, 7, 9, 14.5, 9, B), (5.5, 5, 5.5, 10.5, 11, 10.5, 'in_bulb')], 'light_bulb_lit': [(5.5, 14.5, 5.5, 10.5, 16, 10.5, K), (7, 11, 7, 9, 14.5, 9, B), (5.5, 5, 5.5, 10.5, 11, 10.5, 'in_bulb_lit')],
    'radio': [(1, 0, 5, 15, 10, 11, D), (2, 1.5, 11, 9, 8.5, 11.4, C), (10, 5, 11, 14, 8.5, 11.4, 'in_dial'), (10, 2, 11, 11.5, 3.5, 12, B), (12.5, 2, 11, 14, 3.5, 12, B), (12.6, 10, 6, 13.4, 20, 6.8, I)],
    'security_camera': [(5, 9, 0, 11, 15, 1, K), (7, 11, 1, 9, 13, 5, I), (5, 9.5, 4, 11, 14, 13, W), (4.5, 14, 4, 11.5, 14.6, 14, K), (6.2, 10.2, 13, 9.8, 13.2, 13.8, 'in_lens'), (10, 10, 13, 10.7, 10.7, 13.4, R)],
    'computer': [(0, 5, 4, 16, 16, 7, K), (1, 6, 7, 15, 15, 7.3, 'in_dark'), (6, 1, 4, 10, 5, 7, K), (4, 0, 3, 12, 1, 8, K), (1, 0, 9.5, 12, 1, 14, 'in_keys'), (13, 0, 10, 15, 1, 13, W)], 'computer_lit': [(0, 5, 4, 16, 16, 7, K), (1, 6, 7, 15, 15, 7.3, 'in_screen'), (6, 1, 4, 10, 5, 7, K), (4, 0, 3, 12, 1, 8, K), (1, 0, 9.5, 12, 1, 14, 'in_keys'), (13, 0, 10, 15, 1, 13, W)]}
LIT = {'steam_engine': 10, 'generator': 7, 'light_bulb': 15, 'computer': 7}
# What people bump into and point at, looking north
BOX = {'sundial': (3, 0, 3, 13, 11, 13), 'steam_engine': (1, 0, 2, 16, 13, 14), 'telegraph': (2, 0, 3, 14, 7, 13), 'generator': (0, 0, 2, 16, 14, 14), 'light_bulb': (5, 5, 5, 11, 16, 11), 'radio': (1, 0, 5, 15, 10, 11), 'security_camera': (4, 9, 0, 12, 15, 14), 'computer': (0, 0, 3, 16, 16, 14)}

mc, own = lambda n: (f'minecraft:{n}',)*2, A.own
St, Br, Re, Cu, Co, Gl, Pl, Ba, Al, Si, Wo = A.S, own('bronze_ingot'), mc('redstone'), mc('copper_ingot'), mc('cobblestone'), mc('glass'), own('plastic'), own('battery'), A.A, own('silicon'), ('#minecraft:planks',)*2
RECIPES = {'plow': (['S S', ' S ', 'BBB'], {'S': mc('stick'), 'B': Br}, 1), 'sundial': ([' B ', 'BBB', 'CCC'], {'B': Br, 'C': Co}, 1), 'steam_engine': ([' P ', 'SBS', 'SFS'], {'P': mc('piston'), 'S': St, 'B': mc('bucket'), 'F': mc('furnace')}, 1), 'telegraph': ([' S ', 'CRC', 'WWW'], {'S': St, 'C': Cu, 'R': Re, 'W': Wo}, 1),
    'generator': (['SCS', 'BFB', 'SRS'], {'S': St, 'C': Cu, 'F': mc('furnace'), 'R': Re, 'B': Ba}, 1), 'light_bulb': ([' C ', 'GTG', ' G '], {'C': Cu, 'G': Gl, 'T': own('tungsten_ingot')}, 4), 'radio': (['  C', 'WBW', 'WRW'], {'C': Cu, 'W': Wo, 'B': Ba, 'R': Re}, 1),
    'security_camera': (['PPP', 'GBR', 'PPP'], {'P': Pl, 'G': Gl, 'B': Ba, 'R': Re}, 2), 'computer': (['PGP', 'SRS', 'AAA'], {'P': Pl, 'G': Gl, 'S': Si, 'R': Re, 'A': Al}, 1), 'scout_drone': (['PAP', 'ABA', 'PSP'], {'P': Pl, 'A': Al, 'B': Ba, 'S': Si}, 1)}
UNLOCK = {'plow': Br, 'sundial': Br, 'steam_engine': St, 'telegraph': St, 'generator': Ba, 'light_bulb': own('tungsten_ingot'), 'radio': Ba, 'security_camera': Pl, 'computer': Si, 'scout_drone': Si}
TURN = {'north': 0, 'east': 90, 'south': 180, 'west': 270}

def melts():
    """Raw metal and what a furnace makes of it. Both games know the same."""
    out = {'minecraft:raw_iron': 'minecraft:iron_ingot', 'minecraft:raw_copper': 'minecraft:copper_ingot', 'minecraft:raw_gold': 'minecraft:gold_ingot'}
    for f in sorted((LS/'recipe').glob('*_from_smelting.json')):
        d = json.loads(f.read_text(encoding='utf-8')); i = d['ingredient']
        if isinstance(i, str) and ':raw_' in i: out[i] = d['result']['id']
    return out

def art():
    for n, rows in PICTURES.items(): picture(icon(rows), ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
    for n, img in tiles().items(): picture(img, ASSETS/f'textures/block/{n}.png', RP/f'textures/blocks/ls_{n}.png')

def java():
    for n in ITEMS:
        write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/handheld' if n == 'plow' else 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}})
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
    for n, boxes in SHAPES.items(): T.model(n, boxes)
    # Seen from the front in the pockets
    for n in BLOCKS: merge(ASSETS/f'models/block/{n}.json', lambda d: d.update({'display': {'gui': {'rotation': [30, 45, 0], 'translation': [0, -1.5 if n in ('steam_engine', 'radio') else 0, 0], 'scale': [.52]*3 if n in ('steam_engine', 'radio') else [.62]*3}}}))
    turned = lambda model, f: {'model': f'living_seasons:block/{model}', **({'y': TURN[f]} if TURN[f] else {})}
    for n in BLOCKS:
        write(ASSETS/f'blockstates/{n}.json', {'variants': {f'facing={f},lit={l}': turned(n + ('_lit' if l == 'true' else ''), f) for f in TURN for l in ('false', 'true')} if n in LIT else {f'facing={f}': turned(n, f) for f in TURN}})
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:block/{n}'}})
        write(LS/f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'living_seasons:{n}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    add(DATA/'minecraft/tags/block/mineable/pickaxe.json', [f'living_seasons:{n}' for n in BLOCKS])
    write(LS/'tags/item/repairs/plow.json', {'values': ['living_seasons:bronze_ingot']}); write(LS/'tags/item/repairs/drone.json', {'values': ['living_seasons:plastic']})
    write(LS/'invent/melts.json', melts())
    for n, (rows, keys, many) in RECIPES.items():
        i = f'living_seasons:{n}'
        write(LS/f'recipe/{n}.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc' if n in BLOCKS else 'equipment', 'pattern': rows, 'key': {k: v[0] for k, v in keys.items()}, 'result': {'count': many, 'id': i}})
        write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': UNLOCK[n][0]}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': i}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [i]}})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({**{f'item.living_seasons.{n}': t for n, t in ITEMS.items()}, **{f'block.living_seasons.{n}': t for n, t in BLOCKS.items()}, **{f'living_seasons.tip.{n}': t for n, t in TIPS.items()}, **{f'living_seasons.invent.{k}': v for k, v in WORDS.items()}, 'entity.living_seasons.scout_drone': 'Scout Drone'}))

def bedrock():
    for n in ITEMS: write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'equipment'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 1, 'minecraft:hand_equipped': n == 'plow', f'ls:{n}': {}, 'minecraft:durability': {'max_durability': LASTS[n]},
        'minecraft:repairable': {'repair_items': [{'items': ['ls:bronze_ingot' if n == 'plow' else 'ls:plastic'], 'repair_amount': 'query.max_durability * 0.25'}]}}}})
    for n, (rows, keys, many) in RECIPES.items():
        A.recipe(n, rows, keys, 'crafting_table')
        merge(BP/f'recipes/wild/{n}.json', lambda d: d['minecraft:recipe_shaped'].update({'result': {'item': f'ls:{n}', 'count': many}, 'unlock': [{'item': UNLOCK[n][1]}]}))
    for n, boxes in SHAPES.items(): T.geo(n, {'all': boxes})
    stuff = lambda t: {'texture': f'ls_{t}', 'render_method': 'opaque'}
    look = lambda s: {'minecraft:geometry': f'geometry.ls.{s}', 'minecraft:material_instances': {'*': stuff(SHAPES[s][0][6]), **{b[6]: stuff(b[6]) for b in SHAPES[s]}}}
    way = "q.block_state('minecraft:cardinal_direction')"
    turns = [{'condition': f"{way} == '{f}'", 'components': {'minecraft:transformation': {'rotation': [0, r, 0]}}} for f, r in {'west': 90, 'south': 180, 'east': 270}.items()]
    for n in BLOCKS:
        x, y, z, a, b, c = BOX[n]; box = {'origin': [x - 8, y, z - 8], 'size': [a - x, b - y, c - z]}
        ticks = {'light_bulb': 20, 'computer': 20, 'security_camera': 20, 'steam_engine': 10, 'generator': 20}.get(n)
        write(BP/f'blocks/invent/{n}.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'items'}, 'traits': {'minecraft:placement_direction': {'enabled_states': ['minecraft:cardinal_direction'], 'y_rotation_offset': 0}}, **({'states': {'ls:lit': [False, True]}} if n in LIT else {})},
            'components': {**look(n), 'minecraft:display_name': f'tile.ls:{n}.name', 'minecraft:light_dampening': 0, 'minecraft:map_color': '#8f97a5', 'minecraft:collision_box': box, 'minecraft:selection_box': box, 'minecraft:destructible_by_explosion': {'explosion_resistance': 4}, f'ls:{n}': {},
                'minecraft:destructible_by_mining': {'seconds_to_destroy': .5 if n == 'light_bulb' else 2, 'item_specific_speeds': [{'item': {'tags': "q.any_tag('minecraft:is_pickaxe')"}, 'destroy_speed': .3 if n == 'light_bulb' else .5}]}, 'tag:minecraft:is_pickaxe_item_destructible': {}, **({'minecraft:tick': {'interval_range': [ticks, ticks], 'looping': True}} if ticks else {})},
            'permutations': [*turns, *([{'condition': "q.block_state('ls:lit')", 'components': {**look(n + '_lit'), 'minecraft:light_emission': LIT[n]}}] if n in LIT else [])]}})
    # The drone that flies: white on the left half of its picture, dark on the right
    both = Image.new('RGBA', (32, 16)); t = tiles(); both.paste(t['in_white'], (0, 0)); both.paste(t['in_dark'], (16, 0)); both.save(RP/'textures/entity/ls_flying_drone.png')
    cube = lambda x, y, z, a, b, c, dark: {'origin': [x, y, z], 'size': [a - x, b - y, c - z], 'uv': {k: {'uv': [16*dark, 0], 'uv_size': [min(16, i), min(16, j)]} for k, i, j in (('north', a - x, b - y), ('south', a - x, b - y), ('east', c - z, b - y), ('west', c - z, b - y), ('up', a - x, c - z), ('down', a - x, c - z))}}
    arms = [(x, z) for x in (-6, 6) for z in (-6, 6)]
    write(RP/'models/entity/ls_flying_drone.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.flying_drone', 'texture_width': 32, 'texture_height': 16, 'visible_bounds_width': 2, 'visible_bounds_height': 1, 'visible_bounds_offset': [0, .3, 0]}, 'bones': [
        {'name': 'body', 'pivot': [0, 0, 0], 'cubes': [cube(-3, 1, -4, 3, 4, 4, 0), cube(-1, 0, -5, 1, 2, -3, 1), cube(-6.5, 2, -6.5, 6.5, 3, -5.5, 1), cube(-6.5, 2, 5.5, 6.5, 3, 6.5, 1), cube(-6.5, 2, -6.5, -5.5, 3, 6.5, 1), cube(5.5, 2, -6.5, 6.5, 3, 6.5, 1)]},
        *[{'name': f'rotor{i}', 'parent': 'body', 'pivot': [x, 4, z], 'cubes': [cube(x - 4, 3.5, z - .5, x + 4, 4, z + .5, 0)]} for i, (x, z) in enumerate(arms)]]}]})
    write(RP/'animations/ls_flying_drone.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.flying_drone.spins': {'loop': True, 'bones': {f'rotor{i}': {'rotation': [0, 'query.life_time * 1400', 0]} for i in range(4)}}}})
    write(RP/'entity/wild/flying_drone.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:flying_drone', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/entity/ls_flying_drone'}, 'geometry': {'default': 'geometry.ls.flying_drone'}, 'animations': {'spins': 'animation.ls.flying_drone.spins'}, 'scripts': {'animate': ['spins']}, 'render_controllers': ['controller.render.default']}}})
    write(BP/'entities/wild/flying_drone.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': 'ls:flying_drone', 'is_spawnable': False, 'is_summonable': True}, 'components': {'minecraft:type_family': {'family': ['inanimate']}, 'minecraft:collision_box': {'width': .6, 'height': .3}, 'minecraft:physics': {'has_gravity': False, 'has_collision': False}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:health': {'value': 1, 'max': 1}, 'minecraft:damage_sensor': {'triggers': [{'cause': 'all', 'deals_damage': 'no'}]}, 'minecraft:conditional_bandwidth_optimization': {}}}})
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in tiles()}))
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in ITEMS}))
    merge(RP/'blocks.json', lambda d: d.update({f'ls:{n}': {'sound': 'stone' if n == 'sundial' else 'glass' if n == 'light_bulb' else 'wood' if n in ('radio', 'telegraph') else 'iron'} for n in BLOCKS}))
    b = lambda i: i.replace('living_seasons:', 'ls:')
    write(BP/'scripts/inventwords.js', '/** Written by tools/gen_invent.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n/** Raw metal and what the steam engine makes of it. */\nexport const MELTS = ' + json.dumps({b(k): b(v) for k, v in melts().items()}, indent=2) + ';\n')
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'item.ls:{n}': t for n, t in ITEMS.items()}, **{f'tile.ls:{n}.name': t for n, t in BLOCKS.items()}, 'entity.ls:flying_drone.name': 'Scout Drone'}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))

if __name__ == '__main__':
    art(); java(); bedrock(); print(len(melts()), 'metals')
