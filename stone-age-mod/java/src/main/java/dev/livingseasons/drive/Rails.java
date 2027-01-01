package dev.livingseasons.drive;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The track that a train stands on, from behind its last car to a little ahead of it. What it has passed stays as it was,
 * so that the cars go the way of the locomotive, whatever somebody does to a switch in between.
 */
final class Rails {
	/** One block of it, and from which side to which the train goes through it. */
	private record Piece(BlockPos pos, Direction from, Direction to, Vec3 a, Vec3 b, double length) {
	}

	private final Deque<Piece> track = new ArrayDeque<>();
	/** How far along its first piece begins what we count, and where on it the locomotive is. */
	private double at;

	private static @Nullable RailShape shape(Level level, BlockPos pos) {
		BlockState s = level.isLoaded(pos) ? level.getBlockState(pos) : null;
		return s != null && s.getBlock() instanceof BaseRailBlock r ? s.getValue(r.getShapeProperty()) : null;
	}

	static @Nullable BlockPos find(Level level, BlockPos pos) {
		return shape(level, pos) != null ? pos : shape(level, pos.below()) != null ? pos.below() : null;
	}

	private static Direction[] ends(RailShape s) {
		return switch (s) {
			case NORTH_SOUTH, ASCENDING_NORTH, ASCENDING_SOUTH -> new Direction[]{Direction.NORTH, Direction.SOUTH};
			case EAST_WEST, ASCENDING_EAST, ASCENDING_WEST -> new Direction[]{Direction.EAST, Direction.WEST};
			case SOUTH_EAST -> new Direction[]{Direction.SOUTH, Direction.EAST};
			case SOUTH_WEST -> new Direction[]{Direction.SOUTH, Direction.WEST};
			case NORTH_WEST -> new Direction[]{Direction.NORTH, Direction.WEST};
			case NORTH_EAST -> new Direction[]{Direction.NORTH, Direction.EAST};
		};
	}

	private static boolean rises(RailShape s, Direction to) {
		return s == RailShape.ASCENDING_NORTH && to == Direction.NORTH || s == RailShape.ASCENDING_SOUTH && to == Direction.SOUTH || s == RailShape.ASCENDING_EAST && to == Direction.EAST || s == RailShape.ASCENDING_WEST && to == Direction.WEST;
	}

	private static Vec3 edge(BlockPos pos, RailShape s, Direction to) {
		return new Vec3(pos.getX() + 0.5 + to.getStepX() * 0.5, pos.getY() + 0.0625 + (rises(s, to) ? 1 : 0), pos.getZ() + 0.5 + to.getStepZ() * 0.5);
	}

	private static @Nullable Piece piece(Level level, BlockPos pos, @Nullable Direction from, @Nullable Direction to) {
		RailShape s = shape(level, pos);
		if (s == null) return null;
		Direction[] e = ends(s);
		if (from == null) from = e[0] == to ? e[1] : e[1] == to ? e[0] : null;
		else to = e[0] == from ? e[1] : e[1] == from ? e[0] : null;
		if (from == null || to == null) return null;
		Vec3 a = edge(pos, s, from), b = edge(pos, s, to);
		return new Piece(pos.immutable(), from, to, a, b, a.distanceTo(b));
	}

	/** The next block that way: level with this one, a step up at the top of a slope, or a step down. */
	private static @Nullable Piece next(Level level, Vec3 edge, BlockPos pos, Direction way, boolean ahead) {
		BlockPos q = BlockPos.containing(pos.getX() + way.getStepX(), edge.y, pos.getZ() + way.getStepZ());
		BlockPos found = find(level, q);
		Piece p = found == null ? null : piece(level, found, ahead ? way.getOpposite() : null, ahead ? null : way.getOpposite());
		return p != null && (ahead ? p.a : p.b).distanceToSqr(edge) < 0.01 ? p : null;
	}

	/** Stands on the rails there, looking about that way. */
	boolean start(Level level, Vec3 pos, float yaw) {
		track.clear();
		BlockPos q = find(level, BlockPos.containing(pos.x, pos.y + 0.1, pos.z));
		RailShape s = q == null ? null : shape(level, q);
		if (s == null) return false;
		Vec3 look = Vec3.directionFromRotation(0, yaw);
		Direction[] e = ends(s);
		boolean first = look.dot(edge(q, s, e[0]).subtract(edge(q, s, e[1]))) > 0;
		Piece p = piece(level, q, null, first ? e[0] : e[1]);
		if (p == null) return false;
		track.add(p);
		Vec3 along = p.b.subtract(p.a);
		at = Math.clamp(pos.subtract(p.a).dot(along) / along.length(), 0, p.length);
		return true;
	}

	private double length() {
		double n = 0;
		for (Piece p : track) n += p.length;
		return n;
	}

	/** Sees to it that there is track so far ahead and behind. @return how much there is ahead and behind, at most that */
	double[] reach(Level level, double ahead, double behind) {
		while (length() - at < ahead) {
			Piece last = track.getLast(), p = next(level, last.b, last.pos, last.to, true);
			if (p == null || track.size() > 200) break;
			track.addLast(p);
		}
		while (at < behind) {
			Piece first = track.getFirst(), p = next(level, first.a, first.pos, first.from, false);
			if (p == null || track.size() > 200) break;
			track.addFirst(p);
			at += p.length;
		}
		while (at - track.getFirst().length > behind + 2) at -= track.removeFirst().length;
		while (length() - at - track.getLast().length > ahead + 2) track.removeLast();
		return new double[]{Math.min(ahead, length() - at), Math.min(behind, at)};
	}

	/** Whether nobody took any of it away. */
	boolean whole(Level level) {
		for (Piece p : track) if (level.isLoaded(p.pos) && shape(level, p.pos) == null) return false;
		return !track.isEmpty();
	}

	void go(double far) {
		at += far;
	}

	/** So far ahead of the locomotive, or behind it where that is less than nothing. */
	Vec3 point(double far) {
		double left = at + far;
		if (left < 0) return track.getFirst().a;
		for (Piece p : track) {
			if (left <= p.length) return p.a.lerp(p.b, left / p.length);
			left -= p.length;
		}
		return track.getLast().b;
	}
}
