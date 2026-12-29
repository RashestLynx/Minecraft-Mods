import { world, system } from "@minecraft/server";
import { players } from "./engine.js";
import { now } from "./clock.js";
import { coldAt } from "./survive.js";
import { spot } from "./beasts.js";
import * as W from "./world.js";
import * as Horse from "./horse.js";

/**
 * Wild horses and donkeys. The game puts few of them anywhere, so here herds wander in now and then: horses on the
 * grass, donkeys also in dry and stony country. Spring brings foals. When winter comes they leave for warm lands.
 */
const EVERY = 400, AROUND = 96, MOST = 6, CHANCE = 0.2, WINTER = "Winter";
/** On those that wandered in, and may wander off again. */
const WILD = "ls_wild_herd";
const HORSE = "minecraft:horse", DONKEY = "minecraft:donkey", KINDS = [HORSE, DONKEY, "minecraft:mule"];

const biome = (at) => {
  try {
    return W.dim.getBiome(at).id;
  } catch (e) {
    return "";
  }
};
/** Where no winter comes. */
const warm = (id) => /savanna|mesa|badlands|desert/.test(id);

/** Who roams this land at this time of the year. */
export function pick(id, season) {
  if (/snowy|frozen|cold|ice|ocean|river|mushroom/.test(id) || (season === WINTER && !warm(id))) return undefined;
  const plains = /plains/.test(id), savanna = /savanna/.test(id), meadow = /meadow/.test(id);
  const horses = plains || savanna ? 3 : meadow ? 2 : 0, donkeys = savanna || meadow || warm(id) ? 2 : plains || /hills|windswept/.test(id) ? 1 : 0;
  if (!horses && !donkeys) return undefined;
  return W.rnd(horses + donkeys) < horses ? HORSE : DONKEY;
}

const free = (e) => !Horse.isTame(e) && !e.nameTag && Horse.ownerOf(e) === undefined && !e.getComponent("minecraft:leashable")?.isLeashed && !e.getComponent("minecraft:rideable")?.getRiders().length;

export function tick() {
  if (system.currentTick % EVERY !== 0) return;
  const season = now.clock.season(), t = world.getTimeOfDay();
  for (const p of players()) {
    const wild = KINDS.flatMap((type) => W.dim.getEntities({ type, location: p.location, maxDistance: AROUND })).filter(free);
    if (season === WINTER) for (const e of wild) {
      if (e.hasTag(WILD) && !warm(biome(e.location)) && !W.dim.getPlayers({ location: e.location, maxDistance: 40 }).length) e.remove();
    }
    if (!world.gameRules.doMobSpawning || p.getGameMode() === "Spectator" || wild.length >= MOST || (t > 12500 && t < 23500) || Math.random() >= CHANCE) continue;
    const at = spot(p, 28, 60);
    if (!at || coldAt(at.x, at.y, at.z)) continue;
    const kind = pick(biome(at), season);
    if (kind) bring(kind, at, kind === HORSE ? 3 + W.rnd(3) : 2 + W.rnd(2), season === "Spring");
  }
}

/** Puts a herd there. In spring every third is a foal. */
export function bring(kind, { x, y, z }, n, foals) {
  const came = [];
  for (let i = 0; i < n; i++) {
    let at = { x: x + 0.5, y, z: z + 0.5 };
    for (let k = 0; i && k < 6; k++) {
      const a = x + W.rnd(11) - 5, c = z + W.rnd(11) - 5;
      try {
        const b = W.dim.getTopmostBlock({ x: a, z: c });
        if (!b || Math.abs(b.y + 1 - y) > 3 || b.isLiquid) continue;
        at = { x: a + 0.5, y: b.y + 1, z: c + 0.5 };
        break;
      } catch (e) {
        /* asleep */
      }
    }
    try {
      const e = W.dim.spawnEntity(kind, at, { spawnEvent: foals && i % 3 === 2 ? "minecraft:entity_born" : undefined });
      // Now and then the game itself makes one a foal.
      if (!(foals && i % 3 === 2) && e.getComponent("minecraft:is_baby")) e.triggerEvent("minecraft:ageable_grow_up");
      e.addTag(WILD);
      came.push(e);
    } catch (e) {
      break;
    }
  }
  return came;
}
