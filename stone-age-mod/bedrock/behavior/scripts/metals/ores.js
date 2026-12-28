import { ItemStack } from "@minecraft/server";
import { HARD } from "./table.js";

/** Packs cannot say which tool a block needs to drop something, so what ores and blocks of metal drop is handed out here. */
const MINE = /^ls:(deepslate_)?(\w+)_(ore|block)$/;
const STONE = ["stone", "copper", "iron", "diamond", "netherite"], IRON = ["iron", "diamond", "netherite"];

function level(tool, name) {
  return tool?.getComponent("minecraft:enchantable")?.getEnchantment(name)?.level ?? 0;
}

/** Like the game's own ores: with fortune there is a chance of up to that many times more. */
function lumps(luck) {
  return Math.max(1, Math.floor(Math.random() * (luck + 2)));
}

export function mined(player, block, perm, tool) {
  const id = perm.type.id, [, , name, kind] = MINE.exec(id) ?? [];
  if (!name || player.getGameMode() === "Creative") return;
  const tiers = kind === "ore" && HARD.has(name) ? IRON : STONE;
  if (!tool?.hasTag("minecraft:is_pickaxe") || !tiers.some((t) => tool.hasTag(`minecraft:${t}_tier`))) return;
  // The game itself hands out the whole block for silk touch.
  if (level(tool, "silk_touch")) return;
  block.dimension.spawnItem(kind === "ore" ? new ItemStack(`ls:raw_${name}`, lumps(level(tool, "fortune"))) : new ItemStack(id), block.center());
}

export function blownUp(block, perm) {
  const id = perm.type.id, [, , name, kind] = MINE.exec(id) ?? [];
  if (name && Math.random() < 0.33) block.dimension.spawnItem(new ItemStack(kind === "ore" ? `ls:raw_${name}` : id), block.center());
}
