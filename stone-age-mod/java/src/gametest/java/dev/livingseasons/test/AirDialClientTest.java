package dev.livingseasons.test;

import dev.livingseasons.space.Moon;
import dev.livingseasons.space.MoonLand;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.Set;

/** Looks out through the visor with a full tank, a low one and one that is almost empty, and without the helmet. */
public class AirDialClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		try (TestSingleplayerContext w = context.worldBuilder().create()) {
			context.getInput().resizeWindow(1280, 720);
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				server.overworld().setDayTime(4000);
				p.setGameMode(GameType.SURVIVAL);
				EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
				for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], new ItemStack(Moon.CLOTHES.get(i)));
				p.getInventory().setItem(3, new ItemStack(Moon.AIR_TANK));
				p.teleportTo(server.getLevel(Moon.MOON), 3.6, MoonLand.height(3, 4) + 3, 4.4, Set.of(), 138, 12, true);
			});
			context.waitTicks(120);
			context.runOnClient(mc -> mc.gui.getChat().clearMessages(true));
			int[] spent = {120, 850, 1085, 1200};
			String[] names = {"air_plenty", "air_low", "air_almost_out", "air_none"};
			for (int i = 0; i < 4; i++) {
				int used = spent[i];
				w.getServer().runOnServer(s -> {
					ItemStack tank = new ItemStack(Moon.AIR_TANK);
					tank.setDamageValue(used);
					s.getLevel(Moon.MOON).players().getFirst().getInventory().setItem(3, tank);
				});
				context.waitTicks(6);
				int left = context.computeOnClient(mc -> Moon.airLeft(mc.player));
				System.out.println("[air] " + names[i] + " " + left);
				if (Math.abs(left - (Moon.TANK - used)) > 2) throw new AssertionError("not true: the dial knows the tank: " + left);
				context.takeScreenshot(names[i]);
			}
			w.getServer().runOnServer(s -> s.getLevel(Moon.MOON).players().getFirst().setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY));
			context.waitTicks(4);
			context.takeScreenshot("air_no_helmet");
		}
	}
}
