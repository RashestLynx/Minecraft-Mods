package dev.livingseasons.world;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.block.ModBlocks;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.entity.DustDevil;
import dev.livingseasons.entity.ModEntities;
import dev.livingseasons.entity.Tumbleweed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Dust devils and tumbleweeds: where and when the dry land has them. */
public class DryWinds {
	private static final int NOWHERE = Integer.MIN_VALUE;
	/** Near one person at most. */
	private static final int DEVILS = 3, WEEDS = 7;
	/** How likely one is each second when everything is just right for it. */
	private static final double DEVIL = 0.04, WEED = 0.14;

	static void tick(ServerLevel level) {
		if (level.getGameTime() % 20 != 0 || !level.tickRateManager().runsNormally()) return;
		SeasonClock clock = SeasonClock.current;
		SeasonConfig config = SeasonConfig.INSTANCE;
		double rain = level.getRainLevel(1), wind = Weather.wind(clock, level.getGameTime(), rain);
		double devils = config.dustDevils ? Weather.dustDevils(clock, level.getDayTime(), wind, rain) : 0;
		for (ServerPlayer p : level.players()) {
			if (p.isSpectator() && level.players().size() > 1) continue;
			if (devils > 0 && level.random.nextDouble() < devils * DEVIL) devil(level, p);
			if (!config.tumbleweeds) continue;
			boolean sand = clock.sandstorm() && Seasonal.sandy(level.getBiome(p.blockPosition()));
			if (level.random.nextDouble() < Weather.tumbleweeds(clock, sand ? Math.max(wind, 0.55 + 0.45 * clock.dust()) : wind, rain) * WEED) weed(level, p.getX(), p.getZ(), false);
		}
	}

	/** The first free height above the ground, or {@link Integer#MIN_VALUE} where nothing is loaded. */
	public static int floor(ServerLevel level, int x, int z) {
		LevelChunk chunk = SnowPhysics.chunk(level, x, z);
		return chunk == null ? NOWHERE : chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
	}

	/**
	 * How well a dust devil does on this ground, 0 to 1: bare sand, clay and dirt get hot and have dust to pick up. In savannas and
	 * in the parched grass of late summer there is some between the tufts. Below 0: water, ice or snow, which end it at once.
	 */
	public static double dusty(ServerLevel level, int x, int z) {
		int y = floor(level, x, z);
		if (y == NOWHERE) return -1;
		BlockPos on = new BlockPos(x, y, z), under = on.below();
		BlockState soil = level.getBlockState(under);
		if (!soil.getFluidState().isEmpty() || soil.is(BlockTags.ICE) || soil.is(BlockTags.SNOW) || level.getBlockState(on).is(BlockTags.SNOW)) return -1;
		if (soil.is(BlockTags.SAND) || soil.is(BlockTags.TERRACOTTA) || soil.is(ModBlocks.DUNE_SAND)) return 1;
		if (soil.is(Blocks.DIRT) || soil.is(Blocks.COARSE_DIRT) || soil.is(Blocks.FARMLAND) || soil.is(Blocks.DIRT_PATH) || soil.is(Blocks.GRAVEL) || soil.is(ModBlocks.BURNED_GROUND)) return 0.8;
		if (!soil.is(Blocks.GRASS_BLOCK)) return 0;
		Holder<Biome> biome = level.getBiome(on);
		return biome.is(BiomeTags.IS_SAVANNA) ? 0.35 : Seasonal.is(biome.value()) && SeasonClock.current.drought() > 0.5 ? 0.25 : 0;
	}

	/** Flat, open and bare all around: the average of nine spots, or 0. */
	public static double hotbed(ServerLevel level, int x, int z) {
		int y = floor(level, x, z);
		double sum = 0;
		for (int dx = -4; dx <= 4; dx += 4) for (int dz = -4; dz <= 4; dz += 4) {
			double d = dusty(level, x + dx, z + dz);
			if (d < 0 || Math.abs(floor(level, x + dx, z + dz) - y) > 2) return 0;
			sum += d;
		}
		return sum / 9;
	}

	/** Those who live there call them dancing devils: often there is more than one. */
	private static void devil(ServerLevel level, ServerPlayer p) {
		if (level.getEntitiesOfClass(DustDevil.class, around(p.getX(), p.getZ(), level, 96)).size() >= DEVILS) return;
		for (int i = 0; i < 6; i++) {
			double a = level.random.nextDouble() * Math.PI * 2, r = 20 + level.random.nextDouble() * 44;
			int x = (int) Math.floor(p.getX() + Math.cos(a) * r), z = (int) Math.floor(p.getZ() + Math.sin(a) * r);
			if (level.random.nextDouble() < hotbed(level, x, z) && spin(level, x, z, false) != null) return;
		}
	}

	/** How high it gets, in blocks. Most are mild and not even a block wide at the foot, like the real ones. A rare one is big, more often in a heat wave. */
	public static double size(net.minecraft.util.RandomSource random, boolean heatWave) {
		return random.nextDouble() < (heatWave ? 0.15 : 0.06) ? DustDevil.BIG + 14 * random.nextDouble() : 4.5 + 5.5 * random.nextDouble();
	}

	public static DustDevil spin(ServerLevel level, int x, int z, boolean asked) {
		int y = floor(level, x, z);
		if (y == NOWHERE) return null;
		DustDevil d = ModEntities.DUST_DEVIL.create(level, EntitySpawnReason.EVENT);
		if (d == null) return null;
		d.snapTo(x + 0.5, y, z + 0.5);
		level.addFreshEntity(d.form((float) size(level.random, SeasonClock.current.heatWave()), asked));
		return d;
	}

	/** For the command: one in front of somebody. */
	public static boolean devilAhead(ServerLevel level, BlockPos from, float yaw) {
		double a = Math.toRadians(yaw);
		for (int r = 14; r >= 6; r -= 4) {
			int x = from.getX() - (int) Math.round(Math.sin(a) * r), z = from.getZ() + (int) Math.round(Math.cos(a) * r);
			if (dusty(level, x, z) >= 0 && spin(level, x, z, true) != null) return true;
		}
		return false;
	}

	/** Where they grow: open, dry country without trees. On the plains they are only there from late summer until the snow. */
	private static double range(ServerLevel level, BlockPos at) {
		Holder<Biome> biome = level.getBiome(at);
		if (Seasonal.sandy(biome)) return 1;
		if (biome.is(BiomeTags.IS_SAVANNA)) return 0.8;
		int month = SeasonClock.current.month();
		return (biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS)) && month >= 5 && month <= 9 ? 0.5 : 0;
	}

	/** Lets one loose upwind of here, so that it comes past. */
	private static boolean weed(ServerLevel level, double px, double pz, boolean asked) {
		if (!asked && level.getEntitiesOfClass(Tumbleweed.class, around(px, pz, level, 80)).size() >= WEEDS) return false;
		SeasonClock clock = SeasonClock.current;
		double far = asked ? 14 + level.random.nextDouble() * 12 : 36 + level.random.nextDouble() * 16, side = (level.random.nextDouble() - 0.5) * (asked ? 16 : 56);
		int x = (int) Math.floor(px - clock.windX() * far - clock.windZ() * side), z = (int) Math.floor(pz - clock.windZ() * far + clock.windX() * side);
		int y = floor(level, x, z);
		if (y == NOWHERE) return false;
		BlockPos at = new BlockPos(x, y, z);
		BlockState soil = level.getBlockState(at.below());
		boolean grows = soil.is(BlockTags.SAND) || soil.is(BlockTags.DIRT) || soil.is(BlockTags.TERRACOTTA) || soil.is(ModBlocks.DUNE_SAND) || soil.is(Blocks.GRAVEL);
		if (level.getBlockState(at).is(BlockTags.SNOW) || !(asked ? soil.getFluidState().isEmpty() : grows && level.random.nextDouble() < range(level, at))) return false;
		return let(level, x + 0.5, y, z + 0.5) != null;
	}

	/** Puts a tumbleweed there. */
	public static Tumbleweed let(ServerLevel level, double x, double y, double z) {
		Tumbleweed t = ModEntities.TUMBLEWEED.create(level, EntitySpawnReason.EVENT);
		if (t == null) return null;
		t.setSize(0.55F + level.random.nextFloat() * 0.6F);
		t.snapTo(x, y + 0.1, z);
		level.addFreshEntity(t);
		return t;
	}

	/** For the command: a handful at once. */
	public static boolean weedsNear(ServerLevel level, BlockPos at) {
		int n = 0;
		for (int i = 0; i < 12 && n < 5; i++) if (weed(level, at.getX(), at.getZ(), true)) n++;
		return n > 0;
	}

	private static AABB around(double x, double z, ServerLevel level, double r) {
		return new AABB(x - r, level.getMinY(), z - r, x + r, level.getMaxY(), z + r);
	}
}
