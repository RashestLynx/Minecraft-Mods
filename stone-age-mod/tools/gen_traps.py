"""Shapes, blocks, recipes and words of the traps for animals, for both editions.
Run: python tools/gen_traps.py     (needs Pillow; run gen_ferals.py first)"""
import json
import gen_ferals as T
from gen_ferals import ASSETS, DATA, BP, RP, LS, write, merge, B, C, R, K

I, M, G, L = 'trap_iron', 'trap_meat', 'trap_greens', 'pit_leaves'
BLOCKS = {'rabbit_snare': 'Rabbit Snare', 'deadfall': 'Deadfall', 'pit_cover': 'Covered Pit', 'bear_trap': 'Bear Trap'}
WORDS = {'greens': 'Put a carrot, berries, seeds or other greens in it as bait', 'any': 'Put raw meat or greens in it as bait', 'baited': 'Baited. Now stay away for a while: animals are shy of people',
    'full': 'Something is still caught in it', 'wrong': 'No animal comes to this trap for that'}

def ring(y, a, b, t=1): return [(a, y, a, b, y + 1, a + t, I), (a, y, b - t, b, y + 1, b, I), (a, y, a + t, a + t, y + 1, b - t, I), (b - t, y, a + t, b, y + 1, b - t, I)]
def teeth(y, h): return [(x, y, z, x + 1, y + h, z + 1, I) for x in (3, 6, 9, 12) for z in (1, 14)] + [(x, y, z, x + 1, y + h, z + 1, I) for x in (1, 14) for z in (4, 7, 10)]
STICKS = [(3, 0, 7.5, 4, 11, 8.5, B), (12, 0, 7.5, 13, 11, 8.5, B), (2, 10, 7.4, 14, 11, 8.6, B)]
SHAPES = {
    'rabbit_snare': STICKS + [(5, 2, 7.7, 11, 2.6, 8.3, K), (5, 7, 7.7, 11, 7.6, 8.3, K), (5, 2.6, 7.7, 5.6, 7, 8.3, K), (10.4, 2.6, 7.7, 11, 7, 8.3, K), (7.7, 7.6, 7.7, 8.3, 10, 8.3, K)],
    'rabbit_snare_sprung': STICKS + [(7.7, 3, 7.7, 8.3, 10, 8.3, K), (6.8, 1.6, 7.1, 9.2, 3, 8.9, K)],
    'deadfall': [(1, 7, 2, 15, 11, 14, R), (3, 0, 3, 4.5, 7, 4.5, B), (11.5, 0, 3, 13, 7, 4.5, B), (2, 0, 11, 14, 7, 14, R), (7.4, 0, 6, 8.6, 7, 7.2, C)],
    'deadfall_sprung': [(1, 0, 1, 15, 4, 13, R), (2, 0, 13, 14, 5, 16, R), (0, 0, 0, 5, 1, 1, B)],
    'deadfall_full': [(1, 2, 1, 15, 6, 13, R), (2, 0, 13, 14, 5, 16, R), (4, 0, 2, 12, 2, 11, K), (7, .4, -1, 9, 1.8, 2, K)],
    'pit_cover': [(0, 14.6, 0, 16, 16, 16, L), (2, 13.6, 0, 3.5, 14.6, 16, B), (7.2, 13.6, 0, 8.7, 14.6, 16, B), (12.5, 13.6, 0, 14, 14.6, 16, B)],
    'bear_trap': [(7, 0, 0, 9, .8, 16, I), (6, .8, 6, 10, 1.4, 10, I)] + ring(.6, 1, 15) + teeth(1.6, 1.6),
    'bear_trap_sprung': [(7, 0, 0, 9, .8, 16, I), (6, .8, 6, 10, 1.4, 10, I), (5.5, .8, 1, 6.5, 8, 2.2, I), (5.5, .8, 13.8, 6.5, 8, 15, I), (5.5, 7, 2.2, 6.5, 8, 13.8, I), (9.5, .8, 1, 10.5, 8, 2.2, I), (9.5, .8, 13.8, 10.5, 8, 15, I), (9.5, 7, 2.2, 10.5, 8, 13.8, I)]
        + [(6.5, 7, z, 8, 7.8, z + 1, I) for z in (3, 7, 11)] + [(8, 7, z, 9.5, 7.8, z + 1, I) for z in (5, 9)],
}
def bait(y, z): return {'meat': [(6.6, y, z, 9.4, y + 1.6, z + 2.4, M), (9.4, y + .5, z + .8, 10.4, y + 1.1, z + 1.6, C)], 'greens': [(6.4, y, z + .4, 8.6, y + 1.4, z + 1.8, G), (8.6, y + .3, z + .6, 10, y + 1, z + 1.6, G)]}
BAIT = {'rabbit_snare': bait(0, 6.8), 'deadfall': bait(0, 7.6), 'bear_trap': bait(1.4, 6.8)}
SPRUNG = {'rabbit_snare': ('rabbit_snare_sprung',), 'deadfall': ('deadfall_sprung', 'deadfall_full'), 'bear_trap': ('bear_trap_sprung',)}
FIBER = (['living_seasons:plant_fiber', 'minecraft:string'], ({'item': 'ls:plant_fiber'}, {'item': 'minecraft:string'}))
METAL = (['minecraft:iron_ingot', 'living_seasons:bronze_ingot'], ({'item': 'minecraft:iron_ingot'}, {'item': 'ls:bronze_ingot'}))
STICK, STONE, LEAF = ('minecraft:stick', ({'item': 'minecraft:stick'},)), ('#minecraft:stone_crafting_materials', ({'tag': 'minecraft:stone_crafting_materials'},)), ('#minecraft:leaves', tuple({'item': f'minecraft:{w}_leaves'} for w in ('oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'mangrove', 'cherry', 'pale_oak', 'azalea')))
RECIPES = {'rabbit_snare': (['FS', 'SF'], 1, {'F': FIBER, 'S': STICK}, 'F'), 'deadfall': (['CCC', ' SF'], 1, {'C': STONE, 'S': STICK, 'F': FIBER}, 'F'),
    'pit_cover': (['SFS', 'LLL'], 4, {'S': STICK, 'F': FIBER, 'L': LEAF}, 'F'), 'bear_trap': (['I I', 'IFI', 'I I'], 1, {'I': METAL, 'F': FIBER}, 'I')}

def textures():
    T.dots(I, [(98, 98, 102), (84, 84, 88), (112, 112, 116), (110, 84, 66)], lambda x, y, r: 3 if r.random() < .06 else r.randint(0, 2))
    T.dots(M, [(176, 48, 52), (150, 36, 42), (206, 110, 104)], lambda x, y, r: 2 if (x + y) % 5 == 0 else r.randint(0, 1))
    T.dots(G, [(226, 124, 36), (208, 106, 26), (92, 148, 48)], lambda x, y, r: 2 if x > 10 else r.randint(0, 1))
    T.dots(L, [(92, 128, 56), (106, 118, 58), (78, 112, 48), (116, 100, 58)], lambda x, y, r: r.choice((0, 0, 1, 2, 2, 3)))

def java():
    for n, boxes in SHAPES.items(): T.model(n, boxes)
    for n, kinds in BAIT.items():
        for k, boxes in kinds.items(): T.model(f'{n}_{k}', boxes)
    m = lambda n: {'model': f'living_seasons:block/{n}'}
    for n in BLOCKS:
        if n == 'pit_cover': state = {'variants': {'': m(n)}}
        else:
            down = SPRUNG[n]; full = len(down) > 1
            state = {'multipart': [{'when': {'set': 'true'}, 'apply': m(n)}, {'when': {'set': 'false', **({'full': 'false'} if full else {})}, 'apply': m(down[0])}, *([{'when': {'set': 'false', 'full': 'true'}, 'apply': m(down[1])}] if full else []),
                *({'when': {'set': 'true', 'bait': str(i + 1)}, 'apply': m(f'{n}_{k}')} for i, k in enumerate(('greens', 'meat')))]}
        write(ASSETS/f'blockstates/{n}.json', state)
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:block/{n}'}})
        write(LS/f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'living_seasons:{n}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    def add(*names): return lambda d: d['values'].extend(v for v in (f'living_seasons:{n}' for n in names) if v not in d['values'])
    merge(DATA/'minecraft/tags/block/mineable/axe.json', add('rabbit_snare')); merge(DATA/'minecraft/tags/block/mineable/pickaxe.json', add('deadfall', 'bear_trap')); merge(DATA/'minecraft/tags/block/mineable/hoe.json', add('pit_cover'))
    for n, (rows, many, keys, need) in RECIPES.items():
        write(LS/f'recipe/{n}.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'key': {k: v[0] for k, v in keys.items()}, 'pattern': rows, 'result': {'count': many, 'id': f'living_seasons:{n}'}})
        write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': keys[need][0]}]}, 'trigger': 'minecraft:inventory_changed'},
            'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{n}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{n}']}})
    def words(d): d.update({f'block.living_seasons.{n}': t for n, t in BLOCKS.items()}); d.update({f'living_seasons.trap.{k}': v for k, v in WORDS.items()})
    merge(ASSETS/'lang/en_us.json', words)

def bedrock():
    for n, (rows, many, keys, need) in RECIPES.items():
        ways = [{k: v[1][0] for k, v in keys.items()}]
        for k, v in keys.items(): ways = [{**w, k: q} for w in ways for q in v[1]]
        for i, key in enumerate(ways):
            tail = f'_{i + 1}' if i else ''
            write(BP/f'recipes/wild/{n}{tail}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': f'ls:{n}{tail}'}, 'tags': ['crafting_table'], 'pattern': rows, 'key': key, 'unlock': [key[need]], 'result': {'item': f'ls:{n}', 'count': many}}})
    stuff = {t: {'texture': f'ls_{t}', 'render_method': 'alpha_test'} for t in (B, C, R, K, I, M, G, L)}
    set_, down = "q.block_state('ls:set')", "!q.block_state('ls:set')"
    def block(n, parts, first):
        states, shape = None, f'geometry.ls.{n}'
        if n == 'pit_cover': T.geo(n, {'cover': SHAPES[n]})
        else:
            full = len(SPRUNG[n]) > 1; T.geo(n, {'set': SHAPES[n], 'sprung': SHAPES[SPRUNG[n][0]], **({'full': SHAPES[SPRUNG[n][1]]} if full else {}), **BAIT[n]})
            states = {'ls:set': [True, False], 'ls:bait': [0, 1, 2], **({'ls:full': [False, True]} if full else {})}
            shape = {'identifier': shape, 'bone_visibility': {'set': set_, 'sprung': down + (" && !q.block_state('ls:full')" if full else ''), **({'full': down + " && q.block_state('ls:full')"} if full else {}), 'greens': set_ + " && q.block_state('ls:bait') == 1", 'meat': set_ + " && q.block_state('ls:bait') == 2"}}
        write(BP/f'blocks/{n}.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'equipment'}, **({'states': states} if states else {})},
            'components': {'minecraft:geometry': shape, 'minecraft:material_instances': {'*': stuff[first], **stuff}, 'minecraft:display_name': f'tile.ls:{n}.name', 'minecraft:light_dampening': 0, 'minecraft:map_color': '#5c422a', **parts}, 'permutations': []}})
    box = lambda x, y, z, w, h, d: {'origin': [x, y, z], 'size': [w, h, d]}
    def low(look, takes): return {'minecraft:collision_box': box(-8, 0, -8, 16, .5, 16), 'minecraft:selection_box': look, 'minecraft:destructible_by_mining': {'seconds_to_destroy': takes}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 1}, 'minecraft:placement_filter': {'conditions': [{'allowed_faces': ['up']}]}, 'ls:animal_trap': {}}
    block('rabbit_snare', low(box(-6, 0, -2, 12, 11, 4), .3), K); block('deadfall', low(box(-7, 0, -7, 14, 11, 14), 1.5), R); block('bear_trap', low(box(-8, 0, -8, 16, 4, 16), 1.5), I)
    # Animals think it is firm ground, as they should.
    block('pit_cover', {'minecraft:collision_box': box(-8, 0, -8, 16, 16, 16), 'minecraft:selection_box': box(-8, 13.6, -8, 16, 2.4, 16), 'minecraft:destructible_by_mining': {'seconds_to_destroy': .3}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 0}, 'ls:pit_cover': {}}, L)
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in (I, M, G, L)}))
    merge(RP/'blocks.json', lambda d: d.update({f'ls:{n}': {'sound': {'deadfall': 'stone', 'bear_trap': 'metal', 'pit_cover': 'grass'}.get(n, 'wood')} for n in BLOCKS}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'tile.ls:{n}.name={t}\n' for n, t in BLOCKS.items() if f'tile.ls:{n}.name' not in have)).replace('\n', '\r\n').encode('utf-8'))
    write(BP/'scripts/trapwords.js', '/** Written by tools/gen_traps.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n')

if __name__ == '__main__': textures(); java(); bedrock()
