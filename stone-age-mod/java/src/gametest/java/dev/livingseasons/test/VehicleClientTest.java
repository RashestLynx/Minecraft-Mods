package dev.livingseasons.test;

import dev.livingseasons.air.Aircraft;
import dev.livingseasons.drive.Car;
import dev.livingseasons.drive.Cart;
import dev.livingseasons.drive.Vehicles;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Drives the car, the wagon and a donkey with a trailer, with the keys. */
public class VehicleClientTest implements FabricClientGameTest {
	private static Entity rider;

	private static final int Y = 150;

	private static void look(ClientGameTestContext c, float yaw, float pitch) {
		c.runOnClient(mc -> {
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
	}

	private static void check(boolean ok, String claim) {
		System.out.println("[drive] " + (ok ? "ok " : "FAIL ") + claim);
	}

	private static <T extends Entity> T put(ServerLevel l, EntityType<T> type, double x, double z, float yaw) {
		T e = type.create(l, EntitySpawnReason.COMMAND);
		e.snapTo(x, Y, z, yaw, 0);
		l.addFreshEntity(e);
		return e;
	}

	private static AbstractHorse horse(ServerLevel l, EntityType<? extends AbstractHorse> type, double x, double z, ServerPlayer p) {
		AbstractHorse h = put(l, type, x, z, 0);
		h.setTamed(true);
		h.setOwner(p);
		h.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		return h;
	}

	private static double[] ride(ClientGameTestContext c, int ticks) {
		double[] last = new double[3], out = new double[2];
		for (int i = 0; i < ticks; i++) {
			c.waitTick();
			double[] at = c.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getZ()});
			double step = Math.hypot(at[0] - last[0], at[1] - last[1]);
			if (i > 1) out[0] = Math.max(out[0], Math.abs(step - last[2]));
			out[1] = step;
			last = new double[] {at[0], at[1], step};
		}
		return out;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(10));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("air")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(5000);
				l.setWeatherParameters(24000, 0, false, false);
				for (int x = -40; x <= 14; x++) for (int z = -12; z <= 120; z++) l.setBlock(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				put(l, Vehicles.CAR, 4.5, 6, 215);
				put(l, Vehicles.WAGON, -1, 9, 160);
				put(l, Vehicles.TRAILER, -5.5, 6, 140);
				p.teleportTo(l, 0.5, Y, -1, Set.of(), 0, 8, true);
			});
			context.waitTicks(160);
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(5);
			context.takeScreenshot("vehicles");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				List<net.minecraft.world.entity.Entity> gone = new java.util.ArrayList<>();
				l.getAllEntities().forEach(gone::add);
				for (var e : gone) if (e instanceof Car || e instanceof Cart) e.discard();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				Car c = put(l, Vehicles.CAR, 0.5, 0.5, 0);
				c.fill(Aircraft.TANK);
				p.startRiding(c);
			});
			context.waitTicks(10);
			context.runOnClient(mc -> {
				mc.options.hideGui = false;
				mc.gui.getChat().clearMessages(true);
			});
			look(context, 0, 8);
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(20);
			context.takeScreenshot("car_seat");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			double[] e = ride(context, 40);
			check(e[0] < 0.04 && e[1] > 0.5, "the car drives evenly: " + e[0] + " at " + e[1]);
			look(context, 70, 15);
			e = ride(context, 25);
			context.takeScreenshot("car_turns");
			check(e[0] < 0.06, "and turns evenly: " + e[0]);
			context.getInput().releaseKey(o -> o.keyUp);
			context.getInput().holdKey(o -> o.keyDown);
			context.waitTicks(50);
			context.getInput().releaseKey(o -> o.keyDown);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				Entity c = p.getVehicle();
				p.stopRiding();
				if (c != null) c.discard();
				p.teleportTo(l, 0.5, Y, 0.5, Set.of(), 0, 0, true);
				Cart cart = put(l, Vehicles.WAGON, 0.5, 0.5, 0);
				horse(l, EntityType.HORSE, 2, 5, p);
				horse(l, EntityType.HORSE, -1, 5, p);
				p.startRiding(cart);
			});
			context.waitTicks(5);
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				((Cart) p.getVehicle()).hitch(server.overworld(), p);
			});
			look(context, 0, 10);
			context.waitTicks(50);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			context.takeScreenshot("wagon_seat");
			context.runOnClient(mc -> mc.options.hideGui = true);
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				rider = p.getVehicle();
				p.stopRiding();
				p.teleportTo(server.overworld(), 5.5, Y + 1, 8, Set.of(), 125, 22, true);
			});
			context.waitTicks(15);
			context.takeScreenshot("harness");
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().startRiding(rider));
			look(context, 0, 12);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(10);
			context.takeScreenshot("reins_front");
			look(context, 60, 15);
			context.waitTicks(10);
			context.takeScreenshot("reins_side");
			look(context, 0, 10);
			context.runOnClient(mc -> mc.options.hideGui = false);
			context.waitTicks(10);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(30);
			e = ride(context, 40);
			check(e[1] > 0.12 && e[0] < 0.08, "the wagon rolls evenly: " + e[0] + " at " + e[1]);
			look(context, 60, 20);
			e = ride(context, 30);
			context.takeScreenshot("wagon_turns");
			context.waitTicks(50);
			float yaw = context.computeOnClient(mc -> mc.player.getVehicle().getYRot());
			check(e[0] < 0.1 && Math.abs(yaw - 60) < 25, "and turns: " + e[0] + " to " + yaw);
			context.getInput().releaseKey(o -> o.keyUp);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.stopRiding();
				l.getAllEntities().forEach(x -> {
					if (x instanceof Cart || x instanceof AbstractHorse) x.discard();
				});
				p.teleportTo(l, 0.5, Y, 0.5, Set.of(), 0, 0, true);
				Cart cart = put(l, Vehicles.TRAILER, 0.5, 0.5, 0);
				horse(l, EntityType.DONKEY, 0.5, 3.5, p);
			});
			context.waitTicks(5);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				l.getAllEntities().forEach(x -> {
					if (x instanceof Cart c) {
						c.hitch(l, p);
						c.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
					}
				});
			});
			context.waitTicks(10);
			check(context.computeOnClient(mc -> mc.screen instanceof ContainerScreen), "the trailer opens");
			context.takeScreenshot("trailer_open");
			context.setScreen(() -> null);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				l.getAllEntities().forEach(x -> {
					if (x instanceof AbstractHorse) l.players().getFirst().startRiding(x);
				});
			});
			context.waitTicks(10);
			context.getInput().holdKey(o -> o.keyUp);
			look(context, 0, 15);
			context.waitTicks(40);
			look(context, 50, 20);
			context.waitTicks(20);
			context.takeScreenshot("trailer_follows");
			double far = w.getServer().computeOnServer(server -> {
				Entity c = null;
				for (Entity x : server.overworld().getAllEntities()) if (x instanceof Cart) c = x;
				return c == null ? 99 : (double) c.distanceTo(server.overworld().players().getFirst());
			});
			check(far < 4.5, "the trailer follows the donkey: " + far);
			context.getInput().releaseKey(o -> o.keyUp);
		}
	}
}
