package dev.livingseasons.mixin.client;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The hotbar moves down when the inventory grows. */
@Mixin(Slot.class)
public interface SlotAccessor {
	@Mutable
	@Final
	@Accessor("y")
	void livingSeasons$setY(int y);
}
