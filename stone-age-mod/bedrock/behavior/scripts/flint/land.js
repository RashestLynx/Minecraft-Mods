import { world, system } from "@minecraft/server";
import { SITES, RUINS } from "./places.js";
import { held, tell, nameOf } from "./store.js";
import * as Wilds from "./wilds.js";

/** Ruins, camps, vaults and halls. New land comes with a mark where one belongs, and it is built when somebody comes near. */
const MARK = "flintfall:site", NOTE = "flintfall:sites", RUIN = ["ruin_house", "ruin_hall", "ruin_tower", "ruin_shrine", "ruin_forge", "ruin_gate"], CAMP = ["camp_0", "camp_1", "camp_2", "camp_3"];
const KINDS = { ruin: RUIN, trader_camp: CAMP, vault: ["vault"], observatory: ["observatory"], archive: ["archive"], loom_hall: ["loom_hall"] }, MAPS = { "flintfall:vault_map": "vault", "flintfall:loom_map": "loom_hall" };
const REACH = 5;
/** The one place for this kind in a cell of the land. */
export function spot(kind, a, b) {
  const { gap, apart, salt } = SITES[kind], gx = a + 4096, gz = b + 4096, n = gap - apart, cx = a * gap + ((gx * 73 + gz * 179 + salt) % n), cz = b * gap + ((gx * 131 + gz * 57 + salt * 7) % n);
  return { kind, cx, cz, x: cx * 16 + 8, z: cz * 16 + 8, key: `${kind[0]}${kind.at(-1)}${a},${b}` };
}
/** What became of the vaults and halls: 1 is built, 0 has no room. */
let known;
const built = () => (known ??= JSON.parse(world.getDynamicProperty(NOTE) ?? "{}"));
const remember = (s, n) => {
  built()[s.key] = n;
  world.setDynamicProperty(NOTE, JSON.stringify(built()));
};
export function nearest(kind, { x, z }) {
  const { gap } = SITES[kind], a = Math.floor(x / 16 / gap), b = Math.floor(z / 16 / gap);
  let best;
  for (let i = -3; i <= 3; i++) for (let k = -3; k <= 3; k++) {
    const s = spot(kind, a + i, b + k), d = Math.hypot(s.x - x, s.z - z);
    if (built()[s.key] !== 0 && (!best || d < best.d)) best = { ...s, d };
  }
  return best;
}

const looked = new Set(), waiting = new Set();
/** The mark in this chunk, if the land there is awake. undefined: asleep, null: there is none. */
function mark(s) {
  const dim = Wilds.land();
  try {
    if (s.kind === "archive") {
      const y = -10 + ((s.cx * 7 + s.cz * 13 + 81920) % 41), b = dim.getBlock({ x: s.x, y, z: s.z });
      return b ? (b.typeId === MARK ? b : null) : undefined;
    }
    let b = dim.getTopmostBlock({ x: s.x, z: s.z });
    if (!b) return undefined;
    for (let i = 0; b && i < 34; i++, b = b.below()) if (b.typeId === MARK) return b;
    return null;
  } catch (e) {
    return undefined;
  }
}
const awake = (dim, x, z, w, l) => [[0, 0], [w, 0], [0, l], [w, l]].every(([a, c]) => {
  try { return !!dim.getBlock({ x: x + a, y: 60, z: z + c }); } catch (e) { return false; }
});
/** Which one it is follows from where it stands. */
const which = (s) => KINDS[s.kind][Math.abs((s.cx * 31 + s.cz * 17) % KINDS[s.kind].length)];
export function build(name, at, deep = false) {
  const r = RUINS[name], [w, h, l] = r.size, dim = Wilds.land(), o = { x: at.x - (w >> 1), y: at.y - (deep ? 0 : 1), z: at.z - (l >> 1) };
  if (!awake(dim, o.x, o.z, w, l)) return false;
  if (!deep) ground(dim, o, w, h, l);
  world.structureManager.place(`flintfall:${name}`, dim, o);
  for (const [x, y, z, loot] of r.chests) dim.runCommand(`loot insert ${o.x + x} ${o.y + y} ${o.z + z} loot "flint/chests/${loot}"`);
  for (const [id, [x, y, z], kind] of r.who) {
    const e = dim.spawnEntity(id, { x: o.x + x, y: o.y + y + 0.05, z: o.z + z }, kind ? { spawnEvent: `flintfall:${kind}` } : {});
    if (e.typeId !== "flintfall:trader") e.setDynamicProperty("flintfall:home", at);
  }
  return true;
}
/** Holes under it are filled, and trees and slopes in it cut away. */
function ground(dim, o, w, h, l) {
  const under = dim.getBlock({ x: o.x + (w >> 1), y: o.y - 1, z: o.z + (l >> 1) })?.typeId, fill = /sand/.test(under ?? "") ? under : "minecraft:dirt";
  dim.runCommand(`fill ${o.x} ${o.y + 1} ${o.z} ${o.x + w - 1} ${o.y + h} ${o.z + l - 1} air`);
  for (let x = 0; x < w; x++) for (let z = 0; z < l; z++) for (let y = 1; y <= 8; y++) {
    const b = dim.getBlock({ x: o.x + x, y: o.y - y, z: o.z + z });
    if (!b || !(b.isAir || b.isLiquid || /grass$|fern|snow_layer|leaves|vine|flower/.test(b.typeId) && b.typeId !== "ls:dry_grass")) break;
    b.setType(fill);
  }
}
function raise(s, b) {
  const at = b.location, deep = s.kind === "archive";
  if (!build(which(s), at, deep)) return false;
  if (b.typeId === MARK) b.setType("minecraft:air");
  if (s.kind === "vault" || s.kind === "loom_hall") remember(s, 1);
  return true;
}
/** Somebody follows a map to a place without a mark, in land older than the mod: it is built if there is dry ground. */
function found(p, kind) {
  const s = nearest(kind, p.location);
  if (!s || s.d > 56 || built()[s.key] === 1) return s;
  const b = mark(s);
  if (b === undefined || b) return s;
  const y = Wilds.top(p.dimension, s.x, s.z);
  if (y === undefined) remember(s, 0);
  else if (build(which(s), { x: s.x, y, z: s.z })) remember(s, 1);
  return s;
}
const WAYS = ["south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"];
export function guide(p, kind) {
  const s = found(p, kind);
  if (!s) return;
  const a = (Math.round((Math.atan2(-(s.x - p.location.x), s.z - p.location.z) / Math.PI) * 4) + 8) % 8;
  tell(p, s.d < 20 ? `${nameOf(kind)}: here` : `${nameOf(kind)}: ${Math.round(s.d)} blocks ${WAYS[a]}`);
}
export function tick() {
  const t = system.currentTick;
  if (t % 20 !== 13) return;
  for (const p of Wilds.people()) {
    const map = MAPS[held(p)?.typeId];
    if (map) guide(p, map);
    if (t % 40 !== 13) continue;
    const cx = Math.floor(p.location.x / 16), cz = Math.floor(p.location.z / 16);
    for (const kind in SITES) {
      const { gap } = SITES[kind];
      for (const a of new Set([Math.floor((cx - REACH) / gap), Math.floor((cx + REACH) / gap)])) for (const c of new Set([Math.floor((cz - REACH) / gap), Math.floor((cz + REACH) / gap)])) {
        const s = spot(kind, a, c);
        if (looked.has(s.key) || Math.abs(s.cx - cx) > REACH || Math.abs(s.cz - cz) > REACH) continue;
        const b = mark(s);
        if (b === undefined) continue;
        if (!b || raise(s, b)) looked.add(s.key);
        // One in a moment is enough.
        if (b) return;
      }
    }
  }
}
