package dev.livingseasons.arms;

import dev.livingseasons.LivingSeasons;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Things that run on a battery. The bar shows what is left in it. They never break: an empty one takes the next battery out of the pockets. */
final class Power {
	private Power() {
	}

	static Item battery() {
		return BuiltInRegistries.ITEM.getValue(LivingSeasons.id("battery"));
	}

	/** Whether there is any left, or a new one to put in. */
	static boolean on(Player p, ItemStack s) {
		if (p.hasInfiniteMaterials() || s.getDamageValue() < s.getMaxDamage()) return true;
		if (AmmoBox.take(p, battery(), 1) == 0) return false;
		s.setDamageValue(0);
		p.level().playSound(null, p.blockPosition(), SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 0.6F, 1.6F);
		return true;
	}

	static void use(Player p, ItemStack s) {
		if (!p.hasInfiniteMaterials()) s.setDamageValue(s.getDamageValue() + 1);
	}

	static Component left(ItemStack s) {
		return Component.translatable("living_seasons.charge", 100 - 100 * s.getDamageValue() / s.getMaxDamage());
	}
}
