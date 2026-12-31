package dev.livingseasons.test;

import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.world.Gusts;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** The wind: never the same for long, gusts that rise and die down, and shelter behind a wall. */
public class WindTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	@GameTest
	public void itGustsAndSwings(GameTestHelper h) {
		SeasonClock november = new SeasonClock(2.8, 0, 1, 0, false);
		double low = 1, high = 0, least = 0, most = 0, jump = 0, calmest = 1, windiest = 0;
		int gusts = 0;
		for (int day = 0; day < 20; day++) {
			double all = 0;
			for (int t = 0; t < 24000; t += 5) {
				long now = day * 24000L + t;
				double w = Weather.wind(november, now, 0), g = Weather.gust(now), s = Weather.swing(now);
				if (w < 0 || w > 1 || g < 0 || g > 1) h.fail(Component.literal("not true: from 0 to 1: " + w + " " + g));
				low = Math.min(low, w);
				high = Math.max(high, w);
				least = Math.min(least, s);
				most = Math.max(most, s);
				jump = Math.max(jump, Math.abs(Weather.wind(november, now + 5, 0) - w));
				if (g > 0.5 && Weather.gust(now - 5) <= 0.5) gusts++;
				all += w / 4800;
			}
			calmest = Math.min(calmest, all);
			windiest = Math.max(windiest, all);
		}
		System.out.printf("[wind] %.2f to %.2f, swings %.0f to %.0f, %d strong gusts a day, days from %.2f to %.2f, most in a quarter second %.2f%n", low, high, least, most, gusts / 20, calmest, windiest, jump);
		check(h, low < 0.25 && high > 0.9, "from calm to a gale: " + low + " " + high);
		check(h, least < -20 && most > 20 && least > -70 && most < 70, "it swings: " + least + " " + most);
		check(h, windiest - calmest > 0.25, "calm days and windy ones: " + calmest + " " + windiest);
		check(h, jump < 0.25, "no jumps: " + jump);
		check(h, gusts / 20 > 25, "gusts all day: " + gusts / 20);
		h.succeed();
	}

	@GameTest
	public void wallsKeepItOff(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		SeasonClock c = SeasonClock.current;
		BlockPos o = h.absolutePos(new BlockPos(4, 0, 4));
		int y = o.getY() + 40;
		Vec3 at = new Vec3(o.getX() + 0.5, y + 1.6, o.getZ() + 0.5);
		check(h, Gusts.shelter(l, at) == 0, "nothing in the open: " + Gusts.shelter(l, at));
		int wx = (int) Math.floor(at.x - c.windX() * 4), wz = (int) Math.floor(at.z - c.windZ() * 4);
		for (int i = 0; i < 4; i++) l.setBlock(new BlockPos(wx, y + i, wz), Blocks.STONE.defaultBlockState(), 2);
		check(h, l.getHeight(Heightmap.Types.MOTION_BLOCKING, wx, wz) == y + 4, "a wall");
		double behind = Gusts.shelter(l, at), above = Gusts.shelter(l, at.add(0, 6, 0));
		for (int i = 0; i < 4; i++) l.setBlock(new BlockPos(wx, y + i, wz), Blocks.AIR.defaultBlockState(), 2);
		check(h, behind > 0.5 && above == 0, "less behind a wall, not above it: " + behind + " " + above);
		check(h, Gusts.pushes(0.9, false, false, false) == 0 && Gusts.pushes(0.4, false, false, true) == 0 && Gusts.pushes(0.9, false, false, true) > 0.01, "it only pushes who walks, and only when it is strong");
		h.succeed();
	}
}
