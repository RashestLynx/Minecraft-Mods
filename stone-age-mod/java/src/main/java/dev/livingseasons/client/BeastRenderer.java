package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.beast.Beast;
import dev.livingseasons.beast.Beasts;
import dev.livingseasons.beast.Giant;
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
		boolean stalking, rests, rears, tame, saddled, packed;
	}

	public static class Model extends QuadrupedModel<State> {
		private final ModelPart tail;
		private final @Nullable ModelPart trunk, collar, saddle, chests;

		Model(ModelPart root) {
			super(root);
			tail = body.getChild("tail");
			trunk = head.hasChild("trunk") ? head.getChild("trunk") : null;
			collar = head.hasChild("collar") ? head.getChild("collar") : null;
			saddle = body.hasChild("saddle") ? body.getChild("saddle") : null;
			chests = body.hasChild("chests") ? body.getChild("chests") : null;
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
			if (collar != null) collar.visible = s.tame;
			if (saddle != null) saddle.visible = s.saddled;
			if (chests != null) chests.visible = s.packed;
			if (s.rests) {
				body.y += 7;
				head.y += 6;
				for (ModelPart leg : new ModelPart[]{leftFrontLeg, rightFrontLeg, leftHindLeg, rightHindLeg}) leg.y += 8;
				leftFrontLeg.xRot = rightFrontLeg.xRot = -1.45F;
				leftHindLeg.xRot = rightHindLeg.xRot = -1.3F;
			}
			if (s.rears) {
				head.xRot -= 0.55F;
				leftFrontLeg.xRot = rightFrontLeg.xRot = -0.9F;
			}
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
		CampClient.register();
		AircraftClient.register();
		VehicleClient.register();
		EntityRendererRegistry.register(dev.livingseasons.beast.Bola.TYPE, net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
		one(Beasts.DIRE_WOLF, "dire_wolf", BeastShapes::direWolf, 0.6F, true);
		one(Beasts.SABERTOOTH, "sabertooth", BeastShapes::sabertooth, 0.7F, true);
		one(Beasts.CAVE_BEAR, "cave_bear", BeastShapes::caveBear, 0.9F, false);
		one(Beasts.NIGHT_STALKER, "night_stalker", BeastShapes::nightStalker, 0, true);
		one(Beasts.HYENA, "hyena", BeastShapes::hyena, 0.6F, true);
		one(Beasts.MAMMOTH, "mammoth", BeastShapes::mammoth, 1.4F, false);
		one(Beasts.GIANTS.get(Giant.Kind.STORM_WOLF), "storm_wolf", BeastShapes::stormWolf, 0.6F, true);
		one(Beasts.GIANTS.get(Giant.Kind.EMBER_SABERTOOTH), "ember_sabertooth", BeastShapes::emberSabertooth, 0.7F, true);
		one(Beasts.GIANTS.get(Giant.Kind.ELDER_BEAR), "elder_bear", BeastShapes::elderBear, 0.9F, true);
		one(Beasts.GIANTS.get(Giant.Kind.FROST_MAMMOTH), "frost_mammoth", BeastShapes::frostMammoth, 1.4F, true);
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
		s.rears = b instanceof Giant g && g.rears();
		if (!(b instanceof dev.livingseasons.beast.Companion c)) return;
		s.rests = c.rests();
		s.tame = c.tame();
		s.saddled = c.isSaddled();
		s.packed = c.packed();
	}

	@Override
	public Identifier getTextureLocation(State s) {
		return fur;
	}
}
