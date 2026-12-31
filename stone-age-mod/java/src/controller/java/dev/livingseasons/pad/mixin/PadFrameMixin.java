package dev.livingseasons.pad.mixin;

import dev.livingseasons.pad.Pad;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The controller is read once a frame, where the game reads the mouse. */
@Mixin(MouseHandler.class)
abstract class PadFrameMixin {
	@Inject(method = "handleAccumulatedMovement", at = @At("HEAD"))
	private void livingSeasons$pad(CallbackInfo ci) {
		Pad.frame(Minecraft.getInstance());
	}

	@Inject(method = "onMove", at = @At("HEAD"))
	private void livingSeasons$moved(long window, double x, double y, CallbackInfo ci) {
		MouseHandler m = (MouseHandler) (Object) this;
		if (x != m.xpos() || y != m.ypos()) Pad.mouseMoved();
	}
}
