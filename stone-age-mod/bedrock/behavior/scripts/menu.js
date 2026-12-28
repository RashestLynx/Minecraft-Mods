import { CommandPermissionLevel, CustomCommandParamType, CustomCommandStatus, PlayerPermissionLevel, Player, system } from "@minecraft/server";
import { ActionFormData, ModalFormData } from "@minecraft/server-ui";
import { config, reach, sight, FARTHEST, FARTHEST_VIEW } from "./config.js";
import { clamp, SEASONS, STAGES, stageStart } from "./clock.js";
import * as Engine from "./engine.js";
import * as Avalanche from "./avalanche.js";
import { LEVELS } from "./survive.js";
import { progress } from "./stoneage.js";

/** Settings and controls, all inside the game: type /seasons. Works without cheats for whoever runs the world. */
const YEARS = [12, 28, 60, 120, 180, 270, 365, 540, 864, 2016, 4032, 8760, 26280];
/** Chunks. Minecraft itself offers 4 to 12 for how much of the world is awake. */
const REACHES = [2, 4, 6, 8, 10, 12];
const VIEW_STEP = 4;
const SPEEDS = [0, 1, 2, 5, 10, 50, 100, 500];
const PLAY = ["Stone Age: everything is on", "Normal: you choose what is on"], MODES = ["stone", "normal"];
const LOCKED = "Everything is on in the Stone Age. Use /playstyle normal to choose";
const COMPASS = ["east", "south", "west", "north"];
const SWITCHES = [
  ["leavesFall", "Falling leaves"],
  ["treesFall", "Whole trees fall when you cut the bottom (sneak to take one log)"],
  ["roofsCollapse", "Roofs break"],
  ["avalanches", "Avalanches"],
  ["blizzards", "Blizzards"],
  ["floods", "Spring floods"],
  ["glaciers", "Glaciers in the high mountains"],
  ["dunes", "Dunes in the desert (they can bury a house, but break nothing)"],
  ["wildfires", "Wildfires"],
  ["severeStorms", "Severe storms"],
  ["tornadoes", "Tornadoes (tear up the land, never buildings)"],
  ["stoneAge", "Ages: trees need an axe, iron needs a bronze pickaxe, fires are lit by hand"],
  ["noWinterFarming", "No farming in winter: fields freeze, and snow kills crops"],
  ["foodSpoils", "Food spoils"],
  ["breedingSeasons", "Breeding seasons (each farm animal has its own months)"],
  ["foggyMornings", "Foggy mornings"],
  ["footprints", "Footprints in the snow"],
  ["hotAir", "Hot air over lava and fire lifts an elytra"],
  ["smoke", "Campfires fill rooms without a chimney with smoke (it only blocks the view)"],
  ["predators", "Dangerous animals: dire wolves, sabertooths and cave bears"],
  ["darkNights", "Dangerous nights: more of them after dark, and night stalkers"],
  ["nukesBreakLand", "Nukes break land (off: they still hurt and leave radiation)"],
];

function real(minutes) {
  if (minutes < 60) return `${Math.round(minutes)} min`;
  if (minutes < 48 * 60) {
    const m = Math.round(minutes);
    return `${Math.floor(m / 60)} h${m % 60 ? ` ${m % 60} min` : ""}`;
  }
  const days = minutes / 1440;
  return days < 10 && Math.abs(days - Math.round(days)) > 0.05 ? `${days.toFixed(1)} days` : `${Math.round(days)} days`;
}

const inCharge = (p) => p.playerPermissionLevel === PlayerPermissionLevel.Operator || p.commandPermissionLevel >= CommandPermissionLevel.GameDirectors;

export async function open(player) {
  if (!inCharge(player)) return player.sendMessage(Engine.status(player));
  const form = new ActionFormData().title("Stone Age Mod").body(Engine.status(player))
    .button("Settings").button("Change the season").button("Change the weather").button("Change the speed").button("Set off an avalanche here").button("The way back to today").button("Close");
  const { canceled, selection } = await form.show(player);
  if (!canceled) await [settings, season, weather, speed, avalanche, ages][selection]?.(player);
}

/** Which choice is the closest to what is set now. */
const closest = (choices, to) => choices.reduce((best, c, i) => (Math.abs(c - to) < Math.abs(choices[best] - to) ? i : best), 0);

const reachNote = () => `Seasons now reach ${config.radius} chunks (${config.radius * 16} blocks) around each player.` + (config.radius > 4 ? ` Set Simulation Distance to ${config.radius} or more in the world's own settings too, or the far land stays asleep.` : "");

const viewNote = () => (config.view > config.radius ? `The land now looks like the season up to ${config.view} chunks (${config.view * 16} blocks) away. Give it a few minutes.` : "Only the land close to you now changes with the seasons.");

/** Every step from the Stone Age to today, done or still to do. */
async function ages(player) {
  await new ActionFormData().title("The way back to today").body(progress(player)).button("Close").show(player);
}

async function settings(player) {
  const at = closest(YEARS, config.daysPerYear), far = closest(REACHES, config.radius), see = Math.round(config.view / VIEW_STEP) * VIEW_STEP;
  const form = new ModalFormData().title("Stone Age Mod")
    .dropdown("How to play this world. The Stone Age is the full challenge. Normal starts out like Minecraft always was", PLAY, { defaultValueIndex: MODES.indexOf(config.mode) })
    .dropdown("How long a season lasts, in real time", YEARS.map((d) => `${real((d / 4) * 20)} (${Math.round(d / 4)} Minecraft days)`), { defaultValueIndex: at })
    .slider("Chunks away the land looks like the season (40 is normal, 0 is only close to you)", 0, FARTHEST_VIEW, { valueStep: VIEW_STEP, defaultValue: see })
    .dropdown("How far snowfall, wind and melting reach around you. Never past the world's Simulation Distance", REACHES.map((r) => `${r} chunks (${r * 16} blocks)${r === 4 ? ", normal" : r === 2 ? ", for slow devices" : r === FARTHEST ? ", for fast devices" : ""}`), { defaultValueIndex: far });
  form.toggle("Time passes while you are away", { defaultValue: config.timePassesWhileAway });
  const free = config.mode === "normal";
  if (free) {
    form.dropdown("Harsh winter: the cold drains you, fires need logs, animals are scarce and berry bushes are bare", LEVELS, { defaultValueIndex: config.winterSurvival });
    for (const [key, label] of SWITCHES) form.toggle(label, { defaultValue: config[key] });
  }
  form.submitButton("Save");
  const { canceled, formValues } = await form.show(player);
  if (canceled) return;
  const [play, length, view, distance, timePassesWhileAway, winterSurvival, ...on] = formValues, mode = MODES[play], changes = { timePassesWhileAway };
  if (free) {
    changes.winterSurvival = winterSurvival;
    SWITCHES.forEach(([key], i) => (changes[key] = on[i]));
  }
  if (length !== at) changes.daysPerYear = YEARS[length];
  if (view !== see) changes.view = view;
  if (distance !== far) changes.radius = REACHES[distance];
  Engine.configure(changes);
  const other = mode !== config.mode;
  if (other) Engine.configure({ mode });
  player.sendMessage("Settings saved." + (view !== see ? " " + viewNote() : "") + (distance !== far ? " " + reachNote() : ""));
  // Now there is something to choose.
  if (other && mode === "normal") await settings(player);
}

async function season(player) {
  const { canceled, formValues } = await new ModalFormData().title("Change the season").dropdown("Jump ahead to", STAGES).slider("How far into it (percent)", 0, 95, { valueStep: 5, defaultValue: 50 }).submitButton("Go").show(player);
  if (canceled) return;
  Engine.setYear(stageStart(formValues[0], formValues[1] / 100));
}

const SKIES = [["Clear", false, false], ["Rain, or snow in winter", true, false], ["Snow shower (March and November)", "snow"], ["Blizzard (only in winter)", true, true], ["Fog", "fog"], ["Severe thunderstorm (4 in 10 bring a tornado)", "severe"], ["Severe thunderstorm with a tornado", "tornado"]];
function fog() {
  Engine.setFog();
  return "Fog gathers in the low land";
}
function snow() {
  return Engine.setSnow() ? "Snow starts to fall" : "It is too warm for snow";
}
function severe(sky, category) {
  if (!Engine.setSevere(sky === "tornado", category >= 1 ? Math.min(5, Math.floor(category)) : undefined)) return "It is too cold for a thunderstorm in winter";
  return sky === "tornado" ? "A severe thunderstorm rolls in, and a tornado will form far away in a few seconds" : "A severe thunderstorm rolls in. Four in ten bring a tornado";
}

async function weather(player) {
  const { canceled, formValues } = await new ModalFormData().title("Change the weather").dropdown("Weather", SKIES.map((s) => s[0])).dropdown("Wind blowing toward the", ["(leave it)", ...COMPASS]).submitButton("Go").show(player);
  if (canceled) return;
  if (formValues[1] > 0) Engine.setWind((formValues[1] - 1) * 90);
  const [, wet, blizzard] = SKIES[formValues[0]];
  if (wet === "fog") player.sendMessage(fog());
  else if (wet === "snow") player.sendMessage(snow());
  else if (typeof wet === "string") player.sendMessage(severe(wet));
  else Engine.setStorm(wet, blizzard);
}

async function speed(player) {
  const { canceled, formValues } = await new ModalFormData().title("Change the speed").dropdown("How fast the seasons go", SPEEDS.map((s) => (s === 0 ? "Paused" : s === 1 ? "Normal" : `${s} times faster`)), { defaultValueIndex: Math.max(0, SPEEDS.indexOf(Engine.getSpeed())) }).submitButton("Go").show(player);
  if (!canceled) Engine.setSpeed(SPEEDS[formValues[0]]);
}

function avalanche(player) {
  const { x, z } = player.location;
  player.sendMessage(Avalanche.trigger(Math.floor(x), Math.floor(z)) ? "The slope lets go!" : `Nothing moves. It needs a treeless slope with at least ${Avalanche.LOADED} layers of snow.`);
}

/** As it is typed in a command. */
const word = (s) => s.toLowerCase().replace(/\W/g, "_");

export function registerCommands(registry) {
  const { Any, GameDirectors } = CommandPermissionLevel, { Enum, Float } = CustomCommandParamType;
  registry.registerEnum("ls:season", [...SEASONS, ...STAGES].map(word));
  registry.registerEnum("ls:sky", ["clear", "storm", "blizzard", "severe", "tornado", "fog", "snow"]);
  registry.registerEnum("ls:direction", COMPASS);
  registry.registerEnum("ls:play", ["stoneage", "normal"]);
  registry.registerEnum("ls:toughness", LEVELS.map((l) => l.toLowerCase()));
  const add = (name, description, permissionLevel, mandatoryParameters, optionalParameters, run) =>
    registry.registerCommand({ name: "ls:" + name, description, permissionLevel, cheatsRequired: false, mandatoryParameters, optionalParameters }, (origin, ...args) => {
      const who = origin.sourceEntity ?? origin.initiator;
      system.run(() => {
        const said = run(who instanceof Player ? who : undefined, ...args);
        if (typeof said !== "string") return;
        if (who instanceof Player) who.sendMessage(said);
        else console.log(said);
      });
      return { status: CustomCommandStatus.Success };
    });
  add("seasons", "The date and weather. For operators, all settings too.", Any, [], [], (p) => {
    if (!p) return Engine.today();
    open(p).catch((e) => console.warn(`Stone Age Mod: ${e}`));
  });
  add("setseason", "Jump ahead to a season or a part of one", GameDirectors, [{ name: "ls:season", type: Enum }], [{ name: "percent", type: Float }], (p, name, percent = 0) => {
    const share = clamp(percent, 0, 99.9) / 100, i = SEASONS.findIndex((s) => word(s) === name);
    Engine.setYear(i >= 0 ? i + share : stageStart(STAGES.findIndex((s) => word(s) === name), share));
  });
  add("skipdays", "Move ahead this many Minecraft days", GameDirectors, [{ name: "days", type: Float }], [], (p, days) => {
    Engine.skip(Math.max(0, days));
  });
  add("yearlength", "How many Minecraft days a year lasts", GameDirectors, [{ name: "days", type: Float }], [], (p, days) => {
    Engine.configure({ daysPerYear: clamp(days, 1, 1e6) });
    return `A season now lasts ${real((config.daysPerYear / 4) * 20)} of real time`;
  });
  add("harshwinter", "How hard winter is on people", GameDirectors, [{ name: "ls:toughness", type: Enum }], [], (p, level) => {
    if (config.mode === "stone") return LOCKED;
    Engine.configure({ winterSurvival: LEVELS.findIndex((l) => l.toLowerCase() === level) });
    return `Harsh winter: ${level}`;
  });
  add("playstyle", "The Stone Age with everything on, or Normal where you choose", GameDirectors, [{ name: "ls:play", type: Enum }], [], (p, how) => {
    Engine.configure({ mode: how === "normal" ? "normal" : "stone" });
    return how === "normal" ? "This world is now played as Normal. Choose what is on in /seasons, Settings" : "This world is now played as the Stone Age. Everything is on";
  });
  add("seasondistance", "How many chunks around each player have seasons", GameDirectors, [{ name: "chunks", type: Float }], [], (p, chunks) => {
    Engine.configure({ radius: reach(chunks) });
    return reachNote();
  });
  add("seasonview", "How many chunks away the land still looks like the season", GameDirectors, [{ name: "chunks", type: Float }], [], (p, chunks) => {
    Engine.configure({ view: sight(chunks) });
    return viewNote();
  });
  add("seasonspeed", "Speed everything up. 0 pauses the seasons", GameDirectors, [{ name: "times", type: Float }], [], (p, times) => {
    Engine.setSpeed(clamp(times, 0, 10000));
    return times <= 0 ? "Seasons paused" : `Seasons now run at x${times}`;
  });
  add("seasonweather", "Change the weather", GameDirectors, [{ name: "ls:sky", type: Enum }], [{ name: "category", type: Float }], (p, sky, category) => {
    if (sky === "severe" || sky === "tornado") return severe(sky, category);
    if (sky === "fog") return fog();
    if (sky === "snow") return snow();
    Engine.setStorm(sky !== "clear", sky === "blizzard");
    return sky === "clear" ? "Skies clear" : sky === "storm" ? "A storm rolls in" : "A blizzard hits (it only bites where it is cold enough to snow)";
  });
  add("seasonwind", "Where the wind blows", GameDirectors, [{ name: "ls:direction", type: Enum }], [], (p, way) => {
    Engine.setWind(COMPASS.indexOf(way) * 90);
    return `The wind now blows toward the ${way}`;
  });
  add("avalanche", "Set off the slope you stand on", GameDirectors, [], [], (p) => (p ? avalanche(p) : "Only for players"));
  add("drylightning", "Lightning ahead of you", GameDirectors, [], [], (p) => {
    if (!p) return "Only for players";
    const at = p.location, to = p.getViewDirection(), len = Math.hypot(to.x, to.z) || 1;
    Engine.strike(Math.floor(at.x + (to.x / len) * 20), Math.floor(at.z + (to.z / len) * 20));
    return "Lightning strikes";
  });
}
