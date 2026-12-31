package dev.livingseasons.arms;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Smoke that nobody sees through, and light that blinds. */
public final class Senses {
	public static final double SMOKE = 5, FLASH = 12;
	public static final int SMOKE_LASTS = 300, BLIND = 120;

	private record Cloud(ServerLevel level, Vec3 at, long until) {
		boolean covers(LivingEntity e) {
			return e.level() == level && e.getBoundingBox().getCenter().distanceToSqr(at) < SMOKE * SMOKE;
		}
	}

	private static final List<Cloud> CLOUDS = new ArrayList<>();
	private static final Map<Mob, Long> BLINDED = new WeakHashMap<>();

	private Senses() {
	}

	public static void smoke(ServerLevel level, Vec3 at) {
		CLOUDS.add(new Cloud(level, at, level.getGameTime() + SMOKE_LASTS));
		level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.5F, 0.6F);
	}

	public static void flash(ServerLevel level, Vec3 at) {
		level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.PLAYERS, 4, 1.4F);
		level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), true, true, at.x, at.y, at.z, 3, 0.2, 0.2, 0.2, 0);
		level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 40, 0.2, 0.2, 0.2, 0.3);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(FLASH), e -> e.isAlive() && !e.isSpectator() && e.getEyePosition().distanceTo(at) < FLASH)) {
			if (level.clip(new ClipContext(at, e.getEyePosition(), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() != HitResult.Type.MISS) continue;
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, BLIND, 3));
			e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND, 0));
			if (e instanceof Mob m) BLINDED.put(m, level.getGameTime() + BLIND);
		}
	}

	private static void forget(Mob m) {
		m.setTarget(null);
		m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
		m.getNavigation().stop();
	}

	public static void tick(ServerLevel level) {
		long now = level.getGameTime();
		if (!BLINDED.isEmpty()) BLINDED.entrySet().removeIf(b -> {
			Mob m = b.getKey();
			if (!m.isAlive() || m.level() == level && now >= b.getValue()) return true;
			if (m.level() == level) forget(m);
			return false;
		});
		if (CLOUDS.isEmpty()) return;
		CLOUDS.removeIf(c -> c.level == level && now >= c.until);
		for (Cloud c : CLOUDS) {
			if (c.level != level) continue;
			if (now % 2 == 0) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, false, c.at.x, c.at.y + 1, c.at.z, 7, SMOKE * 0.45, 0.8, SMOKE * 0.45, 0.004);
			for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(c.at, c.at).inflate(40))) {
				LivingEntity t = m.getTarget();
				if (t != null && (c.covers(t) || c.covers(m))) forget(m);
			}
		}
	}

	public static void clear() {
		CLOUDS.clear();
		BLINDED.clear();
	}
}
