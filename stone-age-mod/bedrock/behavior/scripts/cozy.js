import { world, system, BlockVolume, BlockTypes } from "@minecraft/server";
import { WORDS } from "./giantwords.js";
import * as W from "./world.js";
import * as Warmth from "./warmth.js";

/** Rest a little by a fire, under a roof, among furniture, and you go out again the better for it. */
/** Kinds of furniture it takes, minutes each of them is worth, seconds of rest, and how far around counts. */
const KINDS = 3, MINUTES = 2, REST = 10, AROUND = 6;
const LOOKS = {
  seat: /^lf:.*(chair|stool|bench|couch)$/,
  table: /^lf:.*(table|desk)$/,
  light: /^lf:.*(lamp|chandelier)$|^minecraft:(.*candle|(soul_|(\w+_)?copper_)?lantern)$/,
  storage: /^lf:.*(nightstand|dresser|bookcase|cabinet|counter)$|^minecraft:(chest|barrel|bookshelf)$|^ls:storage_pot$/,
  bed: /^minecraft:bed$/,
  rug: /^minecraft:\w+_carpet$/,
  plant: /^minecraft:flower_pot$/,
  trophy: /^ls:\w+_trophy$/,
};
let types;
function known() {
  if (types) return types;
  types = {};
  const all = BlockTypes.getAll().map((b) => b.id);
  for (const k in LOOKS) types[k] = all.filter((id) => LOOKS[k].test(id));
  return types;
}

/** The kinds of furniture around here. */
export function around(p) {
  const x = Math.floor(p.location.x), y = Math.floor(p.location.y), z = Math.floor(p.location.z), out = [], all = known();
  const area = new BlockVolume({ x: x - AROUND, y: y - 1, z: z - AROUND }, { x: x + AROUND, y: y + 4, z: z + AROUND });
  for (const k in all)
    try {
      if (all[k].length && p.dimension.containsBlock(area, { includeTypes: all[k] }, true)) out.push(k);
    } catch (e) {
      /* the edge of the loaded world */
    }
  return out;
}

const resting = new Map();
/** Ticks somebody is still cozy for. */
export const cozy = (p) => p.getDynamicProperty("ls:cozy") ?? 0;

export function tick() {
  const t = system.currentTick;
  if (t % 20 !== 11) return;
  for (const p of world.getAllPlayers()) {
    const left = cozy(p);
    if (left > 0) {
      p.setDynamicProperty("ls:cozy", left > 20 ? left - 20 : undefined);
      const life = p.getComponent("minecraft:health");
      if (t % 80 === 11 && life && life.currentValue > 0 && life.currentValue < life.effectiveMax) life.setCurrentValue(Math.min(life.effectiveMax, life.currentValue + 1));
    }
    rest(p, left);
  }
  if (t % 1200 === 11) for (const id of resting.keys()) if (!world.getEntity(id)) resting.delete(id);
}

function rest(p, left) {
  let r = resting.get(p.id);
  if (!r) resting.set(p.id, (r = { seconds: 0 }));
  const { x, y, z } = p.location;
  if (!r.at || Math.hypot(r.at.x - x, r.at.y - y, r.at.z - z) > 2 || p.getGameMode() === "Spectator") {
    r.at = { x, y, z };
    r.seconds = 0;
    return;
  }
  if (++r.seconds % REST || p.dimension.id !== W.dim.id || !Warmth.underRoof(p) || !Warmth.byFire(p)) return;
  const kinds = around(p).length;
  if (kinds < KINDS) {
    if (kinds && !r.told) p.onScreenDisplay.setActionBar(WORDS["cozy.more"].replace("%s", kinds));
    r.told ||= kinds > 0;
    return;
  }
  const ticks = kinds * MINUTES * 1200;
  if (!left) p.onScreenDisplay.setActionBar(WORDS.cozy.replace("%s", kinds * MINUTES));
  if (left < ticks - 600) p.setDynamicProperty("ls:cozy", ticks);
}

export function died(e) {
  if (e?.typeId === "minecraft:player") e.setDynamicProperty("ls:cozy", undefined);
}
