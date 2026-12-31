"""The medieval part of the Iron Age, for both editions: knight armor, longsword, mace, halberd, castle gate, drawbridge, catapult and printing press.
Run: python tools/gen_castle.py"""
import json, math, random, sys
from pathlib import Path
import gen_aircraft as A
import gen_desert as D
import gen_ferals as T
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture, rgb
from gen_camp import noise
from gen_rocket import add
sys.path.insert(0, str(Path(__file__).parent/'extras'))
import art as X
from bedrock import melee, WOOD
LS = DATA/'living_seasons'

ARMOR = {'knight_helmet': 'Knight Helmet', 'knight_chestplate': 'Knight Breastplate', 'knight_leggings': 'Knight Leg Armor', 'knight_boots': 'Knight Boots'}
WEAPONS = {'longsword': 'Longsword', 'flanged_mace': 'Flanged Mace', 'halberd': 'Halberd'}
BLOCKS = {'castle_gate': 'Castle Gate', 'drawbridge': 'Drawbridge', 'catapult': 'Catapult', 'printing_press': 'Printing Press'}
HIDDEN = {'drawbridge_board': 'Drawbridge'}
TIPS = {'knight_helmet': 'Stronger than iron', 'knight_chestplate': 'Stronger than iron', 'knight_leggings': 'Stronger than iron', 'knight_boots': 'Stronger than iron', 'longsword': 'Reaches further than a sword', 'flanged_mace': 'Dazes whoever it hits', 'halberd': 'Slow, but reaches the furthest',
    'castle_gate': 'Use it to raise or lower the whole gate', 'drawbridge': 'Place it at the edge of a moat, looking across. Use it to lower or raise it', 'catapult': 'Use it with cobblestone, TNT or a fire charge. Look up to throw further', 'printing_press': 'Hold a written book and use it. A copy takes a book and an ink sac'}
WORDS = {'press_needs': 'A copy takes a book and an ink sac', 'press_hold': 'Hold a written book', 'catapult_needs': 'Use it with cobblestone, stone, TNT or a fire charge', 'catapult_winding': 'It is still being wound up', 'bridge_blocked': 'Something is in the way of the drawbridge'}

# ---------------------------------------------------------------- weapons, drawn like the others
def longsword(s, k):
    """A knight's sword: a long blade with a groove, a straight guard and a round pommel."""
    if 0 <= s <= 4 and abs(k) <= 3 - (s in (0, 4)): return 'gold', X.round_(k, 3)
    if 5 <= s <= 17 and abs(k) <= 1.6: return 'leather', max(1, X.round_(k, 2) + (1 if (s + k) % 5 < 2 else 0))
    if 18 <= s <= 20 and abs(k) <= 10: return 'gold', 4 if k < -7 else 3 if k < 0 else 2
    if 21 <= s <= 62:
        w = 3.1 if s < 54 else 3.1*(62.5 - s)/8.5
        if abs(k) <= w: return 'steel', 1 if abs(k) < .8 and s < 48 else 4 if k < 0 else 2
def flanged_mace(s, k):
    """Six flanges around a ball of iron, on a shaft with a grip of leather."""
    if 36 <= s <= 56:
        d = (s - 46)/10; w = 10.5*math.sqrt(max(0, 1 - d*d*.8)) if s % 5 or abs(k) < 4 else 6
        if abs(k) <= w:
            if abs(k) in (4, 5) : return 'iron', 0
            return 'steel', 4 if k < -5 else 3 if k < 0 else 2 if k < 5 else 1
    if 57 <= s <= 60 and abs(k) <= 61 - s: return 'gold', 3
    if 1 <= s <= 35 and abs(k) <= 2:
        if s <= 3: return 'gold', 3
        if s <= 15: return 'leather', max(1, X.round_(k, 2) + (1 if (s + k) % 6 < 2 else 0))
        return 'iron', X.round_(k, 2) + 1
def halberd(s, k):
    """An axe blade on one side, a hook on the other and a spike on top."""
    if 3 <= k <= 13:
        high = 3 + (k - 3)*.55
        if abs(s - 44) <= high: return 'steel', 4 if k > 11 else 2 if s < 44 else 3
    if -11 <= k <= -3 and abs(s - 44 + (-k - 3)*.5) <= 3.4*(1 - (-k - 3)/9) + .4: return 'steel', 2
    if 50 <= s <= 62 and abs(k) <= 2.6*(62.5 - s)/12: return 'steel', 4 if k <= 0 else 2
    if 38 <= s <= 50 and abs(k) <= 2: return 'iron', X.round_(k, 2) + 1
    if 0 <= s <= 37 and abs(k) <= 1.5: return 'wood', X.round_(k, 1.5)

# ---------------------------------------------------------------- armor
def worn(part, face, i, j, legs, rnd):
    light, mid, dark, line, gold, chain = (214, 219, 226), (182, 188, 198), (142, 149, 161), (44, 48, 56), (222, 178, 70), (108, 114, 126)
    flat = face in ('up', 'down'); steel = light if i in (1, 2) and not flat else dark if i == 0 or j % 6 == 5 else mid; mail = chain if (i + j) % 2 else (78, 84, 95)
    if part == 'head':
        if face == 'north':
            if j == 3 and i not in (0, 7): return line if i not in (3, 4) else gold
            if i in (3, 4): return gold
            if j in (5, 6) and i in (1, 2, 5, 6) and (i + j) % 2: return line
        if face == 'up' and i in (3, 4): return (186, 40, 36)
        if face == 'south' and i in (3, 4) and j < 6: return (150, 28, 26)
        return gold if not flat and j == 7 else steel
    if part == 'body':
        if legs: return None if flat or j < 7 else gold if j == 8 else mail
        if face == 'north' and i in (3, 4) and 1 < j < 9: return light if i == 3 else dark
        return gold if not flat and j in (0, 10) else mail if not flat and j > 10 else steel
    if part == 'arm': return gold if not flat and j == 3 else mail if not flat and j in (4, 5, 6) else steel if j > 6 or j < 3 or flat else mid
    if legs: return None if face == 'down' or not flat and j > 9 else gold if not flat and j == 5 and face == 'north' else mail if j in (6, 7) and face == 'south' else steel
    return None if face == 'up' or not flat and j < 6 else gold if not flat and j == 6 else dark if face == 'down' else steel
INK = {'#': '#23262d', 'W': '#eef1f5', 'w': '#ccd2da', 'v': '#a4abb8', 'u': '#787f8d', 'k': '#3c414b', 'Y': '#f6d878', 'y': '#d8a53c', 'R': '#d8382e', 'r': '#96201e'}
PICTURES = {'knight_helmet': """
................
.......RR.......
......RRrr......
.....#RRrr#.....
....#WWyvvu#....
...#WWwyvvvu#...
...#Wwwyvvvu#...
...#k###k###k...
...#WwwYvvvu#...
...#WwwyvvvU#...
...#Wk#y#kvu#...
...#Ww#y#vvu#...
...#Wk#y#kvu#...
...#YyyyyyyY#...
....########....
................""", 'knight_chestplate': """
................
..###......###..
.#WwY#....#Yvu#.
.#WwvY####Yvvu#.
.#yyWwvyyvvuyy#.
.#kuWwwvvvvuuk#.
..##WwwWvvvu##..
...#WwwWvvvu#...
...#WwwWvvvu#...
...#WwwWvvvu#...
...#YyyyyyyY#...
...#ukukukuk#...
...#kukukuku#...
....########....
................
................""", 'knight_leggings': """
................
...##########...
...#YyyyyyyY#...
...#ukukukuk#...
...#WwvkkWvu#...
...#Wwv##Wvu#...
...#Wwv##Wvu#...
...#Yyy##Yyy#...
...#Wwv##Wvu#...
...#Wwv##Wvu#...
...#Wwv##Wvu#...
...#Wvu##Wvu#...
...####..####...
................
................
................""", 'knight_boots': """
................
................
................
...####..####...
...#Yy#..#Yy#...
...#Ww#..#Wv#...
...#Ww#..#Wv#...
...#wv#..#wv#...
.###wv#..#wv###.
#WWwwv#..#wvvvu#
#Wwwvu#..#wvvuu#
#uuuuu#..#uuuuu#
.#####....#####.
................
................
................"""}
def icon(rows):
    rows = rows.strip('\n').split('\n'); assert len(rows) == 16 and all(len(r) == 16 for r in rows), [len(r) for r in rows]
    img = Image.new('RGBA', (16, 16))
    for y, r in enumerate(rows):
        for x, c in enumerate(r):
            if c != '.': img.putpixel((x, y), (*rgb(INK[c.lower() if c == 'U' else c]), 255))
    return img

# ---------------------------------------------------------------- blocks. Boxes in sixteenths. Whoever places one looks to the north.
def tiles():
    out, rnd = {}, random.Random(31)
    def tile(n, f): out[n] = Image.new('RGBA', (16, 16)); [out[n].putpixel((x, y), noise(rnd, f(x, y), 4)) for x in range(16) for y in range(16)]
    tile('ca_planks', lambda x, y: (74, 50, 28) if y % 4 == 3 else (112, 78, 44) if (x*3 + y//4*7) % 13 < 3 else (128, 91, 52) if y % 4 else (142, 103, 61))
    tile('ca_beam', lambda x, y: (70, 47, 26) if x in (0, 15) else (104, 72, 40) if (x + y//5) % 4 else (88, 60, 33))
    tile('ca_iron', lambda x, y: (150, 156, 166) if x % 8 == 1 or y == 0 else (62, 66, 74) if x % 8 == 7 or y == 15 else (104, 110, 120))
    tile('ca_rope', lambda x, y: (196, 170, 116) if (x + y) % 4 < 2 else (150, 124, 78))
    tile('ca_paper', lambda x, y: (70, 66, 60) if y % 3 == 1 and 1 < x < 14 and (x*5 + y) % 7 else (236, 228, 204))
    return out
P_, B_, I_, R_, W_ = 'ca_planks', 'ca_beam', 'ca_iron', 'ca_rope', 'ca_paper'
wheel = lambda x, z: [(x, 0, z + 1, x + 2, 7, z + 6, B_), (x, 1, z, x + 2, 6, z + 7, B_), (x - .2, 2.5, z + 2.5, x + 2.2, 4.5, z + 4.5, I_)]
FRAME = [(1, 4, -5, 3, 7, 21, B_), (13, 4, -5, 15, 7, 21, B_), (3, 4, -4, 13, 6, -1, P_), (3, 4, 17, 13, 6, 20, P_), *wheel(-1, -4), *wheel(-1, 13), *wheel(15, -4), *wheel(15, 13),
    (1, 7, 2, 3, 20, 5, B_), (13, 7, 2, 15, 20, 5, B_), (1, 18, 1, 15, 21, 4, R_), (3, 7, 5, 13, 9, 7, R_)]
strap = lambda y, Y, z, Z: [(2, y, z, 4, Y, Z, I_), (12, y, z, 14, Y, Z, I_)]
SHAPES = {
    'castle_gate': [*((x, 0, 7, x + 2, 16, 9, I_) for x in (1, 5, 9, 13)), (0, 3, 6.5, 16, 5, 9.5, I_), (0, 11, 6.5, 16, 13, 9.5, I_)],
    'castle_gate_top': [*((x, 12, 7, x + 2, 16, 9, I_) for x in (1, 5, 9, 13)), *((x + .5, 10, 7.5, x + 1.5, 12, 8.5, I_) for x in (1, 5, 9, 13)), (0, 14, 6.5, 16, 16, 9.5, I_)],
    'castle_gate_gone': [(0, 15.9, 7.9, .1, 16, 8, I_)],
    'drawbridge': [(0, 0, 0, 16, 16, 16, P_), *strap(0, 16.2, -.2, 16.2)],
    'drawbridge_board': [(0, 13, 0, 16, 16, 16, P_), *strap(12.7, 16.2, 0, 16)],
    'drawbridge_board_up': [(0, 0, 0, 16, 16, 3, P_), *strap(0, 16, -.2, 3.3)],
    'catapult': [*FRAME, (7, 8, 5, 9, 10, 18, B_), (5, 8, 16, 11, 9, 22, P_), (5, 9, 16, 6, 11, 22, P_), (10, 9, 16, 11, 11, 22, P_), (6, 9, 21, 10, 11, 22, P_), (6, 9, 16, 10, 11, 17, P_)],
    'catapult_thrown': [*FRAME, (7, 8, 5, 9, 18, 7, B_), (5, 16, 5, 11, 22, 6, P_), (5, 16, 6, 6, 22, 8, P_), (10, 16, 6, 11, 22, 8, P_), (6, 21, 6, 10, 22, 8, P_)],
    'printing_press': [*((x, 0, z, x + 2, 8, z + 2, B_) for x in (1, 13) for z in (2, 12)), (0, 8, 1, 16, 10, 15, P_), (3, 10, 3, 13, 11, 13, I_), (4, 11, 4, 12, 11.4, 12, W_), (0, 10, 6, 2, 22, 10, B_), (14, 10, 6, 16, 22, 10, B_), (2, 19, 5.5, 14, 22, 10.5, B_),
        (7, 14, 7, 9, 19, 9, I_), (4, 12.5, 4, 12, 14, 12, P_), (3, 15.5, 7.5, 13, 16.5, 8.5, B_)]}

mc = lambda n: (f'minecraft:{n}',)*2
I, G, L, N, S, P, O, C = mc('iron_ingot'), mc('gold_ingot'), mc('leather'), mc('iron_nugget'), mc('stick'), ('#minecraft:planks',)*2, ('#minecraft:logs',)*2, mc('string')
# The lowest row starts with what unlocks it on Bedrock.
RECIPES = {'knight_helmet': (['IGI', 'ILI'], 1), 'knight_chestplate': (['ILI', 'IGI', 'III'], 1), 'knight_leggings': (['IGI', 'ILI', 'I I'], 1), 'knight_boots': (['IGI', 'L L'], 1),
    'longsword': ([' I ', ' I ', 'NSN'], 1), 'flanged_mace': (['III', 'III', ' S '], 1), 'halberd': ([' II', ' SI', 'S  '], 1),
    'castle_gate': (['BIB', 'BIB', 'BIB'], 6), 'drawbridge': (['PPP', 'PPP', 'ICI'], 1), 'catapult': (['IC ', 'PPP', 'O O'], 1), 'printing_press': (['PIP', 'PIP', 'O O'], 1)}
KEYS = {'I': I, 'G': G, 'L': L, 'N': N, 'S': S, 'P': P, 'O': O, 'C': C, 'B': mc('iron_bars')}
SLOTS = {'longsword': melee(8, .7, 420, 'minecraft:iron_ingot', reach=4.2), 'flanged_mace': melee(8, .9, 480, 'minecraft:iron_ingot'), 'halberd': melee(9, 1.2, 420, 'minecraft:iron_ingot', 'axe', reach=5, dig=WOOD(6))}
WORTH = {'helmet': (3, 240), 'chestplate': (7, 350), 'leggings': (5, 330), 'boots': (3, 285)}
TURN = {'north': 0, 'east': 90, 'south': 180, 'west': 270}

def art():
    for n, f in (('longsword', longsword), ('flanged_mace', flanged_mace), ('halberd', halberd)): picture(X.slant(f).image(), ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
    for n, rows in PICTURES.items(): picture(icon(rows), ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
    for k, folder in enumerate(('humanoid', 'humanoid_leggings')): picture(D.worn(k, worn), ASSETS/f'textures/entity/equipment/{folder}/knight.png', RP/f'textures/models/armor/ls_knight_{k + 1}.png')
    for n, img in tiles().items(): picture(img, ASSETS/f'textures/block/{n}.png', RP/f'textures/blocks/ls_{n}.png')

def java():
    from java import held
    sizes = {'longsword': (1.45, 5.2), 'flanged_mace': (1.15, 5), 'halberd': (1.75, 5.6)}
    for n in (*ARMOR, *WEAPONS):
        write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}, **({'display': held(*sizes[n])} if n in sizes else {})})
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
    write(ASSETS/'equipment/knight.json', {'layers': {k: [{'texture': 'living_seasons:knight'}] for k in ('humanoid', 'humanoid_leggings')}})
    for n, boxes in SHAPES.items():
        T.model(n, boxes)
        if n in ('catapult', 'printing_press'):
            k = .42 if n == 'catapult' else .5
            merge(ASSETS/f'models/block/{n}.json', lambda d: d.update({'display': {'gui': {'rotation': [30, 45, 0], 'translation': [0, -1, 0], 'scale': [k]*3}, 'fixed': {'scale': [k]*3}, 'ground': {'translation': [0, 3, 0], 'scale': [k/2]*3}}}))
    turned = lambda model, f: {'model': f'living_seasons:block/{model}', **({'y': TURN[f]} if TURN[f] else {})}
    states = {'castle_gate': {f'facing={f},open={o},top={t}': turned('castle_gate' if o == 'false' else 'castle_gate_top' if t == 'true' else 'castle_gate_gone', f) for f in TURN for o in ('false', 'true') for t in ('false', 'true')},
        'drawbridge': {f'facing={f}': turned('drawbridge', f) for f in TURN}, 'drawbridge_board': {f'facing={f},up={u}': turned('drawbridge_board' + ('_up' if u == 'true' else ''), f) for f in TURN for u in ('false', 'true')},
        'catapult': {f'facing={f},ready={r}': turned('catapult' if r == 'true' else 'catapult_thrown', f) for f in TURN for r in ('false', 'true')}, 'printing_press': {f'facing={f}': turned('printing_press', f) for f in TURN}}
    for n, v in states.items(): write(ASSETS/f'blockstates/{n}.json', {'variants': v})
    for n in BLOCKS:
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:block/{n}'}})
        write(LS/f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'living_seasons:{n}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    add(DATA/'minecraft/tags/block/mineable/pickaxe.json', ['living_seasons:castle_gate']); add(DATA/'minecraft/tags/block/mineable/axe.json', [f'living_seasons:{n}' for n in ('drawbridge', 'drawbridge_board', 'catapult', 'printing_press')])
    for t, p in (('head_armor', 'helmet'), ('chest_armor', 'chestplate'), ('leg_armor', 'leggings'), ('foot_armor', 'boots')): add(DATA/f'minecraft/tags/item/{t}.json', [f'living_seasons:knight_{p}'])
    write(LS/'tags/item/repairs/knight.json', {'values': ['minecraft:iron_ingot']})
    for n, (rows, many) in RECIPES.items():
        used = {c for r in rows for c in r if c != ' '}; i = f'living_seasons:{n}'
        write(LS/f'recipe/{n}.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc' if n in BLOCKS else 'equipment', 'pattern': rows, 'key': {k: v[0] for k, v in KEYS.items() if k in used}, 'result': {'count': many, 'id': i}})
        write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': 'minecraft:iron_ingot'}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': i}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [i]}})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({**{f'item.living_seasons.{n}': t for n, t in {**ARMOR, **WEAPONS}.items()}, **{f'block.living_seasons.{n}': t for n, t in {**BLOCKS, **HIDDEN}.items()}, **{f'living_seasons.tip.{n}': t for n, t in TIPS.items()},
        **{f'living_seasons.castle.{k}': v for k, v in WORDS.items()}, 'entity.living_seasons.catapult_stone': 'Catapult Stone'}))

def bedrock():
    for n, name in WEAPONS.items(): write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'equipment'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, **SLOTS[n]}}})
    for p, (slot, kind, *_) in D.KINDS.items():
        n = f'knight_{p}'; worth, lasts = WORTH[p]
        write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'equipment', 'group': f'minecraft:itemGroup.name.{p}'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 1,
            'minecraft:wearable': {'slot': f'slot.armor.{slot}', 'protection': worth}, 'minecraft:durability': {'max_durability': lasts}, 'minecraft:enchantable': {'slot': f'armor_{kind}', 'value': 10}, 'minecraft:repairable': {'repair_items': [{'items': ['minecraft:iron_ingot'], 'repair_amount': 'q.max_durability * 0.25'}]}, 'minecraft:tags': {'tags': ['minecraft:is_armor']}}}})
        D.attachable(RP/f'attachables/ls_{n}.json', f'ls:{n}', f'textures/models/armor/ls_knight_{2 if p == "leggings" else 1}', p)
    for n, (rows, many) in RECIPES.items():
        used = {c for r in rows for c in r if c != ' '}
        A.recipe(n, rows, {k: v for k, v in KEYS.items() if k in used}, 'crafting_table')
        merge(BP/f'recipes/wild/{n}.json', lambda d: d['minecraft:recipe_shaped'].update({'result': {'item': f'ls:{n}', 'count': many}, 'unlock': [{'item': 'minecraft:iron_ingot'}]}))
    for n, boxes in SHAPES.items(): T.geo(n, {'all': boxes})
    stuff = lambda t: {'texture': f'ls_{t}', 'render_method': 'opaque'}
    look = lambda s: {'minecraft:geometry': f'geometry.ls.{s}', 'minecraft:material_instances': {'*': stuff(SHAPES[s][0][6]), **{b[6]: stuff(b[6]) for b in SHAPES[s]}}}
    way = "q.block_state('minecraft:cardinal_direction')"
    turns = [{'condition': f"{way} == '{f}'", 'components': {'minecraft:transformation': {'rotation': [0, r, 0]}}} for f, r in {'west': 90, 'south': 180, 'east': 270}.items()]
    box = lambda o, s: {k: {'origin': o, 'size': s} for k in ('minecraft:collision_box', 'minecraft:selection_box')}
    facing = {'minecraft:placement_direction': {'enabled_states': ['minecraft:cardinal_direction'], 'y_rotation_offset': 0}}
    def block(n, states, more, perms, tool, hard, use=True):
        write(BP/f'blocks/castle/{n}.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'items' if n in BLOCKS else 'none'}, 'traits': facing, **({'states': states} if states else {})},
            'components': {**look(n), 'minecraft:display_name': f'tile.ls:{n}.name', 'minecraft:light_dampening': 0, 'minecraft:map_color': '#6d747f' if tool == 'pickaxe' else '#7f5a34', 'minecraft:destructible_by_explosion': {'explosion_resistance': 6},
                'minecraft:destructible_by_mining': {'seconds_to_destroy': hard, 'item_specific_speeds': [{'item': {'tags': f"q.any_tag('minecraft:is_{tool}')"}, 'destroy_speed': hard/4}]}, f'tag:minecraft:is_{tool}_item_destructible': {}, f'ls:{n}': {}, **more}, 'permutations': [*turns, *perms]}})
    block('castle_gate', {'ls:open': [False, True], 'ls:top': [False, True]}, box([-8, 0, -1.5], [16, 16, 3]), [{'condition': "q.block_state('ls:open') && q.block_state('ls:top')", 'components': {**look('castle_gate_top'), 'minecraft:collision_box': False}}, {'condition': "q.block_state('ls:open') && !q.block_state('ls:top')", 'components': {**look('castle_gate_gone'), 'minecraft:collision_box': False}}], 'pickaxe', 4)
    block('drawbridge', None, {}, [], 'axe', 2.5)
    block('drawbridge_board', {'ls:up': [False, True]}, {**box([-8, 13, -8], [16, 3, 16]), 'minecraft:loot': 'loot_tables/blocks/ls_nothing.json'}, [{'condition': "q.block_state('ls:up')", 'components': {**look('drawbridge_board_up'), **box([-8, 0, -8], [16, 16, 3])}}], 'axe', 2.5)
    write(BP/'loot_tables/blocks/ls_nothing.json', {'pools': []})
    block('catapult', {'ls:thrown': [False, True]}, {'minecraft:tick': {'interval_range': [10, 10], 'looping': True}}, [{'condition': "q.block_state('ls:thrown')", 'components': look('catapult_thrown')}], 'axe', 2.5)
    block('printing_press', None, {}, [], 'axe', 2.5)
    # What it throws
    side = {'uv': [0, 0], 'uv_size': [16, 16]}
    write(RP/'models/entity/ls_catapult_stone.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.catapult_stone', 'texture_width': 16, 'texture_height': 16, 'visible_bounds_width': 2, 'visible_bounds_height': 2, 'visible_bounds_offset': [0, .5, 0]}, 'bones': [{'name': 'stone', 'pivot': [0, 5, 0], 'cubes': [{'origin': [-5, 0, -5], 'size': [10, 10, 10], 'uv': {k: side for k in ('north', 'south', 'east', 'west', 'up', 'down')}}]}]}]})
    write(RP/'animations/ls_catapult_stone.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.catapult_stone.rolls': {'loop': True, 'bones': {'stone': {'rotation': ['query.life_time * 300', 'query.life_time * 90', 0]}}}}})
    write(RP/'entity/wild/catapult_stone.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:catapult_stone', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/blocks/cobblestone'}, 'geometry': {'default': 'geometry.ls.catapult_stone'}, 'animations': {'rolls': 'animation.ls.catapult_stone.rolls'}, 'scripts': {'animate': ['rolls']}, 'render_controllers': ['controller.render.default']}}})
    write(BP/'entities/wild/catapult_stone.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': 'ls:catapult_stone', 'is_spawnable': False, 'is_summonable': True}, 'components': {'minecraft:type_family': {'family': ['inanimate']}, 'minecraft:collision_box': {'width': .6, 'height': .6}, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False},
        'minecraft:projectile': {'on_hit': {'stick_in_ground': {'shake_time': 0}}, 'power': 1.8, 'gravity': .05, 'inertia': .99, 'liquid_inertia': .6, 'uncertainty_base': 0, 'uncertainty_multiplier': 0, 'offset': [0, 0, 0], 'anchor': 1}, 'minecraft:conditional_bandwidth_optimization': {}}}})
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in tiles()}))
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in (*ARMOR, *WEAPONS)}))
    merge(RP/'blocks.json', lambda d: d.update({f'ls:{n}': {'sound': 'iron' if n == 'castle_gate' else 'wood'} for n in (*BLOCKS, *HIDDEN)}))
    write(BP/'scripts/castlewords.js', '/** Written by tools/gen_castle.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n')
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'item.ls:{n}': t for n, t in {**ARMOR, **WEAPONS}.items()}, **{f'tile.ls:{n}.name': t for n, t in {**BLOCKS, **HIDDEN}.items()}, 'entity.ls:catapult_stone.name': 'Catapult Stone'}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))

if __name__ == '__main__':
    art(); java(); bedrock()
