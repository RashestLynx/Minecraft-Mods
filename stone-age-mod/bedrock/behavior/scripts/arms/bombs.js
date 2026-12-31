import { world, system, EntityDamageCause, ItemStack } from "@minecraft/server";
import { add } from "./hands.js";

/** What is thrown and goes off, and what the launchers shoot. */
export const FUSE = 80;
const SMOKE = 5, SMOKE_LASTS = 300, FLASH = 12, BLIND = 120;
/** These roll along the ground and wait. The others go off, stick or fall down where they hit. */
const ROLLS = new Set(["ls:hand_grenade", "ls:smoke_grenade", "ls:flashbang"]);
const FLIES = new Set(["ls:dynamite", "ls:fire_bottle", "ls:sticky_bomb", "ls:throwing_knife"]);
/** entity id -> { e, kind, by, at: the tick it goes off, on, spot }. on: who it sticks to. */
const out = new Map();
let clouds = [];

export const isThrown = (id) => ROLLS.has(id) || FLIES.has(id);
export const isOurs = (e) => /^ls:(thrown_|shot_grenade|stuck_bomb|missile|bag_)/.test(e.typeId);
export const mayHurt = (p, e) => e.typeId !== "minecraft:player" || world.gameRules.pvp;

/** What was in the air when the world was closed has forgotten what it was up to. */
export function start() {
  world.afterEvents.entityLoad.subscribe(({ entity: e }) => {
    if (e.isValid && isOurs(e) && !e.typeId.startsWith("ls:bag_") && !out.has(e.id)) e.remove();
  });
  world.afterEvents.projectileHitBlock.subscribe((e) => hit(e.projectile, e.location));
  world.afterEvents.projectileHitEntity.subscribe((e) => hit(e.projectile, e.location, e.getEntityHit()?.entity));
}

function send(p, type, kind, power) {
  const look = p.getViewDirection(), e = p.dimension.spawnEntity(type, add(p.getHeadLocation(), look, 0.5)), v = { x: look.x * power, y: look.y * power, z: look.z * power }, fly = e.getComponent("minecraft:projectile");
  if (fly) {
    fly.owner = p;
    fly.shoot(v);
  } else e.applyImpulse(v);
  out.set(e.id, { e, kind, by: p, at: system.currentTick + (fly ? 200 : FUSE) });
  return e;
}

export function toss(p, id) {
  const n = id.slice(3);
  send(p, "ls:thrown_" + n, n, n === "throwing_knife" ? 2 : 1.1);
  const burns = n === "dynamite" || n === "fire_bottle";
  p.dimension.playSound(burns ? "fire.ignite" : n === "throwing_knife" ? "item.trident.throw" : "random.click", p.location, { volume: 0.7, pitch: 1.3 });
  if (n !== "throwing_knife") p.dimension.playSound("random.bow", p.location, { volume: 0.5, pitch: 0.5 });
}

export function launch(p, rocket) {
  send(p, rocket ? "ls:thrown_rocket" : "ls:shot_grenade", rocket ? "rocket" : "hand_grenade", rocket ? 3 : 1.7);
  p.dimension.playSound(rocket ? "firework.launch" : "firework.blast", p.location, { volume: 2, pitch: 0.6 });
  if (rocket) puff(p.dimension, add(p.getHeadLocation(), p.getViewDirection(), -1.3), 8, 0.3);
}

function puff(dim, at, n, wide, what = "minecraft:basic_smoke_particle") {
  for (let i = 0; i < n; i++) {
    try {
      dim.spawnParticle(what, { x: at.x + (Math.random() * 2 - 1) * wide, y: at.y + (Math.random() * 2 - 1) * wide * 0.5, z: at.z + (Math.random() * 2 - 1) * wide });
    } catch (e) {
      // Outside the loaded world.
    }
  }
}

const hurt = (e, n, by, cause) => e.applyDamage(n, by?.isValid ? { cause, damagingEntity: by } : { cause });

function hit(e, at, target) {
  const o = e && out.get(e.id);
  if (!o) return;
  out.delete(e.id);
  const dim = o.by.isValid && !e.isValid ? o.by.dimension : e.dimension;
  if (e.isValid) e.remove();
  if (o.kind === "throwing_knife") {
    if (target?.isValid && mayHurt(o.by, target)) hurt(target, 5, o.by, EntityDamageCause.entityAttack);
    dim.playSound(target ? "item.trident.hit" : "item.trident.hit_ground", at, { volume: 0.7, pitch: 1.6 });
    // It lies there and can be picked up again.
    if (o.by.isValid && o.by.getGameMode() === "Creative") return;
    dim.spawnItem(new ItemStack("ls:throwing_knife"), at).clearVelocity();
    return;
  }
  if (o.kind !== "sticky_bomb") return goOff(dim, at, o);
  const s = dim.spawnEntity("ls:stuck_bomb", at), l = target?.isValid && target.location;
  out.set(s.id, { ...o, e: s, at: o.at - 200 + FUSE, on: l ? target : undefined, spot: l && { x: (at.x - l.x) * 0.6, y: at.y - l.y, z: (at.z - l.z) * 0.6 } });
  dim.playSound("mob.slime.small", at);
}

/** Dynamite and rockets dig. What flies apart into splinters does not. Nobody is named as its source: the game takes no player there. */
export function bang(dim, at, power, digs) {
  dim.createExplosion(at, power, { breaksBlocks: digs, causesFire: false });
}

function goOff(dim, at, { kind, by }) {
  try {
    if (kind === "smoke_grenade") {
      clouds.push({ dim, at, until: system.currentTick + SMOKE_LASTS });
      dim.playSound("random.fizz", at, { volume: 1.5, pitch: 0.6 });
    } else if (kind === "flashbang") flash(dim, at);
    else if (kind === "fire_bottle") burn(dim, at, by);
    else bang(dim, { x: at.x, y: at.y + 0.1, z: at.z }, { rocket: 4.5, dynamite: 2.5 }[kind] ?? 3, kind === "rocket" || kind === "dynamite");
  } catch (e) {
    // It got out of the loaded world. Anything else is a mistake.
    if (!/unloaded|outside|bound/i.test(`${e?.name} ${e}`)) throw e;
  }
}

/** Fire on an empty place with something under it. */
export function light(b) {
  if (!b?.isAir) return false;
  const under = b.below();
  if (!under || under.isAir || under.isLiquid) return false;
  b.setType("minecraft:fire");
  return true;
}

function burn(dim, at, by) {
  dim.playSound("random.glass", at);
  dim.playSound("mob.blaze.shoot", at, { pitch: 0.8 });
  puff(dim, at, 25, 1.6, "minecraft:basic_flame_particle");
  for (const e of dim.getEntities({ location: at, maxDistance: 2.8 })) {
    if (!e.getComponent("minecraft:health") || isOurs(e) || !mayHurt(by, e)) continue;
    e.setOnFire(6, true);
    hurt(e, 2, by, EntityDamageCause.fire);
  }
  for (let x = -2; x <= 2; x++) for (let z = -2; z <= 2; z++) for (let y = 1; y >= -1; y--) if (x * x + z * z <= 5 && light(dim.getBlock({ x: at.x + x, y: at.y + y, z: at.z + z }))) break;
}

/** Whether anything stands between. */
export function sees(dim, from, to) {
  const v = { x: to.x - from.x, y: to.y - from.y, z: to.z - from.z }, n = Math.hypot(v.x, v.y, v.z);
  if (n < 0.1) return true;
  return !dim.getBlockFromRay(from, v, { maxDistance: n, includePassableBlocks: false, includeLiquidBlocks: false });
}

function flash(dim, at) {
  const mid = { x: at.x, y: at.y + 0.3, z: at.z };
  dim.playSound("firework.large_blast", mid, { volume: 3, pitch: 1.4 });
  puff(dim, mid, 20, 0.6, "minecraft:endrod");
  for (const e of dim.getEntities({ location: mid, maxDistance: FLASH })) {
    if (!e.getComponent("minecraft:health") || isOurs(e) || !sees(dim, mid, e.getHeadLocation())) continue;
    e.addEffect("slowness", BLIND, { amplifier: 3 });
    e.addEffect("weakness", BLIND, { amplifier: 3 });
    e.addEffect("blindness", BLIND);
    if (e.typeId === "minecraft:player") e.camera.fade({ fadeColor: { red: 1, green: 1, blue: 1 }, fadeTime: { fadeInTime: 0, holdTime: 1, fadeOutTime: 2 } });
  }
}

const near = (a, b, r) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z) < r;
/** Who is in it is not seen, and who cannot see stands still. Nothing here can tell a mob to forget somebody. */
function smoke(c) {
  const t = system.currentTick;
  if (t % 3 === 0) puff(c.dim, { x: c.at.x, y: c.at.y + 1.5, z: c.at.z }, 9, SMOKE * 0.8, "minecraft:campfire_smoke_particle");
  if (t % 10) return;
  for (const p of c.dim.getPlayers({ location: c.at, maxDistance: SMOKE })) p.addEffect("invisibility", 15, { showParticles: false });
  for (const e of c.dim.getEntities({ location: c.at, maxDistance: 32 })) {
    if (e.typeId === "minecraft:player" || !e.getComponent("minecraft:health") || isOurs(e)) continue;
    const t = e.target;
    if (near(e.location, c.at, SMOKE) || (t?.isValid && near(t.location, c.at, SMOKE))) e.addEffect("slowness", 15, { amplifier: 6, showParticles: false });
  }
}

export function tick() {
  const now = system.currentTick;
  if (clouds.length) {
    clouds = clouds.filter((c) => now < c.until);
    for (const c of clouds) {
      try {
        smoke(c);
      } catch (e) {
        // Nobody is near enough for that land to be awake.
      }
    }
  }
  for (const [id, o] of out) {
    if (!o.e.isValid) {
      // One that hit something in this very tick is still wanted by `hit`.
      if (!(o.gone ??= now) || now - o.gone > 5) out.delete(id);
      continue;
    }
    const at = o.e.location, dim = o.e.dimension;
    if (o.on?.isValid && o.on.dimension.id === dim.id) o.e.teleport(add(o.on.location, o.spot, 1));
    if (o.kind === "rocket" || o.kind === "dynamite") puff(dim, at, o.kind === "rocket" ? 3 : 1, 0.1, o.kind === "rocket" ? "minecraft:campfire_smoke_particle" : "minecraft:basic_smoke_particle");
    if (now < o.at) continue;
    out.delete(id);
    o.e.remove();
    if (o.kind !== "throwing_knife") goOff(dim, at, o);
  }
}

/** For the tests. */
export const state = () => ({ out, clouds });
