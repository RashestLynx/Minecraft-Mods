package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Thermometer;
import dev.livingseasons.world.Breeding;
import dev.livingseasons.world.CropSeasons;
import dev.livingseasons.world.SeasonEngine;
import dev.livingseasons.world.Seasonal;
import dev.livingseasons.world.Winter;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

/** A book that knows the date, how long it is until winter, what the sky is up to, and what to sow and breed this month. */
public class Almanac extends Item {
	/** What the thermometer above the hunger bar shows, see {@link #sign}. Not there when there is none. */
	public static final AttachmentType<Integer> GAUGE = AttachmentRegistry.create(LivingSeasons.id("gauge"), b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
	public static final Item ALMANAC = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("almanac")), Almanac::new,
		new Item.Properties().stacksTo(1).component(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.WRITTEN_BOOK_CONTENT, true)));
	/** The one that hangs on the wall works in the hand as well. */
	public static final Item THERMOMETER = dev.livingseasons.block.ModBlocks.THERMOMETER.asItem();
	private static final EntityType<?>[] ANIMALS = {EntityType.SHEEP, EntityType.COW, EntityType.PIG, EntityType.CHICKEN, EntityType.RABBIT};

	public Almanac(Properties props) {
		super(props);
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(ALMANAC));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel server && player instanceof ServerPlayer p) {
			ItemStack s = p.getItemInHand(hand);
			// It is written afresh every time it is opened.
			s.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(""), "", 0, pages(server, p).stream().map(Filterable::passThrough).toList(), true));
			p.containerMenu.broadcastChanges();
			p.openItemGui(s, hand);
			level.playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6F, 1);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack before, ItemStack after) {
		return false;
	}

	// ---------------------------------------------------------------- what it says

	public static List<Component> pages(ServerLevel level, ServerPlayer p) {
		SeasonClock clock = SeasonClock.current;
		List<Component> pages = new ArrayList<>();
		if (level.dimension() != Level.OVERWORLD) return List.of(Component.literal("There are no seasons here, and no sky to read."));
		boolean seasons = Seasonal.is(level.getBiome(p.blockPosition()).value());
		MutableComponent today = head(clock.date()).append(clock.stage() + "\n\n");
		double t = temperature(level, p);
		today.append("%d °C / %d °F\n\n".formatted(Math.round(t), Thermometer.fahrenheit(t)));
		today.append(seasons ? coming(clock, p.getBlockY()) + "\n\n" : "This land has no winter.\n\n");
		pages.add(today.append(SeasonEngine.forecast(level, p.blockPosition())));
		// On a page of its own: a page shows 14 lines, and the rest is cut off.
		String outlook = SeasonEngine.outlook(level, p.blockPosition());
		if (!outlook.isEmpty()) pages.add(head("What to expect").append(outlook));
		if (!seasons) return pages;
		int month = clock.month();
		MutableComponent now = head("In " + SeasonClock.MONTHS[month]).append("Growing well:\n");
		now.append(names(blocks(month)).withStyle(ChatFormatting.DARK_GREEN));
		now.append("\n\nHaving young:\n");
		List<Component> young = new ArrayList<>();
		if (!SeasonConfig.INSTANCE.breedingSeasons || Winter.harsh() == 0 || !clock.freezing(p.getBlockY()))
			for (EntityType<?> a : ANIMALS) if (!SeasonConfig.INSTANCE.breedingSeasons || Breeding.inSeason(a, month)) young.add(a.getDescription());
		pages.add(now.append(names(young).withStyle(ChatFormatting.DARK_BLUE)));
		if (SeasonConfig.INSTANCE.cropSeasons) {
			List<Block> all = new ArrayList<>();
			CropSeasons.all().forEach(all::add);
			for (int i = 0; i < all.size(); i += 5) {
				MutableComponent page = head("When to sow");
				for (Block b : all.subList(i, Math.min(all.size(), i + 5))) page.append(b.getName()).append("\n").append(Component.literal(CropSeasons.when(b) + "\n").withStyle(ChatFormatting.DARK_GRAY));
				pages.add(page);
			}
		}
		if (SeasonConfig.INSTANCE.breedingSeasons) {
			MutableComponent page = head("When animals have young");
			for (EntityType<?> a : ANIMALS) page.append(a.getDescription()).append("\n").append(Component.literal(Breeding.when(a) + "\n").withStyle(ChatFormatting.DARK_GRAY));
			pages.add(page);
		}
		return pages;
	}

	private static MutableComponent head(String text) {
		return Component.empty().append(Component.literal(text + "\n").withStyle(ChatFormatting.BOLD));
	}

	private static List<Component> blocks(int month) {
		List<Component> out = new ArrayList<>();
		// Winter grows nothing at all, whatever the settings say about the rest of the year.
		if (month < 9) for (Block b : CropSeasons.all()) if (!SeasonConfig.INSTANCE.cropSeasons || CropSeasons.inSeason(b, month)) out.add(b.getName());
		return out;
	}

	private static MutableComponent names(List<Component> all) {
		if (all.isEmpty()) return Component.literal("Nothing");
		MutableComponent out = Component.empty();
		for (int i = 0; i < all.size(); i++) out.append(i > 0 ? ", " : "").append(all.get(i));
		return out;
	}

	/** Minecraft days until the ground freezes here, or thaws. */
	public static String coming(SeasonClock clock, double y) {
		boolean frozen = clock.freezing(y);
		double step = 0.005, days = SeasonConfig.INSTANCE.daysPerYear / 4;
		for (double by = step; by < 4; by += step) {
			SeasonClock then = new SeasonClock(SeasonClock.wrap(clock.year() + by), 0, 1, 0, false);
			if (then.freezing(y) == frozen) continue;
			long in = Math.max(1, Math.round(by * days));
			return (frozen ? "The frost ends in " : "The frost comes in ") + in + (in == 1 ? " day." : " days.");
		}
		return frozen ? "Up here it is always winter." : "It never freezes here.";
	}

	/** In °C, where somebody stands: the same as a thermometer on the wall there would say. */
	public static double temperature(ServerLevel level, ServerPlayer p) {
		return dev.livingseasons.block.ThermometerBlock.measure(level, BlockPos.containing(p.getEyePosition()));
	}

	/** Below this much warmth or freshness the thermometer starts to blink. */
	private static final float LOW = 0.3F;

	/**
	 * A little thermometer above the hunger bar, see WarmthBar: while you hold one, and by itself as soon as the cold or the sun
	 * wears you down. It blinks when little is left, and flashes and shakes while it hurts.
	 */
	public static void tick(ServerLevel level, ServerPlayer p) {
		if (p.tickCount % 5 != 0) return;
		float warm = Warmth.left(p), fresh = Heat.left(p);
		boolean held = p.getMainHandItem().is(THERMOMETER) || p.getOffhandItem().is(THERMOMETER);
		Integer now = level.dimension() == Level.OVERWORLD && !p.isSpectator() && (held || warm < 1 || fresh < 1) ? (Integer) sign(gauge(temperature(level, p)), danger(level, p), warm >= 1) : null;
		if (!java.util.Objects.equals(now, p.getAttached(GAUGE))) p.setAttached(GAUGE, now);
	}

	/** 0 = fine, 1 = little left, 2 = it hurts. */
	public static int danger(ServerLevel level, ServerPlayer p) {
		boolean cold = Warmth.left(p) < 1;
		float left = cold ? Warmth.left(p) : Heat.left(p);
		return left > LOW || !(cold ? Warmth.outInCold(level, p) : Heat.inSun(level, p)) ? 0 : left > 0 ? 1 : 2;
	}

	/** All of it in one number: the picture, 7 for every step of danger, and 21 more if it is the heat. */
	public static int sign(int gauge, int danger, boolean hot) {
		return gauge + 7 * danger + (hot ? 21 : 0);
	}

	private static final int[] FROM = {-8, 0, 10, 18, 26, 34};

	/** 0 to 6. */
	public static int gauge(double t) {
		int i = 0;
		while (i < FROM.length && t >= FROM[i]) i++;
		return i;
	}
}
