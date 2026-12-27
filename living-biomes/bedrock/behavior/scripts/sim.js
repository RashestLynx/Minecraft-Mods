/**
 * The whole climate, ported from the Java mod's RainSim. No Minecraft in here on purpose, so the rule can be tested alone.
 *
 * The rule: fill up over the sea, then give one drop to any block drier than you.
 *
 * A patch is one chunk: 4x4 cells of 4x4 blocks, each holding 0 (bone dry) to 8 (soaked) drops.
 */
export const MAX = 8;
export const STEPS_PER_DAY = 4;
const DAYS_PER_YEAR = 360;
/** Clouds per cell of open sea. Half as crowded as on Java, because here every cloud is an entity. */
export const DENSITY = 0.02;

const OFFSET = 1 << 20;
export const key = (cx, cz) => (cx + OFFSET) * 2097152 + cz + OFFSET;
export const keyX = (k) => Math.floor(k / 2097152) - OFFSET;
export const keyZ = (k) => (k % 2097152) - OFFSET;
export const index = (x, z) => ((z & 3) << 2) | (x & 3);

export const newPatch = () => ({
  moisture: new Uint8Array(16),
  /** What each cell was last painted as in the world. */
  painted: new Uint8Array(16),
  /** Bit set = that cell is water. */
  water: 0,
  height: new Int16Array(16),
  /** The last step this patch was up to date, or -1 if it never was. */
  lastStep: -1,
  stripped: false,
  /** Ground height of all 256 columns while the chunk is loaded. */
  ground: undefined,
});

export const isSea = (p) => p.water === 0xffff;

/** Wetting shows at once; drying shows only after two lost drops, so forests don't flicker. */
export function needsPaint(p, i) {
  if ((p.water >> i) & 1) return false;
  const m = p.moisture[i], was = p.painted[i];
  return m > was || m <= was - 2 || (m === 0 && was !== 0);
}

export class RainSim {
  constructor(random = Math.random) {
    this.random = random;
    this.patches = new Map();
    this.clouds = [];
    this.windX = 1;
    this.windZ = 0;
    /** Roughly how many blocks inland the rain gets on flat ground. */
    this.reach = 300;
    this.seaLevel = 63;
    this.steps = 0;
    this.nextId = 1;
    this.active = [];
    this.activeSet = new Set();
    this.edges = [];
  }

  int(n) {
    return Math.floor(this.random() * n);
  }

  patchAt(x, z) {
    return this.patches.get(key(x >> 2, z >> 2));
  }

  moistureAt(x, z) {
    return this.patchAt(x, z)?.moisture[index(x, z)] ?? 0;
  }

  get day() {
    return Math.floor(this.steps / STEPS_PER_DAY);
  }

  /** What a cloud can still carry over ground this high. Climbing wrings it out. */
  capacity(height) {
    const over = height - (this.seaLevel + 30);
    return over <= 0 ? MAX : Math.max(1, MAX - Math.floor((over + 7) / 8));
  }

  /**
   * Which chunks to simulate. Clouds drift in over the upwind edge carrying what they would have left after the land
   * out there, so only a small area has to be simulated. `terrain` gives a patch, or undefined while it is unknown.
   */
  setActive(keys, terrain) {
    this.active = keys;
    this.activeSet = new Set(keys);
    this.edges = [];
    const loss = this.lossPerCell();
    for (const k of keys) {
      const cx = keyX(k), cz = keyZ(k), p = this.patches.get(k);
      if (!p || this.activeSet.has(key(cx - this.windX, cz - this.windZ))) continue;
      const load = isSea(p) ? MAX : this.loadArriving(cx, cz, loss, terrain);
      if (load > 0) this.edges.push({ cx, cz, load });
    }
    this.clouds = this.clouds.filter((c) => this.activeSet.has(key(c.x >> 2, c.z >> 2)));
  }

  /** Moves everything one cell. `changed` is told the key of every patch that got wetter or drier. */
  step(changed) {
    if (!this.active.length) return;
    this.steps++;
    this.dryOut(changed);
    this.moveClouds(changed);
    this.spawnClouds();
  }

  /** How fast land dries, chosen so that what the clouds bring runs out after `reach`. */
  get dryRate() {
    return (MAX * DENSITY) / (this.reach / 4);
  }

  dryOut(changed) {
    // Summer (mid-year) dries slowest, so the rain line creeps forward and then falls back.
    const season = Math.cos((2 * Math.PI * (this.steps / STEPS_PER_DAY)) / DAYS_PER_YEAR);
    const perPatch = this.dryRate * (1 + 0.5 * season) * 16;
    for (const k of this.active) {
      if (this.random() >= perPatch) continue;
      const p = this.patches.get(k);
      if (!p) continue;
      const i = this.int(16);
      if (p.moisture[i] > 0) {
        p.moisture[i]--;
        changed(k);
      }
    }
  }

  moveClouds(changed) {
    const { windX, windZ, clouds } = this;
    for (let n = clouds.length - 1; n >= 0; n--) {
      const c = clouds[n];
      c.raining = c.filling = false;
      const fromX = c.x, fromZ = c.z;
      c.x += windX;
      c.z += windZ;
      if (this.int(8) === 0) {
        const side = this.random() < 0.5 ? 1 : -1;
        c.x -= windZ * side;
        c.z += windX * side;
      }
      const k = key(c.x >> 2, c.z >> 2), p = this.patches.get(k);
      if (!p || !this.activeSet.has(k)) {
        this.remove(n);
        continue;
      }
      const i = index(c.x, c.z);
      c.ground = p.height[i];
      if ((p.water >> i) & 1) {
        if (c.level < MAX) {
          c.level++;
          c.filling = true;
        }
        continue;
      }
      // To climb, a cloud has to drop everything it can't carry. It falls on the windward side.
      const capacity = this.capacity(c.ground);
      while (c.level > capacity) {
        c.level--;
        c.raining = true;
        this.giveToDriest(fromX, fromZ, 2, MAX, changed);
      }
      if (c.level > 0 && this.giveToDriest(c.x, c.z, 1, c.level, changed)) {
        c.level--;
        c.raining = true;
      }
      if (c.level === 0) this.remove(n);
    }
  }

  /** One drop to the driest land cell nearby holding less than `limit`; the centre wins ties. */
  giveToDriest(x, z, radius, limit, changed) {
    let best = limit, bestX = 0, bestZ = 0;
    const flipX = this.random() < 0.5 ? 1 : -1, flipZ = this.random() < 0.5 ? 1 : -1;
    for (let ring = 0; ring <= radius; ring++) {
      for (let a = -ring; a <= ring; a++) {
        const step = Math.abs(a) === ring || ring === 0 ? 1 : 2 * ring;
        for (let b = -ring; b <= ring; b += step) {
          const cx = x + a * flipX, cz = z + b * flipZ, p = this.patchAt(cx, cz), i = index(cx, cz);
          if (!p || (p.water >> i) & 1 || p.moisture[i] >= best) continue;
          best = p.moisture[i];
          bestX = cx;
          bestZ = cz;
        }
      }
    }
    if (best >= limit) return false;
    this.patchAt(bestX, bestZ).moisture[index(bestX, bestZ)]++;
    changed(key(bestX >> 2, bestZ >> 2));
    return true;
  }

  spawnClouds() {
    const { windX, windZ } = this;
    for (const { cx, cz, load } of this.edges) {
      for (let row = 0; row < 4; row++) {
        if (this.random() >= DENSITY) continue;
        const x = cx * 4 + (windX > 0 ? 0 : windX < 0 ? 3 : row), z = cz * 4 + (windZ > 0 ? 0 : windZ < 0 ? 3 : row);
        this.addCloud(x, z, Math.min(MAX, Math.floor(load + this.random())));
      }
    }
    let sea = 0, afloat = 0;
    for (const k of this.active) if (this.patches.get(k)?.water === 0xffff) sea++;
    if (!sea) return;
    for (const c of this.clouds) if (this.patchAt(c.x, c.z)?.water === 0xffff) afloat++;
    let wanted = Math.floor(sea * 16 * DENSITY) - afloat;
    for (let tries = wanted * 8; wanted > 0 && tries > 0; tries--) {
      const k = this.active[this.int(this.active.length)];
      if (this.patches.get(k)?.water !== 0xffff) continue;
      this.addCloud(keyX(k) * 4 + this.int(4), keyZ(k) * 4 + this.int(4), 0);
      wanted--;
    }
  }

  addCloud(x, z, level) {
    const p = this.patchAt(x, z);
    if (p && (level > 0 || isSea(p))) this.clouds.push({ id: this.nextId++, x, z, level, ground: p.height[index(x, z)], raining: false, filling: false });
  }

  remove(n) {
    const last = this.clouds.pop();
    if (n < this.clouds.length) this.clouds[n] = last;
  }

  // ---------------------------------------------------------------- land nobody was watching

  isStale(p) {
    return p.lastStep < 0 || this.steps - p.lastStep > 400;
  }

  /** Drops an average cloud loses per cell. The wet front starts at the coast and settles at `reach`. */
  lossPerCell() {
    const cells = this.reach / 4, settle = (4.5 * cells) / (MAX * DENSITY);
    return Math.min(1, MAX / (cells * (1 - Math.exp(-Math.max(1, this.steps) / settle))));
  }

  /**
   * Gives a chunk nobody was watching the climate it would have by now. Returns false, changing nothing, while
   * `terrain` is still looking up some of the land upwind.
   */
  catchUp(k, terrain) {
    const target = this.patches.get(k);
    if (!target) return false;
    const { windX, windZ } = this, next = new Uint8Array(16);
    if (this.steps > 0 && !isSea(target)) {
      const loss = this.lossPerCell(), cx = keyX(k), cz = keyZ(k), lanes = [];
      // A cloud lays its drops over eight cells, so in the first days even the shore has only had this much.
      const brought = this.steps * DENSITY;
      let ready = true;
      // Clouds wander sideways as they drift, so blend the lanes on either side instead of leaving hard edges.
      for (let side = -2; side <= 2; side++) {
        const load = this.loadArriving(cx + Math.abs(windZ) * side, cz + Math.abs(windX) * side, loss, terrain);
        if (load === undefined) ready = false;
        lanes.push(load);
      }
      if (!ready) return false;
      for (let i = 0; i < 16; i++) {
        if ((target.water >> i) & 1) continue;
        let along = (i & 3) * windX + (i >> 2) * windZ;
        if (windX + windZ < 0) along += 3;
        const across = 2 + ((windX ? i >> 2 : i & 3) - 1.5) / 4;
        let load = 0, weight = 0;
        for (let lane = 0; lane < 5; lane++) {
          const w = Math.max(0, 1.5 - Math.abs(lane - across));
          load += lanes[lane] * w;
          weight += w;
        }
        next[i] = Math.max(0, Math.min(MAX, Math.floor(Math.min(brought, load / weight - along * loss) + this.random())));
      }
    }
    target.moisture = next;
    target.lastStep = this.steps;
    return true;
  }

  /** Drops an average cloud still carries at this chunk's upwind edge, or undefined while the way isn't known. */
  loadArriving(cx, cz, loss, terrain) {
    const path = [];
    for (let n = 1; n <= 40 && (n === 1 || (n - 1) * 4 * loss <= MAX); n++) {
      const p = terrain(key(cx - this.windX * n, cz - this.windZ * n));
      if (!p) return undefined;
      if (!isSea(p)) {
        path.push(p);
        continue;
      }
      let load = MAX + 0.5;
      for (const land of path.reverse()) load = Math.min(load - 4 * loss, this.capacity(Math.max(...land.height)));
      return Math.max(0, load);
    }
    return 0;
  }

  /** Back to bare rock everywhere. */
  wipe() {
    this.clouds = [];
    this.steps = 0;
    for (const p of this.patches.values()) {
      p.moisture = new Uint8Array(16);
      if (p.lastStep > 0) p.lastStep = 0;
    }
  }
}
