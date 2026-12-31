package dev.livingseasons.gun;

import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import dev.livingseasons.arms.TacticalCrossbow;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.UseEffects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Every gun, what it shoots, and what can be put on it. The gunsmith's table does the putting on and taking off. */
public class Guns {
	/** Damage in half hearts, shots a second, shots before it is empty, seconds to load it, degrees it strays, how far it reaches, degrees it kicks up. The speed and the kick are those of the real ones. */
	public record Kind(String name, String ammo, float damage, float rate, int shots, float reload, float spread, int range, float kick, boolean auto, String sound, float pitch, List<String> fits) {
		/** A shotgun throws eight at once. They share the damage. */
		public int pellets() {
			return ammo.equals("shotgun_shell") ? 8 : 1;
		}
	}

	/** The place on a gun each attachment takes. */
	public static final Map<String, String> PLACES = Map.ofEntries(Map.entry("red_dot_sight", "sight"), Map.entry("scope", "sight"), Map.entry("long_range_scope", "sight"), Map.entry("suppressor", "muzzle"), Map.entry("compensator", "muzzle"), Map.entry("bayonet", "muzzle"), Map.entry("extended_magazine", "magazine"), Map.entry("drum_magazine", "magazine"), Map.entry("foregrip", "under"), Map.entry("bipod", "under"), Map.entry("laser_sight", "under"));
	public static final Map<String, DataComponentType<String>> ON = new LinkedHashMap<>();
	public static final DataComponentType<Integer> LOADED = component("gun_loaded", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
	/** The moment the magazine is in. Only there while it is being changed. */
	public static final DataComponentType<Long> READY = component("gun_ready", b -> b.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));
	public static final ResourceKey<DamageType> BULLET = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("bullet"));
	public static final Map<String, SoundEvent> SOUNDS = new HashMap<>();
	public static final Map<String, Item> ITEMS = new LinkedHashMap<>();
	public static final List<Gun> ALL = new ArrayList<>();

	static {
		for (String place : List.of("sight", "muzzle", "magazine", "under")) ON.put(place, component("gun_" + place, b -> b.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8)));
		for (String s : List.of("pistol", "smg", "rifle", "shotgun", "heavy", "musket", "suppressed", "reload", "empty")) SOUNDS.put(s, Registry.register(BuiltInRegistries.SOUND_EVENT, LivingSeasons.id("gun." + s), SoundEvent.createVariableRangeEvent(LivingSeasons.id("gun." + s))));
		for (String a : List.of("pistol_round", "rifle_round", "heavy_round", "shotgun_shell", "musket_ball")) item(a, Item::new, new Item.Properties());
		gun("colt_single_action_army", "pistol_round", 5, 1.667F, 6, 3F, 1.5F, 40, 1.56F, false, "pistol", 0.86F);
		gun("colt_python", "pistol_round", 6, 2.667F, 6, 2.8F, 1.2F, 45, 1.47F, false, "pistol", 0.91F, "red_dot_sight", "scope", "long_range_scope");
		gun("colt_1911", "pistol_round", 4, 4.0F, 7, 1.6F, 1.8F, 40, 1.25F, false, "pistol", 0.95F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine");
		gun("luger_p08", "pistol_round", 4, 4.0F, 8, 1.7F, 1.6F, 40, 1.01F, false, "pistol", 1.0F, "suppressor", "compensator", "extended_magazine", "drum_magazine");
		gun("glock_17", "pistol_round", 3, 5.0F, 17, 1.4F, 2F, 38, 1.09F, false, "pistol", 1.05F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("beretta_92", "pistol_round", 4, 5.0F, 15, 1.5F, 1.7F, 42, 1.0F, false, "pistol", 1.09F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("desert_eagle", "pistol_round", 8, 2.5F, 7, 2F, 2.2F, 50, 2.45F, false, "pistol", 1.14F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine");
		gun("thompson", "pistol_round", 4, 11.667F, 30, 2.4F, 3F, 45, 0.43F, true, "smg", 0.86F, "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("mp40", "pistol_round", 4, 8.333F, 32, 2.2F, 2.6F, 45, 0.34F, true, "smg", 0.93F, "suppressor", "compensator", "extended_magazine", "drum_magazine");
		gun("mp5", "pistol_round", 4, 13.333F, 30, 2F, 2F, 50, 0.4F, true, "smg", 1.0F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("uzi", "pistol_round", 3, 10.0F, 32, 2F, 3.4F, 38, 0.37F, true, "smg", 1.07F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine");
		gun("p90", "pistol_round", 3, 15.0F, 50, 2.6F, 2.6F, 48, 0.23F, true, "smg", 1.14F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "foregrip", "bipod", "laser_sight");
		gun("double_barrel", "shotgun_shell", 12, 2.5F, 2, 2.4F, 6F, 18, 1.76F, false, "shotgun", 0.86F);
		gun("remington_870", "shotgun_shell", 10, 1.333F, 6, 3.6F, 5F, 22, 1.7F, false, "shotgun", 1.0F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "bayonet");
		gun("spas_12", "shotgun_shell", 10, 4.0F, 8, 3.8F, 5F, 22, 1.49F, false, "shotgun", 1.14F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator");
		gun("brown_bess_musket", "musket_ball", 14, 1.0F, 1, 14.0F, 2.5F, 60, 1.89F, false, "musket", 0.86F, "bayonet");
		gun("winchester_1873", "rifle_round", 8, 2.0F, 12, 3.8F, 1F, 75, 0.64F, false, "rifle", 0.86F, "red_dot_sight", "scope", "long_range_scope");
		gun("mauser_98k", "rifle_round", 10, 0.667F, 5, 3.2F, 0.5F, 100, 1.42F, false, "rifle", 0.88F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "bayonet");
		gun("lee_enfield", "rifle_round", 10, 1.0F, 10, 3F, 0.6F, 95, 1.2F, false, "rifle", 0.91F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "bayonet", "extended_magazine", "drum_magazine");
		gun("m1_garand", "rifle_round", 9, 2.5F, 8, 2.4F, 0.8F, 90, 1.19F, false, "rifle", 0.93F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "bayonet");
		gun("dragunov_svd", "rifle_round", 11, 2.0F, 10, 2.6F, 0.4F, 120, 1.18F, false, "rifle", 0.95F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("stg_44", "rifle_round", 6, 9.167F, 30, 2.6F, 2F, 70, 0.7F, true, "rifle", 0.98F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("ak_47", "rifle_round", 7, 10.0F, 30, 2.5F, 2.4F, 70, 0.79F, true, "rifle", 1.0F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "bayonet", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("m16", "rifle_round", 6, 13.333F, 30, 2.4F, 1.6F, 80, 0.65F, true, "rifle", 1.02F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "bayonet", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("famas", "rifle_round", 6, 15.833F, 25, 2.6F, 2F, 72, 0.6F, true, "rifle", 1.05F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("steyr_aug", "rifle_round", 6, 11.667F, 30, 2.6F, 1.7F, 78, 0.64F, true, "rifle", 1.07F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("scar_l", "rifle_round", 6, 10.0F, 30, 2.4F, 1.7F, 78, 0.62F, true, "rifle", 1.09F, "red_dot_sight", "scope", "long_range_scope", "suppressor", "compensator", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		gun("mg_42", "rifle_round", 6, 20.0F, 100, 5F, 3F, 85, 0.83F, true, "rifle", 1.12F, "red_dot_sight", "scope", "long_range_scope", "foregrip", "bipod", "laser_sight");
		gun("minigun", "rifle_round", 5, 50.0F, 300, 7F, 3.6F, 80, 0.4F, true, "rifle", 1.14F);
		gun("barrett_m82", "heavy_round", 18, 1.0F, 10, 3.6F, 0.2F, 160, 2.18F, false, "heavy", 0.86F, "red_dot_sight", "scope", "long_range_scope", "extended_magazine", "drum_magazine", "foregrip", "bipod", "laser_sight");
		ITEMS.put("scope", BuiltInRegistries.ITEM.getValue(LivingSeasons.id("scope")));
		PLACES.keySet().stream().sorted().filter(a -> !a.equals("scope")).forEach(a -> item(a, Item::new, new Item.Properties().stacksTo(16)));
	}

	private static <T> DataComponentType<T> component(String name, Function<DataComponentType.Builder<T>, DataComponentType.Builder<T>> of) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id(name), of.apply(DataComponentType.builder()).build());
	}

	private static Item item(String name, Function<Item.Properties, Item> of, Item.Properties props) {
		Item i = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id(name)), of, props);
		ITEMS.put(name, i);
		return i;
	}

	private static void gun(String name, String ammo, float damage, float rate, int shots, float reload, float spread, int range, float kick, boolean auto, String sound, float pitch, String... fits) {
		Kind k = new Kind(name, ammo, damage, rate, shots, reload, spread, range, kick, auto, sound, pitch, List.of(fits));
		// Shooting neither slows you down nor stops you from running.
		ALL.add((Gun) item(name, p -> new Gun(p, k), new Item.Properties().stacksTo(1).component(LOADED, 0).component(DataComponents.USE_EFFECTS, new UseEffects(true, false, 1))));
	}

	public static void init() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, LivingSeasons.id("guns"), FabricItemGroup.builder().title(Component.translatable("itemGroup.living_seasons.guns"))
			.icon(() -> new ItemStack(ITEMS.get("ak_47"))).displayItems((params, out) -> ITEMS.values().forEach(out::accept)).build());
	}

	/** What is on that place of a gun, or nothing. */
	public static String on(ItemStack gun, String place) {
		return gun.getOrDefault(ON.get(place), "");
	}

	/** What can be put on this one. */
	public static List<String> fits(ItemStack s) {
		return s.getItem() instanceof Gun g ? g.kind.fits() : s.getItem() instanceof TacticalCrossbow ? TacticalCrossbow.FITS : List.of();
	}

	private static boolean takesParts(ItemStack s) {
		return s.getItem() instanceof Gun || s.getItem() instanceof TacticalCrossbow;
	}

	private static String name(ItemStack s) {
		return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
	}

	/** What comes out when these lie on the gunsmith's table: a gun with its attachments, or a gun alone without them. Nothing if they do not belong together. */
	public static ItemStack join(List<ItemStack> grid) {
		ItemStack gun = ItemStack.EMPTY;
		List<String> add = new ArrayList<>();
		for (ItemStack s : grid) {
			if (s.isEmpty()) continue;
			if (takesParts(s)) {
				if (!gun.isEmpty()) return ItemStack.EMPTY;
				gun = s;
			} else if (s.is(ITEMS.get(name(s))) && PLACES.containsKey(name(s))) add.add(name(s));
			else return ItemStack.EMPTY;
		}
		if (gun.isEmpty()) return gun;
		ItemStack out = gun.copyWithCount(1);
		out.remove(READY);
		if (add.isEmpty()) {
			if (ON.values().stream().noneMatch(out::has)) return ItemStack.EMPTY;
			ON.values().forEach(out::remove);
		}
		for (String a : add) {
			var place = ON.get(PLACES.get(a));
			if (!fits(out).contains(a) || add.stream().filter(b -> PLACES.get(b).equals(PLACES.get(a))).count() > 1 || a.equals(out.get(place))) return ItemStack.EMPTY;
			out.set(place, a);
		}
		if (!(out.getItem() instanceof Gun)) return out;
		out.set(LOADED, Math.min(out.getOrDefault(LOADED, 0), Gun.shots(out)));
		if (on(out, "muzzle").equals("bayonet")) out.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder().add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 6, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
			.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build());
		else out.remove(DataComponents.ATTRIBUTE_MODIFIERS);
		return out;
	}

	/** What that leaves over: attachments that came off, and shots that no longer fit. */
	public static List<ItemStack> leftover(List<ItemStack> grid) {
		ItemStack after = join(grid);
		if (after.isEmpty()) return List.of();
		ItemStack before = grid.stream().filter(Guns::takesParts).findFirst().orElseThrow();
		List<ItemStack> out = new ArrayList<>();
		for (String place : ON.keySet()) if (!on(before, place).isEmpty() && !on(before, place).equals(on(after, place))) out.add(new ItemStack(ITEMS.get(on(before, place))));
		int shots = before.getOrDefault(LOADED, 0) - after.getOrDefault(LOADED, 0);
		if (shots > 0) out.add(new ItemStack(ITEMS.get(((Gun) before.getItem()).kind.ammo()), Math.min(64, shots)));
		for (shots -= 64; shots > 0; shots -= 64) out.add(new ItemStack(ITEMS.get(((Gun) before.getItem()).kind.ammo()), Math.min(64, shots)));
		return out;
	}
}
