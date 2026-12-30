package dev.livingseasons.entity;

import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.world.Seasonal;
import dev.livingseasons.world.Wildfire;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * A dead, dry bush that broke off its root. It weighs next to nothing: the wind rolls it along, it hops over bumps and up a step,
 * and comes to rest against a fence or a wall, where more of them gather. It burns like straw, and falls apart when hit.
 */
public class Tumbleweed extends Entity {
	private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(Tumbleweed.class, EntityDataSerializers.FLOAT);
	/** Ticks until it falls apart by itself, ticks it lasts in water, and in flames. */
	private static final int LASTS = 9000, SOAKS = 200, BURNS = 60;
	/** Blocks from the nearest person at which it is gone. */
	private static final double GONE = 88;

	private final InterpolationHandler smooth = new InterpolationHandler(this, 3);
	/** How it is turned, on the client. */
	public final Quaternionf turned = new Quaternionf(), turnedBefore = new Quaternionf();
	/** Every one catches the wind a little differently. */
	private final double catches;
	private int soaked, burnt;

	public Tumbleweed(EntityType<? extends Tumbleweed> type, Level level) {
		super(type, level);
		catches = 0.8 + random.nextDouble() * 0.4;
		turned.rotationXYZ(random.nextFloat() * 6.28F, random.nextFloat() * 6.28F, random.nextFloat() * 6.28F);
		turnedBefore.set(turned);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(SIZE, 0.8F);
	}

	/** Blocks across. */
	public float size() {
		return entityData.get(SIZE);
	}

	public void setSize(float size) {
		entityData.set(SIZE, size);
		refreshDimensions();
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> what) {
		if (SIZE.equals(what)) refreshDimensions();
		super.onSyncedDataUpdated(what);
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		return EntityDimensions.scalable(size(), size());
	}

	@Override
	public InterpolationHandler getInterpolation() {
		return smooth;
	}

	@Override
	public float maxUpStep() {
		return 1;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean isPushable() {
		return !isRemoved();
	}

	@Override
	protected double getDefaultGravity() {
		return 0.035;
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.NONE;
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel level) blow(level);
		else {
			smooth.interpolate();
			roll(getX() - xo, getZ() - zo);
		}
	}

	/** It turns as far as it has rolled, about an axis square to the way it goes. */
	private void roll(double dx, double dz) {
		turnedBefore.set(turned);
		double far = Math.hypot(dx, dz);
		if (far < 0.001 || far > 4) return;
		turned.premul(new Quaternionf().rotationAxis((float) (far / (size() * 0.5)), (float) (dz / far), 0, (float) (-dx / far))).normalize();
	}

	/** How hard it blows on it: nothing under a roof, little in rain, everything in a sandstorm. */
	private double wind(ServerLevel level) {
		SeasonClock clock = SeasonClock.current;
		BlockPos at = blockPosition();
		if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) > getY() + size() + 0.5) return 0;
		if (clock.sandstorm() && Seasonal.sandy(level.getBiome(at))) return 0.55 + 0.45 * clock.dust();
		return Weather.wind(clock, level.getGameTime(), level.getRainLevel(1)) * (level.isRainingAt(at) ? 0.4 : 1);
	}

	private void blow(ServerLevel level) {
		if (tickCount > LASTS || level.getNearestPlayer(this, GONE) == null) {
			discard();
			return;
		}
		if (isOnFire()) {
			if (++burnt > BURNS) burnUp(level);
		}
		double wind = wind(level);
		Vec3 v = getDeltaMovement();
		double vx = v.x, vy = v.y, vz = v.z;
		if (isInWater()) {
			if (++soaked > SOAKS) {
				fallApart(level, false);
				return;
			}
			vx = vx * 0.9 + SeasonClock.current.windX() * wind * 0.004;
			vz = vz * 0.9 + SeasonClock.current.windZ() * wind * 0.004;
			vy = Math.min(0.08, vy * 0.8 + 0.03);
		} else {
			double push = wind < Weather.ROLLS ? 0 : (0.06 + 0.34 * (wind - Weather.ROLLS)) * catches * 1.35;
			// It gathers speed slowly, and in still air rolls to a stop.
			double grip = push > 0 ? 0.06 : onGround() ? 0.08 : 0.01;
			vx += (SeasonClock.current.windX() * push - vx) * grip;
			vz += (SeasonClock.current.windZ() * push - vz) * grip;
			vy -= getGravity();
			// Never quite round, so it hops, and the faster it goes the higher, but never over a fence.
			double speed = Math.hypot(vx, vz);
			if (onGround() && speed > 0.06 && random.nextInt(7) == 0) vy = Math.min(0.2, 0.06 + speed * (0.3 + random.nextDouble() * 0.4));
		}
		// They do not lie inside one another, so against a fence they become a heap.
		for (Entity e : level.getEntities(this, getBoundingBox(), e -> e instanceof Tumbleweed)) {
			double dx = getX() - e.getX(), dz = getZ() - e.getZ(), r = Math.hypot(dx, dz);
			if (r < 0.01) dx = r = 0.01;
			vx += dx / r * 0.02;
			vz += dz / r * 0.02;
			if (onGround() && Math.hypot(e.getX() - getX(), e.getZ() - getZ()) < size() * 0.5 && getId() > e.getId()) vy = Math.max(vy, 0.16);
		}
		setDeltaMovement(vx, vy, vz);
		move(MoverType.SELF, getDeltaMovement());
		applyEffectsFromBlocks();
		if (horizontalCollision) setDeltaMovement(getDeltaMovement().x * 0.5, getDeltaMovement().y, getDeltaMovement().z * 0.5);
		if (onGround() && !horizontalCollision && Math.hypot(getX() - xo, getZ() - zo) > 0.08 && random.nextInt(50) == 0) playSound(SoundEvents.DEAD_BUSH_IDLE, 0.7F, 0.9F + random.nextFloat() * 0.3F);
	}

	/** In a drought it takes the fire along to the dry grass, like the real ones do. */
	private void burnUp(ServerLevel level) {
		if (SeasonClock.current.drought() > 0.25) Wildfire.ignite(level, getBlockX(), getBlockZ(), 0);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + size() / 2, getZ(), 8, 0.25, 0.25, 0.25, 0.02);
		discard();
	}

	private void fallApart(ServerLevel level, boolean sticks) {
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEAD_BUSH.defaultBlockState()), getX(), getY() + size() / 2, getZ(), 24, size() / 4, size() / 4, size() / 4, 0.05);
		playSound(SoundEvents.GRASS_BREAK, 0.8F, 1.2F);
		int n = sticks ? random.nextInt(3) : 0;
		if (n > 0) spawnAtLocation(level, new ItemStack(Items.STICK, n));
		discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isRemoved()) return false;
		if (source.is(DamageTypeTags.IS_FIRE)) {
			if (!isOnFire()) igniteForSeconds(8);
			return false;
		}
		// Neither a fall nor a cactus hurts something this light.
		if (source.getEntity() == null && source.getDirectEntity() == null && !source.is(DamageTypeTags.IS_EXPLOSION)) return false;
		fallApart(level, !(source.getEntity() instanceof Player p && p.isCreative()));
		return true;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}
}
