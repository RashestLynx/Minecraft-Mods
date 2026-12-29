package dev.livingseasons.mixin;

import dev.flintfall.Deep;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** What somebody is good at shows in how hard they hit and how long their armor lasts. */
@Mixin(LivingEntity.class)
public class LivingClassMixin {
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float stoneAge$skill(float amount, ServerLevel level, DamageSource source) {
		return Deep.hurt((LivingEntity) (Object) this, source, amount);
	}

	@ModifyVariable(method = "doHurtEquipment", at = @At("HEAD"), argsOnly = true)
	private float stoneAge$care(float amount, DamageSource source, float same, EquipmentSlot... slots) {
		return Deep.wear((LivingEntity) (Object) this, amount);
	}
}
