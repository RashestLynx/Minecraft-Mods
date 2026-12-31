package dev.flintfall;

import java.util.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Windmills, axles, gearboxes and the things they drive. */
public final class Machines {
    public static final IntegerProperty SAILS = IntegerProperty.create("sails", 0, 4);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static BlockBehaviour.Properties wood() { return Reg.props().mapColor(MapColor.WOOD).strength(1.2f).sound(SoundType.WOOD).noOcclusion(); }
    public static final Reg<Rotor> ROTOR = Flintfall.BLOCKS.register("windmill_rotor", () -> new Rotor(wood()));
    public static final Reg<Axle> AXLE = Flintfall.BLOCKS.register("wooden_axle", () -> new Axle(wood()));
    public static final Reg<Gearbox> GEARBOX = Flintfall.BLOCKS.register("gearbox", () -> new Gearbox(wood()));
    public static final Reg<Helve> HELVE = Flintfall.BLOCKS.register("helve_hammer", () -> new Helve(wood()));
    public static final Supplier<BlockEntityType<MechBE>> MECH_BE = Flintfall.BES.register("mechanism", () -> Reg.be(MechBE::new, ROTOR.get(), AXLE.get(), GEARBOX.get(), HELVE.get(), Machines.WHEEL.get(), Machines.CLUTCH.get(), Machines.BELLOWS.get()));
    static { for (var b : List.of(ROTOR, AXLE, GEARBOX, HELVE)) Flintfall.ITEMS.registerSimpleBlockItem(b); }
    public static void init() {}
    /** A block that does work when turned. Takes power from any side but the bottom. */
    public interface Driven {}
    public static final Reg<WaterWheel> WHEEL = Flintfall.BLOCKS.register("water_wheel", () -> new WaterWheel(wood()));
    public static final Reg<Clutch> CLUTCH = Flintfall.BLOCKS.register("clutch", () -> new Clutch(wood()));
    public static final Reg<Bellows> BELLOWS = Flintfall.BLOCKS.register("bellows", () -> new Bellows(wood()));
    public static final Reg<Pulverizer> PULVERIZER = Flintfall.BLOCKS.register("pulverizer", () -> new Pulverizer(wood()));
    public static final Supplier<BlockEntityType<PulverizerBE>> PULVERIZER_BE = Flintfall.BES.register("pulverizer", () -> Reg.be(PulverizerBE::new, PULVERIZER.get()));
    static { for (var b : List.of(WHEEL, CLUTCH, BELLOWS, PULVERIZER)) Flintfall.ITEMS.registerSimpleBlockItem(b); }

    /** Whether a block passes turning force through one of its sides. */
    public static boolean connects(BlockState s, Direction d) {
        Block b = s.getBlock();
        if (b instanceof Clutch && !s.getValue(ENGAGED)) return false;
        if (b instanceof WaterWheel) return s.getValue(BlockStateProperties.HORIZONTAL_AXIS) == d.getAxis();
        if (b instanceof Bellows) return s.getValue(FACING) != d;
        if (b instanceof Axle) return s.getValue(BlockStateProperties.AXIS) == d.getAxis();
        if (b instanceof Rotor) return s.getValue(FACING).getOpposite() == d;
        if (b instanceof Helve) return s.getValue(FACING) != d;
        return b instanceof Gearbox || b instanceof Driven && d != Direction.DOWN;
    }
    /** Turning speed of the network this block is part of: all rotors' power shared between everything being driven. */
    public static float speed(Level l, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>(Set.of(start)); ArrayDeque<BlockPos> q = new ArrayDeque<>(seen);
        float power = 0; int load = 0;
        while (!q.isEmpty() && seen.size() < 256) {
            BlockPos p = q.poll(); BlockState s = l.getBlockState(p);
            if (s.getBlock() instanceof Rotor) power += wind(l, p, s);
            if (s.getBlock() instanceof WaterWheel) power += water(l, p, s);
            if (s.getBlock() instanceof Helve || s.getBlock() instanceof Driven) load++;
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (connects(s, d) && !seen.contains(n) && l.isLoaded(n) && connects(l.getBlockState(n), d.getOpposite())) { seen.add(n); q.add(n); }
            }
        }
        float v = power / Math.max(1, load * .6f);
        return Math.min(2, Math.round(v * 20) / 20f);
    }
    public static float wind(Level l, BlockPos p, BlockState s) {
        if (!l.canSeeSky(p.relative(s.getValue(FACING)))) return 0;
        float w = Math.clamp((p.getY() - 64) / 100f, 0, .7f) + (l.dimension() != Level.OVERWORLD ? .5f : .2f + .85f * (float) dev.livingseasons.core.Weather.breeze(dev.livingseasons.core.SeasonClock.current, l.getGameTime(), l.getRainLevel(1)));
        return w * s.getValue(SAILS) / 4;
    }

    /** Flowing water anywhere around the rim turns the wheel; still water does nothing. */
    public static float water(Level l, BlockPos p, BlockState s) {
        Direction side = s.getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X ? Direction.SOUTH : Direction.EAST; int n = 0;
        for (int a = -1; a <= 1; a++) for (int y = -1; y <= 1; y++) { if (a == 0 && y == 0) continue; var f = l.getFluidState(p.relative(side, a).above(y)); if (f.is(net.minecraft.tags.FluidTags.WATER) && !f.isSource()) n++; }
        return Math.min(1, n * .35f);
    }
    public static final BooleanProperty ENGAGED = BooleanProperty.create("engaged");
    public static class WaterWheel extends Mech {
        WaterWheel(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(BlockStateProperties.HORIZONTAL_AXIS); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { var f = c.getClickedFace().getAxis(); return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS, f.isHorizontal() ? f : c.getHorizontalDirection().getClockWise().getAxis()); }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult hit) { if (!l.isClientSide()) pl.displayClientMessage(Flintfall.msg("wheel", Math.round(water(l, p, s) * 100)), true); return InteractionResult.SUCCESS; }
    }
    /** An axle you can disconnect by hand or with redstone. */
    public static class Clutch extends Axle {
        Clutch(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(ENGAGED, true).setValue(BlockStateProperties.POWERED, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(ENGAGED, BlockStateProperties.POWERED); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(2, 2, 2, 14, 14, 14); }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult hit) { if (!l.isClientSide()) { l.setBlock(p, s.cycle(ENGAGED), 3); ModBlocks.sound(l, p, SoundEvents.LEVER_CLICK, 1); } return InteractionResult.SUCCESS; }
        @Override protected void neighborChanged(BlockState s, Level l, BlockPos p, Block b, net.minecraft.world.level.redstone.Orientation q, boolean m) { boolean on = l.hasNeighborSignal(p); if (!l.isClientSide() && on != s.getValue(BlockStateProperties.POWERED)) l.setBlock(p, s.setValue(BlockStateProperties.POWERED, on).setValue(ENGAGED, !on), 3); }
    }
    /** Blows air into the firepit in front of it: hotter and faster. */
    public static class Bellows extends Helve { Bellows(Properties p) { super(p); } }
    public static class Pulverizer extends ModBlocks.Worksite implements Driven {
        Pulverizer(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new PulverizerBE(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof PulverizerBE m) m.tick(); }; }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof PulverizerBE b) b.click(p, held); }
    }
    public static ItemStack crush(ItemStack s) {
        if (s.is(Items.RAW_COPPER)) return new ItemStack(Flintfall.item("copper_nugget"), 9);
        if (s.is(Items.RAW_GOLD)) return new ItemStack(Items.GOLD_NUGGET, 12);
        for (String o : List.of("tin", "bismuth", "zinc", "silver")) if (s.is(Flintfall.item(o + "_ore"))) return new ItemStack(Flintfall.item(o + "_nugget"), 6);
        if (s.is(Items.COBBLESTONE) || s.is(Items.STONE)) return new ItemStack(Items.GRAVEL);
        if (s.is(Items.GRAVEL)) return new ItemStack(Items.SAND);
        if (s.is(Items.BONE)) return new ItemStack(Items.BONE_MEAL, 5);
        return ItemStack.EMPTY;
    }
    public static class PulverizerBE extends ModBlocks.SyncedBE {
        ItemStack in = ItemStack.EMPTY; float power, charge; int blows;
        public PulverizerBE(BlockPos p, BlockState s) { super(PULVERIZER_BE.get(), p, s); }
        void click(Player p, ItemStack s) {
            if (!crush(s).isEmpty() && (in.isEmpty() || ItemStack.isSameItem(in, s) && in.getCount() < 64)) { int n = Math.min(s.getCount(), 64 - in.getCount()); in = new ItemStack(s.getItem(), in.getCount() + n); s.consume(n, p); sync(); }
            else if (s.isEmpty() && !in.isEmpty()) { ModBlocks.give(p, in); in = ItemStack.EMPTY; sync(); return; }
            p.displayClientMessage(Flintfall.msg("pulverizer", in.getCount(), Math.round(power * 100)), true);
        }
        void tick() {
            if (level.getGameTime() % 20 == 0) power = speed(level, worldPosition);
            if (in.isEmpty() || power <= 0 || (charge += power) < 20) return;
            charge = 0; ModBlocks.sound(level, worldPosition, SoundEvents.STONE_BREAK, .6f);
            if (++blows < 3) return;
            blows = 0; ItemStack o = crush(in); in.shrink(1); if (in.isEmpty()) in = ItemStack.EMPTY;
            Block.popResourceFromFace(level, worldPosition, Direction.Plane.HORIZONTAL.getRandomDirection(level.random), o); sync();
        }
        @Override List<ItemStack> contents() { return in.isEmpty() ? List.of() : List.of(in); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.store("in", ItemStack.OPTIONAL_CODEC, in); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); in = t.read("in", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY); }
    }

    public abstract static class Mech extends Block implements EntityBlock {
        Mech(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new MechBE(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof MechBE m) m.tick(); }; }
    }
    public static class Axle extends Mech {
        Axle(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(BlockStateProperties.AXIS); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(BlockStateProperties.AXIS, c.getClickedFace().getAxis()); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return switch (s.getValue(BlockStateProperties.AXIS)) { case X -> box(0, 5, 5, 16, 11, 11); case Y -> box(5, 0, 5, 11, 16, 11); case Z -> box(5, 5, 0, 11, 11, 16); }; }
    }
    public static class Gearbox extends Mech { Gearbox(Properties p) { super(p); } }
    public static class Rotor extends Mech {
        Rotor(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SAILS, 0)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, SAILS); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { Direction f = c.getClickedFace(); return defaultBlockState().setValue(FACING, f.getAxis().isHorizontal() ? f : c.getHorizontalDirection().getOpposite()); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(4, 4, 4, 12, 12, 12); }
        @Override protected InteractionResult useItemOn(ItemStack i, BlockState s, Level l, BlockPos p, Player pl, InteractionHand h, BlockHitResult hit) {
            if (!i.is(Flintfall.item("linen_sail")) || s.getValue(SAILS) == 4) return InteractionResult.TRY_WITH_EMPTY_HAND;
            if (!l.isClientSide()) { l.setBlock(p, s.setValue(SAILS, s.getValue(SAILS) + 1), 3); i.consume(1, pl); ModBlocks.sound(l, p, SoundEvents.WOOL_PLACE, 1); }
            return InteractionResult.SUCCESS;
        }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult hit) {
            if (!l.isClientSide()) pl.displayClientMessage(!l.canSeeSky(p.relative(s.getValue(FACING))) ? Flintfall.msg("no_wind") : Flintfall.msg("rotor", s.getValue(SAILS), Math.round(speed(l, p) * 100)), true);
            return InteractionResult.SUCCESS;
        }
        @Override protected void affectNeighborsAfterRemoval(BlockState s, net.minecraft.server.level.ServerLevel l, BlockPos p, boolean m) {
            if (s.getValue(SAILS) > 0) popResource(l, p, new ItemStack(Flintfall.item("linen_sail"), s.getValue(SAILS)));
            super.affectNeighborsAfterRemoval(s, l, p, m);
        }
    }
    /** Pounds whatever lies on the anvil in front of it. */
    public static class Helve extends Mech {
        Helve(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection()); }
    }
    public static class MechBE extends ModBlocks.SyncedBE {
        float speed, charge;
        public MechBE(BlockPos p, BlockState s) { super(MECH_BE.get(), p, s); }
        void tick() {
            if ((level.getGameTime() + worldPosition.asLong()) % 20 == 0) { float v = speed(level, worldPosition); if (v != speed) { speed = v; sync(); } }
            if (speed <= 0 || !(getBlockState().getBlock() instanceof Helve)) return;
            BlockPos front = worldPosition.relative(getBlockState().getValue(FACING));
            if (getBlockState().getBlock() instanceof Bellows) { if (level.getBlockEntity(front) instanceof ModBlocks.FirepitBE f) f.boost = 30; return; }
            charge += speed;
            if (charge >= 25) {
                charge = 0;
                if (level.getBlockEntity(front) instanceof Smithing.AnvilBE a) a.hit(level.random.nextInt(8), level.random.nextInt(8), null);
            }
        }
        @Override List<ItemStack> contents() { return List.of(); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putFloat("speed", speed); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); speed = t.getFloatOr("speed", 0); }
    }
    private Machines() {}
}
