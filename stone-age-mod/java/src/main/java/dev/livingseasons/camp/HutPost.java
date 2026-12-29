package dev.livingseasons.camp;

import com.mojang.serialization.MapCodec;
import dev.livingseasons.worker.Job;
import dev.livingseasons.worker.Worker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Stands in a hut and shows whose it is. An empty one waits for a survivor. */
public class HutPost extends Block {
	public static final BooleanProperty TAKEN = BooleanProperty.create("taken");
	private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 16, 12);
	/** Of the looks an empty hut takes by day, this many bring somebody. One comes about every 70 seconds. */
	private static final float COMES = 0.06F;

	public final Job job;

	public HutPost(Job job, Properties props) {
		super(props);
		this.job = job;
		registerDefaultState(defaultBlockState().setValue(TAKEN, false));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return simpleCodec(p -> new HutPost(job, p));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(TAKEN);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
	}

	public static boolean empty(BlockState s) {
		return s.getBlock() instanceof HutPost && !s.getValue(TAKEN);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (!level.isClientSide()) p.displayClientMessage(Component.translatable("living_seasons.camp." + (s.getValue(TAKEN) ? "taken" : "empty"), Component.translatable("living_seasons.worker.name." + job.name)), true);
		return InteractionResult.SUCCESS;
	}

	@Override
	protected void randomTick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
		if (s.getValue(TAKEN)) {
			// Whoever lived here is dead or gone.
			if (level.getEntitiesOfClass(Worker.class, new AABB(pos).inflate(64), w -> w.livesAt(pos)).isEmpty()) level.setBlockAndUpdate(pos, s.setValue(TAKEN, false));
		} else if (level.isBrightOutside() && random.nextFloat() < COMES && level.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 64, false) instanceof Player p) Camp.comes(level, pos, p);
	}
}
