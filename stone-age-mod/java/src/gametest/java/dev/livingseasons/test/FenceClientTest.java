package dev.livingseasons.test;

import dev.livingseasons.block.ChainLinkFence;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/** What a pen of chain link looks like. */
public class FenceClientTest implements FabricClientGameTest {
	private static void put(ServerLevel l, BlockPos p, BlockState s) {
		l.setBlock(p, Block.updateFromNeighbourShapes(s, l, p), 3);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			context.getInput().resizeWindow(1280, 720);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				for (int x = -9; x <= 9; x++) for (int z = -9; z <= 14; z++) l.setBlock(new BlockPos(x, 150, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				BlockState f = ChainLinkFence.BLOCK.defaultBlockState();
				for (int i = -4; i <= 4; i++) for (BlockPos q : new BlockPos[]{new BlockPos(i, 151, -4), new BlockPos(i, 151, 4), new BlockPos(-4, 151, i), new BlockPos(4, 151, i)}) put(l, q, f);
				for (int x = -4; x <= 0; x++) put(l, new BlockPos(x, 152, -4), f);
				put(l, new BlockPos(1, 151, 4), Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH));
				for (int x = 5; x <= 7; x++) put(l, new BlockPos(x, 151, 4), Blocks.OAK_FENCE.defaultBlockState());
				put(l, new BlockPos(-7, 151, 6), f);
				for (int k = 0; k < 2; k++) put(l, new BlockPos(k - 3, 151, 4), ChainLinkFence.GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH).setValue(FenceGateBlock.OPEN, k == 1));
				for (int x = -4; x <= 0; x++) put(l, new BlockPos(x, 153, -4), ChainLinkFence.WIRE.defaultBlockState());
				for (int x = -5; x <= -1; x++) put(l, new BlockPos(x, 151, 6), ChainLinkFence.WIRE.defaultBlockState());
				for (int k = 0; k < 3; k++) EntityType.COW.spawn(l, new BlockPos(k * 2 - 2, 151, 0), EntitySpawnReason.COMMAND);
				l.setDayTime(5000);
				p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
				p.getInventory().setItem(0, new ItemStack(ChainLinkFence.BLOCK, 12));
				p.getInventory().setItem(1, new ItemStack(ChainLinkFence.GATE));
				p.getInventory().setItem(2, new ItemStack(ChainLinkFence.WIRE, 4));
				p.getInventory().setSelectedSlot(0);
				p.teleportTo(l, -1.5, 151, 9, Set.of(), 195, 8, true);
			});
			context.runOnClient(mc -> mc.gui.getChat().clearMessages(true));
			context.waitTicks(160);
			context.takeScreenshot("fence_icon");
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(3);
			context.takeScreenshot("fence_pen");
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().teleportTo(server.overworld(), -1.5, 151, 6.3, Set.of(), 180, 5, true));
			context.waitTicks(20);
			context.takeScreenshot("fence_near");
		}
	}
}
