package dev.livingseasons.castle;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;

/** Looks the way whoever placed it looked. */
public abstract class Facing extends HorizontalDirectionalBlock {
	private final MapCodec<? extends HorizontalDirectionalBlock> codec;

	protected Facing(Properties p, Function<Properties, ? extends Facing> make) {
		super(p);
		codec = simpleCodec(make::apply);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return codec;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext c) {
		return defaultBlockState().setValue(FACING, c.getHorizontalDirection());
	}

	/** One shape, turned to all four sides. */
	protected static Map<Direction, VoxelShape> turned(VoxelShape north) {
		return new EnumMap<>(Shapes.rotateHorizontal(north));
	}
}
