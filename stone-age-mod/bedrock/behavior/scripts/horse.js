import { world, system } from "@minecraft/server";
import { later } from "./later.js";
import { HORSE } from "./horsewords.js";

/**
 * A horse and its owner get to know each other. Riding, leading, feeding, brushing and patting it bring them closer, in
 * four levels, and each makes it stronger, braver and able to hear its owner from farther away. A tame horse that would
 * die goes down first, and somebody with medicine can still save it. The same for donkeys and mules.
 */
const KINDS = ["minecraft:horse", "minecraft:donkey", "minecraft:mule"], BRUSH = "ls:horse_brush", WHISTLE = "ls:bone_whistle";
/** Points at which each level begins. */
export const LEVELS = [0, 100, 260, 520];
const MOST = 600;
/** For each level: faster by, ticks of galloping, how far it hears a whistle, chance that it is spooked. The game's own effect gives the health. */
const SPEED = [0, 0.05, 0.1, 0.15], STAMINA = [160, 220, 300, 400], HEARS = [32, 64, 128, 200], SPOOKS = [0.5, 0.25, 0.08, 0];
const GALLOP = 1.35, STARTS = 20;
/** Ticks a horse that went down can still be saved. */
export const SAVED = 1800;
const COMES = 500, EVERY = 2;
/** Ticks until feeding, brushing or patting it counts again. */
const FED = 1200, BRUSHED = 2400, PATTED = 600;
const FOOD = /^minecraft:(wheat|sugar|apple|carrot|golden_carrot|golden_apple|enchanted_golden_apple|hay_block)$/, SAVES = /^(ls:herb_medicine|minecraft:golden_carrot|minecraft:golden_apple)$/;

/** Those that are ridden, led, called, near somebody or lie there: what is going on with them. */
const now = new Map();
const of = (e) => {
  let n = now.get(e.id);
  if (!n) now.set(e.id, (n = { e, way: 0, wind: undefined, ahead: 0, skids: 0, spooked: 0, kicked: 0, reared: 0 }));
  return n;
};
export const bonds = (e) => KINDS.includes(e?.typeId);
const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
const health = (e) => e.getComponent("minecraft:health");
const words = (key, ...with_) => with_.reduce((s, w) => s.replace("%s", w), HORSE[key]);
const say = (p, key, ...with_) => p.onScreenDisplay.setActionBar(words(key, ...with_));
const called = (e) => e.nameTag || { horse: "Your horse", donkey: "Your donkey", mule: "Your mule" }[e.typeId.slice(10)];
const tame = (e) => e.getComponent("minecraft:tamemount")?.isTamed === true || !!e.getComponent("minecraft:is_tamed");
const rider = (e) => e.getComponent("minecraft:rideable")?.getRiders()[0];
/** Which way somebody pushes. Tests hold the stick themselves. */
export const hands = { of: (p) => p.inputInfo.getMovementVector() };
const mountOf = (p) => {
  const e = p.getComponent("minecraft:riding")?.entityRidingOn;
  return e?.isValid && bonds(e) ? e : undefined;
};
/** The game does not say whose a horse is, so whoever first sits on a tame one is noted. */
export const ownerOf = (e) => e.getDynamicProperty("ls:owner");
export const points = (e) => e.getDynamicProperty("ls:bond") ?? 0;
/** 1 to 4. */
export function level(e) {
  let l = 1;
  while (l < 4 && points(e) >= LEVELS[l]) l++;
  return l;
}
export const isDown = (e) => bonds(e) && e.getDynamicProperty("ls:down") !== undefined;
/** Whether it is on its way to somebody who whistled. */
export const isCalled = (e) => !!now.get(e.id)?.calls;
export const isTame = (e) => tame(e);
export const stamina = (e) => of(e).wind ?? STAMINA[level(e) - 1];
export const gallops = (e) => !!of(e).gallops;

function pace(e, by) {
  const m = e.getComponent("minecraft:movement"), n = of(e), to = m.defaultValue * (1 + SPEED[level(e) - 1]) * by;
  if (n.pace === to) return;
  n.pace = to;
  m.setCurrentValue(to);
}
function show(e, what, n) {
  const { x, y, z } = e.location;
  for (let i = 0; i < n; i++) e.dimension.spawnParticle(what, { x: x + Math.random() * 1.4 - 0.7, y: y + 1.2 + Math.random(), z: z + Math.random() * 1.4 - 0.7 });
}
function dust(e, n) {
  const { x, y, z } = e.location;
  for (let i = 0; i < n; i++) e.dimension.spawnParticle("minecraft:egg_destroy_emitter", { x: x + Math.random() - 0.5, y: y + 0.1, z: z + Math.random() - 0.5 });
}
const sound = (e, what, volume = 1, pitch = 1) => e.dimension.playSound(what, e.location, { volume, pitch });
function rear(e) {
  e.playAnimation("animation.ls.horse.rears", { controller: "ls_horse", blendOutTime: 0.2 });
  sound(e, "mob.horse.angry");
}

// It stays that way until it does something else.
const lie = (e) => e.playAnimation("animation.ls.horse.lies", { controller: "ls_horse", stopExpression: "!query.is_alive", blendOutTime: 0.3 });

// ---------------------------------------------------------------- the bond

/** The health that a level gives. The game's effect runs out, so it is given again and again. */
function strengthen(e) {
  const l = level(e);
  if (l > 1) e.addEffect("health_boost", 1200, { amplifier: l - 2, showParticles: false });
}

/** Brings them closer, or drives them apart. */
export function add(e, p, n) {
  const was = level(e);
  e.setDynamicProperty("ls:bond", Math.min(MOST, Math.max(0, points(e) + n)));
  const is = level(e);
  if (is <= was) return;
  strengthen(e);
  show(e, "minecraft:heart_particle", 9);
  sound(e, "random.levelup", 0.6, 1.3);
  later(2, () => e.isValid && health(e).setCurrentValue(Math.min(health(e).effectiveMax, health(e).currentValue + 4 * (is - was))));
  p?.sendMessage(`§6${words("closer", called(e), is, HORSE[`level.${is}`])}`);
  p?.sendMessage(`§7${HORSE[`learns.${is}`].replace("hold back and sprint", "pull back while it stands")}`);
}

/** Whether this may count again, and notes that it did. */
function counts(e, what, pause) {
  const t = world.getAbsoluteTime(), key = `ls:horse_${what}`, had = e.getDynamicProperty(key);
  if (had !== undefined && t - had < pause && t >= had) return false;
  e.setDynamicProperty(key, t);
  return true;
}

function tellLevel(p, e) {
  const l = level(e);
  if (l === 4) say(p, "best", called(e), HORSE["level.4"]);
  else say(p, "level", called(e), l, HORSE[`level.${l}`], Math.floor(((points(e) - LEVELS[l - 1]) * 100) / (LEVELS[l] - LEVELS[l - 1])));
}

const slot = (p) => p.getComponent("minecraft:equippable").getEquipmentSlot("Mainhand");
function pay(p, id) {
  const s = slot(p);
  if (p.getGameMode() === "Creative" || s.typeId !== id) return;
  if (s.amount > 1) s.amount--;
  else s.setItem(undefined);
}

export function brush(p, e) {
  if (ownerOf(e) !== p.id) return say(p, "not_yours");
  sound(e, "brush.generic", 1, 1.1);
  dust(e, 2);
  if (counts(e, "brushed", BRUSHED)) {
    show(e, "minecraft:heart_particle", 4);
    const s = slot(p), item = s.getItem(), d = item?.getComponent("minecraft:durability");
    if (d && p.getGameMode() !== "Creative") {
      if (d.damage + 1 >= d.maxDurability) s.setItem(undefined), p.playSound("random.break");
      else d.damage++, s.setItem(item);
    }
    add(e, p, 12);
  }
  tellLevel(p, e);
}

/** A pat on the neck for the horse somebody sits on. */
export function pat(p, e) {
  sound(e, "mob.horse.breathe", 1, 1.1);
  p.playAnimation("animation.player.attack.rotations", { blendOutTime: 0.2 });
  of(e).spooked = 100;
  if (ownerOf(e) === p.id && counts(e, "patted", PATTED)) {
    show(e, "minecraft:heart_particle", 3);
    add(e, p, 5);
  }
  tellLevel(p, e);
}

export function fed(p, e, id) {
  if (ownerOf(e) !== p.id || !counts(e, "fed", FED)) return;
  show(e, "minecraft:heart_particle", 3);
  of(e).wind = STAMINA[level(e) - 1];
  add(e, p, 10);
  tellLevel(p, e);
  // The game does not feed one that is not hungry. We do.
  const has = health(e);
  if (has.currentValue >= has.effectiveMax && !/golden/.test(id)) pay(p, id), sound(e, "mob.horse.eat");
}

/** What a click on one does. Runs before the game's own answer; true keeps that from happening. */
export function touched({ player: p, target: e, itemStack }) {
  if (!bonds(e)) return false;
  const id = itemStack?.typeId;
  if (isDown(e)) {
    later(0, () => {
      if (!p.isValid || !e.isValid || !isDown(e)) return;
      if (!SAVES.test(id ?? "")) return say(p, "help");
      pay(p, id);
      revive(e);
      if (ownerOf(e) === p.id) add(e, p, 15);
    });
    return true;
  }
  if (id === BRUSH) {
    later(0, () => p.isValid && e.isValid && brush(p, e));
    return true;
  }
  if (!FOOD.test(id ?? "") || p.isSneaking || ownerOf(e) !== p.id || e.getComponent("minecraft:is_baby")) return false;
  const full = health(e).currentValue >= health(e).effectiveMax && !/golden/.test(id);
  later(0, () => p.isValid && e.isValid && fed(p, e, id));
  // Otherwise a click with an apple would mount it.
  return full;
}

// ---------------------------------------------------------------- calling it

const heard = new Map();
export function usedItem(p, item) {
  if (item?.typeId !== WHISTLE || (heard.get(p.id) ?? 0) > system.currentTick) return;
  heard.set(p.id, system.currentTick + 20);
  whistle(p);
}

/** Whistles for the horse, or pats it while sitting on it. */
export function whistle(p) {
  const on = mountOf(p);
  if (on) return pat(p, on), true;
  p.dimension.playSound("note.flute", p.location, { volume: 2, pitch: 1.5 });
  later(4, () => p.isValid && p.dimension.playSound("note.flute", p.location, { volume: 2, pitch: 2 }));
  const last = p.getDynamicProperty("ls:last_horse"), rank = (e) => (e.id === last ? 0 : 1000) + far(e.location, p.location);
  const e = KINDS.flatMap((type) => p.dimension.getEntities({ type })).filter((o) => ownerOf(o) === p.id).sort((a, b) => rank(a) - rank(b))[0];
  if (!e) return say(p, "nobody"), false;
  const gap = Math.round(far(e.location, p.location)), l = level(e);
  if (isDown(e)) return say(p, "lies", called(e), gap), false;
  if (gap > HEARS[l - 1]) return say(p, "far", called(e), HEARS[l - 1]), false;
  if (rider(e) || e.getComponent("minecraft:leashable")?.isLeashed) return say(p, "held", called(e)), false;
  Object.assign(of(e), { calls: p.id, until: system.currentTick + COMES, was: undefined, still: 0 });
  sound(e, "mob.horse.idle", 2);
  say(p, "comes", called(e));
  return true;
}

const get = (dim, at) => {
  try {
    return dim.getBlock(at);
  } catch (err) {
    return undefined;
  }
};
/** The game's horses follow no orders, so it is pushed along: over steps, and around what is too high. */
function comes(n, e) {
  const p = world.getAllPlayers().find((q) => q.id === n.calls && q.dimension.id === e.dimension.id);
  if (!p || system.currentTick > n.until || rider(e) || far(e.location, p.location) < 4) {
    n.calls = undefined;
    return;
  }
  const { x, y, z } = e.location, dx = p.location.x - x, dz = p.location.z - z, straight = Math.atan2(dz, dx);
  if (n.was && Math.hypot(n.was.x - x, n.was.z - z) < 0.12) n.still += EVERY;
  else n.still = Math.max(0, n.still - 1);
  n.was = { x, z };
  // Something is in the way: along it for a while.
  if (n.still > 12) Object.assign(n, { still: 0, around: system.currentTick + 30, side: n.around > system.currentTick - 60 ? -n.side || 1 : (n.side ?? 1), stuck: (n.stuck ?? 0) + 1 });
  if (n.stuck > 5) {
    n.stuck = 0;
    const to = { x: x + (dx * 0.5), y: y, z: z + dz * 0.5 }, top = e.dimension.getTopmostBlock({ x: to.x, z: to.z });
    if (top) e.teleport({ ...to, y: top.y + 1 });
    return;
  }
  const way = straight + (n.around > system.currentTick ? n.side * 1.4 : 0), sx = Math.cos(way), sz = Math.sin(way), v = e.getVelocity();
  e.setRotation({ x: 0, y: (Math.atan2(-sx, sz) * 180) / Math.PI });
  const goes = e.isInWater ? 0.2 : 0.42, step = get(e.dimension, { x: x + sx * 1.4, y: y + 0.3, z: z + sz * 1.4 }), above = step?.above();
  const jump = e.isOnGround && step && !step.isAir && !step.isLiquid && (above?.isAir || above?.isLiquid) ? 0.5 : e.isInWater ? 0.06 : 0;
  e.applyImpulse({ x: sx * goes - v.x, y: jump, z: sz * goes - v.z });
}

// ---------------------------------------------------------------- riding it

const FERAL = /^ls:(feral_|bronze_(raider|bowman|warlord)|man_at_arms|horse_archer|black_knight|outlaw|gangster|trench_soldier|crime_boss|mercenary|\w+_robot)/, HUGE = /^minecraft:(ravager|warden|iron_golem_)|^ls:(storm|ember|frost)/;
const enemy = (e) => e.isValid && !e.hasTag("ls_tame") && (e.matches({ families: ["monster"] }) || FERAL.test(e.typeId));
const scary = (e) => enemy(e) && (e.matches({ families: ["beast"] }) || FERAL.test(e.typeId) || HUGE.test(e.typeId));

function ridden(n, e, p) {
  if (!n.met) {
    n.met = true;
    n.was = undefined;
    if (tame(e)) {
      if (!ownerOf(e)) e.setDynamicProperty("ls:owner", p.id);
      if (ownerOf(e) === p.id) p.setDynamicProperty("ls:last_horse", e.id), tellLevel(p, e);
    }
  }
  if (!tame(e)) return;
  if (!ownerOf(e)) n.met = false;
  const l = level(e), most = STAMINA[l - 1], own = ownerOf(e) === p.id, at = e.location, step = n.was ? Math.hypot(at.x - n.was.x, at.z - n.was.z) : 0, move = hands.of(p);
  n.was = { ...at };
  let wind = Math.min(n.wind ?? most, most);
  // It breaks into a gallop after a moment straight ahead, for as long as it has the breath.
  n.ahead = move.y > 0.7 && !n.skids ? n.ahead + EVERY : 0;
  if (n.winded && wind > most * 0.4) n.winded = false;
  const was = n.gallops;
  n.gallops = n.ahead > STARTS && !n.winded && wind > 0;
  if (n.gallops && step > 0.1) {
    wind -= EVERY;
    if (wind <= 0) {
      n.winded = true;
      sound(e, "mob.horse.breathe", 1.5, 0.8);
      if (own) add(e, p, -1);
    }
    if (system.currentTick % 6 === 0) sound(e, "mob.horse.gallop", 0.5, 1.1);
    if (system.currentTick % 8 === 0) dust(e, 1);
  } else wind = Math.min(most, wind + EVERY / 2);
  n.wind = wind;
  // Pulled up out of a gallop it slides to a halt.
  if (was && move.y < -0.3) {
    n.skids = 12;
    n.gallops = false;
    n.reared = 40;
    sound(e, "mob.horse.land", 1.2, 0.7);
    if (l >= 3) rear(e);
  }
  if (n.skids > 0) {
    n.skids -= EVERY;
    dust(e, 2);
  }
  pace(e, n.skids > 0 ? 0.1 : n.gallops ? GALLOP : 1);
  // It rears when it is asked to, standing still.
  if (n.reared > 0) n.reared -= EVERY;
  else if (l >= 2 && move.y < -0.7 && step < 0.2) {
    n.back = (n.back ?? 0) + EVERY;
    if (n.back > 6) rear(e), (n.reared = 40), (n.back = 0);
  } else n.back = 0;
  if ((n.gallops || wind < most) && system.currentTick % 4 === 0) {
    const full = Math.round((wind * 20) / most);
    p.onScreenDisplay.setActionBar(`${n.winded ? "§c" : "§a"}${words("stamina", "|".repeat(full))}§8${"|".repeat(20 - full)}`);
  }
  if (!own) return;
  // A long way together.
  if (step < 4) n.way += step;
  if (n.way > 40) n.way -= 40, add(e, p, 2);
  if (n.spooked > 0) n.spooked -= EVERY;
  else if (system.currentTick % 20 === 0 && e.dimension.getEntities({ location: at, maxDistance: 10 }).some(scary)) {
    n.spooked = 100;
    if (Math.random() < SPOOKS[l - 1]) spook(p, e);
  }
}

/** Rears, and one that does not know its rider well throws them off. */
export function spook(p, e) {
  rear(e);
  say(p, "spooked", called(e));
  if (level(e) === 1) e.getComponent("minecraft:rideable").ejectRiders();
}

/** Kicks whoever comes too close to it or its rider. */
function kicks(n, e) {
  if (n.kicked > 0) return void (n.kicked -= EVERY);
  const l = level(e);
  if (l < 3 || system.currentTick % 6) return;
  const foe = e.dimension.getEntities({ location: e.location, maxDistance: 2.8 }).find(enemy);
  if (!foe) return;
  const x = foe.location.x - e.location.x, z = foe.location.z - e.location.z, d = Math.hypot(x, z) || 1;
  foe.applyDamage(4 + 2 * (l - 2), { cause: "entityAttack", damagingEntity: rider(e) ?? e });
  if (foe.isValid) foe.applyKnockback({ x: (x / d) * 1.6, z: (z / d) * 1.6 }, 0.35);
  rear(e);
  sound(e, "mob.zombie.woodbreak", 0.4, 1.4);
  n.kicked = 60;
}

function led(n, e, p) {
  const at = e.location, step = n.was ? Math.hypot(at.x - n.was.x, at.z - n.was.z) : 0;
  n.was = { ...at };
  if (step < 4) n.way += step;
  if (n.way > 30) n.way -= 30, add(e, p, 2);
}

// ---------------------------------------------------------------- going down

function lies(n, e) {
  const t = system.currentTick;
  n.lies ??= { ...e.location };
  // It stays where it fell.
  if (Math.hypot(e.location.x - n.lies.x, e.location.z - n.lies.z) > 0.2) e.teleport({ ...n.lies, y: e.location.y });
  e.addEffect("slowness", 40, { amplifier: 9, showParticles: false });
  if (t % 40 === 0) lie(e);
  if (t % 20) return;
  const left = e.getDynamicProperty("ls:down") - 20;
  e.setDynamicProperty("ls:down", left);
  if (left % 40 === 0) show(e, "minecraft:basic_smoke_particle", 3), sound(e, "mob.horse.breathe", 1, 0.7);
  if (left > 0) return;
  e.setDynamicProperty("ls:down", undefined);
  e.kill();
}

/** Before a blow lands. One that would kill a tame horse only brings it down. */
export function hurt(event) {
  const { hurtEntity: e, damage, damageSource: { cause, damagingEntity: by } } = event;
  if (!bonds(e) || /^(void|selfDestruct|override)$/.test(cause)) return;
  if (isDown(e)) {
    event.cancel = true;
    return;
  }
  if (!tame(e) || e.getComponent("minecraft:is_baby")) return;
  if (by?.typeId === "minecraft:player" && ownerOf(e) === by.id) later(0, () => e.isValid && add(e, by, -15));
  if (health(e).currentValue - damage > 0) return;
  event.cancel = true;
  later(0, () => e.isValid && !isDown(e) && down(e));
}

export function down(e) {
  health(e).setCurrentValue(1);
  e.setDynamicProperty("ls:down", SAVED);
  e.getComponent("minecraft:rideable")?.ejectRiders();
  e.extinguishFire();
  Object.assign(of(e), { calls: undefined, lies: { ...e.location } });
  lie(e);
  sound(e, "mob.horse.death");
  add(e, undefined, -10);
  world.getAllPlayers().find((p) => p.id === ownerOf(e))?.sendMessage(`§c${words("down", called(e))}`);
}

export function revive(e) {
  e.setDynamicProperty("ls:down", undefined);
  of(e).lies = undefined;
  e.removeEffect("slowness");
  health(e).setCurrentValue(health(e).effectiveMax / 2);
  show(e, "minecraft:heart_particle", 8);
  rear(e);
}

// ----------------------------------------------------------------

/** Every horse near somebody that belongs to somebody. */
function look() {
  const seen = new Set();
  for (const dim of new Set(world.getAllPlayers().map((p) => p.dimension))) for (const type of KINDS) for (const e of dim.getEntities({ type })) {
    if (!ownerOf(e) && !isDown(e) && !rider(e)) continue;
    seen.add(e.id);
    of(e).e = e;
    strengthen(e);
  }
  for (const [id, n] of now) if (!seen.has(id) && !n.e.isValid) now.delete(id);
}

export function tick() {
  const t = system.currentTick;
  if (t % EVERY) return;
  if (t % 100 === 0) look();
  for (const p of world.getAllPlayers()) {
    const e = mountOf(p);
    if (e) of(e).e = e;
  }
  for (const n of now.values()) {
    const { e } = n;
    if (!e.isValid) continue;
    if (isDown(e)) {
      lies(n, e);
      continue;
    }
    const p = rider(e);
    if (p?.typeId === "minecraft:player") ridden(n, e, p);
    else {
      if (n.met) {
        Object.assign(n, { met: false, gallops: false, skids: 0, ahead: 0, was: undefined });
        pace(e, 1);
      }
      if (n.wind < STAMINA[level(e) - 1]) n.wind++;
      const holds = e.getComponent("minecraft:leashable")?.leashHolder;
      if (n.calls) comes(n, e);
      else if (holds && holds.id === ownerOf(e)) led(n, e, holds);
    }
    kicks(n, e);
  }
}
