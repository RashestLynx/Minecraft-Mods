package dev.livingseasons.beast;

import dev.livingseasons.item.WarmArmor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/** An animal that hunts people. */
public abstract class Beast extends Monster {
	/** How near a campfire or a torch in somebody's hand is too near for those who fear fire. */
	public static final int FIRE = 8;
	/** Ticks for which one that was hurt minds nothing. */
	private static final int FURY = 160;

	private int fury;
	/** Came by itself, not out of an egg. */
	private boolean wild;

	protected Beast(EntityType<? extends Beast> type, Level level, int xp) {
		super(type, level);
		xpReward = xp;
	}

	protected static AttributeSupplier.Builder attributes(double health, double damage, double speed, double sees) {
		return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.ATTACK_DAMAGE, damage).add(Attributes.MOVEMENT_SPEED, speed)
			.add(Attributes.FOLLOW_RANGE, sees).add(Attributes.STEP_HEIGHT, 1);
	}

	/** From how far away it notices people by day. */
	protected abstract double sees();

	/** What keeps it away, if anything does. */
	protected @Nullable Vec3 scare(ServerLevel level) {
		return null;
	}

	/** Whether it goes for this one, as things are. */
	public boolean dares(LivingEntity who, ServerLevel level) {
		return true;
	}

	/** Its settings are on. */
	protected abstract boolean allowed();

	protected Goal attack() {
		return new MeleeAttackGoal(this, 1.3, true);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new Shy());
		goalSelector.addGoal(3, attack());
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		addTargets();
	}

	/** Whom it goes for. */
	protected void addTargets() {
		targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			protected void alertOther(net.minecraft.world.entity.Mob other, LivingEntity who) {
				if (helps(other)) super.alertOther(other, who);
			}
		}.setAlertOthers());
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, this::hunts));
	}

	/** Whether it goes for this one without any reason. */
	protected boolean hunts(LivingEntity who, ServerLevel level) {
		return dares(who, level);
	}

	/** Whether another one of its kind comes to its help. */
	protected boolean helps(net.minecraft.world.entity.Mob other) {
		return true;
	}

	public boolean furious() {
		return fury > 0;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (fury > 0) fury--;
		if (tickCount % 10 != 0) return;
		LivingEntity target = getTarget();
		if (target != null && !furious() && !dares(target, level)) setTarget(null);
		if (tickCount % 20 != 0) return;
		var range = getAttribute(Attributes.FOLLOW_RANGE);
		if (range != null) range.setBaseValue(sees() * (Beasts.night(level) ? 1.6 : 1));
		if (wild && !isPersistenceRequired() && !hasCustomName() && !allowed()) discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean hurt = super.hurtServer(level, source, amount);
		if (hurt && source.getEntity() instanceof LivingEntity) fury = FURY;
		return hurt;
	}

	/** It cannot bite with its legs tangled. */
	@Override
	public boolean doHurtTarget(ServerLevel level, net.minecraft.world.entity.Entity who) {
		return !hasEffect(Bola.TANGLED) && super.doHurtTarget(level, who);
	}

	public boolean wild() {
		return wild;
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason why, @Nullable SpawnGroupData group) {
		wild = why == EntitySpawnReason.NATURAL;
		return super.finalizeSpawn(level, difficulty, why, group);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putBoolean("Wild", wild);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		wild = in.getBooleanOr("Wild", false);
	}

	/** The nearest campfire that burns, this many blocks around. */
	public static @Nullable BlockPos campfire(Level level, BlockPos at, int far) {
		BlockPos best = null;
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-far, -3, -far), at.offset(far, 3, far))) {
			if (!level.hasChunkAt(p)) continue;
			BlockState s = level.getBlockState(p);
			if ((CampfireBlock.isLitCampfire(s) || dev.livingseasons.feral.BonfireBlock.burns(s)) && (best == null || p.distSqr(at) < best.distSqr(at))) best = p.immutable();
		}
		return best;
	}

	/** Somebody with a torch, or a campfire, whichever is close. */
	protected @Nullable Vec3 fire(ServerLevel level) {
		for (Player p : level.players()) if (!p.isSpectator() && p.distanceToSqr(this) < FIRE * FIRE && WarmArmor.holdsTorch(p)) return p.position();
		BlockPos at = campfire(level, blockPosition(), FIRE);
		return at == null ? null : Vec3.atCenterOf(at);
	}

	/** Runs from what scares it. */
	private class Shy extends Goal {
		private Vec3 to;

		Shy() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (furious() || (tickCount + getId()) % 10 != 0 || !(level() instanceof ServerLevel level)) return false;
			Vec3 from = scare(level);
			if (from == null) return false;
			to = DefaultRandomPos.getPosAway(Beast.this, 16, 7, from);
			return to != null;
		}

		@Override
		public boolean canContinueToUse() {
			return !furious() && !getNavigation().isDone();
		}

		@Override
		public void start() {
			setTarget(null);
			getNavigation().moveTo(to.x, to.y, to.z, 1.4);
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}
	}
}
