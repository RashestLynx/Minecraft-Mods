package dev.livingseasons.space;

import com.mojang.serialization.MapCodec;
import dev.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * How the moon is shaped: bright highlands, dark flat seas, craters on craters, all under a few blocks of dust.
 * There is only one moon, so it is the same in every world. Bedrock's scripts/moonland.js counts exactly the same way.
 */
public class MoonLand {
	/** Craters of one size: how far apart, the smallest and the largest, and how many of the places have one. */
	private static final double[][] CRATERS = {{260, 40, 100, 0.7}, {96, 13, 36, 0.75}, {36, 4.5, 13, 0.7}, {15, 2, 4.5, 0.45}};

	static int hash(int x, int z, int s) {
		int h = x * 374761393 + z * 668265263 + s * 1274126177;
		h = (h ^ h >>> 13) * 1274126177;
		return h ^ h >>> 16;
	}

	/** 0 to 1. */
	static double rnd(int x, int z, int s) {
		return (hash(x, z, s) & 0x7fffffff) / 2147483648.0;
	}

	private static double noise(double x, double z, int s) {
		int a = (int) Math.floor(x), b = (int) Math.floor(z);
		double u = x - a, v = z - b;
		u = u * u * (3 - 2 * u);
		v = v * v * (3 - 2 * v);
		double p = rnd(a, b, s) + (rnd(a + 1, b, s) - rnd(a, b, s)) * u, q = rnd(a, b + 1, s) + (rnd(a + 1, b + 1, s) - rnd(a, b + 1, s)) * u;
		return p + (q - p) * v;
	}

	/** 0 in the highlands, 1 in a sea of dark dust. */
	static double sea(int x, int z) {
		double n = noise(x / 420.0, z / 420.0, 1) * 0.8 + noise(x / 130.0, z / 130.0, 2) * 0.2;
		return Math.max(0, Math.min(1, (n - 0.5) / 0.08));
	}

	/** The first free block. */
	public static int height(int x, int z) {
		double sea = sea(x, z), h = 74 + (1 - sea) * (14 + noise(x / 75.0, z / 75.0, 3) * 12 + noise(x / 28.0, z / 28.0, 4) * 4) + sea * noise(x / 90.0, z / 90.0, 5) * 3 + noise(x / 9.0, z / 9.0, 6) * 0.9;
		for (int k = 0; k < CRATERS.length; k++) {
			double[] c = CRATERS[k];
			int a = (int) Math.floor(x / c[0]), b = (int) Math.floor(z / c[0]);
			for (int i = a - 1; i <= a + 1; i++) for (int j = b - 1; j <= b + 1; j++) {
				if (rnd(i, j, 20 + k) >= c[3] * (k < 2 ? 1 - sea * 0.6 : 1)) continue;
				double r = c[1] + (c[2] - c[1]) * Math.pow(rnd(i, j, 30 + k), 2), x0 = (i + 0.3 + 0.4 * rnd(i, j, 40 + k)) * c[0], z0 = (j + 0.3 + 0.4 * rnd(i, j, 50 + k)) * c[0];
				double d = Math.hypot(x + 0.5 - x0, z + 0.5 - z0) / r, deep = r * (k == 0 ? 0.24 : 0.3), rim = deep * 0.28;
				if (d >= 1.6) continue;
				if (d >= 1) h += rim * Math.pow((1.6 - d) / 0.6, 2);
				else {
					h += Math.max(-deep * 0.8, -deep * (1 - d * d)) + rim * d * d * d * d;
					if (k == 0 && d < 0.2) h += deep * 0.45 * (1 - d / 0.2);
				}
			}
		}
		return (int) Math.floor(Math.max(8, Math.min(180, h)));
	}

	/** Floors so deep that the sun never gets there keep their ice. */
	static boolean icy(int x, int z, int h) {
		return h < 66 && noise(x / 7.0, z / 7.0, 7) > (h < 58 ? 0.55 : 0.72);
	}

	/** Which ore is in this piece of rock, 0 for none. */
	private static int vein(int cx, int cy, int cz) {
		double r = rnd(cx * 31 + cy, cz * 31 - cy, 60);
		return r < 0.06 ? 1 : r < 0.13 ? 2 : r < 0.21 ? 3 : r < 0.27 ? 4 : r < (cy < 5 ? 0.33 : 0.29) ? 5 : 0;
	}

	/** Dust, ores, ice and boulders of one chunk. */
	static class Cover extends Feature<NoneFeatureConfiguration> {
		Cover() {
			super(NoneFeatureConfiguration.CODEC);
		}

		@Override
		public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
			WorldGenLevel level = c.level();
			int x0 = c.origin().getX() & ~15, z0 = c.origin().getZ() & ~15;
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
			BlockState[] ores = {null, Moon.TITANIUM.defaultBlockState(), Moon.IRON.defaultBlockState(), Moon.ALUMINUM.defaultBlockState(), Moon.SILICON.defaultBlockState(), Moon.ICE.defaultBlockState()};
			for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) for (int cy = 0; cy < 12; cy++) {
				int cx = (x0 >> 3) + i, cz = (z0 >> 3) + j, kind = vein(cx, cy, cz);
				if (kind == 0) continue;
				double r = 1.2 + rnd(cx, cz, 70 + cy), mx = 2.5 + 3 * rnd(cx, cz, 90 + cy), my = 2.5 + 3 * rnd(cx, cz, 110 + cy), mz = 2.5 + 3 * rnd(cx, cz, 130 + cy);
				for (int x = 0; x < 8; x++) for (int y = 0; y < 8; y++) for (int z = 0; z < 8; z++) {
					if ((x - mx) * (x - mx) + (y - my) * (y - my) * 1.6 + (z - mz) * (z - mz) > r * r) continue;
					p.set(cx * 8 + x, cy * 8 + y, cz * 8 + z);
					if (level.getBlockState(p).is(Moon.ROCK)) level.setBlock(p, ores[kind], 2);
				}
			}
			for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
				int h = height(x, z);
				BlockState dust = (sea(x, z) > 0.4 + 0.3 * rnd(x, z, 8) ? Moon.DARK_DUST : Moon.DUST).defaultBlockState();
				boolean ice = icy(x, z, h);
				for (int d = 1; d <= 3; d++) level.setBlock(p.set(x, h - d, z), ice && d < 3 ? Moon.ICE.defaultBlockState() : dust, 2);
			}
			int cx = x0 >> 4, cz = z0 >> 4;
			if (rnd(cx, cz, 9) < 0.3) {
				int x = x0 + 4 + (int) (8 * rnd(cx, cz, 10)), z = z0 + 4 + (int) (8 * rnd(cx, cz, 11)), h = height(x, z);
				double r = 1 + 1.4 * rnd(cx, cz, 12);
				for (int i = -2; i <= 2; i++) for (int k = -2; k <= 2; k++) for (int j = -1; j <= 2; j++) if (i * i + j * j + k * k <= r * r) level.setBlock(p.set(x + i, h + j, z + k), Moon.ROCK.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			return true;
		}
	}

	/** Lets the game's own noise generator ask how high the ground is. */
	record Height() implements DensityFunction.SimpleFunction {
		static final KeyDispatchDataCodec<Height> CODEC = KeyDispatchDataCodec.of(MapCodec.unit(new Height()));

		@Override
		public double compute(DensityFunction.FunctionContext c) {
			return height(c.blockX(), c.blockZ()) - 0.5;
		}

		@Override
		public double minValue() {
			return 0;
		}

		@Override
		public double maxValue() {
			return 200;
		}

		@Override
		public KeyDispatchDataCodec<? extends DensityFunction> codec() {
			return CODEC;
		}
	}

	static void init() {
		Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, LivingSeasons.id("moon_height"), Height.CODEC.codec());
		Registry.register(BuiltInRegistries.FEATURE, LivingSeasons.id("moon"), new Cover());
	}
}
