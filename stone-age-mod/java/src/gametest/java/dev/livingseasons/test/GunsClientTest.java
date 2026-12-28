package dev.livingseasons.test;

import dev.livingseasons.gun.Guns;
import dev.livingseasons.metal.Metals;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Map;

/** Holds guns, looks through scopes, fires with the real button and takes pictures. */
public class GunsClientTest implements FabricClientGameTest {
	private static ItemStack gun(String name, String... on) {
		ItemStack s = new ItemStack(Guns.ITEMS.get(name));
		for (String a : on) s.set(Guns.ON.get(Guns.PLACES.get(a)), a);
		s.set(Guns.LOADED, dev.livingseasons.gun.Gun.shots(s));
		return s;
	}

	private static void hold(TestSingleplayerContext w, ItemStack s) {
		w.getServer().runOnServer(server -> server.overworld().players().getFirst().setItemInHand(InteractionHand.MAIN_HAND, s));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			context.getInput().resizeWindow(1280, 720);
			BlockPos[] o = new BlockPos[1];
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				l.setDayTime(6000);
				o[0] = p.blockPosition().above(60);
				for (int x = -6; x <= 6; x++) for (int z = -4; z <= 30; z++) l.setBlockAndUpdate(o[0].offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
				for (int x = -6; x <= 6; x++) for (int y = 0; y < 6; y++) l.setBlockAndUpdate(o[0].offset(x, y, 30), Blocks.WHITE_CONCRETE.defaultBlockState());
				p.teleportTo(l, o[0].getX() + 0.5, o[0].getY(), o[0].getZ() + 0.5, java.util.Set.of(), 0, 0, true);
				var cow = EntityType.COW.create(l, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				cow.setNoAi(true);
				cow.snapTo(o[0].getX() + 0.5, o[0].getY(), o[0].getZ() + 25.5, 90, 0);
				l.addFreshEntity(cow);
			});
			context.waitTicks(60);
			for (var e : Map.of("ak", gun("ak_47"), "ak_full", gun("ak_47", "red_dot_sight", "suppressor", "drum_magazine", "foregrip"), "glock", gun("glock_17"), "barrett", gun("barrett_m82", "long_range_scope", "bipod"), "musket", gun("brown_bess_musket", "bayonet"), "minigun", gun("minigun")).entrySet()) {
				hold(w, e.getValue());
				context.waitTicks(25);
				context.takeScreenshot("gun_first_" + e.getKey());
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
				context.waitTicks(5);
				context.takeScreenshot("gun_front_" + e.getKey());
				context.runOnClient(mc -> {
					mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
					mc.player.setYBodyRot(0);
				});
				context.waitTicks(5);
				context.takeScreenshot("gun_back_" + e.getKey());
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			}
			// The fire at the end of the barrel, from behind the gun and from the side, by day and by night.
			boolean[] firing = {false};
			net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
				if (!firing[0] || mc.player == null) return;
				dev.livingseasons.gun.Gun.fired.accept(mc.player);
				for (var x : mc.level.entitiesForRendering()) if (x.getType() == EntityType.MANNEQUIN) dev.livingseasons.client.GunFire.shot(x.getId());
			});
			w.getServer().runOnServer(server -> {
				var stand = EntityType.MANNEQUIN.create(server.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				stand.snapTo(o[0].getX() + 1.5, o[0].getY(), o[0].getZ() + 3.1, 90, 0);
				stand.setYHeadRot(90);
				stand.setYBodyRot(90);
				stand.addTag("shooter");
				server.overworld().addFreshEntity(stand);
			});
			for (var e : Map.of("ak", gun("ak_47"), "quiet", gun("ak_47", "suppressor"), "glock", gun("glock_17"), "musket", gun("brown_bess_musket"), "minigun", gun("minigun"), "shotgun", gun("remington_870")).entrySet()) {
				hold(w, e.getValue());
				w.getServer().runOnServer(server -> server.overworld().getEntitiesOfClass(net.minecraft.world.entity.decoration.Mannequin.class, server.overworld().players().getFirst().getBoundingBox().inflate(9)).forEach(x -> x.setItemInHand(InteractionHand.MAIN_HAND, e.getValue().copy())));
				context.waitTicks(20);
				context.takeScreenshot("gun_side_" + e.getKey());
				firing[0] = true;
				context.waitTicks(3);
				context.takeScreenshot("gun_fire_" + e.getKey());
				firing[0] = false;
				context.waitTicks(6);
			}
			w.getServer().runOnServer(server -> server.overworld().setDayTime(18000));
			hold(w, gun("ak_47"));
			context.waitTicks(20);
			firing[0] = true;
			context.waitTicks(3);
			context.takeScreenshot("gun_fire_night");
			firing[0] = false;
			w.getServer().runOnServer(server -> server.overworld().setDayTime(6000));
			// Through the scope.
			hold(w, gun("barrett_m82", "long_range_scope"));
			context.getInput().holdKey(m -> m.keyShift);
			context.waitTicks(30);
			float zoom = context.computeOnClient(mc -> mc.player.getFieldOfViewModifier(true, 1));
			context.takeScreenshot("gun_scope");
			context.getInput().releaseKey(m -> m.keyShift);
			if (Math.abs(zoom - 0.125F) > 0.001F) throw new AssertionError("no zoom: " + zoom);
			// One second with the real button.
			hold(w, gun("ak_47"));
			context.waitTicks(10);
			context.getInput().holdKeyFor(m -> m.keyUse, 20);
			context.waitTicks(10);
			int left = w.getServer().computeOnServer(server -> server.overworld().players().getFirst().getMainHandItem().getOrDefault(Guns.LOADED, 0));
			float up = context.computeOnClient(mc -> mc.player.getXRot());
			System.out.println("[guns] after a second the AK has " + left + " left, the view went up to " + up);
			context.takeScreenshot("gun_fired");
			if (left > 21 || left < 18 || up >= 0) throw new AssertionError("fired " + (30 - left) + ", kick " + up);
			// R reloads.
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().getInventory().add(new ItemStack(Guns.ITEMS.get("rifle_round"), 64)));
			context.getInput().pressKey(m -> dev.livingseasons.client.GunHud.RELOAD);
			context.waitTicks(60);
			int full = w.getServer().computeOnServer(server -> server.overworld().players().getFirst().getMainHandItem().getOrDefault(Guns.LOADED, 0));
			if (full != 30) throw new AssertionError("R did not reload: " + full);
			// Every gun in the bag, and the table putting one together.
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				p.getInventory().clearContent();
				int i = 0;
				for (var g : Guns.ALL) p.getInventory().setItem(i++, new ItemStack(g));
				for (String a : new String[]{"red_dot_sight", "suppressor", "drum_magazine", "bipod", "rifle_round", "shotgun_shell"}) p.getInventory().setItem(i++, new ItemStack(Guns.ITEMS.get(a)));
				server.overworld().setBlockAndUpdate(o[0].offset(0, 1, 2), Metals.GUNSMITH_TABLE.defaultBlockState());
				p.teleportTo(server.overworld(), o[0].getX() + 0.5, o[0].getY(), o[0].getZ() + 0.5, java.util.Set.of(), 0, 0, true);
				p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, q) -> new dev.livingseasons.metal.GunsmithMenu(id, inv, net.minecraft.world.inventory.ContainerLevelAccess.create(server.overworld(), o[0].offset(0, 1, 2))), net.minecraft.network.chat.Component.literal("Gunsmith Table")));
				p.containerMenu.getSlot(2).set(new ItemStack(Guns.ITEMS.get("long_range_scope")));
				p.containerMenu.getSlot(5).set(gun("ak_47"));
				p.containerMenu.getSlot(6).set(new ItemStack(Guns.ITEMS.get("bayonet")));
			});
			context.waitTicks(15);
			context.takeScreenshot("gun_table");
		}
	}
}
