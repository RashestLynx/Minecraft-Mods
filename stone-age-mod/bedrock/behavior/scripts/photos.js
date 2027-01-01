import { world, system, ItemStack } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";

/**
 * A camera that takes black and white pictures of what one sees. Scripts cannot look at the screen, so a picture is made the
 * way a painter would: one look for every dot of it, and the gray of what is there. It is kept in the photograph itself, and
 * shown as letters that look like two gray squares side by side (font/glyph_E8.png, and ui/server_form.json for how they are laid out).
 */
export const WIDE = 128, HIGH = 80, GRAYS = 16, MARK = "\u00a7p\u00a7h";
const FAR = 80, KEY = "ls:photo", RESTS = 40, BITE = 64;
/** How wide the picture is for its height, whatever the number of dots. */
const RATIO = 4 / 3;
const TALL = Math.tan((35 * Math.PI) / 180);
const FACE = { Up: 1, Down: 0.5, North: 0.8, South: 0.8, East: 0.64, West: 0.64 };
/** How light something is, where the game does not say so itself. The first that fits. */
const LOOKS = [[/snow|white|quartz|calcite|diorite|bone|powder/, 0.92], [/black|coal|obsidian|blackstone|deepslate|basalt|nether_brick/, 0.16], [/glowstone|sea_lantern|lamp|torch|lantern|fire|lava|bulb/, 0.98], [/ice|glass|sand|end_stone|birch_planks|gold|yellow/, 0.8], [/water/, 0.34], [/leaves|vine|fern|bush|sapling/, 0.3], [/grass|moss|crop|wheat|flower|cactus|green/, 0.47],
  [/spruce|dark_oak|mud|dirt|podzol|farmland|brown/, 0.3], [/_log|_wood|stem/, 0.34], [/planks|oak|acacia|jungle|birch|barrel|chest|crafting|hay/, 0.55], [/brick|terracotta|red|copper|mangrove|crimson/, 0.42], [/iron|steel|aluminum|tuff|andesite|light_gray/, 0.62], [/stone|cobble|gravel|ore|gray/, 0.5]];
const known = new Map(), rested = new Map();

const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
function light(b) {
  const id = b.typeId;
  if (!known.has(id)) {
    let v;
    try {
      const c = b.getMapColor?.();
      if (c?.alpha) v = c.red * 0.3 + c.green * 0.59 + c.blue * 0.11;
    } catch {}
    known.set(id, v ?? LOOKS.find(([r]) => r.test(id))?.[1] ?? 0.5);
  }
  return known.get(id);
}

/** Some number from 0 to 1 that is always the same for the same place. */
const speck = (x, y, z) => {
  const n = Math.sin(x * 12.9898 + y * 78.233 + z * 37.719) * 43758.5453;
  return n - Math.floor(n);
};
const hash = (s) => [...s].reduce((n, c) => (n * 31 + c.charCodeAt(0)) % 1009, 7) / 1009;

/** Who is in the picture: the box that each fills. */
function bodies(p, eye, d) {
  const out = [];
  for (const e of p.dimension.getEntities({ location: eye, maxDistance: 48, closest: 40 })) {
    if (e.id === p.id || e.getComponent("minecraft:riding")?.entityRidingOn?.id === p.id) continue;
    const l = e.location, off = { x: l.x - eye.x, y: l.y - eye.y, z: l.z - eye.z };
    if (off.x * d.x + off.y * d.y + off.z * d.z < 0.5) continue;
    let box;
    try {
      box = e.getAABB();
    } catch {
      continue;
    }
    const { center: c, extent: h } = box;
    out.push({ a: { x: c.x - h.x, y: c.y - h.y, z: c.z - h.z }, b: { x: c.x + h.x, y: c.y + h.y, z: c.z + h.z }, high: h.y * 2, mid: c, slim: Math.min(h.x, h.z) * 0.35, v: /skeleton|sheep|polar|snow|ghast/.test(e.typeId) ? 0.85 : 0.22 + hash(e.typeId) * 0.45 });
  }
  return out;
}

/** How far along the way one comes to this box, and how high up on it. */
function meets(o, q, d) {
  let near = 0, far = 1e9;
  for (const k of ["x", "y", "z"]) {
    if (Math.abs(d[k]) < 1e-6) {
      if (q[k] < o.a[k] || q[k] > o.b[k]) return undefined;
      continue;
    }
    const s = (o.a[k] - q[k]) / d[k], t = (o.b[k] - q[k]) / d[k];
    near = Math.max(near, Math.min(s, t));
    far = Math.min(far, Math.max(s, t));
  }
  return near <= far ? near : undefined;
}

/** All the dots, a few at a time. */
function* look(p, done) {
  const dim = p.dimension, eye = p.getHeadLocation(), d = p.getViewDirection(), yaw = (p.getRotation().y * Math.PI) / 180, out = [];
  const side = { x: -Math.cos(yaw), y: 0, z: -Math.sin(yaw) }, up = { x: side.y * d.z - side.z * d.y, y: side.z * d.x - side.x * d.z, z: side.x * d.y - side.y * d.x }, here = bodies(p, eye, d);
  const time = world.getTimeOfDay(), day = dim.id !== "minecraft:overworld" ? 0.6 : time < 12000 || time > 23500 ? 1 : time < 13500 ? 1 - ((time - 12000) / 1500) * 0.7 : 0.3;
  for (let y = 0; y < HIGH; y++) for (let x = 0; x < WIDE; x++) {
    if (out.length % BITE === BITE - 1) yield;
    const u = (((x + 0.5) / WIDE) * 2 - 1) * TALL * RATIO, v = (1 - ((y + 0.5) / HIGH) * 2) * TALL, w = { x: d.x + side.x * u + up.x * v, y: d.y + side.y * u + up.y * v, z: d.z + side.z * u + up.z * v }, n = Math.hypot(w.x, w.y, w.z);
    w.x /= n, w.y /= n, w.z /= n;
    // The sky is darker the higher one looks.
    let gray = (0.97 - clamp(w.y, 0, 1) * 0.35) * day, hit, far = FAR;
    try {
      hit = dim.getBlockFromRay(eye, w, { maxDistance: FAR, includeLiquidBlocks: true, includePassableBlocks: true });
    } catch {} // Where nothing is loaded there is only sky.
    if (hit) {
      const b = hit.block, f = hit.faceLocation, q = { x: b.x + f.x, y: b.y + f.y, z: b.z + f.z };
      far = Math.hypot(q.x - eye.x, q.y - eye.y, q.z - eye.z);
      const grain = 0.86 + speck(Math.floor(q.x * 4), Math.floor(q.y * 4), Math.floor(q.z * 4)) * 0.28, own = light(b), lamp = own > 0.97 ? 1 : day, lit = own * (FACE[hit.face] ?? 0.8) * grain * lamp, haze = clamp((far - 24) / (FAR - 24), 0, 1) ** 1.5;
      gray = lit * (1 - haze) + gray * haze;
    }
    for (const o of here) {
      const at = meets(o, eye, w);
      if (at === undefined || at >= far) continue;
      // Darker legs with air between them, and a lighter head.
      const h = (eye.y + w.y * at - o.a.y) / o.high;
      if (h < 0.35 && Math.abs((eye.x + w.x * at - o.mid.x) * side.x + (eye.z + w.z * at - o.mid.z) * side.z) < o.slim) continue;
      far = at;
      gray = clamp(o.v * (h < 0.35 ? 0.7 : h > 0.75 ? 1.3 : 1), 0, 1) * (0.9 + speck(Math.floor((eye.x + w.x * at) * 8), Math.floor((eye.y + w.y * at) * 8), 1) * 0.2) * day;
    }
    out.push(gray);
  }
  const low = Math.min(...out), wide = Math.max(0.25, Math.max(...out) - low);
  // Dots of two grays make one in between.
  const dots = out.map((g, i) => clamp(Math.floor(((g - low) / wide) * (GRAYS - 1) + [0.125, 0.625, 0.875, 0.375][(i % 2) + (Math.floor(i / WIDE) % 2) * 2]), 0, GRAYS - 1));
  let picture = "";
  for (let i = 0; i < dots.length; i += 2) picture += String.fromCharCode(0x100 + dots[i] * GRAYS + dots[i + 1]);
  done(picture);
}

/** Takes a picture, for a sheet of paper. */
export function take(p, worn, says) {
  const bag = p.getComponent("minecraft:inventory").container, free = p.getGameMode() === "Creative", now = system.currentTick;
  if ((rested.get(p.id) ?? -99) > now) return;
  let sheet = -1;
  for (let i = 0; i < bag.size && sheet < 0; i++) if (bag.getItem(i)?.typeId === "minecraft:paper") sheet = i;
  if (sheet < 0 && !free) return says("paper");
  rested.set(p.id, now + RESTS);
  if (!free) {
    const s = bag.getItem(sheet);
    if (s.amount > 1) s.amount--, bag.setItem(sheet, s);
    else bag.setItem(sheet);
  }
  worn();
  p.playSound("item.spyglass.stop_using", { pitch: 1.5 });
  p.camera.fade({ fadeTime: { fadeInTime: 0, holdTime: 0.05, fadeOutTime: 0.25 }, fadeColor: { red: 1, green: 1, blue: 1 } });
  const day = world.getDay();
  system.runJob(look(p, (picture) => {
    if (!p.isValid) return;
    const s = new ItemStack("ls:photograph");
    s.setDynamicProperty(KEY, picture);
    s.setLore([`\u00a7r\u00a77Day ${day}`]);
    const left = bag.addItem(s);
    if (left) p.dimension.spawnItem(left, p.location);
  }));
}

/** The letters that show it. */
export function letters(picture) {
  const rows = [];
  for (let y = 0; y < HIGH; y++) rows.push([...picture.slice((y * WIDE) / 2, ((y + 1) * WIDE) / 2)].map((c) => String.fromCharCode(0xe700 + c.charCodeAt(0))).join(""));
  return rows.join("\n");
}

export function show(p, s) {
  const picture = s?.getDynamicProperty(KEY);
  if (picture) new ActionFormData().title(MARK).body(letters(picture)).button("OK").show(p).catch(() => undefined);
}
