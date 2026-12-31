package dev.livingseasons.pad;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** What every button does, and the settings of the controller. Kept in config/living_seasons_controller.properties. */
public final class PadBinds {
	/** What a button can do. The ones with a dot are keys of the game or of this mod. */
	public static final List<String> ACTIONS = List.of("jump", "sneak", "sprint", "key.attack", "key.use", "key.inventory", "swap", "key.drop", "previous", "next",
		"key.pickItem", "key.togglePerspective", "key.chat", "pause", "key.flintfall.handbook", "key.living_seasons.whistle", "key.living_seasons.backpack", "key.living_seasons.reload", "key.playerlist", "key.advancements");
	private static final String[] NAMES = {"A", "B", "X", "Y", "LB", "RB", "VIEW", "MENU", "LS", "RS", "UP", "RIGHT", "DOWN", "LEFT", "LT", "RT"};
	/** The places everybody knows from playing Minecraft with a controller. */
	private static final String[] USUAL = {"jump", "sneak", "swap", "key.inventory", "previous", "next", "key.flintfall.handbook", "pause", "sprint", "key.pickItem", "key.togglePerspective", "key.chat", "key.drop", "key.living_seasons.whistle", "key.use", "key.attack"};
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("living_seasons_controller.properties");
	private static final String[] now = USUAL.clone();
	private static final Map<String, KeyMapping> keys = new HashMap<>();
	public static double speed = 1;
	public static boolean invert, holdSneak;
	/** Whose buttons are shown: -1 those of the controller itself, or always Xbox, PlayStation or Switch. */
	public static int kind = -1;

	private PadBinds() {
	}

	static {
		load();
	}

	public static String of(int button) {
		return now[button];
	}

	/** Every button that does this. */
	public static List<Integer> buttons(String action) {
		List<Integer> all = new ArrayList<>();
		for (int i = 0; i < now.length; i++) if (now[i].equals(action)) all.add(i);
		return all;
	}

	/** From now on this one button does it. What the button did before moves to the old button, so that nothing gets lost. */
	public static void set(String action, int button) {
		List<Integer> old = buttons(action);
		String was = now[button];
		if (was.equals(action)) return;
		for (int b : old) now[b] = "";
		now[button] = action;
		if (!old.isEmpty()) now[old.getFirst()] = was;
		save();
	}

	public static void reset() {
		System.arraycopy(USUAL, 0, now, 0, now.length);
		save();
	}

	static KeyMapping key(String action) {
		if (keys.isEmpty()) for (KeyMapping k : Minecraft.getInstance().options.keyMappings) keys.put(k.getName(), k);
		return keys.get(action);
	}

	public static Component title(String action) {
		return Component.translatable(action.contains(".") ? action : "living_seasons.pad." + action);
	}

	private static void load() {
		if (!Files.exists(FILE)) return;
		try (var in = Files.newBufferedReader(FILE)) {
			Properties p = new Properties();
			p.load(in);
			for (int i = 0; i < now.length; i++) {
				String a = p.getProperty(NAMES[i], now[i]).trim();
				if (a.isEmpty() || ACTIONS.contains(a)) now[i] = a;
			}
			speed = Math.clamp(Double.parseDouble(p.getProperty("speed", "1")), 0.25, 3);
			invert = Boolean.parseBoolean(p.getProperty("invert"));
			holdSneak = Boolean.parseBoolean(p.getProperty("hold_sneak"));
			kind = Math.clamp(Integer.parseInt(p.getProperty("kind", "-1")), -1, 2);
		} catch (Exception e) {
			Pad.LOG.warn("The controller settings could not be read", e);
		}
	}

	static void save() {
		Properties p = new Properties();
		for (int i = 0; i < now.length; i++) p.setProperty(NAMES[i], now[i]);
		p.setProperty("speed", "" + speed);
		p.setProperty("invert", "" + invert);
		p.setProperty("hold_sneak", "" + holdSneak);
		p.setProperty("kind", "" + kind);
		try {
			Files.createDirectories(FILE.getParent());
			try (var out = Files.newBufferedWriter(FILE)) {
				p.store(out, "Stone Age Mod, controller. Actions: " + String.join(" ", ACTIONS));
			}
		} catch (Exception e) {
			Pad.LOG.warn("The controller settings could not be saved", e);
		}
	}
}
