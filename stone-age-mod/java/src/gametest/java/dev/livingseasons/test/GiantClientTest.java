package dev.livingseasons.test;

import dev.livingseasons.beast.*;
import dev.livingseasons.item.Cozy;
import dev.livingseasons.world.SeasonEngine;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

import java.util.Set;

/** Pictures of the giants, the wall with their trophies and a fight; the trophy and the horn with real clicks. */
public class GiantClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(60);
			BlockPos o = w.getServer().computeOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer player = l.players().getFirst();
				player.setGameMode(GameType.CREATIVE);
				l.setDayTime(6000);
				l.setWeatherParameters(12000, 0, false, false);
				BlockPos at = new BlockPos(player.getBlockX(), 200, player.getBlockZ());
				for (int x = -20; x <= 20; x++) for (int z = -10; z <= 24; z++) l.setBlockAndUpdate(at.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				int i = 0;
				for (Giant.Kind k : Giant.Kind.values()) {
					Giant g = Giants.type(k).create(l, EntitySpawnReason.COMMAND);
					g.setNoAi(true);
					g.snapTo(at.getX() + 9 - i++ * 6, 200, at.getZ() + 8, 215, 0);
					g.setYHeadRot(200);
					g.setYBodyRot(215);
					l.addFreshEntity(g);
				}
				var pig = EntityType.PIG.create(l, EntitySpawnReason.COMMAND);
				pig.setNoAi(true);
				pig.snapTo(at.getX() + 0.5, 200, at.getZ() + 3, 90, 0);
				l.addFreshEntity(pig);
				player.teleportTo(l, at.getX() + 0.5, 200, at.getZ() - 6, Set.of(), 0, 0, true);
				return at;
			});
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(100);
			context.takeScreenshot("giants");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				for (var e : l.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(o).inflate(40), e -> e instanceof net.minecraft.world.entity.Mob)) e.discard();
				// A room with a fire, furniture and the four heads.
				for (int x = -5; x <= 5; x++) for (int y = 0; y < 5; y++) l.setBlockAndUpdate(o.offset(x, y, 6), Blocks.OAK_PLANKS.defaultBlockState());
				for (int x = -5; x <= 5; x++) for (int z = -2; z <= 6; z++) l.setBlockAndUpdate(o.offset(x, 5, z), Blocks.OAK_PLANKS.defaultBlockState());
				int i = 0;
				for (Giant.Kind k : Giant.Kind.values()) l.setBlockAndUpdate(o.offset(3 - 2 * i++, 1, 5), Giants.TROPHIES.get(k).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
				l.setBlockAndUpdate(o.offset(2, 0, 2), Blocks.CAMPFIRE.defaultBlockState());
				l.setBlockAndUpdate(o.offset(-3, 0, 4), BuiltInRegistries.BLOCK.getValue(Identifier.parse("living_furniture:oak_chair")).defaultBlockState());
				l.setBlockAndUpdate(o.offset(-1, 0, 4), Blocks.RED_CARPET.defaultBlockState());
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				p.teleportTo(l, o.getX() - 0.5, 200, o.getZ() + 2.5, Set.of(), 0, 0, true);
				for (Giant.Kind k : Giant.Kind.values()) p.getInventory().add(new ItemStack(Giants.TROPHIES.get(k)));
				p.getInventory().add(new ItemStack(Giants.HORN));
				p.getInventory().setSelectedSlot(8);
			});
			context.runOnClient(mc -> mc.options.hideGui = false);
			context.waitTicks(60);
			// Straight ahead hangs the bear.
			context.getInput().pressMouse(1);
			context.waitTicks(20);
			context.takeScreenshot("trophies");
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				if (p.getAttached(Giants.POWER) != Giant.Kind.ELDER_BEAR) throw new AssertionError("the click gave no power: " + p.getAttached(Giants.POWER));
			});
			context.waitTicks(240);
			context.takeScreenshot("cozy");
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				if (!p.hasEffect(Cozy.COZY)) throw new AssertionError("not cozy: " + Cozy.around(server.overworld(), p.blockPosition()));
				p.setHealth(20);
			});
			// The horn, on real ground in every season.
			for (int season = 0; season < 4; season++) {
				int s = season;
				String out = w.getServer().computeOnServer(server -> {
					ServerLevel l = server.overworld();
					ServerPlayer p = l.players().getFirst();
					p.setGameMode(GameType.CREATIVE);
					SeasonEngine.setYear(s + 0.5);
					// Dry land under the open sky, not below the grass up there.
					var top = net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING;
					BlockPos at = null;
					for (int r = 30; r < 120 && at == null; r += 6) for (int k = 0; k < 16 && at == null; k++) {
						int x = o.getX() + (int) (Math.cos(k * Math.PI / 8) * r), z = o.getZ() + (int) (Math.sin(k * Math.PI / 8) * r);
						l.getChunk(x >> 4, z >> 4);
						BlockPos q = new BlockPos(x, l.getHeight(top, x, z), z);
						if (l.getBlockState(q.below()).is(Blocks.GRASS_BLOCK) && l.getBlockState(q).isAir()) at = q;
					}
					if (at == null) throw new AssertionError("no dry land");
					p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0, 0, true);
					return "";
				});
				context.waitTicks(60);
				// New land gets its light a little later.
				for (int k = 0; k < 40 && !w.getServer().computeOnServer(server -> { ServerPlayer p = server.overworld().players().getFirst(); return server.overworld().canSeeSky(BlockPos.containing(p.getEyePosition())); }); k++) {
					if (k % 10 == 0) System.out.println("[giants] dark " + w.getServer().computeOnServer(server -> { ServerPlayer p = server.overworld().players().getFirst(); return p.position() + " " + server.overworld().getBlockState(p.blockPosition()) + " ground " + server.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()); }));
					context.waitTicks(10);
				}
				w.getServer().runOnServer(server -> {
					ServerLevel l = server.overworld();
					String said = Giants.call(l, l.players().getFirst()).toString();
					if (!said.contains("comes." + Giant.Kind.values()[s].getSerializedName())) throw new AssertionError("season " + s + ": " + said);
					for (var e : l.getAllEntities()) if (e instanceof Giant g && g.wild()) {
						// In front of the player, to see it wind up.
						ServerPlayer p = l.players().getFirst();
						g.snapTo(p.getX(), p.getY(), p.getZ() + 9, 180, 0);
						g.windUp(p);
					}
				});
				context.waitTicks(14);
				context.takeScreenshot("fight-" + season);
				w.getServer().runOnServer(server -> {
					ServerLevel l = server.overworld();
					Giant g = null;
					for (var e : l.getAllEntities()) if (e instanceof Giant x && x.wild()) g = x;
					if (g == null) throw new AssertionError("gone");
					g.kill(l);
					String said = Giants.call(l, l.players().getFirst()).toString();
					if (!said.contains("giant.gone")) throw new AssertionError("another one came in season " + s + ": " + said + " alive " + g.isAlive() + " wild " + g.wild() + " fallen " + Giants.fallen(l, g.kind));
				});
				context.waitTicks(30);
			}
		}
	}
}
