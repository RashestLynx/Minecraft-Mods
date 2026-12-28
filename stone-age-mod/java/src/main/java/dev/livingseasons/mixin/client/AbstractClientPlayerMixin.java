package dev.livingseasons.mixin.client;

import dev.livingseasons.gun.Gun;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public class AbstractClientPlayerMixin {
	@Inject(method = "getFieldOfViewModifier", at = @At("HEAD"), cancellable = true)
	private void livingSeasons$zoom(boolean firstPerson, float scale, CallbackInfoReturnable<Float> cir) {
		float zoom = Gun.zoom((AbstractClientPlayer) (Object) this);
		if (firstPerson && zoom > 1) cir.setReturnValue(1 / zoom);
	}
}
