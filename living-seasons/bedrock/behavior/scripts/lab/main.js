import * as W from "../world.js";
import { tooCold } from "../winter.js";
import * as Nukes from "./nukes.js";
import * as Radiation from "./radiation.js";
import { chart } from "./elements.js";
import { read } from "./handbook.js";

/** The laboratory: what its blocks and the useful things out of it do. */
export function register(blocks, items) {
  blocks.registerCustomComponent("ls:nuke", { onPlayerInteract: ({ player, block }) => void (player && Nukes.used(player, block).catch((e) => console.warn(`Living Seasons: ${e}`))) });
  blocks.registerCustomComponent("ls:periodic_table", { onPlayerInteract: ({ player }) => player && chart(player) });
  items.registerCustomComponent("ls:fertilizer", { onUseOn: ({ source, block }) => fertilize(source, block) });
}

export const start = Nukes.start;
export function tick() {
  Nukes.tick();
  Radiation.tick();
}

export function placed(player, block) {
  if (block.typeId === "ls:gas_well" && block.y >= 0) player?.onScreenDisplay.setActionBar("There is no helium up here. Build the Gas Well below height 0.");
}

function pay(player, id) {
  if (player.getGameMode() === "Creative") return;
  const c = player.getComponent("minecraft:inventory").container, i = player.selectedSlotIndex, s = c.getItem(i);
  if (s?.typeId !== id) return;
  if (s.amount > 1) {
    s.amount--;
    c.setItem(i, s);
  } else c.setItem(i, undefined);
}

export function used(player, item) {
  const id = item?.typeId;
  if (id === "ls:chemistry_handbook") return read(player);
  if (id === "ls:medicine") {
    for (const bad of ["poison", "fatal_poison", "wither", "nausea", "hunger", "weakness"]) player.removeEffect(bad);
    Radiation.heal(player, 50);
    player.dimension.playSound("random.drink", player.location, { volume: 0.6, pitch: 1.2 });
    return pay(player, id);
  }
  if (id !== "ls:dry_ice") return;
  const hit = player.getBlockFromViewDirection({ maxDistance: 6, includeLiquidBlocks: true, includePassableBlocks: true });
  if (!hit) return;
  chill(player.dimension, hit.block);
  pay(player, id);
}

const FIRES = new Set(["minecraft:fire", "minecraft:soul_fire", W.FIRE]);
/** Puts out fires, and freezes water you can walk on for a while. */
export function chill(dim, { x, y, z }) {
  for (let dx = -5; dx <= 5; dx++) for (let dy = -5; dy <= 5; dy++) for (let dz = -5; dz <= 5; dz++) {
    const d = dx * dx + dy * dy + dz * dz;
    if (d > 25) continue;
    const b = dim.getBlock({ x: x + dx, y: y + dy, z: z + dz });
    if (!b) continue;
    if (FIRES.has(b.typeId)) b.setType("minecraft:air");
    else if (d <= 16 && b.typeId === "minecraft:water" && b.permutation.getState("liquid_depth") === 0 && b.above()?.isAir) b.setType("minecraft:frosted_ice");
  }
  const at = { x: x + 0.5, y: y + 1, z: z + 0.5 };
  dim.playSound("random.fizz", at, { volume: 0.7, pitch: 0.7 });
  for (let i = 0; i < 6; i++) dim.spawnParticle("ls:snow_puff", { x: at.x + Math.random() * 4 - 2, y: at.y, z: at.z + Math.random() * 4 - 2 });
}

/** Nine plants at once. On grass it is grass that sprouts. */
function fertilize(player, block) {
  if (tooCold(block, "minecraft:bone_meal")) return player.onScreenDisplay.setActionBar("The ground is frozen. Nothing grows until spring.");
  if (spread(block) || (block.above() && spread(block.above()))) pay(player, "ls:fertilizer");
}

function spread(block) {
  const dim = block.dimension, meadow = block.typeId === W.GRASS;
  let any = false;
  for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) {
    const b = dim.getBlock({ x: block.x + dx, y: block.y, z: block.z + dz });
    if (!b || !(meadow ? sprout(b) : grow(b))) continue;
    any = true;
    dim.spawnParticle("minecraft:crop_growth_emitter", b.center());
  }
  if (any) dim.playSound("item.bone_meal.use", block.center());
  return any;
}

function grow(b) {
  const now = b.permutation.getState("growth"), berries = b.typeId === "minecraft:sweet_berry_bush", top = berries ? 3 : 7;
  if (now === undefined || now >= top || !(berries || /wheat|carrots|potatoes|beetroot|_stem$|torchflower_crop|pitcher_crop/.test(b.typeId))) return false;
  const next = Math.min(top, now + (berries ? 1 : 2 + Math.floor(Math.random() * 4)));
  try {
    b.setPermutation(b.permutation.withState("growth", next));
  } catch (e) {
    // Some have fewer stages.
    return false;
  }
  return true;
}

function sprout(b) {
  const up = b.above();
  if (b.typeId !== W.GRASS || !up?.isAir || Math.random() < 0.3) return false;
  up.setType(Math.random() < 0.8 ? "minecraft:short_grass" : Math.random() < 0.5 ? "minecraft:dandelion" : "minecraft:poppy");
  return true;
}
