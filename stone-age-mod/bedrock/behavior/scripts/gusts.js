import { world, system, MolangVariableMap } from "@minecraft/server";
import { now, clamp } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import * as Weather from "./weather.js";
import * as Parachute from "./parachute.js";

/** The wind at one spot, and what it carries off: harder high up, and hardly any behind a wall, a hill or a wood. */
const BEHIND = 8, LIFTS = 0.7, EVERY = 2, SHOTS = ["minecraft:arrow", "minecraft:thrown_trident", "minecraft:snowball", "minecraft:egg"];

const rand = (n) => (Math.random() - 0.5) * 2 * n;

/** 0 where nothing keeps the wind off, 1 right behind a wall or under a roof. */
export function shelter({ x, y, z }) {
  const { windX, windZ } = now.clock;
  let most = 0;
  for (let d = 0; d <= BEHIND; d++) if (W.col(Math.floor(x - windX * d), Math.floor(z - windZ * d)).g > y + 0.3) most = Math.max(most, d < 2 ? 1 : 1 - (d - 1) / BEHIND);
  return most;
}

/** How hard it blows on somebody whose head is here, 0 to 1. */
export function at(l) {
  if (!now.clock) return 0;
  const wind = Weather.wind(now.clock, system.currentTick, now.clock.rain) * (1 + clamp((l.y - 90) / 200, 0, 0.5));
  return Math.min(1, wind) * (1 - 0.9 * shelter(l));
}

/** What it does to somebody, as a change of speed each tick. It never moves anybody who stands still or sneaks. */
export const pushes = (wind, air, gliding, moves) => (gliding ? 0.0022 * wind : air ? 0.012 * Math.max(0, wind - 0.4) : moves ? 0.06 * Math.max(0, wind - 0.5) : 0);

function push(e, by) {
  try {
    if (by > 0) e.applyImpulse({ x: now.clock.windX * by * EVERY, y: 0, z: now.clock.windZ * by * EVERY });
  } catch (x) {
    /* gone, or it does not move */
  }
}

function lean(p) {
  if (p.isFlying || p.isInWater || p.isSneaking || p.isClimbing || /spectator/i.test(p.getGameMode())) return;
  const on = p.getComponent("minecraft:riding")?.entityRidingOn;
  if (on && !/boat|raft/.test(on.typeId)) return;
  const wind = at(p.getHeadLocation());
  if (on) return on.getComponent("minecraft:rideable")?.getRiders()[0]?.id === p.id ? push(on, 0.006 * wind) : undefined;
  if (Parachute.isOpen(p)) return push(p, 0.02 * wind);
  const keys = p.inputInfo.getMovementVector();
  push(p, pushes(wind, !p.isOnGround, p.isGliding, !!(keys.x || keys.y)));
}

/** A gust picks up what lies loose. */
function sweep(p, gust) {
  const { x, z } = p.location, { windX, windZ, rain } = now.clock;
  for (let i = 0; i < 24; i++) {
    if (Math.random() > gust * 1.5) continue;
    const far = i % 2 ? 22 : 10, px = Math.floor(x + rand(far)), pz = Math.floor(z + rand(far)), c = W.col(px, pz), snow = /snow/.test(c.top ?? "") || /snow/.test(W.typeAt(px, c.g, pz) ?? "");
    if (!snow && (rain > 0.1 || !/sand$|dune/.test(c.top ?? ""))) continue;
    const v = new MolangVariableMap(), fast = 3 + 7 * gust;
    v.setFloat("variable.wx", windX * fast);
    v.setFloat("variable.wz", windZ * fast);
    v.setColorRGB("variable.color", snow ? { red: 1, green: 1, blue: 1 } : /red/.test(c.top) ? { red: 0.78, green: 0.42, blue: 0.16 } : { red: 0.93, green: 0.85, blue: 0.62 });
    try {
      p.spawnParticle("ls:swept", { x: px + 0.5, y: c.g + 0.15, z: pz + 0.5 }, v);
    } catch (e) {
      /* not loaded */
    }
  }
}

export function tick() {
  const t = system.currentTick;
  if (t % EVERY || !now.clock) return;
  const wind = Weather.wind(now.clock, t, now.clock.rain), gust = Weather.gust(t) * wind, seen = new Set();
  for (const p of world.getAllPlayers()) {
    if (p.dimension.id !== "minecraft:overworld") continue;
    if (gust > 0.15 && t % 4 === 0) sweep(p, gust);
    if (!config.windPushes || wind < 0.2) continue;
    lean(p);
    for (const type of SHOTS) for (const e of p.dimension.getEntities({ type, location: p.location, maxDistance: 48 })) {
      if (seen.has(e.id)) continue;
      seen.add(e.id);
      const v = e.getVelocity(), by = Math.hypot(v.x, v.y, v.z) > 0.1 ? at(e.location) : 0;
      if (by > 0.25) push(e, 0.005 * by);
    }
    if (wind < LIFTS / 1.5) continue;
    for (const e of p.dimension.getEntities({ type: "minecraft:item", location: p.location, maxDistance: 32 })) {
      if (seen.has(e.id) || e.isInWater) continue;
      seen.add(e.id);
      const by = at({ ...e.location, y: e.location.y + 0.3 });
      if (by > LIFTS) push(e, (e.isOnGround ? 0.045 : 0.012) * (by - LIFTS + 0.1));
    }
  }
}
