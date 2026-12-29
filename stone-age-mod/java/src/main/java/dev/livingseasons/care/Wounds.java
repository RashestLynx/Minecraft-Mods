package dev.livingseasons.care;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.item.Warmth;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** What a fight, a fall or the cold leaves behind, and what heals it. */
public class Wounds {
	/** Ticks a cut bleeds by itself, a leg takes to heal, and how long an infection and a fever last without medicine. */
	public static final int BLEEDS = 900, HEALS = 7200, INFECTED = 12000, FEVERISH = 4800;
	/** A blow this strong may cut, a fall this hard may break a leg. */
	private static final float CUTS = 4, BREAKS = 6;
	/** Of the cuts nobody looked after, this many go bad. */
	private static final float DIRTY = 0.45F;
	/** Seconds without any warmth until fingers freeze, and until more does. */
	private static final int NIPS = 25, BITES = 80, CHILLS = 45;

	private static class Wound extends MobEffect {
		private final int every;

		/** Does something every so many ticks, or never. */
		Wound(int color, int every) {
			super(MobEffectCategory.HARMFUL, color);
			this.every = every;
		}

		@Override
		public boolean shouldApplyEffectTickThisTick(int left, int level) {
			return every > 0 && (left % (every >> level) == 0 || left == 1);
		}
	}

	public static final Holder<MobEffect> BLEEDING = effect("bleeding", new Wound(0xa31515, 80) {
		@Override
		public boolean applyEffectTick(ServerLevel level, LivingEntity who, int amplifier) {
			// It stops short of killing, except where life is hard.
			if (who.getHealth() > 2 || level.getDifficulty() == Difficulty.HARD) who.hurtServer(level, level.damageSources().source(BLED), 1);
			level.sendParticles(new DustParticleOptions(0x8f1010, 1), who.getX(), who.getY() + who.getBbHeight() * 0.5, who.getZ(), 6, 0.2, 0.3, 0.2, 0);
			return true;
		}
	});
	public static final Holder<MobEffect> BROKEN_LEG = effect("broken_leg", new Wound(0xd9d2b8, 0)
		.addAttributeModifier(Attributes.MOVEMENT_SPEED, LivingSeasons.id("broken_leg"), -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
		.addAttributeModifier(Attributes.JUMP_STRENGTH, LivingSeasons.id("broken_leg"), -0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	public static final Holder<MobEffect> INFECTION = effect("infection", new Wound(0x6f8f2a, 240) {
		@Override
		public boolean applyEffectTick(ServerLevel level, LivingEntity who, int amplifier) {
			if (who.getHealth() > 6) who.hurtServer(level, level.damageSources().source(BLED), 1);
			return true;
		}
	}.addAttributeModifier(Attributes.ATTACK_DAMAGE, LivingSeasons.id("infection"), -0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	public static final Holder<MobEffect> FEVER = effect("fever", new Wound(0xe0703a, 40) {
		@Override
		public boolean applyEffectTick(ServerLevel level, LivingEntity who, int amplifier) {
			if (who instanceof Player p) p.causeFoodExhaustion(0.35F);
			return true;
		}
	}.addAttributeModifier(Attributes.MOVEMENT_SPEED, LivingSeasons.id("fever"), -0.15, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
		.addAttributeModifier(Attributes.BLOCK_BREAK_SPEED, LivingSeasons.id("fever"), -0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	/** Two hearts are frozen off, then four, until somebody is warm through and through again. */
	public static final Holder<MobEffect> FROSTBITE = effect("frostbite", new Wound(0x8fd0f0, 0)
		.addAttributeModifier(Attributes.MAX_HEALTH, LivingSeasons.id("frostbite"), -4, AttributeModifier.Operation.ADD_VALUE));

	public static final ResourceKey<net.minecraft.world.damagesource.DamageType> BLED = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("wound"));

	public static final Item LEAF_BANDAGE = item("leaf_bandage", p -> new Care(p, 2, Set.of(BLEEDING)));
	public static final Item SPLINT = item("splint", p -> new Care(p, 0, Set.of(BROKEN_LEG)));
	public static final Item HERB_MEDICINE = item("herb_medicine", p -> new Care(p, 4, Set.of(INFECTION, FEVER)));

	/** Seconds somebody has been without any warmth, or below zero, by a fire since. */
	private static final AttachmentType<Integer> FROZEN = AttachmentRegistry.createPersistent(LivingSeasons.id("frozen"), Codec.INT);

	private static Holder<MobEffect> effect(String name, MobEffect e) {
		return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, LivingSeasons.id(name), e);
	}

	private static Item item(String name, Function<Item.Properties, Item> make) {
		return Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), make, new Item.Properties().stacksTo(16));
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((who, source, dealt, taken, blocked) -> {
			if (who instanceof ServerPlayer p && !blocked && on(p)) blow(p, source, taken);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			e.accept(LEAF_BANDAGE);
			e.accept(SPLINT);
			e.accept(HERB_MEDICINE);
		});
	}

	/** What a blow of this strength does besides hurting. */
	public static void blow(ServerPlayer p, DamageSource source, float taken) {
		float luck = p.getRandom().nextFloat();
		if (source.is(DamageTypeTags.IS_FALL)) {
			if (taken >= BREAKS && luck < (taken - BREAKS + 2) * 0.12F) hurt(p, BROKEN_LEG);
			return;
		}
		boolean sharp = source.getDirectEntity() instanceof LivingEntity || source.getDirectEntity() instanceof AbstractArrow;
		if (sharp && !source.is(DamageTypeTags.IS_EXPLOSION) && taken >= CUTS && luck < Math.min(0.6F, 0.15F + (taken - CUTS) * 0.08F)) hurt(p, BLEEDING);
	}

	private static boolean on(ServerPlayer p) {
		return SeasonConfig.INSTANCE.wounds && p.isAlive() && !p.isCreative() && !p.isSpectator() && p.level().getDifficulty() != Difficulty.PEACEFUL;
	}

	public static void hurt(ServerPlayer p, Holder<MobEffect> what) {
		boolean first = !p.hasEffect(what);
		int again = what == BLEEDING && !first ? 1 : 0;
		int lasts = what == BLEEDING ? BLEEDS : what == BROKEN_LEG ? HEALS : what == INFECTION ? INFECTED : FEVERISH;
		p.addEffect(new MobEffectInstance(what, lasts, again, false, false, true));
		if (what == BROKEN_LEG && first) p.level().playSound(null, p.blockPosition(), SoundEvents.TURTLE_EGG_CRACK, p.getSoundSource(), 1, 0.6F);
		if (first) p.displayClientMessage(Component.translatable("living_seasons.wound." + what.unwrapKey().orElseThrow().identifier().getPath()), true);
	}

	/** Once a second for everybody. */
	public static void tick(ServerLevel level, ServerPlayer p) {
		if (!on(p)) return;
		MobEffectInstance cut = p.getEffect(BLEEDING);
		if (cut != null && cut.getDuration() <= 20) {
			// Nobody put anything on it.
			p.removeEffect(BLEEDING);
			if (p.getRandom().nextFloat() < DIRTY) hurt(p, INFECTION);
		}
		int cold = p.getAttachedOrElse(FROZEN, 0);
		if (Warmth.left(p) <= 0 && Warmth.outInCold(level, p)) {
			cold = Math.max(0, cold) + 1;
			p.setAttached(FROZEN, cold);
			if (cold == NIPS || cold == BITES) bite(p, cold == NIPS ? 0 : 1);
			if (cold == CHILLS && !p.hasEffect(FEVER)) hurt(p, FEVER);
		} else if (p.hasEffect(FROSTBITE)) {
			// Warm hands come back slowly.
			if (Warmth.left(p) < 1 || !Warmth.byFire(level, p)) return;
			cold = Math.min(0, cold) - 1;
			p.setAttached(FROZEN, cold);
			if (cold > -10) return;
			p.removeEffect(FROSTBITE);
			p.removeAttached(FROZEN);
			p.displayClientMessage(Component.translatable("living_seasons.wound.thawed"), true);
		} else if (cold != 0) p.removeAttached(FROZEN);
	}

	public static void bite(ServerPlayer p, int how) {
		p.addEffect(new MobEffectInstance(FROSTBITE, MobEffectInstance.INFINITE_DURATION, how, false, false, true));
		if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
		p.displayClientMessage(Component.translatable("living_seasons.wound.frostbite"), true);
	}

	/** What a healer or medicine can do something about. Only a fire helps against frostbite. */
	private static final List<Holder<MobEffect>> CURED = List.of(BLEEDING, BROKEN_LEG, INFECTION, FEVER);

	public static boolean any(LivingEntity who) {
		return CURED.stream().anyMatch(who::hasEffect);
	}

	public static void cure(LivingEntity who) {
		CURED.forEach(who::removeEffect);
	}
}
