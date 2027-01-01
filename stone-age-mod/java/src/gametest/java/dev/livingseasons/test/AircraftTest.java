package dev.livingseasons.test;

import dev.livingseasons.air.Aircraft;
import dev.livingseasons.air.VehicleBench;
import dev.livingseasons.air.FallingBomb;
import dev.livingseasons.lab.Chemistry;
import dev.livingseasons.lab.Nukes;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/** Planes and helicopters: made from parts, how they fly, and what hangs under them. */
public class AircraftTest {
	private static final Input NOTHING = Input.EMPTY, AHEAD = new Input(true, false, false, false, false, false, false), UP = new Input(false, false, false, false, true, false, false);

	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	/** Not in the world, so that only the test moves it. High up, where nothing is in the way. */
	private static Aircraft craft(GameTestHelper h, EntityType<Aircraft> type, double y) {
		Aircraft a = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
		BlockPos o = h.absolutePos(BlockPos.ZERO);
		a.snapTo(o.getX(), y, o.getZ(), 0, 0);
		return a;
	}

	private static void fly(Aircraft a, int ticks, Input keys, float look, float tilt, boolean power) {
		for (int i = 0; i < ticks; i++) {
			a.setDeltaMovement(a.steer(keys, look, tilt, power));
			a.go();
		}
	}

	@GameTest
	public void everyPartIsMadeAtTheWorkbench(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		Set<Item> made = new HashSet<>();
		for (var r : l.recipeAccess().getRecipes()) if (r.value() instanceof VehicleBench.Plan p) {
			ItemStack out = p.assemble(net.minecraft.world.item.crafting.CraftingInput.EMPTY, l.registryAccess());
			made.add(out.getItem());
		}
		for (Item i : Aircraft.PARTS) check(h, made.contains(i), "a plan for " + i);
		check(h, made.contains(Aircraft.PLANE_ITEM) && made.contains(Aircraft.HELICOPTER_ITEM), "both can be put together");
		check(h, VehicleBench.plans(l).size() == 1 + Aircraft.PARTS.size() + 2 + dev.livingseasons.drive.Vehicles.CAR_PARTS.size() + 3 + dev.livingseasons.space.Moon.PARTS.size() + 2 + 2 + 5, "sneaking tells of all of them");
		check(h, l.recipeAccess().getRecipes().stream().anyMatch(r -> r.id().identifier().getPath().equals("vehicle_workbench")), "the workbench is craftable");
		h.succeed();
	}

	@GameTest
	public void thePlaneIsPutTogetherFromItsParts(GameTestHelper h) {
		h.setBlock(1, 1, 1, VehicleBench.BLOCK);
		var p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		BlockPos at = h.absolutePos(new BlockPos(1, 1, 1));
		p.snapTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
		var menu = new VehicleBench.Menu(1, p.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(h.getLevel(), at));
		String[] plane = {"engine", "propeller", "bomb_rack", "aircraft_wing", "plane_body", "aircraft_wing", "landing_gear", "aircraft_tail", "aircraft_controls"};
		for (int i = 0; i < 9; i++) menu.getSlot(i + 1).set(new ItemStack(BuiltInRegistries.ITEM.getValue(dev.livingseasons.LivingSeasons.id(plane[i]))));
		check(h, menu.getSlot(0).getItem().is(Aircraft.PLANE_ITEM), "nine parts are a plane: " + menu.getSlot(0).getItem());
		for (int i = 0; i < 9; i++) menu.getSlot(i + 1).set(ItemStack.EMPTY);
		for (int i = 1; i < 4; i++) menu.getSlot(i).set(new ItemStack(Items.STICK));
		check(h, menu.getSlot(0).getItem().isEmpty(), "sticks are not");
		p.discard();
		h.succeed();
	}

	@GameTest
	public void thePlaneFlies(GameTestHelper h) {
		Aircraft a = craft(h, Aircraft.PLANE, 220);
		fly(a, 160, AHEAD, 0, 0, true);
		check(h, a.getDeltaMovement().z > Aircraft.FAST - 0.05, "it gets fast: " + a.getDeltaMovement());
		double y = a.getY();
		fly(a, 60, AHEAD, 0, -30, true);
		check(h, a.getY() > y + 20, "it climbs where one looks up: " + (a.getY() - y));
		fly(a, 60, AHEAD, 0, 0, true);
		y = a.getY();
		fly(a, 40, AHEAD, 0, 0, true);
		check(h, Math.abs(a.getY() - y) < 1, "and flies level: " + (a.getY() - y));
		// Smooth: neither its way nor its nose ever jumps.
		double jerk = 0, bends = 0;
		float before = a.getYRot(), rate = 0;
		Vec3 v = a.getDeltaMovement();
		for (int i = 0; i < 100; i++) {
			fly(a, 1, AHEAD, 90, 0, true);
			jerk = Math.max(jerk, a.getDeltaMovement().subtract(v).length());
			bends = Math.max(bends, Math.abs(a.getYRot() - before - rate));
			rate = a.getYRot() - before;
			before = a.getYRot();
			v = a.getDeltaMovement();
		}
		check(h, Math.abs(a.getYRot() - 90) < 4, "it turns to where one looks: " + a.getYRot());
		check(h, jerk < 0.09 && bends < 1.01, "without a jolt: " + jerk + " " + bends);
		y = a.getY();
		fly(a, 100, NOTHING, 90, 0, false);
		check(h, a.getY() < y - 3 && a.getY() > y - 60, "without fuel it glides down: " + (a.getY() - y));
		h.succeed();
	}

	@GameTest
	public void theHelicopterHovers(GameTestHelper h) {
		Aircraft a = craft(h, Aircraft.HELICOPTER, 200);
		fly(a, 60, UP, 0, 0, true);
		check(h, a.getY() > 212, "it rises: " + a.getY());
		fly(a, 60, NOTHING, 0, 0, true);
		Vec3 at = a.position();
		fly(a, 60, NOTHING, 0, 0, true);
		check(h, a.position().distanceTo(at) < 0.2, "it stands still in the air: " + a.position().distanceTo(at));
		fly(a, 60, AHEAD, 0, 0, true);
		check(h, a.getZ() > at.z + 25 && Math.abs(a.getY() - at.y) < 0.5, "it flies level: " + a.position().subtract(at));
		double y = a.getY();
		fly(a, 60, AHEAD, 0, 60, true);
		check(h, a.getY() < y - 8, "it comes down where one looks: " + (a.getY() - y));
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void bombsHangUnderIt(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
		Aircraft a = Aircraft.PLANE.create(h.getLevel(), EntitySpawnReason.COMMAND);
		a.snapTo(h.absoluteVec(new Vec3(4, 2, 4)));
		h.getLevel().addFreshEntity(a);
		Player p = h.makeMockPlayer(GameType.SURVIVAL);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Chemistry.NUKE, 2));
		a.interact(p, InteractionHand.MAIN_HAND);
		a.interact(p, InteractionHand.MAIN_HAND);
		check(h, a.bomb() == 1 && p.getMainHandItem().getCount() == 1, "one nuke, no more");
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(dev.livingseasons.drive.Fuel.GASOLINE, 1));
		a.interact(p, InteractionHand.MAIN_HAND);
		check(h, a.percent() == 0 && p.getMainHandItem().getCount() == 1, "it does not fly on gasoline");
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(dev.livingseasons.drive.Fuel.JET, 5));
		for (int i = 0; i < 5; i++) a.interact(p, InteractionHand.MAIN_HAND);
		check(h, a.percent() == 100 && p.getMainHandItem().getCount() == 3 && p.getInventory().countItem(dev.livingseasons.drive.Fuel.EMPTY) == 2, "two cans of jet fuel fill it: " + a.percent() + " " + p.getMainHandItem());
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		p.setShiftKeyDown(true);
		a.interact(p, InteractionHand.MAIN_HAND);
		check(h, a.bomb() == 0 && p.getInventory().contains(new ItemStack(Chemistry.NUKE)), "it comes off again");
		p.setShiftKeyDown(false);
		Block[] all = {Chemistry.NUKE, Chemistry.HYDROGEN_BOMB, Chemistry.MINI_NUKE, Chemistry.NEUTRON_BOMB, Chemistry.GIANT_NUKE};
		for (int i = 0; i < all.length; i++) {
			a.hang(0);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(all[i]));
			a.interact(p, InteractionHand.MAIN_HAND);
			check(h, a.bomb() == i + 1 && p.getMainHandItem().isEmpty(), "every nuke fits: " + all[i] + " " + a.bomb());
		}
		h.runAfterDelay(20, () -> {
			check(h, a.onGround() && !a.isRemoved(), "it stands");
			a.hang(2);
			a.crash(h.getLevel());
			var left = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, a.getBoundingBox().inflate(4)).stream().map(e -> e.getItem().getItem()).toList();
			check(h, left.contains(Aircraft.PLANE_ITEM) && left.contains(Chemistry.HYDROGEN_BOMB.asItem()), "a crash leaves both: " + left);
			h.succeed();
		});
	}

	@GameTest
	public void theBombFalls(GameTestHelper h) {
		FallingBomb b = FallingBomb.TYPE.create(h.getLevel(), EntitySpawnReason.COMMAND);
		BlockPos o = h.absolutePos(BlockPos.ZERO);
		b.snapTo(o.getX(), 250, o.getZ(), 0, 0);
		b.setDeltaMovement(0, 0, 1);
		for (int i = 0; i < 30; i++) b.tick();
		check(h, b.getY() < 235 && b.getZ() > o.getZ() + 20 && !b.isRemoved(), "on and down: " + b.position());
		h.succeed();
	}

	/** Far away from the other tests. */
	@GameTest
	public void everyBombIsWhatItWas(GameTestHelper h) {
		var l = h.getLevel();
		int[] wide = {Nukes.NUKE, Nukes.HYDROGEN, Nukes.MINI, Nukes.NUKE, Nukes.GIANT};
		for (int i = 0; i < 5; i++) {
			BlockPos o = h.absolutePos(BlockPos.ZERO).offset(6000, 0, 6000 + i * 600).atY(200);
			l.getChunk(o);
			l.setBlock(o, Blocks.STONE.defaultBlockState(), 2);
			FallingBomb b = FallingBomb.TYPE.create(l, EntitySpawnReason.COMMAND);
			b.snapTo(o.getX() + 0.5, 210, o.getZ() + 0.5, 0, 0);
			b.is(i + 1);
			for (int t = 0; t < 100 && !b.isRemoved(); t++) b.tick();
			int r = wide[i];
			boolean breaks = i != 3;
			check(h, b.isRemoved() && Nukes.blasts(l).stream().anyMatch(x -> x.at().closerThan(o, 3) && x.radius() == r && x.breaks() == breaks), "bomb " + (i + 1) + " goes off as itself: " + Nukes.blasts(l).stream().filter(x -> x.at().closerThan(o, 9)).toList());
			l.setAttached(Nukes.BLASTS, Nukes.blasts(l).stream().filter(x -> !x.at().closerThan(o, 9)).toList());
		}
		h.succeed();
	}

	@GameTest(maxTicks = 80)
	public void anEmptyPlaneStaysWhereItWasPut(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
		Aircraft a = Aircraft.PLANE.create(h.getLevel(), EntitySpawnReason.COMMAND);
		Vec3 at = h.absoluteVec(new Vec3(4, 2, 4));
		a.snapTo(at.x, at.y, at.z, 0, 0);
		h.getLevel().addFreshEntity(a);
		h.runAfterDelay(60, () -> {
			check(h, a.position().distanceTo(at) < 0.3, "it does not roll away: " + a.position().distanceTo(at));
			check(h, Math.abs(a.getXRot()) < 2, "and stands level: " + a.getXRot());
			a.discard();
			h.succeed();
		});
	}
}
