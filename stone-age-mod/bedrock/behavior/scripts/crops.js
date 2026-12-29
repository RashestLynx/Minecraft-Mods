import { MONTHS, now } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";

/** Every crop has its own months. In the others it grows at a quarter of the pace, and in winter not at all, see winter.js. */
export const SLOW = 4;
/** First and last month of each stretch, 0 is March. The names are what the almanac calls them. */
const CROPS = {
  "minecraft:potatoes": ["Potatoes", "potato", 0, 3],
  "minecraft:carrots": ["Carrots", "carrot", 0, 2, 6, 7],
  "minecraft:wheat": ["Wheat", "wheat_seeds", 2, 5],
  "minecraft:torchflower_crop": ["Torchflowers", "torchflower_seeds", 2, 5],
  "minecraft:melon_stem": ["Melons", "melon_seeds", 3, 5],
  "minecraft:sweet_berry_bush": ["Sweet berries", "sweet_berries", 4, 7],
  "minecraft:beetroot": ["Beetroots", "beetroot_seeds", 5, 8],
  "minecraft:pumpkin_stem": ["Pumpkins", "pumpkin_seeds", 6, 8],
};
const SEEDS = new Map(Object.entries(CROPS).map(([crop, [, seed]]) => ["minecraft:" + seed, crop]));

export const all = () => Object.keys(CROPS);
export const nameOf = (crop) => CROPS[crop][0];

export function inSeason(crop, month) {
  const m = CROPS[crop]?.slice(2);
  return !m || m.some((from, i) => i % 2 === 0 && month >= from && month <= m[i + 1]);
}

/** "March to May, September to October". */
export function when(crop) {
  const m = CROPS[crop].slice(2), parts = [];
  for (let i = 0; i < m.length; i += 2) parts.push(`${MONTHS[m[i]]} to ${MONTHS[m[i + 1]]}`);
  return parts.join(", ");
}

/** Deserts, badlands, savannas and jungles have no seasons, so everything grows there all year. */
export const slow = (crop, x, y, z) => config.cropSeasons && !inSeason(crop, now.clock.month()) && (W.climate(x, y, z) & 3) > 0;

/** Only a word for whoever sows it now: it is planted all the same. */
export function advice(block, item) {
  const crop = SEEDS.get(item);
  if (!crop || block.typeId !== "minecraft:farmland" || block.dimension.id !== "minecraft:overworld" || !slow(crop, block.x, block.y, block.z)) return undefined;
  return `${nameOf(crop)} will grow slowly now. Months: ${when(crop)}`;
}
