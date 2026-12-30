package dev.livingseasons.feral;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.beast.Beasts;
import dev.livingseasons.beast.Bola;
import dev.livingseasons.beast.Companion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/** Somebody who lost their mind in the woods. Those of a camp stay near its fire, raiders go for somebody's home until it gets light. */
public class Feral extends Monster implements RangedAttackMob {
	public enum Kind {
		BRAWLER("feral_brawler", 24, 6, 0.31, 1, 6), ARCHER("feral_archer", 18, 3, 0.29, 1, 6), ALPHA("feral_alpha", 80, 7, 0.28, 1.2, 25);

		public final String name;
		final double health, hit, speed, size;
		final int xp;

		Kind(String name, double health, double hit, double speed, double size, int xp) {
			this.name = name;
			this.health = health;
			this.hit = hit;
			this.speed = speed;
			this.size = size;
			this.xp = xp;
		}
	}

	/** How far those of a camp go from its fire. */
	private static final int LEASH = 16;

	public final Kind kind;
	/** The fire of its camp, or the home it goes for. */
	private @Nullable BlockPos camp, raids;

	public Feral(EntityType<? extends Feral> type, Level level, Kind kind) {
		super(type, level);
		this.kind = kind;
		xpReward = kind.xp;
		getNavigation().setCanOpenDoors(true);
		// What it fights with depends on who it is, which is not known yet when the game asks for the goals.
		if (level instanceof ServerLevel) addGoals();
	}

	static AttributeSupplier.Builder attributes(Kind k) {
		return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, k.health).add(Attributes.ATTACK_DAMAGE, k.hit).add(Attributes.MOVEMENT_SPEED, k.speed).add(Attributes.FOLLOW_RANGE, 40)
			.add(Attributes.SCALE, k.size).add(Attributes.KNOCKBACK_RESISTANCE, k == Kind.ALPHA ? 0.5 : 0);
	}

	private void addGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new OpenDoorGoal(this, false));
		if (kind == Kind.ARCHER) goalSelector.addGoal(3, new RangedBowAttackGoal<>(this, 1, 32, 14) {
			@Override
			public boolean canUse() {
				return !hasEffect(Bola.TANGLED) && super.canUse();
			}
		});
		else goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, false));
		goalSelector.addGoal(4, new March());
		goalSelector.addGoal(5, new MoveTowardsRestrictionGoal(this, 0.9));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this, Feral.class).setAlertOthers());
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, (who, l) -> raids != null || distanceToSqr(who) < 20 * 20));
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 20, true, false, (who, l) -> who instanceof Companion c && c.tame() && distanceToSqr(who) < 16 * 16));
	}

	public java.util.Set<net.minecraft.world.entity.ai.goal.WrappedGoal> goals() {
		return goalSelector.getAvailableGoals();
	}

	/** On the way to the home it raids. */
	private class March extends Goal {
		March() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			return raids != null && getTarget() == null && distanceToSqr(Vec3.atCenterOf(raids)) > 36;
		}

		@Override
		public void tick() {
			if (raids != null && getNavigation().isDone()) getNavigation().moveTo(raids.getX() + 0.5, raids.getY(), raids.getZ() + 0.5, 1);
		}
	}

	public void livesAt(BlockPos fire) {
		camp = fire.immutable();
		setPersistenceRequired();
		setHomeTo(camp, LEASH);
	}

	public void raid(BlockPos home) {
		raids = home.immutable();
	}

	public boolean raider() {
		return raids != null;
	}

	/** The home it raids. */
	public @Nullable BlockPos home() {
		return raids;
	}

	public @Nullable BlockPos camp() {
		return camp;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tickCount % 20 != 0 || hasCustomName()) return;
		if ((camp != null || raids != null) && !SeasonConfig.INSTANCE.feralPeople) discard();
		// With the first light those who are left slip away.
		else if (raids != null && level.isBrightOutside() && (getTarget() == null || level.getNearestPlayer(this, 24) == null)) discard();
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (kind == Kind.ALPHA && camp != null && level() instanceof ServerLevel level) Ferals.alphaFell(level, camp);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity who) {
		return !hasEffect(Bola.TANGLED) && super.doHurtTarget(level, who);
	}

	@Override
	public void performRangedAttack(LivingEntity who, float pull) {
		ItemStack bow = getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, Items.BOW)), arrow = getProjectile(bow);
		var shot = ProjectileUtil.getMobArrow(this, arrow, pull, bow);
		double x = who.getX() - getX(), y = who.getY(1.0 / 3) - shot.getY(), z = who.getZ() - getZ(), flat = Math.sqrt(x * x + z * z);
		if (level() instanceof ServerLevel level) Projectile.spawnProjectileUsingShoot(shot, level, arrow, x, y + flat * 0.2, z, 1.6F, 14 - level.getDifficulty().getId() * 3);
		playSound(SoundEvents.ARROW_SHOOT, 1, 1 / (random.nextFloat() * 0.4F + 0.8F));
	}

	@Override
	protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
		setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(switch (kind) {
			case BRAWLER -> Items.BONE;
			case ARCHER -> Items.BOW;
			case ALPHA -> Beasts.TUSK_CLUB;
		}));
		setDropChance(EquipmentSlot.MAINHAND, 0.05F);
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason why, @Nullable SpawnGroupData group) {
		populateDefaultEquipmentSlots(level.getRandom(), difficulty);
		return super.finalizeSpawn(level, difficulty, why, group);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.storeNullable("Camp", BlockPos.CODEC, camp);
		out.storeNullable("Raids", BlockPos.CODEC, raids);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		camp = in.read("Camp", BlockPos.CODEC).orElse(null);
		raids = in.read("Raids", BlockPos.CODEC).orElse(null);
		if (camp != null) setHomeTo(camp, LEASH);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ZOMBIE_VILLAGER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ZOMBIE_VILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ZOMBIE_VILLAGER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 1.15F;
	}
}
