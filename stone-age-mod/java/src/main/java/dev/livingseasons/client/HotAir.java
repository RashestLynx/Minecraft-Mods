package dev.livingseasons.client;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.entity.DustDevil;
import dev.livingseasons.world.Thermals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Lifts you on an elytra, and shows where the air rises while you wear one. Your own game moves you, so this has to happen here. */
public class HotAir {
	private static final int AROUND = 40, LOOKS = 160;
	/** Something hot, and when it was last seen. */
	private static final Map<BlockPos, Long> SEEN = new HashMap<>();
	private static ClientLevel world;

	public static void tick(Minecraft mc, ClientLevel level) {
		if (world != level) {
			world = level;
			SEEN.clear();
		}
		var p = mc.player;
		if (p == null || !SeasonConfig.INSTANCE.hotAir || level.dimension() != Level.OVERWORLD || !p.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER)) {
			SEEN.clear();
			return;
		}
		if (p.isFallFlying()) {
			double lift = Math.max(Thermals.lift(level, p.position()), DustDevil.lift(level, p.position()));
			if (lift > 0) p.setDeltaMovement(Thermals.carry(p.getDeltaMovement(), lift));
		}
		var random = level.random;
		long now = level.getGameTime();
		for (int i = 0; i < LOOKS; i++) {
			int x = p.getBlockX() + random.nextInt(2 * AROUND + 1) - AROUND, z = p.getBlockZ() + random.nextInt(2 * AROUND + 1) - AROUND;
			if (!level.hasChunk(x >> 4, z >> 4)) continue;
			int y = Thermals.source(level, x, p.getBlockY() + 24, z);
			if (y != Integer.MIN_VALUE && level.canSeeSky(new BlockPos(x, y + 1, z))) SEEN.put(new BlockPos(x, y, z), now);
		}
		SEEN.values().removeIf(t -> now - t > 160 || t > now);
		if (SEEN.isEmpty()) return;
		// A few from each fire, and no more than this from all of a lake of lava.
		double each = Math.min(0.08, 2.5 / SEEN.size());
		int high = Thermals.reach(Math.min(1, 0.3 + 0.1 * SEEN.size()));
		SeasonClock clock = SeasonClock.current;
		for (BlockPos b : SEEN.keySet()) {
			if (random.nextDouble() >= each) continue;
			Vec3 at = b.getCenter().add((random.nextDouble() - 0.5) * 2, 1 + random.nextDouble() * high * 0.9, (random.nextDouble() - 0.5) * 2);
			level.addParticle(LivingSeasons.HOT_AIR, at.x, at.y, at.z, clock.windX() * 0.02, 0.18 + random.nextDouble() * 0.12, clock.windZ() * 0.02);
		}
	}
}
