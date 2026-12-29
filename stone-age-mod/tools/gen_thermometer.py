"""The thermometer that hangs on a wall, for both games: a board, a glass tube, and thirteen heights of the red in it.
Run: python tools/gen_thermometer.py     (needs Pillow; run gen_beasts.py first)"""
import json
from gen_beasts import ROOT, BP, RP, Image, write, merge, num, picture
JA, JD = ROOT/'java/src/main/resources/assets/living_seasons', ROOT/'java/src/main/resources/data'
STEPS, FOOT, STEP = 13, 3.5, .7   # -20 to 40 degrees, five at a time
# ---- one picture for all of it: the board in the left half, then glass, red, and the knob on top
def paint():
    img = Image.new('RGBA', (16, 16)); wood = ['#b08a55', '#a67f4b', '#9b7443', '#b8935f']; edge = '#6f4f2a'
    for y in range(16):
        for x in range(6): img.putpixel((x, y), hexed(edge if x in (0, 5) or y in (0, 13) else wood[(x*7 + y*3 + y//3) % 4]))
    for i, y in enumerate(range(2, 11, 2)): img.putpixel((1, y), hexed('#3a2a18')); img.putpixel((4, y), hexed('#3a2a18'))
    img.putpixel((1, 2), hexed('#d8442e')); img.putpixel((4, 2), hexed('#d8442e')); img.putpixel((1, 10), hexed('#4d86d8')); img.putpixel((4, 10), hexed('#4d86d8'))
    for y in range(16):
        for x in range(8, 10): img.putpixel((x, y), hexed('#e9f3f6' if x == 8 else '#cfe0e6'))
        for x in range(10, 14): img.putpixel((x, y), hexed(['#e2392b', '#cf2a20', '#f0584a', '#b8221a'][(x + y) % 4]))
        for x in range(14, 16): img.putpixel((x, y), hexed('#d8b04a' if y % 2 else '#c29a38'))
    return img
def hexed(c): return (*(int(c[i:i + 2], 16) for i in (1, 3, 5)), 255)
# boxes as Java has them, facing north on a wall to the south: from, to, corner of the picture
def boxes(k): return [((5, 1, 15), (11, 15, 16), (0, 0)), ((7, 4, 14.4), (9, 14, 15), (8, 0)), ((6.5, 2, 14), (9.5, 4.4, 15), (10, 0)), ((7.4, 4, 14.2), (8.6, FOOT + 1 + k*STEP, 14.5), (10, 4)), ((7, 14, 14.4), (9, 14.8, 15), (14, 0))]
def java():
    picture(paint(), JA/'textures/block/thermometer.png', RP/'textures/blocks/ls_thermometer.png')
    for k in range(STEPS):
        els = []
        for a, b, (u, v) in boxes(k):
            w, h, d = (b[i] - a[i] for i in range(3)); f = lambda s, t: {'uv': [u, v, num(min(16, u + min(s, 6))), num(min(16, v + min(t, 14)))], 'texture': '#all'}
            els.append({'from': list(map(num, a)), 'to': list(map(num, b)), 'faces': {'north': f(w, h), 'up': f(w, d), 'down': f(w, d), 'east': f(d, h), 'west': f(d, h), 'south': f(w, h)}})
        write(JA/f'models/block/thermometer_{k}.json', {'parent': 'block/block', 'textures': {'all': 'living_seasons:block/thermometer', 'particle': 'living_seasons:block/thermometer'}, 'elements': els})
    write(JA/'blockstates/thermometer.json', {'variants': {f'facing={w},heat={k}': {'model': f'living_seasons:block/thermometer_{k}', **({'y': y} if y else {})} for w, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for k in range(STEPS)}})
    write(JA/'models/item/thermometer.json', {'parent': 'living_seasons:block/thermometer_8', 'display': {'gui': {'rotation': [0, 200, 0], 'translation': [2.7, 0, 0], 'scale': [1.05, 1.05, 1.05]}, 'ground': {'translation': [0, 2, -3], 'scale': [.5, .5, .5]}, 'thirdperson_righthand': {'rotation': [60, 0, 0], 'translation': [0, 3, -3], 'scale': [.55, .55, .55]}, 'firstperson_righthand': {'rotation': [0, 200, 0], 'translation': [1.5, 3, 0], 'scale': [.38, .38, .38]}, 'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, -7], 'scale': [1, 1, 1]}}})
    write(JA/'items/thermometer.json', {'model': {'type': 'minecraft:model', 'model': 'living_seasons:item/thermometer'}})
    write(JD/'living_seasons/loot_table/blocks/thermometer.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'living_seasons:thermometer'}]}]})
    write(JD/'living_seasons/recipe/thermometer.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['P', 'G', 'R'], 'key': {'P': '#minecraft:planks', 'G': 'minecraft:glass_pane', 'R': 'minecraft:redstone'}, 'result': {'count': 1, 'id': 'living_seasons:thermometer'}})
    merge(JA/'lang/en_us.json', lambda d: d.update({'block.living_seasons.thermometer': 'Thermometer', 'message.living_seasons.thermometer': 'It is %s°F (%s°C) here'}))
def bedrock():
    def cube(a, b, uv): w, h, d = (b[i] - a[i] for i in range(3)); f = {'uv': list(uv), 'uv_size': [num(min(w, 6)), num(min(h, 14))]}; return {'origin': [num(8 - b[0]), num(a[1]), num(a[2] - 8)], 'size': [num(w), num(h), num(d)], 'uv': {s: f for s in ('north', 'south', 'east', 'west', 'up', 'down')}}
    still = [q for i, q in enumerate(boxes(0)) if i != 3]
    bones = [{'name': 'board', 'pivot': [0, 0, 0], 'cubes': [cube(*q) for q in still]}] + [{'name': f'red{k}', 'pivot': [0, 0, 0], 'cubes': [cube(*boxes(k)[3])]} for k in range(STEPS)]
    write(RP/'models/blocks/ls_thermometer.geo.json', {'format_version': '1.21.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.thermometer', 'texture_width': 16, 'texture_height': 16, 'visible_bounds_width': 2, 'visible_bounds_height': 2, 'visible_bounds_offset': [0, .5, 0]}, 'bones': bones}]})
    box = {'origin': [-3, 1, 6], 'size': [6, 14, 2]}
    write(BP/'blocks/thermometer.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': 'ls:thermometer', 'menu_category': {'category': 'items'}, 'traits': {'minecraft:placement_position': {'enabled_states': ['minecraft:block_face']}}, 'states': {'ls:heat': {'values': {'min': 0, 'max': STEPS - 1}}}},
        'components': {'minecraft:geometry': {'identifier': 'geometry.ls.thermometer', 'bone_visibility': {f'red{k}': f"q.block_state('ls:heat')=={k}" for k in range(STEPS)}}, 'minecraft:material_instances': {'*': {'texture': 'ls_thermometer', 'render_method': 'alpha_test'}}, 'minecraft:display_name': 'tile.ls:thermometer.name', 'minecraft:collision_box': False, 'minecraft:selection_box': box,
            'minecraft:placement_filter': {'conditions': [{'allowed_faces': ['side']}]}, 'minecraft:light_dampening': 0, 'minecraft:destructible_by_mining': {'seconds_to_destroy': .3}, 'minecraft:map_color': '#a67f4b', 'minecraft:tick': {'interval_range': [40, 40], 'looping': True}, 'ls:thermometer': {}},
        'permutations': [{'condition': f"q.block_state('minecraft:block_face')=='{w}'", 'components': {'minecraft:transformation': {'rotation': [0, r, 0]}}} for w, r in (('west', 90), ('south', 180), ('east', -90))]}})
    write(BP/'recipes/thermometer.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': 'ls:thermometer'}, 'tags': ['crafting_table'], 'unlock': [{'item': 'minecraft:glass_pane'}], 'pattern': ['P', 'G', 'R'], 'key': {'P': {'tag': 'minecraft:planks'}, 'G': {'item': 'minecraft:glass_pane'}, 'R': {'item': 'minecraft:redstone'}}, 'result': {'item': 'ls:thermometer'}}})
    merge(RP/'blocks.json', lambda d: d.update({'ls:thermometer': {'sound': 'wood'}})); merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({'ls_thermometer': {'textures': 'textures/blocks/ls_thermometer'}}))
    lang = RP/'texts/en_US.lang'; q = [x for x in lang.read_text(encoding='utf-8').rstrip().split('\n') if not x.startswith('tile.ls:thermometer')]; write(lang, '\n'.join(q + ['tile.ls:thermometer.name=Thermometer']) + '\n')
java(); bedrock()
