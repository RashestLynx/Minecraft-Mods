"""Clothes against the sand and the heat, for both editions: goggles and desert clothes, a straw hat, linen. Run: python tools/gen_desert.py     (after gen_beasts.py)"""
import json, random
import gen_aircraft as A
from gen_beasts import ASSETS, DATA, BP, RP, ROOT, Image, write, merge, picture, faces, rgb, icon
from gen_camp import noise
LS, FF = DATA/'living_seasons', ROOT/'java/src/main/resources'
SAND, WRAP, STRAP, BRASS, GLASS = [rgb(h) for h in ('#a8895a', '#b89a69', '#c8ab79', '#d6bc8b')], [rgb(h) for h in ('#d9cdb0', '#ebe1c8')], [rgb(h) for h in ('#4a2d14', '#6b4522')], [rgb(h) for h in ('#a4702c', '#dca54a')], [rgb(h) for h in ('#4f8fa3', '#8fd0dd', '#d8f4f6')]
WHITE, MASK, LEATHER = [rgb(h) for h in ('#c9ccd0', '#e4e6e8', '#f2f3f4', '#ffffff')], [rgb(h) for h in ('#4f4a3c', '#6e6752', '#7d765f')], [rgb(h) for h in ('#7d5330', '#8f6340')]
LINEN, HEM = [rgb(h) for h in ('#c6b993', '#d3c7a3', '#ddd3b3', '#e8dfc4')], [rgb(h) for h in ('#a89a72', '#b9ac86')]
BOXES = {'head': (0, 0, 8, 8, 8), 'body': (16, 16, 8, 12, 4), 'arm': (40, 16, 4, 12, 4), 'leg': (0, 16, 4, 12, 4)}
def worn(legs, look):
    """Laid out like all armor. look says what color a pixel is, or None."""
    img, rnd = Image.new('RGBA', (64, 32)), random.Random(11)
    for part, at in BOXES.items():
        if legs and part in ('head', 'arm'): continue
        for face, (fx, fy, fw, fh) in faces(*at).items():
            for i in range(int(fw)):
                for j in range(int(fh)):
                    k = look(part, face, i, j, legs, rnd)
                    if k: img.putpixel((int(fx) + i, int(fy) + j), (*k, 255))
    return img
weave = lambda c, i, j, rnd: c[1 + (i + j) % 2 + (rnd.random() < .15)]
def desert(part, face, i, j, legs, rnd):
    """A white tank top, shorts and low boots, a mask over mouth and nose and goggles above it. Arms and shins stay bare."""
    side = face not in ('up', 'down')
    if part == 'head':
        if not side: return None
        if face == 'north':
            if j in (5, 6, 7):
                if j == 5 and i not in (3, 4): return BRASS[0] if 0 < i < 7 else MASK[1]
                if j == 7 and i in (0, 7): return None
                return MASK[0] if j == 6 and i in (2, 5) else MASK[1 + (i + j) % 2]
            if j in (3, 4) and i in (0, 7): return STRAP[1]
            if j == 2: return BRASS[1] if 0 < i < 7 and i not in (3, 4) else None
            if j in (3, 4): return BRASS[j == 3] if i in (3, 4) else GLASS[2 if (i, j) in ((1, 3), (5, 3)) else 1 if j == 3 else 0]
            return None
        near = i if face == 'east' else 7 - i if face == 'west' else 8          # how far behind the face
        if j in (3, 4): return STRAP[j == 3]
        return (MASK[1 + (i + j) % 2] if near < 3 and j in (5, 6) else MASK[0] if j == 6 else None)
    if part == 'body':
        if legs: return None if not side or j < 7 else STRAP[1] if j == 8 and not (face == 'north' and i in (3, 4)) else BRASS[1] if j == 8 else weave(SAND, i, j, rnd)
        rib = WHITE[2 if i % 2 else 1] if rnd.random() > .1 else WHITE[3]
        if face == 'up': return WHITE[2] if i in (1, 2, 5, 6) else None
        if face == 'down': return None
        if face in ('west', 'east'): return None if j < 4 else WHITE[0] if j in (4, 11) else rib
        neck = 3 if face == 'north' else 2
        if j < neck: return (WHITE[0] if i in (2, 5) and j > 0 else WHITE[2]) if i in (1, 2, 5, 6) else None
        if j < 4 and i in (0, 7): return None
        return WHITE[0] if j == 11 or j == neck and i in (3, 4) else rib
    if part == 'arm': return None
    if legs:
        if face == 'down' or side and j > 5: return None
        return SAND[0] if side and (j == 5 or face in ('west', 'east') and j == 2 and i in (1, 2)) else weave(SAND, i, j, rnd)
    if face == 'up' or side and j < 6: return None
    return STRAP[0] if not side or j == 11 else WHITE[1] if j == 6 else STRAP[1] if face == 'north' and i in (1, 2) and j in (8, 10) else STRAP[1] if j == 7 else LEATHER[(i + j) % 2]
def linen(part, face, i, j, legs, rnd):
    side = face not in ('up', 'down'); k = weave(LINEN, i, j, rnd)
    if part == 'head':
        if face == 'down' or face == 'north' and 0 < i < 7 and j > 1: return None
        return HEM[1] if side and j == 7 or face == 'north' and j >= 1 else k
    if part == 'body':
        if legs: return None if not side or j < 7 else HEM[0] if j == 8 else k
        if face == 'north' and i in (3, 4) and j < 3: return HEM[0] if j == 2 else None
        return HEM[(i + j) % 2] if side and j in (8, 11) else k
    if part == 'arm': return None if face == 'down' or side and j > 8 else HEM[1] if side and j == 8 else k
    if legs: return None if face == 'down' or side and j > 9 else HEM[1] if side and j == 9 else k
    return None if face == 'up' or side and j < 7 else HEM[0] if not side or j == 11 else HEM[(i + j) % 2] if j in (7, 9) else k
S, Y, N = ('#8a6a1e', '#a88428', '#c9a23a', '#dfbd55', '#efd57c'), '#9c3b2a', '#7d2c20'
STRAWS = [rgb(h) for h in S]
def hat():
    """What it looks like on the head: brim above and below, crown, its top. 32 by 32."""
    img, rnd = Image.new('RGBA', (32, 32)), random.Random(5)
    for x in range(16):
        for y in range(16):
            r = max(abs(x - 7.5), abs(y - 7.5)); img.putpixel((x, y), (*noise(rnd, STRAWS[1] if r > 7 else STRAWS[2 + int(r + (x + y) % 2) % 2], 5)[:3], 255))
    for x in range(10):
        for y in range(10): img.putpixel((16 + x, y), (*noise(rnd, STRAWS[2 + (max(abs(x - 4.5), abs(y - 4.5)) // 1 + (x + y) % 2) % 2 >= 3 and 3 or 2 + (x * y) % 3], 4)[:3], 255))
        for y in range(5): img.putpixel((16 + x, 10 + y), (*(rgb(Y) if y == 3 else rgb(N) if y == 4 else noise(rnd, STRAWS[2 + (x + y) % 2], 5)[:3]), 255))
    for x in range(16): img.putpixel((x, 16), (*STRAWS[x % 2], 255))
    return img
HAT_ICON = """
................
................
................
.....kkkkkk.....
....kdeeeddk....
....kdededck....
....kedeedck....
....krrrrrrk....
..kkknnnnnnkkk..
.kdeedddddddcck.
kdededededcdcdck
kcdcdcdcdcdcdcck
.kkccccccccccbk.
...kkkkkkkkkkk..
................
................"""
MASKED = """
................
................
.ss..........ss.
sttaaaaaaaaaatts
staabbbaabbbaats
s.abghlabghlba.s
s.abgglabgglba.s
s.abfggabfggba.s
s.aabbbaabbbaa.s
.mnaaaannaaaanm.
.mnnnnnnnnnnnnm.
.mnkknooookknnm.
..mnkkoooonkkm..
..mmnnnooonnmm..
....mmmmmmmm....
................"""
TANK = """
................
...kkk....kkk...
...kdk....kdk...
...kedk..kdek...
...kedk..kdek...
...keedkkdeek...
..kkeeeddeeekk..
..kdefeeeefedk..
..kdefeefefedk..
..kcefeefefeck..
..kcefeefefeck..
..kcefeefefeck..
..kcefeefefeck..
..kcdedeededck..
..kkccccccccck..
...kkkkkkkkkk..."""
SHORTS = """
................
................
................
..kkkkkkkkkkkk..
..khhhhgghhhhk..
..kddeeddeeddk..
..kcdeeddeedck..
..kcbdedkdebck..
.kccddedkdeddcck
.kcdeddkkddedcck
.kcdeddkkddedcck
.kcdeddk.kdedcck
.kbccccc.kccccbk
.kkkkkkk.kkkkkkk
................
................"""
LOW = """
................
................
................
................
................
................
...kkk....kkk...
..kwwwk..kwwwk..
..kcddk..kddck..
..kgddk..kddgk..
.kccddk..kddcck.
kccdddk..kdddcck
kbccddk..kddccbk
hhhhhhh..hhhhhhh
................
................"""
CLOTH = {'k': '#5c4424', 'b': '#8a6d42', 'c': '#a8895a', 'd': '#b89a69', 'e': '#c8ab79', 'f': '#d6bc8b', 'w': '#ebe1c8', 'h': '#4a2d14', 'g': '#dca54a'}
ICONS = {'desert_helmet': icon(MASKED, dict(m='#4f4a3c', n='#7d765f', o='#8e8770', k='#5d5745', s='#4a2d14', t='#6b4522', a='#a4702c', b='#dca54a', f='#4f8fa3', g='#8fd0dd', h='#d8f4f6', l='#6fb3c4')),
    'desert_chestplate': icon(TANK, dict(k='#8d9299', c='#c9ccd0', d='#dcdfe2', e='#eef0f1', f='#ffffff')), 'desert_leggings': icon(SHORTS, CLOTH), 'desert_boots': icon(LOW, {**CLOTH, 'c': '#6b4522', 'd': '#7d5330', 'b': '#5a381c'}),
    'straw_hat': icon(HAT_ICON, dict(k='#5c4510', b=S[0], c=S[1], d=S[2], e=S[4], r=Y, n=N))}
NAMES = {'desert_helmet': 'Goggles and Mask', 'desert_chestplate': 'White Tank Top', 'desert_leggings': 'Desert Shorts', 'desert_boots': 'Desert Boots', 'straw_hat': 'Straw Hat'}
# The sign that unlocks it comes first.
L, H = ('flintfall:linen', ['flintfall:linen']), (['living_seasons:hide', 'minecraft:leather'], ['ls:hide', 'minecraft:leather'])
RECIPES = {'desert_helmet': (['HCH', 'GCG', 'LLL'], {'L': L, 'H': H, 'C': ('minecraft:copper_ingot', ['minecraft:copper_ingot']), 'G': ('minecraft:glass', ['minecraft:glass'])}),
    'desert_chestplate': (['S S', 'LLL', 'LLL'], {'L': L, 'S': ('minecraft:string', ['minecraft:string'])}), 'desert_leggings': (['LHL', 'L L'], {'L': L, 'H': H}), 'desert_boots': (['L L', 'H H'], {'L': L, 'H': H}),
    'straw_hat': ([' W ', 'WWW'], {'W': ('minecraft:wheat', ['minecraft:wheat'])})}
GRIT = 'Sand stings and gets in your eyes! Goggles and desert clothes keep it out'
KINDS = {'helmet': ('head', 'head', 'helmet', 11, 1), 'chestplate': ('chest', 'torso', 'chest', 16, 2), 'leggings': ('legs', 'legs', 'leg', 15, 2), 'boots': ('feet', 'feet', 'boot', 13, 1)}
def add(*names):
    def change(d): d['values'] += [n for n in names if n not in d['values']]
    return change
def attachable(path, ident, texture, p):
    write(path, {'format_version': '1.8.0', 'minecraft:attachable': {'description': {'identifier': ident, 'materials': {'default': 'armor', 'enchanted': 'armor_enchanted'}, 'textures': {'default': texture, 'enchanted': 'textures/misc/enchanted_actor_glint'},
        'geometry': {'default': f'geometry.humanoid.armor.{p}'}, 'scripts': {'parent_setup': f'variable.{KINDS[p][2]}_layer_visible = 0.0;'}, 'render_controllers': ['controller.render.armor']}}})
# From the middle of the head, y up, in pixels: x and z both ways from the middle, y from and to, then where the top, the sides and the underside are in the picture.
HAT = {'brim': (8, 2, 3, (0, 0, 16, 16), (0, 16, 16, 17), (0, 0, 16, 16)), 'crown': (4.7, 3, 7.2, (16, 0, 26, 10), (16, 10, 26, 15), (16, 0, 26, 10))}
def main():
    for n, img in ICONS.items():
        picture(img, ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
        write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}})
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
    for k, folder in enumerate(('humanoid', 'humanoid_leggings')):
        picture(worn(k, desert), ASSETS/f'textures/entity/equipment/{folder}/desert.png', RP/f'textures/models/armor/ls_desert_{k + 1}.png')
        picture(worn(k, linen), FF/f'assets/flintfall/textures/entity/equipment/{folder}/linen.png', RP/f'textures/models/armor/flint/linen_{k + 1}.png')
    picture(hat(), ASSETS/'textures/item/straw_hat_worn.png', RP/'textures/models/armor/ls_straw_hat.png')
    # Java
    write(ASSETS/'equipment/desert.json', {'layers': {k: [{'texture': 'living_seasons:desert'}] for k in ('humanoid', 'humanoid_leggings')}})
    model = lambda m: {'type': 'minecraft:model', 'model': f'living_seasons:item/{m}'}
    write(ASSETS/'items/straw_hat.json', {'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context', 'cases': [{'when': 'head', 'model': model('straw_hat_worn')}], 'fallback': model('straw_hat')}})
    boxes = []
    for r, y0, y1, top, sides, under in HAT.values():
        uv = lambda q: {'uv': [v / 2 for v in q], 'texture': '#hat'}
        boxes.append({'from': [8 - r, 8 + y0, 8 - r], 'to': [8 + r, 8 + y1, 8 + r], 'faces': {'up': uv(top), 'down': uv(under), **{s: uv(sides) for s in ('north', 'south', 'east', 'west')}}})
    write(ASSETS/'models/item/straw_hat_worn.json', {'textures': {'hat': 'living_seasons:item/straw_hat_worn', 'particle': 'living_seasons:item/straw_hat_worn'}, 'elements': boxes, 'display': {'head': {'scale': [1.6, 1.6, 1.6]}}})
    for n, (rows, key) in RECIPES.items():
        write(LS/f'recipe/{n}.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': rows, 'key': {k: v[0] for k, v in key.items()}, 'result': {'count': 1, 'id': f'living_seasons:{n}'}})
        write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': next(iter(key.values()))[0]}]}, 'trigger': 'minecraft:inventory_changed'},
            'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{n}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{n}']}})
    for tag, p in (('head_armor', 'helmet'), ('chest_armor', 'chestplate'), ('leg_armor', 'leggings'), ('foot_armor', 'boots')): merge(DATA/f'minecraft/tags/item/{tag}.json', add(f'living_seasons:desert_{p}'))
    write(LS/'tags/item/repairs/desert.json', {'values': ['flintfall:linen']}); write(LS/'tags/item/goggles.json', {'values': ['living_seasons:desert_helmet']})
    write(LS/'tags/item/sand_proof.json', {'values': [f'living_seasons:desert_{p}' for p in KINDS]})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({**{f'item.living_seasons.{n}': t for n, t in NAMES.items()}, 'living_seasons.grit': GRIT,
        'living_seasons.settings.heat.tip': 'The sun wears you out in August and in heat waves. Shade, water, a drink, linen clothes and a straw hat help. It never kills you.',
        'living_seasons.settings.sandstorms.tip': 'Now and then the wind fills deserts and badlands with sand and builds up the dunes. Sand stings bare skin and gets in your eyes: wear goggles and desert clothes. It never kills you.'}))
    # Bedrock
    def item(n, slot, kind, worth, lasts, mends, group):
        write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'equipment', 'group': f'minecraft:itemGroup.name.{group}'}}, 'components': {
            'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 1, 'minecraft:wearable': {'slot': f'slot.armor.{slot}', 'protection': worth}, 'minecraft:durability': {'max_durability': lasts},
            'minecraft:enchantable': {'slot': f'armor_{kind}', 'value': 12}, 'minecraft:repairable': {'repair_items': [{'items': [mends], 'repair_amount': 'q.max_durability * 0.25'}]}, 'minecraft:tags': {'tags': ['minecraft:is_armor']}}}})
    for p, (slot, kind, _, lasts, worth) in KINDS.items():
        item(f'desert_{p}', slot, kind, worth, lasts*12, 'flintfall:linen', p); attachable(RP/f'attachables/ls_desert_{p}.json', f'ls:desert_{p}', f'textures/models/armor/ls_desert_{2 if p == "leggings" else 1}', p)
    item('straw_hat', 'head', 'head', 0, 80, 'minecraft:wheat', 'helmet')
    attachable(RP/'attachables/ls_straw_hat.json', 'ls:straw_hat', 'textures/models/armor/ls_straw_hat', 'helmet')
    merge(RP/'attachables/ls_straw_hat.json', lambda d: d['minecraft:attachable']['description'].update({'geometry': {'default': 'geometry.ls.straw_hat'}}))
    uv = lambda q: {'uv': list(q[:2]), 'uv_size': [q[2] - q[0], q[3] - q[1]]}
    write(RP/'models/entity/ls_straw_hat.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.straw_hat', 'texture_width': 32, 'texture_height': 32, 'visible_bounds_width': 3, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, 1.5, 0]},
        'bones': [{'name': 'head', 'pivot': [0, 24, 0], 'cubes': [{'origin': [-r, 28 + y0, -r], 'size': [2*r, round(y1 - y0, 2), 2*r], 'uv': {'up': uv(top), 'down': uv(under), **{s: uv(sides) for s in ('north', 'south', 'east', 'west')}}} for r, y0, y1, top, sides, under in HAT.values()]}]}]})
    for n, (rows, key) in RECIPES.items():
        kinds = [{}]
        for k, v in key.items(): kinds = [{**d, k: {'item': o}} for d in kinds for o in v[1]]
        for i, d in enumerate(kinds):
            tail = f'_{i + 1}' if i else ''
            write(BP/f'recipes/wild/{n}{tail}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': {'description': {'identifier': f'ls:{n}{tail}'}, 'tags': ['crafting_table'], 'unlock': [next(iter(d.values()))], 'pattern': rows, 'key': d, 'result': {'item': f'ls:{n}', 'count': 1}}})
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in NAMES}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'item.ls:{n}={t}\n' for n, t in NAMES.items() if f'item.ls:{n}' not in have)).replace('\n', '\r\n').encode('utf-8'))
    # Five steps from a little sand in the air to the thick of it, with bare eyes and behind goggles.
    for eyes, ends in (('', (105, 68, 38, 24, 14)), ('_goggles', (125, 85, 58, 54, 50))):
        for i, end in enumerate(ends):
            air = {'fog_start': round(end*(.3 - .06*i), 1), 'fog_end': end, 'fog_color': '#C9A871', 'render_distance_type': 'fixed'}
            write(RP/f'fogs/ls_sand{eyes}_{i + 1}.json', {'format_version': '1.16.100', 'minecraft:fog_settings': {'description': {'identifier': f'ls:sand{eyes}_{i + 1}'}, 'distance': {'air': air, 'weather': air}}})
if __name__ == '__main__': main()
