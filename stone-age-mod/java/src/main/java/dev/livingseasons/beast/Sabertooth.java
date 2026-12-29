package dev.livingseasons.beast;

import dev.livingdeer.Deer;
import dev.livingseasons.SeasonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Creeps up without a sound, then leaps. The leap hurts the most. */
public class Sabertooth extends Beast {
	public static final int DAMAGE = 6, LEAP = 10;
	/** Nearer than this it stops creeping and runs. */
	private static final double CREEPS = 9;
	private static final EntityDataAccessor<Boolean> STALKING = SynchedEntityData.defineId(Sabertooth.class, EntityDataSerializers.BOOLEAN);

	private int rest;
	/** Ticks for which a bite still has the leap behind it. */
	private int leaping;

	public Sabertooth(EntityType<? extends Sabertooth> type, Level level) {
		super(type, level, 10);
	}

	public static AttributeSupplier.Builder attributes() {
		return attributes(36, DAMAGE, 0.31, 24);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(STALKING, false);
	}

	public boolean stalking() {
		return entityData.get(STALKING);
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.addGoal(2, new Leap());
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Deer.class, 60, true, false, null));
	}

	@Override
	protected double sees() {
		return 24;
	}

	@Override
	protected boolean allowed() {
		return SeasonConfig.INSTANCE.predators;
	}

	@Override
	protected Goal attack() {
		return new MeleeAttackGoal(this, 1.4, true) {
			@Override
			public void tick() {
				super.tick();
				LivingEntity prey = getTarget();
				boolean creep = prey != null && !furious() && distanceToSqr(prey) > CREEPS * CREEPS;
				entityData.set(STALKING, creep);
				getNavigation().setSpeedModifier(creep ? 0.7 : 1.4);
			}

			@Override
			public void stop() {
				super.stop();
				entityData.set(STALKING, false);
			}
		};
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (rest > 0) rest--;
		if (leaping > 0 && --leaping == 0) getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(DAMAGE);
	}

	/** Off the ground and at them. */
	public void leapAt(LivingEntity prey) {
		Vec3 way = new Vec3(prey.getX() - getX(), 0, prey.getZ() - getZ());
		double far = way.horizontalDistance();
		if (far > 0.1) way = way.scale(Math.min(1.1, 0.25 + far * 0.13) / far);
		setDeltaMovement(way.x, 0.42, way.z);
		getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(LEAP);
		leaping = 20;
		rest = 100;
		entityData.set(STALKING, false);
		playSound(Beasts.ROAR, 1.6F, 0.95F + random.nextFloat() * 0.1F);
	}

	private class Leap extends Goal {
		Leap() {
			setFlags(EnumSet.of(Flag.JUMP, Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			LivingEntity prey = getTarget();
			if (prey == null || rest > 0 || !onGround() || hasEffect(Bola.TANGLED)) return false;
			double far = distanceToSqr(prey);
			return far > 9 && far < 49 && Math.abs(prey.getY() - getY()) < 3 && hasLineOfSight(prey);
		}

		@Override
		public boolean canContinueToUse() {
			return !onGround() && leaping > 0;
		}

		@Override
		public void start() {
			leapAt(getTarget());
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			LivingEntity prey = getTarget();
			if (prey == null || !(level() instanceof ServerLevel level) || !isWithinMeleeAttackRange(prey)) return;
			doHurtTarget(level, prey);
			leaping = 1;
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.OCELOT_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.OCELOT_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.5F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState s) {
		if (!stalking()) playSound(SoundEvents.WOLF_STEP, 0.15F, 0.7F);
	}
}
