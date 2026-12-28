package dev.livingseasons.mixin;

import dev.livingseasons.item.Backpack;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What no longer fits in the pockets goes into the backpack. */
@Mixin(Inventory.class)
public class InventoryMixin {
	@Shadow
	@Final
	public Player player;

	@Inject(method = "add(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$overflow(ItemStack stack, CallbackInfoReturnable<Boolean> info) {
		if (!stack.isEmpty() && !player.level().isClientSide() && Backpack.overflow(player, stack)) info.setReturnValue(true);
	}
}
