package dev.livingseasons.entity;

import dev.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** What the wind sets going. None of it is saved: the wind brings more. */
public class ModEntities {
	public static final EntityType<Tumbleweed> TUMBLEWEED = register("tumbleweed", EntityType.Builder.<Tumbleweed>of(Tumbleweed::new, MobCategory.MISC).sized(1, 1).clientTrackingRange(6).updateInterval(2));
	public static final EntityType<DustDevil> DUST_DEVIL = register("dust_devil", EntityType.Builder.<DustDevil>of(DustDevil::new, MobCategory.MISC).sized(0.5F, 0.5F).clientTrackingRange(8).updateInterval(2));

	private static <T extends net.minecraft.world.entity.Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.noSave().noLootTable().build(key));
	}

	/** Loads this class. */
	public static void init() {
	}
}
