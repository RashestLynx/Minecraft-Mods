import { world } from "@minecraft/server";
import { key, keyX, keyZ, newPatch, STEPS_PER_DAY } from "./sim.js";

/**
 * What has to survive a restart: which chunks were stripped and how each cell was last painted. Clouds don't; the sea
 * makes new ones. Minecraft rewrites a whole record when anything in it changes, so it is packed small: 17 characters
 * a chunk, 64 chunks to a record, and written at most once a minute.
 */
const SIZE = 17, BASE = 35;
const char = (n) => String.fromCharCode(BASE + n), value = (s, i) => s.charCodeAt(i) - BASE;
const number = (n, length) => Array.from({ length }, (_, i) => char((n >> (6 * i)) & 63)).join("");
const read = (s, at, length) => Array.from({ length }, (_, i) => value(s, at + i) << (6 * i)).reduce((a, b) => a | b, 0);
const EMPTY = char(0).repeat(SIZE);

const dirty = new Set();
const name = (rx, rz) => `lb:${rx}_${rz}`;

export function pack(p) {
  let s = char(1 + (p.stripped ? 1 : 0));
  for (let i = 0; i < 16; i += 2) s += char(p.painted[i] * 9 + p.painted[i + 1]);
  return s + number(p.water, 3) + number(Math.max(0, Math.max(...p.height) + 64), 2) + number(Math.max(0, Math.floor(p.lastStep / STEPS_PER_DAY)), 3);
}

export function unpack(s, at) {
  const kind = value(s, at);
  if (!kind) return undefined;
  const p = newPatch();
  p.stripped = kind === 2;
  for (let i = 0; i < 16; i += 2) {
    const n = value(s, at + 1 + (i >> 1));
    p.painted[i] = Math.floor(n / 9);
    p.painted[i + 1] = n % 9;
  }
  p.moisture.set(p.painted);
  p.water = read(s, at + 9, 3);
  p.height.fill(read(s, at + 12, 2) - 64);
  // Day 0 also means wiped while nobody was here, so its weather has to be worked out again.
  p.lastStep = (p.stripped && read(s, at + 14, 3) * STEPS_PER_DAY) || -1;
  return p;
}

export function touch(k) {
  dirty.add(name(keyX(k) >> 3, keyZ(k) >> 3));
}

/** Writes up to `most` records and says how many are left. */
export function save(patches, most = Infinity) {
  for (const id of dirty) {
    if (most-- <= 0) break;
    dirty.delete(id);
    const [rx, rz] = id.slice(3).split("_").map(Number);
    let s = "";
    for (let i = 0; i < 64; i++) {
      const p = patches.get(key(rx * 8 + (i & 7), rz * 8 + (i >> 3)));
      s += p ? pack(p) : EMPTY;
    }
    world.setDynamicProperty(id, s);
  }
  return dirty.size;
}

export function loadPatches(patches) {
  for (const id of world.getDynamicPropertyIds()) {
    const at = /^lb:(-?\d+)_(-?\d+)$/.exec(id);
    if (!at) continue;
    const s = world.getDynamicProperty(id);
    for (let i = 0; i < 64; i++) {
      const p = unpack(s, i * SIZE);
      if (p) patches.set(key(at[1] * 8 + (i & 7), at[2] * 8 + (i >> 3)), p);
    }
  }
}

export const loadState = () => JSON.parse(world.getDynamicProperty("lb:state") ?? "{}");
export const saveState = (state) => world.setDynamicProperty("lb:state", JSON.stringify(state));
