package dev.livingseasons.test;

import dev.livingseasons.beast.*;
import dev.livingseasons.camp.*;
import dev.livingseasons.care.Wounds;
import dev.livingseasons.world.DeepWinter;
import dev.livingseasons.worker.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Pictures of the camp, of somebody asleep in it, and of what else came with it. */
public class CampClientTest implements FabricClientGameTest {
	private static void look(TestSingleplayerContext w, double x, double y, double z, float yaw, float pitch) {
		w.getServer().runOnServer(s -> s.overworld().players().getFirst().teleportTo(s.overworld(), x, y, z, Set.of(), yaw, pitch, true));
	}

	private static <T extends LivingEntity> T still(ServerLevel l, net.minecraft.world.entity.EntityType<T> type, BlockPos at, float yaw) {
		T e = type.create(l, EntitySpawnReason.COMMAND);
		if (e instanceof net.minecraft.world.entity.Mob m) m.setNoAi(true);
		e.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
		e.setYHeadRot(yaw);
		e.setYBodyRot(yaw);
		l.addFreshEntity(e);
		return e;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("camp")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			BlockPos o = w.getServer().computeOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				l.setDayTime(6000);
				l.setWeatherParameters(12000, 0, false, false);
				BlockPos at = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) l.setBlock(at.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				int i = 0;
				for (Job j : Camp.POSTS.keySet()) {
					BlockPos mid = at.offset(-11 + 7 * i++, 0, 8);
					Camp.hut(l, mid, Direction.NORTH, Camp.POSTS.get(j));
					Worker who = Camp.person(l, Job.SURVIVOR, mid.north(4));
					who.settle(l, mid.south());
					who.setNoAi(true);
					who.snapTo(mid.getX() + 0.5, 200, mid.getZ() - 3.5, 180, 0);
				}
				Camp.captive(l, at.offset(14, 0, 3));
				Camp.person(l, Job.SURVIVOR, at.offset(12, 0, 2)).setNoAi(true);
				p.teleportTo(l, at.getX() + 0.5, 204, at.getZ() - 8.5, Set.of(), 0, 15, true);
				return at;
			});
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(60);
			context.takeScreenshot("huts");
			// Night: everybody to bed. The roof of the first hut comes off for the picture.
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				for (Worker x : l.getEntitiesOfClass(Worker.class, new net.minecraft.world.phys.AABB(o).inflate(40))) if (x.job().settles()) x.setNoAi(false);
				l.setDayTime(14000);
			});
			context.waitTicks(300);
			int asleep = w.getServer().computeOnServer(server -> (int) server.overworld().getEntitiesOfClass(Worker.class, new net.minecraft.world.phys.AABB(o).inflate(40)).stream().filter(LivingEntity::isSleeping).count());
			if (asleep != 4) throw new AssertionError("asleep in their beds: " + asleep);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				for (BlockPos p : BlockPos.betweenClosed(o.offset(-13, 2, 6), o.offset(-9, 3, 10))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
				l.setBlock(o.offset(-11, 0, 8), Blocks.TORCH.defaultBlockState(), 18);
			});
			look(w, o.getX() - 10.5, 203, o.getZ() + 5.2, 0, 50);
			context.waitTicks(30);
			context.takeScreenshot("asleep");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				l.setDayTime(6000);
				ServerPlayer p = l.players().getFirst();
				for (int x = -8; x <= 8; x++) for (int z = -20; z <= -14; z++) l.setBlock(o.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
				for (int x = 0; x < 8; x++) {
					for (int y = 0; y < 3; y++) l.setBlock(o.offset(x - 4, y, -20), Blocks.STONE.defaultBlockState(), 2);
					l.setBlock(o.offset(x - 4, 1, -19), CavePainting.BLOCK.defaultBlockState().setValue(CavePainting.FACING, Direction.SOUTH).setValue(CavePainting.DESIGN, x), 2);
				}
				ScoutOwl owl = still(l, ScoutOwl.TYPE, o.offset(-3, 0, -17), 0);
				ScoutOwl flies = still(l, ScoutOwl.TYPE, o.offset(-1, 1, -17), 30);
				flies.setNoGravity(true);
				Sabertooth cat = still(l, Beasts.SABERTOOTH, o.offset(2, 0, -17), 40);
				cat.tame(p);
				cat.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			});
			look(w, o.getX() + 0.5, 200.6, o.getZ() - 11.5, 180, 8);
			context.waitTicks(40);
			context.takeScreenshot("extras");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				for (int x = 12; x <= 26; x++) for (int z = -26; z <= -6; z++) for (int y = -3; y < 0; y++) l.setBlock(o.offset(x, y, z), (y == -3 || x == 12 || x == 26 || z == -26 || z == -6 ? Blocks.STONE : Blocks.WATER).defaultBlockState(), 2);
				Canoe c = Canoe.TYPE.create(l, EntitySpawnReason.COMMAND);
				c.snapTo(o.getX() + 19, 199.6, o.getZ() - 12, 60, 0);
				l.addFreshEntity(c);
				DeepWinter.build(l, o.offset(19, 0, -2), Direction.NORTH);
			});
			look(w, o.getX() + 15.5, 201.5, o.getZ() - 18.5, -30, 22);
			context.waitTicks(40);
			context.takeScreenshot("water");
			// What a wounded player sees.
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				p.teleportTo(server.overworld(), o.getX() + 0.5, 200, o.getZ() - 6.5, Set.of(), 0, 0, true);
				for (var e : java.util.List.of(Wounds.BLEEDING, Wounds.BROKEN_LEG, Wounds.INFECTION, Wounds.FEVER)) Wounds.hurt(p, e);
				Wounds.bite(p, 0);
				p.getInventory().setItem(0, new ItemStack(Wounds.LEAF_BANDAGE, 4));
				p.getInventory().setItem(1, new ItemStack(Wounds.SPLINT));
				p.getInventory().setItem(2, new ItemStack(Wounds.HERB_MEDICINE));
				p.getInventory().setItem(3, new ItemStack(Canoe.ITEM));
				p.getInventory().setItem(4, new ItemStack(CavePainting.PAINT));
				p.getInventory().setItem(5, new ItemStack(Camp.HUTS.get(Job.HEALER)));
				p.getInventory().setItem(6, new ItemStack(DeepWinter.SHELTER));
			});
			context.runOnClient(mc -> mc.options.hideGui = false);
			context.waitTicks(20);
			context.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			context.waitTicks(5);
			context.takeScreenshot("wounds");
			context.runOnClient(mc -> mc.setScreen(null));
		}
	}
}
