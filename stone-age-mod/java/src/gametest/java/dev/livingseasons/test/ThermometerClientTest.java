package dev.livingseasons.test;

import dev.livingseasons.block.ModBlocks;
import dev.livingseasons.block.ThermometerBlock;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Pictures of thermometers on a wall, one of them by a fire. */
public class ThermometerClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(60);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(6000);
				BlockPos at = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (int x = -9; x <= 9; x++) for (int z = -6; z <= 3; z++) l.setBlockAndUpdate(at.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int x = -9; x <= 9; x++) for (int y = 0; y < 4; y++) l.setBlockAndUpdate(at.offset(x, y, 3), Blocks.SPRUCE_PLANKS.defaultBlockState());
				for (int x : new int[]{-7, 0, 1}) l.setBlockAndUpdate(at.offset(x, 1, 2), ModBlocks.THERMOMETER.defaultBlockState().setValue(ThermometerBlock.FACING, Direction.NORTH));
				l.setBlockAndUpdate(at.offset(-7, 0, 1), Blocks.CAMPFIRE.defaultBlockState());
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.THERMOMETER));
				p.teleportTo(l, at.getX() + 0.5, 200, at.getZ() - 0.4, Set.of(), 0, 2, true);
			});
			context.waitTicks(140);
			context.takeScreenshot("thermometer_near");
			w.getServer().runOnServer(server -> { ServerPlayer p = server.overworld().players().getFirst(); p.teleportTo(server.overworld(), p.getX() - 4, 200, p.getZ() - 3, Set.of(), 5, 2, true); });
			context.waitTicks(40);
			context.takeScreenshot("thermometer_fire");
		}
	}
}
