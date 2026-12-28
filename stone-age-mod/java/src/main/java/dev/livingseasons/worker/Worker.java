package dev.livingseasons.worker;

import dev.livingfurniture.block.StorageEntity;
import dev.livingfurniture.block.StoveEntity;
import dev.livingfurniture.block.TrashCanBlock;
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
import net.minecraft.world.entity.EquipmentSlot;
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
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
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
		goalSelector.addGoal(1, new PanicGoal(this, 0.8));
		goalSelector.addGoal(1, new AvoidEntityGoal<>(this, Zombie.class, 8, 0.6, 0.7));
		goalSelector.addGoal(2, new OpenDoorGoal(this, true));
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
	public static int worth(ItemStack s) {
		return s.is(Items.GOLD_INGOT) ? DAY : s.is(Items.EMERALD) ? 2 * DAY : s.is(Items.DIAMOND) ? 5 * DAY : 0;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		ItemStack held = player.getItemInHand(hand);
		if (held.is(Items.LEAD) || held.is(Items.NAME_TAG)) return InteractionResult.PASS;
		if (level().isClientSide()) return InteractionResult.SUCCESS;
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
		if (has <= 0) tell(p, "unpaid");
		else p.displayClientMessage(Component.translatable("living_seasons.worker.status", days(has), Component.translatable("living_seasons.worker." + note)), false);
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
		return false;
	}

	/** Pay that lies among its work goes up to the rest, and what is no pay down to where it can work with it. */
	private void tidy() {
		if (!loading) shift(pocket, bag, false);
		shift(bag, pocket, true);
	}

	private static void shift(SimpleContainer from, SimpleContainer to, boolean pay) {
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
		if (paid <= 0 && !payday() || --paid > 0 || payday()) return;
		for (ServerPlayer p : level.players()) if (p.distanceToSqr(this) < 48 * 48) p.displayClientMessage(Component.translatable("living_seasons.worker.over", getDisplayName()), false);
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
		spawnAtLocation(level, WorkerEgg.of(job(), paid));
	}

	@Override
	public ItemStack getPickResult() {
		return WorkerEgg.of(job(), 0);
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
		bag.storeAsItemList(out.list("bag", ItemStack.CODEC));
		pocket.storeAsItemList(out.list("pay", ItemStack.CODEC));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		hire(Job.of(in.getStringOr("job", "farmer")), BlockPos.of(in.getLongOr("work", blockPosition().asLong())), in.getIntOr("paid", 0));
		loading = in.getBooleanOr("loading", false);
		bag.fromItemList(in.listOrEmpty("bag", ItemStack.CODEC));
		pocket.fromItemList(in.listOrEmpty("pay", ItemStack.CODEC));
	}

	// ---------------------------------------------------------------- work

	/** Somewhere to go and what to do there. */
	private record Task(BlockPos at, @Nullable Animal who, Runnable act) {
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
		BlockEntity chest = nearest(level, Worker::holds);
		if (chest == null) return idle("no_chest");
		return switch (job()) {
			case FARMER -> farm(level, chest);
			case BREEDER -> breed(level, chest);
			case COOK -> cook(level, chest);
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

	private @Nullable BlockEntity nearest(ServerLevel level, Predicate<BlockEntity> kind) {
		List<BlockEntity> all = new ArrayList<>();
		for (int x = home.getX() - NEAR >> 4; x <= home.getX() + NEAR >> 4; x++) for (int z = home.getZ() - NEAR >> 4; z <= home.getZ() + NEAR >> 4; z++) {
			var chunk = level.getChunkSource().getChunkNow(x, z);
			if (chunk != null) for (BlockEntity e : chunk.getBlockEntities().values()) if (kind.test(e) && !e.isRemoved() && e.getBlockPos().closerThan(home, NEAR + 1) && !skipped(e.getBlockPos())) all.add(e);
		}
		return all.stream().min(Comparator.comparingDouble(e -> e.getBlockPos().distSqr(home))).orElse(null);
	}

	/** Both halves of a large chest, also when a cat sits on it. */
	private static @Nullable Container inside(Level level, BlockEntity e) {
		if (e.isRemoved()) return null;
		BlockState s = e.getBlockState();
		return s.getBlock() instanceof ChestBlock c ? ChestBlock.getContainer(c, s, level, e.getBlockPos(), true) : e instanceof Container c ? c : null;
	}

	/** Puts away everything in the bag. */
	private @Nullable Task store(ServerLevel level, BlockEntity chest) {
		Container c = inside(level, chest);
		if (c == null) return idle("no_chest");
		boolean room = false;
		for (ItemStack mine : bag.getItems()) for (int i = 0; i < c.getContainerSize() && !room && !mine.isEmpty(); i++) {
			ItemStack there = c.getItem(i);
			room = there.isEmpty() || ItemStack.isSameItemSameComponents(there, mine) && there.getCount() < there.getMaxStackSize();
		}
		if (!room) return idle("full");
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
