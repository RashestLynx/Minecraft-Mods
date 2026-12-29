package dev.livingseasons.test;

import dev.flintfall.*;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.storage.loot.LootTable;

/** Is everything from Flintfall there, whole, and can it be had? */
public class FlintDataTest {
	private static void none(GameTestHelper h, Collection<String> bad, String what) {
		if (!bad.isEmpty()) System.out.println("[claim BAD]  " + what + ": " + bad.size() + " " + bad);
		else System.out.println("[claim ok]   " + what);
		failed |= !bad.isEmpty();
	}
	private static boolean failed;
	private static boolean file(String f) { return FlintDataTest.class.getResource(f) != null; }

	@GameTest(maxTicks = 200)
	public void everything(GameTestHelper h) throws Exception {
		failed = false;
		var level = h.getLevel(); var server = level.getServer();
		String lang = new String(FlintDataTest.class.getResourceAsStream("/assets/flintfall/lang/en_us.json").readAllBytes(), "UTF-8");
		List<String> noName = new ArrayList<>(), noLook = new ArrayList<>(), noBlock = new ArrayList<>(), noLoot = new ArrayList<>(), noWay = new ArrayList<>(), gone = new ArrayList<>(), two = new ArrayList<>(), lost = new ArrayList<>(), noTexture = new ArrayList<>();
		for (Item i : BuiltInRegistries.ITEM) {
			Identifier id = BuiltInRegistries.ITEM.getKey(i);
			if (!id.getNamespace().equals("flintfall")) continue;
			if (!lang.contains("\"" + i.getDescriptionId() + "\"")) noName.add(id.getPath());
			if (!file("/assets/flintfall/items/" + id.getPath() + ".json")) noLook.add(id.getPath());
		}
		for (var b : BuiltInRegistries.BLOCK) {
			Identifier id = BuiltInRegistries.BLOCK.getKey(b);
			if (!id.getNamespace().equals("flintfall")) continue;
			if (!file("/assets/flintfall/blockstates/" + id.getPath() + ".json")) noBlock.add(id.getPath());
			if (!lang.contains("\"" + b.getDescriptionId() + "\"")) noName.add("block " + id.getPath());
			var t = b.getLootTable();
			if (t.isPresent() && server.reloadableRegistries().getLootTable(t.get()) == LootTable.EMPTY) noLoot.add(id.getPath());
		}
		for (var e : BuiltInRegistries.ENTITY_TYPE) if (BuiltInRegistries.ENTITY_TYPE.getKey(e).getNamespace().equals("flintfall") && !lang.contains("\"" + e.getDescriptionId() + "\"")) noName.add(e.getDescriptionId());
		for (var s : Same.AS.entrySet()) if (!BuiltInRegistries.ITEM.containsKey(s.getValue())) gone.add(s.getKey() + "=" + s.getValue());
		none(h, noName, "every item, block and creature has a name");
		none(h, noLook, "every item has a picture");
		none(h, noBlock, "every block has a look");
		none(h, noLoot, "every block drops something or is meant not to");
		none(h, gone, "everything the Stone Age mod keeps instead exists");

		var all = server.getRecipeManager().getRecipes();
		var book = new Handbook(all, level);
		for (Item i : Handbook.pages()) if (book.making(i).isEmpty() && !lang.contains("\"" + Handbook.foundKey(i) + "\"")) noWay.add(BuiltInRegistries.ITEM.getKey(i).toString());
		none(h, noWay, "the handbook says how to get every item");

		int ours = 0; List<RecipeHolder<CraftingRecipe>> crafting = new ArrayList<>();
		for (var r : all) { if (r.id().identifier().getNamespace().equals("flintfall")) ours++; if (r.value() instanceof CraftingRecipe) { @SuppressWarnings("unchecked") var c = (RecipeHolder<CraftingRecipe>) (RecipeHolder<?>) r; crafting.add(c); } }
		var dir = new java.io.File(FlintDataTest.class.getResource("/data/flintfall/recipe").toURI());
		for (String f : dir.list()) if (server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("flintfall", f.replace(".json", "")))).isEmpty()) lost.add(f);
		none(h, lost, "all " + dir.list().length + " recipes were read, " + ours + " in all");
		for (var r : crafting) {
			if (!r.id().identifier().getNamespace().equals("flintfall")) continue;
			for (int pick = 0; pick < 4; pick++) {
				CraftingInput in = laid(r.value(), pick); if (in == null) continue;
				var hits = crafting.stream().filter(x -> x.value().matches(in, level)).toList();
				if (hits.size() == 1 && hits.getFirst() == r) continue;
				Set<String> out = new TreeSet<>(); for (var x : hits) out.add(x.id().identifier() + "->" + x.value().assemble(in, level.registryAccess()));
				two.add(r.id().identifier().getPath() + " " + out); break;
			}
		}
		none(h, two, "no two recipes want the same things in the same places");
		h.assertTrue(!failed, Component.literal("see [claim BAD] above"));
		h.succeed();
	}

	private static ItemStack one(Ingredient i, int pick) { var l = i.items().toList(); return l.isEmpty() ? ItemStack.EMPTY : new ItemStack(l.get(pick * 7 % l.size())); }
	private static CraftingInput laid(CraftingRecipe r, int pick) {
		if (r instanceof ShapedRecipe s) { List<ItemStack> l = new ArrayList<>(); for (var i : s.getIngredients()) l.add(i.map(x -> one(x, pick)).orElse(ItemStack.EMPTY)); return CraftingInput.of(s.getWidth(), s.getHeight(), l); }
		var in = r.placementInfo().ingredients(); if (in.isEmpty()) return null;
		List<ItemStack> l = new ArrayList<>(); for (Ingredient i : in) l.add(one(i, pick)); while (l.size() < 9) l.add(ItemStack.EMPTY); return CraftingInput.of(3, 3, l);
	}
}
