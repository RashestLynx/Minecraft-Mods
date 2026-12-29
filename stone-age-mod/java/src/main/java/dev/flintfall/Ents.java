package dev.flintfall;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.level.levelgen.Heightmap;

/** Health, speed and spawn rules of the creatures. */
final class Ents {
    void put(EntityType<? extends LivingEntity> t, AttributeSupplier.Builder b) { FabricDefaultAttributeRegistry.register(t, b); }
    <T extends Mob> void register(EntityType<T> t, SpawnPlacementType on, Heightmap.Types h, SpawnPlacements.SpawnPredicate<T> p) { SpawnPlacements.register(t, on, h, p); }
}
