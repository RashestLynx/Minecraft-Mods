package dev.livingseasons.mixin.client;

import dev.livingseasons.item.Backpack;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The inventory is three rows taller with a backpack: it stays in the middle of the screen, with the hotbar at its foot. */
@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin {
	@Shadow
	@Final
	protected AbstractContainerMenu menu;
	@Shadow
	protected int topPos;
	@Shadow
	protected int imageWidth;

	@Inject(method = "init", at = @At("TAIL"))
	private void livingSeasons$grow(CallbackInfo info) {
		if (!((Object) this instanceof InventoryScreen)) return;
		int more = Backpack.shown(menu) ? Backpack.TALLER : 0;
		topPos -= more / 2;
		for (int i = InventoryMenu.USE_ROW_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) ((SlotAccessor) menu.slots.get(i)).livingSeasons$setY(142 + more);
	}

	/** A click on the added rows is not one outside, which would throw things on the ground. */
	@Inject(method = "hasClickedOutside", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$inside(double x, double y, int left, int top, CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValue() && Backpack.shown(menu) && x >= left && x < left + imageWidth && y >= top && y < top + 166 + Backpack.TALLER) info.setReturnValue(false);
	}
}
