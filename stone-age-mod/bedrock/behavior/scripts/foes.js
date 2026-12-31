import { system, world, EntityDamageCause } from "@minecraft/server";
import * as W from "./world.js";
import { FOES } from "./foelist.js";
import { GUNS } from "./guns/table.js";
import { bullet } from "./arms/gear.js";
import { sees, lob } from "./arms/bombs.js";

/**
 * How the bands of the later ages fight. Bronze: shields. Iron: they surround you, and ride around you. Steel: they keep away
 * and load out of reach. Electric: grenades, and only one of them loads at a time. Modern: half of them come from behind.
 * Atomic: all of it, and they never save themselves. Where they walk is in entities/wild, when they do so is decided here.
 */
const GRENADES = new Set(["ls:trench_soldier", "ls:crime_boss", "ls:mercenary", "ls:mercenary_commander", "ls:war_robot"]);
const SHIELD = (f) => f.age > 0 && !f.gun && !f.bow;
/** What each of them is up to. */
const minds = new Map();
let band = [];

const flat = (a, b) => Math.hypot(a.x - b.x, a.z - b.z);
const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
const some = (n) => Math.floor(Math.random() * n);
const hunted = (p) => p.isValid && !/Creative|Spectator/.test(p.getGameMode()) && (p.getComponent("minecraft:health")?.currentValue ?? 0) > 0;
/** Who they are after. The game does not tell when it is a player, so they look for themselves, just as far as the game lets them. */
function target(e) {
  const m = minds.get(e.id), now = system.currentTick;
  if (!m) return undefined;
  const far = e.hasTag("ls_raider") ? 48 : 20;
  if (m.t && (!m.t.isValid || !hunted(m.t) || m.t.dimension.id !== e.dimension.id || flat(m.t.location, e.location) > far + 8)) m.t = undefined;
  if (now >= (m.looks ?? 0)) {
    m.looks = now + 10;
    const p = e.dimension.getPlayers({ location: e.location, maxDistance: far }).filter(hunted).sort((a, b) => flat(a.location, e.location) - flat(b.location, e.location))[0];
    if (p && (m.t || e.hasTag("ls_raider") || sees(e.dimension, e.getHeadLocation(), p.getHeadLocation()))) m.t = p;
  }
  return m.t;
}
export const mind = (e) => minds.get(e.id);

function begin(e) {
  const f = FOES[e.typeId], g = f.gun && GUNS[f.gun], shots = g && Math.min(g.shots, Math.max(6, f.burst * 5));
  const m = { f, g, shots, left: shots, burst: 0, next: 0, loaded: 0, thrown: system.currentTick + 60 + some(100), guard: 0 };
  minds.set(e.id, m);
  if (SHIELD(f)) e.runCommand("replaceitem entity @s slot.weapon.offhand 0 shield");
  return m;
}

const aimAt = (t) => {
  const h = t.getHeadLocation();
  return { x: h.x, y: h.y - 0.5, z: h.z };
};

function load(e, m) {
  m.loaded = system.currentTick + Math.round(m.g.reload * 20) + 10;
  m.burst = 0;
  e.triggerEvent("ls:hide");
  e.dimension.playSound("ls.gun.reload", e.location, { volume: 0.9 });
}

const bell = () => Math.sqrt(-2 * Math.log(1 - Math.random())) * Math.cos(2 * Math.PI * Math.random());

function shoot(e, m, t) {
  const eye = e.getHeadLocation(), to = aimAt(t), n = far(eye, to) || 1, dim = e.dimension;
  const hard = { Easy: 1.5, Normal: 1, Hard: 0.5 }[world.getDifficulty()] ?? 1;
  const stray = (Math.tan(((9 - m.f.age) * 0.75 * (t.isSprinting ? 1.6 : 1) * hard * Math.PI) / 180)) / 2;
  const v = { x: (to.x - eye.x) / n + bell() * stray, y: (to.y - eye.y) / n + bell() * stray, z: (to.z - eye.z) / n + bell() * stray }, l = Math.hypot(v.x, v.y, v.z);
  const way = { x: v.x / l, y: v.y / l, z: v.z / l }, wall = dim.getBlockFromRay(eye, way, { maxDistance: 60, includePassableBlocks: false, includeLiquidBlocks: false });
  const stop = wall ? far(eye, { x: wall.block.x + wall.faceLocation.x, y: wall.block.y + wall.faceLocation.y, z: wall.block.z + wall.faceLocation.z }) : 60;
  dim.playSound("ls.gun." + m.g.sound, eye, { volume: 2, pitch: m.g.pitch * (0.95 + Math.random() * 0.1) });
  for (let d = 2; d < Math.min(n, 30); d += 3) dim.spawnParticle("ls:tracer", { x: eye.x + way.x * d, y: eye.y - 0.1 + way.y * d, z: eye.z + way.z * d });
  const hit = dim.getEntitiesFromRay(eye, way, { maxDistance: stop }).find((q) => q.entity.id !== e.id && !q.entity.matches({ families: ["ls_feral"] }) && q.entity.getComponent("minecraft:health"));
  if (hit) hit.entity.applyDamage(bullet(hit.entity, m.f.hit), { cause: EntityDamageCause.entityAttack, damagingEntity: e });
}

function gunner(e, m, t, now) {
  if (m.loaded) {
    if (now < m.loaded) return;
    m.loaded = 0;
    m.left = m.shots;
    e.triggerEvent("ls:hide_over");
  }
  if (!t) return;
  const at = t.location, n = far(e.location, at);
  if (now % 10 === 0) {
    const mates = band.filter((o) => o.isValid && o.id !== e.id && FOES[o.typeId].gun && target(o)?.id === t.id), health = e.getComponent("minecraft:health");
    const hurt = !m.saved && m.f.age < 6 && m.f.role !== "leader" && health.currentValue < health.effectiveMax * 0.3;
    if (hurt) m.saved = true;
    // One loads while the others keep firing.
    if (m.left <= 0 || hurt || (m.f.age >= 4 && !m.burst && m.left <= m.shots / 2 && mates.length && !mates.some((o) => mind(o)?.loaded))) return load(e, m);
    // Every other one of them goes around and comes from behind.
    if (m.f.age >= 5 && m.flanks === undefined && mates.length) {
      m.flanks = mates.filter((o) => mind(o)?.flanks).length < mates.filter((o) => mind(o)?.flanks === false).length;
      if (m.flanks) e.triggerEvent("ls:flank");
    }
    if (GRENADES.has(e.typeId) && now >= m.thrown && n > 7 && n < 20 && mates.every((o) => far(o.location, at) > 5)) {
      m.thrown = now + 200 + some(160);
      m.next = now + 20;
      const h = e.getHeadLocation(), d = flat(h, at) || 1, flies = d * 0.055;
      // 18 ticks through the air, whatever the way is.
      lob(e, e.dimension, { x: h.x + (at.x - h.x) / d, y: h.y + 0.3, z: h.z + (at.z - h.z) / d }, { x: ((at.x - h.x) / d) * flies, y: 0.45 + (at.y - h.y) * 0.055, z: ((at.z - h.z) / d) * flies }, "ls:hand_grenade", true);
      return;
    }
  }
  if (now < m.next || n > m.g.range || !sees(e.dimension, e.getHeadLocation(), aimAt(t))) return;
  if (!m.burst) m.burst = Math.min(m.left, m.f.burst);
  shoot(e, m, t);
  m.left--;
  m.burst--;
  m.next = now + (m.burst ? 2 : 26 - m.f.age * 2 + some(16));
}

/** Holds the shield up for a while and then opens up to strike. */
function guard(e, m, t, now) {
  if (now < m.guard) return;
  const up = !m.up && t && far(e.location, t.location) < 12;
  m.up = !!up;
  m.guard = now + (up ? 25 + some(25) : 20 + some(20));
  if (e.getProperty("ls:guard") !== m.up) e.setProperty("ls:guard", m.up);
}

/** Everybody goes to their own side first, and then they strike. */
function surround(e, m, t, now) {
  if (m.around) {
    if (now < m.around) return;
    m.around = 0;
    m.waits = now + 120;
    e.triggerEvent("ls:around_over");
  } else if (t && now >= (m.waits ?? 0) && now % 10 === 0) {
    const n = far(e.location, t.location);
    if (n < 3 || n > 16 || !band.some((o) => o.isValid && o.id !== e.id && target(o)?.id === t.id)) return;
    m.around = now + 70;
    e.triggerEvent("ls:around");
  }
}

const RIDES = 0.33, HORSE = "ls:war_horse";
/** Around the one they are after. A horse here does not listen to a rider who is no player, so it is pushed. */
function ride(e, m, t) {
  const horse = e.getComponent("minecraft:riding")?.entityRidingOn;
  if (!horse?.isValid || horse.typeId !== HORSE) return;
  const h = horse.location, to = t?.location ?? m.home;
  if (!to || (!t && flat(h, to) < 6)) return;
  m.way ??= some(2) ? 1 : -1;
  const v = horse.getVelocity();
  // Something is in the way: over it, and if that does not help, the other way around.
  m.stuck = Math.hypot(v.x, v.z) < 0.05 ? (m.stuck ?? 0) + 1 : 0;
  if (m.stuck > 12) {
    m.way = -m.way;
    m.stuck = 0;
  }
  const n = flat(h, to) || 1, out = { x: (h.x - to.x) / n, z: (h.z - to.z) / n }, off = t ? Math.max(-1, Math.min(1, (n - 11) / 6)) : 1, round = t ? Math.sqrt(1 - off * off * 0.9) * m.way : 0;
  const x = -out.x * off - out.z * round, z = -out.z * off + out.x * round, l = Math.hypot(x, z) || 1;
  horse.applyImpulse({ x: (x / l) * RIDES - v.x, y: m.stuck > 2 && horse.isOnGround ? 0.5 : 0, z: (z / l) * RIDES - v.z });
  horse.setRotation({ x: 0, y: (Math.atan2(-x, z) * 180) / Math.PI });
}

/** An army of the Iron Age comes on horseback. */
export function mount(e, home) {
  const horse = W.dim.spawnEntity(HORSE, e.location);
  begin(e).home = home;
  horse.getComponent("minecraft:rideable").addRider(e);
}

/** Away, and the horse with it. */
export function leave(e) {
  const horse = e.getComponent("minecraft:riding")?.entityRidingOn;
  e.remove();
  if (horse?.isValid && horse.typeId === HORSE) horse.remove();
}

export function tick() {
  const now = system.currentTick;
  if (now % 20 === 0) {
    band = W.dim.getEntities({ families: ["ls_foe"] });
    if (minds.size > band.length) for (const id of [...minds.keys()]) if (!band.some((e) => e.id === id)) minds.delete(id);
  }
  // Without its rider it is a horse like any other, for whoever tames it.
  if (now % 20 === 10) for (const h of W.dim.getEntities({ type: HORSE })) {
    if (h.getComponent("minecraft:rideable")?.getRiders().length) continue;
    if (!h.hasTag("ls_alone")) h.addTag("ls_alone");
    else {
      W.dim.spawnEntity("minecraft:horse", h.location);
      h.remove();
    }
  }
  if (now % 2) return;
  for (const e of band) {
    if (!e.isValid || (e.getComponent("minecraft:health")?.currentValue ?? 0) <= 0) continue;
    const m = mind(e) ?? begin(e);
    if (e.getEffect("slowness")?.amplifier > 4) continue;
    const t = target(e);
    if (m.g) gunner(e, m, t, now);
    else if (m.f.bow) m.f.age === 2 && ride(e, m, t);
    else {
      guard(e, m, t, now);
      if (m.f.age >= 2) surround(e, m, t, now);
    }
  }
}

/** A shield that is up stops what comes from the front. */
export function start() {
  world.beforeEvents.entityHurt.subscribe((e) => {
    const who = e.hurtEntity, m = who?.isValid && minds.get(who.id), by = e.damageSource.damagingProjectile ?? e.damageSource.damagingEntity;
    if (!m?.up || !by?.isValid) return;
    const v = who.getViewDirection(), l = who.location, x = by.location.x - l.x, z = by.location.z - l.z;
    if ((x * v.x + z * v.z) / ((Math.hypot(x, z) || 1) * (Math.hypot(v.x, v.z) || 1)) < 0.3) return;
    e.cancel = true;
    const dim = who.dimension, at = { ...l };
    system.run(() => dim.playSound("item.shield.block", at));
  });
}
