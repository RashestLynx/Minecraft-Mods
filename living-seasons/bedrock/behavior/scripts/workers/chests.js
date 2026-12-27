import { BlockVolume } from "@minecraft/server";

/** The chest a worker uses, and what it carries. */
const NEAR = 10, CHESTS = ["minecraft:chest", "minecraft:trapped_chest", "minecraft:barrel"];
/** Helpers of the furniture with room inside that are no machines and no trash cans. */
const FURNITURE = /^lf:(fridge|freezer|large_freezer|nightstand|desk|dresser|bookcase|kitchen_counter|wall_cabinet)_store/;

export const bagOf = (e) => e.getComponent("minecraft:inventory").container;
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

/** The nearest one: { at, get } where get() is what is in it, as long as it is there. */
export function chestOf({ dim, home, skipped }) {
  let best;
  const better = (at, thing) => {
    const d = far(at, home);
    if (d <= NEAR + 1 && !skipped(at) && (!best || d < best.d)) best = { d, at, get: () => inside(thing) };
  };
  for (const at of blocks(dim, home, NEAR, NEAR, CHESTS)) better(at, dim.getBlock(at));
  for (const e of dim.getEntities({ families: ["lf_store"], location: home, maxDistance: NEAR + 1 })) {
    const { x, y, z } = e.location;
    if (FURNITURE.test(e.typeId)) better({ x: Math.floor(x), y: Math.floor(y + 0.01), z: Math.floor(z) }, e);
  }
  return best?.get() ? best : undefined;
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
export function store({ dim, bag, chest }) {
  const c = chest.get();
  const room = [...slots(bag)].some(([, mine]) => c.emptySlotsCount > 0 || [...slots(c)].some(([, there]) => there.isStackableWith(mine) && there.amount < there.maxAmount));
  if (!room) return "full";
  return { at: chest.at, act() {
    const into = chest.get();
    if (!into) return;
    move(bag, into, () => true);
    lid(dim, chest.at);
  } };
}

/** Lets fall what it carries. */
export function empty(e) {
  const c = bagOf(e);
  for (const [i, s] of slots(c)) {
    c.setItem(i, undefined);
    e.dimension.spawnItem(s, e.location);
  }
}
