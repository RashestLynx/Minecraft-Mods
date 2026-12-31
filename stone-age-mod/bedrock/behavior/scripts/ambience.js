import { goggles } from "./grit.js";
import { MolangVariableMap, system, world } from "@minecraft/server";
import { now, clamp, noise } from "./clock.js";
import * as W from "./world.js";
import { col, NONE, LEAF } from "./world.js";
import { players, pace, pours } from "./engine.js";
import { wind, gust } from "./weather.js";
import { shelter } from "./gusts.js";
import { underRoof, inBlizzard } from "./warmth.js";
import { walk } from "./prints.js";
import * as Smoke from "./smoke.js";
import { falls } from "./hail.js";

/** Falling snow, whiteouts, leaves in the air and the wind. Everyone gets their own, just around them. */
const views = new Map();
const rand = (r) => (Math.random() - 0.5) * 2 * r;

function vars(values) {
  const m = new MolangVariableMap();
  for (const k in values) m.setFloat("variable." + k, values[k]);
  return m;
}

function spawn(p, id, x, y, z, v) {
  try {
    p.spawnParticle(id, { x, y, z }, v);
  } catch (e) {
    /* not loaded on their side */
  }
}

/** Less in the air on devices with little memory, and while the game is struggling. */
const share = (p) => ((p.clientSystemInfo?.memoryTier ?? 3) <= 1 ? 0.5 : 1) * clamp(0.4 + pace() * 2, 0.4, 1);

/** Would it snow here right now? */
function snowing(x, y, z) {
  const climate = W.climate(x, y, z) & 3;
  return now.storm && climate > 0 && (now.clock.freezing(66) ? climate === 2 || now.clock.freezing(y) : now.clock.flurry);
}

/** How bright the clouds are: 1 by day, nearly black by night, easing through sunrise and sunset. */
export function daylight() {
  return clamp(0.5 + 2.2 * Math.sin((world.getTimeOfDay() / 12000) * Math.PI), 0.05, 1);
}

/** Where the clouds of a blizzard hang around somebody: rings from below the horizon up, past where the fog hides everything. */
const DOME = [[-26, 11], [4, 12], [32, 10], [60, 6], [88, 1]].flatMap(([up, count]) => Array.from({ length: count }, (_, i) => {
  const a = ((i + up / 40) / count) * 2 * Math.PI, u = (up / 180) * Math.PI;
  return [44 * Math.cos(u) * Math.cos(a), 44 * Math.sin(u), 44 * Math.cos(u) * Math.sin(a)];
}));
function overcast(p, x, y, z, cloud = "ls:overcast") {
  const light = vars({ light: daylight() });
  for (const [dx, dy, dz] of DOME) spawn(p, cloud, x + dx, y + dy, z + dz, light);
}

export function tickAmbience() {
  const tick = system.currentTick, clock = now.clock, here = players(), blow = wind(clock, tick, clock.rain);
  for (const p of here) {
    let v = views.get(p.id);
    if (!v) views.set(p.id, (v = { fog: undefined, roof: false, sound: 0 }));
    const { x, y, z } = p.location, ex = Math.floor(x), ey = Math.floor(y + 1.6), ez = Math.floor(z);
    if (tick % 10 === 0) {
      v.roof = underRoof(p);
      v.snow = snowing(ex, ey, ez);
      const sandy = clock.sandstorm && (W.climate(ex, ey, ez) & W.SANDY) > 0;
      const misty = !v.snow && now.fog > 0 && (W.climate(ex, ey, ez) & 3) > 0;
      if (misty && tick % 20 === 0) survey(v, ex, ez);
      const room = (v.snow && clock.blizzard) || misty || sandy ? W.room(ex, ey, ez) : 0;
      v.sand = sandy && room !== W.DEEP;
      // One of five steps, and not back and forth between two of them.
      if (!v.thick || Math.abs(clock.dust * 5 - v.thick + 0.5) > 0.7) v.thick = clamp(Math.ceil(clock.dust * 5), 1, 5);
      v.misty = misty && v.low !== undefined;
      const smoke = Smoke.levelFor(p);
      fog(p, v, smoke ? `smoke_${smoke}` : room === W.DEEP ? "" : v.snow ? (clock.blizzard ? whiteout(room) : "snowfall") : v.sand ? (room ? whiteout(room, "sandstorm") : `sand${goggles(p) ? "_goggles" : ""}_${v.thick}`) : v.misty ? mist(v, y + 1.6, room) : v.clouds > 0.5 ? "gloom" : "");
      cover(p, v, x, y + 1.6, z, clock, room);
      // Thick enough, and it hides the sky.
      if (v.sand && v.thick > 2) overcast(p, x, y + 1.6, z, "ls:dust_sky");
      // Bedrock's own weather stays clear in winter, so a blizzard brings its own grey clouds to hide the blue.
      if (v.snow && clock.blizzard && room !== W.DEEP) overcast(p, x, y + 1.6, z);
    }
    if (v.misty && tick % 2 === 0 && Math.random() < now.fog * share(p) * 1.4) bank(p, v, x, z, clock);
    if (v.snow) snow(p, x, y, z, clock);
    else if (v.drizzle) drizzle(p, v, x, y, z, clock);
    else if (v.sand) sand(p, x, y, z, clock);
    else if (tick % 2 === 0) {
      for (let n = 1 + Math.round(3 * gust(tick)); n > 0; n--) {
        if (Math.random() >= (blow - 0.3) * 1.6) continue;
        const wx = x + rand(16) - clock.windX * 8, wy = y + 1.6 + rand(4) + 1, wz = z + rand(16) - clock.windZ * 8;
        if (col(Math.floor(wx), Math.floor(wz)).g < wy) spawn(p, "ls:wind_line", wx, wy, wz, vars({ wx: clock.windX, wz: clock.windZ, speed: 4 + blow * 10 }));
      }
    }
    if (clock.hail) hail(p, v, ex, ey, ez, clock);
    if (clock.rime > 0) rime(p, v, x, z, clock);
    if (clock.year > 1.9 || clock.year < 0.1) leaves(p, x, z, clock, blow);
    if (tick >= v.sound) {
      v.sound = tick + 40;
      const loud = 0.6 * clamp(((v.sand ? 1 : blow) - 0.25) / 0.75, 0, 1) * (v.roof ? 0.25 : 1 - 0.6 * shelter({ x, y: y + 1.6, z }));
      if (loud > 0.03) p.playSound("ls.wind", { volume: loud, pitch: 0.6 + blow * 0.4 });
    }
  }
  walk(here, tick, pace());
  if (tick % 200 === 0) for (const id of views.keys()) if (!here.some((p) => p.id === id)) views.delete(id);
}

/** Darker and lighter patches in the grey, strewn over the sky. */
const PUFFS = [[13, 9], [30, 7], [52, 5], [76, 2]].flatMap(([up, count], k) => Array.from({ length: count }, (_, i) => {
  const odd = (n) => ((Math.sin(i * 12.9 + k * 78.2 + n * 37.7) * 43758.5) % 1), a = ((i + k * 0.37 + 0.35 * odd(1)) / count) * 2 * Math.PI, u = ((up + 7 * odd(2)) / 180) * Math.PI;
  return [Math.cos(u) * Math.cos(a), Math.sin(u), Math.cos(u) * Math.sin(a), 0.42 + 0.14 * odd(3), odd(4) > 0 ? 0.86 : 1.1];
}));
/** Ticks between two of the same. Each lasts twice as long: one fades in as the last fades out. */
const RENEW = 40;
function cover(p, v, x, y, z, clock, room) {
  const seasonal = (W.climate(Math.floor(x), Math.floor(y), Math.floor(z)) & 3) > 0;
  // In the game's own rain the sky is grey as it is, and a blizzard has clouds of its own.
  const want = !seasonal || v.sand || room === W.DEEP || (now.storm && (pours() || clock.blizzard)) ? 0 : clock.cover;
  v.clouds = clamp(want, (v.clouds ?? want) - 0.05, (v.clouds ?? want) + 0.05);
  v.drizzle = seasonal && now.storm && !v.snow && !pours() && (W.climate(Math.floor(x), Math.floor(y), Math.floor(z)) & 3) === 1;
  if (v.clouds < 0.05) return;
  const turn = (system.currentTick % RENEW) / 10, far = Math.min(88, (p.clientSystemInfo?.maxRenderDistance ?? 12) * 16 * 0.6);
  // The thicker, the darker: a storm on its way is nearly slate.
  const light = daylight() * (0.8 - 0.32 * v.clouds), power = Math.min(1, v.clouds * 1.3) * 0.93;
  if (turn === 0) {
    // The game's sky stays blue when it is not raining, so a box of grey goes around it, open below: a lid and four sides that fade out at the horizon.
    const side = (o) => vars({ r: far, o, light, power });
    spawn(p, "ls:gloom_top", x, y, z, side(0));
    for (const o of [far, -far]) spawn(p, "ls:gloom_x", x, y, z, side(o)), spawn(p, "ls:gloom_z", x, y, z, side(o));
  }
  PUFFS.forEach(([dx, dy, dz, size, shade], i) => {
    if (i % (RENEW / 10) === turn) spawn(p, "ls:clouds", x, y, z, vars({ ox: dx * far * 0.9, oy: dy * far * 0.9, oz: dz * far * 0.9, r: far * size, light: light * shade, power: power * 0.3 }));
  });
}

/** Light rain. Where it would hit a roof there is none. */
function drizzle(p, v, x, y, z, clock) {
  for (let i = W.some(7 * share(p) * (0.4 + 1.6 * clock.rain)); i > 0; i--) {
    const px = x + rand(13), pz = z + rand(13), py = y + 5 + Math.random() * 6, g = col(Math.floor(px), Math.floor(pz)).g;
    if (g !== NONE && g <= py) spawn(p, "ls:drizzle", px, py, pz, vars({ wx: clock.windX * 1.5, wy: -15, wz: clock.windZ * 1.5 }));
  }
  if (system.currentTick % 24 === 0) p.playSound("ambient.weather.rain", { volume: (v.roof ? 0.04 : 0.12) * (1 + clock.rain), pitch: 1.1 });
}

function snow(p, x, y, z, clock) {
  const heavy = clock.blizzard, v = heavy ? 11 : 1.6, down = heavy ? 4 : 2.6;
  for (let i = W.some((heavy ? 7 : 2 + 5 * clock.rain) * share(p)); i > 0; i--) {
    // Upwind of where they are looking, so it drifts through the view.
    const life = heavy ? 1.1 : 3.2, px = x + rand(heavy ? 13 : 15) - (clock.windX * v * life) / 2, pz = z + rand(heavy ? 13 : 15) - (clock.windZ * v * life) / 2;
    const py = y + (heavy ? -1 + Math.random() * 9 : 2 + Math.random() * 9), g = col(Math.floor(px), Math.floor(pz)).g;
    if (g === NONE || g > py) continue;
    spawn(p, heavy ? "ls:blizzard" : "ls:snowfall", px, py, pz, vars({ wx: clock.windX * v, wy: -down, wz: clock.windZ * v }));
  }
}

/** Streaks of sand, low and fast. */
function sand(p, x, y, z, clock) {
  const v = 13;
  for (let i = W.some(8 * clock.dust * share(p)); i > 0; i--) {
    const px = x + rand(13) - clock.windX * v * 0.5, pz = z + rand(13) - clock.windZ * v * 0.5, py = y - 0.5 + Math.random() * 7, g = col(Math.floor(px), Math.floor(pz)).g;
    if (g !== NONE && g <= py) spawn(p, "ls:sandstorm", px, py, pz, vars({ wx: clock.windX * v, wy: -0.8, wz: clock.windZ * v }));
  }
}

function hail(p, v, x, y, z, clock) {
  if (!falls(x, y, z)) return;
  for (let i = W.some(4 * share(p)); i > 0; i--) {
    const px = x + rand(15), pz = z + rand(15), g = col(Math.floor(px), Math.floor(pz)).g;
    if (g !== NONE) spawn(p, "ls:hail", px, Math.max(y + 7 + Math.random() * 5, g + 5), pz, vars({ wx: clock.windX * 0.1, wz: clock.windZ * 0.1 }));
  }
  if (W.rnd(3) === 0) p.playSound("hit.calcite", { volume: v.roof ? 0.12 : 0.3, pitch: 1.5 + Math.random() * 0.5 });
}

/**
 * Light frost on the grass around somebody. Only drawn: the ground is not frozen, and fields are left out so nobody thinks it is.
 * Every block has its own moment in each round, so all the grass stays evenly white, never one block here and there.
 */
const ROUND = 100, FADE = 2, REACH = 17;
function rime(p, v, x, z, clock) {
  const bx = Math.floor(x), bz = Math.floor(z), tick = system.currentTick, reach = Math.round(REACH * Math.sqrt(share(p)));
  const was = v.rime, moved = was && tick - was.tick < 5 ? Math.max(Math.abs(bx - was.x), Math.abs(bz - was.z)) : 99;
  v.rime = { x: bx, z: bz, tick, reach };
  // It fades out toward the edge, so there is no circle to be seen.
  const near = (cx, cz, ox, oz, far) => clamp((far - Math.hypot(cx - ox, cz - oz)) / 7, 0, 1);
  const due = (cx, cz) => (((cx * 73 + cz * 7 - tick) % ROUND) + ROUND) % ROUND;
  for (let cx = bx - reach; cx <= bx + reach; cx++)
    for (let cz = bz - reach; cz <= bz + reach; cz++) {
      const wait = due(cx, cz);
      // Its turn, or it just came within reach: then it lasts until its turn.
      if (wait && !(moved > 0 && moved < 4 && !near(cx, cz, was.x, was.z, was.reach))) continue;
      const thick = near(cx, cz, bx, bz, reach);
      if (thick > 0) frost(p, cx, cz, clock.rime * thick, (wait || ROUND) / 20 + FADE);
    }
}

function frost(p, x, z, white, life) {
  const c = col(x, z);
  // Under a tree it stays warmer.
  if (c.g === NONE || c.g !== c.bare || (c.low !== W.GRASS && c.low !== W.DRY) || !(W.climate(x, c.g, z) & 3) || W.warm(x, z)) return;
  // Dead grass is bare dirt already.
  if (c.low === W.DRY && W.block(x, c.bare - 1, z)?.permutation.getState("ls:faded") === 2) return;
  spawn(p, "ls:rime", x + 0.5, c.bare + 0.02, z + 0.5, vars({ white, life, turn: 90 * Math.floor(noise(x, 17, z) * 4) }));
}

function leaves(p, x, z, clock, blow) {
  for (let i = W.some(9 * share(p)); i > 0; i--) {
    const cx = Math.floor(x + rand(22)), cz = Math.floor(z + rand(22)), c = col(cx, cz);
    if (c.g === NONE || c.top !== LEAF) continue;
    const l = clock.leafYear(c.g);
    if (l < 2.3 || l > 3.15) continue;
    spawn(p, "ls:falling_leaf", cx + Math.random(), c.g - Math.random() * 3, cz + Math.random(), vars({ wx: clock.windX * (0.5 + blow * 3), wz: clock.windZ * (0.5 + blow * 3) }));
  }
}

/** Fog lies in valleys and hollows and over water: finds the low land around somebody. */
const FOG_DEPTH = 9, FOG_EDGE = 12;
function survey(v, x, z) {
  const heights = [];
  let wet = 0;
  for (let i = 0; i < 17; i++) {
    const c = col(x + Math.floor(Math.cos(i * 2.4) * i * 3), z + Math.floor(Math.sin(i * 2.4) * i * 3));
    if (c.g === NONE) continue;
    heights.push(c.bare);
    if (/water|kelp|seagrass/.test(c.low)) wet++;
  }
  if (!heights.length) return;
  heights.sort((a, b) => a - b);
  v.low = heights[heights.length >> 2];
  v.wet = wet * 3 > heights.length;
}

/** Which of the fogs suits it: none high above the low land, thickest over water, and beyond the walls in a room. */
function mist(v, eye, room) {
  const thick = now.fog * clamp((v.low + FOG_DEPTH + FOG_EDGE - eye) / FOG_EDGE, 0, 1), level = Math.ceil(thick * 4 - 0.2);
  return level <= 0 ? "" : room ? (level > 1 ? "mist_room" : "") : level === 4 && v.wet ? "mist_water" : "mist_" + level;
}

/** A bank of fog in a hollow or on the water, seen from anywhere. */
function bank(p, v, x, z, clock) {
  const a = Math.random() * 2 * Math.PI, r = 12 + Math.random() * 44, bx = x + Math.cos(a) * r, bz = z + Math.sin(a) * r, c = col(Math.floor(bx), Math.floor(bz));
  if (c.g === NONE || c.g !== c.bare || c.bare > v.low + 4) return;
  spawn(p, "ls:mist", bx, c.bare + 0.5 + Math.random() * 2.5, bz, vars({ wx: clock.windX * 0.3, wz: clock.windZ * 0.3, light: daylight() }));
}

/** Indoors the fog of a blizzard begins beyond the walls. There is one ready for each of these sizes of room. */
const ROOMS = [5, 10, 16, 24];
const whiteout = (room, of = "blizzard") => (room ? `${of}_room_${ROOMS.find((r) => r >= room)}` : of);

/** The game keeps a player's fog when the world closes, so somebody who just arrived may still have some from last time. */
function fog(p, v, want) {
  if (v.fog === want) return;
  if (v.fog !== "") command(p, "fog @s remove ls_weather");
  if (want) command(p, `fog @s push ls:${want} ls_weather`);
  v.fog = want;
}

function command(p, line) {
  try {
    p.runCommand(line);
  } catch (e) {
    /* there was nothing to remove */
  }
}
