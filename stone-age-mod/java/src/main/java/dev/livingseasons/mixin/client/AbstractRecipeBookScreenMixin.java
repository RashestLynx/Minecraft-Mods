package dev.livingseasons.mixin.client;

import dev.livingseasons.item.Backpack;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.RecipeBookMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The screens with a recipe book, the inventory among them, decide for themselves what is outside. */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class AbstractRecipeBookScreenMixin extends AbstractContainerScreen<RecipeBookMenu> {
	private AbstractRecipeBookScreenMixin(RecipeBookMenu menu, Inventory pockets, Component title) {
		super(menu, pockets, title);
	}

	/** A click on the added rows is not one outside, which would throw things on the ground. */
	@Inject(method = "hasClickedOutside", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$inside(double x, double y, int left, int top, CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValue() && Backpack.shown(menu) && x >= left && x < left + imageWidth && y >= top && y < top + imageHeight + Backpack.TALLER) info.setReturnValue(false);
	}
}
