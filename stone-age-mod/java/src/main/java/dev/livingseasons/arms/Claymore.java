package dev.livingseasons.arms;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.OwnableEntity;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Looks away from whoever put it down. What walks in front of it gets all of it, what is behind it nothing. Breaks no blocks. */
public class Claymore extends Block {
	public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
	public static final BooleanProperty READY = LandMine.READY;
	/** How far in front it notices somebody, and how far its splinters fly. */
	public static final double SEES = 4, REACHES = 9;
	public static final float DAMAGE = 24;
	private static final int EVERY = 4;
	private static final VoxelShape X = Block.box(5, 0, 1, 11, 12, 15), Z = Block.box(1, 0, 5, 15, 12, 11);

	public Claymore(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(READY, false));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return simpleCodec(Claymore::new);
	}

	/** Who sneaks gets across, and somebody's own animal is left alone. */
	private static boolean catches(LivingEntity who) {
		return who.isAlive() && !(who instanceof Player p && (p.isShiftKeyDown() || p.isCreative() || p.isSpectator())) && !(who instanceof OwnableEntity o && o.getOwnerReference() != null);
	}

	@Override
	protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
		return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
	}

	@Override
	protected BlockState updateShape(BlockState s, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos other, BlockState now, RandomSource random) {
		return side == Direction.DOWN && !canSurvive(s, level, pos) ? Blocks.AIR.defaultBlockState() : super.updateShape(s, level, ticks, pos, side, other, now, random);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return s.getValue(FACING).getAxis() == Direction.Axis.X ? X : Z;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext c) {
		return defaultBlockState().setValue(FACING, c.getHorizontalDirection());
	}

	@Override
	protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moved) {
		super.onPlace(s, level, pos, old, moved);
		if (!old.is(this)) level.scheduleTick(pos, this, LandMine.WAIT);
	}

	@Override
	protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!s.getValue(READY)) {
			level.setBlockAndUpdate(pos, s.setValue(READY, true));
			level.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.6F, 1.6F);
		} else if (!before(level, pos, s.getValue(FACING), SEES).stream().filter(Claymore::catches).toList().isEmpty()) {
			goOff(level, pos, s.getValue(FACING));
			return;
		}
		level.scheduleTick(pos, this, EVERY);
	}

	/** Who stands in front of it, up to that far, with nothing between. */
	private static java.util.List<LivingEntity> before(ServerLevel level, BlockPos pos, Direction way, double far) {
		Vec3 eye = Vec3.atCenterOf(pos), dir = way.getUnitVec3();
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(far, 3, far), e -> {
			Vec3 v = e.position().subtract(eye).multiply(1, 0, 1);
			double ahead = v.dot(dir), side = v.subtract(dir.scale(ahead)).length() - e.getBbWidth() / 2;
			if (!e.isAlive() || e.isSpectator() || ahead < 0.1 || ahead > far || side > 0.5 + ahead * 0.6) return false;
			if (e.getY() > pos.getY() + 2.5 || e.getY() + e.getBbHeight() < pos.getY() - 1) return false;
			for (double up : new double[]{0.5, 0.9}) if (level.clip(new ClipContext(eye, e.position().add(0, e.getBbHeight() * up, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, (Entity) e)).getType() == HitResult.Type.MISS) return true;
			return false;
		});
	}

	static void goOff(ServerLevel level, BlockPos pos, Direction way) {
		var all = before(level, pos, way, REACHES);
		level.removeBlock(pos, false);
		Vec3 at = Vec3.atCenterOf(pos), dir = way.getUnitVec3();
		level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		RandomSource r = level.getRandom();
		for (int i = 0; i < 50; i++) {
			Vec3 v = dir.add((r.nextDouble() - 0.5) * 1.2, r.nextDouble() * 0.4 - 0.05, (r.nextDouble() - 0.5) * 1.2);
			level.sendParticles(i % 2 == 0 ? ParticleTypes.CRIT : ParticleTypes.SMOKE, at.x, at.y, at.z, 0, v.x, v.y, v.z, i % 2 == 0 ? 1.8 : 0.5);
		}
		level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3, 1.2F);
		for (LivingEntity e : all) {
			double far = e.position().distanceTo(at);
			e.hurtServer(level, level.damageSources().explosion(null, null), Gear.bullet(e, (float) (DAMAGE * (1 - 0.6 * far / REACHES))));
			e.push(dir.x * 0.6, 0.25, dir.z * 0.6);
			e.hurtMarked = true;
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
		b.add(FACING, READY);
	}
}
