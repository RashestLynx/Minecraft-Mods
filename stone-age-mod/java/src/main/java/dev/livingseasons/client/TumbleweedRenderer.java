package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.entity.Tumbleweed;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Quaternionf;

/** A ball of twigs: round slices through its middle and beside it, turned every way, so it is round from wherever you look. */
public class TumbleweedRenderer extends EntityRenderer<Tumbleweed, TumbleweedRenderer.State> {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("tumbleweed"), "main");
	private static final Identifier TEXTURE = LivingSeasons.id("textures/entity/tumbleweed.png");
	private final ModelPart ball;

	static class State extends EntityRenderState {
		private final Quaternionf turned = new Quaternionf();
		private float size;
	}

	TumbleweedRenderer(EntityRendererProvider.Context context) {
		super(context);
		ball = context.bakeLayer(LAYER);
		shadowRadius = 0.35F;
		shadowStrength = 0.6F;
	}

	static LayerDefinition ball() {
		var mesh = new MeshDefinition();
		var root = mesh.getRoot();
		float q = (float) Math.PI / 4, h = 2 * q;
		float[][] turns = {{0, 0}, {0, h}, {h, 0}, {0, q}, {0, -q}, {q, 0}, {-q, 0}, {q, h}, {-q, h}};
		for (int i = 0; i < turns.length; i++) {
			var slices = CubeListBuilder.create().texOffs(0, i % 2 * 16).addBox(-8, -8, 0, 16, 16, 0);
			// Smaller slices to the sides fill it out.
			if (i < 3) slices.texOffs(0, 32).addBox(-6, -6, -4.5F, 12, 12, 0).texOffs(0, 32).addBox(-6, -6, 4.5F, 12, 12, 0);
			root.addOrReplaceChild("slice" + i, slices, PartPose.rotation(turns[i][0], turns[i][1], 0));
		}
		return LayerDefinition.create(mesh, 32, 48);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Tumbleweed weed, State state, float partial) {
		super.extractRenderState(weed, state, partial);
		weed.turnedBefore.slerp(weed.turned, partial, state.turned);
		state.size = weed.size();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0, state.size / 2, 0);
		pose.scale(state.size, state.size, state.size);
		pose.mulPose(state.turned);
		out.submitModelPart(ball, pose, RenderTypes.entityCutoutNoCull(TEXTURE), state.lightCoords, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
		super.submit(state, pose, out, camera);
	}
}
