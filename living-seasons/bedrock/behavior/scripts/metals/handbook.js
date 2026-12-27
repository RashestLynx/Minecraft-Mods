import { ActionFormData } from "@minecraft/server-ui";
import { HOW, SIDE, ORE_PAGES, MIX_PAGES, PART_PAGES, SPEAR_PAGES } from "./table.js";

const mix = ([name, picture, needs, n]) => [name, picture, `Put into an Arc Furnace, with fuel:\n\n- ${needs.split(", ").join("\n- ")}\n\nMakes ${n}.\n`];
const part = ([name, picture, shape, n]) => [name, picture, `At the Gunsmith Table:\n\n${shape}\n\nMakes ${n}.\n`];
const CHAPTERS = [["Ores", "textures/items/metals/raw_tungsten", ORE_PAGES], ["Mixed metals", "textures/items/metals/steel_ingot", MIX_PAGES.map(mix)], ["Gun parts", "textures/items/metals/receiver", PART_PAGES.map(part)], ["Spears", "textures/items/metals/steel_spear", SPEAR_PAGES]];
const show = (f, player, then) => void f.show(player).then((r) => r.selection !== undefined && then(r.selection)).catch(() => {});

export const read = (player) => open(player, ["Metal Handbook", `${HOW}\n\n${SIDE}`, CHAPTERS]);

/** A book: its title, its first page, and chapters of a name, a picture and pages, which are a name, a picture and a text. */
export function open(player, book) {
  const f = new ActionFormData().title(book[0]).body(book[1]);
  for (const [name, picture] of book[2]) f.button(name, picture);
  show(f, player, (i) => chapter(player, book, book[2][i]));
}

function chapter(player, book, all) {
  const f = new ActionFormData().title(all[0]).button("Back");
  for (const [name, picture] of all[2]) f.button(name, picture);
  show(f, player, (i) => (i ? page(player, book, all, all[2][i - 1]) : open(player, book)));
}

function page(player, book, all, [name, picture, text]) {
  show(new ActionFormData().title(name).body(text).button("Back to the list", picture), player, () => chapter(player, book, all));
}
