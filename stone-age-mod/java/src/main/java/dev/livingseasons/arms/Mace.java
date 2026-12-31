package dev.livingseasons.arms;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Whoever gets hit is dazed: slow and weak for a moment. */
public class Mace extends Item {
	public static final int DAZED = 50;

	public Mace(Properties props) {
		super(props);
	}

	@Override
	public void hurtEnemy(ItemStack s, LivingEntity target, LivingEntity who) {
		super.hurtEnemy(s, target, who);
		target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, DAZED, 1), who);
		target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, DAZED, 0), who);
	}
}
