import { F, T, say, tell, free, pick, held, setHeld, bag, use, give, swap, wear, stack, pack, unpack, heap, count, define, site, siteAt, place, lying, cells, nameOf, clock } from "./store.js";
import { BY_MATERIAL, SHAPES, METAL, GROUPS, COOK } from "./words.js";
import * as Smith from "./smith.js";

/** Chipping stone, shaping clay, the pit kiln, the firepit with its crucible and pot, and molds. */
const FLOOR = /air$|water|lava|^minecraft:(short_|tall_)?grass$|fern|flower|torch|fire$|snow_layer|leaf_pile|sapling/;
export const starts = { "minecraft:flint": "flint", "minecraft:clay_ball": "clay", "flintfall:loose_stone": "stone" };

// ---------------------------------------------------------------- cells

export const hex = (s) => BigInt("0x" + s);
export const bit = (x, z) => 1n << BigInt(z * 8 + x);
export const has = (m, i) => ((m >> BigInt(i)) & 1n) === 1n;
export function nearest(m, x, z, max) {
  let best = -1, bd = max * max;
  for (let i = 0; i < 64; i++) if (has(m, i)) {
    const d = ((i % 8) - x) ** 2 + ((i >> 3) - z) ** 2;
    if (d <= bd) (bd = d), (best = i);
  }
  return best;
}
const ALL = 0xffffffffffffffffn;
/** What still hangs together with the shape; the rest falls away. */
function connected(all, seed) {
  let cur = seed & all, was;
  do {
    was = cur;
    cur |= (((cur & 0x7f7f7f7f7f7f7f7fn) << 1n) | ((cur & 0xfefefefefefefefen) >> 1n) | ((cur << 8n) & ALL) | (cur >> 8n)) & all;
  } while (cur !== was);
  return cur;
}

// ---------------------------------------------------------------- lighting things

const LIGHTERS = new Set([F("firestarter"), "minecraft:flint_and_steel", "minecraft:torch"]);
/** Whether something caught fire; undefined when this cannot light anything. */
export function spark(p, s) {
  const h = held(p), id = h?.typeId;
  if (!LIGHTERS.has(id)) return undefined;
  const drill = id === F("firestarter"), ok = !drill || Math.random() < 0.4;
  if (id !== "minecraft:torch") wear(p);
  s.sound(ok ? "fire.ignite" : "hit.wood", 1.2);
  for (let i = 0; i < 4; i++) s.puff("minecraft:basic_smoke_particle", [0.3 + Math.random() * 0.4, 0.5, 0.3 + Math.random() * 0.4]);
  return ok;
}
export function smoke(s, high) {
  s.puff("minecraft:campfire_smoke_particle", [0.3 + Math.random() * 0.4, high, 0.3 + Math.random() * 0.4]);
  if (Math.random() < 0.3) s.sound("block.campfire.crackle", 0.8 + Math.random() * 0.3);
}

// ---------------------------------------------------------------- the workpiece

const RAW = { flint: "minecraft:flint", clay: "minecraft:clay_ball", stone: "flintfall:loose_stone" };
const shape = (d) => BY_MATERIAL[d.m][d.shape % BY_MATERIAL[d.m].length];
const target = (d) => hex(shape(d)[2][Math.min(d.layer, shape(d)[2].length - 1)]);
const patternName = (p, d) => say(p, "pattern", nameOf(F(shape(d)[0])));

define("workpiece", {
  fresh: () => ({ m: "flint", shape: 0, layer: 0, left: 0, used: 1, cells: "ffffffffffffffff" }),
  again: 4,
  click(s, p, h, { at, sneak }) {
    const d = s.d, clay = d.m === "clay";
    if (sneak) {
      if (!d.begun) d.shape++;
      s.sync();
      return patternName(p, d);
    }
    if (h?.typeId !== RAW[d.m]) return patternName(p, d);
    const want = target(d);
    let now = hex(d.cells);
    const todo = clay ? want & ~now : now & ~want, cell = nearest(todo, at.x * 8 - 0.5, at.z * 8 - 0.5, clay ? 3 : 1.6);
    if (cell < 0) return;
    d.begun = true;
    if (clay) {
      const cx = cell % 8, cz = cell >> 3;
      for (let dz = 0; dz < 3; dz++) for (let dx = 0; dx < 3; dx++) {
        const x = cx + dx, z = cz + dz;
        if (x > 7 || z > 7 || !(todo & bit(x, z))) continue;
        if (d.left === 0) {
          if (held(p)?.typeId !== RAW.clay) break;
          use(p);
          d.used++;
          d.left = 24;
        }
        now |= bit(x, z);
        d.left--;
      }
      s.sound("dig.gravel", 1.3);
      if ((want & ~now) === 0n) {
        d.layer++;
        now = 0n;
        if (d.layer >= shape(d)[2].length) return finish(s, p);
      }
    } else {
      now &= ~bit(cell % 8, cell >> 3);
      const more = nearest(now & ~want, cell % 8, cell >> 3, 1.5);
      if (more >= 0) now &= ~bit(more % 8, more >> 3);
      now = connected(now, want);
      s.sound("hit.stone", 1.4 + Math.random() * 0.3);
      s.puff("minecraft:critical_hit_emitter", [at.x, 0.2, at.z]);
      if (now === want) return finish(s, p);
    }
    d.cells = now.toString(16);
    s.sync();
  },
  drops: (s) => count(RAW[s.d.m], s.d.used),
  shows(s) {
    const d = s.d, look = d.m, layers = shape(d)[2];
    if (d.m !== "clay") return [cells(look, hex(d.cells), [0.5, 0.01, 0.5], { marks: target(d), green: true, high: 2 })];
    const out = [];
    for (let i = 0; i <= d.layer && i < layers.length; i++) out.push(cells(look, i < d.layer ? hex(layers[i]) : hex(d.cells), [0.5, 0.01 + i / 8, 0.5], { marks: i < d.layer ? 0n : hex(layers[i]), green: true, high: 2 }));
    return out;
  },
});
/** The cell a careful player would touch next. */
export function nextCell(s) {
  const now = hex(s.d.cells), want = target(s.d), todo = s.d.m === "clay" ? want & ~now : now & ~want;
  for (let i = 0; i < 64; i++) if (has(todo, i)) return i;
  return 0;
}
function finish(s, p) {
  const [n, k] = shape(s.d);
  s.sound("random.pop", 0.8);
  s.clear();
  give(p, stack(n, k));
}

// ---------------------------------------------------------------- starting something on the ground

/** Sneaking and using these on the ground starts a piece, a firepit or a kiln. */
const what = (id) => (starts[id] ? "workpiece" : id === F("dry_grass") ? "firepit" : fired(id) ? "pit_kiln" : undefined);
const solid = (b) => !!b && !b.isAir && !b.isLiquid && !FLOOR.test(b.typeId) && !/slab|stairs|fence|wall$|chest$|^flintfall:|^lf:/.test(b.typeId);
export function begins({ player, block, blockFace, itemStack }) {
  const id = itemStack?.typeId;
  if (!player.isSneaking || !id || blockFace !== "Up" || !what(id) || !solid(block)) return false;
  const above = block.above();
  return !!above && (above.isAir || /^minecraft:(short_grass|fern|snow_layer)$|^ls:(snow|leaf_pile)$/.test(above.typeId));
}
export function begin(dim, pos, p) {
  const h = held(p), id = h?.typeId, kind = what(id);
  if (!kind) return undefined;
  const s = place(dim, pos, kind);
  if (kind === "workpiece") {
    s.d.m = starts[id];
    s.d.cells = s.d.m === "clay" ? "0" : "ffffffffffffffff";
    s.d.left = s.d.m === "clay" ? 24 : 0;
    use(p);
    patternName(p, s.d);
  } else if (kind === "pit_kiln") fill(s, p, h);
  else {
    use(p);
    say(p, "firepit_build", 0);
  }
  s.sound("dig.gravel");
  s.sync();
  return s;
}

// ---------------------------------------------------------------- the pit kiln

const LOG = /^minecraft:(?!mushroom)[a-z_]*(log|wood|stem|hyphae)$/;
export function fired(id) {
  if (id === "flintfall:firewood") return "minecraft:charcoal";
  if (id === F("raw_crucible")) return F("crucible");
  if (!id?.startsWith("flintfall:raw_") || /raw_(jam|hide|cheese|glass_gob|.*_pie)$/.test(id)) return undefined;
  const n = id.slice(14);
  return { brick: "minecraft:brick", flower_pot: "minecraft:flower_pot", bowl: "flintfall:clay_bowl" }[n] ?? F(n);
}
const BURN = 1800;
function fill(s, p, h) {
  if (!fired(h?.typeId) || s.d.items.length >= 4) return false;
  s.d.items.push(h.typeId);
  use(p);
  return true;
}
const SIDES = [[1, 0], [-1, 0], [0, 1], [0, -1]];
const walled = (s) => SIDES.every(([x, z]) => solid(s.dim.getBlock({ x: s.x + x, y: s.y, z: s.z + z })));
define("pit_kiln", {
  fresh: () => ({ items: [], grass: 0, sticks: 0, wood: 0, time: 0 }),
  every: 10,
  click(s, p, h) {
    const d = s.d, id = h?.typeId;
    if (s.state("lit")) return say(p, "kiln_time", Math.ceil((BURN - d.time) / 20));
    if (d.grass === 0 && fill(s, p, h)) {
      s.sound("dig.decorated_pot");
      return s.sync();
    }
    const put = (k, most, each = 1) => {
      const n = Math.min(h.amount, Math.ceil((most - d[k]) / each));
      use(p, n);
      d[k] = Math.min(most, d[k] + n * each);
    };
    let used = true;
    if (id === F("dry_grass") && d.grass < 4) put("grass", 4);
    else if (id === "minecraft:stick" && d.grass === 4 && d.sticks < 4) put("sticks", 4);
    else if (LOG.test(id ?? "") && d.sticks === 4 && d.wood < 4) put("wood", 4, 2);
    else if (id === "flintfall:firewood" && d.sticks === 4 && d.wood < 4) put("wood", 4);
    else if (!id && d.grass === 0) {
      const one = d.items.pop();
      if (one) give(p, stack(one));
      if (!d.items.length) return s.clear();
    } else used = false;
    if (used) s.sound("dig.grass", 0.9);
    if (d.wood === 4 && !used) {
      if (!walled(s)) return say(p, "kiln_pit");
      const ok = spark(p, s);
      if (ok) {
        d.burning = true;
        s.set("lit", true);
      }
      if (ok !== undefined) return;
    }
    s.set("stage", d.wood ? 3 : d.sticks ? 2 : d.grass ? 1 : 0);
    s.sync();
    if (d.wood === 4) say(p, walled(s) ? "kiln_ready" : "kiln_pit");
    else say(p, "kiln_need", 4 - d.grass, 4 - d.sticks, 4 - d.wood);
  },
  tick(s, dt) {
    if (!s.state("lit")) return;
    smoke(s, 1.1);
    s.save();
    if ((s.d.time += dt) < BURN) return;
    s.drop([...s.d.items.map((i) => stack(fired(i))), stack("potash", 2)]);
    s.sound("random.fizz");
    s.clear();
  },
  drops(s) {
    const d = s.d, out = d.items.map((i) => stack(i));
    return d.burning ? out : [...out, ...count("dry_grass", d.grass), ...count("minecraft:stick", d.sticks), ...count("firewood", d.wood)];
  },
  shows: (s) => (s.d.grass ? [] : s.d.items.map((i, n) => lying(i, [n & 1 ? 0.72 : 0.28, 0.13, n & 2 ? 0.72 : 0.28], { size: 0.5 }))),
});

// ---------------------------------------------------------------- what is in a crucible or a pot

const PURE = ["copper", "tin", "bismuth", "zinc", "silver", "gold"], NUGGET = PURE.map((m) => F(m === "gold" ? "minecraft:gold_nugget" : `${m}_nugget`));
export const CAST = new Set(["copper", "bronze", "bismuth_bronze", "black_bronze"]);
const MIXES = [["bronze", { 0: [80, 92], 1: [8, 20] }], ["bismuth_bronze", { 0: [50, 70], 2: [10, 20], 3: [20, 35] }], ["black_bronze", { 0: [68, 84], 4: [8, 16], 5: [8, 16] }], ["brass", { 0: [60, 75], 3: [25, 40] }], ["electrum", { 4: [40, 60], 5: [40, 60] }]];
const total = (parts) => parts.reduce((a, b) => a + b, 0);
/** The metal a mix makes, if it makes one. */
export function metalOf(parts) {
  const all = total(parts), on = parts.map((v, i) => (v ? i : -1)).filter((i) => i >= 0);
  if (!all) return undefined;
  // Alone, only copper, silver and gold can be cast.
  if (on.length === 1) return [0, 4, 5].includes(on[0]) ? PURE[on[0]] : undefined;
  return MIXES.find(([, m]) => on.length === Object.keys(m).length && on.every((i) => m[i] && (parts[i] * 100) / all >= m[i][0] && (parts[i] * 100) / all <= m[i][1]))?.[0];
}
const melts = (parts) => (metalOf(parts) === "copper" ? 1084 : 1000);
export const props = (o, k) => (o?.p?.[k] ? JSON.parse(o.p[k]) : undefined);
function setProps(o, k, v) {
  o.p = { ...o.p };
  if (v) o.p[k] = JSON.stringify(v);
  else delete o.p[k];
  if (!Object.keys(o.p).length) delete o.p;
  const text = describe(o);
  if (text) o.l = ["\u00a7r\u00a77" + text];
  else delete o.l;
}
const MELT = "ff:melt", STEW = "ff:stew", FULL = "flintfall:full_crucible", EMPTY = F("crucible");
const mixText = (m) => T("crucible", m.parts.map((v, i) => (v ? `${METAL[PURE[i]]} ${v}` : "")).filter(Boolean).join(", "), total(m.parts));
export function describe(o) {
  const m = props(o, MELT), w = props(o, STEW);
  if (m) return m.hot && metalOf(m.parts) ? T("molten", METAL[metalOf(m.parts)], Math.floor(total(m.parts) / 10)) : mixText(m);
  if (w?.left) return T("pot_ready", w.left);
  return w?.n ? T("pot", w.n) : undefined;
}

// ---- meals
const FED = [["fruit", "f"], ["vegetable", "v"], ["grain", "g"], ["protein", "p"], ["dairy", "d"]];
const inGroup = (g, id) => GROUPS[g]?.includes(id);
export const letter = (id) => (id === "minecraft:egg" ? "e" : inGroup("pot_grains", id) ? "g" : FED.find(([g]) => inGroup(`diet/${g}`, id))?.[1] ?? "p");
/** What the game's own food gives: scripts are only told about ours. */
const VANILLA = {"minecraft:apple": [4, 2.4], "minecraft:baked_potato": [5, 6], "minecraft:beetroot": [1, 1.2], "minecraft:beef": [3, 1.8], "minecraft:bread": [5, 6], "minecraft:carrot": [3, 3.6], "minecraft:chicken": [2, 1.2], "minecraft:chorus_fruit": [4, 2.4], "minecraft:cod": [2, 0.4], "minecraft:cooked_beef": [8, 12.8], "minecraft:cooked_chicken": [6, 7.2], "minecraft:cooked_cod": [5, 6], "minecraft:cooked_mutton": [6, 9.6], "minecraft:cooked_porkchop": [8, 12.8], "minecraft:cooked_rabbit": [5, 6], "minecraft:cooked_salmon": [6, 9.6], "minecraft:cookie": [2, 0.4], "minecraft:dried_kelp": [1, 0.6], "minecraft:enchanted_golden_apple": [4, 9.6], "minecraft:glow_berries": [2, 0.4], "minecraft:golden_apple": [4, 9.6], "minecraft:golden_carrot": [6, 14.4], "minecraft:melon_slice": [2, 1.2], "minecraft:mutton": [2, 1.2], "minecraft:poisonous_potato": [2, 1.2], "minecraft:porkchop": [3, 1.8], "minecraft:potato": [1, 0.6], "minecraft:pufferfish": [1, 0.2], "minecraft:pumpkin_pie": [8, 4.8], "minecraft:rabbit": [3, 1.8], "minecraft:rotten_flesh": [4, 0.8], "minecraft:salmon": [2, 0.4], "minecraft:spider_eye": [2, 3.2], "minecraft:sweet_berries": [2, 0.4], "minecraft:tropical_fish": [1, 0.2], "minecraft:beetroot_soup": [6, 7.2], "minecraft:mushroom_stew": [6, 7.2], "minecraft:rabbit_stew": [10, 12], "minecraft:honey_bottle": [6, 1.2]};
/** How filling something is, and for how long. */
export function filling(s) {
  const f = s?.getComponent("minecraft:food");
  return f ? [f.nutrition, f.nutrition * f.saturationModifier * 2] : VANILLA[s?.typeId];
}
export function potFood(s) {
  if (!s || s.typeId === "flintfall:meal") return 0;
  const f = filling(s);
  return f ? f[0] : inGroup("pot_grains", s.typeId) || s.typeId === "minecraft:egg" ? 3 : 0;
}
const DISH = { p: "Stew", v: "Soup", g: "Porridge", e: "Scramble", f: "Compote" };
export function dish(mix) {
  let best = "p", n = 0;
  for (const k of "pvgef") {
    const c = [...mix].filter((x) => x === k).length;
    if (c > n) (n = c), (best = k);
  }
  return DISH[best];
}
/** One bowl out of a pot or a crock. o: the vessel as data, changed in place. */
export function serve(o, p) {
  const w = props(o, STEW), meal = stack("meal");
  meal.nameTag = `\u00a7r${dish(w.mix)}`;
  meal.setDynamicProperty("ff:meal", JSON.stringify([w.food, w.sat, w.mix]));
  meal.setLore([`\u00a7r\u00a77Fills ${Math.round(w.food / 2)} drumsticks`]);
  give(p, meal);
  setProps(o, STEW, w.left > 1 ? { ...w, left: w.left - 1 } : undefined);
}
/** A crock of stew is served into bowls from the pockets. */
export function crock(p, h) {
  const o = pack(h);
  if (!props(o, STEW)?.left) return false;
  const c = bag(p);
  for (let i = 0; i < c.size; i++) {
    const b = c.getItem(i);
    if (b?.typeId !== "flintfall:clay_bowl") continue;
    if (b.amount > 1) b.amount--;
    c.setItem(i, b.amount > 1 || c.getItem(i).amount > 1 ? b : undefined);
    serve(o, p);
    setHeld(p, unpack(o));
    return true;
  }
  say(p, "need_bowl");
  return true;
}

// ---------------------------------------------------------------- the firepit

const POT = "flintfall:cooking_pot", CROCK = "flintfall:crock";
const coal = (id) => id === "minecraft:charcoal" || id === "minecraft:coal";
/** Ticks something burns. */
export function burns(id = "") {
  if (coal(id)) return 1600;
  if (id === "flintfall:firewood") return 400;
  if (id === "minecraft:coal_block") return 16000;
  if (id === "minecraft:blaze_rod") return 2400;
  if (id === "minecraft:dried_kelp_block") return 4000;
  if (LOG.test(id) || /^minecraft:.*(planks|_fence|_fence_gate|_stairs|trapdoor|bookshelf|ladder|chest|crafting_table|bow)$/.test(id)) return 300;
  if (/^minecraft:(stick|bamboo|.*(sapling|_wool|_carpet|wooden_.*|bowl))$/.test(id)) return 100;
  return 0;
}
const cap = (d) => d.max + (d.boost > 0 ? 400 : 0);
export const lit = (s) => s?.id === "flintfall:firepit" && s.state("lit") === true;
function status(s, p) {
  const d = s.d, m = props(d.slot, MELT), metal = Smith.metal(d.slot), temp = () => T("temp", Math.floor(d.temp), d.fuel?.n ?? 0);
  if (m && !metalOf(m.parts)) return say(p, "bad_mix");
  if (metal) return Smith.isHot(d.slot) ? say(p, "glowing") : cap(d) < Smith.heatFor(metal) ? say(p, "need_charcoal") : tell(p, temp());
  if (m && !m.hot && s.state("lit") && cap(d) < 1000) return say(p, "need_charcoal");
  const text = describe(d.slot);
  tell(p, text ? `${text}  ${temp()}` : temp());
}
define("firepit", {
  fresh: () => ({ burn: 0, done: 0, max: 750, temp: 20, boost: 0 }),
  every: 10,
  click(s, p, h, { sneak }) {
    const d = s.d, id = h?.typeId, stage = s.state("stage") ?? 0;
    if (stage < 4) {
      let now = stage;
      if (id === "flintfall:firewood") {
        const n = Math.min(h.amount, 4 - stage);
        use(p, n);
        s.set("stage", (now = d.built = stage + n));
        s.sound("dig.wood");
        if (now === 4) d.burn = 800;
        s.save();
      }
      return now === 4 ? say(p, "firepit_light") : say(p, "firepit_build", now);
    }
    if (!s.state("lit") && (d.burn > 0 || d.fuel)) {
      const ok = spark(p, s);
      if (ok) {
        d.burnt = true;
        s.set("lit", true);
      }
      if (ok !== undefined) return;
    }
    if (!d.slot && (id === EMPTY || id === FULL || id === POT)) {
      d.slot = { ...pack(h), n: 1 };
      use(p);
      d.done = 0;
      return s.sync();
    }
    const nug = NUGGET.indexOf(id);
    if ((d.slot?.i === EMPTY || d.slot?.i === FULL) && nug >= 0) {
      const m = props(d.slot, MELT) ?? { parts: [0, 0, 0, 0, 0, 0] }, n = Math.min(sneak ? 1 : h.amount, 40 - total(m.parts));
      if (n > 0) {
        use(p, n);
        m.parts[nug] += n;
        d.slot.i = FULL;
        setProps(d.slot, MELT, { parts: m.parts, hot: false });
        d.done = 0;
        s.sound("hit.chain", 1.4);
        s.sync();
      }
      return tell(p, mixText(m));
    }
    const pot = d.slot?.i === POT, w = props(d.slot, STEW);
    if (pot && w?.left && id === "flintfall:clay_bowl") {
      use(p);
      serve(d.slot, p);
      return s.sync();
    }
    if (pot && w?.left && id === CROCK && !props(pack(h), STEW)) {
      const c = pack(h);
      setProps(c, STEW, w);
      setHeld(p, unpack(c));
      setProps(d.slot, STEW);
      s.sound("random.splash", 1.3);
      return s.sync();
    }
    const food = potFood(h);
    if (pot && !w?.left && food > 0) {
      const was = w ?? { n: 0, food: 0, sat: 0, left: 0, mix: "" }, f = filling(h);
      if (was.n < 4) {
        setProps(d.slot, STEW, { n: was.n + 1, food: was.food + food, sat: was.sat + (f ? f[1] : 2), left: 0, mix: was.mix + letter(id) });
        use(p);
        d.done = 0;
        s.sound("random.splash", 1.6);
        s.sync();
      }
      return say(p, "pot", Math.min(4, was.n + 1));
    }
    if (!d.slot && h && (COOK[id] || Smith.metal(pack(h)))) {
      const n = Math.min(4, h.amount);
      d.slot = { ...pack(h), n };
      use(p, n);
      d.done = 0;
      return s.sync();
    }
    const time = burns(id);
    if (time > 0 && (!d.fuel || (d.fuel.i === id && d.fuel.n < 16))) {
      const n = Math.min(h.amount, sneak ? 1 : 16 - (d.fuel?.n ?? 0));
      d.fuel = { i: id, n: (d.fuel?.n ?? 0) + n };
      use(p, n);
      s.sound("dig.wood");
      s.save();
      return status(s, p);
    }
    if (!h && d.slot) {
      for (const one of heap(d.slot)) give(p, one);
      delete d.slot;
      d.done = 0;
      return s.sync();
    }
    status(s, p);
  },
  tick(s, dt) {
    const d = s.d;
    if (!s.state("lit")) {
      if (d.temp > 20) d.temp = Math.max(20, d.temp - dt);
      return;
    }
    s.save();
    smoke(s, 0.8);
    if (coal(d.fuel?.i) && d.max < 1000) d.burn = 0;
    if ((d.burn -= dt) <= 0) {
      if (!d.fuel) {
        s.set("lit", false);
        Object.assign(d, { max: 750, burn: 0 });
        return s.sound("random.fizz");
      }
      d.max = coal(d.fuel.i) ? 1200 : 750;
      d.burn = Math.max(20, burns(d.fuel.i));
      if (--d.fuel.n <= 0) delete d.fuel;
    }
    d.boost = Math.max(0, d.boost - dt);
    d.temp += d.temp < cap(d) ? (d.boost > 0 ? 5 : 2.5) * dt : -dt;
    if (d.slot) cook(s, d, dt);
    for (const e of s.dim.getEntities({ location: s.at(0.5, 0.2), maxDistance: 0.8, excludeFamilies: ["inanimate"], excludeTypes: ["minecraft:item"] })) if (dt && clock() % 20 < dt) e.applyDamage(1, { cause: "campfire" });
  },
  drops(s) {
    const d = s.d, out = [...(d.slot ? heap(d.slot) : []), ...(d.fuel ? heap(d.fuel) : [])];
    // Not burnt yet: the straw and the wood come back.
    if (!d.burnt) out.push(...count("dry_grass", 1), ...count("firewood", d.built ?? 0));
    return out;
  },
  shows: (s) => (s.d.slot ? [lying(s.d.slot.i, [0.5, 0.4, 0.5], { size: 0.6, flat: /pot$|crucible$/.test(s.d.slot.i) ? 0 : 1 })] : []),
});
function cook(s, d, dt) {
  const o = d.slot, metal = Smith.metal(o);
  if (metal) {
    if (d.temp < Smith.heatFor(metal)) return;
    const was = d.done;
    d.done += dt;
    if (was < 100 ? d.done >= 100 : Math.floor(was / 600) !== Math.floor(d.done / 600)) {
      d.slot = Smith.heated(o);
      if (was < 100) s.sound("random.fizz", 1.4);
      s.sync();
    }
    return;
  }
  if (o.i === FULL) {
    const m = props(o, MELT);
    if (!m || m.hot || !metalOf(m.parts) || d.temp < melts(m.parts) || (d.done += dt) < 200) return;
    setProps(o, MELT, { ...m, hot: true });
    s.sound("bucket.fill_lava", 0.8);
  } else if (o.i === POT) {
    const w = props(o, STEW);
    if (!w?.n || w.left || d.temp < 150 || (d.done += dt) < 300) return;
    setProps(o, STEW, { n: w.n, food: Math.min(20, Math.round((w.food * 1.5) / w.n) + w.n + Math.max(1, new Set(w.mix).size)), sat: Math.min(20, (w.sat * 1.5) / w.n + w.n), left: w.n, mix: w.mix });
    s.sound("potion.brewed");
  } else {
    const r = COOK[o.i];
    if (!r || d.temp < 150 || (d.done += dt) < r[1]) return;
    if (o.i === "flintfall:water_jug") s.drop(stack("jug"), [0.5, 1, 0.5]);
    d.slot = { i: r[0], n: o.n * r[2] };
  }
  d.done = 0;
  s.sync();
}
/** Air from a bellows. */
export function blow(s) {
  if (s?.id !== "flintfall:firepit") return;
  s.d.boost = 30;
}

// ---------------------------------------------------------------- molds

const COOL = 200, FORMS = ["axe_head", "pickaxe_head", "shovel_head", "hoe_head", "hammer_head", "blade", "ingot"];
const form = (s) => s.id.slice(10, -5);
export const casting = (metal, f) => (f === "ingot" ? Smith.ingot(metal) : F(`${metal}_${f === "blade" ? "blade_head" : f}`));
define(FORMS.map((f) => `${f}_mold`), {
  fresh: () => ({ time: 0 }),
  pass: (h) => !!h && /_mold$/.test(h.typeId),
  click(s, p, h) {
    const d = s.d;
    if (d.metal) {
      if (d.time < COOL) return say(p, "cooling");
      give(p, stack(casting(d.metal, form(s))));
      s.d = { time: 0 };
      s.sound("random.pop");
      return s.sync();
    }
    const o = pack(h), m = props(o, MELT), metal = m?.hot && total(m.parts) >= 10 ? metalOf(m.parts) : undefined;
    if (!metal) return say(p, "mold_need");
    if (form(s) !== "ingot" && !CAST.has(metal)) return say(p, "soft_metal");
    s.d = { metal, time: 0 };
    const all = total(m.parts), left = pour(m.parts, all);
    if (total(left)) setProps(o, MELT, { parts: left, hot: true });
    else {
      setProps(o, MELT);
      o.i = EMPTY;
    }
    setHeld(p, unpack(o));
    s.sound("bucket.empty_lava", 1.3);
    s.sync();
  },
  every: 10,
  tick(s, dt) {
    const d = s.d;
    if (!d.metal || d.time >= COOL) return;
    d.time += dt;
    s.save();
    if (d.time < COOL) return;
    s.sound("random.fizz", 1.5);
    s.sync();
  },
  drops: (s) => (s.d.metal && s.d.time >= COOL ? [stack(casting(s.d.metal, form(s)))] : []),
  shows: (s) => (s.d.metal ? [cells(s.d.time < COOL ? "hot" : s.d.metal, hex(MOLD[form(s)]), [0.5, 0.12, 0.5], { wide: 0.875, high: 1 })] : []),
});
const MOLD = { ...SHAPES };
/** Ten nuggets less, in the same mix. */
function pour(parts, all) {
  const out = parts.map((v) => Math.floor((v * (all - 10)) / all));
  for (let i = 0, miss = all - 10 - total(out); miss > 0 && i < 12; i++) if (out[i % 6] < parts[i % 6]) out[i % 6]++, miss--;
  return out;
}
