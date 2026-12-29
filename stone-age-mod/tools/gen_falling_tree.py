"""The tree that tips over on Bedrock: a trunk of up to 24 logs, and for every height a layer of leaves in three sizes."""
import json, os
B = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "bedrock")
HIGH = 24
def save(p, d):
    p = os.path.join(B, p); os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, "w", newline="\n").write(json.dumps(d, separators=(",", ":")) + "\n")
def cube(x, y, z, top):
    """One block. Its trunk stands behind the edge it tips over."""
    side = {"uv": [0, 0], "uv_size": [16, 16]}; end = {"uv": [top, 0], "uv_size": [16, 16]}
    return {"origin": [x * 16 - 8, y * 16, z * 16], "size": [16, 16, 16], "uv": {**{f: side for f in ("north", "south", "east", "west")}, "up": end, "down": end}}
LAYER = {1: [(0, 0)], 2: [(x, z) for x in (-1, 0, 1) for z in (-1, 0, 1)], 3: [(x, z) for x in range(-2, 3) for z in range(-2, 3) if abs(x) + abs(z) < 4]}
def geo(name, bones):
    return {"description": {"identifier": name, "texture_width": 16, "texture_height": 16, "visible_bounds_width": 60, "visible_bounds_height": 60, "visible_bounds_offset": [0, 8, 0]}, "bones": [{"name": "root", "pivot": [0, 0, 0]}] + bones}
save("resource/models/entity/ls_falling_tree.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [
    geo("geometry.ls_falling_trunk", [{"name": f"log{i}", "parent": "root", "pivot": [0, 0, 0], "cubes": [cube(0, i, 0, 0)]} for i in range(HIGH)]),
    geo("geometry.ls_falling_crown", [{"name": f"leaf{i}_{r}", "parent": "root", "pivot": [0, 0, 0], "cubes": [cube(x, i, z, 0) for x, z in LAYER[r]]} for i in range(HIGH) for r in LAYER])]})
LOGS = ["log_oak", "log_spruce", "log_birch", "log_jungle", "log_acacia", "log_big_oak", "mangrove_log_side", "cherry_log_side", "pale_oak_log_side", "huge_fungus/crimson_log_side", "huge_fungus/warped_stem_side"]
LEAVES = ["wild/falling_oak", "wild/falling_spruce", "wild/falling_birch", "wild/falling_oak", "wild/falling_oak", "wild/falling_oak", "wild/falling_oak", "cherry_leaves", "pale_oak_leaves"] + [f"ls_leaves_{i}" for i in (1, 2, 3, 4)]
def green():
    """The game colors its leaves only where they grow, so here are our own ones in green."""
    from PIL import Image
    T = os.path.join(B, "resource/textures/blocks"); leaf = Image.open(os.path.join(T, "ls_leaves_2.png")).convert("RGBA"); os.makedirs(os.path.join(T, "wild"), exist_ok=True)
    gray = [(0.3 * r + 0.59 * g + 0.11 * b, a) for r, g, b, a in leaf.getdata()]; mid = sum(l for l, a in gray if a) / sum(1 for l, a in gray if a)
    for name, tint in {"oak": (52, 92, 27), "spruce": (44, 70, 45), "birch": (68, 91, 47)}.items():
        im = Image.new("RGBA", leaf.size); im.putdata([tuple(min(255, int(c * l / mid)) for c in tint) + (a,) if a else (0, 0, 0, 0) for l, a in gray]); im.save(os.path.join(T, f"wild/falling_{name}.png"))
green()
part = lambda i: f"math.mod(math.floor(q.property('ls:layers{i // 8}')/{4 ** (i % 8)}),4)"
save("resource/render_controllers/ls_falling_tree.render_controllers.json", {"format_version": "1.10.0", "render_controllers": {
    "controller.render.ls_falling_trunk": {"arrays": {"textures": {"Array.logs": [f"Texture.log{i}" for i in range(len(LOGS))]}}, "geometry": "Geometry.trunk", "materials": [{"*": "Material.default"}], "textures": ["Array.logs[q.property('ls:log')]"],
        "part_visibility": [{"*": True}] + [{f"log{i}": f"q.property('ls:high')>{i}"} for i in range(1, HIGH)]},
    "controller.render.ls_falling_crown": {"arrays": {"textures": {"Array.leaves": [f"Texture.leaf{i}" for i in range(len(LEAVES))]}}, "geometry": "Geometry.crown", "materials": [{"*": "Material.default"}], "textures": ["Array.leaves[q.property('ls:leaf')]"],
        "part_visibility": [{"*": True}] + [{f"leaf{i}_{r}": f"{part(i)}=={r}"} for i in range(HIGH) for r in LAYER]}}})
save("resource/animations/ls_falling_tree.animation.json", {"format_version": "1.8.0", "animations": {"animation.ls_falling_tree": {"loop": True, "bones": {"root": {"rotation": ["v.lean*57.2958", 0, 0], "scale": ["q.property('ls:wide')?1.8:1", 1, "q.property('ls:wide')?1.8:1"]}}}}})
save("resource/entity/wild/falling_tree.entity.json", {"format_version": "1.10.0", "minecraft:client_entity": {"description": {"identifier": "ls:falling_tree", "materials": {"default": "entity_alphatest"},
    "textures": {**{f"log{i}": "textures/blocks/" + t for i, t in enumerate(LOGS)}, **{f"leaf{i}": "textures/blocks/" + t for i, t in enumerate(LEAVES)}},
    "geometry": {"trunk": "geometry.ls_falling_trunk", "crown": "geometry.ls_falling_crown"}, "animations": {"fall": "animation.ls_falling_tree"},
    "scripts": {"initialize": ["v.lean=0.04;", "v.speed=0.01;"], "pre_animation": ["t.dt=math.min(q.delta_time,0.1)*20;", "v.speed=v.speed+0.06/math.clamp(q.property('ls:high'),5,20)*math.sin(v.lean*57.2958)*t.dt;", "v.lean=math.min(q.property('ls:stop'),v.lean+v.speed*t.dt);"], "animate": ["fall"]},
    "render_controllers": ["controller.render.ls_falling_trunk", "controller.render.ls_falling_crown"]}}})
num = lambda hi, d=0: {"type": "int", "range": [0, hi], "default": d, "client_sync": True}
save("behavior/entities/wild/falling_tree.json", {"format_version": "1.21.100", "minecraft:entity": {"description": {"identifier": "ls:falling_tree", "is_spawnable": False, "is_summonable": True, "properties": {
    "ls:log": num(len(LOGS) - 1), "ls:leaf": num(len(LEAVES) - 1), "ls:high": num(HIGH, 1), "ls:wide": {"type": "bool", "default": False, "client_sync": True}, "ls:stop": {"type": "float", "range": [0.0, 2.1], "default": 1.5, "client_sync": True},
    **{f"ls:layers{i}": num(65535) for i in range(3)}}},
    "component_groups": {"ls:gone": {"minecraft:instant_despawn": {}}},
    "components": {"minecraft:type_family": {"family": ["inanimate"]}, "minecraft:health": {"value": 1, "max": 1}, "minecraft:collision_box": {"width": 0.1, "height": 0.1}, "minecraft:damage_sensor": {"triggers": [{"cause": "all", "deals_damage": "no"}]},
        "minecraft:custom_hit_test": {"hitboxes": [{"width": 0, "height": 0, "pivot": [0, -50, 0]}]},
        # Should the world be closed while it falls, it does not stay behind.
        "minecraft:timer": {"looping": False, "time": 20, "time_down_event": {"event": "ls:gone"}}},
    "events": {"ls:gone": {"add": {"component_groups": ["ls:gone"]}}}}})
