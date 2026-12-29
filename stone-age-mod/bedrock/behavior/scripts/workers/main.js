import { world, system, ItemStack } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { later } from "../later.js";
import * as W from "../world.js";
import * as Farmer from "./farmer.js";
import * as Breeder from "./breeder.js";
import * as Cook from "./cook.js";
import { bagOf, pocketOf, tidy, slots, empty, chestsOf, putDown, loadedAt, isChest, foodIn } from "./chests.js";
import * as Camp from "./camp.js";
import { WORDS } from "../campwords.js";

/**
 * Hired villagers. Each works around the place where its egg was used, for as long as it is paid, and keeps everything
 * in the nearest chest. Scripts cannot tell a mob where to walk, so it is made to follow an unseen marker.
 */
const WORKER = "ls:worker", SPOT = "ls:worker_spot", DAY = 24000, PRICE = 16;
export const JOBS = ["farmer", "breeder", "cook", "hunter", "healer", "crafter", "tamer", "survivor", "captive"];
/** Those that live in a camp of yours. They work for food. */
export const settles = (job) => ["hunter", "healer", "crafter", "tamer"].includes(job);
const eats = (e) => settles(jobOf(e)) || jobOf(e) === "survivor";
/** Ticks of work for each point of food. Bread lasts half a day. */
const MEAL = 2400;
const WORK = { farmer: Farmer.find, breeder: Breeder.find, cook: Cook.find};
/** Those of a camp are looked up late: the two files need each other. */
const workOf = (job) => WORK[job] ?? Camp.WORK[job];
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
  no_seeds: "There are no seeds in the chest.", winter: "The ground is frozen. I start again in spring.",
  no_animals: "There are no animals here.", crowded: "There are enough animals here: 16 of a kind.", not_season: "The animals here have no young at this time of the year.",
  ...WORDS.worker,
  no_feed: "There is no feed for the animals in the chest.", no_stove: "I need a stove nearby.", no_food: "There is nothing to cook in the chest.", no_fuel: "There is no fuel in the chest.",
};

/** Those in the running part of the world, and what each is about to do. */
const all = new Map();
const title = (job) => job[0].toUpperCase() + job.slice(1);
export const jobOf = (e) => JOBS[e.getProperty("ls:job")] ?? "farmer";
const paid = (e) => e.getDynamicProperty("ls:paid") ?? 0;
/** Ticks of work one of these buys. */
const worth = (e, s) => (eats(e) ? foodIn(s) * MEAL : (WORTH[s.typeId] ?? 0));
/** How long it works for all it has: what it has taken already and what is still in its pocket. */
function covers(e) {
  let n = paid(e);
  for (const [, s] of slots(pocketOf(e))) n += worth(e, s) * s.amount;
  return n;
}
/** It takes one more out of its pocket. Whether there was one. */
function payday(e, c = pocketOf(e)) {
  for (const [i, s] of slots(c)) {
    if (!worth(e, s)) continue;
    e.setDynamicProperty("ls:paid", paid(e) + worth(e, s));
    if (s.amount > 1) {
      s.amount--;
      c.setItem(i, s);
    } else c.setItem(i, undefined);
    return true;
  }
  return false;
}
/** A survivor helps itself to the food in its chest. */
function dines(e) {
  if (!settles(jobOf(e)) || system.currentTick % 40) return false;
  if (!chestsOf({ dim: e.dimension, home: e.getDynamicProperty("ls:home") ?? e.location, own: e.getDynamicProperty("ls:chest"), skipped: () => false }).some((c) => payday(e, c.get()))) return false;
  e.dimension.playSound("random.eat", e.location, { volume: 0.7 });
  return true;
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
/** Somebody with this job, at this place. */
/** Those that work side by side each follow a marker of their own. */
const TEAMS = 16;
function joins(e, home) {
  const near = e.dimension.getEntities({ type: WORKER, location: home, maxDistance: 80 }).filter((o) => o.id !== e.id), taken = new Set(near.map((o) => o.getDynamicProperty("ls:team") ?? 0));
  let team = e.getDynamicProperty("ls:team") ?? 0;
  for (let i = 0; i < TEAMS && taken.has(team); i++) team = (team + 1) % TEAMS;
  const s = all.get(e.id);
  if (s) drop(s);
  e.setDynamicProperty("ls:team", team);
  e.triggerEvent(`ls:team_${team}`);
}

export function person(dim, job, home, paidFor = 0, name = "") {
  const e = dim.spawnEntity(WORKER, { x: home.x + 0.5, y: home.y, z: home.z + 0.5 });
  e.setProperty("ls:job", JOBS.indexOf(job));
  joins(e, home);
  e.setDynamicProperty("ls:home", home);
  e.setDynamicProperty("ls:paid", paidFor);
  e.nameTag = name;
  know(e);
  return e;
}

/** Takes up another job, in another place. */
export function hire(e, job, home, paidFor) {
  joins(e, home);
  e.setProperty("ls:job", JOBS.indexOf(job));
  e.setDynamicProperty("ls:home", home);
  e.setDynamicProperty("ls:paid", paidFor);
  for (const k of ["ls:loading", "ls:chest", "ls:gave"]) e.setDynamicProperty(k, undefined);
  const s = all.get(e.id);
  if (s) drop(s), (s.wait = 0), (s.note = "idle");
}
export const everybody = () => all.values();
export const paidFor = paid;

/** The egg becomes a worker, right there. */
export function put(player, block, face, egg) {
  const job = egg.typeId.slice(3, -4), dim = block.dimension, [dx, dy, dz] = block.isAir ? [0, 0, 0] : SIDE[face] ?? SIDE.Up;
  const home = { x: block.x + dx, y: block.y + dy, z: block.z + dz }, e = person(dim, job, home, egg.getDynamicProperty("ls:paid"), egg.nameTag);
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
    if (eats(target) || jobOf(target) === "captive") {
      const what = Camp.touched(player, target, item);
      if (what) later(0, () => player.isValid && target.isValid && what());
      return !!what;
    }
    if (item && isChest(item.typeId)) {
      later(0, () => player.isValid && target.isValid && Camp.asks(player, target, "chest"));
      return true;
    }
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
  tidy(e, e.getDynamicProperty("ls:loading"), eats(e));
  const has = covers(e), at = e.location;
  e.dimension.playSound(has > (s.had ?? has) ? "mob.villager.yes" : has > 0 ? "mob.villager.idle" : "mob.villager.no", at);
  if (has > (s.had ?? has)) for (let i = 0; i < 6; i++) e.dimension.spawnParticle("minecraft:villager_happy", { x: at.x + Math.random() - 0.5, y: at.y + 1 + Math.random(), z: at.z + Math.random() - 0.5 });
  if (player?.isValid) tell(player, e);
}

export function tell(player, e) {
  const has = covers(e);
  if (eats(e)) return player.sendMessage(has > 0 ? fedFor(e) : TALK.hungry);
  player.sendMessage(has > 0 ? `Paid for ${days(has)} days. ${TALK[all.get(e.id)?.note ?? "idle"]}` : "I am not paid. Gold buys 1 day of work, an emerald 2 days, a diamond 5 days. Put as much as you like into my pockets.");
}

export const fedFor = (e) => TALK.fed.replace("%s", days(covers(e))).replace("%s", TALK[all.get(e.id)?.note ?? "idle"]);
/** Fed by hand, whatever it is doing. */
export function feed(player, e, s) {
  e.setDynamicProperty("ls:paid", paid(e) + worth(e, s));
  if (player.getGameMode() !== "Creative") spend(player, s.typeId, 1);
  e.dimension.playSound("random.eat", e.location);
  player.onScreenDisplay.setActionBar(fedFor(e));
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
    if (WORK[jobOf(e)]) e.dimension.spawnItem(egg(e), e.location);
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
    if ((eats(s.e) || jobOf(s.e) === "captive") && Camp.lives(s)) continue;
    if ((s.looks = (s.looks ?? 40) - EACH) <= 0) {
      s.looks = 100;
      ownChest(s.e);
    }
    if (paid(s.e) <= 0 && !payday(s.e) && !dines(s.e)) {
      drop(s);
      continue;
    }
    const left = paid(s.e) - EACH;
    s.e.setDynamicProperty("ls:paid", Math.max(0, left));
    if (left <= 0 && !payday(s.e) && !dines(s.e)) {
      const { x, y, z } = s.e.location;
      for (const p of s.e.dimension.getPlayers({ location: { x, y, z }, maxDistance: 48 })) p.sendMessage(eats(s.e) ? WORDS.camp.hungry.replace("%s", s.e.nameTag || WORDS.worker[`name.${jobOf(s.e)}`]) : `${s.e.nameTag || `Your ${jobOf(s.e)}`} is not paid any more and has stopped working.`);
      continue;
    }
    if (s.task) go(s);
    else if ((s.wait -= EACH) <= 0) look(s);
  }
}

/** Where there is no chest for it to work with, it puts one down. Only once in each place. */
function ownChest(e) {
  if (e.getDynamicProperty("ls:gave")) return;
  const dim = e.dimension, home = e.getDynamicProperty("ls:home");
  if (!home || !loadedAt(dim, home) || chestsOf({ dim, home, own: e.getDynamicProperty("ls:chest"), skipped: () => false }).length) return;
  const at = putDown(dim, home);
  if (!at) return;
  e.setDynamicProperty("ls:gave", true);
  e.setDynamicProperty("ls:chest", at);
  for (const p of dim.getPlayers({ location: home, maxDistance: 24 })) p.sendMessage(WORDS.worker.chest_down);
}
/** Uses this chest from now on. */
export function gets(player, e, at) {
  const home = e.getDynamicProperty("ls:home") ?? e.location;
  if (e.dimension.id !== player.dimension.id || Math.hypot(at.x - home.x, at.y - home.y, at.z - home.z) > 24) return player.sendMessage(WORDS.worker.chest_far);
  e.setDynamicProperty("ls:chest", at);
  e.dimension.playSound("mob.villager.yes", e.location);
  player.sendMessage(WORDS.worker.chest_mine);
}

function look(s) {
  tidy(s.e, s.e.getDynamicProperty("ls:loading"), eats(s.e));
  const home = s.e.getDynamicProperty("ls:home") ?? s.e.location;
  for (const [k, until] of s.skip) if (until <= system.currentTick) s.skip.delete(k);
  const me = { e: s.e, dim: s.e.dimension, home, bag: bagOf(s.e), skipped: (p) => s.skip.has(`${Math.floor(p.x)},${Math.floor(p.y)},${Math.floor(p.z)}`) };
  me.own = s.e.getDynamicProperty("ls:chest");
  me.chests = chestsOf(me);
  me.chest = me.chests[0];
  // Each finder says what is in the way, or where to go and what to do there.
  const found = me.chest ? workOf(jobOf(s.e))(me) : "no_chest";
  if (typeof found === "string") {
    // Nobody finds out by looking at it that nothing goes on.
    if (found === "full" && s.note !== "full" && system.currentTick > (s.said ?? 0)) {
      s.said = system.currentTick + 6000;
      for (const p of me.dim.getPlayers({ location: home, maxDistance: 48 })) p.sendMessage(WORDS.worker.chest_full.replace("%s", s.e.nameTag || `Your ${jobOf(s.e)}`));
    }
    s.note = found;
    s.wait = 60;
    return;
  }
  s.note = "working";
  s.task = found;
  s.tried = 0;
}

/** Follows an unseen marker to this place, or stops where it is. */
export function walk(s, to) {
  if (!to) return drop(s);
  if (!s.spot?.isValid) {
    s.spot = s.e.dimension.spawnEntity(SPOT, to);
    s.spot.triggerEvent(`ls:team_${s.e.getDynamicProperty("ls:team") ?? 0}`);
  } else if (Math.hypot(s.spot.location.x - to.x, s.spot.location.y - to.y, s.spot.location.z - to.z) > 2) s.spot.teleport(to);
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

/** Whether somebody fits in there. Blocks of the mod never say that they are solid. */
export const free = (b) => !!b && !b.isLiquid && (b.isAir || W.isPlant(b.typeId) || W.isSnow(b.typeId) || (b.typeId.startsWith("minecraft:") && !/fence|wall|glass|door|gate|bed|chest|cauldron/.test(b.typeId) && !b.isSolid));

/** Somewhere to stand next to it. */
export function beside(dim, to) {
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
