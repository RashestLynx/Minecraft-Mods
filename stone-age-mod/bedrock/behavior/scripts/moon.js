import { world, system, MolangVariableMap, EquipmentSlot } from "@minecraft/server";
import * as Land from "./moonland.js";
import * as Base from "./base.js";
import * as Rocket from "./rocket.js";
import { text } from "./base.js";
import { tell } from "./flint/store.js";
import { busy } from "./titles.js";

/**
 * The moon as it is: a sixth of the weight, no air and so no fire and no plants, a black sky, boiling in the sun and freezing in the dark.
 * A suit with a tank, a sealed room, a tether or the rocket keep people alive. Its day is as long as the game's: here that is one clock for all worlds.
 */
const { MOON } = Land, SKY = "ls:moon_sky", { AIR_TANK, TANK } = Base;
/** Ticks somebody can hold their breath, and what is left of the weight. */
export const BREATH = 300;
const WORN = [[EquipmentSlot.Head, "ls:space_helmet"], [EquipmentSlot.Chest, "ls:space_chestplate"], [EquipmentSlot.Legs, "ls:space_leggings"], [EquipmentSlot.Feet, "ls:space_boots"]];
export const on = (e) => e.dimension.id === MOON;
const creative = (p) => /creative|spectator/i.test(p.getGameMode()), bag = (p) => p.getComponent("minecraft:inventory").container;

export function register(dimensionRegistry) {
  dimensionRegistry.registerCustomDimension(MOON);
}

/** How high the sun stands: 1 over the head, 0 at the horizon. */
export const sun = () => Math.cos(((world.getTimeOfDay() - 6000) * Math.PI) / 12000);
/** In °C. Nothing holds the warmth, so shade is as cold as night. */
export function temperature(dim, l) {
  if (Base.airAt(dim, l)) return 21;
  const s = sun(), open = (dim.getTopmostBlock({ x: l.x, z: l.z })?.y ?? -999) <= l.y;
  return s > 0 && open ? -20 + 140 * s ** 0.25 : s > 0 ? -100 : -150;
}

// ---------------------------------------------------------------- satellites

const COUNT = "ls:satellites";
export const satellites = () => world.getDynamicProperty(COUNT) ?? 0;
export const orbit = (n) => world.setDynamicProperty(COUNT, n);

// ---------------------------------------------------------------- breathing

export function suited(p) {
  const e = p.getComponent("minecraft:equippable");
  return !!e && WORN.every(([slot, id]) => e.getEquipment(slot)?.typeId === id);
}
function* tanks(p) {
  const c = bag(p);
  for (let i = 0; i < c.size; i++) {
    const s = c.getItem(i);
    if (s?.typeId === AIR_TANK) yield [i, s, s.getComponent("minecraft:durability")];
  }
}
/** Seconds of air in all tanks somebody carries. */
export const airLeft = (p) => [...tanks(p)].reduce((n, [, , d]) => n + TANK - d.damage, 0);
export const ready = (p) => creative(p) || (suited(p) && airLeft(p) > 0);

/** {breath, fine, x, z, sky}. */
const people = new Map();
const of = (p) => people.get(p.id) ?? (people.set(p.id, { breath: BREATH, fine: true }), people.get(p.id));

/** Once a second: where the air comes from, if from anywhere. */
function second(p, me) {
  const dim = p.dimension, inside = Base.airAt(dim, p.getHeadLocation()), wears = suited(p), from = inside ?? (wears ? Base.lineAt(dim, p.location) : undefined), on_ = p.getComponent("minecraft:riding")?.entityRidingOn, ship = Rocket.isRocket(on_);
  me.inside = !!inside;
  if (from) {
    Base.breathed(from, 20);
    for (const [i, s, d] of tanks(p)) if (d.damage > 0) {
      if (Base.fillTank(from, s, 60)) bag(p).setItem(i, s);
      break;
    }
  }
  if (from || ship) return true;
  if (!wears) return void tell(p, "§c" + text("vacuum"));
  // The rover has air of its own to plug a suit into.
  if (on_?.typeId === "ls:moon_rover" && on_.getDynamicProperty("ls:fuel") > 0) return true;
  for (const [i, s, d] of tanks(p)) {
    if (d.damage >= TANK) continue;
    d.damage++;
    bag(p).setItem(i, s);
    const left = airLeft(p);
    if (left <= TANK / 8 && left % 10 === 0) {
      tell(p, "§c" + text("low", Math.max(1, Math.floor((left * 100) / TANK))));
      p.playSound("note.pling", { volume: 0.7, pitch: 1.8 });
    }
    if (left % 4 === 0) p.playSound("ls.suit_breath", { volume: 0.5 });
    return true;
  }
  tell(p, "§c" + text("empty"));
}

function breathe(p, t) {
  const me = of(p);
  if (creative(p)) return void (me.breath = BREATH);
  if (t % 20 === 0) {
    me.fine = !!second(p, me);
    if (!me.fine && me.breath <= 0) p.applyDamage(3, { cause: "none" });
  }
  me.breath = Math.max(0, Math.min(BREATH, me.breath + (me.fine ? 5 : -1)));
}

// ---------------------------------------------------------------- weight, sky and steps

function floats(p, t) {
  if (t % 10 || p.isFlying) return;
  // The one is for the way down, the other for the way up.
  p.addEffect("slow_falling", 30, { showParticles: false });
  p.addEffect("jump_boost", 30, { amplifier: 4, showParticles: false });
}

/** Things fall as slowly as people do. */
function things(p) {
  for (const e of p.dimension.getEntities({ type: "minecraft:item", location: p.location, maxDistance: 24, closest: 24 })) if (!e.isOnGround) e.applyImpulse({ x: 0, y: 0.033, z: 0 });
}

/** The black sky with its stars, sun and Earth is a thing that goes with somebody, and only they see it. */
function sky(p, t) {
  const me = of(p), at = p.getHeadLocation();
  if (!me.sky?.isValid || me.sky.dimension.id !== MOON) {
    if (!p.dimension.isChunkLoaded(at)) return;
    me.sky = p.dimension.spawnEntity(SKY, at);
    p.setPropertyOverrideForEntity(me.sky, "ls:seen", true);
    p.runCommand("fog @s remove ls_moon");
    p.runCommand("fog @s push ls:moon ls_moon");
  }
  me.sky.teleport(at, { rotation: { x: 0, y: 0 } });
  if (t % 20) return;
  me.sky.setProperty("ls:sun", (((world.getTimeOfDay() - 6000 + 24000) % 24000) * 360) / 24000 - (world.getTimeOfDay() >= 18000 ? 360 : 0));
  // The Earth is dark when the moon is full, and the other way around.
  me.sky.setProperty("ls:phase", (world.getMoonPhase() + 4) % 8);
}

const DUSTY = /^ls:(dark_)?moon_dust$/;
/** Throws up dust: without air it flies in a bow and falls again. Feet push it ahead of them, and wheels (fast, in blocks a second) throw it high. */
export function dust(dim, at, many, dx = 0, dz = 0, wide = 0.15, fast = 0) {
  const v = new MolangVariableMap(), under = dim.getBlock({ x: at.x, y: at.y - 0.3, z: at.z })?.typeId;
  if (!DUSTY.test(under ?? "")) return;
  v.setFloat("variable.many", many);
  v.setFloat("variable.dx", dx);
  v.setFloat("variable.dz", dz);
  v.setFloat("variable.wide", wide);
  v.setFloat("variable.fast", fast);
  v.setFloat("variable.shade", under === "ls:dark_moon_dust" ? 0.45 : 0.72);
  dim.spawnParticle(fast ? "ls:rover_dust" : "ls:moon_dust", { ...at, y: at.y + 0.06 }, v);
}
function steps(p) {
  const me = of(p);
  if (!p.isOnGround) me.air = (me.air ?? 0) + 2;
  else {
    // Coming down from a jump throws it up all around.
    if (me.air > 5) dust(p.dimension, p.location, 30 + Math.min(40, me.air), 0, 0, 0.3);
    me.air = 0;
  }
  const { x, y, z } = p.location, dx = x - (me.x ?? x), dz = z - (me.z ?? z), gone = Math.hypot(dx, dz);
  if (me.x !== undefined && gone < 0.63) return;
  me.x = x;
  me.z = z;
  if (gone < 0.6 || gone > 6 || !p.isOnGround) return;
  me.left = !me.left;
  const side = me.left ? 0.13 : -0.13, at = { x: x + (dz / gone) * side, y: Math.floor(y + 0.05), z: z - (dx / gone) * side }, under = p.dimension.getBlock({ x: at.x, y: at.y - 1, z: at.z });
  if (!DUSTY.test(under?.typeId ?? "") || !under.above()?.isAir) return;
  const v = new MolangVariableMap();
  v.setFloat("variable.kind", 0);
  v.setFloat("variable.size", 0.22);
  v.setFloat("variable.yaw", (Math.atan2(-dx, -dz) * 180) / Math.PI);
  // No wind and no rain ever wipes away a step on the moon.
  v.setFloat("variable.life", 36000);
  p.dimension.spawnParticle("ls:footprint_moon", { ...at, y: at.y + 0.015 }, v);
  dust(p.dimension, at, p.isSprinting ? 24 : 14, dx / gone, dz / gone);
}

const VISOR = "\uE940", visors = new Map();
const sign = (n) => String.fromCharCode(n);
/** The dial on the left edge of the visor, said in more blank signs: its level, its color and the four figures of the time. */
export function dial(left) {
  const level = Math.min(20, Math.ceil((left * 20) / TANK)), color = left > TANK * 0.35 ? 0 : left > TANK * 0.15 ? 1 : 2, m = Math.min(99, Math.floor(left / 60)), s = left % 60;
  return sign(0xe950 + level) + sign(0xe966 + color) + (m > 9 ? sign(0xe970 + Math.floor(m / 10)) : "") + sign(0xe980 + (m % 10)) + sign(0xe990 + Math.floor(s / 10)) + sign(0xe9a0 + (s % 10));
}
/** With the helmet on one looks out through its visor, anywhere. Our ui/hud_screen.json draws it for a title of that sign. */
function visor(p, t) {
  if (busy.get(p.id) > t) return;
  const wears = p.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Head)?.typeId === WORN[0][1], was = visors.get(p.id);
  let says = " ";
  if (wears) {
    const [first] = tanks(p);
    says = VISOR + (first || (on(p) && !creative(p)) ? dial(airLeft(p)) : "");
  }
  // Said again now and then, as other titles take its place.
  if (wears ? was?.says === says && t - was.t < 160 : !was) return;
  if (wears) visors.set(p.id, { says, t });
  else visors.delete(p.id);
  p.onScreenDisplay.setTitle(says, { fadeInDuration: 0, stayDuration: 2, fadeOutDuration: 0 });
}

/** Back home everything is as it was. */
function home(p, me) {
  if (me.sky?.isValid) me.sky.remove();
  p.runCommand("fog @s remove ls_moon");
  p.removeEffect("slow_falling");
  p.removeEffect("jump_boost");
  people.delete(p.id);
}

const LIVES = /^minecraft:(player|item|xp_orb|armor_stand|zombie.*|husk|drowned|skeleton.*|stray|bogged|wither.*|phantom|zoglin|iron_golem|snow_golem|copper_golem|shulker.*|.*minecart|.*boat.*|arrow|painting)$/;
/** Without air animals do not last long. */
function gasps(p, seen) {
  for (const e of p.dimension.getEntities({ location: p.location, maxDistance: 48, families: ["mob"] })) {
    if (seen.has(e.id) || LIVES.test(e.typeId) || Rocket.isRocket(e.getComponent("minecraft:riding")?.entityRidingOn) || Base.airAt(p.dimension, e.getHeadLocation())) continue;
    seen.add(e.id);
    e.applyDamage(4, { cause: "none" });
  }
}

export function tick() {
  const t = system.currentTick, here = [], seen = new Set();
  for (const p of world.getAllPlayers()) {
    if (!p.isValid) continue;
    if (t % 5 === 0) visor(p, t);
    if (!on(p)) {
      const me = people.get(p.id);
      if (me) home(p, me);
      continue;
    }
    here.push(p);
    of(p);
    sky(p, t);
    breathe(p, t);
    floats(p, t);
    things(p);
    if (t % 2 === 0) steps(p);
    if (t % 40 === 0) gasps(p, seen);
    // Nobody falls out of the world while its ground is still being written.
    const l = p.location;
    if (l.y < Land.height(Math.floor(l.x), Math.floor(l.z)) && !Land.ready(Math.floor(l.x), Math.floor(l.z))) p.teleport({ ...l, y: Land.height(Math.floor(l.x), Math.floor(l.z)) + 3 });
  }
  Land.tick(here);
}
export function left(id) {
  const me = people.get(id);
  if (me?.sky?.isValid) me.sky.remove();
  people.delete(id);
  visors.delete(id);
  busy.delete(id);
}
/** One that was left behind when the game closed. */
export function stray(e) {
  if (e.typeId === SKY) system.runTimeout(() => e.isValid && ![...people.values()].some((me) => me.sky?.id === e.id) && e.remove(), 5);
}

// ---------------------------------------------------------------- no fire, no plants

const BURNS = /^(minecraft:(torch|soul_torch|copper_torch|campfire|soul_campfire|lantern|soul_lantern|(\w+_)?candle|flint_and_steel|fire_charge|fireball)|ls:.*torch.*|lf:fire_pit)$/, FURNACE = /^minecraft:(lit_)?(furnace|blast_furnace|smoker)$/;
const GROWS = /seeds$|sapling$|propagule$|azalea$|_pips$|^minecraft:(carrot|potato|beetroot|sweet_berries|sugar_cane|bamboo|cactus|cocoa_beans|\w*mushroom|\w*tulip|dandelion|poppy)$/;
export function used({ player: p, block, blockFace, itemStack: s }) {
  if (block.dimension.id !== MOON) return false;
  const id = s?.typeId ?? "", fire = BURNS.test(id) || (FURNACE.test(block.typeId) && !p.isSneaking);
  if (!fire && !GROWS.test(id)) return false;
  const [x, y, z] = { Up: [0, 1, 0], Down: [0, -1, 0], North: [0, 0, -1], South: [0, 0, 1], West: [-1, 0, 0], East: [1, 0, 0] }[blockFace] ?? [0, 0, 0];
  if (Base.airAt(block.dimension, { x: block.x + x, y: block.y + y, z: block.z + z })) return false;
  system.run(() => tell(p, text(fire ? "nofire" : "nogrow")));
  return true;
}
