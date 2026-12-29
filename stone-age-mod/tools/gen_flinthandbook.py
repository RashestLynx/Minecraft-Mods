"""The pages of the Flintfall handbook for the Bedrock scripts: crafting recipes, pictures, tips and names.
Run: python tools/gen_flinthandbook.py     (last of the Flintfall generators)"""
import json, re
from gen_flintfall import BP, RP, ALL, ITEMS, WORDS, bed

def load(p): return json.loads(re.sub(r'^\s*//.*$', '', p.read_text(encoding='utf-8'), flags=re.M))
def ident(i):
    if isinstance(i, str): return i
    return '#' + i['tag'] if 'tag' in i else i['item']
def ways():
    out = {}
    for f in sorted((BP/'recipes').rglob('*.json')):
        d = load(f); ours = 'flint' in f.relative_to(BP/'recipes').parts
        for kind in ('minecraft:recipe_shaped', 'minecraft:recipe_shapeless'):
            r = d.get(kind)
            if not r or not {'crafting_table', 'stonecutter'} & set(r['tags']): continue
            res = r['result'][0] if isinstance(r['result'], list) else r['result']; to, n = ident(res), res.get('count', 1) if isinstance(res, dict) else 1
            if not ours and to not in SAME: continue
            if kind.endswith('shaped'): way = [n, r['pattern'], {k: [ident(v)] for k, v in r['key'].items()}]
            else:
                need = {}
                for i in r['ingredients']: need[ident(i)] = need.get(ident(i), 0) + (i.get('count', 1) if isinstance(i, dict) else 1)
                way = [n, list(need.values()), {str(k): [i] for k, i in enumerate(need)}]
            add(out.setdefault(to, []), way)
    return out
def add(all, way):
    """Recipes that differ in one thing only are one page with a choice."""
    for w in all:
        if w[0] == way[0] and w[1] == way[1] and w[2].keys() == way[2].keys():
            other = [k for k in w[2] if not set(way[2][k]) <= set(w[2][k])]
            if len(other) <= 1 and all_same(w, way, other):
                for k in other: w[2][k] += way[2][k]
                return
    all.append(way)
def all_same(a, b, but): return all(k in but or a[2][k] == b[2][k] or set(b[2][k]) <= set(a[2][k]) for k in a[2])

SAME = {bed(v) for v in ALL['same'].values()}
def pictures():
    items = {k: v['textures'] for k, v in load(RP/'textures/item_texture.json')['texture_data'].items()}
    land = {k: v['textures'] for k, v in load(RP/'textures/terrain_texture.json')['texture_data'].items()}
    path = lambda t: path(t[0]) if isinstance(t, list) else t['path'] if isinstance(t, dict) else t
    out = {}
    for f in (BP/'items').rglob('*.json'):
        i = load(f)['minecraft:item']; icon = i['components'].get('minecraft:icon')
        icon = icon if isinstance(icon, str) else (icon or {}).get('textures', {}).get('default') if icon else None
        if icon in items: out[i['description']['identifier']] = path(items[icon])
    for f in (BP/'blocks').rglob('*.json'):
        b = load(f)['minecraft:block']; m = b['components'].get('minecraft:material_instances') or {}
        t = next((v['texture'] for k, v in m.items() if isinstance(v, dict) and 'texture' in v), None)
        if t in land: out.setdefault(b['description']['identifier'], path(land[t]))
    return out
def main():
    made = ways(); pics = pictures(); lang = dict(l.split('=', 1) for l in (RP/'texts/en_US.lang').read_text(encoding='utf-8').splitlines() if '=' in l and not l.startswith('#'))
    pages = sorted({f'flintfall:{n}' for n, d in ITEMS.items() if d['class'] != 'SpawnEggItem' and n not in ALL['same'] and n != 'chiseled_block'} | {i for i in SAME if 'spawn_egg' not in i})
    names = {}
    for i in {*pages, *made, *(x for w in made.values() for y in w for v in y[2].values() for x in v)}:
        if i.startswith('#') or i.startswith('flintfall:'): continue
        n = lang.get(f'item.{i}') or lang.get(f'item.{i}.name') or lang.get(f'tile.{i}.name')
        if n: names[i] = n.split('\t')[0].strip()
    pick = lambda p: {k[len(p):]: v.replace('Right-click', 'Use it on').replace('right-click', 'use it on').replace('empty hand', 'bare hand') for k, v in WORDS.items() if k.startswith(p)}
    found = {bed(ALL['same'].get(k, f'flintfall:{k}' if k in ITEMS else f'ls:{k}')): v.replace('Use it on ripe', 'Touch ripe') for k, v in pick('handbook.flintfall.found.').items()}
    kinds = {k: [v, pick('handbook.flintfall.how.')[k]] for k, v in pick('handbook.flintfall.kind.').items()}
    js = lambda v: json.dumps(v, ensure_ascii=False, separators=(',', ':'))
    (BP/'scripts/flint/pages.js').write_text('// Made by tools/gen_flinthandbook.py.\n' + ''.join(f'export const {k} = {js(v)};\n' for k, v in {'PAGES': pages, 'CRAFT': made, 'PICTURE': {i: pics[i] for i in pages if i in pics}, 'NAMED': names, 'FOUND': found, 'KIND': kinds}.items()), encoding='utf-8', newline='\n')
    print(len(pages), 'pages', sum(map(len, made.values())), 'recipes;', 'no picture:', [i for i in pages if i not in pics])
if __name__ == '__main__': main()
