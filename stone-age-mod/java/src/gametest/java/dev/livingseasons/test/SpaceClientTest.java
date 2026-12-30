package dev.livingseasons.test;

import dev.livingseasons.space.Base;
import dev.livingseasons.space.Moon;
import dev.livingseasons.space.MoonLand;
import dev.livingseasons.space.Rocket;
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

/** Pictures of the rocket, the moon and a base, and a flight with the keys. */
public class SpaceClientTest implements FabricClientGameTest {
	private static void look(ClientGameTestContext c, float yaw, float pitch) {
		c.runOnClient(mc -> {
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
	}

	private static Rocket rocket(ServerLevel l, double x, double y, double z) {
		Rocket r = Rocket.ROCKET.create(l, EntitySpawnReason.COMMAND);
		r.snapTo(x, y, z, 180, 0);
		r.fuel(4);
		l.addFreshEntity(r);
		return r;
	}

	private static void dress(ServerPlayer p) {
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], new ItemStack(Moon.CLOTHES.get(i)));
		p.getInventory().add(new ItemStack(Moon.AIR_TANK));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(12));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("air")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				l.setDayTime(5000);
				l.setWeatherParameters(24000, 0, false, false);
				for (int x = -12; x <= 12; x++) for (int z = -12; z <= 20; z++) l.setBlock(new BlockPos(x, 149, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				for (int x = -1; x <= 1; x++) for (int z = 9; z <= 11; z++) l.setBlock(new BlockPos(x, 150, z), Base.PAD.defaultBlockState(), 3);
				rocket(l, 0.5, 150.2, 10.5);
				p.setGameMode(GameType.SURVIVAL);
				dress(p);
				p.teleportTo(l, 4.5, 150, -1, Set.of(), 20, -12, true);
			});
			context.waitTicks(120);
			context.takeScreenshot("space_pad");
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				for (var e : server.overworld().getAllEntities()) if (e instanceof Rocket r) {
					p.startRiding(r);
					break;
				}
			});
			context.waitTicks(60);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.getInput().holdKeyFor(o -> o.keyJump, 5);
			context.waitTicks(185);
			look(context, 0, 10);
			context.waitTicks(40);
			context.takeScreenshot("space_liftoff");
			boolean there = false;
			for (int i = 0; i < 80 && !there; i++) {
				context.waitTicks(10);
				there = context.computeOnClient(mc -> mc.level != null && Moon.on(mc.level));
			}
			if (!there) throw new AssertionError("not true: the rocket gets to the moon");
			context.waitTicks(60);
			context.takeScreenshot("space_landing");
			boolean down = false;
			for (int i = 0; i < 80 && !down; i++) {
				context.waitTicks(10);
				down = context.computeOnClient(mc -> mc.player.getVehicle() instanceof Rocket r && r.phase() == Rocket.STANDS);
			}
			if (!down) throw new AssertionError("not true: it lands");
			context.waitTicks(40);
			context.takeScreenshot("space_landed");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			w.getServer().runOnServer(server -> {
				ServerLevel m = server.getLevel(Moon.MOON);
				ServerPlayer p = m.players().getFirst();
				p.stopRiding();
				BlockPos r = p.blockPosition();
				p.teleportTo(m, r.getX() + 7.5, MoonLand.height(r.getX() + 7, r.getZ() + 7) + 0.1, r.getZ() + 7.5, Set.of(), 135, -5, true);
			});
			context.waitTicks(60);
			context.takeScreenshot("space_view");
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(25);
			context.getInput().releaseKey(o -> o.keyUp);
			look(context, -45, 35);
			context.waitTicks(20);
			context.takeScreenshot("space_prints");
			double from = context.computeOnClient(mc -> mc.player.getY());
			context.getInput().holdKeyFor(o -> o.keyJump, 2);
			double top = from;
			for (int i = 0; i < 80; i++) {
				context.waitTicks(1);
				top = Math.max(top, context.computeOnClient(mc -> mc.player.getY()));
			}
			System.out.println("[space] jumps " + (top - from));
			if (top - from < 4 || top - from > 9) throw new AssertionError("not true: jumps are six times as high: " + (top - from));
			// Where the Earth hangs, seen by day and by night
			look(context, 90, -45);
			context.waitTicks(10);
			context.takeScreenshot("space_sky_west");
			look(context, -90, -45);
			context.waitTicks(10);
			context.takeScreenshot("space_sky_east");
			w.getServer().runOnServer(server -> server.overworld().setDayTime(18000 + 96000));
			context.waitTicks(30);
			context.takeScreenshot("space_night_east");
			look(context, 90, -45);
			context.waitTicks(10);
			context.takeScreenshot("space_night_west");
			w.getServer().runOnServer(server -> {
				server.overworld().setDayTime(3000);
				ServerLevel m = server.getLevel(Moon.MOON);
				ServerPlayer p = m.players().getFirst();
				BlockPos o = new BlockPos(p.getBlockX() + 20, 0, p.getBlockZ()).atY(MoonLand.height(p.getBlockX() + 20, p.getBlockZ()) + 1);
				for (int x = -8; x <= 16; x++) for (int z = -10; z <= 14; z++) for (int y = -4; y <= 14; y++) m.setBlock(o.offset(x, y, z), (y < 0 ? Moon.DUST : Blocks.AIR).defaultBlockState(), 2);
				for (int x = 0; x < 7; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 7; z++) if (x % 6 == 0 || y % 4 == 0 || z % 6 == 0) m.setBlock(o.offset(x, y, z), (z == 0 && x == 3 && (y == 1 || y == 2) ? Base.AIRLOCK : y >= 1 && y <= 3 && (x % 6 == 0 && z > 1 && z < 5 || z == 0 && x != 3 && x % 6 != 0 && y == 2) ? Base.WINDOW : Base.HULL).defaultBlockState(), 3);
				m.setBlock(o.offset(5, 1, 5), Base.OXYGENATOR.defaultBlockState(), 3);
				((Base.Node) m.getBlockEntity(o.offset(5, 1, 5))).put(Base.HOLDS, 100);
				m.setBlock(o.offset(1, 5, 1), Base.SOLAR.defaultBlockState(), 3);
				m.setBlock(o.offset(3, 5, 1), Base.SOLAR.defaultBlockState(), 3);
				m.setBlock(o.offset(5, 5, 1), Base.POWER_CELL.defaultBlockState(), 3);
				m.setBlock(o.offset(-2, 0, -1), Base.TETHER.defaultBlockState(), 3);
				m.setBlock(o.offset(-4, 0, -6), Base.TETHER.defaultBlockState(), 3);
				p.teleportTo(m, o.getX() - 4.5, o.getY(), o.getZ() - 7.5, Set.of(), -45, 5, true);
			});
			context.waitTicks(120);
			context.takeScreenshot("space_base");
			w.getServer().runOnServer(server -> {
				ServerLevel m = server.getLevel(Moon.MOON);
				ServerPlayer p = m.players().getFirst();
				p.teleportTo(m, p.getX() + 5.5, p.getY() + 1, p.getZ() + 9, Set.of(), -60, 20, true);
			});
			context.waitTicks(60);
			context.takeScreenshot("space_room");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(10);
			context.takeScreenshot("space_suit");
		}
	}
}
