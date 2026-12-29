import { define, tell, use, swap, stack } from "./flint/store.js";
import { WORDS } from "./fuelwords.js";

/** Oil out of the ground, and what a refinery makes of it: gasoline for cars, jet fuel for what flies. */
export const EMPTY = "ls:fuel_can", CRUDE = "ls:crude_oil", GASOLINE = "ls:gasoline", JET = "ls:jet_fuel";
/** Ticks for a can of oil where there is plenty and elsewhere, for a can of fuel, and how long coal burns. */
export const RICH = 1200, POOR = 3600, COOKS = 600, COAL = 2400;
const HOLDS = 8, OILY = /desert|badlands|mesa|swamp|beach|ocean/;
const GROUND = /^minecraft:(grass_block|dirt|coarse_dirt|podzol|mycelium|rooted_dirt|mud|moss_block|(red_)?sand|(red_)?sandstone|gravel|clay|stone|deepslate|granite|diorite|andesite|tuff|dirt_with_roots|([a-z_]+_)?terracotta|hardened_clay)$/;
const text = (k, ...a) => WORDS[k].replace(/%s/g, () => String(a.shift()));
export const oily = (biome) => OILY.test(biome);
export const isFuel = (id) => id === GASOLINE || id === JET || id === CRUDE;
export const emptied = (p) => swap(p, stack(EMPTY));

function ground(s) {
  if (s.dim.id !== "minecraft:overworld") return "dry";
  const low = s.block?.below();
  if (!low || !GROUND.test(low.typeId)) return "ground";
  let biome = "";
  try { biome = s.dim.getBiome(s.pos).id; } catch (e) {}
  return oily(biome) ? "rich" : "poor";
}
const turn = (s, k, v) => {
  const b = s.block;
  if (b && b.permutation.getState(k) !== v) b.setPermutation(b.permutation.withState(k, v));
};

define("ls:oil_pump", {
  fresh: () => ({ oil: 0, time: 0 }),
  placed: true,
  floor: false,
  every: 10,
  click(s, p, h) {
    const d = s.d;
    if (h?.typeId === EMPTY && d.oil > 0) {
      swap(p, stack(CRUDE));
      d.oil--;
      s.save();
      s.sound("bucket.fill_water", 0.7);
    }
    tell(p, text(ground(s), d.oil, HOLDS));
  },
  tick(s, dt) {
    const d = s.d, on = d.oil < HOLDS ? ground(s) : "", works = on === "rich" || on === "poor";
    d.step = ((d.step ?? 0) + 1) % 4;
    turn(s, "ls:nod", works ? [1, 0, 2, 0][d.step] : 0);
    if (!works) return;
    s.save();
    if (!d.step) s.sound("tile.piston.out", 0.6, 0.12);
    if ((d.time += dt) < (on === "rich" ? RICH : POOR)) return;
    d.time = 0;
    d.oil++;
    s.sound("block.honey_block.slide", 0.6, 0.6);
  },
});

define("ls:refinery", {
  fresh: () => ({ crude: 0, gasoline: 0, jet: 0, heat: 0, time: 0, flies: false }),
  floor: false,
  every: 10,
  click(s, p, h, { sneak }) {
    const d = s.d, id = h?.typeId;
    if (!id && sneak) {
      Object.assign(d, { flies: !d.flies, time: 0 });
      s.sound("random.click");
    } else if (id === CRUDE && d.crude < HOLDS) {
      emptied(p);
      d.crude++;
      s.sound("bucket.empty_water", 0.7);
    } else if ((id === "minecraft:coal" || id === "minecraft:charcoal") && d.heat <= COAL * 7) {
      use(p);
      d.heat += COAL;
      s.sound("dig.gravel", 0.8);
    } else if (id === EMPTY && d.gasoline + d.jet > 0) {
      const jet = !d.gasoline || (d.flies && d.jet > 0);
      d[jet ? "jet" : "gasoline"]--;
      swap(p, stack(jet ? JET : GASOLINE));
      s.sound("bucket.fill_water");
    }
    s.save();
    tell(p, text(d.heat > 0 ? "refines" : "cold", d.crude, d.gasoline, d.jet, WORDS[d.flies ? "jet" : "gasoline"]));
  },
  tick(s, dt) {
    const d = s.d, need = d.flies ? 2 : 1, on = d.heat > 0 && d.crude >= need && d.gasoline + d.jet < HOLDS;
    turn(s, "ls:lit", on);
    if (!on) return;
    s.save();
    d.heat = Math.max(0, d.heat - dt);
    if (Math.random() < 0.5) s.puff("minecraft:campfire_smoke_particle", [0.8, 1.3, 0.8]);
    if ((d.time += dt) < COOKS) return;
    Object.assign(d, { time: 0, crude: d.crude - need });
    d[d.flies ? "jet" : "gasoline"]++;
    s.sound("random.potion.brewed", 0.8);
  },
});
