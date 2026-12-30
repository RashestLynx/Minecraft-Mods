package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.equipment.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ordinary armor lined with wool, clothes of fur, and how warm somebody is. */
public class WarmArmor {
	public static final TagKey<Item> WARM = TagKey.create(Registries.ITEM, LivingSeasons.id("warm_armor"));
	public static final TagKey<Item> HAND_WARMERS = TagKey.create(Registries.ITEM, LivingSeasons.id("hand_warmers"));
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final ArmorType[] PIECES = {ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS};
	public static Item STRAW_HAT;
	private static final List<Item> ALL = new ArrayList<>();
	/** How much cold one piece of fur keeps out. */
	private static final Map<Item, Float> FURS = new HashMap<>();

	public static void init() {
		set("leather", ArmorMaterials.LEATHER);
		set("copper", ArmorMaterials.COPPER);
		set("iron", ArmorMaterials.IRON);
		set("golden", ArmorMaterials.GOLD);
		set("diamond", ArmorMaterials.DIAMOND);
		set("netherite", ArmorMaterials.NETHERITE);
		fur("wolf_fur", 0.235F, 8, 1, 4, 3, 1);
		fur("bear_fur", 0.245F, 15, 2, 6, 5, 2);
		fur("mammoth_wool", 0.25F, 20, 3, 7, 6, 3);
		// Against the sand and the sun. A tank top and shorts are cooler than nothing at all.
		fur("desert", 0.02F, 12, 1, 2, 2, 1);
		for (ArmorType t : PIECES) Heat.cool(BuiltInRegistries.ITEM.getValue(LivingSeasons.id("desert_" + t.getName())), 0.15F);
		// Seen on the head as the thing it is, with its brim, so it has no layer of its own.
		STRAW_HAT = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("straw_hat")), Item::new, new Item.Properties().durability(80).repairable(Items.WHEAT)
			.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD).setEquipSound(SoundEvents.ARMOR_EQUIP_LEATHER).build()));
		Heat.cool(STRAW_HAT, 0.3F);
		ALL.add(STRAW_HAT);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(e -> ALL.forEach(e::accept));
	}

	/** Same protection, durability and enchanting as the plain armor. */
	private static void set(String name, ArmorMaterial m) {
		var asset = ResourceKey.create(EquipmentAssets.ROOT_ID, LivingSeasons.id("warm_" + m.assetId().identifier().getPath()));
		ArmorMaterial warm = new ArmorMaterial(m.durability(), m.defense(), m.enchantmentValue(), m.equipSound(), m.toughness(), m.knockbackResistance(), m.repairIngredient(), asset);
		for (ArmorType type : PIECES) {
			Item.Properties p = new Item.Properties().humanoidArmor(warm, type);
			if (m == ArmorMaterials.NETHERITE) p.fireResistant();
			ALL.add(Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("warm_" + name + "_" + type.getName())), Item::new, p));
		}
	}

	/** Clothes made of what an animal wore. The harder it is to bring down, the warmer: in a full set of mammoth wool nobody ever gets cold. */
	private static void fur(String name, float warm, int lasts, int head, int chest, int legs, int feet) {
		TagKey<Item> repairs = TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/" + name));
		ArmorMaterial m = new ArmorMaterial(lasts, Map.of(ArmorType.HELMET, head, ArmorType.CHESTPLATE, chest, ArmorType.LEGGINGS, legs, ArmorType.BOOTS, feet), 12, SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0, repairs, ResourceKey.create(EquipmentAssets.ROOT_ID, LivingSeasons.id(name)));
		for (ArmorType type : PIECES) {
			Item i = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name + "_" + type.getName())), Item::new, new Item.Properties().humanoidArmor(m, type));
			ALL.add(i);
			FURS.put(i, warm);
		}
	}

	/** Clothes from elsewhere in the mod. */
	public static void warm(Item i, float warm) {
		FURS.put(i, warm);
	}

	/** How much of the cold a piece of clothing keeps out if it is one of the furs or Flintfall's, or 0. */
	public static float fur(ItemStack s) {
		return FURS.getOrDefault(s.getItem(), 0F);
	}

	public static boolean holdsTorch(LivingEntity e) {
		return e.getMainHandItem().is(HAND_WARMERS) || e.getOffhandItem().is(HAND_WARMERS);
	}

	/** How much of the cold is kept out. A full warm set makes warmth last ten times as long; with a torch in hand as well it never runs out. */
	public static float protection(LivingEntity e) {
		float w = holdsTorch(e) && !e.isUnderWater() ? 0.25F : 0;
		for (EquipmentSlot slot : WORN) {
			ItemStack s = e.getItemBySlot(slot);
			if (FURS.containsKey(s.getItem())) w += FURS.get(s.getItem());
			else if (s.is(WARM)) w += 0.225F;
			else if (s.is(ItemTags.FREEZE_IMMUNE_WEARABLES)) w += 0.1125F;
		}
		return Math.min(1, w);
	}
}
