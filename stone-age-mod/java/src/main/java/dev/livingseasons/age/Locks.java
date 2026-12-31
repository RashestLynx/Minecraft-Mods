package dev.livingseasons.age;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The ages are climbed one after the other: what belongs to a later one can be neither made nor used before. Only where
 * the ages are played, and never in Creative.
 */
public class Locks {
	public static final List<String> AGES = List.of("stone", "bronze", "iron", "steel", "electric", "modern", "atomic");
	/** How far somebody is, 0 is the Stone Age. For each player, so that their own game knows it as well. */
	private static final AttachmentType<Integer> AGE = AttachmentRegistry.create(LivingSeasons.id("age"), b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
	/** Was there before there were locks, or has begun since. */
	private static final AttachmentType<Boolean> KNOWN = AttachmentRegistry.create(LivingSeasons.id("knows_locks"), b -> b.persistent(Codec.BOOL).copyOnDeath());
	private static final Map<Item, Integer> BELONGS = new HashMap<>();

	private static void read() {
		try (var in = new InputStreamReader(Locks.class.getResourceAsStream("/data/living_seasons/ages/belongs.json"), StandardCharsets.UTF_8)) {
			for (var e : JsonParser.parseReader(in).getAsJsonObject().entrySet()) for (var id : e.getValue().getAsJsonArray())
				BuiltInRegistries.ITEM.getOptional(Identifier.parse(id.getAsString())).ifPresent(i -> BELONGS.put(i, AGES.indexOf(e.getKey())));
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	/** The age a thing belongs to, 0 for what can always be used. */
	public static int age(Item i) {
		if (BELONGS.isEmpty()) read();
		return BELONGS.getOrDefault(i, 0);
	}

	public static int of(Player p) {
		return p.getAttachedOrElse(AGE, 0);
	}

	/** Works on both sides. */
	public static boolean locked(Player p, Item i) {
		return age(i) > of(p) && Ages.stone(p);
	}

	public static boolean locked(Player p, ItemStack s) {
		return !s.isEmpty() && locked(p, s.getItem());
	}

	public static Component name(int age) {
		return Component.translatable("living_seasons.age.name." + AGES.get(age));
	}

	/** Says when it can be used, and what to do for the next age. */
	public static void tell(Player p, Item i) {
		if (!(p instanceof ServerPlayer)) return;
		int next = of(p) + 1;
		p.displayClientMessage(Component.translatable("living_seasons.age.locked", name(age(i)), Component.translatable("living_seasons.age.goal." + AGES.get(next))), true);
	}

	/** Whether this is held back, and says so. */
	public static boolean stops(Player p, Item i) {
		if (!locked(p, i)) return false;
		tell(p, i);
		return true;
	}

	/** Once a second: how far somebody is, and off with what they may not wear yet. */
	static void look(ServerPlayer p) {
		int age = 0;
		while (age + 1 < AGES.size() && Ages.reached(p, AGES.get(age + 1))) age++;
		if (p.getAttachedOrElse(AGE, -1) != age) p.setAttached(AGE, age);
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
			ItemStack worn = p.getItemBySlot(slot);
			if (!stops(p, worn.getItem())) continue;
			p.setItemSlot(slot, ItemStack.EMPTY);
			if (!p.getInventory().add(worn)) p.drop(worn, false);
		}
	}

	/** Who comes along with things of a later age, from a world without locks, has got that far already. */
	static void welcome(ServerPlayer p, Map<String, List<Item>> steps) {
		if (p.hasAttached(KNOWN)) return;
		p.setAttached(KNOWN, true);
		int far = 0;
		for (int n = 1; n < AGES.size(); n++) {
			List<Item> key = steps.get(AGES.get(n));
			if (Ages.reached(p, AGES.get(n)) || p.getInventory().contains(s -> key.contains(s.getItem()))) far = n;
		}
		if (far == 0) return;
		for (String s : List.of("stone", "axe", "fire")) Ages.reach(p, s);
		for (int n = 1; n <= far; n++) Ages.reach(p, AGES.get(n));
	}

	public static void init() {
		UseItemCallback.EVENT.register((p, level, hand) -> stops(p, p.getItemInHand(hand).getItem()) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseBlockCallback.EVENT.register((p, level, hand, hit) -> !p.isSpectator() && (stops(p, level.getBlockState(hit.getBlockPos()).getBlock().asItem()) || stops(p, p.getItemInHand(hand).getItem())) ? InteractionResult.FAIL : InteractionResult.PASS);
		AttackEntityCallback.EVENT.register((p, level, hand, target, hit) -> stops(p, p.getMainHandItem().getItem()) ? InteractionResult.FAIL : InteractionResult.PASS);
		AttackBlockCallback.EVENT.register((p, level, hand, pos, side) -> stops(p, p.getMainHandItem().getItem()) ? InteractionResult.FAIL : InteractionResult.PASS);
		PlayerBlockBreakEvents.BEFORE.register((level, p, pos, s, be) -> !locked(p, p.getMainHandItem()));
	}
}
