package dev.livingseasons.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.livingseasons.client.GunFire;
import dev.livingseasons.gun.Gun;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A gun jumps back when it fires. */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
	@Inject(method = "renderItem", at = @At("HEAD"))
	private void livingSeasons$kick(LivingEntity who, ItemStack stack, ItemDisplayContext how, PoseStack pose, SubmitNodeCollector out, int light, CallbackInfo ci) {
		if (how.firstPerson() && stack.getItem() instanceof Gun) GunFire.push(pose, who, stack);
	}
}
