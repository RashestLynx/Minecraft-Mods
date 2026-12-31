package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.feral.Ferals;
import dev.livingseasons.feral.Feral;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

/** People of the ferals have the shape of a player, coat and sleeves included. */
public class FeralRenderer extends HumanoidMobRenderer<Feral, HumanoidRenderState, FeralRenderer.Shape> {
	static class Shape extends HumanoidModel<HumanoidRenderState> {
		Shape(ModelPart root) {
			super(root, RenderTypes::entityCutoutNoCull);
		}
	}

	private final Identifier skin;

	private FeralRenderer(EntityRendererProvider.Context context, String name) {
		super(context, new Shape(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
		skin = LivingSeasons.id("textures/entity/" + name + ".png");
	}

	static void register() {
		Ferals.FOLK.forEach((k, t) -> EntityRendererRegistry.register(t, c -> new FeralRenderer(c, k.name)));
	}

	@Override
	public HumanoidRenderState createRenderState() {
		return new HumanoidRenderState();
	}

	@Override
	protected HumanoidModel.ArmPose getArmPose(Feral t, HumanoidArm arm) {
		if (t.isBlocking() && t.getMainArm() != arm) return HumanoidModel.ArmPose.BLOCK;
		if (t.getMainArm() == arm && t.isAggressive()) {
			if (t.kind.bow()) return HumanoidModel.ArmPose.BOW_AND_ARROW;
			if (t.kind.gun()) return HumanoidModel.ArmPose.CROSSBOW_HOLD;
		}
		return super.getArmPose(t, arm);
	}

	@Override
	public Identifier getTextureLocation(HumanoidRenderState s) {
		return skin;
	}
}
