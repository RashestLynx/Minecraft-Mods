package dev.livingbiomes;

import dev.livingbiomes.sim.Patch;
import dev.livingbiomes.sim.RainSim;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Turns moisture into blocks and biomes. Only ever touches natural blocks; the first built block shields a column. */
final class Painter {
    private static final TagKey<Block> SOIL = tag("soil"), ROCK = tag("bedrock_layer"), SUBSOIL = tag("subsoil"), PLANTS = tag("plants");
    /** Tell clients, but no neighbour updates and no item drops. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final int NONE = Integer.MIN_VALUE;
    private static final int SNOW_LINE = 70, MAX_LOGS = 400;

    private final ServerLevel level;
    private final RainSim sim;

    Painter(ServerLevel level, RainSim sim) {
        this.level = level;
        this.sim = sim;
    }

    private static TagKey<Block> tag(String name) { return TagKey.create(Registries.BLOCK, LivingBiomes.id(name)); }

    // ---- reading terrain ----

    private int top(int x, int z) { return level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1; }

    private static boolean isLeaf(BlockState s) {
        return s.is(BlockTags.LEAVES) && !(s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT));
    }

    private static boolean isGround(BlockState s) { return s.is(SOIL) || s.is(ROCK); }

    /** Y of the natural ground under any plants, or NONE if there is water or something built on top. */
    private int ground(int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
        for (int y = top(x, z), end = Math.max(level.getMinBuildHeight(), y - 80); y >= end; y--) {
            BlockState s = level.getBlockState(pos.setY(y));
            if (s.isAir() || isLeaf(s) || s.is(PLANTS)) continue;
            return isGround(s) ? y : NONE;
        }
        return NONE;
    }

    /** Fills in the real shape of a chunk the simulation had only guessed at. */
    void sample(LevelChunk chunk, Patch p) {
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        p.water = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 16; i++) {
            int x = baseX + (i & 3) * 4 + 2, z = baseZ + (i >> 2) * 4 + 2;
            int y = top(x, z);
            BlockState s = level.getBlockState(pos.set(x, y, z));
            while (y > level.getMinBuildHeight() && (s.isAir() || isLeaf(s) || s.is(PLANTS))) s = level.getBlockState(pos.setY(--y));
            if (!s.getFluidState().isEmpty() || s.is(BlockTags.ICE)) {
                p.water |= 1 << i;
                p.moisture = Patch.set(p.moisture, i, 0);
            }
            p.height[i] = (short) y;
        }
    }

    // ---- deleting biomes ----

    void strip(LevelChunk chunk) {
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        for (int x = baseX; x < baseX + 16; x++) for (int z = baseZ; z < baseZ + 16; z++) fellTreesIn(x, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = baseX; x < baseX + 16; x++) {
            for (int z = baseZ; z < baseZ + 16; z++) {
                pos.set(x, 0, z);
                int y = top(x, z), min = level.getMinBuildHeight();
                for (; y > min; y--) {
                    BlockState s = level.getBlockState(pos.setY(y));
                    if (s.isAir()) continue;
                    if (!isLeaf(s) && !s.is(PLANTS)) break;
                    level.setBlock(pos, AIR, QUIET);
                }
                if (!level.getBlockState(pos.setY(y)).is(SOIL)) continue;
                for (int end = Math.max(min, y - 24); y > end; y--) {
                    BlockState s = level.getBlockState(pos.setY(y));
                    if (!s.is(SOIL) && !s.is(SUBSOIL)) break;
                    level.setBlock(pos, rock(x, z), QUIET);
                }
            }
        }
    }

    private static BlockState rock(int x, int z) {
        double n = Math.sin(x * 0.11 + Math.sin(z * 0.07) * 2) + Math.sin(z * 0.13 + Math.sin(x * 0.05) * 2);
        return (n > 1.35 ? Blocks.ANDESITE : Blocks.STONE).defaultBlockState();
    }

    private void fellTreesIn(int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
        for (int y = top(x, z), end = Math.max(level.getMinBuildHeight(), y - 80); y >= end; y--) {
            BlockState s = level.getBlockState(pos.setY(y));
            if (s.is(BlockTags.LOGS)) {
                if (!fell(pos.immutable())) return;
            } else if (!s.isAir() && !isLeaf(s) && !s.is(PLANTS)) return;
        }
    }

    /** True for anything a wild tree wouldn't be touching: planks, glass, cobblestone, doors... */
    private static boolean isBuilt(BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && !isGround(s) && !s.is(SUBSOIL) && !s.is(PLANTS)
            && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES);
    }

    /** Is this log the corner of a solid 4 wide, 3 high sheet of logs? Trees don't grow walls. */
    private static boolean startsWall(LongOpenHashSet logs, BlockPos at) {
        for (Direction along : new Direction[] {Direction.EAST, Direction.SOUTH}) {
            boolean solid = true;
            for (int i = 0; i < 12 && solid; i++) solid = logs.contains(at.relative(along, i % 4).above(i / 4).asLong());
            if (solid) return true;
        }
        return false;
    }

    /**
     * Removes the whole tree this log belongs to, and returns false if it isn't clearly a tree. When a build touches
     * a tree both are left alone: a stray tree is a small price for never eating someone's house.
     */
    private boolean fell(BlockPos start) {
        List<BlockPos> logs = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        queue.add(start);
        seen.add(start.asLong());
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            logs.add(at);
            if (logs.size() > MAX_LOGS) return false;
            for (Direction d : Direction.values()) if (isBuilt(level.getBlockState(at.relative(d)))) return false;
            for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (level.getBlockState(next).is(BlockTags.LOGS) && seen.add(next.asLong())) queue.add(next.immutable());
            }
        }
        for (BlockPos at : logs) if (startsWall(seen, at)) return false;
        // Follow the leaves' own distance-to-log values outward, so a neighbouring tree keeps its canopy.
        List<BlockPos> leaves = new ArrayList<>(), edge = logs;
        for (int distance = 1; distance <= 6 && !edge.isEmpty(); distance++) {
            List<BlockPos> ring = new ArrayList<>();
            for (BlockPos at : edge) {
                for (Direction d : Direction.values()) {
                    BlockPos next = at.relative(d);
                    BlockState s = level.getBlockState(next);
                    if (isLeaf(s) && s.hasProperty(LeavesBlock.DISTANCE) && s.getValue(LeavesBlock.DISTANCE) >= distance
                        && seen.add(next.asLong())) ring.add(next);
                }
            }
            leaves.addAll(ring);
            edge = ring;
        }
        if (leaves.isEmpty()) return false;
        leaves.addAll(logs);
        for (BlockPos at : leaves) level.setBlock(at, AIR, QUIET);
        for (BlockPos at : leaves) {
            for (Direction d : Direction.values()) {
                BlockPos.MutableBlockPos hanging = at.relative(d).mutable();
                while (true) {
                    BlockState s = level.getBlockState(hanging);
                    // Leaves that leaned on this tree: let vanilla recheck their support and decay them.
                    if (isLeaf(s)) level.scheduleTick(hanging.immutable(), s.getBlock(), 1);
                    if (!s.is(Blocks.VINE) && !s.is(Blocks.COCOA) && !s.is(Blocks.BEE_NEST)) break;
                    level.setBlock(hanging, AIR, QUIET);
                    hanging.move(Direction.DOWN);
                }
            }
        }
        return true;
    }

    // ---- growing biomes ----

    /** 0 none, 1 acacia, 2 oak and birch, 3 jungle. Trees are replanted only when this changes. */
    private static int treeKind(int moisture) {
        return moisture < 3 ? 0 : moisture < 5 ? 1 : moisture < 7 ? 2 : 3;
    }

    void paint(LevelChunk chunk, Patch p) {
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < 16; i++) {
            if (!p.needsPaint(i)) continue;
            int m = Patch.get(p.moisture, i), before = Patch.get(p.painted, i);
            int x = baseX + (i & 3) * 4, z = baseZ + (i >> 2) * 4;
            boolean snowy = p.height[i] >= sim.seaLevel + SNOW_LINE;
            if (treeKind(m) != treeKind(before) || snowy) {
                for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) fellTreesIn(x + a, z + b);
            }
            for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) paintColumn(x + a, z + b, m);
            if (treeKind(m) != treeKind(before) && !snowy) plantTree(x, z, m);
            p.painted = Patch.set(p.painted, i, m);
        }
        paintBiomes(chunk, p);
    }

    private void paintColumn(int x, int z, int m) {
        int y = ground(x, z);
        if (y == NONE) return;
        // Stable per column, so rising moisture only ever adds green and never reshuffles it.
        long hash = hash(x, z);
        double a = (hash & 0xFFFF) / 65536.0, b = (hash >>> 16 & 0xFFFF) / 65536.0, c = (hash >>> 32 & 0xFFFF) / 65536.0;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        for (int up = 5; up >= 1; up--) {
            if (level.getBlockState(pos.setY(y + up)).is(PLANTS)) level.setBlock(pos, AIR, QUIET);
        }

        BlockState top, under;
        if (m >= 1 && y >= sim.seaLevel + SNOW_LINE + (int) (a * 8)) {
            top = Blocks.SNOW_BLOCK.defaultBlockState();
            under = rock(x, z);
        } else if (m == 0 || m == 1 && a > 0.8) {
            top = under = rock(x, z);
        } else if (m == 1 || m == 2 && a > 0.65 || m == 3 && a > 0.92) {
            top = Blocks.SAND.defaultBlockState();
            under = Blocks.SANDSTONE.defaultBlockState();
        } else {
            top = Blocks.GRASS_BLOCK.defaultBlockState();
            under = Blocks.DIRT.defaultBlockState();
        }
        // Sand over a cave would fall in.
        if (top.is(Blocks.SAND) && !level.getBlockState(pos.setY(y - 1)).isSolid()) top = under = rock(x, z);
        for (int depth = 2; depth >= 0; depth--) {
            BlockState now = level.getBlockState(pos.setY(y - depth)), want = depth == 0 ? top : under;
            if (now != want && (isGround(now) || now.is(SUBSOIL))) level.setBlock(pos, want, QUIET);
        }
        if (level.getBlockState(pos.setY(y + 1)).isAir()) plant(pos.immutable(), top, m, b, c);
    }

    private void plant(BlockPos pos, BlockState soil, int m, double b, double c) {
        BlockState plant = null;
        if (soil.is(Blocks.SAND)) {
            if (b < 0.015) plant = Blocks.CACTUS.defaultBlockState();
            else if (b < 0.04) plant = Blocks.DEAD_BUSH.defaultBlockState();
        } else if (soil.is(Blocks.GRASS_BLOCK)) {
            if (b < 0.10 + 0.03 * m) plant = (m >= 7 && c < 0.5 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState();
            else if (b > 0.93) plant = (m >= 7 ? Blocks.LARGE_FERN : Blocks.TALL_GRASS).defaultBlockState();
            else if (m >= 4 && b > 0.91) plant = (c < 0.35 ? Blocks.POPPY : c < 0.7 ? Blocks.DANDELION : Blocks.CORNFLOWER).defaultBlockState();
            else if (m == 8 && b > 0.908) plant = Blocks.MELON.defaultBlockState();
        }
        if (plant == null || !plant.canSurvive(level, pos)) return;
        if (plant.getBlock() instanceof DoublePlantBlock) {
            if (level.getBlockState(pos.above()).isAir()) DoublePlantBlock.placeAt(level, plant, pos, QUIET);
            return;
        }
        level.setBlock(pos, plant, QUIET);
        if (plant.is(Blocks.CACTUS)) {
            for (int up = 1; up <= (int) (c * 3); up++) {
                if (plant.canSurvive(level, pos.above(up)) && level.getBlockState(pos.above(up)).isAir()) level.setBlock(pos.above(up), plant, QUIET);
            }
        }
    }

    private void plantTree(int cellX, int cellZ, int m) {
        RandomSource random = level.random;
        ResourceKey<ConfiguredFeature<?, ?>> kind;
        float chance;
        switch (treeKind(m)) {
            case 1 -> { chance = 0.05f; kind = TreeFeatures.ACACIA; }
            case 2 -> { chance = 0.3f; kind = random.nextInt(5) == 0 ? TreeFeatures.BIRCH : TreeFeatures.OAK; }
            case 3 -> {
                chance = 0.75f;
                int r = random.nextInt(10);
                kind = r == 0 ? TreeFeatures.MEGA_JUNGLE_TREE : r < 5 ? TreeFeatures.JUNGLE_TREE : TreeFeatures.JUNGLE_BUSH;
            }
            default -> { return; }
        }
        if (random.nextFloat() >= chance) return;
        int x = cellX + random.nextInt(4), z = cellZ + random.nextInt(4), y = ground(x, z);
        if (y == NONE || !level.getBlockState(new BlockPos(x, y, z)).is(BlockTags.DIRT)) return;
        BlockPos at = new BlockPos(x, y + 1, z);
        BlockState above = level.getBlockState(at);
        if (above.is(PLANTS)) {
            if (level.getBlockState(at.above()).is(PLANTS)) level.setBlock(at.above(), AIR, QUIET);
            level.setBlock(at, AIR, QUIET);
        }
        level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(kind)
            .place(level, level.getChunkSource().getGenerator(), random, at);
    }

    private static ResourceKey<Biome> biome(int m) {
        return switch (m) {
            case 0 -> Biomes.STONY_PEAKS;
            case 1 -> Biomes.DESERT;
            case 2, 3 -> Biomes.SAVANNA;
            case 4 -> Biomes.PLAINS;
            case 5, 6 -> Biomes.FOREST;
            case 7 -> Biomes.SPARSE_JUNGLE;
            default -> Biomes.JUNGLE;
        };
    }

    /** Surface biomes follow the rain. Water keeps its own, and so do caves. */
    private void paintBiomes(LevelChunk chunk, Patch p) {
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        List<Holder<Biome>> land = new ArrayList<>(16);
        for (int i = 0; i < 16; i++) {
            int m = Patch.get(p.painted, i);
            boolean snowy = m > 0 && p.height[i] >= sim.seaLevel + SNOW_LINE;
            land.add(p.isWater(i) ? null : registry.getHolderOrThrow(snowy ? Biomes.SNOWY_SLOPES : biome(m)));
        }
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            int i = RainSim.index(x, z);
            Holder<Biome> b = land.get(i);
            return b == null || y * 4 < p.height[i] - 16 ? chunk.getNoiseBiome(x, y, z) : b;
        }, level.getChunkSource().randomState().sampler());
        chunk.setUnsaved(true);
    }

    private static long hash(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return h ^ h >>> 31;
    }
}
