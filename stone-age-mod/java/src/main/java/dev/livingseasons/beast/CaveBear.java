package dev.livingseasons.beast;

import dev.livingseasons.SeasonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Leaves people alone until they come close, and then hardly anything stops it. */
public class CaveBear extends Beast {
	public static final int NEAR = 8, NEAR_AT_NIGHT = 12;

	public CaveBear(EntityType<? extends CaveBear> type, Level level) {
		super(type, level, 15);
	}

	public static AttributeSupplier.Builder attributes() {
		return attributes(60, 9, 0.26, 20).add(Attributes.KNOCKBACK_RESISTANCE, 0.7).add(Attributes.ATTACK_KNOCKBACK, 1);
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
	public boolean dares(LivingEntity who, ServerLevel level) {
		if (who == getTarget()) return true;
		int near = Beasts.night(level) ? NEAR_AT_NIGHT : NEAR;
		return distanceToSqr(who) < near * near;
	}

	@Override
	public void setTarget(@Nullable LivingEntity who) {
		if (who != null && getTarget() == null && !level().isClientSide()) playSound(SoundEvents.POLAR_BEAR_WARNING, 1.5F, 0.7F);
		super.setTarget(who);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.POLAR_BEAR_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.POLAR_BEAR_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.POLAR_BEAR_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.75F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState s) {
		playSound(SoundEvents.POLAR_BEAR_STEP, 0.2F, 0.8F);
	}
}
