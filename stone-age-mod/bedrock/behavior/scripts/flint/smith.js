import { F, T, say, held, setHeld, bag, use, give, wear, stack, pack, unpack, heap, count, define, cells, nameOf, clock } from "./store.js";
import { SHAPES as MASKS, METAL, GROUPS } from "./words.js";
import { hex, nearest, spark, smoke, bit } from "./work.js";

/** Hot metal, anvils and the bloomery. */
export const SHAPES = ["axe_head", "pickaxe_head", "shovel_head", "hoe_head", "hammer_head", "blade", "knife_blade", "spear_head", "plate", "chisel_head", "saw_blade", "scythe_head", "prospecting_head", "shear_blade", "arrowheads"];
export const SOFT = ["silver", "gold", "brass", "electrum"], HARD = ["copper", "bronze", "bismuth_bronze", "black_bronze", "iron", "steel"];
const INGOT = () => hex(MASKS.ingot), BLOOM = 0x003c7e7e7e3c1800n;
export const pieces = (shape) => Math.ceil(bits(hex(MASKS[shape])) / bits(INGOT()));
const bits = (m) => [...m.toString(2)].filter((c) => c === "1").length;
export const ingot = (m) => (/^(copper|iron|gold)$/.test(m) ? `minecraft:${m}_ingot` : F(`${m}_ingot`));
const COLD = new Map([...HARD, ...SOFT].map((m) => [ingot(m), m]));
COLD.set("flintfall:iron_bloom", "iron").set("flintfall:blister_steel", "steel");
const HOT = "flintfall:hot_", UNTIL = "ff:until", WORK = "ff:work", PIECE = "flintfall:unfinished_work";
/** What a hot one is when it has gone cold. */
const cooled = (id) => (id === "flintfall:hot_iron_bloom" || id === "flintfall:hot_blister_steel" ? `flintfall:${id.slice(HOT.length)}` : ingot(id.slice(HOT.length, -6)));
const plain = (o) => (o?.i.startsWith(HOT) ? cooled(o.i) : o?.i);

/** The metal of something that can be forged, given as data. */
export const metal = (o) => (o?.p?.[WORK] ? JSON.parse(o.p[WORK]).metal : COLD.get(plain(o)));
export const heatFor = (m) => ({ copper: 550, iron: 900, steel: 1000 })[m] ?? 600;
export const isHot = (o) => (o?.p?.[UNTIL] ?? 0) > clock();
const seconds = (until) => ["\u00a7r\u00a76" + T("hot", Math.max(1, Math.ceil((until - clock()) / 20)))];
/** The same thing, glowing. */
export function heated(o, until = (Math.floor(clock() / 600) + 5) * 600) {
  const id = plain(o), work = o.p?.[WORK];
  return { i: work ? PIECE : /bloom$|blister_steel$/.test(id) ? HOT + id.slice(10) : `${HOT}${COLD.get(id)}_ingot`, n: o.n, p: { ...o.p, [UNTIL]: until }, l: seconds(until) };
}
function cold(o) {
  const p = { ...o.p };
  delete p[UNTIL];
  return { i: o.p?.[WORK] ? PIECE : plain(o), n: o.n, ...(Object.keys(p).length ? { p, l: ["\u00a7r\u00a77" + METAL[metal(o)]] } : {}) };
}
/** Metal cools down in the pockets. */
export function pockets(p) {
  const c = bag(p);
  for (let i = 0; i < (c?.size ?? 0); i++) {
    const s = c.getItem(i);
    if (!s || !(s.typeId.startsWith(HOT) || s.typeId === PIECE)) continue;
    const o = pack(s);
    if (o.p?.[UNTIL] === undefined || isHot(o)) {
      if (o.p?.[UNTIL] !== undefined && i === p.selectedSlotIndex && clock() % 100 < 20) {
        s.setLore(seconds(o.p[UNTIL]));
        c.setItem(i, s);
      }
      continue;
    }
    c.setItem(i, undefined);
    c.addItem(unpack(cold(o)));
  }
}
export const tier = (m) => ({ iron: 2, steel: 3 })[m] ?? 1;

// ---------------------------------------------------------------- the anvil

const hammer = (id) => GROUPS.hammers.includes(id), goal = (d) => (d.shape < 0 ? INGOT() : hex(MASKS[SHAPES[d.shape]]));
function result(d) {
  if (d.shape < 0) return [ingot(d.metal === "iron" ? "iron" : "steel"), 1];
  const s = SHAPES[d.shape];
  return [F(`${d.metal}_${s === "blade" ? "blade_head" : s}`), s === "arrowheads" ? 6 : 1];
}
const hotNow = (d) => clock() < d.until;
const about = (s, p) => say(p, hotNow(s.d) ? "pattern" : "reheat", nameOf(result(s.d)[0]));
/** What lies on it, as data. */
function piece(d) {
  if (!d.metal) return undefined;
  const o = d.touched ? { i: PIECE, n: 1, p: { [WORK]: JSON.stringify({ metal: d.metal, shape: d.shape, cells: d.cells, spare: d.spare }) }, l: ["\u00a7r\u00a77" + METAL[d.metal]] }
    : { i: d.shape < 0 ? `flintfall:${d.metal === "iron" ? "iron_bloom" : "blister_steel"}` : ingot(d.metal), n: 1 };
  return hotNow(d) ? heated(o, d.until) : o;
}
const none = () => ({ shape: 0, spare: 0, cells: "0", until: 0 });
define(["copper_anvil", "bronze_anvil", "iron_anvil"], {
  anvil: true,
  fresh: none,
  again: 6,
  click(s, p, h, { at, sneak }) {
    const d = s.d, o = pack(h), m = metal(o), strong = { copper: 1, bronze: 2, iron: 3 }[s.id.slice(10, -6)];
    if (!d.metal) {
      if (!m) return say(p, "anvil_empty");
      if (tier(m) > strong) return say(p, "anvil_weak", METAL[m]);
      if (!isHot(o)) return say(p, "too_cold");
      const w = o.p?.[WORK] ? JSON.parse(o.p[WORK]) : undefined, raw = /iron_bloom$|blister_steel$/.test(o.i);
      s.d = { metal: m, until: o.p[UNTIL], touched: !!w, shape: w ? w.shape : raw ? -1 : SOFT.includes(m) ? 8 : 0, cells: w ? w.cells : (raw ? BLOOM : INGOT()).toString(16), spare: w?.spare ?? 0 };
      use(p);
      s.sound("random.anvil_land", 1.6, 0.4);
      s.sync();
      return about(s, p);
    }
    if (sneak) {
      if (!d.touched && d.shape >= 0 && !SOFT.includes(d.metal)) {
        d.shape = (d.shape + 1) % SHAPES.length;
        s.sync();
      }
      return about(s, p);
    }
    if (h && hammer(h.typeId)) {
      if (hit(s, at.x * 8 - 0.5, at.z * 8 - 0.5, p)) wear(p);
      return;
    }
    if (m === d.metal && !o.p?.[WORK] && d.shape >= 0 && !/iron_bloom$|blister_steel$/.test(o.i)) {
      if (!isHot(o)) return say(p, "too_cold");
      d.spare += bits(INGOT());
      d.touched = true;
      use(p);
      s.sound("random.anvil_land", 1.6, 0.4);
      return s.sync();
    }
    if (!h) {
      const out = unpack(piece(d));
      s.d = none();
      s.sync();
      return give(p, out);
    }
    about(s, p);
  },
  every: 20,
  tick(s) {
    if (s.d.metal && s.glow !== hotNow(s.d)) {
      s.glow = hotNow(s.d);
      s.sync();
    }
  },
  drops: (s) => (s.d.metal ? [unpack(piece(s.d))] : []),
  shows: (s) => (s.d.metal ? [cells(hotNow(s.d) ? "hot" : s.d.metal, hex(s.d.cells), [0.5, 0.63, 0.5], { marks: goal(s.d), green: true, high: 1.5 })] : []),
});

/** One hammer blow pushes spare metal to where the shape still needs it. Without a player it is a machine's. */
export function hit(s, x, z, p) {
  const d = s.d;
  if (!d.metal) return false;
  if (!hotNow(d)) {
    if (p) say(p, "reheat", nameOf(result(d)[0]));
    return false;
  }
  const want = goal(d);
  let now = hex(d.cells), any = false;
  const at = (i) => bit(i % 8, i >> 3);
  for (let i = 0; i < 2; i++) {
    const miss = want & ~now, extra = now & ~want;
    if (miss) {
      const to = nearest(miss, x, z, 99);
      if (extra) now &= ~at(nearest(extra, to % 8, to >> 3, 99));
      else if (d.spare > 0) d.spare--;
      else {
        if (!any && p) say(p, "more_metal");
        break;
      }
      now |= at(to);
    } else if (extra) now &= ~at(nearest(extra, x, z, 99));
    any = true;
  }
  if (!any) return false;
  d.touched = true;
  d.cells = now.toString(16);
  s.sound("random.anvil_land", 1.5 + Math.random() * 0.3, 0.5);
  s.puff("minecraft:lava_particle", [0.5, 0.8, 0.5]);
  if (now === want) {
    const [id, n] = result(d);
    s.d = none();
    if (p) give(p, stack(id, n));
    else s.drop(stack(id, n), [0.5, 1, 0.5]);
  }
  s.sync();
  return true;
}

// ---------------------------------------------------------------- the bloomery

const needs = (d) => d.iron + d.ingots * 2, takes = (d) => (d.ingots > 0 ? 3600 : 1800);
define("bloomery", {
  fresh: () => ({ iron: 0, ingots: 0, coal: 0, time: 0 }),
  every: 10,
  click(s, p, h) {
    const d = s.d, id = h?.typeId;
    if (s.state("lit")) return say(p, "kiln_time", Math.ceil((takes(d) - d.time) / 20));
    let n = 0;
    if (id === "minecraft:raw_iron" && !d.ingots) d.iron += n = Math.min(h.amount, 8 - d.iron);
    else if (id === "minecraft:iron_ingot" && !d.iron) d.ingots += n = Math.min(h.amount, 8 - d.ingots);
    else if (id === "minecraft:charcoal" || id === "minecraft:coal") d.coal += n = Math.min(h.amount, 16 - d.coal);
    else if (!id && needs(d) + d.coal > 0) {
      for (const one of this.drops(s)) give(p, one);
      s.d = this.fresh();
      return s.sync();
    } else if (needs(d) > 0 && d.coal >= needs(d)) {
      const ok = spark(p, s);
      if (ok) {
        d.coal -= needs(d);
        d.time = 0;
        s.set("lit", true);
        s.sync();
      }
      if (ok !== undefined) return;
    }
    if (n > 0) {
      use(p, n);
      s.sound("dig.stone");
      s.sync();
    }
    if (needs(d) > 0 && d.coal >= needs(d)) say(p, "kiln_ready");
    else say(p, "bloomery", d.iron, d.ingots, d.coal, needs(d));
  },
  tick(s, dt) {
    if (!s.state("lit")) return;
    smoke(s, 1.1);
    s.puff("minecraft:basic_flame_particle", [0.5, 1.05, 0.5]);
    s.save();
    const d = s.d;
    if ((d.time += dt) < takes(d)) return;
    const o = heated({ i: `flintfall:${d.ingots ? "blister_steel" : "iron_bloom"}`, n: 1 });
    for (let i = d.iron + d.ingots; i > 0; i--) s.drop(unpack(o), [0.5, 1.1, 0.5]);
    Object.assign(d, { iron: 0, ingots: 0, time: 0 });
    s.set("lit", false);
    s.sound("random.fizz", 0.8);
  },
  drops: ({ d }) => [...count("minecraft:raw_iron", d.iron), ...count("minecraft:iron_ingot", d.ingots), ...count("minecraft:charcoal", d.coal)],
});
