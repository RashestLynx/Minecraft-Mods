package dev.livingseasons.test;

import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Thermometer;
import dev.livingseasons.world.Smoke;
import dev.livingseasons.world.Thermals;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Smoke finds its way out, hot air carries, and the thermometer agrees with the ice. */
public class AirTest {
	private final List<String> wrong = new ArrayList<>();

	private void check(boolean ok, String claim, Object seen) {
		System.out.println((ok ? "[claim ok]   " : "[claim FAIL] ") + claim + "  (" + seen + ")");
		if (!ok) wrong.add(claim);
	}

	private void done(GameTestHelper helper) {
		if (wrong.isEmpty()) helper.succeed();
		else helper.fail(Component.literal(String.join(", ", wrong)));
	}

	@GameTest
	public void smokeNeedsAWayOut(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos o = new BlockPos(7000, 100, 7000);
		for (int cx = -2; cx <= 2; cx++) for (int cz = -2; cz <= 2; cz++) level.getChunk((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz);
		java.util.function.BiConsumer<BlockPos, BlockState> put = (p, s) -> level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		// 7 x 7 inside, 4 high, with a window.
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = -1; y <= 4; y++) {
			boolean shell = Math.abs(x) == 4 || Math.abs(z) == 4 || y == -1 || y == 4;
			put.accept(o.offset(x, y, z), shell ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
		}
		put.accept(o.offset(4, 2, 0), Blocks.GLASS_PANE.defaultBlockState());
		put.accept(o, Blocks.CAMPFIRE.defaultBlockState());
		for (int h = 0; h < 2; h++) put.accept(o.offset(0, h, 4), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, h == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
		var shut = Smoke.room(level, o);
		check(shut != null && shut.floor() == o.getY() && shut.size() == 49 * 3, "a closed room fills down to the fire", shut == null ? null : shut.floor() + ", " + shut.size());
		check(shut != null && shut.bottom(0) == o.getY() + 4 && shut.bottom(49 * 1.5) == o.getY() + 2.5 && shut.bottom(9999) == o.getY() + 1, "from the ceiling down", shut == null ? null : shut.bottom(73.5));
		for (int h = 0; h < 2; h++) put.accept(o.offset(0, h, 4), level.getBlockState(o.offset(0, h, 4)).setValue(BlockStateProperties.OPEN, true));
		var door = Smoke.room(level, o);
		check(door != null && door.floor() == o.getY() + 1 && door.size() == 49 * 2, "an open door clears it to the top of the doorway", door == null ? null : door.floor() + ", " + door.size());
		for (int h = 0; h < 2; h++) put.accept(o.offset(0, h, 4), level.getBlockState(o.offset(0, h, 4)).setValue(BlockStateProperties.OPEN, false));
		put.accept(o.offset(2, 4, 2), Blocks.AIR.defaultBlockState());
		check(Smoke.room(level, o) == null, "a hole anywhere in the roof clears it", "");
		for (int y = 5; y < 8; y++) for (int x = 1; x <= 3; x++) for (int z = 1; z <= 3; z++) if (x != 2 || z != 2) put.accept(o.offset(x, y, z), Blocks.BRICKS.defaultBlockState());
		check(Smoke.room(level, o) == null, "so does a chimney", "");
		put.accept(o.offset(2, 8, 2), Blocks.BRICK_SLAB.defaultBlockState());
		check(Smoke.room(level, o) != null, "unless it is covered", "");
		put.accept(o.offset(2, 4, 2), Blocks.OAK_PLANKS.defaultBlockState());
		put.accept(o.offset(4, 3, 0), Blocks.AIR.defaultBlockState());
		check(Smoke.room(level, o) == null, "or a hole high up in the wall", "");
		put.accept(o.offset(0, 0, 12), Blocks.CAMPFIRE.defaultBlockState());
		check(Smoke.room(level, o.offset(0, 0, 12)) == null, "none in the open", "");
		done(helper);
	}

	@GameTest
	public void hotAirRises(GameTestHelper helper) {
		var level = helper.getLevel();
		BlockPos o = new BlockPos(7400, 100, 7400);
		for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) level.getChunk((o.getX() >> 4) + cx, (o.getZ() >> 4) + cz);
		for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) level.setBlock(o.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 2);
		Vec3 over = o.getCenter().add(0, 20, 0);
		check(Thermals.lift(level, over) == 0, "nothing over cold stone", "");
		level.setBlock(o.above(), Blocks.CAMPFIRE.defaultBlockState(), 2);
		double one = Thermals.lift(level, over);
		check(one > 0.3 && one < 0.5, "some over a campfire", one);
		level.setBlock(o.above(), Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false), 2);
		check(Thermals.lift(level, over) == 0, "none once it is out", "");
		level.setBlock(o.above(), Blocks.AIR.defaultBlockState(), 2);
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setBlock(o.offset(x, 0, z), Blocks.LAVA.defaultBlockState(), 2 | 16);
		double lava = Thermals.lift(level, over);
		check(lava == 1 && Thermals.lift(level, o.getCenter().add(0, 70, 0)) == 0 && Thermals.lift(level, over.add(8, 0, 0)) == 0, "a lot over lava, but not too high up or beside it", lava);
		Vec3 v = new Vec3(0.5, -0.2, 0);
		for (int i = 0; i < 40; i++) v = Thermals.carry(v.add(0, -0.02, 0), lava);
		check(v.y > 0.6 && v.y <= 0.75 && v.x == 0.5, "it carries you up", v);
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setBlock(o.offset(x, 5, z), Blocks.GLASS.defaultBlockState(), 2);
		check(Thermals.lift(level, over) == 0, "a roof stops it", "");
		done(helper);
	}

	@GameTest
	public void thermometerAgreesWithTheIce(GameTestHelper helper) {
		String bad = "";
		double low = 99, high = -99;
		for (double year = 0; year < 4; year += 0.01) for (int y : new int[]{62, 100, 180}) for (long t = 0; t < 24000; t += 2000) for (int rain = 0; rain < 2; rain++) {
			var clock = new SeasonClock(year, 0, 1, 0, false);
			double d = Thermometer.outside(clock, y, false, t, rain);
			if (clock.freezing(y) != d < 0) bad += year + "@" + y + " ";
			if (y == 62) {
				low = Math.min(low, d);
				high = Math.max(high, d);
			}
		}
		check(bad.isEmpty(), "below zero just when it freezes", bad);
		check(low < -10 && low > -25 && high > 24 && high < 35, "believable numbers", low + " to " + high);
		check(new SeasonClock(0, 0, 1, 0, false).dayOfSeason() == 1 && new SeasonClock(1.02, 0, 1, 0, false).dayOfSeason() < 3 && new SeasonClock(3.999, 0, 1, 0, false).dayOfSeason() == 90, "days of a season", new SeasonClock(3.999, 0, 1, 0, false).dayOfSeason());
		done(helper);
	}
}
