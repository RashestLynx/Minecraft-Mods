package dev.livingseasons.arms;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import dev.livingseasons.world.Timber;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One cut, and the whole tree is down. Who sneaks only takes the one log. */
public class Chainsaw extends Item implements HeldLevel {
	public static final int MOST = 300;

	public Chainsaw(Properties props) {
		super(props);
	}

	@Override
	public boolean mineBlock(ItemStack s, Level level, BlockState was, BlockPos pos, LivingEntity who) {
		if (level instanceof ServerLevel server && was.is(BlockTags.LOGS)) {
			server.playSound(null, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.PLAYERS, 1, 0.6F);
			if (who.isShiftKeyDown() || Timber.falls(server, pos, was.getBlock())) return super.mineBlock(s, level, was, pos, who);
			List<BlockPos> logs = tree(server, pos);
			// A big trunk is cut through at once, and falls with all its leaves.
			for (BlockPos p : logs) if (p.getY() == pos.getY() && !s.isEmpty()) {
				server.destroyBlock(p, true, who);
				s.hurtAndBreak(1, who, EquipmentSlot.MAINHAND);
			}
			if (who instanceof Player player && !s.isEmpty() && Timber.falls(server, pos, was.getBlock())) Timber.fell(server, player, pos, was.getBlock());
			else for (BlockPos p : logs) {
				if (s.isEmpty()) break;
				if (server.getBlockState(p).isAir()) continue;
				server.destroyBlock(p, true, who);
				s.hurtAndBreak(1, who, EquipmentSlot.MAINHAND);
			}
		}
		return super.mineBlock(s, level, was, pos, who);
	}

	/** The logs that hang on this one. Nothing if no leaves grow on them: then somebody built it, and it stays. */
	static List<BlockPos> tree(ServerLevel level, BlockPos from) {
		List<BlockPos> logs = new ArrayList<>();
		Set<BlockPos> seen = new HashSet<>(Set.of(from));
		ArrayDeque<BlockPos> next = new ArrayDeque<>(Set.of(from));
		boolean grown = false;
		while (!next.isEmpty() && logs.size() < MOST) {
			BlockPos at = next.poll();
			for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 1, 1))) {
				BlockState b = level.getBlockState(q);
				if (b.is(BlockTags.LEAVES) && b.hasProperty(LeavesBlock.PERSISTENT) && !b.getValue(LeavesBlock.PERSISTENT)) grown = true;
				if (!b.is(BlockTags.LOGS) || q.getY() < from.getY() || !seen.add(q.immutable())) continue;
				logs.add(q.immutable());
				next.add(q.immutable());
			}
		}
		return grown ? logs : List.of();
	}
}
