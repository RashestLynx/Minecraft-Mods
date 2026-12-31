import { world, system, EquipmentSlot, ItemStack } from "@minecraft/server";

/** Using it switches it on and off. In either hand it lights up what its owner looks at, in every dimension. */
const OFF = "ls:flashlight", ON = "ls:flashlight_on";
/** How far it shines. */
const REACH = 28;
/** These two strengths the seasons know: snow and leaves fall right through them. */
const BRIGHT = "minecraft:light_block_14", DIM = "minecraft:light_block_8", AIR = "minecraft:air", KEPT = "ls:beams";
/** Every light that is on, by its place, and what is left from before the game closed. */
const shining = new Map();
let stale = [];

const key = (d, { x, y, z }) => `${d.id},${x},${y},${z}`;
const cell = ({ x, y, z }) => ({ x: Math.floor(x), y: Math.floor(y), z: Math.floor(z) });
const along = (a, v, n) => ({ x: a.x + v.x * n, y: a.y + v.y * n, z: a.z + v.z * n });

function at(dim, p) {
  try {
    return dim.getBlock(p);
  } catch (e) {
    return undefined;
  }
}

export function used(player, item) {
  if (item?.typeId !== OFF && item?.typeId !== ON) return;
  const worn = player.getComponent("minecraft:equippable"), on = item.typeId === OFF;
  if (worn?.getEquipment(EquipmentSlot.Mainhand)?.typeId !== item.typeId) return;
  const next = new ItemStack(on ? ON : OFF);
  next.nameTag = item.nameTag;
  worn.setEquipment(EquipmentSlot.Mainhand, next);
  player.dimension.playSound("random.click", player.location, { volume: 0.4, pitch: on ? 1.7 : 1.4 });
}

function isOn(p) {
  const worn = p.getComponent("minecraft:equippable");
  return worn?.getEquipment(EquipmentSlot.Mainhand)?.typeId === ON || worn?.getEquipment(EquipmentSlot.Offhand)?.typeId === ON;
}

/** A little around its owner, the rest where they look and halfway there. */
function beam(p) {
  const dim = p.dimension, eye = p.getHeadLocation(), look = p.getViewDirection(), lights = new Map();
  const add = (loc, type) => {
    const c = cell(loc), k = key(dim, c), b = at(dim, c);
    if (!b || (b.typeId !== AIR && !shining.has(k))) return false;
    if (lights.get(k)?.type !== BRIGHT) lights.set(k, { dim, c, type });
    return true;
  };
  const hit = dim.getBlockFromRay(eye, look, { maxDistance: REACH, includeLiquidBlocks: false, includePassableBlocks: false });
  const spot = hit && along(hit.block.location, hit.faceLocation, 1);
  const far = spot ? Math.hypot(spot.x - eye.x, spot.y - eye.y, spot.z - eye.z) : REACH;
  add(eye, DIM);
  if (far > 12) add(along(eye, look, far / 2), DIM);
  // Grass, water or snow in front of the wall: the last air before it.
  for (let d = far - 0.2; d > Math.max(0, far - 4); d -= 0.5) if (add(along(eye, look, d), BRIGHT)) break;
  return lights;
}

/** Lamps that belong to nobody, such as those of a rover: they burn until the tick given here. */
const lamps = new Map();
export function shine(dim, loc, bright) {
  const c = cell(loc), k = key(dim, c), b = at(dim, c);
  if (b && (b.typeId === AIR || shining.has(k))) lamps.set(k, { dim, c, type: bright ? BRIGHT : DIM, until: system.currentTick + 4 });
}

/** Every second tick. */
export function tick() {
  if (system.currentTick % 2) return;
  const want = new Map();
  for (const p of world.getPlayers()) if (p.getGameMode() !== "Spectator" && isOn(p)) for (const [k, l] of beam(p)) if (want.get(k)?.type !== BRIGHT) want.set(k, l);
  for (const [k, l] of lamps) {
    if (l.until < system.currentTick) lamps.delete(k);
    else if (want.get(k)?.type !== BRIGHT) want.set(k, l);
  }
  let changed = false;
  for (const [k, l] of want) {
    if (shining.get(k)?.type === l.type) continue;
    at(l.dim, l.c)?.setType(l.type);
    shining.set(k, l);
    changed = true;
  }
  for (const [k, l] of shining) {
    if (want.has(k)) continue;
    const b = at(l.dim, l.c);
    // Out of reach by now: that is seen to when somebody comes by.
    if (!b) stale.push([l.dim.id, l.c.x, l.c.y, l.c.z]);
    else if (b.typeId === l.type) b.setType(AIR);
    shining.delete(k);
    changed = true;
  }
  if (stale.length && system.currentTick % 40 === 0) changed = sweep() || changed;
  if (changed) keep();
}

function sweep() {
  const had = stale.length;
  stale = stale.filter(([d, x, y, z]) => {
    const dim = world.getDimension(d), b = at(dim, { x, y, z });
    if (!b) return true;
    if ((b.typeId === BRIGHT || b.typeId === DIM) && !shining.has(key(dim, { x, y, z }))) b.setType(AIR);
    return false;
  });
  return stale.length !== had;
}

/** Written down, so that lights left on when the game closed can be cleared away next time. */
function keep() {
  const all = [...[...shining.values()].map((l) => [l.dim.id, l.c.x, l.c.y, l.c.z]), ...stale].slice(0, 400);
  world.setDynamicProperty(KEPT, all.length ? JSON.stringify(all) : undefined);
}

export function start() {
  try {
    stale = JSON.parse(world.getDynamicProperty(KEPT) ?? "[]");
  } catch (e) {
    stale = [];
  }
}
