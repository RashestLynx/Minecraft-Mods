package dev.livingseasons.world;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.List;
import java.util.Map;

/**
 * Something good in every season: flowers in spring, more fish in summer, a richer harvest and mushrooms in fall, and fish
 * under the ice in winter. Rainbows, fireflies and northern lights are only seen, see SkyLights and Ambience.
 */
public class Gifts {
	private static final Block[] FLOWERS = {Blocks.DANDELION, Blocks.POPPY, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.RED_TULIP, Blocks.ORANGE_TULIP, Blocks.PINK_TULIP, Blocks.WHITE_TULIP};
	private static final Map<Block, Item> HARVEST = Map.of(Blocks.WHEAT, Items.WHEAT, Blocks.CARROTS, Items.CARROT, Blocks.POTATOES, Items.POTATO, Blocks.BEETROOTS, Items.BEETROOT);
	/** Blocks around a flower or a mushroom where no other comes up, so they never take over, however many years go by. */
	private static final int APART = 4;

	public static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, entity) -> {
			if (level instanceof ServerLevel server && player instanceof ServerPlayer p && !p.isCreative()) harvest(server, p, pos, state);
		});
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			if (table.is(BuiltInLootTables.FISHING) && context.getOptionalParameter(LootContextParams.THIS_ENTITY) instanceof FishingHook hook) caught(context.getLevel(), hook, drops);
		});
	}

	private static boolean here(ServerLevel level, BlockPos pos) {
		return SeasonConfig.INSTANCE.seasonGifts && level.dimension() == Level.OVERWORLD && Seasonal.is(level.getBiome(pos).value());
	}

	/** One time in two there is one more of it in fall. */
	static void harvest(ServerLevel level, ServerPlayer p, BlockPos pos, BlockState state) {
		int month = SeasonClock.current.month();
		Item more = HARVEST.get(state.getBlock());
		if (more == null || month < 6 || month > 8 || !((CropBlock) state.getBlock()).isMaxAge(state) || !here(level, pos) || level.random.nextBoolean()) return;
		Block.popResource(level, pos, new ItemStack(more));
		Goals.reach(p, "harvest");
	}

	/** Every other catch is two fish, in summer, and in winter through a hole in the ice. */
	static void caught(ServerLevel level, FishingHook hook, List<ItemStack> drops) {
		BlockPos at = hook.blockPosition();
		if (!here(level, at) || drops.stream().noneMatch(s -> s.is(ItemTags.FISHES))) return;
		boolean ice = Winter.cold(level, at) && iceAround(level, at);
		if (ice && hook.getPlayerOwner() instanceof ServerPlayer p) Goals.reach(p, "ice_fishing");
		int month = SeasonClock.current.month();
		if (!ice && (month < 3 || month > 5) || level.random.nextBoolean()) return;
		for (ItemStack s : List.copyOf(drops)) if (s.is(ItemTags.FISHES)) drops.add(s.copy());
	}

	static boolean iceAround(ServerLevel level, BlockPos at) {
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, 0, 2))) if (level.getBlockState(p).is(BlockTags.ICE)) return true;
		return false;
	}

	/** Flowers come up in the open in April and May, mushrooms under the trees in fall. Only where the game runs, not in land that catches up. */
	static void grow(ServerLevel level, SeasonClock clock, LevelChunk chunk, int x, int g, int z, double boost) {
		if (!SeasonConfig.INSTANCE.seasonGifts || CatchUp.running() || boost <= 0 || level.random.nextDouble() >= 0.0015 * boost || clock.freezing(g)) return;
		int month = clock.month();
		boolean flowers = month == 1 || month == 2;
		if (!flowers && (month < 6 || month > 8)) return;
		int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
		// Flowers want the sky, mushrooms a tree above them.
		if (flowers != (y == g)) return;
		plant(level, new BlockPos(x, y, z), flowers);
	}

	/** Puts one there if there is room for it. */
	public static boolean plant(ServerLevel level, BlockPos p, boolean flower) {
		BlockState there = level.getBlockState(p), soil = level.getBlockState(p.below());
		if (!there.isAir() && !there.is(Blocks.SHORT_GRASS) || !(soil.is(Blocks.GRASS_BLOCK) || !flower && soil.is(Blocks.PODZOL))) return false;
		for (BlockPos q : BlockPos.betweenClosed(p.offset(-APART, -2, -APART), p.offset(APART, 2, APART))) {
			if (!level.hasChunkAt(q)) return false;
			BlockState s = level.getBlockState(q);
			if (s.is(BlockTags.FLOWERS) && flower || s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.RED_MUSHROOM)) return false;
		}
		// The same kind grows together.
		double kind = SeasonClock.noise(p.getX() >> 4, 23, p.getZ() >> 4);
		BlockState s = (flower ? FLOWERS[(int) (kind * FLOWERS.length)] : kind < 0.6 ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM).defaultBlockState();
		return s.canSurvive(level, p) && level.setBlock(p, s, Block.UPDATE_ALL);
	}
}
