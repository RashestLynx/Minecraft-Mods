package dev.livingseasons.feral;

import dev.livingseasons.arms.Arms;
import dev.livingseasons.arms.Gear;
import dev.livingseasons.arms.ThrownBomb;
import dev.livingseasons.beast.Bola;
import dev.livingseasons.gun.Gun;
import dev.livingseasons.gun.Guns;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;

/**
 * How the people of the later ages fight. Bronze: shields. Iron: they surround you, and ride around you. Steel: they keep
 * away and load behind cover. Electric: grenades, and only one of them loads at a time. Modern: half of them come from
 * behind. Atomic: all of it, and they never save themselves.
 */
final class Tactics {
	private Tactics() {
	}

	private static boolean held(Feral f) {
		return f.hasEffect(Bola.TANGLED);
	}

	private static double flat(Vec3 a, Vec3 b) {
		return Math.hypot(a.x - b.x, a.z - b.z);
	}

	/** Holds the shield up for a while and then opens up to strike. */
	static final class Guard extends Goal {
		private final Feral f;
		private int next;

		Guard(Feral f) {
			this.f = f;
		}

		@Override
		public boolean canUse() {
			LivingEntity who = f.getTarget();
			return who != null && who.isAlive() && f.tickCount >= next && f.getOffhandItem().has(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS) && f.distanceToSqr(who) < 12 * 12;
		}

		@Override
		public boolean canContinueToUse() {
			return f.getTarget() != null && f.tickCount < next;
		}

		@Override
		public void start() {
			next = f.tickCount + 25 + f.getRandom().nextInt(25);
			f.startUsingItem(InteractionHand.OFF_HAND);
		}

		@Override
		public void stop() {
			f.stopUsingItem();
			next = f.tickCount + 20 + f.getRandom().nextInt(20);
		}
	}

	/** Everybody goes to their own side first, and then they strike. */
	static final class Surround extends Goal {
		private final Feral f;
		private int until, next;

		Surround(Feral f) {
			this.f = f;
			setFlags(EnumSet.of(Flag.MOVE));
		}

		private @Nullable Vec3 place() {
			LivingEntity who = f.getTarget();
			if (who == null) return null;
			List<Feral> band = f.band();
			int at = band.indexOf(f);
			if (band.size() < 2 || at < 0) return null;
			double a = Math.PI * 2 * at / band.size();
			return who.position().add(Math.cos(a) * 4, 0, Math.sin(a) * 4);
		}

		@Override
		public boolean canUse() {
			LivingEntity who = f.getTarget();
			if (who == null || f.tickCount < next || held(f)) return false;
			double d = f.distanceTo(who);
			return d > 3 && d < 16 && place() != null;
		}

		@Override
		public boolean canContinueToUse() {
			Vec3 to = place();
			return to != null && f.tickCount < until && flat(f.position(), to) > 1.5;
		}

		@Override
		public void start() {
			until = f.tickCount + 80;
		}

		@Override
		public void tick() {
			Vec3 to = place();
			if (to != null && f.tickCount % 5 == 0) f.getNavigation().moveTo(to.x, to.y, to.z, 1.25);
			if (f.getTarget() != null) f.getLookControl().setLookAt(f.getTarget());
		}

		@Override
		public void stop() {
			next = f.tickCount + 120;
			f.getNavigation().stop();
		}
	}

	/** On horseback around the one they are after, and arrows all the while. */
	static final class Circle extends Goal {
		private static final double AWAY = 11;
		private final Feral f;
		private final int way;
		private int shot;

		Circle(Feral f) {
			this.f = f;
			way = f.getId() % 2 == 0 ? 1 : -1;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return f.isPassenger() && f.getTarget() != null && f.getTarget().isAlive() && !held(f);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			f.setAggressive(true);
			shot = f.tickCount + 30;
		}

		@Override
		public void stop() {
			f.setAggressive(false);
			f.stopUsingItem();
		}

		@Override
		public void tick() {
			LivingEntity who = f.getTarget();
			if (who == null) return;
			f.getLookControl().setLookAt(who, 60, 60);
			if (f.tickCount % 8 == 0) {
				double a = Math.atan2(f.getZ() - who.getZ(), f.getX() - who.getX()) + way * 0.7;
				Vec3 to = who.position().add(Math.cos(a) * AWAY, 0, Math.sin(a) * AWAY);
				f.getNavigation().moveTo(to.x, to.y, to.z, 1.6);
			}
			if (!f.isUsingItem() && f.tickCount > shot - 20) f.startUsingItem(ProjectileUtil.getWeaponHoldingHand(f, net.minecraft.world.item.Items.BOW));
			if (f.tickCount < shot || !f.getSensing().hasLineOfSight(who) || f.distanceTo(who) > 24) return;
			f.stopUsingItem();
			f.performRangedAttack(who, 1);
			shot = f.tickCount + 40;
		}
	}

	static final class Gunfight extends Goal {
		private final Feral f;
		private final Gun gun;
		private final int shots;
		private int left, burst, next, loaded, moved, thrown;
		private @Nullable Vec3 cover;
		/** Once in a life the badly hurt look for cover first. */
		private boolean saved;

		Gunfight(Feral f) {
			this.f = f;
			gun = (Gun) f.kind.weapon();
			shots = left = Math.min(gun.kind.shots(), Math.max(6, f.kind.burst * 5));
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		boolean loading() {
			return loaded > 0;
		}

		@Override
		public boolean canUse() {
			return f.getTarget() != null && f.getTarget().isAlive() && !held(f);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			f.setAggressive(true);
			next = f.tickCount + 15 + f.getRandom().nextInt(15);
			thrown = f.tickCount + 60 + f.getRandom().nextInt(100);
		}

		@Override
		public void stop() {
			f.setAggressive(false);
			f.getNavigation().stop();
		}

		private int age() {
			return f.kind.age;
		}

		/** A place nearby where the other one cannot see them, or at least further away. */
		private @Nullable Vec3 hide(LivingEntity who) {
			Vec3 best = null;
			for (int i = 0; i < 16; i++) {
				Vec3 at = DefaultRandomPos.getPos(f, 10, 3);
				if (at == null || flat(at, who.position()) < 5 || best != null && at.distanceToSqr(f.position()) > best.distanceToSqr(f.position())) continue;
				if (f.level().clip(new ClipContext(who.getEyePosition(), at.add(0, 1.4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, f)).getType() != HitResult.Type.MISS) best = at;
			}
			return best != null ? best : DefaultRandomPos.getPosAway(f, 8, 3, who.position());
		}

		private void load(LivingEntity who) {
			loaded = f.tickCount + Math.round(gun.kind.reload() * 20) + 10;
			burst = 0;
			cover = hide(who);
			f.level().playSound(null, f.blockPosition(), Guns.SOUNDS.get("reload"), SoundSource.HOSTILE, 0.9F, 1);
		}

		private boolean othersLoad(List<Feral> band) {
			for (Feral o : band) if (o != f) for (var g : o.goals()) if (g.getGoal() instanceof Gunfight fight && fight.loading()) return true;
			return false;
		}

		@Override
		public void tick() {
			LivingEntity who = f.getTarget();
			if (who == null || !(f.level() instanceof ServerLevel level)) return;
			boolean sees = f.getSensing().hasLineOfSight(who);
			double far = f.distanceTo(who);
			f.getLookControl().setLookAt(who, 40, 40);
			if (loaded > 0) {
				if (cover != null && f.getNavigation().isDone() && flat(f.position(), cover) > 1.2) f.getNavigation().moveTo(cover.x, cover.y, cover.z, 1.3);
				if (f.tickCount < loaded) return;
				loaded = 0;
				left = shots;
				cover = null;
			}
			if (f.tickCount % 10 == 0) {
				List<Feral> band = f.band();
				boolean hurt = !saved && age() < 6 && f.kind.role != Feral.Role.LEADER && f.getHealth() < f.getMaxHealth() * 0.3F;
				if (hurt) saved = true;
				// One loads while the others keep firing.
				if (left <= 0 || hurt || age() >= 4 && burst == 0 && left <= shots / 2 && band.size() > 1 && !othersLoad(band)) {
					load(who);
					return;
				}
				if (f.kind.grenades() && f.tickCount >= thrown && far > 7 && far < 20 && band.stream().allMatch(o -> o.distanceTo(who) > 5)) {
					grenade(level, who, far);
					return;
				}
				if (f.tickCount >= moved) move(who, sees, far, band.indexOf(f));
			}
			if (!sees || far > gun.kind.range() || f.tickCount < next) return;
			if (burst == 0) burst = Math.min(left, f.kind.burst);
			shoot(level, who, far);
			left--;
			burst--;
			next = f.tickCount + (burst > 0 ? 2 : 26 - age() * 2 + f.getRandom().nextInt(16));
		}

		private void move(LivingEntity who, boolean sees, double far, int place) {
			double near = f.kind == Feral.Kind.OUTLAW_BOSS ? 4 : f.kind.role == Feral.Role.SHOOTER ? 14 : 8, most = near + 8;
			Vec3 to;
			// Every other one of them goes around and comes from behind.
			if (age() >= 5 && place % 2 == 1 && far < 40) {
				double back = Math.toRadians(who.getYHeadRot() + 90) + Math.PI + (place % 4 == 1 ? 0.6 : -0.6), now = Math.atan2(f.getZ() - who.getZ(), f.getX() - who.getX());
				double turn = Math.IEEEremainder(back - now, Math.PI * 2);
				if (sees && Math.abs(turn) < 0.6 && far < most) return;
				// Not straight through them, but around.
				double a = now + Math.clamp(turn, -1, 1), out = Math.max(near, Math.min(far, most));
				to = who.position().add(Math.cos(a) * out, 0, Math.sin(a) * out);
			} else if (!sees || far > most) to = who.position();
			else if (far < near) to = DefaultRandomPos.getPosAway(f, 8, 3, who.position());
			else {
				double a = Math.atan2(f.getZ() - who.getZ(), f.getX() - who.getX()) + (f.getRandom().nextBoolean() ? 0.4 : -0.4);
				to = who.position().add(Math.cos(a) * far, 0, Math.sin(a) * far);
			}
			if (to != null) f.getNavigation().moveTo(to.x, to.y, to.z, 1.1);
			moved = f.tickCount + (sees ? 30 : 10);
		}

		private void grenade(ServerLevel level, LivingEntity who, double far) {
			thrown = f.tickCount + 200 + f.getRandom().nextInt(160);
			ThrownBomb b = new ThrownBomb(level, f, new ItemStack(Arms.HAND_GRENADE), false);
			Vec3 d = who.position().subtract(f.getEyePosition());
			b.shoot(d.x, d.y + far * 0.35, d.z, (float) Math.min(1.1, 0.35 + far * 0.04), 4);
			level.addFreshEntity(b);
			f.swing(InteractionHand.MAIN_HAND);
			next = f.tickCount + 20;
		}

		private void shoot(ServerLevel level, LivingEntity who, double far) {
			Vec3 eye = f.getEyePosition(), aim = who.getBoundingBox().getCenter().subtract(eye).normalize();
			// Better shots in every age, and worse on somebody who runs.
			double stray = Math.tan(Math.toRadians((9 - age()) * 0.75 * (who.isSprinting() ? 1.6 : 1) * (4 - level.getDifficulty().getId()) / 2.0));
			var r = f.getRandom();
			aim = aim.add(new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).scale(stray * 0.5)).normalize();
			Vec3 to = eye.add(aim.scale(gun.kind.range()));
			var wall = level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, f));
			if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
			level.playSound(null, eye.x, eye.y, eye.z, Guns.SOUNDS.get(gun.kind.sound()), SoundSource.HOSTILE, 2, gun.kind.pitch() * (0.95F + r.nextFloat() * 0.1F));
			Vec3 end = eye.add(aim.scale(1.2)).add(0, -0.2, 0);
			level.sendParticles(ParticleTypes.SMOKE, end.x, end.y, end.z, 2, 0.04, 0.04, 0.04, 0.01);
			for (double d = 3; d < Math.min(far, 30); d += 3) level.sendParticles(ParticleTypes.CRIT, eye.x + aim.x * d, eye.y + aim.y * d - 0.1, eye.z + aim.z * d, 1, 0, 0, 0, 0);
			var hit = ProjectileUtil.getEntityHitResult(level, f, eye, to, f.getBoundingBox().expandTowards(to.subtract(eye)).inflate(1), e -> !e.isSpectator() && e.isPickable() && e != f && !(e instanceof Feral), 0.1F);
			if (hit == null) return;
			float hurt = (float) f.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
			hit.getEntity().hurtServer(level, new DamageSource(level.registryAccess().getOrThrow(Guns.BULLET), f), hit.getEntity() instanceof LivingEntity l ? Gear.bullet(l, hurt) : hurt);
		}
	}
}
