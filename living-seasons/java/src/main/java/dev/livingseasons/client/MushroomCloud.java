package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.lab.Chemistry;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The flash, the ring of dust and the cloud of a nuke. The server only says where it went off and how big it was. */
public class MushroomCloud {
	private static final int RISES = 70, LASTS = 260;

	private static class Cloud {
		final Vec3 at;
		final double r;
		int age;

		Cloud(Vec3 at, double r) {
			this.at = at;
			this.r = r;
		}
	}

	private static final List<Cloud> ALL = new ArrayList<>();
	private static SpriteSet sprites;
	private static ClientLevel where;
	/** 1 = all white. */
	private static float flash;

	public static void register() {
		ParticleFactoryRegistry.getInstance().register(Chemistry.NUKE_CLOUD, set -> {
			sprites = set;
			return (type, level, x, y, z, r, b, c, random) -> {
				start(new Vec3(x, y, z), r);
				return null;
			};
		});
		HudElementRegistry.addLast(LivingSeasons.id("nuke_flash"), (g, delta) -> {
			if (flash > 0.01F) g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (Math.min(1, flash) * 235) << 24 | 0xFFF8E8);
		});
	}

	private static void start(Vec3 at, double r) {
		ALL.add(new Cloud(at, r));
		var p = Minecraft.getInstance().player;
		if (p == null) return;
		// Whoever looks away sees less of it.
		Vec3 to = at.subtract(p.getEyePosition());
		flash = (float) (Math.clamp(1.3 - to.length() / 260, 0, 1) * (0.65 + 0.35 * p.getViewVector(1).dot(to.normalize())));
	}

	public static void tick(Minecraft mc, ClientLevel level) {
		if (where != level) ALL.clear();
		where = level;
		flash *= 0.9F;
		if (sprites == null) return;
		RandomSource random = level.random;
		for (Cloud c : ALL) {
			int n = ++c.age;
			double up = Math.min(1, n / (double) RISES), high = c.r * 2.1 * (1 - (1 - up) * (1 - up));
			// A ring of dust that runs along the ground.
			if (n < 24) for (int i = 0; i < 26; i++) {
				double a = random.nextDouble() * Math.PI * 2, d = c.r * (0.15 + n * 0.075);
				puff(mc, level, c.at.add(Math.cos(a) * d, random.nextDouble() * 2, Math.sin(a) * d), new Vec3(Math.cos(a), 0.1, Math.sin(a)).scale(c.r * 0.02), c.r * 0.09, 0, 50);
			}
			if (n > LASTS) continue;
			// The stem, thinner in the middle.
			for (int i = 0; i < 5; i++) {
				double h = random.nextDouble(), wide = c.r * (0.13 + 0.2 * (1 - h) * (1 - h)), a = random.nextDouble() * Math.PI * 2;
				puff(mc, level, c.at.add(Math.cos(a) * wide * random.nextDouble(), h * high, Math.sin(a) * wide * random.nextDouble()), new Vec3(0, c.r * 0.006, 0), c.r * 0.15, n < 40 ? 1 : 0.5F * (float) (1 - up * 0.7), 70);
			}
			// The cap rolls outward at the top and in again below.
			for (int i = 0; i < 14; i++) {
				double a = random.nextDouble() * Math.PI * 2, roll = random.nextDouble() * Math.PI * 2, ring = c.r * (0.15 + 0.5 * up), thick = c.r * (0.12 + 0.24 * up);
				double d = ring + Math.cos(roll) * thick, y = high + Math.sin(roll) * thick * 0.75;
				double out = -Math.sin(roll) * -0.012 * c.r, rise = -Math.cos(roll) * 0.008 * c.r;
				puff(mc, level, c.at.add(Math.cos(a) * d, y, Math.sin(a) * d), new Vec3(Math.cos(a) * out, rise, Math.sin(a) * out), c.r * 0.2, n < 60 ? 1 - n / 110F : Math.sin(roll) < 0 ? 0.4F : 0.1F, 80);
			}
			if (n < 14) for (int i = 0; i < 20; i++) {
				Vec3 way = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.8 + 0.5, random.nextGaussian()).normalize();
				puff(mc, level, c.at.add(way.scale(c.r * 0.045 * n * random.nextDouble())), way.scale(c.r * 0.012), c.r * 0.16, 1.3F, 26);
			}
		}
		ALL.removeIf(c -> c.age > LASTS);
	}

	private static void puff(Minecraft mc, ClientLevel level, Vec3 at, Vec3 speed, double size, float heat, int life) {
		mc.particleEngine.add(new Puff(level, at, speed, (float) size, heat, life));
	}

	/** Glows from white over orange to a dark red, then it is only smoke. */
	private static class Puff extends SingleQuadParticle {
		private final float heat, shade;

		Puff(ClientLevel level, Vec3 at, Vec3 speed, float size, float heat, int life) {
			super(level, at.x, at.y, at.z, sprites.get(random(level)));
			xd = speed.x;
			yd = speed.y;
			zd = speed.z;
			this.heat = heat;
			shade = 0.3F + random.nextFloat() * 0.22F;
			quadSize = size * (0.75F + random.nextFloat() * 0.5F);
			lifetime = life / 2 + random.nextInt(life);
			friction = 0.97F;
			gravity = 0;
			hasPhysics = false;
			roll = oRoll = random.nextFloat() * 6.28F;
			look();
		}

		private static RandomSource random(ClientLevel level) {
			return level.random;
		}

		private float now() {
			return Math.max(0, heat - age / 45F);
		}

		private void look() {
			// Grey, dark red, orange, almost white.
			float h = Math.min(1, now());
			if (h < 0.25F) mix(h / 0.25F, shade, shade * 0.95F, shade * 0.9F, 0.6F, 0.2F, 0.1F);
			else if (h < 0.55F) mix((h - 0.25F) / 0.3F, 0.6F, 0.2F, 0.1F, 1, 0.52F, 0.14F);
			else mix((h - 0.55F) / 0.45F, 1, 0.52F, 0.14F, 1, 0.95F, 0.78F);
			float left = 1 - age / (float) lifetime;
			setAlpha(Math.min(0.95F, left * 3));
		}

		private void mix(float t, float r, float g, float b, float r2, float g2, float b2) {
			setColor(r + (r2 - r) * t, g + (g2 - g) * t, b + (b2 - b) * t);
		}

		@Override
		public void tick() {
			super.tick();
			quadSize *= 1.004F;
			look();
		}

		@Override
		protected int getLightColor(float partial) {
			return now() > 0.05F ? 0xF000F0 : super.getLightColor(partial);
		}

		@Override
		protected Layer getLayer() {
			return Layer.TRANSLUCENT;
		}
	}
}
