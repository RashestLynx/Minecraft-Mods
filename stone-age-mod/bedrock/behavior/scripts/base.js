import { world, system } from "@minecraft/server";
import { define, tell, use, swap, stack, known, held, setHeld } from "./flint/store.js";
import { MOON } from "./moonland.js";
import { WORDS } from "./spacewords.js";
import * as Oil from "./oil.js";

/**
 * What a moon base is made of. An oxygenator melts ice into oxygen while it has power, and fills the sealed room it stands in.
 * Solar panels make power, cells keep it for the night, and tethers carry both as far as somebody plants them.
 */
export const REACH = 8, NEAR = 6, ROOM = 4000, ICE = 12000, HOLDS = 96000, CELL = 48000, OWN = 2400, FUEL = 12000, TANK = 1200;
export const OXYGENATOR = "ls:oxygenator", SOLAR = "ls:solar_panel", POWER = "ls:power_cell", TETHER = "ls:oxygen_tether", AIRLOCK = "ls:airlock_door", PAD = "ls:launch_pad", AIR_TANK = "ls:air_tank", ROCKET_FUEL = "ls:rocket_fuel";
const NODES = new Set([OXYGENATOR, SOLAR, POWER, TETHER]);
export const text = (key, ...with_) => WORDS[key].replace(/%%|%s/g, (m) => (m === "%%" ? "%" : String(with_.shift())));
const says = (p, key, ...with_) => tell(p, text(key, ...with_));
const clamp = (v, a, b) => Math.max(a, Math.min(b, v)), onMoon = (dim) => dim.id === MOON;
const turn = (b, k, v) => b && b.permutation.getState(k) !== v && b.setPermutation(b.permutation.withState(k, v));

// ---------------------------------------------------------------- walls and rooms

/** What lets air by although it is no air. Everything else that is not listed is a whole block. */
const LOOSE = /slab|stairs|fence|_wall$|:wall$|door|pane$|bars$|torch|carpet|ladder|vine|rail|button|lever|pressure_plate|sign|banner|flower|sapling|chain|lantern|candle|bed$|skull|_head$|chest|anvil|cauldron|hopper|brewing|enchanting|grindstone|stonecutter|lectern|bell|campfire|cake|pot$|rod$|repeater|comparator|redstone_wire|tripwire|scaffolding|snow_layer|short_grass|tall_grass|fern|mushroom$|farmland|path$|composter|conduit|end_portal|dragon_egg|coral|pickle|bamboo|cactus|web|dripstone$|amethyst_(cluster|bud)|sculk_(vein|sensor|shrieker)|piston|^lf:|^flintfall:|^ls:(launch_pad|solar_panel|oxygen_tether|thermometer|oxygenator|power_cell)/;
const whole = new Map();
function tight(b) {
  if (b.isAir || b.isLiquid) return false;
  const id = b.typeId;
  if (id === AIRLOCK) return !b.permutation.getState("ls:open");
  if (!whole.has(id)) whole.set(id, !LOOSE.test(id) || /double_slab|_block$/.test(id));
  return whole.get(id);
}
const SIDES = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]], code = (x, y, z) => x + "," + y + "," + z;

/** All the air around it as far as walls go, or undefined if it gets out somewhere. Takes its time over it. */
function* room(s, then) {
  const { dim } = s, seen = new Set([code(s.x, s.y, s.z)]), list = [[s.x, s.y, s.z]], tops = new Map();
  for (let i = 0; i < list.length; i++) {
    const [x, y, z] = list[i];
    for (const [a, b, c] of SIDES) {
      const nx = x + a, ny = y + b, nz = z + c, k = code(nx, ny, nz);
      if (seen.has(k)) continue;
      let block;
      try {
        block = dim.getBlock({ x: nx, y: ny, z: nz });
      } catch (e) {
        /* out of the world */
      }
      if (!block || tight(block)) continue;
      const col = nx + "," + nz;
      if (!tops.has(col)) tops.set(col, dim.getTopmostBlock({ x: nx, z: nz })?.y ?? -999);
      if (list.length >= ROOM || ny > tops.get(col)) return then(undefined);
      seen.add(k);
      list.push([nx, ny, nz]);
    }
    if (i % 24 === 23) yield;
  }
  then(list.length > 1 ? seen : undefined);
}

/** What is only known while the world runs, by note: {from, seen, runs, sealed, air, looks}. */
const live = new Map();
const of = (s) => live.get(s.key) ?? (live.set(s.key, { seen: -99 }), live.get(s.key));
const nodes = (dim) => [...known()].filter((s) => NODES.has(s.id) && s.dim.id === dim.id && s.block?.typeId === s.id);
const near = (a, b, r) => (a.x - b.x) ** 2 + (a.y - b.y) ** 2 + (a.z - b.z) ** 2 <= r * r;
const running = (key) => key && live.get(key)?.runs;
const siteOf = (key) => [...known()].find((s) => s.key === key);

/** The oxygenator whose air fills this spot. */
export function airAt(dim, { x, y, z }) {
  const k = code(Math.floor(x), Math.floor(y), Math.floor(z));
  for (const s of known()) if (s.id === OXYGENATOR && s.dim.id === dim.id && running(s.key) && live.get(s.key).air?.has(k)) return s;
}
/** The oxygenator that somebody here is connected to by a tether. */
export function lineAt(dim, l) {
  for (const s of known()) {
    if ((s.id !== TETHER && s.id !== OXYGENATOR) || s.dim.id !== dim.id) continue;
    const from = live.get(s.key)?.from;
    if (running(from) && near({ x: s.x + 0.5, y: s.y + 0.5, z: s.z + 0.5 }, l, NEAR)) return siteOf(from);
  }
}
export function breathed(s, by) {
  if (!onMoon(s.dim)) return;
  s.d.oxygen = clamp(s.d.oxygen - by, 0, HOLDS);
  s.save();
}

// ---------------------------------------------------------------- machines

function sunny(s) {
  const time = world.getTimeOfDay();
  if ((s.dim.getTopmostBlock({ x: s.x, z: s.z })?.y ?? 999) > s.y || time > 12000) return false;
  return onMoon(s.dim) || (s.dim.id === "minecraft:overworld" && s.dim.getWeather() === "Clear");
}

/** Everything within reach of one another, from here. Another oxygenator counts for itself. */
function net(s) {
  let left = nodes(s.dim).filter((n) => n !== s);
  const all = [s];
  for (let i = 0; i < all.length; i++) {
    if (i && all[i].id === OXYGENATOR) continue;
    left = left.filter((n) => !(near(n, all[i], REACH) && all.push(n)));
  }
  return all;
}

export function work(s, dt = 20) {
  const now = system.currentTick, d = s.d, me = of(s), all = net(s), moon = onMoon(s.dim);
  let made = 0;
  for (const n of all) {
    if (n.id !== TETHER && n.id !== SOLAR) continue;
    const o = of(n);
    if (o.from !== undefined && o.from !== s.key && now - o.seen <= 45 && (n.id === SOLAR || running(o.from))) continue;
    o.from = s.key;
    o.seen = now;
    if (n.id === SOLAR && sunny(n)) made += dt * 2;
  }
  me.from = s.key;
  d.power += made - dt;
  for (const n of all) if (n.id === POWER) {
    const move = d.power > OWN ? Math.min(d.power - OWN, CELL - n.d.power) : d.power < 20 ? -Math.min(n.d.power, 120 - d.power) : 0;
    if (!move) continue;
    n.d.power += move;
    n.save();
    d.power -= move;
  }
  const powered = d.power >= 0, was = me.sealed;
  d.power = clamp(d.power, 0, OWN);
  if (moon && powered) d.oxygen = Math.max(0, d.oxygen - 1 - Math.floor((me.air?.size ?? 0) / 200));
  me.runs = powered && (!moon || d.oxygen > 0);
  turn(s.block, "ls:lit", me.runs);
  s.save();
  if (!moon || me.looks) return;
  me.looks = true;
  system.runJob(room(s, (air) => {
    me.looks = false;
    me.air = air;
    me.sealed = !!air;
    if (!was || air || !me.runs) return;
    s.sound("random.fizz", 0.8, 1);
    for (const p of s.dim.getPlayers({ location: s.at(), maxDistance: 24 })) says(p, "leak");
  }));
}

function status(s, p) {
  const moon = onMoon(s.dim), me = of(s);
  says(p, "status", moon ? Math.floor((s.d.oxygen * 100) / HOLDS) : 100, Math.floor((s.d.power * 100) / OWN), !moon ? WORDS.earthly : me.sealed ? text("sealed", me.air.size) : WORDS.open);
}

export function fillTank(s, item, most) {
  const wear = item.getComponent("minecraft:durability"), by = Math.min(most, wear.damage, onMoon(s.dim) ? Math.floor(s.d.oxygen / 20) : most);
  wear.damage -= by;
  breathed(s, by * 20);
  return by;
}

const machine = { placed: true, floor: false, every: 20 };
define(OXYGENATOR, {
  ...machine,
  fresh: () => ({ oxygen: 0, power: 0 }),
  click(s, p, h) {
    const id = h?.typeId, d = s.d, moon = onMoon(s.dim), runs = of(s).runs;
    if (/^(ls:moon_ice|minecraft:(packed_)?ice)$/.test(id ?? "")) {
      if (d.oxygen > HOLDS - ICE / 2) return says(p, "iced");
      use(p);
      d.oxygen = Math.min(HOLDS, d.oxygen + ICE);
      s.save();
      s.sound("random.glass", 1.3);
      return status(s, p);
    }
    if (!runs) return says(p, moon && d.oxygen <= 0 && d.power > 0 ? "dry" : "unpowered");
    if (id === AIR_TANK && h.getComponent("minecraft:durability").damage > 0) {
      fillTank(s, h, TANK);
      setHeld(p, h);
      s.sound("random.potion.brewed", 1.5);
      return says(p, "tank");
    }
    if (id === Oil.JET || (id === Oil.EMPTY && moon)) {
      // Oxygen makes kerosene burn without air. Ice is oxygen and hydrogen, which burns on its own.
      const needs = id === Oil.JET ? FUEL : FUEL * 2;
      if (moon && d.oxygen < needs) return says(p, id === Oil.JET ? "dry" : "more_ice");
      swap(p, stack(ROCKET_FUEL));
      breathed(s, needs);
      return s.sound("bucket.fill_water", 0.8);
    }
    status(s, p);
  },
  tick: work,
  gone: (s) => live.delete(s.key),
});
define(SOLAR, { ...machine, click: (s, p) => says(p, sunny(s) ? "sun" : "dark"), gone: (s) => live.delete(s.key) });
define(POWER, { ...machine, fresh: () => ({ power: 0 }), click: (s, p) => says(p, "cell", Math.floor((s.d.power * 100) / CELL)), gone: (s) => live.delete(s.key) });
define(TETHER, {
  ...machine,
  every: 10,
  click: (s, p) => says(p, running(of(s).from) ? "tether_on" : "tether_off"),
  tick(s) {
    const o = of(s);
    if (system.currentTick - o.seen > 45) o.from = undefined;
    turn(s.block, "ls:lit", !!running(o.from));
  },
  gone: (s) => live.delete(s.key),
});

/** As many side by side as one likes make one door. They open and close together: mind the air. */
define(AIRLOCK, {
  bare: true,
  click(s) {
    const first = s.block, open = !first.permutation.getState("ls:open"), door = [first], seen = new Set([code(s.x, s.y, s.z)]);
    for (let i = 0; i < door.length && door.length < 32; i++) for (const [x, y, z] of SIDES) {
      const b = door[i].offset({ x, y, z });
      if (b?.typeId !== AIRLOCK || seen.has(code(b.x, b.y, b.z))) continue;
      seen.add(code(b.x, b.y, b.z));
      door.push(b);
    }
    for (const b of door) turn(b, "ls:open", open);
    s.sound(open ? "tile.piston.out" : "tile.piston.in", 1.3, 0.6);
    if (onMoon(s.dim)) s.sound("random.fizz", 1.5, 0.4);
  },
});

// ---------------------------------------------------------------- the launch pad

/** Nine of them, three by three, are a pad. A rocket that comes back finds the nearest one and lands in its middle. */
export const FINDS = 256, PADS = "ls:launch_pads";
export const pads = () => JSON.parse(world.getDynamicProperty(PADS) ?? "[]");
const cells = (m) => Array.from({ length: 9 }, (_, k) => ({ x: m.x + (k % 3) - 1, y: m.y, z: m.z + Math.floor(k / 3) - 1 }));
const partAt = (dim, l) => {
  try {
    const b = dim.getBlock(l);
    return b?.typeId === PAD ? b.permutation.getState("ls:part") : undefined;
  } catch (e) {
    return undefined;
  }
};
define(PAD, { bare: true, click: (s, p) => says(p, s.block.permutation.getState("ls:part") ? "pad" : "pad_part") });

export function placed(block) {
  if (block.typeId !== PAD) return;
  const dim = block.dimension;
  for (const m of cells(block)) {
    const all = cells(m);
    if (!all.every((l) => partAt(dim, l) === 0)) continue;
    all.forEach((l, k) => turn(dim.getBlock(l), "ls:part", k + 1));
    world.setDynamicProperty(PADS, JSON.stringify([...pads().filter((q) => q.d !== dim.id || q.x !== m.x || q.y !== m.y || q.z !== m.z), { d: dim.id, x: m.x, y: m.y, z: m.z }]));
    return;
  }
}
export function broken(block, was) {
  const part = was.type.id === PAD ? was.getState("ls:part") : 0;
  if (!part) return;
  const dim = block.dimension, m = { x: block.x - ((part - 1) % 3) + 1, y: block.y, z: block.z - Math.floor((part - 1) / 3) + 1 };
  for (const l of cells(m)) if (partAt(dim, l)) turn(dim.getBlock(l), "ls:part", 0);
  world.setDynamicProperty(PADS, JSON.stringify(pads().filter((q) => q.d !== dim.id || q.x !== m.x || q.y !== m.y || q.z !== m.z)));
}
/** The middle of the nearest pad there, as far as one can tell from afar. */
export function padNear(id, x, z) {
  const far = (q) => Math.hypot(q.x - x, q.z - z);
  return pads().filter((q) => q.d === id && far(q) <= FINDS).sort((a, b) => far(a) - far(b))[0];
}
export const padWhole = (dim, m) => cells(m).every((l, k) => partAt(dim, l) === k + 1);
export function padUnder(dim, l) {
  const at = { x: Math.floor(l.x), y: Math.floor(l.y), z: Math.floor(l.z) }, part = partAt(dim, at);
  return part ? { x: at.x - ((part - 1) % 3) + 1, y: at.y, z: at.z - Math.floor((part - 1) / 3) + 1 } : undefined;
}
