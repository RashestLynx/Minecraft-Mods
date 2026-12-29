package dev.livingseasons.test;

import dev.livingseasons.beast.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

/** Pictures of tame animals and what they wear, a ride on a mammoth through a tree, and a torch in the left hand. */
public class TamingClientTest implements FabricClientGameTest {
	private static <T extends Companion> T put(ServerLevel l, EntityType<T> type, ServerPlayer owner, double x, double z, float turn) {
		T c = type.create(l, EntitySpawnReason.COMMAND);
		c.snapTo(x, 200, z, turn, 0);
		c.setYBodyRot(turn);
		c.setYHeadRot(turn);
		if (owner != null) c.tame(owner);
		c.setPersistenceRequired();
		l.addFreshEntity(c);
		return c;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.renderDistance().set(6));
		try (TestSingleplayerContext w = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("metals")).create()) {
			context.getInput().resizeWindow(1280, 720);
			context.waitTicks(40);
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.setGameMode(GameType.CREATIVE);
				BlockPos o = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
				l.setDayTime(6000);
				l.setWeatherParameters(12000, 0, false, false);
				for (int x = -14; x <= 14; x++) for (int z = -8; z <= 34; z++) l.setBlockAndUpdate(o.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState());
				p.teleportTo(l, o.getX() + 0.5, 200, o.getZ() - 3, Set.of(), 0, 8, true);
				put(l, Beasts.DIRE_WOLF, p, o.getX() + 5, o.getZ() + 2, 200).order(true);
				put(l, Beasts.DIRE_WOLF, p, o.getX() + 2.6, o.getZ() + 2, 200).setNoAi(true);
				DireWolf pup = put(l, Beasts.DIRE_WOLF, p, o.getX() + 0.8, o.getZ() + 1.5, 200);
				pup.young();
				pup.setNoAi(true);
				DireWolf caught = put(l, Beasts.DIRE_WOLF, null, o.getX() - 1, o.getZ() + 1.5, 200);
				caught.setNoAi(true);
				caught.addEffect(new MobEffectInstance(Bola.TANGLED, 4000));
				Mammoth m = put(l, Beasts.MAMMOTH, p, o.getX() - 4, o.getZ() + 5, 235);
				m.setNoAi(true);
				m.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				m.getItemBySlot(EquipmentSlot.SADDLE);
				ItemStack chest = new ItemStack(Items.CHEST);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, chest);
				m.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND);
				p.getInventory().clearContent();
				p.getInventory().setItem(0, new ItemStack(Items.TORCH, 5));
				p.getInventory().setItem(1, new ItemStack(Bola.ITEM, 4));
				p.getInventory().setSelectedSlot(0);
			});
			context.waitTicks(160);
			context.runOnClient(mc -> mc.options.hideGui = true);
			context.waitTicks(3);
			context.takeScreenshot("taming-all");
			context.runOnClient(mc -> mc.options.hideGui = false);
			// The torch goes to the left hand, and the right one is free for something else.
			context.getInput().pressKey(o -> o.keySwapOffhand);
			context.waitTicks(5);
			context.getInput().pressKey(o -> o.keyHotbarSlots[1]);
			context.waitTicks(15);
			context.runOnClient(mc -> {
				if (!mc.player.getOffhandItem().is(Items.TORCH) || !mc.player.getMainHandItem().is(Bola.ITEM)) throw new AssertionError("no torch in the left hand: " + mc.player.getOffhandItem() + ", " + mc.player.getMainHandItem());
			});
			context.takeScreenshot("torch-left");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				l.setDayTime(18000);
				if (l.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p.blockPosition()) < 10) throw new AssertionError("the torch in the left hand gives no light");
			});
			context.getInput().pressMouse(1);
			context.waitTicks(4);
			context.takeScreenshot("bola-night");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				l.setDayTime(6000);
				l.getEntitiesOfClass(Companion.class, p.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
				p.setGameMode(GameType.SURVIVAL);
				BlockPos o = p.blockPosition();
				for (int y = 0; y < 5; y++) l.setBlockAndUpdate(o.offset(0, y, 16), Blocks.OAK_LOG.defaultBlockState());
				Mammoth m = put(l, Beasts.MAMMOTH, p, o.getX() + 0.5, o.getZ() + 3, 0);
				m.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				p.startRiding(m, true, true);
				for (int i = 0; i < Mammoth.THROWS; i++) {
					m.buck(p, l);
					p.startRiding(m, true, true);
				}
				m.buck(p, l);
				p.setHealth(20);
			});
			context.waitTicks(20);
			context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
			double from = context.computeOnClient(mc -> mc.player.getZ());
			context.getInput().holdKeyFor(o -> o.keyUp, 40);
			context.waitTicks(5);
			context.takeScreenshot("mammoth-ride");
			double to = context.computeOnClient(mc -> mc.player.getZ());
			if (to - from < 4) throw new AssertionError("the mammoth does not go where it is steered: " + (to - from));
			context.getInput().holdKeyFor(o -> o.keyUp, 60);
			context.getInput().holdKeyFor(o -> o.keyJump, 4);
			context.waitTicks(20);
			context.takeScreenshot("mammoth-tree");
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				BlockPos.betweenClosedStream(p.blockPosition().offset(-8, -4, -8), p.blockPosition().offset(8, 6, 16)).filter(b -> l.getBlockState(b).is(Blocks.OAK_LOG)).findAny().ifPresent(b -> {
					throw new AssertionError("the tree still stands at " + b + ", rider at " + p.position());
				});
			});
			// Clothes of fur, side by side.
			w.getServer().runOnServer(server -> {
				ServerLevel l = server.overworld();
				ServerPlayer p = l.players().getFirst();
				p.stopRiding();
				l.getEntitiesOfClass(Companion.class, p.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
				p.setGameMode(GameType.CREATIVE);
				p.teleportTo(l, p.getBlockX() + 0.5, 200, p.getBlockZ() - 10, Set.of(), 0, 12, true);
				String[] kinds = {"mammoth_wool", "bear_fur", "wolf_fur"}, pieces = {"helmet", "chestplate", "leggings", "boots"};
				EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
				for (int k = 0; k < 6; k++) {
					var s = EntityType.ARMOR_STAND.create(l, EntitySpawnReason.COMMAND);
					s.snapTo(p.getX() + (k % 3 - 1) * 1.5 + (k < 3 ? 0 : 0.75), 200, p.getZ() + (k < 3 ? 3 : 5), k < 3 ? 180 : 20, 0);
					s.setShowArms(true);
					for (int i = 0; i < 4; i++) s.setItemSlot(slots[i], new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(dev.livingseasons.LivingSeasons.id(kinds[k % 3] + "_" + pieces[i]))));
					l.addFreshEntity(s);
				}
			});
			context.runOnClient(mc -> {
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				mc.options.hideGui = true;
			});
			context.waitTicks(30);
			context.takeScreenshot("fur-clothes");
			context.runOnClient(mc -> mc.options.hideGui = false);
		}
	}
}
