package dev.livingseasons.horse;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.care.Wounds;
import dev.livingseasons.feral.Feral;
import dev.livingseasons.beast.Beast;
import dev.livingseasons.beast.Companion;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Mule;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Collections;

/**
 * A horse and its owner get to know each other. Riding, leading, feeding, brushing and patting it bring them closer, in
 * four levels, and each makes it stronger, braver and able to hear its owner from farther away. A tame horse that would
 * die goes down first, and somebody with medicine can still save it. The same for donkeys and mules.
 */
public class Bond {
	/** Points at which each level begins. */
	public static final int[] LEVELS = {0, 100, 260, 520};
	private static final int MOST = 600;
	/** For each level: more health, faster by, ticks of galloping, how far it hears a whistle, chance that it is spooked. */
	private static final int[] HEALTH = {0, 4, 8, 12}, STAMINA = {160, 220, 300, 400}, HEARS = {32, 64, 128, 200};
	private static final double[] SPEED = {0, 0.05, 0.1, 0.15};
	private static final float[] SPOOKS = {0.5F, 0.25F, 0.08F, 0};
	private static final double GALLOP = 0.35;
	/** Ticks a horse that went down can still be saved. */
	public static final int SAVED = 1800;
	private static final int COMES = 500;
	/** Ticks until feeding, brushing or patting it counts again. */
	private static final int FED = 1200, BRUSHED = 2400, PATTED = 600;

	private static final AttachmentType<Integer> POINTS = whole("horse_bond", true), WIND = whole("horse_stamina", false);
	/** The time at which it dies unless somebody helps it. Everybody sees it lie there. */
	private static final AttachmentType<Integer> DOWN = whole("horse_down", true);
	private static final AttachmentType<Map<String, Long>> TIMES = AttachmentRegistry.createPersistent(LivingSeasons.id("horse_times"), Codec.unboundedMap(Codec.STRING, Codec.LONG));
	/** The horse somebody rode last. */
	private static final AttachmentType<UUID> LAST = AttachmentRegistry.create(LivingSeasons.id("last_horse"), b -> b.persistent(UUIDUtil.CODEC).copyOnDeath());

	public static final Item BRUSH = item("horse_brush", new Brush(props("horse_brush").durability(64)));
	public static final Item WHISTLE = item("bone_whistle", new Whistle(props("bone_whistle").stacksTo(1)));

	/** What is going on with one that is ridden, led or called. */
	private static class Now {
		boolean gallops, winded, met;
		double way;
		Vec3 was;
		int skids, spooked, kicked, reared;
		UUID calls;
		long until;
	}

	private static final Map<AbstractHorse, Now> NOW = new WeakHashMap<>();
	private static final Set<AbstractHorse> ALL = Collections.newSetFromMap(new WeakHashMap<>());

	private static AttachmentType<Integer> whole(String name, boolean keep) {
		return AttachmentRegistry.create(LivingSeasons.id(name), b -> {
			if (keep) b.persistent(Codec.INT).syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all());
		});
	}

	private static Item.Properties props(String name) {
		return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)));
	}

	private static Item item(String name, Item i) {
		return Registry.register(BuiltInRegistries.ITEM, LivingSeasons.id(name), i);
	}

	// ---------------------------------------------------------------- what others ask

	public static boolean bonds(Entity e) {
		return e instanceof Horse || e instanceof Donkey || e instanceof Mule;
	}

	private static boolean owns(Player p, AbstractHorse h) {
		return h.isTamed() && h.getOwnerReference() != null && h.getOwnerReference().matches(p);
	}

	/** Whether somebody may put it before a wagon. */
	public static boolean pulls(Player p, AbstractHorse h) {
		return bonds(h) && owns(p, h) && !h.isBaby() && !isDown(h);
	}

	/** Whether it is on its way to somebody who whistled. */
	public static boolean comes(AbstractHorse h) {
		return now(h).calls != null;
	}

	public static int points(AbstractHorse h) {
		return h.getAttachedOrElse(POINTS, 0);
	}

	/** 1 to 4. */
	public static int level(AbstractHorse h) {
		int l = 1, n = points(h);
		while (l < 4 && n >= LEVELS[l]) l++;
		return l;
	}

	public static int stamina(AbstractHorse h) {
		return h.getAttachedOrElse(WIND, STAMINA[level(h) - 1]);
	}

	public static boolean isDown(Entity e) {
		return e instanceof AbstractHorse h && h.hasAttached(DOWN);
	}

	public static boolean gallops(AbstractHorse h) {
		return now(h).gallops;
	}

	private static Now now(AbstractHorse h) {
		return NOW.computeIfAbsent(h, x -> new Now());
	}

	private static void say(Player p, String what, Object... with) {
		p.displayClientMessage(Component.translatable("living_seasons.horse." + what, with), true);
	}

	private static Component name(int level) {
		return Component.translatable("living_seasons.horse.level." + level);
	}

	// ---------------------------------------------------------------- the bond

	/** Brings them closer, or drives them apart. */
	public static void add(AbstractHorse h, @org.jspecify.annotations.Nullable Player p, int n) {
		int was = level(h);
		h.setAttached(POINTS, Math.clamp(points(h) + n, 0, MOST));
		int is = level(h);
		if (is == was) return;
		measure(h);
		if (is < was || !(h.level() instanceof ServerLevel level)) return;
		h.heal(HEALTH[is - 1] - HEALTH[was - 1]);
		show(level, h, ParticleTypes.HEART, 9);
		level.playSound(null, h.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.6F, 1.3F);
		if (p != null) {
			p.displayClientMessage(Component.translatable("living_seasons.horse.closer", h.getDisplayName(), is, name(is)).withStyle(ChatFormatting.GOLD), false);
			p.displayClientMessage(Component.translatable("living_seasons.horse.learns." + is).withStyle(ChatFormatting.GRAY), false);
		}
	}

	private static void set(AbstractHorse h, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> what, String name, double n, AttributeModifier.Operation how, boolean keep) {
		var a = h.getAttribute(what);
		Identifier id = LivingSeasons.id(name);
		if (a == null) return;
		var has = a.getModifier(id);
		if (has != null ? has.amount() == n : n == 0) return;
		a.removeModifier(id);
		if (n == 0) return;
		var m = new AttributeModifier(id, n, how);
		if (keep) a.addPermanentModifier(m);
		else a.addTransientModifier(m);
	}

	private static void measure(AbstractHorse h) {
		int l = level(h) - 1;
		set(h, Attributes.MAX_HEALTH, "bond_health", HEALTH[l], AttributeModifier.Operation.ADD_VALUE, true);
		set(h, Attributes.MOVEMENT_SPEED, "bond_speed", SPEED[l], AttributeModifier.Operation.ADD_MULTIPLIED_BASE, true);
		if (h.getHealth() > h.getMaxHealth()) h.setHealth(h.getMaxHealth());
	}

	/** Whether this may count again, and notes that it did. */
	private static boolean counts(AbstractHorse h, String what, int pause) {
		long t = h.level().getGameTime();
		Map<String, Long> had = h.getAttachedOrElse(TIMES, Map.of());
		if (had.containsKey(what) && t - had.get(what) < pause) return false;
		Map<String, Long> m = new HashMap<>(had);
		m.put(what, t);
		h.setAttached(TIMES, m);
		return true;
	}

	private static void show(ServerLevel level, AbstractHorse h, ParticleOptions what, int n) {
		level.sendParticles(what, h.getX(), h.getY() + h.getBbHeight() * 0.8, h.getZ(), n, 0.5, 0.4, 0.5, 0.02);
	}

	/** Tells how close they are. */
	private static void tellLevel(Player p, AbstractHorse h) {
		int l = level(h);
		if (l == 4) say(p, "best", h.getDisplayName(), name(4));
		else say(p, "level", h.getDisplayName(), l, name(l), (points(h) - LEVELS[l - 1]) * 100 / (LEVELS[l] - LEVELS[l - 1]));
	}

	static InteractionResult brush(Player p, AbstractHorse h, ItemStack s, InteractionHand hand) {
		if (!bonds(h) || isDown(h)) return InteractionResult.PASS;
		if (!(p.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
		if (!owns(p, h)) {
			say(p, "not_yours");
			return InteractionResult.SUCCESS;
		}
		level.playSound(null, h.blockPosition(), SoundEvents.BRUSH_GENERIC, SoundSource.NEUTRAL, 1, 1.1F);
		show(level, h, new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState()), 10);
		if (counts(h, "brush", BRUSHED)) {
			show(level, h, ParticleTypes.HEART, 4);
			s.hurtAndBreak(1, p, hand);
			add(h, p, 12);
		}
		tellLevel(p, h);
		return InteractionResult.SUCCESS;
	}

	/** A pat on the neck for the horse somebody sits on. */
	public static void pat(ServerPlayer p, AbstractHorse h) {
		h.playSound(SoundEvents.HORSE_BREATHE, 1, 1.1F);
		p.swing(InteractionHand.MAIN_HAND, true);
		Now n = now(h);
		n.spooked = 100;
		if (owns(p, h) && counts(h, "pat", PATTED)) {
			show(p.level(), h, ParticleTypes.HEART, 3);
			add(h, p, 5);
		}
		tellLevel(p, h);
	}

	private static InteractionResult touched(Player p, Level world, InteractionHand hand, AbstractHorse h) {
		ItemStack s = p.getItemInHand(hand);
		if (isDown(h)) {
			if (!(world instanceof ServerLevel level)) return InteractionResult.SUCCESS;
			if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
			if (!s.is(Wounds.HERB_MEDICINE) && !s.is(Items.GOLDEN_APPLE) && !s.is(Items.GOLDEN_CARROT)) say(p, "help");
			else {
				s.consume(1, p);
				revive(level, h);
				if (owns(p, h)) add(h, p, 15);
			}
			return InteractionResult.SUCCESS;
		}
		// Food always counts, also for one that is not hungry.
		if (!owns(p, h) || !h.isFood(s) || h.isBaby() || p.isSecondaryUseActive() || !(world instanceof ServerLevel level)) return InteractionResult.PASS;
		if (counts(h, "food", FED)) {
			show(level, h, ParticleTypes.HEART, 3);
			h.setAttached(WIND, STAMINA[level(h) - 1]);
			add(h, p, 10);
			if (h.getHealth() >= h.getMaxHealth() && !s.is(Items.GOLDEN_APPLE) && !s.is(Items.GOLDEN_CARROT) && !s.is(Items.ENCHANTED_GOLDEN_APPLE)) {
				s.consume(1, p);
				h.playSound(SoundEvents.HORSE_EAT, 1, 1);
				h.setEating(true);
				tellLevel(p, h);
				return InteractionResult.SUCCESS;
			}
		}
		return InteractionResult.PASS;
	}

	// ---------------------------------------------------------------- calling it

	/** Whistles for the horse, or pats it while sitting on it. */
	public static boolean whistle(ServerPlayer p) {
		if (p.getVehicle() instanceof AbstractHorse h && bonds(h)) {
			pat(p, h);
			return true;
		}
		ServerLevel level = p.level();
		level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 2, 1.5F);
		level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 2, 2);
		UUID last = p.getAttached(LAST);
		AbstractHorse h = ALL.stream().filter(x -> x.level() == level && x.isAlive() && owns(p, x))
			.min(Comparator.<AbstractHorse>comparingInt(x -> x.getUUID().equals(last) ? 0 : 1).thenComparingDouble(x -> x.distanceToSqr(p))).orElse(null);
		if (h == null) {
			say(p, "nobody");
			return false;
		}
		if (isDown(h)) {
			say(p, "lies", h.getDisplayName(), (int) h.distanceTo(p));
			return false;
		}
		if (h.distanceTo(p) > HEARS[level(h) - 1]) {
			say(p, "far", h.getDisplayName(), HEARS[level(h) - 1]);
			return false;
		}
		if (h.isLeashed() || h.isVehicle() || h.isPassenger()) {
			say(p, "held", h.getDisplayName());
			return false;
		}
		Now n = now(h);
		n.calls = p.getUUID();
		n.until = level.getGameTime() + COMES;
		n.was = null;
		h.playSound(SoundEvents.HORSE_AMBIENT, 2, 1);
		say(p, "comes", h.getDisplayName());
		return true;
	}

	private static void comes(ServerLevel level, AbstractHorse h, Now n) {
		Player p = level.getPlayerByUUID(n.calls);
		if (p == null || level.getGameTime() > n.until || h.isVehicle() || h.isLeashed() || h.distanceTo(p) < 3.5) {
			n.calls = null;
			h.getNavigation().stop();
			return;
		}
		if (h.tickCount % 10 != 0) return;
		h.setEating(false);
		// It cannot find a way for far, so it takes it piece by piece.
		Vec3 to = p.position();
		double far = h.distanceTo(p);
		if (far > 20) to = h.position().add(to.subtract(h.position()).scale(16 / far));
		double y = far > 20 ? level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(to.x), (int) Math.floor(to.z)) : to.y;
		h.getNavigation().moveTo(to.x, y, to.z, 2);
		// Something is in the way that it cannot get around.
		if (h.tickCount % 60 == 0) {
			if (n.was != null && n.was.distanceTo(h.position()) < 1.5) {
				Vec3 near = net.minecraft.world.entity.ai.util.LandRandomPos.getPosTowards(h, 12, 7, p.position());
				if (near != null) h.randomTeleport(near.x, near.y, near.z, false);
			}
			n.was = h.position();
		}
	}

	// ---------------------------------------------------------------- riding it

	private static boolean scary(LivingEntity e) {
		return e.isAlive() && (e instanceof Beast && !(e instanceof Companion c && c.tame()) || e instanceof Feral || e instanceof Enemy && e.getBbWidth() > 0.9F);
	}

	private static void rear(AbstractHorse h) {
		h.setEating(false);
		h.setStanding(20);
		h.playSound(SoundEvents.HORSE_ANGRY, 1, 1);
	}

	private static void ridden(ServerLevel level, ServerPlayer p, AbstractHorse h, Now n) {
		int l = level(h), most = STAMINA[l - 1], wind = Math.min(stamina(h), most);
		boolean own = owns(p, h);
		if (!n.met) {
			n.met = true;
			n.was = null;
			if (own) {
				p.setAttached(LAST, h.getUUID());
				tellLevel(p, h);
			}
		}
		if (!h.isTamed()) return;
		Vec3 at = h.position();
		double step = n.was == null ? 0 : at.subtract(n.was).horizontalDistance();
		n.was = at;
		Input in = p.getLastClientInput();
		boolean saddled = h.isSaddled();
		// Galloping, for as long as it has the breath.
		boolean wants = saddled && in.sprint() && in.forward() && n.skids == 0;
		if (n.winded && wind > most * 0.4F) n.winded = false;
		boolean was = n.gallops;
		n.gallops = wants && !n.winded && wind > 0;
		if (n.gallops && step > 0.05) {
			if (--wind <= 0) {
				n.winded = true;
				h.playSound(SoundEvents.HORSE_BREATHE, 1.5F, 0.8F);
				if (own) add(h, p, -1);
			}
			if (h.tickCount % 6 == 0) {
				level.playSound(null, h.blockPosition(), SoundEvents.HORSE_GALLOP, SoundSource.NEUTRAL, 0.5F, 1.1F);
				dust(level, h, 4);
			}
		} else if (wind < most && h.tickCount % 2 == 0) wind++;
		if (wind != stamina(h)) h.setAttached(WIND, wind);
		// Pulled up out of a gallop it slides to a halt.
		if (was && in.backward() && n.skids == 0) {
			n.skids = 12;
			n.gallops = false;
			level.playSound(null, h.blockPosition(), SoundEvents.HORSE_LAND, SoundSource.NEUTRAL, 1.2F, 0.7F);
			if (l >= 3) rear(h);
		}
		if (n.skids > 0) {
			n.skids--;
			dust(level, h, 8);
		}
		set(h, Attributes.MOVEMENT_SPEED, "gallop", n.skids > 0 ? -0.9 : n.gallops ? GALLOP : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, false);
		// It rears when it is asked to, standing still.
		if (n.reared > 0) n.reared--;
		else if (saddled && l >= 2 && in.backward() && in.sprint() && step < 0.12 && n.skids == 0) {
			rear(h);
			n.reared = 40;
		}
		if ((n.gallops || wind < most) && h.tickCount % 4 == 0) {
			int full = Math.round(wind * 10F / most);
			p.displayClientMessage(Component.translatable("living_seasons.horse.stamina", "|".repeat(full * 2)).withStyle(n.winded ? ChatFormatting.RED : ChatFormatting.GREEN).append(Component.literal("|".repeat(20 - full * 2)).withStyle(ChatFormatting.DARK_GRAY)), true);
		}
		if (!own) return;
		// A long way together.
		if (step < 2) n.way += step;
		if (n.way > 40) {
			n.way -= 40;
			add(h, p, 2);
		}
		if (n.spooked > 0) n.spooked--;
		else if (h.tickCount % 20 == 0) {
			List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, h.getBoundingBox().inflate(9, 4, 9), e -> scary(e) && h.hasLineOfSight(e));
			if (!near.isEmpty()) {
				n.spooked = 100;
				if (h.getRandom().nextFloat() < SPOOKS[l - 1]) spook(p, h);
			}
		}
	}

	/** Rears, and one that does not know its rider well throws them off. */
	public static void spook(ServerPlayer p, AbstractHorse h) {
		rear(h);
		say(p, "spooked", h.getDisplayName());
		if (level(h) == 1) h.ejectPassengers();
	}

	private static void dust(ServerLevel level, AbstractHorse h, int n) {
		var on = h.getBlockStateOn();
		if (!on.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, on), h.getX(), h.getY() + 0.1, h.getZ(), n, 0.5, 0.05, 0.5, 0.1);
	}

	// ---------------------------------------------------------------- on its own

	/** Kicks whoever comes too close to it or its rider. */
	private static void kicks(ServerLevel level, AbstractHorse h, Now n) {
		int l = level(h);
		if (n.kicked > 0) n.kicked--;
		else if (l >= 3 && h.isTamed() && h.tickCount % 5 == 0) {
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, h.getBoundingBox().inflate(1.6, 0.5, 1.6), e -> e.isAlive() && e instanceof Enemy && !(e instanceof Companion c && c.tame()))) {
				Player rider = h.getControllingPassenger() instanceof Player p ? p : null;
				e.hurtServer(level, rider != null ? level.damageSources().playerAttack(rider) : level.damageSources().mobAttack(h), 4 + 2 * (l - 2));
				e.knockback(1.2, h.getX() - e.getX(), h.getZ() - e.getZ());
				rear(h);
				level.playSound(null, h.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 1, 0.8F);
				n.kicked = 60;
				return;
			}
		}
	}

	private static void led(AbstractHorse h, Now n, Player p) {
		Vec3 at = h.position();
		double step = n.was == null ? 0 : at.subtract(n.was).horizontalDistance();
		n.was = at;
		if (step < 2) n.way += step;
		if (n.way > 30) {
			n.way -= 30;
			add(h, p, 2);
		}
	}

	private static void tick(ServerLevel level, AbstractHorse h) {
		Now n = now(h);
		if (h.hasAttached(DOWN)) {
			lies(level, h);
			return;
		}
		if (h.getFirstPassenger() instanceof ServerPlayer p) ridden(level, p, h, n);
		else {
			if (n.met) {
				n.met = n.gallops = false;
				n.skids = 0;
				n.was = null;
				set(h, Attributes.MOVEMENT_SPEED, "gallop", 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, false);
			}
			if (h.tickCount % 2 == 0 && stamina(h) < STAMINA[level(h) - 1]) h.setAttached(WIND, stamina(h) + 1);
			if (n.calls != null) comes(level, h, n);
			else if (h.getLeashHolder() instanceof Player p && owns(p, h)) led(h, n, p);
		}
		kicks(level, h, n);
	}

	// ---------------------------------------------------------------- going down

	private static void lies(ServerLevel level, AbstractHorse h) {
		if (h.tickCount % 20 != 0) return;
		int left = h.getAttached(DOWN) - 20;
		if (left <= 0) {
			h.removeAttached(DOWN);
			h.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
			return;
		}
		h.setAttached(DOWN, left);
		if (left % 40 == 0) {
			show(level, h, ParticleTypes.SMOKE, 3);
			h.playSound(SoundEvents.HORSE_BREATHE, 1, 0.7F);
		}
	}

	private static boolean dies(LivingEntity e, DamageSource from, float amount) {
		if (!(e instanceof AbstractHorse h) || !bonds(h) || !h.isTamed() || h.isBaby() || from.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
		h.setHealth(1);
		h.setAttached(DOWN, SAVED);
		h.ejectPassengers();
		h.setNoAi(true);
		h.clearFire();
		now(h).calls = null;
		h.playSound(SoundEvents.HORSE_DEATH, 1, 1);
		add(h, null, -10);
		if (h.getOwnerReference() != null && h.level().getPlayerByUUID(h.getOwnerReference().getUUID()) instanceof Player p) p.displayClientMessage(Component.translatable("living_seasons.horse.down", h.getDisplayName()).withStyle(ChatFormatting.RED), false);
		return false;
	}

	public static void revive(ServerLevel level, AbstractHorse h) {
		h.removeAttached(DOWN);
		h.setNoAi(false);
		h.setHealth(h.getMaxHealth() / 2);
		show(level, h, ParticleTypes.HEART, 8);
		rear(h);
	}

	public record Key() implements CustomPacketPayload {
		public static final Type<Key> TYPE = new Type<>(LivingSeasons.id("whistle"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Key> CODEC = StreamCodec.unit(new Key());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	static class Brush extends Item {
		Brush(Properties props) {
			super(props);
		}
	}

	static class Whistle extends Item {
		Whistle(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			if (p instanceof ServerPlayer sp) {
				whistle(sp);
				p.getCooldowns().addCooldown(p.getItemInHand(hand), 20);
			}
			return InteractionResult.SUCCESS;
		}
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(t -> {
			t.accept(BRUSH);
			t.accept(WHISTLE);
		});
		PayloadTypeRegistry.playC2S().register(Key.TYPE, Key.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Key.TYPE, (key, c) -> {
			ServerPlayer p = c.player();
			// Patting it takes no whistle.
			if (p.isSpectator() || p.getCooldowns().isOnCooldown(new ItemStack(WHISTLE))) return;
			if (!p.isPassenger() && !p.getInventory().contains(new ItemStack(WHISTLE))) {
				say(p, "no_whistle");
				return;
			}
			whistle(p);
			p.getCooldowns().addCooldown(new ItemStack(WHISTLE), 20);
		});
		UseEntityCallback.EVENT.register((p, level, hand, e, hit) -> {
			if (p.isSpectator() || !(e instanceof AbstractHorse h) || !bonds(h)) return InteractionResult.PASS;
			ItemStack s = p.getItemInHand(hand);
			return s.is(BRUSH) && !isDown(h) ? brush(p, h, s, hand) : touched(p, level, hand, h);
		});
		ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
			if (e instanceof AbstractHorse h && bonds(h)) ALL.add(h);
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((e, level) -> {
			if (e instanceof AbstractHorse h) {
				ALL.remove(h);
				NOW.remove(h);
			}
		});
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			for (AbstractHorse h : List.copyOf(ALL)) if (h.level() == level && h.isAlive() && level.isPositionEntityTicking(h.blockPosition())) tick(level, h);
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register(Bond::dies);
		// Nobody hits one that lies there, and nobody hurts their own horse for free.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, from, n) -> !isDown(e) || from.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((e, from, dealt, taken, blocked) -> {
			if (e instanceof AbstractHorse h && bonds(h) && taken > 0 && from.getEntity() instanceof Player p && owns(p, h)) add(h, p, -15);
		});
	}
}
