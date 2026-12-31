import { system, ItemStack } from "@minecraft/server";
import { LOOKS } from "./places.js";
import { define, say, held, setHeld, wear, free, T, cells, nameOf, site, siteAt, spot } from "./store.js";

/** Carving a solid block into any shape, on a grid of eight by eight by eight. */
const N = 8, ALL = "ffffffffffffffff", SIZE = "flintfall:size", NOTE = "flintfall:carved", ID = "flintfall:chiseled_block";
const SOLID = /planks|_log$|_wood$|_stem$|_hyphae$|stone(_bricks)?$|bricks?$|brick_block$|_tiles$|concrete$|terracotta$|clay$|deepslate$|andesite$|diorite$|granite$|tuff$|basalt$|obsidian$|calcite$|quartz_block$|purpur_block$|prismarine$|polished_|smooth_|chiseled_|(gold|iron|copper|bronze|silver|steel|tin|zinc|diamond|emerald|lapis|coal|netherite)_block$|cut_copper$|ice$|dirt$|mud$|glass$|sandstone$|^flintfall:(cob|drystone|thatch|shingles|rammed_earth|wattle_and_daub|\w*plaster)$/;
const NOT = /slab|stairs|wall$|fence|door|button|pressure|sign|pane|redstone|grindstone|glowstone|powder|bookshelf|command|structure|barrier|bedrock|ancient|sticky/;
export const carvable = (id) => SOLID.test(id) && !NOT.test(id);
/** The nearest of the colours the small cells come in. */
const LIKE = [[/ice/, "ice"], [/gold/, "gold"], [/copper/, "copper"], [/bronze/, "bronze"], [/silver|quartz|calcite|diorite|white|plaster/, "silver"], [/iron_|glass/, "iron"], [/steel|netherite|blackstone|basalt|coal|obsidian|deepslate|black/, "steel"], [/honey|yellow/, "honey"], [/brick|terracotta|orange|crimson/, "bronze"], [/clay/, "clay"], [/planks|log|wood|stem|hyphae|shingle|dirt|mud|cob|earth|wattle/, "wood"], [/thatch|sand/, "feed"], [/red|purpur/, "berry"], [/blue|lapis|prismarine/, "water"], [/slate|flint|tuff/, "flint"]];
const like = (id) => LIKE.find(([r, l]) => r.test(id) && LOOKS.includes(l))?.[1] ?? "stone";
const size = (h) => h?.getDynamicProperty(SIZE) ?? 2;
const put = new Map(), touched = new Map();

define("chiseled_block", {
  floor: false,
  placed: true,
  keeps: false,
  fresh: () => ({ src: "minecraft:stone", c: Array(N).fill(ALL) }),
  every: 100,
  drops: (s) => [item(s.d)],
  /** Layers that are alike are drawn as one. */
  shows({ d }) {
    const out = [];
    for (let y = 0; y < N; ) {
      let to = y + 1;
      while (to < N && d.c[to] === d.c[y]) to++;
      const m = BigInt(`0x${d.c[y]}`);
      if (m) out.push(cells(like(d.src), m, [0.5, y / N, 0.5], { high: (to - y) * 2 }));
      y = to;
    }
    return out;
  },
});
const item = (d) => {
  const s = new ItemStack(ID, 1);
  s.setDynamicProperty(NOTE, JSON.stringify(d));
  s.nameTag = `§rCarved ${nameOf(d.src)}`;
  return s;
};
export function holding(p, h) {
  const n = h?.typeId === ID && h.getDynamicProperty(NOTE);
  if (n) put.set(p.id, n);
}
export function placed(p, block) {
  if (block.typeId !== ID) return;
  const s = site(block), n = put.get(p.id);
  put.delete(p.id);
  if (n) s.d = JSON.parse(n);
  s.sync();
}

const NUDGE = { Up: [0, 1, 0], Down: [0, -1, 0], North: [0, 0, -1], South: [0, 0, 1], East: [1, 0, 0], West: [-1, 0, 0] };
export function carve(s, at, face, n, add) {
  const f = NUDGE[face] ?? [0, 0, 0], k = add ? 0.01 : -0.01, [x, y, z] = [at.x + f[0] * k, at.y + f[1] * k, at.z + f[2] * k].map((v) => Math.floor(v * N)), snap = (v) => v - (v % n);
  if (Math.min(x, y, z) < 0 || Math.max(x, y, z) >= N) return false;
  let m = 0n, any = false;
  for (let c = snap(z); c < snap(z) + n; c++) for (let a = snap(x); a < snap(x) + n; a++) m |= 1n << BigInt(c * N + a);
  for (let b = snap(y); b < snap(y) + n; b++) {
    const was = BigInt(`0x${s.d.c[b]}`), now = add ? was | m : was & ~m;
    if (was !== now) any = true;
    s.d.c[b] = now.toString(16).padStart(16, "0");
  }
  if (!any) return false;
  if (s.d.c.every((c) => /^0+$/.test(c))) s.clear();
  else s.sync();
  return true;
}
/** The first cell of the shape somebody looks at, as the block itself is felt as a whole. */
function aim(s, p, at) {
  const v = p.getViewDirection(), c = s.d.c.map((h) => BigInt(`0x${h}`));
  let q = { ...at }, last;
  for (let i = 0; i < 160; i++) {
    const [x, y, z] = [q.x, q.y, q.z].map((n) => Math.floor(n * N));
    if (i && (Math.min(x, y, z) < 0 || Math.max(x, y, z) >= N)) return undefined;
    if (Math.min(x, y, z) >= 0 && Math.max(x, y, z) < N) {
      if ((c[y] >> BigInt(z * N + x)) & 1n) return { hit: [x, y, z], last };
      last = [x, y, z];
    }
    q = { x: q.x + v.x * 0.012, y: q.y + v.y * 0.012, z: q.z + v.z * 0.012 };
  }
  return undefined;
}
const middle = ([x, y, z]) => ({ x: (x + 0.5) / N, y: (y + 0.5) / N, z: (z + 0.5) / N });
export function used({ player: p, block, blockFace, faceLocation, itemStack, isFirstEvent }) {
  if (!/_chisel$/.test(itemStack?.typeId ?? "") || !itemStack.typeId.startsWith("flintfall:")) return false;
  touched.set(p.id, system.currentTick);
  const ours = block.typeId === ID, add = p.isSneaking;
  if (!ours && (add || !carvable(block.typeId))) return false;
  if (isFirstEvent === false) return true;
  const dim = block.dimension, pos = block.location, at = spot(faceLocation, blockFace);
  system.run(() => {
    const b = p.isValid && dim.getBlock(pos), h = p.isValid && held(p);
    if (!b || h?.typeId !== itemStack.typeId) return;
    let s;
    if (b.typeId !== ID) {
      const src = b.typeId;
      b.setType(ID);
      s = siteAt(dim, pos);
      s.d = { src, c: Array(N).fill(ALL) };
    } else s = siteAt(dim, pos);
    const a = aim(s, p, at), cell = a && (add ? a.last : a.hit), n = size(h);
    if (cell ? !carve(s, middle(cell), undefined, n, add) : !carve(s, at, blockFace, n, add)) return;
    dim.playSound("use.stone", pos, { volume: 0.8, pitch: 1.3 });
    wear(p);
  });
  return true;
}
/** Used on nothing: another size. */
export function usedItem(p, h) {
  if (!/^flintfall:\w+_chisel$/.test(h?.typeId ?? "") || system.currentTick - (touched.get(p.id) ?? -99) < 6) return;
  system.run(() => {
    const s = p.isValid && held(p);
    if (s?.typeId !== h.typeId) return;
    const n = size(s) === 4 ? 1 : size(s) * 2;
    s.setDynamicProperty(SIZE, n);
    s.setLore([`§r§7${T("chisel_size", n)}`]);
    setHeld(p, s);
    say(p, "chisel_size", n);
  });
}
