"""The chain link gate and the barbed wire, for both editions. Run gen_fence.py first: the gate is made of the same steel.
Run: python tools/gen_gate.py"""
import math
import gen_aircraft as A
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture
from gen_rocket import add
LS, GATE, WIRE = DATA/'living_seasons', 'chain_link_fence_gate', 'barbed_wire'
ROWS = {GATE: ['NIN', 'NIN'], WIRE: ['N N', ' I ', 'N N']}
KEYS, MANY = {'I': ('minecraft:iron_ingot',)*2, 'N': ('minecraft:iron_nugget',)*2}, {GATE: 1, WIRE: 4}
NAMES = {GATE: 'Chain Link Gate', WIRE: 'Barbed Wire'}
SIDES = ('north', 'east', 'south', 'west')

def art():
    ring, icon, gate = (Image.new('RGBA', (16, 16), (0, 0, 0, 0)) for _ in range(3))
    light, dark, tip = (182, 188, 194, 255), (118, 124, 132, 255), (222, 226, 230, 255)
    # A round of wire with a barb every so often.
    for k in range(240):
        a = k*math.pi/120; x, y = 7.5 + 5.6*math.cos(a), 8.5 + 5.6*math.sin(a)
        ring.putpixel((round(x), round(y)), light if k//15 % 2 else dark)
    for k in range(8):
        a = (k + .5)*math.pi/4
        for r in (4.6, 6.8): ring.putpixel((round(7.5 + r*math.cos(a)), min(15, round(8.5 + r*math.sin(a)))), tip)
    # In the hand: three rounds of it, one behind the other.
    for cx, c in ((11, dark), (8, light), (5, tip)):
        for k in range(120):
            a = k*math.pi/60; icon.putpixel((round(cx + 3.2*math.cos(a) - .5), round(7.5 + 5.5*math.sin(a))), c)
    for x, y in ((1, 4), (1, 11), (4, 1), (4, 14), (14, 5), (14, 10), (9, 1), (9, 14)): icon.putpixel((x, y), tip)
    for y in range(1, 15):
        for x in range(16):
            if x in (0, 1, 14, 15) or (y in (2, 13) or x in (7, 8) and 2 < y < 13): gate.putpixel((x, y), (214, 218, 223, 255) if x in (0, 7, 14) or y == 2 else (120, 126, 134, 255))
            elif 2 < y < 13 and (x + y) % 4 == 2: gate.putpixel((x, y), (190, 196, 202, 255))
            elif 2 < y < 13 and (x - y) % 4 == 2: gate.putpixel((x, y), (146, 152, 160, 255))
    for x in (6, 7, 8, 9): gate.putpixel((x, 8), (74, 78, 86, 255))
    picture(ring, ASSETS/'textures/block/barbed_wire.png', RP/'textures/blocks/ls_barbed_wire.png')
    for n, i in ((WIRE, icon), (GATE, gate)): picture(i, ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')

# From and to, looking south, the same in both games. A leaf is as wide as half of the gate.
POSTS = [((0, 0, 7), (2, 16, 9)), ((14, 0, 7), (16, 16, 9))]
SHUT = [((2, 14, 7.5), (14, 15, 8.5)), ((2, 1, 7.5), (14, 2, 8.5)), ((7.5, 2, 7.5), (8.5, 14, 8.5)), ((6.5, 7, 7), (9.5, 8, 9))]
LEAF = [((.5, 14, 9), (1.5, 15, 15)), ((.5, 1, 9), (1.5, 2, 15)), ((.5, 2, 14), (1.5, 14, 15))]
OPEN = LEAF + [((16 - b[0], a[1], a[2]), (16 - a[0], b[1], b[2])) for a, b in LEAF]
# The rounds of wire: where along the coil each one is, and how far it leans.
ROUNDS = [(2, 22.5), (6, -22.5), (10, 22.5), (14, -22.5)]

def size(a, b): return [b[k] - a[k] for k in range(3)]
def cut(a, b, side):
    w, h, d = size(a, b); u, v = {'north': (w, h), 'south': (w, h), 'east': (d, h), 'west': (d, h)}.get(side, (w, d))
    return [min(u, 14), min(v, 14)]

def java():
    t = lambda n: f'living_seasons:block/{n}'
    tex = {'mesh': t('chain_link'), 'pipe': t('fence_pipe'), 'particle': t('fence_pipe')}
    pipe = lambda a, b: {'from': list(a), 'to': list(b), 'faces': {s: {'uv': [0, 1, cut(a, b, s)[0], 1 + cut(a, b, s)[1]], 'texture': '#pipe'} for s in (*SIDES, 'up', 'down')}}
    shut = {'from': [2, 2, 8], 'to': [14, 14, 8], 'shade': False, 'faces': {'north': {'uv': [2, 2, 14, 14], 'texture': '#mesh'}, 'south': {'uv': [2, 2, 14, 14], 'texture': '#mesh'}}}
    side = lambda x: {'from': [x, 2, 9], 'to': [x, 14, 14], 'shade': False, 'faces': {'east': {'uv': [2, 2, 7, 14], 'texture': '#mesh'}, 'west': {'uv': [9, 2, 14, 14], 'texture': '#mesh'}}}
    write(ASSETS/f'models/block/{GATE}.json', {'textures': tex, 'elements': [*(pipe(*p) for p in POSTS + SHUT), shut]})
    write(ASSETS/f'models/block/{GATE}_open.json', {'textures': tex, 'elements': [*(pipe(*p) for p in POSTS + OPEN), side(1), side(15)]})
    write(ASSETS/f'blockstates/{GATE}.json', {'variants': {f'facing={f},open={str(o).lower()}': {'model': t(GATE + '_open'*o), **({'y': 90*k} if k else {})} for k, f in enumerate(('south', 'west', 'north', 'east')) for o in (False, True)}})
    ring = lambda x, lean: {'from': [x, 0, 0], 'to': [x, 16, 16], 'shade': False, 'rotation': {'origin': [x, 8, 8], 'axis': 'y', 'angle': lean}, 'faces': {s: {'uv': [0, 0, 16, 16], 'texture': '#wire'} for s in ('east', 'west')}}
    write(ASSETS/f'models/block/{WIRE}.json', {'ambientocclusion': False, 'textures': {'wire': t(WIRE), 'particle': t(WIRE)}, 'elements': [ring(*r) for r in ROUNDS]})
    write(ASSETS/f'blockstates/{WIRE}.json', {'variants': {'axis=x': {'model': t(WIRE)}, 'axis=z': {'model': t(WIRE), 'y': 90}}})
    for n in (GATE, WIRE):
        i = f'living_seasons:{n}'
        write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}})
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
        write(LS/f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': i}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
        write(LS/f'recipe/{n}.json', {'type': 'minecraft:crafting_shaped', 'category': 'redstone' if n == GATE else 'misc', 'pattern': ROWS[n], 'key': {k: v[0] for k, v in KEYS.items()}, 'result': {'count': MANY[n], 'id': i}})
        write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': 'minecraft:iron_ingot'}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': i}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [i]}})
        add(DATA/'minecraft/tags/block/mineable/pickaxe.json', [i])
        merge(ASSETS/'lang/en_us.json', lambda d: d.update({f'block.living_seasons.{n}': NAMES[n]}))
    add(DATA/'minecraft/tags/block/fence_gates.json', [f'living_seasons:{GATE}'])

def bedrock():
    def pipe(a, b): return {'origin': [a[0] - 8, a[1], a[2] - 8], 'size': size(a, b), 'uv': {s: {'uv': [0, 1], 'uv_size': cut(a, b, s), 'material_instance': 'pipe'} for s in (*SIDES, 'up', 'down')}}
    shut = {'origin': [-6, 2, 0], 'size': [12, 12, 0], 'uv': {'north': {'uv': [2, 2], 'uv_size': [12, 12], 'material_instance': 'mesh'}}}
    side = lambda x: {'origin': [x - 8, 2, 1], 'size': [0, 12, 5], 'uv': {'west': {'uv': [9, 2], 'uv_size': [5, 12], 'material_instance': 'mesh'}}}
    head = lambda n: {'identifier': f'geometry.ls.{n}', 'texture_width': 16, 'texture_height': 16, 'visible_bounds_width': 2, 'visible_bounds_height': 2, 'visible_bounds_offset': [0, .5, 0]}
    geo = lambda n, bones: write(RP/f'models/blocks/ls_{n}.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': head(n), 'bones': [{'name': k, 'pivot': [0, 0, 0], 'cubes': c} for k, c in bones.items()]}]})
    geo(GATE, {'posts': [pipe(*p) for p in POSTS], 'shut': [*(pipe(*p) for p in SHUT), shut], 'open': [*(pipe(*p) for p in OPEN), side(1), side(15)]})
    geo(WIRE, {'coil': [{'origin': [x - 8, 0, -8], 'size': [0, 16, 16], 'pivot': [x - 8, 8, 0], 'rotation': [0, lean, 0], 'uv': {'west': {'uv': [0, 0], 'uv_size': [16, 16]}}} for x, lean in ROUNDS]})
    metal = lambda t: {'texture': t, 'render_method': 'alpha_test'}
    flat = lambda t: {**metal(t), 'face_dimming': False, 'ambient_occlusion': 0.0}
    way, turn = "q.block_state('minecraft:cardinal_direction')", {'south': 0, 'east': 90, 'north': 180, 'west': 270}
    tall = lambda x, z: {'origin': [-x/2, 0, -z/2], 'size': [x, 24, z]}
    common = lambda n, t: {'minecraft:display_name': f'tile.ls:{n}.name', 'minecraft:light_dampening': 0, 'minecraft:map_color': '#a8adb4',
        'minecraft:destructible_by_mining': {'seconds_to_destroy': t, 'item_specific_speeds': [{'item': {'tags': "q.any_tag('minecraft:is_pickaxe')"}, 'destroy_speed': t/5}]}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 6},
        'minecraft:liquid_detection': {'detection_rules': [{'liquid_type': 'water', 'can_contain_liquid': True}]}, 'tag:minecraft:is_pickaxe_item_destructible': {}}
    placed = {'minecraft:placement_direction': {'enabled_states': ['minecraft:cardinal_direction'], 'y_rotation_offset': 0}}
    each = []
    for f, r in turn.items():
        joins = ['east', 'west'] if f in ('south', 'north') else ['north', 'south']
        each.append({'condition': f"{way} == '{f}'", 'components': {'minecraft:transformation': {'rotation': [0, r, 0]}, 'minecraft:connection_rule': {'accepts_connections_from': 'only_fences', 'enabled_directions': joins}}})
    write(BP/f'blocks/{GATE}.json', {'format_version': '1.26.0', 'minecraft:block': {
        'description': {'identifier': f'ls:{GATE}', 'traits': placed, 'states': {'ls:open': [False, True]}},
        'components': {**common(GATE, 2), 'minecraft:geometry': {'identifier': f'geometry.ls.{GATE}', 'bone_visibility': {'shut': "!q.block_state('ls:open')", 'open': "q.block_state('ls:open')"}},
            'minecraft:material_instances': {'*': metal('ls_fence_pipe'), 'pipe': metal('ls_fence_pipe'), 'mesh': flat('ls_chain_link')},
            'minecraft:collision_box': tall(16, 4), 'minecraft:selection_box': {'origin': [-8, 0, -2], 'size': [16, 16, 4]}, 'ls:gate': {}, 'tag:minecraft:has_fence_connections': {}},
        'permutations': each + [{'condition': "q.block_state('ls:open')", 'components': {'minecraft:collision_box': False}}]}})
    write(BP/f'blocks/{WIRE}.json', {'format_version': '1.26.0', 'minecraft:block': {
        'description': {'identifier': f'ls:{WIRE}', 'traits': placed},
        'components': {**common(WIRE, 1), 'minecraft:geometry': f'geometry.ls.{WIRE}', 'minecraft:material_instances': {'*': flat('ls_barbed_wire')},
            'minecraft:collision_box': {'origin': [-8, 0, -8], 'size': [16, 1, 16]}, 'minecraft:selection_box': {'origin': [-8, 0, -8], 'size': [16, 14, 16]}, 'minecraft:placement_filter': {'conditions': [{'allowed_faces': ['up']}]}},
        'permutations': [{'condition': f"{way} == 'east' || {way} == 'west'", 'components': {'minecraft:transformation': {'rotation': [0, 90, 0]}}}]}})
    lang = RP/'texts/en_US.lang'
    for n in (GATE, WIRE):
        write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'construction', 'group': 'minecraft:itemGroup.name.fenceGate'} if n == GATE else {'category': 'equipment'}}, 'components': {
            'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'tile.ls:{n}.name'}, 'minecraft:block_placer': {'block': f'ls:{n}', 'replace_block_item': True}}}})
        A.recipe(n, ROWS[n], KEYS, 'crafting_table'); merge(BP/f'recipes/wild/{n}.json', lambda d: d['minecraft:recipe_shaped']['result'].update({'count': MANY[n]}))
        merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'}}))
        merge(RP/'blocks.json', lambda d: d.update({f'ls:{n}': {'sound': 'chain'}}))
        text, key = lang.read_text(encoding='utf-8'), f'tile.ls:{n}.name='
        if key not in text: lang.write_bytes((text.rstrip('\n') + f'\n{key}{NAMES[n]}\n').replace('\n', '\r\n').encode('utf-8'))
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{WIRE}': {'textures': f'textures/blocks/ls_{WIRE}'}}))

if __name__ == '__main__':
    art(); java(); bedrock()
