package dev.livingseasons.test;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.item.WarmArmor;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;

import java.util.*;

/** The recipes as drawn, for every material, and what wearing them does. */
public class WarmArmorTest {
	private static final Map<String, String> DRAWN = Map.of("helmet", "XXXXWX   ", "chestplate", "XWXXXXXXX", "leggings", "XXXXWXXWX", "boots", "W WX XX X");
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final String[] PIECES = {"helmet", "chestplate", "leggings", "boots"};

	private static Item warm(String m, String piece) {
		return BuiltInRegistries.ITEM.getValue(LivingSeasons.id("warm_" + m + "_" + piece));
	}

	@GameTest
	public void recipesAndWarmth(GameTestHelper helper) {
		List<String> wrong = new ArrayList<>();
		var level = helper.getLevel();
		Map<String, Item> metals = Map.of("leather", Items.LEATHER, "copper", Items.COPPER_INGOT, "iron", Items.IRON_INGOT, "golden", Items.GOLD_INGOT, "diamond", Items.DIAMOND, "netherite", Items.NETHERITE_INGOT);
		Item[] wool = {Items.WHITE_WOOL, Items.RED_WOOL, Items.BLACK_WOOL, Items.LIME_WOOL};
		int made = 0;
		for (var m : metals.entrySet()) for (String piece : PIECES) for (Item w : wool) {
			List<ItemStack> grid = new ArrayList<>();
			for (char c : DRAWN.get(piece).toCharArray()) grid.add(c == 'X' ? new ItemStack(m.getValue()) : c == 'W' ? new ItemStack(w) : ItemStack.EMPTY);
			CraftingInput in = CraftingInput.of(3, 3, grid);
			ItemStack out = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, in, level).map(r -> r.value().assemble(in, level.registryAccess())).orElse(ItemStack.EMPTY);
			if (out.is(warm(m.getKey(), piece)) && out.getCount() == 1) made++;
			else wrong.add(m.getKey() + " " + piece + " with " + w + " gave " + out);
		}
		SmithingRecipeInput smith = new SmithingRecipeInput(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), new ItemStack(warm("diamond", "boots")), new ItemStack(Items.NETHERITE_INGOT));
		if (!level.recipeAccess().getRecipeFor(RecipeType.SMITHING, smith, level).map(r -> r.value().assemble(smith, level.registryAccess())).orElse(ItemStack.EMPTY).is(warm("netherite", "boots"))) wrong.add("smithing");
		Player p = helper.makeMockPlayer(GameType.SURVIVAL);
		StringBuilder steps = new StringBuilder();
		for (int i = 0; i < 4; i++) {
			p.setItemSlot(SLOTS[i], new ItemStack(warm(new String[]{"iron", "leather", "golden", "diamond"}[i], PIECES[i])));
			steps.append(WarmArmor.protection(p)).append(' ');
			if (Math.abs(WarmArmor.protection(p) - 0.225F * (i + 1)) > 1e-4) wrong.add("warmth after " + PIECES[i]);
			p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
			if (Math.abs(WarmArmor.protection(p) - Math.min(1, 0.225F * (i + 1) + 0.25F)) > 1e-4) wrong.add("torch");
			p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
		}
		System.out.println("[claim " + (wrong.isEmpty() ? "ok]   " : "FAIL] ") + "warm armor: " + made + " of 96 recipes, warmth by pieces " + steps + wrong);
		if (wrong.isEmpty()) helper.succeed();
		else helper.fail(Component.literal(wrong.toString()));
	}

	/** Clothes of wolf, bear and mammoth: how they are made, and that each keeps you warmer than the one before. */
	@GameTest
	public void furs(GameTestHelper helper) {
		List<String> wrong = new ArrayList<>();
		var level = helper.getLevel();
		Map<String, String> drawn = Map.of("helmet", "PHPH H   ", "chestplate", "P PPHPHHH", "leggings", "PHPH HP P", "boots", "P PH H   ");
		String[][] kinds = {{"wolf_fur", "wolf_pelt"}, {"bear_fur", "bear_pelt"}, {"mammoth_wool", "mammoth_wool"}};
		float before = 0.9F;
		for (String[] kind : kinds) {
			Item of = BuiltInRegistries.ITEM.getValue(LivingSeasons.id(kind[1]));
			Player p = helper.makeMockPlayer(GameType.SURVIVAL);
			for (int i = 0; i < 4; i++) {
				Item piece = BuiltInRegistries.ITEM.getValue(LivingSeasons.id(kind[0] + "_" + PIECES[i]));
				for (Item hide : new Item[]{Items.LEATHER, BuiltInRegistries.ITEM.getValue(LivingSeasons.id("hide"))}) {
					List<ItemStack> grid = new ArrayList<>();
					for (char c : drawn.get(PIECES[i]).toCharArray()) grid.add(c == 'P' ? new ItemStack(of) : c == 'H' ? new ItemStack(hide) : ItemStack.EMPTY);
					CraftingInput in = CraftingInput.of(3, 3, grid);
					ItemStack out = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, in, level).map(r -> r.value().assemble(in, level.registryAccess())).orElse(ItemStack.EMPTY);
					if (piece == Items.AIR || !out.is(piece)) wrong.add(kind[0] + " " + PIECES[i] + " gave " + out);
				}
				ItemStack worn = new ItemStack(piece);
				if (p.getEquipmentSlotForItem(worn) != SLOTS[i]) wrong.add(piece + " is not worn there");
				if (!worn.isValidRepairItem(new ItemStack(of))) wrong.add(piece + " cannot be mended");
				p.setItemSlot(SLOTS[i], worn);
			}
			float now = WarmArmor.protection(p);
			if (now <= before) wrong.add(kind[0] + " " + now + " is no warmer than " + before);
			before = now;
		}
		if (before != 1) wrong.add("mammoth wool lets some cold in: " + before);
		if (wrong.isEmpty()) helper.succeed();
		else helper.fail(Component.literal(wrong.toString()));
	}
}
