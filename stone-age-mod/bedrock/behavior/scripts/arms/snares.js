import { system, EntityDamageCause, MolangVariableMap } from "@minecraft/server";
import * as Bombs from "./bombs.js";
import * as Down from "./down.js";
import * as Gear from "./gear.js";
import { hangs } from "./traps.js";
import { hand, pay, say } from "./hands.js";

/** The claymore, the charge for doors, and the mortar. */
const WAY = { north: { x: 0, y: 0, z: -1 }, south: { x: 0, y: 0, z: 1 }, west: { x: -1, y: 0, z: 0 }, east: { x: 1, y: 0, z: 0 }, up: { x: 0, y: 1, z: 0 }, down: { x: 0, y: -1, z: 0 } };
const mid = (b, y = 0.5) => ({ x: b.x + 0.5, y: b.y + y, z: b.z + 0.5 });
const to = (b, v, n, up = 0) => b.dimension.getBlock({ x: b.x + v.x * n, y: b.y + v.y * n + up, z: b.z + v.z * n });
const set = (b, k, v) => b.setPermutation(b.permutation.withState(k, v));
const tame = (e) => e.hasComponent("minecraft:is_tamed");

export function register(blocks) {
  blocks.registerCustomComponent("ls:claymore", { onTick: ({ block: b }) => b.isAir || hangs(b) || claymore(b) });
  blocks.registerCustomComponent("ls:c4_door_charge", { onTick: ({ block: b }) => b.isAir || charge(b), onPlayerInteract: ({ block: b, player }) => light(b, player) });
  blocks.registerCustomComponent("ls:mortar", { onPlayerInteract: ({ block: b, player }) => mortar(b, player) });
}

// ------------------------------------------------------------------ the claymore

const SEES = 4, REACHES = 9;
/** Who stands in front of it, up to that far, with nothing between. */
function before(b, v, far) {
  const eye = mid(b);
  return b.dimension.getEntities({ location: eye, maxDistance: far + 1 }).filter((e) => {
    if (!e.getComponent("minecraft:health") || Bombs.isOurs(e)) return false;
    const x = e.location.x - eye.x, z = e.location.z - eye.z, ahead = x * v.x + z * v.z, side = Math.hypot(x - v.x * ahead, z - v.z * ahead);
    if (ahead < 0.1 || ahead > far || side > 0.8 + ahead * 0.6 || e.location.y > b.y + 2.5 || e.getHeadLocation().y < b.y - 1) return false;
    return Bombs.sees(b.dimension, eye, e.getHeadLocation()) || Bombs.sees(b.dimension, eye, { ...e.location, y: e.location.y + 0.4 });
  });
}

function claymore(b) {
  const n = b.permutation.getState("ls:wait"), v = WAY[b.permutation.getState("minecraft:cardinal_direction")], dim = b.dimension;
  if (n < 10) {
    set(b, "ls:wait", n + 1);
    if (n === 9) dim.playSound("random.click", mid(b), { volume: 0.6, pitch: 1.6 });
    return;
  }
  const minds = (e) => !e.isSneaking && !tame(e) && (!Down.isPlayer(e) || ["Survival", "Adventure"].includes(e.getGameMode()));
  if (!before(b, v, SEES).some(minds)) return;
  const at = mid(b), hit = before(b, v, REACHES);
  b.setType("minecraft:air");
  // Loud, and with fire, but no block and nobody behind it feels it.
  dim.playSound("random.explode", at, { volume: 3, pitch: 1.2 });
  // The sparks want to know where to fly.
  const flies = new MolangVariableMap();
  flies.setVector3("variable.direction", { x: v.x, y: 0.3, z: v.z });
  for (let i = 0; i < 40; i++) {
    const d = Math.random() * 6, w = d * 0.5;
    try {
      dim.spawnParticle(i % 2 ? "minecraft:basic_smoke_particle" : "minecraft:basic_crit_particle", { x: at.x + v.x * d + (Math.random() - 0.5) * w * Math.abs(v.z), y: at.y + Math.random() * d * 0.25, z: at.z + v.z * d + (Math.random() - 0.5) * w * Math.abs(v.x) }, flies);
    } catch (e) {
      // Outside the loaded world.
    }
  }
  for (const e of hit) {
    if (Gear.shield(e, at)) continue;
    e.applyDamage(Gear.bullet(e, 24 * (1 - (0.6 * Math.hypot(e.location.x - at.x, e.location.z - at.z)) / REACHES)), { cause: EntityDamageCause.entityExplosion });
    try {
      e.applyKnockback({ x: v.x * 0.8, z: v.z * 0.8 }, 0.25);
    } catch (x) {
      // Not everything can be pushed.
    }
  }
}

// ------------------------------------------------------------------ the charge for doors

/** What it does not get through. */
const HARD = /bedrock|obsidian|barrier|command|structure_|jigsaw|end_portal|reinforced|netherite|ancient_debris|^minecraft:(border_block|allow|deny|end_gateway|enchanting_table|respawn_anchor|ender_chest|anvil|chipped_anvil|damaged_anvil)$|^ls:.*(steel|tungsten).*block/;

function light(b, p) {
  if (b.permutation.getState("ls:left") > 0) return;
  set(b, "ls:left", 4);
  b.dimension.playSound("note.pling", mid(b), { volume: 1.5, pitch: 1.2 });
  if (p) say(p, "§c4 seconds! Get away");
  // The clock of the block may be about to strike, so it has one of its own.
  const { dimension: dim, location: at } = b, id = b.typeId;
  for (let i = 1; i <= 4; i++) system.runTimeout(() => {
    let q;
    try {
      q = dim.getBlock(at);
    } catch (e) {
      // Asleep.
    }
    if (q?.typeId !== id || q.permutation.getState("ls:left") !== 5 - i) return;
    if (i === 4) return blow(q);
    set(q, "ls:left", 4 - i);
    dim.playSound("note.pling", mid(q), { volume: 1.5, pitch: 1.2 + i * 0.2 });
  }, i * 20);
}

function charge(b) {
  const on = to(b, WAY[b.permutation.getState("minecraft:block_face")], -1);
  if (on?.isAir) b.dimension.runCommand(`setblock ${b.x} ${b.y} ${b.z} air destroy`);
}

function blow(b) {
  const face = b.permutation.getState("minecraft:block_face"), v = WAY[face], dim = b.dimension, at = mid(b), below = b.below();
  b.setType("minecraft:air");
  // As high as a door: downward if there is wall as well, or else upward.
  const other = v.y ? [] : [below && (below.isAir || below.isLiquid || !solid(below)) ? -1 : 1];
  for (const up of [0, ...other]) for (let i = 1; i <= 3; i++) {
    const q = to(b, v, -i, up);
    if (!q || HARD.test(q.typeId)) break;
    // Through the wall, and not into what is behind it.
    if (q.isAir) {
      if (up === 0 || i > 1) break;
      continue;
    }
    dim.runCommand(`setblock ${q.x} ${q.y} ${q.z} air destroy`);
  }
  dim.playSound("random.explode", at, { volume: 3, pitch: 1.1 });
  try {
    dim.spawnParticle("minecraft:large_explosion", at);
  } catch (e) {
    // Outside the loaded world.
  }
  for (const e of dim.getEntities({ location: at, maxDistance: 4 })) {
    if (e.getComponent("minecraft:health") && !Bombs.isOurs(e)) e.applyDamage(10 * (1 - Math.hypot(e.location.x - at.x, e.location.y + 0.9 - at.y, e.location.z - at.z) / 6), { cause: EntityDamageCause.entityExplosion });
  }
}
const solid = (b) => b.isSolid ?? !b.isAir;

// ------------------------------------------------------------------ the mortar

const STEEP = (68 * Math.PI) / 180, HIGH = 1.4;
const fired = new Map();
/** Whoever has just fired one does not throw the bomb by hand as well. */
export const busy = (p) => system.currentTick - (fired.get(p.id) ?? -99) < 8 || p.getBlockFromViewDirection({ maxDistance: 6 })?.block.typeId === "ls:mortar";

/** How hard it has to throw to get that far, found by trying: the air slows a bomb down on its way. */
export function power(far) {
  let low = 0.2, high = 6;
  for (let i = 0; i < 40; i++) {
    const v = (low + high) / 2;
    let x = 0, y = HIGH, vx = Math.cos(STEEP) * v, vy = Math.sin(STEEP) * v;
    while (y > 0 || vy > 0) {
      x += vx;
      y += vy;
      vx *= 0.99;
      vy = vy * 0.99 - 0.05;
    }
    if (x < far) low = v;
    else high = v;
  }
  return (low + high) / 2;
}

function mortar(b, p) {
  if (!p) return;
  const id = hand(p)?.typeId, far = b.permutation.getState("ls:far"), t = system.currentTick;
  if (!Bombs.isThrown(id) || id === "ls:throwing_knife") {
    const n = ((far - 1 + (p.isSneaking ? 5 : 1)) % 6) + 1;
    set(b, "ls:far", n);
    b.dimension.playSound("random.click", mid(b), { volume: 0.6, pitch: 1 + n * 0.1 });
    return say(p, `Set to ${n * 10} blocks`);
  }
  if (t - (fired.get(p.id) ?? -99) < 40) return;
  fired.set(p.id, t);
  const v = WAY[b.permutation.getState("minecraft:cardinal_direction")], hard = power(far * 10), flat = Math.cos(STEEP) * hard;
  Bombs.lob(p, b.dimension, mid(b, HIGH), { x: v.x * flat, y: Math.sin(STEEP) * hard, z: v.z * flat }, id);
  pay(p, id);
}
