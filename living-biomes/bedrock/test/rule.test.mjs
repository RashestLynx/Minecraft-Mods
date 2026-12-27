// The rule on its own, the same checks as the Java mod's RainSimTest: node --test bedrock/test/rule.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const source = readFileSync(new URL("../behavior/scripts/sim.js", import.meta.url), "utf8");
const { RainSim, key, newPatch, MAX } = await import("data:text/javascript," + encodeURIComponent(source));

/** A small seeded generator, so a failure can be repeated. */
function seeded(a) {
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/** Sea, then land with this height by cells inland. `hidden` cells of land at the coast are known but not simulated. */
function run(land, steps, height, { sea = 40, hidden = 0, rows = 24 } = {}) {
  const sim = new RainSim(seeded(1)), active = [];
  for (let cx = 0; cx < (sea + land) / 4; cx++) for (let cz = 0; cz < rows; cz++) {
    const p = newPatch();
    for (let i = 0; i < 16; i++) {
      const inland = cx * 4 + (i & 3) - sea;
      p.height[i] = inland < 0 ? 62 : height(inland);
      if (inland < 0) p.water |= 1 << i;
    }
    sim.patches.set(key(cx, cz), p);
    if (cx * 4 >= (hidden ? sea + hidden : 0)) active.push(key(cx, cz));
  }
  const terrain = (k) => sim.patches.get(k) ?? newPatch();
  for (let s = 0; s < steps; s++) {
    if (s % 40 === 0) sim.setActive(active, terrain);
    sim.step(() => {});
  }
  const means = () => Array.from({ length: land }, (_, x) => {
    let sum = 0;
    for (let z = 0; z < rows * 4; z++) sum += sim.moistureAt(sea + x, z);
    return sum / (rows * 4);
  });
  const live = means();
  for (const k of active) assert(sim.catchUp(k, terrain));
  const caught = means();
  const show = (m) => m.filter((_, i) => i % 5 === 0).map((v) => v.toFixed(1)).join(" ");
  console.log(`${sim.clouds.length} clouds\n  live      ${show(live)}\n  caught up ${show(caught)}`);
  return { live, caught, clouds: sim.clouds };
}
const flat = () => 66, ridge = (x) => (x < 20 || x > 50 ? 66 : 166 - Math.trunc((Math.abs(x - 35) * 100) / 16));
const difference = (a, b, from = 0) => a.slice(from).reduce((s, v, i) => s + Math.abs(v - b[i + from]), 0) / (a.length - from);

test("flat land grades from jungle to bare rock", () => {
  const { live, caught } = run(140, 12000, flat);
  assert(live[5] > 6.5 && live[35] > 2 && live[35] < 6.5 && live[130] < 0.7);
  assert(difference(live, caught) < 0.8, "land nobody watched matches");
});
test("sand arrives first", () => {
  const { live } = run(140, 300, flat);
  assert(live[3] > 0.7 && live[60] < 0.5);
});
test("early land nobody watched matches too", () => {
  const { live, caught } = run(140, 1200, flat);
  assert(difference(live, caught) < 0.8);
});
test("mountains cast a rain shadow", () => {
  const { live, caught } = run(80, 12000, ridge);
  assert(live[15] > 6 && live[60] < 1.6);
  assert(caught[15] > 5 && caught[60] < 1.6);
});
test("rain still arrives when the sea is out of sight", () => {
  const whole = run(100, 12000, flat), inland = run(100, 12000, flat, { hidden: 24 });
  assert(difference(whole.live, inland.live, 24) < 0.8);
});
test("no cloud carries more than eight drops", () => {
  assert(run(60, 500, flat).clouds.every((c) => c.level >= 0 && c.level <= MAX));
});
