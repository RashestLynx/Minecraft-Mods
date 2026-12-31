package dev.livingseasons.castle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/** Throws stones, TNT and fire charges to where whoever uses it looks. The higher they look, the further it goes. Then it has to be wound up again. */
public class Catapult extends Facing {
	public static final BooleanProperty READY = BooleanProperty.create("ready");
	/** Ticks to wind it up, how fast a stone leaves, and how far to the side it can throw. */
	public static final int WINDS = 50, SIDE = 40;
	public static final float SPEED = 1.8F;
	private static final Map<Direction, VoxelShape> SHAPE = turned(Block.box(0, 0, 0, 16, 14, 16));

	Catapult(Properties p) {
		super(p, Catapult::new);
		registerDefaultState(defaultBlockState().setValue(READY, true));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		super.createBlockStateDefinition(b);
		b.add(READY);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE.get(s.getValue(FACING));
	}

	public static boolean throwsIt(ItemStack s) {
		return s.is(Items.COBBLESTONE) || s.is(Items.STONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.TNT) || s.is(Items.FIRE_CHARGE);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack held, BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
		if (!throwsIt(held)) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		if (!s.getValue(READY)) p.displayClientMessage(Component.translatable("living_seasons.castle.catapult_winding"), true);
		else {
			shoot(server, pos, s, p, held.copyWithCount(1), p.getYRot(), p.getXRot());
			held.consume(1, p);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (!level.isClientSide()) p.displayClientMessage(Component.translatable("living_seasons.castle.catapult_needs"), true);
		return InteractionResult.SUCCESS;
	}

	public static Stone shoot(ServerLevel level, BlockPos pos, BlockState s, LivingEntity who, ItemStack what, float yaw, float pitch) {
		float ahead = s.getValue(FACING).toYRot(), turn = ahead + Mth.clamp(Mth.wrapDegrees(yaw - ahead), -SIDE, SIDE);
		// Looking straight at the catapult is a flat throw, looking at the sky a high one.
		float up = Mth.clamp(20 - pitch, 15, 60);
		Stone stone = new Stone(Castle.STONE, level);
		stone.setItem(what);
		stone.setOwner(who);
		stone.setPos(Vec3.atCenterOf(pos).add(0, 1.1, 0));
		stone.setDeltaMovement(Vec3.directionFromRotation(-up, turn).scale(SPEED));
		level.addFreshEntity(stone);
		level.setBlock(pos, s.setValue(READY, false), Block.UPDATE_ALL);
		level.scheduleTick(pos, s.getBlock(), WINDS);
		level.playSound(null, pos, SoundEvents.CROSSBOW_SHOOT, SoundSource.BLOCKS, 2, 0.5F);
		level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.5F, 0.6F);
		return stone;
	}

	@Override
	protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
		if (s.getValue(READY)) return;
		level.setBlock(pos, s.setValue(READY, true), Block.UPDATE_ALL);
		level.playSound(null, pos, SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.BLOCKS, 1, 0.6F);
	}

	/** What flies. */
	public static class Stone extends ThrowableItemProjectile {
		public Stone(EntityType<? extends Stone> type, Level level) {
			super(type, level);
		}

		@Override
		protected Item getDefaultItem() {
			return Items.COBBLESTONE;
		}

		@Override
		protected double getDefaultGravity() {
			return 0.05;
		}

		@Override
		public void tick() {
			super.tick();
			if (level().isClientSide()) level().addParticle(getItem().is(Items.FIRE_CHARGE) ? ParticleTypes.FLAME : ParticleTypes.SMOKE, getX(), getY() + 0.4, getZ(), 0, 0, 0);
			else if (tickCount > 400) discard();
		}

		@Override
		protected boolean canHitEntity(Entity e) {
			return (e != getOwner() || tickCount > 20) && super.canHitEntity(e);
		}

		@Override
		protected void onHit(HitResult hit) {
			super.onHit(hit);
			if (!(level() instanceof ServerLevel level) || isRemoved()) return;
			boolean tnt = getItem().is(Items.TNT), fire = getItem().is(Items.FIRE_CHARGE);
			// A little back from the wall, or the wall would shield everything from it.
			Vec3 at = hit.getLocation().subtract(getDeltaMovement().normalize().scale(0.3));
			discard();
			level.explode(this, null, null, at.x, at.y, at.z, tnt ? 4 : fire ? 1.5F : 2.2F, fire, Level.ExplosionInteraction.TNT);
		}
	}
}
