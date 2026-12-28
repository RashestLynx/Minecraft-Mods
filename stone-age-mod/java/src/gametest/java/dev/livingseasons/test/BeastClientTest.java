package dev.livingseasons.test;

import dev.livingseasons.beast.*;
import dev.livingseasons.item.Backpack;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Set;

/** Pictures of the animals that hunt, by day and by night, next to a wolf of the game's own, and of the open backpack. */
public class BeastClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(60);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer player = l.players().getFirst();
				player.setGameMode(GameType.CREATIVE);
				BlockPos o = new BlockPos(player.getBlockX(), 200, player.getBlockZ());
				l.setDayTime(6000);
				l.setWeatherParameters(12000, 0, false, false);
				for (int x = -12; x <= 12; x++) for (int z = -6; z <= 14; z++) l.setBlockAndUpdate(o.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				List<EntityType<? extends Mob>> all = List.of(Beasts.DIRE_WOLF, Beasts.SABERTOOTH, Beasts.HYENA, Beasts.CAVE_BEAR, Beasts.NIGHT_STALKER, EntityType.POLAR_BEAR);
				for (int i = 0; i < all.size(); i++) {
					Mob m = all.get(i).create(l, EntitySpawnReason.COMMAND);
					m.setNoAi(true);
					m.snapTo(o.getX() + 7 - i * 2.8, 200, o.getZ() + 2.5, 215, 0);
					m.setYHeadRot(200);
					m.setYBodyRot(215);
					l.addFreshEntity(m);
				}
				for (int i = 0; i < 2; i++) {
					Mammoth m = Beasts.MAMMOTH.create(l, EntitySpawnReason.COMMAND);
					m.setNoAi(true);
					if (i == 1) m.young();
					m.snapTo(o.getX() + 0.4 - i * 4.8, 200, o.getZ() + 6.5, 235, 0);
					m.setYHeadRot(215);
					m.setYBodyRot(235);
					l.addFreshEntity(m);
				}
				player.teleportTo(l, o.getX() + 0.5, 200, o.getZ() - 3, Set.of(), 0, 8, true);
				var pockets = player.getInventory();
				ItemStack pack = new ItemStack(Backpack.BACKPACK);
				Backpack.Contents in = new Backpack.Contents(pack);
				in.addItem(new ItemStack(Beasts.GAME_MEAT, 12));
				in.addItem(new ItemStack(Items.FLINT, 30));
				Backpack.wear(player, pack);
				pockets.setItem(1, new ItemStack(Beasts.FANG, 5));
				pockets.setItem(2, new ItemStack(Beasts.FANG_DAGGER));
				pockets.setItem(3, new ItemStack(Beasts.GAME_MEAT, 3));
				pockets.setItem(4, new ItemStack(Beasts.COOKED_GAME_MEAT, 3));
				pockets.setItem(5, new ItemStack(Beasts.TUSK, 2));
				pockets.setItem(6, new ItemStack(Beasts.TUSK_CLUB));
			});
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(160);
			context.takeScreenshot("beasts-day");
			w.getServer().runOnServer(server -> {
				server.overworld().setDayTime(18000);
				server.overworld().setWeatherParameters(12000, 0, false, false);
			});
			context.waitTicks(40);
			context.takeScreenshot("beasts-night");
			w.getServer().runOnServer(server -> {
				server.overworld().setDayTime(6000);
				server.overworld().players().getFirst().setGameMode(GameType.SURVIVAL);
			});
			context.runOnClient(mc -> mc.options.hideGui = false);
			context.waitTicks(20);
			context.getInput().pressKey(o -> o.keyInventory);
			context.waitTicks(10);
			context.takeScreenshot("backpack-worn");
			// A real click lands where the slots are drawn: the flint goes from the backpack into the first pocket, and back.
			for (int[] move : new int[][]{{Backpack.FIRST + 1, 26, 92, net.minecraft.world.inventory.InventoryMenu.INV_SLOT_START, 8, 158}, {net.minecraft.world.inventory.InventoryMenu.INV_SLOT_START, 8, 158, Backpack.FIRST + 1, 26, 92}}) {
				for (int i = 0; i < 2; i++) {
					int x = move[i * 3 + 1] + 8, y = move[i * 3 + 2] + 8;
					double[] at = context.computeOnClient(mc -> {
						double scale = mc.getWindow().getGuiScale();
						return new double[]{((mc.screen.width - 176) / 2 + x) * scale, ((mc.screen.height - 166) / 2 - Backpack.TALLER / 2 + y) * scale};
					});
					context.getInput().setCursorPos(at[0], at[1]);
					context.waitTick();
					context.getInput().pressMouse(0);
					context.waitTicks(12);
				}
				context.runOnClient(mc -> {
					var slots = mc.player.inventoryMenu.slots;
					if (slots.get(move[0]).hasItem() || !slots.get(move[3]).getItem().is(Items.FLINT)) throw new AssertionError("the click went elsewhere: " + slots.get(move[0]).getItem() + ", " + slots.get(move[3]).getItem());
				});
			}
			context.runOnClient(mc -> {
				if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen)) throw new AssertionError("no inventory: " + mc.screen);
				var slots = mc.player.inventoryMenu.slots;
				if (!slots.get(Backpack.FIRST).getItem().is(Beasts.GAME_MEAT) || slots.get(Backpack.FIRST + 1).getItem().getCount() != 30) throw new AssertionError("the backpack looks empty");
				mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, Backpack.BACK, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
			});
			context.waitTicks(10);
			context.takeScreenshot("backpack-off");
			context.runOnClient(mc -> {
				if (mc.player.inventoryMenu.slots.get(Backpack.FIRST).isActive()) throw new AssertionError("it is still worn");
			});
			// With the recipe book open and potion effects, everything still fits.
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED, 6000)));
			context.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, 9, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player));
			context.waitTicks(10);
			context.takeScreenshot("backpack-effects");
			context.runOnClient(mc -> {
				for (var c : mc.screen.children()) if (c instanceof net.minecraft.client.gui.components.ImageButton b) b.onPress(new net.minecraft.client.input.MouseButtonInfo(0, 0));
			});
			context.waitTicks(10);
			context.takeScreenshot("backpack-book");
			context.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.inventoryMenu.containerId, Backpack.BACK, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player));
			context.waitTicks(5);
			context.setScreen(() -> null);
			context.getInput().pressKey(dev.livingseasons.client.GunHud.BACKPACK);
			context.waitTicks(10);
			context.runOnClient(mc -> {
				if (mc.player.inventoryMenu.slots.get(Backpack.FIRST).getItem().getCount() != 12) throw new AssertionError("not all there again");
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
			});
			context.waitTicks(10);
			context.takeScreenshot("backpack-back");
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().setGameMode(GameType.CREATIVE));
			context.waitTicks(5);
			context.getInput().pressKey(o -> o.keyInventory);
			context.waitTicks(10);
			context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		}
	}
}
