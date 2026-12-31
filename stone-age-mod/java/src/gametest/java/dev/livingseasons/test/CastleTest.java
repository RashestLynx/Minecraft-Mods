package dev.livingseasons.test;

import dev.livingseasons.arms.Arms;
import dev.livingseasons.castle.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The middle ages. */
public class CastleTest {
	private static void use(ServerPlayer p, BlockPos pos) {
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
		p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	private static BlockState facing(Block b, Direction d) {
		return b.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, d);
	}

	@GameTest(maxTicks = 20000)
	public void castle(GameTestHelper h) {
		ArmsTest.awake(h, () -> now(h), 5200);
	}

	private void now(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos at = ArmsTest.place(level, h, 5200);
		ArmsTest.Claims c = new ArmsTest.Claims();
		ServerPlayer p = GearTest.player(level, at, 0, 0);

		// The gate: three wide, three high
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) level.setBlockAndUpdate(at.offset(x - 1, y, 3), facing(Castle.GATE, Direction.SOUTH));
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		BlockPos low = at.offset(0, 0, 3), top = at.offset(1, 2, 3);
		c.check(!level.getBlockState(low).getCollisionShape(level, low).isEmpty(), "a closed gate keeps people out", "");
		use(p, low);
		c.check(level.getBlockState(low).getValue(CastleGate.OPEN) && level.getBlockState(top).getValue(CastleGate.OPEN) && level.getBlockState(low).getCollisionShape(level, low).isEmpty(), "the whole gate goes up", level.getBlockState(top));
		c.check(level.getBlockState(top).getValue(CastleGate.TOP) && !level.getBlockState(low).getValue(CastleGate.TOP), "only its points show, at the top", "");
		use(p, top);
		c.check(!level.getBlockState(low).getValue(CastleGate.OPEN), "and comes down again", "");
		for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) level.removeBlock(at.offset(x - 1, y, 3), false);

		// The bridge: two wide, over a moat, its boards towards the south
		for (int x = -1; x < 3; x++) for (int z = 4; z < 9; z++) level.setBlockAndUpdate(at.offset(x, -1, z), z < 8 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
		BlockPos hinge = at.offset(0, -1, 3);
		for (int x = 0; x < 2; x++) level.setBlockAndUpdate(hinge.east(x), facing(Castle.DRAWBRIDGE, Direction.SOUTH));
		use(p, hinge);
		boolean lies = Drawbridge.down(level, hinge);
		for (int x = 0; x < 2; x++) for (int i = 1; i <= Drawbridge.LONG; i++) lies &= level.getBlockState(hinge.offset(x, 0, i)).is(Castle.BOARD);
		c.check(lies, "both beams let their boards down over the moat", "");
		use(p, hinge.offset(1, 0, 4));
		boolean stands = !Drawbridge.down(level, hinge);
		for (int x = 0; x < 2; x++) for (int i = 1; i <= Drawbridge.LONG; i++) stands &= level.getBlockState(hinge.offset(x, i, 0)).is(Castle.BOARD) && !level.getBlockState(hinge.offset(x, 0, i)).is(Castle.BOARD);
		c.check(stands, "used at its far end, it goes up and closes the way", "");
		level.destroyBlock(hinge, true);
		c.check(!level.getBlockState(hinge.above()).is(Castle.BOARD) && level.getBlockState(hinge.offset(1, 1, 0)).is(Castle.BOARD), "a beam that breaks takes only its own boards along", level.getBlockState(hinge.above()));
		level.destroyBlock(hinge.east(), false);

		// The catapult
		BlockPos cat = at.offset(0, 0, -6);
		level.setBlockAndUpdate(cat, facing(Castle.CATAPULT, Direction.NORTH));
		var stone = Catapult.shoot(level, cat, level.getBlockState(cat), p, new ItemStack(Items.COBBLESTONE), 180, 0);
		c.check(stone.getDeltaMovement().z < -1.5 && stone.getDeltaMovement().y > 0.5 && !level.getBlockState(cat).getValue(Catapult.READY), "it throws where one looks, and has to be wound up", stone.getDeltaMovement());
		stone.discard();
		var aside = Catapult.shoot(level, cat, level.getBlockState(cat), p, new ItemStack(Items.COBBLESTONE), 0, -90);
		c.check(aside.getDeltaMovement().z < -0.5 && aside.getDeltaMovement().y > 1.5, "but not behind itself, and never straight up", aside.getDeltaMovement());
		aside.discard();
		ItemStack rocks = ArmsTest.give(p, Items.COBBLESTONE, 5);
		use(p, cat);
		c.check(rocks.getCount() == 5, "while it is wound up it takes no stone", rocks);

		// The press
		BlockPos press = at.offset(5, 0, 0);
		level.setBlockAndUpdate(press, facing(Castle.PRESS, Direction.NORTH));
		p.getInventory().clearContent();
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Castles"), "Gary", 2, List.of(Filterable.passThrough(Component.literal("Build walls."))), true));
		p.setItemInHand(InteractionHand.MAIN_HAND, book);
		p.getInventory().add(new ItemStack(Items.BOOK, 2));
		use(p, press);
		c.check(p.getInventory().countItem(Items.WRITTEN_BOOK) == 1 && p.getInventory().countItem(Items.BOOK) == 2, "no copy without ink", "");
		p.getInventory().add(new ItemStack(Items.INK_SAC, 1));
		use(p, press);
		int same = 0;
		for (ItemStack s : p.getInventory()) if (ItemStack.isSameItemSameComponents(s, book)) same += s.getCount();
		c.check(same == 2 && p.getInventory().countItem(Items.BOOK) == 1 && p.getInventory().countItem(Items.INK_SAC) == 0, "with ink there is one, even of a copy of a copy", same);

		// Armor and weapons
		p.getInventory().clearContent();
		EquipmentSlot[] on = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < 4; i++) p.setItemSlot(on[i], new ItemStack(Castle.ARMOR.get(i)));
		LivingEntity cow = ArmsTest.mob(level, EntityType.COW, at.getBottomCenter().add(0, 0, 2));
		ItemStack mace = ArmsTest.give(p, Arms.FLANGED_MACE, 1);
		mace.getItem().hurtEnemy(mace, cow, p);
		c.check(cow.hasEffect(MobEffects.SLOWNESS) && cow.hasEffect(MobEffects.WEAKNESS), "a mace dazes", cow.getActiveEffects());
		cow.discard();
		double plain = p.getAttributeBaseValue(Attributes.ENTITY_INTERACTION_RANGE);
		ArmsTest.later(h, 5, () -> {
			p.doTick();
			c.check(p.getArmorValue() == 18, "a knight has three points more than somebody in iron", p.getArmorValue());
			ArmsTest.give(p, Arms.HALBERD, 1);
			// A real stone against a real wall
			for (int x = -4; x <= 4; x++) for (int y = 0; y < 9; y++) level.setBlockAndUpdate(at.offset(x, y, -14), Blocks.STONE_BRICKS.defaultBlockState());
			Catapult.shoot(level, cat, facing(Castle.CATAPULT, Direction.NORTH), p, new ItemStack(Items.TNT), 180, 0);
			ArmsTest.later(h, 3, () -> {
				p.doTick();
				c.check(p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE) == plain + 2, "a halberd reaches two blocks further", p.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE));
			});
			ArmsTest.later(h, 60, () -> {
				int gone = 0;
				for (int x = -4; x <= 4; x++) for (int y = 0; y < 9; y++) if (level.getBlockState(at.offset(x, y, -14)).isAir()) gone++;
				c.check(gone > 8, "TNT makes a hole in a castle wall", gone);
				c.check(level.getBlockState(cat).getValue(Catapult.READY), "and the catapult is ready again", "");
				p.discard();
				c.done(h);
			});
		});
	}
}
