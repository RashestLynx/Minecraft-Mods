package dev.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.livingseasons.beast.Beast;
import dev.livingseasons.beast.Beasts;
import dev.livingseasons.client.Footprints;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;

/** Walks over full snow, a thin layer of snow and a dune: the first two keep the prints, the dune gets none.
 * Then every wild animal of the mod crosses the snow, each with its own kind of print. */
public class FootprintsClientTest implements FabricClientGameTest {
	private static final int Y = 200;

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(4);
			mc.options.framerateLimit().set(30);
		});
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			context.waitTicks(40);
			String wrong = "";
			BlockState[] floors = {Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3), dev.livingseasons.block.ModBlocks.DUNE_SAND.defaultBlockState()};
			String[] names = {"full snow", "thin snow", "dune"};
			for (int i = 0; i < floors.length; i++) {
				int x = i * 40;
				BlockState floor = floors[i];
				w.getServer().runOnServer(server -> {
					ServerLevel l = server.overworld();
					for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 24; dz++) {
						l.setBlock(new BlockPos(x + dx, Y - 1, dz), Blocks.STONE.defaultBlockState(), 2);
						l.setBlock(new BlockPos(x + dx, Y, dz), floor, 2);
					}
					var player = l.players().getFirst();
					player.setGameMode(GameType.SURVIVAL);
					player.teleportTo(l, x + 0.5, Y + 1, 0.5, java.util.Set.of(), 0, 40, true);
				});
				context.waitTicks(30);
				context.getInput().holdKeyFor(options -> options.keyUp, 60);
				// Long enough for a print to look at the snow below it a few times.
				context.waitTicks(40);
				int seen = context.computeOnClient(mc -> prints(x));
				context.takeScreenshot("footprints_" + i);
				System.out.println("[footprints] " + names[i] + ": " + seen);
				if (i < 2 ? seen < 8 : seen > 0) wrong += names[i] + " has " + seen + " prints. ";
				if (i == 0) {
					w.getServer().runOnServer(server -> {
						for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 24; dz++) server.overworld().setBlock(new BlockPos(x + dx, Y + 1, dz), Blocks.SNOW.defaultBlockState(), 2);
					});
					context.waitTicks(30);
					int left = context.computeOnClient(mc -> prints(x));
					System.out.println("[footprints] under new snow: " + left);
					if (left > 0) wrong += left + " prints under new snow. ";
				}
			}
			wrong += beasts(context, w);
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
	}

	private static String beasts(ClientGameTestContext context, TestSingleplayerContext w) {
		List<EntityType<? extends Beast>> all = List.of(Beasts.DIRE_WOLF, Beasts.SABERTOOTH, Beasts.HYENA, Beasts.CAVE_BEAR, Beasts.NIGHT_STALKER, Beasts.MAMMOTH);
		w.getServer().runOnServer(server -> {
			ServerLevel l = server.overworld();
			l.setDayTime(6000);
			for (int x = -4; x <= 26; x++) for (int z = 38; z <= 58; z++) {
				l.setBlock(new BlockPos(x, Y - 1, z), Blocks.STONE.defaultBlockState(), 2);
				l.setBlock(new BlockPos(x, Y, z), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3), 2);
			}
			var player = l.players().getFirst();
			player.setGameMode(GameType.SPECTATOR);
			player.teleportTo(l, 10.5, Y + 9, 37, java.util.Set.of(), 0, 48, true);
			for (int i = 0; i < all.size(); i++) {
				Beast b = all.get(i).create(l, EntitySpawnReason.COMMAND);
				b.snapTo(i * 4 + 0.5, Y + 0.25, 40, 0, 0);
				b.setNoAi(true);
				b.setPersistenceRequired();
				l.addFreshEntity(b);
			}
		});
		context.waitTicks(20);
		for (int t = 0; t < 110; t++) {
			w.getServer().runOnServer(server -> {
				for (var e : server.overworld().getAllEntities()) if (e instanceof Beast b) b.move(MoverType.SELF, new Vec3(0, -0.1, 0.12));
			});
			context.waitTick();
		}
		context.waitTicks(20);
		context.takeScreenshot("footprints_beasts");
		String wrong = "";
		for (int i = 0; i < all.size(); i++) {
			int x = i * 4;
			String name = all.get(i).toShortString(), want = all.get(i) == Beasts.MAMMOTH ? "print_round" : "print_paw";
			List<String> seen = context.computeOnClient(mc -> kinds(x));
			System.out.println("[footprints] " + name + ": " + seen.size() + " " + java.util.Set.copyOf(seen));
			if (seen.size() < 5 || seen.stream().anyMatch(k -> !k.endsWith(want))) wrong += name + " left " + seen + ". ";
		}
		return wrong;
	}

	/** The pictures of all prints in the lane of one animal. */
	private static List<String> kinds(int x) {
		try {
			var all = Footprints.class.getDeclaredField("PRINTS");
			all.setAccessible(true);
			var sprite = net.minecraft.client.particle.SingleQuadParticle.class.getDeclaredField("sprite");
			sprite.setAccessible(true);
			List<String> out = new java.util.ArrayList<>();
			for (Object p : (Collection<?>) all.get(null)) {
				Vec3 at = ((Particle) p).getBoundingBox().getCenter();
				if (((Particle) p).isAlive() && at.z > 38 && Math.abs(at.x - x - 0.5) < 1.5) out.add(((net.minecraft.client.renderer.texture.TextureAtlasSprite) sprite.get(p)).contents().name().getPath());
			}
			return out;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static int prints(int x) {
		try {
			var all = Footprints.class.getDeclaredField("PRINTS");
			all.setAccessible(true);
			int n = 0;
			for (Object p : (Collection<?>) all.get(null)) if (((Particle) p).isAlive() && Math.abs(((Particle) p).getBoundingBox().getCenter().x - x - 0.5) < 3) n++;
			return n;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
