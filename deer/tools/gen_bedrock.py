#!/usr/bin/env python3
"""Builds the Bedrock add-on from the same models and art as the Java mod.
Run:  python3 tools/gen_bedrock.py    -> bedrock/ and dist/*.mcaddon
"""
import json, math, os, shutil, zipfile
import gen_assets as A

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
OUT = os.path.join(ROOT, "bedrock"); BP, RP = os.path.join(OUT, "deer_BP"), os.path.join(OUT, "deer_RP")
FMT = "1.26.30"; VERSION = [1, 1, 0]; ENGINE = [1, 26, 30]
UUID = dict(bp="6d0f4b0e-3c0f-4c55-9f52-0f6f0b7d1a01", bpm="a3b0d2c7-51d8-4b0b-8a0e-6f1f4f9c1a02",
            rp="c1e2a9d4-7f36-4e0b-b7a5-2d8c5e3b1a03", rpm="f7a4c6b8-0e92-4d3a-9c61-8b7e2d5f1a04",
            script="2b9d5e13-84c7-4f6a-a1d2-7c3e9f0b1a05")

def w(base, path, obj):
    p = os.path.join(base, path); os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w") as fh: fh.write(obj if isinstance(obj, str) else json.dumps(obj, indent=2) + "\n")

# ---- behaviour helpers
def holding(item, who="other"): return {"test": "has_equipment", "subject": who, "domain": "hand", "value": item}
def family(f): return {"test": "is_family", "subject": "other", "value": f}
def sneaking(v): return {"test": "is_sneaking", "subject": "other", "value": v}
def groups(add=(), remove=(), **kw):
    e = {}
    if remove: e["remove"] = {"component_groups": list(remove)}
    if add: e["add"] = {"component_groups": list(add)}
    return {**e, **kw}

DEER_FOOD = ["apple", "wheat", "carrot"]
FLYING = "query.property('deermod:flying')"
REIN_FOOD = ["golden_carrot", "glow_lichen", "sweet_berries"]

def base_components(fam, width, height, health):
    return {
        "minecraft:offspring": {"offspring_pairs": {f"deermod:{fam}": f"deermod:{fam}"}},
        "minecraft:type_family": {"family": [fam, "animal", "mob"]},
        "minecraft:collision_box": {"width": width, "height": height},
        "minecraft:health": {"value": health, "max": health},
        "minecraft:breathable": {"total_supply": 15, "suffocate_time": 0},
        "minecraft:navigation.walk": {"can_path_over_water": True, "avoid_water": True, "avoid_damage_blocks": True},
        "minecraft:movement.basic": {}, "minecraft:jump.static": {}, "minecraft:can_climb": {},
        "minecraft:nameable": {}, "minecraft:leashable": {}, "minecraft:is_hidden_when_invisible": {},
        "minecraft:pushable_by_entity": {}, "minecraft:pushable_by_block": {}, "minecraft:conditional_bandwidth_optimization": {},
        "minecraft:despawn": {"despawn_from_distance": {}},
        "minecraft:hurt_on_condition": {"damage_conditions": [{"filters": {"test": "in_lava", "subject": "self", "operator": "==", "value": True}, "cause": "lava", "damage_per_tick": 4}]},
        "minecraft:behavior.float": {"priority": 0},
        "minecraft:behavior.look_at_player": {"priority": 8, "look_distance": 12.0, "probability": 0.02},
        "minecraft:behavior.random_look_around": {"priority": 9},
    }

def ageable(food): return {"duration": 1200, "feed_items": food, "grow_up": {"event": "minecraft:ageable_grow_up", "target": "self"}}
XP = {"on_bred": "Math.Random(1,7)", "on_death": "query.last_hit_by_player ? Math.Random(1,3) : 0"}

def deer():
    calm = [{"test": "has_equipment", "subject": "other", "domain": "hand", "operator": "not", "value": f} for f in DEER_FOOD]
    # The behavior's own max_dist wins over each entry's, so the short sneaking range has to be a filter.
    close = {"test": "distance_to_nearest_player", "subject": "self", "operator": "<", "value": 4}
    def avoid(extra, dist): return {"filters": {"all_of": [family("player"), *extra] + calm}, "max_dist": dist, "walk_speed_multiplier": 1.5, "sprint_speed_multiplier": 1.9}
    c = base_components("deer", 0.9, 1.4, 10)
    c.update({
        "minecraft:physics": {}, "minecraft:movement": {"value": 0.25},
        "minecraft:behavior.panic": {"priority": 1, "speed_multiplier": 1.9},
        "minecraft:behavior.tempt": {"priority": 3, "speed_multiplier": 1.1, "within_radius": 10, "items": DEER_FOOD},
        "minecraft:behavior.avoid_mob_type": {"priority": 4, "max_dist": 12, "max_flee": 18, "sprint_distance": 8, "entity_types": [
            avoid([sneaking(False)], 12), avoid([sneaking(True), close], 4),
            {"filters": family("wolf"), "max_dist": 10, "walk_speed_multiplier": 1.5, "sprint_speed_multiplier": 1.9}]},
        "minecraft:behavior.random_stroll": {"priority": 6, "speed_multiplier": 0.8},
    })
    return {"format_version": FMT, "minecraft:entity": {
        "description": {"identifier": "deermod:deer", "spawn_category": "creature", "is_spawnable": True, "is_summonable": True,
                        "properties": {"deermod:buck": {"type": "bool", "default": False, "client_sync": True}}},
        "component_groups": {
            "deermod:baby": {"minecraft:is_baby": {}, "minecraft:scale": {"value": 0.5}, "minecraft:ageable": ageable(DEER_FOOD),
                             "minecraft:behavior.follow_parent": {"priority": 5, "speed_multiplier": 1.2}},
            "deermod:adult": {"minecraft:experience_reward": XP, "minecraft:loot": {"table": "loot_tables/entities/deermod_deer.json"},
                              "minecraft:behavior.breed": {"priority": 2, "speed_multiplier": 1.0},
                              "minecraft:breedable": {"require_tame": False, "breed_items": DEER_FOOD,
                                                      "breeds_with": {"deermod:deer": {}}}}},
        "components": c,
        "events": {
            "minecraft:entity_spawned": {"sequence": [
                {"randomize": [{"weight": 90, **groups(["deermod:adult"])}, {"weight": 10, **groups(["deermod:baby"])}]}, {"trigger": "deermod:pick_sex"}]},
            "minecraft:entity_born": {"sequence": [groups(["deermod:baby"]), {"trigger": "deermod:pick_sex"}]},
            "minecraft:ageable_grow_up": groups(["deermod:adult"], ["deermod:baby"]),
            "deermod:pick_sex": {"randomize": [{"weight": 1, "set_property": {"deermod:buck": True}}, {"weight": 1, "set_property": {"deermod:buck": False}}]}}}}

def reindeer():
    c = base_components("reindeer", 1.3, 1.6, 30)
    c.update({
        "minecraft:damage_sensor": {"triggers": [{"cause": "fall", "deals_damage": "no"}]},
        "minecraft:healable": {"items": [{"item": f, "heal_amount": 4} for f in REIN_FOOD]},
        "minecraft:variable_max_auto_step": {"base_value": 1.0625, "controlled_value": 1.0625, "jump_prevented_value": 0.5625},
        "minecraft:behavior.panic": {"priority": 2, "speed_multiplier": 1.5},
        "minecraft:behavior.tempt": {"priority": 4, "speed_multiplier": 1.1, "within_radius": 10, "items": REIN_FOOD},
        "minecraft:behavior.random_stroll": {"priority": 7, "speed_multiplier": 0.8},
    })
    return {"format_version": FMT, "minecraft:entity": {
        "description": {"identifier": "deermod:reindeer", "spawn_category": "creature", "is_spawnable": True, "is_summonable": True,
                        "properties": {"deermod:flying": {"type": "bool", "default": False, "client_sync": True}}},
        "component_groups": {
            "deermod:baby": {"minecraft:is_baby": {}, "minecraft:scale": {"value": 0.5}, "minecraft:ageable": ageable(REIN_FOOD),
                             "minecraft:behavior.follow_parent": {"priority": 6, "speed_multiplier": 1.2}},
            "deermod:adult": {"minecraft:experience_reward": XP, "minecraft:loot": {"table": "loot_tables/entities/deermod_reindeer.json"}},
            "deermod:wild": {"minecraft:tameable": {"probability": 0.33, "tame_items": REIN_FOOD, "tame_event": {"event": "deermod:tamed", "target": "self"}}},
            "deermod:tame": {"minecraft:is_tamed": {}, "minecraft:persistent": {},
                             "minecraft:behavior.breed": {"priority": 3, "speed_multiplier": 1.0},
                             "minecraft:breedable": {"require_tame": True, "breed_items": REIN_FOOD,
                                                     "breeds_with": {"deermod:reindeer": {}}}},
            "deermod:tame_baby": {"minecraft:is_tamed": {}, "minecraft:persistent": {}},
            "deermod:unsaddled": {"minecraft:interact": {"interactions": [{
                "on_interact": {"filters": {"all_of": [family("player"), holding("saddle")]}, "event": "deermod:saddled", "target": "self"},
                "use_item": True, "swing": True, "play_sounds": "saddle", "interact_text": "action.interact.saddle"}]}},
            "deermod:saddled": {
                "minecraft:is_saddled": {}, "minecraft:behavior.player_ride_tamed": {"priority": 1},
                "minecraft:loot": {"table": "loot_tables/entities/deermod_reindeer_saddled.json"},
                "minecraft:rideable": {"seat_count": 1, "family_types": ["player"], "crouching_skip_interact": True, "interact_text": "action.interact.ride.horse",
                                       "on_rider_enter_event": "deermod:mounted", "on_rider_exit_event": "deermod:rider_left",
                                       "seats": [{"position": [0.0, 1.35, -0.05]}]},
                "minecraft:interact": {"interactions": [{
                    "on_interact": {"filters": {"all_of": [family("player"), holding("shears"), {"test": "rider_count", "subject": "self", "operator": "equals", "value": 0}]},
                                    "event": "deermod:unsaddled", "target": "self"},
                    "hurt_item": 1, "spawn_items": {"table": "loot_tables/entities/saddle.json"}, "play_sounds": "unsaddle", "vibration": "shear", "interact_text": "action.interact.removesaddle"}]}},
            "deermod:grounded": {"minecraft:physics": {}, "minecraft:movement": {"value": 0.25}},
            # Ridden on foot. Being able to jump is what makes touch screens show a jump button.
            "deermod:reins": {"minecraft:input_ground_controlled": {}, "minecraft:can_power_jump": {}, "minecraft:horse.jump_strength": {"value": 0.5}},
            # Same recipe the happy ghast uses, about three times as fast.
            "deermod:flying": {"minecraft:physics": {"has_gravity": False}, "minecraft:can_fly": {},
                               "minecraft:movement": {"value": 0.05}, "minecraft:flying_speed": {"value": 0.05},
                               "minecraft:free_camera_controlled": {"strafe_speed_modifier": 0.5, "backwards_movement_modifier": 0.4},
                               "minecraft:vertical_movement_action": {"vertical_velocity": 0.5}}},
        "components": c,
        "events": {
            "minecraft:entity_spawned": groups(["deermod:adult", "deermod:wild", "deermod:grounded"]),
            "minecraft:entity_born": groups(["deermod:baby", "deermod:tame_baby", "deermod:grounded"]),
            "minecraft:ageable_grow_up": groups(["deermod:adult", "deermod:tame", "deermod:unsaddled"], ["deermod:baby", "deermod:tame_baby"]),
            "deermod:tamed": groups(["deermod:tame", "deermod:unsaddled"], ["deermod:wild"]),
            "deermod:saddled": groups(["deermod:saddled"], ["deermod:unsaddled"]),
            "deermod:unsaddled": groups(["deermod:unsaddled", "deermod:adult"], ["deermod:saddled"]),
            # scripts/reindeer_flight.js decides when to take off and land.
            "deermod:mounted": groups(["deermod:reins"]),
            "deermod:take_off": groups(["deermod:flying"], ["deermod:grounded", "deermod:reins"], set_property={"deermod:flying": True}),
            "deermod:land": groups(["deermod:grounded", "deermod:reins"], ["deermod:flying"], set_property={"deermod:flying": False}),
            "deermod:rider_left": {"sequence": [
                groups(["deermod:grounded"], ["deermod:flying", "deermod:reins"], set_property={"deermod:flying": False}),
                # Slipping off in mid-air should not be deadly.
                # The on_ground filter stays true while hovering, so look for empty air below instead.
                {"queue_command": {"command": "execute at @s if block ~~-1~ air if block ~~-2~ air if block ~~-3~ air run effect @p[r=5] slow_falling 20 0 true"}}]}}}}

def spawn(name, weight, lo, hi, biome):
    return {"format_version": "1.8.0", "minecraft:spawn_rules": {"description": {"identifier": f"deermod:{name}", "population_control": "animal"}, "conditions": [{
        "minecraft:spawns_on_surface": {}, "minecraft:spawns_on_block_filter": ["minecraft:grass_block", "minecraft:snow", "minecraft:snow_layer"] if name == "reindeer" else "minecraft:grass_block",
        "minecraft:brightness_filter": {"min": 7, "max": 15, "adjust_for_weather": False},
        "minecraft:weight": {"default": weight}, "minecraft:herd": {"min_size": lo, "max_size": hi}, "minecraft:biome_filter": biome}]}}

def tag(t, yes=True): return {"test": "has_biome_tag", "operator": "==" if yes else "!=", "value": t}

def loot(lo, hi, saddle=False):
    looting = {"function": "looting_enchant", "count": {"min": 0, "max": 1}}
    pools = [{"rolls": 1, "entries": [{"type": "item", "name": "minecraft:leather", "weight": 1, "functions": [{"function": "set_count", "count": {"min": 0, "max": 2}}, looting]}]},
             {"rolls": 1, "entries": [{"type": "item", "name": "deermod:venison", "weight": 1, "functions": [{"function": "set_count", "count": {"min": lo, "max": hi}},
                 {"function": "furnace_smelt", "conditions": [{"condition": "entity_properties", "entity": "this", "properties": {"on_fire": True}}]}, looting]}]}]
    if saddle: pools.append({"rolls": 1, "entries": [{"type": "item", "name": "minecraft:saddle", "weight": 1}]})
    return {"pools": pools}

def food(name, nutrition, sat):
    return {"format_version": "1.21.100", "minecraft:item": {"description": {"identifier": f"deermod:{name}", "menu_category": {"category": "nature" if name == "venison" else "equipment", "group": "minecraft:itemGroup.name." + ("rawFood" if name == "venison" else "cookedFood")}},
        "components": {"minecraft:icon": f"deermod_{name}", "minecraft:display_name": {"value": f"item.deermod:{name}"}, "minecraft:max_stack_size": 64,
                       "minecraft:food": {"nutrition": nutrition, "saturation_modifier": sat, "can_always_eat": False},
                       "minecraft:use_modifiers": {"use_duration": 1.6, "movement_modifier": 0.35}, "minecraft:use_animation": "eat", "minecraft:tags": {"tags": ["minecraft:is_food", "minecraft:is_meat"]}}}}

# ---- geometry: Java is y-down from 24, Bedrock is y-up with absolute pivots. x, z and rotation signs carry over.
def r(v): v = round(v, 4); return int(v) if v == int(v) else v
def geometry(model, uv, tw, th, name):
    pivots, bones = {}, []
    for part, parent, piv, rot, boxes in model:
        base = pivots.get(parent, (0, 0, 0)); p = tuple(a + b for a, b in zip(base, piv)); pivots[part] = p
        bone = {"name": part, "pivot": [r(p[0]), r(24 - p[1]), r(p[2])]}
        if parent: bone["parent"] = parent
        if any(rot): bone["rotation"] = [r(math.degrees(a)) for a in rot]
        cubes = []
        for n, x, y, z, bw, bh, bd, inf in boxes:
            c = {"origin": [r(p[0] + x), r(24 - (p[1] + y + bh)), r(p[2] + z)], "size": [bw, bh, bd], "uv": list(uv[(n, bw, bh, bd)])}
            if inf: c["inflate"] = inf
            cubes.append(c)
        if cubes: bone["cubes"] = cubes
        bones.append(bone)
    return {"format_version": "1.12.0", "minecraft:geometry": [{"description": {"identifier": f"geometry.deermod.{name}", "texture_width": tw, "texture_height": th,
            "visible_bounds_width": 4, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1.5, 0]}, "bones": bones}]}

def client(name, scale, baby):
    anim = ["walk", "look", {"baby_head": "query.is_baby"}]
    a = {"walk": "animation.deermod.walk", "look": "animation.common.look_at_target", "baby_head": "animation.deermod.baby_head"}
    if name == "reindeer":
        a["fly"] = "animation.deermod.fly"; anim[0] = {"walk": f"!{FLYING}"}; anim.append({"fly": FLYING})
    extra = {}
    if name == "reindeer":
        a["snow_trail"] = "controller.animation.deermod.snow_trail"; anim.append("snow_trail")
        extra["particle_effects"] = {"snow_trail": "deermod:snow_trail"}
        a["chimes"] = "animation.deermod.chimes"; anim.append({"chimes": FLYING})
        extra["sound_effects"] = {"chime": "deermod.reindeer.chime"}
    return {"format_version": "1.10.0", "minecraft:client_entity": {"description": {"identifier": f"deermod:{name}", "materials": {"default": "entity_alphatest"},
        "textures": {"default": f"textures/entity/deermod/{name}", "baby": f"textures/entity/deermod/{baby}"}, "geometry": {"default": f"geometry.deermod.{name}"},
        "animations": a, "scripts": {"scale": str(scale), "animate": anim}, "render_controllers": [f"controller.render.deermod.{name}"],
        **extra, "spawn_egg": {"texture": f"deermod_{name}_spawn_egg", "texture_index": 0}}}}

def snow_trail():
    """Snowflakes shed under a ridden reindeer. They stay where they fall, so a moving reindeer leaves a trail."""
    return {"format_version": "1.10.0", "particle_effect": {
        "description": {"identifier": "deermod:snow_trail", "basic_render_parameters": {"material": "particles_alpha", "texture": "textures/particle/deermod_snowflake"}},
        "components": {
            "minecraft:emitter_rate_steady": {"spawn_rate": 40, "max_particles": 100},
            "minecraft:emitter_lifetime_looping": {"active_time": 1},
            "minecraft:emitter_shape_box": {"offset": [0, 0.2, 0], "half_dimensions": [0.7, 0.1, 0.7], "direction": [0, -1, 0]},
            "minecraft:particle_initial_speed": 0.3,
            "minecraft:particle_initial_spin": {"rotation": "variable.particle_random_1 * 360", "rotation_rate": "(variable.particle_random_2 - 0.5) * 120"},
            "minecraft:particle_lifetime_expression": {"max_lifetime": "1.2 + variable.particle_random_3 * 0.8"},
            "minecraft:particle_motion_dynamic": {"linear_acceleration": [0, -0.6, 0], "linear_drag_coefficient": 0.8},
            "minecraft:particle_appearance_billboard": {
                "size": ["0.06 + variable.particle_random_4 * 0.05", "0.06 + variable.particle_random_4 * 0.05"], "facing_camera_mode": "lookat_xyz",
                "uv": {"texture_width": 8, "texture_height": 8, "uv": [0, 0], "uv_size": [8, 8]}},
            "minecraft:particle_appearance_tinting": {"color": [1, 1, 1, "math.clamp((variable.particle_lifetime - variable.particle_age) * 2.5, 0, 1)"]}}}}

def snowflake():
    rows = ["...#....", ".#.#.#..", "..###...", "#######.", "..###...", ".#.#.#..", "...#....", "........"]
    img = A.Image.new("RGBA", (8, 8), (255, 255, 255, 0))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c == "#": img.putpixel((x, y), (255, 255, 255, 255) if abs(x - 3) + abs(y - 3) < 3 else (214, 234, 250, 255))
    return img

def swing(k, phase): return f"math.cos(query.modified_distance_moved * 38.17 + {phase}) * {k} * query.modified_move_speed"

def main():
    A.main()
    for d in (BP, RP): shutil.rmtree(d, ignore_errors=True)
    hdr = lambda n, u, d: {"name": n, "description": d, "uuid": u, "version": VERSION, "min_engine_version": ENGINE}
    desc = "Deer to hunt, venison to cook, and rare reindeer you can tame, saddle and fly."
    w(BP, "manifest.json", {"format_version": 2, "header": hdr("Deer Mod", UUID["bp"], desc), "modules": [
        {"type": "data", "uuid": UUID["bpm"], "version": VERSION},
        {"type": "script", "language": "javascript", "entry": "scripts/reindeer_flight.js", "uuid": UUID["script"], "version": VERSION}],
        "dependencies": [{"uuid": UUID["rp"], "version": VERSION}, {"module_name": "@minecraft/server", "version": "2.0.0"}]})
    os.makedirs(f"{BP}/scripts", exist_ok=True); shutil.copy(os.path.join(ROOT, "tools/reindeer_flight.js"), f"{BP}/scripts/")
    w(RP, "manifest.json", {"format_version": 2, "header": hdr("Deer Mod Resources", UUID["rp"], desc), "modules": [{"type": "resources", "uuid": UUID["rpm"], "version": VERSION}]})
    w(BP, "entities/deer.json", deer()); w(BP, "entities/reindeer.json", reindeer())
    w(BP, "spawn_rules/deer.json", spawn("deer", 8, 2, 4, {"all_of": [tag("animal"), tag("frozen", False), tag("cold", False), {"any_of": [tag("forest"), tag("taiga"), tag("plains")]}]}))
    w(BP, "spawn_rules/reindeer.json", spawn("reindeer", 1, 1, 1, {"any_of": [tag("ice_plains"), tag("grove"), tag("snowy_slopes"), {"all_of": [tag("cold"), tag("taiga")]}]}))
    w(BP, "loot_tables/entities/deermod_deer.json", loot(1, 3)); w(BP, "loot_tables/entities/deermod_reindeer.json", loot(2, 3)); w(BP, "loot_tables/entities/deermod_reindeer_saddled.json", loot(2, 3, True))
    w(BP, "items/venison.json", food("venison", 3, 0.3)); w(BP, "items/cooked_venison.json", food("cooked_venison", 8, 0.8))
    w(BP, "recipes/cooked_venison.json", {"format_version": "1.20.10", "minecraft:recipe_furnace": {"description": {"identifier": "deermod:cooked_venison"}, "unlock": [{"item": "deermod:venison"}],
        "tags": ["furnace", "smoker", "campfire", "soul_campfire"], "input": "deermod:venison", "output": "deermod:cooked_venison"}})

    w(RP, "models/entity/deer.geo.json", geometry(A.DEER, A.DEER_UV, 64, 64, "deer")); w(RP, "models/entity/reindeer.geo.json", geometry(A.REINDEER, A.REIN_UV, 128, 64, "reindeer"))
    w(RP, "entity/deer.entity.json", client("deer", 1.0, "fawn")); w(RP, "entity/reindeer.entity.json", client("reindeer", 1.15, "calf"))
    def rc(vis): return {"geometry": "Geometry.default", "materials": [{"*": "Material.default"}], "textures": ["query.is_baby ? Texture.baby : Texture.default"], "part_visibility": [{"*": True}, *vis]}
    w(RP, "render_controllers/deermod.render_controllers.json", {"format_version": "1.8.0", "render_controllers": {
        "controller.render.deermod.deer": rc([{"*antler*": "query.property('deermod:buck') && !query.is_baby"}]),
        "controller.render.deermod.reindeer": rc([{"*antler*": "!query.is_baby"}, {"saddle": "query.is_saddled"}])}})
    walk = {b: {"rotation": [swing(48, ph), 0, 0]} for b, ph in (("right_hind_leg", 0), ("left_hind_leg", 180), ("right_front_leg", 180), ("left_front_leg", 0))}
    walk["tail"] = {"rotation": ["math.clamp((query.modified_move_speed - 0.5) * 230, 0, 125)", 0, 0]}
    s = "math.sin(query.life_time * 400) * 31"
    w(RP, "animations/deermod.animation.json", {"format_version": "1.8.0", "animations": {
        "animation.deermod.walk": {"loop": True, "bones": walk}, "animation.deermod.chimes": {"loop": True, "animation_length": 0.6, "sound_effects": {"0.0": {"effect": "chime"}}},
        "animation.deermod.baby_head": {"loop": True, "bones": {"head": {"scale": 1.35}}},
        "animation.deermod.fly": {"loop": True, "bones": {"right_front_leg": {"rotation": [f"-31 + {s}", 0, 0]}, "left_front_leg": {"rotation": [f"-20 + {s}", 0, 0]},
            "right_hind_leg": {"rotation": [f"31 - {s}", 0, 0]}, "left_hind_leg": {"rotation": [f"20 - {s}", 0, 0]}}}}})
    w(RP, "animation_controllers/deermod.animation_controllers.json", {"format_version": "1.10.0", "animation_controllers": {"controller.animation.deermod.snow_trail": {
        "initial_state": "default", "states": {
            "default": {"transitions": [{"flying": FLYING}]},
            "flying": {"particle_effects": [{"effect": "snow_trail"}], "transitions": [{"default": f"!{FLYING}"}]}}}}})
    # The game's own amethyst chime, at the same volume, pitch range and 12-tick rhythm as the Java mod.
    w(RP, "sounds/sound_definitions.json", {"format_version": "1.20.20", "sound_definitions": {"deermod.reindeer.chime": {"category": "neutral",
        "sounds": [{"name": "sounds/block/amethyst/shimmer", "volume": 0.6, "pitch": p} for p in (1.4, 1.5, 1.6, 1.7, 1.8)]}}})
    w(RP, "particles/snow_trail.particle.json", snow_trail())
    os.makedirs(f"{RP}/textures/particle", exist_ok=True); snowflake().save(f"{RP}/textures/particle/deermod_snowflake.png")
    icons = ["venison", "cooked_venison", "deer_spawn_egg", "reindeer_spawn_egg"]
    w(RP, "textures/item_texture.json", {"resource_pack_name": "deermod", "texture_name": "atlas.items", "texture_data": {f"deermod_{i}": {"textures": f"textures/items/deermod/{i}"} for i in icons}})
    def ev(p): return {"volume": 0.8, "pitch": p, "events": {"hurt": "mob.llama.hurt", "death": "mob.llama.death", "step": {"sound": "mob.llama.step", "volume": 0.15, "pitch": 1.0}}}
    rs = ev([0.8, 1.0]); rs["events"]["ambient"] = "mob.horse.breathe"
    w(RP, "sounds.json", {"entity_sounds": {"entities": {"deermod:deer": ev([1.2, 1.4]), "deermod:reindeer": rs}}})
    w(RP, "texts/en_US.lang", "\n".join(["entity.deermod:deer.name=Deer", "entity.deermod:reindeer.name=Reindeer", "item.spawn_egg.entity.deermod:deer.name=Deer Spawn Egg",
        "item.spawn_egg.entity.deermod:reindeer.name=Reindeer Spawn Egg", "item.deermod:venison=Raw Venison", "item.deermod:cooked_venison=Cooked Venison", "action.hint.exit.deermod:reindeer=Sneak to dismount"]) + "\n")
    w(RP, "texts/languages.json", ["en_US"])
    src = os.path.join(A.RES, "textures")
    def cp(a, b): os.makedirs(os.path.dirname(b), exist_ok=True); shutil.copy(a, b)
    for i in icons: cp(f"{src}/item/{i}.png", f"{RP}/textures/items/deermod/{i}.png")
    for d, t in (("deer", "deer"), ("deer", "fawn"), ("reindeer", "reindeer"), ("reindeer", "calf")): cp(f"{src}/entity/{d}/{t}.png", f"{RP}/textures/entity/deermod/{t}.png")
    for d in (BP, RP): cp(os.path.join(A.RES, "icon.png"), f"{d}/pack_icon.png")
    os.makedirs(f"{ROOT}/dist", exist_ok=True)
    with zipfile.ZipFile(f"{ROOT}/dist/deer-mod-bedrock-v{'.'.join(map(str, VERSION))}.mcaddon", "w", zipfile.ZIP_DEFLATED) as z:
        for d in (BP, RP):
            for dp, _, fs in sorted(os.walk(d)):
                for fn in sorted(fs): p = os.path.join(dp, fn); z.write(p, os.path.relpath(p, OUT))

if __name__ == "__main__":
    main()
