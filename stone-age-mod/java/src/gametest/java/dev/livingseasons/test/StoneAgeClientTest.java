package dev.livingseasons.test;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.age.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;

/** Pictures of the Stone Age, and real mouse clicks on a tree. */
public class StoneAgeClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			w.getServer().runOnServer(server -> {
				if (!Ages.on()) throw new AssertionError("a new world is not in the Stone Age");
				EveryAge.none(server.overworld().players().getFirst());
				server.overworld().players().getFirst().setGameMode(GameType.SURVIVAL);
			});
			context.waitTicks(80);
			context.takeScreenshot("stone_begin");
			BlockPos[] at = new BlockPos[1];
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				BlockPos o = at[0] = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				l.setDayTime(5000);
				l.setWeatherParameters(12000, 0, false, false);
				for (int x = -8; x <= 8; x++) for (int z = -3; z <= 12; z++) l.setBlockAndUpdate(o.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				for (int y = 0; y < 4; y++) l.setBlockAndUpdate(o.offset(0, y, 2), Blocks.OAK_LOG.defaultBlockState());
				p.teleportTo(l, o.getX() + 0.5, 200, o.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
			});
			context.waitTicks(100);
			context.getInput().holdKeyFor(o -> o.keyAttack, 20);
			context.takeScreenshot("stone_no_axe");
			context.getInput().holdKeyFor(o -> o.keyAttack, 100);
			w.getServer().runOnServer(server -> {
				if (!server.overworld().getBlockState(at[0].offset(0, 1, 2)).is(Blocks.OAK_LOG)) throw new AssertionError("bare hands broke a log");
				server.overworld().players().getFirst().getInventory().setItem(0, new ItemStack(StoneAge.FLINT_AXE));
			});
			context.waitTicks(10);
			context.getInput().holdKeyFor(o -> o.keyAttack, 40);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				if (l.getBlockState(at[0].offset(0, 1, 2)).is(Blocks.OAK_LOG)) throw new AssertionError("a flint axe did not break a log in two seconds");
				System.out.println("[claim ok]   real clicks: bare hands leave the log, a flint axe cuts it");
				BlockPos o = at[0];
				for (int y = 0; y < 4; y++) l.setBlockAndUpdate(o.offset(0, y, 2), Blocks.AIR.defaultBlockState());
				for (int i = 0; i < 4; i++) l.setBlockAndUpdate(o.offset(3 - i * 2, 0, 3), StoneAge.DRYING_RACK.defaultBlockState().setValue(DryingRackBlock.AXIS, i == 3 ? Direction.Axis.Z : Direction.Axis.X).setValue(DryingRackBlock.HUNG, Math.min(3, i * 2)).setValue(DryingRackBlock.DONE, i == 2));
				l.setBlockAndUpdate(o.offset(-1, 0, 5), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
				l.setBlockAndUpdate(o.offset(1, 0, 5), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
				ServerPlayer p = l.players().getFirst();
				p.getInventory().clearContent();
				ItemStack[] in = {new ItemStack(StoneAge.FLINT_AXE), new ItemStack(StoneAge.FLINT_KNIFE), new ItemStack(StoneAge.FIRE_DRILL), new ItemStack(StoneAge.PLANT_FIBER, 12), new ItemStack(StoneAge.FLINT_SHARD, 6), new ItemStack(StoneAge.HIDE, 9), new ItemStack(StoneAge.DRIED_MEAT, 5), new ItemStack(StoneAge.FILLED_CRUCIBLE), new ItemStack(StoneAge.BRONZE_CRUCIBLE)};
				for (int i = 0; i < 9; i++) p.getInventory().setItem(i, in[i]);
				for (String s : new String[]{"axe", "fire", "hides", "meat", "bronze"}) Ages.reach(p, s);
				p.teleportTo(l, o.getX() + 0.5, 200, o.getZ() - 0.5, java.util.Set.of(), 0, 14, true);
			});
			context.waitTicks(260);
			context.takeScreenshot("stone_camp");
			context.setScreen(() -> new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(net.minecraft.client.Minecraft.getInstance().getConnection().getAdvancements(), null));
			context.waitTicks(10);
			context.takeScreenshot("stone_ages");
			context.setScreen(() -> null);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				BlockPos o = at[0];
				for (int x = -8; x <= 8; x++) for (int z = 2; z <= 6; z++) l.setBlockAndUpdate(o.offset(x, 0, z), Blocks.AIR.defaultBlockState());
				var pot = dev.livingseasons.block.ModBlocks.STORAGE_POT.defaultBlockState();
				l.setBlockAndUpdate(o.offset(0, 0, 2), BronzeAge.QUERN.defaultBlockState());
				l.setBlockAndUpdate(o.offset(2, 0, 3), pot);
				l.setBlockAndUpdate(o.offset(-2, 0, 3), pot.setValue(dev.livingseasons.block.ColdBoxBlock.OPEN, true));
				for (int x = -5; x <= 5; x++) for (int z = 5; z <= 8; z++) {
					l.setBlock(o.offset(x, -1, z), Blocks.FARMLAND.defaultBlockState(), 2);
					l.setBlock(o.offset(x, 0, z), Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7), 2);
				}
				ServerPlayer p = l.players().getFirst();
				p.getInventory().clearContent();
				ItemStack[] in = {new ItemStack(net.minecraft.world.item.Items.WHEAT, 20), new ItemStack(BronzeAge.PICKAXE), new ItemStack(BronzeAge.AXE), new ItemStack(BronzeAge.SHOVEL), new ItemStack(BronzeAge.HOE), new ItemStack(BronzeAge.SWORD), new ItemStack(BronzeAge.SICKLE), new ItemStack(BronzeAge.RAW_POT)};
				for (int i = 0; i < in.length; i++) p.getInventory().setItem(i, in[i]);
				p.teleportTo(l, o.getX() + 0.5, 200, o.getZ() - 0.4, java.util.Set.of(), 0, 27, true);
			});
			context.waitTicks(60);
			context.getInput().holdKeyFor(o -> o.keyUse, 20);
			w.getServer().runOnServer(server -> {
				if (server.overworld().players().getFirst().getInventory().countItem(BronzeAge.FLOUR) < 1) throw new AssertionError("a real click on the quern made no flour");
				System.out.println("[claim ok]   real clicks: the quern grinds wheat");
			});
			context.waitTicks(20);
			context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(6));
			context.waitTicks(20);
			context.takeScreenshot("bronze_farm");
			context.setScreen(() -> new dev.livingseasons.client.SeasonScreen(null));
			context.waitTicks(5);
			context.takeScreenshot("play_stone");
			context.getInput().setCursorPos(220, 95);
			context.waitTicks(2);
			context.getInput().pressMouse(0);
			context.getInput().setCursorPos(5, 5);
			context.waitTicks(120);
			context.takeScreenshot("play_normal");
			w.getServer().runOnServer(server -> {
				if (!dev.livingseasons.SeasonConfig.INSTANCE.normal) throw new AssertionError("the button did not switch to Normal");
				String file = dev.livingseasons.SeasonConfig.fromFile();
				dev.livingseasons.world.SeasonEngine.configure(c -> c.dunes = true);
				Ages.start(server.overworld(), false);
				var c = dev.livingseasons.SeasonConfig.INSTANCE;
				if (!c.normal || !c.dunes || c.tornadoes || c.foodSpoils) throw new AssertionError("a world opened again forgot what was chosen");
				if (!file.equals(dev.livingseasons.SeasonConfig.fromFile())) throw new AssertionError("the choices of one world changed those of the others");
				System.out.println("[claim ok]   single player: choices are kept with the world and nowhere else");
				Ages.playNormal(false);
			});
			context.setScreen(() -> null);
		}
	}
}
