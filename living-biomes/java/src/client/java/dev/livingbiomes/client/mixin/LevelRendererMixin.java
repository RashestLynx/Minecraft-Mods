package dev.livingbiomes.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.livingbiomes.client.Sky;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The real clouds replace the decorative ones. */
@Mixin(LevelRenderer.class)
class LevelRendererMixin {
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void livingbiomes$hideVanillaClouds(PoseStack pose, Matrix4f frustum, Matrix4f projection, float partialTick,
                                           double x, double y, double z, CallbackInfo ci) {
        if (Sky.isActive()) ci.cancel();
    }
}
