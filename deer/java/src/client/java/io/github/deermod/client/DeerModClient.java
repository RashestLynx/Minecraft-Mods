package io.github.deermod.client;

import io.github.deermod.DeerMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class DeerModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ModelLayerRegistry.registerModelLayer(DeerRenderer.DEER_LAYER, DeerGeometry::deer);
		ModelLayerRegistry.registerModelLayer(DeerRenderer.REINDEER_LAYER, DeerGeometry::reindeer);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DeerMod.DEER, DeerRenderer::deer);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, DeerMod.REINDEER, DeerRenderer::reindeer);
	}
}
