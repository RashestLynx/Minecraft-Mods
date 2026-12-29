package dev.livingseasons.mixin;

import dev.flintfall.Deep;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Bone meal feeds the soil under a crop. */
@Mixin(BoneMealItem.class)
public class BoneMealMixin {
	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void stoneAge$soil(UseOnContext c, CallbackInfoReturnable<InteractionResult> cir) {
		if (Deep.boneMeal(c)) cir.setReturnValue(InteractionResult.SUCCESS);
	}
}
