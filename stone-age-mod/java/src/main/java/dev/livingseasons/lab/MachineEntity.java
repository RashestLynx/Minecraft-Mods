package dev.livingseasons.lab;

import dev.livingfurniture.block.StoveEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All seven machines. Power is what is left of the redstone in it, or a running reactor close by. */
public class MachineEntity extends StoveEntity {
	/** How far a reactor's power reaches, and how many seconds it burns one rod: a day. */
	public static final int REACH = 16, ROD = 1200;
	/** Where reactors ran a moment ago, and when. */
	private static final Map<ResourceKey<Level>, Map<BlockPos, Long>> RUNNING = new HashMap<>();
	/** Seconds the rod in a reactor still burns. */
	private int burn;
	private Chemistry.Recipe now;

	public MachineEntity(BlockPos pos, BlockState s) {
		super(Chemistry.MACHINE, pos, s);
	}

	private Kind kind() {
		return ((MachineBlock) getBlockState().getBlock()).kind;
	}

	/** The distance to the closest running reactor, or a very large number. */
	public static double reactor(ServerLevel level, double x, double y, double z) {
		var all = RUNNING.get(level.dimension());
		if (all == null) return Double.MAX_VALUE;
		all.values().removeIf(t -> level.getGameTime() - t > 40 || t > level.getGameTime());
		return all.keySet().stream().mapToDouble(p -> Math.sqrt(p.distToCenterSqr(x, y, z))).min().orElse(Double.MAX_VALUE);
	}

	@Override
	public void look(ServerLevel level, BlockPos pos, BlockState s) {
		if (kind() == Kind.NUCLEAR_REACTOR) {
			if (burn > 0) burn--;
			if (burn == 0 && !s.getValue(MachineBlock.OPEN)) for (ItemStack i : getItems()) if (i.is(Chemistry.named("fuel_rod"))) {
				i.shrink(1);
				burn = ROD;
				break;
			}
			if (burn > 0) {
				RUNNING.computeIfAbsent(level.dimension(), d -> new HashMap<>()).put(pos.immutable(), level.getGameTime());
				setChanged();
			}
		}
		super.look(level, pos, s);
	}

	@Override
	protected int looks() {
		return kind().seconds;
	}

	@Override
	protected boolean glows(boolean working) {
		return kind() == Kind.NUCLEAR_REACTOR ? burn > 0 : working;
	}

	@Override
	protected int burns(ItemStack s) {
		return s.is(Items.REDSTONE) ? 4 : s.is(Items.REDSTONE_BLOCK) ? 36 : s.is(Chemistry.named("battery")) ? 100 : 0;
	}

	@Override
	protected Job job(ServerLevel level) {
		Kind kind = kind();
		if (kind == Kind.GAS_WELL && worldPosition.getY() >= 0) return null;
		List<ItemStack> in = getItems();
		for (Chemistry.Recipe r : Chemistry.RECIPES) {
			if (r.kind() != kind) continue;
			int[] take = new int[in.size()];
			if (!r.needs().stream().allMatch(n -> gather(in, n, take))) continue;
			Job j = new Job(r.outs().getFirst().pick(level.random), take);
			if (!fits(j)) continue;
			now = r;
			return j;
		}
		return null;
	}

	private boolean free() {
		Kind kind = kind();
		return kind.power == 0 || reactor((ServerLevel) level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= REACH;
	}

	@Override
	protected boolean fire(Job j) {
		if (kind() == Kind.NUCLEAR_REACTOR) return burn > 0;
		if (free()) return true;
		while (heat < kind().power) {
			int more = light(j, this::burns);
			if (more == 0) return false;
			heat += more;
		}
		return true;
	}

	@Override
	protected void finish(ServerLevel level, Job j) {
		if (!free()) heat = Math.max(0, heat - kind().power);
		for (int i = 1; i < now.outs().size(); i++) {
			ItemStack extra = now.outs().get(i).pick(level.random);
			if (!put(extra)) Block.popResource(level, worldPosition.above(), extra);
		}
	}

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.putInt("burn", burn);
	}

	@Override
	protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		burn = in.getIntOr("burn", 0);
	}
}
