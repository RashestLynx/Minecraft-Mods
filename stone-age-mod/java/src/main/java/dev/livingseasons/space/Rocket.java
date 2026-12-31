package dev.livingseasons.space;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.air.Aircraft;
import dev.livingseasons.drive.Fuel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Counts down, climbs until the sky ends, and comes down on the moon, or back home. Satellites leave it on the way up. */
public class Rocket extends VehicleEntity {
	public static final int STANDS = 0, COUNTS = 1, RISES = 2, LANDS = 3;
	/** Cans it holds and uses up, satellites it carries, and ticks of the countdown. */
	public static final int CANS = 4, FLIGHT = 2, ROOM = 4, COUNT = 200;
	/** Blocks a tick at the most, up and down, and how far above the ground it appears. */
	private static final double UP = 2.4, DOWN = 1.6, FROM = 170;
	public static final EntityType<Rocket> ROCKET = type();
	public static final Item ROCKET_ITEM = Aircraft.item("rocket", p -> new Aircraft.Kit(ROCKET, p), 1);
	public static final SoundEvent ROARS = Aircraft.sound("rocket");

	private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(Rocket.class, EntityDataSerializers.INT), FUEL = SynchedEntityData.defineId(Rocket.class, EntityDataSerializers.INT), LOAD = SynchedEntityData.defineId(Rocket.class, EntityDataSerializers.INT);
	private static final AttributeModifier VIEW = new AttributeModifier(LivingSeasons.id("rocket_view"), 12, AttributeModifier.Operation.ADD_VALUE);

	private final InterpolationHandler glide = new InterpolationHandler(this, 3);
	private int time, warned, quiet;
	private double speed;
	private boolean alone;
	/** Where it last took off, on Earth and on the moon. */
	private @org.jspecify.annotations.Nullable BlockPos home, camp;

	public Rocket(EntityType<? extends Rocket> type, Level level) {
		super(type, level);
	}

	private static EntityType<Rocket> type() {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("rocket"));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Rocket>of(Rocket::new, MobCategory.MISC).noLootTable().sized(2, 8).clientTrackingRange(24).updateInterval(1).fireImmune().build(key));
	}

	static void init() {
	}

	public int phase() {
		return entityData.get(PHASE);
	}

	private void phase(int now) {
		entityData.set(PHASE, now);
		time = 0;
	}

	public int fuel() {
		return entityData.get(FUEL);
	}

	public void fuel(int cans) {
		entityData.set(FUEL, Mth.clamp(cans, 0, CANS));
	}

	public int load() {
		return entityData.get(LOAD);
	}

	public void load(int satellites) {
		entityData.set(LOAD, Mth.clamp(satellites, 0, ROOM));
	}

	/** Fire comes out of it. */
	public boolean burns() {
		return phase() >= RISES || phase() == COUNTS && time > COUNT - 60;
	}

	private void tell(String key, Object... with) {
		for (Entity e : getPassengers()) if (e instanceof Player p) Moon.say(p, key, with);
	}

	// ---------------------------------------------------------------- the flight

	@Override
	public void tick() {
		if (getHurtTime() > 0) setHurtTime(getHurtTime() - 1);
		if (getDamage() > 0) setDamage(getDamage() - 1);
		super.tick();
		time++;
		if (!(level() instanceof ServerLevel level)) {
			glide.interpolate();
			return;
		}
		if (warned > 0) warned--;
		if (quiet > 0) quiet--;
		ServerPlayer pilot = getFirstPassenger() instanceof ServerPlayer p ? p : null;
		switch (phase()) {
			case STANDS -> {
				centre(level);
				speed = onGround() ? 0 : Math.max(-1, speed - getGravity());
				move(MoverType.SELF, new Vec3(0, speed - 0.01, 0));
				if (pilot != null && quiet == 0 && tickCount % 10 == 0) tell(fuel() < FLIGHT && !pilot.hasInfiniteMaterials() ? "fuel" : "ready", fuel());
				if (pilot != null && Aircraft.hands.apply(pilot).jump() && quiet < 30) launch(level, pilot);
			}
			case COUNTS -> {
				if (!alone && pilot == null) {
					phase(STANDS);
					return;
				}
				if (time % 20 == 1) {
					tell("count", (COUNT - time) / 20 + 1);
					level.playSound(null, this, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.NEUTRAL, 1, 1);
				}
				if (time > COUNT - 60) smoke(level);
				if (time >= COUNT) {
					phase(RISES);
					speed = 0;
					tell("liftoff");
				}
			}
			case RISES -> {
				speed = Math.min(UP, speed + 0.012);
				climb(level, speed);
				if (time > 30 && time % 5 == 0) tell("rise", Math.max(0, (int) getY() - level.getHeight(Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ())), Math.round(speed * 20));
				if (getY() >= level.getMaxY() + 60) space(level);
			}
			case LANDS -> {
				double left = getY() - ground(level);
				speed = Mth.clamp(left * 0.03 + 0.1, 0.1, DOWN);
				climb(level, -Math.min(speed, Math.max(0.02, left)));
				if (time % 5 == 0) tell("land", Math.max(0, (int) left), Math.round(speed * 20));
				if (left < 0.05 || onGround()) {
					phase(STANDS);
					speed = 0;
					quiet = 60;
					tell(Moon.on(level) ? "moon" : "earth");
					level.playSound(null, this, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.NEUTRAL, 0.5F, 0.6F);
				}
			}
		}
	}

	/** One that is put on a pad stands in its middle. */
	private void centre(ServerLevel level) {
		if (tickCount % 10 != 1 || !onGround()) return;
		BlockPos m = LaunchPad.middle(level, blockPosition());
		if (m != null && (Math.abs(getX() - m.getX() - 0.5) > 0.01 || Math.abs(getZ() - m.getZ() - 0.5) > 0.01)) setPos(m.getX() + 0.5, getY(), m.getZ() + 0.5);
	}

	/** Straight up or down. Nothing but the ground stops it. */
	private void climb(ServerLevel level, double by) {
		if (by > 0) {
			noPhysics = true;
			move(MoverType.SELF, new Vec3(0, by, 0));
			noPhysics = false;
		} else move(MoverType.SELF, new Vec3(0, by, 0));
		smoke(level);
	}

	private double ground(ServerLevel level) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ());
	}

	private void smoke(ServerLevel level) {
		level.sendParticles(ParticleTypes.FLAME, getX(), getY() - 0.4, getZ(), 6, 0.3, 0.3, 0.3, 0.02);
		// Without air smoke does not billow. Only dust flies.
		if (!Moon.on(level)) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() - 0.6, getZ(), 4, 0.7, 0.2, 0.7, 0.02);
		double g = ground(level);
		if (getY() - g > 12) return;
		if (Moon.on(level)) level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Moon.DUST.defaultBlockState()), getX(), g + 0.2, getZ(), 20, 2, 0.1, 2, 0.2);
		else level.sendParticles(ParticleTypes.CLOUD, getX(), g + 0.3, getZ(), 6, 1.5, 0.1, 1.5, 0.12);
		if (tickCount % 10 == 0 && getY() - g < 6) for (Entity e : level.getEntities(this, new AABB(getX() - 2.5, g - 1, getZ() - 2.5, getX() + 2.5, getY() + 0.5, getZ() + 2.5), q -> q instanceof LivingEntity && q.getVehicle() != this)) {
			e.igniteForSeconds(4);
			e.hurtServer(level, level.damageSources().inFire(), 4);
		}
	}

	/** Begins to count, or says why not. */
	public boolean launch(ServerLevel level, @org.jspecify.annotations.Nullable ServerPlayer p) {
		if (phase() != STANDS || !onGround()) return false;
		boolean free = p != null && p.hasInfiniteMaterials();
		String no = level.dimension() != Level.OVERWORLD && !Moon.on(level) ? "where" : !free && fuel() < FLIGHT ? "fuel" : null;
		for (int x = -1; x <= 1 && no == null; x++) for (int z = -1; z <= 1; z++) if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, getBlockX() + x, getBlockZ() + z) > getY() + 1.5) no = "roof";
		if (no == null && p != null && getPassengers().contains(p) && !Moon.on(level) && !Moon.ready(p) && warned == 0) {
			no = "nosuit";
			warned = 200;
		}
		if (no != null) {
			if (p != null) Moon.say(p, no, fuel());
			quiet = 50;
			return false;
		}
		if (!free) fuel(fuel() - FLIGHT);
		alone = getPassengers().isEmpty();
		if (Moon.on(level)) camp = blockPosition();
		else home = blockPosition();
		phase(COUNTS);
		return true;
	}

	/** Out of the sky: first the satellites, then on to the other world, or back down if nobody is in it. */
	private void space(ServerLevel level) {
		var server = level.getServer();
		if (load() > 0 && !Moon.on(level)) {
			Moon.satellites(server, Moon.satellites(server) + load());
			load(0);
			int all = Moon.satellites(server);
			server.getPlayerList().broadcastSystemMessage(Moon.word(all < 4 ? "orbit" : "orbit_all", all), false);
		}
		if (alone && getPassengers().isEmpty()) {
			BlockPos back = spot(level, getBlockX(), getBlockZ());
			setPos(back.getX() + 0.5, getY(), back.getZ() + 0.5);
			phase(LANDS);
			return;
		}
		ServerLevel to = server.getLevel(Moon.on(level) ? Level.OVERWORLD : Moon.MOON);
		if (to == null) {
			phase(LANDS);
			return;
		}
		BlockPos known = Moon.on(level) ? home : camp, at = spot(to, known == null ? getBlockX() : known.getX(), known == null ? getBlockZ() : known.getZ());
		phase(LANDS);
		Vec3 there = new Vec3(at.getX() + 0.5, at.getY() + FROM, at.getZ() + 0.5);
		var riders = java.util.List.copyOf(getPassengers());
		Entity now = teleport(new TeleportTransition(to, there, Vec3.ZERO, getYRot(), 0, TeleportTransition.DO_NOTHING));
		if (now instanceof Rocket r) {
			r.home = home;
			r.camp = camp;
			r.alone = false;
			// Nobody is left behind between two worlds.
			for (Entity who : riders) {
				if (!(who instanceof ServerPlayer p) || p.isRemoved() || !p.isAlive() || p.getVehicle() == r) continue;
				if (p.level() != to) p.teleport(new TeleportTransition(to, there, Vec3.ZERO, p.getYRot(), p.getXRot(), TeleportTransition.DO_NOTHING));
				p.startRiding(r, true, false);
			}
			// They arrived beside their seat, maybe in the next chunk. The land has to wake around the seat, or the rocket hangs in the sky.
			for (Entity who : r.getPassengers()) if (who instanceof ServerPlayer p) to.getChunkSource().move(p);
		}
	}

	/** A pad if there is one, else dry, flat ground near there. */
	public static BlockPos spot(ServerLevel to, int x, int z) {
		BlockPos pad = LaunchPad.near(to, x, z);
		if (pad != null) return pad.above();
		BlockPos best = null;
		int least = Integer.MAX_VALUE;
		for (int i = 0; i < 160 && least > 0; i++) {
			double a = i * 2.4, r = 3.2 * Math.sqrt(i);
			int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r), low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
			to.getChunk(px >> 4, pz >> 4);
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
				int h = to.getHeight(Heightmap.Types.MOTION_BLOCKING, px + dx, pz + dz);
				low = Math.min(low, h);
				high = Math.max(high, h);
			}
			BlockPos p = new BlockPos(px, high, pz);
			var under = to.getBlockState(p.below());
			int bad = (high - low) * 4 + (!to.getFluidState(p.below()).isEmpty() ? 100 : 0) + (under.is(net.minecraft.tags.BlockTags.LEAVES) ? 60 : 0) + i / 40;
			if (bad < least) {
				least = bad;
				best = p;
			}
		}
		return best;
	}

	// ---------------------------------------------------------------- what people do with it

	@Override
	public InteractionResult interact(Player p, InteractionHand hand) {
		ItemStack s = p.getItemInHand(hand);
		boolean fuel = s.is(Moon.ROCKET_FUEL), other = Fuel.isFuel(s), sat = s.is(Moon.SATELLITE), send = p.isSecondaryUseActive() && s.isEmpty();
		if (!fuel && !other && !sat && !send) {
			if (p.isSecondaryUseActive() || phase() != STANDS) return InteractionResult.PASS;
			if (level().isClientSide()) return InteractionResult.SUCCESS;
			// The key that got somebody in should not launch it.
			quiet = 45;
			if (!p.startRiding(this)) return InteractionResult.PASS;
			Moon.say(p, fuel() < FLIGHT && !p.hasInfiniteMaterials() ? "fuel" : "ready", fuel());
			return InteractionResult.CONSUME;
		}
		if (!(level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
		if (phase() != STANDS) return InteractionResult.CONSUME;
		if (other) Moon.say(p, "wrong");
		else if (fuel) {
			if (fuel() >= CANS) Moon.say(p, "full");
			else {
				fuel(fuel() + 1);
				Fuel.swap(p, s, Fuel.EMPTY);
				Moon.say(p, "fueled", fuel());
				level.playSound(null, this, SoundEvents.BUCKET_EMPTY, SoundSource.NEUTRAL, 1, 0.9F);
			}
		} else if (sat) {
			if (load() >= ROOM) Moon.say(p, "sat_full");
			else {
				load(load() + 1);
				s.consume(1, p);
				Moon.say(p, "loaded", load());
				level.playSound(null, this, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.NEUTRAL, 1, 1.2F);
			}
		} else if (load() == 0 || Moon.on(level) || !getPassengers().isEmpty()) Moon.say(p, "alone");
		else if (launch(level, (ServerPlayer) p)) Moon.say(p, "count", COUNT / 20);
		return InteractionResult.SUCCESS;
	}

	@Override
	public void destroy(ServerLevel level, Item item) {
		if (load() > 0) spawnAtLocation(level, new ItemStack(Moon.SATELLITE, load()));
		if (fuel() > 0) spawnAtLocation(level, new ItemStack(Moon.ROCKET_FUEL, fuel()));
		load(0);
		fuel(0);
		super.destroy(level, item);
	}

	/** Not while it flies. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource by, float amount) {
		return phase() == STANDS && super.hurtServer(level, by, amount);
	}

	// ---------------------------------------------------------------- being a vehicle

	@Override
	protected double getDefaultGravity() {
		return 0.05;
	}

	@Override
	protected boolean canAddPassenger(Entity who) {
		return getPassengers().size() < 2 && phase() == STANDS;
	}

	@Override
	protected void addPassenger(Entity who) {
		super.addPassenger(who);
		if (who instanceof ServerPlayer p) p.getAttribute(Attributes.CAMERA_DISTANCE).addOrUpdateTransientModifier(VIEW);
	}

	@Override
	protected void removePassenger(Entity who) {
		super.removePassenger(who);
		if (who instanceof ServerPlayer p) p.getAttribute(Attributes.CAMERA_DISTANCE).removeModifier(VIEW);
	}

	/** Out of the door at its foot, not out of the window. */
	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity who) {
		double a = Math.toRadians(getYRot());
		Vec3 at = position().add(-Math.sin(a) * 2, 0.1, Math.cos(a) * 2);
		return level().noCollision(who, who.getDimensions(who.getPose()).makeBoundingBox(at)) ? at : super.getDismountLocationForPassenger(who);
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity who, EntityDimensions size, float scale) {
		return new Vec3(0, getPassengers().indexOf(who) < 1 ? 4.6 : 3, 0);
	}

	@Override
	public InterpolationHandler getInterpolation() {
		return glide;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean canBeCollidedWith(@org.jspecify.annotations.Nullable Entity by) {
		return phase() == STANDS && !(by instanceof Rocket);
	}

	@Override
	public boolean isFlyingVehicle() {
		return true;
	}

	@Override
	public boolean causeFallDamage(double far, float times, DamageSource by) {
		return false;
	}

	@Override
	protected Item getDropItem() {
		return ROCKET_ITEM;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(ROCKET_ITEM);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
		super.defineSynchedData(b);
		b.define(PHASE, STANDS).define(FUEL, 0).define(LOAD, 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putInt("phase", phase());
		out.putInt("time", time);
		out.putInt("fuel", fuel());
		out.putInt("load", load());
		out.putDouble("speed", speed);
		out.putBoolean("alone", alone);
		out.storeNullable("home", BlockPos.CODEC, home);
		out.storeNullable("camp", BlockPos.CODEC, camp);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		phase(Mth.clamp(in.getIntOr("phase", 0), 0, 3));
		time = in.getIntOr("time", 0);
		fuel(in.getIntOr("fuel", 0));
		load(in.getIntOr("load", 0));
		speed = in.getDoubleOr("speed", 0);
		alone = in.getBooleanOr("alone", false);
		home = in.read("home", BlockPos.CODEC).orElse(null);
		camp = in.read("camp", BlockPos.CODEC).orElse(null);
	}
}
