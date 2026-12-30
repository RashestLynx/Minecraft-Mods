package dev.livingseasons.test;

import dev.livingseasons.air.Aircraft;
import dev.livingseasons.client.GpsScreen;
import dev.livingseasons.drive.Car;
import dev.livingseasons.item.Gps;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Pins places, and lets a helicopter and a plane fly to them over real land. */
public class GpsClientTest implements FabricClientGameTest {
	private static void check(boolean ok, String claim) {
		System.out.println("[gps] " + (ok ? "ok " : "FAIL ") + claim);
		if (!ok) throw new AssertionError("not true: " + claim);
	}

	private static void tell(TestSingleplayerContext w, int what, int which, String name, int x, int z) {
		w.getServer().runOnServer(s -> Gps.told(s.overworld().players().getFirst(), new Gps.Told(what, which, name, x, z)));
	}

	private static double[] at(ClientGameTestContext c) {
		return c.computeOnClient(mc -> mc.player.getVehicle() == null ? null : new double[] {mc.player.getVehicle().getX(), mc.player.getVehicle().getY(), mc.player.getVehicle().getZ()});
	}

	private static boolean auto(ClientGameTestContext c) {
		return c.computeOnClient(mc -> mc.player.getVehicle() instanceof Aircraft a && a.auto() != null);
	}

	private static void sit(TestSingleplayerContext w, EntityType<Aircraft> type, double x, double y, double z) {
		w.getServer().runOnServer(s -> {
			ServerLevel l = s.overworld();
			ServerPlayer p = l.players().getFirst();
			if (p.getVehicle() != null) p.getVehicle().discard();
			Aircraft a = type.create(l, EntitySpawnReason.COMMAND);
			a.snapTo(x, y, z, 0, 0);
			a.fill(Aircraft.TANK);
			l.addFreshEntity(a);
			p.startRiding(a, true, true);
		});
	}

	@Override
	public void runTest(ClientGameTestContext c) {
		c.runOnClient(mc -> mc.options.renderDistance().set(10));
		try (TestSingleplayerContext w = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("garden")).create()) {
			c.getInput().resizeWindow(1280, 720);
			c.waitTicks(200);
			int[] o = w.getServer().computeOnServer(s -> {
				dev.livingseasons.space.Moon.satellites(s, 4);
				ServerLevel l = s.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				l.setDayTime(5000);
				l.setWeatherParameters(24000, 0, false, false);
				p.getInventory().setItem(0, new ItemStack(Gps.GPS));
				p.getInventory().setSelectedSlot(0);
				return new int[] {p.getBlockX(), p.getBlockZ()};
			});
			tell(w, Gps.Told.PIN, 0, "Home", 0, 0);
			tell(w, Gps.Told.ADD, 0, "Iron mine", o[0] + 180, o[1] + 90);
			tell(w, Gps.Told.ADD, 0, "Lake house", o[0] - 1400, o[1] + 320);
			tell(w, Gps.Told.GO, 1, "", 0, 0);
			c.waitTicks(70);
			c.takeScreenshot("gps_hand");
			c.getInput().pressKey(o2 -> o2.keyUse);
			c.waitTicks(10);
			check(c.computeOnClient(mc -> mc.screen instanceof GpsScreen), "using it opens its screen");
			c.takeScreenshot("gps_screen");
			c.setScreen(() -> null);
			// The helicopter, first under something
			w.getServer().runOnServer(s -> {
				ServerLevel l = s.overworld();
				for (int x = -4; x <= 4; x++) for (int z = -4; z <= 70; z++) l.setBlock(new BlockPos(o[0] + x, 200, o[1] + z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
			});
			double low = c.computeOnClient(mc -> mc.player.getY());
			sit(w, Aircraft.HELICOPTER, o[0] + 0.5, low + 0.5, o[1] + 0.5);
			c.waitTicks(20);
			tell(w, Gps.Told.FLY, 1, "", 0, 0);
			c.waitTicks(5);
			check(!auto(c), "not under a roof");
			sit(w, Aircraft.HELICOPTER, o[0] + 0.5, 201, o[1] + 0.5);
			c.waitTicks(30);
			tell(w, Gps.Told.FLY, 1, "", 0, 0);
			c.waitTicks(10);
			check(auto(c), "the autopilot is on");
			c.waitTicks(150);
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			c.waitTicks(5);
			c.takeScreenshot("autopilot_helicopter");
			int i = 0;
			while (auto(c) && i++ < 200) c.waitTicks(10);
			double[] v = at(c);
			check(v != null && Math.hypot(v[0] - o[0] - 180.5, v[2] - o[1] - 90.5) < 4 && c.computeOnClient(mc -> Gps.pins(mc.player).target() == null), "it landed at the mine: " + java.util.Arrays.toString(v));
			c.waitTicks(20);
			c.takeScreenshot("autopilot_landed");
			// The plane, from the air
			sit(w, Aircraft.PLANE, v[0], 170, v[2]);
			c.waitTicks(20);
			tell(w, Gps.Told.FLY, 0, "", 0, 0);
			c.waitTicks(200);
			c.takeScreenshot("autopilot_plane");
			double most = 0;
			for (i = 0; i < 60; i++) {
				c.waitTicks(10);
				v = at(c);
				check(v != null, "the plane still flies");
				if (i > 20) most = Math.max(most, Math.hypot(v[0] - o[0], v[2] - o[1]));
			}
			check(auto(c) && most < 130, "it circles over home: " + most);
			c.getInput().holdKeyFor(o2 -> o2.keyUp, 10);
			c.waitTicks(5);
			check(!auto(c), "a key takes over");
			// The plane, from the ground, and the car
			sit(w, Aircraft.PLANE, o[0] + 0.5, 201, o[1] + 0.5);
			c.waitTicks(30);
			tell(w, Gps.Told.FLY, 2, "", 0, 0);
			c.waitTicks(5);
			check(auto(c), "it may take off");
			c.waitTicks(180);
			v = at(c);
			check(v != null && v[1] > 205 && v[0] < o[0] - 20, "it took off by itself and turned there: " + java.util.Arrays.toString(v));
			w.getServer().runOnServer(s -> {
				ServerLevel l = s.overworld();
				ServerPlayer p = l.players().getFirst();
				p.getVehicle().discard();
				Car car = dev.livingseasons.drive.Vehicles.CAR.create(l, EntitySpawnReason.COMMAND);
				car.snapTo(o[0] + 0.5, 201, o[1] + 20.5, 0, 0);
				l.addFreshEntity(car);
				p.teleportTo(l, o[0] + 0.5, 201, o[1] + 20.5, Set.of(), 0, 10, true);
				p.startRiding(car, true, true);
			});
			c.waitTicks(80);
			c.takeScreenshot("gps_car");
		}
	}
}
