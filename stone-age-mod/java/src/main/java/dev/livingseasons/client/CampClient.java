package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.beast.ScoutOwl;
import dev.livingseasons.camp.CavePainting;
import dev.livingseasons.camp.Canoe;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** How the canoe, the owl and the paintings look. */
public class CampClient {
	private static final ModelLayerLocation CANOE = new ModelLayerLocation(LivingSeasons.id("dugout_canoe"), "main"), OWL = new ModelLayerLocation(LivingSeasons.id("scout_owl"), "main");

	public static void register() {
		EntityModelLayerRegistry.registerModelLayer(CANOE, CampShapes::dugoutCanoe);
		EntityModelLayerRegistry.registerModelLayer(OWL, CampShapes::scoutOwl);
		EntityRendererRegistry.register(Canoe.TYPE, c -> new BoatRenderer(c, CANOE));
		EntityRendererRegistry.register(ScoutOwl.TYPE, Owl::new);
		BlockRenderLayerMap.putBlock(CavePainting.BLOCK, ChunkSectionLayer.CUTOUT);
		BlockRenderLayerMap.putBlock(dev.livingfurniture.block.ModBlocks.FIRE_PIT, ChunkSectionLayer.CUTOUT);
		for (var b : new net.minecraft.world.level.block.Block[]{dev.livingseasons.block.ChainLinkFence.BLOCK, dev.livingseasons.block.ChainLinkFence.GATE, dev.livingseasons.block.ChainLinkFence.WIRE}) BlockRenderLayerMap.putBlock(b, ChunkSectionLayer.CUTOUT);
	}

	static class State extends LivingEntityRenderState {
		float flap;
		boolean flies, sits;
	}

	static class Shape extends EntityModel<State> {
		private final ModelPart head, right, left, rightLeg, leftLeg, body;

		Shape(ModelPart root) {
			super(root);
			body = root.getChild("body");
			head = root.getChild("head");
			right = root.getChild("right_wing");
			left = root.getChild("left_wing");
			rightLeg = root.getChild("right_leg");
			leftLeg = root.getChild("left_leg");
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			head.xRot += s.xRot * Mth.DEG_TO_RAD;
			head.yRot += s.yRot * Mth.DEG_TO_RAD;
			if (s.flies) {
				body.xRot += 0.6F;
				right.zRot += 1.1F + s.flap;
				left.zRot -= 1.1F + s.flap;
				rightLeg.xRot += 0.9F;
				leftLeg.xRot += 0.9F;
			} else if (s.sits) root.y += 1.9F;
			else {
				rightLeg.xRot += Mth.cos(s.walkAnimationPos * 0.6662F) * 1.4F * s.walkAnimationSpeed;
				leftLeg.xRot += Mth.cos(s.walkAnimationPos * 0.6662F + Mth.PI) * 1.4F * s.walkAnimationSpeed;
			}
		}
	}

	static class Owl extends MobRenderer<ScoutOwl, State, Shape> {
		private static final Identifier SKIN = LivingSeasons.id("textures/entity/scout_owl.png");

		Owl(EntityRendererProvider.Context c) {
			super(c, new Shape(c.bakeLayer(OWL)), 0.3F);
		}

		@Override
		public State createRenderState() {
			return new State();
		}

		@Override
		public void extractRenderState(ScoutOwl o, State s, float partial) {
			super.extractRenderState(o, s, partial);
			s.flap = (Mth.sin(Mth.lerp(partial, o.oFlap, o.flap)) + 1) * Mth.lerp(partial, o.oFlapSpeed, o.flapSpeed) * 0.6F;
			s.flies = o.isFlying();
			s.sits = o.isInSittingPose();
		}

		@Override
		public Identifier getTextureLocation(State s) {
			return SKIN;
		}
	}
}
