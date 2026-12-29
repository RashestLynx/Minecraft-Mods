import { world, system, ItemStack, BlockVolume, ButtonState, InputButton } from "@minecraft/server";
import { now } from "./clock.js";
import { later } from "./later.js";
import * as Timber from "./timber.js";
import * as W from "./world.js";

/**
 * Dire wolves and mammoths can be won over, slowly: they have to eat out of the same hand several times, get hungry only now
 * and then, and forget all of it when they are hurt or left alone. Afterwards they follow their owner, or guard a place.
 */
const WOLF = "ls:dire_wolf", MAMMOTH = "ls:mammoth", CAT = "ls:sabertooth";
const KINDS = [WOLF, MAMMOTH, CAT];
const MEAT = new Set(["ls:game_meat", "deermod:venison", ...["beef", "porkchop", "mutton", "chicken", "rabbit"].map((n) => "minecraft:" + n)]);
const GREENS = new Set(["wheat", "sweet_berries", "apple", "carrot"].map((n) => "minecraft:" + n));
/** What one meal takes off the time a young one needs to grow, and ticks without one after which it trusts nobody. */
const MEAL = 1200, FORGETS = 6000, PACK = 16, WATCH = 16, POST = 14;
/** Ticks a bola holds. The strong and people get out sooner. One of so many tears. */
const HOLDS = 160, STRONG = 60, TEARS = 3;
const THROWS = 4, STRIKE = 30;
const LEAVES = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "azalea", "azalea_leaves_flowered"].map((n) => (n.endsWith("flowered") ? `minecraft:${n}` : `minecraft:${n}_leaves`));

export const isTame = (e) => e.getProperty("ls:tame") === true;
export const isYoung = (e) => e.getProperty("ls:young") === true;
const ownerOf = (e) => e.getDynamicProperty("ls:hand");
const get = (e, k, or = 0) => e.getDynamicProperty(k) ?? or;
const say = (p, text) => p.onScreenDisplay.setActionBar(text);
const called = (e) => e.nameTag || ({ [WOLF]: "The dire wolf", [MAMMOTH]: "The mammoth", [CAT]: "The sabertooth" }[e.typeId]);
const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);

function show(e, what, n = 6) {
  const { x, y, z } = e.location, r = e.typeId === MAMMOTH && !isYoung(e) ? 1.4 : 0.6, up = e.typeId === MAMMOTH && !isYoung(e) ? 2.6 : 1;
  for (let i = 0; i < n; i++) W.puff(what, x + (Math.random() - 0.5) * 2 * r, y + up + Math.random() * 0.5, z + (Math.random() - 0.5) * 2 * r);
}

function pay(p, n = 1) {
  if (p.getGameMode() === "Creative") return;
  const bag = p.getComponent("minecraft:inventory").container, s = bag.getItem(p.selectedSlotIndex);
  if (!s) return;
  if (s.amount > n) {
    s.amount -= n;
    bag.setItem(p.selectedSlotIndex, s);
  } else bag.setItem(p.selectedSlotIndex, undefined);
}

function heal(e, by) {
  const h = e.getComponent("minecraft:health");
  if (h.currentValue >= h.effectiveMax) return false;
  h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + by));
  return true;
}

// ---------------------------------------------------------------- bolas

const tangled = new Map();
export const isTangled = (e) => (tangled.get(e.id) ?? 0) > system.currentTick;

/** Its legs are caught: it can neither run nor bite. While it is, another one does not hold it any longer. */
export function tangle(e, longer) {
  if (isTangled(e)) return;
  const strong = e.typeId === "minecraft:player" || (e.getComponent("minecraft:health")?.effectiveMax ?? 0) >= 50, ticks = longer ?? (strong ? STRONG : HOLDS);
  tangled.set(e.id, system.currentTick + ticks);
  e.addEffect("slowness", ticks, { amplifier: 20, showParticles: false });
  e.addEffect("weakness", ticks, { amplifier: 30, showParticles: false });
}

export function free(e) {
  tangled.delete(e.id);
  e.removeEffect("slowness");
  e.removeEffect("weakness");
}

function landed(at, dim, source, hitSomebody) {
  dim.playSound("leashknot.place", at, { volume: 1, pitch: 0.8 });
  if (source?.isValid && source.typeId === "minecraft:player" && source.getGameMode() === "Creative") return;
  if (!hitSomebody || W.rnd(TEARS)) dim.spawnItem(new ItemStack("ls:bola"), at);
}

world.afterEvents.projectileHitEntity.subscribe((e) => {
  if (e.projectile?.isValid === false || e.projectile?.typeId !== "ls:bola") return;
  const who = e.getEntityHit()?.entity;
  landed(e.location, e.dimension, e.source, true);
  if (e.projectile.isValid) e.projectile.remove();
  if (who?.isValid && who.getComponent("minecraft:health")) {
    tangle(who);
    // It does no harm, but nobody likes it. These two would not trust the thrower any more.
    if (![...KINDS, "minecraft:player"].includes(who.typeId) && e.source?.isValid) who.applyDamage(0.01, { cause: "entityAttack", damagingEntity: e.source });
  }
});
world.afterEvents.projectileHitBlock.subscribe((e) => {
  if (e.projectile?.isValid === false || e.projectile?.typeId !== "ls:bola") return;
  landed(e.location, e.dimension, e.source, false);
  if (e.projectile.isValid) e.projectile.remove();
});
const isTameKind = (e) => KINDS.includes(e.typeId) && isTame(e);

// ---------------------------------------------------------------- winning one over

const meals = (e) => (e.typeId === CAT ? 7 : e.typeId === MAMMOTH ? 6 : isYoung(e) ? 4 : e.getProperty("ls:leader") ? 8 : 5);
/** For a grown wolf longer than a bola holds, so every meal takes another throw. */
const hungryAfter = (e) => (e.typeId === MAMMOTH || isYoung(e) ? 400 : 240);
const growsIn = (e) => (e.typeId === MAMMOTH ? 72000 : 48000);

/** Set by beasts.js: the herd goes for somebody. */
let charge = () => {};
export const onCharge = (run) => (charge = run);
/** Whether its herd is after somebody. */
let angry = () => false;
export const onAngry = (run) => (angry = run);

/** Why it takes nothing from this person as things are. */
function refuses(e, p) {
  const near = (range) => e.dimension.getEntities({ type: e.typeId, location: e.location, maxDistance: range }).filter((o) => o.id !== e.id && !isTame(o) && !isYoung(o));
  if (e.typeId === CAT) return isTangled(e) ? undefined : "It will not let you near. Tangle it with a bola first";
  if (e.typeId === WOLF) {
    if (near(PACK).length) return "Not while its pack is near";
    return isYoung(e) || isTangled(e) ? undefined : "It will not let you near. Tangle it with a bola first";
  }
  if (!isYoung(e)) return "Too old to be tamed. Only a calf gets used to people";
  const mother = near(WATCH)[0];
  if (mother) {
    charge(mother, p);
    return "The herd saw you! Lure the calf away from it first";
  }
  return angry(e) ? "It is too upset to eat" : undefined;
}

export function tame(e, p) {
  e.setDynamicProperty("ls:hand", p.id);
  e.setDynamicProperty("ls:trust", undefined);
  if (isYoung(e)) e.setDynamicProperty("ls:grows", growsIn(e));
  e.removeTag("ls_wild");
  e.addTag("ls_tame");
  free(e);
  e.triggerEvent("ls:win");
  later(1, () => {
    if (!e.isValid || !p.isValid) return;
    e.getComponent("minecraft:tameable")?.tame(p);
    e.triggerEvent("ls:tamed");
    if (e.typeId === CAT) e.triggerEvent("ls:run");
    e.triggerEvent(isYoung(e) ? "ls:tame_young" : "ls:tame_grown");
    later(2, () => e.isValid && e.getComponent("minecraft:health").resetToMaxValue());
  });
}

function feed(e, p) {
  if (isTame(e)) {
    if (isYoung(e)) e.setDynamicProperty("ls:grows", Math.max(1, get(e, "ls:grows") - MEAL));
    else if (!heal(e, 0.001)) return;
    heal(e, 6);
    show(e, "minecraft:villager_happy");
  } else {
    let trust = get(e, "ls:trust");
    const why = refuses(e, p) ?? (trust && now.food - get(e, "ls:ate") < hungryAfter(e) ? "Not hungry yet. Wait a little" : undefined);
    if (why) return say(p, why);
    // It has to be the same hand every time.
    if (ownerOf(e) !== p.id) trust = 0;
    trust++;
    e.setDynamicProperty("ls:hand", p.id);
    e.setDynamicProperty("ls:trust", trust);
    e.setDynamicProperty("ls:ate", now.food);
    if (trust >= meals(e)) {
      say(p, isYoung(e) ? `${called(e)} is yours now. Feed it and it grows faster` : `${called(e)} is yours now`);
      show(e, "minecraft:heart_particle");
      tame(e, p);
    } else {
      say(p, `Trust ${trust} of ${meals(e)}`);
      show(e, "minecraft:villager_happy");
    }
  }
  e.dimension.playSound("random.eat", e.location, { pitch: 0.8 });
  pay(p);
}

/** What the beast tamer has to know. */
export const eats = (e, id) => (e.typeId === MAMMOTH ? GREENS : MEAT).has(id);
export function wantsCare(e) {
  const h = e.getComponent("minecraft:health");
  return KINDS.includes(e.typeId) && isTame(e) && ((isYoung(e) && !!get(e, "ls:grows")) || h.currentValue < h.effectiveMax);
}
export function cared(e) {
  if (isYoung(e)) e.setDynamicProperty("ls:grows", Math.max(1, get(e, "ls:grows") - MEAL));
  heal(e, 6);
  show(e, "minecraft:villager_happy");
  e.dimension.playSound("random.eat", e.location, { pitch: 0.8 });
}

/** Follow me, or guard this place. */
export function order(e, stay) {
  e.setDynamicProperty("ls:post", stay ? e.location : undefined);
  e.setDynamicProperty("ls:idle", undefined);
  e.triggerEvent(stay ? (isYoung(e) ? "ls:wait" : "ls:guard") : "ls:follow");
}

/** A click on one of them. Whether it was ours. */
export function touched({ player: p, target: e, itemStack }) {
  if (!KINDS.includes(e.typeId)) return false;
  const id = itemStack?.typeId, sneaking = p.isSneaking;
  let what;
  if (eats(e, id)) what = () => feed(e, p);
  else if (isTame(e)) {
    const big = e.typeId === CAT || (e.typeId === MAMMOTH && !isYoung(e));
    const wears = e.typeId === CAT && id === "minecraft:chest" ? undefined : { "minecraft:chest": ["ls:packed", "ls:pack", "mob.horse.armor"], "minecraft:saddle": ["ls:saddled", "ls:saddle", "mob.horse.leather"] }[id];
    if (big && wears && !e.getProperty(wears[0]))
      what = () => {
        if (e.getProperty(wears[0])) return;
        e.triggerEvent(wears[1]);
        e.dimension.playSound(wears[2], e.location, { pitch: 0.8 });
        pay(p);
      };
    // Its chest and its back are the game's own business.
    else if (big && ((sneaking && e.getProperty("ls:packed")) || (!sneaking && e.getProperty("ls:saddled")))) return false;
    else if (!id && ownerOf(e) === p.id)
      what = () => {
        const stay = !e.getDynamicProperty("ls:post");
        order(e, stay);
        say(p, stay ? `${called(e)} guards this place` : `${called(e)} follows you`);
      };
  }
  if (!what) return false;
  later(0, () => p.isValid && e.isValid && what());
  return true;
}

/** Whoever hurts one that is not tame yet has to start all over. */
export function hurt(e, by) {
  if (isTame(e) || !get(e, "ls:trust")) return;
  e.setDynamicProperty("ls:trust", undefined);
  show(e, "minecraft:villager_angry");
  const p = world.getAllPlayers().find((q) => q.id === ownerOf(e));
  if (p && by?.id === p.id) say(p, "You hurt it. It does not trust you any more");
}

export function growUp(e) {
  e.setDynamicProperty("ls:grows", undefined);
  e.triggerEvent("ls:grown");
  if (isTame(e)) e.triggerEvent("ls:tame_grown");
  if (e.getDynamicProperty("ls:post")) e.triggerEvent("ls:guard");
  later(2, () => e.isValid && e.getComponent("minecraft:health").resetToMaxValue());
  show(e, "minecraft:villager_happy");
}

/** Called twice a second for each of them. */
export function think(e, t) {
  if (!isTame(e)) {
    if (get(e, "ls:trust") && now.food - get(e, "ls:ate") > FORGETS) e.setDynamicProperty("ls:trust", undefined);
    return;
  }
  const grows = get(e, "ls:grows");
  if (isYoung(e) && grows) {
    if (grows <= 10) growUp(e);
    else e.setDynamicProperty("ls:grows", grows - 10);
  }
  if (t % 80 < 10) heal(e, 1);
  const post = e.getDynamicProperty("ls:post"), ridden = riderOf(e);
  if (!post || ridden) return rest(e, false);
  // The game does not say whom it is after.
  const off = far(post, e.location), prey = intruder(e, post);
  // Back to its place once nobody is left to chase, or when it went too far.
  if (off > 2.5 && (!prey || off > POST * 2)) {
    const idle = get(e, "ls:idle") + 1;
    e.setDynamicProperty("ls:idle", idle);
    if (idle < 6) return rest(e, false);
    e.teleport(post);
    if (prey) e.triggerEvent("ls:guard");
  }
  e.setDynamicProperty("ls:idle", undefined);
  rest(e, !prey && off <= 2.5);
}

/** A monster near the place it guards. */
function intruder(e, post) {
  if (isYoung(e)) return undefined;
  return e.dimension.getEntities({ location: post, maxDistance: POST, families: ["monster"], excludeFamilies: ["ls_tame", "creeper"], closest: 1 })[0];
}

/** Lies down at its post, or gets up. */
function rest(e, on) {
  if (e.getProperty("ls:rests") !== on) e.triggerEvent(on ? "ls:lie" : "ls:rise");
}

export function died(e) {
  try {
    if (!KINDS.includes(e?.typeId)) return;
    if (!isTame(e)) return;
    const at = e.location;
    if (e.getProperty("ls:packed")) e.dimension.spawnItem(new ItemStack("minecraft:chest"), at);
    if (e.getProperty("ls:saddled")) e.dimension.spawnItem(new ItemStack("minecraft:saddle"), at);
    world.getAllPlayers().find((p) => p.id === ownerOf(e))?.sendMessage(`${called(e)} died`);
  } catch (err) {
    /* gone already */
  }
}

// ---------------------------------------------------------------- riding

const riderOf = (e) => e.getComponent("minecraft:rideable")?.getRiders().find((r) => r?.typeId === "minecraft:player");
const mountOf = (p) => {
  const m = p.getComponent("minecraft:riding")?.entityRidingOn;
  return m?.isValid && (m.typeId === MAMMOTH || m.typeId === CAT) ? m : undefined;
};
/** Who sits on which one, since when, and when it throws them off or may strike again. */
const rides = new Map();

/** Throws its rider off, until it has got used to being ridden. */
export function buck(e, p) {
  const thrown = get(e, "ls:thrown");
  if (thrown >= THROWS) {
    e.triggerEvent("ls:break_in");
    show(e, "minecraft:heart_particle");
    say(p, `${called(e)} lets you ride it now`);
    return;
  }
  e.setDynamicProperty("ls:thrown", thrown + 1);
  show(e, "minecraft:villager_angry");
  e.dimension.playSound("ls.beast.trumpet", e.location, { volume: 2 });
  e.getComponent("minecraft:rideable").ejectRider(p);
  const way = Math.random() * Math.PI * 2;
  later(1, () => {
    if (!p.isValid) return;
    p.applyKnockback({ x: Math.cos(way) * 1.6, z: Math.sin(way) * 1.6 }, 0.7);
    p.applyDamage(2);
  });
  say(p, "It threw you off! Try again");
}

const cell = ({ x, y, z }) => ({ x: Math.floor(x), y: Math.floor(y), z: Math.floor(z) });
const mayBuild = (p) => !["Adventure", "Spectator"].includes(p.getGameMode());

/** Swings its tusks at whatever stands in front of it. Trees that are not too big come down. */
export function strike(e, p) {
  const { x, y, z } = e.location, turn = (e.getRotation().y * Math.PI) / 180, dx = -Math.sin(turn), dz = Math.cos(turn), dim = e.dimension;
  dim.playSound("mob.ravager.bite", e.location, { volume: 1.5, pitch: 0.8 });
  const at = { x: x + dx * 2.6, y: y + 1, z: z + dz * 2.6 };
  for (const o of dim.getEntities({ location: at, maxDistance: 2.4, excludeFamilies: ["inanimate"], excludeTypes: ["minecraft:item", "minecraft:xp_orb"] })) {
    if (o.id === e.id || o.id === p.id || (isTameKind(o) && ownerOf(o) === ownerOf(e)) || !o.getComponent("minecraft:health")) continue;
    if (o.applyDamage(12, { cause: "entityAttack", damagingEntity: p })) {
      try {
        o.applyKnockback({ x: dx * 1.6, z: dz * 1.6 }, 0.45);
      } catch (err) {
        /* some cannot be pushed */
      }
    }
  }
  if (!mayBuild(p)) return;
  const seen = new Set();
  for (let up = 0; up < 2; up++) for (let out = 1; out < 4.4; out += 0.7) for (const side of [0, 0.7, -0.7, 1.3, -1.3]) {
    const c = cell({ x: x + dx * out - dz * side, y: y + up + 0.2, z: z + dz * out + dx * side }), key = `${c.x},${c.y},${c.z}`;
    if (seen.has(key)) continue;
    seen.add(key);
    if (Timber.push(p, dim, c)) return;
  }
}

/** Shoves its way through the leaves of trees. */
function shove(e) {
  const { x, y, z } = cell(e.location);
  let found;
  try {
    found = e.dimension.getBlocks(new BlockVolume({ x: x - 2, y, z: z - 2 }, { x: x + 2, y: y + 4, z: z + 2 }), { includeTypes: LEAVES }, true);
  } catch (err) {
    return;
  }
  for (const at of found.getBlockLocationIterator()) {
    if (e.dimension.getBlock(at)?.permutation.getState("persistent_bit")) continue;
    e.dimension.runCommand(`setblock ${at.x} ${at.y} ${at.z} air destroy`);
  }
}

world.afterEvents.playerButtonInput.subscribe(({ player, button, newButtonState }) => {
  if (button !== InputButton.Jump || newButtonState !== ButtonState.Pressed) return;
  const e = mountOf(player), ride = rides.get(player.id);
  if (!e || !ride || !e.getProperty("ls:broken") || system.currentTick < ride.next) return;
  if (e.typeId === CAT) return leap(e, player, ride);
  ride.next = system.currentTick + STRIKE;
  strike(e, player);
});

/** It leaps where its rider looks, and whatever it lands on gets its teeth. */
export function leap(e, p, ride) {
  if (!e.isOnGround) return;
  ride.next = system.currentTick + STRIKE;
  const turn = (p.getRotation().y * Math.PI) / 180;
  e.applyImpulse({ x: -Math.sin(turn) * 1.1, y: 0.55, z: Math.cos(turn) * 1.1 });
  e.dimension.playSound("ls.beast.roar", e.location, { volume: 1.2 });
  const hit = new Set();
  for (let i = 3; i < 24; i += 2) later(i, () => {
    if (!e.isValid || !p.isValid || (i > 5 && e.isOnGround)) return;
    for (const o of e.dimension.getEntities({ location: e.location, maxDistance: 2.6, families: ["monster"], excludeTags: ["ls_tame"] })) if (!hit.has(o.id) && hit.add(o.id)) o.applyDamage(9, { cause: "entityAttack", damagingEntity: p });
  });
}

export function tick() {
  const t = system.currentTick;
  if (t % 200 === 0) for (const [id, until] of tangled) if (until < t) tangled.delete(id);
  if (t % 4) return;
  for (const p of world.getAllPlayers()) {
    const e = mountOf(p);
    let ride = rides.get(p.id);
    if (!e) {
      if (ride) {
        rides.delete(p.id);
        // Where its rider gets off, it stays.
        if (ride.e.isValid && ride.e.getProperty("ls:broken")) order(ride.e, true);
      }
      continue;
    }
    if (!ride) rides.set(p.id, (ride = { e, next: 0, buck: t + 30 + W.rnd(40), at: e.location }));
    if (!e.getProperty("ls:broken")) {
      if (t >= ride.buck) {
        ride.buck = t + 60;
        buck(e, p);
      }
      continue;
    }
    if (e.typeId === MAMMOTH && mayBuild(p) && far(ride.at, e.location) > 0.1) shove(e);
    ride.at = e.location;
  }
}
