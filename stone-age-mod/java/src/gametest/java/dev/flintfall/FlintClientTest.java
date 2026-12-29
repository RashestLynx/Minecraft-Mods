package dev.flintfall;

import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;

/** Pictures of everything that came from Flintfall: blocks, work in progress, machines, creatures, clothes, the handbook and the ruins. */
public class FlintClientTest implements FabricClientGameTest {
    static ServerLevel l; static BlockPos o; static ServerPlayer p;
    static void set(int x, int y, int z, BlockState s) { l.setBlock(o.offset(x, y, z), s, 3); }
    static void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }
    static Block b(String n) { return BuiltInRegistries.BLOCK.getValue(Flintfall.id(n)); }
    static void hold(ItemStack s) { p.setItemInHand(InteractionHand.MAIN_HAND, s); }
    static void use(int x, int y, int z, String item, int n) { hold(FlintTest.st(item, n)); click(x, y, z, .5, .5, false); }
    static void click(int x, int y, int z, double u, double w, boolean sneak) {
        BlockPos a = o.offset(x, y, z); p.setShiftKeyDown(sneak); p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(a.getX() + u, a.getY() + .1, a.getZ() + w), Direction.UP, a, false)); p.setShiftKeyDown(false);
    }
    static void go(double x, double y, double z, float yaw, float pitch) { p.teleportTo(l, o.getX() + x, o.getY() + y, o.getZ() + z, Set.of(), yaw, pitch, true); p.getAbilities().flying = true; p.onUpdateAbilities(); }
    static void on(TestSingleplayerContext w, Runnable r) { w.getServer().runOnServer(s -> r.run()); }
    static void shot(ClientGameTestContext c, TestSingleplayerContext w, String n, int wait, Runnable r) { on(w, r); c.waitTicks(wait); c.takeScreenshot(n); }

    @Override public void runTest(ClientGameTestContext c) {
        c.runOnClient(mc -> mc.options.renderDistance().set(7));
        try (TestSingleplayerContext w = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("flint")).create()) {
            c.getInput().resizeWindow(1280, 720); c.waitTicks(20);
            w.getServer().runOnServer(server -> {
                l = server.overworld(); p = l.players().getFirst(); p.setGameMode(GameType.CREATIVE); l.setDayTime(6000); l.setWeatherParameters(12000, 0, false, false); o = new BlockPos(p.getBlockX(), 220, p.getBlockZ());
                for (int x = -20; x <= 60; x++) for (int z = -20; z <= 40; z++) l.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                int i = 0; for (Block b : BuiltInRegistries.BLOCK) if (BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("flintfall")) { int x = i % 18 * 2, z = i / 18 * 2; i++; if (b.defaultBlockState().is(net.minecraft.tags.BlockTags.CROPS) || b instanceof CropBlock) set(x, -1, z, Blocks.FARMLAND); else if (b instanceof net.minecraft.world.level.block.VegetationBlock) set(x, -1, z, Blocks.GRASS_BLOCK); l.setBlock(o.offset(x, 0, z), b.defaultBlockState(), 2 | 16); }
                go(8.5, 6.5, -4, 0, 42);
            });
            c.runOnClient(mc -> mc.options.hideGui = true); c.waitTicks(80); c.takeScreenshot("blocks_a");
            shot(c, w, "blocks_b", 15, () -> go(26.5, 6.5, -4, 0, 42)); shot(c, w, "blocks_c", 15, () -> go(8.5, 6.5, 4, 0, 42)); shot(c, w, "blocks_d", 15, () -> go(26.5, 6.5, 4, 0, 42));
            // Work in progress.
            on(w, () -> {
                for (int x = -20; x <= 60; x++) for (int y = 0; y < 6; y++) for (int z = 0; z <= 30; z++) if (!l.getBlockState(o.offset(x, y, z)).isAir()) l.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
                for (int x = -20; x <= 60; x++) for (int z = -20; z <= 40; z++) l.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(o).inflate(80))) e.discard();
                p.setGameMode(GameType.SURVIVAL);
                hold(FlintTest.st("minecraft:flint", 5)); click(0, -1, 0, .5, .5, true); for (int k = 0; k < 14; k++) click(0, 0, 0, (k % 8 + .5) / 8, (k / 8 + .5) / 8, false);
                hold(FlintTest.st("minecraft:clay_ball", 40)); click(2, -1, 0, .5, .5, true); for (int k = 0; k < 11; k++) { if (!(l.getBlockEntity(o.offset(2, 0, 0)) instanceof ModBlocks.WorkpieceBE e)) break; int n = e.nextCell(); click(2, 0, 0, (n % 8 + .5) / 8, (n / 8 + .5) / 8, false); }
                hold(FlintTest.st("raw_crucible", 1)); click(4, -1, 0, .5, .5, true); use(4, 0, 0, "raw_axe_head_mold", 1); use(4, 0, 0, "raw_flower_pot", 1);
                for (int x : new int[]{6, 8, 10}) { hold(FlintTest.st("dry_grass", 1)); click(x, -1, 0, .5, .5, true); use(x, 0, 0, "firewood", 4); use(x, 0, 0, "minecraft:flint_and_steel", 1); }
                use(6, 0, 0, "cooking_pot", 1); use(6, 0, 0, "minecraft:carrot", 1); use(6, 0, 0, "minecraft:beef", 1); use(8, 0, 0, "crucible", 1); use(8, 0, 0, "copper_nugget", 20); use(8, 0, 0, "minecraft:charcoal", 4); use(10, 0, 0, "minecraft:beef", 2);
                set(12, 0, 0, Flintfall.MOLDS.get("pickaxe_head").get()); var m = (ModBlocks.MoldBE) l.getBlockEntity(o.offset(12, 0, 0)); m.metal = "copper"; m.sync();
                set(14, 0, 0, Smithing.ANVILS.get("bronze").get()); ItemStack hot = FlintTest.st("minecraft:copper_ingot", 1); Smithing.heat(hot, l); hold(hot); click(14, 0, 0, .5, .5, false); hold(FlintTest.st("copper_hammer", 1)); for (int k = 0; k < 5; k++) click(14, 0, 0, .5, .5, false);
                set(16, 0, 0, Homestead.BARREL.get()); use(16, 0, 0, "water_jug", 1); set(18, 0, 0, Cellar.PRESS.get()); use(18, 0, 0, "minecraft:apple", 8); hold(ItemStack.EMPTY); for (int k = 0; k < 4; k++) click(18, 0, 0, .5, .5, false);
                p.setGameMode(GameType.CREATIVE); go(4.5, 1.2, -3.6, 0, 26);
            });
            c.waitTicks(40); c.takeScreenshot("work_a"); shot(c, w, "work_b", 20, () -> go(13.5, 1.2, -3.6, 0, 26));
            // Machines, storage and light.
            on(w, () -> {
                set(0, 3, 10, Machines.ROTOR.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH).setValue(Machines.SAILS, 4)); set(0, 3, 11, Machines.AXLE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z)); set(0, 3, 12, Machines.GEARBOX.get()); for (int y = 0; y < 3; y++) set(0, y, 12, Blocks.OAK_LOG);
                set(6, 2, 10, Machines.WHEEL.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X)); set(7, 2, 10, Machines.CLUTCH.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X)); set(8, 2, 10, Machines.GEARBOX.get()); set(8, 1, 10, Machines.PULVERIZER.get()); set(8, 0, 10, Blocks.STONE);
                set(9, 2, 10, Machines.HELVE.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)); set(9, 2, 9, Smithing.ANVILS.get("iron").get());
                set(12, 0, 10, Homeware.CRATE.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)); use(12, 0, 10, "minecraft:cobblestone", 20); set(13, 0, 10, Homeware.TROUGH.get()); use(13, 0, 10, "minecraft:wheat", 30);
                set(14, 0, 10, b("shelf").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)); for (String s : List.of("crock", "cheese", "pear", "minecraft:bread")) use(14, 0, 10, s, 1); set(15, 0, 10, b("tool_rack").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)); for (String s : List.of("copper_hammer", "bronze_axe", "copper_saw", "steel_blade")) use(15, 0, 10, s, 1);
                set(16, 0, 10, Deep.OVEN.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)); for (int k = 0; k < 4; k++) use(16, 0, 10, "dough", 1);
                BlockPos v = o.offset(17, 0, 10); l.setBlock(v, Blocks.BRICKS.defaultBlockState(), 3); hold(FlintTest.st("copper_chisel", 1)); p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(new Vec3(v.getX() + .1, v.getY() + 1, v.getZ() + .1), Direction.UP, v, false));
                if (l.getBlockEntity(v) instanceof Chisel.CarvedBE e) { e.carve(new Vec3(.1, .9, .1), 4, false); e.carve(new Vec3(.6, .9, .1), 2, false); e.carve(new Vec3(.9, .1, .1), 4, false); }
                go(8.5, 2.6, 2.5, 0, 6);
            });
            c.waitTicks(30); c.takeScreenshot("machines"); shot(c, w, "storage", 20, () -> go(15, 1, 6.6, 0, 22));
            // Creatures.
            on(w, () -> {
                l.setDayTime(6000); int i = 0;
                for (var t : List.<EntityType<? extends Entity>>of(Wilds.RUSTWALKER.get(), Deep.SLINGER.get(), Story.WARDEN.get(), Beasts.RINGTAIL.get(), Beasts.CLATTERLING.get(), Beasts.WATCHLIGHT.get(), Frost.WEAVER.get(), Deep.BEAR.get(), Deep.MITE.get(), Deep.RIFT.get(), Story.TRADER.get(), Story.TRADER.get(), Story.TRADER.get(), Story.TRADER.get())) {
                    Entity e = t.create(l, EntitySpawnReason.COMMAND); if (e instanceof Mob m) { m.setNoAi(true); m.setPersistenceRequired(); } if (e instanceof Story.Trader x) x.kind(i % 4); e.snapTo(o.getX() + 2 + i * 2.6, o.getY() + 2, o.getZ() + 26, 180, 0); e.setYHeadRot(180); e.setYBodyRot(180); e.setNoGravity(true); l.addFreshEntity(e); i++;
                }
                go(10.5, 3, 18.5, 0, 4);
            });
            c.waitTicks(20); c.takeScreenshot("creatures_a"); shot(c, w, "creatures_b", 10, () -> go(29, 3, 18.5, 0, 4));
            // Clothes and armor.
            on(w, () -> {
                int i = 0; for (String s : List.of("linen", "wool", "fur", "wicker", "bronze", "bismuth_bronze", "black_bronze", "steel", "copper_chain", "steel_chain", "bronze_scale", "steel_scale")) {
                    var a = EntityType.ARMOR_STAND.create(l, EntitySpawnReason.COMMAND); a.snapTo(o.getX() + 1.5 + i++ * 1.4, o.getY(), o.getZ() - 8, 180, 0); a.setItemSlot(EquipmentSlot.HEAD, FlintTest.st(s + "_helmet", 1)); a.setItemSlot(EquipmentSlot.CHEST, FlintTest.st(s + "_chestplate", 1)); a.setItemSlot(EquipmentSlot.LEGS, FlintTest.st(s + "_leggings", 1)); a.setItemSlot(EquipmentSlot.FEET, FlintTest.st(s + "_boots", 1)); l.addFreshEntity(a);
                }
                go(9.2, .6, -14.5, 0, 5);
            });
            c.waitTicks(20); c.takeScreenshot("armor");
            // The handbook, and the tab of all items.
            c.runOnClient(mc -> { mc.options.hideGui = false; mc.setScreen(new HandbookScreen(Flintfall.item("flint_axe_head"))); }); c.waitTicks(10); c.takeScreenshot("book_chip");
            for (String s : List.of("copper_pickaxe_head", "minecraft:leather", "flint_axe")) { c.runOnClient(mc -> mc.setScreen(new HandbookScreen(FlintTest.st(s, 1).getItem()))); c.waitTicks(5); c.takeScreenshot("book_" + s.replace("minecraft:", "")); }
            for (int k = 0; k < 4; k++) { int n = k; c.runOnClient(mc -> { var h = new HandbookScreen(Flintfall.item("linen")); mc.setScreen(h); h.mouseScrolled(h.left + 10, h.top + 60, 0, 0); h.scroll = n * 9; }); c.waitTicks(3); c.takeScreenshot("book_list" + k); }
            c.runOnClient(mc -> mc.setScreen(null));
            // Storm and unsteady.
            shot(c, w, "storm", 60, () -> { p.setGameMode(GameType.SURVIVAL); p.addEffect(new net.minecraft.world.effect.MobEffectInstance(Wilds.STORM.holder(BuiltInRegistries.MOB_EFFECT), 400)); go(8.5, 0, 2.5, 0, 6); hold(FlintTest.st("longbow", 1)); });
            on(w, () -> { p.removeAllEffects(); p.setGameMode(GameType.CREATIVE); });
            // Ruins found in the real land.
            for (String s : List.of("ruin", "trader_camp", "observatory", "vault", "loom_hall", "archive")) {
                String at = w.getServer().computeOnServer(server -> {
                    var key = ResourceKey.create(Registries.STRUCTURE, Flintfall.id(s)); var h = l.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
                    var r = l.getChunkSource().getGenerator().findNearestMapStructure(l, HolderSet.direct(h), new BlockPos(0, 64, 0), 60, false); if (r == null) return null;
                    BlockPos q = r.getFirst(); l.getChunk(q); var st = l.structureManager().getStructureWithPieceAt(q, h.value()); var start = l.structureManager().startsForStructure(new net.minecraft.world.level.ChunkPos(q), x -> x == h.value()); var box = start.isEmpty() ? null : start.getFirst().getBoundingBox();
                    if (box == null) return "no start";
                    p.setGameMode(GameType.SPECTATOR); boolean under = s.equals("vault") || s.equals("archive"); BlockPos m = box.getCenter();
                    if (under) p.teleportTo(l, box.minX() + 2.5, box.minY() + 3, box.minZ() + 2.5, Set.of(), -45, 15, true); else p.teleportTo(l, m.getX() + .5, box.maxY() + 6, box.minZ() - 10, Set.of(), 0, 38, true);
                    l.setDayTime(6000); return box.toString();
                });
                System.out.println("[claim " + (at == null || at.startsWith("no") ? "BAD] " : "ok] ") + s + " found at " + at); if (at == null) continue;
                c.waitTicks(110); c.runOnClient(mc -> mc.options.hideGui = true); c.takeScreenshot("found_" + s);
            }
            String plants = w.getServer().computeOnServer(server -> { Map<String, Integer> n = new TreeMap<>(); BlockPos q = p.blockPosition(); for (int x = -90; x <= 90; x++) for (int z = -90; z <= 90; z++) { int gx = q.getX() + x, gz = q.getZ() + z; if (!l.hasChunk(gx >> 4, gz >> 4)) continue; int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, gx, gz); for (int d = -1; d <= 1; d++) { var k = BuiltInRegistries.BLOCK.getKey(l.getBlockState(new BlockPos(gx, y + d, gz)).getBlock()); if (k.getNamespace().equals("flintfall")) n.merge(k.getPath(), 1, Integer::sum); } } return n.toString(); });
            System.out.println("[claim ok] growing in the land: " + plants);
        }
    }
}
