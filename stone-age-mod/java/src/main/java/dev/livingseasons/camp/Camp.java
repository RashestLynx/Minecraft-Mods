package dev.livingseasons.camp;

import dev.flintfall.Flintfall;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.worker.Job;
import dev.livingseasons.worker.Worker;
import dev.livingseasons.worker.Workers;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/** A camp of your own: huts, and the survivors who live and work in them. */
public class Camp {
	/** A hut is this many blocks from its middle to its wall. */
	public static final int RADIUS = 2;
	public static final Map<Job, HutPost> POSTS = new EnumMap<>(Job.class);
	public static final Map<Job, Item> HUTS = new EnumMap<>(Job.class);

	public static void init() {
		beds();
		for (Job j : Job.values()) {
			if (!j.settles()) continue;
			HutPost post = (HutPost) Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(j.name + "_hut_post")), p -> new HutPost(j, p),
				BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion().noLootTable().randomTicks().pushReaction(PushReaction.BLOCK));
			POSTS.put(j, post);
			HUTS.put(j, Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(j.name + "_hut")), p -> new HutItem(post, p), new Item.Properties().stacksTo(4)));
		}
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> HUTS.values().forEach(e::accept));
	}

	private static BlockState flint(String name) {
		return BuiltInRegistries.BLOCK.getValue(Flintfall.id(name)).defaultBlockState();
	}

	/** Flat enough ground with nothing on it but plants. */
	public static boolean fits(ServerLevel level, BlockPos mid) {
		int holes = 0;
		for (int x = -RADIUS; x <= RADIUS; x++) for (int z = -RADIUS; z <= RADIUS; z++) {
			BlockPos under = mid.offset(x, -1, z);
			if (!level.getBlockState(under).isFaceSturdy(level, under, Direction.UP) && ++holes > 5) return false;
			for (int y = 0; y < 4; y++) {
				BlockState s = level.getBlockState(mid.offset(x, y, z));
				if (!s.canBeReplaced() || !s.getFluidState().isEmpty()) return false;
			}
		}
		return true;
	}

	/** Walls of wattle, a roof of thatch, a chest, a light and what its owner works with. */
	public static void hut(ServerLevel level, BlockPos mid, Direction door, HutPost post) {
		Direction side = door.getClockWise();
		BlockState wall = flint("wattle_and_daub"), roof = flint("thatch"), log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
		for (int a = -RADIUS; a <= RADIUS; a++) for (int b = -RADIUS; b <= RADIUS; b++) {
			BlockPos p = mid.relative(door, a).relative(side, b);
			boolean corner = Math.abs(a) == RADIUS && Math.abs(b) == RADIUS, edge = Math.abs(a) == RADIUS || Math.abs(b) == RADIUS;
			if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) level.setBlockAndUpdate(p.below(), Blocks.COARSE_DIRT.defaultBlockState());
			for (int y = 0; y < 2; y++) level.setBlockAndUpdate(p.above(y), corner ? log : edge && !(a == RADIUS && b == 0) ? wall : air);
			level.setBlockAndUpdate(p.above(2), edge ? roof : air);
			level.setBlockAndUpdate(p.above(3), edge ? air : roof);
		}
		BlockPos back = mid.relative(door, -1);
		level.setBlockAndUpdate(back, post.defaultBlockState());
		level.setBlockAndUpdate(back.relative(side, -1), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, door));
		level.setBlockAndUpdate(back.relative(side, 1), switch (post.job) {
			case HEALER -> Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3);
			case CRAFTER -> Blocks.CRAFTING_TABLE.defaultBlockState();
			case TAMER -> Blocks.HAY_BLOCK.defaultBlockState();
			default -> Blocks.FLETCHING_TABLE.defaultBlockState();
		});
		// The bed stands along the wall, its foot towards the door.
		BlockState bed = Blocks.BROWN_BED.defaultBlockState().setValue(BedBlock.FACING, door.getOpposite());
		BlockPos head = mid.relative(side, 1);
		level.setBlock(head.relative(door, 1), bed.setValue(BedBlock.PART, BedPart.FOOT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		level.setBlock(head, bed.setValue(BedBlock.PART, BedPart.HEAD), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		level.setBlockAndUpdate(mid.relative(door, 1).relative(side, -1), Blocks.TORCH.defaultBlockState());
		level.playSound(null, mid, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.5F, 0.7F);
		level.playSound(null, mid, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 1.5F, 0.7F);
	}

	public static Worker person(ServerLevel level, Job job, BlockPos at) {
		Worker w = Workers.WORKER.create(level, EntitySpawnReason.EVENT);
		if (w == null) return null;
		w.hire(job, at, 0);
		w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
		level.addFreshEntity(w);
		return w;
	}

	/** One the ferals have caught, tied to a post in their camp. */
	public static @Nullable Worker captive(ServerLevel level, BlockPos at) {
		return person(level, Job.CAPTIVE, at);
	}

	/** Somebody saw the hut, and asks whether they may stay. */
	public static @Nullable Worker comes(ServerLevel level, BlockPos post, Player host) {
		for (int i = 0; i < 12; i++) {
			double turn = level.getRandom().nextDouble() * Math.PI * 2;
			int x = (int) Math.floor(post.getX() + Math.cos(turn) * 18), z = (int) Math.floor(post.getZ() + Math.sin(turn) * 18);
			if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
			BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (Math.abs(at.getY() - post.getY()) > 6 || !level.getFluidState(at.below()).isEmpty()) continue;
			Worker w = person(level, Job.SURVIVOR, at);
			if (w == null) return null;
			w.settle(level, post);
			host.displayClientMessage(Component.translatable("living_seasons.camp.comes"), false);
			return w;
		}
		return null;
	}

	/** What a survivor does who lives next to this. */
	private static @Nullable Job work(BlockState s) {
		if (s.is(Blocks.FLETCHING_TABLE)) return Job.HUNTER;
		if (s.getBlock() instanceof AbstractCauldronBlock) return Job.HEALER;
		if (s.is(Blocks.CRAFTING_TABLE)) return Job.CRAFTER;
		return s.is(Blocks.HAY_BLOCK) ? Job.TAMER : null;
	}

	/** The job that goes with a bed: whatever stands nearest to it decides. */
	public static @Nullable Job work(ServerLevel level, BlockPos bed) {
		return BlockPos.findClosestMatch(bed, 5, 2, p -> work(level.getBlockState(p)) != null).map(p -> work(level.getBlockState(p))).orElse(null);
	}

	/** The head of the bed at this place, or null. */
	public static @Nullable BlockPos bed(ServerLevel level, BlockPos at) {
		BlockState s = level.getBlockState(at);
		if (!(s.getBlock() instanceof BedBlock)) return null;
		return s.getValue(BedBlock.PART) == BedPart.HEAD ? at.immutable() : at.relative(s.getValue(BedBlock.FACING));
	}

	/** A bed around here that nobody else sleeps in. */
	public static @Nullable BlockPos bedNear(ServerLevel level, BlockPos home, Worker who) {
		return BlockPos.findClosestMatch(home, 3, 2, p -> p.equals(bed(level, p)) && !owned(level, p, who)).map(BlockPos::immutable).orElse(null);
	}

	public static boolean owned(ServerLevel level, BlockPos bed, @Nullable Worker but) {
		return !level.getEntitiesOfClass(Worker.class, new AABB(bed).inflate(64), w -> w != but && bed.equals(w.bed())).isEmpty();
	}

	/** Whom a player is showing a bed or a chest to, and the place where one may just have been put down. */
	private record Asks(Worker who, boolean chest) {
	}

	private record Placed(Player by, ServerLevel level, BlockPos a, BlockPos b) {
	}

	private static final Map<java.util.UUID, Asks> SHOWS = new java.util.HashMap<>();
	private static final java.util.List<Placed> PLACED = new java.util.ArrayList<>();

	public static boolean isChest(net.minecraft.world.item.ItemStack s) {
		return s.is(Items.CHEST) || s.is(Items.TRAPPED_CHEST) || s.is(Items.BARREL);
	}

	public static void show(Player p, Worker w, boolean chest) {
		SHOWS.put(p.getUUID(), new Asks(w, chest));
		p.displayClientMessage(Component.translatable(chest ? "living_seasons.worker.which_chest" : "living_seasons.camp.which_bed"), false);
	}

	private static void beds() {
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((p, level, hand, hit) -> {
			if (!(level instanceof ServerLevel server) || p.isSpectator() || !SHOWS.containsKey(p.getUUID())) return net.minecraft.world.InteractionResult.PASS;
			BlockPos bed = SHOWS.get(p.getUUID()).chest() ? null : bed(server, hit.getBlockPos());
			boolean holds = Worker.canUse(server, hit.getBlockPos());
			if (bed == null && !holds) {
				if (isChest(p.getItemInHand(hand))) PLACED.add(new Placed(p, server, hit.getBlockPos(), hit.getBlockPos().relative(hit.getDirection())));
				return net.minecraft.world.InteractionResult.PASS;
			}
			Worker w = SHOWS.remove(p.getUUID()).who();
			if (!w.isAlive() || w.level() != level || w.distanceToSqr(p) > 48 * 48) return net.minecraft.world.InteractionResult.PASS;
			if (holds) w.gets(p, hit.getBlockPos());
			else if (owned(server, bed, w)) p.displayClientMessage(Component.translatable("living_seasons.camp.bed_taken"), false);
			else if (work(server, bed) == null) p.displayClientMessage(Component.translatable("living_seasons.camp.no_work"), false);
			else w.moveIn(server, bed, work(server, bed), p);
			return net.minecraft.world.InteractionResult.SUCCESS;
		});
		// One that was put down for it.
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
			for (Placed n : PLACED) for (BlockPos at : new BlockPos[]{n.a, n.b}) {
				if (!SHOWS.containsKey(n.by.getUUID()) || !Worker.canUse(n.level, at)) continue;
				Worker w = SHOWS.remove(n.by.getUUID()).who();
				if (w.isAlive() && w.level() == n.level) w.gets(n.by, at);
			}
			PLACED.clear();
		});
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
			SHOWS.clear();
			PLACED.clear();
		});
	}

	/** The nearest hut around here nobody lives in. */
	public static @Nullable BlockPos free(ServerLevel level, BlockPos at) {
		return BlockPos.findClosestMatch(at, 10, 4, p -> level.isLoaded(p) && HutPost.empty(level.getBlockState(p))).map(BlockPos::immutable).orElse(null);
	}
}
