package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.world.Seasonal;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.state.QuadParticleRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.Arrays;

/**
 * A rainbow when the rain is over, and northern lights on winter nights. Both are particles that stay where they are in the
 * sky however far you walk, like the sun does.
 */
public abstract class SkyLights extends SingleQuadParticle {
	/** Two curtains, each so many pieces long and high. */
	private static final int CURTAINS = 2, LONG = 18, TALL = 3, ACROSS = 4;
	/** Blocks: the size of a piece, and how far away they hang. */
	private static final double PIECE = 15, FAR = 92;
	/** Ticks a rainbow stays. */
	private static final int LASTS = 2400;

	private static float rainbow, aurora;
	private static int left;
	private static boolean wet;
	private static ClientLevel shownIn;
	private static int ticks;
	private static final SkyLights[] SHOWN = new SkyLights[1 + CURTAINS * LONG * TALL];
	/** Corners of the curtains, for one moment. */
	private static final double[][][] LINE = new double[CURTAINS][LONG + 1][3];
	private static double lineAt = -1;

	static void tick(Minecraft mc, ClientLevel level) {
		if (shownIn != level) {
			shownIn = level;
			Arrays.fill(SHOWN, null);
			rainbow = aurora = left = 0;
			wet = false;
		}
		Vec3 eye = mc.gameRenderer.getMainCamera().position();
		BlockPos at = BlockPos.containing(eye);
		SeasonClock clock = SeasonClock.current;
		boolean here = SeasonConfig.INSTANCE.seasonGifts && level.dimension() == Level.OVERWORLD && Seasonal.is(level.getBiome(at).value());
		float rain = level.getRainLevel(1);
		long time = Math.floorMod(level.getDayTime(), 24000L);
		if (rain > 0.3F) wet = level.getBiome(at).value().getPrecipitationAt(at, level.getSeaLevel()) == Biome.Precipitation.RAIN;
		else if (wet && rain < 0.12F) {
			wet = false;
			left = LASTS;
		}
		if (left > 0) left--;
		boolean day = time > 500 && time < 11500;
		rainbow = Mth.approach(rainbow, here && day && left > 0 && rain < 0.7F && !clock.freezing(at.getY()) ? 1 : 0, 0.008F);
		aurora = Mth.approach(aurora, here && Weather.aurora(clock, level.getDayTime()) ? Weather.auroraAt(level.getDayTime()) * (1 - rain) * (1 - Ambience.veil()) : 0, 0.005F);
		ticks++;
		for (int i = 0; i < SHOWN.length; i++) {
			if ((i == 0 ? rainbow : aurora) <= 0) continue;
			if (SHOWN[i] != null && SHOWN[i].isAlive() && ticks - SHOWN[i].seen <= 3) continue;
			if (mc.particleEngine.createParticle(i == 0 ? LivingSeasons.RAINBOW : LivingSeasons.AURORA, eye.x, eye.y, eye.z, i, 0, 0) instanceof SkyLights light) SHOWN[i] = light;
		}
	}

	/** For tests: as if it had just stopped raining. */
	public static void rainbowNow() {
		left = LASTS;
		rainbow = 1;
	}

	/** For tests: at full strength at once. */
	public static void auroraNow() {
		aurora = 1;
	}

	final int number;
	private int seen = ticks;

	private SkyLights(ClientLevel level, double x, double y, double z, int number, SpriteSet sprites, int sprite, int of) {
		super(level, x, y, z, of == 0 ? sprites.first() : sprites.get(sprite, of));
		this.number = number;
		hasPhysics = false;
		lifetime = Integer.MAX_VALUE;
		follow();
	}

	/** The game leaves out particles behind you, so this one is always said to be right in front of your eyes. */
	private void follow() {
		var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
		Vec3 eye = camera.position();
		var to = camera.forwardVector();
		setPos(eye.x + to.x() * 3, eye.y + to.y() * 3, eye.z + to.z() * 3);
	}

	@Override
	public void tick() {
		age++;
		if (strength() <= 0 || SHOWN[number] != this && SHOWN[number] != null) remove();
		seen = ticks;
		follow();
	}

	abstract float strength();

	/** Within what can be drawn, however short the render distance. */
	static double reach(double far) {
		return Math.min(1, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 * 0.8 / far);
	}

	@Override
	protected int getLightColor(float partial) {
		return 0xF000F0;
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}

	/** One big bow opposite the sun. The lower the sun, the higher it stands. */
	static class Rainbow extends SkyLights {
		Rainbow(ClientLevel level, double x, double y, double z, int number, SpriteSet sprites) {
			super(level, x, y, z, number, sprites, 0, 0);
		}

		@Override
		float strength() {
			return rainbow;
		}

		@Override
		public void extract(QuadParticleRenderState state, Camera camera, float partial) {
			double a = Math.floorMod(level.getDayTime(), 24000L) / 12000.0 * Math.PI, lean = Math.cos(SeasonClock.current.noonSun());
			double dx = -Math.cos(a), dz = -Math.sin(a) * Math.max(0.25, lean), flat = Math.hypot(dx, dz), far = FAR * reach(FAR);
			dx /= flat;
			dz /= flat;
			quadSize = (float) (far * 0.9);
			setAlpha(rainbow * (1 - Ambience.haze()));
			extractRotatedQuad(state, new Quaternionf().rotationY((float) Math.atan2(-dx, -dz)), (float) (dx * far), (float) (-far * Math.min(0.35, 0.4 * Math.sin(a))), (float) (dz * far), partial);
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, number, b, c, random) -> new Rainbow(level, x, y, z, (int) number, sprites);
		}
	}

	/** One piece of a curtain of light. The pieces hang side by side along a line that sways. */
	static class Aurora extends SkyLights {
		private final int curtain, along, up;

		Aurora(ClientLevel level, double x, double y, double z, int number, SpriteSet sprites) {
			super(level, x, y, z, number, sprites, (number - 1) % LONG % ACROSS + (number - 1) / LONG % TALL * ACROSS, ACROSS * TALL - 1);
			along = (number - 1) % LONG;
			up = (number - 1) / LONG % TALL;
			curtain = (number - 1) / (LONG * TALL);
		}

		@Override
		float strength() {
			return aurora;
		}

		/** Every step is as long as the last and only turns a little, so the pieces always meet. */
		private static void sway(double time) {
			if (lineAt == time) return;
			lineAt = time;
			for (int c = 0; c < CURTAINS; c++) {
				double x = 0, z = 0, mx = 0, mz = 0, far = FAR + c * 20;
				for (int i = 0; i <= LONG; i++) {
					double side = (i - LONG / 2.0) * PIECE / far;
					LINE[c][i][0] = x;
					LINE[c][i][1] = 34 + c * 14 + 4 * Math.sin(i * 0.35 + time * 0.011 + c * 2);
					LINE[c][i][2] = z;
					mx += x / (LONG + 1);
					mz += z / (LONG + 1);
					double turn = side + 0.55 * Math.sin(i * 0.75 + time * 0.008 + c * 2.4) + 0.25 * Math.sin(i * 1.7 - time * 0.013 + c);
					x += Math.cos(turn) * PIECE;
					z += Math.sin(turn) * PIECE;
				}
				for (double[] p : LINE[c]) {
					p[0] -= mx;
					p[2] -= mz + far * 0.8;
				}
			}
		}

		@Override
		public void extract(QuadParticleRenderState state, Camera camera, float partial) {
			double time = level.getGameTime() % 1_000_000 + partial, k = reach(FAR + 60);
			sway(time);
			double[] p = LINE[curtain][along], q = LINE[curtain][along + 1];
			float ends = (float) Math.clamp(Math.min(along + 1, LONG - along) / 4.0, 0, 1);
			setAlpha(aurora * ends * (float) (0.72 + 0.28 * Math.sin(along * 0.9 - time * 0.03 + curtain * 3)));
			quadSize = (float) (PIECE / 2 * k);
			// Its face, seen from the south.
			float turn = (float) Math.atan2(-(q[2] - p[2]), q[0] - p[0]);
			extractRotatedQuad(state, new Quaternionf().rotationY(turn), (float) ((p[0] + q[0]) / 2 * k), (float) (((p[1] + q[1]) / 2 + (up + 0.5) * PIECE) * k), (float) ((p[2] + q[2]) / 2 * k), partial);
		}

		static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
			return (type, level, x, y, z, number, b, c, random) -> new Aurora(level, x, y, z, (int) number, sprites);
		}
	}
}
