package dev.livingseasons.mixin.client;

import dev.livingseasons.item.Backpack;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.world.inventory.RecipeBookMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The book stays level with the top of the inventory, which is higher with a backpack. */
@Mixin(RecipeBookComponent.class)
public abstract class RecipeBookComponentMixin {
	@Shadow
	@Final
	protected RecipeBookMenu menu;

	@Inject(method = "getYOrigin", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$higher(CallbackInfoReturnable<Integer> info) {
		if (Backpack.shown(menu)) info.setReturnValue(info.getReturnValue() - Backpack.TALLER / 2);
	}
}
