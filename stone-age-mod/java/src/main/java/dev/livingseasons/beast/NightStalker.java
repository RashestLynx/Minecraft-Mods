package dev.livingseasons.beast;

import dev.livingseasons.SeasonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Black as the night, but for its eyes. It never goes where there is light, and is gone by morning. */
public class NightStalker extends Beast {
	/** So much light of torches and fires is too much for it. */
	public static final int LIGHT = 8;

	public NightStalker(EntityType<? extends NightStalker> type, Level level) {
		super(type, level, 8);
	}

	public static AttributeSupplier.Builder attributes() {
		return attributes(24, 6, 0.3, 28);
	}

	@Override
	protected double sees() {
		return 28;
	}

	@Override
	protected boolean allowed() {
		return SeasonConfig.INSTANCE.darkNights;
	}

	public static boolean lit(Level level, BlockPos at) {
		return level.getBrightness(LightLayer.BLOCK, at) >= LIGHT;
	}

	@Override
	public boolean dares(LivingEntity who, ServerLevel level) {
		return !lit(level, BlockPos.containing(who.getEyePosition())) && !lit(level, who.blockPosition());
	}

	@Override
	protected @Nullable Vec3 scare(ServerLevel level) {
		if (!lit(level, blockPosition())) return null;
		// Away from whoever brought the light, or from wherever it is brightest.
		Player near = level.getNearestPlayer(this, 16);
		if (near != null) return near.position();
		BlockPos at = blockPosition(), best = at;
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-3, 0, -3), at.offset(3, 1, 3)))
			if (level.getBrightness(LightLayer.BLOCK, p) > level.getBrightness(LightLayer.BLOCK, best)) best = p.immutable();
		return Vec3.atCenterOf(best);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tickCount % 40 != 0) return;
		if (wild() && !hasCustomName() && !level.isDarkOutside() && level.canSeeSky(blockPosition())) {
			level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(0.5), getZ(), 25, 0.4, 0.5, 0.4, 0.01);
			discard();
		} else if (getTarget() != null && distanceToSqr(getTarget()) < 256) playSound(SoundEvents.WARDEN_HEARTBEAT, 1.2F, 1);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity who) {
		boolean hit = super.doHurtTarget(level, who);
		if (hit && who instanceof LivingEntity e) e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0), this);
		return hit;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return Beasts.WHISPER;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PHANTOM_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PHANTOM_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.65F;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState s) {
	}
}
