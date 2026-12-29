package dev.livingseasons.world;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Tornado;
import dev.livingseasons.core.Weather;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The advancements that only the seasons know about. Their pictures and texts are in data/living_seasons/advancement. */
public class Goals {
	private static final int DAY = 24000, LOOK = 20;
	/** Days of winter to live through, for the ordinary one and for the hard one. */
	private static final int WINTER = 3, HARD = 10;
	/** Ticks somebody has been in the cold of a winter without dying, on normal or hard, and on hard only. They are lost with a life. */
	private static final AttachmentType<Integer> WINTERED = AttachmentRegistry.createPersistent(LivingSeasons.id("wintered"), Codec.INT);
	private static final AttachmentType<Integer> HARDENED = AttachmentRegistry.createPersistent(LivingSeasons.id("hardened"), Codec.INT);
	/** Who an avalanche came close to, and when. Negative: it got them. */
	private static final Map<UUID, Long> CHASED = new HashMap<>();
	private static final int AWAY = 200;

	/** Loads this class before any world does. */
	public static void init() {
	}

	public static void reach(ServerPlayer p, String name) {
		var goal = p.level().getServer().getAdvancements().get(LivingSeasons.id(name));
		if (goal != null) p.getAdvancements().award(goal, "done");
	}

	/** An avalanche passes within twelve blocks of somebody, or takes them along. */
	static void avalanche(ServerPlayer p, boolean hit) {
		if (p.isCreative() || p.isSpectator()) return;
		long now = p.level().getGameTime(), was = CHASED.getOrDefault(p.getUUID(), 0L);
		if (hit) CHASED.put(p.getUUID(), -now);
		// Once caught, it takes a new one.
		else if (was >= 0 || now + was > AWAY) CHASED.put(p.getUUID(), now);
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % LOOK != 0) return;
		for (ServerPlayer p : level.players()) look(level, p);
	}

	public static void look(ServerLevel level, ServerPlayer p) {
		long now = level.getGameTime();
		Long chased = CHASED.get(p.getUUID());
		if (chased != null && Math.abs(now - Math.abs(chased)) > AWAY) {
			CHASED.remove(p.getUUID());
			if (chased > 0 && p.isAlive()) reach(p, "avalanche");
		}
		if (p.isSpectator() || !p.isAlive()) return;
		SeasonClock clock = SeasonClock.current;
		BlockPos eye = BlockPos.containing(p.getEyePosition());
		boolean open = level.getHeight(Heightmap.Types.MOTION_BLOCKING, eye.getX(), eye.getZ()) <= eye.getY();
		if (open && level.isRaining() && level.getBiome(eye).value().getPrecipitationAt(eye, level.getSeaLevel()) == Biome.Precipitation.SNOW) reach(p, "first_snow");
		if (open && clock.sandstorm() && Seasonal.sandy(level.getBiome(eye))) reach(p, "sandstorm");
		if (open && SeasonConfig.INSTANCE.seasonGifts && !level.isRaining() && Weather.auroraAt(level.getDayTime()) > 0.5F && Weather.aurora(clock, level.getDayTime())) reach(p, "northern_lights");
		Tornado t = Tornado.current;
		if (open && t != null && t.category() == Tornado.WORST && t.strength() > 0.85 && Math.hypot(t.x() - p.getX(), t.z() - p.getZ()) < 220) reach(p, "category_five");
		if (SeasonConfig.INSTANCE.hotAir && p.isFallFlying() && Thermals.lift(level, p.position()) > 0) reach(p, "hot_air");
		if (p.isCreative() || Winter.harsh() < 2 || !Winter.cold(level, eye)) return;
		if (count(p, WINTERED) >= WINTER * DAY) reach(p, "winter");
		if (Winter.harsh() == 3 && count(p, HARDENED) >= HARD * DAY) reach(p, "hard_winter");
	}

	private static int count(ServerPlayer p, AttachmentType<Integer> what) {
		int n = Math.min(HARD * DAY, p.getAttachedOrElse(what, 0) + LOOK);
		p.setAttached(what, n);
		return n;
	}
}
