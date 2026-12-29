package dev.livingseasons.mixin;

import dev.flintfall.ModItems;
import net.fabricmc.fabric.api.item.v1.FabricItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** An axe that splits wood on the crafting grid wears, and is not used up. */
@Mixin(Item.class)
public class AxeRemainsMixin implements FabricItem {
	@Override
	public ItemStack getRecipeRemainder(ItemStack s) {
		return s.is(ModItems.CHOPPERS) ? ModItems.worn(s) : FabricItem.super.getRecipeRemainder(s);
	}
}
