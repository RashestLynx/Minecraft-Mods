package dev.livingseasons.horse;

import dev.livingseasons.beast.Beasts;
import dev.livingseasons.core.Season;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.world.Winter;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Wild horses and donkeys. The game only puts them where new land is made, so here herds wander in now and then: horses
 * on the grass, donkeys also in dry and stony country. Spring brings foals. When winter comes they leave for warm lands.
 */
public class WildHerds {
	private static final int EVERY = 400, AROUND = 96, MOST = 6;
	private static final float CHANCE = 0.2F;
	/** On those that wandered in, and may wander off again. */
	private static final String WILD = "ls_wild_herd";

	/** Where no winter comes. */
	private static boolean warm(Holder<Biome> b) {
		return b.is(BiomeTags.IS_SAVANNA) || b.is(BiomeTags.IS_BADLANDS) || b.is(ConventionalBiomeTags.IS_DESERT);
	}

	/** Who roams this land at this time of the year. */
	public static @Nullable EntityType<? extends AbstractHorse> pick(Holder<Biome> b, Season season, RandomSource random) {
		if (b.is(ConventionalBiomeTags.IS_SNOWY) || season == Season.WINTER && !warm(b)) return null;
		int horses = b.is(ConventionalBiomeTags.IS_PLAINS) || b.is(BiomeTags.IS_SAVANNA) ? 3 : b.is(Biomes.MEADOW) ? 2 : 0;
		int donkeys = b.is(BiomeTags.IS_SAVANNA) || b.is(Biomes.MEADOW) || b.is(BiomeTags.IS_BADLANDS) || b.is(ConventionalBiomeTags.IS_DESERT) ? 2 : b.is(ConventionalBiomeTags.IS_PLAINS) || b.is(BiomeTags.IS_HILL) ? 1 : 0;
		if (horses + donkeys == 0) return null;
		return random.nextInt(horses + donkeys) < horses ? EntityType.HORSE : EntityType.DONKEY;
	}

	private static boolean free(AbstractHorse h) {
		return !h.isTamed() && !h.hasCustomName() && !h.isLeashed() && !h.isVehicle();
	}

	public static void tick(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD || level.getGameTime() % EVERY != 0) return;
		boolean come = level.getGameRules().get(GameRules.SPAWN_MOBS);
		Season season = SeasonClock.current.season();
		RandomSource random = level.getRandom();
		for (ServerPlayer p : level.players()) {
			List<AbstractHorse> wild = level.getEntitiesOfClass(AbstractHorse.class, p.getBoundingBox().inflate(AROUND), h -> Bond.bonds(h) && free(h));
			if (season == Season.WINTER) for (AbstractHorse h : wild)
				if (h.getTags().contains(WILD) && !warm(level.getBiome(h.blockPosition())) && !level.hasNearbyAlivePlayer(h.getX(), h.getY(), h.getZ(), 40)) h.discard();
			if (!come || p.isSpectator() || wild.size() >= MOST || level.isDarkOutside() || random.nextFloat() >= CHANCE) continue;
			BlockPos at = Beasts.spot(level, p, random, 28, 60, Beasts.CAVE_BEAR, 8);
			if (at == null || Winter.cold(level, at)) continue;
			EntityType<? extends AbstractHorse> kind = pick(level.getBiome(at), season, random);
			if (kind != null) bring(level, kind, at, kind == EntityType.HORSE ? 3 + random.nextInt(3) : 2 + random.nextInt(2), season == Season.SPRING);
		}
	}

	/** Puts a herd there. In spring every third is a foal. */
	public static List<AbstractHorse> bring(ServerLevel level, EntityType<? extends AbstractHorse> kind, BlockPos at, int n, boolean foals) {
		List<AbstractHorse> came = new ArrayList<>();
		SpawnGroupData herd = null;
		for (int i = 0; i < n; i++) {
			BlockPos here = at;
			for (int k = 0; i > 0 && k < 6; k++) {
				int x = at.getX() + level.getRandom().nextInt(11) - 5, z = at.getZ() + level.getRandom().nextInt(11) - 5;
				BlockPos b = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
				if (Math.abs(b.getY() - at.getY()) > 3 || !Beasts.fits(level, b, 10)) continue;
				here = b;
				break;
			}
			AbstractHorse h = kind.create(level, EntitySpawnReason.NATURAL);
			if (h == null) break;
			h.snapTo(here.getX() + 0.5, here.getY(), here.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
			herd = h.finalizeSpawn(level, level.getCurrentDifficultyAt(here), EntitySpawnReason.NATURAL, herd);
			h.setBaby(foals && i % 3 == 2);
			h.addTag(WILD);
			if (level.addFreshEntity(h)) came.add(h);
		}
		return came;
	}
}
