package dev.livingseasons.test;

import dev.livingseasons.air.Aircraft;
import dev.livingseasons.air.VehicleBench;
import dev.livingseasons.air.FallingBomb;
import dev.livingseasons.lab.Nukes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Flies a plane and a helicopter with the keys, as a player would, and drops a nuke. */
public class AircraftClientTest implements FabricClientGameTest {
	private static final int Y = 150;

	private static void look(ClientGameTestContext c, float yaw, float pitch) {
		c.runOnClient(mc -> {
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
	}

	private static String at(ClientGameTestContext c) {
		return c.computeOnClient(mc -> mc.player.getVehicle() == null ? "on foot" : mc.player.getVehicle().position() + " v " + mc.player.getVehicle().getDeltaMovement() + " yaw " + mc.player.getVehicle().getYRot());
	}

	private static void check(boolean ok, String claim) {
		System.out.println("[air] " + (ok ? "ok " : "FAIL ") + claim);
		if (!ok) throw new AssertionError("not true: " + claim);
	}

	private static Aircraft put(ServerLevel l, EntityType<Aircraft> type, double x, double z, int bomb, float yaw) {
		Aircraft a = type.create(l, EntitySpawnReason.COMMAND);
		a.snapTo(x, Y, z, yaw, 0);
		a.fill(Aircraft.TANK);
		a.hang(bomb);
		l.addFreshEntity(a);
		return a;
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
				for (int x = -12; x <= 12; x++) for (int z = -12; z <= 90; z++) l.setBlock(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				put(l, Aircraft.PLANE, 3.5, 7, 1, 205);
				put(l, Aircraft.HELICOPTER, -3.5, 7, 2, 150);
				l.setBlockAndUpdate(new BlockPos(0, Y, 3), VehicleBench.BLOCK.defaultBlockState());
				p.teleportTo(l, 0.5, Y, -2, Set.of(), 0, 5, true);
			});
			context.waitTicks(160);
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(5);
			context.takeScreenshot("aircraft");
			// Every nuke under both, from the side.
			for (int i = 1; i <= 5; i++) {
				int bomb = i;
				w.getServer().runOnServer(server -> {
					ServerLevel l = server.overworld();
					java.util.List<net.minecraft.world.entity.Entity> gone = new java.util.ArrayList<>();
					l.getAllEntities().forEach(gone::add);
					for (var e : gone) if (e instanceof Aircraft) e.discard();
					l.setBlockAndUpdate(new BlockPos(0, Y, 3), Blocks.AIR.defaultBlockState());
					put(l, Aircraft.PLANE, 3.5, 5, bomb, 90);
					put(l, Aircraft.HELICOPTER, -3.5, 5, bomb, 90);
					l.players().getFirst().teleportTo(l, 0.5, Y, -0.5, Set.of(), 0, 10, true);
				});
				context.waitTicks(30);
				context.takeScreenshot("rack_" + i);
			}
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				java.util.List<net.minecraft.world.entity.Entity> gone = new java.util.ArrayList<>();
				l.getAllEntities().forEach(gone::add);
				for (var e : gone) if (e instanceof Aircraft) e.discard();
				l.setBlockAndUpdate(new BlockPos(0, Y, 3), Blocks.AIR.defaultBlockState());
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				p.startRiding(put(l, Aircraft.PLANE, 0.5, 0.5, 1, 0));
			});
			context.waitTicks(10);
			context.runOnClient(mc -> {
				mc.options.hideGui = false;
				mc.gui.getChat().clearMessages(true);
			});
			look(context, 0, 0);
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(60);
			System.out.println("[air] rolling " + at(context));
			context.takeScreenshot("plane_seat");
			look(context, 0, -30);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(100);
			System.out.println("[air] climbing " + at(context));
			context.takeScreenshot("plane_climbs");
			double high = context.computeOnClient(mc -> mc.player.getVehicle() == null ? 0 : mc.player.getVehicle().getY());
			check(high > Y + 25, "it took off: " + high);
			look(context, 60, 0);
			// What the camera sees between two ticks must be even.
			double[] steps = new double[40];
			for (int i = 0; i < 40; i++) {
				context.waitTick();
				steps[i] = context.computeOnClient(mc -> {
					var v = mc.player.getVehicle();
					return Math.sqrt(v.distanceToSqr(v.xo, v.yo, v.zo));
				});
			}
			double worst = 0;
			for (int i = 1; i < 40; i++) worst = Math.max(worst, Math.abs(steps[i] - steps[i - 1]));
			check(worst < 0.06, "it moves evenly: " + worst + " of " + steps[39]);
			context.takeScreenshot("plane_turns");
			look(context, 60, 0);
			context.waitTicks(30);
			context.getInput().pressKey(o -> o.keyAttack);
			context.waitTicks(10);
			context.takeScreenshot("bomb_sure");
			context.getInput().pressKey(o -> o.keyAttack);
			context.waitTicks(8);
			boolean falls = w.getServer().computeOnServer(server -> {
				for (var e : server.overworld().getAllEntities()) if (e instanceof FallingBomb) return true;
				return false;
			});
			check(falls, "the bomb is on its way");
			look(context, 60, 20);
			context.waitTicks(10);
			context.takeScreenshot("bomb_falls");
			look(context, 60, -10);
			int blasts = 0;
			for (int i = 0; i < 40 && blasts == 0; i++) {
				context.waitTicks(5);
				blasts = w.getServer().computeOnServer(server -> Nukes.blasts(server.overworld()).size());
			}
			check(blasts == 1, "it went off");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(40);
			context.takeScreenshot("blast");
			String after = at(context);
			float health = context.computeOnClient(mc -> mc.player.getHealth());
			check(!after.equals("on foot") && health > 0, "the plane got away: " + after + " health " + health);
			context.getInput().releaseKey(o -> o.keyUp);
			// The helicopter.
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.stopRiding();
				p.teleportTo(l, 0.5, Y + 0.2, 60, Set.of(), 0, 0, true);
				p.setHealth(20);
			});
			context.waitTicks(40);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				for (int x = -6; x <= 6; x++) for (int z = 54; z <= 66; z++) l.setBlock(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				l.players().getFirst().startRiding(put(l, Aircraft.HELICOPTER, 0.5, 60, 2, 0));
			});
			context.waitTicks(10);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			look(context, 0, 0);
			context.getInput().holdKey(o -> o.keyJump);
			context.waitTicks(80);
			context.getInput().releaseKey(o -> o.keyJump);
			context.waitTicks(50);
			context.takeScreenshot("helicopter_seat");
			double y1 = context.computeOnClient(mc -> mc.player.getVehicle().getY());
			context.waitTicks(100);
			double y2 = context.computeOnClient(mc -> mc.player.getVehicle().getY());
			check(y1 > Y + 20 && Math.abs(y2 - y1) < 0.1, "the helicopter hovers: " + y1 + " " + y2);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(40);
			context.takeScreenshot("helicopter_flies");
			context.getInput().releaseKey(o -> o.keyUp);
			check(w.getServer().computeOnServer(server -> server.overworld().players().size()) == 1, "nobody was sent away for flying");
		}
	}
}
