package dev.livingseasons.test;

import dev.livingseasons.block.ChainLinkFence;
import dev.livingseasons.feral.Feral;
import dev.livingseasons.feral.Ferals;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.List;

/** The chain link fence. */
public class FenceTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	/** Puts it there the way a hand does, looking at what is around. */
	private static void place(GameTestHelper h, BlockPos p, Block b) {
		h.setBlock(p, Block.updateFromNeighbourShapes(b.defaultBlockState(), h.getLevel(), h.absolutePos(p)));
	}

	@GameTest
	public void itIsCraftedFromIronAndJoinsUp(GameTestHelper h) {
		ItemStack i = new ItemStack(Items.IRON_INGOT), n = new ItemStack(Items.IRON_NUGGET);
		CraftingInput in = CraftingInput.of(3, 2, List.of(i, n, i, i, n, i));
		ItemStack made = h.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, in, h.getLevel()).map(r -> r.value().assemble(in, h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
		check(h, made.is(ChainLinkFence.BLOCK.asItem()) && made.getCount() == 12, "iron makes twelve: " + made);
		BlockPos a = new BlockPos(2, 2, 2);
		place(h, a, ChainLinkFence.BLOCK);
		place(h, a.east(), ChainLinkFence.BLOCK);
		place(h, a.east(2), Blocks.OAK_FENCE);
		place(h, a.south(), Blocks.STONE);
		BlockState one = h.getBlockState(a), two = h.getBlockState(a.east()), oak = h.getBlockState(a.east(2));
		check(h, one.getValue(FenceBlock.EAST) && one.getValue(FenceBlock.SOUTH) && !one.getValue(FenceBlock.WEST) && !one.getValue(FenceBlock.NORTH), "it joins its own kind and a wall: " + one);
		check(h, two.getValue(FenceBlock.WEST) && two.getValue(FenceBlock.EAST) && oak.getValue(FenceBlock.WEST), "and a wooden fence, both ways: " + two + oak);
		check(h, one.getCollisionShape(h.getLevel(), h.absolutePos(a), CollisionContext.empty()).max(Direction.Axis.Y) == 1.5, "nothing jumps over it");
		check(h, one.is(BlockTags.FENCES) && one.is(BlockTags.MINEABLE_WITH_PICKAXE), "a lead can be tied to it, and a pickaxe breaks it fast");
		h.succeed();
	}

	private static ItemStack craft(GameTestHelper h, int w, int t, ItemStack... in) {
		return h.getLevel().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(w, t, List.of(in)), h.getLevel()).map(r -> r.value().assemble(CraftingInput.of(w, t, List.of(in)), h.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
	}

	@GameTest
	public void theGateAndTheWire(GameTestHelper h) {
		ItemStack i = new ItemStack(Items.IRON_INGOT), n = new ItemStack(Items.IRON_NUGGET), o = ItemStack.EMPTY;
		check(h, craft(h, 3, 2, n, i, n, n, i, n).is(ChainLinkFence.GATE.asItem()), "a gate can be made");
		ItemStack wire = craft(h, 3, 3, n, o, n, o, i, o, n, o, n);
		check(h, wire.is(ChainLinkFence.WIRE.asItem()) && wire.getCount() == 4, "four rolls of wire: " + wire);
		BlockPos a = new BlockPos(3, 2, 3);
		h.setBlock(a, ChainLinkFence.GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.SOUTH));
		place(h, a.east(), ChainLinkFence.BLOCK);
		place(h, a.south(), ChainLinkFence.BLOCK);
		check(h, h.getBlockState(a.east()).getValue(FenceBlock.WEST) && !h.getBlockState(a.south()).getValue(FenceBlock.NORTH), "the fence joins the gate at its posts only");
		h.useBlock(a);
		check(h, h.getBlockState(a).getValue(FenceGateBlock.OPEN) && h.getBlockState(a).getCollisionShape(h.getLevel(), h.absolutePos(a)).isEmpty(), "it opens by hand");
		h.useBlock(a);
		check(h, !h.getBlockState(a).getValue(FenceGateBlock.OPEN), "and shuts");
		BlockState w = ChainLinkFence.WIRE.defaultBlockState();
		check(h, w.canSurvive(h.getLevel(), h.absolutePos(a.east().above())), "wire goes on top of a fence");
		check(h, !w.canSurvive(h.getLevel(), h.absolutePos(a.above(3))), "but not in the air");
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void wireHurtsAndHolds(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 5; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
		h.setBlock(new BlockPos(2, 2, 2), ChainLinkFence.WIRE);
		Mob pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(2, 2, 2));
		h.succeedWhen(() -> check(h, pig.getHealth() <= pig.getMaxHealth() - 4, "it hurts again and again"));
	}

	@GameTest(maxTicks = 700)
	public void aChainLinkGateHoldsAsLongAsItsFence(GameTestHelper h) {
		siege(h, ChainLinkFence.GATE, EntityType.ZOMBIE, 1, true, 190, 450);
	}

	/** Somebody behind a ring of this, and one who wants to get in. Gives the ticks until there is a hole, or -1. */
	private static void siege(GameTestHelper h, Block fence, EntityType<? extends Mob> type, int many, boolean griefing, int least, int most) {
		ServerLevel l = h.getLevel();
		// With a roof, for zombies burn in the sun.
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) for (int y : new int[]{1, 5}) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
		List<BlockPos> ring = new ArrayList<>();
		// A wall all around, so that there is one way only: through the fence.
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) for (int y = 2; y < 5; y++) if (x == 0 || z == 0 || x == 7 || z == 7) h.setBlock(new BlockPos(x, y, z), Blocks.GLASS);
		for (int x = 1; x < 7; x++) {
			place(h, new BlockPos(x, 2, 4), fence);
			ring.add(new BlockPos(x, 2, 4));
		}
		Mob prey = h.spawnWithNoFreeWill(EntityType.IRON_GOLEM, new BlockPos(3, 2, 6));
		prey.setInvulnerable(true);
		for (int k = 0; k < many; k++) {
			Mob m = h.spawn(type, new BlockPos(3 + k, 2, 2));
			m.setPersistenceRequired();
			m.setTarget(prey);
			h.onEachTick(() -> { if (m.isAlive() && m.getTarget() != prey) m.setTarget(prey); });
		}
		long from = l.getGameTime();
		h.onEachTick(() -> {
			long t = l.getGameTime() - from;
			boolean hole = ring.stream().anyMatch(p -> !h.getBlockState(p).is(fence));
			if (hole) {
				System.out.println("[fence] " + many + " " + EntityType.getKey(type).getPath() + " through " + fence + " in " + t);
				check(h, griefing && t >= least && t <= most, "they need long enough: " + t);
				h.succeed();
			} else if (t > most) {
				if (griefing) check(h, false, "they get through " + fence);
				else h.succeed();
			}
		});
	}

	@GameTest(maxTicks = 700)
	public void aZombieBreaksWood(GameTestHelper h) {
		siege(h, Blocks.OAK_FENCE, EntityType.ZOMBIE, 1, true, 95, 300);
	}

	@GameTest(maxTicks = 700)
	public void aFeralBreaksChainLink(GameTestHelper h) {
		siege(h, ChainLinkFence.BLOCK, Ferals.FOLK.get(Feral.Kind.BRAWLER), 1, true, 190, 450);
	}

	@GameTest(maxTicks = 1100)
	public void aPalisadeHoldsLongest(GameTestHelper h) {
		siege(h, Ferals.PALISADE, EntityType.HUSK, 1, true, 290, 1000);
	}

	@GameTest(maxTicks = 700)
	public void aGateGivesInToo(GameTestHelper h) {
		siege(h, Blocks.OAK_FENCE_GATE, EntityType.ZOMBIE, 1, true, 95, 300);
	}

	@GameTest(maxTicks = 700)
	public void aCowLeavesItAlone(GameTestHelper h) {
		siege(h, Blocks.OAK_FENCE, EntityType.COW, 1, false, 0, 300);
	}
}
