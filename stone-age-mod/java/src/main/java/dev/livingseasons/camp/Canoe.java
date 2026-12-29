package dev.livingseasons.camp;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A hollowed trunk. It cuts through the water faster than any boat. */
public class Canoe extends Boat {
	/** What each tick adds to its pace while somebody paddles. It ends up about 40 percent faster than a boat. */
	private static final double GLIDES = 1.032;

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("dugout_canoe"));
	public static final EntityType<Canoe> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
		EntityType.Builder.<Canoe>of(Canoe::new, MobCategory.MISC).noLootTable().sized(1.375F, 0.5625F).eyeHeight(0.5625F).clientTrackingRange(10).build(KEY));
	public static final Item ITEM = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("dugout_canoe")), p -> new BoatItem(TYPE, p), new Item.Properties().stacksTo(1));

	public Canoe(EntityType<? extends Canoe> type, Level level) {
		super(type, level, () -> ITEM);
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(ITEM));
	}

	@Override
	public void tick() {
		super.tick();
		if (!(getControllingPassenger() instanceof Player) || !isLocalInstanceAuthoritative() || !isInWater() || !getPaddleState(0) && !getPaddleState(1)) return;
		Vec3 v = getDeltaMovement();
		setDeltaMovement(v.x * GLIDES, v.y, v.z * GLIDES);
	}
}
