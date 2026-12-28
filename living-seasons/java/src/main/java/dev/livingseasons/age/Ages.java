package dev.livingseasons.age;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.world.SeasonEngine;
import dev.livingseasons.core.Season;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.lab.Chemistry;
import dev.livingseasons.metal.Metals;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A world can start in the Stone Age: bare hands fell no tree, and a fire has to be lit by hand. New worlds do, worlds
 * from before do not, and the settings change it at any time.
 */
public class Ages {
	private static final AttachmentType<Boolean> WORLD = AttachmentRegistry.createPersistent(LivingSeasons.id("stone_age"), Codec.BOOL);
	/** The same for each player, so that their own game knows it as well. */
	private static final AttachmentType<Boolean> PLAYER = AttachmentRegistry.create(LivingSeasons.id("in_stone_age"), b -> b.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly()));
	/** Has been told how to begin. */
	private static final AttachmentType<Boolean> MET = AttachmentRegistry.create(LivingSeasons.id("met_stone_age"), b -> b.persistent(Codec.BOOL).copyOnDeath());

	private static final Set<String> FURRY = Set.of("minecraft:cow", "minecraft:mooshroom", "minecraft:pig", "minecraft:sheep", "minecraft:goat", "deermod:deer", "deermod:reindeer");

	/** Has seen winter. */
	private static final AttachmentType<Boolean> WINTERED = AttachmentRegistry.create(LivingSeasons.id("wintered"), b -> b.persistent(Codec.BOOL).copyOnDeath());
	/** Having one of these reaches that step. */
	private static final Map<String, List<Item>> STEPS = new LinkedHashMap<>();

	private static final List<String> AGES = List.of("bronze", "iron", "steel", "electric", "modern", "atomic");

	/** This world plays like normal Minecraft. */
	private static final AttachmentType<Boolean> NORMAL = AttachmentRegistry.createPersistent(LivingSeasons.id("normal_minecraft"), Codec.BOOL);
	/** The same for each player, so that their own game knows it as well. */
	private static final AttachmentType<Boolean> PLAYS_NORMAL = AttachmentRegistry.create(LivingSeasons.id("plays_normal"), b -> b.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly()));

	private static ServerLevel overworld;
	private static boolean on;

	public static boolean on() {
		return on && !SeasonConfig.INSTANCE.normal;
	}

	/** What was chosen, which counts again once the world is played as survival. */
	public static boolean chosen() {
		return on;
	}

	/** Normal Minecraft, or survival. */
	public static void playNormal(boolean normal) {
		SeasonConfig.playNormal(normal);
		if (overworld == null) return;
		overworld.setAttached(NORMAL, normal);
		SeasonEngine.changed();
		for (ServerPlayer p : overworld.getServer().getPlayerList().getPlayers()) tell(p);
	}

	/** Works on both sides. */
	public static boolean normal(Player p) {
		return p.level().isClientSide() ? p.getAttachedOrElse(PLAYS_NORMAL, false) : SeasonConfig.INSTANCE.normal;
	}

	private static Item named(String id) {
		return BuiltInRegistries.ITEM.getValue(LivingSeasons.id(id));
	}

	/** fresh: this world was made a moment ago. */
	public static void start(ServerLevel level, boolean fresh) {
		overworld = level;
		STEPS.put("axe", List.of(StoneAge.FLINT_AXE));
		STEPS.put("hides", List.of(named("warm_leather_helmet"), named("warm_leather_chestplate"), named("warm_leather_leggings"), named("warm_leather_boots")));
		STEPS.put("meat", List.of(StoneAge.DRIED_MEAT));
		STEPS.put("bronze", List.of(Metals.of("bronze")));
		STEPS.put("iron", List.of(Items.IRON_INGOT));
		STEPS.put("steel", List.of(Metals.of("steel")));
		STEPS.put("electric", List.of(Chemistry.named("battery")));
		STEPS.put("modern", List.of(named("phone")));
		STEPS.put("atomic", List.of(named("nuclear_reactor")));
		if (fresh && !level.hasAttached(WORLD)) level.setAttached(WORLD, SeasonConfig.INSTANCE.newWorldsStartInStoneAge);
		on = level.getAttachedOrElse(WORLD, false);
		SeasonConfig.playNormal(level.getAttachedOrElse(NORMAL, false));
	}

	public static void set(boolean stone) {
		on = stone;
		if (overworld == null) return;
		overworld.setAttached(WORLD, stone);
		for (ServerPlayer p : overworld.getServer().getPlayerList().getPlayers()) tell(p);
	}

	public static void tell(ServerPlayer p) {
		boolean normal = SeasonConfig.INSTANCE.normal;
		if (p.getAttachedOrElse(PLAYS_NORMAL, false) != normal) p.setAttached(PLAYS_NORMAL, normal);
		if (p.getAttachedOrElse(PLAYER, false) != on()) p.setAttached(PLAYER, on());
		if (!on() || p.isCreative() || p.isSpectator()) return;
		reach(p, "stone");
		// The ages come one after the other. The small steps of the Stone Age come as they please.
		boolean next = true;
		for (var step : STEPS.entrySet()) {
			boolean age = AGES.contains(step.getKey());
			if (age && !next) break;
			for (Item i : step.getValue()) if (p.getInventory().contains(s -> s.is(i))) reach(p, step.getKey());
			if (age) next = reached(p, step.getKey());
		}
		Season season = SeasonClock.current.season();
		if (season == Season.WINTER) p.setAttached(WINTERED, true);
		else if (season == Season.SPRING && p.hasAttached(WINTERED)) reach(p, "winter");
		if (p.hasAttached(MET)) return;
		p.setAttached(MET, true);
		p.connection.send(new ClientboundSetTitlesAnimationPacket(20, 140, 30));
		p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("living_seasons.age.begin")));
		p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("living_seasons.age.stone")));
	}

	public static boolean reached(ServerPlayer p, String step) {
		AdvancementHolder a = p.level().getServer().getAdvancements().get(LivingSeasons.id("ages/" + step));
		return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
	}

	/** One more step on the way from the Stone Age to today. */
	public static void reach(ServerPlayer p, String step) {
		AdvancementHolder a = p.level().getServer().getAdvancements().get(LivingSeasons.id("ages/" + step));
		if (a != null && !p.getAdvancements().getOrStartProgress(a).isDone()) p.getAdvancements().award(a, "done");
	}

	/** Works on both sides. */
	public static boolean stone(Player p) {
		return !p.isCreative() && p.getAttachedOrElse(PLAYER, false);
	}

	private static final Set<Item> SOFT = Set.of(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.GOLDEN_PICKAXE, Items.COPPER_PICKAXE);

	private static boolean iron(BlockState s) {
		return s.is(BlockTags.IRON_ORES) || s.is(Blocks.RAW_IRON_BLOCK);
	}

	/** Iron ore under a pickaxe that it is too hard for. */
	public static boolean tooSoft(ItemStack tool, BlockState s) {
		return iron(s) && SOFT.contains(tool.getItem());
	}

	/** Trees need an axe, and iron a pickaxe of bronze or better. */
	public static boolean barred(Player p, BlockState s) {
		return (s.is(BlockTags.LOGS) && !p.getMainHandItem().is(ItemTags.AXES) || tooSoft(p.getMainHandItem(), s)) && stone(p);
	}

	private static void drop(ServerLevel level, BlockPos pos, Item what, int n) {
		Block.popResource(level, pos, new ItemStack(what, n));
	}

	public static void init() {
		AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> {
			BlockState s = level.getBlockState(pos);
			if (!level.isClientSide() && barred(player, s)) player.displayClientMessage(Component.translatable(iron(s) ? "living_seasons.age.iron" : "living_seasons.age.axe"), true);
			return InteractionResult.PASS;
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, s, be) -> !barred(player, s));
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, s, be) -> {
			if (!(level instanceof ServerLevel server) || player.isCreative()) return;
			ItemStack held = player.getMainHandItem();
			boolean stone = stone(player), knife = held.is(StoneAge.FLINT_KNIFE);
			var random = level.getRandom();
			if (s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN)) {
				if (knife || stone && random.nextFloat() < 0.4F) drop(server, pos, StoneAge.PLANT_FIBER, 1);
				if (knife) held.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
			}
			if (!stone) return;
			if (s.is(BlockTags.LEAVES) && !held.is(Items.SHEARS) && random.nextFloat() < 0.25F) drop(server, pos, Items.STICK, 1);
			if (s.is(Blocks.GRAVEL) && random.nextFloat() < 0.35F || s.is(BlockTags.DIRT) && random.nextFloat() < 0.06F) drop(server, pos, Items.FLINT, 1);
		});
		// A flint struck on a rock splits.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			BlockPos pos = hit.getBlockPos();
			BlockState s = level.getBlockState(pos);
			ItemStack held = player.getItemInHand(hand);
			if (player.isSpectator() || !held.is(Items.FLINT) || !rock(s)) return InteractionResult.PASS;
			if (level instanceof ServerLevel server) {
				held.consume(1, player);
				Block.popResourceFromFace(server, pos, hit.getDirection(), new ItemStack(StoneAge.FLINT_SHARD, 2));
				level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 0.8F, 0.7F);
			}
			return InteractionResult.SUCCESS;
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
			if (!(dead.level() instanceof ServerLevel level) || !(source.getEntity() instanceof Player p)) return;
			int n = hides(dead, p);
			if (n > 0) dead.spawnAtLocation(level, new ItemStack(StoneAge.HIDE, n));
		});
	}

	public static boolean rock(BlockState s) {
		return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.COBBLED_DEEPSLATE) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE);
	}

	/** One in the Stone Age, and one more for a knife. */
	private static int hides(LivingEntity dead, Player p) {
		if (dead.isBaby() || !FURRY.contains(BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString())) return 0;
		return (stone(p) ? 1 : 0) + (p.getMainHandItem().is(StoneAge.FLINT_KNIFE) ? 1 : 0);
	}
}
