package dev.flintfall;

import dev.livingseasons.core.SeasonClock;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Fruit in every tree, banana trees, berry bushes and vegetables. */
public class GardenTest {
    private static void ok(GameTestHelper h, boolean b, String claim) { if (!b) h.fail(Component.literal("not true: " + claim)); }
    private static final BlockPos A = new BlockPos(3, 6, 3);
    private static int lies(GameTestHelper h, Item i) { return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(A)).inflate(9), e -> e.getItem().is(i)).stream().mapToInt(e -> e.getItem().getCount()).sum(); }
    private static BlockState hang(String f, int age) { return WildFruit.FRUIT.get(f).get().defaultBlockState().setValue(WildFruit.Hanging.AGE, age); }

    @GameTest public void fruitFollowsTheYear(GameTestHelper h) {
        ServerLevel l = h.getLevel(); BlockPos p = h.absolutePos(A); h.setBlock(A.above(), Blocks.OAK_LEAVES); h.setBlock(A, hang("apple", 0)); var b = WildFruit.FRUIT.get("apple").get(); var AGE = WildFruit.Hanging.AGE;
        b.ages(l.getBlockState(p), l, p, 1, true); h.assertBlockProperty(A, AGE, 0); b.ages(l.getBlockState(p), l, p, 3, true); h.assertBlockProperty(A, AGE, 1); b.ages(l.getBlockState(p), l, p, 4, false); h.assertBlockProperty(A, AGE, 1); b.ages(l.getBlockState(p), l, p, 5, true); h.assertBlockProperty(A, AGE, 2);
        var pl = h.makeMockPlayer(GameType.SURVIVAL); var hit = new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false); l.getBlockState(p).useWithoutItem(l, pl, hit);
        int n = pl.getInventory().countItem(Items.APPLE); ok(h, n == 1 || n == 2, "a click picks an apple: " + n); h.assertBlockProperty(A, AGE, 0); l.getBlockState(p).useWithoutItem(l, pl, hit); ok(h, pl.getInventory().countItem(Items.APPLE) == n, "nothing to pick until it has grown again");
        b.ages(l.getBlockState(p), l, p, 6, true); h.assertBlockProperty(A, AGE, 1); h.setBlock(A, hang("apple", 2)); b.ages(l.getBlockState(p), l, p, 9, false); h.assertBlockPresent(Blocks.AIR, A); ok(h, lies(h, Items.APPLE) > 0, "winter drops it"); h.succeed();
    }
    @GameTest(skyAccess = true) public void everyTreeHasItsFruit(GameTestHelper h) {
        ServerLevel l = h.getLevel(); BlockPos o = h.absolutePos(new BlockPos(0, 6, 0)), at = null;
        for (int x = 0; x < 8 && at == null; x++) for (int z = 0; z < 8 && at == null; z++) if (WildFruit.spot(o.getX() + x, o.getZ() + z, "pine_nuts")) at = o.offset(x, 0, z);
        ok(h, at != null, "one spot in eight by eight");
        Map<Block, String> all = Map.of(Blocks.OAK_LEAVES, "apple", Blocks.BIRCH_LEAVES, "pear", Blocks.SPRUCE_LEAVES, "pine_nuts", Blocks.JUNGLE_LEAVES, "mango", Blocks.ACACIA_LEAVES, "orange", Blocks.DARK_OAK_LEAVES, "plum", Blocks.MANGROVE_LEAVES, "lime", Blocks.CHERRY_LEAVES, "cherry", Blocks.PALE_OAK_LEAVES, "fig", Blocks.AZALEA_LEAVES, "peach");
        int m = WildFruit.month(l, at); ok(h, m >= 1 && m <= 7 || l.dimension() != net.minecraft.world.level.Level.OVERWORLD, "tests run while fruit grows: month " + m);
        for (var e : all.entrySet()) {
            l.setBlock(at.above(), e.getKey().defaultBlockState(), 2); l.setBlock(at, Blocks.AIR.defaultBlockState(), 2); WildFruit.sprout(l, at.getX(), at.getZ());
            ok(h, l.getBlockState(at).is(WildFruit.FRUIT.get(e.getValue()).get()), e.getKey() + " bears " + e.getValue() + ": " + l.getBlockState(at)); l.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        }
        l.setBlock(at.above(), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2); ok(h, !WildFruit.sprout(l, at.getX(), at.getZ()), "none under leaves that somebody put there"); h.succeed();
    }
    @GameTest(skyAccess = true) public void wildPlantsKeepToTheirBiomes(GameTestHelper h) {
        ServerLevel l = h.getLevel(); BlockPos p = h.absolutePos(new BlockPos(3, 2, 3));
        ok(h, WildFruit.wildIn("sparse_jungle").equals(List.of("banana")) && WildFruit.wildIn("desert").isEmpty() && WildFruit.wildIn("deep_ocean").isEmpty() && WildFruit.wildIn("snowy_taiga").contains("gooseberries") && WildFruit.wildIn("cherry_grove").contains("raspberries") && WildFruit.wildIn("sunflower_plains").contains("corn"), "each biome has its own");
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
        ok(h, !WildFruit.plant(l, p, .1, 0, "desert"), "nothing in a desert"); ok(h, WildFruit.plant(l, p, .1, 0, "savanna") && l.getBlockState(p).is(Homeware.PLANTS.get("wild_bell_pepper").get()), "peppers in a savanna: " + l.getBlockState(p));
        ok(h, !WildFruit.plant(l, p.east(2), .1, 0, "forest"), "not where something grows already"); for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 2, z, Blocks.AIR);
        ok(h, WildFruit.plant(l, p, .1, 0, "forest") && l.getBlockState(p).is(Homeware.PLANTS.get("raspberries").get()), "raspberries in a forest"); for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 2, z, Blocks.AIR);
        ok(h, WildFruit.plant(l, p, .3, 0, "jungle") && l.getBlockState(p).is(WildFruit.STEM.get()), "a banana tree in a jungle"); h.succeed();
    }
    @GameTest public void fruitDropsWithItsLeaves(GameTestHelper h) {
        h.setBlock(A.above(), Blocks.OAK_LEAVES); h.setBlock(A, hang("mango", 2)); h.setBlock(A.above(), Blocks.AIR);
        h.runAfterDelay(5, () -> { h.assertBlockPresent(Blocks.AIR, A); ok(h, lies(h, Flintfall.item("mango")) > 0, "a ripe mango drops"); h.succeed(); });
    }
    @GameTest public void aShootGrowsIntoABananaTree(GameTestHelper h) {
        ServerLevel l = h.getLevel(); BlockPos at = new BlockPos(3, 2, 3), p = h.absolutePos(at); h.setBlock(at.below(), Blocks.GRASS_BLOCK); h.setBlock(at, WildFruit.SHOOT.get()); var s = WildFruit.SHOOT.get();
        s.grow(l.getBlockState(p), l, p); h.assertBlockProperty(at, WildFruit.Shoot.AGE, 1); s.grow(l.getBlockState(p), l, p); h.assertBlockPresent(WildFruit.STEM.get(), at);
        int t = 0; while (l.getBlockState(p.above(t)).is(WildFruit.STEM.get())) t++; BlockPos top = p.above(t); ok(h, (t == 3 || t == 4) && l.getBlockState(top).is(WildFruit.CROWN.get()), "three or four high with a crown: " + t);
        int fronds = 0, bunches = 0; for (Direction d : Direction.Plane.HORIZONTAL) { if (l.getBlockState(top.relative(d)).is(WildFruit.FROND.get())) fronds++; if (l.getBlockState(top.relative(d).below()).is(WildFruit.FRUIT.get("banana").get())) bunches++; }
        ok(h, fronds == 4 && bunches > 0, "leaves and bananas: " + fronds + " " + bunches); h.setBlock(at, Blocks.AIR);
        h.runAfterDelay(15, () -> { int left = 0; for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, 0, -1), p.offset(1, 5, 1))) if (!l.getBlockState(q).isAir()) left++; ok(h, left == 0 && lies(h, Flintfall.item("banana_shoot")) > 0, "cut below, all of it comes down with a shoot: " + left); h.succeed(); });
    }
    @GameTest public void everythingHasAPictureAWordAndSeeds(GameTestHelper h) {
        for (String v : List.of("tomato", "corn", "cucumber", "bell_pepper", "eggplant", "lettuce")) {
            h.setBlock(new BlockPos(1, 1, 1), Blocks.FARMLAND); var c = (CropBlock) Homeware.PLANTS.get(v).get(); h.setBlock(new BlockPos(1, 2, 1), c.getStateForAge(7));
            var got = Block.getDrops(c.getStateForAge(7), h.getLevel(), h.absolutePos(new BlockPos(1, 2, 1)), null).stream().map(ItemStack::getItem).toList(); ok(h, got.contains(Flintfall.item(v)) && got.contains(Flintfall.item(v + "_seeds")), v + " gives " + got);
        }
        for (String b : List.of("strawberries", "raspberries", "blackberries", "gooseberries")) ok(h, Homeware.isBerry(new ItemStack(Flintfall.item(b))) && Flintfall.item(b).components().has(net.minecraft.core.component.DataComponents.FOOD), b);
        for (String f : List.of("orange", "mango", "lime", "banana")) ok(h, new ItemStack(Flintfall.item(f)).is(Orchard.FRUIT), f + " goes into pies and juice"); h.succeed();
    }
}
