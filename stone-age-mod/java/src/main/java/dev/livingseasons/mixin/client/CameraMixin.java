package dev.livingseasons.mixin.client;

import dev.livingseasons.client.Falling;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever falls over sees the world from the ground. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	public abstract Vec3 position();

	@Shadow
	protected abstract void setPosition(Vec3 to);

	@Inject(method = "setup", at = @At("TAIL"))
	private void livingWeapons$down(Level level, Entity who, boolean detached, boolean mirrored, float partial, CallbackInfo ci) {
		float over = detached ? 0 : Falling.over(who, partial);
		if (over > 0) setPosition(position().subtract(0, over * (who.getEyeHeight() - 0.3), 0));
	}
}
