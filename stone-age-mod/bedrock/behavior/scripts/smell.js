import { foodIn } from "./workers/chests.js";

/** What hyenas smell: raw meat and fish from the farthest, any other food from less far. 0 is nothing. */
export const FOOD = 1, RAW = 2;
const MEAT = new Set(["minecraft:beef", "minecraft:porkchop", "minecraft:mutton", "minecraft:chicken", "minecraft:rabbit", "minecraft:cod", "minecraft:salmon", "minecraft:tropical_fish", "minecraft:pufferfish", "deermod:venison", "ls:game_meat"]);
/** Food that no worker would eat. */
const ODD = new Set(["minecraft:rotten_flesh", "minecraft:spider_eye", "minecraft:poisonous_potato", "minecraft:chorus_fruit", "minecraft:suspicious_stew"]);

/** A full bag has it written on it. */
const smellOf = (item) => (!item ? 0 : /^ls:\w+_(bag|backpack)_full$/.test(item.typeId) ? item.getDynamicProperty("ls:smell") ?? 0 : MEAT.has(item.typeId) ? RAW : ODD.has(item.typeId) || foodIn(item) > 0 ? FOOD : 0);

/** The strongest smell in a container. `other` tells it of a thing that holds more things. */
export function smellIn(c, other = () => 0) {
  let far = 0;
  for (let i = 0; i < (c?.size ?? 0) && far < RAW; i++) {
    const item = c.getItem(i);
    if (item) far = Math.max(far, smellOf(item), other(item));
  }
  return far;
}
