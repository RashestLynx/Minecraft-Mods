import { ItemStack, system, MolangVariableMap } from "@minecraft/server";
import { gather } from "../furniture/stove.js";
import { MACHINES, RECIPES, CHARGE } from "./table.js";

/**
 * All seven machines. Like the stove they look once a second at what lies in them, while nobody has them open. Power is
 * what is left of the redstone in them, or a running reactor close by.
 */
const LIT = "lf:lit", POWER = "ls:power", BURN = "ls:burn", ROD = "ls:fuel_rod", REACTOR = "ls:nuclear_reactor", WELL = "ls:gas_well";
/** How far a reactor's power reaches, and how many seconds it burns one rod: a day. */
export const REACH = 16, LASTS = 1200;
/** How far each machine is with what it makes, and where reactors ran a moment ago. */
const far = new Map(), running = new Map();

/** The distance to the closest running reactor. */
export function reactor(dim, { x, y, z }) {
  let best = Infinity;
  for (const [k, r] of running) {
    if (system.currentTick - r.t > 40) running.delete(k);
    else if (r.dim === dim.id) best = Math.min(best, Math.hypot(r.x + 0.5 - x, r.y + 0.5 - y, r.z + 0.5 - z));
  }
  return best;
}

/** One of these, the heavier ones more often. */
function pick(any) {
  let at = Math.floor(Math.random() * any.reduce((sum, [, n]) => sum + n, 0));
  return any.find(([, n]) => (at -= n) < 0)[0];
}

/** Where it goes: onto a stack of its kind, or into a slot that is empty once what goes in is gone. */
function place(c, items, id, count, take) {
  for (const [i, s] of items) if (s.typeId === id && s.amount - (take.get(i) ?? 0) + count <= s.maxAmount && s.amount > (take.get(i) ?? 0)) return i;
  for (let i = 0; i < c.size; i++) if (!items.has(i) || items.get(i).amount === take.get(i)) return i;
  return -1;
}

function less(c, i, n) {
  const s = c.getItem(i);
  if (s.amount <= n) return c.setItem(i, undefined);
  s.amount -= n;
  c.setItem(i, s);
}

function read(c) {
  const items = new Map();
  for (let i = 0; c && i < c.size; i++) {
    const s = c.getItem(i);
    if (s) items.set(i, s);
  }
  return items;
}

/** Keeps a reactor going. True while it burns. */
function burning(block, store, c) {
  let left = (store.getDynamicProperty(BURN) ?? 0) - 1;
  if (left <= 0) {
    const rod = [...read(c)].find(([, s]) => s.typeId === ROD);
    if (rod) less(c, rod[0], 1);
    left = rod ? LASTS : 0;
  }
  store.setDynamicProperty(BURN, left);
  if (!left) return false;
  const { x, y, z } = block.location;
  running.set(`${block.dimension.id},${x},${y},${z}`, { dim: block.dimension.id, x, y, z, t: system.currentTick });
  return true;
}

/** Enough power for one job, with new redstone in it if need be. Nothing the job itself needs is used up. */
function powered(store, c, need, take) {
  let have = store.getDynamicProperty(POWER) ?? 0;
  while (have < need) {
    const more = [...read(c)].find(([i, s]) => CHARGE[s.typeId] && s.amount > (take.get(i) ?? 0));
    if (!more) break;
    less(c, more[0], 1);
    have += CHARGE[more[1].typeId];
  }
  store.setDynamicProperty(POWER, have);
  return have >= need;
}

/** Once a second, for every machine that is shut. */
export function work(block, store) {
  const c = store?.getComponent("minecraft:inventory")?.container;
  if (!c) return;
  const id = block.typeId, [seconds, power] = MACHINES[id], burns = id === REACTOR && burning(block, store, c);
  const free = !power || reactor(block.dimension, block.center()) <= REACH;
  let job;
  if ((id !== REACTOR || burns) && !(id === WELL && block.location.y >= 0)) {
    const items = read(c);
    if (items.size) for (const [kind, outs, needs] of RECIPES) {
      if (kind !== id) continue;
      const take = gather(items, needs.map(([n, k]) => [[n], k]));
      if (!take) continue;
      const out = typeof outs[0][0] === "string" ? outs[0][0] : pick(outs[0][0]);
      if (place(c, items, out, outs[0][1], take) < 0) continue;
      if (free || powered(store, c, power, take)) job = { out, count: outs[0][1], extra: outs.slice(1), take };
      break;
    }
  }
  const lit = id === REACTOR ? burns : !!job;
  if (block.permutation.getState(LIT) !== lit) block.setPermutation(block.permutation.withState(LIT, lit));
  if (lit) show(block, id);
  if (!job) return void far.delete(store.id);
  const n = (far.get(store.id) ?? 0) + 1;
  if (n < seconds) return void far.set(store.id, n);
  far.delete(store.id);
  if (!free) store.setDynamicProperty(POWER, store.getDynamicProperty(POWER) - power);
  const to = place(c, read(c), job.out, job.count, job.take);
  for (const [i, k] of job.take) less(c, i, k);
  const there = c.getItem(to);
  c.setItem(to, new ItemStack(job.out, (there?.amount ?? 0) + job.count));
  const { x, y, z } = block.location;
  for (const [what, k] of job.extra) {
    const rest = c.addItem(new ItemStack(what, k));
    if (rest) block.dimension.spawnItem(rest, { x: x + 0.5, y: y + 1.1, z: z + 0.5 });
  }
  block.dimension.playSound("random.fizz", block.center(), { volume: 0.2, pitch: 1.8 });
}

const PUFF = { [REACTOR]: "minecraft:campfire_smoke_particle", "ls:chemistry_lab": "minecraft:basic_bubble_particle_manual", [WELL]: "minecraft:water_evaporation_bucket_emitter" };
/** Sparks and bubbles want to know where to fly. */
let up;
function show(block, id) {
  const { x, y, z } = block.location, dim = block.dimension;
  try {
    up ??= new MolangVariableMap();
    up.setVector3("variable.direction", { x: 0.6, y: 1, z: 0.6 });
    for (let i = 0; i < 3; i++) dim.spawnParticle(PUFF[id] ?? "minecraft:electric_spark_particle", { x: x + 0.2 + Math.random() * 0.6, y: y + 1.1 + (id === REACTOR ? 0.6 : 0), z: z + 0.2 + Math.random() * 0.6 }, up);
  } catch (e) {
    // Nobody near enough to see it.
  }
  if (Math.random() < 0.3) dim.playSound(id === "ls:chemistry_lab" ? "bubble.pop" : "beacon.ambient", block.center(), { volume: 0.4, pitch: id === REACTOR ? 0.6 : 1.5 });
}
