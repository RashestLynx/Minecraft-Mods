package dev.livingseasons.mixin.client;

import dev.livingseasons.client.Ambience;
import dev.livingseasons.client.Hearths;
import net.minecraft.util.ARGB;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fog in the morning, sandstorms, and blizzards that close in to a grey whiteout. Indoors both begin beyond the walls. */
@Mixin(AtmosphericFogEnvironment.class)
public class AtmosphericFogMixin {
	@Inject(method = "setupFog", at = @At("TAIL"))
	private void livingSeasons$whiteout(FogData fog, Camera camera, ClientLevel level, float distance, DeltaTracker delta, CallbackInfo ci) {
		float f = Ambience.fog, b = Ambience.blizzard;
		if (f > 0) {
			float far = Math.max(72 - 26 * Ambience.water, Ambience.room + 34);
			fog.environmentalStart = Mth.lerp(f, Math.min(fog.environmentalStart, 96), Ambience.room);
			fog.environmentalEnd = Mth.lerp(f, Math.min(fog.environmentalEnd, 320), far);
			fog.skyEnd = Mth.lerp(f, fog.skyEnd, far * 1.5F);
			fog.cloudEnd = Mth.lerp(f, fog.cloudEnd, far * 1.5F);
		}
		smoke(fog);
		float s = Ambience.sand;
		if (s > 0) {
			// With sand in your eyes you hardly see where you step. Behind goggles you see much farther.
			float far = Math.max(14 + 44 * Ambience.goggles, Ambience.room + 20);
			// Half of the sand hides much more than half of the view.
			float now = far * (float) Math.pow(Math.max(1, 256 / far), Math.pow(1 - s, 1.5));
			fog.environmentalStart = Mth.lerp(s, Math.min(fog.environmentalStart, now * 0.3F), 2 * Ambience.goggles + Ambience.room);
			fog.environmentalEnd = Math.min(fog.environmentalEnd, now);
			fog.skyEnd = Math.min(fog.skyEnd, now);
			fog.cloudEnd = Math.min(fog.cloudEnd, now);
		}
		if (dev.flintfall.FlintfallClient.storm()) {
			fog.environmentalStart = Math.min(fog.environmentalStart, 2);
			fog.environmentalEnd = Math.min(fog.environmentalEnd, 38);
			fog.skyEnd = Math.min(fog.skyEnd, 38);
			fog.cloudEnd = Math.min(fog.cloudEnd, 38);
		}
		if (b <= 0) return;
		float end = Math.max(38, Ambience.room + 20);
		fog.environmentalStart = Mth.lerp(b, Math.min(fog.environmentalStart, 64), 2 + Ambience.room);
		fog.environmentalEnd = Mth.lerp(b, Math.min(fog.environmentalEnd, 256), end);
		fog.skyEnd = Mth.lerp(b, fog.skyEnd, end);
		fog.cloudEnd = Mth.lerp(b, fog.cloudEnd, end);
	}

	/** With your head in the smoke of a fire you hardly see across the room. */
	@org.spongepowered.asm.mixin.Unique
	private static void smoke(FogData fog) {
		float s = Hearths.smoke;
		if (s <= 0) return;
		fog.environmentalStart = Mth.lerp(s, Math.min(fog.environmentalStart, 12), 0);
		fog.environmentalEnd = Mth.lerp(s, Math.min(fog.environmentalEnd, 40), 7);
		fog.skyEnd = Mth.lerp(s, fog.skyEnd, 7);
		fog.cloudEnd = Mth.lerp(s, fog.cloudEnd, 7);
	}

	@Inject(method = "getBaseColor", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$grey(ClientLevel level, Camera camera, int renderDistance, float partial, CallbackInfoReturnable<Integer> cir) {
		if (Ambience.veil() > 0) cir.setReturnValue(Ambience.grey(cir.getReturnValue()));
		if (dev.flintfall.FlintfallClient.storm()) {
			float pulse = 0.85F + 0.15F * Mth.sin(System.currentTimeMillis() % 100000 / 700F);
			cir.setReturnValue(ARGB.colorFromFloat(1, 0.42F * pulse, 0.2F * pulse, 0.1F * pulse));
		}
		if (Hearths.smoke > 0) cir.setReturnValue(ARGB.srgbLerp(Math.min(1, Hearths.smoke * 1.6F), cir.getReturnValue(), 0xFF2B2622));
	}
}
