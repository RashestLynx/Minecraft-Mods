package dev.livingseasons.test;

import dev.livingseasons.SeasonConfig;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** A settings file with a typo in it is not lost. */
public class ConfigTest {
	@GameTest
	public void brokenSettingsAreKept(GameTestHelper helper) throws IOException {
		Path dir = Files.createTempDirectory("living_seasons"), file = dir.resolve("living_seasons.json");
		Path first = dir.resolve("living_seasons.json.broken"), second = dir.resolve("living_seasons.json.broken-2"), third = dir.resolve("living_seasons.json.broken-3");
		String typo = "{\"daysPerYear\": 40, \"dunes\": fals e}", other = "{\"daysPerYear\": 50,, }";

		Files.writeString(file, typo);
		check(helper, SeasonConfig.read(file) == null, "a broken file was read");
		check(helper, Files.readString(file).equals(typo), "the broken file was changed");
		check(helper, Files.exists(first) && Files.readString(first).equals(typo), "no copy was kept");
		SeasonConfig.read(file);
		check(helper, !Files.exists(second), "the same file was kept twice");

		Files.writeString(file, other);
		SeasonConfig.read(file);
		check(helper, Files.readString(first).equals(typo), "the first copy was overwritten");
		check(helper, Files.exists(second) && Files.readString(second).equals(other), "the second broken file was not kept");

		Files.writeString(file, "{\"daysPerYear\": 40, \"dunes\": false, \"seasonDistance\": 99}");
		SeasonConfig good = SeasonConfig.read(file);
		check(helper, good != null && good.daysPerYear == 40 && !good.dunes && good.seasonDistance == 32, "a good file was read wrongly");
		check(helper, !Files.exists(third), "a good file was kept as broken");

		for (Path p : new Path[]{file, first, second, dir}) Files.delete(p);
		helper.succeed();
	}

	private static void check(GameTestHelper helper, boolean ok, String wrong) {
		if (!ok) helper.fail(Component.literal(wrong));
	}
}
