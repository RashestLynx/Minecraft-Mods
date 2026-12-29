import { world, system, Difficulty } from "@minecraft/server";
import { config } from "./config.js";
import { later } from "./later.js";
import * as Warmth from "./warmth.js";
import { WORDS } from "./campwords.js";

/**
 * What a fight, a fall or the cold leaves behind, and what heals it. The game has no effects of ours, so each wound is a
 * time that runs with its player, and the game's own effects do the rest.
 */
const LASTS = { bleeding: 900, broken_leg: 7200, infection: 12000, fever: 4800 };
const NAMES = Object.keys(LASTS);
const CUTS = 4, BREAKS = 6, DIRTY = 0.45;
/** Seconds without any warmth until fingers freeze, until more does, and until a fever comes. */
const NIPS = 25, BITES = 80, CHILLS = 45;
/** What each thing heals, and how much health it gives back. */
export const CARE = { "ls:leaf_bandage": [2, ["bleeding"]], "ls:splint": [0, ["broken_leg"]], "ls:herb_medicine": [4, ["infection", "fever"]],
  "flintfall:herb_poultice": [0, ["bleeding"]], "flintfall:linen_bandage": [0, ["bleeding", "infection"]], "flintfall:strong_bandage": [0, ["bleeding", "infection"]] };
/** What the game's own effects show of each. */
const LOOKS = { broken_leg: [["slowness", 1]], infection: [["weakness", 0]], fever: [["slowness", 0], ["mining_fatigue", 0]] };

const people = new Map();
/** Ticks left of each wound, cold: seconds without warmth or, below zero, by a fire since, and frost: how many times two hearts are frozen off. */
function of(p) {
  let me = people.get(p.id);
  if (me) return me;
  try {
    me = JSON.parse(p.getDynamicProperty("ls:wounds") ?? "{}");
  } catch (e) {
    me = {};
  }
  people.set(p.id, me);
  return me;
}
const save = (p) => {
  const me = of(p);
  p.setDynamicProperty("ls:wounds", Object.values(me).some(Boolean) ? JSON.stringify(me) : undefined);
};
const bar = (p, key) => p.onScreenDisplay.setActionBar(WORDS.wound[key]);
const on = (p) => config.wounds && !/Creative|Spectator/.test(p.getGameMode()) && world.getDifficulty() !== Difficulty.Peaceful;
const health = (p) => p.getComponent("minecraft:health");

export const has = (p, what) => (of(p)[what] ?? 0) > 0;
export const any = (p) => NAMES.some((n) => has(p, n));

export function hurt(p, what) {
  const me = of(p), first = !has(p, what);
  if (what === "bleeding" && !first) me.deep = true;
  me[what] = LASTS[what];
  save(p);
  show(p, me);
  if (!first) return;
  if (what === "broken_leg") p.dimension.playSound("block.turtle_egg.crack", p.location, { pitch: 0.6 });
  bar(p, what);
}

export function cure(p, what = NAMES) {
  const me = of(p);
  for (const n of what) {
    if (n === "bleeding") delete me.deep;
    if (me[n]) for (const [e] of LOOKS[n] ?? []) p.removeEffect(e);
    delete me[n];
  }
  save(p);
  show(p, me);
}

function show(p, me) {
  for (const n of NAMES) if (me[n] > 0) for (const [e, amplifier] of LOOKS[n] ?? []) if ((p.getEffect(e)?.amplifier ?? -1) <= amplifier) p.addEffect(e, 60, { amplifier, showParticles: false });
}

/** What a blow of this strength does besides hurting. */
export function blow(p, cause, damage, by) {
  const luck = Math.random();
  if (cause === "fall") {
    if (damage >= BREAKS && luck < (damage - BREAKS + 2) * 0.12) hurt(p, "broken_leg");
  } else if (by && (cause === "entityAttack" || cause === "projectile") && damage >= CUTS && luck < Math.min(0.6, 0.15 + (damage - CUTS) * 0.08)) hurt(p, "bleeding");
}
export function struck({ hurtEntity: p, damage, damageSource }) {
  if (p?.typeId === "minecraft:player" && p.isValid && on(p) && health(p).currentValue > 0) blow(p, damageSource.cause, damage, damageSource.damagingEntity);
}
export function died(p) {
  if (p?.typeId !== "minecraft:player") return;
  people.set(p.id, {});
  p.setDynamicProperty("ls:wounds", undefined);
}
export const left = (id) => people.delete(id);

/** Takes a little health, but never the last of it, except where life is hard. */
function drain(p, stops) {
  if (health(p).currentValue > stops || (stops < 3 && world.getDifficulty() === Difficulty.Hard)) p.applyDamage(1, { cause: "override" });
}

/** Once a second for everybody. */
export function second(p) {
  const me = of(p), n = Math.floor(system.currentTick / 20);
  if (!on(p)) return;
  if (me.bleeding > 0) {
    if (n % (me.deep ? 2 : 4) === 0) {
      drain(p, 2);
      const { x, y, z } = p.location;
      for (let i = 0; i < 4; i++) p.dimension.spawnParticle("minecraft:redstone_ore_dust_particle", { x: x + (Math.random() - 0.5) * 0.5, y: y + 0.6 + Math.random() * 0.6, z: z + (Math.random() - 0.5) * 0.5 });
    }
    if (me.bleeding <= 20) {
      // Nobody put anything on it.
      delete me.bleeding;
      delete me.deep;
      if (Math.random() < DIRTY) hurt(p, "infection");
    }
  }
  if (me.infection > 0 && n % 12 === 0) drain(p, 6);
  if (me.fever > 0) {
    const tired = p.getComponent("minecraft:player.exhaustion");
    if (tired) tired.setCurrentValue(Math.min(tired.effectiveMax, tired.currentValue + 0.17));
  }
  let some = false;
  for (const k of NAMES) if (me[k] > 0) (me[k] -= 20) > 0 ? (some = true) : delete me[k];
  if (some) {
    show(p, me);
    // The game shows no signs of ours, so now and then it says what is wrong.
    if (n % 15 === 0 && Warmth.leftOf(p) >= 1) bar(p, NAMES.find((k) => me[k] > 0));
  }
  freeze(p, me);
  if (n % 5 === 0) save(p);
}

function freeze(p, me) {
  if (Warmth.leftOf(p) <= 0 && Warmth.isOut(p)) {
    me.cold = Math.max(0, me.cold ?? 0) + 1;
    if (me.cold === NIPS || me.cold === BITES) bite(p, me.cold === NIPS ? 1 : 2);
    if (me.cold === CHILLS && !has(p, "fever")) hurt(p, "fever");
  } else if (me.frost) {
    // Warm hands come back slowly.
    if (Warmth.leftOf(p) >= 1 && Warmth.byFire(p)) {
      me.cold = Math.min(0, me.cold ?? 0) - 1;
      if (me.cold <= -10) {
        delete me.frost;
        delete me.cold;
        bar(p, "thawed");
      }
    }
  } else delete me.cold;
  // Hearts cannot be taken away here, so the frozen ones do not fill up.
  const h = health(p);
  if (me.frost && h.currentValue > h.effectiveMax - 4 * me.frost) h.setCurrentValue(h.effectiveMax - 4 * me.frost);
}
export function bite(p, how) {
  of(p).frost = how;
  bar(p, "frostbite");
  save(p);
}

function pay(p, id) {
  if (p.getGameMode() === "Creative") return;
  const bag = p.getComponent("minecraft:inventory").container, s = bag.getItem(p.selectedSlotIndex);
  if (s?.typeId !== id) return;
  if (s.amount > 1) {
    s.amount--;
    bag.setItem(p.selectedSlotIndex, s);
  } else bag.setItem(p.selectedSlotIndex, undefined);
}

/** Something that heals, on yourself. */
export function used(p, item) {
  const c = CARE[item?.typeId];
  if (!c) return;
  if (item.typeId.startsWith("flintfall:")) return c[1].some((w) => has(p, w)) ? cure(p, c[1]) : undefined;
  if (treat(p, c)) pay(p, item.typeId);
  else bar(p, "nothing");
}
function treat(e, [heals, against]) {
  const h = health(e), player = e.typeId === "minecraft:player", sick = player && against.some((w) => has(e, w)), weak = heals > 0 && h.currentValue < h.effectiveMax;
  if (!sick && !weak) return false;
  if (player) cure(e, against);
  h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + heals));
  e.dimension.playSound("dig.cloth", e.location, { pitch: 1.2 });
  return true;
}
/** On somebody else. Whether it was ours. */
export function touched({ player: p, target: e, itemStack }) {
  const c = itemStack?.typeId.startsWith("ls:") && CARE[itemStack.typeId], h = c && health(e);
  if (!h || (e.matches({ families: ["monster"] }) && !e.hasTag("ls_tame"))) return false;
  const player = e.typeId === "minecraft:player";
  if (!(player && c[1].some((w) => has(e, w))) && !(c[0] > 0 && h.currentValue < h.effectiveMax)) return false;
  later(0, () => {
    if (!p.isValid || !e.isValid || !treat(e, c)) return;
    pay(p, itemStack.typeId);
    const { x, y, z } = e.location;
    for (let i = 0; i < 3; i++) e.dimension.spawnParticle("minecraft:heart_particle", { x: x + Math.random() - 0.5, y: y + 1.6, z: z + Math.random() - 0.5 });
  });
  return true;
}

export function tick() {
  if (system.currentTick % 20 === 7) for (const p of world.getAllPlayers()) second(p);
}
