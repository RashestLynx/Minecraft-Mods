import { MolangVariableMap, system, world } from "@minecraft/server";
import { clamp, noise, now } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import { col, GRASS, NONE } from "./world.js";
import { aurora, auroraAt } from "./weather.js";
import { players } from "./engine.js";

/** A rainbow when the rain is over, northern lights on winter nights, and fireflies in summer. */
/** Blocks away, ticks between two of the same, and ticks a rainbow stays. Each lasts twice as long: one fades in as the last fades out. */
const FAR = 90, BOW = 20, CURTAIN = 40, LASTS = 2400, CLEARING = 100;
/** Pieces along each of two curtains, and how much of the sky one takes, in radians. */
const LONG = 16, WIDE = 0.15;
let wet = false, since = -1e9;

function send(p, id, at, values) {
  const m = new MolangVariableMap();
  for (const k in values) m.setFloat("variable." + k, values[k]);
  try {
    p.spawnParticle(id, at, m);
  } catch (e) {
    /* between two worlds */
  }
}

/** Within what can be drawn, however short the render distance. */
const near = (p) => Math.min(1, ((p.clientSystemInfo?.maxRenderDistance ?? 12) * 16 * 0.6) / FAR);

export function tick() {
  const tick = system.currentTick, clock = now.clock, time = world.getTimeOfDay();
  const rains = now.storm && !clock.flurry && !clock.freezing(66);
  if (wet && !now.storm) since = tick;
  wet = rains;
  if (!config.seasonGifts) return;
  const bow = !now.storm && time > 500 && time < 11500 && !clock.freezing(66) ? bowAt(tick - since) : 0;
  const lights = tick % 5 === 0 && !now.storm && aurora(clock, world.getAbsoluteTime()) ? auroraAt(world.getAbsoluteTime()) : 0;
  const flies = !now.storm && clock.month() >= 3 && clock.month() <= 5 && time > 12800 && time < 22800;
  if (!bow && !lights && !flies) return;
  for (const p of players()) {
    const eye = p.getHeadLocation();
    if (flies) fireflies(p, eye, clock);
    if (!(W.climate(Math.floor(eye.x), Math.floor(eye.y), Math.floor(eye.z)) & 3)) continue;
    if (bow && tick % BOW === 0) rainbow(p, eye, time, bow);
    if (lights) curtains(p, eye, tick, lights, clock);
  }
}

/** How bright a rainbow is this long after the rain, 0 to 1. */
export const bowAt = (gone) => clamp((gone - CLEARING) / 200, 0, 1) * clamp((CLEARING + LASTS - gone) / 400, 0, 1);

/** One big bow opposite the sun. The lower the sun, the higher it stands. */
function rainbow(p, eye, time, power) {
  const a = (time / 12000) * Math.PI, x = -Math.cos(a), z = -Math.sin(a) * 0.5, flat = Math.hypot(x, z), far = FAR * near(p);
  send(p, "ls:rainbow", eye, { ox: (x / flat) * far, oy: -far * Math.min(0.35, 0.4 * Math.sin(a)), oz: (z / flat) * far, r: far * 0.9, power });
}

/** Curtains of light in the north. An eighth of the pieces has its turn at a time, so they never blink together. */
function curtains(p, eye, tick, power, clock) {
  const k = near(p), turn = (tick % CURTAIN) / 5, sway = tick * 0.004;
  for (let c = 0; c < 2; c++)
    for (let i = 0; i < LONG; i++) {
      if ((i + c * 3) % (CURTAIN / 5) !== turn) continue;
      const a = (i - LONG / 2 + 0.5) * WIDE + 0.25 * Math.sin(sway * 0.3 + c * 2), far = (FAR + c * 12) * k, half = far * Math.tan(WIDE / 2) * 1.02;
      const up = (30 + c * 18 + 7 * Math.sin(i * 0.7 + sway + c * 2.4)) * k, ends = clamp(Math.min(i + 1, LONG - i) / 4, 0, 1);
      send(p, "ls:aurora", eye, { ox: Math.sin(a) * far, oy: up + half * 3, oz: -Math.cos(a) * far, r: half, piece: i % 4, power: power * (1 - 0.9 * clock.cover) * ends * (0.7 + 0.3 * Math.sin(i * 0.9 - sway * 5 + c * 3)) });
    }
}

/** On warm nights from June to August, over the grass. */
function fireflies(p, eye, clock) {
  const x = Math.floor(eye.x) + W.rnd(41) - 20, z = Math.floor(eye.z) + W.rnd(41) - 20, c = col(x, z);
  // They gather in some places and leave out others.
  if (c.g === NONE || c.low !== GRASS || noise(x >> 3, 29, z >> 3) < 0.45 || !(W.climate(x, c.bare, z) & 3) || clock.freezing(c.bare)) return;
  send(p, "ls:firefly", { x: x + Math.random(), y: c.bare + 0.4 + Math.random() * 2, z: z + Math.random() }, {});
}
