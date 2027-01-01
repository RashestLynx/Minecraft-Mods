package dev.livingseasons.drive;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.air.Aircraft;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.stream.Stream;

/** The car, the wagon, the chariot, the train and the storage trailer, what they are made of, and rubber out of trees. */
public class Vehicles {
	public static final EntityType<Car> CAR = type("car", Car::new, 1.8F, 1.4F);
	public static final EntityType<Rover> ROVER = type("moon_rover", Rover::new, 1.8F, 1.3F);
	public static final EntityType<Cart> WAGON = type("wagon", Cart::new, 1.8F, 1.7F), TRAILER = type("storage_trailer", Cart::new, 1.4F, 1.5F), CHARIOT = type("chariot", Cart::new, 1.6F, 1.5F);
	public static final EntityType<Train> LOCOMOTIVE = type("locomotive", Train::new, 1.3F, 2.2F), PASSENGER = type("passenger_car", Train::new, 1.3F, 2.2F), FREIGHT = type("freight_car", Train::new, 1.3F, 1.8F);
	public static final Item CAR_ITEM = Aircraft.item("car", p -> new Aircraft.Kit(CAR, p), 1), WAGON_ITEM = Aircraft.item("wagon", p -> new Aircraft.Kit(WAGON, p), 1), TRAILER_ITEM = Aircraft.item("storage_trailer", p -> new Aircraft.Kit(TRAILER, p), 1);
	public static final Item CHARIOT_ITEM = Aircraft.item("chariot", p -> new Aircraft.Kit(CHARIOT, p), 1), LOCOMOTIVE_ITEM = Aircraft.item("locomotive", p -> new Train.Kit(LOCOMOTIVE, p), 1), PASSENGER_ITEM = Aircraft.item("passenger_car", p -> new Train.Kit(PASSENGER, p), 1), FREIGHT_ITEM = Aircraft.item("freight_car", p -> new Train.Kit(FREIGHT, p), 1);
	public static final List<Item> TRAIN_PARTS = items("steam_boiler", "train_wheel");
	public static final Item ROVER_ITEM = Aircraft.item("moon_rover", p -> new Aircraft.Kit(ROVER, p), 1), ROVER_WHEEL = Aircraft.item("rover_wheel", Item::new, 16);
	public static final List<Item> CAR_PARTS = items("car_wheel", "steering_wheel", "car_seats", "car_body"), CART_PARTS = items("wooden_wheel", "wagon_bed", "wagon_cover", "horse_harness");
	public static final Item LATEX = Aircraft.item("latex", Item::new, 64), RUBBER = Aircraft.item("rubber", Item::new, 64), TREE_TAP = Aircraft.item("tree_tap", p -> new Tap(p.durability(96)), 1);
	public static final SoundEvent ENGINE = Aircraft.sound("car_engine"), WHISTLE = Aircraft.sound("train_whistle"), CHUFF = Aircraft.sound("train_chuff");

	private static List<Item> items(String... names) {
		return Stream.of(names).map(n -> Aircraft.item(n, Item::new, 16)).toList();
	}

	private static <T extends Rolling> EntityType<T> type(String name, EntityType.EntityFactory<T> make, float wide, float high) {
		var key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.of(make, MobCategory.MISC).noLootTable().sized(wide, high).clientTrackingRange(10).updateInterval(1).build(key));
	}

	static Component word(String key, Object... with) {
		return Component.translatable("living_seasons.vehicle." + key, with);
	}

	/** Trees that give more of it than others. */
	private static boolean rich(BlockState s) {
		return s.is(BlockTags.JUNGLE_LOGS) || s.is(BlockTags.ACACIA_LOGS) || s.is(BlockTags.MANGROVE_LOGS);
	}

	/** Takes the bark off a log and catches what runs out. */
	static class Tap extends Item {
		Tap(Properties p) {
			super(p);
		}

		@Override
		public InteractionResult useOn(UseOnContext c) {
			BlockState s = c.getLevel().getBlockState(c.getClickedPos());
			if (!s.is(BlockTags.LOGS)) return InteractionResult.PASS;
			var name = BuiltInRegistries.BLOCK.getKey(s.getBlock());
			Block bare = name.getPath().startsWith("stripped_") ? null : BuiltInRegistries.BLOCK.getOptional(name.withPrefix("stripped_")).orElse(null);
			if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
			if (bare == null) {
				if (c.getPlayer() != null) c.getPlayer().displayClientMessage(word("tapped"), true);
				return InteractionResult.FAIL;
			}
			level.setBlockAndUpdate(c.getClickedPos(), bare.withPropertiesOf(s));
			Block.popResourceFromFace(level, c.getClickedPos(), c.getClickedFace(), new ItemStack(LATEX, rich(s) ? 2 : 1));
			level.playSound(null, c.getClickedPos(), SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 1, 0.8F);
			level.playSound(null, c.getClickedPos(), SoundEvents.HONEY_BLOCK_SLIDE, SoundSource.BLOCKS, 1, 1);
			if (c.getPlayer() != null) c.getItemInHand().hurtAndBreak(1, c.getPlayer(), c.getHand());
			return InteractionResult.SUCCESS_SERVER;
		}
	}

	public static void init() {
		Fuel.init();
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			for (Item i : List.of(CHARIOT_ITEM, LOCOMOTIVE_ITEM, PASSENGER_ITEM, FREIGHT_ITEM, CAR_ITEM, WAGON_ITEM, TRAILER_ITEM, ROVER_ITEM, ROVER_WHEEL)) e.accept(i);
			TRAIN_PARTS.forEach(e::accept);
			CAR_PARTS.forEach(e::accept);
			CART_PARTS.forEach(e::accept);
			for (Item i : List.of(TREE_TAP, LATEX, RUBBER)) e.accept(i);
		});
	}
}
