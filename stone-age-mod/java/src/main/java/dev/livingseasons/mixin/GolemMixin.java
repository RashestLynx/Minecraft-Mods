package dev.livingseasons.mixin;

import dev.livingseasons.beast.Companion;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Golems leave tame animals alone. */
@Mixin(LivingEntity.class)
public class GolemMixin {
	@Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
	private void livingSeasons$tame(LivingEntity who, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof AbstractGolem && who instanceof Companion c && c.tame()) cir.setReturnValue(false);
	}
}
