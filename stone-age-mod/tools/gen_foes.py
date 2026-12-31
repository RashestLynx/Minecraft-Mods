"""The bands of the later ages that take the place of the ferals: skins, loot, eggs, words and how they fight on Bedrock.
Run: python tools/gen_foes.py     (needs Pillow; run gen_ferals.py first)"""
import copy, json, random
import gen_ferals as F
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture, faces

LS = DATA/'living_seasons'
# name: words, age, role, health, damage, speed, size, armor, experience, weapon, shots one after the other. The same numbers are in Feral.java.
FOES = {'bronze_raider': ('Bronze Raider', 1, 'fighter', 26, 6, .3, 1, 4, 8, 'ls:bronze_sword', 0),
    'bronze_bowman': ('Bronze Bowman', 1, 'shooter', 20, 3, .29, 1, 2, 8, 'minecraft:bow', 0),
    'bronze_warlord': ('Bronze Warlord', 1, 'leader', 90, 8, .28, 1.15, 8, 30, 'ls:bronze_axe', 0),
    'man_at_arms': ('Man-at-Arms', 2, 'fighter', 28, 7, .29, 1, 8, 10, 'minecraft:iron_sword', 0),
    'horse_archer': ('Horse Archer', 2, 'shooter', 24, 3, .29, 1, 4, 10, 'minecraft:bow', 0),
    'black_knight': ('Black Knight', 2, 'leader', 100, 9, .27, 1.1, 14, 35, 'ls:battle_axe', 0),
    'outlaw': ('Outlaw', 3, 'fighter', 26, 3, .31, 1, 2, 12, 'ls:colt_single_action_army', 1),
    'outlaw_rifleman': ('Outlaw Rifleman', 3, 'shooter', 24, 4, .3, 1, 2, 12, 'ls:winchester_1873', 1),
    'outlaw_boss': ('Outlaw Boss', 3, 'leader', 90, 7, .3, 1.1, 6, 40, 'ls:double_barrel', 1),
    'gangster': ('Gangster', 4, 'fighter', 28, 3, .31, 1, 4, 14, 'ls:thompson', 4),
    'trench_soldier': ('Trench Soldier', 4, 'shooter', 28, 5, .3, 1, 6, 14, 'ls:lee_enfield', 1),
    'crime_boss': ('Crime Boss', 4, 'leader', 100, 4, .3, 1.1, 8, 45, 'ls:thompson', 6),
    'mercenary': ('Mercenary', 5, 'fighter', 32, 4, .32, 1, 10, 16, 'ls:m16', 3),
    'mercenary_sniper': ('Mercenary Sniper', 5, 'shooter', 28, 7, .32, 1, 8, 16, 'ls:dragunov_svd', 1),
    'mercenary_commander': ('Mercenary Commander', 5, 'leader', 110, 5, .31, 1.1, 12, 50, 'ls:scar_l', 4),
    'combat_robot': ('Combat Robot', 6, 'fighter', 40, 4, .31, 1, 14, 20, 'ls:p90', 5),
    'hunter_robot': ('Hunter Robot', 6, 'shooter', 36, 8, .33, 1, 12, 20, 'ls:dragunov_svd', 1),
    'war_robot': ('War Robot', 6, 'leader', 140, 5, .27, 1.3, 18, 60, 'ls:minigun', 10)}
FOLK = ('The ferals', 'The raiders', 'The army', 'The outlaws', 'The gangsters', 'The mercenaries', 'The combat robots')
SCREAMS = ('Screams in the dark. The ferals are coming!', 'A war horn sounds in the dark. The raiders are coming!', 'Hooves thunder in the dark. An army is coming!',
    'Gunshots in the dark. The outlaws are coming!', 'Gunfire in the dark. The gangsters are coming!', 'Shots ring out in the dark. The mercenaries are coming!', 'Heavy metal steps in the dark. The combat robots are coming!')

# ---------------------------------------------------------------- skins
C = dict(bronze=(184, 124, 58), bronze2=(140, 88, 40), red=(150, 40, 34), leather=(110, 74, 44), leather2=(80, 52, 32), linen=(196, 178, 140), steel=(150, 156, 164), steel2=(108, 114, 122), dark=(40, 42, 48),
    dark2=(26, 27, 32), blue=(50, 74, 124), white=(214, 210, 200), denim=(66, 84, 116), olive=(88, 94, 60), olive2=(66, 72, 46), tan=(166, 144, 104), black=(24, 24, 27), gold=(214, 172, 64), teal=(38, 92, 96), fur=(120, 100, 78),
    grey=(98, 100, 106), camo=(104, 106, 76), navy=(44, 50, 72), metal=(172, 178, 186), metal2=(120, 126, 136))
SKINS = [(226, 178, 144), (198, 144, 108), (150, 102, 74), (108, 72, 52), (236, 194, 164)]
# hat: up to which row it goes in front and at the sides; mask: from which row the face is covered; robot: how the visor glows.
LOOK = {'bronze_raider': dict(hat='bronze', rows=(3, 6), trim='red', body='red', plate='bronze', legs='leather', arms='red', boots='leather2', skin=1),
    'bronze_bowman': dict(hat='leather', rows=(2, 4), body='linen', plate=None, belt='leather2', strap='leather', legs='linen', arms=None, boots='leather', skin=2),
    'bronze_warlord': dict(hat='bronze', rows=(3, 7), trim='gold', cheeks=True, body='red', plate='bronze', legs='bronze2', arms='bronze', boots='leather2', cape='red', skin=0, beard=(60, 44, 32)),
    'man_at_arms': dict(hat='steel', rows=(3, 7), cheeks=True, body='steel2', plate='blue', half='white', legs='steel2', arms='steel2', boots='dark', skin=4),
    'horse_archer': dict(hat='steel2', rows=(2, 5), trim='fur', body='teal', plate='leather', belt='gold', legs='leather2', arms='teal', boots='dark', skin=1),
    'black_knight': dict(hat='dark', rows=(8, 8), slit=(196, 60, 40), body='dark', plate='dark2', belt='steel2', legs='dark', arms='dark', boots='black', cape='red', skin=0, edge='steel2'),
    'outlaw': dict(hat='leather', rows=(2, 2), trim='leather2', mask='red', body='linen', plate='leather2', open=True, belt='gold', legs='denim', arms='linen', boots='leather2', skin=0),
    'outlaw_rifleman': dict(hat='dark', rows=(2, 2), trim='leather', mask='blue', body='tan', plate='tan', open=True, belt='leather2', legs='leather', arms='tan', boots='leather2', skin=2),
    'outlaw_boss': dict(hat='black', rows=(2, 2), trim='gold', body='white', plate='black', open=True, belt='gold', legs='black', arms='black', boots='leather2', skin=4, beard=(50, 38, 30), cape='black'),
    'gangster': dict(hat='grey', rows=(2, 2), trim='black', body='white', tie='red', plate='navy', open=True, stripes=True, legs='navy', arms='navy', boots='black', skin=0),
    'trench_soldier': dict(hat='olive2', rows=(2, 3), body='olive', plate='olive', belt='leather', strap='leather', legs='olive2', arms='olive', boots='leather2', skin=3),
    'crime_boss': dict(hat='white', rows=(2, 2), trim='black', body='black', tie='gold', plate='white', open=True, legs='white', arms='white', boots='black', skin=1, beard=(36, 30, 28)),
    'mercenary': dict(hat='dark', rows=(2, 5), glasses=True, mask='black', body='camo', plate='tan', pockets=True, legs='camo', arms='camo', boots='black', skin=0),
    'mercenary_sniper': dict(hat='olive', rows=(2, 8), mask='olive2', body='olive2', plate='camo', legs='olive', arms='camo', boots='dark', skin=1),
    'mercenary_commander': dict(hat='red', rows=(1, 2), glasses=True, body='black', plate='dark', pockets=True, belt='gold', legs='dark', arms='black', boots='black', skin=3, beard=(30, 26, 24)),
    'combat_robot': dict(robot=(70, 220, 240), body='metal', plate='metal2', legs='metal2', arms='metal', boots='dark'),
    'hunter_robot': dict(robot=(120, 240, 90), body='olive2', plate='dark', legs='dark', arms='olive2', boots='black', shell='olive2'),
    'war_robot': dict(robot=(250, 60, 40), body='dark', plate='red', legs='dark2', arms='dark', boots='black', shell='dark')}

def skin(name):
    k = LOOK[name]; rnd = random.Random(name); img = Image.new('RGBA', (64, 64)); shade = lambda c, f: tuple(min(255, int(q*f)) for q in c)
    def dot(x, y, c, rough=5):
        d = rnd.randint(-rough, rough); img.putpixel((x, y), (*(max(0, min(255, q + d)) for q in c), 255))
    def fill(part, pick, rough=5):
        for side, (x0, y0, w, h) in faces(*F.PARTS[part]).items():
            for y in range(h):
                for x in range(w):
                    c = pick(side, x, y, w, h)
                    if c: dot(x0 + x, y0 + y, c, rough)
    robot = k.get('robot'); col = lambda n: C[n] if n else None
    tone = C[k.get('shell', 'metal')] if robot else SKINS[k['skin']]; hair = k.get('beard', (58, 42, 30))
    if robot:
        lines = lambda s, x, y, w, h: shade(tone, .68) if x in (0, w - 1) or y in (0, h - 1) else shade(tone, 1.12) if y == 1 else tone
        fill('head', lines, 3); x, y, w, h = faces(*F.PARTS['head'])['north']
        for a in range(1, 7):
            for b in (3, 4): dot(x + a, y + b, shade(robot, 1.15 if a in (2, 5) else .8), 3)
            dot(x + a, y + 6, (30, 32, 36) if a % 2 else shade(tone, .8), 2)
        for side in ('east', 'west'):
            x, y, w, h = faces(*F.PARTS['head'])[side]
            for a, b in ((3, 3), (4, 3), (3, 4), (4, 4)): dot(x + a, y + b, (44, 46, 52))
    else:
        fill('head', lambda s, x, y, w, h: tone if s in ('north', 'down') or s != 'up' and s != 'south' and y > 4 and x not in (0, 7) else hair)
        x, y, w, h = faces(*F.PARTS['head'])['north']
        face = {(1, 4): (240, 240, 236), (2, 4): (50, 60, 80), (5, 4): (50, 60, 80), (6, 4): (240, 240, 236), (3, 5): shade(tone, .86), (4, 5): shade(tone, .86), (3, 6): shade(tone, .66), (4, 6): shade(tone, .66),
            **{(a, 3): shade(hair, .9) for a in (1, 2, 5, 6)}}
        if 'beard' in k: face |= {(a, b): hair for a in range(8) for b in (6, 7) if (a, b) not in ((3, 6), (4, 6))} | {(0, 5): hair, (7, 5): hair, (2, 5): hair, (5, 5): hair}
        if k.get('mask'): face |= {(a, b): shade(C[k['mask']], .85 if (a + b) % 3 == 0 else 1) for a in range(8) for b in (5, 6, 7)}
        if k.get('glasses'): face |= {(a, 4): (20, 22, 26) for a in range(8)} | {(2, 4): (70, 110, 130), (6, 4): (70, 110, 130)}
        for (a, b), c in face.items(): dot(x + a, y + b, c, 3)
        if k.get('mask'):
            for side in ('east', 'west', 'south'):
                x, y, w, h = faces(*F.PARTS['head'])[side]
                for a in range(8):
                    for b in (5, 6, 7): dot(x + a, y + b, C[k['mask']])
        hat, (front, side_rows), trim = C[k['hat']], k['rows'], col(k.get('trim'))
        def cap(s, x, y, w, h):
            if s == 'down': return None
            if s == 'up': return trim if trim and 'cheeks' in k and x in (3, 4) else shade(hat, 1.1 if (x + y) % 5 == 0 else 1)
            if 'slit' in k and s == 'north': return k['slit'] if y == 4 and x in (1, 2, 5, 6) else (12, 12, 14) if y == 4 or y > 5 and x in (2, 5) else shade(hat, 1.35) if x in (3, 4) else hat
            rows = front if s == 'north' else side_rows
            if s == 'north' and k.get('cheeks') and x in (0, 7) and y < 7: return shade(hat, .85)
            if y >= rows: return None
            return trim if trim and y == rows - 1 else shade(hat, .85) if y == rows - 1 else hat
        fill('hat', cap)
    body, plate = C[k['body']], col(k.get('plate')); belt, strap, half = col(k.get('belt')), col(k.get('strap')), col(k.get('half'))
    fill('body', lambda s, x, y, w, h: shade(body, .8) if y == 11 or s in ('east', 'west') and x == 0 else body)
    def coat(s, x, y, w, h):
        if s in ('up', 'down'): return plate
        if k.get('cape') and s == 'south': return shade(C[k['cape']], .8 if x in (1, 4, 6) else 1)
        if belt and y == 10: return C['gold'] if s == 'north' and x in (3, 4) else shade(belt, .8)
        if strap and s in ('north', 'south') and abs(x - y*.7) < 1: return strap
        if s == 'north' and k.get('tie') and x in (3, 4) and 1 <= y < 8: return C[k['tie']] if x == 3 or y > 2 else None
        if plate is None: return None
        if k.get('open') and s == 'north' and x in (3, 4) and y < 10: return None
        if k.get('stripes') and x % 2: return shade(plate, 1.3)
        if half and (x < 4) == (s == 'north'): return half
        if k.get('pockets') and s == 'north' and y in (6, 7, 8): return shade(plate, .7) if x % 3 == 2 or y == 6 else shade(plate, .9)
        if robot and s == 'north': return robot if (x, y) in ((3, 3), (4, 3)) else shade(plate, .7) if x in (0, 7) or y in (0, 6) else plate
        return shade(plate, 1.18) if y == 1 or x == 0 else shade(plate, .8) if y > 9 or x == w - 1 else plate
    fill('coat', coat)
    arms = col(k.get('arms'))
    for arm in ('right_arm', 'left_arm'):
        fill(arm, lambda s, x, y, w, h: tone if s == 'down' or s != 'up' and y > 9 else (shade(tone, .75) if robot and y in (5, 6) else (arms if not robot else shade(arms, .9 if x == 0 else 1)) if arms else body if s == 'up' or y < 4 else tone))
    if plate and not k.get('open') and not half:
        for arm in ('right_sleeve', 'left_sleeve'): fill(arm, lambda s, x, y, w, h: shade(plate, 1.1) if s == 'up' or s != 'down' and y < 3 else col(k.get('edge')) if s not in ('up', 'down') and y == 3 and k.get('edge') else None)
    elif k.get('open'):
        for arm in ('right_sleeve', 'left_sleeve'): fill(arm, lambda s, x, y, w, h: shade(arms, .85) if s not in ('up', 'down') and y == 9 else None)
    legs, boots = C[k['legs']], C[k['boots']]
    for leg in ('right_leg', 'left_leg'):
        fill(leg, lambda s, x, y, w, h: boots if s == 'down' or s != 'up' and y > 8 else shade(legs, .7) if robot and y in (4, 5) else shade(legs, .85) if x == 0 or k['legs'] == 'camo' and (x*3 + y*5) % 7 < 2 else legs)
    picture(img, ASSETS/f'textures/entity/{name}.png', RP/f'textures/entity/ls_{name}.png')

# ---------------------------------------------------------------- loot
HAS = {1: [('bronze_ingot', 0, 2), ('minecraft:leather', 0, 2), ('minecraft:bread', 0, 1)], 2: [('minecraft:iron_ingot', 0, 3), ('minecraft:arrow', 0, 6), ('minecraft:bread', 0, 2)],
    3: [('steel_ingot', 0, 2), ('pistol_round', 2, 8), ('rifle_round', 1, 6)], 4: [('steel_ingot', 0, 2), ('pistol_round', 4, 14), ('rifle_round', 2, 8), ('hand_grenade', 0, 1)],
    5: [('titanium_ingot', 0, 1), ('rifle_round', 6, 18), ('hand_grenade', 0, 1), ('battery', 0, 1)], 6: [('titanium_ingot', 0, 2), ('battery', 1, 2), ('minecraft:redstone', 1, 4), ('rifle_round', 6, 20)]}
java = lambda n: n if n.startswith('minecraft:') else 'living_seasons:' + n.split(':')[-1]
rock = lambda n: n if ':' in n else 'ls:' + n
# ---------------------------------------------------------------- the horse of the horse archers, for Bedrock, where a horse of the game only carries players
# bone, parent, pivot, [(what it is, x, y, z, w, h, d, bigger)]
HORSE = [('body', None, (0, 15, 0), [('coat', -5, 11, -11, 10, 10, 22, 0)]), ('saddle', 'body', (0, 21, 0), [('saddle', -5, 12, -4, 10, 9, 9, .5)]),
    ('neck', 'body', (0, 17, -9), [('coat', -2, 16, -12, 4, 13, 7, 0), ('mane', -1, 17, -5, 2, 14, 2, 0)]), ('head', 'neck', (0, 29, -9), [('coat', -3, 26, -13, 6, 6, 8, 0), ('nose', -2, 26, -18, 4, 5, 5, 0), ('coat', -2.5, 32, -6, 2, 3, 1, 0), ('coat', .5, 32, -6, 2, 3, 1, 0)]),
    ('tail', 'body', (0, 20, 11), [('mane', -1.5, 7, 10, 3, 14, 4, 0)]), *((f'leg{i}', None, (x, 11, z), [('leg', x - 2, 0, z - 2, 4, 11, 4, 0)]) for i, (x, z) in enumerate(((-3, -8), (3, -8), (-3, 8), (3, 8))))]
def horse():
    rnd = random.Random('war horse'); img = Image.new('RGBA', (128, 128)); x = y = row = 0; bones = []
    colors = {'coat': (112, 70, 42), 'mane': (38, 28, 24), 'nose': (78, 52, 38), 'leg': (100, 62, 38), 'saddle': (122, 48, 34)}
    for name, parent, pivot, cubes in HORSE:
        out = []
        for part, a, b, c, w, h, d, more in cubes:
            if x + 2*(w + d) > 128: x, y, row = 0, y + row, 0
            for side, (u, v, fw, fh) in faces(x, y, w, h, d).items():
                for j in range(fh):
                    for i in range(fw):
                        t = colors[part]
                        if part == 'leg' and side not in ('up', 'down') and j > 8: t = (44, 38, 36)
                        elif part == 'saddle': t = (206, 164, 70) if side in ('east', 'west') and j == fh - 1 or side in ('north', 'south') else (92, 56, 34) if side == 'up' else t if side != 'down' else (92, 56, 34)
                        elif part == 'coat' and (w, d) == (6, 8) and side in ('east', 'west') and j == 2 and i in (3, 4): t = (20, 18, 18)
                        elif part == 'nose' and side == 'north' and j == 1 and i in (0, 3): t = (24, 20, 20)
                        n = rnd.randint(-6, 6); img.putpixel((u + i, v + j), (*(max(0, min(255, q + n)) for q in t), 255))
            out.append({'origin': [a, b, c], 'size': [w, h, d], 'uv': [x, y], **({'inflate': more} if more else {})}); x += 2*(w + d); row = max(row, h + d)
        bones.append({'name': name, **({'parent': parent} if parent else {}), 'pivot': list(pivot), **({'rotation': [25, 0, 0]} if name == 'neck' else {'rotation': [20, 0, 0]} if name == 'tail' else {}), 'cubes': out})
    picture(img, RP/'textures/entity/ls_war_horse.png')
    write(RP/'models/entity/ls_war_horse.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.war_horse', 'texture_width': 128, 'texture_height': 128, 'visible_bounds_width': 4, 'visible_bounds_height': 4, 'visible_bounds_offset': [0, 1.25, 0]}, 'bones': bones}]})
    leg = lambda back, much=38: [f'math.cos(query.modified_distance_moved * 32 + {back}) * {much} * math.min(1, query.modified_move_speed * 1.5)', 0, 0]
    write(RP/'animations/ls_war_horse.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.war_horse.move': {'loop': True, 'bones': {'leg0': {'rotation': leg(0)}, 'leg1': {'rotation': leg(40)}, 'leg2': {'rotation': leg(180)}, 'leg3': {'rotation': leg(220)},
        'neck': {'rotation': leg(90, 6)}, 'tail': {'rotation': [f'math.min(1, query.modified_move_speed) * -30', 0, 'math.sin(query.life_time * 90) * 5']}}}}})
    write(RP/'entity/wild/war_horse.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:war_horse', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/entity/ls_war_horse'}, 'geometry': {'default': 'geometry.ls.war_horse'},
        'animations': {'move': 'animation.ls.war_horse.move'}, 'scripts': {'animate': ['move']}, 'render_controllers': ['controller.render.default']}}})
    write(BP/'entities/wild/war_horse.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': 'ls:war_horse', 'is_spawnable': False, 'is_summonable': True}, 'components': {
        'minecraft:type_family': {'family': ['horse', 'war_horse', 'mob']}, 'minecraft:health': {'value': 26, 'max': 26}, 'minecraft:movement': {'value': .25}, 'minecraft:collision_box': {'width': 1.4, 'height': 1.6}, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': True, 'is_pushable_by_piston': True},
        'minecraft:persistent': {}, 'minecraft:nameable': {}, 'minecraft:breathable': {'total_supply': 15, 'suffocate_time': 0}, 'minecraft:movement.basic': {}, 'minecraft:jump.static': {}, 'minecraft:navigation.walk': {'can_path_over_water': True, 'avoid_damage_blocks': True},
        'minecraft:variable_max_auto_step': {'base_value': 1.0625, 'controlled_value': 1.0625, 'jump_prevented_value': 1.0625}, 'minecraft:behavior.float': {'priority': 0}, 'minecraft:loot': {'table': 'loot_tables/entities/horse.json'},
        'minecraft:rideable': {'seat_count': 1, 'family_types': ['horse_archer'], 'seats': {'position': [0, 1.15, .1]}}}}})
    merge(RP/'sounds.json', lambda d: d['entity_sounds']['entities'].update({'ls:war_horse': {'volume': .8, 'pitch': [.8, 1.2], 'events': {'ambient': 'mob.horse.idle', 'hurt': 'mob.horse.hit', 'death': 'mob.horse.death'}}}))

def people():
    count = lambda a, b: {'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': a, 'max': b}}
    base = json.loads((BP/'entities/wild/feral_brawler.json').read_text(encoding='utf-8')); bows = json.loads((BP/'entities/wild/feral_archer.json').read_text(encoding='utf-8'))
    look = json.loads((RP/'entity/wild/feral_brawler.entity.json').read_text(encoding='utf-8'))
    player = {'filters': {'any_of': [{'test': 'is_family', 'subject': 'other', 'value': 'player'}, {'test': 'is_family', 'subject': 'other', 'value': 'ls_tame'}]}}
    for n, (title, age, role, health, hit, speed, size, armor, xp, weapon, burst) in FOES.items():
        boss = role == 'leader'; drops = [(i, a*(3 if boss else 1) + (1 if boss else 0), b*(3 if boss else 1)) for i, a, b in HAS[age]]
        write(LS/f'loot_table/entities/{n}.json', {'type': 'minecraft:entity', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': java(i), 'functions': [count(a, b)]}]} for i, a, b in drops], 'random_sequence': f'living_seasons:entities/{n}'})
        write(BP/f'loot_tables/entities/ls_{n}.json', {'pools': [{'rolls': 1, 'entries': [{'type': 'item', 'name': rock(i), 'weight': 1, 'functions': [{'function': 'set_count', 'count': {'min': a, 'max': b}}]}]} for i, a, b in drops]})
        write(BP/f'loot_tables/entities/ls_{n}_gear.json', {'pools': [{'rolls': 1, 'entries': [{'type': 'item', 'name': weapon, 'weight': 1}]}]})
        bow, gun = weapon == 'minecraft:bow', burst > 0
        e = copy.deepcopy(bows if bow else base); d = e['minecraft:entity']; d['description']['identifier'] = f'ls:{n}'; c = d['components']
        c['minecraft:type_family'] = {'family': [n, 'ls_feral', 'ls_foe', 'monster', 'mob']}; c['minecraft:health'] = {'value': health, 'max': health}; c['minecraft:attack'] = {'damage': hit}; c['minecraft:movement'] = {'value': speed}; c['minecraft:scale'] = {'value': size}
        c['minecraft:equipment']['table'] = f'loot_tables/entities/ls_{n}_gear.json'; c['minecraft:loot'] = {'table': f'loot_tables/entities/ls_{n}.json'}; c['minecraft:experience_reward'] = {'on_death': f'query.last_hit_by_player ? {xp} : 0'}
        if boss: c['minecraft:knockback_resistance'] = {'value': .5}
        # Steel stops a part of every blow, the more of it the more.
        c['minecraft:damage_sensor'] = {'triggers': [{'cause': 'all', 'damage_multiplier': round(1 - armor*.03, 2)}]}
        groups, events = d['component_groups'], d['events']
        on = lambda key, parts: (groups.__setitem__(f'ls:{key}', parts), events.__setitem__(f'ls:{key}', {'add': {'component_groups': [f'ls:{key}']}}), events.__setitem__(f'ls:{key}_over', {'remove': {'component_groups': [f'ls:{key}']}}))
        around = lambda low, high, spread: {'minecraft:behavior.move_around_target': {'priority': 2, 'destination_position_range': [low, high], 'destination_pos_spread_degrees': spread, 'movement_speed': 1.2, 'height_difference_limit': 10, 'horizontal_search_distance': 5, 'vertical_search_distance': 5}}
        if gun:
            del c['minecraft:behavior.melee_attack']
            near = 4 if n == 'outlaw_boss' else 14 if role == 'shooter' else 8
            on('fight', {k: {**v, 'priority': 4} for k, v in around(near, near + 8, 90).items()}); on('flank', around(near, near + 6, 40))
            c['minecraft:behavior.move_around_target'] = {**groups['ls:fight']['minecraft:behavior.move_around_target']}
            on('hide', {'minecraft:behavior.avoid_mob_type': {'priority': 1, 'entity_types': [{**player, 'max_dist': 20, 'max_flee': 14, 'walk_speed_multiplier': 1.25, 'sprint_speed_multiplier': 1.35}]}})
            c['minecraft:behavior.look_at_target'] = {'priority': 3}
        elif not bow and age >= 2: on('around', around(3, 5, 180))
        if not gun and not bow: d['description']['properties'] = {'ls:guard': {'type': 'bool', 'default': False, 'client_sync': True}}
        write(BP/f'entities/wild/{n}.json', e)
        v = copy.deepcopy(look); q = v['minecraft:client_entity']['description']; q['identifier'] = f'ls:{n}'; q['textures'] = {'default': f'textures/entity/ls_{n}'}; q['spawn_egg']['texture'] = f'ls_{n}_spawn_egg'
        q['animations'] = {'walk': 'animation.ls.feral.walk', 'look': 'animation.common.look_at_target', 'bow': 'animation.ls.feral.bow', 'guard': 'animation.ls.foe.guard'}
        q['scripts'] = {'animate': ['look', {'walk': '!query.has_target'}, {'bow': 'query.has_target'}] if bow or gun else ['look', 'walk', {'guard': "query.property('ls:guard')"}]}
        write(RP/f'entity/wild/{n}.entity.json', v)
    write(RP/'animations/ls_foe.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.foe.guard': {'loop': True, 'bones': {'leftArm': {'rotation': [-70, 30, 0]}}}}})
    # Eggs, words, sounds.
    plain = Image.open(ASSETS/'textures/item/dire_wolf_spawn_egg.png').convert('RGBA')
    for n in FOES:
        k, egg = LOOK[n], plain.copy(); a, b = C[k['body']], C[k.get('plate') or k['legs']]
        for y in range(16):
            for x in range(16):
                p = egg.getpixel((x, y))
                if p[3]: l = sum(p[:3])/3/110; tint = b if (x*3 + y*5) % 7 < 3 else a; egg.putpixel((x, y), (*(min(255, int((q + 25)*l)) for q in tint), 255))
        picture(egg, ASSETS/f'textures/item/{n}_spawn_egg.png', RP/f'textures/items/ls_{n}_spawn_egg.png')
        write(ASSETS/f'items/{n}_spawn_egg.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}_spawn_egg'}}); write(ASSETS/f'models/item/{n}_spawn_egg.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}_spawn_egg'}})
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}_spawn_egg': {'textures': f'textures/items/ls_{n}_spawn_egg'} for n in FOES}))
    person = {'volume': 1, 'pitch': [.8, 1], 'events': {'ambient': 'mob.pillager.idle', 'hurt': 'mob.pillager.hurt', 'death': 'mob.pillager.death'}}; metal = {'volume': 1, 'pitch': [1.1, 1.3], 'events': {'ambient': 'mob.irongolem.walk', 'hurt': 'mob.irongolem.hit', 'death': 'mob.irongolem.death'}}
    merge(RP/'sounds.json', lambda d: d['entity_sounds']['entities'].update({f'ls:{n}': metal if f[1] == 6 else person for n, f in FOES.items()}))
    def words(d):
        d.pop('living_seasons.feral.screams', None)
        d.update({f'living_seasons.feral.{k}': v for k, v in F.WORDS.items()}); d.update({f'living_seasons.feral.folk.{i}': t for i, t in enumerate(FOLK)}); d.update({f'living_seasons.feral.screams.{i}': t for i, t in enumerate(SCREAMS)})
        for n, f in FOES.items(): d[f'entity.living_seasons.{n}'] = f[0]; d[f'item.living_seasons.{n}_spawn_egg'] = f[0] + ' Spawn Egg'
    merge(ASSETS/'lang/en_us.json', words)
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {'entity.ls:war_horse.name': 'War Horse', **{f'entity.ls:{n}.name': f[0] for n, f in FOES.items()}, **{f'item.spawn_egg.entity.ls:{n}.name': f[0] + ' Spawn Egg' for n, f in FOES.items()}}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\r\n', '\n').replace('\n', '\r\n').encode('utf-8'))
    write(BP/'scripts/feralwords.js', '/** Written by tools/gen_foes.py. Change the words there and in gen_ferals.py, not here. */\nexport const WORDS = ' + json.dumps(F.WORDS, indent=2) + ';\nexport const FOLK = ' + json.dumps(FOLK, indent=2) + ';\nexport const SCREAMS = ' + json.dumps(SCREAMS, indent=2) + ';\n')
    write(BP/'scripts/foelist.js', '/** Written by tools/gen_foes.py. Who comes in which age, and what they shoot with. */\nexport const FOES = ' + json.dumps({f'ls:{n}': dict(age=f[1], role=f[2], hit=f[4], gun=f[9] if f[10] else None, burst=f[10], bow=f[9] == 'minecraft:bow') for n, f in FOES.items()}, indent=2) + ';\n')
    merge(LS/'tags/entity_type/breaks_fences.json', lambda d: d['values'].extend(f'living_seasons:{n}' for n in FOES if f'living_seasons:{n}' not in d['values']))

if __name__ == '__main__':
    for n in FOES: skin(n)
    horse(); people()
