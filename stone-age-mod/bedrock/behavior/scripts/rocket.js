import { world, system, ItemStack } from "@minecraft/server";
import * as Air from "./aircraft.js";
import * as Moon from "./moon.js";
import * as Land from "./moonland.js";
import * as Base from "./base.js";
import * as Oil from "./oil.js";
import * as W from "./world.js";
import { text } from "./base.js";
import { swap, stack } from "./flint/store.js";

/** Counts down, climbs until the sky ends, and comes down on the moon, or back home. Satellites leave it on the way up. */
export const ROCKET = "ls:rocket", SATELLITE = "ls:satellite", STANDS = 0, COUNTS = 1, RISES = 2, LANDS = 3;
/** Cans it holds and uses up, satellites it carries, and ticks of the countdown. */
export const CANS = 4, FLIGHT = 2, ROOM = 4, COUNT = 200;
/** Blocks a tick at the most, up and down, how far above the ground it appears, and how high the sky is. */
const UP = 2.4, DOWN = 1.6, FROM = 170, TOP = { "minecraft:overworld": 380, [Land.MOON]: 300 }, HITS = 3;
export const isRocket = (e) => e?.typeId === ROCKET;
// Asked for later, as these files know each other.
const creative = (p) => Air.creative(p), clamp = (v, a, b) => Math.max(a, Math.min(b, v));

/** {e, phase, time, speed, quiet, warned, alone, fuel, load, home, camp}. */
const all = new Map(), KEEPS = ["fuel", "load", "home", "camp", "phase", "alone"];
export function of(e) {
  let c = all.get(e.id);
  if (!c) {
    c = { fuel: 0, load: 0, phase: STANDS, alone: false, ...JSON.parse(e.getDynamicProperty("ls:rocket") ?? "{}"), time: 0, speed: 0, quiet: 0, warned: 0, hits: 0, last: -99 };
    all.set(e.id, c);
  }
  c.e = e;
  return c;
}
const save = (c) => c.e.setDynamicProperty("ls:rocket", JSON.stringify(Object.fromEntries(KEEPS.map((k) => [k, c[k]]))));
const riders = (e) => e.getComponent("minecraft:rideable")?.getRiders() ?? [];
const people = (c) => riders(c.e).filter((r) => r.typeId === "minecraft:player");
const say = (p, key, ...with_) => p.onScreenDisplay.setActionBar(text(key, ...with_));
const tell = (c, key, ...with_) => people(c).forEach((p) => say(p, key, ...with_));
const top = (dim, x, z) => {
  try {
    return dim.getTopmostBlock({ x: Math.floor(x), z: Math.floor(z) })?.y;
  } catch (e) {
    return undefined;
  }
};

function phase(c, to) {
  c.phase = to;
  c.time = 0;
  c.e.setProperty("ls:phase", to);
  save(c);
}
const burns = (c) => c.phase >= RISES || (c.phase === COUNTS && c.time > COUNT - 60);
function push(e, y) {
  const v = e.getVelocity();
  e.applyImpulse({ x: -v.x, y: y - v.y, z: -v.z });
}
const puff = (dim, id, at) => {
  try {
    dim.spawnParticle(id, at);
  } catch (e) {
    /* not loaded */
  }
};

/** Begins to count, or says why not. */
export function launch(c, p) {
  const { e } = c, l = e.location, free = p && creative(p), moon = Moon.on(e);
  if (c.phase !== STANDS || !Air.onGround(e)) return false;
  let no = !moon && e.dimension.id !== "minecraft:overworld" ? "where" : !free && c.fuel < FLIGHT ? "fuel" : undefined;
  for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) if (!no && (top(e.dimension, l.x + x, l.z + z) ?? -999) + 1 > l.y + 1.5) no = "roof";
  if (!no && p && !moon && riders(e).some((r) => r.id === p.id) && !Moon.ready(p) && !c.warned) {
    no = "nosuit";
    c.warned = 200;
  }
  if (no) {
    if (p) say(p, no);
    c.quiet = 50;
    return false;
  }
  if (!free) c.fuel -= FLIGHT;
  c.alone = !riders(e).length;
  c[moon ? "camp" : "home"] = [Math.floor(l.x), Math.floor(l.z)];
  phase(c, COUNTS);
  return true;
}

function smoke(c, ground) {
  const { e } = c, l = e.location, dim = e.dimension, off = (r) => (Math.random() - 0.5) * r;
  puff(dim, "minecraft:basic_flame_particle", { x: l.x + off(1), y: l.y - 0.5, z: l.z + off(1) });
  // Without air smoke does not billow. Only dust flies.
  if (!Moon.on(e)) puff(dim, "minecraft:campfire_smoke_particle", { x: l.x + off(2), y: l.y - 0.6, z: l.z + off(2) });
  if (system.currentTick % 14 === 0) dim.playSound("ls.rocket", l, { volume: 4 });
  if (ground === undefined || l.y - ground > 12) return;
  if (Moon.on(e)) Moon.dust(dim, { ...l, y: ground }, 40, 0, 0, 2);
  else for (let i = 0; i < 3; i++) puff(dim, "minecraft:large_explosion", { x: l.x + off(5), y: ground + 0.3, z: l.z + off(5) });
  if (system.currentTick % 10 || l.y - ground > 6) return;
  const aboard = new Set(riders(e).map((r) => r.id));
  for (const q of dim.getEntities({ location: { x: l.x, y: ground, z: l.z }, maxDistance: 3, excludeTypes: [ROCKET, "minecraft:item", "ls:moon_sky"] })) if (!aboard.has(q.id)) {
    q.setOnFire(4);
    q.applyDamage(4, { cause: "fire" });
  }
}

/** Dry, flat ground near there; a pad if there is one. Undefined while not enough is loaded to tell. */
function spot(dim, x, z) {
  const m = Base.padNear(dim.id, x, z);
  if (m && dim.isChunkLoaded(m) && Base.padWhole(dim, m) && (top(dim, m.x, m.z) ?? 999) <= m.y && !dim.getEntities({ type: ROCKET, location: m, maxDistance: 3 }).length) return { x: m.x, y: m.y + 1, z: m.z };
  let best, least = 1e9;
  for (let i = 0; i < 160 && least > 0; i++) {
    const a = i * 2.4, r = 3.2 * Math.sqrt(i), px = Math.floor(x + Math.cos(a) * r), pz = Math.floor(z + Math.sin(a) * r);
    if (!dim.isChunkLoaded({ x: px, y: 0, z: pz }) || (dim.id === Land.MOON && !Land.ready(px, pz))) continue;
    let low = 999, high = -999;
    for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) {
      const h = top(dim, px + dx, pz + dz) ?? -999;
      low = Math.min(low, h);
      high = Math.max(high, h);
    }
    if (high < -60) continue;
    const b = dim.getBlock({ x: px, y: high, z: pz }), bad = (high - low) * 4 + (b?.isLiquid ? 100 : 0) + (/leaves/.test(b?.typeId ?? "") ? 60 : 0) + i / 40;
    if (bad < least) {
      least = bad;
      best = { x: px, y: high + 1, z: pz };
    }
  }
  return best;
}

/** Those who are between two worlds: {on, dim, to, at, keeps, since}. */
const trips = [];

/** Out of the sky: first the satellites, then on to the other world, or back down if nobody is in it. */
function space(c) {
  const { e } = c, moon = Moon.on(e);
  if (c.load > 0 && !moon) {
    Moon.orbit(Moon.satellites() + c.load);
    c.load = 0;
    const n = Moon.satellites();
    world.sendMessage(text(n < 4 ? "orbit" : "orbit_all", n));
  }
  const l = e.location, on = people(c);
  if (!on.length) {
    const back = spot(e.dimension, l.x, l.z);
    if (back) e.teleport({ x: back.x + 0.5, y: l.y, z: back.z + 0.5 });
    return phase(c, LANDS);
  }
  const dim = world.getDimension(moon ? "minecraft:overworld" : Land.MOON), known = c[moon ? "home" : "camp"] ?? [Math.floor(l.x), Math.floor(l.z)], pad = Base.padNear(dim.id, known[0], known[1]), to = { x: pad?.x ?? known[0], z: pad?.z ?? known[1] };
  const y = dim.id === Land.MOON ? Land.height(to.x, to.z) + FROM : 300;
  trips.push({ on: on.map((p) => p.id), dim, to, y, keeps: { fuel: c.fuel, load: c.load, home: c.home, camp: c.camp }, since: system.currentTick, yaw: e.getRotation().y });
  all.delete(e.id);
  e.getComponent("minecraft:rideable")?.ejectRiders();
  system.run(() => e.isValid && e.remove());
  for (const p of on) p.teleport({ x: to.x + 0.5, y, z: to.z + 0.5 }, { dimension: dim });
}

/** The people go first. As soon as the land below them is there, the rocket is around them again. */
function trip(o) {
  const on = o.on.map((id) => world.getEntity(id)).filter((p) => p?.isValid && p.dimension.id === o.dim.id);
  if (!on.length) return system.currentTick - o.since > 200 && !o.on.some((id) => world.getEntity(id));
  // Until then they hang there.
  for (const p of on) if (Math.abs(p.location.y - o.y) > 1) p.teleport({ x: o.to.x + 0.5, y: o.y, z: o.to.z + 0.5 });
  if (system.currentTick % 5 || !o.dim.isChunkLoaded({ x: o.to.x, y: 0, z: o.to.z })) return false;
  const at = spot(o.dim, o.to.x, o.to.z);
  if (!at) return false;
  const e = o.dim.spawnEntity(ROCKET, { x: at.x + 0.5, y: Math.max(o.y, at.y + 60), z: at.z + 0.5 }), c = of(e);
  e.setRotation({ x: 0, y: o.yaw });
  Object.assign(c, o.keeps);
  c.waits = { on: o.on, until: system.currentTick + 400 };
  phase(c, LANDS);
  return true;
}

/** Holds still until all are in it: somebody who has just come into a world cannot sit down at once. */
function boards(c) {
  const { e, waits: w } = c, aboard = new Set(riders(e).map((r) => r.id)), late = w.on.map((id) => world.getEntity(id)).filter((p) => p?.isValid && !aboard.has(p.id));
  if (!late.length || system.currentTick > w.until) return void (c.waits = undefined);
  for (const p of late) {
    if (p.dimension.id !== e.dimension.id || Math.hypot(p.location.x - e.location.x, p.location.y - e.location.y, p.location.z - e.location.z) > 2) p.teleport(e.location, { dimension: e.dimension });
    if (system.currentTick % 4 === 0) try { e.getComponent("minecraft:rideable").addRider(p); } catch (x) { /* not yet */ }
  }
}

/** Whether somebody is on the way and must not be hurt by falling. */
export const safe = (p) => trips.some((o) => o.on.includes(p.id)) || [...all.values()].some((c) => c.waits?.on.includes(p.id) || (c.landed > system.currentTick - 60 && riders(c.e).some((r) => r.id === p.id)));

function fly(c) {
  const { e } = c, l = e.location, dim = e.dimension, t = system.currentTick, pilot = people(c)[0];
  c.time++;
  if (c.warned) c.warned--;
  if (c.quiet) c.quiet--;
  if (e.getProperty("ls:burns") !== burns(c)) e.setProperty("ls:burns", burns(c));
  if (c.phase === STANDS) {
    const ground = Air.onGround(e);
    c.speed = ground ? 0 : Math.max(-1, c.speed - (Moon.on(e) ? 0.008 : 0.05));
    push(e, ground ? 0 : c.speed);
    if (ground && t % 10 === 0) {
      const m = Base.padUnder(dim, l);
      if (m && Math.hypot(l.x - m.x - 0.5, l.z - m.z - 0.5) > 0.02) e.teleport({ x: m.x + 0.5, y: l.y, z: m.z + 0.5 });
    }
    if (!pilot) return;
    if (!c.quiet && t % 10 === 0) tell(c, c.fuel < FLIGHT && !creative(pilot) ? "fuel" : "ready", c.fuel);
    if (Air.hands.of(pilot).jump && c.quiet < 30) launch(c, pilot);
  } else if (c.phase === COUNTS) {
    push(e, 0);
    if (!c.alone && !pilot) return phase(c, STANDS);
    if (c.time % 20 === 1) {
      tell(c, "count", Math.floor((COUNT - c.time) / 20) + 1);
      dim.playSound("note.bit", l, { volume: 1 });
    }
    if (burns(c)) smoke(c, l.y);
    if (c.time < COUNT) return;
    phase(c, RISES);
    c.speed = 0;
    tell(c, "liftoff");
  } else if (c.phase === RISES) {
    c.speed = Math.min(UP, c.speed + 0.012);
    push(e, c.speed);
    const g = (top(dim, l.x, l.z) ?? l.y) + 1;
    smoke(c, g);
    if (c.time > 30 && c.time % 5 === 0) tell(c, "rise", Math.max(0, Math.floor(l.y - g)), Math.round(c.speed * 20));
    if (l.y >= (TOP[dim.id] ?? 380)) space(c);
  } else {
    if (c.waits) {
      push(e, 0);
      return boards(c);
    }
    const under = top(dim, l.x, l.z);
    if (under === undefined) return push(e, 0);
    const pad = Base.padUnder(dim, { x: l.x, y: under, z: l.z }), g = under + (pad ? 0.1875 : 1), left = l.y - g;
    c.speed = clamp(left * 0.03 + 0.1, 0.1, DOWN);
    push(e, -Math.min(c.speed, Math.max(0.02, left)));
    smoke(c, g);
    if (c.time % 5 === 0) tell(c, "land", Math.max(0, Math.floor(left)), Math.round(c.speed * 20));
    if (left > 0.06 && !(left < 1.5 && Air.onGround(e))) return;
    phase(c, STANDS);
    c.speed = 0;
    c.quiet = 60;
    c.landed = t;
    tell(c, Moon.on(e) ? "moon" : "earth");
    dim.playSound("random.explode", l, { volume: 0.5, pitch: 0.6 });
  }
}

// ---------------------------------------------------------------- what people do with it

/** Before the game lets somebody get in. True if it should not. */
export function touched({ player: p, target: e, itemStack: s }) {
  if (!isRocket(e)) return false;
  const id = s?.typeId, fuel = id === Base.ROCKET_FUEL, other = Oil.isFuel(id), sat = id === SATELLITE, send = p.isSneaking && !s;
  const c = all.get(e.id);
  if (!fuel && !other && !sat && !send) {
    if (p.isSneaking || (c && c.phase !== STANDS)) return true;
    // The key that got somebody in should not launch it.
    if (c) c.quiet = 45;
    return false;
  }
  system.run(() => {
    if (!e.isValid || !p.isValid) return;
    const c = of(e), sound = (n, pitch) => e.dimension.playSound(n, e.location, { pitch });
    if (c.phase !== STANDS) return;
    if (other) say(p, "wrong");
    else if (fuel) {
      if (c.fuel >= CANS) return say(p, "full");
      c.fuel++;
      swap(p, stack(Oil.EMPTY));
      say(p, "fueled", c.fuel);
      sound("bucket.empty_water", 0.9);
    } else if (sat) {
      if (c.load >= ROOM) return say(p, "sat_full");
      c.load++;
      Air.pay(p, SATELLITE);
      say(p, "loaded", c.load);
      sound("close.iron_trapdoor", 1.2);
    } else if (!c.load || Moon.on(e) || riders(e).length) say(p, "alone");
    else if (launch(c, p)) say(p, "count", COUNT / 20);
    save(c);
  });
  return true;
}

/** Puts one down on the ground. */
export function usedItem(p, item) {
  if (item?.typeId !== ROCKET) return;
  const at = p.getBlockFromViewDirection({ maxDistance: 7, includePassableBlocks: false });
  if (!at?.block || at.face !== "Up") return;
  const b = at.block, dim = p.dimension, pad = Base.padUnder(dim, b), m = pad ?? b;
  for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) for (let y = 1; y < 9; y++) {
    const o = dim.getBlock({ x: m.x + x, y: m.y + y, z: m.z + z });
    if (!o || !(o.isAir || W.isPlant(o.typeId) || W.isSnow(o.typeId))) return;
  }
  const to = { x: m.x + 0.5, y: m.y + (pad ? 0.1875 : 1), z: m.z + 0.5 }, e = dim.spawnEntity(ROCKET, to);
  e.setRotation({ x: 0, y: p.getRotation().y });
  of(e);
  dim.playSound("random.anvil_land", to, { volume: 0.4, pitch: 0.8 });
  Air.pay(p, ROCKET);
}

/** A few blows take one apart, but not while it flies. */
export function struck({ damagingEntity: p, hitEntity: e }) {
  if (!isRocket(e) || !e.isValid || p?.typeId !== "minecraft:player" || riders(e).some((r) => r.id === p.id)) return;
  const c = of(e), t = system.currentTick;
  if (c.phase !== STANDS) return;
  c.hits = t - c.last > 60 ? 1 : c.hits + 1;
  c.last = t;
  e.dimension.playSound("hit.metal", e.location);
  if (!creative(p) && c.hits < HITS) return;
  const out = [[ROCKET, creative(p) ? 0 : 1], [SATELLITE, c.load], [Base.ROCKET_FUEL, c.fuel]];
  for (const [id, n] of out) for (let left = n; left > 0; left--) e.dimension.spawnItem(new ItemStack(id), e.location);
  all.delete(e.id);
  e.remove();
}

export function tick() {
  const t = system.currentTick;
  if (t % 20 === 0) for (const p of world.getAllPlayers()) for (const e of p.dimension.getEntities({ type: ROCKET, location: p.location, maxDistance: 400 })) of(e);
  for (const [id, c] of all) {
    if (!c.e.isValid) all.delete(id);
    else fly(c);
  }
  for (let i = trips.length; i--; ) if (trip(trips[i])) trips.splice(i, 1);
}
