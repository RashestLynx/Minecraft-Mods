package dev.livingseasons.lab;

import dev.livingseasons.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

/** The useful things that come out of the laboratory. */
public class LabItems {
	/** Bone meal for nine plants at once. */
	public static class Fertilizer extends Item {
		public Fertilizer(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult useOn(UseOnContext c) {
			Level level = c.getLevel();
			BlockPos at = c.getClickedPos();
			if (!spread(level, at) && !spread(level, at.above())) return InteractionResult.PASS;
			c.getItemInHand().shrink(1);
			return InteractionResult.SUCCESS;
		}

		private static boolean spread(Level level, BlockPos at) {
			boolean any = false;
			for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) {
				// A meadow would sprout nine times over. There only the block that was meant grows.
				if (!p.equals(at) && level.getBlockState(p).is(BlockTags.DIRT)) continue;
				if (!BoneMealItem.growCrop(new ItemStack(net.minecraft.world.item.Items.BONE_MEAL), level, p.immutable())) continue;
				any = true;
				if (!level.isClientSide()) level.levelEvent(1505, p.immutable(), 15);
			}
			return any;
		}
	}

	/** Cures poison and food poisoning, and half of the radiation somebody can take. */
	public static class Medicine extends Item {
		public Medicine(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			if (level.isClientSide()) return InteractionResult.SUCCESS;
			for (var bad : java.util.List.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.NAUSEA, MobEffects.HUNGER, MobEffects.WEAKNESS)) p.removeEffect(bad);
			Radiation.heal(p, 50);
			level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.6F, 1.2F);
			p.getItemInHand(hand).consume(1, p);
			return InteractionResult.SUCCESS;
		}
	}

	/** Puts out fires, and freezes water you can walk on for a while. */
	public static class DryIce extends Item {
		private static final int FIRES = 5, WATER = 4;

		public DryIce(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level world, Player p, InteractionHand hand) {
			var hit = getPlayerPOVHitResult(world, p, ClipContext.Fluid.SOURCE_ONLY);
			if (hit.getType() != HitResult.Type.BLOCK) return InteractionResult.PASS;
			if (!(world instanceof ServerLevel level)) return InteractionResult.SUCCESS;
			chill(level, hit.getBlockPos());
			p.getItemInHand(hand).consume(1, p);
			return InteractionResult.SUCCESS;
		}

		public static void chill(ServerLevel level, BlockPos at) {
			for (BlockPos q : BlockPos.betweenClosed(at.offset(-FIRES, -FIRES, -FIRES), at.offset(FIRES, FIRES, FIRES))) {
				double d = q.distSqr(at);
				if (d > FIRES * FIRES) continue;
				BlockState s = level.getBlockState(q);
				if (s.is(BlockTags.FIRE) || s.is(ModBlocks.WILDFIRE)) level.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
				else if (d <= WATER * WATER && s.is(Blocks.WATER) && s.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER) && level.getBlockState(q.above()).isAir()) {
					level.setBlockAndUpdate(q, Blocks.FROSTED_ICE.defaultBlockState());
					level.scheduleTick(q.immutable(), Blocks.FROSTED_ICE, 1200 + level.random.nextInt(400));
				}
			}
			level.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 0.7F);
			level.sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 60, 1.8, 0.3, 1.8, 0.02);
		}
	}
}
