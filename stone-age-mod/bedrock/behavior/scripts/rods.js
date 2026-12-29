import * as W from "./world.js";
import { players } from "./engine.js";
import * as Goals from "./goals.js";

/** Lightning rods draw our lightning as they draw the game's own, and what they catch starts no wildfire. */
/** Blocks around a rod that are safe, and how far above or below the spot it may stand. */
export const REACH = 64;
const TALL = 32;
const ROD = /lightning_rod$/;

/** The nearest rod under the open sky, or nothing. */
export function near(x, z) {
  const g = W.col(x, z).g;
  if (g === W.NONE) return undefined;
  let best, far = REACH;
  for (let cx = (x - REACH) >> 4; cx <= (x + REACH) >> 4; cx++)
    for (let cz = (z - REACH) >> 4; cz <= (z + REACH) >> 4; cz++)
      for (const at of W.rodsIn(cx * 16, g - TALL, cz * 16, cx * 16 + 15, g + TALL, cz * 16 + 15)) {
        const d = Math.hypot(at.x - x, at.z - z);
        if (d <= far && W.col(at.x, at.z).g === at.y + 1) {
          far = d;
          best = { x: at.x, z: at.z };
        }
      }
  return best;
}

/** Did this bolt hit a rod? */
export function caught({ x, y, z }) {
  const a = Math.floor(x), b = Math.floor(y), c = Math.floor(z);
  if (!ROD.test(W.typeAt(a, b, c)) && !ROD.test(W.typeAt(a, b - 1, c))) return false;
  for (const p of players()) if (Math.hypot(p.location.x - x, p.location.y - y, p.location.z - z) < REACH) Goals.reach(p, "lightning_rod");
  return true;
}
