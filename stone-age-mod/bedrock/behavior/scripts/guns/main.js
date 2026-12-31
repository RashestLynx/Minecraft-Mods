import { world, system, ItemStack, EquipmentSlot, EntityDamageCause } from "@minecraft/server";
import { ActionFormData } from "@minecraft/server-ui";
import { open } from "../metals/handbook.js";
import { GUNS, PLACES, NAMES, CODE, HOW, CHAPTERS } from "./table.js";
import { CHAPTERS as ARMS } from "../arms/table.js";
import { draw as take, owns } from "../arms/hands.js";
import { bullet } from "../arms/gear.js";

/** Use it to shoot, hold on for the ones that keep going. An empty one loads itself, a punch in the air loads it early. */
const HAND = EquipmentSlot.Mainhand, ID = "ls:gun", ON = "ls:on";
/** What everybody does with the gun in their hand. */
const hands = new Map();
/** How many shots are in a gun, by its own name. Kept with the world, so that no shot has to change the item. */
const loaded = new Map();
/** Damage that waits until the last hit has worn off, by whom it hits. */
const waiting = new Map();

const kindOf = (item) => item && GUNS[item.typeId];
/** No gun, but the table puts a sight on it, too. */
const SIGHTS = ["red_dot_sight", "scope", "long_range_scope"], CROSSBOW = { "ls:tactical_crossbow": SIGHTS, "ls:tactical_crossbow_full": SIGHTS };
const fits = (item) => kindOf(item)?.fits ?? CROSSBOW[item?.typeId];
const holds = (p) => p.getComponent("minecraft:equippable")?.getEquipment(HAND);
const free = (p) => p.getGameMode() === "Creative";
const say = (p, text) => p.onScreenDisplay.setActionBar(text);
const add = (a, v, n) => ({ x: a.x + v.x * n, y: a.y + v.y * n, z: a.z + v.z * n });

export function on(gun) {
  try {
    return JSON.parse(gun.getDynamicProperty(ON) ?? "{}");
  } catch (e) {
    return {};
  }
}

/** How many shots fit in, with the magazine that is on. */
export function shots(kind, has) {
  const m = has.magazine;
  return m === "drum_magazine" ? Math.floor((kind.shots * 5) / 2) : m === "extended_magazine" ? Math.floor((kind.shots * 3) / 2) : kind.shots;
}

export function inside(id) {
  if (!loaded.has(id)) loaded.set(id, world.getDynamicProperty("ls:shots_" + id) ?? 0);
  return loaded.get(id);
}

export function fill(id, n) {
  loaded.set(id, n);
  world.setDynamicProperty("ls:shots_" + id, n || undefined);
}

/** Writes down what is on a gun. */
export function dress(gun, has) {
  const kind = GUNS[gun.typeId];
  gun.setDynamicProperty(ON, JSON.stringify(has));
  if (!kind) {
    gun.setLore(Object.values(has).map((a) => `§r§a+ ${NAMES[a]}`));
    return gun;
  }
  gun.setLore([`§r§7${kind.damage} damage, ${kind.shots === 1 ? Math.round(60 / (kind.reload + 1)) : Math.round(kind.rate * 60)} shots a minute`, `§r§7Holds ${shots(kind, has)} ${NAMES[kind.ammo]}s`, ...Object.values(has).map((a) => `§r§a+ ${NAMES[a]}`)]);
  return gun;
}

/** The gun in somebody's hand and what they do with it. */
function look(p) {
  const gun = holds(p), kind = kindOf(gun);
  if (!kind) return void hands.delete(p.id);
  let id = gun.getDynamicProperty(ID);
  if (!id) {
    id = Date.now().toString(36) + Math.floor(Math.random() * 1296).toString(36);
    gun.setDynamicProperty(ID, id);
    p.getComponent("minecraft:equippable").setEquipment(HAND, dress(gun, on(gun)));
  }
  let h = hands.get(p.id);
  if (h?.id !== id) hands.set(p.id, (h = { id, next: 0 }));
  return Object.assign(h, { kind, has: on(gun), type: gun.typeId });
}

/** What is on a gun as one number, for its picture in the hand. */
export const parts = (has) => Object.values(has).reduce((n, a) => n + CODE[a], 0);

/**
 * Holds the gun up, and shows everybody what is on it. A held picture sees nothing of its own item, only a few values of
 * whoever holds it. The game forgets this animation when the camera changes, ignores it under a name it knows and keeps to
 * the first thing it was told under a name. So it is said again and again under two names, new ones for every change, and
 * only one of them holds the gun: the others end at once, unless that one is gone or older.
 */
export function pose(p, h) {
  const n = parts(h.has), now = system.currentTick;
  if (h.shown !== n) Object.assign(h, { shown: n, since: now % 1000000, again: 0 });
  if (now < h.again) return;
  h.again = now + 8;
  h.turn = !h.turn;
  const side = h.turn ? 1 : 2, id = `${h.since}.${side === 1 ? "25" : "5"}`;
  p.playAnimation(`animation.ls.gun.aim_${h.kind.two ? "two" : "one"}_${side}`, {
    controller: `ls_gun_${h.since}_${side}`,
    blendOutTime: 0,
    stopExpression: `t.own = v.ls_own ?? 0; t.over = !q.is_item_name_any('slot.weapon.mainhand', '${h.type}') || !(t.own == ${id} || t.own < ${h.since}.0 || q.life_time - (v.ls_beat ?? 0) > 0.15); t.over = t.over ? 1 : 0; v.ls_beat = t.over ? (v.ls_beat ?? 0) : q.life_time; v.ls_own = t.over ? (t.own == ${id} ? 0 : t.own) : ${id}; v.ls_side = t.over ? (v.ls_side ?? 0) : ${side}; v.tp_melee_spear_use_attachable_rotation_z = t.over ? v.tp_melee_spear_use_attachable_rotation_z : ${n}; return t.over;`,
  });
}

const count = (p, h) => say(p, `${NAMES[h.type]}  ${inside(h.id)} / ${shots(h.kind, h.has)}`);

/** How many times bigger things look: 1 without a scope or while not sneaking. */
const zoom = (p, h) => (!h || !p.isSneaking ? 1 : h.has.sight === "long_range_scope" ? 8 : h.has.sight === "scope" ? 3 : 1);

/** Degrees a shot may stray. */
export function spread(p, h) {
  let d = h.kind.spread;
  const low = p.isSneaking;
  if (h.has.sight === "red_dot_sight") d *= 0.7;
  if (h.has.under === "laser_sight" && !low) d *= 0.5;
  if (low) d *= h.has.under === "bipod" ? 0.15 : zoom(p, h) > 1 ? 0.3 : 0.6;
  // Holding on pulls the gun around, which is what helps against it here.
  if (h.kind.auto) d *= 1 + Math.min(1, (h.burst ?? 0) / 12) * (h.kind.kick / 0.6) * (h.has.muzzle === "compensator" ? 0.5 : 1) * (h.has.under === "foregrip" ? 0.67 : 1);
  return p.isSprinting ? d * 1.6 : d;
}

const bell = () => Math.sqrt(-2 * Math.log(1 - Math.random())) * Math.cos(2 * Math.PI * Math.random());

function hurt(p, target, damage) {
  const w = waiting.get(target.id);
  if (w) return void (w.damage += damage);
  try {
    target.applyDamage(damage, { cause: EntityDamageCause.entityAttack, damagingEntity: p });
  } catch (e) {
    return;
  }
  // The game shrugs off hits that come right after another. Every shot counts here, however fast they come.
  const next = { damage: 0 };
  waiting.set(target.id, next);
  system.runTimeout(() => {
    waiting.delete(target.id);
    if (next.damage && p.isValid && target.isValid) hurt(p, target, next.damage);
  }, 10);
}

export function shoot(p, h) {
  const k = h.kind, eye = p.getHeadLocation(), look = p.getViewDirection(), dim = p.dimension, quiet = h.has.muzzle === "suppressor";
  fill(h.id, inside(h.id) - 1);
  // The fastest ones fire more than once in a tick. That is one bang.
  const first = h.last !== system.currentTick;
  if (first) dim.playSound(`ls.gun.${quiet ? "suppressed" : k.sound}`, eye, { volume: quiet ? 0.6 : 3, pitch: k.pitch * (0.97 + Math.random() * 0.06) });
  const side = Math.hypot(look.x, look.z) || 1, end = add(add(eye, look, 1.3), { x: -look.z / side, y: -0.8, z: look.x / side }, 0.25), hits = new Map(), stray = Math.tan((spread(p, h) * Math.PI) / 180) / 2;
  h.burst = (h.burst ?? 0) + 1;
  // Begun again every tick it would never get to be seen.
  if (system.currentTick - (h.fired ?? 0) > 1) p.playAnimation("animation.ls.gun.fired_" + (k.kick < 0.9 ? "light" : k.kick < 1.6 ? "hard" : "heavy"), { controller: "ls.shot", blendOutTime: 0 });
  if (system.currentTick - (h.fired ?? 0) > 1) h.fired = system.currentTick;
  h.last = system.currentTick;
  try {
    if (!quiet && k.kick > 1.45) dim.spawnParticle("minecraft:basic_smoke_particle", end);
  } catch (e) {
    /* outside the loaded world */
  }
  for (let i = 0; i < k.pellets; i++) {
    const v = { x: look.x + bell() * stray, y: look.y + bell() * stray, z: look.z + bell() * stray }, n = Math.hypot(v.x, v.y, v.z), way = { x: v.x / n, y: v.y / n, z: v.z / n };
    const wall = dim.getBlockFromRay(eye, way, { maxDistance: k.range, includePassableBlocks: false, includeLiquidBlocks: false });
    const stop = wall && { x: wall.block.x + wall.faceLocation.x, y: wall.block.y + wall.faceLocation.y, z: wall.block.z + wall.faceLocation.z };
    const far = stop ? Math.min(k.range, Math.hypot(stop.x - eye.x, stop.y - eye.y, stop.z - eye.z)) : k.range;
    const hit = dim.getEntitiesFromRay(eye, way, { maxDistance: Math.max(0.1, far) }).filter((e) => e.entity.id !== p.id && e.distance <= far && e.entity.getComponent("minecraft:health") && !(e.entity.typeId === "minecraft:player" && !world.gameRules.pvp)).sort((a, b) => a.distance - b.distance)[0];
    if (hit) hits.set(hit.entity, (hits.get(hit.entity) ?? 0) + k.damage / k.pellets);
    else if (stop) {
      try {
        dim.spawnParticle("minecraft:basic_smoke_particle", stop);
      } catch (e) {
        /* outside the loaded world */
      }
    }
  }
  for (const [e, damage] of hits) hurt(p, e, bullet(e, damage));
  count(p, h);
}

const bag = (p) => p.getComponent("minecraft:inventory").container;

function give(p, id, n) {
  for (; n > 0; n -= 64) {
    const left = bag(p).addItem(new ItemStack(id, Math.min(64, n)));
    if (left) p.dimension.spawnItem(left, p.location);
  }
}

/** Starts changing the magazine, if there is anything to put in. */
export function reload(p, h) {
  if (h.ready || inside(h.id) >= shots(h.kind, h.has)) return;
  const any = free(p) || owns(p, "ls:" + h.kind.ammo);
  p.dimension.playSound(`ls.gun.${any ? "reload" : "empty"}`, p.location, { volume: 0.7 });
  if (!any) {
    h.next = system.currentTick + 10;
    return say(p, `§cNeeds a ${NAMES[h.kind.ammo]}`);
  }
  h.ready = system.currentTick + Math.round(h.kind.reload * 20);
  say(p, "Reloading...");
}

function reloaded(p, h) {
  delete h.ready;
  const room = shots(h.kind, h.has) - inside(h.id);
  fill(h.id, inside(h.id) + (free(p) ? room : take(p, "ls:" + h.kind.ammo, room)));
  count(p, h);
}

/** Pressed: one shot, or the first of many. */
export function used(p, item) {
  if (item?.typeId === "ls:gun_handbook") return open(p, ["Gun Handbook", HOW, [...CHAPTERS, ...ARMS]]);
  if (!kindOf(item)) return;
  const h = look(p), now = system.currentTick;
  if (!h || h.ready || now < h.next) return;
  if (inside(h.id) <= 0) return reload(p, h);
  if (now - (h.last ?? 0) > 8) h.burst = 0;
  h.next = now + Math.max(1, 20 / h.kind.rate);
  shoot(p, h);
}

export function held(p, item) {
  const h = kindOf(item)?.auto && look(p);
  if (h) h.down = true;
}

export function letGo(p) {
  const h = hands.get(p.id);
  if (h) h.down = false;
}

/** A punch in the air changes the magazine. */
export function swung(p) {
  const h = hands.get(p.id);
  if (h && system.currentTick - (h.last ?? 0) > 10) reload(p, h);
}

/** With a bayonet it stabs. */
export function struck(p, target) {
  if (p?.typeId !== "minecraft:player" || !target?.isValid || hands.get(p.id)?.has.muzzle !== "bayonet") return;
  target.applyDamage(7, { cause: EntityDamageCause.entityAttack, damagingEntity: p });
}

const seen = new Map(), bows = new Map();
function aim(p, h) {
  const z = zoom(p, h);
  if ((seen.get(p.id) ?? 1) === z) return;
  seen.set(p.id, z);
  p.runCommand(z === 1 ? "camera @s fov_clear" : `camera @s fov_set ${z === 8 ? 30 : 40}`);
}

export function tick() {
  const now = system.currentTick;
  for (const p of world.getPlayers()) {
    let h = hands.get(p.id);
    if (now % 4 === 0 || h?.down || h?.ready) {
      const was = h;
      h = look(p);
      if (h && h !== was) count(p, h);
      else if (h && now % 40 === 0 && !h.ready) count(p, h);
    }
    // The sight of a crossbow, looked up now and then only.
    if (!h && (now % 4 === 0 || !bows.has(p.id))) bows.set(p.id, CROSSBOW[holds(p)?.typeId] ? { has: on(holds(p)) } : undefined);
    aim(p, h ?? bows.get(p.id));
    if (!h) continue;
    pose(p, h);
    if (h.ready && now >= h.ready) reloaded(p, h);
    if (!h.down) continue;
    for (let i = 0; i < 4 && !h.ready && now >= h.next; i++) {
      if (inside(h.id) <= 0) {
        reload(p, h);
        break;
      }
      h.next = Math.max(h.next, now - 1) + 20 / h.kind.rate;
      shoot(p, h);
    }
  }
}

/** With a gun in hand the table puts things on it and takes them off. */
export function atTable({ player, block, itemStack, isFirstEvent }) {
  if (block.typeId !== "ls:gunsmith_table" || !fits(itemStack)) return false;
  if (isFirstEvent !== false) system.run(() => player.isValid && bench(player));
  return true;
}

/** Puts one thing on, or with nothing to put on takes off what is in that place. What was there and the shots that no longer fit come back. */
export function change(p, place, a) {
  const bow = holds(p);
  if (CROSSBOW[bow?.typeId]) {
    const has = on(bow), old = has[place];
    if (a && (!SIGHTS.includes(a) || !take(p, "ls:" + a, 1))) return false;
    delete has[place];
    if (a) has[place] = a;
    p.getComponent("minecraft:equippable").setEquipment(HAND, dress(bow, has));
    if (old) give(p, "ls:" + old, 1);
    p.dimension.playSound("smithing_table.use", p.location, { volume: 0.6 });
    return true;
  }
  const h = look(p);
  if (!h || (a && (!h.kind.fits.includes(a) || !take(p, "ls:" + a, 1)))) return false;
  const old = h.has[place], has = { ...h.has };
  delete has[place];
  if (a) has[place] = a;
  const gun = holds(p), over = inside(h.id) - shots(h.kind, has);
  p.getComponent("minecraft:equippable").setEquipment(HAND, dress(gun, has));
  if (old) give(p, "ls:" + old, 1);
  if (over > 0) {
    fill(h.id, shots(h.kind, has));
    if (!free(p)) give(p, "ls:" + h.kind.ammo, over);
  }
  delete h.ready;
  p.dimension.playSound("smithing_table.use", p.location, { volume: 0.6 });
  look(p);
  return true;
}

async function bench(p) {
  const item = holds(p), h = CROSSBOW[item?.typeId] ? { kind: { fits: SIGHTS }, has: on(item), type: item.typeId } : look(p);
  if (!h) return;
  const mine = Object.entries(h.has), fit = h.kind.fits.filter((a) => h.has[PLACES[a]] !== a && owns(p, "ls:" + a)), f = new ActionFormData().title(NAMES[h.type] ?? "Tactical Crossbow");
  f.body(h.kind.fits.length ? `Fits: ${h.kind.fits.map((a) => NAMES[a]).join(", ")}\n\nMake them at this table with no gun in your hand.` : "Nothing goes on this one.");
  for (const a of fit) f.button(`Put on: ${NAMES[a]}`, `textures/items/guns/${a}`);
  for (const [, a] of mine) f.button(`Take off: ${NAMES[a]}`, `textures/items/guns/${a}`);
  f.button("Done");
  const { selection: i } = await f.show(p);
  if (i === undefined || i >= fit.length + mine.length || !p.isValid) return;
  if (i < fit.length ? change(p, PLACES[fit[i]], fit[i]) : change(p, mine[i - fit.length][0])) await bench(p);
}
