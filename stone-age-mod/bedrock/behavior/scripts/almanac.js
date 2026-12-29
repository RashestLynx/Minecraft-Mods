import { EquipmentSlot, system, world } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { Clock, MONTHS, now, wrap } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import * as Crops from "./crops.js";
import * as Survive from "./survive.js";
import * as Goals from "./goals.js";
import { players, forecast } from "./engine.js";
import { leftOf, underRoof, rowTaken } from "./warmth.js";
import { warmthAt, inHand } from "./phone.js";
import { freshness } from "./heat.js";

/** A book that knows the date, how long it is until winter, what the sky is up to, and what to sow and breed this month. And a thermometer. */
const ALMANAC = "ls:almanac", THERMOMETER = "ls:thermometer";
const ANIMALS = ["sheep", "cow", "pig", "chicken", "rabbit"].map((n) => "minecraft:" + n);
// ---------------------------------------------------------------- how warm it is

export const fahrenheit = (c) => Math.round(c * 1.8 + 32);

/** In °C, where somebody stands: the same as the phone and a thermometer on the wall would say. */
export const temperature = (p) => warmthAt(p.location, underRoof(p));

const FROM = [-8, 0, 10, 18, 26, 34];
/** Which of seven pictures shows it, 0 to 6: from bitter cold to scorching. */
export const gauge = (t) => FROM.filter((from) => t >= from).length;

function holdsThermometer(p) {
  const worn = p.getComponent("minecraft:equippable");
  return p.dimension.id === "minecraft:overworld" && !!worn && (worn.getEquipment(EquipmentSlot.Mainhand)?.typeId === THERMOMETER || worn.getEquipment(EquipmentSlot.Offhand)?.typeId === THERMOMETER);
}

/** Below this much warmth or freshness the thermometer starts to blink. */
const LOW = 0.3;
/** 0 = fine, 1 = little left, 2 = it hurts. exposed: out in it right now. */
export const danger = (left, exposed) => (left > LOW || !exposed ? 0 : left > 0 ? 1 : 2);

/**
 * A little thermometer above the hunger bar: while you hold one, and by itself as soon as the cold or the sun wears you down.
 * It blinks when little is left, and flashes and shakes while it hurts. This is what the action bar has to say for it, after the
 * flames or sweat if there are any: which picture, and how many rows up. Our ui/hud_screen.json draws it.
 */
export function thermometer(p, rows, risk = 0, hot = false) {
  const t = system.currentTick, flash = risk === 2 ? (t >> 2) % 2 === 0 : risk === 1 && t % 24 < 8;
  return String.fromCharCode(flash ? (hot ? 0xe938 : 0xe937) : 0xe930 + gauge(temperature(p)), 0xe90d + rows);
}

const showing = new Set();
export function tick() {
  if (system.currentTick % 10) return;
  for (const p of players()) {
    if (leftOf(p) < 1 || freshness(p) < 1 || inHand(p)) {
      showing.delete(p.id);
      continue;
    }
    const icon = holdsThermometer(p) ? thermometer(p, rowTaken(p) ? 1 : 0) : "";
    if (icon) p.onScreenDisplay.setActionBar(icon);
    else if (showing.has(p.id)) p.onScreenDisplay.setActionBar(" ");
    if (icon) showing.add(p.id);
    else showing.delete(p.id);
  }
}

// ---------------------------------------------------------------- what the book says

/** Minecraft days until the ground freezes here, or thaws. */
export function coming(clock, y) {
  const frozen = clock.freezing(y), days = config.daysPerYear / 4;
  for (let by = 0.005; by < 4; by += 0.005) {
    if (new Clock(wrap(clock.year + by)).freezing(y) === frozen) continue;
    const n = Math.max(1, Math.round(by * days));
    return `The frost ${frozen ? "ends" : "comes"} in ${n} day${n === 1 ? "" : "s"}.`;
  }
  return frozen ? "Up here it is always winter." : "It never freezes here.";
}

const nameOf = (id) => id.slice(10, 11).toUpperCase() + id.slice(11);
const names = (all) => all.join(", ") || "Nothing";

export function pages(p) {
  const clock = now.clock, { x, y, z } = p.location, at = [Math.floor(x), Math.floor(y), Math.floor(z)], t = temperature(p), month = clock.month();
  const seasons = (W.climate(...at) & 3) > 0, today = [`§l${clock.date()}§r, ${clock.stage()}`, `${Math.round(t)} °C / ${fahrenheit(t)} °F`, seasons ? coming(clock, at[1]) : "This land has no winter.", forecast(p)];
  if (!seasons) return today.join("\n\n");
  // Winter grows nothing at all, whatever the settings say about the rest of the year.
  const growing = month < 9 ? Crops.all().filter((c) => !config.cropSeasons || Crops.inSeason(c, month)).map(Crops.nameOf) : [];
  const cold = Survive.harsh() > 0 && clock.freezing(at[1]), young = cold ? [] : ANIMALS.filter((a) => !config.breedingSeasons || Survive.inSeason(a, month)).map(nameOf);
  today.push(`§lIn ${MONTHS[month]}§r\nGrowing well: ${names(growing)}\nHaving young: ${names(young)}`);
  if (config.cropSeasons) today.push("§lWhen to sow§r\n" + Crops.all().map((c) => `${Crops.nameOf(c)}: ${Crops.when(c)}`).join("\n"));
  if (config.breedingSeasons) today.push("§lWhen animals have young§r\n" + ANIMALS.map((a) => `${nameOf(a)}: ${Survive.mating(a)}`).join("\n"));
  return today.join("\n\n");
}

/** Somebody opened the book. */
export function used(p, item) {
  if (item !== ALMANAC) return;
  if (p.dimension.id !== "minecraft:overworld") return p.sendMessage("There are no seasons here, and no sky to read.");
  p.playSound("item.book.page_turn", { volume: 0.6 });
  new ActionFormData().title("Almanac").body(pages(p)).button("Goals of the year").button("Close").show(p).then(({ canceled, selection }) => {
    if (!canceled && selection === 0 && p.isValid) return Goals.open(p);
  }).catch((e) => console.warn(`Stone Age Mod: ${e}`));
}
