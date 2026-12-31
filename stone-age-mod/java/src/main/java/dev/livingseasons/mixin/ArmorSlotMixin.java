package dev.livingseasons.mixin;

import dev.livingseasons.age.Locks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nobody puts on what belongs to a later age. */
@Mixin(targets = "net.minecraft.world.inventory.ArmorSlot")
public class ArmorSlotMixin {
	@Shadow
	@Final
	private LivingEntity owner;

	@Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
	private void livingSeasons$age(ItemStack s, CallbackInfoReturnable<Boolean> cir) {
		if (owner instanceof Player p && Locks.locked(p, s)) cir.setReturnValue(false);
	}
}
