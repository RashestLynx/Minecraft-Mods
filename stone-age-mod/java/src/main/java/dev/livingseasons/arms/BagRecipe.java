package dev.livingseasons.arms;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/** Makes a bigger bag out of a smaller one. What was in it is in the new one. */
public class BagRecipe extends ShapedRecipe {
	private final ShapedRecipePattern pattern;
	private final ItemStack result;

	public BagRecipe(ShapedRecipePattern pattern, ItemStack result) {
		super("", CraftingBookCategory.MISC, pattern, result);
		this.pattern = pattern;
		this.result = result;
	}

	@Override
	public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
		ItemStack out = super.assemble(grid, registries);
		for (ItemStack s : grid.items()) if (s.getItem() instanceof Bag) {
			out.copyFrom(DataComponents.CONTAINER, s);
			if (s.has(DataComponents.CUSTOM_NAME)) out.copyFrom(DataComponents.CUSTOM_NAME, s);
		}
		return out;
	}

	@Override
	public RecipeSerializer<BagRecipe> getSerializer() {
		return Arms.BAG_RECIPE;
	}

	public static class Serializer implements RecipeSerializer<BagRecipe> {
		private static final MapCodec<BagRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.pattern), ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result)).apply(i, BagRecipe::new));
		private static final StreamCodec<RegistryFriendlyByteBuf, BagRecipe> STREAM = StreamCodec.composite(
			ShapedRecipePattern.STREAM_CODEC, r -> r.pattern, ItemStack.STREAM_CODEC, r -> r.result, BagRecipe::new);

		@Override
		public MapCodec<BagRecipe> codec() {
			return CODEC;
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, BagRecipe> streamCodec() {
			return STREAM;
		}
	}
}
