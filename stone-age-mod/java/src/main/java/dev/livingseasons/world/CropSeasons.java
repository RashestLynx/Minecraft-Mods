package dev.livingseasons.world;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/** Every crop has its own months. In the others it grows at a quarter of the pace, and in winter not at all, see {@link Winter}. */
public class CropSeasons {
	/** One random tick in this many counts outside the season. */
	private static final int SLOW = 4;
	/** First and last month of each stretch, 0 is March. */
	private static final Map<Block, int[]> MONTHS = new LinkedHashMap<>();

	static {
		MONTHS.put(Blocks.POTATOES, new int[]{0, 3});
		MONTHS.put(Blocks.CARROTS, new int[]{0, 2, 6, 7});
		MONTHS.put(Blocks.WHEAT, new int[]{2, 5});
		MONTHS.put(Blocks.TORCHFLOWER_CROP, new int[]{2, 5});
		MONTHS.put(Blocks.PITCHER_CROP, new int[]{2, 5});
		MONTHS.put(Blocks.MELON_STEM, new int[]{3, 5});
		MONTHS.put(Blocks.SWEET_BERRY_BUSH, new int[]{4, 7});
		MONTHS.put(Blocks.BEETROOTS, new int[]{5, 8});
		MONTHS.put(Blocks.PUMPKIN_STEM, new int[]{6, 8});
	}

	public static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			// Only a word of advice: it is planted all the same.
			if (level instanceof ServerLevel && !player.isSpectator() && player.getItemInHand(hand).getItem() instanceof BlockItem seed && level.getBlockState(hit.getBlockPos()).is(Blocks.FARMLAND)
				&& slow(level, hit.getBlockPos(), seed.getBlock()) && !(SeasonConfig.INSTANCE.noWinterFarming && SeasonClock.current.dormant(hit.getBlockPos().getY())))
				player.displayClientMessage(Component.translatable("living_seasons.crop.slow", seed.getBlock().getName(), when(seed.getBlock())), true);
			return InteractionResult.PASS;
		});
	}

	public static Iterable<Block> all() {
		return MONTHS.keySet();
	}

	public static boolean inSeason(Block crop, int month) {
		int[] m = MONTHS.get(crop);
		if (m == null) return true;
		for (int i = 0; i < m.length; i += 2) if (month >= m[i] && month <= m[i + 1]) return true;
		return false;
	}

	/** Deserts, badlands, savannas and jungles have no seasons, so everything grows there all year. */
	public static boolean slow(Level level, BlockPos pos, Block crop) {
		return SeasonConfig.INSTANCE.cropSeasons && level.dimension() == Level.OVERWORLD && !inSeason(crop, SeasonClock.current.month()) && Seasonal.is(level.getBiome(pos).value());
	}

	/** Does this random tick pass without anything growing? */
	public static boolean waits(ServerLevel level, BlockPos pos, BlockState s, RandomSource random) {
		return MONTHS.containsKey(s.getBlock()) && slow(level, pos, s.getBlock()) && random.nextInt(SLOW) != 0;
	}

	/** "March to May, September to October". */
	public static String when(Block crop) {
		int[] m = MONTHS.get(crop);
		StringBuilder s = new StringBuilder();
		for (int i = 0; m != null && i < m.length; i += 2) s.append(i > 0 ? ", " : "").append(SeasonClock.MONTHS[m[i]]).append(" to ").append(SeasonClock.MONTHS[m[i + 1]]);
		return s.toString();
	}
}
