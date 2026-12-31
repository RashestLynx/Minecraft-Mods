package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.item.Parachute;
import dev.livingseasons.world.Gusts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** The wind you feel: it leans on you in a gust, and sweeps sand and loose snow along the ground. */
public class Gale {
	/** How hard it blows on you, and how well you are out of it. */
	static float wind, sheltered;

	static void tick(Minecraft mc, ClientLevel level) {
		var p = mc.player;
		if (p == null || level.dimension() != Level.OVERWORLD) {
			wind = sheltered = 0;
			return;
		}
		if (level.getGameTime() % 4 == 0) sheltered = (float) Gusts.shelter(level, p.getEyePosition());
		wind = (float) Gusts.at(level, p.getEyePosition());
		sweep(level, p.blockPosition());
		if (!SeasonConfig.INSTANCE.windPushes) return;
		for (Entity e : level.entitiesForRendering()) if (e instanceof Projectile) Gusts.carry(level, e);
		if (p.isSpectator() || p.getAbilities().flying || p.isInWater() || p.isShiftKeyDown() || p.onClimbable()) return;
		Entity on = p.getVehicle();
		double by;
		Entity what = p;
		if (on instanceof AbstractBoat && on.getControllingPassenger() == p) {
			what = on;
			by = 0.006 * wind;
		} else if (on != null) return;
		else if (Parachute.isOpen(p)) by = 0.02 * wind;
		else {
			var keys = p.input.getMoveVector();
			by = Gusts.pushes(wind, !p.onGround(), p.isFallFlying(), keys.x != 0 || keys.y != 0);
		}
		SeasonClock c = SeasonClock.current;
		if (by > 0) what.setDeltaMovement(what.getDeltaMovement().add(c.windX() * by, 0, c.windZ() * by));
	}

	/** A gust picks up what lies loose. */
	private static void sweep(ClientLevel level, BlockPos at) {
		double gust = Weather.gust(level.getGameTime()) * Weather.wind(SeasonClock.current, level.getGameTime(), level.getRainLevel(1));
		if (gust < 0.15) return;
		SeasonClock c = SeasonClock.current;
		var random = level.random;
		for (int i = 0; i < 40; i++) {
			// Most of it near by, where it can be seen.
			int far = i % 2 == 0 ? 10 : 22, x = at.getX() + random.nextInt(2 * far + 1) - far, z = at.getZ() + random.nextInt(2 * far + 1) - far, y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
			BlockState s = level.getBlockState(new BlockPos(x, y + 1, z));
			if (!s.is(BlockTags.SNOW)) s = level.getBlockState(new BlockPos(x, y, z));
			if (!(s.is(BlockTags.SNOW) || s.is(BlockTags.SAND) && !level.isRaining()) || random.nextDouble() > gust * 1.5) continue;
			double v = 0.15 + 0.35 * gust;
			for (int n = 0; n < 7; n++) level.addParticle(LivingSeasons.SWEPT, x + random.nextDouble(), y + 1.1 + random.nextDouble() * 0.25, z + random.nextDouble(),
				c.windX() * v * (0.7 + 0.6 * random.nextDouble()) + random.nextGaussian() * 0.02, 0.02 + 0.07 * random.nextDouble(), c.windZ() * v * (0.7 + 0.6 * random.nextDouble()) + random.nextGaussian() * 0.02);
		}
	}
}
