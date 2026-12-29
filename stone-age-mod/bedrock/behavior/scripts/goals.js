import { EquipmentSlot, GameMode, system, world } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { now } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import * as Survive from "./survive.js";
import * as Tornado from "./tornado.js";
import { players } from "./engine.js";
import { underRoof } from "./warmth.js";
import { aurora, auroraAt } from "./weather.js";
import { lift } from "./hotair.js";

/** Things to do in a year. Add-ons cannot have achievements of their own, so these are kept with each player. */
const DAY = 24000, LOOK = 20;
/** Days of winter to live through, for the ordinary one and for the hard one. */
const WINTER = 3, HARD = 10;
export const GOALS = {
  first_snow: ["First Snow", "Stand out in the falling snow"],
  harvest: ["Harvest Time", "Bring in more than you sowed, in fall"],
  lightning_rod: ["Struck Down", "Watch a lightning rod catch a bolt within 64 blocks"],
  hot_air: ["Hot Air", "Ride the air above a fire on an elytra"],
  sandstorm: ["Sand in Your Boots", "Stand in a sandstorm"],
  category_five: ["Category 5", "See the strongest kind of tornado and live"],
  ice_fishing: ["Ice Fishing", "Catch a fish through a hole in the ice"],
  northern_lights: ["Northern Lights", "See the winter sky light up"],
  avalanche: ["Outrun an Avalanche", "Have one pass right by without it getting you"],
  winter: ["Wintered", "Spend three days in the cold of a normal or hard winter without dying"],
  hard_winter: ["Dead of Winter", "Spend ten days in the cold of a hard winter without dying"],
};
const KEPT = "ls:goals", reached = new Map();

export function done(p) {
  if (!reached.has(p.id)) reached.set(p.id, new Set(JSON.parse(p.getDynamicProperty(KEPT) ?? "[]")));
  return reached.get(p.id);
}

export function reach(p, name) {
  const had = done(p);
  if (had.has(name)) return;
  had.add(name);
  p.setDynamicProperty(KEPT, JSON.stringify([...had]));
  p.playSound("random.levelup", { volume: 0.7, pitch: 1.2 });
  world.sendMessage(`${p.name} has reached the goal §a[${GOALS[name][0]}]§r`);
}

export function list(p) {
  const had = done(p);
  return `${had.size} of ${Object.keys(GOALS).length} reached\n\n` + Object.entries(GOALS).map(([k, [name, text]]) => `${had.has(k) ? "§2[x]" : "§8[ ]"} ${name}§r\n${text}`).join("\n\n");
}
export const open = (p) => new ActionFormData().title("Goals of the Year").body(list(p)).button("Close").show(p);

// ---------------------------------------------------------------- watching

/** Who an avalanche came close to, and when. Negative: it got them. */
const chased = new Map(), AWAY = 200;

/** An avalanche passes within twelve blocks of somebody, or takes them along. */
export function avalanche(p, hit) {
  if (!mortal(p)) return;
  const t = system.currentTick, was = chased.get(p.id) ?? 0;
  if (hit) chased.set(p.id, -t);
  // Once caught, it takes a new one.
  else if (was >= 0 || t + was > AWAY) chased.set(p.id, t);
}

const mortal = (p) => p.getGameMode() !== GameMode.Creative && p.getGameMode() !== GameMode.Spectator;
const alive = (p) => (p.getComponent("minecraft:health")?.currentValue ?? 1) > 0;

export function tick() {
  if (system.currentTick % LOOK) return;
  for (const p of players()) look(p);
}

export function look(p) {
  const t = system.currentTick, was = chased.get(p.id);
  if (was !== undefined && t - Math.abs(was) > AWAY) {
    chased.delete(p.id);
    if (was > 0 && alive(p)) reach(p, "avalanche");
  }
  if (p.getGameMode() === GameMode.Spectator || !alive(p)) return;
  const head = p.getHeadLocation(), x = Math.floor(head.x), y = Math.floor(head.y), z = Math.floor(head.z), climate = W.climate(x, y, z), clock = now.clock, open = !underRoof(p);
  if (open) {
    if (now.storm && climate & 3 && (climate & 2 || clock.freezing(y) || clock.flurry)) reach(p, "first_snow");
    if (clock.sandstorm && climate & W.SANDY) reach(p, "sandstorm");
    const time = world.getAbsoluteTime();
    if (config.seasonGifts && !now.storm && climate & 3 && auroraAt(time) > 0.5 && aurora(clock, time)) reach(p, "northern_lights");
    if (Tornado.seen(head, 5)) reach(p, "category_five");
  }
  if (config.hotAir && p.isGliding && p.getComponent("minecraft:equippable")?.getEquipment(EquipmentSlot.Chest)?.typeId === "minecraft:elytra" && lift(p.location) > 0) reach(p, "hot_air");
  if (!mortal(p) || Survive.harsh() < 2 || !Survive.coldAt(x, y, z)) return;
  if (count(p, "ls:wintered") >= WINTER * DAY) reach(p, "winter");
  if (Survive.harsh() === 3 && count(p, "ls:hardened") >= HARD * DAY) reach(p, "hard_winter");
}

function count(p, what) {
  const n = Math.min(HARD * DAY, (p.getDynamicProperty(what) ?? 0) + LOOK);
  p.setDynamicProperty(what, n);
  return n;
}

/** The days are lost with a life. */
export function died(p) {
  p.setDynamicProperty("ls:wintered", undefined);
  p.setDynamicProperty("ls:hardened", undefined);
  chased.delete(p.id);
}

export const left = (id) => {
  reached.delete(id);
  chased.delete(id);
};
