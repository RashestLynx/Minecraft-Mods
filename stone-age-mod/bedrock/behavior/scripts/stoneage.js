import * as Machines from "./flint/machines.js";
import { world, system, ItemStack } from "@minecraft/server";
import * as W from "./world.js";
import { config } from "./config.js";
import { now } from "./clock.js";
import { later } from "./later.js";
import { busy } from "./titles.js";
import { AGES } from "./agelist.js";
import * as Locks from "./locks.js";

/**
 * A world can start in the Stone Age: bare hands fell no tree, and a fire has to be lit by hand. New worlds do, worlds
 * from before do not, and the settings change it at any time.
 */
const LOG = /^minecraft:(?!mushroom)(stripped_)?[a-z_]+_(log|wood|stem|hyphae)$/;
const GRASS = new Set(["minecraft:short_grass", "minecraft:tall_grass", "minecraft:fern", "minecraft:large_fern"]);
const LEAVES = /^minecraft:.*leaves(_flowered)?$|^ls:leaves$/;
const EARTH = /^minecraft:(dirt|grass_block|coarse_dirt|podzol|rooted_dirt|mud)$|^ls:(dry_grass|frozen_ground)$/;
const ROCK = /^minecraft:(stone|cobblestone|mossy_cobblestone|cobbled_deepslate|deepslate|granite|diorite|andesite|tuff|sandstone|red_sandstone)$/;
const FURRY = new Set(["minecraft:cow", "minecraft:mooshroom", "minecraft:pig", "minecraft:sheep", "minecraft:goat", "deermod:deer", "deermod:reindeer", "ls:dire_wolf", "ls:sabertooth", "ls:cave_bear"]);
const KNIFE = "ls:flint_knife", AXE = "ls:flint_axe", DRILL = "ls:fire_drill", FIBER = "ls:plant_fiber", CAMPFIRE = /^minecraft:(soul_)?campfire$/;

const IRON = /^minecraft:((deepslate_)?iron_ore|raw_iron_block)$/, SOFT = /^minecraft:(wooden|stone|golden|copper)_pickaxe$/;
const SICKLE = "ls:bronze_sickle", QUERN = "ls:quern", OURS = /^ls:(flint_(knife|axe)|bronze_(pickaxe|axe|shovel|hoe|sword|sickle))$/;

const survival = (p) => p.getGameMode() !== "Creative" && p.getGameMode() !== "Spectator";
const stone = (p) => config.stoneAge && survival(p);
const isAxe = (i) => !!i && (i.typeId === AXE || i.hasTag?.("minecraft:is_axe") || /_axe$|:chainsaw$/.test(i.typeId));
const say = (p, text) => p.isValid && p.onScreenDisplay.setActionBar(text);
const give = (dim, id, n, at) => dim.spawnItem(new ItemStack(id, n), at);

/** Takes one of what somebody holds, if it still is that. */
function pay(player, slot, id) {
  if (!survival(player)) return true;
  const bag = player.getComponent("minecraft:inventory")?.container, s = bag?.getItem(slot);
  if (s?.typeId !== id) return false;
  if (s.amount > 1) {
    s.amount--;
    bag.setItem(slot, s);
  } else bag.setItem(slot, undefined);
  return true;
}

/** Tools of ours do not wear down by themselves. had: how worn it was before, when the game may have done it after all. */
function wear(player, slot, id, had) {
  if (!survival(player)) return;
  const bag = player.getComponent("minecraft:inventory")?.container, s = bag?.getItem(slot), d = s?.typeId === id ? s.getComponent("minecraft:durability") : undefined;
  if (!d || (had !== undefined && d.damage > had)) return;
  const lasts = s.getComponent("minecraft:enchantable")?.getEnchantment("unbreaking")?.level ?? 0;
  if (Math.random() * (lasts + 1) >= 1) return;
  if (d.damage + 1 >= d.maxDurability) {
    bag.setItem(slot, undefined);
    player.playSound?.("random.break");
  } else {
    d.damage++;
    bag.setItem(slot, s);
  }
}

// ---------------------------------------------------------------- trees and what the land gives

const NO_BRONZE = "Iron ore is too hard for this pickaxe. Make one of bronze.";
const NO_AXE = "You need an axe to cut trees. Tie flint shards to a stick with plant fiber.";

/** Why this tool cannot break it in the Stone Age, if it cannot. */
const barred = (id, held) => (LOG.test(id) && !isAxe(held) ? NO_AXE : IRON.test(id) && SOFT.test(held?.typeId ?? "") ? NO_BRONZE : undefined);

/** Whether this may not break. */
export function tooHard(player, block, held) {
  const why = barred(block.typeId, held);
  if (!why || !stone(player)) return false;
  later(0, () => say(player, why));
  return true;
}

/** Says so at the first blow already. */
export function struck(player, block) {
  if (player?.typeId !== "minecraft:player" || !stone(player)) return;
  const why = barred(block.typeId, player.getComponent("minecraft:inventory")?.container?.getItem(player.selectedSlotIndex));
  if (why) say(player, why);
}

export function mined(player, block, was, held) {
  const id = was.type.id;
  if (id === RACK) spill(block);
  if (!survival(player)) return;
  const at = block.center(), dim = block.dimension, knife = held?.typeId === KNIFE, old = stone(player);
  if (held?.typeId === SICKLE && ripe(was)) return reap(player, block);
  if (OURS.test(held?.typeId ?? "")) wear(player, player.selectedSlotIndex, held.typeId, held.getComponent("minecraft:durability")?.damage ?? 0);
  if (GRASS.has(id) && (knife || (old && Math.random() < 0.4))) give(dim, FIBER, 1, at);
  if (!old) return;
  if (LEAVES.test(id) && held?.typeId !== "minecraft:shears" && Math.random() < 0.25) give(dim, "minecraft:stick", 1, at);
  if ((id === "minecraft:gravel" && Math.random() < 0.35) || (EARTH.test(id) && Math.random() < 0.06)) give(dim, "minecraft:flint", 1, at);
}

const GROWN = /^minecraft:(wheat|carrots|potatoes|beetroot)$/;
const ripe = (p) => (GROWN.test(p.type.id) ? p.getState("growth") === 7 : p.type.id === "minecraft:nether_wart" && p.getState("age") === 3);

/** One ripe plant cut with a sickle, and all the ripe ones around it fall, too. */
function reap(player, { x, y, z, dimension }) {
  let cut = 1;
  for (let dx = -1; dx < 2; dx++) for (let dz = -1; dz < 2; dz++) {
    const b = dx || dz ? dimension.getBlock({ x: x + dx, y, z: z + dz }) : undefined;
    if (!b || !ripe(b.permutation)) continue;
    dimension.runCommand(`setblock ${b.x} ${b.y} ${b.z} air destroy`);
    cut++;
  }
  for (; cut > 0; cut--) wear(player, player.selectedSlotIndex, SICKLE);
}

/** An animal leaves its hide in the Stone Age, and one more to a knife. */
export function died(dead, source) {
  const p = source?.damagingEntity;
  if (!dead?.isValid || !FURRY.has(dead.typeId) || p?.typeId !== "minecraft:player" || dead.getComponent("minecraft:is_baby")) return;
  const n = (stone(p) ? 1 : 0) + (p.getComponent("minecraft:inventory")?.container?.getItem(p.selectedSlotIndex)?.typeId === KNIFE ? 1 : 0);
  if (n) give(dead.dimension, "ls:hide", n, dead.location);
}

// ---------------------------------------------------------------- flint, fire and the rack

const OUT = { Up: [0, 1, 0], Down: [0, -1, 0], North: [0, 0, -1], South: [0, 0, 1], East: [1, 0, 0], West: [-1, 0, 0] };
const beside = (b, face) => ({ x: b.x + OUT[face][0], y: b.y + OUT[face][1], z: b.z + OUT[face][2] });

/** Clicks with flint on a rock, with a fire drill, and on a drying rack. Whether the click was ours. */
export function used({ player, block, blockFace, itemStack, isFirstEvent }) {
  const id = itemStack?.typeId, face = OUT[blockFace] ? blockFace : "Up";
  const what = block.typeId === RACK && !(player.isSneaking && id) ? touchRack : id === "minecraft:flint" && ROCK.test(block.typeId) ? split : id === DRILL ? drill : block.typeId === QUERN && !player.isSneaking ? grind : work(block, id, face);
  if (!what) return false;
  if (isFirstEvent === false) return true;
  const at = { x: block.x, y: block.y, z: block.z }, dim = block.dimension, slot = player.selectedSlotIndex, sneaking = player.isSneaking;
  later(0, () => {
    const b = player.isValid ? dim.getBlock(at) : undefined;
    if (b) what(player, b, slot, id, face, sneaking);
  });
  return true;
}

const DIRT = /^minecraft:(dirt|grass_block)$|^ls:(dry_grass|frozen_ground)$/, PATH = /^minecraft:(dirt|grass_block|coarse_dirt|podzol|mycelium|rooted_dirt)$|^ls:(dry_grass|frozen_ground)$/;
const BARK = /^minecraft:(?!stripped_|mushroom)[a-z_]+_(log|wood|stem|hyphae)$|^minecraft:bamboo_block$/;

/** The game does not know what our tools are for: tilling, making paths and stripping bark happen here. */
function work(block, id, face) {
  const over = () => face !== "Down" && block.above()?.isAir;
  if (id === "ls:bronze_hoe" && (DIRT.test(block.typeId) || /^minecraft:(coarse|rooted)_dirt$/.test(block.typeId)) && over()) return till;
  if (id === "ls:bronze_shovel" && ((PATH.test(block.typeId) && over()) || (CAMPFIRE.test(block.typeId) && !block.permutation.getState("extinguished")))) return dig;
  if ((id === "ls:bronze_axe" || id === AXE) && BARK.test(block.typeId)) return strip;
  return undefined;
}

function till(player, b, slot, id) {
  const rooted = b.typeId === "minecraft:rooted_dirt";
  if (rooted) give(b.dimension, "minecraft:hanging_roots", 1, b.above().center());
  b.setType(rooted || b.typeId === "minecraft:coarse_dirt" ? "minecraft:dirt" : "minecraft:farmland");
  b.dimension.playSound("use.gravel", b.center());
  wear(player, slot, id);
}

function dig(player, b, slot, id) {
  if (CAMPFIRE.test(b.typeId)) {
    b.setPermutation(b.permutation.withState("extinguished", true));
    b.dimension.playSound("random.fizz", b.center(), { volume: 0.5 });
  } else {
    b.setType("minecraft:grass_path");
    b.dimension.playSound("use.grass", b.center());
  }
  wear(player, slot, id);
}

function strip(player, b, slot, id) {
  const axis = b.permutation.getState("pillar_axis");
  b.setPermutation(W.perm(b.typeId.replace(":", ":stripped_"), axis === undefined ? undefined : { pillar_axis: axis }));
  b.dimension.playSound("use.wood", b.center());
  wear(player, slot, id);
}

/** Every quarter turn of the upper stone makes flour of one wheat. */
function grind(player, b, slot, id) {
  if (!Machines.grinds(id)) return say(player, "Hold wheat to grind it into flour");
  if (Machines.fill(b, player)) return;
  if (!pay(player, slot, id)) return;
  b.setPermutation(b.permutation.withState("ls:turn", (b.permutation.getState("ls:turn") + 1) % 4));
  const left = player.getComponent("minecraft:inventory")?.container?.addItem(new ItemStack("ls:flour", 1));
  if (left) b.dimension.spawnItem(left, player.location);
  b.dimension.playSound("block.grindstone.use", b.center(), { volume: 0.35, pitch: 0.7 });
}

function split(player, b, slot, id, face) {
  if (!pay(player, slot, id)) return;
  const o = beside(b, face);
  give(b.dimension, "ls:flint_shard", 2, { x: o.x + 0.5, y: o.y + 0.3, z: o.z + 0.5 });
  b.dimension.playSound("fire.ignite", b.center(), { volume: 0.8, pitch: 0.7 });
}

/** One try in three catches, none in the rain. */
export const CATCHES = 1 / 3;
const tried = new Map();

function drill(player, b, slot, id, face) {
  if (system.currentTick - (tried.get(player.id) ?? -99) < 15) return;
  const camp = CAMPFIRE.test(b.typeId), o = camp ? b : b.dimension.getBlock(beside(b, face));
  if (!o || (camp ? !b.permutation.getState("extinguished") : !o.isAir || !(b.isSolid ?? true))) return;
  tried.set(player.id, system.currentTick);
  const wet = now.storm && b.dimension.id === "minecraft:overworld" && !W.roofOver({ x: o.x, y: o.y, z: o.z }), caught = !wet && Math.random() < CATCHES;
  if (caught && camp) b.setPermutation(b.permutation.withState("extinguished", false));
  else if (caught) o.setType("minecraft:fire");
  b.dimension.playSound(caught ? "fire.ignite" : "hit.wood", o.center(), { volume: 0.8, pitch: caught ? 1 : 1.6 });
  try {
    b.dimension.spawnParticle("minecraft:basic_smoke_particle", o.center());
  } catch {
    // Not in sight.
  }
  if (!caught) say(player, wet ? "Too wet to catch fire" : "It smokes. Try again.");
  else if (config.stoneAge) reach(player, "fire");
  wear(player, slot, id);
}

/** In the Stone Age a new campfire is only wood. Somebody has to light it. */
export function placed(player, block) {
  if (player && CAMPFIRE.test(block.typeId) && stone(player)) block.setPermutation(block.permutation.withState("extinguished", true));
}

const RACK = "ls:drying_rack", HUNG = "ls:hung", DONE = "ls:done";
const MEAT = new Set(["minecraft:beef", "minecraft:porkchop", "minecraft:mutton", "minecraft:chicken", "minecraft:rabbit", "minecraft:cod", "minecraft:salmon", "deermod:venison", "ls:game_meat", "ls:hide"]);
/** Ticks until meat is dry, seven and a half minutes, and how often a rack looks. */
export const TAKES = 9000;
const STEP = 100;
/** What hangs on each rack and for how long: [[meat, ...], ticks]. Kept in the world. */
let racks, dirty = false;
const all = () => (racks ??= new Map(W.reminder("racks") ?? []));
const keyOf = (b) => (b.dimension.id === "minecraft:overworld" ? "" : b.dimension.id + " ") + `${b.x},${b.y},${b.z}`;

export function saveRacks() {
  if (!dirty) return;
  dirty = false;
  W.remind("racks", [...all()]);
}

function show(b, n, done) {
  b.setPermutation(b.permutation.withState(HUNG, n).withState(DONE, done));
  dirty = true;
}

function touchRack(player, b, slot, id, face, sneaking) {
  if (b.typeId !== RACK) return;
  const key = keyOf(b), n = b.permutation.getState(HUNG), done = b.permutation.getState(DONE), [meat, dry] = all().get(key) ?? [[], 0];
  if (MEAT.has(id) && !done && n < 3) {
    if (!pay(player, slot, id)) return;
    // Fresh meat next to drier meat: they finish together, so it counts as the average.
    all().set(key, [[...meat, id], Math.floor((dry * meat.length) / (meat.length + 1))]);
    show(b, n + 1, false);
    b.dimension.playSound("block.itemframe.add_item", b.center());
    return;
  }
  if (!n) return;
  if (!done && !sneaking) return say(player, `Dry in about ${Math.max(1, Math.round((TAKES - dry) / 1200))} minutes. Sneak to take it down now.`);
  all().delete(key);
  show(b, 0, false);
  const bag = player.getComponent("minecraft:inventory")?.container;
  for (const [what, count] of hanging(meat, n, done)) {
    const left = bag?.addItem(new ItemStack(what, count));
    if (left) b.dimension.spawnItem(left, player.location);
  }
  b.dimension.playSound("block.itemframe.remove_item", b.center());
}

function hanging(meat, n, done) {
  const count = new Map();
  // A hide dries to leather.
  for (const m of done ? meat.map((m) => (m === "ls:hide" ? "minecraft:leather" : "ls:dried_meat")) : meat) count.set(m, (count.get(m) ?? 0) + 1);
  return [...count];
}

function spill(block) {
  const e = all().get(keyOf(block));
  if (!e) return;
  all().delete(keyOf(block));
  dirty = true;
  for (const [what, count] of hanging(e[0], e[0].length, e[1] >= TAKES)) give(block.dimension, what, count, block.center());
}

export function register(registry) {
  registry.registerCustomComponent("ls:drying_rack", {
    onTick({ block }) {
      const e = all().get(keyOf(block));
      if (!e || e[1] >= TAKES || block.typeId !== RACK) return;
      if (now.storm && block.dimension.id === "minecraft:overworld" && !W.roofOver({ x: block.x, y: block.y, z: block.z })) return;
      e[1] += STEP;
      dirty = true;
      if (e[1] >= TAKES) show(block, e[0].length, true);
    },
  });
}

// ---------------------------------------------------------------- the ages

/** Having one of these reaches that step. The ages come one after the other, the small steps as they please. */
const STEPS = [
  ["axe", [AXE]], ["hides", ["helmet", "chestplate", "leggings", "boots"].map((p) => "ls:warm_leather_" + p)], ["meat", ["ls:dried_meat"]],
  ["bronze", ["ls:bronze_ingot"]], ["iron", ["minecraft:iron_ingot"]], ["steel", ["ls:steel_ingot"]], ["electric", ["ls:battery"]], ["modern", ["ls:phone"]], ["atomic", ["ls:nuclear_reactor"]],
];
const WORN = ["Head", "Chest", "Legs", "Feet"];
const reachedBy = (p) => new Set(String(p.getDynamicProperty("ls:ages") ?? "").split(" ").filter(Boolean));

/** One more step on the way from the Stone Age to today. */
function reach(player, step) {
  const have = reachedBy(player);
  if (have.has(step)) return;
  player.setDynamicProperty("ls:ages", [...have, step].join(" "));
  Locks.forget(player);
  const [name, goal, age] = AGES[step];
  if (step === "stone") player.onScreenDisplay.setTitle(name, { subtitle: "Break grass, dig gravel", fadeInDuration: 20, stayDuration: 140, fadeOutDuration: 30 });
  else if (age || step === "winter") player.onScreenDisplay.setTitle(name, { subtitle: next(player, age), fadeInDuration: 10, stayDuration: 80, fadeOutDuration: 20 });
  else say(player, `${name}!`);
  if (age || step === "stone" || step === "winter") busy.set(player.id, system.currentTick + (step === "stone" ? 190 : 110));
  if (step !== "stone") player.playSound?.("random.levelup");
}

/** What to do next, in words: the next age, or any step. */
function next(player, ages) {
  const have = reachedBy(player), i = Object.keys(AGES).find((k) => k !== "stone" && !have.has(k) && (!ages || AGES[k][2]));
  return i ? AGES[i][1] : "You made it back to today.";
}

/** The whole list, for the menu. */
export function progress(player) {
  const have = reachedBy(player);
  return Object.entries(AGES).map(([k, [name, goal]]) => (have.has(k) ? `\u00a7a${name}\u00a7r` : `\u00a77${name}\u00a7r: ${goal}`)).join("\n");
}

/** Who comes along with things of a later age, from a world without locks, has got that far already. */
function welcome(p, held) {
  if (p.getDynamicProperty("ls:locks")) return;
  p.setDynamicProperty("ls:locks", true);
  const have = reachedBy(p);
  let n = 0;
  for (const [step, items] of STEPS) if (AGES[step][2] && (have.has(step) || items.some((i) => held.has(i)))) n = Locks.ORDER.indexOf(step);
  if (!n) return;
  p.setDynamicProperty("ls:ages", [...new Set([...have, "stone", "axe", "fire", ...Locks.ORDER.slice(1, n + 1)])].join(" "));
  Locks.forget(p);
}

export function tick() {
  if (!config.stoneAge || system.currentTick % 20) return;
  for (const p of world.getAllPlayers()) {
    if (!p.isValid || !survival(p)) continue;
    const bag = p.getComponent("minecraft:inventory")?.container, worn = p.getComponent("minecraft:equippable"), held = new Set();
    for (let i = 0; i < (bag?.size ?? 0); i++) held.add(bag.getItem(i)?.typeId);
    for (const s of WORN) held.add(worn?.getEquipment(s)?.typeId);
    welcome(p, held);
    reach(p, "stone");
    Locks.look(p);
    for (const [step, items] of STEPS) {
      // Who has no axe and has not even lit a fire casts no bronze.
      const have = reachedBy(p);
      if (step === "bronze" && !have.has("bronze") && !(have.has("axe") && have.has("fire"))) break;
      if (items.some((i) => held.has(i))) reach(p, step);
      if (AGES[step][2] && !reachedBy(p).has(step)) break;
    }
    const season = Math.floor(now.clock.year);
    if (season === 3 && !p.getDynamicProperty("ls:wintered")) p.setDynamicProperty("ls:wintered", true);
    else if (season === 0 && p.getDynamicProperty("ls:wintered")) reach(p, "winter");
  }
}
