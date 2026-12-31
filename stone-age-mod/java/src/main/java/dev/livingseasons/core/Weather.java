package dev.livingseasons.core;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** What the sky does in each month. Every spell is rolled at random, from dice that suit the time of year. */
public class Weather {
	private static final int DAY = 24000;

	private static final int JULY = 4, AUGUST = 5;

	/** One stretch of weather, in ticks. flurry: a snow shower while it does not freeze. */
	public record Spell(boolean wet, boolean thunder, boolean blizzard, boolean flurry, int length) {
	}

	/**
	 * wet: length of a rainy or snowy spell; dry: of the gap after it. In thousandths of a day, shortest and longest.
	 * Then how often a storm has thunder, how often it is a blizzard, and how often a snow shower while it does not freeze.
	 */
	private record Climate(int wetMin, int wetMax, int dryMin, int dryMax, double thunder, double blizzard, double shower) {
		double share() {
			double wet = wetMin + wetMax;
			return wet / (wet + dryMin + dryMax);
		}
	}

	private static final Climate[] CLIMATE = {
		new Climate(120, 400, 300, 1200, 0.03, 0, 0.4), // March: rain, and snow showers between mild days
		new Climate(300, 900, 200, 700, 0.15, 0, 0), // April: the wettest month
		new Climate(100, 350, 600, 1800, 0.2, 0, 0),
		new Climate(80, 250, 1000, 3000, 0.5, 0, 0),
		new Climate(120, 350, 200, 1200, 0.85, 0, 0), // July: storms in the afternoon
		new Climate(0, 0, 500, 1000, 0, 0, 0), // August: not a drop
		new Climate(150, 450, 1000, 2600, 0.12, 0, 0),
		new Climate(200, 600, 500, 1600, 0.06, 0, 0),
		new Climate(250, 900, 350, 1300, 0.02, 0.1, 0.5), // November: rain, then flurries
		new Climate(300, 1000, 400, 1400, 0, 0.15, 0), // December: steady snow
		new Climate(400, 1100, 300, 1000, 0, 0.5, 0), // January: the worst of it
		new Climate(200, 600, 800, 2400, 0, 0.35, 0), // February: fewer storms, some of them late blizzards
	};

	/** What a year can be like. Winter: 1 = harsh, -1 = mild. Summer: 1 = dry and hot, -1 = cool and rainy. Two years in four are out of the ordinary, each season for itself. */
	public static int mood(boolean winter, long yearNumber, long seed) {
		double h = hash(yearNumber * 86028121 + seed * 31 + (winter ? 3 : 1));
		return h < 0.25 ? -1 : h >= 0.75 ? 1 : 0;
	}

	/** The mood of the season there is now. Spring and fall have none. */
	public static int mood(SeasonClock clock, long yearNumber, long seed) {
		int season = clock.month() / 3;
		return season == 1 || season == 3 ? mood(season == 3, yearNumber, seed) : 0;
	}

	/** The same month in a year like this. August stays dry whatever the year. */
	private static Climate climate(SeasonClock clock, int mood) {
		Climate c = climate(clock);
		if (mood == 0 || c.wetMax == 0) return c;
		boolean winter = clock.month() >= 9;
		double wet = winter ? mood > 0 ? 1.3 : 0.8 : mood > 0 ? 0.7 : 1.5, dry = winter ? mood > 0 ? 0.7 : 1.4 : mood > 0 ? 1.5 : 0.55;
		return new Climate((int) (c.wetMin * wet), (int) (c.wetMax * wet), (int) (c.dryMin * dry), (int) (c.dryMax * dry), c.thunder, Math.min(0.85, c.blizzard * (mood > 0 ? 1.5 : 0.4)), c.shower);
	}

	/** Ticks the clouds gather before a storm, and ticks they take to clear after it. */
	public static final int BUILD = 3600, CLEARING = 900;
	/** The lightest rain there is. */
	private static final float DRIZZLE = 0.25F;

	/** Ticks before the end of a dry spell at which its clouds begin to gather. */
	public static int build(int span) {
		return span > 0 ? Math.min(BUILD, span / 2) : BUILD;
	}

	private static double smooth(double f) {
		f = Math.clamp(f, 0, 1);
		return f * f * (3 - 2 * f);
	}

	/** How hard a storm rains at its worst: every one is different, but thunderstorms pour and blizzards do their worst. */
	public static float peak(Spell spell, RandomSource random) {
		return !spell.wet ? 0 : spell.blizzard ? 1 : spell.thunder ? 0.8F + 0.2F * random.nextFloat() : 0.4F + 0.6F * random.nextFloat();
	}

	/** How hard it rains with this many ticks left of a storm: a drizzle at first, then ever harder, and a drizzle again at the end. Without a span, all of it at once. */
	public static float strength(int span, int left, float peak) {
		if (span <= 0) return 1;
		double at = 1 - left / (double) span;
		return (float) (DRIZZLE + (peak - DRIZZLE) * smooth(Math.min(at / 0.35, (1 - at) / 0.3)));
	}

	/** Thunder and the whiteout of a blizzard come with the worst of a storm only. */
	public static boolean raging(int span, float strength, float peak) {
		return span <= 0 || strength > DRIZZLE + (peak - DRIZZLE) * 0.5F;
	}

	/** How often a day is cloudy although it stays dry. */
	private static final double[] CLOUDY = {0.45, 0.4, 0.3, 0.2, 0.15, 0.05, 0.25, 0.4, 0.55, 0.5, 0.4, 0.4};

	private static double clouds(SeasonClock clock, long day, long seed) {
		double h = hash(day * 49979687 + seed + 23), often = CLOUDY[clock.month()];
		return h < often ? 0.45 + 0.3 * h / often : 0;
	}

	/** How cloudy a dry day is, 0 to 1. It changes around midnight. */
	public static float cloudy(SeasonClock clock, long dayTime, long seed) {
		long day = Math.floorDiv(dayTime + 6000, 24000L);
		return (float) Mth.lerp(smooth((Math.floorMod(dayTime + 6000, 24000L) - 20000) / 4000.0), clouds(clock, day, seed), clouds(clock, day + 1, seed));
	}

	/** How overcast it is while a dry spell comes to its end, or a storm has just gone. */
	public static float gathering(int span, int left, boolean stormComing) {
		double before = stormComing ? smooth(1 - left / (double) build(span)) : 0, after = span > 0 ? smooth(1 - (span - left) / (double) Math.min(CLEARING, span / 2)) : 0;
		return (float) Math.max(before, after);
	}

	/** How many °C warmer or colder than usual it is these days: mostly a little, and now and then a real cold snap or warm spell of a day or more. mood: of this season. */
	public static float chill(SeasonClock clock, int mood, long dayTime, long seed) {
		double d = wave(dayTime / 48000.0 + 1000 + seed % 9973) * 2 - 1, t = 2.5 * d + Math.signum(d) * Math.max(0, Math.abs(d) - 0.45) / 0.55 * 8;
		double at = clock.year() - Math.floor(clock.year()), in = Math.clamp(Math.min(at, 1 - at) / 0.15, 0, 1);
		return (float) (t + in * (clock.month() >= 9 ? mood > 0 ? -6 : mood < 0 ? 4 : 0 : 3 * mood));
	}

	/** From this many °C on, it is a cold snap or a warm spell. */
	public static final float SNAP = 5;

	private static Climate climate(SeasonClock clock) {
		return CLIMATE[parched(clock) ? AUGUST : clock.month()];
	}

	/** True while nothing at all falls from the sky: August and the first days of September. */
	public static boolean parched(SeasonClock clock) {
		return clock.month() == AUGUST || clock.year() >= 2 && clock.year() < 2.05;
	}

	/** Is it a time of year for snow showers on ground that is not frozen? */
	public static boolean showery(SeasonClock clock) {
		return climate(clock).shower > 0;
	}

	/**
	 * What comes after the weather there is now. With fresh set there is no "now": the season was jumped to.
	 * With the time of day given, and not -1, dry spells in July last until some afternoon.
	 */
	public static Spell next(SeasonClock clock, boolean wetNow, boolean fresh, boolean blizzards, long time, RandomSource random) {
		return next(clock, wetNow, fresh, blizzards, time, 0, random);
	}

	/** mood: what this year is like, see {@link #mood}. */
	public static Spell next(SeasonClock clock, boolean wetNow, boolean fresh, boolean blizzards, long time, int mood, RandomSource random) {
		Climate c = climate(clock, mood);
		boolean cold = clock.freezing(66), wet = c.wetMax > 0 && (fresh ? random.nextDouble() < c.share() : !wetNow);
		int min = wet ? c.wetMin : c.dryMin, max = wet ? c.wetMax : c.dryMax;
		int length = (min + random.nextInt(max - min + 1)) * DAY / 1000;
		if (!wet && time >= 0 && clock.month() == JULY) length += (int) Math.floorMod(6500 + random.nextInt(3500) - time - length, (long) DAY);
		boolean flurry = wet && !cold && random.nextDouble() < c.shower;
		return new Spell(wet, wet && !cold && !flurry && random.nextDouble() < c.thunder, wet && cold && blizzards && random.nextDouble() < c.blizzard, flurry, length);
	}

	/** Ticks a sandstorm takes to rise, and to settle again. */
	private static final double RISE = 700, SETTLE = 1000;

	/** How thick the sand flies with this many ticks left of a sandstorm: it rises, comes and goes in gusts, and settles. */
	public static float dust(int left, long time) {
		if (left <= 0 || left > SAND) return 0;
		return (float) (smooth(Math.min((SAND - left) / RISE, left / SETTLE)) * (0.5 + 0.5 * wave(time / 260.0)));
	}

	/** How long hail and a sandstorm last, in ticks. */
	public static final int HAIL = 1600, SAND = 5000;

	/** Three in ten dry spells in July and August are a heat wave. */
	public static boolean heatWave(SeasonClock clock, Spell spell, RandomSource random) {
		return heatWave(clock, spell, 0, random);
	}

	/** Five in ten in a dry summer, one in ten in a rainy one. */
	public static boolean heatWave(SeasonClock clock, Spell spell, int mood, RandomSource random) {
		return !spell.wet && hotMonths(clock) && random.nextInt(10) < 3 + 2 * mood;
	}

	public static boolean hotMonths(SeasonClock clock) {
		return clock.month() == JULY || clock.month() == AUGUST;
	}

	/** Three in ten thunderstorms from April to August bring hail. Ticks until it is over, or 0: it falls during the last {@link #HAIL} of them. */
	public static int hail(SeasonClock clock, Spell spell, RandomSource random) {
		if (!spell.thunder || clock.month() < 1 || clock.month() > AUGUST || random.nextInt(10) >= 3) return 0;
		return HAIL + random.nextInt(Math.max(1, spell.length - HAIL));
	}

	/** One in five changes of the weather stirs up the desert, some time before the next. Counted like {@link #hail}. */
	public static int sandstorm(Spell spell, RandomSource random) {
		return random.nextInt(5) == 0 ? SAND + random.nextInt(Math.max(1, spell.length)) : 0;
	}

	/** Northern lights: on four in ten winter nights. The same answer however often it is asked, on both sides. */
	public static boolean aurora(SeasonClock clock, long dayTime) {
		return clock.freezing(66) && hash(Math.floorDiv(dayTime, 24000L) * 15485863 + 11) < 0.4;
	}

	/** How bright they are at this time of night, 0 to 1. */
	public static float auroraAt(long dayTime) {
		double t = Math.floorMod(dayTime, 24000L);
		return (float) (Math.clamp((t - 13500) / 1500, 0, 1) * (1 - Math.clamp((t - 21000) / 1500, 0, 1)));
	}

	/** Out of a hundred: how much of this month it rains or snows. */
	public static int wetShare(SeasonClock clock) {
		return wetShare(clock, 0);
	}

	public static int wetShare(SeasonClock clock, int mood) {
		return (int) Math.round(climate(clock, mood).share() * 100);
	}

	/** Every other thunderstorm is a severe one. */
	public static boolean severe(RandomSource random) {
		return random.nextBoolean();
	}

	private static final double[] FOGGY = {0.2, 0.3, 0.25, 0.1, 0.08, 0, 0.5, 0.4, 0.3, 0, 0, 0};

	/** How many mornings are foggy: most in early fall, none when it is too dry or too cold. */
	public static double fogChance(SeasonClock clock) {
		return parched(clock) || clock.freezing(66) ? 0 : FOGGY[clock.month()];
	}

	/** How many nights leave a light frost: many in March, the last ones early in May, the first ones in October. In winter the ground is frozen anyway. */
	public static double frostChance(SeasonClock clock) {
		double y = clock.year();
		return y < 0.75 ? 0.6 - 0.6 * y : y > 2.33 && y < 2.9 ? 0.35 + 0.8 * (y - 2.33) : 0;
	}

	public static boolean frostyNight(SeasonClock clock, long morning, long seed) {
		double chance = frostChance(clock);
		// A cold snap brings frost for certain, a warm spell none.
		return clock.chill() > -SNAP ? clock.chill() < SNAP && hash(morning * 130363 + seed + 7) < chance : chance > 0;
	}

	/** How white the grass is at this time of day, 0 to 1: it comes late at night, and the sun has melted it well before noon. */
	public static float rimeAt(long dayTime) {
		double t = Math.floorMod(dayTime + 4000, 24000L);
		return (float) (Math.clamp((t - 1000) / 3000, 0, 1) * (1 - Math.clamp((t - 5500) / 3000, 0, 1)));
	}

	/** Which morning this is, or which one comes next. A new one starts before dawn. */
	public static long morning(long dayTime) {
		return Math.floorDiv(dayTime + 4000, 24000L);
	}

	/** Is it a foggy one? The same answer however often it is asked, so nothing has to be remembered. */
	public static boolean foggy(SeasonClock clock, long morning, long seed) {
		return hash(morning * 104729 + seed) < fogChance(clock);
	}

	/** How thick fog is at this time of day, 0 to 1: it gathers before dawn and the sun has burned it off by the middle of the morning. */
	public static float fogAt(long dayTime) {
		double t = Math.floorMod(dayTime + 4000, 24000L);
		return (float) (Math.clamp((t - 1500) / 2000, 0, 1) * (1 - Math.clamp((t - 5000) / 3000, 0, 1)));
	}

	private static double hump(double y, double at, double wide) {
		return Math.max(0, 1 - (y - at) * (y - at) / (wide * wide));
	}

	private static double hash(long n) {
		n = (n ^ n >>> 30) * 0xbf58476d1ce4e5b9L;
		n = (n ^ n >>> 27) * 0x94d049bb133111ebL;
		return ((n ^ n >>> 31) & 0xFFFFF) / (double) 0x100000;
	}

	private static double wave(double t) {
		long i = (long) Math.floor(t);
		double f = t - i;
		f = f * f * (3 - 2 * f);
		return Mth.lerp(f, hash(i * 7919 + 13), hash((i + 1) * 7919 + 13));
	}

	/** How many tumbleweeds are loose, by month: they are green in spring, dry out over the summer and break off in fall. By spring most have come to rest somewhere. */
	private static final double[] LOOSE = {0.5, 0.25, 0.08, 0.05, 0.1, 0.25, 0.7, 1, 1, 0.85, 0.7, 0.6};
	/** Below this a tumbleweed lies still. */
	public static final double ROLLS = 0.3;

	/** How many tumbleweeds are on their way in dry land, 0 to 1. Only the wind moves them, and rain makes them too heavy. */
	public static double tumbleweeds(SeasonClock clock, double wind, double rain) {
		return LOOSE[clock.month()] * Math.clamp((wind - ROLLS) / 0.35, 0, 1) * (1 - Math.clamp(rain, 0, 1));
	}

	/**
	 * How good the weather is for dust devils, 0 to 1. The sun has to bake the ground until the air over it rises: they come from
	 * the middle of the morning on, most of them early in the afternoon and in summer, under a clear sky. A strong wind tears them apart.
	 */
	public static double dustDevils(SeasonClock clock, long dayTime, double wind, double rain) {
		if (rain > 0 || clock.sandstorm()) return 0;
		double sun = smooth(1 - Math.abs(Math.floorMod(dayTime, 24000L) - 7000) / 3800.0);
		double hot = Math.min(1, (0.08 + 0.92 * hump(clock.year(), 1.6, 1.2)) * (clock.heatWave() ? 1.5 : clock.chill() <= -SNAP ? 0.3 : 1));
		return sun * hot * Math.clamp(1 - clock.cover() / 0.4, 0, 1) * Math.clamp((0.62 - wind) / 0.22, 0, 1);
	}

	/** One gust may come in each stretch of this many ticks. It rises fast and dies down slowly. */
	private static final int GUST = 220, RISES = 25, FALLS = 95;

	/** How strong the gust of this moment is, 0 between two of them. Both sides work it out alike. */
	public static double gust(long time) {
		double most = 0;
		for (long i = Math.floorDiv(time, GUST) - 1; i <= Math.floorDiv(time, GUST); i++) {
			// A third of the time nothing comes, and that is a lull.
			if (hash(i * 6007 + 31) < 0.34) continue;
			double age = time - i * GUST - hash(i * 6007 + 32) * (GUST - RISES), up = age < 0 ? 0 : age < RISES ? age / RISES : Math.max(0, 1 - (age - RISES) / FALLS);
			most = Math.max(most, (0.35 + 0.65 * hash(i * 6007 + 33)) * up * up * (3 - 2 * up));
		}
		return most;
	}

	/** How far the wind has swung from where it blows on the whole, in degrees: slowly back and forth, and it flutters in a gust. */
	public static double swing(long time) {
		return (wave(time / 2600.0 + 5000) - 0.5) * 80 + (wave(time / 420.0 + 9000) - 0.5) * 26 + (wave(time / 24.0 + 70000) - 0.5) * 24 * gust(time);
	}

	/** In miles an hour. */
	public static long mph(double wind) {
		return Math.round(12 * wind + 48 * wind * wind);
	}

	/** How hard it blows, 0 to 1, gusts and all. */
	public static double wind(SeasonClock clock, long time, double rain) {
		double breeze = breeze(clock, time, rain);
		return Math.clamp(breeze * 0.94 + gust(time) * (0.06 + 0.5 * breeze) + (wave(time / 60.0) - 0.5) * 0.08, 0, 1);
	}

	/** The wind between the gusts: windiest in November, stillest in August, stronger in bad weather. Some days are calm and some are not. */
	public static double breeze(SeasonClock clock, long time, double rain) {
		double y = clock.year();
		double season = 0.4 + 0.22 * hump(y, 2.8, 0.7) + 0.06 * hump(y, 0.1, 0.6) - 0.16 * hump(y, 1.7, 0.8);
		double day = Math.clamp((wave(time / 24000.0) - 0.5) * 1.6 + 0.5, 0, 1), calm = wave(time / 1900.0);
		// It picks up ahead of a storm.
		double front = 0.3 * Math.clamp((clock.cover() - 0.75) / 0.25, 0, 1) * (1 - Math.clamp(rain, 0, 1));
		return Math.clamp(front + season * (0.08 + 0.95 * day + 0.5 * calm) + rain * (clock.blizzard() ? 0.6 : clock.severe() ? 0.5 : 0.2), 0, 1);
	}
}
