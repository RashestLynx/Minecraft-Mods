package dev.livingseasons.pad;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.livingseasons.gun.Gun;
import dev.livingseasons.pad.mixin.KeyClicks;
import dev.livingseasons.pad.mixin.PadMouse;
import dev.livingseasons.pad.mixin.ScreenPlace;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;

/** Playing with an Xbox, PlayStation or Switch controller. The buttons press the keys of the game, so everything that has a key works. */
public final class Pad {
	/** Buttons by place, with the names of an Xbox controller. */
	public static final int A = 0, B = 1, X = 2, Y = 3, LB = 4, RB = 5, VIEW = 6, MENU = 7, LS = 8, RS = 9, UP = 10, RIGHT = 11, DOWN = 12, LEFT = 13, LT = 14, RT = 15, COUNT = 16;
	private static final int[] GLFW_BUTTON = {0, 1, 2, 3, 4, 5, 6, 7, 9, 10, 11, 12, 13, 14};
	private static final String[][] NAMES = {
		{"A", "B", "X", "Y", "LB", "RB", "View", "Menu", "LS", "RS", "D-pad up", "D-pad right", "D-pad down", "D-pad left", "LT", "RT"},
		{"Cross", "Circle", "Square", "Triangle", "L1", "R1", "Create", "Options", "L3", "R3", "D-pad up", "D-pad right", "D-pad down", "D-pad left", "L2", "R2"},
		{"A", "B", "Y", "X", "L", "R", "-", "+", "LS", "RS", "D-pad up", "D-pad right", "D-pad down", "D-pad left", "ZL", "ZR"}};
	/** The kinds of controllers, in the order of the names and the pictures. */
	public static final int XBOX = 0, PLAYSTATION = 1, SWITCH = 2;
	private static final Identifier PICTURES = Identifier.fromNamespaceAndPath("living_seasons_controller", "textures/gui/buttons.png");
	private static final int[] PICTURE = {0, 1, 2, 3, -1, -1, 4, 5, -1, -1, 6, 7, 8, 9, -1, -1};
	static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("living_seasons");
	static final KeyEvent ESC = new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0);

	/** What a controller tells: which buttons are down, and the two sticks, right and down positive. */
	public static final class State {
		public final boolean[] down = new boolean[COUNT];
		public float lx, ly, rx, ry;

		void clear() {
			Arrays.fill(down, false);
			lx = ly = rx = ry = 0;
		}
	}

	/** Fills in the state. False if there is no controller. The test puts its own here. */
	public interface Source {
		boolean read(State into);
	}

	public static Source source = Pad::glfw;

	private static final State now = new State();
	private static final boolean[] latch = new boolean[COUNT], down = new boolean[COUNT], before = new boolean[COUNT], mute = new boolean[COUNT];
	private static final int[] held = new int[COUNT];
	private static final Map<KeyMapping, Boolean> keys = new HashMap<>();
	private static GLFWGamepadState raw, other;
	private static int joystick = -1, style, clicked = -1;
	private static double nextLook;
	private static long last;
	private static boolean there, active, moving, sneak, fresh, off;
	private static Screen shown;

	private Pad() {
	}

	public static void register() {
		for (String other : List.of("controlify", "fighterpad", "midnightcontrols", "controllable", "dbcport")) if (FabricLoader.getInstance().isModLoaded(other)) {
			Pad.LOG.info("The controller is left to {}", other);
			off = true;
			return;
		}
		ClientTickEvents.START_CLIENT_TICK.register(Pad::tick);
		ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
			ScreenEvents.afterRender(s).register((screen, g, x, y, delta) -> draw(screen, g));
			if (s instanceof ControlsScreen) Screens.getButtons(s).add(Button.builder(Component.translatable("living_seasons.pad.open"), b -> mc.setScreen(new PadScreen(s))).bounds(w - 106, 6, 100, 20).build());
		});
	}

	/** The controller was used last, not mouse or keyboard. */
	public static boolean active() {
		return active && there;
	}

	/** The world gets the buttons, not a menu. */
	public static boolean plays() {
		return there && !off && shown == null && Minecraft.getInstance().screen == null;
	}

	public static void mouseMoved() {
		if (!moving) active = false;
	}

	public static String name(int button) {
		return NAMES[style()][button];
	}

	/** The kind of the controller in use, or the one that was chosen in the settings. */
	public static int style() {
		return PadBinds.kind < 0 ? style : PadBinds.kind;
	}

	/** By the number of its maker, which every controller carries, or else by its name. A program between the two (Steam, DS4Windows) can make any controller look like Xbox. */
	public static int kind(String guid, String name) {
		String g = String.valueOf(guid).toLowerCase(Locale.ROOT), n = String.valueOf(name).toLowerCase(Locale.ROOT);
		String maker = g.length() == 32 ? g.substring(8, 12) : "";
		if (maker.equals("4c05")) return PLAYSTATION;
		if (maker.equals("7e05")) return SWITCH;
		if (maker.equals("5e04")) return XBOX;
		for (String s : List.of("playstation", "dualsense", "dualshock", "ps3", "ps4", "ps5")) if (n.contains(s)) return PLAYSTATION;
		for (String s : List.of("nintendo", "switch", "joy-con", "nso ")) if (n.contains(s)) return SWITCH;
		return XBOX;
	}

	/** A controller of this kind was picked up. */
	public static void found(int kind) {
		style = kind;
	}

	// ---------------------------------------------------------------- reading it, every frame

	private static boolean glfw(State s) {
		if (raw == null) {
			raw = GLFWGamepadState.create();
			other = GLFWGamepadState.create();
		}
		double t = GLFW.glfwGetTime();
		if (t >= nextLook) {
			// None yet, or one of several: the one whose button is pressed.
			nextLook = t + (joystick < 0 ? 1 : 0.1);
			int next = joystick;
			for (int i = GLFW.GLFW_JOYSTICK_1; i <= GLFW.GLFW_JOYSTICK_LAST; i++) if (i != joystick && GLFW.glfwJoystickIsGamepad(i) && (next < 0 || pressed(i))) next = i;
			if (next != joystick) {
				joystick = next;
				String n = GLFW.glfwGetGamepadName(next), g = GLFW.glfwGetJoystickGUID(next);
				found(kind(g, n));
				Pad.LOG.info("Controller: {} ({}), buttons of {}", n, g, List.of("Xbox", "PlayStation", "Switch").get(style));
			}
		}
		if (joystick < 0) return false;
		if (!GLFW.glfwGetGamepadState(joystick, raw)) {
			joystick = -1;
			return false;
		}
		// It is heard even while another window is in front.
		if (!Minecraft.getInstance().isWindowActive()) {
			s.clear();
			return true;
		}
		for (int i = 0; i < GLFW_BUTTON.length; i++) s.down[i] = raw.buttons(GLFW_BUTTON[i]) == GLFW.GLFW_PRESS;
		s.down[LT] = raw.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER) > -0.3F;
		s.down[RT] = raw.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER) > -0.3F;
		s.lx = raw.axes(0);
		s.ly = raw.axes(1);
		s.rx = raw.axes(2);
		s.ry = raw.axes(3);
		return true;
	}

	private static boolean pressed(int pad) {
		if (!GLFW.glfwGetGamepadState(pad, other)) return false;
		for (int b : GLFW_BUTTON) if (other.buttons(b) == GLFW.GLFW_PRESS) return true;
		return false;
	}

	/** A stick is never quite in the middle. */
	private static float free(float x, float y) {
		float n = (float) Math.hypot(x, y), dead = 0.18F;
		return n < dead ? 0 : Math.min(1, (n - dead) / (0.95F - dead)) / n;
	}

	public static void frame(Minecraft mc) {
		if (off) return;
		long t = System.nanoTime();
		float dt = Math.min(0.1F, (t - last) / 1e9F);
		last = t;
		boolean was = there;
		there = source.read(now);
		if (!there) {
			if (was) {
				now.clear();
				Arrays.fill(latch, false);
				letGo();
			}
			return;
		}
		if (style() == SWITCH) {
			// There A is on the right and B below.
			boolean below = now.down[A];
			now.down[A] = now.down[B];
			now.down[B] = below;
		}
		float k = free(now.lx, now.ly);
		now.lx *= k;
		now.ly *= k;
		k = free(now.rx, now.ry);
		now.rx *= k;
		now.ry *= k;
		boolean any = now.lx != 0 || now.ly != 0 || now.rx != 0 || now.ry != 0;
		for (int i = 0; i < COUNT; i++) if (now.down[i]) any = latch[i] = true;
		if (any) {
			active = true;
			mc.getFramerateLimitTracker().onInputReceived();
		}
		if (mc.getOverlay() != null) return;
		if (mc.screen == null) {
			double r = Math.hypot(now.rx, now.ry);
			if (mc.player == null || mc.isPaused() || r == 0) return;
			double v = Math.pow(r, 0.8) * 1250 * PadBinds.speed * dt * (mc.player.isScoping() ? 0.3 : 1);
			mc.player.turn(now.rx * v, now.ry * v * 0.75 * (PadBinds.invert ? -1 : 1));
		} else if ((now.lx != 0 || now.ly != 0) && !PadKeyboard.open) {
			double v = Math.hypot(now.lx, now.ly) * mc.getWindow().getScreenHeight() * 1.1 * dt;
			point(mc, mc.mouseHandler.xpos() + now.lx * v, mc.mouseHandler.ypos() + now.ly * v);
		}
	}

	private static PadMouse mouse(Minecraft mc) {
		return (PadMouse) mc.mouseHandler;
	}

	private static void point(Minecraft mc, double x, double y) {
		Window w = mc.getWindow();
		moving = true;
		mouse(mc).livingSeasons$move(w.handle(), Math.clamp(x, 0, w.getScreenWidth() - 1), Math.clamp(y, 0, w.getScreenHeight() - 1));
		moving = false;
	}

	private static void pointAt(Minecraft mc, int[] gui) {
		Window w = mc.getWindow();
		point(mc, gui[0] * (double) w.getScreenWidth() / w.getGuiScaledWidth(), gui[1] * (double) w.getScreenHeight() / w.getGuiScaledHeight());
	}

	// ---------------------------------------------------------------- what the buttons do, every tick

	static boolean hit(int b) {
		return down[b] && !before[b];
	}

	/** Pressed now, and again and again while held. */
	static boolean step(int b) {
		return hit(b) || down[b] && held[b] > 7 && held[b] % 2 == 0;
	}

	private static void tick(Minecraft mc) {
		Screen s = mc.screen;
		for (int i = 0; i < COUNT; i++) {
			before[i] = down[i];
			boolean b = there && (now.down[i] || latch[i]);
			latch[i] = false;
			if (!b) mute[i] = false;
			down[i] = b && !mute[i];
			held[i] = down[i] ? held[i] + 1 : 0;
		}
		if (s != shown) {
			// Whatever is still pressed belonged to the last screen.
			shown = s;
			fresh = true;
			clicked = -1;
			PadKeyboard.open = false;
			for (int i = 0; i < COUNT; i++) if (down[i]) {
				mute[i] = true;
				down[i] = false;
			}
			if (s != null) letGo();
		}
		if (!there || mc.getOverlay() != null) return;
		if (s != null) menu(mc, s);
		else if (mc.player != null && mc.player.isAlive()) world(mc, mc.player);
		else letGo();
	}

	private static void letGo() {
		for (var e : keys.entrySet()) if (e.getValue()) {
			e.getKey().setDown(false);
			e.setValue(false);
		}
		sneak = false;
	}

	private static void tap(KeyMapping k) {
		KeyClicks c = (KeyClicks) k;
		c.livingSeasons$clicks(c.livingSeasons$clicks() + 1);
	}

	private static void hold(KeyMapping k, boolean on) {
		boolean was = keys.getOrDefault(k, false);
		if (on && !was) tap(k);
		if (on && (!was || !k.isDown() && !(k instanceof ToggleKeyMapping))) k.setDown(true);
		else if (!on && was) k.setDown(false);
		keys.put(k, on);
	}

	/** Then the button for sneaking goes down or gets off, and is held like a key. */
	private static boolean aloft(LocalPlayer p) {
		return p.getAbilities().flying || p.isPassenger();
	}

	private static void world(Minecraft mc, LocalPlayer p) {
		Map<KeyMapping, Boolean> want = new HashMap<>();
		for (int i = 0; i < COUNT; i++) {
			String a = PadBinds.of(i);
			switch (a) {
				case "", "sprint" -> {
				}
				// The parachute listens to the key itself.
				case "jump" -> want.merge(mc.options.keyJump, down[i], Boolean::logicalOr);
				case "sneak" -> {
					if (hit(i) && !aloft(p)) sneak = !sneak;
				}
				case "previous", "next" -> {
					if (step(i)) p.getInventory().setSelectedSlot((p.getInventory().getSelectedSlot() + (a.equals("next") ? 1 : 8)) % 9);
				}
				case "swap" -> {
					if (hit(i)) tap(p.getMainHandItem().getItem() instanceof Gun ? PadBinds.key("key.living_seasons.reload") : mc.options.keySwapOffhand);
				}
				case "pause" -> {
					if (hit(i)) {
						mc.pauseGame(false);
						return;
					}
				}
				case "key.drop" -> {
					if (step(i)) tap(mc.options.keyDrop);
				}
				default -> {
					KeyMapping k = PadBinds.key(a);
					if (k != null) want.merge(k, down[i], Boolean::logicalOr);
				}
			}
		}
		for (KeyMapping k : List.copyOf(keys.keySet())) if (!want.containsKey(k)) hold(k, false);
		want.forEach(Pad::hold);
		if (aloft(p) || PadBinds.holdSneak) sneak = false;
	}

	public static boolean holds(String action) {
		for (int i = 0; i < COUNT; i++) if (down[i] && PadBinds.of(i).equals(action)) return true;
		return false;
	}

	public static boolean sneaks(LocalPlayer p) {
		return sneak || (PadBinds.holdSneak || aloft(p)) && holds("sneak");
	}

	public static float forward() {
		return -now.ly;
	}

	public static float left() {
		return -now.lx;
	}

	static float stickX() {
		return now.lx;
	}

	static float stickY() {
		return now.ly;
	}

	// ---------------------------------------------------------------- menus

	private static void menu(Minecraft mc, Screen s) {
		long w = mc.getWindow().handle();
		if (s instanceof PadScreen p && p.waits()) {
			for (int i = 0; i < COUNT; i++) if (hit(i)) {
				p.take(i);
				mute[i] = true;
				return;
			}
			return;
		}
		if (fresh && active) {
			fresh = false;
			int[] c = nearest(s, s.width / 2, s.height / 2, 0, 0);
			if (c != null) pointAt(mc, c);
			if (s instanceof ChatScreen || s instanceof AbstractSignEditScreen) PadKeyboard.open = true;
		}
		if (PadKeyboard.open) {
			PadKeyboard.tick(s);
			return;
		}
		if (clicked >= 0) {
			if (down[clicked]) return;
			int c = clicked;
			clicked = -1;
			mouse(mc).livingSeasons$button(w, click(c), InputConstants.RELEASE);
			if (mc.screen == s && c == A && focus(s) instanceof EditBox) PadKeyboard.open = true;
			return;
		}
		for (int b : new int[] {A, X, Y}) if (hit(b)) {
			clicked = b;
			mouse(mc).livingSeasons$button(w, click(b), InputConstants.PRESS);
			return;
		}
		if (hit(B) || hit(MENU)) {
			s.keyPressed(ESC);
			return;
		}
		if (hit(LS)) {
			PadKeyboard.open = true;
			return;
		}
		for (int b = UP; b <= LEFT; b++) if (step(b)) {
			int dx = b == LEFT ? -1 : b == RIGHT ? 1 : 0, dy = b == UP ? -1 : b == DOWN ? 1 : 0;
			int[] c = nearest(s, (int) mc.mouseHandler.getScaledXPos(mc.getWindow()), (int) mc.mouseHandler.getScaledYPos(mc.getWindow()), dx, dy);
			if (c != null) pointAt(mc, c);
			else if (dy != 0) mouse(mc).livingSeasons$scroll(w, 0, -dy);
		}
		if (Math.abs(now.ry) > 0.2F) mouse(mc).livingSeasons$scroll(w, 0, -now.ry * 0.7);
		if (step(LB)) mouse(mc).livingSeasons$scroll(w, 0, 3);
		if (step(RB)) mouse(mc).livingSeasons$scroll(w, 0, -3);
	}

	/** X is the right mouse button, Y moves a whole stack. */
	private static MouseButtonInfo click(int b) {
		return new MouseButtonInfo(b == X ? InputConstants.MOUSE_BUTTON_RIGHT : InputConstants.MOUSE_BUTTON_LEFT, b == Y ? InputConstants.MOD_SHIFT : 0);
	}

	private static GuiEventListener focus(Screen s) {
		GuiEventListener f = s;
		while (f instanceof ContainerEventHandler c && c.getFocused() != null) f = c.getFocused();
		return f;
	}

	/** The middle of the closest thing to click in a direction (0, 0: anywhere). */
	private static int[] nearest(Screen s, int x, int y, int dx, int dy) {
		int[] best = null;
		double least = Double.MAX_VALUE;
		for (int[] c : things(s)) {
			double a = c[0] - x, b = c[1] - y, along = a * dx + b * dy, far = Math.hypot(a, b);
			if (dx != 0 || dy != 0) {
				if (along < 3) continue;
				// A wide button above or below counts as straight ahead.
				far = along + 2.5 * Math.max(0, Math.abs(a * dy) + Math.abs(b * dx) - (dy != 0 ? c[2] : c[3]) / 2.0 + 1);
			}
			if (far < least) {
				least = far;
				best = c;
			}
		}
		return best;
	}

	private static List<int[]> things(Screen s) {
		List<int[]> all = new ArrayList<>();
		collect(s, all, s.width, s.height, 0);
		if (s instanceof AbstractContainerScreen<?> c) {
			ScreenPlace at = (ScreenPlace) c;
			for (Slot o : c.getMenu().slots) if (o.isActive()) all.add(new int[] {at.livingSeasons$left() + o.x + 8, at.livingSeasons$top() + o.y + 8, 16, 16});
		}
		return all;
	}

	private static void collect(ContainerEventHandler from, List<int[]> out, int w, int h, int deep) {
		for (GuiEventListener e : from.children()) {
			if (e instanceof AbstractWidget a && !a.isActive()) continue;
			if (e instanceof ContainerEventHandler c && !c.children().isEmpty() && deep < 6) {
				collect(c, out, w, h, deep + 1);
				if (!(e instanceof ObjectSelectionList.Entry<?>)) continue;
			}
			var r = e.getRectangle();
			int x = r.left() + r.width() / 2, y = r.top() + r.height() / 2;
			if (r.width() > 2 && r.height() > 2 && x >= 0 && y >= 0 && x < w && y < h) out.add(new int[] {x, y, r.width(), r.height()});
		}
	}

	// ---------------------------------------------------------------- drawing

	/** Over every menu: the pointer, the keyboard and what the buttons do. */
	private static void draw(Screen s, GuiGraphics g) {
		if (!active()) return;
		g.nextStratum();
		if (PadKeyboard.open) {
			PadKeyboard.draw(s, g);
			return;
		}
		boolean bag = s instanceof AbstractContainerScreen<?>;
		for (int y : new int[] {s.height - 15, 0}) if (clear(s, y)) {
			if (bag) hints(g, 4, y + 3, A, "take", X, "half", Y, "quick", B, "close");
			else hints(g, 4, y + 3, A, "select", B, "back", LS, "keyboard");
			break;
		}
		Minecraft mc = Minecraft.getInstance();
		int x = (int) mc.mouseHandler.getScaledXPos(mc.getWindow()), y = (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
		for (int i = 0; i < 11; i++) g.fill(x - 1, y + i - 1, x + (i < 8 ? i : 11 - i) + 2, y + i + 2, 0xFF101010);
		for (int i = 0; i < 11; i++) g.fill(x, y + i, x + Math.max(1, i < 8 ? i : 10 - i), y + i + 1, 0xFFFFFFFF);
	}

	/** No button lies where the line of hints would be. */
	private static boolean clear(Screen s, int y) {
		for (int[] c : things(s)) if (c[0] - c[2] / 2 < 200 && c[1] + c[3] / 2 > y && c[1] - c[3] / 2 < y + 15) return false;
		return true;
	}

	/** How wide the picture of a button is. */
	static int width(int button) {
		return PICTURE[button] >= 0 ? 13 : Minecraft.getInstance().font.width(name(button)) + 5;
	}

	/** Draws a button as it looks on this kind of controller, 13 high, and tells how wide it is. */
	static int picture(GuiGraphics g, int button, int x, int y) {
		int w = width(button);
		if (PICTURE[button] >= 0) g.blit(RenderPipelines.GUI_TEXTURED, PICTURES, x, y, PICTURE[button] * 13F, style() * 13F, 13, 13, 156, 39);
		else {
			g.fill(x + 1, y, x + w - 1, y + 13, 0xFF7A808C);
			g.fill(x, y + 1, x + w, y + 12, 0xFF7A808C);
			g.fill(x + 1, y + 1, x + w - 1, y + 12, 0xFF33373F);
			g.drawString(Minecraft.getInstance().font, name(button), x + 3, y + 3, 0xFFFFFFFF, false);
		}
		return w;
	}

	/** Buttons and what they do, in turns. */
	static void hints(GuiGraphics g, int x, int y, Object... parts) {
		var f = Minecraft.getInstance().font;
		int w = 0;
		String[] t = new String[parts.length];
		for (int i = 0; i < t.length; i++) {
			t[i] = parts[i] instanceof Integer ? "" : Component.translatable("living_seasons.pad.hint." + parts[i]).getString();
			w += (parts[i] instanceof Integer b ? width(b) : f.width(t[i])) + (i % 2 == 0 ? 3 : 9);
		}
		g.fill(x - 3, y - 3, x + w - 5, y + 12, 0xB0000000);
		for (int i = 0; i < t.length; i++) {
			if (parts[i] instanceof Integer b) x += picture(g, b, x, y - 2);
			else g.drawString(f, t[i], x, y, 0xFFFFFFFF);
			x += f.width(t[i]) + (i % 2 == 0 ? 3 : 9);
		}
	}
}
