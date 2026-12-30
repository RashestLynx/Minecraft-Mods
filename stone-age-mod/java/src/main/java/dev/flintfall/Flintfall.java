package dev.flintfall;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.Registry;
import net.minecraft.world.item.equipment.*;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

public final class Flintfall implements net.fabricmc.api.ModInitializer {
    public static final String ID = "flintfall";
    static final Reg.Of<Block> BLOCKS = new Reg.Of<>(BuiltInRegistries.BLOCK);
    static final Reg.ItemsOf ITEMS = new Reg.ItemsOf();
    static final Reg.Of<BlockEntityType<?>> BES = new Reg.Of<>(BuiltInRegistries.BLOCK_ENTITY_TYPE);
    static final Reg.Of<EntityType<?>> ENTITIES = new Reg.Of<>(BuiltInRegistries.ENTITY_TYPE);
    static final Reg.Of<DataComponentType<?>> COMPONENTS = new Reg.Of<>(BuiltInRegistries.DATA_COMPONENT_TYPE);

    public static Identifier id(String p) { return Identifier.fromNamespaceAndPath(ID, p); }
    public static Component msg(String key, Object... a) { return Component.translatable("msg." + ID + "." + key, a); }
    public static Item item(String name) {
        Identifier as = Same.AS.get(name); if (as != null) return BuiltInRegistries.ITEM.getValue(as);
        Reg<Item> r = ITEMS.entries.get(name); if (r == null) throw new IllegalArgumentException("No item " + name);
        return r.get();
    }
    static TagKey<Item> repairs(String m) { return TagKey.create(net.minecraft.core.registries.Registries.ITEM, id("repairs/" + m)); }

    public static final TagKey<Item> SCYTHES = TagKey.create(net.minecraft.core.registries.Registries.ITEM, id("scythes"));
    public static final TagKey<Item> KNIVES = TagKey.create(net.minecraft.core.registries.Registries.ITEM, id("knives"));

    // ---- data carried by crucibles and cooking pots ----
    /** Metals that go into a crucible as nuggets, in the order Melt counts them. */
    public static final List<String> PURE = List.of("copper", "tin", "bismuth", "zinc", "silver", "gold");
    /** Which crucible metal a nugget is, or -1. */
    public static int nugget(ItemStack s) {
        if (s.is(Items.GOLD_NUGGET)) return 5;
        for (int i = 0; i < 5; i++) if (s.is(item(PURE.get(i) + "_nugget"))) return i;
        return -1;
    }
    public record Melt(List<Integer> parts, boolean molten) {
        public static final Melt EMPTY = new Melt(List.of(0, 0, 0, 0, 0, 0), false);
        public Melt(int copper, int tin, boolean molten) { this(List.of(copper, tin, 0, 0, 0, 0), molten); }
        private static com.mojang.serialization.codecs.RecordCodecBuilder<Melt, Integer> part(int i) { return Codec.INT.optionalFieldOf(PURE.get(i), 0).forGetter(m -> m.parts.get(i)); }
        public static final Codec<Melt> CODEC = RecordCodecBuilder.create(i -> i.group(part(0), part(1), part(2), part(3), part(4), part(5), Codec.BOOL.fieldOf("molten").forGetter(Melt::molten))
            .apply(i, (a, b, c, d, e, f, m) -> new Melt(List.of(a, b, c, d, e, f), m)));
        public static final StreamCodec<FriendlyByteBuf, Melt> STREAM = StreamCodec.of((b, m) -> { for (int v : m.parts) b.writeVarInt(v); b.writeBoolean(m.molten); },
            b -> { Integer[] v = new Integer[6]; for (int i = 0; i < 6; i++) v[i] = b.readVarInt(); return new Melt(List.of(v), b.readBoolean()); });
        public int total() { int t = 0; for (int v : parts) t += v; return t; }
        public Melt add(int i, int n) { List<Integer> p = new ArrayList<>(parts); p.set(i, p.get(i) + n); return new Melt(List.copyOf(p), false); }
        private boolean mix(double... minMax) { for (int i = 0; i < 6; i++) { double v = parts.get(i) / (double) total(); if (v < minMax[i * 2] - 1e-6 || v > minMax[i * 2 + 1] + 1e-6) return false; } return true; }
        /** The metal this makes, or null when the proportions make nothing useful. */
        public String metal() {
            if (total() == 0) return null;
            for (int i : new int[]{0, 4, 5}) if (parts.get(i) == total()) return PURE.get(i);
            //                   copper    tin       bismuth   zinc      silver    gold
            if (mix(.8, .92,  .08, .2,  0, 0,     0, 0,     0, 0,     0, 0)) return "bronze";
            if (mix(.5, .7,   0, 0,     .1, .2,   .2, .35,  0, 0,     0, 0)) return "bismuth_bronze";
            if (mix(.68, .84, 0, 0,     0, 0,     0, 0,     .08, .16, .08, .16)) return "black_bronze";
            if (mix(.6, .75,  0, 0,     0, 0,     .25, .4,  0, 0,     0, 0)) return "brass";
            if (mix(0, 0,     0, 0,     0, 0,     0, 0,     .4, .6,   .4, .6)) return "electrum";
            return null;
        }
        public int meltingPoint() { return parts.get(0) == total() ? 1084 : 1000; }
        /** Takes one casting (10 nuggets) out, keeping the metal the same kind. */
        public Melt pour() {
            int left = total() - 10; if (left <= 0) return EMPTY;
            String was = metal(); List<Integer> p = new ArrayList<>(); int sum = 0, big = 0;
            for (int i = 0; i < 6; i++) { int v = parts.get(i) == 0 ? 0 : Math.max(1, Math.round(parts.get(i) * left / (float) total())); p.add(v); sum += v; if (parts.get(i) > parts.get(big)) big = i; }
            p.set(big, p.get(big) + left - sum); Melt m = new Melt(List.copyOf(p), true);
            // Rounding a small leftover can push it off the recipe; too little to cast anyway.
            return was != null && was.equals(m.metal()) || left < 10 ? m : new Melt(EMPTY.add(0, left).parts, true);
        }
    }
    public record Stew(int count, int nutrition, float saturation, int servings, String mix) {
        public Stew(int c, int n, float s, int v) { this(c, n, s, v, ""); }
        public static final Stew EMPTY = new Stew(0, 0, 0, 0);
        public static final Codec<Stew> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("count").forGetter(Stew::count), Codec.INT.fieldOf("nutrition").forGetter(Stew::nutrition),
            Codec.FLOAT.fieldOf("saturation").forGetter(Stew::saturation), Codec.INT.fieldOf("servings").forGetter(Stew::servings), Codec.STRING.optionalFieldOf("mix", "").forGetter(Stew::mix)).apply(i, Stew::new));
        public static final StreamCodec<FriendlyByteBuf, Stew> STREAM = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Stew::count, ByteBufCodecs.VAR_INT, Stew::nutrition, ByteBufCodecs.FLOAT, Stew::saturation, ByteBufCodecs.VAR_INT, Stew::servings, ByteBufCodecs.STRING_UTF8, Stew::mix, Stew::new);
    }
    public static final Supplier<DataComponentType<Melt>> MELT = COMPONENTS.register("melt",
        () -> DataComponentType.<Melt>builder().persistent(Melt.CODEC).networkSynchronized(Melt.STREAM).build());
    public static final Supplier<DataComponentType<Stew>> STEW = COMPONENTS.register("stew",
        () -> DataComponentType.<Stew>builder().persistent(Stew.CODEC).networkSynchronized(Stew.STREAM).build());

    // ---- blocks ----
    private static BlockBehaviour.Properties props(MapColor c, float s, SoundType snd) { return Reg.props().mapColor(c).strength(s).sound(snd); }
    private static Reg<ModBlocks.Loose> loose(String n, Supplier<Item> it, SoundType s) {
        return BLOCKS.register(n, () -> new ModBlocks.Loose(it, props(MapColor.NONE, 0, s).noCollision().instabreak().noOcclusion().replaceable().pushReaction(PushReaction.DESTROY)));
    }
    public static final Reg<ModBlocks.Workpiece> WORKPIECE = BLOCKS.register("workpiece", () -> new ModBlocks.Workpiece(props(MapColor.NONE, 0.2f, SoundType.STONE).noOcclusion().noLootTable()));
    public static final Reg<ModBlocks.Kiln> KILN = BLOCKS.register("pit_kiln", () -> new ModBlocks.Kiln(props(MapColor.COLOR_YELLOW, 0.4f, SoundType.GRASS).noOcclusion().noLootTable().lightLevel(s -> s.getValue(ModBlocks.LIT) ? 14 : 0)));
    public static final Reg<ModBlocks.Firepit> FIREPIT = BLOCKS.register("firepit", () -> new ModBlocks.Firepit(props(MapColor.WOOD, 0.6f, SoundType.WOOD).noOcclusion().noLootTable().lightLevel(s -> s.getValue(ModBlocks.LIT) ? 14 : 0)));
    public static final Map<String, Reg<ModBlocks.Mold>> MOLDS = new LinkedHashMap<>();
    public static final Reg<ModBlocks.Storage> BASKET = BLOCKS.register("reed_basket", () -> new ModBlocks.Storage(1, props(MapColor.COLOR_YELLOW, 0.5f, SoundType.GRASS).noOcclusion()));
    public static final Reg<ModBlocks.Storage> VESSEL = BLOCKS.register("storage_vessel", () -> new ModBlocks.Storage(3, props(MapColor.TERRACOTTA_ORANGE, 0.8f, SoundType.DECORATED_POT).noOcclusion()));
    static {
        loose("loose_stone", () -> item("loose_stone"), SoundType.STONE);
        loose("loose_flint", () -> Items.FLINT, SoundType.STONE);
        loose("loose_copper", () -> item("copper_nugget"), SoundType.STONE);
        loose("loose_tin", () -> item("tin_nugget"), SoundType.STONE);
        loose("loose_stick", () -> Items.STICK, SoundType.WOOD);
        for (String m : Patterns.MOLD_SHAPES.keySet()) {
            var b = BLOCKS.register(m + "_mold", () -> new ModBlocks.Mold(m, props(MapColor.TERRACOTTA_ORANGE, 0.5f, SoundType.DECORATED_POT).noOcclusion()));
            MOLDS.put(m, b); ITEMS.registerSimpleBlockItem(b);
        }
        ITEMS.registerSimpleBlockItem(BASKET);
        ITEMS.registerSimpleBlockItem(VESSEL);
        ITEMS.registerSimpleBlockItem(BLOCKS.register("thatch", () -> new Block(props(MapColor.COLOR_YELLOW, 0.5f, SoundType.GRASS))));
        ITEMS.registerSimpleBlockItem(BLOCKS.register("cob", () -> new Block(props(MapColor.DIRT, 1.2f, SoundType.PACKED_MUD))));
    }

    static {
        for (String o : List.of("bismuth")) ITEMS.registerSimpleBlockItem(BLOCKS.register(o + "_ore", () -> new Block(props(MapColor.STONE, 3f, SoundType.STONE).requiresCorrectToolForDrops())));
        ITEMS.registerSimpleBlockItem(BLOCKS.register("brass_lantern", () -> new LanternBlock(props(MapColor.GOLD, 2f, SoundType.LANTERN).noOcclusion().lightLevel(s -> 15).pushReaction(PushReaction.DESTROY))));
        ITEMS.registerSimpleBlockItem(BLOCKS.register("oil_lamp", () -> new ModBlocks.Lamp(props(MapColor.TERRACOTTA_ORANGE, 0.2f, SoundType.DECORATED_POT).noOcclusion().lightLevel(s -> 12))));
        var tiles = BLOCKS.register("shingles", () -> new Block(props(MapColor.TERRACOTTA_ORANGE, 1.5f, SoundType.DECORATED_POT)));
        ITEMS.registerSimpleBlockItem(tiles);
        ITEMS.registerSimpleBlockItem(BLOCKS.register("shingle_stairs", () -> new StairBlock(tiles.get().defaultBlockState(), props(MapColor.TERRACOTTA_ORANGE, 1.5f, SoundType.DECORATED_POT))));
        ITEMS.registerSimpleBlockItem(BLOCKS.register("shingle_slab", () -> new SlabBlock(props(MapColor.TERRACOTTA_ORANGE, 1.5f, SoundType.DECORATED_POT))));
    }

    public static final Supplier<BlockEntityType<ModBlocks.QuernBE>> QUERN_BE = BES.register("quern", () -> Reg.be(ModBlocks.QuernBE::new, dev.livingseasons.age.BronzeAge.QUERN));
    public static final Supplier<BlockEntityType<ModBlocks.WorkpieceBE>> WORKPIECE_BE = BES.register("workpiece", () -> Reg.be(ModBlocks.WorkpieceBE::new, WORKPIECE.get()));
    public static final Supplier<BlockEntityType<ModBlocks.KilnBE>> KILN_BE = BES.register("pit_kiln", () -> Reg.be(ModBlocks.KilnBE::new, KILN.get()));
    public static final Supplier<BlockEntityType<ModBlocks.FirepitBE>> FIREPIT_BE = BES.register("firepit", () -> Reg.be(ModBlocks.FirepitBE::new, FIREPIT.get()));
    public static final Supplier<BlockEntityType<ModBlocks.MoldBE>> MOLD_BE = BES.register("mold", () -> Reg.be(ModBlocks.MoldBE::new, MOLDS.values().stream().map(Reg::get).toArray(Block[]::new)));
    public static final Supplier<BlockEntityType<ModBlocks.StorageBE>> STORAGE_BE = BES.register("storage", () -> Reg.be(ModBlocks.StorageBE::new, BASKET.get(), VESSEL.get(), Homeware.TRUNK.get()));

    public static final Supplier<EntityType<SpearEntity>> SPEAR = ENTITIES.register("spear", () -> EntityType.Builder.<SpearEntity>of(SpearEntity::new, MobCategory.MISC).sized(0.5f, 0.5f).clientTrackingRange(4).updateInterval(20).build(Reg.entityKey()));

    // ---- items ----
    public static final ToolMaterial FLINT = new ToolMaterial(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 70, 2.5f, 0.5f, 5, repairs("flint"));
    public static final ToolMaterial STONE = new ToolMaterial(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 50, 2.2f, 0f, 5, repairs("stone"));
    public static final ToolMaterial COPPER = new ToolMaterial(BlockTags.INCORRECT_FOR_STONE_TOOL, 220, 5f, 1.5f, 10, repairs("copper"));
    public static final ToolMaterial BRONZE = new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 420, 6.5f, 2.5f, 13, repairs("bronze"));

    public static final ToolMaterial BISMUTH = new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 480, 6.7f, 2.5f, 13, repairs("bismuth_bronze"));
    public static final ToolMaterial BLACK = new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 560, 7f, 2.8f, 16, repairs("black_bronze"));
    /** Metals that can be cast into tools. */
    public static final Map<String, ToolMaterial> CAST = new LinkedHashMap<>();
    static { CAST.put("copper", COPPER); CAST.put("bronze", BRONZE); CAST.put("bismuth_bronze", BISMUTH); CAST.put("black_bronze", BLACK); }
    public static Item ingot(String m) { return switch (m) { case "copper" -> Items.COPPER_INGOT; case "gold" -> Items.GOLD_INGOT; case "iron" -> Items.IRON_INGOT; default -> item(m + "_ingot"); }; }

    /** The pictures worn on the body are named like the material. */
    static ArmorMaterial armor(String m, int head, int chest, int legs, int feet, int enchant, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound, String repair) {
        return new ArmorMaterial(15, Map.of(ArmorType.HELMET, head, ArmorType.CHESTPLATE, chest, ArmorType.LEGGINGS, legs, ArmorType.BOOTS, feet, ArmorType.BODY, chest), enchant, sound, 0, 0, repairs(repair),
            net.minecraft.resources.ResourceKey.create(EquipmentAssets.ROOT_ID, id(m)));
    }
    static ArmorMaterial metalArmor(String m, int head, int chest, int legs, int feet, String repair) { return armor(m, head, chest, legs, feet, 9, SoundEvents.ARMOR_EQUIP_CHAIN, repair); }
    public static final ArmorMaterial WICKER = armor("wicker", 1, 2, 2, 1, 5, SoundEvents.ARMOR_EQUIP_LEATHER, "wicker"), BRONZE_ARMOR = metalArmor("bronze", 2, 5, 4, 2, "bronze"),
        BISMUTH_ARMOR = metalArmor("bismuth_bronze", 2, 5, 4, 2, "bismuth_bronze"), BLACK_ARMOR = metalArmor("black_bronze", 2, 6, 4, 2, "black_bronze"), STEEL_ARMOR = metalArmor("steel", 3, 7, 6, 3, "steel"),
        CLOAK_ARMOR = metalArmor("thread", 3, 6, 5, 2, "thread"), WOOL_ARMOR = metalArmor("wool", 1, 2, 2, 1, "wool"), FUR_ARMOR = metalArmor("fur", 1, 3, 2, 1, "fur"), LINEN_ARMOR = metalArmor("linen", 1, 2, 1, 1, "linen");

    private static void simple(String... names) { for (String n : names) ITEMS.registerSimpleItem(n); }
    static {
        for (var e : Map.of("flint", FLINT, "stone", STONE).entrySet()) {
            String m = e.getKey(); ToolMaterial t = e.getValue();
            simple(m + "_axe_head", m + "_knife_blade", m + "_shovel_head", m + "_hoe_head", m + "_spear_head", m + "_arrowheads");
            ITEMS.registerItem(m + "_axe", p -> new ModItems.Chopper(t, 4f, -3.1f, p));
            ITEMS.registerItem(m + "_shovel", p -> new ShovelItem(t, 1.5f, -3f, p));
            ITEMS.registerItem(m + "_hoe", p -> new HoeItem(t, 0f, -3f, p));
            ITEMS.registerItem(m + "_knife", p -> new Item(p.sword(t, 2, -2f)));
            ITEMS.registerItem(m + "_spear", p -> new ModItems.Spear(t, p.sword(t, 3, -2.8f)));
        }
        for (var e : CAST.entrySet()) {
            String m = e.getKey(); ToolMaterial t = e.getValue();
            simple(m + "_axe_head", m + "_pickaxe_head", m + "_shovel_head", m + "_hoe_head", m + "_hammer_head", m + "_blade_head");
            ITEMS.registerItem(m + "_axe", p -> new ModItems.Chopper(t, 6f, -3.1f, p));
            ITEMS.registerItem(m + "_pickaxe", p -> new Item(p.pickaxe(t, 1f, -2.8f)));
            ITEMS.registerItem(m + "_shovel", p -> new ShovelItem(t, 1.5f, -3f, p));
            ITEMS.registerItem(m + "_hoe", p -> new HoeItem(t, -1f, -2f, p));
            ITEMS.registerItem(m + "_hammer", p -> new ModItems.Hammer(t, p.sword(t, 5, -3.2f)));
            ITEMS.registerItem(m + "_blade", p -> new Item(p.sword(t, 3, -2.4f)));
        }
        simple("loose_stone", "copper_nugget", "tin_nugget", "bronze_ingot", "bismuth_nugget", "zinc_nugget", "silver_nugget", "bismuth_bronze_ingot", "black_bronze_ingot", "brass_ingot", "silver_ingot", "electrum_ingot", "dry_grass", "clay_bowl", "shingle", "flour", "dough");
        simple("firewood");
        for (var p : Patterns.BY_MATERIAL.get("clay")) simple(p.item());
        ITEMS.registerItem("cooking_pot", p -> new ModItems.Vessel(p.stacksTo(1)));
        ITEMS.registerItem("crucible", p -> new ModItems.Vessel(p.stacksTo(1)));
        ITEMS.registerItem("firestarter", p -> new Item(p.durability(40)));
        ITEMS.registerItem("herb_poultice", p -> new ModItems.Poultice(p, 3));
        ITEMS.registerItem("wooden_club", p -> new Item(p.sword(ToolMaterial.WOOD, 3, -2.6f)));
        ITEMS.registerItem("meal", p -> new Item(p.stacksTo(1).food(new FoodProperties.Builder().nutrition(6).saturationModifier(0.6f).build()).usingConvertsTo(item("clay_bowl"))));
        for (var t : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS))
        {
            ITEMS.registerItem("wicker_" + t.getName(), p -> new Item(p.humanoidArmor(WICKER, t).durability(t.getDurability(4))));
            ITEMS.registerItem("bismuth_bronze_" + t.getName(), p -> new Item(p.humanoidArmor(BISMUTH_ARMOR, t).durability(t.getDurability(18))));
            ITEMS.registerItem("black_bronze_" + t.getName(), p -> new Item(p.humanoidArmor(BLACK_ARMOR, t).durability(t.getDurability(20))));
            ITEMS.registerItem("bronze_" + t.getName(), p -> new Item(p.humanoidArmor(BRONZE_ARMOR, t).durability(t.getDurability(17))));
        }
    }

    /** A lit firepit or clay oven. */
    public static boolean burns(net.minecraft.world.level.block.state.BlockState s) { return (s.is(FIREPIT.get()) || s.is(Deep.OVEN.get())) && s.getOptionalValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT).orElse(false); }
    /** How long Flintfall's food keeps and how warm its clothes are, in the Stone Age mod's own terms. */
    static void fitIn() {
        for (String n : java.util.List.of("meal", "blueberries", "cranberries", "strawberries", "raspberries", "blackberries", "gooseberries", "lettuce")) dev.livingseasons.world.Spoilage.keep(5, item(n));
        for (String n : java.util.List.of("milk_jug", "apple_juice_jug", "berry_juice_jug", "vegetable_pie", "pear", "cherry", "plum", "peach", "fig", "banana", "mango", "tomato", "cucumber", "bell_pepper", "eggplant")) dev.livingseasons.world.Spoilage.keep(8, item(n));
        for (String n : java.util.List.of("onion", "cabbage", "turnip", "parsnip", "fennel", "corn", "orange", "lime")) dev.livingseasons.world.Spoilage.keep(20, item(n));
        for (var i : ITEMS.getEntries()) { String n = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i.get()).getPath(); if (n.matches(".*(dried|pickled|cheese|cider|wine|mead|ale_|brandy|honey|jam|salted|smoked|poultice|bandage).*")) dev.livingseasons.world.Spoilage.keep(n.startsWith("dried") ? 120 : 0, i.get()); }
        for (String p : java.util.List.of("helmet", "chestplate", "leggings", "boots")) { dev.livingseasons.item.WarmArmor.warm(item("wool_" + p), .2f); dev.livingseasons.item.WarmArmor.warm(item("fur_" + p), .235f); dev.livingseasons.item.WarmArmor.warm(item("linen_" + p), .08f); dev.livingseasons.item.Heat.cool(item("linen_" + p), .2f); dev.livingseasons.item.WarmArmor.warm(item("wicker_" + p), .03f); }
        dev.livingseasons.item.WarmArmor.warm(item("thread_cloak"), .25f);
        for (var r : new net.minecraft.world.item.crafting.RecipeSerializer<?>[]{net.minecraft.world.item.crafting.RecipeSerializer.SHAPED_RECIPE, net.minecraft.world.item.crafting.RecipeSerializer.SHAPELESS_RECIPE, net.minecraft.world.item.crafting.RecipeSerializer.CAMPFIRE_COOKING_RECIPE}) net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization.synchronizeRecipeSerializer(r);
    }
    @Override public void onInitialize() {
        Data.init(); Smithing.init(); Machines.init(); Homestead.init(); Wilds.init(); Cellar.init(); Chisel.init(); Story.init(); Homeware.init(); Deep.init(); Orchard.init(); WildFruit.init(); Comfort.init(); Beasts.init(); Frost.init();
        Reg.all();
        ModEvents.init(); Land.init(); fitIn();
        net.fabricmc.fabric.api.registry.FuelRegistryEvents.BUILD.register((b, c) -> b.add(item("firewood"), 400));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("main"), net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder().title(Component.translatable("itemGroup." + ID)).icon(() -> new ItemStack(item("bronze_hammer")))
            .displayItems((a, out) -> ITEMS.getEntries().forEach(i -> { if (i.get() != Chisel.CARVED.get().asItem()) out.accept(i.get()); })).build());
    }
}
