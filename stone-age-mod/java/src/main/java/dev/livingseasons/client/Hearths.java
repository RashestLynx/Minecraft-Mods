package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.block.HeaterBlock;
import dev.livingseasons.block.HeaterEntity;
import dev.livingseasons.world.Smoke;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The fires around you: smoke that gathers under a roof without a chimney, and how warm they make the air. */
public class Hearths {
	/** Ticks one campfire takes to fill a room, whatever its size, and to clear it once there is a way out. */
	private static final int FILLS = 1800, CLEARS = 300;
	private static final int CHUNKS = 2;

	private static class Smoky {
		Smoke.Room room;
		boolean rising;
		double smoke;
		int fires;
	}

	private static final Map<BlockPos, Smoky> SMOKY = new HashMap<>();
	private static final List<BlockPos> FIRES = new ArrayList<>(), HEATERS = new ArrayList<>();
	private static ClientLevel world;
	private static boolean told;
	/** 0..1, how thick the smoke is right where you look from, eased. */
	public static float smoke;

	public static void tick(Minecraft mc, ClientLevel level) {
		if (world != level) {
			world = level;
			SMOKY.clear();
			smoke = 0;
		}
		Vec3 eye = mc.gameRenderer.getMainCamera().position();
		BlockPos at = BlockPos.containing(eye);
		if (level.getGameTime() % 20 == 0) look(level, at);
		float thick = 0;
		for (var i = SMOKY.values().iterator(); i.hasNext(); ) {
			Smoky s = i.next();
			int size = s.room.size();
			s.smoke = s.rising ? Math.min(size, s.smoke + (double) size * s.fires / FILLS) : s.smoke - (double) size / CLEARS;
			if (s.smoke <= 0) {
				i.remove();
				continue;
			}
			if (!s.room.inside().contains(at)) continue;
			double bottom = s.room.bottom(s.smoke), full = s.smoke / size;
			thick = Math.max(thick, (float) (Math.clamp((eye.y - bottom) * 1.5, 0, 1) * (0.4 + 0.6 * full)));
			billow(level, s, eye, bottom, full);
		}
		smoke = Mth.approach(smoke, thick, 0.02F);
		if (smoke < 0.05F) told = false;
		else if (smoke > 0.3F && !told && mc.player != null) {
			told = true;
			mc.player.displayClientMessage(Component.translatable("living_seasons.smoke"), true);
		}
	}

	private static void look(ClientLevel level, BlockPos at) {
		FIRES.clear();
		HEATERS.clear();
		for (int cx = -CHUNKS; cx <= CHUNKS; cx++) for (int cz = -CHUNKS; cz <= CHUNKS; cz++) {
			var chunk = level.getChunkSource().getChunkNow((at.getX() >> 4) + cx, (at.getZ() >> 4) + cz);
			if (chunk == null) continue;
			for (var e : chunk.getBlockEntities().values()) {
				if (e instanceof CampfireBlockEntity && CampfireBlock.isLitCampfire(e.getBlockState())) FIRES.add(e.getBlockPos());
				else if (e instanceof HeaterEntity && e.getBlockState().getValue(HeaterBlock.LIT)) HEATERS.add(e.getBlockPos());
			}
		}
		FIRES.sort(null);
		for (Smoky s : SMOKY.values()) {
			s.rising = false;
			s.fires = 0;
		}
		if (!SeasonConfig.INSTANCE.smoke) return;
		for (BlockPos fire : FIRES) {
			// A second fire in the same room only makes it fill faster.
			Smoky with = SMOKY.values().stream().filter(s -> s.rising && s.room.inside().contains(fire.above())).findFirst().orElse(null);
			if (with != null) {
				with.fires++;
				continue;
			}
			Smoke.Room room = Smoke.room(level, fire);
			if (room == null) continue;
			Smoky s = SMOKY.computeIfAbsent(fire, p -> new Smoky());
			s.room = room;
			s.rising = true;
			s.fires = 1;
		}
	}

	private static void billow(ClientLevel level, Smoky s, Vec3 eye, double bottom, double full) {
		var random = level.random;
		double x0 = eye.x, z0 = eye.z;
		int top = s.room.layers().lastKey() + 1;
		// Tries all around, and keeps those that are inside and in the smoke.
		int left = 4;
		for (int i = 0; i < 40 && left > 0; i++) {
			double x = x0 + (random.nextDouble() - 0.5) * 20, y = bottom + 0.3 + random.nextDouble() * Math.max(0.1, top - bottom - 0.4), z = z0 + (random.nextDouble() - 0.5) * 20;
			if (random.nextDouble() > 0.25 + 0.75 * full || !s.room.inside().contains(BlockPos.containing(x, y, z))) continue;
			left--;
			level.addParticle(LivingSeasons.ROOM_SMOKE, x, y, z, (random.nextDouble() - 0.5) * 0.012, 0.002, (random.nextDouble() - 0.5) * 0.012);
		}
	}

	/** How many degrees the fires add here, 0 to 24. */
	public static double warmth(ClientLevel level, Vec3 at, boolean roof) {
		double most = 0;
		for (BlockPos p : FIRES) most = Math.max(most, 20 * (1 - Math.sqrt(p.distToCenterSqr(at)) / 8));
		for (BlockPos p : HEATERS) if (roof || p.distToCenterSqr(at) < 16) most = Math.max(most, 26 * (1 - Math.sqrt(p.distToCenterSqr(at)) / 18));
		return most;
	}
}
