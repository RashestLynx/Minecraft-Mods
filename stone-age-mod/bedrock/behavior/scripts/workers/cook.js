import { cooks, shopping, burns, fuelOf } from "../furniture/stove.js";
import { blocks, count, move, store, slots, lid, inside } from "./chests.js";

/** Carries food and fuel from the chest to the stove, and what is done back again. */
const NEAR = 10, STOVE = "lf:stove", LOADING = "ls:loading";

function stoveOf({ dim, home, skipped }) {
  let best;
  for (const at of blocks(dim, home, NEAR, NEAR, [STOVE])) {
    const d = Math.hypot(at.x - home.x, at.y - home.y, at.z - home.z), b = dim.getBlock(at);
    if (d > NEAR + 1 || skipped(at) || (best && d >= best.d)) continue;
    const helper = dim.getEntities({ type: "lf:stove_store", location: { x: at.x + 0.5, y: at.y, z: at.z + 0.5 }, maxDistance: 0.4 })[0];
    if (helper) best = { d, at, b, helper };
  }
  return best;
}

export function find(me) {
  const { e, dim, bag, chest } = me, stove = stoveOf(me), full = bag.emptySlotsCount < bag.size;
  if (!stove) return full ? store(me) : "no_stove";
  const { at, helper } = stove;
  if (!full) e.setDynamicProperty(LOADING, undefined);
  else if (!e.getDynamicProperty(LOADING)) return store(me);
  else return { at, act() {
    e.setDynamicProperty(LOADING, undefined);
    const c = inside(helper);
    if (c) move(bag, c, () => true);
    lid(dim, at);
  } };
  // Somebody is at it.
  if (stove.b.permutation.getState("lf:open")) return "idle";
  const c = inside(helper), busy = cooks(c);
  if (busy && burns(helper)) return "cooking";
  if (!busy && count(c, (id) => !fuelOf(id))) return { at, act() {
    const from = inside(helper);
    if (from) move(from, bag, (id) => !fuelOf(id));
    lid(dim, at);
  } };
  const list = busy ? new Map() : shopping(chest.get());
  if (!busy && !list.size) return "no_food";
  let fuel;
  if (!burns(helper)) for (const [, s] of slots(chest.get())) if (fuelOf(s.typeId)) fuel ??= s.typeId;
  if (!fuel && !burns(helper)) return "no_fuel";
  return { at: chest.at, act() {
    const from = chest.get();
    if (!from) return;
    for (const [what, n] of list) move(from, bag, (id) => id === what, n);
    if (fuel) move(from, bag, (id) => id === fuel, Math.max(1, Math.floor(8 / fuelOf(fuel))));
    e.setDynamicProperty(LOADING, true);
    lid(dim, chest.at);
  } };
}
