package dev.livingseasons.lab;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Builds up in whoever stands where a nuke went off, next to a running reactor, or carries what is strongly radioactive. */
public class Radiation {
	/** What somebody has taken in, 0 to 100. */
	public static final AttachmentType<Float> DOSE = AttachmentRegistry.createPersistent(LivingSeasons.id("radiation"), Codec.FLOAT);
	/** Taken in per second: in the middle of a fresh crater, beside a reactor, and from each kind of thing carried. */
	private static final float CRATER = 6, REACTOR = 1.5F, CARRIED = 0.25F;
	/** Lost again per second away from it all. */
	private static final float HEALS = 0.5F;
	private static final double BESIDE = 4;
	private static final Set<UUID> TOLD = new HashSet<>();

	public static void init() {
	}

	public static float dose(Player p) {
		return p.getAttachedOrElse(DOSE, 0F);
	}

	public static void heal(Player p, float by) {
		p.setAttached(DOSE, Math.max(0, dose(p) - by));
	}

	/** How strong it is at a place, per second. */
	public static float around(ServerLevel level, double x, double y, double z) {
		float r = CRATER * Nukes.fallout(level, x, y, z);
		double d = MachineEntity.reactor(level, x, y, z);
		return d < BESIDE ? r + REACTOR * (float) (1.2 - d / BESIDE) : r;
	}

	private static float carried(Player p) {
		Set<Object> kinds = new HashSet<>();
		for (ItemStack s : p.getInventory()) if (Chemistry.RADIOACTIVE.contains(s.getItem())) kinds.add(s.getItem());
		return Math.min(1, kinds.size() * CARRIED);
	}

	public static void tick(ServerLevel level) {
		for (ServerPlayer p : level.players()) if ((p.tickCount + p.getId()) % 20 == 0 && p.isAlive()) second(level, p);
	}

	/** One second of somebody's life. */
	public static void second(ServerLevel level, ServerPlayer p) {
		if (p.isSpectator()) return;
		Elements.look(p);
		float around = around(level, p.getX(), p.getY() + 1, p.getZ()), carried = carried(p), was = dose(p), now = was;
		if (p.isCreative()) now = 0;
		else {
			float in = (around + carried) * Chemistry.exposed(p);
			now = Math.clamp(in > 0.02F ? now + in : now - HEALS, 0, 100);
			if (in > 0.02F && TOLD.add(p.getUUID())) p.sendSystemMessage(Component.translatable("living_seasons.radiation." + (around > 0.02F ? "first" : "carried")));
		}
		if (now != was) p.setAttached(DOSE, now);
		if (now >= 30) {
			p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, true, false, true));
			p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 60, now >= 60 ? 1 : 0, true, false, true));
		}
		if (now >= 60) p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 0, true, false, true));
		// Below 90 it leaves you half a heart. Above it does not.
		if (now >= 90) p.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 1, true, false, true));
		else if (now >= 60 && p.tickCount / 20 % 4 == 0 && p.getHealth() > 1) p.hurtServer(level, level.damageSources().magic(), 1);
		if (p.getMainHandItem().is(Chemistry.GEIGER_COUNTER) || p.getOffhandItem().is(Chemistry.GEIGER_COUNTER)) geiger(level, p, around + carried, now);
	}

	private static void geiger(ServerLevel level, ServerPlayer p, float r, float dose) {
		int how = r <= 0.02F ? 0 : r < 0.6F ? 1 : r < 2.5F ? 2 : 3;
		p.displayClientMessage(Component.translatable("living_seasons.geiger", Component.translatable("living_seasons.geiger." + how), Math.round(dose)), true);
		for (int i = 0; i < how * how; i++) dev.livingseasons.world.SeasonEngine.later(1 + level.random.nextInt(19), () -> level.playSound(null, p.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.15F, 2));
	}
}
