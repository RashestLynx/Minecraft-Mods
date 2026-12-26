package dev.livingbiomes.client;

import com.mojang.math.Axis;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** "DAY 1,385" across the top, and a wind arrow that turns with you. */
final class BiomesHud {
    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!LivingBiomesClient.hud || !Sky.isActive() || mc.options.hideGui || mc.player == null || mc.getDebugOverlay().showDebugScreen()) return;
        g.pose().pushPose();
        g.pose().translate(g.guiWidth() / 2f, 8, 0);
        g.pose().scale(2, 2, 1);
        String day = String.format(java.util.Locale.ROOT, "DAY %,d", Sky.day);
        g.drawString(mc.font, day, -mc.font.width(day) / 2, 0, 0xFFFFFF);
        g.pose().popPose();

        // Yaw 0 looks south (+z) and grows clockwise; up on screen is where you're looking.
        double windYaw = Math.toDegrees(Math.atan2(-Sky.windX, Sky.windZ));
        float turn = (float) (windYaw - mc.player.getViewYRot(delta.getGameTimeDeltaPartialTick(false)));
        g.pose().pushPose();
        g.pose().translate(30, 30, 0);
        g.pose().pushPose();
        g.pose().mulPose(Axis.ZP.rotationDegrees(turn));
        arrow(g, 1, 0xFF101010);
        arrow(g, 0, 0xFFFFFFFF);
        g.pose().popPose();
        g.drawCenteredString(mc.font, "WIND", 0, 20, 0xFFFFFF);
        g.pose().popPose();
    }

    private static void arrow(GuiGraphics g, int grow, int color) {
        g.fill(-3 - grow, -2, 3 + grow, 14 + grow, color);
        for (int row = 0; row < 4; row++) g.fill(-row * 3 - 2 - grow, -14 + row * 3 - grow, row * 3 + 2 + grow, -11 + row * 3 + grow, color);
    }
}
