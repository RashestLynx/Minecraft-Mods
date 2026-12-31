package dev.livingseasons.test;

import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.world.SeasonEngine;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Stands and walks in a gust: it pushes who walks, nobody who stands or sneaks, and it can be seen. */
public class WindClientTest implements FabricClientGameTest {
	private static final int Y = -40;

	private static void check(boolean ok, String claim) {
		System.out.println("[claim " + (ok ? "ok" : "WRONG") + "] " + claim);
		if (!ok) throw new AssertionError("not true: " + claim);
	}

	/** Goes to just before the next strong gust. */
	private static void gust(ClientGameTestContext c, TestSingleplayerContext w) {
		w.getServer().runOnServer(s -> {
			ServerLevel l = s.overworld();
			long t = l.getGameTime();
			while (!(Weather.gust(t + 25) > 0.75 && Weather.gust(t) < 0.2 && Weather.breeze(SeasonClock.current, t + 25, 0) > 0.6)) if (++t > l.getGameTime() + 2_000_000) throw new AssertionError("not true: a strong gust comes");
			((net.minecraft.world.level.storage.PrimaryLevelData) l.getLevelData()).setGameTime(t);
		});
		c.waitTicks(22);
		System.out.println("[wind] gust " + c.computeOnClient(mc -> Weather.gust(mc.level.getGameTime()) + " wind " + Weather.wind(SeasonClock.current, mc.level.getGameTime(), mc.level.getRainLevel(1)) + " rain " + mc.level.getRainLevel(1) + " " + mc.player.position() + " health " + mc.player.getHealth()));
	}

	private static double drift(ClientGameTestContext c, TestSingleplayerContext w, boolean walks, boolean sneaks) {
		w.getServer().runOnServer(s -> s.overworld().players().getFirst().teleportTo(s.overworld(), 0.5, Y, 0.5, Set.of(), 0, 10, true));
		c.waitTicks(3);
		gust(c, w);
		double x = c.computeOnClient(mc -> mc.player.getX());
		if (sneaks) c.getInput().holdKey(o -> o.keyShift);
		if (walks) c.getInput().holdKey(o -> o.keyUp);
		c.waitTicks(30);
		if (walks) c.getInput().releaseKey(o -> o.keyUp);
		if (sneaks) c.getInput().releaseKey(o -> o.keyShift);
		return c.computeOnClient(mc -> mc.player.getX()) - x;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			context.getInput().resizeWindow(1280, 720);
			w.getServer().runOnServer(s -> {
				ServerLevel l = s.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				l.setWeatherParameters(200000, 0, false, false);
				l.setDayTime(5000);
				for (int x = -24; x <= 24; x++) for (int z = -24; z <= 24; z++) {
					l.setBlock(new BlockPos(x, Y - 2, z), Blocks.STONE.defaultBlockState(), 2);
					l.setBlock(new BlockPos(x, Y - 1, z), Blocks.SAND.defaultBlockState(), 2);
				}
				dev.livingseasons.SeasonConfig.INSTANCE.glaciers = false;
				SeasonEngine.setYear(2.6);
				// Toward the east, to the left of somebody who looks south.
				SeasonEngine.setWind(0);
				p.teleportTo(l, 0.5, Y, 0.5, Set.of(), 0, 10, true);
			});
			context.waitTicks(80);
			double walks = drift(context, w, true, false), stands = drift(context, w, false, false), sneaks = drift(context, w, true, true);
			System.out.println("[wind] walking " + walks + ", standing " + stands + ", sneaking " + sneaks);
			check(walks > 0.4 && walks < 3, "a gust pushes who walks: " + walks);
			check(Math.abs(stands) < 0.05 && Math.abs(sneaks) < 0.05, "nobody who stands or sneaks: " + stands + " " + sneaks);
			w.getServer().runOnServer(s -> {
				for (int i = 0; i < 6; i++) s.overworld().setBlock(new BlockPos(-3 + i, Y, 9), Blocks.STONE.defaultBlockState(), 2);
			});
			gust(context, w);
			context.takeScreenshot("wind_gust");
			context.waitTicks(8);
			context.takeScreenshot("wind_gust_later");
			w.getServer().runOnServer(s -> {
				for (int x = -24; x <= 24; x++) for (int z = -24; z <= 24; z++) s.overworld().setBlock(new BlockPos(x, Y - 1, z), Blocks.SNOW_BLOCK.defaultBlockState(), 2);
			});
			context.waitTicks(40);
			gust(context, w);
			context.takeScreenshot("wind_snow");
		}
	}
}
