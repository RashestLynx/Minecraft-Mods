package dev.livingbiomes.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.livingbiomes.GroundPayload;
import dev.livingbiomes.SkyPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class LivingBiomesClient implements ClientModInitializer {
    static boolean numbers = true, hud = true;

    @Override
    public void onInitializeClient() {
        KeyMapping numbersKey = key("numbers", GLFW.GLFW_KEY_N), hudKey = key("hud", GLFW.GLFW_KEY_H);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (numbersKey.consumeClick()) numbers = !numbers;
            while (hudKey.consumeClick()) hud = !hud;
            if (!mc.isPaused()) Sky.tick();
        });
        ClientPlayNetworking.registerGlobalReceiver(SkyPayload.TYPE, (payload, context) -> Sky.accept(payload));
        ClientPlayNetworking.registerGlobalReceiver(GroundPayload.TYPE, (payload, context) -> Sky.accept(payload));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(Sky::clear));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(SkyRenderer::render);
        HudRenderCallback.EVENT.register(BiomesHud::render);
    }

    private static KeyMapping key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(
            new KeyMapping("key.living_biomes." + name, InputConstants.Type.KEYSYM, code, "key.categories.living_biomes"));
    }
}
