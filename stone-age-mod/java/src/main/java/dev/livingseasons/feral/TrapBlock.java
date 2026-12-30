package dev.livingseasons.feral;

import com.mojang.serialization.MapCodec;
import dev.livingseasons.beast.Bola;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Lies on the ground and waits for feet. Who sneaks gets across, and those of a camp know where theirs are. */
public abstract class TrapBlock extends Block {
	protected TrapBlock(Properties props) {
		super(props);
	}

	/** Whether it does anything to this one. */
	public static boolean catches(Entity who) {
		return who instanceof LivingEntity l && l.isAlive() && !(l instanceof Player p && (p.isShiftKeyDown() || p.isCreative() || p.isSpectator())) && !(l instanceof Feral t && t.camp() != null);
	}

	@Override
	protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
		return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
	}

	@Override
	protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos other, BlockState now, RandomSource random) {
		return side == Direction.DOWN && !canSurvive(s, level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(s, level, ticks, pos, side, other, now, random);
	}

	/** They hurt and slow down whoever walks through. */
	public static class Stakes extends TrapBlock {
		private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 10, 16);
		public static final float HURTS = 3;

		public Stakes(Properties props) {
			super(props);
		}

		@Override
		protected MapCodec<? extends Block> codec() {
			return simpleCodec(Stakes::new);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return SHAPE;
		}

		@Override
		protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return Shapes.empty();
		}

		@Override
		protected void entityInside(BlockState s, Level level, BlockPos pos, Entity who, InsideBlockEffectApplier effects, boolean whole) {
			if (!catches(who)) return;
			who.makeStuckInBlock(s, new Vec3(0.5, 0.8, 0.5));
			if (level instanceof ServerLevel server) who.hurtServer(server, server.damageSources().cactus(), HURTS);
		}
	}

	/** Rolls of barbed wire. It holds people longer than stakes, hurts less, and goes on top of a fence too. */
	public static class Wire extends TrapBlock {
		public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
		private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);
		public static final float HURTS = 2;

		public Wire(Properties props) {
			super(props);
			registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X));
		}

		@Override
		protected MapCodec<? extends Block> codec() {
			return simpleCodec(Wire::new);
		}

		/** Across the way somebody looks. */
		@Override
		public BlockState getStateForPlacement(BlockPlaceContext c) {
			return defaultBlockState().setValue(AXIS, c.getHorizontalDirection().getClockWise().getAxis());
		}

		@Override
		protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
			BlockState under = level.getBlockState(pos.below());
			return under.is(BlockTags.FENCES) || under.is(BlockTags.WALLS) || under.is(BlockTags.FENCE_GATES) || super.canSurvive(s, level, pos);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return SHAPE;
		}

		@Override
		protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return Shapes.empty();
		}

		@Override
		protected void entityInside(BlockState s, Level level, BlockPos pos, Entity who, InsideBlockEffectApplier effects, boolean whole) {
			if (!catches(who)) return;
			who.makeStuckInBlock(s, new Vec3(0.2, 0.6, 0.2));
			if (level instanceof ServerLevel server) who.hurtServer(server, server.damageSources().cactus(), HURTS);
		}

		@Override
		protected BlockState rotate(BlockState s, Rotation r) {
			return r == Rotation.CLOCKWISE_90 || r == Rotation.COUNTERCLOCKWISE_90 ? s.cycle(AXIS) : s;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			b.add(AXIS);
		}
	}

	/** Holds the first one that steps into it, and has to be set again. */
	public static class Snare extends TrapBlock {
		public static final BooleanProperty SET = BooleanProperty.create("set");
		private static final VoxelShape SHAPE = Block.box(1, 0, 0, 15, 2, 15);

		public Snare(Properties props) {
			super(props);
			registerDefaultState(defaultBlockState().setValue(SET, true));
		}

		@Override
		protected MapCodec<? extends Block> codec() {
			return simpleCodec(Snare::new);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return SHAPE;
		}

		@Override
		protected void entityInside(BlockState s, Level level, BlockPos pos, Entity who, InsideBlockEffectApplier effects, boolean whole) {
			if (!(level instanceof ServerLevel) || !level.getBlockState(pos).is(this) || !level.getBlockState(pos).getValue(SET) || !catches(who) || !(who instanceof LivingEntity l) || l.hasEffect(Bola.TANGLED)) return;
			l.addEffect(new MobEffectInstance(Bola.TANGLED, Bola.holds(l), 0, false, false, true));
			l.setDeltaMovement(0, Math.min(0, l.getDeltaMovement().y), 0);
			level.setBlockAndUpdate(pos, s.setValue(SET, false));
			level.playSound(null, pos, SoundEvents.LEAD_TIED, SoundSource.BLOCKS, 1, 0.7F);
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
			if (s.getValue(SET)) return InteractionResult.PASS;
			if (!level.isClientSide()) {
				level.setBlockAndUpdate(pos, s.setValue(SET, true));
				level.playSound(null, pos, SoundEvents.LEAD_UNTIED, SoundSource.BLOCKS, 1, 1.2F);
			}
			return InteractionResult.SUCCESS;
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			b.add(SET);
		}
	}

	/** A wall of pointed logs that nobody jumps over. */
	public static class Palisade extends Block {
		private static final VoxelShape TALL = Block.box(0, 0, 0, 16, 24, 16);

		public Palisade(Properties props) {
			super(props);
		}

		@Override
		protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return TALL;
		}
	}
}
