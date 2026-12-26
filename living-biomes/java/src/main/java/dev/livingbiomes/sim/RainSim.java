package dev.livingbiomes.sim;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;

/**
 * The whole climate. No Minecraft classes in here on purpose, so the rule can be tested alone.
 *
 * The rule: fill up over the sea, then give one drop to any block drier than you.
 * Everything else follows from the ground slowly drying out and from hills limiting what a cloud can carry.
 */
public final class RainSim {
    public static final int MAX = 8;
    public static final int STEPS_PER_DAY = 4;
    public static final int DAYS_PER_YEAR = 360;
    /** Clouds per cell of open sea. */
    static final double DENSITY = 0.02;

    public final Long2ObjectOpenHashMap<Patch> patches = new Long2ObjectOpenHashMap<>();
    public final List<Cloud> clouds = new ArrayList<>();
    public int windX = 1, windZ = 0;
    /** Roughly how many blocks inland the rain gets on flat ground. */
    public int reach = 300;
    public int seaLevel = 63;
    public long steps;

    private final Random random;
    private int nextId;

    public RainSim(Random random) { this.random = random; }

    public static long key(int chunkX, int chunkZ) { return chunkX & 0xFFFFFFFFL | (chunkZ & 0xFFFFFFFFL) << 32; }

    public static int index(int cellX, int cellZ) { return (cellZ & 3) << 2 | cellX & 3; }

    public Patch patchAt(int cellX, int cellZ) { return patches.get(key(cellX >> 2, cellZ >> 2)); }

    public int moistureAt(int cellX, int cellZ) {
        Patch p = patchAt(cellX, cellZ);
        return p == null ? 0 : Patch.get(p.moisture, index(cellX, cellZ));
    }

    public long day() { return steps / STEPS_PER_DAY; }

    /** What a cloud can still carry over ground this high. Climbing wrings it out. */
    public int capacity(int height) {
        int over = height - (seaLevel + 30);
        return over <= 0 ? MAX : Math.max(1, MAX - (over + 7) / 8);
    }

    /** Moves everything one cell. {@code active} are the chunk keys being simulated. */
    public void step(long[] active, LongConsumer changed) {
        if (active.length == 0) return;
        steps++;
        dryOut(active, changed);
        moveClouds(changed);
        spawnClouds(active);
    }

    /** True if nobody has been near this chunk for so long that its weather is out of date. */
    public boolean isStale(Patch p) { return p.lastStep < 0 || steps - p.lastStep > 400; }

    /**
     * Gives a chunk nobody was watching the climate it would have by now. Follows one average cloud from the sea
     * upwind to here: it loses drops steadily over land, and can't carry more than the hills on the way allow.
     * {@code terrain} may answer null for land it is still looking up; then this returns false and changes nothing.
     */
    public boolean catchUp(long key, LongFunction<Patch> terrain) {
        Patch target = terrain.apply(key);
        if (target == null) return false;
        if (steps == 0 || target.isSea()) {
            target.lastStep = steps;
            target.moisture = 0;
            return true;
        }
        // The wet front starts at the coast and settles at `reach` once supply and drying balance.
        double cells = reach / 4.0;
        double settle = 4.5 * cells / (2 * MAX * DENSITY);
        double lossPerCell = MAX / (cells * (1 - Math.exp(-steps / settle)));
        int cx = (int) key, cz = (int) (key >> 32);
        // Clouds wander sideways as they drift, so blend the lanes on either side instead of leaving hard edges.
        boolean ready = true;
        double[] lanes = new double[5];
        for (int lane = 0; lane < 5; lane++) {
            int side = lane - 2;
            lanes[lane] = loadArriving(cx + Math.abs(windZ) * side, cz + Math.abs(windX) * side, lossPerCell, terrain);
            ready &= !Double.isNaN(lanes[lane]);
        }
        if (!ready) return false;
        target.lastStep = steps;
        target.moisture = 0;
        for (int i = 0; i < 16; i++) {
            if (target.isWater(i)) continue;
            int along = (i & 3) * windX + (i >> 2) * windZ;
            if (windX + windZ < 0) along += 3;
            double across = 2 + ((windX != 0 ? i >> 2 : i & 3) - 1.5) / 4, load = 0, weight = 0;
            for (int lane = 0; lane < 5; lane++) {
                double w = Math.max(0, 1.5 - Math.abs(lane - across));
                load += lanes[lane] * w;
                weight += w;
            }
            double m = load / weight - along * lossPerCell;
            target.moisture = Patch.set(target.moisture, i, Math.clamp((long) Math.floor(m + random.nextDouble()), 0, MAX));
        }
        return true;
    }

    /** Drops an average cloud still carries when it reaches this chunk's upwind edge, or NaN if the way isn't known yet. */
    private double loadArriving(int cx, int cz, double lossPerCell, LongFunction<Patch> terrain) {
        List<Patch> path = new ArrayList<>();
        boolean ready = true;
        for (int n = 1; n * 4 * lossPerCell <= MAX + 4 * lossPerCell; n++) {
            Patch p = terrain.apply(key(cx - windX * n, cz - windZ * n));
            if (p == null) {
                // Keep going, so everything missing is asked for at once.
                ready = false;
                continue;
            }
            if (!p.isSea()) {
                path.add(p);
                continue;
            }
            if (!ready) return Double.NaN;
            double load = MAX + 0.5;
            for (Patch land : path.reversed()) {
                int high = Integer.MIN_VALUE;
                for (short h : land.height) high = Math.max(high, h);
                load = Math.min(load - 4 * lossPerCell, capacity(high));
            }
            return Math.max(0, load);
        }
        return ready ? 0 : Double.NaN;
    }

    private void dryOut(long[] active, LongConsumer changed) {
        // Clouds appear evenly over the sea and drift downwind, so they are twice as dense by the time they reach
        // the coast. That supplies 2 * DENSITY * 8 drops per row per step; this makes it run out after `reach`.
        double rate = 2 * MAX * DENSITY / (reach / 4.0);
        // Summer (mid-year) dries slowest, so the rain line creeps forward and then falls back.
        double season = Math.cos(2 * Math.PI * (steps / (double) STEPS_PER_DAY) / DAYS_PER_YEAR);
        double perPatch = rate * (1 + 0.5 * season) * 16;
        for (long key : active) {
            Patch p = patches.get(key);
            if (p == null || p.moisture == 0) continue;
            int drops = (int) perPatch + (random.nextDouble() < perPatch - (int) perPatch ? 1 : 0);
            for (int n = 0; n < drops; n++) {
                int i = random.nextInt(16);
                int m = Patch.get(p.moisture, i);
                if (m > 0) {
                    p.moisture = Patch.set(p.moisture, i, m - 1);
                    changed.accept(key);
                }
            }
        }
    }

    private void moveClouds(LongConsumer changed) {
        for (int n = clouds.size() - 1; n >= 0; n--) {
            Cloud c = clouds.get(n);
            c.raining = c.filling = false;
            int fromX = c.x, fromZ = c.z;
            c.x += windX;
            c.z += windZ;
            if (random.nextInt(8) == 0) {
                int side = random.nextBoolean() ? 1 : -1;
                c.x += -windZ * side;
                c.z += windX * side;
            }
            Patch p = patchAt(c.x, c.z);
            if (p == null) {
                remove(n);
                continue;
            }
            int i = index(c.x, c.z);
            c.ground = p.height[i];
            if (p.isWater(i)) {
                if (c.level < MAX) {
                    c.level++;
                    c.filling = true;
                }
                continue;
            }
            // To climb, a cloud has to drop everything it can't carry. It falls on the windward side.
            int capacity = capacity(c.ground);
            while (c.level > capacity) {
                c.level--;
                c.raining = true;
                giveToDriest(fromX, fromZ, 2, MAX, changed);
            }
            if (c.level > 0 && giveToDriest(c.x, c.z, 1, c.level, changed)) {
                c.level--;
                c.raining = true;
            }
            if (c.level == 0) remove(n);
        }
    }

    /** One drop to the driest land cell nearby holding less than {@code limit}; centre wins ties. */
    private boolean giveToDriest(int x, int z, int radius, int limit, LongConsumer changed) {
        int bestX = x, bestZ = z, best = limit;
        int turn = random.nextInt(4);
        for (int ring = 0; ring <= radius; ring++) {
            for (int a = -ring; a <= ring; a++) {
                for (int b = -ring; b <= ring; b++) {
                    if (Math.max(Math.abs(a), Math.abs(b)) != ring) continue;
                    int cx = x + ((turn & 1) == 0 ? a : -a), cz = z + ((turn & 2) == 0 ? b : -b);
                    Patch p = patchAt(cx, cz);
                    if (p == null || p.isWater(index(cx, cz))) continue;
                    int m = Patch.get(p.moisture, index(cx, cz));
                    if (m < best) {
                        best = m;
                        bestX = cx;
                        bestZ = cz;
                    }
                }
            }
        }
        if (best >= limit) return false;
        Patch p = patchAt(bestX, bestZ);
        p.moisture = Patch.set(p.moisture, index(bestX, bestZ), best + 1);
        changed.accept(key(bestX >> 2, bestZ >> 2));
        return true;
    }

    private void spawnClouds(long[] active) {
        int sea = 0, afloat = 0;
        for (long key : active) {
            Patch p = patches.get(key);
            if (p != null && p.isSea()) sea++;
        }
        if (sea == 0) return;
        for (Cloud c : clouds) if (patchAt(c.x, c.z).isSea()) afloat++;
        int wanted = (int) Math.ceil(sea * 16 * DENSITY) - afloat;
        for (int tries = wanted * 8; wanted > 0 && tries > 0; tries--) {
            long key = active[random.nextInt(active.length)];
            Patch p = patches.get(key);
            if (p == null || !p.isSea()) continue;
            int x = ((int) key << 2) + random.nextInt(4), z = ((int) (key >> 32) << 2) + random.nextInt(4);
            clouds.add(new Cloud(nextId++, x, z, 0, p.height[index(x, z)]));
            wanted--;
        }
    }

    private void remove(int n) {
        Cloud last = clouds.removeLast();
        if (n < clouds.size()) clouds.set(n, last);
    }

    /** Back to bare rock everywhere. */
    public void wipe() {
        clouds.clear();
        steps = 0;
        for (Patch p : patches.values()) {
            p.moisture = 0;
            if (p.lastStep > 0) p.lastStep = 0;
        }
    }
}
