import { EquipmentSlot } from "@minecraft/server";

/** What somebody holds, uses up and wears out. */
export const free = (p) => p.getGameMode() === "Creative";
export const say = (p, text) => p.onScreenDisplay.setActionBar(text);
export const add = (a, v, n) => ({ x: a.x + v.x * n, y: a.y + v.y * n, z: a.z + v.z * n });
export const hand = (p) => p.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Mainhand);
const put = (p, item) => p.getComponent("minecraft:equippable").setEquipment(EquipmentSlot.Mainhand, item);
const pockets = (p) => p.getComponent("minecraft:inventory").container;

/** One less of what is in the hand. */
export function pay(p, id, always = false) {
  const s = hand(p);
  if (s?.typeId !== id || (free(p) && !always)) return;
  if (s.amount > 1) {
    s.amount--;
    put(p, s);
  } else put(p, undefined);
}

/** Takes so many of a thing out of the pockets, or nothing at all. */
export function take(p, id, n) {
  const c = pockets(p);
  for (let i = 0; i < c.size; i++) {
    const s = c.getItem(i);
    if (s?.typeId !== id || s.amount < n) continue;
    if (s.amount === n) c.setItem(i, undefined);
    else {
      s.amount -= n;
      c.setItem(i, s);
    }
    return true;
  }
  return false;
}

export function give(p, item) {
  if (!hand(p)) return put(p, item);
  const rest = pockets(p).addItem(item);
  if (rest) p.dimension.spawnItem(rest, p.location);
}

/** Wears out what is in the hand, until it breaks. */
export function wear(p, n) {
  const s = hand(p), d = s?.getComponent("minecraft:durability");
  if (!d || free(p)) return;
  if (d.damage + n >= d.maxDurability) {
    put(p, undefined);
    return void p.dimension.playSound("random.break", p.location);
  }
  d.damage += n;
  put(p, s);
}
