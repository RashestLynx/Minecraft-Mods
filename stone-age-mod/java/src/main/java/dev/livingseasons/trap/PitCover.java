package dev.livingseasons.trap;

import com.mojang.serialization.MapCodec;
import dev.livingseasons.feral.TrapBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;

/** Sticks and leaves over a hole. They look like ground to an animal, and give way under all but the smallest. */
public class PitCover extends Block {
	private static final VoxelShape SHAPE = Block.box(0, 13.6, 0, 16, 16, 16);
	/** How many pieces next to each other fall in at once. */
	private static final int MOST = 25;

	public PitCover(Properties props) {
		super(props);
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return simpleCodec(PitCover::new);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
	}

	/** Without this animals would see the hole and walk around it. */
	@Override
	protected boolean isPathfindable(BlockState s, PathComputationType how) {
		return false;
	}

	@Override
	protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockPos n = pos.relative(d);
			BlockState b = level.getBlockState(n);
			if (b.is(this) || b.isFaceSturdy(level, n, d.getOpposite())) return true;
		}
		return false;
	}

	@Override
	protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos other, BlockState now, RandomSource random) {
		return canSurvive(s, level, pos) ? super.updateShape(s, level, ticks, pos, side, other, now, random) : Blocks.AIR.defaultBlockState();
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState s, Entity who) {
		if (level instanceof ServerLevel server && TrapBlock.catches(who) && !BaitedTrap.ours(who) && !BaitedTrap.small(who)) fall(server, pos);
		super.stepOn(level, pos, s, who);
	}

	/** This piece and all that touch it. */
	private void fall(ServerLevel level, BlockPos from) {
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		next.add(from);
		for (int n = 0; n < MOST && !next.isEmpty(); ) {
			BlockPos at = next.poll();
			if (!level.getBlockState(at).is(this)) continue;
			n++;
			level.levelEvent(2001, at, Block.getId(defaultBlockState()));
			level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
			for (Direction d : Direction.Plane.HORIZONTAL) next.add(at.relative(d));
		}
		level.playSound(null, from, SoundEvents.BAMBOO_WOOD_BREAK, SoundSource.BLOCKS, 1, 0.7F);
	}
}
