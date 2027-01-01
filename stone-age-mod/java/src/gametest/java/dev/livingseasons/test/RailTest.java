package dev.livingseasons.test;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.air.VehicleBench;
import dev.livingseasons.drive.Cart;
import dev.livingseasons.drive.Train;
import dev.livingseasons.drive.Vehicles;
import dev.livingseasons.invent.Device.Kind;
import dev.livingseasons.invent.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The chariot, the train, the photo camera and the record player. */
public class RailTest {
	static final Input NOTHING = Input.EMPTY, AHEAD = new Input(true, false, false, false, false, false, false), BACK = new Input(false, true, false, false, false, false, false);

	private static void floor(ServerLevel l, BlockPos at, int wide, int far) {
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-wide, -2, -far), at.offset(wide, -1, far))) l.setBlock(q, Blocks.STONE.defaultBlockState(), 2);
		for (BlockPos q : BlockPos.betweenClosed(at.offset(-wide, 0, -far), at.offset(wide, 6, far))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
	}

	static void rail(ServerLevel l, BlockPos q, RailShape s) {
		if (l.getBlockState(q.below()).isAir()) l.setBlock(q.below(), Blocks.STONE.defaultBlockState(), 2);
		l.setBlock(q, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, s), 2 | 16 | 512);
	}

	/** A loop with four bends, and a hill on its west side. */
	static void loop(ServerLevel l, BlockPos at, int wide, int far) {
		for (int z = -far + 1; z < far; z++) {
			rail(l, at.offset(wide, 0, z), RailShape.NORTH_SOUTH);
			rail(l, at.offset(-wide, z >= -2 && z <= 3 ? 1 : 0, z), z == -3 ? RailShape.ASCENDING_SOUTH : z == 4 ? RailShape.ASCENDING_NORTH : RailShape.NORTH_SOUTH);
		}
		for (int x = -wide + 1; x < wide; x++) for (int z : new int[]{-far, far}) rail(l, at.offset(x, 0, z), RailShape.EAST_WEST);
		rail(l, at.offset(-wide, 0, -far), RailShape.SOUTH_EAST);
		rail(l, at.offset(wide, 0, -far), RailShape.SOUTH_WEST);
		rail(l, at.offset(wide, 0, far), RailShape.NORTH_WEST);
		rail(l, at.offset(-wide, 0, far), RailShape.NORTH_EAST);
	}

	private static void put(ServerPlayer p, Item kit, BlockPos rail) {
		ArmsTest.give(p, kit, 1);
		p.getMainHandItem().useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(rail), Direction.UP, rail, false)));
	}

	private static List<Train> trains(ServerLevel l, BlockPos at, EntityType<Train> type) {
		return l.getEntities(type, new AABB(at).inflate(40), e -> true);
	}

	private static void tick(net.minecraft.world.entity.Entity... all) {
		for (var e : all) e.setOldPosAndRot();
		for (var e : all) e.tick();
	}

	@GameTest(maxTicks = 20000)
	public void train(GameTestHelper h) {
		ArmsTest.awake(h, () -> trainNow(h), 6000);
	}

	private void trainNow(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos at = ArmsTest.place(l, h, 6000);
		floor(l, at, 12, 24);
		loop(l, at, 8, 20);
		ArmsTest.Claims c = new ArmsTest.Claims();
		ServerPlayer p = GearTest.player(l, at, 0, 0);
		p.setGameMode(GameType.SURVIVAL);
		put(p, Vehicles.LOCOMOTIVE_ITEM, at.offset(0, -1, 5));
		c.check(trains(l, at, Vehicles.LOCOMOTIVE).isEmpty() && !p.getMainHandItem().isEmpty(), "a locomotive needs rails", p.getMainHandItem());
		p.setYRot(0);
		put(p, Vehicles.LOCOMOTIVE_ITEM, at.offset(-8, 0, -9));
		put(p, Vehicles.PASSENGER_ITEM, at.offset(-8, 0, -12));
		put(p, Vehicles.FREIGHT_ITEM, at.offset(-8, 0, -15));
		c.check(trains(l, at, Vehicles.LOCOMOTIVE).size() == 1 && p.getMainHandItem().isEmpty(), "it stands on rails", trains(l, at, Vehicles.LOCOMOTIVE));
		Train t = trains(l, at, Vehicles.LOCOMOTIVE).getFirst(), a = trains(l, at, Vehicles.PASSENGER).getFirst(), b = trains(l, at, Vehicles.FREIGHT).getFirst();
		c.check(t.cars().equals(List.of(a.getUUID(), b.getUUID())), "cars put down behind it are coupled at once", t.cars());
		c.check(b.chest().getContainerSize() == 54 && Math.abs(t.getY() - at.getY() - 0.0625) < 0.01, "54 places, and it stands on the rail", t.position());
		p.startRiding(t);
		p.setLastClientInput(AHEAD);
		for (int i = 0; i < 20; i++) tick(t, a, b);
		c.check(t.speed() == 0, "nothing goes without coal", t.speed());
		ArmsTest.give(p, Items.COAL, 20);
		for (int i = 0; i < 20; i++) t.interact(p, InteractionHand.MAIN_HAND);
		c.check(t.fuel() == Train.FULL && p.getMainHandItem().getCount() == 4, "sixteen pieces of coal fill it", t.fuel() + " " + p.getMainHandItem());
		double far = 0, jerk = 0, top = 0, was = 0, off = 0, near = 9, wide = 0, turn = 0, high = 0, tail = 0;
		for (int i = 0; i < 420; i++) {
			tick(t, a, b);
			double step = t.position().distanceTo(t.oldPosition());
			if (i > 0) jerk = Math.max(jerk, Math.abs(step - was));
			was = step;
			far += step;
			top = Math.max(top, step);
			high = Math.max(high, t.getY() - at.getY());
			turn = Math.max(turn, Math.abs(net.minecraft.util.Mth.wrapDegrees(t.getYRot() - t.yRotO)));
			for (Train x : new Train[]{t, a, b}) {
				double dx = Math.abs(x.getX() - at.getX() - 0.5), dz = Math.abs(x.getZ() - at.getZ() - 0.5);
				off = Math.max(off, Math.min(Math.abs(dx - 8), Math.abs(dz - 20)));
			}
			near = Math.min(near, t.distanceTo(a));
			wide = Math.max(wide, t.distanceTo(a));
			tail = Math.max(tail, b.position().distanceTo(b.oldPosition()));
		}
		c.check(far > 200 && top > 0.7 && top <= 0.82, "round and round at full speed", far + " blocks, top " + top);
		c.check(off < 0.6 && high > 0.9, "never off the track, and over the hill", off + " high " + high);
		c.check(near > 2.2 && wide < 3.3 && tail < 1, "the cars stay behind it", near + " to " + wide + ", tail step " + tail);
		c.check(jerk < 0.2 && turn < 50, "without leaps", jerk + " turn " + turn);
		c.check(t.fuel() < Train.FULL - 350, "it burns coal", t.fuel());
		Zombie z = EntityType.ZOMBIE.create(l, EntitySpawnReason.COMMAND);
		z.setNoAi(true);
		Vec3 front = t.position().add(Vec3.directionFromRotation(0, t.getYRot()).scale(2));
		z.snapTo(front.x, front.y, front.z, 0, 0);
		l.addFreshEntity(z);
		for (int i = 0; i < 6; i++) tick(t, a, b);
		c.check(z.getHealth() < 12, "who stands on the track is hit", z.getHealth());
		z.discard();
		p.setLastClientInput(BACK);
		for (int i = 0; i < 40; i++) tick(t, a, b);
		c.check(t.speed() < 0, "back: it stops, and then goes back", t.speed());
		p.setLastClientInput(NOTHING);
		for (int i = 0; i < 400; i++) tick(t, a, b);
		c.check(t.speed() == 0, "on its own it comes to a stop", t.speed());
		c.check(a.couple(l).equals("uncoupled") && t.cars().isEmpty(), "what hangs behind a car goes with it", t.cars());
		c.check(a.couple(l).equals("coupled") && b.couple(l).equals("coupled") && t.cars().size() == 2, "and it is coupled again", t.cars());
		// A short track: it ends, and so does the trip, both ways
		for (int q = -8; q <= 8; q++) rail(l, at.offset(0, 0, q), RailShape.NORTH_SOUTH);
		p.stopRiding();
		p.setYRot(0);
		put(p, Vehicles.LOCOMOTIVE_ITEM, at);
		Train s = trains(l, at, Vehicles.LOCOMOTIVE).stream().filter(x -> x != t).findFirst().orElseThrow();
		s.fuel(Train.FULL);
		p.startRiding(s);
		p.setLastClientInput(AHEAD);
		for (int i = 0; i < 200; i++) tick(s);
		double end = s.getZ() - at.getZ() - 0.5;
		p.setLastClientInput(BACK);
		for (int i = 0; i < 200; i++) tick(s);
		c.check(Math.abs(end - 7.5) < 0.05 && Math.abs(s.getZ() - at.getZ() - 0.5 + 7.5) < 0.05, "it stops where the track ends", end + " and " + (s.getZ() - at.getZ() - 0.5));
		l.setBlock(at.offset(0, 0, -7), Blocks.AIR.defaultBlockState(), 2);
		for (int i = 0; i < 5; i++) tick(s);
		c.check(s.speed() == 0, "without rails it stands", s.speed());
		p.stopRiding();
		for (Train x : List.of(t, a, b, s)) x.discard();
		p.discard();
		c.done(h);
	}

	@GameTest(maxTicks = 20000)
	public void chariot(GameTestHelper h) {
		ArmsTest.awake(h, () -> chariotNow(h), 6400);
	}

	private static AbstractHorse horse(ServerLevel l, ServerPlayer p, double x, double y, double z) {
		AbstractHorse e = EntityType.HORSE.create(l, EntitySpawnReason.COMMAND);
		e.snapTo(x, y, z, 0, 0);
		e.setTamed(true);
		e.setOwner(p);
		e.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.2);
		l.addFreshEntity(e);
		return e;
	}

	private void chariotNow(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos at = ArmsTest.place(l, h, 6400);
		floor(l, at, 12, 30);
		ArmsTest.Claims c = new ArmsTest.Claims();
		ServerPlayer p = GearTest.player(l, at, 0, 0);
		p.setGameMode(GameType.SURVIVAL);
		Cart e = Vehicles.CHARIOT.create(l, EntitySpawnReason.COMMAND);
		double x = at.getX() + 0.5, y = at.getY(), z = at.getZ() - 24;
		e.snapTo(x, y, z, 0, 0);
		l.addFreshEntity(e);
		AbstractHorse a = horse(l, p, x + 1, y, z + 2.7), b = horse(l, p, x - 1, y, z + 2.7);
		p.snapTo(x, y, z - 1);
		e.hitch(l, p);
		c.check(e.team() == 2 && e.needs() == 2, "two horses", e.team());
		c.check(p.startRiding(e) && Math.abs(p.getY() - y - 0.75) < 0.05, "one stands on its floor", p.getY() - y);
		Zombie foe = EntityType.ZOMBIE.create(l, EntitySpawnReason.COMMAND);
		foe.setNoAi(true);
		foe.snapTo(x + 1.5, y, z + 22, 0, 0);
		l.addFreshEntity(foe);
		p.setLastClientInput(AHEAD);
		p.setYRot(0);
		ArmsTest.later(h, 100, () -> {
			double went = e.getZ() - z;
			c.check(went > 25, "it goes, and faster than a wagon", went + " blocks in 100 ticks");
			c.check(Math.abs(a.getX() - b.getX()) > 1.5 && Math.abs(a.getZ() - b.getZ()) < 0.5, "side by side", a.position() + " " + b.position());
			c.check(foe.getHealth() < 15, "the blades cut enemies beside its way", foe.getHealth());
			p.stopRiding();
			for (var q : List.of(a, b, foe, e)) q.discard();
			p.discard();
			c.done(h);
		});
	}

	@GameTest(maxTicks = 20000)
	public void pictureAndMusic(GameTestHelper h) {
		ArmsTest.awake(h, () -> musicNow(h), 6800);
	}

	private static BlockPos device(ServerLevel l, ServerPlayer p, BlockPos pos, Kind k) {
		var b = Invent.DEVICES.get(k);
		l.setBlockAndUpdate(pos, b.defaultBlockState());
		b.setPlacedBy(l, pos, l.getBlockState(pos), p, new ItemStack(b));
		return pos;
	}

	private static void use(ServerPlayer p, BlockPos pos) {
		p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
	}

	private static Item item(String n) {
		return n.isEmpty() ? Items.AIR : BuiltInRegistries.ITEM.getValue(n.contains(":") ? net.minecraft.resources.Identifier.parse(n) : LivingSeasons.id(n));
	}

	private static boolean makes(CraftingMenu menu, Item what, String... nine) {
		for (int i = 0; i < 9; i++) menu.getSlot(i + 1).set(item(nine[i]).getDefaultInstance());
		return menu.getSlot(0).getItem().is(what);
	}

	private void musicNow(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		BlockPos at = ArmsTest.place(l, h, 6800);
		ArmsTest.Claims c = new ArmsTest.Claims();
		ServerPlayer p = GearTest.player(l, at, 0, 0);
		p.setGameMode(GameType.SURVIVAL);

		// Pictures
		byte[] seen = new byte[Photos.SIZE * Photos.SIZE];
		for (int i = 0; i < seen.length; i++) seen[i] = (byte) (34 + i % 4);
		c.check(!Photos.develop(p, seen), "no picture without a camera", "");
		ArmsTest.give(p, Photos.CAMERA, 1);
		c.check(!Photos.develop(p, seen), "and none without paper", "");
		p.getInventory().setItem(5, new ItemStack(Items.PAPER, 2));
		c.check(!Photos.develop(p, new byte[7]), "only whole pictures", "");
		c.check(Photos.develop(p, seen) && !Photos.develop(p, seen), "one picture, and a moment to wait", "");
		ItemStack photo = p.getInventory().getNonEquipmentItems().stream().filter(s -> s.is(Photos.PHOTO)).findFirst().orElse(ItemStack.EMPTY);
		var data = photo.isEmpty() ? null : l.getMapData(photo.get(DataComponents.MAP_ID));
		c.check(data != null && data.locked && java.util.Arrays.equals(data.colors, seen) && p.getInventory().getItem(5).getCount() == 1 && p.getMainHandItem().getDamageValue() == 1, "the picture shows what was seen, for one sheet of paper", photo);
		photo.inventoryTick(l, p, null);
		c.check(java.util.Arrays.equals(l.getMapData(photo.get(DataComponents.MAP_ID)).colors, seen), "and it stays that way", "");
		p.getInventory().clearContent();

		// Music
		BlockPos gen = device(l, p, at.offset(3, 0, 0), Kind.GENERATOR), player = device(l, p, at.offset(0, 0, 3), Kind.RECORD_PLAYER);
		ArmsTest.give(p, Invent.RECORDS.getFirst(), 1);
		use(p, player);
		c.check(p.getMainHandItem().isEmpty() && Spot.at(l, player).count() == 1 && Spot.at(l, player).until() == 0 && !l.getBlockState(player).getValue(Device.LIT), "the record lies there, but nothing plays without power", Spot.at(l, player));
		ArmsTest.give(p, Items.COAL, 1);
		use(p, gen);
		ArmsTest.later(h, 45, () -> {
			long until = Spot.at(l, player).until() - l.getGameTime();
			c.check(until > 48 * 20 - 50 && until <= 48 * 20 && l.getBlockState(player).getValue(Device.LIT), "with power it plays, all 48 seconds", until);
			use(p, player);
			c.check(p.getInventory().contains(s -> s.is(Invent.RECORDS.getFirst())) && Spot.at(l, player).count() == 0, "an empty hand takes it out", p.getInventory().getItem(0));
			ArmsTest.give(p, Items.MUSIC_DISC_CAT, 1);
			use(p, player);
			c.check(Spot.at(l, player).item().equals("minecraft:music_disc_cat") && Spot.at(l, player).until() > l.getGameTime() + 3000, "the game's own discs play too", Spot.at(l, player));
			l.destroyBlock(player, false);
			c.check(l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(player).inflate(2), e -> e.getItem().is(Items.MUSIC_DISC_CAT)).size() == 1, "and what is in it comes out", "");

			// All of it can be made
			l.setBlockAndUpdate(at, VehicleBench.BLOCK.defaultBlockState());
			l.setBlockAndUpdate(at.east(), Blocks.CRAFTING_TABLE.defaultBlockState());
			p.snapTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
			var bench = new VehicleBench.Menu(1, p.getInventory(), ContainerLevelAccess.create(l, at));
			var table = new CraftingMenu(2, p.getInventory(), ContainerLevelAccess.create(l, at.east()));
			String s = "steel_ingot", i = "minecraft:iron_ingot", w = "minecraft:oak_planks", z = "bronze_ingot", t = "train_wheel", r = "rubber";
			c.check(makes(bench, item("steam_boiler"), s, s, s, s, "minecraft:bucket", s, s, "minecraft:furnace", s) && makes(bench, item(t), "", s, "", s, i, s, "", s, ""), "boiler and wheels", "");
			c.check(makes(bench, Vehicles.LOCOMOTIVE_ITEM, s, "steam_boiler", s, "steam_engine", s, "minecraft:chest", t, t, t) && makes(bench, Vehicles.PASSENGER_ITEM, s, s, s, w, w, w, t, "", t) && makes(bench, Vehicles.FREIGHT_ITEM, w, w, w, w, "minecraft:chest", w, t, "", t), "a whole train", "");
			c.check(makes(table, Vehicles.CHARIOT_ITEM, z, "", z, "wooden_wheel", "wagon_bed", "wooden_wheel", "horse_harness", "", "horse_harness"), "a chariot", "");
			c.check(makes(table, Photos.CAMERA, z, s, z, w, "minecraft:spyglass", w, w, w, w) && makes(table, Invent.DEVICES.get(Kind.RECORD_PLAYER).asItem(), i, "minecraft:gold_ingot", "", w, "minecraft:note_block", w, w, "minecraft:redstone", w), "a camera and a record player", "");
			c.check(makes(table, Invent.RECORDS.get(0), "", r, "", r, "minecraft:bone", r, "", "minecraft:coal", "") && makes(table, Invent.RECORDS.get(1), "", r, "", r, "minecraft:rail", r, "", "minecraft:coal", "") && makes(table, Invent.RECORDS.get(2), "", r, "", r, "minecraft:glowstone_dust", r, "", "minecraft:coal", ""), "three records", "");
			p.discard();
			c.done(h);
		});
	}
}
