import { world, system } from "@minecraft/server";
import { F, T, say, tell, define, held, setHeld, swap, use, give, wear, stack, count, lying, cells, nameOf, siteAt, free } from "./store.js";
import { GROUPS, FLUID } from "./words.js";
import * as Work from "./work.js";
import * as M from "./machines.js";
import { now } from "../clock.js";

/** Barrels, pressing, fermenting, distilling, cheese and bees. */
const SOFT = ["milk", "apple_juice", "berry_juice", "honey"], ALCOHOL = ["cider", "berry_wine", "mead", "ale", "spirits"];
const FERMENT = { apple_juice: "cider", berry_juice: "berry_wine", honey_water: "mead", mash: "ale" }, SLOW = 6000;
const LOG = /^minecraft:(?!mushroom)[a-z_]*(log|wood|stem|hyphae)$/, ALL = 0xffffffffffffffffn;
const is = (n) => (id) => id === F(n), among = (g) => (id) => GROUPS[g].includes(id);
const fluid = (f) => FLUID[f] ?? nameOf(f);
/** What was in it, what goes in, what it turns into, what comes out, and how long that takes. */
export const BREWS = [
  ["", is("rot"), "", "compost", 4800], ["water", is("salt"), "brine", null, 100], ["water", is("minecraft:bone_meal"), "lime", null, 100], ["water", (id) => LOG.test(id), "tannin", null, 1200],
  ["water", is("honey_jug"), "honey_water", null, 100], ["water", is("flour"), "mash", null, 100], ["milk", is("salt"), "", "curds", 1200],
  ["brine", among("pickles"), "", "pickled_vegetables", 2400], ["brine", among("cures"), "", "cured_meat", 2400],
  ["lime", is("raw_hide"), "", "soaked_hide", 2400], ["tannin", is("scraped_hide"), "", "minecraft:leather", 2400],
];
const brew = (d, id) => id && BREWS.find(([f, wants]) => f === d.fluid && wants(id));
function pour(p, name) {
  use(p);
  give(p, stack(`${name}_jug`));
}
define("barrel", {
  fresh: () => ({ fluid: "", amount: 0, n: 0, time: 0 }),
  every: 20,
  click(s, p, h, { sneak }) {
    const d = s.d, id = h?.typeId, jug = id === "flintfall:water_jug";
    if (!d.fluid && !d.n && (jug || id === "minecraft:water_bucket")) {
      Object.assign(d, { fluid: "water", amount: 4 });
      if (!free(p)) setHeld(p, stack(jug ? "jug" : "minecraft:bucket"));
      s.sound("bucket.empty_water");
      return s.sync();
    }
    for (const f of SOFT) if (id === `flintfall:${f}_jug` && !d.n && f !== "honey" && (!d.fluid || (d.fluid === f && d.amount < 4))) {
      Object.assign(d, { amount: d.fluid ? d.amount + 1 : 1, fluid: f, time: 0 });
      swap(p, stack("jug"));
      s.sound("bucket.empty_water", 1.3);
      return s.sync();
    }
    if (id === "flintfall:jug" && !d.n && (d.fluid === "water" || SOFT.includes(d.fluid) || ALCOHOL.includes(d.fluid))) {
      pour(p, d.fluid);
      if (d.fluid !== "water" && --d.amount <= 0) d.fluid = "";
      s.sound("bucket.fill_water", 1.3);
      return s.sync();
    }
    const b = brew(d, id);
    if (b && (!d.n || (d.i === id && b[3] && d.n < 16))) {
      const n = !b[3] || b[3] === "curds" ? 1 : Math.min(h.amount, 16 - d.n);
      Object.assign(d, { i: id, n: d.n + n, time: 0 });
      if (id === "flintfall:honey_jug") swap(p, stack("jug"));
      else use(p, n);
      s.sound("random.splash", 1.5);
      s.sync();
    } else if (!h && d.n) {
      for (const one of count(d.i, d.n)) give(p, one);
      Object.assign(d, { n: 0, time: 0 });
      return s.sync();
    } else if (!h && sneak && d.fluid) {
      d.fluid = "";
      return s.sync();
    }
    if (!d.n && FERMENT[d.fluid]) return say(p, "ferment", fluid(d.fluid), d.amount, Math.ceil((SLOW - d.time) / 20));
    const on = d.n && brew(d, d.i);
    if (on) say(p, "barrel_time", nameOf(d.i), Math.ceil((on[4] - d.time) / 20));
    else if (d.fluid) say(p, "barrel", fluid(d.fluid));
    else say(p, "barrel_empty");
  },
  tick(s, dt) {
    const d = s.d, b = d.n ? brew(d, d.i) : undefined;
    if (!d.n && FERMENT[d.fluid]) {
      s.save();
      if ((d.time += dt) < SLOW) return;
      Object.assign(d, { time: 0, fluid: FERMENT[d.fluid] });
      s.sound("potion.brewed", 0.8);
      return s.sync();
    }
    if (!b) return;
    s.save();
    if ((d.time += dt) < b[4]) return;
    Object.assign(d, { time: 0, fluid: b[2], n: !b[3] ? 0 : b[3] === "curds" ? d.amount : d.n, i: b[3] ? F(b[3]) : d.i });
    s.sync();
  },
  drops: (s) => (s.d.n ? count(s.d.i, s.d.n) : []),
  shows: ({ d }) => [...(d.fluid ? [cells(look(d.fluid), ALL, [0.5, 0.78, 0.5], { wide: 0.625, high: 0.25 })] : []), ...(d.n ? [lying(d.i, [0.5, d.fluid ? 0.84 : 0.25, 0.5])] : [])],
});
const LOOK = { water: "water", brine: "brine", lime: "lime", milk: "lime", apple_juice: "amber", cider: "amber", berry_juice: "berry", berry_wine: "berry", honey_water: "honey", honey: "honey", mead: "honey", mash: "mash", ale: "mash" };
const look = (f) => LOOK[f] ?? "tannin";

// ---------------------------------------------------------------- the press

function squeezes(id = "") {
  if (/^minecraft:(apple|melon_slice)$|^flintfall:pear$/.test(id)) return "apple_juice";
  if (/^minecraft:(sweet|glow)_berries$|^flintfall:(blueberries|cranberries)$/.test(id) || GROUPS.orchard_fruit.includes(id)) return "berry_juice";
  if (id === "minecraft:honeycomb") return "honey";
  return id === "flintfall:curd_bundle" ? "cheese" : undefined;
}
const batch = (d) => ({ cheese: 1, honey: 2 })[squeezes(d.i)] ?? 4;
const can = (d) => {
  const k = d.n ? squeezes(d.i) : undefined;
  return !!k && d.n >= batch(d) && (k === "cheese" || !d.ready || (d.juice === k && d.ready < 4));
};
function crank(s) {
  const d = s.d;
  s.sound("mob.slime.small", 0.7);
  if (++d.turns < 5) return s.sync();
  const k = squeezes(d.i);
  d.turns = 0;
  d.n -= batch(d);
  if (k === "cheese") s.drop([stack("raw_cheese"), stack("linen")], [0.5, 1.1, 0.5]);
  else {
    Object.assign(d, { juice: k, ready: d.ready + 1 });
    if (k === "honey") s.drop(stack("beeswax"), [0.5, 1.1, 0.5]);
  }
  s.sync();
}
define("fruit_press", {
  placed: true,
  floor: false,
  fresh: () => ({ n: 0, ready: 0, turns: 0, juice: "" }),
  every: 5,
  click(s, p, h, { sneak }) {
    const d = s.d, id = h?.typeId;
    if (squeezes(id) && (!d.n || (d.i === id && d.n < 16))) {
      const n = Math.min(h.amount, 16 - d.n);
      Object.assign(d, { i: id, n: d.n + n });
      use(p, n);
      s.sound("dig.wood", 1.2);
    } else if (id === "flintfall:jug" && d.ready > 0) {
      pour(p, d.juice);
      if (!--d.ready) d.juice = "";
      s.sound("bucket.fill_water", 1.3);
    } else if (!h && sneak && d.n) {
      give(p, stack(d.i, d.n));
      Object.assign(d, { n: 0, turns: 0 });
    } else if (!h && can(d)) crank(s);
    s.sync();
    say(p, "press", d.n, d.ready);
  },
  tick(s, dt) {
    const v = M.power(s, dt);
    if (v <= 0 || !can(s.d) || (s.charge = (s.charge ?? 0) + v * dt) < 20) return;
    s.charge = 0;
    crank(s);
  },
  drops: (s) => (s.d.n ? count(s.d.i, s.d.n) : []),
  shows: ({ d }) => [M.works(4, 0, { amount: d.turns }), ...(d.ready ? [cells(d.juice === "honey" ? "honey" : look(d.juice), ALL, [0.5, 0.1, 0.5], { wide: 0.68, high: 0.15 * d.ready + 0.15 })] : []), ...(d.n ? [lying(d.i, [0.5, 0.3, 0.5])] : [])],
});

// ---------------------------------------------------------------- the still

const under = (s) => {
  const f = siteAt(s.dim, { x: s.x, y: s.y - 1, z: s.z });
  return Work.lit(f) && f.d.temp > 100;
};
define("copper_still", {
  fresh: () => ({ wash: 0, spirits: 0, time: 0 }),
  every: 20,
  click(s, p, h) {
    const d = s.d, id = h?.typeId;
    if (ALCOHOL.some((f) => f !== "spirits" && id === `flintfall:${f}_jug`) && d.wash + d.spirits < 4) {
      d.wash++;
      swap(p, stack("jug"));
      s.sound("bucket.empty_water", 1.3);
    } else if (id === "flintfall:jug" && d.spirits > 0) {
      pour(p, "spirits");
      d.spirits--;
      s.sound("bucket.fill_water", 1.3);
    }
    s.save();
    say(p, under(s) ? "still" : "still_cold", d.wash, d.spirits);
  },
  tick(s, dt) {
    const d = s.d;
    if (!d.wash || !under(s)) return;
    s.save();
    if ((d.time += dt) < 1200) return;
    Object.assign(d, { time: 0, wash: d.wash - 1, spirits: d.spirits + 1 });
    s.sound("potion.brewed");
  },
});

// ---------------------------------------------------------------- cheese and bees

const set = (b, k, v) => b.setPermutation(b.permutation.withState(`flintfall:${k}`, v));
const dark = (b) => (b.getSkyLightLevel ? b.getSkyLightLevel() === 0 : (b.dimension.getTopmostBlock({ x: b.x, z: b.z })?.y ?? b.y) > b.y + 3);
/** Ripens one step. In a dark cellar it turns into blue cheese. */
export function ripen(b) {
  const a = b.permutation.getState("flintfall:age");
  if (a >= 2) return;
  set(b, "age", a + 1);
  if (a === 1 && dark(b)) set(b, "blue", true);
}
/** Bees move in from a nearby nest or skep, then make honey, as long as there are flowers and it isn't winter. */
export function bees(b) {
  const stage = b.permutation.getState("flintfall:stage");
  if (stage === 2 || now.clock.season() === "Winter") return false;
  let flowers = 0, home = stage === 1;
  for (let x = -7; x <= 7; x++) for (let y = -3; y <= 3; y++) for (let z = -7; z <= 7; z++) {
    const q = b.offset({ x, y, z });
    if (!q || q.isAir) continue;
    const id = q.typeId;
    if (/^minecraft:(dandelion|poppy|blue_orchid|allium|azure_bluet|\w+_tulip|oxeye_daisy|cornflower|lily_of_the_valley|wither_rose|torchflower|sunflower|lilac|rose_bush|peony|pitcher_plant|cherry_leaves|flowering_azalea|open_eyeblossom|wildflowers|pink_petals|cactus_flower)$/.test(id) || (id === "flintfall:flax" && q.permutation.getState("flintfall:age") === 7)) flowers++;
    else if (/^minecraft:(bee_nest|beehive)$/.test(id) || (id === "flintfall:skep" && q.permutation.getState("flintfall:stage") > 0)) home = true;
  }
  if (!home || flowers < 4) return false;
  set(b, "stage", stage + 1);
  return true;
}
const BEES = "\u00a7r\u00a77Bees live in it", carried = new Map();
define("skep", {
  bare: true,
  click(s, p, h, { sneak }) {
    const stage = s.state("stage");
    if (stage === 2 && GROUPS.knives.includes(h?.typeId)) {
      s.drop(stack("minecraft:honeycomb", 3));
      s.set("stage", 1);
      wear(p);
      p.applyDamage(1, { cause: "entityAttack" });
      return s.sound("block.beehive.shear");
    }
    if (h || !sneak) return say(p, `skep_${stage}`);
    const one = stack("skep");
    if (stage) one.setLore([BEES]);
    s.block.setType("minecraft:air");
    give(p, one);
  },
});
export function holding(p, item) {
  if (item?.typeId === "flintfall:skep" && item.getLore().includes(BEES)) carried.set(p.id, system.currentTick);
}
export function placed(p, block) {
  if (block.typeId === "flintfall:skep" && system.currentTick - (carried.get(p.id) ?? -9) < 3) set(block, "stage", 1);
}

// ---------------------------------------------------------------- jugs

/** An empty jug, held over water. */
export function scoop(p, item) {
  const can = item?.typeId === "flintfall:watering_can";
  if (item?.typeId !== "flintfall:jug" && !can) return false;
  const b = p.getBlockFromViewDirection({ includeLiquidBlocks: true, maxDistance: 5 })?.block;
  if (!b || !/^minecraft:(flowing_)?water$/.test(b.typeId) || b.permutation.getState("liquid_depth")) return false;
  if (can) {
    const h = held(p), d = h.getComponent("minecraft:durability");
    d.damage = 0;
    setHeld(p, h);
  } else swap(p, stack("water_jug"));
  p.playSound("bucket.fill_water", { pitch: 1.2 });
  return true;
}
export function milk(p, cow) {
  if (!cow.isValid || held(p)?.typeId !== "flintfall:jug") return;
  swap(p, stack("milk_jug"));
  p.playSound("mob.cow.milk");
}
const tipsy = new Map();
export function drank(p, id = "") {
  if (!ALCOHOL.some((f) => id === `flintfall:${f}_jug`)) return;
  const t = system.currentTick, was = tipsy.get(p.id), a = was && was.until > t ? Math.min(3, was.a + 1) : 0;
  tipsy.set(p.id, { a, until: t + 1800 });
  if (a >= 2) p.addEffect("nausea", 200 * a);
  if (a >= 3) p.addEffect("slowness", 600, { amplifier: 1 });
}
