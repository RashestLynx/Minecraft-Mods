package dev.livingseasons.arms;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Points where one looked when putting it down. Throws any bomb high up, so that it comes down from above, behind walls too. */
public class Mortar extends Block {
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	/** How far, in tens of blocks. */
	public static final IntegerProperty FAR = IntegerProperty.create("far", 1, 8);
	private static final double STEEP = Math.toRadians(68), HIGH = 1.3;
	private static final VoxelShape SHAPE = Shapes.or(Block.box(3, 0, 3, 13, 2, 16), Block.box(5, 0, 4, 11, 16, 14));

	public Mortar(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(FAR, 2));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return simpleCodec(Mortar::new);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext c) {
		return defaultBlockState().setValue(FACING, c.getHorizontalDirection());
	}

	/** The next distance, or the one before while sneaking. */
	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (!level.isClientSide()) {
			int far = (s.getValue(FAR) - 1 + (p.isShiftKeyDown() ? 7 : 1)) % 8 + 1;
			level.setBlockAndUpdate(pos, s.setValue(FAR, far));
			level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6F, 1 + far * 0.08F);
			p.displayClientMessage(Component.translatable("living_seasons.mortar.set", far * 10), true);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useItemOn(ItemStack s, BlockState b, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
		if (!(s.getItem() instanceof ThrownBomb.Bomb)) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (p.getCooldowns().isOnCooldown(s)) return InteractionResult.CONSUME;
		if (level instanceof ServerLevel server) {
			fire(server, pos, b, p, s);
			p.getCooldowns().addCooldown(s, 40);
			s.consume(1, p);
		}
		return InteractionResult.SUCCESS;
	}

	static ThrownBomb fire(ServerLevel level, BlockPos pos, BlockState b, Player p, ItemStack s) {
		Vec3 dir = b.getValue(FACING).getUnitVec3(), from = Vec3.atBottomCenterOf(pos).add(0, HIGH, 0).subtract(dir.scale(0.1));
		double power = power(b.getValue(FAR) * 10);
		ThrownBomb bomb = new ThrownBomb(level, p, s.copyWithCount(1), true);
		bomb.setPos(from);
		// Never twice on the same spot.
		var r = level.getRandom();
		bomb.setDeltaMovement(dir.scale(Math.cos(STEEP)).add(0, Math.sin(STEEP), 0).scale(power).add(r.nextGaussian() * 0.008, 0, r.nextGaussian() * 0.008));
		level.addFreshEntity(bomb);
		level.playSound(null, pos, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.BLOCKS, 3, 0.5F);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, from.x, from.y + 0.2, from.z, 8, 0.08, 0.1, 0.08, 0.02);
		level.sendParticles(ParticleTypes.FLAME, from.x, from.y + 0.2, from.z, 12, 0.05, 0.1, 0.05, 0.06);
		return bomb;
	}

	/** How hard it has to throw to get that far, found by trying: the air slows a bomb down on its way. */
	static double power(double far) {
		double low = 0.2, high = 6;
		for (int i = 0; i < 30; i++) {
			double mid = (low + high) / 2;
			if (reach(mid) < far) low = mid;
			else high = mid;
		}
		return (low + high) / 2;
	}

	private static double reach(double power) {
		double x = 0, y = HIGH, vx = Math.cos(STEEP) * power, vy = Math.sin(STEEP) * power;
		while (y > 0 || vy > 0) {
			vy = (vy - 0.05) * 0.99;
			vx *= 0.99;
			x += vx;
			y += vy;
		}
		return x;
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
		b.add(FACING, FAR);
	}
}
