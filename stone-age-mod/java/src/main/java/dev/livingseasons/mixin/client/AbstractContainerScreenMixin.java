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

/** The inventory is taller with a backpack: it stays in the middle of the screen, with the slots of the backpack above those of the pockets. */
@Mixin(AbstractContainerScreen.class)
public class AbstractContainerScreenMixin {
	@Shadow
	@Final
	protected AbstractContainerMenu menu;
	@Shadow
	protected int topPos;

	@Inject(method = "init", at = @At("TAIL"))
	private void livingSeasons$grow(CallbackInfo info) {
		if (!((Object) this instanceof InventoryScreen)) return;
		int more = Backpack.shown(menu) ? Backpack.TALLER : 0;
		topPos -= more / 2;
		for (int i = InventoryMenu.INV_SLOT_START; i < InventoryMenu.INV_SLOT_END; i++) ((SlotAccessor) menu.slots.get(i)).livingSeasons$setY(84 + more + (i - InventoryMenu.INV_SLOT_START) / 9 * 18);
		for (int i = InventoryMenu.USE_ROW_SLOT_START; i < InventoryMenu.USE_ROW_SLOT_END; i++) ((SlotAccessor) menu.slots.get(i)).livingSeasons$setY(142 + more);
	}
}
