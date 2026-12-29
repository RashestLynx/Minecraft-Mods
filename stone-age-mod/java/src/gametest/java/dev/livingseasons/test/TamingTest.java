package dev.livingseasons.test;

import dev.livingseasons.beast.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Winning over dire wolves and mammoths takes work. What they do afterwards, and the bola. */
public class TamingTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static <T extends Beast> T put(GameTestHelper h, EntityType<T> type, int x, int z) {
		T b = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
		BlockPos at = h.absolutePos(new BlockPos(x, 2, z));
		b.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		b.setPersistenceRequired();
		h.getLevel().addFreshEntity(b);
		return b;
	}

	private static void floor(GameTestHelper h) {
		for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
	}

	private static Player person(GameTestHelper h, int x, int z) {
		Player p = h.makeMockPlayer(GameType.SURVIVAL);
		BlockPos at = h.absolutePos(new BlockPos(x, 2, z));
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		return p;
	}

	/** Up where the animals of the other tests are too far away to matter. It has to hang there. */
	private static <T extends Beast> T away(T b, int up) {
		b.setNoAi(true);
		b.setNoGravity(true);
		b.snapTo(b.getX(), b.getY() + up, b.getZ(), 0, 0);
		return b;
	}

	/** Uses this on it and returns how many are gone. */
	private static int use(Player p, Beast b, Item what, int n) {
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(what, n));
		b.interact(p, InteractionHand.MAIN_HAND);
		return n - p.getMainHandItem().getCount();
	}

	private static void tangle(LivingEntity who) {
		who.removeEffect(Bola.TANGLED);
		who.addEffect(new MobEffectInstance(Bola.TANGLED, Bola.HOLDS));
	}

	@GameTest
	public void aWolfTakesNothingFromJustAnybody(GameTestHelper h) {
		floor(h);
		Player p = person(h, 1, 1);
		DireWolf wolf = away(put(h, Beasts.DIRE_WOLF, 3, 3), 40), other = away(put(h, Beasts.DIRE_WOLF, 5, 5), 40);
		tangle(wolf);
		check(h, use(p, wolf, Items.BEEF, 5) == 0 && wolf.trust() == 0, "nothing while its pack is near");
		other.discard();
		wolf.removeEffect(Bola.TANGLED);
		check(h, use(p, wolf, Items.BEEF, 5) == 0 && wolf.trust() == 0, "nothing while its legs are free");
		tangle(wolf);
		check(h, use(p, wolf, Items.COOKED_BEEF, 5) == 0 && wolf.trust() == 0, "nothing cooked");
		check(h, use(p, wolf, Items.BEEF, 5) == 1 && wolf.trust() == 1 && !wolf.tame(), "one piece of raw meat is only a start");
		check(h, use(p, wolf, Items.BEEF, 5) == 0 && wolf.trust() == 1, "it is not hungry again at once");
		wolf.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 1);
		check(h, wolf.trust() == 0, "a blow and it trusts nobody any more");
		h.succeed();
	}

	private void meal(GameTestHelper h, Player p, DireWolf wolf, int n, Runnable then) {
		tangle(wolf);
		check(h, use(p, wolf, Beasts.GAME_MEAT, 5) == 1, "it takes meal " + n);
		if (n == 5) {
			then.run();
			return;
		}
		check(h, !wolf.tame() && wolf.trust() == n, "not tame after meal " + n);
		h.runAfterDelay(245, () -> meal(h, p, wolf, n + 1, then));
	}

	@GameTest(maxTicks = 1300)
	public void fiveMealsWinAWolfOver(GameTestHelper h) {
		floor(h);
		Player p = person(h, 1, 1);
		DireWolf wolf = away(put(h, Beasts.DIRE_WOLF, 3, 3), 80);
		meal(h, p, wolf, 1, () -> {
			check(h, wolf.tame() && p.getUUID().equals(wolf.getOwnerReference().getUUID()) && wolf.getMaxHealth() == 40, "tame after the fifth");
			check(h, !wolf.hasEffect(Bola.TANGLED), "and free");
			h.succeed();
		});
	}

	@GameTest(maxTicks = 200)
	public void aTameWolfKnowsWhoItsFriendsAre(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Player p = person(h, 1, 1), guest = person(h, 6, 1);
		DireWolf wolf = put(h, Beasts.DIRE_WOLF, 3, 3), wild = put(h, Beasts.DIRE_WOLF, 6, 6);
		wild.setNoAi(true);
		wolf.tame(p);
		wolf.setTarget(p);
		check(h, wolf.getTarget() == null, "never its owner");
		wolf.hurtServer(l, l.damageSources().playerAttack(p), 1);
		check(h, wolf.getTarget() == null && wolf.tame(), "not even when its owner hits it");
		check(h, wolf.pack().isEmpty() && !wild.pack().contains(wolf), "wild ones are not its pack");
		h.runAfterDelay(30, () -> {
			check(h, wolf.getTarget() != guest, "it does not hunt people");
			wolf.order(true);
			LivingEntity zombie = h.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(5, 2, 2));
			h.runAfterDelay(120, () -> {
				check(h, zombie.getHealth() < zombie.getMaxHealth(), "at its post it goes for monsters");
				h.succeed();
			});
		});
	}

	@GameTest
	public void tameOnesAreKept(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Player p = person(h, 1, 1);
		DireWolf pup = put(h, Beasts.DIRE_WOLF, 3, 3);
		pup.young();
		check(h, pup.getMaxHealth() == 10 && pup.isYoung(), "a pup is weak");
		pup.tame(p);
		pup.order(true);
		Mammoth m = put(h, Beasts.MAMMOTH, 5, 5);
		m.tame(p);
		use(p, m, Items.CHEST, 1);
		check(h, m.packed(), "a mammoth takes a chest");
		m.chest().setItem(3, new ItemStack(Items.FLINT, 7));
		for (Companion c : new Companion[]{pup, m}) {
			TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, l.registryAccess());
			c.saveWithoutId(out);
			Companion again = (Companion) c.getType().create(l, EntitySpawnReason.LOAD);
			again.load(TagValueInput.create(ProblemReporter.DISCARDING, l.registryAccess(), out.buildResult()));
			check(h, again.tame() && again.getOwnerReference().matches(p) && again.isYoung() == c.isYoung() && again.stays() == c.stays() && again.getMaxHealth() == c.getMaxHealth(), "a saved " + c.getType() + " comes back as it was");
			if (again instanceof Mammoth k) check(h, k.packed() && k.chest().getItem(3).getCount() == 7, "with its chest");
		}
		check(h, l.getEntitiesOfClass(Beast.class, m.getBoundingBox().inflate(3), b -> !(b instanceof Companion c && c.tame())).isEmpty(), "nothing wild here");
		pup.checkDespawn();
		check(h, !pup.isRemoved(), "it stays");
		pup.growUp();
		check(h, !pup.isYoung() && pup.getMaxHealth() == 40, "a grown one is strong");
		m.hurtServer(l, l.damageSources().genericKill(), 10000);
		check(h, l.getEntitiesOfClass(ItemEntity.class, m.getBoundingBox().inflate(6)).stream().anyMatch(e -> e.getItem().is(Items.FLINT) && e.getItem().getCount() == 7), "what it carried is left behind");
		h.succeed();
	}

	@GameTest(maxTicks = 60)
	public void theHerdWatchesItsCalf(GameTestHelper h) {
		floor(h);
		Player p = person(h, 1, 1);
		Mammoth calf = put(h, Beasts.MAMMOTH, 2, 2), mother = put(h, Beasts.MAMMOTH, 6, 6);
		calf.young();
		away(mother, 40);
		away(calf, 40);
		check(h, use(p, mother, Items.WHEAT, 5) == 0, "a grown one takes nothing");
		check(h, use(p, calf, Items.WHEAT, 5) == 0 && calf.trust() == 0 && mother.getTarget() == p, "who feeds a calf next to its herd is charged");
		mother.discard();
		Mammoth lost = put(h, Beasts.MAMMOTH, 4, 4);
		lost.young();
		away(lost, 90);
		check(h, use(p, lost, Items.WHEAT, 5) == 1 && lost.trust() == 1 && !lost.tame(), "alone it eats, but one meal is not enough");
		h.succeed();
	}

	@GameTest(maxTicks = 100)
	public void aMammothHasToBeBrokenIn(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Player p = person(h, 1, 1);
		Mammoth m = put(h, Beasts.MAMMOTH, 4, 4);
		m.young();
		m.tame(p);
		m.order(true);
		use(p, m, Items.SADDLE, 1);
		check(h, !m.isSaddled(), "no saddle for a calf");
		m.growUp();
		use(p, m, Items.SADDLE, 1);
		check(h, m.isSaddled(), "but for a grown one");
		for (int i = 0; i < Mammoth.THROWS; i++) {
			check(h, p.startRiding(m, true, true) && m.getControllingPassenger() == null, "nobody steers it yet");
			m.buck(p, l);
			check(h, !p.isPassenger() && !m.broken(), "it throws its rider off, time " + (i + 1));
			p.setHealth(20);
			p.invulnerableTime = 0;
		}
		p.startRiding(m, true, true);
		m.buck(p, l);
		check(h, p.getVehicle() == m && m.broken() && m.getControllingPassenger() == p, "then it lets itself be ridden");
		h.succeed();
	}

	@GameTest(maxTicks = 200)
	public void tusksBringTreesDownButNotHouses(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Player p = person(h, 1, 1);
		Mammoth m = put(h, Beasts.MAMMOTH, 3, 2);
		m.setNoAi(true);
		m.tame(p);
		for (int y = 2; y < 6; y++) h.setBlock(3, y, 5, Blocks.OAK_LOG);
		m.strike(p, l);
		for (int y = 2; y < 6; y++) check(h, h.getBlockState(new BlockPos(3, y, 5)).isAir(), "the whole trunk is gone, also " + y);
		h.runAfterDelay(90, () -> {
			int logs = l.getEntitiesOfClass(ItemEntity.class, m.getBoundingBox().inflate(12)).stream().filter(e -> e.getItem().is(Items.OAK_LOG)).mapToInt(e -> e.getItem().getCount()).sum();
			check(h, logs == 4, "its wood lies there, 4 not " + logs);
			for (int y = 2; y < 6; y++) {
				h.setBlock(3, y, 5, Blocks.OAK_LOG);
				h.setBlock(4, y, 5, Blocks.OAK_PLANKS);
			}
			m.strike(p, l);
			check(h, h.getBlockState(new BlockPos(3, 2, 5)).is(Blocks.OAK_LOG), "what somebody built stays");
			h.succeed();
		});
	}

	@GameTest(maxTicks = 100)
	public void aFireWithoutWoodGoesOut(GameTestHelper h) {
		floor(h);
		BlockPos at = new BlockPos(3, 2, 3);
		h.setBlock(at, Blocks.CAMPFIRE);
		var fire = h.getLevel().getBlockEntity(h.absolutePos(at));
		check(h, dev.livingseasons.world.Winter.harsh() > 0 || dev.livingseasons.age.Ages.on(), "fires need wood here");
		fire.setAttached(dev.livingseasons.world.Winter.FUEL, 30);
		h.runAfterDelay(60, () -> {
			check(h, !net.minecraft.world.level.block.CampfireBlock.isLitCampfire(h.getBlockState(at)), "it burned down");
			h.succeed();
		});
	}

	@GameTest(maxTicks = 260)
	public void aBolaHoldsItForAWhile(GameTestHelper h) {
		floor(h);
		ServerLevel l = h.getLevel();
		Player p = person(h, 1, 1);
		DireWolf wolf = put(h, Beasts.DIRE_WOLF, 3, 3);
		Mammoth big = put(h, Beasts.MAMMOTH, 6, 6);
		big.setNoAi(true);
		check(h, Bola.holds(big) < Bola.holds(wolf), "the strong get out sooner");
		Bola b = new Bola(l, p, new ItemStack(Bola.ITEM));
		b.snapTo(wolf.getX() - 1.2, wolf.getY() + 0.5, wolf.getZ(), 0, 0);
		b.shoot(1, 0, 0, 1.3F, 0);
		l.addFreshEntity(b);
		LivingEntity pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(2, 2, 6));
		h.runAfterDelay(5, () -> {
			check(h, wolf.hasEffect(Bola.TANGLED) && wolf.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "it cannot run");
			check(h, wolf.getHealth() == wolf.getMaxHealth() && b.isRemoved(), "it is not hurt");
			check(h, !wolf.doHurtTarget(l, pig) && pig.getHealth() == pig.getMaxHealth(), "nor bite");
			h.runAfterDelay(Bola.HOLDS + 5, () -> {
				check(h, !wolf.hasEffect(Bola.TANGLED) && wolf.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.3, "then it is loose again");
				h.succeed();
			});
		});
	}
}
