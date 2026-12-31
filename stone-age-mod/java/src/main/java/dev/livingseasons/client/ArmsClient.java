package dev.livingseasons.client;

import dev.livingseasons.age.Locks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.arms.Arms;
import dev.livingseasons.arms.Grapple;
import dev.livingseasons.arms.ThrownBomb;
import dev.livingseasons.arms.ThrownKnife;
import dev.livingseasons.arms.TurretEntity;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.ThrownItemRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** How what flies looks, and the line under a name that says what a thing does. */
public class ArmsClient {
	public static void register() {
		EntityRenderers.register(Arms.THROWN_BOMB, c -> new Flying<>(c, 1));
		EntityRenderers.register(Arms.THROWN_KNIFE, c -> new Flying<>(c, 0.7F));
		EntityRenderers.register(Arms.MISSILE, c -> new Flying<>(c, 3.5F));
		EntityRenderers.register(Arms.THROWN_DART, c -> new Flying<>(c, 0.5F));
		EntityRenderers.register(Arms.THROWN_HOOK, c -> new Flying<>(c, 0.7F));
		EntityRenderers.register(dev.livingseasons.invent.Invent.FLYING, c -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(c, 1.6F, false));
		EntityRenderers.register(dev.livingseasons.castle.Castle.STONE, c -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(c, 2.5F, false));
		BlockEntityRenderers.register(Arms.TURRET, TurretHead::new);
		ClientTickEvents.START_CLIENT_TICK.register(mc -> {
			if (mc.player != null && !mc.isPaused()) rope(mc.player);
		});
		// The green of the goggles
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, LivingSeasons.id("night_vision"), (g, delta) -> {
			var p = Minecraft.getInstance().player;
			if (p != null && Minecraft.getInstance().options.getCameraType().isFirstPerson() && p.getItemBySlot(EquipmentSlot.HEAD).is(Arms.NIGHT_VISION_GOGGLES) && p.hasEffect(MobEffects.NIGHT_VISION)) g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x3014FF30);
		});
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
			String tip = "living_seasons.tip." + id.getPath();
			if (id.getNamespace().equals(LivingSeasons.ID) && I18n.exists(tip)) lines.add(Math.min(1, lines.size()), Component.translatable(tip).withStyle(ChatFormatting.GRAY));
			Player p = Minecraft.getInstance().player;
			if (p != null && Locks.locked(p, stack)) lines.add(Math.min(1, lines.size()), Locks.name(Locks.age(stack.getItem())).copy().withStyle(ChatFormatting.RED));
		});
	}

	private static Vec3 pulled;

	/** On the rope of a grappling hook. */
	private static void rope(Player p) {
		Vec3 to = p.getAttached(Grapple.PULL);
		if (to != null) {
			if (!Grapple.there(p, to)) p.setDeltaMovement(Grapple.pull(p, to));
		} else if (pulled != null && !p.isShiftKeyDown() && Grapple.there(p, pulled)) p.setDeltaMovement(Grapple.hop(p));
		pulled = to;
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
			if (e instanceof Grapple g && g.getOwner() instanceof Player p) {
				var rope = new EntityRenderState.LeashState();
				rope.start = e.getPosition(delta);
				rope.end = p.getRopeHoldPosition(delta);
				rope.startBlockLight = rope.endBlockLight = 8;
				rope.startSkyLight = rope.endSkyLight = e.level().getBrightness(LightLayer.SKY, p.blockPosition());
				rope.slack = false;
				s.leashStates = new java.util.ArrayList<>(java.util.List.of(rope));
			}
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

		/** The rope reaches further than the claw. */
		@Override
		protected boolean affectedByCulling(T e) {
			return !(e instanceof Grapple);
		}

		@Override
		protected int getBlockLightLevel(T e, net.minecraft.core.BlockPos at) {
			return Math.max(size > 1 ? 15 : 4, super.getBlockLightLevel(e, at));
		}
	}

	/** The part of a turret that turns. */
	private static class TurretHead implements BlockEntityRenderer<TurretEntity, TurretHead.Look> {
		static class Look extends BlockEntityRenderState {
			final ItemStackRenderState head = new ItemStackRenderState();
			float yaw, pitch;
		}

		private final ItemModelResolver models;

		TurretHead(BlockEntityRendererProvider.Context c) {
			models = c.itemModelResolver();
		}

		@Override
		public Look createRenderState() {
			return new Look();
		}

		@Override
		public void extractRenderState(TurretEntity t, Look s, float delta, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay crumbling) {
			BlockEntityRenderer.super.extractRenderState(t, s, delta, camera, crumbling);
			models.updateForTopItem(s.head, t.head(), ItemDisplayContext.NONE, t.getLevel(), null, 0);
			s.yaw = Mth.rotLerp(delta, t.yawO, t.yaw);
			s.pitch = Mth.lerp(delta, t.pitchO, t.pitch);
		}

		@Override
		public void submit(Look s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
			pose.pushPose();
			pose.translate(0.5F, 0.76F, 0.5F);
			pose.mulPose(Axis.YP.rotationDegrees(180 - s.yaw));
			pose.mulPose(Axis.XP.rotationDegrees(-s.pitch));
			pose.translate(0, -0.26F, 0);
			s.head.submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
	}
}
