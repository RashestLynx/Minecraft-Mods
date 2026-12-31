package dev.livingseasons.test;

import dev.livingseasons.arms.Arms;
import dev.livingseasons.castle.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/** Pictures of a castle: gate and bridge open and closed, a knight, the catapult and the press. */
public class CastleClientTest implements FabricClientGameTest {
	private static BlockState facing(Block b, Direction d) {
		return b.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, d);
	}

	private static void look(TestSingleplayerContext w, BlockPos o, double x, double y, double z, float yaw, float pitch) {
		w.getServer().runOnServer(s -> s.overworld().players().getFirst().teleportTo(s.overworld(), o.getX() + x, o.getY() + y, o.getZ() + z, Set.of(), yaw, pitch, true));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("castle")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			BlockPos o = w.getServer().computeOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(5000);
				l.setWeatherParameters(12000, 0, false, false);
				BlockPos at = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) for (int y = -3; y < 0; y++) l.setBlock(at.offset(x, y, z), (z >= 1 && z <= 5 && y > -3 ? Blocks.WATER : y == -1 ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState(), 2);
				// The wall, its towers and the way through
				for (int x = -9; x <= 9; x++) for (int y = 0; y < 8; y++) if (Math.abs(x) > 1 || y > 4) {
					l.setBlock(at.offset(x, y, -1), Blocks.STONE_BRICKS.defaultBlockState(), 2);
					if (Math.abs(x) > 5) for (int z = -4; z <= 0; z++) l.setBlock(at.offset(x, y + 2, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
				}
				for (int x = -9; x <= 9; x += 2) l.setBlock(at.offset(x, Math.abs(x) > 5 ? 10 : 8, Math.abs(x) > 5 ? 0 : -1), Blocks.STONE_BRICKS.defaultBlockState(), 2);
				for (int x = -1; x <= 1; x++) {
					l.setBlockAndUpdate(at.offset(x, -1, 0), facing(Castle.DRAWBRIDGE, Direction.SOUTH));
					for (int y = 0; y < 5; y++) l.setBlockAndUpdate(at.offset(x, y, -1), facing(Castle.GATE, Direction.SOUTH).setValue(CastleGate.TOP, y == 4));
				}
				Drawbridge.turn(l, at.offset(0, -1, 0));
				l.setBlockAndUpdate(at.offset(6, 0, 9), facing(Castle.CATAPULT, Direction.NORTH));
				l.setBlockAndUpdate(at.offset(9, 0, 9), facing(Castle.CATAPULT, Direction.WEST).setValue(Catapult.READY, false));
				l.setBlockAndUpdate(at.offset(-6, 0, 9), facing(Castle.PRESS, Direction.NORTH));
				l.setBlockAndUpdate(at.offset(-8, 0, 9), facing(Castle.PRESS, Direction.WEST));
				var arms = new net.minecraft.world.item.Item[]{Arms.LONGSWORD, Arms.FLANGED_MACE, Arms.HALBERD};
				for (int i = 0; i < 3; i++) {
					ArmorStand k = new ArmorStand(EntityType.ARMOR_STAND, l);
					k.snapTo(at.getX() - 2.5 + 2 * i, 200, at.getZ() + 9.5, 0, 0);
					k.setShowArms(true);
					EquipmentSlot[] on = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
					for (int j = 0; j < 4; j++) k.setItemSlot(on[j], new ItemStack(Castle.ARMOR.get(j)));
					k.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(arms[i]));
					l.addFreshEntity(k);
				}
				return at;
			});
			context.runOnClient(mc -> mc.options.hideGui = true);
			look(w, o, 0.5, 3, 17, 180, 5);
			context.waitTicks(80);
			context.takeScreenshot("castle_down");
			w.getServer().runOnServer(s -> {
				ServerLevel l = s.overworld();
				ServerPlayer p = l.players().getFirst();
				BlockPos gate = o.offset(0, 0, -1);
				l.getBlockState(gate).useWithoutItem(l, p, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(gate), Direction.SOUTH, gate, false));
			});
			context.waitTicks(10);
			context.takeScreenshot("castle_open");
			w.getServer().runOnServer(s -> Drawbridge.turn(s.overworld(), o.offset(0, -1, 0)));
			context.waitTicks(10);
			context.takeScreenshot("castle_up");
			look(w, o, 0.5, 0.6, 13, 180, 5);
			context.waitTicks(10);
			context.takeScreenshot("castle_knights");
			look(w, o, 8, 1.4, 13.5, 170, 18);
			context.waitTicks(10);
			context.takeScreenshot("castle_catapult");
			look(w, o, -6.2, 0.8, 12.6, 170, 22);
			context.waitTicks(10);
			context.takeScreenshot("castle_press");
			// In the hand, and in the pockets
			w.getServer().runOnServer(s -> {
				ServerPlayer p = s.overworld().players().getFirst();
				int i = 0;
				for (var it : new net.minecraft.world.level.ItemLike[]{Arms.LONGSWORD, Arms.FLANGED_MACE, Arms.HALBERD, Castle.GATE, Castle.DRAWBRIDGE, Castle.CATAPULT, Castle.PRESS, Castle.ARMOR.get(0), Castle.ARMOR.get(1)}) p.getInventory().setItem(i++, new ItemStack(it));
				p.getInventory().setSelectedSlot(0);
			});
			look(w, o, 12, 0, 14, 140, 0);
			context.runOnClient(mc -> {
				mc.options.hideGui = false;
				mc.player.getInventory().setSelectedSlot(0);
			});
			context.waitTicks(40);
			context.takeScreenshot("castle_hand");
			context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(2));
			context.waitTicks(30);
			context.takeScreenshot("castle_halberd");
		}
	}
}
