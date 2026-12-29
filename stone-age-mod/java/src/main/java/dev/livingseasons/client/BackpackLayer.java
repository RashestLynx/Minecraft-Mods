package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;

/** The backpack on somebody's back. */
public class BackpackLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	public static final RenderStateDataKey<Boolean> WORN = RenderStateDataKey.create(() -> "living_seasons:backpack");
	public static final RenderStateDataKey<net.minecraft.world.item.DyeColor> CHUTE = RenderStateDataKey.create(() -> "living_seasons:chute");
	private static final ModelLayerLocation SHAPE = new ModelLayerLocation(LivingSeasons.id("backpack"), "main");
	private static final Identifier LEATHER = LivingSeasons.id("textures/entity/backpack.png");

	private static class Pack extends EntityModel<AvatarRenderState> {
		Pack(ModelPart root) {
			super(root);
		}
	}

	private final Pack pack;

	private BackpackLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, ModelPart shape) {
		super(parent);
		pack = new Pack(shape);
	}

	public static void register() {
		EntityModelLayerRegistry.registerModelLayer(SHAPE, BeastShapes::backpack);
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof AvatarRenderer<?> r) helper.register(new BackpackLayer(r, context.bakeLayer(SHAPE)));
		});
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState s, float yaw, float pitch) {
		if (s.isInvisible || !s.getDataOrDefault(WORN, false)) return;
		var chute = s.getDataOrDefault(CHUTE, null);
		pose.pushPose();
		getParentModel().body.translateAndRotate(pose);
		renderColoredCutoutModel(pack, chute == null ? LEATHER : LivingSeasons.id("textures/entity/parachute/pack_" + chute.getName() + ".png"), pose, out, light, s, -1, 1);
		pose.popPose();
	}
}
