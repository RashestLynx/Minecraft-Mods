import { world, system, EquipmentSlot } from "@minecraft/server";
import { later } from "./later.js";

/**
 * The game lets no ordinary torch into the left hand. Sneaking and using one puts it there, so the right hand is free for
 * something else. Its light and its warmth come from warmth.js, which looks at both hands.
 */
const TORCH = /^(minecraft:(torch|soul_torch|copper_torch)|ls:hand_torch)$/;
/** Seconds between two looks at who still has to be told, and how often they are. */
const TIPS = 3, EVERY = 40;
/** Until when what somebody holds down does nothing more. */
const busy = new Map();
const told = new Map();

const hands = (p) => p.getComponent("minecraft:equippable");
const idIn = (p, slot) => hands(p)?.getEquipment(slot)?.typeId ?? "";
export const leftTorch = (p) => TORCH.test(idIn(p, EquipmentSlot.Offhand));

function give(p, item) {
  if (!item) return;
  // Taken off again it is an ordinary torch.
  const back = item.typeId === "ls:hand_torch" ? new item.constructor("minecraft:torch", item.amount) : item;
  const rest = p.getComponent("minecraft:inventory")?.container?.addItem(back);
  if (rest) p.dimension.spawnItem(rest, p.location);
}

/** One torch goes over. What was in the left hand comes back into the pockets. */
export function toLeft(p) {
  const worn = hands(p), held = worn?.getEquipment(EquipmentSlot.Mainhand);
  if (!held || !TORCH.test(held.typeId)) return false;
  const had = worn.getEquipment(EquipmentSlot.Offhand), one = held.clone();
  one.amount = 1;
  const put = (item) => {
    try {
      worn.setEquipment(EquipmentSlot.Offhand, item);
    } catch (e) {
      return false;
    }
    return idIn(p, EquipmentSlot.Offhand) === item.typeId;
  };
  // Where the game does not take it, ours looks just the same.
  if (!put(one) && !(held.typeId === "minecraft:torch" && put(new held.constructor("ls:hand_torch", 1)))) {
    worn.setEquipment(EquipmentSlot.Offhand, had);
    return false;
  }
  if (p.getGameMode() !== "Creative") {
    if (held.amount > 1) {
      held.amount--;
      worn.setEquipment(EquipmentSlot.Mainhand, held);
    } else worn.setEquipment(EquipmentSlot.Mainhand, undefined);
  }
  give(p, had);
  p.playSound("armor.equip_generic");
  p.onScreenDisplay.setActionBar("The torch is in your left hand. Sneak and use a torch at the sky to put it away");
  p.setDynamicProperty("ls:left_tip", TIPS);
  return true;
}

function away(p) {
  const worn = hands(p), had = worn.getEquipment(EquipmentSlot.Offhand);
  worn.setEquipment(EquipmentSlot.Offhand, undefined);
  if (p.getGameMode() !== "Creative") give(p, had);
  p.playSound("armor.equip_generic");
}

/** A torch used on a block while sneaking. With one in the left hand already it is put down as always. */
export function used({ player, itemStack }) {
  if (!player.isSneaking || !TORCH.test(itemStack?.typeId ?? "")) return false;
  if ((busy.get(player.id) ?? 0) > system.currentTick) return true;
  if (leftTorch(player)) return false;
  busy.set(player.id, system.currentTick + 10);
  later(0, () => player.isValid && toLeft(player));
  return true;
}

/** And one used in the air. */
export function usedInAir({ source: player, itemStack }) {
  if (player?.typeId !== "minecraft:player" || !player.isSneaking || !TORCH.test(itemStack?.typeId ?? "") || (busy.get(player.id) ?? 0) > system.currentTick) return;
  if (player.getBlockFromViewDirection({ maxDistance: 7 })) return;
  busy.set(player.id, system.currentTick + 10);
  if (leftTorch(player)) away(player);
  else toLeft(player);
}

/** Says how it is done, the first few times somebody takes a torch in the hand. */
export function tick() {
  if (system.currentTick % EVERY) return;
  for (const p of world.getAllPlayers()) {
    const holds = TORCH.test(idIn(p, EquipmentSlot.Mainhand)), was = told.get(p.id);
    told.set(p.id, holds);
    if (!holds || was || leftTorch(p)) continue;
    const n = p.getDynamicProperty("ls:left_tip") ?? 0;
    if (n >= TIPS) continue;
    p.setDynamicProperty("ls:left_tip", n + 1);
    p.onScreenDisplay.setActionBar("Sneak and use the torch to hold it in your left hand");
  }
}
