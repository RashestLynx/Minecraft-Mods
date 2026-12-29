import { world, system, ItemStack, InputButton, ButtonState } from "@minecraft/server";
import * as Oil from "./oil.js";
import * as W from "./world.js";
import { BOMBS, detonate } from "./lab/nukes.js";
import { WORDS } from "./flightwords.js";

/** A plane that goes where its pilot looks, and a helicopter that also stands still in the air. A bomb fits under either. */
const PLANE = "ls:propeller_plane", HELICOPTER = "ls:helicopter", BOMB = "ls:falling_bomb", FAMILY = "ls_aircraft";
/** Blocks a tick. Below LIFTS the wings of a plane carry nothing. */
export const FAST = 1.2, CRUISES = 0.6, LIFTS = 0.4, HOVERS = 0.75, CRASHES = 0.6;
/** Ticks that a full tank lasts, and what burns. */
export const TANK = 24000;
/** How long a can of fuel lasts. */
export const CAN = 12000;
/** Ticks in which the second hit has to come, how often one has to hit one to take it down, and how a bomb falls. */
const SURE = 60, HITS = 3, PULL = 0.045, DRAG = 0.99;
const LOAD = [undefined, "ls:nuke", "ls:hydrogen_bomb"];

/** What the pilot presses, and where they look. */
export const hands = {
  of: (p) => {
    const m = p.inputInfo.getMovementVector();
    return { ahead: m.y, side: m.x, jump: p.inputInfo.getButtonState(InputButton.Jump) === ButtonState.Pressed, look: p.getRotation() };
  },
};

export const clamp = (v, a, b) => Math.max(a, Math.min(b, v)), wrap = (a) => ((((a + 180) % 360) + 360) % 360) - 180, rad = Math.PI / 180;
const isCraft = (e) => e?.typeId === PLANE || e?.typeId === HELICOPTER;
export const creative = (p) => p.getGameMode() === "Creative";
const text = (key, ...with_) => {
  let i = 0;
  return WORDS[key].replace(/%%|%s/g, (m) => (m === "%%" ? "%" : with_[i++]));
};

/** What is known of those that fly: {e, speed, turns, tips, yaw, pitch, roll, v, was, fuel, sure, quiet, hits}. */
const crafts = new Map(), bombs = new Map();

function of(e) {
  let c = crafts.get(e.id);
  if (!c) {
    c = { e, speed: 0, turns: 0, tips: 0, yaw: e.getRotation().y, pitch: 0, roll: 0, v: { x: 0, y: 0, z: 0 }, was: undefined, went: { x: 0, y: 0, z: 0 }, fuel: e.getDynamicProperty("ls:fuel") ?? 0, sure: 0, quiet: 0, hits: 0, stuck: 0 };
    crafts.set(e.id, c);
  }
  c.e = e;
  return c;
}

const percent = (c) => Math.ceil((c.fuel * 100) / TANK);
const save = (c) => c.e.setDynamicProperty("ls:fuel", c.fuel);
const pilotOf = (e) => {
  const p = e.getComponent("minecraft:rideable")?.getRiders()[0];
  return p?.typeId === "minecraft:player" ? p : undefined;
};

function say(c, p, key, ...with_) {
  p.onScreenDisplay.setActionBar(text(key, ...with_));
  c.quiet = system.currentTick + 50;
}

export function ray(dim, from, way, far, wet = false) {
  try {
    return dim.getBlockFromRay(from, way, { maxDistance: Math.max(1, far), includePassableBlocks: false, includeLiquidBlocks: wet });
  } catch (e) {
    return undefined;
  }
}

/** The game's own answer is not to be trusted for what nothing pulls down. */
export function onGround(e) {
  const { x, y, z } = e.location;
  return [[0, 0], [0.7, 0.7], [0.7, -0.7], [-0.7, 0.7], [-0.7, -0.7]].some(([dx, dz]) => {
    const hit = ray(e.dimension, { x: x + dx, y: y + 0.1, z: z + dz }, { x: 0, y: -1, z: 0 }, 2);
    if (!hit) return false;
    const gap = y - (hit.block.y + (hit.faceLocation.y || 1));
    return gap >= -0.1 && gap <= 0.12;
  });
}

// ---------------------------------------------------------------- flying

function turn(c, to, most) {
  c.turns += (clamp(wrap(to - c.yaw) * 0.14, -most, most) - c.turns) * 0.3;
  c.yaw = wrap(c.yaw + c.turns);
}

function tip(c, to, most) {
  c.tips += (clamp((to - c.pitch) * 0.14, -most, most) - c.tips) * 0.3;
  c.pitch = clamp(c.pitch + c.tips, -89, 89);
}

function plane(c, keys, look, tilt, power, manned, ground) {
  const ahead = keys.ahead > 0.1, back = keys.ahead < -0.1;
  if (power && ahead) c.speed = Math.min(FAST, c.speed + 0.014);
  else if (back) c.speed = Math.max(ground ? -0.12 : power ? 0.45 : 0.3, c.speed - 0.02);
  else if (ground) c.speed *= 0.96;
  else if (power) c.speed += clamp(CRUISES - c.speed, -0.004, 0.01);
  else c.speed = Math.max(0.3, c.speed - 0.004);
  if (c.e.isInWater) c.speed *= 0.8;
  if (manned) turn(c, look, (ground ? 4.5 : 3) * clamp(Math.abs(c.speed) / 0.3, 0, 1));
  // Without speed the wings do not carry it.
  const lift = clamp((c.speed - LIFTS + 0.15) / 0.15, 0, 1);
  let nose = !manned ? 25 : ground && (c.speed < LIFTS || tilt > -4) ? 0 : clamp(tilt, -50, 60);
  if (!power && !ground) nose = Math.max(nose, 12);
  tip(c, nose, 2.4);
  const p = c.pitch * rad, y = c.yaw * rad, flat = Math.cos(p) * c.speed;
  const up = ground && c.pitch >= 0 ? -0.08 : -Math.sin(p) * c.speed * lift - (1 - lift) * 0.5;
  return { x: -Math.sin(y) * flat, y: ground && up <= 0 ? up : c.v.y + (up - c.v.y) * 0.3, z: Math.cos(y) * flat };
}

function helicopter(c, keys, look, tilt, power, manned, ground) {
  let want;
  const { v } = c, ahead = Math.abs(keys.ahead) > 0.1 ? keys.ahead : 0, side = Math.abs(keys.side) > 0.1 ? keys.side : 0;
  if (power) {
    if (ground && !ahead && !side) c.turns = 0;
    else turn(c, look, 6);
    // Looking about ahead is flying level.
    const p = (tilt - clamp(tilt, -12, 12)) * rad, y = c.yaw * rad, flat = Math.cos(p) * ahead * HOVERS * (ahead < 0 ? 0.5 : 1);
    want = { x: -Math.sin(y) * flat + Math.cos(y) * side * 0.35, y: -Math.sin(p) * ahead * 0.5 + (keys.jump ? 0.4 : 0), z: Math.cos(y) * flat + Math.sin(y) * side * 0.35 };
    if (ground && !keys.jump && want.y <= 0) want = { x: 0, y: -0.08, z: 0 };
  } else want = ground ? { x: 0, y: -0.08, z: 0 } : { x: v.x * 0.98, y: -0.3, z: v.z * 0.98 };
  tip(c, ground || !power ? 0 : ahead * 13, 1.5);
  return { x: v.x + (want.x - v.x) * 0.09, y: v.y + (want.y - v.y) * 0.09, z: v.z + (want.z - v.z) * 0.09 };
}

function fly(c, pilot) {
  const { e } = c, l = e.location, ground = onGround(e), power = !!pilot && (c.fuel > 0 || creative(pilot));
  c.went = c.was ? { x: l.x - c.was.x, y: l.y - c.was.y, z: l.z - c.was.z } : { x: 0, y: 0, z: 0 };
  if (c.was && hit(c, ground)) return crash(e);
  c.was = l;
  const keys = pilot ? hands.of(pilot) : { ahead: 0, side: 0, jump: false }, look = keys.look ?? { x: 0, y: c.yaw }, before = c.yaw;
  c.v = (e.typeId === PLANE ? plane : helicopter)(c, keys, look.y, look.x, power, !!pilot, ground);
  if (c.v.y > 0 && l.y > e.dimension.heightRange.max + 60) c.v.y = 0;
  const now = e.getVelocity();
  e.applyImpulse({ x: c.v.x - now.x, y: c.v.y - now.y, z: c.v.z - now.z });
  e.setRotation({ x: 0, y: c.yaw });
  c.roll += (clamp(wrap(c.yaw - before) * 9, -40, 40) * (ground ? 0 : 1) - c.roll) * 0.2;
  e.setProperty("ls:pitch", Math.round(c.pitch * 10) / 10);
  e.setProperty("ls:roll", Math.round(c.roll * 10) / 10);
  if (e.getProperty("ls:runs") !== power) e.setProperty("ls:runs", power);
  if (!pilot) {
    if (ground && Math.abs(c.speed) < 0.02 && system.currentTick - (c.last ?? -99) > 60) {
      save(c);
      crafts.delete(e.id);
    }
    return;
  }
  const t = system.currentTick;
  if (power && !creative(pilot) && (!ground || Math.hypot(c.v.x, c.v.z) > 0.01)) c.fuel = Math.max(0, c.fuel - 1);
  if (t % 40 === 0) save(c);
  if (power && t % 12 === 0) e.dimension.playSound(e.typeId === PLANE ? "ls.propeller" : "ls.rotor", l, { volume: 0.8, pitch: 0.8 + Math.min(1.2, Math.hypot(c.v.x, c.v.z)) * 0.4 });
  if (c.sure && t > c.sure) c.sure = 0;
  if (t % 5 === 0 && t > c.quiet) pilot.onScreenDisplay.setActionBar(dials(c));
}

/** Whether it was stopped by something in its way. */
function hit(c, ground) {
  const fast = Math.hypot(c.v.x, c.v.z), went = Math.hypot(c.went.x, c.went.z);
  if (c.v.y < -CRASHES && ground) return true;
  if (fast < CRASHES || went > fast * 0.4) {
    c.stuck = 0;
    return false;
  }
  const { x, y, z } = c.e.location, way = { x: c.v.x / fast, y: 0, z: c.v.z / fast };
  const wall = [0.3, 1.2].some((up) => [-0.8, 0, 0.8].some((s) => ray(c.e.dimension, { x: x + way.z * s, y: y + up, z: z - way.x * s }, way, 3)));
  if (!wall) return false;
  return ++c.stuck > 1;
}

export function above(e) {
  try {
    const top = e.dimension.getTopmostBlock({ x: Math.floor(e.location.x), z: Math.floor(e.location.z) });
    return Math.max(0, Math.floor(e.location.y) - (top ? top.y + 1 : e.dimension.heightRange.min));
  } catch (x) {
    return 0;
  }
}

function dials(c) {
  const up = above(c.e), fast = Math.round(Math.hypot(c.went.x, c.went.y, c.went.z) * 20), b = c.e.getProperty("ls:bomb"), fuel = percent(c);
  if (!b) return text("hud", up, fast, fuel);
  const [name, r] = BOMBS[LOAD[b]], safe = r * 2 + 2;
  return up < safe ? text("hud_low", up, fast, fuel, name, safe) : text("hud_bomb", up, fast, fuel, name);
}

// ---------------------------------------------------------------- the bomb

/** Lets the bomb go at the second hit, so that nobody does it by mistake. */
export function swung(p) {
  const e = p.getComponent("minecraft:riding")?.entityRidingOn;
  if (!isCraft(e) || pilotOf(e)?.id !== p.id) return false;
  const b = e.getProperty("ls:bomb");
  if (!b) return false;
  const c = of(e), t = system.currentTick;
  // One tap may tell of itself more than once.
  if (t - (c.tapped ?? -99) < 6) return true;
  c.tapped = t;
  if (above(e) < 3) say(c, p, "ground");
  else if (!c.sure) {
    c.sure = t + SURE;
    say(c, p, "sure");
    e.dimension.playSound("random.click", e.location, { pitch: 1.4 });
  } else {
    c.sure = 0;
    e.setProperty("ls:bomb", 0);
    drop(e.dimension, { x: e.location.x, y: e.location.y - 0.8, z: e.location.z }, c.went, c.yaw, b);
    e.dimension.playSound("open.iron_trapdoor", e.location, { pitch: 0.8 });
    say(c, p, "away");
  }
  return true;
}

export function drop(dim, at, pace, yaw, b) {
  const e = dim.spawnEntity(BOMB, at);
  e.setProperty("ls:bomb", b);
  e.setRotation({ x: 0, y: yaw });
  bombs.set(e.id, { e, v: { ...pace } });
  dim.playSound("ls.bomb_falls", at, { volume: 3 });
  return e;
}

function falls(id, o) {
  const { e, v } = o;
  if (!e.isValid) return bombs.delete(id);
  const l = e.location, dim = e.dimension;
  v.x *= DRAG;
  v.y = (v.y - PULL) * DRAG;
  v.z *= DRAG;
  const far = Math.hypot(v.x, v.y, v.z), way = { x: v.x / far, y: v.y / far, z: v.z / far };
  const at = ray(dim, { x: l.x, y: l.y + 0.3, z: l.z }, way, Math.ceil(far + 0.5), true);
  if (at) {
    const b = at.block, d = Math.hypot(b.x + 0.5 - l.x, b.y + 0.5 - l.y, b.z + 0.5 - l.z);
    if (d < far + 1.2) {
      const [, r] = BOMBS[LOAD[e.getProperty("ls:bomb")] ?? LOAD[1]];
      bombs.delete(id);
      e.remove();
      return detonate(dim, { x: b.x, y: b.y + 1, z: b.z }, r);
    }
  }
  if (l.y < dim.heightRange.min - 20) return e.remove();
  const now = e.getVelocity();
  e.applyImpulse({ x: v.x - now.x, y: v.y - now.y, z: v.z - now.z });
}

// ---------------------------------------------------------------- what people do with it

export function pay(p, id) {
  if (creative(p)) return;
  const bag = p.getComponent("minecraft:inventory").container, s = bag.getItem(p.selectedSlotIndex);
  if (s?.typeId !== id) return;
  if (s.amount > 1) {
    s.amount--;
    bag.setItem(p.selectedSlotIndex, s);
  } else bag.setItem(p.selectedSlotIndex, undefined);
}

/** Before the game lets somebody get in. True if it should not. */
export function touched({ player: p, target: e, itemStack: s }) {
  if (!isCraft(e)) return false;
  const load = LOAD.indexOf(s?.typeId), can = Oil.isFuel(s?.typeId), off = p.isSneaking && !s && e.getProperty("ls:bomb") > 0;
  if (load < 1 && !can && !off) {
    if (p.isSneaking) return true;
    system.run(() => {
      const c = e.isValid && of(e);
      if (c && pilotOf(e)?.id === p.id) say(c, p, c.fuel <= 0 && !creative(p) ? "fuel" : e.typeId === PLANE ? "plane" : "helicopter");
    });
    return false;
  }
  system.run(() => {
    if (!e.isValid || !p.isValid) return;
    const c = of(e), b = e.getProperty("ls:bomb"), sound = (id) => e.dimension.playSound(id, e.location, { pitch: 0.8 });
    if (off) {
      if (!b) return;
      e.setProperty("ls:bomb", 0);
      const left = p.getComponent("minecraft:inventory").container.addItem(new ItemStack(LOAD[b]));
      if (left) p.dimension.spawnItem(left, p.location);
      sound("break.chain");
    } else if (load > 0) {
      if (b) return say(c, p, "has_bomb");
      e.setProperty("ls:bomb", load);
      pay(p, s.typeId);
      say(c, p, "loaded", BOMBS[s.typeId][0]);
      sound("place.chain");
    } else if (s.typeId !== Oil.JET) say(c, p, "wrong");
    else if (c.fuel > TANK - CAN / 2) say(c, p, "full");
    else {
      c.fuel = Math.min(TANK, c.fuel + CAN);
      save(c);
      Oil.emptied(p);
      say(c, p, "fueled", percent(c));
      sound("bucket.empty_water");
    }
  });
  return true;
}

/** Puts one down on the ground. */
export function usedItem(p, item) {
  if (item?.typeId !== PLANE && item?.typeId !== HELICOPTER) return;
  const at = p.getBlockFromViewDirection({ maxDistance: 7, includePassableBlocks: false });
  if (!at?.block || at.face !== "Up") return;
  const b = at.block, dim = p.dimension;
  for (let x = -1; x <= 1; x++) for (let z = -1; z <= 1; z++) for (let y = 1; y < 3; y++) {
    const o = dim.getBlock({ x: b.x + x, y: b.y + y, z: b.z + z });
    if (!o || !(o.isAir || W.isPlant(o.typeId) || W.isSnow(o.typeId))) return;
  }
  const to = { x: b.x + 0.5, y: b.y + 1, z: b.z + 0.5 }, e = dim.spawnEntity(item.typeId, to);
  e.setRotation({ x: 0, y: p.getRotation().y });
  dim.playSound("random.anvil_land", to, { volume: 0.4, pitch: 1.3 });
  pay(p, item.typeId);
}

function apart(e) {
  const b = e.getProperty("ls:bomb"), { dimension: dim, location: at } = e;
  dim.spawnItem(new ItemStack(e.typeId), at);
  if (b) dim.spawnItem(new ItemStack(LOAD[b]), at);
  crafts.delete(e.id);
  e.remove();
}

export function crash(e) {
  const { dimension: dim, location: l } = e, riders = e.getComponent("minecraft:rideable")?.getRiders() ?? [];
  for (let i = 0; i < 4; i++) dim.spawnParticle("minecraft:large_explosion", { x: l.x + Math.random() * 2 - 1, y: l.y + 1, z: l.z + Math.random() * 2 - 1 });
  dim.playSound("random.explode", l, { pitch: 1.2 });
  apart(e);
  for (const r of riders) if (r.isValid) r.applyDamage(8);
}

/** A few blows take one apart. */
export function struck({ damagingEntity: p, hitEntity: e }) {
  if (!isCraft(e) || !e.isValid || p?.typeId !== "minecraft:player") return;
  if (p.getComponent("minecraft:riding")?.entityRidingOn?.id === e.id) return void swung(p);
  const c = of(e), t = system.currentTick;
  c.hits = t - (c.last ?? -99) > 60 ? 1 : c.hits + 1;
  c.last = t;
  e.dimension.playSound("hit.metal", e.location);
  if (creative(p)) {
    const b = e.getProperty("ls:bomb");
    if (b) e.dimension.spawnItem(new ItemStack(LOAD[b]), e.location);
    crafts.delete(e.id);
    e.remove();
  } else if (c.hits >= HITS) apart(e);
}

export function tick() {
  const t = system.currentTick;
  for (const p of world.getAllPlayers()) {
    const e = p.getComponent("minecraft:riding")?.entityRidingOn;
    if (e?.isValid && isCraft(e) && pilotOf(e)?.id === p.id) of(e);
    if (t % 20) continue;
    // Those that were left in the air, or whose place was away for a while.
    for (const o of p.dimension.getEntities({ families: [FAMILY], location: p.location, maxDistance: 96 })) if (!crafts.has(o.id) && !onGround(o)) of(o);
    for (const o of p.dimension.getEntities({ type: BOMB, location: p.location, maxDistance: 128 })) if (!bombs.has(o.id)) bombs.set(o.id, { e: o, v: { x: 0, y: 0, z: 0 } });
  }
  for (const [id, c] of crafts) {
    if (!c.e.isValid) crafts.delete(id);
    else fly(c, pilotOf(c.e));
  }
  for (const [id, o] of bombs) falls(id, o);
}
