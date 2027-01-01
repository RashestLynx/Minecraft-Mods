package dev.livingseasons.test;

import dev.livingseasons.drive.Cart;
import dev.livingseasons.drive.Train;
import dev.livingseasons.drive.Vehicles;
import dev.livingseasons.invent.Device;
import dev.livingseasons.invent.Invent;
import dev.livingseasons.invent.Photos;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;
import java.util.function.BiConsumer;

/** Rides the train and the chariot with the keys, takes a picture, and looks at the record player. */
public class RailClientTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final BlockPos AT = new BlockPos(0, Y, 24);

	private static void check(boolean ok, String claim) {
		System.out.println("[rail] " + (ok ? "ok " : "FAIL ") + claim);
	}

	private static void look(ClientGameTestContext c, float yaw, float pitch) {
		c.runOnClient(mc -> {
			mc.player.setYRot(yaw);
			mc.player.setXRot(pitch);
		});
	}

	private static void on(TestSingleplayerContext w, BiConsumer<ServerLevel, ServerPlayer> run) {
		w.getServer().runOnServer(s -> run.accept(s.overworld(), s.overworld().players().getFirst()));
	}

	private static <T extends Entity> T put(ServerLevel l, EntityType<T> type, double x, double z, float yaw) {
		T e = type.create(l, EntitySpawnReason.COMMAND);
		e.snapTo(x, Y, z, yaw, 0);
		l.addFreshEntity(e);
		return e;
	}

	private static void horse(ServerLevel l, double x, double z, ServerPlayer p) {
		AbstractHorse h = put(l, EntityType.HORSE, x, z, 0);
		h.setTamed(true);
		h.setOwner(p);
		h.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
	}

	/** How much the pace changes from tick to tick at most, and the pace at the end. */
	private static double[] ride(ClientGameTestContext c, int ticks) {
		double[] last = new double[3], out = new double[2];
		for (int i = 0; i < ticks; i++) {
			c.waitTick();
			double[] at = c.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
			double step = Math.hypot(at[0] - last[0], at[1] - last[1]);
			if (i > 1) out[0] = Math.max(out[0], Math.abs(step - last[2]));
			out[1] = step;
			last = new double[]{at[0], at[1], step};
		}
		return out;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(10));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("air")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			on(w, (l, p) -> {
				p.setGameMode(GameType.CREATIVE);
				l.setDayTime(5000);
				l.setWeatherParameters(24000, 0, false, false);
				for (int x = -40; x <= 14; x++) for (int z = -12; z <= 90; z++) l.setBlock(new BlockPos(x, Y - 1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				RailTest.loop(l, AT, 8, 20);
				p.teleportTo(l, 1, Y, 13, Set.of(), 80, 8, true);
				// The same three that one gets by hand, one behind the other
				Train t = put(l, Vehicles.LOCOMOTIVE, -7.5, 17.5, 0), a = put(l, Vehicles.PASSENGER, -7.5, 14.25, 0), b = put(l, Vehicles.FREIGHT, -7.5, 11.25, 0);
				t.fuel(Train.FULL);
				t.tick();
				a.couple(l);
				b.couple(l);
				check(t.cars().size() == 2, "two cars behind it: " + t.cars().size());
			});
			context.waitTicks(100);
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(5);
			context.takeScreenshot("train");
			on(w, (l, p) -> p.startRiding(l.getEntities(Vehicles.LOCOMOTIVE, e -> true).getFirst()));
			context.waitTicks(10);
			context.runOnClient(mc -> mc.options.hideGui = false);
			look(context, 0, 8);
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(30);
			context.takeScreenshot("train_seat");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			look(context, 40, 25);
			double[] e = ride(context, 120);
			check(e[1] > 0.4 && e[0] < 0.3, "the train goes evenly: " + e[0] + " at " + e[1]);
			context.takeScreenshot("train_ride");
			context.waitTicks(45);
			context.takeScreenshot("train_bend");
			context.getInput().releaseKey(o -> o.keyUp);
			on(w, (l, p) -> {
				p.stopRiding();
				for (var q : l.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(Train.class), x -> true)) q.discard();
				p.teleportTo(l, -24, Y, -4, Set.of(), 0, 0, true);
				Cart c = put(l, Vehicles.CHARIOT, -24, -4, 0);
				horse(l, -22.7, 1, p);
				horse(l, -25.3, 1, p);
				p.startRiding(c);
			});
			context.waitTicks(5);
			on(w, (l, p) -> ((Cart) p.getVehicle()).hitch(l, p));
			look(context, 0, 10);
			context.waitTicks(50);
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			context.waitTicks(3);
			context.takeScreenshot("chariot_seat");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(3);
			context.takeScreenshot("chariot_back");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(3);
			context.takeScreenshot("chariot_front");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.getInput().holdKey(o -> o.keyUp);
			context.waitTicks(25);
			e = ride(context, 50);
			context.takeScreenshot("chariot_ride");
			context.getInput().releaseKey(o -> o.keyUp);
			check(e[1] > 0.3 && e[0] < 0.1, "the chariot goes evenly: " + e[0] + " at " + e[1]);
			on(w, (l, p) -> {
				Entity c = p.getVehicle();
				p.stopRiding();
				if (c != null) c.discard();
				p.setGameMode(GameType.SURVIVAL);
				p.teleportTo(l, 0.5, Y, 14.5, Set.of(), 0, 6, true);
				put(l, EntityType.COW, -1, 19, 120);
				put(l, EntityType.SHEEP, 2, 20, 200);
				for (int y = 0; y < 4; y++) l.setBlock(new BlockPos(4, Y + y, 21), Blocks.OAK_LOG.defaultBlockState(), 3);
				var box = Invent.DEVICES.get(Device.Kind.RECORD_PLAYER);
				l.setBlock(new BlockPos(0, Y, 17), box.defaultBlockState().setValue(Device.FACING, Direction.NORTH).setValue(Device.LIT, true), 3);
				p.getInventory().clearContent();
				p.getInventory().setItem(0, new ItemStack(Photos.CAMERA));
				p.getInventory().setItem(1, new ItemStack(Items.PAPER, 3));
				p.getInventory().setSelectedSlot(0);
			});
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				mc.player.getInventory().setSelectedSlot(0);
			});
			look(context, 0, 8);
			context.waitTicks(40);
			context.takeScreenshot("camera_hand");
			context.getInput().pressKey(o -> o.keyUse);
			context.waitTicks(30);
			on(w, (l, p) -> {
				int at = -1;
				for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).is(Photos.PHOTO)) at = i;
				check(at >= 0 && p.getInventory().getItem(1).getCount() == 2, "a picture for a sheet of paper: " + at);
				if (at >= 0) {
					ItemStack s = p.getInventory().getItem(at);
					p.getInventory().setItem(at, ItemStack.EMPTY);
					p.getInventory().setItem(0, s);
				}
			});
			look(context, 0, 60);
			context.waitTicks(30);
			context.takeScreenshot("photograph");
			check(!context.computeOnClient(mc -> mc.options.hideGui), "the screen is as it was");
			look(context, 0, 40);
			context.waitTicks(5);
			context.takeScreenshot("record_player");
		}
	}
}
