package dev.livingseasons.mixin.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.space.Moon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.model.AtlasManager;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Seen from the moon, the Earth hangs where the moon would be. */
@Mixin(SkyRenderer.class)
public class EarthInSkyMixin {
	@Shadow
	@Final
	@Mutable
	private GpuBuffer moonBuffer;
	@Shadow
	@Final
	private TextureAtlas celestialsAtlas;
	@Unique
	private GpuBuffer livingSeasons$earth, livingSeasons$moon;
	@Unique
	private static boolean livingSeasons$asEarth;

	@Shadow
	private static GpuBuffer buildMoonPhases(TextureAtlas atlas) {
		throw new AssertionError();
	}

	@Inject(method = "<init>", at = @At("TAIL"))
	private void livingSeasons$build(TextureManager textures, AtlasManager atlases, CallbackInfo ci) {
		livingSeasons$asEarth = true;
		livingSeasons$earth = buildMoonPhases(celestialsAtlas);
		livingSeasons$asEarth = false;
	}

	@ModifyArg(method = "buildMoonPhases", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlas;getSprite(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"))
	private static Identifier livingSeasons$picture(Identifier moon) {
		return livingSeasons$asEarth ? LivingSeasons.id(moon.getPath().replace("moon/", "earth/")) : moon;
	}

	@Inject(method = "renderMoon", at = @At("HEAD"))
	private void livingSeasons$rise(MoonPhase phase, float alpha, PoseStack pose, CallbackInfo ci) {
		livingSeasons$moon = moonBuffer;
		if (Moon.on(Minecraft.getInstance().level)) moonBuffer = livingSeasons$earth;
	}

	@Inject(method = "renderMoon", at = @At("RETURN"))
	private void livingSeasons$set(MoonPhase phase, float alpha, PoseStack pose, CallbackInfo ci) {
		moonBuffer = livingSeasons$moon;
	}

	@Inject(method = "close", at = @At("TAIL"))
	private void livingSeasons$close(CallbackInfo ci) {
		livingSeasons$earth.close();
	}
}
