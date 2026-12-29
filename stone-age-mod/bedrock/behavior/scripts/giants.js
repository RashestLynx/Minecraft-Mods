import { world, system, Difficulty, MolangVariableMap } from "@minecraft/server";
import { config } from "./config.js";
import { now, wrap } from "./clock.js";
import * as W from "./world.js";
import { players } from "./engine.js";
import * as Beasts from "./beasts.js";
import * as Taming from "./taming.js";
import * as Warmth from "./warmth.js";
import { preyOf } from "./prey.js";
import { GIANTS, WORDS } from "./giantwords.js";

/**
 * The giants of the seasons: when they come, their big blow, who has fallen, and the powers of their trophies.
 * What else they do is in entities/wild. Between its bites one winds up for a big blow, which can be seen coming.
 */
const KINDS = Object.keys(GIANTS), [STORM, EMBER, BEAR, FROST] = KINDS;
/** Ticks between two looks, the chance of one coming at each, and how old a world has to be for that. */
const EVERY = 200, CHANCE = 0.012, YOUNG = 72000;
/** By itself it comes only when its season has been going for a while. */
const DEEP = 0.3;
const NEAR = 26, FAR = 44, HEARD = 100;
/** This far from everybody it goes away, and may come again. The game itself would take it away much sooner. */
const LOST = 96;
/** Ticks from the first sign to the blow, and between two of them. */
const WARNING = 26, REST = 150;
const REACH = { [STORM]: 3, [EMBER]: 3.5, [BEAR]: 6, [FROST]: 7 };
const SIGN = { [STORM]: "minecraft:electric_spark_particle", [EMBER]: "minecraft:basic_flame_particle", [BEAR]: "minecraft:campfire_smoke_particle", [FROST]: "minecraft:snowflake_particle" };
const VOICE = { [STORM]: "ls.beast.howl", [EMBER]: "ls.beast.roar", [BEAR]: "mob.polarbear.warning", [FROST]: "ls.beast.trumpet" };

const say = (key, ...what) => what.reduce((s, w) => s.replace("%s", w), WORDS[key]);
const short = (id) => id.slice(3);
const minds = new Map();

// ---------------------------------------------------------------- when they come

export const kindNow = () => KINDS[Math.floor(wrap(now.clock.year))];
const into = () => wrap(now.clock.year) % 1;
const fell = () => {
  try {
    return JSON.parse(world.getDynamicProperty("ls:fell") ?? "{}");
  } catch (e) {
    return {};
  }
};
/** One fell since this season began. */
export const fallen = (id) => now.total - (fell()[id] ?? -100) <= into();
export const may = (id) => id === kindNow() && !fallen(id);
const season = (id) => WORDS["season." + GIANTS[id].season];
const about = () => W.dim.getEntities({ families: ["giant"], tags: ["ls_wild"] });

function come(p, tries) {
  const id = kindNow();
  for (let i = 0; i < tries; i += 8) {
    const at = Beasts.spot(p, NEAR, FAR, 5);
    if (!at) continue;
    const [e] = Beasts.bring(id, at, 1);
    if (!e) return false;
    W.dim.playSound(VOICE[id], e.location, { volume: 5, pitch: 0.6 });
    return true;
  }
  return false;
}

/** Somebody blows the horn: what comes of it. */
export function call(p) {
  const id = kindNow();
  if (!config.seasonBosses) return say("off");
  if (world.getDifficulty() === Difficulty.Peaceful) return say("peaceful");
  if (p.dimension.id !== "minecraft:overworld" || Warmth.underRoof(p)) return say("surface");
  if (fallen(id)) return say("gone", GIANTS[id].name, season(id));
  if (about().length) return say("here");
  return say(come(p, 240) ? "comes." + short(id) : "nowhere");
}

export function used(p, item) {
  if (item?.typeId !== "ls:hunting_horn" || (p.getItemCooldown("ls_horn") ?? 0) > 0) return;
  p.startItemCooldown("ls_horn", 200);
  p.dimension.playSound("horn.call.0", p.location, { volume: 8, pitch: 0.8 });
  p.sendMessage(call(p));
}

function look() {
  if (world.getAbsoluteTime() < YOUNG || !config.seasonBosses || world.getDifficulty() === Difficulty.Peaceful || into() < DEEP || !world.gameRules.doMobSpawning) return;
  const id = kindNow();
  if (fallen(id)) return;
  for (const p of players()) {
    if (/Spectator|Creative/.test(p.getGameMode()) || Math.random() >= CHANCE || Warmth.underRoof(p) || about().length || !come(p, 16)) continue;
    tell(p.location, say("comes." + short(id)));
    return;
  }
}

function tell(at, what) {
  for (const p of W.dim.getPlayers({ location: at, maxDistance: HEARD })) p.sendMessage(what);
}

export function died(e) {
  if (!GIANTS[e?.typeId]) return;
  minds.delete(e.id);
  if (!e.hasTag("ls_wild") || e.typeId !== kindNow()) return;
  world.setDynamicProperty("ls:fell", JSON.stringify({ ...fell(), [e.typeId]: now.total }));
  tell(e.location, say("slain", GIANTS[e.typeId].name, season(e.typeId)));
}

// ---------------------------------------------------------------- the fight

const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);

/** Sparks want to know where to fly. */
let up;
function sign(e, at, many, wide) {
  if (!up) (up = new MolangVariableMap()).setVector3("variable.direction", { x: 0.6, y: 1, z: 0.6 });
  for (let i = 0; i < many; i++)
    try {
      e.dimension.spawnParticle(SIGN[e.typeId], { x: at.x + (Math.random() - 0.5) * 2 * wide, y: at.y + Math.random() * 0.4, z: at.z + (Math.random() - 0.5) * 2 * wide }, up);
    } catch (err) {
      return;
    }
}

export function windUp(e, prey) {
  const m = mind(e);
  m.warning = WARNING;
  m.mark = { ...prey.location };
  e.triggerEvent("ls:rear");
  Beasts.pace(e, 0);
  e.dimension.playSound(VOICE[e.typeId], e.location, { volume: 3, pitch: 0.7 });
}

function mind(e) {
  let m = minds.get(e.id);
  if (!m) minds.set(e.id, (m = { rest: 80, warning: 0, leaping: 0, called: false }));
  return m;
}

function think(e, t) {
  // One that was winding up when the game closed gets its legs back.
  if (!minds.has(e.id) && e.getProperty("ls:rears")) {
    e.triggerEvent("ls:land");
    Beasts.pace(e);
  }
  const m = mind(e), id = e.typeId, at = e.location;
  if (t % 5 === 0) m.prey = preyOf(e, 32);
  const prey = m.prey?.isValid ? m.prey : undefined;
  m.seen = t;
  if (t % 20 === 0 && e.hasTag("ls_wild") && (!config.seasonBosses || world.getDifficulty() === Difficulty.Peaceful || (!prey && !may(id)) || !e.dimension.getPlayers({ location: at, maxDistance: LOST }).length)) return e.remove();
  if (t % 12 === 0) sign(e, { x: at.x, y: at.y + 1.5, z: at.z }, 3, 1);
  if (m.leaping > 0) {
    if (t % 2 === 0) sign(e, at, 3, 0.7);
    if (--m.leaping === 0 || (m.leaping < 34 && e.isOnGround)) {
      m.leaping = 0;
      strike(e, e.location);
    }
  } else if (m.warning > 0) warn(e, m, prey, t);
  else if (m.rest > 0) m.rest--;
  else if (prey && t % 5 === 0 && !Taming.isTangled(e) && far(prey.location, at) < (GIANTS[id].season < 2 ? 16 : REACH[id])) windUp(e, prey);
  if (id === STORM && !m.called && t % 10 === 0) {
    const life = e.getComponent("minecraft:health");
    if (!life || life.currentValue <= 0 || life.currentValue >= life.effectiveMax / 2) return;
    // Badly hurt, the wolf calls for others.
    m.called = true;
    e.dimension.playSound("ls.beast.howl", at, { volume: 4, pitch: 0.7 });
    Beasts.bring("ls:dire_wolf", { x: Math.floor(at.x), y: Math.floor(at.y), z: Math.floor(at.z) }, 2);
  }
}

function warn(e, m, prey, t) {
  const at = e.typeId === STORM ? m.mark : e.location, r = REACH[e.typeId];
  if (e.typeId !== EMBER && t % 2 === 0)
    for (let i = 0; i < 14; i++) {
      const turn = (Math.PI * 2 * i) / 14 + t * 0.1;
      sign(e, { x: at.x + Math.cos(turn) * r, y: at.y + 0.2, z: at.z + Math.sin(turn) * r }, 1, 0.05);
    }
  if (--m.warning > 0) return;
  e.triggerEvent("ls:land");
  Beasts.pace(e);
  m.rest = REST;
  if (e.typeId !== EMBER) return strike(e, at);
  const to = prey?.location ?? m.mark, dx = to.x - e.location.x, dz = to.z - e.location.z, flat = Math.hypot(dx, dz) || 1, push = Math.min(1.5, 0.3 + flat * 0.13);
  e.applyImpulse({ x: (dx / flat) * push, y: 0.55, z: (dz / flat) * push });
  m.leaping = 40;
}

/** The big blow itself, on everybody around this place. Those in the air when the ground shakes are lucky. */
export function strike(e, at) {
  const id = e.typeId, r = REACH[id], d = e.dimension;
  sign(e, { x: at.x, y: at.y + 0.3, z: at.z }, 40, r * 0.7);
  // Only the light and the sound: a real bolt would set the woods on fire.
  if (id === STORM) {
    for (let y = 0; y < 14; y += 0.35) sign(e, { x: at.x, y: at.y + y, z: at.z }, 1, 0.25);
    d.playSound("ambient.weather.lightning.impact", at, { volume: 3 });
    d.playSound("ambient.weather.thunder", at, { volume: 3 });
  } else d.playSound(id === FROST ? "random.glass" : "random.explode", at, { volume: 1.5, pitch: 0.6 });
  if (id === BEAR || id === FROST) W.puff("minecraft:large_explosion", at.x, at.y + 0.5, at.z);
  for (const who of d.getEntities({ location: at, maxDistance: r, excludeFamilies: ["giant", "inanimate"] })) {
    if (who.id === e.id || !who.getComponent("minecraft:health") || (who.matches({ families: ["beast"] }) && !Taming.isTame(who))) continue;
    if (GIANTS[id].season >= 2 && !who.isOnGround) continue;
    if (!who.applyDamage(id === BEAR ? 8 : 6, { cause: "entityAttack", damagingEntity: e }) || !who.isValid) continue;
    if (id === EMBER) who.setOnFire(4, true);
    if (id === BEAR) who.applyKnockback({ x: 0, z: 0 }, 0.75);
    if (id === FROST) {
      who.addEffect("slowness", 80, { amplifier: 2 });
      if (who.typeId === "minecraft:player") Warmth.chill(who, 0.3);
    }
  }
}

// ---------------------------------------------------------------- trophies

const POWER = { [STORM]: "speed", [EMBER]: "fire_resistance", [BEAR]: "strength" };
export const powerOf = (p) => p.getDynamicProperty("ls:power");

/** At a trophy: switches its power on, or off if it was on. Only one at a time. */
export function touch(p, id) {
  const was = powerOf(p), on = was !== id;
  if (POWER[was]) p.removeEffect(POWER[was]);
  p.setDynamicProperty("ls:power", on ? id : undefined);
  keep(p);
  p.onScreenDisplay.setActionBar(say("power." + (on ? short(id) : "off")));
  p.dimension.playSound("respawn_anchor.charge", p.location, { volume: 0.6, pitch: 1.3 });
}

function keep(p) {
  const what = POWER[powerOf(p)], has = what && p.getEffect(what);
  // More than ten seconds, or the game would make the screen or the picture blink.
  if (what && (!has || (has.amplifier === 0 && has.duration < 300))) p.addEffect(what, 600, { amplifier: 0, showParticles: false });
}

export function register(registry) {
  registry.registerCustomComponent("ls:trophy", {
    onPlayerInteract({ player, block }) {
      if (player) touch(player, block.typeId.replace(/_trophy$/, ""));
    },
  });
}

export function tick() {
  const t = system.currentTick;
  for (const e of W.dim.getEntities({ families: ["giant"] })) think(e, t);
  if (t % 20 === 7) for (const p of world.getAllPlayers()) keep(p);
  if (t % 200 === 0) for (const [id, m] of minds) if (t - (m.seen ?? t) > 200) minds.delete(id);
  if (t % EVERY === 100) look();
}
