package dev.livingseasons.drive;

import com.mojang.serialization.Codec;
import dev.livingseasons.air.Aircraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * A steam locomotive on rails that burns coal, and the cars it pulls: one with seats for six, one that holds as much as a
 * large chest. Only the locomotive moves by itself. Its cars are put where they belong behind it.
 */
public class Train extends Rolling {
	/** Blocks a tick, and how much of that it gains and loses in one. */
	public static final double FAST = 0.8, GAINS = 0.006, BRAKES = 0.03, BACK = 0.25;
	/** How many ticks under way a piece of coal lasts, how much goes in, and how many cars it pulls. */
	public static final int COAL = 2400, FULL = COAL * 16, CARS = 8;
	/** From the middle of the locomotive to that of the first car, and from car to car. */
	static final double FIRST = 3.25, EACH = 3, HALF = 1;
	private static final EntityDataAccessor<Integer> FUEL = SynchedEntityData.defineId(Train.class, EntityDataSerializers.INT);
	private static final Codec<List<UUID>> IDS = UUIDUtil.CODEC.listOf();

	private final List<UUID> cars = new ArrayList<>();
	private final Rails rails = new Rails();
	private boolean standing;
	private double speed, chuffs;
	private int quiet, whistled;

	public Train(EntityType<? extends Train> type, Level level) {
		super(type, level, type == Vehicles.FREIGHT ? 54 : 0);
		setNoGravity(true);
	}

	public boolean isLocomotive() {
		return getType() == Vehicles.LOCOMOTIVE;
	}

	public int fuel() {
		return entityData.get(FUEL);
	}

	public void fuel(int n) {
		entityData.set(FUEL, Math.clamp(n, 0, FULL));
	}

	public List<UUID> cars() {
		return cars;
	}

	public double speed() {
		return speed;
	}

	private long percent() {
		return (fuel() * 100L + FULL - 1) / FULL;
	}

	/** It leans as the track does, also while it stands. */
	@Override
	public void tick() {
		float was = lean;
		super.tick();
		leanO = was;
		lean = was + (getXRot() - was) * 0.5F;
	}

	private List<Train> pulled(ServerLevel level) {
		List<Train> out = new ArrayList<>();
		for (UUID id : cars) if (level.getEntity(id) instanceof Train t && t.isAlive()) out.add(t);
		return out;
	}

	private static double behind(int n) {
		return FIRST + EACH * n;
	}

	@Override
	protected void drive() {
		setDeltaMovement(Vec3.ZERO);
		if (!isLocomotive() || !(level() instanceof ServerLevel level)) return;
		if (quiet > 0) quiet--;
		cars.removeIf(id -> level.getEntity(id) instanceof Entity e && !e.isAlive());
		double tail = cars.isEmpty() ? HALF : behind(cars.size() - 1) + HALF;
		if (!standing || !rails.whole(level)) {
			standing = rails.start(level, position(), getYRot());
			if (!standing) {
				speed = 0;
				return;
			}
		}
		Player p = driver();
		Input keys = p == null ? Input.EMPTY : Aircraft.hands.apply(p);
		boolean free = p != null && p.hasInfiniteMaterials(), power = p != null && (fuel() > 0 || free);
		if (power && keys.forward()) speed += speed < 0 ? BRAKES : GAINS * (1.3 - speed / FAST);
		else if (keys.backward()) speed = speed > 0.03 ? speed - BRAKES : power ? Math.max(-BACK, speed - GAINS) : speed * 0.9;
		else speed = speed * 0.99 - Math.copySign(Math.min(Math.abs(speed), 0.001), speed);
		speed = Mth.clamp(speed, -BACK, FAST);
		if (Math.abs(speed) < 0.003) speed = 0;
		// From where the track ends it goes no further, neither with its front nor with its last car.
		double[] room = rails.reach(level, HALF + FAST + 0.2, tail + BACK + 0.2);
		double most = Math.max(0, room[0] - HALF), least = -Math.max(0, room[1] - tail), goes = Mth.clamp(speed, least, most);
		if (goes != speed) {
			if (Math.abs(speed) > 0.1) level.playSound(null, this, SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.5F, 0.6F);
			if (p != null) say(p, "end");
			speed = 0;
		}
		rails.go(goes);
		place(0);
		List<Train> all = pulled(level);
		for (Train t : all) t.put(rails, -behind(cars.indexOf(t.getUUID())));
		if (speed != 0 && !free) fuel(fuel() - 1);
		if (Math.abs(speed) > 0.15) hits(level, p);
		steams(level, p, keys);
		if (p != null && quiet == 0 && tickCount % 5 == 0) p.displayClientMessage(Vehicles.word("train_hud", Math.round(Math.abs(speed) * 20), percent(), cars.size()), true);
	}

	private void place(double far) {
		put(rails, far);
	}

	/** Its front and its back wheels each stand on the track, and it between them. */
	private void put(Rails on, double far) {
		Vec3 a = on.point(far + HALF), b = on.point(far - HALF), d = a.subtract(b);
		setPos(a.add(b).scale(0.5));
		if (d.horizontalDistanceSqr() < 0.01) return;
		setYRot(getYRot() + Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) - getYRot()));
		setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
	}

	/** Who stands on the track gets out of the way, one way or the other. */
	private void hits(ServerLevel level, @Nullable Player p) {
		Vec3 went = Vec3.directionFromRotation(0, getYRot()).scale(speed);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().expandTowards(went.scale(3)).inflate(0.1, 0, 0.1), e -> e.isAlive() && e.getVehicle() == null && !(e instanceof Player) && !(e instanceof TamableAnimal t && t.isTame()))) {
			if (!e.hurtServer(level, p == null ? level.damageSources().generic() : level.damageSources().mobAttack(p), (float) (Math.abs(speed) * 20))) continue;
			e.push(went.x, 0.35, went.z);
			level.playSound(null, this, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 1, 0.7F);
		}
	}

	private void steams(ServerLevel level, @Nullable Player p, Input keys) {
		Vec3 stack = position().add(Vec3.directionFromRotation(0, getYRot()).scale(1.06)).add(0, 2.35, 0);
		chuffs += Math.abs(speed);
		if (chuffs > 1.1) {
			chuffs = 0;
			level.playSound(null, this, Vehicles.CHUFF, SoundSource.NEUTRAL, 0.7F, 0.9F + level.random.nextFloat() * 0.15F);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, stack.x, stack.y, stack.z, 2, 0.08, 0.05, 0.08, 0.015);
		} else if (fuel() > 0 && tickCount % 12 == 0) level.sendParticles(ParticleTypes.SMOKE, stack.x, stack.y, stack.z, 2, 0.05, 0.05, 0.05, 0.01);
		if (p != null && keys.jump() && whistled < tickCount && fuel() > 0) {
			whistled = tickCount + 30;
			level.playSound(null, this, Vehicles.WHISTLE, SoundSource.NEUTRAL, 4, 1);
			level.sendParticles(ParticleTypes.CLOUD, getX(), stack.y, getZ(), 6, 0.1, 0.1, 0.1, 0.03);
		}
	}

	private void say(Player p, String key, Object... with) {
		quiet = 50;
		p.displayClientMessage(Vehicles.word(key, with), true);
	}

	/** Who pulls this car. */
	private @Nullable Train engine(ServerLevel level) {
		return level.getEntitiesOfClass(Train.class, getBoundingBox().inflate(40), t -> t.cars.contains(getUUID())).stream().findFirst().orElse(null);
	}

	/** Behind the last car of a train nearby, or on its own again. @return what there is to say about it */
	public String couple(ServerLevel level) {
		Train by = engine(level);
		if (by != null) {
			// What hung behind it stays behind with it.
			by.cars.subList(by.cars.indexOf(getUUID()), by.cars.size()).clear();
			level.playSound(null, this, SoundEvents.CHAIN_BREAK, SoundSource.NEUTRAL, 1, 0.8F);
			return "uncoupled";
		}
		String why = "no_train";
		for (Train t : level.getEntitiesOfClass(Train.class, getBoundingBox().inflate(34), Train::isLocomotive).stream().sorted(Comparator.comparingDouble(this::distanceToSqr)).toList()) {
			if (!(t.standing && t.rails.whole(level)) && !t.rails.start(level, t.position(), t.getYRot())) continue;
			double to = behind(t.cars.size());
			if (t.rails.reach(level, HALF + 1, to + HALF)[1] < to + HALF - 0.01) {
				if (distanceTo(t) < to + 4) why = "no_track";
				continue;
			}
			if (t.rails.point(-to).distanceTo(position()) > 4) continue;
			if (t.cars.size() >= CARS) return "long";
			t.cars.add(getUUID());
			t.standing = true;
			put(t.rails, -to);
			level.playSound(null, this, SoundEvents.CHAIN_PLACE, SoundSource.NEUTRAL, 1, 0.8F);
			return "coupled";
		}
		return why;
	}

	@Override
	public InteractionResult interact(Player p, InteractionHand hand) {
		if (!(level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
		ItemStack held = p.getItemInHand(hand);
		if (isLocomotive()) {
			int n = held.is(Items.COAL_BLOCK) ? 9 : held.is(Items.COAL) || held.is(Items.CHARCOAL) ? 1 : 0;
			if (n > 0) {
				if (fuel() > FULL - COAL) say(p, "coal_full");
				else {
					held.consume(1, p);
					fuel(fuel() + n * COAL);
					say(p, "coal", percent());
					level.playSound(null, this, SoundEvents.GRAVEL_PLACE, SoundSource.NEUTRAL, 1, 0.8F);
				}
				return InteractionResult.SUCCESS_SERVER;
			}
		} else if (p.isSecondaryUseActive()) {
			say(p, couple(level));
			return InteractionResult.SUCCESS_SERVER;
		}
		if (getType() == Vehicles.FREIGHT) open(p);
		else if (!p.startRiding(this)) return InteractionResult.PASS;
		else if (isLocomotive() && driver() == p) say(p, fuel() > 0 || p.hasInfiniteMaterials() ? "train" : "no_coal");
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	protected int seats() {
		return isLocomotive() ? 2 : getType() == Vehicles.PASSENGER ? 6 : 0;
	}

	@Override
	protected Vec3 seat(int n) {
		double x = n % 2 == 0 ? 0.27 : -0.27;
		return isLocomotive() ? new Vec3(x, 1.15, -0.55) : new Vec3(x, 0.98, n < 2 ? 0.8 : n < 4 ? 0 : -0.82);
	}

	@Override
	protected Item getDropItem() {
		return isLocomotive() ? Vehicles.LOCOMOTIVE_ITEM : getType() == Vehicles.PASSENGER ? Vehicles.PASSENGER_ITEM : Vehicles.FREIGHT_ITEM;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
		super.defineSynchedData(b);
		b.define(FUEL, 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("fuel", fuel());
		out.store("cars", IDS, List.copyOf(cars));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		fuel(in.getIntOr("fuel", 0));
		cars.clear();
		cars.addAll(in.read("cars", IDS).orElse(List.of()));
	}

	/** Goes on rails only. A car that is put down behind a train is part of it at once. */
	public static class Kit extends Item {
		private final EntityType<Train> type;

		public Kit(EntityType<Train> type, Properties props) {
			super(props);
			this.type = type;
		}

		@Override
		public InteractionResult useOn(UseOnContext c) {
			if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
			BlockPos q = Rails.find(level, c.getClickedPos().above());
			if (q == null) q = Rails.find(level, c.getClickedPos());
			Rails on = new Rails();
			Vec3 at = q == null ? null : Vec3.atBottomCenterOf(q).add(0, 0.0625, 0);
			if (at == null || !on.start(level, at, c.getRotation())) {
				if (c.getPlayer() != null) c.getPlayer().displayClientMessage(Vehicles.word("rails"), true);
				return InteractionResult.FAIL;
			}
			Train t = type.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
			if (t == null) return InteractionResult.FAIL;
			on.reach(level, HALF, HALF);
			t.setYRot(c.getRotation());
			t.put(on, 0);
			t.yRotO = t.getYRot();
			level.addFreshEntity(t);
			level.playSound(null, t, SoundEvents.ANVIL_PLACE, SoundSource.NEUTRAL, 0.4F, 1.1F);
			if (!t.isLocomotive() && c.getPlayer() != null) t.say(c.getPlayer(), t.couple(level));
			c.getItemInHand().consume(1, c.getPlayer());
			return InteractionResult.SUCCESS;
		}
	}
}
