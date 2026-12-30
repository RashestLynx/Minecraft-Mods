package dev.livingseasons.space;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/** Nine of them, three by three, are a pad. A rocket that comes back finds the nearest one and lands in its middle. */
public class LaunchPad extends Block {
	/** 0 for one that lies alone, else 1 to 9, counted east and then south. */
	public static final IntegerProperty PART = IntegerProperty.create("part", 0, 9);
	/** How far from where it took off a rocket looks for one. */
	public static final int FINDS = 256;
	private static final VoxelShape FLAT = Block.box(0, 0, 0, 16, 3, 16);
	/** The middles of all pads of a world. */
	private static final AttachmentType<List<BlockPos>> PADS = AttachmentRegistry.create(LivingSeasons.id("launch_pads"), b -> b.persistent(BlockPos.CODEC.listOf()));

	LaunchPad(Properties p) {
		super(p);
		registerDefaultState(defaultBlockState().setValue(PART, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(PART);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return FLAT;
	}

	private static BlockPos cell(BlockPos middle, int part) {
		return middle.offset((part - 1) % 3 - 1, 0, (part - 1) / 3 - 1);
	}

	private boolean whole(Level l, BlockPos middle, boolean joined) {
		for (int k = 1; k <= 9; k++) {
			BlockState s = l.getBlockState(cell(middle, k));
			if (!s.is(this) || s.getValue(PART) != (joined ? k : 0)) return false;
		}
		return true;
	}

	@Override
	protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moved) {
		if (!(level instanceof ServerLevel l) || old.is(this)) return;
		for (int k = 1; k <= 9; k++) {
			BlockPos middle = pos.subtract(cell(BlockPos.ZERO, k));
			if (!whole(l, middle, false)) continue;
			for (int i = 1; i <= 9; i++) l.setBlock(cell(middle, i), defaultBlockState().setValue(PART, i), Block.UPDATE_CLIENTS);
			List<BlockPos> pads = new ArrayList<>(pads(l));
			if (!pads.contains(middle)) pads.add(middle);
			l.setAttached(PADS, List.copyOf(pads));
			return;
		}
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState s, ServerLevel l, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(s, l, pos, moved);
		int part = s.getValue(PART);
		if (part == 0) return;
		BlockPos middle = pos.subtract(cell(BlockPos.ZERO, part));
		for (int i = 1; i <= 9; i++) if (l.getBlockState(cell(middle, i)).is(this)) l.setBlock(cell(middle, i), defaultBlockState(), Block.UPDATE_CLIENTS);
		List<BlockPos> pads = new ArrayList<>(pads(l));
		pads.remove(middle);
		l.setAttached(PADS, List.copyOf(pads));
	}

	public static List<BlockPos> pads(ServerLevel l) {
		return l.getAttachedOrElse(PADS, List.of());
	}

	/** The middle of the nearest pad that is whole, under open sky and has no rocket on it. */
	public static @org.jspecify.annotations.Nullable BlockPos near(ServerLevel l, int x, int z) {
		return pads(l).stream().filter(p -> Math.hypot(p.getX() - x, p.getZ() - z) <= FINDS).sorted(java.util.Comparator.comparingDouble(p -> Math.hypot(p.getX() - x, p.getZ() - z))).filter(p -> {
			l.getChunk(p.getX() >> 4, p.getZ() >> 4);
			return ((LaunchPad) Base.PAD).whole(l, p, true) && l.canSeeSky(p.above()) && l.getEntitiesOfClass(Rocket.class, new AABB(p).inflate(1, 3, 1)).isEmpty();
		}).findFirst().orElse(null);
	}

	/** The middle of the pad this spot belongs to. */
	public static @org.jspecify.annotations.Nullable BlockPos middle(Level l, BlockPos p) {
		BlockState s = l.getBlockState(p);
		return s.getBlock() instanceof LaunchPad && s.getValue(PART) > 0 ? p.subtract(cell(BlockPos.ZERO, s.getValue(PART))) : null;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (!level.isClientSide()) Moon.say(p, s.getValue(PART) > 0 ? "pad" : "pad_part");
		return InteractionResult.SUCCESS;
	}
}
