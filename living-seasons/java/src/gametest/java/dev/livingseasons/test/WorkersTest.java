package dev.livingseasons.test;

import dev.livingfurniture.block.ModBlocks;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.worker.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;

/** Hired villagers do their job in the running game, only for pay, and get over fences. */
public class WorkersTest {
	/** A stone floor of its own, far from the other tests, that the game keeps running. */
	private static BlockPos floor(ServerLevel level, int x) {
		BlockPos o = new BlockPos(x, 200, 6008);
		for (int cx = -2; cx <= 2; cx++) for (int cz = -2; cz <= 2; cz++) level.setChunkForced((x >> 4) + cx, (6008 >> 4) + cz, true);
		for (BlockPos p : BlockPos.betweenClosed(o.offset(-9, -1, -9), o.offset(9, -1, 9))) level.setBlockAndUpdate(p, Blocks.GRASS_BLOCK.defaultBlockState());
		return o;
	}

	private static Worker hire(ServerLevel level, BlockPos at, Job job, int paid) {
		Worker w = Workers.WORKER.create(level, EntitySpawnReason.COMMAND);
		w.hire(job, at, paid);
		w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		level.addFreshEntity(w);
		return w;
	}

	private static Container chest(ServerLevel level, BlockPos at, ItemStack... in) {
		level.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState());
		Container c = (Container) level.getBlockEntity(at);
		for (int i = 0; i < in.length; i++) c.setItem(i, in[i]);
		return c;
	}

	private static int count(Container c, Item what) {
		int n = 0;
		for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(what)) n += c.getItem(i).getCount();
		return n;
	}

	private static void fence(ServerLevel level, BlockPos from, BlockPos to) {
		for (BlockPos p : BlockPos.betweenClosed(from, to)) if (p.getX() == from.getX() || p.getX() == to.getX() || p.getZ() == from.getZ() || p.getZ() == to.getZ()) level.setBlockAndUpdate(p, Blocks.OAK_FENCE.defaultBlockState());
	}

	@GameTest(maxTicks = 4000)
	public void theFarmer(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos o = floor(level, 6008);
		// Behind a fence without a gate: six ripe, three bare.
		fence(level, o.offset(2, 0, 2), o.offset(6, 0, 6));
		for (int x = 3; x <= 5; x++) for (int z = 3; z <= 5; z++) {
			level.setBlockAndUpdate(o.offset(x, -1, z), Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7));
			if (z < 5) level.setBlockAndUpdate(o.offset(x, 0, z), ((CropBlock) Blocks.WHEAT).getStateForAge(7));
		}
		level.setBlockAndUpdate(o.offset(4, -1, 6), Blocks.WATER.defaultBlockState());
		Container c = chest(level, o.offset(-3, 0, 0), new ItemStack(Items.WHEAT_SEEDS, 2), new ItemStack(Items.CARROT, 5));
		Worker w = hire(level, o, Job.FARMER, 0);
		helper.runAfterDelay(200, () -> {
			if (count(c, Items.WHEAT) != 0 || count(c, Items.CARROT) != 5) helper.fail(Component.literal("works without pay"));
			w.hire(Job.FARMER, o, 20 * Worker.DAY);
		});
		helper.succeedWhen(() -> {
			int grows = 0;
			String ground = "";
			for (int x = 3; x <= 5; x++) for (int z = 3; z <= 5; z++) {
				if (level.getBlockState(o.offset(x, 0, z)).getBlock() instanceof CropBlock) grows++;
				else ground += level.getBlockState(o.offset(x, -1, z)) + " under " + level.getBlockState(o.offset(x, 0, z)) + ", ";
			}
			String seen = grows + " of 9 planted, " + count(c, Items.WHEAT) + " wheat, " + count(c, Items.WHEAT_SEEDS) + " seeds, " + w.note() + " at " + w.position() + " bag " + w.bag() + ground + "water " + level.getBlockState(o.offset(4, -1, 6));
			helper.assertTrue(grows == 9 && count(c, Items.WHEAT) == 6 && w.bag().isEmpty() && w.isAlive() && helper.getTick() > 200, Component.literal(seen));
			System.out.println("[claim ok]   the farmer harvests, sows and stores  (" + seen + ", " + helper.getTick() + " ticks)");
		});
	}

	@GameTest(maxTicks = 4000)
	public void theBreeder(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos o = floor(level, 6208);
		fence(level, o.offset(2, 0, 2), o.offset(6, 0, 6));
		for (int i = 0; i < 2; i++) {
			Chicken a = EntityType.CHICKEN.create(level, EntitySpawnReason.COMMAND);
			a.snapTo(o.getX() + 4 + i, o.getY(), o.getZ() + 4.5, 0, 0);
			level.addFreshEntity(a);
		}
		Container c = chest(level, o.offset(-3, 0, 0), new ItemStack(Items.WHEAT_SEEDS, 10));
		Worker w = hire(level, o, Job.BREEDER, 20 * Worker.DAY);
		helper.succeedWhen(() -> {
			var all = level.getEntitiesOfClass(Chicken.class, new AABB(o).inflate(12));
			String seen = all.size() + " chickens, " + count(c, Items.WHEAT_SEEDS) + " seeds, " + w.note() + ", month " + SeasonClock.current.month();
			helper.assertTrue(all.stream().anyMatch(Chicken::isBaby) && count(c, Items.WHEAT_SEEDS) + count(w.bag(), Items.WHEAT_SEEDS) == 8, Component.literal(seen));
			System.out.println("[claim ok]   the breeder gets a chick  (" + seen + ", " + helper.getTick() + " ticks)");
		});
	}

	@GameTest(maxTicks = 6000)
	public void theCook(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos o = floor(level, 6408);
		Container c = chest(level, o.offset(-3, 0, 0), new ItemStack(Items.EGG, 4), new ItemStack(Items.PORKCHOP, 2), new ItemStack(Items.COD, 3), new ItemStack(Items.COAL, 4));
		level.setBlockAndUpdate(o.offset(4, 0, 0), ModBlocks.STOVE.defaultBlockState());
		Worker w = hire(level, o, Job.COOK, 20 * Worker.DAY);
		Item dish = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("living_furniture:bacon_and_eggs"));
		helper.succeedWhen(() -> {
			String seen = "" + count(c, dish) + " dishes, " + count(c, Items.COOKED_COD) + " cod, " + count(c, Items.COAL) + " coal, " + w.note() + " bag " + w.bag();
			helper.assertTrue(count(c, dish) == 2 && count(c, Items.COOKED_COD) == 3 && count(c, Items.EGG) == 0, Component.literal(seen));
			System.out.println("[claim ok]   the cook makes bacon and eggs, then the fish  (" + seen + ", " + helper.getTick() + " ticks)");
		});
	}

	@GameTest
	public void theDeal(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos o = helper.absolutePos(new BlockPos(2, 2, 2));
		var player = helper.makeMockPlayer(GameType.SURVIVAL);
		Worker w = hire(level, o, Job.COOK, 0);
		int[] days = {0};
		var pays = java.util.Map.of(Items.GOLD_INGOT, 1, Items.EMERALD, 2, Items.DIAMOND, 5);
		pays.forEach((item, n) -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 3));
			w.interact(player, InteractionHand.MAIN_HAND);
			days[0] += n;
			helper.assertTrue(w.paid() == days[0] * Worker.DAY && player.getMainHandItem().getCount() == 2, Component.literal(item + " " + w.paid()));
		});
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.setShiftKeyDown(true);
		w.interact(player, InteractionHand.MAIN_HAND);
		ItemStack egg = player.getMainHandItem();
		helper.assertTrue(w.isRemoved() && egg.is(Workers.EGGS.get(Job.COOK)) && egg.toString() != null, Component.literal("egg back " + egg));
		var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(o), net.minecraft.core.Direction.UP, o.below(), false);
		egg.useOn(new net.minecraft.world.item.context.UseOnContext(level, player, InteractionHand.MAIN_HAND, egg, hit));
		var again = level.getEntitiesOfClass(Worker.class, new AABB(o).inflate(3));
		helper.assertTrue(again.size() == 1 && again.getFirst().paid() == 8 * Worker.DAY && again.getFirst().job() == Job.COOK && egg.isEmpty(), Component.literal("again " + again));
		again.getFirst().discard();
		Villager v = EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), Job.BREEDER.sells));
		Workers.offer(v);
		Workers.offer(v);
		helper.assertTrue(v.getOffers().stream().filter(x -> x.getResult().is(Workers.EGGS.get(Job.BREEDER)) && x.getCostA().is(Items.EMERALD) && x.getCostA().getCount() == 16).count() == 1, Component.literal("one offer"));
		System.out.println("[claim ok]   gold 1 day, emerald 2, diamond 5; the egg keeps the pay; a shepherd sells one");
		helper.succeed();
	}
}
