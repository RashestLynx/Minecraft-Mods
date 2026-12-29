package dev.livingseasons.test;

import dev.livingseasons.age.DryingRackEntity;
import dev.livingseasons.age.StoneAge;
import dev.livingseasons.beast.*;
import dev.livingseasons.camp.*;
import dev.livingseasons.care.Wounds;
import dev.livingseasons.item.Warmth;
import dev.livingseasons.world.DeepWinter;
import dev.livingseasons.worker.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Survivors and their huts, wounds, the deep winter, and what else came with them. */
public class CampTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	/** Ground of its own, far from the other tests, that the game keeps running. */
	private static BlockPos floor(ServerLevel level, int x) {
		BlockPos o = new BlockPos(x, 210, 9008);
		for (int cx = -2; cx <= 2; cx++) for (int cz = -2; cz <= 2; cz++) level.setChunkForced((x >> 4) + cx, (9008 >> 4) + cz, true);
		for (BlockPos p : BlockPos.betweenClosed(o.offset(-9, -1, -9), o.offset(9, -1, 9))) level.setBlockAndUpdate(p, Blocks.GRASS_BLOCK.defaultBlockState());
		return o;
	}

	private static Player person(GameTestHelper h, BlockPos at) {
		Player p = h.makeMockPlayer(GameType.SURVIVAL);
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		return p;
	}

	private static ServerPlayer real(GameTestHelper h, BlockPos at) {
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		p.setNoGravity(true);
		return p;
	}

	private static UseOnContext on(Player p, ItemStack s, BlockPos at, Direction side) {
		p.setItemInHand(InteractionHand.MAIN_HAND, s);
		return new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), side, at, false));
	}

	/** Puts up a hut of this kind and brings somebody for it. */
	private static Worker settled(ServerLevel level, BlockPos o, Job job) {
		Camp.hut(level, o, Direction.SOUTH, Camp.POSTS.get(job));
		Worker w = Camp.person(level, Job.SURVIVOR, o.offset(0, 0, 3));
		w.settle(level, o.north());
		return w;
	}

	private static Container chest(ServerLevel level, BlockPos o) {
		for (BlockPos p : BlockPos.betweenClosed(o.offset(-2, 0, -2), o.offset(2, 0, 2))) if (level.getBlockState(p).is(Blocks.CHEST)) return (Container) level.getBlockEntity(p);
		return null;
	}

	private static int count(Container c, net.minecraft.world.item.Item what) {
		int n = 0;
		for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(what)) n += c.getItem(i).getCount();
		return n;
	}

	/** Goals only start on every other tick, so one hunter alone might be lucky. */
	@GameTest(maxTicks = 300)
	public void everyHunterShoots(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 9700);
		java.util.List<LivingEntity> foes = new java.util.ArrayList<>();
		for (int i = 0; i < 3; i++) {
			Worker w = Camp.person(level, Job.SURVIVOR, o.offset(-4 + i * 4, 0, -4));
			w.hire(Job.HUNTER, w.blockPosition(), Worker.DAY);
			var husk = EntityType.HUSK.create(level, EntitySpawnReason.COMMAND);
			husk.snapTo(o.getX() - 3.5 + i * 4, o.getY(), o.getZ() + 3.5, 0, 0);
			husk.setNoAi(true);
			husk.setPersistenceRequired();
			level.addFreshEntity(husk);
			foes.add(husk);
			for (int y = 0; y < 4; y++) for (int z = -6; z <= 6; z++) if (i < 2) level.setBlock(o.offset(-2 + i * 4, y, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
		}
		h.succeedWhen(() -> {
			for (int i = 0; i < 3; i++) check(h, foes.get(i).getHealth() < foes.get(i).getMaxHealth(), "hunter " + i + " has hit its husk");
		});
	}

	@GameTest(maxTicks = 600)
	public void aSurvivorMovesIntoAHut(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 9008);
		Player p = person(h, o.offset(0, 0, 6));
		ItemStack hut = new ItemStack(Camp.HUTS.get(Job.HUNTER), 2);
		Worker w = Camp.captive(level, o.offset(5, 0, 5));
		check(h, w.isNoAi() && w.job() == Job.CAPTIVE, "a captive cannot move");
		w.interact(p, InteractionHand.MAIN_HAND);
		check(h, w.job() == Job.SURVIVOR && !w.isNoAi(), "one click cuts the ropes");
		check(h, hut.useOn(on(p, hut, o.offset(0, -1, 3), Direction.UP)).consumesAction() && p.getMainHandItem().getCount() == 1, "the hut is built");
		check(h, !hut.useOn(on(p, hut, o.offset(0, -1, 3), Direction.UP)).consumesAction(), "but not twice in one place");
		h.succeedWhen(() -> {
			check(h, w.job() == Job.HUNTER && w.bed() != null && level.getBlockState(w.bed()).getBlock() instanceof BedBlock, "it moves in and has a bed: " + w.job() + " " + w.bed() + " at " + w.position());
			boolean taken = false;
			for (BlockPos q : BlockPos.betweenClosed(o.offset(-5, 0, -8), o.offset(5, 1, 8))) taken |= level.getBlockState(q).getBlock() instanceof HutPost && level.getBlockState(q).getValue(HutPost.TAKEN);
			check(h, taken, "the post says so");
		});
	}

	@GameTest(maxTicks = 400)
	public void itWorksForFood(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 9208);
		Worker w = settled(level, o, Job.CRAFTER);
		Container c = chest(level, o);
		ItemStack axe = new ItemStack(Items.IRON_AXE);
		axe.setDamageValue(100);
		c.setItem(0, axe);
		w.hire(Job.CRAFTER, o.north(), 0);
		h.runAfterDelay(120, () -> {
			check(h, c.getItem(0).getDamageValue() == 100, "hungry it does nothing");
			c.setItem(1, new ItemStack(Items.BREAD, 3));
			c.setItem(2, new ItemStack(Items.GOLD_INGOT, 3));
		});
		h.succeedWhen(() -> {
			check(h, h.getTick() > 120 && count(c, Items.BREAD) == 2 && count(c, Items.GOLD_INGOT) == 3, "it eats one bread and leaves the gold");
			check(h, c.getItem(0).getDamageValue() < 100, "then it repairs the axe");
		});
	}

	@GameTest(maxTicks = 600)
	public void theHealerHeals(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 9408);
		Worker w = settled(level, o, Job.HEALER);
		DireWolf wolf = Beasts.DIRE_WOLF.create(level, EntitySpawnReason.COMMAND);
		wolf.snapTo(o.getX() + 0.5, o.getY(), o.getZ() + 4.5, 0, 0);
		wolf.setPersistenceRequired();
		level.addFreshEntity(wolf);
		wolf.tame(person(h, o.offset(0, 0, 5)));
		wolf.setNoAi(true);
		wolf.setHealth(10);
		wolf.addEffect(new MobEffectInstance(Wounds.INFECTION, 9000));
		chest(level, o).setItem(0, new ItemStack(StoneAge.PLANT_FIBER, 4));
		h.succeedWhen(() -> check(h, wolf.getHealth() > 13 && !Wounds.any(wolf) && count(chest(level, o), Wounds.LEAF_BANDAGE) >= 1, "cured and bandages made: " + wolf.getHealth() + " " + w.note()));
	}

	@GameTest(maxTicks = 900)
	public void theTamerFeeds(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 9608);
		Worker w = settled(level, o, Job.TAMER);
		DireWolf wolf = Beasts.DIRE_WOLF.create(level, EntitySpawnReason.COMMAND);
		wolf.snapTo(o.getX() + 0.5, o.getY(), o.getZ() + 4.5, 0, 0);
		wolf.setPersistenceRequired();
		level.addFreshEntity(wolf);
		wolf.tame(person(h, o.offset(0, 0, 5)));
		wolf.setNoAi(true);
		wolf.setHealth(20);
		chest(level, o).setItem(0, new ItemStack(Items.BEEF, 6));
		h.succeedWhen(() -> check(h, wolf.getHealth() >= 28, "fed: " + wolf.getHealth() + " " + w.note() + " " + w.bag()));
	}

	@GameTest(maxTicks = 300)
	public void anyBedWillDo(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 9808), head = o.offset(3, 0, 0);
		level.setBlock(head.south(), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.FOOT), 18);
		level.setBlock(head, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, BedPart.HEAD), 18);
		check(h, head.equals(Camp.bed(level, head.south())), "both halves are one bed");
		check(h, Camp.work(level, head) == null, "nothing to do there yet");
		level.setBlockAndUpdate(head.east(), Blocks.CAULDRON.defaultBlockState());
		check(h, Camp.work(level, head) == Job.HEALER, "a cauldron makes a healer");
		Worker w = Camp.person(level, Job.SURVIVOR, o);
		w.moveIn(level, head, Job.HEALER, person(h, o));
		h.runAfterDelay(60, () -> {
			check(h, head.equals(w.bed()) && Camp.owned(level, head, null) && !Camp.owned(level, head, w), "the bed is its own");
			check(h, w.job() == Job.HEALER, "it stays");
			level.setBlockAndUpdate(head, Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(head.south(), Blocks.AIR.defaultBlockState());
		});
		h.succeedWhen(() -> check(h, h.getTick() > 60 && w.job() == Job.SURVIVOR && w.bed() == null, "without the bed it has no home"));
	}

	@GameTest(maxTicks = 100)
	public void woundsAndWhatHelps(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 10008);
		ServerPlayer p = real(h, o);
		Wounds.hurt(p, Wounds.BLEEDING);
		Wounds.hurt(p, Wounds.BROKEN_LEG);
		Wounds.hurt(p, Wounds.INFECTION);
		double slow = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
		check(h, slow < 0.07, "a broken leg is slow: " + slow);
		new ItemStack(Wounds.LEAF_BANDAGE).finishUsingItem(level, p);
		check(h, !p.hasEffect(Wounds.BLEEDING) && p.hasEffect(Wounds.BROKEN_LEG), "a bandage stops the bleeding and nothing else");
		new ItemStack(Wounds.SPLINT).finishUsingItem(level, p);
		check(h, !p.hasEffect(Wounds.BROKEN_LEG) && p.hasEffect(Wounds.INFECTION), "a splint is for the leg");
		new ItemStack(Wounds.HERB_MEDICINE).finishUsingItem(level, p);
		check(h, !Wounds.any(p), "medicine is for the rest");
		Wounds.bite(p, 1);
		check(h, p.getMaxHealth() == 12, "frostbite takes hearts: " + p.getMaxHealth());
		p.removeEffect(Wounds.FROSTBITE);
		int legs = 0, cuts = 0;
		LivingEntity bear = Beasts.CAVE_BEAR.create(level, EntitySpawnReason.COMMAND);
		for (int i = 0; i < 40; i++) {
			p.setHealth(20);
			Wounds.blow(p, level.damageSources().fall(), 12);
			if (p.hasEffect(Wounds.BROKEN_LEG)) legs++;
			p.setHealth(20);
			Wounds.blow(p, level.damageSources().mobAttack(bear), 8);
			if (p.hasEffect(Wounds.BLEEDING)) cuts++;
			p.removeAllEffects();
		}
		check(h, legs > 20 && cuts > 5, "falls break legs and claws cut: " + legs + " " + cuts);
		p.discard();
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void snowKeepsWarm(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 10208);
		Player p = person(h, o);
		check(h, !DeepWinter.snug(level, p), "not out in the open");
		DeepWinter.build(level, o, Direction.SOUTH);
		check(h, DeepWinter.snug(level, p), "warm inside a house of snow");
		check(h, level.getBlockState(o.offset(0, 0, 2)).isAir() && level.getBlockState(o.offset(0, 1, 2)).isAir(), "it has a door");
		level.setBlockAndUpdate(o.offset(6, -1, 6), Blocks.ICE.defaultBlockState());
		level.setBlockAndUpdate(o.offset(6, -2, 6), Blocks.WATER.defaultBlockState());
		DeepWinter.chop(level, o.offset(6, -1, 6), level.getBlockState(o.offset(6, -1, 6)));
		check(h, level.getBlockState(o.offset(6, -1, 6)).is(Blocks.WATER) && DeepWinter.hole(level, o.offset(6, -1, 6)), "a hole to fish through, and it stays open");
		check(h, DryingRackEntity.dries(new ItemStack(StoneAge.HIDE)), "hides dry on the rack");
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void paintAndPaddle(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 10408);
		Player p = person(h, o);
		level.setBlockAndUpdate(o.north(2), Blocks.STONE.defaultBlockState());
		ItemStack paint = new ItemStack(CavePainting.PAINT);
		check(h, paint.useOn(on(p, paint, o.north(2), Direction.SOUTH)).consumesAction(), "one can paint on stone");
		var s = level.getBlockState(o.north());
		check(h, s.is(CavePainting.BLOCK) && s.getValue(CavePainting.FACING) == Direction.SOUTH && paint.getDamageValue() == 1, "there it is");
		paint.useOn(on(p, paint, o.north(), Direction.SOUTH));
		check(h, level.getBlockState(o.north()).getValue(CavePainting.DESIGN) == (s.getValue(CavePainting.DESIGN) + 1) % CavePainting.DESIGNS, "and the next one over it");
		level.setBlockAndUpdate(o.north(2), Blocks.AIR.defaultBlockState());
		check(h, level.getBlockState(o.north()).isAir(), "it goes with the wall");
		Canoe c = Canoe.TYPE.create(level, EntitySpawnReason.COMMAND);
		check(h, c != null && c.getPickResult().is(Canoe.ITEM), "a canoe is a canoe");
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void owlAndSabertooth(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 10608);
		Player p = person(h, o);
		ScoutOwl owl = ScoutOwl.TYPE.create(level, EntitySpawnReason.COMMAND);
		owl.snapTo(o.getX(), o.getY(), o.getZ(), 0, 0);
		level.addFreshEntity(owl);
		for (int i = 0; i < 200 && !owl.isTame(); i++) {
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF));
			owl.interact(p, InteractionHand.MAIN_HAND);
		}
		check(h, owl.isTame() && owl.isOwnedBy(p), "raw meat wins an owl over");
		LivingEntity husk = EntityType.HUSK.create(level, EntitySpawnReason.COMMAND);
		husk.snapTo(o.getX() + 8, o.getY(), o.getZ() + 0.5, 0, 0);
		((net.minecraft.world.entity.Mob) husk).setNoAi(true);
		((net.minecraft.world.entity.Mob) husk).setPersistenceRequired();
		level.addFreshEntity(husk);
		Sabertooth cat = Beasts.SABERTOOTH.create(level, EntitySpawnReason.COMMAND);
		cat.snapTo(o.getX() + 3, o.getY(), o.getZ() + 0.5, 0, 0);
		cat.setNoAi(true);
		level.addFreshEntity(cat);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, 5));
		cat.interact(p, InteractionHand.MAIN_HAND);
		check(h, cat.trust() == 0, "it takes nothing while its legs are free");
		cat.addEffect(new MobEffectInstance(Bola.TANGLED, 100));
		cat.interact(p, InteractionHand.MAIN_HAND);
		check(h, cat.trust() == 1, "tangled it does");
		cat.tame(p);
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SADDLE));
		cat.interact(p, InteractionHand.MAIN_HAND);
		check(h, cat.isSaddled(), "it carries a saddle");
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		cat.interact(p, InteractionHand.MAIN_HAND);
		check(h, p.getVehicle() == cat && cat.getControllingPassenger() == p && cat.getMaxHealth() == 60, "and a rider");
		p.stopRiding();
		p.snapTo(o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0, 0);
		h.runAfterDelay(60, () -> {
			int seen = owl.scout(level, p);
			check(h, seen == 1 && husk.hasEffect(MobEffects.GLOWING), "it marks an enemy: " + seen + " " + husk.isAlive() + " " + husk.position() + " " + p.position());
			h.succeed();
		});
	}

	@GameTest
	public void everythingCanBeMade(GameTestHelper h) {
		for (String n : new String[]{"hunter_hut", "healer_hut", "crafter_hut", "tamer_hut", "leaf_bandage", "splint", "herb_medicine", "snow_shelter", "cave_paint", "dugout_canoe"})
			check(h, h.getLevel().recipeAccess().byKey(ResourceKey.create(Registries.RECIPE, dev.livingseasons.LivingSeasons.id(n))).isPresent(), "there is a recipe for " + n);
		h.succeed();
	}
}
