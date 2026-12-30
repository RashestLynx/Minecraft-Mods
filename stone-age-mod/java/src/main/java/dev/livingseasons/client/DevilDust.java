package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.entity.DustDevil;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/** A puff of dust that winds its way up a dust devil, in the colour of the ground it came from. */
public class DevilDust extends SingleQuadParticle {
	private static final int SPRITES = 4;
	private final DustDevil devil;
	private final double from, climb, wide, start;
	private final float peak, size;
	/** Where the devil was last seen, for what is left in the air after it. */
	private double cx, cy, cz;

	/** Whirls up more dust wherever there is one. */
	static void tick(ClientLevel level) {
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof DustDevil d) || d.power() <= 0) continue;
			var random = level.random;
			int n = (int) (d.power() * (9 + d.tall() * 0.8) + random.nextDouble());
			for (int i = 0; i < n; i++) {
				// A third of it is the skirt of dust round the foot.
				double h = random.nextInt(3) == 0 ? 0 : Math.pow(random.nextDouble(), 1.3) * 0.85;
				level.addParticle(LivingSeasons.DEVIL_DUST, true, false, d.getX(), d.getY(), d.getZ(), d.getId(), h, random.nextInt(9) == 0 ? 1 : 0);
			}
			if (d.tickCount % 50 == 5) level.playLocalSound(d.getX(), d.getY() + 1, d.getZ(), SoundEvents.SAND_IDLE, SoundSource.WEATHER, 1.2F * d.power(), 0.7F + random.nextFloat() * 0.3F, false);
		}
	}

	private DevilDust(ClientLevel level, DustDevil devil, double from, boolean straw, SpriteSet sprites) {
		super(level, devil.getX(), devil.getY(), devil.getZ(), sprites.get(straw ? SPRITES : level.random.nextInt(SPRITES), SPRITES));
		this.devil = devil;
		this.from = from;
		boolean skirt = from == 0 && !straw;
		hasPhysics = false;
		lifetime = 22 + random.nextInt(22);
		climb = skirt ? 0.0012 : 0.006 + random.nextDouble() * 0.006;
		wide = skirt ? 1.2 + random.nextDouble() * 1.6 : straw ? 0.9 + random.nextDouble() * 0.7 : 0.45 + random.nextDouble() * 0.6;
		start = random.nextDouble() * Math.PI * 2;
		size = straw ? 0.05F + random.nextFloat() * 0.06F : (float) (devil.radius(skirt ? 0.25 : from) * (0.5 + random.nextDouble() * 0.55));
		peak = straw ? 0.95F : (skirt ? 0.34F : 0.5F) * (float) (1 - 0.65 * from);
		roll = oRoll = random.nextFloat() * 6.28F;
		int c = ground(level, devil.blockPosition());
		float w = (straw ? 0.45F : 0.8F) + random.nextFloat() * 0.14F;
		setColor((c >> 16 & 255) / 255F * w, (c >> 8 & 255) / 255F * w, (c & 255) / 255F * w);
		setAlpha(0);
		cx = devil.getX();
		cy = devil.getY();
		cz = devil.getZ();
		place();
		xo = x;
		yo = y;
		zo = z;
	}

	/** The colour of the ground, and of plain dirt under grass. */
	private static int ground(ClientLevel level, BlockPos at) {
		BlockPos under = at.below();
		var s = level.getBlockState(at).isAir() ? level.getBlockState(under) : level.getBlockState(at);
		int c = s.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || s.isAir() ? 0xA88A62 : s.getMapColor(level, under).col;
		// The map paints sand more yellow than it is.
		return c == net.minecraft.world.level.material.MapColor.SAND.col ? 0xD9BE8C : c;
	}

	private void place() {
		if (!devil.isRemoved()) {
			cx = devil.getX();
			cy = devil.getY();
			cz = devil.getZ();
		}
		double h = from + climb * age, r = devil.radius(h) * wide, a = start + devil.turns() * age * 0.42 / Math.sqrt(Math.max(0.35, r));
		// It leans and sways, more so towards the top.
		double t = (devil.tickCount + devil.getId() * 40) * 0.05, bend = h * devil.tall() * 0.13;
		setPos(cx + Math.cos(a) * r + Math.sin(t + h * 3) * bend, cy + 0.15 + h * devil.tall(), cz + Math.sin(a) * r + Math.cos(t * 0.8 + h * 2.4) * bend);
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		if (++age >= lifetime) {
			remove();
			return;
		}
		place();
		oRoll = roll;
		roll += 0.06F * devil.turns();
		quadSize = size * (0.7F + 0.6F * age / lifetime);
		setAlpha(peak * Math.max(0.15F, devil.power()) * (float) Math.sin(Math.PI * (age + 0.5) / (lifetime + 1)));
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}

	static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
		return (type, level, x, y, z, id, h, straw, random) -> level.getEntity((int) id) instanceof DustDevil d ? new DevilDust(level, d, h, straw > 0, sprites) : null;
	}
}
