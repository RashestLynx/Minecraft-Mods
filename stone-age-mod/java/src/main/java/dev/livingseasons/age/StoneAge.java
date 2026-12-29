package dev.livingseasons.age;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.function.Function;

/** What people had before metal. */
public class StoneAge {
	private static final ToolMaterial FLINT = new ToolMaterial(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 80, 3, 0, 5, TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/flint")));

	public static final Item PLANT_FIBER = plain("plant_fiber");
	public static final Item FLINT_SHARD = plain("flint_shard");
	public static final Item HIDE = plain("hide");
	public static final Item FLINT_KNIFE = item("flint_knife", Item::new, new Item.Properties().sword(FLINT, 2, -1.8F));
	public static final Item FLINT_AXE = item("flint_axe", p -> new AxeItem(FLINT, 5, -3.2F, p), new Item.Properties());
	public static final Item FIRE_DRILL = item("fire_drill", FireDrill::new, new Item.Properties().durability(24));
	public static final Item DRIED_MEAT = item("dried_meat", Item::new, new Item.Properties().food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.6F).build()));
	/** Of soft clay, then fired, then filled with ore, then with bronze. */
	public static final Item RAW_CRUCIBLE = plain("raw_crucible"), CLAY_CRUCIBLE = item("clay_crucible", dev.flintfall.ModItems.Vessel::new, new Item.Properties()), FILLED_CRUCIBLE = plain("filled_crucible"),
		BRONZE_CRUCIBLE = item("bronze_crucible", Item::new, new Item.Properties().craftRemainder(CLAY_CRUCIBLE));

	public static final Block DRYING_RACK = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id("drying_rack")), DryingRackBlock::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1).sound(SoundType.WOOD).noOcclusion().ignitedByLava().pushReaction(PushReaction.BLOCK));
	public static final BlockEntityType<DryingRackEntity> DRYING_RACKS = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, LivingSeasons.id("drying_rack"),
		FabricBlockEntityTypeBuilder.create(DryingRackEntity::new, DRYING_RACK).build());

	private static Item plain(String name) {
		return item(name, Item::new, new Item.Properties());
	}

	static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties props) {
		return Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), factory, props);
	}

	public static void init() {
		Items.registerBlock(DRYING_RACK);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			e.accept(FLINT_KNIFE);
			e.accept(FLINT_AXE);
			e.accept(FIRE_DRILL);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(e -> {
			for (Item i : new Item[]{PLANT_FIBER, FLINT_SHARD, HIDE, RAW_CRUCIBLE, CLAY_CRUCIBLE, FILLED_CRUCIBLE, BRONZE_CRUCIBLE}) e.accept(i);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(e -> e.accept(DRIED_MEAT));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> e.accept(DRYING_RACK));
	}
}
