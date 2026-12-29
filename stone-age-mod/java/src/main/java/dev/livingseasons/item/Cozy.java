package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Rest a little by a fire, under a roof, among furniture, and you go out again the better for it. */
public class Cozy {
	/** Kinds of furniture it takes, minutes each of them is worth, seconds of rest, and how far around counts. */
	public static final int KINDS = 3, MINUTES = 2, REST = 10, AROUND = 6;

	public static final Holder<MobEffect> COZY = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, LivingSeasons.id("cozy"), new MobEffect(MobEffectCategory.BENEFICIAL, 0xf58a1f) {
		@Override
		public boolean shouldApplyEffectTickThisTick(int left, int level) {
			return left % 80 == 0;
		}

		@Override
		public boolean applyEffectTick(ServerLevel level, LivingEntity who, int amplifier) {
			if (who.getHealth() < who.getMaxHealth()) who.heal(1);
			return true;
		}
	});

	private static class Rest {
		Vec3 at;
		int seconds;
		boolean told;
	}

	private static final Map<UUID, Rest> RESTING = new HashMap<>();
	private static final Map<Block, String> KNOWN = new HashMap<>();

	public static void init() {
	}

	/** What kind of furniture this is, or null. */
	public static @Nullable String kind(Block b) {
		String k = KNOWN.computeIfAbsent(b, x -> {
			var id = BuiltInRegistries.BLOCK.getKey(x);
			String n = id.getPath();
			if (n.endsWith("_trophy")) return "trophy";
			if (id.getNamespace().equals("living_furniture")) {
				if (n.matches(".*(chair|stool|bench|couch)")) return "seat";
				if (n.matches(".*(table|desk)")) return "table";
				if (n.matches(".*(lamp|chandelier)")) return "light";
				if (n.matches(".*(nightstand|dresser|bookcase|cabinet|counter)")) return "storage";
				return "";
			}
			if (n.endsWith("_bed")) return "bed";
			if (n.endsWith("_carpet")) return "rug";
			if (n.equals("flower_pot") || n.startsWith("potted_")) return "plant";
			if (n.matches(".*lantern|.*candle")) return n.equals("jack_o_lantern") || n.equals("sea_lantern") ? "" : "light";
			return n.matches("chest|barrel|bookshelf|storage_pot") ? "storage" : "";
		});
		return k.isEmpty() ? null : k;
	}

	public static Set<String> around(ServerLevel level, BlockPos at) {
		Set<String> kinds = new HashSet<>();
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-AROUND, -1, -AROUND), at.offset(AROUND, 4, AROUND))) {
			String k = level.hasChunkAt(q) ? kind(level.getBlockState(q).getBlock()) : null;
			if (k != null) kinds.add(k);
		}
		return kinds;
	}

	/** Once a second. */
	public static void tick(ServerLevel level, ServerPlayer p) {
		Rest r = RESTING.computeIfAbsent(p.getUUID(), x -> new Rest());
		if (r.at == null || r.at.distanceToSqr(p.position()) > 4 || p.isSpectator() || !p.isAlive()) {
			r.at = p.position();
			r.seconds = 0;
			return;
		}
		if (++r.seconds % REST != 0 || level.canSeeSky(BlockPos.containing(p.getEyePosition())) || !Warmth.byFire(level, p)) return;
		int kinds = around(level, p.blockPosition()).size();
		if (kinds < KINDS) {
			if (kinds > 0 && !r.told) p.displayClientMessage(Component.translatable("living_seasons.giant.cozy.more", kinds), true);
			r.told = r.told || kinds > 0;
			return;
		}
		int minutes = kinds * MINUTES;
		MobEffectInstance has = p.getEffect(COZY);
		if (has == null) p.displayClientMessage(Component.translatable("living_seasons.giant.cozy", minutes), true);
		if (has == null || has.getDuration() < minutes * 1200 - 600) p.addEffect(new MobEffectInstance(COZY, minutes * 1200, 0, true, false, true));
	}

	public static void left(ServerPlayer p) {
		RESTING.remove(p.getUUID());
	}
}
