package dev.livingseasons.arms;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Everything that is thrown and goes off, and what the launchers shoot. What it carries decides what it does. */
public class ThrownBomb extends ThrowableItemProjectile {
	/** Ticks from the hand to the bang. */
	public static final int FUSE = 80;
	/** Shot from a launcher: it goes off where it hits. */
	private boolean shot;
	private boolean lies;
	/** Who it sticks to, and where on them. */
	private Entity stuck;
	private Vec3 spot = Vec3.ZERO;

	public ThrownBomb(EntityType<? extends ThrownBomb> type, Level level) {
		super(type, level);
	}

	public ThrownBomb(Level level, LivingEntity who, ItemStack s, boolean shot) {
		super(Arms.THROWN_BOMB, who, level, s);
		this.shot = shot;
	}

	@Override
	protected Item getDefaultItem() {
		return Arms.HAND_GRENADE;
	}

	private boolean is(Item i) {
		return getItem().is(i);
	}

	private boolean onImpact() {
		return shot || is(Arms.DYNAMITE) || is(Arms.FIRE_BOTTLE) || is(Arms.ROCKET);
	}

	@Override
	protected double getDefaultGravity() {
		return is(Arms.ROCKET) || lies ? 0 : 0.05;
	}

	@Override
	public void tick() {
		if (stuck != null) {
			if (!stuck.isAlive()) {
				stuck = null;
				lies = false;
			} else {
				setPos(stuck.position().add(spot));
				setDeltaMovement(Vec3.ZERO);
			}
		}
		if (stuck == null) super.tick();
		else baseTick();
		if (level().isClientSide()) {
			if (is(Arms.ROCKET)) for (int i = 0; i < 3; i++) {
				Vec3 at = position().subtract(getDeltaMovement().scale(i / 3.0));
				level().addParticle(i == 0 ? ParticleTypes.FLAME : ParticleTypes.CLOUD, at.x, at.y, at.z, 0, 0, 0);
			} else if (!lies && (is(Arms.DYNAMITE) || is(Arms.FIRE_BOTTLE))) level().addParticle(is(Arms.DYNAMITE) ? ParticleTypes.SMOKE : ParticleTypes.FLAME, getX(), getY() + 0.3, getZ(), 0, 0.02, 0);
			return;
		}
		if (!isRemoved() && tickCount >= (is(Arms.ROCKET) ? 100 : onImpact() ? 200 : FUSE)) goOff();
	}

	@Override
	protected boolean canHitEntity(Entity e) {
		return !lies && super.canHitEntity(e);
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (onImpact() || level().isClientSide()) return;
		if (is(Arms.STICKY_BOMB)) {
			stuck = hit.getEntity();
			spot = position().subtract(stuck.position());
			spot = new Vec3(spot.x * 0.6, Math.clamp(spot.y, 0.2, stuck.getBbHeight()), spot.z * 0.6);
			stick();
		} else setDeltaMovement(getDeltaMovement().multiply(-0.2, 0.2, -0.2));
	}

	private void stick() {
		lies = true;
		setDeltaMovement(Vec3.ZERO);
		playSound(SoundEvents.SLIME_BLOCK_PLACE, 1, 1);
	}

	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		if (onImpact() || lies) return;
		Vec3 out = hit.getDirection().getUnitVec3(), v = getDeltaMovement();
		setPos(hit.getLocation().add(out.scale(0.05)));
		if (is(Arms.STICKY_BOMB)) {
			stick();
			return;
		}
		// It bounces off, weaker every time, until it lies still.
		double in = v.dot(out);
		v = v.subtract(out.scale(in)).scale(0.65).subtract(out.scale(in * 0.35));
		if (out.y > 0 && v.lengthSqr() < 0.012) {
			lies = true;
			v = Vec3.ZERO;
		} else playSound(SoundEvents.CHAIN_HIT, 0.5F, 1.4F);
		setDeltaMovement(v);
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (onImpact() && !level().isClientSide() && !isRemoved()) goOff();
	}

	private void goOff() {
		if (!(level() instanceof ServerLevel level)) return;
		// It stands a little off the wall it hit, or the wall would shield everything from it.
		if (is(Arms.SMOKE_GRENADE)) Senses.smoke(level, position());
		else if (is(Arms.FLASHBANG)) Senses.flash(level, position().add(0, 0.2, 0));
		else if (is(Arms.FIRE_BOTTLE)) burn(level);
		else if (is(Arms.ROCKET)) bang(level, 4.5F, true);
		else if (is(Arms.DYNAMITE)) bang(level, 2.5F, true);
		else bang(level, 3, false);
		discard();
	}

	/** Dynamite and rockets dig. What flies apart into splinters does not. */
	private void bang(ServerLevel level, float power, boolean digs) {
		level.explode(this, getX(), getY() + 0.1, getZ(), power, digs ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE);
	}

	private void burn(ServerLevel level) {
		level.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1, 0.9F);
		level.playSound(null, blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1, 0.8F);
		level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.3, getZ(), 60, 1.2, 0.4, 1.2, 0.05);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(2.5))) if (!e.isSpectator()) {
			e.igniteForSeconds(6);
			e.hurtServer(level, damageSources().thrown(this, getOwner()), 2);
		}
		if (getOwner() instanceof Player p ? !p.mayBuild() : !level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
		BlockPos mid = blockPosition();
		for (BlockPos q : BlockPos.betweenClosed(mid.offset(-2, -1, -2), mid.offset(2, 1, 2))) {
			int dx = q.getX() - mid.getX(), dz = q.getZ() - mid.getZ();
			if (dx * dx + dz * dz > 5 || !level.getBlockState(q).isAir() || !level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP)) continue;
			level.setBlockAndUpdate(q, BaseFireBlock.getState(level, q));
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putBoolean("shot", shot);
		out.putInt("age", tickCount);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		shot = in.getBooleanOr("shot", false);
		tickCount = in.getIntOr("age", 0);
	}

	public static class Bomb extends Item {
		public Bomb(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			ItemStack s = p.getItemInHand(hand);
			if (level instanceof ServerLevel server) {
				Projectile.spawnProjectileFromRotation((l, who, item) -> new ThrownBomb(l, who, item, false), server, s.copyWithCount(1), p, 0, 1.1F, 1);
				boolean burns = s.is(Arms.DYNAMITE) || s.is(Arms.FIRE_BOTTLE);
				server.playSound(null, p.blockPosition(), burns ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 0.7F, 1.3F);
				server.playSound(null, p.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.6F, 0.5F);
			}
			s.consume(1, p);
			return InteractionResult.SUCCESS;
		}
	}
}
