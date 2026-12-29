package dev.flintfall;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;

/** Collects every way to make something, including the ones that aren't crafting recipes. The screen is in HandbookScreen. */
public final class Handbook {
    /** in: one list of choices per slot. width: columns in the crafting grid. mask: 8x8 shape to draw, or 0. */
    public record Way(String kind, List<List<ItemStack>> in, int width, ItemStack out, long mask) {}
    public final List<Way> ways = new ArrayList<>();
    final Map<Item, List<Way>> makes = new HashMap<>(), uses = new HashMap<>();
    public List<Way> making(Item i) { return makes.getOrDefault(i, List.of()); }
    public List<Way> using(Item i) { return uses.getOrDefault(i, List.of()); }

    static ItemStack st(String n, int c) { return new ItemStack(Story.Trader.it(n), c); }
    static List<ItemStack> one(String n, int c) { return List.of(st(n, c)); }
    static List<ItemStack> any(Predicate<ItemStack> p) { List<ItemStack> o = new ArrayList<>(); for (Item i : BuiltInRegistries.ITEM) { ItemStack s = new ItemStack(i); if (i != Items.AIR && p.test(s)) o.add(s); } return o; }
    void add(String kind, ItemStack out, long mask, int width, List<List<ItemStack>> in) {
        if (out.isEmpty()) return; Way w = new Way(kind, in, width, out, mask); ways.add(w); makes.computeIfAbsent(out.getItem(), k -> new ArrayList<>()).add(w);
        Set<Item> seen = new HashSet<>(); for (var s : in) for (ItemStack i : s) if (!i.isEmpty() && seen.add(i.getItem())) uses.computeIfAbsent(i.getItem(), k -> new ArrayList<>()).add(w);
    }
    @SafeVarargs final void add(String kind, ItemStack out, List<ItemStack>... in) { add(kind, out, 0, in.length, List.of(in)); }

    public Handbook(Collection<RecipeHolder<?>> all, Level l) {
        var show = SlotDisplayContext.fromLevel(l);
        for (var h : all) {
            Recipe<?> r = h.value(); boolean ours = h.id().identifier().getNamespace().equals(Flintfall.ID); if (!(r instanceof CraftingRecipe || r instanceof CampfireCookingRecipe) || r.display().isEmpty()) continue; ItemStack out = r.display().getFirst().result().resolveForFirstStack(show); if (out.isEmpty()) continue;
            if (!ours && !Same.AS.containsValue(BuiltInRegistries.ITEM.getKey(out.getItem())) && !BuiltInRegistries.ITEM.getKey(out.getItem()).getNamespace().equals("minecraft")) continue;
            List<List<ItemStack>> in = new ArrayList<>(); if (r instanceof ShapedRecipe s) for (var i : s.getIngredients()) in.add(i.map(x -> x.items().map(ItemStack::new).toList()).orElse(List.of())); else for (Ingredient i : r.placementInfo().ingredients()) in.add(i.items().map(ItemStack::new).toList());
            if (in.isEmpty()) continue;
            add(r instanceof CraftingRecipe ? "craft" : "cook", out, 0, r instanceof ShapedRecipe s ? s.getWidth() : in.size() == 4 ? 2 : Math.min(3, in.size()), in);
        }
        for (var e : Map.of("flint", "minecraft:flint", "stone", "loose_stone", "clay", "minecraft:clay_ball").entrySet()) for (var p : Patterns.BY_MATERIAL.get(e.getKey())) {
            long cells = 0; for (long c : p.layers()) cells += Long.bitCount(c); boolean clay = e.getKey().equals("clay"); int n = clay ? (int) Math.ceil(cells / 24.0) : 1;
            add(clay ? "clay" : "chip", st(p.item(), p.count()), p.layers()[p.layers().length > 1 && p.item().endsWith("_mold") ? 1 : 0], 1, List.of(one(e.getValue(), n)));
            if (clay) { ItemStack raw = st(p.item(), 1), done = ModBlocks.fired(raw); if (done != null) add("kiln", done, List.of(raw)); }
        }
        add("kiln", new ItemStack(Items.CHARCOAL), one("firewood", 1)); add("kiln", st("glass_gob", 1), one("raw_glass_gob", 1)); add("kiln_ash", st("potash", 2), one("firewood", 4), one("dry_grass", 4), one("minecraft:stick", 4));
        String[][] mixes = {{"copper", "10", "copper"}, {"bronze", "9", "copper", "1", "tin"}, {"bismuth_bronze", "6", "copper", "3", "zinc", "1", "bismuth"}, {"black_bronze", "8", "copper", "1", "silver", "1", "gold"}, {"brass", "7", "copper", "3", "zinc"}, {"electrum", "5", "silver", "5", "gold"}, {"silver", "10", "silver"}, {"gold", "10", "gold"}};
        for (String[] m : mixes) {
            List<List<ItemStack>> nug = new ArrayList<>(); for (int i = 1; i < m.length; i += 2) nug.add(one(m[i + 1].equals("gold") ? "minecraft:gold_nugget" : m[i + 1] + "_nugget", Integer.parseInt(m[i])));
            for (var s : Patterns.MOLD_SHAPES.entrySet()) {
                boolean ingot = s.getKey().equals("ingot"); if (!ingot && !Flintfall.CAST.containsKey(m[0])) continue;
                List<List<ItemStack>> in = new ArrayList<>(nug); in.add(one("crucible", 1)); in.add(one(s.getKey() + "_mold", 1));
                add("cast", ingot ? new ItemStack(Flintfall.ingot(m[0])) : st(m[0] + "_" + (s.getKey().equals("blade") ? "blade_head" : s.getKey()), 1), s.getValue(), in.size(), in);
            }
        }
        List<ItemStack> hammers = any(s -> s.is(Smithing.HAMMERS));
        for (String m : Smithing.HARD) for (String s : Smithing.SHAPES) { long k = Patterns.SHAPES.get(s); add("forge", st(m + "_" + (s.equals("blade") ? "blade_head" : s), s.equals("arrowheads") ? 6 : 1), k, 2, List.of(List.of(new ItemStack(Flintfall.ingot(m), (int) Math.ceil(Long.bitCount(k) / (double) Smithing.PER_INGOT))), hammers)); }
        for (String m : Smithing.SOFT) add("forge", st(m + "_plate", 1), Patterns.SHAPES.get("plate"), 2, List.of(List.of(new ItemStack(Flintfall.ingot(m))), hammers));
        add("bloomery", st("iron_bloom", 1), one("minecraft:raw_iron", 1), one("minecraft:charcoal", 1)); add("forge", new ItemStack(Items.IRON_INGOT), Smithing.INGOT, 2, List.of(one("iron_bloom", 1), hammers));
        add("bloomery", st("blister_steel", 1), one("minecraft:iron_ingot", 1), one("minecraft:charcoal", 2)); add("forge", st("steel_ingot", 1), Smithing.INGOT, 2, List.of(one("blister_steel", 1), hammers));
        // barrel: work out which soaking bath each step needs
        Map<String, List<ItemStack>> bath = Map.of("brine", one("salt", 1), "lime", one("minecraft:bone_meal", 1), "tannin", any(s -> s.is(net.minecraft.tags.ItemTags.LOGS)), "milk", one("milk_jug", 1), "water", one("water_jug", 1));
        for (var b : Homestead.BREWS) if (b.outItem() != null) { List<List<ItemStack>> in = new ArrayList<>(); if (!b.fluid().isEmpty() && !b.fluid().equals("milk")) in.add(one("water_jug", 1)); if (bath.containsKey(b.fluid())) in.add(bath.get(b.fluid())); in.add(any(b.in())); add("barrel", st(b.outItem().contains(":") ? b.outItem() : b.outItem(), 1), 0, in.size(), in); }
        add("ferment", st("cider_jug", 1), one("apple_juice_jug", 1)); add("ferment", st("berry_wine_jug", 1), one("berry_juice_jug", 1)); add("ferment", st("mead_jug", 4), one("water_jug", 1), one("honey_jug", 1)); add("ferment", st("ale_jug", 4), one("water_jug", 1), one("flour", 1));
        for (String j : List.of("apple_juice", "berry_juice")) add("press", st(j + "_jug", 1), any(s -> j.equals(Cellar.PressBE.kind(s))).stream().map(s -> s.copyWithCount(4)).toList(), one("jug", 1));
        add("press", st("honey_jug", 1), one("minecraft:honeycomb", 2), one("jug", 1)); add("press", st("beeswax", 1), one("minecraft:honeycomb", 2)); add("press", st("raw_cheese", 1), one("curd_bundle", 1));
        add("still", st("spirits_jug", 1), List.of(st("cider_jug", 1), st("berry_wine_jug", 1), st("mead_jug", 1), st("ale_jug", 1)), one("jug", 1)); add("quern", st("flour", 1), any(s -> s.is(Items.WHEAT) || s.is(Orchard.GRAIN)));
        add("age", st("cheese", 4), one("raw_cheese", 1)); add("age_dark", st("blue_cheese", 4), one("raw_cheese", 1)); add("fill", st("water_jug", 1), one("jug", 1)); add("milk", st("milk_jug", 1), one("jug", 1));
        add("pot", st("meal", 4), any(s -> Orchard.potFood(s) > 0), one("cooking_pot", 1), one("clay_bowl", 1));
        for (Item i : BuiltInRegistries.ITEM) { ItemStack s = new ItemStack(i); if (i == Items.AIR) continue; ItemStack c = Machines.crush(s); if (!c.isEmpty()) add("crush", c, List.of(s)); }
        add("dry", st("jerky", 1), any(s -> dev.livingseasons.age.DryingRackEntity.dries(s) && Homeware.driedFruit(s).isEmpty())); add("dry", st("dried_fruit", 1), any(s -> !Homeware.driedFruit(s).isEmpty()));
    }
    /** Lang key that says where to find an item that isn't made. */
    public static String foundKey(Item i) { return "handbook.flintfall.found." + BuiltInRegistries.ITEM.getKey(i).getPath(); }
    /** Items worth a page. */
    public static List<Item> pages() { List<Item> o = new ArrayList<>(); for (var e : Flintfall.ITEMS.getEntries()) if (!(e.get() instanceof SpawnEggItem) && e.get() != Chisel.CARVED.get().asItem()) o.add(e.get()); for (var id : Same.AS.values()) { Item i = BuiltInRegistries.ITEM.getValue(id); if (i != Items.AIR && !(i instanceof SpawnEggItem) && !o.contains(i)) o.add(i); } return o; }
}
