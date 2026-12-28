package dev.livingseasons.mixin.client;

import dev.livingseasons.gun.Gun;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Looking through the scope of a gun is like looking through a spyglass. */
@Mixin(Player.class)
public class PlayerScopeMixin {
	@Inject(method = "isScoping", at = @At("HEAD"), cancellable = true)
	private void livingSeasons$scope(CallbackInfoReturnable<Boolean> cir) {
		if (Gun.zoom((Player) (Object) this) > 1) cir.setReturnValue(true);
	}
}
