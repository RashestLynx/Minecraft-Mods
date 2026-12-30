package dev.livingseasons.mixin.client;

import dev.livingseasons.client.SpaceClient;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Without air there is hardly anything to hear. */
@Mixin(SoundEngine.class)
public class MoonSilenceMixin {
	@Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$silence(SoundInstance s, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(SpaceClient.muffled(s, cir.getReturnValueF()));
	}
}
