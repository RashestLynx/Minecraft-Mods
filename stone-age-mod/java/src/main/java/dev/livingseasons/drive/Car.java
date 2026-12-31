package dev.livingseasons.drive;

import dev.livingseasons.air.Aircraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Four seats, a trunk, and a motor that burns gasoline. It turns towards where its driver looks, as fast as its wheels let it. */
public class Car extends Rolling {
	/** Blocks a tick, and how much of that it gains and loses in one. */
	public static final double FAST = 0.9, GAINS = 0.012, BRAKES = 0.035, BACK = 0.2;
	private static final EntityDataAccessor<Integer> FUEL = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> RUNS = SynchedEntityData.defineId(Car.class, EntityDataSerializers.BOOLEAN);

	private int fuel, quiet;
	private double speed;
	private float turns;
	private Vec3 was = Vec3.ZERO;
	/** How far the front wheels are turned, for the eye. */
	public float wheel, wheelO;

	public Car(EntityType<? extends Car> type, Level level) {
		super(type, level, 27);
	}

	/** What it holds, and how fast it gets. */
	protected int tank() {
		return Aircraft.TANK;
	}

	protected double fast() {
		return FAST;
	}

	/** What a tick of driving takes. */
	protected int uses() {
		return 1;
	}

	public int left() {
		return fuel;
	}

	public int percent() {
		return entityData.get(FUEL);
	}

	public void fill(int ticks) {
		fuel = Mth.clamp(ticks, 0, tank());
		entityData.set(FUEL, Mth.ceil(fuel * 100F / tank()));
	}

	public boolean runs() {
		return entityData.get(RUNS);
	}

	/** A motor needs air. */
	protected boolean works() {
		return !dev.livingseasons.space.Moon.on(level());
	}

	protected boolean powered() {
		return works() && (percent() > 0 || driver() != null && driver().isCreative());
	}

	@Override
	public @org.jspecify.annotations.Nullable LivingEntity getControllingPassenger() {
		return driver();
	}

	@Override
	protected void drive() {
		if (isLocalInstanceAuthoritative()) {
			Player p = driver();
			steer(p == null ? Input.EMPTY : Aircraft.hands.apply(p), p == null ? getYRot() : p.getYRot(), p != null && powered());
		} else setDeltaMovement(Vec3.ZERO);
		wheelO = wheel;
		double gone = Math.hypot(getX() - xo, getZ() - zo);
		wheel += (Mth.clamp(gone < 0.02 ? 0 : (float) (Mth.wrapDegrees(getYRot() - yRotO) / gone * 6), -32, 32) - wheel) * 0.25F;
		if (level() instanceof ServerLevel level) serve(level);
	}

	/** A tick of driving. */
	public void steer(Input keys, float look, boolean power) {
		if (power && keys.forward()) speed += speed < 0 ? BRAKES : GAINS * (1.3 - speed / fast());
		else if (keys.backward()) speed = speed > 0.03 ? Math.max(0, speed - BRAKES) : power ? Math.max(-BACK, speed - 0.01) : speed * 0.9;
		else speed *= 0.975;
		speed = Mth.clamp(speed, -BACK, fast());
		if (isInWater()) speed *= 0.85;
		if (Math.abs(speed) < 0.004) speed = 0;
		// Standing it does not turn, and at full speed the bends are wide.
		float most = (float) (Mth.clamp(Math.abs(speed) / 0.25, 0, 1) * (6 - 2.5 * Math.abs(speed) / fast()));
		turns += (Mth.clamp(Mth.wrapDegrees(look - getYRot()) * 0.16F, -most, most) - turns) * 0.3F;
		if (speed == 0) turns = 0;
		setYRot(getYRot() + turns);
		double y = Math.toRadians(getYRot()), vx = -Math.sin(y) * speed, vz = Math.cos(y) * speed;
		roll(vx, vz);
		if (horizontalCollision && Math.hypot(getX() - xo, getZ() - zo) < Math.abs(speed) * 0.5) speed *= 0.4;
	}

	protected void serve(ServerLevel level) {
		Vec3 went = was == Vec3.ZERO || was.distanceToSqr(position()) > 16 ? Vec3.ZERO : position().subtract(was);
		was = position();
		double fast = went.horizontalDistance();
		boolean on = driver() != null && powered();
		if (on != runs()) entityData.set(RUNS, on);
		if (on && !driver().isCreative() && fast > 0.01) fill(fuel - uses());
		if (quiet > 0) quiet--;
		else if (driver() != null && tickCount % 5 == 0) driver().displayClientMessage(Component.empty().append(dials(Math.round(fast * 20))).append(dev.livingseasons.item.Gps.dial(driver())), true);
		if (fast < 0.35) return;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.3).expandTowards(went.x, 0, went.z), e -> !e.isPassenger() && !(e instanceof Player) && !(e instanceof TamableAnimal t && t.isTame()) && !(e instanceof net.minecraft.world.entity.animal.equine.AbstractHorse h && h.isTamed()))) {
			if (!e.hurtServer(level, level.damageSources().mobAttack(driver()), (float) (fast * 14))) continue;
			e.push(went.x, 0.35, went.z);
			level.playSound(null, this, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 1, 0.7F);
		}
	}

	protected Component dials(long speed) {
		return Vehicles.word("hud", speed, percent());
	}

	/** Leaves the line over the hotbar to somebody else for a while. */
	public void hush() {
		quiet = 50;
	}

	protected void say(Player p, String key, Object... with) {
		p.displayClientMessage(Vehicles.word(key, with), true);
		quiet = 50;
	}

	@Override
	public InteractionResult interact(Player p, InteractionHand hand) {
		ItemStack s = p.getItemInHand(hand);
		if (level().isClientSide()) return InteractionResult.SUCCESS;
		if (p.isSecondaryUseActive()) open(p);
		else if (Fuel.isFuel(s) && !s.is(Fuel.GASOLINE)) say(p, "wrong");
		else if (!s.is(Fuel.GASOLINE)) {
			if (!p.startRiding(this)) return InteractionResult.PASS;
			if (driver() == p) if (dev.livingseasons.space.Moon.on(level())) dev.livingseasons.space.Moon.say(p, "noair");
			else say(p, powered() ? "car" : "fuel");
		} else if (fuel > Aircraft.TANK - Fuel.CAN / 2) say(p, "full");
		else {
			fill(fuel + Fuel.CAN);
			Fuel.swap(p, s, Fuel.EMPTY);
			say(p, "fueled", percent());
			level().playSound(null, this, SoundEvents.BUCKET_EMPTY, SoundSource.NEUTRAL, 1, 1.2F);
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	protected Vec3 seat(int n) {
		return new Vec3(n % 2 == 0 ? 0.34 : -0.34, 0.72, n < 2 ? 0.02 : -0.72);
	}

	@Override
	protected Item getDropItem() {
		return Vehicles.CAR_ITEM;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
		super.defineSynchedData(b);
		b.define(FUEL, 0).define(RUNS, false);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("fuel", fuel);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		fill(in.getIntOr("fuel", 0));
	}
}
