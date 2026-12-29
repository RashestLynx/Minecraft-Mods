package dev.livingseasons.test;

import dev.livingseasons.item.Backpack;
import dev.livingseasons.item.Parachute;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.Set;

/** Somebody falls from high up, presses jump, and comes down unhurt. */
public class ParachuteClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext c) {
		try (TestSingleplayerContext w = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("garden")).create()) {
			c.getInput().resizeWindow(1280, 720);
			c.waitTicks(200);
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				server.overworld().setDayTime(5000);
				server.overworld().setWeatherParameters(12000, 0, false, false);
				p.setGameMode(GameType.SURVIVAL);
				ItemStack pack = new ItemStack(Backpack.BACKPACK);
				pack.set(DataComponents.BASE_COLOR, DyeColor.RED);
				Backpack.wear(p, pack);
				int i = 0;
				for (DyeColor d : new DyeColor[] {DyeColor.WHITE, DyeColor.LIME, DyeColor.BLUE, DyeColor.YELLOW, DyeColor.BLACK, DyeColor.PINK}) {
					ItemStack s = new ItemStack(Backpack.BACKPACK);
					s.set(DataComponents.BASE_COLOR, d);
					p.getInventory().setItem(i++, s);
				}
				p.getInventory().setItem(i, new ItemStack(Parachute.PARACHUTE));
				p.getInventory().setSelectedSlot(8);
				p.teleportTo(server.overworld(), p.getX(), 180, p.getZ(), Set.of(), 0, 12, true);
			});
			c.waitTicks(25);
			c.getInput().pressKey(o -> o.keyJump);
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			c.waitTicks(40);
			c.takeScreenshot("parachute_back");
			if (!w.getServer().computeOnServer(s -> Parachute.isOpen(s.overworld().players().getFirst()))) throw new AssertionError("it did not open");
			double before = c.computeOnClient(mc -> mc.player.getY()), z = c.computeOnClient(mc -> mc.player.getZ());
			c.waitTicks(40);
			double sank = before - c.computeOnClient(mc -> mc.player.getY()), went = c.computeOnClient(mc -> mc.player.getZ()) - z;
			if (sank < 3 || sank > 12 || went < 5) throw new AssertionError("sank " + sank + " and went " + went + " in two seconds");
			c.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
				mc.options.hideGui = true;
			});
			c.waitTicks(10);
			c.takeScreenshot("parachute_front");
			c.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				mc.options.hideGui = false;
			});
			c.waitTicks(10);
			c.takeScreenshot("parachute_first");
			w.getServer().runOnServer(s -> {
				ServerPlayer p = s.overworld().players().getFirst();
				p.teleportTo(s.overworld(), p.getX(), s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()) + 15, p.getZ(), Set.of(), 0, 12, true);
			});
			c.waitTicks(200);
			boolean well = w.getServer().computeOnServer(s -> {
				ServerPlayer p = s.overworld().players().getFirst();
				return !Parachute.isOpen(p) && p.isAlive() && p.getHealth() == p.getMaxHealth();
			});
			c.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			c.waitTicks(20);
			c.takeScreenshot("parachute_landed");
			if (!well) throw new AssertionError("still open or hurt after landing");
		}
	}
}
