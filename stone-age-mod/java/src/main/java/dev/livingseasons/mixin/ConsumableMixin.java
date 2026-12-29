package dev.livingseasons.mixin;

import dev.livingseasons.item.Heat;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A drink cools you down on a hot day. */
@Mixin(Consumable.class)
public class ConsumableMixin {
	@Inject(method = "onConsume", at = @At("HEAD"))
	private void livingSeasons$drink(Level level, LivingEntity entity, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
		Heat.swallowed(entity, stack);
	}
}
