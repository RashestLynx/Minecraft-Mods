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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/**
 * Creeps up without a sound, then leaps. The leap hurts the most. Tangled in a bola it takes raw meat, and one that has
 * been won over carries a saddle, runs faster than any horse and leaps with its rider.
 */
public class Sabertooth extends Companion {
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
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Deer.class, 60, true, false, (who, level) -> !tame()));
	}

	// ---------------------------------------------------------------- winning one over

	@Override
	public boolean eats(ItemStack food) {
		return food.is(DireWolf.FOOD);
	}

	@Override
	protected int meals() {
		return 7;
	}

	/** Longer than a bola holds, so every meal takes another throw. */
	@Override
	protected int hungryAfter() {
		return 240;
	}

	@Override
	protected int growsIn() {
		return 48000;
	}

	@Override
	protected void measure() {
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(isYoung() ? 14 : tame() ? 60 : 36);
		getAttribute(Attributes.SCALE).setBaseValue(isYoung() ? 0.5 : 1);
	}

	@Override
	protected @Nullable String refuses(Player who, ServerLevel level) {
		return isYoung() || hasEffect(Bola.TANGLED) ? null : "tangle";
	}

	@Override
	public boolean dares(LivingEntity who, ServerLevel level) {
		return tame() ? follows(who) : !isYoung();
	}

	@Override
	protected boolean liesDown() {
		return true;
	}

	// ---------------------------------------------------------------- riding

	@Override
	public boolean canUseSlot(EquipmentSlot slot) {
		return slot == EquipmentSlot.SADDLE ? isAlive() && tame() && !isYoung() : super.canUseSlot(slot);
	}

	@Override
	public InteractionResult mobInteract(Player who, InteractionHand hand) {
		ItemStack held = who.getItemInHand(hand);
		if (tame() && !isYoung() && !eats(held)) {
			if (isSaddled() && !isVehicle() && !who.isSecondaryUseActive() && !held.is(Items.SHEARS)) {
				if (!level().isClientSide()) who.startRiding(this);
				return InteractionResult.SUCCESS;
			}
			if (!held.isEmpty()) {
				InteractionResult r = held.interactLivingEntity(who, this, hand);
				if (r.consumesAction()) return r;
			}
		}
		return super.mobInteract(who, hand);
	}

	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		return isSaddled() && getFirstPassenger() instanceof Player p ? p : super.getControllingPassenger();
	}

	@Override
	protected void tickRidden(Player rider, Vec3 input) {
		super.tickRidden(rider, input);
		setRot(rider.getYRot(), rider.getXRot() * 0.3F);
		yRotO = yBodyRot = yHeadRot = getYRot();
		if (rest > 0 && level().isClientSide()) rest--;
		// It leaps where its rider looks.
		if (rider.isJumping() && onGround() && rest == 0) {
			rest = 30;
			Vec3 way = Vec3.directionFromRotation(0, getYRot());
			setDeltaMovement(way.x * 1.15, 0.55, way.z * 1.15);
			needsSync = true;
		}
	}

	@Override
	protected Vec3 getRiddenInput(Player rider, Vec3 input) {
		return new Vec3(rider.xxa * 0.4, 0, rider.zza < 0 ? rider.zza * 0.3 : rider.zza);
	}

	/** Faster than a good horse. */
	@Override
	protected float getRiddenSpeed(Player rider) {
		return (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * 1.1F;
	}

	@Override
	protected void addPassenger(Entity who) {
		super.addPassenger(who);
		if (!level().isClientSide()) setTarget(null);
	}

	/** Where its rider gets off, it stays. */
	@Override
	protected void removePassenger(Entity who) {
		super.removePassenger(who);
		if (!level().isClientSide() && isAlive() && who instanceof Player) order(true);
	}

	/** Falls on its feet, and so does its rider. */
	@Override
	public boolean causeFallDamage(double far, float much, DamageSource source) {
		return !tame() && super.causeFallDamage(far, much, source);
	}

	@Override
	public void tick() {
		super.tick();
		// Whatever it lands on with a rider feels it.
		if (level() instanceof ServerLevel level && getFirstPassenger() instanceof Player rider && !onGround() && tickCount % 5 == 0)
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.6), e -> e != this && e != rider && e.isAlive() && e instanceof net.minecraft.world.entity.monster.Enemy && canAttack(e))) doHurtTarget(level, e);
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
