package dev.livingseasons.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.gun.Gun;
import dev.livingseasons.gun.Guns;
import dev.livingseasons.gun.ReloadPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** How many shots are left, next to the hotbar, and the keys that reload and put the backpack on. */
public class GunHud {
	public static final KeyMapping RELOAD = new KeyMapping("key.living_seasons.reload", InputConstants.KEY_R, KeyMapping.Category.GAMEPLAY);

	public static final KeyMapping BACKPACK = new KeyMapping("key.living_seasons.backpack", InputConstants.KEY_B, KeyMapping.Category.INVENTORY);

	/** Whistles for the horse, or pats it from the saddle. */
	public static final KeyMapping WHISTLE = new KeyMapping("key.living_seasons.whistle", InputConstants.KEY_J, KeyMapping.Category.GAMEPLAY);

	public static void register() {
		KeyBindingHelper.registerKeyBinding(WHISTLE);
		KeyBindingHelper.registerKeyBinding(RELOAD);
		KeyBindingHelper.registerKeyBinding(BACKPACK);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (RELOAD.consumeClick()) if (mc.player != null && mc.player.getMainHandItem().getItem() instanceof Gun) ClientPlayNetworking.send(new ReloadPayload());
			while (WHISTLE.consumeClick()) if (mc.player != null) ClientPlayNetworking.send(new dev.livingseasons.horse.Bond.Key());
			while (BACKPACK.consumeClick()) if (mc.player != null) ClientPlayNetworking.send(new dev.livingseasons.item.Backpack.Key());
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, LivingSeasons.id("gun"), (g, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return;
			ItemStack s = mc.player.getMainHandItem();
			if (!(s.getItem() instanceof Gun)) return;
			int left = s.getOrDefault(Guns.LOADED, 0);
			g.drawString(mc.font, s.has(Guns.READY) ? "..." : left + " / " + Gun.shots(s), g.guiWidth() / 2 + 98, g.guiHeight() - 15, left == 0 ? 0xFFFF5555 : 0xFFFFFFFF);
		});
	}
}
