import { world, system } from "@minecraft/server";
import { breeze } from "../weather.js";
import * as Store from "./store.js";
import * as Work from "./work.js";
import * as Smith from "./smith.js";
import * as Machines from "./machines.js";
import * as Cellar from "./cellar.js";
import "./home.js";
import * as Field from "./field.js";
import * as Gear from "./gear.js";
import * as Wilds from "./wilds.js";
import * as Self from "./self.js";
import * as Deep from "./deep.js";
import * as Story from "./story.js";
import * as Land from "./land.js";
import * as Chisel from "./chisel.js";
import { setDown } from "../furniture/storage.js";
import { now } from "../clock.js";

/** Everything that came over from Flintfall. */
export function register(blocks) {
  const does = {
    ...Field.does,
    cheese: { onRandomTick: ({ block }) => Math.random() < 1 / 6 && Cellar.ripen(block) },
    skep: { onRandomTick: ({ block }) => Math.random() < 1 / 5 && Cellar.bees(block) },
  };
  for (const id of ["thing", "crop", "berry", "leaves", "cheese", "skep", "sapling", "slab"]) blocks.registerCustomComponent(`flintfall:${id}`, does[id] ?? {});
  Machines.weather(() => (now.clock ? 0.2 + 0.85 * breeze(now.clock, system.currentTick, now.clock.rain) : 0.5));
}

export function tick() {
  Store.tick();
  for (const part of [Field, Gear, Wilds, Self, Deep, Story, Land]) part.tick();
  if (system.currentTick % 1200 === 41) Field.save();
  if (system.currentTick % 20 === 7) for (const p of world.getAllPlayers()) if (p.isValid) Smith.pockets(p);
}

/** A click on a block, before the game does anything with it. Whether it was ours. */
export function used(e) {
  Cellar.holding(e.player, e.itemStack);
  Chisel.holding(e.player, e.itemStack);
  if (Chisel.used(e)) return true;
  if (Store.clicked(e)) return true;
  if (Field.used(e) || Gear.used(e)) return true;
  if (e.itemStack?.typeId === "flintfall:linen_sack" && e.blockFace === "Up" && e.block.above()?.isAir) {
    const { player, block } = e, dim = block.dimension, pos = { x: block.x, y: block.y + 1, z: block.z };
    if (e.isFirstEvent !== false) system.run(() => player.isValid && setDown(player, dim, pos));
    return true;
  }
  if (!Work.begins(e)) return false;
  if (e.isFirstEvent === false) return true;
  const { player, block } = e, dim = block.dimension, pos = { x: block.x, y: block.y + 1, z: block.z };
  system.run(() => player.isValid && Work.begin(dim, pos, player));
  return true;
}
export function usedItem(player, item) {
  Chisel.usedItem(player, item);
  if (item && /jug$|watering_can$/.test(item.typeId)) system.run(() => player.isValid && Cellar.scoop(player, Store.held(player)));
  if (item?.typeId === "flintfall:crock") system.run(() => player.isValid && Store.held(player)?.typeId === item.typeId && Work.crock(player, Store.held(player)));
}
/** A bowl from the pot fills as much as what went into it. */
export function ate(player, item) {
  Cellar.drank(player, item?.typeId);
  Self.ate(player, item);
  Gear.done(player, item);
  if (item?.typeId === "flintfall:chrono_gear") Self.chrono(player);
  const m = item?.typeId === "flintfall:meal" && item.getDynamicProperty("ff:meal");
  if (!m) return;
  const [food, sat] = JSON.parse(m), base = item.getComponent("minecraft:food")?.nutrition ?? 0, h = player.getComponent("minecraft:player.hunger"), t = player.getComponent("minecraft:player.saturation");
  const now = Math.max(0, Math.min(20, (h?.currentValue ?? 0) + food - base));
  h?.setCurrentValue(now);
  t?.setCurrentValue(Math.min(now, t.currentValue + sat));
}
world.afterEvents.playerPlaceBlock.subscribe(({ player, block }) => {
  if (!block.isValid) return;
  Store.placed(block);
  Cellar.placed(player, block);
  Chisel.placed(player, block);
  Field.placed(block);
  Gear.check(block);
});
world.beforeEvents.playerInteractWithEntity.subscribe((e) => {
  if (e.target.typeId !== "minecraft:cow" || e.itemStack?.typeId !== "flintfall:jug" || e.target.hasComponent("minecraft:is_baby")) return;
  e.cancel = true;
  const { player, target } = e;
  system.run(() => player.isValid && Cellar.milk(player, target));
});
export function broken(block, player, was, tool) {
  Store.broken(block, player);
  if (!player || !was) return;
  Field.broken(player, block, was, tool);
  Self.broken(player, block, was.type.id);
  Gear.around(block);
}
export function loaded(e) {
  if (!e.typeId.startsWith("flintfall:")) return;
  Store.stray(e);
  if (e.isValid) Gear.loaded(e);
}
export function save() {
  Store.save();
  Field.save();
}
export const spawned = Self.spawned;
export function started(p, item) {
  Gear.started(p, item);
  Gear.raise(p, item);
}
export function released(p, item) {
  Gear.lower(p);
  Gear.released(p, item);
}
export function hurt(e) {
  if (Gear.guards(e)) return;
  Story.hurt(e);
  Self.hurt(e);
}
world.afterEvents.projectileHitEntity.subscribe((e) => {
  const target = e.getEntityHit()?.entity;
  if (!target?.isValid || !e.projectile) return;
  Gear.struck(e, target);
  Story.struck(e, target);
});
world.afterEvents.projectileHitBlock.subscribe((e) => e.projectile?.isValid && Gear.landed(e));
world.afterEvents.entitySpawn.subscribe(({ entity, cause }) => {
  if (!entity.isValid) return;
  Gear.shot(entity);
  if (entity.isValid) Wilds.spawned(entity, cause);
});
world.afterEvents.entityDie.subscribe(({ deadEntity, damageSource }) => {
  if (!deadEntity?.isValid) return;
  Gear.died(deadEntity, damageSource);
  Self.died(deadEntity, damageSource);
  Story.died(deadEntity);
});
world.beforeEvents.playerLeave.subscribe(({ player }) => (Wilds.left(player.id), Gear.lower(player)));
world.afterEvents.itemStopUse.subscribe(({ source }) => Gear.lower(source));
