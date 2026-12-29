package dev.flintfall;

import net.minecraft.world.item.component.Bees;
import java.util.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Pressing, fermenting, distilling, cheese and bees. */
public final class Cellar {
    /** Everything that can be carried in a jug. */
    public static final List<String> SOFT = List.of("milk", "apple_juice", "berry_juice", "honey"), ALCOHOL = List.of("cider", "berry_wine", "mead", "ale", "spirits");
    public static final Map<String, String> FERMENT = Map.of("apple_juice", "cider", "berry_juice", "berry_wine", "honey_water", "mead", "mash", "ale");
    public static final int FERMENT_TICKS = 6000;
    public static final Reg<MobEffect> TIPSY = Wilds.EFFECTS.register("tipsy", () -> new MobEffect(MobEffectCategory.NEUTRAL, 0xd89a3a) {});

    static BlockBehaviour.Properties p(MapColor c, float s, SoundType t) { return Reg.props().mapColor(c).strength(s).sound(t).noOcclusion(); }
    public static final Reg<Press> PRESS = Flintfall.BLOCKS.register("fruit_press", () -> new Press(p(MapColor.WOOD, 1.5f, SoundType.WOOD)));
    public static final Reg<Still> STILL = Flintfall.BLOCKS.register("copper_still", () -> new Still(p(MapColor.COLOR_ORANGE, 1.5f, SoundType.COPPER)));
    public static final Reg<Cheese> CHEESE = Flintfall.BLOCKS.register("raw_cheese", () -> new Cheese(p(MapColor.COLOR_YELLOW, .5f, SoundType.WOOL).randomTicks()));
    public static final Reg<Skep> SKEP = Flintfall.BLOCKS.register("skep", () -> new Skep(p(MapColor.COLOR_YELLOW, .6f, SoundType.GRASS).randomTicks()));
    public static final Supplier<BlockEntityType<PressBE>> PRESS_BE = Flintfall.BES.register("fruit_press", () -> Reg.be(PressBE::new, PRESS.get()));
    public static final Supplier<BlockEntityType<StillBE>> STILL_BE = Flintfall.BES.register("copper_still", () -> Reg.be(StillBE::new, STILL.get()));
    static {
        for (var b : List.of(PRESS, STILL, CHEESE, SKEP)) Flintfall.ITEMS.registerSimpleBlockItem(b);
        for (String f : SOFT) Flintfall.ITEMS.registerItem(f + "_jug", p -> new Drink(false, p.stacksTo(1).usingConvertsTo(Flintfall.item("jug")).food(jug(f.equals("honey") ? 6 : 4), net.minecraft.world.item.component.Consumables.defaultDrink().build())));
        for (String f : ALCOHOL) Flintfall.ITEMS.registerItem(f + "_jug", p -> new Drink(true, p.stacksTo(1).usingConvertsTo(Flintfall.item("jug")).food(jug(f.equals("spirits") ? 1 : 5), net.minecraft.world.item.component.Consumables.defaultDrink().build())));
        for (String n : List.of("curds", "curd_bundle", "beeswax")) Flintfall.ITEMS.registerSimpleItem(n);
        Flintfall.ITEMS.registerItem("cheese", p -> new Item(p.food(new FoodProperties.Builder().nutrition(5).saturationModifier(.9f).build())));
        Flintfall.ITEMS.registerItem("blue_cheese", p -> new Item(p.food(new FoodProperties.Builder().nutrition(7).saturationModifier(1f).build())));
        Flintfall.ITEMS.registerItem("strong_bandage", p -> new ModItems.Poultice(p, 12));
    }
    static FoodProperties jug(int n) { return new FoodProperties.Builder().nutrition(n).saturationModifier(.4f).alwaysEdible().build(); }
    static void init() {}

    static class Drink extends Item {
        final boolean strong;
        Drink(boolean s, Properties p) { super(p); strong = s; }
        @Override public ItemStack finishUsingItem(ItemStack s, Level l, LivingEntity e) {
            if (!l.isClientSide() && strong) {
                var was = e.getEffect(TIPSY.holder(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT)); int a = was == null ? 0 : Math.min(3, was.getAmplifier() + 1);
                e.addEffect(new MobEffectInstance(TIPSY.holder(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT), 20 * 90, a));
                if (a >= 2) e.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 20 * 10 * a));
                if (a >= 3) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20 * 30, 1));
            }
            return super.finishUsingItem(s, l, e);
        }
    }
    public static InteractionResult milk(Player p, Level l, InteractionHand h, net.minecraft.world.entity.Entity at) {
        ItemStack s = p.getItemInHand(h); if (!(at instanceof Cow c) || c.isBaby() || !s.is(Flintfall.item("jug"))) return InteractionResult.PASS;
        p.playSound(SoundEvents.COW_MILK, 1, 1);
        if (!l.isClientSide()) p.setItemInHand(h, ItemUtils.createFilledResult(s, p, new ItemStack(Flintfall.item("milk_jug"))));
        return InteractionResult.SUCCESS;
    }
    /** Swaps one held empty jug for a full one. */
    static void fill(Player p, ItemStack jug, String fluid) { jug.consume(1, p); ModBlocks.give(p, new ItemStack(Flintfall.item(fluid + "_jug"))); }

    // ---- press ----
    public static class Press extends ModBlocks.Worksite implements Machines.Driven {
        Press(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new PressBE(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof PressBE k) k.tick(); }; }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof PressBE b) b.click(p, held); }
    }
    public static class PressBE extends ModBlocks.SyncedBE {
        ItemStack in = ItemStack.EMPTY; String juice = ""; int ready, turns; float power, charge;
        public PressBE(BlockPos p, BlockState s) { super(PRESS_BE.get(), p, s); }
        static String kind(ItemStack s) {
            if (s.is(Items.APPLE) || s.is(Items.MELON_SLICE) || s.is(Flintfall.item("pear"))) return "apple_juice";
            if (s.is(Items.SWEET_BERRIES) || s.is(Items.GLOW_BERRIES) || s.is(Flintfall.item("blueberries")) || s.is(Flintfall.item("cranberries")) || s.is(Orchard.FRUIT)) return "berry_juice";
            if (s.is(Items.HONEYCOMB)) return "honey";
            return s.is(Flintfall.item("curd_bundle")) ? "cheese" : null;
        }
        int batch() { return switch (kind(in)) { case "cheese" -> 1; case "honey" -> 2; default -> 4; }; }
        boolean canPress() { String k = in.isEmpty() ? null : kind(in); return k != null && in.getCount() >= batch() && (k.equals("cheese") || ready == 0 || juice.equals(k) && ready < 4); }
        void click(Player p, ItemStack s) {
            String k = kind(s);
            if (k != null && (in.isEmpty() || ItemStack.isSameItem(in, s) && in.getCount() < 16)) { int n = Math.min(s.getCount(), 16 - in.getCount()); in = new ItemStack(s.getItem(), in.getCount() + n); s.consume(n, p); ModBlocks.sound(level, worldPosition, SoundEvents.WOOD_PLACE, 1.2f); }
            else if (s.is(Flintfall.item("jug")) && ready > 0) { fill(p, s, juice); if (--ready == 0) juice = ""; ModBlocks.sound(level, worldPosition, SoundEvents.BOTTLE_FILL, 1); }
            else if (s.isEmpty() && p.isSecondaryUseActive()) { ModBlocks.give(p, in); in = ItemStack.EMPTY; }
            else if (s.isEmpty() && canPress()) crank();
            sync(); p.displayClientMessage(Flintfall.msg("press", in.getCount(), ready), true);
        }
        void crank() {
            ModBlocks.sound(level, worldPosition, SoundEvents.SLIME_BLOCK_PLACE, .7f);
            if (++turns < 5) return;
            turns = 0; String k = kind(in); in.shrink(batch()); if (in.isEmpty()) in = ItemStack.EMPTY;
            if (k.equals("cheese")) { Block.popResource(level, worldPosition.above(), new ItemStack(CHEESE.get())); Block.popResource(level, worldPosition.above(), new ItemStack(Flintfall.item("linen"))); return; }
            juice = k; ready++;
            if (k.equals("honey")) Block.popResource(level, worldPosition.above(), new ItemStack(Flintfall.item("beeswax")));
        }
        void tick() {
            if (level.getGameTime() % 20 == 0) power = Machines.speed(level, worldPosition);
            if (power > 0 && canPress() && (charge += power) >= 20) { charge = 0; crank(); sync(); }
        }
        @Override List<ItemStack> contents() { return in.isEmpty() ? List.of() : List.of(in); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.store("in", ItemStack.OPTIONAL_CODEC, in); t.putString("juice", juice); t.putInt("ready", ready); t.putInt("turns", turns); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); in = t.read("in", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY); juice = t.getStringOr("juice", ""); ready = t.getIntOr("ready", 0); turns = t.getIntOr("turns", 0); }
    }

    // ---- still ----
    public static class Still extends ModBlocks.Worksite {
        Still(Properties p) { super(p); }
        @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return l.getBlockState(p.below()).is(Flintfall.FIREPIT.get()) || super.canSurvive(s, l, p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new StillBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(2, 0, 2, 14, 15, 14); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof StillBE k) k.tick(); }; }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof StillBE b) b.click(p, held); }
    }
    public static class StillBE extends ModBlocks.SyncedBE {
        static final int BOIL = 1200;
        int wash, spirits, time;
        public StillBE(BlockPos p, BlockState s) { super(STILL_BE.get(), p, s); }
        void click(Player p, ItemStack s) {
            for (String f : ALCOHOL) if (!f.equals("spirits") && s.is(Flintfall.item(f + "_jug")) && wash + spirits < 4) { wash++; s.consume(1, p); ModBlocks.give(p, new ItemStack(Flintfall.item("jug"))); ModBlocks.sound(level, worldPosition, SoundEvents.BOTTLE_EMPTY, 1); sync(); break; }
            if (s.is(Flintfall.item("jug")) && spirits > 0) { fill(p, s, "spirits"); spirits--; ModBlocks.sound(level, worldPosition, SoundEvents.BOTTLE_FILL, 1); sync(); }
            p.displayClientMessage(Flintfall.msg(hot() ? "still" : "still_cold", wash, spirits), true);
        }
        boolean hot() { return level.getBlockEntity(worldPosition.below()) instanceof ModBlocks.FirepitBE f && f.lit() && f.temp > 100; }
        void tick() { if (wash > 0 && hot()) { setChanged(); if (++time >= BOIL) { time = 0; wash--; spirits++; ModBlocks.sound(level, worldPosition, SoundEvents.BREWING_STAND_BREW, 1); sync(); } } }
        @Override List<ItemStack> contents() { return List.of(); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putInt("wash", wash); t.putInt("spirits", spirits); t.putInt("time", time); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); wash = t.getIntOr("wash", 0); spirits = t.getIntOr("spirits", 0); time = t.getIntOr("time", 0); }
    }

    // ---- cheese ----
    public static class Cheese extends Block {
        public static final IntegerProperty AGE = IntegerProperty.create("age", 0, 2); public static final BooleanProperty BLUE = BooleanProperty.create("blue");
        Cheese(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(AGE, 0).setValue(BLUE, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(AGE, BLUE); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(3, 0, 3, 13, 6, 13); }
        @Override protected void randomTick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) { if (r.nextInt(6) == 0) ripen(s, l, p); }
        /** Ripens one step. In a dark cellar it turns into blue cheese. */
        public static void ripen(BlockState s, Level l, BlockPos p) { int a = s.getValue(AGE); if (a < 2) l.setBlock(p, s.setValue(AGE, a + 1).setValue(BLUE, a == 1 && l.getBrightness(LightLayer.SKY, p) == 0), 3); }
    }

    // ---- bees ----
    public static class Skep extends Block {
        public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 2);
        Skep(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(STAGE, 0)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(STAGE); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(3, 0, 3, 13, 12, 13); }
        @Override protected void randomTick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) { if (r.nextInt(5) == 0) work(s, l, p); }
        /** Bees move in from a nearby nest or skep, then make honey, as long as there are flowers and it isn't winter. */
        public static boolean work(BlockState s, Level l, BlockPos p) {
            int st = s.getValue(STAGE); if (st == 2 || Wilds.season(l) == 3) return false;
            int flowers = 0; boolean bees = st == 1;
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-7, -3, -7), p.offset(7, 3, 7))) {
                BlockState b = l.getBlockState(q);
                if (b.is(BlockTags.FLOWERS) || b.is(Homestead.FLAX.get()) && b.getValue(CropBlock.AGE) == 7) flowers++;
                if (b.is(BlockTags.BEEHIVES) || b.is(SKEP.get()) && b.getValue(STAGE) > 0) bees = true;
            }
            if (!bees || flowers < 4) return false;
            l.setBlock(p, s.setValue(STAGE, st + 1), 3); return true;
        }
        @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
            if (s.getValue(STAGE) == 0 || r.nextInt(4) != 0) return;
            l.addParticle(net.minecraft.core.particles.ParticleTypes.WAX_ON, p.getX() + r.nextDouble(), p.getY() + r.nextDouble(), p.getZ() + r.nextDouble(), 0, 0, 0);
            if (r.nextInt(6) == 0) l.playLocalSound(p.getX() + .5, p.getY() + .5, p.getZ() + .5, SoundEvents.BEEHIVE_WORK, SoundSource.BLOCKS, .6f, 1, false);
        }
        @Override protected InteractionResult useItemOn(ItemStack i, BlockState s, Level l, BlockPos p, Player pl, InteractionHand h, BlockHitResult hit) {
            if (!i.is(Flintfall.KNIVES) || s.getValue(STAGE) != 2) return InteractionResult.TRY_WITH_EMPTY_HAND;
            if (!l.isClientSide()) {
                popResource(l, p, new ItemStack(Items.HONEYCOMB, 3)); l.setBlock(p, s.setValue(STAGE, 1), 3);
                i.hurtAndBreak(1, pl, (h).asEquipmentSlot()); pl.hurt(l.damageSources().sting(pl), 1); ModBlocks.sound(l, p, SoundEvents.BEEHIVE_SHEAR, 1);
            }
            return InteractionResult.SUCCESS;
        }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult hit) {
            if (!l.isClientSide()) {
                if (pl.isSecondaryUseActive()) { // carry the colony with you
                    ItemStack i = new ItemStack(this); if (s.getValue(STAGE) > 0) i.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(STAGE, 1));
                    l.removeBlock(p, false); ModBlocks.give(pl, i);
                } else pl.displayClientMessage(Flintfall.msg("skep_" + s.getValue(STAGE)), true);
            }
            return InteractionResult.SUCCESS;
        }
    }
    private Cellar() {}
}
