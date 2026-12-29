import { system, ItemStack, EquipmentSlot, BlockVolume } from "@minecraft/server";
import * as W from "./world.js";
import { config } from "./config.js";

/** Cut through the foot of a tree and all of it comes down. Its wood lands where it stood. Sneak to take a single block. */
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

function hangs(dim, p) {
  try {
    return dim.containsBlock(new BlockVolume(at(p, -4, -4, -4), at(p, 4, 4, 4)), { includeTypes: logTypes }, true);
  } catch (e) {
    return true;
  }
}
const logTypes = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"].map((k) => `minecraft:${k}_log`);

function* fall(dim, leaves) {
  let n = 0;
  for (const p of leaves) {
    const b = (() => { try { return dim.getBlock(p); } catch (e) { return undefined; } })();
    if (!b || !/leaves/.test(b.typeId) || b.permutation.getState("persistent_bit") || hangs(dim, p)) continue;
    try {
      dim.runCommand(`setblock ${p.x} ${p.y} ${p.z} air destroy`);
    } catch (e) {
      /* the chunk is gone */
    }
    if (++n % 6 === 0) yield;
  }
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
  dim.setBlockType(foot, "minecraft:air");
  fell(player, dim, foot, log, [foot, ...logs]);
  return true;
}

export function cut(player, block, was) {
  const log = was.type.id;
  if (!config.treesFall || player.isSneaking || !LOG.test(log)) return;
  const dim = block.dimension, foot = { x: block.x, y: block.y, z: block.z }, logs = tree(dim, foot, log);
  if (!logs.length) return;
  if (fell(player, dim, foot, log, logs)) wear(player, logs.length);
}

/** Takes these logs away and leaves their wood at the foot. Whether anybody has to pay for it. */
function fell(player, dim, foot, log, logs) {
  const leaves = crown(dim, logs), creative = player.getGameMode() === "Creative";
  for (const p of logs) dim.setBlockType(p, "minecraft:air");
  const mid = { x: foot.x + 0.5, y: foot.y + 0.5, z: foot.z + 0.5 };
  if (!creative) {
    for (let n = logs.length; n > 0; n -= 64) dim.spawnItem(new ItemStack(log, Math.min(64, n)), mid);
  }
  dim.playSound("mob.zombie.woodbreak", mid, { volume: 0.7, pitch: 0.6 });
  system.runTimeout(() => system.runJob(fall(dim, leaves)), 30);
  return !creative;
}
