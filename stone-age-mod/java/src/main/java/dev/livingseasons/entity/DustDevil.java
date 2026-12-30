package dev.livingseasons.entity;

import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.world.DryWinds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A little whirlwind of dust over hot, bare ground, no kin to a tornado: it hangs from no cloud, lasts a minute or so and harms
 * nothing. It wanders along with the wind, whirls light things about, and dies where the ground is green, wet or steep.
 */
public class DustDevil extends Entity {
	private static final EntityDataAccessor<Float> POWER = SynchedEntityData.defineId(DustDevil.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> TALL = SynchedEntityData.defineId(DustDevil.class, EntityDataSerializers.FLOAT);
	/** Ticks to rise and to fade. */
	private static final int RISES = 60, FADES = 80;
	/** From this height on it is one of the rare big ones. */
	public static final double BIG = 24;

	private final InterpolationHandler smooth = new InterpolationHandler(this, 3);
	private int age, life;
	/** Somebody asked for it, so it does not mind the weather or the ground. */
	private boolean asked;
	private final double sway;

	public DustDevil(EntityType<? extends DustDevil> type, Level level) {
		super(type, level);
		noPhysics = true;
		life = 500 + random.nextInt(1100);
		sway = random.nextDouble() * Math.PI * 2;
	}

	/** tall: in blocks. */
	public DustDevil form(float tall, boolean asked) {
		entityData.set(TALL, tall);
		this.asked = asked;
		return this;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(POWER, 0F);
		builder.define(TALL, 14F);
	}

	/** 0 to 1. */
	public float power() {
		return entityData.get(POWER);
	}

	public float tall() {
		return entityData.get(TALL);
	}

	/** From the middle to the edge at this share of its height: a slim column that widens a little toward the top. */
	public double radius(double h) {
		return tall() * (0.045 + 0.075 * h);
	}

	/** Miles per hour: around 45 in most, 60 to 78 in a big one. */
	public static double mph(double tall) {
		return tall < BIG ? 35 + 20 * Math.clamp((tall - 4.5) / 5.5, 0, 1) : 60 + 18 * Math.clamp((tall - BIG) / 14, 0, 1);
	}

	/** Seen from above, half turn one way and half the other. */
	public int turns() {
		return (getId() & 1) == 0 ? 1 : -1;
	}

	@Override
	public InterpolationHandler getInterpolation() {
		return smooth;
	}

	@Override
	public void tick() {
		super.tick();
		if (level() instanceof ServerLevel level) wander(level);
		else {
			smooth.interpolate();
			// Players move themselves, each on their own side.
			for (Player p : level().players()) if (p.isLocalPlayer()) tug(p);
		}
	}

	/** From here on it only fades. */
	private void die() {
		life = Math.min(life, age + FADES);
	}

	private void wander(ServerLevel level) {
		if (++age >= life || !level.isPositionEntityTicking(blockPosition())) {
			discard();
			return;
		}
		SeasonClock clock = SeasonClock.current;
		double wind = Weather.wind(clock, level.getGameTime(), level.getRainLevel(1));
		if (age % 10 == 0) {
			BlockPos at = blockPosition();
			double ground = DryWinds.dusty(level, at.getX(), at.getZ());
			if (ground < 0 || !asked && (ground == 0 || Weather.dustDevils(clock, level.getDayTime(), wind, level.getRainLevel(1)) <= 0)) die();
			entityData.set(POWER, (float) Math.clamp(Math.min(age / (double) RISES, (life - age) / (double) FADES), 0, 1));
		}
		// It goes with the wind, but never straight.
		double speed = 0.03 + 0.12 * wind, off = 0.9 * Math.sin(age * 0.021 + sway) + 0.5 * Math.sin(age * 0.057 + sway * 2);
		double dx = (clock.windX() * Math.cos(off) - clock.windZ() * Math.sin(off)) * speed, dz = (clock.windZ() * Math.cos(off) + clock.windX() * Math.sin(off)) * speed;
		double x = getX() + dx, z = getZ() + dz;
		int g = DryWinds.floor(level, Mth.floor(x), Mth.floor(z));
		if (g > getY() + 2.5) {
			// A wall or a cliff breaks it up.
			die();
			return;
		}
		setPos(x, getY() + Math.clamp(g - getY(), -0.25, 0.25), z);
		if (age % 2 == 0 && power() > 0.4) whirl(level);
	}

	/** A big one tugs at whoever stands in it. It hurts nobody, and the small ones only ruffle your hair. */
	private void tug(LivingEntity e) {
		if (tall() < BIG || power() < 0.4 || e.isPassenger() || e instanceof Player p && (p.isCreative() || p.isSpectator())) return;
		double dx = e.getX() - getX(), dz = e.getZ() - getZ(), r = Math.max(0.5, Math.hypot(dx, dz)), high = e.getY() - getY();
		if (r > radius(0.3) + 1.5 || high < -1 || high > 6) return;
		double push = 0.05 * power() * mph(tall()) / 60;
		e.addDeltaMovement(new Vec3((-dz * turns() - dx * 0.4) / r * push, 0, (dx * turns() - dz * 0.4) / r * push));
	}

	/** Dropped things and tumbleweeds go round with it, the faster the stronger it is. */
	private void whirl(ServerLevel level) {
		double reach = radius(0.3) + 1.2;
		if (tall() >= BIG) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(getX() - 6, getY() - 1, getZ() - 6, getX() + 6, getY() + 6, getZ() + 6), e -> !(e instanceof Player))) tug(e);
		for (Entity e : level.getEntities(this, new AABB(getX() - reach, getY() - 1, getZ() - reach, getX() + reach, getY() + 5, getZ() + reach), e -> e instanceof ItemEntity || e instanceof Tumbleweed)) {
			double dx = e.getX() - getX(), dz = e.getZ() - getZ(), r = Math.max(0.3, Math.hypot(dx, dz));
			if (r > reach) continue;
			// Round and round, halfway out, and along with it as it goes.
			double round = 0.22 * power() * mph(tall()) / 45 * turns(), in = Math.clamp((r - reach * 0.5) * 0.2, -0.15, 0.15), high = e.getY() - getY();
			Vec3 v = e.getDeltaMovement();
			e.setDeltaMovement(getX() - xo + (-dz * round - dx * in) / r, high < 3.5 ? Math.min(0.2, v.y * 0.6 + 0.13 * power()) : v.y, getZ() - zo + (dx * round - dz * in) / r);
			e.hurtMarked = true;
		}
	}

	/** How strongly it carries somebody on an elytra, 0 to 1. Real gliders look for them too. */
	public static double lift(Level level, Vec3 at) {
		double most = 0;
		for (DustDevil d : level.getEntitiesOfClass(DustDevil.class, new AABB(at.x - 4, at.y - 50, at.z - 4, at.x + 4, at.y + 4, at.z + 4))) {
			double high = (at.y - d.getY()) / (d.tall() * 1.6);
			if (Math.hypot(at.x - d.getX(), at.z - d.getZ()) < 3.5) most = Math.max(most, 0.7 * d.power() * Math.clamp((1 - high) * 4, 0, 1));
		}
		return most;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}
}
