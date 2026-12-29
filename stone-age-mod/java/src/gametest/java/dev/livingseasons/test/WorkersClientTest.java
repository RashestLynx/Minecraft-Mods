package dev.livingseasons.test;

import dev.livingfurniture.block.ModBlocks;
import dev.livingseasons.worker.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

/** Pictures of the three hired villagers and of a farm at work. */
public class WorkersClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(60);
			BlockPos[] at = new BlockPos[1];
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer player = l.players().getFirst();
				player.setGameMode(GameType.CREATIVE);
				BlockPos o = at[0] = new BlockPos(player.getBlockX(), 200, player.getBlockZ());
				l.setDayTime(6000);
				l.setWeatherParameters(12000, 0, false, false);
				for (int x = -9; x <= 9; x++) for (int z = -4; z <= 14; z++) l.setBlockAndUpdate(o.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (Job j : Job.values()) {
					Worker k = Workers.WORKER.create(l, EntitySpawnReason.COMMAND);
					k.hire(j, o, 0);
					k.setNoAi(true);
					k.snapTo(o.getX() + 2.5 - j.ordinal() * 2, 200, o.getZ() + 2.5, 180, 0);
					k.setYHeadRot(180);
					k.setYBodyRot(180);
					l.addFreshEntity(k);
					if (Workers.EGGS.containsKey(j)) player.getInventory().setItem(j.ordinal(), new ItemStack(Workers.EGGS.get(j)));
				}
				l.setBlockAndUpdate(o.offset(-4, 0, 3), ModBlocks.STOVE.defaultBlockState());
				l.setBlockAndUpdate(o.offset(-5, 0, 3), Blocks.CHEST.defaultBlockState());
				player.teleportTo(l, o.getX() + 0.5, 200, o.getZ() - 1.5, java.util.Set.of(), 0, 8, true);
			});
			context.waitTicks(40);
			context.takeScreenshot("workers");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				l.getEntitiesOfClass(Worker.class, new net.minecraft.world.phys.AABB(at[0]).inflate(20)).forEach(k -> k.discard());
				for (int i = 0; i < 12; i++) {
					var stand = EntityType.HUSK.create(l, EntitySpawnReason.COMMAND);
					stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(dev.livingseasons.metal.Metals.SPEARS.get(i)));
					stand.setNoAi(true);
					stand.snapTo(at[0].getX() + 5.5 - i % 6 * 2, 200, at[0].getZ() + 3.5 + i / 6 * 3, 150, 0);
					stand.setYHeadRot(150);
					stand.setYBodyRot(150);
					l.addFreshEntity(stand);
					if (i < 9) l.players().getFirst().getInventory().setItem(i, new ItemStack(dev.livingseasons.metal.Metals.SPEARS.get(i + 3)));
				}
			});
			context.waitTicks(20);
			context.takeScreenshot("spears");
			// A real click on a real worker, and pay put in by hand.
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				l.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Husk.class, new net.minecraft.world.phys.AABB(at[0]).inflate(20)).forEach(k -> k.discard());
				ServerPlayer player = l.players().getFirst();
				player.setGameMode(GameType.SURVIVAL);
				player.getInventory().clearContent();
				player.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 64));
				player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.EMERALD, 64));
				player.getInventory().setItem(2, new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 30));
				player.getInventory().setSelectedSlot(0);
				Worker k = Workers.WORKER.create(l, EntitySpawnReason.COMMAND);
				k.hire(Job.FARMER, at[0], 0);
				k.snapTo(at[0].getX() + 0.5, 200, at[0].getZ() + 0.5, 180, 0);
				l.addFreshEntity(k);
				player.teleportTo(l, at[0].getX() + 0.5, 200, at[0].getZ() - 1.5, java.util.Set.of(), 0, 8, true);
			});
			context.waitTicks(10);
			context.getInput().pressKey(o -> o.keyUse);
			context.waitForScreen(net.minecraft.client.gui.screens.inventory.ContainerScreen.class);
			context.runOnClient(mc -> {
				var menu = mc.player.containerMenu;
				for (int hot = 0; hot < 3; hot++) mc.gameMode.handleInventoryMouseClick(menu.containerId, 54 + hot, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
			});
			context.waitTicks(20);
			context.takeScreenshot("worker_pockets");
			context.runOnClient(mc -> mc.player.closeContainer());
			context.waitTicks(10);
			w.getServer().runOnServer(server -> {
				Worker k = server.overworld().getEntitiesOfClass(Worker.class, new net.minecraft.world.phys.AABB(at[0]).inflate(8), x -> !x.isNoAi()).getFirst();
				long days = Math.round(k.covers() / (double) Worker.DAY);
				if (days != 64 * 5 + 64 * 2 + 30 || k.paid() <= 0 || !server.overworld().players().getFirst().getInventory().isEmpty()) throw new AssertionError("paid for " + days + " days, " + k.pocket());
				System.out.println("[claim ok]   a real click opens its pockets, and three stacks pay for " + days + " days");
				server.overworld().players().getFirst().setGameMode(GameType.CREATIVE);
			});
			context.takeScreenshot("worker_paid");
			w.getServer().runOnServer(server -> server.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Husk.class, new net.minecraft.world.phys.AABB(at[0]).inflate(20)).forEach(k -> k.discard()));
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				BlockPos o = at[0];
				l.getEntitiesOfClass(Worker.class, new net.minecraft.world.phys.AABB(o).inflate(20)).forEach(k -> k.discard());
				for (int x = -5; x <= 5; x++) for (int z = 5; z <= 9; z++) {
					l.setBlockAndUpdate(o.offset(x, -1, z), z == 7 ? Blocks.WATER.defaultBlockState() : Blocks.FARMLAND.defaultBlockState());
					if (z != 7) l.setBlockAndUpdate(o.offset(x, 0, z), ((CropBlock) Blocks.WHEAT).getStateForAge(7));
				}
				Worker k = Workers.WORKER.create(l, EntitySpawnReason.COMMAND);
				k.hire(Job.FARMER, o.offset(0, 0, 4), Worker.DAY);
				k.snapTo(o.getX() + 0.5, 200, o.getZ() + 4.5, 180, 0);
				l.addFreshEntity(k);
				l.players().getFirst().teleportTo(l, o.getX() + 0.5, 203, o.getZ() - 1.5, java.util.Set.of(), 0, 28, true);
			});
			context.waitTicks(300);
			context.takeScreenshot("worker_farm");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				var v = EntityType.VILLAGER.create(l, EntitySpawnReason.COMMAND);
				v.setVillagerData(v.getVillagerData().withProfession(l.registryAccess(), Job.FARMER.sells));
				Workers.offer(v);
				v.snapTo(l.players().getFirst().position());
				l.addFreshEntity(v);
				v.setTradingPlayer(l.players().getFirst());
				v.openTradingScreen(l.players().getFirst(), v.getDisplayName(), 1);
			});
			context.waitTicks(20);
			context.takeScreenshot("worker_trade");
		}
	}
}
