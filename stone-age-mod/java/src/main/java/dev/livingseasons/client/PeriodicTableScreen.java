package dev.livingseasons.client;

import dev.livingseasons.lab.Elements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/** The wall chart up close: colors by the machine that makes an element, grey for what is still missing. */
public class PeriodicTableScreen extends Screen {
	private static final int CELL = 17;

	public PeriodicTableScreen() {
		super(Component.translatable("block.living_seasons.periodic_table"));
	}

	private static int color(char kind) {
		return switch (kind) {
			case 'l' -> 0xFF4E9A5E;
			case 'a' -> 0xFF4A98CA;
			case 'e' -> 0xFF4870C0;
			case 'g' -> 0xFFC49E2C;
			case 'r' -> 0xFFCC5C30;
			case 'p' -> 0xFF9958BC;
			default -> 0xFF7C8793;
		};
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float partial) {
		super.render(g, mx, my, partial);
		List<Integer> found = minecraft.player == null ? List.of() : Elements.found(minecraft.player);
		int left = width / 2 - 9 * CELL, top = Math.max(18, height / 2 - 5 * CELL + 4), over = 0;
		g.fill(left - 5, top - 17, left + 18 * CELL + 5, top + 10 * CELL + 5, 0xE0181C20);
		g.drawCenteredString(font, Component.translatable("living_seasons.element.count", found.size()), width / 2, top - 12, 0xFFFFFFFF);
		for (int z = 1; z <= 118; z++) {
			int[] at = Elements.place(z);
			int x = left + at[0] * CELL, y = top + at[1] * CELL + (at[1] > 6 ? -CELL / 2 : 0), c = color(Elements.KINDS.charAt(z - 1));
			boolean has = found.contains(z);
			g.fill(x, y, x + CELL - 1, y + CELL - 1, has ? c : 0xFF2C3238);
			if (!has) g.fill(x, y + CELL - 3, x + CELL - 1, y + CELL - 1, c & 0x90FFFFFF);
			String s = Elements.SYMBOLS[z - 1];
			g.drawString(font, s, x + (CELL - font.width(s)) / 2, y + 4, has ? 0xFFFFFFFF : 0xFF87919B, has);
			if (mx >= x && mx < x + CELL - 1 && my >= y && my < y + CELL - 1) over = z;
		}
		if (over == 0) return;
		String name = Elements.NAMES.get(over - 1);
		g.renderItem(new ItemStack(Elements.item(over)), left + 6 * CELL, top + 2);
		g.setTooltipForNextFrame(font, List.of(Component.literal(over + "  ").append(Component.translatable("living_seasons.element." + name)),
			Component.translatable("living_seasons.element." + name + ".how").withStyle(ChatFormatting.GRAY),
			Component.translatable("living_seasons.element." + (found.contains(over) ? "have" : "missing")).withStyle(found.contains(over) ? ChatFormatting.GREEN : ChatFormatting.RED)), Optional.empty(), mx, my);
	}
}
