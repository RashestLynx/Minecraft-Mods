package dev.livingseasons.mixin;

import dev.livingseasons.age.Locks;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What belongs to a later age stays on the crafting table. */
@Mixin(Slot.class)
public class SlotMixin {
	@Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
	private void livingSeasons$age(Player p, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof ResultSlot s && Locks.stops(p, s.getItem().getItem())) cir.setReturnValue(false);
	}
}
