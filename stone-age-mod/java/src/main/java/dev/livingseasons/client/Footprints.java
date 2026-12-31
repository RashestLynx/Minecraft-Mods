package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.beast.Beast;
import dev.livingseasons.beast.Mammoth;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Everybody who walks through snow leaves a trail. It is only drawn, never saved. */
public class Footprints {
	/** Ticks a print stays, and how much sooner falling snow fills it. */
	private static final int LASTS = 4800, SNOWFALL = 6, MOST = 1200;
	private static final double RANGE = 40;
	private static final int NONE = -1, BOOT = 0, HOOF = 1, PAW = 2, BIRD = 3, ROUND = 4;

	private static final class Walker {
		Vec3 last;
		boolean left;
		int air;
		long seen;

		Walker(Vec3 at) {
			last = at;
		}
	}

	private static final Map<Integer, Walker> WALKERS = new HashMap<>();
	private static final ArrayDeque<Print> PRINTS = new ArrayDeque<>();

	/** How high the snow at this spot reaches, or NaN without any. */
	private static double top(ClientLevel level, double x, double y, double z) {
		BlockPos p = BlockPos.containing(x, y + 0.05, z);
		BlockState s = level.getBlockState(p);
		if (s.getBlock() instanceof SnowLayerBlock) return p.getY() + s.getValue(SnowLayerBlock.LAYERS) / 8.0;
		if (moon(s)) return level.getBlockState(p.above()).isAir() ? p.getY() + 1 : Double.NaN;
		// A print looks from just below itself, so from inside the block it is on.
		if (s.is(Blocks.SNOW_BLOCK)) return level.getBlockState(p.above()).isAir() ? p.getY() + 1 : Double.NaN;
		return s.isAir() && (level.getBlockState(p.below()).is(Blocks.SNOW_BLOCK) || moon(level.getBlockState(p.below()))) ? p.getY() : Double.NaN;
	}

	private static boolean moon(BlockState s) {
		return s.is(dev.livingseasons.space.Moon.DUST) || s.is(dev.livingseasons.space.Moon.DARK_DUST);
	}

	private static int kind(LivingEntity who) {
		EntityType<?> type = who.getType();
		if (type == EntityType.CHICKEN || type == EntityType.PARROT) return BIRD;
		if (type == EntityType.POLAR_BEAR || type == EntityType.PANDA || type == EntityType.TURTLE) return PAW;
		if (who instanceof Mammoth || who instanceof dev.livingseasons.beast.Giant g && g.kind == dev.livingseasons.beast.Giant.Kind.FROST_MAMMOTH) return ROUND;
		if (who instanceof Beast) return PAW;
		if (who instanceof Animal) return who.getBbWidth() / who.getAgeScale() >= 0.85 ? HOOF : PAW;
		// Whatever stands upright has two feet. Spiders and slimes leave nothing.
		return who.getBbHeight() > who.getBbWidth() * 1.5F ? BOOT : NONE;
	}

	public static void tick(ClientLevel level, Vec3 eye) {
		boolean moon = dev.livingseasons.space.Moon.on(level);
		if (!SeasonConfig.INSTANCE.footprints && !moon) return;
		long now = level.getGameTime();
		for (Entity e : level.entitiesForRendering()) {
			if (moon && e instanceof LivingEntity flies && !flies.onGround()) {
				Walker w = WALKERS.get(flies.getId());
				if (w != null) w.air++;
			}
			if (!(e instanceof LivingEntity who) || !who.onGround() || who.isInvisible() || who.isSpectator() || who.distanceToSqr(eye) > RANGE * RANGE) continue;
			Vec3 at = who.position();
			Walker w = WALKERS.computeIfAbsent(who.getId(), id -> new Walker(at));
			w.seen = now;
			double dx = at.x - w.last.x, dz = at.z - w.last.z, gone = Math.sqrt(dx * dx + dz * dz), wide = who.getBbWidth();
			// Coming down from a jump throws it up all around.
			if (moon && w.air > 5) dust(level, at.x, at.y, at.z, 0, 0, 30 + Math.min(40, w.air), wide);
			w.air = 0;
			if (gone > 6) w.last = at;
			else if (gone >= 0.35 + wide * 0.5) {
				w.last = at;
				w.left = !w.left;
				double side = (w.left ? 1 : -1) * wide * 0.22, x = at.x + dz / gone * side, z = at.z - dx / gone * side, y = top(level, x, at.y, z);
				if (Double.isNaN(y)) continue;
				if (moon) dust(level, x, y, z, dx / gone, dz / gone, 14 + (who.isSprinting() ? 10 : 0), wide * 0.5);
				if (!SeasonConfig.INSTANCE.footprints) continue;
				int kind = kind(who);
				if (kind != NONE) level.addParticle(LivingSeasons.FOOTPRINT, x, y + 0.015, z, Math.atan2(-dx, dz), kind, Mth.clamp(wide / 0.6, 0.7, 1.8));
			}
		}
		if (dev.livingseasons.space.Moon.on(level)) for (var e : level.entitiesForRendering()) if (e instanceof dev.livingseasons.drive.Rover r) wheels(level, r);
		if (now % 100 == 0) WALKERS.values().removeIf(w -> now - w.seen > 200);
	}

	/** The back wheels of a rover throw up a tail of dust each. */
	private static void wheels(ClientLevel level, dev.livingseasons.drive.Rover r) {
		double gx = r.getX() - r.xo, gz = r.getZ() - r.zo, fast = Math.hypot(gx, gz);
		if (fast < 0.12 || fast > 3) return;
		double yaw = Math.toRadians(r.getYRot()), ax = -Math.sin(yaw), az = Math.cos(yaw);
		var rnd = level.random;
		for (int s = -1; s <= 1; s += 2) {
			double x = r.getX() - ax - az * 0.85 * s, z = r.getZ() - az + ax * 0.85 * s;
			if (!moon(level.getBlockState(BlockPos.containing(x, r.getY() - 0.3, z)))) continue;
			// Without air it hangs nowhere: every grain flies its own high arc, half as fast as the rover.
			for (int i = 0; i < 4 + (int) (fast * 14); i++) {
				double goes = 0.2 + 0.4 * rnd.nextDouble();
				level.addParticle(LivingSeasons.MOON_DUST, x + rnd.nextGaussian() * 0.12, r.getY() + 0.1, z + rnd.nextGaussian() * 0.12,
					gx * goes + rnd.nextGaussian() * 0.035, fast * (0.12 + 0.33 * rnd.nextDouble()), gz * goes + rnd.nextGaussian() * 0.035);
			}
		}
	}

	/** Feet push it ahead of them. */
	private static void dust(ClientLevel level, double x, double y, double z, double dx, double dz, int many, double wide) {
		if (!moon(level.getBlockState(BlockPos.containing(x, y - 0.3, z)))) return;
		var r = level.random;
		for (int i = 0; i < many; i++) {
			double fast = 0.02 + 0.05 * r.nextDouble(), turn = r.nextDouble() * Math.PI * 2, out = dx == 0 && dz == 0 ? 0.07 : 0.03;
			level.addParticle(LivingSeasons.MOON_DUST, x + Math.cos(turn) * wide * 0.5, y + 0.06, z + Math.sin(turn) * wide * 0.5,
				dx * fast + Math.cos(turn) * out * r.nextDouble(), 0.05 + 0.07 * r.nextDouble(), dz * fast + Math.sin(turn) * out * r.nextDouble());
		}
	}

	public static class Print extends SingleQuadParticle {
		private final FacingCameraMode flat;
		private int left = LASTS;

		Print(ClientLevel level, double x, double y, double z, double yaw, int kind, double size, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(kind, 4));
			quadSize = (float) (0.22 * size);
			lifetime = Integer.MAX_VALUE;
			hasPhysics = false;
			// Pressed dust is darker, not blue.
			if (dev.livingseasons.space.Moon.on(level)) setColor(0.5F, 0.46F, 0.38F);
			xo = x;
			yo = y;
			zo = z;
			float turn = (float) (Math.PI - yaw);
			flat = (rotation, camera, partial) -> rotation.rotationY(turn).rotateX(-Mth.HALF_PI);
			PRINTS.addLast(this);
			if (PRINTS.size() > MOST) PRINTS.removeFirst().remove();
		}

		@Override
		public void tick() {
			// No wind and no rain ever wipes away a step on the moon.
			if (!dev.livingseasons.space.Moon.on(level)) left -= Ambience.snowing ? SNOWFALL : 1;
			// Gone with the snow it is in, or under the snow that fell on it.
			boolean gone = left <= 0 || age++ % 10 == 0 && !(Math.abs(top(level, x, y - 0.1, z) + 0.015 - y) < 0.01);
			if (gone) {
				PRINTS.remove(this);
				remove();
			} else setAlpha(Math.min(1, left / 600F));
		}

		@Override
		public FacingCameraMode getFacingCameraMode() {
			return flat;
		}

		@Override
		protected Layer getLayer() {
			return Layer.TRANSLUCENT;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, yaw, kind, size, random) -> new Print(level, x, y, z, yaw, (int) kind, size, sprites);
		}
	}
}
