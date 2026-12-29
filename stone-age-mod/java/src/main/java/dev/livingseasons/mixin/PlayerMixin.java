package dev.livingseasons.mixin;

import dev.livingseasons.world.SeasonEngine;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Hunger drains twice as fast in a blizzard. */
@Mixin(Player.class)
public class PlayerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float livingSeasons$twice(float amount) {
		return (Object) this instanceof ServerPlayer p && p.connection != null ? amount * (1 + SeasonEngine.exposure(p)) : amount;
	}

	/** With a glider in hand a fall becomes a flight. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "tick", at = @At("TAIL"))
	private void stoneAge$glide(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		dev.flintfall.Homeware.glide((Player) (Object) this);
	}
}
