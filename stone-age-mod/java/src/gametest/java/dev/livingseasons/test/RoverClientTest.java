package dev.livingseasons.test;

import dev.livingseasons.drive.Rover;
import dev.livingseasons.drive.Vehicles;
import dev.livingseasons.space.Moon;
import dev.livingseasons.space.MoonLand;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Drives the rover over the moon with the keys: on the flat, over a ridge, and at night. */
public class RoverClientTest implements FabricClientGameTest {
	private static void look(ClientGameTestContext c, float yaw, float pitch) {
		c.runOnClient(mc -> {
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
	}

	private static double[] at(ClientGameTestContext c) {
		return c.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getY(), mc.player.getZ()});
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(10));
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			context.getInput().resizeWindow(1280, 720);
			int ground = MoonLand.height(0, 0) + 3;
			w.getServer().runOnServer(server -> {
				server.overworld().setDayTime(4000);
				ServerLevel m = server.getLevel(Moon.MOON);
				ServerPlayer p = server.overworld().players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
				for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], new ItemStack(Moon.CLOTHES.get(i)));
				p.getInventory().add(new ItemStack(Moon.AIR_TANK));
				p.teleportTo(m, 3.6, ground, 4.4, Set.of(), 138, 18, true);
				// A strip of dust to drive on, with a ridge of one block across it.
				for (int x = -8; x <= 8; x++) for (int z = -8; z <= 150; z++) {
					for (int y = 1; y < 12; y++) m.setBlock(new BlockPos(x, ground - 1 + y, z), Blocks.AIR.defaultBlockState(), 2);
					for (int y = 0; y > -8; y--) m.setBlock(new BlockPos(x, ground - 1 + y, z), Moon.DUST.defaultBlockState(), 2);
					if (z >= 60 && z < 63) m.setBlock(new BlockPos(x, ground, z), Moon.DUST.defaultBlockState(), 2);
				}
				Rover r = Vehicles.ROVER.create(m, EntitySpawnReason.COMMAND);
				r.snapTo(0.5, ground, 0.5, 0, 0);
				r.fill(Rover.BATTERY / 2);
				m.addFreshEntity(r);
				var stand = new net.minecraft.world.entity.decoration.ArmorStand(m, 6.5, ground, 25.5);
				stand.snapTo(6.5, ground, 25.5, 80, 8);
				stand.setYHeadRot(80);
				stand.setInvisible(true);
				m.addFreshEntity(stand);
			});
			context.waitTicks(120);
			context.runOnClient(mc -> {
				mc.options.hideGui = true;
				mc.gui.getChat().clearMessages(true);
			});
			context.waitTicks(3);
			context.takeScreenshot("rover_front");
			w.getServer().runOnServer(s -> s.getLevel(Moon.MOON).players().getFirst().teleportTo(s.getLevel(Moon.MOON), -3.4, ground, -4, Set.of(), -40, 18, true));
			context.waitTicks(8);
			context.takeScreenshot("rover_back");
			w.getServer().runOnServer(s -> {
				ServerPlayer p = s.getLevel(Moon.MOON).players().getFirst();
				s.getLevel(Moon.MOON).getEntities(p, p.getBoundingBox().inflate(20), e -> e instanceof Rover).forEach(p::startRiding);
			});
			context.waitTicks(10);
			context.runOnClient(mc -> mc.options.hideGui = false);
			look(context, 0, 10);
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(25);
			context.takeScreenshot("rover_seat");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			double highest = 0;
			boolean seen = false;
			java.util.List<Double> steps = new java.util.ArrayList<>();
			int up = 0, shots = 0;
			double[] was = at(context);
			for (int i = 0; i < 170; i++) {
				context.waitTick();
				double[] now = at(context);
				steps.add(Math.hypot(now[0] - was[0], now[2] - was[2]));
				if (now[2] > 55) highest = Math.max(highest, now[1]);
				if (context.computeOnClient(mc -> mc.player.getVehicle() != null && !mc.player.getVehicle().onGround())) up++;
				if (i == 25 || now[2] > 64 && shots++ == 4) context.takeScreenshot(i == 25 ? "rover_drives" : "rover_hops");
				if (now[2] > 27 && !seen) {
					// From the side, out of the eyes of a stand.
					seen = true;
					context.runOnClient(mc -> {
						mc.options.setCameraType(CameraType.FIRST_PERSON);
						for (var e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.decoration.ArmorStand) mc.setCameraEntity(e);
					});
					context.waitTicks(2);
					context.takeScreenshot("rover_dust");
					context.runOnClient(mc -> {
						mc.setCameraEntity(mc.player);
						mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
					});
					now = at(context);
				}
				was = now;
				if (now[2] > 130) break;
			}
			context.getInput().releaseKey(o -> o.keyUp);
			context.getInput().holdKey(o -> o.keyDown);
			context.waitTicks(25);
			context.getInput().releaseKey(o -> o.keyDown);
			w.getServer().runOnServer(s -> s.overworld().setDayTime(Moon.NOON + Moon.DAY / 2));
			look(context, 180, 8);
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(70);
			context.takeScreenshot("rover_night");
			context.getInput().releaseKey(o -> o.keyUp);
			// Most of its steps at full speed: now and then two of them fall into one tick here.
			java.util.Collections.sort(steps);
			double fastest = steps.get(steps.size() * 3 / 4);
			int left = context.computeOnClient(mc -> mc.player.getVehicle() instanceof Rover r ? r.percent() : -1);
			System.out.println("[rover] fastest " + fastest + " highest " + (highest - ground) + " ticks in the air " + up + " z " + was[2] + " battery " + left);
			if (fastest < 0.5 || fastest > 0.75) throw new AssertionError("not true: about as fast as meant: " + fastest);
			if (was[2] < 66) throw new AssertionError("not true: it climbs a block: " + was[2]);
			if (left < 40 || left > 50) throw new AssertionError("not true: driving uses the battery: " + left);
		}
	}
}
