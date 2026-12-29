import { world, system, EquipmentSlot } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { config } from "../config.js";
import { T, say, tell, free, held, use, stack, drop } from "./store.js";
import { GROUPS, ROLE } from "./words.js";
import { filling } from "./work.js";
import * as Wilds from "./wilds.js";

/** What somebody eats, who they were, and how steady their mind is. */
export const FOODS = ["fruit", "vegetable", "grain", "protein", "dairy"], CLASSES = ["commoner", "hunter", "scavenger", "tinkerer", "guardian", "tailor"];
const DIET = "flintfall:diet", CLASS = "flintfall:class", STEADY = "flintfall:steady", MET = "flintfall:met";

export const diet = (p) => JSON.parse(p.getDynamicProperty(DIET) ?? "[0,0,0,0,0]");
const setDiet = (p, d) => p.setDynamicProperty(DIET, JSON.stringify(d.map((n) => Math.round(n * 10) / 10)));
export const role = (p) => p.getDynamicProperty(CLASS) ?? "";
export const steady = (p) => p.getDynamicProperty(STEADY) ?? 1000;
export const setSteady = (p, n) => p.setDynamicProperty(STEADY, Math.max(0, Math.min(1000, n)));

export function ate(p, item) {
  if (!config.diet || !item) return;
  const m = item.typeId === "flintfall:meal" && item.getDynamicProperty("ff:meal"), mix = m && JSON.parse(m)[2], of = mix ? FOODS.filter((g) => mix.includes(g[0]) || (g === "protein" && mix.includes("e"))) : FOODS.filter((g) => GROUPS[`diet/${g}`]?.includes(item.typeId));
  if (!of.length) return;
  const n = m ? JSON.parse(m)[0] : filling(item)?.[0] ?? 2, d = diet(p);
  for (const g of of) d[FOODS.indexOf(g)] = Math.min(100, d[FOODS.indexOf(g)] + ((n * 2.2) / of.length) * (of.length > 1 ? 1.5 : 1));
  setDiet(p, d);
  refresh(p);
}
/** Up to a heart for each kind of food, and what comes with who they were. The game only knows whole pairs of hearts. */
const extra = (p) => (config.diet ? diet(p).reduce((a, n) => a + n / 50, 0) : 0) + ({ guardian: 4, scavenger: -2, tinkerer: -2, tailor: -2 }[role(p)] ?? 0);
export function refresh(p) {
  const n = Math.floor(extra(p) / 4), was = p.getEffect("health_boost");
  if (n > 0) {
    if (!was || was.amplifier !== n - 1 || was.duration < 1200) p.addEffect("health_boost", 12000, { amplifier: n - 1, showParticles: false });
  } else if (was && was.duration <= 12000 && p.getDynamicProperty("flintfall:boost")) p.removeEffect("health_boost");
  p.setDynamicProperty("flintfall:boost", n > 0 || undefined);
  const m = p.getComponent("minecraft:movement"), want = /hunter|tinkerer/.test(role(p)) ? 0.11 : 0.1;
  if (m && Math.abs(m.defaultValue - 0.1) < 0.001 && (want > 0.1 || p.getDynamicProperty("flintfall:quick"))) m.setCurrentValue(want);
  p.setDynamicProperty("flintfall:quick", want > 0.1 || undefined);
}

export function choose(p, c, force = false) {
  if (!CLASSES.includes(c) || (!force && role(p))) return false;
  p.setDynamicProperty(CLASS, c);
  refresh(p);
  p.sendMessage(`§6${T("class_set", ROLE[c])}`);
  return true;
}
export async function pickClass(p) {
  if (role(p)) return say(p, "class_done");
  const f = new ActionFormData().title(T("class_pick")).body("You choose once. It cannot be changed later.");
  for (const c of CLASSES) f.button(`${ROLE[c]}\n§8${ROLE[`${c}.info`]}`);
  const { selection } = await f.show(p);
  if (selection !== undefined) choose(p, CLASSES[selection]);
}
export function spawned(p, first) {
  if (first) {
    refresh(p);
    if (p.getDynamicProperty(MET)) return;
    p.setDynamicProperty(MET, true);
    // Said while the world still opens, the game shows it twice.
    system.runTimeout(() => {
      if (!p.isValid) return;
      p.sendMessage(`§e${T("welcome")} Type /handbook to read it.`);
      if (!role(p)) p.sendMessage(`§6${T("class_pick")} Type /class to choose.`);
    }, 100);
    return;
  }
  // Dying costs half of what was eaten, and leaves them a little unsteady.
  setDiet(p, diet(p).map((n) => n / 2));
  if (config.steadiness) setSteady(p, 700);
  refresh(p);
}

export const report = (p) => [`You: ${ROLE[role(p)] ?? "nobody yet, type /class"}`, ...FOODS.map((g, i) => `${g[0].toUpperCase()}${g.slice(1)}: ${Math.round(diet(p)[i])}%`), `Steadiness: ${Math.round(steady(p) / 10)}%`].join("\n");

// ---------------------------------------------------------------- steadiness

/** Deep places, rifts and storms wear on the mind; open ground brings it back. */
export function drift(p) {
  const { x, y, z } = p.location, dim = p.dimension;
  if (dim.id !== "minecraft:overworld" || Wilds.warded(p.location)) return 4;
  let sky = false;
  try { sky = (dim.getTopmostBlock({ x: Math.floor(x), z: Math.floor(z) })?.y ?? -99) < y + 1; } catch (e) {}
  let d = sky || y > 50 ? 3 : y > 10 ? 0 : y > -20 ? -1 : -2;
  for (const r of dim.getEntities({ type: "flintfall:rift", location: p.location, maxDistance: 20 })) d -= Math.hypot(r.location.x - x, r.location.y - y, r.location.z - z) < 8 ? 8 : 4;
  return Wilds.storming() ? d - 4 : d;
}
export function tick() {
  const t = system.currentTick;
  if (t % 20 !== 11) return;
  for (const p of world.getAllPlayers()) {
    if (!p.isValid) continue;
    if (t % 1200 === 11) {
      if (config.diet) setDiet(p, diet(p).map((n) => Math.max(0, n - 1)));
      refresh(p);
    }
    if (!config.steadiness || !Wilds.mortal(p)) {
      if (steady(p) < 1000) setSteady(p, 1000);
      continue;
    }
    const d = drift(p), was = steady(p);
    if (d) setSteady(p, was + d);
    const n = steady(p), h = p.getComponent("minecraft:health")?.currentValue ?? 0;
    if (h <= 0) continue;
    if (d < 0 && n < 350 && was >= 350) say(p, "unsteady");
    else if (d < 0 && n < 900 && t % 60 === 11) tell(p, `Steadiness ${Math.round(n / 10)}%`);
    if (n < 250 && t % 400 === 11) {
      p.addEffect("nausea", 140, { showParticles: false });
      p.playSound("ambient.cave", { pitch: 0.6 });
    }
    if (n < 120 && t % 600 === 11 && !Wilds.peaceful()) Wilds.spawnNear(p);
    if (n === 0 && t % 100 === 11) p.applyDamage(2, { cause: "magic" });
  }
}

/** Held for a while: standing binds the place to wake up at, sneaking steadies. */
export function chrono(p) {
  if (held(p)?.typeId !== "flintfall:chrono_gear") return;
  if (p.isSneaking) {
    setSteady(p, steady(p) + 300);
    say(p, "steadied");
  } else {
    const { x, y, z } = p.location;
    p.setSpawnPoint({ dimension: p.dimension, x: Math.floor(x), y: Math.floor(y), z: Math.floor(z) });
    say(p, "bound");
  }
  use(p);
  p.dimension.playSound("respawn_anchor.set_spawn", p.location);
}

// ---------------------------------------------------------------- fighting

const RUST = (e) => e.matches({ families: [Wilds.RUSTY] }) || /^flintfall:(clatterling|watchlight|rust_mite)$/.test(e.typeId);
const SLOTS = [EquipmentSlot.Head, EquipmentSlot.Chest, EquipmentSlot.Legs, EquipmentSlot.Feet];
/** Before somebody is hurt: by how much. */
export function hurt(e) {
  const by = e.damageSource.damagingEntity, who = e.hurtEntity;
  if (who.typeId === "minecraft:player" && role(who) === "tailor" && Math.random() < 0.25) system.run(() => mend(who));
  if (by?.typeId !== "minecraft:player") return;
  const c = role(by), shot = !!e.damageSource.damagingProjectile || e.damageSource.cause === "projectile";
  let n = 1;
  if (!shot) n = { guardian: 1.3, hunter: 0.85, scavenger: 0.85, tinkerer: 0.85 }[c] ?? 1;
  else n = { hunter: 1.2, guardian: 0.85 }[c] ?? 1;
  if (c === "tinkerer" && RUST(who)) n *= 1.45;
  if (n !== 1) e.damage *= n;
}
/** A tailor's clothes last longer. */
function mend(p) {
  const eq = p.isValid && p.getComponent("minecraft:equippable");
  if (eq) for (const slot of SLOTS) {
    const s = eq.getEquipment(slot), d = s?.getComponent("minecraft:durability");
    if (!d?.damage) continue;
    d.damage--;
    eq.setEquipment(slot, s);
  }
}
export function died(e, by) {
  const p = by?.damagingEntity;
  if (p?.typeId === "minecraft:player" && RUST(e)) setSteady(p, steady(p) + (e.typeId === "flintfall:rust_warden" ? 1000 : 60));
}
/** A scavenger finds more in the ruins. */
export function broken(p, block, id) {
  if (id === "flintfall:cracked_vessel" && !free(p) && role(p) === "scavenger" && Math.random() < 0.4) drop(block.dimension, block.center(), stack("rusty_gear", 1 + Math.floor(Math.random() * 3)));
}
