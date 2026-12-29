import { ItemStack, system } from "@minecraft/server";
import { noise, now } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import { block, perm, typeAt, AIR, GRASS } from "./world.js";
import * as Survive from "./survive.js";
import * as Goals from "./goals.js";
import { players } from "./engine.js";
import { later } from "./later.js";

/**
 * Something good in every season: flowers in spring, more fish in summer, a richer harvest and mushrooms in fall, and fish
 * under the ice in winter. Rainbows, fireflies and northern lights are only seen, see skylights.js.
 */
const FLOWERS = ["dandelion", "poppy", "azure_bluet", "oxeye_daisy", "cornflower", "red_tulip", "orange_tulip", "pink_tulip", "white_tulip"].map((n) => "minecraft:" + n);
const MUSHROOMS = ["minecraft:brown_mushroom", "minecraft:red_mushroom"];
const HARVEST = { "minecraft:wheat": "wheat", "minecraft:carrots": "carrot", "minecraft:potatoes": "potato", "minecraft:beetroot": "beetroot" };
/** Blocks around a flower or a mushroom where no other comes up, so they never take over, however many years go by. */
const APART = 4, RIPE = 7;

const here = (x, y, z) => config.seasonGifts && (W.climate(x, y, z) & 3) > 0;

/** One time in two there is one more of it in fall. */
export function harvest(p, { x, y, z }, permutation) {
  const month = now.clock.month(), more = HARVEST[permutation.type.id];
  if (!more || month < 6 || month > 8 || p.getGameMode() === "Creative" || permutation.getState("growth") < RIPE || !here(x, y, z) || W.rnd(2)) return;
  W.dim.spawnItem(new ItemStack("minecraft:" + more, 1), { x: x + 0.5, y: y + 0.3, z: z + 0.5 });
  Goals.reach(p, "harvest");
}

/** Flowers come up in the open in April and May, mushrooms under the trees in fall. Only where the game runs, not in land that catches up. */
export function grow(clock, x, z, boost) {
  if (!config.seasonGifts || now.replay || Math.random() >= 0.0015 * boost) return;
  const month = clock.month(), flowers = month === 1 || month === 2, c = W.col(x, z);
  if ((!flowers && (month < 6 || month > 8)) || c.g === W.NONE || clock.freezing(c.g)) return;
  // Flowers want the sky, mushrooms a tree above them.
  if (flowers === (c.bare === c.g)) plant(x, c.bare, z, flowers);
}

/** Puts one there if there is room for it. */
export function plant(x, y, z, flower) {
  const there = typeAt(x, y, z), soil = typeAt(x, y - 1, z);
  if ((there !== AIR && there !== "minecraft:short_grass") || (soil !== GRASS && (flower || soil !== "minecraft:podzol"))) return false;
  if (W.anyIn(x - APART, y - 2, z - APART, x + APART, y + 2, z + APART, flower ? [...FLOWERS, ...MUSHROOMS] : MUSHROOMS)) return false;
  // The same kind grows together.
  const kind = noise(x >> 4, 23, z >> 4);
  return W.put(x, y, z, perm(flower ? FLOWERS[Math.floor(kind * FLOWERS.length)] : MUSHROOMS[kind < 0.6 ? 0 : 1]));
}

// ---------------------------------------------------------------- fishing

const FISH = /^minecraft:(cod|salmon|tropical_fish|pufferfish)$/;
/** Hooks in the water, and those reeled in a moment ago: the game does not say when somebody catches something. */
const hooks = new Map();
const GONE = 10;

export function cast(entity) {
  if (entity.typeId === "minecraft:fishing_hook") hooks.set(entity.id, { entity, at: { ...entity.location }, seen: system.currentTick });
}

export function tick() {
  for (const [id, h] of hooks) {
    if (h.entity.isValid) {
      h.at = { ...h.entity.location };
      h.seen = system.currentTick;
    } else if (system.currentTick - h.seen > GONE) hooks.delete(id);
  }
}

/** Somebody is fishing here, so the water stays open. */
export function fishing(x, z) {
  for (const { at } of hooks.values()) if (Math.hypot(at.x - x - 0.5, at.z - z - 0.5) < 3) return true;
  return false;
}

const ice = ({ x, y, z }) => W.anyIn(Math.floor(x) - 2, Math.floor(y) - 1, Math.floor(z) - 2, Math.floor(x) + 2, Math.floor(y), Math.floor(z) + 2, ["minecraft:ice", "minecraft:packed_ice", "minecraft:blue_ice", "minecraft:frosted_ice", W.THIN]);

/** An item appeared. If it is a fish where a hook was just taken out of the water, every other time there is a second one, in summer, and in winter through a hole in the ice. */
export function landed(entity) {
  if (entity.typeId !== "minecraft:item" || !hooks.size) return;
  const fish = entity.getComponent("minecraft:item")?.itemStack, at = { ...entity.location };
  if (!fish || !FISH.test(fish.typeId)) return;
  later(2, () => {
    const hook = [...hooks.values()].find((h) => !h.entity.isValid && Math.hypot(h.at.x - at.x, h.at.y - at.y, h.at.z - at.z) < 2.5);
    if (!hook) return;
    const x = Math.floor(hook.at.x), y = Math.floor(hook.at.y), z = Math.floor(hook.at.z), month = now.clock.month();
    if (!here(x, y, z)) return;
    // It flies to whoever holds the rod.
    const far = (q) => Math.hypot(q.location.x - at.x, q.location.z - at.z), p = players().filter((q) => far(q) < 40).sort((a, b) => far(a) - far(b))[0];
    if (!p) return;
    const frozen = Survive.coldAt(x, y, z) && ice(hook.at);
    if (frozen) Goals.reach(p, "ice_fishing");
    if ((!frozen && (month < 3 || month > 5)) || W.rnd(2)) return;
    W.dim.spawnItem(new ItemStack(fish.typeId, 1), p.location);
  });
}
