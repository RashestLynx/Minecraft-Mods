package dev.livingseasons.test;

import static dev.livingseasons.pad.Pad.*;

import dev.livingseasons.air.Aircraft;
import dev.livingseasons.pad.Pad;
import dev.livingseasons.pad.PadBinds;
import dev.livingseasons.pad.PadScreen;
import dev.livingseasons.gun.Gun;
import dev.livingseasons.gun.Guns;
import java.util.Set;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.options.controls.ControlsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** Plays the game with a controller made of software. */
public class PadClientTest implements FabricClientGameTest {
	private static final int Y0 = 120;
	private final boolean[] down = new boolean[COUNT];
	private volatile float lx, ly, rx, ry;
	private ClientGameTestContext c;
	private int good;

	private void check(boolean ok, String claim) {
		System.out.println("[pad] " + (ok ? "ok   " : "FAIL ") + claim);
		if (!ok) {
			c.takeScreenshot("pad_failed");
			throw new AssertionError("not true: " + claim);
		}
		good++;
	}

	private <T> T see(Function<Minecraft, T> f) {
		return c.computeOnClient(f::apply);
	}

	private void press(int b, int ticks) {
		down[b] = true;
		c.waitTicks(ticks);
		down[b] = false;
		c.waitTicks(3);
	}

	private void press(int b) {
		press(b, 2);
	}

	private void stick(float x, float y, int ticks) {
		lx = x;
		ly = y;
		c.waitTicks(ticks);
		lx = ly = 0;
		c.waitTicks(3);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		Pad.Source was = Pad.source;
		Pad.source = s -> {
			System.arraycopy(down, 0, s.down, 0, COUNT);
			s.lx = lx;
			s.ly = ly;
			s.rx = rx;
			s.ry = ry;
			return true;
		};
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("pad")).create()) {
			context.getInput().resizeWindow(1280, 720);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				l.setDayTime(5000);
				for (int x = -8; x <= 8; x++) for (int z = -8; z <= 24; z++) l.setBlock(new BlockPos(x, Y0 - 1, z), Blocks.DIRT.defaultBlockState(), 2);
				p.teleportTo(l, 0.5, Y0, 0.5, Set.of(), 0, 0, true);
				p.getInventory().clearContent();
				p.getInventory().setItem(0, new ItemStack(Items.DIRT, 10));
				p.getInventory().setItem(1, new ItemStack(Items.TORCH, 5));
			});
			c.waitTicks(80);
			c.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
			check(see(mc -> mc.screen == null), "in the world");

			// Moving.
			double z = see(mc -> mc.player.getZ());
			stick(0, -1, 20);
			double far = see(mc -> mc.player.getZ()) - z;
			check(far > 2.5, "the left stick walks: " + far);
			z = see(mc -> mc.player.getZ());
			stick(0, 0.5F, 20);
			double slow = z - see(mc -> mc.player.getZ());
			check(slow > 0.4 && slow < far * 0.7, "half pushed is slower: " + slow);
			float yaw = see(mc -> mc.player.getYRot());
			rx = 0.5F;
			c.waitTicks(6);
			rx = 0;
			check(see(mc -> mc.player.getYRot()) > yaw + 5, "the right stick looks");
			c.runOnClient(mc -> {
				mc.player.setYRot(0);
				mc.player.setXRot(0);
			});
			down[A] = true;
			c.waitTicks(5);
			check(see(mc -> mc.player.getY()) > Y0 + 0.5, "A jumps");
			down[A] = false;
			c.waitTicks(15);
			press(B);
			check(see(mc -> mc.player.isShiftKeyDown()), "B sneaks, and stays down");
			press(B);
			check(!see(mc -> mc.player.isShiftKeyDown()), "B again: up");
			ly = -1;
			c.waitTicks(3);
			press(LS);
			check(see(mc -> mc.player.isSprinting()), "LS sprints");
			ly = 0;
			c.waitTicks(10);

			// Items and hands.
			press(RB);
			check(see(mc -> mc.player.getInventory().getSelectedSlot()) == 1, "RB: item to the right");
			press(X);
			c.waitTicks(5);
			check(see(mc -> mc.player.getOffhandItem().is(Items.TORCH)), "X puts the torch into the left hand");
			press(LB);
			check(see(mc -> mc.player.getInventory().getSelectedSlot()) == 0, "LB: item to the left");
			w.getServer().runOnServer(server -> server.overworld().players().getFirst().teleportTo(server.overworld(), 0.5, Y0, 0.5, Set.of(), 0, 60, true));
			c.waitTicks(10);
			press(LT);
			c.waitTicks(5);
			BlockPos on = new BlockPos(0, Y0, 1);
			check(see(mc -> mc.level.getBlockState(on).is(Blocks.DIRT)), "LT places a block");
			down[RT] = true;
			c.waitTicks(30);
			down[RT] = false;
			c.waitTicks(5);
			check(see(mc -> mc.level.getBlockState(on).isAir()), "RT held digs it out again");
			int dirt = see(mc -> mc.player.getInventory().countItem(Items.DIRT));
			press(DOWN);
			c.waitTicks(5);
			check(see(mc -> mc.player.getInventory().countItem(Items.DIRT)) == dirt - 1, "D-pad down drops one");
			press(UP);
			check(see(mc -> mc.options.getCameraType()) == CameraType.THIRD_PERSON_BACK, "D-pad up changes the view");
			press(UP);
			press(UP);

			// Menus.
			press(Y);
			c.waitTicks(5);
			check(see(mc -> mc.screen instanceof InventoryScreen), "Y opens the inventory");
			c.takeScreenshot("pad_bag");
			// To the first slot of the hotbar, with the D-pad alone.
			int tries = 0;
			while (tries++ < 40 && !see(mc -> over(mc) != null && over(mc).getContainerSlot() == 0 && over(mc).container == mc.player.getInventory())) {
				int[] way = see(mc -> way(mc));
				press(way[0] < -4 ? LEFT : way[0] > 4 ? RIGHT : way[1] > 0 ? DOWN : UP);
			}
			check(tries < 40, "the D-pad goes from slot to slot, " + tries + " presses");
			press(A);
			check(see(mc -> mc.player.containerMenu.getCarried().is(Items.DIRT)), "A takes the stack");
			// Twice within a quarter of a second is a double click, which collects instead.
			c.waitTicks(8);
			press(A);
			check(see(mc -> mc.player.containerMenu.getCarried().isEmpty()), "and puts it back");
			c.waitTicks(8);
			press(X);
			int half = see(mc -> mc.player.containerMenu.getCarried().getCount());
			check(half > 0 && half < dirt - 1, "X takes half: " + half);
			press(A);
			press(B);
			check(see(mc -> mc.screen == null), "B closes it");
			check(!see(mc -> mc.player.isShiftKeyDown()), "and that B does not sneak");
			press(RIGHT);
			c.waitTicks(5);
			check(see(mc -> mc.screen instanceof ChatScreen), "D-pad right: chat");
			press(A);
			press(RIGHT);
			press(A);
			c.takeScreenshot("pad_keyboard");
			press(MENU);
			c.waitTicks(5);
			check(see(mc -> mc.screen == null && mc.gui.getChat().getRecentChat().contains("ty")), "typed and sent: " + see(mc -> mc.gui.getChat().getRecentChat().toString()));
			press(MENU);
			c.waitTicks(5);
			check(see(mc -> mc.screen instanceof PauseScreen), "Menu pauses");
			press(B);
			check(see(mc -> mc.screen == null), "and B goes on");
			press(VIEW);
			c.waitTicks(5);
			check(see(mc -> mc.screen != null), "View opens the handbook: " + see(mc -> mc.screen));
			c.takeScreenshot("pad_handbook");
			press(B);
			c.waitTicks(3);
			c.runOnClient(mc -> mc.setScreen(null));

			// Choosing other buttons.
			c.runOnClient(mc -> mc.setScreen(new ControlsScreen(null, mc.options)));
			c.waitTicks(5);
			c.takeScreenshot("pad_controls");
			c.runOnClient(mc -> mc.setScreen(new PadScreen(null)));
			c.waitTicks(5);
			c.takeScreenshot("pad_screen");
			// Each kind of controller shows its own buttons.
			check(Pad.kind("030000004c050000e60c000000000000", "Wireless Controller") == PLAYSTATION && Pad.kind("030000007e0500000920000000000000", "Pro Controller") == SWITCH && Pad.kind("030000005e0400008e02000000000000", "Controller") == XBOX && Pad.kind("78696e70757401000000000000000000", "XInput Gamepad (GLFW)") == XBOX && Pad.kind(null, "PS5 Controller") == PLAYSTATION, "a PS5, a Switch and an Xbox controller are told apart");
			c.runOnClient(mc -> Pad.found(PLAYSTATION));
			c.waitTicks(3);
			check(Pad.name(A).equals("Cross") && Pad.name(LT).equals("L2"), "PlayStation: Cross and L2");
			c.takeScreenshot("pad_screen_playstation");
			c.runOnClient(mc -> Pad.found(SWITCH));
			c.waitTicks(3);
			check(Pad.name(A).equals("A") && Pad.name(Y).equals("X") && Pad.name(LT).equals("ZL"), "Switch: A, X on top and ZL");
			c.takeScreenshot("pad_screen_switch");
			c.runOnClient(mc -> mc.setScreen(new InventoryScreen(mc.player)));
			c.waitTicks(5);
			c.takeScreenshot("pad_bag_switch");
			press(B);
			check(see(mc -> mc.screen instanceof InventoryScreen), "on a Switch controller the button below is B, the one on the right is A: that one does not close");
			press(A);
			check(see(mc -> mc.screen == null), "the one below does");
			c.runOnClient(mc -> {
				Pad.found(PLAYSTATION);
				mc.setScreen(new InventoryScreen(mc.player));
			});
			c.waitTicks(5);
			c.takeScreenshot("pad_bag_playstation");
			c.runOnClient(mc -> {
				PadBinds.kind = XBOX;
			});
			check(Pad.name(A).equals("A") && Pad.style() == XBOX, "the settings can say which buttons to show");
			c.runOnClient(mc -> {
				PadBinds.kind = -1;
				Pad.found(XBOX);
				mc.setScreen(new PadScreen(null));
			});
			c.waitTicks(5);
			c.runOnClient(mc -> {
				PadBinds.reset();
				PadBinds.set("jump", X);
			});
			check(PadBinds.of(X).equals("jump") && PadBinds.of(A).equals("swap"), "two buttons change places");
			press(B);
			c.waitTicks(3);
			c.runOnClient(mc -> mc.setScreen(null));
			c.waitTicks(3);
			down[X] = true;
			c.waitTicks(5);
			check(see(mc -> mc.player.getY()) > Y0 + 0.5, "now X jumps");
			down[X] = false;
			c.waitTicks(15);
			c.runOnClient(mc -> PadBinds.reset());

			// The things of this mod.
			w.getServer().runOnServer(server -> {
				ServerPlayer p = server.overworld().players().getFirst();
				Gun gun = (Gun) BuiltInRegistries.ITEM.stream().filter(i -> i instanceof Gun).findFirst().orElseThrow();
				p.getInventory().clearContent();
				p.setGameMode(GameType.CREATIVE);
				ItemStack s = new ItemStack(gun);
				s.set(Guns.LOADED, 0);
				p.getInventory().setItem(0, s);
			});
			c.waitTicks(10);
			press(X);
			c.waitTicks(3);
			check(see(mc -> mc.player.getMainHandItem().getItem() instanceof Gun && (mc.player.getMainHandItem().has(Guns.READY) || mc.player.getMainHandItem().getOrDefault(Guns.LOADED, 0) > 0)), "X reloads a gun, and it stays in the hand");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.SURVIVAL);
				Aircraft a = Aircraft.HELICOPTER.create(l, EntitySpawnReason.COMMAND);
				a.snapTo(0.5, Y0, 8.5, 0, 0);
				a.fill(Aircraft.TANK);
				l.addFreshEntity(a);
				p.startRiding(a);
			});
			c.waitTicks(10);
			down[A] = true;
			c.waitTicks(80);
			down[A] = false;
			check(see(mc -> mc.player.getVehicle() != null && mc.player.getY() > Y0 + 10), "a helicopter climbs with A: " + see(mc -> mc.player.getY()));
			c.takeScreenshot("pad_flies");
			press(B, 5);
			c.waitTicks(5);
			check(see(mc -> mc.player.getVehicle() == null), "B gets off");
			System.out.println("[pad] all " + good + " good");
		} finally {
			Pad.source = was;
		}
	}

	private static net.minecraft.world.inventory.Slot over(Minecraft mc) {
		return ((dev.livingseasons.mixin.client.HoveredSlot) mc.screen).stoneAge$hovered();
	}

	/** From the pointer to the first slot of the hotbar. */
	private static int[] way(Minecraft mc) {
		var at = (dev.livingseasons.pad.mixin.ScreenPlace) mc.screen;
		var o = mc.player.inventoryMenu.slots.stream().filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() == 0).findFirst().orElseThrow();
		return new int[] {at.livingSeasons$left() + o.x + 8 - (int) mc.mouseHandler.getScaledXPos(mc.getWindow()), at.livingSeasons$top() + o.y + 8 - (int) mc.mouseHandler.getScaledYPos(mc.getWindow())};
	}
}
