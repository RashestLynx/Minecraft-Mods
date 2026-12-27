package dev.livingseasons.metal;

import dev.livingfurniture.block.StoveEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;
import java.util.Map;

/** Mixes first, then whatever is raw. The hardest metals only melt over blaze rods or lava. */
public class ArcFurnaceEntity extends StoveEntity {
	/** One in this many raw lumps has something else in it. */
	private static final int LUCK = 3;
	private static final Map<Item, Item> PLAIN = Map.of(Items.RAW_IRON, Items.IRON_INGOT, Items.RAW_COPPER, Items.COPPER_INGOT, Items.RAW_GOLD, Items.GOLD_INGOT, Items.ANCIENT_DEBRIS, Items.NETHERITE_SCRAP);
	/** How many things the hot fire still melts. */
	private int hot;
	/** What the next lump of rare earth turns out to be. */
	private Item next;
	/** What the last job was made of, if that was ore, and whether it takes the hot fire. */
	private Metals.Ore from;
	private boolean hard;

	public ArcFurnaceEntity(BlockPos pos, BlockState s) {
		super(Metals.ARC_FURNACES, pos, s);
	}

	@Override
	protected int burns(ItemStack s) {
		return s.is(Items.COAL) || s.is(Items.CHARCOAL) ? 8 : s.is(Items.COAL_BLOCK) ? 80 : 0;
	}

	private static int burnsHot(ItemStack s) {
		return s.is(Items.BLAZE_ROD) ? 12 : s.is(Items.LAVA_BUCKET) ? 20 : 0;
	}

	@Override
	protected Job job(ServerLevel level) {
		List<ItemStack> in = getItems();
		from = null;
		for (Metals.Alloy a : Metals.ALLOYS) {
			int[] take = new int[in.size()];
			hard = a.hot();
			if (!a.needs().stream().allMatch(n -> gather(in, n, take))) continue;
			Job j = new Job(new ItemStack(a.out(), a.count()), take);
			if (fits(j) && hasFire(j)) return j;
		}
		for (int i = 0; i < in.size(); i++) {
			Item raw = in.get(i).getItem(), out = PLAIN.get(raw);
			from = null;
			for (Metals.Ore o : Metals.ORES) if (o.raw() == raw) from = o;
			if (from != null) out = from.ingot() != null ? from.ingot() : next != null ? next : (next = Metals.pick(from.sides(), level.random));
			if (out == null) continue;
			hard = from != null && from.hot();
			int[] take = new int[in.size()];
			take[i] = 1;
			Job j = new Job(new ItemStack(out), take);
			if (fits(j) && hasFire(j)) return j;
		}
		return null;
	}

	/** Without the right fuel for one thing, the next one gets its turn. */
	private boolean hasFire(Job j) {
		if (hot > 0 || !hard && heat > 0) return true;
		List<ItemStack> in = getItems();
		for (int i = 0; i < in.size(); i++) if (in.get(i).getCount() > j.take()[i] && (burnsHot(in.get(i)) > 0 || !hard && burns(in.get(i)) > 0)) return true;
		return false;
	}

	@Override
	protected boolean fire(Job j) {
		if (!hard && super.fire(j)) return true;
		if (hot == 0) hot = light(j, ArcFurnaceEntity::burnsHot);
		return hot > 0;
	}

	@Override
	protected void finish(ServerLevel level, Job j) {
		if (!hard && heat > 0) heat--;
		else hot--;
		if (from == null) return;
		if (from.ingot() == null) next = null;
		else if (level.random.nextInt(LUCK) == 0) {
			ItemStack extra = new ItemStack(Metals.pick(from.sides(), level.random));
			if (!put(extra)) Block.popResource(level, worldPosition.above(), extra);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.putInt("hot", hot);
	}

	@Override
	protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		hot = in.getIntOr("hot", 0);
	}
}
