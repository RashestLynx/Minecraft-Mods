package dev.livingseasons.test;

import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.world.SeasonEngine;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.Set;

/** Pictures of a storm from the first clouds to the last drops. */
public class StormClientTest implements FabricClientGameTest {
	private static void set(String name, Object value) {
		try {
			var f = SeasonEngine.class.getDeclaredField(name);
			f.setAccessible(true);
			f.set(null, value);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(60);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(5000);
				l.getGameRules().set(GameRules.ADVANCE_WEATHER, true, server);
				SeasonEngine.setYear(SeasonClock.stageStart(3, 0.4));
				p.teleportTo(l, p.getX(), p.getY() + 6, p.getZ(), Set.of(), 30, -8, true);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
			});
			// Name, raining, ticks left of 20000.
			Object[][] moments = {{"clear", false, 15000}, {"gathering", false, 1500}, {"drizzle", true, 19000}, {"pouring", true, 10000}, {"clearing", false, 19700}};
			for (Object[] m : moments) {
				w.getServer().runOnServer(server -> {
					boolean wet = (boolean) m[1];
					SeasonEngine.setStorm(server.overworld(), wet, false);
					set("asked", false);
					set("span", 20000);
					set("stormTimer", (int) m[2]);
					set("peak", 1F);
				});
				context.waitTicks(260);
				context.takeScreenshot("storm_" + m[0]);
			}
		}
	}
}
