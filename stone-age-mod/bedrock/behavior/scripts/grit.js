import { EquipmentSlot, GameMode, system } from "@minecraft/server";
import { now } from "./clock.js";
import * as W from "./world.js";
import { players } from "./engine.js";
import { underRoof } from "./warmth.js";

/** What a sandstorm does to whoever is out in it: it scours bare skin and slows you down. Clothes keep it off, and goggles keep it out of your eyes. */
const GOGGLES = "ls:desert_helmet", PROOF = /^ls:desert_/;
/** How much of the skin each piece covers. Clothes that are not made for it keep out half of the sand. */
const SKIN = [[EquipmentSlot.Head, 0.25], [EquipmentSlot.Chest, 0.35], [EquipmentSlot.Legs, 0.25], [EquipmentSlot.Feet, 0.15]];
/** Seconds from one half heart to the next, with nothing on in the thick of it. It never takes the last three hearts. */
const HURTS = 6, SPARES = 6, EVERY = 10;
/** How far it is to the next half heart, 0 to 1. Only there while a sandstorm blows. */
const wore = new Map();

const worn = (p, slot) => p.getComponent("minecraft:equippable")?.getEquipment(slot)?.typeId ?? "";
export const goggles = (p) => worn(p, EquipmentSlot.Head) === GOGGLES;

/** How much of the sand gets through to the skin, 0 to 1. */
export function bare(p) {
  let bare = 0;
  for (const [slot, much] of SKIN) {
    const id = worn(p, slot);
    bare += PROOF.test(id) ? 0 : id ? much / 2 : much;
  }
  return bare;
}

/** How thick the sand flies around somebody. Any roof keeps it off, glass too. */
export function around(p) {
  if (!now.clock.dust || p.isInWater || underRoof(p)) return 0;
  const { x, y, z } = p.getHeadLocation();
  return W.climate(Math.floor(x), Math.floor(y), Math.floor(z)) & W.SANDY ? now.clock.dust : 0;
}

export function tick() {
  if (system.currentTick % EVERY) return;
  if (!now.clock.sandstorm) return wore.clear();
  for (const p of players()) {
    const mode = p.getGameMode();
    if (mode === GameMode.Creative || mode === GameMode.Spectator) continue;
    const dust = around(p);
    if (dust < 0.35) continue;
    if (!wore.has(p.id) && !goggles(p)) p.onScreenDisplay.setActionBar("Sand stings and gets in your eyes! Goggles and desert clothes keep it out");
    const skin = bare(p);
    if (skin > 0.4) p.addEffect("slowness", 30, { amplifier: 0, showParticles: false });
    let far = (wore.get(p.id) ?? 0) + (dust * skin * EVERY) / (HURTS * 20);
    if (far >= 1) {
      far = 0;
      if ((p.getComponent("minecraft:health")?.currentValue ?? 0) > SPARES) p.applyDamage(1);
    }
    wore.set(p.id, far);
  }
}
