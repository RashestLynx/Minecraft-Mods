package dev.livingseasons.arms;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A claw on a rope. Where it bites it pulls its owner to. */
public class Grapple extends ThrowableItemProjectile {
	public static final double ROPE = 40, SPEED = 1.05, THERE = 1.5;
	/** Where somebody is being pulled to. Only their own computer has to know: it moves them. */
	public static final AttachmentType<Vec3> PULL = AttachmentRegistry.create(LivingSeasons.id("pull"), b -> b.syncWith(Vec3.STREAM_CODEC.cast(), AttachmentSyncPredicate.targetOnly()));
	private int pulled;

	public Grapple(EntityType<? extends Grapple> type, Level level) {
		super(type, level);
	}

	public Grapple(ServerLevel level, LivingEntity who, ItemStack s) {
		super(Arms.THROWN_HOOK, who, level, claw());
	}

	private static ItemStack claw() {
		ItemStack s = new ItemStack(Arms.GRAPPLING_HOOK);
		s.set(DataComponents.ITEM_MODEL, LivingSeasons.id("grapple_claw"));
		return s;
	}

	@Override
	protected Item getDefaultItem() {
		return Arms.GRAPPLING_HOOK;
	}

	@Override
	protected double getDefaultGravity() {
		return isNoGravity() ? 0 : 0.03;
	}

	@Override
	protected boolean canHitEntity(Entity e) {
		return false;
	}

	/** The middle of somebody hangs on the rope. */
	private static Vec3 way(Player p, Vec3 to) {
		return to.subtract(p.position().add(0, p.getBbHeight() * 0.5, 0));
	}

	/** How somebody on the rope moves. */
	public static Vec3 pull(Player p, Vec3 to) {
		Vec3 d = way(p, to), v = p.getDeltaMovement();
		return v.add(d.normalize().scale(SPEED).subtract(v).scale(0.35)).add(0, 0.05, 0);
	}

	/** Over the edge, when the rope is all in. */
	public static Vec3 hop(Player p) {
		Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
		return new Vec3(look.x * 0.28, 0.55, look.z * 0.28);
	}

	public static boolean there(Player p, Vec3 to) {
		return way(p, to).length() < THERE;
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide() || isRemoved()) return;
		Entity by = getOwner();
		if (!(by instanceof Player p) || !p.isAlive() || p.level() != level() || !p.getMainHandItem().is(Arms.GRAPPLING_HOOK) && !p.getOffhandItem().is(Arms.GRAPPLING_HOOK) || distanceTo(p) > ROPE + 4 || !isNoGravity() && tickCount > 60) {
			release();
			return;
		}
		if (!isNoGravity()) return;
		p.resetFallDistance();
		boolean gone = level().getBlockState(net.minecraft.core.BlockPos.containing(p.getAttachedOrElse(PULL, position()))).isAir() && level().noCollision(getBoundingBox().inflate(0.3));
		if (gone || there(p, position()) || p.isShiftKeyDown() || ++pulled > 100) release();
	}

	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		if (isNoGravity()) return;
		setNoGravity(true);
		setPos(hit.getLocation().add(hit.getDirection().getUnitVec3().scale(0.05)));
		setDeltaMovement(Vec3.ZERO);
		if (level().isClientSide()) return;
		playSound(SoundEvents.CHAIN_PLACE, 1.5F, 0.9F);
		if (getOwner() instanceof Player p) {
			p.setAttached(PULL, position());
			for (InteractionHand h : InteractionHand.values()) if (p.getItemInHand(h).is(Arms.GRAPPLING_HOOK)) {
				p.getItemInHand(h).hurtAndBreak(1, p, h == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
				break;
			}
		}
	}

	private void release() {
		if (getOwner() instanceof Player p) {
			p.removeAttached(PULL);
			if (p instanceof ServerPlayer) p.resetFallDistance();
		}
		discard();
	}

	/** The rope of somebody who leaves goes with them. */
	private static Grapple of(Player p) {
		return p.level().getEntitiesOfClass(Grapple.class, p.getBoundingBox().inflate(ROPE + 5), g -> g.getOwner() == p).stream().findFirst().orElse(null);
	}

	public static class Hook extends Item {
		public Hook(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			ItemStack s = p.getItemInHand(hand);
			if (level instanceof ServerLevel server) {
				Grapple out = of(p);
				if (out != null) out.release();
				else {
					Projectile.spawnProjectileFromRotation(Grapple::new, server, s, p, 0, 2.4F, 0);
					server.playSound(null, p.blockPosition(), SoundEvents.FISHING_BOBBER_THROW, SoundSource.PLAYERS, 1, 0.5F);
				}
			}
			p.getCooldowns().addCooldown(s, 8);
			return InteractionResult.SUCCESS;
		}
	}
}
