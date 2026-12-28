package dev.livingseasons.mixin;

import dev.livingseasons.age.Ages;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In the Stone Age bare hands do not even scratch a tree. */
@Mixin(Player.class)
public class PlayerDigMixin {
	@Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
	private void livingSeasons$tooHard(BlockState s, CallbackInfoReturnable<Float> cir) {
		if (Ages.barred((Player) (Object) this, s)) cir.setReturnValue(0F);
	}
}
