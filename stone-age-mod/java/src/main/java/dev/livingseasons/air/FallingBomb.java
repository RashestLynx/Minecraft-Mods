package dev.livingseasons.air;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.lab.Nukes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A bomb on its way down. It keeps the pace of what dropped it, and goes off at the first thing it hits. */
public class FallingBomb extends Entity {
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(FallingBomb.class, EntityDataSerializers.INT);
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("falling_bomb"));
	public static final EntityType<FallingBomb> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
		EntityType.Builder.<FallingBomb>of(FallingBomb::new, MobCategory.MISC).noLootTable().sized(0.6F, 0.6F).fireImmune().clientTrackingRange(16).updateInterval(1).build(KEY));
	private static final SoundEvent WHISTLES = Aircraft.sound("bomb_falls");
	private static final double PULL = 0.045, DRAG = 0.99;

	public FallingBomb(EntityType<? extends FallingBomb> type, Level level) {
		super(type, level);
	}

	static void init() {
	}

	public static void drop(ServerLevel level, Vec3 at, Vec3 pace, float yaw, int kind) {
		FallingBomb b = TYPE.create(level, EntitySpawnReason.TRIGGERED);
		if (b == null) return;
		b.snapTo(at.x, at.y, at.z, yaw, 0);
		b.setDeltaMovement(pace);
		b.is(kind);
		level.addFreshEntity(b);
		level.playSound(null, b, WHISTLES, SoundSource.NEUTRAL, 5, 1);
	}

	public void is(int kind) {
		entityData.set(KIND, kind);
	}

	/** Which bomb it is: its place in Aircraft.LOADS, from 1. */
	public int kind() {
		return entityData.get(KIND);
	}

	@Override
	public void tick() {
		super.tick();
		Vec3 v = getDeltaMovement().add(0, -PULL, 0).scale(DRAG), from = position(), to = from.add(v);
		setDeltaMovement(v);
		if (level() instanceof ServerLevel server) {
			BlockHitResult hit = server.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
			if (hit.getType() != HitResult.Type.MISS) {
				discard();
				Nukes.detonate(server, BlockPos.containing(hit.getLocation().subtract(v.normalize().scale(0.1))), Aircraft.block(kind()).radius, Aircraft.block(kind()).breaks);
				return;
			}
			if (getY() < server.getMinY() - 20) discard();
		}
		setPos(to);
		// The nose follows the way it falls.
		setXRot((float) (Mth.atan2(-v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG));
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource by, float much) {
		return false;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
		b.define(KIND, 1);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putInt("kind", kind());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		entityData.set(KIND, in.getIntOr("kind", in.getBooleanOr("hydrogen", false) ? 2 : 1));
	}
}
