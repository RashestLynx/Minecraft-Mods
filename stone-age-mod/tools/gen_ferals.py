"""Shapes, skins, blocks and data of the ferals and of the traps against them, for both editions.
Run: python tools/gen_ferals.py     (needs Pillow; run gen_beasts.py first)"""
import json, random
import gen_beasts as G
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture, num, faces

LS = DATA/'living_seasons'
# name: words, health, damage, speed, size, experience, what it holds (Java, Bedrock)
FOLK = {'feral_brawler': ('Feral Brawler', 24, 6, .31, 1, 6, ('minecraft:bone', 'minecraft:bone')),
        'feral_archer': ('Feral Archer', 18, 3, .29, 1, 6, ('minecraft:bow', 'minecraft:bow')),
        'feral_alpha': ('Feral Alpha', 80, 7, .28, 1.2, 25, ('living_seasons:tusk_club', 'ls:tusk_club'))}
BLOCKS = {'stakes': 'Sharpened Stakes', 'snare': 'Snare', 'palisade': 'Palisade', 'bonfire': 'Bonfire'}
WORDS = {**{f'found.{i}': f'Smoke rises in the {w}. The ferals have made camp in the woods' for i, w in enumerate(('north', 'east', 'south', 'west'))},
    'screams': 'Screams in the dark. The ferals are coming!', 'raid': 'The ferals are here!', 'over': 'The ferals are gone. For now',
    'alpha': 'The alpha is dead and the bonfire goes out. Light it to make this camp yours', 'yours': 'This camp is yours now. No ferals and no wild animals come near its fire',
    'held': 'The ferals still hold this camp. Kill their alpha first', 'light': 'You need something to light it with: a torch, a fire drill or flint and steel', 'sneak': 'Hold still! Sneak to cross stakes and snares unhurt'}

# ---------------------------------------------------------------- skins, on the sheet people have
PARTS = {'head': (0, 0, 8, 8, 8), 'hat': (32, 0, 8, 8, 8), 'body': (16, 16, 8, 12, 4), 'coat': (16, 32, 8, 12, 4), 'right_arm': (40, 16, 4, 12, 4), 'right_leg': (0, 16, 4, 12, 4), 'left_arm': (32, 48, 4, 12, 4), 'left_leg': (16, 48, 4, 12, 4),
    'right_sleeve': (40, 32, 4, 12, 4), 'left_sleeve': (48, 48, 4, 12, 4)}
def skin(name):
    """People who lost their minds in the woods: ashen skin caked with mud, rags of what they once wore, matted hair, sunken eyes."""
    rnd = random.Random(name); img = Image.new('RGBA', (64, 64))
    tone, hair, shirt, pants, bald = {'feral_brawler': ((186, 178, 164), (70, 60, 50), (104, 98, 88), (62, 66, 74), False), 'feral_archer': ((172, 168, 156), (44, 42, 40), (74, 84, 70), (84, 74, 62), False),
        'feral_alpha': ((198, 190, 180), (96, 90, 84), (82, 58, 52), (52, 50, 52), True)}[name]
    mud, socket, blood = (92, 76, 58), (104, 84, 88), (112, 40, 36)
    shade = lambda c, f: tuple(int(q*f) for q in c)
    def dot(x, y, c, rough=7):
        d = rnd.randint(-rough, rough); img.putpixel((x, y), (*(max(0, min(255, q + d)) for q in c), 255))
    def fill(part, pick, rough=7):
        for side, (x0, y0, w, h) in faces(*PARTS[part]).items():
            for y in range(h):
                for x in range(w):
                    c = pick(side, x, y, w, h)
                    if c: dot(x0 + x, y0 + y, c, rough)
    dirty = lambda c, much: mud if rnd.random() < much else c
    flat = ('up', 'down')
    fill('head', lambda s, x, y, w, h: dirty(tone, .16) if bald or s in ('north', 'down') or s in ('east', 'west') and y > 4 else hair)
    x, y, w, h = faces(*PARTS['head'])['north']
    # Wide open eyes with tiny pupils in dark sockets, and a mouth that never quite shuts.
    face = {(a, b): socket for a in (0, 1, 2, 3, 4, 5, 6, 7) for b in (3, 4, 5) if a not in (0, 7) or b == 4} | {(1, 4): (238, 234, 214), (2, 4): (28, 22, 22), (6, 4): (238, 234, 214), (5, 4): (28, 22, 22), (3, 4): shade(tone, .82), (4, 4): shade(tone, .82), (3, 5): shade(tone, .75), (4, 5): shade(tone, .75), (3, 3): shade(tone, .7), (4, 3): shade(tone, .7),
        (2, 6): shade(blood, .9), (3, 6): (206, 196, 160), (4, 6): (40, 20, 20), (5, 6): (206, 196, 160), (3, 7): blood, (5, 7): shade(tone, .7)}
    if bald: face |= {(6, 0): blood, (6, 1): blood, (5, 2): blood, (5, 3): blood, (2, 7): blood}
    for (a, b), c in face.items(): dot(x + a, y + b, c, 4)
    if not bald:
        # Strands that hang over the face and down the sides, no two of the same length.
        long = [rnd.randint(1, 3) for _ in range(8)]; long[0] = long[7] = 6
        sides = [rnd.randint(4, 8) for _ in range(8)]
        fill('hat', lambda s, x, y, w, h: None if s == 'down' else (hair if rnd.random() < .8 else shade(hair, .7)) if s == 'up' or y < (long[x] if s == 'north' else 8 - x % 2 if s == 'south' else sides[x]) else None, 9)
    # A torn shirt, open at places, and what is left of a pair of trousers.
    holes = {(rnd.randint(0, 7), rnd.randint(1, 10)) for _ in range(14 if bald else 9)}
    cloth = lambda x, y: shade(shirt, .8) if (x + y*3) % 5 == 0 else dirty(shirt, .12)
    fill('body', lambda s, x, y, w, h: pants if s == 'down' or s != 'up' and y > 10 else dirty(tone, .2) if (x, y) in holes or s == 'north' and y < 4 and abs(x - 3.5) < 3 - y*.7 or bald and s == 'north' and x > 4 and y < 8 else cloth(x, y), 9)
    if bald:
        pelt = lambda x, y: (62, 50, 42) if (x*7 + y*5) % 4 else (44, 36, 32)
        fill('coat', lambda s, x, y, w, h: pelt(x, y) if s in ('east', 'west', 'up') and y < 4 or s == 'south' and y < 9 - x % 3 or s == 'north' and y < 2 + x % 2 else None, 11)
        for arm in ('right_sleeve', 'left_sleeve'): fill(arm, lambda s, x, y, w, h: pelt(x, y) if s == 'up' or s != 'down' and y < 3 + x % 2 else None, 11)
    for i, arm in enumerate(('right_arm', 'left_arm')):
        ends = [rnd.randint(2, 4) + (3 if i else 0) for _ in range(4)]
        fill(arm, lambda s, x, y, w, h: mud if s == 'down' or s != 'up' and y > 9 and rnd.random() < .6 else cloth(x, y) if s == 'up' or y < ends[x] else dirty(tone, .2))
    for i, leg in enumerate(('right_leg', 'left_leg')):
        ends = [rnd.randint(6, 8) + (2 if i else 0) for _ in range(4)]
        fill(leg, lambda s, x, y, w, h: mud if s == 'down' or s != 'up' and y > 9 and rnd.random() < .7 else dirty(pants, .15) if s == 'up' or y < ends[x] else dirty(tone, .3))
    picture(img, ASSETS/f'textures/entity/{name}.png', RP/f'textures/entity/ls_{name}.png')

def person_shape():
    """The shape of a person, turned the way Bedrock counts: y up from the ground."""
    def bone(name, pivot, cubes, parent=None): return {'name': name, **({'parent': parent} if parent else {}), 'pivot': pivot, 'cubes': [{'origin': o, 'size': list(PARTS[p][2:]), 'uv': list(PARTS[p][:2]), **({'inflate': i} if i else {})} for p, o, i in cubes]}
    write(RP/'models/entity/ls_feral.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.feral', 'texture_width': 64, 'texture_height': 64, 'visible_bounds_width': 3, 'visible_bounds_height': 3.5, 'visible_bounds_offset': [0, 1.25, 0]}, 'bones': [
        bone('body', [0, 24, 0], [('body', [-4, 12, -2], 0), ('coat', [-4, 12, -2], .25)]), bone('head', [0, 24, 0], [('head', [-4, 24, -4], 0), ('hat', [-4, 24, -4], .5)]),
        bone('rightArm', [-5, 22, 0], [('right_arm', [-8, 12, -2], 0), ('right_sleeve', [-8, 12, -2], .25)]), {'name': 'rightItem', 'parent': 'rightArm', 'pivot': [-6, 15, 1]}, bone('leftArm', [5, 22, 0], [('left_arm', [4, 12, -2], 0), ('left_sleeve', [4, 12, -2], .25)]),
        {'name': 'leftItem', 'parent': 'leftArm', 'pivot': [6, 15, 1]}, bone('rightLeg', [-1.9, 12, 0], [('right_leg', [-3.9, 0, -2], 0)]), bone('leftLeg', [1.9, 12, 0], [('left_leg', [-.1, 0, -2], 0)])]}]})
    swing = lambda sign, much: f'math.cos(query.modified_distance_moved * 38.17 {"+ 180" if sign else ""}) * {much} * query.modified_move_speed'
    blow = 'math.sin(math.clamp(variable.attack_time, 0, 1) * 180)'
    write(RP/'animations/ls_feral.animation.json', {'format_version': '1.8.0', 'animations': {
        'animation.ls.feral.walk': {'loop': True, 'bones': {'rightLeg': {'rotation': [swing(0, 50), 0, 0]}, 'leftLeg': {'rotation': [swing(1, 50), 0, 0]}, 'leftArm': {'rotation': [swing(0, 40), 0, 0]}, 'rightArm': {'rotation': [f'{swing(1, 40)} - 15 - {blow} * 75', 0, 0]}}},
        'animation.ls.feral.bow': {'loop': True, 'bones': {'rightArm': {'rotation': ['-90 + query.target_x_rotation', '-6 + query.target_y_rotation', 0]}, 'leftArm': {'rotation': ['-90 + query.target_x_rotation', '28 + query.target_y_rotation', 0]}}}}})
    for n, (title, *_) in FOLK.items():
        write(RP/f'entity/wild/{n}.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': f'ls:{n}', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': f'textures/entity/ls_{n}'}, 'geometry': {'default': 'geometry.ls.feral'},
            'animations': {'walk': 'animation.ls.feral.walk', 'look': 'animation.common.look_at_target', 'bow': 'animation.ls.feral.bow'}, 'scripts': {'animate': ['look', *([{'walk': '!query.has_target'}, {'bow': 'query.has_target'}, ] if n == 'feral_archer' else ['walk'])]},
            'render_controllers': ['controller.render.default'], 'enable_attachables': True, 'spawn_egg': {'texture': f'ls_{n}_spawn_egg', 'texture_index': 0}}}})

# ---------------------------------------------------------------- blocks
def dots(name, colors, grain):
    rnd = random.Random(name); img = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            c = colors[grain(x, y, rnd) % len(colors)]; d = rnd.randint(-6, 6); img.putpixel((x, y), (*(max(0, min(255, q + d)) for q in c), 255))
    picture(img, ASSETS/f'textures/block/{name}.png', RP/f'textures/blocks/ls_{name}.png')
def textures():
    dots('rough_bark', [(92, 66, 42), (78, 55, 35), (104, 76, 49)], lambda x, y, r: (x*5 + (y//4)*(x % 3)) % 3)
    dots('rough_cut', [(196, 160, 108), (180, 143, 92), (208, 174, 122)], lambda x, y, r: int(((x - 7.5)**2 + (y - 7.5)**2)**.5*1.3) % 3)
    dots('rough_stone', [(122, 120, 116), (106, 104, 101), (138, 136, 131)], lambda x, y, r: r.randint(0, 2))
    dots('rough_cord', [(170, 146, 96), (146, 122, 78), (186, 164, 114)], lambda x, y, r: (x + y) % 3)
B, C, R, K = 'rough_bark', 'rough_cut', 'rough_stone', 'rough_cord'
def tip(x, z, w, y0, h, point=2): return [(x, y0, z, x + w, y0 + h, z + w, B), (x + w/4, y0 + h, z + w/4, x + 3*w/4, y0 + h + point, z + 3*w/4, C)]
SHAPES = {'stakes': [q for x, z, h in ((1, 2, 8), (6, 0, 6), (11, 3, 9), (3, 7, 7), (8, 6, 10), (13, 9, 7), (1, 12, 9), (6, 12, 8), (11, 13, 6)) for q in tip(x, z, 2, 0, h, 3)] + [(0, 1, 4, 16, 3, 6, B), (0, 1, 10, 16, 3, 12, B)],
    'palisade': [q for x, z, h in ((0, 0, 16), (8, 0, 14), (0, 8, 14), (8, 8, 16)) for q in tip(x, z, 8, 0, h, 4)] + [(-.2, 10, -.2, 16.2, 12, 16.2, K)],
    'snare': [(2, 0, 2, 14, .8, 3.5, K), (2, 0, 12.5, 14, .8, 14, K), (2, 0, 3.5, 3.5, .8, 12.5, K), (12.5, 0, 3.5, 14, .8, 12.5, K), (7.25, 0, 0, 8.75, 5, 1.5, B), (7.5, 0, 1.5, 8.5, .6, 2, K)],
    'snare_sprung': [(6, 0, 6, 10, 1.6, 10, K), (7.25, 0, 0, 8.75, 5, 1.5, B), (7.5, 3.5, 1.5, 8.5, 4.5, 6, K)],
    'bonfire': [(x, 0, z, x + 4, h, z + 4, R) for x, z, h in ((0, 0, 3), (6, -1, 4), (12, 0, 3), (13, 6, 4), (12, 12, 3), (6, 13, 4), (0, 12, 3), (-1, 6, 4))] + [(3, 0, 5, 13, 3, 8, B), (3, 0, 9, 13, 3, 12, B), (5, 3, 3, 8, 6, 13, B), (9, 3, 3, 12, 6, 13, B)]}
FLAMES = [(-2, 5, 8, 18, 25, 8, 'fire'), (8, 5, -2, 8, 25, 18, 'fire')]
def model(name, boxes, fire=False):
    tex = {t: f'living_seasons:block/{t}' for t in dict.fromkeys((B, C, R, K, *(b[6] for b in boxes)))}
    look = lambda b: {k: {'texture': '#' + b[6]} for k in ('north', 'south', 'east', 'west', 'up', 'down')}
    parts = [{'from': list(b[:3]), 'to': list(b[3:6]), 'faces': look(b)} for b in boxes]
    # A face takes its place on the picture from its place in the block, so what sticks out has to say it.
    for p in parts:
        f, t = p['from'], p['to']; w, h, d = (t[i] - f[i] for i in range(3))
        for side, face in p['faces'].items():
            a, b = (w, d) if side in ('up', 'down') else (w, h) if side in ('north', 'south') else (d, h)
            u, v = (f[0] % 16, f[2] % 16) if side in ('up', 'down') else (f[0] % 16, 16 - min(h, 16)); a, b = min(a, 16), min(b, 16); u, v = min(u, 16 - a), min(v, 16 - b)
            face['uv'] = [round(q, 3) for q in (u, v, u + a, v + b)]
    if fire:
        tex['fire'] = 'minecraft:block/campfire_fire'
        for b in FLAMES:
            p = {'from': list(b[:3]), 'to': list(b[3:6]), 'rotation': {'origin': [8, 8, 8], 'axis': 'y', 'angle': 45}, 'shade': False, 'light_emission': 15}
            p['faces'] = {k: {'texture': '#fire', 'uv': [0, 0, 16, 16]} for k in (('north', 'south') if b[2] == b[5] else ('east', 'west'))}; parts.append(p)
    write(ASSETS/f'models/block/{name}.json', {'parent': 'minecraft:block/block', 'render_type': 'cutout', 'textures': {'particle': f'living_seasons:block/{boxes[0][6]}', **tex}, 'elements': parts})
def geo(name, bones):
    def cube(b):
        w, h, d = (b[i + 3] - b[i] for i in range(3)); uv = {}
        for side in ('north', 'south', 'east', 'west', 'up', 'down'):
            p, q = (w, d) if side in ('up', 'down') else (w, h) if side in ('north', 'south') else (d, h)
            if b[6] == 'fire': a = {'uv': [0, 0], 'uv_size': [16, 16]}
            else:
                p, q = min(p, 16), min(q, 16); u, v = min(b[0] % 16, 16 - p), min(b[2] % 16 if side in ('up', 'down') else 16, 16 - q); a = {'uv': [num(round(u, 3)), num(round(v, 3))], 'uv_size': [num(round(p, 3)), num(round(q, 3))]}
            if p and q: uv[side] = {**a, 'material_instance': b[6]}
        return {'origin': [num(round(b[0] - 8, 3)), num(b[1]), num(round(b[2] - 8, 3))], 'size': [num(round(v, 3)) for v in (w, h, d)], 'uv': uv, **({'pivot': [0, 0, 0], 'rotation': [0, 45, 0]} if b[6] == 'fire' else {})}
    write(RP/f'models/blocks/ls_{name}.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': f'geometry.ls.{name}', 'texture_width': 16, 'texture_height': 16, 'visible_bounds_width': 3, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, 1, 0]},
        'bones': [{'name': n, 'pivot': [0, 0, 0], 'cubes': [cube(b) for b in boxes]} for n, boxes in bones.items()]}]})

RECIPES = {'stakes': (['S S', 'SFS'], 2), 'snare': (['FSF', ' F '], 1), 'palisade': (['LFL'], 4)}
def blocks():
    for n in ('stakes', 'palisade', 'snare', 'snare_sprung', 'bonfire'): model(n, SHAPES[n])
    model('bonfire_lit', SHAPES['bonfire'], True)
    variants = {'stakes': {'': 'stakes'}, 'palisade': {'': 'palisade'}, 'snare': {'set=true': 'snare', 'set=false': 'snare_sprung'}, 'bonfire': {'fire=0': 'bonfire', 'fire=1': 'bonfire_lit', 'fire=2': 'bonfire_lit'}}
    for n, v in variants.items():
        write(ASSETS/f'blockstates/{n}.json', {'variants': {k: {'model': f'living_seasons:block/{m}'} for k, m in v.items()}})
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:block/{n}'}})
        if n != 'bonfire': write(LS/f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'living_seasons:{n}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    def add(d): d['values'] += [v for v in (f'living_seasons:{n}' for n in BLOCKS) if v not in d['values']]
    merge(DATA/'minecraft/tags/block/mineable/axe.json', add)
    keys = {'S': ('minecraft:stick', ('minecraft:stick',)), 'F': (['living_seasons:plant_fiber', 'minecraft:string'], ('ls:plant_fiber', 'minecraft:string')), 'L': ('#minecraft:logs', ({'tag': 'minecraft:logs'},))}
    for n, (rows, many) in RECIPES.items():
        used = {k for r in rows for k in r if k != ' '}
        write(LS/f'recipe/{n}.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'key': {k: keys[k][0] for k in keys if k in used}, 'pattern': rows, 'result': {'count': many, 'id': f'living_seasons:{n}'}})
        write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': keys['F'][0]}]}, 'trigger': 'minecraft:inventory_changed'},
            'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{n}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{n}']}})
        for i, fiber in enumerate(keys['F'][1]):
            key = {k: ({'item': fiber} if k == 'F' else keys[k][1][0] if isinstance(keys[k][1][0], dict) else {'item': keys[k][1][0]}) for k in keys if k in used}
            tail = f'_{i + 1}' if i else ''
            write(BP/f'recipes/wild/{n}{tail}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': f'ls:{n}{tail}'}, 'tags': ['crafting_table'], 'pattern': rows, 'key': key, 'unlock': [{'item': fiber}], 'result': {'item': f'ls:{n}', 'count': many}}})
    geo('stakes', {'stakes': SHAPES['stakes']}); geo('palisade', {'palisade': SHAPES['palisade']}); geo('snare', {'set': SHAPES['snare'], 'sprung': SHAPES['snare_sprung']}); geo('bonfire', {'wood': SHAPES['bonfire'], 'fire': FLAMES})
    stuff = {t: {'texture': f'ls_{t}', 'render_method': 'alpha_test'} for t in (B, C, R, K)}
    def block(n, parts, states=None, shape=None, permutations=(), first=B, category='equipment'):
        write(BP/f'blocks/{n}.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': category}, **({'states': states} if states else {})},
            'components': {'minecraft:geometry': shape or f'geometry.ls.{n}', 'minecraft:material_instances': {'*': stuff[first], **stuff, **({'fire': {'texture': 'ls_wildfire', 'render_method': 'alpha_test', 'ambient_occlusion': False, 'face_dimming': False}} if n == 'bonfire' else {})},
                'minecraft:display_name': f'tile.ls:{n}.name', 'minecraft:light_dampening': 0, 'minecraft:map_color': '#5c422a', **parts}, 'permutations': list(permutations)}})
    flat = {'origin': [-8, 0, -8], 'size': [16, 1, 16]}
    ground = {'minecraft:placement_filter': {'conditions': [{'allowed_faces': ['up']}]}}
    block('stakes', {'minecraft:collision_box': flat, 'minecraft:selection_box': {'origin': [-8, 0, -8], 'size': [16, 10, 16]}, 'minecraft:destructible_by_mining': {'seconds_to_destroy': 1}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 2}, **ground, 'ls:trap': {}})
    block('snare', {'minecraft:collision_box': {'origin': [-8, 0, -8], 'size': [16, .5, 16]}, 'minecraft:selection_box': {'origin': [-7, 0, -8], 'size': [14, 2, 14]}, 'minecraft:destructible_by_mining': {'seconds_to_destroy': .3}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 0}, **ground, 'ls:trap': {}},
        {'ls:set': [True, False]}, {'identifier': 'geometry.ls.snare', 'bone_visibility': {'set': "q.block_state('ls:set')", 'sprung': "!q.block_state('ls:set')"}}, first=K)
    block('palisade', {'minecraft:collision_box': {'origin': [-8, 0, -8], 'size': [16, 16, 16]}, 'minecraft:destructible_by_mining': {'seconds_to_destroy': 3}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 5}}, category='construction')
    block('bonfire', {'minecraft:collision_box': {'origin': [-8, 0, -8], 'size': [16, 6, 16]}, 'minecraft:selection_box': {'origin': [-8, 0, -8], 'size': [16, 8, 16]}, 'minecraft:destructible_by_mining': {'seconds_to_destroy': 6}, 'minecraft:destructible_by_explosion': False, 'minecraft:loot': 'loot_tables/blocks/ls_nothing.json', 'ls:bonfire': {}},
        {'ls:fire': [0, 1, 2]}, {'identifier': 'geometry.ls.bonfire', 'bone_visibility': {'fire': "q.block_state('ls:fire') > 0"}}, [{'condition': "q.block_state('ls:fire') > 0", 'components': {'minecraft:light_emission': 15}}], R)
    write(BP/'loot_tables/blocks/ls_nothing.json', {'pools': []})
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in (B, C, R, K)}))
    merge(RP/'blocks.json', lambda d: d.update({f'ls:{n}': {'sound': 'wood'} for n in BLOCKS}))

# ---------------------------------------------------------------- people
HAS = {'feral_brawler': [('hide', 0, 2), ('minecraft:flint', 0, 2), ('cooked_game_meat', 0, 1), ('fang', 0, 1)], 'feral_archer': [('minecraft:arrow', 1, 4), ('plant_fiber', 0, 3), ('minecraft:feather', 0, 2)],
    'feral_alpha': [('tusk', 1, 2), ('fang', 2, 4), ('bear_pelt', 1, 3), ('minecraft:copper_ingot', 2, 5)]}
CHEST = [('fang', 1, 3, 10), ('hide', 2, 5, 14), ('cooked_game_meat', 2, 5, 14), ('minecraft:flint', 2, 6, 10), ('plant_fiber', 3, 8, 10), ('bola', 1, 2, 8), ('snare', 1, 2, 8), ('stakes', 2, 5, 8), ('minecraft:copper_ingot', 1, 4, 8), ('wolf_pelt', 1, 3, 6), ('tusk', 1, 1, 4), ('hunting_horn', 1, 1, 2)]
def people():
    java = lambda n: n if ':' in n else 'living_seasons:' + n; rock = lambda n: n if ':' in n else 'ls:' + n
    count = lambda a, b: {'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': a, 'max': b}}; many = lambda a, b: {'function': 'set_count', 'count': {'min': a, 'max': b}}
    for n, drops in HAS.items():
        write(LS/f'loot_table/entities/{n}.json', {'type': 'minecraft:entity', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': java(i), 'functions': [count(a, b)]}]} for i, a, b in drops], 'random_sequence': f'living_seasons:entities/{n}'})
        write(BP/f'loot_tables/entities/ls_{n}.json', {'pools': [{'rolls': 1, 'entries': [{'type': 'item', 'name': rock(i), 'weight': 1, 'functions': [many(a, b)]}]} for i, a, b in drops]})
        write(BP/f'loot_tables/entities/ls_{n}_gear.json', {'pools': [{'rolls': 1, 'entries': [{'type': 'item', 'name': FOLK[n][6][1], 'weight': 1}]}]})
    write(LS/'loot_table/chests/feral_camp.json', {'type': 'minecraft:chest', 'pools': [{'rolls': {'type': 'minecraft:uniform', 'min': 5, 'max': 8}, 'entries': [{'type': 'minecraft:item', 'name': java(i), 'weight': w, 'functions': [count(a, b)]} for i, a, b, w in CHEST]}], 'random_sequence': 'living_seasons:chests/feral_camp'})
    write(BP/'loot_tables/chests/ls_feral_camp.json', {'pools': [{'rolls': {'min': 5, 'max': 8}, 'entries': [{'type': 'item', 'name': rock(i), 'weight': w, 'functions': [many(a, b)]} for i, a, b, w in CHEST]}]})
    foe = {'test': 'is_family', 'subject': 'other', 'value': 'player'}; tame = {'test': 'is_family', 'subject': 'other', 'value': 'ls_tame'}
    hunts = lambda far, see: {'minecraft:behavior.nearest_attackable_target': {'priority': 2, 'must_see': see, 'must_see_forget_duration': 10, 'reselect_targets': True, 'within_radius': far, 'entity_types': [{'filters': {'any_of': [foe, tame]}, 'max_dist': far}]}}
    for n, (title, health, hit, speed, big, xp, _) in FOLK.items():
        fight = {'minecraft:behavior.ranged_attack': {'priority': 3, 'attack_interval_min': 1.6, 'attack_interval_max': 2.6, 'attack_radius': 14, 'speed_multiplier': 1}, 'minecraft:shooter': {'def': 'minecraft:arrow'}} if n == 'feral_archer' else {'minecraft:behavior.melee_attack': {'priority': 4, 'speed_multiplier': 1.2, 'track_target': True}}
        write(BP/f'entities/wild/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': f'ls:{n}', 'spawn_category': 'monster', 'is_spawnable': True, 'is_summonable': True},
            'component_groups': {'ls:raider': {**hunts(48, False), 'minecraft:follow_range': {'value': 56, 'max': 64}}},
            'components': {'minecraft:type_family': {'family': [n, 'ls_feral', 'monster', 'mob']}, 'minecraft:health': {'value': health, 'max': health}, 'minecraft:attack': {'damage': hit}, 'minecraft:movement': {'value': speed}, 'minecraft:scale': {'value': big}, 'minecraft:follow_range': {'value': 28, 'max': 64},
                'minecraft:equipment': {'table': f'loot_tables/entities/ls_{n}_gear.json', 'slot_drop_chance': [{'slot': 'slot.weapon.mainhand', 'drop_chance': .05}]}, 'minecraft:collision_box': {'width': .6, 'height': 1.9}, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': True, 'is_pushable_by_piston': True},
                'minecraft:nameable': {}, 'minecraft:persistent': {}, 'minecraft:breathable': {'total_supply': 15, 'suffocate_time': 0}, 'minecraft:movement.basic': {}, 'minecraft:jump.static': {}, 'minecraft:can_climb': {}, 'minecraft:navigation.walk': {'can_path_over_water': True, 'avoid_damage_blocks': True, 'can_open_doors': True, 'can_pass_doors': True},
                'minecraft:annotation.open_door': {}, 'minecraft:loot': {'table': f'loot_tables/entities/ls_{n}.json'}, 'minecraft:experience_reward': {'on_death': f'query.last_hit_by_player ? {xp} : 0'}, **({'minecraft:knockback_resistance': {'value': .5}} if n == 'feral_alpha' else {}),
                'minecraft:home': {'restriction_radius': 16, 'restriction_type': 'random_movement'}, **hunts(20, True), **fight, 'minecraft:behavior.float': {'priority': 0}, 'minecraft:behavior.open_door': {'priority': 5, 'close_door_after': False}, 'minecraft:behavior.hurt_by_target': {'priority': 1, 'alert_same_type': True},
                'minecraft:behavior.random_stroll': {'priority': 7, 'speed_multiplier': .7}, 'minecraft:behavior.look_at_player': {'priority': 8, 'look_distance': 12}, 'minecraft:behavior.random_look_around': {'priority': 9}},
            'events': {'ls:raid': {'add': {'component_groups': ['ls:raider']}}}}})
    # Eggs, words, sounds.
    base = Image.open(ASSETS/'textures/item/dire_wolf_spawn_egg.png').convert('RGBA')
    for n, tint in (('feral_brawler', (190, 120, 76)), ('feral_archer', (150, 140, 96)), ('feral_alpha', (190, 60, 46))):
        egg = base.copy()
        for y in range(16):
            for x in range(16):
                p = egg.getpixel((x, y))
                if p[3]: l = sum(p[:3])/3/110; egg.putpixel((x, y), (*(min(255, int(q*l)) for q in tint), 255))
        picture(egg, ASSETS/f'textures/item/{n}_spawn_egg.png', RP/f'textures/items/ls_{n}_spawn_egg.png')
        write(ASSETS/f'items/{n}_spawn_egg.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}_spawn_egg'}}); write(ASSETS/f'models/item/{n}_spawn_egg.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}_spawn_egg'}})
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}_spawn_egg': {'textures': f'textures/items/ls_{n}_spawn_egg'} for n in FOLK}))
    voice = {'volume': 1, 'pitch': [1.05, 1.3], 'events': {'ambient': 'mob.zombie_villager.say', 'hurt': 'mob.zombie_villager.hurt', 'death': 'mob.zombie_villager.death'}}
    merge(RP/'sounds.json', lambda d: d['entity_sounds']['entities'].update({f'ls:{n}': voice for n in FOLK}))
    def words(d):
        d.update({f'living_seasons.feral.{k}': v for k, v in WORDS.items()}); d.update({f'block.living_seasons.{n}': t for n, t in BLOCKS.items()})
        for n, f in FOLK.items(): d[f'entity.living_seasons.{n}'] = f[0]; d[f'item.living_seasons.{n}_spawn_egg'] = f[0] + ' Spawn Egg'
        d.update({'living_seasons.settings.ferals': 'Ferals in the woods', 'living_seasons.settings.ferals.tip': 'People who lost their minds in the woods make camp near you and come for your home at night, more of them every time and most of all in winter. Kill their alpha and light the bonfire to take the camp.'})
    merge(ASSETS/'lang/en_us.json', words)
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'tile.ls:{n}.name': t for n, t in BLOCKS.items()}, **{f'entity.ls:{n}.name': f[0] for n, f in FOLK.items()}, **{f'item.spawn_egg.entity.ls:{n}.name': f[0] + ' Spawn Egg' for n, f in FOLK.items()}}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))
    write(BP/'scripts/feralwords.js', '/** Written by tools/gen_ferals.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n')

if __name__ == '__main__':
    for n in FOLK: skin(n)
    person_shape(); textures(); blocks(); people()
