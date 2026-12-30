import * as W from "./world.js";
import { warmthAt } from "./phone.js";
import { temperature } from "./moon.js";

/** Hangs on a wall. The red in it climbs and sinks with the seasons, the hour and the fires nearby; whoever touches it reads the degrees. */
export const THERMOMETER = "ls:thermometer";

const BEHIND = { north: [0, 1], south: [0, -1], west: [1, 0], east: [-1, 0] };

/** In °C. */
export function measure(block) {
  const { x, y, z } = block.location, d = block.dimension.id;
  if (d === "ls:moon") return temperature(block.dimension, block.location);
  if (d !== "minecraft:overworld") return d.endsWith("nether") ? 60 : -20;
  const at = { x: x + 0.5, y, z: z + 0.5 }, roof = W.roofOver({ x, y: y + 1, z });
  return warmthAt(at, roof);
}

export function register(registry) {
  registry.registerCustomComponent("ls:thermometer", {
    onTick({ block }) {
      // Without a wall behind it, it falls down.
      const [dx, dz] = BEHIND[block.permutation.getState("minecraft:block_face")] ?? [0, 0], wall = block.offset({ x: dx, y: 0, z: dz });
      if (wall && (dx || dz) && (wall.isAir || wall.isLiquid)) return void block.dimension.runCommand(`setblock ${block.x} ${block.y} ${block.z} air destroy`);
      const now = Math.min(12, Math.max(0, Math.round((measure(block) + 20) / 5)));
      if (block.permutation.getState("ls:heat") !== now) block.setPermutation(block.permutation.withState("ls:heat", now));
    },
    onPlayerInteract({ block, player }) {
      const t = measure(block);
      player?.onScreenDisplay.setActionBar(`It is ${Math.round(t * 1.8 + 32)}°F (${Math.round(t)}°C) here`);
    },
  });
}
