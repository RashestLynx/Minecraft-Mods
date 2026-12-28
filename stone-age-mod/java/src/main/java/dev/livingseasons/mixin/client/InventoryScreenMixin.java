package dev.livingseasons.mixin.client;

import dev.livingseasons.item.Backpack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Draws the slot for the back, and three more rows of slots while there is a backpack on it. */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin extends AbstractContainerScreen<InventoryMenu> {
	@Unique
	private boolean livingSeasons$shown;

	private InventoryScreenMixin(InventoryMenu menu, Inventory pockets, Component title) {
		super(menu, pockets, title);
	}

	@Inject(method = "containerTick", at = @At("TAIL"))
	private void livingSeasons$fit(CallbackInfo info) {
		if (Backpack.shown(menu) == livingSeasons$shown || minecraft.screen != (Object) this) return;
		livingSeasons$shown = !livingSeasons$shown;
		resize(width, height);
	}

	/** The recipe book's button moves along with everything else. */
	@Inject(method = "getRecipeBookButtonPosition", at = @At("RETURN"), cancellable = true)
	private void livingSeasons$button(CallbackInfoReturnable<ScreenPosition> info) {
		info.setReturnValue(new ScreenPosition(info.getReturnValue().x(), topPos + 61));
	}

	@Inject(method = "renderBg", at = @At("TAIL"))
	private void livingSeasons$rows(GuiGraphics g, float partial, int mouseX, int mouseY, CallbackInfo info) {
		// The frame of the slot for the shield again, one higher.
		g.blit(RenderPipelines.GUI_TEXTURED, INVENTORY_LOCATION, leftPos + 76, topPos + 43, 76, 61, 18, 18, 256, 256);
		if (!Backpack.shown(menu)) return;
		// The three rows of the pockets once more, and under them the hotbar.
		g.blit(RenderPipelines.GUI_TEXTURED, INVENTORY_LOCATION, leftPos, topPos + 137, 0, 83, imageWidth, Backpack.TALLER, 256, 256);
		g.blit(RenderPipelines.GUI_TEXTURED, INVENTORY_LOCATION, leftPos, topPos + 137 + Backpack.TALLER, 0, 137, imageWidth, 29, 256, 256);
	}
}
