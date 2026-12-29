package dev.livingseasons.test;

import dev.livingseasons.block.ModBlocks;
import dev.livingseasons.block.ThermometerBlock;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;

/** The thermometer on the wall. */
public class ThermometerTest {
	private static void check(GameTestHelper h, boolean ok, String claim) {
		if (!ok) h.fail(Component.literal("not true: " + claim));
	}

	@GameTest(maxTicks = 200)
	public void aFireDrivesItUpAndItNeedsItsWall(GameTestHelper h) {
		BlockPos wall = new BlockPos(4, 2, 4), at = wall.north();
		h.setBlock(wall, Blocks.STONE);
		h.setBlock(at, ModBlocks.THERMOMETER.defaultBlockState().setValue(ThermometerBlock.FACING, Direction.NORTH));
		double before = ThermometerBlock.measure(h.getLevel(), h.absolutePos(at));
		h.runAfterDelay(50, () -> {
			int low = h.getBlockState(at).getValue(ThermometerBlock.HEAT);
			check(h, low == Math.clamp(Math.round((ThermometerBlock.measure(h.getLevel(), h.absolutePos(at)) + 20) / 5), 0, 12), "it shows how warm it is: " + low);
			h.setBlock(at.north(2), Blocks.CAMPFIRE);
			double after = ThermometerBlock.measure(h.getLevel(), h.absolutePos(at));
			check(h, after > before + 5, "a fire warms the air: " + before + " to " + after);
			h.runAfterDelay(60, () -> {
				check(h, h.getBlockState(at).getValue(ThermometerBlock.HEAT) > low, "the red climbs");
				h.setBlock(wall, Blocks.AIR);
				h.runAfterDelay(3, () -> { h.assertBlockPresent(Blocks.AIR, at); h.succeed(); });
			});
		});
	}
}
