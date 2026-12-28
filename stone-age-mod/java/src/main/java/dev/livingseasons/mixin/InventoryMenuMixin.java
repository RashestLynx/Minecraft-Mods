package dev.livingseasons.mixin;

import dev.livingseasons.item.Backpack;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A slot for the back, and those of the backpack on it. */
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin extends AbstractContainerMenu {
	private InventoryMenuMixin(MenuType<?> type, int id) {
		super(type, id);
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void livingSeasons$back(Inventory pockets, boolean active, Player player, CallbackInfo info) {
		Backpack.Back back = new Backpack.Back(player);
		addSlot(new Backpack.BackSlot(back));
		for (int i = 0; i < Backpack.SLOTS; i++) addSlot(new Backpack.PackSlot(back, i));
	}

	/** Shift-click puts a backpack on, and what no longer fits in the pockets into it. */
	@Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
	private void livingSeasons$wear(Player player, int at, CallbackInfoReturnable<ItemStack> info) {
		Slot from = slots.get(at), back = slots.get(Backpack.BACK);
		if (at >= Backpack.BACK || !from.getItem().is(Backpack.BACKPACK) || back.hasItem() || !from.mayPickup(player)) return;
		ItemStack pack = from.getItem();
		from.setByPlayer(ItemStack.EMPTY);
		back.setByPlayer(pack);
		from.onTake(player, pack);
		info.setReturnValue(ItemStack.EMPTY);
	}

	@Inject(method = "quickMoveStack", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$stow(Player player, int at, CallbackInfoReturnable<ItemStack> info) {
		if (!info.getReturnValue().isEmpty() || at < InventoryMenu.INV_SLOT_START || at >= InventoryMenu.USE_ROW_SLOT_END) return;
		Slot from = slots.get(at);
		if (!from.hasItem() || !slots.get(Backpack.BACK).hasItem()) return;
		ItemStack rest = from.getItem();
		if (!moveItemStackTo(rest, Backpack.FIRST, Backpack.END, false)) return;
		if (rest.isEmpty()) from.setByPlayer(ItemStack.EMPTY);
		else from.setChanged();
	}
}
