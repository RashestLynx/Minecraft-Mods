package dev.livingseasons.mixin.client;

import dev.livingseasons.client.Harness;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever drives a wagon holds the reins in both hands. */
@Mixin(PlayerModel.class)
public class ReinsMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
	private void livingSeasons$holdsReins(AvatarRenderState s, CallbackInfo info) {
		if (Boolean.TRUE.equals(s.getData(Harness.REINS))) Harness.pose((PlayerModel) (Object) this);
	}
}
