package dev.livingseasons.pad.mixin;

import dev.livingseasons.pad.Pad;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The left stick, and the buttons for jumping, sneaking and sprinting, on top of the keys. */
@Mixin(KeyboardInput.class)
abstract class PadMoveMixin extends ClientInput {
	@Inject(method = "tick", at = @At("TAIL"))
	private void livingSeasons$pad(CallbackInfo ci) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null || !Pad.plays()) return;
		float f = Pad.forward(), l = Pad.left();
		Input k = keyPresses;
		keyPresses = new Input(k.forward() || f > 0.3F, k.backward() || f < -0.3F, k.left() || l > 0.3F, k.right() || l < -0.3F, k.jump() || Pad.holds("jump"), k.shift() || Pad.sneaks(p), k.sprint() || Pad.holds("sprint"));
		// How far the stick is pushed is how fast one walks.
		if (f != 0 || l != 0) moveVector = new Vec2(l, f);
	}
}
