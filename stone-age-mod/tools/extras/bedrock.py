"""Writes the pictures, shapes, recipes and names for Bedrock. python tools/extras/bedrock.py"""
# OUT OF DATE since the weapons 1.2.0 merge: running this overwrites newer files with older ones. Do not run it as it is.
import json, os, re, shutil, sys
from math import asin, atan2, cos, degrees, radians, sin
import numpy as np
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import art, data as D
from java import GRIP

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
BP, RP = ROOT + '/bedrock/behavior/', ROOT + '/bedrock/resource/'
items, lang, terrain, sounds = {}, {}, {}, {}


def wr(p, o):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf8', newline='\n') as f: f.write((o if isinstance(o, str) else json.dumps(o, indent=2, ensure_ascii=False)) + '\n')


def pic(im, p):
    os.makedirs(os.path.dirname(RP + p), exist_ok=True)
    im.save(RP + p + '.png')


def merge(p, key, new):
    o = json.load(open(RP + p, encoding='utf8'))
    (o[key] if key else o).update(new)
    wr(RP + p, o)


def ident(v):
    return v.replace('living_seasons:', 'ls:')


def what(v):
    return {'tag': v[1:]} if v[0] == '#' else {'item': ident(v)}


def trim(rows):
    c = [i for i in range(len(rows[0])) if any(r[i] != ' ' for r in rows)]
    return [r[c[0]:c[-1] + 1] for r in rows]


def cubes(im, at, thick, u):
    """The picture as few boxes as will do. Seen from the side; its right end points to -z."""
    w, h = im.size
    left, out = {(x, y) for x in range(w) for y in range(h) if im.getpixel((x, y))[3]}, []
    while left:
        x, y = min(left, key=lambda q: (q[1], q[0]))
        n = m = 1
        while (x + n, y) in left: n += 1
        while all((x + i, y + m) in left for i in range(n)): m += 1
        left -= {(x + i, y + j) for i in range(n) for j in range(m)}
        r, f = lambda q: round(q, 3), lambda a, b, c, d: {'uv': [a, b], 'uv_size': [c, d]}
        out.append({'origin': [r(-thick / 2), r(-(y + m - at[1]) * u), r(-(x + n - at[0]) * u)], 'size': [r(thick), r(m * u), r(n * u)],
            'uv': {'east': f(x + n, y, -n, m), 'west': f(x, y, n, m), 'up': f(x + n // 2, y, 1, 1), 'down': f(x + n // 2, y + m - 1, 1, 1), 'north': f(x + n - 1, y, 1, m), 'south': f(x, y, 1, m)}})
    return out


# Where a held thing has to be for its handle to lie in the hand, seen in the first person.
def E(x, y, z):
    x, y, z = map(radians, (-x, -y, z))
    return np.array([[cos(z), -sin(z), 0], [sin(z), cos(z), 0], [0, 0, 1]]) @ np.array([[cos(y), 0, sin(y)], [0, 1, 0], [-sin(y), 0, cos(y)]]) @ np.array([[1, 0, 0], [0, cos(x), -sin(x)], [0, sin(x), cos(x)]])


V = lambda x, y, z: np.array([-x, y, z], float)
ARM, PIV, APOS, REST = E(95, -45, 115), V(-5, 22, 0), V(13.5, -10, 12), V(-6, 15, 1) + V(0, 0, -1)


def solve(at):
    m = ARM.T @ E(0, 180, 0)
    rot = [-degrees(atan2(m[2, 1], m[2, 2])), -degrees(asin(max(-1, min(1, -m[2, 0])))), degrees(atan2(m[1, 0], m[0, 0]))]
    q = ARM.T @ (np.array(at, float) - PIV - APOS) + PIV - REST + np.array([0, 24, 0])
    return {'position': [round(-q[0], 2), round(q[1], 2), round(q[2], 2)], 'rotation': [round(a, 2) for a in rot]}


def item(n, name, more, cat='equipment'):
    lang['item.ls:' + n] = name
    wr(BP + f'items/arms/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': 'ls:' + n, 'menu_category': {'category': cat}},
        'components': {'minecraft:icon': 'ls_' + n.replace('_full', ''), 'minecraft:display_name': {'value': 'item.ls:' + n}, **more}}})


def melee(damage, wait, uses, metal, slot='sword', reach=0, dig=None):
    o = {'minecraft:max_stack_size': 1, 'minecraft:hand_equipped': True, 'minecraft:damage': {'value': damage}, 'minecraft:enchantable': {'slot': slot, 'value': 12}, 'minecraft:can_destroy_in_creative': False,
        'minecraft:durability': {'max_durability': uses, 'damage_chance': {'min': 0, 'max': 100}}, 'minecraft:repairable': {'repair_items': [{'items': [metal], 'repair_amount': 'query.max_durability * 0.25'}]}}
    if wait > .5: o.update({'minecraft:cooldown': {'category': 'ls_melee', 'duration': wait, 'type': 'attack'}, 'minecraft:swing_duration': {'value': wait}})
    # The spear's own stab, from the hand outward: it gets further than any swing.
    if reach: o['minecraft:piercing_weapon'] = {'reach': {'min': 0.0, 'max': reach}, 'creative_reach': {'min': 0.0, 'max': reach + 2}, 'hitbox_margin': .25}
    if dig: o['minecraft:digger'] = {'use_efficiency': True, 'destroy_speeds': dig}
    return o


WOOD = lambda s: [{'block': {'tags': "q.any_tag('minecraft:is_axe_item_destructible', 'wood', 'log')"}, 'speed': s}]
LEAVES = [{'block': 'minecraft:' + n, 'speed': 60} for n in ['web', 'vine', 'bamboo', 'azalea_leaves', 'azalea_leaves_flowered'] + [w + '_leaves' for w in 'oak spruce birch jungle acacia dark_oak mangrove cherry pale_oak'.split()]]
GUN = lambda uses: {'minecraft:max_stack_size': 1, 'minecraft:hand_equipped': {'value': True}, 'minecraft:can_destroy_in_creative': {'value': False}, 'minecraft:durability': {'max_durability': uses},
    'minecraft:repairable': {'repair_items': [{'items': ['ls:steel_ingot'], 'repair_amount': 'query.max_durability * 0.25'}]}}
HOLD = {'minecraft:use_modifiers': {'use_duration': 3600, 'movement_modifier': 1.0}, 'minecraft:use_animation': {'value': 'none'}}
ITEMS = dict(
    combat_knife=melee(5, 0, 800, 'ls:steel_ingot'), machete=melee(6, 0, 900, 'ls:steel_ingot', dig=LEAVES), katana=melee(9, .6, 1400, 'ls:chromoly_steel_ingot', reach=4.5),
    battle_axe=melee(12, 1.25, 1100, 'ls:steel_ingot', 'axe', dig=WOOD(7)), war_hammer=melee(11, 1.25, 1600, 'ls:tungsten_steel_ingot'), spiked_bat=melee(7, .7, 350, 'minecraft:iron_nugget'),
    chainsaw={**melee(8, .6, 1500, 'ls:steel_ingot', 'axe', dig=WOOD(14))}, throwing_knife={'minecraft:max_stack_size': 16, 'minecraft:hand_equipped': True},
    compound_bow={'minecraft:max_stack_size': 1, 'minecraft:hand_equipped': True, 'minecraft:durability': {'max_durability': 900}, 'minecraft:repairable': {'repair_items': [{'items': ['ls:duralumin_ingot'], 'repair_amount': 'query.max_durability * 0.25'}]},
        'minecraft:use_modifiers': {'use_duration': 3600, 'movement_modifier': .35}, 'minecraft:use_animation': {'value': 'bow'}},
    rocket_launcher=GUN(300), grenade_launcher=GUN(400), flamethrower={**GUN(1200), **HOLD}, detonator={'minecraft:max_stack_size': 1}, nuclear_missile={'minecraft:max_stack_size': 1},
    **{n: {'minecraft:max_stack_size': 16} for n in ('launcher_rocket', 'dynamite', 'hand_grenade', 'smoke_grenade', 'flashbang', 'fire_bottle', 'sticky_bomb')})
ROWS = dict(book_bag=1, big_book_bag=2, hiking_backpack=3, army_backpack=6)

STILL = {'minecraft:damage_sensor': {'triggers': [{'cause': 'all', 'deals_damage': 'no'}]}, 'minecraft:knockback_resistance': {'value': 1}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:fire_immune': {}, 'minecraft:breathable': {'breathes_water': True}}


def entity(n, comps, client, family='ls_bomb', props=None):
    d = {'identifier': 'ls:' + n, 'is_spawnable': False, 'is_summonable': True}
    if props: d['properties'] = props
    wr(BP + f'entities/arms/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': d, 'components': {'minecraft:type_family': {'family': ['inanimate', family]}, **comps}}})
    wr(RP + f'entity/arms/{n}.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': 'ls:' + n, **client}}})


def sprite(picture):
    return {'materials': {'default': 'snowball'}, 'textures': {'default': 'textures/items/arms/' + picture}, 'geometry': {'default': 'geometry.item_sprite'}, 'render_controllers': ['controller.render.item_sprite'], 'animations': {'flying': 'animation.actor.billboard'}, 'scripts': {'animate': ['flying']}}


def geometry(n, w, h, bones, wide=4):
    return {'description': {'identifier': 'geometry.ls.' + n, 'texture_width': w, 'texture_height': h, 'visible_bounds_width': wide, 'visible_bounds_height': wide, 'visible_bounds_offset': [0, 1, 0]}, 'bones': bones}


def says(rows, key):
    word = lambda c: '-' if c == ' ' else re.sub(r'^.*:', '', key[c]).replace('_ingot', '').replace('_', ' ')
    return '\n'.join(f"{('Top', 'Middle', 'Bottom')[i]}: {', '.join(word(c) for c in r)}" for i, r in enumerate(rows))


if __name__ == '__main__':
    every = {**art.WEAPONS, **art.BOMBS, **art.BAGS}
    models, anims = [], {}
    for n, p in every.items():
        im = p.image()
        if p.n == 64:
            wide = im.getbbox()
            q = im.crop(wide).resize(((wide[2] - wide[0]) * 5, (wide[3] - wide[1]) * 5), 0).rotate(45, Image.NEAREST, expand=True)
            q = q.crop(q.getbbox())
            z = Image.new('RGBA', (max(q.size),) * 2)
            z.paste(q, ((z.width - q.width) // 2, (z.height - q.height) // 2))
            z = z.resize((64, 64), Image.BOX)
            z.putalpha(z.getchannel('A').point(lambda v: 255 if v > 110 else 0))
            pic(z, 'textures/items/arms/' + n)
            pic(im, 'textures/entity/arms/' + n)
            u = .36 if n == 'rocket_launcher' else .3
            models.append(geometry(n, 64, 64, [{'name': 'gun', 'binding': 'q.item_slot_to_bone_name(c.item_slot)', 'cubes': cubes(im, GRIP[n], 2 if n != 'chainsaw' else 1.8, u)}]))
            wr(RP + f'attachables/arms/{n}.json', {'format_version': '1.10.0', 'minecraft:attachable': {'description': {'identifier': 'ls:' + n, 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/entity/arms/' + n}, 'geometry': {'default': 'geometry.ls.' + n},
                'animations': {'first': 'animation.ls.arms.first_' + n, 'third': 'animation.ls.arms.third'}, 'scripts': {'animate': [{'first': 'c.is_first_person'}, {'third': '!c.is_first_person'}]}, 'render_controllers': ['controller.render.default']}}})
            anims['animation.ls.arms.first_' + n] = {'loop': True, 'bones': {'gun': solve((-6.5, 24, 12) if n == 'rocket_launcher' else (-6.5, 20.5, 12) if n == 'chainsaw' else (-6.5, 22, 13))}}
        else: pic(im, 'textures/items/arms/' + n)
        items['ls_' + n] = {'textures': 'textures/items/arms/' + n}
    anims['animation.ls.arms.third'] = {'loop': True, 'bones': {'gun': {'position': [0, 22, -1], 'rotation': [90, 0, 0]}}}
    for n, c in ITEMS.items(): item(n, D.NAMES[n], c, 'equipment')
    # bags: the thing in the hand, one with something in it, and the one that stands on the ground
    for n, rows in ROWS.items():
        item(n, D.NAMES[n], {'minecraft:max_stack_size': 1})
        item(n + '_full', D.NAMES[n], {'minecraft:max_stack_size': 1})
        o = json.load(open(BP + f'items/arms/{n}_full.json', encoding='utf8'))
        o['minecraft:item']['description']['menu_category'] = {'category': 'none'}
        wr(BP + f'items/arms/{n}_full.json', o)
        im = art.BAGS[n].image()
        entity('bag_' + n, {'minecraft:health': {'value': 20, 'max': 20}, 'minecraft:inventory': {'container_type': 'container', 'inventory_size': rows * 9, 'can_be_siphoned_from': False}, 'minecraft:collision_box': {'width': .7, 'height': .8}, 'minecraft:physics': {}, 'minecraft:persistent': {}, 'minecraft:nameable': {'always_show': False, 'allow_name_tag_renaming': False}, **STILL},
            {'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/items/arms/' + n}, 'geometry': {'default': 'geometry.ls.bag_' + n}, 'render_controllers': ['controller.render.default']}, 'ls_bag')
        lang['entity.ls:bag_' + n + '.name'] = D.NAMES[n]
        cs = []
        for c in cubes(im, (16, im.getbbox()[3]), 7, .5):
            # Turned a quarter, so that its front looks at whoever put it down.
            (x, y, z), (w, h, d), uv = c['origin'], c['size'], c['uv']
            cs.append({'origin': [z, y, x], 'size': [d, h, w], 'uv': {'north': uv['west'], 'south': uv['east'], 'up': uv['up'], 'down': uv['down'], 'east': uv['south'], 'west': uv['north']}})
        models.append(geometry('bag_' + n, 32, 32, [{'name': 'bag', 'pivot': [0, 0, 0], 'cubes': cs}], 2))
    # what flies
    box, free = {'minecraft:collision_box': {'width': .25, 'height': .25}}, {'minecraft:conditional_bandwidth_optimization': {}}
    for n in ('hand_grenade', 'smoke_grenade', 'flashbang'): entity('thrown_' + n, {**box, 'minecraft:health': {'value': 1, 'max': 1}, 'minecraft:physics': {}, **STILL}, sprite(n))
    for n, picture, g in (('dynamite', 'dynamite', .05), ('fire_bottle', 'fire_bottle', .05), ('sticky_bomb', 'sticky_bomb', .05), ('throwing_knife', 'throwing_knife', .05), ('rocket', 'launcher_rocket', 0), ('shot_grenade', 'hand_grenade', .05)):
        entity(n if n.startswith('shot') else 'thrown_' + n, {**box, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:projectile': {'on_hit': {'stick_in_ground': {'shake_time': 0}}, 'power': 1.1, 'gravity': g, 'inertia': 1.0 if n == 'rocket' else .99, 'liquid_inertia': .6, 'uncertainty_base': 0, 'uncertainty_multiplier': 0, 'offset': [0, -.1, 0], 'anchor': 1}, **free}, sprite(picture))
    entity('stuck_bomb', {**box, 'minecraft:health': {'value': 1, 'max': 1}, 'minecraft:physics': {'has_gravity': False, 'has_collision': False}, **STILL}, sprite('sticky_bomb'))
    # the missile: 1.9 blocks long, its point to the north
    t = Image.new('RGBA', (32, 32))
    for i, c in enumerate((art.PAL['white'] if 'white' in art.PAL else ((90,) * 3, (150,) * 3, (205,) * 3, (235,) * 3, (250,) * 3), art.PAL['red'], art.PAL['steel'], art.PAL['gold'])):
        for y in range(8):
            for x in range(32): t.putpixel((x, i * 8 + y), tuple(c[4 if y == 1 else 3 if y < 3 else 2 if y < 6 else 1]) + (255,))
    pic(t, 'textures/entity/arms/missile')
    def part(o, s, row): f = {'uv': [0, row * 8], 'uv_size': [16, 8]}; return {'origin': o, 'size': s, 'uv': {k: f for k in ('north', 'south', 'east', 'west', 'up', 'down')}}
    models.append(geometry('missile', 32, 32, [{'name': 'body', 'pivot': [0, 0, 0], 'cubes': [part([-3, -3, -10], [6, 6, 22], 0), part([-2, -2, -14], [4, 4, 4], 1), part([-1, -1, -17], [2, 2, 3], 1), part([-3.2, -3.2, -7], [6.4, 6.4, 2], 3), part([-2.5, -2.5, 12], [5, 5, 3], 2), part([-7, -.5, 8], [14, 1, 7], 1), part([-.5, -7, 8], [1, 14, 7], 1)]}], 6))
    anims['animation.ls.arms.missile'] = {'loop': True, 'bones': {'body': {'rotation': ["q.property('ls:pitch')", 0, 0], 'scale': 1.6}}}
    entity('missile', {'minecraft:collision_box': {'width': 1, 'height': 1}, 'minecraft:health': {'value': 1, 'max': 1}, 'minecraft:physics': {'has_gravity': False, 'has_collision': False}, **STILL},
        {'materials': {'default': 'entity_alphatest'}, 'textures': {'default': 'textures/entity/arms/missile'}, 'geometry': {'default': 'geometry.ls.missile'}, 'render_controllers': ['controller.render.default'], 'animations': {'fly': 'animation.ls.arms.missile'}, 'scripts': {'animate': ['fly']}}, props={'ls:pitch': {'type': 'float', 'range': [-90.0, 90.0], 'default': 0.0, 'client_sync': True}})
    # blocks
    pic(Image.open(ROOT + '/java/src/main/resources/assets/living_seasons/textures/block/x_putty.png'), 'textures/blocks/arms/x_putty')
    terrain['ls_x_putty'] = {'textures': 'textures/blocks/arms/x_putty'}
    shapes = []
    for n, bs in D.SHAPES.items():
        cs = []
        for a, b, tex in bs:
            w, h, d = (round(b[i] - a[i], 3) for i in range(3))
            fit = lambda v, l: [round(min(max(0, v), max(0, 16 - l)), 3), min(16, l)]
            u, v, z = fit(a[0], w), fit(16 - b[1], h), fit(a[2], d)
            f = lambda p, q: {'uv': [p[0], q[0]], 'uv_size': [p[1], q[1]], 'material_instance': tex}
            cs.append({'origin': [round(8 - b[0], 3), a[1], round(a[2] - 8, 3)], 'size': [w, h, d], 'uv': {'north': f(u, v), 'south': f(u, v), 'west': f(z, v), 'east': f(z, v), 'up': f(u, z), 'down': f(u, z)}})
        shapes.append(geometry(n, 16, 16, [{'name': 'box', 'pivot': [0, 0, 0], 'cubes': cs}]))
    wr(RP + 'models/blocks/ls_arms.geo.json', json.dumps({'format_version': '1.21.0', 'minecraft:geometry': shapes}, separators=(',', ':')))
    wr(RP + 'models/entity/ls_arms.geo.json', json.dumps({'format_version': '1.16.0', 'minecraft:geometry': models}, separators=(',', ':')))
    wr(RP + 'animations/ls_arms.json', {'format_version': '1.8.0', 'animations': anims})
    nuke = json.load(open(BP + 'blocks/lab/nuke.json', encoding='utf8'))
    def skins(*shape): tex = sorted({t for s in shape for *_, t in D.SHAPES[s]}); return {'*': {'texture': 'ls_' + tex[0], 'render_method': 'opaque'}, **{t: {'texture': 'ls_' + t, 'render_method': 'opaque'} for t in tex}}
    for n in ('mini_nuke', 'neutron_bomb', 'giant_nuke'):
        o = json.loads(json.dumps(nuke))
        b = o['minecraft:block']
        b['description']['identifier'] = 'ls:' + n
        b['components'].update({'minecraft:geometry': 'geometry.ls.' + n, 'minecraft:material_instances': skins(n), 'minecraft:display_name': f'tile.ls:{n}.name'})
        wr(BP + f'blocks/arms/{n}.json', o)
    def block(n, comps, states=None, perms=None):
        d = {'identifier': 'ls:' + n, 'menu_category': {'category': 'items'}}
        if states: d['states'] = states
        wr(BP + f'blocks/arms/{n}.json', {'format_version': '1.21.120', 'minecraft:block': {'description': d, 'components': {'minecraft:display_name': f'tile.ls:{n}.name', 'minecraft:light_dampening': 0, 'minecraft:destructible_by_mining': {'seconds_to_destroy': 1}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 0.5}, **comps}, **({'permutations': perms} if perms else {})}})
    low = lambda h: {'minecraft:selection_box': {'origin': [-7, 0, -7], 'size': [14, h, 14]}, 'minecraft:collision_box': False, 'minecraft:placement_filter': {'conditions': [{'allowed_faces': ['up']}]}}
    every_ = lambda t: {'minecraft:tick': {'interval_range': [t, t], 'looping': True}}
    block('land_mine', {'minecraft:geometry': 'geometry.ls.land_mine', 'minecraft:material_instances': skins('land_mine'), 'minecraft:map_color': '#54603a', **low(3), **every_(5), 'ls:land_mine': {}}, {'ls:wait': list(range(9))})
    block('remote_bomb', {'minecraft:geometry': 'geometry.ls.remote_bomb', 'minecraft:material_instances': skins('remote_bomb'), 'minecraft:map_color': '#c4a878', 'minecraft:selection_box': {'origin': [-6, 0, -4], 'size': [12, 7, 8]}, 'minecraft:collision_box': {'origin': [-6, 0, -4], 'size': [12, 7, 8]}})
    for n, v in D.BLOCK_NAMES.items(): lang[f'tile.ls:{n}.name'] = v
    # recipes
    for n, (rows, key, k, where) in D.SHAPED.items():
        first = next((ident(v) for v in key.values() if v[0] != '#' and v not in (D.L, D.G)), 'minecraft:leather')
        wr(BP + f'recipes/arms/{n}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': 'ls:' + n}, 'tags': ['gunsmith_table' if where == 'gunsmith' else 'crafting_table'], 'unlock': [{'item': first}], 'pattern': trim(rows), 'key': {c: what(v) for c, v in key.items()}, 'result': {'item': 'ls:' + n, 'count': k}}})
    for n, (parts, k) in D.SHAPELESS.items():
        wr(BP + f'recipes/arms/{n}.json', {'format_version': '1.21.0', 'minecraft:recipe_shapeless': {'description': {'identifier': 'ls:' + n}, 'tags': ['crafting_table'], 'unlock': [{'item': ident(parts[0])}], 'ingredients': [what(v) for v in parts], 'result': {'item': 'ls:' + n, 'count': k}}})
    merge('textures/item_texture.json', 'texture_data', items)
    merge('textures/terrain_texture.json', 'texture_data', terrain)
    merge('blocks.json', None, {**{'ls:' + n: {'sound': 'iron' if 'wire' not in n else 'chain'} for n in D.BLOCK_NAMES}, 'ls:remote_bomb': {'sound': 'cloth'}})
    for p in (RP + 'texts/en_US.lang',):
        if not os.path.exists(p): continue
        s = open(p, encoding='utf8', newline='').read()
        nl = '\r\n' if '\r\n' in s else '\n'
        have = [l for l in s.splitlines() if l.split('=')[0] not in lang]
        open(p, 'w', encoding='utf8', newline='').write(nl.join(have + [f'{k}={v}' for k, v in lang.items()]) + nl)
    # the book
    OTHER = dict(battle_axe='Slow, and hits hard', smoke_grenade='Mobs in the smoke or after somebody in it stop where they are', nuclear_missile='Look at a place at least 52 blocks away and use it',
        **{n: f'{r * 9} slots. Use it to set it down, use it again to open it, hit it to take it along. Empty it before you make a bigger one of it' for n, r in ROWS.items()})
    BIG = ['mini_nuke', 'neutron_bomb', 'giant_nuke', 'nuclear_missile']
    CH = [('Weapons', 'katana', [n for n in D.NAMES if n in art.WEAPONS] + ['launcher_rocket']), ('Bombs and traps', 'dynamite', ['dynamite', 'hand_grenade', 'smoke_grenade', 'flashbang', 'fire_bottle', 'sticky_bomb', 'land_mine', 'remote_bomb', 'detonator', *BIG]), ('Bags', 'book_bag', list(ROWS))]
    out = []
    for title, icon, names in CH:
        pages = []
        for n in names:
            name = {**D.NAMES, **D.BLOCK_NAMES}[n]
            if n in D.SHAPED: rows, key, k, where = D.SHAPED[n]; text = f"At the {'Gunsmith Table' if where == 'gunsmith' else 'crafting table'}:\n\n{says(rows, key)}"
            else: parts, k = D.SHAPELESS[n]; text = 'At the crafting table, in any order:\n\n' + ', '.join(re.sub(r'^.*:', '', v).replace('_', ' ') for v in parts)
            pages.append([name, 'textures/items/arms/' + (n if n in every else 'dynamite'), f"{OTHER.get(n, D.TIPS[n])}.\n\n{text}\n\nMakes {k}.\n"])
        out.append([title, 'textures/items/arms/' + icon, pages])
    wr(BP + 'scripts/arms/table.js', '/** Pages of the Gun Handbook about everything that is not a gun. Made by a script, like the pictures. */\nexport const CHAPTERS = [\n' + '\n'.join('  ' + json.dumps(c, ensure_ascii=False) + ',' for c in out) + '\n];')
    print('Bedrock:', len(models), 'models,', max(len(b['cubes']) for g in models for b in g['bones']), 'boxes at most')
