package dev.livingseasons.core;

/** How warm it feels outside, in °C. Only for reading: what freezes and what melts is up to {@link SeasonClock}, and this always agrees with it. */
public class Thermometer {
	/** Every eighth of a year, starting on the first day of spring, down in the valley. */
	private static final double[] YEAR = {2, 11, 18, 24, 17, 8, -2, -10, -1};

	/**
	 * @param snowy it snows here all year
	 * @param rain  0 to 1
	 */
	public static double outside(SeasonClock clock, double y, boolean snowy, long dayTime, double rain) {
		double at = clock.localYear(y) * 2;
		int i = Math.min(7, (int) at);
		double t = YEAR[i] + (YEAR[i + 1] - YEAR[i]) * (at - i);
		// Warmest early in the afternoon, coldest before dawn.
		t += 4 * Math.cos((Math.floorMod(dayTime, 24000L) - 8000) / 24000.0 * 2 * Math.PI) - 3 * rain;
		t += clock.chill();
		if (clock.heatWave()) t += 8;
		if (clock.freezing(y)) return Math.min(-1, dev.flintfall.Wilds.thawed ? t + 7 : t) - (clock.blizzard() ? 8 * rain : 0);
		if (snowy) return Math.min(-2, t - 14);
		return clock.rime() > 0.2 ? Math.min(0, t) : Math.max(1, t);
	}

	/** Where there are no seasons: deserts burn by day and are cold at night, jungles hardly change. */
	public static double seasonless(SeasonClock clock, float biome, boolean dry, long dayTime) {
		double day = Math.cos((Math.floorMod(dayTime, 24000L) - 8000) / 24000.0 * 2 * Math.PI);
		return (dry ? 14 + 7 * biome + 12 * day : 27 + 3 * day) + 0.5 * clock.chill() + (clock.heatWave() ? 5 : 0);
	}

	public static int fahrenheit(double celsius) {
		return (int) Math.round(celsius * 1.8 + 32);
	}
}
