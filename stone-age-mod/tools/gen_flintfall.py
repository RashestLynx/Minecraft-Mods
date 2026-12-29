"""Everything of Flintfall for Bedrock, made out of what the Java side has: items, blocks, recipes, loot, words and pictures.
Run: python tools/gen_flintfall.py     (needs Pillow; run gen_beasts.py and gen_ferals.py first)
flintfall.json holds the numbers of every item and block, written out by the Java game itself."""
import itertools, json, shutil
from gen_beasts import ROOT, BP, RP, Image, write, merge, num

ASSETS, DATA = ROOT/'java/src/main/resources/assets/flintfall', ROOT/'java/src/main/resources/data'
ALL = json.loads((ROOT/'tools/flintfall.json').read_text())
ITEMS, BLOCKS = ALL['items'], ALL['blocks']
WORDS = json.loads((ASSETS/'lang/en_us.json').read_text(encoding='utf-8'))
FF, load = 'flintfall:', lambda p: json.loads(p.read_text(encoding='utf-8'))
def fresh(*paths):
    for p in paths: shutil.rmtree(p, ignore_errors=True)

# ---------------------------------------------------------------- names that differ between the games
NAMES = {'living_seasons': 'ls', 'living_furniture': 'lf'}
VANILLA = {'bricks': 'brick_block', 'yellow_bed': ('bed', 4), 'melon': 'melon_block'}
def bed(i):
    """The Bedrock id of a Java item."""
    ns, n = i.split(':')
    if ns == 'minecraft': v = VANILLA.get(n, n); return f'minecraft:{v if isinstance(v, str) else v[0]}'
    return f'{NAMES.get(ns, ns)}:{n}'
def stack(i, count=None):
    v = VANILLA.get(i.split(':')[1]) if i.startswith('minecraft:') else None
    return {'item': bed(i), **({'data': v[1]} if isinstance(v, tuple) else {}), **({'count': count} if count and count > 1 else {})}
WOODS = ['oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'mangrove', 'cherry']
def tag(t):
    """What is in a Java item tag, as Java ids; None when Bedrock has the same tag."""
    ns, n = t[1:].split(':')
    if t in ('#minecraft:planks', '#minecraft:logs', '#minecraft:wool', '#minecraft:wooden_slabs', '#minecraft:stone_crafting_materials'): return None
    if n == 'small_flowers': return [f'minecraft:{f}' for f in ('dandelion', 'poppy', 'blue_orchid', 'allium', 'azure_bluet', 'red_tulip', 'orange_tulip', 'white_tulip', 'pink_tulip', 'oxeye_daisy', 'cornflower', 'lily_of_the_valley', 'wither_rose', 'torchflower')]
    if n.endswith(('_logs', '_stems')): w, k = n.rsplit('_', 1); a, b = ('log', 'wood') if k == 'logs' else ('stem', 'hyphae'); return [f'minecraft:{p}{w}_{q}' for p in ('', 'stripped_') for q in (a, b)]
    out = []
    for v in load(DATA/ns/f'tags/item/{n}.json')['values']:
        v = v if isinstance(v, str) else v['id']; out += (tag(v) or [v]) if v.startswith('#') else [v]
    return out
OWN = {}   # item -> Bedrock tags it carries
for f in (DATA/'flintfall/tags/item').rglob('*.json'):
    n = 'flintfall:' + f.relative_to(DATA/'flintfall/tags/item').as_posix()[:-5]
    for v in tag('#' + n) or []: OWN.setdefault(v, []).append(n)

# ---------------------------------------------------------------- pictures
VT = {'stripped_oak_log': 'stripped_oak_log', 'white_wool': 'wool_colored_white', 'barrel_side': 'barrel_side', 'barrel_bottom': 'barrel_bottom', 'spruce_planks': 'planks_spruce', 'bricks': 'brick', 'coal_block': 'coal_block', 'stone': 'stone', 'cobblestone': 'cobblestone',
    'oak_log': 'log_oak', 'oak_log_top': 'log_oak_top', 'glass': 'glass', 'moss_block': 'moss_block', 'hay_block_top': 'hay_block_top', 'orange_wool': 'wool_colored_orange', 'dark_oak_planks': 'planks_big_oak', 'clay': 'clay'}
ATLAS = {'campfire_fire': 'campfire_fire', 'magma': 'magma'}   # these move, so the game's own entry is used
terrain, itemtex, clear = {'ffb_sack': 'textures/blocks/flint/sack'}, {}, {}
def texture(t):
    """The name in the atlas for a texture of a Java block model."""
    ns, n = t.split(':') if ':' in t else ('minecraft', t); n = n.split('/')[-1]
    if ns == 'minecraft':
        if n in ATLAS: clear[n] = n == 'campfire_fire'; return ATLAS[n]
        key = f'ffv_{n}'; terrain[key] = f'textures/blocks/{VT[n]}'; clear[key] = n == 'glass'; return key
    key = f'ffb_{n}'
    if key not in terrain:
        img = Image.open(ASSETS/f'textures/block/{n}.png').convert('RGBA'); to = RP/f'textures/blocks/flint/{n}.png'; to.parent.mkdir(parents=True, exist_ok=True); img.save(to)
        terrain[key] = f'textures/blocks/flint/{n}'; a = img.getchannel('A').getextrema()[0]; clear[key] = a < 255
        clear[key] = 'blend' if any(0 < q < 255 for q in img.getchannel('A').getdata()) else a < 255
    return key
def icon(n):
    d = load(ASSETS/f'items/{n}.json')['model']
    while d['type'] != 'minecraft:model': d = d.get('on_false') or d.get('fallback')
    m = d['model']; q = load(ASSETS/f'models/{m.split(":")[1]}.json') if m.startswith(FF) else {}
    t = q.get('textures', {}).get('layer0')
    if not t: return None
    ns, p = t.split(':'); key = f'ff_{n}'
    if ns == 'minecraft': itemtex[key] = f'textures/items/{p.split("/")[-1]}'
    else:
        to = RP/f'textures/items/flint/{n}.png'; to.parent.mkdir(parents=True, exist_ok=True); Image.open(ASSETS/f'textures/{p}.png').convert('RGBA').save(to); itemtex[key] = f'textures/items/flint/{n}'
    return key

# ---------------------------------------------------------------- items
TIER = {'wooden': 'wooden', 'stone': 'stone', 'copper': 'copper', 'iron': 'iron', 'diamond': 'diamond', 'gold': 'golden'}
DIG = {'pickaxe': "'stone','metal','stone_pick_diggable','minecraft:is_pickaxe_item_destructible'", 'axe': "'wood','log','minecraft:is_axe_item_destructible'",
    'shovel': "'dirt','sand','gravel','grass','snow','minecraft:is_shovel_item_destructible'", 'hoe': "'minecraft:is_hoe_item_destructible'"}
SLOT = {'head': ('slot.armor.head', 'armor_head', 'helmet'), 'chest': ('slot.armor.chest', 'armor_torso', 'chestplate'), 'legs': ('slot.armor.legs', 'armor_legs', 'leggings'), 'feet': ('slot.armor.feet', 'armor_feet', 'boots')}
WARM = ('fur', 'wool', 'thread')
PLANTS = {**{f'{c}_seeds': f'{c}_crop' for c in ('onion', 'cabbage', 'turnip', 'parsnip', 'rye', 'soybean', 'spelt', 'peanut', 'amaranth', 'fennel')}, 'flax_seeds': 'flax', 'blueberries': 'blueberries_bush', 'cranberries': 'cranberries_bush'}
HELD_BLOCKS = set()
def shield(n):
    """The Java shields are models; here they are drawn from the front."""
    im = Image.new('RGBA', (16, 16)); px = im.load(); wood, rim = ((114, 84, 48), (99, 72, 40), (122, 91, 54)), ((92, 66, 36) if n.startswith('wooden') else (150, 152, 156))
    for x in range(2, 14):
        for y in range(1, 15):
            if (x in (2, 13) and y in (1, 13, 14)) or (y == 14 and x in (3, 12)): continue
            edge = x in (2, 13) or y in (1, 14); c = rim if edge else (84, 60, 33) if x % 4 == 1 else wood[(x*3 + y*5) % 3]
            if n.startswith('banded') and not edge and y in (4, 10): c = (176, 178, 182) if y == 4 else (138, 140, 146)
            px[x, y] = (*c, 255)
    for x in range(6, 10):
        for y in range(6, 9): px[x, y] = ((196, 198, 202) if y == 6 else (160, 162, 168) if y == 7 else (118, 120, 126)) + (255,)
    to = RP/f'textures/items/flint/{n}.png'; to.parent.mkdir(parents=True, exist_ok=True); im.save(to); itemtex[f'ff_{n}'] = f'textures/items/flint/{n}'
    return f'ff_{n}'
def item(n, d):
    pic = icon(n) or (shield(n) if n.endswith('_shield') else None)
    if d['class'] == 'SpawnEggItem': return
    block = n if n in BLOCKS else PLANTS.get(n)
    if n in BLOCKS and not pic: return   # the game draws the block itself
    HELD_BLOCKS.add(n) if n in BLOCKS else None
    c = {'minecraft:icon': pic, 'minecraft:display_name': {'value': f'tile.{FF}{n}.name' if n in BLOCKS else f'item.{FF}{n}'}, 'minecraft:max_stack_size': d.get('stack', 64)}
    tags, cat = list(OWN.get(FF + n, [])), 'equipment' if 'durability' in d else 'nature' if 'food' in d or block and n not in BLOCKS else 'items'
    if block: c['minecraft:block_placer'] = {'block': FF + block, **({'replace_block_item': True} if n in BLOCKS else {})}
    if n in PLANTS and 'bush' not in PLANTS[n]: c['minecraft:block_placer']['use_on'] = ['minecraft:farmland']
    if 'food' in d:
        f, sat, always = d['food']; drink = d['class'] == 'Drink' or n.endswith('_jug')
        c |= {'minecraft:food': {'nutrition': f, 'saturation_modifier': num(round(sat/f/2, 3)), 'can_always_eat': always, **({'using_converts_to': bed(d['left'])} if 'left' in d else {})}, 'minecraft:use_animation': 'drink' if drink else 'eat', 'minecraft:use_modifiers': {'use_duration': d.get('eat', 1.6), 'movement_modifier': .35}}
    if 'durability' in d:
        c['minecraft:max_stack_size'] = 1; c['minecraft:durability'] = {'max_durability': d['durability']}
        if 'repair' in d:
            with_ = tag(d['repair']) if d['repair'] not in ('#minecraft:wooden_tool_materials', '#minecraft:iron_tool_materials') else ['minecraft:iron_ingot'] if 'iron' in d['repair'] else None
            with_ = [w for i in with_ or [] for w in ([f'minecraft:{k}_wool' for k in ('white', 'light_gray', 'gray', 'black', 'brown')] if i == '#minecraft:wool' else [i])]
            what = [bed(i) for i in with_] if with_ else [f'minecraft:{w}_planks' for w in WOODS] if 'wooden' in d['repair'] else ['minecraft:white_wool']
            c['minecraft:repairable'] = {'repair_items': [{'items': what, 'repair_amount': 'query.max_durability*0.25'}]}
    if 'slot' in d:
        s, e, part = SLOT[d['slot']]; c['minecraft:wearable'] = {'slot': s, 'protection': int(d.get('armor', 0))}; c['minecraft:enchantable'] = {'slot': e, 'value': d['enchant']}; tags += ['minecraft:is_armor'] + (['ls:warm_armor'] if d['look'] in WARM else [])
        armor(n, d['look'], part)
    elif 'durability' in d:
        c['minecraft:hand_equipped'] = d['class'] not in ('Can', 'Glider', 'ShieldItem'); tags.append('minecraft:is_tool'); kind = d.get('dig', [None])[0]
        if 'attack_damage' in d: c['minecraft:damage'] = {'value': max(1, round(d['attack_damage']))}
        if kind:
            tags += [f'minecraft:is_{kind}', f'minecraft:{TIER.get(d.get("tier"), "stone")}_tier']
            c['minecraft:digger'] = {'use_efficiency': True, 'destroy_speeds': [{'block': {'tags': f"q.any_tag({DIG[kind]})"}, 'speed': max(1, round(d['dig'][1]))}]}
        if 'enchant' in d: c['minecraft:enchantable'] = {'slot': kind or 'sword', 'value': d['enchant']}
        if not kind and 'attack_damage' in d and d['class'] == 'Item': tags.append('minecraft:is_sword')
        if n.endswith('_shears'): c['minecraft:digger'] = {'use_efficiency': True, 'destroy_speeds': [{'block': {'tags': "q.any_tag('minecraft:is_shears_item_destructible','leaves')"}, 'speed': 15}, {'block': {'tags': "q.any_tag('wool')"}, 'speed': 5}]}
        if d['class'] == 'Prospector': tags = [t for t in tags if t != 'minecraft:is_sword']
        if d['class'] == 'StrongBow': bow(n, c)
        if d['class'] in ('Spear', 'Sling'): c['minecraft:use_modifiers'] = {'use_duration': 72000, 'movement_modifier': .5}; c['minecraft:use_animation'] = 'spear' if d['class'] == 'Spear' else 'bow'
        if d['class'] == 'ShieldItem': c['minecraft:use_modifiers'] = {'use_duration': 72000, 'movement_modifier': .3}; c['minecraft:use_animation'] = 'block'
    if d['class'] == 'ShieldItem' or n in ('water_jug',): c['minecraft:allow_off_hand'] = True
    if d['class'] == 'Poultice': c['minecraft:use_modifiers'] = {'use_duration': 2, 'movement_modifier': .4}; c['minecraft:use_animation'] = 'brush'
    if d['class'] in ('Pan', 'ChronoGear'): c['minecraft:use_modifiers'] = {'use_duration': 3 if d['class'] == 'Pan' else 2.5, 'movement_modifier': .4}; c['minecraft:use_animation'] = 'brush' if d['class'] == 'Pan' else 'bow'
    if d['class'] == 'MetalArrow': c['minecraft:projectile'] = {'projectile_entity': FF + n}; tags.append('minecraft:arrow')
    if tags: c['minecraft:tags'] = {'tags': sorted(set(tags))}
    write(BP/f'items/flint/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': FF + n, 'menu_category': {'category': cat}}, 'components': c}})
def armor(n, look, part):
    folder, layer = ('humanoid_leggings', 2) if part == 'leggings' else ('humanoid', 1); to = RP/f'textures/models/armor/flint/{look}_{layer}.png'; to.parent.mkdir(parents=True, exist_ok=True)
    Image.open(ASSETS/f'textures/entity/equipment/{folder}/{look}.png').convert('RGBA').save(to)
    geo = {'helmet': 'helmet', 'chestplate': 'chest', 'leggings': 'leg', 'boots': 'boot'}[part]
    write(RP/f'attachables/flint/{n}.json', {'format_version': '1.8.0', 'minecraft:attachable': {'description': {'identifier': FF + n, 'materials': {'default': 'armor', 'enchanted': 'armor_enchanted'},
        'textures': {'default': f'textures/models/armor/flint/{look}_{layer}', 'enchanted': 'textures/misc/enchanted_actor_glint'}, 'geometry': {'default': f'geometry.humanoid.armor.{part}'}, 'scripts': {'parent_setup': f'variable.{geo}_layer_visible = 0.0;'}, 'render_controllers': ['controller.render.armor']}}})
ARROWS = [n for n, d in ITEMS.items() if d['class'] == 'MetalArrow']
def bow(n, c):
    c |= {'minecraft:shooter': {'ammunition': [{'item': i, 'search_inventory': True, 'use_offhand': True, 'use_in_creative': i == 'minecraft:arrow'} for i in [*(FF + a for a in ARROWS), 'minecraft:arrow']], 'max_draw_duration': 1.0, 'charge_on_draw': False, 'scale_power_by_draw_duration': True},
        'minecraft:use_modifiers': {'use_duration': 72000, 'movement_modifier': .35}, 'minecraft:use_animation': 'bow', 'minecraft:enchantable': {'slot': 'bow', 'value': 1}}
    texs = {}
    for k, s in zip(('default', 'pulling_0', 'pulling_1', 'pulling_2'), ('', '_pulling_0', '_pulling_1', '_pulling_2')):
        src = ASSETS/f'textures/item/{n}{s}.png'
        if not src.exists(): src = ASSETS/f'textures/item/{n}.png'
        to = RP/f'textures/items/flint/{n}{s}.png'; Image.open(src).convert('RGBA').save(to); texs[k] = f'textures/items/flint/{n}{s}'
    write(RP/f'attachables/flint/{n}.json', {'format_version': '1.10.0', 'minecraft:attachable': {'description': {'identifier': FF + n, 'materials': {'default': 'entity_alphatest', 'enchanted': 'entity_alphatest_glint'},
        'textures': {'default': texs['default'], 'bow_pulling_0': texs['pulling_0'], 'bow_pulling_1': texs['pulling_1'], 'bow_pulling_2': texs['pulling_2'], 'enchanted': 'textures/misc/enchanted_item_glint'},
        'geometry': {'default': 'geometry.bow_standby', 'bow_pulling_0': 'geometry.bow_pulling_0', 'bow_pulling_1': 'geometry.bow_pulling_1', 'bow_pulling_2': 'geometry.bow_pulling_2'}, 'animations': {'wield': 'animation.bow.wield', 'wield_first_person_pull': 'animation.bow.wield_first_person_pull'},
        'scripts': {'pre_animation': ['v.charge_amount = math.clamp((q.main_hand_item_max_duration - (q.main_hand_item_use_duration - q.frame_alpha + 1.0)) / 10.0, 0.0, 1.0f);'], 'animate': ['wield', {'wield_first_person_pull': 'q.main_hand_item_use_duration > 0.0f && c.is_first_person'}]}, 'render_controllers': ['controller.render.bow']}}})

# ---------------------------------------------------------------- blocks
LANTERN = {'template_lantern': '[[[5,0,5],[11,7,11],0,{"down":[0,9,6,15],"up":[0,9,6,15],"north":[0,2,6,9],"south":[0,2,6,9],"west":[0,2,6,9],"east":[0,2,6,9]}],[[6,7,6],[10,9,10],0,{"up":[1,10,5,14],"north":[1,0,5,2],"south":[1,0,5,2],"west":[1,0,5,2],"east":[1,0,5,2]}],[[6.5,9,8],[9.5,11,8],45,{"north":[14,1,11,3],"south":[11,1,14,3]}],[[8,9,6.5],[8,11,9.5],45,{"west":[14,10,11,12],"east":[11,10,14,12]}]]',
    'template_hanging_lantern': '[[[5,1,5],[11,8,11],0,{"down":[0,9,6,15],"up":[0,9,6,15],"north":[0,2,6,9],"south":[0,2,6,9],"west":[0,2,6,9],"east":[0,2,6,9]}],[[6,8,6],[10,10,10],0,{"down":[1,10,5,14],"up":[1,10,5,14],"north":[1,0,5,2],"south":[1,0,5,2],"west":[1,0,5,2],"east":[1,0,5,2]}],[[6.5,11,8],[9.5,15,8],45,{"north":[14,1,11,5],"south":[11,1,14,5]}],[[8,10,6.5],[8,16,9.5],45,{"west":[14,6,11,12],"east":[11,6,14,12]}]]'}
CROP = [[[4, -1, 0], [4, 15, 16], ('east', 'west')], [[12, -1, 0], [12, 15, 16], ('east', 'west')], [[0, -1, 4], [16, 15, 4], ('north', 'south')], [[0, -1, 12], [16, 15, 12], ('north', 'south')]]
def auto(side, a, b):
    (x, y, z), (X, Y, Z) = a, b
    return {'up': [x, z, X, Z], 'down': [x, 16 - Z, X, 16 - z], 'north': [16 - X, 16 - Y, 16 - x, 16 - y], 'south': [x, 16 - Y, X, 16 - y], 'west': [z, 16 - Y, Z, 16 - y], 'east': [16 - Z, 16 - Y, 16 - z, 16 - y]}[side]
def cube(a, b, faces, turn=None):
    """A box of a Java model as a cube of a Bedrock one, where x runs the other way."""
    uv = {}
    for side, (part, q) in faces.items():
        u, v, U, V = q or auto(side, a, b)
        if side in ('up', 'down'): u, v, U, V = U, V, u, v
        uv[side] = {'uv': [num(u), num(v)], 'uv_size': [num(U - u), num(V - v)], 'material_instance': part}
    out = {'origin': [num(8 - b[0]), num(a[1]), num(a[2] - 8)], 'size': [num(b[i] - a[i]) for i in range(3)], 'uv': uv}
    if turn:
        o, r = turn['origin'], {'x': 0, 'y': 0, 'z': 0, turn['axis']: turn['angle']}
        out |= {'pivot': [num(8 - o[0]), num(o[1]), num(o[2] - 8)], 'rotation': [num(-r['x']), num(-r['y']), num(r['z'])]}
    return out
SIDES = ('up', 'down', 'north', 'south', 'east', 'west')
geos = {}
def geometry(name, cubes): geos[f'geometry.ff.{name}'] = cubes; return f'geometry.ff.{name}'
def model(name):
    """(geometry, {part: texture}) of a Java block model."""
    m = load(ASSETS/f'models/block/{name}.json'); parent, tex = (m.get('parent') or '').split('/')[-1], m.get('textures', {})
    def find(t):
        while t.startswith('#'): t = tex[t[1:]]
        return texture(t)
    if not m.get('elements') and not parent:   # only what moves in it is seen
        clear['lf_clear'] = True; return geometry('unseen', [cube([7, 0, 7], [9, 1, 9], {'up': ('*', [0, 0, 2, 2])})]), {'*': 'lf_clear'}
    if 'elements' in m:
        used, cubes = set(), []
        for e in m['elements']:
            faces = {s: (f['texture'][1:], f.get('uv')) for s, f in e['faces'].items()}; used |= {p for p, _ in faces.values()}; cubes.append(cube(e['from'], e['to'], faces, e.get('rotation')))
        return geometry(name, cubes), {p: find('#' + p) for p in sorted(used)}
    if parent in ('cube_all', 'leaves'): return 'minecraft:geometry.full_block', {'*': find('#all')}
    if parent == 'cross': return 'minecraft:geometry.cross', {'*': find('#cross')}
    if parent == 'crop': return geometry('crop', [cube(a, b, {s: ('*', None) for s in on}) for a, b, on in CROP]), {'*': find('#crop')}
    if parent in LANTERN: return geometry(parent, [cube(a, b, {s: ('*', q) for s, q in f.items()}, {'origin': [8, 8, 8], 'axis': 'y', 'angle': t} if t else None) for a, b, t, f in json.loads(LANTERN[parent])]), {'*': find('#lantern')}
    raise ValueError(f'{name}: {parent}')
def paint(tex):
    kinds = {clear.get(t) for t in tex.values()}; way = 'blend' if 'blend' in kinds else 'alpha_test' if True in kinds else 'opaque'
    plain = set(tex.values()) <= {'campfire_fire'}
    one = lambda t: {'texture': t, 'render_method': way, **({'ambient_occlusion': False, 'face_dimming': False} if t in ('campfire_fire', 'magma') or plain else {})}
    out = {p: one(t) for p, t in tex.items()}
    return out if '*' in out else {'*': one(next(iter(tex.values()))), **out}
ST = lambda p: {'facing': 'minecraft:cardinal_direction'}.get(p, FF + p)
def value(v): return {'true': True, 'false': False}.get(v, int(v) if v.isdigit() else v)
def cond(state, value): return f"q.block_state('{state}') == {repr(value).lower() if isinstance(value, bool) else repr(value)}" if not isinstance(value, bool) else f"{'' if value else '!'}q.block_state('{state}')"
import re
def boxes(text): return [[float(x)*16 for x in re.findall(r'-?[\d.]+(?:E-?\d+)?', t)] for t in re.findall(r'\[-?[\d.E-]+, -?[\d.E-]+, -?[\d.E-]+\] -> \[-?[\d.E-]+, -?[\d.E-]+, -?[\d.E-]+\]', text or '')]
def as_box(b): return {'origin': [num(8 - b[3]), num(b[1]), num(b[2] - 8)], 'size': [num(b[3] - b[0]), num(b[4] - b[1]), num(b[5] - b[2])]}
def around(bs): return [min(b[i] for b in bs) for i in range(3)] + [max(b[i] for b in bs) for i in range(3, 6)]
SPEED = {'pickaxe': 'is_pickaxe', 'axe': 'is_axe', 'shovel': 'is_shovel', 'hoe': 'is_hoe'}
TURN = {'north': 0, 'west': 90, 'south': 180, 'east': 270}
# classes with a script of their own behind them
THINGS = {'Workpiece', 'Kiln', 'Firepit', 'Mold', 'Anvil', 'Bloomery', 'Barrel', 'Press', 'Still', 'Carved', 'Display', 'Crate', 'Trough', 'Oven', 'Storage', 'Rotor', 'Axle', 'Gearbox', 'Helve', 'WaterWheel', 'Clutch', 'Bellows', 'Pulverizer', 'Gate', 'Engine', 'Brazier', 'Cocoon', 'Ward', 'Dial'}
GROWS = {'Crop': 'crop', 'Flax': 'crop', 'Berry': 'berry', 'FruitLeaves': 'leaves', 'Cheese': 'cheese', 'Skep': 'skep'}
sounds, loot = {}, {}
SOUND = {'crop': 'grass', 'sweet_berry_bush': 'sweet_berry_bush', 'wool': 'cloth'}
def block(n, d):
    k = d['class']; props = {p: v for p, v in d['props'].items() if p not in ('waterlogged', 'distance', 'powered', 'shape', 'half', 'type')}
    if n.endswith('_sapling'): props = {}
    sounds[FF + n] = {'sound': SOUND.get(d['sound'], d['sound'])}
    hard = d['hard']; c = {'minecraft:display_name': f'tile.{FF}{n}.name', 'minecraft:destructible_by_explosion': {'explosion_resistance': d['resist']} if d['resist'] < 9999 else False}
    seconds = 0 if hard == 0 else round(hard*(1.5 if n != 'bismuth_ore' else 5), 2)
    c['minecraft:destructible_by_mining'] = False if hard < 0 else {'seconds_to_destroy': num(seconds), **({'item_specific_speeds': [{'item': {'tags': "q.any_tag(" + ','.join(f"'minecraft:{SPEED[m]}'" for m in d['mine']) + ')'}, 'destroy_speed': num(round(max(.05, hard*(.3 if n != 'bismuth_ore' else 1)), 2))}]} if d['mine'] else {})}
    if n == 'bismuth_ore': c |= {'tag:minecraft:stone_tier_destructible': {}}
    for m in d['mine']: c[f'tag:minecraft:is_{m}_item_destructible'] = {}
    if d['sound'] in ('wood', 'grass') and hard >= 0 and k not in ('Firepit', 'Kiln'): c['minecraft:flammable'] = {'catch_chance_modifier': 5, 'destroy_chance_modifier': 20}
    states, traits, perms = {}, {}, []
    comp = None
    if k in THINGS: comp = 'thing'
    elif k in GROWS: comp = GROWS[k]
    elif n.endswith('_sapling'): comp = 'sapling'
    if comp: c[f'{FF}{comp}'] = {}
    if k in ('Crop', 'Flax', 'Wild', 'Loose', 'Berry', 'Kiln', 'Fixture') or n.endswith('_sapling') or n in ('brass_lantern', 'oil_lamp'): c['minecraft:movable'] = {'movement_type': 'popped'}
    if k in ('StairBlock', 'SlabBlock'): return building(n, d, c)
    # which way it stands
    if 'facing' in props: traits['minecraft:placement_direction'] = {'enabled_states': ['minecraft:cardinal_direction'], 'y_rotation_offset': 0 if n in ('helve_hammer', 'bellows') else 180}
    if props.get('axis') == ['x', 'z'] or set(props.get('axis', ())) == {'x', 'z'}: traits['minecraft:placement_direction'] = {'enabled_states': ['minecraft:cardinal_direction']}
    elif 'axis' in props: traits['minecraft:placement_position'] = {'enabled_states': ['minecraft:block_face']}
    if 'hanging' in props: traits['minecraft:placement_position'] = {'enabled_states': ['minecraft:block_face']}
    for p, v in props.items():
        if p in ('facing', 'axis', 'hanging'): continue
        vs = [value(x) for x in v]; first = value(d['default'][p]) if k != 'FruitLeaves' or p != 'fruiting' else 0
        states[FF + p] = [first] + [x for x in sorted(vs) if x != first]
    # looks: one permutation for every look of the blockstate file
    bs = load(ASSETS/f'blockstates/{n}.json'); looks = {}
    for key, v in bs.get('variants', {}).items():
        v = v[0] if isinstance(v, list) else v; want = dict(q.split('=') for q in key.split(',') if q); looks[tuple(sorted((a, b) for a, b in want.items() if a not in ('waterlogged', 'powered', 'distance')))] = v
    default = next((v for key, v in looks.items() if all(d['default'].get(a) == b for a, b in key)), next(iter(looks.values())))
    g, tex = model(default['model'].split('/')[-1])
    c |= {'minecraft:geometry': g, 'minecraft:material_instances': paint(tex)}
    for key, v in looks.items():
        if len(looks) == 1: break
        conds, comps = [], {}
        for a, b in key:
            if a == 'axis' and 'minecraft:placement_direction' in traits: conds.append("(q.block_state('minecraft:cardinal_direction') == '%s' || q.block_state('minecraft:cardinal_direction') == '%s')" % (('east', 'west') if b == 'z' else ('north', 'south')))
            elif a == 'axis': conds.append("(q.block_state('minecraft:block_face') == '%s' || q.block_state('minecraft:block_face') == '%s')" % {'x': ('east', 'west'), 'y': ('up', 'down'), 'z': ('north', 'south')}[b])
            elif a == 'hanging': conds.append(("" if b == 'true' else "!") + "(q.block_state('minecraft:block_face') == 'down')")
            elif a == 'facing' and all(x['model'] == v['model'] for kk, x in looks.items() if [q for q in kk if q[0] != 'facing'] == [q for q in key if q[0] != 'facing']): continue
            else: conds.append(cond(ST(a), value(b)))
        if not conds: continue
        g2, t2 = model(v['model'].split('/')[-1]); comps = {}
        if g2 != g: comps['minecraft:geometry'] = g2
        if t2 != tex or g2 != g: comps['minecraft:material_instances'] = paint(t2)
        if v.get('y') and 'facing' not in dict(key) or v.get('x'): comps['minecraft:transformation'] = {'rotation': [-v.get('x', 0) % 360, -v.get('y', 0) % 360, 0]}
        if comps and not any(p['condition'] == ' && '.join(conds) for p in perms): perms.append({'condition': ' && '.join(conds), 'components': comps})
    if 'facing' in props: perms += [{'condition': cond('minecraft:cardinal_direction', w), 'components': {'minecraft:transformation': {'rotation': [0, t, 0]}}} for w, t in TURN.items() if t]
    # room it takes up
    whole = [0, 0, 0, 16, 16, 16]; shapes = d['shapes']
    def shape(s): sel, col = boxes(s[0]), boxes(s[1]); return {'minecraft:selection_box': as_box(around(sel)) if sel else False, 'minecraft:collision_box': as_box(around(col)) if col else False}
    if '' in shapes or not shapes:
        s = shape(shapes.get('', ['[0.0, 0.0, 0.0] -> [1.0, 1.0, 1.0]']*2))
        if s['minecraft:selection_box'] != as_box(whole): c['minecraft:selection_box'] = s['minecraft:selection_box']
        if s['minecraft:collision_box'] != as_box(whole): c['minecraft:collision_box'] = s['minecraft:collision_box']
    elif 'facing' in props:
        north = next(v for q, v in shapes.items() if json.loads(q)['facing'] == 'north'); c |= shape(north)
    else:
        c |= shape(next(v for q, v in shapes.items() if all(json.loads(q).get(a) == b for a, b in d['default'].items() if a != 'waterlogged')))
        for q, s in shapes.items():
            q = json.loads(q); q = {a: b for a, b in q.items() if a in props or a == 'stage'}
            if 'axis' in q: cs = ["(q.block_state('minecraft:block_face') == '%s' || q.block_state('minecraft:block_face') == '%s')" % {'x': ('east', 'west'), 'y': ('up', 'down'), 'z': ('north', 'south')}[q['axis']]]; cs = [] if q['axis'] == 'y' else cs
            elif 'hanging' in q: cs = ["q.block_state('minecraft:block_face') == 'down'"] if q['hanging'] == 'true' else []
            else: cs = [cond(ST(a), value(b)) for a, b in q.items()]
            comps = {a: b for a, b in shape(s).items() if c.get(a) != b}
            if cs and comps and len(perms) < 60: perms.append({'condition': ' && '.join(cs), 'components': comps})
    opaque = d['solid'] and (g == 'minecraft:geometry.full_block') and 'opaque' in str(c['minecraft:material_instances'])
    c['minecraft:light_dampening'] = 15 if opaque else 1 if k == 'FruitLeaves' else 0
    lights = d['light']
    if len(lights) == 1: 
        if lights[0][1]: c['minecraft:light_emission'] = lights[0][1]
    else:
        for q, l in lights:
            if l: perms.append({'condition': ' && '.join(cond(ST(a), value(b)) for a, b in json.loads(q).items()) or 'true', 'components': {'minecraft:light_emission': l}})
    drops(n, d, c, perms)
    if k in ('Crop', 'Flax'): c['minecraft:placement_filter'] = {'conditions': [{'allowed_faces': ['up'], 'block_filter': ['minecraft:farmland']}]}
    elif k in ('Wild', 'Berry') or n.endswith('_sapling'): c['minecraft:placement_filter'] = {'conditions': [{'allowed_faces': ['up'], 'block_filter': [{'tags': "q.any_tag('dirt','grass')"}, 'minecraft:grass_block', 'minecraft:farmland', 'ls:dry_grass', 'ls:frozen_ground']}]}
    done(n, d, c, states, traits, perms)
def done(n, d, c, states, traits, perms, version='1.21.120'):
    hidden = n not in ITEMS or n in HELD_BLOCKS or n == 'chiseled_block'
    if n == 'chiseled_block': c |= {'minecraft:geometry': 'geometry.ff.unseen', 'minecraft:material_instances': {'*': {'texture': 'lf_clear', 'render_method': 'alpha_test'}}}
    cat = 'construction' if d['class'] in ('StairBlock', 'SlabBlock', 'Block', 'TransparentBlock') else 'nature' if d['class'] in ('FruitLeaves', 'Wild') or n.endswith('_sapling') or n == 'bismuth_ore' else 'items'
    write(BP/f'blocks/flint/{n}.json', {'format_version': version, 'minecraft:block': {'description': {'identifier': FF + n, 'menu_category': {'category': 'none' if hidden else cat}, **({'states': states} if states else {}), **({'traits': traits} if traits else {})}, 'components': c, **({'permutations': perms} if perms else {})}})
def building(n, d, c):
    """Stairs and slabs."""
    if d['class'] == 'StairBlock':   # the newer format, which knows corners, writes tags another way
        ts = [k[4:] for k in c if k.startswith('tag:')]; c = {k: v for k, v in c.items() if not k.startswith('tag:')}; c['minecraft:tags'] = ts
    base = n.rsplit('_', 1)[0]; full = {'shingle': 'shingles'}.get(base, base); tex = texture(f'flintfall:block/{full}')
    wet = {'minecraft:liquid_detection': {'detection_rules': [{'liquid_type': 'water', 'can_contain_liquid': True, 'on_liquid_touches': 'no_reaction'}]}}
    c |= {'minecraft:material_instances': {'*': {'texture': tex, 'render_method': 'opaque'}}, 'minecraft:light_dampening': 0, **wet}
    every = {s: ('*', None) for s in SIDES}
    if d['class'] == 'SlabBlock':
        c |= {'minecraft:geometry': geometry('slab', [cube([0, 0, 0], [16, 8, 16], every)]), 'minecraft:collision_box': as_box([0, 0, 0, 16, 8, 16]), 'minecraft:selection_box': as_box([0, 0, 0, 16, 8, 16]), FF + 'slab': {}}
        high = as_box([0, 8, 0, 16, 16, 16]); perms = [{'condition': "q.block_state('minecraft:vertical_half') == 'top' && !q.block_state('flintfall:double')", 'components': {'minecraft:geometry': geometry('slab_top', [cube([0, 8, 0], [16, 16, 16], every)]), 'minecraft:collision_box': high, 'minecraft:selection_box': high}},
            {'condition': "q.block_state('flintfall:double')", 'components': {'minecraft:geometry': 'minecraft:geometry.full_block', 'minecraft:collision_box': True, 'minecraft:selection_box': True, 'minecraft:light_dampening': 15, 'minecraft:loot': table(f'{n}_double', [{'rolls': 1, 'entries': [{'type': 'item', 'name': FF + n, 'functions': [{'function': 'set_count', 'count': 2}]}]}])}}]
        return done(n, d, c, {FF + 'double': [False, True]}, {'minecraft:placement_position': {'enabled_states': ['minecraft:vertical_half']}}, perms)
    # looking north: the step is on the north side
    low, back = [0, 0, 0, 16, 8, 16], [0, 8, 0, 16, 16, 8]
    KINDS = {'none': [low, back], 'outer_left': [low, [0, 8, 0, 8, 16, 8]], 'outer_right': [low, [8, 8, 0, 16, 16, 8]], 'inner_left': [low, back, [0, 8, 8, 8, 16, 16]], 'inner_right': [low, back, [8, 8, 8, 16, 16, 16]]}
    flip = lambda b: [b[0], 16 - b[4], b[2], b[3], 16 - b[1], b[5]]; perms = []
    for half in ('bottom', 'top'):
        for kind, bs in KINDS.items():
            bs = [flip(b) for b in bs] if half == 'top' else bs; g = geometry(f'stairs_{half}_{kind}', [cube(b[:3], b[3:], every) for b in bs]); comps = {'minecraft:geometry': g, 'minecraft:collision_box': [as_box(b) for b in bs]}
            if half == 'bottom' and kind == 'none': c |= comps
            else: perms.append({'condition': f"{cond('minecraft:vertical_half', half)} && {cond('minecraft:corner', kind)}", 'components': comps})
    perms += [{'condition': cond('minecraft:cardinal_direction', w), 'components': {'minecraft:transformation': {'rotation': [0, t, 0]}}} for w, t in TURN.items() if t]
    done(n, d, c, {}, {'minecraft:placement_position': {'enabled_states': ['minecraft:vertical_half']}, 'minecraft:placement_direction': {'enabled_states': ['minecraft:corner_and_cardinal_direction']}}, perms, '1.26.30')

# ---------------------------------------------------------------- what drops
def table(name, pools): write(BP/f'loot_tables/flint/{name}.json', {'pools': pools}); return f'loot_tables/flint/{name}.json'
def entry(e, on):
    out = {'type': 'item', 'name': stack(e['name'])['item'], **({'weight': e['weight']} if 'weight' in e else {})}; fs = []
    for f in e.get('functions', []):
        k = f['function'].split(':')[1]
        if k == 'set_count':
            if not all(on(c) for c in f.get('conditions', [])): continue
            q = f['count']; fs.append({'function': 'set_count', 'count': q if isinstance(q, (int, float)) else {'min': int(q['min']), 'max': int(q['max'])}})
        elif k == 'set_components': b = f['components']['minecraft:written_book_content'] if 'minecraft:written_book_content' in f['components'] else f['components']['written_book_content']; fs.append({'function': 'set_book_contents', 'author': b['author'], 'title': b['title']['raw'], 'pages': [page(p['raw']) for p in b['pages']]})
    return {**out, **({'functions': fs} if fs else {})}
def page(raw):
    try: raw = json.loads(raw)
    except ValueError: return raw
    return raw if isinstance(raw, str) else raw.get('text', '')
def pools(d, on=lambda c: True):
    """The pools of a Java loot table that apply, where `on` says whether a condition holds; chances stay."""
    out = []
    for p in d['pools']:
        chance = [c for c in p.get('conditions', []) if c['condition'].endswith('random_chance')]
        if not all(on(c) for c in p.get('conditions', []) if c not in chance): continue
        es = []
        for e in p['entries']:
            kids = e['children'] if e['type'].endswith('alternatives') else [e]
            for q in kids:
                if q.get('type', '').endswith('empty'): es.append({'type': 'empty', **({'weight': q['weight']} if 'weight' in q else {})}); continue
                cs = q.get('conditions', []); r = [c for c in cs if c['condition'].endswith('random_chance')]
                if not all(on(c) for c in cs if c not in r): continue
                if r and len(kids) > 1: out.append({'rolls': 1, 'conditions': [{'condition': 'random_chance', 'chance': r[0]['chance']}], 'entries': [entry(q, on)]}); continue
                es.append(entry(q, on))
                if len(kids) > 1: break
        rolls = p['rolls'] if isinstance(p['rolls'], (int, float)) else {'min': int(p['rolls']['min']), 'max': int(p['rolls']['max'])}
        if es: out.append({'rolls': rolls, **({'conditions': [{'condition': 'random_chance', 'chance': c['chance']} for c in chance]} if chance else {}), 'entries': es})
    return out
def drops(n, d, c, perms):
    f = DATA/f'flintfall/loot_table/blocks/{n}.json'
    if not f.exists(): c['minecraft:loot'] = table('nothing', []); return
    t = load(f)
    def on(props):
        def q(c):
            k = c['condition'].split(':')[1]
            if k == 'block_state_property': return all(props.get(a) == b for a, b in c['properties'].items())
            return False   # tools: scripts look after those
        return q
    text = f.read_text()
    if '"block_state_property"' not in text.replace('minecraft:', ''):
        p = pools(t, on({}))
        if p == [{'rolls': 1, 'entries': [{'type': 'item', 'name': FF + n, 'functions': [{'function': 'set_count', 'count': 1}]}]}] or p == [{'rolls': 1, 'entries': [{'type': 'item', 'name': FF + n}]}]: return
        c['minecraft:loot'] = table(n, p); return
    if 'age' in d['props'] and 'blue' in d['props']: cases = [{'age': '2', 'blue': b} for b in ('true', 'false')]
    elif 'age' in d['props']: cases = [{'age': '7'}]
    else: cases = [{'fruiting': '2'}]
    c['minecraft:loot'] = table(n, pools(t, on({})))
    for q in cases: perms.append({'condition': ' && '.join(cond(FF + a, value(b)) for a, b in q.items()), 'components': {'minecraft:loot': table(f'{n}_{"_".join(q.values())}', pools(t, on(q)))}})

# ---------------------------------------------------------------- recipes
WORN = {FF[:-1] + ':hammers', FF[:-1] + ':saws', FF[:-1] + ':choppers'}
def ways(i):
    """Every way to say one ingredient on Bedrock."""
    if isinstance(i, list): return [w for x in i for w in ways(x)]
    if not i.startswith('#'): return [(stack(i), None)]
    ids = tag(i)
    if ids is None: return [({'tag': i[1:]}, None)]
    if i[1:] in WORN: return [(stack(x), bed(x)) for x in ids]
    if all(x.startswith(FF) for x in ids): return [({'tag': i[1:]}, None)]
    return [(stack(x), None) for x in ids]
made = {}
def recipes():
    n_all = 0
    for f in sorted((DATA/'flintfall/recipe').glob('*.json')):
        r, n = load(f), f.stem; kind = r['type'].split(':')[1]; out = stack(r['result']['id'], r['result'].get('count', 1)); out.setdefault('count', 1)
        made[bed(r['result']['id'])] = n
        if kind == 'campfire_cooking':
            for k, (w, _) in enumerate(ways(r['ingredient'])): write(BP/f'recipes/flint/{n}{f"_{k}" if k else ""}.json', {'format_version': '1.21.0', 'minecraft:recipe_furnace': {'description': {'identifier': f'{FF}{n}{f"_{k}" if k else ""}'}, 'tags': ['campfire', 'soul_campfire', 'furnace', 'smoker'], 'unlock': [w], 'input': w, 'output': bed(r['result']['id'])}})
            continue
        shaped = kind == 'crafting_shaped'; keys = list(r['key'].items()) if shaped else list(enumerate(r['ingredients']))
        names = list(dict.fromkeys(json.dumps(v) for _, v in keys))   # the same thing twice stays the same thing
        options = [ways(json.loads(v)) for v in names]
        for k, pick in enumerate(itertools.product(*options)):
            pick = dict(zip(names, pick)); back = [b for _, b in pick.values() if b]; ident = f'{n}{f"_{k}" if k else ""}'; n_all += 1
            if back and not shaped:   # only shaped recipes may give the tool back
                flat = [pick[json.dumps(v)][0] for _, v in keys]; letters = {json.dumps(w): chr(65 + q) for q, w in enumerate(flat)}; row = ''.join(letters[json.dumps(w)] for w in flat); wide = 3 if len(row) > 4 else 2; row = row.ljust(-(-len(row)//wide)*wide)
                body = {'description': {'identifier': FF + ident}, 'tags': ['crafting_table'], 'unlock': [flat[0]], 'pattern': [row[q:q + wide] for q in range(0, len(row), wide)], 'key': {a: json.loads(w) for w, a in letters.items()}, 'result': [out, *({'item': b} for b in back)]}
                write(BP/f'recipes/flint/{ident}.json', {'format_version': '1.21.0', 'minecraft:recipe_shaped': body}); continue
            body = {'description': {'identifier': FF + ident}, 'tags': ['crafting_table'], 'unlock': [{q: v for q, v in w.items() if q != 'count'} for w, _ in pick.values()][:1],
                **({'pattern': r['pattern'], 'key': {a: pick[json.dumps(v)][0] for a, v in keys}} if shaped else {'ingredients': [pick[json.dumps(v)][0] for _, v in keys]}), 'result': [out, *({'item': b} for b in back)] if back else out}
            write(BP/f'recipes/flint/{ident}.json', {'format_version': '1.21.0', f'minecraft:recipe_{"shaped" if shaped else "shapeless"}': body})
    return n_all

def main():
    fresh(BP/'items/flint', BP/'blocks/flint', BP/'recipes/flint', BP/'loot_tables/flint', RP/'textures/items/flint', RP/'textures/blocks/flint', RP/'textures/models/armor/flint', RP/'attachables/flint')
    for n, d in ITEMS.items(): item(n, d)
    for n, d in BLOCKS.items(): block(n, d)
    count = recipes()
    write(RP/'models/blocks/flintfall.geo.json', {'format_version': '1.21.0', 'minecraft:geometry': [{'description': {'identifier': g, 'texture_width': 16, 'texture_height': 16, 'visible_bounds_width': 3, 'visible_bounds_height': 3, 'visible_bounds_offset': [0, 1, 0]}, 'bones': [{'name': 'all', 'pivot': [0, 0, 0], 'cubes': cs}]} for g, cs in geos.items()]})
    def set_(path, key, mine, own):
        def change(d):
            t = d[key] if key else d
            for k in [k for k in t if own(k)]: del t[k]
            t.update(mine)
        merge(path, change)
    set_(RP/'textures/terrain_texture.json', 'texture_data', {k: {'textures': v} for k, v in sorted(terrain.items())}, lambda k: k.startswith(('ffb_', 'ffv_')))
    set_(RP/'textures/item_texture.json', 'texture_data', {k: {'textures': v} for k, v in sorted(itemtex.items())}, lambda k: k.startswith('ff_'))
    set_(RP/'blocks.json', None, sounds, lambda k: k.startswith(FF))
    lang = RP/'texts/en_US.lang'; lines = [l for l in lang.read_text(encoding='utf-8').splitlines() if 'flintfall' not in l]
    for k, v in WORDS.items():
        kind, *rest = k.split('.')
        if kind == 'item' and rest[0] == 'flintfall' and len(rest) == 2: lines.append(f'item.{FF}{rest[1]}={v}')
        elif kind == 'block' and rest[0] == 'flintfall' and len(rest) == 2: lines.append(f'tile.{FF}{rest[1]}.name={v}')
        elif kind == 'entity' and rest[0] == 'flintfall': lines.append(f'entity.{FF}{rest[1]}.name={v}'); lines.append(f'item.spawn_egg.entity.{FF}{rest[1]}.name={v} Spawn Egg')
    write(lang, '\n'.join(lines) + '\n')
    print(len(list((BP/'items/flint').glob('*'))), 'items', len(list((BP/'blocks/flint').glob('*'))), 'blocks', count, 'crafting recipes', len(geos), 'shapes')

if __name__ == '__main__': main()
