package dev.livingseasons.world;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** The wind at one spot, and what it carries off: harder high up, and hardly any behind a wall, a hill or a wood. */
public class Gusts {
	/** How far behind something one is still out of the wind. */
	private static final int BEHIND = 8;
	/** From here on it carries dropped things off. */
	private static final double LIFTS = 0.7;

	/** 0 where nothing keeps the wind off, 1 right behind a wall or under a roof. */
	public static double shelter(Level level, Vec3 at) {
		SeasonClock c = SeasonClock.current;
		double most = 0;
		for (int d = 0; d <= BEHIND; d++) {
			int x = Mth.floor(at.x - c.windX() * d), z = Mth.floor(at.z - c.windZ() * d);
			if (!level.hasChunk(x >> 4, z >> 4)) break;
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > at.y + 0.3) most = Math.max(most, d < 2 ? 1 : 1 - (d - 1.0) / BEHIND);
		}
		return most;
	}

	/** How hard it blows on somebody whose head is here, 0 to 1. */
	public static double at(Level level, Vec3 at) {
		if (level.dimension() != Level.OVERWORLD) return 0;
		double wind = Weather.wind(SeasonClock.current, level.getGameTime(), level.getRainLevel(1)) * (1 + Math.clamp((at.y - 90) / 200, 0, 0.5));
		return Math.min(1, wind) * (1 - 0.9 * shelter(level, at));
	}

	private static void push(Entity e, double by) {
		SeasonClock c = SeasonClock.current;
		e.setDeltaMovement(e.getDeltaMovement().add(c.windX() * by, 0, c.windZ() * by));
	}

	/** Arrows and other shots drift off, on both sides, so that you see them fly where they hit. Dropped things tumble along in the hardest gusts. */
	public static void carry(Level level, Entity e) {
		if (e.isInWater()) return;
		if (e instanceof Projectile) {
			if (e.getDeltaMovement().lengthSqr() < 0.01 || e.onGround()) return;
			double wind = at(level, e.position());
			if (wind > 0.25) push(e, 0.005 * wind);
		} else if (e instanceof ItemEntity) {
			double wind = at(level, e.position().add(0, 0.3, 0));
			if (wind > LIFTS) push(e, (e.onGround() ? 0.045 : 0.012) * (wind - LIFTS + 0.1));
		}
	}

	static void tick(ServerLevel level) {
		if (!SeasonConfig.INSTANCE.windPushes || !level.tickRateManager().runsNormally() || Weather.wind(SeasonClock.current, level.getGameTime(), level.getRainLevel(1)) < 0.2) return;
		java.util.Set<Entity> done = new java.util.HashSet<>();
		for (ServerPlayer p : level.players())
			for (Entity e : level.getEntities((Entity) null, p.getBoundingBox().inflate(48), e -> e instanceof Projectile || e instanceof ItemEntity)) if (done.add(e)) carry(level, e);
	}

	/**
	 * What the wind does to somebody, as a change of speed. It never moves anybody who stands still or sneaks.
	 * air: neither on the ground nor in the water.
	 */
	public static double pushes(double wind, boolean air, boolean gliding, boolean moves) {
		if (gliding) return 0.0022 * wind;
		if (air) return 0.012 * Math.max(0, wind - 0.4);
		return moves ? 0.06 * Math.max(0, wind - 0.5) : 0;
	}
}
