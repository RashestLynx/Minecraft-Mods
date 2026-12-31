package dev.livingseasons.test;

import dev.livingseasons.invent.*;
import dev.livingseasons.invent.Device.Kind;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What people invented. */
public class InventTest {
	private static void use(ServerPlayer p, BlockPos pos) {
		p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
	}

	private static BlockPos put(ServerLevel level, ServerPlayer p, BlockPos pos, Kind k) {
		Block b = Invent.DEVICES.get(k);
		level.setBlockAndUpdate(pos, b.defaultBlockState());
		b.setPlacedBy(level, pos, level.getBlockState(pos), p, new ItemStack(b));
		return pos;
	}

	private static int dropped(ServerLevel level, BlockPos pos, net.minecraft.world.item.Item what) {
		return level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(1.8), e -> e.getItem().is(what)).stream().mapToInt(e -> e.getItem().getCount()).sum();
	}

	@GameTest(maxTicks = 20000)
	public void inventions(GameTestHelper h) {
		ArmsTest.awake(h, () -> now(h), 5600);
	}

	private void now(GameTestHelper h) {
		ServerLevel level = h.getLevel();
		BlockPos at = ArmsTest.place(level, h, 5600);
		ArmsTest.Claims c = new ArmsTest.Claims();
		ServerPlayer p = GearTest.player(level, at, 0, 0);

		c.check(Machines.clock(0).equals("6 AM") && Machines.clock(6000).equals("12 PM") && Machines.clock(18000).equals("12 AM") && Machines.clock(9400).equals("3 PM"), "a sundial knows the hour", Machines.clock(9400));
		c.check(Invent.way(0, -5).equals("n") && Invent.way(5, 0).equals("e") && Invent.way(-4, 4).equals("sw") && Invent.way(-5, 0.1).equals("w"), "north is north", Invent.way(-4, 4));

		// Plow: a piece of field, one block of it a step higher
		for (int x = -2; x <= 2; x++) for (int z = 2; z < 8; z++) level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.DIRT.defaultBlockState());
		level.setBlockAndUpdate(at.offset(1, 0, 4), Blocks.DIRT.defaultBlockState());
		ItemStack plow = ArmsTest.give(p, Invent.PLOW, 1);
		use(p, at.offset(0, -1, 3));
		int rows = 0;
		for (int x = -2; x <= 2; x++) for (int z = 2; z < 8; z++) for (int y = -1; y <= 0; y++) if (level.getBlockState(at.offset(x, y, z)).is(Blocks.FARMLAND)) rows++;
		c.check(rows == 9 && level.getBlockState(at.offset(1, 0, 4)).is(Blocks.FARMLAND) && plow.getDamageValue() == 9 && plow.getMaxDamage() == 900, "a plow does nine at once, also up a step", rows + " " + plow.getDamageValue());

		// Power and light
		BlockPos gen = put(level, p, at.offset(4, 0, 0), Kind.GENERATOR), bulb = put(level, p, at.offset(4, 3, 8), Kind.LIGHT_BULB), pc = put(level, p, at.offset(6, 0, 0), Kind.COMPUTER);
		ItemStack coal = ArmsTest.give(p, Items.COAL, 20);
		use(p, gen);
		use(p, gen);
		c.check(coal.getCount() == 18 && Spot.at(level, gen).until() == level.getGameTime() + 2 * Machines.COAL, "coal goes into the generator", coal);
		for (int i = 0; i < 18; i++) use(p, gen);
		c.check(coal.getCount() == 4, "until it is full", coal);

		// Telegraph
		put(level, p, at.offset(-4, 0, 0), Kind.TELEGRAPH);
		put(level, p, at.offset(-4, 0, 6), Kind.TELEGRAPH);
		c.check(Spot.all(level, "telegraph").size() == 2, "telegraphs know each other", Spot.all(level, "telegraph"));
		use(p, at.offset(-4, 0, 0));
		level.destroyBlock(at.offset(-4, 0, 6), false);
		c.check(Spot.all(level, "telegraph").size() == 1, "one that is gone is forgotten", "");

		// Radio
		BlockPos radio = put(level, p, at.offset(-6, 0, 0), Kind.RADIO);
		p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		for (int i = 0; i < 5; i++) use(p, radio);
		int last = Spot.at(level, radio).count();
		use(p, radio);
		c.check(last == 5 && Spot.at(level, radio).count() == 0, "a radio has five stations and an end", last);

		// Steam engine
		BlockPos steam = put(level, p, at.offset(0, 0, -6), Kind.STEAM_ENGINE), two = put(level, p, at.offset(4, 0, -6), Kind.STEAM_ENGINE);
		p.getInventory().clearContent();
		ItemStack raw = ArmsTest.give(p, Items.RAW_IRON, 12);
		use(p, steam);
		c.check(raw.getCount() == 12, "no steam without coal", raw);
		p.getInventory().add(new ItemStack(Items.CHARCOAL, 2));
		use(p, steam);
		use(p, steam);
		c.check(raw.getCount() == 4 && p.getInventory().countItem(Items.CHARCOAL) == 1 && level.getBlockState(steam).getValue(Device.LIT), "eight go in, for one coal, and no more while it runs", raw);
		use(p, two);
		level.destroyBlock(two, false);
		c.check(dropped(level, two, Items.RAW_IRON) == 4, "what was in a broken one comes out as it was", dropped(level, two, Items.RAW_IRON));

		// Camera, looking south at a zombie; another behind a wall
		BlockPos cam = at.offset(-8, 1, 2);
		level.setBlockAndUpdate(cam.north(), Blocks.STONE.defaultBlockState());
		put(level, p, cam, Kind.SECURITY_CAMERA);
		LivingEntity z = ArmsTest.mob(level, EntityType.HUSK, at.offset(-8, 0, 8).getBottomCenter());

		ArmsTest.later(h, 45, () -> {
			c.check(level.getBlockState(bulb).getValue(Device.LIT) && level.getLightEmission(bulb) == 15 && level.getBlockState(pc).getValue(Device.LIT), "the bulb is lit and the computer on", level.getBlockState(bulb));
			String shown = String.join("|", Machines.screen(level, pc, p).stream().map(Object::toString).toList());
			c.check(shown.contains("invent.seen") && shown.contains("invent.enemies") && shown.contains("husk"), "the computer shows what the camera saw", shown.length() > 300 ? shown.substring(0, 300) : shown);
			ArmsTest.give(p, Invent.DRONE, 1);
			p.gameMode.useItem(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND);
			c.check(z.hasEffect(MobEffects.GLOWING) && p.getCooldowns().isOnCooldown(p.getMainHandItem()) && !level.getEntities(Invent.FLYING, e -> true).isEmpty(), "a drone makes them glow, and has to rest", z.getActiveEffects());
			level.destroyBlock(gen, false);
			ArmsTest.later(h, 90, () -> {
				c.check(!level.getBlockState(bulb).getValue(Device.LIT), "no light without the generator", "");
				c.check(dropped(level, steam, Items.IRON_INGOT) == 16 && !level.getBlockState(steam).getValue(Device.LIT), "eight raw iron make sixteen ingots", dropped(level, steam, Items.IRON_INGOT));
				z.discard();
				for (BlockPos q : new BlockPos[]{bulb, pc, radio, steam, cam, at.offset(-4, 0, 0)}) level.removeBlock(q, false);
				c.check(Spot.all(level, "radio").isEmpty() && Spot.all(level, "computer").isEmpty(), "nothing is left of what was taken away", "");
				p.discard();
				c.done(h);
			});
		});
	}
}
