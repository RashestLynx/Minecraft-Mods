package dev.livingseasons.test;

import dev.livingseasons.beast.Beasts;
import dev.livingseasons.trap.AnimalTraps;
import dev.livingseasons.trap.BaitedTrap;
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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/** Pictures of the traps for animals: set, baited and sprung, and a wolf and a rabbit in them. */
public class TrapClientTest implements FabricClientGameTest {
	private static BlockState down(BaitedTrap t) {
		return t.defaultBlockState().setValue(BaitedTrap.SET, false);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("traps")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(6000);
				l.setWeatherParameters(12000, 0, false, false);
				BlockPos o = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (int x = -20; x <= 20; x++) for (int z = -10; z <= 30; z++) for (int y = -3; y < 0; y++) l.setBlock(o.offset(x, y, z), (y == -1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
				BaitedTrap[] traps = {AnimalTraps.RABBIT_SNARE, AnimalTraps.DEADFALL, AnimalTraps.BEAR_TRAP};
				for (int i = 0; i < 3; i++) {
					int x = 3 - i * 2;
					l.setBlockAndUpdate(o.offset(x, 0, 4), traps[i].defaultBlockState().setValue(BaitedTrap.BAIT, i == 2 ? 2 : 1));
					l.setBlockAndUpdate(o.offset(x, 0, 6), down(traps[i]));
				}
				l.setBlockAndUpdate(o.offset(1, 0, 8), down(AnimalTraps.DEADFALL).setValue(BaitedTrap.Deadfall.FULL, true));
				for (int x = -4; x < -2; x++) for (int z = 4; z < 6; z++) {
					l.setBlockAndUpdate(o.offset(x, -1, z), AnimalTraps.PIT_COVER.defaultBlockState());
					l.setBlockAndUpdate(o.offset(x, -2, z), Blocks.AIR.defaultBlockState());
				}
				for (var e : new EntityType<?>[]{EntityType.RABBIT, Beasts.DIRE_WOLF}) {
					BlockPos at = o.offset(e == EntityType.RABBIT ? 3 : -1, 0, 8);
					l.setBlockAndUpdate(at, (e == EntityType.RABBIT ? AnimalTraps.RABBIT_SNARE : AnimalTraps.BEAR_TRAP).defaultBlockState());
					Mob m = (Mob) e.create(l, EntitySpawnReason.COMMAND);
					m.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 200, 0);
					l.addFreshEntity(m);
				}
				for (int i = 0; i < 4; i++) p.getInventory().setItem(i, new ItemStack(AnimalTraps.ALL.get(i)));
				p.teleportTo(l, o.getX() + 0.5, 201.6, o.getZ() + 0.8, Set.of(), 0, 30, true);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
			});
			context.waitTicks(180);
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(5);
			context.takeScreenshot("traps");
		}
	}
}
