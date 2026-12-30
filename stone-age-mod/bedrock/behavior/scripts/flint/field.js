import { world, system, BlockVolume, BlockPermutation } from "@minecraft/server";
import { config } from "../config.js";
import { now } from "../clock.js";
import * as W from "../world.js";
import { F, say, tell, free, held, use, give, wear, stack, drop, pick } from "./store.js";

/** What grows: field crops, berry bushes and fruit trees, and the soil under them, which every harvest wears out. */
const AGE = "flintfall:age", FRUIT = "flintfall:fruiting", LAND = "minecraft:farmland";
const VANILLA = { "minecraft:wheat": 7, "minecraft:carrots": 7, "minecraft:potatoes": 7, "minecraft:beetroot": 7 };
const OURS = /^flintfall:(\w+_crop|flax)$/;
export const isCrop = (id) => OURS.test(id) || id in VANILLA;
export const ripe = (perm) => (OURS.test(perm.type.id) ? perm.getState(AGE) === 7 : perm.type.id in VANILLA && perm.getState("growth") === 7);
const outdoors = (dim) => dim.id === "minecraft:overworld";
/** Whether it is too cold here for anything to grow. */
const cold = (b) => config.noWinterFarming && outdoors(b.dimension) && now.clock.freezing(b.y) && (W.climate(b.x, b.y, b.z) & 3) > 0;
const light = (b) => {
  try {
    return b.above()?.getLightLevel?.() ?? b.dimension.getLightLevel({ x: b.x, y: b.y, z: b.z });
  } catch (e) {
    return 15;
  }
};
const winter = (b) => outdoors(b.dimension) && now.clock.season() === "Winter";

// ---------------------------------------------------------------- soil

/** Nitrogen, phosphorus, potassium and the natural level, in tenths of a percent, and the quarter day they were last looked at. */
const PRE = "ffs:", plots = new Map(), dirty = new Set();
const chunk = (b) => `${PRE}${b.dimension.id.replace("minecraft:", "")}|${b.x >> 4}|${b.z >> 4}`;
const spot = (b) => `${b.x & 15},${b.y},${b.z & 15}`;
function book(b) {
  const k = chunk(b);
  if (!plots.has(k)) {
    let o = {};
    try { o = JSON.parse(world.getDynamicProperty(k) ?? "{}"); } catch (e) {}
    plots.set(k, o);
  }
  return [k, plots.get(k)];
}
const quarter = () => Math.floor(world.getAbsoluteTime() / 6000);
function natural(b) {
  let id = "";
  try { id = b.dimension.getBiome(b.location).id; } catch (e) {}
  return /desert|mesa|badlands|savanna/.test(id) ? 250 : /forest|jungle|swamp|taiga|birch|grove/.test(id) ? 650 : 500;
}
/** What is in it now, once it has rested: quickly when nothing stands on it, slowly under a crop. */
export function soil(b) {
  const [k, o] = book(b), t = quarter();
  let v = o[spot(b)];
  if (!v) {
    const n = natural(b);
    v = [n, n, n, n, t];
  }
  const gain = (t - v[4]) * (b.above()?.isAir ? 15 : 5);
  if (gain > 0) {
    for (let i = 0; i < 3; i++) if (v[i] < v[3]) v[i] = Math.min(v[3], v[i] + gain);
    v[4] = t;
    if (o[spot(b)]) dirty.add(k);
  }
  return v;
}
export function feed(b, n, p, k, level) {
  if (!config.soil) return;
  const [key, o] = book(b), v = soil(b);
  if (level) v[3] = level;
  [n, p, k].forEach((a, i) => (v[i] = Math.max(0, Math.min(1000, v[i] + a))));
  o[spot(b)] = v;
  dirty.add(key);
}
export function save() {
  for (const k of dirty) world.setDynamicProperty(k, JSON.stringify(plots.get(k)));
  dirty.clear();
  if (plots.size > 200) plots.clear();
}
/** Which of the three a crop eats. */
export const eats = (id) => (/onion|parsnip|peanut|pumpkin|melon|potato|beetroot|tomato|pepper|eggplant/.test(id) ? 1 : /carrot|flax|soybean|fennel/.test(id) ? 2 : 0);
const takes = (b, id, much) => feed(b, ...[0, 1, 2].map((i) => (i === eats(id) ? -much : 0)));
export const report = (b, p) => say(p, "soil", ...soil(b).slice(0, 3).map((n) => Math.floor(n / 10)));

const FEEDS = { "minecraft:bone_meal": [20, 300, 0], "flintfall:potash": [0, 0, 600], "flintfall:compost": [400, 80, 80], "flintfall:rich_soil_mix": [300, 300, 300, 800] };
/** The farmland meant by a click on it or on what grows there. */
const under = (b) => {
  const low = isCrop(b.typeId) ? b.below() : b;
  return low?.typeId === LAND ? low : undefined;
};

// ---------------------------------------------------------------- crops

/** As fast as wheat: wet ground helps, and so does ground without the same crop next to it. */
function speed(b) {
  let f = 1;
  const low = b.below();
  for (let x = -1; x <= 1; x++)
    for (let z = -1; z <= 1; z++) {
      const g = low?.offset({ x, y: 0, z });
      if (g?.typeId !== LAND) continue;
      const wet = g.permutation.getState("moisturized_amount") > 0 ? 3 : 1;
      f += x || z ? wet / 4 : wet;
    }
  return f;
}
export function grow(b, sure = false) {
  const age = b.permutation.getState(AGE), low = b.below();
  if (age === undefined || age >= 7 || low?.typeId !== LAND) return false;
  if (!sure && (light(b) < 9 || cold(b) || Math.random() >= 1 / (Math.floor(25 / speed(b)) + 1))) return false;
  const v = soil(low)[eats(b.typeId)];
  if (config.soil && v < 350 && Math.random() * 350 >= v) return false;
  b.setPermutation(b.permutation.withState(AGE, age + 1));
  takes(low, b.typeId, 45);
  return true;
}
/** The game grows its own crops by itself. On tired ground they are held back. */
const seen = new Map();
export function tick() {
  if (!config.soil || system.currentTick % 40 !== 23) return;
  for (const [k, o] of plots) {
    const [dim, cx, cz] = k.slice(PRE.length).split("|"), d = world.getDimension(dim);
    for (const at in o) {
      if (Math.min(o[at][0], o[at][1], o[at][2]) >= 350) continue;
      const [x, y, z] = at.split(",").map(Number), pos = { x: cx * 16 + x, y: y + 1, z: cz * 16 + z };
      let b;
      try { b = d.getBlock(pos); } catch (e) {}
      if (!b || !(b.typeId in VANILLA)) continue;
      const key = `${k}|${at}|${b.typeId}`, was = seen.get(key), now = b.permutation.getState("growth"), v = soil(b.below())[eats(b.typeId)];
      if (was !== undefined && now === was + 1 && v < 350 && Math.random() * 350 >= v) b.setPermutation(b.permutation.withState("growth", was));
      else seen.set(key, now);
    }
  }
  if (seen.size > 2000) seen.clear();
}
function bush(b) {
  const age = b.permutation.getState(AGE);
  if (age < 3 && Math.random() < 0.2 && light(b) >= 9 && !winter(b)) b.setPermutation(b.permutation.withState(AGE, age + 1));
}

// ---------------------------------------------------------------- fruit trees

const LOGS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"].map((w) => `minecraft:${w}_log`);
/** Bare in winter, in blossom in spring, bearing from summer into fall. Only some leaves set fruit. */
export function turn(b, sets) {
  const f = b.permutation.getState(FRUIT), s = outdoors(b.dimension) ? now.clock.season() : "Summer";
  const to = s === "Spring" ? (f === 2 ? 0 : sets ? 1 : f) : s === "Winter" ? 0 : f === 1 ? 2 : f;
  if (to !== f) b.setPermutation(b.permutation.withState(FRUIT, to));
}
function leaf(b) {
  // It may have fallen a moment ago.
  if (b.permutation.getState(FRUIT) === undefined) return;
  if (Math.random() < 1 / 3) turn(b, Math.random() < 1 / 3);
  if (b.permutation.getState("flintfall:persistent") || Math.random() < 0.5) return;
  const { x, y, z, dimension } = b;
  try {
    if (dimension.containsBlock(new BlockVolume({ x: x - 4, y: y - 4, z: z - 4 }, { x: x + 4, y: y + 4, z: z + 4 }), { includeTypes: LOGS }, false)) return;
  } catch (e) {
    return;
  }
  dimension.runCommand(`setblock ${x} ${y} ${z} air destroy`);
}
/** A young tree. What is in the way keeps it small. */
export function sprout(b, sure = false) {
  if (!sure && (light(b) < 9 || winter(b) || Math.random() >= 1 / 14)) return false;
  const { x, y, z, dimension } = b, was = b.permutation;
  b.setType("minecraft:air");
  let ok = false;
  try { ok = dimension.placeFeature(was.type.id.replace("_sapling", "_tree"), { x, y, z }); } catch (e) {}
  if (!ok) dimension.getBlock({ x, y, z })?.setPermutation(was);
  return ok;
}
export const does = {
  crop: { onRandomTick: ({ block }) => grow(block) },
  berry: { onRandomTick: ({ block }) => bush(block), onPlayerInteract: ({ block, player }) => player && block.permutation.getState(AGE) === 3 && berries(player, block) },
  leaves: { onRandomTick: ({ block }) => leaf(block), onPlayerInteract: ({ block, player }) => player && block.permutation.getState(FRUIT) === 2 && fruit(player, block) },
  sapling: { onRandomTick: ({ block }) => sprout(block) },
};

// ---------------------------------------------------------------- clicks

const STEP = { Up: [0, 1, 0], Down: [0, -1, 0], North: [0, 0, -1], South: [0, 0, 1], East: [1, 0, 0], West: [-1, 0, 0] };
const DOUBLE = "flintfall:double", HALF = "minecraft:vertical_half";
/** The half block that another one of its kind would make whole. */
function half(block, face, id) {
  if (!/^flintfall:\w+_slab$/.test(id ?? "")) return undefined;
  const open = (b) => b?.typeId === id && !b.permutation.getState(DOUBLE);
  if (open(block) && face === (block.permutation.getState(HALF) === "top" ? "Down" : "Up")) return block;
  const [x, y, z] = STEP[face], next = block.offset({ x, y, z });
  return open(next) ? next : undefined;
}
const later = (p, id, block, run) => {
  const dim = block.dimension, pos = block.location;
  system.run(() => {
    const b = p.isValid && dim.getBlock(pos), h = p.isValid && held(p);
    if (b && h?.typeId === id) run(b, h);
  });
  return true;
};

/** Before the game does anything with a click. Whether it was for something here. */
export function used({ player, block, blockFace, itemStack, isFirstEvent }) {
  const id = itemStack?.typeId, on = block.typeId, first = isFirstEvent !== false;
  if (/^flintfall:loose_/.test(on) && !player.isSneaking) {
    if (first) gather(player, block);
    return true;
  }
  if (/_bush$/.test(on) && on.startsWith("flintfall:") && block.permutation.getState(AGE) === 3) {
    if (first) berries(player, block);
    return true;
  }
  if (block.permutation.getState(FRUIT) === 2) {
    if (first) fruit(player, block);
    return true;
  }
  const slab = id && half(block, blockFace, id);
  if (slab) return first ? later(player, id, slab, (b) => {
    b.setPermutation(b.permutation.withState(DOUBLE, true));
    use(player);
    b.dimension.playSound("dig.stone", b.center(), { volume: 0.8 });
  }) : true;
  if (/_sapling$/.test(on) && on.startsWith("flintfall:") && id === "minecraft:bone_meal") return first ? later(player, id, block, (b) => {
    use(player);
    puff(b);
    if (Math.random() < 0.45) sprout(b, true);
  }) : true;
  const low = under(block);
  if (!low) return false;
  if (FEEDS[id]) return first ? later(player, id, low, (b) => {
    feed(b, ...FEEDS[id]);
    use(player);
    puff(b.above() ?? b);
    report(b, player);
  }) : true;
  if (id === "flintfall:watering_can") return first ? later(player, id, low, (b, h) => water(player, b, h)) : true;
  // An empty hand feels the soil.
  if (!id && player.isSneaking) {
    if (first) report(low, player);
    return true;
  }
  return false;
}
const puff = (b) => {
  try { b.dimension.spawnParticle("minecraft:crop_growth_emitter", b.center()); } catch (e) {}
  b.dimension.playSound("item.bone_meal.use", b.center());
};
function gather(player, block) {
  const dim = block.dimension, pos = block.location;
  system.run(() => {
    const b = dim.getBlock(pos), what = { loose_stone: "loose_stone", loose_flint: "minecraft:flint", loose_stick: "minecraft:stick", loose_copper: "copper_nugget", loose_tin: "tin_nugget" }[b?.typeId.slice(10)];
    if (!what) return;
    b.setType("minecraft:air");
    give(player, stack(what));
    dim.playSound("random.pop", pos, { volume: 0.4, pitch: 1.4 });
  });
}
function berries(player, block) {
  const dim = block.dimension, pos = block.location;
  system.run(() => {
    const b = dim.getBlock(pos);
    if (b?.permutation.getState(AGE) !== 3) return;
    drop(dim, b.center(), stack(b.typeId.slice(10).replace("_bush", ""), 2 + Math.floor(Math.random() * 3)));
    b.setPermutation(b.permutation.withState(AGE, 1));
    dim.playSound("block.sweet_berry_bush.pick", b.center());
  });
}
function fruit(player, block) {
  const dim = block.dimension, pos = block.location;
  system.run(() => {
    const b = dim.getBlock(pos);
    if (b?.permutation.getState(FRUIT) !== 2) return;
    give(player, stack(b.typeId.slice(10).replace("_leaves", ""), 1 + Math.floor(Math.random() * 2)));
    b.setPermutation(b.permutation.withState(FRUIT, 0));
    dim.playSound("block.cave_vines.pick_berries", b.center());
  });
}
/** Wets three by three fields, and now and then something grows of it. */
export function water(player, land, h) {
  const d = h.getComponent("minecraft:durability");
  if (d.damage >= d.maxDurability - 1) return say(player, "can_empty");
  for (let x = -1; x <= 1; x++)
    for (let z = -1; z <= 1; z++) {
      const b = land.offset({ x, y: 0, z });
      if (b?.typeId !== LAND) continue;
      b.setPermutation(b.permutation.withState("moisturized_amount", 7));
      const up = b.above();
      if (up && isCrop(up.typeId) && Math.random() < 1 / 3) OURS.test(up.typeId) ? grow(up) : !cold(up) && Math.random() < 0.2 && up.permutation.getState("growth") < 7 && up.setPermutation(up.permutation.withState("growth", up.permutation.getState("growth") + 1));
      try { b.dimension.spawnParticle("minecraft:water_splash_particle_manual", { x: b.x + 0.5, y: b.y + 1.1, z: b.z + 0.5 }); } catch (e) {}
    }
  if (!free(player)) {
    d.damage++;
    player.getComponent("minecraft:inventory").container.setItem(player.selectedSlotIndex, h);
  }
  land.dimension.playSound("random.splash", land.center(), { volume: 0.4, pitch: 1.4 });
}

/** Leaves that somebody put there stay. */
export function placed(block) {
  if (/^flintfall:\w+_leaves$/.test(block.typeId)) block.setPermutation(block.permutation.withState("flintfall:persistent", true));
}

// ---------------------------------------------------------------- cutting

const GRASS = /^minecraft:(short_grass|tall_grass|fern|large_fern)$/;
const cuts = (perm) => GRASS.test(perm.type.id) || ripe(perm);
let mowing = false;
export function broken(player, block, was, tool) {
  const id = was.type.id, t = tool?.typeId ?? "", at = block.center(), dim = block.dimension;
  if (!free(player) && /_knife$/.test(t)) {
    if (id === "minecraft:reeds" || id === "minecraft:sugar_cane") drop(dim, at, stack("dry_grass", 2));
    else if (GRASS.test(id) && Math.random() < 1 / 8) drop(dim, at, stack("flax_seeds"));
  }
  // A harvest of the game's own crops wears the soil out as well.
  if (id in VANILLA && ripe(was) && block.below()?.typeId === LAND) takes(block.below(), id, 300);
  if (mowing || !/_scythe$/.test(t) || !cuts(was)) return;
  mowing = true;
  for (let x = -1; x <= 1; x++)
    for (let z = -1; z <= 1; z++) {
      const b = (x || z) && block.offset({ x, y: 0, z });
      if (!b || !cuts(b.permutation)) continue;
      if (b.typeId in VANILLA) takes(b.below(), b.typeId, 300);
      free(player) ? b.setType("minecraft:air") : dim.runCommand(`setblock ${b.x} ${b.y} ${b.z} air destroy`);
    }
  mowing = false;
  wear(player);
}
