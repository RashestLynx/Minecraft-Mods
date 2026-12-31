package dev.livingseasons.lab;

import dev.livingfurniture.block.Meals.Need;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.*;
import java.util.function.Function;

/** Everything of the laboratory: what the machines make, and what is made of that. */
public class Chemistry {
	/** What comes out: one of these, the heavier ones more often. */
	public record Out(List<Item> what, List<Integer> weight, int count) {
		ItemStack pick(RandomSource random) {
			int at = random.nextInt(weight.stream().mapToInt(i -> i).sum());
			for (int i = 0; i < what.size(); i++) if ((at -= weight.get(i)) < 0) return new ItemStack(what.get(i), count);
			throw new IllegalStateException();
		}
	}

	/** The first thing that comes out is what it is about, the others are left over. */
	public record Recipe(Kind kind, List<Out> outs, List<Need> needs) {
	}

	/** In the order of the creative tab. */
	private static final List<Item> TAB = new ArrayList<>();
	public static final Map<Kind, Block> MACHINES = new EnumMap<>(Kind.class);
	private static final List<String> PLAIN = List.of("gas_tank", "salt", "plastic", "battery", "enriched_uranium", "fuel_rod", "hydrogen_tank", "helium_tank", "boron", "carbon", "nitrogen_tank", "oxygen_tank", "fluorine_tank", "neon_tank", "silicon", "phosphorus",
		"sulfur", "chlorine_tank", "argon_tank", "germanium", "arsenic", "selenium", "bromine", "krypton_tank", "technetium", "tellurium", "iodine", "xenon_tank", "promethium", "polonium", "astatine", "radon_tank",
		"francium", "actinium", "protactinium", "neptunium", "plutonium", "americium", "curium", "berkelium", "californium", "einsteinium", "fermium", "mendelevium", "nobelium", "lawrencium", "rutherfordium", "dubnium",
		"seaborgium", "bohrium", "hassium", "meitnerium", "darmstadtium", "roentgenium", "copernicium", "nihonium", "flerovium", "moscovium", "livermorium", "tennessine", "oganesson");

	static {
		for (Kind k : Kind.values()) MACHINES.put(k, register(k.id(), p -> new MachineBlock(p, k), Properties.of().mapColor(MapColor.COLOR_GRAY).strength(3.5F, 6).sound(SoundType.IRON).noOcclusion()
			.lightLevel(s -> s.getValue(MachineBlock.LIT) ? 10 : 0).pushReaction(PushReaction.BLOCK)));
	}

	public static final BlockEntityType<MachineEntity> MACHINE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("machine"),
		FabricBlockEntityTypeBuilder.create(MachineEntity::new, MACHINES.values().toArray(Block[]::new)).build());
	public static final Block NUKE = register("nuke", p -> new NukeBlock(p, Nukes.NUKE, true), bomb());
	public static final Block HYDROGEN_BOMB = register("hydrogen_bomb", p -> new NukeBlock(p, Nukes.HYDROGEN, true), bomb());
	public static final Block MINI_NUKE = register("mini_nuke", p -> new NukeBlock(p, Nukes.MINI, true), bomb());
	public static final Block NEUTRON_BOMB = register("neutron_bomb", p -> new NukeBlock(p, Nukes.NUKE, false), bomb());
	public static final Block GIANT_NUKE = register("giant_nuke", p -> new NukeBlock(p, Nukes.GIANT, true), bomb());
	public static final BlockEntityType<NukeEntity> BOMB = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("nuke"),
		FabricBlockEntityTypeBuilder.create(NukeEntity::new, NUKE, HYDROGEN_BOMB, MINI_NUKE, NEUTRON_BOMB, GIANT_NUKE).build());
	public static final Block GLOW_STICK = register("glow_stick", GlowStickBlock::new, Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).instabreak().sound(SoundType.CANDLE).noOcclusion().noCollision().lightLevel(s -> 12).pushReaction(PushReaction.DESTROY));
	public static final Block PERIODIC_TABLE = register("periodic_table", PeriodicTableBlock::new, Properties.of().mapColor(MapColor.WOOD).strength(1).sound(SoundType.WOOD).noOcclusion().noCollision().ignitedByLava().pushReaction(PushReaction.DESTROY));

	static {
		PLAIN.forEach(n -> item(n, Item::new, new Item.Properties()));
	}

	public static final Item FERTILIZER = item("fertilizer", LabItems.Fertilizer::new, new Item.Properties());
	public static final Item MEDICINE = item("medicine", LabItems.Medicine::new, new Item.Properties().stacksTo(16));
	public static final Item DRY_ICE = item("dry_ice", LabItems.DryIce::new, new Item.Properties());
	public static final Item GEIGER_COUNTER = item("geiger_counter", Item::new, new Item.Properties().stacksTo(1));
	/** Mask, suit, pants and boots. */
	public static final Map<EquipmentSlot, Item> HAZMAT = new EnumMap<>(EquipmentSlot.class);

	static {
		ArmorMaterial m = new ArmorMaterial(12, Map.of(ArmorType.HELMET, 1, ArmorType.CHESTPLATE, 3, ArmorType.LEGGINGS, 2, ArmorType.BOOTS, 1), 9, SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0,
			TagKey.create(Registries.ITEM, LivingSeasons.id("repairs_hazmat")), ResourceKey.create(EquipmentAssets.ROOT_ID, LivingSeasons.id("hazmat")));
		HAZMAT.put(EquipmentSlot.HEAD, item("gas_mask", Item::new, new Item.Properties().humanoidArmor(m, ArmorType.HELMET)));
		HAZMAT.put(EquipmentSlot.CHEST, item("hazmat_suit", Item::new, new Item.Properties().humanoidArmor(m, ArmorType.CHESTPLATE)));
		HAZMAT.put(EquipmentSlot.LEGS, item("hazmat_pants", Item::new, new Item.Properties().humanoidArmor(m, ArmorType.LEGGINGS)));
		HAZMAT.put(EquipmentSlot.FEET, item("hazmat_boots", Item::new, new Item.Properties().humanoidArmor(m, ArmorType.BOOTS)));
	}

	/** Makes whoever carries it ill. */
	public static final Set<Item> RADIOACTIVE = new HashSet<>(List.of("enriched_uranium", "fuel_rod", "radium_ingot", "radon_tank", "polonium", "astatine", "francium", "actinium", "protactinium", "neptunium", "plutonium", "americium", "curium", "berkelium", "californium", "einsteinium",
		"fermium", "promethium", "technetium", "mendelevium", "nobelium", "lawrencium", "rutherfordium", "dubnium", "seaborgium", "bohrium", "hassium", "meitnerium", "darmstadtium", "roentgenium", "copernicium", "nihonium",
		"flerovium", "moscovium", "livermorium", "tennessine", "oganesson").stream().map(Chemistry::named).toList());

	/** The first one that fits is made. */
	public static final List<Recipe> RECIPES = List.of(
		make(Kind.CHEMISTRY_LAB, List.of("fertilizer 8", "gas_tank"), "nitrogen_tank", "phosphorus", "potassium_ingot"),
		make(Kind.CHEMISTRY_LAB, List.of("medicine 4", "gas_tank"), "oxygen_tank", "carbon", "minecraft:sugar"),
		make(Kind.CHEMISTRY_LAB, List.of("dry_ice 4", "gas_tank"), "oxygen_tank", "carbon", "minecraft:ice"),
		make(Kind.CHEMISTRY_LAB, List.of("plastic 4", "gas_tank"), "hydrogen_tank", "carbon 2"),
		make(Kind.CHEMISTRY_LAB, List.of("glow_stick 4"), "plastic", "phosphorus"),
		make(Kind.CHEMISTRY_LAB, List.of("battery 2"), "lithium_ingot", "carbon", "minecraft:copper_ingot"),
		make(Kind.CHEMISTRY_LAB, List.of("bromine", "gas_tank"), "chlorine_tank", "salt 8", "minecraft:glass_bottle"),
		make(Kind.CHEMISTRY_LAB, List.of("silicon 2"), "minecraft:sand 4", "minecraft:coal"),
		make(Kind.CHEMISTRY_LAB, List.of("salt 2", "minecraft:bucket"), "minecraft:water_bucket"),
		make(Kind.CHEMISTRY_LAB, List.of("radon_tank"), "radium_ingot", "gas_tank"),
		make(Kind.CHEMISTRY_LAB, List.of("polonium | astatine | francium | actinium | protactinium"), "uranium_ingot 4"),
		make(Kind.CHEMISTRY_LAB, List.of("polonium | astatine | francium | actinium | protactinium"), "thorium_ingot 4"),
		make(Kind.CHEMISTRY_LAB, List.of("arsenic"), "minecraft:raw_copper 8"),
		make(Kind.CHEMISTRY_LAB, List.of("iodine"), "minecraft:dried_kelp 8"),
		make(Kind.CHEMISTRY_LAB, List.of("boron"), "minecraft:clay_ball 8"),
		make(Kind.CHEMISTRY_LAB, List.of("phosphorus"), "minecraft:bone_meal 4"),
		make(Kind.CHEMISTRY_LAB, List.of("germanium"), "raw_zinc 4"),
		make(Kind.CHEMISTRY_LAB, List.of("selenium"), "raw_silver 4"),
		make(Kind.CHEMISTRY_LAB, List.of("tellurium"), "minecraft:raw_gold 4"),
		make(Kind.CHEMISTRY_LAB, List.of("sulfur"), "minecraft:gunpowder 2"),
		make(Kind.CHEMISTRY_LAB, List.of("carbon"), "minecraft:coal"),
		make(Kind.CHEMISTRY_LAB, List.of("carbon"), "minecraft:charcoal"),
		make(Kind.AIR_SEPARATOR, List.of("nitrogen_tank 40 | oxygen_tank 30 | argon_tank 12 | neon_tank 8 | krypton_tank 6 | xenon_tank 4"), "gas_tank"),
		make(Kind.ELECTROLYZER, List.of("hydrogen_tank 2", "oxygen_tank", "minecraft:bucket"), "minecraft:water_bucket", "gas_tank 3"),
		make(Kind.ELECTROLYZER, List.of("chlorine_tank", "sodium_ingot"), "salt 2", "gas_tank"),
		make(Kind.ELECTROLYZER, List.of("fluorine_tank"), "minecraft:amethyst_shard 2", "gas_tank"),
		make(Kind.GAS_WELL, List.of("helium_tank"), "gas_tank"),
		make(Kind.CENTRIFUGE, List.of("enriched_uranium"), "uranium_ingot 4"),
		make(Kind.NUCLEAR_REACTOR, List.of("neptunium", "gas_tank"), "uranium_ingot", "hydrogen_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("plutonium", "gas_tank"), "neptunium", "hydrogen_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("americium", "gas_tank"), "plutonium", "oxygen_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("curium", "gas_tank"), "plutonium", "helium_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("berkelium", "gas_tank"), "americium", "helium_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("californium", "gas_tank"), "curium", "helium_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("einsteinium", "gas_tank"), "californium", "hydrogen_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("fermium", "gas_tank"), "einsteinium", "hydrogen_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("technetium", "gas_tank"), "molybdenum_ingot", "hydrogen_tank"),
		make(Kind.NUCLEAR_REACTOR, List.of("promethium", "gas_tank"), "neodymium_ingot", "hydrogen_tank"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("mendelevium"), "einsteinium", "boron"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("nobelium"), "curium", "carbon"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("lawrencium"), "californium", "boron"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("rutherfordium"), "californium", "carbon"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("dubnium"), "californium", "phosphorus"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("seaborgium"), "californium", "sulfur"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("bohrium"), "bismuth_ingot", "chromium_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("hassium"), "lead_ingot", "minecraft:iron_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("meitnerium"), "bismuth_ingot", "minecraft:iron_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("darmstadtium"), "lead_ingot", "nickel_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("roentgenium"), "bismuth_ingot", "nickel_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("copernicium"), "lead_ingot", "zinc_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("nihonium"), "bismuth_ingot", "zinc_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("flerovium"), "plutonium", "calcium_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("moscovium"), "americium", "calcium_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("livermorium"), "curium", "calcium_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("tennessine"), "berkelium", "calcium_ingot"),
		make(Kind.PARTICLE_ACCELERATOR, List.of("oganesson"), "californium", "calcium_ingot"));

	/** The big mushroom cloud, all of it. How far the blast reached is passed where others have a speed. */
	public static final SimpleParticleType NUKE_CLOUD = FabricParticleTypes.simple(true);

	/** "sugar", "gas_tank": ours first, then the game's own. */
	public static Item named(String name) {
		return BuiltInRegistries.ITEM.getOptional(name.contains(":") ? Identifier.parse(name) : LivingSeasons.id(name)).orElseThrow(() -> new IllegalArgumentException(name));
	}

	private static Recipe make(Kind kind, List<String> outs, String... needs) {
		return new Recipe(kind, outs.stream().map(Chemistry::out).toList(), Arrays.stream(needs).map(n -> new Need(number(n), named(n.split(" ")[0]))).toList());
	}

	private static int number(String s) {
		String[] p = s.split(" ");
		return p.length > 1 ? Integer.parseInt(p[1]) : 1;
	}

	/** "salt 2", or "neon_tank 8 | argon_tank 12" for one of several. */
	private static Out out(String s) {
		List<String> any = List.of(s.split(" \\| "));
		return new Out(any.stream().map(a -> named(a.split(" ")[0])).toList(), any.stream().map(Chemistry::number).toList(), any.size() == 1 ? number(s) : 1);
	}

	private static Properties bomb() {
		return Properties.of().mapColor(MapColor.COLOR_GREEN).strength(3, 1200).sound(SoundType.IRON).noOcclusion().lightLevel(s -> s.getValue(NukeBlock.LIT) ? 7 : 0).pushReaction(PushReaction.BLOCK);
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties props) {
		Item i = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), factory, props);
		TAB.add(i);
		return i;
	}

	private static Block register(String name, Function<Properties, Block> factory, Properties props) {
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), factory, props);
		TAB.add(Items.registerBlock(b));
		return b;
	}

	/** How much of the radiation gets through to somebody: nothing with mask, suit, pants and boots on. */
	public static float exposed(LivingEntity e) {
		float f = 1;
		for (var piece : HAZMAT.entrySet()) if (e.getItemBySlot(piece.getKey()).is(piece.getValue())) f -= 0.25F;
		return f;
	}

	public static void init() {
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id("nuke_cloud"), NUKE_CLOUD);
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, LivingSeasons.id("chemistry"), FabricItemGroup.builder().title(Component.translatable("itemGroup.living_seasons.chemistry"))
			.icon(() -> new ItemStack(MACHINES.get(Kind.CHEMISTRY_LAB))).displayItems((params, out) -> TAB.forEach(out::accept)).build());
		Nukes.init();
		Radiation.init();
		Elements.init();
	}
}
