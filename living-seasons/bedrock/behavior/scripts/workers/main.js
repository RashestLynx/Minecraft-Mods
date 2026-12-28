import { world, system, ItemStack } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { later } from "../later.js";
import * as Farmer from "./farmer.js";
import * as Breeder from "./breeder.js";
import * as Cook from "./cook.js";
import { bagOf, pocketOf, tidy, slots, empty, chestOf } from "./chests.js";

/**
 * Hired villagers. Each works around the place where its egg was used, for as long as it is paid, and keeps everything
 * in the nearest chest. Scripts cannot tell a mob where to walk, so it is made to follow an unseen marker.
 */
const WORKER = "ls:worker", SPOT = "ls:worker_spot", DAY = 24000, PRICE = 16;
export const JOBS = ["farmer", "breeder", "cook"];
const WORK = { farmer: Farmer.find, breeder: Breeder.find, cook: Cook.find };
/** What one of these pays for. */
const WORTH = { "minecraft:gold_ingot": DAY, "minecraft:emerald": 2 * DAY, "minecraft:diamond": 5 * DAY };
/** Which villager sells which egg, by the number of its profession. */
const SELLS = { 1: "farmer", 3: "breeder", 11: "cook" };
/** Ticks between two looks, until it goes over a fence, and until it tries something again that did not work. */
const EACH = 5, STUCK = 160, LATER = 1200;

const TALK = {
  hello: {
    farmer: "I am your farmer. Put gold, emeralds or diamonds into my pockets and a chest nearby, with seeds in it. I harvest, sow and put everything away.",
    breeder: "I am your breeder. Put gold, emeralds or diamonds into my pockets and a chest nearby, with feed for the animals in it.",
    cook: "I am your cook. Put gold, emeralds or diamonds into my pockets, and a stove and a chest nearby, with food and fuel in the chest.",
  },
  idle: "There is nothing to do right now.", working: "I am working.", cooking: "It is on the stove.", no_chest: "I need a chest or a barrel nearby.",
  full: "The chest is full.", no_seeds: "There are no seeds in the chest.", winter: "The ground is frozen. I start again in spring.",
  no_animals: "There are no animals here.", crowded: "There are enough animals here: 16 of a kind.", not_season: "The animals here have no young at this time of the year.",
  no_feed: "There is no feed for the animals in the chest.", no_stove: "I need a stove nearby.", no_food: "There is nothing to cook in the chest.", no_fuel: "There is no fuel in the chest.",
};

/** Those in the running part of the world, and what each is about to do. */
const all = new Map();
const title = (job) => job[0].toUpperCase() + job.slice(1);
export const jobOf = (e) => JOBS[e.getProperty("ls:job")] ?? "farmer";
const paid = (e) => e.getDynamicProperty("ls:paid") ?? 0;
/** How long it works for all it has: what it has taken already and what is still in its pocket. */
function covers(e) {
  let n = paid(e);
  for (const [, s] of slots(pocketOf(e))) n += (WORTH[s.typeId] ?? 0) * s.amount;
  return n;
}
/** It takes one more out of its pocket. Whether there was one. */
function payday(e) {
  const c = pocketOf(e);
  for (const [i, s] of slots(c)) {
    if (!WORTH[s.typeId]) continue;
    e.setDynamicProperty("ls:paid", paid(e) + WORTH[s.typeId]);
    if (s.amount > 1) {
      s.amount--;
      c.setItem(i, s);
    } else c.setItem(i, undefined);
    return true;
  }
  return false;
}
const days = (ticks) => String(Math.max(0.1, Math.round((ticks * 10) / DAY) / 10));

function know(e) {
  if (e?.isValid && e.typeId === WORKER && !all.has(e.id)) all.set(e.id, { e, note: "idle", wait: 0, skip: new Map() });
}

export function register(items) {
  items.registerCustomComponent("ls:worker_egg", { onUseOn: ({ source, block, blockFace, itemStack }) => put(source, block, blockFace, itemStack) });
}

export function start() {
  for (const id of ["overworld", "nether", "the_end"]) {
    const dim = world.getDimension(id);
    dim.getEntities({ type: WORKER }).forEach(know);
    dim.getEntities({ type: SPOT }).forEach((e) => e.remove());
  }
}

export function loaded(entity) {
  know(entity);
  if (entity.typeId === SPOT && ![...all.values()].some((s) => s.spot?.id === entity.id)) entity.remove();
}

const SIDE = { Up: [0, 1, 0], Down: [0, -1, 0], North: [0, 0, -1], South: [0, 0, 1], East: [1, 0, 0], West: [-1, 0, 0] };
/** The egg becomes a worker, right there. */
export function put(player, block, face, egg) {
  const job = egg.typeId.slice(3, -4), dim = block.dimension, [dx, dy, dz] = block.isAir ? [0, 0, 0] : SIDE[face] ?? SIDE.Up;
  const home = { x: block.x + dx, y: block.y + dy, z: block.z + dz }, e = dim.spawnEntity(WORKER, { x: home.x + 0.5, y: home.y, z: home.z + 0.5 });
  e.setProperty("ls:job", JOBS.indexOf(job));
  // Four that work side by side can each follow a marker of their own.
  const team = dim.getEntities({ type: WORKER, location: home, maxDistance: 40 }).length % 4;
  e.setDynamicProperty("ls:team", team);
  e.triggerEvent(`ls:team_${team}`);
  e.setDynamicProperty("ls:home", home);
  e.setDynamicProperty("ls:paid", egg.getDynamicProperty("ls:paid") ?? 0);
  e.nameTag = egg.nameTag ?? "";
  know(e);
  dim.playSound("mob.villager.haggle", home);
  player.sendMessage(TALK.hello[job]);
  if (player.getGameMode() !== "Creative") spend(player, egg.typeId, 1);
  return e;
}

function spend(player, id, n) {
  const c = player.getComponent("minecraft:inventory").container, i = player.selectedSlotIndex, s = c.getItem(i);
  if (s?.typeId !== id || s.amount < n) return false;
  if (s.amount > n) {
    s.amount -= n;
    c.setItem(i, s);
  } else c.setItem(i, undefined);
  return true;
}

/** The egg it came out of, with what is left of its pay. */
function egg(e) {
  const s = new ItemStack(`ls:${jobOf(e)}_egg`, 1), left = paid(e);
  if (left > 0) {
    s.setDynamicProperty("ls:paid", left);
    s.setLore([`§7Paid for ${days(left)} days`]);
  }
  if (e.nameTag) s.nameTag = e.nameTag;
  return s;
}

function forget(id) {
  const s = all.get(id);
  if (s?.spot?.isValid) s.spot.remove();
  all.delete(id);
}

/** Somebody uses a worker, or one of the villagers that sell the eggs. Whether that was ours. */
export function touched(player, target, item) {
  if (target.typeId === WORKER) {
    // Its window opens by itself. Only with an empty hand it can be taken along.
    if (item || !player.isSneaking) return false;
    later(0, () => player.isValid && target.isValid && takeAlong(player, target));
    return true;
  }
  const job = target.typeId === "minecraft:villager_v2" && !target.getComponent("minecraft:is_baby") && SELLS[target.getComponent("minecraft:variant")?.value];
  if (!job) return false;
  if (player.isSneaking) {
    later(0, () => player.isValid && offer(player, job));
    return true;
  }
  later(0, () => {
    if (!player.isValid || player.getDynamicProperty("ls:hint_hire")) return;
    player.setDynamicProperty("ls:hint_hire", true);
    player.sendMessage(`This villager also sells a ${title(job)} Egg for ${PRICE} emeralds. Sneak and use it to buy one.`);
  });
  return false;
}

export function takeAlong(player, e) {
  const s = egg(e);
  empty(e);
  forget(e.id);
  e.remove();
  player.getComponent("minecraft:inventory").container.setItem(player.selectedSlotIndex, s);
}

/** Somebody looks into its pockets. It stands still for that, and takes nothing until they are done. */
export function opened(player, e) {
  const s = e?.typeId === WORKER && player && all.get(e.id);
  if (s) Object.assign(s, { guest: player, had: covers(e) });
}

export function closed(player, e) {
  const s = e?.isValid && e.typeId === WORKER && all.get(e.id);
  if (!s) return;
  s.guest = undefined;
  tidy(e, e.getDynamicProperty("ls:loading"));
  const has = covers(e), at = e.location;
  e.dimension.playSound(has > (s.had ?? has) ? "mob.villager.yes" : has > 0 ? "mob.villager.idle" : "mob.villager.no", at);
  if (has > (s.had ?? has)) for (let i = 0; i < 6; i++) e.dimension.spawnParticle("minecraft:villager_happy", { x: at.x + Math.random() - 0.5, y: at.y + 1 + Math.random(), z: at.z + Math.random() - 0.5 });
  if (player?.isValid) tell(player, e);
}

export function tell(player, e) {
  const has = covers(e);
  player.sendMessage(has > 0 ? `Paid for ${days(has)} days. ${TALK[all.get(e.id)?.note ?? "idle"]}` : "I am not paid. Gold buys 1 day of work, an emerald 2 days, a diamond 5 days. Put as much as you like into my pockets.");
}

const visited = (s) => {
  const g = s.guest;
  if (g && (!g.isValid || g.dimension.id !== s.e.dimension.id || Math.hypot(g.location.x - s.e.location.x, g.location.z - s.e.location.z) > 10)) s.guest = undefined;
  return !!s.guest;
};

/** Trades cannot be added to a villager here without replacing everything it sells, so this one has a page of its own. */
export async function offer(player, job) {
  const does = { farmer: "harvests, sows and stores your crops", breeder: "feeds your animals so that they have young", cook: "cooks what is in the chest on your stove" }[job];
  const f = new ActionFormData().title(`${title(job)} Egg`).body(`A hired ${job} ${does}. It works for gold, emeralds or diamonds.\n\nPrice: ${PRICE} emeralds`).button(`Buy for ${PRICE} emeralds`).button("Not now");
  if ((await f.show(player)).selection !== 0 || !player.isValid) return;
  const c = player.getComponent("minecraft:inventory").container;
  if (player.getGameMode() !== "Creative") {
    let have = 0;
    for (let i = 0; i < c.size; i++) if (c.getItem(i)?.typeId === "minecraft:emerald") have += c.getItem(i).amount;
    if (have < PRICE) return player.sendMessage(`You need ${PRICE} emeralds. You have ${have}.`);
    let left = PRICE;
    for (let i = 0; i < c.size && left > 0; i++) {
      const s = c.getItem(i);
      if (s?.typeId !== "minecraft:emerald") continue;
      const n = Math.min(left, s.amount);
      left -= n;
      if (s.amount > n) {
        s.amount -= n;
        c.setItem(i, s);
      } else c.setItem(i, undefined);
    }
  }
  const over = c.addItem(new ItemStack(`ls:${job}_egg`, 1));
  if (over) player.dimension.spawnItem(over, player.location);
  player.dimension.playSound("mob.villager.yes", player.location);
}

export function died(e) {
  if (e.typeId !== WORKER) return;
  try {
    e.dimension.spawnItem(egg(e), e.location);
    empty(e);
  } catch (err) {
    // Gone before it could be asked.
  }
  forget(e.id);
}

// ---------------------------------------------------------------- work

export function tick() {
  if (system.currentTick % EACH) return;
  for (const [id, s] of all) {
    if (!s.e.isValid) {
      forget(id);
      continue;
    }
    if (visited(s)) {
      drop(s);
      continue;
    }
    if (paid(s.e) <= 0 && !payday(s.e)) {
      drop(s);
      continue;
    }
    const left = paid(s.e) - EACH;
    s.e.setDynamicProperty("ls:paid", Math.max(0, left));
    if (left <= 0 && !payday(s.e)) {
      const { x, y, z } = s.e.location;
      for (const p of s.e.dimension.getPlayers({ location: { x, y, z }, maxDistance: 48 })) p.sendMessage(`${s.e.nameTag || `Your ${jobOf(s.e)}`} is not paid any more and has stopped working.`);
      continue;
    }
    if (s.task) go(s);
    else if ((s.wait -= EACH) <= 0) look(s);
  }
}

function look(s) {
  tidy(s.e, s.e.getDynamicProperty("ls:loading"));
  const home = s.e.getDynamicProperty("ls:home") ?? s.e.location;
  for (const [k, until] of s.skip) if (until <= system.currentTick) s.skip.delete(k);
  const me = { e: s.e, dim: s.e.dimension, home, bag: bagOf(s.e), skipped: (p) => s.skip.has(`${Math.floor(p.x)},${Math.floor(p.y)},${Math.floor(p.z)}`) };
  me.chest = chestOf(me);
  // Each finder says what is in the way, or where to go and what to do there.
  const found = me.chest ? WORK[jobOf(s.e)](me) : "no_chest";
  if (typeof found === "string") {
    s.note = found;
    s.wait = 60;
    return;
  }
  s.note = "working";
  s.task = found;
  s.tried = 0;
}

function drop(s) {
  s.task = undefined;
  if (s.spot?.isValid) s.spot.remove();
  s.spot = undefined;
}

const target = (t) => (t.who ? t.who.location : { x: t.at.x + 0.5, y: t.at.y, z: t.at.z + 0.5 });

function go(s) {
  const { e, task } = s;
  if (task.who && !task.who.isValid) return drop(s);
  const to = target(task), me = e.location, far = Math.hypot(to.x - me.x, to.z - me.z), high = Math.abs(to.y - me.y);
  // Across a fence is close enough, once it does not get any closer.
  const still = s.was && Math.hypot(s.was.x - me.x, s.was.z - me.z) < 0.05;
  s.was = me;
  if ((far < 2 && high < 2.5) || (still && s.tried > 20 && far < 4 && high < 3)) {
    drop(s);
    s.wait = 5;
    return task.act();
  }
  if (!s.spot?.isValid) {
    s.spot = e.dimension.spawnEntity(SPOT, to);
    s.spot.triggerEvent(`ls:team_${e.getDynamicProperty("ls:team") ?? 0}`);
  } else if (task.who) s.spot.teleport(to);
  s.tried += EACH;
  if (s.tried <= STUCK) return;
  // Something is in the way that it cannot get around. It climbs over.
  const spot = beside(e.dimension, to);
  if (spot) e.teleport(spot, { facingLocation: to });
  else {
    s.skip.set(`${Math.floor(to.x)},${Math.floor(to.y)},${Math.floor(to.z)}`, system.currentTick + LATER);
    drop(s);
  }
  s.tried = 0;
}

/** Somewhere to stand next to it. */
export function beside(dim, to) {
  const free = (b) => b && !b.isLiquid && (b.isAir || !/fence|wall|glass|door|gate/.test(b.typeId)) && !b.isSolid;
  for (const [dx, dz] of [[1, 0], [-1, 0], [0, 1], [0, -1], [1, 1], [-1, 1], [1, -1], [-1, -1], [0, 0]]) for (const dy of [0, 1, -1]) {
    const p = { x: Math.floor(to.x) + dx, y: Math.floor(to.y) + dy, z: Math.floor(to.z) + dz };
    try {
      const b = dim.getBlock(p), under = b?.below();
      if (free(b) && free(b.above()) && under && !under.isAir && !under.isLiquid && !/fence|wall/.test(under.typeId)) return { x: p.x + 0.5, y: p.y + 0.02, z: p.z + 0.5 };
    } catch (e) {
      // Out of the loaded world.
    }
  }
}
