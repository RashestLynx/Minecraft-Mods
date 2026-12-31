import { system, ItemStack, EquipmentSlot, BlockVolume, EntityDamageCause } from "@minecraft/server";
import * as W from "./world.js";
import { config } from "./config.js";

/**
 * Cut through the foot of a tree and all of it tips over, away from whoever did it, onto whoever stands there.
 * Then it breaks up into its blocks, and every log lies where it landed. Sneak to take a single block.
 */
const LOG = /^minecraft:(?!stripped_)\w+_log$|^minecraft:(crimson|warped)_stem$/;
const MOST_LOGS = 300, MOST_LEAVES = 900, WIDE = 9;
/** What may touch a tree that nobody built with. */
const WILD = new Set(("air dirt grass_block podzol mycelium coarse_dirt dirt_with_roots mud muddy_mangrove_roots mangrove_roots moss_block pale_moss_block moss_carpet pale_moss_carpet pale_hanging_moss sand red_sand gravel clay farmland " +
  "stone granite diorite andesite deepslate tuff sandstone red_sandstone water flowing_water snow snow_layer powder_snow ice packed_ice vine glow_lichen bee_nest cocoa creaking_heart resin_clump mangrove_propagule brown_mushroom red_mushroom reeds bamboo " +
  "sweet_berry_bush pumpkin melon_block nether_wart_block warped_wart_block shroomlight crimson_nylium warped_nylium netherrack weeping_vines twisting_vines crimson_roots warped_roots crimson_fungus warped_fungus nether_sprouts waterlily fire").split(" ").map((x) => "minecraft:" + x));
const OURS = new Set([W.DRY, W.BURNED, W.FROZEN, W.SNOW, W.PILE, W.FLOOD, W.FIRE, W.THIN, W.LEAF, W.GLACIER, W.SAND]);
const wild = (t) => WILD.has(t) || OURS.has(t) || LOG.test(t) || W.isLeaf(t) || W.isLight(t) || W.isPlant(t) || W.isLoose(t) || /_leaves$|_leaves_flowered$|sapling$/.test(t);
const SIX = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]];
const key = (p) => `${p.x},${p.y},${p.z}`;
const at = (p, x, y, z) => ({ x: p.x + x, y: p.y + y, z: p.z + z });

function type(dim, p) {
  try {
    return dim.getBlock(p)?.typeId;
  } catch (e) {
    return undefined;
  }
}

/** Every log above a cut, or none if it is not cut through yet or is part of a building. */
export function tree(dim, cut, log) {
  const logs = [], next = [cut], seen = new Set([key(cut)]);
  if (type(dim, at(cut, 0, -1, 0)) === log) return logs;
  while (next.length) {
    const p = next.shift();
    // Never down again: that would be the trunk of a neighbour.
    for (let y = 0; y < 2; y++) for (let x = -1; x < 2; x++) for (let z = -1; z < 2; z++) {
      const q = at(p, x, y, z);
      if (seen.has(key(q)) || Math.abs(q.x - cut.x) > WIDE || Math.abs(q.z - cut.z) > WIDE || type(dim, q) !== log) continue;
      seen.add(key(q));
      // Something still holds it up, like the other three trunks of a big one. A wall of logs ends here, too.
      if (q.y === cut.y || logs.length >= MOST_LOGS) return [];
      for (const [a, b, c] of SIX) {
        const t = type(dim, at(q, a, b, c));
        if (t && !wild(t)) return [];
      }
      logs.push(q);
      next.push(q);
    }
  }
  return logs.length < 2 ? [] : logs;
}

/** The leaves that hang on these logs, from the inside out. */
function crown(dim, logs) {
  const out = [], seen = new Set(logs.map(key));
  let edge = logs;
  for (let step = 0; step < 6; step++) {
    const further = [];
    for (const p of edge) for (const [x, y, z] of SIX) {
      const q = at(p, x, y, z);
      if (out.length >= MOST_LEAVES || seen.has(key(q))) continue;
      seen.add(key(q));
      if (!/leaves/.test(type(dim, q) ?? "")) continue;
      out.push(q);
      further.push(q);
    }
    edge = further;
  }
  return out;
}

const KINDS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"];
const logTypes = KINDS.map((k) => `minecraft:${k}_log`);
/** How many logs and layers of leaves its model has. */
const MODEL = 24;
/** What the trunk does to somebody for every block a tick it is going, and at most. */
const HARD = 42, WORST = 30, LIES = 5;

/** Those of the leaves that no other tree holds. Leaves somebody put there stay, too. */
function own(dim, logs, leaves) {
  if (!leaves.length) return [];
  const mine = new Set(logs.map(key)), least = (k) => Math.min(...leaves.map((p) => p[k])) - 4, most = (k) => Math.max(...leaves.map((p) => p[k])) + 4;
  const box = new BlockVolume({ x: least("x"), y: Math.max(dim.heightRange.min, least("y")), z: least("z") }, { x: most("x"), y: Math.min(dim.heightRange.max - 1, most("y")), z: most("z") });
  let others = [];
  try {
    others = [...dim.getBlocks(box, { includeTypes: logTypes }, true).getBlockLocationIterator()].filter((p) => !mine.has(key(p)));
  } catch (e) {
    /* none of it is loaded */
  }
  const out = [];
  for (const p of leaves) {
    const s = (() => { try { return dim.getBlock(p)?.permutation; } catch (e) { return undefined; } })();
    if (!s || s.getState("persistent_bit") || others.some((o) => Math.abs(o.x - p.x) + Math.abs(o.y - p.y) + Math.abs(o.z - p.z) <= 4)) continue;
    out.push({ ...p, is: s });
  }
  return out;
}

/** Where a block of the tree is once it leans that far, around the edge of its stump. */
function leaning(way, p, lean) {
  const { foot, dx, dz } = way, along = (p.x - foot.x) * dx + (p.z - foot.z) * dz - 0.5, up = p.y + 0.5 - foot.y;
  const far = along * Math.cos(lean) + up * Math.sin(lean) - along;
  return { x: p.x + 0.5 + dx * far, y: foot.y + up * Math.cos(lean) - along * Math.sin(lean), z: p.z + 0.5 + dz * far };
}

/** How far it leans at every tick: slowly at first, then faster and faster. The model does the same. */
function swinging(high, stop) {
  const pull = 0.06 / Math.min(20, Math.max(5, high)), all = [];
  for (let lean = 0.04, speed = 0.01; lean < stop && all.length < 400; lean += speed) {
    all.push(lean);
    speed += pull * Math.sin(lean);
  }
  all.push(stop);
  return all;
}

/** How far it leans when the trunk comes to rest: flat on the ground, or against a hill, a house or another tree. */
function lies(dim, way, logs) {
  // Branches break, the trunk does not.
  const trunk = logs.filter((p) => Math.abs(p.x - way.foot.x) <= 1 && Math.abs(p.z - way.foot.z) <= 1), soft = new Map();
  let lean = 0.12;
  for (; lean < 2; lean += 0.03) for (const p of trunk) {
    const a = leaning(way, p, lean + 0.03), q = { x: Math.floor(a.x), y: Math.floor(a.y - 0.4), z: Math.floor(a.z) }, k = key(q);
    if (!soft.has(k)) {
      const t = type(dim, q);
      soft.set(k, !t || t === "minecraft:air" || /water|leaves|sapling|vine/.test(t) || W.isLeaf(t) || W.isPlant(t) || W.isLoose(t) || W.isLight(t));
    }
    if (!soft.get(k)) return lean;
  }
  return lean;
}

function crush(dim, way, logs, from, to, hit, player) {
  if (to < 0.25) return;
  const now = logs.map((p) => leaning(way, p, to)), was = logs.map((p) => leaning(way, p, from));
  const mid = now[now.length >> 1], reach = Math.max(...now.map((p) => Math.hypot(p.x - mid.x, p.y - mid.y, p.z - mid.z))) + 3;
  let near = [];
  try {
    near = dim.getEntities({ location: mid, maxDistance: reach, excludeFamilies: ["inanimate"], excludeTypes: ["minecraft:item", "minecraft:xp_orb", "ls:falling_tree"] });
  } catch (e) {
    return;
  }
  for (const e of near) {
    if (hit.has(e.id) || !e.isValid || !e.getComponent("minecraft:health")) continue;
    const f = e.location, h = Math.max(0.6, (e.getHeadLocation().y - f.y) * 1.1), touches = (p) => Math.abs(p.x - f.x) < 0.85 && Math.abs(p.z - f.z) < 0.85 && p.y + 0.5 > f.y && p.y - 0.5 < f.y + h;
    let speed = -1;
    for (let i = 0; i < now.length; i++) {
      const a = now[i], b = was[i];
      if (touches(a) || touches({ x: (a.x + b.x) / 2, y: (a.y + b.y) / 2, z: (a.z + b.z) / 2 })) speed = Math.max(speed, Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z));
    }
    if (speed < 0) continue;
    hit.add(e.id);
    try {
      e.applyDamage(Math.min(WORST, 2 + HARD * speed), { cause: EntityDamageCause.fallingBlock, damagingEntity: player.isValid ? player : undefined });
    } catch (x) {
      /* it left */
    }
  }
}

/** Every block of it breaks where it landed, and drops what it always drops. */
function* breakUp(dim, way, stop, parts, item) {
  let n = 0;
  for (const p of parts) {
    const a = leaning(way, p, stop), q = { x: Math.floor(a.x), y: Math.floor(a.y), z: Math.floor(a.z) };
    try {
      let b = dim.getBlock(q);
      // The lower half of a crown is in the ground by now.
      for (let i = 0; i < 3 && b && !b.isAir && !b.isLiquid; i++) b = b.above();
      if (b?.isAir) {
        b.setPermutation(p.is);
        dim.runCommand(`setblock ${b.x} ${b.y} ${b.z} air destroy`);
      } else if (item && !/leaves/.test(p.is.type.id)) dim.spawnItem(new ItemStack(item), { x: a.x, y: a.y + 1, z: a.z });
    } catch (e) {
      /* the chunk is gone */
    }
    if (++n % 8 === 0) yield;
  }
}

/** One number for four sizes of the leaves at every height. */
function layers(way, leaves) {
  const size = new Array(MODEL).fill(0), out = [0, 0, 0];
  for (const p of leaves) {
    const y = p.y - way.foot.y;
    if (y >= 0 && y < MODEL) size[y] = Math.max(size[y], Math.min(3, 1 + Math.max(Math.abs(p.x - way.foot.x), Math.abs(p.z - way.foot.z))));
  }
  size.forEach((r, y) => (out[y >> 3] += r * 4 ** (y % 8)));
  return out;
}

function show(dim, way, log, logs, leaves, stop) {
  const e = dim.spawnEntity("ls:falling_tree", { x: way.foot.x + 0.5 + way.dx * 0.5, y: way.foot.y, z: way.foot.z + 0.5 + way.dz * 0.5 }, { initialRotation: (Math.atan2(-way.dx, way.dz) * 180) / Math.PI });
  const kind = KINDS.findIndex((k) => log === `minecraft:${k}_log`), leaf = leaves[leaves.length >> 1]?.is;
  e.setProperty("ls:log", kind >= 0 ? kind : log.includes("crimson") ? 9 : 10);
  const vanilla = KINDS.findIndex((k) => leaf?.type.id === `minecraft:${k}_leaves`);
  const ours = leaf?.type.id === W.LEAF, tint = ours ? leaf.getState("ls:tint") : 0;
  // Our own leaves count their kinds in another order, and have a color of their own in fall.
  e.setProperty("ls:leaf", vanilla >= 0 ? vanilla : tint ? 8 + tint : ours ? [0, 5, 2, 7][leaf.getState("ls:kind")] ?? 0 : 0);
  e.setProperty("ls:high", Math.min(MODEL, way.high));
  e.setProperty("ls:wide", logs.filter((p) => p.y === way.foot.y + 2).length > 2);
  e.setProperty("ls:stop", stop);
  layers(way, leaves).forEach((n, i) => e.setProperty(`ls:layers${i}`, n));
  return e;
}

function wear(player, uses) {
  const worn = player.getComponent("minecraft:equippable"), tool = worn?.getEquipment(EquipmentSlot.Mainhand), d = tool?.getComponent("minecraft:durability");
  if (!d) return;
  const safe = tool.getComponent("minecraft:enchantable")?.getEnchantment("unbreaking")?.level ?? 0;
  let hurt = 0;
  for (let i = 0; i < uses; i++) if (Math.random() * (safe + 1) < 1) hurt++;
  if (d.damage + hurt > d.maxDurability) {
    worn.setEquipment(EquipmentSlot.Mainhand, undefined);
    player.dimension.playSound("random.break", player.location);
    return;
  }
  d.damage += hurt;
  worn.setEquipment(EquipmentSlot.Mainhand, tool);
}

/** Something big runs into this trunk. Whether the tree comes down. */
export function push(player, dim, p) {
  const log = type(dim, p);
  if (!config.treesFall || !LOG.test(log ?? "")) return false;
  let foot = p;
  for (let i = 0; i < 4 && type(dim, at(foot, 0, -1, 0)) === log; i++) foot = at(foot, 0, -1, 0);
  const logs = tree(dim, foot, log);
  if (!logs.length) return false;
  try {
    dim.runCommand(`setblock ${foot.x} ${foot.y} ${foot.z} air destroy`);
  } catch (e) {
    dim.setBlockType(foot, "minecraft:air");
  }
  fell(player, dim, foot, log, logs);
  return true;
}

/** Whether this cut brings a whole tree down by itself. */
export const falls = (block, was) => config.treesFall && LOG.test(was.type.id) && tree(block.dimension, { x: block.x, y: block.y, z: block.z }, was.type.id).length > 0;

export function cut(player, block, was) {
  const log = was.type.id;
  if (!config.treesFall || player.isSneaking || !LOG.test(log)) return;
  const dim = block.dimension, foot = { x: block.x, y: block.y, z: block.z }, logs = tree(dim, foot, log);
  if (!logs.length) return;
  if (fell(player, dim, foot, log, logs)) wear(player, logs.length);
}

/** Tips the tree over. Whether anybody has to pay for it. */
function fell(player, dim, foot, log, logs) {
  const creative = player.getGameMode() === "Creative", from = player.location;
  let dx = foot.x + 0.5 - from.x, dz = foot.z + 0.5 - from.z;
  if (Math.hypot(dx, dz) < 0.2) ({ x: dx, z: dz } = player.getViewDirection());
  const far = Math.hypot(dx, dz) || 1, way = { foot, dx: dx / far, dz: far === 1 && !dx && !dz ? 1 : dz / far, high: Math.max(...logs.map((p) => p.y)) - foot.y + 1 };
  const leaves = own(dim, logs, crown(dim, logs)), wood = logs.map((p) => ({ ...p, is: dim.getBlock(p).permutation }));
  for (const p of logs) dim.setBlockType(p, "minecraft:air");
  for (const p of leaves) dim.setBlockType(p, "minecraft:air");
  const stop = lies(dim, way, logs), swing = swinging(way.high, stop), hit = new Set(), tree = show(dim, way, log, logs, leaves, stop);
  const mount = player.getComponent("minecraft:riding")?.entityRidingOn;
  if (mount) hit.add(mount.id);
  dim.playSound("mob.zombie.woodbreak", { x: foot.x + 0.5, y: foot.y + 0.5, z: foot.z + 0.5 }, { volume: 0.7, pitch: 0.6 });
  let age = 0;
  const run = system.runInterval(() => {
    age++;
    if (age < swing.length) crush(dim, way, logs, swing[age - 1], swing[age], hit, player);
    if (age === swing.length - 1) {
      const mid = leaning(way, { x: foot.x, y: foot.y + (way.high >> 1), z: foot.z }, stop);
      dim.playSound("mob.zombie.woodbreak", mid, { volume: 1, pitch: 0.5 });
      dim.playSound("fall.wood", mid, { volume: 2, pitch: 0.5 });
    }
    if (age < swing.length + LIES) return;
    system.clearRun(run);
    if (tree.isValid) tree.remove();
    system.runJob(breakUp(dim, way, stop, creative ? leaves : [...wood, ...leaves], log));
  });
  return !creative;
}
