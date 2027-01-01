package dev.livingseasons.invent;

import dev.livingseasons.castle.Facing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/** A machine that is known by its place. What it does is in {@link Machines}. */
public class Device extends Facing {
	public static final BooleanProperty LIT = BlockStateProperties.LIT;

	/** What there is. The name is that of the block. */
	public enum Kind {
		SUNDIAL(3, 0, 3, 13, 11, 13), STEAM_ENGINE(1, 0, 2, 16, 13, 14), TELEGRAPH(2, 0, 3, 14, 7, 13), GENERATOR(0, 0, 2, 16, 14, 14), LIGHT_BULB(5, 5, 5, 11, 16, 11),
		RADIO(1, 0, 5, 15, 10, 11), RECORD_PLAYER(1, 0, 2, 15, 8, 14), SECURITY_CAMERA(4, 9, 0, 12, 15, 14), COMPUTER(0, 0, 3, 16, 16, 14);

		final Map<Direction, VoxelShape> shape;

		Kind(double x, double y, double z, double a, double b, double c) {
			shape = turned(Block.box(x, y, z, a, b, c));
		}

		public String id() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	final Kind kind;

	Device(Properties p, Kind kind) {
		super(p, q -> new Device(q, kind));
		this.kind = kind;
	}

	/** One that can be on or off. */
	static class Lit extends Device {
		Lit(Properties p, Kind kind) {
			super(p, kind);
			registerDefaultState(defaultBlockState().setValue(LIT, false));
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			super.createBlockStateDefinition(b);
			b.add(LIT);
		}
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return kind.shape.get(s.getValue(FACING));
	}

	@Override
	protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState before, boolean moved) {
		if (!(level instanceof ServerLevel l) || before.is(this)) return;
		Spot.put(l, Spot.fresh(pos, kind.id()));
		l.scheduleTick(pos, this, 1);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState s, @org.jspecify.annotations.Nullable LivingEntity by, ItemStack from) {
		super.setPlacedBy(level, pos, s, by, from);
		if (level instanceof ServerLevel l && by instanceof ServerPlayer p && Spot.at(l, pos) instanceof Spot spot) Spot.put(l, spot.of(p.getUUID()));
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState s, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(s, level, pos, moved);
		Spot was = Spot.remove(level, pos);
		if (was != null) Machines.gone(level, was);
	}

	@Override
	protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
		int again = Machines.tick(level, pos, s, kind);
		if (again > 0) level.scheduleTick(pos, this, again);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack held, BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.TRY_WITH_EMPTY_HAND;
		return kind == Kind.LIGHT_BULB || kind == Kind.SECURITY_CAMERA ? super.useItemOn(held, s, level, pos, p, hand, hit) : use(s, level, pos, p, held);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		return use(s, level, pos, p, ItemStack.EMPTY);
	}

	private InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, ItemStack held) {
		if (level instanceof ServerLevel l && p instanceof ServerPlayer sp) Machines.use(l, pos, s, kind, sp, held);
		return InteractionResult.SUCCESS;
	}
}
