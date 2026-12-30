import { MolangVariableMap, GameMode, ItemStack, system, world } from "@minecraft/server";
import { now, clamp } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import * as Weather from "./weather.js";
import * as Fire from "./fire.js";
import { players, pace } from "./engine.js";

/**
 * Dust devils and tumbleweeds. A dust devil is a little whirlwind over hot, bare ground, no kin to a tornado: it lasts a minute
 * or so and harms nothing. A tumbleweed is a dry bush that broke off its root: the wind rolls it along until a fence stops it.
 */
export const WEED = "ls:tumbleweed";
/** Near one person at most, and how likely one is each second when everything is just right for it. */
const DEVILS = 3, WEEDS = 6, DEVIL = 0.04, LOOSE = 0.14;
/** Ticks to rise and to fade. */
const RISES = 60, FADES = 80;
/** Ticks until a tumbleweed falls apart by itself, ticks it lasts in water, and in flames. */
const LASTS = 9000, SOAKS = 200, BURNS = 60, GONE = 88;
const EVERY = 2;

let devils = [];
const weeds = new Map();
export const spinning = () => devils;
const rand = (r) => (Math.random() - 0.5) * 2 * r;

const biomes = new Map();
/** The name of the biome. It never changes, so each is asked for once. */
function biome(x, y, z) {
  const k = W.key(x >> 2, z >> 2);
  let id = biomes.get(k);
  if (id === undefined) {
    try {
      id = W.dim.getBiome({ x, y, z }).id;
    } catch (e) {
      return "";
    }
    if (biomes.size > 5000) biomes.clear();
    biomes.set(k, id);
  }
  return id;
}

// ---------------------------------------------------------------- where

const BARE = /:(red_)?sand$|terracotta|hardened_clay/, DUST = /:(coarse_|rooted_)?dirt$|farmland|grass_path|gravel|burned_ground/;
/**
 * How well a dust devil does on this ground, 0 to 1: bare sand, clay and dirt get hot and have dust to pick up. In savannas and in
 * the parched grass of late summer there is some between the tufts. Below 0: water, ice or snow, which end it at once.
 */
export function dusty(x, z) {
  const c = W.col(x, z);
  if (c.g === W.NONE || c.water || /ice|snow/.test(c.top)) return -1;
  if (c.g !== c.bare) return 0;
  if (BARE.test(c.top)) return 1;
  if (DUST.test(c.top)) return 0.8;
  if (c.top === W.DRY) return 0.3;
  return c.top === W.GRASS && /savanna/.test(biome(x, c.g, z)) ? 0.35 : 0;
}

/** Flat, open and bare all around: the average of nine spots, or 0. */
export function hotbed(x, z) {
  const y = W.col(x, z).g;
  let sum = 0;
  for (let dx = -4; dx <= 4; dx += 4)
    for (let dz = -4; dz <= 4; dz += 4) {
      const d = dusty(x + dx, z + dz);
      if (d < 0 || Math.abs(W.col(x + dx, z + dz).g - y) > 2) return 0;
      sum += d;
    }
  return sum / 9;
}

/** Where tumbleweeds grow: open, dry country without trees. On the plains they are only there from late summer until the snow. */
export function range(x, y, z) {
  if (W.climate(x, y, z) & W.SANDY) return 1;
  const id = biome(x, y, z), month = now.clock.month();
  if (/savanna/.test(id)) return 0.8;
  return /:(sunflower_)?plains$|^(sunflower_)?plains$/.test(id) && month >= 5 && month <= 9 ? 0.5 : 0;
}

// ---------------------------------------------------------------- when

const blow = () => Weather.wind(now.clock, system.currentTick, now.clock.rain);
const heat = () => Weather.dustDevils(now.clock, world.getTimeOfDay(), blow(), now.clock.rain);

function chances() {
  const here = players(), clock = now.clock, hot = config.dustDevils ? heat() : 0, wind = blow();
  for (const p of here) {
    const { x, y, z } = p.location;
    if (Math.random() < hot * DEVIL && devils.filter((d) => Math.hypot(d.x - x, d.z - z) < 96).length < DEVILS)
      for (let i = 0; i < 6; i++) {
        const a = Math.random() * 2 * Math.PI, r = 20 + Math.random() * 44, dx = Math.floor(x + Math.cos(a) * r), dz = Math.floor(z + Math.sin(a) * r);
        if (Math.random() < hotbed(dx, dz) && spin(dx, dz)) break;
      }
    if (!config.tumbleweeds) continue;
    const sand = clock.sandstorm && W.climate(Math.floor(x), Math.floor(y), Math.floor(z)) & W.SANDY;
    if (Math.random() < Weather.tumbleweeds(clock, sand ? 1 : wind, clock.rain) * LOOSE) loosen(x, z);
  }
}

// ---------------------------------------------------------------- dust devils

const COLORS = [[/red_sand$/, [0.75, 0.42, 0.18]], [/sand/, [0.85, 0.74, 0.55]], [/terracotta|clay/, [0.66, 0.4, 0.26]], [/burned/, [0.25, 0.22, 0.2]], [/gravel/, [0.55, 0.52, 0.5]]];

/** From this height on it is one of the rare big ones. */
const BIG = 24;
/** How high it gets, in blocks. Most are mild and not even a block wide at the foot, like the real ones. A rare one is big, more often in a heat wave. */
export const size = (heatWave) => (Math.random() < (heatWave ? 0.15 : 0.06) ? BIG + 14 * Math.random() : 4.5 + 5.5 * Math.random());
/** Miles per hour: around 45 in most, 60 to 78 in a big one. */
export const mph = (tall) => (tall < BIG ? 35 + 20 * clamp((tall - 4.5) / 5.5, 0, 1) : 60 + 18 * clamp((tall - BIG) / 14, 0, 1));

/** One starts to spin here. asked: somebody wanted it, so it does not mind the weather or the ground. */
export function spin(x, z, asked = false) {
  const c = W.col(x, z);
  if (c.g === W.NONE) return undefined;
  const d = { x: x + 0.5, y: c.g, z: z + 0.5, tall: size(now.clock.heatWave), asked, age: 0, life: 500 + W.rnd(1100), sway: Math.random() * 6.28, turns: W.rnd(2) ? 1 : -1, vx: 0, vz: 0, color: COLORS.find(([r]) => r.test(c.top))?.[1] ?? [0.62, 0.5, 0.35] };
  devils.push(d);
  return d;
}

const power = (d) => clamp(Math.min(d.age / RISES, (d.life - d.age) / FADES), 0, 1);
/** From the middle to the edge at this share of its height: a slim column that widens a little toward the top. */
const radius = (d, h) => d.tall * (0.045 + 0.075 * h);

/** One step. False once it is gone. */
export function wander(d) {
  if (++d.age >= d.life) return false;
  const clock = now.clock, wind = blow(), fade = () => (d.life = Math.min(d.life, d.age + FADES));
  if (d.age % 10 === 0) {
    const ground = dusty(Math.floor(d.x), Math.floor(d.z));
    if (ground < 0 || (!d.asked && (ground === 0 || heat() <= 0))) fade();
  }
  // It goes with the wind, but never straight.
  const speed = 0.03 + 0.12 * wind, off = 0.9 * Math.sin(d.age * 0.021 + d.sway) + 0.5 * Math.sin(d.age * 0.057 + d.sway * 2);
  d.vx = (clock.windX * Math.cos(off) - clock.windZ * Math.sin(off)) * speed;
  d.vz = (clock.windZ * Math.cos(off) + clock.windX * Math.sin(off)) * speed;
  const g = W.col(Math.floor(d.x + d.vx), Math.floor(d.z + d.vz)).g;
  if (g === W.NONE) return false;
  if (g > d.y + 2.5) {
    // A wall or a cliff breaks it up.
    fade();
    d.vx = d.vz = 0;
    return true;
  }
  d.x += d.vx;
  d.z += d.vz;
  d.y += clamp(g - d.y, -0.25, 0.25);
  return true;
}

function dust(p, d, share) {
  const m = new MolangVariableMap(), strong = power(d), at = { x: d.x, y: d.y + 0.15, z: d.z };
  const all = { many: Math.ceil((14 + d.tall * 1.3) * strong * share), tall: d.tall, turns: d.turns, wx: d.vx * 20, wz: d.vz * 20, sway: d.sway + d.age * 0.05, power: Math.max(0.15, strong), red: d.color[0], green: d.color[1], blue: d.color[2] };
  for (const k in all) m.setFloat("variable." + k, all[k]);
  p.spawnParticle("ls:devil_dust", at, m);
  p.spawnParticle("ls:devil_skirt", at, m);
}

/** A big one tugs at whoever stands in it. It hurts nobody, and the small ones only ruffle your hair. */
function tug(d) {
  const reach = radius(d, 0.3) + 1.5, push = (0.06 * power(d) * mph(d.tall)) / 60;
  let near = [];
  try {
    near = W.dim.getEntities({ location: { x: d.x, y: d.y + 1, z: d.z }, maxDistance: reach + 2, excludeTypes: ["minecraft:item", WEED], excludeFamilies: ["inanimate"] });
  } catch (e) {
    return;
  }
  for (const e of near) {
    try {
      const dx = e.location.x - d.x, dz = e.location.z - d.z, r = Math.max(0.5, Math.hypot(dx, dz));
      if (r > reach || e.getComponent("minecraft:riding") || !e.getComponent("minecraft:health")) continue;
      if (e.typeId === "minecraft:player" && [GameMode.Creative, GameMode.Spectator].includes(e.getGameMode())) continue;
      e.applyImpulse({ x: ((-dz * d.turns - dx * 0.4) / r) * push, y: 0, z: ((dx * d.turns - dz * 0.4) / r) * push });
    } catch (err) {
      /* it is gone, or nothing moves it */
    }
  }
}

/** Dropped things and tumbleweeds go round with it, the faster the stronger it is. */
function whirl(d) {
  const reach = radius(d, 0.3) + 1.2, at = { x: d.x, y: d.y + 1, z: d.z }, strong = power(d);
  let near = [];
  try {
    near = ["minecraft:item", WEED].flatMap((type) => W.dim.getEntities({ type, location: at, maxDistance: reach + 3 }));
  } catch (e) {
    return;
  }
  for (const e of near) {
    try {
      const dx = e.location.x - d.x, dz = e.location.z - d.z, r = Math.max(0.3, Math.hypot(dx, dz));
      if (r > reach) continue;
      const round = ((0.22 * strong * mph(d.tall)) / 45) * d.turns, into = clamp((r - reach * 0.5) * 0.2, -0.15, 0.15), v = e.getVelocity();
      const up = e.location.y - d.y < 3.5 ? Math.min(0.2, v.y * 0.6 + 0.15 * strong) : v.y;
      e.applyImpulse({ x: d.vx + (-dz * round - dx * into) / r - v.x, y: up - v.y, z: d.vz + (dx * round - dz * into) / r - v.z });
    } catch (err) {
      /* it is gone */
    }
  }
}

/** How strongly it carries somebody on an elytra, 0 to 1. Real gliders look for them too. */
export function lift({ x, y, z }) {
  let most = 0;
  for (const d of devils) if (y > d.y - 1 && Math.hypot(d.x - x, d.z - z) < 3.5) most = Math.max(most, 0.7 * power(d) * clamp((1 - (y - d.y) / (d.tall * 1.6)) * 4, 0, 1));
  return most;
}

// ---------------------------------------------------------------- tumbleweeds

/** Puts one there. */
export function release(x, y, z) {
  try {
    const e = W.dim.spawnEntity(WEED, { x, y: y + 0.1, z });
    adopt(e);
    return e;
  } catch (err) {
    return undefined;
  }
}

function adopt(e) {
  if (weeds.has(e.id)) return;
  const size = 0.55 + Math.random() * 0.6;
  e.setProperty("ls:size", size);
  weeds.set(e.id, { e, size, age: 0, soaked: 0, burnt: 0, stuck: 0, catches: 0.8 + Math.random() * 0.4 });
}

/** Lets one loose upwind of here, so that it comes past. */
function loosen(px, pz, asked = false) {
  if (!asked && [...weeds.values()].filter(({ e }) => e.isValid && Math.hypot(e.location.x - px, e.location.z - pz) < 80).length >= WEEDS) return false;
  const { windX, windZ } = now.clock, far = asked ? 14 + Math.random() * 12 : 36 + Math.random() * 16, side = rand(asked ? 8 : 28);
  const x = Math.floor(px - windX * far - windZ * side), z = Math.floor(pz - windZ * far + windX * side), c = W.col(x, z);
  if (c.g === W.NONE || c.water) return false;
  const grows = c.g === c.bare && (BARE.test(c.top) || DUST.test(c.top) || c.top === W.GRASS || c.top === W.DRY);
  if (!asked && !(grows && !W.isSnow(W.typeAt(x, c.g, z)) && Math.random() < range(x, c.g, z))) return false;
  return !!release(x + 0.5, c.g, z + 0.5);
}

function gone(id, e) {
  weeds.delete(id);
  if (e.isValid) e.remove();
}

/** Falls apart into straw. sticks: somebody broke it. */
export function fallApart(e, sticks) {
  const { x, y, z } = e.location;
  gone(e.id, e);
  W.puff("ls:straw", x, y + 0.4, z);
  W.sound("dig.grass", x, y, z, 0.8, 1.2);
  const n = sticks ? W.rnd(3) : 0;
  if (n) W.dim.spawnItem(new ItemStack("minecraft:stick", n), { x, y: y + 0.3, z });
}

/** Too high for it: it would have to jump. */
const STOPS = /fence|wall|gate|glass|bars|cactus/;
const open = (x, y, z) => {
  const b = W.block(x, y, z);
  return !b || b.isAir || W.isPlant(b.typeId) || W.isLoose(b.typeId);
};

function roll(id, t, here) {
  const { e } = t;
  if (!e.isValid) return void weeds.delete(id);
  const { x, y, z } = e.location, clock = now.clock, bx = Math.floor(x), by = Math.floor(y + 0.1), bz = Math.floor(z);
  t.age += EVERY;
  if (t.age > LASTS || (t.age % 40 === 0 && !here.some((p) => Math.hypot(p.location.x - x, p.location.z - z) < GONE))) return gone(id, e);
  if (e.getComponent("minecraft:onfire")) {
    if ((t.burnt += EVERY) > BURNS) {
      // In a drought it takes the fire along to the dry grass, like the real ones do.
      if (config.wildfires && clock.drought() > 0.25) Fire.ignite(bx, bz, 0);
      return gone(id, e);
    }
  }
  const v = e.getVelocity(), c = W.col(bx, bz);
  let wind = c.g > y + 1.5 ? 0 : clock.sandstorm && W.climate(bx, by, bz) & W.SANDY ? 0.55 + 0.45 * clock.dust : blow() * (now.storm ? 0.4 : 1);
  let vx = v.x, vy = v.y, vz = v.z;
  if (e.isInWater) {
    if ((t.soaked += EVERY) > SOAKS) return fallApart(e, false);
    vx *= 0.9;
    vz *= 0.9;
    vy = Math.min(0.08, vy * 0.8 + 0.05);
  } else {
    const push = wind < Weather.ROLLS ? 0 : (0.06 + 0.34 * (wind - Weather.ROLLS)) * t.catches * 1.35, wx = clock.windX * push, wz = clock.windZ * push;
    // The game slows it down on the ground, so what it had is remembered here.
    t.vx = (t.vx ?? vx) + (wx - (t.vx ?? vx)) * 0.12;
    t.vz = (t.vz ?? vz) + (wz - (t.vz ?? vz)) * 0.12;
    const speed = Math.hypot(t.vx, t.vz), far = t.x === undefined ? speed * EVERY : Math.hypot(x - t.x, z - t.z), ground = e.isOnGround;
    if (speed > 0.06 && far < speed * EVERY * 0.35) {
      // Something is in the way. Up a step it goes, but not over a fence.
      const ax = Math.floor(x + clock.windX * 0.9), az = Math.floor(z + clock.windZ * 0.9), ahead = W.typeAt(ax, by, az);
      if (ground && ahead && !STOPS.test(ahead) && !open(ax, by, az) && open(ax, by + 1, az) && open(bx, by + 1, bz)) vy = 0.42;
      else {
        t.vx *= 0.5;
        t.vz *= 0.5;
      }
    } else if (ground && speed > 0.06 && W.rnd(5) === 0) vy = Math.min(0.24, 0.1 + speed * (0.3 + Math.random() * 0.4));
    vx = t.vx;
    vz = t.vz;
    if (speed > 0.02) e.setRotation({ x: 0, y: (Math.atan2(-vx, vz) * 180) / Math.PI });
    if (ground && speed > 0.08 && W.rnd(30) === 0) W.sound("dig.grass", bx, y, bz, 0.25, 1.4);
  }
  // They do not lie inside one another, so against a fence they become a heap.
  for (const o of weeds.values()) {
    if (o === t || !o.e.isValid) continue;
    const dx = x - o.e.location.x, dz = z - o.e.location.z, r = Math.hypot(dx, dz), near = (t.size + o.size) / 2;
    if (r > near || Math.abs(y - o.e.location.y) > near) continue;
    vx += (dx / Math.max(r, 0.05)) * 0.04;
    vz += (dz / Math.max(r, 0.05)) * 0.04;
  }
  t.x = x;
  t.z = z;
  // One that lies still costs nothing.
  if (Math.hypot(vx - v.x, vz - v.z) > 0.01 || vy !== v.y) e.applyImpulse({ x: vx - v.x, y: vy - v.y, z: vz - v.z });
}

// ---------------------------------------------------------------- every tick

export function tick() {
  const t = system.currentTick, here = players();
  if (t % 20 === 0) chances();
  if (t % 100 === 0) {
    try {
      // Somebody may have summoned one.
      for (const e of W.dim.getEntities({ type: WEED })) adopt(e);
    } catch (e) {
      /* the world is not there yet */
    }
  }
  devils = devils.filter((d) => {
    if (!wander(d)) return false;
    if (d.age % 2 === 0 && power(d) > 0.4) {
      whirl(d);
      if (d.tall >= BIG) tug(d);
    }
    for (const p of here) {
      const far = Math.hypot(p.location.x - d.x, p.location.z - d.z);
      if (far > 120) continue;
      try {
        if (d.age % 4 === 0) dust(p, d, ((p.clientSystemInfo?.memoryTier ?? 3) <= 1 ? 0.5 : 1) * clamp(0.4 + pace() * 2, 0.4, 1));
        if (d.age % 60 === 5 && far < 24) p.playSound("ls.wind", { location: { x: d.x, y: d.y + 1, z: d.z }, volume: 0.6 * power(d), pitch: 1.4 });
      } catch (e) {
        /* not loaded on their side */
      }
    }
    return true;
  });
  if (t % EVERY) return;
  for (const [id, w] of weeds) {
    try {
      roll(id, w, here);
    } catch (e) {
      weeds.delete(id);
    }
  }
}

/** The wind brings new ones, so none is kept with the world. */
export function loaded(e) {
  if (e.typeId === WEED && !weeds.has(e.id)) e.remove();
}

export function hit(e, by) {
  if (e?.isValid && e.typeId === WEED) fallApart(e, by?.typeId !== "minecraft:player" || by.getGameMode() !== GameMode.Creative);
}

/** For the menu and the command: one in front of somebody, or a handful upwind. */
export function devilAhead(p) {
  const { x, z } = p.location, to = p.getViewDirection(), len = Math.hypot(to.x, to.z) || 1;
  for (let r = 14; r >= 6; r -= 4) {
    const dx = Math.floor(x + (to.x / len) * r), dz = Math.floor(z + (to.z / len) * r);
    if (dusty(dx, dz) >= 0 && spin(dx, dz, true)) return true;
  }
  return false;
}
export function weedsNear({ location }) {
  let n = 0;
  for (let i = 0; i < 12 && n < 5; i++) if (loosen(location.x, location.z, true)) n++;
  return n > 0;
}
