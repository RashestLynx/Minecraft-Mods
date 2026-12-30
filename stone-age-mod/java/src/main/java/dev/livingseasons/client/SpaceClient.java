package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.space.Base;
import dev.livingseasons.space.Moon;
import dev.livingseasons.space.Rocket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** How the rocket looks and sounds, the dial of the air tank, and the silence of the moon. */
public class SpaceClient {
	private static final ModelLayerLocation ROCKET = new ModelLayerLocation(LivingSeasons.id("rocket"), "main");
	private static final Identifier SKIN = LivingSeasons.id("textures/entity/rocket.png");

	static void register() {
		EntityModelLayerRegistry.registerModelLayer(ROCKET, RocketShapes::rocket);
		EntityRendererRegistry.register(Rocket.ROCKET, Drawn::new);
		BlockRenderLayerMap.putBlock(Base.WINDOW, ChunkSectionLayer.CUTOUT);
		ClientEntityEvents.ENTITY_LOAD.register((e, level) -> {
			if (e instanceof Rocket r) Minecraft.getInstance().getSoundManager().queueTickingSound(new Roar(r));
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("air_tank"), (g, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.player.isSpectator() || mc.player.hasInfiniteMaterials() || !Moon.on(mc.level)) return;
			int left = Moon.airLeft(mc.player), x = g.guiWidth() / 2 + 96, y = g.guiHeight() - 19;
			boolean low = left < Moon.TANK / 8;
			g.renderItem(new ItemStack(Moon.AIR_TANK), x, y);
			if (!low || mc.player.tickCount % 20 < 12) g.drawString(mc.font, String.format("%d:%02d", left / 60, left % 60), x + 18, y + 4, low ? 0xFFFF5050 : 0xFF9BE8FF);
		});
	}

	/** Nothing carries sound out there, only the suit itself. */
	public static float muffled(SoundInstance s, float loud) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !Moon.on(mc.level) || s.getSource() == SoundSource.MASTER || s.getSource() == SoundSource.MUSIC || s.getSource() == SoundSource.UI) return loud;
		if (mc.player.getVehicle() instanceof Rocket) return loud * 0.6F;
		return mc.player.hasInfiniteMaterials() || Boolean.TRUE.equals(mc.player.getAttached(Moon.AIR)) ? loud : loud * 0.08F;
	}

	static class State extends EntityRenderState {
		float yaw, shakes;
		boolean burns;
	}

	static class Shape extends EntityModel<State> {
		private final ModelPart flame;

		Shape(ModelPart root) {
			super(root);
			flame = root.getChild("flame");
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			flame.visible = s.burns;
			flame.yScale = 1 + 0.18F * Mth.sin(s.ageInTicks * 2.6F);
			flame.xScale = flame.zScale = 1 + 0.08F * Mth.sin(s.ageInTicks * 3.4F);
		}
	}

	static class Drawn extends EntityRenderer<Rocket, State> {
		private final Shape shape;

		Drawn(EntityRendererProvider.Context c) {
			super(c);
			shape = new Shape(c.bakeLayer(ROCKET));
			shadowRadius = 1.4F;
		}

		@Override
		public State createRenderState() {
			return new State();
		}

		@Override
		public void extractRenderState(Rocket e, State s, float partial) {
			super.extractRenderState(e, s, partial);
			s.yaw = e.getYRot(partial);
			s.burns = e.burns();
			float hurt = e.getHurtTime() - partial;
			s.shakes = hurt > 0 ? Mth.sin(hurt) * hurt * Math.max(0, e.getDamage() - partial) / 20 * e.getHurtDir() : e.burns() ? Mth.sin(s.ageInTicks * 5) * 0.25F : 0;
		}

		@Override
		public void submit(State s, PoseStack ps, SubmitNodeCollector to, CameraRenderState camera) {
			ps.pushPose();
			ps.mulPose(Axis.YP.rotationDegrees(180 - s.yaw));
			ps.mulPose(Axis.ZP.rotationDegrees(s.shakes));
			ps.translate(0, 1.5F, 0);
			ps.scale(-1, -1, 1);
			to.submitModel(shape, s, ps, shape.renderType(SKIN), s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor, null);
			ps.popPose();
			super.submit(s, ps, to, camera);
		}

		@Override
		protected AABB getBoundingBoxForCulling(Rocket e) {
			return super.getBoundingBoxForCulling(e).inflate(3);
		}
	}

	static class Roar extends AbstractTickableSoundInstance {
		private final Rocket of;

		Roar(Rocket of) {
			super(Rocket.ROARS, SoundSource.NEUTRAL, of.getRandom());
			this.of = of;
			looping = true;
			delay = 0;
			volume = 0.001F;
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			if (of.isRemoved()) {
				stop();
				return;
			}
			x = of.getX();
			y = of.getY();
			z = of.getZ();
			volume = Mth.lerp(0.1F, volume, of.burns() ? 3 : 0.001F);
		}
	}
}
