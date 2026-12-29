import { world, system } from "@minecraft/server";
import { define, say, use, T, nameOf } from "./store.js";
import * as Engine from "../engine.js";
import { now } from "../clock.js";
import { chill } from "../warmth.js";
import * as Wilds from "./wilds.js";

/** The Great Engine and its Warden, the Loom Hall and the Pale Weaver, and what lives in the deep. */
const PARTS = ["brass_plate", "black_bronze_plate", "electrum_plate", "steel_plate"], bits = (n) => [0, 1, 2, 3].filter((i) => n & (1 << i)).length;
const WARDEN = "flintfall:rust_warden", WEAVER = "flintfall:pale_weaver", LIGHT = "flintfall:watchlight", THIEF = "flintfall:ringtail";
define("great_engine", {
  floor: false,
  fresh: () => ({ parts: 0 }),
  click(s, p, h) {
    const d = s.d, i = PARTS.findIndex((n) => h?.typeId === `flintfall:${n}`);
    if (s.state("lit")) return say(p, "engine_runs");
    if (i >= 0 && !(d.parts & (1 << i))) {
      d.parts |= 1 << i;
      use(p);
      s.sound("random.anvil_use", 0.7);
      s.save();
      if (d.parts === 15 && !d.woken) return wake(s, p);
      return say(p, "engine_parts", bits(d.parts));
    }
    if (d.parts === 15 && h?.typeId === "flintfall:engine_heart") {
      use(p);
      s.set("lit", true);
      Object.assign(Wilds.state(), { calm: true, ends: 0, next: 0 });
      Wilds.keep();
      s.sound("beacon.activate", 0.6, 3);
      return Wilds.tellAll("engine_restored");
    }
    if (d.parts === 15) say(p, "engine_heart");
    else say(p, "engine_needs", PARTS.filter((_, k) => !(d.parts & (1 << k))).map(nameOf).join(", "));
  },
  every: 20,
  tick(s) {
    if (s.state("lit")) for (let i = 0; i < 3; i++) s.puff("minecraft:endrod", [Math.random(), 1.1, Math.random()]);
  },
});
function wake(s, p) {
  const v = p.getViewDirection(), east = Math.abs(v.x) > Math.abs(v.z), at = { x: s.x + (east ? -Math.sign(v.x) * 4 : 0), y: s.y, z: s.z + (east ? 0 : -Math.sign(v.z) * 4) };
  for (let i = 0; i < 4 && !s.dim.getBlock(at)?.isAir; i++) at.y++;
  s.dim.spawnEntity(WARDEN, { x: at.x + 0.5, y: at.y, z: at.z + 0.5 });
  s.d.woken = true;
  s.save();
  Wilds.tellAll("warden");
  s.dim.playSound("mob.wither.spawn", at, { volume: 1.5, pitch: 0.7 });
}

const health = (e) => e.getComponent("minecraft:health"), dist = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
const prey = (e, r) => e.dimension.getPlayers({ location: e.location, maxDistance: r }).filter((p) => Wilds.mortal(p) && (health(p)?.currentValue ?? 0) > 0).sort((a, b) => dist(a.location, e.location) - dist(b.location, e.location))[0];
/** Every five seconds it slams the ground, and when it is half beaten it calls others. */
function warden(e, t) {
  const h = health(e), dim = e.dimension, at = e.location;
  if (h.currentValue < h.effectiveMax / 2 && !e.getDynamicProperty("flintfall:called")) {
    e.setDynamicProperty("flintfall:called", true);
    for (let i = 0; i < 3; i++) dim.spawnEntity("flintfall:rustwalker", { x: at.x + Math.random() * 4 - 2, y: at.y + 0.1, z: at.z + Math.random() * 4 - 2 });
    dim.playSound("mob.ravager.roar", at, { volume: 2, pitch: 0.6 });
  }
  if (t % 100 !== 0 || !prey(e, 7)) return;
  for (let i = 0; i < 6; i++) dim.spawnParticle("minecraft:large_explosion", { x: at.x + Math.random() * 4 - 2, y: at.y + 0.3, z: at.z + Math.random() * 4 - 2 });
  dim.playSound("random.anvil_land", at, { volume: 1.5, pitch: 0.5 });
  for (const p of dim.getPlayers({ location: at, maxDistance: 6 })) if (p.isOnGround && Wilds.mortal(p) && Math.abs(p.location.y - at.y) < 3) {
    p.applyDamage(5, { cause: "entityAttack", damagingEntity: e });
    p.applyKnockback({ x: 0, z: 0 }, 0.6);
  }
}

// ---------------------------------------------------------------- the Loom Hall

const BRAZIER = "flintfall:ember_brazier", COCOON = "flintfall:frozen_cocoon", LIT = "flintfall:lit", SEED = "flintfall:seed";
function* round(dim, { x, y, z }, r = 20) {
  const { min, max } = dim.heightRange;
  for (let b = Math.max(min, y - 8); b <= Math.min(max - 1, y + 8); b++) for (let a = x - r; a <= x + r; a++) for (let c = z - r; c <= z + r; c++) {
    const o = dim.getBlock({ x: a, y: b, z: c });
    if (o && (o.typeId === BRAZIER || o.typeId === COCOON)) yield o;
  }
}
const floor = ({ x, y, z }) => ({ x: Math.floor(x), y: Math.floor(y), z: Math.floor(z) }), halls = new Map();
/** The braziers around here. They cannot be broken, so where they stand is only looked for once. */
function braziers(dim, at) {
  const k = `${at.x},${at.y},${at.z}`;
  if (!halls.has(k)) halls.set(k, [...round(dim, at)].filter((b) => b.typeId === BRAZIER).map((b) => b.location));
  return halls.get(k).map((p) => dim.getBlock(p)).filter((b) => b?.typeId === BRAZIER);
}
const lit = (dim, at) => braziers(dim, at).filter((b) => b.permutation.getState(LIT));
/** Holds an ember seed for good once given one; the Weaver can only put out the flame. */
define("ember_brazier", {
  floor: false,
  bare: true,
  click(s, p, h) {
    if (s.state(LIT)) return;
    const seed = s.state(SEED);
    if (!seed && h?.typeId !== "flintfall:ember_seed") return say(p, "brazier");
    if (!seed) use(p);
    s.block.setPermutation(s.block.permutation.withState(SEED, true).withState(LIT, true));
    s.sound("mob.blaze.shoot", 0.8);
    halls.clear();
    const all = [...round(s.dim, s.pos)], egg = all.find((b) => b.typeId === COCOON);
    if (egg && all.filter((b) => b.typeId === BRAZIER && b.permutation.getState(LIT)).length >= 3) hatch(s.dim, egg);
  },
});
define("frozen_cocoon", { floor: false, bare: true, click: (s, p) => say(p, "cocoon", [...round(s.dim, s.pos)].filter((b) => b.typeId === BRAZIER && b.permutation.getState(LIT)).length) });
function hatch(dim, b) {
  const at = b.location;
  b.setType("minecraft:air");
  const e = dim.spawnEntity(WEAVER, { x: at.x + 0.5, y: at.y, z: at.z + 0.5 });
  e.setDynamicProperty("flintfall:home", at);
  Wilds.tellAll("weaver");
  dim.playSound("random.glass", at, { volume: 3, pitch: 0.4 });
  return e;
}
const home = (e) => {
  const h = e.getDynamicProperty("flintfall:home");
  if (h) return h;
  const at = floor(e.location);
  system.run(() => e.isValid && e.setDynamicProperty("flintfall:home", at));
  return at;
};
const mad = (e) => health(e).currentValue < health(e).effectiveMax / 2;
/** She floats around whoever is close, throws ice and puts out the braziers. */
function weaver(e, t) {
  const dim = e.dimension, h = home(e), at = e.location, who = prey(e, 40), rage = mad(e), mid = { x: h.x + 0.5, y: h.y + 1.5, z: h.z + 0.5 };
  let to = mid;
  if (who) {
    const l = who.location, a = Math.atan2(at.z - l.z, at.x - l.x) + 0.5;
    to = { x: l.x + Math.cos(a) * 8, y: l.y + 1.6 + Math.sin(t * 0.05), z: l.z + Math.sin(a) * 8 };
  }
  if (dist(to, mid) > 14) to = mid;
  const v = e.getVelocity(), d = dist(to, at) || 1, k = Math.min(0.2, d * 0.08) / d;
  e.applyImpulse({ x: (to.x - at.x) * k - v.x * 0.45, y: (to.y - at.y) * k - v.y * 0.45, z: (to.z - at.z) * k - v.z * 0.45 });
  if (t % 20 === 0) {
    for (let i = 0; i < 6; i++) dim.spawnParticle("minecraft:snowflake_particle", { x: at.x + Math.random() * 3 - 1.5, y: at.y + 1 + Math.random() * 2, z: at.z + Math.random() * 3 - 1.5 });
    for (const p of dim.getPlayers({ location: at, maxDistance: 3 })) if (Wilds.mortal(p)) {
      p.applyDamage(3, { cause: "freezing" });
      freeze(p, 60);
    }
  }
  if (t % 240 === 0) {
    const on = lit(dim, h), b = on[Math.floor(Math.random() * on.length)];
    if (b) {
      b.setPermutation(b.permutation.withState(LIT, false));
      dim.playSound("random.fizz", b.location, { volume: 2, pitch: 0.6 });
      Wilds.tellAll("snuffed");
    }
  }
  if (!who) return;
  if (t % (rage ? 44 : 64) === 0) {
    for (const i of rage ? [-2, -1, 0, 1, 2] : [-1, 0, 1]) ice(e, who, i * 0.16);
    dim.playSound("mob.snowgolem.shoot", at, { volume: 1.5, pitch: 0.5 });
  }
  const b = t % 200 === 100 && who.isOnGround && dim.getBlock(who.location);
  if (b && b.isAir) b.setType("minecraft:web");
}
function ice(e, who, turn) {
  const a = e.getHeadLocation(), l = who.getHeadLocation(), x = l.x - a.x, y = l.y - 0.5 - a.y, z = l.z - a.z, cos = Math.cos(turn), sin = Math.sin(turn), flat = Math.hypot(x, z), v = { x: x * cos - z * sin, y: y + flat * 0.06, z: x * sin + z * cos }, n = 1.35 / (Math.hypot(v.x, v.y, v.z) || 1);
  const s = e.dimension.spawnEntity("flintfall:ice_shard", { x: a.x + (v.x / (flat || 1)) * 1.2, y: a.y - 0.4, z: a.z + (v.z / (flat || 1)) * 1.2 }), fly = s.getComponent("minecraft:projectile");
  fly.owner = e;
  fly.shoot({ x: v.x * n, y: v.y * n, z: v.z * n });
}
export function freeze(p, n) {
  p.addEffect("slowness", n, { amplifier: 1, showParticles: false });
  if (p.typeId === "minecraft:player") chill(p, n / 500);
}
export function struck({ projectile: e }, who) {
  if (e?.isValid && e.typeId === "flintfall:ice_shard" && who?.isValid && who.typeId !== WEAVER) freeze(who, 70);
}
/** Before she is hurt: her ice holds unless two braziers burn. */
export function hurt(e) {
  const who = e.hurtEntity;
  if (who.typeId !== WEAVER || /^(void|selfDestruct|override)$/.test(e.damageSource.cause) || lit(who.dimension, home(who)).length >= 2) return;
  e.damage *= 0.1;
  const p = e.damageSource.damagingEntity;
  system.run(() => {
    if (p?.isValid && p.typeId === "minecraft:player") say(p, "weaver_shield");
    if (who.isValid) who.dimension.playSound("hit.amethyst_block", who.location, { pitch: 1.6 });
  });
}
export function died(e) {
  if (e.typeId !== WEAVER) return;
  Wilds.state().thawed = true;
  Wilds.keep();
  Wilds.tellAll("weaver_dead");
}

/** Turns the year to the next season. */
define("season_dial", {
  floor: false,
  bare: true,
  click(s, p, h, { sneak }) {
    if (s.dim.id !== "minecraft:overworld") return;
    if (!sneak) return say(p, "dial", now.clock.season().toLowerCase());
    Engine.setYear((Math.floor(now.clock.year) + 1) % 4);
    s.sound("beacon.power", 0.7);
    say(p, "dial", now.clock.season().toLowerCase());
  },
});

// ---------------------------------------------------------------- beasts

const alarm = new Map(), FOOD = /beef|porkchop|chicken|mutton|rabbit$|cod$|salmon$|bread|apple|carrot|potato|berries|melon_slice|cookie|pie$|venison|meat|cheese|pear$|cherry$|plum$|peach$|fig$|jam$|turnip$|onion$|cabbage$|parsnip$|peanut|berries$|tomato$|corn$|cucumber$|pepper$|eggplant$|lettuce$|banana$|mango$|orange$|lime$|pine_nuts$/;
/** A drifting lamp that never fights. When it sees somebody it calls for help. */
function watch(e) {
  const who = prey(e, 18);
  let sees = false;
  if (who) {
    const a = e.getHeadLocation(), b = who.getHeadLocation(), d = dist(a, b) || 1;
    try { sees = !e.dimension.getBlockFromRay(a, { x: (b.x - a.x) / d, y: (b.y - a.y) / d, z: (b.z - a.z) / d }, { maxDistance: d, includePassableBlocks: false }); } catch (x) {}
  }
  const was = alarm.get(e.id) ?? 0, n = sees ? was + 10 : Math.max(0, was - 10);
  alarm.set(e.id, n);
  if (sees && (n === 40 || (n > 40 && n % 200 === 0))) ring(e);
}
export function ring(e) {
  const dim = e.dimension, at = floor(e.location), n = dim.getEntities({ type: "flintfall:clatterling", location: at, maxDistance: 24 }).length;
  dim.playSound("block.bell.hit", at, { volume: 2.5, pitch: 0.5 });
  let made = 0;
  for (let i = 0; i < 12 && made < 2 && n + made < 6; i++) {
    const p = { x: at.x + Math.floor(Math.random() * 9) - 4, y: at.y, z: at.z + Math.floor(Math.random() * 9) - 4 };
    let b = dim.getBlock(p);
    if (!b?.isAir) continue;
    for (let k = 0; k < 6 && b.below()?.isAir; k++) b = b.below();
    if (b.below()?.isAir || b.below()?.isLiquid) continue;
    dim.spawnEntity("flintfall:clatterling", b.bottomCenter());
    made++;
  }
  return made;
}
/** Runs off with food left on the ground. */
function steal(e) {
  const at = e.location, all = e.dimension.getEntities({ type: "minecraft:item", location: at, maxDistance: 9 }).filter((i) => FOOD.test(i.getComponent("minecraft:item")?.itemStack.typeId ?? "") && Math.abs(i.location.y - at.y) < 3).sort((a, b) => dist(a.location, at) - dist(b.location, at)), i = all[0];
  if (!i) return;
  const d = dist(i.location, at);
  if (d > 1.5) {
    const push = e.isOnGround ? 0.32 : 0.05;
    e.applyImpulse({ x: ((i.location.x - at.x) / d) * push, y: e.isOnGround ? 0.12 : 0, z: ((i.location.z - at.z) / d) * push });
    return;
  }
  const s = i.getComponent("minecraft:item").itemStack, where = i.location;
  i.remove();
  if (s.amount > 1) {
    s.amount--;
    e.dimension.spawnItem(s, where).clearVelocity();
  }
  const h = health(e);
  h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + 2));
  e.dimension.playSound("mob.fox.eat", at, { pitch: 1.2 });
}

const each = (type, run) => {
  for (const e of Wilds.land().getEntities({ type })) if (e.isValid) run(e);
};
let bosses = [];
export function tick() {
  const t = system.currentTick;
  if (t % 20 === 0) bosses = [WARDEN, WEAVER].flatMap((type) => Wilds.land().getEntities({ type }));
  for (const e of bosses) {
    if (!e.isValid) continue;
    if (e.typeId === WEAVER) t % 4 === 0 && weaver(e, t);
    else if (t % 20 === 0) warden(e, t);
  }
  if (t % 5 !== 1) return;
  each(THIEF, steal);
  if (t % 10 !== 6) return;
  each(LIGHT, watch);
  if (t % 1200 === 6) alarm.clear();
}
