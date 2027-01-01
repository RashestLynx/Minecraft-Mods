package dev.livingseasons.invent;

import com.google.gson.JsonParser;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.invent.Device.Kind;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** What people invented, age by age: plow and sundial, steam engine and telegraph, photo camera, generator, light bulb, radio and record player, security camera, computer and drone. */
public final class Invent {
	public static final Map<Kind, Block> DEVICES = new EnumMap<>(Kind.class);
	public static final Item PLOW = item("plow", Plow::new, new Item.Properties());
	public static final Item DRONE = item("scout_drone", Scout::new, new Item.Properties().durability(60).repairable(TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/drone"))));
	public static final List<Item> RECORDS = List.of(record("cave_stomp"), record("iron_road"), record("neon_night"));
	public static final EntityType<Flying> FLYING = Registry.register(BuiltInRegistries.ENTITY_TYPE, LivingSeasons.id("scout_drone"),
		EntityType.Builder.<Flying>of(Flying::new, MobCategory.MISC).noLootTable().noSave().sized(0.6F, 0.3F).clientTrackingRange(8).updateInterval(2).build(ResourceKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("scout_drone"))));
	/** How far a drone sees, for how long what it saw glows, and how long it has to rest. */
	public static final int FAR = 64, GLOWS = 200, RESTS = 400;
	private static Map<Identifier, Identifier> melts;

	static {
		for (Kind k : Kind.values()) {
			boolean wood = k == Kind.TELEGRAPH || k == Kind.RADIO || k == Kind.RECORD_PLAYER, glass = k == Kind.LIGHT_BULB, lit = k == Kind.STEAM_ENGINE || k == Kind.GENERATOR || k == Kind.COMPUTER || k == Kind.RECORD_PLAYER || glass;
			int light = k == Kind.STEAM_ENGINE ? 10 : glass ? 15 : k == Kind.RECORD_PLAYER ? 0 : 7;
			BlockBehaviour.Properties p = BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(glass ? 0.3F : 2, 4).noOcclusion().sound(glass ? SoundType.GLASS : wood ? SoundType.WOOD : k == Kind.SUNDIAL ? SoundType.STONE : SoundType.IRON);
			if (lit) p.lightLevel(s -> s.getValue(Device.LIT) ? light : 0);
			Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(k.id())), q -> lit ? new Device.Lit(q, k) : new Device(q, k), p);
			Items.registerBlock(b);
			DEVICES.put(k, b);
		}
	}

	private Invent() {
	}

	static Item item(String name, Function<Item.Properties, Item> make, Item.Properties p) {
		return Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), make, p);
	}

	private static Item record(String name) {
		SoundEvent s = SoundEvent.createVariableRangeEvent(LivingSeasons.id("record_" + name));
		Registry.register(BuiltInRegistries.SOUND_EVENT, s.location(), s);
		return item("record_" + name, Item::new, new Item.Properties().stacksTo(1).jukeboxPlayable(ResourceKey.create(Registries.JUKEBOX_SONG, LivingSeasons.id(name))));
	}

	/** Raw metal, and what the steam engine makes of it. */
	public static Map<Identifier, Identifier> melts() {
		if (melts != null) return melts;
		Map<Identifier, Identifier> all = new HashMap<>();
		try (var in = new InputStreamReader(Invent.class.getResourceAsStream("/data/living_seasons/invent/melts.json"), StandardCharsets.UTF_8)) {
			JsonParser.parseReader(in).getAsJsonObject().asMap().forEach((k, v) -> all.put(Identifier.parse(k), Identifier.parse(v.getAsString())));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return melts = Map.copyOf(all);
	}

	public static void init() {
		Spot.init();
		Photos.init();
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> Machines.stop());
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			e.accept(PLOW);
			e.accept(DRONE);
			e.accept(Photos.CAMERA);
			RECORDS.forEach(e::accept);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> DEVICES.values().forEach(e::accept));
	}

	/** A hoe for nine blocks at once: three rows, three long. */
	static class Plow extends HoeItem {
		Plow(Properties p) {
			super(new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 900, 6, 1.5F, 14, TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/plow"))), -1.5F, -1.5F, p);
		}

		@Override
		public InteractionResult useOn(UseOnContext c) {
			Player p = c.getPlayer();
			if (p == null || p.isShiftKeyDown()) return super.useOn(c);
			Direction to = c.getHorizontalDirection(), side = to.getClockWise();
			InteractionResult any = InteractionResult.PASS;
			for (int far = 0; far < 3; far++) for (int s = -1; s <= 1; s++) {
				if (c.getItemInHand().isEmpty()) return any;
				BlockPos q = c.getClickedPos().relative(to, far).relative(side, s);
				// Up and down with the ground, one step at most.
				if (!c.getLevel().getBlockState(q.above()).isAir() && c.getLevel().getBlockState(q.above(2)).isAir()) q = q.above();
				else if (c.getLevel().getBlockState(q).isAir()) q = q.below();
				InteractionResult r = super.useOn(new UseOnContext(c.getLevel(), p, c.getHand(), c.getItemInHand(), new BlockHitResult(Vec3.atCenterOf(q).add(0, 0.5, 0), Direction.UP, q, false)));
				if (r.consumesAction()) any = r;
			}
			return any;
		}
	}

	/** Flies up, and what is dangerous glows for a while. */
	static class Scout extends Item {
		Scout(Properties p) {
			super(p);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			if (!(level instanceof ServerLevel l) || !(p instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
			if (!l.canSeeSky(p.blockPosition().above())) {
				p.displayClientMessage(Machines.text("roof"), true);
				return InteractionResult.FAIL;
			}
			p.getCooldowns().addCooldown(p.getItemInHand(hand), RESTS);
			p.getItemInHand(hand).hurtAndBreak(1, p, hand);
			Flying f = new Flying(FLYING, l);
			f.setPos(p.getX(), p.getEyeY(), p.getZ());
			l.addFreshEntity(f);
			l.playSound(null, p.blockPosition(), SoundEvents.BEE_LOOP, SoundSource.PLAYERS, 1, 1.8F);
			scout(l, sp);
			return InteractionResult.SUCCESS;
		}
	}

	/** Says what is around, the nearest first with its way. */
	static List<LivingEntity> scout(ServerLevel level, ServerPlayer p) {
		List<LivingEntity> all = Machines.enemies(level, p.position(), FAR);
		if (all.isEmpty()) p.sendSystemMessage(Machines.text("clear", FAR));
		else p.sendSystemMessage(Machines.text("enemies", FAR, Machines.count(all)));
		for (LivingEntity e : all) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOWS, 0, false, false));
		for (LivingEntity e : all.subList(0, Math.min(3, all.size()))) p.sendSystemMessage(Component.literal("- ").append(Machines.text("one", e.getType().getDescription(), Math.round(e.distanceTo(p)), Machines.text(way(e.getX() - p.getX(), e.getZ() - p.getZ())))));
		return all;
	}

	/** n, ne, e and so on. North is where z gets smaller. */
	public static String way(double x, double z) {
		return List.of("n", "ne", "e", "se", "s", "sw", "w", "nw").get(Math.floorMod(Math.round(Math.toDegrees(Math.atan2(x, -z)) / 45), 8));
	}

	/** Only to look at: up, around for a while, and down again. */
	public static class Flying extends ThrowableItemProjectile {
		public Flying(EntityType<? extends Flying> type, Level level) {
			super(type, level);
			noPhysics = true;
			setNoGravity(true);
		}

		@Override
		protected Item getDefaultItem() {
			return DRONE;
		}

		@Override
		public void tick() {
			baseTick();
			if (level().isClientSide()) return;
			double up = tickCount < 40 ? 0.25 : tickCount > 160 ? -0.25 : 0, a = tickCount / 12.0;
			setPos(getX() + (up == 0 ? Math.cos(a) * 0.35 : 0), getY() + up, getZ() + (up == 0 ? Math.sin(a) * 0.35 : 0));
			if (tickCount > 200) discard();
		}
	}
}
