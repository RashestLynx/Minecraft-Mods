import { world, system, BlockVolume, EntityDamageCause, MolangVariableMap } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { config } from "../config.js";
import * as W from "../world.js";
import { later } from "../later.js";

/** A crater that opens from the middle outward, scorched land around it, and radiation for three days. */
/** Name, how wide, and whether it leaves every block as it is. */
export const BOMBS = { "ls:nuke": ["Nuke", 24], "ls:hydrogen_bomb": ["Hydrogen Bomb", 40], "ls:mini_nuke": ["Mini Nuke", 12], "ls:neutron_bomb": ["Neutron Bomb", 24, true], "ls:giant_nuke": ["Giant Nuke", 80] };
const TIMERS = [30, 60, 120], ARMED = "ls:armed";
/** Seconds played until the radiation is gone. */
export const FADES = 3600;
/** So much further than the crater the heat reaches, and the blast and the radiation. */
const SCORCH = 1.7, REACH = 2;
/** Columns of blocks dug in one tick at most, and how many milliseconds that may take. */
const DIG = 120, MS = 8;
const RUNNING = "ls:bombs", BLASTS = "ls:blasts";
/** Bombs that count down: {d, x, y, z, t}, t in ticks. Blasts: {d, x, y, z, r, left, dug, breaks, wait}. wait: chunks that were asleep. */
let bombs = [], blasts = [];
const columns = new Map();
const HARD = ["minecraft:bedrock", "minecraft:barrier", "minecraft:end_portal", "minecraft:end_portal_frame", "minecraft:portal", "minecraft:command_block", "minecraft:structure_block", "minecraft:light_block"];
const SOFT = /leaves|glass|flower|tulip|sapling|vine|snow_layer|carpet|torch|web$/;

export function start() {
  const read = (k) => {
    try {
      return JSON.parse(world.getDynamicProperty(k) ?? "[]");
    } catch (e) {
      return [];
    }
  };
  bombs = read(RUNNING);
  blasts = read(BLASTS);
}

const keep = (k, all) => world.setDynamicProperty(k, all.length ? JSON.stringify(all) : undefined);
const save = () => {
  keep(RUNNING, bombs);
  keep(BLASTS, blasts);
};

function at(dim, p) {
  try {
    return dim.getBlock(p);
  } catch (e) {
    return undefined;
  }
}

/** Every column within reach of a blast this wide, the closest first. */
function around(r) {
  if (columns.has(r)) return columns.get(r);
  const far = Math.ceil(r * SCORCH), all = [];
  for (let x = -far; x <= far; x++) for (let z = -far; z <= far; z++) if (x * x + z * z <= far * far) all.push([x, z]);
  all.sort((a, b) => a[0] * a[0] + a[1] * a[1] - b[0] * b[0] - b[1] * b[1]);
  columns.set(r, all);
  return all;
}

/** How radioactive a place is, 0 to 1. */
export function fallout(dim, { x, y, z }) {
  let most = 0;
  for (const b of blasts) {
    if (b.d !== dim.id) continue;
    const d = Math.hypot(b.x + 0.5 - x, b.y + 0.5 - y, b.z + 0.5 - z) / (b.r * REACH);
    if (d < 1) most = Math.max(most, (1 - d) * (b.left / FADES));
  }
  return most;
}

const find = (block) => bombs.find((b) => b.d === block.dimension.id && b.x === block.x && b.y === block.y && b.z === block.z);

/** Using one asks how long the timer should be, or offers to stop it. */
export async function used(player, block) {
  const [name] = BOMBS[block.typeId], now = find(block);
  const f = new ActionFormData().title(name);
  if (now) f.body(`${Math.ceil(now.t / 20)} seconds left. RUN!`).button("Defuse it").button("Leave it");
  else {
    f.body(`How long until it goes off?\n\nIt reaches ${BOMBS[block.typeId][1] * REACH} blocks.${BOMBS[block.typeId][2] ? " It breaks no blocks." : config.nukesBreakLand ? "" : " It will not break any blocks (see /seasons)."}\n`);
    for (const t of TIMERS) f.button(`${t} seconds`);
    f.button("Cancel");
  }
  const { selection } = await f.show(player);
  if (selection === undefined || !block.isValid || !BOMBS[block.typeId]) return;
  if (now) {
    if (selection === 0) arm(block, 0);
  } else if (TIMERS[selection] && !find(block)) arm(block, TIMERS[selection]);
}

/** Starts the clock, or stops it with 0. */
export function arm(block, seconds) {
  bombs = bombs.filter((b) => b !== find(block));
  if (seconds) bombs.push({ d: block.dimension.id, x: block.x, y: block.y, z: block.z, t: seconds * 20 });
  block.setPermutation(block.permutation.withState(ARMED, seconds > 0));
  block.dimension.playSound("random.click", block.center(), { volume: 0.6, pitch: seconds ? 1.3 : 0.8 });
  if (!seconds) near(block.dimension, block.center(), 128, (p) => p.onScreenDisplay.setActionBar("Defused."));
  save();
}

function near(dim, mid, far, run) {
  for (const p of world.getPlayers()) {
    if (p.dimension.id !== dim.id) continue;
    const d = Math.hypot(p.location.x - mid.x, p.location.y - mid.y, p.location.z - mid.z);
    if (d < far) run(p, d);
  }
}

/** Every tick. */
export function tick() {
  if (bombs.length) for (const b of [...bombs]) count(b);
  if (!blasts.length) return;
  const until = Date.now() + MS;
  for (const b of blasts) if (b.breaks && b.dug < around(b.r).length) {
    const all = around(b.r), dim = world.getDimension(b.d);
    for (let n = 0; n < DIG && b.dug < all.length && (n < 10 || Date.now() < until); n++) {
      const [x, z] = all[b.dug++];
      if (dig(dim, b, x, z)) continue;
      const c = [(b.x + x) >> 4, (b.z + z) >> 4];
      if (!(b.wait ??= []).some((o) => o[0] === c[0] && o[1] === c[1])) b.wait.push(c);
    }
    if (b.dug >= all.length) save();
    break;
  }
  if (system.currentTick % 4 === 0) for (const b of blasts) if (b.wait?.length && b.dug >= around(b.r).length && rest(b)) break;
  if (system.currentTick % 20) return;
  for (const b of blasts) b.left--;
  const had = blasts.length;
  blasts = blasts.filter((b) => b.left > 0);
  if (blasts.length !== had || system.currentTick % 600 === 0) save();
}

function count(b) {
  const dim = world.getDimension(b.d), block = at(dim, b);
  // Nobody near: it waits.
  if (!block) return;
  if (!BOMBS[block.typeId]) {
    bombs = bombs.filter((o) => o !== b);
    return save();
  }
  b.t--;
  const mid = block.center(), [name, r, clean] = BOMBS[block.typeId];
  if (b.t <= 0) {
    bombs = bombs.filter((o) => o !== b);
    block.setType("minecraft:air");
    return detonate(dim, block.location, r, !clean);
  }
  // The beeps come closer and closer together.
  if (b.t % (b.t > 200 ? 20 : b.t > 60 ? 10 : 4) === 0) dim.playSound("note.pling", mid, { volume: 3, pitch: b.t > 200 ? 1.2 : 1.7 });
  if (b.t % 20) return;
  near(dim, mid, 128, (p) => p.onScreenDisplay.setActionBar(`${name}: ${b.t / 20}`));
  if (b.t % 100 === 0) save();
}

export function detonate(dim, { x, y, z }, r, breaks = true) {
  const mid = { x: x + 0.5, y: y + 0.5, z: z + 0.5 };
  hurt(dim, mid, r, breaks);
  blasts.push({ d: dim.id, x, y, z, r, left: FADES, dug: 0, breaks: breaks && config.nukesBreakLand });
  save();
  const v = new MolangVariableMap();
  v.setFloat("variable.r", r);
  near(dim, mid, 400, (p, d) => {
    for (const n of ["ball", "ring", "stem", "cap"]) {
      try {
        p.spawnParticle(`ls:nuke_${n}`, mid, v);
      } catch (e) {
        // Too far to see it.
      }
    }
    const to = p.getViewDirection(), head = p.getHeadLocation(), look = d ? (to.x * (mid.x - head.x) + to.y * (mid.y - head.y) + to.z * (mid.z - head.z)) / d : 1;
    if (d < 250) p.camera.fade({ fadeColor: { red: 1, green: 0.97, blue: 0.9 }, fadeTime: { fadeInTime: 0, holdTime: look > 0.3 ? 0.2 : 0, fadeOutTime: 1 } });
    // Sound takes its time.
    later(1 + Math.floor(d / 17), () => {
      if (!p.isValid) return;
      const volume = Math.min(1, Math.max(0.25, 1.4 - d / 300));
      p.playSound("random.explode", { volume, pitch: 0.5 });
      p.playSound("ambient.weather.thunder", { volume, pitch: 0.5 });
      if (d < r * 5) p.runCommand(`camerashake add @s ${Math.max(0.1, 0.6 - d / (r * 9)).toFixed(2)} 1.5 positional`);
    });
  });
}

function hurt(dim, mid, r, breaks) {
  const reach = r * REACH;
  for (const e of dim.getEntities({ location: mid, maxDistance: reach })) {
    if (!e.isValid) continue;
    const l = e.location, d = Math.hypot(l.x - mid.x, l.y - mid.y, l.z - mid.z) / reach;
    if (d >= 1) continue;
    // What lies around, and what machines and fridges keep inside. Without a crater those stay as they are.
    if (e.typeId === "minecraft:item" || e.matches({ families: ["lf_store"] }) || e.typeId.startsWith("ls:bag_")) {
      if (breaks && d < 0.5 && (config.nukesBreakLand || e.typeId === "minecraft:item")) e.remove();
      continue;
    }
    const power = 1 - d, head = e.getHeadLocation(), way = { x: head.x - mid.x, y: head.y - mid.y, z: head.z - mid.z };
    const len = Math.hypot(way.x, way.y, way.z) || 1;
    let safe = false;
    try {
      const wall = dim.getBlockFromRay(mid, way, { maxDistance: len, includeLiquidBlocks: false, includePassableBlocks: false });
      safe = !!wall && Math.hypot(wall.block.x + 0.5 - mid.x, wall.block.y + 0.5 - mid.y, wall.block.z + 0.5 - mid.z) < len - 1;
    } catch (x) {
      // Over land that is asleep.
    }
    e.applyDamage(250 * power ** 3 * (safe ? 0.4 : 1), { cause: EntityDamageCause.blockExplosion });
    if (!e.isValid) continue;
    try {
      const flat = Math.hypot(way.x, way.z) || 1;
      e.applyKnockback({ x: (way.x / flat) * power * 3, z: (way.z / flat) * power * 3 }, power * 1.2);
      if (!safe && breaks) e.setOnFire(Math.ceil(8 * power), true);
    } catch (x) {
      // Not everything can be pushed.
    }
  }
}

/** Digs one of the chunks that were asleep when it went off, once somebody has come near it. */
function rest(b) {
  const dim = world.getDimension(b.d), far = Math.ceil(b.r * SCORCH);
  for (let n = Math.min(20, b.wait.length); n > 0; n--) {
    const [cx, cz] = b.wait.shift();
    let awake = true;
    for (let i = 0; i < 256 && awake; i++) {
      const dx = cx * 16 + (i & 15) - b.x, dz = cz * 16 + (i >> 4) - b.z;
      if (dx * dx + dz * dz <= far * far) awake = dig(dim, b, dx, dz);
    }
    if (!awake) {
      b.wait.push([cx, cz]);
      continue;
    }
    save();
    return true;
  }
  return false;
}

/** False if that land is asleep. */
function dig(dim, b, dx, dz) {
  if (!at(dim, { x: b.x + dx, y: b.y, z: b.z + dz })) return false;
  try {
    column(dim, b, dx, dz);
    return true;
  } catch (e) {
    if (/unloaded/i.test(`${e?.name} ${e}`)) return false;
    throw e;
  }
}

function column(dim, b, dx, dz) {
  const x = b.x + dx, z = b.z + dz, top = dim.getBlockBelow({ x, y: Math.min(dim.heightRange.max, b.y + Math.round(b.r * 1.5) + 1), z }, { includeLiquidBlocks: true, includePassableBlocks: true });
  if (!top) return;
  const over = dim.id === "minecraft:overworld", d = Math.hypot(dx, dz) / b.r + (Math.random() - 0.5) * 0.06, high = top.y;
  if (over) W.forget(x, z);
  if (d >= 1) return scorch(dim, x, high, z, b.y - b.r, 1 - (d - 1) / (SCORCH - 1), over);
  const low = Math.max(dim.heightRange.min + 1, b.y - Math.round(b.r * 0.5 * (1 - d * d)) - Math.floor(Math.random() * 2));
  if (high >= low) {
    // A lake stays a lake, only deeper.
    const lake = W.isWater(top.typeId), fill = lake ? "minecraft:water" : "minecraft:air";
    dim.fillBlocks(new BlockVolume({ x, y: low, z }, { x, y: high, z }), fill, { blockFilter: { excludeTypes: lake ? [...HARD, "minecraft:water", "minecraft:flowing_water", "minecraft:air"] : [...HARD, "minecraft:air"] }, ignoreChunkBoundErrors: true });
    const floor = at(dim, { x, y: low - 1, z });
    if (floor && !floor.isAir && !floor.isLiquid && !HARD.includes(floor.typeId) && Math.random() < 0.67) {
      const r = Math.random() * 20;
      floor.setType(r < 1 && d < 0.6 ? "minecraft:magma" : r < 9 ? "minecraft:blackstone" : r < 14 ? "minecraft:tuff" : "minecraft:gravel");
    }
    if (!lake && Math.random() < 0.025) burn(dim, { x, y: low, z });
  }
}

/** Leaves and grass burn away, glass bursts. The closer, the more of it. */
function scorch(dim, x, high, z, low, heat, over) {
  for (let y = high; y >= low; y--) {
    const b = at(dim, { x, y, z });
    if (!b) return;
    const t = b.typeId;
    if (b.isAir) continue;
    if (W.isPlant(t) || W.isLoose(t) || W.isLeaf(t) || SOFT.test(t)) {
      if (Math.random() < heat * 1.4) b.setType("minecraft:air");
      continue;
    }
    if (W.isLog(t)) {
      if (Math.random() < heat * 0.15) burn(dim, { x: x + (Math.random() < 0.5 ? 1 : -1), y, z });
      continue;
    }
    if ((t === W.GRASS || t === W.DRY || t === W.FROZEN || /^minecraft:(dirt|podzol|coarse_dirt|mycelium|farmland|grass_path)/.test(t)) && Math.random() < heat * 1.2) {
      b.setType(over ? W.BURNED : "minecraft:coarse_dirt");
      if (Math.random() < heat * 0.08) burn(dim, { x, y: y + 1, z });
    }
    return;
  }
}

function burn(dim, p) {
  const b = at(dim, p);
  if (b?.isAir) b.setType("minecraft:fire");
}

/** For the tests, and for whoever wants to know. */
export const state = () => ({ bombs, blasts });
