package dev.livingseasons.worker;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.EnumMap;
import java.util.Map;

/** Villagers for hire: a farmer, a breeder and a cook. Farmers, shepherds and butchers sell their eggs. */
public class Workers {
	/** What an egg costs. */
	public static final int PRICE = 16;

	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("worker"));
	public static final EntityType<Worker> WORKER = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
		EntityType.Builder.of(Worker::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10).build(KEY));
	public static final Map<Job, Item> EGGS = new EnumMap<>(Job.class);

	public static void init() {
		FabricDefaultAttributeRegistry.register(WORKER, Worker.attributes());
		for (Job j : Job.values()) {
			if (j.survivor()) continue;
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(j.name + "_egg"));
			EGGS.put(j, Registry.register(BuiltInRegistries.ITEM, key, new WorkerEgg(j, new Item.Properties().stacksTo(1).setId(key))));
		}
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(tab -> tab.addAfter(Items.VILLAGER_SPAWN_EGG, EGGS.values().toArray(Item[]::new)));

		// Before the window opens. Those from before the mod sell them as well.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!level.isClientSide() && entity instanceof Villager v && !v.isBaby()) offer(v);
			return InteractionResult.PASS;
		});
	}

	public static void offer(Villager v) {
		for (Job j : Job.values()) {
			if (j.survivor() || !v.getVillagerData().profession().is(j.sells)) continue;
			Item egg = EGGS.get(j);
			if (v.getOffers().stream().noneMatch(o -> o.getResult().is(egg))) v.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, PRICE), new ItemStack(egg), 2, 10, 0.05F));
		}
	}
}
