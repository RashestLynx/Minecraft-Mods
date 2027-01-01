"""The car, the moon rover, the wagon and the storage trailer, for both editions.
Run: python tools/gen_vehicles.py [java] [bedrock] [--sounds]     (after gen_aircraft.py, whose workbench and drawing it uses)"""
import json, random, sys
import gen_aircraft as A
import gen_beasts as G
from gen_beasts import ASSETS, DATA, BP, RP, Image, write, merge, picture, faces, pack
from gen_camp import noise

LS = DATA/'living_seasons'
CAR_PARTS = {'car_wheel': 'Car Wheel', 'steering_wheel': 'Steering Wheel', 'car_seats': 'Car Seats', 'car_body': 'Car Body'}
CART_PARTS = {'wooden_wheel': 'Wooden Wheel', 'wagon_bed': 'Wagon Bed', 'wagon_cover': 'Wagon Cover', 'horse_harness': 'Horse Harness'}
ROVER_PARTS = {'rover_wheel': 'Rover Wheel'}
RIDES = {'chariot': 'Chariot', 'locomotive': 'Steam Locomotive', 'passenger_car': 'Passenger Car', 'freight_car': 'Freight Car'}
TRAINS = ('locomotive', 'passenger_car', 'freight_car')
TRAIN_PARTS = {'steam_boiler': 'Steam Boiler', 'train_wheel': 'Train Wheel'}
RUBBER = {'tree_tap': 'Tree Tap', 'latex': 'Latex', 'rubber': 'Rubber'}
NAMES = {'car': 'Car', 'wagon': 'Wagon', 'storage_trailer': 'Storage Trailer', 'moon_rover': 'Moon Rover', **RIDES, **TRAIN_PARTS, **CAR_PARTS, **ROVER_PARTS, **CART_PARTS, **RUBBER}
WORDS = {'fuel': 'It needs gasoline. A refinery makes it out of crude oil', 'wrong': 'A car runs on gasoline. A refinery makes it out of crude oil', 'full': 'The tank is full', 'fueled': 'Fuel: %s%%', 'car': 'Forward: drive. Back: brake. It turns where you look. Sneak and use it to open the trunk', 'hud': 'Speed %s   Fuel %s%%',
    'rover': 'Forward: drive. Back: brake. In a space suit you breathe its air while it has power. Sneak and use it to open the trunk', 'flat': 'The battery is empty. Leave it in the sun, or near an oxygenator or a tether that works', 'rover_hud': 'Speed %s   Battery %s%%', 'in_sun': '   Sun', 'at_base': '   Charging',
    'wagon': 'Forward: go. Back: stop. The horses turn where you look', 'no_horse': 'It takes two horses to pull this. Sneak and use the wagon with them close by', 'hitched': '%s hitched up. Sneak and use to let go again', 'one_more': '%s hitched up. A wagon needs one more horse', 'unhitched': 'Let go',
    'nobody': 'Bring your own tame horse closer. A donkey or a mule can pull a storage trailer too', 'no_donkey': 'Donkeys and mules cannot pull a wagon. It takes two horses', 'lost': 'It came loose', 'busy': 'That animal already pulls something', 'no_saddle': 'Put a saddle on it first. The harness fastens to the saddle and the bridle', 'tapped': 'There is no latex left in this one. Try one with its bark on',
    'rails': 'It only runs on rails', 'train': 'Forward: go. Back: stop and go back. Jump: whistle', 'no_coal': 'It needs coal or charcoal. Use the locomotive with some in your hand', 'coal': 'Coal: %s%%', 'coal_full': 'There is no room for more coal', 'train_hud': 'Speed %s   Coal %s%%   Cars %s', 'coupled': 'Coupled. Sneak and use to let go again',
    'uncoupled': 'Let go', 'no_train': 'There is no train on this track close enough. Put it behind the last car', 'no_track': 'There is not enough track behind the train', 'long': 'A locomotive pulls eight cars at most', 'end': 'The track ends here'}

# What a horse wears, around where it stands: collar, girth and breeching. The saddle brings the bridle.
GEAR = [('collar', -7, 1, -14, 2, 10, 3), ('collar', 5, 1, -14, 2, 10, 3), ('breast', -5, 7, -14, 10, 3, 2), ('girth', -6, 2, -9, 12, 12, 2), ('breeching', -6, 4, 7, 12, 5, 4), ('spine', -1, 2, -12, 2, 1, 22), ('brass', -8, 6, -13, 1, 3, 2), ('brass', 7, 6, -13, 1, 3, 2)]
RING, BIT, BOARD, TIED = (7.5, 7, -12), (2.5, -8, -6), (4, 3, -20), (5, 1, -12)
def wheel(n, x, y, z, s, w, kind): return (n, None, (x, y, z), (0, 0, 0), [(kind, -w/2, -s/2, -s/2, w, s, s)])
CAR = (256, 256, [
    ('hull', None, (0, 0, 0), (0, 0, 0), [('floor', -13, 14, -28, 26, 4, 56), ('hood', -11, 7, -28, 22, 7, 16), ('grille', -9, 8, -29, 18, 5, 1), ('trunk', -11, 7, 18, 22, 7, 10), ('door', -13, 7, -12, 2, 7, 30), ('door', 11, 7, -12, 2, 7, 30),
        ('shield', -11, -4, -12, 22, 11, 1), ('dash', -10, 6, -11, 20, 4, 3), ('seat', -9, 10, -4, 8, 4, 8), ('seat', 1, 10, -4, 8, 4, 8), ('back', -9, 1, 3, 8, 9, 2), ('back', 1, 1, 3, 8, 9, 2), ('bench', -10, 10, 8, 20, 4, 8), ('bench_back', -10, 1, 15, 20, 9, 2),
        ('bumper', -13, 15, -31, 26, 3, 3), ('bumper', -13, 15, 28, 26, 3, 3), ('fender', -16, 13, -25, 5, 2, 14), ('fender', 11, 13, -25, 5, 2, 14), ('fender', -16, 13, 12, 5, 2, 14), ('fender', 11, 13, 12, 5, 2, 14), ('bar', -12, -8, 17, 2, 15, 2), ('bar', 10, -8, 17, 2, 15, 2), ('bar_top', -10, -8, 17, 20, 2, 2)]),
    ('handle', None, (5, 5, -8), (-.5, 0, 0), [('handle', -3, -3, 0, 6, 6, 1)]),
    *(wheel(n, x, 19.5, z, 9, 4, 'tire') for n, x, z in (('front_right_wheel', -14, -18), ('front_left_wheel', 14, -18), ('back_right_wheel', -14, 19), ('back_left_wheel', 14, 19)))])
ROVER = (256, 256, [
    ('frame', None, (0, 0, 0), (0, 0, 0), [('frame', -10, 14, -20, 20, 2, 40), ('strut', -12, 17, -16, 24, 2, 2), ('strut', -12, 17, 14, 24, 2, 2), ('foil', -8, 10, -21, 16, 4, 7), ('lamp', -7, 11, -22, 3, 3, 1), ('lamp', 4, 11, -22, 3, 3, 1),
        ('strut', 1, 9, -11, 2, 5, 2), ('console', -3, 6, -12, 11, 3, 3), ('web', -9, 11, -5, 7, 2, 8), ('web', 2, 11, -5, 7, 2, 8), ('web_back', -9, 2, 3, 7, 9, 1), ('web_back', 2, 2, 3, 7, 9, 1), ('foil_box', -9, 8, 7, 18, 6, 12), ('strut', -1, 0, 14, 2, 8, 2), ('solar', -12, -1, 7, 24, 1, 15),
        ('strut', -9, -4, -20, 1, 18, 1), ('dish', -12, -9, -20, 7, 7, 1), ('strut', -9, -6, -23, 1, 1, 3), ('mudguard', -17, 10, -22, 6, 1, 13), ('mudguard', 11, 10, -22, 6, 1, 13), ('mudguard', -17, 10, 9, 6, 1, 13), ('mudguard', 11, 10, 9, 6, 1, 13)]),
    ('handle', None, (5, 7, -8), (-.5, 0, 0), [('grip', -2, -1, 0, 4, 2, 1)]),
    *(wheel(n, x, 18, z, 12, 4, 'wire') for n, x, z in (('front_right_wheel', -14, -15), ('front_left_wheel', 14, -15), ('back_right_wheel', -14, 15), ('back_left_wheel', 14, 15)))])
SHAFTS = lambda x, z, n: ('shafts', None, (0, 12, z), (0, 0, 0), [('shaft', -x - 2, -1, -n, 2, 2, n), ('shaft', x, -1, -n, 2, 2, n), ('yoke', -x, -1, -2, 2*x, 2, 2)])
WAGON = (256, 256, [
    ('bed', None, (0, 0, 0), (0, 0, 0), [('planks', -13, 8, -20, 26, 3, 40), ('rail', -14, 1, -20, 2, 8, 40), ('rail', 12, 1, -20, 2, 8, 40), ('end', -12, 2, 18, 24, 6, 2), ('end', -12, 4, -20, 24, 4, 2), ('box', -12, 3, -14, 24, 3, 7), ('axle', -14, 14, -13, 28, 2, 2), ('axle', -14, 14, 11, 28, 2, 2), ('beam', -3, 11, -14, 6, 3, 28)]),
    ('cover', None, (0, 0, 0), (0, 0, 0), [('cloth', -14, -16, -5, 2, 17, 24), ('cloth', 12, -16, -5, 2, 17, 24), ('cloth_top', -10, -21, -5, 20, 2, 24), ('cloth_bend', -13, -19, -5, 4, 4, 24), ('cloth_bend', 9, -19, -5, 4, 4, 24), ('hoop', -13, -20, -6, 26, 1, 1), ('hoop', -13, -20, 19, 26, 1, 1)]),
    ('shafts', None, (0, 12, -20), (0, 0, 0), [('pole', -1, -1, -48, 2, 2, 48), ('yoke', -20, -1, -4, 40, 2, 2), ('yoke', -14, -2, -46, 28, 2, 2)]), *(wheel(n, x, 24 - s/2, z, s, 2, 'spokes') for n, x, z, s in (('front_right_wheel', -16, -12, 14), ('front_left_wheel', 16, -12, 14), ('back_right_wheel', -16, 12, 16), ('back_left_wheel', 16, 12, 16)))])
TRAILER = (256, 256, [
    ('bed', None, (0, 0, 0), (0, 0, 0), [('planks', -11, 12, -12, 22, 2, 24), ('crate', -10, 1, -11, 20, 11, 22), ('lid', -11, -1, -12, 22, 2, 24), ('strap', -7, -2, -13, 2, 14, 26), ('strap', 5, -2, -13, 2, 14, 26), ('axle', -11, 15, 0, 22, 2, 2), ('beam', -3, 14, -10, 6, 2, 20)]),
    SHAFTS(9, -11, 40), wheel('back_right_wheel', -13, 16, 1, 16, 2, 'spokes'), wheel('back_left_wheel', 13, 16, 1, 16, 2, 'spokes')])
CHARIOT = (256, 256, [
    ('bed', None, (0, 0, 0), (0, 0, 0), [('planks', -10, 12, -6, 20, 2, 17), ('bronze', -10, 1, -8, 20, 12, 2), ('bronze', -12, 4, -7, 2, 9, 13), ('bronze', 10, 4, -7, 2, 9, 13), ('bronze_rim', -11, -1, -9, 22, 2, 3), ('bronze_rim', -12, 2, -7, 2, 2, 13), ('bronze_rim', 10, 2, -7, 2, 2, 13),
        ('axle', -12, 14, 2, 24, 2, 2), ('blade', -23, 14, 2, 6, 1, 2), ('blade', 17, 14, 2, 6, 1, 2)]),
    ('shafts', None, (0, 12, -7), (0, 0, 0), [('pole', -1, -1, -50, 2, 2, 50), ('yoke', -20, -1, -4, 40, 2, 2), ('yoke', -14, -2, -48, 28, 2, 2)]),
    wheel('back_right_wheel', -14, 15, 3, 18, 2, 'spokes'), wheel('back_left_wheel', 14, 15, 3, 18, 2, 'spokes')])
RAILS = lambda wheels: [wheel(f'{n}_{side}_wheel', x, 24 - s/2, z, s, 2, 'train_rim') for n, z, s in wheels for side, x in (('right', -6), ('left', 6))]
LOCOMOTIVE = (256, 256, [
    ('hull', None, (0, 0, 0), (0, 0, 0), [('chassis', -5, 15, -25, 10, 4, 48), ('board', -9, 13, -25, 18, 2, 48), ('boiler', -6, 1, -22, 12, 12, 25), ('boiler', -5, 0, -22, 10, 14, 25), ('smokebox', -5, 2, -24, 10, 10, 2), ('lamp', -2, -4, -23, 4, 4, 3), ('stack', -2, -10, -19, 4, 11, 4), ('stack', -3, -13, -20, 6, 3, 6),
        ('brass_dome', -2, -3, -9, 4, 4, 4), ('brass_dome', -1, -4, -1, 2, 4, 2), ('cab', -9, 3, 3, 2, 10, 13), ('cab', 7, 3, 3, 2, 10, 13), ('cab', -7, 3, 3, 14, 10, 1), ('post', -9, -13, 3, 2, 16, 2), ('post', 7, -13, 3, 2, 16, 2), ('post', -9, -13, 14, 2, 16, 2), ('post', 7, -13, 14, 2, 16, 2), ('cab_roof', -10, -15, 2, 20, 2, 16),
        ('cab', -9, 5, 16, 18, 8, 7), ('coal', -7, 3, 17, 14, 2, 5), ('catcher', -7, 16, -28, 14, 5, 3), ('catcher', -5, 18, -30, 10, 3, 2), ('hook', -1, 15, 23, 2, 2, 4)]),
    *RAILS((('front', -17, 7), ('middle', -5, 10), ('back', 8, 10)))])
PASSENGER = (256, 256, [
    ('hull', None, (0, 0, 0), (0, 0, 0), [('chassis', -5, 15, -20, 10, 3, 40), ('board', -10, 13, -21, 20, 2, 42), ('coach', -10, 4, -21, 2, 9, 42), ('coach', 8, 4, -21, 2, 9, 42), ('coach', -8, 4, -21, 16, 9, 2), ('coach', -8, 4, 19, 16, 9, 2), *(('post', x, -11, z, 2, 15, 2) for x in (-10, 8) for z in (-21, -8, 6, 19)),
        ('coach_roof', -11, -13, -22, 22, 2, 44), ('coach_roof', -7, -15, -20, 14, 2, 40), *(('pew', -8, 9, z, 16, 4, 6) for z in (-16, -3, 10)), *(('pew', -8, 2, z + 6, 16, 11, 1) for z in (-16, -3, 10)), ('hook', -1, 15, -24, 2, 2, 4), ('hook', -1, 15, 20, 2, 2, 4)]),
    *RAILS((('front', -13, 7), ('back', 13, 7)))])
FREIGHT = (256, 256, [
    ('hull', None, (0, 0, 0), (0, 0, 0), [('chassis', -5, 15, -20, 10, 3, 40), ('board', -10, 13, -21, 20, 2, 42), ('boxcar', -9, -4, -20, 18, 17, 40), ('coach_roof', -10, -6, -21, 20, 2, 42), ('door_iron', -10, -2, -6, 1, 14, 12), ('door_iron', 9, -2, -6, 1, 14, 12), ('hook', -1, 15, -24, 2, 2, 4), ('hook', -1, 15, 20, 2, 2, 4)]),
    *RAILS((('front', -13, 7), ('back', 13, 7)))])
MODELS = {'car': CAR, 'moon_rover': ROVER, 'wagon': WAGON, 'storage_trailer': TRAILER, 'chariot': CHARIOT, 'locomotive': LOCOMOTIVE, 'passenger_car': PASSENGER, 'freight_car': FREIGHT}
# Where the traces and the reins end on what two horses pull, and from the front seat to the hands that hold them
ENDS = {'wagon': (-22, BOARD), 'chariot': (-9, (4, -1, -8))}
# Java hangs the gear on each horse, and draws reins and traces from one to the other itself. Bedrock cannot do that, so
# there they are bones of the wagon that are told where the horses stand and how they hold their heads.
HARNESS = (64, 64, [('gear', None, (0, 0, 0), (0, 0, 0), GEAR)])
TEAM = {'wagon': (('a', 12), ('b', -12)), 'chariot': (('a', 12), ('b', -12)), 'storage_trailer': (('a', 0),)}
SIDES = (('l', 1), ('r', -1))
def with_team(n):
    tw, th, parts = MODELS[n]; more = []
    for k, x in TEAM.get(n, ()):
        more.append((f'rig_{k}', None, (0, 24, 0), (0, 0, 0), [(b[0], b[1], b[2] - 24, *b[3:]) for b in GEAR]))
        for q, side in SIDES:
            more.append((f'trace_{k}{q}', None, (x + side * 7, 11, ENDS[n][0]) if n in ENDS else (side * 9, 12, -13), (0, 0, 0), [('trace', -.5, -.5, -64, 1, 1, 64)]))
            more.append((f'rein_{k}{q}', None, (side * ENDS[n][1][0], *ENDS[n][1][1:]) if n in ENDS else (0, 0, 0), (0, 0, 0), [('rein', -.5, -.5, -64, 1, 1, 64)]))
    return (tw, th * 2 if more else th, [*parts, *more])
def molang(n):
    """Where each bit and ring is, and the straps from there to the hands, the front board or the wagon."""
    lines, bones = [], {}; add = lambda name, what: (lines.append(f'v.{name} = {what};'), f'v.{name}')[1]
    if n in ENDS:
        add('look', "math.lerp(v.look, q.property('ls:look'), math.min(1, q.delta_time * 9))"); add('on', "q.property('ls:driven')")
    add('sz', "q.property('ls:size')")
    for k, _ in TEAM[n]:
        for w, m in (('x', 16), ('z', 16), ('yaw', 1), ('hy', 1), ('hp', 1)): add(k + w, f"math.lerp(v.{k}{w}, q.property('ls:{k}{w}') * {m}{' + 1.2' if w == 'z' else ''}, math.min(1, q.delta_time * 10))")
        bones[f'rig_{k}'] = {'rotation': [0, f'v.{k}yaw', 0], 'position': [f'v.{k}x', 0, f'v.{k}z'], 'scale': "q.property('ls:hitched') ? v.sz : 0"}
        def put(x, y, z): return (f'(v.{k}x + v.sz * (({x}) * math.cos(v.{k}yaw) + ({z}) * math.sin(v.{k}yaw)))', f'(24 + (({y}) - 24) * v.sz)', f'(v.{k}z + v.sz * (({z}) * math.cos(v.{k}yaw) - ({x}) * math.sin(v.{k}yaw)))')
        for q, side in SIDES:
            c, sn = f'math.cos(30 + v.{k}hp)', f'math.sin(30 + v.{k}hp)'
            deep = add(f'd{k}{q}', f'{BIT[1]} * {sn} + {BIT[2]} * {c}')
            bit = put(f'{side * BIT[0]} * math.cos(v.{k}hy) + {deep} * math.sin(v.{k}hy)', f'4 + {BIT[1]} * {c} - {BIT[2]} * {sn}', f'-12 + {deep} * math.cos(v.{k}hy) - {side * BIT[0]} * math.sin(v.{k}hy)')
            pivots = {p[0]: p[2] for p in with_team(n)[2]}
            for what, to in (('rein', bit), ('trace', put(side * RING[0], RING[1], RING[2]))):
                bone = f'{what}_{k}{q}'; at = pivots[bone]; from_ = at; moves = None
                if what == 'rein':
                    if n in ENDS:
                        # The hands of who sits on the front seat, or the front board.
                        (hx, hy, hz), (sx, sz) = HOLDS[n]
                        from_ = tuple(add(f'{what[0]}{k}{q}{a}', f'v.on ? {e} : {at[m]}') for m, (a, e) in enumerate((('x', f'({sx} + {side * hx} * math.cos(v.look) - {hz} * math.sin(v.look))'), ('y', str(hy)), ('z', f'({sz} - {side * hx} * math.sin(v.look) - {hz} * math.cos(v.look))'))))
                    else: from_ = tuple(add(f'{what[0]}{k}{q}{a}', e) for a, e in zip('xyz', put(side * TIED[0], TIED[1], TIED[2])))
                    moves = [f'{from_[0]} - {at[0]}', f'{at[1]} - {from_[1]}', f'{from_[2]} - {at[2]}']
                dx, dy, dz = (add(f'{what[0]}{k}{q}d{a}', f'{t} - ({f})') for a, t, f in zip('xyz', to, from_))
                long = add(f'{what[0]}{k}{q}n', f'math.max(1, math.sqrt({dx} * {dx} + {dy} * {dy} + {dz} * {dz}))')
                thin = .6 if what == 'rein' else 1
                bones[bone] = {'rotation': [f'math.asin({dy} / {long})', f'math.atan2(-{dx}, -{dz})', 0], 'scale': [f"q.property('ls:hitched') ? {thin} : 0"]*2 + [f"q.property('ls:hitched') ? {long} / 64 : 0"], **({'position': moves} if moves else {})}
    return lines, bones
# From the middle of the front seat to the hands: sideways, height above the ground in model units, ahead.
HOLDS = {'wagon': ((3.5, -3, 10), (5.8, -10.6)), 'chariot': ((3.5, -6, 10), (4.2, 1))}
# What Bedrock needs to know: seats (sideways, up, ahead), slots, width, height, and how far around the wheels go for a block.
BODIES = {'car': ([(.34, .1, .02), (-.34, .1, .02), (.34, .1, -.72), (-.34, .1, -.72)], 27, 1.8, 1.4), 'moon_rover': ([(.36, .04, -.2), (-.36, .04, -.2)], 27, 1.8, 1.3), 'wagon': ([(.36, .62, .66), (-.36, .62, .66), (.36, .3, -.1), (-.36, .3, -.7)], 0, 1.8, 1.7), 'storage_trailer': ([], 54, 1.4, 1.5),
    'chariot': ([(.26, .95, -.06), (-.26, .95, -.06)], 0, 1.6, 1.5), 'locomotive': ([(.27, .55, -.55), (-.27, .55, -.55)], 0, 1.3, 2.2), 'passenger_car': ([(x, .36, z) for z in (.8, 0, -.82) for x in (.27, -.27)], 0, 1.3, 2.2), 'freight_car': ([], 54, 1.3, 1.8)}
# How far a wheel turns for a block, in degrees, times twenty ticks
TURNS = {'car': 4074, 'moon_rover': 3056, 'chariot': 2037, 'locomotive': 3667, 'passenger_car': 5240, 'freight_car': 5240}

RED, DARK, STEEL, TIRE = (176, 44, 36), (54, 56, 62), (164, 168, 174), (36, 36, 40)
GOLD, PINE, RUST = (208, 158, 70), (36, 78, 56), (140, 66, 44)
OAK, BARK, CLOTH, HIDE = (164, 124, 72), (104, 74, 42), (226, 216, 192), (124, 72, 42)
def color(part, side, i, j, fw, fh, rnd):
    rim = i in (0, fw - 1) or j in (0, fh - 1); dim = lambda c, f=.82: tuple(int(q*f) for q in c)
    if part == 'tire':
        if side not in ('east', 'west'): return TIRE if (i + j) % 3 else (58, 58, 62)
        d = ((i - (fw - 1)/2)**2 + (j - (fh - 1)/2)**2)**.5
        return None if d > 4.9 else TIRE if d > 2.9 else STEEL if d > 1.2 else DARK
    if part == 'wire':
        if side not in ('east', 'west'): return STEEL if (i + j) % 2 else (120, 124, 130)
        x, y = i - (fw - 1)/2, j - (fh - 1)/2; d = (x*x + y*y)**.5
        return None if d > 6.2 else STEEL if d > 4.6 else (196, 160, 70) if d < 1.6 else (206, 210, 214) if min(abs(x), abs(y)) < .8 else (120, 124, 130) if (i + j) % 2 else None
    if part == 'frame': return dim((206, 210, 214)) if rim or (i + j) % 6 == 0 else (206, 210, 214)
    if part in ('strut', 'grip'): return DARK if part == 'grip' else dim(STEEL) if rim and fw > 2 else STEEL
    if part.startswith('foil'): return dim((214, 168, 62), .72) if rim else (238, 200, 96) if rnd.random() < .2 else dim((214, 168, 62)) if rnd.random() < .3 else (214, 168, 62)
    if part == 'lamp': return (255, 250, 220) if side == 'north' and not (rim and (i in (0, fw - 1) and j in (0, fh - 1))) else DARK
    if part == 'console': return (90, 226, 120) if side in ('south', 'up') and (i, j) in ((2, 1), (3, 1)) else (96, 170, 240) if side in ('south', 'up') and (i, j) in ((6, 1), (7, 1), (8, 1)) else (226, 228, 232) if rim else DARK
    if part.startswith('web'): return (150, 152, 158) if rim else (232, 234, 238) if (i + j) % 2 else (196, 200, 206)
    if part == 'solar': return ((188, 194, 204) if i % 8 == 0 or j % 5 == 0 else (40, 62, 128) if (i + j) % 5 else (74, 104, 176)) if side in ('up', 'down') and side == 'up' else STEEL
    if part == 'dish': return None if (i in (0, 6) and j in (0, 6)) else (238, 200, 96) if rim else (214, 168, 62)
    if part == 'mudguard': return dim((226, 124, 40)) if rim else (226, 124, 40)
    if part == 'spokes':
        if side not in ('east', 'west'): return BARK
        x, y = i - (fw - 1)/2, j - (fh - 1)/2; d, r = (x*x + y*y)**.5, fw/2
        return None if d > r + .4 else BARK if d > r - 1.6 else DARK if d < 1.6 else OAK if min(abs(x), abs(y), abs(abs(x) - abs(y))) < .8 else None
    if part == 'train_rim':
        if side not in ('east', 'west'): return STEEL if (i + j) % 3 else dim(STEEL)
        x, y = i - (fw - 1)/2, j - (fh - 1)/2; d, r = (x*x + y*y)**.5, fw/2
        return None if d > r + .2 else STEEL if d > r - 1.2 else STEEL if d < 1.2 else RED if min(abs(x), abs(y)) < .8 or d > r - 2.2 else DARK
    if part in ('bronze', 'bronze_rim'): return dim(GOLD, .7) if rim and part == 'bronze' else (232, 186, 104) if part == 'bronze_rim' or (i + j) % 7 == 0 else RED if part == 'bronze' and 2 < j < fh - 3 and (i - j) % 8 == 0 else GOLD
    if part == 'blade': return STEEL if (i + j) % 3 else (206, 210, 214)
    if part == 'boiler': return dim(GOLD) if side in ('up', 'down') and j % 8 == 3 or side in ('east', 'west') and i % 8 == 3 else dim(PINE) if rim or (i + j) % 9 == 0 else PINE
    if part == 'smokebox': return DARK if rim else (196, 160, 70) if side == 'north' and 4 <= i <= 5 and 4 <= j <= 5 else (72, 74, 82) if (i + j) % 5 else DARK
    if part in ('chassis', 'hook', 'stack', 'cab_roof'): return dim(DARK) if rim or (i + j) % 7 == 0 else GOLD if part == 'stack' and fh == 3 and j == 0 else DARK
    if part == 'brass_dome': return dim(GOLD) if rim else (238, 200, 110)
    if part == 'cab': return GOLD if side in ('east', 'west', 'north', 'south') and (j == 2 and 1 < i < fw - 2 or j == fh - 3 and 1 < i < fw - 2) else dim(RED) if rim else RED
    if part == 'post': return dim(BARK) if (i + j) % 4 == 0 else BARK
    if part == 'coal': return (70, 72, 78) if rnd.random() < .25 else (28, 28, 32) if rnd.random() < .5 else (42, 43, 48)
    if part == 'catcher': return dim(RED) if i % 2 else RED
    if part == 'board': return dim(OAK, .6) if (j if side in ('up', 'down') else i) % 4 == 3 else dim(OAK, .8)
    if part == 'coach': return GOLD if side in ('east', 'west', 'north', 'south') and j in (1, fh - 2) and 0 < i < fw - 1 else dim(PINE) if rim or i % 7 == 6 else PINE
    if part == 'coach_roof': return dim((92, 96, 104)) if rim or i % 9 == 0 else (92, 96, 104)
    if part == 'pew': return dim(HIDE) if rim or i % 5 == 4 else HIDE
    if part == 'boxcar': return dim(RUST, .7) if (i if side in ('east', 'west', 'north', 'south') else j) % 5 == 4 else dim(RUST, .88) if j in (0, fh - 1) else RUST
    if part == 'door_iron': return dim(RUST, .55) if rim or abs(i - j) < 1 else dim(RUST, .8)
    if part == 'shield': return STEEL if rim else (222, 240, 246) if side in ('north', 'south') and i + j in (7, 9) else None
    if part == 'grille': return (250, 236, 170) if i in (0, 1, 2, fw - 3, fw - 2, fw - 1) and 1 <= j <= 3 and side == 'north' else DARK if i % 2 else STEEL
    if part == 'dash': return (232, 232, 224) if side == 'south' and j in (1, 2) and i % 6 in (1, 2) else DARK
    if part in ('bumper', 'bar', 'bar_top'): return STEEL if not rim or part != 'bumper' else dim(STEEL)
    if part in ('seat', 'back', 'bench', 'bench_back'): return dim(HIDE) if rim or i % 4 == 3 else HIDE
    if part in ('collar', 'breast', 'girth', 'breeching', 'spine', 'trace', 'rein'):
        if part == 'rein': return (58, 38, 26)
        return dim(HIDE, .7) if part == 'collar' and rim or part != 'collar' and (j if fh > fw else i) % 4 == 3 else (92, 54, 32)
    if part == 'brass': return (222, 184, 54)
    if part == 'handle': return DARK if rim or side in ('north', 'south') and (i in (2, 3) or j == 3) else None
    if part in ('hood', 'trunk', 'door', 'fender', 'floor'):
        if part == 'floor' and side in ('up', 'down'): return DARK
        if part == 'floor': return dim(RED, .6)
        if part == 'door' and side in ('east', 'west') and j == 2 and i in (12, 13): return STEEL
        if part == 'hood' and side == 'up' and i in (fw//2 - 3, fw//2 + 2): return CLOTH
        return dim(RED) if rim or part == 'door' and i in (0, 15, 16) else RED
    if part in ('cloth', 'cloth_top', 'cloth_bend'): return dim(CLOTH, .88) if (i if part != 'cloth' or side in ('up', 'down', 'north', 'south') else i) % 8 == 7 or rim else CLOTH
    if part in ('strap',): return HIDE if side in ('up', 'north', 'south') else dim(HIDE)
    if part in ('hoop', 'axle', 'beam', 'shaft', 'yoke', 'pole'): return dim(BARK) if (i + j) % 5 == 0 else BARK
    if part == 'lid': return dim(CLOTH, .88) if rim or (i + j) % 7 == 0 else CLOTH
    # Boards, with a line between two.
    a = j if side in ('north', 'south', 'east', 'west') else i
    return dim(OAK, .66) if a % 4 == 3 else dim(OAK, .9) if part in ('rail', 'end', 'crate') and i in (0, fw - 1) else OAK

def skins():
    for name, (tw, th, parts), *to in (*((n, m, ASSETS/f'textures/entity/{n}.png') for n, m in {**MODELS, 'harness': HARNESS}.items()), *((n, with_team(n), RP/f'textures/entity/ls_{n}.png') for n in MODELS)):
        rnd, img = random.Random(name), Image.new('RGBA', (tw, th))
        for (part, w, h, d), (u, v) in pack(parts, tw, th).items():
            for side, (x0, y0, fw, fh) in faces(u, v, w, h, d).items():
                for j in range(int(fh)):
                    for i in range(int(fw)):
                        c = color(part, side, i, j, fw, fh, rnd)
                        if c: img.putpixel((int(x0) + i, int(y0) + j), noise(rnd, c, 5))
        picture(img, *to)
    strap, rnd = Image.new('RGBA', (4, 16)), random.Random('strap')
    for y in range(16):
        for x in range(4): strap.putpixel((x, y), noise(rnd, (84, 52, 32) if y % 8 else (110, 72, 46), 6))
    picture(strap, ASSETS/'textures/entity/harness_strap.png')

def icons():
    p, r, d, s, S, o, b, c, h, w = A.part, '#b02c24', '#36383e', '#a4a8ae', '#d6dade', '#a47c48', '#684a2a', '#e2d8c0', '#7c482a', '#bfe0ea'
    ring = lambda x, y, n, c1, c2, k: [('ellipse', [x, y, x + n, y + n], c1), ('ellipse', [x + k, y + k, x + n - k, y + n - k], c2)]
    return {'car': p(('rectangle', [1, 7, 14, 11], r), ('line', [(5, 7), (4, 3)], S), ('point', [(6, 6), (6, 5)], h), ('rectangle', [8, 4, 9, 6], h), ('line', [(12, 6), (12, 2)], s), ('point', [(1, 8)], '#faecaa'), ('rectangle', [7, 8, 7, 8], S), *ring(2, 10, 4, d, s, 1), *ring(9, 10, 4, d, s, 1)),
        'wagon': p(('polygon', [(3, 7), (4, 2), (12, 2), (13, 7)], c), ('line', [(7, 2), (7, 7)], '#c8bea4'), ('line', [(10, 2), (10, 7)], '#c8bea4'), ('rectangle', [2, 8, 13, 10], o), ('line', [(0, 10), (2, 10)], b), *ring(2, 9, 5, b, o, 1), *ring(8, 9, 5, b, o, 1)),
        'storage_trailer': p(('rectangle', [5, 4, 14, 10], o), ('rectangle', [4, 3, 15, 4], c), ('rectangle', [7, 3, 7, 10], h), ('rectangle', [12, 3, 12, 10], h), ('line', [(0, 10), (5, 10)], b), *ring(7, 9, 5, b, o, 1)),
        'moon_rover': p(('rectangle', [1, 9, 14, 10], S), ('rectangle', [8, 6, 13, 8], '#d6a83e'), ('rectangle', [8, 3, 15, 3], '#4a68b0'), ('line', [(11, 4), (11, 5)], s), ('rectangle', [5, 7, 7, 8], '#e8eaee'), ('line', [(7, 4), (7, 6)], '#e8eaee'), ('line', [(2, 4), (2, 8)], s), ('rectangle', [1, 2, 3, 4], '#eec860'), ('rectangle', [1, 7, 3, 8], '#d6a83e'), *ring(1, 10, 4, s, d, 1), *ring(10, 10, 4, s, d, 1)),
        'chariot': p(('polygon', [(2, 5), (5, 3), (6, 9), (3, 9)], '#d09e46'), ('rectangle', [4, 8, 11, 9], '#d09e46'), ('line', [(2, 4), (5, 2)], '#f0c874'), ('line', [(4, 6), (4, 7)], r), ('line', [(0, 9), (3, 9)], b), *ring(5, 6, 8, b, o, 1), ('line', [(9, 7), (9, 13)], b), ('line', [(6, 10), (12, 10)], b), ('point', [(9, 10)], d)),
        'locomotive': p(('rectangle', [1, 6, 9, 10], '#2c6044'), ('rectangle', [3, 3, 4, 5], d), ('rectangle', [2, 2, 5, 2], s), ('rectangle', [7, 5, 7, 5], '#eec86e'), ('line', [(6, 6), (6, 10)], '#d09e46'), ('rectangle', [10, 4, 14, 10], r), ('rectangle', [11, 5, 13, 7], h), ('rectangle', [9, 3, 15, 3], d), ('rectangle', [0, 11, 14, 11], d), ('point', [(0, 7)], '#faecaa'),
            ('rectangle', [2, 12, 4, 13], s), ('rectangle', [6, 12, 8, 13], s), ('rectangle', [10, 12, 12, 13], s), ('point', [(3, 12), (7, 12), (11, 12)], r)),
        'passenger_car': p(('rectangle', [0, 3, 15, 4], '#5c6068'), ('rectangle', [1, 5, 14, 11], '#2c6044'), ('rectangle', [2, 5, 4, 7], h), ('rectangle', [6, 5, 9, 7], h), ('rectangle', [11, 5, 13, 7], h), ('line', [(1, 9), (14, 9)], '#d09e46'), ('rectangle', [2, 12, 4, 13], s), ('rectangle', [11, 12, 13, 13], s)),
        'freight_car': p(('rectangle', [0, 3, 15, 4], '#5c6068'), ('rectangle', [1, 5, 14, 11], '#8c422c'), ('line', [(3, 5), (3, 11)], '#62301f'), ('line', [(12, 5), (12, 11)], '#62301f'), ('rectangle', [5, 5, 10, 11], '#62301f'), ('line', [(5, 11), (10, 6)], '#a8553a'), ('rectangle', [2, 12, 4, 13], s), ('rectangle', [11, 12, 13, 13], s)),
        'steam_boiler': p(('rectangle', [1, 5, 13, 12], '#2c6044'), ('rectangle', [1, 4, 12, 4], '#3f7d5b'), ('line', [(4, 4), (4, 12)], '#d09e46'), ('line', [(9, 4), (9, 12)], '#d09e46'), ('rectangle', [13, 5, 14, 11], d), ('rectangle', [6, 1, 7, 3], '#eec86e')),
        'train_wheel': p(*ring(1, 1, 13, S, s, 1), ('ellipse', [3, 3, 12, 12], r), ('ellipse', [5, 5, 10, 10], d), ('line', [(7, 4), (7, 11)], r), ('line', [(4, 7), (11, 7)], r), ('rectangle', [6, 6, 8, 8], S)),
        'rover_wheel': hollow(p(*ring(1, 1, 13, s, '#ff00ff', 2), ('line', [(4, 4), (11, 11)], S), ('line', [(11, 4), (4, 11)], S), ('rectangle', [7, 3, 8, 12], s), ('rectangle', [3, 7, 12, 8], s), ('rectangle', [6, 6, 9, 9], '#d6a83e'))),
        'car_wheel': p(*ring(1, 1, 13, d, s, 3), ('rectangle', [6, 6, 9, 9], S), ('point', [(7, 7), (8, 8), (7, 8), (8, 7)], d)),
        'steering_wheel': hollow(p(*ring(1, 1, 13, d, '#ff00ff', 2), ('rectangle', [3, 7, 12, 8], d), ('rectangle', [7, 8, 8, 12], d), ('rectangle', [6, 6, 9, 9], s))),
        'tree_tap': p(('rectangle', [2, 5, 9, 7], s), ('rectangle', [1, 4, 2, 8], S), ('rectangle', [9, 5, 11, 10], s), ('rectangle', [5, 2, 6, 4], b), ('line', [(4, 2), (7, 2)], o), ('rectangle', [10, 12, 10, 13], '#f4f0e4')),
        'latex': p(('ellipse', [3, 5, 12, 13], '#f1ecdc'), ('polygon', [(5, 7), (7, 2), (8, 2), (11, 7)], '#f1ecdc'), ('line', [(5, 9), (6, 7)], '#ffffff'), ('point', [(10, 11), (9, 12)], '#d8d0b8')),
        'rubber': p(('polygon', [(1, 9), (4, 5), (14, 5), (11, 9)], '#4a4a52'), ('rectangle', [1, 9, 11, 12], '#34343a'), ('polygon', [(12, 8), (14, 5), (14, 8), (12, 11)], '#2a2a30'), ('line', [(5, 6), (8, 6)], '#74747e')),
        'car_seats': p(('rectangle', [3, 1, 6, 9], h), ('rectangle', [9, 1, 12, 9], h), ('rectangle', [2, 9, 13, 12], '#8f5632'), ('line', [(3, 13), (12, 13)], d)),
        'car_body': p(('polygon', [(1, 7), (5, 7), (5, 3), (6, 3), (7, 7), (14, 7), (14, 12), (1, 12)], r), ('rectangle', [1, 8, 2, 9], '#faecaa'), ('rectangle', [3, 11, 5, 12], d), ('rectangle', [10, 11, 12, 12], d), ('line', [(7, 9), (9, 9)], S)),
        'wooden_wheel': hollow(p(*ring(1, 1, 13, b, '#ff00ff', 2), ('rectangle', [7, 3, 8, 12], o), ('rectangle', [3, 7, 12, 8], o), ('line', [(4, 4), (11, 11)], o), ('line', [(11, 4), (4, 11)], o), ('rectangle', [6, 6, 9, 9], d))),
        'wagon_bed': p(('polygon', [(1, 9), (5, 5), (15, 5), (11, 9)], o), ('line', [(4, 8), (12, 8)], b), ('line', [(5, 6), (13, 6)], b), ('rectangle', [1, 9, 11, 12], b), ('line', [(2, 10), (10, 10)], o), ('polygon', [(12, 8), (15, 5), (15, 8), (12, 11)], b)),
        'wagon_cover': p(('polygon', [(1, 13), (1, 7), (4, 3), (11, 3), (14, 7), (14, 13)], c), ('line', [(5, 3), (5, 13)], '#c8bea4'), ('line', [(10, 3), (10, 13)], '#c8bea4'), ('line', [(1, 13), (14, 13)], b)),
        'horse_harness': hollow(p(*ring(3, 1, 9, h, '#ff00ff', 2), ('line', [(3, 7), (1, 14)], h), ('line', [(12, 7), (14, 14)], h), ('point', [(3, 6), (12, 6), (7, 10), (8, 10)], '#deb836'), ('line', [(2, 11), (13, 11)], '#8f5632')))}
def hollow(img):
    for y in range(16):
        for x in range(16):
            q = img.getpixel((x, y))
            if q[0] > 150 and q[1] == 0: img.putpixel((x, y), (0, 0, 0, 0))
    return img

U = A.own('rubber')
S, I, AL, L, X, W, own = A.S, A.I, A.A, A.L, A.X, A.W, A.own
K, LOG, STR, CH = ('minecraft:stick',)*2, ('#minecraft:logs', '#minecraft:logs'), ('minecraft:string',)*2, ('minecraft:chest',)*2
RECIPES = {'car_wheel': ([' U ', 'UIU', ' U '], {'U': U, 'I': I}), 'steering_wheel': ([' I ', 'IUI', ' S '], {'I': I, 'U': U, 'S': S}), 'car_seats': (['L L', 'LLL', 'WWW'], {'L': L, 'W': W}), 'car_body': (['AXA', 'AAA', 'S S'], {'A': AL, 'X': X, 'S': S}),
    'car': (['WEW', 'HBC', 'W W'], {'W': own('car_wheel'), 'E': own('engine'), 'H': own('steering_wheel'), 'B': own('car_body'), 'C': own('car_seats')}),
    'rover_wheel': ([' B ', 'BTB', ' B '], {'B': ('minecraft:iron_bars',)*2, 'T': own('titanium_ingot')}), 'moon_rover': (['WCW', 'SPE', 'WAW'], {'W': own('rover_wheel'), 'C': own('aircraft_controls'), 'S': own('solar_panel'), 'P': own('power_cell'), 'E': own('car_seats'), 'A': AL}),
    'wooden_wheel': ([' W ', 'WKW', ' W '], {'W': W, 'K': K}), 'wagon_bed': (['W W', 'WWW', 'KGK'], {'W': W, 'K': K, 'G': LOG}), 'wagon_cover': (['LLL', 'K K'], {'L': L, 'K': K}), 'horse_harness': (['LSL', 'L L'], {'L': L, 'S': STR}),
    'tree_tap': (['KI', ' I'], {'K': K, 'I': I}), 'wagon': (['WCW', 'HBH', 'W W'], {'W': own('wooden_wheel'), 'C': own('wagon_cover'), 'B': own('wagon_bed'), 'H': own('horse_harness')}), 'storage_trailer': ([' C ', 'WBW', ' H '], {'C': CH, 'W': own('wooden_wheel'), 'B': own('wagon_bed'), 'H': own('horse_harness')})}
Z = own('bronze_ingot')
RECIPES |= {'chariot': (['Z Z', 'WBW', 'H H'], {'Z': Z, 'W': own('wooden_wheel'), 'B': own('wagon_bed'), 'H': own('horse_harness')}), 'steam_boiler': (['SSS', 'SBS', 'SFS'], {'S': S, 'B': ('minecraft:bucket',)*2, 'F': ('minecraft:furnace',)*2}), 'train_wheel': ([' S ', 'SIS', ' S '], {'S': S, 'I': I}),
    'locomotive': (['SBS', 'ESC', 'WWW'], {'S': S, 'B': own('steam_boiler'), 'E': own('steam_engine'), 'C': CH, 'W': own('train_wheel')}), 'passenger_car': (['SSS', 'PPP', 'W W'], {'S': S, 'P': W, 'W': own('train_wheel')}), 'freight_car': (['PPP', 'PCP', 'W W'], {'C': CH, 'P': W, 'W': own('train_wheel')})}
AT_BENCH = ('car', 'moon_rover', *TRAINS, *TRAIN_PARTS, *ROVER_PARTS, *CAR_PARTS)

def java():
    G.java_shapes({**MODELS, 'harness': HARNESS}.items(), 'VehicleShapes', 'gen_vehicles')
    for n in NAMES:
        write(ASSETS/f'items/{n}.json', {'model': {'type': 'minecraft:model', 'model': f'living_seasons:item/{n}'}})
        write(ASSETS/f'models/item/{n}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'living_seasons:item/{n}'}})
        if n not in RECIPES: continue
        rows, keys = RECIPES[n]; mine = n in AT_BENCH
        write(LS/f'recipe/{n}.json', {'type': 'living_seasons:vehicle_building' if mine else 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': rows, 'key': {k: v[0] for k, v in keys.items()}, 'result': {'count': 1, 'id': f'living_seasons:{n}'}})
        if not mine: write(LS/f'advancement/recipes/{n}.json', {'parent': 'minecraft:recipes/root', 'criteria': {'has_material': {'conditions': {'items': [{'items': 'minecraft:leather'}]}, 'trigger': 'minecraft:inventory_changed'},
            'has_the_recipe': {'conditions': {'recipe': f'living_seasons:{n}'}, 'trigger': 'minecraft:recipe_unlocked'}}, 'requirements': [['has_the_recipe', 'has_material']], 'rewards': {'recipes': [f'living_seasons:{n}']}})
    write(LS/'recipe/rubber.json', {'type': 'minecraft:smelting', 'category': 'misc', 'cookingtime': 200, 'experience': 0.2, 'ingredient': 'living_seasons:latex', 'result': {'id': 'living_seasons:rubber'}})
    merge(ASSETS/'lang/en_us.json', lambda d: d.update({**{f'item.living_seasons.{n}': t for n, t in NAMES.items()}, **{f'entity.living_seasons.{n}': NAMES[n] for n in MODELS}, 'subtitles.living_seasons.car_engine': 'Engine runs', **{f'living_seasons.vehicle.{k}': v for k, v in WORDS.items()}}))
    merge(ASSETS/'sounds.json', lambda d: d.update({'car_engine': {'subtitle': 'subtitles.living_seasons.car_engine', 'sounds': ['living_seasons:car_engine']}}))

def bedrock():
    turn = {'rotation': ['v.way', 0, 0]}
    for n, (seats, slots, wide, high) in BODIES.items():
        G.MODELS[n] = with_team(n); G.bedrock_shape(n)
        merge(RP/f'models/entity/ls_{n}.geo.json', lambda d: (A.put_root(d), d['minecraft:geometry'][0]['description'].update({'visible_bounds_width': 10, 'visible_bounds_height': 5}))[0])
        wheels = [p[0] for p in MODELS[n][2] if p[0].endswith('wheel')]; car, train = n in ('car', 'moon_rover'), n in TRAINS
        bones = {w: {'rotation': ['v.way', 'v.steer', 0]} if car and w.startswith('front') else turn for w in wheels}
        bones['all'] = {'rotation': ['v.pitch', 0, 0]}
        if not train: bones['handle' if car else 'shafts'] = {'rotation': [0, 0, 'v.steer * 3']} if car else {'rotation': ["q.property('ls:hitched') ? 0 : 14", 0, 0]}
        lines, more = ([], {}) if car or train else molang(n); bones.update(more)
        write(RP/f'animations/ls_{n}.animation.json', {'format_version': '1.8.0', 'animations': {f'animation.ls.{n}.rolls': {'loop': True, 'bones': bones}}})
        write(RP/f'entity/wild/{n}.entity.json', {'format_version': '1.10.0', 'minecraft:client_entity': {'description': {'identifier': f'ls:{n}', 'materials': {'default': 'entity_alphatest'}, 'textures': {'default': f'textures/entity/ls_{n}'}, 'geometry': {'default': f'geometry.ls.{n}'}, 'animations': {'rolls': f'animation.ls.{n}.rolls'},
            'scripts': {'initialize': ['v.way = 0;', 'v.pitch = 0;', 'v.steer = 0;', 'v.pace = 0;', *(['v.look = 0;', *(f'v.{k}{w} = 0;' for k, _ in TEAM[n] for w in ('x', 'z', 'yaw', 'hy', 'hp'))] if not car and not train else [])], 'pre_animation': ["v.pace = math.lerp(v.pace, q.property('ls:pace'), math.min(1, q.delta_time * 9));", f"v.way = math.mod(v.way + v.pace * q.delta_time * {TURNS.get(n, 2292)}, 360);",
                "v.pitch = math.lerp(v.pitch, q.property('ls:pitch'), math.min(1, q.delta_time * 8));", *(["v.steer = math.lerp(v.steer, q.property('ls:steer'), math.min(1, q.delta_time * 8));"] if car else lines)], 'animate': ['rolls']}, 'render_controllers': ['controller.render.default']}}})
        f = lambda m: {'type': 'float', 'range': [-m, m], 'default': 0.0, 'client_sync': True}
        parts = {'minecraft:type_family': {'family': ['inanimate', 'ls_vehicle']}, 'minecraft:health': {'value': 20, 'max': 20}, 'minecraft:collision_box': {'width': wide, 'height': high}, 'minecraft:physics': {}, 'minecraft:pushable': {'is_pushable': False, 'is_pushable_by_piston': False}, 'minecraft:persistent': {}, 'minecraft:breathable': {'breathes_water': True},
            'minecraft:fire_immune': {}, 'minecraft:knockback_resistance': {'value': 1}, 'minecraft:variable_max_auto_step': {'base_value': 1.0625, 'controlled_value': 1.0625, 'jump_prevented_value': 1.0625}, 'minecraft:damage_sensor': {'triggers': [{'on_damage': {'filters': {'test': 'is_family', 'subject': 'other', 'value': 'player'}}, 'deals_damage': 'no'}, {'cause': 'all', 'deals_damage': 'no'}]}, 'minecraft:conditional_bandwidth_optimization': {}}
        if seats: parts['minecraft:rideable'] = {'seat_count': len(seats), 'family_types': ['player', 'ls_worker', 'wolf'], 'interact_text': 'action.interact.mount', 'seats': [{'position': list(q), 'third_person_camera_radius': 7} for q in seats]}
        if slots: parts['minecraft:inventory'] = {'container_type': 'container', 'inventory_size': slots, 'can_be_siphoned_from': False}
        # On rails the script says where it goes, and nothing else does.
        if train: parts |= {'minecraft:physics': {'has_gravity': False, 'has_collision': False}}
        ride = {'component_groups': {'ls:seats': {'minecraft:rideable': parts.pop('minecraft:rideable')}}, 'events': {'minecraft:entity_spawned': {'add': {'component_groups': ['ls:seats']}}, 'ls:seats': {'add': {'component_groups': ['ls:seats']}}, 'ls:trunk': {'remove': {'component_groups': ['ls:seats']}}}} if car else {}
        write(BP/f'entities/wild/{n}.json', {'format_version': '1.21.100', 'minecraft:entity': {**ride, 'description': {'identifier': f'ls:{n}', 'is_spawnable': False, 'is_summonable': True, 'properties': {'ls:pace': f(3.0), 'ls:pitch': f(60.0), **({'ls:steer': f(45.0)} if car else {} if train else {'ls:hitched': {'type': 'bool', 'default': False, 'client_sync': True}, 'ls:driven': {'type': 'bool', 'default': False, 'client_sync': True}, 'ls:look': f(90.0), **{f'ls:{k}{w}': f(m) for k, _ in TEAM[n] for w, m in (('x', 12.0), ('z', 12.0), ('yaw', 90.0), ('hy', 90.0), ('hp', 90.0))}, 'ls:size': {'type': 'float', 'range': [0.5, 1.2], 'default': 1.0, 'client_sync': True}})}}, 'components': parts}})
    # Somebody holds the reins.
    write(RP/'animations/ls_reins.animation.json', {'format_version': '1.8.0', 'animations': {'animation.ls.reins': {'loop': True, 'bones': {'rightArm': {'rotation': [-26, -10, 0]}, 'leftArm': {'rotation': [-26, 10, 0]}}},
        # On a chariot one stands.
        'animation.ls.stands': {'loop': True, 'bones': {'rightLeg': {'rotation': [72, -18, 0]}, 'leftLeg': {'rotation': [72, 18, 0]}}}}})
    for n in NAMES:
        write(BP/f'items/wild/{n}.json', {'format_version': '1.21.120', 'minecraft:item': {'description': {'identifier': f'ls:{n}', 'menu_category': {'category': 'items'}}, 'components': {'minecraft:icon': f'ls_{n}', 'minecraft:display_name': {'value': f'item.ls:{n}'}, 'minecraft:max_stack_size': 1 if n in MODELS or n == 'tree_tap' else 64 if n in RUBBER else 16, **({'minecraft:durability': {'max_durability': 96}, 'minecraft:hand_equipped': True} if n == 'tree_tap' else {})}}})
        if n in RECIPES: A.recipe(n, *RECIPES[n], A.BENCH if n in AT_BENCH else 'crafting_table')
    write(BP/'recipes/wild/rubber.json', {'format_version': '1.17', 'minecraft:recipe_furnace': {'description': {'identifier': 'ls:rubber'}, 'tags': ['furnace'], 'input': 'ls:latex', 'output': 'ls:rubber'}})
    merge(RP/'textures/item_texture.json', lambda d: d['texture_data'].update({f'ls_{n}': {'textures': f'textures/items/ls_{n}'} for n in NAMES}))
    merge(RP/'sounds/sound_definitions.json', lambda d: d['sound_definitions'].update({'ls.car_engine': {'category': 'neutral', 'min_distance': 12, 'max_distance': 48, 'sounds': ['sounds/aircraft/car_engine']}}))
    lang = RP/'texts/en_US.lang'; text = lang.read_text(encoding='utf-8'); have = {l.split('=')[0] for l in text.splitlines()}
    new = {**{f'item.ls:{n}': t for n, t in NAMES.items()}, **{f'entity.ls:{n}.name': NAMES[n] for n in MODELS}}
    lang.write_bytes((text.rstrip('\n') + '\n' + ''.join(f'{k}={v}\n' for k, v in new.items() if k not in have)).replace('\n', '\r\n').encode('utf-8'))
    write(BP/'scripts/drivewords.js', '/** Written by tools/gen_vehicles.py. Change the words there, not here. */\nexport const WORDS = ' + json.dumps(WORDS, indent=2) + ';\n')

if __name__ == '__main__':
    what = [a for a in sys.argv[1:] if a[0] != '-'] or ['java', 'bedrock']
    skins()
    for n, img in icons().items(): picture(img, ASSETS/f'textures/item/{n}.png', RP/f'textures/items/ls_{n}.png')
    if 'java' in what: java()
    if 'bedrock' in what: bedrock()
    if '--sounds' in sys.argv: A.sounds()
