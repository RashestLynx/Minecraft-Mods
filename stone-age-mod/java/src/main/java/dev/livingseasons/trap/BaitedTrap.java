package dev.livingseasons.trap;

import com.mojang.serialization.MapCodec;
import dev.livingdeer.LivingDeer;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.beast.Beasts;
import dev.livingseasons.beast.Bola;
import dev.livingseasons.beast.Giant;
import dev.livingseasons.care.Wounds;
import dev.livingseasons.feral.TrapBlock;
import dev.livingseasons.worker.Worker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/** Catches whoever steps in. With bait, and nobody around, an animal comes by itself after a while. */
public abstract class BaitedTrap extends TrapBlock {
	public static final BooleanProperty SET = BooleanProperty.create("set");
	public static final int NONE = 0, GREENS = 1, MEAT = 2;
	public static final IntegerProperty BAIT = IntegerProperty.create("bait", NONE, MEAT);
	/** How near people keep animals away, and one of how many looks at the bait brings one. */
	public static final int SHY = 16, CHANCE = 5;
	/** Ticks that a catch is held, and big ones and people in iron jaws. */
	public static final int KEEPS = 12000, BIG = 300, PEOPLE = 80;

	/** How often it is seen to that they stay. */
	private static final int KEEP = 3;

	private static final Set<Item> PLANTS = Set.of(Items.CARROT, Items.APPLE, Items.POTATO, Items.BEETROOT, Items.WHEAT, Items.WHEAT_SEEDS, Items.SWEET_BERRIES, Items.GLOW_BERRIES, Items.MELON_SLICE, Items.DANDELION);
	private static final Set<Item> RAW = Set.of(Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT, Items.COD, Items.SALMON, LivingDeer.VENISON, Beasts.GAME_MEAT);
	private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, LivingSeasons.id("natural_ground"));

	protected BaitedTrap(Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(SET, true).setValue(BAIT, NONE));
	}

	/** Tame animals and those who work for you know where the traps are. */
	public static boolean ours(Entity who) {
		return who instanceof Worker || who instanceof OwnableEntity o && o.getOwnerReference() != null;
	}

	/** Rabbits, hens, foxes and the like. */
	public static boolean small(Entity who) {
		return !(who instanceof Player) && who.getBbWidth() < 0.75F && who.getBbHeight() < 0.75F;
	}

	public static int baitOf(ItemStack item) {
		return PLANTS.contains(item.getItem()) ? GREENS : RAW.contains(item.getItem()) ? MEAT : NONE;
	}

	protected boolean likes(int bait) {
		return true;
	}

	protected abstract boolean holds(LivingEntity who);

	/** What it does to the one in it. */
	protected abstract void spring(ServerLevel level, BlockPos pos, BlockState s, LivingEntity who, boolean lured);

	/** What the bait brings here. */
	protected abstract @Nullable EntityType<? extends Mob> comes(ServerLevel level, BlockPos pos, int bait);

	protected void lure(ServerLevel level, BlockPos pos, BlockState s) {
		EntityType<? extends Mob> kind = comes(level, pos, s.getValue(BAIT));
		Mob m = kind == null ? null : kind.create(level, EntitySpawnReason.NATURAL);
		if (m == null) return;
		m.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
		m.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
		m.setPersistenceRequired();
		if (level.addFreshEntity(m)) spring(level, pos, s, m, true);
	}

	protected void hold(ServerLevel level, BlockPos pos, LivingEntity who, int ticks) {
		level.scheduleTick(pos, this, KEEP);
		who.addEffect(new MobEffectInstance(Bola.TANGLED, ticks, 0, false, false, true));
		who.setDeltaMovement(0, Math.min(0, who.getDeltaMovement().y), 0);
	}

	/** A hop would carry a rabbit out of it, so whoever is caught is put back. */
	@Override
	protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
		if (s.getValue(SET)) return;
		boolean any = false;
		for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(0.7, 0.3, 0.7), e -> e.isAlive() && e.hasEffect(Bola.TANGLED))) {
			any = true;
			double x = pos.getX() + 0.5, z = pos.getZ() + 0.5;
			if (Math.abs(m.getX() - x) > 0.25 || Math.abs(m.getZ() - z) > 0.25) m.teleportTo(x, m.getY(), z);
			m.setDeltaMovement(0, Math.min(0, m.getDeltaMovement().y), 0);
		}
		if (any) level.scheduleTick(pos, this, KEEP);
	}

	private static @Nullable LivingEntity caught(Level level, BlockPos pos) {
		return level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), e -> e.isAlive() && e.hasEffect(Bola.TANGLED)).stream().findFirst().orElse(null);
	}

	@Override
	protected void entityInside(BlockState s, Level level, BlockPos pos, Entity who, InsideBlockEffectApplier effects, boolean whole) {
		if (!(level instanceof ServerLevel server) || !catches(who) || ours(who) || !(who instanceof LivingEntity l) || !holds(l)) return;
		BlockState now = level.getBlockState(pos);
		if (now.is(this) && now.getValue(SET) && !l.hasEffect(Bola.TANGLED)) spring(server, pos, now, l, false);
	}

	/** Whether an animal would dare to come here. */
	public boolean waits(ServerLevel level, BlockPos pos, BlockState s) {
		return s.getValue(SET) && s.getValue(BAIT) != NONE && level.getBlockState(pos.below()).is(GROUND) && level.getFluidState(pos).isEmpty()
			&& level.getGameRules().get(GameRules.SPAWN_MOBS) && !level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, SHY);
	}

	@Override
	protected void randomTick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
		if (random.nextInt(CHANCE) == 0 && waits(level, pos, s)) lure(level, pos, s);
	}

	private static void say(Player p, String key) {
		p.displayClientMessage(Component.translatable("living_seasons.trap." + key), true);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack item, BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
		int bait = baitOf(item);
		if (bait == NONE || !s.getValue(SET) || s.getValue(BAIT) != NONE) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		if (!likes(bait)) say(p, "wrong");
		else {
			level.setBlockAndUpdate(pos, s.setValue(BAIT, bait));
			level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1, 0.8F);
			item.consume(1, p);
			say(p, "baited");
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		if (s.getValue(SET)) say(p, s.getValue(BAIT) != NONE ? "baited" : likes(MEAT) ? "any" : "greens");
		else if (caught(level, pos) != null) say(p, "full");
		else again(server, pos, s);
		return InteractionResult.SUCCESS;
	}

	protected void again(ServerLevel level, BlockPos pos, BlockState s) {
		level.setBlockAndUpdate(pos, s.setValue(SET, true).setValue(BAIT, NONE));
		level.playSound(null, pos, SoundEvents.TRIPWIRE_ATTACH, SoundSource.BLOCKS, 1, 0.8F);
	}

	/** Who breaks the trap lets go of what is in it. */
	@Override
	protected void affectNeighborsAfterRemoval(BlockState s, ServerLevel level, BlockPos pos, boolean moved) {
		super.affectNeighborsAfterRemoval(s, level, pos, moved);
		if (s.getValue(SET) || level.getBlockState(pos).is(this)) return;
		LivingEntity in = caught(level, pos);
		if (in != null) in.removeEffect(Bola.TANGLED);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
		b.add(SET, BAIT);
	}

	private static @Nullable EntityType<? extends Mob> grazer(ServerLevel level, BlockPos pos) {
		var biome = level.getBiome(pos);
		return biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) ? LivingDeer.DEER : EntityType.PIG;
	}

	/** A loop of cord. It holds small animals and does them no harm. */
	public static class RabbitSnare extends BaitedTrap {
		private static final VoxelShape SHAPE = Block.box(2, 0, 6, 14, 11, 10);

		public RabbitSnare(Properties props) {
			super(props);
		}

		@Override
		protected MapCodec<? extends Block> codec() {
			return simpleCodec(RabbitSnare::new);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return SHAPE;
		}

		@Override
		protected boolean likes(int bait) {
			return bait == GREENS;
		}

		@Override
		protected boolean holds(LivingEntity who) {
			return small(who);
		}

		@Override
		protected void spring(ServerLevel level, BlockPos pos, BlockState s, LivingEntity who, boolean lured) {
			hold(level, pos, who, KEEPS);
			level.setBlockAndUpdate(pos, s.setValue(SET, false).setValue(BAIT, NONE));
			level.playSound(null, pos, SoundEvents.LEAD_TIED, SoundSource.BLOCKS, 1, 1);
		}

		@Override
		protected EntityType<? extends Mob> comes(ServerLevel level, BlockPos pos, int bait) {
			return level.getRandom().nextInt(5) == 0 ? EntityType.CHICKEN : EntityType.RABBIT;
		}
	}

	/** A heavy stone on a thin stick. */
	public static class Deadfall extends BaitedTrap {
		public static final BooleanProperty FULL = BooleanProperty.create("full");
		public static final float CRUSHES = 14, PINCHES = 7;
		private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 11, 15);

		public Deadfall(Properties props) {
			super(props);
			registerDefaultState(defaultBlockState().setValue(FULL, false));
		}

		@Override
		protected MapCodec<? extends Block> codec() {
			return simpleCodec(Deadfall::new);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return SHAPE;
		}

		@Override
		protected boolean holds(LivingEntity who) {
			return who.getBbWidth() < 1.2F;
		}

		@Override
		protected void spring(ServerLevel level, BlockPos pos, BlockState s, LivingEntity who, boolean lured) {
			drop(level, pos, s, false);
			who.hurtServer(level, level.damageSources().generic(), who instanceof Player ? PINCHES : CRUSHES);
		}

		private static void drop(ServerLevel level, BlockPos pos, BlockState s, boolean full) {
			// What was baited with greens keeps that for the loot.
			level.setBlockAndUpdate(pos, s.setValue(SET, false).setValue(FULL, full).setValue(BAIT, full ? s.getValue(BAIT) : NONE));
			level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4F, 0.6F);
		}

		/** What it kills while nobody is there waits under the stone. */
		@Override
		protected void lure(ServerLevel level, BlockPos pos, BlockState s) {
			drop(level, pos, s, true);
		}

		@Override
		protected @Nullable EntityType<? extends Mob> comes(ServerLevel level, BlockPos pos, int bait) {
			return null;
		}

		@Override
		protected void again(ServerLevel level, BlockPos pos, BlockState s) {
			if (s.getValue(FULL)) {
				loot(level, pos, s);
				level.setBlockAndUpdate(pos, s.setValue(FULL, false).setValue(BAIT, NONE));
				level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6F, 0.8F);
			} else super.again(level, pos, s);
		}

		private static void loot(ServerLevel level, BlockPos pos, BlockState s) {
			RandomSource r = level.getRandom();
			boolean meat = s.getValue(BAIT) == MEAT;
			popResource(level, pos, new ItemStack(meat ? Beasts.GAME_MEAT : Items.RABBIT, 1 + r.nextInt(2)));
			if (r.nextBoolean()) popResource(level, pos, new ItemStack(meat ? Beasts.FANG : Items.RABBIT_HIDE));
		}

		@Override
		protected void affectNeighborsAfterRemoval(BlockState s, ServerLevel level, BlockPos pos, boolean moved) {
			super.affectNeighborsAfterRemoval(s, level, pos, moved);
			if (s.getValue(FULL) && !level.getBlockState(pos).is(this)) loot(level, pos, s);
		}

		@Override
		protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
			super.createBlockStateDefinition(b);
			b.add(FULL);
		}
	}

	/** Iron jaws. They bite, and even a bear does not get out of them soon. */
	public static class BearTrap extends BaitedTrap {
		public static final float BITES = 8, PEOPLE_BITES = 6;
		private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 4, 16);

		public BearTrap(Properties props) {
			super(props);
		}

		@Override
		protected MapCodec<? extends Block> codec() {
			return simpleCodec(BearTrap::new);
		}

		@Override
		protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
			return SHAPE;
		}

		@Override
		protected boolean holds(LivingEntity who) {
			return true;
		}

		@Override
		protected void spring(ServerLevel level, BlockPos pos, BlockState s, LivingEntity who, boolean lured) {
			level.setBlockAndUpdate(pos, s.setValue(SET, false).setValue(BAIT, NONE));
			level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1, 0.6F);
			// Before the bite, or it would run from it.
			if (!(who instanceof Giant)) hold(level, pos, who, lured ? KEEPS : who instanceof Player ? PEOPLE : who.getMaxHealth() >= 50 ? BIG : KEEPS / 10);
			who.hurtServer(level, level.damageSources().generic(), who instanceof Player ? PEOPLE_BITES : BITES);
			if (who instanceof ServerPlayer p && p.isAlive() && SeasonConfig.INSTANCE.wounds) Wounds.hurt(p, Wounds.BLEEDING);
		}

		@Override
		protected @Nullable EntityType<? extends Mob> comes(ServerLevel level, BlockPos pos, int bait) {
			if (bait == GREENS) return grazer(level, pos);
			for (int i = 0; i < 6; i++) {
				var kind = Beasts.pick(level.getBiome(pos), false, Beasts.night(level), SeasonConfig.INSTANCE, level.getRandom());
				if (kind != null && kind != Beasts.MAMMOTH && kind != Beasts.NIGHT_STALKER) return kind;
			}
			return EntityType.WOLF;
		}
	}
}
