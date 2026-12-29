package dev.flintfall;

import net.fabricmc.fabric.api.biome.v1.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.levelgen.GenerationStep;

/** Where Flintfall's plants, stones, ores and creatures turn up. Only land that is explored from now on has them. */
final class Land {
    private static java.util.function.Predicate<BiomeSelectionContext> in(String tag) { return BiomeSelectors.tag(TagKey.create(Registries.BIOME, Flintfall.id(tag))); }
    private static void grow(java.util.function.Predicate<BiomeSelectionContext> where, GenerationStep.Decoration step, String... features) {
        for (String f : features) BiomeModifications.addFeature(where, step, ResourceKey.create(Registries.PLACED_FEATURE, Flintfall.id(f)));
    }
    private static void roam(java.util.function.Predicate<BiomeSelectionContext> where, MobCategory c, EntityType<?> t, int weight, int min, int max) { BiomeModifications.addSpawn(where, c, t, weight, min, max); }
    static void init() {
        var world = BiomeSelectors.foundInOverworld();
        grow(world, GenerationStep.Decoration.VEGETAL_DECORATION, "loose_stone", "loose_flint", "loose_stick", "loose_copper", "loose_tin");
        grow(world, GenerationStep.Decoration.UNDERGROUND_ORES, "bismuth_ore");
        grow(in("has_orchards"), GenerationStep.Decoration.VEGETAL_DECORATION, "pear_tree", "cherry_tree", "plum_tree", "peach_tree", "fig_tree");
        grow(in("has_ruins"), GenerationStep.Decoration.VEGETAL_DECORATION, "wild_onion", "wild_cabbage", "wild_turnip", "wild_parsnip", "wild_rye", "wild_soybean", "wild_spelt", "wild_peanut", "wild_amaranth", "wild_fennel", "blueberries_patch", "cranberries_patch");
        roam(in("has_bears"), MobCategory.CREATURE, Deep.BEAR.get(), 3, 1, 2); roam(in("has_deer"), MobCategory.CREATURE, Beasts.RINGTAIL.get(), 5, 1, 2);
        roam(world, MobCategory.MONSTER, Beasts.CLATTERLING.get(), 35, 3, 5); roam(world, MobCategory.MONSTER, Deep.MITE.get(), 40, 2, 3); roam(world, MobCategory.MONSTER, Deep.SLINGER.get(), 18, 1, 1);
        roam(world, MobCategory.MONSTER, Wilds.RUSTWALKER.get(), 45, 1, 2); roam(world, MobCategory.MONSTER, Beasts.WATCHLIGHT.get(), 8, 1, 1);
    }
}
