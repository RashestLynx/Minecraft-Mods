import { world, system, BlockVolume, Difficulty } from "@minecraft/server";
import { config } from "./config.js";
import * as W from "./world.js";
import { players } from "./engine.js";
import { coldAt } from "./survive.js";
import * as Taming from "./taming.js";
import * as Warmth from "./warmth.js";
import { WORDS, FOLK, SCREAMS as HEARD } from "./feralwords.js";
import { FOES } from "./foelist.js";
import * as Foes from "./foes.js";
import * as Locks from "./locks.js";
import * as Camp from "./workers/camp.js";
import * as Traps from "./traps.js";

/** People who went mad in the woods: where their camps are, who holds them, the raids, and the traps against them. How its people fight is in entities/wild. */
const FIRE = "ls:bonfire", STAKES = "ls:stakes", SNARE = "ls:snare";
/** What pricks: how much each time, and how much it slows down. Barbed wire hurts less than stakes and holds longer. */
const PRICKS = { [STAKES]: [3, 2], "ls:barbed_wire": [2, 4] };
/** Ticks between two looks, and the chance of a camp and of a raid at each. The first ones come when a world is a day and two days old. */
const EVERY = 200, DAY = 24000, SETTLES = 0.02, RAIDS = 0.05, ROAMS = 0.04;
/** How far apart two camps of theirs are, how far it raids, and how far around its fire a camp of yours is safe. */
const APART = 500, REACH = 400, SAFE = 48, RADIUS = 7;
/** Ticks for which the screams are heard before the raid. */
export const SCREAMS = 300;
const GROUND = /^(minecraft:(grass_block|dirt|coarse_dirt|podzol|mycelium|.*dirt|mud|moss_block|sand|red_sand|gravel|clay|snow|stone)|ls:(dry_grass|burned_ground|frozen_ground))$/;
const LIGHTS = new Set(["minecraft:torch", "minecraft:soul_torch", "minecraft:flint_and_steel", "minecraft:fire_charge", "ls:fire_drill"]);

const cell = ({ x, y, z }) => ({ x: Math.floor(x), y: Math.floor(y), z: Math.floor(z) });
const flatFar = (a, b) => Math.hypot(a.x - b.x, a.z - b.z);
const same = (a, b) => a.x === b.x && a.y === b.y && a.z === b.z;
const calm = () => world.getDifficulty() === Difficulty.Peaceful;
const winterAt = ({ x, y, z }) => coldAt(x, y, z);
const near = (at, r) => W.dim.getPlayers({ location: at, maxDistance: r });
const tell = (at, key, age = 0) => near(at, 64).forEach((p) => p.sendMessage((WORDS[key] ?? key).replace("%s", FOLK[age])));

// ---------------------------------------------------------------- ages

const FERALS = { fighter: "ls:feral_brawler", shooter: "ls:feral_archer", leader: "ls:feral_alpha" };
/** Who does this in the band of an age. */
export const who = (age, role) => (age ? Object.keys(FOES).find((id) => FOES[id].age === age && FOES[id].role === role) : FERALS[role]);
const ageOf = (id) => FOES[id]?.age ?? 0;
const roleOf = (id) => FOES[id]?.role ?? Object.keys(FERALS).find((k) => FERALS[k] === id);
/** Whose enemies come: those of the age somebody is in. Where no ages are played it is always the ferals. */
export const age = (p) => (p && config.stoneAge ? Locks.of(p) : 0);
const ageAt = (at) => age(W.dim.getPlayers({ location: at, maxDistance: 128, closest: 1 })[0]);

/** Those of a past age make room for those of the next, while nobody is near. */
function replaced(e, camp) {
  const p = W.dim.getPlayers({ location: e.location, maxDistance: 96, closest: 1 })[0], now = age(p);
  if (!p || now <= ageOf(e.typeId) || flatFar(p.location, e.location) < 24 || W.typeAt(camp.x, camp.y, camp.z) !== FIRE) return false;
  const next = who(now, roleOf(e.typeId));
  if (!next) return false;
  W.dim.spawnEntity(next, e.location).setDynamicProperty("ls:camp", camp);
  e.remove();
  return true;
}

// ---------------------------------------------------------------- camps

let all;
/** at, yours, beaten, raids: how many it has sent so far, last: when, in the world's ticks. */
export function camps() {
  if (!all)
    try {
      all = JSON.parse(world.getDynamicProperty("ls:camps") ?? "[]");
    } catch (e) {
      all = [];
    }
  return all;
}
const save = () => world.setDynamicProperty("ls:camps", JSON.stringify(camps()));
const hostile = (c) => !c.yours && !c.beaten;
export const campAt = (at) => camps().find((c) => same(c.at, at));
/** Near a fire that was taken from them nothing wild comes by itself. */
export const safe = (at) => camps().some((c) => c.yours && flatFar(c.at, at) < SAFE);

const soft = (b) => b.isAir || W.isPlant(b.typeId) || W.isSnow(b.typeId) || b.typeId === W.PILE;
/** The first free place above the ground, under snow and plants. */
function ground(x, z) {
  let b = W.dim.getTopmostBlock({ x, z });
  for (let i = 0; b && i < 24 && (soft(b) || /leaves/.test(b.typeId)); i++) b = b.below();
  return b && GROUND.test(b.typeId) ? b.y + 1 : undefined;
}

/** All of the round piece of land a camp takes. */
function* round() {
  for (let dx = -RADIUS; dx <= RADIUS; dx++) for (let dz = -RADIUS; dz <= RADIUS; dz++) if (dx * dx + dz * dz <= 50) yield [dx, dz];
}

function flat(at) {
  for (const [dx, dz] of round()) {
    const y = ground(at.x + dx, at.z + dz);
    if (y === undefined || Math.abs(y - at.y) > 2) return false;
  }
  return !W.lights(at.x - 8, at.y - 3, at.z - 8, at.x + 8, at.y + 5, at.z + 8);
}

/** Looks for a flat, wild place around this one and makes camp there. */
export function settle(p, close, wide, tries) {
  for (let i = 0; i < tries; i++) {
    const turn = Math.random() * Math.PI * 2, out = close + Math.random() * (wide - close), x = Math.floor(p.location.x + Math.cos(turn) * out), z = Math.floor(p.location.z + Math.sin(turn) * out);
    try {
      const y = ground(x, z);
      if (y !== undefined && flat({ x, y, z }) && !near({ x, y, z }, close * 0.8).length) return build({ x, y, z });
    } catch (e) {
      /* asleep */
    }
  }
  return undefined;
}

/** Levels the ground and puts up the fire, three shelters and the stakes around them, and brings those who live there. */
export function build(at) {
  const put = (dx, dy, dz, id, states) => W.put(at.x + dx, at.y + dy, at.z + dz, W.perm(id, states));
  const under = W.dim.getBlock({ ...at, y: at.y - 1 })?.typeId, top = GROUND.test(under ?? "") && !/snow|frozen|dry/.test(under) ? under : W.GRASS;
  for (const [dx, dz] of round()) {
    for (let y = 5; y >= 0; y--) if (!W.dim.getBlock({ x: at.x + dx, y: at.y + y, z: at.z + dz })?.isAir) put(dx, y, dz, W.AIR);
    for (let y = -1; y >= -3; y--) {
      const b = W.dim.getBlock({ x: at.x + dx, y: at.y + y, z: at.z + dz });
      if (b && (soft(b) || b.isLiquid)) put(dx, y, dz, y === -1 ? top : "minecraft:dirt");
    }
  }
  put(0, 0, 0, FIRE, { "ls:fire": 1 });
  shelter(put, 0, -5, 0, 1);
  shelter(put, -5, 1, 1, 0);
  shelter(put, 5, 1, -1, 0);
  put(0, 0, -5, "minecraft:chest", { "minecraft:cardinal_direction": "south" });
  W.dim.runCommand(`loot insert ${at.x} ${at.y} ${at.z - 5} loot "chests/ls_feral_camp"`);
  for (const s of [-1, 1]) {
    for (const [x, z] of [[5, -4], [4, -5], [3, -6], [5, 4], [4, 5], [3, 6]]) put(x * s, 0, z, STAKES);
    put(2 * s, 0, 1, "minecraft:stripped_spruce_log", { pillar_axis: "z" });
    put(2 * s, 0, 6, "ls:palisade");
    put(2 * s, 1, 6, "ls:palisade");
    put(2 * s, 2, 6, "minecraft:skeleton_skull", { facing_direction: 1 });
  }
  // Somebody they have caught, tied to a post.
  put(4, 0, -3, "ls:palisade");
  put(4, 1, -3, "ls:palisade");
  Camp.captive(W.dim, { x: at.x + 3, y: at.y, z: at.z - 3 });
  W.forgetNear(at.x, at.z, 8);
  const c = { at: { ...at }, yours: false, beaten: false, raids: 0, last: world.getAbsoluteTime() };
  camps().push(c);
  save();
  const more = winterAt(at) ? 1 : 0, now = ageAt(at);
  for (const [id, n] of [[who(now, "leader"), 1], [who(now, "fighter"), 3 + more + Math.floor(now / 3)], [who(now, "shooter"), 2 + more + Math.floor(now / 4)]])
    for (let i = 0; i < n; i++) W.dim.spawnEntity(id, { x: at.x + 0.5 + W.rnd(5) - 2, y: at.y, z: at.z + 2.5 + W.rnd(2) }).setDynamicProperty("ls:camp", at);
  return c;
}

/** A roof of branches down to the ground around this place, open towards (ox, oz). */
function shelter(put, x, z, ox, oz) {
  const twigs = "minecraft:spruce_leaves", bough = "minecraft:spruce_wood", stay = { persistent_bit: true }, axis = ox ? "x" : "z";
  for (let d = -1; d <= 1; d++) {
    const a = x + ox * d, c = z + oz * d;
    for (const s of [-1, 1]) {
      put(a + oz * 2 * s, 0, c + ox * 2 * s, twigs, stay);
      put(a + oz * s, 1, c + ox * s, d ? twigs : bough, d ? stay : undefined);
    }
    put(a, 2, c, "minecraft:spruce_log", { pillar_axis: axis });
    if (d < 0) for (const s of [-1, 0, 1]) put(a + oz * s, 0, c + ox * s, twigs, stay);
    else for (const s of [-1, 1]) put(a + oz * s, 0, c + ox * s, "minecraft:moss_carpet");
  }
  put(x - ox, 1, z - oz, twigs, stay);
}

/** Without its alpha the camp is lost, and its fire goes out. */
export function died(e) {
  if (roleOf(e?.typeId) !== "leader") return;
  const at = e.getDynamicProperty("ls:camp"), c = at && campAt(at);
  if (!c || !hostile(c)) return;
  c.beaten = true;
  save();
  if (W.typeAt(at.x, at.y, at.z) === FIRE) W.put(at.x, at.y, at.z, W.perm(FIRE, { "ls:fire": 0 }));
  W.dim.playSound("random.fizz", at, { volume: 2, pitch: 0.7 });
  tell(at, "alpha");
}

/** Somebody is at a bonfire with something in the hand. */
export function touchFire(p, block, item) {
  const fire = block.permutation.getState("ls:fire"), bar = (key) => p.onScreenDisplay.setActionBar(WORDS[key]);
  if (fire === 2) return;
  if (fire === 1) return bar("held");
  if (!LIGHTS.has(item?.typeId)) return bar("light");
  const at = { x: block.x, y: block.y, z: block.z };
  block.setPermutation(block.permutation.withState("ls:fire", 2));
  if (p.getGameMode() !== "Creative") wear(p, item);
  all = [...camps().filter((c) => !same(c.at, at)), { at, yours: true, beaten: false, raids: 0, last: 0 }];
  save();
  W.dim.playSound("mob.ghast.fireball", at, { volume: 0.8, pitch: 0.8 });
  W.dim.playSound("raid.horn", at, { volume: 8 });
  tell(at, "yours");
}

function wear(p, item) {
  const box = p.getComponent("minecraft:inventory").container, slot = p.selectedSlotIndex, life = item.getComponent("minecraft:durability");
  if (life && life.damage + 1 < life.maxDurability) {
    life.damage++;
    return box.setItem(slot, item);
  }
  if (item.amount > 1) {
    item.amount--;
    return box.setItem(slot, item);
  }
  box.setItem(slot, undefined);
}

export function broken(block, was) {
  if (was.type.id !== FIRE) return;
  const at = { x: block.x, y: block.y, z: block.z };
  if (!campAt(at)) return;
  all = camps().filter((c) => !same(c.at, at));
  save();
}

// ---------------------------------------------------------------- raids

const raids = new Map();

/** The game also names a place for those who never slept, so there has to be a bed (it may have put them next to it). */
function slept(at) {
  const area = new BlockVolume({ x: at.x - 2, y: at.y - 1, z: at.z - 2 }, { x: at.x + 2, y: at.y + 1, z: at.z + 2 });
  try {
    return W.dim.containsBlock(area, { includeTypes: ["minecraft:bed"] }, true);
  } catch (e) {
    return false;
  }
}

/** At home is where a fire burns or a bed stands that somebody wakes up in. */
export function atHome(p) {
  const bed = p.getSpawnPoint(), { x, y, z } = cell(p.location);
  if (bed && bed.dimension.id === "minecraft:overworld" && Math.hypot(bed.x - x, bed.y - y, bed.z - z) < 32 && slept(bed)) return true;
  return W.hearth(x - 16, y - 3, z - 16, x + 16, y + 3, z + 16);
}

/** Bigger every time, and more of them when they are hungry. */
export const strength = (before, winter) => 2 + Math.min(3, before) + (winter ? 2 : 0);

/** The nearest camp that would raid this place, and is ready to. In winter a day is enough for them to rest. */
export function ready(home) {
  const rest = winterAt(home) ? 1 : 3, time = world.getAbsoluteTime();
  return camps().filter((c) => hostile(c) && flatFar(c.at, home) < REACH && time - c.last >= rest * DAY).sort((a, b) => flatFar(a.at, home) - flatFar(b.at, home))[0];
}

/** The screams begin. */
export function raid(p, c) {
  c.raids++;
  c.last = world.getAbsoluteTime();
  save();
  raids.set(p.id, { home: cell(p.location), camp: c.at, screams: SCREAMS, out: [] });
  tell(p.location, HEARD[age(p)]);
}

export function arrive(home, n, now = ageAt(home)) {
  const came = [], turn = Math.random() * Math.PI * 2;
  for (let i = 0; i < n * 12 && came.length < n; i++) {
    // After a while from any side.
    const a = turn + (Math.random() - 0.5) * (i < n * 6 ? 0.7 : 6.3), out = 26 + Math.random() * 12, x = Math.floor(home.x + Math.cos(a) * out), z = Math.floor(home.z + Math.sin(a) * out);
    try {
      let b = W.dim.getTopmostBlock({ x, z });
      for (let k = 0; b && k < 4 && soft(b); k++) b = b.below();
      if (!b || b.isLiquid || Math.abs(b.y + 1 - home.y) > 20) continue;
      const e = W.dim.spawnEntity(who(now, came.length % 3 === 2 || (now === 2 && came.length % 3 === 0) ? "shooter" : "fighter"), { x: x + 0.5, y: b.y + 1, z: z + 0.5 });
      e.addTag("ls_raider");
      e.triggerEvent("ls:raid");
      came.push(e);
      if (e.typeId === "ls:horse_archer") Foes.mount(e, home);
    } catch (e) {
      /* asleep */
    }
  }
  return came;
}

/** What is heard before they come, age by age. */
const NOISE = ["mob.fox.screech", "raid.horn", "mob.horse.gallop", "ls.gun.pistol", "ls.gun.smg", "ls.gun.rifle", "mob.irongolem.walk"];

function go() {
  for (const [id, r] of raids) {
    if (r.screams > 0) {
      if (r.screams % 45 === 0) {
        const from = { x: r.home.x + Math.sign(r.camp.x - r.home.x) * 12, y: r.home.y, z: r.home.z + Math.sign(r.camp.z - r.home.z) * 12 };
        W.dim.playSound(NOISE[age(players().find((q) => q.id === id))], from, { volume: 4, pitch: 0.55 + Math.random() * 0.3 });
      }
      if (--r.screams > 0) continue;
      const c = campAt(r.camp), p = players().find((q) => q.id === id);
      if (!c || !hostile(c) || !p || calm()) {
        raids.delete(id);
        continue;
      }
      const home = cell(p.location);
      r.age = age(p);
      r.out = arrive(home, strength(c.raids - 1, winterAt(home)) + Math.floor(r.age / 2), r.age);
      tell(home, r.out.length ? "raid" : "over", r.age);
      if (!r.out.length) raids.delete(id);
    } else if (system.currentTick % 20 === 0 && !r.out.some((e) => e.isValid && (e.getComponent("minecraft:health")?.currentValue ?? 0) > 0)) {
      tell(r.home, "over", r.age);
      raids.delete(id);
    }
  }
}

function look() {
  if (!config.feralPeople || calm() || !world.gameRules.doMobSpawning) return;
  const time = world.getAbsoluteTime();
  if (time < DAY) return;
  for (const p of players()) {
    if (/Spectator|Creative/.test(p.getGameMode())) continue;
    const at = cell(p.location);
    if (Math.random() < SETTLES && !camps().some((c) => !c.yours && flatFar(c.at, at) < APART) && !Warmth.underRoof(p)) {
      const c = settle(p, 40, 76, 8);
      if (c) {
        const dx = c.at.x - at.x, dz = c.at.z - at.z;
        tell(at, "found." + (Math.abs(dz) > Math.abs(dx) ? (dz < 0 ? 0 : 2) : dx > 0 ? 1 : 3), age(p));
      }
      continue;
    }
    // From the Bronze Age on some of them are also about at night by themselves.
    const now = age(p);
    if (now && dark() && Math.random() < ROAMS && !raids.has(p.id) && !safe(at) && !Warmth.underRoof(p) && W.dim.getEntities({ location: at, maxDistance: 64, families: ["ls_feral"] }).length < 2 + Math.floor(now / 2)) arrive(at, 2 + Math.floor(now / 3), now);
    if (!dark() || time < 2 * DAY || raids.has(p.id) || Math.random() >= RAIDS || safe(at)) continue;
    const c = ready(at);
    if (c && atHome(p)) raid(p, c);
  }
}

const dark = () => {
  const t = world.getTimeOfDay();
  return t > 13000 && t < 23000;
};

/** With the first light the raiders that are left slip away. Those of a camp that lost their way go back to it. */
function folk() {
  for (const e of W.dim.getEntities({ families: ["ls_feral"] })) {
    if (e.nameTag) continue;
    const raider = e.hasTag("ls_raider"), camp = e.getDynamicProperty("ls:camp");
    if (!raider && !camp) continue;
    if (!config.feralPeople || calm() || (raider && !dark() && !near(e.location, 24).length)) Foes.leave(e);
    else if (camp) replaced(e, camp);
  }
}

// ---------------------------------------------------------------- traps

/** Who stands on stakes right now. */
const pricked = new Map();
const sly = (e) => Traps.sly(e);

/** Who sneaks gets across, and those of a camp know where theirs are. */
export function stepped(e, block) {
  if (!e?.isValid || !e.getComponent("minecraft:health") || e.matches({ families: ["inanimate"] }) || sly(e)) return;
  if (PRICKS[block.typeId]) {
    if (!pricked.has(e.id)) pricked.set(e.id, { e, next: 0 });
  } else if (block.typeId === SNARE && block.permutation.getState("ls:set") && !Taming.isTangled(e)) {
    block.setPermutation(block.permutation.withState("ls:set", false));
    Taming.tangle(e);
    block.dimension.playSound("leashknot.place", block.center(), { volume: 1, pitch: 0.7 });
  }
}

/** The game tells of steps only on blocks that are higher than these, so whoever is near people is looked at. */
function feel() {
  const seen = new Set();
  for (const p of players())
    for (const e of [p, ...p.dimension.getEntities({ location: p.location, maxDistance: 40, families: ["mob"] })]) {
      if (seen.has(e.id)) continue;
      seen.add(e.id);
      try {
        const b = e.isValid && e.dimension.getBlock(e.location);
        if (b && (PRICKS[b.typeId] || b.typeId === SNARE)) stepped(e, b);
        else if (b && Traps.isTrap(b.typeId)) Traps.stepped(e, b);
      } catch (err) {
        /* asleep */
      }
    }
}

function prick() {
  const t = system.currentTick;
  for (const [id, m] of pricked) {
    const e = m.e;
    let on;
    try {
      on = e.isValid && !sly(e) && PRICKS[e.dimension.getBlock(e.location)?.typeId];
    } catch (err) {
      on = false;
    }
    if (!on) {
      if (t >= m.next) pricked.delete(id);
      continue;
    }
    e.addEffect("slowness", 15, { amplifier: on[1], showParticles: false });
    if (t < m.next) continue;
    m.next = t + 10;
    e.applyDamage(on[0], { cause: "contact" });
  }
}

export function register(registry) {
  registry.registerCustomComponent("ls:trap", {
    onPlayerInteract({ player, block }) {
      if (block.typeId !== SNARE || block.permutation.getState("ls:set")) return;
      block.setPermutation(block.permutation.withState("ls:set", true));
      player?.dimension.playSound("leashknot.break", block.center(), { volume: 1, pitch: 1.2 });
    },
  });
  registry.registerCustomComponent("ls:bonfire", {
    onPlayerInteract({ player, block }) {
      if (player) touchFire(player, block, player.getComponent("minecraft:inventory").container.getItem(player.selectedSlotIndex));
    },
  });
}

function smoke() {
  for (const c of camps()) {
    if (c.beaten || !near(c.at, 96).length) continue;
    W.puff("minecraft:campfire_tall_smoke_particle", c.at.x + 0.3 + Math.random() * 0.4, c.at.y + 1, c.at.z + 0.3 + Math.random() * 0.4);
  }
}

export function tick() {
  const t = system.currentTick;
  go();
  if (t % 4 === 1) feel();
  if (t % 5 === 0) prick();
  if (t % 8 === 0) smoke();
  if (t % 20 === 5) folk();
  Foes.tick();
  if (t % EVERY === 50) look();
}
