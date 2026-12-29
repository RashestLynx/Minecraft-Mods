package dev.flintfall;

import com.mojang.serialization.Codec;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;

/** Fruit trees that follow the seasons, and pot meals named after what goes in them. */
public final class Orchard {
    public static final List<String> FRUITS = List.of("pear", "cherry", "plum", "peach", "fig");
    public static final TagKey<Item> FRUIT = TagKey.create(net.minecraft.core.registries.Registries.ITEM, Flintfall.id("orchard_fruit")), GRAIN = TagKey.create(net.minecraft.core.registries.Registries.ITEM, Flintfall.id("pot_grains"));
    public static final Map<String, Reg<FruitLeaves>> LEAVES = new LinkedHashMap<>();
    /** One letter per food in a pot or meal: f, v, g, p, d, or e for egg. */
    public static final Supplier<DataComponentType<String>> MIX = Flintfall.COMPONENTS.register("meal_mix", () -> DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build());
    static FoodProperties food(int n, float s) { return new FoodProperties.Builder().nutrition(n).saturationModifier(s).build(); }
    static {
        for (String f : FRUITS) {
            LEAVES.put(f, Flintfall.BLOCKS.register(f + "_leaves", () -> new FruitLeaves(f, Reg.props().mapColor(MapColor.PLANT).strength(.2f).randomTicks().sound(SoundType.GRASS).noOcclusion().isValidSpawn((a, b, c, d) -> false).isSuffocating((a, b, c) -> false).isViewBlocking((a, b, c) -> false).ignitedByLava().pushReaction(PushReaction.DESTROY))));
            Flintfall.ITEMS.registerSimpleBlockItem(LEAVES.get(f));
            var key = ResourceKey.create(Registries.CONFIGURED_FEATURE, Flintfall.id(f + "_tree"));
            Flintfall.ITEMS.registerSimpleBlockItem(Flintfall.BLOCKS.register(f + "_sapling", () -> new SaplingBlock(new TreeGrower("flintfall_" + f, Optional.empty(), Optional.of(key), Optional.empty()), Reg.props().mapColor(MapColor.PLANT).noCollision().randomTicks().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)) {}));
            Flintfall.ITEMS.registerItem(f, p -> new Item(p.food(food(4, .4f))));
        }
        // Those of the trees that grow by themselves, see WildFruit.
        for (String n : List.of("orange", "mango", "lime", "banana")) Flintfall.ITEMS.registerItem(n, p -> new Item(p.food(food(4, .4f))));
        Flintfall.ITEMS.registerItem("pine_nuts", p -> new Item(p.food(food(3, .7f), net.minecraft.world.item.component.Consumables.defaultFood().consumeSeconds(.8f).build())));
        for (String n : List.of("raw_jam", "venison")) Flintfall.ITEMS.registerItem(n, p -> new Item(n.equals("venison") ? p.food(food(3, .3f)) : p));
        Flintfall.ITEMS.registerItem("cooked_venison", p -> new Item(p.food(food(8, .8f))));
        Flintfall.ITEMS.registerItem("jam", p -> new Item(p.stacksTo(16).usingConvertsTo(Flintfall.item("jug")).food(new FoodProperties.Builder().nutrition(6).saturationModifier(.7f).build())));
        Flintfall.ITEMS.registerItem("roasted_peanuts", p -> new Item(p.food(food(4, .7f))));
    }
    static void init() {}

    /** Bare in winter, in blossom in spring, bearing fruit from summer into autumn. */
    public static class FruitLeaves extends TintedParticleLeavesBlock {
        public static final IntegerProperty FRUITING = IntegerProperty.create("fruiting", 0, 2);
        final String fruit;
        FruitLeaves(String f, Properties p) { super(.01f, p); fruit = f; registerDefaultState(defaultBlockState().setValue(FRUITING, 0)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(FRUITING); }
        @Override protected boolean isRandomlyTicking(BlockState s) { return true; }
        @Override protected void randomTick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) {
            super.randomTick(s, l, p, r); BlockState now = l.getBlockState(p);
            if (now.is(this) && r.nextInt(3) == 0) season(now, l, p, Wilds.season(l), r.nextInt(3) == 0);
        }
        /** Moves one leaf block along with the year. Only some leaves set fruit. */
        public static void season(BlockState s, Level l, BlockPos p, int season, boolean sets) {
            int f = s.getValue(FRUITING), to = switch (season) { case 0 -> f == 2 ? 0 : sets ? 1 : f; case 1, 2 -> f == 1 ? 2 : f; default -> 0; };
            if (to != f) l.setBlock(p, s.setValue(FRUITING, to), 2);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult h) {
            if (s.getValue(FRUITING) != 2) return InteractionResult.PASS;
            if (!l.isClientSide()) { ModBlocks.give(pl, new ItemStack(Flintfall.item(fruit), 1 + l.random.nextInt(2))); l.setBlock(p, s.setValue(FRUITING, 0), 2); ModBlocks.sound(l, p, SoundEvents.CAVE_VINES_PICK_BERRIES, 1); }
            return InteractionResult.SUCCESS;
        }
    }

    // ---- pot meals ----
    /** Nutrition of something that can go in a cooking pot, or 0. */
    static int potFood(ItemStack s) {
        if (s.is(Flintfall.item("meal"))) return 0;
        var f = s.get(DataComponents.FOOD); return f != null ? f.nutrition() : s.is(GRAIN) || s.is(Items.EGG) ? 3 : 0;
    }
    static String letter(ItemStack s) {
        if (s.is(Items.EGG)) return "e"; if (s.is(GRAIN)) return "g";
        for (var e : Deep.GROUP_TAGS.entrySet()) if (s.is(e.getValue())) return e.getKey().substring(0, 1);
        return "p";
    }
    static List<String> groups(String mix) { List<String> o = new ArrayList<>(); for (String g : Deep.GROUPS) if (mix.indexOf(g.charAt(0)) >= 0 || g.equals("protein") && mix.indexOf('e') >= 0) o.add(g); return o; }
    /** Soup, stew, porridge, scramble or compote, by whichever food there is most of. */
    public static String dish(String mix) {
        String best = "stew"; int n = 0;
        for (var e : List.of(Map.entry('p', "stew"), Map.entry('v', "soup"), Map.entry('g', "porridge"), Map.entry('e', "scramble"), Map.entry('f', "compote"))) { int c = (int) mix.chars().filter(x -> x == e.getKey()).count(); if (c > n) { n = c; best = e.getValue(); } }
        return best;
    }
    static void label(ItemStack meal, String mix) { if (mix.isEmpty()) return; meal.set(MIX.get(), mix); meal.set(DataComponents.ITEM_NAME, Component.translatable("item.flintfall.meal." + dish(mix))); }
    private Orchard() {}
}
