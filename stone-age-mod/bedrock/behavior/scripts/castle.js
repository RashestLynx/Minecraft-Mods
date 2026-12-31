import { world, system } from "@minecraft/server";
import { later } from "./later.js";
import { WORDS } from "./castlewords.js";

/** The middle ages: a gate that goes up into the wall, a drawbridge, a catapult and a printing press. */
const GATE = "ls:castle_gate", BRIDGE = "ls:drawbridge", BOARD = "ls:drawbridge_board", CATAPULT = "ls:catapult", PRESS = "ls:printing_press", STONE = "ls:catapult_stone";
export const MOST = 64, LONG = 5, WIDE = 16, WINDS = 50, SIDE = 40, SPEED = 1.8;
const WAY = "minecraft:cardinal_direction", STEP = { north: { x: 0, z: -1, yaw: 180 }, south: { x: 0, z: 1, yaw: 0 }, east: { x: 1, z: 0, yaw: -90 }, west: { x: -1, z: 0, yaw: 90 } };
const SIDES = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]].map(([x, y, z]) => ({ x, y, z }));
const AMMO = { "minecraft:cobblestone": 2.2, "minecraft:stone": 2.2, "minecraft:cobbled_deepslate": 2.2, "minecraft:tnt": 4, "minecraft:fire_charge": 1.5 };
const state = (b, k) => b.permutation.getState(k), facing = (b) => state(b, WAY), free = (p) => p.getGameMode() === "Creative";
const set = (b, k, v) => b?.isValid && state(b, k) !== v && b.setPermutation(b.permutation.withState(k, v));
const near = (b, d) => {
  try {
    return b.offset(d);
  } catch {
    return undefined; // Outside of the world.
  }
};
const says = (p, key) => p?.onScreenDisplay?.setActionBar(WORDS[key]);
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
/** What does not keep a board from its place. */
const gives = (b) => b && (b.isAir || b.isLiquid || /(short|tall)_(dry_)?grass$|fern$|snow_layer$|deadbush$|:vine$|:fire$/.test(b.typeId));

// ---------------------------------------------------------------- the gate

export function gate(first) {
  const open = !state(first, "ls:open"), all = [first], seen = new Set([JSON.stringify(first.location)]);
  for (let i = 0; i < all.length && all.length < MOST; i++) for (const d of SIDES) {
    const b = near(all[i], d);
    if (b?.typeId !== GATE || all.length >= MOST || seen.has(JSON.stringify(b.location))) continue;
    seen.add(JSON.stringify(b.location));
    all.push(b);
  }
  for (const b of all) b.setPermutation(b.permutation.withState("ls:open", open).withState("ls:top", near(b, { x: 0, y: 1, z: 0 })?.typeId !== GATE));
  first.dimension.playSound("block.chain.place", first.center(), { volume: 1.4, pitch: 0.6 });
  first.dimension.playSound(open ? "tile.piston.out" : "random.anvil_land", first.center(), { volume: open ? 0.6 : 0.35, pitch: 0.6 });
  return all.length;
}

// ---------------------------------------------------------------- the drawbridge

const spot = (hinge, way, up, i) => near(hinge, up ? { x: 0, y: i, z: 0 } : { x: STEP[way].x * i, y: 0, z: STEP[way].z * i });
const board = (b, way, up) => b?.typeId === BOARD && facing(b) === way && state(b, "ls:up") === up;
/** Whether its boards lie across. */
export const isDown = (hinge) => board(spot(hinge, facing(hinge), false, 1), facing(hinge), false);

function clear(hinge, way) {
  for (const up of [true, false]) for (let i = 1; i <= LONG; i++) {
    const b = spot(hinge, way, up, i);
    if (!board(b, way, up)) break;
    b.setType("minecraft:air");
  }
}

/** All of the bridge that this beam belongs to turns. False if there is no room for a single board. */
export function turn(hinge) {
  const way = facing(hinge), beam = [hinge], { x, z } = STEP[way], up = isDown(hinge);
  for (const s of [1, -1]) for (let q = near(hinge, { x: z * s, y: 0, z: x * s }); beam.length < WIDE && q?.typeId === BRIDGE && facing(q) === way; q = near(q, { x: z * s, y: 0, z: x * s })) beam.push(q);
  let any = false;
  for (const b of beam) {
    if (!gives(spot(b, way, up, 1))) continue;
    clear(b, way);
    for (let i = 1; i <= LONG; i++) {
      const q = spot(b, way, up, i);
      if (!gives(q)) break;
      q.setType(BOARD);
      q.setPermutation(q.permutation.withState(WAY, way).withState("ls:up", up));
      any = true;
    }
  }
  if (any) {
    hinge.dimension.playSound("block.chain.place", hinge.center(), { volume: 1.5, pitch: 0.5 });
    hinge.dimension.playSound("open.wooden_door", hinge.center(), { volume: 1.2, pitch: 0.5 });
  }
  return any;
}

function hingeOf(b) {
  const way = facing(b), up = state(b, "ls:up");
  for (let i = 1; i <= LONG; i++) {
    const q = near(b, up ? { x: 0, y: -i, z: 0 } : { x: -STEP[way].x * i, y: 0, z: -STEP[way].z * i });
    if (q?.typeId === BRIDGE && facing(q) === way) return q;
  }
  return undefined;
}

// ---------------------------------------------------------------- the catapult

/** What is in the air, by entity. */
const out = new Map();
/** Until when each one is wound up, by place. */
const winds = new Map();

export function shoot(b, who, id, yaw, pitch) {
  const ahead = STEP[facing(b)].yaw, side = ((((yaw - ahead + 180) % 360) + 360) % 360) - 180, turn_ = ((ahead + clamp(side, -SIDE, SIDE)) * Math.PI) / 180;
  // Looking straight at the catapult is a flat throw, looking at the sky a high one.
  const up = (clamp(20 - pitch, 15, 60) * Math.PI) / 180, from = { x: b.x + 0.5, y: b.y + 1.6, z: b.z + 0.5 };
  const v = { x: -Math.sin(turn_) * Math.cos(up) * SPEED, y: Math.sin(up) * SPEED, z: Math.cos(turn_) * Math.cos(up) * SPEED };
  const e = b.dimension.spawnEntity(STONE, from), fly = e.getComponent("minecraft:projectile");
  if (who) fly.owner = who;
  fly.shoot(v);
  out.set(e.id, { e, id, until: system.currentTick + 400, v });
  b.setPermutation(b.permutation.withState("ls:thrown", true));
  winds.set(`${b.x},${b.y},${b.z}`, system.currentTick + WINDS);
  b.dimension.playSound("crossbow.shoot", from, { volume: 2, pitch: 0.5 });
  b.dimension.playSound("open.wooden_trapdoor", from, { volume: 1.5, pitch: 0.6 });
  return e;
}

function landed(e) {
  const o = out.get(e.projectile?.id);
  if (!o) return;
  out.delete(e.projectile.id);
  const n = Math.hypot(o.v.x, o.v.z) || 1, l = e.location, at = { x: l.x - (o.v.x / n) * 0.3, y: l.y + 0.3, z: l.z - (o.v.z / n) * 0.3 }, dim = e.dimension, thrown = e.projectile;
  // Nobody is named as its source: the game takes no player there.
  later(0, () => {
    if (thrown.isValid) thrown.remove();
    dim.createExplosion(at, AMMO[o.id], { breaksBlocks: true, causesFire: o.id === "minecraft:fire_charge" });
  });
}

// ---------------------------------------------------------------- the press

function find(box, id) {
  for (let i = 0; i < box.size; i++) if (box.getItem(i)?.typeId === id) return i;
  return -1;
}

function pay(p, i) {
  const box = p.getComponent("minecraft:inventory").container, s = box.getItem(i);
  if (s.amount > 1) (s.amount -= 1), box.setItem(i, s);
  else box.setItem(i);
}

export function print(p, b) {
  const box = p.getComponent("minecraft:inventory").container, held = box.getItem(p.selectedSlotIndex);
  if (held?.typeId !== "minecraft:written_book") return says(p, "press_hold");
  if (!free(p)) {
    if (find(box, "minecraft:book") < 0 || find(box, "minecraft:ink_sac") < 0) return says(p, "press_needs");
    pay(p, find(box, "minecraft:book"));
    pay(p, find(box, "minecraft:ink_sac"));
  }
  const copy = held.clone();
  copy.amount = 1;
  const left = box.addItem(copy);
  if (left) p.dimension.spawnItem(left, p.location);
  p.dimension.playSound("ui.cartography_table.take_result", b.center(), { pitch: 0.8 });
}

// ---------------------------------------------------------------- everything together

export function register(blocks) {
  const onPlayerInteract = ({ block, player }) => void (player && used(player, block));
  blocks.registerCustomComponent(GATE, {
    onPlayerInteract,
    // Next to a gate it becomes part of it.
    onPlace({ block }) {
      for (const d of SIDES) {
        const b = near(block, d);
        if (b?.typeId !== GATE) continue;
        block.setPermutation(b.permutation.withState("ls:top", near(block, { x: 0, y: 1, z: 0 })?.typeId !== GATE));
        break;
      }
      const under = near(block, { x: 0, y: -1, z: 0 });
      if (under?.typeId === GATE) set(under, "ls:top", false);
    },
    onBreak({ block }) {
      const under = near(block, { x: 0, y: -1, z: 0 });
      if (under?.typeId === GATE) set(under, "ls:top", true);
    },
  });
  blocks.registerCustomComponent(BRIDGE, { onPlayerInteract, onBreak: ({ block, brokenBlockPermutation }) => clear(block, brokenBlockPermutation.getState(WAY)) });
  blocks.registerCustomComponent(CATAPULT, {
    onPlayerInteract,
    onTick({ block }) {
      const { x, y, z } = block, k = `${x},${y},${z}`;
      // One that was thrown before the world was closed has nobody who remembers when.
      if (!state(block, "ls:thrown") || system.currentTick < (winds.get(k) ?? 0)) return;
      winds.delete(k);
      set(block, "ls:thrown", false);
      block.dimension.playSound("crossbow.loading.end", block.center(), { pitch: 0.6 });
    },
  });
  for (const id of [BOARD, PRESS]) blocks.registerCustomComponent(id, { onPlayerInteract });
}

export function start() {
  world.afterEvents.projectileHitBlock.subscribe(landed);
  world.afterEvents.projectileHitEntity.subscribe(landed);
}

export function tick() {
  if (system.currentTick % 20) return;
  for (const [id, o] of out) if (!o.e.isValid) out.delete(id);
  else if (system.currentTick > o.until) o.e.remove(), out.delete(id);
}

/** Who holds the button down would open and close it all the time. */
const last = new Map();

function used(p, b) {
  const before = last.get(p.id) ?? -99;
  last.set(p.id, system.currentTick);
  if (system.currentTick - before < 5) return;
  later(0, () => {
    if (!b.isValid) return;
    const id = b.typeId;
    if (id === GATE) return gate(b);
    if (id === PRESS) return print(p, b);
    if (id === CATAPULT) {
      const i = p.selectedSlotIndex, held = p.getComponent("minecraft:inventory").container.getItem(i);
      if (!(held?.typeId in AMMO)) return says(p, "catapult_needs");
      if (state(b, "ls:thrown")) return says(p, "catapult_winding");
      const r = p.getRotation();
      shoot(b, p, held.typeId, r.y, r.x);
      return void (free(p) || pay(p, i));
    }
    const hinge = id === BRIDGE ? b : hingeOf(b);
    if (hinge && !turn(hinge)) says(p, "bridge_blocked");
  });
}

/** A mace dazes whoever it hits. */
export function struck(p, target) {
  if (p?.typeId !== "minecraft:player" || !target?.isValid) return;
  if (p.getComponent("minecraft:equippable")?.getEquipment("Mainhand")?.typeId !== "ls:flanged_mace") return;
  try {
    target.addEffect("slowness", 50, { amplifier: 1 });
    target.addEffect("weakness", 50, { amplifier: 0 });
  } catch {
    // Not everything can be dazed.
  }
}
