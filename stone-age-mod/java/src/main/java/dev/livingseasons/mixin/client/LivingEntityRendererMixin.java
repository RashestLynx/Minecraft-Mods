package dev.livingseasons.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.livingseasons.arms.Down;
import dev.livingseasons.client.Falling;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Falls over, lies there, twitches when it was tased, and gets up again. Works for everything that lives, whatever its shape. */
@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void livingWeapons$look(LivingEntity e, LivingEntityRenderState s, float partial, CallbackInfo ci) {
		Down.Fall f = e.getAttached(Down.FALL);
		float time = f == null ? 0 : e.level().getGameTime() + partial, over = f == null ? 0 : Down.over(f, time);
		s.setData(Falling.OVER, over);
		if (over <= 0) return;
		s.setData(Falling.SHAKES, f.asleep() ? 0F : over);
		// The legs kick while the current is on.
		s.walkAnimationPos = time * 2.3F;
		s.walkAnimationSpeed = f.asleep() ? 0 : 0.3F * over * (0.5F + 0.5F * Mth.sin(time * 0.9F));
		s.yRot *= 1 - over;
		s.xRot = f.asleep() ? 0 : Mth.sin(time * 1.9F) * 8 * over;
	}

	@Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
	private void livingWeapons$fall(LivingEntityRenderState s, PoseStack pose, float yaw, float scale, CallbackInfo ci) {
		float over = s.getDataOrDefault(Falling.OVER, 0F), shakes = s.getDataOrDefault(Falling.SHAKES, 0F);
		if (over <= 0) return;
		// People and the like fall on their back, what has four legs on its side.
		boolean tall = s.boundingBoxHeight > s.boundingBoxWidth * 1.7F;
		float thick = tall ? 0.14F * s.boundingBoxHeight / 1.8F : s.boundingBoxWidth * 0.35F, t = s.ageInTicks;
		pose.translate(shakes * 0.02F * Mth.sin(t * 2.7F), over * thick, shakes * 0.02F * Mth.cos(t * 3.1F));
		pose.mulPose((tall ? Axis.XP : Axis.ZP).rotationDegrees(90 * over));
		if (shakes > 0) pose.mulPose(Axis.YP.rotationDegrees(shakes * 5 * Mth.sin(t * 2.2F)));
	}
}
