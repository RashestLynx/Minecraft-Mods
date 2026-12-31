import { world, system, ItemStack, BlockPermutation, EnchantmentTypes } from "@minecraft/server";
import { SAME, MSG, NAMES } from "./words.js";
import { LOOKS } from "./places.js";

/**
 * What lies in the blocks of Flintfall. A block of our own cannot remember anything on Bedrock, so each one that holds
 * something has a note in the world, found by where it stands, and unseen helpers that show what is in it.
 */
export const F = (n) => (n.includes(":") ? n : SAME[n] ?? `flintfall:${n}`);
export const T = (k, ...a) => (MSG[k] ?? k).replace(/%s|%%/g, (m) => (m === "%%" ? "%" : String(a.shift())));
export const say = (p, k, ...a) => p?.isValid && p.onScreenDisplay.setActionBar(T(k, ...a));
export const tell = (p, text) => p?.isValid && p.onScreenDisplay.setActionBar(text);
export const free = (p) => p.getGameMode() === "Creative";
export const pick = (list) => list[Math.floor(Math.random() * list.length)];
export const nameOf = (id) => NAMES[id.replace(/^flintfall:/, "")] ?? id.replace(/^.*:/, "").replace(/_/g, " ").replace(/\b\w/g, (c) => c.toUpperCase());

// ---------------------------------------------------------------- hands and pockets

export const bag = (p) => p.getComponent("minecraft:inventory")?.container;
export const held = (p) => bag(p)?.getItem(p.selectedSlotIndex);
export const setHeld = (p, s) => bag(p)?.setItem(p.selectedSlotIndex, s);
export const stack = (n, count = 1) => new ItemStack(F(n), count);
export const drop = (dim, at, s) => s && dim.spawnItem(s, at);

/** Takes some of what is held; creative hands never run out. */
export function use(p, n = 1) {
  if (free(p)) return;
  const s = held(p);
  if (!s) return;
  if (s.amount > n) {
    s.amount -= n;
    setHeld(p, s);
  } else setHeld(p, undefined);
}

export function give(p, s) {
  if (!s) return;
  const max = s.maxAmount;
  for (let left = s.amount; left > 0; left -= max) {
    const one = s.clone();
    one.amount = Math.min(max, left);
    const over = bag(p)?.addItem(one);
    if (over) p.dimension.spawnItem(over, p.location);
  }
}

/** Swaps one of what is held for something else. */
export function swap(p, s) {
  const h = held(p);
  if (h && h.amount === 1 && !free(p)) return setHeld(p, s);
  use(p);
  give(p, s);
}

export function wear(p, n = 1) {
  if (free(p)) return;
  const s = held(p), d = s?.getComponent("minecraft:durability");
  if (!d) return;
  const lasts = s.getComponent("minecraft:enchantable")?.getEnchantment("unbreaking")?.level ?? 0;
  for (; n > 0; n--) if (Math.random() * (lasts + 1) < 1) d.damage < d.maxDurability ? d.damage++ : 0;
  if (d.damage >= d.maxDurability) {
    setHeld(p, undefined);
    p.playSound("random.break");
  } else setHeld(p, s);
}

/** An item as plain data, and back. */
export function pack(s) {
  if (!s) return undefined;
  const o = { i: s.typeId, n: s.amount }, d = s.getComponent("minecraft:durability")?.damage, lore = s.getLore(), ench = s.getComponent("minecraft:enchantable")?.getEnchantments() ?? [], own = s.getDynamicPropertyIds();
  if (d) o.d = d;
  if (s.nameTag) o.t = s.nameTag;
  if (lore.length) o.l = lore;
  if (ench.length) o.e = ench.map((e) => [e.type.id, e.level]);
  if (own.length) o.p = Object.fromEntries(own.map((k) => [k, s.getDynamicProperty(k)]));
  return o;
}
export function unpack(o) {
  if (!o) return undefined;
  let s;
  try {
    s = new ItemStack(o.i, 1);
  } catch (e) {
    return undefined;
  }
  s.amount = Math.min(s.maxAmount, Math.max(1, o.n));
  if (o.d) s.getComponent("minecraft:durability").damage = o.d;
  if (o.t) s.nameTag = o.t;
  if (o.l) s.setLore(o.l);
  if (o.e) for (const [type, level] of o.e) try { s.getComponent("minecraft:enchantable").addEnchantment({ type: EnchantmentTypes.get(type), level }); } catch (e) {}
  if (o.p) for (const [k, v] of Object.entries(o.p)) s.setDynamicProperty(k, v);
  return s;
}
/** Piles too big for one stack come apart again. */
export function heap(o, count = o.n) {
  const out = [], max = unpack(o)?.maxAmount ?? 64;
  for (; count > 0; count -= max) out.push(unpack({ ...o, n: Math.min(max, count) }));
  return out;
}
export const count = (id, n) => (n > 0 ? heap({ i: F(id), n }, n) : []);
/** Whether two would lie in one pile. */
export const alike = (o, s) => !!o && !!s && JSON.stringify({ ...o, n: 0 }) === JSON.stringify({ ...pack(s), n: 0 });

// ---------------------------------------------------------------- the notes

const PRE = "ff:", sites = new Map(), kinds = new Map();
const keyOf = (dim, { x, y, z }) => `${PRE}${dim.id.replace("minecraft:", "")}|${x}|${y}|${z}`;
let loaded = false;

/**
 * What a kind of block does. fresh: its first note, click(site, player, held, {at, sneak}), drops(site): what falls out,
 * shows(site): what is seen in it, tick(site, ticks) and every: how often, floor: whether it needs ground below,
 * again: ticks between two clicks while the button is held, placed: noted as soon as it stands, bare: never noted.
 */
export function define(names, how) {
  for (const n of [].concat(names)) kinds.set(n.includes(":") ? n : `flintfall:${n}`, how);
}
export const kindOf = (id) => kinds.get(id);

export class Site {
  constructor(key, note) {
    const [dim, x, y, z] = key.slice(PRE.length).split("|");
    Object.assign(this, { key, dim: world.getDimension(dim), x: +x, y: +y, z: +z, id: note.b, d: note.d, ents: undefined, dirty: false });
  }
  get kind() { return kinds.get(this.id); }
  get pos() { return { x: this.x, y: this.y, z: this.z }; }
  /** The block itself, if it is loaded. */
  get block() {
    try {
      return this.dim.getBlock(this.pos);
    } catch (e) {
      return undefined;
    }
  }
  at(x = 0.5, y = 0.5, z = 0.5) { return { x: this.x + x, y: this.y + y, z: this.z + z }; }
  state(k) { return this.block?.permutation.getState(k.includes(":") ? k : `flintfall:${k}`); }
  set(k, v) {
    const b = this.block;
    if (b && b.permutation.getState(`flintfall:${k}`) !== v) b.setPermutation(b.permutation.withState(`flintfall:${k}`, v));
  }
  sound(id, pitch = 1, volume = 0.7) { this.dim.playSound(id, this.at(), { pitch, volume }); }
  puff(id, at = [0.5, 0.5, 0.5]) { try { this.dim.spawnParticle(id, this.at(...at)); } catch (e) {} }
  drop(s, at = [0.5, 0.6, 0.5]) { for (const one of [].concat(s ?? [])) one && this.dim.spawnItem(one, this.at(...at)); }
  save() { this.dirty = true; }
  /** Changed in a way that shows. */
  sync() {
    this.dirty = true;
    draw(this);
  }
  write() {
    this.dirty = false;
    world.setDynamicProperty(this.key, JSON.stringify({ b: this.id, d: this.d }));
  }
  /** Gone for good, with the block. */
  forget() {
    sites.delete(this.key);
    world.setDynamicProperty(this.key, undefined);
    this.wipe();
  }
  wipe() {
    for (const e of this.ents ?? found(this)) if (e.isValid) e.remove();
    this.ents = undefined;
  }
  /** Takes the block away without its contents. */
  clear() {
    this.forget();
    this.block?.setType("minecraft:air");
  }
}

function load() {
  if (loaded) return;
  loaded = true;
  for (const key of world.getDynamicPropertyIds()) if (key.startsWith(PRE)) try { sites.set(key, new Site(key, JSON.parse(world.getDynamicProperty(key)))); } catch (e) { world.setDynamicProperty(key, undefined); }
}

/** The note of a block; made on first use. */
export function site(block) {
  load();
  const kind = block && kinds.get(block.typeId);
  if (!kind) return undefined;
  const key = keyOf(block.dimension, block);
  let s = sites.get(key);
  if (s && s.id !== block.typeId) s = gone(s);
  if (!s) {
    s = new Site(key, { b: block.typeId, d: kind.fresh?.() ?? {} });
    if (kind.bare) return s;
    sites.set(key, s);
    s.dirty = true;
  }
  return s;
}
export const siteAt = (dim, pos) => {
  try {
    return site(dim.getBlock(pos));
  } catch (e) {
    return undefined;
  }
};
/** Somebody put a block down. */
export function placed(block) {
  if (!kinds.get(block.typeId)?.placed) return;
  const s = site(block);
  draw(s);
}
export const known = () => (load(), sites.values());

/** The block is no longer there: what was in it falls out. */
export function gone(s, quiet) {
  if (!sites.has(s.key)) return undefined;
  const out = quiet ? [] : s.kind?.drops?.(s) ?? [];
  s.kind?.gone?.(s);
  s.forget();
  s.drop(out);
  return undefined;
}
export function broken(block, player) {
  load();
  const s = sites.get(keyOf(block.dimension, block));
  if (s && s.block?.typeId !== s.id) gone(s, player && free(player) && !s.kind?.keeps);
}

// ---------------------------------------------------------------- what is seen in it

const TAG = "flintfall:of";
const found = (s) => s.dim.getEntities({ families: ["ff_show"], location: s.at(), maxDistance: 3 }).filter((e) => e.getDynamicProperty(TAG) === s.key);
const HALF = [0n, 16n, 32n, 48n];
export const part = (v, i) => Number((v >> HALF[i]) & 0xffffn);

/** Brings the helpers of a block in line with what its kind wants shown. */
export function draw(s) {
  const want = s.kind?.shows?.(s) ?? [];
  if (!s.block) return;
  let have = s.ents ?? found(s);
  if (have.some((e) => !e.isValid) || have.length !== want.length || want.some((w, i) => have[i].typeId !== w.type)) {
    for (const e of have) if (e.isValid) e.remove();
    have = want.map((w) => {
      const e = s.dim.spawnEntity(w.type, s.at(...w.at));
      e.setDynamicProperty(TAG, s.key);
      return e;
    });
  }
  s.ents = have;
  want.forEach((w, i) => {
    const e = have[i], to = s.at(...w.at), l = e.location;
    if (Math.hypot(to.x - l.x, to.y - l.y, to.z - l.z) > 0.001) e.teleport(to);
    if (w.yaw !== undefined && Math.abs(e.getRotation().y - w.yaw) > 1) e.setRotation({ x: 0, y: w.yaw });
    for (const [k, v] of Object.entries(w.set)) if (e.getProperty(`flintfall:${k}`) !== v) e.setProperty(`flintfall:${k}`, v);
    if (w.item !== undefined && e.getDynamicProperty("flintfall:item") !== w.item) {
      e.setDynamicProperty("flintfall:item", w.item);
      try {
        e.runCommand(`replaceitem entity @s slot.weapon.mainhand 0 ${w.item}`);
      } catch (x) {}
    }
  });
}
/** An item lying or standing in the block. */
export const lying = (item, at, { size = 0.5, flat = 1, yaw = 0 } = {}) => ({ type: "flintfall:show", item, at, yaw, set: { size, flat } });
/** A layer of small cells. */
export const cells = (look, fill, at, { marks = 0n, green = false, high = 1, wide = 1 } = {}) => ({ type: "flintfall:grid", at, yaw: 180,
  set: { look: Math.max(0, LOOKS.indexOf(look)), green, high, wide, ...Object.fromEntries([0, 1, 2, 3].flatMap((i) => [[`f${i}`, part(fill, i)], [`m${i}`, part(marks, i)]])) } });

// ---------------------------------------------------------------- the clock

const near = (s, players, r = 72) => players.some((p) => p.dimension.id === s.dim.id && Math.abs(p.location.x - s.x) < r && Math.abs(p.location.z - s.z) < r);
let told = 0, since;
/** Ticks this world has been played, which no command and no night's sleep changes. */
export const clock = () => (since ??= (world.getDynamicProperty("flintfall:time") ?? 0) - system.currentTick) + system.currentTick;
export function tick() {
  const t = system.currentTick;
  load();
  if (t % 5 === 0) {
    const players = world.getAllPlayers();
    for (const s of [...sites.values()]) {
      const k = s.kind, every = k?.every ?? 20;
      if (t % (every < 5 ? 5 : every) || !near(s, players)) continue;
      const b = s.block;
      if (!b) continue;
      try {
        if (b.typeId !== s.id) gone(s);
        else if (k.floor !== false && t % 20 === 0 && unheld(b, k)) {
          const block = [b.x, b.y, b.z].join(" ");
          gone(s);
          s.dim.runCommand(`setblock ${block} air destroy`);
        } else {
          if (!s.ents) draw(s);
          k.tick?.(s, every < 5 ? 5 : every);
        }
      } catch (e) {
        if (told++ < 20) console.warn(`Stone Age Mod: ${s.id} ${e} ${e.stack}`);
      }
    }
  }
  if (t % 100 === 0) save();
}
/** Nothing below to stand on. */
function unheld(b, k) {
  const low = b.below();
  return !!low && (low.isAir || low.isLiquid) && !k.on?.(low);
}
export function save() {
  world.setDynamicProperty("flintfall:time", clock());
  for (const s of sites.values()) if (s.dirty) s.write();
}
/** A helper whose block is no more. */
export function stray(e) {
  const key = e.getDynamicProperty(TAG);
  if (key && loaded && !sites.has(key)) e.remove();
}

// ---------------------------------------------------------------- clicks

const last = new Map();
/** Where in a block a click went. On its sides the game tells the height upside down (measured in 1.26.71). */
export const spot = (f, face) => ({ x: f?.x ?? 0.5, y: f ? (/^(Up|Down)$/.test(face) ? f.y : 1 - f.y) : 0.5, z: f?.z ?? 0.5 });
/** Whether a click on one of our blocks was taken. */
export function clicked(e) {
  const { player, block, itemStack, faceLocation: f, isFirstEvent, blockFace } = e, kind = kinds.get(block.typeId);
  if (!kind?.click) return false;
  const sneak = player.isSneaking;
  if (sneak && kind.pass?.(itemStack)) return false;
  const t = system.currentTick, was = last.get(player.id) ?? 0;
  if (isFirstEvent === false && (!kind.again || t - was < kind.again)) return true;
  last.set(player.id, t);
  const dim = block.dimension, pos = { x: block.x, y: block.y, z: block.z }, at = spot(f, blockFace);
  system.run(() => {
    try {
      const s = player.isValid && siteAt(dim, pos);
      if (s) kind.click(s, player, held(player), { at, sneak, face: blockFace });
    } catch (x) {
      console.warn(`Stone Age Mod: ${x} ${x.stack}`);
    }
  });
  return true;
}
export const place = (dim, pos, name, states) => {
  dim.getBlock(pos)?.setPermutation(BlockPermutation.resolve(`flintfall:${name}`, states));
  return siteAt(dim, pos);
};
