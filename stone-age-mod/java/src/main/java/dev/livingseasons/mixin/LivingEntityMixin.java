package dev.livingseasons.mixin;

import dev.livingseasons.arms.Down;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whoever lies on the ground neither walks nor jumps nor thinks. */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {
	@Inject(method = "isImmobile", at = @At("HEAD"), cancellable = true)
	private void livingWeapons$down(CallbackInfoReturnable<Boolean> cir) {
		if (Down.is((LivingEntity) (Object) this)) cir.setReturnValue(true);
	}
}
