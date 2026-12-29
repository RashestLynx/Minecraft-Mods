"""Fruit that hangs in every tree, banana trees, more berry bushes and more vegetables, for both editions.
Run: python tools/gen_garden.py     (needs Pillow; run it after all the gen_flint... ones)
A new vegetable is made after the turnip, a bush after the blueberry and a fruit after the peach, so each shows up wherever those do."""
import json, re
import gen_ferals as T
from gen_ferals import DATA, BP, RP, write, merge, B, K
from garden_art import *
from gen_beasts import ROOT

FA, FD, P = ROOT/'java/src/main/resources/assets/flintfall', DATA/'flintfall', 'flintfall:'
VEG = {'tomato': 'Tomato', 'corn': 'Corn', 'cucumber': 'Cucumber', 'bell_pepper': 'Bell Pepper', 'eggplant': 'Eggplant', 'lettuce': 'Lettuce'}
BUSH = {'strawberries': 'Strawberry', 'raspberries': 'Raspberry', 'blackberries': 'Blackberry', 'gooseberries': 'Gooseberry'}
FRUIT = {'orange': ('Orange', 'Hangs in acacia trees.'), 'mango': ('Mango', 'Hangs in jungle trees.'), 'lime': ('Lime', 'Hangs in mangrove trees.'), 'banana': ('Banana', 'Banana trees grow wild in jungles. Break the top of one for a shoot to plant.')}
NUTS = {'pine_nuts': ('Pine Nuts', 'In the cones that hang in spruce trees.')}
FOUND = {'pear': 'Pear trees and birches bear them.', 'cherry': 'Cherry trees bear them.', 'plum': 'Plum trees and dark oaks bear them.', 'peach': 'Peach trees and azaleas bear them.', 'fig': 'Fig trees and pale oaks bear them.'}

# ---------------------------------------------------------------- made after something that was there
class After:
    """Puts something new wherever the old thing is: in lists right behind it, in dictionaries under its own name."""
    def __init__(self, old, words, new):
        self.old, self.words, self.new = re.compile(old), words, new   # words: how the old name is written, for each of the new ones too
    def named(self, s, i):
        for a, b in zip(self.words, self.new[i]): s = s.replace(a, b)
        return s
    def into(self, v):
        n = range(len(self.new))
        if isinstance(v, list):
            out = []
            for x in v:
                out.append(self.into(x))
                if isinstance(x, str) and self.old.search(x): out += [q for i in n if (q := self.named(x, i)) not in v]
            return out
        if isinstance(v, dict):
            out = {}
            for k, x in v.items():
                out[k] = self.into(x)
                if self.old.search(k):
                    for i in n:
                        if self.named(k, i) not in v: out[self.named(k, i)] = json.loads(self.named(json.dumps(x, ensure_ascii=False), i))
            return out
        return v
def text(p): return p.read_text(encoding='utf-8')
def same(p, make):
    """Rewrites a JSON file the way it was laid out."""
    s = text(p); d = json.loads(s); new = make(d)
    if new != d: p.write_text(json.dumps(new, indent='\t' if '\n\t' in s else 2, ensure_ascii=False) + '\n', encoding='utf-8', newline='\n')
SHARED = [FA/'lang/en_us.json', *(FD/'tags/item').rglob('*.json'), DATA/'minecraft/tags/block/crops.json', DATA/'minecraft/tags/block/maintains_farmland.json', FD/'advancement/guide/farm.json', FD/'advancement/guide/orchard.json',
    RP/'textures/terrain_texture.json', RP/'textures/item_texture.json', RP/'blocks.json', ROOT/'tools/flintfall.json']
FILES = [FA/'blockstates', FA/'items', FA/'models/block', FA/'models/item', FD/'loot_table/blocks', BP/'blocks/flint', BP/'items/flint', BP/'loot_tables/flint']
def spread(a, whole, recipes=True):
    for p in SHARED:
        if p.name == 'flintfall.json': d = json.loads(text(p)); n = a.into(d); p.write_text(json.dumps(n), encoding='utf-8') if n != d else None
        else: same(p, a.into)
    for folder in FILES:
        for p in list(folder.glob('*.json')):
            if not a.old.search(p.stem) or whole and p.stem != a.words[0]: continue
            for i in range(len(a.new)): p.with_name(a.named(p.name, i)).write_text(a.named(text(p), i), encoding='utf-8', newline='\n')
    if recipes:
        for p in list((BP/'recipes/flint').glob('*.json')):
            s = text(p)
            if f'"{P}{a.words[0]}"' not in s or p.stem.endswith('_seeds'): continue
            for i, new in enumerate(a.new):
                q = a.named(s, i).replace(f'"{P}{p.stem}"', f'"{P}{p.stem}_{new[0]}"', 1); p.with_name(f'{p.stem}_{new[0]}.json').write_text(q, encoding='utf-8', newline='\n')
    for name in ('words', 'pages'):
        p = BP/f'scripts/flint/{name}.js'; out = []
        for line in text(p).split('\n'):
            m = re.match(r'(export const \w+ = )(.*?)(;?)$', line)
            if m and a.old.search(line) and (recipes or not m[1].startswith(('export const COOK', 'export const CRAFT'))):
                d = json.loads(m[2]); n = a.into(d)
                if n != d: line = m[1] + json.dumps(n, ensure_ascii=False, **({} if ', ' in m[2][:80] else {'separators': (',', ':')})) + m[3]
            out.append(line)
        p.write_text('\n'.join(out), encoding='utf-8', newline='\n')
    lang = RP/'texts/en_US.lang'; lines = lang.read_bytes().decode('utf-8').split('\r\n'); have, out = {l.split('=')[0] for l in lines}, []
    for l in lines:
        out.append(l)
        if a.old.search(l.split('=')[0]): out += [q for i in range(len(a.new)) if (q := a.named(l, i)).split('=')[0] not in have]
    lang.write_bytes('\r\n'.join(out).encode('utf-8'))
def found(words):
    """What the handbook says about where to get them."""
    same(FA/'lang/en_us.json', lambda d: {**d, **{f'handbook.flintfall.found.{k}': v for k, v in words.items()}})
    p = BP/'scripts/flint/pages.js'; s = text(p); m = re.search(r'(export const FOUND = )(.*?)(;\n)', s); d = json.loads(m[2]); d.update({P + k: v for k, v in words.items()})
    p.write_text(s[:m.start()] + m[1] + json.dumps(d, ensure_ascii=False, separators=(',', ':')) + m[3] + s[m.end():], encoding='utf-8', newline='\n')
def both(img, kind, n):
    img.save(FA/f'textures/{kind}/{n}.png'); img.save(RP/f'textures/{kind}s/flint/{n}.png')
def clones():
    spread(After(r'(?<![a-z])turnip', ('turnip', 'Turnip'), [(k, v) for k, v in VEG.items()]), False)
    spread(After(r'(?<![a-z])blueberries', ('blueberries', 'Blueberries', 'Blueberry', 'blueberry'), [(k, k.capitalize(), v, v.lower()) for k, v in BUSH.items()]), False)
    spread(After(r'(?<![a-z])peach(?![a-z_])', ('peach', 'Peach'), [(k, v[0]) for k, v in FRUIT.items()]), True)
    spread(After(r'(?<![a-z])roasted_peanuts(?![a-z_])', ('roasted_peanuts', 'Roasted Peanuts'), [(k, v[0]) for k, v in NUTS.items()]), True, False)
    found({**FOUND, **{k: v[1] for k, v in {**FRUIT, **NUTS}.items()}})
    for n, make in ICONS.items(): both(make(), 'item', n)
    for n in VEG:
        for i in range(4): both(crop(n, i), 'block', f'{n}_{i}')
    for n, ramp in (('raspberries', PINK), ('blackberries', INK), ('gooseberries', GOOSE)):
        for i in range(4): both(recolour(Image.open(FA/f'textures/block/blueberries_bush_{i}.png'), ramp), 'block', f'{n}_bush_{i}')
    for i in range(4): both(strawberry(i), 'block', f'strawberries_bush_{i}')

# ---------------------------------------------------------------- hanging in the trees
G, W, Y, FL, ST, LF, RIB = 'fruit_green', 'fruit_petal', 'fruit_pollen', 'banana_flower', 'banana_stem', 'banana_leaf', 'banana_rib'
SKIN = {'apple': RED, 'pear': GOOSE, 'plum': EGG, 'cherry': RED, 'peach': ('#b05a30', '#d47a48', '#f2a06a', '#fbbd8c', '#ffe0c0'), 'mango': MANGO, 'orange': ORANGE, 'lime': LIME, 'fig': ('#2c1a2e', '#46294a', '#5f3c60', '#7c5480', '#a884a8'), 'pine_nuts': CONE, 'banana': YELLOW}
NAMED = {'apple': 'Apple', 'pear': 'Pear', 'plum': 'Plum', 'cherry': 'Cherries', 'peach': 'Peach', 'mango': 'Mango', 'orange': 'Orange', 'lime': 'Lime', 'fig': 'Fig', 'pine_nuts': 'Pine Cone', 'banana': 'Bananas'}
STALK = [(7.5, 12, 7.5, 8.5, 16, 8.5, B)]
BLOOM = [(7.5, 14, 7.5, 8.5, 16, 8.5, B), (6, 12, 6.5, 10, 14, 9.5, W), (6.5, 12, 6, 9.5, 14, 10, W), (7, 11.5, 7, 9, 12, 9, Y)]
def bunch(x, tiers, small):
    a, out = (1 if small else 0), [(7.25, 3, 7.25, 8.75, 21, 8.75, ST)]
    for y in tiers: out += [(4.5 + a, y + a, 5 + k, 6 + a, y + 4, 6.6 + k, x) for k in (0, 2.2, 4.4)] + [(10 - a, y + a, 5 + k, 11.5 - a, y + 4, 6.6 + k, x) for k in (0, 2.2, 4.4)] + [(6.4, y + a, 4.2 + a, 9.6, y + 4, 5.6 + a, x), (6.4, y + a, 10.4 - a, 9.6, y + 4, 11.8 - a, x)]
    return out
def shapes(n):
    """Its blossom, green and ripe."""
    x = f'fruit_{n}'
    if n == 'banana': return [(7.25, 9, 7.25, 8.75, 21, 8.75, ST), (6, 4, 6, 10, 10, 10, FL)], bunch(G, (13, 8), True) + [(6.8, .5, 6.8, 9.2, 4, 9.2, FL)], bunch(x, (14, 9.5, 5), False) + [(7, .5, 7, 9, 3.5, 9, FL)]
    if n == 'cherry': return BLOOM, [(6, 10, 7.7, 6.6, 16, 8.3, K), (9.4, 11, 7.7, 10, 16, 8.3, K), (5.3, 8, 7, 7.3, 10, 9, G), (8.7, 9, 7, 10.7, 11, 9, G)], [(5.7, 10, 7.7, 6.3, 16, 8.3, K), (9.7, 11, 7.7, 10.3, 16, 8.3, K), (4.5, 7, 6.5, 7.5, 10, 9.5, x), (8.5, 8, 6.5, 11.5, 11, 9.5, x)]
    if n == 'pine_nuts': return [(7, 13, 7, 9, 16, 9, Y)], STALK + [(6.5, 9, 6.5, 9.5, 14, 9.5, G)], STALK + [(6, 10, 6, 10, 14, 10, x), (5.5, 11, 5.5, 10.5, 13, 10.5, x), (6.7, 7.5, 6.7, 9.3, 10, 9.3, x)]
    if n in ('pear', 'fig'): return BLOOM, STALK + [(6.5, 9, 6.5, 9.5, 12, 9.5, G)], [(7.5, 13, 7.5, 8.5, 16, 8.5, B), (5.5, 7, 5.5, 10.5, 11, 10.5, x), (6.5, 11, 6.5, 9.5, 13.5, 9.5, x)]
    low = 8 if n not in ('lime', 'plum') else 9
    return BLOOM, STALK + [(6.5, 10, 6.5, 9.5, 13, 9.5, G)], STALK + [(5.5, low, 5.5, 10.5, 13, 10.5, x)]
def arm(y, z): return [(5, y, z, 11, y + 1, z + 5, LF), (7.5, y + .6, z, 8.5, y + 1.4, z + 5, RIB)]
FROND = [(4, 9, 10, 12, 10, 16, LF), (7.4, 9.6, 10, 8.6, 10.6, 16, RIB), (3, 8, 4, 13, 9, 10, LF), (7.4, 8.6, 4, 8.6, 9.6, 10, RIB), (3, 6, -1, 13, 7, 4, LF), (7.4, 6.6, -1, 8.6, 7.6, 4, RIB), (3, 7, 3.4, 13, 8, 4.4, LF), (4, 3, -5, 12, 4, -1, LF), (4, 4, -1.6, 12, 6, -.8, LF), (7.4, 3.6, -5, 8.6, 4.6, -1, RIB), (5.5, 0, -8, 10.5, 1, -5, LF), (5.5, 1, -5.6, 10.5, 3, -4.8, LF)]
CROWN = [(4.5, 0, 4.5, 11.5, 7, 11.5, ST), (4, 7, 4, 12, 9.5, 12, LF), (6.5, 9, 6.5, 9.5, 15, 9.5, LF), (7.4, 9, 6, 8.6, 13, 10, RIB), (2, 9, 2, 6, 10, 6, LF), (10, 9, 2, 14, 10, 6, LF), (2, 9, 10, 6, 10, 14, LF), (10, 9, 10, 14, 10, 14, LF)]
STEM = [(4.5, 0, 4.5, 11.5, 16, 11.5, ST), (4.2, 0, 4.2, 11.8, 1.5, 11.8, RIB)]

def tex():
    skin = lambda x, y, r: 3 if (x + y) % 9 == 0 else r.choice((1, 2, 2, 2, 3))
    for n, ramp in SKIN.items(): T.dots(f'fruit_{n}', [rgb(c) for c in ramp], skin if n != 'pine_nuts' else lambda x, y, r: (1, 2, 3)[(x + 2*(y % 2)) % 3])
    T.dots(G, [rgb(c) for c in LIME], lambda x, y, r: r.choice((1, 2, 2, 3))); T.dots(W, [rgb(c) for c in ('#fffaf4', '#f8dfe6', '#ffeef2')], lambda x, y, r: r.randint(0, 2)); T.dots(Y, [rgb(c) for c in ('#ffe36b', '#e0a52a')], lambda x, y, r: r.randint(0, 1))
    T.dots(FL, [rgb(c) for c in ('#6e1f3f', '#8a2b52', '#a63c66')], lambda x, y, r: (y//2 + r.randint(0, 1)) % 3); T.dots(ST, [rgb(c) for c in ('#8a9a4a', '#7a8a40', '#98a856', '#6a7436')], lambda x, y, r: 3 if x % 5 == 0 and r.random() < .5 else r.choice((0, 0, 1, 2)))
    T.dots(LF, [rgb(c) for c in LEAF], lambda x, y, r: (2, 3, 2, 1)[(y//1 + r.randint(0, 1)) % 4]); T.dots(RIB, [rgb(c) for c in ('#a9c25a', '#95ae4a')], lambda x, y, r: r.randint(0, 1))
    both(shoot(), 'block', 'banana_shoot_0'); both(shoot(), 'item', 'banana_shoot')

def java():
    m = lambda n: {'model': f'living_seasons:block/{n}'}
    drop = lambda item, a=None, b=None, when=None: {'rolls': 1, **({'conditions': [when]} if when else {}), 'entries': [{'type': 'minecraft:item', 'name': item, **({'functions': [{'function': 'minecraft:set_count', 'count': {'type': 'minecraft:uniform', 'min': a, 'max': b}}]} if a is not None else {})}]}
    loot = lambda n, *pools: write(FD/f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': list(pools)})
    for n in SKIN:
        for i, boxes in enumerate(shapes(n)): T.model(f'hanging_{n}_{i}', boxes)
        write(FA/f'blockstates/hanging_{n}.json', {'variants': {f'age={i}': m(f'hanging_{n}_{i}') for i in range(3)}})
        loot(f'hanging_{n}', drop('minecraft:apple' if n == 'apple' else P + n, 1, 2, {'condition': 'minecraft:block_state_property', 'block': f'{P}hanging_{n}', 'properties': {'age': '2'}}))
    for n, boxes in (('stem', STEM), ('crown', CROWN), ('frond', FROND)): T.model(f'banana_{n}_block', boxes)
    write(FA/'blockstates/banana_stem.json', {'variants': {'': m('banana_stem_block')}}); write(FA/'blockstates/banana_crown.json', {'variants': {'': m('banana_crown_block')}})
    write(FA/'blockstates/banana_frond.json', {'variants': {f'facing={d}': {**m('banana_frond_block'), **({'y': r} if r else {})} for d, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    write(FA/'blockstates/banana_shoot.json', {'variants': {f'age={i}': {'model': f'{P}block/banana_shoot_{i}'} for i in range(2)}})
    write(FA/'models/block/banana_shoot_0.json', {'parent': 'minecraft:block/cross', 'textures': {'cross': P + 'block/banana_shoot_0'}})
    big = lambda a, b, y: {'from': [-8 if a else 8, 0, 8 if a else -8], 'to': [24 if a else 8, 32, 8 if a else 24], 'rotation': {'origin': [8, 8, 8], 'axis': 'y', 'angle': 45, 'rescale': False}, 'shade': False, 'faces': {s: {'uv': [0, 0, 16, 16], 'texture': '#cross'} for s in b}}
    write(FA/'models/block/banana_shoot_1.json', {'ambientocclusion': False, 'textures': {'cross': P + 'block/banana_shoot_0', 'particle': P + 'block/banana_shoot_0'}, 'elements': [big(1, ('north', 'south'), 0), big(0, ('west', 'east'), 0)]})
    write(FA/'models/item/banana_shoot.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': P + 'item/banana_shoot'}}); write(FA/'items/banana_shoot.json', {'model': {'type': 'minecraft:model', 'model': P + 'item/banana_shoot'}})
    loot('banana_stem', drop('living_seasons:plant_fiber')); loot('banana_crown', drop(P + 'banana_shoot', 1, 2)); loot('banana_frond', drop('living_seasons:plant_fiber', 0, 1)); loot('banana_shoot', drop(P + 'banana_shoot'))
    merge(DATA/'minecraft/tags/block/mineable/axe.json', lambda d: d['values'].extend(v for v in (P + 'banana_stem', P + 'banana_crown') if v not in d['values']))
    same(FA/'lang/en_us.json', lambda d: {**d, **{f'block.flintfall.hanging_{n}': t for n, t in NAMED.items()}, 'block.flintfall.banana_stem': 'Banana Stem', 'block.flintfall.banana_crown': 'Banana Tree', 'block.flintfall.banana_frond': 'Banana Leaf', 'block.flintfall.banana_shoot': 'Banana Shoot', 'handbook.flintfall.found.banana_shoot': 'Break the top of a banana tree. Plant it and it grows into another.'})

def bedrock():
    every = (B, K, G, W, Y, FL, ST, LF, RIB, *(f'fruit_{n}' for n in SKIN)); stuff = lambda *t: {'*': {'texture': f'ls_{t[0]}', 'render_method': 'alpha_test'}, **{q: {'texture': f'ls_{q}', 'render_method': 'alpha_test'} for q in t}}
    box = lambda x, y, z, w, h, d: {'origin': [x, y, z], 'size': [w, h, d]}
    leaves = [f'minecraft:{w}' for w in ('oak_leaves', 'birch_leaves', 'spruce_leaves', 'jungle_leaves', 'acacia_leaves', 'dark_oak_leaves', 'mangrove_leaves', 'cherry_leaves', 'pale_oak_leaves', 'azalea_leaves', 'azalea_leaves_flowered', 'orange_poplar_leaves', 'red_poplar_leaves', 'yellow_poplar_leaves')] + ['ls:leaves']
    def on(faces, what): return {'conditions': [{'allowed_faces': faces, 'block_filter': what}]}
    def loot(n, item, a=1, b=1): write(BP/f'loot_tables/flint/{n}.json', {'pools': [{'rolls': 1, 'entries': [{'type': 'item', 'name': item, 'weight': 1, 'functions': [{'function': 'set_count', 'count': {'min': a, 'max': b}}]}]}]} if item else {'pools': []})
    def block(n, geometry, mats, comps, states=None, perms=(), group='none'):
        write(BP/f'blocks/flint/{n}.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': P + n, 'menu_category': {'category': group}, **({'states': states} if states else {})},
            'components': {'minecraft:display_name': f'tile.{P}{n}.name', 'minecraft:geometry': geometry, 'minecraft:material_instances': mats, 'minecraft:light_dampening': 0, 'minecraft:destructible_by_explosion': {'explosion_resistance': .2}, **comps}, 'permutations': list(perms)}})
    age = lambda i: f"q.block_state('flintfall:age') == {i}"
    loot('nothing', None)
    for n in SKIN:
        a = shapes(n); T.geo(f'hanging_{n}', {'bloom': a[0], 'green': a[1], 'ripe': a[2]}); used = tuple(dict.fromkeys(b[6] for s in a for b in s)); fruit = 'minecraft:apple' if n == 'apple' else P + n; loot(f'hanging_{n}', fruit, 1, 2)
        block(f'hanging_{n}', {'identifier': f'geometry.ls.hanging_{n}', 'bone_visibility': {k: age(i) for i, k in enumerate(('bloom', 'green', 'ripe'))}}, stuff(*used), {'minecraft:collision_box': False, 'minecraft:selection_box': box(-4, 4, -4, 8, 12, 8), 'minecraft:destructible_by_mining': {'seconds_to_destroy': .1},
            'minecraft:loot': 'loot_tables/flint/nothing.json', 'minecraft:placement_filter': on(['down'], [P + 'banana_frond'] if n == 'banana' else leaves), 'minecraft:flammable': {'catch_chance_modifier': 5, 'destroy_chance_modifier': 20}, 'flintfall:hanging': {}}, {'flintfall:age': [0, 1, 2]}, [{'condition': age(2), 'components': {'minecraft:loot': f'loot_tables/flint/hanging_{n}.json'}}])
    soil = [{'tags': "q.any_tag('dirt','grass')"}, 'minecraft:grass_block', 'minecraft:dirt', 'minecraft:podzol', 'minecraft:coarse_dirt', 'minecraft:mud', 'ls:dry_grass', 'ls:frozen_ground']
    T.geo('banana_stem', {'stem': STEM}); T.geo('banana_crown', {'crown': CROWN}); T.geo('banana_frond', {'frond': FROND})
    loot('banana_stem', 'ls:plant_fiber'); loot('banana_crown', P + 'banana_shoot', 1, 2); loot('banana_frond', 'ls:plant_fiber', 0, 1); loot('banana_shoot', P + 'banana_shoot')
    block('banana_stem', 'geometry.ls.banana_stem', stuff(ST, RIB), {'minecraft:collision_box': box(-3.5, 0, -3.5, 7, 16, 7), 'minecraft:selection_box': box(-3.5, 0, -3.5, 7, 16, 7), 'minecraft:destructible_by_mining': {'seconds_to_destroy': .8}, 'minecraft:loot': 'loot_tables/flint/banana_stem.json', 'minecraft:placement_filter': on(['up'], [P + 'banana_stem', *soil]), 'tag:wood': {}})
    block('banana_crown', 'geometry.ls.banana_crown', stuff(LF, ST, RIB), {'minecraft:collision_box': box(-3.5, 0, -3.5, 7, 10, 7), 'minecraft:selection_box': box(-4, 0, -4, 8, 14, 8), 'minecraft:destructible_by_mining': {'seconds_to_destroy': .5}, 'minecraft:loot': 'loot_tables/flint/banana_crown.json', 'minecraft:placement_filter': on(['up'], [P + 'banana_stem']), 'tag:wood': {}})
    block('banana_frond', 'geometry.ls.banana_frond', stuff(LF, RIB), {'minecraft:collision_box': False, 'minecraft:selection_box': box(-6, 6, -8, 12, 5, 16), 'minecraft:destructible_by_mining': {'seconds_to_destroy': .2}, 'minecraft:loot': 'loot_tables/flint/banana_frond.json', 'minecraft:placement_filter': on(['side'], [P + 'banana_crown'])},
        {'flintfall:way': [0, 1, 2, 3]}, [{'condition': f"q.block_state('flintfall:way') == {i}", 'components': {'minecraft:transformation': {'rotation': [0, r, 0]}}} for i, r in ((1, -90), (2, 180), (3, 90))])
    cross = lambda s: 'minecraft:geometry.cross'
    q = {'texture': 'ffb_banana_shoot_0', 'render_method': 'alpha_test'}
    write(RP/'models/blocks/ls_banana_young.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.banana_young', 'texture_width': 16, 'texture_height': 16, 'visible_bounds_width': 3, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, 1, 0]},
        'bones': [{'name': 'young', 'pivot': [0, 0, 0], 'cubes': [{'origin': [-12, 0, 0], 'size': [24, 24, 0], 'pivot': [0, 0, 0], 'rotation': [0, r, 0], 'uv': {s: {'uv': [0, 0], 'uv_size': [16, 16]} for s in ('north', 'south')}} for r in (45, -45)]}]}]})
    block('banana_shoot', cross(0), {'*': q}, {'minecraft:collision_box': False, 'minecraft:selection_box': box(-5, 0, -5, 10, 14, 10), 'minecraft:destructible_by_mining': {'seconds_to_destroy': 0}, 'minecraft:loot': 'loot_tables/flint/banana_shoot.json', 'minecraft:placement_filter': on(['up'], soil), 'flintfall:shoot': {}},
        {'flintfall:age': [0, 1]}, [{'condition': age(1), 'components': {'minecraft:geometry': 'geometry.ls.banana_young'}}])
    write(BP/'items/flint/banana_shoot.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': P + 'banana_shoot', 'menu_category': {'category': 'nature'}}, 'components': {'minecraft:icon': 'ff_banana_shoot', 'minecraft:display_name': {'value': f'item.{P}banana_shoot'}, 'minecraft:max_stack_size': 64, 'minecraft:block_placer': {'block': P + 'banana_shoot', 'replace_block_item': True}}}})
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({'ff_banana_shoot': {'textures': 'textures/items/flint/banana_shoot'}}))
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({**{f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in every}, 'ffb_banana_shoot_0': {'textures': 'textures/blocks/flint/banana_shoot_0'},
        **{f'ffb_{n}_{i}': {'textures': f'textures/blocks/flint/{n}_{i}'} for n in VEG for i in range(4)}}))
    merge(RP/'blocks.json', lambda d: d.update({**{f'{P}hanging_{n}': {'sound': 'grass'} for n in SKIN}, P + 'banana_stem': {'sound': 'wood'}, P + 'banana_crown': {'sound': 'grass'}, P + 'banana_frond': {'sound': 'grass'}, P + 'banana_shoot': {'sound': 'grass'}}))
    words = {**{f'tile.{P}hanging_{n}.name': t for n, t in NAMED.items()}, f'tile.{P}banana_stem.name': 'Banana Stem', f'tile.{P}banana_crown.name': 'Banana Tree', f'tile.{P}banana_frond.name': 'Banana Leaf', f'tile.{P}banana_shoot.name': 'Banana Shoot', f'item.{P}banana_shoot': 'Banana Shoot'}
    p = BP/'scripts/flint/pages.js'; s = text(p)
    if f'"{P}banana_shoot"' not in s: p.write_text(s.replace(f'"{P}banana",', f'"{P}banana","{P}banana_shoot",', 1).replace(f'"{P}banana":"textures', f'"{P}banana_shoot":"textures/items/flint/banana_shoot","{P}banana":"textures', 1), encoding='utf-8', newline='\n')
    found({'banana_shoot': 'Break the top of a banana tree. Plant it and it grows into another.'})
    lang = RP/'texts/en_US.lang'; s = lang.read_bytes().decode('utf-8'); have = {l.split('=')[0] for l in s.split('\r\n')}
    lang.write_bytes((s.rstrip('\r\n') + '\r\n' + ''.join(f'{k}={v}\r\n' for k, v in words.items() if k not in have)).encode('utf-8'))

if __name__ == '__main__': clones(); tex(); java(); bedrock()
