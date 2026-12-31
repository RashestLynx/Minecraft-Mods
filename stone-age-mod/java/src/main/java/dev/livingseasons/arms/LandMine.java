package dev.livingseasons.arms;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.BiConsumer;

/** Ready two seconds after it was laid, so that whoever laid it gets away. Who sneaks gets past it. */
public class LandMine extends Block {
	public static final BooleanProperty READY = BooleanProperty.create("ready");
	public static final int WAIT = 40;
	private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 3, 15);

	public LandMine(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(READY, false));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return simpleCodec(LandMine::new);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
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
	protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState was, boolean moved) {
		if (!was.is(this)) level.scheduleTick(pos, this, WAIT);
	}

	@Override
	protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
		if (s.getValue(READY)) return;
		level.setBlockAndUpdate(pos, s.setValue(READY, true));
		level.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.6F, 1.6F);
	}

	@Override
	protected void entityInside(BlockState s, Level level, BlockPos pos, Entity who, InsideBlockEffectApplier effects, boolean whole) {
		if (!(level instanceof ServerLevel server) || !(who instanceof LivingEntity l) || !l.isAlive() || l.isSpectator() || l.isShiftKeyDown()) return;
		BlockState now = level.getBlockState(pos);
		if (now.is(this) && now.getValue(READY)) goOff(server, pos);
	}

	static void goOff(ServerLevel level, BlockPos pos) {
		level.removeBlock(pos, false);
		level.explode(null, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 3, Level.ExplosionInteraction.TNT);
	}

	/** One sets off the next. */
	@Override
	protected void onExplosionHit(BlockState s, ServerLevel level, BlockPos pos, Explosion by, BiConsumer<ItemStack, BlockPos> drops) {
		if (!by.canTriggerBlocks() && by.getBlockInteraction() == Explosion.BlockInteraction.KEEP) return;
		level.removeBlock(pos, false);
		BlockPos at = pos.immutable();
		dev.livingseasons.world.SeasonEngine.later(3, () -> level.explode(null, at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, 3, Level.ExplosionInteraction.TNT));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(READY);
	}
}
