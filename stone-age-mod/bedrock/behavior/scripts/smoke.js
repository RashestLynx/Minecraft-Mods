import { BlockVolume, MolangVariableMap, system } from "@minecraft/server";
import { clamp } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import { players } from "./engine.js";

/**
 * Where the smoke of a campfire goes. It rises, so it leaves through the highest way out there is and gathers above that:
 * a hole in the roof clears a room, an open door only down to the top of the doorway. It only blocks the view.
 */
/** Bigger than this is a hall or a cave, and there it thins out. */
const WIDE = 10, TALL = 12, MOST = 1400, LEAST = 4;
/** Ticks one campfire takes to fill a room, whatever its size, and to clear it once there is a way out. */
const FILLS = 1800, CLEARS = 300, EVERY = 2, LOOK = 40;
const CAMPFIRES = ["minecraft:campfire", "minecraft:soul_campfire"];
const THIN = /(^|:)(air|cave_air)$|light_block|torch|carpet$|lantern$|chain$|_fence$|bars$|button$|lever$|pressure_plate$|rail$|ladder$|vines?$|candle$|web$|_sign$|banner$|campfire$|snow_layer$|skull$|_head$|scaffolding$/;
const rooms = new Map(), told = new Map();
const cell = (x, y, z) => `${x},${y},${z}`;

function open(x, y, z) {
  let b = W.block(x, y, z);
  if (!b) return false;
  const t = b.typeId;
  if (/door$|_gate$/.test(t)) {
    // Only the lower half of a door knows whether it is open.
    if (b.permutation.getState("upper_block_bit")) b = W.block(x, y - 1, z);
    return b?.permutation.getState("open_bit") === true;
  }
  return THIN.test(t) || W.isPlant(t) || W.isLeaf(t);
}

/** Nothing but leaves overhead. */
const sky = (x, y, z) => {
  const c = W.col(x, z);
  return c.g === W.NONE || y >= c.bare;
};

const SIDES = [[1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1], [0, 1, 0], [0, -1, 0]];

/** What fills with smoke from this fire, or undefined if all of it gets out. Goes a little at a time. */
export function* survey(fire) {
  const { x, y, z } = fire;
  if (sky(x, y + 1, z) || !open(x, y + 1, z)) return undefined;
  const inside = new Set([cell(x, y + 1, z)]), shut = new Set(), next = [[x, y + 1, z]];
  let out = y;
  for (let i = 0; i < next.length; i++) {
    if (i % 32 === 31) yield;
    const [a, b, c] = next[i];
    for (const [dx, dy, dz] of SIDES) {
      const u = a + dx, v = b + dy, w = c + dz, k = cell(u, v, w);
      if (v < y || inside.has(k) || shut.has(k)) continue;
      if (!open(u, v, w)) {
        shut.add(k);
        continue;
      }
      if (sky(u, v, w)) {
        out = Math.max(out, b);
        continue;
      }
      if (Math.abs(u - x) > WIDE || Math.abs(w - z) > WIDE || v - y > TALL || inside.size >= MOST) return undefined;
      inside.add(k);
      next.push([u, v, w]);
    }
  }
  const layers = new Map();
  let size = 0;
  for (const [, v] of next)
    if (v > out) {
      layers.set(v, (layers.get(v) ?? 0) + 1);
      size++;
    }
  return size < LEAST ? undefined : { inside, size, layers: [...layers].sort((p, q) => q[0] - p[0]) };
}

/** How low it hangs once this many blocks are full of it. */
export function bottom(room, smoke) {
  for (const [y, n] of room.layers) {
    if (smoke < n) return y + 1 - smoke / n;
    smoke -= n;
  }
  return room.layers[room.layers.length - 1][0];
}

function* look(fires) {
  try {
    const rising = [];
    for (const f of config.smoke ? fires : []) {
      const k = cell(f.x, f.y, f.z), above = cell(f.x, f.y + 1, f.z);
      // A second fire in the same room only makes it fill faster.
      const same = rising.find((s) => s.room.inside.has(above));
      if (same) {
        same.fires++;
        continue;
      }
      const room = yield* survey(f);
      if (!room) continue;
      let s = rooms.get(k);
      if (!s) rooms.set(k, (s = { smoke: 0 }));
      s.room = room;
      s.fires = 1;
      rising.push(s);
    }
    for (const s of rooms.values()) s.rising = rising.includes(s);
  } finally {
    looking = false;
  }
}
let looking = false;

function firesNear() {
  const all = new Map();
  for (const p of players()) {
    const x = Math.floor(p.location.x), y = Math.floor(p.location.y), z = Math.floor(p.location.z);
    try {
      const area = new BlockVolume({ x: x - 12, y: Math.max(-64, y - 6), z: z - 12 }, { x: x + 12, y: Math.min(319, y + 6), z: z + 12 });
      for (const at of W.dim.getBlocks(area, { includeTypes: CAMPFIRES }, true).getBlockLocationIterator())
        if (!W.dim.getBlock(at)?.permutation.getState("extinguished")) all.set(cell(at.x, at.y, at.z), { x: at.x, y: at.y, z: at.z });
    } catch (e) {
      /* the edge of the loaded world */
    }
  }
  return [...all].sort((a, b) => (a[0] < b[0] ? -1 : 1)).map(([, f]) => f);
}

/** How thick the smoke is right where they look from: 0, or 1 to 3. The game has a fog for each. */
export const levelFor = (p) => told.get(p.id)?.level ?? 0;

export function tick(light) {
  const tick = system.currentTick;
  if (tick % LOOK === 0 && !looking) {
    const fires = firesNear();
    if (fires.length || rooms.size) {
      looking = true;
      system.runJob(look(fires));
    }
  }
  if (tick % EVERY || (!rooms.size && !told.size)) return;
  for (const [k, s] of rooms) {
    const { size } = s.room;
    s.smoke = s.rising ? Math.min(size, s.smoke + (size * s.fires * EVERY) / FILLS) : s.smoke - (size * EVERY) / CLEARS;
    if (s.smoke <= 0) rooms.delete(k);
  }
  for (const p of players()) {
    const eye = p.getHeadLocation(), at = cell(Math.floor(eye.x), Math.floor(eye.y), Math.floor(eye.z));
    let thick = 0;
    for (const s of rooms.values()) {
      if (!s.room.inside.has(at)) continue;
      const low = bottom(s.room, s.smoke), full = s.smoke / s.room.size;
      thick = Math.max(thick, clamp((eye.y - low) * 1.5, 0, 1) * (0.4 + 0.6 * full));
      billow(p, s.room, eye, low, full, light());
    }
    const me = told.get(p.id);
    if (!thick) {
      if (me) told.delete(p.id);
      continue;
    }
    if (!me && thick > 0.3) p.onScreenDisplay.setActionBar("The smoke cannot get out. Open a door, or make a hole in the roof above the fire.");
    if (me || thick > 0.3) told.set(p.id, { level: Math.ceil(thick * 3) });
  }
  for (const id of told.keys()) if (!players().some((p) => p.id === id)) told.delete(id);
}

/** Tries all around, and keeps those that are inside and in the smoke. */
function billow(p, room, eye, low, full, light) {
  const top = room.layers[0][0] + 1, v = new MolangVariableMap();
  v.setFloat("variable.light", 0.45 + 0.55 * light);
  let left = 7;
  for (let i = 0; i < 60 && left; i++) {
    const x = eye.x + (Math.random() - 0.5) * 16, y = low + 0.3 + Math.random() * Math.max(0.1, top - low - 0.4), z = eye.z + (Math.random() - 0.5) * 16;
    if (Math.random() > 0.25 + 0.75 * full || Math.hypot(x - eye.x, y - eye.y, z - eye.z) < 1.6 || !room.inside.has(cell(Math.floor(x), Math.floor(y), Math.floor(z)))) continue;
    left--;
    try {
      p.spawnParticle("ls:room_smoke", { x, y, z }, v);
    } catch (e) {
      /* not loaded on their side */
    }
  }
}
