package dev.livingseasons.world;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.Topple;
import dev.livingseasons.net.TopplePayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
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
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cut through the foot of a tree and all of it tips over, away from whoever did it, onto whoever stands there.
 * Then it breaks up, and every log lies where it landed. Sneak to take a single block.
 */
public class Timber {
	private static final int MOST_LOGS = 300, MOST_LEAVES = 900, WIDE = 9;
	/** What the trunk does to somebody for every block a tick it is going, and at most. */
	private static final double HARD = 42, WORST = 30;
	public static final ResourceKey<DamageType> TREE = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("falling_tree"));

	private static class Falling {
		final ServerLevel level;
		final Topple way;
		final float[] swing;
		final Map<BlockPos, List<ItemStack>> drops = new LinkedHashMap<>();
		final List<BlockPos> logs;
		final @Nullable Player by;
		final Set<Entity> hit = new HashSet<>();
		int age;

		Falling(ServerLevel level, Topple way, List<BlockPos> logs, Player by) {
			this.level = level;
			this.way = way;
			this.logs = logs;
			this.by = by;
			swing = way.swing();
			hit.add(by.getVehicle());
		}

		/** Whether it is done. */
		boolean tick() {
			age++;
			if (age < swing.length) crush(swing[age - 1], swing[age]);
			if (age == swing.length - 1) {
				Vec3 middle = way.at(way.cut().above(way.high() / 2), way.stop());
				level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1, 0.5F);
				level.playSound(null, middle.x, middle.y, middle.z, SoundEvents.WOOD_FALL, SoundSource.BLOCKS, 3, 0.5F);
			}
			if (age < swing.length + Topple.LIES) return false;
			breakUp();
			return true;
		}

		private void crush(float from, float to) {
			if (to < 0.25F) return;
			AABB all = null;
			for (BlockPos p : logs) {
				AABB one = AABB.ofSize(way.at(p, to), 1.2, 1.2, 1.2);
				all = all == null ? one : all.minmax(one);
			}
			if (all == null) return;
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, all, e -> e.isAlive() && !e.isSpectator() && !hit.contains(e))) {
				// The part of it that hits hardest.
				double speed = -1;
				for (BlockPos p : logs) {
					// Halfway too, or the tip would skip over somebody small.
					Vec3 now = way.at(p, to);
					if (e.getBoundingBox().intersects(AABB.ofSize(now, 1, 1, 1)) || e.getBoundingBox().intersects(AABB.ofSize(way.at(p, (from + to) / 2), 1, 1, 1))) speed = Math.max(speed, now.distanceTo(way.at(p, from)));
				}
				if (speed < 0) continue;
				hit.add(e);
				e.hurtServer(level, level.damageSources().source(TREE, by == null || by.isRemoved() ? null : by), (float) Math.min(WORST, 2 + HARD * speed));
			}
		}

		void breakUp() {
			drops.forEach((p, what) -> {
				Vec3 at = way.at(p, way.stop());
				BlockPos q = BlockPos.containing(at);
				// Not into the ground, where it would be thrown about.
				for (int i = 0; i < 3 && level.getBlockState(q).isCollisionShapeFullBlock(level, q); i++) q = q.above();
				for (ItemStack s : what) Block.popResource(level, q, s);
			});
		}
	}

	private static final List<Falling> FALLING = new ArrayList<>();

	public static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, s, be) -> {
			if (level instanceof ServerLevel l && SeasonConfig.INSTANCE.treesFall && !player.isShiftKeyDown() && s.is(BlockTags.LOGS)) fell(l, player, pos, s.getBlock());
		});
		// Nobody loses the wood of a tree that was still on its way down.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			FALLING.forEach(Falling::breakUp);
			FALLING.clear();
		});
		ServerTickEvents.END_WORLD_TICK.register(level -> FALLING.removeIf(f -> f.level == level && f.tick()));
	}

	/** What may touch a tree that nobody built with. */
	private static boolean wild(BlockState s) {
		return s.isAir() || s.canBeReplaced() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.SNOW) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.NYLIUM)
			|| s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.WART_BLOCKS) || s.is(Blocks.SHROOMLIGHT) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.BEE_NEST) || s.is(Blocks.COCOA) || s.is(Blocks.CREAKING_HEART)
			|| s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.MANGROVE_PROPAGULE) || s.is(Blocks.RED_MUSHROOM) || s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON)
			|| s.is(Blocks.PALE_MOSS_CARPET) || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.PALE_HANGING_MOSS) || s.is(Blocks.BAMBOO) || BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("living_seasons") && !s.hasBlockEntity();
	}

	/** Whether this cut brings a whole tree down by itself. */
	public static boolean falls(ServerLevel level, BlockPos cut, Block log) {
		return SeasonConfig.INSTANCE.treesFall && !tree(level, cut, log).isEmpty();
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
		Collection<BlockPos> leaves = own(level, logs, crown(level, logs));
		Vec3 away = Vec3.atCenterOf(cut).subtract(player.position()).multiply(1, 0, 1);
		if (away.lengthSqr() < 0.04) away = Vec3.directionFromRotation(0, player.getYRot());
		away = away.normalize();
		int high = logs.stream().mapToInt(p -> p.getY() - cut.getY()).max().orElse(1) + 1;
		Topple way = new Topple(cut, (float) away.x, (float) away.z, high, 0);
		Set<BlockPos> all = new LinkedHashSet<>(logs);
		all.addAll(leaves);
		way = new Topple(cut, way.dx(), way.dz(), high, lies(level, way, logs, all));
		Falling f = new Falling(level, way, List.copyOf(logs), player);
		List<Integer> shown = new ArrayList<>();
		for (BlockPos p : all) {
			BlockState s = level.getBlockState(p);
			boolean wood = logs.contains(p);
			if (!wood || !player.hasInfiniteMaterials()) f.drops.put(p, Block.getDrops(s, level, p, null, player, wood ? tool : ItemStack.EMPTY));
			// What is hidden inside the crown is not worth sending.
			if (wood || java.util.Arrays.stream(Direction.values()).anyMatch(d -> !all.contains(p.relative(d)))) {
				shown.add(TopplePayload.pack(cut, p));
				shown.add(Block.getId(s));
			}
		}
		TopplePayload payload = new TopplePayload(cut, way.dx(), way.dz(), high, way.stop(), shown);
		for (ServerPlayer p : PlayerLookup.around(level, Vec3.atCenterOf(cut), 160)) ServerPlayNetworking.send(p, payload);
		for (BlockPos p : all) level.removeBlock(p, false);
		if (!player.hasInfiniteMaterials() && !tool.isEmpty()) tool.hurtAndBreak(logs.size(), player, EquipmentSlot.MAINHAND);
		level.playSound(null, cut, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 0.7F, 0.6F);
		FALLING.add(f);
	}

	/** How far it leans when the trunk comes to rest: flat on the ground, or against a hill, a house or another tree. */
	private static float lies(ServerLevel level, Topple way, Set<BlockPos> logs, Set<BlockPos> own) {
		BlockPos cut = way.cut();
		// Branches break, the trunk does not.
		List<BlockPos> trunk = logs.stream().filter(p -> Math.abs(p.getX() - cut.getX()) <= 1 && Math.abs(p.getZ() - cut.getZ()) <= 1).toList();
		float step = 0.03F, lean = 0.12F;
		for (; lean < 2; lean += step) for (BlockPos p : trunk) {
			Vec3 at = way.at(p, lean + step);
			BlockPos q = BlockPos.containing(at.x, at.y - 0.4, at.z);
			if (own.contains(q) || q.equals(cut) || !level.isLoaded(q)) continue;
			BlockState s = level.getBlockState(q);
			if (!s.is(BlockTags.LEAVES) && !s.getCollisionShape(level, q).isEmpty()) return lean;
		}
		return lean;
	}

	/** Those of the leaves that no other tree holds. Leaves somebody put there stay, too. */
	private static List<BlockPos> own(ServerLevel level, Set<BlockPos> logs, Collection<BlockPos> leaves) {
		if (leaves.isEmpty()) return List.of();
		BlockPos.MutableBlockPos a = leaves.iterator().next().mutable(), b = a.mutable();
		for (BlockPos p : leaves) {
			a.set(Math.min(a.getX(), p.getX()), Math.min(a.getY(), p.getY()), Math.min(a.getZ(), p.getZ()));
			b.set(Math.max(b.getX(), p.getX()), Math.max(b.getY(), p.getY()), Math.max(b.getZ(), p.getZ()));
		}
		List<BlockPos> others = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(a.offset(-4, -4, -4), b.offset(4, 4, 4))) if (level.getBlockState(p).is(BlockTags.LOGS) && !logs.contains(p)) others.add(p.immutable());
		return leaves.stream().filter(p -> {
			BlockState s = level.getBlockState(p);
			return !(s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT)) && others.stream().noneMatch(o -> o.distManhattan(p) <= 4);
		}).toList();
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
