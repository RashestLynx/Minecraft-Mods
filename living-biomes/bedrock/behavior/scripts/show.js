import { MolangVariableMap, TextPrimitive, system, world } from "@minecraft/server";
import { overworld, progress, sim, state } from "./climate.js";
import { STEPS_PER_DAY } from "./sim.js";

/** Everything you see that isn't a block: clouds, rain, floating numbers, the day and the wind. */
const CLOUD = "lb:cloud", FAR = 112, MOST_CLOUDS = 80, NUMBER_FAR = 72, GRID = 5, POPUP_TICKS = 20;
const WHITE = { red: 1, green: 1, blue: 1, alpha: 1 }, GREY = { red: 0.6, green: 0.6, blue: 0.6, alpha: 1 };
const RED = { red: 1, green: 0.47, blue: 0.33, alpha: 1 }, BLUE = { red: 0.4, green: 0.87, blue: 0.93, alpha: 1 }, CLEAR = { red: 0, green: 0, blue: 0, alpha: 0 };
/** Size of the numbers, in the units of floating text. A name tag is about 1. */
const CLOUD_SIZE = 9, GROUND_SIZE = 4;

/** Cloud id to what stands for it in the world. */
const shown = new Map();
/** Player id to the numbers on the ground around them, by cell. */
const grids = new Map();
const popups = [];

const watchers = () => world.getAllPlayers().filter((p) => p.isValid && p.dimension.id === "minecraft:overworld");
const cloudY = (c) => Math.max(105, c.ground + 26) + (c.id % 11) * 0.23;

export function open() {
  let clock = 0;
  // Clouds left over from a crash. Normally they are never saved.
  for (const e of overworld().getEntities({ type: CLOUD })) e.remove();
  system.runInterval(() => {
    clock++;
    if (!state.started) return;
    if (clock % 2 === 0) moveClouds(clock);
    if (clock % 10 === 0) {
      groundNumbers();
      hud();
    }
  }, 1);
}

function text(location, words, size, color, players) {
  const t = new TextPrimitive(location, words);
  t.color = color;
  t.backgroundColorOverride = CLEAR;
  t.scale = size * state.numbers;
  t.depthTest = true;
  t.maximumRenderDistance = NUMBER_FAR;
  if (players) t.visibleTo = players;
  world.primitiveShapesManager.addText(t, overworld());
  return t;
}

function popup(location, words, size, color, players) {
  if (popups.length < 40) popups.push({ shape: text(location, words, size, color, players), location, age: 0 });
}

// ---------------------------------------------------------------- clouds

function moveClouds(clock) {
  const eyes = watchers().map((p) => p.location), share = progress();
  const nearest = [];
  for (const c of sim.clouds) {
    let far = Infinity;
    for (const e of eyes) far = Math.min(far, Math.hypot(e.x - c.x * 4, e.z - c.z * 4));
    if (far < FAR) nearest.push([far, c]);
  }
  nearest.sort((a, b) => a[0] - b[0]);
  const keep = new Set();
  for (const [far, c] of nearest.slice(0, MOST_CLOUDS)) {
    keep.add(c.id);
    try {
      showCloud(c, far, share, clock);
    } catch (e) {
      // Over a chunk that is just unloading. It comes back with the chunk.
      drop(c.id);
    }
  }
  for (const id of [...shown.keys()]) if (!keep.has(id)) drop(id);
  for (let i = popups.length - 1; i >= 0; i--) {
    const p = popups[i];
    p.age += 2;
    if (p.age >= POPUP_TICKS) {
      p.shape.remove();
      popups.splice(i, 1);
    } else p.shape.setLocation({ x: p.location.x, y: p.location.y + p.age / 10, z: p.location.z });
  }
}

function showCloud(c, far, share, clock) {
  let s = shown.get(c.id);
  if (s && !s.entity.isValid) {
    drop(c.id);
    s = undefined;
  }
  const x = c.x * 4 + 2 + (c.id % 5) * 0.11, y = cloudY(c), z = c.z * 4 + 2 + (c.id % 7) * 0.09;
  if (!s) {
    const entity = overworld().spawnEntity(CLOUD, { x, y, z });
    entity.setProperty("lb:level", c.level);
    s = { entity, level: c.level, fromX: x, fromY: y, fromZ: z, toX: x, toY: y, toZ: z, rained: -99 };
    shown.set(c.id, s);
  }
  if (s.toX !== x || s.toZ !== z || s.toY !== y) {
    s.fromX = s.toX;
    s.fromY = s.toY;
    s.fromZ = s.toZ;
    s.toX = x;
    s.toY = y;
    s.toZ = z;
  }
  const at = { x: s.fromX + (x - s.fromX) * share, y: s.fromY + (y - s.fromY) * share, z: s.fromZ + (z - s.fromZ) * share };
  s.entity.teleport(at);
  if (s.level !== c.level) {
    s.entity.setProperty("lb:level", c.level);
    if (state.numbers && c.level < s.level && far < 48) popup({ x: at.x + 5, y: at.y + 9, z: at.z }, `-${s.level - c.level}`, CLOUD_SIZE * 0.7, RED);
    s.level = c.level;
    s.number?.setText(String(c.level));
  }
  if (state.numbers && far < NUMBER_FAR) {
    if (!s.number) {
      s.number = text({ x: 0, y: 10, z: 0 }, String(c.level), CLOUD_SIZE, WHITE);
      s.number.attachedTo = s.entity;
    }
  } else if (s.number) {
    s.number.remove();
    s.number = undefined;
  }
  if ((c.raining || c.filling) && clock - s.rained >= 10) {
    s.rained = clock;
    const v = new MolangVariableMap();
    v.setFloat("variable.drop", Math.max(1, at.y - c.ground - 1));
    overworld().spawnParticle(c.raining ? "lb:rain" : "lb:filling", at, v);
  }
}

function drop(id) {
  const s = shown.get(id);
  if (!s) return;
  shown.delete(id);
  s.number?.remove();
  if (s.entity.isValid) s.entity.remove();
}

// ---------------------------------------------------------------- numbers on the ground

function groundNumbers() {
  const here = state.numbers ? watchers() : [];
  // Every player sees the numbers around them, as long as there are few enough players for that.
  const players = here.slice(0, 6), ids = new Set(players.map((p) => p.id));
  for (const [id, grid] of grids) {
    if (ids.has(id)) continue;
    for (const n of grid.values()) n.shape.remove();
    grids.delete(id);
  }
  for (const player of players) {
    if (!grids.has(player.id)) grids.set(player.id, new Map());
    const grid = grids.get(player.id), seen = new Set();
    const px = Math.floor(player.location.x) >> 2, pz = Math.floor(player.location.z) >> 2;
    for (let x = px - GRID; x <= px + GRID; x++) {
      for (let z = pz - GRID; z <= pz + GRID; z++) {
        const p = sim.patchAt(x, z), i = ((z & 3) << 2) | (x & 3);
        if (!p?.ground || (p.water >> i) & 1) continue;
        const id = `${x},${z}`, m = p.moisture[i], at = { x: x * 4 + 2, y: p.height[i] + 2.4, z: z * 4 + 2 };
        seen.add(id);
        let n = grid.get(id);
        if (!n) grid.set(id, (n = { shape: text(at, String(m), GROUND_SIZE, m ? WHITE : GREY, [player]), m }));
        else if (n.m !== m) {
          if (m > n.m) popup({ x: at.x, y: at.y + 1, z: at.z }, `+${m - n.m}`, GROUND_SIZE, BLUE, [player]);
          n.shape.setText(String(m));
          n.shape.color = m ? WHITE : GREY;
          n.m = m;
        }
      }
    }
    for (const [id, n] of grid) {
      if (seen.has(id)) continue;
      n.shape.remove();
      grid.delete(id);
    }
  }
}

/** Forgets every number, so they come back in their new size or not at all. */
export function resetNumbers() {
  for (const grid of grids.values()) for (const n of grid.values()) n.shape.remove();
  grids.clear();
  for (const s of shown.values()) {
    s.number?.remove();
    s.number = undefined;
  }
}

// ---------------------------------------------------------------- the day and the wind

const ARROWS = ["↑", "↗", "→", "↘", "↓", "↙", "←", "↖"];
const comma = (n) => String(n).replace(/\B(?=(\d{3})+$)/g, ",");

function hud() {
  if (!state.hud) return;
  // Yaw 0 looks south and grows clockwise. Up means the wind blows the way you look.
  const wind = (Math.atan2(-sim.windX, sim.windZ) * 180) / Math.PI, day = comma(Math.floor(sim.steps / STEPS_PER_DAY));
  for (const player of watchers()) {
    const turn = (((wind - player.getRotation().y) % 360) + 360) % 360;
    player.onScreenDisplay.setActionBar(`§lDAY ${day}§r   WIND ${ARROWS[Math.round(turn / 45) % 8]}`);
  }
}
