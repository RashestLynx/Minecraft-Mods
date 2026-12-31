package dev.livingseasons.air;

import dev.livingseasons.drive.Fuel;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.lab.Chemistry;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/** A plane that goes where its pilot looks, and a helicopter that also stands still in the air. A bomb fits under either. */
public class Aircraft extends VehicleEntity {
	/** Blocks a tick. Below LIFTS the wings of a plane carry nothing. */
	public static final double FAST = 1.2, CRUISES = 0.6, LIFTS = 0.4, HOVERS = 0.75, CRASHES = 0.6;
	/** Ticks that a full tank lasts. */
	public static final int TANK = 144000;
	/** Ticks in which the second hit has to come. */
	private static final int SURE = 60;

	public static final EntityType<Aircraft> PLANE = type("propeller_plane", 1.5F), HELICOPTER = type("helicopter", 2.2F);
	public static final Item PLANE_ITEM = item("propeller_plane", p -> new Kit(PLANE, p), 1), HELICOPTER_ITEM = item("helicopter", p -> new Kit(HELICOPTER, p), 1);
	/** What they are put together from, at the workbench. */
	public static final List<Item> PARTS = Stream.of("engine", "propeller", "aircraft_wing", "plane_body", "aircraft_tail", "landing_gear", "aircraft_controls", "bomb_rack", "helicopter_cabin", "rotor_blade", "main_rotor", "tail_rotor", "landing_skids").map(n -> item(n, Item::new, 16)).toList();
	public static final SoundEvent PROPELLER = sound("propeller"), ROTOR = sound("rotor");

	/** What the pilot presses. The game itself puts the keys of the one at this computer here. */
	public static Function<LivingEntity, Input> hands = p -> p instanceof ServerPlayer s ? s.getLastClientInput() : Input.EMPTY;
	/** Tells the server that this computer's pilot flew into something. */
	public static Runnable crashed = () -> {
	};

	private static final EntityDataAccessor<Integer> BOMB = SynchedEntityData.defineId(Aircraft.class, EntityDataSerializers.INT);
	/** In hundredths. */
	private static final EntityDataAccessor<Integer> FUEL = SynchedEntityData.defineId(Aircraft.class, EntityDataSerializers.INT);
	/** Where the autopilot is going, if it is on. */
	private static final EntityDataAccessor<java.util.Optional<BlockPos>> AUTO = SynchedEntityData.defineId(Aircraft.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
	private static final EntityDataAccessor<Boolean> RUNS = SynchedEntityData.defineId(Aircraft.class, EntityDataSerializers.BOOLEAN);

	private final InterpolationHandler glide = new InterpolationHandler(this, 3);
	private int fuel, sure, quiet;
	private double speed;
	/** How high the autopilot flies now, whether it comes down, and whether the pilot let go of the keys since it is on. */
	private double holds;
	private boolean lands, free, told;
	/** How fast it is turning, so that no turn begins or ends at once. */
	private float turns, tips;
	private @org.jspecify.annotations.Nullable Vec3 was;
	private Vec3 went = Vec3.ZERO;
	/** How far it leans into a turn, in degrees. */
	public float roll, rollO;

	public Aircraft(EntityType<? extends Aircraft> type, Level level) {
		super(type, level);
	}

	private static EntityType<Aircraft> type(String name, float high) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Aircraft>of(Aircraft::new, MobCategory.MISC).noLootTable().sized(1.8F, high).clientTrackingRange(16).updateInterval(1).build(key));
	}

	public static Item item(String name, Function<Item.Properties, Item> make, int stack) {
		return Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), make, new Item.Properties().stacksTo(stack));
	}

	public static SoundEvent sound(String name) {
		return Registry.register(BuiltInRegistries.SOUND_EVENT, LivingSeasons.id(name), SoundEvent.createVariableRangeEvent(LivingSeasons.id(name)));
	}

	public boolean isPlane() {
		return getType() == PLANE;
	}

	/** 0 for none, otherwise its place in LOADS, from 1. */
	public int bomb() {
		return entityData.get(BOMB);
	}

	public void hang(int bomb) {
		entityData.set(BOMB, bomb);
	}

	public int percent() {
		return entityData.get(FUEL);
	}

	public void fill(int ticks) {
		fuel = Mth.clamp(ticks, 0, TANK);
		entityData.set(FUEL, Mth.ceil(fuel * 100F / TANK));
	}

	public int fuel() {
		return fuel;
	}

	public boolean runs() {
		return entityData.get(RUNS);
	}

	/** Where it went in the last tick, as the server saw it. */
	public Vec3 went() {
		return went;
	}

	/** Every nuke fits under it. tools/gen_aircraft.py draws them in this order. */
	static final java.util.List<Block> LOADS = java.util.List.of(Chemistry.NUKE, Chemistry.HYDROGEN_BOMB, Chemistry.MINI_NUKE, Chemistry.NEUTRON_BOMB, Chemistry.GIANT_NUKE);

	static dev.livingseasons.lab.NukeBlock block(int bomb) {
		return (dev.livingseasons.lab.NukeBlock) LOADS.get(Mth.clamp(bomb, 1, LOADS.size()) - 1);
	}

	private static int radius(int bomb) {
		return block(bomb).radius;
	}

	/** Neither wings nor engines work where there is no air. */
	private boolean powered() {
		return !dev.livingseasons.space.Moon.on(level()) && (percent() > 0 || getControllingPassenger() instanceof Player p && p.isCreative());
	}

	// ---------------------------------------------------------------- flying

	@Override
	public void tick() {
		if (getHurtTime() > 0) setHurtTime(getHurtTime() - 1);
		if (getDamage() > 0) setDamage(getDamage() - 1);
		super.tick();
		glide.interpolate();
		if (isLocalInstanceAuthoritative()) {
			LivingEntity pilot = getControllingPassenger();
			BlockPos to = auto();
			if (to != null && pilot != null && powered()) setDeltaMovement(guided(to));
			else setDeltaMovement(steer(pilot == null ? Input.EMPTY : hands.apply(pilot), pilot == null ? getYRot() : pilot.getYRot(), pilot == null ? 0 : pilot.getXRot(), pilot != null && powered()));
			go();
		} else setDeltaMovement(Vec3.ZERO);
		applyEffectsFromBlocks();
		rollO = roll;
		roll += (Mth.clamp(Mth.wrapDegrees(getYRot() - yRotO) * 9, -40, 40) * (onGround() ? 0 : 1) - roll) * 0.2F;
		if (level() instanceof ServerLevel server) serve(server);
	}

	/** Moves, and finds out whether that went well. */
	public void go() {
		Vec3 v = getDeltaMovement();
		move(MoverType.SELF, v);
		boolean wall = horizontalCollision && v.horizontalDistance() > CRASHES, floor = verticalCollision && v.y < -CRASHES;
		if (!wall && !floor) {
			if (horizontalCollision) speed *= 0.5;
			return;
		}
		speed = 0;
		if (level() instanceof ServerLevel server) crash(server);
		else crashed.run();
	}

	/** Turns it and tells where it goes next. */
	public Vec3 steer(Input keys, float look, float tilt, boolean power) {
		return isPlane() ? plane(keys, look, tilt, power) : helicopter(keys, look, tilt, power);
	}

	private Vec3 plane(Input keys, float look, float tilt, boolean power) {
		boolean ground = onGround(), manned = isVehicle() || power;
		if (power && keys.forward()) speed = Math.min(FAST, speed + 0.014);
		else if (keys.backward()) speed = Math.max(ground ? -0.12 : power ? 0.45 : 0.3, speed - 0.02);
		else if (ground) speed *= 0.96;
		else if (power) speed += Mth.clamp(CRUISES - speed, -0.004, 0.01);
		else if (manned || speed > 0) speed = Math.max(0.3, speed - 0.004);
		if (isInWater()) speed *= 0.8;
		float grip = (float) Mth.clamp(Math.abs(speed) / 0.3, 0, 1);
		if (manned) turn(look, (ground ? 4.5F : 3) * grip);
		// Without speed the wings do not carry it.
		double lift = Mth.clamp((speed - LIFTS + 0.15) / 0.15, 0, 1);
		float nose = !manned ? ground ? 0 : 25 : ground && (speed < LIFTS || tilt > -4) ? 0 : Mth.clamp(tilt, -50, 60);
		if (!power && !ground) nose = speed > 0 ? Math.max(nose, 12) : 0;
		tip(nose, 2.4F);
		double p = Math.toRadians(getXRot()), y = Math.toRadians(getYRot()), flat = Math.cos(p) * speed;
		double up = ground && getXRot() >= 0 ? -0.08 : -Math.sin(p) * speed * lift - (1 - lift) * 0.5;
		// It takes a moment to rise and to sink, but a wheel on the ground stays there.
		double now = getDeltaMovement().y;
		return new Vec3(-Math.sin(y) * flat, high(ground && up <= 0 ? up : now + (up - now) * 0.3), Math.cos(y) * flat);
	}

	private void turn(float to, float most) {
		turns += (Mth.clamp(Mth.wrapDegrees(to - getYRot()) * 0.14F, -most, most) - turns) * 0.3F;
		setYRot(getYRot() + turns);
	}

	private void tip(float to, float most) {
		tips += (Mth.clamp((to - getXRot()) * 0.14F, -most, most) - tips) * 0.3F;
		setXRot(getXRot() + tips);
	}

	private Vec3 helicopter(Input keys, float look, float tilt, boolean power) {
		Vec3 v = getDeltaMovement(), want = Vec3.ZERO;
		float ahead = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0), side = (keys.left() ? 1 : 0) - (keys.right() ? 1 : 0);
		boolean ground = onGround();
		if (power) {
			if (ground && ahead == 0 && side == 0) turns = 0;
			else turn(look, 6);
			// Looking about ahead is flying level.
			double p = Math.toRadians(tilt - Mth.clamp(tilt, -12, 12)), y = Math.toRadians(getYRot());
			double flat = Math.cos(p) * ahead * HOVERS * (ahead < 0 ? 0.5 : 1);
			want = new Vec3(-Math.sin(y) * flat + Math.cos(y) * side * 0.35, -Math.sin(p) * ahead * 0.5 + (keys.jump() ? 0.4 : 0), Math.cos(y) * flat + Math.sin(y) * side * 0.35);
			if (ground && !keys.jump() && want.y <= 0) want = new Vec3(0, -0.08, 0);
			want = new Vec3(want.x, high(want.y), want.z);
		} else want = new Vec3(ground ? 0 : v.x * 0.98, ground ? -0.08 : -0.3, ground ? 0 : v.z * 0.98);
		tip(ground || !power ? 0 : ahead * 13, 1.5F);
		return v.add(want.subtract(v).scale(0.09));
	}

	// ---------------------------------------------------------------- the autopilot

	public @org.jspecify.annotations.Nullable BlockPos auto() {
		return entityData.get(AUTO).orElse(null);
	}

	public void auto(@org.jspecify.annotations.Nullable BlockPos to) {
		entityData.set(AUTO, java.util.Optional.ofNullable(to));
		free = told = false;
	}

	/** Switches it on. */
	public void autopilot(Player p, dev.livingseasons.item.Gps.Pin to) {
		if (!powered()) say(p, "fuel");
		else if (dev.livingseasons.space.Moon.satellites(p.level().getServer()) < 4) tell(p, "weak", dev.livingseasons.space.Moon.satellites(p.level().getServer()));
		else if (isPlane() && onGround() && !runway()) tell(p, "runway");
		else if (covered()) tell(p, "roof");
		else {
			auto(new BlockPos(to.x(), 0, to.z()));
			tell(p, "on", to.name());
		}
	}

	private void tell(Player p, String key, Object... with) {
		p.displayClientMessage(Component.translatable("living_seasons.gps." + key, with), true);
		quiet = 60;
	}

	public void hush() {
		quiet = 50;
	}

	private int top(double x, double z) {
		return level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
	}

	/** Whether leaves or a roof are over it, or right next to it. */
	private boolean covered() {
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (top(getX() + x, getZ() + z) > getY() + 1.5) return true;
		return false;
	}

	/** Whether there is nothing in the way of a take-off straight ahead. */
	private boolean runway() {
		double y = Math.toRadians(getYRot());
		for (int i = 2; i <= 60; i++) for (int s = -2; s <= 2; s += 2) {
			int h = top(getX() - Math.sin(y) * i + Math.cos(y) * s, getZ() + Math.cos(y) * i + Math.sin(y) * s);
			if (h > getY() + Math.max(1, (i - 24) * 0.4) || i < 14 && h < getY() - 1.5) return false;
		}
		return true;
	}

	/** The highest ground from here on that way. */
	private int ridge(float way, double far) {
		int most = top(getX(), getZ());
		double y = Math.toRadians(way);
		for (int i = 6; i <= far; i += 6) most = Math.max(most, top(getX() - Math.sin(y) * i, getZ() + Math.cos(y) * i));
		return most;
	}

	private boolean steep() {
		double y = Math.toRadians(getYRot());
		for (int i = 12; i <= 132; i += 6) if (top(getX() - Math.sin(y) * i, getZ() + Math.cos(y) * i) + 6 > getY() + i * 0.5) return true;
		return false;
	}

	/** Turns it and tells where it goes next, on the way to there. */
	public Vec3 guided(BlockPos to) {
		double dx = to.getX() + 0.5 - getX(), dz = to.getZ() + 0.5 - getZ(), far = Math.hypot(dx, dz);
		float way = dev.livingseasons.item.Gps.way(dx, dz);
		boolean ground = onGround();
		int here = top(getX(), getZ());
		if (isPlane()) {
			double want = Math.min(level().getMaxY() + 50, Math.max(ridge(getYRot(), 132), ridge(way, Math.min(far, 132))) + 45);
			holds = Math.max(want, holds - 0.1);
			if (holds > want + 60) holds = want;
			if (ground || getY() < here + 12) return plane(AHEAD, getYRot(), !ground || speed > LIFTS + 0.1 ? -25 : 0, true);
			// What is too steep to climb over at once it climbs up to in circles. Over the place it goes around it.
			float look = steep() ? getYRot() + 60 : way + 90 - (float) Mth.clamp((far - 60) * 2, -45, 90);
			double up = holds - getY();
			return plane(far > 160 || up > 8 ? AHEAD : Input.EMPTY, look, (float) Mth.clamp(-up * 1.5, -40, 20), true);
		}
		Vec3 v = getDeltaMovement();
		double want = Math.min(level().getMaxY() + 50, ridge(way, Math.min(far, 72)) + 25), flat = Math.min(HOVERS, far * 0.08), rise;
		if (far < 1.5) lands = true;
		else if (far > 6) lands = false;
		if (lands) rise = getY() - here > 8 ? -0.35 : -0.12;
		else {
			rise = Mth.clamp((want - getY()) * 0.08, -0.3, 0.4);
			if (getY() < here + 10 || ridge(way, Math.min(far, 24)) > getY() - 4) flat = 0;
		}
		if (far > 4 && !ground) turn(way, 6);
		else turns *= 0.8F;
		double a = Math.toRadians(way);
		tip(flat > 0.1 ? 12 : 0, 1.5F);
		return v.add(new Vec3(-Math.sin(a) * flat, rise, Math.cos(a) * flat).subtract(v).scale(0.09));
	}

	private static final Input AHEAD = new Input(true, false, false, false, false, false, false);

	/** Whoever presses a key flies by themselves again. */
	private void watch(@org.jspecify.annotations.Nullable ServerPlayer pilot) {
		BlockPos to = auto();
		if (to == null) return;
		if (pilot == null || !powered()) {
			auto(null);
			return;
		}
		Input in = hands.apply(pilot);
		boolean pressed = in.forward() || in.backward() || in.left() || in.right() || in.jump();
		var pin = dev.livingseasons.item.Gps.pins(pilot).target();
		String name = pin == null ? "" : pin.name();
		double far = Math.hypot(to.getX() + 0.5 - getX(), to.getZ() + 0.5 - getZ());
		if (!pressed) free = true;
		else if (free) {
			auto(null);
			tell(pilot, "manual");
			return;
		}
		if (isPlane()) {
			if (far < 80 && !told) {
				told = true;
				tell(pilot, "circles", name);
			}
		} else if (far < 4 && onGround()) {
			auto(null);
			tell(pilot, "landed", name);
			dev.livingseasons.item.Gps.arrived(pilot);
		} else if (far < 4 && above() <= 2 && !level().getFluidState(new BlockPos(getBlockX(), top(getX(), getZ()) - 1, getBlockZ())).isEmpty()) {
			auto(null);
			tell(pilot, "water");
			dev.livingseasons.item.Gps.arrived(pilot);
		}
	}

	private double high(double up) {
		return up > 0 && getY() > level().getMaxY() + 60 ? 0 : up;
	}

	// ---------------------------------------------------------------- what the server minds

	private void serve(ServerLevel level) {
		went = was == null || was.distanceToSqr(position()) > 16 ? Vec3.ZERO : position().subtract(was);
		was = position();
		ServerPlayer pilot = getControllingPassenger() instanceof ServerPlayer p ? p : null;
		boolean on = pilot != null && powered();
		watch(pilot);
		if (on != runs()) entityData.set(RUNS, on);
		if (on && !pilot.isCreative() && (!onGround() || went.lengthSqr() > 1.0E-4)) fill(fuel - 1);
		if (sure > 0) sure--;
		if (quiet > 0) quiet--;
		else if (pilot != null && tickCount % 5 == 0) pilot.displayClientMessage(Component.empty().append(dials(level)).append(dev.livingseasons.item.Gps.dial(pilot)).append(auto() == null ? Component.empty() : Component.literal("  [").append(Component.translatable("living_seasons.gps.auto")).append("]")), true);
	}

	public int above() {
		return Math.max(0, Mth.floor(getY()) - level().getHeight(Heightmap.Types.MOTION_BLOCKING, getBlockX(), getBlockZ()));
	}

	private Component dials(ServerLevel level) {
		int up = above(), fast = (int) Math.round(went.length() * 20), b = bomb();
		if (b == 0) return Component.translatable("living_seasons.aircraft.hud", up, fast, percent());
		Component name = block(b).getName();
		int safe = radius(b) * 2 + 2;
		return up < safe ? Component.translatable("living_seasons.aircraft.hud_low", up, fast, percent(), name, safe) : Component.translatable("living_seasons.aircraft.hud_bomb", up, fast, percent(), name);
	}

	private void say(Player p, String key, Object... with) {
		p.displayClientMessage(Component.translatable("living_seasons.aircraft." + key, with), true);
		quiet = 50;
	}

	/** Lets the bomb go at the second hit, so that nobody does it by mistake. */
	public void drop(ServerPlayer p) {
		int b = bomb();
		if (b == 0 || getControllingPassenger() != p) return;
		if (onGround() || above() < 3) {
			say(p, "ground");
			return;
		}
		if (sure == 0) {
			sure = SURE;
			say(p, "sure");
			level().playSound(null, this, SoundEvents.LEVER_CLICK, SoundSource.NEUTRAL, 1, 1.4F);
			return;
		}
		sure = 0;
		hang(0);
		FallingBomb.drop((ServerLevel) level(), position().add(0, -0.2, 0), went, getYRot(), b);
		level().playSound(null, this, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.NEUTRAL, 1, 0.8F);
		say(p, "away");
	}

	public void crash(ServerLevel level) {
		if (isRemoved()) return;
		level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1, getZ(), 4, 1, 0.6, 1, 0);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 30, 1, 0.6, 1, 0.05);
		level.playSound(null, this, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.NEUTRAL, 1, 1.2F);
		for (Entity e : getPassengers()) e.hurtServer(level, level.damageSources().flyIntoWall(), 8);
		destroy(level, getDropItem());
	}

	@Override
	public void destroy(ServerLevel level, Item item) {
		if (bomb() != 0) spawnAtLocation(level, new ItemStack(block(bomb())));
		hang(0);
		super.destroy(level, item);
	}

	@Override
	public InteractionResult interact(Player p, InteractionHand hand) {
		ItemStack s = p.getItemInHand(hand);
		int load = s.getItem() instanceof net.minecraft.world.item.BlockItem i ? LOADS.indexOf(i.getBlock()) + 1 : 0;
		boolean can = Fuel.isFuel(s);
		boolean off = p.isSecondaryUseActive() && s.isEmpty() && bomb() != 0;
		if (load == 0 && !can && !off) {
			if (p.isSecondaryUseActive()) return InteractionResult.PASS;
			if (level().isClientSide()) return InteractionResult.SUCCESS;
			if (!p.startRiding(this)) return InteractionResult.PASS;
			if (getControllingPassenger() == p) say(p, percent() == 0 && !p.isCreative() ? "fuel" : isPlane() ? "plane" : "helicopter");
			return InteractionResult.CONSUME;
		}
		if (level().isClientSide()) return InteractionResult.SUCCESS;
		if (off) {
			p.getInventory().placeItemBackInInventory(new ItemStack(block(bomb())));
			hang(0);
			level().playSound(null, this, SoundEvents.CHAIN_BREAK, SoundSource.NEUTRAL, 1, 0.8F);
		} else if (load != 0) {
			if (bomb() != 0) say(p, "has_bomb");
			else {
				hang(load);
				s.consume(1, p);
				say(p, "loaded", block(load).getName());
				level().playSound(null, this, SoundEvents.CHAIN_PLACE, SoundSource.NEUTRAL, 1, 0.8F);
			}
		} else if (!s.is(Fuel.JET)) say(p, "wrong");
		else if (fuel > TANK - Fuel.CAN / 2) say(p, "full");
		else {
			fill(fuel + Fuel.CAN);
			Fuel.swap(p, s, Fuel.EMPTY);
			say(p, "fueled", percent());
			level().playSound(null, this, SoundEvents.BUCKET_EMPTY, SoundSource.NEUTRAL, 1, 1.2F);
		}
		return InteractionResult.SUCCESS;
	}

	// ---------------------------------------------------------------- being a vehicle

	@Override
	public @org.jspecify.annotations.Nullable LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected boolean canAddPassenger(Entity who) {
		return getPassengers().size() < 2;
	}

	/** From outside one sees all of it. */
	private static final AttributeModifier VIEW = new AttributeModifier(LivingSeasons.id("aircraft_view"), 6, AttributeModifier.Operation.ADD_VALUE);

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

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity who, EntityDimensions size, float scale) {
		boolean first = getPassengers().indexOf(who) < 1;
		return new Vec3(0, isPlane() ? 1 : 0.75, isPlane() ? first ? 0.62 : -0.3 : first ? 0.45 : -0.15).yRot(-getYRot() * Mth.DEG_TO_RAD);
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
	public float maxUpStep() {
		return 1;
	}

	/** Or a server would think that its pilot cheats. */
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
		return isPlane() ? PLANE_ITEM : HELICOPTER_ITEM;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(getDropItem());
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
		super.defineSynchedData(b);
		b.define(BOMB, 0).define(FUEL, 0).define(RUNS, false).define(AUTO, java.util.Optional.empty());
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putInt("bomb", bomb());
		out.putInt("fuel", fuel);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		hang(Mth.clamp(in.getIntOr("bomb", 0), 0, LOADS.size()));
		fill(in.getIntOr("fuel", 0));
	}

	/** Carried until it is put down on the ground. */
	public static class Kit extends Item {
		private final EntityType<?> type;

		public Kit(EntityType<?> type, Properties props) {
			super(props);
			this.type = type;
		}

		@Override
		public InteractionResult useOn(UseOnContext c) {
			if (c.getClickedFace() != Direction.UP) return InteractionResult.PASS;
			Vec3 at = c.getClickLocation();
			if (!c.getLevel().noCollision(type.getSpawnAABB(at.x, at.y + 0.01, at.z))) return InteractionResult.FAIL;
			if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
			Entity a = type.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
			if (a == null) return InteractionResult.FAIL;
			a.snapTo(at.x, at.y, at.z, c.getRotation(), 0);
			level.addFreshEntity(a);
			level.playSound(null, a, SoundEvents.ANVIL_PLACE, SoundSource.NEUTRAL, 0.4F, 1.3F);
			c.getItemInHand().consume(1, c.getPlayer());
			return InteractionResult.SUCCESS;
		}
	}

	/** From the pilot's computer: drop the bomb, or it flew into something. */
	public record Told(boolean crash) implements CustomPacketPayload {
		public static final Type<Told> TYPE = new Type<>(LivingSeasons.id("aircraft"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Told> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Told::crash, Told::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void init() {
		FallingBomb.init();
		VehicleBench.init();
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			e.accept(PLANE_ITEM);
			e.accept(HELICOPTER_ITEM);
			PARTS.forEach(e::accept);
			e.accept(VehicleBench.BLOCK);
		});
		PayloadTypeRegistry.playC2S().register(Told.TYPE, Told.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Told.TYPE, (told, c) -> {
			ServerPlayer p = c.player();
			if (!(p.getVehicle() instanceof Aircraft a) || a.getControllingPassenger() != p) return;
			if (told.crash()) a.crash(p.level());
			else a.drop(p);
		});
	}
}
