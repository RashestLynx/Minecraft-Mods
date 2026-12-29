package dev.flintfall;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** Hot metal, anvils and the bloomery. */
public final class Smithing {
    public static final List<String> SHAPES = List.of("axe_head", "pickaxe_head", "shovel_head", "hoe_head", "hammer_head", "blade", "knife_blade", "spear_head", "plate", "chisel_head", "saw_blade", "scythe_head", "prospecting_head", "shear_blade", "arrowheads");
    /** Too soft for tools: these can only be hammered into plates. */
    public static final List<String> SOFT = List.of("silver", "gold", "brass", "electrum");
    public static final List<String> HARD = List.of("copper", "bronze", "bismuth_bronze", "black_bronze", "iron", "steel");
    static ToolMaterial tierOf(String m) { return m.equals("iron") ? ToolMaterial.IRON : m.equals("steel") ? STEEL : Flintfall.CAST.get(m); }
    public static final TagKey<Item> HAMMERS = TagKey.create(net.minecraft.core.registries.Registries.ITEM, Flintfall.id("hammers"));
    public static final long INGOT = Patterns.SHAPES.get("ingot"), BLOOM = 0x003c7e7e7e3c1800L;
    public static final int PER_INGOT = Long.bitCount(INGOT);

    /** A half-finished piece. shape -1 means it can only become an ingot. */
    public record Work(String metal, int shape, long cells, int spare) {
        public static final Codec<Work> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("metal").forGetter(Work::metal), Codec.INT.fieldOf("shape").forGetter(Work::shape),
            Codec.LONG.fieldOf("cells").forGetter(Work::cells), Codec.INT.fieldOf("spare").forGetter(Work::spare)).apply(i, Work::new));
        public static final StreamCodec<FriendlyByteBuf, Work> STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Work::metal, ByteBufCodecs.VAR_INT, Work::shape, ByteBufCodecs.VAR_LONG, Work::cells, ByteBufCodecs.VAR_INT, Work::spare, Work::new);
    }
    public static final Supplier<DataComponentType<Work>> WORK = Flintfall.COMPONENTS.register("work", () -> DataComponentType.<Work>builder().persistent(Work.CODEC).networkSynchronized(Work.STREAM).build());
    /** Game time at which a heated piece is too cold to work. */
    public static final Supplier<DataComponentType<Long>> HOT = Flintfall.COMPONENTS.register("hot", () -> DataComponentType.<Long>builder().persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG).build());

    public static final Map<String, Reg<Anvil>> ANVILS = new LinkedHashMap<>();
    static {
        int t = 1;
        for (String m : List.of("copper", "bronze", "iron")) {
            int tier = t++;
            var b = Flintfall.BLOCKS.register(m + "_anvil", () -> new Anvil(tier, Reg.props().mapColor(MapColor.METAL).strength(3).sound(SoundType.ANVIL).noOcclusion()));
            ANVILS.put(m, b); Flintfall.ITEMS.registerSimpleBlockItem(b);
        }
    }
    public static final Reg<Bloomery> BLOOMERY = Flintfall.BLOCKS.register("bloomery", () -> new Bloomery(Reg.props().mapColor(MapColor.COLOR_RED).strength(2).sound(SoundType.STONE).noOcclusion().lightLevel(s -> s.getValue(ModBlocks.LIT) ? 13 : 0)));
    public static final Supplier<BlockEntityType<AnvilBE>> ANVIL_BE = Flintfall.BES.register("anvil", () -> Reg.be(AnvilBE::new, ANVILS.values().stream().map(Reg::get).toArray(Block[]::new)));
    public static final Supplier<BlockEntityType<BloomeryBE>> BLOOMERY_BE = Flintfall.BES.register("bloomery", () -> Reg.be(BloomeryBE::new, BLOOMERY.get()));

    public static final ToolMaterial STEEL = new ToolMaterial(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1100, 7.5f, 3f, 12, Flintfall.repairs("steel"));
    static {
        Flintfall.ITEMS.registerSimpleBlockItem(BLOOMERY);
        for (String n : List.of("iron_bloom", "blister_steel", "steel_ingot")) Flintfall.ITEMS.registerSimpleItem(n);
        Flintfall.ITEMS.registerItem("unfinished_work", p -> new Item(p.stacksTo(1)));
        for (String m : SOFT) Flintfall.ITEMS.registerSimpleItem(m + "_plate");
        for (String m : HARD) {
            ToolMaterial t = tierOf(m);
            for (String h : List.of("plate", "chisel_head", "saw_blade", "scythe_head")) Flintfall.ITEMS.registerSimpleItem(m + "_" + h);
            Flintfall.ITEMS.registerItem(m + "_chisel", p -> new Chisel.Tool(t, p));
            Flintfall.ITEMS.registerItem(m + "_saw", p -> new ModItems.Hammer(t, p.sword(t, 2, -2.8f)));
            Flintfall.ITEMS.registerItem(m + "_scythe", p -> new HoeItem(t, 1f, -2.8f, p));
            Flintfall.ITEMS.registerSimpleItem(m + "_knife_blade"); Flintfall.ITEMS.registerSimpleItem(m + "_spear_head");
            Flintfall.ITEMS.registerItem(m + "_knife", p -> new Item(p.sword(t, 1, -1.8f)));
            Flintfall.ITEMS.registerItem(m + "_spear", p -> new ModItems.Spear(t, p.sword(t, 3, -2.8f)));
            if (Flintfall.CAST.containsKey(m)) continue;
            for (String h : List.of("axe_head", "pickaxe_head", "shovel_head", "hoe_head", "hammer_head", "blade_head")) Flintfall.ITEMS.registerSimpleItem(m + "_" + h);
            Flintfall.ITEMS.registerItem(m + "_hammer", p -> new ModItems.Hammer(t, p.sword(t, 5, -3.2f)));
            if (m.equals("iron")) continue;
            Flintfall.ITEMS.registerItem("steel_axe", p -> new ModItems.Chopper(t, 5f, -3f, p));
            Flintfall.ITEMS.registerItem("steel_pickaxe", p -> new Item(p.pickaxe(t, 1f, -2.8f)));
            Flintfall.ITEMS.registerItem("steel_shovel", p -> new ShovelItem(t, 1.5f, -3f, p));
            Flintfall.ITEMS.registerItem("steel_hoe", p -> new HoeItem(t, -3f, 0f, p));
            Flintfall.ITEMS.registerItem("steel_blade", p -> new Item(p.sword(t, 3, -2.4f)));
        }
        for (var t : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS))
            Flintfall.ITEMS.registerItem("steel_" + t.getName(), p -> new Item(p.humanoidArmor(Flintfall.STEEL_ARMOR, t).durability(t.getDurability(28))));
    }
    public static void init() {}

    // ---- heat ----
    public static String metal(ItemStack s) {
        for (String m : HARD) if (s.is(Flintfall.ingot(m))) return m;
        for (String m : SOFT) if (s.is(Flintfall.ingot(m))) return m;
        if (s.is(Flintfall.item("iron_bloom"))) return "iron";
        if (s.is(Flintfall.item("blister_steel"))) return "steel";
        Work w = s.get(WORK.get());
        return w == null ? null : w.metal();
    }
    public static int heatFor(String m) { return switch (m) { case "copper" -> 550; case "iron" -> 900; case "steel" -> 1000; default -> 600; }; }
    public static boolean hot(ItemStack s, Level l) { Long h = s.get(HOT.get()); return h != null && h > l.getGameTime(); }
    /** Rounded so pieces heated together still stack. */
    public static void heat(ItemStack s, Level l) { s.set(HOT.get(), (l.getGameTime() / 600 + 5) * 600); }
    public static int tier(String m) { return switch (m) { case "iron" -> 2; case "steel" -> 3; default -> 1; }; }
    public static Component metalName(String m) { return Component.translatable("metal.flintfall." + m); }

    // ---- anvil ----
    public static class Anvil extends ModBlocks.Worksite {
        final int tier;
        Anvil(int t, Properties p) { super(p); tier = t; }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new AnvilBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.or(box(3, 0, 3, 13, 5, 13), box(0, 5, 0, 16, 10, 16)); }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof AnvilBE a) a.click(p, held, hit.getLocation().subtract(Vec3.atLowerCornerOf(pos))); }
    }
    public static class AnvilBE extends ModBlocks.SyncedBE {
        String metal = ""; int shape, spare; long cells, hotUntil; boolean touched;
        public AnvilBE(BlockPos p, BlockState s) { super(ANVIL_BE.get(), p, s); }
        long target() { return shape < 0 ? INGOT : Patterns.SHAPES.get(SHAPES.get(shape)); }
        ItemStack result() {
            if (shape < 0) return new ItemStack(metal.equals("iron") ? Items.IRON_INGOT : Flintfall.item("steel_ingot"));
            String s = SHAPES.get(shape);
            return new ItemStack(Flintfall.item(metal + "_" + (s.equals("blade") ? "blade_head" : s)), s.equals("arrowheads") ? 6 : 1);
        }
        boolean isHot() { return level.getGameTime() < hotUntil; }
        void say(Player p, String k, Object... a) { if (p != null) p.displayClientMessage(Flintfall.msg(k, a), true); }
        void click(Player p, ItemStack s, Vec3 at) {
            String m = metal(s);
            if (metal.isEmpty()) {
                if (m == null) { say(p, "anvil_empty"); return; }
                if (tier(m) > ((Anvil) getBlockState().getBlock()).tier) { say(p, "anvil_weak", metalName(m)); return; }
                if (!hot(s, level)) { say(p, "too_cold"); return; }
                Work w = s.get(WORK.get());
                boolean raw = s.is(Flintfall.item("iron_bloom")) || s.is(Flintfall.item("blister_steel"));
                metal = m; hotUntil = s.get(HOT.get()); touched = w != null;
                shape = w != null ? w.shape() : raw ? -1 : SOFT.contains(m) ? 8 : 0; cells = w != null ? w.cells() : raw ? BLOOM : INGOT; spare = w != null ? w.spare() : 0;
                s.consume(1, p); ModBlocks.sound(level, worldPosition, SoundEvents.ANVIL_PLACE, 1.6f); sync(); tell(p); return;
            }
            if (p.isSecondaryUseActive()) { if (!touched && shape >= 0 && !SOFT.contains(metal)) { shape = (shape + 1) % SHAPES.size(); sync(); } tell(p); return; }
            if (s.is(HAMMERS)) { if (hit(at.x * 8 - .5, at.z * 8 - .5, p)) s.hurtAndBreak(1, p, net.minecraft.world.entity.EquipmentSlot.MAINHAND); return; }
            if (metal.equals(m) && s.get(WORK.get()) == null && shape >= 0 && !s.is(Flintfall.item("iron_bloom")) && !s.is(Flintfall.item("blister_steel"))) {
                if (!hot(s, level)) { say(p, "too_cold"); return; }
                spare += PER_INGOT; touched = true; s.consume(1, p); ModBlocks.sound(level, worldPosition, SoundEvents.ANVIL_PLACE, 1.6f); sync(); return;
            }
            if (s.isEmpty()) { ItemStack o = piece(); clear(); ModBlocks.give(p, o); return; }
            tell(p);
        }
        void tell(Player p) { say(p, isHot() ? "pattern" : "reheat", result().getHoverName()); }
        /** One hammer blow: pushes spare metal toward where the shape still needs it. p is null for a machine. */
        boolean hit(double x, double z, Player p) {
            if (metal.isEmpty()) return false;
            if (!isHot()) { say(p, "reheat", result().getHoverName()); return false; }
            boolean any = false;
            for (int i = 0; i < 2; i++) {
                long miss = target() & ~cells, extra = cells & ~target();
                if (miss != 0) {
                    int to = ModBlocks.WorkpieceBE.nearest(miss, x, z, 99);
                    if (extra != 0) cells &= ~(1L << ModBlocks.WorkpieceBE.nearest(extra, to % 8, to / 8, 99));
                    else if (spare > 0) spare--;
                    else { if (!any) say(p, "more_metal"); break; }
                    cells |= 1L << to;
                } else if (extra != 0) cells &= ~(1L << ModBlocks.WorkpieceBE.nearest(extra, x, z, 99));
                any = true;
            }
            if (!any) return false;
            touched = true;
            ModBlocks.sound(level, worldPosition, SoundEvents.ANVIL_LAND, 1.5f + level.random.nextFloat() * .3f);
            ((ServerLevel) level).sendParticles(ParticleTypes.LAVA, worldPosition.getX() + .5, worldPosition.getY() + .75, worldPosition.getZ() + .5, 2, .2, .05, .2, 0);
            if (cells == target()) {
                ItemStack r = result(); clear();
                if (p != null) ModBlocks.give(p, r); else Block.popResourceFromFace(level, worldPosition, Direction.UP, r);
            } else sync();
            return true;
        }
        void clear() { metal = ""; shape = spare = 0; cells = 0; touched = false; sync(); }
        ItemStack piece() {
            if (metal.isEmpty()) return ItemStack.EMPTY;
            ItemStack o;
            if (touched) { o = new ItemStack(Flintfall.item("unfinished_work")); o.set(WORK.get(), new Work(metal, shape, cells, spare)); }
            else o = new ItemStack(shape < 0 ? Flintfall.item(metal.equals("iron") ? "iron_bloom" : "blister_steel") : Flintfall.ingot(metal));
            if (isHot()) o.set(HOT.get(), hotUntil);
            return o;
        }
        @Override List<ItemStack> contents() { return metal.isEmpty() ? List.of() : List.of(piece()); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putString("metal", metal); t.putInt("shape", shape); t.putInt("spare", spare); t.putLong("cells", cells); t.putLong("hot", hotUntil); t.putBoolean("touched", touched); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); metal = t.getStringOr("metal", ""); shape = Math.min(t.getIntOr("shape", 0), SHAPES.size() - 1); spare = t.getIntOr("spare", 0); cells = t.getLongOr("cells", 0); hotUntil = t.getLongOr("hot", 0); touched = t.getBooleanOr("touched", false); }
    }

    // ---- bloomery ----
    public static class Bloomery extends ModBlocks.Worksite {
        Bloomery(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(ModBlocks.LIT, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(ModBlocks.LIT); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new BloomeryBE(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof BloomeryBE k) k.tick(); }; }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) { if (s.getValue(ModBlocks.LIT)) { ModBlocks.smoke(l, p, r, 1.1); l.addParticle(ParticleTypes.FLAME, p.getX() + .5, p.getY() + 1.05, p.getZ() + .5, 0, .04, 0); } }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof BloomeryBE a) a.click(p, held); }
    }
    public static class BloomeryBE extends ModBlocks.SyncedBE {
        int iron, ingots, coal, time;
        public BloomeryBE(BlockPos p, BlockState s) { super(BLOOMERY_BE.get(), p, s); }
        boolean lit() { return getBlockState().getValue(ModBlocks.LIT); }
        int needCoal() { return iron + ingots * 2; }
        int burn() { return ingots > 0 ? 20 * 180 : 20 * 90; }
        void click(Player p, ItemStack s) {
            if (lit()) { p.displayClientMessage(Flintfall.msg("kiln_time", (burn() - time) / 20), true); return; }
            int n = 0;
            if (s.is(Items.RAW_IRON) && ingots == 0) iron += n = Math.min(s.getCount(), 8 - iron);
            else if (s.is(Items.IRON_INGOT) && iron == 0) ingots += n = Math.min(s.getCount(), 8 - ingots);
            else if (s.is(Items.CHARCOAL) || s.is(Items.COAL)) coal += n = Math.min(s.getCount(), 16 - coal);
            else if (s.isEmpty() && needCoal() + coal > 0) { for (ItemStack i : contents()) ModBlocks.give(p, i.copy()); iron = ingots = coal = 0; sync(); return; }
            else if (needCoal() > 0 && coal >= needCoal()) {
                Boolean ok = ModBlocks.spark(s, p, level, worldPosition);
                if (ok != null) { if (ok) { coal -= needCoal(); time = 0; level.setBlock(worldPosition, getBlockState().setValue(ModBlocks.LIT, true), 3); sync(); } return; }
            }
            if (n > 0) { s.consume(n, p); ModBlocks.sound(level, worldPosition, SoundEvents.STONE_PLACE, 1); sync(); }
            p.displayClientMessage(needCoal() > 0 && coal >= needCoal() ? Flintfall.msg("kiln_ready") : Flintfall.msg("bloomery", iron, ingots, coal, needCoal()), true);
        }
        void tick() {
            if (!lit()) return;
            setChanged();
            if (++time < burn()) return;
            ItemStack o = new ItemStack(Flintfall.item(ingots > 0 ? "blister_steel" : "iron_bloom"), iron + ingots);
            iron = ingots = time = 0;
            level.setBlock(worldPosition, getBlockState().setValue(ModBlocks.LIT, false), 3); sync();
            heat(o, level);
            Block.popResourceFromFace(level, worldPosition, Direction.UP, o);
            ModBlocks.sound(level, worldPosition, SoundEvents.FIRE_EXTINGUISH, .8f);
        }
        @Override List<ItemStack> contents() {
            List<ItemStack> o = new ArrayList<>();
            if (iron > 0) o.add(new ItemStack(Items.RAW_IRON, iron));
            if (ingots > 0) o.add(new ItemStack(Items.IRON_INGOT, ingots));
            if (coal > 0) o.add(new ItemStack(Items.CHARCOAL, coal));
            return o;
        }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putInt("iron", iron); t.putInt("ingots", ingots); t.putInt("coal", coal); t.putInt("time", time); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); iron = t.getIntOr("iron", 0); ingots = t.getIntOr("ingots", 0); coal = t.getIntOr("coal", 0); time = t.getIntOr("time", 0); }
    }
    private Smithing() {}
}
