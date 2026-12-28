package dev.livingseasons.metal;

import dev.livingfurniture.block.Meals.Need;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Every metal there is in nature, the common mixes, and what is made of them. */
public class Metals {
	/** What may turn up next to a metal, and how often compared to the others. */
	public record Side(Item what, int weight) {
	}

	/** What melts out of raw ore. `ingot` is empty for rare earth: there it is one of the sides every time. */
	public record Ore(Item raw, Item ingot, boolean hot, List<Side> sides) {
	}

	public record Alloy(Item out, int count, boolean hot, List<Need> needs) {
	}

	private static final Map<String, Item> INGOTS = new LinkedHashMap<>();
	/** With an ore of their own: how they are called, in the order of the creative tab. */
	private static final List<String> ORE_NAMES = List.of("aluminum", "tin", "zinc", "lead", "silver", "nickel", "manganese", "magnesium", "lithium", "chromium", "titanium", "molybdenum", "tungsten", "platinum", "uranium", "rare_earth");
	/** The rest of nature's metals. They come out of the ore of others. */
	private static final List<String> SIDE_NAMES = List.of("sodium", "potassium", "rubidium", "cesium", "beryllium", "calcium", "strontium", "barium", "radium", "scandium", "vanadium", "cobalt", "zirconium", "niobium", "ruthenium", "rhodium", "palladium", "cadmium", "hafnium", "tantalum", "rhenium", "osmium", "iridium", "mercury", "gallium", "indium", "thallium", "bismuth", "antimony", "thorium", "lanthanum", "cerium", "praseodymium", "neodymium", "samarium", "europium", "gadolinium", "terbium", "dysprosium", "holmium", "erbium", "thulium", "ytterbium", "lutetium", "yttrium");
	private static final List<String> ALLOY_NAMES = List.of("titanium_alloy", "chromoly_steel", "stainless_steel", "inconel", "alnico", "duralumin", "nichrome", "bronze", "cupronickel", "sterling_silver", "rose_gold", "pewter", "hard_lead", "tungsten_steel", "neodymium_magnet", "invar", "brass", "steel", "electrum", "solder", "tungsten_carbide");
	private static final List<String> PARTS = List.of("gun_barrel", "long_barrel", "heavy_barrel", "receiver", "light_receiver", "bolt", "trigger_group", "spring", "grip", "stock", "magazine", "scope", "casing", "bullet_tip");
	/** In the order of the creative tab. */
	private static final List<Item> TAB = new ArrayList<>();
	public static final List<Block> ORE_BLOCKS = new ArrayList<>();
	public static final List<Item> SPEARS = new ArrayList<>();

	public static final Block ARC_FURNACE = register("arc_furnace", ArcFurnaceBlock::new, Properties.of().mapColor(MapColor.COLOR_GRAY).strength(3.5F, 6).sound(SoundType.IRON).noOcclusion()
		.lightLevel(s -> s.getValue(ArcFurnaceBlock.LIT) ? 14 : 0).pushReaction(PushReaction.BLOCK));
	public static final BlockEntityType<ArcFurnaceEntity> ARC_FURNACES = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("arc_furnace"),
		FabricBlockEntityTypeBuilder.create(ArcFurnaceEntity::new, ARC_FURNACE).build());
	public static final Block GUNSMITH_TABLE = register("gunsmith_table", GunsmithTableBlock::new, Properties.of().mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion().ignitedByLava());

	/** Crafting that only works on the gunsmith's table. */
	public static final RecipeType<CraftingRecipe> GUNSMITHING = Registry.register(BuiltInRegistries.RECIPE_TYPE, LivingSeasons.id("gunsmithing"), new RecipeType<CraftingRecipe>() {
		@Override
		public String toString() {
			return "living_seasons:gunsmithing";
		}
	});
	public static final RecipeSerializer<GunsmithRecipe> GUNSMITH_RECIPE = Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, LivingSeasons.id("gunsmithing"), new GunsmithRecipe.Serializer());
	/** No page of the recipe book shows these: an ordinary crafting table could not make them. */
	public static final RecipeBookCategory GUNSMITH_PAGE = Registry.register(BuiltInRegistries.RECIPE_BOOK_CATEGORY, LivingSeasons.id("gunsmithing"), new RecipeBookCategory());

	static {
		TAB.add(ARC_FURNACE.asItem());
		TAB.add(GUNSMITH_TABLE.asItem());
		for (String o : ORE_NAMES) {
			ORE_BLOCKS.add(register(o + "_ore", Block::new, Properties.ofFullCopy(Blocks.IRON_ORE)));
			ORE_BLOCKS.add(register("deepslate_" + o + "_ore", Block::new, Properties.ofFullCopy(Blocks.DEEPSLATE_IRON_ORE)));
		}
		ORE_BLOCKS.forEach(b -> TAB.add(b.asItem()));
		for (String o : ORE_NAMES) item("raw_" + o);
		for (List<String> names : List.of(ORE_NAMES, SIDE_NAMES, ALLOY_NAMES)) for (String m : names) {
			if (!m.equals("rare_earth")) INGOTS.put(m, item(m.equals("mercury") || m.equals("neodymium_magnet") ? m : m + "_ingot"));
		}
		for (List<String> names : List.of(ORE_NAMES, ALLOY_NAMES)) for (String m : names) {
			if (!m.equals("rare_earth") && !m.equals("neodymium_magnet")) TAB.add(register(m + "_block", Block::new, Properties.ofFullCopy(Blocks.IRON_BLOCK)).asItem());
		}
		PARTS.forEach(Metals::item);
		spear("lead", 140, 1, 8, 1.2F, 1.0F, 0);
		spear("aluminum", 220, 1, 12, 0.75F, 0.75F, 0);
		spear("bronze", 320, 2, 14, 0.9F, 0.9F, 1);
		spear("silver", 180, 2, 22, 0.85F, 0.85F, 1);
		spear("platinum", 450, 2, 25, 0.95F, 1.0F, 1);
		spear("steel", 800, 3, 12, 1.0F, 1.0F, 2);
		spear("stainless_steel", 1100, 3, 13, 1.0F, 1.0F, 2);
		spear("titanium", 1300, 3, 14, 0.85F, 0.95F, 2);
		spear("titanium_alloy", 1700, 4, 14, 0.9F, 1.05F, 2);
		spear("uranium", 600, 4, 10, 1.2F, 1.2F, 2);
		spear("tungsten", 1900, 4, 9, 1.25F, 1.25F, 3);
		spear("tungsten_carbide", 2500, 5, 10, 1.2F, 1.3F, 3);
	}

	/** The bigger ones come first. */
	public static final List<Alloy> ALLOYS = List.of(
		alloy("titanium_alloy", 5, false, new Need(3, of("titanium")), new Need(1, of("aluminum")), new Need(1, of("vanadium"))),
		alloy("chromoly_steel", 5, true, new Need(3, of("steel")), new Need(1, of("chromium")), new Need(1, of("molybdenum"))),
		alloy("stainless_steel", 4, false, new Need(2, of("steel")), new Need(1, of("chromium")), new Need(1, of("nickel"))),
		alloy("inconel", 4, true, new Need(2, of("nickel")), new Need(1, of("chromium")), new Need(1, of("molybdenum"))),
		alloy("alnico", 3, false, new Need(1, of("aluminum")), new Need(1, of("nickel")), new Need(1, of("cobalt"))),
		alloy("duralumin", 4, false, new Need(3, of("aluminum")), new Need(1, Items.COPPER_INGOT)),
		alloy("nichrome", 4, false, new Need(3, of("nickel")), new Need(1, of("chromium"))),
		alloy("bronze", 4, false, new Need(3, Items.COPPER_INGOT), new Need(1, of("tin"))),
		alloy("cupronickel", 4, false, new Need(3, Items.COPPER_INGOT), new Need(1, of("nickel"))),
		alloy("sterling_silver", 4, false, new Need(3, of("silver")), new Need(1, Items.COPPER_INGOT)),
		alloy("rose_gold", 4, false, new Need(3, Items.GOLD_INGOT), new Need(1, Items.COPPER_INGOT)),
		alloy("pewter", 4, false, new Need(3, of("tin")), new Need(1, of("antimony"))),
		alloy("hard_lead", 4, false, new Need(3, of("lead")), new Need(1, of("antimony"))),
		alloy("tungsten_steel", 3, true, new Need(2, of("steel")), new Need(1, of("tungsten"))),
		alloy("neodymium_magnet", 3, false, new Need(2, Items.IRON_INGOT), new Need(1, of("neodymium"))),
		alloy("invar", 3, false, new Need(2, Items.IRON_INGOT), new Need(1, of("nickel"))),
		alloy("brass", 3, false, new Need(2, Items.COPPER_INGOT), new Need(1, of("zinc"))),
		alloy("steel", 2, false, new Need(2, Items.IRON_INGOT), new Need(1, Items.COAL)),
		alloy("electrum", 2, false, new Need(1, Items.GOLD_INGOT), new Need(1, of("silver"))),
		alloy("solder", 2, false, new Need(1, of("tin")), new Need(1, of("lead"))),
		alloy("tungsten_carbide", 1, true, new Need(1, of("tungsten")), new Need(1, Items.COAL)));

	public static final List<Ore> ORES = List.of(
		ore("aluminum", false, new Side(of("gallium"), 3), new Side(of("scandium"), 1)),
		ore("tin", false, new Side(of("indium"), 3), new Side(of("niobium"), 2), new Side(of("tantalum"), 2)),
		ore("zinc", false, new Side(of("cadmium"), 4), new Side(of("gallium"), 2), new Side(of("indium"), 2)),
		ore("lead", false, new Side(of("silver"), 3), new Side(of("bismuth"), 3), new Side(of("thallium"), 1)),
		ore("silver", false, new Side(of("mercury"), 4), new Side(of("antimony"), 2)),
		ore("nickel", false, new Side(of("cobalt"), 4), new Side(of("palladium"), 1)),
		ore("manganese", false, new Side(of("barium"), 3), new Side(of("cobalt"), 2)),
		ore("magnesium", false, new Side(of("calcium"), 5), new Side(of("strontium"), 2), new Side(of("barium"), 2)),
		ore("lithium", false, new Side(of("sodium"), 5), new Side(of("potassium"), 5), new Side(of("beryllium"), 2), new Side(of("rubidium"), 1), new Side(of("cesium"), 1)),
		ore("chromium", false, new Side(of("vanadium"), 3)),
		ore("titanium", false, new Side(of("vanadium"), 3), new Side(of("zirconium"), 4), new Side(of("hafnium"), 1), new Side(of("scandium"), 1)),
		ore("molybdenum", true, new Side(of("rhenium"), 2)),
		ore("tungsten", true, new Side(of("bismuth"), 2), new Side(of("tantalum"), 2)),
		ore("platinum", false, new Side(of("palladium"), 4), new Side(of("rhodium"), 2), new Side(of("ruthenium"), 2), new Side(of("iridium"), 2), new Side(of("osmium"), 2)),
		ore("uranium", false, new Side(of("thorium"), 4), new Side(of("radium"), 1)),
		ore("rare_earth", false, new Side(of("lanthanum"), 1), new Side(of("cerium"), 1), new Side(of("praseodymium"), 1), new Side(of("neodymium"), 1), new Side(of("samarium"), 1), new Side(of("europium"), 1), new Side(of("gadolinium"), 1), new Side(of("terbium"), 1), new Side(of("dysprosium"), 1), new Side(of("holmium"), 1), new Side(of("erbium"), 1), new Side(of("thulium"), 1), new Side(of("ytterbium"), 1), new Side(of("lutetium"), 1), new Side(of("yttrium"), 1), new Side(of("thorium"), 1)));

	public static Item of(String metal) {
		return INGOTS.get(metal);
	}

	/** One of these, the heavier ones more often. */
	public static Item pick(List<Side> sides, RandomSource random) {
		int at = random.nextInt(sides.stream().mapToInt(Side::weight).sum());
		for (Side s : sides) if ((at -= s.weight) < 0) return s.what;
		throw new IllegalStateException();
	}

	private static Ore ore(String name, boolean hot, Side... sides) {
		return new Ore(BuiltInRegistries.ITEM.getValue(LivingSeasons.id("raw_" + name)), of(name), hot, List.of(sides));
	}

	private static Alloy alloy(String name, int count, boolean hot, Need... needs) {
		return new Alloy(of(name), count, hot, List.of(needs));
	}

	private static Item item(String name) {
		Item i = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), Item::new, new Item.Properties());
		TAB.add(i);
		return i;
	}

	/** A spear with a tip of that metal: for how many stabs, how much stronger than bare wood, how well it takes enchanting, seconds a stab, how hard a charge hits, and how good it is, 0 to 3. */
	private static void spear(String metal, int lasts, float damage, int magic, float seconds, float charge, int tier) {
		String name = metal + "_spear";
		ToolMaterial m = new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, lasts, 6, damage, magic, TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/" + name)));
		// How long to hold it first, then for how long and how fast it unseats, pushes and hurts. Like copper, iron, diamond and netherite.
		float[] t = new float[][]{{0.65F, 4, 9, 8.25F, 12.5F}, {0.6F, 2.5F, 8, 6.75F, 11.25F}, {0.5F, 3, 7.5F, 6.5F, 10}, {0.4F, 2.5F, 7, 5.5F, 8.75F}}[tier];
		Item i = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), Item::new, new Item.Properties().spear(m, seconds, charge, t[0], t[1], t[2], t[3], 5.1F, t[4], 4.6F));
		TAB.add(i);
		SPEARS.add(i);
	}

	private static Block register(String name, Function<Properties, Block> factory, Properties props) {
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), factory, props);
		Items.registerBlock(b);
		return b;
	}

	public static void init() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, LivingSeasons.id("metals"), FabricItemGroup.builder().title(Component.translatable("itemGroup.living_seasons.metals"))
			.icon(() -> new ItemStack(of("steel"))).displayItems((params, out) -> TAB.forEach(out::accept)).build());
		for (String o : ORE_NAMES) {
			BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES, ResourceKey.create(Registries.PLACED_FEATURE, LivingSeasons.id(o + "_ore")));
		}
	}
}
