package dev.livingseasons.space;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.air.Aircraft;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The moon as it is: a sixth of the weight, no air and so no sound, no fire and no plants, a black sky, a day that lasts eight of ours,
 * boiling in the sun and freezing in the dark. A suit with a tank, a sealed room, a tether or the rocket keep people alive.
 */
public class Moon {
	public static final ResourceKey<Level> MOON = ResourceKey.create(Registries.DIMENSION, LivingSeasons.id("moon"));
	public static final double GRAVITY = 0.165;
	/** Ticks from one noon to the next, and when the first one is. */
	public static final int DAY = 192000, NOON = 18000;
	/** Seconds a tank lasts, and ticks somebody can hold their breath. */
	public static final int TANK = 1200, BREATH = 300;
	public static final ResourceKey<DamageType> VACUUM = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("vacuum"));
	public static final TagKey<Item> SUIT = TagKey.create(Registries.ITEM, LivingSeasons.id("space_suit"));
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** Whether there is air around somebody on the moon. Their own computer has to know because of the silence. */
	public static final AttachmentType<Boolean> AIR = AttachmentRegistry.create(LivingSeasons.id("moon_air"), b -> b.syncWith(ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.targetOnly()));
	/** How many satellites this world has in orbit. Kept with the overworld. */
	private static final AttachmentType<Integer> SATELLITES = AttachmentRegistry.create(LivingSeasons.id("satellites"), b -> b.persistent(Codec.INT));

	private static final List<Block> GROUND = new ArrayList<>();
	public static final Block DUST = ground("moon_dust", 0.6F, SoundType.SAND, false), DARK_DUST = ground("dark_moon_dust", 0.6F, SoundType.SAND, false), ROCK = ground("moon_rock", 2, SoundType.STONE, true), ICE = ground("moon_ice", 1, SoundType.GLASS, true),
		TITANIUM = ground("moon_titanium_ore", 4, SoundType.STONE, true), IRON = ground("moon_iron_ore", 3, SoundType.STONE, true), ALUMINUM = ground("moon_aluminum_ore", 3, SoundType.STONE, true), SILICON = ground("moon_silicon_ore", 3, SoundType.STONE, true);

	public static final List<Item> PARTS = List.of(part("rocket_nose"), part("rocket_hull"), part("rocket_tank"), part("rocket_engine"), part("rocket_fins"));
	public static final Item SATELLITE = Aircraft.item("satellite", Item::new, 4), ROCKET_FUEL = Aircraft.item("rocket_fuel", Item::new, 16);
	public static final Item AIR_TANK = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("air_tank")), Item::new, new Item.Properties().durability(TANK));
	public static final List<Item> CLOTHES = suit();
	public static final SoundEvent BREATHES = Aircraft.sound("suit_breath");

	private static Item part(String name) {
		return Aircraft.item(name, Item::new, 16);
	}

	private static Block ground(String name, float hard, SoundType sound, boolean tool) {
		BlockBehaviour.Properties p = BlockBehaviour.Properties.of().mapColor(name.startsWith("dark") ? MapColor.COLOR_GRAY : MapColor.STONE).strength(hard, hard * 1.5F).sound(sound);
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), Block::new, tool ? p.requiresCorrectToolForDrops() : p);
		Items.registerBlock(b);
		GROUND.add(b);
		return b;
	}

	private static List<Item> suit() {
		ArmorMaterial m = new ArmorMaterial(20, Map.of(ArmorType.HELMET, 2, ArmorType.CHESTPLATE, 4, ArmorType.LEGGINGS, 3, ArmorType.BOOTS, 2), 10, SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0,
			TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/space")), ResourceKey.create(EquipmentAssets.ROOT_ID, LivingSeasons.id("space")));
		List<Item> all = new ArrayList<>();
		for (ArmorType t : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS))
{
			Item.Properties p = new Item.Properties().humanoidArmor(m, t);
			// One looks out through its visor.
			if (t == ArmorType.HELMET) p.component(net.minecraft.core.component.DataComponents.EQUIPPABLE, net.minecraft.world.item.equipment.Equippable.builder(t.getSlot())
				.setEquipSound(m.equipSound()).setAsset(m.assetId()).setCameraOverlay(LivingSeasons.id("misc/space_visor")).build());
			all.add(Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("space_" + t.getName())), Item::new, p));
		}
		return List.copyOf(all);
	}

	public static boolean on(Level level) {
		return level != null && level.dimension() == MOON;
	}

	/** How high the sun stands: 1 over the head, 0 at the horizon, below 0 at night. */
	public static double sun(long dayTime) {
		return Math.cos((Math.floorMod(dayTime, (long) DAY) - NOON) * 2 * Math.PI / DAY);
	}

	/** In °C. Nothing holds the warmth, so shade is as cold as night. */
	public static double temperature(ServerLevel level, BlockPos p) {
		if (Base.airAt(level, p) != null) return 21;
		double sun = sun(level.getDayTime());
		return sun > 0 && level.canSeeSky(p) ? -20 + 140 * Math.pow(sun, 0.25) : sun > 0 ? -100 : -150;
	}

	public static Component word(String key, Object... with) {
		return Component.translatable("living_seasons.space." + key, with);
	}

	public static void say(Player p, String key, Object... with) {
		p.displayClientMessage(word(key, with), true);
	}

	// ---------------------------------------------------------------- satellites

	public static int satellites(MinecraftServer server) {
		return server.overworld().getAttachedOrElse(SATELLITES, 0);
	}

	public static void satellites(MinecraftServer server, int now) {
		server.overworld().setAttached(SATELLITES, now);
	}

	// ---------------------------------------------------------------- breathing

	public static boolean suited(LivingEntity e) {
		for (EquipmentSlot s : WORN) if (!e.getItemBySlot(s).is(SUIT)) return false;
		return true;
	}

	/** The first tank with something in it. */
	public static ItemStack tank(Player p) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (s.is(AIR_TANK) && s.getDamageValue() < TANK) return s;
		}
		return ItemStack.EMPTY;
	}

	/** Ready to go outside. */
	public static boolean ready(Player p) {
		return p.hasInfiniteMaterials() || suited(p) && !tank(p).isEmpty();
	}

	/** Seconds of air in all tanks somebody carries. */
	public static int airLeft(Player p) {
		int all = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (s.is(AIR_TANK)) all += TANK - s.getDamageValue();
		}
		return all;
	}

	private static final Map<UUID, Integer> HOLDS = new ConcurrentHashMap<>();
	/** Whether they could breathe when it was last looked at. */
	private static final Map<UUID, Boolean> FINE = new ConcurrentHashMap<>();

	public static void breathe(ServerLevel level, ServerPlayer p) {
		UUID id = p.getUUID();
		if (p.hasInfiniteMaterials() || p.isSpectator() || !p.isAlive()) {
			HOLDS.remove(id);
			FINE.remove(id);
			if (!Boolean.TRUE.equals(p.getAttached(AIR))) p.setAttached(AIR, true);
			return;
		}
		if (p.tickCount % 20 == 0 || !FINE.containsKey(id)) FINE.put(id, second(level, p));
		int breath = Mth.clamp(HOLDS.getOrDefault(id, BREATH) + (FINE.get(id) ? 5 : -1), 0, BREATH);
		HOLDS.put(id, breath);
		p.setAirSupply(breath);
		if (breath == 0 && p.tickCount % 20 == 0) p.hurtServer(level, vacuum(level), 3);
	}

	/** Once a second: where the air comes from, if from anywhere. */
	private static boolean second(ServerLevel level, ServerPlayer p) {
		BlockPos eye = BlockPos.containing(p.getEyePosition());
		Base.Node room = Base.airAt(level, eye), line = room != null ? room : suited(p) ? Base.lineAt(level, p.position()) : null;
		boolean ship = p.getVehicle() instanceof Rocket;
		if (Boolean.TRUE.equals(p.getAttached(AIR)) != (room != null || ship)) p.setAttached(AIR, room != null || ship);
		if (line != null) {
			line.breathed(20);
			fill(p, line);
		}
		if (line != null || ship) return true;
		// The rover has air of its own to plug a suit into.
		if (suited(p) && p.getVehicle() instanceof dev.livingseasons.drive.Rover r && r.gives()) return true;
		if (!suited(p)) {
			say(p, "vacuum");
			return false;
		}
		ItemStack tank = tank(p);
		if (tank.isEmpty()) {
			say(p, "empty");
			return false;
		}
		tank.setDamageValue(tank.getDamageValue() + 1);
		int left = airLeft(p);
		if (left <= TANK / 8 && left % 10 == 0) {
			say(p, "low", Math.max(1, left * 100 / TANK));
			hear(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.7F, 1.8F);
		}
		if (p.tickCount / 20 % 4 == 0) hear(p, BREATHES, 0.5F, 1);
		return true;
	}

	/** Near a tether or in a room the tanks fill up again by themselves. */
	private static void fill(ServerPlayer p, Base.Node from) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack s = p.getInventory().getItem(i);
			if (!s.is(AIR_TANK) || s.getDamageValue() == 0) continue;
			int by = Math.min(60, Math.min(s.getDamageValue(), from.oxygen() / 20));
			s.setDamageValue(s.getDamageValue() - by);
			from.breathed(by * 20);
			return;
		}
	}

	/** Nobody else hears it. */
	private static void hear(ServerPlayer p, SoundEvent s, float loud, float pitch) {
		p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(s), SoundSource.MASTER, p.getX(), p.getEyeY(), p.getZ(), loud, pitch, p.getRandom().nextLong()));
	}

	public static DamageSource vacuum(ServerLevel level) {
		return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(VACUUM));
	}

	public static void tick(ServerLevel level) {
		if (!on(level)) return;
		for (ServerPlayer p : level.players()) breathe(level, p);
		if (level.getGameTime() % 40 != 0) return;
		List<LivingEntity> gasps = new ArrayList<>();
		for (Entity e : level.getAllEntities())
			if (e instanceof LivingEntity l && !(l instanceof Player) && !(l instanceof ArmorStand) && !l.getType().is(EntityTypeTags.UNDEAD) && !(l.getVehicle() instanceof Rocket) && !suited(l) && Base.airAt(level, BlockPos.containing(l.getEyePosition())) == null) gasps.add(l);
		for (LivingEntity l : gasps) l.hurtServer(level, vacuum(level), 4);
	}

	// ---------------------------------------------------------------- no fire, no plants

	private static boolean burns(ItemStack s) {
		if (s.is(Items.FLINT_AND_STEEL) || s.is(Items.FIRE_CHARGE)) return true;
		if (!(s.getItem() instanceof BlockItem i)) return false;
		Block b = i.getBlock();
		return b instanceof BaseTorchBlock && !(b instanceof RedstoneTorchBlock) || b instanceof CampfireBlock || b instanceof dev.livingfurniture.block.FirePitBlock || b instanceof LanternBlock || b instanceof AbstractCandleBlock;
	}

	private static boolean grows(ItemStack s) {
		if (!(s.getItem() instanceof BlockItem i)) return false;
		BlockState b = i.getBlock().defaultBlockState();
		return b.is(BlockTags.CROPS) || b.is(BlockTags.SAPLINGS) || b.is(BlockTags.FLOWERS);
	}

	public static void init() {
		MoonLand.init();
		Base.init();
		Rocket.init();
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			e.accept(Rocket.ROCKET_ITEM);
			PARTS.forEach(e::accept);
			for (Item i : List.of(ROCKET_FUEL, SATELLITE, AIR_TANK)) e.accept(i);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(e -> CLOTHES.forEach(e::accept));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS).register(e -> GROUND.forEach(e::accept));
		ServerTickEvents.END_WORLD_TICK.register(Moon::tick);
		UseBlockCallback.EVENT.register((p, level, hand, hit) -> {
			if (!on(level) || p.isSpectator()) return InteractionResult.PASS;
			ItemStack s = p.getItemInHand(hand);
			boolean furnace = level.getBlockState(hit.getBlockPos()).getBlock() instanceof AbstractFurnaceBlock && !p.isSecondaryUseActive(), fire = furnace || burns(s);
			if (!fire && !grows(s)) return InteractionResult.PASS;
			// Only the server knows where there is air.
			if (!(level instanceof ServerLevel l)) return InteractionResult.PASS;
			BlockPos at = hit.getBlockPos().relative(hit.getDirection());
			if (Base.airAt(l, at) != null) return InteractionResult.PASS;
			say(p, fire ? "nofire" : "nogrow");
			if (p instanceof ServerPlayer q) q.inventoryMenu.sendAllDataToRemote();
			return InteractionResult.FAIL;
		});
	}
}
