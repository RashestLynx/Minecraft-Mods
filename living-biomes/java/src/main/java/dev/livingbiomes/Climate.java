package dev.livingbiomes;

import dev.livingbiomes.sim.Cloud;
import dev.livingbiomes.sim.Patch;
import dev.livingbiomes.sim.RainSim;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Runs the rain around players and keeps the world's blocks and biomes matching it. */
public class Climate {
    /** Chunks simulated in every direction from a player, loaded or not, so rain can cross land you can't see. */
    static final int RADIUS = 32;
    /** Ticks between steps at speed 1. */
    static final int STEP_TICKS = 10;
    private static final long GUESS_BUDGET = 3_000_000, PAINT_BUDGET = 15_000_000;
    private static final int SEND_RANGE = 288 / 4;

    public final ServerLevel level;
    public final ClimateData data;
    private final RainSim sim;
    private final Painter painter;

    private long[] active = new long[0];
    private final LongArrayList unknown = new LongArrayList();
    private final LongLinkedOpenHashSet dirty = new LongLinkedOpenHashSet();
    private record Guess(long key, Patch patch) {}
    private static final int MAX_GUESSES = 128;
    /** Chunks being looked up in the background, and the answers waiting to be picked up. */
    private final LongOpenHashSet guesses = new LongOpenHashSet();
    private final ConcurrentLinkedQueue<Guess> guessed = new ConcurrentLinkedQueue<>();
    private double due;
    private int sinceSent;

    Climate(ServerLevel level) {
        this.level = level;
        data = level.getDataStorage().computeIfAbsent(ClimateData.FACTORY, "living_biomes_climate");
        sim = data.sim;
        sim.seaLevel = level.getSeaLevel();
        painter = new Painter(level, sim);
    }

    public int pending() { return dirty.size(); }

    public void start() {
        data.started = true;
        data.paused = false;
        data.setDirty();
        rescan();
        for (long key : active) onChunkLoad(new ChunkPos((int) key, (int) (key >> 32)));
    }

    /** Points the wind so the nearest open sea is upwind of here. False if there is none in range. */
    public boolean aimWind(int blockX, int blockZ) {
        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int[] seaRun = new int[4];
        for (int distance = 32; distance <= RADIUS * 16; distance += 32) {
            for (int i = 0; i < 4; i++) {
                int[] d = directions[i];
                // Three wet samples in a row is a sea; fewer is a pond.
                seaRun[i] = guessSea(blockX - d[0] * distance, blockZ - d[1] * distance) ? seaRun[i] + 1 : 0;
                if (seaRun[i] == 3) {
                    sim.windX = d[0];
                    sim.windZ = d[1];
                    return true;
                }
            }
        }
        return false;
    }

    private int guessHeight(Heightmap.Types type, int x, int z) {
        var source = level.getChunkSource();
        return source.getGenerator().getBaseHeight(x, z, type, level, source.randomState()) - 1;
    }

    /** Low ground alone isn't sea (superflat, void); there has to be water up to sea level on top of it. */
    private boolean guessSea(int x, int z) {
        return guessHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) < sim.seaLevel - 1
            && guessHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) >= sim.seaLevel - 1;
    }

    public void wipe() {
        sim.wipe();
        data.setDirty();
        sim.patches.keySet().forEach(dirty::add);
    }

    void onChunkLoad(ChunkPos pos) {
        if (data.started) dirty.add(RainSim.key(pos.x, pos.z));
    }

    void tick() {
        if (!data.started) return;
        data.setDirty();
        int time = level.getServer().getTickCount();
        if (time % 40 == 0) rescan();
        guessTerrain();
        paint();

        if (!data.paused && level.tickRateManager().runsNormally()) {
            due += data.speed / (double) STEP_TICKS;
            // Never try to catch up more than a few steps; a busy server should slow the weather, not freeze.
            for (int n = 0; due >= 1 && n < 4; n++, due--) sim.step(active, dirty::add);
            due = Math.min(due, 1);
        }
        int interval = Math.max(2, STEP_TICKS / data.speed);
        if (++sinceSent >= interval) {
            sinceSent = 0;
            sendSky(interval);
        }
        if (time % 10 == 0) for (ServerPlayer p : PlayerLookup.world(level)) sendGround(p);
    }

    /** Works out which chunks to simulate and which of them we know nothing about yet. */
    private void rescan() {
        LongOpenHashSet keys = new LongOpenHashSet();
        for (ServerPlayer p : level.players()) {
            ChunkPos c = p.chunkPosition();
            for (int x = -RADIUS; x <= RADIUS; x++)
                for (int z = -RADIUS; z <= RADIUS; z++) keys.add(RainSim.key(c.x + x, c.z + z));
        }
        unknown.clear();
        LongOpenHashSet before = new LongOpenHashSet(active);
        keys.forEach(k -> {
            Patch p = sim.patches.get(k);
            if (!before.contains(k)) {
                // Also catches chunks that were loaded all along with nobody near, such as spawn.
                dirty.add(k);
                if (p != null && sim.isStale(p)) p.lastStep = -1;
            }
            if (p == null || p.lastStep < 0) unknown.add(k);
            else p.lastStep = sim.steps;
        });
        active = keys.toLongArray();
        // Anything outside the simulated area is frozen in time, clouds included.
        sim.clouds.removeIf(c -> !keys.contains(RainSim.key(c.x >> 2, c.z >> 2)));
    }

    /** Brings newly reached land up to date, a little each tick. */
    private void guessTerrain() {
        long end = System.nanoTime() + GUESS_BUDGET;
        for (Guess g; (g = guessed.poll()) != null; ) {
            guesses.remove(g.key);
            sim.patches.putIfAbsent(g.key, g.patch);
        }
        for (int i = unknown.size() - 1; i >= 0 && System.nanoTime() < end; i--) {
            long key = unknown.getLong(i);
            Patch p = sim.patches.get(key);
            if ((p == null || p.lastStep < 0) && !sim.catchUp(key, this::terrain)) continue;
            unknown.removeLong(i);
            dirty.add(key);
        }
    }

    /**
     * What we know of a chunk's shape. If it has never loaded, the world generator is asked for one column in the
     * background, and this returns null until the answer is in.
     */
    private Patch terrain(long key) {
        Patch known = sim.patches.get(key);
        if (known == null && guesses.size() < MAX_GUESSES && guesses.add(key)) {
            Util.backgroundExecutor().execute(() -> {
                Patch p = new Patch();
                int x = ((int) key << 4) + 8, z = ((int) (key >> 32) << 4) + 8;
                p.water = guessSea(x, z) ? 0xFFFF : 0;
                Arrays.fill(p.height, (short) guessHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z));
                guessed.add(new Guess(key, p));
            });
        }
        return known;
    }

    private void paint() {
        long end = System.nanoTime() + PAINT_BUDGET;
        List<ChunkAccess> biomesChanged = new ArrayList<>();
        for (int n = dirty.size(); n > 0 && System.nanoTime() < end; n--) {
            long key = dirty.removeFirstLong();
            int x = (int) key, z = (int) (key >> 32);
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            // Unloaded chunks are picked up again when they load.
            if (chunk == null) continue;
            Patch p = terrain(key);
            if (p == null || p.lastStep < 0 && !sim.catchUp(key, this::terrain)) {
                dirty.add(key);
                continue;
            }
            if (p.sampled && p.stripped && !p.needsPaint()) continue;
            // Trees cross chunk borders, so wait for the neighbours.
            if (!neighboursLoaded(x, z)) {
                dirty.add(key);
                continue;
            }
            if (!p.stripped) {
                painter.strip(chunk);
                p.stripped = true;
            }
            if (!p.sampled) {
                boolean guessedSea = p.isSea();
                painter.sample(chunk, p);
                p.sampled = true;
                if (guessedSea && !p.isSea()) {
                    // A shore the guess missed: work its climate out again before painting it.
                    p.lastStep = -1;
                    dirty.add(key);
                    continue;
                }
            }
            painter.paint(chunk, p);
            biomesChanged.add(chunk);
        }
        if (!biomesChanged.isEmpty()) level.getChunkSource().chunkMap.resendBiomesForChunks(biomesChanged);
    }

    private boolean neighboursLoaded(int x, int z) {
        for (int a = -1; a <= 1; a++)
            for (int b = -1; b <= 1; b++)
                if (level.getChunkSource().getChunkNow(x + a, z + b) == null) return false;
        return true;
    }

    private void sendSky(int ticks) {
        for (ServerPlayer player : PlayerLookup.world(level)) {
            if (!ServerPlayNetworking.canSend(player, SkyPayload.TYPE)) continue;
            int px = player.getBlockX() >> 2, pz = player.getBlockZ() >> 2;
            List<SkyPayload.Puff> near = new ArrayList<>();
            for (Cloud c : sim.clouds) {
                if (Math.abs(c.x - px) <= SEND_RANGE && Math.abs(c.z - pz) <= SEND_RANGE)
                    near.add(new SkyPayload.Puff(c.id, c.x, c.z, c.ground, c.level, c.raining, c.filling));
            }
            ServerPlayNetworking.send(player, new SkyPayload(true, (int) sim.day(), sim.windX, sim.windZ, ticks, near));
        }
    }

    private void sendGround(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, GroundPayload.TYPE)) return;
        int r = GroundPayload.RADIUS, size = GroundPayload.SIZE;
        int cx = (player.getBlockX() >> 2) - r, cz = (player.getBlockZ() >> 2) - r;
        byte[] m = new byte[size * size];
        short[] h = new short[size * size];
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                Patch p = sim.patchAt(cx + x, cz + z);
                int i = RainSim.index(cx + x, cz + z), at = z * size + x;
                boolean land = p != null && p.sampled && !p.isWater(i);
                m[at] = (byte) (land ? Patch.get(p.moisture, i) : 15);
                h[at] = land ? p.height[i] : 0;
            }
        }
        ServerPlayNetworking.send(player, new GroundPayload(cx, cz, m, h));
    }
}
