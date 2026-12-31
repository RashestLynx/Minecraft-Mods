"""Flintfall's creatures, wild plants, ores and ruins for Bedrock, and the see-through helpers that show items and shapes on work spots.
Run: python tools/gen_flintworld.py     (after gen_flintfall.py)"""
import gzip, io, json, struct
from gen_flintfall import ASSETS, DATA, BP, RP, FF, WORDS, WOODS, Image, write, merge, num, load, bed, icon, itemtex, pools, table, fresh
P = 'flintfall:'
# ---------------------------------------------------------------- shapes: a part is (name, pivot, rotation, boxes), a box is (u, v, x, y, z, w, h, d[, puff[, mirror]]), all as Java has them
COAT, SECOND, EYE, ACCENT = (0, 0), (64, 0), (96, 0), (96, 16)
def b(m, *f): return (*m, *f)
def legs(x, y, z, w, h): return [(f'leg{i}', (-x if i % 2 == 0 else x, y, -z if i < 2 else z), None, [b(SECOND, -w/2, 0, -w/2, w, h, w)]) for i in range(4)]
SHAPES = {
 'ringtail': (128, 64, legs(1.6, 20, 3, 2, 4) + [('body', (0, 15.5, 0), None, [b(COAT, -3, 0, -5, 6, 5, 10)]),
    ('head', (0, 16, -5), None, [b(COAT, -3, -2, -4, 6, 4, 4), b(SECOND, -3.1, -1, -4.1, 6.2, 2, 2), b(ACCENT, -1, 0, -6, 2, 2, 2), b(EYE, -.5, 0, -6.3, 1, 1, 1), b(ACCENT, -2, -.7, -4.4, 1, 1, 1), b(ACCENT, 1, -.7, -4.4, 1, 1, 1), b(COAT, -3, -4, -2, 2, 2, 1), b(COAT, 1, -4, -2, 2, 2, 1)]),
    ('tail', (0, 17, 5), None, [b(COAT, -1.5, -1.5, 0, 3, 3, 2), b(SECOND, -1.6, -1.6, 2, 3.2, 3, 2), b(COAT, -1.5, -1.5, 4, 3, 3, 2), b(SECOND, -1.6, -1.6, 6, 3.2, 3, 2), b(COAT, -1, -1, 8, 2, 2, 1)])]),
 'clatterling': (128, 64, [(f'leg{i}', (-3 if i % 2 == 0 else 3, 20, -3 + i//2*3), None, [b(SECOND, -4 if i % 2 == 0 else 0, 0, -.5, 4, 1, 1), b(SECOND, -4.5 if i % 2 == 0 else 3.5, 0, -.5, 1, 4, 1)]) for i in range(6)] + [
    ('body', (0, 16, 0), None, [b(COAT, -4, 1, -4, 8, 4, 9), b(ACCENT, -4.5, -.2, -3, 4, 3, 8), b(ACCENT, .5, -.2, -3, 4, 3, 8), b(SECOND, -.5, -1.5, -2, 1, 2, 6)]),
    ('head', (0, 19, -4), None, [b(COAT, -2.5, -2, -3, 5, 4, 3), b(EYE, -2, -1.2, -3.3, 1, 1, 1), b(EYE, 1, -1.2, -3.3, 1, 1, 1), b(ACCENT, -2, 1, -6, 1, 1, 3), b(ACCENT, 1, 1, -6, 1, 1, 3)])]),
 'watchlight': (128, 64, [('body', (0, 14, 0), None, [b(COAT, -5, -9, -5, 10, 2, 10), b(COAT, -3, -11, -3, 6, 2, 6), b(COAT, -5, 5, -5, 10, 2, 10), b(SECOND, -5, -7, -5, 1, 12, 1), b(SECOND, 4, -7, -5, 1, 12, 1), b(SECOND, -5, -7, 4, 1, 12, 1), b(SECOND, 4, -7, 4, 1, 12, 1), b(EYE, -3, -5, -3, 6, 8, 6)])] +
    [(f'leg{i}', (0, 14, 0), (0, 90*i, 0), [b(ACCENT, -4, -6, -5.6, 3.5, 10, 1), b(ACCENT, .5, -6, -5.6, 3.5, 10, 1)]) for i in range(4)] + [('tail', (0, 21, 0), None, [b(SECOND, -.5, 0, -.5, 1, 5, 1), b(SECOND, -3.5, 0, 2.5, 1, 3, 1), b(SECOND, 2.5, 0, -3.5, 1, 4, 1)])]),
 'pale_weaver': (128, 64, [('body', (0, -4, 0), None, [b(COAT, -4, -8, -2.5, 8, 12, 5), b(COAT, -5, 4, -3.5, 10, 7, 7), b(COAT, -6, 11, -4.5, 12, 6, 9), b(SECOND, -4.5, 17, -3.5, 2, 7, 2), b(SECOND, -1, 17, -1, 2, 9, 2), b(SECOND, 2.5, 17, 1.5, 2, 6, 2), b(SECOND, 2, 17, -3.5, 2, 5, 2), b(SECOND, -4, 17, 1.5, 2, 8, 2), b(ACCENT, -1, -5, -3, 2, 10, 1)]),
    ('head', (0, -12, 0), None, [b(SECOND, -3, -8, -3, 6, 8, 6), b(COAT, -4, -9, -3.5, 8, 3, 8), b(COAT, -4, -7, 0, 8, 9, 4), b(EYE, -2, -4.5, -3.3, 1, 2, 1), b(EYE, 1, -4.5, -3.3, 1, 2, 1), b(ACCENT, -3.5, -14, -1, 1, 6, 1), b(ACCENT, -.5, -16, -1, 1, 8, 1), b(ACCENT, 2.5, -14, -1, 1, 6, 1)])] +
    [(f'leg{i}', ((-1 if i % 2 == 0 else 1)*4, -11 + i//2*3, 0), None, [b(SECOND, -9 if i % 2 == 0 else 0, -.75, -.75, 9, 1.5, 1.5), b(SECOND, -10 if i % 2 == 0 else 8.5, -.75, -8, 1.5, 1.5, 8), b(ACCENT, -9.8 if i % 2 == 0 else 8.8, -.4, -11, 1, 1, 3)]) for i in range(6)]),
 'person': (64, 64, [('body', (0, 0, 0), None, [(16, 16, -4, 0, -2, 8, 12, 4)]), ('head', (0, 0, 0), None, [(0, 0, -4, -8, -4, 8, 8, 8), (32, 0, -4, -8, -4, 8, 8, 8, .5)]),
    ('rightArm', (-5, 2, 0), None, [(40, 16, -3, -2, -2, 4, 12, 4)]), ('leftArm', (5, 2, 0), None, [(40, 16, -1, -2, -2, 4, 12, 4, 0, True)]), ('rightLeg', (-1.9, 12, 0), None, [(0, 16, -2, 0, -2, 4, 12, 4)]), ('leftLeg', (1.9, 12, 0), None, [(0, 16, -2, 0, -2, 4, 12, 4, 0, True)])]),
 'brown_bear': (128, 64, [('body', (-2, 9, 12), (90, 0, 0), [(0, 19, -5, -13, -7, 14, 14, 11), (39, 0, -4, -25, -7, 12, 12, 10)]), ('head', (0, 10, -16), None, [(0, 0, -3.5, -3, -3, 7, 7, 7), (0, 44, -2.5, 1, -6, 5, 3, 3), (26, 0, -4.5, -4, -1, 2, 2, 1), (26, 0, 2.5, -4, -1, 2, 2, 1, 0, True)]),
    ('leg0', (-3.5, 14, -8), None, [(50, 40, -2, 0, -2, 4, 10, 6)]), ('leg1', (3.5, 14, -8), None, [(50, 40, -2, 0, -2, 4, 10, 6)]), ('leg2', (-4.5, 14, 6), None, [(50, 22, -2, 0, -2, 4, 10, 8)]), ('leg3', (4.5, 14, 6), None, [(50, 22, -2, 0, -2, 4, 10, 8)])]),
 'rust_mite': (64, 32, [('body', (0, 15, 0), None, [(0, 0, -3, -3, -3, 6, 6, 6)]), ('back', (0, 15, 9), None, [(0, 12, -5, -4, -6, 10, 8, 12)]), ('head', (0, 15, -3), None, [(32, 4, -4, -4, -8, 8, 8, 8)])] +
    [(f'leg{i}', (-4 if i % 2 == 0 else 4, 15, 2 - i//2), (0, (1 if i % 2 == 0 else -1)*y, (-1 if i % 2 == 0 else 1)*z), [(18, 0, -15 if i % 2 == 0 else -1, -1, -1, 16, 2, 2, 0, i % 2 == 1)]) for i, (y, z) in enumerate([(45, 45)]*2 + [(22.5, 33.3)]*2 + [(-22.5, 33.3)]*2 + [(-45, 45)]*2)]),
}
def cube(q, p):
    u, v, x, y, z, w, h, d, *more = q; c = {'origin': [num(p[0] + x), num(24 - p[1] - y - h), num(p[2] + z)], 'size': [w, h, d], 'uv': [u, v]}
    if more and more[0]: c['inflate'] = more[0]
    if len(more) > 1 and more[1]: c['mirror'] = True
    return c
def geometry(name, tw, th, bones, wide=3, high=3): return {'description': {'identifier': f'geometry.ff.{name}', 'texture_width': tw, 'texture_height': th, 'visible_bounds_width': wide, 'visible_bounds_height': high, 'visible_bounds_offset': [0, 1, 0]}, 'bones': bones}
def shape(n):
    tw, th, parts = SHAPES[n]; bones = [{'name': name, 'pivot': [num(p[0]), num(24 - p[1]), num(p[2])], **({'rotation': list(r)} if r else {}), 'cubes': [cube(q, p) for q in bs]} for name, p, r, bs in parts]
    if n == 'person': bones.append({'name': 'rightItem', 'parent': 'rightArm', 'pivot': [-6, 15, 1]})
    return geometry(n, tw, th, bones, 4, 5)
MOVE, FAST = 'q.modified_distance_moved*38.17', 'q.modified_move_speed'
def walks(n, amount=63, order=(0, 180, 180, 0)): return {f'leg{i}': {'rotation': [f'math.cos({MOVE}+{order[i % 4]})*{amount}*{FAST}', 0, 0]} for i in range(n)}
sway = lambda f, a, off=0: f'math.sin(q.life_time*{f}+{off})*{a}'   # Java counts radians a tick; here it is degrees a second
STOOP = {'body': {'rotation': [25.8, 0, 0], 'position': [0, -1.4, -5]}, 'head': {'position': [0, -1.4, -5]},
    'rightLeg': {'rotation': [f'math.cos({MOVE})*50*{FAST}', 0, 0]}, 'leftLeg': {'rotation': [f'math.cos({MOVE}+180)*50*{FAST}', 0, 0]},
    **{f'{s}Arm': {'position': [0, -1, -4], 'rotation': [f'q.has_target ? (-69+math.sin(q.life_time*172)*8.6-math.sin(math.clamp(v.attack_time,0,1)*180)*40) : math.cos({MOVE}+{o})*40*{FAST}', 0, 0]} for s, o in (('right', 180), ('left', 0))}}
MOVES = {
 'ringtail': {**walks(4), 'tail': {'rotation': [20, sway(137.5, 14.3), 0]}},
 'clatterling': {f'leg{i}': {'rotation': [0, f'math.cos({MOVE}+{(0, 180, 180, 0)[i % 4]})*40*{FAST}+{num((1 - i//2)*(-20 if i % 2 == 0 else 20))}', 0]} for i in range(6)},
 'watchlight': {**{f'leg{i}': {'rotation': [0, 'q.life_time*22.9', 0]} for i in range(4)}, 'body': {'rotation': [0, 'q.life_time*22.9', 0]}, 'tail': {'rotation': [0, 0, sway(91.7, 6.9)]}},
 'pale_weaver': {**{f'leg{i}': {'rotation': [0, f'{s}math.cos(q.life_time*103+{57*i})*14.3', f'{num((1 if i % 2 else -1)*(1 - i//2)*-25.8)}{"+" if i % 2 else "-"}math.sin(q.life_time*126+{num(74.5*i)})*12.6']} for i in range(6) for s in ['' if i % 2 else '-']}, **{k: {'position': [0, sway(68.8, 1.5), 0]} for k in ('body', 'head')}},
 'stoop': STOOP,
 'person': {'rightLeg': STOOP['rightLeg'], 'leftLeg': STOOP['leftLeg'], 'leftArm': {'rotation': [f'math.cos({MOVE})*50*{FAST}', 0, 0]}, 'rightArm': {'rotation': [f'math.cos({MOVE}+180)*50*{FAST}', 0, 0]}},
 'brown_bear': walks(4, 50),
 'rust_mite': {f'leg{i}': {'rotation': [0, f'{"-" if i % 2 == 0 else ""}math.cos({MOVE}*2+{(0, 180, 90, 270)[i//2]})*23*{FAST}', f'{"" if i % 2 == 0 else "-"}math.abs(math.sin({MOVE}+{(0, 180, 90, 270)[i//2]}))*23*{FAST}']} for i in range(8)},
 'rift': {'body': {'position': [0, sway(57.3, 1.6), 0]}, 'a': {'rotation': [0, 0, 'q.life_time*30'], 'scale': f'1+{sway(126, .06)}'}, 'b': {'rotation': [0, 0, 'q.life_time*-46'], 'scale': f'1+{sway(126, .08, 57)}'}},
}

# ---------------------------------------------------------------- creatures: health, speed, damage, armor, experience, width, height
WALK = {'minecraft:movement.basic': {}, 'minecraft:jump.static': {}, 'minecraft:navigation.walk': {'can_path_over_water': True, 'avoid_damage_blocks': True, 'avoid_water': True}, 'minecraft:can_climb': {}}
seen = lambda far, more=None: {'priority': 2, 'must_see': True, 'must_see_forget_duration': 10, 'reselect_targets': True, 'within_radius': far, 'entity_types': [{'filters': {'all_of': [{'test': 'is_family', 'subject': 'other', 'value': 'player'}, *(more or [])]}, 'max_dist': far}]}
FIGHT = lambda far, fast=1: {**WALK, 'minecraft:behavior.float': {'priority': 0}, 'minecraft:behavior.hurt_by_target': {'priority': 1}, 'minecraft:behavior.nearest_attackable_target': seen(far), 'minecraft:behavior.melee_box_attack': {'priority': 3, 'speed_multiplier': fast}, 'minecraft:behavior.random_stroll': {'priority': 7, 'speed_multiplier': .7},
    'minecraft:behavior.look_at_player': {'priority': 8, 'look_distance': 8}, 'minecraft:behavior.random_look_around': {'priority': 9}}
KEEP = {'minecraft:persistent': {}}
AWAY = {'minecraft:despawn': {'despawn_from_distance': {'min_distance': 32, 'max_distance': 128}}}
def boss(name, far=40): return {'minecraft:boss': {'name': WORDS[f'entity.flintfall.{name}'], 'hud_range': far, 'should_darken_sky': False}, 'minecraft:fire_immune': True, **KEEP}
def rusty(hp, speed, dmg, armor, xp, far=28, **more): return dict(hp=hp, speed=speed, dmg=dmg, armor=armor, xp=xp, w=.6, h=1.9, family=['ff_rust', 'monster'], body={**FIGHT(far), **more.pop('body', AWAY)}, shape='person', move='stoop', eggs=True, voice='rusty', **more)
FOOD = [bed(i) for i in ('minecraft:egg', *(f'flintfall:{f}' for f in ('pear', 'cherry', 'plum', 'peach', 'fig', 'blueberries', 'cranberries')), 'minecraft:apple')]
CREATURES = {
 'ringtail': dict(hp=8, speed=.26, xp='q.last_hit_by_player?Math.Random(1,3):0', w=.6, h=.6, family=['ringtail', 'animal'], baby=True, voice='fox', body={**WALK, 'minecraft:behavior.float': {'priority': 0}, 'minecraft:behavior.panic': {'priority': 1, 'speed_multiplier': 1.6},
    'minecraft:behavior.avoid_mob_type': {'priority': 2, 'entity_types': [{'filters': {'all_of': [{'test': 'is_family', 'subject': 'other', 'value': 'player'}, {'test': 'is_sneaking', 'subject': 'other', 'value': False}]}, 'max_dist': 6, 'walk_speed_multiplier': 1.1, 'sprint_speed_multiplier': 1.4}]},
    'minecraft:behavior.breed': {'priority': 3}, 'minecraft:breedable': {'require_tame': False, 'breeds_with': {'mate_type': P + 'ringtail', 'baby_type': P + 'ringtail', 'breed_event': {'event': 'minecraft:entity_born', 'target': 'baby'}}, 'breed_items': FOOD}, 'minecraft:behavior.random_stroll': {'priority': 6}, 'minecraft:behavior.random_look_around': {'priority': 8}}),
 'clatterling': dict(hp=8, speed=.3, dmg=2.5, armor=5, xp=3, w=.7, h=.5, family=['clatterling', 'ff_rust', 'monster'], voice='clatter', body={**FIGHT(16, 1.15), **AWAY, 'minecraft:behavior.leap_at_target': {'priority': 2, 'yd': .35, 'must_be_on_ground': True}, 'minecraft:behavior.hurt_by_target': {'priority': 1, 'alert_same_type': True}}),
 'watchlight': dict(hp=26, speed=.1, armor=6, xp=12, w=.8, h=1.2, family=['watchlight', 'ff_rust', 'monster'], voice='light', bright=True, body={**AWAY, 'minecraft:movement.hover': {}, 'minecraft:navigation.hover': {'can_path_from_air': True}, 'minecraft:flying_speed': {'value': .06}, 'minecraft:can_fly': {}, 'minecraft:behavior.random_hover': {'priority': 6, 'xz_dist': 8, 'y_dist': 4, 'y_offset': -1, 'interval': 1, 'hover_height': [1, 3]}, 'minecraft:behavior.look_at_player': {'priority': 5, 'look_distance': 20, 'probability': .5}}),
 'rustwalker': rusty(18, .24, 3.5, 2, 5), 'rust_slinger': rusty(16, .23, 3, 1, 5, 24, shooter=True),
 'rust_warden': rusty(160, .25, 8, 8, 120, 40, scale=1.7, knock=.9, body=boss('rust_warden')),
 'rust_mite': dict(hp=9, speed=.3, dmg=2.5, armor=4, xp=5, w=.95, h=.6, scale=.7, family=['ff_rust', 'arthropod', 'monster'], voice='mite', body={**FIGHT(16), **AWAY, 'minecraft:navigation.walk': None, 'minecraft:navigation.climb': {'can_path_over_water': True}, 'minecraft:behavior.leap_at_target': {'priority': 2, 'yd': .4}}),
 'brown_bear': dict(hp=40, speed=.25, dmg=6, xp='q.last_hit_by_player?Math.Random(1,3):0', w=1.4, h=1.4, draw=1.2, family=['brown_bear', 'animal'], baby=True, voice='bear', body={**WALK, 'minecraft:behavior.float': {'priority': 0}, 'minecraft:behavior.hurt_by_target': {'priority': 1, 'alert_same_type': True}, 'minecraft:behavior.random_stroll': {'priority': 5}, 'minecraft:behavior.look_at_player': {'priority': 6, 'look_distance': 6}, 'minecraft:behavior.random_look_around': {'priority': 7}},
    grown={'minecraft:behavior.nearest_attackable_target': seen(7, [{'test': 'is_sneaking', 'subject': 'other', 'value': False}]), 'minecraft:behavior.melee_box_attack': {'priority': 2, 'speed_multiplier': 1.25}}),
 'pale_weaver': dict(hp=240, speed=.1, dmg=3, armor=6, xp=200, w=1.1, h=2.9, knock=.8, family=['monster'], voice='weaver', bright=True, body={**boss('pale_weaver'), 'minecraft:can_fly': {}, 'minecraft:movement.hover': {}, 'minecraft:navigation.hover': {'can_path_from_air': True}, 'minecraft:behavior.look_at_player': {'priority': 5, 'look_distance': 30, 'probability': 1}}),
 'trader': dict(hp=40, speed=.45, w=.6, h=1.9, family=['ff_trader', 'mob'], shape='person', move='person', voice='trader', skins=4, body={**WALK, **KEEP, 'minecraft:behavior.float': {'priority': 0}, 'minecraft:behavior.trade_with_player': {'priority': 1}, 'minecraft:behavior.look_at_trading_player': {'priority': 2}, 'minecraft:behavior.panic': {'priority': 3, 'speed_multiplier': .6},
    'minecraft:behavior.random_stroll': {'priority': 8, 'speed_multiplier': .4}, 'minecraft:behavior.look_at_player': {'priority': 9, 'look_distance': 6}, 'minecraft:home': {'restriction_radius': 6, 'restriction_type': 'random_movement'}, 'minecraft:behavior.move_towards_home_restriction': {'priority': 4, 'speed_multiplier': .5}}),
}
WILD = ('rustwalker', 'rust_slinger', 'rust_mite', 'clatterling', 'watchlight')
KINDS = ['farmer', 'smith', 'tailor', 'treasure']
def buy(n, c, g): return ({'item': n, 'quantity': c}, {'item': P + 'rusty_gear', 'quantity': g}, 8)
def sell(n, c, g): return ({'item': P + 'rusty_gear', 'quantity': g}, {'item': n, 'quantity': c}, 5)
M = 'minecraft:'
TRADES = [[buy(M + 'wheat', 16, 2), buy(P + 'cheese', 3, 2), buy(P + 'cider_jug', 1, 2), buy(P + 'pickled_vegetables', 6, 2), sell(P + 'flax_seeds', 4, 1), sell(M + 'pumpkin_seeds', 3, 1), sell(M + 'apple', 6, 1), sell(P + 'salt', 6, 1), sell(P + 'skep', 1, 4)],
  [buy(P + 'copper_plate', 2, 2), buy(P + 'silver_ingot', 1, 4), buy(M + 'gold_ingot', 1, 5), buy(M + 'charcoal', 16, 1), sell(P + 'tin_nugget', 5, 2), sell(P + 'zinc_nugget', 5, 2), sell(P + 'bismuth_nugget', 5, 2), sell(M + 'raw_iron', 4, 4), sell(P + 'bronze_hammer', 1, 9)],
  [buy(P + 'linen', 4, 3), buy(M + 'leather', 3, 3), buy(M + 'string', 12, 1), sell(P + 'linen_sack', 1, 5), sell(P + 'linen_chestplate', 1, 8), sell(P + 'linen_bandage', 3, 2), sell(M + 'white_wool', 4, 2), sell(P + 'backpack', 1, 16)],
  [buy(P + 'electrum_ingot', 1, 7), buy(P + 'spirits_jug', 1, 4), buy(P + 'blue_cheese', 3, 3), sell(P + 'bronze_chisel', 1, 8), sell(P + 'brass_lantern', 2, 4), sell(P + 'chrono_gear', 1, 14), ({'item': P + 'rusty_gear', 'quantity': 12}, {'item': P + 'vault_map'}, 3), ({'item': P + 'rusty_gear', 'quantity': 18}, {'item': P + 'loom_map'}, 3)]]
NAMED = {**json.loads((BP.parents[1]/'tools/flintfall.json').read_text())['same']} if 'same' in json.loads((BP.parents[1]/'tools/flintfall.json').read_text()) else {}
def real(i):
    """Where both mods had the same thing, the Stone Age one is used."""
    n = i.removeprefix(P); return bed(NAMED[n]) if i.startswith(P) and n in NAMED else i
def creature(n, d):
    c = {'minecraft:type_family': {'family': [*d['family'], 'mob']}, 'minecraft:health': {'value': d['hp'], 'max': d['hp']}, 'minecraft:movement': {'value': d['speed']}, 'minecraft:collision_box': {'width': d['w'], 'height': d['h']}, 'minecraft:scale': {'value': d.get('scale', 1)},
        'minecraft:physics': {} if not d.get('bright') else {'has_gravity': False}, 'minecraft:pushable': {'is_pushable': True, 'is_pushable_by_piston': True}, 'minecraft:nameable': {}, 'minecraft:breathable': {'total_supply': 15, 'suffocate_time': 0}, 'minecraft:conditional_bandwidth_optimization': {}, 'minecraft:follow_range': {'value': 40, 'max': 48}, **{k: v for k, v in d['body'].items() if v is not None}}
    if d.get('bright'): c['minecraft:breathable']['breathes_water'] = True
    if d.get('dmg'): c['minecraft:attack'] = {'damage': d['dmg']}
    if d.get('knock'): c['minecraft:knockback_resistance'] = {'value': d['knock']}
    if d.get('xp'): c['minecraft:experience_reward'] = {'on_death': d['xp'] if isinstance(d['xp'], str) else f"q.last_hit_by_player?{d['xp']}:0"}
    if (DATA/f'flintfall/loot_table/entities/{n}.json').exists(): c['minecraft:loot'] = {'table': table(f'entities/{n}', pools(load(DATA/f'flintfall/loot_table/entities/{n}.json'), lambda q: True))}
    hits = []
    if d.get('shield'): hits.append({'on_damage': {'filters': {'test': 'bool_property', 'domain': P + 'shield', 'value': True}}, 'cause': 'all', 'damage_multiplier': .08})
    if d.get('bright'): hits.append({'cause': 'fall', 'deals_damage': 'no'})
    if d.get('armor'): hits.append({'cause': 'all', 'damage_multiplier': round(1 - d['armor']*.034, 2)})
    if hits: c['minecraft:damage_sensor'] = {'triggers': hits}
    groups, events = {}, {'minecraft:entity_spawned': {}}
    if d.get('shooter'): c.pop('minecraft:behavior.melee_box_attack'); c['minecraft:behavior.ranged_attack'] = {'priority': 3, 'attack_interval_min': 2.25, 'attack_interval_max': 2.25, 'attack_radius': 14}; c['minecraft:shooter'] = {'def': 'minecraft:arrow'}
    if d.get('baby'):
        groups = {P + 'baby': {'minecraft:is_baby': {}, 'minecraft:scale': {'value': .55}, 'minecraft:ageable': {'duration': 1200, 'grow_up': {'event': 'minecraft:ageable_grow_up', 'target': 'self'}}, 'minecraft:behavior.follow_parent': {'priority': 4, 'speed_multiplier': 1.1}}, P + 'grown': d.get('grown') or {'minecraft:is_tamed': None}}
        if not d.get('grown'): del groups[P + 'grown']
        g = [P + 'grown'] if d.get('grown') else []; grow = {'add': {'component_groups': g}} if g else {}
        events = {'minecraft:entity_spawned': grow, 'minecraft:entity_born': {'add': {'component_groups': [P + 'baby']}}, 'minecraft:ageable_grow_up': {'remove': {'component_groups': [P + 'baby']}, **grow}}
    if d.get('skins'):
        for i, k in enumerate(KINDS):
            write(BP/f'trading/flint_{k}.json', {'tiers': [{'trades': [{'wants': [{**a, 'item': real(a['item'])}], 'gives': [{**g, 'item': real(g['item'])}], 'max_uses': m, 'reward_exp': False} for a, g, m in TRADES[i]]}]})
            name = f'entity.flintfall:trader.{k}'; groups[P + k] = {'minecraft:variant': {'value': i}, 'minecraft:trade_table': {'display_name': name, 'table': f'trading/flint_{k}.json', 'convert_trades_economy': True, 'persist_trades': True}}
            events[P + k] = {'add': {'component_groups': [P + k]}}; WORDS2[name] = WORDS[f'entity.flintfall.trader.{k}']
        events['minecraft:entity_spawned'] = {'randomize': [{'weight': 1, 'add': {'component_groups': [P + k]}} for k in KINDS]}
    if d.get('shield'): props = {P + 'shield': {'type': 'bool', 'default': True}}
    # Those that turn up by themselves are told apart from those a script or a spawn egg brings.
    elif n in WILD: props = {P + 'wild': {'type': 'bool', 'default': False}}; events[P + 'wild'] = {'set_property': {P + 'wild': True}}
    else: props = None
    write(BP/f'entities/flint/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': P + n, 'spawn_category': 'monster' if 'monster' in d['family'] else 'creature', 'is_spawnable': True, 'is_summonable': True, **({'properties': props} if props else {})}, **({'component_groups': groups} if groups else {}), 'components': c, 'events': events}})
    skins = [f'{n}_{i}' for i in range(d['skins'])] if d.get('skins') else [n]
    for s in skins: picture(f'entity/{s}', f'entity/flint/{s}')
    icon(f'{n}_spawn_egg'); ctrl = 'controller.render.ff_skins' if d.get('skins') else 'controller.render.ff_bright' if d.get('bright') else 'controller.render.default'; move = d.get('move', n)
    write(RP/f'entity/flint/{n}.entity.json', client(n, {('default' if i == 0 else f's{i}'): f'textures/entity/flint/{s}' for i, s in enumerate(skins)}, f'geometry.ff.{d.get("shape", n)}', {'walk': f'animation.ff.{move}', 'look': 'animation.common.look_at_target'}, ['walk', *([] if n == 'watchlight' else ['look'])], ctrl,
        egg=f'ff_{n}_spawn_egg', scale=d.get('draw')))
    WORDS2[f'entity.flintfall:{n}.name'] = WORDS[f'entity.flintfall.{n}']; WORDS2[f'item.spawn_egg.entity.flintfall:{n}.name'] = WORDS[f'item.flintfall.{n}_spawn_egg']
def client(n, textures, geo, anims, animate, ctrl, material='entity_alphatest', egg=None, scale=None, attach=False, pre=None):
    return {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': P + n, 'materials': {'default': material}, 'textures': textures, 'geometry': geo if isinstance(geo, dict) else {'default': geo}, 'animations': anims, 'scripts': {**({'scale': str(scale)} if scale else {}), **({'pre_animation': pre} if pre else {}), 'animate': animate},
        'render_controllers': ctrl if isinstance(ctrl, list) else [ctrl], **({'enable_attachables': True} if attach else {}), **({'spawn_egg': {'texture': egg, 'texture_index': 0}} if egg else {})}}}
def picture(src, to): p = RP/f'textures/{to}.png'; p.parent.mkdir(parents=True, exist_ok=True); Image.open(ASSETS/f'textures/{src}.png').convert('RGBA').save(p)
WORDS2 = {}

# where they roam: weight, group, light, and between which heights
def biome(*names): return {'any_of': [{'test': 'has_biome_tag', 'operator': '==', 'value': b} for b in names]}
OVER, FOREST = {'test': 'has_biome_tag', 'operator': '==', 'value': 'overworld'}, biome('forest', 'taiga', 'plains', 'meadow')
def roams(n, weight, lo, hi, where, monster=True, high=None, most=None):
    base = {'minecraft:weight': {'default': weight}, 'minecraft:herd': {'min_size': lo, 'max_size': hi, **({'event': P + 'wild'} if n in WILD else {})}, 'minecraft:biome_filter': where}
    if monster:
        base |= {'minecraft:brightness_filter': {'min': 0, 'max': 7, 'adjust_for_weather': True}, 'minecraft:difficulty_filter': {'min': 'easy', 'max': 'hard'}, 'minecraft:spawns_underground': {}, 'minecraft:density_limit': {'surface': 0 if high is not None and high < 40 else most or 8, 'underground': most or 8}}
        if high is not None: base['minecraft:height_filter'] = {'min': -64, 'max': high}
        else: base['minecraft:spawns_on_surface'] = {}
        if high is not None and high < 40: base['minecraft:density_limit'].pop('surface')
    else: base |= {'minecraft:spawns_on_surface': {}, 'minecraft:spawns_on_block_filter': ['minecraft:grass_block', 'ls:dry_grass', 'minecraft:podzol'], 'minecraft:brightness_filter': {'min': 8, 'max': 15, 'adjust_for_weather': False}, 'minecraft:density_limit': {'surface': most or 4}}
    write(BP/f'spawn_rules/flint/{n}.json', {'format_version': '1.8.0', 'minecraft:spawn_rules': {'description': {'identifier': P + n, 'population_control': 'monster' if monster else 'animal'}, 'conditions': [base]}})

# ---------------------------------------------------------------- helpers nobody sees or touches
GHOST = {'minecraft:type_family': {'family': ['inanimate', 'ff_show']}, 'minecraft:health': {'value': 20, 'max': 20}, 'minecraft:collision_box': {'width': .01, 'height': .01}, 'minecraft:custom_hit_test': {'hitboxes': [{'width': 0, 'height': 0, 'pivot': [0, 100, 0]}]}, 'minecraft:physics': {'has_gravity': False, 'has_collision': False},
    'minecraft:damage_sensor': {'triggers': [{'cause': 'all', 'deals_damage': 'no'}]}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:fire_immune': True, 'minecraft:persistent': {}, 'minecraft:breathable': {'breathes_water': True}, 'minecraft:knockback_resistance': {'value': 1}}
def ghost(n, props, more=None):
    write(BP/f'entities/flint/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': P + n, 'is_spawnable': False, 'is_summonable': True, 'properties': {P + k: v for k, v in props.items()}}, 'components': {**GHOST, **(more or {})}}})
whole = lambda hi, lo=0, first=None: {'type': 'int', 'range': [lo, hi], 'default': lo if first is None else first, 'client_sync': True}
part = lambda lo, hi, first: {'type': 'float', 'range': [float(lo), float(hi)], 'default': float(first), 'client_sync': True}
prop = lambda n: f"q.property('{P}{n}')"
LOOKS = ['stone', 'flint', 'clay', 'hot', 'copper', 'bronze', 'bismuth_bronze', 'black_bronze', 'brass', 'silver', 'gold', 'electrum', 'iron', 'steel', 'tin', 'zinc', 'bismuth', 'wood', 'ice', 'water', 'brine', 'lime', 'amber', 'berry', 'honey', 'mash', 'tannin', 'feed']
TINT = dict(hot='#ff8a28', copper='#d3754a', bronze='#bf933c', bismuth_bronze='#b8a05a', black_bronze='#5a4450', brass='#e0c050', silver='#e4eaf0', gold='#f5c83a', electrum='#eedd90', iron='#c9c9c9', steel='#8b98a8', tin='#c8d0d2', zinc='#a9b4b8', bismuth='#b7a3b4', stone='#8d8d8d', flint='#3c3b3d', clay='#a3a8b8', wood='#9c7f4e', ice='#9cc0f4', water='#3f6fd8', brine='#7fa8b8', lime='#eef0ea', amber='#d9a03c', berry='#8c2440', honey='#e8b24a', mash='#b07a34', tannin='#6a3c1c', feed='#c9a94e')
def looks():
    """A square of colour with a little life in it for every stuff that shapes are made of; the lower half is for the marks."""
    import random
    for i, n in enumerate(LOOKS):
        rnd = random.Random(i); base = tuple(int(TINT[n][k:k + 2], 16) for k in (1, 3, 5)); img = Image.new('RGBA', (16, 32))
        for y in range(16):
            for x in range(16): k = rnd.choice((.9, .96, 1, 1, 1.05)); img.putpixel((x, y), (*(min(255, round(v*k)) for v in base), 255))
        for y in range(16, 32):
            for x in range(16): edge = x % 2 == 0 and y % 2 == 0; img.putpixel((x, y), ((255, 150, 40, 190) if x < 8 else (90, 230, 110, 150)))
        p = RP/f'textures/entity/flint/look_{n}.png'; p.parent.mkdir(parents=True, exist_ok=True); img.save(p)
def grid():
    bones, show = [], []
    for z in range(8):
        for x in range(8):
            o = [num(6 - 2*x), 0, 2*z - 8]; i = z*8 + x; u = {'uv': [x*2, z*2], 'uv_size': [2, 2]}
            bones.append({'name': f'c{i}', 'pivot': [0, 0, 0], 'cubes': [{'origin': o, 'size': [2, 2, 2], 'uv': {f: u for f in ('north', 'south', 'east', 'west', 'up', 'down')}}]})
            for k, at in (('m', 0), ('g', 8)): v = {'uv': [at + x % 4*2, 16 + z % 4*2], 'uv_size': [2, 2]}; bones.append({'name': f'{k}{i}', 'pivot': [0, 0, 0], 'cubes': [{'origin': [o[0] + .3, .06, o[2] + .3], 'size': [1.4, .12, 1.4], 'uv': {f: v for f in ('north', 'south', 'east', 'west', 'up')}}]})
    bit = lambda k, i: f"math.mod(math.floor({prop(f'{k}{i//16}')}/{1 << i % 16}),2)>0.5"
    for i in range(64): show += [{f'c{i}': bit('f', i)}, {f'm{i}': f"{bit('m', i)} && !{prop('green')}"}, {f'g{i}': f"{bit('m', i)} && {prop('green')}"}]
    ghost('grid', {**{f'{k}{i}': whole(65535) for k in 'fm' for i in range(4)}, 'look': whole(len(LOOKS) - 1), 'green': {'type': 'bool', 'default': False, 'client_sync': True}, 'high': part(.1, 16, 1), 'wide': part(.1, 1, 1)})
    write(RP/'entity/flint/grid.entity.json', client('grid', {('default' if i == 0 else n): f'textures/entity/flint/look_{n}' for i, n in enumerate(LOOKS)}, 'geometry.ff.grid', {'size': 'animation.ff.grid'}, ['size'], 'controller.render.ff_grid', 'entity_alphablend'))
    ANIMS['animation.ff.grid'] = {'loop': True, 'bones': {'all': {'scale': [prop('wide'), prop('high'), prop('wide')]}}}
    for q in bones: q['parent'] = 'all'
    CONTROL['controller.render.ff_grid'] = {'arrays': {'textures': {'Array.looks': ['Texture.default', *(f'Texture.{n}' for n in LOOKS[1:])]}}, 'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': [f"Array.looks[{prop('look')}]"], 'part_visibility': [{'all': True}, *show]}
    return geometry('grid', 16, 32, [{'name': 'all', 'pivot': [0, 0, 0]}, *bones], 2, 2)
def works():
    """Everything that turns or goes up and down: axles, wheels, rotors, the helve hammer and the press. Boxes are as Java has them, and z points where the machine looks."""
    import random
    img = Image.new('RGBA', (64, 16)); rnd = random.Random(5)
    for i, tint in enumerate(((178, 146, 92), (112, 84, 48), (222, 212, 188), (214, 214, 214))):
        for y in range(16):
            for x in range(16): k = (.9 if (x*7 + i) % 5 == 0 and i < 2 else 1)*rnd.choice((.95, 1, 1, 1.04)); img.putpixel((i*16 + x, y), (*(min(255, round(v*k)) for v in tint), 255))
    p = RP/'textures/entity/flint/works.png'; p.parent.mkdir(parents=True, exist_ok=True); img.save(p)
    LOG, DARK, LINEN, IRON = 0, 16, 32, 48
    def box(t, x0, y0, z0, x1, y1, z1):
        w, h, d = x1 - x0, y1 - y0, z1 - z0; f = lambda a, c: {'uv': [t, 0], 'uv_size': [min(16, a), min(16, c)]}
        return {'origin': [num(x0 - 8), num(y0), num(8 - z1)], 'size': [num(w), num(h), num(d)], 'uv': {'north': f(w, h), 'south': f(w, h), 'east': f(d, h), 'west': f(d, h), 'up': f(w, d), 'down': f(w, d)}}
    mid = [0, 8, 0]; bone = lambda n, cubes=None, parent=None, turn=0, pivot=mid: {'name': n, 'pivot': pivot, **({'parent': parent} if parent else {}), **({'rotation': [0, 0, turn]} if turn else {}), **({'cubes': cubes} if cubes else {})}
    base = [bone('all'), bone('turn', None, 'all')]; out = {}
    out['axle'] = [bone('all'), bone('turn', [box(LOG, 6, 6, 0, 10, 10, 16), box(DARK, 5, 5, 7, 11, 11, 9)], 'all')]
    out['wheel'] = [bone('all'), bone('turn', [box(LOG, 6, 6, 0, 10, 10, 16)], 'all')] + [bone(f'b{i}', [q for z in (1, 13) for q in (box(LOG, 7, 10, z, 9, 26, z + 2), box(DARK, 0, 25, z, 16, 27, z + 2))] + [box(DARK, 7.5, 21, 0, 8.5, 31, 16)], 'turn', 45*i) for i in range(8)]
    out['rotor'] = [bone('all'), bone('turn', [box(DARK, 5, 5, 6, 11, 11, 13), box(LOG, 6, 6, 0, 10, 10, 6)], 'all')] + [bone(f'b{i}', [box(LOG, 7, 10 + k*14, 9, 9, 24 + k*14, 11) for k in range(4)] + [box(DARK, 5, 20 + k*13, 9.5, 20, 21 + k*13, 10.5) for k in range(4)], 'turn', 90*i) for i in range(4)] + [bone(f'sail{i}', [box(LINEN, 9, 20 + k*13, 10, 20, 34 + k*13, 10.4) for k in range(3)], 'turn', 90*i) for i in range(4)]
    out['helve'] = [bone('all'), bone('arm', [box(LOG, 7, 11, 0, 9, 13, 26), box(IRON, 5, 8, 21, 11, 15, 27)], 'all', 0, [0, 12, 1.6])]
    out['plate'] = [bone('all'), bone('plate', [box(LOG, 4, 9, 4, 12, 10.5, 12), box(LOG, 7, 10, 7, 9, 16, 9)], 'all')]
    ghost('works', {'kind': whole(4), 'up': {'type': 'bool', 'default': False, 'client_sync': True}, 'speed': part(0, 2, 0), 'amount': whole(8)})
    write(RP/'entity/flint/works.entity.json', client('works', {'default': 'textures/entity/flint/works'}, {n: f'geometry.ff.works_{n}' for n in out}, {'go': 'animation.ff.works'}, ['go'], 'controller.render.ff_works', pre=[f"variable.turn = math.mod((math.mod(q.time_stamp, 72000) + q.frame_alpha) * {prop('speed')} * 5, 360);"]))
    ANIMS['animation.ff.works'] = {'loop': True, 'bones': {'all': {'rotation': [f"{prop('up')} ? 90 : 0", 0, 0]}, 'turn': {'rotation': [0, 0, 'variable.turn']}, 'arm': {'rotation': [f"{prop('speed')} > 0 ? math.mod(variable.turn * 1.7, 360) / 20 : 0", 0, 0]}, 'plate': {'position': [0, f"-{prop('amount')}", 0]}}}
    CONTROL['controller.render.ff_works'] = {'arrays': {'geometries': {'Array.kinds': [f'Geometry.{n}' for n in out]}}, 'geometry': f"Array.kinds[{prop('kind')}]", 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.default'], 'part_visibility': [{'*': True}, *({f'sail{i}': f"{prop('amount')} > {i}"} for i in range(4))]}
    return [geometry(f'works_{n}', 64, 16, q, 9 if n == 'rotor' else 4, 9 if n == 'rotor' else 4) for n, q in out.items()]
ANIMS, CONTROL = {}, {}

# ---------------------------------------------------------------- what flies
def stores():
    """The unseen helpers of the chests, as furniture/storage.js wants them, and a sack that has been set down."""
    base = json.loads((BP/'entities/furniture/nightstand_store.json').read_text()); look = json.loads((RP/'entity/furniture/nightstand_store.entity.json').read_text())
    for n, size, w, h in (('trunk', 54, 1.02, .94), ('reed_basket', 9, .95, .75), ('storage_vessel', 27, .8, 1), ('sack', 9, .7, .7)):
        e = json.loads(json.dumps(base)); e['minecraft:entity']['description']['identifier'] = P + n + '_store'; c = e['minecraft:entity']['components']
        c['minecraft:inventory']['inventory_size'] = size; c['minecraft:collision_box'] = {'width': round(w - .2, 2), 'height': round(h - .1, 2)}; c['minecraft:custom_hit_test']['hitboxes'] = [{'width': w, 'height': h, 'pivot': [0, round(h/2, 2), 0]}]
        write(BP/f'entities/flint/{n}_store.json', e); q = json.loads(json.dumps(look)); q['minecraft:client_entity']['description']['identifier'] = P + n + '_store'; write(RP/f'entity/flint/{n}_store.entity.json', q)
        WORDS2[f'entity.flintfall:{n}_store.name'] = {'trunk': WORDS['block.flintfall.trunk'], 'reed_basket': WORDS['block.flintfall.reed_basket'], 'storage_vessel': WORDS['block.flintfall.storage_vessel']}.get(n, 'Linen Sack')
    box = {'origin': [-5, 0, -5], 'size': [10, 10, 10]}
    write(BP/'blocks/flint/sack.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': P + 'sack', 'menu_category': {'category': 'none'}}, 'components': {'minecraft:geometry': 'geometry.ff.sack', 'minecraft:material_instances': {'*': {'texture': 'ffb_sack', 'render_method': 'opaque'}},
        'minecraft:collision_box': box, 'minecraft:selection_box': box, 'minecraft:destructible_by_mining': {'seconds_to_destroy': .4}, 'minecraft:light_dampening': 0, 'minecraft:flammable': True, 'minecraft:loot': 'loot_tables/flint/nothing.json'}}})
    import random; r = random.Random(3); img = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16): t = 205 + r.randint(-9, 9) - (12 if (x + y) % 2 else 0) - (14 if y in (0, 15) else 0); img.putpixel((x, y), (t, t - 12, t - 40, 255))
    for x in range(16): img.putpixel((x, 4), (122, 88, 48, 255))
    img.save(RP/'textures/blocks/flint/sack.png'); WORDS2['tile.flintfall:sack.name'] = 'Linen Sack'
    whole_box = lambda o, s: {'origin': o, 'size': s, 'uv': {f: {'uv': [0, 5], 'uv_size': [s[0] if f in ('north', 'south', 'up', 'down') else s[2], min(10, s[1])]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}}
    tie = {'origin': [-2, 8, -2], 'size': [4, 1, 4], 'uv': {f: {'uv': [0, 4], 'uv_size': [4, 1]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}}
    write(RP/'models/blocks/flintsack.geo.json', {'format_version': '1.21.0', 'minecraft:geometry': [{'description': {'identifier': 'geometry.ff.sack', 'texture_width': 16, 'texture_height': 16, 'visible_bounds_width': 2, 'visible_bounds_height': 2}, 'bones': [{'name': 'all', 'pivot': [0, 0, 0], 'cubes': [whole_box([-5, 0, -5], [10, 7, 10]), whole_box([-4, 7, -4], [8, 1, 8]), tie, whole_box([-3, 9, -3], [6, 2, 6])]}]}]})
def flies():
    fly = lambda dmg, power, grav, more: {'minecraft:collision_box': {'width': .25, 'height': .25}, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:conditional_bandwidth_optimization': {}, 'minecraft:projectile': {'on_hit': {'impact_damage': {'damage': dmg, 'knockback': True, **more}, 'stick_in_ground': {'shake_time': .35}}, 'power': power, 'gravity': grav, 'inertia': .99, 'liquid_inertia': .6, 'uncertainty_base': 1, 'uncertainty_multiplier': 0, 'offset': [0, -.1, 0], 'anchor': 1, 'hit_sound': 'bow.hit'}}
    d = json.loads((BP.parents[1]/'tools/flintfall.json').read_text())['items']
    for n in [k for k, v in d.items() if v['class'] == 'MetalArrow']:
        extra = {'bronze': 1, 'steel': 2, 'iron': 1.5}.get(n.split('_')[0], 1); c = fly([2 + extra, 5 + extra], 3, .05, {'semi_random_diff_damage': True, 'destroy_on_hit': True}); c['minecraft:projectile'] |= {'should_bounce': True, 'on_hit': {**c['minecraft:projectile']['on_hit'], 'arrow_effect': {}}}
        write(BP/f'entities/flint/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': P + n, 'is_spawnable': False, 'is_summonable': True, 'runtime_identifier': 'minecraft:arrow'}, 'components': c}})
        write(RP/f'entity/flint/{n}.entity.json', client(n, {'default': 'textures/entity/arrows'}, 'geometry.arrow', {'move': 'animation.arrow.move'}, ['move'], 'controller.render.arrow', 'arrow', pre=['variable.shake = query.shake_time - query.frame_alpha;', 'variable.shake_power = variable.shake > 0.0 ? -Math.sin(variable.shake * 200.0) * variable.shake : 0.0;'])); WORDS2[f'entity.flintfall:{n}.name'] = WORDS[f'item.flintfall.{n}']
    spears = sorted(k for k, v in d.items() if v['class'] == 'Spear'); c = fly(4, 1.6, .05, {'destroy_on_hit': False}); c['minecraft:projectile']['hit_sound'] = 'item.trident.hit'; del c['minecraft:projectile']['on_hit']['impact_damage']
    def thrown(n, look, geo, comps, props=None): write(BP/f'entities/flint/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {'description': {'identifier': P + n, 'is_spawnable': False, 'is_summonable': True, **({'properties': props} if props else {})}, 'components': comps}})
    c['minecraft:persistent'] = {}; thrown('spear', None, None, c, {P + 'kind': whole(max(1, len(spears) - 1))})
    for s in spears:
        img = Image.open(ASSETS/f'textures/item/{s}.png').convert('RGBA').crop((0, 0, 16, 16)) if (ASSETS/f'textures/item/{s}.png').exists() else Image.new('RGBA', (16, 16), '#8a6a3a'); p = RP/f'textures/entity/flint/{s}.png'; p.parent.mkdir(parents=True, exist_ok=True); img.save(p)
    write(RP/'entity/flint/spear.entity.json', client('spear', {('default' if i == 0 else s): f'textures/entity/flint/{s}' for i, s in enumerate(spears)}, 'geometry.ff.spear', {'move': 'animation.ff.spear'}, ['move'], 'controller.render.ff_spear'))
    CONTROL['controller.render.ff_spear'] = {'arrays': {'textures': {'Array.looks': ['Texture.default', *(f'Texture.{s}' for s in spears[1:])]}}, 'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': [f"Array.looks[{prop('kind')}]"]}
    ANIMS['animation.ff.spear'] = {'loop': True, 'bones': {'body': {'rotation': ['-q.target_x_rotation', '-q.target_y_rotation', 0], 'scale': 1.3}}}
    for n, dmg, tex in (('sling_stone', 0, 'textures/items/flint/loose_stone'), ('ice_shard', 5, 'textures/blocks/ice')):
        c = fly(dmg, 1.35, .03, {'destroy_on_hit': True}); h = c['minecraft:projectile']['on_hit']; h.pop('stick_in_ground'); h['remove_on_hit'] = {}; c['minecraft:projectile']['hit_sound'] = 'hit.stone' if dmg == 0 else 'random.glass'
        if not dmg: h.pop('impact_damage')
        thrown(n, tex, None, c); write(RP/f'entity/flint/{n}.entity.json', client(n, {'default': tex}, 'geometry.item_sprite', {'flying': 'animation.actor.billboard'}, ['flying'], 'controller.render.item_sprite', 'snowball')); WORDS2[f'entity.flintfall:{n}.name'] = 'Sling Stone' if dmg == 0 else 'Ice Shard'
    WORDS2['entity.flintfall:spear.name'] = 'Spear'
    f = {'uv': [0, 0], 'uv_size': [16, 16]}
    return spears, geometry('spear', 16, 16, [{'name': 'body', 'pivot': [0, 0, 0]}, {'name': 'picture', 'parent': 'body', 'pivot': [0, 0, 0], 'rotation': [-45, 0, 0], 'cubes': [{'origin': [0, -8, -8], 'size': [0, 16, 16], 'uv': {'east': {'uv': [0, 0], 'uv_size': [16, 16]}, 'west': {'uv': [16, 0], 'uv_size': [-16, 16]}}}]}])

# ---------------------------------------------------------------- the land
RUINS = biome('forest', 'taiga', 'savanna', 'extreme_hills', 'mesa', 'plains', 'desert', 'meadow')
RUINS['any_of'].append({'test': 'has_biome_tag', 'operator': '==', 'value': 'ice_plains'})
ORCHARD, SOILS = biome('plains', 'meadow', 'forest', 'savanna'), ['minecraft:grass_block', 'minecraft:dirt', 'minecraft:podzol', 'minecraft:coarse_dirt', 'ls:dry_grass', 'ls:frozen_ground']
HARD = [*SOILS, 'minecraft:stone', 'minecraft:gravel', 'minecraft:sand', 'minecraft:red_sand', 'minecraft:andesite', 'minecraft:granite', 'minecraft:diorite', 'minecraft:mycelium', 'minecraft:mud']
def rule(n, feature, where, dist, step='surface_pass'): write(BP/f'feature_rules/flint/{n}.json', {'format_version': '1.13.0', 'minecraft:feature_rules': {'description': {'identifier': P + n, 'places_feature': P + feature}, 'conditions': {'placement_pass': step, 'minecraft:biome_filter': [where]}, 'distribution': dist}})
def feature(kind, n, body): write(BP/f'features/flint/{n}.json', {'format_version': '1.21.40' if kind == 'single_block_feature' else '1.13.0', f'minecraft:{kind}': {'description': {'identifier': P + n}, **body}})
SPAN = {'distribution': 'uniform', 'extent': [0, 15]}
def patch(n, block, states, tries, spread, count, chance, where, on):
    feature('single_block_feature', f'{n}_one', {'places_block': {'name': P + block, 'states': states} if states else P + block, 'enforce_placement_rules': False, 'enforce_survivability_rules': False, 'may_attach_to': {'min_sides_must_attach': 1, 'auto_rotate': False, 'bottom': on}, 'may_replace': ['minecraft:air', 'minecraft:short_grass', 'minecraft:tall_grass', 'minecraft:fern']})
    s = {'distribution': 'triangle', 'extent': [-spread, spread]}
    feature('scatter_feature', n, {'places_feature': f'{P}{n}_one', 'iterations': tries, 'x': s, 'y': 'q.heightmap(v.worldx, v.worldz) - v.worldy', 'z': s, 'coordinate_eval_order': 'xzy'})
    rule(f'{n}_rule', n, where, {'iterations': count, **({'scatter_chance': {'numerator': 1, 'denominator': chance}} if chance > 1 else {}), 'x': SPAN, 'y': 'q.heightmap(v.worldx, v.worldz)', 'z': SPAN, 'coordinate_eval_order': 'xzy'})
def land():
    dry = {'all_of': [OVER, {'test': 'has_biome_tag', 'operator': '!=', 'value': 'ocean'}, {'test': 'has_biome_tag', 'operator': '!=', 'value': 'river'}]}
    for n, tries, count, chance in (('loose_stone', 5, 2, 1), ('loose_flint', 3, 2, 1), ('loose_stick', 6, 1, 1), ('loose_copper', 12, 1, 4), ('loose_tin', 8, 1, 12)): patch(n, n, None, tries, 6, count, chance, FOREST if n == 'loose_stick' else dry, HARD)
    for c in ('onion', 'cabbage', 'turnip', 'parsnip', 'rye', 'soybean', 'spelt', 'peanut', 'amaranth', 'fennel'): patch(f'wild_{c}', f'wild_{c}', None, 8, 4, 1, 22, RUINS, SOILS)
    for c in ('blueberries', 'cranberries'): patch(f'{c}_patch', f'{c}_bush', {P + 'age': 3}, 8, 4, 1, 26, RUINS, SOILS)
    ore = {'name': 'minecraft:stone'}, {'name': 'minecraft:granite'}, {'name': 'minecraft:diorite'}, {'name': 'minecraft:andesite'}, {'name': 'minecraft:deepslate'}, {'name': 'minecraft:tuff'}
    feature('ore_feature', 'bismuth_ore', {'count': 6, 'replace_rules': [{'places_block': P + 'bismuth_ore', 'may_replace': list(ore)}]})
    rule('bismuth_ore_rule', 'bismuth_ore', OVER, {'iterations': 4, 'coordinate_eval_order': 'zyx', 'x': SPAN, 'y': {'distribution': 'triangle', 'extent': [-30, 60]}, 'z': SPAN}, 'underground_pass')
    for t in ('pear', 'cherry', 'plum', 'peach', 'fig'):
        feature('tree_feature', f'{t}_tree', {'trunk': {'trunk_height': {'range_min': 4, 'range_max': 6}, 'trunk_block': 'minecraft:oak_log'}, 'canopy': {'canopy_offset': {'min': -3, 'max': 0}, 'canopy_slope': {'rise': 1, 'run': 2}, 'variation_chance': [{'numerator': 1, 'denominator': 2}]*4, 'leaf_block': P + f'{t}_leaves'}, 'base_block': ['minecraft:dirt'], 'may_grow_on': SOILS, 'may_replace': ['minecraft:air', 'minecraft:short_grass', 'minecraft:tall_grass', 'minecraft:fern', *(f'minecraft:{w}_leaves' for w in WOODS)], 'may_grow_through': SOILS})
        rule(f'{t}_tree_rule', f'{t}_tree', ORCHARD, {'iterations': 1, 'scatter_chance': {'numerator': 1, 'denominator': 34}, 'x': SPAN, 'y': 'q.heightmap(v.worldx, v.worldz)', 'z': SPAN, 'coordinate_eval_order': 'xzy'})
    # Where a ruin belongs only a stone is left while the land is made; the script builds the ruin on it when someone comes near. The script works out the same places.
    feature('single_block_feature', 'site', {'places_block': P + 'site', 'enforce_placement_rules': False, 'enforce_survivability_rules': False})
    for n, (gap, apart, salt) in SITES.items():
        g = f'v.gx = math.floor(v.originx/16/{gap}) + 4096; v.gz = math.floor(v.originz/16/{gap}) + 4096;'; m = gap - apart
        x, z = f'math.mod(v.gx*73 + v.gz*179 + {salt}, {m})', f'math.mod(v.gx*131 + v.gz*57 + {salt*7}, {m})'
        rule(f'{n}_site', 'site', OVER if n == 'archive' else RUINS, {'iterations': f'{g} return (math.floor(v.originx/16) - (v.gx - 4096)*{gap} == {x} && math.floor(v.originz/16) - (v.gz - 4096)*{gap} == {z}) ? 1 : 0;', 'x': 8, 'y': f'-10 + math.mod(math.floor(v.originx/16)*7 + math.floor(v.originz/16)*13 + 81920, 41)' if n == 'archive' else 'q.heightmap(v.worldx, v.worldz)', 'z': 8, 'coordinate_eval_order': 'xzy'}, 'after_surface_pass')
SITES = {'ruin': (12, 5, 204), 'trader_camp': (22, 8, 205), 'vault': (48, 20, 206), 'observatory': (30, 11, 207), 'archive': (26, 9, 208), 'loom_hall': (54, 22, 209)}

# ---------------------------------------------------------------- ruins
def read(path):
    s = io.BytesIO(gzip.open(path).read()); r = lambda f: struct.unpack('>' + f, s.read(struct.calcsize('>' + f)))[0]; text = lambda: s.read(r('H')).decode('utf-8', 'replace')
    def v(t):
        if t in (1, 2, 3, 4, 5, 6): return r(' bhiqfd'[t])
        if t == 7: return list(s.read(r('i')))
        if t == 8: return text()
        if t == 9: k = r('b'); return [v(k) for _ in range(r('i'))]
        if t == 10:
            o = {}
            while (k := r('b')): n = text(); o[n] = v(k)
            return o
        return [r('i' if t == 11 else 'q') for _ in range(r('i'))]
    t = r('b'); text(); return v(t)
class Byte(int): pass
def tag(v):
    if isinstance(v, (Byte, bool)): return 1, struct.pack('<b', v)
    if isinstance(v, int): return 3, struct.pack('<i', v)
    if isinstance(v, str): q = v.encode(); return 8, struct.pack('<H', len(q)) + q
    if isinstance(v, dict): return 10, b''.join(bytes([t]) + tag(k)[1] + d for k, x in v.items() for t, d in [tag(x)]) + b'\0'
    kinds = [tag(x) for x in v]; return 9, bytes([kinds[0][0] if kinds else 0]) + struct.pack('<i', len(v)) + b''.join(d for _, d in kinds)
FACE = {'down': 0, 'up': 1, 'north': 2, 'south': 3, 'west': 4, 'east': 5}
def bedrock(p):
    n, q = p['Name'], p.get('Properties', {}); k = n.split(':')[1]; yes = lambda a: Byte(q.get(a) == 'true')
    if n.startswith(P):
        s = {}
        if 'lit' in q: s[P + 'lit'] = yes('lit')
        if 'seed' in q: s[P + 'seed'] = yes('seed')
        if 'axis' in q: s['minecraft:block_face'] = {'x': 'east', 'y': 'up', 'z': 'north'}[q['axis']]
        if k == 'brass_lantern': s['minecraft:block_face'] = 'down' if q['hanging'] == 'true' else 'up'
        if 'facing' in q: s['minecraft:cardinal_direction'] = q['facing']
        return n, s
    if n == 'living_seasons:quern': return 'ls:quern', None
    NEW = {'bricks': 'brick_block', 'cobweb': 'web', 'snow_block': 'snow', 'water_cauldron': 'cauldron'}
    s = {'barrel': lambda: {'facing_direction': FACE[q['facing']], 'open_bit': Byte(0)}, 'campfire': lambda: {'minecraft:cardinal_direction': q['facing'], 'extinguished': Byte(0)}, 'chest': lambda: {'minecraft:cardinal_direction': q['facing']},
        'hay_block': lambda: {'pillar_axis': 'y', 'deprecated': 0}, 'polished_basalt': lambda: {'pillar_axis': 'y'}, 'quartz_pillar': lambda: {'pillar_axis': 'y'}, 'lectern': lambda: {'minecraft:cardinal_direction': q['facing'], 'powered_bit': Byte(0)}, 'lightning_rod': lambda: {'facing_direction': 1, 'powered_bit': Byte(0)},
        'soul_lantern': lambda: {'hanging': yes('hanging')}, 'water_cauldron': lambda: {'fill_level': 6, 'cauldron_liquid': 'water'}, 'waxed_exposed_copper_bulb': lambda: {'lit': yes('lit'), 'powered_bit': Byte(0)}, 'deepslate_bricks': dict}.get(k, dict)()
    if k.endswith('_slab'): s = {'minecraft:vertical_half': q['type']}
    return 'minecraft:' + NEW.get(k, k), s
def ruins():
    info = {}; skip = json.loads((BP/'blocks/flint/great_engine.json').read_text())   # fails early when gen_flintfall.py has not run
    for f in sorted((DATA/'flintfall/structure').glob('*.nbt')):
        d = read(f); n = f.stem; w, h, l = d['size']
        if not d['blocks']: continue
        pal = [bedrock(p) for p in d['palette']]; idx = [-1]*(w*h*l); chests = []
        for q in d['blocks']:
            x, y, z = q['pos']; idx[(x*h + y)*l + z] = q['state']
            if 'nbt' in q and 'LootTable' in q['nbt']: chests.append([x, y, z, q['nbt']['LootTable'].split('/')[-1]])
        body = {'format_version': 1, 'size': [w, h, l], 'structure': {'block_indices': [idx, [-1]*len(idx)], 'entities': [], 'palette': {'default': {'block_palette': [{'name': a, 'states': s or {}, 'version': 18168865} for a, s in pal], 'block_position_data': {}}}}, 'structure_world_origin': [0, 0, 0]}
        t, data = tag(body); to = BP/f'structures/flintfall/{n}.mcstructure'; to.parent.mkdir(parents=True, exist_ok=True); to.write_bytes(bytes([10, 0, 0]) + data)
        info[n] = {'size': [w, h, l], 'chests': chests, 'who': [[e['nbt']['id'], e['pos'], *([KINDS[e['nbt']['Kind']]] if 'Kind' in e['nbt'] else [])] for e in d['entities']]}
    for f in (DATA/'flintfall/loot_table/chests').glob('*.json'): table(f'chests/{f.stem}', pools(load(f), lambda q: True))
    return info

VOICE = {'fox': (('ambient', 'mob.fox.sniff'), ('hurt', 'mob.fox.hurt'), ('death', 'mob.fox.death')), 'clatter': (('ambient', 'step.chain'), ('hurt', 'hit.copper'), ('death', 'dig.copper')), 'light': (('ambient', 'chime.amethyst_block'), ('hurt', 'hit.lantern'), ('death', 'random.glass')),
    'rusty': (('ambient', 'mob.zombie_villager.say'), ('hurt', 'mob.irongolem.hit'), ('death', 'mob.zombie_villager.death')), 'mite': (('ambient', 'mob.silverfish.say'), ('hurt', 'mob.silverfish.hit'), ('death', 'mob.silverfish.kill')), 'bear': (('ambient', 'mob.polarbear.idle'), ('hurt', 'mob.polarbear.hurt'), ('death', 'mob.polarbear.death')),
    'weaver': (('ambient', 'chime.amethyst_block'), ('hurt', 'mob.player.hurt_freeze'), ('death', 'random.glass')), 'trader': (('ambient', 'mob.wanderingtrader.idle'), ('hurt', 'mob.wanderingtrader.hurt'), ('death', 'mob.wanderingtrader.death'))}
LOW = {'rusty': (.55, .65), 'mite': (.65, .75), 'weaver': (.45, .55)}
def main():
    fresh(BP/'entities/flint', BP/'spawn_rules/flint', BP/'features/flint', BP/'feature_rules/flint', BP/'structures/flintfall', RP/'entity/flint', RP/'textures/entity/flint', BP/'loot_tables/flint/entities', BP/'loot_tables/flint/chests')
    for n, d in CREATURES.items(): creature(n, d)
    roams('ringtail', 5, 1, 2, FOREST, False); roams('brown_bear', 3, 1, 2, biome('taiga', 'forest', 'meadow'), False, most=2)
    roams('clatterling', 35, 3, 5, OVER, high=10); roams('rust_mite', 40, 2, 3, OVER, high=35); roams('rust_slinger', 18, 1, 1, OVER, most=3); roams('rustwalker', 45, 1, 2, OVER); roams('watchlight', 8, 1, 1, OVER, high=0, most=2)
    picture('entity/rift', 'entity/flint/rift'); ghost('rift', {'kind': whole(1)})
    full = {'uv': {'north': {'uv': [0, 0], 'uv_size': [64, 64]}, 'south': {'uv': [0, 0], 'uv_size': [64, 64]}}}
    rift = geometry('rift', 64, 64, [{'name': 'body', 'pivot': [0, 21, 0]}, *({'name': k, 'parent': 'body', 'pivot': [0, 21, 0], 'cubes': [{'origin': [-s, 21 - s, z], 'size': [2*s, 2*s, 0], **full}]} for k, s, z in (('a', 22, 0), ('b', 16, -.8)))], 4, 4)
    write(RP/'entity/flint/rift.entity.json', client('rift', {'default': 'textures/entity/flint/rift'}, 'geometry.ff.rift', {'turn': 'animation.ff.rift', 'face': 'animation.ff.face'}, ['turn', 'face'], 'controller.render.ff_bright', 'entity_alphablend')); WORDS2['entity.flintfall:rift.name'] = WORDS['entity.flintfall.rift']
    ANIMS['animation.ff.face'] = {'loop': True, 'bones': {'body': {'rotation': ['-q.camera_rotation(0)', '180+q.camera_rotation(1)-q.body_y_rotation', 0]}}}
    spears, spear = flies(); looks(); stores(); g = grid(); turning = works(); land(); info = ruins()
    # An item lying or standing somewhere: the helper holds it, and its numbers say how it is turned and how big it is.
    ghost('show', {'size': part(.05, 4, 1), 'flat': whole(3)}, {'minecraft:equippable': {'slots': []}})
    write(RP/'entity/flint/show.entity.json', client('show', {'default': 'textures/entity/flint/look_stone'}, 'geometry.ff.show', {'pose': 'animation.ff.show'}, ['pose'], 'controller.render.ff_unseen', attach=True))
    ANIMS['animation.ff.show'] = {'loop': True, 'bones': {'hold': {'scale': prop('size'), 'rotation': [f"{prop('flat')}==1?90:({prop('flat')}==2?-77:({prop('flat')}==3?-45:0))", f"{prop('flat')}==2?-18:({prop('flat')}==3?-90:0)", 0]}}}
    # Shelves, racks and crates: holds the things themselves, as a note about them would leave things out.
    ghost('keep', {'size': part(.05, 4, 1)}, {'minecraft:inventory': {'container_type': 'container', 'inventory_size': 32, 'can_be_siphoned_from': False}, 'minecraft:type_family': {'family': ['inanimate']}})
    unseen = client('keep', {'default': 'textures/entity/flint/look_stone'}, 'geometry.ff.show', {}, [], 'controller.render.ff_unseen')
    for k in ('animations', 'scripts'): del unseen['minecraft:client_entity']['description'][k]
    write(RP/'entity/flint/keep.entity.json', unseen)
    CONTROL['controller.render.ff_unseen'] = {'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.default'], 'part_visibility': [{'*': False}]}
    CONTROL['controller.render.ff_bright'] = {'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': ['Texture.default'], 'ignore_lighting': True}
    CONTROL['controller.render.ff_skins'] = {'arrays': {'textures': {'Array.skins': ['Texture.default', 'Texture.s1', 'Texture.s2', 'Texture.s3']}}, 'geometry': 'Geometry.default', 'materials': [{'*': 'Material.default'}], 'textures': ['Array.skins[q.variant]']}
    show = geometry('show', 16, 32, [{'name': 'hold', 'pivot': [0, 0, 0]}, {'name': 'rightItem', 'parent': 'hold', 'pivot': [0, 0, 0]}])
    write(RP/'models/entity/flintfall.geo.json', {'format_version': '1.16.0', 'minecraft:geometry': [*(shape(n) for n in SHAPES), rift, g, spear, show, *turning]})
    write(RP/'animations/flintfall.animation.json', {'format_version': '1.8.0', 'animations': {**{f'animation.ff.{n}': {'loop': True, 'bones': q} for n, q in MOVES.items()}, **ANIMS}})
    write(RP/'render_controllers/flintfall.render_controllers.json', {'format_version': '1.10.0', 'render_controllers': CONTROL})
    write(BP/'blocks/flint/site.json', {'format_version': '1.21.120', 'minecraft:block': {'description': {'identifier': P + 'site', 'menu_category': {'category': 'none'}}, 'components': {**{k: v for k, v in load(BP/'blocks/flint/loose_stone.json')['minecraft:block']['components'].items() if k in ('minecraft:geometry', 'minecraft:material_instances', 'minecraft:collision_box', 'minecraft:selection_box')}, 'minecraft:light_dampening': 0, 'minecraft:loot': 'loot_tables/flint/nothing.json'}}})
    write(BP/'scripts/flint/places.js', '// Made by tools/gen_flintworld.py: the ruins, and how their places are worked out.\nexport const SITES = ' + json.dumps({k: dict(gap=a, apart=q, salt=s) for k, (a, q, s) in SITES.items()}) + ';\nexport const RUINS = ' + json.dumps(info) + ';\nexport const SPEARS = ' + json.dumps([P + s for s in spears]) + ';\nexport const LOOKS = ' + json.dumps(LOOKS) + ';\n')
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({k: {'textures': v} for k, v in itemtex.items()}))
    def voices(d):
        for n, c in CREATURES.items(): v = c['voice']; d['entity_sounds']['entities'][P + n] = {'volume': 1, 'pitch': list(LOW.get(v, (.9, 1.1))) if n != 'rust_warden' else .4, 'events': {**dict(VOICE[v]), 'step': {'sound': 'step.stone' if 'ff_rust' in c['family'] else 'step.grass', 'volume': .15}}}
    merge(RP/'sounds.json', voices)
    lang = RP/'texts/en_US.lang'; keep = [q for q in lang.read_text(encoding='utf-8').rstrip().split('\n') if q.split('=')[0] not in WORDS2]; write(lang, '\n'.join(keep + [f'{k}={v}' for k, v in WORDS2.items()]) + '\n')
    print(len(CREATURES), 'creatures', len(info), 'ruins', spears)
if __name__ == '__main__': main()
