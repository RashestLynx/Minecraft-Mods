package dev.flintfall;

import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.level.storage.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** Food that spoils and ways to keep it, hides, flax, cloth and bags. */
public final class Homestead {
    public static final int BUCKET = 12000;

    public static final Reg<Barrel> BARREL = Flintfall.BLOCKS.register("barrel", () -> new Barrel(Reg.props().mapColor(MapColor.WOOD).strength(1.2f).sound(SoundType.WOOD).noOcclusion()));
    public static final Supplier<BlockEntityType<BarrelBE>> BARREL_BE = Flintfall.BES.register("barrel", () -> Reg.be(BarrelBE::new, BARREL.get()));
    public static final Reg<Flax> FLAX = Flintfall.BLOCKS.register("flax", () -> new Flax(Reg.props().mapColor(MapColor.PLANT).noCollision().randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY)));
    static {
        Flintfall.ITEMS.registerSimpleBlockItem(BARREL);
        for (String n : List.of("salt", "raw_hide", "soaked_hide", "scraped_hide", "fat", "rot", "flax_fibers", "linen", "linen_sail", "rusty_gear")) Flintfall.ITEMS.registerSimpleItem(n);
        Flintfall.ITEMS.registerItem("flax_seeds", p -> new ItemNameBlockItem(FLAX.get(), p));
        Flintfall.ITEMS.registerItem("jug", p -> new Jug(p.stacksTo(16)));
        Flintfall.ITEMS.registerItem("water_jug", p -> new Item(p.stacksTo(1)));
        Flintfall.ITEMS.registerItem("crock", p -> new Crock(p.stacksTo(1)));
        Flintfall.ITEMS.registerItem("cured_meat", p -> new Item(p.food(new FoodProperties.Builder().nutrition(7).saturationModifier(.8f).build())));
        Flintfall.ITEMS.registerItem("pickled_vegetables", p -> new Item(p.food(new FoodProperties.Builder().nutrition(5).saturationModifier(.6f).build())));
        Flintfall.ITEMS.registerItem("linen_bandage", p -> new ModItems.Poultice(p, 6));
        Flintfall.ITEMS.registerItem("linen_sack", p -> new Bag(1, p.stacksTo(1)));
        Flintfall.ITEMS.registerItem("backpack", p -> new Bag(3, p.stacksTo(1)));
        for (var t : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS))
            Flintfall.ITEMS.registerItem("linen_" + t.getName(), p -> new Item(p.humanoidArmor(Flintfall.LINEN_ARMOR, t).durability(t.getDurability(7))));
    }
    public static void init() {}

    /** Metal cools down in the pockets. */
    public static void inventory(Player p) {
        Level l = p.level(); if (p.tickCount % 20 != 0) return;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) { ItemStack a = inv.getItem(i); Long hot = a.get(Smithing.HOT.get()); if (hot != null && hot <= l.getGameTime()) a.remove(Smithing.HOT.get()); }
    }
    public static void tooltip(ItemStack s, Level l, List<Component> to) {
        long now = l.getGameTime();
        if (Smithing.hot(s, l)) to.add(Flintfall.msg("hot", (s.get(Smithing.HOT.get()) - now) / 20).copy().withStyle(net.minecraft.ChatFormatting.GOLD));
        var w = s.get(Smithing.WORK.get());
        if (w != null) to.add(Smithing.metalName(w.metal()).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
    }
    /** Fat animals leave fat. */
    public static void died(LivingEntity m) {
        var t = m.getType();
        if ((t == EntityType.COW || t == EntityType.PIG || t == EntityType.SHEEP) && !m.isBaby() && m.level() instanceof net.minecraft.server.level.ServerLevel l) m.spawnAtLocation(l, new ItemStack(Flintfall.item("fat"), 1 + m.getRandom().nextInt(2)));
    }

    // ---- small items ----
    public static class Jug extends Item {
        Jug(Properties p) { super(p); }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            BlockHitResult r = getPlayerPOVHitResult(l, p, ClipContext.Fluid.SOURCE_ONLY);
            if (r.getType() != HitResult.Type.BLOCK || !l.getFluidState(r.getBlockPos()).is(FluidTags.WATER)) return InteractionResult.PASS;
            p.playSound(SoundEvents.BOTTLE_FILL, 1, .8f);
            return InteractionResult.SUCCESS.heldItemTransformedTo(ItemUtils.createFilledResult(s, p, new ItemStack(Flintfall.item("water_jug"))));
        }
    }
    /** Keeps a cooked meal fresh. Right-click to serve it into clay bowls from your bags. */
    public static class Crock extends Item {
        Crock(Properties p) { super(p); }
        @Override public void appendHoverText(ItemStack s, TooltipContext c, net.minecraft.world.item.component.TooltipDisplay td, java.util.function.Consumer<Component> o, TooltipFlag f) { Component d = ModItems.Vessel.describe(s); if (d != null) o.accept(d); }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h); var w = s.get(Flintfall.STEW.get());
            if (w == null || w.servings() == 0) return InteractionResult.PASS;
            int i = p.getInventory().findSlotMatchingItem(new ItemStack(Flintfall.item("clay_bowl")));
            if (i < 0) { if (!l.isClientSide()) p.displayClientMessage(Flintfall.msg("need_bowl"), true); return InteractionResult.FAIL; }
            if (!l.isClientSide()) { p.getInventory().removeItem(i, 1); serve(s, w, p); }
            return InteractionResult.SUCCESS;
        }
    }
    public static void serve(ItemStack from, Flintfall.Stew w, Player p) {
        ItemStack meal = new ItemStack(Flintfall.item("meal"));
        meal.set(DataComponents.FOOD, new FoodProperties(w.nutrition(), w.saturation(), false)); meal.set(DataComponents.USE_REMAINDER, new net.minecraft.world.item.component.UseRemainder(new ItemStack(Flintfall.item("clay_bowl"))));
        Orchard.label(meal, w.mix()); ModBlocks.give(p, meal);
        if (w.servings() == 1) from.remove(Flintfall.STEW.get()); else from.set(Flintfall.STEW.get(), new Flintfall.Stew(w.count(), w.nutrition(), w.saturation(), w.servings() - 1, w.mix()));
    }
    /** A bag you open from your hand. It can't be moved while open and can't hold other bags. */
    public static class Bag extends Item {
        final int rows;
        Bag(int r, Properties p) { super(p); rows = r; }
        @Override public boolean canFitInsideContainerItems() { return false; }
        @Override public InteractionResult use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (!l.isClientSide()) p.openMenu(new SimpleMenuProvider((id, inv, pl) -> {
                SimpleContainer c = new SimpleContainer(rows * 9);
                s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(c.getItems());
                c.addListener(x -> s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(c.getItems())));
                return new BagMenu(rows == 1 ? MenuType.GENERIC_9x1 : MenuType.GENERIC_9x3, id, inv, c, rows, s, h);
            }, s.getHoverName()));
            return InteractionResult.SUCCESS;
        }
    }
    public static class BagMenu extends ChestMenu {
        final ItemStack bag; final InteractionHand hand;
        BagMenu(MenuType<?> t, int id, Inventory inv, Container c, int rows, ItemStack bag, InteractionHand h) { super(t, id, inv, c, rows); this.bag = bag; hand = h; }
        @Override protected Slot addSlot(Slot s) {
            return super.addSlot(s.container instanceof Inventory ? s : new Slot(s.container, s.getContainerSlot(), s.x, s.y) { @Override public boolean mayPlace(ItemStack i) { return i.getItem().canFitInsideContainerItems(); } });
        }
        @Override public boolean stillValid(Player p) { return p.getItemInHand(hand) == bag; }
        @Override public void clicked(int slot, int button, ClickType type, Player p) {
            if (slot >= 0 && slot < slots.size() && slots.get(slot).getItem() == bag) return;
            if (type == ClickType.SWAP && button >= 0 && button <= 40 && p.getInventory().getItem(button) == bag) return;
            super.clicked(slot, button, type, p);
        }
    }

    // ---- flax ----
    public static class Flax extends CropBlock {
        Flax(Properties p) { super(p); }
        @Override protected ItemLike getBaseSeedId() { return Flintfall.item("flax_seeds"); }
    }

    // ---- barrel ----
    record Brew(String fluid, java.util.function.Predicate<ItemStack> in, String outFluid, String outItem, int ticks) {}
    public static final TagKey<Item> VEG = TagKey.create(net.minecraft.core.registries.Registries.ITEM, Flintfall.id("pickles")), MEAT = TagKey.create(net.minecraft.core.registries.Registries.ITEM, Flintfall.id("cures"));
    public static final List<Brew> BREWS = List.of(
        new Brew("", s -> s.is(Flintfall.item("rot")), "", "compost", 4800), new Brew("water", s -> s.is(Flintfall.item("salt")), "brine", null, 100), new Brew("water", s -> s.is(Items.BONE_MEAL), "lime", null, 100), new Brew("water", s -> s.is(ItemTags.LOGS), "tannin", null, 1200),
        new Brew("water", s -> s.is(Flintfall.item("honey_jug")), "honey_water", null, 100), new Brew("water", s -> s.is(Flintfall.item("flour")), "mash", null, 100), new Brew("milk", s -> s.is(Flintfall.item("salt")), "", "curds", 1200),
        new Brew("brine", s -> s.is(VEG), "", "pickled_vegetables", 2400), new Brew("brine", s -> s.is(MEAT), "", "cured_meat", 2400),
        new Brew("lime", s -> s.is(Flintfall.item("raw_hide")), "", "soaked_hide", 2400), new Brew("tannin", s -> s.is(Flintfall.item("scraped_hide")), "", "minecraft:leather", 2400));
    public static class Barrel extends ModBlocks.Worksite {
        Barrel(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new BarrelBE(p, s); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return box(1, 0, 1, 15, 16, 15); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) { return l.isClientSide() ? null : (a, b, c, d) -> { if (d instanceof BarrelBE k) k.tick(); }; }
        @Override void click(BlockState st, Level l, BlockPos pos, Player p, ItemStack held, BlockHitResult hit) { if (l.getBlockEntity(pos) instanceof BarrelBE b) b.click(p, held); }
    }
    public static class BarrelBE extends ModBlocks.SyncedBE {
        String fluid = ""; ItemStack item = ItemStack.EMPTY; int time, amount;
        public BarrelBE(BlockPos p, BlockState s) { super(BARREL_BE.get(), p, s); }
        Brew brew(ItemStack s) { for (Brew b : BREWS) if (b.fluid().equals(fluid) && b.in().test(s)) return b; return null; }
        void click(Player p, ItemStack s) {
            boolean jug = s.is(Flintfall.item("water_jug"));
            if (fluid.isEmpty() && item.isEmpty() && (jug || s.is(Items.WATER_BUCKET))) {
                fluid = "water"; amount = 4; if (!p.hasInfiniteMaterials()) p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(jug ? Flintfall.item("jug") : Items.BUCKET));
                ModBlocks.sound(level, worldPosition, SoundEvents.BUCKET_EMPTY, 1); sync(); return;
            }
            for (String f : Cellar.SOFT) if (s.is(Flintfall.item(f + "_jug")) && item.isEmpty() && !f.equals("honey") && (fluid.isEmpty() || fluid.equals(f) && amount < 4)) {
                amount = fluid.isEmpty() ? 1 : amount + 1; fluid = f; time = 0; s.consume(1, p); ModBlocks.give(p, new ItemStack(Flintfall.item("jug"))); ModBlocks.sound(level, worldPosition, SoundEvents.BOTTLE_EMPTY, 1); sync(); return;
            }
            if (s.is(Flintfall.item("jug")) && item.isEmpty() && (fluid.equals("water") || Cellar.SOFT.contains(fluid) || Cellar.ALCOHOL.contains(fluid))) {
                Cellar.fill(p, s, fluid); if (!fluid.equals("water") && --amount <= 0) fluid = ""; ModBlocks.sound(level, worldPosition, SoundEvents.BOTTLE_FILL, 1); sync(); return;
            }
            Brew b = brew(s);
            if (b != null && (item.isEmpty() || ItemStack.isSameItem(item, s) && b.outItem() != null && item.getCount() < 16)) {
                int n = b.outItem() == null || b.outItem().equals("curds") ? 1 : Math.min(s.getCount(), 16 - item.getCount());
                item = s.copyWithCount(item.getCount() + n); if (s.is(Flintfall.item("honey_jug"))) ModBlocks.give(p, new ItemStack(Flintfall.item("jug"))); s.consume(n, p); time = 0; ModBlocks.sound(level, worldPosition, SoundEvents.GENERIC_SPLASH, 1.5f); sync();
            } else if (s.isEmpty() && !item.isEmpty()) { ModBlocks.give(p, item); item = ItemStack.EMPTY; time = 0; sync(); return; }
            else if (s.isEmpty() && p.isSecondaryUseActive() && !fluid.isEmpty()) { fluid = ""; sync(); return; }
            if (item.isEmpty() && Cellar.FERMENT.containsKey(fluid)) { p.displayClientMessage(Flintfall.msg("ferment", Component.translatable("fluid.flintfall." + fluid), amount, (Cellar.FERMENT_TICKS - time) / 20), true); return; }
            Brew now = item.isEmpty() ? null : brew(item);
            p.displayClientMessage(now != null ? Flintfall.msg("barrel_time", item.getHoverName(), (now.ticks() - time) / 20) : fluid.isEmpty() ? Flintfall.msg("barrel_empty") : Flintfall.msg("barrel", Component.translatable("fluid.flintfall." + fluid)), true);
        }
        void tick() {
            if (item.isEmpty()) {
                String f = Cellar.FERMENT.get(fluid); if (f == null) return;
                setChanged(); if (++time >= Cellar.FERMENT_TICKS) { time = 0; fluid = f; ModBlocks.sound(level, worldPosition, SoundEvents.BREWING_STAND_BREW, .8f); sync(); }
                return;
            }
            Brew b = brew(item); if (b == null) return;
            setChanged();
            if (++time < b.ticks()) return;
            time = 0; fluid = b.outFluid();
            item = b.outItem() == null ? ItemStack.EMPTY : new ItemStack(b.outItem().contains(":") ? Items.LEATHER : Flintfall.item(b.outItem()), b.outItem().equals("curds") ? amount : item.getCount());
            sync();
        }
        @Override List<ItemStack> contents() { return item.isEmpty() ? List.of() : List.of(item); }
        @Override protected void saveAdditional(ValueOutput t) { super.saveAdditional(t); t.putString("fluid", fluid); t.putInt("amount", amount); t.store("item", ItemStack.OPTIONAL_CODEC, item); t.putInt("time", time); }
        @Override protected void loadAdditional(ValueInput t) { super.loadAdditional(t); fluid = t.getStringOr("fluid", ""); amount = t.contains("amount") ? t.getIntOr("amount", 0) : 4; item = t.read("item", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY); time = t.getIntOr("time", 0); }
    }
    private Homestead() {}
}
