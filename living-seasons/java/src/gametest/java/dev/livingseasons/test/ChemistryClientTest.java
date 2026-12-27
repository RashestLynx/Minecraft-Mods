package dev.livingseasons.test;

import dev.livingseasons.lab.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Set;

/** Pictures of the laboratory, the wall chart and a nuke in a real world. */
public class ChemistryClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(12));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(100);
			BlockPos o = w.getServer().computeOnServer(server -> new BlockPos(server.overworld().players().getFirst().getBlockX(), 200, server.overworld().players().getFirst().getBlockZ()));
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				l.setDayTime(6000);
				p.setGameMode(GameType.SURVIVAL);
				for (int x = -10; x <= 10; x++) for (int z = -4; z <= 9; z++) l.setBlockAndUpdate(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
				for (int x = -10; x <= 10; x++) for (int y = 0; y < 5; y++) l.setBlockAndUpdate(o.offset(x, y, 7), Blocks.WHITE_CONCRETE.defaultBlockState());
				int i = 0;
				for (Block b : Chemistry.MACHINES.values()) l.setBlockAndUpdate(o.offset(6 - 2 * i++, 0, 4), b.defaultBlockState());
				((MachineEntity) l.getBlockEntity(o.offset(6, 0, 4))).setItem(0, new ItemStack(Items.COAL, 64));
				((MachineEntity) l.getBlockEntity(o.offset(-4, 0, 4))).setItem(0, new ItemStack(Chemistry.named("fuel_rod")));
				((MachineEntity) l.getBlockEntity(o.offset(4, 0, 4))).setItem(0, new ItemStack(Chemistry.named("gas_tank"), 64));
				((MachineEntity) l.getBlockEntity(o.offset(-6, 0, 4))).setItem(0, new ItemStack(Chemistry.named("curium"), 64));
				((MachineEntity) l.getBlockEntity(o.offset(-6, 0, 4))).setItem(1, new ItemStack(Chemistry.named("calcium_ingot"), 64));
				l.setBlockAndUpdate(o.offset(8, 0, 4), Chemistry.NUKE.defaultBlockState());
				l.setBlockAndUpdate(o.offset(-8, 0, 4), Chemistry.HYDROGEN_BOMB.defaultBlockState());
				for (int x = -1; x <= 1; x++) l.setBlockAndUpdate(o.offset(x * 3, 2, 6), Chemistry.PERIODIC_TABLE.defaultBlockState());
				for (int x = -7; x <= 7; x += 2) l.setBlockAndUpdate(o.offset(x, 0, 2), Chemistry.GLOW_STICK.defaultBlockState());
				p.teleportTo(l, o.getX() + 0.5, 201, o.getZ() - 3.5, Set.of(), 0, 14, true);
			});
			context.waitTicks(60);
			context.takeScreenshot("lab_day");
			w.getServer().runOnServer(server -> server.overworld().setDayTime(18000));
			context.waitTicks(40);
			context.takeScreenshot("lab_night");
			// The suit, from the front.
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				l.setDayTime(6000);
				Chemistry.HAZMAT.forEach((slot, i) -> p.setItemSlot(slot, new ItemStack(i)));
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Chemistry.GEIGER_COUNTER));
				p.getInventory().add(new ItemStack(Items.IRON_INGOT));
				for (String n : new String[]{"hydrogen_tank", "carbon", "oxygen_tank", "uranium_ingot", "neon_tank", "plutonium", "oganesson", "gallium_ingot"}) p.getInventory().add(new ItemStack(Chemistry.named(n)));
				p.teleportTo(l, o.getX() + 0.5, 200, o.getZ() + 1.5, Set.of(), 200, 0, true);
			});
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(40);
			context.takeScreenshot("hazmat_front");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(5);
			context.takeScreenshot("hazmat_back");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			// Use the chart, by the button.
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.teleportTo(server.overworld(), o.getX() + 0.5, 201, o.getZ() + 5, Set.of(), 0, 0, true);
				server.overworld().setBlockAndUpdate(o.offset(0, 0, 4), Blocks.AIR.defaultBlockState());
				server.overworld().setBlockAndUpdate(o.offset(0, 0, 5), Blocks.STONE.defaultBlockState());
			});
			context.waitTicks(20);
			context.getInput().pressKey(k -> k.keyUse);
			context.waitTicks(10);
			context.getInput().setCursorPos(640, 330);
			context.waitTicks(5);
			context.takeScreenshot("periodic_table");
			String screen = context.computeOnClient(mc -> String.valueOf(mc.screen));
			int found = context.computeOnClient(mc -> Elements.found(mc.player).size());
			System.out.println("[chemistry] " + screen + " found " + found);
			if (!screen.contains("PeriodicTable") || found < 9) throw new AssertionError("chart: " + screen + " " + found);
			context.setScreen(() -> null);
			// A nuke on real land, seen from 90 blocks away.
			BlockPos spot = w.getServer().computeOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				for (int x = -10; x <= 10; x++) for (int z = -4; z <= 9; z++) for (int y = 5; y >= -1; y--) l.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 256 | 32);
				BlockPos t = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, o);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				p.teleportTo(l, t.getX() + 0.5, t.getY() + 34, t.getZ() - 92, Set.of(), 0, 4, true);
				return t;
			});
			context.waitTicks(160);
			context.takeScreenshot("land_before");
			w.getServer().runOnServer(server -> Nukes.detonate(server.overworld(), spot, Nukes.NUKE));
			int at = 0;
			for (int t : new int[]{3, 12, 30, 70, 130, 220}) {
				context.waitTicks(t - at);
				at = t;
				context.takeScreenshot("nuke_" + t);
			}
			context.waitTicks(200);
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().teleportTo(server.overworld(), spot.getX() + 0.5, spot.getY() + 42, spot.getZ() - 46, Set.of(), 0, 45, true));
			context.waitTicks(60);
			context.takeScreenshot("crater");
		}
	}
}
