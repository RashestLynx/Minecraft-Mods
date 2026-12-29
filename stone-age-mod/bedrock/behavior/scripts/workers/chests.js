import { BlockVolume, BlockPermutation } from "@minecraft/server";
import * as W from "../world.js";

/** The chest a worker uses, and what it carries. */
const NEAR = 10, CHESTS = ["minecraft:chest", "minecraft:trapped_chest", "minecraft:barrel"];
/** Helpers of the furniture with room inside that are no machines and no trash cans. */
const FURNITURE = /^lf:(fridge|freezer|large_freezer|nightstand|desk|dresser|bookcase|kitchen_counter|wall_cabinet)_store/;

/** The last row of its window is what it carries for its work. The rows above are for its pay. */
const BAG = 9;
export const isPay = (id) => id === "minecraft:gold_ingot" || id === "minecraft:emerald" || id === "minecraft:diamond";
/** How much a bite of it is. The game tells that only of food that came with a pack. */
const FOOD = { apple: 4, golden_apple: 4, enchanted_golden_apple: 4, baked_potato: 5, beef: 3, beetroot: 1, beetroot_soup: 6, bread: 5, carrot: 3, chicken: 2, cod: 2, cooked_beef: 8, cooked_chicken: 6, cooked_cod: 5, cooked_mutton: 6, cooked_porkchop: 8,
  cooked_rabbit: 5, cooked_salmon: 6, cookie: 2, dried_kelp: 1, glow_berries: 2, golden_carrot: 6, honey_bottle: 6, melon_slice: 2, mushroom_stew: 6, mutton: 2, porkchop: 3, potato: 1, pumpkin_pie: 8, rabbit: 3, rabbit_stew: 10, salmon: 2, sweet_berries: 2, tropical_fish: 1 };
export const foodIn = (s) => (s.typeId.startsWith("minecraft:") ? (FOOD[s.typeId.slice(10)] ?? 0) : (s.getComponent("minecraft:food")?.nutrition ?? 0));
const all = (e) => e.getComponent("minecraft:inventory").container;

/** Some slots of a container, used like a container of their own. */
class Part {
  constructor(c, from, size) {
    Object.assign(this, { c, from, size });
  }
  getItem(i) {
    return this.c.getItem(this.from + i);
  }
  setItem(i, s) {
    this.c.setItem(this.from + i, s);
  }
  get emptySlotsCount() {
    let n = 0;
    for (let i = 0; i < this.size; i++) if (!this.getItem(i)) n++;
    return n;
  }
  /** What does not fit comes back, as with a real one. */
  addItem(what) {
    let left = what.amount;
    const put = (i, n, has) => {
      const s = what.clone();
      s.amount = has + n;
      this.setItem(i, s);
      left -= n;
    };
    for (let i = 0; i < this.size && left > 0; i++) {
      const s = this.getItem(i);
      if (s?.isStackableWith(what) && s.amount < s.maxAmount) put(i, Math.min(left, s.maxAmount - s.amount), s.amount);
    }
    for (let i = 0; i < this.size && left > 0; i++) if (!this.getItem(i)) put(i, Math.min(left, what.maxAmount), 0);
    if (left <= 0) return undefined;
    const over = what.clone();
    over.amount = left;
    return over;
  }
}

export const bagOf = (e) => new Part(all(e), all(e).size - BAG, BAG);
export const pocketOf = (e) => new Part(all(e), 0, all(e).size - BAG);

/** Pay that lies among its work goes up to the rest, and what is no pay down to where it can work with it. */
export function tidy(e, busy, eats) {
  const bag = bagOf(e), pocket = pocketOf(e);
  if (eats) {
    // What a survivor hunts, or carries to the animals, is not its own dinner.
    for (const [i, s] of slots(pocket)) if (!foodIn(s)) pocket.setItem(i, bag.addItem(s));
    return;
  }
  if (!busy) move(pocket, bag, (id) => !isPay(id));
  move(bag, pocket, isPay);
}
export const inside = (thing) => (thing?.isValid ? thing.getComponent("minecraft:inventory")?.container : undefined);
const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);

export function volume({ x, y, z }, r, tall) {
  return new BlockVolume({ x: x - r, y: Math.max(-64, y - tall), z: z - r }, { x: x + r, y: Math.min(319, y + tall), z: z + r });
}

export function blocks(dim, home, r, tall, types) {
  try {
    return [...dim.getBlocks(volume(home, r, tall), { includeTypes: types }, true).getBlockLocationIterator()];
  } catch (e) {
    return []; // not loaded
  }
}

export const isChest = (id) => CHESTS.includes(id);
const blockAt = (dim, at) => {
  try {
    return dim.getBlock(at);
  } catch (e) {
    return undefined;
  }
};
export const loadedAt = (dim, at) => !!blockAt(dim, at);
/** What holds things at this place: a chest, or a piece of furniture. */
export function thingAt(dim, at) {
  const b = blockAt(dim, at);
  if (!b) return undefined;
  if (isChest(b.typeId)) return b;
  return dim.getEntities({ families: ["lf_store"], location: { x: at.x + 0.5, y: at.y, z: at.z + 0.5 }, maxDistance: 1 }).find((e) => FURNITURE.test(e.typeId));
}

/** Puts a chest down next to this place, where there is room for it and nobody walks through a door. */
export function putDown(dim, home) {
  const free = (b) => !!b && (b.isAir || W.isPlant(b.typeId) || W.isSnow(b.typeId));
  for (let r = 1; r < 5; r++) for (const dy of [0, 1, -1]) for (let x = -r; x <= r; x++) for (let z = -r; z <= r; z++) {
    if (Math.max(Math.abs(x), Math.abs(z)) !== r) continue;
    const at = { x: Math.floor(home.x) + x, y: Math.floor(home.y) + dy, z: Math.floor(home.z) + z }, b = blockAt(dim, at), under = blockAt(dim, { ...at, y: at.y - 1 });
    if (!free(b) || !free(b.above()) || !under || free(under) || under.isLiquid || /farmland|path|fence|wall|door|bed|leaves|chest|cactus|slab|stairs/.test(under.typeId)) continue;
    if ([[1, 0], [-1, 0], [0, 1], [0, -1]].some(([dx, dz]) => /door|gate|chest/.test(blockAt(dim, { x: at.x + dx, y: at.y, z: at.z + dz })?.typeId ?? ""))) continue;
    b.setPermutation(BlockPermutation.resolve("minecraft:chest", { "minecraft:cardinal_direction": Math.abs(x) > Math.abs(z) ? (x > 0 ? "west" : "east") : z > 0 ? "north" : "south" }));
    dim.playSound("dig.wood", at);
    return at;
  }
  return undefined;
}

/** Those it may use, the one it was given first, then the nearest: { at, get } where get() is what is in it, as long as it is there. */
export function chestsOf({ dim, home, skipped, own }) {
  const all = [];
  const better = (at, thing) => {
    const d = far(at, home);
    if (d <= NEAR + 1 && !skipped(at)) all.push({ d, at, get: () => inside(thing) });
  };
  for (const at of blocks(dim, home, NEAR, NEAR, CHESTS)) better(at, dim.getBlock(at));
  for (const e of dim.getEntities({ families: ["lf_store"], location: home, maxDistance: NEAR + 1 })) {
    const { x, y, z } = e.location;
    if (FURNITURE.test(e.typeId)) better({ x: Math.floor(x), y: Math.floor(y + 0.01), z: Math.floor(z) }, e);
  }
  if (own && !skipped(own)) {
    const thing = thingAt(dim, own);
    if (inside(thing)) all.push({ d: -1, at: own, get: () => inside(thing) });
  }
  return all.filter((c) => c.get()).sort((a, b) => a.d - b.d);
}

export function* slots(c) {
  for (let i = 0; c && i < c.size; i++) {
    const s = c.getItem(i);
    if (s) yield [i, s];
  }
}

export function count(c, is) {
  let n = 0;
  for (const [, s] of slots(c)) if (is(s.typeId)) n += s.amount;
  return n;
}

/** Moves up to n of what fits the description. */
export function move(from, to, is, n = Infinity) {
  for (const [i, s] of slots(from)) {
    if (n <= 0) return;
    if (!is(s.typeId)) continue;
    const some = Math.min(n, s.amount), part = s.clone();
    part.amount = some;
    const over = to.addItem(part), gone = some - (over?.amount ?? 0);
    if (gone >= s.amount) from.setItem(i, undefined);
    else if (gone > 0) {
      s.amount -= gone;
      from.setItem(i, s);
    }
    n -= gone;
    if (over) return;
  }
}

export function lid(dim, at) {
  dim.playSound("block.barrel.close", { x: at.x + 0.5, y: at.y + 0.5, z: at.z + 0.5 }, { volume: 0.3, pitch: 1.2 });
}

/** The way to the chest, to put away everything. */
export function store({ dim, bag, chests }) {
  // Where its own is full, the next one nearby will do.
  const chest = chests.map((c) => [c, c.get()]).find(([, c]) => c && [...slots(bag)].some(([, mine]) => c.emptySlotsCount > 0 || [...slots(c)].some(([, there]) => there.isStackableWith(mine) && there.amount < there.maxAmount)))?.[0];
  if (!chest) return "full";
  return { at: chest.at, act() {
    const into = chest.get();
    if (!into) return;
    move(bag, into, () => true);
    lid(dim, chest.at);
  } };
}

/** Lets fall what it carries. */
export function empty(e) {
  const c = all(e);
  for (const [i, s] of slots(c)) {
    c.setItem(i, undefined);
    e.dimension.spawnItem(s, e.location);
  }
}
