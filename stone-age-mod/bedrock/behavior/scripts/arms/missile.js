import * as Nukes from "../lab/nukes.js";
import { add, say } from "./hands.js";

/** Goes straight up, turns over, and comes down where somebody pointed. */
export const NEAR = 52;
const FAR = 256, REACH = 24;
let flying = [];

export function launch(p) {
  const hit = p.getBlockFromViewDirection({ maxDistance: FAR, includePassableBlocks: false, includeLiquidBlocks: true });
  if (!hit) return void say(p, "Look at the place where it should land.");
  const to = { x: hit.block.x + 0.5, y: hit.block.y + 0.5, z: hit.block.z + 0.5 }, l = p.location, far = Math.hypot(to.x - l.x, to.y - l.y, to.z - l.z);
  if (far < NEAR) return void say(p, `Too close. Aim at least ${NEAR} blocks away.`);
  const v = p.getViewDirection(), n = Math.hypot(v.x, v.z) || 1;
  send(p.dimension, { x: l.x + (v.x / n) * 2, y: l.y + 1, z: l.z + (v.z / n) * 2 }, to);
  say(p, `Launched. ${Math.floor(far)} blocks.`);
  return true;
}

export function send(dim, from, to) {
  const far = Math.hypot(to.x - from.x, to.y - from.y, to.z - from.z);
  flying.push({ dim, from, to, e: dim.spawnEntity("ls:missile", from), t: 0, takes: 70 + Math.floor(far / 3), over: { x: from.x + (to.x - from.x) * 0.35, y: Math.max(from.y, to.y) + 50 + far * 0.6, z: from.z + (to.z - from.z) * 0.35 } });
  dim.playSound("firework.launch", from, { volume: 5, pitch: 0.5 });
  dim.playSound("ambient.weather.thunder", from, { volume: 1.5, pitch: 1.8 });
}

/** Slow at first, then faster and faster. */
function place({ from, over, to, takes }, t) {
  let f = Math.min(1, t / takes);
  f = 0.35 * f + 0.65 * f * f;
  const g = 1 - f, on = (k) => from[k] * g * g + over[k] * 2 * f * g + to[k] * f * f;
  return { x: on("x"), y: on("y"), z: on("z") };
}

export function tick() {
  for (const m of [...flying]) {
    const was = place(m, m.t++), at = place(m, m.t), v = { x: at.x - was.x, y: at.y - was.y, z: at.z - was.z }, flat = Math.hypot(v.x, v.z);
    if (m.t >= m.takes) {
      flying = flying.filter((o) => o !== m);
      if (m.e.isValid) m.e.remove();
      Nukes.detonate(m.dim, { x: Math.floor(m.to.x), y: Math.floor(m.to.y), z: Math.floor(m.to.z) }, REACH);
      continue;
    }
    // Over land that is asleep nobody sees it, but it flies on.
    try {
      if (m.e.isValid) {
        m.e.teleport(at, { rotation: { x: 0, y: (Math.atan2(-v.x, v.z) * 180) / Math.PI } });
        m.e.setProperty("ls:pitch", (Math.atan2(v.y, flat) * -180) / Math.PI);
      }
      const back = add(at, v, -2 / (Math.hypot(v.x, v.y, v.z) || 1));
      m.dim.spawnParticle("minecraft:basic_flame_particle", back);
      m.dim.spawnParticle("minecraft:campfire_smoke_particle", back);
      if (m.t % 10 === 0) m.dim.playSound("firework.launch", at, { volume: 3, pitch: 0.5 });
    } catch (e) {
      // See above.
    }
  }
}

export const inAir = () => flying.length;
