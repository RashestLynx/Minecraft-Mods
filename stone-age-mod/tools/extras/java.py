"""Writes the pictures, shapes, recipes and names for Java. python tools/extras/java.py"""
# OUT OF DATE since the weapons 1.2.0 merge: running this overwrites newer files with older ones. Do not run it as it is.
import json, math, os, sys
import numpy as np
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import art, data as D

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = ROOT + '/java/src/main/resources/'
AS, DA = RES + 'assets/living_seasons/', RES + 'data/living_seasons/'
ID = D.ls


def wr(path, o):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf8', newline='\n') as f:
        f.write(json.dumps(o, indent='\t' if path.endswith('mineable/pickaxe.json') else 2, ensure_ascii=False) + '\n')


def pic(im, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path)


def model(n, **more):
    wr(AS + f'models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': ID('item/' + n)}, **more})


def item(n, m=None):
    wr(AS + f'items/{n}.json', m if m and 'model' in m else {'model': {'type': 'minecraft:model', 'model': m['m'] if m else ID('item/' + n)}})


def turn(x, y, z):
    x, y, z = map(math.radians, (x, y, z))
    X = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    Y = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    Z = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return X @ Y @ Z


def held(whole, grip=4.5):
    """A sword's pose, for something of another size: the hand stays where the handle is."""
    out, g0, g = {}, np.array([-4.5, -4.5, 0]), np.array([-grip, -grip, 0])
    for how, rot, at, s in (('thirdperson_righthand', (0, -90, 55), (0, 4, .5), .85), ('thirdperson_lefthand', (0, 90, -55), (0, 4, .5), .85), ('firstperson_righthand', (0, -90, 25), (1.13, 3.2, 1.13), .68), ('firstperson_lefthand', (0, 90, -25), (1.13, 3.2, 1.13), .68)):
        # In the first person a big one would hide half the world.
        size = whole ** .5 if how[0] == 'f' and whole > 1 else whole
        t = np.array(at) + turn(*rot) @ (g0 * s) - turn(*rot) @ (g * s * size)
        out[how] = {'rotation': list(rot), 'translation': [round(float(v), 3) for v in t], 'scale': [round(s * size, 3)] * 3}
    return out


def level(box, grip, size=1.25):
    """Held like a gun. The picture is 80 wide; box and grip in its pixels."""
    N, r = 80, lambda *a: [round(v, 3) for v in a]
    gx, gy = grip[0] * 16 / N - 8, 8 - grip[1] * 16 / N
    long, high = box[2] - box[0], box[3] - box[1]
    g = min(2.2, 1.02 * N / ((long + high) / 2 ** .5))
    cx, cy = (box[0] + box[2]) / 2 * 16 / N - 8, 8 - (box[1] + box[3]) / 2 * 16 / N
    q = .5 ** .5
    s, f = 1.45 * size, 1.15 * size
    third, first = r(0, .5 - gy * s, 1.5 + gx * s), r(-1, 2.2 - gy * f, .5 + gx * f)
    return {'gui': {'rotation': [0, 0, 45], 'translation': r(-(cx * q - cy * q) * g, -(cx * q + cy * q) * g, 0), 'scale': r(g, g, 1)}, 'fixed': {'rotation': [0, 180, 0], 'translation': r(cx * 1.2, -cy * 1.2, 0), 'scale': r(1.2, 1.2, 1)},
        'ground': {'translation': r(-cx * .8, 3 - cy * .8, 0), 'scale': [.8, .8, .8]},
        'thirdperson_righthand': {'rotation': [0, 90, 0], 'translation': third, 'scale': r(s, s, s)}, 'thirdperson_lefthand': {'rotation': [0, -90, 0], 'translation': third, 'scale': r(s, s, s)},
        'firstperson_righthand': {'rotation': [0, 90, 0], 'translation': first, 'scale': r(f, f, f)}, 'firstperson_lefthand': {'rotation': [0, -90, 0], 'translation': first, 'scale': r(f, f, f)}}


SIZE = dict(combat_knife=(.8, 3.6), machete=(1.1, 4.8), katana=(1.5, 5.4), battle_axe=(1.35, 5), war_hammer=(1.3, 5), spiked_bat=(1.2, 5.6), throwing_knife=(.75, 3.4), nuclear_missile=(1.5, 1), launcher_rocket=(1, 2))
GRIP = dict(rocket_launcher=(32, 37), grenade_launcher=(19, 35), flamethrower=(23, 34), chainsaw=(6, 35))


def big(p):
    z = Image.new('RGBA', (80, 80))
    z.paste(p.image(), (8, 8))
    return z


def shape(n, name=None):
    e = []
    for a, b, t in D.SHAPES[n]:
        w, h, d = (b[i] - a[i] for i in range(3))
        fit = lambda v, l: [min(max(0, v), max(0, 16 - l)), min(16, min(max(0, v), max(0, 16 - l)) + l)]
        (u0, u1), (v0, v1), (z0, z1) = fit(a[0], w), fit(16 - b[1], h), fit(a[2], d)
        uv = dict(north=[u0, v0, u1, v1], south=[u0, v0, u1, v1], west=[z0, v0, z1, v1], east=[z0, v0, z1, v1], up=[u0, z0, u1, z1], down=[u0, z0, u1, z1])
        e.append({'from': list(a), 'to': list(b), 'faces': {k: {'uv': [round(q, 3) for q in v], 'texture': '#' + t} for k, v in uv.items()}})
    used = sorted({t for *_, t in D.SHAPES[n]})
    o = {'parent': 'minecraft:block/block', 'textures': {**{t: ID('block/' + t) for t in used}, 'particle': ID('block/' + used[0])}, 'elements': e}
    if n == 'giant_nuke': o['display'] = {'gui': {'rotation': [30, 225, 0], 'translation': [0, -2.5, 0], 'scale': [.4, .4, .4]}, 'fixed': {'scale': [.4, .4, .4]}, 'ground': {'translation': [0, 3, 0], 'scale': [.25, .25, .25]}}
    if n in ('land_mine', 'mini_nuke'): o['display'] = {'gui': {'rotation': [40, 225, 0], 'translation': [0, 3 if n != 'mini_nuke' else 2, 0], 'scale': [.8, .8, .8]}}
    wr(AS + f'models/block/{n}.json', o)


def unlock(n, thing):
    wr(DA + f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': thing}]}, 'trigger': 'minecraft:inventory_changed'}, 'has_the_recipe': {'conditions': {'recipe': ID(n)}, 'trigger': 'minecraft:recipe_unlocked'}},
        'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [ID(n)]}})


if __name__ == '__main__':
    every = {**art.WEAPONS, **art.MORE, **art.BOMBS, **art.BAGS}
    for n, p in every.items():
        if p.n == 64:
            im = big(p)
            pic(im, AS + f'textures/item/{n}.png')
            g = GRIP[n.replace('_empty', '').replace('_on', '')]
            full = big(every[n.replace('_empty', '').replace('_on', '')])
            model(n, display=level(full.getbbox(), (g[0] + 8, g[1] + 8), .95 if n.startswith('chainsaw') else 1.25))
            continue
        pic(p.image(), AS + f'textures/item/{n}.png')
        if n.startswith('compound_bow'):
            b = dict(thirdperson_righthand=([-80, 260, -40], [-1, -2, 2.5], .95), thirdperson_lefthand=([-80, -280, 40], [-1, -2, 2.5], .95), firstperson_righthand=([0, -90, 25], [1.13, 3.2, 1.13], .72), firstperson_lefthand=([0, 90, -25], [1.13, 3.2, 1.13], .72))
            model(n, display={k: {'rotation': r, 'translation': t, 'scale': [s] * 3} for k, (r, t, s) in b.items()})
        elif n in SIZE: model(n, display=held(*SIZE[n]))
        else: model(n)
    for n in {**art.WEAPONS, **art.BOMBS, **art.BAGS}: item(n)
    m = lambda n: {'type': 'minecraft:model', 'model': ID('item/' + n)}
    item('compound_bow', {'model': {'type': 'minecraft:condition', 'property': 'minecraft:using_item', 'on_false': m('compound_bow'), 'on_true': {'type': 'minecraft:range_dispatch', 'property': 'minecraft:use_duration', 'scale': .05,
        'entries': [{'threshold': .65, 'model': m('compound_bow_pulling_1')}, {'threshold': .9, 'model': m('compound_bow_pulling_2')}], 'fallback': m('compound_bow_pulling_0')}}})
    item('rocket_launcher', {'model': {'type': 'minecraft:condition', 'property': 'minecraft:has_component', 'component': 'living_seasons:empty', 'on_true': m('rocket_launcher_empty'), 'on_false': m('rocket_launcher')}})
    # blocks
    im = Image.new('RGBA', (16, 16))
    import random
    r = random.Random(4)
    for x in range(16):
        for y in range(16): im.putpixel((x, y), art.PAL['tan'][3 if y in (0, 1) else 1 if y == 15 or x in (0, 15) else r.choice((2, 2, 2, 3))] + (255,))
    pic(im, AS + 'textures/block/x_putty.png')
    for n in D.SHAPES: shape(n)
    b = lambda n, **k: {'model': ID('block/' + n), **k}
    for n in ('mini_nuke', 'neutron_bomb', 'giant_nuke'):
        wr(AS + f'blockstates/{n}.json', {'variants': {f'facing={f}': b(n, **({'y': y} if y else {})) for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}})
    for n in ('land_mine', 'remote_bomb'): wr(AS + f'blockstates/{n}.json', {'variants': {'': b(n)}})
    for n in D.BLOCK_NAMES:
        item(n, {'m': ID('block/' + n)})
        wr(DA + f'loot_table/blocks/{n}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': ID(n)}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    p = RES + 'data/minecraft/tags/block/mineable/pickaxe.json'
    o = json.load(open(p, encoding='utf8'))
    o['values'] += [ID(n) for n in D.BLOCK_NAMES if ID(n) not in o['values']]
    wr(p, o)
    # recipes
    for n, (pat, key, k, where) in D.SHAPED.items():
        wr(DA + f'recipe/{n}.json', {'type': {'table': 'minecraft:crafting_shaped', 'gunsmith': ID('gunsmithing'), 'bag': ID('bag')}[where], 'category': 'misc' if where != 'table' or n in D.BLOCK_NAMES or n in D.BOMBS_ else 'equipment', 'pattern': pat, 'key': key, 'result': {'count': k, 'id': ID(n)}})
        if where != 'gunsmith': unlock(n, next(v for v in key.values() if not v.startswith('#') and v not in (D.L, D.G)) if any(not v.startswith('#') and v not in (D.L, D.G) for v in key.values()) else D.L)
    for n, (what, k) in D.SHAPELESS.items():
        wr(DA + f'recipe/{n}.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': what, 'result': {'count': k, 'id': ID(n)}})
        unlock(n, what[0])
    # The Gunsmith Table shows no recipes, so the ones for it are in the book.
    p = DA + 'recipe/gun_handbook.json'
    o = json.load(open(p, encoding='utf8'))
    pages = o['result']['components']['minecraft:written_book_content']['pages']
    short = lambda q: q if isinstance(q, str) else ''
    names = [n for n, r in D.SHAPED.items() if r[3] == 'gunsmith']
    pages[:] = [q for q in pages if short(q).split('\n')[0].split(' (')[0] not in [D.NAMES[n] for n in names]]
    for n in names:
        rows, key, k, _ = D.SHAPED[n]
        word = lambda c: '-' if c == ' ' else key[c].split(':')[1].replace('_ingot', '').replace('_', ' ')
        pages.append(D.NAMES[n] + (f' ({k})' if k > 1 else '') + '\n\n' + '\n'.join(f"{('Top', 'Middle', 'Bottom')[i]}: {', '.join(word(c) for c in r)}" for i, r in enumerate(rows)) + f'\n\n{D.TIPS[n]}.')
    wr(p, o)
    lang = {**{'item.living_seasons.' + n: v for n, v in D.NAMES.items()}, **{'block.living_seasons.' + n: v for n, v in D.BLOCK_NAMES.items()}, **{'living_seasons.tip.' + n: v for n, v in D.TIPS.items()},
        'itemGroup.living_seasons.arms': 'Stone Age Mod: Weapons and Bombs', 'living_seasons.needs': 'Needs %s', 'living_seasons.missile.close': 'Too close. Aim at least %s blocks away.', 'living_seasons.missile.nothing': 'Look at the place where it should land.', 'living_seasons.missile.off': 'Launched. %s blocks.',
        'living_seasons.remote.placed': 'Use the Detonator to set it off.', 'living_seasons.remote.none': 'None of your Remote Bombs are in reach.', 'entity.living_seasons.thrown_bomb': 'Bomb', 'entity.living_seasons.thrown_knife': 'Throwing Knife', 'entity.living_seasons.missile': 'Nuclear Missile'}
    p = AS + 'lang/en_us.json'
    o = json.load(open(p, encoding='utf8'))
    o.update(lang)
    wr(p, o)
    print('Java:', len(every), 'pictures,', len(D.SHAPED) + len(D.SHAPELESS), 'recipes')
