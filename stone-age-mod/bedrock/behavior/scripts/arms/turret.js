import { system, EntityDamageCause, ItemStack } from "@minecraft/server";
import * as Bombs from "./bombs.js";
import { BOX, free, fromBox, giveOut, hand, say } from "./hands.js";
import { NAMES } from "../guns/table.js";

/** Guns on three legs that look for monsters by themselves. The legs are a block, what turns on them is alive and knows the rest. */
const KINDS = {
  "ls:sniper_turret": { ammo: "heavy_round", damage: 18, range: 48, every: 50, turns: 5, hits: 1, sound: "heavy", pitch: 0.95 },
  "ls:machine_gun_turret": { ammo: "rifle_round", damage: 5, range: 20, every: 3, turns: 14, hits: 0.7, sound: "rifle", pitch: 1.1 },
};
const HOLDS = 256, ROUNDS = "ls:rounds", HIGH = 0.76;
/** Peaceful until somebody makes them angry. */
const NEUTRAL = new Set(["enderman", "zombie_pigman", "piglin", "spider", "cave_spider", "polar_bear", "wolf", "bee"].map((n) => "minecraft:" + n));
/** entity id -> { e, k, wait, yaw, pitch, target } */
const all = new Map();
const wrap = (a) => ((((a + 180) % 360) + 360) % 360) - 180;
const clamp = (v, n) => Math.max(-n, Math.min(n, v));

const spot = (b) => ({ x: b.x + 0.5, y: b.y, z: b.z + 0.5 });
function head(b) {
  const type = b.typeId + "_head", at = spot(b);
  let e = b.dimension.getEntities({ type, location: at, maxDistance: 0.6 })[0];
  if (!e) {
    e = b.dimension.spawnEntity(type, at);
    e.setDynamicProperty(ROUNDS, 0);
  }
  if (!all.has(e.id)) all.set(e.id, { e, k: KINDS[b.typeId], block: b.typeId, wait: 0, yaw: e.getRotation().y, pitch: 0 });
  return all.get(e.id);
}
export const rounds = (o) => o.e.getDynamicProperty(ROUNDS) ?? 0;

export function register(blocks) {
  blocks.registerCustomComponent("ls:turret", { onTick: ({ block }) => head(block), onPlayerInteract: ({ block, player }) => player && used(block, player) });
}

export function placed(p, b) {
  if (!(b.typeId in KINDS) || !p) return;
  const o = head(b);
  o.yaw = p.getRotation().y;
  o.e.setRotation({ x: 0, y: o.yaw });
}

function used(b, p) {
  const o = head(b), id = "ls:" + o.k.ammo, s = hand(p), c = p.getComponent("minecraft:inventory").container, room = HOLDS - rounds(o);
  let n = 0;
  if (s?.typeId === BOX) {
    n = fromBox(s, id, room);
    if (n) c.setItem(p.selectedSlotIndex, s);
  } else if (s?.typeId === id) {
    n = Math.min(room, s.amount);
    if (n && !free(p)) {
      if (n === s.amount) c.setItem(p.selectedSlotIndex, undefined);
      else {
        s.amount -= n;
        c.setItem(p.selectedSlotIndex, s);
      }
    }
  } else if (p.isSneaking && rounds(o)) {
    giveOut(p, id, rounds(o));
    o.e.setDynamicProperty(ROUNDS, 0);
  }
  if (n) {
    o.e.setDynamicProperty(ROUNDS, rounds(o) + n);
    b.dimension.playSound("ls.gun.reload", spot(b), { volume: 0.7 });
  }
  say(p, rounds(o) ? `${NAMES[o.k.ammo]}s: ${rounds(o)} of ${HOLDS}` : `Empty. It needs ${NAMES[o.k.ammo]}s`);
}

const middle = (e) => {
  const a = e.location, h = e.getHeadLocation();
  return { x: a.x, y: a.y + Math.max(0.2, (h.y - a.y) * 0.65), z: a.z };
};
const hunts = (e) => e.isValid && e.typeId !== "minecraft:player" && e.matches({ families: ["monster"] }) && (e.getComponent("minecraft:health")?.currentValue ?? 0) > 0 && (!NEUTRAL.has(e.typeId) || !!e.target?.isValid);
function sees(o, e) {
  const l = o.e.location, from = { x: l.x, y: l.y + HIGH, z: l.z }, to = middle(e), v = { x: to.x - from.x, y: to.y - from.y, z: to.z - from.z }, n = Math.hypot(v.x, v.y, v.z);
  if (n > o.k.range) return false;
  // Its own legs are not in the way.
  return n < 0.9 || Bombs.sees(o.e.dimension, { x: from.x + (v.x / n) * 0.8, y: from.y + (v.y / n) * 0.8, z: from.z + (v.z / n) * 0.8 }, to);
}

function think(o) {
  const { e, k } = o, dim = e.dimension, t = system.currentTick, at = e.location, left = rounds(o);
  if (t % 10 === 0) {
    const b = dim.getBlock(at);
    if (b && b.typeId !== o.block) {
      // Somebody took the legs away.
      for (let n = left; n > 0; n -= 64) dim.spawnItem(new ItemStack("ls:" + k.ammo, Math.min(64, n)), { ...at, y: at.y + 0.3 });
      all.delete(e.id);
      return e.remove();
    }
  }
  if (o.wait > 0) o.wait--;
  if (!left) return;
  if (o.target && (!hunts(o.target) || o.target.dimension.id !== dim.id || (t % 4 === 0 && !sees(o, o.target)))) o.target = undefined;
  if (!o.target) {
    if (t % 8) return;
    o.target = dim.getEntities({ location: at, maxDistance: k.range, families: ["monster"], closest: 12 }).filter(hunts).find((m) => sees(o, m));
    if (!o.target) return;
  }
  const to = middle(o.target), v = { x: to.x - at.x, y: to.y - at.y - HIGH, z: to.z - at.z }, yaw = (Math.atan2(-v.x, v.z) * 180) / Math.PI, pitch = (-Math.atan2(v.y, Math.hypot(v.x, v.z)) * 180) / Math.PI;
  const dy = wrap(yaw - o.yaw), dp = pitch - o.pitch;
  if (Math.abs(dy) > 0.5 || Math.abs(dp) > 0.5) {
    o.yaw = wrap(o.yaw + clamp(dy, k.turns));
    o.pitch += clamp(dp, k.turns);
    e.setRotation({ x: 0, y: o.yaw });
    e.setProperty("ls:pitch", Math.max(-90, Math.min(90, o.pitch)));
  }
  if (o.wait || Math.abs(dy) > 6 || Math.abs(dp) > 6) return;
  o.wait = k.every;
  e.setDynamicProperty(ROUNDS, left - 1);
  const n = Math.hypot(v.x, v.y, v.z) || 1, end = { x: at.x + (v.x / n) * 1.3, y: at.y + HIGH + (v.y / n) * 1.3, z: at.z + (v.z / n) * 1.3 };
  dim.playSound("ls.gun." + k.sound, end, { volume: 2, pitch: k.pitch * (0.97 + Math.random() * 0.06) });
  try {
    dim.spawnParticle("minecraft:basic_flame_particle", end);
  } catch (x) {
    // Outside the loaded world.
  }
  if (Math.random() < k.hits) hurt(o, o.target, k.damage);
}

/** The game shrugs off hits that come right after another, so they are put together. */
const waiting = new Map();
function hurt(o, e, damage) {
  const w = waiting.get(e.id);
  if (w) return void (w.damage += damage);
  const mine = { damage: 0 };
  waiting.set(e.id, mine);
  e.applyDamage(damage, { cause: EntityDamageCause.override });
  system.runTimeout(() => {
    waiting.delete(e.id);
    if (mine.damage && o.e.isValid && e.isValid) hurt(o, e, mine.damage);
  }, 10);
}

export function tick() {
  for (const [id, o] of all) {
    if (!o.e.isValid) all.delete(id);
    else think(o);
  }
}
