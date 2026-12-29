import { world, system, ItemStack, BlockPermutation, BlockVolume } from "@minecraft/server";
import { later } from "../later.js";
import * as W from "../world.js";
import * as Taming from "../taming.js";
import * as Wounds from "../wounds.js";
import { coldAt } from "../survive.js";
import { WORDS } from "../campwords.js";
import { person, hire, everybody, feed, walk, jobOf, settles, beside, free as fitsIn, paidFor, gets } from "./main.js";
import { store, slots, count, move, lid, foodIn, empty, isChest, thingAt } from "./chests.js";

/** A camp of your own: huts, and the survivors who live and work in them. How they are paid and how they walk is in main.js. */
const RADIUS = 2, DAY = 24000, SIDES = [[0, -1], [1, 0], [0, 1], [-1, 0]];
/** Of the looks an empty hut takes by day, this many bring somebody. */
const COMES = 0.06;
/** How long a hunter is out until the next trip. */
const TRIP = 1200, READY = 8;
const BENCH = { hunter: "minecraft:fletching_table", healer: "minecraft:cauldron", crafter: "minecraft:crafting_table", tamer: "minecraft:hay_block" };
const BY_BENCH = Object.fromEntries(Object.entries(BENCH).map(([job, id]) => [id, job]));
const POSTS = Object.keys(BENCH).map((job) => `ls:${job}_hut_post`), BED = "minecraft:bed";
const P = (id, states) => BlockPermutation.resolve(id, states);
const same = (a, b) => !!a && !!b && a.x === b.x && a.y === b.y && a.z === b.z;
const cell = ({ x, y, z }) => ({ x: Math.floor(x), y: Math.floor(y), z: Math.floor(z) });
const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
const bar = (p, text) => p.onScreenDisplay.setActionBar(text);
const get = (dim, at) => {
  try {
    return dim.getBlock(at);
  } catch (e) {
    return undefined;
  }
};
const hut = (b) => !!b && POSTS.includes(b.typeId);
export const isBed = (b) => b?.typeId === BED;

// ---------------------------------------------------------------- huts

const loose = (b) => !!b && !b.isLiquid && (b.isAir || W.isPlant(b.typeId) || W.isSnow(b.typeId) || b.typeId === W.PILE);
/** Flat enough ground with nothing on it but plants. */
export function fits(dim, mid) {
  let holes = 0;
  for (let x = -RADIUS; x <= RADIUS; x++) for (let z = -RADIUS; z <= RADIUS; z++) {
    const under = get(dim, { x: mid.x + x, y: mid.y - 1, z: mid.z + z });
    if (!under || ((loose(under) || under.isLiquid) && ++holes > 5)) return false;
    for (let y = 0; y < 4; y++) if (!loose(get(dim, { x: mid.x + x, y: mid.y + y, z: mid.z + z }))) return false;
  }
  return true;
}

/** Which of the four sides somebody looks at. */
export function ahead(p) {
  const turn = ((p.getRotation().y % 360) + 360) % 360;
  return SIDES[[2, 3, 0, 1][Math.round(turn / 90) % 4]];
}

/** Walls of wattle, a roof of thatch, a chest, a light and what its owner works with. door: where it is open to. */
export function build(dim, mid, [dx, dz], job) {
  const put = (a, y, b, id, states) => dim.getBlock({ x: mid.x + dx * a - dz * b, y: mid.y + y, z: mid.z + dz * a + dx * b })?.setPermutation(P(id, states));
  const side = ["south", "west", "north", "east"][[[0, 1], [-1, 0], [0, -1], [1, 0]].findIndex(([x, z]) => x === dx && z === dz)];
  for (let a = -RADIUS; a <= RADIUS; a++) for (let b = -RADIUS; b <= RADIUS; b++) {
    const corner = Math.abs(a) === RADIUS && Math.abs(b) === RADIUS, edge = Math.abs(a) === RADIUS || Math.abs(b) === RADIUS;
    const under = get(dim, { x: mid.x + dx * a - dz * b, y: mid.y - 1, z: mid.z + dz * a + dx * b });
    if (loose(under) || under?.isLiquid) put(a, -1, b, "minecraft:coarse_dirt");
    for (let y = 0; y < 2; y++) put(a, y, b, corner ? "minecraft:stripped_spruce_log" : edge && !(a === RADIUS && b === 0) ? "flintfall:wattle_and_daub" : "minecraft:air");
    put(a, 2, b, edge ? "flintfall:thatch" : "minecraft:air");
    put(a, 3, b, edge ? "minecraft:air" : "flintfall:thatch");
  }
  put(-1, 0, 0, `ls:${job}_hut_post`);
  put(-1, 0, -1, "minecraft:chest", { "minecraft:cardinal_direction": side });
  put(-1, 0, 1, BENCH[job], job === "healer" ? { fill_level: 6 } : undefined);
  // The bed stands along the wall, its foot towards the door.
  const direction = { north: 0, east: 1, south: 2, west: 3 }[side];
  put(1, 0, 1, BED, { direction, head_piece_bit: false });
  put(0, 0, 1, BED, { direction, head_piece_bit: true });
  put(1, 0, -1, "minecraft:torch", { torch_facing_direction: "top" });
  dim.playSound("dig.wood", mid, { volume: 1.5, pitch: 0.7 });
  dim.playSound("dig.grass", mid, { volume: 1.5, pitch: 0.7 });
  if (dim.id === "minecraft:overworld") W.forgetNear(mid.x, mid.z, 4);
}

/** Where a kit goes that was used on this block: right in front of whoever uses it. */
export function spot(p, block, reach) {
  const [dx, dz] = ahead(p), y = loose(block) ? block.y : block.y + 1;
  return { mid: { x: block.x + dx * reach, y, z: block.z + dz * reach }, door: [-dx || 0, -dz || 0] };
}

export function use(p, block, item) {
  const { mid, door } = spot(p, block, RADIUS + 1);
  if (!fits(block.dimension, mid)) return bar(p, WORDS.camp.no_room), false;
  build(block.dimension, mid, door, item.typeId.slice(3, -4));
  return true;
}

export function register(blocks) {
  blocks.registerCustomComponent("ls:hut_post", {
    onPlayerInteract({ block, player }) {
      if (!player) return;
      const name = WORDS.worker[`name.${block.typeId.slice(3, -9)}`];
      bar(player, WORDS.camp[block.permutation.getState("ls:taken") ? "taken" : "empty"].replace("%s", name));
    },
    onTick({ block }) {
      const at = block.location, dim = block.dimension;
      if (block.permutation.getState("ls:taken")) {
        // Whoever lived here is dead or gone.
        if (!who(dim, (e) => settles(jobOf(e)) && same(e.getDynamicProperty("ls:home"), at))) block.setPermutation(block.permutation.withState("ls:taken", false));
      } else if (dim.id === "minecraft:overworld" && !dark() && Math.random() < COMES) {
        const host = dim.getPlayers({ location: at, maxDistance: 64, closest: 1 })[0];
        if (host) comes(dim, at, host);
      }
    },
  });
}

const who = (dim, is) => [...everybody()].map((s) => s.e).find((e) => e.isValid && e.dimension.id === dim.id && is(e));

/** Somebody saw the hut, and asks whether they may stay. */
export function comes(dim, post, host) {
  for (let i = 0; i < 12; i++) {
    const turn = Math.random() * Math.PI * 2, x = Math.floor(post.x + Math.cos(turn) * 18), z = Math.floor(post.z + Math.sin(turn) * 18);
    try {
      let b = dim.getTopmostBlock({ x, z });
      for (let k = 0; b && k < 4 && loose(b); k++) b = b.below();
      if (!b || b.isLiquid || Math.abs(b.y + 1 - post.y) > 6) continue;
      const e = person(dim, "survivor", { x, y: b.y + 1, z });
      settle(e, post);
      host.sendMessage(WORDS.camp.comes);
      return e;
    } catch (err) {
      /* asleep */
    }
  }
  return undefined;
}

// ---------------------------------------------------------------- beds

/** The head of the bed at this place. */
export function bedAt(dim, at) {
  const b = get(dim, at);
  if (!isBed(b)) return undefined;
  if (b.permutation.getState("head_piece_bit")) return cell(b.location);
  const [dx, dz] = [[0, 1], [-1, 0], [0, -1], [1, 0]][b.permutation.getState("direction")];
  return { x: b.x + dx, y: b.y, z: b.z + dz };
}

export const owned = (dim, bed, but) => !!who(dim, (e) => e.id !== but?.id && same(e.getDynamicProperty("ls:bed"), bed));

function nearest(dim, at, r, tall, types, is) {
  let best, least = Infinity;
  try {
    for (const p of dim.getBlocks(new BlockVolume({ x: at.x - r, y: at.y - tall, z: at.z - r }, { x: at.x + r, y: at.y + tall, z: at.z + r }), { includeTypes: types }, true).getBlockLocationIterator()) {
      const d = far(p, at);
      if (d < least && is(p)) (best = p), (least = d);
    }
  } catch (e) {
    /* asleep */
  }
  return best && cell(best);
}
const bedNear = (dim, home, e) => nearest(dim, home, 3, 2, [BED], (p) => same(bedAt(dim, p), cell(p)) && !owned(dim, cell(p), e));
/** The job that goes with a bed: whatever stands nearest to it decides. */
export function workAt(dim, bed) {
  const at = nearest(dim, bed, 5, 2, Object.values(BENCH), () => true);
  return at && BY_BENCH[get(dim, at).typeId];
}

/** Whom a player is showing a bed to. */
const shows = new Map();
/** A click on a bed somebody is being shown. Whether it was ours. */
export function used({ player: p, block, isFirstEvent }) {
  if (!shows.has(p.id)) return false;
  const { e, what } = shows.get(p.id), at = cell(block.location), dim = block.dimension, holds = !isBed(block) && !!thingAt(dim, at);
  if (!holds && (what === "chest" || !isBed(block))) return false;
  if (isFirstEvent === false) return true;
  later(0, () => {
    shows.delete(p.id);
    if (e.isValid && p.isValid) holds ? gets(p, e, at) : showBed(p, e, dim, at);
  });
  return true;
}
/** The next bed or chest this player clicks is for this one. */
export function asks(p, e, what) {
  shows.set(p.id, { e, what });
  p.sendMessage(what === "chest" ? WORDS.worker.which_chest : WORDS.camp.which_bed);
}
/** A chest put down for somebody who asked for one. */
export function placed(p, block) {
  const s = p && shows.get(p.id);
  if (!s || !isChest(block.typeId)) return;
  shows.delete(p.id);
  if (s.e.isValid) gets(p, s.e, cell(block.location));
}
export function showBed(p, e, dim, at) {
  if (e.dimension.id !== dim.id || far(e.location, p.location) > 48) return;
  const bed = bedAt(dim, at), job = bed && workAt(dim, bed);
  if (!bed || owned(dim, bed, e)) p.sendMessage(WORDS.camp.bed_taken);
  else if (!job) p.sendMessage(WORDS.camp.no_work);
  else {
    vacate(e);
    settled(e, bed, job, bed, p);
  }
}

// ---------------------------------------------------------------- the people

function settled(e, home, job, bed, p) {
  if (job !== jobOf(e)) empty(e);
  hire(e, job, home, Math.max(paidFor(e), DAY / 2));
  e.setDynamicProperty("ls:bed", bed);
  e.setDynamicProperty("ls:friend", undefined);
  p?.sendMessage(WORDS.worker[`hello.${job}`]);
  e.dimension.playSound("mob.villager.yes", e.location);
}

/** Moves into this hut and takes up the work that goes with it. */
export function settle(e, post) {
  const b = get(e.dimension, post);
  if (!hut(b)) return;
  b.setPermutation(b.permutation.withState("ls:taken", true));
  const friend = e.getDynamicProperty("ls:friend");
  settled(e, cell(post), b.typeId.slice(3, -9), bedNear(e.dimension, post, e), e.dimension.getPlayers().find((p) => p.id === friend));
}

function vacate(e) {
  wake(e);
  const home = e.getDynamicProperty("ls:home"), b = home && get(e.dimension, home);
  if (settles(jobOf(e)) && hut(b)) b.setPermutation(b.permutation.withState("ls:taken", false));
  e.setDynamicProperty("ls:bed", undefined);
}

export function captive(dim, at) {
  return person(dim, "captive", at);
}

/** Cuts the ropes. */
export function free(p, e) {
  hire(e, "survivor", cell(e.location), 0);
  e.setDynamicProperty("ls:friend", p.id);
  e.dimension.playSound("leashknot.break", e.location);
  for (let i = 0; i < 6; i++) e.dimension.spawnParticle("minecraft:villager_happy", { x: e.location.x + Math.random() - 0.5, y: e.location.y + 1 + Math.random(), z: e.location.z + Math.random() - 0.5 });
  p.sendMessage(WORDS.camp.freed);
}

/** What a click on one does, or nothing: then its window opens. */
export function touched(p, e, item) {
  const job = jobOf(e), sneaks = p.isSneaking;
  if (item && /:(lead|name_tag)$/.test(item.typeId)) return undefined;
  if (job === "captive") return () => free(p, e);
  if (e.getProperty("ls:asleep")) return () => p.sendMessage(WORDS.worker.asleep);
  if (settles(job) && item && foodIn(item)) return () => feed(p, e, item);
  if (sneaks && !item) return () => asks(p, e, "bed");
  if (settles(job) && item && isChest(item.typeId)) return () => asks(p, e, "chest");
  if (job === "survivor") return () => {
    const stay = e.getDynamicProperty("ls:friend") === p.id;
    e.setDynamicProperty("ls:friend", stay ? undefined : p.id);
    e.setDynamicProperty("ls:home", cell(e.location));
    p.sendMessage(WORDS.camp[stay ? "waits" : "follows"]);
  };
  return undefined;
}

const dark = () => {
  const t = world.getTimeOfDay();
  return t > 12600 && t < 23400;
};

function wake(e) {
  if (e.getProperty("ls:asleep")) e.setProperty("ls:asleep", false);
}

/** What it does besides its work, every few ticks. Whether that is all it does now. */
export function lives(s) {
  const { e } = s, job = jobOf(e), dim = e.dimension, t = system.currentTick;
  if (job === "captive") {
    const at = e.getDynamicProperty("ls:home"), spot = { x: at.x + 0.5, y: at.y, z: at.z + 0.5 };
    if (far(e.location, spot) > 0.15) e.teleport(spot);
    return true;
  }
  if (job === "survivor") {
    const p = dim.getPlayers().find((q) => q.id === e.getDynamicProperty("ls:friend"));
    if (t % 20 === 0) {
      const post = nearest(dim, cell(e.location), 10, 4, POSTS, (q) => !get(dim, q)?.permutation.getState("ls:taken"));
      if (post) return settle(e, post), true;
    }
    const gap = p ? far(p.location, e.location) : 0;
    if (gap > 24) {
      const to = beside(dim, p.location);
      if (to) e.teleport(to);
    } else walk(s, gap > 3.5 ? p.location : undefined);
    return true;
  }
  const home = e.getDynamicProperty("ls:home") ?? cell(e.location);
  let bed = e.getDynamicProperty("ls:bed");
  // Squeezed into a wall of its small hut: back out of it.
  const head = t % 20 === 0 && !e.getProperty("ls:asleep") && get(dim, { ...cell(e.location), y: Math.floor(e.location.y) + 1 });
  if (head && !fitsIn(head)) {
    const out = beside(dim, home);
    if (out) e.teleport(out);
  }
  if (t % 20 === 0 && get(dim, home)) {
    if (bed && !same(bedAt(dim, bed), bed)) e.setDynamicProperty("ls:bed", (bed = undefined));
    if (!bed) e.setDynamicProperty("ls:bed", (bed = bedNear(dim, home, e)));
    // A hut is its post, any other house is the bed in it.
    if (!hut(get(dim, home))) {
      if (!bed) {
        vacate(e);
        empty(e);
        hire(e, "survivor", cell(e.location), 0);
        return true;
      }
      if (!same(home, bed)) e.setDynamicProperty("ls:home", bed);
    }
  }
  if (job === "hunter" && paidFor(e) > 0 && !e.getProperty("ls:asleep") && guard(s)) return true;
  if (!bed || !dark() || (s.up ?? 0) > t) return wake(e), false;
  return sleeps(s, bed);
}

/** To bed after dark, up again with the sun. */
function sleeps(s, bed) {
  const { e } = s, b = get(e.dimension, bed);
  if (!isBed(b)) return false;
  const [dx, dz] = [[0, -1], [1, 0], [0, 1], [-1, 0]][b.permutation.getState("direction")];
  const lies = { x: bed.x + 0.5 + dx * 1.3, y: bed.y + 0.5625, z: bed.z + 0.5 + dz * 1.3 }, gap = far(e.location, lies);
  if (e.getProperty("ls:asleep")) {
    if (gap > 0.1) e.teleport(lies, { rotation: { x: 0, y: (Math.atan2(-dx, dz) * 180) / Math.PI } });
    const h = e.getComponent("minecraft:health");
    if (system.currentTick % 100 === 0 && h.currentValue < h.effectiveMax) h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + 1));
    return true;
  }
  s.tired = (s.tired ?? 0) + 5;
  if (gap < 2.2 || s.tired > 500) {
    s.tired = 0;
    walk(s);
    e.teleport(lies, { rotation: { x: 0, y: (Math.atan2(-dx, dz) * 180) / Math.PI } });
    e.setProperty("ls:asleep", true);
  } else walk(s, { x: bed.x + 0.5 + dx, y: bed.y, z: bed.z + 0.5 + dz });
  return true;
}
/** Nobody sleeps through a blow. */
export function hurt(e) {
  if (!e?.isValid || e.typeId !== "ls:worker" || !e.getProperty("ls:asleep")) return;
  wake(e);
  for (const s of everybody()) if (s.e.id === e.id) s.up = system.currentTick + 200;
}

/** The hunter keeps what is wild and mad away from the camp. */
function guard(s) {
  const { e } = s, at = e.location, foe = e.dimension.getEntities({ families: ["monster"], excludeFamilies: ["ls_tame"], location: at, maxDistance: 16, closest: 1 })[0];
  if (!foe || Math.abs(foe.location.y - at.y) > 6 || !sees(e, foe)) return false;
  walk(s);
  if ((s.draws ?? 0) > system.currentTick) return true;
  s.draws = system.currentTick + 30;
  shoot(e, foe);
  return true;
}
function sees(e, foe) {
  const a = e.getHeadLocation(), b = foe.getHeadLocation(), d = far(a, b);
  if (d < 1) return true;
  try {
    return !e.dimension.getBlockFromRay(a, { x: (b.x - a.x) / d, y: (b.y - a.y) / d, z: (b.z - a.z) / d }, { maxDistance: d, includePassableBlocks: false });
  } catch (err) {
    return false;
  }
}
export function shoot(e, foe) {
  const h = e.getHeadLocation(), x = foe.location.x - h.x, z = foe.location.z - h.z, y = foe.location.y + 0.7 - h.y, flat = Math.hypot(x, z) || 1, d = Math.hypot(flat, y + flat * 0.12);
  e.teleport(e.location, { facingLocation: foe.location });
  const a = e.dimension.spawnEntity("minecraft:arrow", { x: h.x + (x / flat) * 0.6, y: h.y, z: h.z + (z / flat) * 0.6 }), fly = a.getComponent("minecraft:projectile");
  fly.owner = e;
  fly.shoot({ x: (x / d) * 1.6, y: ((y + flat * 0.12) / d) * 1.6, z: (z / d) * 1.6 }, { uncertainty: 2 });
  e.dimension.playSound("random.bow", e.location);
}

// ---------------------------------------------------------------- work

const again = new Map();
const rests = (e) => (again.get(e.id) ?? 0) > system.currentTick;
const wait = (e, ticks) => again.set(e.id, system.currentTick + ticks);
const holds = (bag) => bag.emptySlotsCount < bag.size;

function hunt(me) {
  const { e, dim, home, bag } = me;
  if (holds(bag)) return store(me);
  if (dark()) return "night";
  if (rests(e)) return "rests";
  // Out of the camp to where the animals are.
  const turn = Math.random() * Math.PI * 2, x = Math.floor(home.x + Math.cos(turn) * 14), z = Math.floor(home.z + Math.sin(turn) * 14), top = dim.getTopmostBlock({ x, z });
  if (!top) return "rests";
  return { at: { x, y: top.y + 1, z }, act() {
    wait(e, TRIP);
    dim.playSound("random.bow", e.location);
    // There is little to hunt in winter.
    const winter = dim.id === "minecraft:overworld" && coldAt(home.x, home.y, home.z);
    if (winter && Math.random() < 0.33) return;
    bag.addItem(new ItemStack("ls:game_meat", winter ? 1 : 1 + W.rnd(3)));
    if (Math.random() < 0.5) bag.addItem(new ItemStack("ls:hide"));
    if (Math.random() < 0.33) bag.addItem(new ItemStack(Math.random() < 0.5 ? "minecraft:feather" : "minecraft:bone", 1 + W.rnd(2)));
  } };
}

const health = (e) => e.getComponent("minecraft:health");
const tame = (e) => e.hasTag("ls_tame") || !!e.getComponent("minecraft:is_tamed") || e.getComponent("minecraft:tameable")?.isTamed === true;
const ill = (e) => health(e).currentValue < health(e).effectiveMax || (e.typeId === "minecraft:player" && Wounds.any(e));
function heal(me) {
  const { e, dim, home, bag, chest } = me;
  if (!rests(e)) {
    let worst;
    const part = (o) => health(o).currentValue / health(o).effectiveMax;
    for (const o of dim.getEntities({ location: home, maxDistance: 16, excludeTypes: ["minecraft:item"] })) {
      if (!health(o) || !(o.typeId === "minecraft:player" || (o.typeId === "ls:worker" && jobOf(o) !== "captive") || tame(o)) || !ill(o)) continue;
      if (!worst || part(o) < part(worst)) worst = o;
    }
    if (worst) return { at: cell(worst.location), who: worst, act() {
      wait(e, 60);
      const h = health(worst);
      h.setCurrentValue(Math.min(h.effectiveMax, h.currentValue + 4));
      if (worst.typeId === "minecraft:player") Wounds.cure(worst);
      const { x, y, z } = worst.location;
      for (let i = 0; i < 4; i++) dim.spawnParticle("minecraft:heart_particle", { x: x + Math.random() - 0.5, y: y + 1.8, z: z + Math.random() - 0.5 });
      dim.playSound("dig.cloth", worst.location, { pitch: 1.3 });
    } };
  }
  if (holds(bag)) return store(me);
  const FIBER = "ls:plant_fiber", c = chest.get();
  if (count(c, (id) => id === "ls:leaf_bandage") < READY && count(c, (id) => id === FIBER) >= 2) return { at: chest.at, act() {
    const from = chest.get();
    if (count(from, (id) => id === FIBER) < 2) return;
    uses(from, FIBER, 2);
    bag.addItem(new ItemStack("ls:leaf_bandage"));
  } };
  return "healthy";
}

function uses(c, id, n) {
  for (const [i, s] of slots(c)) {
    if (s.typeId !== id || n <= 0) continue;
    const some = Math.min(n, s.amount);
    n -= some;
    if (s.amount > some) {
      s.amount -= some;
      c.setItem(i, s);
    } else c.setItem(i, undefined);
  }
}

const MAKES = [["minecraft:stick", "ls:flint_shard", "minecraft:feather"], ["minecraft:stick", "minecraft:flint", "minecraft:feather"]];
const worn = (c) => [...slots(c)].find(([, s]) => (s.getComponent("minecraft:durability")?.damage ?? 0) > 0);
function craft(me) {
  const { e, dim, bag, chest } = me;
  if (holds(bag)) return store(me);
  if (rests(e)) return "rests";
  const c = chest.get(), has = (box, list) => list.every((id) => count(box, (x) => x === id) > 0);
  if (worn(c)) return { at: chest.at, act() {
    wait(e, 100);
    const from = chest.get(), found = worn(from);
    if (!found) return;
    const [i, s] = found, d = s.getComponent("minecraft:durability");
    d.damage = Math.max(0, d.damage - Math.max(5, Math.floor(d.maxDurability / 25)));
    from.setItem(i, s);
    dim.playSound("block.grindstone.use", chest.at, { volume: 0.4, pitch: 1.3 });
  } };
  const list = MAKES.find((m) => has(c, m));
  if (list && count(c, (id) => id === "minecraft:arrow") < 64) return { at: chest.at, act() {
    wait(e, 200);
    const from = chest.get();
    if (!has(from, list)) return;
    for (const id of list) uses(from, id, 1);
    bag.addItem(new ItemStack("minecraft:arrow", 4));
  } };
  return "whole";
}

function tend(me) {
  const { e, dim, home, bag, chest } = me;
  if (rests(e)) return "rests";
  let why = "no_beasts";
  for (const b of dim.getEntities({ location: home, maxDistance: 16, tags: ["ls_tame"] })) {
    why = "idle";
    if (!Taming.wantsCare(b)) continue;
    const likes = (id) => Taming.eats(b, id);
    if (count(bag, likes)) return { at: cell(b.location), who: b, act() {
      wait(e, 200);
      const meal = [...slots(bag)].find(([, s]) => likes(s.typeId));
      if (!meal) return;
      uses(bag, meal[1].typeId, 1);
      Taming.cared(b);
    } };
    if (!count(chest.get(), likes)) {
      why = "no_beast_food";
      continue;
    }
    return { at: chest.at, act() {
      const from = chest.get();
      if (from) move(from, bag, likes, 4);
      lid(dim, chest.at);
    } };
  }
  return holds(bag) ? store(me) : why;
}

export const WORK = { hunter: hunt, healer: heal, crafter: craft, tamer: tend };
