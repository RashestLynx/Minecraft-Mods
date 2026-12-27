import { BlockPermutation, BlockVolume } from "@minecraft/server";
import * as B from "./blocks.js";
import { needsPaint } from "./sim.js";

/** Turns moisture into blocks. Bedrock gives add-ons no way to change a biome, so here a biome is what grows there. */
export const NONE = -999;
const TOP = 319, SNOW_LINE = 70, MAX_LOGS = 400;
const litter = { includeTypes: ["minecraft:leaf_litter"] };
/** What hangs on a tree or lies on it. It goes first, or it would drop as items. */
const hanging = { includeTypes: ["minecraft:vine", "minecraft:cocoa", "minecraft:bee_nest", "minecraft:snow_layer"] };
let dim, perms, wild, plantFilter, soilFilter;

export function setup(dimension) {
  dim = dimension;
  B.load();
  plantFilter = { includeTypes: B.PLANTS };
  soilFilter = { includeTypes: [...B.SOIL, ...B.SUBSOIL] };
  wild = { excludeTypes: B.wildAround() };
  const p = (id, states) => BlockPermutation.resolve("minecraft:" + id, states);
  perms = {
    stone: p("stone"), andesite: p("andesite"), sand: p("sand"), sandstone: p("sandstone"), grass: p("grass_block"), dirt: p("dirt"), snow: p("snow"),
    cactus: p("cactus"), deadbush: p("deadbush"), short_grass: p("short_grass"), fern: p("fern"), poppy: p("poppy"), dandelion: p("dandelion"),
    cornflower: p("cornflower"), melon: p("melon_block"),
    tall_grass: [p("tall_grass", { upper_block_bit: false }), p("tall_grass", { upper_block_bit: true })],
    large_fern: [p("large_fern", { upper_block_bit: false }), p("large_fern", { upper_block_bit: true })],
  };
}

const box = (x0, y0, z0, x1, y1, z1) => new BlockVolume({ x: x0, y: y0, z: z0 }, { x: x1, y: y1, z: z1 });
const clear = (volume, filter) => dim.fillBlocks(volume, B.AIR, { blockFilter: filter, ignoreChunkBoundErrors: true });
const typeAt = (x, y, z) => dim.getBlock({ x, y, z })?.typeId;

// ---------------------------------------------------------------- reading the land

/**
 * The first block from the sky that isn't a plant or part of a tree. Walking down is quicker than asking the game to
 * skip a hundred kinds of block.
 */
export function surface(x, z) {
  let b = dim.getBlockBelow({ x, y: TOP, z }, { includeLiquidBlocks: true, includePassableBlocks: true, maxDistance: 384 });
  while (b && B.seeThrough.has(b.typeId)) b = b.below();
  return b;
}

/** Reads the real shape of a loaded chunk into its patch. */
export function sample(cx, cz, p) {
  p.ground = new Int16Array(256);
  p.water = 0;
  for (let x = 0; x < 16; x++) {
    for (let z = 0; z < 16; z++) {
      const b = surface(cx * 16 + x, cz * 16 + z), id = b?.typeId;
      p.ground[(z << 4) | x] = b && B.ground.has(id) ? b.y : NONE;
      if ((x & 3) !== 2 || (z & 3) !== 2) continue;
      const i = ((z >> 2) << 2) | (x >> 2);
      p.height[i] = b?.y ?? 62;
      if (!b || B.water.has(id)) {
        p.water |= 1 << i;
        p.moisture[i] = 0;
      }
    }
  }
}

/** One look per chunk, for land that is only being scouted for the weather. */
export function glance(cx, cz, p) {
  const b = surface(cx * 16 + 8, cz * 16 + 8);
  p.water = !b || B.water.has(b.typeId) ? 0xffff : 0;
  p.height.fill(b?.y ?? 62);
}

// ---------------------------------------------------------------- deleting what grows

/**
 * Strips a chunk to bare rock. Its neighbours have to be loaded, because trees cross borders. `wild` says whether a
 * neighbour hasn't been stripped yet, so its trees may go too.
 */
export function strip(cx, cz, p, isWild) {
  const [low, high] = span(p, 0, 0, 16);
  if (low === undefined) return;
  const x0 = cx * 16, z0 = cz * 16;
  fellTrees(x0, z0, 16, low, high, isWild);
  for (let dx = 0; dx < 16; dx += 4) {
    for (let dz = 0; dz < 16; dz += 4) {
      const [bottom, top] = span(p, dx, dz, 4);
      if (bottom === undefined) continue;
      let whole = true;
      for (let n = 0; n < 16; n++) if (p.ground[((dz + (n >> 2)) << 4) | (dx + (n & 3))] === NONE) whole = false;
      if (whole) clean(x0 + dx, z0 + dz, 4, bottom, top);
      // Water or something built in this cell, so every column is done by its own height.
      else for (let n = 0; n < 16; n++) {
        const x = dx + (n & 3), z = dz + (n >> 2), y = p.ground[(z << 4) | x];
        if (y !== NONE) clean(x0 + x, z0 + z, 1, y, y);
      }
    }
  }
  for (let x = 0; x < 16; x++) for (let z = 0; z < 16; z++) {
    const y = p.ground[(z << 4) | x], what = rock(x0 + x, z0 + z);
    if (y !== NONE && what !== perms.stone && typeAt(x0 + x, y, z0 + z) === "minecraft:stone") dim.setBlockPermutation({ x: x0 + x, y, z: z0 + z }, what);
  }
}

/** Takes everything growing off a square of columns and turns its soil to stone. */
function clean(x, z, size, bottom, top) {
  const up = box(x, bottom + 1, z, x + size - 1, Math.min(TOP, top + 45), z + size - 1);
  clear(up, plantFilter);
  clear(up, B.WILD_FILTER);
  dim.fillBlocks(box(x, bottom - 14, z, x + size - 1, top, z + size - 1), perms.stone, { blockFilter: soilFilter, ignoreChunkBoundErrors: true });
}

/** Lowest and highest ground in a square of columns. */
function span(p, dx, dz, size) {
  let low, high;
  for (let z = dz; z < dz + size; z++) {
    for (let x = dx; x < dx + size; x++) {
      const y = p.ground[(z << 4) | x];
      if (y === NONE) continue;
      if (low === undefined || y < low) low = y;
      if (high === undefined || y > high) high = y;
    }
  }
  return [low, high];
}

function rock(x, z) {
  const n = Math.sin(x * 0.11 + Math.sin(z * 0.07) * 2) + Math.sin(z * 0.13 + Math.sin(x * 0.05) * 2);
  return n > 1.35 ? perms.andesite : perms.stone;
}

/**
 * Fells every tree with a log above this square. A tree that touches anything built is left alone, and so is the build.
 * With `isWild`, trees just outside go too, as their crowns reach in.
 */
function fellTrees(x0, z0, size, low, high, isWild) {
  const reach = isWild ? 5 : 0;
  const inside = (l) => {
    if (l.x >= x0 && l.x < x0 + size && l.z >= z0 && l.z < z0 + size) return true;
    return reach && l.x >= x0 - reach && l.x < x0 + size + reach && l.z >= z0 - reach && l.z < z0 + size + reach && isWild(l.x >> 4, l.z >> 4);
  };
  const top = Math.min(TOP, high + 45), only = { includeTypes: B.LOGS };
  // Most squares have no logs at all, and asking that is cheap.
  if (!dim.containsBlock(box(x0 - reach, low, z0 - reach, x0 + size - 1 + reach, top, z0 + size - 1 + reach), only, true)) return;
  const found = new Map(), id = (x, y, z) => ((x - x0 + 64) * 256 + z - z0 + 64) * 512 + y + 64;
  for (const l of dim.getBlocks(box(x0 - 12, low - 8, z0 - 12, x0 + size + 11, top, z0 + size + 11), only, true).getBlockLocationIterator())
    found.set(id(l.x, l.y, l.z), { x: l.x, y: l.y, z: l.z });
  // Decide first and fell after, because felling one tree takes leaves off the next.
  const doomed = [];
  for (const first of [...found.values()]) {
    if (!inside(first) || first.seen) continue;
    first.seen = true;
    const tree = [first];
    for (let n = 0; n < tree.length; n++) {
      const l = tree[n];
      for (let a = -1; a <= 1; a++) for (let b = -1; b <= 1; b++) for (let c = -1; c <= 1; c++) {
        const next = found.get(id(l.x + a, l.y + b, l.z + c));
        if (!next || next.seen) continue;
        next.seen = true;
        tree.push(next);
      }
    }
    if (tree.length > MAX_LOGS || isWall(tree, id)) continue;
    const lo = { x: Infinity, y: Infinity, z: Infinity }, hi = { x: -Infinity, y: -Infinity, z: -Infinity };
    for (const l of tree) for (const a of ["x", "y", "z"]) {
      lo[a] = Math.min(lo[a], l[a]);
      hi[a] = Math.max(hi[a], l[a]);
    }
    const around = (r) => box(lo.x - r, lo.y - 1, lo.z - r, hi.x + r, Math.min(TOP, hi.y + r), hi.z + r);
    // A fallen tree: a short row of logs lying on the ground, or the stump next to it.
    const fallen = lo.y === hi.y && tree.length <= 10 && (lo.x === hi.x || lo.z === hi.z);
    // A dead tree: a bare trunk with its leaves lying around it.
    const dead = tree.length <= 10 && lo.x === hi.x && lo.z === hi.z && dim.containsBlock(around(1), litter, true);
    if ((fallen || dead || dim.containsBlock(around(2), B.WILD_FILTER, true)) && !touchesBuild(tree)) doomed.push({ tree, around, lo, hi });
  }
  for (const { tree, around, lo, hi } of doomed) {
    clear(box(lo.x - 5, lo.y, lo.z - 5, hi.x + 5, Math.min(TOP, hi.y + 6), hi.z + 5), hanging);
    // From the top down, along with any litter or mushrooms lying on it.
    for (const l of tree.sort((a, b) => b.y - a.y)) {
      if (B.plants.has(typeAt(l.x, l.y + 1, l.z))) dim.setBlockType({ x: l.x, y: l.y + 1, z: l.z }, B.AIR);
      dim.setBlockType(l, B.AIR);
    }
    clear(around(tree.length > 40 ? 5 : 3), B.WILD_FILTER);
  }
}

const touchesBuild = (tree) => tree.some((l) => dim.containsBlock(box(l.x - 1, l.y, l.z - 1, l.x + 1, l.y + 1, l.z + 1), wild, true));

/** Is there a solid sheet of logs in it, 4 wide and 3 high? Trees don't grow walls. */
function isWall(tree, id) {
  if (tree.length < 12) return false;
  const has = new Set(tree.map((l) => id(l.x, l.y, l.z)));
  return tree.some((l) => [[1, 0], [0, 1]].some(([a, b]) => {
    for (let i = 0; i < 12; i++) if (!has.has(id(l.x + a * (i % 4), l.y + Math.floor(i / 4), l.z + b * (i % 4)))) return false;
    return true;
  }));
}

// ---------------------------------------------------------------- growing

/** 0 none, 1 acacia, 2 oak and birch, 3 jungle. Trees are replanted only when this changes. */
const treeKind = (m) => (m < 3 ? 0 : m < 5 ? 1 : m < 7 ? 2 : 3);

export function paint(cx, cz, p, seaLevel) {
  for (let i = 0; i < 16; i++) {
    if (!needsPaint(p, i)) continue;
    const m = p.moisture[i], before = p.painted[i], dx = (i & 3) * 4, dz = (i >> 2) * 4;
    const x0 = cx * 16 + dx, z0 = cz * 16 + dz, snowy = p.height[i] >= seaLevel + SNOW_LINE, change = treeKind(m) !== treeKind(before);
    const [low, high] = span(p, dx, dz, 4);
    if (low !== undefined) {
      if (before >= 3 && (change || snowy)) fellTrees(x0, z0, 4, low, high);
      for (let x = 0; x < 4; x++) for (let z = 0; z < 4; z++) paintColumn(x0 + x, z0 + z, m, p, seaLevel);
      if (change && !snowy) plantTree(x0, z0, m, p);
    }
    p.painted[i] = m;
  }
}

function paintColumn(x, z, m, p, seaLevel) {
  const at = ((z & 15) << 4) | (x & 15);
  let y = p.ground[at];
  if (y === NONE) return;
  let now = typeAt(x, y, z), above = typeAt(x, y + 1, z);
  if (!B.ground.has(now) || (above !== B.AIR && !B.plants.has(above) && !B.logs.has(above))) {
    // Somebody dug or built here since the last look.
    const b = surface(x, z);
    y = p.ground[at] = b && B.ground.has(b.typeId) ? b.y : NONE;
    if (y === NONE) return;
    now = b.typeId;
    above = typeAt(x, y + 1, z);
  }
  // Under a trunk or a leaf hedge nothing changes until the tree goes.
  if (B.logs.has(above)) return;
  const [a, b, c] = noise(x, z);
  let top, under;
  if (m >= 1 && y >= seaLevel + SNOW_LINE + Math.floor(a * 8)) [top, under] = [perms.snow, rock(x, z)];
  else if (m === 0 || (m === 1 && a > 0.8)) top = under = rock(x, z);
  else if (m === 1 || (m === 2 && a > 0.65) || (m === 3 && a > 0.92)) [top, under] = [perms.sand, perms.sandstone];
  else [top, under] = [perms.grass, perms.dirt];
  const below = typeAt(x, y - 1, z);
  // Sand over a cave would fall in.
  if (top === perms.sand && !B.ground.has(below) && !B.subsoil.has(below)) top = under = rock(x, z);
  // From the top down, so half a tall plant is never left to drop something.
  if (B.plants.has(above)) for (let up = 5; up >= 1; up--) if (B.plants.has(typeAt(x, y + up, z))) dim.setBlockType({ x, y: y + up, z }, B.AIR);
  if (now !== top.type.id) dim.setBlockPermutation({ x, y, z }, top);
  for (let depth = 1; depth <= 2; depth++) {
    const id = depth === 1 ? below : typeAt(x, y - 2, z);
    if (id !== under.type.id && (B.ground.has(id) || B.subsoil.has(id))) dim.setBlockPermutation({ x, y: y - depth, z }, under);
  }
  if (typeAt(x, y + 1, z) === B.AIR) plant(x, y + 1, z, top, m, b, c);
}

function plant(x, y, z, soil, m, b, c) {
  let what;
  if (soil === perms.sand) {
    if (b < 0.015) return cactus(x, y, z, 1 + Math.floor(c * 3));
    if (b < 0.04) what = perms.deadbush;
  } else if (soil === perms.grass) {
    if (b < 0.1 + 0.03 * m) what = m >= 7 && c < 0.5 ? perms.fern : perms.short_grass;
    else if (b > 0.93) what = m >= 7 ? perms.large_fern : perms.tall_grass;
    else if (m >= 4 && b > 0.91) what = c < 0.35 ? perms.poppy : c < 0.7 ? perms.dandelion : perms.cornflower;
    else if (m === 8 && b > 0.908) what = perms.melon;
  }
  if (!what) return;
  if (!Array.isArray(what)) dim.setBlockPermutation({ x, y, z }, what);
  else if (typeAt(x, y + 1, z) === B.AIR) {
    dim.setBlockPermutation({ x, y, z }, what[0]);
    dim.setBlockPermutation({ x, y: y + 1, z }, what[1]);
  }
}

function cactus(x, y, z, height) {
  for (let up = 0; up < height; up++) {
    for (const [a, b] of [[0, 0], [1, 0], [-1, 0], [0, 1], [0, -1]]) if (typeAt(x + a, y + up, z + b) !== B.AIR) return;
    dim.setBlockPermutation({ x, y: y + up, z }, perms.cactus);
  }
}

const CHANCE = [0, 0.05, 0.3, 0.75];
function plantTree(x0, z0, m, p) {
  const kind = treeKind(m), int = (n) => Math.floor(Math.random() * n);
  if (!kind || Math.random() >= CHANCE[kind]) return;
  const x = x0 + int(4), z = z0 + int(4), y = p.ground[((z & 15) << 4) | (x & 15)];
  if (y === NONE || typeAt(x, y, z) !== "minecraft:grass_block") return;
  const r = int(10);
  const tree = kind === 1 ? "savanna_tree" : kind === 2 ? (r < 2 ? "birch_tree" : "oak_tree") : r === 0 ? "mega_jungle_tree" : r < 5 ? "jungle_tree" : "jungle_bush";
  // A tree would push its leaves and trunk into a hedge or a roof, so none grow next to anything built.
  const wide = r === 0 && kind === 3 ? 8 : 5, room = box(x - wide, y + 1, z - wide, x + wide, Math.min(TOP, y + 20), z + wide);
  if (dim.containsBlock(room, wild, true) || dim.containsBlock(room, B.PLACED_FILTER, true)) return;
  for (let up = 2; up >= 1; up--) if (B.plants.has(typeAt(x, y + up, z))) dim.setBlockType({ x, y: y + up, z }, B.AIR);
  dim.placeFeature(`minecraft:${tree}_feature`, { x, y: y + 1, z });
}

/** Three numbers that are always the same for a column, so rising moisture only adds green and never reshuffles it. */
function noise(x, z) {
  let h = Math.imul(x, 0x9e3779b1) ^ Math.imul(z, 0xc2b2ae3d);
  const next = () => {
    h = Math.imul(h ^ (h >>> 15), 0x85ebca6b);
    h = Math.imul(h ^ (h >>> 13), 0xc2b2ae35);
    h ^= h >>> 16;
    return (h >>> 0) / 4294967296;
  };
  return [next(), next(), next()];
}
