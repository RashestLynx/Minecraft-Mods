package dev.livingseasons.test;

import dev.livingseasons.horse.Bond;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Really rides a horse with the keys: it gallops, slides to a halt, and lies down when it is badly hurt. */
public class HorseClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("horse")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			Horse[] x = {null};
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				l.setDayTime(6000);
				l.setWeatherParameters(12000, 0, false, false);
				BlockPos at = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (int a = -6; a <= 6; a++) for (int b = -6; b <= 90; b++) l.setBlock(at.offset(a, -1, b), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				p.teleportTo(l, at.getX() + 0.5, 200, at.getZ() + 0.5, Set.of(), 0, 10, true);
				Horse h = EntityType.HORSE.create(l, EntitySpawnReason.COMMAND);
				h.snapTo(at.getX() + 0.5, 200, at.getZ() + 0.5, 0, 0);
				h.setTamed(true);
				h.setOwner(p);
				h.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				l.addFreshEntity(h);
				Bond.add(h, p, 280);
				p.startRiding(h, true, true);
				x[0] = h;
			});
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(20);
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(30);
			double walk = w.getServer().computeOnServer(s -> x[0].getZ());
			context.waitTicks(20);
			double a = w.getServer().computeOnServer(s -> x[0].getZ());
			context.getInput().holdKey(o -> o.keySprint);
			context.waitTicks(20);
			double b = w.getServer().computeOnServer(s -> x[0].getZ());
			context.waitTicks(20);
			double c = w.getServer().computeOnServer(s -> x[0].getZ());
			context.takeScreenshot("gallop");
			if (c - b < (a - walk) * 1.2) throw new AssertionError("it does not gallop: " + (a - walk) + " then " + (c - b));
			context.getInput().releaseKey(o -> o.keyUp);
			context.getInput().holdKey(o -> o.keyDown);
			context.waitTicks(7);
			context.takeScreenshot("skid");
			context.getInput().releaseKey(o -> o.keyDown);
			context.getInput().releaseKey(o -> o.keySprint);
			context.waitTicks(30);
			context.getInput().pressKey(o -> dev.livingseasons.client.GunHud.WHISTLE);
			context.waitTicks(5);
			context.takeScreenshot("pat");
			w.getServer().runOnServer(s -> x[0].hurtServer(s.overworld(), s.overworld().damageSources().cactus(), 200));
			context.waitTicks(20);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			w.getServer().runOnServer(s -> s.overworld().players().getFirst().teleportTo(s.overworld(), x[0].getX() - 3.5, 200, x[0].getZ() - 2, Set.of(), -60, 25, true));
			context.waitTicks(10);
			context.takeScreenshot("down");
			if (!context.computeOnClient(mc -> { for (var e : mc.level.entitiesForRendering()) if (Bond.isDown(e)) return true; return false; })) throw new AssertionError("the client does not know that it is down");
		}
	}
}
