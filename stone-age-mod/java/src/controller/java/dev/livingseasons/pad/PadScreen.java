package dev.livingseasons.pad;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Options, Controls, Controller: which button does what. Click one, then press the new button. */
public class PadScreen extends Screen {
	private final Screen before;
	private String waiting;

	public PadScreen(Screen before) {
		super(Component.translatable("living_seasons.pad.title"));
		this.before = before;
	}

	/** The next button of the controller is a choice, not a click. */
	boolean waits() {
		return waiting != null;
	}

	void take(int button) {
		PadBinds.set(waiting, button);
		waiting = null;
		rebuildWidgets();
	}

	private void button(Component t, int x, int y, int w, Runnable r) {
		addRenderableWidget(Button.builder(t, b -> {
			r.run();
			rebuildWidgets();
		}).bounds(x, y, w, 16).build());
	}

	private void setting(String key, Object value, int x, int w, Runnable r) {
		button(Component.translatable("living_seasons.pad." + key, value), x, height - 40, w, () -> {
			r.run();
			PadBinds.save();
		});
	}

	@Override
	protected void init() {
		int col = Math.min(210, (width - 12) / 2), l = width / 2 - col - 2, half = (PadBinds.ACTIONS.size() + 1) / 2, step = Math.min(18, (height - 66) / half);
		for (int i = 0; i < PadBinds.ACTIONS.size(); i++) {
			String a = PadBinds.ACTIONS.get(i);
			int x = l + i / half * (col + 4), y = 20 + i % half * step;
			Component t = a.equals(waiting) ? Component.translatable("living_seasons.pad.press").withStyle(ChatFormatting.YELLOW) : Component.literal(PadBinds.buttons(a).isEmpty() ? "-" : "");
			addRenderableWidget(Button.builder(t, b -> {
				waiting = a.equals(waiting) ? null : a;
				rebuildWidgets();
			}).bounds(x + col - 76, y, 76, Math.min(16, step)).build());
		}
		int w = (col * 2 + 4 - 8) / 3;
		setting("speed", Math.round(PadBinds.speed * 100), l, w, () -> PadBinds.speed = PadBinds.speed >= 2 ? 0.5 : PadBinds.speed + 0.25);
		setting(PadBinds.invert ? "inverted" : "not_inverted", "", l + w + 4, w, () -> PadBinds.invert ^= true);
		setting(PadBinds.holdSneak ? "sneak_hold" : "sneak_toggle", "", l + 2 * w + 8, w, () -> PadBinds.holdSneak ^= true);
		button(Component.translatable("living_seasons.pad.kind", Component.translatable("living_seasons.pad.kind." + PadBinds.kind)), l, height - 20, w, () -> {
			PadBinds.kind = PadBinds.kind == 2 ? -1 : PadBinds.kind + 1;
			PadBinds.save();
		});
		button(Component.translatable("living_seasons.pad.reset"), l + w + 4, height - 20, w, PadBinds::reset);
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(l + 2 * w + 8, height - 20, w, 16).build());
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		super.render(g, mx, my, delta);
		// On the right: on the left it says what the buttons do.
		Component name = Component.translatable("living_seasons.pad.title_of", Component.translatable("living_seasons.pad.kind." + Pad.style()));
		g.drawString(font, name, width - 6 - font.width(name), 6, 0xFFFFFFFF);
		int col = Math.min(210, (width - 12) / 2), l = width / 2 - col - 2, half = (PadBinds.ACTIONS.size() + 1) / 2, step = Math.min(18, (height - 66) / half);
		for (int i = 0; i < PadBinds.ACTIONS.size(); i++) {
			String t = PadBinds.title(PadBinds.ACTIONS.get(i)).getString();
			// A long name gets smaller instead of being cut off.
			float k = Math.min(1, (col - 80F) / Math.max(1, font.width(t)));
			g.pose().pushMatrix();
			g.pose().translate(l + i / half * (col + 4), 20 + i % half * step + 8 - 4 * k);
			g.pose().scale(k, k);
			g.drawString(font, t, 0, 0, 0xFFE0E0E0);
			g.pose().popMatrix();
			// The button itself: its picture, and the name of those that have no letters on them.
			if (PadBinds.ACTIONS.get(i).equals(waiting)) continue;
			List<Integer> on = PadBinds.buttons(PadBinds.ACTIONS.get(i));
			boolean named = on.size() == 1 && ((on.getFirst() == Pad.VIEW || on.getFirst() == Pad.MENU) && Pad.style() != Pad.SWITCH || Pad.style() == Pad.PLAYSTATION && on.getFirst() < 4);
			int w = named ? 3 + font.width(Pad.name(on.getFirst())) : 0;
			for (int b : on) w += Pad.width(b) + 1;
			int x = l + i / half * (col + 4) + col - 38 - w / 2, y = 20 + i % half * step + (Math.min(16, step) - 13) / 2;
			for (int b : on) x += Pad.picture(g, b, x, y) + 1;
			if (named) g.drawString(font, Pad.name(on.getFirst()), x + 2, y + 3, 0xFFFFFFFF);
		}
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (waiting != null && e.isEscape()) {
			waiting = null;
			rebuildWidgets();
			return true;
		}
		return super.keyPressed(e);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(before);
	}
}
