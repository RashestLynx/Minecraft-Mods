package dev.livingseasons.arms;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Sticks where it lands, like an arrow. One that hit somebody falls down beside them. */
public class ThrownKnife extends AbstractArrow implements ItemSupplier {
	public static final float DAMAGE = 5;
	private boolean spent;

	public ThrownKnife(EntityType<? extends ThrownKnife> type, Level level) {
		super(type, level);
	}

	public ThrownKnife(Level level, LivingEntity who, ItemStack s) {
		super(Arms.THROWN_KNIFE, who, level, s.copyWithCount(1), null);
	}

	@Override
	protected ItemStack getDefaultPickupItem() {
		return new ItemStack(Arms.THROWING_KNIFE);
	}

	@Override
	public ItemStack getItem() {
		return new ItemStack(Arms.THROWING_KNIFE);
	}

	public boolean stuck() {
		return isInGround();
	}

	@Override
	protected EntityHitResult findHitEntity(Vec3 from, Vec3 to) {
		return spent ? null : super.findHitEntity(from, to);
	}

	@Override
	protected java.util.Collection<EntityHitResult> findHitEntities(Vec3 from, Vec3 to) {
		return spent ? java.util.List.of() : super.findHitEntities(from, to);
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		if (!(level() instanceof ServerLevel level)) return;
		spent = true;
		Entity by = getOwner();
		hit.getEntity().hurtServer(level, damageSources().thrown(this, by == null ? this : by), DAMAGE);
		setDeltaMovement(getDeltaMovement().multiply(-0.05, -0.1, -0.05));
		playSound(SoundEvents.TRIDENT_HIT, 0.7F, 1.6F);
	}

	@Override
	protected SoundEvent getDefaultHitGroundSoundEvent() {
		return SoundEvents.TRIDENT_HIT_GROUND;
	}

	public static class Knife extends Item {
		public Knife(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			ItemStack s = p.getItemInHand(hand);
			if (level instanceof ServerLevel server) {
				ThrownKnife k = Projectile.spawnProjectileFromRotation(ThrownKnife::new, server, s, p, 0, 2, 0.6F);
				if (p.hasInfiniteMaterials()) k.pickup = Pickup.CREATIVE_ONLY;
				server.playSound(null, p.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.6F, 1.7F);
			}
			p.getCooldowns().addCooldown(s, 8);
			s.consume(1, p);
			return InteractionResult.SUCCESS;
		}
	}
}
