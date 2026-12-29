import { F, T, say, tell, define, use, give, pack, heap, alike, stack, count, lying, cells, nameOf, unpack, pick } from "./store.js";
import { GROUPS } from "./words.js";
import { DIR, YAW, facing } from "./machines.js";

/** Shelves, racks, crates, troughs and nest boxes. */
const left = (b) => {
  const [x, , z] = DIR[facing(b)];
  return [z, -x];
};
const display = (rack) => ({
  placed: false,
  floor: false,
  fresh: () => ({ items: [null, null, null, null] }),
  click(s, p, h, { at }) {
    const [x, z] = left(s.block), i = ((at.x - 0.5) * x + (at.z - 0.5) * z > 0 ? 1 : 0) + (at.y > 0.5 ? 2 : 0), was = s.d.items[i];
    if (was) {
      s.d.items[i] = null;
      for (const one of heap(was)) give(p, one);
    } else if (!h) return;
    else if (rack && !h.getComponent("minecraft:durability")) return say(p, "tools_only");
    else {
      const n = rack ? 1 : h.amount;
      s.d.items[i] = { ...pack(h), n };
      use(p, n);
    }
    s.sound("block.itemframe.add_item");
    s.sync();
  },
  drops: (s) => s.d.items.filter(Boolean).flatMap((o) => heap(o)),
  shows(s) {
    const b = s.block, f = DIR[facing(b)], [x, z] = left(b), back = rack ? -0.36 : -0.25;
    return s.d.items.flatMap((o, i) => {
      if (!o) return [];
      const u = i % 2 ? 0.24 : -0.24, y = rack ? (i < 2 ? 0.26 : 0.74) : i < 2 ? 0.28 : 0.78;
      return [lying(o.i, [0.5 + x * u + f[0] * back, y, 0.5 + z * u + f[2] * back], { size: rack ? 0.46 : 0.38, flat: 0, yaw: YAW[facing(b)] })];
    });
  },
});
define("shelf", display(false));
define("tool_rack", display(true));

/** Holds 32 stacks of one kind of thing. */
define("crate", {
  floor: false,
  fresh: () => ({ n: 0 }),
  click(s, p, h, { sneak }) {
    const d = s.d, max = (o) => unpack({ ...o, n: 1 })?.maxAmount ?? 64;
    if (h && (!d.kind || alike(d.kind, h)) && !/shulker_box$|backpack$|linen_sack$|bundle$/.test(h.typeId)) {
      d.kind ??= { ...pack(h), n: 1 };
      const n = Math.min(sneak ? 1 : h.amount, max(d.kind) * 32 - d.n);
      d.n += n;
      if (n) use(p, n);
    } else if (!h && d.n) {
      const n = Math.min(sneak ? 1 : max(d.kind), d.n);
      for (const one of heap(d.kind, n)) give(p, one);
      if (!(d.n -= n)) delete d.kind;
    }
    s.sound("hit.wood", 1.2);
    s.sync();
    if (d.kind) say(p, "crate", d.kind.t ?? nameOf(d.kind.i), d.n, max(d.kind) * 32);
    else say(p, "crate_empty");
  },
  drops: (s) => (s.d.kind ? heap(s.d.kind, s.d.n) : []),
  shows(s) {
    const f = DIR[facing(s.block)];
    return s.d.kind ? [lying(s.d.kind.i, [0.5 + f[0] * 0.53, 0.5, 0.5 + f[2] * 0.53], { size: 0.5, flat: 0, yaw: YAW[facing(s.block)] })] : [];
  },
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
