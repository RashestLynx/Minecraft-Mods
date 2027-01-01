import { world, system, ItemStack } from "@minecraft/server";
import { hands, clamp, wrap, rad, creative, pay } from "./aircraft.js";
import { line } from "./phone.js";
import { WORDS } from "./drivewords.js";

/**
 * A steam locomotive on rails that burns coal, and the cars it pulls: one with seats for six, one that holds as much as a
 * large chest. Only the locomotive moves by itself. Its cars are sent to where they belong behind it.
 */
export const LOCOMOTIVE = "ls:locomotive", PASSENGER = "ls:passenger_car", FREIGHT = "ls:freight_car";
const KINDS = [LOCOMOTIVE, PASSENGER, FREIGHT];
/** Blocks a tick, and how much of that it gains and loses in one. */
export const FAST = 0.8, GAINS = 0.006, BRAKES = 0.03, BACK = 0.25;
/** How many ticks under way a piece of coal lasts, how much goes in, and how many cars it pulls. */
export const COAL = 2400, FULL = COAL * 16, CARS = 8;
/** From the middle of the locomotive to that of the first car, and from car to car. */
const FIRST = 3.25, EACH = 3, HALF = 1, HITS = 3;
/** What it keeps of its pace from one tick to the next, sideways and up. */
const KEEPS = 0.91, RISES = 0.98;
const FUELS = { "minecraft:coal": 1, "minecraft:charcoal": 1, "minecraft:coal_block": 9 };
const behind = (n) => FIRST + EACH * n;
const is = (e) => KINDS.includes(e?.typeId);

const text = (key, ...with_) => {
  let i = 0;
  return WORDS[key].replace(/%%|%s/g, (m) => (m === "%%" ? "%" : with_[i++]));
};

// ---------------------------------------------------------------- the track

const N = { x: 0, z: -1 }, S = { x: 0, z: 1 }, E = { x: 1, z: 0 }, O = { x: -1, z: 0 };
/** By rail_direction: the two sides it leads to, and the one that is a block higher. */
const SHAPES = [[N, S], [E, O], [E, O, E], [E, O, O], [N, S, N], [N, S, S], [S, E], [S, O], [N, O], [N, E]];
const same = (a, b) => a.x === b.x && a.z === b.z, turned = (d) => ({ x: -d.x, z: -d.z });

function shape(dim, q) {
  try {
    const b = dim.getBlock(q);
    return /^minecraft:(rail|golden_rail|detector_rail|activator_rail)$/.test(b?.typeId ?? "") ? SHAPES[b.permutation.getState("rail_direction")] : undefined;
  } catch {
    return undefined; // Outside of the world, or not loaded.
  }
}

const loaded = (dim, q) => {
  try {
    return !!dim.getBlock(q);
  } catch {
    return false;
  }
};
const find = (dim, q) => (shape(dim, q) ? q : shape(dim, { ...q, y: q.y - 1 }) ? { ...q, y: q.y - 1 } : undefined);
const edge = (q, s, to) => ({ x: q.x + 0.5 + to.x * 0.5, y: q.y + 0.0625 + (s[2] && same(s[2], to) ? 1 : 0), z: q.z + 0.5 + to.z * 0.5 });
const apart = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);

function piece(dim, q, from, to) {
  const s = shape(dim, q);
  if (!s) return undefined;
  const other = (d) => (same(s[0], d) ? s[1] : same(s[1], d) ? s[0] : undefined);
  if (from) to = other(from);
  else from = other(to);
  if (!from || !to) return undefined;
  const a = edge(q, s, from), b = edge(q, s, to);
  return { q, from, to, a, b, n: apart(a, b) };
}

/** The next block that way: level with this one, a step up at the top of a slope, or a step down. */
function next(dim, at, q, way, ahead) {
  const found = find(dim, { x: q.x + way.x, y: Math.floor(at.y), z: q.z + way.z }), p = found && piece(dim, found, ahead ? turned(way) : undefined, ahead ? undefined : turned(way));
  return p && apart(ahead ? p.a : p.b, at) < 0.1 ? p : undefined;
}

/**
 * From behind the last car to a little ahead of the locomotive. What it has passed stays as it was, so that the cars go the
 * way of the locomotive, whatever somebody does to a switch in between.
 */
export class Rails {
  /** Stands on the rails there, looking about that way. */
  start(dim, l, yaw) {
    this.dim = dim;
    this.track = [];
    const q = find(dim, { x: Math.floor(l.x), y: Math.floor(l.y + 0.1), z: Math.floor(l.z) }), s = q && shape(dim, q);
    if (!s) return false;
    const a = edge(q, s, s[0]), b = edge(q, s, s[1]), first = (a.x - b.x) * -Math.sin(yaw * rad) + (a.z - b.z) * Math.cos(yaw * rad) > 0, p = piece(dim, q, undefined, first ? s[0] : s[1]);
    this.track.push(p);
    this.at = clamp(((l.x - p.a.x) * (p.b.x - p.a.x) + (l.y - p.a.y) * (p.b.y - p.a.y) + (l.z - p.a.z) * (p.b.z - p.a.z)) / p.n, 0, p.n);
    return true;
  }

  long() {
    return this.track.reduce((n, p) => n + p.n, 0);
  }

  /** Sees to it that there is track so far ahead and behind, and says how much there is, at most that. */
  reach(ahead, back) {
    const { dim, track } = this;
    while (this.long() - this.at < ahead && track.length < 200) {
      const last = track[track.length - 1], p = next(dim, last.b, last.q, last.to, true);
      if (!p) break;
      track.push(p);
    }
    while (this.at < back && track.length < 200) {
      const p = next(dim, track[0].a, track[0].q, track[0].from, false);
      if (!p) break;
      track.unshift(p);
      this.at += p.n;
    }
    while (this.at - track[0].n > back + 2) this.at -= track.shift().n;
    while (this.long() - this.at - track[track.length - 1].n > ahead + 2) track.pop();
    return [Math.min(ahead, this.long() - this.at), Math.min(back, this.at)];
  }

  /** Whether nobody took any of it away. */
  whole() {
    return this.track?.length > 0 && this.track.every((p) => shape(this.dim, p.q) || !loaded(this.dim, p.q));
  }

  /** So far ahead of the locomotive, or behind it where that is less than nothing. */
  point(far) {
    let left = this.at + far;
    if (left < 0) return this.track[0].a;
    for (const { a, b, n } of this.track) {
      if (left <= n) return { x: a.x + ((b.x - a.x) * left) / n, y: a.y + ((b.y - a.y) * left) / n, z: a.z + ((b.z - a.z) * left) / n };
      left -= n;
    }
    return this.track[this.track.length - 1].b;
  }

  /** Where something stands whose front and back wheels are on the track, and how it is turned. */
  stand(far) {
    const a = this.point(far + HALF), b = this.point(far - HALF), dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z, flat = Math.hypot(dx, dz);
    return { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2, z: (a.z + b.z) / 2, yaw: flat > 0.1 ? Math.atan2(-dx, dz) / rad : undefined, pitch: flat > 0.1 ? -Math.atan2(dy, flat) / rad : 0 };
  }
}

// ---------------------------------------------------------------- the train

/** What is known of those near somebody. */
const all = new Map();
export function of(e) {
  let c = all.get(e.id);
  if (!c) all.set(e.id, (c = { e, speed: 0, yaw: e.getRotation().y, pitch: 0, fuel: e.getDynamicProperty("ls:fuel") ?? 0, cars: JSON.parse(e.getDynamicProperty("ls:cars") ?? "[]"), rails: new Rails(), chuffs: 0, quiet: 0, whistled: 0, hits: 0, last: -99, hurt: new Map() }));
  c.e = e;
  return c;
}
const saveCars = (c) => c.e.setDynamicProperty("ls:cars", JSON.stringify(c.cars));
const driverOf = (e) => {
  const p = e.getComponent("minecraft:rideable")?.getRiders()[0];
  return p?.typeId === "minecraft:player" ? p : undefined;
};
const percent = (c) => Math.ceil((c.fuel * 100) / FULL);
function say(c, p, key, ...with_) {
  p.onScreenDisplay.setActionBar(text(key, ...with_));
  c.quiet = system.currentTick + 50;
}
const set = (e, what, to, least) => {
  if (Math.abs(e.getProperty(what) - to) > least) e.setProperty(what, Math.round(to * 1000) / 1000);
};

/** Pushes it to where it belongs in the next tick. That way those who look on, and who sit in it, see it glide. */
function send(c, to, pace) {
  const { e } = c, l = e.location, v = e.getVelocity(), d = { x: to.x - l.x, y: to.y - l.y, z: to.z - l.z };
  if (to.yaw !== undefined) c.yaw = to.yaw;
  if (Math.hypot(d.x, d.y, d.z) > 2.5) e.teleport(to, { rotation: { x: 0, y: c.yaw } });
  else if (Math.hypot(d.x, d.y, d.z) > 0.002 || Math.hypot(v.x, v.y, v.z) > 0.002) e.applyImpulse({ x: d.x - v.x * KEEPS, y: d.y - v.y * RISES, z: d.z - v.z * KEEPS });
  if (Math.abs(wrap(e.getRotation().y - c.yaw)) > 0.05) e.setRotation({ x: 0, y: c.yaw });
  set(e, "ls:pitch", clamp(to.pitch, -60, 60), 0.3);
  set(e, "ls:pace", clamp(pace, -3, 3), 0.004);
}

function drive(c) {
  const { e, rails } = c, t = system.currentTick, p = driverOf(e);
  const cars = c.cars.map((id) => world.getEntity(id));
  if (!rails.whole() && !rails.start(e.dimension, e.location, c.yaw)) {
    c.speed = 0;
    return halt(e), cars.forEach(halt);
  }
  const tail = c.cars.length ? behind(c.cars.length - 1) + HALF : HALF, keys = p ? hands.of(p) : { ahead: 0 }, free = !!p && creative(p), power = !!p && (c.fuel > 0 || free);
  if (power && keys.ahead > 0.1) c.speed += c.speed < 0 ? BRAKES : GAINS * (1.3 - c.speed / FAST);
  else if (keys.ahead < -0.1) c.speed = c.speed > 0.03 ? c.speed - BRAKES : power ? Math.max(-BACK, c.speed - GAINS) : c.speed * 0.9;
  else c.speed = c.speed * 0.99 - Math.sign(c.speed) * Math.min(Math.abs(c.speed), 0.001);
  c.speed = clamp(c.speed, -BACK, FAST);
  if (Math.abs(c.speed) < 0.003) c.speed = 0;
  // From where the track ends it goes no further, neither with its front nor with its last car.
  const [front, back] = rails.reach(HALF + FAST + 0.2, tail + BACK + 0.2), goes = clamp(c.speed, -Math.max(0, back - tail), Math.max(0, front - HALF));
  if (goes !== c.speed) {
    if (Math.abs(c.speed) > 0.1) e.dimension.playSound("random.anvil_land", e.location, { volume: 0.5, pitch: 0.6 });
    if (p) say(c, p, "end");
    c.speed = 0;
  }
  rails.at += goes;
  send(c, rails.stand(0), goes);
  cars.forEach((o, i) => o?.isValid && send(of(o), rails.stand(-behind(i)), goes));
  if (c.speed && !free) c.fuel = Math.max(0, c.fuel - 1);
  if (t % 40 === 0 && e.getDynamicProperty("ls:fuel") !== c.fuel) e.setDynamicProperty("ls:fuel", c.fuel);
  if (Math.abs(c.speed) > 0.15) hits(c, p);
  steams(c, p, keys);
  if (p && t % 5 === 0 && t > c.quiet) line(p, text("train_hud", Math.round(Math.abs(c.speed) * 20), percent(c), c.cars.length));
}

const PASSIVE = /^minecraft:(item|xp_orb|arrow|painting|armor_stand|leash_knot|.*boat|.*minecart)$/;
/** Who stands on the track gets out of the way, one way or the other. */
function hits(c, p) {
  const { e } = c, { x, y, z } = e.location, a = { x: -Math.sin(c.yaw * rad) * Math.sign(c.speed), z: Math.cos(c.yaw * rad) * Math.sign(c.speed) }, fast = Math.abs(c.speed);
  for (const o of e.dimension.getEntities({ location: { x: x + a.x * 1.6, y: y + 0.5, z: z + a.z * 1.6 }, maxDistance: 1.5, excludeTypes: ["minecraft:player"], excludeFamilies: ["inanimate"] })) {
    if (PASSIVE.test(o.typeId) || !o.getComponent("minecraft:health") || o.getComponent("minecraft:riding") || o.hasTag("ls_tame") || o.getComponent("minecraft:is_tamed") || o.getComponent("minecraft:tamemount")?.isTamed) continue;
    if (!o.applyDamage(fast * 20, { cause: "entityAttack", ...(p ? { damagingEntity: p } : {}) })) continue;
    try {
      o.applyImpulse({ x: a.x * fast, y: 0.35, z: a.z * fast });
    } catch (err) {}
    e.dimension.playSound("game.player.attack.strong", e.location, { pitch: 0.7 });
  }
}

function steams(c, p, keys) {
  const { e } = c, t = system.currentTick, { x, y, z } = e.location, dim = e.dimension, stack = { x: x - Math.sin(c.yaw * rad) * 1.06, y: y + 2.35, z: z + Math.cos(c.yaw * rad) * 1.06 };
  const puff = (what) => {
    try {
      dim.spawnParticle(what, stack);
    } catch (err) {} // Nobody near enough to see it.
  };
  c.chuffs += Math.abs(c.speed);
  if (c.chuffs > 1.1) {
    c.chuffs = 0;
    dim.playSound("ls.train_chuff", e.location, { volume: 0.7, pitch: 0.9 + Math.random() * 0.15 });
    puff("minecraft:campfire_smoke_particle");
  } else if (c.fuel > 0 && t % 12 === 0) puff("minecraft:basic_smoke_particle");
  if (p && keys.jump && c.whistled < t && c.fuel > 0) {
    c.whistled = t + 30;
    dim.playSound("ls.train_whistle", e.location, { volume: 4 });
    puff("minecraft:water_evaporation_bucket_emitter");
  }
}

/** Without anybody who sends them they would float on for a while. */
const halt = (e) => e?.isValid && e.clearVelocity();

/** Behind the last car of a train nearby, or on its own again. Says what there is to say about it. */
export function couple(e) {
  const near = e.dimension.getEntities({ type: LOCOMOTIVE, location: e.location, maxDistance: 40 }).map(of), by = near.find((t) => t.cars.includes(e.id));
  if (by) {
    // What hung behind it stays behind with it.
    by.cars.splice(by.cars.indexOf(e.id)).forEach((id) => halt(world.getEntity(id)));
    saveCars(by);
    e.dimension.playSound("leashknot.break", e.location, { pitch: 0.8 });
    return "uncoupled";
  }
  let why = "no_train";
  for (const t of near.sort((a, b) => apart(a.e.location, e.location) - apart(b.e.location, e.location))) {
    if (!t.rails.whole() && !t.rails.start(t.e.dimension, t.e.location, t.yaw)) continue;
    const to = behind(t.cars.length);
    if (t.rails.reach(HALF + 1, to + HALF)[1] < to + HALF - 0.01) {
      if (apart(t.e.location, e.location) < to + 4) why = "no_track";
      continue;
    }
    if (apart(t.rails.point(-to), e.location) > 4) continue;
    if (t.cars.length >= CARS) return "long";
    t.cars.push(e.id);
    saveCars(t);
    e.dimension.playSound("leashknot.place", e.location, { pitch: 0.7 });
    return "coupled";
  }
  return why;
}

// ---------------------------------------------------------------- what people do with it

/** Before the game's own answer. True if that should not come. */
export function touched({ player: p, target: e, itemStack: s }) {
  if (!is(e)) return false;
  const engine = e.typeId === LOCOMOTIVE, n = engine ? FUELS[s?.typeId] : 0;
  if (!n && !(p.isSneaking && !engine)) {
    if (engine) system.run(() => {
      if (!e.isValid || !p.isValid || driverOf(e)?.id !== p.id) return;
      const c = of(e);
      say(c, p, c.fuel > 0 || creative(p) ? "train" : "no_coal");
    });
    return false;
  }
  system.run(() => {
    if (!e.isValid || !p.isValid) return;
    const c = of(e);
    if (!n) return say(c, p, couple(e));
    if (c.fuel > FULL - COAL) return say(c, p, "coal_full");
    c.fuel = Math.min(FULL, c.fuel + n * COAL);
    e.setDynamicProperty("ls:fuel", c.fuel);
    pay(p, s.typeId);
    say(c, p, "coal", percent(c));
    e.dimension.playSound("dig.gravel", e.location, { pitch: 0.8 });
  });
  return true;
}

/** It goes on rails only. A car that is put down behind a train is part of it at once. */
export function usedItem(p, item) {
  if (!KINDS.includes(item?.typeId)) return;
  const hit = p.getBlockFromViewDirection({ maxDistance: 7, includePassableBlocks: true });
  if (!hit?.block) return;
  const b = hit.block, dim = p.dimension, yaw = p.getRotation().y, q = find(dim, { x: b.x, y: b.y, z: b.z }) ?? find(dim, { x: b.x, y: b.y + 1, z: b.z }), rails = new Rails();
  if (!q || !rails.start(dim, { x: q.x + 0.5, y: q.y + 0.0625, z: q.z + 0.5 }, yaw)) return p.onScreenDisplay.setActionBar(text("rails"));
  rails.reach(HALF, HALF);
  const to = rails.stand(0), e = dim.spawnEntity(item.typeId, to), c = of(e);
  c.yaw = to.yaw ?? yaw;
  e.setRotation({ x: 0, y: c.yaw });
  e.setProperty("ls:pitch", clamp(to.pitch, -60, 60));
  dim.playSound("random.anvil_land", to, { volume: 0.5, pitch: 1.1 });
  if (item.typeId !== LOCOMOTIVE) say(c, p, couple(e));
  pay(p, item.typeId);
}

/** A few blows take one apart. What lies in it falls out. */
export function struck({ damagingEntity: p, hitEntity: e }) {
  if (!is(e) || !e.isValid || p?.typeId !== "minecraft:player" || p.getComponent("minecraft:riding")?.entityRidingOn?.id === e.id) return;
  const c = of(e), t = system.currentTick, dim = e.dimension, at = e.location;
  c.hits = t - c.last > 60 ? 1 : c.hits + 1;
  c.last = t;
  dim.playSound("hit.metal", at);
  if (!creative(p) && c.hits < HITS) return;
  for (const o of dim.getEntities({ type: LOCOMOTIVE, location: at, maxDistance: 40 }).map(of)) if (o.cars.includes(e.id)) o.cars.splice(o.cars.indexOf(e.id)).forEach((id) => halt(world.getEntity(id))), saveCars(o);
  c.cars.forEach((id) => halt(world.getEntity(id)));
  const bag = e.getComponent("minecraft:inventory")?.container;
  for (let i = 0; i < (bag?.size ?? 0); i++) {
    const s = bag.getItem(i);
    if (s) dim.spawnItem(s, at);
  }
  bag?.clearAll();
  if (!creative(p)) dim.spawnItem(new ItemStack(e.typeId), at);
  all.delete(e.id);
  e.remove();
}

export function tick() {
  if (system.currentTick % 20 === 0) for (const p of world.getAllPlayers()) for (const e of p.dimension.getEntities({ type: LOCOMOTIVE, location: p.location, maxDistance: 96 })) of(e);
  for (const [id, c] of all) {
    if (!c.e.isValid) all.delete(id);
    else if (c.e.typeId === LOCOMOTIVE) drive(c);
  }
}
