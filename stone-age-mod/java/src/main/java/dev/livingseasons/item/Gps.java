package dev.livingseasons.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.air.Aircraft;
import dev.livingseasons.drive.Car;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Keeps places, and shows the way to one of them: in the hand, in a car, and to the autopilot of an aircraft. */
public class Gps extends Item {
	public static final int MOST = 50, LONG = 24, NEAR = 8;
	/** The game draws slanted arrows too small to read. */
	private static final String[] ARROWS = {"↑", "↑→", "→", "↓→", "↓", "←↓", "←", "←↑"};

	public record Pin(String name, String world, int x, int z) {
		static final Codec<Pin> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("name").forGetter(Pin::name), Codec.STRING.fieldOf("world").forGetter(Pin::world), Codec.INT.fieldOf("x").forGetter(Pin::x), Codec.INT.fieldOf("z").forGetter(Pin::z)).apply(i, Pin::new));
		static final StreamCodec<ByteBuf, Pin> STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Pin::name, ByteBufCodecs.STRING_UTF8, Pin::world, ByteBufCodecs.INT, Pin::x, ByteBufCodecs.INT, Pin::z, Pin::new);

		public boolean in(Level l) {
			return world.equals(l.dimension().identifier().toString());
		}

		public double far(Player p) {
			return Math.hypot(x + 0.5 - p.getX(), z + 0.5 - p.getZ());
		}
	}

	/** All places of somebody, and which of them they are guided to, -1 for none. */
	public record Pins(List<Pin> all, int to) {
		static final Codec<Pins> CODEC = RecordCodecBuilder.create(i -> i.group(Pin.CODEC.listOf().fieldOf("pins").forGetter(Pins::all), Codec.INT.fieldOf("to").forGetter(Pins::to)).apply(i, Pins::new));
		static final StreamCodec<ByteBuf, Pins> STREAM = StreamCodec.composite(Pin.STREAM.apply(ByteBufCodecs.list()), Pins::all, ByteBufCodecs.INT, Pins::to, Pins::new);

		public @org.jspecify.annotations.Nullable Pin target() {
			return to >= 0 && to < all.size() ? all.get(to) : null;
		}
	}

	private static final Pins NONE = new Pins(List.of(), -1);
	private static final AttachmentType<Pins> PINS = AttachmentRegistry.create(LivingSeasons.id("gps"), b -> b.persistent(Pins.CODEC).copyOnDeath().syncWith(Pins.STREAM, AttachmentSyncPredicate.targetOnly()));
	public static final Item GPS = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("gps")), Gps::new, new Item.Properties().stacksTo(1));
	/** The game at this computer opens its screen here. */
	public static Runnable open = () -> {
	};

	public Gps(Properties p) {
		super(p);
	}

	/** What somebody chose on its screen. */
	public record Told(int what, int which, String name, int x, int z) implements CustomPacketPayload {
		public static final int PIN = 0, ADD = 1, GO = 2, FLY = 3, STOP = 4, RENAME = 5, DELETE = 6;
		public static final Type<Told> TYPE = new Type<>(LivingSeasons.id("gps"));
		public static final StreamCodec<ByteBuf, Told> CODEC = StreamCodec.composite(ByteBufCodecs.INT, Told::what, ByteBufCodecs.INT, Told::which, ByteBufCodecs.stringUtf8(200), Told::name, ByteBufCodecs.INT, Told::x, ByteBufCodecs.INT, Told::z, Told::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static Pins pins(Player p) {
		return p.getAttachedOrElse(PINS, NONE);
	}

	private static Component word(String key, Object... with) {
		return Component.translatable("living_seasons.gps." + key, with);
	}

	private static void say(Player p, String key, Object... with) {
		p.displayClientMessage(word(key, with), true);
		if (p.getVehicle() instanceof Aircraft a) a.hush();
		else if (p.getVehicle() instanceof Car c) c.hush();
	}

	private static String clean(String name, int number) {
		String s = net.minecraft.util.StringUtil.filterText(name).strip();
		return s.isEmpty() ? word("default", number).getString() : s.substring(0, Math.min(LONG, s.length()));
	}

	/** Somebody chose something. */
	public static void told(Player p, Told t) {
		if (!signal(p) && (t.what == Told.PIN || t.what == Told.GO || t.what == Told.FLY)) {
			say(p, "no_signal");
			return;
		}
		Pins was = pins(p);
		List<Pin> all = new ArrayList<>(was.all);
		int to = was.to;
		boolean known = t.which >= 0 && t.which < all.size();
		if (t.what == Told.PIN || t.what == Told.ADD) {
			if (all.size() >= MOST) {
				say(p, "full");
				return;
			}
			boolean here = t.what == Told.PIN;
			Pin n = new Pin(clean(t.name, all.size() + 1), p.level().dimension().identifier().toString(), here ? p.getBlockX() : Mth.clamp(t.x, -29_999_000, 29_999_000), here ? p.getBlockZ() : Mth.clamp(t.z, -29_999_000, 29_999_000));
			all.add(n);
			say(p, "pinned", n.name);
		} else if (t.what == Told.STOP) {
			to = -1;
			if (p.getVehicle() instanceof Aircraft a && a.getControllingPassenger() == p) a.auto(null);
			say(p, "stopped");
		} else if (!known) return;
		else if (t.what == Told.RENAME) all.set(t.which, new Pin(clean(t.name, t.which + 1), all.get(t.which).world, all.get(t.which).x, all.get(t.which).z));
		else if (t.what == Told.DELETE) {
			all.remove(t.which);
			if (to == t.which) {
				to = -1;
				if (p.getVehicle() instanceof Aircraft a && a.getControllingPassenger() == p) a.auto(null);
			} else if (to > t.which) to--;
		} else if (!all.get(t.which).in(p.level())) {
			say(p, "elsewhere", all.get(t.which).name);
			return;
		} else {
			Pin n = all.get(t.which);
			boolean craft = p.getVehicle() instanceof Aircraft a && a.getControllingPassenger() == p;
			if (t.what == Told.FLY && !craft) {
				say(p, "seat");
				return;
			}
			to = t.which;
			p.setAttached(PINS, new Pins(List.copyOf(all), to));
			if (t.what == Told.FLY) ((Aircraft) p.getVehicle()).autopilot(p, n);
			else {
				if (craft) ((Aircraft) p.getVehicle()).auto(null);
				say(p, "guides", n.name);
			}
			return;
		}
		p.setAttached(PINS, new Pins(List.copyOf(all), to));
	}

	/** Nobody needs to be guided any more. */
	public static void arrived(Player p) {
		p.setAttached(PINS, new Pins(pins(p).all, -1));
		p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.7F, 1.4F);
	}

	/** Which way it is to there, in degrees as the game turns people. */
	public static float way(double dx, double dz) {
		return (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	/** An arrow as somebody who looks that way sees it. */
	public static String arrow(float way, float look) {
		return ARROWS[Math.floorMod(Math.round(Mth.wrapDegrees(way - look) / 45), 8)];
	}

	/** Without a satellite above it knows nothing. */
	public static boolean signal(Player p) {
		return p.level().getServer() == null || dev.livingseasons.space.Moon.satellites(p.level().getServer()) > 0;
	}

	/** An arrow, the name and how far it is. Empty if nobody is guided. */
	public static MutableComponent guide(Player p) {
		Pin n = pins(p).target();
		if (n == null) return Component.empty();
		if (!signal(p)) return word("no_signal").copy().withStyle(ChatFormatting.GRAY);
		if (!n.in(p.level())) return word("elsewhere", n.name).copy().withStyle(ChatFormatting.GRAY);
		return Component.literal(arrow(way(n.x + 0.5 - p.getX(), n.z + 0.5 - p.getZ()), p.getYRot()) + " " + n.name + " " + String.format(java.util.Locale.ROOT, "%,d", Math.round(n.far(p)))).withStyle(ChatFormatting.GREEN);
	}

	/** The same for the dials of a vehicle. */
	public static Component dial(Player p) {
		return pins(p).target() == null ? Component.empty() : Component.literal("   ").append(guide(p));
	}

	/** On foot it shows the way while it is in a hand. Whoever gets there is told. */
	public static void tick(Player p) {
		Pin n = pins(p).target();
		if (n == null) return;
		if (p.getVehicle() instanceof Aircraft) return;
		if (signal(p) && n.in(p.level()) && n.far(p) < NEAR) {
			say(p, "here", n.name);
			arrived(p);
		} else if (!(p.getVehicle() instanceof Car c && c.getControllingPassenger() == p) && (p.getMainHandItem().is(GPS) || p.getOffhandItem().is(GPS))) p.displayClientMessage(guide(p), true);
	}

	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		if (level.isClientSide()) open.run();
		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack s, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(word("tip").copy().withStyle(ChatFormatting.GRAY));
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(GPS));
		PayloadTypeRegistry.playC2S().register(Told.TYPE, Told.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Told.TYPE, (t, context) -> told(context.player(), t));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 5 == 0) for (ServerPlayer p : server.getPlayerList().getPlayers()) tick(p);
		});
	}
}
