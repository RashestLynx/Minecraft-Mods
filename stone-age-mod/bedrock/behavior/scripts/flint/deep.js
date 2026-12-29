import { world, system } from "@minecraft/server";
import { config } from "../config.js";
import { define, say, tell, held, use, give, stack, F, count, heap, pack, unpack, lying, place, siteAt, T } from "./store.js";
import { COOK } from "./words.js";
import { spark, smoke } from "./work.js";
import { DIR, YAW, facing } from "./machines.js";
import * as Wilds from "./wilds.js";
import { role } from "./self.js";

/** Rifts that open at night, gates that lead far away, and the clay oven. */

// ---------------------------------------------------------------- rifts

const RIFT = "flintfall:rift", BORN = "flintfall:born";
export function openRift(p) {
  const dim = p.dimension, at = p.location;
  if (dim.getEntities({ type: RIFT, location: at, maxDistance: 80 }).length >= 2 || Wilds.warded(at)) return undefined;
  for (let i = 0; i < 10; i++) {
    const a = Math.random() * Math.PI * 2, r = 24 + Math.random() * 24, x = Math.floor(at.x + Math.cos(a) * r), z = Math.floor(at.z + Math.sin(a) * r), y = Wilds.top(dim, x, z);
    if (y === undefined) continue;
    try {
      if (lamp(dim, { x, y, z }) > 3) continue;
      const e = dim.spawnEntity(RIFT, { x: x + 0.5, y: y + 0.4, z: z + 0.5 });
      e.setDynamicProperty(BORN, world.getAbsoluteTime());
      return e;
    } catch (e) {}
  }
  return undefined;
}
/** Light that is not the sky's. */
const lamp = (dim, at) => {
  const all = dim.getLightLevel(at), sky = dim.getSkyLightLevel?.(at) ?? 0;
  return sky && !Wilds.dark() ? 0 : all > (Wilds.dark() ? 5 : 15) ? all : 0;
};
export function tick() {
  const t = system.currentTick;
  if (t % 1200 === 600 && config.rifts && Wilds.dark() && !Wilds.peaceful() && !Wilds.state().calm && !Wilds.early(3)) for (const p of Wilds.people()) if (Math.random() < 0.25 && !/Spectator/.test(p.getGameMode())) openRift(p);
  if (t % 40 !== 17) return;
  for (const e of Wilds.land().getEntities({ type: RIFT })) {
    const at = e.location;
    let bright = 0;
    try { bright = lamp(e.dimension, at); } catch (x) { continue; }
    if (bright > 9 || Wilds.peaceful() || world.getAbsoluteTime() - (e.getDynamicProperty(BORN) ?? 0) > 24000) {
      e.remove();
      continue;
    }
    if (t % 80 === 17) e.dimension.playSound("portal.portal", at, { volume: 0.3, pitch: 0.4 });
    if (t % 480 !== 17 || !Wilds.dark() || !e.dimension.getPlayers({ location: at, maxDistance: 40 }).length || e.dimension.getEntities({ type: "flintfall:rustwalker", location: at, maxDistance: 25 }).length >= 4) continue;
    const x = Math.floor(at.x + Math.random() * 9 - 4), z = Math.floor(at.z + Math.random() * 9 - 4), y = Wilds.top(e.dimension, x, z);
    if (y !== undefined && Math.abs(y - at.y) < 8) e.dimension.spawnEntity(Math.random() < 1 / 3 ? "flintfall:rust_slinger" : "flintfall:rustwalker", { x: x + 0.5, y, z: z + 0.5 });
  }
}

// ---------------------------------------------------------------- waygates

const going = new Set();
define("waygate", {
  floor: false,
  placed: true,
  fresh: () => ({ plates: 0, gears: 0 }),
  click(s, p, h) {
    const d = s.d, need = role(p) === "tinkerer" ? 2 : 3;
    if (s.state("lit")) return void travel(s, p).catch((e) => console.warn(`Stone Age Mod: ${e} ${e.stack}`));
    if (d.plates < 2 && h?.typeId === "flintfall:iron_plate") {
      d.plates++;
      use(p);
      s.sound("random.anvil_use");
    } else if (d.gears < need && h?.typeId === "flintfall:chrono_gear") {
      d.gears++;
      use(p);
      s.sound("chime.amethyst_block", 0.8);
    }
    s.save();
    if (d.plates >= 2 && d.gears >= need) {
      s.set("lit", true);
      s.sound("beacon.activate");
      say(p, "gate_ready");
    } else say(p, "gate_needs", 2 - d.plates, Math.max(0, need - d.gears));
  },
  every: 40,
  tick(s) {
    if (s.state("lit")) for (let i = 0; i < 4; i++) s.puff("minecraft:basic_portal_particle", [Math.random(), 1.2, Math.random()]);
  },
});
/** Waits until the land there is awake. */
async function reach(dim, x, z, run) {
  const id = `ff_gate_${Math.abs(x)}_${Math.abs(z)}`, at = (y) => ({ x, y, z });
  await world.tickingAreaManager.createTickingArea(id, { dimension: dim, from: { x: x - 2, y: 0, z: z - 2 }, to: { x: x + 2, y: 0, z: z + 2 } });
  try {
    for (let i = 0; i < 40; i++) {
      let there = false;
      try { there = !!dim.getTopmostBlock({ x, z }); } catch (e) {}
      if (there) break;
      await system.waitTicks(5);
    }
    return await run(at);
  } finally {
    world.tickingAreaManager.removeTickingArea(id);
  }
}
export async function travel(s, p) {
  if (going.has(p.id)) return;
  going.add(p.id);
  try {
    const dim = s.dim, tries = s.d.link ? [[s.d.link[0], s.d.link[2]]] : [];
    while (tries.length < 6) {
      const a = Math.random() * Math.PI * 2, r = 900 + Math.random() * 1600;
      tries.push([Math.floor(s.x + Math.cos(a) * r), Math.floor(s.z + Math.sin(a) * r)]);
    }
    tell(p, "The waygate reaches out...");
    for (const [x, z] of tries) {
      const to = await reach(dim, x, z, () => {
        const old = s.d.link;
        if (old && old[0] === x && old[2] === z && dim.getBlock({ x, y: old[1], z })?.typeId === "flintfall:waygate") return old;
        const y = Wilds.top(dim, x, z);
        return y === undefined ? undefined : arrive(s, x, y, z);
      });
      if (!to || !p.isValid) continue;
      s.d.link = to;
      s.save();
      s.sound("mob.endermen.portal", 0.6);
      p.teleport({ x: x + 0.5, y: to[1] + 1.05, z: z + 0.5 }, { dimension: dim });
      dim.playSound("mob.endermen.portal", { x, y: to[1], z }, { pitch: 0.6 });
      return to;
    }
    say(p, "gate_lost");
  } finally {
    going.delete(p.id);
  }
}
/** Builds the other end. */
function arrive(s, x, y, z) {
  for (let a = -1; a <= 1; a++) for (let c = -1; c <= 1; c++) {
    s.dim.setBlockType({ x: x + a, y: y - 1, z: z + c }, "minecraft:stone_bricks");
    for (let b = 0; b < 4; b++) s.dim.setBlockType({ x: x + a, y: y + b, z: z + c }, "minecraft:air");
  }
  const o = place(s.dim, { x, y, z }, "waygate", { "flintfall:lit": true });
  Object.assign(o.d, { plates: 2, gears: 3, link: [s.x, s.y, s.z] });
  o.save();
  return [x, y, z];
}

// ---------------------------------------------------------------- the clay oven

const bakes = (id) => (id === "flintfall:water_jug" ? undefined : COOK[id]);
/** Bakes four things at once, twice as fast as a firepit, and holds its heat after the fire is out. */
define("clay_oven", {
  floor: false,
  fresh: () => ({ items: [null, null, null, null], time: [0, 0, 0, 0], burn: 0, wood: 0, heat: 0 }),
  every: 10,
  click(s, p, h) {
    const d = s.d, id = h?.typeId, lit = s.state("lit"), i = d.items.indexOf(null);
    if (id === F("firewood") && d.wood < 8) {
      const n = Math.min(h.amount, 8 - d.wood);
      d.wood += n;
      use(p, n);
      s.sound("dig.wood");
    } else if (id && !lit && d.wood > 0 && spark(p, s)) s.set("lit", true);
    else if (bakes(id) && i >= 0) {
      d.items[i] = { ...pack(h), n: 1 };
      d.time[i] = 0;
      use(p);
    } else if (!h) {
      const k = d.items.findLastIndex(Boolean);
      if (k >= 0) {
        const o = d.items[k];
        d.items[k] = null;
        for (const one of heap(o)) give(p, one);
      }
    }
    s.sync();
    say(p, "oven", Math.floor(20 + d.heat), d.wood);
  },
  tick(s, dt) {
    const d = s.d;
    if (s.state("lit")) {
      d.heat = Math.min(300, d.heat + dt / 2);
      smoke(s, 1.05);
      if ((d.burn -= dt) <= 0) {
        if (d.wood > 0) {
          d.wood--;
          d.burn = 600;
        } else s.set("lit", false);
      }
    } else if (!d.heat) return;
    else d.heat = Math.max(0, d.heat - 0.06 * dt);
    s.save();
    if (d.heat <= 130) return;
    d.items.forEach((o, i) => {
      const to = o && bakes(o.i);
      if (!to || (d.time[i] += dt) < 250) return;
      d.items[i] = { i: F(to[0]), n: to[2] ?? 1 };
      d.time[i] = 0;
      s.sound("random.fizz", 1.6);
      s.sync();
    });
  },
  drops: (s) => [...s.d.items.filter(Boolean).flatMap((o) => heap(o)), ...count("firewood", s.d.wood)],
  shows(s) {
    const b = s.block, f = DIR[facing(b)];
    return s.d.items.flatMap((o, i) => (o ? [lying(o.i, [0.5 + f[0] * 0.2 + f[2] * (i % 2 ? 0.17 : -0.17), 0.34, 0.5 + f[2] * 0.2 + f[0] * (i % 2 ? 0.17 : -0.17)], { size: 0.28, yaw: YAW[facing(b)] })] : []));
  },
});
