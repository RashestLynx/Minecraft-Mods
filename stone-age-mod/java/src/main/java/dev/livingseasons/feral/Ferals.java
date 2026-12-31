package dev.livingseasons.feral;

import dev.livingseasons.age.Locks;
import dev.livingseasons.age.Ages;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.beast.Beast;
import dev.livingseasons.world.Winter;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Function;

/** People who went mad in the woods: where their camps are, who holds them, and the raids. */
public class Ferals {
	/** raids: how many it has sent so far. last: when, in the world's ticks. */
	public record Camp(BlockPos at, boolean yours, boolean beaten, int raids, long last) {
		static final Codec<Camp> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("at").forGetter(Camp::at), Codec.BOOL.fieldOf("yours").forGetter(Camp::yours),
			Codec.BOOL.fieldOf("beaten").forGetter(Camp::beaten), Codec.INT.fieldOf("raids").forGetter(Camp::raids), Codec.LONG.fieldOf("last").forGetter(Camp::last)).apply(i, Camp::new));

		boolean hostile() {
			return !yours && !beaten;
		}
	}

	private static final AttachmentType<List<Camp>> CAMPS = AttachmentRegistry.create(LivingSeasons.id("camps"), b -> b.persistent(Camp.CODEC.listOf()));

	public static final Map<Feral.Kind, EntityType<Feral>> FOLK = new EnumMap<>(Feral.Kind.class);
	public static final Block STAKES = block("stakes", TrapBlock.Stakes::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.DESTROY));
	public static final Block SNARE = block("snare", TrapBlock.Snare::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.3F).sound(SoundType.WOOL).noOcclusion().noCollision().pushReaction(PushReaction.DESTROY));
	public static final Block PALISADE = block("palisade", TrapBlock.Palisade::new, BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(3, 5).sound(SoundType.WOOD).noOcclusion());
	public static final Block BONFIRE = block("bonfire", BonfireBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.PODZOL).strength(6, 1200).sound(SoundType.WOOD).noOcclusion()
		.lightLevel(s -> s.getValue(BonfireBlock.FIRE) > 0 ? 15 : 0).noLootTable().pushReaction(PushReaction.BLOCK));

	private static final ResourceKey<net.minecraft.world.level.storage.loot.LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("chests/feral_camp"));
	private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, LivingSeasons.id("natural_ground"));

	/** Ticks between two looks, and the chance of a camp and of a raid at each. The first ones come when a world is a day and two days old. */
	private static final int EVERY = 200, DAY = 24000;
	private static final float SETTLES = 0.02F, RAIDS = 0.05F, ROAMS = 0.04F;
	/** How far apart two camps of theirs are, how far it raids, and how far around its fire a camp of yours is safe. */
	private static final int APART = 500, REACH = 400, SAFE = 48;
	private static final int RADIUS = 7;
	/** Ticks for which the screams are heard before the raid. */
	public static final int SCREAMS = 300;

	private static class Raid {
		final BlockPos home, camp;
		int screams = SCREAMS;
		final List<Feral> out = new ArrayList<>();

		Raid(BlockPos home, BlockPos camp) {
			this.home = home;
			this.camp = camp;
		}
	}

	private static final Map<UUID, Raid> raids = new HashMap<>();

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> make, BlockBehaviour.Properties props) {
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), make, props);
		Items.registerBlock(b);
		return b;
	}

	public static void init() {
		for (Feral.Kind k : Feral.Kind.values()) {
			ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(k.name));
			var type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.<Feral>of((t, l) -> new Feral(t, l, k), MobCategory.MONSTER).sized(0.6F, 1.9F).eyeHeight(1.65F).clientTrackingRange(8).build(key));
			FOLK.put(k, type);
			FabricDefaultAttributeRegistry.register(type, Feral.attributes(k));
			Item egg = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(k.name + "_spawn_egg")), SpawnEggItem::new, new Item.Properties().spawnEgg(type));
			ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(e -> e.accept(egg));
		}
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> {
			e.accept(STAKES);
			e.accept(SNARE);
			e.accept(PALISADE);
			e.accept(BONFIRE);
		});
	}

	public static void stop() {
		raids.clear();
	}

	private static Component say(String key) {
		return Component.translatable("living_seasons.feral." + key);
	}

	/** The same, about those of this age. */
	private static Component say(String key, int age) {
		return Component.translatable("living_seasons.feral." + key, Component.translatable("living_seasons.feral.folk." + age));
	}

	// ---------------------------------------------------------------- ages

	/** Whose enemies come: those of the age somebody is in. Where no ages are played it is always the ferals. */
	public static int age(Player p) {
		return Ages.on() ? Locks.of(p) : 0;
	}

	private static int age(ServerLevel level, BlockPos at) {
		Player p = level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), 128, false);
		return p == null ? 0 : age(p);
	}

	/** Those of a past age make room for those of the next, while nobody looks. */
	static boolean replaced(ServerLevel level, Feral old) {
		Player p = level.getNearestPlayer(old, 96);
		BlockPos fire = old.camp();
		if (p == null || fire == null || age(p) <= old.kind.age || p.distanceToSqr(old) < 24 * 24 || p.hasLineOfSight(old)) return false;
		if (!(level.getBlockState(fire).is(BONFIRE))) return false;
		folk(level, fire, Feral.Kind.of(age(p), old.kind.role), 1);
		old.leave();
		return true;
	}

	// ---------------------------------------------------------------- camps

	public static List<Camp> camps(ServerLevel level) {
		return level.getServer().overworld().getAttachedOrElse(CAMPS, List.of());
	}

	private static void keep(ServerLevel level, BlockPos at, @Nullable Camp now) {
		List<Camp> all = new ArrayList<>(camps(level));
		all.removeIf(c -> c.at.equals(at));
		if (now != null) all.add(now);
		level.getServer().overworld().setAttached(CAMPS, List.copyOf(all));
	}

	public static @Nullable Camp camp(ServerLevel level, BlockPos at) {
		for (Camp c : camps(level)) if (c.at.equals(at)) return c;
		return null;
	}

	/** Near a fire that was taken from them nothing wild comes by itself. */
	public static boolean safe(ServerLevel level, BlockPos at) {
		for (Camp c : camps(level)) if (c.yours && c.at.distSqr(at) < SAFE * SAFE) return true;
		return false;
	}

	/** Looks for a flat, wild place around this one and makes camp there. */
	public static @Nullable Camp settle(ServerLevel level, Player p, int near, int far, int tries) {
		RandomSource random = level.getRandom();
		for (int i = 0; i < tries; i++) {
			double turn = random.nextDouble() * Math.PI * 2, out = near + random.nextDouble() * (far - near);
			int x = (int) Math.floor(p.getX() + Math.cos(turn) * out), z = (int) Math.floor(p.getZ() + Math.sin(turn) * out);
			if (!level.hasChunksAt(x - RADIUS, z - RADIUS, x + RADIUS, z + RADIUS)) continue;
			BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (flat(level, at) && level.getNearestPlayer(x, at.getY(), z, near * 0.8, false) == null) return build(level, at);
		}
		return null;
	}

	private static boolean flat(ServerLevel level, BlockPos at) {
		if (level.getBrightness(LightLayer.BLOCK, at) > 0) return false;
		for (int dx = -RADIUS; dx <= RADIUS; dx++)
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				if (dx * dx + dz * dz > 50) continue;
				int x = at.getX() + dx, z = at.getZ() + dz, y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				if (Math.abs(y - at.getY()) > 2) return false;
				BlockPos under = new BlockPos(x, y - 1, z);
				if (!level.getBlockState(under).is(GROUND) || !level.getFluidState(under.above()).isEmpty()) return false;
			}
		return true;
	}

	/** Levels the ground and puts up the fire, three shelters and the stakes around them, and brings those who live there. */
	public static Camp build(ServerLevel level, BlockPos at) {
		BlockState ground = level.getBlockState(at.below());
		if (ground.is(BlockTags.SNOW) || !ground.isCollisionShapeFullBlock(level, at.below())) ground = Blocks.DIRT.defaultBlockState();
		for (int dx = -RADIUS; dx <= RADIUS; dx++)
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				if (dx * dx + dz * dz > 50) continue;
				for (int y = 5; y >= 0; y--) put(level, at.offset(dx, y, dz), Blocks.AIR.defaultBlockState());
				for (int y = -1; y >= -3; y--) {
					BlockPos q = at.offset(dx, y, dz);
					if (!level.getBlockState(q).isCollisionShapeFullBlock(level, q)) put(level, q, y == -1 ? ground : Blocks.DIRT.defaultBlockState());
				}
			}
		put(level, at, BONFIRE.defaultBlockState().setValue(BonfireBlock.FIRE, 1));
		shelter(level, at.offset(0, 0, -5), Direction.SOUTH);
		shelter(level, at.offset(-5, 0, 1), Direction.EAST);
		shelter(level, at.offset(5, 0, 1), Direction.WEST);
		put(level, at.offset(0, 0, -5), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
		RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), at.offset(0, 0, -5), LOOT);
		for (int s : new int[]{-1, 1}) {
			for (int[] q : new int[][]{{5, -4}, {4, -5}, {3, -6}, {5, 4}, {4, 5}, {3, 6}}) put(level, at.offset(q[0] * s, 0, q[1]), STAKES.defaultBlockState());
			put(level, at.offset(2 * s, 0, 1), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
			put(level, at.offset(2 * s, 0, 6), PALISADE.defaultBlockState());
			put(level, at.offset(2 * s, 1, 6), PALISADE.defaultBlockState());
			put(level, at.offset(2 * s, 2, 6), Blocks.SKELETON_SKULL.defaultBlockState());
		}
		Camp c = new Camp(at.immutable(), false, false, 0, level.getGameTime());
		keep(level, c.at, c);
		int more = Winter.cold(level, at) ? 1 : 0;
		int age = age(level, at);
		folk(level, at, Feral.Kind.of(age, Feral.Role.LEADER), 1);
		folk(level, at, Feral.Kind.of(age, Feral.Role.FIGHTER), 3 + more + age / 3);
		folk(level, at, Feral.Kind.of(age, Feral.Role.SHOOTER), 2 + more + age / 4);
		put(level, at.offset(4, 0, -3), PALISADE.defaultBlockState());
		put(level, at.offset(4, 1, -3), PALISADE.defaultBlockState());
		dev.livingseasons.camp.Camp.captive(level, at.offset(3, 0, -3));
		return c;
	}

	private static void put(ServerLevel level, BlockPos at, BlockState s) {
		if (level.getBlockState(at) != s) level.setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
	}

	/** A roof of branches down to the ground, open towards this side. */
	private static void shelter(ServerLevel level, BlockPos mid, Direction open) {
		Direction side = open.getClockWise();
		BlockState twigs = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), bough = Blocks.SPRUCE_WOOD.defaultBlockState();
		for (int d = -1; d <= 1; d++) {
			BlockPos row = mid.relative(open, d);
			for (int s : new int[]{-1, 1}) {
				put(level, row.relative(side, 2 * s), twigs);
				put(level, row.relative(side, s).above(), d == 0 ? bough : twigs);
			}
			put(level, row.above(2), Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, open.getAxis()));
			if (d < 0) for (int s = -1; s <= 1; s++) put(level, row.relative(side, s), twigs);
			else for (int s : new int[]{-1, 1}) put(level, row.relative(side, s), Blocks.MOSS_CARPET.defaultBlockState());
		}
		put(level, mid.relative(open, -1).above(), twigs);
	}

	private static void folk(ServerLevel level, BlockPos fire, Feral.Kind kind, int n) {
		for (int i = 0; i < n; i++) {
			Feral t = FOLK.get(kind).create(level, EntitySpawnReason.EVENT);
			if (t == null) return;
			int x = level.getRandom().nextInt(5) - 2, z = 2 + level.getRandom().nextInt(2);
			t.snapTo(fire.getX() + 0.5 + x, fire.getY(), fire.getZ() + 0.5 + z, level.getRandom().nextFloat() * 360, 0);
			t.finalizeSpawn(level, level.getCurrentDifficultyAt(fire), EntitySpawnReason.EVENT, null);
			t.livesAt(fire);
			level.addFreshEntity(t);
		}
	}

	/** Without its alpha the camp is lost, and its fire goes out. */
	static void alphaFell(ServerLevel level, BlockPos at) {
		Camp c = camp(level, at);
		if (c == null || !c.hostile()) return;
		keep(level, at, new Camp(at, false, true, c.raids, c.last));
		if (level.getBlockState(at).is(BONFIRE)) level.setBlockAndUpdate(at, BONFIRE.defaultBlockState().setValue(BonfireBlock.FIRE, 0));
		level.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 2, 0.7F);
		tell(level, at, say("alpha"));
	}

	/** Somebody lit a bonfire: a camp of theirs that was beaten is theirs from now on. */
	static void lit(ServerLevel level, BlockPos at) {
		keep(level, at, new Camp(at.immutable(), true, false, 0, 0));
		level.playSound(null, at, SoundEvents.RAID_HORN.value(), SoundSource.BLOCKS, 16, 1);
		tell(level, at, say("yours"));
	}

	static void gone(ServerLevel level, BlockPos at) {
		if (camp(level, at) != null) keep(level, at, null);
	}

	private static void tell(ServerLevel level, BlockPos at, Component what) {
		for (ServerPlayer p : level.players()) if (p.blockPosition().distSqr(at) < 64 * 64) p.displayClientMessage(what, false);
	}

	// ---------------------------------------------------------------- raids

	/** At home is where a fire burns or a bed stands that somebody wakes up in. */
	public static boolean atHome(ServerLevel level, ServerPlayer p) {
		var bed = p.getRespawnConfig();
		if (bed != null && bed.respawnData().dimension() == level.dimension() && bed.respawnData().pos().distSqr(p.blockPosition()) < 32 * 32) return true;
		return Beast.campfire(level, p.blockPosition(), 16) != null;
	}

	/** Bigger every time, and more of them when they are hungry. */
	public static int strength(int before, boolean winter) {
		return 2 + Math.min(3, before) + (winter ? 2 : 0);
	}

	/** Days between two raids. */
	private static int rest(boolean winter) {
		return winter ? 1 : 3;
	}

	/** The nearest camp that would raid this place, and is ready to. */
	public static @Nullable Camp ready(ServerLevel level, BlockPos home) {
		Camp best = null;
		boolean winter = Winter.cold(level, home);
		for (Camp c : camps(level)) {
			double d = c.at.distSqr(home);
			if (c.hostile() && d < REACH * REACH && level.getGameTime() - c.last >= (long) rest(winter) * DAY && (best == null || d < best.at.distSqr(home))) best = c;
		}
		return best;
	}

	/** The screams begin. */
	public static void raid(ServerLevel level, ServerPlayer p, Camp c) {
		keep(level, c.at, new Camp(c.at, false, false, c.raids + 1, level.getGameTime()));
		raids.put(p.getUUID(), new Raid(p.blockPosition(), c.at));
		tell(level, p.blockPosition(), say("screams." + age(p)));
	}

	public static List<Feral> arrive(ServerLevel level, BlockPos home, int n) {
		return arrive(level, home, n, age(level, home));
	}

	/** An army of the Iron Age comes on horseback. */
	private static void mount(ServerLevel level, Feral rider) {
		var horse = EntityType.HORSE.create(level, EntitySpawnReason.JOCKEY);
		if (horse == null) return;
		horse.snapTo(rider.getX(), rider.getY(), rider.getZ(), rider.getYRot(), 0);
		horse.finalizeSpawn(level, level.getCurrentDifficultyAt(rider.blockPosition()), EntitySpawnReason.JOCKEY, null);
		horse.setAge(0);
		horse.setTamed(true);
		horse.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE));
		level.addFreshEntity(horse);
		rider.startRiding(horse, true, false);
	}

	public static List<Feral> arrive(ServerLevel level, BlockPos home, int n, int age) {
		List<Feral> came = new ArrayList<>();
		RandomSource random = level.getRandom();
		double turn = random.nextDouble() * Math.PI * 2;
		for (int i = 0; i < n * 12 && came.size() < n; i++) {
			// After a while from any side.
			double a = turn + (random.nextDouble() - 0.5) * (i < n * 6 ? 0.7 : 6.3), out = 26 + random.nextDouble() * 12;
			int x = (int) Math.floor(home.getX() + Math.cos(a) * out), z = (int) Math.floor(home.getZ() + Math.sin(a) * out);
			if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
			BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (Math.abs(at.getY() - home.getY()) > 20 || !level.getFluidState(at.below()).isEmpty() || !level.noCollision(new AABB(at).inflate(0.1, 0, 0.1).expandTowards(0, 1, 0).move(0, 0.1, 0))) continue;
			Feral t = FOLK.get(Feral.Kind.of(age, came.size() % 3 == 2 || age == 2 && came.size() % 3 == 0 ? Feral.Role.SHOOTER : Feral.Role.FIGHTER)).create(level, EntitySpawnReason.EVENT);
			if (t == null) break;
			t.snapTo(x + 0.5, at.getY(), z + 0.5, random.nextFloat() * 360, 0);
			t.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.EVENT, null);
			t.raid(home);
			if (!level.addFreshEntity(t)) continue;
			came.add(t);
			if (t.kind == Feral.Kind.HORSE_ARCHER) mount(level, t);
		}
		return came;
	}

	/** What is heard before they come. */
	private static net.minecraft.sounds.SoundEvent heard(int age) {
		return switch (age) {
			case 0 -> SoundEvents.FOX_SCREECH;
			case 1 -> SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value();
			case 2 -> SoundEvents.HORSE_GALLOP;
			case 6 -> SoundEvents.IRON_GOLEM_STEP;
			default -> dev.livingseasons.gun.Guns.SOUNDS.get(age == 3 ? "pistol" : age == 4 ? "smg" : "rifle");
		};
	}

	private static void go(ServerLevel level) {
		for (var it = raids.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			Raid r = e.getValue();
			if (r.screams > 0) {
				if (r.screams % 45 == 0) {
					BlockPos from = r.home.offset((int) Math.signum(r.camp.getX() - r.home.getX()) * 12, 0, (int) Math.signum(r.camp.getZ() - r.home.getZ()) * 12);
					level.playSound(null, from, heard(age(level, r.home)), SoundSource.HOSTILE, 4, 0.55F + level.getRandom().nextFloat() * 0.3F);
				}
				if (--r.screams > 0) continue;
				Camp c = camp(level, r.camp);
				ServerPlayer p = level.getServer().getPlayerList().getPlayer(e.getKey());
				if (c == null || !c.hostile() || p == null || p.level() != level || level.getDifficulty() == Difficulty.PEACEFUL) {
					it.remove();
					continue;
				}
				BlockPos home = p.blockPosition();
				int age = age(p);
				r.out.addAll(arrive(level, home, strength(c.raids - 1, Winter.cold(level, home)) + age / 2, age));
				tell(level, home, say(r.out.isEmpty() ? "over" : "raid", age));
				if (r.out.isEmpty()) it.remove();
			} else if (level.getGameTime() % 20 == 0 && r.out.stream().noneMatch(t -> t.isAlive() && !t.isRemoved())) {
				tell(level, r.home, say("over", r.out.getFirst().kind.age));
				it.remove();
			}
		}
	}

	public static void tick(ServerLevel level) {
		go(level);
		if (level.getGameTime() % EVERY != 50 || level.getGameTime() < DAY || !SeasonConfig.INSTANCE.feralPeople || level.getDifficulty() == Difficulty.PEACEFUL) return;
		if (!level.getGameRules().get(GameRules.SPAWN_MOBS) || !level.getGameRules().get(GameRules.SPAWN_MONSTERS)) return;
		RandomSource random = level.getRandom();
		for (ServerPlayer p : level.players()) {
			if (p.isSpectator() || p.isCreative()) continue;
			BlockPos at = p.blockPosition();
			if (random.nextFloat() < SETTLES && camps(level).stream().noneMatch(c -> !c.yours && c.at.distSqr(at) < APART * APART) && level.canSeeSky(BlockPos.containing(p.getEyePosition()))) {
				Camp c = settle(level, p, 48, 80, 8);
				if (c != null) {
					int dx = c.at.getX() - at.getX(), dz = c.at.getZ() - at.getZ();
					tell(level, at, say("found." + (Math.abs(dz) > Math.abs(dx) ? dz < 0 ? 0 : 2 : dx > 0 ? 1 : 3), age(p)));
				}
				continue;
			}
			// From the Bronze Age on some of them are also about at night by themselves.
			if (age(p) > 0 && level.isDarkOutside() && random.nextFloat() < ROAMS && !raids.containsKey(p.getUUID()) && !safe(level, at) && level.canSeeSky(at) && level.getEntitiesOfClass(Feral.class, new AABB(at).inflate(64), Feral::isAlive).size() < 2 + age(p) / 2)
				arrive(level, at, 2 + age(p) / 3, age(p));
			if (!level.isDarkOutside() || level.getGameTime() < 2 * DAY || raids.containsKey(p.getUUID()) || random.nextFloat() >= RAIDS || safe(level, at)) continue;
			Camp c = ready(level, at);
			if (c != null && atHome(level, p)) raid(level, p, c);
		}
	}
}
