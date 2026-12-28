package dev.livingseasons.beast;

import dev.livingdeer.Deer;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.item.WarmArmor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Hunts in packs. Every wolf bites harder for each one next to it, and the leader's howl drives them all on. */
public class DireWolf extends Beast {
	public static final int DAMAGE = 3, MOST = 3, PACK = 16;
	private static final int EVERY = 600, DRIVEN = 300;

	private boolean leader;
	private int howl = 60;

	public DireWolf(EntityType<? extends DireWolf> type, Level level) {
		super(type, level, 6);
	}

	public static AttributeSupplier.Builder attributes() {
		return attributes(20, DAMAGE, 0.32, 20);
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Deer.class, 60, true, false, null));
	}

	@Override
	protected double sees() {
		return 20;
	}

	@Override
	protected boolean allowed() {
		return SeasonConfig.INSTANCE.predators;
	}

	@Override
	protected @Nullable Vec3 scare(ServerLevel level) {
		return fire(level);
	}

	@Override
	public boolean dares(LivingEntity who, ServerLevel level) {
		return !WarmArmor.holdsTorch(who) && campfire(level, who.blockPosition(), FIRE) == null;
	}

	public boolean leads() {
		return leader;
	}

	/** Bigger, tougher, and the one that howls. */
	public void lead() {
		leader = true;
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(36);
		getAttribute(Attributes.SCALE).setBaseValue(1.25);
		setHealth(getMaxHealth());
	}

	public List<DireWolf> pack() {
		return level().getEntitiesOfClass(DireWolf.class, getBoundingBox().inflate(PACK), w -> w != this && w.isAlive());
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tickCount % 20 == 0) getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(DAMAGE + Math.min(MOST, pack().size()));
		if (!leader || --howl > 0) return;
		// With nobody to hunt it is only heard now and then, at night.
		if (getTarget() != null || Beasts.night(level) && random.nextInt(600) == 0) howl();
	}

	public void howl() {
		howl = EVERY;
		playSound(Beasts.HOWL, 4, 0.95F + random.nextFloat() * 0.1F);
		LivingEntity prey = getTarget();
		if (prey == null) return;
		List<DireWolf> all = pack();
		all.add(this);
		for (DireWolf w : all) {
			w.addEffect(new MobEffectInstance(MobEffects.SPEED, DRIVEN, 0));
			w.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, DRIVEN, 0));
			if (w.getTarget() == null) w.setTarget(prey);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putBoolean("Leader", leader);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		leader = in.getBooleanOr("Leader", false);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.BIG).growlSound().value();
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.BIG).hurtSound().value();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.BIG).deathSound().value();
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.7F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState s) {
		playSound(SoundEvents.WOLF_STEP, 0.15F, 0.8F);
	}
}
