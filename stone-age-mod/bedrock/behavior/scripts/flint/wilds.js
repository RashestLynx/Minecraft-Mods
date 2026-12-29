import { world, system } from "@minecraft/server";
import { config } from "../config.js";
import { T, clock, define } from "./store.js";

/** Rust storms, the creatures of rust, and what the world remembers of the story. */
const NOTE = "flintfall:wilds", DAY = 24000, LONG = 3600;
let s;
/** next, ends: when; warned; calm: the Great Engine runs; thawed: the Weaver is gone; wards: where storm wards stand. */
export const state = () => (s ??= { next: 0, ends: 0, wards: [], ...JSON.parse(world.getDynamicProperty(NOTE) ?? "{}") });
export const keep = () => world.setDynamicProperty(NOTE, JSON.stringify(state()));
/** The Pale Weaver is gone, and winters are half as cold. */
export const thawed = () => !!state().thawed;
export const land = () => world.getDimension("minecraft:overworld");
export const people = () => world.getAllPlayers().filter((p) => p.isValid && p.dimension.id === "minecraft:overworld");
export const mortal = (p) => !/Creative|Spectator/.test(p.getGameMode());
export const peaceful = () => /peaceful/i.test(String(world.getDifficulty()));
/** The first days are gentler. */
export const early = (days) => clock() < DAY * days;
export const dark = () => {
  const t = world.getTimeOfDay();
  return t > 13000 && t < 23000;
};
export const tellAll = (k, ...a) => people().forEach((p) => p.sendMessage(`§6${T(k, ...a)}`));
const near = (a, b, r) => (a.x - b.x) ** 2 + (a.y - b.y) ** 2 + (a.z - b.z) ** 2 < r * r;
export const warded = (at) => state().wards.some(([x, y, z]) => near(at, { x, y, z }, 48));
export const storming = () => state().ends > clock();

/** The first free place above the ground here, or nothing on water. */
export function top(dim, x, z) {
  let b;
  try { b = dim.getTopmostBlock({ x: Math.floor(x), z: Math.floor(z) }); } catch (e) {}
  for (let i = 0; b && i < 30 && /leaves|_log$|snow_layer|grass$|fern|flower|bush|sapling|crop|vine|flintfall:(wild_|loose_|site)/.test(b.typeId) && b.typeId !== "ls:dry_grass"; i++) b = b.below();
  return !b || b.isLiquid || b.isAir ? undefined : b.y + 1;
}
export const RUSTY = "ff_rust";
export function spawnNear(p, type = "flintfall:rustwalker") {
  const dim = p.dimension, at = p.location;
  if (warded(at) || dim.getEntities({ type: "flintfall:rustwalker", location: at, maxDistance: 40 }).length >= 5) return undefined;
  for (let i = 0; i < 12; i++) {
    const a = Math.random() * Math.PI * 2, r = 10 + Math.random() * 14, x = at.x + Math.cos(a) * r, z = at.z + Math.sin(a) * r, y = top(dim, x, z);
    if (y === undefined || Math.abs(y - at.y) > 16) continue;
    try { return dim.spawnEntity(type, { x: Math.floor(x) + 0.5, y, z: Math.floor(z) + 0.5 }); } catch (e) {}
  }
  return undefined;
}

const schedule = (n) => Object.assign(n, { next: clock() + DAY * (8 + Math.floor(Math.random() * 7)), warned: false });
export function begin() {
  Object.assign(state(), { ends: clock() + LONG, next: 0 });
  keep();
  tellAll("storm_start");
  for (const p of people()) p.playSound("ambient.cave", { volume: 2, pitch: 0.5 });
}
const foggy = new Set();
function look(p, on) {
  if (on === foggy.has(p.id)) return;
  try { p.runCommand(on ? "fog @s push flintfall:rust_storm ff_storm" : "fog @s remove ff_storm"); } catch (e) {}
  on ? foggy.add(p.id) : foggy.delete(p.id);
}
export function tick() {
  const t = system.currentTick;
  if (t % 20 !== 3) return;
  const n = state(), now = clock(), on = config.rustStorms && !n.calm;
  if (!on) {
    if (n.ends || n.next) keep(Object.assign(n, { ends: 0, next: 0 }));
  } else if (n.ends > 0) {
    if (now >= n.ends) {
      n.ends = 0;
      schedule(n);
      keep();
      tellAll("storm_end");
    } else if (t % 100 === 3 && !peaceful()) for (const p of people()) if (mortal(p)) spawnNear(p);
  } else if (!n.next) keep(schedule(n));
  else if (now >= n.next) begin();
  else if (!n.warned && n.next - now < 1200) {
    n.warned = true;
    keep();
    tellAll("storm_warn");
  }
  const blows = storming();
  for (const p of people()) {
    look(p, blows);
    if (!blows) continue;
    const { x, y, z } = p.location;
    for (let i = 0; i < 10; i++) try { p.spawnParticle("minecraft:falling_dust_red_sand_particle", { x: x + Math.random() * 16 - 8, y: y + 1 + Math.random() * 6, z: z + Math.random() * 16 - 8 }); } catch (e) {}
  }
}
export const left = (id) => foggy.delete(id);

/** Those that turn up by themselves keep away from wards, and from the open land in the first days. */
export function spawned(e, cause) {
  if (cause !== "Spawned" || e.dimension.id !== "minecraft:overworld" || !/^flintfall:(rustwalker|rust_slinger|rust_mite|clatterling|watchlight)$/.test(e.typeId)) return;
  system.runTimeout(() => {
    if (!e.isValid || !e.getProperty("flintfall:wild")) return;
    if (warded(e.location) || (e.location.y > 50 && early(e.typeId === "flintfall:rust_slinger" ? 4 : 2))) e.remove();
  }, 2);
}

define("storm_ward", {
  placed: true,
  fresh: () => ({}),
  every: 100,
  tick(b) {
    if (b.dim.id !== "minecraft:overworld" || state().wards.some(([x, y, z]) => x === b.x && y === b.y && z === b.z)) return;
    state().wards.push([b.x, b.y, b.z]);
    keep();
  },
  shows(b) {
    this.tick(b);
    return [];
  },
  gone(b) {
    state().wards = state().wards.filter(([x, y, z]) => x !== b.x || y !== b.y || z !== b.z);
    keep();
  },
});
