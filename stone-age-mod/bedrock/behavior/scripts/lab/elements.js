import { ActionFormData } from "@minecraft/server-ui";
import { ELEMENTS, MAKERS } from "./table.js";

/** All 118, and who has found which. Whatever somebody carries counts as found. */
const FOUND = "ls:elements", NUMBER = new Map(ELEMENTS.map(([, , id], i) => [id, i + 1]));

export function found(p) {
  try {
    return new Set(JSON.parse(p.getDynamicProperty(FOUND) ?? "[]"));
  } catch (e) {
    return new Set();
  }
}

/** `has`: the names of everything in somebody's pockets. */
export function look(p, has) {
  let all;
  const fresh = [];
  for (const id of has) {
    const z = NUMBER.get(id);
    if (!z || (all ??= found(p)).has(z)) continue;
    all.add(z);
    fresh.push([z, all.size]);
  }
  if (!fresh.length) return;
  p.setDynamicProperty(FOUND, JSON.stringify([...all]));
  if (fresh.length > 3) p.sendMessage(`§6You already have ${all.size} of the 118 elements. Hang up a Periodic Table to see them all.`);
  else for (const [z, n] of fresh) p.sendMessage(`§6New element: ${ELEMENTS[z - 1][1]} (${n} of 118)`);
  p.playSound("random.orb", { volume: 0.4, pitch: 0.7 });
}

/** The rows of the chart, by atomic number. */
const ROWS = [[1, 2], [3, 10], [11, 18], [19, 36], [37, 54], [55, 86], [87, 118]];
const show = (f, p, then) => void f.show(p).then((r) => r.selection !== undefined && then(r.selection)).catch(() => {});

/** The wall chart. */
export function chart(p) {
  const all = found(p), f = new ActionFormData().title("Periodic Table");
  const rows = ROWS.map(([a, b]) => ELEMENTS.slice(a - 1, b).map(([s], i) => `${all.has(a + i) ? "§a§l" : "§7"}${s}§r`).join("  "));
  f.body(`${all.size} of 118 found\n\n${rows.join("\n\n")}\n`);
  for (const [name, picture, kind] of MAKERS) {
    const mine = ELEMENTS.map((e, i) => [e, i + 1]).filter(([e]) => e[3] === kind);
    f.button(`${name}\n${mine.filter(([, z]) => all.has(z)).length} of ${mine.length}`, picture);
  }
  show(f, p, (i) => page(p, MAKERS[i], all));
}

function page(p, [name, , kind], all) {
  const lines = ELEMENTS.map((e, i) => [e, i + 1]).filter(([e]) => e[3] === kind).map(([[s, n, , , how], z]) => `${all.has(z) ? "§a" : "§7"}${z} ${n} (${s})§r\n${how}`);
  show(new ActionFormData().title(name).body(lines.join("\n\n") + "\n").button("Back"), p, () => chart(p));
}
