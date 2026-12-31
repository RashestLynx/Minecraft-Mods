package dev.livingseasons.arms;

import dev.livingseasons.lab.Nukes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Goes straight up, turns over, and comes down where somebody pointed. */
public class Missile extends Entity implements ItemSupplier {
	/** Nearer than this it would get whoever sends it, and further nobody sees where it goes. */
	public static final int NEAR = 64, FAR = 256;

	/** Kept apart from the entity: it flies on, also over land that is asleep. */
	private static final class Flight {
		final ServerLevel level;
		final Missile missile;
		final Vec3 from, over, to;
		final int takes;
		int t;

		Flight(ServerLevel level, Missile missile, Vec3 from, Vec3 to) {
			this.level = level;
			this.missile = missile;
			this.from = from;
			this.to = to;
			double far = from.distanceTo(to);
			over = new Vec3(from.x + (to.x - from.x) * 0.35, Math.max(from.y, to.y) + 50 + far * 0.6, from.z + (to.z - from.z) * 0.35);
			takes = 70 + (int) (far / 3);
		}

		/** Slow at first, then faster and faster. */
		Vec3 at(double t) {
			double f = Math.clamp(t / takes, 0, 1);
			f = 0.35 * f + 0.65 * f * f;
			double g = 1 - f;
			return from.scale(g * g).add(over.scale(2 * f * g)).add(to.scale(f * f));
		}
	}

	private static final List<Flight> FLYING = new ArrayList<>();

	public Missile(EntityType<? extends Missile> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	@Override
	public ItemStack getItem() {
		return new ItemStack(Arms.NUCLEAR_MISSILE);
	}

	/** Where one lands that somebody sends from here, or nothing if there is nothing to hit. */
	public static HitResult aim(Player p) {
		return p.pick(FAR, 1, false);
	}

	public static void send(ServerLevel level, Vec3 from, Vec3 to) {
		Missile m = Arms.MISSILE.create(level, EntitySpawnReason.TRIGGERED);
		if (m == null) return;
		m.snapTo(from.x, from.y, from.z, 0, -90);
		level.addFreshEntity(m);
		FLYING.add(new Flight(level, m, from, to));
		level.playSound(null, BlockPos.containing(from), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 6, 0.5F);
		level.playSound(null, BlockPos.containing(from), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.5F, 1.8F);
	}

	public static int flying(ServerLevel level) {
		return (int) FLYING.stream().filter(f -> f.level == level).count();
	}

	public static void tick(ServerLevel level) {
		if (FLYING.isEmpty()) return;
		for (Flight f : List.copyOf(FLYING)) {
			if (f.level != level) continue;
			Vec3 was = f.at(f.t++), at = f.at(f.t), v = at.subtract(was);
			if (f.t >= f.takes) {
				FLYING.remove(f);
				f.missile.discard();
				Nukes.detonate(level, BlockPos.containing(f.to), Nukes.NUKE);
				continue;
			}
			f.missile.setPos(at);
			f.missile.setDeltaMovement(v);
			f.missile.setYRot((float) Math.toDegrees(Math.atan2(v.x, v.z)));
			f.missile.setXRot((float) Math.toDegrees(Math.atan2(v.y, v.horizontalDistance())));
			Vec3 back = at.subtract(v.normalize().scale(1.6));
			level.sendParticles(ParticleTypes.FLAME, true, true, back.x, back.y, back.z, 6, 0.1, 0.1, 0.1, 0.03);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, back.x, back.y, back.z, 3, 0.15, 0.15, 0.15, 0.005);
			if (f.t % 10 == 0) level.playSound(null, at.x, at.y, at.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 4, 0.5F);
		}
	}

	public static void clear() {
		FLYING.clear();
	}

	@Override
	public void tick() {
		// Moved from outside. One that nobody moves is left over.
		if (!level().isClientSide() && FLYING.stream().noneMatch(f -> f.missile == this)) discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource by, float damage) {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double d) {
		return d < 400 * 400;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
	}

	public static class Launch extends Item {
		public Launch(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			if (!(level instanceof ServerLevel server)) return InteractionResult.CONSUME;
			HitResult hit = aim(p);
			if (hit.getType() != HitResult.Type.BLOCK) {
				p.displayClientMessage(Component.translatable("living_seasons.missile.nothing"), true);
				return InteractionResult.FAIL;
			}
			Vec3 to = ((BlockHitResult) hit).getBlockPos().getCenter();
			double far = to.distanceTo(p.position());
			if (far < NEAR) {
				p.displayClientMessage(Component.translatable("living_seasons.missile.close", NEAR), true);
				return InteractionResult.FAIL;
			}
			Vec3 side = p.getLookAngle().multiply(1, 0, 1).normalize();
			send(server, p.position().add(side.scale(2)).add(0, 1, 0), to);
			p.displayClientMessage(Component.translatable("living_seasons.missile.off", (int) far), true);
			ItemStack s = p.getItemInHand(hand);
			p.getCooldowns().addCooldown(s, 40);
			s.consume(1, p);
			return InteractionResult.SUCCESS_SERVER;
		}
	}
}
