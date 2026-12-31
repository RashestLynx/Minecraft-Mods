import { world, system, LocationInUnloadedChunkError } from "@minecraft/server";
import * as Frost from "./frost.js";
import { config, loadConfig, change, begin, START_YEAR } from "./config.js";
import { Clock, now, noise, clamp, wrap } from "./clock.js";
import * as W from "./world.js";
import { col, block, typeAt, perm, NONE, AIR, GRASS, DRY, FLOOD, PILE, SNOW, rnd, some } from "./world.js";
import * as Snow from "./snow.js";
import * as Leaves from "./leaves.js";
import * as Ice from "./ice.js";
import * as Glacier from "./glacier.js";
import * as Dunes from "./dunes.js";
import * as Water from "./water.js";
import * as Regrow from "./regrow.js";
import * as Fire from "./fire.js";
import * as Avalanche from "./avalanche.js";
import * as Gusts from "./gusts.js";
import * as Weather from "./weather.js";
import * as Far from "./far.js";
import * as Tornado from "./tornado.js";
import { daylight } from "./ambience.js";
import * as Gifts from "./gifts.js";
import * as Rods from "./rods.js";

/** Drives everything. Work is done one random column at a time, scaled so a season always gets the same amount of it. */
const VISITS_PER_SEASON = 650;
/** How long it takes to look everywhere near the players for leftover snow, one column after another. */
const TIDY_TICKS = 6000;
let tidying = 0, round = [], spot = 0;
/** Storms work at the same pace however long the year is: about five layers per stormy Minecraft day. */
const WEATHER_VISITS_PER_DAY = 93, WEATHER_LUMP = 3;
/** A gap in real time this long means nobody was playing. */
const AWAY_MS = 60000;
/** The category somebody asked for. Nothing leaves it to chance. */
let category;
/** fog: ticks left of a fog somebody asked for. quiet: a morning that stays clear, because somebody chose other weather. asked: somebody chose this weather, so the drought does not cut it short. tornado: ticks until this storm brings one, or -1. hail, sand: ticks until the hail or the sandstorm is over. More than Weather.HAIL or Weather.SAND: it is still to come. span: how long this spell of weather is in all, or 0: somebody chose it, so it is the same all through. peak: how hard it rains at its worst. */
const state = { year: START_YEAR, speed: 1, wind: 0, storm: 0, asked: false, wet: false, thunder: false, blizzard: false, severe: false, tornado: -1, total: 0, wall: 0, food: 0, fog: 0, quiet: -1, seed: 0, look: 0, since: 0, flurry: false, heatWave: false, hail: 0, sand: 0, span: 0, peak: 1 };
/** Raised when an update changes how the land looks. Land painted by an older version is painted again once, and not hours later when it next falls behind. */
const LOOK = 2;
let windTarget = 0, windLocked = false, expected = "Clear", tick = 0, carry = 0, snowCarry = 0;
/** What one visit has been costing lately, in milliseconds. */
let cost = 0.15;
/**
 * Milliseconds a tick for everything here: more while the game keeps up, a good deal less once it falls behind.
 * Single ticks come early or late all the time, by 15 ms and more, and the game makes up for it. Only time it does not make up counts.
 * One long hitch is not enough either. limit is what turned out to be too much last time: it is gone back to carefully, and forgotten bit by bit.
 */
const LEAST = 1.5, MOST = 32, JITTER = 20, BEHIND = 40;
let allowance = 8, debt = 0, limit = MOST;
function listen(gap) {
  debt = Math.max(0, debt + Math.min(gap, 85) - 50.2);
  limit = Math.min(MOST, limit + 0.03);
  if (debt >= BEHIND) {
    limit = allowance;
    allowance = Math.max(LEAST, allowance * 0.7);
    debt = 0;
  } else if (debt < JITTER) allowance = Math.min(MOST, allowance + (allowance < limit * 0.8 ? 0.15 : 0.02));
}
/** How well the device keeps up, from nearly 0 to 1. */
export const pace = () => allowance / MOST;

export function start() {
  loadConfig();
  W.initWorld();
  const saved = world.getDynamicProperty("clock");
  if (typeof saved === "string") Object.assign(state, JSON.parse(saved));
  state.seed ||= 1 + Math.floor(Math.random() * 1e6);
  Dunes.plant(state.seed);
  if (typeof saved !== "string") {
    state.wind = Dunes.heading();
    state.look = LOOK;
    // A world nobody has played in yet starts in the Stone Age. Said now, because next time it is not new any more.
    if (world.getDynamicProperty("config") === undefined && world.getAbsoluteTime?.() < 1200) begin();
  }
  if (state.look !== LOOK) {
    state.look = LOOK;
    // A moment later than anything painted so far.
    state.since = state.total += 1e-6;
  }
  windTarget = state.wind;
  const gone = Date.now() - state.wall;
  publish();
  sky();
  if (state.wall > 0) away(gone);
  state.wall = Date.now();
  Far.start();
  system.runInterval(step, 1);
}

/** Milliseconds a tick may use. Seasons that reach further get more, up to twice as much. */
const budget = () => config.msPerTick * clamp(config.radius / 6, 1, 2) * clamp(pace() * 2, 0.1, 1);

const perTick = () => (state.speed / (config.daysPerYear * 24000)) * 4;

/** Where it blows right now. On the whole it goes with the weather, and swings about that by itself, unless somebody chose it. */
const heading = () => (windLocked ? state.wind : state.wind + Weather.swing(system.currentTick));

function publish() {
  const a = (heading() * Math.PI) / 180;
  const hail = state.hail > 0 && state.hail <= Weather.HAIL && state.wet, rain = state.wet ? Math.max(strength(), hail ? 0.85 : 0) : 0, time = world.getAbsoluteTime(), alive = world.gameRules.doWeatherCycle;
  now.clock = new Clock(state.year, Math.cos(a), Math.sin(a), state.blizzard && raging(), state.severe, state.wet && state.flurry, 0, { hail, heatWave: state.heatWave, sandstorm: state.sand > 0 && state.sand <= Weather.SAND, dust: Weather.dust(state.sand, time), rain });
  now.clock.cover = state.wet ? 1 : state.asked || !alive ? 0 : Math.max(state.heatWave ? 0 : Weather.cloudy(now.clock, time, state.seed), Weather.gathering(state.span, state.storm, stormComing()));
  // No cold snap in the middle of a heat wave.
  now.clock.chill = alive ? Math.max(state.heatWave ? 0 : -99, Weather.chill(now.clock, mood(), time, state.seed)) : 0;
  now.storm = state.wet;
  now.fog = fogNow();
  now.clock.rime = rimeNow();
  now.total = state.total;
  now.food = Math.floor(state.food);
  now.fast = perTick() > 4 / (24000 * 8);
}

/** How hard this storm rains by now, and whether it is at its worst. */
const strength = () => Weather.strength(state.span, state.storm, state.peak), raging = () => Weather.raging(state.span, strength(), state.peak);
/** Will it rain when this dry spell is over? */
const stormComing = () => state.coming || !state.asked && !state.wet && state.storm > 0 && !Weather.parched(now.clock);
/** Counts up on the first day of spring. */
const yearNumber = () => Math.round((state.total - state.year) / 4 + 0.05);
/** What this winter or summer is like. */
const mood = () => Weather.mood(now.clock, yearNumber(), state.seed);
/** How much faster or slower snow piles up than on the average. */
const pouring = () => (state.wet && state.span > 0 ? 0.6 + 0.7 * strength() : 1);

/** Fog lies under a dry sky only. */
function fogNow() {
  if (state.wet) return 0;
  if (state.fog > 0) return Math.min(1, state.fog / 1200);
  const time = world.getAbsoluteTime(), thick = config.foggyMornings ? Weather.fogAt(time) : 0;
  if (!thick || Weather.morning(time) === state.quiet || !world.gameRules.doWeatherCycle) return 0;
  return Weather.foggy(now.clock, Weather.morning(time), state.seed) ? thick : 0;
}

/** Light frost needs a dry night. */
function rimeNow() {
  if (state.wet || !world.gameRules.doWeatherCycle) return 0;
  const time = world.getAbsoluteTime(), white = Weather.rimeAt(time);
  return white && Weather.frostyNight(now.clock, Weather.morning(time), state.seed) ? white : 0;
}

/** Whatever falls now falls as snow. */
const snowy = () => state.flurry || now.clock.freezing(66);

function save() {
  world.setDynamicProperty("clock", JSON.stringify(state));
}

export function stop() {
  save();
  W.saveAll();
  saveSeen(true);
}

// ---------------------------------------------------------------- controls used by the menu and the commands

/** Jumps ahead to the next time it is this time of year. */
export function setYear(y) {
  state.total += wrap(y - state.year);
  state.year = wrap(y);
  jumped();
}

/** Moves the calendar on by this many Minecraft days at once. Land catches up as it is seen. */
export function skip(days) {
  state.year = wrap(state.year + days * 24000 * perTick());
  state.total += days * 24000 * perTick();
  jumped();
}

/** No heat wave, no hail and no sandstorm, until the weather brings another. */
const SETTLED = { heatWave: false, hail: 0, sand: 0, span: 0, peak: 1, coming: false };

function jumped() {
  state.storm = 0;
  state.asked = false;
  Object.assign(state, { blizzard: false, severe: false, tornado: -1, flurry: false, ...SETTLED });
  publish();
  save();
}

function away(ms) {
  if (!config.timePassesWhileAway || ms <= AWAY_MS || state.speed <= 0) return;
  const days = ms / 50 / 24000;
  skip(days);
}

export const today = () => `${now.clock.date()}, ${now.clock.stage()}`;

export function configure(changes) {
  change(changes);
  if (!config.blizzards) state.blizzard = false;
  publish();
}

export const getSpeed = () => state.speed;
export function setSpeed(s) {
  state.speed = s;
  publish();
  save();
}

/** It goes where it likes again. */
export function freeWind() {
  windLocked = false;
  windTarget = state.wind;
  publish();
}

export function setWind(degrees) {
  state.wind = ((degrees % 360) + 360) % 360;
  windLocked = true;
  publish();
}

export function setStorm(wet, blizzard, thunder = false) {
  Object.assign(state, { wet, blizzard: wet && blizzard && config.blizzards, thunder, severe: false, flurry: false, tornado: -1, ...SETTLED, storm: 12000, asked: true, fog: 0, quiet: Weather.morning(world.getAbsoluteTime()) });
  sky();
  publish();
}

/** Ticks the clouds gather before a storm somebody asked for, and ticks it lasts. */
const BREWS = 600, LASTS = 6000;
/** A storm the way they come by themselves: clouds, a drizzle, the worst of it, and a drizzle again. True if the sky was dry. */
export function callStorm() {
  const dry = !state.wet && world.gameRules.doWeatherCycle;
  setStorm(!dry, false);
  if (!dry) return false;
  Object.assign(state, { asked: false, coming: true, span: BREWS * 2, storm: BREWS });
  publish();
  return true;
}

/** Snow. When it does not freeze that is a shower, which only early spring and late fall have. False when it is too warm. */
export function setSnow() {
  const cold = now.clock.freezing(66);
  if (!cold && !Weather.showery(now.clock)) return false;
  setStorm(true, false);
  state.flurry = !cold;
  sky();
  publish();
  return true;
}

/** A thunderstorm with hail from the start. False in winter. */
export function setHail() {
  if (now.clock.freezing(66)) return false;
  setStorm(true, false, true);
  state.hail = Weather.HAIL;
  publish();
  return true;
}

/** Clear and hot for the next ten minutes. False when it is not July or August. */
export function setHeatWave() {
  if (!Weather.hotMonths(now.clock)) return false;
  setStorm(false, false);
  state.heatWave = true;
  publish();
  return true;
}

/** The deserts have their own weather, so the rest of the sky stays as it is. */
export function setSandstorm() {
  state.sand = Weather.SAND;
  publish();
}

/** What comes and goes on its own within a spell of weather. */
function extremes() {
  if (state.hail > 0) state.hail = state.wet && config.hail && !now.clock.freezing(66) ? state.hail - 1 : 0;
  if (state.sand > 0) state.sand = config.sandstorms ? state.sand - 1 : 0;
  if (state.heatWave && (!config.summerHeat || state.wet || !Weather.hotMonths(now.clock))) state.heatWave = false;
}

/** Fog for the next ten minutes, whatever the time of day. */
export function setFog() {
  setStorm(false, false);
  state.fog = 12000;
  publish();
}

/** A severe thunderstorm. False in winter, when it is too cold for one. */
export function setSevere(withTornado, asCategory) {
  if (now.clock.freezing(66)) return false;
  setStorm(true, false, true);
  state.severe = true;
  state.tornado = withTornado ? 100 : brew();
  category = asCategory;
  publish();
  return true;
}

/** Rolls whether this storm brings a tornado, and when. */
const brew = () => (config.tornadoes && Tornado.strikes() ? Math.floor(state.storm / 6 + (Math.random() * state.storm) / 3) : -1);

function severeStorm() {
  if (state.severe && (!state.wet || now.clock.freezing(66))) Object.assign(state, { severe: false, tornado: -1 });
  const here = players();
  if (state.severe) {
    flashes(here);
    // With nobody about, or everybody too spread out, it waits.
    if (state.tornado > 0) state.tornado--;
    else if (state.tornado === 0 && tick % 20 === 0 && Tornado.form(here, category)) state.tornado = -1;
  }
  if (Tornado.current()) Tornado.tick(here, state.severe, daylight());
}

/** Lightning in the distance, only ever on bare ground with nobody near: never on a house. */
function flashes(here) {
  for (const p of here) {
    if (rnd(130)) continue;
    const a = Math.random() * Math.PI * 2, r = 42 + Math.random() * 16, x = Math.floor(p.location.x + Math.cos(a) * r), z = Math.floor(p.location.z + Math.sin(a) * r), c = col(x, z);
    if (c.g === NONE || c.g !== c.bare || !/grass_block|dirt|sand|gravel|stone|water/.test(c.low) || W.trunkIn(x - 3, c.g, z - 3, x + 3, c.g + 3, z + 3)) continue;
    // It rains, so there is nothing to protect from it.
    if (!W.dim.getEntities({ location: { x, y: c.g, z }, maxDistance: 8 }).length) strike(x, z, true);
  }
}

// ---------------------------------------------------------------- weather

/** From this strength on it is the game's own rain. It has only one kind, so a drizzle is ours. */
const POURS = 0.38;
/** A tornado hangs from a real storm. */
const wanted = () => (!state.wet || snowy() || (now.clock.rain < POURS && !Tornado.current()) ? "Clear" : state.thunder && raging() ? "Thunder" : "Rain");
/** The game's own rain is falling. */
export const pours = () => expected !== "Clear";

/** Bedrock can only rain where it is warm, so in winter its own weather is kept clear and the snow is all ours. */
function sky() {
  const want = wanted();
  expected = want;
  try {
    W.dim.setWeather(want, clamp(state.storm + 400, 400, 900000));
  } catch (e) {
    console.warn(`Stone Age Mod: could not set the weather: ${e}`);
  }
}

/** The sky changed by itself, somebody slept through a storm, or used /weather: go along with it. */
export function weatherChanged(to) {
  if (to === expected) return;
  const wet = to !== "Clear";
  if (!wet && snowy() && state.wet && expected === "Clear") return;
  setStorm(wet, wet && now.clock.freezing(66) && rnd(5) < 2, to === "Thunder");
  state.storm = 6000 + rnd(12000);
}

function weather() {
  const clock = now.clock, freezing = clock.freezing(66);
  if (state.blizzard && !freezing) state.blizzard = false;
  // It gets going or lets up, or the storm outlasted its season.
  if (state.wet && tick % 20 === 0 && expected !== wanted()) sky();
  if (!world.gameRules.doWeatherCycle) return;
  const fresh = state.storm <= 0;
  if (state.wet && !state.asked && state.storm > 200 && Weather.parched(clock)) state.storm = 200;
  if (--state.storm > 0) {
    // The wind turns before the storm comes.
    if (!windLocked && state.storm === Weather.build(state.span) && stormComing()) windTarget = state.wind + (Math.random() - 0.5) * 150;
    return;
  }
  if (state.coming) {
    Object.assign(state, { ...SETTLED, wet: true, asked: true, span: LASTS, storm: LASTS });
    publish();
    return sky();
  }
  const spell = Weather.next(clock, state.wet, fresh, config.blizzards, state.speed > 1 ? undefined : world.getAbsoluteTime(), mood());
  const severe = spell.thunder && config.severeStorms && Weather.severe();
  Object.assign(state, { asked: false, severe, wet: spell.wet, thunder: spell.thunder, blizzard: spell.blizzard, flurry: spell.flurry, storm: Math.max(200, Math.round(spell.length / Math.max(1, state.speed))) });
  Object.assign(state, { span: state.storm, peak: Weather.peak(spell) });
  state.tornado = severe ? brew() : -1;
  state.heatWave = config.summerHeat && Weather.heatWave(clock, spell, mood());
  // By how long it really lasts, for that is shorter when time runs fast.
  const real = { ...spell, length: state.storm };
  state.hail = config.hail ? Weather.hail(clock, real) : 0;
  if (state.sand <= 0 && config.sandstorms) state.sand = Weather.sandstorm(real);
  category = undefined;
  // The wind comes round with the weather. Before a storm it has done so already.
  if (!windLocked && (fresh || !spell.wet)) windTarget = state.wind + (Math.random() - 0.5) * 120;
  publish();
  sky();
}

function droughtLightning() {
  if (!config.wildfires || config.droughtLightningPerSummer <= 0 || now.storm || now.clock.drought() <= 0.25) return;
  // The dry spell lasts roughly 0.4 of a season.
  const chance = (config.droughtLightningPerSummer * perTick() * now.clock.drought() * (state.heatWave ? 2 : 1)) / 0.5;
  for (const p of players()) {
    if (Math.random() >= chance) continue;
    const a = Math.random() * Math.PI * 2, r = 30 + Math.random() * 28;
    strike(Math.floor(p.location.x + Math.cos(a) * r), Math.floor(p.location.z + Math.sin(a) * r));
  }
}

/** A rod nearby draws it, unless it is harmless. */
export function strike(x, z, harmless) {
  if (!harmless) ({ x, z } = Rods.near(x, z) ?? { x, z });
  const g = col(x, z).g;
  if (g !== NONE) W.dim.spawnEntity("minecraft:lightning_bolt", { x: x + 0.5, y: g, z: z + 0.5 });
}

// ---------------------------------------------------------------- the land around the players

export const players = () => world.getAllPlayers().filter((p) => p.isValid && p.dimension.id === "minecraft:overworld");
/** Extra places to keep going, for tests. */
export const watch = [];

/** Chunks that have seasons right now, and the total at which each was last up to date. */
let near = [], behind = [];
const seen = new Map(), unsaved = new Set();
const LATE = 0.05;
/** The ids of those chunks. */
export const awake = new Set();

function lastSeen(id) {
  if (!seen.has(id)) seen.set(id, world.getDynamicProperty("s" + id));
  return seen.get(id);
}

function saveSeen(all) {
  let n = 0;
  for (const id of unsaved) {
    unsaved.delete(id);
    world.setDynamicProperty("s" + id, seen.get(id));
    if (!all && ++n >= 20) return;
  }
}

/** Was this chunk last painted before an update that changed how the land looks? */
function outdated(id) {
  const last = lastSeen(id);
  return last !== undefined && last < state.since;
}

/** Never visited: act as if the last seasons had happened to it, so land first seen in winter is snowy. */
function firstTime() {
  const y = state.year;
  // A new world starts in a green spring: there was no winter before it began.
  return Math.max(0, state.total - (y >= 2 ? y - 2 : y < 1.2 ? y + 2 : y - 1.2));
}

function survey() {
  const at = [...players().map((p) => p.location), ...watch], found = new Map(), r = config.radius;
  for (const { x, z } of at) {
    const cx = Math.floor(x) >> 4, cz = Math.floor(z) >> 4;
    for (let dx = -r; dx <= r; dx++) for (let dz = -r; dz <= r; dz++) {
      const id = `${cx + dx},${cz + dz}`, d = Math.hypot(dx, dz);
      if (d <= r + 0.5 && !(found.get(id)?.d <= d)) found.set(id, { id, x: (cx + dx) << 4, z: (cz + dz) << 4, d });
    }
  }
  near = [];
  const late = new Map(behind.map((c) => [c.id, c]));
  behind = [];
  for (const c of found.values()) {
    // A chunk can be loaded before it can be read, so look at a column in it too.
    if (!W.dim.isChunkLoaded({ x: c.x, y: 64, z: c.z }) || W.col(c.x + 8, c.z + 8).g === W.NONE) continue;
    const old = late.get(c.id);
    if (old) {
      old.d = c.d;
      behind.push(old);
      continue;
    }
    const last = lastSeen(c.id) ?? firstTime();
    if (state.total - last > LATE || outdated(c.id)) {
      c.at = last;
      c.column = 0;
      c.storm = true;
      behind.push(c);
      continue;
    }
    if (!seen.get(c.id) || state.total - last > LATE / 5) upToDate(c.id);
    near.push(c);
  }
  behind.sort((a, b) => a.d - b.d);
  awake.clear();
  for (const c of near) awake.add(c.id);
  for (const c of behind) awake.add(c.id);
  Dunes.awake(near);
}

/** Has this chunk missed more than this much, in seasons? */
export const stale = (id, by) => state.total - (lastSeen(id) ?? firstTime()) > by || outdated(id);

export function upToDate(id) {
  seen.set(id, state.total);
  unsaved.add(id);
}

export const waiting = () => behind.length;
/** How many chunks have seasons at the moment. */
export const keeping = () => near.length + behind.length;

/** Land that nobody was near catches up, nearest first. If it missed a lot it is painted to look right straight away. */
function catchUp(until) {
  while (behind.length && Date.now() < until) {
    const c = behind[0], missed = state.total - c.at;
    c.quick ??= missed > 0.25 || outdated(c.id);
    if (c.quick) {
      if (!Far.paint(c, until)) return;
    } else {
      const boost = VISITS_PER_SEASON * missed;
      now.replay = true;
      try {
        for (let i = 0; i < 16; i++, c.column++) loaded(visit, now.clock, c.x + ((c.column * 7) & 15), c.z + (((c.column >> 4) * 5) & 15), boost, boost / 3, true);
      } finally {
        now.replay = false;
      }
      if (c.column < 256) continue;
    }
    behind.shift();
    upToDate(c.id);
    near.push(c);
  }
}

function step() {
  try {
    advance();
  } catch (e) {
    console.warn(`Stone Age Mod: ${e} ${e.stack}`);
  }
}

function advance() {
  const began = Date.now(), gap = began - state.wall;
  tick++;
  state.wall = began;
  listen(gap);
  if (gap > AWAY_MS) away(gap);
  state.year = wrap(state.year + perTick());
  state.total += perTick();
  state.food += state.speed;
  if (!windLocked) {
    state.wind += clamp(windTarget - state.wind, -0.02, 0.02);
    if (state.wind < 0 || state.wind >= 360) {
      const whole = state.wind < 0 ? 360 : -360;
      state.wind += whole;
      windTarget += whole;
    }
  }
  weather();
  extremes();
  if (state.fog > 0) state.fog--;
  severeStorm();
  publish();
  if (tick % 20 === 1) {
    const t = world.getTimeOfDay();
    now.day = t < 12500 || t > 23500;
    survey();
  }
  if (tick % 20 === 3) Far.plan();
  // All of it at the same moment: Minecraft writes everything again whenever any of it changes.
  if (tick % W.SAVE_EVERY === 0) save();
  if (tick % 5 === 0) W.saveSome(tick);
  if (tick % W.SAVE_EVERY < 200) saveSeen(false);
  const until = began + budget();
  Avalanche.tickAll(began + Math.max(budget(), 20));
  if (Water.running()) Water.flow(until);
  if (Leaves.leafWork()) Leaves.swapSome(250);
  if (state.speed <= 0) return;
  // Two thirds of the time goes to catching up while there is any to do.
  if (behind.length) catchUp(began + Math.max(budget() * 1.6, 12 * clamp(pace() * 2, 0.1, 1)));
  droughtLightning();
  // However busy the rest was, the season itself always gets its turn.
  live(Math.max(until, Date.now() + budget() / 2) + 3 * clamp(pace() * 2, 0.1, 1));
  Dunes.tick(Date.now() + budget() / 4);
  // The distance comes last, and gets more once the land close by is done.
  const t = Date.now(), spare = Math.max(LEAST, began + (allowance * config.msPerTick) / 8 - t);
  Far.tick(t + (behind.length ? Math.min(spare, config.msPerTick / 2) : spare));
}

/** Looks for snow left behind between the trees and the ground, and in summer for any at all. However slowly the seasons go, every column near a player has its turn within a few minutes. */
export function tidy(clock, x, z) {
  const { g, bare } = col(x, z);
  if (g === NONE) return;
  const climate = W.climate(x, g, z), l = clock.local(g), warm = !clock.freezing(g) && !(climate & 2);
  if (!(climate & 3)) return;
  Snow.leftover(x, z, warm && l >= 0.5 ? 8 : 0);
  // By summer whatever the sun missed is gone as well.
  if (warm && l >= 1) for (const y of bare < g ? [g, bare] : [g]) Snow.setDepth(x, y, z, 0);
}

/** Land can unload between finding a column and working on it, when a player moves fast. Only that column is skipped then, not the rest of the tick. */
function loaded(work, ...column) {
  try {
    work(...column);
  } catch (e) {
    if (!(e instanceof LocationInUnloadedChunkError)) throw e;
  }
}

/** The ordinary course of the season, on random columns near the players. */
function live(until) {
  if (!near.length) return;
  const clock = now.clock;
  tidying += (near.length * 256) / TIDY_TICKS;
  for (; tidying >= 1; tidying--) {
    if (Date.now() > until) {
      tidying = 0;
      break;
    }
    // The same column of every chunk, then the next one.
    if (!round.length) {
      round = near.slice();
      spot = (spot + 1) & 255;
    }
    const c = round.pop();
    loaded(tidy, clock, c.x + (spot & 15), c.z + (spot >> 4));
  }
  carry += near.length * 256 * VISITS_PER_SEASON * perTick();
  if (clock.freezing(320) || clock.flurry) snowCarry += near.length * Math.max(256 * VISITS_PER_SEASON * perTick(), (256 * WEATHER_VISITS_PER_DAY * state.speed) / 24000) / WEATHER_LUMP;
  const room = Math.max(4, (until - Date.now()) / cost);
  const most = Math.floor(snowCarry >= 1 ? room / 2 : room);
  const began = Date.now();
  let done = 0;
  // Hands back how much of it there was no time for, so nothing is lost on a slow device or a wide view: it comes later.
  const go = (wanted, season) => {
    const n = Math.max(1, Math.min(most, Math.floor(wanted))), boost = Math.max(1, wanted / n);
    for (let i = 0; i < n; i++) {
      const c = near[rnd(near.length)];
      loaded(visit, clock, c.x + rnd(16), c.z + rnd(16), season ? boost : 0, season ? 0 : boost * WEATHER_LUMP * pouring(), now.storm);
      done++;
      if (Date.now() > until + 6 * clamp(pace() * 2, 0.1, 1)) return Math.max(0, wanted - (i + 1) * boost);
    }
    return Math.max(0, wanted - n * boost);
  };
  if (carry >= 1) carry = go(carry, true);
  if (snowCarry >= 1) snowCarry = go(snowCarry, false);
  if (done > 10) cost = clamp(cost * 0.95 + ((Date.now() - began) / done) * 0.05, 0.02, 2);
}

/** A snow shower whitens ground that is not frozen, but never a field. One layer, for a second could slide onto one. It is gone again within hours. */
function shower(clock, x, z, c, d, weather, storm) {
  if (storm && clock.flurry) {
    if (d < 1 && !/farmland|field/.test(c.low) && Math.random() < 0.05 * weather) Snow.snowfall(x, c.g, z, 1);
  } else if (!storm && d > 0 && d <= 2 && now.day && Math.random() < 0.08 * weather) Snow.setDepth(x, c.g, z, d - 1);
}

/** One column's share of the season. boost scales the slow work of the season, weather the snowfall and drifting. */
export function visit(clock, x, z, boost, weather, storm) {
  const c = col(x, z), g = c.g;
  if (g === NONE || g <= -64) return;
  const climate = W.climate(x, g, z);
  if (!(climate & 3)) return stray(x, c, boost, z);
  const d = Snow.depth(x, g, z), freezing = clock.freezing(g);
  // No grass goes green under the snow: what melts out of it in spring is bare earth, which greens up from there.
  if (freezing) bury(clock, x, z, c);
  // Neither does frozen ground: what melts off it is what was there before.
  if (d > 0) Frost.unfreeze(x, c.bare - 1, z);
  if (freezing || climate & 2) {
    if (storm && weather > 0) {
      // Higher ground catches more. Blizzards dump twice as much.
      const layers = some(0.055 * clock.snows() * (1 + clamp((g - 66) / 50, 0, 1.2)) * (clock.blizzard ? 2 : 1) * weather);
      if (layers > 0 && d < Snow.snowfallCap(c, x, z)) Snow.snowfall(x, g, z, layers);
    }
    if (d > 0 && weather > 0) {
      if (W.warm(x, z)) {
        if (Math.random() < 0.5 * weather) Snow.setDepth(x, g, z, Math.max(0, d - 2));
      } else {
        // As many gusts as the time since the last look makes, or the snow would win whenever time runs fast or the device is slow.
        for (let n = Math.min(20, some((clock.blizzard ? 0.35 : storm ? 0.15 : 0.05) * weather)); n > 0 && Snow.drift(clock, x, g, z, Snow.depth(x, g, z)); n--);
      }
    }
    if (boost <= 0) return;
    if (freezing) Ice.freeze(x, z, boost, (climate & 4) > 0);
    if (Water.level(x, c.bare, z) && Math.random() < 0.1 * boost) Water.dry(x, c.bare, z);
  } else {
    if (weather > 0) shower(clock, x, z, c, d, weather, storm);
    if (boost <= 0) return;
    if (d > 0) Water.melt(clock, x, g, z, d, boost);
    else Snow.restorePlants(x, z);
    // Snow that fell before the leaves came back lies in full shade under the canopy.
    if (c.bare < g) {
      const under = Snow.depth(x, c.bare, z);
      if (under > 0) Water.melt(clock, x, c.bare, z, under, boost);
    }
    if (clock.thaw(g) > 0.1) Ice.thaw(x, z, 0.05 * boost);
    if (clock.evaporating()) Water.evaporate(x, z, boost);
  }
  // Everything else here goes by the ground as it was.
  if (Glacier.visit(clock, x, z, some(0.15 * boost), climate)) return;
  // It takes a look at the whole column, so only now and then.
  const often = Math.min(1, 0.05 * boost);
  if (Math.random() < often) Snow.leftover(x, z, freezing || climate & 2 ? 0 : some((0.3 * clock.thaw(g) * boost) / often));
  if (g !== c.bare) Leaves.canopy(clock, x, z, boost);
  if (clock.leavesRegrow(g)) Leaves.regrow(clock, x, z, boost);
  if (d > 0) return;
  const bare = col(x, z).bare, on = tuft(clock, x, bare, z);
  if (on === PILE) {
    const y = clock.local(g);
    // A full block of leaves turns the game's own grass to dirt for good. Ours outlives it.
    if (y > 2) yellow(clock, x, bare, z, c.low);
    if (y > 2 && y < 3 && Math.random() < 0.1 * boost) Leaves.sweep(clock, x, bare, z);
    else if (y < 2 && Math.random() < 0.05 * boost) Leaves.rot(x, bare, z);
  } else if (!Frost.freeze(clock, x, bare, z, c.low, on) && on === AIR) yellow(clock, x, bare, z, col(x, z).low);
  Regrow.grow(clock, x, z, boost);
  Gifts.grow(clock, x, z, boost);
}

/** Snow that slid or blew into land without seasons lies on warm ground, and melts there whatever the time of year. */
function stray(x, c, boost, z) {
  if (boost <= 0) return;
  for (const y of c.bare < c.g ? [c.g, c.bare] : [c.g]) {
    if (typeAt(x, y, z) !== SNOW) continue;
    const d = Snow.depth(x, y, z);
    Snow.setDepth(x, y, z, Math.max(0, d - some(0.45 * boost)));
  }
}

/** The grass under the snow and the fallen leaves, or about to go under snow, is dead. */
export function bury(clock, x, z, c) {
  if (c.low !== GRASS && c.low !== DRY) return;
  const on = typeAt(x, c.bare, z);
  if (on === AIR || on === PILE || W.isSnow(on)) yellow(clock, x, c.bare, z, c.low);
}

/** Tufts of grass die back with the ground they stand on, and come up again in spring. Returns what is left standing. */
export function tuft(clock, x, bare, z) {
  const on = typeAt(x, bare, z);
  if (!W.isTuft(on) || clock.local(bare) < 2 || !clock.dead(x, bare, z)) return on;
  Snow.cover(block(x, bare, z));
  if (typeAt(x, bare, z) !== AIR) W.clear(x, bare, z);
  return typeAt(x, bare, z);
}

/** Bare grass turns to straw in a drought, fades to olive in fall, dies back to earth before winter, and greens up again in spring. */
export function yellow(clock, x, bare, z, low) {
  if (low !== GRASS && low !== DRY) return;
  // Under a new spring green grass stays green: only what faded or died has to recover.
  const old = clock.local(bare) >= 2 || low === DRY, dead = old && clock.dead(x, bare, z);
  const dry = !dead && clock.drought() > noise(x >> 1, 9, z >> 1) * 0.55 + noise(x, 11, z) * 0.35 + 0.05;
  const faded = !dead && !dry && old && clock.leafTurn(bare) > noise(x >> 1, 13, z >> 1) * 0.5 + noise(x, 15, z) * 0.35 + 0.05;
  if (!dead && !dry && !faded) {
    if (low === GRASS) return;
    W.put(x, bare - 1, z, perm(GRASS));
  } else {
    const look = dead ? 2 : dry ? 0 : 1;
    if (low === DRY && block(x, bare - 1, z)?.permutation.getState("ls:faded") === look) return;
    W.put(x, bare - 1, z, perm(DRY, { "ls:faded": look }));
  }
  W.forget(x, z);
}

/** A rough guess at what the sky will do. */
export function forecast(player) {
  const c = now.clock, { x, y, z } = player.location, climate = W.climate(Math.floor(x), Math.floor(y), Math.floor(z)), snow = c.freezing(y) || (climate & 2) > 0;
  if (Tornado.current()) return `A tornado! ${Tornado.name()} ${Tornado.where(player.location, COMPASS)}.`;
  if (climate & W.SANDY) {
    if (state.sand > 0 && state.sand < Weather.SAND + 6000) return c.sandstorm ? "A sandstorm is blowing." : "The air is still. A sandstorm is coming.";
    return c.heatWave ? "A heat wave. Stay out of the sun." : "Dry, as always.";
  }
  // Minutes of play, to the nearest five.
  const soon = Math.max(5, Math.round(state.storm / 6000) * 5), next = soon >= 60 ? "for the next hour or more" : `for about ${soon} more minutes`;
  const what = c.blizzard ? "A blizzard" : !state.wet ? (c.heatWave ? "A heat wave, dry" : c.cover > 0.35 ? "Cloudy, but dry" : "Dry") : snow || c.flurry ? "Snow" : c.hail ? "Hail! Storm" : state.thunder ? "Thunder and rain" : c.rain < 0.4 ? "Light rain" : c.rain > 0.85 && state.span > 0 ? "Pouring rain" : "Rain";
  const more = c.blizzard ? " Stay inside." : state.wet && state.hail > Weather.HAIL ? " It smells of hail." : state.severe && state.tornado >= 0 ? " Watch the horizon." : "";
  const coming = state.blizzard && !c.blizzard && state.storm > state.span / 2 ? " A blizzard is coming." : stormComing() && state.storm < Weather.build(state.span) ? ` Clouds gather and the wind picks up: ${snow ? "snow" : "a storm"} is coming.` : "";
  const turn = c.chill <= -Weather.SNAP ? " A cold snap." : c.chill >= Weather.SNAP && !c.heatWave ? " A warm spell." : "";
  return `${what} ${next}.${more}${coming}${turn}\n\nAbout ${Weather.wetShare(c, mood())}% of this month is ${snow ? "snow" : "rain"}.${years(c)}`;
}

/** What this year has in store, for summer from spring on and for winter from fall on. */
function years(c) {
  const winter = c.month() >= 6, already = Math.floor(c.month() / 3) % 2 === 1, m = Weather.moodOf(winter, yearNumber(), state.seed);
  if (!m) return "";
  const what = winter ? (m > 0 ? "harsh winter" : "mild winter") : m > 0 ? "hot, dry summer" : "cool, rainy summer";
  return already ? ` It is a ${what} this year.` : ` The signs point to a ${what}.`;
}

const COMPASS = ["east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"];
export function status(player) {
  const c = now.clock, { x, y, z } = player.location, bx = Math.floor(x), bz = Math.floor(z);
  const sky = c.blizzard ? "blizzard" : !now.storm ? (now.fog > 0.3 ? "foggy" : "clear") : c.flurry || c.freezing(66) ? "snowing" : state.severe ? "severe thunderstorm" : state.thunder ? "thunderstorm" : "raining";
  return `${today()}. Weather: ${sky}. Wind blowing ${COMPASS[((Math.round(heading() / 45) % 8) + 8) % 8]} at ${Weather.mph(Gusts.at(player.getHeadLocation()))} mph. Snow here: ${Snow.depthAt(bx, bz)} layers.` + (Tornado.current() ? ` ${Tornado.name()} ${Tornado.where(player.location, COMPASS)}.` : "") + (c.hail ? " Hail is falling." : "") + (c.heatWave ? " Heat wave." : "") + ` Rain ${Math.round(c.rain * 100)}%, clouds ${Math.round(c.cover * 100)}%, ${c.chill < 0 ? "" : "+"}${Math.round(c.chill)} degrees C against the usual.` + (c.sandstorm ? " A sandstorm blows in the deserts." : "") + (behind.length ? ` ${behind.length} chunks are still catching up.` : "") + (Far.waiting() ? " The land in the distance is still changing." : "");
}
