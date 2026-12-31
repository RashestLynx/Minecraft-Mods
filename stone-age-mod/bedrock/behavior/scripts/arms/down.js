import { world, system, InputPermissionCategory, MolangVariableMap } from "@minecraft/server";
import { BODIES } from "./bodies.js";
import { say } from "./hands.js";

/**
 * Lying on the ground, tased or asleep. It keeps somebody where they are. Whoever lies
 * there can neither hit nor use anything, and everybody sees them fall, twitch and get up again.
 */
export const TASED = 80, ASLEEP = 600, REST = 100, BIG = 150;
const PINNED = "ls:pinned", WALK = InputPermissionCategory.Movement;
/** entity id -> { e, asleep, until, spot, turn } */
const lying = new Map();
const letGo = [];

const now = () => system.currentTick;
export const isPlayer = (e) => e.typeId === "minecraft:player";
const plays = (e) => !isPlayer(e) || e.getGameMode() === "Survival" || e.getGameMode() === "Adventure";
export const is = (e) => !!e && now() < (lying.get(e.id)?.until ?? 0);
export const big = (e) => !isPlayer(e) && (e.getComponent("minecraft:health")?.effectiveMax ?? 0) > BIG;
/** Not somebody who lies there already or has only just got up. */
export const can = (e) => !!e.getComponent("minecraft:health") && !big(e) && plays(e) && now() >= (lying.get(e.id)?.until ?? -REST) + REST;
/** What has to stop when somebody falls: a trigger that is held, for one. */
export const onFall = (run) => letGo.push(run);

/** Takes the legs from a player, or gives them back once nothing holds them any more. */
function walk(p) {
  const held = is(p), was = p.getDynamicProperty(PINNED);
  if (held === !!was) return;
  p.setDynamicProperty(PINNED, held || undefined);
  p.inputPermissions.setPermissionCategory(WALK, !held);
}

export function drop(e, asleep) {
  if (!can(e)) return false;
  const long = asleep ? ASLEEP : TASED, kinds = BODIES[e.typeId.replace("minecraft:", "")];
  lying.set(e.id, { e, asleep, until: now() + long, spot: { ...e.location }, turn: e.getRotation().y });
  if (isPlayer(e)) {
    for (const run of letGo) run(e);
    walk(e);
    say(e, "§eYou are down!");
    try {
      // So that they see themselves lie there.
      e.camera.setCamera("minecraft:third_person");
    } catch (x) {
      // Not without a screen.
    }
  } else e.addEffect("slowness", long, { amplifier: 9, showParticles: false });
  const shape = kinds?.[e.hasComponent("minecraft:is_baby") ? 1 : 0] ?? kinds?.[0];
  // The game forgets animations when the camera changes, so it comes after that.
  if (shape !== undefined) system.runTimeout(() => {
    if (e.isValid && is(e)) e.playAnimation(`animation.ls.down.${asleep ? "asleep" : "tased"}_${shape}`, { controller: "ls.down", blendOutTime: 0.4, ...(asleep ? { stopExpression: "q.hurt_time > 0" } : {}) });
  }, isPlayer(e) ? 2 : 1);
  return true;
}

function up(f) {
  f.until = Math.min(f.until, now());
  if (!f.e.isValid) return;
  if (!isPlayer(f.e)) return void f.e.removeEffect("slowness");
  walk(f.e);
  try {
    f.e.camera.clear();
  } catch (x) {
    // Not without a screen.
  }
}

/** Back to its place, if it got away from it. */
function keep(e, spot, turn) {
  const l = e.location;
  if (Math.abs(l.x - spot.x) > 0.15 || Math.abs(l.z - spot.z) > 0.15) e.teleport({ x: spot.x, y: l.y, z: spot.z });
  if (turn !== undefined) e.setRotation({ x: 0, y: turn });
}

export function tick() {
  const t = now();
  for (const [id, f] of lying) {
    if (!f.e.isValid) lying.delete(id);
    else if (t >= f.until) {
      if (!f.done) up(f);
      f.done = true;
      if (t > f.until + REST) lying.delete(id);
    } else {
      if (!isPlayer(f.e)) keep(f.e, f.spot, f.turn);
      if (!f.asleep && t % 5 === 0 && f.until - t > 14) spark(f.e, 3);
    }
  }
}

/** A spark wants to know where to fly, or else it is not seen. */
let way;
export function sparkAt(dim, at) {
  if (!way) (way = new MolangVariableMap()).setVector3("variable.direction", { x: 0.4, y: 0.6, z: 0.4 });
  dim.spawnParticle("minecraft:electric_spark_particle", at, way);
}

export function spark(e, n) {
  for (let i = 0; i < n; i++) {
    try {
      sparkAt(e.dimension, { x: e.location.x + Math.random() - 0.5, y: e.location.y + 0.2 + Math.random() * 0.3, z: e.location.z + Math.random() - 0.5 });
    } catch (x) {
      // Outside the loaded world.
    }
  }
}

export function start() {
  const { beforeEvents: B, afterEvents: A } = world;
  B.entityHurt.subscribe((e) => {
    if (is(e.damageSource.damagingEntity) && e.damageSource.damagingEntity.id !== e.hurtEntity.id) e.cancel = true;
  });
  // Pain wakes whoever sleeps.
  A.entityHurt.subscribe(({ hurtEntity: e }) => {
    const f = lying.get(e.id);
    if (f?.asleep && now() < f.until) up(f);
  });
  B.explosion.subscribe((e) => {
    if (is(e.source)) e.cancel = true;
  });
  const stop = (who) => (e) => {
    if (is(e[who])) e.cancel = true;
  };
  B.itemUse.subscribe(stop("source"));
  for (const k of ["playerBreakBlock", "playerInteractWithBlock", "playerInteractWithEntity"]) B[k].subscribe(stop("player"));
  // Whoever left while they were held comes back on free feet.
  A.playerSpawn.subscribe(({ player: p, initialSpawn }) => {
    if (!initialSpawn) lying.delete(p.id);
    walk(p);
  });
}
