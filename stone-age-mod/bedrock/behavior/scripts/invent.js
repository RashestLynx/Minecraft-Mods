import { world, system, MolangVariableMap, ItemStack } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import * as W from "./world.js";
import * as Frost from "./frost.js";
import { later } from "./later.js";
import * as Photos from "./photos.js";
import { WORDS, MELTS, RECORDS } from "./inventwords.js";

/** What people invented, age by age: plow and sundial, steam engine and telegraph, photo camera, generator, light bulb, radio and record player, security camera, computer and drone. */
export const REACH = 24, COAL = 4800, FULL = COAL * 16, LOAD = 8, STEAM = 100, FAR = 64, RESTS = 400;
const SEES = 12, HEARD = 16, KNOWS = 48, KEY = "ls:inventions", FLYING = "ls:flying_drone";
const KINDS = ["sundial", "steam_engine", "telegraph", "generator", "light_bulb", "radio", "record_player", "security_camera", "computer"];
const STATIONS = [["cat", "C418 - cat"], ["blocks", "C418 - blocks"], ["stal", "C418 - stal"], ["mellohi", "C418 - mellohi"], ["otherside", "Lena Raine - otherside"]];
/** How long the game's own discs play, in seconds. */
const DISCS = { 13: 178, cat: 185, blocks: 345, chirp: 185, far: 174, mall: 197, mellohi: 96, stal: 150, strad: 188, ward: 251, 11: 71, wait: 238, otherside: 195, 5: 178, pigstep: 149, relic: 218, creator: 176, creator_music_box: 73, precipice: 299, tears: 175, lava_chicken: 135 };
const BURNS = new Set(["minecraft:coal", "minecraft:charcoal"]);
const LOOKS = { north: { x: 0, z: 1 }, south: { x: 0, z: -1 }, east: { x: -1, z: 0 }, west: { x: 1, z: 0 } };
const AROUND = ["n", "ne", "e", "se", "s", "sw", "w", "nw"];

// ---------------------------------------------------------------- where they stand

/** By place: k kind, o owner, u how long it still runs or plays, i what melts or the record that is in it, n how much or which station. Kept with the world, so that they find each other over any distance. */
let spots, changed = false;
const at = (b) => `${b.dimension.id}|${b.x},${b.y},${b.z}`;

export function all(kind, dim) {
  if (!spots) {
    try {
      spots = new Map(Object.entries(JSON.parse(world.getDynamicProperty(KEY) ?? "{}")));
    } catch {
      spots = new Map();
    }
  }
  const out = [];
  for (const [key, s] of spots) if (s.k === kind && key.startsWith(dim.id + "|")) {
    const [x, y, z] = key.slice(dim.id.length + 1).split(",").map(Number);
    out.push({ s, at: { x, y, z } });
  }
  return out;
}

/** What is known about this machine. One that nobody wrote down yet is written down now. */
export function spot(b) {
  const kind = b.typeId.slice(3), key = at(b);
  all(kind, b.dimension);
  let s = spots.get(key);
  if (s?.k !== kind) spots.set(key, (s = { k: kind })), (changed = true);
  return s;
}

function save() {
  if (!spots || !changed) return;
  world.setDynamicProperty(KEY, JSON.stringify(Object.fromEntries(spots)));
  changed = false;
}

// ---------------------------------------------------------------- small things

/** A text with things in it that each player reads in their own language. */
function text(key, ...given) {
  const out = [];
  WORDS[key].split("%s").forEach((t, i) => (i && out.push(typeof given[i - 1] === "object" ? given[i - 1] : { text: `${given[i - 1]}` }), t && out.push({ text: t })));
  return { rawtext: out };
}

const says = (p, key, ...given) => p?.onScreenDisplay?.setActionBar(text(key, ...given));
const free = (p) => p.getGameMode() === "Creative";
const box = (p) => p.getComponent("minecraft:inventory").container;
const middle = (q) => ({ x: q.x + 0.5, y: q.y + 0.5, z: q.z + 0.5 });
const flat = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
const minutes = (t) => Math.max(1, Math.round(t / 1200));
const lit = (b, on) => b.permutation.getState("ls:lit") !== on && b.setPermutation(b.permutation.withState("ls:lit", on));
const named = (e) => ({ translate: e.localizationKey ?? `entity.${e.typeId.replace("minecraft:", "")}.name` });
const block = (dim, q) => {
  try {
    return dim.getBlock(q);
  } catch {
    return undefined; // Outside of the world.
  }
};

function take(p, i, n) {
  if (free(p)) return;
  const c = box(p), s = c.getItem(i);
  if (s.amount > n) (s.amount -= n), c.setItem(i, s);
  else c.setItem(i);
}

/** The tool in the hand gets older by so much. */
function wear(p, n) {
  if (free(p)) return;
  const c = box(p), i = p.selectedSlotIndex, s = c.getItem(i), d = s?.getComponent("minecraft:durability");
  if (!d) return;
  if (d.damage + n >= d.maxDurability) return c.setItem(i), p.dimension.playSound("random.break", p.location);
  d.damage += n;
  c.setItem(i, s);
}

/** Like on a real sundial, only the hour. */
export function clock(day) {
  const h = (Math.floor((day + 500) / 1000) + 6) % 24;
  return `${h % 12 || 12} ${h < 12 ? "AM" : "PM"}`;
}

/** North is where z gets smaller. */
export const way = (x, z) => AROUND[(((Math.round((Math.atan2(x, -z) * 4) / Math.PI) % 8) + 8) % 8)];
const open = (dim, q) => (dim.getTopmostBlock({ x: Math.floor(q.x), z: Math.floor(q.z) })?.y ?? -99) <= q.y;

/** The generators nearby that run. */
export const power = (b) => all("generator", b.dimension).filter((g) => g.s.u > 0 && flat(g.at, b) <= REACH + 0.5);

/** Everything dangerous, the nearest first. */
function enemies(dim, from, within) {
  return dim.getEntities({ location: from, maxDistance: within, families: ["monster"], excludeTags: ["ls_tame"] }).filter((e) => e.isValid).sort((a, b) => flat(a.location, from) - flat(b.location, from));
}

/** Zombie 3, Creeper 1 */
function count(list) {
  const n = new Map();
  for (const e of list) n.set(e.typeId, { name: named(e), many: (n.get(e.typeId)?.many ?? 0) + 1 });
  return { rawtext: [...n.values()].flatMap((o, i) => [...(i ? [{ text: ", " }] : []), o.name, { text: ` ${o.many}` }]) };
}

// ---------------------------------------------------------------- what they do on their own

const seen = [], told = new Map();

function watch(b) {
  const s = spot(b), d = LOOKS[b.permutation.getState("minecraft:cardinal_direction")], c = middle(b), eye = { x: c.x + d.x * 0.6, y: c.y + 0.2, z: c.z + d.z * 0.6 }, now = system.currentTick;
  if (!s.o) return;
  for (const [k, t] of told) if (t < now) told.delete(k);
  for (const e of enemies(b.dimension, eye, SEES)) {
    const key = at(b) + e.id;
    if (told.has(key)) continue;
    const h = e.getHeadLocation(), far = flat(h, eye);
    if (far > 0.5 && b.dimension.getBlockFromRay(eye, { x: (h.x - eye.x) / far, y: (h.y - eye.y) / far, z: (h.z - eye.z) / far }, { maxDistance: far, includePassableBlocks: false, includeLiquidBlocks: false })) continue;
    told.set(key, now + 1200);
    seen.push({ owner: s.o, what: named(e), at: { x: b.x, y: b.y, z: b.z } });
    if (seen.length > 60) seen.shift();
    const p = world.getEntity(s.o);
    if (p?.isValid) p.sendMessage(text("camera", b.x, b.y, b.z, named(e)));
    b.dimension.playSound("note.bit", c, { volume: 0.5, pitch: 1.8 });
  }
}

function ticks(b) {
  const kind = b.typeId.slice(3), c = middle(b), dim = b.dimension;
  if (kind === "light_bulb" || kind === "computer") return lit(b, power(b).length > 0);
  if (kind === "security_camera") return watch(b);
  if (kind === "record_player") return spins(b);
  const s = spot(b), on = s.u > 0;
  if (kind === "generator") {
    lit(b, on);
    if (on) dim.spawnParticle("minecraft:basic_smoke_particle", { x: c.x, y: b.y + 1, z: c.z });
  } else if (kind === "steam_engine") {
    if (s.n && on) {
      dim.spawnParticle("minecraft:campfire_smoke_particle", { x: c.x, y: b.y + 1.4, z: c.z });
      dim.playSound("tile.piston.out", c, { volume: 0.3, pitch: 0.6 });
    } else if (s.n) {
      const made = MELTS[s.i], n = s.n * 2;
      delete s.n, delete s.i, (changed = true);
      lit(b, false);
      if (made) dim.spawnItem(new ItemStack(made, n), { x: c.x, y: b.y + 1.2, z: c.z });
      dim.playSound("random.fizz", c, { volume: 0.6, pitch: 1.4 });
    } else lit(b, false);
  }
}

/** What runs gets used up, whether anybody is there or not. */
export function tick() {
  if (spots && system.currentTick % 20 === 0) for (const s of spots.values()) if (s.u > 0) (s.u = Math.max(0, s.u - 20)), (changed = true);
  if (system.currentTick % 100 === 0) save();
  if (system.currentTick % 2 === 0) for (const [id, o] of flying) fly(id, o);
}

/** It was broken: what was in it comes out, and the music ends. */
function gone({ block: b, dimension: dim, brokenBlockPermutation }) {
  const key = at(b), s = (all("", dim), spots.get(key));
  if (!s) return;
  spots.delete(key), (changed = true);
  if (s.k === "steam_engine" && s.n) dim.spawnItem(new ItemStack(s.i, s.n), middle(b));
  if (s.k === "record_player" && s.i) hush(b, s.i), dim.spawnItem(new ItemStack(s.i), middle(b));
  if (s.k === "radio" && s.n) quiet(b, s.n);
}

// ---------------------------------------------------------------- what they do for somebody

const quiet = (b, n) => b.dimension.runCommand(`stopsound @a[x=${b.x},y=${b.y},z=${b.z},r=80] record.${STATIONS[n - 1][0]}`);
/** What a record is called to the game, its name, and how long it plays. Nothing where it is no record. */
export function song(id) {
  if (RECORDS[id]) return [`ls.${id.slice(3)}`, `Stone Age Mod - ${RECORDS[id][0]}`, RECORDS[id][1]];
  const n = /^minecraft:music_disc_(.+)$/.exec(id ?? "")?.[1];
  return n && [`record.${n}`, { translate: `item.record_${n}.desc` }, DISCS[n] ?? 180];
}
const hush = (b, id) => b.dimension.runCommand(`stopsound @a[x=${b.x},y=${b.y},z=${b.z},r=80] ${song(id)[0]}`);

/** Begins again when the record is over, as long as there is power. */
function spins(b) {
  const s = spot(b), on = !!s.i && power(b).length > 0, c = middle(b);
  if (on && !(s.u > 0)) {
    (s.u = song(s.i)[2] * 20), (changed = true);
    b.dimension.playSound(song(s.i)[0], c, { volume: 4 });
  } else if (!on && s.u > 0) {
    (s.u = 0), (changed = true);
    if (s.i) hush(b, s.i);
  }
  lit(b, on);
  if (!on) return;
  const color = new MolangVariableMap();
  color.setColorRGB("variable.note_color", { red: Math.random(), green: 0.5 + Math.random() * 0.5, blue: Math.random() });
  b.dimension.spawnParticle("minecraft:note_particle", { x: c.x, y: b.y + 0.9, z: c.z }, color);
}

const click = (dim, q) => (dim.playSound("note.hat", middle(q), { volume: 1.5, pitch: 1.8 }), dim.playSound("random.click", middle(q), { volume: 1.5, pitch: 2 }));

/** What the computer shows. */
export function screen(b, p) {
  const run = power(b), near = enemies(b.dimension, middle(b), KNOWS), mine = seen.filter((s) => s.owner === p.id).slice(-6).reverse();
  return [text("power", run.length, minutes(Math.min(...run.map((g) => g.s.u)))), near.length ? text("enemies", KNOWS, count(near)) : text("clear", KNOWS), ...(mine.length ? mine.map((s) => text("seen", s.what, s.at.x, s.at.y, s.at.z)) : [text("no_seen")])];
}

const USED = {
  sundial(p, b) {
    if (!open(b.dimension, b) || b.dimension.id !== "minecraft:overworld" || world.getTimeOfDay() > 12500 || b.dimension.getWeather() !== "Clear") return says(p, "no_sun");
    says(p, "time", clock(world.getTimeOfDay()));
  },
  telegraph(p, b, held) {
    const others = all("telegraph", b.dimension).filter((o) => flat(o.at, b) > 0);
    if (!others.length) return says(p, "alone");
    const what = held?.nameTag || text("sos", b.x, b.y, b.z);
    for (const q of world.getAllPlayers()) if (q.dimension.id === b.dimension.id && others.some((o) => flat(middle(o.at), q.location) <= HEARD)) q.sendMessage(text("wire", what));
    click(b.dimension, b);
    for (const o of others) if (block(b.dimension, o.at)) click(b.dimension, o.at);
    says(p, "sent", others.length);
  },
  generator(p, b, held) {
    const s = spot(b), n = held?.typeId === "minecraft:coal_block" ? 9 : BURNS.has(held?.typeId) ? 1 : 0;
    if (n && (s.u ?? 0) + COAL <= FULL) {
      take(p, p.selectedSlotIndex, 1);
      (s.u = Math.min(FULL, (s.u ?? 0) + n * COAL)), (changed = true);
      lit(b, true);
      b.dimension.playSound("fire.ignite", middle(b), { volume: 0.8, pitch: 0.7 });
    }
    if (s.u > 0) says(p, "fuel", minutes(s.u));
    else says(p, "no_fuel");
  },
  steam_engine(p, b, held) {
    const s = spot(b), c = box(p);
    if (s.n) return says(p, "steam_busy");
    if (!MELTS[held?.typeId]) return says(p, "raw");
    let coal = -1;
    for (let i = 0; i < c.size && coal < 0; i++) if (BURNS.has(c.getItem(i)?.typeId)) coal = i;
    if (coal < 0 && !free(p)) return says(p, "coal");
    const n = Math.min(LOAD, held.amount);
    if (coal >= 0) take(p, coal, 1);
    take(p, p.selectedSlotIndex, n);
    Object.assign(s, { i: held.typeId, n, u: STEAM }), (changed = true);
    lit(b, true);
    b.dimension.playSound("fire.ignite", middle(b), { volume: 0.8, pitch: 0.7 });
  },
  radio(p, b) {
    const s = spot(b);
    if (s.n) quiet(b, s.n);
    (s.n = ((s.n ?? 0) + 1) % (STATIONS.length + 1)), (changed = true);
    b.dimension.playSound("random.click", middle(b), { volume: 0.4, pitch: 1.4 });
    if (!s.n) return says(p, "radio_off");
    b.dimension.playSound(`record.${STATIONS[s.n - 1][0]}`, middle(b), { volume: 4 });
    says(p, "playing", STATIONS[s.n - 1][1]);
  },
  record_player(p, b, held) {
    const s = spot(b);
    if (s.i) {
      hush(b, s.i);
      const left = box(p).addItem(new ItemStack(s.i));
      if (left) b.dimension.spawnItem(left, middle(b));
      delete s.i, (s.u = 0), (changed = true);
      lit(b, false);
      return b.dimension.playSound("random.pop", middle(b), { pitch: 0.8 });
    }
    const tune = song(held?.typeId);
    if (!tune) return says(p, "no_disc");
    (s.i = held.typeId), (s.u = 0), (changed = true);
    take(p, p.selectedSlotIndex, 1);
    says(p, ...(power(b).length ? ["playing", tune[1]] : ["dark"]));
    spins(b);
  },
  light_bulb: (p, b) => power(b).length || says(p, "dark"),
  security_camera(p, b) {
    (spot(b).o = p.id), (changed = true);
    says(p, "camera_on");
  },
  computer(p, b) {
    if (!power(b).length) return says(p, "dark");
    const lines = screen(b, p);
    new ActionFormData().title(WORDS.computer).body({ rawtext: lines.flatMap((l, i) => [...(i ? [{ text: "\n\n" }] : []), l]) }).button("OK").show(p).catch(() => undefined);
  },
};

const last = new Map();

function used(p, b) {
  // Who holds the button down would use it all the time.
  const before = last.get(p.id) ?? -99;
  last.set(p.id, system.currentTick);
  if (system.currentTick - before < 5) return;
  later(0, () => b.isValid && p.isValid && USED[b.typeId.slice(3)]?.(p, b, box(p).getItem(p.selectedSlotIndex)));
}

// ---------------------------------------------------------------- the plow and the drone

const FIELD = { "minecraft:grass_block": "minecraft:farmland", "minecraft:dirt": "minecraft:farmland", "minecraft:grass_path": "minecraft:farmland", [W.DRY]: "minecraft:farmland", "minecraft:coarse_dirt": "minecraft:dirt", "minecraft:dirt_with_roots": "minecraft:dirt" };

/** Three rows, three long, up and down with the ground. */
export function plow(p, b) {
  const r = p.getRotation().y, to = Math.abs(r) < 45 ? { x: 0, z: 1 } : Math.abs(r) > 135 ? { x: 0, z: -1 } : { x: r > 0 ? -1 : 1, z: 0 };
  const far = p.isSneaking ? [0] : [0, 1, 2], side = p.isSneaking ? [0] : [-1, 0, 1], dim = b.dimension;
  let n = 0;
  for (const f of far) for (const s of side) {
    const x = b.x + to.x * f + to.z * s, z = b.z + to.z * f + to.x * s, air = (y) => block(dim, { x, y, z })?.isAir;
    const y = !air(b.y + 1) && air(b.y + 2) ? b.y + 1 : air(b.y) ? b.y - 1 : b.y;
    if (!air(y + 1)) continue;
    let q = block(dim, { x, y, z });
    if (q?.typeId === W.FROZEN) Frost.unfreeze(x, y, z), (q = block(dim, { x, y, z }));
    if (!FIELD[q?.typeId]) continue;
    q.setType(FIELD[q.typeId]);
    n++;
  }
  if (!n) return 0;
  dim.playSound("use.gravel", middle(b), { pitch: 0.8 });
  wear(p, n);
  return n;
}

const flying = new Map(), rested = new Map();

/** Up, around for a while, and down again. */
function fly(id, o) {
  const age = system.currentTick - o.from, e = o.e;
  if (!e.isValid) return void flying.delete(id);
  if (age > 200) return void (flying.delete(id), e.remove());
  const q = e.location, up = age < 40 ? 0.5 : age > 160 ? -0.5 : 0, a = age / 12;
  e.teleport({ x: q.x + (up ? 0 : Math.cos(a) * 0.7), y: q.y + up, z: q.z + (up ? 0 : Math.sin(a) * 0.7) });
  if (age % 10 === 0) for (const m of o.found) if (m.isValid) for (let i = 1; i < 6; i++) e.dimension.spawnParticle("minecraft:endrod", { x: m.location.x, y: m.location.y + 2 + i * 0.6, z: m.location.z });
}

export function scout(p) {
  if ((rested.get(p.id) ?? 0) > system.currentTick) return undefined;
  if (!open(p.dimension, { ...p.location, y: p.location.y + 1.8 })) return void says(p, "roof");
  rested.set(p.id, system.currentTick + RESTS);
  wear(p, 1);
  const found = enemies(p.dimension, p.location, FAR), h = p.getHeadLocation(), e = p.dimension.spawnEntity(FLYING, h);
  flying.set(e.id, { e, from: system.currentTick, found: found.slice(0, 12) });
  p.dimension.playSound("mob.bee.loop", h, { pitch: 1.8 });
  p.sendMessage(found.length ? text("enemies", FAR, count(found)) : text("clear", FAR));
  for (const m of found.slice(0, 3)) p.sendMessage({ rawtext: [{ text: "- " }, text("one", named(m), Math.round(flat(m.location, p.location)), WORDS[way(m.location.x - p.location.x, m.location.z - p.location.z)])] });
  return found;
}

// ---------------------------------------------------------------- everything together

export function register(blocks, items) {
  const guard = (run) => (e) => {
    try {
      run(e);
    } catch (x) {
      console.warn(`Stone Age Mod: ${x} ${x.stack}`);
    }
  };
  for (const k of KINDS) blocks.registerCustomComponent(`ls:${k}`, { onPlayerInteract: guard(({ block: b, player }) => player && used(player, b)), onPlace: guard(({ block: b }) => KINDS.includes(b.typeId.slice(3)) && spot(b)), onBreak: guard(gone),
    ...(k === "light_bulb" || k === "computer" || k === "record_player" || k === "security_camera" || k === "steam_engine" || k === "generator" ? { onTick: guard(({ block: b }) => ticks(b)) } : {}) });
  items.registerCustomComponent("ls:plow", { onUseOn: ({ source: p, block: b }) => later(0, () => p?.isValid && b.isValid && plow(p, b)) });
  items.registerCustomComponent("ls:photo_camera", { onUse: ({ source: p }) => later(0, () => p?.isValid && Photos.take(p, () => wear(p, 1), (k) => says(p, k))) });
  items.registerCustomComponent("ls:photograph", { onUse: ({ source: p, itemStack: s }) => later(0, () => p?.isValid && Photos.show(p, s)) });
  items.registerCustomComponent("ls:scout_drone", { onUse: ({ source: p }) => later(0, () => p?.isValid && scout(p)) });
}

export function start() {
  world.afterEvents.playerPlaceBlock.subscribe(({ player, block: b }) => {
    if (b.typeId === "ls:security_camera") (spot(b).o = player.id), (changed = true);
  });
  // A drone from before the world was closed has nobody who brings it down.
  world.afterEvents.entityLoad.subscribe(({ entity: e }) => {
    if (e.isValid && e.typeId === FLYING && !flying.has(e.id)) later(5, () => e.isValid && !flying.has(e.id) && e.remove());
  });
}
