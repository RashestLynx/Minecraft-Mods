package dev.livingseasons.test;

import dev.livingseasons.block.ModBlocks;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Weather;
import dev.livingseasons.entity.DustDevil;
import dev.livingseasons.entity.Tumbleweed;
import dev.livingseasons.world.DryWinds;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Dust devils and tumbleweeds come when and where the real ones do. */
public class DryWindsTest {
	private final List<String> wrong = new ArrayList<>();

	private void check(boolean ok, String claim, Object seen) {
		System.out.println((ok ? "[claim ok]   " : "[claim FAIL] ") + claim + "  (" + seen + ")");
		if (!ok) wrong.add(claim);
	}

	private void done(GameTestHelper helper) {
		if (wrong.isEmpty()) helper.succeed();
		else helper.fail(Component.literal(String.join(", ", wrong)));
	}

	private static SeasonClock at(double year, boolean sandstorm, float cover) {
		return new SeasonClock(year, 0, 1, 0, false, false, 0, false, 0, false, false, sandstorm, 0, cover, 0);
	}

	@GameTest
	public void theirTimes(GameTestHelper helper) {
		SeasonClock july = at(1.5, false, 0), november = at(2.8, false, 0), may = at(0.8, false, 0), january = at(3.5, false, 0);
		double noon = Weather.dustDevils(july, 7000, 0.3, 0);
		check(noon > 0.9, "dust devils: early on a summer afternoon", noon);
		check(Weather.dustDevils(july, 2000, 0.3, 0) == 0 && Weather.dustDevils(july, 11500, 0.3, 0) == 0 && Weather.dustDevils(july, 18000, 0.3, 0) == 0, "not in the morning, the evening or at night", "");
		check(Weather.dustDevils(july, 7000, 0.7, 0) == 0, "not in a strong wind", "");
		check(Weather.dustDevils(july, 7000, 0.3, 0.2) == 0 && Weather.dustDevils(at(1.5, true, 0), 7000, 0.3, 0) == 0 && Weather.dustDevils(at(1.5, false, 0.5F), 7000, 0.3, 0) == 0, "not in rain, a sandstorm or under clouds", "");
		check(Weather.dustDevils(january, 7000, 0.3, 0) < 0.1 * noon, "hardly any in winter", Weather.dustDevils(january, 7000, 0.3, 0));
		check(Weather.tumbleweeds(november, 0.6, 0) > 5 * Weather.tumbleweeds(may, 0.6, 0) && Weather.tumbleweeds(may, 0.6, 0) > 0, "tumbleweeds: most in fall, few in spring", Weather.tumbleweeds(november, 0.6, 0));
		check(Weather.tumbleweeds(november, 0.3, 0) == 0 && Weather.tumbleweeds(november, 0.6, 1) == 0, "none without wind, none in the rain", "");
		done(helper);
	}

	/** A field of something at this height, with nothing over it. */
	private static BlockPos field(ServerLevel level, int x, int z, BlockState of) {
		BlockPos o = new BlockPos(x, 220, z);
		for (int cx = -2; cx <= 2; cx++) for (int cz = -2; cz <= 2; cz++) level.getChunk((x >> 4) + cx, (z >> 4) + cz);
		for (int dx = -12; dx <= 12; dx++) for (int dz = -12; dz <= 12; dz++) level.setBlock(o.offset(dx, 0, dz), of, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		return o;
	}

	@GameTest
	public void theirGround(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos sand = field(level, 9000, 9000, Blocks.SAND.defaultBlockState()), grass = field(level, 9100, 9000, Blocks.GRASS_BLOCK.defaultBlockState());
		check(DryWinds.hotbed(level, sand.getX(), sand.getZ()) == 1, "sand is right for a dust devil", DryWinds.hotbed(level, sand.getX(), sand.getZ()));
		check(DryWinds.hotbed(level, grass.getX(), grass.getZ()) < 0.3, "grass is not", DryWinds.hotbed(level, grass.getX(), grass.getZ()));
		level.setBlock(sand.offset(4, 0, 4), Blocks.WATER.defaultBlockState(), 2 | 16);
		check(DryWinds.hotbed(level, sand.getX(), sand.getZ()) == 0, "nor is a shore", "");
		level.setBlock(sand.offset(4, 0, 4), ModBlocks.DUNE_SAND.defaultBlockState(), 2 | 16);
		for (int y = 1; y < 5; y++) level.setBlock(sand.offset(-4, y, 0), Blocks.STONE.defaultBlockState(), 2 | 16);
		check(DryWinds.hotbed(level, sand.getX(), sand.getZ()) == 0, "nor beside a wall", "");
		done(helper);
	}

	@GameTest
	public void whatHappensToThem(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos o = field(level, 9200, 9000, Blocks.SAND.defaultBlockState());
		Tumbleweed t = DryWinds.let(level, o.getX(), o.getY() + 1, o.getZ());
		check(t != null && t.size() >= 0.55 && t.size() <= 1.15 && Math.abs(t.getBbWidth() - t.size()) < 0.01, "a tumbleweed is as big as it looks", t == null ? null : t.size());
		check(!t.hurtServer(level, level.damageSources().cactus(), 1) && !t.isRemoved(), "a cactus does nothing to it", "");
		t.hurtServer(level, level.damageSources().inFire(), 1);
		check(t.isOnFire() && !t.isRemoved(), "it catches fire", "");
		t.hurtServer(level, level.damageSources().mobAttack(net.minecraft.world.entity.EntityType.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT)), 1);
		check(t.isRemoved(), "it falls apart when hit", "");
		DustDevil d = DryWinds.spin(level, o.getX(), o.getZ(), true);
		check(d != null && !d.hurtServer(level, level.damageSources().generic(), 5) && DustDevil.lift(level, new Vec3(o.getX(), o.getY() + 6, o.getZ())) == 0, "a dust devil cannot be hit, and does not carry before it stands", "");
		check(!t.shouldBeSaved() && !d.shouldBeSaved() || !d.getType().canSerialize() && !t.getType().canSerialize(), "neither is saved with the world", "");
		d.discard();
		done(helper);
	}

	/** Mostly mild ones less than three feet wide, around 45 miles an hour, and rarely a big one of 60 and more. */
	@GameTest
	public void mostAreSmall(GameTestHelper helper) {
		var random = net.minecraft.util.RandomSource.create(7);
		int big = 0, slim = 0, n = 20000;
		double mild = 0, most = 0, least = 999;
		for (int i = 0; i < n; i++) {
			double tall = DryWinds.size(random, false), mph = DustDevil.mph(tall);
			if (tall >= DustDevil.BIG) {
				big++;
				most = Math.max(most, mph);
				least = Math.min(least, mph);
				continue;
			}
			mild += mph;
			if (tall * 0.09 < 0.92) slim++;
		}
		check(Math.abs(big / (double) n - 0.06) < 0.01, "a big one is rare", big / (double) n);
		check(slim == n - big, "all others are less than three feet wide at the foot", slim + " of " + (n - big));
		check(Math.abs(mild / (n - big) - 45) < 1, "around 45 miles an hour", mild / (n - big));
		check(least >= 60 && most > 75 && most < 80, "a big one has 60 to 78", least + " to " + most);
		done(helper);
	}

	@GameTest(maxTicks = 200)
	public void onlyABigOneTugs(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos a = field(level, 9400, 9000, Blocks.TERRACOTTA.defaultBlockState()), b = field(level, 9400, 9100, Blocks.TERRACOTTA.defaultBlockState());
		for (BlockPos o : java.util.List.of(a, b)) for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			level.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
			level.getChunk((o.getX() >> 4) + x, (o.getZ() >> 4) + z);
		}
		var pigs = new java.util.ArrayList<net.minecraft.world.entity.animal.pig.Pig>();
		var devils = new java.util.ArrayList<DustDevil>();
		for (BlockPos o : java.util.List.of(a, b)) {
			var pig = net.minecraft.world.entity.EntityType.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
			pig.removeFreeWill();
			pig.snapTo(o.getX() + 1.5, o.getY() + 1, o.getZ() + 0.5);
			level.addFreshEntity(pig);
			pigs.add(pig);
			devils.add(DryWinds.spin(level, o.getX(), o.getZ(), true).form(o == a ? 36 : 6, true));
		}
		double[] far = {0, 0};
		var was = new Vec3[]{pigs.get(0).position(), pigs.get(1).position()};
		// Once they stand, a pig next to each.
		helper.runAfterDelay(70, () -> {
			for (int i = 0; i < 2; i++) {
				DustDevil d = devils.get(i);
				pigs.get(i).snapTo(d.getX() + 1, d.getY(), d.getZ());
				was[i] = pigs.get(i).position();
			}
		});
		helper.onEachTick(() -> { if (helper.getTick() > 71) for (int i = 0; i < 2; i++) far[i] = Math.max(far[i], pigs.get(i).position().distanceTo(was[i])); });
		helper.runAfterDelay(110, () -> {
			check(far[0] > 0.4 && pigs.get(0).getHealth() == pigs.get(0).getMaxHealth(), "a big one pushes a pig about and does not hurt it", far[0]);
			check(far[1] < 0.1, "a small one does not", far[1]);
			pigs.forEach(net.minecraft.world.entity.Entity::discard);
			devils.forEach(net.minecraft.world.entity.Entity::discard);
			done(helper);
		});
	}
}
