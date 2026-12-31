package dev.livingseasons.arms;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Puts an animal or a monster to sleep and does not hurt it. A player only gets dizzy. */
public class Dart extends ThrowableItemProjectile {
	public static final int DIZZY = 160;

	public Dart(EntityType<? extends Dart> type, Level level) {
		super(type, level);
	}

	public Dart(ServerLevel level, LivingEntity who, ItemStack s) {
		super(Arms.THROWN_DART, who, level, s);
	}

	@Override
	protected Item getDefaultItem() {
		return Arms.TRANQUILIZER_DART;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.015;
	}

	static boolean mayHarm(net.minecraft.world.entity.Entity by, LivingEntity who) {
		return !(by instanceof net.minecraft.world.entity.player.Player a && who instanceof net.minecraft.world.entity.player.Player b) || a == b || a.canHarmPlayer(b);
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (!(level() instanceof ServerLevel level) || !(hit.getEntity() instanceof LivingEntity e) || !mayHarm(getOwner(), e)) return;
		if (e instanceof Player p) {
			if (p.isCreative() || p.isSpectator()) return;
			p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, DIZZY));
			p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, DIZZY, 2));
			p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, DIZZY));
		} else if (Down.drop(e, true)) level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ(), 6, 0.2, 0.2, 0.2, 0.01);
		else if (Down.big(e) && getOwner() instanceof Player p) p.displayClientMessage(Component.translatable("living_seasons.down.big"), true);
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (level().isClientSide()) return;
		playSound(SoundEvents.ARROW_HIT, 0.6F, 1.8F);
		discard();
	}

	public static class Gun extends Item implements HeldLevel {
		public Gun(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			ItemStack gun = p.getItemInHand(hand);
			if (!AmmoBox.has(p, Arms.TRANQUILIZER_DART)) {
				if (!level.isClientSide()) {
					p.displayClientMessage(Component.translatable("living_seasons.needs", Arms.TRANQUILIZER_DART.getName(new ItemStack(Arms.TRANQUILIZER_DART))), true);
					level.playSound(null, p.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.7F, 1.4F);
				}
				return InteractionResult.FAIL;
			}
			if (level instanceof ServerLevel server) {
				AmmoBox.take(p, Arms.TRANQUILIZER_DART, 1);
				Projectile.spawnProjectileFromRotation(Dart::new, server, new ItemStack(Arms.TRANQUILIZER_DART), p, 0, 3, 0.3F);
				gun.hurtAndBreak(1, p, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
				// Compressed air: hardly a sound, and no monster comes to look.
				server.playSound(null, p.blockPosition(), SoundEvents.WIND_CHARGE_THROW, SoundSource.PLAYERS, 0.7F, 1.7F);
			}
			p.getCooldowns().addCooldown(gun, 40);
			return InteractionResult.CONSUME;
		}
	}
}
