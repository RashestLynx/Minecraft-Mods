package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.arms.Arms;
import dev.livingseasons.arms.ThrownBomb;
import dev.livingseasons.arms.ThrownKnife;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.ThrownItemRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemDisplayContext;

/** How what flies looks, and the line under a name that says what a thing does. */
public class ArmsClient {
	public static void register() {
		EntityRenderers.register(Arms.THROWN_BOMB, c -> new Flying<>(c, 1));
		EntityRenderers.register(Arms.THROWN_KNIFE, c -> new Flying<>(c, 0.7F));
		EntityRenderers.register(Arms.MISSILE, c -> new Flying<>(c, 3.5F));
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
			String tip = "living_seasons.tip." + id.getPath();
			if (id.getNamespace().equals(LivingSeasons.ID) && I18n.exists(tip)) lines.add(Math.min(1, lines.size()), Component.translatable(tip).withStyle(ChatFormatting.GRAY));
		});
	}

	private static class State extends ThrownItemRenderState {
		/** Points the way it flies, or else faces whoever looks. */
		boolean points;
		float yaw, pitch;
	}

	/** The picture of a thing, flying point first. Its point is at the top right of the picture. */
	private static class Flying<T extends Entity & ItemSupplier> extends EntityRenderer<T, State> {
		private final ItemModelResolver models;
		private final float size;

		Flying(EntityRendererProvider.Context c, float size) {
			super(c);
			models = c.getItemModelResolver();
			this.size = size;
		}

		@Override
		public State createRenderState() {
			return new State();
		}

		@Override
		public void extractRenderState(T e, State s, float delta) {
			super.extractRenderState(e, s, delta);
			models.updateForNonLiving(s.item, e.getItem(), ItemDisplayContext.NONE, e);
			s.points = !(e instanceof ThrownBomb) || e.getItem().is(Arms.ROCKET);
			s.yaw = Mth.rotLerp(delta, e.yRotO, e.getYRot());
			s.pitch = Mth.lerp(delta, e.xRotO, e.getXRot());
			if (e instanceof ThrownKnife k && !k.stuck()) s.pitch -= s.ageInTicks * 50;
		}

		@Override
		public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
			pose.pushPose();
			if (s.points) {
				pose.mulPose(Axis.YP.rotationDegrees(s.yaw - 90));
				pose.mulPose(Axis.ZP.rotationDegrees(s.pitch - 45));
				pose.scale(size, size, size);
				// Two crossed ones, so that it is not flat from any side.
				s.item.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
				if (size > 1) {
					pose.mulPose(Axis.ZP.rotationDegrees(45));
					pose.mulPose(Axis.XP.rotationDegrees(90));
					pose.mulPose(Axis.ZP.rotationDegrees(-45));
					s.item.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
				}
			} else {
				pose.translate(0, 0.2F, 0);
				pose.scale(0.5F, 0.5F, 0.5F);
				pose.mulPose(camera.orientation);
				s.item.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
			}
			pose.popPose();
			super.submit(s, pose, out, camera);
		}

		@Override
		protected int getBlockLightLevel(T e, net.minecraft.core.BlockPos at) {
			return Math.max(size > 1 ? 15 : 4, super.getBlockLightLevel(e, at));
		}
	}
}
