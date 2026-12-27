package dev.livingseasons.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;

/**
 * Where the smoke of a campfire goes. It rises, so it leaves through the highest way out there is and gathers above that:
 * a hole in the roof clears a room, an open door only down to the top of the doorway.
 */
public class Smoke {
	/** Bigger than this is a hall or a cave, and there it thins out. */
	private static final int WIDE = 12, TALL = 14, MOST = 2500, LEAST = 4;

	/**
	 * The part of a room that fills with smoke.
	 *
	 * @param inside every block of air the smoke can get to
	 * @param floor  smoke stays above this height
	 * @param layers how many blocks there are to fill at each height above it
	 */
	public record Room(Set<BlockPos> inside, int floor, TreeMap<Integer, Integer> layers) {
		public int size() {
			return layers.values().stream().mapToInt(i -> i).sum();
		}

		/** How low it hangs once this many blocks are full of it. */
		public double bottom(double smoke) {
			for (var e : layers.descendingMap().entrySet()) {
				if (smoke < e.getValue()) return e.getKey() + 1 - smoke / e.getValue();
				smoke -= e.getValue();
			}
			return layers.firstKey();
		}
	}

	private static boolean open(Level level, BlockPos p, BlockState s) {
		if (s.isAir()) return true;
		if (s.getOptionalValue(BlockStateProperties.OPEN).orElse(false)) return true;
		if (!s.getFluidState().isEmpty()) return false;
		// Glass panes are shut, bars are not.
		if (s.getBlock() instanceof IronBarsBlock) return s.getBlock().getDescriptionId().endsWith("bars");
		for (Direction d : Direction.values()) if (s.isFaceSturdy(level, p, d)) return false;
		return true;
	}

	/** Nothing but leaves overhead. */
	private static boolean sky(Level level, BlockPos p) {
		return p.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
	}

	/** What fills with smoke from this fire, or null if all of it gets out. */
	public static Room room(Level level, BlockPos fire) {
		BlockPos start = fire.above();
		if (sky(level, start) || !open(level, start, level.getBlockState(start))) return null;
		Set<BlockPos> inside = new HashSet<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		int out = fire.getY();
		inside.add(start);
		next.add(start);
		while (!next.isEmpty()) {
			BlockPos p = next.poll();
			for (Direction d : Direction.values()) {
				BlockPos q = p.relative(d);
				if (q.getY() < fire.getY() || inside.contains(q) || !open(level, q, level.getBlockState(q))) continue;
				if (sky(level, q)) {
					out = Math.max(out, p.getY());
					continue;
				}
				if (Math.abs(q.getX() - fire.getX()) > WIDE || Math.abs(q.getZ() - fire.getZ()) > WIDE || q.getY() - fire.getY() > TALL || inside.size() >= MOST) return null;
				inside.add(q);
				next.add(q);
			}
		}
		TreeMap<Integer, Integer> layers = new TreeMap<>();
		for (BlockPos p : inside) if (p.getY() > out) layers.merge(p.getY(), 1, Integer::sum);
		Room room = new Room(inside, out, layers);
		return room.size() < LEAST ? null : room;
	}
}
