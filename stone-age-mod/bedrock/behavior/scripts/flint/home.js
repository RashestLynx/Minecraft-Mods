import { BlockTypes } from "@minecraft/server";
import { F, T, say, tell, define, use, give, pack, heap, alike, stack, count, lying, cells, nameOf, unpack, pick } from "./store.js";
import { GROUPS } from "./words.js";
import { DIR, YAW, facing } from "./machines.js";

/** Shelves, racks, crates, troughs and nest boxes. */
const left = (b) => {
  const [x, , z] = DIR[facing(b)];
  return [z, -x];
};
// ---------------------------------------------------------------- the things themselves

/**
 * A note cannot say everything about a thing: what a potion does, the trim and color of armor, the pages of a book. So an
 * unseen helper in the block holds the things themselves. The note says what they are, in case the helper is ever lost.
 */
const KEEP = "flintfall:keep";
const holding = (s) => s.dim.getEntities({ type: KEEP, location: s.at(), maxDistance: 0.4 })[0];
const inside = (e) => e?.getComponent("minecraft:inventory")?.container;
const all = (c) => (c ? Array.from({ length: c.size }, (_, i) => c.getItem(i)) : []);
/** What a block holds. Blocks from before there were helpers get one with what their note says. */
function keep(s, noted) {
  const have = inside(holding(s));
  if (have) return have;
  const c = inside(s.dim.spawnEntity(KEEP, s.at()));
  noted(s.d).forEach((one, i) => one && c.setItem(i, one));
  return c;
}
const spill = (noted) => ({
  drops: (s) => (holding(s) ? all(inside(holding(s))).filter(Boolean) : noted(s.d).filter(Boolean)),
  gone(s) {
    const e = holding(s);
    inside(e)?.clearAll();
    e?.remove();
  },
});

/** The game holds blocks, flat items and tools at angles of their own, and each sits off its point by so much to the right and up. */
const BLOCK = 0, FLAT = 2, TOOL = 3, OFF = { [BLOCK]: [-0.1, -0.34], [FLAT]: [-0.07, 0.2], [TOOL]: [0.33, 0.35] }, BOW = [-0.05, 0.09];
const TOOLS = /(_sword|_pickaxe|_axe|_shovel|_hoe|_spear|_knife|_hammer|_chisel|_saw|:bow|:trident|:mace|:stick|:bone|_rod|_on_a_stick)$/;
/** Blocks that are a flat picture in the hand. */
const FLAT_BLOCKS = /^(lf:.*_parasol|ls:(fridge|freezer|flashlight)|flintfall:brass_lantern)$|^minecraft:.*(torch|lantern|flower_pot|sapling|door|bed|brewing_stand|cauldron|hopper|campfire|chain|ladder|rail|pane|bars|vine|vines|waterlily|flower|tulip|orchid|allium|azure_bluet|daisy|dandelion|poppy|lily_of_the_valley|rose|bush|lilac|peony|short_grass|tall_grass|fern|propagule|mushroom|fungus|roots|sprouts|coral|coral_fan|candle|sign|banner|cake|kelp|seagrass|sugar_cane|reeds|repeater|comparator|bell|wart|frame|lever|tripwire_hook|web|wheat|beetroot|pointed_dripstone|dripleaf|sea_pickle|turtle_egg|bamboo|amethyst_cluster|amethyst_bud|lichen|wire|string|petals|litter|eyeblossom|cocoa)$/;
const poseOf = (id) => (TOOLS.test(id) ? TOOL : id === "minecraft:crossbow" ? BLOCK : BlockTypes.get(id) && (/trapdoor$/.test(id) || !FLAT_BLOCKS.test(id)) ? BLOCK : FLAT);
/** A thing turned to whoever stands in front of the block: `right` and `up` as seen from there, `out` toward them. */
function facingOut(b, id, right, up, out, size) {
  const way = facing(b), [fx, , fz] = DIR[way], pose = poseOf(id), [r, u] = id === "minecraft:bow" ? BOW : OFF[pose], side = right - r * size;
  return lying(id, [0.5 + fz * side + fx * out, up - u * size, 0.5 - fx * side + fz * out], { size, flat: pose, yaw: YAW[way] });
}

const four = (d) => d.items.map((o) => (o ? unpack(o) : undefined));
const display = (rack) => ({
  placed: false,
  floor: false,
  fresh: () => ({ items: [null, null, null, null] }),
  click(s, p, h, { at }) {
    const [x, z] = left(s.block), i = ((at.x - 0.5) * x + (at.z - 0.5) * z > 0 ? 1 : 0) + (at.y > 0.5 ? 2 : 0), c = keep(s, four), was = c.getItem(i);
    if (was) {
      c.setItem(i, undefined);
      give(p, was);
    } else if (!h) return;
    else if (rack && !h.getComponent("minecraft:durability")) return say(p, "tools_only");
    else {
      const n = rack ? 1 : h.amount;
      c.setItem(i, h);
      use(p, n);
    }
    s.d.items = [0, 1, 2, 3].map((k) => pack(c.getItem(k)) ?? null);
    s.sound("block.itemframe.add_item");
    s.sync();
  },
  ...spill(four),
  shows: (s) => s.d.items.flatMap((o, i) => (o ? [facingOut(s.block, o.i, i % 2 ? 0.24 : -0.24, (rack ? 0.26 : 0.28) + (i < 2 ? 0 : rack ? 0.48 : 0.5), rack ? -0.36 : -0.25, rack ? 0.46 : 0.38)] : [])),
});
define("shelf", display(false));
define("tool_rack", display(true));

const piles = (d) => (d.kind ? heap(d.kind, d.n) : []);
/** What does not stack is counted by its kind, though each stays as it is. */
const same = (a, b) => a.isStackableWith(b) || (a.maxAmount === 1 && a.typeId === b.typeId);
/** Holds 32 stacks of one kind of thing. */
define("crate", {
  floor: false,
  fresh: () => ({ n: 0 }),
  click(s, p, h, { sneak }) {
    const d = s.d, c = keep(s, piles), kind = all(c).find(Boolean);
    if (h && (!kind || same(kind, h)) && !/shulker_box$|backpack|book_bag|linen_sack$|bundle$/.test(h.typeId)) {
      const some = h.clone(), n = sneak ? 1 : h.amount;
      some.amount = n;
      const over = c.addItem(some)?.amount ?? 0;
      if (n > over) use(p, n - over);
    } else if (!h && kind) {
      const items = all(c), last = items.findLastIndex(Boolean), one = items[last], n = sneak ? 1 : one.amount;
      if (one.amount > n) {
        const rest = one.clone();
        rest.amount -= n;
        c.setItem(last, rest);
        one.amount = n;
      } else c.setItem(last, undefined);
      give(p, one);
    }
    const now = all(c).filter(Boolean);
    d.n = now.reduce((n, one) => n + one.amount, 0);
    if (d.n) d.kind = { ...pack(now[0]), n: 1 };
    else delete d.kind;
    s.sound("hit.wood", 1.2);
    s.sync();
    if (d.n) say(p, "crate", d.kind.t ?? nameOf(d.kind.i), d.n, now[0].maxAmount * 32);
    else say(p, "crate_empty");
  },
  ...spill(piles),
  shows: (s) => (s.d.kind ? [facingOut(s.block, s.d.kind.i, 0, 0.5, 0.53, 0.5)] : []),
});

const HERD = ["minecraft:cow", "minecraft:pig", "minecraft:sheep", "minecraft:chicken", "minecraft:goat", "minecraft:rabbit"], BRED = "flintfall:bred", FED = "flintfall:fed";
const around = (s, types) => types.flatMap((type) => s.dim.getEntities({ type, location: s.at(), maxDistance: 8 })).filter((e) => Math.abs(e.location.x - s.x - 0.5) < 6.5 && Math.abs(e.location.y - s.y) < 4 && Math.abs(e.location.z - s.z - 0.5) < 6.5);
const young = (e) => e.hasComponent("minecraft:is_baby");
define("trough", {
  placed: true,
  fresh: () => ({ n: 0 }),
  every: 100,
  click(s, p, h) {
    const n = GROUPS.feed.includes(h?.typeId) ? Math.min(h.amount, 64 - s.d.n) : 0;
    if (n > 0) {
      s.d.n += n;
      use(p, n);
      s.sound("dig.grass");
      s.sync();
    }
    say(p, "trough", s.d.n);
  },
  /** The young grow faster, and two of a kind have young, as long as the herd is small. */
  tick(s) {
    const d = s.d, herd = d.n ? around(s, HERD) : [], t = Date.now();
    let ate = false;
    const rested = (e) => !young(e) && t - (e.getDynamicProperty(BRED) ?? 0) > 300000;
    for (const e of herd) {
      if (d.n <= 0) break;
      if (young(e)) {
        if (Math.random() > 0.25) continue;
        const fed = (e.getDynamicProperty(FED) ?? 0) + 1;
        e.setDynamicProperty(FED, fed);
        if (fed >= 6) e.triggerEvent("minecraft:ageable_grow_up");
        d.n--;
        ate = true;
      } else if (herd.length < 14 && rested(e)) {
        const mate = herd.find((o) => o.id !== e.id && o.typeId === e.typeId && rested(o));
        if (!mate || d.n < 2) continue;
        for (const o of [e, mate]) {
          o.setDynamicProperty(BRED, t);
          try { s.dim.spawnParticle("minecraft:heart_particle", { ...o.location, y: o.location.y + 1.2 }); } catch (x) {}
        }
        s.dim.spawnEntity(e.typeId, e.location, { spawnEvent: "minecraft:entity_born" });
        d.n -= 2;
        ate = true;
        break;
      }
    }
    if (!ate) return;
    s.sound("random.eat", 0.8);
    s.sync();
  },
  drops: (s) => count("minecraft:wheat", s.d.n),
  shows: ({ d }) => (d.n ? [cells("feed", 0xffffffffffffffffn, [0.5, 0.125, 0.5], { wide: 0.6875, high: 0.25 + (d.n / 64) * 2 })] : []),
});
define("nest_box", {
  placed: true,
  fresh: () => ({ n: 0, time: 0 }),
  every: 100,
  click(s, p) {
    if (!s.d.n) return say(p, "nest");
    give(p, stack("minecraft:egg", s.d.n));
    s.d.n = 0;
    s.sync();
  },
  tick(s) {
    const d = s.d, n = around(s, ["minecraft:chicken"]).filter((e) => !young(e)).length;
    if (!n || d.n >= 8) return;
    s.save();
    if ((d.time += Math.min(n, 4)) < 60) return;
    d.time = 0;
    d.n++;
    s.sound("mob.chicken.plop");
    s.sync();
  },
  drops: (s) => count("minecraft:egg", s.d.n),
  shows: ({ d }) => Array.from({ length: Math.min(5, d.n) }, (_, i) => lying("minecraft:egg", [0.36 + (i % 3) * 0.14, 0.25, 0.42 + Math.floor(i / 3) * 0.16], { size: 0.25, flat: 0 })),
});
