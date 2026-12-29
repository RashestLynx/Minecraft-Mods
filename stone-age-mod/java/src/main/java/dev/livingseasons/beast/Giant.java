package dev.livingseasons.beast;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.item.Warmth;
import dev.livingseasons.world.SeasonEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The giant of a season. Between its bites it winds up for one big blow, which can be seen coming: get away in time. */
public class Giant extends Beast {
	/** In the order of the seasons. */
	public enum Kind implements StringRepresentable {
		STORM_WOLF(140, 8, 0.33, 2.2, 3, BossEvent.BossBarColor.BLUE),
		EMBER_SABERTOOTH(160, 9, 0.32, 2, 3.5, BossEvent.BossBarColor.RED),
		ELDER_BEAR(220, 11, 0.27, 1.8, 6, BossEvent.BossBarColor.GREEN),
		FROST_MAMMOTH(300, 13, 0.24, 1.6, 7, BossEvent.BossBarColor.WHITE);

		final double health, damage, speed, size;
		/** How far its big blow reaches. */
		public final double reach;
		final BossEvent.BossBarColor color;

		Kind(double health, double damage, double speed, double size, double reach, BossEvent.BossBarColor color) {
			this.health = health;
			this.damage = damage;
			this.speed = speed;
			this.size = size;
			this.reach = reach;
			this.color = color;
		}

		@Override
		public String getSerializedName() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}

		public int season() {
			return ordinal();
		}
	}

	/** Ticks from the first sign to the blow, and between two of them. */
	public static final int WARNING = 26, REST = 150;
	/** From this near people see how much life it has left. */
	private static final double BAR = 48;
	private static final EntityDataAccessor<Boolean> REARS = SynchedEntityData.defineId(Giant.class, EntityDataSerializers.BOOLEAN);

	public final Kind kind;
	private final ServerBossEvent bar;
	private int warning, rest = 80, leaping;
	private boolean called;
	private @Nullable Vec3 mark;

	public Giant(EntityType<? extends Giant> type, Level level, Kind kind) {
		super(type, level, kind.season() == 3 ? 100 : 70);
		this.kind = kind;
		bar = new ServerBossEvent(getDisplayName(), kind.color, BossEvent.BossBarOverlay.PROGRESS);
		// It is this big from the start, not only after its first tick.
		refreshDimensions();
	}

	public static AttributeSupplier.Builder attributes(Kind k) {
		return attributes(k.health, k.damage, k.speed, 32).add(Attributes.SCALE, k.size).add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
			.add(Attributes.ATTACK_KNOCKBACK, k == Kind.FROST_MAMMOTH ? 2 : 1).add(Attributes.STEP_HEIGHT, 1.5);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(REARS, false);
	}

	public boolean rears() {
		return entityData.get(REARS);
	}

	@Override
	protected double sees() {
		return 32;
	}

	@Override
	protected boolean allowed() {
		return SeasonConfig.INSTANCE.seasonBosses;
	}

	@Override
	protected boolean helps(net.minecraft.world.entity.Mob other) {
		return false;
	}

	@Override
	public boolean fireImmune() {
		return kind == Kind.EMBER_SABERTOOTH || super.fireImmune();
	}

	@Override
	public boolean canFreeze() {
		return kind != Kind.FROST_MAMMOTH && super.canFreeze();
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		bar.setProgress(getHealth() / getMaxHealth());
		if (tickCount % 10 == 0) {
			bar.setName(getDisplayName());
			for (ServerPlayer p : java.util.List.copyOf(bar.getPlayers())) if (p.level() != level || p.isRemoved() || p.distanceToSqr(this) > BAR * BAR) bar.removePlayer(p);
			for (ServerPlayer p : level.players()) if (p.distanceToSqr(this) <= BAR * BAR) bar.addPlayer(p);
		}
		// Its season is over, or another one of its kind has already fallen.
		if (tickCount % 20 == 0 && wild() && getTarget() == null && !Giants.may(level, kind)) {
			discard();
			return;
		}
		if (tickCount % 12 == 0) sign(level, position().add(0, getBbHeight() * 0.6, 0), 3, getBbWidth() * 0.4);
		if (leaping > 0) leap(level);
		else if (warning > 0) warn(level);
		else if (rest > 0) rest--;
		else {
			LivingEntity prey = getTarget();
			if (prey != null && !hasEffect(Bola.TANGLED) && hasLineOfSight(prey) && distanceTo(prey) < (kind.season() < 2 ? 16 : kind.reach)) windUp(prey);
		}
		if (kind == Kind.STORM_WOLF && !called && getHealth() < getMaxHealth() / 2) call(level);
	}

	/** The first sign of the big blow. */
	public void windUp(LivingEntity prey) {
		warning = WARNING;
		mark = prey.position();
		entityData.set(REARS, true);
		playSound(voice(), 3, 0.7F);
	}

	private void warn(ServerLevel level) {
		getNavigation().stop();
		LivingEntity prey = getTarget();
		if (prey != null) getLookControl().setLookAt(prey, 30, 30);
		Vec3 at = kind == Kind.STORM_WOLF ? mark : position();
		if (kind != Kind.EMBER_SABERTOOTH) for (int i = 0; i < 14; i++) {
			double turn = Math.PI * 2 * i / 14 + tickCount * 0.1;
			sign(level, at.add(Math.cos(turn) * kind.reach, 0.2, Math.sin(turn) * kind.reach), 1, 0.05);
		}
		if (--warning > 0) return;
		entityData.set(REARS, false);
		rest = REST;
		if (kind == Kind.EMBER_SABERTOOTH) {
			Vec3 way = (prey == null ? mark : prey.position()).subtract(position()).multiply(1, 0, 1);
			double far = way.horizontalDistance();
			if (far > 0.1) way = way.scale(Math.min(1.5, 0.3 + far * 0.13) / far);
			setDeltaMovement(way.x, 0.55, way.z);
			leaping = 40;
		} else strike(level, at);
	}

	private void leap(ServerLevel level) {
		sign(level, position(), 4, 0.6);
		leaping--;
		if (leaping < 36 && onGround() || leaping == 0) {
			leaping = 0;
			strike(level, position());
		}
	}

	/** The big blow itself, on everybody around this place. Those in the air when the ground shakes are lucky. */
	public void strike(ServerLevel level, Vec3 at) {
		sign(level, at.add(0, 0.3, 0), 80, kind.reach * 0.5);
		if (kind == Kind.STORM_WOLF) {
			var bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
			if (bolt != null) {
				bolt.snapTo(at.x, at.y, at.z);
				bolt.setVisualOnly(true);
				bolt.addTag(SeasonEngine.HARMLESS);
				level.addFreshEntity(bolt);
			}
		} else level.playSound(null, at.x, at.y, at.z, kind == Kind.FROST_MAMMOTH ? SoundEvents.GLASS_BREAK : SoundEvents.GENERIC_EXPLODE.value(), getSoundSource(), 1.5F, 0.6F);
		for (LivingEntity who : level.getEntitiesOfClass(LivingEntity.class, net.minecraft.world.phys.AABB.ofSize(at, kind.reach * 2, 5, kind.reach * 2))) {
			if (who == this || who instanceof Beast && !(who instanceof Companion c && c.tame()) || who.position().distanceTo(at) > kind.reach || !who.isAlive()) continue;
			if (kind.season() >= 2 && !who.onGround()) continue;
			if (!who.hurtServer(level, damageSources().mobAttack(this), kind == Kind.ELDER_BEAR ? 8 : 6)) continue;
			switch (kind) {
				case EMBER_SABERTOOTH -> who.igniteForSeconds(4);
				case ELDER_BEAR -> {
					who.push(0, 0.65, 0);
					who.hurtMarked = true;
				}
				case FROST_MAMMOTH -> {
					who.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 2), this);
					if (who instanceof ServerPlayer p && !p.isCreative()) p.setAttached(Warmth.LEFT, Math.max(0, Warmth.left(p) - 0.3F));
				}
				default -> {
				}
			}
		}
	}

	/** Badly hurt, the wolf calls for others. */
	private void call(ServerLevel level) {
		called = true;
		playSound(Beasts.HOWL, 4, 0.7F);
		for (Beast w : Beasts.bring(level, Beasts.DIRE_WOLF, blockPosition(), 2)) w.setTarget(getTarget());
	}

	private void sign(ServerLevel level, Vec3 at, int many, double wide) {
		ParticleOptions what = switch (kind) {
			case STORM_WOLF -> ParticleTypes.ELECTRIC_SPARK;
			case EMBER_SABERTOOTH -> ParticleTypes.FLAME;
			case ELDER_BEAR -> ParticleTypes.CAMPFIRE_COSY_SMOKE;
			case FROST_MAMMOTH -> ParticleTypes.SNOWFLAKE;
		};
		level.sendParticles(what, at.x, at.y, at.z, many, wide, 0.2, wide, 0.02);
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (level() instanceof ServerLevel level && wild()) Giants.fell(level, this);
	}

	@Override
	public void remove(RemovalReason reason) {
		super.remove(reason);
		bar.removeAllPlayers();
	}

	/** It does not vanish the moment somebody steps back from it. */
	@Override
	public boolean removeWhenFarAway(double farSquared) {
		return farSquared > 96 * 96;
	}

	/** Neither a leash nor a boat holds it. */
	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	protected boolean canRide(net.minecraft.world.entity.Entity on) {
		return false;
	}

	public SoundEvent voice() {
		return switch (kind) {
			case STORM_WOLF -> Beasts.HOWL;
			case EMBER_SABERTOOTH -> Beasts.ROAR;
			case ELDER_BEAR -> SoundEvents.POLAR_BEAR_WARNING;
			case FROST_MAMMOTH -> Beasts.TRUMPET;
		};
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return switch (kind) {
			case STORM_WOLF, EMBER_SABERTOOTH -> null;
			case ELDER_BEAR -> SoundEvents.POLAR_BEAR_AMBIENT;
			case FROST_MAMMOTH -> SoundEvents.RAVAGER_AMBIENT;
		};
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return switch (kind) {
			case STORM_WOLF, ELDER_BEAR -> SoundEvents.POLAR_BEAR_HURT;
			case EMBER_SABERTOOTH -> SoundEvents.OCELOT_HURT;
			case FROST_MAMMOTH -> SoundEvents.RAVAGER_HURT;
		};
	}

	@Override
	protected SoundEvent getDeathSound() {
		return voice();
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.55F;
	}
}
