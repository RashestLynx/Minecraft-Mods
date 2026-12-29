package dev.flintfall;

import dev.livingseasons.SeasonConfig;
import dev.livingseasons.test.ChemistryTest;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;

/** Flintfall's own tests, now for the Stone Age mod: every craft is done by hand once. */
public class FlintTest {
    static void ok(GameTestHelper h, boolean yes, String what) { h.assertTrue(yes, Component.literal(what)); }
    static void no(GameTestHelper h, boolean yes, String what) { h.assertFalse(yes, Component.literal(what)); }
    static List<ItemStack> all(ServerPlayer p) { List<ItemStack> l = new ArrayList<>(); for (int i = 0; i < p.getInventory().getContainerSize(); i++) l.add(p.getInventory().getItem(i)); return l; }
    static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = ChemistryTest.somebody(h.getLevel()); p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent();
        p.snapTo(h.absoluteVec(new Vec3(2.5, 1, 2.5))); return p;
    }
    static void hold(ServerPlayer p, ItemStack s) { p.getInventory().setSelectedSlot(0); p.setItemInHand(InteractionHand.MAIN_HAND, s); }
    static ItemStack st(String n, int c) { return new ItemStack(n.contains(":") ? BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(n)) : Flintfall.item(n), c); }
    static void use(GameTestHelper h, ServerPlayer p, BlockPos at, double x, double z, boolean sneak) {
        BlockPos a = h.absolutePos(at); p.setShiftKeyDown(sneak);
        p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(a.getX() + x, a.getY() + .1, a.getZ() + z), Direction.UP, a, false));
    }
    static void with(GameTestHelper h, ServerPlayer p, BlockPos at, String item, int n) { hold(p, st(item, n)); use(h, p, at, .5, .5, false); }
    static boolean has(ServerPlayer p, Item i) { return p.getInventory().hasAnyMatching(s -> s.is(i)); }
    static ItemStack hot(GameTestHelper h, String n, int c) { ItemStack s = st(n, c); Smithing.heat(s, h.getLevel()); return s; }
    static final BlockPos F = new BlockPos(2, 0, 2), W = F.above();

    @GameTest(maxTicks = 200)
    public void shapesEveryPattern(GameTestHelper h) {
        for (var e : Map.of("flint", "minecraft:flint", "stone", "loose_stone", "clay", "minecraft:clay_ball").entrySet()) {
            var list = Patterns.BY_MATERIAL.get(e.getKey());
            for (int i = 0; i < list.size(); i++) {
                ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE);
                hold(p, st(e.getValue(), 64)); use(h, p, F, .5, .5, true);
                h.assertBlockPresent(Flintfall.WORKPIECE.get(), W);
                for (int k = 0; k < i; k++) use(h, p, W, .5, .5, true);
                int clicks = 0;
                while (h.getBlockState(W).is(Flintfall.WORKPIECE.get()) && clicks < 2000) { use(h, p, W, (clicks % 8 + .5) / 8, (clicks / 8 % 8 + .5) / 8, false); clicks++; }
                ok(h, has(p, Flintfall.item(list.get(i).item())), "no result for " + list.get(i).item());
                System.out.println("SHAPED " + list.get(i).item() + " used " + (64 - p.getMainHandItem().getCount()) + " material");
                p.discard();
            }
        }
        h.succeed();
    }
    @GameTest(maxTicks = 2500)
    public void kilnFires(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE);
        hold(p, st("raw_crucible", 1)); use(h, p, F, .5, .5, true);
        with(h, p, W, "raw_axe_head_mold", 1); with(h, p, W, "firewood", 1); with(h, p, W, "raw_flower_pot", 1);
        with(h, p, W, "dry_grass", 9); ok(h, p.getMainHandItem().getCount() == 5, "took wrong grass");
        with(h, p, W, "minecraft:stick", 4); with(h, p, W, "minecraft:oak_log", 2);
        with(h, p, W, "minecraft:flint_and_steel", 1);
        no(h, h.getBlockState(W).getValue(ModBlocks.LIT), "lit without walls");
        for (Direction d : Direction.Plane.HORIZONTAL) h.setBlock(W.relative(d), Blocks.DIRT);
        with(h, p, W, "minecraft:flint_and_steel", 1);
        ok(h, h.getBlockState(W).getValue(ModBlocks.LIT), "did not light");
        h.succeedWhen(() -> { for (String s : List.of("crucible", "axe_head_mold", "minecraft:charcoal", "minecraft:flower_pot")) h.assertItemEntityPresent(st(s, 1).getItem(), W, 2); });
    }
    static void fire(GameTestHelper h, ServerPlayer p) {
        h.setBlock(F, Blocks.STONE); hold(p, st("dry_grass", 1)); use(h, p, F, .5, .5, true);
        with(h, p, W, "firewood", 4); with(h, p, W, "minecraft:flint_and_steel", 1);
        ok(h, h.getBlockState(W).getValue(ModBlocks.LIT), "firepit did not light");
    }
    static void cast(GameTestHelper h, int copper, int tin, String expect) {
        ServerPlayer p = player(h); fire(h, p); BlockPos m = new BlockPos(1, 1, 1), g = m.below();
        h.setBlock(g, Blocks.STONE); h.setBlock(m, Flintfall.MOLDS.get("pickaxe_head").get());
        with(h, p, W, "crucible", 1); with(h, p, W, "copper_nugget", copper);
        if (tin > 0) { hold(p, st("tin_nugget", tin)); for (int i = 0; i < tin; i++) use(h, p, W, .5, .5, false); }
        with(h, p, W, "minecraft:charcoal", 3);
        h.runAfterDelay(900, () -> {
            hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, false);
            var melt = p.getMainHandItem().get(Flintfall.MELT.get());
            ok(h, melt != null && melt.molten(), "not molten: " + melt + p.getMainHandItem());
            use(h, p, m, .5, .5, false);
            h.runAfterDelay(210, () -> { hold(p, ItemStack.EMPTY); use(h, p, m, .5, .5, false); ok(h, has(p, Flintfall.item(expect)), "no " + expect); h.succeed(); });
        });
    }
    @GameTest(maxTicks = 1300) public void castsCopper(GameTestHelper h) { cast(h, 10, 0, "copper_pickaxe_head"); }
    @GameTest(maxTicks = 1300) public void castsBronze(GameTestHelper h) { cast(h, 9, 1, "bronze_pickaxe_head"); }
    @GameTest(maxTicks = 900)
    public void cooksMeal(GameTestHelper h) {
        ServerPlayer p = player(h); fire(h, p); with(h, p, W, "cooking_pot", 1);
        with(h, p, W, "minecraft:carrot", 1); with(h, p, W, "minecraft:beef", 1);
        h.runAfterDelay(500, () -> { with(h, p, W, "clay_bowl", 1); ok(h, has(p, Flintfall.item("meal")), "no meal");
            all(p).stream().filter(s -> s.is(Flintfall.item("meal"))).forEach(s -> System.out.println("MEAL " + s.get(net.minecraft.core.component.DataComponents.FOOD))); h.succeed(); });
    }
    @GameTest(maxTicks = 100)
    public void spearHits(GameTestHelper h) {
        ServerPlayer p = player(h); var z = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.COW, new BlockPos(2, 1, 4));
        var s = new SpearEntity(h.getLevel(), p, st("flint_spear", 1), 4.5f);
        s.setPos(h.absoluteVec(new Vec3(2.5, 1.9, 1.5))); s.shoot(0, -0.1, 1, 1.5f, 0); h.getLevel().addFreshEntity(s);
        h.succeedWhen(() -> ok(h, z.getHealth() < z.getMaxHealth(), "spear missed"));
    }
    @GameTest(maxTicks = 900)
    public void bakesBread(GameTestHelper h) {
        ServerPlayer p = player(h); fire(h, p); with(h, p, W, "dough", 1);
        h.runAfterDelay(450, () -> { hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, false); ok(h, has(p, Items.BREAD), "no bread"); h.succeed(); });
    }
    @GameTest
    public void forgesEverything(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE);
        for (String m : Smithing.HARD) {
            p.getInventory().clearContent();             h.setBlock(W, Blocks.AIR); h.setBlock(W, Smithing.ANVILS.get("iron").get());
            String ingot = m.equals("copper") || m.equals("iron") ? "minecraft:" + m + "_ingot" : m + "_ingot";
            hold(p, st(ingot, 1)); use(h, p, W, .5, .5, false); ok(h, p.getMainHandItem().getCount() == 1, "cold metal accepted");
            for (int i = 0; i < Smithing.SHAPES.size(); i++) {
                hold(p, hot(h, ingot, 1)); use(h, p, W, .5, .5, false); ok(h, p.getMainHandItem().isEmpty(), "ingot not placed " + m);
                for (int k = 0; k < i; k++) { hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, true); }
                String s = Smithing.SHAPES.get(i); Item want = Flintfall.item(m + "_" + (s.equals("blade") ? "blade_head" : s)); int hits = 0, extra = 0;
                while (!has(p, want) && hits < 200) { hold(p, st("copper_hammer", 1)); for (int k = 0; k < 8 && !has(p, want); k++, hits++) use(h, p, W, .5, .5, false); if (!has(p, want) && hits % 40 == 0) { hold(p, hot(h, ingot, 1)); use(h, p, W, .5, .5, false); extra++; } }
                ok(h, has(p, want), "could not forge " + m + s);
                if (m.equals("copper")) System.out.println("FORGED " + s + " hits " + hits + " extra ingots " + extra);
            }
        }
        h.setBlock(W, Blocks.AIR); h.setBlock(W, Smithing.ANVILS.get("bronze").get()); hold(p, hot(h, "iron_bloom", 1)); use(h, p, W, .5, .5, false);
        hold(p, st("copper_hammer", 1)); use(h, p, W, .5, .5, false); hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, false);
        ok(h, p.getMainHandItem().is(Flintfall.item("unfinished_work")), "no unfinished piece"); use(h, p, W, .5, .5, false);
        hold(p, st("copper_hammer", 1)); for (int k = 0; k < 40; k++) use(h, p, W, .5, .5, false);
        ok(h, has(p, Items.IRON_INGOT), "bloom not worked");
        hold(p, hot(h, "steel_ingot", 1)); use(h, p, W, .5, .5, false); ok(h, p.getMainHandItem().getCount() == 1, "bronze anvil took steel");
        h.succeed();
    }
    @GameTest(maxTicks = 2200)
    public void bloomeryAndHeating(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE); h.setBlock(W, Smithing.BLOOMERY.get());
        with(h, p, W, "minecraft:raw_iron", 3); with(h, p, W, "minecraft:charcoal", 3); with(h, p, W, "minecraft:flint_and_steel", 1);
        ok(h, h.getBlockState(W).getValue(ModBlocks.LIT), "bloomery not lit");
        h.runAfterDelay(1810, () -> { h.assertItemEntityCountIs(Flintfall.item("iron_bloom"), W, 3, 3); h.succeed(); });
    }
    @GameTest(maxTicks = 900)
    public void firepitHeatsIngots(GameTestHelper h) {
        ServerPlayer p = player(h); fire(h, p); with(h, p, W, "minecraft:iron_ingot", 2); with(h, p, W, "minecraft:charcoal", 2);
        h.runAfterDelay(600, () -> { hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, false); ok(h, p.getMainHandItem().getCount() == 2 && Smithing.hot(p.getMainHandItem(), h.getLevel()), "not hot " + p.getMainHandItem()); h.succeed(); });
    }
    @GameTest(maxTicks = 1200, skyAccess = true)
    public void windmillDrivesMachines(GameTestHelper h) {
        ServerPlayer p = player(h); var fr = BlockStateProperties.HORIZONTAL_FACING; var ax = BlockStateProperties.AXIS;
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        BlockPos r = new BlockPos(0, 2, 2); h.setBlock(r, Machines.ROTOR.get().defaultBlockState().setValue(fr, Direction.WEST));
        h.setBlock(new BlockPos(1, 2, 2), Machines.AXLE.get().defaultBlockState().setValue(ax, Direction.Axis.X)); h.setBlock(new BlockPos(2, 2, 2), Machines.GEARBOX.get());
        BlockPos q = new BlockPos(2, 1, 2); h.setBlock(q, BuiltInRegistries.BLOCK.getValue(dev.livingseasons.LivingSeasons.id("quern"))); h.setBlock(new BlockPos(3, 2, 2), Machines.GEARBOX.get());
        h.setBlock(new BlockPos(3, 1, 2), Machines.HELVE.get().defaultBlockState().setValue(fr, Direction.SOUTH)); BlockPos a = new BlockPos(3, 1, 3); h.setBlock(a, Smithing.ANVILS.get("bronze").get());
        for (int i = 0; i < 4; i++) with(h, p, r, "linen_sail", 1);
        with(h, p, q, "minecraft:wheat", 1); hold(p, hot(h, "iron_bloom", 1)); use(h, p, a, .5, .5, false);
        System.out.println("WIND speed " + Machines.speed(h.getLevel(), h.absolutePos(q)));
        h.succeedWhen(() -> { h.assertItemEntityPresent(Flintfall.item("flour"), q, 2.5); h.assertItemEntityPresent(Items.IRON_INGOT, a, 2.5); });
    }
    @GameTest(maxTicks = 8000)
    public void barrelTans(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE); h.setBlock(W, Homestead.BARREL.get());
        with(h, p, W, "water_jug", 1); ok(h, p.getMainHandItem().is(Flintfall.item("jug")), "jug not returned"); with(h, p, W, "minecraft:bone_meal", 1);
        h.runAfterDelay(110, () -> { with(h, p, W, "raw_hide", 3); h.runAfterDelay(2410, () -> { hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, false); ok(h, p.getMainHandItem().is(Flintfall.item("soaked_hide")) && p.getMainHandItem().getCount() == 3, "not soaked");
            with(h, p, W, "water_jug", 1); with(h, p, W, "minecraft:oak_log", 1); h.runAfterDelay(1210, () -> { with(h, p, W, "scraped_hide", 3); h.runAfterDelay(2410, () -> { hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, false); ok(h, has(p, Items.LEATHER), "no leather"); h.succeed(); }); }); }); });
    }
    @GameTest
    public void rustwalkerSpawns(GameTestHelper h) { var e = h.spawn(Wilds.RUSTWALKER.get(), new BlockPos(2, 1, 2)); ok(h, e.getMaxHealth() == 18, "health"); h.succeed(); }
    @GameTest
    public void alloysMix(GameTestHelper h) {
        Object[][] want = {{"copper", 10, 0, 0, 0, 0, 0}, {"bronze", 9, 1, 0, 0, 0, 0}, {"bismuth_bronze", 6, 0, 1, 3, 0, 0}, {"black_bronze", 8, 0, 0, 0, 1, 1}, {"brass", 7, 0, 0, 3, 0, 0}, {"electrum", 0, 0, 0, 0, 5, 5}, {"silver", 0, 0, 0, 0, 10, 0}, {"gold", 0, 0, 0, 0, 0, 10}};
        for (var w : want) for (int k = 1; k <= 4; k++) {
            var m = Flintfall.Melt.EMPTY; for (int i = 0; i < 6; i++) if ((int) w[i + 1] > 0) m = m.add(i, (int) w[i + 1] * k); m = new Flintfall.Melt(m.parts(), true);
            for (int left = k; left > 0; left--) { ok(h, w[0].equals(m.metal()) && m.total() == left * 10, w[0] + " x" + k + " became " + m.metal() + m.parts()); m = m.pour(); }
            ok(h, m.total() == 0, "leftover");
        }
        ok(h, Flintfall.Melt.EMPTY.add(0, 5).add(1, 5).metal() == null, "junk mix accepted"); h.succeed();
    }
    @GameTest(maxTicks = 1300) public void castsBlackBronze(GameTestHelper h) {
        ServerPlayer p = player(h); fire(h, p); BlockPos m = new BlockPos(1, 1, 1); h.setBlock(m.below(), Blocks.STONE); h.setBlock(m, Flintfall.MOLDS.get("pickaxe_head").get());
        with(h, p, W, "crucible", 1); with(h, p, W, "copper_nugget", 8); with(h, p, W, "silver_nugget", 1); with(h, p, W, "minecraft:gold_nugget", 1); with(h, p, W, "minecraft:charcoal", 3);
        h.runAfterDelay(900, () -> { hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, false); use(h, p, m, .5, .5, false); h.runAfterDelay(210, () -> { hold(p, ItemStack.EMPTY); use(h, p, m, .5, .5, false); ok(h, has(p, Flintfall.item("black_bronze_pickaxe_head")), "no casting"); h.succeed(); }); });
    }
    @GameTest(maxTicks = 9000)
    public void fruitToSpirits(GameTestHelper h) {
        ServerPlayer p = player(h); BlockPos pr = new BlockPos(0, 1, 0), ba = new BlockPos(4, 1, 4); h.setBlock(pr.below(), Blocks.STONE); h.setBlock(pr, Cellar.PRESS.get()); h.setBlock(ba.below(), Blocks.STONE); h.setBlock(ba, Homestead.BARREL.get());
        with(h, p, pr, "minecraft:apple", 8); hold(p, ItemStack.EMPTY); for (int i = 0; i < 10; i++) use(h, p, pr, .5, .5, false);
        for (int i = 0; i < 2; i++) { p.getInventory().clearContent(); with(h, p, pr, "jug", 1); ok(h, has(p, Flintfall.item("apple_juice_jug")), "no juice " + i); }
        p.getInventory().clearContent(); with(h, p, ba, "apple_juice_jug", 1); with(h, p, ba, "apple_juice_jug", 1); fire(h, p); h.setBlock(W.above(), Cellar.STILL.get());
        h.runAfterDelay(6010, () -> { p.getInventory().clearContent(); with(h, p, ba, "jug", 1); ok(h, has(p, Flintfall.item("cider_jug")), "no cider");
            with(h, p, W, "minecraft:charcoal", 2); with(h, p, W, "minecraft:flint_and_steel", 1); with(h, p, W.above(), "cider_jug", 1);
            h.runAfterDelay(1400, () -> { with(h, p, W.above(), "jug", 1); ok(h, has(p, Flintfall.item("spirits_jug")), "no spirits"); h.succeed(); }); });
    }
    @GameTest(maxTicks = 1500)
    public void milkToCheese(GameTestHelper h) {
        ServerPlayer p = player(h); BlockPos ba = new BlockPos(4, 1, 4), c = new BlockPos(0, 1, 4), pr = new BlockPos(0, 1, 0); for (var b : List.of(ba, c, pr)) h.setBlock(b.below(), Blocks.STONE); h.setBlock(ba, Homestead.BARREL.get()); h.setBlock(pr, Cellar.PRESS.get());
        with(h, p, ba, "milk_jug", 1); with(h, p, ba, "milk_jug", 1); with(h, p, ba, "salt", 1);
        with(h, p, pr, "curd_bundle", 1); hold(p, ItemStack.EMPTY); for (int i = 0; i < 5; i++) use(h, p, pr, .5, .5, false); h.assertItemEntityPresent(Flintfall.item("raw_cheese"), pr, 2.5);
        h.setBlock(c, Cellar.CHEESE.get()); for (int i = 0; i < 2; i++) Cellar.Cheese.ripen(h.getBlockState(c), h.getLevel(), h.absolutePos(c)); h.assertBlockProperty(c, Cellar.Cheese.AGE, 2);
        Block.dropResources(h.getBlockState(c), h.getLevel(), h.absolutePos(c)); boolean ok = !h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(h.absolutePos(c)).inflate(1.5), e -> (e.getItem().is(Flintfall.item("cheese")) || e.getItem().is(Flintfall.item("blue_cheese"))) && e.getItem().getCount() == 4).isEmpty(); ok(h, ok, "no cheese drops");
        h.runAfterDelay(1210, () -> { hold(p, ItemStack.EMPTY); use(h, p, ba, .5, .5, false); ok(h, p.getMainHandItem().is(Flintfall.item("curds")) && p.getMainHandItem().getCount() == 2, "curds " + p.getMainHandItem()); h.succeed(); });
    }
    @GameTest
    public void beesMakeHoney(GameTestHelper h) {
        BlockPos a = h.absolutePos(W); var l = h.getLevel(); h.setBlock(F, Blocks.GRASS_BLOCK); h.setBlock(W, Cellar.SKEP.get());
        no(h, Cellar.Skep.work(l.getBlockState(a), l, a), "bees from nowhere"); h.setBlock(new BlockPos(0, 1, 0), Blocks.BEE_NEST);
        for (int x = 0; x < 4; x++) { h.setBlock(new BlockPos(x, 0, 4), Blocks.GRASS_BLOCK); h.setBlock(new BlockPos(x, 1, 4), Blocks.POPPY); }
        ok(h, Cellar.Skep.work(l.getBlockState(a), l, a) && Cellar.Skep.work(l.getBlockState(a), l, a), "no honey"); ServerPlayer p = player(h); with(h, p, W, "flint_knife", 1);
        h.assertItemEntityPresent(Items.HONEYCOMB, W, 2); h.assertBlockProperty(W, Cellar.Skep.STAGE, 1); h.succeed();
    }
    @GameTest
    public void chiselCarves(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(W, Blocks.OAK_PLANKS); hold(p, st("copper_chisel", 1)); BlockPos a = h.absolutePos(W);
        p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(a.getX() + .1, a.getY() + 1, a.getZ() + .1), Direction.UP, a, false));
        var b = (Chisel.CarvedBE) h.getLevel().getBlockEntity(a); ok(h, b != null && b.src.is(Blocks.OAK_PLANKS), "not converted"); int n = 0; for (long v : b.cells) n += Long.bitCount(v); ok(h, n == 504, "cells " + n);
        ok(h, b.carve(new Vec3(.1, .9, .1), 2, true), "cannot add back"); ItemStack i = h.getBlockState(W).getCloneItemStack(h.getLevel(), a, true);
        ok(h, i.getHoverName().getString().contains("chiseled_of") || i.getHoverName().getString().contains("Oak"), "name " + i.getHoverName().getString());
        var sh = h.getBlockState(W).getShape(h.getLevel(), a); ok(h, Math.abs(sh.bounds().getYsize() - 1) < 1e-6, "shape");
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) if (h.getLevel().getBlockEntity(a) instanceof Chisel.CarvedBE c) c.carve(new Vec3(x * .5 + .1, y * .5 + .1, z * .5 + .1), 4, false); h.assertBlockPresent(Blocks.AIR, W); h.succeed();
    }
    @GameTest(maxTicks = 400)
    public void waterWheelCrushes(GameTestHelper h) {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE); var ax = BlockStateProperties.HORIZONTAL_AXIS; var a3 = BlockStateProperties.AXIS;
        BlockPos w = new BlockPos(1, 2, 2), pu = new BlockPos(3, 2, 2); h.setBlock(w, Machines.WHEEL.get().defaultBlockState().setValue(ax, Direction.Axis.X)); h.setBlock(new BlockPos(2, 2, 2), Machines.CLUTCH.get().defaultBlockState().setValue(a3, Direction.Axis.X)); h.setBlock(pu.below(), Blocks.STONE); h.setBlock(pu, Machines.PULVERIZER.get());
        var flow = net.minecraft.world.level.material.Fluids.WATER.getFlowing(5, false).createLegacyBlock(); for (int z = 1; z < 4; z++) h.getLevel().setBlock(h.absolutePos(new BlockPos(1, 1, z)), flow, 2 | 16);
        float v = Machines.speed(h.getLevel(), h.absolutePos(pu)); ok(h, v > .8, "speed " + v); h.setBlock(new BlockPos(2, 2, 2), h.getBlockState(new BlockPos(2, 2, 2)).setValue(Machines.ENGAGED, false)); ok(h, Machines.speed(h.getLevel(), h.absolutePos(pu)) == 0, "clutch");
        h.setBlock(new BlockPos(2, 2, 2), h.getBlockState(new BlockPos(2, 2, 2)).setValue(Machines.ENGAGED, true)); h.setBlock(new BlockPos(1, 1, 0), Blocks.WATER); ServerPlayer p = player(h); with(h, p, pu, "minecraft:raw_copper", 1);
        h.succeedWhen(() -> h.assertItemEntityPresent(Flintfall.item("copper_nugget"), pu, 3));
    }
    @GameTest(maxTicks = 900)
    public void bellowsHeat(GameTestHelper h) {
        ServerPlayer p = player(h); fire(h, p); with(h, p, W, "minecraft:charcoal", 1); h.setBlock(new BlockPos(1, 0, 2), Blocks.STONE); h.setBlock(new BlockPos(1, 1, 2), Machines.BELLOWS.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        ok(h, Machines.connects(h.getBlockState(new BlockPos(1, 1, 2)), Direction.WEST) && !Machines.connects(h.getBlockState(new BlockPos(1, 1, 2)), Direction.EAST), "sides"); h.succeed();
    }
    @GameTest
    public void tradersTrade(GameTestHelper h) {
        for (int k = 0; k < 4; k++) { var t = h.spawn(Story.TRADER.get(), new BlockPos(2, 1, 2)); t.kind(k); var o = t.getOffers(); ok(h, o.size() >= 6, "offers " + o.size()); for (var x : o) no(h, x.getResult().isEmpty() || x.getCostA().isEmpty(), "bad trade " + k); t.discard(); }
        ServerPlayer p = player(h); var t = h.spawn(Story.TRADER.get(), new BlockPos(2, 1, 2)); t.kind(1); t.interact(p, InteractionHand.MAIN_HAND); ok(h, p.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu, "no trade screen"); p.closeContainer(); t.discard(); h.succeed();
    }
    @GameTest(maxTicks = 200)
    public void storyEnds(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE); h.setBlock(W, Story.ENGINE.get()); for (String s : Story.PARTS) with(h, p, W, s, 1);
        h.runAfterDelay(5, () -> { var w = h.getLevel().getEntitiesOfClass(Story.Warden.class, new AABB(h.absolutePos(W)).inflate(12)); ok(h, w.size() == 1, "wardens " + w.size()); w.get(0).hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 10000);
            h.runAfterDelay(25, () -> { var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(h.absolutePos(W)).inflate(12), e -> e.getItem().is(Flintfall.item("engine_heart"))); ok(h, drops.size() == 1, "no heart"); with(h, p, W, "engine_heart", 1); ok(h, h.getBlockState(W).getValue(ModBlocks.LIT), "engine did not start"); h.succeed(); }); });
    }
    @GameTest
    public void scytheMows(GameTestHelper h) {
        for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) { h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK); h.setBlock(new BlockPos(x, 1, z), Blocks.SHORT_GRASS); }
        ServerPlayer p = player(h); hold(p, st("copper_scythe", 1)); p.gameMode.destroyBlock(h.absolutePos(W)); for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) h.assertBlockPresent(Blocks.AIR, new BlockPos(x, 1, z)); h.succeed();
    }
    @GameTest
    public void animalsBreedAtTrough(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE); h.setBlock(W, Homeware.TROUGH.get()); with(h, p, W, "minecraft:wheat", 10); var x = h.spawn(net.minecraft.world.entity.EntityType.SHEEP, new BlockPos(1, 1, 3)); var y = h.spawn(net.minecraft.world.entity.EntityType.SHEEP, new BlockPos(3, 1, 3));
        (h.getBlockEntity(W, Homeware.TroughBE.class)).work(); ok(h, x.isInLove() && y.isInLove() && (h.getBlockEntity(W, Homeware.TroughBE.class)).amount == 8, "no love"); h.succeed();
    }
    @GameTest
    public void prospectingAndWatering(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE); h.setBlock(new BlockPos(1, 1, 1), Blocks.IRON_ORE); String s = Homeware.survey(h.getLevel(), h.absolutePos(F)).getString(); ok(h, s.toLowerCase().contains("iron") || s.contains("survey"), "survey " + s);
        BlockPos f = new BlockPos(4, 1, 4); h.setBlock(f, Blocks.FARMLAND); with(h, p, f, "watering_can", 1); h.assertBlockProperty(f, FarmBlock.MOISTURE, 7); ok(h, p.getMainHandItem().getDamageValue() == 1, "no water used"); h.succeed();
    }
    @GameTest(maxTicks = 60)
    public void metalArrowsHurt(GameTestHelper h) {
        ServerPlayer p = player(h); ItemStack a = st("steel_arrow", 4); var e = ((ArrowItem) a.getItem()).createArrow(h.getLevel(), a, p, st("longbow", 1)); double d; try { var fd = net.minecraft.world.entity.projectile.arrow.AbstractArrow.class.getDeclaredField("baseDamage"); fd.setAccessible(true); d = fd.getDouble(e); } catch (Exception x) { throw new RuntimeException(x); } ok(h, d > 3, "damage " + d);
        hold(p, st("recurve_bow", 1)); p.getInventory().setItem(5, a); ok(h, p.getProjectile(p.getMainHandItem()).is(Flintfall.item("steel_arrow")), "bow can't use arrow"); h.succeed();
    }
    @GameTest
    public void soilFeedsCrops(GameTestHelper h) {
        ServerPlayer p = player(h); var l = h.getLevel(); BlockPos f = h.absolutePos(F); h.setBlock(F, Blocks.FARMLAND); h.setBlock(W, Blocks.WHEAT); var s = Deep.Soil.get(l); int[] v = s.at(l, f); int n = v[0], ph = v[1];
        Deep.grown(l, h.absolutePos(W), h.getBlockState(W)); ok(h, s.at(l, f)[0] == n - 45 && s.at(l, f)[1] == ph, "wheat should eat nitrogen " + s.at(l, f)[0]);
        s.add(l, f, -1000, 0, 0); no(h, !Deep.starves(l, h.absolutePos(W), h.getBlockState(W)), "grew in dead soil");
        with(h, p, W, "minecraft:bone_meal", 5); ok(h, s.at(l, f)[1] == Math.min(1000, ph + 300), "bone meal " + s.at(l, f)[1]); h.assertBlockProperty(W, CropBlock.AGE, 0); ok(h, p.getMainHandItem().getCount() == 4, "bone meal used " + p.getMainHandItem().getCount());
        with(h, p, F, "potash", 1); ok(h, s.at(l, f)[2] >= 850, "potash"); h.succeed();
    }
    @GameTest
    public void dietAndClasses(GameTestHelper h) {
        ServerPlayer p = player(h); float hp = p.getMaxHealth(); for (int i = 0; i < 12; i++) for (String f : List.of("minecraft:apple", "minecraft:carrot", "minecraft:bread", "minecraft:cooked_beef", "cheese")) Deep.feed(p, st(f, 1), 6);
        Deep.refresh(p); ok(h, p.getMaxHealth() == hp + 10, "diet health " + p.getMaxHealth()); ok(h, Deep.choose(p, "guardian", false) && !Deep.choose(p, "tailor", false), "class choice"); ok(h, p.getMaxHealth() == hp + 14, "class health"); h.succeed();
    }
    @GameTest
    public void panningFindsThings(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(W, Blocks.GRAVEL); with(h, p, W, "wooden_pan", 1); ok(h, p.getMainHandItem().getOrDefault(Deep.PAN.get(), 0) == 8, "pan not filled"); h.assertBlockPresent(Blocks.AIR, W);
        for (int i = 0; i < 8; i++) p.getMainHandItem().getItem().finishUsingItem(p.getMainHandItem(), h.getLevel(), p); ok(h, p.getMainHandItem().getOrDefault(Deep.PAN.get(), 9) == 0, "pan not emptied");
        Map<String, Integer> n = new TreeMap<>(); for (int i = 0; i < 20000; i++) { ItemStack o = Deep.sift(h.getLevel().random); n.merge(o.isEmpty() ? "nothing" : o.getItem().toString(), 1, Integer::sum); } System.out.println("PAN " + n); ok(h, n.size() == 13, "pan kinds " + n.size()); h.succeed();
    }
    @GameTest(maxTicks = 1200)
    public void ovenBakes(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE); h.setBlock(W, Deep.OVEN.get()); with(h, p, W, "firewood", 4); with(h, p, W, "minecraft:flint_and_steel", 1); for (int i = 0; i < 4; i++) with(h, p, W, i == 0 ? "raw_meat_pie" : "dough", 1);
        h.runAfterDelay(600, () -> { var o = h.getBlockEntity(W, Deep.OvenBE.class); ok(h, o.items.get(0).is(Flintfall.item("meat_pie")) && o.items.get(3).is(Items.BREAD), "not baked " + o.items); h.succeed(); });
    }
    @GameTest(maxTicks = 400)
    public void waygateMends(GameTestHelper h) {
        ServerPlayer p = player(h); h.setBlock(F, Blocks.STONE); h.setBlock(W, Deep.GATE.get()); with(h, p, W, "iron_plate", 1); with(h, p, W, "iron_plate", 1); for (int i = 0; i < 3; i++) with(h, p, W, "chrono_gear", 1); ok(h, h.getBlockState(W).getValue(ModBlocks.LIT), "not mended");
        var g = h.getBlockEntity(W, Deep.GateBE.class); BlockPos o = g.partner(h.getLevel(), null); ok(h, o != null && h.getLevel().getBlockEntity(o) instanceof Deep.GateBE b && b.link.equals(h.absolutePos(W)), "no partner"); h.succeed();
    }
    @GameTest
    public void newCreaturesSpawn(GameTestHelper h) { for (var t : List.of(Deep.BEAR.get(), Deep.MITE.get(), Deep.SLINGER.get(), Deep.RIFT.get())) { var e = h.spawn(t, new BlockPos(2, 1, 2)); ok(h, e.isAlive(), "dead"); e.discard(); } h.succeed(); }
    @GameTest
    public void fruitFollowsSeasons(GameTestHelper h) {
        var l = h.getLevel(); BlockPos a = h.absolutePos(W); h.setBlock(W, Orchard.LEAVES.get("pear").get()); var F2 = Orchard.FruitLeaves.FRUITING;
        Orchard.FruitLeaves.season(l.getBlockState(a), l, a, 1, true); h.assertBlockProperty(W, F2, 0); Orchard.FruitLeaves.season(l.getBlockState(a), l, a, 0, true); h.assertBlockProperty(W, F2, 1); Orchard.FruitLeaves.season(l.getBlockState(a), l, a, 1, false); h.assertBlockProperty(W, F2, 2);
        ServerPlayer p = player(h); hold(p, ItemStack.EMPTY); use(h, p, W, .5, .5, false); ok(h, has(p, Flintfall.item("pear")), "no pear"); h.assertBlockProperty(W, F2, 0);
        for (String f : Orchard.FRUITS) ok(h, l.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).containsKey(Flintfall.id(f + "_tree")), "no tree " + f); h.succeed();
    }
    @GameTest(skyAccess = true)
    public void saplingGrows(GameTestHelper h) {
        var l = h.getLevel(); h.setBlock(F, Blocks.DIRT); var sap = (SaplingBlock) BuiltInRegistries.BLOCK.getValue(Flintfall.id("plum_sapling")); h.setBlock(W, sap); BlockPos a = h.absolutePos(W);
        for (int i = 0; i < 30 && l.getBlockState(a).is(sap); i++) sap.advanceTree(l, a, l.getBlockState(a), l.random); h.assertBlockPresent(Blocks.OAK_LOG, W);
        int n = 0; for (BlockPos q : BlockPos.betweenClosed(a.offset(-3, 0, -3), a.offset(3, 8, 3))) if (l.getBlockState(q).is(Orchard.LEAVES.get("plum").get())) { n++; l.removeBlock(q, false); } else if (l.getBlockState(q).is(Blocks.OAK_LOG)) l.removeBlock(q, false); ok(h, n > 20, "leaves " + n); h.succeed();
    }
    @GameTest(maxTicks = 900)
    public void mealsAreNamed(GameTestHelper h) {
        ok(h, Orchard.dish("ggf").equals("porridge") && Orchard.dish("vvp").equals("soup") && Orchard.dish("ppv").equals("stew") && Orchard.dish("eev").equals("scramble") && Orchard.dish("fff").equals("compote"), "dish names");
        ServerPlayer p = player(h); fire(h, p); with(h, p, W, "cooking_pot", 1); with(h, p, W, "rye", 1); with(h, p, W, "rye", 1); with(h, p, W, "cherry", 1);
        h.runAfterDelay(500, () -> { with(h, p, W, "clay_bowl", 1); ItemStack m = all(p).stream().filter(x -> x.is(Flintfall.item("meal"))).findFirst().orElse(ItemStack.EMPTY); ok(h, "ggf".equals(m.get(Orchard.MIX.get())) && m.getHoverName().getString().contains("orridge"), "meal " + m.getHoverName().getString());
            Deep.feed(p, m, 6); ok(h, Deep.diet(p, "grain") > 0 && Deep.diet(p, "fruit") > 0 && Deep.diet(p, "protein") == 0, "diet"); h.succeed(); });
    }
    @GameTest(maxTicks = 200)
    public void ringtailStealsFood(GameTestHelper h) {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        h.spawn(Beasts.RINGTAIL.get(), new BlockPos(1, 1, 1)); h.spawnItem(Items.APPLE, 3.5f, 1.2f, 3.5f); h.runAfterDelay(5, () -> h.succeedWhen(() -> h.assertItemEntityNotPresent(Items.APPLE, new BlockPos(3, 1, 3), 4)));
    }
    @GameTest
    public void watchlightCallsHelp(GameTestHelper h) {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE); var w = h.spawn(Beasts.WATCHLIGHT.get(), new BlockPos(2, 1, 2)); int n = 0; for (int i = 0; i < 5; i++) n += w.ring(); ok(h, n >= 1 && n <= 6, "called " + n);
        for (var c : h.getLevel().getEntitiesOfClass(Beasts.Clatterling.class, w.getBoundingBox().inflate(24))) c.discard(); w.discard(); for (var t : List.of(Beasts.RINGTAIL.get(), Beasts.CLATTERLING.get())) { var e = h.spawn(t, new BlockPos(2, 1, 2)); ok(h, e.isAlive(), "dead"); e.discard(); } h.succeed();
    }
    @GameTest
    public void measureShaping(GameTestHelper h) {
        h.setBlock(F, Blocks.STONE); StringBuilder o = new StringBuilder();
        for (String mat : List.of("flint", "clay")) { var list = Patterns.BY_MATERIAL.get(mat); String it = mat.equals("clay") ? "minecraft:clay_ball" : "minecraft:flint";
            for (int i = 0; i < list.size(); i++) {
                ServerPlayer p = player(h); hold(p, st(it, 64)); use(h, p, F, .5, .5, true); for (int k = 0; k < i; k++) use(h, p, W, .5, .5, true); int clicks = 0;
                while (h.getBlockState(W).is(Flintfall.WORKPIECE.get()) && clicks < 400) { int c = (h.getBlockEntity(W, ModBlocks.WorkpieceBE.class)).nextCell(); use(h, p, W, (c % 8 + .5) / 8, (c / 8 + .5) / 8, false); clicks++; }
                o.append(list.get(i).item()).append(' ').append(clicks).append('/').append(64 - p.getMainHandItem().getCount()).append(", "); p.discard();
            } }
        System.out.println("SHAPING clicks/material: " + o); h.succeed();
    }
    @GameTest(maxTicks = 400)
    public void weaverNeedsFire(GameTestHelper h) {
        ServerPlayer p = player(h); BlockPos[] b = {new BlockPos(0, 1, 0), new BlockPos(4, 1, 0), new BlockPos(0, 1, 4)}; h.setBlock(W, Frost.COCOON.get()); for (BlockPos q : b) h.setBlock(q, Frost.BRAZIER.get());
        with(h, p, b[0], "minecraft:torch", 1); no(h, h.getBlockState(b[0]).getValue(ModBlocks.LIT), "torch lit a brazier"); for (BlockPos q : b) with(h, p, q, "ember_seed", 1); h.assertBlockPresent(Blocks.AIR, W);
        var l = h.getLevel(); var ws = l.getEntitiesOfClass(Frost.Weaver.class, new AABB(h.absolutePos(W)).inflate(6)); ok(h, ws.size() == 1, "weavers " + ws.size()); var w = ws.get(0); ok(h, w.exposed(), "should be exposed");
        var src = l.damageSources().playerAttack(p); w.invulnerableTime = 0; float a = w.getHealth(); w.hurtServer(h.getLevel(), src, 20); float open = a - w.getHealth(); for (int i = 0; i < 2; i++) h.setBlock(b[i], h.getBlockState(b[i]).setValue(ModBlocks.LIT, false));
        w.invulnerableTime = 0; a = w.getHealth(); w.hurtServer(h.getLevel(), src, 20); float shut = a - w.getHealth(); ok(h, open > 10 && shut < 3, "damage " + open + " " + shut); hold(p, ItemStack.EMPTY); use(h, p, b[0], .5, .5, false); ok(h, h.getBlockState(b[0]).getValue(ModBlocks.LIT), "cannot relight");
        w.invulnerableTime = 0; w.hurtServer(h.getLevel(), src, 100000); h.runAfterDelay(25, () -> { h.assertItemEntityPresent(Flintfall.item("weavers_thread"), W, 6); h.succeed(); });
    }

    @GameTest public void sackKeepsItems(GameTestHelper h) {
        ServerPlayer p = player(h); ItemStack bag = st("linen_sack", 1); hold(p, bag); bag.use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        var m = p.containerMenu; ok(h, m.slots.size() == 45, "sack did not open"); var pick = net.minecraft.world.inventory.ClickType.PICKUP;
        m.setCarried(st("minecraft:diamond", 7)); m.clicked(4, 0, pick, p); m.setCarried(st("linen_sack", 1)); m.clicked(5, 0, pick, p); ok(h, m.getSlot(5).getItem().isEmpty(), "sack in sack"); m.setCarried(ItemStack.EMPTY);
        m.clicked(36, 0, pick, p); ok(h, p.getMainHandItem() == bag && m.getCarried().isEmpty(), "open sack moved");
        p.closeContainer(); bag.use(h.getLevel(), p, InteractionHand.MAIN_HAND); int n = 0; for (int i = 0; i < 9; i++) if (p.containerMenu.getSlot(i).getItem().is(Items.DIAMOND)) n += p.containerMenu.getSlot(i).getItem().getCount();
        ok(h, n == 7, "diamonds " + n); p.closeContainer(); h.succeed();
    }
    @GameTest public void crockServes(GameTestHelper h) {
        ServerPlayer p = player(h); hold(p, st("crock", 1)); p.getMainHandItem().set(Flintfall.STEW.get(), new Flintfall.Stew(2, 8, 5, 2)); p.getInventory().setItem(3, st("clay_bowl", 2));
        ItemStack c = p.getMainHandItem(); c.use(h.getLevel(), p, InteractionHand.MAIN_HAND); c.use(h.getLevel(), p, InteractionHand.MAIN_HAND); ok(h, has(p, Flintfall.item("meal")) && !c.has(Flintfall.STEW.get()), "crock did not serve"); h.succeed();
    }
    @GameTest public void crateHolds(GameTestHelper h) {
        ServerPlayer p = player(h); BlockPos c = new BlockPos(3, 1, 3); h.setBlock(c, Homeware.CRATE.get());
        with(h, p, c, "minecraft:cobblestone", 64); with(h, p, c, "minecraft:cobblestone", 64); with(h, p, c, "minecraft:dirt", 5); ok(h, p.getMainHandItem().getCount() == 5, "mixed crate"); hold(p, ItemStack.EMPTY); use(h, p, c, .5, .5, false);
        ok(h, p.getMainHandItem().getCount() == 64 && h.getBlockEntity(c, Homeware.CrateBE.class).count == 64, "crate count"); h.succeed();
    }
    @GameTest public void vesselsKeepFoodCool(GameTestHelper h) {
        h.setBlock(W, Flintfall.VESSEL.get()); var b = h.getBlockEntity(W, ModBlocks.StorageBE.class); int open = b.slower(); ok(h, open >= 2, "vessel " + open); h.setBlock(W, Flintfall.BASKET.get()); ok(h, h.getBlockEntity(W, ModBlocks.StorageBE.class).slower() == 1, "basket keeps food"); h.succeed();
    }
    @GameTest(maxTicks = 60) public void shieldsStopBlows(GameTestHelper h) {
        var z = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(2, 1, 4)); ServerPlayer p = player(h); p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, z.getEyePosition());
        for (String n : List.of("wooden_shield", "banded_shield")) {
            hold(p, st(n, 1)); p.setHealth(20); p.invulnerableTime = 0; p.startUsingItem(InteractionHand.MAIN_HAND); ok(h, p.isUsingItem(), n + " is raised"); for (int i = 0; i < 10; i++) p.getUseItem().onUseTick(h.getLevel(), p, 1);
            ok(h, p.getMainHandItem().has(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS), n + " blocks"); float left = p.getMainHandItem().get(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS).resolveBlockedDamage(p.damageSources().mobAttack(z), 6, 0);
            ok(h, left >= 6, n + " stops " + left); p.stopUsingItem();
        }
        h.succeed();
    }
    @GameTest public void handbookExplains(GameTestHelper h) throws Exception {
        var b = new Handbook(h.getLevel().getServer().getRecipeManager().getRecipes(), h.getLevel()); String lang = new String(Flintfall.class.getResourceAsStream("/assets/flintfall/lang/en_us.json").readAllBytes(), "UTF-8"); Set<String> text = new TreeSet<>();
        for (var w : b.ways) { if (!lang.contains("handbook.flintfall.how." + w.kind())) text.add(w.kind()); if (w.in().stream().allMatch(List::isEmpty)) text.add("empty " + w.out()); }
        System.out.println("HANDBOOK ways " + b.ways.size()); ok(h, text.isEmpty(), "handbook gaps " + text); h.succeed();
    }
    @GameTest public void woodAxeIsNotUsedUp(GameTestHelper h) {
        for (String a : List.of("flint_axe", "minecraft:copper_axe", "bronze_axe", "steel_axe", "copper_hammer", "copper_saw")) { ItemStack r = st(a, 1).getRecipeRemainder(); ok(h, r.is(st(a, 1).getItem()) && r.getDamageValue() == 1, a + " leaves " + r); } h.succeed();
    }
    @GameTest public void everythingUsesTheHandbooksTools(GameTestHelper h) { ok(h, Flintfall.burns(Flintfall.FIREPIT.get().defaultBlockState().setValue(ModBlocks.LIT, true)) && !Flintfall.burns(Flintfall.FIREPIT.get().defaultBlockState()), "firepit warmth"); h.succeed(); }
    /** New land saves its traders on another thread. One that looked for its maps then froze the game for good. */
    @GameTest public void aTraderIsSavedWithoutLookingForMaps(net.minecraft.gametest.framework.GameTestHelper h) {
        var l = h.getLevel(); var t = Story.TRADER.get().create(l, net.minecraft.world.entity.EntitySpawnReason.STRUCTURE); t.kind(3); var at = h.absolutePos(new net.minecraft.core.BlockPos(2, 2, 2)); t.snapTo(at.getX(), at.getY(), at.getZ(), 0, 0);
        var saved = new net.minecraft.world.level.storage.ValueOutput[1];
        try {
            java.util.concurrent.CompletableFuture.runAsync(() -> { var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, l.registryAccess()); t.saveWithoutId(out); saved[0] = out; }).get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) { h.fail(net.minecraft.network.chat.Component.literal("saving a trader waits for the server: " + e)); }
        var tag = ((net.minecraft.world.level.storage.TagValueOutput) saved[0]).buildResult();
        if (tag.contains("Offers")) h.fail(net.minecraft.network.chat.Component.literal("no goods before somebody asks"));
        if (t.getOffers().size() < 6) h.fail(net.minecraft.network.chat.Component.literal("then it has its goods: " + t.getOffers().size()));
        h.succeed();
    }
}
