import { ItemStack } from "@minecraft/server";
import * as W from "../world.js";
import { tooCold } from "../winter.js";
import { blocks, count, move, store, slots, lid } from "./chests.js";

/** Brings in what is ripe, sows again and puts everything into the chest. */
const AROUND = 12, TALL = 4;
/** What each crop is sown with and what it gives: item, fewest, most. */
const CROPS = {
  "minecraft:wheat": ["minecraft:wheat_seeds", [["minecraft:wheat", 1, 1], ["minecraft:wheat_seeds", 1, 3]]],
  "minecraft:carrots": ["minecraft:carrot", [["minecraft:carrot", 2, 5]]],
  "minecraft:potatoes": ["minecraft:potato", [["minecraft:potato", 2, 5]]],
  "minecraft:beetroot": ["minecraft:beetroot_seeds", [["minecraft:beetroot", 1, 1], ["minecraft:beetroot_seeds", 1, 4]]],
  "minecraft:nether_wart": ["minecraft:nether_wart", [["minecraft:nether_wart", 2, 4]]],
};
const FRUIT = { "minecraft:melon_block": ["minecraft:melon_slice", 3, 7], "minecraft:pumpkin": ["minecraft:pumpkin", 1, 1] };
const CANE = "minecraft:reeds", LAND = "minecraft:farmland", STEMS = ["minecraft:melon_stem", "minecraft:pumpkin_stem"];
const SEEDS = new Map(Object.entries(CROPS).filter(([c]) => c !== "minecraft:nether_wart").map(([c, [seed]]) => [seed, c]));
const LOOK = [...Object.keys(CROPS), ...STEMS, CANE, LAND];
const LEAN = { 2: [0, -1], 3: [0, 1], 4: [-1, 0], 5: [1, 0] };
const isSeed = (id) => SEEDS.has(id), some = (a, b) => a + Math.floor(Math.random() * (b - a + 1));

/** What can be brought in there, and where: a stem gives the fruit it leans to. */
function ripe(dim, at, b) {
  const id = b.typeId, p = b.permutation;
  if (CROPS[id]) return (id === "minecraft:nether_wart" ? p.getState("age") === 3 : p.getState("growth") === 7) && at;
  if (id === CANE) {
    const low = b.below();
    return low?.typeId === CANE && low.below()?.typeId !== CANE && at;
  }
  const lean = STEMS.includes(id) && LEAN[p.getState("facing_direction")];
  if (!lean) return;
  const fruit = { x: at.x + lean[0], y: at.y, z: at.z + lean[1] };
  return FRUIT[dim.getBlock(fruit)?.typeId] && fruit;
}

export function find(me) {
  const { e, dim, home, bag, chest, skipped } = me, here = e.location;
  if (bag.emptySlotsCount <= 2) return store(me);
  const far = (p) => Math.hypot(p.x + 0.5 - here.x, p.y - here.y, p.z + 0.5 - here.z);
  let crop, bare, frozen = false;
  for (const at of blocks(dim, home, AROUND, TALL, LOOK)) {
    const b = dim.getBlock(at);
    if (!b) continue;
    if (b.typeId === LAND) {
      const up = { x: at.x, y: at.y + 1, z: at.z };
      if (!b.above()?.isAir || skipped(up) || (bare && far(up) >= far(bare))) continue;
      if (tooCold(b, "minecraft:wheat_seeds")) frozen = true;
      else bare = up;
      continue;
    }
    const got = ripe(dim, at, b);
    if (got && !skipped(got) && (!crop || far(got) < far(crop))) crop = got;
  }
  if (crop) return { at: crop, act: () => harvest(dim, crop, bag) };
  if (bare && count(bag, isSeed)) return { at: bare, act: () => sow(dim, bare, bag) };
  if (bare && count(chest.get(), isSeed)) return { at: chest.at, act() {
    const c = chest.get(), seed = c && seedFor(dim, bare, c);
    if (seed) move(c, bag, (id) => id === seed, 16);
    lid(dim, chest.at);
  } };
  if (bag.emptySlotsCount < bag.size) return store(me);
  return bare ? "no_seeds" : frozen || blocks(dim, home, AROUND, TALL, [W.FIELD]).length ? "winter" : "idle";
}

/** The same as next to it, if there is any of that. */
function seedFor(dim, at, c) {
  const near = new Set();
  for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) near.add(dim.getBlock({ x: at.x + dx, y: at.y, z: at.z + dz })?.typeId);
  let any;
  for (const [, s] of slots(c)) {
    if (!isSeed(s.typeId)) continue;
    if (near.has(SEEDS.get(s.typeId))) return s.typeId;
    any ??= s.typeId;
  }
  return any;
}

export function harvest(dim, at, bag) {
  const b = dim.getBlock(at), id = b?.typeId, crop = CROPS[id];
  if (!b || !(crop ? ripe(dim, at, b) : id === CANE || FRUIT[id])) return;
  const middle = b.center(), got = new Map();
  for (const [what, a, z] of crop ? crop[1] : [id === CANE ? ["minecraft:sugar_cane", 1, 1] : FRUIT[id]]) got.set(what, (got.get(what) ?? 0) + some(a, z));
  const again = crop && !tooCold(b.below(), crop[0] === "minecraft:nether_wart" ? "" : crop[0]);
  if (again) {
    got.set(crop[0], got.get(crop[0]) - 1);
    b.setPermutation(b.permutation.withState(id === "minecraft:nether_wart" ? "age" : "growth", 0));
  } else b.setType("minecraft:air");
  dim.playSound(crop ? "dig.grass" : "dig.wood", middle);
  for (const [what, n] of got) {
    if (n <= 0) continue;
    const over = bag.addItem(new ItemStack(what, n));
    if (over) dim.spawnItem(over, middle);
  }
}

export function sow(dim, at, bag) {
  const b = dim.getBlock(at), seed = seedFor(dim, at, bag);
  if (!seed || !b?.isAir || b.below()?.typeId !== LAND) return;
  b.setType(SEEDS.get(seed));
  for (const [i, s] of slots(bag)) {
    if (s.typeId !== seed) continue;
    if (s.amount > 1) {
      s.amount--;
      bag.setItem(i, s);
    } else bag.setItem(i, undefined);
    break;
  }
  dim.playSound("dig.grass", b.center());
}
