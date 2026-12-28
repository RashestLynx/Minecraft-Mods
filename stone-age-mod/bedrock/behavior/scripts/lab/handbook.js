import { open } from "../metals/handbook.js";
import { HOW, CHAPTERS } from "./table.js";

export const read = (player) => open(player, ["Chemistry Handbook", HOW, CHAPTERS]);
