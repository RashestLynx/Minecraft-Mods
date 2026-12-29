package dev.livingseasons.beast;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.world.Timber;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Roams the snow in herds and minds nobody, until somebody hurts one of them. Then all of them charge. Only a calf can be
 * won over, and only out of sight of its herd. Grown up it carries a chest and, once it is broken in, a rider.
 */
public class Mammoth extends Companion {
	public static final int HERD = 32, GIVES_UP = 40, ANGRY = 600;
	/** How near the grown ones may be when somebody feeds a calf, and how often it throws a new rider off. */
	public static final int WATCH = 16, THROWS = 4;
	public static final TagKey<Item> FOOD = TagKey.create(Registries.ITEM, LivingSeasons.id("mammoth_food"));
	/** Ticks between two strikes with the tusks. */
	private static final int STRIKE = 30;

	private int angry, thrown, bucks, strikes;
	private boolean pressed;
	private final SimpleContainer chest = new SimpleContainer(27) {
		@Override
		public boolean stillValid(Player p) {
			return isAlive() && packed() && p.distanceToSqr(Mammoth.this) < 64;
		}
	};

	public Mammoth(EntityType<? extends Mammoth> type, Level level) {
		super(type, level, 20);
	}

	public static AttributeSupplier.Builder attributes() {
		return attributes(90, 12, 0.22, 40).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ATTACK_KNOCKBACK, 2).add(Attributes.TEMPT_RANGE, 10);
	}

	/** A calf is half as tall as the others. */
	@Override
	protected void measure() {
		getAttribute(Attributes.MAX_HEALTH).setBaseValue(isYoung() ? 30 : tame() ? 120 : 90);
		getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(isYoung() ? 4 : 12);
		getAttribute(Attributes.SCALE).setBaseValue(isYoung() ? 0.5 : 1);
	}

	@Override
	protected double sees() {
		return GIVES_UP;
	}

	@Override
	protected boolean allowed() {
		return SeasonConfig.INSTANCE.predators;
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		// A calf goes after food, also away from its herd.
		goalSelector.addGoal(5, new TemptGoal(this, 1.1, s -> s.is(FOOD), false) {
			@Override
			public boolean canUse() {
				return isYoung() && !tame() && super.canUse();
			}
		});
	}

	@Override
	protected Goal attack() {
		return new MeleeAttackGoal(this, 1.7, true);
	}

	/** Goes for nobody by itself. */
	@Override
	protected void addTargets() {
	}

	@Override
	public boolean dares(LivingEntity who, ServerLevel level) {
		if (tame()) return follows(who);
		return angry > 0 && distanceToSqr(who) < GIVES_UP * GIVES_UP;
	}

	@Override
	public boolean furious() {
		return false;
	}

	// ---------------------------------------------------------------- winning one over

	@Override
	protected boolean eats(ItemStack food) {
		return food.is(FOOD);
	}

	@Override
	protected int meals() {
		return 6;
	}

	@Override
	protected int hungryAfter() {
		return 400;
	}

	/** Three days. */
	@Override
	protected int growsIn() {
		return 72000;
	}

	@Override
	protected @Nullable String refuses(Player who, ServerLevel level) {
		if (!isYoung()) return "calf";
		for (Mammoth m : level.getEntitiesOfClass(Mammoth.class, getBoundingBox().inflate(WATCH), m -> m.isAlive() && !m.tame() && !m.isYoung())) {
			m.charge(who, level);
			return "herd";
		}
		return angry > 0 ? "angry" : null;
	}

	/** All of its herd go for this one. */
	public void charge(LivingEntity who, ServerLevel level) {
		playSound(Beasts.TRUMPET, 3, getVoicePitch());
		for (Mammoth m : level.getEntitiesOfClass(Mammoth.class, getBoundingBox().inflate(HERD), m -> m.isAlive() && m.sameSide(this))) {
			if (m.tame() && m.stays()) continue;
			m.angry = ANGRY;
			m.setTarget(who);
		}
	}

	@Override
	public InteractionResult mobInteract(Player who, InteractionHand hand) {
		ItemStack held = who.getItemInHand(hand);
		if (tame() && !isYoung() && !eats(held)) {
			boolean server = !level().isClientSide();
			if (held.is(Items.CHEST) && !packed()) {
				if (server) {
					pack(true);
					playSound(SoundEvents.DONKEY_CHEST, 1, 0.8F);
					held.consume(1, who);
				}
				return InteractionResult.SUCCESS;
			}
			if (packed() && who.isSecondaryUseActive()) {
				if (server) who.openMenu(new SimpleMenuProvider((id, pockets, p) -> ChestMenu.threeRows(id, pockets, chest), getDisplayName()));
				return InteractionResult.SUCCESS;
			}
			if (isSaddled() && !isVehicle() && !who.isSecondaryUseActive() && !held.is(Items.SHEARS)) {
				if (server) who.startRiding(this);
				return InteractionResult.SUCCESS;
			}
			if (!held.isEmpty()) {
				InteractionResult r = held.interactLivingEntity(who, this, hand);
				if (r.consumesAction()) return r;
			}
		}
		return super.mobInteract(who, hand);
	}

	@Override
	public boolean canUseSlot(EquipmentSlot slot) {
		return slot == EquipmentSlot.SADDLE ? isAlive() && tame() && !isYoung() : super.canUseSlot(slot);
	}

	// ---------------------------------------------------------------- riding

	@Override
	public @Nullable LivingEntity getControllingPassenger() {
		return isSaddled() && broken() && getFirstPassenger() instanceof Player p ? p : super.getControllingPassenger();
	}

	@Override
	protected void tickRidden(Player rider, Vec3 input) {
		super.tickRidden(rider, input);
		// Too heavy to turn on the spot.
		float turn = getYRot() + Mth.clamp(Mth.wrapDegrees(rider.getYRot() - getYRot()), -6, 6);
		setRot(turn, rider.getXRot() * 0.3F);
		yRotO = yBodyRot = yHeadRot = turn;
	}

	@Override
	protected Vec3 getRiddenInput(Player rider, Vec3 input) {
		return new Vec3(rider.xxa * 0.3, 0, rider.zza < 0 ? rider.zza * 0.3 : rider.zza);
	}

	/** A little slower than a horse. */
	@Override
	protected float getRiddenSpeed(Player rider) {
		return (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.85F;
	}

	@Override
	protected void addPassenger(Entity who) {
		super.addPassenger(who);
		bucks = 30 + random.nextInt(40);
		if (!level().isClientSide()) setTarget(null);
	}

	/** Where its rider gets off, it stays. */
	@Override
	protected void removePassenger(Entity who) {
		super.removePassenger(who);
		if (!level().isClientSide() && isAlive() && who instanceof Player) order(true);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level) || !(getFirstPassenger() instanceof ServerPlayer rider)) return;
		if (!broken()) {
			if (--bucks % 10 == 0) playSound(SoundEvents.RAVAGER_STUNNED, 1, 0.8F);
			if (bucks <= 0) buck(rider, level);
			return;
		}
		if (strikes > 0) strikes--;
		boolean jump = rider.getLastClientInput().jump();
		if (jump && !pressed && strikes == 0) strike(rider, level);
		pressed = jump;
		if (tickCount % 2 == 0 && rider.getLastClientInput().forward()) push(rider, level);
	}

	/** Throws its rider off, until it has got used to being ridden. */
	public void buck(Player rider, ServerLevel level) {
		if (thrown >= THROWS) {
			broken(true);
			show(level, net.minecraft.core.particles.ParticleTypes.HEART);
			tell(rider, "broken", getDisplayName());
			return;
		}
		thrown++;
		show(level, net.minecraft.core.particles.ParticleTypes.ANGRY_VILLAGER);
		playSound(Beasts.TRUMPET, 2, getVoicePitch());
		rider.stopRiding();
		float way = getYRot() * Mth.DEG_TO_RAD + (random.nextFloat() - 0.5F) * 2;
		rider.setDeltaMovement(Mth.cos(way) * 0.9, 0.75, Mth.sin(way) * 0.9);
		rider.hurtMarked = true;
		rider.hurtServer(level, damageSources().mobAttack(this), 2);
		tell(rider, "threw");
	}

	/** Swings its tusks at whatever stands in front of it. Trees that are not too big come down. */
	public void strike(Player rider, ServerLevel level) {
		strikes = STRIKE;
		playSound(SoundEvents.RAVAGER_ATTACK, 1.5F, 0.8F);
		swing(InteractionHand.MAIN_HAND);
		Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
		AABB reach = getBoundingBox().move(ahead.scale(2.2));
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, reach, e -> e != this && e != rider && e.isAlive() && canAttack(e))) doHurtTarget(level, e);
		for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(reach.minX, getY() + 0.5, reach.minZ), BlockPos.containing(reach.maxX, getY() + 1.5, reach.maxZ)))
			if (level.getBlockState(p).is(BlockTags.LOGS) && rider.mayInteract(level, p) && rider.mayBuild() && Timber.push(level, rider, p.immutable())) break;
	}

	/** Shoves its way through the leaves of trees. */
	private void push(Player rider, ServerLevel level) {
		if (!rider.mayBuild()) return;
		AABB b = getBoundingBox().inflate(0.4, 0, 0.4).expandTowards(0, 1.6, 0);
		for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(b.minX, b.minY, b.minZ), BlockPos.containing(b.maxX, b.maxY, b.maxZ))) {
			BlockState s = level.getBlockState(p);
			if (s.is(BlockTags.LEAVES) && s.hasProperty(LeavesBlock.PERSISTENT) && !s.getValue(LeavesBlock.PERSISTENT)) level.destroyBlock(p, true, rider);
		}
	}

	public SimpleContainer chest() {
		return chest;
	}

	@Override
	protected void dropEquipment(ServerLevel level) {
		super.dropEquipment(level);
		if (!packed()) return;
		spawnAtLocation(level, Items.CHEST);
		for (ItemStack s : chest.removeAllItems()) spawnAtLocation(level, s);
		pack(false);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("Thrown", thrown);
		out.putBoolean("Chest", packed());
		if (packed()) net.minecraft.world.ContainerHelper.saveAllItems(out, chest.getItems());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		thrown = in.getIntOr("Thrown", 0);
		pack(in.getBooleanOr("Chest", false));
		chest.clearContent();
		if (packed()) net.minecraft.world.ContainerHelper.loadAllItems(in, chest.getItems());
	}

	// ---------------------------------------------------------------- anger

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (angry > 0) angry--;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean hurt = super.hurtServer(level, source, amount);
		if (hurt && source.getEntity() instanceof LivingEntity who && !(who instanceof Mammoth m && m.sameSide(this)) && (isYoung() || canAttack(who)) && who.canBeSeenAsEnemy()) charge(who, level);
		return hurt;
	}

	/** It keeps nobody from sleeping. */
	@Override
	public boolean isPreventingPlayerRest(ServerLevel level, Player p) {
		return getTarget() == p;
	}

	@Override
	public float getWalkTargetValue(BlockPos pos, LevelReader level) {
		return 0;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.RAVAGER_AMBIENT;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 300;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.RAVAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return Beasts.TRUMPET;
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * (getScale() < 1 ? 1.3F : 0.75F);
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState s) {
		playSound(SoundEvents.RAVAGER_STEP, 0.15F, 0.8F);
	}
}
