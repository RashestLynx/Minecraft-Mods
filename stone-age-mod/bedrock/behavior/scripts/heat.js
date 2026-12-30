import { EquipmentSlot, GameMode, system, world } from "@minecraft/server";
import { clamp, now } from "./clock.js";
import { config } from "./config.js";
import * as W from "./world.js";
import { players } from "./engine.js";
import { leftOf, underRoof, rowTaken } from "./warmth.js";
import { danger, thermometer } from "./almanac.js";
import { inHand } from "./phone.js";

/**
 * The other side of warmth.js: in August, and in a heat wave, the sun wears people out by day. Shade, water, something to
 * drink and light clothes help. Worn out, you are weak and hungry, and it hurts, but it never kills.
 */
/** Seconds in the sun with nothing on, in August and in a heat wave. */
const LASTS = [0, 480, 240];
/** Seconds until you are fresh again in the shade, and in water. */
const SHADE = 60, WATER = 4;
/** Ticks between half hearts once nothing is left, in August and in a heat wave. */
const HURTS = [80, 80, 40];
/** It never takes the last three hearts. */
const SPARES = 6;
const WORN = [EquipmentSlot.Head, EquipmentSlot.Chest, EquipmentSlot.Legs, EquipmentSlot.Feet];
const FULL = "\uE903", HALF = "\uE904", EMPTY = "\uE905", EVERY = 10, SHOW = 4;
/** What refreshes you, and how much. */
const DRINKS = { "minecraft:potion": 1, "minecraft:honey_bottle": 1, "minecraft:milk_bucket": 1, "minecraft:melon_slice": 0.5 };
/** Whatever comes in a jug, too. */
const JUG = /^flintfall:\w+_jug$/;
/** What is as warm as wool, and what is as light as leather. */
const THICK = /^(ls:(warm_|wolf_fur_|bear_fur_|mammoth_wool_)|flintfall:(wool_|fur_|thread_cloak))/, LIGHT = /^(minecraft:leather_|flintfall:wicker_)/;
/** What is made for the heat, and how much of the sun one piece keeps off. */
const COOL = [["ls:straw_hat", 0.3], ["flintfall:linen_", 0.2], ["ls:desert_", 0.15]];
const people = new Map();

function person(p) {
  let me = people.get(p.id);
  if (!me) people.set(p.id, (me = { left: p.getDynamicProperty("ls:coolness") ?? 1, shown: false }));
  return me;
}

/** 1 = fresh, 0 = worn out. */
export const freshness = (p) => person(p).left;

/** The sun is high: from an hour and a half after sunrise until an hour before sunset. */
function highSun() {
  const t = world.getTimeOfDay();
  return t > 1500 && t < 11000;
}

/** Out in the sun on a hot day. Cold land stays cool, but deserts and jungles do not. */
export function inSun(p) {
  if (!config.summerHeat || !now.clock.heat() || now.storm || !highSun() || underRoof(p)) return false;
  const { x, y, z } = p.getHeadLocation();
  return !(W.climate(Math.floor(x), Math.floor(y), Math.floor(z)) & 2);
}

/** How much faster it goes with what somebody is wearing: metal is heavy, leather light, and wool the worst. Linen and a straw hat make it go slower. */
export function burden(p) {
  const worn = p.getComponent("minecraft:equippable");
  let w = 1;
  for (const slot of WORN) {
    const id = worn?.getEquipment(slot)?.typeId;
    if (!id || id === "minecraft:elytra") continue;
    const cool = COOL.find(([n]) => id.startsWith(n));
    if (cool) w -= cool[1];
    else w += THICK.test(id) ? 0.5 : LIGHT.test(id) ? 0.05 : 0.25;
  }
  return Math.max(0.1, w);
}

export function tick() {
  const tick = system.currentTick, here = players();
  if (tick % EVERY === 0) for (const p of here) sun(p, person(p), tick);
  if (tick % SHOW === 0) for (const p of here) show(p, person(p));
  if (tick % 200 === 0) for (const id of people.keys()) if (!here.some((p) => p.id === id)) people.delete(id);
}

function sun(p, me, tick) {
  const mode = p.getGameMode();
  if (mode === GameMode.Creative || mode === GameMode.Spectator || !config.summerHeat) {
    me.left = 1;
    me.out = false;
    return;
  }
  const out = (me.out = inSun(p)), was = me.left;
  if (!out && was >= 1) return;
  if (p.isInWater) me.left += EVERY / (WATER * 20);
  else if (out) me.left -= (EVERY / (LASTS[now.clock.heat()] * 20)) * burden(p) * (p.isSprinting ? 1.5 : 1);
  else me.left += EVERY / (SHADE * 20);
  me.left = clamp(me.left, 0, 1);
  if (me.left !== was && tick % 40 === 0) p.setDynamicProperty("ls:coolness", me.left);
  if (out && me.left <= 0) {
    p.addEffect("weakness", 60, { amplifier: 0, showParticles: false });
    const tired = p.getComponent("minecraft:player.exhaustion");
    if (tired) tired.setCurrentValue(clamp(tired.currentValue + 0.1, tired.effectiveMin, tired.effectiveMax));
    if (tick % HURTS[now.clock.heat()] === 0 && (p.getComponent("minecraft:health")?.currentValue ?? 0) > SPARES) p.applyDamage(1);
  }
}

/** Anything you drink refreshes you, and a slice of melon half as much. */
export function swallowed(p, item) {
  const by = DRINKS[item] ?? (JUG.test(item) ? 1 : 0), me = person(p);
  if (by && me.left < 1) me.left = Math.min(1, me.left + by);
}

/** Ten splashes of sweat where the flames of warmth.js are in winter, and drawn the same way. Whoever is cold sees those instead. */
function show(p, me) {
  const on = me.left < 1 && leftOf(p) >= 1;
  if (on) {
    const up = rowTaken(p);
    // A phone in the hand shows them itself.
    if (!inHand(p)) p.onScreenDisplay.setActionBar(bar(me.left) + (up ? " " : "") + thermometer(p, up ? 2 : 1, danger(me.left, me.out), true));
    me.shown = true;
  } else if (me.shown) {
    if (leftOf(p) >= 1 && !inHand(p)) p.onScreenDisplay.setActionBar(" ");
    me.shown = false;
  }
  if (me.left >= 1 && p.getDynamicProperty("ls:coolness") !== undefined) p.setDynamicProperty("ls:coolness", undefined);
}

export function bar(left) {
  const halves = Math.ceil(left * 20);
  let s = "";
  for (let i = 9; i >= 0; i--) s += i * 2 + 1 < halves ? FULL : i * 2 + 1 === halves ? HALF : EMPTY;
  return s;
}

/** The same for the phone, in two rows, or nothing while they are fresh. */
export function sweat(p) {
  const left = people.get(p.id)?.left ?? 1;
  if (left >= 1) return "";
  const s = bar(left);
  return `\n\n§f${s.slice(5)}\n${s.slice(0, 5)}`;
}
