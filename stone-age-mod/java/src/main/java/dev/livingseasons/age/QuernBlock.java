package dev.livingseasons.age;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Two stones. Every quarter turn of the upper one makes flour of one wheat. */
public class QuernBlock extends Block implements EntityBlock, dev.flintfall.Machines.Driven {
	public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);
	private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 9, 15);

	public QuernBlock(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(TURN, 0));
	}

	public static boolean grinds(ItemStack s) {
		return s.is(Items.WHEAT) || s.is(dev.flintfall.Orchard.GRAIN);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
		return new dev.flintfall.ModBlocks.QuernBE(pos, s);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
		return level.isClientSide() ? null : (a, b, c, d) -> {
			if (d instanceof dev.flintfall.ModBlocks.QuernBE mill) mill.tick();
		};
	}

	@Override
	protected InteractionResult useItemOn(ItemStack held, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!grinds(held)) return InteractionResult.TRY_WITH_EMPTY_HAND;
		// A windmill or a water wheel that turns it does the work: it only wants to be filled.
		if (dev.flintfall.Machines.speed(level, pos) > 0) {
			if (!level.isClientSide() && level.getBlockEntity(pos) instanceof dev.flintfall.ModBlocks.QuernBE mill) mill.fill(player, held);
			return InteractionResult.SUCCESS;
		}
		if (level instanceof ServerLevel server) {
			held.consume(1, player);
			level.setBlockAndUpdate(pos, s.cycle(TURN));
			ItemStack flour = new ItemStack(BronzeAge.FLOUR);
			if (!player.addItem(flour)) player.drop(flour, false);
			level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.35F, 0.7F);
			server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HAY_BLOCK.defaultBlockState()), pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 3, 0.25, 0.05, 0.25, 0);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide()) player.displayClientMessage(Component.translatable("living_seasons.quern.wheat"), true);
		return InteractionResult.SUCCESS;
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(TURN);
	}
}
