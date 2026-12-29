package dev.livingseasons.test;

import dev.livingseasons.air.Aircraft;
import dev.livingseasons.air.VehicleBench;
import dev.livingseasons.drive.Fuel;
import dev.livingseasons.drive.Vehicles;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Set;

/** Pictures of the oil pump, the refinery and the cans. */
public class FuelClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext c) {
		try (TestSingleplayerContext w = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("garden")).create()) {
			c.getInput().resizeWindow(1280, 720);
			c.waitTicks(300);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(5000);
				l.setWeatherParameters(12000, 0, false, false);
				BlockPos o = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (int x = -14; x <= 14; x++) for (int z = -5; z <= 20; z++) l.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 2);
				for (int i = 0; i < 3; i++) {
					l.setBlock(o.offset(4 - i * 2, -1, 4), Blocks.SAND.defaultBlockState(), 2);
					l.setBlock(o.offset(4 - i * 2, 0, 4), Fuel.PUMP.defaultBlockState(), 2);
				}
				l.setBlock(o.offset(-2, 0, 4), Fuel.REFINERY.defaultBlockState(), 2);
				l.setBlock(o.offset(-4, 0, 4), VehicleBench.BLOCK.defaultBlockState(), 2);
				if (l.getBlockEntity(o.offset(-2, 0, 4)) instanceof Fuel.RefineryEntity r) {
					r.crude = 8;
					r.heat = Fuel.COAL * 4;
				}
				Entity car = Vehicles.CAR.create(l, EntitySpawnReason.COMMAND), plane = Aircraft.PLANE.create(l, EntitySpawnReason.COMMAND);
				car.snapTo(o.getX() + 5, 200, o.getZ() + 10, 215, 0);
				plane.snapTo(o.getX() - 3, 200, o.getZ() + 12, 145, 0);
				l.addFreshEntity(car);
				l.addFreshEntity(plane);
				int n = 0;
				for (var i : List.of(Fuel.EMPTY, Fuel.CRUDE, Fuel.GASOLINE, Fuel.JET, Fuel.PUMP.asItem(), Fuel.REFINERY.asItem(), Items.COAL, Items.AIR)) p.getInventory().setItem(n++, new ItemStack(i, 4));
				p.getInventory().setSelectedSlot(7);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				p.teleportTo(l, o.getX() + 0.5, 200.2, o.getZ() - 0.6, Set.of(), 0, 8, true);
			});
			c.waitTicks(100);
			c.takeScreenshot("fuel");
			c.runOnClient(mc -> { mc.options.hideGui = true; mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON); });
			c.waitTicks(17);
			c.takeScreenshot("fuel_clean");
		}
	}
}
