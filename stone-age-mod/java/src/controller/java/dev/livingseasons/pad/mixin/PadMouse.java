package dev.livingseasons.pad.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets a controller move the pointer in menus. */
@Mixin(MouseHandler.class)
public interface PadMouse {
	@Invoker("onMove")
	void livingSeasons$move(long window, double x, double y);

	@Invoker("onButton")
	void livingSeasons$button(long window, MouseButtonInfo button, int action);

	@Invoker("onScroll")
	void livingSeasons$scroll(long window, double x, double y);
}
