import { world } from "@minecraft/server";

/** Settings, saved with the world. Change them in the game with /seasons. */
export const DEFAULTS = {
  /** Minecraft days in a year. A Minecraft day is 20 real minutes, so 365 is about 5 real days. */
  daysPerYear: 365,
  /** Keep the calendar moving on the real clock while nobody is playing. */
  timePassesWhileAway: true,
  leavesFall: true,
  /** Cutting through the foot of a tree brings all of it down. */
  treesFall: true,
  roofsCollapse: true,
  avalanches: true,
  blizzards: true,
  floods: true,
  /** Ice that gathers in high valleys, advances in winter and retreats in summer. */
  glaciers: true,
  /** Sand that the wind heaps up in deserts and moves along. */
  dunes: true,
  wildfires: true,
  /** Half of all thunderstorms: strong wind and lightning all around. */
  severeStorms: true,
  /** Four in ten severe storms bring one, far away. */
  tornadoes: true,
  /** Fog that gathers before dawn in low land and over water, mostly in spring and fall. */
  foggyMornings: true,
  /** Air rises over lava and fire and lifts an elytra. */
  hotAir: true,
  /** A campfire fills a room with smoke that has no way out. */
  smoke: true,
  /** Dire wolves, sabertooths and cave bears. */
  predators: true,
  /** More of them after dark, and night stalkers. */
  darkNights: true,
  /** One giant beast every season. */
  seasonBosses: true,
  /** People who went mad in the woods make camp and raid homes at night. */
  feralPeople: true,
  /** Cuts bleed, falls break legs, and the cold leaves fever and frostbite. */
  wounds: true,
  /** Storms of rust that bring machines from another time. */
  rustStorms: true,
  /** The same crop on the same field again and again wears it out. */
  soil: true,
  /** A mix of foods makes people stronger. */
  diet: true,
  /** Deep places and rust storms wear on the mind. */
  steadiness: true,
  /** Tears in the world that open at night. */
  rifts: true,
  /** Everybody who walks through snow leaves a trail. */
  footprints: true,
  /** A nuke digs a crater and scorches the land around it. Without this it only hurts, and leaves radiation. */
  nukesBreakLand: true,
  /** "stone": the Stone Age, where everything is on. "normal": everything can be chosen. A brand new world is the first, see engine.js. */
  mode: "normal",
  /** No tree falls to bare hands, and fires are lit by hand. */
  stoneAge: false,
  /** Fields freeze in winter: nothing grows, and snow kills crops. */
  noWinterFarming: true,
  /** Food goes bad with the time played. */
  foodSpoils: true,
  /** How hard winter is on people: 0 off, 1 easy, 2 normal, 3 hard. */
  winterSurvival: 2,
  /** Every animal has its own months for young. */
  breedingSeasons: true,
  /** Every crop has its own months, and grows four times slower in the others. */
  cropSeasons: true,
  /** The sun wears people out in August and in heat waves. */
  summerHeat: true,
  /** Spring flowers, rainbows, fireflies, more fish, a richer harvest, mushrooms, northern lights. */
  seasonGifts: true,
  /** The wind fills deserts and badlands with sand now and then. */
  sandstorms: true,
  /** Three in ten thunderstorms from April to August. */
  hail: true,
  /** Small whirlwinds over bare ground on hot, clear days. They harm nothing. */
  dustDevils: true,
  /** Dry bushes that the wind rolls through dry land, most of them in fall. */
  tumbleweeds: true,
  /** Strong gusts push whoever walks, flies or sails, and carry arrows and dropped things off. */
  windPushes: true,
  /** Average number of dry-lightning strikes near each player during a summer drought. */
  droughtLightningPerSummer: 1.5,
  /** Fraction of melted layers that runs off as water instead of soaking into the ground. */
  meltwaterRunoff: 0.3,
  /**
   * How many chunks around each player have seasons, and how many milliseconds a tick they may use. Land further out than
   * the world's own simulation distance is asleep, so nothing can happen there however high this is.
   */
  radius: 4,
  /** How many chunks away the land still gets the look of the season: snow, bare trees, faded grass. 0 turns it off. */
  view: 40,
  msPerTick: 8,
};
/** Where a brand new world starts: early May. By then the highest hills are green too, and winter is far off. */
export const START_YEAR = 0.7;

/** What counts right now. */
export const config = { ...DEFAULTS };
/** What was chosen, which waits while the world is played as the Stone Age. */
export const chosen = { ...DEFAULTS };
const RULES = ["stoneAge", "wounds", "noWinterFarming", "foodSpoils", "breedingSeasons", "roofsCollapse", "avalanches", "blizzards", "floods", "glaciers", "dunes", "wildfires", "severeStorms", "tornadoes", "hotAir", "smoke", "predators", "seasonBosses", "feralPeople", "darkNights", "rustStorms", "soil", "diet", "steadiness", "rifts", "cropSeasons", "summerHeat", "sandstorms", "hail"];
/** Normal starts out as the game without the mod: nothing that hurts people, breaks things or changes a rule of the game. */
const CALM = { winterSurvival: 0 };
/** The Stone Age. */
const ALL = { winterSurvival: DEFAULTS.winterSurvival, leavesFall: true, treesFall: true, foggyMornings: true, footprints: true, nukesBreakLand: true, seasonGifts: true };
for (const k of RULES) {
  CALM[k] = false;
  ALL[k] = true;
}

const compose = () => Object.assign(config, chosen, chosen.mode === "stone" ? ALL : {});

export function change(changes) {
  Object.assign(chosen, changes.mode ? { mode: changes.mode } : {});
  for (const k in changes) if (chosen.mode === "normal" || !(k in ALL)) chosen[k] = changes[k];
  compose();
  world.setDynamicProperty("config", JSON.stringify(chosen));
}

/** A brand new world. */
export function begin() {
  Object.assign(chosen, CALM);
  change({ mode: "stone" });
}

export const FARTHEST = 12;
export const reach = (chunks) => Math.min(FARTHEST, Math.max(1, Math.round(chunks) || DEFAULTS.radius));

export const FARTHEST_VIEW = 64;
export const sight = (chunks) => Math.min(FARTHEST_VIEW, Math.max(0, Number.isFinite(chunks) ? Math.round(chunks) : DEFAULTS.view));

export const toughness = (n) => Math.min(3, Math.max(0, Number.isFinite(n) ? Math.round(n) : DEFAULTS.winterSurvival));

export function loadConfig() {
  try {
    const { normal, ...saved } = JSON.parse(world.getDynamicProperty("config") ?? "{}");
    Object.assign(chosen, DEFAULTS, saved);
    // What was chosen before there were animals that hunt says nothing about them. They do not come unasked.
    if (saved.mode && !("predators" in saved)) chosen.predators = chosen.darkNights = false;
    if (saved.mode && !("seasonBosses" in saved)) chosen.seasonBosses = false;
    if (saved.mode && !("feralPeople" in saved)) chosen.feralPeople = false;
    if (saved.mode && !("wounds" in saved)) chosen.wounds = false;
    if (saved.mode && !("rustStorms" in saved)) chosen.rustStorms = chosen.soil = chosen.diet = chosen.steadiness = chosen.rifts = false;
    if (saved.mode && !("cropSeasons" in saved)) chosen.cropSeasons = chosen.summerHeat = chosen.sandstorms = chosen.hail = false;
    // From the first version with ages. A world from before that keeps everything the way it was set.
    if (!saved.mode && (normal || saved.stoneAge)) Object.assign(chosen, CALM, { mode: normal ? "normal" : "stone" });
  } catch (e) {
    console.warn("Stone Age Mod: could not read the settings, using defaults");
  }
  chosen.radius = reach(chosen.radius);
  chosen.view = sight(chosen.view);
  chosen.winterSurvival = toughness(chosen.winterSurvival);
  compose();
}
