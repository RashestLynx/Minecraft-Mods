package dev.livingseasons.test;

import dev.livingseasons.metal.Metals;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Map;
import java.util.TreeMap;

/** Counts the ores of a real world, mines one, and takes pictures of the new things. */
public class MetalsClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(100);
			String seen = w.getServer().computeOnServer(server -> {
				ServerLevel l = server.overworld();
				Map<String, Integer> n = new TreeMap<>();
				BlockPos at = l.players().getFirst().blockPosition();
				BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
				for (int cx = -4; cx < 4; cx++) for (int cz = -4; cz < 4; cz++) {
					var c = l.getChunk((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
					for (int y = -64; y < 130; y++) for (int i = 0; i < 256; i++) {
						Block b = c.getBlockState(p.set(c.getPos().getMinBlockX() + (i & 15), y, c.getPos().getMinBlockZ() + (i >> 4))).getBlock();
						if (Metals.ORE_BLOCKS.contains(b) || b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE || b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE)
							n.merge(BuiltInRegistries.BLOCK.getKey(b).getPath().replace("deepslate_", ""), 1, Integer::sum);
					}
				}
				return n.toString();
			});
			System.out.println("[metals] in 64 chunks: " + seen);
			for (Block b : Metals.ORE_BLOCKS) if (!seen.contains(BuiltInRegistries.BLOCK.getKey(b).getPath().replace("deepslate_", "") + "=")) throw new AssertionError("no " + b);
			BlockPos[] stage = new BlockPos[1];
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer player = l.players().getFirst();
				player.setGameMode(GameType.SURVIVAL);
				BlockPos o = stage[0] = new BlockPos(player.getBlockX(), 200, player.getBlockZ());
				l.setDayTime(6000);
				for (int x = -9; x <= 9; x++) for (int z = -3; z <= 9; z++) l.setBlockAndUpdate(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
				for (int i = 0; i < 32; i++) l.setBlockAndUpdate(o.offset(i % 2 == 0 ? 7 - i / 2 : 7 - i / 2, i % 2 == 0 ? 1 : 0, 6), Metals.ORE_BLOCKS.get(i).defaultBlockState());
				l.setBlockAndUpdate(o.offset(2, 0, 3), Metals.ARC_FURNACE.defaultBlockState());
				l.setBlockAndUpdate(o.offset(0, 0, 3), Metals.ARC_FURNACE.defaultBlockState());
				var furnace = (dev.livingseasons.metal.ArcFurnaceEntity) l.getBlockEntity(o.offset(0, 0, 3));
				furnace.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
				furnace.setItem(1, new ItemStack(Items.COAL, 64));
				l.setBlockAndUpdate(o.offset(-2, 0, 3), Metals.GUNSMITH_TABLE.defaultBlockState());
				String[] blocks = {"steel", "tungsten", "titanium", "brass", "bronze", "silver", "uranium", "rose_gold"};
				for (int i = 0; i < 8; i++) l.setBlockAndUpdate(o.offset(7 - i * 2, 2, 6), BuiltInRegistries.BLOCK.getValue(dev.livingseasons.LivingSeasons.id(blocks[i] + "_block")).defaultBlockState());
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
				player.teleportTo(l, o.getX() + 0.5, 200, o.getZ() - 1.5, java.util.Set.of(), 0, 12, true);
			});
			context.waitTicks(60);
			context.takeScreenshot("metals_blocks");
			// The real thing: hold the button until the ore breaks.
			w.getServer().runOnServer(server -> {
				ServerPlayer player = server.overworld().players().getFirst();
				server.overworld().setBlockAndUpdate(stage[0].offset(0, 1, 1), Metals.ORE_BLOCKS.getFirst().defaultBlockState());
				player.teleportTo(server.overworld(), stage[0].getX() + 0.5, 200, stage[0].getZ() - 0.5, java.util.Set.of(), 0, 0, true);
			});
			context.waitTicks(20);
			context.getInput().holdKeyFor(o -> o.keyAttack, 40);
			context.waitTicks(40);
			String got = w.getServer().computeOnServer(server -> server.overworld().getBlockState(stage[0].offset(0, 1, 1)) + " " + server.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(stage[0]).inflate(5)).stream().map(e -> e.getItem().toString()).toList()
				+ " " + server.overworld().players().getFirst().getInventory().countItem(Metals.ORES.getFirst().raw()));
			System.out.println("[metals] mined: " + got);
			if (!got.contains("air") || !(got.contains("raw_aluminum") || got.endsWith(" 1"))) throw new AssertionError("not mined: " + got);
			// Night, with and without the flashlight.
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				l.setDayTime(18000);
				ServerPlayer player = l.players().getFirst();
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(dev.livingseasons.item.Flashlight.FLASHLIGHT));
				l.setBlockAndUpdate(stage[0].offset(0, 0, 3), Blocks.AIR.defaultBlockState());
				player.teleportTo(l, stage[0].getX() + 0.5, 200, stage[0].getZ() - 1.5, java.util.Set.of(), 0, 8, true);
			});
			context.waitTicks(60);
			context.takeScreenshot("flashlight_off");
			context.getInput().pressKey(o -> o.keyUse);
			context.waitTicks(30);
			context.takeScreenshot("flashlight_on");
			w.getServer().runOnServer(server -> {
				ServerPlayer player = server.overworld().players().getFirst();
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				server.overworld().setDayTime(6000);
				server.overworld().setBlockAndUpdate(stage[0].offset(0, 1, 0), Metals.GUNSMITH_TABLE.defaultBlockState());
				player.getInventory().add(new ItemStack(Metals.of("steel"), 16));
				player.getInventory().add(new ItemStack(Metals.of("tungsten_steel"), 16));
				player.teleportTo(server.overworld(), stage[0].getX() + 0.5, 200, stage[0].getZ() - 1.5, java.util.Set.of(), 0, -8, true);
			});
			context.waitTicks(20);
			context.getInput().pressKey(o -> o.keyUse);
			context.waitTicks(10);
			w.getServer().runOnServer(server -> {
				var menu = server.overworld().players().getFirst().containerMenu;
				for (int i = 1; i < 4; i++) menu.getSlot(i).set(new ItemStack(Metals.of("steel")));
			});
			context.waitTicks(10);
			context.takeScreenshot("gunsmith_window");
			String made = w.getServer().computeOnServer(server -> server.overworld().players().getFirst().containerMenu.getSlot(0).getItem().toString());
			System.out.println("[metals] at the gunsmith's: " + made);
			if (!made.contains("gun_barrel")) throw new AssertionError("no barrel: " + made);
		}
	}
}
