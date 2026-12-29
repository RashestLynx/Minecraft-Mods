import { system, InputButton, ButtonState } from "@minecraft/server";
import { WORDS, COLORS } from "./chutewords.js";
import { hands } from "./aircraft.js";
import * as Backpack from "./backpack.js";

/** A parachute on the backpack. Jumping while one falls opens it, sneaking lets go of it. */
const HIGH = 4, GLIDE = 0.4, SINK = 0.17;
/** player id -> whether the button was down before, and whether it is open. */
const all = new Map();
const text = (k, ...a) => WORDS[k].replace(/%s/g, () => String(a.shift()));
export const isOpen = (p) => !!all.get(p.id)?.open;
/** What is pressed; the tests press here. */
export const keys = {
  jump: (p) => p.inputInfo?.getButtonState(InputButton.Jump) === ButtonState.Pressed,
  sneak: (p) => p.isSneaking,
};

function high(p) {
  const { x, y, z } = p.location;
  for (const [dx, dz] of [[0, 0], [0.3, 0.3], [-0.3, 0.3], [0.3, -0.3], [-0.3, -0.3]])
    if (p.dimension.getBlockFromRay({ x: x + dx, y: y + 0.1, z: z + dz }, { x: 0, y: -1, z: 0 }, { maxDistance: HIGH, includeLiquidBlocks: true, includePassableBlocks: false })) return false;
  return true;
}
const falls = (p) => !p.isOnGround && !p.isInWater && !p.isFlying && !p.isSleeping && !p.isClimbing && !p.getComponent("minecraft:riding")?.entityRidingOn;

export function open(p) {
  const s = all.get(p.id) ?? {};
  all.set(p.id, Object.assign(s, { open: true, since: system.currentTick }));
  p.dimension.playSound("armor.equip_leather", p.location, { pitch: 0.6, volume: 1 });
  p.dimension.playSound("elytra.loop", p.location, { pitch: 1.4, volume: 0.25 });
  p.onScreenDisplay.setActionBar(text("open"));
}
function close(p, s) {
  s.open = false;
  p.removeEffect("slow_falling");
  p.dimension.playSound("armor.equip_leather", p.location, { pitch: 0.9 });
}

export function tick(players) {
  for (const p of players) {
    if (!p.isValid) continue;
    const color = Backpack.chuteOf(p), s = all.get(p.id) ?? {}, down = keys.jump(p);
    if (!color && !s.open) {
      all.delete(p.id);
      continue;
    }
    all.set(p.id, s);
    if (s.open) {
      if (!color || !falls(p) || keys.sneak(p)) close(p, s);
      else {
        if ((system.currentTick - s.since) % 10 === 0) p.addEffect("slow_falling", 30, { showParticles: false });
        glide(p);
      }
    } else if (down && !s.down && falls(p) && p.getVelocity().y < 0 && high(p)) open(p);
    s.down = down;
  }
  if (system.currentTick % 200 === 0) for (const id of all.keys()) if (!players.some((p) => p.isValid && p.id === id)) all.delete(id);
}

/** It drifts to where one looks, faster with the button for ahead. */
function glide(p) {
  const turn = (p.getRotation().y * Math.PI) / 180, v = p.getVelocity(), goes = GLIDE * (1 + 0.7 * Math.max(-0.8, Math.min(1, hands.of(p).ahead)));
  try {
    p.applyImpulse({ x: (-Math.sin(turn) * goes - v.x) * 0.1, y: v.y < -SINK ? (-SINK - v.y) * 0.4 : 0, z: (Math.cos(turn) * goes - v.z) * 0.1 });
  } catch (e) {
    /* without it one still sinks slowly, and steers with the feet */
  }
}

/** Using the parachute puts it on the backpack one wears, and a dye colors it. */
export function used(p, item) {
  const dye = /^minecraft:([a-z_]+)_dye$/.exec(item?.typeId)?.[1], color = COLORS.indexOf(dye) + 1;
  if (item?.typeId !== "ls:parachute" && !(color && Backpack.chuteOf(p))) return;
  system.run(() => {
    if (!p.isValid) return;
    const say = (...a) => p.onScreenDisplay.setActionBar(text(...a)), has = Backpack.chuteOf(p);
    if (!color) {
      if (!Backpack.wears(p)) return say("no_pack");
      if (has) return say("has");
    } else if (!has || has === color) return;
    const slot = p.getComponent("minecraft:equippable").getEquipmentSlot("Mainhand"), held = slot.getItem();
    if (held?.typeId !== item.typeId) return;
    if (p.getGameMode() !== "Creative") {
      if (held.amount > 1) slot.amount = held.amount - 1;
      else slot.setItem(undefined);
    }
    Backpack.setChute(p, color || 1);
    p.playSound("armor.equip_leather", { pitch: 1.2 });
    say(color ? "dyed" : "on", dye?.replace("_", " "));
  });
}
