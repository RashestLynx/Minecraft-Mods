package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.air.Aircraft;
import dev.livingseasons.air.FallingBomb;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.AABB;

/** How the plane, the helicopter and their bombs look and sound, and what their pilot presses. */
class AircraftClient {
	private static final ModelLayerLocation PLANE = layer("propeller_plane"), HELICOPTER = layer("helicopter"), BOMB = layer("falling_bomb");

	private static ModelLayerLocation layer(String name) {
		return new ModelLayerLocation(LivingSeasons.id(name), "main");
	}

	static void register() {
		EntityModelLayerRegistry.registerModelLayer(PLANE, AircraftShapes::propellerPlane);
		EntityModelLayerRegistry.registerModelLayer(HELICOPTER, AircraftShapes::helicopter);
		EntityModelLayerRegistry.registerModelLayer(BOMB, AircraftShapes::fallingBomb);
		EntityRendererRegistry.register(Aircraft.PLANE, c -> new Drawn<>(c, PLANE));
		EntityRendererRegistry.register(Aircraft.HELICOPTER, c -> new Drawn<>(c, HELICOPTER));
		EntityRendererRegistry.register(FallingBomb.TYPE, c -> new Drawn<>(c, BOMB));
		var server = Aircraft.hands;
		Aircraft.hands = p -> p instanceof LocalPlayer l ? l.input.keyPresses : p.level().isClientSide() ? Input.EMPTY : server.apply(p);
		Aircraft.crashed = () -> ClientPlayNetworking.send(new Aircraft.Told(true));
		ClientPreAttackCallback.EVENT.register((mc, p, clicks) -> {
			if (!(p.getVehicle() instanceof Aircraft a) || a.getControllingPassenger() != p || a.bomb() == 0) return false;
			if (clicks > 0) ClientPlayNetworking.send(new Aircraft.Told(false));
			return true;
		});
		ClientEntityEvents.ENTITY_LOAD.register((e, level) -> {
			if (e instanceof Aircraft a) Minecraft.getInstance().getSoundManager().queueTickingSound(new Engine(a));
		});
	}

	static class State extends EntityRenderState {
		float yaw, pitch, roll, spin, shakes;
		int bomb;
	}

	static class Shape extends EntityModel<State> {
		private final ModelPart[] bombs;
		private final ModelPart[] turns;

		Shape(ModelPart root) {
			super(root);
			bombs = java.util.stream.Stream.of("bomb", "hbomb", "mini", "neutron", "giant").map(root::getChild).toArray(ModelPart[]::new);
			turns = new ModelPart[] {root.hasChild("propeller") ? root.getChild("propeller") : null, root.hasChild("rotor") ? root.getChild("rotor") : null, root.hasChild("tail_rotor") ? root.getChild("tail_rotor") : null};
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			for (int i = 0; i < bombs.length; i++) bombs[i].visible = s.bomb == i + 1;
			if (turns[0] != null) turns[0].zRot = s.spin * 1.5F;
			if (turns[1] != null) turns[1].yRot = s.spin * 1.1F;
			if (turns[2] != null) turns[2].xRot = s.spin * 1.7F;
		}
	}

	static class Drawn<T extends Entity> extends EntityRenderer<T, State> {
		private final Shape shape;
		private final Identifier skin;

		Drawn(EntityRendererProvider.Context c, ModelLayerLocation layer) {
			super(c);
			shape = new Shape(c.bakeLayer(layer));
			skin = LivingSeasons.id("textures/entity/" + layer.model().getPath() + ".png");
			shadowRadius = layer == BOMB ? 0.4F : 1.2F;
		}

		@Override
		public State createRenderState() {
			return new State();
		}

		@Override
		public void extractRenderState(T e, State s, float partial) {
			super.extractRenderState(e, s, partial);
			s.yaw = e.getYRot(partial);
			s.pitch = e.getXRot(partial);
			if (e instanceof Aircraft a) {
				s.roll = Mth.lerp(partial, a.rollO, a.roll);
				s.spin = a.runs() ? s.ageInTicks : 0;
				s.bomb = a.bomb();
				float hurt = a.getHurtTime() - partial;
				s.shakes = hurt > 0 ? Mth.sin(hurt) * hurt * Math.max(0, a.getDamage() - partial) / 10 * a.getHurtDir() : 0;
			} else s.bomb = e instanceof FallingBomb b ? b.kind() : 1;
		}

		@Override
		public void submit(State s, PoseStack ps, SubmitNodeCollector to, CameraRenderState camera) {
			ps.pushPose();
			ps.translate(0, 0.65F, 0);
			ps.mulPose(Axis.YP.rotationDegrees(180 - s.yaw));
			ps.mulPose(Axis.XP.rotationDegrees(-s.pitch));
			ps.mulPose(Axis.ZP.rotationDegrees(-s.roll + s.shakes));
			ps.translate(0, 0.85F, 0);
			ps.scale(-1, -1, 1);
			to.submitModel(shape, s, ps, shape.renderType(skin), s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor, null);
			ps.popPose();
			super.submit(s, ps, to, camera);
		}

		/** The wings and the rotor are wider than what one bumps into. */
		@Override
		protected AABB getBoundingBoxForCulling(T e) {
			return super.getBoundingBoxForCulling(e).inflate(2.5);
		}
	}

	/** Goes on as long as the engine does. */
	static class Engine extends AbstractTickableSoundInstance {
		private final Aircraft of;

		Engine(Aircraft of) {
			super(of.isPlane() ? Aircraft.PROPELLER : Aircraft.ROTOR, SoundSource.NEUTRAL, of.getRandom());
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
			float fast = (float) Math.hypot(of.getX() - of.xo, of.getZ() - of.zo);
			volume = Mth.lerp(0.1F, volume, of.runs() ? 1.2F : 0.001F);
			pitch = Mth.lerp(0.1F, pitch, 0.8F + Math.min(1.2F, fast) * 0.4F);
		}
	}
}
