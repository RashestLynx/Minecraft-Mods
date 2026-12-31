package dev.livingseasons.arms;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Sticks to a door or a wall. Opens a way through as big as a door, and leaves the rest standing. */
public class DoorCharge extends Block {
	public static final EnumProperty<Direction> FACING = DirectionalBlock.FACING;
	/** Seconds left, or 0 while nobody has started it. */
	public static final IntegerProperty LEFT = IntegerProperty.create("left", 0, 4);
	/** How thick a wall may be, and what is too hard. */
	public static final int DEEP = 3;
	public static final float HARD = 100, HURTS = 10;

	public DoorCharge(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LEFT, 0));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return simpleCodec(DoorCharge::new);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return switch (s.getValue(FACING)) {
			case NORTH -> Block.box(3, 4, 11, 13, 12, 16);
			case SOUTH -> Block.box(3, 4, 0, 13, 12, 5);
			case WEST -> Block.box(11, 4, 3, 16, 12, 13);
			case EAST -> Block.box(0, 4, 3, 5, 12, 13);
			case UP -> Block.box(3, 0, 3, 13, 5, 13);
			case DOWN -> Block.box(3, 11, 3, 13, 16, 13);
		};
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext c) {
		BlockState s = defaultBlockState().setValue(FACING, c.getClickedFace());
		return canSurvive(s, c.getLevel(), c.getClickedPos()) ? s : null;
	}

	@Override
	protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
		BlockPos on = pos.relative(s.getValue(FACING).getOpposite());
		return !level.getBlockState(on).getShape(level, on).isEmpty();
	}

	@Override
	protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos other, BlockState now, RandomSource random) {
		return canSurvive(s, level, pos) ? super.updateShape(s, level, ticks, pos, side, other, now, random) : Blocks.AIR.defaultBlockState();
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (s.getValue(LEFT) > 0 || !p.mayBuild()) return InteractionResult.PASS;
		if (!level.isClientSide()) {
			level.setBlockAndUpdate(pos, s.setValue(LEFT, 4));
			level.scheduleTick(pos, this, 20);
			beep(level, pos, 1.2F);
			p.displayClientMessage(Component.translatable("living_seasons.charge.on"), true);
		}
		return InteractionResult.SUCCESS;
	}

	private static void beep(Level level, BlockPos pos, float pitch) {
		level.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 1.5F, pitch);
	}

	@Override
	protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
		int left = s.getValue(LEFT);
		if (left == 0) return;
		if (left == 1) {
			goOff(level, pos, s.getValue(FACING));
			return;
		}
		level.setBlockAndUpdate(pos, s.setValue(LEFT, left - 1));
		level.scheduleTick(pos, this, 20);
		beep(level, pos, 2 - left * 0.15F);
	}

	static void goOff(ServerLevel level, BlockPos pos, Direction facing) {
		Direction in = facing.getOpposite();
		level.removeBlock(pos, false);
		// As high as a door: downward if there is wall as well, or else upward.
		int other = facing.getAxis().isVertical() ? 0 : level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) ? 1 : -1;
		for (int up : other == 0 ? new int[]{0} : new int[]{0, other}) for (int i = 1; i <= DEEP; i++) {
			BlockPos q = pos.relative(in, i).above(up);
			BlockState b = level.getBlockState(q);
			// Through the wall, and not into what is behind it.
			if (b.isAir() ? up == 0 || i > 1 : b.getDestroySpeed(level, q) < 0 || b.getBlock().getExplosionResistance() >= HARD) break;
			if (!b.isAir()) level.destroyBlock(q, true);
		}
		Vec3 at = Vec3.atCenterOf(pos);
		level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, 0.4, 0.5, 0.4, 0);
		level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3, 1.1F);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(3))) {
			double far = e.getBoundingBox().getCenter().distanceTo(at);
			if (far < 4 && !e.isSpectator()) e.hurtServer(level, level.damageSources().explosion(null, null), (float) (HURTS * (1 - far / 5)));
		}
	}

	@Override
	protected BlockState rotate(BlockState s, Rotation r) {
		return s.setValue(FACING, r.rotate(s.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState s, Mirror m) {
		return s.rotate(m.getRotation(s.getValue(FACING)));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(FACING, LEFT);
	}
}
