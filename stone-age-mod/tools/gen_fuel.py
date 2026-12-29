"""Oil pump, refinery and the cans, for both editions.
Run: python tools/gen_fuel.py     (after gen_aircraft.py and gen_vehicles.py, whose workbench and drawing it uses)"""
import json
import gen_aircraft as A
import gen_ferals as T
from gen_beasts import ASSETS, DATA, BP, RP, write, merge, picture
LS = DATA/'living_seasons'
ITEMS = {'fuel_can': 'Fuel Can', 'crude_oil': 'Can of Crude Oil', 'gasoline': 'Can of Gasoline', 'jet_fuel': 'Can of Jet Fuel'}
BLOCKS = {'oil_pump': 'Oil Pump', 'refinery': 'Refinery'}
WORDS = {'rich': 'Crude oil: %s/%s cans. There is plenty here', 'poor': 'Crude oil: %s/%s cans. Faster in a desert, badlands, a swamp or by the sea', 'ground': 'Crude oil: %s/%s cans. It has to stand on dirt, sand or stone', 'dry': 'Crude oil: %s/%s cans. There is no oil here',
    'refines': 'Oil %s  Gasoline %s  Jet fuel %s  Makes: %s', 'cold': 'Oil %s  Gasoline %s  Jet fuel %s  Makes: %s. Use coal on it'}
S, D, R, F, O = 'air_steel', 'air_dark', 'air_red', 'oil_fire', 'oil_black'
def pump(k):
    # The beam in three steps from the head to the weight; k lifts one end and lowers the other.
    up = {0: 0, 1: 2, 2: -2}[k]
    return [(0, 0, 1, 16, 2, 15, D), (6.5, 2, 5, 8.5, 12, 6.5, R), (6.5, 2, 9.5, 8.5, 12, 11, R), (6, 12, 5, 9, 13.5, 11, D), (1, 2, 5, 5, 6, 11, S), (2, 6, 6.5, 3.5, 11 - up, 8, D), (2, 6, 8.5, 3.5, 11 - up, 10, D),
        (.5, 11 - up, 6, 5, 14 - up, 10, D), (5, 13 - up/2, 7, 7, 15 - up/2, 9, R), (6.5, 13.5, 7, 9, 15.5, 9, R), (9, 13 + up/2, 7, 11.5, 15 + up/2, 9, R), (11.5, 12 + up, 6.5, 14.5, 15.5 + up, 9.5, R), (12.7, 4, 7.7, 13.3, 12 + up, 8.3, S), (11.5, 2, 6.5, 14.5, 4, 9.5, O)]
def refinery(lit):
    return [(0, 0, 0, 16, 2, 16, D), (1, 2, 1, 9, 14, 9, S), (.6, 5, .6, 9.4, 6, 9.4, D), (.6, 10, .6, 9.4, 11, 9.4, D), (2, 14, 2, 8, 15.5, 8, S), (10.5, 2, 1.5, 15, 10, 6, R), (11.5, 10, 2.5, 14, 11, 5, D), (9, 8, 3, 11, 9, 4, D), (1, 2, 10, 9, 8, 15.5, D), (2.5, 3, 15.5, 7.5, 6, 15.8, F if lit else O),
        (11.5, 2, 11.5, 14.5, 19, 14.5, D), (11, 19, 11, 15, 20.5, 15, S), (9, 5, 12.4, 11.5, 6, 13.6, S), (4, 8, 11, 6, 9, 13, S), (4.4, 9, 9, 5.6, 10, 12.4, S)]
SHAPES = {**{f'oil_pump_{k}': pump(k) for k in range(3)}, 'refinery': refinery(False), 'refinery_lit': refinery(True)}
S_, I, C = A.S, A.I, ('minecraft:copper_ingot',)*2
RECIPES = {'fuel_can': (['IS', 'II'], {'I': I, 'S': S_}, 2), 'oil_pump': (['SSS', 'PE ', 'S S'], {'S': S_, 'P': ('minecraft:piston',)*2, 'E': A.own('engine')}, 1), 'refinery': (['SCS', 'CFC', 'SSS'], {'S': S_, 'C': C, 'F': ('minecraft:furnace',)*2}, 1)}

def icons():
    k = lambda c, d: (('rectangle', [2, 4, 12, 14], c), ('rectangle', [4, 2, 9, 3], d), ('point', [(5, 3), (6, 3), (7, 3), (8, 3)], d), ('rectangle', [11, 1, 13, 3], '#4a4c54'), ('line', [(12, 4), (13, 4)], d))
    x = lambda d: (('line', [(4, 6), (10, 12)], d), ('line', [(10, 6), (4, 12)], d))
    label = lambda c, e: (('polygon', [(7, 6), (10, 10), (9, 12), (5, 12), (4, 10)], c), ('point', [(6, 10), (6, 9)], e))
    return {'fuel_can': A.part(*k('#8a9098', '#6a7078'), *x('#6a7078')), 'crude_oil': A.part(*k('#8a9098', '#6a7078'), *label('#1e1c22', '#5a5666')), 'gasoline': A.part(*k('#b8322a', '#8c241e'), *label('#f0c23c', '#fff0b0')), 'jet_fuel': A.part(*k('#3c6ea8', '#2c5484'), *label('#d8eef8', '#ffffff'))}

def main():
    T.dots('oil_black', [(24, 22, 28), (32, 30, 38), (18, 16, 22)], lambda x, y, r: r.randint(0, 2))
    T.dots('oil_fire', [(250, 196, 60), (238, 130, 34), (255, 232, 130)], lambda x, y, r: (x + y//2 + r.randint(0, 1)) % 3)
    for n, img in icons().items(): picture(img, ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
    for n, boxes in SHAPES.items(): T.model(n, boxes)
    m = lambda n: {'model': f'living_seasons:block/{n}'}
    write(ASSETS/'blockstates/oil_pump.json', {'variants': {f'nod={k}': m(f'oil_pump_{k}') for k in range(3)}})
    write(ASSETS/'blockstates/refinery.json', {'variants': {'lit=false': m('refinery'), 'lit=true': m('refinery_lit')}})
    for n in ITEMS:
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
        write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}})
    for n in BLOCKS:
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:block/{"oil_pump_0" if n == "oil_pump" else n}'}})
        write(LS/f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'living_seasons:{n}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    p = DATA/'minecraft/tags/block/mineable/pickaxe.json'; raw = p.read_bytes().decode('utf-8'); d = json.loads(raw); new = [f'living_seasons:{n}' for n in BLOCKS if f'living_seasons:{n}' not in d['values']]
    if new:
        d['values'] += new; nl = '\r\n' if '\r\n' in raw else '\n'; p.write_bytes((json.dumps(d, indent='\t', ensure_ascii=False) + '\n').replace('\n', nl).encode('utf-8'))
    for n, (rows, keys, many) in RECIPES.items():
        mine = n in BLOCKS
        write(LS/f'recipe/{n}.json', {'type': 'living_seasons:vehicle_building' if mine else 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': rows, 'key': {k: v[0] for k, v in keys.items()}, 'result': {'count': many, 'id': f'living_seasons:{n}'}})
        A.recipe(n, rows, keys, A.BENCH if mine else 'crafting_table')
        if many > 1: merge(BP/f'recipes/wild/{n}.json', lambda d: d['minecraft:recipe_shaped']['result'].update({'count': many}))
    write(LS/'advancement/recipes/fuel_can.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': 'living_seasons:steel_ingot'}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': 'living_seasons:fuel_can'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': ['living_seasons:fuel_can']}})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({**{f'item.living_seasons.{n}': t for n, t in ITEMS.items()}, **{f'block.living_seasons.{n}': t for n, t in BLOCKS.items()}, **{f'living_seasons.fuel.{k}': v for k, v in WORDS.items()}}))
    # Bedrock
    write(BP/'scripts/fuelwords.js', '/** Written by tools/gen_fuel.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps({**WORDS, 'gasoline': ITEMS['gasoline'], 'jet': ITEMS['jet_fuel']}, indent=2) + ';\n')
    for n in ITEMS: write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'items'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 16}}})
    stuff = {t: {'texture': f'ls_{t}', 'render_method': 'alpha_test'} for t in (S, D, R, F, O)}
    for n, state, frames, key in (('oil_pump', {'ls:nod': [0, 1, 2]}, ('oil_pump_0', 'oil_pump_1', 'oil_pump_2'), 'ls:nod'), ('refinery', {'ls:lit': [False, True]}, ('refinery', 'refinery_lit'), 'ls:lit')):
        for f in frames: T.geo(f, {'all': SHAPES[f]})
        used = lambda f: {'*': stuff[S], **{t: stuff[t] for t in sorted({b[6] for b in SHAPES[f]})}}
        each = [{'condition': f"q.block_state('{key}') == {v if n == 'oil_pump' else str(bool(v)).lower()}", 'components': {'minecraft:geometry': f'geometry.ls.{f}', 'minecraft:material_instances': used(f), **({'minecraft:light_emission': 9} if f == 'refinery_lit' else {})}} for v, f in enumerate(frames)]
        write(BP/f'blocks/{n}.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'items'}, 'states': state},
            'components': {'minecraft:geometry': f'geometry.ls.{frames[0]}', 'minecraft:material_instances': used(frames[0]), 'minecraft:display_name': f'tile.ls:{n}.name', 'minecraft:light_dampening': 0, 'minecraft:destructible_by_mining': {'seconds_to_destroy': 2.5}, 'minecraft:destructible_by_explosion': {'explosion_resistance': 6}, 'minecraft:map_color': '#969aa0'}, 'permutations': each}})
    merge(RP/'textures/terrain_texture.json', lambda d: d['texture_data'].update({f'ls_{t}': {'textures': f'textures/blocks/ls_{t}'} for t in (F, O)})); merge(RP/'blocks.json', lambda d: d.update({f'ls:{n}': {'sound': 'metal'} for n in BLOCKS}))
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in ITEMS}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'item.ls:{n}': t for n, t in ITEMS.items()}, **{f'tile.ls:{n}.name': t for n, t in BLOCKS.items()}}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))
if __name__ == '__main__': main()
