package dev.livingseasons.metal;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/** A shaped recipe for the gunsmith's table alone. */
public class GunsmithRecipe extends ShapedRecipe {
	private final ShapedRecipePattern pattern;
	private final ItemStack result;

	public GunsmithRecipe(ShapedRecipePattern pattern, ItemStack result) {
		super("", CraftingBookCategory.MISC, pattern, result, false);
		this.pattern = pattern;
		this.result = result;
	}

	@Override
	public RecipeSerializer<GunsmithRecipe> getSerializer() {
		return Metals.GUNSMITH_RECIPE;
	}

	@Override
	public RecipeType<CraftingRecipe> getType() {
		return Metals.GUNSMITHING;
	}

	@Override
	public RecipeBookCategory recipeBookCategory() {
		return Metals.GUNSMITH_PAGE;
	}

	public static class Serializer implements RecipeSerializer<GunsmithRecipe> {
		private static final MapCodec<GunsmithRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.pattern), ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result)).apply(i, GunsmithRecipe::new));
		private static final StreamCodec<RegistryFriendlyByteBuf, GunsmithRecipe> STREAM = StreamCodec.composite(
			ShapedRecipePattern.STREAM_CODEC, r -> r.pattern, ItemStack.STREAM_CODEC, r -> r.result, GunsmithRecipe::new);

		@Override
		public MapCodec<GunsmithRecipe> codec() {
			return CODEC;
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, GunsmithRecipe> streamCodec() {
			return STREAM;
		}
	}
}
