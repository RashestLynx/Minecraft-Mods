import { world, system, BlockPermutation, BlockVolume } from "@minecraft/server";

/**
 * How the moon is shaped: bright highlands, dark flat seas, craters on craters, all under a few blocks of dust.
 * There is only one moon, so it is the same in every world. Java's space/MoonLand.java counts exactly the same way.
 * The game makes an empty world here, so the ground is written around whoever comes, chunk by chunk.
 */
export const MOON = "ls:moon";
/** Craters of one size: how far apart, the smallest and the largest, and how many of the places have one. */
const CRATERS = [[260, 40, 100, 0.7], [96, 13, 36, 0.75], [36, 4.5, 13, 0.7], [15, 2, 4.5, 0.45]];

function hash(x, z, s) {
  let h = (Math.imul(x, 374761393) + Math.imul(z, 668265263) + Math.imul(s, 1274126177)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return h ^ (h >>> 16);
}
const rnd = (x, z, s) => (hash(x, z, s) & 0x7fffffff) / 2147483648;

function noise(x, z, s) {
  const a = Math.floor(x), b = Math.floor(z);
  let u = x - a, v = z - b;
  u = u * u * (3 - 2 * u);
  v = v * v * (3 - 2 * v);
  const p = rnd(a, b, s) + (rnd(a + 1, b, s) - rnd(a, b, s)) * u, q = rnd(a, b + 1, s) + (rnd(a + 1, b + 1, s) - rnd(a, b + 1, s)) * u;
  return p + (q - p) * v;
}

/** 0 in the highlands, 1 in a sea of dark dust. */
function sea(x, z) {
  const n = noise(x / 420, z / 420, 1) * 0.8 + noise(x / 130, z / 130, 2) * 0.2;
  return Math.max(0, Math.min(1, (n - 0.5) / 0.08));
}

/** The first free block. */
export function height(x, z) {
  const s = sea(x, z);
  let h = 74 + (1 - s) * (14 + noise(x / 75, z / 75, 3) * 12 + noise(x / 28, z / 28, 4) * 4) + s * noise(x / 90, z / 90, 5) * 3 + noise(x / 9, z / 9, 6) * 0.9;
  for (let k = 0; k < 4; k++) {
    const c = CRATERS[k], a = Math.floor(x / c[0]), b = Math.floor(z / c[0]);
    for (let i = a - 1; i <= a + 1; i++) for (let j = b - 1; j <= b + 1; j++) {
      if (rnd(i, j, 20 + k) >= c[3] * (k < 2 ? 1 - s * 0.6 : 1)) continue;
      const r = c[1] + (c[2] - c[1]) * rnd(i, j, 30 + k) ** 2, x0 = (i + 0.3 + 0.4 * rnd(i, j, 40 + k)) * c[0], z0 = (j + 0.3 + 0.4 * rnd(i, j, 50 + k)) * c[0];
      const d = Math.hypot(x + 0.5 - x0, z + 0.5 - z0) / r, deep = r * (k === 0 ? 0.24 : 0.3), rim = deep * 0.28;
      if (d >= 1.6) continue;
      if (d >= 1) h += rim * ((1.6 - d) / 0.6) ** 2;
      else {
        h += Math.max(-deep * 0.8, -deep * (1 - d * d)) + rim * d * d * d * d;
        if (k === 0 && d < 0.2) h += deep * 0.45 * (1 - d / 0.2);
      }
    }
  }
  return Math.floor(Math.max(8, Math.min(180, h)));
}

const icy = (x, z, h) => h < 66 && noise(x / 7, z / 7, 7) > (h < 58 ? 0.55 : 0.72);
function vein(cx, cy, cz) {
  const r = rnd((Math.imul(cx, 31) + cy) | 0, (Math.imul(cz, 31) - cy) | 0, 60);
  return r < 0.06 ? 1 : r < 0.13 ? 2 : r < 0.21 ? 3 : r < 0.27 ? 4 : r < (cy < 5 ? 0.33 : 0.29) ? 5 : 0;
}

// ---------------------------------------------------------------- writing it

/** Chunks around somebody that get ground, and milliseconds a tick for it. */
const FAR = 12, SPENDS = 12;
const done = new Set(), key = (cx, cz) => cx + "," + cz;
const RING = [];
for (let x = -FAR; x <= FAR; x++) for (let z = -FAR; z <= FAR; z++) if (Math.hypot(x, z) <= FAR) RING.push([x, z]);
RING.sort((a, b) => Math.hypot(...a) - Math.hypot(...b));
let blocks;
const moon = () => world.getDimension(MOON);

function* write(dim, cx, cz) {
  blocks ??= ["bedrock", "ls:moon_rock", "ls:moon_dust", "ls:dark_moon_dust", "ls:moon_ice", "ls:moon_titanium_ore", "ls:moon_iron_ore", "ls:moon_aluminum_ore", "ls:moon_silicon_ore"].map((n) => BlockPermutation.resolve(n));
  const [BED, ROCK, DUST, DARK, ICE, ...ORES] = blocks, x0 = cx * 16, z0 = cz * 16, hs = [], tops = [];
  const fill = (x1, y1, z1, x2, y2, z2, what) => y2 >= y1 && dim.fillBlocks(new BlockVolume({ x: x1, y: y1, z: z1 }, { x: x2, y: y2, z: z2 }), what);
  let low = 999;
  for (let x = 0; x < 16; x++) {
    for (let z = 0; z < 16; z++) {
      const h = height(x0 + x, z0 + z);
      low = Math.min(low, h);
      hs.push(h);
      tops.push((icy(x0 + x, z0 + z, h) ? 2 : 0) + (sea(x0 + x, z0 + z) > 0.4 + 0.3 * rnd(x0 + x, z0 + z, 8) ? 1 : 0));
    }
    if (x % 4 === 3) yield;
  }
  fill(x0, 1, z0, x0 + 15, low - 4, z0 + 15, ROCK);
  yield;
  for (let x = 0; x < 16; x++) {
    for (let z = 0, z2; z < 16; z = z2) {
      const h = hs[x * 16 + z], t = tops[x * 16 + z], dust = t & 1 ? DARK : DUST;
      for (z2 = z + 1; z2 < 16 && hs[x * 16 + z2] === h && tops[x * 16 + z2] === t; ) z2++;
      fill(x0 + x, low - 3, z0 + z, x0 + x, h - 4, z0 + z2 - 1, ROCK);
      fill(x0 + x, h - 3, z0 + z, x0 + x, h - (t & 2 ? 3 : 1), z0 + z2 - 1, dust);
      if (t & 2) fill(x0 + x, h - 2, z0 + z, x0 + x, h - 1, z0 + z2 - 1, ICE);
    }
    if (x % 4 === 3) yield;
  }
  for (let i = 0; i < 2; i++) for (let j = 0; j < 2; j++) for (let cy = 0; cy < 12; cy++) {
    const ax = cx * 2 + i, az = cz * 2 + j, kind = vein(ax, cy, az);
    if (!kind) continue;
    const r = 1.2 + rnd(ax, az, 70 + cy), mx = 2.5 + 3 * rnd(ax, az, 90 + cy), my = 2.5 + 3 * rnd(ax, az, 110 + cy), mz = 2.5 + 3 * rnd(ax, az, 130 + cy), what = kind === 5 ? ICE : ORES[kind - 1];
    for (let x = 0; x < 8; x++) for (let y = 0; y < 8; y++) for (let z = 0; z < 8; z++) {
      if ((x - mx) ** 2 + (y - my) ** 2 * 1.6 + (z - mz) ** 2 > r * r) continue;
      const by = cy * 8 + y;
      if (by >= 1 && by <= hs[(i * 8 + x) * 16 + j * 8 + z] - 4) dim.setBlockPermutation({ x: ax * 8 + x, y: by, z: az * 8 + z }, what);
    }
  }
  yield;
  if (rnd(cx, cz, 9) < 0.3) {
    const x = 4 + Math.floor(8 * rnd(cx, cz, 10)), z = 4 + Math.floor(8 * rnd(cx, cz, 11)), h = height(x0 + x, z0 + z), r = 1 + 1.4 * rnd(cx, cz, 12);
    for (let i = -2; i <= 2; i++) for (let k = -2; k <= 2; k++) for (let j = -1; j <= 2; j++) if (i * i + j * j + k * k <= r * r) dim.setBlockPermutation({ x: x0 + x + i, y: h + j, z: z0 + z + k }, ROCK);
  }
  // The bottom comes last: where it is, the ground above it is whole, and what people changed there stays.
  fill(x0, 0, z0, x0 + 15, 0, z0 + 15, BED);
}

/** Whether the ground there stands. */
export function ready(x, z) {
  return done.has(key(x >> 4, z >> 4));
}

let job, at;

/** What is farther away than the game itself keeps loaded, but not than one can see: it is called for piece by piece. */
const AREA = "ls_moon_ground", WIDE = 2;
let area;
async function call(cx, cz) {
  const m = world.tickingAreaManager;
  area = { cx, cz, since: system.currentTick, there: false };
  try {
    if (m.hasTickingArea(AREA)) m.removeTickingArea(AREA);
    await m.createTickingArea(AREA, { dimension: moon(), from: { x: (cx - WIDE) * 16, y: 0, z: (cz - WIDE) * 16 }, to: { x: (cx + WIDE) * 16 + 15, y: 1, z: (cz + WIDE) * 16 + 15 } });
    if (area) area.there = true;
  } catch (e) {
    /* there are too many already; near by it works without */
    area = { broken: true };
  }
}
export function rest() {
  if (!area || area.broken) return;
  if (world.tickingAreaManager.hasTickingArea(AREA)) world.tickingAreaManager.removeTickingArea(AREA);
  area = undefined;
}

function next(people) {
  const dim = moon();
  let far;
  for (const [dx, dz] of RING) for (const p of people) {
    const cx = (Math.floor(p.location.x) >> 4) + dx, cz = (Math.floor(p.location.z) >> 4) + dz, k = key(cx, cz);
    if (done.has(k)) continue;
    const o = { x: cx * 16, y: 0, z: cz * 16 };
    if (!dim.isChunkLoaded(o)) {
      far ??= [cx, cz];
      continue;
    }
    if (dim.getBlock(o)?.typeId === "minecraft:bedrock") {
      done.add(k);
      continue;
    }
    at = k;
    return write(dim, cx, cz);
  }
  // Everything that is loaded is written.
  if (!far) rest();
  else if (!area || (!area.broken && (area.there || system.currentTick - area.since > 200))) call(far[0], far[1]);
}

export function tick(people) {
  if (!people.length) return rest();
  const until = Date.now() + SPENDS;
  let idle = false;
  while (Date.now() < until && !idle) {
    if (!job) {
      // With everything around written there is little to look for.
      if (at === undefined && system.currentTick % 20) return;
      at = undefined;
      job = next(people);
      idle = !job;
      continue;
    }
    try {
      if (job.next().done) {
        done.add(at);
        job = undefined;
      }
    } catch (e) {
      // It went away meanwhile. It is written anew when somebody comes back.
      job = undefined;
      at = undefined;
      return;
    }
  }
}
