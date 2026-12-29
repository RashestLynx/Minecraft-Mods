package dev.livingseasons.age;

import dev.livingdeer.LivingDeer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class DryingRackEntity extends BlockEntity {
	/** Ticks until meat is dry: seven and a half minutes. */
	public static final int TAKES = 9000;
	private static final Set<Item> RAW_MEAT = Set.of(Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT, Items.COD, Items.SALMON, LivingDeer.VENISON, dev.livingseasons.beast.Beasts.GAME_MEAT);

	private final List<ItemStack> meat = new ArrayList<>();
	private int dry;

	public DryingRackEntity(BlockPos pos, BlockState s) {
		super(StoneAge.DRYING_RACKS, pos, s);
	}

	public static boolean dries(ItemStack s) {
		return !dried(s).isEmpty();
	}

	/** Meat turns to dried meat, fruit to dried fruit, hide to leather. */
	private static ItemStack dried(ItemStack s) {
		if (RAW_MEAT.contains(s.getItem())) return new ItemStack(StoneAge.DRIED_MEAT);
		if (s.is(StoneAge.HIDE)) return new ItemStack(Items.LEATHER);
		return dev.flintfall.Homeware.driedFruit(s);
	}

	private void show(boolean done) {
		setChanged();
		level.setBlock(worldPosition, getBlockState().setValue(DryingRackBlock.HUNG, meat.size()).setValue(DryingRackBlock.DONE, done), Block.UPDATE_ALL);
	}

	/** Fresh meat next to drier meat: they finish together, so it counts as the average. */
	void hang(ItemStack one) {
		dry = dry * meat.size() / (meat.size() + 1);
		meat.add(one);
		show(false);
	}

	List<ItemStack> take() {
		List<ItemStack> all = List.copyOf(meat);
		meat.clear();
		dry = 0;
		show(false);
		return all;
	}

	int minutes() {
		return Math.max(1, Math.round((TAKES - dry) / 1200F));
	}

	static void dry(Level level, BlockPos pos, BlockState s, DryingRackEntity rack) {
		if (level.isRainingAt(pos.above())) return;
		if (++rack.dry % 100 == 0) rack.setChanged();
		if (rack.dry < TAKES) return;
		rack.meat.replaceAll(DryingRackEntity::dried);
		rack.show(true);
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState s) {
		super.preRemoveSideEffects(pos, s);
		if (level != null) for (ItemStack i : meat) Block.popResource(level, pos, i);
		meat.clear();
	}

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.putInt("dry", dry);
		var list = out.list("meat", ItemStack.CODEC);
		meat.forEach(list::add);
	}

	@Override
	protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		dry = in.getIntOr("dry", 0);
		meat.clear();
		in.listOrEmpty("meat", ItemStack.CODEC).forEach(meat::add);
	}
}
