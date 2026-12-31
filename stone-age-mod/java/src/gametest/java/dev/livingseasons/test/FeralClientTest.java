package dev.livingseasons.test;

import dev.livingseasons.feral.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Set;

/** Pictures of theirs, its camp and the traps, a camp found in the real land, and a raid that gets to somebody's fire. */
public class FeralClientTest implements FabricClientGameTest {
	private static void look(TestSingleplayerContext w, double x, double y, double z, float yaw, float pitch) {
		w.getServer().runOnServer(s -> s.overworld().players().getFirst().teleportTo(s.overworld(), x, y, z, Set.of(), yaw, pitch, true));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("ferals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			BlockPos o = w.getServer().computeOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				EveryAge.none(p);
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(6000);
				l.setWeatherParameters(12000, 0, false, false);
				BlockPos at = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				for (int x = -44; x <= 44; x++) for (int z = -44; z <= 44; z++) l.setBlock(at.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				Ferals.build(l, at.offset(0, 0, 14));
				l.setBlock(at.offset(6, 5, 28), Blocks.BARRIER.defaultBlockState(), 2);
				p.teleportTo(l, at.getX() + 6.5, 206, at.getZ() + 28.5, Set.of(), 156, 27, true);
				return at;
			});
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(60);
			context.takeScreenshot("camp");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				for (var t : l.getEntitiesOfClass(Feral.class, new AABB(o).inflate(60))) t.discard();
				int i = 0;
				for (Feral.Kind k : Feral.Kind.values()) {
					Feral t = Ferals.FOLK.get(k).create(l, EntitySpawnReason.COMMAND);
					t.setNoAi(true);
					t.finalizeSpawn(l, l.getCurrentDifficultyAt(o), EntitySpawnReason.COMMAND, null);
					t.setNoGravity(true);
					t.snapTo(o.getX() + 6.5 - 2 * (i % 7), 200 + 2.3 * (i / 7), o.getZ() - 12 + i / 7, 180, 0);
					i++;
					t.setYHeadRot(180);
					t.setYBodyRot(180);
					l.addFreshEntity(t);
				}
				for (int x = -2; x <= 2; x++) l.setBlockAndUpdate(o.offset(x + 10, 0, -13), Ferals.PALISADE.defaultBlockState());
				l.setBlockAndUpdate(o.offset(-2, 0, -15), Ferals.STAKES.defaultBlockState());
				l.setBlockAndUpdate(o.offset(-3, 0, -15), Ferals.STAKES.defaultBlockState());
				l.setBlockAndUpdate(o.offset(-2, 0, -17), Ferals.SNARE.defaultBlockState());
				l.setBlockAndUpdate(o.offset(-3, 0, -17), Ferals.SNARE.defaultBlockState().setValue(TrapBlock.Snare.SET, false));
			});
			look(w, o.getX() + 0.5, 202, o.getZ() - 21, 0, 0);
			context.waitTicks(40);
			context.takeScreenshot("people");
			// A raid on somebody with a fire.
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				for (var t : l.getEntitiesOfClass(Feral.class, new AABB(o).inflate(60))) t.discard();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 9999, 4));
				p.teleportTo(l, o.getX() + 0.5, 200, o.getZ() - 4, Set.of(), 0, 0, true);
				l.setDayTime(15000);
				if (Ferals.atHome(l, p)) throw new AssertionError("home without a fire");
				l.setBlockAndUpdate(o.offset(2, 0, -4), Blocks.CAMPFIRE.defaultBlockState());
				if (!Ferals.atHome(l, p)) throw new AssertionError("a fire makes a home");
				Ferals.raid(l, p, Ferals.camps(l).getFirst());
			});
			context.runOnClient(mc -> mc.options.hideGui = false);
			context.waitTicks(Ferals.SCREAMS + 20);
			int came = w.getServer().computeOnServer(s -> s.overworld().getEntitiesOfClass(Feral.class, new AABB(o).inflate(70), Feral::raider).size());
			if (came < 2) throw new AssertionError("raiders came: " + came);
			context.waitTicks(300);
			context.takeScreenshot("raid");
			String near = w.getServer().computeOnServer(s -> {
				ServerPlayer p = s.overworld().players().getFirst();
				List<Feral> all = s.overworld().getEntitiesOfClass(Feral.class, new AABB(o).inflate(70), Feral::raider);
				return all.stream().anyMatch(t -> t.distanceTo(p) < 8) ? "" : all.stream().map(t -> t.kind + " " + (int) t.distanceTo(p) + " " + t.getTarget()).toList().toString();
			});
			if (!near.isEmpty()) throw new AssertionError("nobody got to the fire: " + near);
			w.getServer().runOnServer(s -> s.overworld().setDayTime(1000));
			context.waitTicks(60);
			// In the real land.
			String found = w.getServer().computeOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(6000);
				for (int i = 0; i < 40; i++) {
					var c = Ferals.settle(l, p, 20, 100, 40);
					if (c != null) {
						l.setBlock(c.at().offset(5, 6, 11), Blocks.BARRIER.defaultBlockState(), 2);
						p.teleportTo(l, c.at().getX() + 5.5, c.at().getY() + 7, c.at().getZ() + 11.5, Set.of(), 155, 34, true);
						return "";
					}
					int x = p.getBlockX() + 90;
					l.getChunk(x >> 4, p.getBlockZ() >> 4);
					p.teleportTo(l, x, 200, p.getZ(), Set.of(), 0, 0, true);
					for (int a = -6; a <= 6; a++) for (int b = -6; b <= 6; b++) l.getChunk((x >> 4) + a, (p.getBlockZ() >> 4) + b);
				}
				return "no place for a camp";
			});
			if (!found.isEmpty()) throw new AssertionError(found);
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(100);
			context.takeScreenshot("wild");
		}
	}
}
