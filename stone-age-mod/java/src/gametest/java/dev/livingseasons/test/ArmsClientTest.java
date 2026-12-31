package dev.livingseasons.test;

import dev.livingseasons.arms.Arms;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Plays with everything in a real game window, with the mouse, the way a player does. Run by ./gradlew runClientGameTest. */
public class ArmsClientTest implements FabricClientGameTest {
	private static final int LEFT = 0, RIGHT = 1;
	private final List<String> wrong = new ArrayList<>();
	private ClientGameTestContext c;
	private TestServerContext srv;

	private void check(boolean ok, String claim) {
		System.out.println((ok ? "[click ok]   " : "[click FAIL] ") + claim);
		if (!ok) wrong.add(claim);
	}

	private <T> T ask(Function<ServerPlayer, T> f) {
		return srv.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private boolean until(Function<ServerPlayer, Boolean> f, int ticks) {
		for (int i = 0; i < ticks; i++) {
			if (ask(f)) return true;
			c.waitTick();
		}
		return false;
	}

	/** A clean floor with nobody on it, a thing in the hand and one in the pocket. */
	private void fresh(String hand, ItemStack pocket, double pitch) {
		ask(p -> {
			ServerLevel l = p.level();
			for (Entity e : l.getEntities((Entity) null, new AABB(-60, 100, -60, 60, 250, 60), e -> e != p)) e.discard();
			for (BlockPos q : BlockPos.betweenClosed(-8, 146, -8, 8, 158, 16)) l.setBlock(q, (q.getY() < 150 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_ALL);
			p.getInventory().clearContent();
			p.removeAllEffects();
			p.setHealth(20);
			ItemStack s = new ItemStack(Arms.ITEMS.get(hand));
			p.getCooldowns().removeCooldown(BuiltInRegistries.ITEM.getKey(s.getItem()));
			p.setItemInHand(InteractionHand.MAIN_HAND, s);
			p.getInventory().setItem(9, pocket);
			return 0;
		});
		srv.runCommand("tp @a 0.5 150 -3.5 0 " + pitch);
		c.waitTicks(22);
	}

	private void cow(double z) {
		ask(p -> {
			LivingEntity e = EntityType.COW.create(p.level(), EntitySpawnReason.COMMAND);
			e.snapTo(0.5, 150, z);
			((net.minecraft.world.entity.Mob) e).setNoAi(true);
			return p.level().addFreshEntity(e);
		});
		c.waitTicks(3);
	}

	private boolean cowHurt(int ticks) {
		return until(p -> p.level().getEntities(EntityType.COW, new AABB(-60, 100, -60, 60, 250, 60), e -> true).stream().allMatch(e -> e.getHealth() < 10), ticks);
	}

	private boolean empty(ServerPlayer p) {
		return p.getMainHandItem().isEmpty();
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		c = context;
		try (var w = c.worldBuilder().create()) {
			srv = w.getServer();
			srv.runCommand("gamemode survival @a");
			srv.runCommand("gamerule spawn_mobs false");
			srv.runCommand("difficulty easy");
			var in = c.getInput();

			for (String n : new String[]{"dynamite", "hand_grenade", "fire_bottle", "sticky_bomb", "smoke_grenade", "flashbang"}) {
				fresh(n, ItemStack.EMPTY, 0);
				boolean hurts = !n.equals("smoke_grenade") && !n.equals("flashbang");
				cow(n.equals("hand_grenade") ? 5 : 6);
				in.pressMouse(RIGHT);
				check(until(this::empty, 10), n + ": a click throws it");
				if (hurts) check(cowHurt(130), n + " hurts a cow");
				else c.waitTicks(90);
				c.takeScreenshot("click_" + n);
			}
			fresh("throwing_knife", ItemStack.EMPTY, 6);
			cow(3);
			in.pressMouse(RIGHT);
			check(cowHurt(40), "throwing knife hurts a cow");

			fresh("rocket_launcher", new ItemStack(Arms.ITEMS.get("launcher_rocket")), 3);
			cow(12);
			in.pressMouse(RIGHT);
			check(cowHurt(60) && ask(p -> p.getInventory().getItem(9).isEmpty()), "rocket launcher hits and uses its rocket");
			fresh("grenade_launcher", new ItemStack(Arms.ITEMS.get("hand_grenade")), 3);
			cow(9);
			in.pressMouse(RIGHT);
			check(cowHurt(60) && ask(p -> p.getInventory().getItem(9).isEmpty()), "grenade launcher hits and uses its grenade");
			fresh("flamethrower", new ItemStack(Items.BLAZE_POWDER, 9), 5);
			cow(1);
			in.holdMouseFor(RIGHT, 40);
			int powder = ask(p -> p.getInventory().getItem(9).getCount());
			check(cowHurt(1) && powder < 9, "flamethrower burns while held, powder left " + powder);
			c.waitTicks(50);
			check(ask(p -> p.getInventory().getItem(9).getCount()) == powder, "and stops when let go");
			fresh("compound_bow", new ItemStack(Items.ARROW, 5), 3);
			cow(9);
			in.holdMouseFor(RIGHT, 25);
			check(cowHurt(40) && ask(p -> p.getInventory().getItem(9).getCount()) == 4, "compound bow draws and hits");

			for (String n : new String[]{"combat_knife", "machete", "katana", "battle_axe", "war_hammer", "spiked_bat", "chainsaw"}) {
				fresh(n, ItemStack.EMPTY, 15);
				cow(-1.5);
				in.pressMouse(LEFT);
				check(cowHurt(10), n + ": a click hits");
			}
			fresh("chainsaw", ItemStack.EMPTY, 20);
			ask(p -> {
				for (int y = 0; y < 6; y++) p.level().setBlockAndUpdate(new BlockPos(0, 150 + y, -1), Blocks.OAK_LOG.defaultBlockState());
				for (int x = -1; x <= 1; x++) for (int z = -2; z <= 0; z++) if (x != 0 || z != -1) p.level().setBlockAndUpdate(new BlockPos(x, 154, z), Blocks.OAK_LEAVES.defaultBlockState());
				return 0;
			});
			c.waitTicks(3);
			in.holdMouseFor(LEFT, 60);
			check(until(p -> p.level().getBlockState(new BlockPos(0, 155, -1)).isAir(), 20), "chainsaw fells a tree");

			for (String n : new String[]{"book_bag", "big_book_bag", "hiking_backpack", "army_backpack"}) {
				fresh(n, new ItemStack(Items.DIAMOND, 3), 0);
				in.pressMouse(RIGHT);
				c.waitTicks(6);
				check(c.computeOnClient(m -> m.screen instanceof AbstractContainerScreen<?>), n + ": a click opens it");
				ask(p -> {
					p.containerMenu.getSlot(0).set(new ItemStack(Items.DIAMOND, 3));
					return 0;
				});
				c.waitTicks(3);
				c.setScreen(() -> null);
				c.runOnClient(m -> m.player.closeContainer());
				c.waitTicks(6);
				in.pressMouse(RIGHT);
				c.waitTicks(6);
				check(ask(p -> p.containerMenu.getSlot(0).getItem().is(Items.DIAMOND)), n + " kept what is in it");
				c.takeScreenshot("click_" + n);
				c.runOnClient(m -> m.player.closeContainer());
				c.waitTicks(6);
			}

			fresh("remote_bomb", ItemStack.EMPTY, 35);
			in.pressMouse(RIGHT);
			check(until(this::empty, 10), "remote bomb: a click lays it");
			srv.runCommand("tp @a 0.5 150 13.5 0 0");
			ask(p -> {
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Arms.ITEMS.get("detonator")));
				return 0;
			});
			c.waitTicks(20);
			in.pressMouse(RIGHT);
			check(until(p -> BlockPos.betweenClosedStream(-3, 149, -4, 3, 149, 2).anyMatch(q -> p.level().getBlockState(q).isAir()), 40), "the detonator sets it off");
			for (String n : new String[]{"land_mine", "mini_nuke", "neutron_bomb", "giant_nuke"}) {
				fresh(n, ItemStack.EMPTY, 35);
				in.pressMouse(RIGHT);
				check(until(this::empty, 10), n + ": a click lays it");
			}

			fresh("nuclear_missile", ItemStack.EMPTY, 0);
			srv.runCommand("fill -4 146 100 4 160 101 stone");
			c.waitTicks(40);
			in.pressMouse(RIGHT);
			check(until(this::empty, 10), "nuclear missile: a click launches it");
			c.waitTicks(30);
			c.takeScreenshot("click_missile");
			check(until(p -> p.level().getBlockState(new BlockPos(0, 150, 100)).isAir(), 300), "and it lands where it was aimed");
			c.waitTicks(20);
			c.takeScreenshot("click_missile_landed");
		}
		if (!wrong.isEmpty()) throw new AssertionError("Clicks that did not work: " + wrong);
		System.out.println("[click] everything works");
	}
}
