import { world, EquipmentSlot } from "@minecraft/server";
import { BELONGS } from "./agelocks.js";
import { AGES } from "./agelist.js";
import { config } from "./config.js";
import { later } from "./later.js";

/**
 * The ages are climbed one after the other: what belongs to a later one does not work before. Only where the ages are
 * played, and never in Creative.
 */
export const ORDER = ["stone", "bronze", "iron", "steel", "electric", "modern", "atomic"];
const belongs = new Map(Object.entries(BELONGS).flatMap(([age, ids]) => ids.split(" ").map((id) => [id, ORDER.indexOf(age)])));
const ARMOR = [EquipmentSlot.Head, EquipmentSlot.Chest, EquipmentSlot.Legs, EquipmentSlot.Feet];
/** How far everybody is, 0 is the Stone Age. */
const far = new Map();

export const ageOf = (id) => belongs.get(id) ?? 0;
export function of(p) {
  if (!far.has(p.id)) {
    const have = new Set(String(p.getDynamicProperty("ls:ages") ?? "").split(" "));
    let n = 0;
    while (n + 1 < ORDER.length && have.has(ORDER[n + 1])) n++;
    far.set(p.id, n);
  }
  return far.get(p.id);
}
/** Something new was reached. */
export const forget = (p) => far.delete(p.id);

const played = (p) => config.stoneAge && p?.typeId === "minecraft:player" && p.isValid && p.getGameMode() !== "Creative" && p.getGameMode() !== "Spectator";
export const locked = (p, id) => !!id && ageOf(id) > 0 && played(p) && ageOf(id) > of(p);

/** Whether this is held back, and says so. */
export function stops(p, id) {
  if (!locked(p, id)) return false;
  const next = AGES[ORDER[of(p) + 1]];
  later(0, () => p.isValid && p.onScreenDisplay.setActionBar(`This belongs to the ${AGES[ORDER[ageOf(id)]][0]}. Next: ${next[1]}`));
  return true;
}
const hand = (p) => p.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Mainhand)?.typeId;

/** Off with what they may not wear yet. */
export function look(p) {
  const q = p.getComponent("minecraft:equippable"), c = p.getComponent("minecraft:inventory")?.container;
  for (const slot of ARMOR) {
    const worn = q?.getEquipment(slot);
    if (!worn || !stops(p, worn.typeId)) continue;
    q.setEquipment(slot, undefined);
    const left = c.addItem(worn);
    if (left) p.dimension.spawnItem(left, p.location);
  }
}

export function start() {
  const { beforeEvents: B, afterEvents: A } = world;
  B.itemUse.subscribe((e) => {
    if (stops(e.source, e.itemStack?.typeId)) e.cancel = true;
  });
  B.playerBreakBlock.subscribe((e) => {
    if (stops(e.player, e.itemStack?.typeId)) e.cancel = true;
  });
  B.entityHurt.subscribe((e) => {
    const by = e.damageSource.damagingEntity;
    if (by?.isValid && by.typeId === "minecraft:player" && e.damageSource.cause === "entityAttack" && stops(by, hand(by))) e.cancel = true;
  });
  A.playerLeave.subscribe(({ playerId }) => far.delete(playerId));
}
