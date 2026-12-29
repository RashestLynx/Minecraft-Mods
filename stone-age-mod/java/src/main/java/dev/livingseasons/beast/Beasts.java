package dev.livingseasons.beast;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.world.Winter;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The animals that hunt people, and what they leave behind. They do not come with the game's own monsters: every few
 * seconds each player has a small chance that some turn up out of sight, a larger one after dark.
 */
public class Beasts {
	public static final SoundEvent HOWL = sound("howl"), ROAR = sound("roar"), WHISPER = sound("whisper"), LAUGH = sound("laugh"), TRUMPET = sound("trumpet");

	public static final EntityType<DireWolf> DIRE_WOLF = type("dire_wolf", EntityType.Builder.of(DireWolf::new, MobCategory.MONSTER).sized(0.9F, 1.15F).eyeHeight(1));
	public static final EntityType<Sabertooth> SABERTOOTH = type("sabertooth", EntityType.Builder.of(Sabertooth::new, MobCategory.MONSTER).sized(1.1F, 1.25F).eyeHeight(1.1F).passengerAttachments(new Vec3(0, 1.2, -0.05)));
	public static final EntityType<CaveBear> CAVE_BEAR = type("cave_bear", EntityType.Builder.of(CaveBear::new, MobCategory.MONSTER).sized(1.5F, 1.6F).eyeHeight(1.2F));
	public static final EntityType<NightStalker> NIGHT_STALKER = type("night_stalker", EntityType.Builder.of(NightStalker::new, MobCategory.MONSTER).sized(0.8F, 1.3F).eyeHeight(1.2F));
	public static final EntityType<Hyena> HYENA = type("hyena", EntityType.Builder.of(Hyena::new, MobCategory.MONSTER).sized(0.9F, 1.2F).eyeHeight(1.1F));
	public static final EntityType<Mammoth> MAMMOTH = type("mammoth", EntityType.Builder.of(Mammoth::new, MobCategory.MONSTER).sized(2.2F, 2.7F).eyeHeight(2).passengerAttachments(new Vec3(0, 2.15, -0.45)));

	/** The giant of each season. */
	public static final Map<Giant.Kind, EntityType<Giant>> GIANTS = new EnumMap<>(Giant.Kind.class);

	static {
		giant(Giant.Kind.STORM_WOLF, 0.9F, 1.15F);
		giant(Giant.Kind.EMBER_SABERTOOTH, 1.1F, 1.25F);
		giant(Giant.Kind.ELDER_BEAR, 1.5F, 1.6F);
		giant(Giant.Kind.FROST_MAMMOTH, 2.2F, 2.7F);
	}

	private static void giant(Giant.Kind kind, float wide, float tall) {
		GIANTS.put(kind, type(kind.getSerializedName(), EntityType.Builder.<Giant>of((t, l) -> new Giant(t, l, kind), MobCategory.MONSTER).sized(wide, tall).eyeHeight(tall * 0.8F)));
	}

	private static final ToolMaterial TOOTH = new ToolMaterial(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 160, 3, 1, 5, TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/fang")));
	public static final Item FANG = item("fang", Item::new, new Item.Properties());
	public static final Item FANG_DAGGER = item("fang_dagger", Item::new, new Item.Properties().sword(TOOTH, 3, -1.6F));
	private static final ToolMaterial IVORY = new ToolMaterial(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 240, 3, 1, 5, TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/tusk")));
	public static final Item TUSK = item("tusk", Item::new, new Item.Properties());
	public static final Item WOLF_PELT = item("wolf_pelt", Item::new, new Item.Properties());
	public static final Item BEAR_PELT = item("bear_pelt", Item::new, new Item.Properties());
	public static final Item MAMMOTH_WOOL = item("mammoth_wool", Item::new, new Item.Properties());
	/** Slow, but nothing of the Stone Age hits harder. */
	public static final Item TUSK_CLUB = item("tusk_club", Item::new, new Item.Properties().sword(IVORY, 7, -3.1F));
	public static final Item GAME_MEAT = item("game_meat", Item::new, new Item.Properties().food(new FoodProperties.Builder().nutrition(3).saturationModifier(0.3F).build()));
	public static final Item COOKED_GAME_MEAT = item("cooked_game_meat", Item::new, new Item.Properties().food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.8F).build()));

	/** Ticks between two looks around, and how many may be near one player by day and by night. */
	private static final int EVERY = 200, BY_DAY = 3, BY_NIGHT = 8, AROUND = 80;
	private static final float DAY_CHANCE = 0.05F, NIGHT_CHANCE = 0.22F, CAVE_CHANCE = 0.05F;

	private static SoundEvent sound(String name) {
		var id = LivingSeasons.id("beast." + name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	private static <T extends Beast> EntityType<T> type(String name, EntityType.Builder<T> b) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, b.clientTrackingRange(8).build(key));
	}

	private static Item item(String name, Function<Item.Properties, Item> make, Item.Properties props) {
		return Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), make, props);
	}

	public static void init() {
		Bola.init();
		FabricDefaultAttributeRegistry.register(DIRE_WOLF, DireWolf.attributes());
		FabricDefaultAttributeRegistry.register(SABERTOOTH, Sabertooth.attributes());
		FabricDefaultAttributeRegistry.register(CAVE_BEAR, CaveBear.attributes());
		FabricDefaultAttributeRegistry.register(NIGHT_STALKER, NightStalker.attributes());
		FabricDefaultAttributeRegistry.register(HYENA, Hyena.attributes());
		FabricDefaultAttributeRegistry.register(MAMMOTH, Mammoth.attributes());
		GIANTS.forEach((k, t) -> FabricDefaultAttributeRegistry.register(t, Giant.attributes(k)));
		Giants.init();
		ScoutOwl.init();
		List<Item> eggs = new ArrayList<>();
		List<EntityType<? extends Beast>> all = new ArrayList<>(List.of(DIRE_WOLF, SABERTOOTH, CAVE_BEAR, NIGHT_STALKER, HYENA, MAMMOTH));
		all.addAll(GIANTS.values());
		for (EntityType<? extends Beast> t : all)
			eggs.add(item(BuiltInRegistries.ENTITY_TYPE.getKey(t).getPath() + "_spawn_egg", SpawnEggItem::new, new Item.Properties().spawnEgg(t)));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(e -> eggs.forEach(e::accept));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(e -> {
			e.accept(FANG);
			e.accept(TUSK);
			e.accept(WOLF_PELT);
			e.accept(BEAR_PELT);
			e.accept(MAMMOTH_WOOL);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(e -> {
			e.accept(FANG_DAGGER);
			e.accept(TUSK_CLUB);
			e.accept(Bola.ITEM);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(e -> {
			e.accept(GAME_MEAT);
			e.accept(COOKED_GAME_MEAT);
		});
	}

	/** A night with teeth: dark outside, and the setting is on. */
	public static boolean night(Level level) {
		return SeasonConfig.INSTANCE.darkNights && level.dimension() == Level.OVERWORLD && level.isDarkOutside();
	}

	public static void tick(ServerLevel level) {
		Giants.tick(level);
		dev.livingseasons.horse.WildHerds.tick(level);
		if (level.getGameTime() % EVERY != 0 || level.getDifficulty() == Difficulty.PEACEFUL) return;
		SeasonConfig config = SeasonConfig.INSTANCE;
		if (!config.predators && !config.darkNights || !level.getGameRules().get(GameRules.SPAWN_MOBS) || !level.getGameRules().get(GameRules.SPAWN_MONSTERS)) return;
		RandomSource random = level.getRandom();
		for (ServerPlayer p : level.players()) {
			if (p.isSpectator() || dev.livingseasons.feral.Ferals.safe(level, p.blockPosition())) continue;
			boolean night = night(level), first = level.getGameTime() < 24000;
			// The very first night is a gentle one.
			int most = !night || first ? BY_DAY : BY_NIGHT;
			// A peaceful herd keeps no hunters away, nor do tame ones.
			List<Beast> around = level.getEntitiesOfClass(Beast.class, p.getBoundingBox().inflate(AROUND), b -> !(b instanceof Companion c && c.tame()));
			long herd = around.stream().filter(b -> b instanceof Mammoth).count();
			if (around.size() - herd >= most) continue;
			boolean below = level.getBrightness(LightLayer.SKY, p.blockPosition()) == 0 && p.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()) - 8;
			if (below) {
				if (!config.predators || random.nextFloat() >= CAVE_CHANCE) continue;
				BlockPos at = cave(level, p, random);
				if (at != null) bring(level, CAVE_BEAR, at, 1);
				continue;
			}
			if (random.nextFloat() >= (night ? NIGHT_CHANCE : DAY_CHANCE)) continue;
			boolean hungry = Winter.cold(level, p.blockPosition());
			BlockPos at = spot(level, p, random, near(hungry), hungry ? 34 : 48);
			if (at == null) continue;
			EntityType<? extends Beast> kind = pick(level.getBiome(at), hungry, night, config, random);
			if (kind == null || kind == MAMMOTH && (herd > 0 || !fits(level, at, near(hungry), MAMMOTH))) continue;
			int n = kind == DIRE_WOLF ? first ? 2 : 2 + random.nextInt(hungry ? 4 : 3) : kind == HYENA ? first ? 2 : 3 + random.nextInt(2) : kind == MAMMOTH ? 2 + random.nextInt(2) : 1;
			bring(level, kind, at, Math.min(n, most));
		}
	}

	private static int near(boolean hungry) {
		return hungry ? 18 : 26;
	}

	/** Who lives here and is out at this hour. */
	public static @Nullable EntityType<? extends Beast> pick(Holder<Biome> biome, boolean hungry, boolean night, SeasonConfig config, RandomSource random) {
		if (biome.is(ConventionalBiomeTags.IS_MUSHROOM)) return null;
		boolean snowy = hungry || biome.is(ConventionalBiomeTags.IS_SNOWY), woods = biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA);
		boolean open = biome.is(ConventionalBiomeTags.IS_PLAINS) || biome.is(BiomeTags.IS_SAVANNA);
		List<EntityType<? extends Beast>> all = new ArrayList<>();
		if (config.predators) {
			for (int i = snowy || woods ? night || hungry ? 4 : 1 : night && open ? 2 : 0; i > 0; i--) all.add(DIRE_WOLF);
			for (int i = snowy || open ? 2 : 0; i > 0; i--) all.add(SABERTOOTH);
			if (woods || biome.is(BiomeTags.IS_MOUNTAIN)) all.add(CAVE_BEAR);
			if (night && (biome.is(ConventionalBiomeTags.IS_DESERT) || biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS))) for (int i = 0; i < 5; i++) all.add(HYENA);
			// They stay in the lands of snow, whatever the season.
			if (biome.is(ConventionalBiomeTags.IS_SNOWY) && !biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_RIVER)) for (int i = 0; i < 2; i++) all.add(MAMMOTH);
		}
		if (night) for (int i = 0; i < 3; i++) all.add(NIGHT_STALKER);
		return all.isEmpty() ? null : all.get(random.nextInt(all.size()));
	}

	/** Natural ground out in the open and away from any light, this far from the player and not near anybody else. */
	private static @Nullable BlockPos spot(ServerLevel level, ServerPlayer p, RandomSource random, int near, int far) {
		return spot(level, p, random, near, far, CAVE_BEAR, 8);
	}

	public static @Nullable BlockPos spot(ServerLevel level, net.minecraft.world.entity.player.Player p, RandomSource random, int near, int far, EntityType<? extends Beast> kind, int tries) {
		for (int i = 0; i < tries; i++) {
			double turn = random.nextDouble() * Math.PI * 2, out = near + random.nextDouble() * (far - near);
			int x = (int) Math.floor(p.getX() + Math.cos(turn) * out), z = (int) Math.floor(p.getZ() + Math.sin(turn) * out);
			if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
			BlockPos at = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (Math.abs(at.getY() - p.getY()) < 24 && fits(level, at, near, kind)) return at;
		}
		return null;
	}

	private static @Nullable BlockPos cave(ServerLevel level, ServerPlayer p, RandomSource random) {
		for (int i = 0; i < 24; i++) {
			BlockPos at = p.blockPosition().offset(random.nextInt(49) - 24, random.nextInt(9) - 4, random.nextInt(49) - 24);
			for (int k = 0; k < 6 && level.getBlockState(at.below()).isAir(); k++) at = at.below();
			if (level.hasChunkAt(at) && level.getBrightness(LightLayer.SKY, at) == 0 && fits(level, at, 14)) return at;
		}
		return null;
	}

	private static final TagKey<net.minecraft.world.level.block.Block> GROUND = TagKey.create(Registries.BLOCK, LivingSeasons.id("natural_ground"));

	/** Whether something as big as a bear could stand here without being seen to appear. */
	public static boolean fits(ServerLevel level, BlockPos at, int near) {
		return fits(level, at, near, CAVE_BEAR);
	}

	/** A giant steps over what is one block high. */
	private static boolean fits(ServerLevel level, BlockPos at, int near, EntityType<? extends Beast> kind) {
		boolean giant = GIANTS.containsValue(kind);
		double half = giant ? 1.7 : kind == MAMMOTH ? 1.2 : 0.7, tall = giant ? 4.3 : kind == MAMMOTH ? 2.8 : 1.6;
		BlockState under = level.getBlockState(at.below());
		if (!under.is(GROUND) || under.is(BlockTags.LEAVES) || !level.getFluidState(at).isEmpty() || level.getBrightness(LightLayer.BLOCK, at) > 0) return false;
		if (level.hasNearbyAlivePlayer(at.getX(), at.getY(), at.getZ(), near * 0.9)) return false;
		Vec3 feet = feet(level, at);
		return level.noCollision(new AABB(feet.x - half, feet.y + (giant ? 1.05 : 0.05), feet.z - half, feet.x + half, feet.y + tall, feet.z + half)) && Beast.campfire(level, at, 12) == null;
	}

	/** On top of the snow that may lie here. */
	private static Vec3 feet(ServerLevel level, BlockPos at) {
		var shape = level.getBlockState(at).getCollisionShape(level, at);
		return new Vec3(at.getX() + 0.5, at.getY() + (shape.isEmpty() ? 0 : shape.max(net.minecraft.core.Direction.Axis.Y)), at.getZ() + 0.5);
	}

	/** Puts them there. The first wolf of a pack leads it. The last of three mammoths is a calf, and so is one wolf in some of the bigger packs. */
	public static List<Beast> bring(ServerLevel level, EntityType<? extends Beast> kind, BlockPos at, int n) {
		List<Beast> came = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			BlockPos here = i == 0 ? at : beside(level, at, kind);
			Beast b = kind.create(level, EntitySpawnReason.NATURAL);
			if (b == null) break;
			Vec3 feet = feet(level, here);
			b.snapTo(feet.x, feet.y, feet.z, level.getRandom().nextFloat() * 360, 0);
			b.finalizeSpawn(level, level.getCurrentDifficultyAt(here), EntitySpawnReason.NATURAL, null);
			if (i == 0 && n > 1 && b instanceof DireWolf w) w.lead();
			if (i == 2 && b instanceof Mammoth m) m.young();
			if (i == 3 && b instanceof DireWolf w && level.getRandom().nextInt(2) == 0) w.young();
			if (level.addFreshEntity(b)) came.add(b);
		}
		return came;
	}

	private static BlockPos beside(ServerLevel level, BlockPos at, EntityType<? extends Beast> kind) {
		int far = kind == MAMMOTH ? 6 : 3;
		for (int i = 0; i < 6; i++) {
			int x = at.getX() + level.getRandom().nextInt(2 * far + 1) - far, z = at.getZ() + level.getRandom().nextInt(2 * far + 1) - far;
			BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
			if (Math.abs(p.getY() - at.getY()) < 4 && fits(level, p, 10, kind)) return p;
		}
		return at;
	}
}
