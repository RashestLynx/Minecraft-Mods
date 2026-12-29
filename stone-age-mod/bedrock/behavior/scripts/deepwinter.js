import { system, BlockPermutation } from "@minecraft/server";
import { later } from "./later.js";
import * as W from "./world.js";
import * as Camp from "./workers/camp.js";
import { WORDS } from "./campwords.js";

/** Holes in the ice to fish through, and houses of snow that keep people warm. */
const OPEN = 24000, SNOW = new Set(["minecraft:snow", "minecraft:packed_ice"]);
const holes = new Map();

/** Whether somebody keeps the water open here. */
export function hole(x, z) {
  const until = holes.get(W.key(x, z));
  if (until === undefined) return false;
  if (system.currentTick < until) return true;
  holes.delete(W.key(x, z));
  return false;
}

/** Through the ice, down to the water. */
export function chop(b) {
  const { x, y, z } = b, up = b.dimension.id === "minecraft:overworld", under = b.below(), water = b.typeId === W.THIN || !!under?.isLiquid || (up && !!W.recall(x, y, z));
  if (up) W.drop(x, y, z);
  b.setPermutation(BlockPermutation.resolve(water ? "minecraft:water" : "minecraft:air"));
  b.dimension.playSound("random.glass", b.center(), { pitch: 0.8 });
  if (!up) return;
  for (let i = 0; i < 6; i++) W.puff("ls:ice_shard", x + Math.random(), y + 1.1, z + Math.random());
  if (water) holes.set(W.key(x, z), system.currentTick + OPEN);
  W.forget(x, z);
}

/** An axe on ice. Whether the click was ours. */
export function used({ player: p, block, itemStack: s, isFirstEvent }) {
  if (!s || (block.typeId !== "minecraft:ice" && block.typeId !== W.THIN) || !(s.hasTag("minecraft:is_axe") || /_axe$/.test(s.typeId))) return false;
  if (isFirstEvent === false) return true;
  const at = block.location, dim = block.dimension, id = s.typeId;
  later(0, () => {
    const b = p.isValid && dim.getBlock(at);
    if (!b || (b.typeId !== "minecraft:ice" && b.typeId !== W.THIN)) return;
    chop(b);
    wear(p, id);
  });
  return true;
}

export function wear(p, id) {
  if (p.getGameMode() === "Creative") return;
  const bag = p.getComponent("minecraft:inventory").container, s = bag.getItem(p.selectedSlotIndex), d = s?.typeId === id && s.getComponent("minecraft:durability");
  if (!d) return;
  if (d.damage + 1 >= d.maxDurability) {
    bag.setItem(p.selectedSlotIndex, undefined);
    p.playSound("random.break");
  } else {
    d.damage++;
    bag.setItem(p.selectedSlotIndex, s);
  }
}

/** Inside walls and under a roof of snow. One way out may stay open. */
export function snug(p) {
  const h = p.getHeadLocation(), x = Math.floor(h.x), y = Math.floor(h.y), z = Math.floor(h.z), snow = (dx, dy, dz) => SNOW.has(W.typeAt(x + dx, y + dy, z + dz));
  if (p.dimension.id !== "minecraft:overworld" || ![1, 2, 3].some((i) => snow(0, i, 0))) return false;
  return W.SIDES.filter(([dx, dz]) => [1, 2, 3, 4].some((i) => snow(dx * i, 0, dz * i))).length >= 3;
}

/** Builds a round house of snow around the middle, open on one side. */
export function build(dim, mid, [ox, oz]) {
  const put = (x, y, z, snow) => dim.getBlock({ x: mid.x + x, y: mid.y + y, z: mid.z + z })?.setType(snow ? "minecraft:snow" : "minecraft:air");
  for (let x = -2; x <= 2; x++) for (let z = -2; z <= 2; z++) {
    const edge = Math.abs(x) === 2 || Math.abs(z) === 2, way = x === ox * 2 && z === oz * 2;
    if (Math.abs(x) + Math.abs(z) === 4) continue;
    for (let y = 0; y < 2; y++) put(x, y, z, edge && !way);
    put(x, 2, z, !edge || way);
    const under = dim.getBlock({ x: mid.x + x, y: mid.y - 1, z: mid.z + z });
    if (under?.isAir || under?.isLiquid) put(x, -1, z, true);
  }
  dim.playSound("dig.snow", mid, { volume: 1.5, pitch: 0.8 });
  if (dim.id === "minecraft:overworld") W.forgetNear(mid.x, mid.z, 4);
}

export function use(p, block) {
  const { mid, door } = Camp.spot(p, block, 3), no = block.dimension.id === "minecraft:nether" ? "melts" : Camp.fits(block.dimension, mid) ? undefined : "no_room";
  if (no) return p.onScreenDisplay.setActionBar(WORDS.camp[no]), false;
  build(block.dimension, mid, door);
  return true;
}
