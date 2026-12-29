package dev.flintfall;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** Everything of Flintfall's that is only for the eyes. */
public class FlintfallClient implements ClientModInitializer {
    static final String[] CUTOUT = {"tomato_crop", "corn_crop", "cucumber_crop", "bell_pepper_crop", "eggplant_crop", "lettuce_crop", "wild_tomato", "wild_corn", "wild_cucumber", "wild_bell_pepper", "wild_eggplant", "wild_lettuce", "strawberries_bush", "raspberries_bush", "blackberries_bush", "gooseberries_bush", "banana_shoot", "amaranth_crop", "antler_chandelier", "bellows", "bloomery", "blueberries_bush", "brass_chandelier", "brass_lantern", "cabbage_crop", "candle_sconce", "cherry_leaves", "cherry_sapling", "clay_oven", "clutch", "copper_still", "cracked_vessel", "cranberries_bush", "crate", "fennel_crop", "fig_leaves", "fig_sapling", "firepit", "flax", "frozen_cocoon", "fruit_press", "glass_lamp", "nest_box", "oil_lamp", "onion_crop", "parsnip_crop", "peach_leaves", "peach_sapling", "peanut_crop", "pear_leaves", "pear_sapling", "pit_kiln", "plum_leaves", "plum_sapling", "pulverizer", "rye_crop", "season_dial", "shelf", "soybean_crop", "spelt_crop", "storm_ward", "tool_rack", "trough", "trunk", "turnip_crop", "wild_amaranth", "wild_cabbage", "wild_fennel", "wild_onion", "wild_parsnip", "wild_peanut", "wild_rye", "wild_soybean", "wild_spelt", "wild_turnip"};
    static final String[] GLASS = {"amber_leaded_glass", "leaded_glass", "moss_leaded_glass", "rose_leaded_glass", "sea_leaded_glass"};
    @Override public void onInitializeClient() {
        for (String b : CUTOUT) BlockRenderLayerMap.putBlock(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Flintfall.id(b)), ChunkSectionLayer.CUTOUT);
        for (String b : GLASS) BlockRenderLayerMap.putBlock(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(Flintfall.id(b)), ChunkSectionLayer.TRANSLUCENT);
        Scenes.register(); Creatures.register(); CarvedModel.register(); HandbookScreen.register();
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> { var m = Minecraft.getInstance(); if (m.level != null) Homestead.tooltip(stack, m.level, lines); });
        ClientPlayNetworking.registerGlobalReceiver(Deep.Status.TYPE, (s, c) -> { Deep.shownSteady = s.steady(); Deep.shownDrift = s.drift(); });
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, Flintfall.id("steadiness"), (g, d) -> {
            var m = Minecraft.getInstance(); if (m.options.hideGui || m.player == null || m.player.isCreative() || m.player.isSpectator()) return;
            int v = Deep.shownSteady; if (v >= 1000 && Deep.shownDrift >= 0) return; // only shows once something is wrong
            float k = v / 1000f, turn = (m.level.getGameTime() % 3600 + d.getGameTimeDeltaPartialTick(false)) * Mth.clamp(Deep.shownDrift, -8, 4) * 1.5f;
            g.pose().pushMatrix(); g.pose().translate(g.guiWidth() / 2f, g.guiHeight() - 62); g.pose().rotate(turn * Mth.DEG_TO_RAD);
            g.blit(RenderPipelines.GUI_TEXTURED, Flintfall.id("textures/item/chrono_gear.png"), -8, -8, 0, 0, 16, 16, 16, 16, ARGB.colorFromFloat(1, .45f + .1f * k, .45f + .5f * k, .45f + .45f * k)); g.pose().popMatrix();
        });
    }
    /** Is the rust storm blowing around this player? */
    public static boolean storm() { var p = Minecraft.getInstance().player; return p != null && p.hasEffect(Wilds.STORM.holder(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT)); }
}
