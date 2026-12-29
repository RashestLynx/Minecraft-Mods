package dev.livingseasons.care;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

import java.util.Set;

/** Something that heals a wound: on yourself it takes a moment, on somebody else it is done at once. */
public class Care extends Item {
	private final float heals;
	private final Set<Holder<MobEffect>> against;

	Care(Properties props, float heals, Set<Holder<MobEffect>> against) {
		super(props);
		this.heals = heals;
		this.against = against;
	}

	private boolean helps(LivingEntity who) {
		return heals > 0 && who.getHealth() < who.getMaxHealth() || against.stream().anyMatch(who::hasEffect);
	}

	private void treat(LivingEntity who) {
		against.forEach(who::removeEffect);
		if (heals > 0) who.heal(heals);
	}

	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		if (helps(p)) {
			p.startUsingItem(hand);
			return InteractionResult.CONSUME;
		}
		if (!level.isClientSide()) p.displayClientMessage(Component.translatable("living_seasons.wound.nothing"), true);
		return InteractionResult.PASS;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack s) {
		return this == Wounds.HERB_MEDICINE ? ItemUseAnimation.DRINK : ItemUseAnimation.BRUSH;
	}

	@Override
	public int getUseDuration(ItemStack s, LivingEntity who) {
		return 32;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity who) {
		if (!level.isClientSide()) treat(who);
		who.playSound(SoundEvents.WOOL_PLACE, 1, 1.2F);
		s.consume(1, who);
		return s;
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack s, Player p, LivingEntity who, InteractionHand hand) {
		if (who instanceof net.minecraft.world.entity.monster.Enemy && !(who instanceof dev.livingseasons.beast.Companion c && c.tame()) || !helps(who)) return InteractionResult.PASS;
		if (p.level() instanceof ServerLevel level) {
			treat(who);
			level.sendParticles(ParticleTypes.HEART, who.getX(), who.getY() + who.getBbHeight(), who.getZ(), 3, 0.3, 0.2, 0.3, 0);
			level.playSound(null, who.blockPosition(), SoundEvents.WOOL_PLACE, p.getSoundSource(), 1, 1.2F);
			s.consume(1, p);
		}
		return InteractionResult.SUCCESS;
	}
}
