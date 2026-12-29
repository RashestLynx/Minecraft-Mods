package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.item.Backpack;
import dev.livingseasons.item.Parachute;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;

/** Open parachutes: how they look, and how the one at this computer hangs under one. */
class ParachuteClient {
	private static final ModelLayerLocation SHAPE = new ModelLayerLocation(LivingSeasons.id("parachute"), "main");
	private static final Map<Player, Parachute.Canopy> SEEN = new HashMap<>();
	private static boolean held;

	static void register() {
		EntityModelLayerRegistry.registerModelLayer(SHAPE, ParachuteShapes::canopy);
		EntityRendererRegistry.register(Parachute.CANOPY, Drawn::new);
		ClientTickEvents.START_CLIENT_TICK.register(mc -> {
			LocalPlayer p = mc.player;
			boolean clicked = false, down = mc.options.keyJump.isDown();
			while (mc.options.keyJump.consumeClick()) clicked = true;
			boolean pressed = !held && (clicked || down);
			held = down;
			if (p != null && pressed && Parachute.ready(p)) ClientPlayNetworking.send(new Parachute.Jump());
			if (p == null || mc.isPaused() || !Parachute.isOpen(p) || p.onGround()) return;
			p.setDeltaMovement(Parachute.drift(p.getDeltaMovement(), p.getYRot(), p.input.getMoveVector().y));
		});
		ClientTickEvents.END_CLIENT_TICK.register(ParachuteClient::follow);
	}

	private static void follow(Minecraft mc) {
		if (mc.level == null) {
			SEEN.clear();
			return;
		}
		SEEN.entrySet().removeIf(e -> {
			boolean gone = e.getKey().isRemoved() || e.getKey().level() != mc.level || !Parachute.isOpen(e.getKey()) || e.getValue().isRemoved();
			if (gone) e.getValue().discard();
			return gone;
		});
		for (Player p : mc.level.players()) if (Parachute.isOpen(p) && !SEEN.containsKey(p)) {
			Parachute.Canopy c = new Parachute.Canopy(Parachute.CANOPY, mc.level);
			c.owner = p;
			// No number the server would give to anything.
			c.setId(-2_000_000 - p.getId());
			c.tick();
			mc.level.addEntity(c);
			SEEN.put(p, c);
		}
		// After everybody has moved, so that it never lags behind.
		if (!mc.isPaused()) SEEN.values().forEach(Entity::tick);
	}

	static class State extends EntityRenderState {
		float yaw, open;
		DyeColor color = DyeColor.WHITE;
	}

	static class Shape extends EntityModel<State> {
		Shape(ModelPart root) {
			super(root);
		}
	}

	static class Drawn extends EntityRenderer<Parachute.Canopy, State> {
		private final Shape shape;

		Drawn(EntityRendererProvider.Context c) {
			super(c);
			shape = new Shape(c.bakeLayer(SHAPE));
		}

		@Override
		public State createRenderState() {
			return new State();
		}

		@Override
		protected AABB getBoundingBoxForCulling(Parachute.Canopy e) {
			return super.getBoundingBoxForCulling(e).inflate(4);
		}

		@Override
		public void extractRenderState(Parachute.Canopy e, State s, float partial) {
			super.extractRenderState(e, s, partial);
			s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
			s.open = Mth.lerp(partial, e.openedO, e.opened);
			DyeColor c = e.owner == null ? null : Backpack.chute(Backpack.worn(e.owner));
			s.color = c == null ? DyeColor.WHITE : c;
		}

		@Override
		public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
			pose.pushPose();
			pose.mulPose(Axis.YP.rotationDegrees(180 - s.yaw));
			pose.translate(0, 1.5F, 0);
			pose.scale(-1, -1, 1);
			float w = 0.15F + 0.85F * s.open;
			pose.scale(w, 0.4F + 0.6F * s.open, w);
			out.submitModel(shape, s, pose, shape.renderType(LivingSeasons.id("textures/entity/parachute/" + s.color.getName() + ".png")), s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor, null);
			pose.popPose();
			super.submit(s, pose, out, camera);
		}
	}
}
