package dev.flintfall;

import java.util.*;
import net.minecraft.resources.Identifier;

/** What the Stone Age mod, or Minecraft itself, already had. Flintfall uses that instead of bringing its own. */
public final class Same {
    public static final Map<String, Identifier> AS = new LinkedHashMap<>();
    private static void same(String ns, String... names) { for (String n : names) { String[] p = n.split("="); AS.put(p[0], Identifier.fromNamespaceAndPath(ns, p[p.length - 1])); } }
    static {
        same("living_seasons", "bronze_ingot", "brass_ingot", "electrum_ingot", "silver_ingot", "steel_ingot", "bronze_axe", "bronze_pickaxe", "bronze_shovel", "bronze_hoe", "bronze_blade=bronze_sword", "bronze_spear", "steel_spear",
            "flint_axe", "flint_knife", "drying_rack", "quern", "flour", "salt", "tin_ore", "zinc_ore", "silver_ore", "backpack", "hyena_spawn_egg", "raw_crucible", "crucible=clay_crucible", "dry_grass=plant_fiber", "firestarter=fire_drill",
            "raw_hide=hide", "jerky=dried_meat", "rot=spoiled_food");
        same("deermod", "venison", "cooked_venison", "deer_spawn_egg");
        same("living_furniture", "berry_pie", "meat_pie");
        for (String w : List.of("oak", "spruce", "birch", "dark_oak")) for (String f : List.of("stool", "chair", "bench", "table")) same("living_furniture", w + "_" + f);
        same("minecraft", "copper_nugget", "copper_axe", "copper_pickaxe", "copper_shovel", "copper_hoe", "copper_blade=copper_sword", "copper_spear", "copper_helmet", "copper_chestplate", "copper_leggings", "copper_boots",
            "stone_axe", "stone_shovel", "stone_hoe", "stone_spear", "iron_spear");
    }
    private Same() {}
}
