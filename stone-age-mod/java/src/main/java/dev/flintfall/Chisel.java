package dev.flintfall;

import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;

/** Carving any solid block into custom shapes, on an 8x8x8 grid. */
public final class Chisel {
    public static final int N = 8;
    public static final Supplier<DataComponentType<Integer>> SIZE = Flintfall.COMPONENTS.register("chisel_size", () -> DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final Reg<Carved> CARVED = Flintfall.BLOCKS.register("chiseled_block", () -> new Carved(Reg.props().mapColor(MapColor.STONE).strength(1f).noOcclusion().dynamicShape().noLootTable().isValidSpawn((a, b, c, d) -> false).isSuffocating((a, b, c) -> false).isViewBlocking((a, b, c) -> false)));
    public static final Supplier<BlockEntityType<CarvedBE>> CARVED_BE = Flintfall.BES.register("chiseled_block", () -> Reg.be(CarvedBE::new, CARVED.get()));
    static { Flintfall.ITEMS.registerItem("chiseled_block", p -> new CarvedItem(CARVED.get(), p)); }
    static void init() {}

    public static boolean at(long[] v, int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < N && y < N && z < N && (v[y] >>> (z * N + x) & 1) != 0; }
    /** What the model needs: the block it was carved from and what is left of it. */
    public record Look(BlockState src, long[] cells) {}

    static boolean carvable(BlockState s, Level l, BlockPos p) { return !s.hasBlockEntity() && s.isCollisionShapeFullBlock(l, p) && s.getRenderShape() == RenderShape.MODEL && s.getDestroySpeed(l, p) >= 0 && s.getFluidState().isEmpty(); }

    public static class Tool extends Item {
        Tool(ToolMaterial t, Properties p) { super(p.durability(t.durability() * 6)); }
        static int size(ItemStack s) { return s.getOrDefault(SIZE.get(), 2); }
        @Override public void appendHoverText(ItemStack s, TooltipContext c, net.minecraft.world.item.component.TooltipDisplay td, java.util.function.Consumer<Component> o, TooltipFlag f) { o.accept(Flintfall.msg("chisel_size", size(s))); }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (!l.isClientSide()) { int n = size(s) == 4 ? 1 : size(s) * 2; s.set(SIZE.get(), n); p.displayClientMessage(Flintfall.msg("chisel_size", n), true); }
            return InteractionResult.SUCCESS;
        }
        @Override public InteractionResult useOn(UseOnContext c) {
            Level l = c.getLevel(); BlockPos p = c.getClickedPos(); BlockState s = l.getBlockState(p); Player pl = c.getPlayer();
            if (pl == null || !pl.mayBuild()) return InteractionResult.PASS;
            boolean add = pl.isSecondaryUseActive();
            if (!(s.getBlock() instanceof Carved) && (add || !carvable(s, l, p))) return InteractionResult.PASS;
            if (l.isClientSide()) return InteractionResult.SUCCESS;
            if (!(s.getBlock() instanceof Carved)) {
                l.setBlock(p, CARVED.get().defaultBlockState(), 3);
                if (l.getBlockEntity(p) instanceof CarvedBE b) { b.src = s; Arrays.fill(b.cells, -1L); }
            }
            if (!(l.getBlockEntity(p) instanceof CarvedBE b)) return InteractionResult.PASS;
            Vec3 n = Vec3.atLowerCornerOf(c.getClickedFace().getUnitVec3i()).scale(add ? .01 : -.01), h = c.getClickLocation().subtract(Vec3.atLowerCornerOf(p)).add(n);
            if (b.carve(h, size(c.getItemInHand()), add)) { l.playSound(null, p, b.src.getSoundType().getHitSound(), SoundSource.BLOCKS, .8f, 1.3f); c.getItemInHand().hurtAndBreak(1, pl, (c.getHand()).asEquipmentSlot()); }
            return InteractionResult.CONSUME;
        }
    }
    static class CarvedItem extends BlockItem {
        CarvedItem(Block b, Properties p) { super(b, p); }
        @Override public Component getName(ItemStack s) {
            var data = s.get(DataComponents.BLOCK_ENTITY_DATA); CompoundTag t = data == null ? new CompoundTag() : data.copyTagWithoutId();
            if (!t.contains("src")) return super.getName(s);
            return Component.translatable("block.flintfall.chiseled_of", t.read("src", BlockState.CODEC).orElse(Blocks.STONE.defaultBlockState()).getBlock().getName());
        }
    }
    public static class Carved extends Block implements EntityBlock {
        Carved(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new CarvedBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return l.getBlockEntity(p) instanceof CarvedBE b ? b.shape() : Shapes.block(); }
        @Override protected boolean propagatesSkylightDown(BlockState s) { return true; }
        @Override public ItemStack getCloneItemStack(LevelReader l, BlockPos p, BlockState s, boolean data) { return l.getBlockEntity(p) instanceof CarvedBE b ? b.item(l.registryAccess()) : super.getCloneItemStack(l, p, s, data); }
        @Override public BlockState playerWillDestroy(Level l, BlockPos p, BlockState s, Player pl) {
            if (!l.isClientSide() && !pl.isCreative() && l.getBlockEntity(p) instanceof CarvedBE b) popResource(l, p, b.item(l.registryAccess()));
            return super.playerWillDestroy(l, p, s, pl);
        }
    }
    public static class CarvedBE extends ModBlocks.SyncedBE {
        public BlockState src = Blocks.STONE.defaultBlockState(); public long[] cells = new long[N]; private VoxelShape shape;
        public CarvedBE(BlockPos p, BlockState s) { super(CARVED_BE.get(), p, s); Arrays.fill(cells, -1L); }
        public boolean carve(Vec3 h, int size, boolean add) {
            int x = (int) Math.floor(h.x * N), y = (int) Math.floor(h.y * N), z = (int) Math.floor(h.z * N);
            if (Math.min(x, Math.min(y, z)) < 0 || Math.max(x, Math.max(y, z)) >= N) return false;
            x -= x % size; y -= y % size; z -= z % size; boolean any = false;
            for (int b = y; b < y + size; b++) { long was = cells[b]; for (int c = z; c < z + size; c++) for (int a = x; a < x + size; a++) { long m = 1L << (c * N + a); cells[b] = add ? cells[b] | m : cells[b] & ~m; } any |= was != cells[b]; }
            if (!any) return false;
            shape = null; boolean empty = true; for (long v : cells) empty &= v == 0;
            if (empty) level.removeBlock(worldPosition, false); else sync();
            return true;
        }
        VoxelShape shape() {
            if (shape != null) return shape;
            // Greedy boxes keep the number of pieces small.
            long[] left = cells.clone(); VoxelShape o = Shapes.empty(); double k = 1.0 / N;
            for (int y = 0; y < N; y++) for (int z = 0; z < N; z++) for (int x = 0; x < N; x++) {
                if (!at(left, x, y, z)) continue;
                int x1 = x + 1, z1 = z + 1, y1 = y + 1;
                while (x1 < N && full(left, x1, x1 + 1, y, y + 1, z, z + 1)) x1++;
                while (z1 < N && full(left, x, x1, y, y + 1, z1, z1 + 1)) z1++;
                while (y1 < N && full(left, x, x1, y1, y1 + 1, z, z1)) y1++;
                for (int b = y; b < y1; b++) for (int c = z; c < z1; c++) for (int a = x; a < x1; a++) left[b] &= ~(1L << (c * N + a));
                o = Shapes.joinUnoptimized(o, Shapes.box(x * k, y * k, z * k, x1 * k, y1 * k, z1 * k), BooleanOp.OR);
            }
            return shape = o.isEmpty() ? Shapes.block() : o.optimize();
        }
        static boolean full(long[] v, int x0, int x1, int y0, int y1, int z0, int z1) { for (int y = y0; y < y1; y++) for (int z = z0; z < z1; z++) for (int x = x0; x < x1; x++) if (!at(v, x, y, z)) return false; return true; }
        ItemStack item(HolderLookup.Provider r) { ItemStack i = new ItemStack(CARVED.get()); i.set(DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.TypedEntityData.of(getType(), saveCustomOnly(r))); return i; }
        @Override List<ItemStack> contents() { return List.of(); }
        @Override public Object getRenderData() { return new Look(src, cells.clone()); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.store("src", BlockState.CODEC, src); t.store("cells", Codec.LONG.listOf(), Arrays.stream(cells).boxed().toList()); }
        @Override protected void loadAdditional(ValueInput t) {
            super.loadAdditional(t); src = t.read("src", BlockState.CODEC).orElse(src);
            long[] v = t.read("cells", Codec.LONG.listOf()).orElse(List.of()).stream().mapToLong(x -> x).toArray(); if (v.length == N) cells = v; shape = null;
            if (level != null && level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
        }
    }
    private Chisel() {}
}
