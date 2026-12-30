package dev.livingseasons.mixin;

import dev.livingseasons.space.Moon;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Everything weighs a sixth on the moon. */
@Mixin(Entity.class)
public class MoonGravityMixin {
	@Inject(method = "getGravity", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$light(CallbackInfoReturnable<Double> cir) {
		if (cir.getReturnValueD() != 0 && Moon.on(((Entity) (Object) this).level())) cir.setReturnValue(cir.getReturnValueD() * Moon.GRAVITY);
	}
}
