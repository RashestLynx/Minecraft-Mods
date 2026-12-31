import { world, system, ItemStack, StructureSaveMode } from "@minecraft/server";
import { smellIn } from "../smell.js";
import { give, pay, say } from "./hands.js";

/**
 * No pack can open a window out of a thing in the hand here. So using a bag sets it down, using it there opens it, and a
 * hit takes it along again.
 *
 * While it stands there it holds its things itself. Once somebody takes it along they are kept in the world, as a
 * structure with nothing in it but the bag, and the thing in the hand carries its number. That thing goes by a name of its
 * own, so that no recipe can use up a bag that has something in it.
 */
const BAGS = { "ls:book_bag": "Book Bag", "ls:big_book_bag": "Big Book Bag", "ls:hiking_backpack": "Hiking Backpack", "ls:army_backpack": "Army Backpack" };
const FULL = "_full", ID = "ls:bag", WAIT = 60;
const isBag = (id) => !!id && id.replace(FULL, "") in BAGS;
const standing = (id) => id.replace(FULL, "").replace("ls:", "ls:bag_");
const thing = (type) => type.replace("ls:bag_", "ls:");
const record = (id) => `ls:bag_${id}`;
const inside = (e) => e.getComponent("minecraft:inventory")?.container;
const floor = ({ x, y, z }) => ({ x: Math.floor(x), y: Math.floor(y), z: Math.floor(z) });
/** Bags on their way out of the world's memory: { p, item, id, type, dim, at, to, there, since }. */
let coming = [];
const busy = new Map();

/** Where it goes: on what somebody looks at, or else before their feet. */
function spot(p) {
  const hit = p.getBlockFromViewDirection({ maxDistance: 5, includePassableBlocks: false });
  const b = hit && (hit.face === "Up" ? hit.block.above() : hit.block[hit.face.toLowerCase()]?.());
  return b && !b.isSolid && !b.isLiquid ? { x: b.x + 0.5, y: b.y, z: b.z + 0.5 } : { ...p.location };
}

export function used(p, item) {
  if (!isBag(item?.typeId)) return false;
  const now = system.currentTick;
  if (now < (busy.get(p.id) ?? 0)) return true;
  busy.set(p.id, now + 8);
  const id = item.getDynamicProperty(ID), type = standing(item.typeId), to = spot(p), dim = p.dimension;
  try {
    if (typeof id !== "string") {
      stand(dim.spawnEntity(type, to), p, to, item.nameTag);
      return pay(p, item.typeId, true), true;
    }
    const at = floor(to), there = new Set(dim.getEntities({ location: to, maxDistance: 8 }).map((e) => e.id));
    world.structureManager.place(record(id), dim, at, { includeBlocks: false, includeEntities: true });
    // Out of the hand at once, or it could be set down twice.
    pay(p, item.typeId, true);
    coming.push({ p, item, id, type, dim, at, to, there, since: now });
    arrive();
  } catch (e) {
    say(p, "It cannot be set down here.");
  }
  return true;
}

function stand(e, p, to, name) {
  e.nameTag = name || BAGS[thing(e.typeId)];
  const turn = p.isValid ? p.getRotation().y + 180 : 0;
  e.teleport(to, { rotation: { x: 0, y: turn } });
  e.dimension.playSound("armor.equip_leather", to);
}

/** It comes out of the structure at once or a moment later, and with it whatever else was near when it was put away. That is not wanted twice. */
function arrive() {
  for (const c of [...coming]) {
    const fresh = c.dim.getEntities({ location: { x: c.at.x + 0.5, y: c.at.y + 0.5, z: c.at.z + 0.5 }, maxDistance: 3 }).filter((e) => !c.there.has(e.id) && e.typeId !== "minecraft:player");
    const e = fresh.find((e) => e.typeId === c.type && e.getDynamicProperty(ID) === c.id);
    if (e) {
      coming = coming.filter((o) => o !== c);
      if (system.currentTick === c.since) for (const o of fresh) if (o.id !== e.id) o.remove();
      e.setDynamicProperty(ID, undefined);
      stand(e, c.p, c.to, c.item.nameTag);
      world.structureManager.delete(record(c.id));
    } else if (system.currentTick - c.since > WAIT) {
      // It never came. It is still written down, so the thing goes back to whoever had it.
      coming = coming.filter((o) => o !== c);
      if (c.p.isValid) {
        give(c.p, c.item);
        say(c.p, "It cannot be set down here.");
      } else c.dim.spawnItem(c.item, c.to);
    }
  }
}

export function tick() {
  if (coming.length) arrive();
}

/** A bag in a bag would have no end. */
function noBags(e) {
  const c = inside(e);
  for (let i = 0; i < c.size; i++) {
    const s = c.getItem(i);
    if (!isBag(s?.typeId)) continue;
    c.setItem(i, undefined);
    e.dimension.spawnItem(s, e.location);
  }
}

/** A hit takes it along. Only once what is in it is safely written down does it leave the ground. */
export function struck(p, e) {
  if (!e?.isValid || !e.typeId.startsWith("ls:bag_")) return false;
  if (p?.typeId !== "minecraft:player") return true;
  const now = system.currentTick;
  if (now < (busy.get(p.id) ?? 0)) return true;
  busy.set(p.id, now + 8);
  noBags(e);
  const c = inside(e), type = thing(e.typeId);
  let n = 0;
  for (let i = 0; i < c.size; i++) if (c.getItem(i)) n++;
  const item = new ItemStack(n ? type + FULL : type);
  if (e.nameTag && e.nameTag !== BAGS[type]) item.nameTag = e.nameTag;
  if (n) {
    const id = Date.now().toString(36) + Math.floor(Math.random() * 1e6).toString(36), at = floor(e.location);
    try {
      e.setDynamicProperty(ID, id);
      world.structureManager.createFromWorld(record(id), e.dimension, at, at, { includeBlocks: false, includeEntities: true, saveMode: StructureSaveMode.World });
      if (!world.structureManager.get(record(id))) throw new Error("not there");
    } catch (x) {
      say(p, "It cannot be taken along right now.");
      return true;
    }
    item.setDynamicProperty(ID, id);
    // Hyenas smell what is in it.
    item.setDynamicProperty("ls:smell", smellIn(c) || undefined);
    item.setLore([`§r§7${n} of ${c.size} slots full`]);
  }
  p.dimension.playSound("armor.equip_leather", p.location, { pitch: 0.8 });
  e.remove();
  give(p, item);
  return true;
}
