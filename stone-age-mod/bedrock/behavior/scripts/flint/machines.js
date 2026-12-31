import { F, say, tell, define, siteAt, site, held, use, give, stack, count, pick, heap } from "./store.js";
import { GROUPS } from "./words.js";
import * as Work from "./work.js";
import * as Smith from "./smith.js";

/** Windmills, water wheels, axles, gearboxes and the things they drive. */
export const DIR = { north: [0, 0, -1], south: [0, 0, 1], west: [-1, 0, 0], east: [1, 0, 0], up: [0, 1, 0], down: [0, -1, 0] };
export const YAW = { south: 0, west: 90, north: 180, east: 270 };
const BACK = { north: "south", south: "north", west: "east", east: "west", up: "down", down: "up" };
const AXIS = { north: "z", south: "z", west: "x", east: "x", up: "y", down: "y" };
export const facing = (b) => b.permutation.getState("minecraft:cardinal_direction") ?? "north";
const DRIVEN = new Set(["flintfall:pulverizer", "flintfall:fruit_press", "ls:quern"]), POUNDS = new Set(["flintfall:helve_hammer", "flintfall:bellows"]);
const ROTOR = "flintfall:windmill_rotor", WHEEL = "flintfall:water_wheel", CLUTCH = "flintfall:clutch";

/** Whether a block passes turning force through one of its sides. */
function connects(b, d) {
  const id = b.typeId;
  if (id === "flintfall:gearbox") return true;
  if (id === "flintfall:wooden_axle" || id === CLUTCH) return (id !== CLUTCH || b.permutation.getState("flintfall:engaged")) && AXIS[(b.permutation.getState("minecraft:block_face") ?? "up").toLowerCase()] === AXIS[d];
  if (id === WHEEL) return AXIS[facing(b)] === AXIS[d];
  if (id === ROTOR) return BACK[facing(b)] === d;
  if (POUNDS.has(id)) return facing(b) !== d;
  return DRIVEN.has(id) && d !== "down";
}

/** How hard the sky blows; told by the seasons. */
let sky = () => 0;
export const weather = (f) => (sky = f);
export function wind(b) {
  const [x, , z] = DIR[facing(b)], top = b.dimension.getTopmostBlock({ x: b.x + x, z: b.z + z });
  if (top && top.y > b.y) return 0;
  return ((Math.max(0, Math.min(0.7, (b.y - 64) / 100)) + (b.dimension.id === "minecraft:overworld" ? sky() : 0.5)) * b.permutation.getState("flintfall:sails")) / 4;
}
/** Flowing water anywhere around the rim turns the wheel; still water does nothing. */
export function water(b) {
  const x = AXIS[facing(b)] === "x" ? 0 : 1;
  let n = 0;
  for (let a = -1; a <= 1; a++) for (let y = -1; y <= 1; y++) {
    if (!a && !y) continue;
    const w = b.offset({ x: a * x, y, z: a * (1 - x) });
    if (w && /^minecraft:(flowing_)?water$/.test(w.typeId) && w.permutation.getState("liquid_depth")) n++;
  }
  return Math.min(1, n * 0.35);
}
/** All the power of a network, shared between everything it drives. */
export function speed(start) {
  const key = (b) => `${b.x} ${b.y} ${b.z}`, seen = new Set([key(start)]), next = [start];
  let power = 0, load = 0;
  while (next.length && seen.size < 256) {
    const b = next.shift(), id = b.typeId;
    if (id === ROTOR) power += wind(b);
    if (id === WHEEL) power += water(b);
    if (POUNDS.has(id) || DRIVEN.has(id)) load++;
    for (const [d, by] of Object.entries(DIR)) {
      if (!connects(b, d)) continue;
      const n = b.offset({ x: by[0], y: by[1], z: by[2] });
      if (!n || seen.has(key(n)) || !connects(n, BACK[d])) continue;
      seen.add(key(n));
      next.push(n);
    }
  }
  return Math.min(2, Math.round((power / Math.max(1, load * 0.6)) * 20) / 20);
}
/** What a machine's own note remembers of its speed, looked up anew every second. */
export function power(s, dt) {
  const t = (s.wait = (s.wait ?? 0) - dt);
  if (t > 0 && s.power !== undefined) return s.power;
  s.wait = 20;
  return (s.power = speed(s.block));
}

const KIND = { wooden_axle: 0, clutch: 0, water_wheel: 1, windmill_rotor: 2, helve_hammer: 3 };
export const works = (kind, yaw, set) => ({ type: "flintfall:works", at: [0.5, 0, 0.5], yaw, set: { kind, up: false, speed: 0, amount: 0, ...set } });
function turning(s) {
  const b = s.block, name = s.id.slice(10), kind = KIND[name];
  if (kind === undefined) return [];
  const face = kind ? undefined : (b.permutation.getState("minecraft:block_face") ?? "up").toLowerCase(), up = AXIS[face] === "y";
  return [works(kind, YAW[kind ? facing(b) : up ? "south" : face], { up, speed: s.power ?? 0, amount: kind === 2 ? b.permutation.getState("flintfall:sails") : 0 })];
}
function turn(s, dt) {
  const was = s.power, now = power(s, dt);
  if (was !== now) s.sync();
  return now;
}
const ahead = (s) => {
  const [x, y, z] = DIR[facing(s.block)];
  return siteAt(s.dim, { x: s.x + x, y: s.y + y, z: s.z + z });
};
const base = { placed: true, floor: false, every: 10, shows: turning, tick: turn };
define(["wooden_axle", "gearbox"], base);
define("clutch", {
  ...base,
  click(s) {
    s.set("engaged", !s.state("engaged"));
    s.sound("random.click");
    s.wait = 0;
  },
  tick(s, dt) {
    const on = Object.values(DIR).some(([x, y, z]) => (s.block.offset({ x, y, z })?.getRedstonePower() ?? 0) > 0);
    if (on !== !!s.d.on) {
      s.d.on = on;
      s.set("engaged", !on);
      s.save();
    }
    turn(s, dt);
  },
});
define("water_wheel", { ...base, click: (s, p) => say(p, "wheel", Math.round(water(s.block) * 100)) });
define("windmill_rotor", {
  ...base,
  click(s, p, h) {
    const sails = s.state("sails");
    if (h?.typeId === "flintfall:linen_sail" && sails < 4) {
      s.set("sails", (s.d.sails = sails + 1));
      use(p);
      s.sound("dig.cloth");
      s.wait = 0;
      return s.sync();
    }
    const [x, , z] = DIR[facing(s.block)], top = s.dim.getTopmostBlock({ x: s.x + x, z: s.z + z });
    if (top && top.y > s.y) return say(p, "no_wind");
    say(p, "rotor", sails, Math.round(speed(s.block) * 100));
  },
  drops: (s) => count("linen_sail", s.d.sails ?? 0),
});
/** Pounds whatever lies on the anvil in front of it. */
define("helve_hammer", {
  ...base,
  every: 5,
  tick(s, dt) {
    const v = turn(s, dt);
    if (v <= 0 || (s.charge = (s.charge ?? 0) + v * dt) < 25) return;
    s.charge = 0;
    const a = ahead(s);
    if (a?.kind?.anvil) Smith.hit(a, Math.floor(Math.random() * 8), Math.floor(Math.random() * 8));
  },
});
/** Blows air into the firepit in front of it: hotter and faster. */
define("bellows", { ...base, shows: undefined, tick: (s, dt) => power(s, dt) > 0 && Work.blow(ahead(s)) });

// ---------------------------------------------------------------- things that are driven

export function crush(id = "") {
  if (id === "minecraft:raw_copper") return [F("copper_nugget"), 9];
  if (id === "minecraft:raw_gold") return ["minecraft:gold_nugget", 12];
  const o = /^(?:ls:raw_|ls:|flintfall:)(tin|bismuth|zinc|silver)(?:_ore)?$/.exec(id);
  if (o) return [`flintfall:${o[1]}_nugget`, 6];
  if (id === "minecraft:cobblestone" || id === "minecraft:stone") return ["minecraft:gravel", 1];
  if (id === "minecraft:gravel") return ["minecraft:sand", 1];
  if (id === "minecraft:bone") return ["minecraft:bone_meal", 5];
  return undefined;
}
define("pulverizer", {
  placed: true,
  floor: false,
  every: 5,
  fresh: () => ({ n: 0, blows: 0 }),
  click(s, p, h) {
    const d = s.d, id = h?.typeId;
    if (crush(id) && (!d.n || (d.i === id && d.n < 64))) {
      const n = Math.min(h.amount, 64 - d.n);
      Object.assign(d, { i: id, n: d.n + n });
      use(p, n);
      s.sound("dig.gravel");
    } else if (!h && d.n) {
      give(p, stack(d.i, d.n));
      d.n = 0;
      return s.sync();
    }
    s.sync();
    say(p, "pulverizer", d.n, Math.round(speed(s.block) * 100));
  },
  tick(s, dt) {
    const d = s.d, v = power(s, dt);
    if (!d.n || v <= 0 || (s.charge = (s.charge ?? 0) + v * dt) < 20) return;
    s.charge = 0;
    s.sound("dig.stone", 0.6);
    s.save();
    if (++d.blows < 3) return;
    d.blows = 0;
    const [id, n] = crush(d.i), [x, , z] = DIR[pick(["north", "south", "east", "west"])];
    d.n--;
    s.drop(count(id, n), [0.5 + x * 0.7, 0.4, 0.5 + z * 0.7]);
    s.sync();
  },
  drops: (s) => (s.d.n ? count(s.d.i, s.d.n) : []),
});

/** The quern: by hand it grinds one at a time. A wheel or a windmill that turns it does the work and only wants to be filled. */
export const grinds = (id) => id === "minecraft:wheat" || GROUPS.pot_grains.includes(id);
export function fill(block, p) {
  if (speed(block) <= 0) return false;
  const s = site(block), h = held(p), n = Math.min(h?.amount ?? 0, 64 - s.d.n);
  if (n > 0) {
    s.d.n += n;
    use(p, n);
    s.sound("dig.grass");
    s.save();
  }
  tell(p, `Wheat left: ${s.d.n}`);
  return true;
}
define("ls:quern", {
  floor: false,
  every: 5,
  fresh: () => ({ n: 0 }),
  tick(s, dt) {
    const v = s.d.n ? power(s, dt) : 0;
    if (v <= 0 || (s.charge = (s.charge ?? 0) + v * dt) < 20) return;
    s.charge = 0;
    const b = s.block;
    b.setPermutation(b.permutation.withState("ls:turn", (b.permutation.getState("ls:turn") + 1) % 4));
    s.sound("block.grindstone.use", 0.7, 0.35);
    if ((s.d.turns = (s.d.turns ?? 0) + 1) >= 4) {
      s.d.turns = 0;
      s.d.n--;
      s.drop(stack("flour"));
    }
    s.save();
  },
  drops: (s) => (s.d.n ? count("minecraft:wheat", s.d.n) : []),
});
