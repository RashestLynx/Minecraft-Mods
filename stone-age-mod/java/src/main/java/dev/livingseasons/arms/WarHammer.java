package dev.livingseasons.arms;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A hit throws back everything around the one that was hit. */
public class WarHammer extends Item {
	public static final double AROUND = 3;

	public WarHammer(Properties props) {
		super(props);
	}

	@Override
	public void hurtEnemy(ItemStack s, LivingEntity target, LivingEntity who) {
		super.hurtEnemy(s, target, who);
		if (!(target.level() instanceof ServerLevel level) || who instanceof Player p && p.getCooldowns().isOnCooldown(s)) return;
		// Waving it about wildly does not do it.
		if (who instanceof Player p) p.getCooldowns().addCooldown(s, 20);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(AROUND), e -> e != who && e.isAlive() && !e.isSpectator() && !e.isAlliedTo(who))) {
			e.knockback(e == target ? 1.4 : 1, who.getX() - e.getX(), who.getZ() - e.getZ());
			e.hurtMarked = true;
		}
		level.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND, who.getSoundSource(), 0.8F, 1.1F);
		level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + 0.2, target.getZ(), 14, 1.2, 0.1, 1.2, 0.05);
	}
}
