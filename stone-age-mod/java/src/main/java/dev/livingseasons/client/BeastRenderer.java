package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.beast.Beast;
import dev.livingseasons.beast.Beasts;
import dev.livingseasons.beast.Sabertooth;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;

import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/** Draws the animals that hunt. The eyes of most of them shine in the dark. */
public class BeastRenderer extends MobRenderer<Beast, BeastRenderer.State, BeastRenderer.Model> {
	public static class State extends LivingEntityRenderState {
		boolean stalking;
	}

	public static class Model extends QuadrupedModel<State> {
		private final ModelPart tail;
		private final @Nullable ModelPart trunk;

		Model(ModelPart root) {
			super(root);
			tail = body.getChild("tail");
			trunk = head.hasChild("trunk") ? head.getChild("trunk") : null;
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			tail.yRot += Mth.sin(s.ageInTicks * 0.11F) * 0.18F;
			if (trunk != null) {
				trunk.xRot += Mth.sin(s.ageInTicks * 0.05F) * 0.09F;
				trunk.zRot += Mth.sin(s.ageInTicks * 0.04F) * 0.07F;
			}
			for (ModelPart leg : new ModelPart[]{leftFrontLeg, rightFrontLeg, leftHindLeg, rightHindLeg}) leg.xRot *= 0.7F;
			if (!s.stalking) return;
			body.y += 2.5F;
			head.y += 4;
		}
	}

	private final Identifier fur;

	private BeastRenderer(EntityRendererProvider.Context context, ModelLayerLocation layer, String name, float shadow, boolean shines) {
		super(context, new Model(context.bakeLayer(layer)), shadow);
		fur = LivingSeasons.id("textures/entity/" + name + ".png");
		if (!shines) return;
		RenderType eyes = RenderTypes.eyes(LivingSeasons.id("textures/entity/" + name + "_eyes.png"));
		addLayer(new EyesLayer<>(this) {
			@Override
			public RenderType renderType() {
				return eyes;
			}
		});
	}

	public static void register() {
		one(Beasts.DIRE_WOLF, "dire_wolf", BeastShapes::direWolf, 0.6F, true);
		one(Beasts.SABERTOOTH, "sabertooth", BeastShapes::sabertooth, 0.7F, true);
		one(Beasts.CAVE_BEAR, "cave_bear", BeastShapes::caveBear, 0.9F, false);
		one(Beasts.NIGHT_STALKER, "night_stalker", BeastShapes::nightStalker, 0, true);
		one(Beasts.HYENA, "hyena", BeastShapes::hyena, 0.6F, true);
		one(Beasts.MAMMOTH, "mammoth", BeastShapes::mammoth, 1.4F, false);
	}

	private static void one(EntityType<? extends Beast> type, String name, Supplier<LayerDefinition> shape, float shadow, boolean shines) {
		ModelLayerLocation layer = new ModelLayerLocation(LivingSeasons.id(name), "main");
		EntityModelLayerRegistry.registerModelLayer(layer, shape::get);
		EntityRendererRegistry.register(type, context -> new BeastRenderer(context, layer, name, shadow, shines));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Beast b, State s, float partial) {
		super.extractRenderState(b, s, partial);
		s.stalking = b instanceof Sabertooth cat && cat.stalking();
	}

	@Override
	public Identifier getTextureLocation(State s) {
		return fur;
	}
}
