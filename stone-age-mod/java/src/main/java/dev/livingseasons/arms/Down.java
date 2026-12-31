package dev.livingseasons.arms;

import dev.livingseasons.LivingSeasons;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;

/** Lying on the ground, tased or asleep: no walking, no hitting, no using anything. Everybody near sees it. */
public final class Down {
	/** Ticks one lies there, and how long after getting up it cannot happen again. */
	public static final int TASED = 80, ASLEEP = 600, REST = 100;
	/** Ticks it takes to fall and to get up. */
	public static final int FALLS = 7, RISES = 14;
	/** Whoever has more health than this only shrugs. */
	public static final float BIG = 150;

	public record Fall(boolean asleep, long from, long until) {
		static final StreamCodec<ByteBuf, Fall> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Fall::asleep, ByteBufCodecs.VAR_LONG, Fall::from, ByteBufCodecs.VAR_LONG, Fall::until, Fall::new);
	}

	public static final AttachmentType<Fall> FALL = AttachmentRegistry.create(LivingSeasons.id("down"), b -> b.syncWith(Fall.CODEC.cast(), AttachmentSyncPredicate.all()));

	private Down() {
	}

	private static long now(LivingEntity e) {
		return e.level().getGameTime();
	}

	public static boolean is(LivingEntity e) {
		Fall f = e.getAttached(FALL);
		return f != null && now(e) < f.until;
	}

	public static boolean big(LivingEntity e) {
		return !(e instanceof Player) && e.getMaxHealth() > BIG;
	}

	/** Not somebody who lies there already or has only just got up. */
	public static boolean can(LivingEntity e) {
		Fall f = e.getAttached(FALL);
		return e.isAlive() && !big(e) && !(e instanceof Player p && (p.isCreative() || p.isSpectator())) && (f == null || now(e) >= f.until + REST);
	}

	public static boolean drop(LivingEntity e, boolean asleep) {
		if (!can(e)) return false;
		e.stopRiding();
		e.stopUsingItem();
		e.setSprinting(false);
		e.setAttached(FALL, new Fall(asleep, now(e), now(e) + (asleep ? ASLEEP : TASED)));
		if (e instanceof Mob m) {
			m.setTarget(null);
			m.getNavigation().stop();
			if (m instanceof Creeper c) c.setSwellDir(-1);
		}
		if (e instanceof Player p) p.displayClientMessage(Component.translatable("living_seasons.down.tased"), true);
		e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
		e.hurtMarked = true;
		return true;
	}

	/** How far over it is: 0 stands, 1 lies. It bounces once when it hits the ground. */
	public static float over(Fall f, float time) {
		float t = time - f.from, left = f.until - time;
		if (t < 0 || left <= 0) return 0;
		if (left < RISES) return Mth.sin(left / RISES * Mth.HALF_PI);
		if (t < FALLS) return (t / FALLS) * (t / FALLS);
		return t < FALLS + 6 ? 1 - 0.09F * Mth.sin((t - FALLS) / 6 * Mth.PI) : 1;
	}

	public static void init() {
		AttackEntityCallback.EVENT.register((p, level, hand, e, hit) -> stop(p));
		AttackBlockCallback.EVENT.register((p, level, hand, pos, side) -> stop(p));
		UseItemCallback.EVENT.register((p, level, hand) -> stop(p));
		UseBlockCallback.EVENT.register((p, level, hand, hit) -> stop(p));
		UseEntityCallback.EVENT.register((p, level, hand, e, hit) -> stop(p));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, by, amount) -> !(by.getDirectEntity() instanceof LivingEntity who && who != e && is(who)));
		// Pain wakes whoever sleeps.
		ServerLivingEntityEvents.AFTER_DAMAGE.register((e, by, before, taken, blocked) -> {
			Fall f = e.getAttached(FALL);
			if (f != null && f.asleep && taken > 0 && f.until - now(e) > RISES) e.setAttached(FALL, new Fall(true, f.from, now(e) + RISES));
		});
	}

	private static InteractionResult stop(Player p) {
		return is(p) ? InteractionResult.FAIL : InteractionResult.PASS;
	}
}
