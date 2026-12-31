package dev.livingseasons.test;

import dev.livingseasons.air.VehicleBench;
import dev.livingseasons.block.ThermometerBlock;
import dev.livingseasons.drive.Fuel;
import dev.livingseasons.drive.Rover;
import dev.livingseasons.drive.Vehicles;
import dev.livingseasons.item.Gps;
import dev.livingseasons.space.Base;
import dev.livingseasons.space.LaunchPad;
import dev.livingseasons.space.Moon;
import dev.livingseasons.space.MoonLand;
import dev.livingseasons.space.Rocket;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/** The moon, the base on it, and the way there. */
public class SpaceTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static ServerLevel moon(GameTestHelper h) {
		ServerLevel m = h.getLevel().getServer().getLevel(Moon.MOON);
		check(h, m != null, "there is a moon");
		return m;
	}

	private static void load(ServerLevel l, int x, int z) {
		for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
			l.setChunkForced((x >> 4) + i, (z >> 4) + j, true);
			l.getChunk((x >> 4) + i, (z >> 4) + j);
		}
	}

	private static ServerPlayer on(GameTestHelper h, ServerLevel l, BlockPos p) {
		ServerPlayer a = h.makeMockServerPlayerInLevel();
		a.setGameMode(GameType.SURVIVAL);
		a.teleportTo(l, p.getX() + 0.5, p.getY(), p.getZ() + 0.5, Set.of(), 0, 0, true);
		return a;
	}

	@GameTest
	public void theGroundIsAsItIsCounted(GameTestHelper h) {
		ServerLevel m = moon(h);
		int low = 999, high = 0, ice = 0, ore = 0;
		for (int cx = 0; cx < 6; cx++) for (int cz = 0; cz < 6; cz++) {
			m.getChunk(cx, cz);
			for (int x = cx * 16; x < cx * 16 + 16; x += 5) for (int z = cz * 16; z < cz * 16 + 16; z += 5) {
				int y = MoonLand.height(x, z);
				low = Math.min(low, y);
				high = Math.max(high, y);
				var s = m.getBlockState(new BlockPos(x, y - 1, z));
				check(h, s.is(Moon.DUST) || s.is(Moon.DARK_DUST) || s.is(Moon.ICE) || s.is(Moon.ROCK), "dust on top at " + x + " " + y + " " + z + ": " + s);
				for (int d = 1; d < y; d++) {
					var b = m.getBlockState(new BlockPos(x, d, z));
					if (b.is(Moon.TITANIUM) || b.is(Moon.IRON) || b.is(Moon.ALUMINUM) || b.is(Moon.SILICON)) ore++;
					if (b.is(Moon.ICE)) ice++;
				}
			}
			check(h, m.getBlockState(new BlockPos(cx * 16, 0, cz * 16)).is(Blocks.BEDROCK), "a bottom");
		}
		check(h, high - low > 5 && ore > 20 && ice > 3, "hills, ores and ice: " + low + " to " + high + ", ore " + ore + ", ice " + ice);
		StringBuilder same = new StringBuilder();
		for (int[] q : new int[][]{{0, 0}, {100, -300}, {-777, 512}, {4000, 4000}, {-9999, 123}, {31, -31}}) same.append(MoonLand.height(q[0], q[1])).append(' ');
		System.out.println("[moon heights] " + same);
		h.succeed();
	}

	@GameTest
	public void everythingWeighsASixth(GameTestHelper h) {
		ServerLevel m = moon(h);
		var here = EntityType.ARMOR_STAND.create(h.getLevel(), EntitySpawnReason.COMMAND);
		var there = EntityType.ARMOR_STAND.create(m, EntitySpawnReason.COMMAND);
		check(h, Math.abs(there.getGravity() / here.getGravity() - 0.165) < 0.001, "a sixth: " + there.getGravity());
		check(h, Moon.sun(18000) > 0.99 && Moon.sun(18000 + 96000) < -0.99, "noon and midnight");
		h.succeed();
	}

	@GameTest(maxTicks = 700)
	public void nobodyBreathesWithoutASuit(GameTestHelper h) {
		ServerLevel m = moon(h);
		load(m, 1000, 0);
		BlockPos p = new BlockPos(1000, MoonLand.height(1000, 0) + 2, 0);
		for (int x = -6; x <= 6; x++) for (int z = -2; z <= 2; z++) for (int y = 0; y < 5; y++) m.setBlock(p.offset(x, y - 1, z), (y == 0 ? Moon.ROCK : Blocks.AIR).defaultBlockState(), 2);
		ServerPlayer bare = on(h, m, p.offset(-5, 0, 0)), suited = on(h, m, p.offset(5, 0, 0));
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < 4; i++) suited.setItemSlot(slots[i], new ItemStack(Moon.CLOTHES.get(i)));
		ItemStack tank = new ItemStack(Moon.AIR_TANK);
		suited.getInventory().add(tank);
		check(h, Moon.ready(suited) && !Moon.ready(bare), "who is ready");
		// Mock players do not tick by themselves, nor say that their screen is ready.
		bare.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		suited.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		bare.hasChangedDimension();
		suited.hasChangedDimension();
		for (int i = 0; i < 400; i++) {
			bare.tickCount++;
			suited.tickCount++;
			bare.invulnerableTime = 0;
			// Only these two: others are out of breath in tests that run at the same time.
			Moon.breathe(m, bare);
			Moon.breathe(m, suited);
		}
		check(h, bare.getHealth() < 20 || !bare.isAlive(), "without a suit it hurts: " + bare.getHealth());
		check(h, suited.getHealth() == 20 && Moon.airLeft(suited) < Moon.TANK && Moon.airLeft(suited) > Moon.TANK - 30, "the tank lasts: " + suited.getHealth() + " " + Moon.airLeft(suited));
		check(h, ThermometerBlock.measure(m, p) > 60 || ThermometerBlock.measure(m, p) < -60, "hot or cold: " + ThermometerBlock.measure(m, p));
		bare.discard();
		suited.discard();
		h.succeed();
	}

	@GameTest(maxTicks = 400)
	public void aSealedRoomFillsWithAir(GameTestHelper h) {
		ServerLevel m = moon(h);
		load(m, 2000, 0);
		BlockPos o = new BlockPos(2000, MoonLand.height(2000, 0) + 8, 0);
		for (int x = -1; x <= 13; x++) for (int y = 0; y <= 5; y++) for (int z = -1; z <= 5; z++) m.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
		for (int x = 0; x < 5; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 5; z++) if (x % 4 == 0 || y % 4 == 0 || z % 4 == 0) m.setBlock(o.offset(x, y, z), (x == 0 && y == 2 && z == 2 ? Base.WINDOW : x == 4 && z == 2 && (y == 1 || y == 2) ? Base.AIRLOCK : Base.HULL).defaultBlockState(), 3);
		m.setBlock(o.offset(1, 1, 1), Base.OXYGENATOR.defaultBlockState(), 3);
		m.setBlock(o.offset(2, 5, 2), Base.POWER_CELL.defaultBlockState(), 3);
		m.setBlock(o.offset(8, 1, 2), Base.TETHER.defaultBlockState(), 3);
		Base.Node ox = (Base.Node) m.getBlockEntity(o.offset(1, 1, 1)), cell = (Base.Node) m.getBlockEntity(o.offset(2, 5, 2));
		cell.put(0, 5000);
		ServerPlayer p = on(h, m, o.offset(2, 1, 2));
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Moon.ICE, 3));
		h.runAfterDelay(45, () -> {
			check(h, !ox.runs() && Base.airAt(m, o.offset(2, 2, 2)) == null, "no ice, no air");
			var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(o.offset(1, 1, 1)), net.minecraft.core.Direction.UP, o.offset(1, 1, 1), false);
			p.gameMode.useItemOn(p, m, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
			check(h, ox.oxygen() >= Base.ICE - 100 && p.getMainHandItem().getCount() == 2, "ice melts: " + ox.oxygen());
			ItemStack jet = new ItemStack(Fuel.JET);
			p.setItemInHand(InteractionHand.MAIN_HAND, jet);
		});
		h.runAfterDelay(90, () -> {
			check(h, ox.runs() && ox.sealed(), "it runs in a sealed room, power " + ox.power() + " cell " + cell.power());
			check(h, Base.airAt(m, o.offset(3, 3, 3)) != null && Base.airAt(m, o.offset(6, 2, 2)) == null, "air inside only");
			check(h, Base.lineAt(m, Vec3.atCenterOf(o.offset(12, 1, 2))) != null, "the tether carries it");
			check(h, Math.abs(ThermometerBlock.measure(m, o.offset(3, 3, 3)) - 21) < 3, "warm inside");
			p.tickCount = 20;
			Moon.tick(m);
			check(h, p.getAirSupply() >= Moon.BREATH - 30, "breathing without a helmet: " + p.getAirSupply());
			var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(o.offset(1, 1, 1)), net.minecraft.core.Direction.UP, o.offset(1, 1, 1), false);
			ox.put(Base.HOLDS, Base.OWN);
			p.gameMode.useItemOn(p, m, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
			check(h, p.getInventory().hasAnyMatching(s -> s.is(Moon.ROCKET_FUEL)), "rocket fuel: " + p.getMainHandItem());
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			var door = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(o.offset(4, 1, 2)), net.minecraft.core.Direction.WEST, o.offset(4, 1, 2), false);
			p.gameMode.useItemOn(p, m, ItemStack.EMPTY, InteractionHand.MAIN_HAND, door);
			check(h, m.getBlockState(o.offset(4, 2, 2)).getValue(Base.Airlock.OPEN), "both halves of the door open");
		});
		h.runAfterDelay(130, () -> {
			check(h, !ox.sealed() && Base.airAt(m, o.offset(3, 3, 3)) == null, "an open door lets it out");
			p.discard();
			h.succeed();
		});
	}

	@GameTest(maxTicks = 8000)
	public void thereAndBackOntoThePad(GameTestHelper h) {
		ServerLevel l = h.getLevel(), m = moon(h);
		BlockPos o = h.absolutePos(new BlockPos(3, 0, 3)).atY(200);
		load(l, o.getX(), o.getZ());
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) l.setBlock(o.offset(x, 0, z), Base.PAD.defaultBlockState(), 3);
		check(h, l.getBlockState(o.offset(1, 0, 1)).getValue(LaunchPad.PART) == 9 && LaunchPad.pads(l).contains(o), "nine blocks are a pad");
		Rocket r = Rocket.ROCKET.create(l, EntitySpawnReason.COMMAND);
		r.snapTo(o.getX() + 0.9, o.getY() + 0.1875, o.getZ() + 0.2, 0, 0);
		r.fuel(4);
		r.load(4);
		l.addFreshEntity(r);
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		p.snapTo(r.getX() + 2, r.getY(), r.getZ());
		check(h, p.startRiding(r), "in it");
		h.runAfterDelay(30, () -> {
			check(h, Math.abs(r.getX() - o.getX() - 0.5) < 0.02, "it stands in the middle: " + r.position() + " on ground " + r.onGround());
			check(h, !r.launch(l, p), "a warning first without a suit");
			check(h, r.launch(l, p) && r.fuel() == 2, "then it goes");
		});
		boolean[] was = {false, false};
		h.runAfterDelay(7900, () -> check(h, was[1], "still under way: pilot at " + p.position() + " in " + p.level().dimension().identifier() + " aboard " + p.getVehicle() + " gone " + p.getRemovalReason() + " health " + p.getHealth() + " by " + p.getLastDamageSource() + ", landed " + was[0]));
		h.onEachTick(() -> {
			if (!was[0] && p.level() == m && p.getVehicle() instanceof Rocket q && q.phase() == Rocket.STANDS && q.onGround()) {
				was[0] = true;
				System.out.println("[space] landed after " + h.getTick());
				check(h, Moon.satellites(l.getServer()) >= 4 && q.load() == 0, "four satellites in orbit");
				check(h, Math.abs(q.getY() - m.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, q.getBlockX(), q.getBlockZ())) < 1.1, "on the ground: " + q.position());
				check(h, q.launch(m, p) && q.fuel() == 0, "and home again");
			} else if (was[0] && !was[1] && p.level() == l && p.getVehicle() instanceof Rocket q && q.phase() == Rocket.STANDS && q.onGround()) {
				was[1] = true;
				check(h, q.blockPosition().getX() == o.getX() && q.blockPosition().getZ() == o.getZ() && Math.abs(q.getY() - o.getY() - 0.1875) < 0.1, "right on the pad: " + q.position() + " pad " + o);
				check(h, !q.launch(l, p), "no fuel, no flight");
				q.discard();
				p.discard();
				l.setBlock(o, Blocks.AIR.defaultBlockState(), 3);
				check(h, !LaunchPad.pads(l).contains(o) && l.getBlockState(o.east()).getValue(LaunchPad.PART) == 0, "a broken pad is none");
				h.succeed();
			}
		});
	}

	@GameTest
	public void allOfItCanBeMade(GameTestHelper h) {
		var names = h.getLevel().recipeAccess().getRecipes().stream().map(r -> r.id().identifier().getPath()).collect(java.util.stream.Collectors.toSet());
		for (String n : "rocket_nose rocket_hull rocket_tank rocket_engine rocket_fins rocket satellite air_tank space_helmet space_chestplate space_leggings space_boots launch_pad hull_panel hull_window airlock_door oxygenator solar_panel power_cell oxygen_tether".split(" ")) {
			check(h, names.contains(n), "a recipe for " + n);
			check(h, BuiltInRegistries.ITEM.containsKey(dev.livingseasons.LivingSeasons.id(n)), "there is a " + n);
		}
		h.succeed();
	}

	@GameTest(maxTicks = 200)
	public void theRoverRunsOnTheSunAndGivesAir(GameTestHelper h) {
		ServerLevel m = moon(h);
		load(m, 3000, 0);
		BlockPos o = new BlockPos(3000, MoonLand.height(3000, 0) + 12, 0);
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 14; z++) for (int y = -1; y < 6; y++) m.setBlock(o.offset(x, y, z), (y < 0 ? Moon.DUST : Blocks.AIR).defaultBlockState(), 2);
		Rover r = Vehicles.ROVER.create(m, EntitySpawnReason.COMMAND);
		r.snapTo(o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0, 0);
		m.addFreshEntity(r);
		boolean day = Moon.sun(m.getDayTime()) > 0.02;
		check(h, r.charges(m) == (day ? Rover.SUN : 0), "the sun charges it by day: " + r.charges(m) + " " + m.getDayTime());
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) m.setBlock(o.offset(x, 4, z), Blocks.STONE.defaultBlockState(), 2);
		ServerPlayer p = on(h, m, o.offset(2, 0, 0));
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], new ItemStack(Moon.CLOTHES.get(i)));
		p.getInventory().add(new ItemStack(Moon.AIR_TANK));
		p.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		p.hasChangedDimension();
		r.fill(0);
		r.interact(p, InteractionHand.MAIN_HAND);
		check(h, p.getVehicle() == r, "somebody gets in");
		int before = Moon.airLeft(p);
		for (int i = 0; i < 200; i++) {
			p.tickCount++;
			Moon.breathe(m, p);
		}
		int flat = Moon.airLeft(p);
		check(h, flat < before, "an empty one has no air: " + before + " " + flat);
		r.fill(Rover.BATTERY);
		check(h, r.percent() == 100 && r.gives(), "a full battery: " + r.percent());
		for (int i = 0; i < 200; i++) {
			p.tickCount++;
			Moon.breathe(m, p);
		}
		check(h, Moon.airLeft(p) == flat && p.getHealth() == 20, "it spares the tank: " + flat + " " + Moon.airLeft(p));
		h.runAfterDelay(20, () -> {
			check(h, r.charges(m) == 0, "not under a roof");
			check(h, m.getBlockState(o.offset(0, 1, 3)).is(dev.livingseasons.block.ModBlocks.HELD_LIGHT) && m.getBlockState(o.offset(0, 1, 9)).is(dev.livingseasons.block.ModBlocks.HELD_LIGHT), "light ahead: " + m.getBlockState(o.offset(0, 1, 3)) + " at yaw " + r.getYRot());
			p.stopRiding();
		});
		h.runAfterDelay(60, () -> {
			check(h, m.getBlockState(o.offset(0, 1, 3)).isAir() && m.getBlockState(o.offset(0, 1, 9)).isAir(), "it goes out behind you");
			r.discard();
			p.discard();
			h.succeed();
		});
	}
}
