package dev.livingseasons.test;

import dev.livingseasons.invent.*;
import dev.livingseasons.invent.Device.Kind;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/** Pictures of the inventions in a workshop, by night with the light on. */
public class InventClientTest implements FabricClientGameTest {
	private static void put(ServerLevel l, ServerPlayer p, BlockPos q, Kind k, Direction to) {
		var b = Invent.DEVICES.get(k);
		var s = b.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, to);
		l.setBlockAndUpdate(q, s);
		b.setPlacedBy(l, q, s, p, new ItemStack(b));
	}

	private static void use(ServerPlayer p, BlockPos q) {
		p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(q), Direction.UP, q, false));
	}

	private static void look(TestSingleplayerContext w, BlockPos o, double x, double y, double z, float yaw, float pitch) {
		w.getServer().runOnServer(s -> s.overworld().players().getFirst().teleportTo(s.overworld(), o.getX() + x, o.getY() + y, o.getZ() + z, Set.of(), yaw, pitch, true));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("invent")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			BlockPos o = w.getServer().computeOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(16000);
				l.setWeatherParameters(12000, 0, false, false);
				BlockPos at = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) for (int y = -3; y < 0; y++) l.setBlock(at.offset(x, y, z), (y == -1 ? Math.abs(x) <= 7 && Math.abs(z) <= 4 ? Blocks.SPRUCE_PLANKS : Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState(), 2);
				for (int x = -7; x <= 7; x++) for (int z = -4; z <= 4; z++) {
					l.setBlock(at.offset(x, 4, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
					for (int y = 0; y < 4; y++) if (Math.abs(x) == 7 || z == -4) l.setBlock(at.offset(x, y, z), Blocks.BRICKS.defaultBlockState(), 2);
				}
				Kind[] row = {Kind.STEAM_ENGINE, Kind.TELEGRAPH, Kind.GENERATOR, Kind.RADIO, Kind.COMPUTER};
				for (int i = 0; i < row.length; i++) {
					BlockPos q = at.offset(-5 + 2 * i, 0, -3);
					// Small things stand on a counter
					if (row[i] != Kind.STEAM_ENGINE && row[i] != Kind.GENERATOR) {
						l.setBlockAndUpdate(q, Blocks.SMOOTH_STONE.defaultBlockState());
						q = q.above();
					}
					put(l, p, q, row[i], Direction.NORTH);
				}
				for (int x = -4; x <= 4; x += 4) put(l, p, at.offset(x, 3, 0), Kind.LIGHT_BULB, Direction.NORTH);
				put(l, p, at.offset(5, 2, -3), Kind.SECURITY_CAMERA, Direction.NORTH);
				put(l, p, at.offset(10, 0, 9), Kind.SUNDIAL, Direction.NORTH);
				for (int x = -14; x <= -9; x++) for (int z = 6; z <= 12; z++) l.setBlockAndUpdate(at.offset(x, -1, z), Blocks.DIRT.defaultBlockState());
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL, 8));
				use(p, at.offset(-1, 0, -3));
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_IRON, 8));
				use(p, at.offset(-5, 0, -3));
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				return at;
			});
			context.runOnClient(mc -> mc.options.hideGui = true);
			look(w, o, 0.5, 0.4, 5.5, 180, 4);
			context.waitTicks(60);
			context.takeScreenshot("invent_room");
			look(w, o, -3.2, 0.2, 0.5, 160, 18);
			context.waitTicks(10);
			context.takeScreenshot("invent_left");
			look(w, o, 3.8, 0.4, 0.5, 180, 8);
			context.waitTicks(10);
			context.takeScreenshot("invent_right");
			w.getServer().runOnServer(s -> {
				ServerLevel l = s.overworld();
				ServerPlayer p = l.players().getFirst();
				l.setDayTime(6000);
				ArmsTest.mob(l, EntityType.HUSK, o.offset(4, 0, 6).getBottomCenter());
				p.getInventory().clearContent();
				int i = 0;
				p.getInventory().setItem(i++, new ItemStack(Invent.PLOW));
				p.getInventory().setItem(i++, new ItemStack(Invent.DRONE));
				for (Kind k : new Kind[]{Kind.SUNDIAL, Kind.STEAM_ENGINE, Kind.TELEGRAPH, Kind.GENERATOR, Kind.RADIO, Kind.SECURITY_CAMERA, Kind.COMPUTER}) p.getInventory().setItem(i++, new ItemStack(Invent.DEVICES.get(k)));
				p.getInventory().setItem(9, new ItemStack(Invent.DEVICES.get(Kind.LIGHT_BULB), 4));
			});
			context.runOnClient(mc -> {
				mc.options.hideGui = false;
				mc.player.getInventory().setSelectedSlot(0);
			});
			look(w, o, -11.5, 0, 5.5, 0, 45);
			context.waitTicks(40);
			w.getServer().runOnServer(s -> use(s.overworld().players().getFirst(), o.offset(-12, -1, 7)));
			context.waitTicks(5);
			context.takeScreenshot("invent_plow");
			context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
			look(w, o, 10.5, 0, 14, 170, -6);
			context.waitTicks(20);
			w.getServer().runOnServer(s -> {
				ServerPlayer p = s.overworld().players().getFirst();
				p.gameMode.useItem(p, s.overworld(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
			});
			context.waitTicks(12);
			context.takeScreenshot("invent_drone");
			w.getServer().runOnServer(s -> use(s.overworld().players().getFirst(), o.offset(3, 1, -3)));
			context.waitTicks(20);
			context.takeScreenshot("invent_computer");
			context.runOnClient(mc -> mc.setScreen(null));
			context.waitTicks(5);
		}
	}
}
