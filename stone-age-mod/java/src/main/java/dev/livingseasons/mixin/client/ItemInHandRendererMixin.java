package dev.livingseasons.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.livingseasons.arms.TacticalCrossbow;
import dev.livingseasons.client.GunFire;
import dev.livingseasons.gun.Gun;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

	/** The tactical crossbow is held and loaded like the game's own. */
	@WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
	private boolean livingWeapons$crossbow(ItemStack s, Item what, Operation<Boolean> asks) {
		return asks.call(s, what) || what == Items.CROSSBOW && s.getItem() instanceof TacticalCrossbow;
	}
}
