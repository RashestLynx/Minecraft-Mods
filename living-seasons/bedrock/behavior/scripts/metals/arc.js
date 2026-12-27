import { ItemStack } from "@minecraft/server";
import { gather, HEAT } from "../furniture/stove.js";
import { ALLOYS, ORES, RARE } from "./table.js";

/** Hot enough for every metal there is: mixes first, then whatever is raw. The hardest only melt over blaze rods or lava. */
const HOT = "ls:hot";
/** One in this many raw lumps has something else in it. */
const LUCK = 3;
const PLAIN = { "minecraft:raw_iron": "minecraft:iron_ingot", "minecraft:raw_copper": "minecraft:copper_ingot", "minecraft:raw_gold": "minecraft:gold_ingot", "minecraft:ancient_debris": "minecraft:netherite_scrap" };
const COAL = { "minecraft:coal": 8, "minecraft:charcoal": 8, "minecraft:coal_block": 80 };
const BLAZE = { "minecraft:blaze_rod": 12, "minecraft:lava_bucket": 20 };
/** What the next lump of rare earth turns out to be, by furnace. */
const next = new Map();

function pick(sides) {
  let at = Math.floor(Math.random() * sides.reduce((sum, [, n]) => sum + n, 0));
  return sides.find(([, n]) => (at -= n) < 0)[0];
}

function rare(store) {
  if (!next.has(store.id)) next.set(store.id, RARE[Math.floor(Math.random() * RARE.length)]);
  return next.get(store.id);
}

/** Everything that could be made of this, best first. */
function* jobs(items, store) {
  for (const [out, count, needs, hot] of ALLOYS) {
    const take = gather(items, needs.map(([id, n]) => [[id], n]));
    if (take) yield { out, count, take, hot };
  }
  for (const [i, s] of items) {
    const take = new Map([[i, 1]]), ore = ORES[s.typeId];
    if (ore) yield { out: ore[0], count: 1, take, hot: ore[1], sides: ore[2] };
    else if (s.typeId === "ls:raw_rare_earth") yield { out: rare(store), count: 1, take, hot: false, rare: true };
    else if (PLAIN[s.typeId]) yield { out: PLAIN[s.typeId], count: 1, take, hot: false };
  }
}

export const ARC = {
  jobs,
  fires: (j) => (j.hot ? [[HOT, BLAZE]] : [[HEAT, COAL], [HOT, BLAZE]]),
  done(j, c, block, store) {
    if (j.rare) next.delete(store.id);
    if (!j.sides || Math.random() * LUCK >= 1) return;
    const { x, y, z } = block.location, rest = c.addItem(new ItemStack(pick(j.sides)));
    if (rest) block.dimension.spawnItem(rest, { x: x + 0.5, y: y + 1.1, z: z + 0.5 });
  },
};
