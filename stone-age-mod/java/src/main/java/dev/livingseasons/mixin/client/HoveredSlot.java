package dev.livingseasons.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Which slot the mouse is over, for looking things up in the handbook. */
@Mixin(AbstractContainerScreen.class)
public interface HoveredSlot {
	@Accessor("hoveredSlot")
	Slot stoneAge$hovered();
}
