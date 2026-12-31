import { world, system, GameMode, MolangVariableMap } from "@minecraft/server";
import { FOES } from "./foelist.js";

/**
 * Enemies that are after somebody break the fence in their way once they cannot get any further. Several of them are faster,
 * for every one adds to the same damage. What they break drops, and with mobGriefing off they leave fences alone.
 */
const BREAKERS = new Set([..."zombie zombie_villager zombie_villager_v2 husk drowned vindicator pillager ravager".split(" ").map((n) => "minecraft:" + n), "ls:feral_brawler", "ls:feral_archer", "ls:feral_alpha", ...Object.keys(FOES)]);
const GATE = "ls:chain_link_fence_gate";
/** Ticks one of them needs for wood, for metal and stone, and for a palisade. */
export const WOOD = 100, METAL = 200, PALISADE = 300;
/** Ticks between two looks, for how long one has to stand still first, and how long damage stays when nobody goes on. */
const EVERY = 10, STILL = 1, HEALS = 100;

/** How long this keeps one of them busy. 0: it is no fence, or an open gate. */
export function holds(b) {
  const id = b?.typeId ?? "";
  if (id === "ls:palisade") return PALISADE;
  if (id === GATE) return b.permutation.getState("ls:open") ? 0 : METAL;
  if (id === "ls:chain_link_fence" || id === "minecraft:nether_brick_fence") return METAL;
  if (id.endsWith("fence_gate")) return b.permutation.getState("open_bit") ? 0 : WOOD;
  return id.endsWith("_fence") ? WOOD : 0;
}

/** The leaves of a gate swing away from whoever opens it. */
export function register(registry) {
  registry.registerCustomComponent("ls:gate", {
    onPlayerInteract({ player, block }) {
      const open = !block.permutation.getState("ls:open"), way = block.permutation.getState("minecraft:cardinal_direction");
      let now = block.permutation.withState("ls:open", open);
      if (open && player) {
        const l = player.location, c = block.center(), ns = way === "north" || way === "south";
        now = now.withState("minecraft:cardinal_direction", ns ? (l.z < c.z ? "south" : "north") : l.x < c.x ? "east" : "west");
      }
      block.setPermutation(now);
      block.dimension.playSound(open ? "open.iron_trapdoor" : "close.iron_trapdoor", block.center());
    },
  });
}

/** Where each of them was at the last look, and the damage by place. */
const was = new Map(), damage = new Map();

/** Who it is after. The game does not say, so it is the nearest one of those it hunts. Ferals leave villagers alone. */
function aim(e, people) {
  const far = e.hasTag("ls_raider") ? 48 : 20, l = e.location;
  let best, least = far * far;
  const look = (p) => {
    const d = (p.x - l.x) ** 2 + (p.z - l.z) ** 2;
    if (d < least && Math.abs(p.y - l.y) < 8) (best = p), (least = d);
  };
  people.forEach(look);
  if (!e.typeId.startsWith("ls:")) for (const v of e.dimension.getEntities({ location: l, maxDistance: far, families: ["villager"], closest: 1 })) look(v.location);
  return best;
}

/** The fence right in front of it, on the straight way there. */
function inTheWay(e, to) {
  const { x, y, z } = e.location, dx = to.x - x, dz = to.z - z, far = Math.hypot(dx, dz), reach = Math.min(far, e.typeId === "minecraft:ravager" ? 2.6 : 1.9);
  if (far < 0.1) return undefined;
  for (let d = 0.2; d <= reach; d += 0.2)
    for (let up = 0; up < 2; up++) {
      const b = e.dimension.getBlock({ x: x + (dx / far) * d, y: y + 0.2 + up, z: z + (dz / far) * d });
      if (holds(b)) return b;
    }
  return undefined;
}

function hit(e, b) {
  const key = `${b.dimension.id}|${b.x}|${b.y}|${b.z}`, need = holds(b), t = system.currentTick, c = damage.get(key) ?? { done: 0, told: 0 }, at = b.center();
  c.done += EVERY;
  c.last = t;
  damage.set(key, c);
  const metal = need === METAL;
  if (c.done < need) {
    if (t - c.told < 20) return;
    c.told = t;
    const flies = new MolangVariableMap();
    b.dimension.playSound(metal ? "mob.zombie.metal" : "mob.zombie.wood", at, { volume: 1.2 });
    for (let i = 0; i < 2 + (8 * c.done) / need; i++) {
      flies.setVector3("variable.direction", { x: Math.random() - 0.5, y: Math.random(), z: Math.random() - 0.5 });
      b.dimension.spawnParticle("minecraft:basic_crit_particle", { x: at.x + Math.random() - 0.5, y: at.y + Math.random() - 0.4, z: at.z + Math.random() - 0.5 }, flies);
    }
    return;
  }
  damage.delete(key);
  b.dimension.runCommand(`setblock ${b.x} ${b.y} ${b.z} air destroy`);
  b.dimension.playSound("mob.zombie.woodbreak", at, { volume: 1.2, pitch: metal ? 1.4 : 1 });
}

export function tick() {
  const t = system.currentTick;
  if (t % EVERY !== 3) return;
  for (const [k, c] of damage) if (t - c.last > HEALS) damage.delete(k);
  if (!world.gameRules.mobGriefing) return;
  const seen = new Set();
  for (const p of world.getAllPlayers()) {
    const people = p.dimension.getPlayers().filter((q) => ![GameMode.Creative, GameMode.Spectator].includes(q.getGameMode())).map((q) => q.location);
    for (const e of p.dimension.getEntities({ location: p.location, maxDistance: 48, families: ["monster"] })) {
      if (seen.has(e.id) || !BREAKERS.has(e.typeId)) continue;
      seen.add(e.id);
      try {
        const l = e.location, w = was.get(e.id), still = w && Math.hypot(l.x - w.x, l.z - w.z) < 0.4 ? w.still + 1 : 0;
        was.set(e.id, { x: l.x, z: l.z, still });
        if (still < STILL) continue;
        const to = aim(e, people), b = to && inTheWay(e, to);
        if (b) hit(e, b);
      } catch (err) {
        /* asleep, or gone */
      }
    }
  }
  for (const id of was.keys()) if (!seen.has(id)) was.delete(id);
}
