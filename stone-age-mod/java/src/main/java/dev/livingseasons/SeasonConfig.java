package dev.livingseasons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** config/living_seasons.json */
public class SeasonConfig {
	/** Minecraft days in a year. A Minecraft day is 20 real minutes, so 365 is about 5 real days. 26280 follows the real-life calendar. */
	public double daysPerYear = 365;
	/** Keep the calendar moving on the real clock while nobody is playing. */
	public boolean timePassesWhileAway = true;
	/** Where a brand new world starts: 0 spring, 1 summer, 2 fall, 3 winter. 0.7 = early May: by then the highest hills are green too, and winter is far off. */
	public double startYear = 0.7;
	/** A brand new world is played as the Stone Age, where everything is on. Without this it is Normal, with what this file says. Worlds that exist already stay as they are. */
	public boolean newWorldsStartInStoneAge = true;
	/** Fields freeze in winter: nothing grows, and snow kills crops. */
	public boolean noWinterFarming = true;
	/** Food goes bad with the time played. */
	public boolean foodSpoils = true;
	/** Getting through the winter: the cold outside, firewood, scarce animals. 0 = off, 1 = easy, 2 = normal, 3 = hard. */
	public int winterSurvival = 2;
	/** Every animal has its own months for young. */
	public boolean breedingSeasons = true;
	public boolean leavesFall = true;
	/** Cutting through the foot of a tree brings all of it down. */
	public boolean treesFall = true;
	public boolean roofsCollapse = true;
	public boolean avalanches = true;
	public boolean blizzards = true;
	public boolean floods = true;
	/** Ice that gathers in high valleys, advances in winter and retreats in summer. */
	public boolean glaciers = true;
	/** Sand that the wind heaps up in deserts and moves along. */
	public boolean dunes = true;
	public boolean wildfires = true;
	/** Half of all thunderstorms: strong wind and lightning all around. */
	public boolean severeStorms = true;
	/** Four in ten severe storms bring one, far away. */
	public boolean tornadoes = true;
	/** Fog that gathers before dawn in low land and over water, mostly in spring and fall. */
	public boolean foggyMornings = true;
	/** Air rises over lava and fire and lifts an elytra. */
	public boolean hotAir = true;
	/** A campfire fills a room with smoke that has no way out. */
	public boolean smoke = true;
	/** Everybody who walks through snow leaves a trail. */
	public boolean footprints = true;
	/** A nuke digs a crater and scorches the land around it. Without this it only hurts, and leaves radiation. */
	public boolean nukesBreakLand = true;
	/** Dire wolves, sabertooths and cave bears. */
	public boolean predators = true;
	/** More of them after dark, and night stalkers. */
	public boolean darkNights = true;
	/** One giant beast every season. */
	public boolean seasonBosses = true;
	/** People who went mad in the woods make camp and raid homes at night. */
	public boolean feralPeople = true;
	/** Cuts bleed, legs break, dirt gets into wounds and the cold bites. */
	public boolean wounds = true;
	/** Storms that bring the rusty machines of old out of the ground. */
	public boolean rustStorms = true;
	/** Fields run dry of what a crop eats. */
	public boolean soil = true;
	/** Eating a bit of everything makes hearts. */
	public boolean diet = true;
	/** Deep places, rifts and rust storms wear on the mind. */
	public boolean steadiness = true;
	/** Tears in the night that let machines through. */
	public boolean rifts = true;
	/** Every crop has its own months. Outside them it grows at a quarter of the pace. */
	public boolean cropSeasons = true;
	/** The sun of late summer wears you out. */
	public boolean summerHeat = true;
	/** Something good in every season: flowers, rainbows, fireflies, more fish, richer harvests, mushrooms and northern lights. */
	public boolean seasonGifts = true;
	/** Now and then the wind fills the desert with sand. */
	public boolean sandstorms = true;
	/** Some thunderstorms bring hail. */
	public boolean hail = true;
	/** Small whirlwinds over bare ground on hot, clear days. They harm nothing. */
	public boolean dustDevils = true;
	/** Dry bushes that the wind rolls through dry land, most of them in fall. */
	public boolean tumbleweeds = true;
	/** Strong gusts push whoever walks, flies or sails, and carry arrows and dropped things off. */
	public boolean windPushes = true;
	/** How many chunks away the land has seasons. Only land the game shows (its render distance) can have them. */
	public int seasonDistance = 32;
	/** Average number of dry-lightning strikes near each player during a summer drought. 0 disables them. */
	public double droughtLightningPerSummer = 1.5;
	/** Fraction of melted layers that runs off as water instead of soaking into the ground. */
	public double meltwaterRunoff = 0.3;

	/** This world is played as Normal: everything can be chosen. Otherwise it is played as the Stone Age, where everything is on. Kept with the world, not in the file. */
	public transient boolean normal;

	private static final Gson GSON = new Gson();

	/** What counts right now. */
	public static SeasonConfig INSTANCE = new SeasonConfig();
	/** What the file says. */
	private static SeasonConfig file = new SeasonConfig();
	/** What was chosen in this world, which waits while it is played as the Stone Age. */
	private static SeasonConfig choices = new SeasonConfig();

	/** The way this world is played, with what was chosen for Normal. */
	public static void play(boolean normal, String chosen) {
		choices = parse(chosen);
		play(normal);
	}

	public static void play(boolean normal) {
		SeasonConfig c = normal ? choices.copy() : new SeasonConfig();
		c.share(file);
		c.normal = normal;
		INSTANCE = c;
	}

	/** Changes a setting. As the Stone Age only those count that make nothing easier. */
	public static void edit(Consumer<SeasonConfig> how) {
		SeasonConfig c = INSTANCE.copy();
		how.accept(c);
		file.share(c);
		file.save();
		if (INSTANCE.normal) choices = c;
		play(INSTANCE.normal);
	}

	/** Makes the choices of this world those of the file: on a server the file is where they are looked up. */
	public static void intoFile() {
		SeasonConfig c = choices.copy();
		c.share(file);
		file = c;
		file.save();
	}

	public static String choices() {
		return GSON.toJson(choices);
	}

	public static String fromFile() {
		return GSON.toJson(file);
	}

	/** The world is closed. */
	public static void leave() {
		INSTANCE = file.copy();
	}

	/** Normal starts out as the game without the mod: nothing that hurts people, breaks things or changes a rule of the game. */
	public static String calm() {
		SeasonConfig c = file.copy();
		c.winterSurvival = 0;
		c.wounds = c.seasonBosses = c.feralPeople = c.rustStorms = c.soil = c.diet = c.steadiness = c.rifts = false;
		c.noWinterFarming = c.foodSpoils = c.breedingSeasons = c.roofsCollapse = c.avalanches = c.blizzards = c.floods = c.glaciers = c.dunes = c.wildfires = c.severeStorms = c.tornadoes = c.hotAir = c.smoke = c.predators = c.darkNights = false;
		c.cropSeasons = c.summerHeat = c.sandstorms = c.hail = false;
		return GSON.toJson(c);
	}

	/** What was chosen before there were animals that hunt says nothing about them. They do not come unasked. */
	private static SeasonConfig parse(String json) {
		SeasonConfig c = GSON.fromJson(json, SeasonConfig.class);
		if (c != null && !json.contains("\"predators\"")) c.predators = c.darkNights = false;
		if (c != null && !json.contains("\"seasonBosses\"")) c.seasonBosses = false;
		if (c != null && !json.contains("\"feralPeople\"")) c.feralPeople = false;
		if (c != null && !json.contains("\"wounds\"")) c.wounds = false;
		if (c != null && !json.contains("\"rustStorms\"")) c.rustStorms = c.soil = c.diet = c.steadiness = c.rifts = false;
		if (c != null && !json.contains("\"cropSeasons\"")) c.cropSeasons = c.summerHeat = c.sandstorms = c.hail = false;
		return c;
	}

	private SeasonConfig copy() {
		return GSON.fromJson(GSON.toJson(this), SeasonConfig.class);
	}

	/** Takes over what is the same however a world is played. */
	private void share(SeasonConfig from) {
		daysPerYear = from.daysPerYear;
		timePassesWhileAway = from.timePassesWhileAway;
		startYear = from.startYear;
		newWorldsStartInStoneAge = from.newWorldsStartInStoneAge;
		seasonDistance = from.seasonDistance;
		droughtLightningPerSummer = from.droughtLightningPerSummer;
		meltwaterRunoff = from.meltwaterRunoff;
	}

	public void save() {
		try {
			Files.writeString(FabricLoader.getInstance().getConfigDir().resolve("living_seasons.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this));
		} catch (Exception e) {
			LivingSeasons.LOG.warn("Could not save settings", e);
		}
	}

	public static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("living_seasons.json");
		SeasonConfig read = read(file);
		INSTANCE = read != null ? read : new SeasonConfig();
		// A file that could not be read stays as it is, so that it can be corrected on the spot.
		if (read != null) INSTANCE.save();
		SeasonConfig.file = INSTANCE.copy();
	}

	/** What a settings file says, or null if it makes no sense. That one is copied first, because the next change of a setting writes over it. */
	public static SeasonConfig read(Path file) {
		SeasonConfig c = null;
		try {
			if (Files.exists(file)) c = parse(Files.readString(file));
		} catch (Exception e) {
			LivingSeasons.LOG.warn("Could not read {}, using defaults", file, e);
			keep(file);
			return null;
		}
		if (c == null) c = new SeasonConfig();
		// New worlds used to start in late August, and older settings files still say so.
		if (c.startYear == 1.9) c.startYear = new SeasonConfig().startYear;
		if (!(c.daysPerYear >= 1)) c.daysPerYear = 1;
		c.seasonDistance = Math.clamp(c.seasonDistance, 4, 32);
		return c;
	}

	/** Copies a broken settings file to the first free name next to it, unless the same one was kept before. */
	private static void keep(Path file) {
		try {
			for (int i = 1; ; i++) {
				Path copy = file.resolveSibling(file.getFileName() + ".broken" + (i == 1 ? "" : "-" + i));
				if (!Files.exists(copy)) {
					Files.copy(file, copy);
					LivingSeasons.LOG.warn("Your settings were kept in {}", copy);
					return;
				}
				if (Files.mismatch(file, copy) < 0) return;
			}
		} catch (Exception e) {
			LivingSeasons.LOG.warn("Could not keep a copy of {}", file, e);
		}
	}
}
