package dev.livingbiomes.sim;

import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.function.IntUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RainSimTest {
    /** 200 cells of sea, then land with the given height profile (by cells inland). Returns mean moisture per column. */
    private static double[] caughtUp;

    private static double[] run(int landCells, int steps, IntUnaryOperator height) {
        RainSim sim = new RainSim(new Random(1));
        int chunksX = (200 + landCells) / 4, chunksZ = 24;
        long[] active = new long[chunksX * chunksZ];
        int n = 0;
        for (int cx = 0; cx < chunksX; cx++) for (int cz = 0; cz < chunksZ; cz++) {
            Patch p = new Patch();
            for (int i = 0; i < 16; i++) {
                int inland = cx * 4 + (i & 3) - 200;
                p.height[i] = (short) (inland < 0 ? 62 : height.applyAsInt(inland));
                if (inland < 0) p.water |= 1 << i;
            }
            active[n++] = RainSim.key(cx, cz);
            sim.patches.put(active[n - 1], p);
        }
        for (int s = 0; s < steps; s++) sim.step(active, k -> {});
        double[] mean = means(sim, landCells, chunksZ);
        // The shortcut for unwatched land, on the same terrain and day.
        for (long key : active) sim.catchUp(key, k -> sim.patches.computeIfAbsent(k, x -> new Patch()));
        caughtUp = means(sim, landCells, chunksZ);
        return mean;
    }

    private static double[] means(RainSim sim, int landCells, int chunksZ) {
        double[] mean = new double[landCells];
        for (int x = 0; x < landCells; x++) {
            for (int z = 0; z < chunksZ * 4; z++) mean[x] += sim.moistureAt(200 + x, z);
            mean[x] /= chunksZ * 4;
        }
        StringBuilder sb = new StringBuilder("clouds=" + sim.clouds.size() + " moisture every 5 cells:");
        for (int x = 0; x < landCells; x += 5) sb.append(String.format(" %.1f", mean[x]));
        System.out.println(sb);
        return mean;
    }

    @Test
    void flatLandGradesFromJungleToBareRock() {
        double[] m = run(140, 8000, x -> 66);
        assertTrue(m[5] > 6.5, "coast is jungle");
        assertTrue(m[35] > 2 && m[35] < 6.5, "middle is grassland or forest");
        assertTrue(m[130] < 0.7, "deep inland stays dry");
    }

    @Test
    void unwatchedLandMatchesWatchedLand() {
        for (int steps : new int[] {600, 8000}) {
            double[] watched = run(140, steps, x -> 66);
            double error = 0;
            for (int x = 0; x < watched.length; x++) error += Math.abs(watched[x] - caughtUp[x]) / watched.length;
            System.out.println("mean difference after " + steps + " steps: " + error);
            assertTrue(error < 0.8, "difference " + error);
        }
        run(80, 8000, x -> x < 20 || x > 50 ? 66 : 66 + 100 - Math.abs(x - 35) * 100 / 16);
        assertTrue(caughtUp[15] > 5 && caughtUp[60] < 1.6, "rain shadow");
    }

    @Test
    void sandArrivesFirst() {
        double[] m = run(140, 150, x -> 66);
        assertTrue(m[3] > 0.7, "coast has begun");
        assertTrue(m[60] < 0.5, "inland still bare");
    }

    @Test
    void mountainsCastARainShadow() {
        // 120 -> 160 high ridge 25 to 45 cells inland.
        double[] m = run(80, 8000, x -> x < 20 || x > 50 ? 66 : 66 + 100 - Math.abs(x - 35) * 100 / 16);
        assertTrue(m[15] > 6, "windward side is jungle");
        assertTrue(m[60] < 1.6, "lee side is desert");
    }
}
