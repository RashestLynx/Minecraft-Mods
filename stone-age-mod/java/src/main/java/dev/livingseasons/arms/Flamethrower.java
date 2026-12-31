package dev.livingseasons.arms;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Sprays fire for as long as it is held on. One blaze powder lasts two seconds. */
public class Flamethrower extends Item implements HeldLevel {
	public static final double REACH = 9;
	private static final int LASTS = 40;

	public Flamethrower(Properties props) {
		super(props);
	}

	private static ItemStack fuel(Player p) {
		for (ItemStack s : p.getInventory()) if (s.is(Items.BLAZE_POWDER)) return s;
		return ItemStack.EMPTY;
	}

	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		if (!p.hasInfiniteMaterials() && fuel(p).isEmpty()) {
			if (!level.isClientSide()) p.displayClientMessage(Component.translatable("living_seasons.needs", Items.BLAZE_POWDER.getName(new ItemStack(Items.BLAZE_POWDER))), true);
			return InteractionResult.FAIL;
		}
		p.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack s, LivingEntity who) {
		return 72000;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack s) {
		return ItemUseAnimation.NONE;
	}

	@Override
	public void onUseTick(Level world, LivingEntity who, ItemStack s, int left) {
		if (!(world instanceof ServerLevel level) || !(who instanceof Player p)) return;
		int t = getUseDuration(s, who) - left;
		if (t % LASTS == 0 && !p.hasInfiniteMaterials()) {
			ItemStack fuel = fuel(p);
			if (fuel.isEmpty()) {
				p.releaseUsingItem();
				return;
			}
			fuel.shrink(1);
		}
		if (t % 20 == 0) s.hurtAndBreak(1, p, p.getUsedItemHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
		spray(level, p, t);
	}

	static void spray(ServerLevel level, Player p, int t) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		BlockHitResult wall = level.clip(new ClipContext(eye, eye.add(look.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
		double far = wall.getType() == HitResult.Type.MISS ? REACH : wall.getLocation().distanceTo(eye);
		Vec3 end = eye.add(look.scale(0.9)).add(look.cross(new Vec3(0, 1, 0)).scale(0.3)).add(0, -0.25, 0);
		for (int i = 0; i < 5; i++) {
			Vec3 v = look.scale(0.45 + level.random.nextDouble() * 0.25).add(level.random.triangle(0, 0.06), level.random.triangle(0, 0.06), level.random.triangle(0, 0.06));
			level.sendParticles(i == 4 ? ParticleTypes.SMOKE : ParticleTypes.FLAME, end.x, end.y, end.z, 0, v.x, v.y, v.z, 1);
		}
		if (t % 4 == 0) level.playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.4F, 0.6F + level.random.nextFloat() * 0.2F);
		if (p.isUnderWater()) return;
		if (t % 5 == 0) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(REACH), e -> e != p && e.isAlive() && !e.isSpectator())) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double d = to.length();
			// Close by it is as wide as the one in front of it.
			if (d > far + 1 || to.normalize().dot(look) < (d < 2.5 ? 0.75 : 0.93) || !p.hasLineOfSight(e) || e instanceof Player other && !p.canHarmPlayer(other)) continue;
			e.igniteForSeconds(6);
			e.hurtServer(level, level.damageSources().source(net.minecraft.world.damagesource.DamageTypes.IN_FIRE, p), 2);
		}
		if (wall.getType() == HitResult.Type.BLOCK && t % 6 == 5 && p.mayBuild()) {
			BlockPos at = wall.getBlockPos().relative(wall.getDirection());
			if (level.getBlockState(at).isAir() && level.mayInteract(p, at) && BaseFireBlock.canBePlacedAt(level, at, wall.getDirection())) level.setBlockAndUpdate(at, BaseFireBlock.getState(level, at));
		}
	}
}
