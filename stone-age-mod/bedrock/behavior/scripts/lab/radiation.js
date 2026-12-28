import { world, system, EntityDamageCause, EquipmentSlot } from "@minecraft/server";
import { fallout } from "./nukes.js";
import { reactor } from "./machine.js";
import { look } from "./elements.js";
import { RADIOACTIVE } from "./table.js";
import { later } from "../later.js";

/** Builds up in whoever stands where a nuke went off, next to a running reactor, or carries what is strongly radioactive. */
const DOSE = "ls:dose", GEIGER = "ls:geiger_counter";
const SUIT = [["Head", "ls:gas_mask"], ["Chest", "ls:hazmat_suit"], ["Legs", "ls:hazmat_pants"], ["Feet", "ls:hazmat_boots"]];
/** Taken in per second: in the middle of a fresh crater, beside a reactor, and from each kind of thing carried. */
const CRATER = 6, REACTOR = 1.5, CARRIED = 0.25, BESIDE = 4;
/** Lost again per second away from it all. */
const HEALS = 0.5;
const told = new Set(), WORDS = ["none", "low", "high", "deadly"];

/** What somebody has taken in, 0 to 100. */
export const dose = (p) => p.getDynamicProperty(DOSE) ?? 0;
export const heal = (p, by) => p.setDynamicProperty(DOSE, Math.max(0, dose(p) - by) || undefined);

/** How much gets through: nothing with mask, suit, pants and boots on. */
export function exposed(p) {
  const worn = p.getComponent("minecraft:equippable");
  return 1 - SUIT.filter(([slot, id]) => worn?.getEquipment(EquipmentSlot[slot])?.typeId === id).length / 4;
}

/** How strong it is at a place, per second. */
export function around(dim, at) {
  const d = reactor(dim, at), r = CRATER * fallout(dim, at);
  return d < BESIDE ? r + REACTOR * (1.2 - d / BESIDE) : r;
}

export function tick() {
  const t = system.currentTick % 20;
  world.getPlayers().forEach((p, i) => i % 20 === t && p.isValid && second(p));
}

/** One second of somebody's life. */
export function second(p) {
  const mode = p.getGameMode();
  if (mode === "Spectator") return;
  const c = p.getComponent("minecraft:inventory")?.container, has = new Set();
  for (let i = 0; c && i < c.size; i++) if (!c.isSlotEmpty?.(i)) has.add(c.getItem(i)?.typeId);
  has.delete(undefined);
  look(p, has);
  if ((p.getComponent("minecraft:health")?.currentValue ?? 1) <= 0) return void heal(p, 100);
  const { x, y, z } = p.location, here = around(p.dimension, { x, y: y + 1, z });
  const carried = Math.min(1, [...has].filter((id) => RADIOACTIVE.has(id)).length * CARRIED), was = dose(p);
  let now = 0;
  if (mode !== "Creative") {
    const into = (here + carried) * exposed(p);
    now = Math.min(100, Math.max(0, into > 0.02 ? was + into : was - HEALS));
    if (into > 0.02 && !told.has(p.id)) {
      told.add(p.id);
      p.sendMessage(here > 0.02 ? "You are being irradiated. Get away, or wear a Gas Mask and a full Hazmat Suit. Medicine helps." : "You carry something radioactive. Store it in a chest, or wear a Gas Mask and a full Hazmat Suit.");
    }
  }
  if (now !== was) p.setDynamicProperty(DOSE, now || undefined);
  const sick = (name, amplifier = 0) => p.addEffect(name, 60, { amplifier, showParticles: false });
  if (now >= 30) {
    sick("weakness");
    sick("hunger", now >= 60 ? 1 : 0);
  }
  if (now >= 60) sick("slowness");
  // Below 90 it leaves you half a heart. Above it does not.
  if (now >= 90) sick("wither", 1);
  else if (now >= 60 && Math.floor(system.currentTick / 20) % 4 === 0 && p.getComponent("minecraft:health").currentValue > 1) p.applyDamage(1, { cause: EntityDamageCause.magic });
  const worn = p.getComponent("minecraft:equippable");
  if (worn?.getEquipment(EquipmentSlot.Mainhand)?.typeId === GEIGER || worn?.getEquipment(EquipmentSlot.Offhand)?.typeId === GEIGER) geiger(p, here + carried, now);
}

function geiger(p, r, now) {
  const how = r <= 0.02 ? 0 : r < 0.6 ? 1 : r < 2.5 ? 2 : 3;
  p.onScreenDisplay.setActionBar(`Radiation here: ${["§a", "§e", "§6", "§c"][how]}${WORDS[how]}§r. In your body: ${Math.round(now)}%`);
  for (let i = 0; i < how * how; i++) later(1 + Math.floor(Math.random() * 19), () => p.isValid && p.dimension.playSound("random.click", p.location, { volume: 0.25, pitch: 2 }));
}
