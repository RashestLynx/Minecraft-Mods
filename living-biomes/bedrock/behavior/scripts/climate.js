import { system, world } from "@minecraft/server";
import * as Painter from "./painter.js";
import * as Store from "./store.js";
import { RainSim, isSea, key, keyX, keyZ, needsPaint, newPatch } from "./sim.js";

/** Runs the rain around players and keeps the world's blocks matching it. */
export const sim = new RainSim();
/** Nothing in the world is touched until someone starts it. `numbers` is the size of the floating numbers, 0 for none. */
export const state = { started: false, paused: false, speed: 1, numbers: 1, hud: true };

/**
 * Chunks looked after in every direction from a player, nearer ones first. New land already generates as bare rock at
 * any distance (see the biomes folder); this is for land from before the add-on, and for growing it all back.
 */
const RADIUS = 32;
/** Beyond this many chunks, land is repainted less often. */
const NEARBY = 14, FAR_STALE_STEPS = 2000;
/**
 * The game lets add-ons touch only the few chunks around a player that it simulates, and lets them keep 300 more awake.
 * That is split into a square around each player where the weather is live, one box that visits the land further out in
 * turns, and one that looks at what lies upwind.
 */
const FOCUS_CHUNKS = 169, BOX = 8;
/** Ticks between steps at speed 1. */
export const STEP_TICKS = 10;
const BUDGET = 8;

let dim, due = 0;
const loaded = new Set();
const dirty = new Set();
/** Loaded chunks whose climate waits for news from upwind. */
const waiting = new Set();
const wanted = new Set();
let scouting = false, visiting = false;
/** Player id to the middle of the square kept awake around them. */
const focus = new Map();
/** When each loaded chunk was last seen, because a square that moves is gone for a moment. */
const seenAt = new Map();
/** Far chunks that couldn't be finished, and when to try again. */
const later = new Map();

export const pending = () => dirty.size + waiting.size;
export const progress = () => Math.min(1, due);
export const overworld = () => dim;
const watchers = () => world.getAllPlayers().filter((p) => p.isValid && p.dimension.id === "minecraft:overworld");

export function open() {
  dim = world.getDimension("overworld");
  Painter.setup(dim);
  const saved = Store.loadState();
  for (const k in state) if (k in saved) state[k] = saved[k];
  for (const k of ["steps", "reach", "windX", "windZ"]) if (k in saved) sim[k] = saved[k];
  Store.loadPatches(sim.patches);
  // An area left over from a scouting trip that a shutdown cut short.
  for (const area of world.tickingAreaManager.getAllTickingAreas()) world.tickingAreaManager.removeTickingArea(area);
  let clock = 0;
  system.runInterval(() => tick(clock++), 1);
}

export function remember() {
  const { steps, reach, windX, windZ } = sim;
  Store.saveState({ ...state, steps, reach, windX, windZ });
}

export function close() {
  if (!state.started) return;
  remember();
  Store.save(sim.patches);
}

function tick(clock) {
  if (!state.started) return;
  if (clock % 20 === 0) {
    follow();
    look(system.currentTick);
  }
  const end = Date.now() + BUDGET;
  if (!state.paused) {
    due += state.speed / STEP_TICKS;
    // Never catch up: a busy phone should slow the weather, not freeze.
    for (let n = 0; due >= 1 && n < 3; n++, due--) if (n === 0 || Date.now() < end) sim.step(changed);
    due = Math.min(due, 1);
  }
  work(end);
  if (!scouting && wanted.size) scout().catch(complain).finally(() => (scouting = false));
  if (!visiting && clock % 20 === 10) visit().catch(complain).finally(() => (visiting = false));
  if (clock % 1200 === 600) {
    remember();
    for (const k of loaded) Store.touch(k);
  }
  if (clock % 1200 > 600) Store.save(sim.patches, 2);
}

const complain = (e) => console.warn(`Living Biomes: ${e} ${e.stack}`);
const isLoaded = (cx, cz) => dim.isChunkLoaded({ x: cx * 16 + 8, y: 0, z: cz * 16 + 8 });

/** Keeps chunks x0..x1 by z0..z1 awake under this name, in place of what the name held before. */
function keepAwake(id, x0, z0, x1, z1) {
  letSleep(id);
  return world.tickingAreaManager.createTickingArea(id, { dimension: dim, from: { x: x0 * 16, y: 0, z: z0 * 16 }, to: { x: x1 * 16 + 15, y: 0, z: z1 * 16 + 15 } });
}

function letSleep(id) {
  if (world.tickingAreaManager.hasTickingArea(id)) world.tickingAreaManager.removeTickingArea(id);
}

const changed = (k) => {
  if (loaded.has(k)) dirty.add(k);
};

// ---------------------------------------------------------------- what is around

/** Moves the squares kept awake along with their players. */
function follow() {
  const players = watchers(), half = (Math.floor(Math.sqrt(FOCUS_CHUNKS / Math.max(1, players.length))) - 1) >> 1;
  const here = new Set();
  // With many players the squares would be smaller than what the game keeps awake anyway.
  if (half >= 4) for (const player of players) {
    here.add(player.id);
    const x = Math.floor(player.location.x) >> 4, z = Math.floor(player.location.z) >> 4, at = focus.get(player.id);
    if (at && at.half === half && Math.abs(at.x - x) <= 1 && Math.abs(at.z - z) <= 1) continue;
    focus.set(player.id, { x, z, half });
    keepAwake(`living_biomes_${player.id}`, x - half, z - half, x + half, z + half).catch((e) => {
      focus.delete(player.id);
      complain(e);
    });
  }
  for (const id of [...focus.keys()]) {
    if (here.has(id)) continue;
    focus.delete(id);
    letSleep(`living_biomes_${id}`);
  }
}

/** Wakes the nearest land that is in sight but hasn't been stripped or repainted lately, until it has. */
async function visit() {
  visiting = true;
  let best, nearest = Infinity;
  for (const { location } of watchers()) {
    const px = Math.floor(location.x) >> 4, pz = Math.floor(location.z) >> 4;
    for (let x = -RADIUS; x <= RADIUS; x++) for (let z = -RADIUS; z <= RADIUS; z++) {
      const far = x * x + z * z, k = key(px + x, pz + z);
      if (far >= nearest || loaded.has(k) || later.get(k) > system.currentTick) continue;
      const p = sim.patches.get(k);
      if (p?.stripped && p.lastStep >= 0 && sim.steps - p.lastStep <= (far > NEARBY * NEARBY ? FAR_STALE_STEPS : 400)) continue;
      nearest = far;
      // Reach outward, so the box covers as much new land as it can. Its rim only has to be there for the neighbours.
      best = { x: px + x - (x < 0 ? BOX - 2 : 1), z: pz + z - (z < 0 ? BOX - 2 : 1) };
    }
  }
  if (!best) return;
  const id = "living_biomes_visit", inside = [];
  for (let x = 1; x < BOX - 1; x++) for (let z = 1; z < BOX - 1; z++) inside.push(key(best.x + x, best.z + z));
  try {
    await keepAwake(id, best.x, best.z, best.x + BOX - 1, best.z + BOX - 1);
    look(system.currentTick);
    for (let n = 0; n < 30 && inside.some((k) => dirty.has(k) || waiting.has(k)); n++) await system.waitTicks(10);
  } finally {
    for (const k of inside) if (!(sim.patches.get(k)?.lastStep >= 0)) later.set(k, system.currentTick + 600);
    letSleep(id);
  }
}

/** Finds which chunks came and went, and tells the simulation where it is. */
function look(clock) {
  const near = new Map();
  for (const player of watchers()) {
    const px = Math.floor(player.location.x) >> 4, pz = Math.floor(player.location.z) >> 4;
    for (let x = -RADIUS; x <= RADIUS; x++) for (let z = -RADIUS; z <= RADIUS; z++) {
      const k = key(px + x, pz + z), far = x * x + z * z;
      if (!(near.get(k) <= far)) near.set(k, far);
    }
  }
  const here = [...near.keys()].filter((k) => isLoaded(keyX(k), keyZ(k))).sort((a, b) => near.get(a) - near.get(b));
  for (const k of here) seenAt.set(k, clock);
  for (const k of loaded) {
    if (near.has(k) && clock - seenAt.get(k) <= 60) continue;
    loaded.delete(k);
    seenAt.delete(k);
    dirty.delete(k);
    waiting.delete(k);
    Store.touch(k);
    const p = sim.patches.get(k);
    if (p) p.ground = undefined;
  }
  for (const k of here) {
    if (loaded.has(k)) continue;
    loaded.add(k);
    dirty.add(k);
    const p = sim.patches.get(k);
    if (p && sim.isStale(p)) p.lastStep = -1;
  }
  const active = [...loaded].filter((k) => sim.patches.get(k)?.lastStep >= 0);
  for (const k of active) sim.patches.get(k).lastStep = sim.steps;
  sim.setActive(active, terrain);
}

/** Works through chunks to strip and paint, until this tick's time is up. */
function work(end) {
  for (const queue of [dirty, waiting]) {
    let n = queue === waiting ? Math.min(6, queue.size) : queue.size;
    for (const k of queue) {
      if (n-- <= 0 || Date.now() >= end) return;
      queue.delete(k);
      try {
        const again = tend(k, end);
        if (again) again.add(k);
      } catch (e) {
        // A chunk can unload halfway through. It is looked at again when it comes back.
        if (isLoaded(keyX(k), keyZ(k))) complain(e);
        else waiting.add(k);
      }
    }
  }
}

/** Brings one chunk up to date. Returns the queue it should wait in if it can't be finished yet. */
function tend(k, end) {
  const cx = keyX(k), cz = keyZ(k);
  let p = sim.patches.get(k);
  if (p?.ground && p.stripped && p.lastStep >= 0 && !p.moisture.some((_, i) => needsPaint(p, i))) return;
  for (let a = -1; a <= 1; a++) for (let b = -1; b <= 1; b++) if (!isLoaded(cx + a, cz + b)) return waiting;
  if (!p) sim.patches.set(k, (p = newPatch()));
  if (!p.ground) {
    Painter.sample(cx, cz, p);
    if (Date.now() >= end) return dirty;
  }
  if (!p.stripped) {
    Painter.strip(cx, cz, p, (x, z) => !sim.patches.get(key(x, z))?.stripped);
    p.stripped = true;
    p.painted.fill(0);
  }
  if (p.lastStep < 0 && !sim.catchUp(k, terrain)) return waiting;
  Painter.paint(cx, cz, p, sim.seaLevel);
}

// ---------------------------------------------------------------- what is upwind

/** What is known of a chunk's shape. Land that never loaded is put on the scout's list, and this gives undefined. */
function terrain(k) {
  const p = sim.patches.get(k);
  if (!p) wanted.add(k);
  return p;
}

/** Loads some chunks upwind for a moment to see whether they are land or sea. */
async function scout() {
  scouting = true;
  const first = wanted.values().next().value;
  const x0 = keyX(first) & ~7, z0 = keyZ(first) & ~7, id = "living_biomes_scout";
  wanted.clear();
  await keepAwake(id, x0, z0, x0 + 7, z0 + 7);
  try {
    for (let x = x0; x < x0 + 8; x++) for (let z = z0; z < z0 + 8; z++) {
      const k = key(x, z);
      if (sim.patches.has(k) || !isLoaded(x, z)) continue;
      const p = newPatch();
      Painter.glance(x, z, p);
      sim.patches.set(k, p);
      Store.touch(k);
    }
  } finally {
    letSleep(id);
  }
}

// ---------------------------------------------------------------- orders

/** Starts it all. Resolves to false if no sea was found to send clouds from. */
export async function start(location) {
  if (state.started) return true;
  const found = await aimWind(Math.floor(location.x) >> 4, Math.floor(location.z) >> 4);
  state.started = true;
  state.paused = false;
  remember();
  return found;
}

/** Looks outward in all four directions for the nearest sea, and lets the wind blow from there. */
async function aimWind(cx, cz) {
  const directions = [[1, 0], [-1, 0], [0, 1], [0, -1]], near = 2, far = 29;
  const runs = await Promise.all(directions.map(async ([a, b], i) => {
    const id = `living_biomes_wind_${i}`, xs = [cx - a * near, cx - a * far], zs = [cz - b * near, cz - b * far];
    try {
      await keepAwake(id, Math.min(...xs), Math.min(...zs), Math.max(...xs), Math.max(...zs));
      for (let n = near, run = 0; n <= far; n++) {
        const x = cx - a * n, z = cz - b * n, p = newPatch();
        if (!isLoaded(x, z)) return Infinity;
        Painter.glance(x, z, p);
        if (!sim.patches.has(key(x, z))) sim.patches.set(key(x, z), p);
        // Several wet chunks in a row are a sea; fewer is a pond or a river.
        run = isSea(p) ? run + 1 : 0;
        if (run >= 4) return n;
      }
      return Infinity;
    } finally {
      letSleep(id);
    }
  }));
  const nearest = Math.min(...runs);
  if (nearest < Infinity) {
    [sim.windX, sim.windZ] = directions[runs.indexOf(nearest)];
    return true;
  }
  return false;
}

export function wipe() {
  sim.wipe();
  for (const k of loaded) dirty.add(k);
  for (const k of sim.patches.keys()) Store.touch(k);
  remember();
}

export function setWind(x, z) {
  sim.windX = x;
  sim.windZ = z;
  sim.clouds = [];
}
