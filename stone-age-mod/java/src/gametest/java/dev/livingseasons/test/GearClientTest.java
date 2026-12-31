package dev.livingseasons.test;

import dev.livingseasons.arms.Arms;
import dev.livingseasons.arms.Down;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** The weapons, traps and gear of 1.2.0 in a real game window, with pictures of how they look. */
public class GearClientTest extends ArmsClientTest {
	private static ItemStack of(String n, int count) {
		return new ItemStack(Arms.ITEMS.get(n), count);
	}

	private static ItemStack round(String n) {
		return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(dev.livingseasons.LivingSeasons.id(n)), 40);
	}

	private void camera(CameraType t) {
		c.runOnClient(m -> m.options.setCameraType(t));
		c.waitTicks(3);
	}

	private void mob(EntityType<? extends Mob> type, double x, double z, boolean still) {
		ask(p -> {
			Mob e = type.create(p.level(), EntitySpawnReason.COMMAND);
			e.snapTo(x, 150, z, 180, 0);
			e.setNoAi(still);
			return p.level().addFreshEntity(e);
		});
		c.waitTicks(3);
	}

	private LivingEntity any(net.minecraft.server.level.ServerPlayer p, EntityType<? extends LivingEntity> type) {
		return p.level().getEntities(type, new AABB(-60, 100, -60, 60, 250, 120), e -> true).stream().findFirst().orElse(null);
	}

	@Override
	void play() {
		var in = c.getInput();
		srv.runCommand("time set noon");

		// Lying down
		fresh("taser", ItemStack.EMPTY, 5);
		mob(EntityType.HUSK, 0.5, 0.5, false);
		in.pressMouse(RIGHT);
		check(until(p -> any(p, EntityType.HUSK) instanceof LivingEntity e && Down.is(e), 10), "taser: a click drops a husk");
		c.waitTicks(3);
		c.takeScreenshot("gear_husk_falls");
		c.waitTicks(15);
		c.takeScreenshot("gear_husk_lies");
		fresh("taser", ItemStack.EMPTY, 0);
		check(ask(p -> Down.drop(p, false)), "a player goes down");
		c.waitTicks(4);
		c.takeScreenshot("gear_player_falls");
		c.waitTicks(20);
		c.takeScreenshot("gear_player_lies");
		camera(CameraType.THIRD_PERSON_FRONT);
		c.takeScreenshot("gear_player_lies_seen");
		camera(CameraType.FIRST_PERSON);
		double x = ask(p -> p.getX()), z = ask(p -> p.getZ());
		in.holdKeyFor(o -> o.keyUp, 20);
		check(ask(p -> Math.hypot(p.getX() - x, p.getZ() - z)) < 0.1, "and cannot walk");
		c.waitTicks(40);
		in.holdKeyFor(o -> o.keyUp, 15);
		check(ask(p -> Math.hypot(p.getX() - x, p.getZ() - z)) > 0.5, "and can again afterwards");
		c.takeScreenshot("gear_player_up");
		fresh("tranquilizer_gun", of("tranquilizer_dart", 3), 12);
		cow(1);
		in.pressMouse(RIGHT);
		check(until(p -> any(p, EntityType.COW) instanceof LivingEntity e && Down.is(e), 20), "tranquilizer gun: a click puts a cow to sleep");
		c.waitTicks(25);
		c.takeScreenshot("gear_cow_sleeps");

		// In the hand
		fresh("tactical_crossbow", new ItemStack(Items.ARROW, 5), 3);
		c.takeScreenshot("gear_crossbow");
		in.holdMouseFor(RIGHT, 18);
		c.waitTicks(4);
		check(ask(p -> net.minecraft.world.item.CrossbowItem.isCharged(p.getMainHandItem())), "crossbow loads in under a second");
		c.takeScreenshot("gear_crossbow_loaded");
		cow(6);
		in.pressMouse(RIGHT);
		check(cowHurt(30), "and shoots");
		for (String n : new String[]{"taser", "tranquilizer_gun", "tactical_crossbow", "riot_shield", "grappling_hook", "mortar", "sniper_turret", "machine_gun_turret"}) {
			fresh(n, ItemStack.EMPTY, 0);
			c.takeScreenshot("gear_hand_" + n);
			camera(CameraType.THIRD_PERSON_FRONT);
			c.takeScreenshot("gear_body_" + n);
			camera(CameraType.FIRST_PERSON);
		}
		fresh("riot_shield", ItemStack.EMPTY, 0);
		ask(p -> {
			p.setItemSlot(EquipmentSlot.HEAD, of("combat_helmet", 1));
			p.setItemSlot(EquipmentSlot.CHEST, of("bulletproof_vest", 1));
			return 0;
		});
		camera(CameraType.THIRD_PERSON_FRONT);
		c.takeScreenshot("gear_armor");
		in.holdMouse(RIGHT);
		c.waitTicks(10);
		check(ask(LivingEntity::isBlocking), "riot shield is held up");
		c.takeScreenshot("gear_shield_up");
		in.releaseMouse(RIGHT);
		ask(p -> {
			p.setItemSlot(EquipmentSlot.HEAD, of("night_vision_goggles", 1));
			return 0;
		});
		c.waitTicks(8);
		c.takeScreenshot("gear_goggles");
		camera(CameraType.THIRD_PERSON_BACK);
		c.takeScreenshot("gear_back");
		camera(CameraType.FIRST_PERSON);
		srv.runCommand("time set midnight");
		check(until(p -> p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION), 60), "goggles come on at night");
		c.waitTicks(10);
		c.takeScreenshot("gear_goggles_night");
		srv.runCommand("time set noon");

		// Turrets
		for (String n : new String[]{"machine_gun_turret", "sniper_turret"}) {
			fresh(n, round(n.startsWith("m") ? "rifle_round" : "heavy_round"), 35);
			in.pressMouse(RIGHT);
			check(until(this::empty, 10), n + ": a click sets it up");
			c.waitTicks(8);
			c.takeScreenshot("gear_" + n);
			ask(p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, p.getInventory().getItem(9).copy());
				p.getInventory().setItem(9, ItemStack.EMPTY);
				return 0;
			});
			c.waitTicks(4);
			in.pressMouse(RIGHT);
			check(until(this::empty, 10), n + ": a click fills it");
			mob(EntityType.HUSK, 4.5, 8.5, true);
			c.waitTicks(12);
			c.takeScreenshot("gear_" + n + "_turns");
			check(until(p -> !(any(p, EntityType.HUSK) instanceof LivingEntity e) || e.getHealth() <= 0, 130), n + " kills a husk");
		}

		// What stands on the ground
		String[] all = {"mortar", "claymore", "sniper_turret", "machine_gun_turret"};
		for (String n : all) {
			fresh(n, ItemStack.EMPTY, 45);
			in.pressMouse(RIGHT);
			check(until(this::empty, 10), n + ": a click sets it down");
		}
		fresh("detonator", ItemStack.EMPTY, 28);
		ask(p -> {
			for (int i = 0; i < all.length; i++) p.level().setBlockAndUpdate(new BlockPos(i - 3, 150, i % 2), ((net.minecraft.world.item.BlockItem) Arms.ITEMS.get(all[i])).getBlock().defaultBlockState());
			return 0;
		});
		c.waitTicks(6);
		c.takeScreenshot("gear_blocks");
		fresh("c4_door_charge", ItemStack.EMPTY, 0);
		srv.runCommand("fill -3 150 -1 3 153 -1 stone_bricks");
		c.waitTicks(5);
		in.pressMouse(RIGHT);
		check(until(this::empty, 10), "door charge: a click sticks it to a wall");
		c.waitTicks(4);
		c.takeScreenshot("gear_door_charge");

		// Up and down
		fresh("grappling_hook", ItemStack.EMPTY, -40);
		srv.runCommand("fill -3 150 6 3 160 9 stone");
		c.waitTicks(10);
		in.pressMouse(RIGHT);
		c.waitTicks(9);
		c.takeScreenshot("gear_hook");
		check(until(p -> p.getY() > 154, 60), "grappling hook pulls up a wall");
	}
}
