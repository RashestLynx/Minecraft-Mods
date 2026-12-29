package dev.livingseasons.feral;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The big fire in the middle of a camp. Whoever's fire burns there holds the camp. */
public class BonfireBlock extends Block {
	/** 0 = out, 1 = their, 2 = yours. */
	public static final IntegerProperty FIRE = IntegerProperty.create("fire", 0, 2);
	private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 6, 16);

	public BonfireBlock(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(FIRE, 0));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return simpleCodec(BonfireBlock::new);
	}

	public static boolean burns(BlockState s) {
		return s.getBlock() instanceof BonfireBlock && s.getValue(FIRE) > 0;
	}

	/** What a fire can be lit with. */
	private static boolean lights(ItemStack item) {
		return item.is(Items.TORCH) || item.is(Items.SOUL_TORCH) || item.is(Items.FLINT_AND_STEEL) || item.is(Items.FIRE_CHARGE) || item.is(dev.livingseasons.age.StoneAge.FIRE_DRILL);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack item, BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
		if (s.getValue(FIRE) == 2) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		if (s.getValue(FIRE) == 1) p.displayClientMessage(Component.translatable("living_seasons.feral.held"), true);
		else if (!lights(item)) p.displayClientMessage(Component.translatable("living_seasons.feral.light"), true);
		else {
			level.setBlockAndUpdate(pos, s.setValue(FIRE, 2));
			level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1, 0.8F);
			if (item.isDamageableItem()) item.hurtAndBreak(1, p, hand);
			else item.consume(1, p);
			Ferals.lit(server, pos);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState s, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(s, level, pos, moved);
		Ferals.gone(level, pos);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
	}

	@Override
	public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource random) {
		if (s.getValue(FIRE) == 0) return;
		if (random.nextInt(8) == 0) level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.8F + random.nextFloat(), 0.6F + random.nextFloat() * 0.5F, false);
		for (int i = 0; i < 2; i++)
			level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 1, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.07, 0);
		if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, random.nextFloat() / 2, 0.05, random.nextFloat() / 2);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(FIRE);
	}
}
