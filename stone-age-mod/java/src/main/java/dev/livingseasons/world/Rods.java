package dev.livingseasons.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Optional;

/** Lightning rods draw our lightning as they draw the game's own, and what they catch starts no wildfire. */
public class Rods {
	/** Blocks around a rod that are safe. */
	public static final int REACH = 64;

	/** Just above the nearest rod in the open. */
	static Optional<BlockPos> near(ServerLevel level, BlockPos at) {
		return level.getPoiManager().findClosest(type -> type.is(PoiTypes.LIGHTNING_ROD),
			p -> level.hasChunkAt(p) && p.getY() == level.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()) - 1, at, REACH, PoiManager.Occupancy.ANY).map(BlockPos::above);
	}

	/** Did this bolt hit a rod? */
	public static boolean caught(ServerLevel level, BlockPos at) {
		if (!level.getBlockState(at).is(BlockTags.LIGHTNING_RODS) && !level.getBlockState(at.below()).is(BlockTags.LIGHTNING_RODS)) return false;
		for (ServerPlayer p : level.players()) if (p.blockPosition().closerThan(at, REACH)) Goals.reach(p, "lightning_rod");
		return true;
	}
}
