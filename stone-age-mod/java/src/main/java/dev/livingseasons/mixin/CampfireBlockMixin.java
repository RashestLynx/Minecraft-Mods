package dev.livingseasons.mixin;

import dev.livingseasons.age.Ages;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In the Stone Age a new campfire is only wood. Somebody has to light it. */
@Mixin(CampfireBlock.class)
public class CampfireBlockMixin {
	@Inject(method = "getStateForPlacement", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$cold(BlockPlaceContext c, CallbackInfoReturnable<BlockState> cir) {
		if (cir.getReturnValue() != null && c.getPlayer() != null && Ages.stone(c.getPlayer())) cir.setReturnValue(cir.getReturnValue().setValue(CampfireBlock.LIT, false));
	}
}
