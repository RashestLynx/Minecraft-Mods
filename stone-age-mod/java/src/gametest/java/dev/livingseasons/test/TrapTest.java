package dev.livingseasons.test;

import dev.livingseasons.beast.Beasts;
import dev.livingseasons.beast.Bola;
import dev.livingseasons.trap.AnimalTraps;
import dev.livingseasons.trap.BaitedTrap;
import dev.livingseasons.trap.PitCover;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Traps for animals: who they catch and who not, bait, and what lies in them afterwards. */
public class TrapTest {
	private static final BlockPos AT = new BlockPos(3, 2, 3);

	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static void floor(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
	}

	private static boolean set(GameTestHelper h) {
		return h.getBlockState(AT).getValue(BaitedTrap.SET);
	}

	/** The way the game does it: the thing in the hand first, then the hand alone. */
	private static void use(GameTestHelper h, Player p, ItemStack with) {
		p.setItemInHand(InteractionHand.MAIN_HAND, with);
		BlockPos a = h.absolutePos(AT);
		var hit = new BlockHitResult(Vec3.atCenterOf(a), Direction.UP, a, false);
		BlockState s = h.getBlockState(AT);
		if (s.useItemOn(with, h.getLevel(), p, InteractionHand.MAIN_HAND, hit) instanceof InteractionResult.TryEmptyHandInteraction) s.useWithoutItem(h.getLevel(), p, hit);
	}

	private static int lies(GameTestHelper h, net.minecraft.world.item.Item item) {
		return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(AT)).inflate(3), e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum();
	}

	@GameTest(maxTicks = 400)
	public void aRabbitSnareHoldsTheSmall(GameTestHelper h) {
		floor(h);
		h.setBlock(AT, AnimalTraps.RABBIT_SNARE);
		LivingEntity cow = h.spawnWithNoFreeWill(EntityType.COW, AT);
		h.runAfterDelay(10, () -> {
			check(h, set(h) && !cow.hasEffect(Bola.TANGLED), "a cow walks through");
			cow.discard();
			LivingEntity rabbit = h.spawn(EntityType.RABBIT, AT);
			h.runAfterDelay(300, () -> {
				check(h, !set(h) && rabbit.hasEffect(Bola.TANGLED) && rabbit.getHealth() == rabbit.getMaxHealth(), "a rabbit is held, not hurt");
				check(h, rabbit.blockPosition().equals(h.absolutePos(AT)), "it stays where it is");
				Player p = h.makeMockPlayer(GameType.SURVIVAL);
				use(h, p, ItemStack.EMPTY);
				check(h, !set(h), "it cannot be set with something in it");
				h.setBlock(AT, Blocks.AIR);
				check(h, !rabbit.hasEffect(Bola.TANGLED), "who takes the trap away lets go of it");
				h.setBlock(AT, AnimalTraps.RABBIT_SNARE.defaultBlockState().setValue(BaitedTrap.SET, false));
				rabbit.discard();
				use(h, p, ItemStack.EMPTY);
				check(h, set(h), "a touch sets it again");
				h.succeed();
			});
		});
	}

	@GameTest(maxTicks = 100)
	public void aDeadfallCrushes(GameTestHelper h) {
		floor(h);
		h.setBlock(AT, AnimalTraps.DEADFALL);
		LivingEntity bear = h.spawnWithNoFreeWill(Beasts.CAVE_BEAR, AT);
		h.runAfterDelay(10, () -> {
			check(h, set(h), "a bear is too big for it");
			bear.discard();
			LivingEntity pig = h.spawnWithNoFreeWill(EntityType.PIG, AT);
			h.runAfterDelay(10, () -> {
				check(h, !set(h) && pig.isDeadOrDying(), "a pig is not");
				h.succeed();
			});
		});
	}

	@GameTest(maxTicks = 60)
	public void aBearTrapBites(GameTestHelper h) {
		floor(h);
		h.setBlock(AT, AnimalTraps.BEAR_TRAP);
		LivingEntity bear = h.spawnWithNoFreeWill(Beasts.CAVE_BEAR, AT);
		h.runAfterDelay(10, () -> {
			check(h, !set(h) && bear.hasEffect(Bola.TANGLED) && bear.getHealth() == bear.getMaxHealth() - BaitedTrap.BearTrap.BITES, "it bites and holds: " + bear.getHealth());
			h.succeed();
		});
	}

	@GameTest(maxTicks = 60)
	public void yoursKnowTheTraps(GameTestHelper h) {
		floor(h);
		h.setBlock(AT, AnimalTraps.BEAR_TRAP);
		Wolf dog = (Wolf) h.spawnWithNoFreeWill(EntityType.WOLF, AT);
		// Before its first tick.
		dog.tame(h.makeMockPlayer(GameType.SURVIVAL));
		h.runAfterDelay(10, () -> {
			check(h, set(h) && dog.getHealth() == dog.getMaxHealth(), "a tame wolf is safe");
			h.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void aPitGivesWay(GameTestHelper h) {
		floor(h);
		for (int x = 2; x < 5; x++) for (int z = 2; z < 5; z++) h.setBlock(x, 2, z, Blocks.DIRT);
		h.setBlock(3, 2, 3, AnimalTraps.PIT_COVER);
		h.setBlock(3, 2, 4, AnimalTraps.PIT_COVER);
		LivingEntity hen = h.spawnWithNoFreeWill(EntityType.CHICKEN, new BlockPos(3, 3, 3));
		h.runAfterDelay(20, () -> {
			check(h, h.getBlockState(AT).getBlock() instanceof PitCover && hen.getY() > h.absolutePos(AT).getY() + 0.9, "a hen is too light");
			hen.discard();
			LivingEntity cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(3, 3, 3));
			h.runAfterDelay(30, () -> {
				check(h, h.getBlockState(AT).isAir() && h.getBlockState(AT.south()).isAir(), "it gives way under a cow, all of it");
				check(h, cow.getY() < h.absolutePos(AT).getY() + 0.5, "and the cow falls in");
				h.succeed();
			});
		});
	}

	@GameTest(maxTicks = 60)
	public void baitBringsSomething(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Player p = h.makeMockPlayer(GameType.SURVIVAL);
		BlockPos a = h.absolutePos(AT);
		h.setBlock(AT, AnimalTraps.RABBIT_SNARE);
		ItemStack meat = new ItemStack(Items.BEEF, 2), carrots = new ItemStack(Items.CARROT, 2);
		use(h, p, meat);
		check(h, meat.getCount() == 2 && h.getBlockState(AT).getValue(BaitedTrap.BAIT) == BaitedTrap.NONE, "rabbits want no meat");
		check(h, !AnimalTraps.RABBIT_SNARE.waits(l, a, h.getBlockState(AT)), "nothing comes without bait");
		use(h, p, carrots);
		check(h, carrots.getCount() == 1 && h.getBlockState(AT).getValue(BaitedTrap.BAIT) == BaitedTrap.GREENS, "one carrot is bait");
		check(h, AnimalTraps.RABBIT_SNARE.waits(l, a, h.getBlockState(AT)), "now something may come");
		draw(h);
		LivingEntity in = l.getEntitiesOfClass(LivingEntity.class, new AABB(a), e -> !(e instanceof Player)).getFirst();
		check(h, in.hasEffect(Bola.TANGLED) && !set(h) && (in.getType() == EntityType.RABBIT || in.getType() == EntityType.CHICKEN), "a rabbit or a hen is in it: " + in);
		in.discard();
		h.setBlock(AT, AnimalTraps.BEAR_TRAP);
		use(h, p, meat);
		draw(h);
		in = l.getEntitiesOfClass(LivingEntity.class, new AABB(a), e -> !(e instanceof Player)).getFirst();
		check(h, in.hasEffect(Bola.TANGLED) && in.isAlive() && in.getHealth() < in.getMaxHealth(), "something that eats meat is in the jaws: " + in);
		in.discard();
		h.setBlock(AT, AnimalTraps.DEADFALL);
		use(h, p, meat);
		draw(h);
		check(h, h.getBlockState(AT).getValue(BaitedTrap.Deadfall.FULL), "something lies under the stone");
		use(h, p, ItemStack.EMPTY);
		check(h, lies(h, Beasts.GAME_MEAT) > 0 && !h.getBlockState(AT).getValue(BaitedTrap.Deadfall.FULL) && !set(h), "a touch takes it out");
		use(h, p, ItemStack.EMPTY);
		check(h, set(h), "and another one sets it again");
		h.succeed();
	}

	/** Looks at the bait until something has come. */
	private static void draw(GameTestHelper h) {
		for (int i = 0; i < 200 && set(h); i++) h.getBlockState(AT).randomTick(h.getLevel(), h.absolutePos(AT), h.getLevel().getRandom());
		check(h, !set(h), "something came");
	}

	@GameTest
	public void allAreCraftable(GameTestHelper h) {
		for (Block b : AnimalTraps.ALL)
			check(h, h.getLevel().getServer().getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, b.builtInRegistryHolder().key().identifier())).isPresent(), "there is a recipe for " + b);
		h.succeed();
	}
}
