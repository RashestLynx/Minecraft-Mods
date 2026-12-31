import { clamp, noise } from "./clock.js";

/** What the sky does in each month. Every spell is rolled at random, from dice that suit the time of year. */
const DAY = 24000;
/** Shortest and longest wet spell, shortest and longest gap after it (in days), how often a storm has thunder, how often it is a blizzard, and how often it is a snow shower while it does not freeze. */
const CLIMATE = [
  [0.12, 0.4, 0.3, 1.2, 0.03, 0, 0.4], // March: rain, and snow showers between mild days
  [0.3, 0.9, 0.2, 0.7, 0.15, 0, 0], // April: the wettest month
  [0.1, 0.35, 0.6, 1.8, 0.2, 0, 0],
  [0.08, 0.25, 1, 3, 0.5, 0, 0],
  [0.12, 0.35, 0.2, 1.2, 0.85, 0, 0], // July: storms in the afternoon
  [0, 0, 0.5, 1, 0, 0, 0], // August: not a drop
  [0.15, 0.45, 1, 2.6, 0.12, 0, 0],
  [0.2, 0.6, 0.5, 1.6, 0.06, 0, 0],
  [0.25, 0.9, 0.35, 1.3, 0.02, 0.1, 0.5], // November: rain, then flurries
  [0.3, 1, 0.4, 1.4, 0, 0.15, 0], // December: steady snow
  [0.4, 1.1, 0.3, 1, 0, 0.5, 0], // January: the worst of it
  [0.2, 0.6, 0.8, 2.4, 0, 0.35, 0], // February: fewer storms, some of them late blizzards
];
const JULY = 4, AUGUST = 5;

/** True while nothing at all falls from the sky: August and the first days of September. */
export const parched = (clock) => clock.month() === AUGUST || (clock.year >= 2 && clock.year < 2.05);

/** What a year can be like. Winter: 1 = harsh, -1 = mild. Summer: 1 = dry and hot, -1 = cool and rainy. Two years in four are out of the ordinary, each season for itself. */
export function moodOf(winter, yearNumber, seed) {
  const h = noise(yearNumber, winter ? 53 : 59, seed);
  return h < 0.25 ? -1 : h >= 0.75 ? 1 : 0;
}
/** The mood of the season there is now. Spring and fall have none. */
export function mood(clock, yearNumber, seed) {
  const season = Math.floor(clock.month() / 3);
  return season === 1 || season === 3 ? moodOf(season === 3, yearNumber, seed) : 0;
}

/** This month in a year like this. August stays dry whatever the year. */
function climate(clock, mood = 0) {
  const c = CLIMATE[parched(clock) ? AUGUST : clock.month()];
  if (!mood || !c[1]) return c;
  const winter = clock.month() >= 9, wet = winter ? (mood > 0 ? 1.3 : 0.8) : mood > 0 ? 0.7 : 1.5, dry = winter ? (mood > 0 ? 0.7 : 1.4) : mood > 0 ? 1.5 : 0.55;
  return [c[0] * wet, c[1] * wet, c[2] * dry, c[3] * dry, c[4], Math.min(0.85, c[5] * (mood > 0 ? 1.5 : 0.4)), c[6]];
}

/** Ticks the clouds gather before a storm, and ticks they take to clear after it. */
export const BUILD = 3600, CLEARING = 900;
/** The lightest rain there is. */
const DRIZZLE = 0.25;
/** Ticks before the end of a dry spell at which its clouds begin to gather. */
export const build = (span) => (span > 0 ? Math.min(BUILD, Math.floor(span / 2)) : BUILD);
const smooth = (f) => ((f = clamp(f, 0, 1)), f * f * (3 - 2 * f));

/** How hard a storm rains at its worst: every one is different, but thunderstorms pour and blizzards do their worst. */
export const peak = (spell) => (!spell.wet ? 0 : spell.blizzard ? 1 : spell.thunder ? 0.8 + 0.2 * Math.random() : 0.4 + 0.6 * Math.random());

/** How hard it rains with this many ticks left of a storm: a drizzle at first, then ever harder, and a drizzle again at the end. Without a span, all of it at once. */
export function strength(span, left, peak) {
  if (!(span > 0)) return 1;
  const at = 1 - left / span;
  return DRIZZLE + (peak - DRIZZLE) * smooth(Math.min(at / 0.35, (1 - at) / 0.3));
}
/** Thunder and the whiteout of a blizzard come with the worst of a storm only. */
export const raging = (span, strength, peak) => !(span > 0) || strength > DRIZZLE + (peak - DRIZZLE) * 0.5;

/** How often a day is cloudy although it stays dry, by month. */
const CLOUDY = [0.45, 0.4, 0.3, 0.2, 0.15, 0.05, 0.25, 0.4, 0.55, 0.5, 0.4, 0.4];
function clouds(clock, day, seed) {
  const h = noise(day, 43, seed), often = CLOUDY[clock.month()];
  return h < often ? 0.45 + (0.3 * h) / often : 0;
}
/** How cloudy a dry day is, 0 to 1. It changes around midnight. */
export function cloudy(clock, time, seed) {
  const day = Math.floor((time + 6000) / 24000), s = smooth((time + 6000 - day * 24000 - 20000) / 4000);
  return clouds(clock, day, seed) * (1 - s) + clouds(clock, day + 1, seed) * s;
}

/** How overcast it is while a dry spell comes to its end, or a storm has just gone. */
export const gathering = (span, left, stormComing) => Math.max(stormComing ? smooth(1 - left / build(span)) : 0, span > 0 ? smooth(1 - (span - left) / Math.min(CLEARING, span / 2)) : 0);

/** How many °C warmer or colder than usual it is these days: mostly a little, and now and then a real cold snap or warm spell of a day or more. mood: of this season. */
export function chill(clock, mood, time, seed) {
  const d = wave(time / 48000 + 1000 + (seed % 9973)) * 2 - 1, t = 2.5 * d + (Math.sign(d) * Math.max(0, Math.abs(d) - 0.45) * 8) / 0.55;
  const at = clock.year - Math.floor(clock.year), into = clamp(Math.min(at, 1 - at) / 0.15, 0, 1);
  return t + into * (clock.month() >= 9 ? (mood > 0 ? -6 : mood < 0 ? 4 : 0) : 3 * mood);
}
/** From this many °C on, it is a cold snap or a warm spell. */
export const SNAP = 5;

/** Is it a time of year for snow showers on ground that is not frozen? */
export const showery = (clock) => climate(clock)[6] > 0;

/**
 * What comes after the weather there is now. With fresh set there is no "now": the season was jumped to.
 * With the time of day given, dry spells in July last until some afternoon. mood: what this year is like.
 */
export function next(clock, wetNow, fresh, blizzards, time, mood = 0) {
  const [wetMin, wetMax, dryMin, dryMax, thunder, blizzard, shower] = climate(clock, mood), cold = clock.freezing(66);
  const share = (wetMin + wetMax) / (wetMin + wetMax + dryMin + dryMax);
  const wet = wetMax > 0 && (fresh ? Math.random() < share : !wetNow);
  const lo = wet ? wetMin : dryMin, hi = wet ? wetMax : dryMax;
  let length = Math.round((lo + Math.random() * (hi - lo)) * DAY);
  if (!wet && time !== undefined && clock.month() === JULY) length += (((6500 + Math.floor(Math.random() * 3500) - time - length) % DAY) + DAY) % DAY;
  const flurry = wet && !cold && Math.random() < shower;
  return { wet, flurry, thunder: wet && !cold && !flurry && Math.random() < thunder, blizzard: wet && cold && blizzards && Math.random() < blizzard, length };
}

/** How long hail and a sandstorm last, in ticks. */
export const HAIL = 1600, SAND = 5000;
/** Ticks a sandstorm takes to rise, and to settle again. */
const RISE = 700, SETTLE = 1000;
/** How thick the sand flies with this many ticks left of a sandstorm: it rises, comes and goes in gusts, and settles. */
export const dust = (left, time) => (left <= 0 || left > SAND ? 0 : smooth(Math.min((SAND - left) / RISE, left / SETTLE)) * (0.5 + 0.5 * wave(time / 260)));

export const hotMonths = (clock) => clock.month() === JULY || clock.month() === AUGUST;

/** Three in ten dry spells in July and August are a heat wave, five in a dry summer and one in a rainy one. */
export const heatWave = (clock, spell, mood = 0) => !spell.wet && hotMonths(clock) && Math.random() < 0.3 + 0.2 * mood;

/** Three in ten thunderstorms from April to August bring hail. Ticks until it is over, or 0: it falls during the last HAIL of them. */
export const hail = (clock, spell) => (!spell.thunder || clock.month() < 1 || clock.month() > AUGUST || Math.random() >= 0.3 ? 0 : HAIL + Math.floor(Math.random() * Math.max(1, spell.length - HAIL)));

/** One in five changes of the weather stirs up the desert, some time before the next. Counted like hail. */
export const sandstorm = (spell) => (Math.random() < 0.2 ? SAND + Math.floor(Math.random() * Math.max(1, spell.length)) : 0);

/** Northern lights: on four in ten winter nights. The same answer however often it is asked. */
export const aurora = (clock, time) => clock.freezing(66) && noise(Math.floor(time / 24000), 41, 11) < 0.4;

/** How bright they are at this time of night, 0 to 1. */
export function auroraAt(time) {
  const t = ((time % 24000) + 24000) % 24000;
  return clamp((t - 13500) / 1500, 0, 1) * (1 - clamp((t - 21000) / 1500, 0, 1));
}

/** Out of a hundred: how much of this month it rains or snows. */
export function wetShare(clock, mood = 0) {
  const [wetMin, wetMax, dryMin, dryMax] = climate(clock, mood);
  return Math.round((100 * (wetMin + wetMax)) / (wetMin + wetMax + dryMin + dryMax));
}

/** Every other thunderstorm is a severe one. */
export const severe = () => Math.random() < 0.5;

/** How many mornings are foggy, by month: most in early fall, none when it is too dry or too cold. */
const FOGGY = [0.2, 0.3, 0.25, 0.1, 0.08, 0, 0.5, 0.4, 0.3, 0, 0, 0];

/** Which morning this is, or which one comes next, given the ticks since the world began. A new one starts before dawn. */
export const morning = (time) => Math.floor((time + 4000) / 24000);

/** Is it a foggy one? The same answer however often it is asked, so nothing has to be remembered. */
export const foggy = (clock, morning, seed) => noise(morning, 31, seed) < (parched(clock) || clock.freezing(66) ? 0 : FOGGY[clock.month()]);

/** How thick fog is at this time of day, 0 to 1: it gathers before dawn and the sun has burned it off by the middle of the morning. */
export function fogAt(time) {
  const t = (((time + 4000) % 24000) + 24000) % 24000;
  return clamp((t - 1500) / 2000, 0, 1) * (1 - clamp((t - 5000) / 3000, 0, 1));
}

/** How many nights leave a light frost: many in March, the last ones early in May, the first ones in October. In winter the ground is frozen anyway. */
export function frostChance(clock) {
  const y = clock.year;
  return y < 0.75 ? 0.6 - 0.6 * y : y > 2.33 && y < 2.9 ? 0.35 + 0.8 * (y - 2.33) : 0;
}

/** A cold snap brings frost for certain, a warm spell none. */
export function frostyNight(clock, morning, seed) {
  const chance = frostChance(clock);
  return clock.chill > -SNAP ? clock.chill < SNAP && noise(morning, 37, seed) < chance : chance > 0;
}

/** How white the grass is at this time of day, 0 to 1: it comes late at night, and the sun has melted it well before noon. */
export function rimeAt(time) {
  const t = (((time + 4000) % 24000) + 24000) % 24000;
  return clamp((t - 1000) / 3000, 0, 1) * (1 - clamp((t - 5500) / 3000, 0, 1));
}

const hump = (y, at, wide) => Math.max(0, 1 - ((y - at) / wide) ** 2);

function wave(t) {
  const i = Math.floor(t), f = t - i, s = f * f * (3 - 2 * f);
  return noise(i, 13, i * 7) * (1 - s) + noise(i + 1, 13, i * 7 + 7) * s;
}

/** How many tumbleweeds are loose, by month: they are green in spring, dry out over the summer and break off in fall. By spring most have come to rest somewhere. */
const LOOSE = [0.5, 0.25, 0.08, 0.05, 0.1, 0.25, 0.7, 1, 1, 0.85, 0.7, 0.6];
/** Below this a tumbleweed lies still. */
export const ROLLS = 0.3;

/** How many tumbleweeds are on their way in dry land, 0 to 1. Only the wind moves them, and rain makes them too heavy. */
export const tumbleweeds = (clock, wind, rain) => LOOSE[clock.month()] * clamp((wind - ROLLS) / 0.35, 0, 1) * (1 - clamp(rain, 0, 1));

/**
 * How good the weather is for dust devils, 0 to 1. The sun has to bake the ground until the air over it rises: they come from the
 * middle of the morning on, most of them early in the afternoon and in summer, under a clear sky. A strong wind tears them apart.
 */
export function dustDevils(clock, time, wind, rain) {
  if (rain > 0 || clock.sandstorm) return 0;
  const s = clamp(1 - Math.abs((((time % 24000) + 24000) % 24000) - 7000) / 3800, 0, 1), sun = s * s * (3 - 2 * s);
  const hot = Math.min(1, (0.08 + 0.92 * hump(clock.year, 1.6, 1.2)) * (clock.heatWave ? 1.5 : clock.chill <= -SNAP ? 0.3 : 1));
  return sun * hot * clamp(1 - clock.cover / 0.4, 0, 1) * clamp((0.62 - wind) / 0.22, 0, 1);
}

/** One gust may come in each stretch of this many ticks. It rises fast and dies down slowly. */
const GUST = 220, RISES = 25, FALLS = 95;

/** How strong the gust of this moment is, 0 between two of them. */
export function gust(time) {
  let most = 0;
  for (let i = Math.floor(time / GUST) - 1; i <= Math.floor(time / GUST); i++) {
    // A third of the time nothing comes, and that is a lull.
    if (noise(i, 31, i * 5) < 0.34) continue;
    const age = time - i * GUST - noise(i, 32, i * 5) * (GUST - RISES), up = age < 0 ? 0 : age < RISES ? age / RISES : Math.max(0, 1 - (age - RISES) / FALLS);
    most = Math.max(most, (0.35 + 0.65 * noise(i, 33, i * 5)) * up * up * (3 - 2 * up));
  }
  return most;
}

/** How far the wind has swung from where it blows on the whole, in degrees: slowly back and forth, and it flutters in a gust. */
export const swing = (time) => (wave(time / 2600 + 5000) - 0.5) * 80 + (wave(time / 420 + 9000) - 0.5) * 26 + (wave(time / 24 + 70000) - 0.5) * 24 * gust(time);

/** In miles an hour. */
export const mph = (wind) => Math.round(12 * wind + 48 * wind * wind);

/** How hard it blows, 0 to 1, gusts and all. rain: 0 to 1. */
export function wind(clock, time, rain) {
  const by = breeze(clock, time, rain);
  return clamp(by * 0.94 + gust(time) * (0.06 + 0.5 * by) + (wave(time / 60) - 0.5) * 0.08, 0, 1);
}

/** The wind between the gusts: windiest in November, stillest in August, stronger in bad weather and ahead of it. Some days are calm and some are not. */
export function breeze(clock, time, rain) {
  const y = clock.year, front = 0.3 * clamp((clock.cover - 0.75) / 0.25, 0, 1) * (1 - rain);
  const season = 0.4 + 0.22 * hump(y, 2.8, 0.7) + 0.06 * hump(y, 0.1, 0.6) - 0.16 * hump(y, 1.7, 0.8);
  return clamp(front + season * (0.08 + 0.95 * clamp((wave(time / 24000) - 0.5) * 1.6 + 0.5, 0, 1) + 0.5 * wave(time / 1900)) + rain * (clock.blizzard ? 0.6 : clock.severe ? 0.5 : 0.2), 0, 1);
}
