package dev.livingseasons.castle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The beam a bridge turns on. It lies in the ground at the edge of a moat. Its boards stand up in the gateway, or lie across the water. Those side by side are one bridge. */
public class Drawbridge extends Facing {
	public static final int LONG = 5, WIDE = 16;

	Drawbridge(Properties p) {
		super(p, Drawbridge::new);
	}

	private static boolean board(Level level, BlockPos p, Direction way, boolean up) {
		BlockState s = level.getBlockState(p);
		return s.is(Castle.BOARD) && s.getValue(FACING) == way && s.getValue(Board.UP) == up;
	}

	private static BlockPos at(BlockPos hinge, Direction way, boolean up, int i) {
		return up ? hinge.above(i) : hinge.relative(way, i);
	}

	/** Whether its boards lie across. */
	public static boolean down(Level level, BlockPos hinge) {
		return board(level, hinge.relative(level.getBlockState(hinge).getValue(FACING)), level.getBlockState(hinge).getValue(FACING), false);
	}

	private static void clear(Level level, BlockPos hinge, Direction way) {
		for (boolean up : new boolean[]{true, false}) for (int i = 1; i <= LONG && board(level, at(hinge, way, up, i), way, up); i++) level.removeBlock(at(hinge, way, up, i), false);
	}

	/** All of the bridge that this beam belongs to turns. False if there is no room for a single board. */
	public static boolean turn(Level level, BlockPos hinge) {
		Direction way = level.getBlockState(hinge).getValue(FACING);
		List<BlockPos> beam = new ArrayList<>(List.of(hinge));
		for (Direction side : List.of(way.getClockWise(), way.getCounterClockWise())) for (BlockPos q = hinge.relative(side); beam.size() < WIDE; q = q.relative(side)) {
			BlockState s = level.getBlockState(q);
			if (!s.is(Castle.DRAWBRIDGE) || s.getValue(FACING) != way) break;
			beam.add(q);
		}
		boolean up = down(level, hinge), any = false;
		for (BlockPos b : beam) {
			if (!level.getBlockState(at(b, way, up, 1)).canBeReplaced()) continue;
			clear(level, b, way);
			for (int i = 1; i <= LONG; i++) {
				BlockPos q = at(b, way, up, i);
				if (!level.getBlockState(q).canBeReplaced() || level.isOutsideBuildHeight(q)) break;
				level.setBlockAndUpdate(q, Castle.BOARD.defaultBlockState().setValue(FACING, way).setValue(Board.UP, up));
				any = true;
			}
		}
		if (any) {
			level.playSound(null, hinge, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.5F, 0.5F);
			level.playSound(null, hinge, up ? SoundEvents.WOODEN_TRAPDOOR_CLOSE : SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 1.2F, 0.5F);
		}
		return any;
	}

	static InteractionResult use(Level level, BlockPos hinge, Player p) {
		if (!level.isClientSide() && !turn(level, hinge)) p.displayClientMessage(Component.translatable("living_seasons.castle.bridge_blocked"), true);
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		return use(level, pos, p);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState s, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(s, level, pos, moved);
		clear(level, pos, s.getValue(FACING));
	}

	public static class Board extends Facing {
		public static final BooleanProperty UP = BooleanProperty.create("up");
		private static final VoxelShape FLAT = Block.box(0, 13, 0, 16, 16, 16);
		private static final Map<Direction, VoxelShape> STANDS = turned(Block.box(0, 0, 0, 16, 16, 3));

		Board(Properties p) {
			super(p, Board::new);
			registerDefaultState(defaultBlockState().setValue(UP, false));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			super.createBlockStateDefinition(b);
			b.add(UP);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return s.getValue(UP) ? STANDS.get(s.getValue(FACING)) : FLAT;
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
			Direction way = s.getValue(FACING), back = s.getValue(UP) ? Direction.DOWN : way.getOpposite();
			for (int i = 1; i <= LONG; i++) {
				BlockState b = level.getBlockState(pos.relative(back, i));
				if (b.is(Castle.DRAWBRIDGE) && b.getValue(FACING) == way) return Drawbridge.use(level, pos.relative(back, i), p);
			}
			return InteractionResult.PASS;
		}

		@Override
		protected net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState s, boolean data) {
			return new net.minecraft.world.item.ItemStack(Castle.DRAWBRIDGE);
		}
	}
}
