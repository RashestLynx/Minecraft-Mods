package dev.livingseasons.feral;

import net.minecraft.world.entity.Mob;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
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

/** Somebody who lost their mind in the woods, or who takes their place in a later age, cleverer every time. Those of a camp stay near its fire, raiders go for somebody's home until it gets light. */
public class Feral extends Monster implements RangedAttackMob {
	/** What somebody does in their band. */
	public enum Role {
		FIGHTER, SHOOTER, LEADER
	}

	/** Every age has its own band: who fights up close, who shoots, and who leads them. */
	public enum Kind {
		BRAWLER("feral_brawler", 0, Role.FIGHTER, 24, 6, 0.31, 1, 6, 0, "minecraft:bone", 0),
		ARCHER("feral_archer", 0, Role.SHOOTER, 18, 3, 0.29, 1, 6, 0, "minecraft:bow", 0),
		ALPHA("feral_alpha", 0, Role.LEADER, 80, 7, 0.28, 1.2, 25, 0, "living_seasons:tusk_club", 0),
		BRONZE_RAIDER("bronze_raider", 1, Role.FIGHTER, 26, 6, 0.3, 1, 8, 4, "living_seasons:bronze_sword", 0),
		BRONZE_BOWMAN("bronze_bowman", 1, Role.SHOOTER, 20, 3, 0.29, 1, 8, 2, "minecraft:bow", 0),
		BRONZE_WARLORD("bronze_warlord", 1, Role.LEADER, 90, 8, 0.28, 1.15, 30, 8, "living_seasons:bronze_axe", 0),
		MAN_AT_ARMS("man_at_arms", 2, Role.FIGHTER, 28, 7, 0.29, 1, 10, 8, "minecraft:iron_sword", 0),
		HORSE_ARCHER("horse_archer", 2, Role.SHOOTER, 24, 3, 0.29, 1, 10, 4, "minecraft:bow", 0),
		BLACK_KNIGHT("black_knight", 2, Role.LEADER, 100, 9, 0.27, 1.1, 35, 14, "living_seasons:battle_axe", 0),
		OUTLAW("outlaw", 3, Role.FIGHTER, 26, 3, 0.31, 1, 12, 2, "living_seasons:colt_single_action_army", 1),
		OUTLAW_RIFLEMAN("outlaw_rifleman", 3, Role.SHOOTER, 24, 4, 0.3, 1, 12, 2, "living_seasons:winchester_1873", 1),
		OUTLAW_BOSS("outlaw_boss", 3, Role.LEADER, 90, 7, 0.3, 1.1, 40, 6, "living_seasons:double_barrel", 1),
		GANGSTER("gangster", 4, Role.FIGHTER, 28, 3, 0.31, 1, 14, 4, "living_seasons:thompson", 4),
		TRENCH_SOLDIER("trench_soldier", 4, Role.SHOOTER, 28, 5, 0.3, 1, 14, 6, "living_seasons:lee_enfield", 1),
		CRIME_BOSS("crime_boss", 4, Role.LEADER, 100, 4, 0.3, 1.1, 45, 8, "living_seasons:thompson", 6),
		MERCENARY("mercenary", 5, Role.FIGHTER, 32, 4, 0.32, 1, 16, 10, "living_seasons:m16", 3),
		MERCENARY_SNIPER("mercenary_sniper", 5, Role.SHOOTER, 28, 7, 0.32, 1, 16, 8, "living_seasons:dragunov_svd", 1),
		MERCENARY_COMMANDER("mercenary_commander", 5, Role.LEADER, 110, 5, 0.31, 1.1, 50, 12, "living_seasons:scar_l", 4),
		COMBAT_ROBOT("combat_robot", 6, Role.FIGHTER, 40, 4, 0.31, 1, 20, 14, "living_seasons:p90", 5),
		HUNTER_ROBOT("hunter_robot", 6, Role.SHOOTER, 36, 8, 0.33, 1, 20, 12, "living_seasons:dragunov_svd", 1),
		WAR_ROBOT("war_robot", 6, Role.LEADER, 140, 5, 0.27, 1.3, 60, 18, "living_seasons:minigun", 10);

		public final String name;
		/** Counted like the ages of the players. */
		public final int age;
		public final Role role;
		final double health, hit, speed, size, armor;
		final int xp;
		private final String weapon;
		/** Shots one after the other, 0 for those without a gun. */
		public final int burst;

		Kind(String name, int age, Role role, double health, double hit, double speed, double size, int xp, double armor, String weapon, int burst) {
			this.name = name;
			this.age = age;
			this.role = role;
			this.health = health;
			this.hit = hit;
			this.speed = speed;
			this.size = size;
			this.xp = xp;
			this.armor = armor;
			this.weapon = weapon;
			this.burst = burst;
		}

		public Item weapon() {
			return BuiltInRegistries.ITEM.getValue(Identifier.parse(weapon));
		}

		public boolean gun() {
			return burst > 0;
		}

		public boolean bow() {
			return weapon.equals("minecraft:bow");
		}

		/** From the Bronze Age on they carry one, until there are guns. */
		public boolean shield() {
			return !gun() && !bow() && age > 0;
		}

		public boolean robot() {
			return age == 6;
		}

		public boolean grenades() {
			return this == TRENCH_SOLDIER || this == CRIME_BOSS || age == 5 && role != Role.SHOOTER || this == WAR_ROBOT;
		}

		public static Kind of(int age, Role role) {
			for (Kind k : values()) if (k.age == age && k.role == role) return k;
			throw new IllegalArgumentException("nobody of the age " + age);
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
			.add(Attributes.SCALE, k.size).add(Attributes.KNOCKBACK_RESISTANCE, k.role == Role.LEADER ? 0.5 : 0).add(Attributes.ARMOR, k.armor);
	}

	private void addGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new OpenDoorGoal(this, false));
		if (kind.gun()) goalSelector.addGoal(3, new Tactics.Gunfight(this));
		else if (kind.bow()) {
			if (kind.age >= 2) goalSelector.addGoal(2, new Tactics.Circle(this));
			goalSelector.addGoal(3, new RangedBowAttackGoal<>(this, 1, 32, 14) {
				@Override
				public boolean canUse() {
					return !hasEffect(Bola.TANGLED) && super.canUse();
				}
			});
		} else {
			if (kind.shield()) goalSelector.addGoal(1, new Tactics.Guard(this));
			if (kind.age >= 2) goalSelector.addGoal(2, new Tactics.Surround(this));
			goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, false));
		}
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
		if (camp != null && Ferals.replaced(level, this)) return;
		if ((camp != null || raids != null) && !SeasonConfig.INSTANCE.feralPeople) discard();
		// With the first light those who are left slip away.
		else if (raids != null && level.isBrightOutside() && (getTarget() == null || level.getNearestPlayer(this, 24) == null)) leave();
	}

	/** Away, and the horse with it. */
	void leave() {
		if (getVehicle() instanceof Mob horse) horse.discard();
		discard();
	}

	/** Those who hold their shield up do not strike. */
	@Override
	public boolean isWithinMeleeAttackRange(LivingEntity who) {
		return !isBlocking() && super.isWithinMeleeAttackRange(who);
	}

	/** Their friends nearby who are after the same one, this one included, always in the same order. */
	java.util.List<Feral> band() {
		return level().getEntitiesOfClass(Feral.class, getBoundingBox().inflate(24), f -> f.isAlive() && f.getTarget() == getTarget()).stream().sorted(java.util.Comparator.comparingInt(Entity::getId)).toList();
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (kind.role == Role.LEADER && camp != null && level() instanceof ServerLevel level) Ferals.alphaFell(level, camp);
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
		setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(kind.weapon()));
		if (kind.shield()) {
			setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
			setDropChance(EquipmentSlot.OFFHAND, 0.05F);
		}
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
		return kind.robot() ? SoundEvents.IRON_GOLEM_STEP : kind.age > 0 ? SoundEvents.PILLAGER_AMBIENT : SoundEvents.ZOMBIE_VILLAGER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return kind.robot() ? SoundEvents.IRON_GOLEM_HURT : kind.age > 0 ? SoundEvents.PILLAGER_HURT : SoundEvents.ZOMBIE_VILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return kind.robot() ? SoundEvents.IRON_GOLEM_DEATH : kind.age > 0 ? SoundEvents.PILLAGER_DEATH : SoundEvents.ZOMBIE_VILLAGER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * (kind.age > 0 ? 0.9F : 1.15F);
	}
}
