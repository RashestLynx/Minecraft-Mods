package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.item.Almanac;
import dev.livingseasons.item.Heat;
import dev.livingseasons.item.Warmth;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudStatusBarHeightRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.function.ToDoubleFunction;

/** Ten little flames above the hunger bar, shown only while you are cold, and ten splashes of sweat while the sun wears you out. */
public class WarmthBar {
	public static void register() {
		bar("warmth", 9, Warmth::left);
		bar("cool", 7, Heat::left);
		thermometer();
	}

	/** One little thermometer at the end of the row above those. It blinks when you should do something, and flashes and shakes while it hurts. */
	private static void thermometer() {
		Identifier id = LivingSeasons.id("thermometer");
		HudElementRegistry.attachElementAfter(LivingSeasons.id("warmth_bar"), id, (g, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			Integer gauge = mc.player == null || mc.player.isSpectator() ? null : mc.player.getAttached(Almanac.GAUGE);
			if (gauge == null) return;
			int danger = gauge / 7 % 3, t = mc.player.tickCount, shake = danger == 2 ? t / 2 % 2 : 0;
			boolean flash = danger == 2 ? t / 3 % 2 == 0 : danger == 1 && t % 20 < 6;
			g.blitSprite(RenderPipelines.GUI_TEXTURED, LivingSeasons.id("hud/thermometer_" + (flash ? gauge >= 21 ? "hot" : "cold" : gauge % 7)), g.guiWidth() / 2 + 82 - shake, g.guiHeight() - HudStatusBarHeightRegistry.getHeight(id), 9, 9);
		});
		HudStatusBarHeightRegistry.addRight(id, p -> p.getAttached(Almanac.GAUGE) != null && !p.isSpectator() ? 10 : 0);
	}

	private static boolean shown(Player p, ToDoubleFunction<Player> left) {
		return p != null && !p.isCreative() && !p.isSpectator() && left.applyAsDouble(p) < 1;
	}

	/** wide: how much of the 9 pixels a picture fills, from the left. Narrow ones are spread out, so the row is always as long as the food. */
	private static void bar(String name, int wide, ToDoubleFunction<Player> left) {
		Identifier id = LivingSeasons.id(name + "_bar"), full = LivingSeasons.id("hud/" + name + "_full"), half = LivingSeasons.id("hud/" + name + "_half"), empty = LivingSeasons.id("hud/" + name + "_empty");
		HudElementRegistry.attachElementAfter(VanillaHudElements.AIR_BAR, id, (g, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			Player p = mc.player;
			if (!shown(p, left)) return;
			int halves = Mth.ceil(left.applyAsDouble(p) * 20), right = g.guiWidth() / 2 + 91, y = g.guiHeight() - HudStatusBarHeightRegistry.getHeight(id);
			for (int i = 0; i < 10; i++) {
				// The last ones flicker.
				int jump = halves <= 6 && (p.tickCount + i * 3) % 8 == 0 ? 1 : 0;
				g.pose().pushMatrix();
				g.pose().translate(right - 81 + Math.round((9 - i) * (81 - wide) * 2 / 9F) / 2F, y - jump);
				g.blitSprite(RenderPipelines.GUI_TEXTURED, i * 2 + 1 < halves ? full : i * 2 + 1 == halves ? half : empty, 0, 0, 9, 9);
				g.pose().popMatrix();
			}
		});
		HudStatusBarHeightRegistry.addRight(id, p -> shown(p, left) ? 10 : 0);
	}
}
