package dev.livingseasons.test;

import dev.livingseasons.space.Moon;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.Set;

/** Steps and landings on the moon throw up dust. */
public class MoonDustClientTest implements FabricClientGameTest {
	private static int grains(ClientGameTestContext c) {
		return Integer.parseInt(c.computeOnClient(mc -> mc.particleEngine.countParticles()).trim());
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			context.getInput().resizeWindow(1280, 720);
			w.getServer().runOnServer(server -> {
				ServerLevel m = server.getLevel(Moon.MOON);
				ServerPlayer p = server.overworld().players().getFirst();
				for (int x = -4; x <= 4; x++) for (int z = -4; z <= 40; z++) m.setBlock(new BlockPos(x, 180, z), Moon.DUST.defaultBlockState(), 2);
				p.setGameMode(GameType.SURVIVAL);
				EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
				for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], new ItemStack(Moon.CLOTHES.get(i)));
				p.getInventory().add(new ItemStack(Moon.AIR_TANK));
				p.teleportTo(m, 0.5, 181, 0.5, Set.of(), 0, 15, true);
			});
			context.waitTicks(100);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.getInput().holdKey(o -> o.keyUp);
			context.getInput().holdKey(o -> o.keySprint);
			int most = 0;
			for (int i = 0; i < 30; i++) {
				context.waitTicks(1);
				most = Math.max(most, grains(context));
				if (i == 14 || i == 19 || i == 24) context.takeScreenshot("dust_run_" + i);
			}
			context.getInput().releaseKey(o -> o.keyUp);
			context.getInput().releaseKey(o -> o.keySprint);
			context.waitTicks(80);
			int still = grains(context);
			context.getInput().holdKeyFor(o -> o.keyJump, 2);
			context.waitTicks(10);
			int land = 0;
			for (int i = 0; i < 120 && land < 3; i++) {
				context.waitTicks(1);
				if (context.computeOnClient(mc -> mc.player.onGround())) land++;
			}
			context.waitTicks(2);
			int down = grains(context);
			context.takeScreenshot("dust_land");
			System.out.println("[dust] running " + most + ", standing " + still + ", landing " + down);
			if (most < still + 10) throw new AssertionError("not true: running throws up dust: " + most + " " + still);
			if (down < still + 10) throw new AssertionError("not true: landing throws up dust: " + down + " " + still);
		}
	}
}
