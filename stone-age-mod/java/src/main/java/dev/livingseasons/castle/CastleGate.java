package dev.livingseasons.castle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bars of iron. As many as one likes make one gate, which goes up into the wall over it. Only its points still show at the top. */
public class CastleGate extends Facing {
	public static final BooleanProperty OPEN = BlockStateProperties.OPEN, TOP = BooleanProperty.create("top");
	public static final int MOST = 64;
	private static final Map<Direction, VoxelShape> SHAPE = turned(Block.box(0, 0, 6.5, 16, 16, 9.5));

	CastleGate(Properties p) {
		super(p, CastleGate::new);
		registerDefaultState(defaultBlockState().setValue(OPEN, false).setValue(TOP, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		super.createBlockStateDefinition(b);
		b.add(OPEN, TOP);
	}

	/** Next to a gate it becomes part of it. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext c) {
		BlockState s = super.getStateForPlacement(c);
		for (Direction d : Direction.values()) {
			BlockState next = c.getLevel().getBlockState(c.getClickedPos().relative(d));
			if (next.is(this)) return next.setValue(TOP, !c.getLevel().getBlockState(c.getClickedPos().above()).is(this));
		}
		return s.setValue(TOP, true);
	}

	@Override
	protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos other, BlockState its, RandomSource random) {
		return side == Direction.UP ? s.setValue(TOP, !its.is(this)) : s;
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE.get(s.getValue(FACING));
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return s.getValue(OPEN) ? Shapes.empty() : getShape(s, level, pos, c);
	}

	@Override
	protected boolean isPathfindable(BlockState s, net.minecraft.world.level.pathfinder.PathComputationType type) {
		return s.getValue(OPEN);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		boolean open = !s.getValue(OPEN);
		Set<BlockPos> gate = new LinkedHashSet<>(List.of(pos.immutable()));
		ArrayDeque<BlockPos> next = new ArrayDeque<>(gate);
		while (!next.isEmpty() && gate.size() < MOST) {
			BlockPos q = next.poll();
			for (Direction d : Direction.values()) if (gate.size() < MOST && level.getBlockState(q.relative(d)).is(this) && gate.add(q.relative(d))) next.add(q.relative(d));
		}
		for (BlockPos q : gate) level.setBlock(q, level.getBlockState(q).setValue(OPEN, open).setValue(TOP, !level.getBlockState(q.above()).is(this)), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.4F, 0.6F);
		level.playSound(null, pos, open ? SoundEvents.PISTON_EXTEND : SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, open ? 0.6F : 0.35F, 0.6F);
		return InteractionResult.SUCCESS;
	}
}
