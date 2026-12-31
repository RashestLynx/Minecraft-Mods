package dev.livingseasons.client;

import dev.livingseasons.core.SeasonClock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class SeasonParticles {
	/** A leaf tumbling along on the wind. */
	public static class Leaf extends SingleQuadParticle {
		private static final int[] COLORS = {0x9A3417, 0xA8501A, 0x8F6B1C, 0x7A7424, 0x6B2414};
		private final float spin, sway;

		Leaf(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(level.random));
			this.xd = xd;
			this.yd = yd;
			this.zd = zd;
			quadSize = 0.09F + random.nextFloat() * 0.09F;
			lifetime = 80 + random.nextInt(100);
			gravity = 0.0F;
			friction = 0.96F;
			spin = (random.nextFloat() - 0.5F) * 0.3F;
			sway = random.nextFloat() * 6.28F;
			int c = COLORS[random.nextInt(COLORS.length)];
			setColor((c >> 16) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F);
		}

		@Override
		public void tick() {
			super.tick();
			SeasonClock clock = SeasonClock.current;
			oRoll = roll;
			if (onGround) return;
			roll += spin;
			double gust = 0.008 + 0.005 * Math.sin(age * 0.1 + sway);
			xd += clock.windX() * gust;
			zd += clock.windZ() * gust;
			yd += -0.004 + 0.004 * Math.sin(age * 0.18 + sway);
			if (yd < -0.12) yd = -0.12;
		}

		@Override
		protected Layer getLayer() {
			return Layer.OPAQUE;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new Leaf(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** Snow driven sideways by a blizzard. */
	public static class Streak extends SingleQuadParticle {
		Streak(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(level.random));
			this.xd = xd;
			this.yd = yd;
			this.zd = zd;
			quadSize = 0.12F + random.nextFloat() * 0.22F;
			lifetime = 14 + random.nextInt(14);
			gravity = 0;
			friction = 1;
			setAlpha(0.85F);
			// Lean the streak along the direction it travels as seen on screen.
			float yaw = (float) Math.toRadians(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().yRot());
			double across = xd * Math.cos(yaw) + zd * Math.sin(yaw);
			roll = oRoll = across < 0 ? 0 : (float) (-Math.PI / 2);
		}

		@Override
		protected Layer getLayer() {
			return Layer.TRANSLUCENT;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new Streak(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** Sand driven along by a sandstorm. */
	public static class SandStreak extends Streak {
		SandStreak(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, xd, yd, zd, sprites);
			float w = 0.8F + random.nextFloat() * 0.2F;
			setColor(0.87F * w, 0.75F * w, 0.52F * w);
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new SandStreak(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** A lump of ice that bounces once and lies there for a moment. */
	public static class Hailstone extends SingleQuadParticle {
		private boolean landed;

		Hailstone(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(level.random));
			this.xd = xd;
			this.yd = yd;
			this.zd = zd;
			quadSize = 0.04F + random.nextFloat() * 0.05F;
			lifetime = 60;
			gravity = 0.04F;
			friction = 0.99F;
		}

		@Override
		public void tick() {
			super.tick();
			if (!onGround || landed) return;
			landed = true;
			onGround = false;
			lifetime = age + 8 + random.nextInt(14);
			xd = (random.nextDouble() - 0.5) * 0.16;
			yd = 0.12 + random.nextDouble() * 0.12;
			zd = (random.nextDouble() - 0.5) * 0.16;
			gravity = 0.9F;
		}

		@Override
		protected Layer getLayer() {
			return Layer.OPAQUE;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new Hailstone(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** A pale wisp of moving air, so wind can be seen on a clear day. */
	public static class WindLine extends Streak {
		private final float peak = 0.18F + random.nextFloat() * 0.2F, sway = random.nextFloat() * 6.28F;

		WindLine(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, xd, yd, zd, sprites);
			quadSize = 0.5F + random.nextFloat() * 0.6F;
			lifetime = 24 + random.nextInt(24);
			setAlpha(0);
			float yaw = (float) Math.toRadians(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().yRot());
			roll = oRoll = xd * Math.cos(yaw) + zd * Math.sin(yaw) < 0 ? 0 : (float) Math.PI;
		}

		@Override
		public void tick() {
			super.tick();
			yd = 0.02 * Math.sin(age * 0.25 + sway);
			setAlpha(peak * (float) Math.sin(Math.PI * Math.min(1, (age + 1F) / lifetime)));
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new WindLine(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** A bank of fog lying in a hollow or on the water. It creeps along and thins out. */
	public static class Mist extends SingleQuadParticle {
		private final float peak = 0.07F + random.nextFloat() * 0.09F;

		Mist(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(level.random));
			this.xd = xd;
			this.yd = yd;
			this.zd = zd;
			quadSize = 5 + random.nextFloat() * 5;
			lifetime = 120 + random.nextInt(100);
			gravity = 0;
			friction = 1;
			hasPhysics = false;
			setColor(0.90F, 0.92F, 0.94F);
			setAlpha(0);
		}

		@Override
		public void tick() {
			super.tick();
			// Nobody should see one go past their nose.
			double away = Math.sqrt(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().position().distanceToSqr(x, y, z));
			setAlpha(peak * (float) (Math.sin(Math.PI * Math.min(1, (age + 1F) / lifetime)) * Math.clamp((away - 9) / 10, 0, 1)));
		}

		@Override
		protected Layer getLayer() {
			return Layer.TRANSLUCENT;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new Mist(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** Hot air on its way up, for those who can fly on it. */
	public static class HotAir extends SingleQuadParticle {
		private final float peak = 0.35F + random.nextFloat() * 0.3F;

		HotAir(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(level.random));
			this.xd = xd;
			this.yd = yd;
			this.zd = zd;
			quadSize = 0.25F + random.nextFloat() * 0.3F;
			lifetime = 24 + random.nextInt(20);
			gravity = 0;
			friction = 1;
			setAlpha(0);
		}

		@Override
		public void tick() {
			super.tick();
			setAlpha(peak * (float) Math.sin(Math.PI * Math.min(1, (age + 1F) / lifetime)));
		}

		@Override
		protected Layer getLayer() {
			return Layer.TRANSLUCENT;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new HotAir(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** Brown smoke hanging under a ceiling. */
	public static class RoomSmoke extends SingleQuadParticle {
		private final float peak = 0.4F + random.nextFloat() * 0.3F;

		RoomSmoke(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(level.random));
			this.xd = xd;
			this.yd = yd;
			this.zd = zd;
			quadSize = 0.8F + random.nextFloat() * 0.7F;
			lifetime = 50 + random.nextInt(50);
			gravity = 0;
			friction = 1;
			roll = oRoll = random.nextFloat() * 6.28F;
			float g = 0.25F + random.nextFloat() * 0.1F;
			setColor(g * 1.08F, g, g * 0.9F);
			setAlpha(0);
		}

		@Override
		public void tick() {
			super.tick();
			double away = Math.sqrt(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().position().distanceToSqr(x, y, z));
			setAlpha(peak * (float) (Math.sin(Math.PI * Math.min(1, (age + 1F) / lifetime)) * Math.clamp((away - 0.8) / 1.5, 0, 1)));
		}

		@Override
		protected Layer getLayer() {
			return Layer.TRANSLUCENT;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new RoomSmoke(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** Billowing white powder from slides and avalanches. */
	public static class Powder extends SingleQuadParticle {
		private final SpriteSet sprites;

		Powder(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.first());
			this.sprites = sprites;
			this.xd = xd;
			this.yd = yd + 0.02;
			this.zd = zd;
			quadSize = 0.35F + random.nextFloat() * 0.9F;
			lifetime = 16 + random.nextInt(24);
			gravity = 0.02F;
			friction = 0.92F;
			float w = 0.92F + random.nextFloat() * 0.08F;
			setColor(w, w, 1);
			setAlpha(0.95F);
			setSpriteFromAge(sprites);
		}

		@Override
		public void tick() {
			super.tick();
			setSpriteFromAge(sprites);
		}

		@Override
		protected Layer getLayer() {
			return Layer.TRANSLUCENT;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new Powder(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** A grain of sand or snow that a gust sweeps along, in the color of what it came from. */
	public static class Swept extends SingleQuadParticle {
		Swept(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(level.random));
			this.xd = xd;
			this.yd = yd;
			this.zd = zd;
			quadSize = 0.025F + random.nextFloat() * 0.045F;
			setSize(0.02F, 0.02F);
			lifetime = 14 + random.nextInt(22);
			gravity = 0.12F;
			friction = 0.985F;
			var p = net.minecraft.core.BlockPos.containing(x, y - 0.2, z);
			var s = level.getBlockState(p);
			if (s.isAir()) s = level.getBlockState(p.below());
			int c = s.getMapColor(level, p).col;
			// A shade darker than the ground, or nobody would see it there.
			float w = 0.78F + random.nextFloat() * 0.2F;
			setColor(Math.min(1, (c >> 16 & 255) / 255F * w), Math.min(1, (c >> 8 & 255) / 255F * w), Math.min(1, (c & 255) / 255F * w));
		}

		@Override
		protected Layer getLayer() {
			return Layer.OPAQUE;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new Swept(level, x, y, z, xd, yd, zd, sprites);
		}
	}

	/** A grain of the moon. Without air nothing slows it down or keeps it up: it flies in a bow, slowly, and lies still again. */
	public static class MoonDust extends SingleQuadParticle {
		MoonDust(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites) {
			super(level, x, y, z, sprites.get(level.random));
			this.xd = xd;
			this.yd = yd;
			this.zd = zd;
			quadSize = 0.02F + random.nextFloat() * 0.035F;
			setSize(0.02F, 0.02F);
			lifetime = 60;
			gravity = 0.33F;
			friction = 1;
			float w = (level.getBlockState(net.minecraft.core.BlockPos.containing(x, y - 0.3, z)).is(dev.livingseasons.space.Moon.DARK_DUST) ? 0.45F : 0.72F) + random.nextFloat() * 0.2F;
			setColor(w, w, w * 0.98F);
		}

		@Override
		public void tick() {
			super.tick();
			if (onGround) remove();
		}

		@Override
		protected Layer getLayer() {
			return Layer.OPAQUE;
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, xd, yd, zd, random) -> new MoonDust(level, x, y, z, xd, yd, zd, sprites);
		}
	}
}
