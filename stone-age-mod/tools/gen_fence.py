"""The chain link fence, for both editions.
Run: python tools/gen_fence.py"""
import itertools, json
import gen_aircraft as A
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture
from gen_rocket import add
LS, N = DATA/'living_seasons', 'chain_link_fence'
ROWS, KEYS, MANY = ['INI', 'INI'], {'I': ('minecraft:iron_ingot',)*2, 'N': ('minecraft:iron_nugget',)*2}, 12
SIDES = ('north', 'east', 'south', 'west')

def art():
    """The wire looks the same from both sides, and goes on from block to block. One way over, the other way under."""
    mesh, pipe = Image.new('RGBA', (16, 16), (0, 0, 0, 0)), Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            if (x + y) % 8 == 7: mesh.putpixel((x, y), (176, 182, 188, 255))
            if (x - y) % 8 == 0: mesh.putpixel((x, y), (138, 144, 152, 255))
            c = (196, 201, 207) if x % 2 == 0 else (142, 148, 156)
            pipe.putpixel((x, y), (*(c if y else (214, 218, 223)), 255))
    picture(mesh, ASSETS/'textures/block/chain_link.png', RP/'textures/blocks/ls_chain_link.png')
    # In the hand it is a flat picture, like iron bars.
    icon = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y in range(1, 15):
        for x in range(16):
            if x in (0, 1, 14, 15) or y in (2, 3): icon.putpixel((x, y), (214, 218, 223, 255) if x in (0, 14) or y == 2 and 1 < x < 14 else (120, 126, 134, 255))
            elif y > 3 and (x + y) % 5 == 2: icon.putpixel((x, y), (190, 196, 202, 255))
            elif y > 3 and (x - y) % 5 == 3: icon.putpixel((x, y), (146, 152, 160, 255))
    picture(icon, ASSETS/f'textures/item/{N}.png', RP/f'textures/items/ls_{N}.png')
    picture(pipe, ASSETS/'textures/block/fence_pipe.png', RP/'textures/blocks/ls_fence_pipe.png')

# From and to, the same in both games: a post, and what goes north from it.
POST, RAIL = ((7, 0, 7), (9, 16, 9)), ((7.5, 14.5, 0), (8.5, 15.5, 8))
def straight(on): return on in ({'north', 'south'}, {'east', 'west'})

def java():
    tex = {'mesh': 'living_seasons:block/chain_link', 'pipe': 'living_seasons:block/fence_pipe', 'particle': 'living_seasons:block/fence_pipe'}
    def pipe(a, b): return {'from': list(a), 'to': list(b), 'faces': {d: {'uv': [0, 0, 2, 16] if a[1] == 0 and d not in ('up', 'down') else [0, 0, 2, 2] if a[1] == 0 else [0, 2, 1, 3], 'texture': '#pipe'} for d in (*SIDES, 'up', 'down')}}
    def wire(z0, z1): return {'from': [8, 0, z0], 'to': [8, 16, z1], 'shade': False, 'faces': {'east': {'uv': [16 - z1, 0, 16 - z0, 16], 'texture': '#mesh'}, 'west': {'uv': [z0, 0, z1, 16], 'texture': '#mesh'}}}
    write(ASSETS/f'models/block/{N}_post.json', {'textures': tex, 'elements': [pipe(*POST)]})
    write(ASSETS/f'models/block/{N}_side.json', {'textures': tex, 'elements': [pipe(*RAIL), wire(0, 8)]})
    write(ASSETS/f'models/item/{N}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{N}'}})
    b = lambda s, on: {s: 'true' if on else 'false'}
    pairs = [(p, q) for p in ('north', 'south') for q in ('east', 'west')]
    write(ASSETS/f'blockstates/{N}.json', {'multipart': [
        {'when': {'OR': [{**b(p, on), **b(q, on)} for on in (True, False) for p, q in pairs]}, 'apply': {'model': f'living_seasons:block/{N}_post'}},
        *({'when': b(s, True), 'apply': {'model': f'living_seasons:block/{N}_side', **({'y': 90*k} if k else {})}} for k, s in enumerate(SIDES))]})
    write(ASSETS/f'items/{N}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{N}'}})
    i = f'living_seasons:{N}'
    write(LS/f'loot_table/blocks/{N}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': i}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    write(LS/f'recipe/{N}.json', {'type': 'minecraft:crafting_shaped', 'category': 'building', 'pattern': ROWS, 'key': {k: v[0] for k, v in KEYS.items()}, 'result': {'count': MANY, 'id': i}})
    write(LS/f'advancement/recipes/{N}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': 'minecraft:iron_ingot'}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': i}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [i]}})
    # A wooden one to the game, so that wooden fences and gates join up with it and leads can be tied to it.
    for t in ('wooden_fences', 'mineable/pickaxe'): add(DATA/f'minecraft/tags/block/{t}.json', [i])
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({f'block.living_seasons.{N}': 'Chain Link Fence'}))

def bedrock():
    def pipe(a, b):
        w, h, d = (b[k] - a[k] for k in range(3)); post = a[1] == 0
        uv = {s: {'uv': [0, 0 if post else 2], 'uv_size': [2, h] if post and s not in ('up', 'down') else [2, 2] if post else [1, 1], 'material_instance': 'pipe'} for s in (*SIDES, 'up', 'down')}
        return {'origin': [a[0] - 8, a[1], a[2] - 8], 'size': [w, h, d], 'uv': uv}
    # One side is enough: this kind of picture is seen from behind as well.
    wire = lambda z0, z1: {'origin': [0, 0, z0 - 8], 'size': [0, 16, z1 - z0], 'uv': {'west': {'uv': [z0, 0], 'uv_size': [z1 - z0, 16], 'material_instance': 'mesh'}}}
    head = lambda n: {'identifier': f'geometry.ls.{n}', 'texture_width': 16, 'texture_height': 16, 'visible_bounds_width': 2, 'visible_bounds_height': 2, 'visible_bounds_offset': [0, .5, 0]}
    bones = [{'name': 'post', 'pivot': [0, 0, 0], 'cubes': [pipe(*POST)]}] + [{'name': s, 'pivot': [0, 0, 0], **({'rotation': [0, 90*k, 0]} if k else {}), 'cubes': [pipe(*RAIL), wire(0, 8)]} for k, s in enumerate(SIDES)]
    write(RP/f'models/blocks/ls_{N}.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': head(N), 'bones': bones}]})
    write(BP/f'items/wild/{N}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{N}', 'menu_category': {'category': 'construction', 'group': 'minecraft:itemGroup.name.fence'}}, 'components': {
        'minecraft:icon': f'ls_{N}', 'minecraft:display_name': {'value': f'tile.ls:{N}.name'}, 'minecraft:block_placer': {'block': f'ls:{N}', 'replace_block_item': True}}}})
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{N}': {'textures': f'textures/items/ls_{N}'}}))
    look = {'*': {'texture': 'ls_fence_pipe', 'render_method': 'alpha_test'}, 'pipe': {'texture': 'ls_fence_pipe', 'render_method': 'alpha_test'}, 'mesh': {'texture': 'ls_chain_link', 'render_method': 'alpha_test', 'face_dimming': False, 'ambient_occlusion': 0.0}}
    q = {s: f"q.block_state('minecraft:connection_{s}')" for s in SIDES}
    line = lambda a, b, c, d: f'({q[a]} && {q[b]} && !{q[c]} && !{q[d]})'
    seen = {'post': f"!{line('north', 'south', 'east', 'west')} && !{line('east', 'west', 'north', 'south')}", **q}
    box = {'north': ([-2, -8], [4, 10]), 'south': ([-2, -2], [4, 10]), 'east': ([-2, -2], [10, 4]), 'west': ([-8, -2], [10, 4])}
    tall = lambda o, s: {'origin': [o[0], 0, o[1]], 'size': [s[0], 24, s[1]]}
    each = []
    for on in itertools.product((False, True), repeat=4):
        if not any(on): continue
        x0, z0, x1, z1 = (min([-2] + [-8]*on[3]), min([-2] + [-8]*on[0]), max([2] + [8]*on[1]), max([2] + [8]*on[2]))
        each.append({'condition': ' && '.join(f"{'' if o else '!'}{q[s]}" for o, s in zip(on, SIDES)), 'components': {'minecraft:collision_box': [tall(*box[s]) for o, s in zip(on, SIDES) if o], 'minecraft:selection_box': {'origin': [x0, 0, z0], 'size': [x1 - x0, 16, z1 - z0]}}})
    write(BP/f'blocks/{N}.json', {'format_version': '1.26.0', 'minecraft:block': {
        'description': {'identifier': f'ls:{N}', 'traits': {'minecraft:connection': {'enabled_states': ['minecraft:cardinal_connections']}}},
        'components': {
            'minecraft:geometry': {'identifier': f'geometry.ls.{N}', 'bone_visibility': seen}, 'minecraft:material_instances': look,
            'minecraft:display_name': f'tile.ls:{N}.name', 'minecraft:light_dampening': 0, 'minecraft:map_color': '#a8adb4',
            'minecraft:connection_rule': {'accepts_connections_from': 'only_fences'}, 'minecraft:support': {'shape': 'fence'}, 'minecraft:leashable': {'offset': [0, 12, 0]},
            'minecraft:precipitation_interactions': {'precipitation_behavior': 'obstruct_rain'},
            'minecraft:liquid_detection': {'detection_rules': [{'liquid_type': 'water', 'can_contain_liquid': True}]},
            'minecraft:collision_box': [tall([-2, -2], [4, 4])], 'minecraft:selection_box': {'origin': [-2, 0, -2], 'size': [4, 16, 4]},
            'minecraft:destructible_by_mining': {'seconds_to_destroy': 2, 'item_specific_speeds': [{'item': {'tags': "q.any_tag('minecraft:is_pickaxe')"}, 'destroy_speed': .4}]}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 6},
            'tag:minecraft:is_pickaxe_item_destructible': {}, 'tag:minecraft:has_fence_connections': {}},
        'permutations': each}})
    A.recipe(N, ROWS, KEYS, 'crafting_table'); merge(BP/f'recipes/wild/{N}.json', lambda d: d['minecraft:recipe_shaped']['result'].update({'count': MANY}))
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in ('chain_link', 'fence_pipe')}))
    merge(RP/'blocks.json', lambda d: d.update({f'ls:{N}': {'sound': 'chain'}}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); key = f'tile.ls:{N}.name='
    if key not in text: lang.write_bytes((text.rstrip('\n') + f'\n{key}Chain Link Fence\n').replace('\n', '\r\n').encode('utf-8'))

if __name__ == '__main__':
    art(); java(); bedrock()
