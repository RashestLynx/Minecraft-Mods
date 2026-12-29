package dev.livingseasons.beast;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.Objects;

/**
 * One that can be won over, slowly: it has to eat out of the same hand several times, gets hungry only now and then, and
 * forgets all of it when it is hurt or left alone. Afterwards it follows its owner, or guards the place it is told to.
 */
public abstract class Companion extends Beast implements OwnableEntity {
	/** Ticks without a meal after which it trusts nobody any more. */
	public static final int FORGETS = 6000;
	/** What one meal takes off the time a young one needs to grow. */
	private static final int MEAL = 1200;
	/** How far from its place it goes for those who come near. */
	private static final int POST = 14;

	private static final int TAME = 1, RESTS = 2, PACKED = 4, BROKEN = 8;
	private static final EntityDataAccessor<Byte> FLAGS = SynchedEntityData.defineId(Companion.class, EntityDataSerializers.BYTE);

	private @Nullable EntityReference<LivingEntity> owner;
	private int trust;
	private long ate;
	private boolean young, stays;
	/** Ticks until it is grown. Only tame ones grow. */
	private int grows;

	protected Companion(EntityType<? extends Companion> type, Level level, int xp) {
		super(type, level, xp);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder b) {
		super.defineSynchedData(b);
		b.define(FLAGS, (byte) 0);
	}

	private boolean flag(int f) {
		return (entityData.get(FLAGS) & f) != 0;
	}

	private void flag(int f, boolean on) {
		int now = entityData.get(FLAGS);
		entityData.set(FLAGS, (byte) (on ? now | f : now & ~f));
	}

	public boolean tame() {
		return flag(TAME);
	}

	/** Lies at its post. */
	public boolean rests() {
		return flag(RESTS);
	}

	/** Carries a chest. */
	public boolean packed() {
		return flag(PACKED);
	}

	protected void pack(boolean on) {
		flag(PACKED, on);
	}

	/** Lets itself be ridden. */
	public boolean broken() {
		return flag(BROKEN);
	}

	protected void broken(boolean on) {
		flag(BROKEN, on);
	}

	public boolean isYoung() {
		return young;
	}

	public boolean stays() {
		return stays;
	}

	public int trust() {
		return trust;
	}

	@Override
	public @Nullable EntityReference<LivingEntity> getOwnerReference() {
		return owner;
	}

	/** Both belong to the same person, or both to nobody. */
	public boolean sameSide(Companion other) {
		return tame() == other.tame() && Objects.equals(owner, other.owner);
	}

	// ---------------------------------------------------------------- what the kinds differ in

	public abstract boolean eats(ItemStack food);

	/** Meals until it is tame, and ticks between two of them. */
	protected abstract int meals();

	protected abstract int hungryAfter();

	protected abstract int growsIn();

	/** Sets how big and strong it is, for its age and whether it is tame. */
	protected abstract void measure();

	/** Why it takes nothing from this person as things are, or null if it does. */
	protected abstract @Nullable String refuses(Player who, ServerLevel level);

	/** Lies down at its post instead of standing there. */
	protected boolean liesDown() {
		return false;
	}

	// ---------------------------------------------------------------- winning it over

	/** Makes it a young one. */
	public void young() {
		young = true;
		measure();
		setHealth(getMaxHealth());
	}

	public void growUp() {
		young = false;
		grows = 0;
		measure();
		setHealth(getMaxHealth());
	}

	public void tame(LivingEntity who) {
		owner = EntityReference.of(who);
		flag(TAME, true);
		trust = 0;
		setPersistenceRequired();
		setTarget(null);
		removeEffect(Bola.TANGLED);
		getNavigation().stop();
		if (young) grows = growsIn();
		measure();
		setHealth(getMaxHealth());
	}

	protected void tell(Player who, String what, Object... with) {
		who.displayClientMessage(Component.translatable("living_seasons.tame." + what, with), true);
	}

	protected void show(ServerLevel level, ParticleOptions what) {
		level.sendParticles(what, getX(), getY() + getBbHeight() * 0.8, getZ(), 7, getBbWidth() * 0.4, 0.3, getBbWidth() * 0.4, 0.02);
	}

	/** Holds food out to it. */
	private void feed(Player who, InteractionHand hand, ItemStack food, ServerLevel level) {
		if (tame()) {
			if (young) grows = Math.max(1, grows - MEAL);
			else if (getHealth() >= getMaxHealth()) return;
			heal(6);
			show(level, ParticleTypes.HAPPY_VILLAGER);
		} else {
			String why = refuses(who, level);
			long now = level.getGameTime();
			if (why == null && trust > 0 && now - ate < hungryAfter()) why = "full";
			if (why != null) {
				if (!why.isEmpty()) tell(who, why);
				return;
			}
			// It has to be the same hand every time.
			if (owner == null || !owner.matches(who)) trust = 0;
			owner = EntityReference.of(who);
			ate = now;
			trust++;
			if (trust >= meals()) {
				tame(who);
				show(level, ParticleTypes.HEART);
				tell(who, young ? "young" : "done", getDisplayName());
			} else {
				show(level, ParticleTypes.HAPPY_VILLAGER);
				tell(who, "trust", trust, meals());
			}
		}
		playSound(SoundEvents.GENERIC_EAT.value(), 1, getVoicePitch());
		usePlayerItem(who, hand, food);
	}

	/** Hurt, or still growing. */
	public boolean wantsCare() {
		return young || getHealth() < getMaxHealth();
	}

	/** A beast tamer has fed it. */
	public void cared(ServerLevel level) {
		if (young) grows = Math.max(1, grows - MEAL);
		heal(8);
		show(level, ParticleTypes.HAPPY_VILLAGER);
		playSound(SoundEvents.GENERIC_EAT.value(), 1, getVoicePitch());
	}

	/** Follow me, or guard this place. */
	public void order(boolean stay) {
		stays = stay;
		getNavigation().stop();
		setTarget(null);
		if (stay) setHomeTo(blockPosition(), POST);
		else clearHome();
	}

	@Override
	protected InteractionResult mobInteract(Player who, InteractionHand hand) {
		ItemStack held = who.getItemInHand(hand);
		if (eats(held)) {
			if (level() instanceof ServerLevel level) feed(who, hand, held, level);
			return InteractionResult.SUCCESS;
		}
		if (tame() && held.isEmpty() && hand == InteractionHand.MAIN_HAND) {
			if (!level().isClientSide() && owner != null && owner.matches(who)) {
				order(!stays);
				tell(who, stays ? "stays" : "follows", getDisplayName());
			}
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(who, hand);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean hurt = super.hurtServer(level, source, amount);
		if (hurt && amount > 0 && !tame() && trust > 0) {
			trust = 0;
			show(level, ParticleTypes.ANGRY_VILLAGER);
			if (owner != null && EntityReference.getPlayer(cast(owner), level) instanceof Player p && p.distanceToSqr(this) < 1024) tell(p, "lost");
		}
		return hurt;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static EntityReference<Player> cast(EntityReference<LivingEntity> r) {
		return (EntityReference) r;
	}

	@Override
	public void die(DamageSource source) {
		if (level() instanceof ServerLevel && tame() && getOwner() instanceof ServerPlayer p) p.sendSystemMessage(getCombatTracker().getDeathMessage());
		super.die(source);
	}

	// ---------------------------------------------------------------- whose side it is on

	private boolean friend(LivingEntity who) {
		if (owner != null && who instanceof LivingEntity l && owner.matches(l)) return true;
		return who instanceof OwnableEntity o && owner != null && owner.equals(o.getOwnerReference());
	}

	@Override
	public boolean canAttack(LivingEntity who) {
		if (tame() && friend(who) || young) return false;
		return super.canAttack(who);
	}

	@Override
	public void setTarget(@Nullable LivingEntity who) {
		super.setTarget(who == null || !canAttack(who) || getFirstPassenger() instanceof Player ? null : who);
	}

	/** Whether a tame one still goes after this one. */
	protected boolean follows(LivingEntity who) {
		return canAttack(who) && (stays ? !hasHome() || who.distanceToSqr(getHomePosition().getCenter()) < POST * POST * 2 : distanceToSqr(who) < 1024);
	}

	/** A tame one never starts a fight with people. */
	@Override
	protected boolean hunts(LivingEntity who, ServerLevel level) {
		return !tame() && super.hunts(who, level);
	}

	@Override
	protected boolean helps(net.minecraft.world.entity.Mob other) {
		return other instanceof Companion c && c.sameSide(this);
	}

	/** Peaceful worlds take the wild ones only. */
	@Override
	public void checkDespawn() {
		if (!tame()) super.checkDespawn();
	}

	@Override
	public boolean furious() {
		return !tame() && super.furious();
	}

	@Override
	public boolean requiresCustomPersistence() {
		return tame() || trust > 0 || super.requiresCustomPersistence();
	}

	@Override
	public boolean isPreventingPlayerRest(ServerLevel level, Player p) {
		return !tame() && super.isPreventingPlayerRest(level, p);
	}

	@Override
	public boolean canBeLeashed() {
		return tame();
	}

	/** What a tame one kills counts as killed by its owner. */
	@Override
	public boolean doHurtTarget(ServerLevel level, Entity who) {
		if (tame() && who instanceof LivingEntity l && getOwner() instanceof Player p) l.setLastHurtByPlayer(p, 100);
		return super.doHurtTarget(level, who);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (tame()) {
			if (young && grows > 0 && --grows == 0) {
				growUp();
				show(level, ParticleTypes.HAPPY_VILLAGER);
			}
			flag(RESTS, liesDown() && stays && getTarget() == null && getNavigation().isDone() && !isVehicle() && onGround());
			if (tickCount % 80 == 0 && getHealth() < getMaxHealth()) heal(1);
		} else if (trust > 0 && level.getGameTime() - ate > FORGETS) trust = 0;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		goalSelector.addGoal(4, new Heel());
		targetSelector.addGoal(1, new Defend());
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		EntityReference.store(owner, out, "Owner");
		out.putBoolean("Tame", tame());
		out.putBoolean("Young", young);
		out.putBoolean("Broken", broken());
		out.putInt("Trust", trust);
		out.putLong("Ate", ate);
		out.putInt("Grows", grows);
		if (stays && hasHome()) out.store("Post", BlockPos.CODEC, getHomePosition());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		owner = EntityReference.read(in, "Owner");
		flag(TAME, owner != null && in.getBooleanOr("Tame", false));
		// Calves from before this was written down are only small.
		young = in.getBooleanOr("Young", getAttributeBaseValue(Attributes.SCALE) <= 0.5);
		broken(in.getBooleanOr("Broken", false));
		trust = in.getIntOr("Trust", 0);
		ate = in.getLongOr("Ate", 0);
		grows = in.getIntOr("Grows", 0);
		stays = false;
		in.read("Post", BlockPos.CODEC).ifPresent(p -> {
			stays = true;
			setHomeTo(p, POST);
		});
	}

	/** Goes where its owner goes, or back to its post. */
	private class Heel extends Goal {
		private int again;

		Heel() {
			setFlags(EnumSet.of(Flag.MOVE));
		}

		private double off() {
			if (!tame() || isVehicle() || isLeashed()) return 0;
			if (stays) return hasHome() ? Math.sqrt(distanceToSqr(getHomePosition().getBottomCenter())) - 2 : 0;
			LivingEntity who = getOwner();
			return who == null || who.isSpectator() || who.level() != level() ? 0 : distanceTo(who) - 5 - getBbWidth();
		}

		@Override
		public boolean canUse() {
			return tame() && (stays ? getTarget() == null && !isVehicle() : off() > 0);
		}

		@Override
		public boolean canContinueToUse() {
			return canUse() || !stays && off() > -2.5;
		}

		@Override
		public void start() {
			again = 0;
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			if (--again > 0) return;
			again = 10;
			if (stays) {
				if (off() > 0) getNavigation().moveTo(getHomePosition().getX() + 0.5, getHomePosition().getY(), getHomePosition().getZ() + 0.5, 1);
				return;
			}
			LivingEntity who = getOwner();
			if (who == null) return;
			if (distanceToSqr(who) > 20 * 20) catchUp(who);
			else if (off() > -2.5) getNavigation().moveTo(who, 1.25);
		}
	}

	/** Far behind it turns up next to its owner, like the game's own wolves. */
	private void catchUp(LivingEntity who) {
		if (hasEffect(Bola.TANGLED)) return;
		for (int i = 0; i < 10; i++) {
			int far = getBbWidth() > 1.5 ? 5 : 3;
			BlockPos p = who.blockPosition().offset(random.nextInt(2 * far + 1) - far, random.nextInt(3) - 1, random.nextInt(2 * far + 1) - far);
			if (Math.abs(p.getX() - who.getBlockX()) < 2 && Math.abs(p.getZ() - who.getBlockZ()) < 2) continue;
			if (!level().getBlockState(p.below()).isFaceSturdy(level(), p.below(), net.minecraft.core.Direction.UP) || !level().getFluidState(p).isEmpty()) continue;
			if (!level().noCollision(this, getDimensions(getPose()).makeBoundingBox(p.getBottomCenter()))) continue;
			snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, getYRot(), getXRot());
			getNavigation().stop();
			return;
		}
	}

	/** Whoever hurts its owner, whomever its owner hurts, and at its post any monster that comes near. */
	private class Defend extends TargetGoal {
		private int hurtBy, hurt;
		private @Nullable LivingEntity who;

		Defend() {
			super(Companion.this, false);
			setFlags(EnumSet.of(Flag.TARGET));
		}

		private boolean fits(@Nullable LivingEntity e) {
			return e != null && e.isAlive() && e != Companion.this && follows(e) && !(e instanceof net.minecraft.world.entity.monster.Creeper) && canAttack(e, TargetingConditions.forCombat().ignoreLineOfSight());
		}

		@Override
		public boolean canUse() {
			if (!tame() || young || isVehicle()) return false;
			LivingEntity boss = getOwner();
			if (boss != null) {
				if (boss.getLastHurtByMobTimestamp() != hurtBy && fits(boss.getLastHurtByMob())) {
					hurtBy = boss.getLastHurtByMobTimestamp();
					who = boss.getLastHurtByMob();
					return true;
				}
				// What tame ones of other people are to them, it leaves alone.
				if (boss.getLastHurtMobTimestamp() != hurt && fits(boss.getLastHurtMob()) && !(boss.getLastHurtMob() instanceof OwnableEntity o && o.getOwnerReference() != null)) {
					hurt = boss.getLastHurtMobTimestamp();
					who = boss.getLastHurtMob();
					return true;
				}
			}
			if (!stays || !hasHome() || (tickCount + getId()) % 10 != 0) return false;
			who = null;
			for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(getHomePosition()).inflate(POST, 6, POST), e -> e instanceof net.minecraft.world.entity.monster.Enemy)) {
				if (e instanceof Companion c && c.tame() || e instanceof Mammoth || !hasLineOfSight(e) || !fits(e)) continue;
				if (who == null || distanceToSqr(e) < distanceToSqr(who)) who = e;
			}
			return who != null;
		}

		@Override
		public void start() {
			setTarget(who);
			super.start();
		}
	}
}
