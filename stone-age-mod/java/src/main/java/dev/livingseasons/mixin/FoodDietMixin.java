package dev.livingseasons.mixin;

import dev.flintfall.Deep;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Everything eaten counts towards a good mix of foods. */
@Mixin(FoodProperties.class)
public class FoodDietMixin {
	@Inject(method = "onConsume", at = @At("HEAD"))
	private void stoneAge$ate(Level level, LivingEntity who, ItemStack s, Consumable how, CallbackInfo ci) {
		Deep.ate(who, s, ((FoodProperties) (Object) this).nutrition());
	}
}
