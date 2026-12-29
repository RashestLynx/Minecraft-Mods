import { ItemTypes } from "@minecraft/server";
import { ActionFormData, ModalFormData } from "@minecraft/server-ui";
import { PAGES, CRAFT, PICTURE, NAMED, FOUND, KIND } from "./pages.js";
import { COOK, BY_MATERIAL, SHAPES, GROUPS } from "./words.js";
import { F, nameOf } from "./store.js";
import { fired, casting, CAST, potFood } from "./work.js";
import * as Smith from "./smith.js";
import { crush } from "./machines.js";
import { BREWS } from "./cellar.js";

/** Every way to make something, those that are not crafting recipes too. */
const TAGS = { "#minecraft:planks": "Any planks", "#minecraft:logs": "Any log", "#minecraft:wool": "Any wool", "#minecraft:stone_crafting_materials": "Cobblestone", "#minecraft:coals": "Coal or charcoal", "#minecraft:wooden_slabs": "Any wooden slab" };
export const name = (id) => NAMED[id] ?? TAGS[id] ?? (id.startsWith("#") ? `Any ${nameOf(id.slice(1)).toLowerCase()}` : nameOf(id));
/** One thing needed: how many, and which will do. */
const need = (n, ids) => [n, Array.isArray(ids) ? ids.map(F) : [F(ids)]];
const cells = (hex) => [...BigInt(`0x${hex}`).toString(2)].filter((c) => c === "1").length;
/** The things in a group that will do. */
const like = (wants) => [...new Set([...Object.values(GROUPS).flat(), "minecraft:bone_meal", "minecraft:oak_log", F("rot"), F("salt"), F("flour"), "flintfall:honey_jug", F("raw_hide"), "flintfall:scraped_hide"])].filter((i) => wants(i));

let made, used;
export const making = (id) => (ready(), made.get(id) ?? []);
export const using = (id) => (ready(), used.get(id) ?? []);
function ready() {
  if (made) return;
  made = new Map();
  used = new Map();
  const add = (kind, out, n, needs, more = {}) => {
    const w = { kind, out: F(out), n, needs, ...more };
    if (!made.has(w.out)) made.set(w.out, []);
    made.get(w.out).push(w);
    for (const id of new Set(needs.flatMap((i) => i[1]))) {
      if (!used.has(id)) used.set(id, []);
      used.get(id).push(w);
    }
  };
  for (const out in CRAFT) for (const [n, shape, key] of CRAFT[out]) {
    if (typeof shape[0] === "number") add("craft", out, n, Object.values(key).map((ids, i) => [shape[i], ids]));
    else add("craft", out, n, Object.entries(key).map(([k, ids]) => [shape.join("").split(k).length - 1, ids]), { grid: shape, key: Object.keys(key) });
  }
  const cooked = new Map();
  for (const id in COOK) {
    const k = `${COOK[id][0]}*${COOK[id][2]}`;
    cooked.set(k, [...(cooked.get(k) ?? []), id]);
  }
  for (const [k, ids] of cooked) add("cook", k.split("*")[0], Number(k.split("*")[1]), [need(1, ids)]);
  for (const [m, from] of [["flint", "minecraft:flint"], ["stone", "loose_stone"], ["clay", "minecraft:clay_ball"]]) for (const [out, n, layers] of BY_MATERIAL[m]) {
    const clay = m === "clay";
    add(clay ? "clay" : "chip", out, n, [need(clay ? Math.ceil(layers.reduce((a, l) => a + cells(l), 0) / 24) : 1, from)], { mask: layers[layers.length > 1 && out.endsWith("_mold") ? 1 : 0] });
    const done = clay && fired(F(out));
    if (done) add("kiln", done, 1, [need(1, out)]);
  }
  add("kiln", "minecraft:charcoal", 1, [need(1, "firewood")]);
  add("kiln", "glass_gob", 1, [need(1, "raw_glass_gob")]);
  add("kiln_ash", "potash", 2, [need(4, "firewood"), need(4, "dry_grass"), need(4, "minecraft:stick")]);
  const mixes = { copper: { copper: 10 }, bronze: { copper: 9, tin: 1 }, bismuth_bronze: { copper: 6, zinc: 3, bismuth: 1 }, black_bronze: { copper: 8, silver: 1, gold: 1 }, brass: { copper: 7, zinc: 3 }, electrum: { silver: 5, gold: 5 }, silver: { silver: 10 }, gold: { gold: 10 } };
  for (const m in mixes) for (const f of ["ingot", "axe_head", "pickaxe_head", "shovel_head", "hoe_head", "hammer_head", "blade"]) if (f === "ingot" || CAST.has(m))
    add("cast", casting(m, f), 1, [...Object.entries(mixes[m]).map(([o, n]) => need(n, o === "gold" ? "minecraft:gold_nugget" : `${o}_nugget`)), need(1, "crucible"), need(1, `${f}_mold`)], { mask: SHAPES[f] });
  const hammers = need(1, GROUPS.hammers);
  for (const m of Smith.HARD) for (const s of Smith.SHAPES) add("forge", `${m}_${s === "blade" ? "blade_head" : s}`, s === "arrowheads" ? 6 : 1, [need(Smith.pieces(s), Smith.ingot(m)), hammers], { mask: SHAPES[s] });
  for (const m of Smith.SOFT) add("forge", `${m}_plate`, 1, [need(1, Smith.ingot(m)), hammers], { mask: SHAPES.plate });
  add("bloomery", "iron_bloom", 1, [need(1, "minecraft:raw_iron"), need(1, "minecraft:charcoal")]);
  add("forge", "minecraft:iron_ingot", 1, [need(1, "iron_bloom"), hammers], { mask: SHAPES.ingot });
  add("bloomery", "blister_steel", 1, [need(1, "minecraft:iron_ingot"), need(2, "minecraft:charcoal")]);
  add("forge", "steel_ingot", 1, [need(1, "blister_steel"), hammers], { mask: SHAPES.ingot });
  const bath = { brine: "salt", lime: "minecraft:bone_meal", tannin: "#minecraft:logs", milk: "milk_jug" };
  for (const [f, wants, , out] of BREWS) if (out) add("barrel", out, 1, [...(f && f !== "milk" ? [need(1, "water_jug")] : []), ...(bath[f] ? [need(1, bath[f])] : []), need(1, like(wants))]);
  for (const [out, n, ...from] of [["cider_jug", 1, "apple_juice_jug"], ["berry_wine_jug", 1, "berry_juice_jug"], ["mead_jug", 4, "water_jug", "honey_jug"], ["ale_jug", 4, "water_jug", "flour"]]) add("ferment", out, n, from.map((i) => need(1, i)));
  add("press", "apple_juice_jug", 1, [need(4, "minecraft:apple"), need(1, "jug")]);
  add("press", "berry_juice_jug", 1, [need(4, ["blueberries", "cranberries", "strawberries", "raspberries", "blackberries", "gooseberries", "minecraft:sweet_berries"]), need(1, "jug")]);
  add("press", "honey_jug", 1, [need(2, "minecraft:honeycomb"), need(1, "jug")]);
  add("press", "beeswax", 1, [need(2, "minecraft:honeycomb")]);
  add("press", "raw_cheese", 1, [need(1, "curd_bundle")]);
  add("still", "spirits_jug", 1, [need(1, ["cider_jug", "berry_wine_jug", "mead_jug", "ale_jug"]), need(1, "jug")]);
  add("quern", "flour", 1, [need(1, ["minecraft:wheat", ...GROUPS.pot_grains])]);
  add("age", "cheese", 4, [need(1, "raw_cheese")]);
  add("age_dark", "blue_cheese", 4, [need(1, "raw_cheese")]);
  add("fill", "water_jug", 1, [need(1, "jug")]);
  add("milk", "milk_jug", 1, [need(1, "jug")]);
  add("pot", "meal", 4, [need(4, [...new Set(["fruit", "vegetable", "grain", "protein", "dairy"].flatMap((g) => GROUPS[`diet/${g}`]))]), need(1, "cooking_pot"), need(1, "clay_bowl")]);
  for (const id of ["minecraft:raw_copper", "minecraft:raw_gold", F("raw_tin"), F("raw_zinc"), F("raw_silver"), "flintfall:bismuth_ore", "minecraft:cobblestone", "minecraft:gravel", "minecraft:bone"]) {
    const c = crush(id);
    if (c) add("crush", c[0], c[1], [need(1, id)]);
  }
  add("dry", "jerky", 1, [need(1, ["minecraft:beef", "minecraft:porkchop", "minecraft:mutton", "minecraft:chicken"])]);
  add("dry", "dried_fruit", 1, [need(1, GROUPS["diet/fruit"].filter((i) => !/jug|dried/.test(i)))]);
}

// ---------------------------------------------------------------- the pages

const any = (ids) => (ids.length > 4 ? `${ids.slice(0, 3).map(name).join(", ")} or something like it` : ids.map(name).join(" or "));
function text(w) {
  const [title, how] = KIND[w.kind] ?? [w.kind, ""], lines = [`§l${title}§r${w.n > 1 ? `, makes ${w.n}` : ""}`];
  if (w.grid) {
    lines.push(...w.grid.map((r) => `  ${[...r].map((c) => (c === " " ? "·" : c)).join("  ")}`));
    w.needs.forEach(([n, ids], i) => lines.push(`${w.key[i]} = ${any(ids)}${n > 1 ? ` (${n})` : ""}`));
  } else w.needs.forEach(([n, ids]) => lines.push(`- ${n} ${any(ids)}`));
  if (w.mask) {
    const m = BigInt(`0x${w.mask}`);
    for (let z = 0; z < 8; z++) lines.push([...Array(8)].map((_, x) => ((m >> BigInt(z * 8 + x)) & 1n ? "§6█§r" : "§8█§r")).join(""));
  }
  if (how && w.kind !== "craft") lines.push(`§7${how}§r`);
  return lines.join("\n");
}
export function page(id) {
  const ways = making(id), out = [];
  if (FOUND[id]) out.push(`§lWhere to find it§r\n${FOUND[id]}`);
  out.push(...ways.slice(0, 6).map(text));
  if (!out.length) out.push("There is no known way to make this.");
  const uses = [...new Set(using(id).map((w) => name(w.out)))];
  if (uses.length) out.push(`§lUsed for§r\n${uses.slice(0, 14).join(", ")}${uses.length > 14 ? " and more" : ""}`);
  return out.join("\n\n");
}
const FOODS = new Set(Object.entries(GROUPS).filter(([k]) => /^diet/.test(k)).flatMap(([, v]) => v));
const GEAR = /axe$|shovel$|hoe$|blade$|spear$|knife$|hammer$|chisel$|saw$|scythe$|shears$|pick$|sling|bow$|helmet|chestplate|leggings|boots|cloak|glider|pan$|jug$|can$|bandage|poultice|chrono|backpack|firestarter|fire_drill|map$|arrow/;
const PART = /head$|heads$|plate$|ingot$|nugget$|mold$|raw_|bloom|blister|thread|fiber|fibers|linen$|hide$|fat$|gear$|ash$|salt$|flour$|seeds$|clay|lime|dust|wax|heart|seed$|resin|glue|stick/;
const sort = (id) => (FOODS.has(id) ? "Food" : PART.test(id) && !/chestplate/.test(id) ? "Parts" : GEAR.test(id) ? "Gear" : "Blocks");
const TABS = [["Gear", "flintfall:bismuth_bronze_axe"], ["Food", "flintfall:meal"], ["Blocks", "flintfall:firepit"], ["Parts", "flintfall:rusty_gear"]];
const icon = (id) => PICTURE[id];

export async function open(p) {
  const f = new ActionFormData().title("Handbook").body("Everything that came with Flintfall, and how to make it. Begin with loose stones and flint: sneak and use them on the ground to chip your first tools.").button("Search", "textures/ui/magnifyingGlass");
  for (const [t, i] of TABS) f.button(t, icon(i));
  const { selection: n } = await f.show(p);
  if (n === 0) return search(p);
  if (n > 0) return list(p, TABS[n - 1][0], PAGES.filter((i) => sort(i) === TABS[n - 1][0]));
}
async function search(p) {
  const r = await new ModalFormData().title("Handbook").textField("What are you looking for?", "bronze").show(p), s = String(r.formValues?.[0] ?? "").trim().toLowerCase();
  if (!r.canceled) return s ? list(p, `"${s}"`, PAGES.filter((i) => name(i).toLowerCase().includes(s))) : open(p);
}
async function list(p, title, ids) {
  const all = ids.map((i) => [name(i), i]).sort((a, b) => a[0].localeCompare(b[0])), f = new ActionFormData().title(title).body(all.length ? "" : "Nothing found.").button("Back");
  for (const [n, i] of all) f.button(n, icon(i));
  const { selection: n } = await f.show(p);
  if (n === 0) return open(p);
  if (n > 0) return show(p, all[n - 1][1], () => list(p, title, ids));
}
export async function show(p, id, back) {
  // From a page straight to what is needed for it.
  const parts = [...new Set(making(id).flatMap((w) => w.needs.map((i) => i[1][0])))].filter((i) => PAGES.includes(i)).slice(0, 8), f = new ActionFormData().title(name(id)).body(page(id)).button("Back");
  for (const i of parts) f.button(name(i), icon(i));
  const { selection: n } = await f.show(p);
  if (n === 0) return back();
  if (n > 0) return show(p, parts[n - 1], () => show(p, id, back));
}

/** What nobody can get hold of. For testing. */
export function missing() {
  const known = new Set(ItemTypes.getAll().map((t) => t.id)), base = (i) => i.startsWith("minecraft:") || i.startsWith("#") || i in FOUND;
  const have = new Set(PAGES.filter(base));
  ready();
  for (let more = true; more; ) {
    more = false;
    for (const [out, ways] of made) if (!have.has(out) && ways.some((w) => w.needs.every(([, ids]) => ids.some((i) => base(i) || have.has(i))))) more = !!have.add(out);
  }
  return { none: PAGES.filter((i) => !have.has(i)), unknown: [...new Set([...PAGES, ...[...made.values()].flat().flatMap((w) => [w.out, ...w.needs.flatMap((n) => n[1])])])].filter((i) => !i.startsWith("#") && !known.has(i)) };
}
