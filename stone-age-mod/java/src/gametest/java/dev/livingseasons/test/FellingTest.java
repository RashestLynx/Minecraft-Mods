package dev.livingseasons.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** One cut brings down every kind of tree the game grows, at any height. What somebody built stays. */
public class FellingTest {
	private static final int R = 14, HIGH = 44;

	private static void clear(ServerLevel l, BlockPos at, Block ground) {
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-R, 0, -R), at.offset(R, HIGH, R))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2 | 16);
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-R, -2, -R), at.offset(R, -1, R))) l.setBlock(q, ground.defaultBlockState(), 2 | 16);
		l.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(40)).forEach(ItemEntity::discard);
	}

	private static List<BlockPos> logs(ServerLevel l, BlockPos at, int from) {
		List<BlockPos> all = new ArrayList<>();
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-R, from, -R), at.offset(R, HIGH, R))) if (l.getBlockState(q).is(BlockTags.LOGS)) all.add(q.immutable());
		return all;
	}

	private static boolean grow(ServerLevel l, ResourceKey<ConfiguredFeature<?, ?>> kind, BlockPos at, long seed) {
		return l.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(kind).value().place(l, l.getChunkSource().getGenerator(), RandomSource.create(seed), at);
	}

	@GameTest(maxTicks = 20000)
	public void oneCutIsEnough(GameTestHelper h) {
		ArmsTest.awake(h, () -> now(h), 7200);
	}

	private void now(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos at = h.absolutePos(BlockPos.ZERO).offset(-400, 0, 7200).atY(150);
		ArmsTest.Claims c = new ArmsTest.Claims();
		ServerPlayer p = GearTest.player(l, at, 0, 0);
		p.setGameMode(GameType.SURVIVAL);
		p.setNoGravity(true);
		for (var kind : List.of(TreeFeatures.OAK, TreeFeatures.FANCY_OAK, TreeFeatures.FANCY_OAK_BEES, TreeFeatures.SWAMP_OAK, TreeFeatures.BIRCH, TreeFeatures.SUPER_BIRCH_BEES, TreeFeatures.SPRUCE, TreeFeatures.PINE, TreeFeatures.MEGA_SPRUCE, TreeFeatures.MEGA_PINE, TreeFeatures.JUNGLE_TREE, TreeFeatures.MEGA_JUNGLE_TREE,
			TreeFeatures.DARK_OAK, TreeFeatures.PALE_OAK, TreeFeatures.ACACIA, TreeFeatures.CHERRY, TreeFeatures.MANGROVE, TreeFeatures.TALL_MANGROVE)) {
			int grown = 0, fell = 0, most = 0;
			StringBuilder stood = new StringBuilder();
			for (int seed = 0; seed < 14; seed++) {
				clear(l, at, Blocks.GRASS_BLOCK);
				if (!grow(l, kind, at, seed * 7919L + 3)) continue;
				List<BlockPos> all = logs(l, at, 0);
				if (all.isEmpty()) continue;
				// Its lowest log, and up to two higher on the same trunk, as far as somebody on the ground reaches
				BlockPos cut = all.stream().min((a, b) -> a.getY() != b.getY() ? a.getY() - b.getY() : Double.compare(a.distSqr(at), b.distSqr(at))).orElseThrow();
				for (int up = 0; up < seed % 3; up++) if (l.getBlockState(cut.above()).is(BlockTags.LOGS)) cut = cut.above();
				// And anywhere at all, in the crown and on its branches too
				if (seed > 8) cut = all.get(RandomSource.create(seed * 31L).nextInt(all.size()));
				grown++;
				most = Math.max(most, all.size());
				ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, axe);
				p.teleportTo(cut.getX() + 0.5, cut.getY(), cut.getZ() + 3.5);
				p.gameMode.destroyBlock(cut);
				// What hangs on the stump below the cut may stay. Nothing may hang in the air.
				List<BlockPos> rest = logs(l, at, 0), held = new ArrayList<>();
				for (BlockPos q : rest) if (q.getY() < cut.getY()) held.add(q);
				for (int i = 0; i < held.size(); i++) for (BlockPos q : rest) if (!held.contains(q) && q.getY() >= held.get(i).getY() && held.get(i).distChessboard(q) == 1) held.add(q);
				int left = rest.size() - held.size() + (l.getBlockState(cut.above()).is(BlockTags.LOGS) ? 1 : 0);
				if (left == 0) fell++;
				else stood.append(" seed ").append(seed).append(" cut ").append(cut.getY() - at.getY()).append(": ").append(left).append(" of ").append(all.size());
			}
			c.check(grown > 3 && fell == grown, kind.identifier().getPath() + " falls at the first cut", fell + " of " + grown + ", up to " + most + " logs" + stood);
		}
		// What used to keep a tree standing: planks and a torch on its trunk, no leaves at all, another trunk right beside it
		clear(l, at, Blocks.GRASS_BLOCK);
		grow(l, TreeFeatures.SPRUCE, at, 5);
		l.setBlock(at.offset(1, 2, 0), Blocks.OAK_PLANKS.defaultBlockState(), 2);
		l.setBlock(at.offset(-1, 1, 0), Blocks.LANTERN.defaultBlockState(), 2);
		p.gameMode.destroyBlock(at.above());
		c.check(logs(l, at, 0).size() == 1, "a tree with planks and a lantern on it falls", logs(l, at, 0).size());
		clear(l, at, Blocks.GRASS_BLOCK);
		for (int y = 0; y < 7; y++) l.setBlock(at.above(y), Blocks.OAK_LOG.defaultBlockState(), 2);
		p.gameMode.destroyBlock(at.above(2));
		c.check(logs(l, at, 0).size() == 2, "a tree without a leaf falls, cut in the middle", logs(l, at, 0).size());
		clear(l, at, Blocks.GRASS_BLOCK);
		for (int i = 0; i < 8; i++) for (int y = 0; y < 8; y++) l.setBlock(at.offset(i & 3, y, i >> 2), Blocks.DARK_OAK_LOG.defaultBlockState(), 2);
		for (int x = -1; x < 5; x++) for (int z = -1; z < 3; z++) l.setBlock(at.offset(x, 8, z), Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), 2);
		p.gameMode.destroyBlock(at.above());
		c.check(logs(l, at, 0).size() == 64 - 28, "of two thick trunks side by side the one that is cut falls", logs(l, at, 0).size());
		clear(l, at, Blocks.GRASS_BLOCK);
		for (int x = 0; x < 3; x++) for (int y = 0; y < 5; y++) l.setBlock(at.offset(x, y, 0), Blocks.BIRCH_LOG.defaultBlockState(), 2);
		for (int x = -1; x < 4; x++) l.setBlock(at.offset(x, 5, 0), Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), 2);
		p.gameMode.destroyBlock(at.offset(1, 1, 0));
		c.check(logs(l, at, 0).size() == 11, "so does the middle one of a planted row", logs(l, at, 0).size());
		// And what somebody built
		clear(l, at, Blocks.GRASS_BLOCK);
		for (int x = 0; x < 5; x++) for (int y = 0; y < 4; y++) l.setBlock(at.offset(x, y, 0), Blocks.SPRUCE_LOG.defaultBlockState(), 2);
		for (int x = 0; x < 5; x++) l.setBlock(at.offset(x, 4, 0), Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2);
		for (BlockPos q : List.of(at.offset(0, 0, 0), at.offset(2, 1, 0), at.offset(4, 2, 0))) p.gameMode.destroyBlock(q);
		c.check(logs(l, at, 0).size() == 17, "a wall of logs stays, with a hedge on it too", logs(l, at, 0).size());
		clear(l, at, Blocks.GRASS_BLOCK);
		for (int y = 0; y < 4; y++) l.setBlock(at.above(y), Blocks.OAK_LOG.defaultBlockState(), 2);
		l.setBlock(at.offset(1, 3, 0), Blocks.OAK_PLANKS.defaultBlockState(), 2);
		p.gameMode.destroyBlock(at.above());
		c.check(logs(l, at, 0).size() == 3, "the post of a house stays", logs(l, at, 0).size());
		clear(l, at, Blocks.AIR);
		p.discard();
		c.done(h);
	}
}
