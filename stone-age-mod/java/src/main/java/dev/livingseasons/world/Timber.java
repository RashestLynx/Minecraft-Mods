package dev.livingseasons.world;

import dev.livingseasons.SeasonConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Cut through the foot of a tree and all of it comes down. Its wood lands where it stood. Sneak to take a single block. */
public class Timber {
	private static final int MOST_LOGS = 300, MOST_LEAVES = 900, WIDE = 9;

	/** Leaves that hang in the air once the game has noticed that their tree is gone. */
	private record Crown(ServerLevel level, ArrayDeque<BlockPos> leaves, long from) {
	}

	private static final List<Crown> CROWNS = new ArrayList<>();

	public static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, s, be) -> {
			if (level instanceof ServerLevel l && SeasonConfig.INSTANCE.treesFall && !player.isShiftKeyDown() && s.is(BlockTags.LOGS)) fell(l, player, pos, s.getBlock());
		});
		ServerWorldEvents.UNLOAD.register((server, level) -> CROWNS.removeIf(c -> c.level == level));
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			for (Crown c : CROWNS) {
				if (c.level != level || level.getGameTime() < c.from) continue;
				for (int i = 0; i < 25 && !c.leaves.isEmpty(); i++) {
					BlockPos p = c.leaves.poll();
					if (!level.isLoaded(p)) continue;
					BlockState s = level.getBlockState(p);
					if (s.is(BlockTags.LEAVES) && s.hasProperty(LeavesBlock.DISTANCE) && s.getValue(LeavesBlock.DISTANCE) == 7 && !s.getValue(LeavesBlock.PERSISTENT)) level.destroyBlock(p, true);
				}
			}
			CROWNS.removeIf(c -> c.leaves.isEmpty());
		});
	}

	/** What may touch a tree that nobody built with. */
	private static boolean wild(BlockState s) {
		return s.isAir() || s.canBeReplaced() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.SNOW) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.NYLIUM)
			|| s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.WART_BLOCKS) || s.is(Blocks.SHROOMLIGHT) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.BEE_NEST) || s.is(Blocks.COCOA) || s.is(Blocks.CREAKING_HEART)
			|| s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.MANGROVE_PROPAGULE) || s.is(Blocks.RED_MUSHROOM) || s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON)
			|| s.is(Blocks.PALE_MOSS_CARPET) || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.PALE_HANGING_MOSS) || s.is(Blocks.BAMBOO) || BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("living_seasons") && !s.hasBlockEntity();
	}

	/** Every log above a cut, or nothing if it is not cut through yet or is part of a building. */
	static Set<BlockPos> tree(ServerLevel level, BlockPos cut, Block log) {
		Set<BlockPos> logs = new LinkedHashSet<>();
		if (level.getBlockState(cut.below()).is(log)) return logs;
		ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(cut));
		Set<BlockPos> seen = new HashSet<>(next);
		while (!next.isEmpty()) {
			BlockPos at = next.poll();
			// Never down again: that would be the trunk of a neighbour.
			for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 1, 1))) {
				if (!level.getBlockState(q).is(log) || Math.abs(q.getX() - cut.getX()) > WIDE || Math.abs(q.getZ() - cut.getZ()) > WIDE || !seen.add(q.immutable())) continue;
				// Something still holds it up, like the other three trunks of a big one. A wall of logs ends here, too.
				if (q.getY() == cut.getY() || logs.size() >= MOST_LOGS) return Set.of();
				for (Direction d : Direction.values()) if (!wild(level.getBlockState(q.relative(d)))) return Set.of();
				logs.add(q.immutable());
				next.add(q.immutable());
			}
		}
		return logs.size() < 2 ? Set.of() : logs;
	}

	/** Something big runs into this trunk. Returns whether the tree comes down. */
	public static boolean push(ServerLevel level, Player player, BlockPos at) {
		Block log = level.getBlockState(at).getBlock();
		if (!SeasonConfig.INSTANCE.treesFall) return false;
		for (int i = 0; i < 4 && level.getBlockState(at.below()).is(log); i++) at = at.below();
		if (tree(level, at, log).isEmpty()) return false;
		level.destroyBlock(at, !player.hasInfiniteMaterials(), player);
		fell(level, player, at, log, ItemStack.EMPTY);
		return true;
	}

	private static void fell(ServerLevel level, Player player, BlockPos cut, Block log) {
		fell(level, player, cut, log, player.getMainHandItem());
	}

	private static void fell(ServerLevel level, Player player, BlockPos cut, Block log, ItemStack tool) {
		Set<BlockPos> logs = tree(level, cut, log);
		if (logs.isEmpty()) return;
		ArrayDeque<BlockPos> leaves = crown(level, logs);
		List<ItemStack> wood = new ArrayList<>();
		for (BlockPos p : logs) {
			BlockState s = level.getBlockState(p);
			if (!player.hasInfiniteMaterials()) for (ItemStack d : Block.getDrops(s, level, p, null, player, tool)) if (wood.stream().noneMatch(w -> add(w, d))) wood.add(d.copy());
			level.destroyBlock(p, false, player);
		}
		for (ItemStack w : wood) Block.popResource(level, cut, w);
		if (!player.hasInfiniteMaterials() && !tool.isEmpty()) tool.hurtAndBreak(logs.size(), player, EquipmentSlot.MAINHAND);
		level.playSound(null, cut, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 0.7F, 0.6F);
		if (!leaves.isEmpty()) CROWNS.add(new Crown(level, leaves, level.getGameTime() + 30));
	}

	private static boolean add(ItemStack to, ItemStack what) {
		if (!ItemStack.isSameItemSameComponents(to, what) || to.getCount() + what.getCount() > to.getMaxStackSize()) return false;
		to.grow(what.getCount());
		return true;
	}

	/** The leaves that hang on these logs, from the inside out. */
	private static ArrayDeque<BlockPos> crown(ServerLevel level, Set<BlockPos> logs) {
		ArrayDeque<BlockPos> out = new ArrayDeque<>();
		Set<BlockPos> seen = new HashSet<>(logs);
		List<BlockPos> edge = new ArrayList<>(logs);
		for (int step = 0; step < 6; step++) {
			List<BlockPos> further = new ArrayList<>();
			for (BlockPos p : edge) for (Direction d : Direction.values()) {
				BlockPos q = p.relative(d);
				if (out.size() >= MOST_LEAVES || !level.getBlockState(q).is(BlockTags.LEAVES) || !seen.add(q)) continue;
				out.add(q);
				further.add(q);
			}
			edge = further;
		}
		return out;
	}
}
