package dev.livingseasons.world;

import net.minecraft.world.level.biome.Biome;

public class Seasonal {
	/** Temperate places have seasons. Deserts, savannas, jungles, badlands and other dimensions do not. */
	public static boolean is(Biome biome) {
		return biome.hasPrecipitation() && biome.getBaseTemperature() < 0.95F;
	}

	/** Where the wind has sand to pick up. */
	public static boolean sandy(net.minecraft.core.Holder<Biome> biome) {
		return biome.is(net.minecraft.world.level.biome.Biomes.DESERT) || biome.is(net.minecraft.tags.BiomeTags.IS_BADLANDS);
	}
}
