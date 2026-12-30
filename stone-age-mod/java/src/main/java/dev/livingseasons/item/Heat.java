package dev.livingseasons.item;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/**
 * The other side of {@link Warmth}: in August, and in a heat wave, the sun wears people out by day. Shade, water, something
 * to drink and light clothes help. Worn out, you are weak and hungry, and it hurts, but it never kills.
 */
public class Heat {
	/** Seconds in the sun with nothing on, in August and in a heat wave. */
	private static final float[] LASTS = {0, 480, 240};
	/** Seconds until you are fresh again in the shade, and in water. */
	private static final float SHADE = 60, WATER = 4;
	/** Ticks between half hearts once nothing is left, in August and in a heat wave. */
	private static final int[] HURTS = {80, 80, 40};
	/** It never takes the last three hearts. */
	private static final float SPARES = 6;
	/** How much cooler one piece of clothing keeps you that is made for the heat. */
	private static final Map<Item, Float> COOL = new HashMap<>();
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	public static final AttachmentType<Float> LEFT = AttachmentRegistry.create(LivingSeasons.id("coolness"),
		b -> b.persistent(Codec.FLOAT).syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.targetOnly()));

	public static void init() {
	}

	/** 1 = fresh, 0 = worn out. */
	public static float left(Player p) {
		return p.getAttachedOrElse(LEFT, 1F);
	}

	/** The sun is high: from an hour and a half after sunrise until an hour before sunset. */
	private static boolean highSun(long dayTime) {
		long t = Math.floorMod(dayTime, 24000L);
		return t > 1500 && t < 11000;
	}

	/** Out in the sun on a hot day. Cold land stays cool, but deserts and jungles do not. */
	public static boolean inSun(ServerLevel level, ServerPlayer p) {
		SeasonClock clock = SeasonClock.current;
		if (!SeasonConfig.INSTANCE.summerHeat || clock.heat() == 0 || level.dimension() != Level.OVERWORLD || !highSun(level.getDayTime()) || level.isRaining()) return false;
		BlockPos eye = BlockPos.containing(p.getEyePosition());
		return level.canSeeSky(eye) && level.getBiome(eye).value().getBaseTemperature() >= 0.3F;
	}

	/** by: how much of the sun one piece keeps off, 0 to 1. */
	public static void cool(Item i, float by) {
		COOL.put(i, by);
	}

	/** How much faster it goes with what somebody is wearing: metal is heavy, leather light, and wool the worst. Linen and a straw hat make it go slower. */
	public static float burden(LivingEntity e) {
		float w = 1;
		for (EquipmentSlot slot : WORN) {
			ItemStack s = e.getItemBySlot(slot);
			if (s.isEmpty() || s.is(Items.ELYTRA)) continue;
			if (COOL.containsKey(s.getItem())) {
				w -= COOL.get(s.getItem());
				continue;
			}
			float fur = WarmArmor.fur(s);
			w += s.is(WarmArmor.WARM) || fur >= 0.15F ? 0.5F : fur > 0 || s.is(ItemTags.FREEZE_IMMUNE_WEARABLES) ? 0.05F : 0.25F;
		}
		return Math.max(0.1F, w);
	}

	public static void tick(ServerLevel level, ServerPlayer p) {
		float was = left(p), now = was;
		if (p.isCreative() || p.isSpectator() || !SeasonConfig.INSTANCE.summerHeat) {
			if (was < 1) p.setAttached(LEFT, 1F);
			return;
		}
		if (p.tickCount % 10 != 0) return;
		boolean sun = inSun(level, p);
		if (!sun && was >= 1) return;
		if (p.isInWater()) now += 10 / (WATER * 20);
		else if (sun) now -= 10 / (LASTS[SeasonClock.current.heat()] * 20) * burden(p) * (p.isSprinting() ? 1.5F : 1);
		else now += 10 / (SHADE * 20);
		now = Math.clamp(now, 0, 1);
		if (now != was) p.setAttached(LEFT, now);
		if (!sun || now > 0) return;
		p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, false, true));
		p.causeFoodExhaustion(0.1F);
		if (p.tickCount % HURTS[SeasonClock.current.heat()] == 0 && p.getHealth() > SPARES) p.hurtServer(level, level.damageSources().dryOut(), 1);
	}

	/** Anything you drink refreshes you, and a slice of melon half as much. */
	public static void swallowed(LivingEntity e, ItemStack s) {
		if (!(e instanceof ServerPlayer p) || left(p) >= 1) return;
		float by = s.getUseAnimation() == ItemUseAnimation.DRINK ? 1 : s.is(Items.MELON_SLICE) ? 0.5F : 0;
		if (by > 0) p.setAttached(LEFT, Math.min(1, left(p) + by));
	}
}
