package dev.livingseasons.pad.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where an inventory lies on the screen, so that a controller can jump from slot to slot. */
@Mixin(AbstractContainerScreen.class)
public interface ScreenPlace {
	@Accessor("leftPos")
	int livingSeasons$left();

	@Accessor("topPos")
	int livingSeasons$top();
}
