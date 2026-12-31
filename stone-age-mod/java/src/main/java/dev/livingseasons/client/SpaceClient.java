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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderPipelines;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** How the rocket looks and sounds, the dial of the air tank, and the silence of the moon. */
public class SpaceClient {
	private static final ModelLayerLocation ROCKET = new ModelLayerLocation(LivingSeasons.id("rocket"), "main");
	private static final Identifier SKIN = LivingSeasons.id("textures/entity/rocket.png"), DIAL = LivingSeasons.id("textures/gui/air_dial.png"), FIGURES = LivingSeasons.id("textures/gui/air_figures.png");

	static void register() {
		EntityModelLayerRegistry.registerModelLayer(ROCKET, RocketShapes::rocket);
		EntityRendererRegistry.register(Rocket.ROCKET, Drawn::new);
		BlockRenderLayerMap.putBlock(Base.WINDOW, ChunkSectionLayer.CUTOUT);
		ClientEntityEvents.ENTITY_LOAD.register((e, level) -> {
			if (e instanceof Rocket r) Minecraft.getInstance().getSoundManager().queueTickingSound(new Roar(r));
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, LivingSeasons.id("air_dial"), (g, delta) -> {
			Player p = Minecraft.getInstance().player;
			if (p == null || p.isSpectator() || !p.getItemBySlot(EquipmentSlot.HEAD).is(Moon.CLOTHES.getFirst())) return;
			if (p.getInventory().contains(s -> s.is(Moon.AIR_TANK)) || Moon.on(p.level()) && !p.hasInfiniteMaterials()) dial(g, Moon.airLeft(p));
		});
	}

	/** The dial on the left edge of the visor and the time under it. It is drawn in the 320 by 180 dots of the visor and stretched with it. */
	private static void dial(GuiGraphics g, int left) {
		int level = Math.min(20, Mth.positiveCeilDiv(left * 20, Moon.TANK)), color = level > 7 ? 0 : level > 3 ? 1 : 2, m = Math.min(99, left / 60), s = left % 60;
		g.pose().pushMatrix();
		g.pose().scale(g.guiWidth() / 320F, g.guiHeight() / 180F);
		g.blit(RenderPipelines.GUI_TEXTURED, DIAL, 4, 36, level * 36, 0, 36, 124, 756, 124);
		if (m > 9) figure(g, 30, m / 10, color);
		figure(g, 34, m % 10, color);
		figure(g, 37, 10, color);
		figure(g, 40, s / 10, color);
		figure(g, 44, s % 10, color);
		g.pose().popMatrix();
	}

	private static void figure(GuiGraphics g, int x, int n, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, FIGURES, x, 147, n * 4, color * 6, 4, 6, 44, 18);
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
