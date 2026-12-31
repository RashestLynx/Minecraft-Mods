package dev.livingseasons.test;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.age.Ages;
import dev.livingseasons.age.Locks;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;

/** Whoever tests something of a later age has got that far. The tests of the ages themselves start with none. */
public class EveryAge implements ModInitializer {
	@Override
	public void onInitialize() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			Ages.reach(handler.player, "axe");
			Ages.reach(handler.player, "fire");
			for (String age : Locks.AGES) Ages.reach(handler.player, age);
		});
	}

	static void none(ServerPlayer p) {
		var all = p.level().getServer().getAdvancements();
		for (String s : new String[]{"axe", "fire", "stone", "bronze", "iron", "steel", "electric", "modern", "atomic"}) p.getAdvancements().revoke(all.get(LivingSeasons.id("ages/" + s)), "done");
	}
}
