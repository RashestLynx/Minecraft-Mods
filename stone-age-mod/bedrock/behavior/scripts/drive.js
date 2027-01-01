import { world, system, ItemStack } from "@minecraft/server";
import * as Oil from "./oil.js";
import * as W from "./world.js";
import * as Horse from "./horse.js";
import { hands, clamp, wrap, rad, creative, ray, pay, onGround, CAN, TANK } from "./aircraft.js";
import * as Gps from "./gps.js";
import * as Moon from "./moon.js";
import * as Base from "./base.js";
import { shine } from "./flashlight.js";
import { line } from "./phone.js";
import { WORDS } from "./drivewords.js";

/**
 * A car that turns towards where its driver looks, one for the moon that the sun charges, a wagon that two horses pull, with room for four, a faster chariot
 * with two who stand in it, and a storage trailer behind one horse, donkey or mule. Rubber for the tires runs out of trees.
 */
const CAR = "ls:car", ROVER = "ls:moon_rover", WAGON = "ls:wagon", TRAILER = "ls:storage_trailer", CHARIOT = "ls:chariot", KINDS = [CAR, ROVER, WAGON, TRAILER, CHARIOT], TAP = "ls:tree_tap";
/** Blocks a tick, and how much of that the car gains and loses in one. */
export const FAST = 0.9, GAINS = 0.012, BRAKES = 0.035, BACK = 0.2;
/** The rover: what its battery holds, what a tick of driving takes of it, and what the sun and a base nearby give. */
export const BATTERY = 24000, FASTEST = 0.6, USES = 2, SUN = 1, BASE = 4;
const isCar = (e) => e.typeId === CAR || e.typeId === ROVER, tankOf = (e) => (e.typeId === ROVER ? BATTERY : TANK), fastOf = (e) => (e.typeId === ROVER ? FASTEST : FAST);
/** How far ahead of the wheels the animals go, how far apart, where the harness tears, and from where they are hitched. */
const POLE = { [WAGON]: 3.4, [TRAILER]: 2.7, [CHARIOT]: 2.7 }, APART = 2.02, TEARS = 9, NEAR = 10;
const HITS = 3;
/** How much of its pace something keeps from one tick to the next, on the ground and in the air. */
const ROLLS = 0.546, FLIES = 0.91;
const stood = new Map();
/** How much it has left of the pace we see, going by where it was when it moved. */
function keeps(e) {
  const was = stood.get(e.id) ?? e.isOnGround;
  stood.set(e.id, e.isOnGround);
  return was ? ROLLS : FLIES;
}

const text = (key, ...with_) => {
  let i = 0;
  return WORDS[key].replace(/%%|%s/g, (m) => (m === "%%" ? "%" : with_[i++]));
};
const isOurs = (e) => KINDS.includes(e?.typeId), wagon = (e) => e.typeId === WAGON || e.typeId === CHARIOT, needs = (e) => (wagon(e) ? 2 : 1);
const flat = (a, b) => Math.hypot(a.x - b.x, a.z - b.z);
const ahead = (yaw) => ({ x: -Math.sin(yaw * rad), z: Math.cos(yaw * rad) });
const driverOf = (e) => {
  const p = e.getComponent("minecraft:rideable")?.getRiders()[0];
  return p?.typeId === "minecraft:player" ? p : undefined;
};
const called = (e) => e.nameTag || { horse: "Your horse", donkey: "Your donkey", mule: "Your mule" }[e.typeId.slice(10)];

/** The harness fastens to the saddle and the bridle. */
const saddled = (h) => !!h.getComponent("minecraft:is_saddled") || h.getComponent("minecraft:inventory")?.container?.getItem(0)?.typeId === "minecraft:saddle";
const SIZES = { "minecraft:donkey": 0.79, "minecraft:mule": 0.84 };

/** What is known of those near somebody. */
const all = new Map();
function of(e) {
  let c = all.get(e.id);
  if (!c) {
    c = { e, speed: 0, turns: 0, yaw: e.getRotation().y, fuel: e.getDynamicProperty("ls:fuel") ?? 0, team: JSON.parse(e.getDynamicProperty("ls:team") ?? "[]"), quiet: 0, phase: Math.floor(Math.random() * 20), hits: 0, last: -99, lost: 0, pitch: 0, heads: 0, pace: 0 };
    all.set(e.id, c);
  }
  c.e = e;
  return c;
}
const saveTeam = (c) => c.e.setDynamicProperty("ls:team", JSON.stringify(c.team));
export const teamOf = (e) => of(e).team;
export const stateOf = (e) => of(e);
const percent = (c) => Math.ceil((c.fuel * 100) / tankOf(c.e));
function say(c, p, key, ...with_) {
  p.onScreenDisplay.setActionBar(text(key, ...with_));
  c.quiet = system.currentTick + 50;
}
const set = (e, what, to, least = 0.004) => {
  if (Math.abs(e.getProperty(what) - to) > least) e.setProperty(what, Math.round(to * 1000) / 1000);
};

// ---------------------------------------------------------------- going over the ground

/** How fast it has to rise for what is right ahead: a ramp in place of a step. Undefined where there is nothing to climb. */
function climb(e, vx, vz) {
  const fast = Math.hypot(vx, vz), { x, y, z } = e.location;
  if (fast < 0.01) return undefined;
  const dx = vx / fast, dz = vz / fast, half = e.typeId === TRAILER ? 0.7 : 0.9;
  let top = -999;
  for (const far of [half * 0.6, half + fast * 6]) for (const s of [-half * 0.9, 0, half * 0.9]) {
    const at = { x: x + dx * far - dz * s, y: y + 1.3, z: z + dz * far + dx * s }, hit = ray(e.dimension, at, { x: 0, y: -1, z: 0 }, 2);
    if (hit) top = Math.max(top, hit.block.y + (hit.faceLocation.y || 1));
  }
  const high = top - y;
  if (high > 1.1 || high < -0.3) return undefined;
  // Each tick the game takes some of it away again.
  if (high <= 0.02) return high < -0.05 || onGround(e) ? undefined : 0;
  return clamp(high * 0.4, 0.2, 0.3) + 0.08;
}

/** On the moon it comes off every bump, and floats down again: we give back most of what the game takes. */
function floats(c, up, now) {
  if (up === undefined && !onGround(c.e)) c.e.applyImpulse({ x: 0, y: 0.0668 - Math.max(0, now.y - 0.13), z: 0 });
}

/** Moves it by a tick. The game pulls it down, and we lift it over steps. */
function roll(c, vx, vz) {
  const { e } = c, now = e.getVelocity(), up = climb(e, vx, vz), l = e.location, left = keeps(e);
  // Standing still it needs no push at all, so that nothing trembles.
  if (vx || vz || Math.hypot(now.x, now.z) > 0.002) e.applyImpulse({ x: vx - now.x * left, y: up === undefined ? 0 : up - now.y, z: vz - now.z * left });
  if (e.typeId === ROVER && Moon.on(e)) floats(c, up, now);
  if (Math.abs(wrap(e.getRotation().y - c.yaw)) > 0.05) e.setRotation({ x: 0, y: c.yaw });
  const w = c.was ?? l, a = ahead(c.yaw), went = (l.x - w.x) * a.x + (l.z - w.z) * a.z, dy = l.y - w.y;
  c.was = l;
  c.gone = Math.abs(went) > 3 ? 0 : went;
  c.pitch += ((Math.abs(c.gone) < 0.03 ? 0 : clamp((-Math.atan2(dy, Math.abs(c.gone)) / rad) * Math.sign(c.gone), -40, 40)) - c.pitch) * 0.25;
  set(e, "ls:pace", clamp(c.gone, -3, 3));
  set(e, "ls:pitch", c.pitch);
}

// ---------------------------------------------------------------- the car

/** What fills the rover's battery where it stands. */
export function charges(e) {
  const l = e.location, dim = e.dimension, moon = Moon.on(e), time = world.getTimeOfDay();
  if (Base.lineAt(dim, l) || Base.airAt(dim, { x: l.x, y: l.y + 1, z: l.z })) return BASE;
  if ((dim.getTopmostBlock({ x: l.x, z: l.z })?.y ?? 999) > l.y + 0.5 || time > 12000) return 0;
  return moon || (dim.id === "minecraft:overworld" && dim.getWeather() === "Clear") ? SUN : 0;
}

function rover(c, p, t) {
  const { e } = c;
  if (t % 20 === c.phase) {
    c.by = charges(e);
    if (c.by && c.fuel < BATTERY) {
      c.fuel = Math.min(BATTERY, c.fuel + c.by * 20);
      if (!p) e.setDynamicProperty("ls:fuel", c.fuel);
    }
  }
  if (!p || c.fuel <= 0) return;
  const a = ahead(c.yaw), { x, y, z } = e.location;
  if (t % 2 === 0) for (const far of [3, 9]) shine(e.dimension, { x: x + a.x * far, y: y + 1.2, z: z + a.z * far }, far === 3);
  if (t % 3 === 0 && Moon.on(e) && Math.abs(c.gone ?? 0) > 0.12 && e.isOnGround) for (const s of [-1, 1]) Moon.dust(e.dimension, { x: x - a.x * 1.1 - a.z * 0.85 * s, y, z: z - a.z * 1.1 + a.x * 0.85 * s }, 10 + 24 * Math.abs(c.gone), a.x * Math.sign(c.gone), a.z * Math.sign(c.gone), 0.12, Math.abs(c.gone) * 20);
}

function car(c) {
  const { e } = c, p = driverOf(e), isRover = e.typeId === ROVER, most_ = fastOf(e), power = !!p && (isRover || !Moon.on(e)) && (c.fuel > 0 || creative(p)), keys = p ? hands.of(p) : { ahead: 0, side: 0 }, t = system.currentTick;
  if (isRover) rover(c, p, t);
  // Its trunk opens only where nobody could get in instead, so for somebody who sneaks up to it the seats are out.
  if (t % 2 === 0) {
    const seats = e.getComponent("minecraft:rideable"), sneaks = !seats?.getRiders().length && e.dimension.getPlayers({ location: e.location, maxDistance: 7 }).some((q) => q.isSneaking);
    if (sneaks === !!seats) e.triggerEvent(sneaks ? "ls:trunk" : "ls:seats");
  }
  if (!p && !c.speed && t % 4) return;
  // Where something stopped it, it is slower than it thinks.
  if (c.speed && Math.abs(c.gone ?? 0) < Math.abs(c.speed) * 0.4) {
    if (++c.stuck > 3) c.speed *= 0.4;
  } else c.stuck = 0;
  if (power && keys.ahead > 0.1) c.speed += c.speed < 0 ? BRAKES : GAINS * (1.3 - c.speed / most_);
  else if (keys.ahead < -0.1) c.speed = c.speed > 0.03 ? Math.max(0, c.speed - BRAKES) : power ? Math.max(-BACK, c.speed - 0.01) : c.speed * 0.9;
  else c.speed *= 0.975;
  c.speed = clamp(c.speed, -BACK, most_);
  if (e.isInWater) c.speed *= 0.85;
  if (Math.abs(c.speed) < 0.004) c.speed = 0;
  // Standing it does not turn, and at full speed the bends are wide.
  const look = p ? (keys.look ?? p.getRotation()).y : c.yaw, most = clamp(Math.abs(c.speed) / 0.25, 0, 1) * (6 - (2.5 * Math.abs(c.speed)) / most_);
  c.turns = c.speed ? c.turns + (clamp(wrap(look - c.yaw) * 0.16, -most, most) - c.turns) * 0.3 : 0;
  c.yaw = wrap(c.yaw + c.turns);
  const a = ahead(c.yaw);
  roll(c, a.x * c.speed, a.z * c.speed);
  set(e, "ls:steer", c.speed ? clamp((c.turns / Math.max(0.05, Math.abs(c.speed))) * 6, -32, 32) : 0);
  if (!p) return;
  const fast = Math.abs(c.gone);
  if (power && !creative(p) && fast > 0.01) c.fuel = Math.max(0, c.fuel - (isRover ? USES : 1));
  if (t % 40 === 0) e.setDynamicProperty("ls:fuel", c.fuel);
  if (power && t % 12 === 0) e.dimension.playSound("ls.car_engine", e.location, { volume: isRover ? 0.12 : 0.6, pitch: (isRover ? 1.4 : 0.75) + Math.min(1, fast) * 0.75 });
  if (t % 5 === 0 && t > c.quiet && !Gps.hushed(p)) line(p, (isRover ? text("rover_hud", Math.round(fast * 20), percent(c)) + (c.by === BASE ? WORDS.at_base : c.by ? WORDS.in_sun : "") : text("hud", Math.round(fast * 20), percent(c))) + Gps.dial(p));
  if (fast > 0.35 && t % 2 === 0) runsOver(c, p, a, fast);
}

const PASSIVE = /^minecraft:(item|xp_orb|arrow|painting|armor_stand|leash_knot|.*boat|.*minecart)$/;
function runsOver(c, p, a, fast) {
  const { e } = c, { x, y, z } = e.location, inside = new Set((e.getComponent("minecraft:rideable")?.getRiders() ?? []).map((r) => r.id));
  for (const o of e.dimension.getEntities({ location: { x: x + a.x * 1.4, y: y + 0.5, z: z + a.z * 1.4 }, maxDistance: 1.6, excludeTypes: ["minecraft:player"], excludeFamilies: ["inanimate"] })) {
    if (inside.has(o.id) || PASSIVE.test(o.typeId) || !o.getComponent("minecraft:health") || o.hasTag("ls_tame") || o.getComponent("minecraft:is_tamed") || o.getComponent("minecraft:tamemount")?.isTamed) continue;
    if (!o.applyDamage(fast * 14, { cause: "entityAttack", damagingEntity: p })) continue;
    try {
      o.applyImpulse({ x: a.x * fast, y: 0.35, z: a.z * fast });
    } catch (err) {}
    e.dimension.playSound("game.player.attack.strong", e.location, { pitch: 0.7 });
  }
}

// ---------------------------------------------------------------- what animals pull

const leads = (h) => !!h.getComponent("minecraft:rideable")?.getRiders()[0] || !!h.getComponent("minecraft:leashable")?.isLeashed || Horse.isCalled(h);

/** Its place in the harness: one left and one right of the pole, or alone before the trailer. */
function slot(c, middle, yaw, n) {
  if (!wagon(c.e)) return middle;
  const a = ahead(yaw), s = n === 0 ? APART / 2 : -APART / 2;
  return { x: middle.x + a.z * s, z: middle.z - a.x * s };
}

/** How far its place moved since the last tick. In a bend the outer one has further to go, so that they stay side by side. */
function stride(c, i, to, goes) {
  const was = (c.places ??= [])[i], t = system.currentTick;
  c.places[i] = { ...to, t };
  return was?.t === t - 1 && flat(was, to) < 1.5 ? { x: to.x - was.x, z: to.z - was.z } : goes;
}

const looks = new Map();
/** Has an animal walk to its place in the harness. Slowed down it goes nowhere by itself and looks where the team is going, and our push is no weaker. */
function hold(h, to, yaw, goes) {
  if (system.currentTick % 20 === 0 || !h.getEffect("slowness")) h.addEffect("slowness", 40, { amplifier: 9, showParticles: false });
  const l = h.location, v = h.getVelocity(), dx = to.x - l.x, dz = to.z - l.z, far = Math.hypot(dx, dz), still = !goes.x && !goes.z, by = far < (still ? 0.12 : 0.01) ? 0 : Math.min(0.3, far * (still ? 0.25 : 0.5)) / far;
  const x = goes.x + dx * by, z = goes.z + dz * by, fast = Math.hypot(x, z);
  let up = 0;
  if (fast > 0.02 && h.isOnGround) {
    const step = ray(h.dimension, { x: l.x + (x / fast) * 1.1, y: l.y + 1.3, z: l.z + (z / fast) * 1.1 }, { x: 0, y: -1, z: 0 }, 2);
    const high = step ? step.block.y + (step.faceLocation.y || 1) - l.y : 0;
    if (high > 0.3 && high < 1.1) up = 0.45;
  }
  const left = keeps(h);
  h.applyImpulse({ x: x - v.x * left, y: up, z: z - v.z * left });
  // Which way it looked is kept here: what the game answers lags behind, and the two would drift apart.
  const was = looks.get(h.id), r = was && system.currentTick - was.t < 5 ? was.yaw : h.getRotation().y, now = wrap(r + clamp(wrap(yaw - r), -10, 10));
  looks.set(h.id, { yaw: now, t: system.currentTick });
  h.setRotation({ x: 0, y: now });
  // Where it turns its head to look at somebody, its whole body would follow. Only this sets both straight.
  const s = h.getViewDirection();
  if (Math.abs(wrap(Math.atan2(-s.x, s.z) / rad - now)) > 4) h.teleport(l, { rotation: { x: 0, y: now }, keepVelocity: true });
}

function lose(c, id) {
  c.team = c.team.filter((i) => i !== id);
  c.lost = 0;
  looks.delete(id);
  stood.delete(id);
  saveTeam(c);
  c.e.dimension.playSound("leashknot.break", c.e.location, { pitch: 0.8 });
  const p = driverOf(c.e);
  if (p) say(c, p, "lost");
}

function cart(c) {
  const { e } = c, pole = POLE[e.typeId], pull = [];
  for (const id of c.team) {
    const h = world.getEntity(id);
    if (h?.isValid && !Horse.isDown(h) && h.dimension.id === e.dimension.id) {
      if (flat(h.location, e.location) > TEARS + 3 || (system.currentTick % 20 === 0 && !saddled(h))) lose(c, id);
      else pull.push(h);
    } else if (++c.lost > 200) lose(c, id);
  }
  if (pull.length === c.team.length) c.lost = 0;
  const on = pull.length === needs(e);
  if (e.getProperty("ls:hitched") !== on) e.setProperty("ls:hitched", on);
  const l = e.location, front = (yaw) => ({ x: l.x + ahead(yaw).x * pole, z: l.z + ahead(yaw).z * pole });
  if (!on) {
    for (const h of pull) if (!leads(h)) hold(h, slot(c, front(c.yaw), c.yaw, 0), c.yaw, { x: 0, z: 0 });
    c.spot = undefined;
    return roll(c, 0, 0);
  }
  dress(c, pull);
  const first = pull.findIndex(leads);
  if (first >= 0) {
    c.spot = undefined;
    const f = pull[first], yaw = f.getRotation().y, v = f.getVelocity(), off = slot(c, { x: 0, z: 0 }, yaw, first), middle = { x: f.location.x - off.x, z: f.location.z - off.z };
    pull.forEach((h, i) => i !== first && hold(h, slot(c, middle, yaw, i), yaw, stride(c, i, slot(c, middle, yaw, i), v)));
  } else {
    if (!c.spot) Object.assign(c, { heads: c.yaw, pace: 0, turns: 0, spot: front(c.yaw) });
    const p = wagon(e) ? driverOf(e) : undefined, keys = p ? hands.of(p) : { ahead: 0 }, chariot = e.typeId === CHARIOT;
    const most = Math.min(...pull.map((h) => h.getComponent("minecraft:movement").defaultValue)) * (chariot ? 2.5 : 1.8), behind = Math.max(...pull.map((h, i) => flat(h.location, slot(c, c.spot, c.heads, i))));
    c.pace += clamp((keys.ahead > 0.1 ? most : 0) - c.pace, keys.ahead < -0.1 ? -0.03 : -0.012, 0.01);
    if (c.pace < 0.004) c.pace = 0;
    // Where one of them does not get on, the others wait.
    if (behind > 1.2) c.pace *= 0.7;
    const bend = p && c.pace ? clamp(c.pace / 0.15, 0, 1) * (chariot ? 4.5 : 3) : 0;
    if (chariot && c.pace > 0.18 && system.currentTick % 2 === 0) mow(c, p, pull);
    c.turns += ((p ? clamp(wrap((keys.look ?? p.getRotation()).y - c.heads) * 0.12, -bend, bend) : 0) - c.turns) * 0.25;
    c.heads = wrap(c.heads + c.turns);
    const a = ahead(c.heads), goes = { x: a.x * c.pace, z: a.z * c.pace };
    c.spot = { x: c.spot.x + goes.x, z: c.spot.z + goes.z };
    pull.forEach((h, i) => hold(h, slot(c, c.spot, c.heads, i), c.heads, stride(c, i, slot(c, c.spot, c.heads, i), goes)));
  }
  const dx = pull.reduce((s, h) => s + h.location.x, 0) / pull.length - l.x, dz = pull.reduce((s, h) => s + h.location.z, 0) / pull.length - l.z, far = Math.hypot(dx, dz);
  if (far < 0.5) return roll(c, 0, 0);
  c.yaw = wrap(c.yaw + clamp(wrap(Math.atan2(-dx, dz) / rad - c.yaw) * 0.5, -8, 8));
  // The team was seen as it stood a tick ago, so its pace is part of the pull. It rolls back only when they push it.
  let step = far - pole;
  step = step > 0.02 ? Math.min(step * 0.5 + (c.pulls ?? 0) * 0.5, 1.2) : step < -0.08 ? Math.max(step + 0.08, -0.2) : 0;
  c.pulls = Math.max(0, step);
  roll(c, (dx / far) * step, (dz / far) * step);
}

/** The blades on its wheels cut whoever is an enemy and stands beside its way. */
function mow(c, p, pull) {
  const { e } = c, l = e.location, inside = new Set([...(e.getComponent("minecraft:rideable")?.getRiders() ?? []), ...pull].map((r) => r.id));
  for (const o of e.dimension.getEntities({ location: l, maxDistance: 2.4, families: ["monster"], excludeTags: ["ls_tame"] })) {
    if (inside.has(o.id) || !o.applyDamage(4 + c.pace * 12, { cause: "entityAttack", ...(p ? { damagingEntity: p } : {}) })) continue;
    const far = flat(o.location, l) || 1;
    try {
      o.applyImpulse({ x: ((o.location.x - l.x) / far) * 0.6, y: 0.3, z: ((o.location.z - l.z) / far) * 0.6 });
    } catch (err) {}
    e.dimension.playSound("game.player.attack.strong", l, { pitch: 1.2 });
  }
}

/** For the harness: where each animal stands from here, how it holds its head, and who holds the reins. */
function dress(c, pull) {
  const { e } = c, l = e.location, a = ahead(c.yaw), p = wagon(e) ? driverOf(e) : undefined;
  pull.forEach((h, i) => {
    const k = "ls:" + "ab"[i], dx = h.location.x - l.x, dz = h.location.z - l.z, yaw = looks.get(h.id)?.t >= system.currentTick - 2 ? looks.get(h.id).yaw : h.getRotation().y, v = h.getViewDirection();
    set(e, k + "x", clamp(dx * a.z - dz * a.x, -12, 12), 0.01);
    set(e, k + "z", clamp(-(dx * a.x + dz * a.z), -12, 12), 0.01);
    set(e, k + "yaw", clamp(wrap(yaw - c.yaw), -90, 90), 0.4);
    set(e, k + "hy", clamp(wrap(Math.atan2(-v.x, v.z) / rad - yaw), -75, 75), 0.8);
    set(e, k + "hp", clamp(-Math.asin(clamp(v.y, -1, 1)) / rad, -60, 60), 0.8);
  });
  set(e, "ls:size", SIZES[pull[0].typeId] ?? 1);
  if (!wagon(e)) return;
  if (e.getProperty("ls:driven") !== !!p) e.setProperty("ls:driven", !!p);
  if (!p) return;
  set(e, "ls:look", clamp(wrap(p.getRotation().y - c.yaw), -45, 45), 1);
  if (c.holds !== p.id || system.currentTick % 100 === 0) p.playAnimation("animation.ls.reins", { controller: "ls.reins", blendOutTime: 0.2, stopExpression: "!q.is_riding" });
  c.holds = p.id;
}

/** Hitches up what stands close by, or lets go. */
export function hitch(p, e) {
  const c = of(e), two = wagon(e), taken = new Set([...all.values()].flatMap((o) => o.team));
  const around = ["minecraft:horse", "minecraft:donkey", "minecraft:mule"].flatMap((type) => e.dimension.getEntities({ type, location: e.location, maxDistance: NEAR }))
    .filter((h) => Horse.isTame(h) && !Horse.isDown(h) && !h.getComponent("minecraft:is_baby") && (Horse.ownerOf(h) ?? p.id) === p.id && !c.team.includes(h.id));
  const strong = around.filter((h) => !two || h.typeId === "minecraft:horse");
  let fit = strong.filter(saddled).filter((h) => !taken.has(h.id)).sort((a, b) => flat(a.location, e.location) - flat(b.location, e.location)).slice(0, needs(e) - c.team.length);
  if (!fit.length && c.team.length) {
    c.team = [];
    saveTeam(c);
    e.dimension.playSound("leashknot.break", e.location, { pitch: 0.9 });
    return say(c, p, "unhitched");
  }
  if (!fit.length) return say(c, p, !around.length ? "nobody" : !strong.length ? "no_donkey" : !strong.some(saddled) ? "no_saddle" : "busy");
  // On which side somebody already stands, there they go.
  if (!c.team.length && fit.length === 2) {
    const a = ahead(c.yaw), left = (h) => (h.location.x - e.location.x) * a.z - (h.location.z - e.location.z) * a.x;
    fit = fit.sort((x, y) => left(y) - left(x));
  }
  for (const h of fit) {
    c.team.push(h.id);
    if (Horse.ownerOf(h) === undefined) h.setDynamicProperty("ls:owner", p.id);
    const rope = h.getComponent("minecraft:leashable");
    if (rope?.isLeashed) {
      rope.unleash();
      h.dimension.spawnItem(new ItemStack("minecraft:lead"), h.location);
    }
  }
  c.spot = undefined;
  saveTeam(c);
  e.dimension.playSound("leashknot.place", e.location, { pitch: 0.9 });
  say(c, p, c.team.length < needs(e) ? "one_more" : "hitched", fit.map(called).join(", "));
}

// ---------------------------------------------------------------- what people do with them

/** Before the game's own answer. True if that should not come. */
export function touched({ player: p, target: e, itemStack: s }) {
  if (!isOurs(e)) return false;
  const kind = e.typeId, can = kind === CAR && !p.isSneaking && Oil.isFuel(s?.typeId);
  // Sneaking opens the trunk of a car, and hitches or unhitches what is pulled.
  if (p.isSneaking && isCar(e)) return false;
  if (!can && !p.isSneaking) {
    if (kind !== TRAILER) system.run(() => {
      if (!e.isValid || !p.isValid || driverOf(e)?.id !== p.id) return;
      const c = of(e);
      say(c, p, kind === ROVER ? (c.fuel > 0 || creative(p) ? "rover" : "flat") : kind === CAR ? (c.fuel > 0 || creative(p) ? "car" : "fuel") : c.team.length < 2 ? "no_horse" : "wagon");
    });
    return false;
  }
  system.run(() => {
    if (!e.isValid || !p.isValid) return;
    if (!can) return hitch(p, e);
    const c = of(e);
    if (s.typeId !== Oil.GASOLINE) return say(c, p, "wrong");
    if (c.fuel > TANK - CAN / 2) return say(c, p, "full");
    c.fuel = Math.min(TANK, c.fuel + CAN);
    e.setDynamicProperty("ls:fuel", c.fuel);
    Oil.emptied(p);
    say(c, p, "fueled", percent(c));
    e.dimension.playSound("bucket.empty_water", e.location, { pitch: 1.2 });
  });
  return true;
}

const RICH = /jungle|acacia|mangrove/, BARK = /^minecraft:(?!stripped_|mushroom)[a-z_]+_(log|wood|stem|hyphae)$/;
/** Takes the bark off a log and catches what runs out. */
export function tap(p, b) {
  if (!/_(log|wood|stem|hyphae)$/.test(b.typeId)) return;
  if (!BARK.test(b.typeId)) return p.onScreenDisplay.setActionBar(text("tapped"));
  const n = RICH.test(b.typeId) ? 2 : 1, axis = b.permutation.getState("pillar_axis"), { x, y, z } = b.location, eye = p.getHeadLocation(), far = Math.hypot(eye.x - x - 0.5, eye.z - z - 0.5) || 1;
  b.setPermutation(W.perm(b.typeId.replace(":", ":stripped_"), axis === undefined ? undefined : { pillar_axis: axis }));
  b.dimension.spawnItem(new ItemStack("ls:latex", n), { x: x + 0.5 + ((eye.x - x - 0.5) / far) * 0.8, y: y + 0.4, z: z + 0.5 + ((eye.z - z - 0.5) / far) * 0.8 });
  b.dimension.playSound("use.wood", b.location, { pitch: 0.8 });
  b.dimension.playSound("block.honey_block.slide", b.location);
  if (creative(p)) return;
  const hand = p.getComponent("minecraft:equippable").getEquipmentSlot("Mainhand"), item = hand.getItem(), d = item?.getComponent("minecraft:durability");
  if (item?.typeId !== TAP || !d) return;
  if (d.damage + 1 >= d.maxDurability) hand.setItem(undefined), p.playSound("random.break");
  else d.damage++, hand.setItem(item);
}

const tapped = new Map();
export function usedItem(p, item) {
  if (item?.typeId !== TAP && !KINDS.includes(item?.typeId)) return;
  const at = p.getBlockFromViewDirection({ maxDistance: 7, includePassableBlocks: false });
  if (!at?.block) return;
  if (item.typeId === TAP) {
    if ((tapped.get(p.id) ?? 0) > system.currentTick) return;
    tapped.set(p.id, system.currentTick + 6);
    return tap(p, at.block);
  }
  if (at.face !== "Up") return;
  const b = at.block, dim = p.dimension;
  for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) for (let y = 1; y < 3; y++) {
    const o = dim.getBlock({ x: b.x + x, y: b.y + y, z: b.z + z });
    if (!o || !(o.isAir || W.isPlant(o.typeId) || W.isSnow(o.typeId))) return;
  }
  const to = { x: b.x + 0.5, y: b.y + 1, z: b.z + 0.5 }, e = dim.spawnEntity(item.typeId, to);
  e.setRotation({ x: 0, y: p.getRotation().y });
  of(e).yaw = p.getRotation().y;
  dim.playSound(item.typeId === CAR || item.typeId === ROVER ? "random.anvil_land" : "dig.wood", to, { volume: 0.5, pitch: 1.2 });
  pay(p, item.typeId);
}

/** A few blows take one apart. What lies in it falls out. */
export function struck({ damagingEntity: p, hitEntity: e }) {
  if (!isOurs(e) || !e.isValid || p?.typeId !== "minecraft:player" || p.getComponent("minecraft:riding")?.entityRidingOn?.id === e.id) return;
  const c = of(e), t = system.currentTick;
  c.hits = t - c.last > 60 ? 1 : c.hits + 1;
  c.last = t;
  e.dimension.playSound(isCar(e) ? "hit.metal" : "hit.wood", e.location);
  if (!creative(p) && c.hits < HITS) return;
  const at = e.location, dim = e.dimension, bag = e.getComponent("minecraft:inventory")?.container;
  for (let i = 0; i < (bag?.size ?? 0); i++) {
    const s = bag.getItem(i);
    if (s) dim.spawnItem(s, at);
  }
  bag?.clearAll();
  if (!creative(p)) dim.spawnItem(new ItemStack(e.typeId), at);
  all.delete(e.id);
  e.remove();
}

/** On a chariot one stands. */
function stand(e) {
  if (system.currentTick % 10) return;
  for (const r of e.getComponent("minecraft:rideable")?.getRiders() ?? []) {
    const k = r.id + e.id;
    if (r.typeId !== "minecraft:player" || (stands.get(k) ?? -99) > system.currentTick - 100) continue;
    stands.set(k, system.currentTick);
    r.playAnimation("animation.ls.stands", { controller: "ls.stands", blendOutTime: 0.2, stopExpression: "!q.is_riding" });
  }
}
const stands = new Map();

export function tick() {
  if (system.currentTick % 20 === 0) for (const p of world.getAllPlayers()) for (const type of KINDS) for (const e of p.dimension.getEntities({ type, location: p.location, maxDistance: 96 })) of(e);
  for (const [id, c] of all) {
    if (!c.e.isValid) all.delete(id);
    else if (isCar(c.e)) car(c);
    else cart(c), c.e.typeId === CHARIOT && stand(c.e);
  }
}
