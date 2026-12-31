package dev.livingseasons.drive;

import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What stands on wheels: how it goes over the ground, who sits in it and what lies in it. */
public abstract class Rolling extends VehicleEntity {
	private final InterpolationHandler glide = new InterpolationHandler(this, 3);
	protected final SimpleContainer chest;
	/** For the eye: how far the wheels have gone in blocks, and how it leans on a slope in degrees. */
	public float way, wayO, lean, leanO;

	protected Rolling(EntityType<?> type, Level level, int slots) {
		super(type, level);
		chest = new SimpleContainer(slots) {
			@Override
			public boolean stillValid(Player p) {
				return !isRemoved() && p.distanceToSqr(Rolling.this) < 64;
			}
		};
	}

	public SimpleContainer chest() {
		return chest;
	}

	protected void open(Player p) {
		int rows = chest.getContainerSize() / 9;
		p.openMenu(new SimpleMenuProvider((id, pockets, who) -> new ChestMenu(rows == 6 ? MenuType.GENERIC_9x6 : MenuType.GENERIC_9x3, id, pockets, chest, rows), getDisplayName()));
	}

	@Override
	public void tick() {
		if (getHurtTime() > 0) setHurtTime(getHurtTime() - 1);
		if (getDamage() > 0) setDamage(getDamage() - 1);
		super.tick();
		glide.interpolate();
		drive();
		applyEffectsFromBlocks();
		wayO = way;
		leanO = lean;
		double dx = getX() - xo, dz = getZ() - zo, y = Math.toRadians(getYRot()), ahead = -Math.sin(y) * dx + Math.cos(y) * dz;
		if (Math.abs(ahead) > 3) return;
		way += (float) ahead;
		lean += ((Math.abs(ahead) < 0.03 ? 0 : Mth.clamp((float) -Math.toDegrees(Math.atan2(getY() - yo, Math.abs(ahead))) * Math.signum((float) ahead), -40, 40)) - lean) * 0.25F;
	}

	/** Moves it by a tick, on the side that decides. */
	protected abstract void drive();

	/** Goes along the ground: up a block in a smooth ramp, and down by its own weight. */
	protected void roll(double vx, double vz) {
		double up = climb(vx, vz), fall = onGround() ? -0.08 : Math.max(-1.5, getDeltaMovement().y - 0.08);
		// On the moon it comes off every bump, and floats down again.
		if (dev.livingseasons.space.Moon.on(level()) && !onGround()) fall = Math.max(-1.5, Math.min(getDeltaMovement().y, 0.13) - 0.08 * dev.livingseasons.space.Moon.GRAVITY);
		setDeltaMovement(vx, isInWater() ? Math.max(fall, -0.1) : Double.isNaN(up) ? fall : up, vz);
		move(MoverType.SELF, getDeltaMovement());
	}

	/** How fast it has to rise for what is right ahead, or NaN where there is nothing to climb. */
	private double climb(double vx, double vz) {
		double fast = Math.hypot(vx, vz);
		if (fast < 0.01) return Double.NaN;
		AABB box = getBoundingBox().expandTowards(vx * 6, -0.3, vz * 6);
		double top = Double.NEGATIVE_INFINITY;
		for (var shape : level().getBlockCollisions(this, box)) top = Math.max(top, shape.max(net.minecraft.core.Direction.Axis.Y));
		double high = top - getY();
		if (high > 1.05 || high < -0.3 || !level().noCollision(this, getBoundingBox().move(vx * 6, Math.max(0, high) + 0.02, vz * 4))) return Double.NaN;
		if (high <= 0.01) return onGround() || high < -0.02 ? Double.NaN : 0;
		return Mth.clamp(high * 0.4, 0.12, 0.3);
	}

	protected abstract Vec3 seat(int n);

	protected int seats() {
		return 4;
	}

	@Override
	protected boolean canAddPassenger(Entity who) {
		return getPassengers().size() < seats();
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity who, EntityDimensions size, float scale) {
		return seat(Math.max(0, getPassengers().indexOf(who))).yRot(-getYRot() * Mth.DEG_TO_RAD);
	}

	protected @org.jspecify.annotations.Nullable Player driver() {
		return getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	public @org.jspecify.annotations.Nullable LivingEntity getControllingPassenger() {
		return null;
	}

	/** What lies in it falls out, however it goes. */
	@Override
	public void remove(RemovalReason why) {
		if (!level().isClientSide() && why.shouldDestroy()) Containers.dropContents(level(), this, chest);
		super.remove(why);
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(getDropItem());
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

	@Override
	public boolean causeFallDamage(double far, float times, DamageSource by) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		ContainerHelper.saveAllItems(out, chest.getItems());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		chest.clearContent();
		ContainerHelper.loadAllItems(in, chest.getItems());
	}
}
