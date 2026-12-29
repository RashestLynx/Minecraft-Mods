package dev.livingseasons.test;

import dev.livingseasons.beast.*;
import dev.livingseasons.care.Wounds;
import dev.livingseasons.horse.Bond;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** A horse and its owner. */
public class HorseTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	private static BlockPos floor(ServerLevel level, int x, int r) {
		BlockPos o = new BlockPos(x, 210, 9808);
		for (int cx = -5; cx <= 5; cx++) for (int cz = -5; cz <= 5; cz++) level.setChunkForced((x >> 4) + cx, (9808 >> 4) + cz, true);
		for (BlockPos p : BlockPos.betweenClosed(o.offset(-9, -1, -9), o.offset(9, -1, r))) level.setBlockAndUpdate(p, Blocks.GRASS_BLOCK.defaultBlockState());
		return o;
	}

	private static ServerPlayer person(GameTestHelper h, BlockPos at) {
		ServerPlayer p = h.makeMockServerPlayerInLevel();
		p.setGameMode(GameType.SURVIVAL);
		p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		p.setNoGravity(true);
		return p;
	}

	private static AbstractHorse horse(ServerLevel level, BlockPos at, ServerPlayer owner) {
		AbstractHorse x = EntityType.HORSE.create(level, EntitySpawnReason.COMMAND);
		x.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
		x.setTamed(true);
		x.setOwner(owner);
		x.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
		x.setHealth(20);
		x.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		level.addFreshEntity(x);
		return x;
	}

	private static void use(ServerPlayer p, AbstractHorse x, Item with) {
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(with, 1));
		UseEntityCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, x, null);
	}

	@GameTest(maxTicks = 100)
	public void careBringsThemCloser(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 12008, 9);
		ServerPlayer p = person(h, o), other = person(h, o.east(3));
		AbstractHorse x = horse(level, o.south(2), p);
		double speed = x.getAttributeValue(Attributes.MOVEMENT_SPEED);
		check(h, Bond.level(x) == 1, "it starts at level 1");
		use(p, x, Bond.BRUSH);
		check(h, Bond.points(x) == 12 && p.getMainHandItem().getDamageValue() == 1, "brushing counts: " + Bond.points(x));
		use(p, x, Bond.BRUSH);
		check(h, Bond.points(x) == 12, "but not twice in a row");
		use(other, x, Bond.BRUSH);
		check(h, Bond.points(x) == 12, "and not for a stranger");
		use(p, x, Items.APPLE);
		check(h, Bond.points(x) == 22 && p.getMainHandItem().isEmpty(), "food counts: " + Bond.points(x));
		check(h, p.startRiding(x, true, true) && Bond.whistle(p), "it is patted from the saddle");
		check(h, Bond.points(x) == 27, "a pat counts: " + Bond.points(x));
		for (int l = 2; l <= 4; l++) {
			Bond.add(x, p, Bond.LEVELS[l - 1] - Bond.points(x) - 1);
			check(h, Bond.level(x) == l - 1, "not yet level " + l);
			Bond.add(x, p, 1);
			check(h, Bond.level(x) == l && x.getMaxHealth() == 20 + 4 * (l - 1), "level " + l + ": " + x.getMaxHealth());
		}
		check(h, x.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed * 1.14, "it is faster");
		x.hurtServer(level, level.damageSources().playerAttack(p), 1);
		check(h, Bond.level(x) == 3 || Bond.points(x) == Bond.LEVELS[3] - 15, "a blow from its owner is remembered: " + Bond.points(x));
		h.succeed();
	}

	@GameTest(maxTicks = 500)
	public void itGallopsUntilItIsWinded(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 12208, 9);
		ServerPlayer p = person(h, o);
		AbstractHorse x = horse(level, o, p);
		double speed = x.getAttributeValue(Attributes.MOVEMENT_SPEED);
		p.startRiding(x, true, true);
		p.setLastClientInput(new Input(true, false, false, false, false, false, true));
		int[] at = {0};
		h.onEachTick(() -> x.setPos(o.getX() + 0.5 + Math.sin(at[0]++ * 0.1) * 4, o.getY(), o.getZ() + 0.5));
		h.runAfterDelay(20, () -> {
			check(h, Bond.gallops(x) && x.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed * 1.3, "it gallops: " + x.getAttributeValue(Attributes.MOVEMENT_SPEED) / speed);
			check(h, Bond.stamina(x) < 150, "that takes stamina: " + Bond.stamina(x));
			p.setLastClientInput(new Input(false, true, false, false, false, false, false));
		});
		h.runAfterDelay(24, () -> check(h, !Bond.gallops(x) && x.getAttributeValue(Attributes.MOVEMENT_SPEED) < speed * 0.2, "it slides to a halt: " + x.getAttributeValue(Attributes.MOVEMENT_SPEED) / speed));
		h.runAfterDelay(45, () -> {
			check(h, Math.abs(x.getAttributeValue(Attributes.MOVEMENT_SPEED) - speed) < 0.001, "then walks as before");
			p.setLastClientInput(new Input(true, false, false, false, false, false, true));
		});
		h.runAfterDelay(260, () -> check(h, !Bond.gallops(x) && Bond.points(x) > 0, "it runs out of breath " + Bond.stamina(x) + ", and the way counted: " + Bond.points(x)));
		h.runAfterDelay(265, h::succeed);
	}

	@GameTest(maxTicks = 500)
	public void itComesWhenItsOwnerWhistles(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 12408, 60);
		ServerPlayer p = person(h, o);
		AbstractHorse x = horse(level, o.south(45), p);
		h.runAfterDelay(20, () -> {
			check(h, !Bond.whistle(p), "from 45 blocks away it hears nothing at level 1");
			Bond.add(x, p, 100);
			check(h, Bond.whistle(p), "at level 2 it does");
		});
		h.runAfterDelay(30, () -> h.succeedWhen(() -> check(h, x.distanceTo(p) < 5, "it comes: " + x.distanceTo(p))));
	}

	@GameTest(maxTicks = 100)
	public void itGoesDownAndCanBeSaved(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 12608, 9);
		ServerPlayer p = person(h, o);
		AbstractHorse x = horse(level, o.south(2), p), wild = horse(level, o.south(6), p);
		wild.setTamed(false);
		p.startRiding(x, true, true);
		x.hurtServer(level, level.damageSources().cactus(), 100);
		wild.hurtServer(level, level.damageSources().cactus(), 100);
		check(h, wild.isDeadOrDying(), "a wild one dies");
		check(h, x.isAlive() && Bond.isDown(x) && !p.isPassenger(), "a tame one goes down");
		x.hurtServer(level, level.damageSources().cactus(), 100);
		check(h, x.isAlive(), "nothing hits it any more");
		use(p, x, Items.APPLE);
		check(h, Bond.isDown(x), "an apple does not help");
		use(p, x, Wounds.HERB_MEDICINE);
		check(h, !Bond.isDown(x) && x.getHealth() >= 10 && !x.isNoAi(), "medicine does: " + x.getHealth());
		x.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
		check(h, x.isDeadOrDying(), "/kill still kills");
		h.succeed();
	}

	@GameTest(maxTicks = 200)
	public void predatorsSpookItAndItKicks(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos o = floor(level, 12808, 9);
		ServerPlayer p = person(h, o);
		AbstractHorse x = horse(level, o, p), brave = horse(level, o.offset(6, 0, 6), p);
		Bond.add(brave, p, 600);
		p.startRiding(x, true, true);
		Bond.spook(p, x);
		check(h, x.isStanding() && !p.isPassenger(), "a wary horse throws its rider");
		p.startRiding(brave, true, true);
		Bond.spook(p, brave);
		check(h, p.isPassenger(), "one that trusts them does not");
		LivingEntity husk = EntityType.HUSK.create(level, EntitySpawnReason.COMMAND);
		husk.snapTo(brave.getX() + 1.5, brave.getY(), brave.getZ(), 0, 0);
		level.addFreshEntity(husk);
		h.succeedWhen(() -> check(h, husk.getHealth() < husk.getMaxHealth(), "it kicks what comes close: " + husk.getHealth()));
	}
}
