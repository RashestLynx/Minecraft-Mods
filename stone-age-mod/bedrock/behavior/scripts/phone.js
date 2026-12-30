import { thawed } from "./flint/wilds.js";
import { EquipmentSlot, system, world } from "@minecraft/server";
import { now, clamp } from "./clock.js";
import * as W from "./world.js";
import * as Heater from "./heater.js";
import { flames, underRoof } from "./warmth.js";
import { sweat } from "./heat.js";

/**
 * The phone: while somebody holds it, it shows on their screen, with the season, how warm it is and where the wind blows
 * in its top left corner. Our ui/hud_screen.json draws it for every text that ends with these little signs from our own
 * page of the font: which month it is, and that it is the phone.
 */
export const PHONE = "ls:phone";
const MONTH = 0xe920, MARK = "\uE92F", ARROWS = 0xe910, FULL = ["\uE918", "\uE91A", "\uE91B", "\uE91C"], EMPTY = "\uE919";
const COLORS = ["§a", "§e", "§6", "§b"], C = "ls:celsius", HINT = "§r§7Use it to switch between °F and °C", EVERY = 5;
const people = new Map();

/** Every eighth of a year, starting on the first day of spring, down in the valley, in °C. */
const YEAR = [2, 11, 18, 24, 17, 8, -2, -10, -1];

/** Only for reading: what freezes and what melts is up to the clock, and this always agrees with it. */
export function outside(clock, y, snowy, time, rain) {
  const at = clock.local(y) * 2, i = Math.min(7, Math.floor(at));
  const t = YEAR[i] + (YEAR[i + 1] - YEAR[i]) * (at - i) + 4 * Math.cos(((time - 8000) / 24000) * 2 * Math.PI) - 3 * rain + clock.chill + (clock.heatWave ? 8 : 0);
  if (clock.freezing(y)) return Math.min(-1, thawed() ? t + 7 : t) - (clock.blizzard ? 8 * rain : 0);
  if (snowy) return Math.min(-2, t - 14);
  return clock.rime > 0.2 ? Math.min(0, t) : Math.max(1, t);
}

/** Where there are no seasons: deserts burn by day and are cold at night, jungles hardly change. */
export const seasonless = (clock, dry, time) => {
  const day = Math.cos(((time - 8000) / 24000) * 2 * Math.PI);
  return (dry ? 28 + 12 * day : 27 + 3 * day) + 0.5 * clock.chill + (clock.heatWave ? 5 : 0);
};

export function holds(p) {
  const worn = p.getComponent("minecraft:equippable");
  return worn?.getEquipment(EquipmentSlot.Mainhand)?.typeId === PHONE || worn?.getEquipment(EquipmentSlot.Offhand)?.typeId === PHONE;
}
/** The flames of the warmth bar are on the phone meanwhile. */
export const inHand = (p) => people.has(p.id) || system.currentTick - (lines.get(p.id) ?? -99) < 10;
/** Other things that are read all the time carry the warmth bar with them too. */
const lines = new Map();
export function line(p, says) {
  lines.set(p.id, system.currentTick);
  const [, end = "", start = ""] = (flames(p) || sweat(p)).match(/§f(.*)\n(.*)/) ?? [], warm = start + end;
  p.onScreenDisplay.setActionBar(says + (warm ? "   " + warm : ""));
}

const measure = (p) => warmthAt(p.location, underRoof(p));
/** How warm it is at a spot, in °C; the thermometer on the wall asks this too. */
export function warmthAt(at, roof) {
  const { x, y, z } = at, a = Math.floor(x), b = Math.floor(y), c = Math.floor(z);
  const climate = W.climate(a, b, c), time = world.getTimeOfDay();
  let t = climate & 3 ? outside(now.clock, y, (climate & 3) === 2, time, now.clock.rain) : seasonless(now.clock, (climate & W.SANDY) > 0, time);
  // Walls keep out some of the cold and some of the heat.
  if (roof) t += (12 - t) * 0.25;
  if (Heater.warms(at, () => roof)) t += 20;
  else if (W.hearth(a - 3, b - 1, c - 3, a + 3, b + 2, c + 3)) t += 14;
  return roof ? Math.min(t, 28) : t;
}

/** Which way the wind blows as they see it: 0 is straight ahead, and then clockwise in eighths of a turn. */
function windFor(p) {
  const to = (Math.atan2(-now.clock.windX, now.clock.windZ) * 180) / Math.PI;
  return (((Math.round((to - p.getRotation().y) / 45) % 8) + 8) % 8);
}

/** How long until the ground freezes, or thaws, in the valley. Nothing in between. */
export function coming(clock) {
  const y = clock.year, left = clock.dormant(66) ? (4.12 - y) % 4 : 2.88 - y;
  if (!clock.dormant(66) && (y < 2.5 || left < 0)) return "";
  return `§b${clock.dormant(66) ? "Thaw" : "Winter"} in ${Math.max(1, Math.round((left / 4) * 365))} d`;
}

/** What it is for, on the item itself, from the moment somebody holds it. */
function hint(p) {
  const worn = p.getComponent("minecraft:equippable");
  for (const slot of [EquipmentSlot.Mainhand, EquipmentSlot.Offhand]) {
    const s = worn?.getEquipment(slot);
    if (s?.typeId !== PHONE || s.getLore().includes(HINT)) continue;
    s.setLore([HINT]);
    worn.setEquipment(slot, s);
  }
}

export function text(p, me) {
  const clock = now.clock, [month, day] = clock.calendar(), season = Math.floor(month / 3);
  let days = day + 1;
  for (let m = season * 3; m < month; m++) days += clock.daysIn(m);
  let line;
  if (p.dimension.id !== "minecraft:overworld") line = "§7no seasons";
  else if (!(W.climate(Math.floor(p.location.x), Math.floor(p.location.y), Math.floor(p.location.z)) & 3)) line = "§7always warm";
  else {
    const t = measure(p);
    me.t = me.t === undefined || Math.abs(t - me.t) > 40 ? t : me.t + (t - me.t) * 0.15;
    const c = Math.round(me.t);
    line = `${c < 0 ? "§b" : "§f"}${p.getDynamicProperty(C) ? c + "°C" : Math.round(me.t * 1.8 + 32) + "°F"}`;
  }
  const done = clamp(Math.ceil(days / 10.3), 1, 9);
  // The game does not tint these signs, so each season has one of its own color.
  const bar = FULL[season].repeat(done) + EMPTY.repeat(9 - done);
  const minutes = Math.floor((((world.getTimeOfDay() + 6000) % 24000) * 60) / 1000), time = `${Math.floor(minutes / 60)}:${String(minutes % 60).padStart(2, "0")}`;
  return `${COLORS[season]}${["Spring", "Summer", "Fall", "Winter"][season]} §7day ${days}\n${line} §f${String.fromCharCode(ARROWS + windFor(p))}\n${bar}\n${coming(clock)}\n§f${time}  §7${clock.date()}${flames(p) || sweat(p)}§r${String.fromCharCode(MONTH + month)}${MARK}`;
}

export function tick() {
  if (system.currentTick % EVERY) return;
  const here = world.getAllPlayers();
  for (const p of here) {
    if (!p.isValid) continue;
    let me = people.get(p.id);
    if (!holds(p)) {
      if (me) p.onScreenDisplay.setActionBar(" ");
      people.delete(p.id);
      continue;
    }
    if (!me) people.set(p.id, (me = { at: -99 }));
    hint(p);
    const says = text(p, me);
    // The game fades it out after a while, so say it again before that.
    if (says === me.says && system.currentTick - me.at < 20) continue;
    me.says = says;
    me.at = system.currentTick;
    p.onScreenDisplay.setActionBar(says);
  }
  for (const id of people.keys()) if (!here.some((p) => p.id === id)) people.delete(id);
}

/** Using it switches between °F and °C. */
export function used(player, item) {
  if (item?.typeId !== PHONE) return;
  player.setDynamicProperty(C, player.getDynamicProperty(C) ? undefined : true);
  player.dimension.playSound("random.click", player.location, { volume: 0.3, pitch: 1.8 });
}
