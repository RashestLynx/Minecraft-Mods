import { BlockPermutation, BlockTypes } from "@minecraft/server";

/** Which blocks count as nature. Everything else is somebody's build, and shields what is under it. */
const ids = (names) => names.trim().split(/\s+/).map((n) => "minecraft:" + n).filter((id) => BlockTypes.get(id));
const WOODS = "oak spruce birch jungle acacia dark_oak mangrove cherry pale_oak poplar".split(" ");

export let LOGS, LEAVES, PLANTS, SOIL, ROCK, SUBSOIL, WATER, SEE_THROUGH, WILD_LEAVES, WILD_FILTER, PLACED_FILTER, soil, rock, ground, subsoil, water, plants, logs, seeThrough;
export const AIR = "minecraft:air";
let made = false;

/** Block types can only be looked up once the world is there. */
export function load() {
  if (made) return;
  made = true;
  LOGS = ids(WOODS.map((w) => w + "_log").join(" "));
  LEAVES = ids(WOODS.map((w) => w + "_leaves").join(" ") + " azalea_leaves azalea_leaves_flowered red_poplar_leaves orange_poplar_leaves yellow_poplar_leaves");
  PLANTS = ids(WOODS.map((w) => w + "_sapling").join(" ") + ` mangrove_propagule short_grass tall_grass fern large_fern bush firefly_bush
    short_dry_grass tall_dry_grass deadbush cactus cactus_flower reeds bamboo bamboo_sapling vine cocoa leaf_litter wildflowers pink_petals
    poppy dandelion golden_dandelion blue_orchid allium azure_bluet red_tulip orange_tulip white_tulip pink_tulip oxeye_daisy cornflower
    lily_of_the_valley sunflower lilac rose_bush peony torchflower wither_rose open_eyeblossom closed_eyeblossom
    brown_mushroom red_mushroom brown_mushroom_block red_mushroom_block mushroom_stem shelf_mushroom sweet_berry_bush pumpkin melon_block
    snow_layer moss_carpet pale_moss_carpet pale_hanging_moss azalea flowering_azalea mangrove_roots hanging_roots bee_nest
    big_dripleaf small_dripleaf_block`);
  SOIL = ids(`dirt grass_block podzol coarse_dirt mycelium dirt_with_roots moss_block pale_moss_block mud muddy_mangrove_roots sand red_sand
    gravel clay snow powder_snow hardened_clay white_terracotta orange_terracotta yellow_terracotta brown_terracotta red_terracotta light_gray_terracotta`);
  // Ore lies open on the bare rock. The green covers it, like the soil would have.
  ROCK = ids(`stone granite diorite andesite tuff calcite deepslate cinnabar sulfur
    coal_ore copper_ore iron_ore gold_ore redstone_ore lit_redstone_ore lapis_ore emerald_ore diamond_ore`);
  SUBSOIL = ids("sandstone red_sandstone");
  WATER = ids("water flowing_water seagrass kelp waterlily bubble_column ice frosted_ice packed_ice blue_ice");
  SEE_THROUGH = [AIR, ...PLANTS, ...LEAVES, ...LOGS];
  [soil, rock, subsoil, water, plants, logs] = [SOIL, ROCK, SUBSOIL, WATER, PLANTS, LOGS].map((l) => new Set(l));
  seeThrough = new Set(SEE_THROUGH);
  ground = new Set([...SOIL, ...ROCK]);
  // Leaves people placed are marked persistent. Only the others are wild.
  WILD_LEAVES = LEAVES.flatMap((id) => [false, true].map((update_bit) => BlockPermutation.resolve(id, { persistent_bit: false, update_bit })));
  PLACED_FILTER = { includePermutations: LEAVES.flatMap((id) => [false, true].map((update_bit) => BlockPermutation.resolve(id, { persistent_bit: true, update_bit }))) };
  WILD_FILTER = { includePermutations: WILD_LEAVES };
}

/** Things found around a tree in the wild. Anything else next to a trunk means the logs may be part of a house. */
export const wildAround = () => [...SEE_THROUGH, ...SOIL, ...ROCK, ...SUBSOIL, ...WATER];
