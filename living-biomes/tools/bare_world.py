"""Writes the files that make new land generate as bare rock: bedrock/behavior/biomes and feature_rules.

They are the game's own files with the soil and the plants taken out, so run this again when an update adds biomes.
Run: python3 tools/bare_world.py <folder of a Bedrock Dedicated Server>
"""
import json
import re
import shutil
import struct
import sys
from pathlib import Path

packs = Path(sys.argv[1]) / "behavior_packs"
out = Path(__file__).resolve().parent.parent / "bedrock/behavior"
# Rules that place plants, but in the sea, in caves or in the Nether. Those stay, and so do wells, fossils and ore.
KEEP = re.compile("kelp|seagrass|coral|pickle|dripstone|lush_caves|geode|silverfish|emerald|magma|sculk|sulfur|ice_caves|"
                  "soulsand|crimson|warped|frozen_ocean|desert_well|fossil|gold_ore|surface_sand_|surface_gravel_")
PLANT_PASSES = {"first_pass", "before_surface_pass", "surface_pass", "after_surface_pass"}
CAVES = {"lush_caves", "dripstone_caves", "deep_dark", "sulfur_caves", "ice_caves"}


def entries(kind):
    """The newest version of every file of this kind. Each game version only holds what it changed."""
    newest = {}
    version = lambda p: [int(n) for n in re.findall(r"\d+", p.parent.parent.name)]
    for archive in sorted(packs.glob(f"vanilla*/__brarchive/{kind}.brarchive"), key=version):
        data = archive.read_bytes()
        count = struct.unpack_from("<I", data, 8)[0]
        for i in range(count):
            head = 16 + 256 * i
            name = data[head + 1:head + 1 + data[head]].decode()
            start, length = struct.unpack_from("<II", data, head + 248)
            start += 16 + 256 * count
            file = json.loads(re.sub(r"^\s*//.*$", "", data[start:start + length].decode(), flags=re.M))
            body = next(v for k, v in file.items() if k != "format_version")
            newest[body["description"]["identifier"]] = (Path(name).name, file, body)
    return newest


def write(kind, files):
    shutil.rmtree(out / kind, ignore_errors=True)
    (out / kind).mkdir()
    for name, file in files:
        (out / kind / name).write_text(json.dumps(file, indent=1) + "\n")
    print(len(files), kind)


biomes = []
for id, (name, file, body) in entries("biomes").items():
    parts = body["components"]
    builder = parts.get("minecraft:surface_builder", {}).get("builder")
    tags = parts.get("minecraft:tags", {}).get("tags", [])
    # Not every Overworld biome says so in its tags, but the ones elsewhere do.
    if not builder or {"nether", "the_end"} & set(tags) or id.split(":")[1] in CAVES:
        print("left alone:", id)
        continue
    if builder["type"] in ("minecraft:swamp", "minecraft:mesa"):
        same = ("sea_floor_depth", "sea_floor_material", "foundation_material", "sea_material")
        builder = {"type": "minecraft:overworld", **{k: builder[k] for k in same}}
    builder["top_material"] = builder["mid_material"] = "minecraft:stone"
    parts["minecraft:surface_builder"]["builder"] = builder
    parts.pop("minecraft:surface_material_adjustments", None)
    # Snow would cover the rock again, so on land it is just warm enough for rain. Frozen seas stay frozen.
    climate = parts.get("minecraft:climate", {})
    if climate.get("temperature", 1) < 0.3 and builder["type"] != "minecraft:frozen_ocean":
        climate["temperature"] = 0.3
        climate["snow_accumulation"] = [0.0, 0.0]
    biomes.append((name, file))
write("biomes", biomes)

rules = []
for id, (name, file, body) in entries("feature_rules").items():
    plants = body["conditions"].get("placement_pass") in PLANT_PASSES and not KEEP.search(id)
    # Dirt blobs in the rock would show on the surface, now that nothing covers them.
    if not plants and not re.search("overworld_underground_(intrusive_)?dirt_", id):
        continue
    body.setdefault("distribution", {"x": 0, "y": 0, "z": 0})["iterations"] = 0
    rules.append((name, file))
write("feature_rules", rules)
