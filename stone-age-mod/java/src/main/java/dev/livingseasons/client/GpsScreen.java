package dev.livingseasons.client;

import dev.livingseasons.air.Aircraft;
import dev.livingseasons.item.Gps;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** The places on the GPS. At the top one adds them, below one chooses. */
public class GpsScreen extends Screen {
	private static final int WIDE = 310, ROW = 22;
	private EditBox name, x, z;
	private int page;
	private Gps.Pins seen;
	private Component wrong = Component.empty();
	private String[] typed = {"", "", ""};

	public GpsScreen() {
		super(word("title"));
	}

	private static Component word(String key, Object... with) {
		return Component.translatable("living_seasons.gps." + key, with);
	}

	private void tell(int what, int which, String name, int x, int z) {
		ClientPlayNetworking.send(new Gps.Told(what, which, name, x, z));
	}

	private EditBox box(int x, int y, int w, String hint, int most, String was) {
		EditBox b = new EditBox(font, x, y, w, 18, Component.literal(hint));
		b.setMaxLength(most);
		b.setHint(Component.literal(hint).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
		b.setValue(was);
		return addRenderableWidget(b);
	}

	private Button button(Component text, int x, int y, int w, Runnable run) {
		return addRenderableWidget(Button.builder(text, b -> run.run()).bounds(x, y, w, 20).build());
	}

	private int rows() {
		return Math.max(1, (height - 72 - 30) / ROW);
	}

	@Override
	protected void init() {
		seen = Gps.pins(minecraft.player);
		int left = (width - WIDE) / 2, n = seen.all().size(), rows = rows(), pages = Math.max(1, (n + rows - 1) / rows);
		page = Math.min(page, pages - 1);
		name = box(left, 23, 98, word("name").getString(), Gps.LONG, typed[0]);
		button(word("pin"), left + 102, 22, WIDE - 102, () -> {
			tell(Gps.Told.PIN, 0, name.getValue(), 0, 0);
			clear();
		});
		x = box(left, 47, 47, "X", 9, typed[1]);
		z = box(left + 51, 47, 47, "Z", 9, typed[2]);
		button(word("add"), left + 102, 46, WIDE - 102, () -> {
			try {
				int a = Integer.parseInt(x.getValue().strip()), b = Integer.parseInt(z.getValue().strip());
				tell(Gps.Told.ADD, 0, name.getValue(), a, b);
				clear();
			} catch (NumberFormatException e) {
				wrong = word("number");
			}
		});
		boolean pilot = minecraft.player.getVehicle() instanceof Aircraft a && a.getControllingPassenger() == minecraft.player;
		for (int i = page * rows; i < Math.min(n, (page + 1) * rows); i++) {
			int which = i, y = 72 + (i - page * rows) * ROW, right = left + WIDE;
			boolean here = seen.all().get(i).in(minecraft.level);
			button(Component.literal("✕"), right - 20, y, 20, () -> tell(Gps.Told.DELETE, which, "", 0, 0)).setTooltip(net.minecraft.client.gui.components.Tooltip.create(word("delete")));
			Button again = button(Component.literal("✎"), right - 42, y, 20, () -> {
				if (name.getValue().isBlank()) {
					wrong = word("new_name");
					setFocused(name);
					return;
				}
				tell(Gps.Told.RENAME, which, name.getValue(), 0, 0);
				clear();
			});
			again.setTooltip(net.minecraft.client.gui.components.Tooltip.create(word("rename")));
			button(word(pilot ? "fly" : "go"), right - 106, y, 62, () -> {
				tell(pilot ? Gps.Told.FLY : Gps.Told.GO, which, "", 0, 0);
				onClose();
			}).active = here;
		}
		int foot = height - 25;
		if (pages > 1) {
			button(Component.literal("<"), left, foot, 20, () -> turn(-1)).active = page > 0;
			button(Component.literal(">"), left + 24, foot, 20, () -> turn(1)).active = page < pages - 1;
		}
		button(word("stop"), left + 50, foot, 126, () -> {
			tell(Gps.Told.STOP, 0, "", 0, 0);
			onClose();
		}).active = seen.target() != null;
		button(CommonComponents.GUI_DONE, left + 180, foot, WIDE - 180, this::onClose);
	}

	private void clear() {
		typed = new String[] {"", "", ""};
		wrong = Component.empty();
		name.setValue("");
		x.setValue("");
		z.setValue("");
	}

	private void turn(int by) {
		page += by;
		again();
	}

	private void again() {
		typed = new String[] {name.getValue(), x.getValue(), z.getValue()};
		rebuildWidgets();
	}

	@Override
	public void tick() {
		if (minecraft.player != null && !Gps.pins(minecraft.player).equals(seen)) again();
	}

	@Override
	protected void repositionElements() {
		again();
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float partial) {
		super.render(g, mx, my, partial);
		g.drawCenteredString(font, wrong.getString().isEmpty() ? title : wrong, width / 2, 8, wrong.getString().isEmpty() ? 0xFFFFFFFF : 0xFFFF7060);
		int left = (width - WIDE) / 2, rows = rows();
		if (seen.all().isEmpty()) g.drawCenteredString(font, word("none"), width / 2, 84, 0xFFA0A0A0);
		for (int i = page * rows; i < Math.min(seen.all().size(), (page + 1) * rows); i++) {
			Gps.Pin n = seen.all().get(i);
			int y = 72 + (i - page * rows) * ROW;
			boolean here = n.in(minecraft.level);
			var p = minecraft.player;
			g.fill(left, y, left + WIDE - 108, y + 20, i == seen.to() ? 0x8030702C : 0x60000000);
			g.drawString(font, font.plainSubstrByWidth(n.name(), WIDE - 116), left + 4, y + 2, 0xFFFFFFFF);
			String at = n.x() + ", " + n.z();
			g.drawString(font, font.plainSubstrByWidth(here ? Gps.arrow(Gps.way(n.x() + 0.5 - p.getX(), n.z() + 0.5 - p.getZ()), p.getYRot()) + " " + String.format(java.util.Locale.ROOT, "%,d", Math.round(n.far(p))) + "   " + at : at + "  " + n.world().replaceFirst(".*:", ""), WIDE - 116), left + 4, y + 11, here ? 0xFF8FE07A : 0xFF909090);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
