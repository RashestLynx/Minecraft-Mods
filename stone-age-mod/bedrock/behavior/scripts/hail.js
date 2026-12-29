import { EquipmentSlot, GameMode, system } from "@minecraft/server";
import { now } from "./clock.js";
import * as W from "./world.js";
import { players, awake } from "./engine.js";
import { underRoof } from "./warmth.js";

/** Hail hurts whoever is out in it without a helmet, and beats down crops. A roof keeps it off, and so does glass. */
/** It never takes the last two hearts. */
const SPARES = 4;

/** It hails only where it rains. */
export const falls = (x, y, z) => now.clock.hail && now.storm && (W.climate(x, y, z) & 3) === 1 && !now.clock.freezing(y);

export function tick() {
  if (!now.clock.hail) return;
  if (system.currentTick % 40 === 0) for (const p of players()) pelt(p);
  // One column of every chunk now and then: by the end most crops in the open have lost a stage.
  for (const id of awake) {
    if (W.rnd(8)) continue;
    const [cx, cz] = id.split(",").map(Number);
    beat(cx * 16 + W.rnd(16), cz * 16 + W.rnd(16));
  }
}

export function pelt(p) {
  const mode = p.getGameMode(), { x, y, z } = p.getHeadLocation();
  if (mode === GameMode.Creative || mode === GameMode.Spectator || !falls(Math.floor(x), Math.floor(y), Math.floor(z)) || underRoof(p)) return;
  if (p.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Head)) return;
  if ((p.getComponent("minecraft:health")?.currentValue ?? 0) > SPARES) p.applyDamage(1);
}

export function beat(x, z) {
  const c = W.col(x, z), y = c.g;
  if (c.g !== c.bare || !falls(x, y, z)) return;
  const b = W.block(x, y, z), n = b && W.isCrop(b.typeId) ? b.permutation.getState("growth") : 0;
  if (n > 0) b.setPermutation(b.permutation.withState("growth", n - 1));
}
