package dev.livingseasons.arms;

import dev.livingseasons.LivingSeasons;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/** What one wears or holds up against bullets, and the goggles. */
public final class Gear {
	/** The part of a bullet each of them stops, before all that armor does anyway. */
	public static final float VEST = 0.6F, HELMET = 0.2F;

	private Gear() {
	}

	static ResourceKey<EquipmentAsset> asset(String name) {
		return ResourceKey.create(EquipmentAssets.ROOT_ID, LivingSeasons.id(name));
	}

	static Item.Properties armor(String name, ArmorType type, int defense) {
		return new Item.Properties().humanoidArmor(new ArmorMaterial(32, Map.of(type, defense), 9, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 0, TagKey.create(Registries.ITEM, LivingSeasons.id("repairs_vest")), asset(name)), type);
	}

	/** Up at once, wider than a shield, and no axe knocks it away for long. */
	static BlocksAttacks shield() {
		return new BlocksAttacks(0, 0.3F, List.of(new BlocksAttacks.DamageReduction(110, Optional.empty(), 0, 1)), new BlocksAttacks.ItemDamageFunction(2, 0, 0.5F), Optional.of(DamageTypeTags.BYPASSES_SHIELD),
			Optional.of(SoundEvents.SHIELD_BLOCK), Optional.of(SoundEvents.SHIELD_BREAK));
	}

	/** What is left of a bullet. */
	public static float bullet(LivingEntity e, float damage) {
		float stops = 0;
		if (e.getItemBySlot(EquipmentSlot.CHEST).is(Arms.BULLETPROOF_VEST)) stops += VEST;
		if (e.getItemBySlot(EquipmentSlot.HEAD).is(Arms.COMBAT_HELMET)) stops += HELMET;
		return damage * (1 - stops);
	}

	/** They come on by themselves when it gets dark, and only then use up the battery. */
	public static class Goggles extends Item {
		/** Seconds a battery lasts. */
		public static final int LASTS = 900;

		public Goggles(Properties props) {
			super(props);
		}

		@Override
		public void inventoryTick(ItemStack s, ServerLevel level, Entity who, EquipmentSlot slot) {
			if (slot != EquipmentSlot.HEAD || !(who instanceof Player p) || level.getGameTime() % 20 != 0) return;
			MobEffectInstance now = p.getEffect(MobEffects.NIGHT_VISION);
			boolean ours = now != null && now.isAmbient() && !now.isVisible();
			int light = level.getMaxLocalRawBrightness(net.minecraft.core.BlockPos.containing(p.getEyePosition()));
			boolean on = light <= (ours ? 9 : 7) && Power.on(p, s);
			if (on) {
				Power.use(p, s);
				if (now == null || ours) p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 280, 0, true, false, false));
			} else if (ours) p.removeEffect(MobEffects.NIGHT_VISION);
		}

		@Override
		public void appendHoverText(ItemStack s, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			lines.accept(Power.left(s).copy().withStyle(ChatFormatting.GRAY));
		}
	}

	/** Whoever takes them off sees nothing again at once. */
	static void tick(ServerLevel level) {
		if (level.getGameTime() % 10 == 0) for (Player p : level.players()) {
			MobEffectInstance now = p.getEffect(MobEffects.NIGHT_VISION);
			if (now != null && now.isAmbient() && !now.isVisible() && now.getDuration() <= 280 && !p.getItemBySlot(EquipmentSlot.HEAD).is(Arms.NIGHT_VISION_GOGGLES)) p.removeEffect(MobEffects.NIGHT_VISION);
		}
	}
}
