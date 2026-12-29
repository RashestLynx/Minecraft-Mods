"""The parachute on the backpack, for both editions. Run: python tools/gen_parachute.py     (after gen_beasts.py, whose backpack it uses)"""
import json, math, random
import gen_aircraft as A
import gen_beasts as G
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture, faces, pack, size, num, SEAT, WORN
from gen_camp import noise
LS = DATA/'living_seasons'
COLORS = dict(white=(233, 236, 236), orange=(240, 118, 19), magenta=(189, 68, 179), light_blue=(58, 175, 217), yellow=(248, 198, 39), lime=(112, 185, 25), pink=(237, 141, 172), gray=(72, 78, 82), light_gray=(152, 152, 146), cyan=(21, 137, 145), purple=(121, 42, 172), blue=(53, 57, 157), brown=(114, 71, 40), green=(84, 109, 27), red=(161, 39, 34), black=(28, 28, 34))
WORDS = {'on': 'Parachute on your backpack. Jump while you fall to open it. Use any dye to color it', 'no_pack': 'Put a backpack on first', 'has': 'Your backpack has a parachute already', 'open': 'Sneak to let go', 'dyed': 'Your parachute is %s now'}
# From the neck of who hangs under it, y goes down. Three panels to each side, each leaning more than the one before.
TOP, DEEP, TILT, WIDE = -54, 34, (0, 22, 45), (18, 16, 14)
def line(n, a, b):
    dx, dy, dz = (q - p for p, q in zip(a, b)); long = math.hypot(dx, dy, dz)
    return (n, 'canopy', a, (math.asin(-dz/long), 0, math.atan2(dx, -dy)), [('line', -.25, -round(long, 2), -.25, .5, round(long, 2), .5)])
def shape():
    parts = [('canopy', None, (0, 0, 0), (0, 0, 0), [('main', -WIDE[0]/2, TOP, -DEEP/2, WIDE[0], 2, DEEP)])]; ends = [(WIDE[0]/2, TOP)]
    for k in (1, 2):
        x, y = ends[-1]; a = math.radians(TILT[k]); kind = 'side' if k == 1 else 'edge'
        for s, side in ((1, 'l'), (-1, 'r')): parts.append((f'{kind}_{side}', 'canopy', (s*x, y, 0), (0, 0, s*a), [(kind, 0 if s > 0 else -WIDE[k], 0, -DEEP/2, WIDE[k], 2, DEEP)]))
        ends.append((x + WIDE[k]*math.cos(a), y + WIDE[k]*math.sin(a)))
    for i, (x, y) in enumerate(ends):
        for s in (1, -1):
            for z in (1, -1): parts.append(line(f'line_{i}{"l" if s > 0 else "r"}{"b" if z > 0 else "f"}', (s*5, 0, 0), (s*(x - .5), y + 2, z*(DEEP/2 - 1))))
    return (128, 256, [(n, p, tuple(round(v, 3) for v in at), tuple(round(v, 4) for v in turn), boxes) for n, p, at, turn, boxes in parts])
SHAPE = shape()
mix = lambda c, d, f: tuple(int(a*(1 - f) + b*f) for a, b in zip(c, d))
def canopy(c):
    tw, th, parts = SHAPE; rnd, img = random.Random(7), Image.new('RGBA', (tw, th))
    for (part, w, h, d), (u, v) in pack(parts, tw, th).items():
        for side, (x0, y0, fw, fh) in faces(u, v, w, h, d).items():
            for j in range(int(fh)):
                for i in range(int(fw)):
                    k = mix(c, (255, 255, 255), .5) if part == 'side' else c
                    if part == 'side' and min(c) > 200: k = (196, 202, 206)
                    if side in ('up', 'down') and (i in (0, fw - 1) or j in (0, fh - 1) or j % 11 == 10): k = mix(k, (0, 0, 0), .16)
                    if side == 'down': k = mix(k, (0, 0, 0), .12)
                    if part == 'line': k = (206, 198, 176)
                    img.putpixel((int(x0) + i, int(y0) + j), noise(rnd, k, 4))
    return img
def worn(c):
    """The backpack with the rolled-up canopy on top in its color."""
    tw, th, parts = WORN; img = G.paint_pack().copy()
    for (part, w, h, d), (u, v) in pack(parts, tw, th).items():
        if part != 'roll': continue
        for side, (x0, y0, fw, fh) in faces(u, v, w, h, d).items():
            for j in range(int(fh)):
                for i in range(int(fw)):
                    k = c if side == 'up' else mix(c, (0, 0, 0), .1*j)
                    if side in ('east', 'west'): k = mix(c, (0, 0, 0), .3 if (i, j) == (1, 1) else .1)
                    elif i in (2, fw - 3): k = (74, 38, 20)
                    img.putpixel((int(x0) + i, int(y0) + j), (*k, 255))
    return img
def icon(c):
    img = G.ICONS['backpack'].copy(); d = A.ImageDraw.Draw(img)
    d.rectangle([3, 1, 12, 3], fill=(*c, 255)); d.line([(3, 1), (11, 1)], fill=(*mix(c, (255, 255, 255), .35), 255)); d.line([(4, 3), (12, 3)], fill=(*mix(c, (0, 0, 0), .3), 255))
    for x in (5, 10): d.line([(x, 1), (x, 3)], fill=(74, 38, 20, 255))
    return img
def main():
    r, w, l, h = '#b23428', '#ece8dc', '#b9ae90', '#8a4a26'
    picture(A.part(('polygon', [(1, 7), (2, 4), (5, 1), (10, 1), (13, 4), (14, 7)], w), ('polygon', [(4, 7), (5, 2), (6, 1), (6, 7)], r), ('polygon', [(9, 7), (9, 1), (10, 2), (11, 7)], r), ('line', [(1, 8), (6, 13)], l), ('line', [(14, 8), (9, 13)], l), ('line', [(5, 8), (7, 13)], l), ('line', [(10, 8), (8, 13)], l), ('rectangle', [6, 12, 9, 14], h)),
        ASSETS/'textures/item/parachute.png', RP/'textures/items/ls_parachute.png')
    for n, c in COLORS.items():
        picture(canopy(c), ASSETS/f'textures/entity/parachute/{n}.png', RP/f'textures/entity/parachute/{n}.png')
        picture(worn(c), ASSETS/f'textures/entity/parachute/pack_{n}.png', RP/f'textures/entity/parachute/pack_{n}.png')
        picture(icon(c), ASSETS/f'textures/item/parachute_backpack_{n}.png', RP/f'textures/items/ls_parachute_backpack_{n}.png')
        write(ASSETS/f'models/item/parachute_backpack_{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/parachute_backpack_{n}'}})
    # Java
    G.java_shapes([('canopy', SHAPE)], 'ParachuteShapes', 'gen_parachute')
    m = lambda n: {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}
    write(ASSETS/'items/backpack.json', {'model': {'type': 'minecraft:select', 'property': 'minecraft:component', 'component': 'minecraft:base_color', 'cases': [{'when': n, 'model': m(f'parachute_backpack_{n}')} for n in COLORS], 'fallback': m('backpack')}})
    write(ASSETS/'items/parachute.json', {'model': m('parachute')}); write(ASSETS/'models/item/parachute.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'living_seasons:item/parachute'}})
    rows = ['WWW', 'S S', ' L ']; keys = {'W': ('#minecraft:wool', '#minecraft:wool'), 'S': ('minecraft:string',)*2, 'L': ('minecraft:leather',)*2}
    write(LS/'recipe/parachute.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': rows, 'key': {k: v[0] for k, v in keys.items()}, 'result': {'count': 1, 'id': 'living_seasons:parachute'}})
    write(LS/'advancement/recipes/parachute.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': 'living_seasons:backpack'}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': 'living_seasons:parachute'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': ['living_seasons:parachute']}})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({'item.living_seasons.parachute': 'Parachute', 'item.living_seasons.parachute_backpack': 'Parachute Backpack', 'entity.living_seasons.parachute': 'Parachute', **{f'living_seasons.parachute.{k}': v for k, v in WORDS.items()}}))
    # Bedrock
    write(BP/'scripts/chutewords.js', '/** Written by tools/gen_parachute.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n/** In the order of ls:color, from 1. */\nexport const COLORS = ' + json.dumps(list(COLORS)) + ';\n')
    A.recipe('parachute', rows, keys, 'crafting_table')
    names = {'parachute': 'Parachute', **{f'parachute_backpack_{n}': n.replace('_', ' ').title() + ' Parachute Backpack' for n in COLORS}}
    for n in names: write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'equipment'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 1}}})
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in names}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'item.ls:{n}={t}\n' for n, t in names.items() if f'item.ls:{n}' not in have)).replace('\n', '\r\n').encode('utf-8'))
    # On Bedrock it is one with the backpack that is seen on somebody's back.
    tw, th, parts = SHAPE; uv, at, bones = pack(parts, tw, th), {}, []
    for n, parent, piv, turn, boxes in parts:
        p = at[n] = tuple(a + b for a, b in zip(at.get(parent, (0, 0, 0)), piv)); x, y, z = p[0] + SEAT[0], SEAT[1] - p[1], p[2] + SEAT[2]
        bones.append({'name': n, **({'parent': parent} if parent else {}), 'pivot': [num(x), num(y), num(z)] if parent else [0, 0, 0], **({'rotation': [num(math.degrees(a)) for a in turn]} if any(turn) else {}),
            'cubes': [{'origin': [num(x + b[1]), num(y - b[2] - b[5]), num(z + b[3])], 'size': [num(v) for v in b[4:7]], 'uv': list(uv[(b[0], *size(b))])} for b in boxes]})
    write(RP/'models/entity/ls_parachute.geo.json', {'format_version': '1.12.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ls.parachute', 'texture_width': tw, 'texture_height': th, 'visible_bounds_width': 8, 'visible_bounds_height': 12, 'visible_bounds_offset': [0, 2, 0]}, 'bones': bones}]})
    merge(RP/'models/entity/ls_backpack.geo.json', lambda d: d['minecraft:geometry'][0]['description'].update({'visible_bounds_width': 8, 'visible_bounds_height': 12, 'visible_bounds_offset': [0, 2, 0]}))
    def seen(d):
        c = d['minecraft:client_entity']['description']
        c['textures'] = {'default': 'textures/entity/ls_backpack', **{f'pack_{n}': f'textures/entity/parachute/pack_{n}' for n in COLORS}, **{n: f'textures/entity/parachute/{n}' for n in COLORS}}
        c['geometry']['canopy'] = 'geometry.ls.parachute'; c['animations']['opens'] = 'animation.ls.parachute.opens'
        pre = [l for l in c['scripts']['pre_animation'] if 'variable.open' not in l]
        c['scripts']['pre_animation'] = pre + ["variable.open = math.lerp(variable.open, q.property('ls:open') ? 1 : 0, math.min(1, q.delta_time * 7));"]; c['scripts']['initialize'] = ['variable.open = 0;']
        c['scripts']['animate'] = ['worn', 'opens']; c['render_controllers'] = ['controller.render.ls.backpack', {'controller.render.ls.parachute': "q.property('ls:open')"}]
    merge(RP/'entity/wild/backpack_worn.entity.json', seen)
    write(RP/'animations/ls_parachute.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.parachute.opens': {'loop': True, 'bones': {'canopy': {'rotation': [0, 'variable.missing', 0], 'scale': ['0.15 + variable.open * 0.85', '0.4 + variable.open * 0.6', '0.15 + variable.open * 0.85']}}}}})
    arr = lambda first, names: {'arrays': {'textures': {'Array.colors': [*first, *(f'Texture.{n}' for n in names)]}}, 'materials': [{'*': 'Material.default'}], 'textures': ["Array.colors[q.property('ls:color')]"]}
    write(RP/'render_controllers/ls_parachute.render_controllers.json', {'format_version': '1.8.0', 'render_controllers': {'controller.render.ls.backpack': {'geometry': 'Geometry.default', **arr(['Texture.default'], [f'pack_{n}' for n in COLORS])}, 'controller.render.ls.parachute': {'geometry': 'Geometry.canopy', **arr(['Texture.white'], COLORS)}}})
    merge(BP/'entities/wild/backpack_worn.json', lambda d: d['minecraft:entity']['description'].update({'properties': {'ls:open': {'type': 'bool', 'default': False, 'client_sync': True}, 'ls:color': {'type': 'int', 'range': [0, 16], 'default': 0, 'client_sync': True}}}))
if __name__ == '__main__': main()
