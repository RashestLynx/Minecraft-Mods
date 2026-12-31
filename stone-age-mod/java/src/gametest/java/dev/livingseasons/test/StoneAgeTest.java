package dev.livingseasons.test;

import net.minecraft.world.InteractionResult;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import dev.livingseasons.age.Locks;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.age.*;
import dev.livingseasons.lab.Chemistry;
import dev.livingseasons.metal.Metals;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** From bare hands to the modern day. */
public class StoneAgeTest {
	private static void check(GameTestHelper h, boolean ok, String what) {
		h.assertTrue(ok, Component.literal(what));
		System.out.println("[claim ok]   " + what);
	}

	private static BlockPos floor(ServerLevel level, int x) {
		BlockPos o = new BlockPos(x, 200, 7008);
		for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) level.setChunkForced((x >> 4) + cx, (7008 >> 4) + cz, true);
		for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, -1, -6), o.offset(6, -1, 6))) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
		return o;
	}

	private static ServerPlayer player(GameTestHelper h, BlockPos at) {
		ServerPlayer p = ChemistryTest.somebody(h.getLevel());
		EveryAge.none(p);
		p.teleportTo(h.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0, 0, false);
		return p;
	}

	private static void hold(ServerPlayer p, Item i) {
		p.setItemInHand(InteractionHand.MAIN_HAND, i == null ? ItemStack.EMPTY : new ItemStack(i, new ItemStack(i).getMaxStackSize()));
	}

	private static void use(ServerPlayer p, ServerLevel l, BlockPos at, Direction side) {
		p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).relative(side, 0.5), side, at, false));
	}

	private static int lying(ServerLevel l, BlockPos at, Item what) {
		int n = 0;
		for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4))) if (e.getItem().is(what)) n += e.getItem().getCount();
		return n;
	}

	private static void sweep(ServerLevel l, BlockPos at) {
		l.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(9)).forEach(e -> e.discard());
	}

	/** One test, because the switch is for the whole world. */
	@GameTest(maxTicks = 200)
	public void stoneAge(GameTestHelper h) {
		BlockPos o = floor(h.getLevel(), 9000);
		// What falls there can only be counted once that land is awake.
		h.runAfterDelay(80, () -> live(h, o));
	}

	private static void live(GameTestHelper h, BlockPos o) {
		ServerLevel l = h.getLevel();
		BlockPos log = o.offset(1, 0, 0);
		ServerPlayer p = player(h, o);
		check(h, !dev.livingseasons.SeasonConfig.INSTANCE.normal && Ages.on(), "a new world is played as the Stone Age");
		// Normal with every rule, so that only the ages change.
		dev.livingseasons.SeasonConfig.play(true, "{}");
		try {
			BlockState oak = Blocks.OAK_LOG.defaultBlockState();
			Ages.set(false);
			hold(p, null);
			check(h, !Ages.barred(p, oak) && p.getDestroySpeed(oak) > 0, "without the Stone Age bare hands cut trees");
			l.setBlockAndUpdate(log, oak);
			check(h, p.gameMode.destroyBlock(log) && l.getBlockState(log).isAir(), "and the log breaks");
			Ages.set(true);
			Ages.tell(p);
			check(h, p.getDestroySpeed(oak) == 0, "in the Stone Age bare hands do nothing to a tree");
			l.setBlockAndUpdate(log, oak);
			p.gameMode.destroyBlock(log);
			check(h, l.getBlockState(log).is(Blocks.OAK_LOG), "and the log stays");
			hold(p, Items.STONE_PICKAXE);
			check(h, p.getDestroySpeed(oak) == 0, "a pickaxe is no axe");
			hold(p, StoneAge.FLINT_AXE);
			check(h, p.getDestroySpeed(oak) > 0.5F && p.gameMode.destroyBlock(log) && l.getBlockState(log).isAir() && p.getMainHandItem().getDamageValue() == 1, "a flint axe cuts it and wears down");

			// what the land gives
			sweep(l, o);
			hold(p, null);
			l.setBlockAndUpdate(log.below(), Blocks.GRASS_BLOCK.defaultBlockState());
			for (int i = 0; i < 100; i++) {
				l.setBlockAndUpdate(log, Blocks.SHORT_GRASS.defaultBlockState());
				p.gameMode.destroyBlock(log);
			}
			int fiber = lying(l, log, StoneAge.PLANT_FIBER);
			check(h, fiber > 20 && fiber < 62, "grass gives fiber: " + fiber + " of 100");
			sweep(l, o);
			hold(p, StoneAge.FLINT_KNIFE);
			for (int i = 0; i < 20; i++) {
				l.setBlockAndUpdate(log, Blocks.SHORT_GRASS.defaultBlockState());
				p.gameMode.destroyBlock(log);
			}
			check(h, lying(l, log, StoneAge.PLANT_FIBER) == 20, "every time with a knife");
			sweep(l, o);
			hold(p, null);
			for (int i = 0; i < 100; i++) {
				l.setBlockAndUpdate(log, Blocks.OAK_LEAVES.defaultBlockState());
				p.gameMode.destroyBlock(log);
				l.setBlockAndUpdate(log, Blocks.GRAVEL.defaultBlockState());
				p.gameMode.destroyBlock(log);
			}
			check(h, lying(l, log, Items.STICK) > 10 && lying(l, log, Items.FLINT) > 15, "leaves give sticks, gravel gives flint");
			sweep(l, o);
			hold(p, Items.FLINT);
			use(p, l, o.offset(1, -1, 1), Direction.UP);
			check(h, lying(l, o, StoneAge.FLINT_SHARD) == 2 && p.getMainHandItem().getCount() == 63, "flint struck on a rock makes two shards");

			// fire
			hold(p, Items.CAMPFIRE);
			use(p, l, o.offset(2, -1, 0), Direction.UP);
			BlockPos fire = o.offset(2, 0, 0);
			check(h, l.getBlockState(fire).is(Blocks.CAMPFIRE) && !l.getBlockState(fire).getValue(CampfireBlock.LIT), "a new campfire is not lit");
			int tries = 0;
			hold(p, StoneAge.FIRE_DRILL);
			while (!l.getBlockState(fire).getValue(CampfireBlock.LIT) && ++tries < 80) {
				if (p.getMainHandItem().isEmpty()) hold(p, StoneAge.FIRE_DRILL);
				p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(p.getMainHandItem()));
				use(p, l, fire, Direction.UP);
			}
			check(h, tries < 80 && Ages.reached(p, "fire"), "a fire drill lights it after " + (tries + 1) + " tries, and that counts");

			// drying meat
			BlockPos r = o.offset(-2, 0, 0);
			l.setBlockAndUpdate(r, StoneAge.DRYING_RACK.defaultBlockState());
			hold(p, Items.BEEF);
			for (int i = 0; i < 4; i++) use(p, l, r, Direction.UP);
			check(h, p.getMainHandItem().getCount() == 61 && l.getBlockState(r).getValue(DryingRackBlock.HUNG) == 3, "three pieces fit on a rack");
			var ticker = StoneAge.DRYING_RACK.defaultBlockState().setValue(DryingRackBlock.HUNG, 3).getTicker(l, StoneAge.DRYING_RACKS);
			DryingRackEntity rack = (DryingRackEntity) l.getBlockEntity(r);
			l.setWeatherParameters(6000, 0, false, false);
			l.setRainLevel(0);
			for (int i = 0; i < DryingRackEntity.TAKES - 1; i++) ticker.tick(l, r, l.getBlockState(r), rack);
			check(h, !l.getBlockState(r).getValue(DryingRackBlock.DONE), "not dry a moment early");
			ticker.tick(l, r, l.getBlockState(r), rack);
			hold(p, null);
			use(p, l, r, Direction.UP);
			check(h, p.getInventory().countItem(StoneAge.DRIED_MEAT) == 3 && l.getBlockState(r).getValue(DryingRackBlock.HUNG) == 0, "then it is dried meat, taken by hand");

			// the ages, in order
			p.getInventory().add(new ItemStack(Metals.of("bronze")));
			Ages.tell(p);
			check(h, !Ages.reached(p, "bronze"), "no Bronze Age before the first axe");
			p.getInventory().clearContent();
			p.getInventory().add(new ItemStack(StoneAge.DRIED_MEAT, 3));
			p.getInventory().add(new ItemStack(StoneAge.FLINT_AXE));
			Ages.tell(p);
			check(h, Ages.reached(p, "stone") && Ages.reached(p, "meat") && !Ages.reached(p, "bronze"), "the steps are counted");
			p.getInventory().add(new ItemStack(Items.IRON_INGOT));
			Ages.tell(p);
			check(h, !Ages.reached(p, "iron"), "no Iron Age before the Bronze Age");
			p.getInventory().add(new ItemStack(Metals.of("bronze")));
			Ages.tell(p);
			check(h, Ages.reached(p, "bronze") && Ages.reached(p, "iron") && !Ages.reached(p, "steel"), "bronze first, then iron");
			locks(h, l, p, o);
			for (String i : new String[]{"steel_ingot", "battery", "phone", "nuclear_reactor"}) p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.getValue(LivingSeasons.id(i))));
			Ages.tell(p);
			check(h, Ages.reached(p, "atomic"), "and all the way to the Atomic Age");
			bronze(h, l, p, o);
			normal(h, l, p, o);
			worlds(h, l);
		} finally {
			Ages.set(false);
			Ages.playNormal(false);
			p.connection.disconnect(Component.literal("done"));
		}
		h.succeed();
	}

	/** Here somebody is in the Iron Age. */
	private static void locks(GameTestHelper h, ServerLevel l, ServerPlayer p, BlockPos o) {
		Item steel = BuiltInRegistries.ITEM.getValue(LivingSeasons.id("chemistry_lab")), phone = BuiltInRegistries.ITEM.getValue(LivingSeasons.id("phone"));
		check(h, Locks.of(p) == 2 && !Locks.locked(p, Items.IRON_PICKAXE) && Locks.locked(p, steel) && Locks.locked(p, phone), "in the Iron Age iron works, and steel does not yet: " + Locks.of(p));
		BlockPos at = o.offset(3, 0, 3);
		hold(p, steel);
		check(h, UseBlockCallback.EVENT.invoker().interact(p, l, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at.below()), Direction.UP, at.below(), false)) == InteractionResult.FAIL, "a machine of a later age cannot be set up");
		l.setBlockAndUpdate(at, ((net.minecraft.world.item.BlockItem) steel).getBlock().defaultBlockState());
		hold(p, null);
		check(h, UseBlockCallback.EVENT.invoker().interact(p, l, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)) == InteractionResult.FAIL, "nor used where one stands");
		l.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
		var made = new net.minecraft.world.inventory.ResultContainer();
		var slot = new net.minecraft.world.inventory.ResultSlot(p, p.inventoryMenu.getCraftSlots(), made, 0, 0, 0);
		made.setItem(0, new ItemStack(phone));
		check(h, !slot.mayPickup(p), "nor made");
		made.setItem(0, new ItemStack(Items.IRON_PICKAXE));
		check(h, slot.mayPickup(p), "what belongs to this age can be made");
		Item helmet = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("flintfall:steel_helmet"));
		p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(helmet));
		Ages.tell(p);
		check(h, p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty() && p.getInventory().countItem(helmet) == 1, "armor of a later age comes off again");
		Ages.set(false);
		Ages.tell(p);
		check(h, !Locks.locked(p, phone), "and without the ages, too");
		Ages.set(true);
		Ages.tell(p);
	}

	private static void bronze(GameTestHelper h, ServerLevel l, ServerPlayer p, BlockPos o) {
		BlockPos at = o.offset(0, 0, 3);
		BlockState ore = Blocks.IRON_ORE.defaultBlockState();
		for (Item soft : new Item[]{Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.COPPER_PICKAXE, Items.GOLDEN_PICKAXE}) {
			hold(p, soft);
			l.setBlockAndUpdate(at, ore);
			p.gameMode.destroyBlock(at);
			check(h, p.getDestroySpeed(ore) == 0 && l.getBlockState(at).is(Blocks.IRON_ORE), "iron ore is too hard for " + soft);
		}
		check(h, p.getDestroySpeed(Blocks.COPPER_ORE.defaultBlockState()) > 0, "copper ore is not");
		sweep(l, o);
		hold(p, BronzeAge.PICKAXE);
		check(h, p.gameMode.destroyBlock(at) && lying(l, at, Items.RAW_IRON) == 1 && p.getMainHandItem().getDamageValue() == 1, "a bronze pickaxe gets the iron");
		check(h, !new ItemStack(BronzeAge.PICKAXE).isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()), "but no diamonds");
		Ages.set(false);
		hold(p, Items.STONE_PICKAXE);
		check(h, p.getDestroySpeed(ore) > 0, "without the Stone Age a stone pickaxe mines iron as ever");
		Ages.set(true);
		Ages.tell(p);

		// tools that work the land
		l.setBlockAndUpdate(at.below(), Blocks.GRASS_BLOCK.defaultBlockState());
		hold(p, BronzeAge.HOE);
		use(p, l, at.below(), Direction.UP);
		check(h, l.getBlockState(at.below()).is(Blocks.FARMLAND), "the hoe tills");
		l.setBlockAndUpdate(at.below(), Blocks.GRASS_BLOCK.defaultBlockState());
		hold(p, BronzeAge.SHOVEL);
		use(p, l, at.below(), Direction.UP);
		check(h, l.getBlockState(at.below()).is(Blocks.DIRT_PATH), "the shovel makes a path");
		l.setBlockAndUpdate(at, Blocks.OAK_LOG.defaultBlockState());
		hold(p, BronzeAge.AXE);
		use(p, l, at, Direction.UP);
		check(h, l.getBlockState(at).is(Blocks.STRIPPED_OAK_LOG) && p.gameMode.destroyBlock(at), "the axe strips and cuts wood");

		// the sickle
		for (BlockPos c : BlockPos.betweenClosed(at.offset(-2, 0, -1), at.offset(2, 0, 1))) {
			l.setBlock(c.below(), Blocks.FARMLAND.defaultBlockState(), 2);
			l.setBlock(c, Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, c.equals(at.offset(1, 0, 1)) ? 3 : 7), 2);
		}
		sweep(l, o);
		hold(p, BronzeAge.SICKLE);
		p.gameMode.destroyBlock(at);
		int left = 0;
		for (BlockPos c : BlockPos.betweenClosed(at.offset(-2, 0, -1), at.offset(2, 0, 1))) if (l.getBlockState(c).is(Blocks.WHEAT)) left++;
		check(h, left == 7 && l.getBlockState(at.offset(1, 0, 1)).is(Blocks.WHEAT) && lying(l, at, Items.WHEAT) == 8, "one cut takes the 8 ripe ones of 3 by 3 and leaves the young one: " + left);
		int worn = p.getMainHandItem().getDamageValue();
		check(h, worn == 8 || worn == 9, "and wears the sickle for each: " + worn);

		// quern and pot
		BlockPos q = o.offset(-3, 0, 3);
		l.setBlockAndUpdate(q, BronzeAge.QUERN.defaultBlockState());
		hold(p, Items.WHEAT);
		int had = p.getInventory().countItem(BronzeAge.FLOUR);
		for (int i = 0; i < 3; i++) use(p, l, q, Direction.UP);
		check(h, p.getInventory().countItem(BronzeAge.FLOUR) == had + 3 && p.getMainHandItem().getCount() == 61 && l.getBlockState(q).getValue(QuernBlock.TURN) == 3, "three turns of the quern make three flour");
		BlockPos jar = o.offset(-4, 0, -3);
		l.setBlockAndUpdate(jar, dev.livingseasons.block.ModBlocks.STORAGE_POT.defaultBlockState());
		var pot = (net.minecraft.world.Container) l.getBlockEntity(jar);
		long time = dev.livingseasons.world.Spoilage.now;
		var pockets = new net.minecraft.world.SimpleContainer(9);
		try {
			ItemStack bread = new ItemStack(Items.BREAD);
			bread.set(dev.livingseasons.world.Spoilage.SPOILS, time + 100000);
			pot.setItem(0, bread);
			dev.livingseasons.world.Spoilage.check(pockets, List.of(pot));
			dev.livingseasons.world.Spoilage.now = time + 30000;
			dev.livingseasons.world.Spoilage.check(pockets, List.of(pot));
			check(h, pot.getItem(0).get(dev.livingseasons.world.Spoilage.SPOILS) == time + 120000, "in a pot 30000 ticks age food by only 10000");
		} finally {
			dev.livingseasons.world.Spoilage.now = time;
		}
	}

	/** The Stone Age has everything on and locked, Normal starts calm and lets you choose. */
	private static void normal(GameTestHelper h, ServerLevel l, ServerPlayer p, BlockPos o) {
		var clock = dev.livingseasons.core.SeasonClock.current;
		BlockPos crop = o.offset(4, 0, -4);
		l.setBlock(crop.below(), Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), 2);
		BlockState young = Blocks.WHEAT.defaultBlockState();
		try {
			Ages.set(false);
			dev.livingseasons.SeasonConfig.play(false, dev.livingseasons.SeasonConfig.calm());
			dev.livingseasons.world.SeasonEngine.configure(s -> { s.footprints = s.tornadoes = s.noWinterFarming = false; s.winterSurvival = 0; s.timePassesWhileAway = false; });
			var c = dev.livingseasons.SeasonConfig.INSTANCE;
			check(h, c.footprints && c.tornadoes && c.noWinterFarming && c.winterSurvival == 2 && Ages.on(), "Stone Age: nothing can be switched off");
			check(h, !c.timePassesWhileAway, "Stone Age: but the time while away can");
			dev.livingseasons.world.SeasonEngine.configure(s -> s.timePassesWhileAway = true);
			Ages.tell(p);
			check(h, Ages.barred(p, Blocks.OAK_LOG.defaultBlockState()), "Stone Age: trees need an axe");
			// Every change of a setting puts the real date back, so this comes after them.
			dev.livingseasons.core.SeasonClock.current = new dev.livingseasons.core.SeasonClock(3.4, 0, 1, 0, false);
			l.setBlock(crop, young, 2);
			for (int i = 0; i < 400; i++) l.getBlockState(crop).randomTick(l, crop, l.random);
			check(h, l.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE) == 0, "Stone Age: nothing grows in winter");
			check(h, dev.livingseasons.world.SnowPhysics.canLie(l, crop.getX(), crop.getY(), crop.getZ()), "and snow falls on the field");
			Ages.playNormal(true);
			c = dev.livingseasons.SeasonConfig.INSTANCE;
			check(h, !c.foodSpoils && c.winterSurvival == 0 && !c.breedingSeasons && !c.wildfires && !c.floods && !c.tornadoes && !c.blizzards && c.leavesFall && !Ages.on(), "normal: no survival rules and no disasters, but leaves still fall");
			hold(p, null);
			check(h, !Ages.barred(p, Blocks.OAK_LOG.defaultBlockState()) && p.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) > 0, "normal: bare hands cut trees");
			check(h, !dev.livingseasons.world.SnowPhysics.canLie(l, crop.getX(), crop.getY(), crop.getZ()), "normal: snow spares the field");
			for (int i = 0; i < 400; i++) l.getBlockState(crop).randomTick(l, crop, l.random);
			check(h, l.getBlockState(crop).getValue(net.minecraft.world.level.block.CropBlock.AGE) > 0, "normal: crops grow in winter");
			dev.livingseasons.world.SeasonEngine.configure(s -> { s.footprints = false; s.foodSpoils = s.tornadoes = s.noWinterFarming = true; s.winterSurvival = 3; });
			c = dev.livingseasons.SeasonConfig.INSTANCE;
			check(h, !c.footprints && c.foodSpoils && c.tornadoes && c.winterSurvival == 3 && !c.wildfires, "normal: everything can be chosen");
			check(h, dev.livingseasons.world.SnowPhysics.canLie(l, crop.getX(), crop.getY(), crop.getZ()), "normal: winter can stop farming too");
			Ages.playNormal(false);
			c = dev.livingseasons.SeasonConfig.INSTANCE;
			check(h, c.footprints && c.wildfires && c.winterSurvival == 2, "back to the Stone Age: everything is on");
			Ages.playNormal(true);
			c = dev.livingseasons.SeasonConfig.INSTANCE;
			check(h, !c.footprints && c.foodSpoils && c.winterSurvival == 3 && !c.wildfires, "and Normal remembers what was chosen");
		} finally {
			dev.livingseasons.SeasonConfig.play(false, dev.livingseasons.SeasonConfig.calm());
			dev.livingseasons.core.SeasonClock.current = clock;
		}
	}

	/** Worlds from every version before open the way they were played. */
	private static void worlds(GameTestHelper h, ServerLevel l) {
		try {
			settings();
			var c = open(l, null, null, false);
			check(h, c.normal && !Ages.on() && c.tornadoes && c.foodSpoils && c.noWinterFarming && c.winterSurvival == 2, "an old world: Normal, everything as it was, no ages");
			c = open(l, true, null, false);
			check(h, !c.normal && Ages.on() && c.tornadoes, "a Stone Age world from 1.18.0 stays one");
			c = open(l, true, true, false);
			check(h, c.normal && !Ages.on() && !c.tornadoes && !c.foodSpoils && !c.noWinterFarming && c.winterSurvival == 0, "a Normal world from 1.18.0 stays calm");
			dev.livingseasons.world.SeasonEngine.configure(s -> s.dunes = true);
			Ages.set(true);
			Ages.start(l, false);
			c = dev.livingseasons.SeasonConfig.INSTANCE;
			check(h, c.normal && c.dunes && !c.tornadoes && Ages.on(), "opened again: the choices are still there");
			settings();
			c = open(l, null, null, true);
			check(h, !c.normal && Ages.on() && c.tornadoes && c.winterSurvival == 2, "a new world: the Stone Age");
			Ages.start(l, false);
			check(h, !dev.livingseasons.SeasonConfig.INSTANCE.normal, "opened again: still the Stone Age");
			settings();
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** A settings file nobody has touched. */
	private static void settings() throws ReflectiveOperationException {
		var f = dev.livingseasons.SeasonConfig.class.getDeclaredField("file");
		f.setAccessible(true);
		var c = new dev.livingseasons.SeasonConfig();
		f.set(null, c);
		c.save();
	}

	@SuppressWarnings("unchecked")
	private static dev.livingseasons.SeasonConfig open(ServerLevel l, Boolean ages, Boolean calm, boolean fresh) throws ReflectiveOperationException {
		for (String n : new String[]{"MODE", "CHOICES", "WORLD", "OLD_NORMAL"}) {
			var f = Ages.class.getDeclaredField(n);
			f.setAccessible(true);
			var type = (net.fabricmc.fabric.api.attachment.v1.AttachmentType<Object>) f.get(null);
			Object v = n.equals("WORLD") ? ages : n.equals("OLD_NORMAL") ? calm : null;
			if (v == null) l.removeAttached(type);
			else l.setAttached(type, v);
		}
		Ages.start(l, fresh);
		return dev.livingseasons.SeasonConfig.INSTANCE;
	}

	// ---------------------------------------------------------------- can it be done at all?

	private static final List<String> MOBS = List.of("leather", "beef", "porkchop", "string", "bone", "gunpowder", "white_wool", "ender_pearl", "slime_ball", "feather");
	private static final List<String> PLANTS = List.of("kelp", "sugar_cane", "wheat", "oak_sapling", "cactus");
	private static final List<Block> GROUND = List.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.CLAY, Blocks.SAND, Blocks.DIRT, Blocks.GRAVEL, Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.IRON_ORE, Blocks.GOLD_ORE,
		Blocks.REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.DIAMOND_ORE, Blocks.EMERALD_ORE, Blocks.AMETHYST_CLUSTER, Blocks.OBSIDIAN);

	/** Starts with bare hands and does everything that is possible, over and over, until nothing new turns up. */
	@GameTest
	public void theWayBack(GameTestHelper h) {
		ServerLevel l = h.getLevel();
		Set<Item> have = new LinkedHashSet<>(List.of(StoneAge.PLANT_FIBER, Items.STICK, Items.FLINT, StoneAge.HIDE));
		for (String s : MOBS) have.add(vanilla(s));
		for (String s : PLANTS) have.add(vanilla(s));
		List<Block> ground = new ArrayList<>(GROUND);
		ground.addAll(Metals.ORE_BLOCKS);
		ContextMap context = SlotDisplayContext.fromLevel(l);
		List<String> goals = List.of("flint_axe", "fire_drill", "dried_meat", "bronze_ingot", "bronze_pickaxe", "flour", "storage_pot", "steel_ingot", "battery", "phone", "nuclear_reactor");
		Map<String, Integer> when = new LinkedHashMap<>();
		int round = 0;
		for (int before = 0; before != have.size(); ) {
			before = have.size();
			round++;
			Set<Item> now = new LinkedHashSet<>();
			if (have.contains(Items.FLINT)) now.add(StoneAge.FLINT_SHARD);
			if (have.contains(StoneAge.DRYING_RACK.asItem())) now.add(StoneAge.DRIED_MEAT);
			if (have.contains(BronzeAge.QUERN.asItem())) now.add(BronzeAge.FLOUR);
			boolean axe = have.stream().anyMatch(i -> new ItemStack(i).is(net.minecraft.tags.ItemTags.AXES));
			if (axe) now.add(Items.OAK_LOG);
			for (Block b : ground) {
				BlockState s = b.defaultBlockState();
				for (Item tool : have) {
					ItemStack t = new ItemStack(tool);
					if (Ages.tooSoft(t, s)) continue;
					if (s.requiresCorrectToolForDrops() && !t.isCorrectToolForDrops(s)) continue;
					for (int i = 0; i < 12; i++) for (ItemStack d : Block.getDrops(s, l, BlockPos.ZERO, null, null, t)) now.add(d.getItem());
					break;
				}
			}
			if (have.contains(Items.BUCKET)) {
				now.add(Items.WATER_BUCKET);
				now.add(Items.LAVA_BUCKET);
			}
			boolean bench = have.contains(Items.CRAFTING_TABLE);
			for (var r : l.getServer().getRecipeManager().getRecipes()) {
				var kind = r.value().getType();
				boolean can = kind == net.minecraft.world.item.crafting.RecipeType.CRAFTING ? bench || r.id().identifier().getPath().matches("flint_axe|flint_knife|fire_drill|crafting_table|oak_planks")
					: kind == net.minecraft.world.item.crafting.RecipeType.SMELTING ? have.contains(Items.FURNACE)
					: kind == net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING ? have.contains(Items.CAMPFIRE)
					: kind == net.minecraft.world.item.crafting.RecipeType.BLASTING ? have.contains(Items.BLAST_FURNACE) : false;
				if (!can || r.value().isSpecial()) continue;
				List<Ingredient> needs = r.value().placementInfo().ingredients();
				if (needs.isEmpty() || !needs.stream().allMatch(n -> n.items().anyMatch(i -> have.contains(i.value())))) continue;
				for (var d : r.value().display()) now.add(d.result().resolveForFirstStack(context).getItem());
			}
			if (have.contains(Metals.ARC_FURNACE.asItem())) for (var a : Metals.ALLOYS) if (a.needs().stream().allMatch(n -> Arrays.stream(n.any()).anyMatch(have::contains))) now.add(a.out());
			if (have.contains(Metals.ARC_FURNACE.asItem())) for (var o : Metals.ORES) if (have.contains(o.raw())) {
				if (o.ingot() != null) now.add(o.ingot());
				o.sides().forEach(x -> now.add(x.what()));
			}
			for (var r : Chemistry.RECIPES) if (have.contains(Chemistry.MACHINES.get(r.kind()).asItem()) && r.needs().stream().allMatch(n -> Arrays.stream(n.any()).anyMatch(have::contains))) r.outs().forEach(x -> now.addAll(x.what()));
			if (now.contains(Items.IRON_INGOT) && !have.contains(Items.IRON_INGOT)) when.put("iron", round);
			have.addAll(now);
			for (String g : goals) if (!when.containsKey(g) && have.contains(BuiltInRegistries.ITEM.getValue(LivingSeasons.id(g)))) when.put(g, round);
		}
		System.out.println("[way back] " + when + ", " + have.size() + " things in " + round + " rounds");
		for (String g : goals) h.assertTrue(when.containsKey(g), Component.literal("no way to get " + g));
		h.assertTrue(when.get("flint_axe") <= 2 && when.get("bronze_ingot") <= when.get("steel_ingot") && when.get("bronze_pickaxe") < when.get("iron") && when.get("iron") < when.get("steel_ingot") && when.get("battery") < when.get("phone"), Component.literal("the order: " + when));
		// Everything else of the mod that is made by hand can be made, too.
		List<String> missing = new ArrayList<>();
		for (Item i : BuiltInRegistries.ITEM) {
			String id = BuiltInRegistries.ITEM.getKey(i).toString();
			if (id.startsWith("living_seasons:") && !have.contains(i)) missing.add(id.substring(15));
		}
		System.out.println("[way back] not from this list alone: " + missing);
		h.succeed();
	}

	private static Item vanilla(String id) {
		return BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id));
	}
}
