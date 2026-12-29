import { world, system, BlockVolume } from "@minecraft/server";
import { now, noise } from "../clock.js";
import * as W from "../world.js";
import { players } from "../engine.js";
import { stack, give, use } from "./store.js";

/** Fruit that hangs in every tree, each kind its own: blossom in spring, green in early summer, ripe until winter. Also banana trees, and wild plants that come up near players. */
const F = "flintfall:", AGE = "flintfall:age", WAY = "flintfall:way";
/** Leaves, and what grows under them. */
const TREES = { oak_leaves: "apple", birch_leaves: "pear", dark_oak_leaves: "plum", cherry_leaves: "cherry", azalea_leaves: "peach", azalea_leaves_flowered: "peach", jungle_leaves: "mango", acacia_leaves: "orange",
  mangrove_leaves: "lime", pale_oak_leaves: "fig", spruce_leaves: "pine_nuts", orange_poplar_leaves: "pear", red_poplar_leaves: "pear", yellow_poplar_leaves: "pear" };
const STEM = F + "banana_stem", CROWN = F + "banana_crown", FROND = F + "banana_frond", SHOOT = F + "banana_shoot", BUNCH = F + "hanging_banana";
export const itemOf = (fruit) => (fruit === "apple" ? "minecraft:apple" : F + fruit);

// ---------------------------------------------------------------- the time of year

/** Month of the year here, 0 is March. Where it is always warm it is always the middle of summer. */
const month = (b) => (b.dimension.id === "minecraft:overworld" && (W.climate(b.x, b.y, b.z) & 3) > 0 ? now.clock.month() : 4);

// ---------------------------------------------------------------- fruit in the trees

/** Whether fruit grows at this spot of a tree. It is always the same spots, one in five, so a tree never gets crowded. */
export const spot = (x, z, fruit) => noise(x, 41, z) < (fruit === "pine_nuts" ? 0.12 : 0.2);
const NEAR = 32;
function look(at) {
  for (let i = 0; i < 10; i++) {
    const x = Math.floor(at.x) + W.rnd(NEAR * 2 + 1) - NEAR, z = Math.floor(at.z) + W.rnd(NEAR * 2 + 1) - NEAR;
    if (spot(x, z)) return sprout(x, z);
  }
}
/** What grows under these leaves, unless somebody put them there. */
function bears(b) {
  if (!b) return undefined;
  if (b.typeId === W.LEAF) return TREES[W.KINDS[b.permutation.getState("ls:kind")]?.slice(10)];
  const f = b.typeId.startsWith("minecraft:") && TREES[b.typeId.slice(10)];
  return f && !b.permutation.getState("persistent_bit") ? f : undefined;
}
/** Hangs a fruit under the lowest leaves of this column, if it is the time of year. */
export function sprout(x, z) {
  const c = W.col(x, z);
  if (c.g === W.NONE || !W.isLeaf(c.top)) return false;
  for (let y = c.bare; y < c.g; y++) {
    const b = W.block(x, y, z);
    if (!b) return false;
    if (!W.isLeaf(b.typeId)) continue;
    const f = bears(b), under = b.below();
    if (!f || !under?.isAir || !spot(x, z, f)) return false;
    const m = month(under);
    if (m < 1 || m > 7) return false;
    under.setPermutation(W.perm(F + "hanging_" + f, { [AGE]: m < 3 ? 0 : 1 }));
    return true;
  }
  return false;
}
const hangs = (b) => {
  const up = b.above();
  return !up || (b.typeId === BUNCH ? up.typeId === FROND : W.isLeaf(up.typeId));
};
const smash = ({ dimension, x, y, z }) => dimension.runCommand(`setblock ${x} ${y} ${z} air destroy`);
/** Moves along with the year: blossom until June, then green, ripe a while later. Winter takes the rest. */
export function ages(b, m, soon) {
  const a = b.permutation.getState(AGE);
  if (m > 8) {
    if (b.typeId !== BUNCH) smash(b);
    else if (a > 0) b.setPermutation(b.permutation.withState(AGE, 0));
  } else if (m > 2 && a < 2 && soon) b.setPermutation(b.permutation.withState(AGE, a + 1));
}
function pick(player, b) {
  if (b.permutation.getState(AGE) !== 2) return;
  const f = b.typeId.slice((F + "hanging_").length);
  b.setPermutation(b.permutation.withState(AGE, 0));
  give(player, stack(itemOf(f), (f === "banana" ? 2 : 1) + W.rnd(2)));
  b.dimension.playSound("block.cave_vines.pick_berries", b.center());
}

// ---------------------------------------------------------------- banana trees

const SOIL = /^(minecraft:(grass_block|dirt|coarse_dirt|podzol|mud|rooted_dirt|dirt_with_roots|moss_block|farmland|mycelium)|ls:(dry_grass|frozen_ground))$/;
const SIDES = [[0, -1], [1, 0], [0, 1], [-1, 0]];
const room = (b) => !!b && (b.isAir || b.typeId === SHOOT || W.isPlant(b.typeId) || b.typeId === "minecraft:vine");
/** Puts a whole banana tree here, if there is room for it. */
export function tree(b) {
  const h = 3 + W.rnd(2), at = (x, y, z) => b.offset({ x, y, z });
  if (!SOIL.test(b.below()?.typeId ?? "")) return false;
  for (let y = 0; y <= h; y++) if (!room(at(0, y, 0))) return false;
  if (SIDES.some(([x, z]) => !room(at(x, h, z)))) return false;
  for (let y = 0; y < h; y++) at(0, y, 0).setPermutation(W.perm(STEM));
  at(0, h, 0).setPermutation(W.perm(CROWN));
  SIDES.forEach(([x, z], i) => at(x, h, z).setPermutation(W.perm(FROND, { [WAY]: i })));
  const one = W.rnd(4);
  for (const i of W.rnd(2) ? [one] : [one, (one + 2) % 4]) {
    const q = at(SIDES[i][0], h - 1, SIDES[i][1]);
    if (room(q)) q.setPermutation(W.perm(BUNCH, { [AGE]: 0 }));
  }
  return true;
}
export function grow(b) {
  if (b.permutation.getState(AGE) === 0) b.setPermutation(b.permutation.withState(AGE, 1));
  else tree(b);
}
const light = (b) => {
  try {
    return b.above()?.getLightLevel?.() ?? 15;
  } catch (e) {
    return 15;
  }
};

export function register(blocks) {
  // Bedrock looks at a block three times less often than Java, so here more of the looks count.
  blocks.registerCustomComponent("flintfall:hanging", {
    onRandomTick: ({ block }) => (hangs(block) ? ages(block, month(block), Math.random() < 0.75) : smash(block)),
    onPlayerInteract: ({ block, player }) => player && pick(player, block),
  });
  blocks.registerCustomComponent("flintfall:shoot", {
    onRandomTick: ({ block }) => Math.random() < 0.5 && light(block) >= 9 && month(block) < 9 && grow(block),
    onPlayerInteract: ({ block, player }) => {
      const h = player?.getComponent("minecraft:inventory").container.getItem(player.selectedSlotIndex);
      if (h?.typeId !== "minecraft:bone_meal") return;
      use(player);
      block.dimension.playSound("item.bone_meal.use", block.center());
      try { block.dimension.spawnParticle("minecraft:crop_growth_emitter", block.center()); } catch (e) {}
      if (Math.random() < 0.45) grow(block);
    },
  });
}

// ---------------------------------------------------------------- wild plants

/** What grows wild where, by the name of the biome. The first line that fits counts. */
const HOMES = [[/jungle/, "banana"], [/savanna|badlands|mesa/, "bell_pepper eggplant tomato corn"], [/swamp/, "cranberries blackberries cucumber"], [/cherry|forest|birch/, "raspberries blackberries strawberries gooseberries"],
  [/taiga|grove|snowy|frozen|cold|ice_/, "gooseberries blueberries raspberries"], [/hills|windswept|mountains/, "gooseberries blueberries"], [/plains|meadow/, "strawberries corn tomato lettuce cucumber"]].map(([where, what]) => [where, what.split(" ")]);
/** What may grow wild in this biome, or nothing. */
export const wildIn = (biome) => HOMES.find(([where]) => where.test(biome))?.[1] ?? [];
const plantOf = (n) => (/berries$/.test(n) ? `${F}${n}_bush` : `${F}wild_${n}`), WILD = [...new Set(HOMES.flatMap(([, what]) => what))].filter((n) => n !== "banana").map(plantOf);
/** Chunks around a player that are looked at, and blocks that a plant keeps away from somebody who might see it come up. */
const CHUNKS = 6, UNSEEN = 14;
function wild(at) {
  const cx = (Math.floor(at.x) >> 4) + W.rnd(CHUNKS * 2 + 1) - CHUNKS, cz = (Math.floor(at.z) >> 4) + W.rnd(CHUNKS * 2 + 1) - CHUNKS;
  const x = cx * 16 + Math.floor(noise(cx, 72, cz) * 16), z = cz * 16 + Math.floor(noise(cx, 73, cz) * 16);
  if (players().some((p) => Math.hypot(p.location.x - x, p.location.z - z) < UNSEEN)) return;
  plant(x, z, noise(cx, 71, cz), noise(cx >> 1, 74, cz >> 1));
}
const free = (x, z) => {
  const c = W.col(x, z), b = c.g === W.NONE ? undefined : W.block(x, c.bare, z);
  return b && (b.isAir || b.typeId === "minecraft:short_grass") && SOIL.test(b.below()?.typeId ?? "") ? b : undefined;
};
/** Puts a wild plant here that belongs in this biome. luck: whether this chunk has any. kind: which. */
export function plant(x, z, luck, kind, biome) {
  if (luck > 0.35) return false;
  const b = free(x, z);
  if (!b) return false;
  try { biome ??= b.dimension.getBiome(b.location).id; } catch (e) { return false; }
  const kinds = wildIn(biome), jungle = kinds.includes("banana");
  if (!kinds.length || (!jungle && luck > 0.16) || month(b) > 8 || W.lived(x, b.y, z) || W.anyIn(x - 6, b.y - 2, z - 6, x + 6, b.y + 4, z + 6, [...WILD, STEM, SHOOT])) return false;
  if (jungle) return tree(b);
  const n = plantOf(kinds[Math.floor(kind * kinds.length)]), s = n.endsWith("_bush") ? W.perm(n, { [AGE]: month(b) < 3 ? 1 : 3 }) : W.perm(n);
  b.setPermutation(s);
  for (let i = 0, many = 2 + W.rnd(3); i < 12 && many > 0; i++) {
    const q = free(x + W.rnd(5) - 2, z + W.rnd(5) - 2);
    if (q && Math.abs(q.y - b.y) < 3) q.setPermutation(s), many--;
  }
  return true;
}

export function tick() {
  const t = system.currentTick;
  if (t % 2) return;
  for (const p of players()) {
    if (p.dimension.id !== "minecraft:overworld") continue;
    look(p.location);
    if (t % 20 === 6) wild(p.location);
  }
}
