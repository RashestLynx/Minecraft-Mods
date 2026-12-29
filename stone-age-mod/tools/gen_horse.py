"""The horse brush, the bone whistle and the words for a horse and its owner, for both editions.
Run: python tools/gen_horse.py     (needs Pillow; run gen_camp.py first)"""
import json, random
import gen_camp as C
from gen_camp import ASSETS, LS, BP, RP, Image, write, merge, picture

ITEMS = {'horse_brush': 'Horse Brush', 'bone_whistle': 'Bone Whistle'}
RECIPES = {
    'horse_brush': (['WWW', 'FHF'], {'W': '#minecraft:planks', 'F': 'living_seasons:plant_fiber', 'H': 'living_seasons:hide'}, 1, 'living_seasons:hide'),
    'bone_whistle': (['BF'], {'B': 'minecraft:bone', 'F': 'living_seasons:plant_fiber'}, 1, 'minecraft:bone')}
HORSE = {
    'level.1': 'Wary', 'level.2': 'Familiar', 'level.3': 'Trusting', 'level.4': 'Devoted',
    'level': '%s - bond level %s of 4: %s (%s%% to the next)', 'best': '%s - bond level 4 of 4: %s', 'closer': '%s and you are closer now: bond level %s of 4, %s',
    'learns.2': 'It is stronger and faster, hears you from 64 blocks away and rears when you ask it to (hold back and sprint).',
    'learns.3': 'It is hardly ever spooked, kicks enemies that come close and hears you from 128 blocks away.',
    'learns.4': 'Nothing spooks it any more. It gallops the longest and hears you from 200 blocks away.',
    'not_yours': 'It is not your horse. Tame it first', 'nobody': 'No horse of yours is near enough to hear that', 'far': '%s is too far away. It hears you from %s blocks', 'held': '%s cannot come. It is tied up or ridden',
    'comes': '%s heard you and is on its way', 'lies': '%s is down, %s blocks away. It needs your help', 'help': 'It needs herb medicine, a golden carrot or a golden apple', 'spooked': '%s is spooked!',
    'down': '%s is badly hurt and went down. Bring it herb medicine, a golden carrot or a golden apple within 90 seconds', 'stamina': 'Stamina %s', 'no_whistle': 'You need a bone whistle to call your horse'}

def icon(rows, colours, seed):
    rnd, img = random.Random(seed), Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in colours: img.putpixel((x, y), (*(max(0, min(255, v + rnd.randint(-6, 6))) for v in colours[c]), 255))
    return img
BRUSH = icon(['', '', '', '    dddddd', '   dllllllddd', '  dlwwwwwwwwwd', '  dwwwwwwwwwwd', '   ddwwwwwwdd', '   bBbdddddBb', '   bBbBbBbBbB', '   bBbBbBbBbB', '    B b B b B', '', '', '', ''], {'d': (74, 50, 30), 'l': (186, 140, 90), 'w': (146, 102, 62), 'b': (58, 46, 36), 'B': (96, 78, 58)}, 1)
WHISTLE = icon(['', '', '           ss', '          s  s', '        ddd  s', '       dwwwd s', '      dwwwwds', '     dwwhwds', '    dwwwwd', '   dwwhwd', '  dwwwwd', ' dwwhwd', ' dwwwd', '  ddd', '', ''], {'d': (150, 140, 116), 'w': (232, 226, 204), 'h': (52, 44, 36), 's': (122, 146, 74)}, 2)

def main():
    for n, img in (('horse_brush', BRUSH), ('bone_whistle', WHISTLE)): picture(img, ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
    for n in ITEMS:
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}}); write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/handheld', 'textures': {'layer0': f'living_seasons:item/{n}'}})
    for n, (rows, key, many, by) in RECIPES.items():
        write(LS/f'recipe/{n}.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'key': key, 'pattern': rows, 'result': {'count': many, 'id': f'living_seasons:{n}'}})
        write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': by}]}, 'trigger': 'minecraft:inventory_changed'},
            'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{n}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{n}']}})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({**{f'item.living_seasons.{n}': t for n, t in ITEMS.items()}, **{f'living_seasons.horse.{k}': v for k, v in HORSE.items()}, 'key.living_seasons.whistle': 'Whistle for / Pat Your Horse'}))
    # Bedrock
    for n, (rows, key, many, by) in RECIPES.items():
        some = [{'tag': v[1:]} if v[0] == '#' else {'item': v.replace('living_seasons:', 'ls:')} for v in key.values()]
        write(BP/f'recipes/wild/{n}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': f'ls:{n}'}, 'tags': ['crafting_table'], 'pattern': rows, 'key': dict(zip(key, some)), 'unlock': [dict(some[0] if n == 'bone_whistle' else some[-1])], 'result': {'item': f'ls:{n}', 'count': many}}})
    for n, parts in (('horse_brush', {'minecraft:durability': {'max_durability': 64}}), ('bone_whistle', {})):
        write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'equipment'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 1, 'minecraft:hand_equipped': True, **parts}}})
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in ITEMS}))
    # The bones are those of the game's own horse.
    write(RP/'animations/ls_horse.animation.json', {'format_version': '1.8.0', 'animations': {
        'animation.ls.horse.rears': {'loop': False, 'animation_length': 1.2, 'bones': {
            'body': {'rotation': {'0.0': [0, 0, 0], '0.25': [-45, 0, 0], '0.85': [-45, 0, 0], '1.2': [0, 0, 0]}},
            **{f'legb{s}': {'rotation': {'0.0': [0, 0, 0], '0.25': [45, 0, 0], '0.85': [45, 0, 0], '1.2': [0, 0, 0]}} for s in 'lr'},
            **{f'legf{s}': {'rotation': {'0.0': [0, 0, 0], '0.25': [-60 + a, 0, 0], '0.4': [-60 - a, 0, 0], '0.55': [-60 + a, 0, 0], '0.7': [-60 - a, 0, 0], '0.85': [-50, 0, 0], '1.2': [0, 0, 0]}} for s, a in (('l', 35), ('r', -35))},
            'neck': {'rotation': {'0.0': [0, 0, 0], '0.25': [15, 0, 0], '0.85': [15, 0, 0], '1.2': [0, 0, 0]}}, 'tail': {'rotation': {'0.0': [0, 0, 0], '0.25': [50, 0, 0], '0.85': [50, 0, 0], '1.2': [0, 0, 0]}}}},
        'animation.ls.horse.lies': {'loop': True, 'bones': {'body': {'rotation': [0, 0, 90], 'position': [-3, -8, 0]}, 'neck': {'rotation': [28, 0, 0]}, 'legfl': {'rotation': [-14, 0, 0]}, 'legbr': {'rotation': [12, 0, 0]}}}}})
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'item.ls:{n}={t}\n' for n, t in ITEMS.items() if f'item.ls:{n}' not in have)).replace('\n', '\r\n').encode('utf-8'))
    write(BP/'scripts/horsewords.js', '/** Written by tools/gen_horse.py. Change the words there, not here. */\nexport const HORSE = ' + json.dumps({k: v.replace('%%', '%') for k, v in HORSE.items()}, indent=2) + ';\n')

if __name__ == '__main__': main()
