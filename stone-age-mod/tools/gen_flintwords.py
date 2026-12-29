"""Names, words, shapes and item groups of Flintfall for the Bedrock scripts, and the few items only Bedrock needs.
Run: python tools/gen_flintwords.py     (after gen_flintfall.py)"""
import json, re
from gen_flintfall import ROOT, BP, RP, ASSETS, DATA, ALL, ITEMS, WORDS, OWN, Image, write, bed, tag, merge

JAVA = ROOT/'java/src/main/java/dev/flintfall'
def shapes():
    text = (JAVA/'Patterns.java').read_text(encoding='utf-8'); by = {}
    for m in re.finditer(r'BY_MATERIAL\.put\("(\w+)", List\.of\((.*)\)\);', text):
        by[m[1]] = [[a, int(n), [x[2:-1] for x in re.findall(r'0x[0-9a-f]+L', ls)]] for a, n, ls in re.findall(r'new Pattern\("(\w+)",(\d+),new long\[\]\{([^}]*)\}\)', m[2])]
    return by, {k: v for k, v in re.findall(r' SHAPES\.put\("(\w+)",0x([0-9a-f]+)L\)', text)}
def main():
    by, sh = shapes(); path = BP/'scripts/flint/words.js'; js = lambda v: json.dumps(v, ensure_ascii=False)
    msg = {k.split('.', 2)[2]: v.replace('Right-click', 'Use it on').replace('sneak + right-click', 'sneak and use').replace('Sneak + right-click', 'Sneak and use it') for k, v in WORDS.items() if k.startswith('msg.flintfall.')}
    msg |= {'pan_fill': 'Use it on sand or gravel to fill the pan', 'pan_wet': 'Stand in water and hold use', 'can_empty': 'The watering can is empty. Use it on water to fill it.', 'gate_ready': 'The waygate hums. Touch it to travel.', 'welcome': 'The handbook shows how to make everything.', 'class_pick': 'Who were you before the cold?'}
    pick = lambda p: {k[len(p):]: v for k, v in WORDS.items() if k.startswith(p)}
    groups = {}
    for f in sorted((DATA/'flintfall/tags/item').rglob('*.json')):
        n = f.relative_to(DATA/'flintfall/tags/item').as_posix()[:-5]
        if n.startswith('repairs/'): continue
        groups[n] = sorted({bed(i) for i in tag('#flintfall:' + n) or [] if not i.startswith('#')})
    spears = {n: d['attack_damage'] for n, d in ITEMS.items() if d['class'] == 'Spear'}
    armor = {n: d['look'] for n, d in ITEMS.items() if 'slot' in d}
    cook = {}
    for f in (ROOT/'java/src/main/resources/data').rglob('recipe/**/*.json'):
        r = json.loads(f.read_text(encoding='utf-8'))
        if r.get('type') != 'minecraft:campfire_cooking': continue
        for i in [r['ingredient']] if isinstance(r['ingredient'], str) else r['ingredient']:
            for q in (tag(i) or []) if i.startswith('#') else [i]: cook[bed(q)] = [bed(r['result']['id']), r.get('cookingtime', 600), r['result'].get('count', 1)]
    for a in ('beef', 'porkchop', 'chicken', 'mutton', 'rabbit', 'cod', 'salmon'): cook.setdefault(f'minecraft:{a}', [f'minecraft:cooked_{a}', 600, 1])
    cook.setdefault('minecraft:potato', ['minecraft:baked_potato', 600, 1]); cook.setdefault('minecraft:kelp', ['minecraft:dried_kelp', 600, 1])
    path.write_text('// Made by tools/gen_flintwords.py.\n' + ''.join(f'export const {k} = {js(v)};\n' for k, v in {
        'SAME': {k: bed(v) for k, v in ALL['same'].items()}, 'MSG': msg, 'METAL': pick('metal.flintfall.'), 'FLUID': pick('fluid.flintfall.'), 'ROLE': pick('class.flintfall.'), 'NAMES': {n: WORDS.get(f'item.flintfall.{n}') or WORDS.get(f'block.flintfall.{n}') for n in ITEMS},
        'COOK': cook, 'BY_MATERIAL': by, 'SHAPES': sh, 'GROUPS': groups, 'SPEAR_DAMAGE': spears, 'ARMOR': armor}.items()), encoding='utf-8', newline='\n')
    # hot metal and a full crucible cannot lie in one pile with others, so they are items of their own here
    tex, words = {}, {}
    def one(n, src, name, heat):
        im = Image.open(src).convert('RGBA'); im = im.crop((0, 0, im.width, im.width))
        if heat:
            for x in range(im.width):
                for y in range(im.height):
                    r, g, b, a = im.getpixel((x, y)); v = (r + g + b)/765
                    if a: im.putpixel((x, y), (min(255, int(150 + 170*v)), int(40 + 190*v*v), int(10 + 90*v**3), a))
        to = RP/f'textures/items/flint/{n}.png'; im.save(to); tex[f'ff_{n}'] = {'textures': f'textures/items/flint/{n}'}; words[f'item.flintfall:{n}'] = name
        write(BP/f'items/flint/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'flintfall:{n}', 'menu_category': {'category': 'none'}}, 'components': {'minecraft:icon': f'ff_{n}', 'minecraft:display_name': {'value': f'item.flintfall:{n}'}, 'minecraft:max_stack_size': 1}}})
    I, L = ASSETS/'textures/item', ROOT/'java/src/main/resources/assets'
    for m in ('copper', 'bronze', 'bismuth_bronze', 'black_bronze', 'iron', 'steel', 'silver', 'gold', 'brass', 'electrum'):
        src = next((p for p in (I/f'{m}_ingot.png', L/f'living_seasons/textures/item/{m}_ingot.png') if p.exists()), I/'bismuth_bronze_ingot.png')
        one(f'hot_{m}_ingot', src, f'Hot {WORDS[f"metal.flintfall.{m}"].title()} Ingot', True)
    for m in ('iron_bloom', 'blister_steel'): one(f'hot_{m}', I/f'{m}.png', f'Hot {WORDS[f"item.flintfall.{m}"]}', True)
    one('full_crucible', next(p for p in (L/'living_seasons/textures/item/clay_crucible.png', I/'crucible.png') if p.exists()), 'Crucible', False)
    merge(RP/'textures/item_texture.json', tex, 'ff_hot_') if False else None
    # A carved block keeps its shape, so it cannot be piled up.
    write(BP/'items/flint/chiseled_block.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': 'flintfall:chiseled_block', 'menu_category': {'category': 'none'}}, 'components': {'minecraft:icon': 'ff_chisel_block', 'minecraft:display_name': {'value': 'tile.flintfall:chiseled_block.name'}, 'minecraft:max_stack_size': 1, 'minecraft:block_placer': {'block': 'flintfall:chiseled_block', 'replace_block_item': True}}}})
    im = Image.new('RGBA', (16, 16)); px = im.load()
    for x in range(2, 14):
        for y in range(2, 14):
            if not (x > 7 and y < 8): v = 150 - (x*5 + y*3) % 4*9 - (30 if x == 13 or y == 13 else 0); px[x, y] = (v, v, v, 255)
    im.save(RP/'textures/items/flint/chisel_block.png'); tex['ff_chisel_block'] = {'textures': 'textures/items/flint/chisel_block'}
    # The maps of the treasure hunters: old paper with a mark on it.
    for n, name, c in (('vault_map', 'Map to a Vault', (150, 70, 40)), ('loom_map', 'Map to a Loom Hall', (70, 130, 170))):
        im = Image.new('RGBA', (16, 16)); px = im.load()
        for x in range(1, 15):
            for y in range(2, 14):
                if (x, y) in ((1, 2), (14, 2), (1, 13), (14, 13)): continue
                e = x in (1, 14) or y in (2, 13); px[x, y] = (150, 122, 78, 255) if e else (222, 200, 150, 255) if (x*7 + y*5) % 9 else (205, 180, 128, 255)
        for x, y in ((3, 10), (4, 9), (5, 9), (6, 8), (8, 7), (9, 6)): px[x, y] = (110, 86, 54, 255)
        for d in range(-1, 2): px[11 + d, 5 + d] = px[11 - d, 5 + d] = (*c, 255)
        src = BP.parents[1]/'tools'/f'{n}.png'; im.save(src); one(n, src, name, False); src.unlink()
    p = RP/'textures/item_texture.json'; j = json.loads(p.read_text(encoding='utf-8')); j['texture_data'] |= tex; write(p, j)
    p = RP/'texts/en_US.lang'; t = p.read_text(encoding='utf-8').splitlines(); t = [x for x in t if x.split('=')[0] not in words] + [f'{k}={v}' for k, v in words.items()]; p.write_text('\n'.join(t) + '\n', encoding='utf-8', newline='\n')
    print(len(by), 'materials', len(sh), 'shapes', len(groups), 'groups', len(tex), 'items')
if __name__ == '__main__': main()
