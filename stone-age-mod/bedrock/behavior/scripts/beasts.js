import { world, system, Difficulty } from "@minecraft/server";
import { config } from "./config.js";
import { players } from "./engine.js";
import { holdsTorch } from "./warmth.js";
import { coldAt } from "./survive.js";
import * as W from "./world.js";

/**
 * The animals that hunt people. What they do is in their own files; here is what those cannot see: who has a fire, how
 * big the pack is, what time it is. They do not come with the game's own monsters: every few seconds each player has a
 * small chance that some turn up out of sight, a larger one after dark.
 */
const WOLF = "ls:dire_wolf", CAT = "ls:sabertooth", BEAR = "ls:cave_bear", STALKER = "ls:night_stalker";
const KINDS = new Set([WOLF, CAT, BEAR, STALKER]);
const FIRE = 8, PACK = 16, HOWL = 600, CREEPS = 9;
const EVERY = 200, BY_DAY = 3, BY_NIGHT = 8, AROUND = 80;
const DAY_CHANCE = 0.05, NIGHT_CHANCE = 0.22, CAVE_CHANCE = 0.05;
const GROUND = /^(minecraft:(grass_block|dirt|coarse_dirt|podzol|mycelium|.*dirt|mud|moss_block|sand|red_sand|gravel|clay|snow|snow_block|powder_snow|stone|deepslate|granite|diorite|andesite|tuff|calcite|dripstone_block|sandstone|red_sandstone|.*terracotta)|ls:(dry_grass|frozen_ground|burned_ground|dune_sand|glacier))$/;
/** What each one is doing. */
const minds = new Map();

const dark = () => {
  const t = world.getTimeOfDay();
  return t >= 13000 && t < 23000;
};
export const night = () => config.darkNights && dark();
const far = (a, b) => Math.hypot(a.x - b.x, a.y - b.y, a.z - b.z);
const cell = ({ x, y, z }) => [Math.floor(x), Math.floor(y), Math.floor(z)];

function mark(p, tag, on) {
  if (on !== p.hasTag(tag)) on ? p.addTag(tag) : p.removeTag(tag);
}

export function tick() {
  const t = system.currentTick;
  if (t % 10 === 0)
    for (const p of world.getAllPlayers()) {
      const [x, y, z] = cell(p.location), up = p.dimension.id === "minecraft:overworld", torch = holdsTorch(p);
      mark(p, "ls_fire", torch || (up && W.hearth(x - FIRE, y - 3, z - FIRE, x + FIRE, y + 3, z + FIRE)));
      mark(p, "ls_lit", torch || (up && W.lights(x - 5, y - 3, z - 5, x + 5, y + 4, z + 5)));
    }
  if (t % 10 === 5) for (const e of W.dim.getEntities({ families: ["beast"] })) think(e, t);
  if (t % 200 === 0) for (const [id, m] of minds) if (t - m.seen > 200) minds.delete(id);
  if (t % EVERY === 0) look();
}

function think(e, t) {
  let m = minds.get(e.id);
  if (!m) minds.set(e.id, (m = { howl: t + 60, rest: 0, pack: -1, dark: undefined }));
  m.seen = t;
  if (e.hasTag("ls_wild") && !e.nameTag && (world.getDifficulty() === Difficulty.Peaceful || !(e.typeId === STALKER ? config.darkNights : config.predators))) return e.remove();
  const at = e.location, n = night();
  if (m.dark !== n) e.triggerEvent((m.dark = n) ? "ls:at_night" : "ls:by_day");
  const prey = e.target;
  if (e.typeId === WOLF) {
    const pack = e.dimension.getEntities({ type: WOLF, location: at, maxDistance: PACK }).filter((w) => w.id !== e.id), size = Math.min(3, pack.length);
    if (m.pack !== size) e.triggerEvent(`ls:pack_${(m.pack = size)}`);
    if (!e.getProperty("ls:leader") || t < m.howl || !(prey || (n && Math.random() < 0.017))) return;
    m.howl = t + HOWL;
    e.dimension.playSound("ls.beast.howl", at, { volume: 4, pitch: 0.95 + Math.random() * 0.1 });
    if (prey)
      for (const w of [e, ...pack]) {
        w.addEffect("speed", 300, { amplifier: 0, showParticles: false });
        w.addEffect("resistance", 300, { amplifier: 0, showParticles: false });
      }
  } else if (e.typeId === CAT) {
    const gap = prey ? far(prey.location, at) : 0, creep = gap > CREEPS && !e.getProperty("ls:furious");
    if (e.getProperty("ls:stalking") !== creep) e.triggerEvent(creep ? "ls:creep" : "ls:run");
    if (!prey || t < m.rest || gap < 3 || gap > 7 || !e.isOnGround || Math.abs(prey.location.y - at.y) > 3) return;
    m.rest = t + 100;
    const dx = prey.location.x - at.x, dz = prey.location.z - at.z, flat = Math.hypot(dx, dz) || 1, push = Math.min(1.1, 0.25 + flat * 0.13);
    e.triggerEvent("ls:leap");
    e.applyImpulse({ x: (dx / flat) * push, y: 0.42, z: (dz / flat) * push });
    e.dimension.playSound("ls.beast.roar", at, { volume: 1.6, pitch: 0.95 + Math.random() * 0.1 });
  } else if (e.typeId === BEAR) {
    if (prey && !m.angry) e.dimension.playSound("mob.polarbear.warning", at, { volume: 1.5, pitch: 0.7 });
    m.angry = !!prey;
  } else if (!dark() && e.hasTag("ls_wild") && !e.nameTag && !W.roofOver({ x: Math.floor(at.x), y: Math.floor(at.y) + 1, z: Math.floor(at.z) })) {
    W.puff("minecraft:large_explosion", at.x, at.y + 0.6, at.z);
    e.remove();
  } else if (prey?.typeId === "minecraft:player" && far(prey.location, at) < 16 && t % 40 < 10) prey.playSound("mob.warden.heartbeat", { volume: 1, pitch: 1 });
}

/** A hurt one minds neither fire nor light for a while. */
export function hurt({ hurtEntity: e, damageSource }) {
  if (KINDS.has(e?.typeId) && e.isValid && damageSource?.damagingEntity) e.triggerEvent("ls:furious");
}

export function bit({ damagingEntity, hitEntity }) {
  if (damagingEntity?.typeId === STALKER && hitEntity?.isValid) hitEntity.addEffect("darkness", 80, { showParticles: false });
}

// ---------------------------------------------------------------- where they come from

function look() {
  if ((!config.predators && !config.darkNights) || world.getDifficulty() === Difficulty.Peaceful || !world.gameRules.doMobSpawning) return;
  const n = night(), first = world.getAbsoluteTime() < 24000;
  for (const p of players()) {
    if (p.getGameMode() === "Spectator") continue;
    // The very first night is a gentle one.
    const most = !n || first ? BY_DAY : BY_NIGHT, [x, y, z] = cell(p.location);
    if (W.dim.getEntities({ families: ["beast"], location: p.location, maxDistance: AROUND }).length >= most) continue;
    const top = W.dim.getTopmostBlock({ x, z })?.y ?? y;
    if (y < top - 8 && y < 60) {
      if (config.predators && Math.random() < CAVE_CHANCE) {
        const at = cave(p);
        if (at) bring(BEAR, at, 1);
      }
      continue;
    }
    if (Math.random() >= (n ? NIGHT_CHANCE : DAY_CHANCE)) continue;
    const hungry = coldAt(x, y, z), at = spot(p, hungry ? 18 : 26, hungry ? 34 : 48);
    if (!at) continue;
    const kind = pick(biome(at), hungry, n);
    if (!kind) continue;
    const many = kind !== WOLF ? 1 : first ? 2 : 2 + W.rnd(hungry ? 4 : 3);
    bring(kind, at, Math.min(many, most));
  }
}

const biome = (at) => {
  try {
    return W.dim.getBiome(at).id;
  } catch (e) {
    return "";
  }
};

/** Who lives here and is out at this hour. */
export function pick(id, hungry, n) {
  if (/mushroom|ocean|river/.test(id)) return undefined;
  const snowy = hungry || /frozen|cold|ice|snowy|grove|_peaks|_slopes/.test(id), woods = /forest|taiga|grove|birch|pale_garden/.test(id), open = /plains|savanna|meadow/.test(id), all = [];
  const add = (kind, times) => {
    for (; times > 0; times--) all.push(kind);
  };
  if (config.predators) {
    add(WOLF, snowy || woods ? (n || hungry ? 4 : 1) : n && open ? 2 : 0);
    add(CAT, snowy || open ? 2 : 0);
    add(BEAR, woods || /hills|_peaks|_slopes|mountain/.test(id) ? 1 : 0);
  }
  add(STALKER, n ? 3 : 0);
  return all[W.rnd(all.length)];
}

const open = (b) => !!b && (b.isAir || W.isPlant(b.typeId) || W.isSnow(b.typeId) || b.typeId === W.PILE);

/** Room for something as big as a bear, on natural ground and away from any light and anybody. */
function fits(x, y, z, near) {
  try {
    if (!GROUND.test(W.dim.getBlock({ x, y: y - 1, z })?.typeId ?? "")) return false;
    for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) for (let dy = dx || dz ? 1 : 0; dy < 2; dy++) if (!open(W.dim.getBlock({ x: x + dx, y: y + dy, z: z + dz }))) return false;
  } catch (e) {
    return false;
  }
  const at = { x: x + 0.5, y, z: z + 0.5 };
  if (players().some((p) => far(p.location, at) < near * 0.9)) return false;
  return !W.lights(x - 8, y - 3, z - 8, x + 8, y + 5, z + 8) && !W.hearth(x - 12, y - 3, z - 12, x + 12, y + 3, z + 12);
}

/** The first free place above the ground, under snow and plants. */
function ground(x, z) {
  let b = W.dim.getTopmostBlock({ x, z });
  for (let i = 0; b && i < 4 && open(b); i++) b = b.below();
  return b ? b.y + 1 : undefined;
}

function spot(p, near, wide) {
  for (let i = 0; i < 8; i++) {
    const turn = Math.random() * Math.PI * 2, out = near + Math.random() * (wide - near), x = Math.floor(p.location.x + Math.cos(turn) * out), z = Math.floor(p.location.z + Math.sin(turn) * out);
    let y;
    try {
      y = ground(x, z);
    } catch (e) {
      continue;
    }
    if (y !== undefined && Math.abs(y - p.location.y) < 24 && fits(x, y, z, near)) return { x, y, z };
  }
  return undefined;
}

function cave(p) {
  const [a, b, c] = cell(p.location);
  for (let i = 0; i < 24; i++) {
    const x = a + W.rnd(49) - 24, z = c + W.rnd(49) - 24;
    let y = b + W.rnd(9) - 4;
    try {
      if (!W.dim.getBlock({ x, y, z })?.isAir) continue;
      for (let k = 0; k < 6 && W.dim.getBlock({ x, y: y - 1, z })?.isAir; k++) y--;
      if (y < (W.dim.getTopmostBlock({ x, z })?.y ?? y) - 6 && fits(x, y, z, 14)) return { x, y, z };
    } catch (e) {
      /* asleep */
    }
  }
  return undefined;
}

/** Puts them there. The first wolf of a pack leads it. */
export function bring(kind, { x, y, z }, n) {
  const came = [];
  for (let i = 0; i < n; i++) {
    let at = { x: x + 0.5, y, z: z + 0.5 };
    for (let k = 0; i && k < 6; k++) {
      const a = x + W.rnd(7) - 3, c = z + W.rnd(7) - 3, b = y > 60 ? ground(a, c) : y;
      if (b === undefined || Math.abs(b - y) > 3 || !fits(a, b, c, 10)) continue;
      at = { x: a + 0.5, y: b, z: c + 0.5 };
      break;
    }
    try {
      const e = W.dim.spawnEntity(kind, at);
      e.addTag("ls_wild");
      if (kind === WOLF && n > 1 && i === 0) e.triggerEvent("ls:lead");
      came.push(e);
    } catch (err) {
      break;
    }
  }
  return came;
}
