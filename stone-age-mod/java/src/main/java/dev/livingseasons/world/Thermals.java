package dev.livingseasons.world;

import dev.livingseasons.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Air rises over lava and fire, and takes you with it on an elytra. */
public class Thermals {
	/** How high it reaches over a single campfire, and over a pool of lava or a wildfire. */
	private static final int LOW = 30, HIGH = 64;
	/** How far to the side a fire still counts. */
	private static final int WIDE = 3;
	/** Blocks a tick you rise at most. */
	private static final double FASTEST = 0.75;

	public static boolean hot(BlockState s) {
		return s.is(BlockTags.FIRE) || s.is(ModBlocks.WILDFIRE) || s.is(Blocks.MAGMA_BLOCK) || s.getFluidState().is(FluidTags.LAVA) || CampfireBlock.isLitCampfire(s);
	}

	/** Where something hot lies in this column with nothing between it and y, or {@link Integer#MIN_VALUE}. */
	public static int source(Level level, int x, int y, int z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
		// Fire is not part of the height map, so begin just above it.
		int from = Math.min(y, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1), to = Math.max(level.getMinY(), y - HIGH);
		for (int at = from; at >= to; at--) {
			BlockState s = level.getBlockState(p.setY(at));
			if (hot(s)) return at;
			if (!s.getCollisionShape(level, p).isEmpty() || !s.getFluidState().isEmpty()) break;
		}
		return Integer.MIN_VALUE;
	}

	public static int reach(double heat) {
		return (int) (LOW + (HIGH - LOW) * heat);
	}

	/** How strongly the air rises here, 0 to 1. */
	public static double lift(Level level, Vec3 at) {
		int cx = BlockPos.containing(at).getX(), cz = BlockPos.containing(at).getZ(), n = 0;
		double high = 0;
		for (int dx = -WIDE; dx <= WIDE; dx++) for (int dz = -WIDE; dz <= WIDE; dz++) {
			if (dx * dx + dz * dz > WIDE * WIDE + 1) continue;
			int y = source(level, cx + dx, (int) Math.floor(at.y), cz + dz);
			if (y == Integer.MIN_VALUE) continue;
			n++;
			high += at.y - y;
		}
		if (n == 0) return 0;
		double heat = Math.min(1, 0.3 + 0.1 * n);
		return heat * Math.clamp((reach(heat) - high / n) / 12, 0, 1);
	}

	/** What flying through it does to your speed. It never slows you down, and dives stay dives. */
	public static Vec3 carry(Vec3 speed, double lift) {
		double to = FASTEST * lift;
		return speed.y >= to ? speed : new Vec3(speed.x, speed.y + Math.min(0.14 * lift, to - speed.y), speed.z);
	}
}
