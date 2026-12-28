package dev.livingseasons.lab;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/** Hangs on a wall. Using it shows the elements you have found. */
public class PeriodicTableBlock extends HorizontalDirectionalBlock {
	/** Set by the client, which has the screens. */
	public static Runnable open = () -> {
	};
	private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(Block.box(0, 0, 15, 16, 16, 16));

	public PeriodicTableBlock(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return simpleCodec(PeriodicTableBlock::new);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) open.run();
		return InteractionResult.SUCCESS;
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPES.get(s.getValue(FACING));
	}

	@Override
	protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
		Direction d = s.getValue(FACING);
		return level.getBlockState(pos.relative(d.getOpposite())).isFaceSturdy(level, pos.relative(d.getOpposite()), d);
	}

	@Override
	protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos other, BlockState its, RandomSource random) {
		return side == s.getValue(FACING).getOpposite() && !canSurvive(s, level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(s, level, ticks, pos, side, other, its, random);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext c) {
		for (Direction d : c.getNearestLookingDirections()) {
			if (d.getAxis().isVertical()) continue;
			BlockState s = defaultBlockState().setValue(FACING, d.getOpposite());
			if (canSurvive(s, c.getLevel(), c.getClickedPos())) return s;
		}
		return null;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(FACING);
	}
}
