package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.world.Seasonal;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** What a sandstorm does to whoever is out in it: it scours bare skin and slows you down. Clothes keep it off, and goggles keep it out of your eyes. */
public class Grit {
	public static final TagKey<Item> GOGGLES = TagKey.create(Registries.ITEM, LivingSeasons.id("goggles"));
	/** Clothes that no sand gets through. Any others keep out half of it. */
	public static final TagKey<Item> SAND_PROOF = TagKey.create(Registries.ITEM, LivingSeasons.id("sand_proof"));
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final float[] SKIN = {0.25F, 0.35F, 0.25F, 0.15F};
	/** Seconds from one half heart to the next, with nothing on in the thick of it. It never takes the last three hearts. */
	private static final float HURTS = 6, SPARES = 6;
	/** How far it is to the next half heart, 0 to 1. Only there while a sandstorm blows. */
	private static final AttachmentType<Float> WORE = AttachmentRegistry.create(LivingSeasons.id("grit"));

	public static void init() {
	}

	public static boolean goggles(LivingEntity e) {
		return e.getItemBySlot(EquipmentSlot.HEAD).is(GOGGLES);
	}

	/** How much of the sand gets through to the skin, 0 to 1. */
	public static float bare(LivingEntity e) {
		float bare = 0;
		for (int i = 0; i < WORN.length; i++) {
			var s = e.getItemBySlot(WORN[i]);
			bare += s.is(SAND_PROOF) ? 0 : s.isEmpty() ? SKIN[i] : SKIN[i] / 2;
		}
		return bare;
	}

	/** How thick the sand flies around somebody. Any roof keeps it off, glass too. */
	public static float around(ServerLevel level, ServerPlayer p) {
		float dust = SeasonClock.current.dust();
		if (dust <= 0 || level.dimension() != Level.OVERWORLD || p.isUnderWater()) return 0;
		BlockPos eye = BlockPos.containing(p.getEyePosition());
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, eye.getX(), eye.getZ()) <= eye.getY() && Seasonal.sandy(level.getBiome(eye)) ? dust : 0;
	}

	public static void tick(ServerLevel level, ServerPlayer p) {
		if (p.tickCount % 10 != 0) return;
		Float wore = p.getAttached(WORE);
		if (!SeasonClock.current.sandstorm()) {
			if (wore != null) p.removeAttached(WORE);
			return;
		}
		if (p.isCreative() || p.isSpectator()) return;
		float dust = around(level, p), bare = bare(p);
		if (dust < 0.35F) return;
		if (wore == null) {
			wore = 0F;
			if (!goggles(p)) p.displayClientMessage(Component.translatable("living_seasons.grit"), true);
		}
		if (bare > 0.4F) p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 0, false, false, true));
		wore += dust * bare * 10 / (HURTS * 20);
		if (wore >= 1) {
			wore = 0F;
			if (p.getHealth() > SPARES) p.hurtServer(level, level.damageSources().dryOut(), 1);
		}
		p.setAttached(WORE, wore);
	}
}
