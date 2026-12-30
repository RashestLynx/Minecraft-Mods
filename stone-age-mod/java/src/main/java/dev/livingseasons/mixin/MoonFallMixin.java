package dev.livingseasons.mixin;

import dev.livingseasons.space.Moon;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** So one may fall six times as far there. */
@Mixin(LivingEntity.class)
public class MoonFallMixin {
	@ModifyVariable(method = "calculateFallPower", at = @At("HEAD"), argsOnly = true)
	private double livingSeasons$soft(double far) {
		return Moon.on(((LivingEntity) (Object) this).level()) ? far * Moon.GRAVITY : far;
	}
}
