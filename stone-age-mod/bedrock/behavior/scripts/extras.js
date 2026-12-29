import { world, system, ItemStack, BlockPermutation } from "@minecraft/server";
import { later } from "./later.js";
import * as W from "./world.js";
import * as Camp from "./workers/camp.js";
import * as DeepWinter from "./deepwinter.js";
import { WORDS } from "./campwords.js";

/** Paintings on rock, the owl that keeps watch, the dugout canoe, and the kits that put up a hut or a house of snow. */
const PAINTING = "ls:cave_painting", DESIGNS = 8, OWL = "ls:scout_owl", CANOE = "ls:dugout_canoe";
const OUT = { North: [0, -1], East: [1, 0], South: [0, 1], West: [-1, 0] }, FACES = Object.keys(OUT);
const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);

function pay(p, id) {
  if (p.getGameMode() === "Creative") return;
  const bag = p.getComponent("minecraft:inventory").container, s = bag.getItem(p.selectedSlotIndex);
  if (s?.typeId !== id) return;
  if (s.amount > 1) {
    s.amount--;
    bag.setItem(p.selectedSlotIndex, s);
  } else bag.setItem(p.selectedSlotIndex, undefined);
}

export function register(blocks, items) {
  Camp.register(blocks);
  items.registerCustomComponent("ls:builds", {
    onUseOn({ source: p, block, itemStack }) {
      if (p?.typeId !== "minecraft:player") return;
      if (itemStack.typeId === "ls:snow_shelter" ? DeepWinter.use(p, block) : Camp.use(p, block, itemStack)) pay(p, itemStack.typeId);
    },
  });
  items.registerCustomComponent("ls:paints", { onUseOn: ({ source: p, block, blockFace }) => paint(p, block, blockFace) && DeepWinter.wear(p, "ls:cave_paint") });
  blocks.registerCustomComponent("ls:painting", {
    // It goes with the wall.
    onTick({ block }) {
      const [dx, dz] = OUT[FACES[block.permutation.getState("ls:side")]], wall = block.dimension.getBlock({ x: block.x - dx, y: block.y, z: block.z - dz });
      if (wall && (wall.isAir || wall.isLiquid)) block.setType("minecraft:air");
    },
  });
}

/** Paints on a wall. Used on a painting it paints the next one over it. */
export function paint(p, block, face) {
  if (block.typeId === PAINTING) block.setPermutation(block.permutation.withState("ls:design", (block.permutation.getState("ls:design") + 1) % DESIGNS));
  else {
    const to = OUT[face], at = to && block.dimension.getBlock({ x: block.x + to[0], y: block.y, z: block.z + to[1] });
    if (!at || !(at.isAir || W.isSnow(at.typeId) || W.isPlant(at.typeId)) || W.isPlant(block.typeId) || W.isSnow(block.typeId)) return false;
    at.setPermutation(BlockPermutation.resolve(PAINTING, { "ls:side": FACES.indexOf(face), "ls:design": W.rnd(DESIGNS) }));
  }
  block.dimension.playSound("brush.generic", block.center(), { pitch: 0.9 });
  return true;
}

// ---------------------------------------------------------------- the canoe

/** Used on water, from any side. */
export function usedItem(p, item) {
  if (item?.typeId !== CANOE) return;
  const hit = p.getBlockFromViewDirection({ maxDistance: 6, includeLiquidBlocks: true, includePassableBlocks: false });
  if (!hit?.block) return;
  const b = hit.block, dim = p.dimension, wet = b.isLiquid;
  const at = wet ? { x: b.x + 0.5, y: b.y + 0.9, z: b.z + 0.5 } : hit.face === "Up" ? { x: b.x + 0.5, y: b.y + 1, z: b.z + 0.5 } : undefined;
  if (!at) return;
  const e = dim.spawnEntity(CANOE, at);
  e.setRotation({ x: 0, y: p.getRotation().y });
  dim.playSound("random.wood_click", at, { pitch: 0.7 });
  pay(p, CANOE);
}


/** Glides where its rider looks as long as they paddle. */
export function paddle(e, look, move) {
  const wet = e.isInWater || e.dimension.getBlock({ x: Math.floor(e.location.x), y: Math.floor(e.location.y - 0.2), z: Math.floor(e.location.z) })?.isLiquid;
  if (Math.abs(move.y) < 0.1 && Math.abs(move.x) < 0.1) return;
  const now = e.getRotation().y, want = look - move.x * 60 * (move.y >= 0 ? 1 : -1);
  let turn = ((want - now + 540) % 360) - 180;
  turn = Math.max(-5, Math.min(5, turn));
  e.setRotation({ x: 0, y: now + turn });
  const way = ((now + turn) * Math.PI) / 180, v = e.getVelocity(), top = wet ? 0.46 : 0.05, goes = Math.hypot(v.x, v.z);
  const push = (move.y < -0.1 ? -0.02 : Math.abs(move.y) < 0.1 ? 0.01 : 0.05) * (wet ? 1 : 0.4);
  if (goes < top) e.applyImpulse({ x: -Math.sin(way) * push, y: 0, z: Math.cos(way) * push });
  if (wet && system.currentTick % 14 === 0) e.dimension.playSound("random.swim", e.location, { volume: 0.25, pitch: 0.8 });
}

// ---------------------------------------------------------------- the owl

/** How far it sees, how often it looks, and ticks between two warnings. */
const SEES = 32, EVERY = 60, WARNS = 400;
const MEAT = new Set(["ls:game_meat", "deermod:venison", ...["beef", "porkchop", "mutton", "chicken", "rabbit"].map((n) => "minecraft:" + n)]);
const owls = new Map();
const puff = (e, what) => {
  for (let i = 0; i < 5; i++) e.dimension.spawnParticle(what, { x: e.location.x + Math.random() - 0.5, y: e.location.y + 0.8 + Math.random() * 0.4, z: e.location.z + Math.random() - 0.5 });
};
export const ownerOf = (e) => e.getDynamicProperty("ls:hand");

export function tame(e, p) {
  e.setDynamicProperty("ls:hand", p.id);
  e.getComponent("minecraft:tameable")?.tame(p);
  e.triggerEvent("ls:tamed");
  e.addTag("ls_tame");
  puff(e, "minecraft:heart_particle");
  p.onScreenDisplay.setActionBar(WORDS.owl.tame);
}

/** A click on an owl. Whether it was ours. */
export function touched({ player: p, target: e, itemStack }) {
  if (e.typeId !== OWL) return false;
  const mine = ownerOf(e), h = e.getComponent("minecraft:health"), feeds = MEAT.has(itemStack?.typeId) && (!mine || h.currentValue < h.effectiveMax);
  if (!feeds && mine !== p.id) return false;
  later(0, () => {
    if (!p.isValid || !e.isValid) return;
    if (!feeds) return void e.triggerEvent(e.getProperty("ls:sits") ? "ls:fly" : "ls:sit");
    pay(p, itemStack.typeId);
    e.dimension.playSound("mob.parrot.eat", e.location, { pitch: 0.7 });
    if (mine) h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + 4));
    else if (W.rnd(5) === 0) tame(e, p);
    else puff(e, "minecraft:basic_smoke_particle");
  });
  return true;
}

/** Shows every enemy around, and calls when there is a new one. */
export function scout(e, p) {
  const foes = e.dimension.getEntities({ location: p.location, maxDistance: SEES, families: ["monster"], excludeTags: ["ls_tame"] });
  let o = owls.get(e.id);
  if (!o) owls.set(e.id, (o = { warned: 0, seen: new Set() }));
  const fresh = foes.some((f) => !o.seen.has(f.id));
  o.seen = new Set(foes.map((f) => f.id));
  // Nothing glows through walls here, so a mark dances over each of them.
  for (const f of foes) {
    const h = f.getHeadLocation();
    for (let i = 0; i < 3; i++) later(1 + i * 18, () => f.isValid && f.dimension.spawnParticle("minecraft:villager_angry", { x: f.location.x, y: h.y + 0.9, z: f.location.z }));
  }
  if (!fresh || o.warned > system.currentTick) return foes.length;
  o.warned = system.currentTick + WARNS;
  const near = foes.sort((a, b) => far(a.location, p.location) - far(b.location, p.location))[0].location;
  const way = ((Math.round(Math.atan2(near.x - p.location.x, p.location.z - near.z) / (Math.PI / 2)) % 4) + 4) % 4;
  e.dimension.playSound("ls.beast.hoot", e.location, { volume: 2, pitch: 1.1 });
  p.onScreenDisplay.setActionBar(WORDS.owl[`sees.${way}`].replace("%s", foes.length));
  return foes.length;
}

export function tick() {
  const t = system.currentTick;
  for (const p of world.getAllPlayers()) {
    const e = p.getComponent("minecraft:riding")?.entityRidingOn;
    if (e?.isValid && e.typeId === CANOE && e.getComponent("minecraft:rideable")?.getRiders()[0]?.id === p.id) paddle(e, p.getRotation().y, p.inputInfo.getMovementVector());
  }
  if (t % EVERY) return;
  for (const p of world.getAllPlayers()) for (const e of p.dimension.getEntities({ type: OWL, tags: ["ls_tame"], location: p.location, maxDistance: SEES })) if (ownerOf(e) === p.id && !e.getProperty("ls:sits")) scout(e, p);
}

/** A blow breaks a canoe into the item. */
export function struck({ damagingEntity: p, hitEntity: e }) {
  if (e?.typeId !== CANOE || !e.isValid || p?.typeId !== "minecraft:player") return;
  if (p.getGameMode() !== "Creative") e.dimension.spawnItem(new ItemStack(CANOE), e.location);
  e.dimension.playSound("dig.wood", e.location);
  e.remove();
}
