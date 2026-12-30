package dev.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.client.SeasonScreen;
import dev.livingseasons.entity.DustDevil;
import dev.livingseasons.entity.ModEntities;
import dev.livingseasons.entity.Tumbleweed;
import dev.livingseasons.world.DryWinds;
import dev.livingseasons.world.SeasonEngine;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.function.Consumer;

/** Photographs dust devils and tumbleweeds, and watches what becomes of them: they roll with the wind and pile up at a fence. */
public class DryWindsClientTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext world;
	private int y;

	private void server(Consumer<ServerLevel> run) {
		world.getServer().runOnServer(server -> run.accept(server.overworld()));
	}

	private static java.util.List<? extends Tumbleweed> weeds(ServerLevel l) {
		return l.getEntities(ModEntities.TUMBLEWEED, e -> true);
	}

	private static java.util.List<? extends DustDevil> devils(ServerLevel l) {
		return l.getEntities(ModEntities.DUST_DEVIL, e -> true);
	}

	private void must(boolean ok, String what) {
		System.out.println("[drywinds] " + (ok ? "ok   " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(8);
			mc.options.simulationDistance().set(6);
			mc.options.framerateLimit().set(30);
		});
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			world = w;
			context.getInput().resizeWindow(1280, 720);
			context.getInput().pressKey(InputConstants.KEY_F1);
			server(l -> {
				SeasonConfig.INSTANCE = new SeasonConfig();
				SeasonConfig.INSTANCE.tumbleweeds = SeasonConfig.INSTANCE.dustDevils = false;
				SeasonEngine.setSpeed(0);
				l.getGameRules().set(GameRules.ADVANCE_WEATHER, false, l.getServer());
				l.getGameRules().set(GameRules.ADVANCE_TIME, false, l.getServer());
				SeasonEngine.setYear(1.55);
				l.setDayTime(7000);
				SeasonEngine.setStorm(l, false, false);
				SeasonEngine.setWind(0);
				y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
				var out = l.getServer().createCommandSourceStack().withSuppressedOutput();
				for (int x = -80; x < 80; x += 16) for (int z = -80; z < 80; z += 16) {
					l.getChunk(x >> 4, z >> 4);
					l.getServer().getCommands().performPrefixedCommand(out, "fillbiome %d %d %d %d %d %d desert".formatted(x, Math.max(l.getMinY(), y - 8), z, x + 15, y + 40, z + 15));
					l.getServer().getCommands().performPrefixedCommand(out, "fill %d %d %d %d %d %d sand".formatted(x, y - 1, z, x + 15, y - 1, z + 15));
				}
				for (int z = -8; z <= 8; z++) l.setBlock(new BlockPos(22, y, z), Blocks.OAK_FENCE.defaultBlockState(), 3);
				l.setBlock(new BlockPos(6, y, 9), Blocks.SAND.defaultBlockState(), 3);
				var p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				p.teleportTo(l, 0.5, y + 3, 0.5, java.util.Set.of(), -45, 0, true);
			});
			context.waitTicks(120);
			// A dust devil by day, near and further off.
			server(l -> {
				must(DryWinds.spin(l, 12, 14, true).form(8, true) != null, "one forms");
				DryWinds.spin(l, 34, 26, true).form(32, true);
				l.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(l, 12.5, y + 0.2, 14.5, new ItemStack(Items.FEATHER)));
				DryWinds.let(l, 13, y, 15);
			});
			context.waitTicks(90);
			context.takeScreenshot("drywinds_devil");
			server(l -> {
				var d = devils(l).getFirst();
				l.players().getFirst().teleportTo(l, d.getX() - 5, y + 1, d.getZ() - 5, java.util.Set.of(), -45, -12, true);
				l.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(l, d.getX() + 0.8, d.getY() + 0.2, d.getZ(), new ItemStack(Items.FEATHER)));
				DryWinds.let(l, d.getX(), d.getY(), d.getZ() + 0.8);
				must(d.power() > 0.9, "it stands: " + d.power() + ", drifted to " + d.getX() + " " + d.getZ());
			});
			context.waitTicks(8);
			context.takeScreenshot("drywinds_devil_near");
			context.waitTicks(12);
			server(l -> must(weeds(l).stream().anyMatch(t -> t.getY() > devils(l).getFirst().getY() + 0.8 && t.distanceToSqr(devils(l).getFirst()) < 36), "it whirls a tumbleweed up"));
			server(l -> {
				var item = l.getEntities(net.minecraft.world.entity.EntityType.ITEM, e -> true).getFirst();
				System.out.println("[drywinds] the feather is at " + item.position() + ", the devil at " + devils(l).getFirst().position());
				SeasonEngine.setStorm(l, true, false);
				devils(l).forEach(d -> d.discard());
				weeds(l).forEach(d -> d.discard());
				SeasonEngine.setStorm(l, false, false);
				SeasonEngine.setYear(2.75);
				l.players().getFirst().teleportTo(l, 2.5, y + 2, -7.5, java.util.Set.of(), -40, 15, true);
			});
			context.waitTicks(40);
			// The wind of a sandstorm, so that it blows for certain, but let go before the air is full of it.
			server(l -> {
				for (int i = 0; i < 5; i++) DryWinds.let(l, 5 + i, y, -4 + i * 2);
			});
			context.waitTicks(3);
			context.takeScreenshot("drywinds_weeds");
			server(l -> SeasonEngine.setSandstorm());
			context.waitTicks(25);
			context.takeScreenshot("drywinds_rolling");
			context.waitTicks(220);
			server(l -> {
				SeasonConfig.INSTANCE.sandstorms = false;
				for (var t : weeds(l)) System.out.println("[drywinds] a tumbleweed at " + t.position());
				must(weeds(l).stream().filter(t -> t.getX() > 19 && t.getX() < 22.5).count() >= 3, "they lie at the fence");
				must(weeds(l).stream().noneMatch(t -> t.getX() > 22.5 && Math.abs(t.getZ()) < 8), "none got through it");
				l.players().getFirst().teleportTo(l, 16.5, y + 1.2, -6.5, java.util.Set.of(), -40, 15, true);
			});
			context.waitTicks(150);
			context.takeScreenshot("drywinds_fence");
			server(l -> {
				SeasonConfig.INSTANCE.sandstorms = SeasonConfig.INSTANCE.tumbleweeds = SeasonConfig.INSTANCE.dustDevils = true;
				weeds(l).forEach(d -> d.discard());
				l.players().getFirst().teleportTo(l, 0.5, y + 1, 0.5, java.util.Set.of(), -45, 0, true);
				SeasonEngine.setYear(1.55);
			});
			// Left to themselves, on a summer day and in fall.
			int devils = 0, weeds = 0;
			for (int i = 0; i < 24; i++) {
				if (i == 12) server(l -> SeasonEngine.setYear(2.75));
				context.waitTicks(100);
				int d = world.getServer().computeOnServer(s -> devils(s.overworld()).size()), t = world.getServer().computeOnServer(s -> weeds(s.overworld()).size());
				System.out.println("[drywinds] " + (i < 12 ? "summer " : "fall ") + d + " devils, " + t + " tumbleweeds");
				devils = Math.max(devils, d);
				weeds = Math.max(weeds, t);
			}
			System.out.println("[drywinds] at most " + devils + " devils and " + weeds + " tumbleweeds by themselves");
			context.getInput().setCursorPos(2, 2);
			context.runOnClient(mc -> mc.setScreen(new SeasonScreen(null)));
			context.waitTicks(3);
			context.takeScreenshot("drywinds_settings");
			context.runOnClient(mc -> mc.setScreen(null));
		}
	}
}
