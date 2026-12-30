package dev.livingseasons.test;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.client.SeasonScreen;
import dev.livingseasons.client.SkyLights;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.item.Almanac;
import dev.livingseasons.item.Heat;
import dev.livingseasons.world.SeasonEngine;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.function.Consumer;

/** Photographs what is only seen: rainbow, northern lights, fireflies, hail, a sandstorm, the sweat, and the almanac. */
public class ExtrasClientTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	private void server(Consumer<ServerLevel> run) {
		world.getServer().runOnServer(server -> run.accept(server.overworld()));
	}

	private void look(float yaw, float pitch) {
		server(l -> l.players().getFirst().teleportTo(l, 0.5, 90, 0.5, java.util.Set.of(), yaw, pitch, true));
		context.waitTicks(5);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(9);
			mc.options.simulationDistance().set(5);
			mc.options.framerateLimit().set(30);
		});
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			world = w;
			server(l -> {
				SeasonConfig.INSTANCE = new SeasonConfig();
				SeasonEngine.setSpeed(0);
				l.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER, false, l.getServer());
				l.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, l.getServer());
				SeasonEngine.setYear(0.5);
				l.setDayTime(3000);
				l.players().getFirst().setGameMode(GameType.SPECTATOR);
				SeasonEngine.setStorm(l, false, false);
			});
			look(90, -15);
			context.waitTicks(200);
			context.runOnClient(mc -> SkyLights.rainbowNow());
			context.waitTicks(20);
			context.takeScreenshot("extras_rainbow");

			server(l -> {
				SeasonEngine.setYear(3.4);
				long day = 0;
				while (!Weather.aurora(SeasonClock.current, day * 24000)) day++;
				l.setDayTime(day * 24000 + 18000);
			});
			look(180, -25);
			context.waitTicks(40);
			context.runOnClient(mc -> SkyLights.auroraNow());
			context.waitTicks(10);
			context.takeScreenshot("extras_aurora");

			server(l -> {
				SeasonEngine.setYear(1.4);
				l.setDayTime(14500);
			});
			server(l -> l.players().getFirst().teleportTo(l, 0.5, l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0) + 1.0, 0.5, java.util.Set.of(), 20, 0, true));
			context.waitTicks(200);
			context.takeScreenshot("extras_fireflies");

			server(l -> {
				l.setDayTime(6000);
				SeasonEngine.setYear(1.5);
				if (!SeasonEngine.setHail(l)) throw new AssertionError("no hail");
			});
			context.waitTicks(150);
			context.takeScreenshot("extras_hail");

			server(l -> {
				SeasonEngine.setYear(1.8);
				if (!SeasonEngine.setHeatWave(l)) throw new AssertionError("no heat wave");
				var p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				p.setAttached(Heat.LEFT, 0.45F);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Almanac.THERMOMETER));
				p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Almanac.ALMANAC));
			});
			context.waitTicks(160);
			context.takeScreenshot("extras_heat");
			server(l -> {
				var p = l.players().getFirst();
				Almanac.ALMANAC.use(l, p, InteractionHand.OFF_HAND);
			});
			context.waitTicks(10);
			context.takeScreenshot("extras_almanac");
			String screen = context.computeOnClient(mc -> String.valueOf(mc.screen));
			if (!screen.contains("BookView")) throw new AssertionError("the almanac did not open: " + screen);
			context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_DOWN);
			context.waitTicks(3);
			context.takeScreenshot("extras_almanac_outlook");
			context.getInput().resizeWindow(1280, 720);
			context.getInput().setCursorPos(2, 2);
			context.runOnClient(mc -> mc.setScreen(new SeasonScreen(null)));
			context.waitTicks(3);
			context.takeScreenshot("extras_settings");
			context.runOnClient(mc -> {
				// The least room the game ever gives a screen.
				SeasonScreen s = new SeasonScreen(null);
				s.init(320, 240);
				for (var c : s.children()) if (c instanceof AbstractWidget b && (b.getY() < 0 || b.getY() + b.getHeight() > 240 || b.getX() < 0 || b.getX() + b.getWidth() > 320)) throw new AssertionError(b.getMessage().getString() + " does not fit");
				// The rest is scrolled to.
				var all = s.children().stream().filter(c -> c instanceof net.minecraft.client.gui.components.AbstractContainerWidget).map(c -> (net.minecraft.client.gui.components.AbstractContainerWidget) c).findFirst().orElseThrow();
				if (all.getY() + all.getHeight() > 212 || all.getHeight() < 150 || all.children().size() < 30) throw new AssertionError("the settings run into the button below: " + all.getHeight() + " " + all.children().size());
			});
			context.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(mc.player.connection.getAdvancements())));
			context.waitTicks(10);
			context.takeScreenshot("extras_goals");
			context.runOnClient(mc -> mc.setScreen(null));

			server(l -> {
				var p = l.players().getFirst();
				p.setGameMode(GameType.SPECTATOR);
				int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
				// A flat world has no desert, so one is made.
				for (int x = -48; x < 48; x += 16) for (int z = -48; z < 48; z += 16) {
					l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack(), "fillbiome %d %d %d %d %d %d desert".formatted(x, Math.max(l.getMinY(), y - 8), z, x + 15, y + 40, z + 15));
					l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack(), "fill %d %d %d %d %d %d sand".formatted(x, y - 1, z, x + 15, y - 1, z + 15));
				}
				p.teleportTo(l, 0.5, y + 3, 0.5, java.util.Set.of(), 30, 5, true);
				SeasonEngine.setSandstorm();
			});
			context.waitTicks(900);
			context.takeScreenshot("extras_sandstorm");
		}
	}
}
