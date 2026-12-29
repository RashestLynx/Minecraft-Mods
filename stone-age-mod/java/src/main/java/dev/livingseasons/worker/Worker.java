package dev.livingseasons.worker;

import dev.livingfurniture.block.StorageEntity;
import dev.livingfurniture.block.StoveEntity;
import dev.livingfurniture.block.TrashCanBlock;
import dev.livingseasons.age.StoneAge;
import dev.livingseasons.beast.Beasts;
import dev.livingseasons.beast.Companion;
import dev.livingseasons.camp.Camp;
import dev.livingseasons.camp.HutPost;
import dev.livingseasons.care.Wounds;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.world.Breeding;
import dev.livingseasons.world.Seasonal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * A hired villager. It works around the place where its egg was used, for as long as it is paid, and keeps everything
 * in the nearest chest.
 */
public class Worker extends PathfinderMob {
	public static final int DAY = 24000;
	/** How far from home it works, up and down, and how far off its chest and stove may be. */
	private static final int AROUND = 12, TALL = 4, NEAR = 10;
	/** Where it stops bringing up more of one kind. */
	private static final int FULL_PEN = 16;
	/** Ticks until it takes the shortest way over a fence, and until it tries something again that did not work. */
	private static final int STUCK = 160, LATER = 1200;

	private static final EntityDataAccessor<Integer> JOB = SynchedEntityData.defineId(Worker.class, EntityDataSerializers.INT);

	/** What it carries for its work: the last row of its window. */
	private final SimpleContainer bag = new SimpleContainer(9);
	/** Its pay, as much as fits: the rows above. */
	private final SimpleContainer pocket = new SimpleContainer(18) {
		@Override
		public boolean stillValid(Player p) {
			return isAlive() && !isRemoved() && p.distanceToSqr(Worker.this) < 64;
		}

		@Override
		public void startOpen(ContainerUser user) {
			had = covers();
		}

		@Override
		public void stopOpen(ContainerUser user) {
			if (isAlive() && !isRemoved() && user.getLivingEntity() instanceof Player p) closed(p);
		}
	};
	private final Container pockets = new CompoundContainer(pocket, bag);
	/** Who looks into its pockets, and what it was paid for before that. */
	private @Nullable Player guest;
	private long had;
	private BlockPos home = BlockPos.ZERO;
	private int paid;
	/** What the cook has in its bag belongs into the stove, not into the chest. */
	private boolean loading;
	/** What it would tell you: the end of a translation key. */
	private String note = "idle";
	/** Who set it free. */
	private @Nullable EntityReference<LivingEntity> friend;
	/** Where it sleeps. */
	private @Nullable BlockPos bed;
	/** The chest somebody gave it, and whether it has put down one of its own here. */
	private @Nullable BlockPos chest;
	private boolean gave;
	private long said;
	/** When it does the next thing that takes its time. */
	private long again;
	private final Map<BlockPos, Long> skip = new HashMap<>();

	public Worker(EntityType<? extends Worker> type, Level level) {
		super(type, level);
		getNavigation().setCanOpenDoors(true);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder attributes() {
		return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.FOLLOW_RANGE, 32);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new PanicGoal(this, 0.8) {
			@Override
			public boolean canUse() {
				return job() != Job.HUNTER && super.canUse();
			}
		});
		goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Zombie.class, 8, 0.6, 0.7) {
			@Override
			public boolean canUse() {
				return job() != Job.HUNTER && super.canUse();
			}
		});
		goalSelector.addGoal(2, new OpenDoorGoal(this, true));
		goalSelector.addGoal(1, new Guard());
		goalSelector.addGoal(2, new Along());
		goalSelector.addGoal(2, new Sleep());
		goalSelector.addGoal(3, new Work());
		goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.45) {
			@Override
			protected @Nullable Vec3 getPosition() {
				Vec3 to = super.getPosition();
				return to != null && home.closerToCenterThan(to, AROUND / 2.0) ? to : home.closerToCenterThan(position(), AROUND / 2.0) ? null : Vec3.atBottomCenterOf(home);
			}
		});
		goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(9, new RandomLookAroundGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(JOB, 0);
	}

	public Job job() {
		return Job.values()[Math.clamp(entityData.get(JOB), 0, Job.values().length - 1)];
	}

	public void hire(Job job, BlockPos where, int paidFor) {
		entityData.set(JOB, job.ordinal());
		home = where.immutable();
		paid = paidFor;
		setNoAi(job == Job.CAPTIVE);
		setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(job.tool));
		setDropChance(EquipmentSlot.MAINHAND, 0);
	}

	public int paid() {
		return paid;
	}

	public String note() {
		return note;
	}

	public SimpleContainer bag() {
		return bag;
	}

	public SimpleContainer pocket() {
		return pocket;
	}

	// ---------------------------------------------------------------- pay

	/** Ticks of work one of these buys. */
	private int worth(ItemStack s) {
		if (job().survivor()) return s.has(net.minecraft.core.component.DataComponents.FOOD) && !s.is(Items.ROTTEN_FLESH) ? s.get(net.minecraft.core.component.DataComponents.FOOD).nutrition() * MEAL : 0;
		return buys(s);
	}

	/** Ticks of work a survivor does for each point of food in what it eats. Bread lasts it half a day. */
	public static final int MEAL = 2400;

	public static int buys(ItemStack s) {
		return s.is(Items.GOLD_INGOT) ? DAY : s.is(Items.EMERALD) ? 2 * DAY : s.is(Items.DIAMOND) ? 5 * DAY : 0;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		ItemStack held = player.getItemInHand(hand);
		if (held.is(Items.LEAD) || held.is(Items.NAME_TAG)) return InteractionResult.PASS;
		if (level().isClientSide()) return InteractionResult.SUCCESS;
		if (job() == Job.CAPTIVE) {
			free(player);
			return InteractionResult.SUCCESS;
		}
		if (isSleeping()) {
			tell(player, "asleep");
			return InteractionResult.SUCCESS;
		}
		if (job() != Job.SURVIVOR && Camp.isChest(held)) {
			Camp.show(player, this, true);
			return InteractionResult.SUCCESS;
		}
		// Fed by hand, whatever it is doing.
		if (job().settles() && worth(held) > 0) {
			paid += worth(held);
			held.consume(1, player);
			playSound(SoundEvents.GENERIC_EAT.value(), 1, getVoicePitch());
			player.displayClientMessage(Component.translatable("living_seasons.worker.fed", days(covers()), Component.translatable("living_seasons.worker." + note)), true);
			return InteractionResult.SUCCESS;
		}
		if (player.isShiftKeyDown() && held.isEmpty() && job().survivor()) {
			Camp.show(player, this, false);
			return InteractionResult.SUCCESS;
		}
		if (job() == Job.SURVIVOR) {
			follow(player);
			return InteractionResult.SUCCESS;
		}
		if (player.isShiftKeyDown() && held.isEmpty()) {
			player.setItemInHand(hand, WorkerEgg.of(job(), paid));
			if (hasCustomName()) player.getItemInHand(hand).set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, getCustomName());
			empty();
			discard();
			return InteractionResult.SUCCESS;
		}
		if (player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory, pockets), getDisplayName())).isPresent()) guest = player;
		return InteractionResult.SUCCESS;
	}

	/** Somebody looks into its pockets. It stands still for that, and takes nothing until they are done. */
	private boolean visited() {
		if (guest != null && !(guest.containerMenu instanceof ChestMenu m && m.getContainer() == pockets && !guest.isRemoved())) guest = null;
		return guest != null;
	}

	private void closed(Player p) {
		guest = null;
		tidy();
		long has = covers();
		playSound(has > had ? SoundEvents.VILLAGER_YES : has > 0 ? SoundEvents.VILLAGER_AMBIENT : SoundEvents.VILLAGER_NO, 1, getVoicePitch());
		if (has > had) ((ServerLevel) level()).sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.5, getZ(), 8, 0.4, 0.5, 0.4, 0);
		if (has <= 0) tell(p, job().survivor() ? "hungry" : "unpaid");
		else p.displayClientMessage(Component.translatable(job().survivor() ? "living_seasons.worker.fed" : "living_seasons.worker.status", days(has), Component.translatable("living_seasons.worker." + note)), false);
	}

	/** How long it works for all it has: what it has taken already and what is still in its pocket. */
	public long covers() {
		long n = paid;
		for (ItemStack s : pocket.getItems()) n += (long) worth(s) * s.getCount();
		return n;
	}

	/** It takes one more out of its pocket. Whether there was one. */
	private boolean payday() {
		for (int i = 0; i < pocket.getContainerSize(); i++) {
			int worth = worth(pocket.getItem(i));
			if (worth == 0) continue;
			paid += worth;
			pocket.removeItem(i, 1);
			return true;
		}
		return job().settles() && dines();
	}

	/** A survivor helps itself to the food in its chest. */
	private boolean dines() {
		if (!(level() instanceof ServerLevel level) || tickCount % 40 != 0) return false;
		for (BlockEntity e : chests(level)) if (dines(inside(level, e))) return true;
		return false;
	}

	private boolean dines(@Nullable Container c) {
		for (int i = 0; c != null && i < c.getContainerSize(); i++) {
			int worth = worth(c.getItem(i));
			if (worth == 0) continue;
			paid += worth;
			c.removeItem(i, 1);
			playSound(SoundEvents.GENERIC_EAT.value(), 0.7F, getVoicePitch());
			return true;
		}
		return false;
	}

	// ---------------------------------------------------------------- survivors

	/** Cuts the ropes. */
	public void free(Player by) {
		hire(Job.SURVIVOR, blockPosition(), 0);
		friend = EntityReference.of(by);
		playSound(SoundEvents.LEAD_BREAK, 1, 1);
		((ServerLevel) level()).sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + 1.5, getZ(), 10, 0.4, 0.5, 0.4, 0);
		camp(by, "freed");
	}

	/** Comes along, or waits here. */
	private void follow(Player who) {
		boolean stay = friend != null && friend.matches(who);
		friend = stay ? null : EntityReference.of(who);
		home = blockPosition();
		camp(who, stay ? "waits" : "follows");
	}

	private static void camp(Player p, String what) {
		p.displayClientMessage(Component.translatable("living_seasons.camp." + what), false);
	}

	public boolean livesAt(BlockPos post) {
		return job().settles() && home.equals(post);
	}

	public @Nullable BlockPos bed() {
		return bed;
	}

	/** Moves into this hut and takes up the work that goes with it. */
	public void settle(ServerLevel level, BlockPos post) {
		BlockState s = level.getBlockState(post);
		if (!(s.getBlock() instanceof HutPost h)) return;
		level.setBlockAndUpdate(post, s.setValue(HutPost.TAKEN, true));
		settled(level, post, h.job, Camp.bedNear(level, post, this), friend == null ? null : friend.getEntity(level, LivingEntity.class));
	}

	/** Gets this bed for its own, in whatever house it stands. */
	public void moveIn(ServerLevel level, BlockPos bed, Job job, Player by) {
		vacate(level);
		settled(level, bed, job, bed, by);
	}

	private void settled(ServerLevel level, BlockPos at, Job job, @Nullable BlockPos bed, @Nullable LivingEntity by) {
		if (!bag.isEmpty() && job != job()) empty();
		hire(job, at, Math.max(paid, DAY / 2));
		this.bed = bed;
		chest = null;
		gave = false;
		again = level.getGameTime() + 100;
		friend = null;
		if (by instanceof Player p) p.displayClientMessage(Component.translatable("living_seasons.worker.hello." + job.name), false);
		playAmbientSound();
	}

	private void vacate(ServerLevel level) {
		if (isSleeping()) stopSleeping();
		BlockState s = level.getBlockState(home);
		if (job().settles() && s.getBlock() instanceof HutPost) level.setBlockAndUpdate(home, s.setValue(HutPost.TAKEN, false));
		bed = null;
	}

	private void leave(ServerLevel level) {
		vacate(level);
		empty();
		again = level.getGameTime() + 200;
		hire(Job.SURVIVOR, blockPosition(), 0);
	}

	/** Looks for a hut, and out again when its own was torn down. */
	private void roof(ServerLevel level) {
		if (tickCount % 20 != 0) return;
		if (job() == Job.SURVIVOR) {
			BlockPos post = again > level.getGameTime() ? null : Camp.free(level, blockPosition());
			if (post != null) settle(level, post);
		} else if (level.isLoaded(home)) {
			if (bed != null && Camp.bed(level, bed) == null) bed = null;
			if (bed == null) bed = Camp.bedNear(level, home, this);
			// A hut is its post, any other house is the bed in it.
			if (!(level.getBlockState(home).getBlock() instanceof HutPost) && bed == null) leave(level);
			else if (bed != null && !(level.getBlockState(home).getBlock() instanceof HutPost)) home = bed;
		}
	}

	/** To bed after dark, up again with the sun. */
	private class Sleep extends Goal {
		private int tries;

		Sleep() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		private boolean tired() {
			return job().settles() && bed != null && level().isDarkOutside() && hurtTime == 0 && !visited() && level() instanceof ServerLevel level && Camp.bed(level, bed) != null;
		}

		@Override
		public boolean canUse() {
			return tired() && distanceToSqr(bed.getCenter()) < 64 * 64;
		}

		@Override
		public void start() {
			tries = 0;
		}

		@Override
		public void stop() {
			if (isSleeping()) stopSleeping();
			setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(job().tool));
			getNavigation().stop();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			if (isSleeping()) {
				if (tickCount % 100 == 0) Worker.this.heal(1);
				return;
			}
			if (!tired()) return;
			if (distanceToSqr(bed.getCenter()) < 5 || ++tries > 600) {
				getNavigation().stop();
				// Somebody else may be lying in it.
				if (!level().getBlockState(bed).getValue(net.minecraft.world.level.block.BedBlock.OCCUPIED)) {
					startSleeping(bed);
					setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				}
			} else if (tries % 20 == 1) getNavigation().moveTo(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, 0.6);
		}
	}

	/** Follows whoever set it free. */
	private class Along extends Goal {
		private int wait;

		Along() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		private @Nullable LivingEntity who() {
			LivingEntity e = job() != Job.SURVIVOR || friend == null ? null : friend.getEntity(level(), LivingEntity.class);
			return e == null || !e.isAlive() || e.isSpectator() || distanceToSqr(e) < 9 ? null : e;
		}

		@Override
		public boolean canUse() {
			return who() != null;
		}

		@Override
		public void start() {
			wait = 0;
		}

		@Override
		public void stop() {
			getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity e = who();
			if (e == null) return;
			getLookControl().setLookAt(e);
			if (--wait > 0) return;
			wait = 5;
			BlockPos spot = distanceToSqr(e) > 24 * 24 ? beside(e.blockPosition()) : null;
			if (spot != null) teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
			else getNavigation().moveTo(e, 0.75);
		}
	}

	/** The hunter keeps what is wild and mad away from the camp. */
	private class Guard extends Goal {
		private @Nullable LivingEntity foe;
		private int draw;

		Guard() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		private boolean fits(LivingEntity e) {
			return e instanceof Enemy && e.isAlive() && !(e instanceof Companion c && c.tame()) && distanceToSqr(e) < 256 && hasLineOfSight(e);
		}

		@Override
		public boolean canUse() {
			if (job() != Job.HUNTER || paid <= 0 || (tickCount + getId()) % 10 != 0) return false;
			foe = null;
			for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(16, 6, 16), this::fits)) if (foe == null || distanceToSqr(e) < distanceToSqr(foe)) foe = e;
			return foe != null;
		}

		@Override
		public boolean canContinueToUse() {
			return foe != null && fits(foe);
		}

		@Override
		public void start() {
			getNavigation().stop();
			draw = 10;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			if (foe == null) return;
			getLookControl().setLookAt(foe, 30, 30);
			if (--draw > 0) return;
			draw = 30;
			Arrow a = new Arrow(level(), Worker.this, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
			a.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
			double x = foe.getX() - getX(), y = foe.getY(0.33) - a.getY(), z = foe.getZ() - getZ();
			a.shoot(x, y + Math.hypot(x, z) * 0.2, z, 1.6F, 4);
			level().addFreshEntity(a);
			playSound(SoundEvents.ARROW_SHOOT, 1, 1);
		}
	}

	/** Pay that lies among its work goes up to the rest, and what is no pay down to where it can work with it. */
	private void tidy() {
		if (!loading) shift(pocket, bag, false);
		// What a survivor hunts, or carries to the animals, is not its own dinner.
		if (!job().survivor()) shift(bag, pocket, true);
	}

	private void shift(SimpleContainer from, SimpleContainer to, boolean pay) {
		for (int i = 0; i < from.getContainerSize(); i++) {
			ItemStack s = from.getItem(i);
			if (!s.isEmpty() && worth(s) > 0 == pay) from.setItem(i, to.addItem(s));
		}
	}

	private static String days(long ticks) {
		double d = Math.max(0.1, Math.round(ticks * 10.0 / DAY) / 10.0);
		return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
	}

	private static void tell(Player p, String what) {
		p.displayClientMessage(Component.translatable("living_seasons.worker." + what), false);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (visited()) {
			getNavigation().stop();
			return;
		}
		if (job().survivor()) roof(level);
		if (job() == Job.SURVIVOR || job() == Job.CAPTIVE) return;
		if (tickCount % 100 == 40) ownChest(level);
		if (paid <= 0 && !payday() || --paid > 0 || payday()) return;
		for (ServerPlayer p : level.players()) if (p.distanceToSqr(this) < 48 * 48) p.displayClientMessage(Component.translatable(job().survivor() ? "living_seasons.camp.hungry" : "living_seasons.worker.over", getDisplayName()), false);
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("living_seasons.worker.name." + job().name);
	}

	// ---------------------------------------------------------------- being there

	@Override
	public boolean removeWhenFarAway(double far) {
		return false;
	}

	/** It knows how to walk on a field. */
	@Override
	protected void checkFallDamage(double y, boolean onGround, BlockState on, BlockPos pos) {
		if (on.is(Blocks.FARMLAND)) resetFallDistance();
		else super.checkFallDamage(y, onGround, on, pos);
	}

	private void empty() {
		if (!(level() instanceof ServerLevel level)) return;
		bag.removeAllItems().forEach(s -> spawnAtLocation(level, s));
		pocket.removeAllItems().forEach(s -> spawnAtLocation(level, s));
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
		super.dropCustomDeathLoot(level, source, byPlayer);
		empty();
		if (!job().survivor()) spawnAtLocation(level, WorkerEgg.of(job(), paid));
		else if (level.getBlockState(home).getBlock() instanceof HutPost && job().settles()) level.setBlockAndUpdate(home, level.getBlockState(home).setValue(HutPost.TAKEN, false));
	}

	@Override
	public ItemStack getPickResult() {
		return job().survivor() ? ItemStack.EMPTY : WorkerEgg.of(job(), 0);
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return SoundEvents.VILLAGER_AMBIENT;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 400;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.VILLAGER_DEATH;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putString("job", job().name);
		out.putLong("work", home.asLong());
		out.putInt("paid", paid);
		out.putBoolean("loading", loading);
		EntityReference.store(friend, out, "friend");
		out.putLong("again", again);
		out.storeNullable("bed", BlockPos.CODEC, bed);
		out.storeNullable("chest", BlockPos.CODEC, chest);
		out.putBoolean("gave", gave);
		bag.storeAsItemList(out.list("bag", ItemStack.CODEC));
		pocket.storeAsItemList(out.list("pay", ItemStack.CODEC));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		hire(Job.of(in.getStringOr("job", "farmer")), BlockPos.of(in.getLongOr("work", blockPosition().asLong())), in.getIntOr("paid", 0));
		loading = in.getBooleanOr("loading", false);
		friend = EntityReference.read(in, "friend");
		again = in.getLongOr("again", 0);
		bed = in.read("bed", BlockPos.CODEC).orElse(null);
		chest = in.read("chest", BlockPos.CODEC).orElse(null);
		gave = in.getBooleanOr("gave", false);
		bag.fromItemList(in.listOrEmpty("bag", ItemStack.CODEC));
		pocket.fromItemList(in.listOrEmpty("pay", ItemStack.CODEC));
	}

	// ---------------------------------------------------------------- work

	/** Somewhere to go and what to do there. */
	private record Task(BlockPos at, @Nullable LivingEntity who, Runnable act) {
	}

	private class Work extends Goal {
		private Task task;
		private int wait, tried;

		Work() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (paid <= 0 || visited() || --wait > 0) return false;
			task = find();
			// Goals are looked at every other tick.
			if (task == null) wait = 30;
			return task != null;
		}

		@Override
		public boolean canContinueToUse() {
			return task != null && paid > 0 && !visited();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			tried = 0;
		}

		@Override
		public void stop() {
			task = null;
			getNavigation().stop();
		}

		@Override
		public void tick() {
			if (task == null) return;
			Vec3 to = task.who != null ? task.who.position() : Vec3.atBottomCenterOf(task.at);
			getLookControl().setLookAt(to.x, to.y + 0.5, to.z);
			double far = Math.hypot(to.x - getX(), to.z - getZ()), high = Math.abs(to.y - getY());
			boolean close = far < 2 && high < 2.5, stands = getNavigation().isDone() && tried > 10;
			if (close || stands && far < 4 && high < 3) {
				task.act.run();
				task = null;
				wait = 5;
				return;
			}
			if (tried++ % 10 == 0) getNavigation().moveTo(to.x, to.y, to.z, 0.6);
			if (tried > STUCK || stands && tried > 60) {
				// A fence, most likely. It climbs over.
				BlockPos spot = beside(BlockPos.containing(to));
				if (spot != null) teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
				else {
					skip.put(task.at, level().getGameTime() + LATER);
					task = null;
				}
				tried = 0;
			}
		}
	}

	/** Somewhere to stand next to it. */
	private @Nullable BlockPos beside(BlockPos p) {
		for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
			AABB me = getDimensions(getPose()).makeBoundingBox(Vec3.atBottomCenterOf(q));
			if (level().noCollision(this, me) && !level().noCollision(this, me.move(0, -0.3, 0)) && level().getFluidState(q).isEmpty()) return q.immutable();
		}
		return null;
	}

	private @Nullable Task find() {
		if (skip.size() > 200) skip.clear();
		tidy();
		ServerLevel level = (ServerLevel) level();
		List<BlockEntity> chests = chests(level);
		if (chests.isEmpty()) return idle("no_chest");
		BlockEntity chest = chests.getFirst();
		return switch (job()) {
			case FARMER -> farm(level, chest);
			case BREEDER -> breed(level, chest);
			case COOK -> cook(level, chest);
			case HUNTER -> hunt(level, chest);
			case HEALER -> heal(level, chest);
			case CRAFTER -> craft(level, chest);
			case TAMER -> tend(level, chest);
			default -> null;
		};
	}

	private @Nullable Task idle(String why) {
		note = why;
		return null;
	}

	private Task go(BlockPos at, Runnable act) {
		note = "working";
		return new Task(at.immutable(), null, act);
	}

	private boolean skipped(BlockPos p) {
		Long until = skip.get(p);
		return until != null && until > level().getGameTime();
	}

	// ---------------------------------------------------------------- chests

	/** Chests, barrels, fridges and the furniture with room inside, but no machines and no trash cans. */
	private static boolean holds(BlockEntity e) {
		return e instanceof ChestBlockEntity || e instanceof BarrelBlockEntity
			|| e instanceof StorageEntity s && !(s instanceof StoveEntity) && !(s.getBlockState().getBlock() instanceof TrashCanBlock);
	}

	private static boolean stove(BlockEntity e) {
		return e instanceof StoveEntity && e.getType() == dev.livingfurniture.block.ModBlocks.STOVES;
	}

	/** Where there is no chest for it to work with, it puts one down. Only once in each place. */
	private void ownChest(ServerLevel level) {
		if (gave || !level.isLoaded(home) || !chests(level).isEmpty()) return;
		BlockPos at = room(level);
		if (at == null) return;
		Direction to = Direction.getApproximateNearest(home.getX() - at.getX(), 0, home.getZ() - at.getZ());
		level.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, to));
		level.playSound(null, at, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1, 1);
		gave = true;
		chest = at;
		for (ServerPlayer p : level.players()) if (p.distanceToSqr(this) < 24 * 24) tell(p, "chest_down");
	}

	/** Room for a chest next to its place of work, where nobody walks through a door. */
	private @Nullable BlockPos room(ServerLevel level) {
		for (int r = 1; r < 5; r++) for (int y : new int[]{0, 1, -1}) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
			BlockPos p = home.offset(x, y, z);
			if (!level.getBlockState(p).canBeReplaced() || !level.getFluidState(p).isEmpty() || !level.getBlockState(p.above()).canBeReplaced() || !level.getFluidState(p.above()).isEmpty() || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) continue;
			boolean way = false;
			for (Direction d : Direction.Plane.HORIZONTAL) {
				Block b = level.getBlockState(p.relative(d)).getBlock();
				way |= b instanceof net.minecraft.world.level.block.DoorBlock || b instanceof net.minecraft.world.level.block.FenceGateBlock || b instanceof ChestBlock;
			}
			if (!way) return p;
		}
		return null;
	}

	public @Nullable BlockPos chest() {
		return chest;
	}

	/** Whether this is something it can use as its chest. */
	public static boolean canUse(Level level, BlockPos at) {
		return level.getBlockEntity(at) instanceof BlockEntity e && holds(e);
	}

	/** Uses this chest from now on. */
	public void gets(Player by, BlockPos at) {
		if (!at.closerThan(home, 24)) {
			tell(by, "chest_far");
			return;
		}
		chest = at.immutable();
		playSound(SoundEvents.VILLAGER_YES, 1, getVoicePitch());
		tell(by, "chest_mine");
	}

	/** Those it may use: the one it was given first, then the nearest. */
	private List<BlockEntity> chests(ServerLevel level) {
		List<BlockEntity> all = around(level, Worker::holds);
		if (chest != null && level.isLoaded(chest) && !skipped(chest) && level.getBlockEntity(chest) instanceof BlockEntity e && holds(e)) {
			all.remove(e);
			all.addFirst(e);
		}
		return all;
	}

	private @Nullable BlockEntity nearest(ServerLevel level, Predicate<BlockEntity> kind) {
		List<BlockEntity> all = around(level, kind);
		return all.isEmpty() ? null : all.getFirst();
	}

	private List<BlockEntity> around(ServerLevel level, Predicate<BlockEntity> kind) {
		List<BlockEntity> all = new ArrayList<>();
		for (int x = home.getX() - NEAR >> 4; x <= home.getX() + NEAR >> 4; x++) for (int z = home.getZ() - NEAR >> 4; z <= home.getZ() + NEAR >> 4; z++) {
			var chunk = level.getChunkSource().getChunkNow(x, z);
			if (chunk != null) for (BlockEntity e : chunk.getBlockEntities().values()) if (kind.test(e) && !e.isRemoved() && e.getBlockPos().closerThan(home, NEAR + 1) && !skipped(e.getBlockPos())) all.add(e);
		}
		all.sort(Comparator.comparingDouble(e -> e.getBlockPos().distSqr(home)));
		return all;
	}

	/** Both halves of a large chest, also when a cat sits on it. */
	private static @Nullable Container inside(Level level, BlockEntity e) {
		if (e.isRemoved()) return null;
		BlockState s = e.getBlockState();
		return s.getBlock() instanceof ChestBlock c ? ChestBlock.getContainer(c, s, level, e.getBlockPos(), true) : e instanceof Container c ? c : null;
	}

	/** Puts away everything in the bag. */
	private @Nullable Task store(ServerLevel level, BlockEntity first) {
		// Where its own is full, the next one nearby will do.
		for (BlockEntity e : chests(level)) if (roomIn(inside(level, e))) return put(level, e);
		if (!note.equals("full") && level.getGameTime() > said) {
			said = level.getGameTime() + 6000;
			for (ServerPlayer p : level.players()) if (p.distanceToSqr(this) < 48 * 48) p.displayClientMessage(Component.translatable("living_seasons.worker.chest_full", getDisplayName()), false);
		}
		return idle("full");
	}

	private boolean roomIn(@Nullable Container c) {
		if (c == null) return false;
		boolean room = false;
		for (ItemStack mine : bag.getItems()) for (int i = 0; i < c.getContainerSize() && !room && !mine.isEmpty(); i++) {
			ItemStack there = c.getItem(i);
			room = there.isEmpty() || ItemStack.isSameItemSameComponents(there, mine) && there.getCount() < there.getMaxStackSize();
		}
		return room;
	}

	private Task put(ServerLevel level, BlockEntity chest) {
		return go(chest.getBlockPos(), () -> {
			Container in = inside(level, chest);
			if (in == null) return;
			for (int i = 0; i < bag.getContainerSize(); i++) bag.setItem(i, HopperBlockEntity.addItem(null, in, bag.getItem(i), null));
			lid(level, chest.getBlockPos());
		});
	}

	private static void lid(ServerLevel level, BlockPos at) {
		level.playSound(null, at, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.3F, 1.2F);
	}

	private static int count(@Nullable Container c, Predicate<ItemStack> what) {
		int n = 0;
		for (int i = 0; c != null && i < c.getContainerSize(); i++) if (what.test(c.getItem(i))) n += c.getItem(i).getCount();
		return n;
	}

	/** Takes up to this many of it into the bag. */
	private void take(Container c, Predicate<ItemStack> what, int n) {
		for (int i = 0; i < c.getContainerSize() && n > 0; i++) {
			if (c.getItem(i).isEmpty() || !what.test(c.getItem(i))) continue;
			ItemStack got = c.removeItem(i, Math.min(n, c.getItem(i).getCount()));
			n -= got.getCount();
			ItemStack left = bag.addItem(got);
			if (left.isEmpty()) continue;
			ItemStack back = HopperBlockEntity.addItem(null, c, left, null);
			if (!back.isEmpty()) spawnAtLocation((ServerLevel) level(), back);
			break;
		}
		c.setChanged();
	}

	private boolean stuffed() {
		return bag.getItems().stream().filter(s -> !s.isEmpty()).count() >= bag.getContainerSize() - 2;
	}

	// ---------------------------------------------------------------- the farmer

	/** Nothing is sown into frozen ground. */
	private static boolean frozen(Level level, BlockPos p) {
		return dev.livingseasons.SeasonConfig.INSTANCE.noWinterFarming && level.dimension() == Level.OVERWORLD && SeasonClock.current.dormant(p.getY()) && Seasonal.is(level.getBiome(p).value());
	}

	private static boolean ripe(Level level, BlockPos p, BlockState s) {
		if (s.getBlock() instanceof CropBlock c) return c.isMaxAge(s);
		if (s.is(Blocks.NETHER_WART)) return s.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
		if (s.is(Blocks.SUGAR_CANE)) return level.getBlockState(p.below()).is(Blocks.SUGAR_CANE) && !level.getBlockState(p.below(2)).is(Blocks.SUGAR_CANE);
		if (!s.is(Blocks.MELON) && !s.is(Blocks.PUMPKIN)) return false;
		// One that grew here, not one somebody has built with.
		for (Direction d : Direction.Plane.HORIZONTAL) {
			BlockState stem = level.getBlockState(p.relative(d));
			if (stem.getBlock() instanceof AttachedStemBlock && stem.getValue(AttachedStemBlock.FACING) == d.getOpposite()) return true;
		}
		return false;
	}

	private static @Nullable CropBlock crop(ItemStack s) {
		return s.getItem() instanceof BlockItem b && b.getBlock() instanceof CropBlock c ? c : null;
	}

	private @Nullable Task farm(ServerLevel level, BlockEntity chest) {
		if (stuffed()) return store(level, chest);
		BlockPos ripe = null, bare = null;
		for (BlockPos p : BlockPos.betweenClosed(home.offset(-AROUND, -TALL, -AROUND), home.offset(AROUND, TALL, AROUND))) {
			if (!level.isLoaded(p)) continue;
			BlockState s = level.getBlockState(p);
			if (s.is(Blocks.FARMLAND)) {
				BlockPos up = p.above();
				if (level.getBlockState(up).isAir() && closer(up, bare) && !skipped(up) && !frozen(level, up)) bare = up.immutable();
			} else if (closer(p, ripe) && ripe(level, p, s) && !skipped(p)) ripe = p.immutable();
		}
		if (ripe != null) {
			BlockPos at = ripe;
			return go(at, () -> harvest(level, at));
		}
		if (bare != null) {
			if (count(bag, s -> crop(s) != null) > 0) {
				BlockPos at = bare;
				return go(at, () -> sow(level, at));
			}
			Container c = inside(level, chest);
			if (count(c, s -> crop(s) != null) > 0) {
				BlockPos at = bare;
				return go(chest.getBlockPos(), () -> {
					Container in = inside(level, chest);
					Item seed = in == null ? null : seedFor(level, at, in);
					if (seed != null) take(in, s -> s.is(seed), 16);
					lid(level, chest.getBlockPos());
				});
			}
		}
		if (!bag.isEmpty()) return store(level, chest);
		return idle(bare != null ? "no_seeds" : frozen(level, home) ? "winter" : "idle");
	}

	private boolean closer(BlockPos p, @Nullable BlockPos than) {
		return than == null || p.distToCenterSqr(position()) < than.distToCenterSqr(position());
	}

	/** The same as next to it, if there is any of that. */
	private static @Nullable Item seedFor(Level level, BlockPos at, Container from) {
		Item any = null;
		List<Block> near = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 0, 2))) near.add(level.getBlockState(p).getBlock());
		for (int i = 0; i < from.getContainerSize(); i++) {
			ItemStack s = from.getItem(i);
			CropBlock c = crop(s);
			if (c == null) continue;
			if (near.contains(c)) return s.getItem();
			if (any == null) any = s.getItem();
		}
		return any;
	}

	private void harvest(ServerLevel level, BlockPos at) {
		BlockState s = level.getBlockState(at);
		if (!ripe(level, at, s)) return;
		List<ItemStack> got = Block.getDrops(s, level, at, null, this, ItemStack.EMPTY);
		boolean again = false;
		if ((s.getBlock() instanceof CropBlock || s.is(Blocks.NETHER_WART)) && !frozen(level, at)) for (ItemStack d : got) {
			if (!(d.getItem() instanceof BlockItem b) || b.getBlock() != s.getBlock()) continue;
			d.shrink(1);
			again = true;
			break;
		}
		level.levelEvent(2001, at, Block.getId(s));
		level.setBlockAndUpdate(at, again ? s.getBlock().defaultBlockState() : Blocks.AIR.defaultBlockState());
		level.gameEvent(this, GameEvent.BLOCK_DESTROY, at);
		for (ItemStack d : got) {
			ItemStack left = bag.addItem(d);
			if (!left.isEmpty()) Block.popResource(level, at, left);
		}
	}

	private void sow(ServerLevel level, BlockPos at) {
		Item seed = seedFor(level, at, bag);
		if (seed == null || !level.getBlockState(at).isAir() || !level.getBlockState(at.below()).is(Blocks.FARMLAND)) return;
		BlockState s = ((BlockItem) seed).getBlock().defaultBlockState();
		if (!s.canSurvive(level, at)) {
			skip.put(at, level.getGameTime() + 200);
			return;
		}
		level.setBlockAndUpdate(at, s);
		take1(seed);
		level.playSound(null, at, SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, 1, 1);
		level.gameEvent(this, GameEvent.BLOCK_PLACE, at);
	}

	private void take1(Item what) {
		for (int i = 0; i < bag.getContainerSize(); i++) if (bag.getItem(i).is(what)) {
			bag.removeItem(i, 1);
			return;
		}
	}

	// ---------------------------------------------------------------- the breeder

	private @Nullable Task breed(ServerLevel level, BlockEntity chest) {
		Container c = inside(level, chest);
		Map<EntityType<?>, List<Animal>> herds = new HashMap<>();
		for (Animal a : level.getEntitiesOfClass(Animal.class, new AABB(home).inflate(AROUND, TALL, AROUND), Animal::isAlive)) herds.computeIfAbsent(a.getType(), t -> new ArrayList<>()).add(a);
		String why = herds.isEmpty() ? "no_animals" : "idle";
		for (List<Animal> herd : herds.values()) {
			if (!Breeding.farmed(herd.getFirst())) continue;
			if (herd.size() >= FULL_PEN) {
				why = "crowded";
				continue;
			}
			List<Animal> ready = herd.stream().filter(a -> a.getAge() == 0 && !skipped(a.blockPosition())).toList();
			boolean waiting = ready.stream().noneMatch(Animal::isInLove);
			List<Animal> hungry = ready.stream().filter(Animal::canFallInLove).toList();
			if (ready.size() < 2 || hungry.isEmpty()) continue;
			if (!Breeding.now(level, hungry.getFirst())) {
				why = "not_season";
				continue;
			}
			// One that is still waiting for its other half comes first.
			Animal one = waiting ? pair(hungry) : hungry.stream().filter(a -> ready.stream().anyMatch(b -> b.isInLove() && b.distanceToSqr(a) < 64)).findFirst().orElse(null);
			if (one == null) continue;
			Predicate<ItemStack> food = one::isFood;
			if (count(bag, food) > 0) {
				note = "working";
				return new Task(one.blockPosition(), one, () -> feed(level, one));
			}
			if (count(c, food) < (waiting ? 2 : 1)) {
				why = "no_feed";
				continue;
			}
			return go(chest.getBlockPos(), () -> {
				Container in = inside(level, chest);
				if (in != null) take(in, food, 2);
				lid(level, chest.getBlockPos());
			});
		}
		if (!bag.isEmpty()) return store(level, chest);
		return idle(why);
	}

	/** One that has another close enough to find it. */
	private static @Nullable Animal pair(List<Animal> all) {
		for (Animal a : all) for (Animal b : all) if (a != b && a.distanceToSqr(b) < 64) return a;
		return null;
	}

	private void feed(ServerLevel level, Animal a) {
		if (!a.isAlive() || a.isInLove() || a.getAge() != 0 || !Breeding.now(level, a)) return;
		for (int i = 0; i < bag.getContainerSize(); i++) {
			if (bag.getItem(i).isEmpty() || !a.isFood(bag.getItem(i))) continue;
			bag.removeItem(i, 1);
			a.setInLove(null);
			a.playSound(SoundEvents.GENERIC_EAT.value(), 0.6F, 1);
			return;
		}
	}

	// ---------------------------------------------------------------- the hunter

	/** Ticks between two trips. */
	private static final int TRIP = 3000;

	private @Nullable Task hunt(ServerLevel level, BlockEntity chest) {
		if (!bag.isEmpty()) return store(level, chest);
		if (!level.isBrightOutside()) return idle("night");
		if (level.getGameTime() < again) return idle("rests");
		// Out of the camp to where the animals are.
		double turn = random.nextDouble() * Math.PI * 2;
		int x = (int) Math.floor(home.getX() + Math.cos(turn) * 14), z = (int) Math.floor(home.getZ() + Math.sin(turn) * 14);
		BlockPos at = new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		return go(at, () -> {
			again = level.getGameTime() + TRIP;
			swing(InteractionHand.MAIN_HAND);
			playSound(SoundEvents.ARROW_SHOOT, 1, 1);
			// There is little to hunt in winter.
			boolean winter = dev.livingseasons.world.Winter.cold(level, home);
			if (winter && random.nextInt(3) == 0) return;
			bag.addItem(new ItemStack(Beasts.GAME_MEAT, winter ? 1 : 1 + random.nextInt(3)));
			if (random.nextInt(2) == 0) bag.addItem(new ItemStack(StoneAge.HIDE));
			if (random.nextInt(3) == 0) bag.addItem(new ItemStack(random.nextBoolean() ? Items.FEATHER : Items.BONE, 1 + random.nextInt(2)));
		});
	}

	// ---------------------------------------------------------------- the healer

	/** How many leaf bandages it keeps ready. */
	private static final int READY = 8;

	private @Nullable Task heal(ServerLevel level, BlockEntity chest) {
		if (level.getGameTime() >= again) {
			LivingEntity worst = null;
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(home).inflate(16, 6, 16), this::patient)) if (worst == null || e.getHealth() / e.getMaxHealth() < worst.getHealth() / worst.getMaxHealth()) worst = e;
			if (worst != null) {
				LivingEntity who = worst;
				note = "working";
				return new Task(who.blockPosition(), who, () -> {
					again = level.getGameTime() + 60;
					who.heal(4);
					Wounds.cure(who);
					level.sendParticles(ParticleTypes.HEART, who.getX(), who.getY() + who.getBbHeight(), who.getZ(), 4, 0.3, 0.2, 0.3, 0);
					playSound(SoundEvents.WOOL_PLACE, 1, 1.3F);
				});
			}
		}
		if (!bag.isEmpty()) return store(level, chest);
		Container c = inside(level, chest);
		if (count(c, s -> s.is(Wounds.LEAF_BANDAGE)) < READY && count(c, s -> s.is(StoneAge.PLANT_FIBER)) >= 2) return go(chest.getBlockPos(), () -> {
			Container in = inside(level, chest);
			if (count(in, s -> s.is(StoneAge.PLANT_FIBER)) < 2) return;
			use(in, StoneAge.PLANT_FIBER, 2);
			bag.addItem(new ItemStack(Wounds.LEAF_BANDAGE));
		});
		return idle("healthy");
	}

	private boolean patient(LivingEntity e) {
		if (!e.isAlive() || e.isSpectator() || e == this && e.getHealth() >= e.getMaxHealth()) return false;
		boolean ours = e instanceof Player || e instanceof Worker w && w.job() != Job.CAPTIVE || e instanceof Companion c && c.tame() || e instanceof TamableAnimal t && t.isTame() || e instanceof AbstractHorse h && h.isTamed();
		return ours && (e.getHealth() < e.getMaxHealth() || Wounds.any(e));
	}

	/** Uses up that many of it. */
	private static void use(Container c, Item what, int n) {
		for (int i = 0; i < c.getContainerSize() && n > 0; i++) if (c.getItem(i).is(what)) n -= c.removeItem(i, n).getCount();
		c.setChanged();
	}

	// ---------------------------------------------------------------- the crafter

	/** What it makes: out of these, one of each, so many of that. */
	private record Made(List<Item> from, Item to, int n) {
	}

	private static final List<Made> MAKES = List.of(new Made(List.of(Items.STICK, StoneAge.FLINT_SHARD, Items.FEATHER), Items.ARROW, 4), new Made(List.of(Items.STICK, Items.FLINT, Items.FEATHER), Items.ARROW, 4));

	private @Nullable Task craft(ServerLevel level, BlockEntity chest) {
		if (!bag.isEmpty()) return store(level, chest);
		if (level.getGameTime() < again) return idle("rests");
		Container c = inside(level, chest);
		if (count(c, ItemStack::isDamaged) > 0) return go(chest.getBlockPos(), () -> {
			again = level.getGameTime() + 100;
			Container in = inside(level, chest);
			for (int i = 0; in != null && i < in.getContainerSize(); i++) {
				ItemStack s = in.getItem(i);
				if (!s.isDamaged()) continue;
				s.setDamageValue(Math.max(0, s.getDamageValue() - Math.max(5, s.getMaxDamage() / 25)));
				in.setChanged();
				break;
			}
			swing(InteractionHand.MAIN_HAND);
			level.playSound(null, chest.getBlockPos(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.4F, 1.3F);
		});
		for (Made m : MAKES) if (m.from.stream().allMatch(i -> count(c, s -> s.is(i)) > 0) && count(c, s -> s.is(m.to)) < 64) return go(chest.getBlockPos(), () -> {
			again = level.getGameTime() + 200;
			Container in = inside(level, chest);
			if (in == null || !m.from.stream().allMatch(i -> count(in, s -> s.is(i)) > 0)) return;
			m.from.forEach(i -> use(in, i, 1));
			bag.addItem(new ItemStack(m.to, m.n));
			swing(InteractionHand.MAIN_HAND);
		});
		return idle("whole");
	}

	// ---------------------------------------------------------------- the beast tamer

	private @Nullable Task tend(ServerLevel level, BlockEntity chest) {
		Container c = inside(level, chest);
		String why = "no_beasts";
		if (level.getGameTime() >= again) for (Companion b : level.getEntitiesOfClass(Companion.class, new AABB(home).inflate(16, 6, 16), b -> b.isAlive() && b.tame())) {
			why = "idle";
			if (!b.wantsCare()) continue;
			if (count(bag, b::eats) > 0) {
				note = "working";
				return new Task(b.blockPosition(), b, () -> {
					again = level.getGameTime() + 200;
					for (int i = 0; i < bag.getContainerSize(); i++) if (b.eats(bag.getItem(i))) {
						bag.removeItem(i, 1);
						b.cared(level);
						return;
					}
				});
			}
			if (count(c, b::eats) == 0) {
				why = "no_beast_food";
				continue;
			}
			return go(chest.getBlockPos(), () -> {
				Container in = inside(level, chest);
				if (in != null) take(in, b::eats, 4);
				lid(level, chest.getBlockPos());
			});
		}
		else why = "rests";
		if (!bag.isEmpty() && !why.equals("rests")) return store(level, chest);
		return idle(why);
	}

	// ---------------------------------------------------------------- the cook

	private @Nullable Task cook(ServerLevel level, BlockEntity chest) {
		if (!(nearest(level, Worker::stove) instanceof StoveEntity stove)) return bag.isEmpty() ? idle("no_stove") : store(level, chest);
		if (!loading && !bag.isEmpty()) return store(level, chest);
		BlockPos at = stove.getBlockPos();
		if (loading) {
			if (bag.isEmpty()) loading = false;
			else return go(at, () -> {
				loading = false;
				if (stove.isRemoved()) return;
				for (int i = 0; i < bag.getContainerSize(); i++) bag.setItem(i, HopperBlockEntity.addItem(null, stove, bag.getItem(i), null));
				lid(level, at);
			});
		}
		// Somebody is at it.
		if (stove.isOpen()) return idle("idle");
		Container c = inside(level, chest);
		boolean cooks = stove.cooks(level);
		if (cooks && stove.burns()) {
			note = "cooking";
			return null;
		}
		if (!cooks && count(stove, s -> !s.isEmpty() && StoveEntity.fuel(s) == 0) > 0) return go(at, () -> {
			if (!stove.isRemoved()) take(stove, s -> StoveEntity.fuel(s) == 0, Integer.MAX_VALUE);
			lid(level, at);
		});
		Map<Item, Integer> list = cooks ? Map.of() : stove.shopping(level, c);
		if (!cooks && list.isEmpty()) return idle("no_food");
		Item fuel = stove.burns() ? null : fuel(c);
		if (fuel == null && !stove.burns()) return idle("no_fuel");
		return go(chest.getBlockPos(), () -> {
			Container in = inside(level, chest);
			if (in == null) return;
			list.forEach((what, n) -> take(in, s -> s.is(what), n));
			if (fuel != null) take(in, s -> s.is(fuel), Math.max(1, 8 / StoveEntity.fuel(new ItemStack(fuel))));
			loading = true;
			lid(level, chest.getBlockPos());
		});
	}

	private static @Nullable Item fuel(@Nullable Container c) {
		for (int i = 0; c != null && i < c.getContainerSize(); i++) if (StoveEntity.fuel(c.getItem(i)) > 0) return c.getItem(i).getItem();
		return null;
	}
}
