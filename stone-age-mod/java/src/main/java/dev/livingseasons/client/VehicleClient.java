package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.drive.Car;
import dev.livingseasons.drive.Cart;
import dev.livingseasons.drive.Rolling;
import dev.livingseasons.drive.Vehicles;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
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
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

import java.util.stream.Stream;

/** How the car, the wagon and the storage trailer look, and what one hears of the car. */
class VehicleClient {
	private static final ModelLayerLocation CAR = layer("car"), ROVER = layer("moon_rover"), WAGON = layer("wagon"), TRAILER = layer("storage_trailer"), CHARIOT = layer("chariot"), LOCOMOTIVE = layer("locomotive"), PASSENGER = layer("passenger_car"), FREIGHT = layer("freight_car");
	static final ModelLayerLocation HARNESS = layer("harness");

	private static ModelLayerLocation layer(String name) {
		return new ModelLayerLocation(LivingSeasons.id(name), "main");
	}

	static void register() {
		Shutter.register();
		EntityModelLayerRegistry.registerModelLayer(CAR, VehicleShapes::car);
		EntityModelLayerRegistry.registerModelLayer(ROVER, VehicleShapes::moonRover);
		EntityModelLayerRegistry.registerModelLayer(WAGON, VehicleShapes::wagon);
		EntityModelLayerRegistry.registerModelLayer(TRAILER, VehicleShapes::storageTrailer);
		EntityModelLayerRegistry.registerModelLayer(CHARIOT, VehicleShapes::chariot);
		EntityModelLayerRegistry.registerModelLayer(LOCOMOTIVE, VehicleShapes::locomotive);
		EntityModelLayerRegistry.registerModelLayer(PASSENGER, VehicleShapes::passengerCar);
		EntityModelLayerRegistry.registerModelLayer(FREIGHT, VehicleShapes::freightCar);
		EntityModelLayerRegistry.registerModelLayer(HARNESS, VehicleShapes::harness);
		EntityRendererRegistry.register(Vehicles.CAR, c -> new Drawn<>(c, CAR, 0.28F));
		EntityRendererRegistry.register(Vehicles.ROVER, c -> new Drawn<>(c, ROVER, 0.38F));
		EntityRendererRegistry.register(Vehicles.WAGON, c -> new Drawn<>(c, WAGON, 0.5F));
		EntityRendererRegistry.register(Vehicles.TRAILER, c -> new Drawn<>(c, TRAILER, 0.5F));
		EntityRendererRegistry.register(Vehicles.CHARIOT, c -> new Drawn<>(c, CHARIOT, 0.56F));
		EntityRendererRegistry.register(Vehicles.LOCOMOTIVE, c -> new Drawn<>(c, LOCOMOTIVE, 0.31F));
		EntityRendererRegistry.register(Vehicles.PASSENGER, c -> new Drawn<>(c, PASSENGER, 0.22F));
		EntityRendererRegistry.register(Vehicles.FREIGHT, c -> new Drawn<>(c, FREIGHT, 0.22F));
		ClientEntityEvents.ENTITY_LOAD.register((e, level) -> {
			if (e instanceof Car a) Minecraft.getInstance().getSoundManager().queueTickingSound(new Motor(a));
		});
	}

	static class State extends EntityRenderState {
		float yaw, lean, way, wheel, shakes;
		boolean hitched;
		Harness.@Nullable Look harness;
	}

	static class Shape extends EntityModel<State> {
		private final ModelPart[] wheels, steers;
		private final ModelPart shafts, handle;

		Shape(ModelPart root) {
			super(root);
			wheels = find(root, "front_right_wheel", "front_left_wheel", "back_right_wheel", "back_left_wheel", "middle_right_wheel", "middle_left_wheel");
			handle = root.hasChild("handle") ? root.getChild("handle") : null;
			steers = handle == null ? new ModelPart[0] : find(root, "front_right_wheel", "front_left_wheel");
			shafts = root.hasChild("shafts") ? root.getChild("shafts") : null;
		}

		private static ModelPart[] find(ModelPart root, String... names) {
			return Stream.of(names).filter(root::hasChild).map(root::getChild).toArray(ModelPart[]::new);
		}

		@Override
		public void setupAnim(State s) {
			super.setupAnim(s);
			for (ModelPart w : wheels) w.xRot = s.way;
			for (ModelPart w : steers) w.yRot = s.wheel * Mth.DEG_TO_RAD;
			if (handle != null) handle.zRot = s.wheel * 3 * Mth.DEG_TO_RAD;
			if (shafts != null && !s.hitched) shafts.xRot = 0.24F;
		}
	}

	static class Drawn<T extends Rolling> extends EntityRenderer<T, State> {
		private final Shape shape;
		private final Identifier skin;
		private final float radius;
		private final Harness harness;

		Drawn(EntityRendererProvider.Context c, ModelLayerLocation layer, float radius) {
			super(c);
			shape = new Shape(c.bakeLayer(layer));
			skin = LivingSeasons.id("textures/entity/" + layer.model().getPath() + ".png");
			this.radius = radius;
			shadowRadius = 1.1F;
			harness = new Harness(c);
		}

		@Override
		public State createRenderState() {
			return new State();
		}

		@Override
		public void extractRenderState(T e, State s, float partial) {
			super.extractRenderState(e, s, partial);
			s.yaw = e.getYRot(partial);
			s.lean = Mth.lerp(partial, e.leanO, e.lean);
			s.way = Mth.lerp(partial, e.wayO, e.way) / radius;
			s.wheel = e instanceof Car c ? Mth.lerp(partial, c.wheelO, c.wheel) : 0;
			s.hitched = e instanceof Cart c && c.hitched();
			float hurt = e.getHurtTime() - partial;
			s.shakes = hurt > 0 ? Mth.sin(hurt) * hurt * Math.max(0, e.getDamage() - partial) / 10 * e.getHurtDir() : 0;
			s.harness = s.hitched && e instanceof Cart c ? harness.look(c, s, partial) : null;
		}

		static void place(State s, PoseStack ps) {
			ps.mulPose(Axis.YP.rotationDegrees(180 - s.yaw));
			ps.mulPose(Axis.XP.rotationDegrees(-s.lean));
			ps.mulPose(Axis.ZP.rotationDegrees(s.shakes));
			ps.translate(0, 1.5F, 0);
			ps.scale(-1, -1, 1);
		}

		@Override
		public void submit(State s, PoseStack ps, SubmitNodeCollector to, CameraRenderState camera) {
			ps.pushPose();
			place(s, ps);
			to.submitModel(shape, s, ps, shape.renderType(skin), s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor, null);
			ps.popPose();
			if (s.harness != null) harness.submit(s.harness, ps, to, s.lightCoords);
			super.submit(s, ps, to, camera);
		}

		/** The poles reach far ahead of what one bumps into. */
		@Override
		protected AABB getBoundingBoxForCulling(T e) {
			return super.getBoundingBoxForCulling(e).inflate(7, 2, 7);
		}
	}

	/** Goes on as long as somebody drives. */
	static class Motor extends AbstractTickableSoundInstance {
		private final Car of;

		Motor(Car of) {
			super(Vehicles.ENGINE, SoundSource.NEUTRAL, of.getRandom());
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
			volume = Mth.lerp(0.15F, volume, of.runs() ? of instanceof dev.livingseasons.drive.Rover ? 0.15F : 0.7F : 0.001F);
			pitch = Mth.lerp(0.15F, pitch, (of instanceof dev.livingseasons.drive.Rover ? 1.4F : 0.75F) + Math.min(1, fast) * 0.75F);
		}
	}
}
