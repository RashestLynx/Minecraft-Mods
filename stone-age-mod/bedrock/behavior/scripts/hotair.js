import { BlockVolume, EquipmentSlot, system } from "@minecraft/server";
import { now, clamp } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import { players } from "./engine.js";
import * as DryWinds from "./drywinds.js";

/** Air rises over lava and fire, and takes you with it on an elytra. */
const LOW = 30, HIGH = 64, WIDE = 3, FASTEST = 0.75, EVERY = 4, AROUND = 28, LOOKS = 12;
const HOT = ["minecraft:lava", "minecraft:flowing_lava", "minecraft:fire", "minecraft:soul_fire", "minecraft:magma", "minecraft:campfire", "minecraft:soul_campfire", W.FIRE];
const hot = new Set(HOT), seen = new Map();

const burns = (b) => !!b && hot.has(b.typeId) && !b.permutation.getState("extinguished");
export const reach = (heat) => LOW + (HIGH - LOW) * heat;

/** The first thing under this height, if it is hot. */
function source(x, y, z) {
  try {
    const b = W.dim.getBlockBelow({ x, y, z }, { includeLiquidBlocks: true, includePassableBlocks: true, maxDistance: HIGH });
    return burns(b) ? b.y : undefined;
  } catch (e) {
    return undefined;
  }
}

/** How strongly the air rises here, 0 to 1. */
export function lift({ x, y, z }) {
  const a = Math.floor(x), b = Math.floor(y), c = Math.floor(z);
  // One question for the whole box: there is nothing hot under most of a flight.
  try {
    if (!W.dim.containsBlock(new BlockVolume({ x: a - WIDE, y: Math.max(-64, b - HIGH), z: c - WIDE }, { x: a + WIDE, y: b, z: c + WIDE }), { includeTypes: HOT }, true)) return 0;
  } catch (e) {
    return 0;
  }
  let n = 0, high = 0;
  for (let dx = -WIDE; dx <= WIDE; dx++)
    for (let dz = -WIDE; dz <= WIDE; dz++) {
      if (dx * dx + dz * dz > WIDE * WIDE + 1) continue;
      const at = source(a + dx, b, c + dz);
      if (at === undefined) continue;
      n++;
      high += y - at;
    }
  if (!n) return 0;
  const heat = Math.min(1, 0.3 + 0.1 * n);
  return heat * clamp((reach(heat) - high / n) / 12, 0, 1);
}

function carry(p) {
  const by = Math.max(lift(p.location), DryWinds.lift(p.location));
  if (!by) return;
  const v = p.getVelocity(), up = Math.min(0.14 * EVERY * by, FASTEST * by - v.y);
  if (up <= 0) return;
  try {
    p.applyImpulse({ x: 0, y: up, z: 0 });
  } catch (e) {
    p.applyKnockback({ x: v.x, z: v.z }, v.y + up);
  }
}

export function tick() {
  if (!config.hotAir) return;
  const tick = system.currentTick;
  for (const p of players()) {
    if (p.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Chest)?.typeId !== "minecraft:elytra") continue;
    if (p.isGliding && tick % EVERY === 0) carry(p);
    show(p, tick);
  }
}

/** Shows where the air rises to those who can fly on it. */
function show(p, tick) {
  const { x, y, z } = p.location;
  for (let i = 0; i < LOOKS; i++) {
    const a = Math.floor(x + (Math.random() - 0.5) * 2 * AROUND), c = Math.floor(z + (Math.random() - 0.5) * 2 * AROUND), at = source(a, Math.min(319, Math.floor(y) + 24), c);
    if (at !== undefined) seen.set(`${a},${at},${c}`, { x: a, y: at, z: c, tick });
  }
  if (tick % 3) return;
  const near = [];
  for (const [k, s] of seen) {
    if (tick - s.tick > 200) seen.delete(k);
    else if (Math.hypot(s.x - x, s.z - z) < AROUND * 1.5) near.push(s);
  }
  const high = reach(Math.min(1, 0.3 + 0.1 * near.length));
  for (let i = Math.min(3, near.length); i > 0; i--) {
    const s = near[W.rnd(near.length)];
    try {
      p.spawnParticle("ls:hot_air", { x: s.x + Math.random(), y: s.y + 1.5 + Math.random() * high * 0.9, z: s.z + Math.random() });
    } catch (e) {
      /* not loaded on their side */
    }
  }
}
