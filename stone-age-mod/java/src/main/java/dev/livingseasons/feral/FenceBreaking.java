package dev.livingseasons.feral;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.block.ChainLinkFence;
import dev.livingseasons.mixin.MobGoals;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Enemies that are after somebody break the fence in their way, if there is no way around it. Several of them are faster,
 * for every one adds to the same cracks. What they break drops, and with mobGriefing off they leave fences alone.
 */
public final class FenceBreaking {
	public static final TagKey<EntityType<?>> BREAKERS = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("breaks_fences"));
	/** Ticks one of them needs for wood, for metal and stone, and for a palisade. */
	public static final int WOOD = 100, METAL = 200, PALISADE = 300;
	/** After so many ticks without a blow the cracks are gone. */
	private static final int HEALS = 100;

	private record Spot(ResourceKey<Level> world, BlockPos at) {
		/** Cracks belong to an entity, and no entity has a number like this. */
		int id() {
			return -1000 - (hashCode() & 0xFFFFFFF);
		}
	}

	private static final class Cracks {
		int done, shown = -1;
		long last;
	}

	private static final Map<Spot, Cracks> CRACKS = new HashMap<>();

	private FenceBreaking() {
	}

	public static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
			if (e instanceof Mob m && e.getType().is(BREAKERS)) ((MobGoals) m).livingSeasons$goals().addGoal(1, new Break(m));
		});
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			if (CRACKS.isEmpty() || level.getGameTime() % 20 != 0) return;
			CRACKS.entrySet().removeIf(c -> {
				if (c.getKey().world != level.dimension() || level.getGameTime() - c.getValue().last < HEALS) return false;
				level.destroyBlockProgress(c.getKey().id(), c.getKey().at, -1);
				return true;
			});
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s -> CRACKS.clear());
	}

	/** How long this keeps one of them busy. 0: it is no fence, or an open gate. */
	public static int holds(BlockState s) {
		if (s.is(Ferals.PALISADE)) return PALISADE;
		if (s.is(BlockTags.FENCE_GATES)) return s.getValue(FenceGateBlock.OPEN) ? 0 : s.is(ChainLinkFence.GATE) ? METAL : WOOD;
		if (!s.is(BlockTags.FENCES)) return 0;
		return s.is(ChainLinkFence.BLOCK) || s.is(Blocks.NETHER_BRICK_FENCE) || !s.is(BlockTags.WOODEN_FENCES) ? METAL : WOOD;
	}

	/** Where it wants to be. */
	private static @Nullable Vec3 aim(Mob m) {
		LivingEntity who = m.getTarget();
		if (who != null) return who.isAlive() ? who.position() : null;
		return m instanceof Feral f && f.home() != null ? Vec3.atBottomCenterOf(f.home()) : null;
	}

	/** The fence right in front of it, on the straight way there. */
	private static @Nullable BlockPos inTheWay(Mob m, Vec3 to) {
		double dx = to.x - m.getX(), dz = to.z - m.getZ(), far = Math.sqrt(dx * dx + dz * dz), reach = Math.min(far, 1.6 + m.getBbWidth() / 2);
		if (far < 0.1) return null;
		for (double d = 0.2; d <= reach; d += 0.2) for (int y = 0; y < Math.max(2, Math.ceil(m.getBbHeight())); y++) {
			BlockPos p = BlockPos.containing(m.getX() + dx / far * d, m.getY() + 0.2 + y, m.getZ() + dz / far * d);
			if (holds(m.level().getBlockState(p)) > 0) return p;
		}
		return null;
	}

	private static final class Break extends Goal {
		private final Mob mob;
		private @Nullable BlockPos at;
		private int next;

		Break(Mob mob) {
			this.mob = mob;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public boolean canUse() {
			if (--next > 0 || mob.isPassenger() || mob.isNoAi()) return false;
			next = 10;
			Vec3 to = aim(mob);
			if (to == null || !((ServerLevel) mob.level()).getGameRules().get(GameRules.MOB_GRIEFING)) return false;
			// Whoever can walk there does that.
			Path way = mob.getNavigation().getPath();
			if (way != null && way.canReach() && !way.isDone()) return false;
			at = inTheWay(mob, to);
			return at != null;
		}

		@Override
		public boolean canContinueToUse() {
			Vec3 to = aim(mob);
			return at != null && to != null && holds(mob.level().getBlockState(at)) > 0 && at.distToCenterSqr(mob.getX(), mob.getY() + 0.5, mob.getZ()) < 7;
		}

		@Override
		public void stop() {
			at = null;
			next = 10;
		}

		@Override
		public void tick() {
			ServerLevel level = (ServerLevel) mob.level();
			if (at == null) return;
			BlockState s = level.getBlockState(at);
			int holds = holds(s);
			if (holds == 0) return;
			mob.getLookControl().setLookAt(at.getX() + 0.5, at.getY() + 0.7, at.getZ() + 0.5);
			Spot spot = new Spot(level.dimension(), at.immutable());
			Cracks c = CRACKS.computeIfAbsent(spot, k -> new Cracks());
			c.done++;
			c.last = level.getGameTime();
			if ((mob.tickCount + mob.getId()) % 20 == 0) {
				mob.swing(InteractionHand.MAIN_HAND);
				level.levelEvent(holds == METAL ? LevelEvent.SOUND_ZOMBIE_IRON_DOOR : LevelEvent.SOUND_ZOMBIE_WOODEN_DOOR, at, 0);
			}
			int stage = Math.min(9, c.done * 10 / holds);
			if (stage != c.shown) level.destroyBlockProgress(spot.id(), at, c.shown = stage);
			if (c.done < holds) return;
			CRACKS.remove(spot);
			level.destroyBlockProgress(spot.id(), at, -1);
			level.destroyBlock(at, true, mob);
			level.levelEvent(LevelEvent.SOUND_ZOMBIE_DOOR_CRASH, at, 0);
			// Look for the way through at once.
			mob.getNavigation().stop();
		}
	}
}
