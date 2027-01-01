package dev.livingseasons.drive;

import com.mojang.serialization.Codec;
import dev.livingseasons.air.Aircraft;
import dev.livingseasons.horse.Bond;
import dev.livingseasons.mixin.MobGoals;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A wagon that two horses pull, with room for four, a chariot that they pull faster, with two who stand in it, or a storage trailer behind one horse, donkey or mule. Somebody on
 * the front seat of the wagon drives the horses. Otherwise it follows whoever rides or leads them.
 */
public class Cart extends Rolling {
	/** How far ahead of the wheels the animals go, how far apart, and where the harness tears. */
	private static final double WAGON_POLE = 3.4, TRAILER_POLE = 2.7, CHARIOT_POLE = 2.7, APART = 2.02, TEARS = 9, NEAR = 10;
	private static final EntityDataAccessor<Boolean> HITCHED = SynchedEntityData.defineId(Cart.class, EntityDataSerializers.BOOLEAN);

	/** Who pulls it, for those who look on. */
	private static final EntityDataAccessor<Integer> LEFT = SynchedEntityData.defineId(Cart.class, EntityDataSerializers.INT), RIGHT = SynchedEntityData.defineId(Cart.class, EntityDataSerializers.INT);

	private final List<UUID> team = new ArrayList<>();
	/** Where the middle of the team should be while nobody rides or leads it, and which way it looks. */
	private @org.jspecify.annotations.Nullable Vec3 spot;
	private float heads, turns;
	private double pace;
	private int lost;

	public Cart(EntityType<? extends Cart> type, Level level) {
		super(type, level, type == Vehicles.TRAILER ? 54 : 0);
	}

	/** Two horses, side by side, and somebody who drives them. */
	public boolean isWagon() {
		return getType() == Vehicles.WAGON || isChariot();
	}

	public boolean isChariot() {
		return getType() == Vehicles.CHARIOT;
	}

	/** How many animals it takes. */
	public int needs() {
		return isWagon() ? 2 : 1;
	}

	public boolean hitched() {
		return entityData.get(HITCHED);
	}

	/** Which animal walks on the left, 0, or on the right, 1. */
	public @org.jspecify.annotations.Nullable AbstractHorse puller(int n) {
		return hitched() && level().getEntity(entityData.get(n == 0 ? LEFT : RIGHT)) instanceof AbstractHorse h ? h : null;
	}

	public int team() {
		return team.size();
	}

	private double pole() {
		return isChariot() ? CHARIOT_POLE : isWagon() ? WAGON_POLE : TRAILER_POLE;
	}

	private static Vec3 ahead(float yaw) {
		return Vec3.directionFromRotation(0, yaw);
	}

	@Override
	protected void drive() {
		if (!(level() instanceof ServerLevel level)) {
			setDeltaMovement(Vec3.ZERO);
			return;
		}
		List<AbstractHorse> pull = new ArrayList<>();
		for (UUID id : List.copyOf(team)) {
			if (level.getEntity(id) instanceof AbstractHorse h && h.isAlive() && !Bond.isDown(h)) {
				if (h.distanceTo(this) > TEARS + 3 || !h.isSaddled()) lose(id);
				else pull.add(h);
			} else if (tickCount > 100 && ++lost > 100) lose(id);
		}
		if (pull.size() == team.size()) lost = 0;
		entityData.set(HITCHED, pull.size() == needs());
		if (pull.size() < needs()) {
			for (AbstractHorse h : pull) if (!led(h)) hold(h, slot(position().add(ahead(getYRot()).scale(pole())), getYRot(), 0), getYRot(), Vec3.ZERO);
			spot = null;
			roll(0, 0);
			return;
		}
		entityData.set(LEFT, pull.getFirst().getId());
		entityData.set(RIGHT, pull.size() > 1 ? pull.get(1).getId() : -1);
		pull(pull);
		if (isChariot() && pace > 0.18) mow(level, pull);
	}

	/** The blades on its wheels cut whoever is an enemy and stands beside its way. */
	private void mow(ServerLevel level, List<AbstractHorse> pull) {
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(1.1, 0.2, 1.1), e -> e instanceof Enemy && e.isAlive() && !getPassengers().contains(e))) {
			if (!e.hurtServer(level, driver() == null ? level.damageSources().generic() : level.damageSources().mobAttack(driver()), (float) (4 + pace * 12))) continue;
			Vec3 off = e.position().subtract(position()).normalize();
			e.push(off.x * 0.6, 0.3, off.z * 0.6);
			level.playSound(null, this, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 1, 0.8F);
		}
	}

	/** Whether somebody or something else says where it goes. */
	private static boolean led(AbstractHorse h) {
		return h.isVehicle() || h.isLeashed() || Bond.comes(h);
	}

	private Vec3 slot(Vec3 middle, float yaw, int n) {
		return isWagon() ? middle.add(ahead(yaw - 90).scale(n == 0 ? APART / 2 : -APART / 2)) : middle;
	}

	private void pull(List<AbstractHorse> pull) {
		AbstractHorse first = pull.stream().filter(Cart::led).findFirst().orElse(null);
		if (first != null) {
			spot = null;
			int n = pull.indexOf(first);
			float yaw = first.getYRot();
			Vec3 goes = new Vec3(first.getX() - first.xo, 0, first.getZ() - first.zo), middle = first.position().subtract(slot(Vec3.ZERO, yaw, n));
			for (int i = 0; i < pull.size(); i++) if (i != n) hold(pull.get(i), slot(middle, yaw, i), yaw, stride(i, slot(middle, yaw, i), goes));
		} else {
			if (spot == null) {
				heads = getYRot();
				pace = turns = 0;
				spot = position().add(ahead(heads).scale(pole()));
			}
			Player p = isWagon() ? driver() : null;
			Input keys = p == null ? Input.EMPTY : Aircraft.hands.apply(p);
			double most = pull.stream().mapToDouble(h -> h.getAttributeValue(Attributes.MOVEMENT_SPEED)).min().orElse(0.2) * (isChariot() ? 2.5 : 1.8), behind = 0;
			for (int i = 0; i < pull.size(); i++) behind = Math.max(behind, pull.get(i).position().subtract(slot(spot, heads, i)).horizontalDistance());
			pace += Mth.clamp((keys.forward() ? most : 0) - pace, keys.backward() ? -0.03 : -0.012, 0.01);
			if (pace < 0.004) pace = 0;
			// Where one of them does not get on, the others wait.
			if (behind > 1.2) pace *= 0.7;
			float bend = p == null || pace == 0 ? 0 : (float) (Mth.clamp(pace / 0.15, 0, 1) * (isChariot() ? 4.5 : 3));
			turns += (p == null ? -turns : Mth.clamp(Mth.wrapDegrees(p.getYRot() - heads) * 0.12F, -bend, bend) - turns) * 0.25F;
			heads += turns;
			Vec3 goes = ahead(heads).scale(pace);
			spot = spot.add(goes);
			for (int i = 0; i < pull.size(); i++) hold(pull.get(i), slot(spot, heads, i), heads, stride(i, slot(spot, heads, i), goes));
		}
		Vec3 to = pull.stream().map(AbstractHorse::position).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / pull.size()).subtract(position());
		double far = to.horizontalDistance(), step = far - pole();
		if (far < 0.5) {
			roll(0, 0);
			return;
		}
		setYRot(getYRot() + Mth.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-to.x, to.z)) - getYRot()) * 0.5F, -8, 8));
		// It rolls back only when they push it.
		step = step > 0 ? Math.min(step, 1.2) : step > -0.08 ? 0 : Math.max(step + 0.08, -0.2);
		roll(to.x / far * step, to.z / far * step);
	}

	private final Vec3[] places = new Vec3[2];
	private final int[] when = new int[2];

	/** How far its place moved since the last tick. In a bend the outer one has further to go, so that they stay side by side. */
	private Vec3 stride(int i, Vec3 to, Vec3 goes) {
		Vec3 was = places[i];
		boolean fresh = was != null && when[i] == tickCount - 1 && was.distanceToSqr(to) < 2;
		places[i] = to;
		when[i] = tickCount;
		return fresh ? new Vec3(to.x - was.x, 0, to.z - was.z) : goes;
	}

	/** Has an animal walk to its place in the harness. In it, it goes nowhere by itself, and looks where the team is going. */
	private static void hold(AbstractHorse h, Vec3 to, float yaw, Vec3 goes) {
		h.getNavigation().stop();
		// The game gives these back by itself a moment after it is let go.
		for (Goal.Flag f : List.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP)) ((MobGoals) h).livingSeasons$goals().disableControlFlag(f);
		h.getMoveControl().setWantedPosition(h.getX(), h.getY(), h.getZ(), 0);
		Vec3 off = to.subtract(h.position()), v = h.getDeltaMovement();
		double far = off.horizontalDistance(), most = goes.horizontalDistanceSqr() > 0 ? 0.5 : 0.25, by = far < (most > 0.3 ? 0.01 : 0.12) ? 0 : Math.min(0.3, far * most) / far;
		h.setDeltaMovement(goes.x + off.x * by, v.y, goes.z + off.z * by);
		float turned = h.getYRot() + Mth.clamp(Mth.wrapDegrees(yaw - h.getYRot()), -10, 10);
		h.setYRot(turned);
		h.setYBodyRot(turned);
		h.setYHeadRot(turned);
	}

	private void lose(UUID id) {
		team.remove(id);
		lost = 0;
		level().playSound(null, this, SoundEvents.LEAD_BREAK, SoundSource.NEUTRAL, 1, 0.8F);
		if (driver() != null) driver().displayClientMessage(Vehicles.word("lost"), true);
	}

	/** Hitches up what stands close by, or lets go. */
	public void hitch(ServerLevel level, Player p) {
		var around = level.getEntitiesOfClass(AbstractHorse.class, getBoundingBox().inflate(NEAR), h -> Bond.pulls(p, h) && !team.contains(h.getUUID()) && (h.getControllingPassenger() == null || h.getControllingPassenger() == p));
		var strong = around.stream().filter(h -> !isWagon() || h instanceof Horse).toList();
		var fit = strong.stream().filter(AbstractHorse::isSaddled).filter(h -> level.getEntitiesOfClass(Cart.class, h.getBoundingBox().inflate(TEARS + 4), c -> c.team.contains(h.getUUID())).isEmpty())
			.sorted(Comparator.comparingDouble(this::distanceToSqr)).limit(needs() - team.size()).toList();
		if (fit.isEmpty() && !team.isEmpty()) {
			team.clear();
			entityData.set(HITCHED, false);
			level.playSound(null, this, SoundEvents.LEAD_UNTIED, SoundSource.NEUTRAL, 1, 0.9F);
			p.displayClientMessage(Vehicles.word("unhitched"), true);
			return;
		}
		if (fit.isEmpty()) {
			p.displayClientMessage(Vehicles.word(around.isEmpty() ? "nobody" : strong.isEmpty() ? "no_donkey" : strong.stream().noneMatch(AbstractHorse::isSaddled) ? "no_saddle" : "busy"), true);
			return;
		}
		// On which side somebody already stands, there they go.
		if (team.isEmpty() && fit.size() == 2) {
			Vec3 left = ahead(getYRot() - 90);
			fit = fit.stream().sorted(Comparator.comparingDouble(h -> -h.position().subtract(position()).dot(left))).toList();
		}
		for (AbstractHorse h : fit) {
			team.add(h.getUUID());
			if (h.isLeashed()) h.dropLeash();
		}
		spot = null;
		level.playSound(null, this, SoundEvents.LEAD_TIED, SoundSource.NEUTRAL, 1, 0.9F);
		p.displayClientMessage(Vehicles.word(team.size() < needs() ? "one_more" : "hitched", fit.stream().map(h -> h.getDisplayName().getString()).collect(Collectors.joining(", "))), true);
	}

	@Override
	public InteractionResult interact(Player p, InteractionHand hand) {
		if (!(level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
		if (p.isSecondaryUseActive()) hitch(level, p);
		else if (!isWagon()) open(p);
		else if (!p.startRiding(this)) return InteractionResult.PASS;
		else if (driver() == p) p.displayClientMessage(Vehicles.word(team.size() < needs() ? "no_horse" : "wagon"), true);
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	protected int seats() {
		return isChariot() ? 2 : isWagon() ? 4 : 0;
	}

	@Override
	protected Vec3 seat(int n) {
		if (isChariot()) return new Vec3(n == 0 ? 0.26 : -0.26, 1.35, -0.06);
		return new Vec3(n % 2 == 0 ? 0.36 : -0.36, n < 2 ? 1.3 : 1, n < 2 ? 0.66 : n == 2 ? -0.1 : -0.7);
	}

	@Override
	protected Item getDropItem() {
		return isChariot() ? Vehicles.CHARIOT_ITEM : isWagon() ? Vehicles.WAGON_ITEM : Vehicles.TRAILER_ITEM;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
		super.defineSynchedData(b);
		b.define(HITCHED, false).define(LEFT, -1).define(RIGHT, -1);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.store("team", TEAM, List.copyOf(team));
	}

	private static final Codec<List<UUID>> TEAM = UUIDUtil.CODEC.listOf();

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		team.clear();
		team.addAll(in.read("team", TEAM).orElse(List.of()));
	}
}
