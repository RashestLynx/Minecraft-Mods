import { system } from "@minecraft/server";
import { BREEDS, mayBreed } from "../survive.js";
import { count, move, store, slots, lid } from "./chests.js";

/** Feeds two of a kind from the chest, as long as it is their time of the year and there is room. */
const AROUND = 12, TALL = 4, FULL_PEN = 16, REST = 6000;
const resting = new Map();

const rests = (a) => (resting.get(a.id) ?? 0) > system.currentTick;

export function find(me) {
  const { e, dim, home, bag, chest } = me;
  if (resting.size > 500) for (const [id, t] of resting) if (t <= system.currentTick) resting.delete(id);
  const herds = new Map();
  for (const a of dim.getEntities({ location: home, maxDistance: AROUND * 1.5 })) {
    const { x, y, z } = a.location;
    if (!BREEDS[a.typeId] || Math.abs(x - home.x) > AROUND || Math.abs(z - home.z) > AROUND || Math.abs(y - home.y) > TALL) continue;
    herds.set(a.typeId, [...(herds.get(a.typeId) ?? []), a]);
  }
  let why = herds.size ? "idle" : "no_animals";
  for (const [type, herd] of herds) {
    if (herd.length >= FULL_PEN) {
      why = "crowded";
      continue;
    }
    const pair = two(herd.filter((a) => !a.getComponent("minecraft:is_baby") && !rests(a)));
    if (!pair) continue;
    if (!mayBreed(pair[0])) {
      why = "not_season";
      continue;
    }
    const food = (id) => BREEDS[type].has(id);
    if (enough(bag, food)) return { at: pair[0].location, who: pair[0], act: () => feed(dim, pair, bag, food) };
    if (!enough(chest.get(), food)) {
      why = "no_feed";
      continue;
    }
    return { at: chest.at, act() {
      const c = chest.get(), one = c && enough(c, food);
      if (one) move(c, bag, (id) => id === one, 2);
      lid(dim, chest.at);
    } };
  }
  return bag.emptySlotsCount < bag.size ? store(me) : why;
}

/** Something there are two of. */
function enough(c, food) {
  for (const [, s] of slots(c)) if (food(s.typeId) && count(c, (id) => id === s.typeId) >= 2) return s.typeId;
}

function two(all) {
  for (const a of all) for (const b of all) if (a.id !== b.id && Math.hypot(a.location.x - b.location.x, a.location.y - b.location.y, a.location.z - b.location.z) < 8) return [a, b];
}

/** Scripts cannot put animals in the mood, so the young one is simply born, and both rest as long as they always do. */
export function feed(dim, [a, b], bag, food) {
  if (!a.isValid || !b.isValid || !mayBreed(a)) return;
  const one = enough(bag, food);
  if (!one) return;
  let left = 2;
  for (const [i, s] of slots(bag)) {
    if (s.typeId !== one || left <= 0) continue;
    const n = Math.min(left, s.amount);
    left -= n;
    if (s.amount > n) {
      s.amount -= n;
      bag.setItem(i, s);
    } else bag.setItem(i, undefined);
  }
  for (const x of [a, b]) {
    resting.set(x.id, system.currentTick + REST);
    const p = x.location;
    for (let i = 0; i < 4; i++) dim.spawnParticle("minecraft:heart_particle", { x: p.x + Math.random() - 0.5, y: p.y + 1 + Math.random() * 0.5, z: p.z + Math.random() - 0.5 });
  }
  dim.playSound("random.eat", a.location, { volume: 0.6 });
  dim.spawnEntity(a.typeId, a.location, { spawnEvent: "minecraft:entity_born" });
}
