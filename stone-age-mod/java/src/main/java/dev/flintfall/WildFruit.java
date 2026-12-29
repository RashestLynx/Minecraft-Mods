package dev.flintfall;

import com.mojang.serialization.MapCodec;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.world.Seasonal;
import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Fruit that hangs in every tree, each kind its own: blossom in spring, green in early summer, ripe until winter. Also banana trees, and wild plants that come up near players. */
public final class WildFruit {
    /** Leaves, and what grows under them. */
    private static final Map<Block, String> TREES = new HashMap<>();
    public static final Map<String, Reg<Hanging>> FRUIT = new LinkedHashMap<>();
    private static BlockBehaviour.Properties soft(MapColor c, float hard, SoundType s) { return Reg.props().mapColor(c).strength(hard).sound(s).noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY); }
    static {
        for (String n : List.of("apple", "pear", "plum", "cherry", "peach", "mango", "orange", "lime", "fig", "pine_nuts", "banana"))
            FRUIT.put(n, Flintfall.BLOCKS.register("hanging_" + n, () -> new Hanging(n, soft(MapColor.PLANT, .1f, SoundType.CAVE_VINES).noCollision().randomTicks())));
    }
    public static final Reg<Stem> STEM = Flintfall.BLOCKS.register("banana_stem", () -> new Stem(soft(MapColor.PLANT, .8f, SoundType.STEM)));
    public static final Reg<Crown> CROWN = Flintfall.BLOCKS.register("banana_crown", () -> new Crown(soft(MapColor.PLANT, .5f, SoundType.STEM)));
    public static final Reg<Frond> FROND = Flintfall.BLOCKS.register("banana_frond", () -> new Frond(soft(MapColor.PLANT, .2f, SoundType.GRASS).noCollision()));
    public static final Reg<Shoot> SHOOT = Flintfall.BLOCKS.register("banana_shoot", () -> new Shoot(soft(MapColor.PLANT, 0, SoundType.GRASS).noCollision().randomTicks()));
    static { Flintfall.ITEMS.registerSimpleBlockItem(SHOOT); }

    static void init() {
        TREES.putAll(Map.of(Blocks.OAK_LEAVES, "apple", Blocks.BIRCH_LEAVES, "pear", Blocks.DARK_OAK_LEAVES, "plum", Blocks.CHERRY_LEAVES, "cherry", Blocks.AZALEA_LEAVES, "peach", Blocks.FLOWERING_AZALEA_LEAVES, "peach"));
        TREES.putAll(Map.of(Blocks.JUNGLE_LEAVES, "mango", Blocks.ACACIA_LEAVES, "orange", Blocks.MANGROVE_LEAVES, "lime", Blocks.PALE_OAK_LEAVES, "fig", Blocks.SPRUCE_LEAVES, "pine_nuts"));
        ServerTickEvents.END_WORLD_TICK.register(l -> {
            if (l.dimension() != Level.OVERWORLD) return;
            for (ServerPlayer p : l.players()) {
                if (l.getGameTime() % 2 == 0) look(l, p.blockPosition());
                if (l.getGameTime() % 20 == 7) wild(l, p.blockPosition());
            }
        });
    }
    public static Item item(String fruit) { return fruit.equals("apple") ? Items.APPLE : Flintfall.item(fruit); }

    // ---- the time of year ----
    private static boolean seasons(Level l, BlockPos p) { return l.dimension() == Level.OVERWORLD && Seasonal.is(l.getBiome(p).value()); }
    /** Month of the year here, 0 is March. Where it is always warm it is always the middle of summer. */
    static int month(Level l, BlockPos p) { return seasons(l, p) ? SeasonClock.current.month() : 4; }

    // ---- fruit in the trees ----
    /** Whether fruit grows at this spot of a tree. It is always the same spots, one in five, so a tree never gets crowded. */
    public static boolean spot(int x, int z, String fruit) { return SeasonClock.noise(x, 41, z) < (fruit.equals("pine_nuts") ? .12 : .2); }
    private static final int NEAR = 32;
    private static void look(ServerLevel l, BlockPos at) {
        for (int i = 0; i < 10; i++) {
            int x = at.getX() + l.random.nextInt(NEAR * 2 + 1) - NEAR, z = at.getZ() + l.random.nextInt(NEAR * 2 + 1) - NEAR;
            if (spot(x, z, "")) { sprout(l, x, z); return; }
        }
    }
    /** Hangs a fruit under the lowest leaves of this column, if it is the time of year. */
    public static boolean sprout(ServerLevel l, int x, int z) {
        if (!l.hasChunk(x >> 4, z >> 4)) return false;
        int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), low = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, low, z);
        for (int y = low + 1; y < top; y++) {
            BlockState s = l.getBlockState(p.setY(y)); String f = TREES.get(s.getBlock());
            if (f == null || s.getValue(LeavesBlock.PERSISTENT)) continue;
            BlockPos under = p.below().immutable();
            if (!l.getBlockState(under).isAir()) return false;
            int m = month(l, under);
            if (!spot(x, z, f) || m < 1 || m > 7) return false;
            return l.setBlock(under, FRUIT.get(f).get().defaultBlockState().setValue(Hanging.AGE, m < 3 ? 0 : 1), 2);
        }
        return false;
    }
    /** The leaves above it are gone. What is ripe drops. */
    public static void falls(ServerLevel l, BlockPos p) {
        if (l.getBlockState(p).getBlock() instanceof Hanging) l.destroyBlock(p, true);
    }

    public static class Hanging extends Block {
        public static final IntegerProperty AGE = BlockStateProperties.AGE_2;
        private static final VoxelShape SHAPE = box(4, 4, 4, 12, 16, 12);
        public final String fruit;
        Hanging(String f, Properties p) { super(p); fruit = f; registerDefaultState(defaultBlockState().setValue(AGE, 0)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(AGE); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { BlockState up = l.getBlockState(p.above()); return fruit.equals("banana") ? up.is(FROND.get()) : up.getBlock() instanceof LeavesBlock; }
        @Override protected BlockState updateShape(BlockState s, LevelReader l, ScheduledTickAccess t, BlockPos p, Direction d, BlockPos q, BlockState n, RandomSource r) {
            if (d == Direction.UP && !canSurvive(s, l, p)) t.scheduleTick(p, this, 1);
            return super.updateShape(s, l, t, p, d, q, n, r);
        }
        @Override protected void tick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) { if (!canSurvive(s, l, p)) l.destroyBlock(p, true); }
        @Override protected void randomTick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) {
            if (!canSurvive(s, l, p)) { l.destroyBlock(p, true); return; }
            ages(s, l, p, month(l, p), r.nextInt(4) == 0);
        }
        /** Moves along with the year: blossom until June, then green, ripe a while later. Winter takes the rest. */
        public void ages(BlockState s, ServerLevel l, BlockPos p, int month, boolean soon) {
            int a = s.getValue(AGE);
            if (month > 8) { if (!fruit.equals("banana")) l.destroyBlock(p, true); else if (a > 0) l.setBlock(p, s.setValue(AGE, 0), 2); }
            else if (month > 2 && a < 2 && soon) l.setBlock(p, s.setValue(AGE, a + 1), 2);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult h) {
            if (s.getValue(AGE) != 2) return InteractionResult.PASS;
            if (!l.isClientSide()) { ModBlocks.give(pl, new ItemStack(item(fruit), (fruit.equals("banana") ? 2 : 1) + l.random.nextInt(2))); l.setBlock(p, s.setValue(AGE, 0), 2); ModBlocks.sound(l, p, SoundEvents.CAVE_VINES_PICK_BERRIES, 1); }
            return InteractionResult.SUCCESS;
        }
        @Override public ItemStack getCloneItemStack(LevelReader l, BlockPos p, BlockState s, boolean data) { return new ItemStack(item(fruit)); }
    }

    // ---- banana trees ----
    /** Comes down when what it stands on or hangs from is gone. */
    abstract static class Piece extends Block {
        Piece(Properties p) { super(p); }
        @Override protected BlockState updateShape(BlockState s, LevelReader l, ScheduledTickAccess t, BlockPos p, Direction d, BlockPos q, BlockState n, RandomSource r) {
            if (!canSurvive(s, l, p)) t.scheduleTick(p, this, 1);
            return super.updateShape(s, l, t, p, d, q, n, r);
        }
        @Override protected void tick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) { if (!canSurvive(s, l, p)) l.destroyBlock(p, true); }
        @Override public ItemStack getCloneItemStack(LevelReader l, BlockPos p, BlockState s, boolean data) { return new ItemStack(SHOOT.get()); }
    }
    public static class Stem extends Piece {
        private static final VoxelShape SHAPE = box(4.5, 0, 4.5, 11.5, 16, 11.5);
        Stem(Properties p) { super(p); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { BlockState low = l.getBlockState(p.below()); return low.is(this) || soil(low); }
    }
    public static class Crown extends Piece {
        private static final VoxelShape SHAPE = box(4, 0, 4, 12, 14, 12), HARD = box(4.5, 0, 4.5, 11.5, 10, 11.5);
        Crown(Properties p) { super(p); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
        @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return HARD; }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return l.getBlockState(p.below()).is(STEM.get()); }
    }
    public static class Frond extends Piece {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        private static final VoxelShape SHAPE = box(2, 6, 0, 14, 11, 16);
        private static final Map<Direction, VoxelShape> SHAPES = Map.of(Direction.NORTH, SHAPE, Direction.SOUTH, SHAPE, Direction.EAST, box(0, 6, 2, 16, 11, 14), Direction.WEST, box(0, 6, 2, 16, 11, 14));
        Frond(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPES.get(s.getValue(FACING)); }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return l.getBlockState(p.relative(s.getValue(FACING).getOpposite())).is(CROWN.get()); }
    }
    static boolean soil(BlockState s) { return s.is(BlockTags.DIRT) || s.is(Blocks.FARMLAND); }
    private static boolean room(LevelReader l, BlockPos p) { BlockState s = l.getBlockState(p); return s.isAir() || s.is(SHOOT.get()) || s.canBeReplaced() && s.getFluidState().isEmpty(); }
    /** Puts a whole banana tree here, if there is room for it. */
    public static boolean tree(ServerLevel l, BlockPos p) {
        int h = 3 + l.random.nextInt(2);
        if (!soil(l.getBlockState(p.below()))) return false;
        for (int y = 0; y <= h; y++) if (!room(l, p.above(y))) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) if (!room(l, p.above(h).relative(d))) return false;
        for (int y = 0; y < h; y++) l.setBlock(p.above(y), STEM.get().defaultBlockState(), 3);
        BlockPos top = p.above(h); l.setBlock(top, CROWN.get().defaultBlockState(), 3);
        for (Direction d : Direction.Plane.HORIZONTAL) l.setBlock(top.relative(d), FROND.get().defaultBlockState().setValue(Frond.FACING, d), 3);
        Direction one = Direction.Plane.HORIZONTAL.getRandomDirection(l.random);
        for (Direction d : l.random.nextBoolean() ? List.of(one) : List.of(one, one.getOpposite())) if (room(l, top.relative(d).below())) l.setBlock(top.relative(d).below(), FRUIT.get("banana").get().defaultBlockState(), 3);
        return true;
    }
    public static class Shoot extends VegetationBlock implements BonemealableBlock {
        static final MapCodec<Shoot> CODEC = simpleCodec(Shoot::new); public static final IntegerProperty AGE = BlockStateProperties.AGE_1;
        private static final VoxelShape SHAPE = box(3, 0, 3, 13, 14, 13);
        Shoot(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(AGE, 0)); }
        @Override protected MapCodec<? extends VegetationBlock> codec() { return CODEC; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(AGE); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
        @Override protected void randomTick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) { if (r.nextInt(6) == 0 && l.getMaxLocalRawBrightness(p.above()) >= 9 && month(l, p) < 9) grow(s, l, p); }
        public void grow(BlockState s, ServerLevel l, BlockPos p) { if (s.getValue(AGE) == 0) l.setBlock(p, s.setValue(AGE, 1), 2); else tree(l, p); }
        @Override public boolean isValidBonemealTarget(LevelReader l, BlockPos p, BlockState s) { return true; }
        @Override public boolean isBonemealSuccess(Level l, RandomSource r, BlockPos p, BlockState s) { return r.nextFloat() < .45f; }
        @Override public void performBonemeal(ServerLevel l, RandomSource r, BlockPos p, BlockState s) { grow(s, l, p); }
    }

    // ---- wild plants ----
    /** What grows wild where, by the name of the biome. The first line that fits counts. */
    private static final Map<java.util.regex.Pattern, List<String>> HOMES = new LinkedHashMap<>();
    static {
        home("jungle", "banana"); home("savanna|badlands", "bell_pepper", "eggplant", "tomato", "corn"); home("swamp", "cranberries", "blackberries", "cucumber");
        home("cherry|forest|birch", "raspberries", "blackberries", "strawberries", "gooseberries"); home("taiga|grove|snowy|frozen", "gooseberries", "blueberries", "raspberries");
        home("hills|windswept", "gooseberries", "blueberries"); home("plains|meadow", "strawberries", "corn", "tomato", "lettuce", "cucumber");
    }
    private static void home(String where, String... what) { HOMES.put(java.util.regex.Pattern.compile(where), List.of(what)); }
    /** What may grow wild in this biome, or nothing. */
    public static List<String> wildIn(String biome) { for (var e : HOMES.entrySet()) if (e.getKey().matcher(biome).find()) return e.getValue(); return List.of(); }
    /** Chunks around a player that are looked at, and blocks that a plant keeps away from somebody who might see it come up. */
    private static final int CHUNKS = 6, UNSEEN = 14;
    private static void wild(ServerLevel l, BlockPos at) {
        int cx = (at.getX() >> 4) + l.random.nextInt(CHUNKS * 2 + 1) - CHUNKS, cz = (at.getZ() >> 4) + l.random.nextInt(CHUNKS * 2 + 1) - CHUNKS;
        int x = (cx << 4) + (int) (SeasonClock.noise(cx, 72, cz) * 16), z = (cz << 4) + (int) (SeasonClock.noise(cx, 73, cz) * 16);
        if (!l.hasChunk(cx, cz)) return;
        BlockPos p = new BlockPos(x, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        for (ServerPlayer q : l.players()) if (Math.hypot(q.getX() - x, q.getZ() - z) < UNSEEN) return;
        plant(l, p, SeasonClock.noise(cx, 71, cz), SeasonClock.noise(cx >> 1, 74, cz >> 1));
    }
    /** Puts a wild plant here that belongs in this biome. luck: whether this chunk has any. kind: which. */
    public static boolean plant(ServerLevel l, BlockPos p, double luck, double kind) {
        return plant(l, p, luck, kind, l.getBiome(p).unwrapKey().map(k -> k.identifier().getPath()).orElse(""));
    }
    static boolean plant(ServerLevel l, BlockPos p, double luck, double kind, String biome) {
        List<String> kinds = wildIn(biome); boolean jungle = kinds.contains("banana");
        if (kinds.isEmpty() || luck > (jungle ? .35 : .16) || month(l, p) > 8 || !l.getBlockState(p.below()).is(BlockTags.DIRT) || taken(l, p)) return false;
        if (jungle) return tree(l, p);
        String which = kinds.get((int) (kind * kinds.size())); int many = 3 + l.random.nextInt(3); boolean any = false;
        BlockState s = Homeware.BERRIES.contains(which) ? Homeware.PLANTS.get(which).get().defaultBlockState().setValue(Homeware.Berry.AGE, month(l, p) < 3 ? 1 : 3) : Homeware.PLANTS.get("wild_" + which).get().defaultBlockState();
        for (int i = 0; i < 12 && many > 0; i++) {
            BlockPos q = i == 0 ? p : p.offset(l.random.nextInt(5) - 2, 0, l.random.nextInt(5) - 2); q = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q);
            BlockState there = l.getBlockState(q);
            if (Math.abs(q.getY() - p.getY()) < 3 && (there.isAir() || there.is(Blocks.SHORT_GRASS)) && s.canSurvive(l, q)) { l.setBlock(q, s, 2); many--; any = true; }
        }
        return any;
    }
    /** Somebody lives here, or it grows here already. */
    private static boolean taken(ServerLevel l, BlockPos p) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-6, -2, -6), p.offset(6, 5, 6))) {
            if (!l.hasChunkAt(q)) return true;
            BlockState s = l.getBlockState(q);
            if (s.isAir() || s.is(BlockTags.DIRT) || s.is(BlockTags.LEAVES)) continue;
            if (s.hasBlockEntity() || s.is(BlockTags.PLANKS) || s.is(BlockTags.STAIRS) || s.is(BlockTags.SLABS) || s.is(BlockTags.FENCES) || s.is(BlockTags.DOORS) || s.is(BlockTags.WOOL) || s.is(BlockTags.CROPS) || s.is(Blocks.FARMLAND) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.TORCH) || s.is(Blocks.CRAFTING_TABLE)
                || s.getBlock() instanceof Homeware.Berry || s.getBlock() instanceof Homeware.Wild || s.is(STEM.get()) || s.is(SHOOT.get())) return true;
        }
        return false;
    }
    private WildFruit() {}
}
