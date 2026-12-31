package dev.livingseasons.pad.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets a controller press the keys of the game and of every mod. */
@Mixin(KeyMapping.class)
public interface KeyClicks {
	@Accessor("clickCount")
	int livingSeasons$clicks();

	@Accessor("clickCount")
	void livingSeasons$clicks(int n);
}
