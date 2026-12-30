"""The GPS, for both editions: icon, recipe, words. Run: python tools/gen_gps.py"""
import json
import gen_aircraft as A
from gen_beasts import ASSETS, DATA, BP, RP, write, merge, picture
LS = DATA/'living_seasons'
WORDS = {'title': 'GPS', 'pin': 'Pin this spot', 'name': 'Name', 'add': 'Add coordinates', 'go': 'Guide me', 'fly': 'Autopilot', 'stop': 'Stop guiding me', 'rename': 'Rename', 'delete': 'Delete', 'none': 'No places yet. Pin the spot you are at, or type in coordinates.', 'full': 'That is all it can keep. Delete a place first',
    'pinned': 'Pinned: %s', 'guides': 'Guiding you to %s', 'stopped': 'No longer guiding you', 'elsewhere': '%s is in another dimension', 'here': 'You are here: %s', 'default': 'Place %s', 'number': 'Type in numbers for X and Z', 'new_name': 'Type the new name at the top first',
    'on': 'Autopilot to %s. Press any flying key to take over', 'manual': 'Autopilot off. You are flying', 'landed': 'Landed: %s', 'circles': 'This is %s. Circling until you take over and land', 'water': 'That is water, so it hovers over it. You are flying', 'runway': 'Not enough room to take off. Turn it towards open ground', 'roof': 'Something is above it. Fly it out into the open first', 'seat': 'Sit in a plane or a helicopter as the pilot first', 'auto': 'AUTO', 'no_signal': 'No signal. There is no satellite in orbit yet: launch one with a rocket', 'weak': 'Autopilot needs four satellites in orbit. There are %s', 'tip': 'Use it to pin places and be guided to them'}
ROWS, KEYS = ['IGI', 'RCR', 'IBI'], {'I': ('minecraft:iron_ingot',)*2, 'G': ('minecraft:glass_pane',)*2, 'R': ('minecraft:redstone',)*2, 'C': ('minecraft:compass',)*2, 'B': ('living_seasons:battery', 'ls:battery')}
def main():
    d, m, g, w, r = '#3a3d46', '#5c606c', '#6fae4a', '#4a90d0', '#e03a30'
    picture(A.part(('rectangle', [10, 1, 11, 4], d), ('rectangle', [3, 3, 12, 14], m), ('rectangle', [4, 4, 11, 10], g), ('polygon', [(4, 8), (6, 9), (7, 10), (4, 10)], w), ('line', [(4, 6), (7, 7), (11, 9)], '#e8d9a0'), ('rectangle', [8, 4, 10, 6], r), ('point', [(9, 7), (9, 8)], r), ('point', [(9, 5)], '#ffffff'), ('point', [(5, 12), (7, 12)], '#c8ccd4'), ('rectangle', [9, 12, 10, 12], '#7edc5a')),
        ASSETS/'textures/item/gps.png', RP/'textures/items/ls_gps.png')
    write(ASSETS/'items/gps.json', {'model': {'type': 'minecraft:model', 'model': 'living_seasons:item/gps'}}); write(ASSETS/'models/item/gps.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'living_seasons:item/gps'}})
    write(LS/'recipe/gps.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': ROWS, 'key': {k: v[0] for k, v in KEYS.items()}, 'result': {'count': 1, 'id': 'living_seasons:gps'}})
    write(LS/'advancement/recipes/gps.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': 'living_seasons:battery'}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': 'living_seasons:gps'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': ['living_seasons:gps']}})
    merge(ASSETS/'lang/en_us.json', lambda t: t.update({'item.living_seasons.gps': 'GPS', **{f'living_seasons.gps.{k}': v for k, v in WORDS.items()}}))
    A.recipe('gps', ROWS, KEYS, 'crafting_table')
    write(BP/'scripts/gpswords.js', '/** Written by tools/gen_gps.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n')
    write(BP/'items/wild/gps.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': 'ls:gps', 'menu_category': {'category': 'equipment'}}, 'components': {'minecraft:icon': 'ls_gps', 'minecraft:display_name': {'value': 'item.ls:gps'}, 'minecraft:max_stack_size': 1}}})
    merge(RP/'textures/item_texture.json', lambda t: t['texture_data'].update({'ls_gps': {'textures': 'textures/items/ls_gps'}}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8')
    if 'item.ls:gps=' not in text: lang.write_bytes((text.rstrip('\n') + '\nitem.ls:gps=GPS\n').replace('\n', '\r\n').encode('utf-8'))
if __name__ == '__main__': main()
