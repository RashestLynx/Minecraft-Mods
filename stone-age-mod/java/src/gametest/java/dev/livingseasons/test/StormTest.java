package dev.livingseasons.test;

import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Tornado;
import dev.livingseasons.core.Weather;
import dev.livingseasons.net.SeasonPayload;
import dev.livingseasons.world.SeasonEngine;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.ArrayList;
import java.util.List;

/** Storms that build up and fade, cloudy days, cold snaps, years that differ, and tornadoes that wind about. */
public class StormTest {
	private final List<String> wrong = new ArrayList<>();

	private void check(boolean ok, String what, Object got) {
		System.out.println("[claim " + (ok ? "ok]   " : "FAIL] ") + what + ": " + got);
		if (!ok) wrong.add(what + " " + got);
	}

	private void done(GameTestHelper h) {
		String all = wrong.toString();
		wrong.clear();
		if (all.equals("[]")) h.succeed();
		else h.fail(Component.literal(all));
	}

	private static SeasonClock in(int month) {
		return new SeasonClock(SeasonClock.stageStart(month, 0.5), 0, 1, 0, false);
	}

	/** Lets the real weather run through spells of its own. */
	@GameTest
	public void stormsBuildUpAndFade(GameTestHelper h) throws ReflectiveOperationException {
		ServerLevel level = h.getLevel();
		var weather = SeasonEngine.class.getDeclaredMethod("weather", ServerLevel.class);
		var publish = SeasonEngine.class.getDeclaredMethod("publish");
		var aim = SeasonEngine.class.getDeclaredField("windTarget");
		var locked = SeasonEngine.class.getDeclaredField("windLocked");
		for (var a : List.of(weather, publish, aim, locked)) a.setAccessible(true);
		// Another test may have fixed the wind.
		boolean fixed = locked.getBoolean(null);
		locked.setBoolean(null, false);
		boolean cycle = level.getGameRules().get(GameRules.ADVANCE_WEATHER);
		double year = SeasonClock.current.year();
		level.getGameRules().set(GameRules.ADVANCE_WEATHER, true, level.getServer());
		int storms = 0, thunders = 0, early = 0, turned = 0, clear = 0, blizzards = 0, softStart = 0, softEnd = 0, warned = 0;
		float jump = 0, least = 1, most = 0;
		try {
			for (int month : new int[]{4, 10}) {
				SeasonEngine.setYear(SeasonClock.stageStart(month, 0.4));
				boolean wet = false, thunder = false, white = false;
				float last = -1, cover = 0, peak = 0;
				double wind = 0, was = aim.getDouble(null);
				for (int i = 0; i < 600000; i++) {
					weather.invoke(null, level);
					publish.invoke(null);
					SeasonClock c = SeasonClock.current;
					boolean now = level.getLevelData().isRaining();
					double at = aim.getDouble(null);
					if (i > 5) {
						if (now && !wet) {
							storms++;
							if (c.rain() < 0.3F) softStart++;
							if (cover > 0.95F) warned++;
							if (wind != 0) turned++;
							peak = 0;
							thunder = white = false;
						}
						if (!now && wet) {
							if (last < 0.3F) softEnd++;
							least = Math.min(least, peak);
							most = Math.max(most, peak);
							if (thunder) thunders++;
							if (white) blizzards++;
							wind = 0;
						}
						if (now && wet && !c.hail()) jump = Math.max(jump, Math.abs(c.rain() - last));
						if (!now && at != was) wind = at - was;
						if (now && (level.getLevelData().isThundering() || c.blizzard()) && c.rain() < 0.4F) early++;
						if (!now && c.cover() < 0.05F) clear++;
						thunder |= now && level.getLevelData().isThundering();
						white |= c.blizzard();
						peak = Math.max(peak, c.rain());
					}
					was = at;
					wet = now;
					last = c.hail() ? 0.25F : c.rain();
					cover = c.cover();
				}
			}
			check(storms > 20 && softStart == storms && softEnd >= storms - 4, "every storm starts and ends as a drizzle", softStart + " and " + softEnd + " of " + storms);
			check(warned == storms, "the clouds are there before the rain", warned);
			check(turned >= storms - 2, "and the wind has turned", turned);
			check(jump < 0.02F, "it never changes all at once", jump);
			check(least < 0.7F && most > 0.95F, "some storms are light and some pour", least + " to " + most);
			check(thunders > 3 && blizzards > 0 && early == 0, "thunder and blizzards come with the worst of it only", thunders + " with thunder, " + blizzards + " blizzards, " + early + " ticks too early");
			check(clear > 100000, "and there is blue sky in between", clear);
			SeasonEngine.setStorm(level, true, false);
			check(SeasonClock.current.rain() == 1, "rain somebody asks for is there at once", SeasonClock.current.rain());
			SeasonEngine.setStorm(level, false, false);
			check(SeasonClock.current.rain() == 0 && SeasonClock.current.cover() == 0, "and so is a clear sky", SeasonClock.current.cover());
			// The command brings one the way they come by themselves.
			boolean called = SeasonEngine.callStorm(level) && !level.getLevelData().isRaining() && SeasonClock.current.cover() < 0.05F;
			float[] rain = new float[6001];
			float dark = 0;
			for (int i = 0; i < 6600; i++) {
				weather.invoke(null, level);
				publish.invoke(null);
				if (i < 595) {
					called &= SeasonClock.current.rain() == 0;
					dark = SeasonClock.current.cover();
				} else if (i >= 600) rain[i - 600] = level.getLevelData().isRaining() ? SeasonClock.current.rain() : 0;
			}
			check(called && dark > 0.95F, "before a storm somebody calls the clouds gather", dark);
			check(rain[20] > 0 && rain[20] < 0.3F && rain[3000] > 0.95F && rain[5950] > 0 && rain[5950] < 0.35F, "then it drizzles, pours and lets up again", rain[20] + ", " + rain[3000] + ", " + rain[5950]);
		} finally {
			locked.setBoolean(null, fixed);
			SeasonEngine.setYear(year);
			SeasonEngine.setStorm(level, false, false);
			level.getGameRules().set(GameRules.ADVANCE_WEATHER, cycle, level.getServer());
		}
		done(h);
	}

	@GameTest
	public void cloudyDaysAndColdSnaps(GameTestHelper h) {
		StringBuilder text = new StringBuilder();
		boolean ok = true;
		for (int m = 0; m < 12; m++) {
			SeasonClock c = in(m);
			int cloudy = 0, cold = 0, warm = 0;
			float step = 0, before = Weather.cloudy(c, 0, 77);
			for (int d = 0; d < 4000; d++) {
				if (Weather.cloudy(c, d * 24000L + 6000, 77) > 0.4F) cloudy++;
				float chill = Weather.chill(c, 0, d * 24000L + 6000, 77);
				if (chill <= -Weather.SNAP) cold++;
				if (chill >= Weather.SNAP) warm++;
			}
			for (long t = 0; t < 240000; t += 20) {
				float now = Weather.cloudy(c, t, 77);
				step = Math.max(step, Math.abs(now - before));
				before = now;
			}
			ok &= cold > 100 && cold < 1000 && warm > 100 && warm < 1000 && step < 0.01F && cloudy > 100 && cloudy < 2600;
			text.append("%s: cloudy %d%%, cold %d%%, warm %d%%. ".formatted(c.stage(), cloudy / 40, cold / 40, warm / 40));
		}
		check(ok, "cloudy days, cold snaps and warm spells in every month", text);
		SeasonClock c = new SeasonClock(0.4, 0, 1, 0, false, false, 0, false, 0, false, false, false, 0.5F, 0.7F, -6), mild = new SeasonClock(0.4, 0, 1, 0, false, false, 0, false, 0, false, false, false, 0, 0, 6);
		int frosts = 0, none = 0;
		for (int i = 0; i < 100; i++) {
			if (Weather.frostyNight(c, i, 5)) frosts++;
			if (Weather.frostyNight(mild, i, 5)) none++;
		}
		check(frosts == 100 && none == 0, "a cold snap brings frost, a warm spell keeps it away", frosts + " " + none);
		check(SeasonPayload.of(c).clock().equals(c), "it all reaches the players of a server", SeasonPayload.of(c));
		done(h);
	}

	@GameTest
	public void yearsDiffer(GameTestHelper h) {
		int[] winters = new int[3], summers = new int[3];
		for (int y = 0; y < 4000; y++) {
			winters[Weather.mood(true, y, 9) + 1]++;
			summers[Weather.mood(false, y, 9) + 1]++;
		}
		check(Math.abs(winters[0] - 1000) < 120 && Math.abs(winters[2] - 1000) < 120 && Math.abs(summers[0] - 1000) < 120 && Math.abs(summers[2] - 1000) < 120, "one winter in four is harsh and one mild, one summer in four dry and one rainy", java.util.Arrays.toString(winters) + java.util.Arrays.toString(summers));
		check(Weather.mood(in(1), 3, 9) == 0 && Weather.mood(in(7), 3, 9) == 0, "spring and fall are as always", "");
		double[] wet = new double[6];
		for (int i = 0; i < 6; i++) {
			SeasonClock c = in(i < 3 ? 10 : 3);
			RandomSource random = RandomSource.create(4);
			double total = 0;
			boolean now = false;
			for (int n = 0; n < 4000; n++) {
				var spell = Weather.next(c, now, false, true, -1, i % 3 - 1, random);
				now = spell.wet();
				total += spell.length();
				if (now) wet[i] += spell.length();
			}
			wet[i] /= total;
		}
		check(wet[0] < wet[1] && wet[1] < wet[2] && wet[3] > wet[4] && wet[4] > wet[5], "harsh winters are snowier, dry summers drier", java.util.Arrays.toString(wet));
		boolean august = true;
		RandomSource random = RandomSource.create(4);
		for (int n = 0; n < 1000; n++) august &= !Weather.next(in(5), false, false, true, -1, -1, random).wet();
		check(august, "August stays dry in any year", august);
		float harsh = Weather.chill(in(10), 1, 0, 1) - Weather.chill(in(10), 0, 0, 1), dry = Weather.chill(in(4), 1, 0, 1) - Weather.chill(in(4), 0, 0, 1);
		check(harsh < -5 && dry > 2, "colder and hotter", harsh + " " + dry);
		done(h);
	}

	@GameTest
	public void tornadoesWindAbout(GameTestHelper h) {
		RandomSource random = RandomSource.create(7);
		int curved = 0, made = 0;
		double fastest = 0, slowest = 9, steepest = 0;
		for (int i = 0; i < 300; i++) {
			Tornado t = Tornado.form(List.of(new double[]{0, 0}), 3, random);
			if (t == null) continue;
			made++;
			double fromX = t.x(), fromZ = t.z(), bow = 0, x = fromX, z = fromZ;
			List<double[]> way = new ArrayList<>();
			for (int n = 0; n < t.life(); n++) {
				t = t.older();
				double v = Math.hypot(t.x() - x, t.z() - z);
				fastest = Math.max(fastest, v);
				slowest = Math.min(slowest, v);
				x = t.x();
				z = t.z();
				way.add(new double[]{x, z});
			}
			double lx = x - fromX, lz = z - fromZ, long_ = Math.hypot(lx, lz);
			for (double[] p : way) bow = Math.max(bow, Math.abs((p[0] - fromX) * lz - (p[1] - fromZ) * lx) / long_);
			if (bow > 10) curved++;
			steepest = Math.max(steepest, bow);
		}
		check(made > 280 && curved > made * 0.9, "tornadoes curve", curved + " of " + made + ", up to " + steepest + " blocks off the straight line");
		check(fastest > 0.08 && fastest < 0.13 && slowest < 0.03, "and change speed", slowest * 20 + " to " + fastest * 20 + " blocks a second");
		done(h);
	}
}
