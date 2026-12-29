package dev.livingseasons.mixin;

import dev.flintfall.Deep;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Crops eat what is in the soil, and wait when there is nothing left. */
@Mixin(StemBlock.class)
public class StemSoilMixin {
	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void stoneAge$hungry(BlockState s, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		if (Deep.starves(level, pos, s)) ci.cancel();
	}

	@Inject(method = "randomTick", at = @At("RETURN"))
	private void stoneAge$fed(BlockState s, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		if (level.getBlockState(pos) != s) Deep.grown(level, pos, s);
	}
}
