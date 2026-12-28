package dev.livingseasons.mixin.client;

import dev.livingseasons.item.Backpack;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.NonNullList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The creative inventory has its own way of moving things, which knows nothing of the back. */
@Mixin(CreativeModeInventoryScreen.class)
public class CreativeModeInventoryScreenMixin {
	@Redirect(method = "selectTab", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/NonNullList;size()I"))
	private int livingSeasons$without(NonNullList<?> slots) {
		return Math.min(slots.size(), Backpack.BACK);
	}
}
