package dev.livingseasons.castle;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The middle ages, the later half of the Iron Age: what knights wore, and what their castles had. Their weapons are with the others. */
public final class Castle {
	public static final Block GATE = block("castle_gate", CastleGate::new, BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4, 6).sound(SoundType.IRON).requiresCorrectToolForDrops().noOcclusion());
	public static final Block DRAWBRIDGE = block("drawbridge", Drawbridge::new, wood()), PRESS = block("printing_press", PrintingPress::new, wood().noOcclusion()), CATAPULT = block("catapult", Catapult::new, wood().noOcclusion());
	/** What a drawbridge lets down. It belongs to its bridge, so it drops nothing. */
	public static final Block BOARD = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id("drawbridge_board")), Drawbridge.Board::new, wood().noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));
	public static final EntityType<Catapult.Stone> STONE = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("catapult_stone"),
		EntityType.Builder.<Catapult.Stone>of(Catapult.Stone::new, MobCategory.MISC).noLootTable().sized(0.8F, 0.8F).clientTrackingRange(10).updateInterval(2).build(ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("catapult_stone"))));
	public static final List<Item> ARMOR = armor();

	private Castle() {
	}

	private static BlockBehaviour.Properties wood() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F, 6).sound(SoundType.WOOD);
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> make, BlockBehaviour.Properties p) {
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), make, p);
		Items.registerBlock(b);
		return b;
	}

	private static List<Item> armor() {
		ArmorMaterial m = new ArmorMaterial(22, Map.of(ArmorType.HELMET, 3, ArmorType.CHESTPLATE, 7, ArmorType.LEGGINGS, 5, ArmorType.BOOTS, 3), 10, SoundEvents.ARMOR_EQUIP_IRON, 0.5F, 0.05F,
			TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/knight")), ResourceKey.create(EquipmentAssets.ROOT_ID, LivingSeasons.id("knight")));
		List<Item> all = new ArrayList<>();
		for (ArmorType t : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS))
			all.add(Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("knight_" + t.getName())), Item::new, new Item.Properties().humanoidArmor(m, t)));
		return List.copyOf(all);
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(e -> ARMOR.forEach(e::accept));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> {
			for (Block b : List.of(GATE, DRAWBRIDGE, CATAPULT, PRESS)) e.accept(b);
		});
	}
}
