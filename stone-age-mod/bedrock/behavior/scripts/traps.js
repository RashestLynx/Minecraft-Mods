import { world, system, ItemStack } from "@minecraft/server";
import { config } from "./config.js";
import * as W from "./world.js";
import { players } from "./engine.js";
import * as Taming from "./taming.js";
import * as Wounds from "./wounds.js";
import { pick } from "./beasts.js";
import { WORDS } from "./trapwords.js";

/** Traps for animals, from a loop of cord for rabbits up to iron jaws for bears. With bait, and nobody around, an animal comes by itself after a while. */
const SNARE = "ls:rabbit_snare", DEADFALL = "ls:deadfall", COVER = "ls:pit_cover", JAWS = "ls:bear_trap";
const TRAPS = new Set([SNARE, DEADFALL, JAWS]);
export const isTrap = (id) => TRAPS.has(id);
const NONE = 0, GREENS = 1, MEAT = 2;
const PLANTS = new Set(["carrot", "apple", "potato", "beetroot", "wheat", "wheat_seeds", "sweet_berries", "glow_berries", "melon_slice", "dandelion"].map((n) => "minecraft:" + n));
const RAW = new Set(["ls:game_meat", "deermod:venison", ...["beef", "porkchop", "mutton", "chicken", "rabbit", "cod", "salmon"].map((n) => "minecraft:" + n)]);
/** How near people keep animals away. Bedrock looks at a block three times less often than Java, so here more of the looks bring one. */
const SHY = 16, CHANCE = 0.6;
/** Ticks that a catch is held, and big ones and people in iron jaws. */
const KEEPS = 12000, BIG = 300, PEOPLE = 80;
const CRUSHES = 14, PINCHES = 7, BITES = 8, PEOPLE_BITES = 6, MOST = 25;
const GROUND = /^(minecraft:(grass_block|dirt|coarse_dirt|podzol|mycelium|.*dirt|mud|moss_block|sand|red_sand|gravel|clay|snow|stone)|ls:(dry_grass|burned_ground|frozen_ground))$/;
/** Rabbits, hens, foxes and the like, and those too big for a stone. */
const SMALL = new Set(["rabbit", "chicken", "fox", "cat", "ocelot", "armadillo"].map((n) => "minecraft:" + n));
const HUGE = /^(ls:(mammoth|cave_bear|giant.*|storm_wolf|ember_sabertooth|elder_bear|frost_mammoth)|minecraft:(iron_golem|ravager|warden|ghast|happy_ghast|elder_guardian|ender_dragon|wither|sniffer|polar_bear|hoglin|zoglin|camel|horse|donkey|mule|skeleton_horse|zombie_horse))$/;

const isPlayer = (e) => e.typeId === "minecraft:player";
/** Who sneaks gets across, and those of a camp know where theirs are. */
export const sly = (e) => (isPlayer(e) ? e.isSneaking || /Creative|Spectator/.test(e.getGameMode()) : !!e.getDynamicProperty("ls:camp"));
/** Tame animals and those who work for you know where the traps are. */
const ours = (e) => e.typeId === "ls:worker" || e.hasTag("ls_tame") || !!e.getComponent("minecraft:is_tamed");
const alive = (e) => !!e?.isValid && !!e.getComponent("minecraft:health") && !e.matches({ families: ["inanimate"] });
const small = (e) => SMALL.has(e.typeId) || (!!e.getComponent("minecraft:is_baby") && e.matches({ families: ["animal"] }));
const state = (b, name) => b.permutation.getState("ls:" + name);
const put = (b, states) => {
  let p = b.permutation;
  for (const k in states) p = p.withState("ls:" + k, states[k]);
  b.setPermutation(p);
};
const say = (p, key) => p.onScreenDisplay.setActionBar(WORDS[key]);
const noise = (b, id, pitch = 1, volume = 1) => b.dimension.playSound(id, b.center(), { pitch, volume });
const cell = ({ x, y, z }) => `${Math.floor(x)},${Math.floor(y)},${Math.floor(z)}`;

/** Who is in which trap. A hop would carry a rabbit out of it, so they are put back. */
const held = new Map(), HELD = "ls:held";

function hold(e, b, ticks) {
  Taming.tangle(e, ticks);
  held.set(e.id, { e, at: b.bottomCenter(), block: b.location, key: cell(b.location) });
  if (!isPlayer(e)) e.setDynamicProperty(HELD, b.location);
}

/** One that was in a trap when its place was left is still in it. */
export function back(e) {
  if (!e?.isValid || held.has(e.id)) return;
  const at = e.getDynamicProperty(HELD);
  if (!at) return;
  const b = e.dimension.getBlock(at);
  if (!b) return;
  if (TRAPS.has(b.typeId) && !state(b, "set")) hold(e, b, KEEPS);
  else e.setDynamicProperty(HELD, undefined);
}

const caught = (b) => {
  const key = cell(b.location);
  for (const h of held.values()) if (h.key === key && h.e.isValid && Taming.isTangled(h.e)) return h.e;
  return undefined;
};

function letGo(key) {
  for (const [id, h] of held)
    if (h.key === key) {
      held.delete(id);
      if (h.e.isValid) {
        Taming.free(h.e);
        h.e.setDynamicProperty(HELD, undefined);
      }
    }
}

function keep() {
  for (const [id, h] of held) {
    try {
      if (!h.e.isValid || !Taming.isTangled(h.e)) {
        if (h.e.isValid && !isPlayer(h.e)) h.e.setDynamicProperty(HELD, undefined);
        held.delete(id);
        continue;
      }
      // However the trap went, by hand, by fire or by a blast.
      const b = h.e.dimension.getBlock(h.block);
      if (b && (!TRAPS.has(b.typeId) || state(b, "set"))) {
        letGo(h.key);
        continue;
      }
      const l = h.e.location;
      if (Math.hypot(l.x - h.at.x, l.z - h.at.z) > 0.4) h.e.teleport(h.at);
    } catch (err) {
      held.delete(id);
    }
  }
}

// ---------------------------------------------------------------- who steps in

function spring(b, e, lured) {
  const id = b.typeId, person = isPlayer(e);
  if (id === SNARE) {
    put(b, { set: false, bait: NONE });
    hold(e, b, KEEPS);
    noise(b, "leashknot.place");
  } else if (id === DEADFALL) {
    drop(b, false);
    e.applyDamage(person ? PINCHES : CRUSHES);
  } else {
    put(b, { set: false, bait: NONE });
    noise(b, "close.iron_trapdoor", 0.6);
    const strong = (e.getComponent("minecraft:health")?.effectiveMax ?? 0) >= 50;
    if (!e.matches({ families: ["giant"] })) hold(e, b, lured ? KEEPS : person ? PEOPLE : strong ? BIG : KEEPS / 10);
    e.applyDamage(person ? PEOPLE_BITES : BITES);
    if (person && config.wounds) Wounds.hurt(e, "bleeding");
  }
}

export function stepped(e, b) {
  if (!alive(e) || sly(e) || ours(e) || !state(b, "set") || Taming.isTangled(e)) return;
  if (b.typeId === SNARE ? !small(e) : b.typeId === DEADFALL && HUGE.test(e.typeId)) return;
  spring(b, e, false);
}

/** What was baited with greens keeps that for the loot. */
function drop(b, full) {
  put(b, { set: false, full, bait: full ? state(b, "bait") : NONE });
  noise(b, "random.anvil_land", 0.6, 0.4);
}

function loot(dim, at, meat) {
  dim.spawnItem(new ItemStack(meat ? "ls:game_meat" : "minecraft:rabbit", 1 + W.rnd(2)), at);
  if (W.rnd(2)) dim.spawnItem(new ItemStack(meat ? "ls:fang" : "minecraft:rabbit_hide"), at);
}

/** This piece of a covered pit and all that touch it. */
function fall(b) {
  const next = [b];
  for (let n = 0; n < MOST && next.length; ) {
    const at = next.shift();
    if (at?.typeId !== COVER) continue;
    n++;
    const { x, y, z } = at.location;
    at.setType("minecraft:air");
    b.dimension.spawnParticle("minecraft:crop_growth_area_emitter", { x: x + 0.5, y: y + 0.8, z: z + 0.5 });
    next.push(at.north(), at.south(), at.east(), at.west());
  }
  noise(b, "break.bamboo_wood", 0.7);
}

export function trod(e, b) {
  if (alive(e) && !sly(e) && !ours(e) && !small(e)) fall(b);
}

// ---------------------------------------------------------------- bait

function comes(b, bait) {
  const biome = b.dimension.getBiome(b.location).id;
  if (b.typeId === SNARE) return W.rnd(5) ? "minecraft:rabbit" : "minecraft:chicken";
  if (bait === GREENS) return /forest|taiga|grove|birch/.test(biome) ? "deermod:deer" : "minecraft:pig";
  const t = world.getTimeOfDay();
  for (let i = 0; i < 6; i++) {
    const kind = pick(biome, false, config.darkNights && t >= 13000 && t < 23000);
    if (kind && kind !== "ls:mammoth" && kind !== "ls:night_stalker") return kind;
  }
  return "minecraft:wolf";
}

/** Whether an animal would dare to come here. */
export const waits = (b) => state(b, "set") && state(b, "bait") !== NONE && b.dimension.id === "minecraft:overworld" && GROUND.test(b.below()?.typeId ?? "") && world.gameRules.doMobSpawning && !b.dimension.getPlayers({ location: b.center(), maxDistance: SHY }).length;

export function lure(b) {
  if (b.typeId === DEADFALL) return drop(b, true);
  const e = b.dimension.spawnEntity(comes(b, state(b, "bait")), b.bottomCenter());
  spring(b, e, true);
}

function touched(p, b) {
  const bag = p.getComponent("minecraft:inventory").container, item = bag.getItem(p.selectedSlotIndex);
  const bait = PLANTS.has(item?.typeId) ? GREENS : RAW.has(item?.typeId) ? MEAT : NONE;
  if (state(b, "set")) {
    if (state(b, "bait") !== NONE) return say(p, "baited");
    if (bait === NONE) return say(p, b.typeId === SNARE ? "greens" : "any");
    if (b.typeId === SNARE && bait === MEAT) return say(p, "wrong");
    put(b, { bait });
    noise(b, "block.itemframe.add_item", 0.8);
    if (p.getGameMode() !== "Creative") {
      if (item.amount > 1) {
        item.amount--;
        bag.setItem(p.selectedSlotIndex, item);
      } else bag.setItem(p.selectedSlotIndex, undefined);
    }
    return say(p, "baited");
  }
  if (caught(b)) return say(p, "full");
  if (b.typeId === DEADFALL && state(b, "full")) {
    loot(b.dimension, b.center(), state(b, "bait") === MEAT);
    put(b, { full: false, bait: NONE });
    return noise(b, "random.pop", 0.8, 0.6);
  }
  put(b, { set: true, bait: NONE });
  noise(b, "leashknot.break", 0.8);
}

/** The game does not tell of steps into something so low, so whoever is near people is looked at, in ferals.js. */
export function register(registry) {
  registry.registerCustomComponent("ls:animal_trap", {
    onPlayerInteract: ({ player, block }) => player && touched(player, block),
    onRandomTick: ({ block }) => {
      if (Math.random() < CHANCE && waits(block)) lure(block);
    },
  });
  registry.registerCustomComponent("ls:pit_cover", { onStepOn: ({ entity, block }) => trod(entity, block) });
}

/** What lay under the stone is not lost. */
export function broken(block, was) {
  if (!TRAPS.has(was.type.id)) return;
  if (was.type.id === DEADFALL && was.getState("ls:full")) loot(block.dimension, block.center(), was.getState("ls:bait") === MEAT);
}

export function tick() {
  if (system.currentTick % 5 === 2) keep();
}

world.afterEvents.entityLoad.subscribe(({ entity }) => system.runTimeout(() => {
  try {
    back(entity);
  } catch (e) {}
}, 10));
