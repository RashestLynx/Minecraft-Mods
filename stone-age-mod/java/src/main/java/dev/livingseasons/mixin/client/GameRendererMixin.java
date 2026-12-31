package dev.livingseasons.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.client.Falling;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** And on their side, shaking. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "bobHurt", at = @At("HEAD"))
	private void livingWeapons$roll(PoseStack pose, float partial, CallbackInfo ci) {
		if (minecraft.player == null || minecraft.getCameraEntity() != minecraft.player || !minecraft.options.getCameraType().isFirstPerson()) return;
		float over = Falling.over(minecraft.player, partial);
		if (over <= 0) return;
		float t = minecraft.player.tickCount + partial, shake = Falling.shakes(minecraft.player) ? minecraft.options.damageTiltStrength().get().floatValue() : 0;
		pose.mulPose(Axis.ZP.rotationDegrees(over * (68 + shake * 2 * Mth.sin(t * 2.4F))));
	}
}
