package dev.livingseasons.pad;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Letters on the screen, for typing with a controller. */
final class PadKeyboard {
	private static final String[] ROWS = {"1234567890", "qwertyuiop", "asdfghjkl'", "zxcvbnm,.?", "/-_:;!@#&+"};
	private static final String[] LAST = {"shift", "space", "delete", "enter", "close"};
	static boolean open;
	private static boolean big;
	private static int row = 1, col = 4, stick;

	private PadKeyboard() {
	}

	private static boolean go(int button, int dx, int dy) {
		if (Pad.step(button)) return true;
		float x = Pad.stickX(), y = Pad.stickY(), way = dx != 0 ? x * dx : y * dy;
		return way > 0.6F && way >= Math.max(Math.abs(x), Math.abs(y)) && (stick == 0 || stick > 7 && stick % 2 == 0);
	}

	static void tick(Screen s) {
		if (go(Pad.UP, 0, -1)) row = (row + 5) % 6;
		if (go(Pad.DOWN, 0, 1)) row = (row + 1) % 6;
		if (go(Pad.LEFT, -1, 0)) col = (col + (row == 5 ? 8 : 9)) % 10;
		if (go(Pad.RIGHT, 1, 0)) col = (col + (row == 5 ? 2 : 1)) % 10;
		stick = Math.hypot(Pad.stickX(), Pad.stickY()) < 0.5 ? 0 : stick + 1;
		if (Pad.hit(Pad.MENU)) press(s, 3);
		else if (Pad.hit(Pad.B) || Pad.hit(Pad.LS)) {
			open = false;
			if (s instanceof ChatScreen) s.keyPressed(Pad.ESC);
		} else if (Pad.step(Pad.X)) press(s, 2);
		else if (Pad.step(Pad.Y)) press(s, 1);
		else if (Pad.hit(Pad.LB) || Pad.hit(Pad.RB)) press(s, 0);
		else if (Pad.step(Pad.A)) {
			if (row == 5) press(s, col / 2);
			else type(s, big ? Character.toUpperCase(ROWS[row].charAt(col)) : ROWS[row].charAt(col));
		}
	}

	private static void type(Screen s, char c) {
		s.charTyped(new CharacterEvent(c, 0));
	}

	private static void press(Screen s, int last) {
		switch (last) {
			case 0 -> big = !big;
			case 1 -> type(s, ' ');
			case 2 -> s.keyPressed(new KeyEvent(InputConstants.KEY_BACKSPACE, 0, 0));
			case 3 -> s.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0));
			default -> open = false;
		}
	}

	static void draw(Screen s, GuiGraphics g) {
		var f = Minecraft.getInstance().font;
		int w = 228, x = s.width / 2 - w / 2, y = Math.max(2, s.height - 145 - (s instanceof ChatScreen ? 16 : 0));
		g.fill(x - 4, y - 4, x + w + 4, y + 125, 0xF0202020);
		for (int r = 0; r < 5; r++) for (int c = 0; c < 10; c++) {
			char k = ROWS[r].charAt(c);
			key(g, x + c * 23, y + r * 18, 21, r == row && c == col, String.valueOf(big ? Character.toUpperCase(k) : k));
		}
		for (int c = 0; c < 5; c++) key(g, x + c * 46, y + 90, 44, row == 5 && col / 2 == c || c == 0 && big, Component.translatable("living_seasons.pad.key." + LAST[c]).getString());
		Pad.hints(g, x, y + 111, Pad.A, "type", Pad.X, "delete", Pad.Y, "space", Pad.MENU, "enter", Pad.B, "close");
	}

	private static void key(GuiGraphics g, int x, int y, int w, boolean on, String t) {
		var f = Minecraft.getInstance().font;
		g.fill(x, y, x + w, y + 16, on ? 0xFFB07030 : 0xFF484848);
		g.drawString(f, t, x + (w - f.width(t)) / 2, y + 4, 0xFFFFFFFF);
	}
}
