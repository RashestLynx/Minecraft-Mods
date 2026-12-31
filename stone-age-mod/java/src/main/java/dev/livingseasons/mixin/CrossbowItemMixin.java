package dev.livingseasons.mixin;

import dev.livingseasons.arms.TacticalCrossbow;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The tactical one is ready sooner. */
@Mixin(CrossbowItem.class)
public class CrossbowItemMixin {
	@Inject(method = "getChargeDuration", at = @At("RETURN"), cancellable = true)
	private static void livingWeapons$faster(ItemStack s, LivingEntity who, CallbackInfoReturnable<Integer> cir) {
		if (s.getItem() instanceof TacticalCrossbow) cir.setReturnValue(Math.max(1, Math.round(cir.getReturnValue() * TacticalCrossbow.FASTER)));
	}
}
