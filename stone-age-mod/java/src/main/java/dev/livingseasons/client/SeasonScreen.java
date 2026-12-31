package dev.livingseasons.client;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.world.SeasonEngine;
import dev.livingseasons.world.Winter;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Settings, reached from the pause menu. Everything applies at once and is saved to config/living_seasons.json. */
public class SeasonScreen extends Screen {
	/** Minecraft days per year the slider stops at. */
	private static final double[] YEARS = {12, 28, 60, 120, 180, 270, 365, 540, 864, 2016, 4032, 8760, 26280};
	private final Screen parent;
	/** Everything has to fit in 240 pixels, the least height the game gives a screen. */
	private HeaderAndFooterLayout layout;
	/** Three next to each other, in 320 pixels if need be. */
	private int wide;
	private final List<AbstractWidget> rules = new ArrayList<>();

	public SeasonScreen(Screen parent) {
		super(Component.translatable("living_seasons.settings"));
		this.parent = parent;
	}

	/** Runs a change on the world's own thread, then saves it. */
	private void change(Consumer<SeasonConfig> edit) {
		var server = minecraft.getSingleplayerServer();
		if (server != null) server.execute(() -> SeasonEngine.configure(edit));
	}

	@Override
	protected void init() {
		SeasonConfig config = SeasonConfig.INSTANCE;
		boolean normal = config.normal;
		rules.clear();
		layout = new HeaderAndFooterLayout(this, 20, 28);
		wide = Math.min(150, (width - 20) / 3 - 4);
		layout.addTitleHeader(title.copy().append("  -  ").append(Component.translatable("living_seasons.today", SeasonEngine.today())), font);
		GridLayout grid = new GridLayout();
		grid.defaultCellSetting().padding(2, 1, 2, 0).alignHorizontallyCenter();
		var rows = grid.createRowHelper(3);
		rows.addChild(CycleButton.<Boolean>builder(v -> Component.translatable("living_seasons.settings.play." + (v ? "normal" : "stone")), normal).withValues(false, true)
			.withTooltip(v -> Tooltip.create(Component.translatable("living_seasons.settings.play.tip")))
			.create(0, 0, wide, 20, Component.translatable("living_seasons.settings.play"), (button, value) -> {
				var server = minecraft.getSingleplayerServer();
				if (server == null) return;
				server.execute(() -> {
					dev.livingseasons.age.Ages.playNormal(value);
					// Everything else shows what counts now.
					minecraft.execute(() -> {
						if (minecraft.screen == this) rebuildWidgets();
					});
				});
			}));
		rows.addChild(new LengthSlider(config.daysPerYear));
		rows.addChild(toggle("away", config.timePassesWhileAway, wide, (c, on) -> c.timePassesWhileAway = on));
		rows.addChild(new DistanceSlider(config.seasonDistance));
		rows.addChild(rule(toggle("stoneAge", dev.livingseasons.age.Ages.on(), wide, (c, on) -> dev.livingseasons.age.Ages.set(on))));
		rows.addChild(rule(toggle("farming", config.noWinterFarming, wide, (c, on) -> c.noWinterFarming = on)));
		rows.addChild(rule(toggle("food", config.foodSpoils, wide, (c, on) -> c.foodSpoils = on)));
		rows.addChild(rule(toggle("breeding", config.breedingSeasons, wide, (c, on) -> c.breedingSeasons = on)));
		rows.addChild(rule(toggle("leaves", config.leavesFall, wide, (c, on) -> c.leavesFall = on)));
		rows.addChild(rule(toggle("timber", config.treesFall, wide, (c, on) -> c.treesFall = on)));
		rows.addChild(rule(toggle("roofs", config.roofsCollapse, wide, (c, on) -> c.roofsCollapse = on)));
		rows.addChild(rule(toggle("avalanches", config.avalanches, wide, (c, on) -> c.avalanches = on)));
		rows.addChild(rule(toggle("blizzards", config.blizzards, wide, (c, on) -> c.blizzards = on)));
		rows.addChild(rule(toggle("floods", config.floods, wide, (c, on) -> c.floods = on)));
		rows.addChild(rule(toggle("glaciers", config.glaciers, wide, (c, on) -> c.glaciers = on)));
		rows.addChild(rule(toggle("dunes", config.dunes, wide, (c, on) -> c.dunes = on)));
		rows.addChild(rule(toggle("wildfires", config.wildfires, wide, (c, on) -> c.wildfires = on)));
		rows.addChild(rule(toggle("severe", config.severeStorms, wide, (c, on) -> c.severeStorms = on)));
		rows.addChild(rule(toggle("tornadoes", config.tornadoes, wide, (c, on) -> c.tornadoes = on)));
		rows.addChild(rule(toggle("fog", config.foggyMornings, wide, (c, on) -> c.foggyMornings = on)));
		rows.addChild(rule(toggle("footprints", config.footprints, wide, (c, on) -> c.footprints = on)));
		rows.addChild(rule(toggle("hotAir", config.hotAir, wide, (c, on) -> c.hotAir = on)));
		rows.addChild(rule(toggle("smoke", config.smoke, wide, (c, on) -> c.smoke = on)));
		rows.addChild(rule(toggle("nukes", config.nukesBreakLand, wide, (c, on) -> c.nukesBreakLand = on)));
		rows.addChild(rule(toggle("predators", config.predators, wide, (c, on) -> c.predators = on)));
		rows.addChild(rule(toggle("nights", config.darkNights, wide, (c, on) -> c.darkNights = on)));
		rows.addChild(rule(toggle("giants", config.seasonBosses, wide, (c, on) -> c.seasonBosses = on)));
		rows.addChild(rule(toggle("ferals", config.feralPeople, wide, (c, on) -> c.feralPeople = on)));
		rows.addChild(rule(toggle("wounds", config.wounds, wide, (c, on) -> c.wounds = on)));
		rows.addChild(rule(toggle("rustStorms", config.rustStorms, wide, (c, on) -> c.rustStorms = on)));
		rows.addChild(rule(toggle("soil", config.soil, wide, (c, on) -> c.soil = on)));
		rows.addChild(rule(toggle("diet", config.diet, wide, (c, on) -> c.diet = on)));
		rows.addChild(rule(toggle("steadiness", config.steadiness, wide, (c, on) -> c.steadiness = on)));
		rows.addChild(rule(toggle("rifts", config.rifts, wide, (c, on) -> c.rifts = on)));
		rows.addChild(rule(toggle("crops", config.cropSeasons, wide, (c, on) -> c.cropSeasons = on)));
		rows.addChild(rule(toggle("heat", config.summerHeat, wide, (c, on) -> c.summerHeat = on)));
		rows.addChild(rule(toggle("gifts", config.seasonGifts, wide, (c, on) -> c.seasonGifts = on)));
		rows.addChild(rule(toggle("sandstorms", config.sandstorms, wide, (c, on) -> c.sandstorms = on)));
		rows.addChild(rule(toggle("hail", config.hail, wide, (c, on) -> c.hail = on)));
		rows.addChild(rule(toggle("dustDevils", config.dustDevils, wide, (c, on) -> c.dustDevils = on)));
		rows.addChild(rule(toggle("tumbleweeds", config.tumbleweeds, wide, (c, on) -> c.tumbleweeds = on)));
		rows.addChild(rule(toggle("windPushes", config.windPushes, wide, (c, on) -> c.windPushes = on)));
		rows.addChild(rule(CycleButton.<Integer>builder(v -> Component.translatable("living_seasons.settings.winter." + Winter.LEVELS[v]), Winter.harsh()).withValues(0, 1, 2, 3)
			.withTooltip(v -> Tooltip.create(Component.translatable("living_seasons.settings.winter.tip")))
			.create(0, 0, wide, 20, Component.translatable("living_seasons.settings.winter"), (button, value) -> change(c -> c.winterSurvival = value))));
		for (AbstractWidget w : rules) w.active = normal;
		// There are more of them than fit on a small window.
		var list = layout.addToContents(new net.minecraft.client.gui.components.ScrollableLayout(minecraft, grid, layout.getContentHeight()));
		list.setMaxHeight(layout.getContentHeight());
		layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).width(200).build());
		layout.visitWidgets(this::addRenderableWidget);
		layout.arrangeElements();
	}

	/** Can be chosen in Normal only. In the Stone Age it is on. */
	private <T extends AbstractWidget> T rule(T widget) {
		rules.add(widget);
		return widget;
	}

	private interface Setter {
		void set(SeasonConfig config, boolean on);
	}

	private CycleButton<Boolean> toggle(String key, boolean on, int width, Setter setter) {
		return CycleButton.onOffBuilder(on)
			.withTooltip(v -> Tooltip.create(Component.translatable("living_seasons.settings." + key + ".tip")))
			.create(0, 0, width, 20, Component.translatable("living_seasons.settings." + key), (button, value) -> change(c -> setter.set(c, value)));
	}

	@Override
	protected void repositionElements() {
		rebuildWidgets();
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	/** "30 h 25 min", "3 days". */
	static String real(double minutes) {
		if (minutes < 60) return Math.round(minutes) + " min";
		if (minutes < 48 * 60) {
			long m = Math.round(minutes);
			return m / 60 + " h" + (m % 60 == 0 ? "" : " " + m % 60 + " min");
		}
		double days = minutes / 1440;
		return days < 10 && Math.abs(days - Math.rint(days)) > 0.05 ? "%.1f days".formatted(days) : Math.round(days) + " days";
	}

	private class DistanceSlider extends AbstractSliderButton {
		private static final int LEAST = 4, MOST = 32;
		private int chunks;

		DistanceSlider(int chunks) {
			super(0, 0, wide, 20, Component.empty(), (chunks - LEAST) / (double) (MOST - LEAST));
			this.chunks = chunks;
			setTooltip(Tooltip.create(Component.translatable("living_seasons.settings.distance.tip")));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable("living_seasons.settings.distance", chunks));
		}

		@Override
		protected void applyValue() {
			int now = LEAST + (int) Math.round(value * (MOST - LEAST));
			value = (now - LEAST) / (double) (MOST - LEAST);
			if (chunks == now) return;
			chunks = now;
			change(c -> c.seasonDistance = now);
		}
	}

	private class LengthSlider extends AbstractSliderButton {
		private double days;

		LengthSlider(double days) {
			super(0, 0, wide, 20, Component.empty(), 0);
			this.days = days;
			int near = 0;
			for (int i = 0; i < YEARS.length; i++) if (Math.abs(YEARS[i] - days) < Math.abs(YEARS[near] - days)) near = i;
			value = near / (YEARS.length - 1.0);
			setTooltip(Tooltip.create(Component.translatable("living_seasons.settings.length.tip")));
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable("living_seasons.settings.length", real(days / 4 * 20)));
		}

		@Override
		protected void applyValue() {
			int i = (int) Math.round(value * (YEARS.length - 1));
			value = i / (YEARS.length - 1.0);
			if (days == YEARS[i]) return;
			days = YEARS[i];
			change(c -> c.daysPerYear = YEARS[i]);
		}
	}
}
