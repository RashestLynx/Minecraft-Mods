package dev.livingseasons.test;

import dev.livingseasons.client.Hearths;
import dev.livingseasons.client.SeasonScreen;
import dev.livingseasons.item.Phone;
import dev.livingseasons.world.SeasonEngine;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Holds a Phone in every season, sits in a smoky room, and flies over lava. */
public class AirClientTest implements FabricClientGameTest {
	private static void at(TestSingleplayerContext w, double x, double y, double z, float yaw, float pitch) {
		w.getServer().runOnServer(server -> server.overworld().players().getFirst().teleportTo(server.overworld(), x, y, z, Set.of(), yaw, pitch, true));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(60);
			BlockPos o = w.getServer().computeOnServer(server -> new BlockPos(server.overworld().players().getFirst().getBlockX(), 150, server.overworld().players().getFirst().getBlockZ()));
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				l.setDayTime(6000);
				SeasonEngine.setSpeed(0);
				SeasonEngine.setYear(1.4);
				p.setGameMode(GameType.CREATIVE);
				for (int x = -6; x <= 6; x++) for (int z = -5; z <= 5; z++) for (int y = -1; y <= 4; y++) {
					boolean shell = Math.abs(x) == 6 || Math.abs(z) == 5 || y == -1 || y == 4;
					l.setBlock(o.offset(x, y, z), !shell ? Blocks.AIR.defaultBlockState() : z == 5 && (x == 3 || x == -3) && (y == 1 || y == 2) ? Blocks.GLASS.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState(), 2 | 16);
				}
				l.setBlock(o.offset(0, 0, 2), Blocks.CAMPFIRE.defaultBlockState(), 3);
				for (int x = 30; x <= 38; x++) for (int z = -4; z <= 4; z++) {
					l.setBlock(o.offset(x, -41, z), Blocks.STONE.defaultBlockState(), 2);
					l.setBlock(o.offset(x, -40, z), x == 30 || x == 38 || Math.abs(z) == 4 ? Blocks.STONE.defaultBlockState() : Blocks.LAVA.defaultBlockState(), 2);
					for (int y = -39; y < 60; y++) if (!l.getBlockState(o.offset(x, y, z)).isAir()) l.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
				}
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Phone.PHONE));
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "fillbiome " + (o.getX() - 12) + " " + (o.getY() - 8) + " " + (o.getZ() - 12) + " " + (o.getX() + 12) + " " + (o.getY() + 16) + " " + (o.getZ() + 12) + " minecraft:forest");
			});
			// On the roof, in every season.
			at(w, o.getX() + 0.5, o.getY() + 5, o.getZ() - 3.5, 0, 10);
			double[] years = {0.4, 1.4, 2.4, 3.4};
			for (int i = 0; i < 4; i++) {
				double year = years[i];
				w.getServer().runOnServer(server -> SeasonEngine.setYear(year));
				context.waitTicks(200);
				context.takeScreenshot("phone_" + i);
			}
			w.getServer().runOnServer(server -> {
				// It starts on °F, and using it goes to °C, also when it still carries the mark of an older version.
				ServerPlayer me = server.overworld().players().getFirst();
				ItemStack phone = me.getMainHandItem();
				if (phone.has(Phone.CELSIUS)) throw new AssertionError("a new phone shows °C");
				phone.set(Phone.FAHRENHEIT, Unit.INSTANCE);
				phone.use(me.level(), me, InteractionHand.MAIN_HAND);
				if (!phone.has(Phone.CELSIUS) || phone.has(Phone.FAHRENHEIT)) throw new AssertionError("using the phone does not go to °C");
				phone.use(me.level(), me, InteractionHand.MAIN_HAND);
				if (phone.has(Phone.CELSIUS)) throw new AssertionError("using the phone again does not go back to °F");
				phone.use(me.level(), me, InteractionHand.MAIN_HAND);
				server.overworld().players().getFirst().setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Phone.PHONE));
				server.overworld().setDayTime(18000);
			});
			context.waitTicks(20);
			context.takeScreenshot("phone_night_both_hands");
			w.getServer().runOnServer(server -> server.overworld().setDayTime(6000));
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(10);
			context.takeScreenshot("phone_third_person");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			at(w, o.getX() + 0.5, o.getY() + 5, o.getZ() - 3.5, 0, 50);
			context.waitTicks(10);
			context.takeScreenshot("phone_from_behind");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			context.setScreen(() -> new SeasonScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("settings");
			context.setScreen(() -> null);
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().setGameMode(GameType.SURVIVAL));
			context.waitTicks(3);
			context.runOnClient(mc -> mc.setScreen(new InventoryScreen(mc.player)));
			context.waitTicks(3);
			context.takeScreenshot("phone_inventory");
			// What it is for, when the mouse is on it.
			double[] at = context.computeOnClient(mc -> {
				double s = mc.getWindow().getGuiScale();
				return new double[]{((mc.getWindow().getGuiScaledWidth() - 176) / 2 + 16) * s, ((mc.getWindow().getGuiScaledHeight() - 166) / 2 + 150) * s};
			});
			context.getInput().setCursorPos(at[0], at[1]);
			context.waitTicks(5);
			context.takeScreenshot("phone_hint");
			context.setScreen(() -> null);
			// Smoke.
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY));
			at(w, o.getX() + 0.5, o.getY(), o.getZ() - 3.5, 0, 0);
			context.waitTicks(700);
			context.takeScreenshot("smoke_begins");
			context.waitTicks(1200);
			context.takeScreenshot("smoke_full");
			float thick = context.computeOnClient(mc -> Hearths.smoke);
			w.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(o.offset(0, 4, 2), Blocks.AIR.defaultBlockState()));
			context.waitTicks(600);
			float clear = context.computeOnClient(mc -> Hearths.smoke);
			context.takeScreenshot("smoke_chimney");
			System.out.println("[air] smoke " + thick + " then " + clear);
			if (thick < 0.6 || clear > 0) throw new AssertionError("smoke " + thick + ", with a chimney " + clear);
			// Over lava on an elytra, going round in circles.
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			});
			w.getServer().runOnServer(server -> {
				SeasonEngine.setYear(1.4);
				SeasonEngine.setStorm(server.overworld(), false, false);
			});
			context.waitTicks(20);
			// Off a ledge, so that it starts gliding the way a player would.
			w.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(o.offset(34, -11, -20), Blocks.STONE.defaultBlockState()));
			at(w, o.getX() + 34.5, o.getY() - 10, o.getZ() - 19.5, 0, 0);
			context.waitTicks(20);
			w.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(o.offset(34, -11, -20), Blocks.AIR.defaultBlockState()));
			context.waitTicks(4);
			context.runOnClient(mc -> {
				mc.player.tryToStartFallFlying();
				mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(mc.player, net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
				mc.player.setDeltaMovement(0, 0, 0.9);
			});
			context.waitTicks(2);
			System.out.println("[air] gliding " + context.computeOnClient(mc -> mc.player.isFallFlying()));
			double from = context.computeOnClient(mc -> mc.player.getY()), top = from;
			for (int i = 0; i < 90; i++) {
				// Always toward the middle of the pool.
				context.runOnClient(mc -> {
					double dx = o.getX() + 34.5 - mc.player.getX(), dz = o.getZ() + 0.5 - mc.player.getZ();
					mc.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
				});
				context.waitTicks(2);
				if (i == 14) context.takeScreenshot("hot_air");
				if (i == 24) context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
				if (i == 30) context.takeScreenshot("hot_air_third_person");
				top = Math.max(top, context.computeOnClient(mc -> mc.player.getY()));
			}
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			System.out.println("[air] elytra from " + from + " to " + top);
			if (top < from + 8) throw new AssertionError("the air did not lift: " + from + " to " + top);
		}
	}
}
