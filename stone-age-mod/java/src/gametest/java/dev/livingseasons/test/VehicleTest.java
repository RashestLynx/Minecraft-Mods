package dev.livingseasons.test;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.air.VehicleBench;
import dev.livingseasons.drive.Fuel;
import dev.livingseasons.drive.Car;
import dev.livingseasons.drive.Cart;
import dev.livingseasons.core.Season;
import dev.livingseasons.drive.Vehicles;
import dev.livingseasons.horse.WildHerds;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The car, the wagon, the storage trailer and rubber. */
public class VehicleTest {
	private static final Input NOTHING = Input.EMPTY, AHEAD = new Input(true, false, false, false, false, false, false), BACK = new Input(false, true, false, false, false, false, false);

	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static Item item(String n) {
		return n.isEmpty() ? Items.AIR : BuiltInRegistries.ITEM.getValue(n.contains(":") ? net.minecraft.resources.Identifier.parse(n) : LivingSeasons.id(n));
	}

	private static ItemStack craft(CraftingMenu menu, String... nine) {
		for (int i = 0; i < 9; i++) menu.getSlot(i + 1).set(item(nine[i]).getDefaultInstance());
		return menu.getSlot(0).getItem();
	}

	private static AbstractHorse horse(GameTestHelper h, EntityType<? extends AbstractHorse> type, ServerPlayer p, double x, double z) {
		AbstractHorse e = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
		Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
		e.snapTo(at.x, at.y, at.z, 0, 0);
		e.setTamed(true);
		e.setOwner(p);
		e.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		h.getLevel().addFreshEntity(e);
		return e;
	}

	private static void floor(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
	}

	@GameTest
	public void everythingIsCraftable(GameTestHelper h) {
		h.setBlock(1, 1, 1, VehicleBench.BLOCK);
		h.setBlock(2, 1, 1, Blocks.CRAFTING_TABLE);
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		BlockPos at = h.absolutePos(new BlockPos(1, 1, 1));
		p.snapTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
		var bench = new VehicleBench.Menu(1, p.getInventory(), ContainerLevelAccess.create(h.getLevel(), at));
		var table = new CraftingMenu(2, p.getInventory(), ContainerLevelAccess.create(h.getLevel(), at.east()));
		String i = "minecraft:iron_ingot", s = "steel_ingot", a = "aluminum_ingot", l = "minecraft:leather", w = "minecraft:oak_planks", k = "minecraft:stick", g = "minecraft:glass_pane", r = "rubber";
		check(h, craft(bench, "", r, "", r, i, r, "", r, "").is(item("car_wheel")), "a tire of rubber");
		check(h, craft(bench, "", i, "", i, r, i, "", s, "").is(item("steering_wheel")), "a steering wheel");
		check(h, craft(bench, l, "", l, l, l, l, w, w, w).is(item("car_seats")), "seats");
		check(h, craft(bench, a, g, a, a, a, a, s, "", s).is(item("car_body")), "a body");
		check(h, craft(bench, s, "minecraft:piston", s, "minecraft:piston", "battery", "minecraft:piston", r, "minecraft:redstone", r).is(item("engine")), "an engine with rubber belts");
		String[] car = {"car_wheel", "engine", "car_wheel", "steering_wheel", "car_body", "car_seats", "car_wheel", "", "car_wheel"};
		check(h, craft(bench, car).is(Vehicles.CAR_ITEM), "a car out of its parts");
		check(h, craft(table, car).isEmpty(), "but not at a crafting table");
		String b = "minecraft:iron_bars";
		check(h, craft(bench, "", b, "", b, "titanium_ingot", b, "", b, "").is(Vehicles.ROVER_WHEEL), "a wheel of wire");
		check(h, craft(bench, "rover_wheel", "aircraft_controls", "rover_wheel", "solar_panel", "power_cell", "car_seats", "rover_wheel", a, "rover_wheel").is(Vehicles.ROVER_ITEM), "a moon rover");
		check(h, craft(table, "", w, "", w, k, w, "", w, "").is(item("wooden_wheel")), "a wooden wheel");
		check(h, craft(table, w, "", w, w, w, w, k, "minecraft:oak_log", k).is(item("wagon_bed")), "a wagon bed");
		check(h, craft(table, l, l, l, k, "", k, "", "", "").is(item("wagon_cover")), "a cover");
		check(h, craft(table, l, "minecraft:string", l, l, "", l, "", "", "").is(item("horse_harness")), "a harness");
		check(h, craft(table, "wooden_wheel", "wagon_cover", "wooden_wheel", "horse_harness", "wagon_bed", "horse_harness", "wooden_wheel", "", "wooden_wheel").is(Vehicles.WAGON_ITEM), "a wagon with two harnesses");
		check(h, craft(table, "", "minecraft:chest", "", "wooden_wheel", "wagon_bed", "wooden_wheel", "", "horse_harness", "").is(Vehicles.TRAILER_ITEM), "a storage trailer");
		check(h, craft(table, k, i, "", "", i, "", "", "", "").is(Vehicles.TREE_TAP), "a tree tap");
		check(h, h.getLevel().recipeAccess().getRecipes().stream().anyMatch(x -> x.id().identifier().equals(LivingSeasons.id("rubber"))), "latex is smelted");
		check(h, VehicleBench.plans(h.getLevel()).size() == dev.livingseasons.air.Aircraft.PARTS.size() + Vehicles.CAR_PARTS.size() + 6 + dev.livingseasons.space.Moon.PARTS.size() + 9, "the workbench tells of the car too");
		p.discard();
		h.succeed();
	}

	@GameTest
	public void treesGiveLatex(GameTestHelper h) {
		h.setBlock(2, 2, 2, Blocks.JUNGLE_LOG);
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Vehicles.TREE_TAP));
		BlockPos at = h.absolutePos(new BlockPos(2, 2, 2));
		var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false);
		p.getMainHandItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
		check(h, h.getBlockState(new BlockPos(2, 2, 2)).is(Blocks.STRIPPED_JUNGLE_LOG), "the bark is off");
		int n = h.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(at).inflate(3)).stream().filter(e -> e.getItem().is(Vehicles.LATEX)).mapToInt(e -> e.getItem().getCount()).sum();
		check(h, n == 2 && p.getMainHandItem().getDamageValue() == 1, "two latex from a jungle tree: " + n);
		p.getMainHandItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
		check(h, p.getMainHandItem().getDamageValue() == 1, "and no more from the same log");
		p.discard();
		h.succeed();
	}

	/** On a long road high up, where nothing else is. */
	@GameTest
	public void oilBecomesFuel(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		h.setBlock(1, 1, 1, VehicleBench.BLOCK);
		h.setBlock(2, 1, 1, Blocks.CRAFTING_TABLE);
		BlockPos at = h.absolutePos(new BlockPos(1, 1, 1));
		p.snapTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
		var bench = new VehicleBench.Menu(1, p.getInventory(), ContainerLevelAccess.create(l, at));
		String s = "steel_ingot", c = "minecraft:copper_ingot", i = "minecraft:iron_ingot";
		check(h, craft(bench, s, s, s, "minecraft:piston", "engine", "", s, "", s).is(item("oil_pump")), "an oil pump");
		check(h, craft(bench, s, c, s, c, "minecraft:furnace", c, s, s, s).is(item("refinery")), "a refinery");
		check(h, craft(new CraftingMenu(2, p.getInventory(), ContainerLevelAccess.create(l, at.east())), i, s, "", i, i, "", "", "", "").getCount() == 2, "two fuel cans");
		p.getInventory().clearContent();

		check(h, Fuel.oily("desert") && Fuel.oily("mangrove_swamp") && !Fuel.oily("plains"), "where the oil is");
		h.setBlock(5, 1, 5, Blocks.SAND);
		h.setBlock(5, 2, 5, Fuel.PUMP);
		h.setBlock(3, 1, 5, Blocks.OAK_PLANKS);
		h.setBlock(3, 2, 5, Fuel.PUMP);
		Fuel.PumpEntity pump = (Fuel.PumpEntity) l.getBlockEntity(h.absolutePos(new BlockPos(5, 2, 5))), idle = (Fuel.PumpEntity) l.getBlockEntity(h.absolutePos(new BlockPos(3, 2, 5)));
		for (int t = 0; t < Fuel.POOR * 9; t++) {
			pump.tick(l, pump.getBlockState());
			idle.tick(l, idle.getBlockState());
		}
		check(h, pump.oil == 8 && idle.oil == 0, "it fills eight cans out of the ground, not out of a floor: " + pump.oil + " " + idle.oil);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Fuel.EMPTY, 3));
		for (int n = 0; n < 3; n++) use(h, p, 5, 2, 5);
		check(h, pump.oil == 5 && p.getInventory().countItem(Fuel.CRUDE) == 3 && p.getInventory().countItem(Fuel.EMPTY) == 0, "three cans of it: " + pump.oil);

		h.setBlock(6, 2, 2, Fuel.REFINERY);
		Fuel.RefineryEntity r = (Fuel.RefineryEntity) l.getBlockEntity(h.absolutePos(new BlockPos(6, 2, 2)));
		p.getInventory().clearContent();
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Fuel.CRUDE, 3));
		for (int n = 0; n < 3; n++) use(h, p, 6, 2, 2);
		check(h, r.crude == 3 && p.getInventory().countItem(Fuel.EMPTY) == 3, "the cans come back empty");
		for (int t = 0; t < Fuel.COOKS * 2; t++) r.tick(l, r.getBlockState());
		check(h, r.crude == 3 && r.gasoline == 0, "nothing without a fire");
		p.getInventory().clearContent();
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COAL));
		use(h, p, 6, 2, 2);
		for (int t = 0; t < Fuel.COOKS; t++) r.tick(l, r.getBlockState());
		check(h, r.gasoline == 1 && r.crude == 2 && r.getBlockState().getValue(Fuel.Refinery.LIT), "a can of gasoline out of a can of oil");
		p.setShiftKeyDown(true);
		use(h, p, 6, 2, 2);
		p.setShiftKeyDown(false);
		for (int t = 0; t < Fuel.COOKS + 1; t++) r.tick(l, r.getBlockState());
		check(h, r.jet == 1 && r.crude == 0 && !r.getBlockState().getValue(Fuel.Refinery.LIT), "a can of jet fuel out of two: " + r.jet + " " + r.crude);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Fuel.EMPTY, 2));
		for (int n = 0; n < 2; n++) use(h, p, 6, 2, 2);
		check(h, p.getInventory().countItem(Fuel.JET) == 1 && p.getInventory().countItem(Fuel.GASOLINE) == 1 && r.jet + r.gasoline == 0, "both into cans");

		Car car = Vehicles.CAR.create(l, EntitySpawnReason.COMMAND);
		car.snapTo(h.absoluteVec(new Vec3(3, 2, 3)));
		p.getInventory().clearContent();
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Fuel.JET));
		car.interact(p, InteractionHand.MAIN_HAND);
		check(h, car.percent() == 0 && car.getPassengers().isEmpty() && p.getMainHandItem().is(Fuel.JET), "no jet fuel in a car");
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Fuel.GASOLINE));
		car.interact(p, InteractionHand.MAIN_HAND);
		check(h, car.percent() == 50 && p.getInventory().countItem(Fuel.EMPTY) == 1, "a can of gasoline is half a tank: " + car.percent());
		p.discard();
		h.succeed();
	}

	private static void use(GameTestHelper h, ServerPlayer p, int x, int y, int z) {
		BlockPos at = h.absolutePos(new BlockPos(x, y, z));
		h.getLevel().getBlockState(at).useItemOn(p.getMainHandItem(), h.getLevel(), p, InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
	}

	@GameTest
	public void theCarDrives(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos o = h.absolutePos(BlockPos.ZERO).atY(200);
		for (int x = -8; x <= 8; x++) for (int z = -3; z <= 110; z++) l.setBlock(o.offset(x, z >= 60 && z < 66 ? 0 : -1, z), Blocks.STONE.defaultBlockState(), 2);
		Car c = Vehicles.CAR.create(l, EntitySpawnReason.COMMAND);
		c.snapTo(o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0, 0);
		double most = 0, up = 0, last = c.getY();
		Vec3 v = Vec3.ZERO;
		for (int i = 0; i < 130 && c.getZ() < o.getZ() + 80; i++) {
			c.setOldPosAndRot();
			c.steer(AHEAD, 0, true);
			Vec3 went = new Vec3(c.getX() - c.xo, 0, c.getZ() - c.zo);
			most = Math.max(most, went.subtract(v).length());
			up = Math.max(up, c.getY() - last);
			last = c.getY();
			v = went;
		}
		check(h, c.getZ() > o.getZ() + 75 && v.z > Car.FAST * 0.8, "it gets there, and fast: " + c.position().subtract(Vec3.atLowerCornerOf(o)) + " " + v);
		check(h, up <= 0.31 && most < 0.05, "up a step without a jolt: " + up + " " + most);
		int n = 0;
		while (n++ < 60 && c.getDeltaMovement().horizontalDistance() > 0.01) c.steer(BACK, 0, true);
		check(h, n < 45, "it brakes: " + n);
		for (int i = 0; i < 30; i++) c.steer(NOTHING, 90, true);
		check(h, Math.abs(c.getYRot()) < 10, "it does not turn on the spot: " + c.getYRot());
		for (BlockPos b : BlockPos.betweenClosed(o.offset(-8, -1, -3), o.offset(8, 0, 110))) l.setBlock(b, Blocks.AIR.defaultBlockState(), 2);
		h.succeed();
	}

	@GameTest(maxTicks = 200)
	public void theTrunkHoldsThings(GameTestHelper h) {
		floor(h);
		Car c = Vehicles.CAR.create(h.getLevel(), EntitySpawnReason.COMMAND);
		c.snapTo(h.absoluteVec(new Vec3(4, 2, 4)));
		h.getLevel().addFreshEntity(c);
		c.chest().setItem(3, new ItemStack(Items.DIAMOND, 5));
		h.runAfterDelay(5, () -> {
			check(h, c.onGround(), "it stands");
			c.discard();
			check(h, h.getLevel().getEntitiesOfClass(ItemEntity.class, c.getBoundingBox().inflate(4)).stream().anyMatch(e -> e.getItem().is(Items.DIAMOND)), "nothing is lost with it");
			h.succeed();
		});
	}

	@GameTest(maxTicks = 400)
	public void aWagonTakesTwoHorses(GameTestHelper h) {
		floor(h);
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		Cart w = Vehicles.WAGON.create(h.getLevel(), EntitySpawnReason.COMMAND);
		w.snapTo(h.absoluteVec(new Vec3(4, 2, 2.2)));
		h.getLevel().addFreshEntity(w);
		p.snapTo(w.position());
		AbstractHorse d = horse(h, EntityType.DONKEY, p, 2, 6), a = horse(h, EntityType.HORSE, p, 6, 6);
		float[] off = {0};
		List<AbstractHorse> both = new java.util.ArrayList<>();
		h.onEachTick(() -> {
			for (AbstractHorse x : both) for (float yaw : new float[]{x.getYRot(), x.yBodyRot, x.getYHeadRot()}) off[0] = Math.max(off[0], Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - w.getYRot())));
		});
		h.runAfterDelay(3, () -> {
			a.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, ItemStack.EMPTY);
			w.hitch(h.getLevel(), p);
			check(h, w.team() == 0, "not without a saddle");
			a.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			w.hitch(h.getLevel(), p);
			check(h, w.team() == 1, "one horse goes before it, and no donkey: " + w.team());
			AbstractHorse b = horse(h, EntityType.HORSE, p, 3, 6);
			h.runAfterDelay(5, () -> {
				check(h, !w.hitched(), "one is not enough");
				w.hitch(h.getLevel(), p);
				check(h, w.team() == 2, "now two: " + w.team());
				d.discard();
				h.runAfterDelay(40, () -> both.addAll(List.of(a, b)));
				h.runAfterDelay(155, () -> {
					check(h, w.hitched(), "hitched up");
					check(h, off[0] < 4, "both look straight ahead all the time: " + off[0]);
					double apart = a.position().subtract(b.position()).horizontalDistance();
					check(h, apart > 1.8 && apart < 2.25, "side by side: " + apart);
					both.clear();
					w.hitch(h.getLevel(), p);
					check(h, w.team() == 0, "and free again");
					a.discard();
					b.discard();
					w.discard();
					p.discard();
					h.succeed();
				});
			});
		});
	}

	@GameTest(maxTicks = 200)
	public void aDonkeyPullsATrailer(GameTestHelper h) {
		floor(h);
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		Cart w = Vehicles.TRAILER.create(h.getLevel(), EntitySpawnReason.COMMAND);
		w.snapTo(h.absoluteVec(new Vec3(4, 2, 2)));
		h.getLevel().addFreshEntity(w);
		p.snapTo(w.position());
		check(h, w.chest().getContainerSize() == 54, "54 places");
		AbstractHorse d = horse(h, EntityType.DONKEY, p, 5, 6);
		h.runAfterDelay(3, () -> {
			w.hitch(h.getLevel(), p);
			h.runAfterDelay(5, () -> {
				check(h, w.hitched(), "one donkey is enough");
				d.discard();
				w.discard();
				p.discard();
				h.succeed();
			});
		});
	}

	private record Land(net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> key, boolean horses, boolean donkeys, boolean winter) {
	}

	@GameTest
	public void wildHerdsKnowTheSeasons(GameTestHelper h) {
		var biomes = h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
		for (Land l : List.of(new Land(Biomes.PLAINS, true, true, false), new Land(Biomes.SAVANNA, true, true, true), new Land(Biomes.DESERT, false, true, true), new Land(Biomes.SNOWY_PLAINS, false, false, false), new Land(Biomes.FOREST, false, false, false)))
			for (Season s : Season.values()) {
				Set<EntityType<?>> seen = new HashSet<>();
				for (int i = 0; i < 80; i++) seen.add(WildHerds.pick(biomes.getOrThrow(l.key), s, h.getLevel().getRandom()));
				boolean time = s != Season.WINTER || l.winter;
				check(h, seen.contains(EntityType.HORSE) == (time && l.horses) && seen.contains(EntityType.DONKEY) == (time && l.donkeys), l.key.identifier() + " in " + s + ": " + seen);
			}
		floor(h);
		var herd = WildHerds.bring(h.getLevel(), EntityType.HORSE, h.absolutePos(new BlockPos(4, 2, 4)), 4, true);
		check(h, herd.size() == 4 && herd.stream().filter(AbstractHorse::isBaby).count() == 1, "four horses, one of them a foal: " + herd.size());
		herd.forEach(net.minecraft.world.entity.Entity::discard);
		h.succeed();
	}
}
