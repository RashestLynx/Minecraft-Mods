package dev.livingseasons.mixin.client;

import dev.livingseasons.horse.Bond;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A horse that went down lies on its side, like one that died. */
@Mixin(LivingEntityRenderer.class)
public class HorseDownMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void livingSeasons$down(LivingEntity who, LivingEntityRenderState s, float partial, CallbackInfo info) {
		if (Bond.isDown(who)) s.deathTime = 21;
	}
}
