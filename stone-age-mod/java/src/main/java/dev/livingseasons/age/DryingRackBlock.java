package dev.livingseasons.age;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Up to three pieces of raw meat hang here until they are dry. Rain holds them up. */
public class DryingRackBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
	public static final IntegerProperty HUNG = IntegerProperty.create("hung", 0, 3);
	public static final BooleanProperty DONE = BooleanProperty.create("done");
	private static final VoxelShape ALONG_X = Block.box(0, 0, 5, 16, 16, 11), ALONG_Z = Block.box(5, 0, 0, 11, 16, 16);

	public DryingRackBlock(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X).setValue(HUNG, 0).setValue(DONE, false));
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return simpleCodec(DryingRackBlock::new);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack held, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!DryingRackEntity.dries(held) || s.getValue(DONE) || s.getValue(HUNG) == 3) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof DryingRackEntity rack) {
			rack.hang(held.copyWithCount(1));
			held.consume(1, player);
			level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.8F);
		}
		return InteractionResult.SUCCESS;
	}

	/** Dry meat comes off by hand. What still hangs there wet comes off when you sneak. */
	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (s.getValue(HUNG) == 0) return InteractionResult.PASS;
		if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof DryingRackEntity rack)) return InteractionResult.SUCCESS;
		if (!s.getValue(DONE) && !player.isSecondaryUseActive()) player.displayClientMessage(Component.translatable("living_seasons.rack.wait", rack.minutes()), true);
		else {
			for (ItemStack i : rack.take()) if (!player.addItem(i)) player.drop(i, false);
			level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 1);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
		return new DryingRackEntity(pos, s);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
		return level.isClientSide() || s.getValue(HUNG) == 0 || s.getValue(DONE) ? null : createTickerHelper(type, StoneAge.DRYING_RACKS, DryingRackEntity::dry);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return s.getValue(AXIS) == Direction.Axis.X ? ALONG_X : ALONG_Z;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext c) {
		return defaultBlockState().setValue(AXIS, c.getHorizontalDirection().getClockWise().getAxis());
	}

	@Override
	protected BlockState rotate(BlockState s, Rotation r) {
		return r == Rotation.CLOCKWISE_90 || r == Rotation.COUNTERCLOCKWISE_90 ? s.cycle(AXIS) : s;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(AXIS, HUNG, DONE);
	}
}
