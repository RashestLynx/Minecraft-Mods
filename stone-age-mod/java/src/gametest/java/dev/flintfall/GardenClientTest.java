package dev.flintfall;

import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Pictures of the plants from sapling to ripe, of the fruit in the trees and of the banana trees. */
public class GardenClientTest implements FabricClientGameTest {
    private static BlockPos o;
    private static void stand(TestSingleplayerContext w, ClientGameTestContext c, double x, double y, double z, float yaw, float pitch, String pic) {
        w.getServer().runOnServer(s -> { ServerPlayer p = s.overworld().players().getFirst(); p.getAbilities().flying = true; p.onUpdateAbilities(); p.connection.teleport(o.getX() + x, o.getY() + y, o.getZ() + z, yaw, pitch); });
        c.waitTicks(30); c.takeScreenshot(pic);
    }
    @Override public void runTest(ClientGameTestContext c) {
        c.runOnClient(mc -> mc.options.renderDistance().set(8));
        try (TestSingleplayerContext w = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("garden")).create()) {
            c.getInput().resizeWindow(1280, 720); c.waitTicks(40);
            w.getServer().runOnServer(server -> {
                ServerLevel l = server.overworld(); ServerPlayer p = l.players().getFirst(); p.setGameMode(GameType.CREATIVE); l.setDayTime(6000); l.setWeatherParameters(12000, 0, false, false); o = new BlockPos(p.getBlockX(), 200, p.getBlockZ());
                for (int x = -26; x <= 26; x++) for (int z = -4; z <= 40; z++) for (int y = -3; y < 0; y++) l.setBlock(o.offset(x, y, z), (y == -1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
                int col = 7; for (String v : List.of("tomato", "corn", "cucumber", "bell_pepper", "eggplant", "lettuce")) { int k = 0; for (int age : new int[]{0, 2, 5, 7}) { BlockPos q = o.offset(col, 0, 9 - 2 * k++); l.setBlock(q.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7), 2); l.setBlock(q, ((CropBlock) Homeware.PLANTS.get(v).get()).getStateForAge(age), 2); } col -= 2; }
                for (String b : List.of("strawberries", "raspberries", "blackberries", "gooseberries")) { for (int age = 0; age < 4; age++) l.setBlock(o.offset(col, 0, 9 - 2 * age), Homeware.PLANTS.get(b).get().defaultBlockState().setValue(Homeware.Berry.AGE, age), 2); col -= 2; }
                // Three oaks: blossom, green, ripe. Then a small one of each other kind.
                for (int i = 0; i < 3; i++) oak(l, o.offset(8 - i * 8, 0, 24), Blocks.OAK_LOG, Blocks.OAK_LEAVES, "apple", i);
                Object[][] kinds = {{Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, "pear"}, {Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, "mango"}, {Blocks.ACACIA_LOG, Blocks.ACACIA_LEAVES, "orange"}, {Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES, "cherry"}, {Blocks.MANGROVE_LOG, Blocks.MANGROVE_LEAVES, "lime"}, {Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES, "plum"}, {Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES, "pine_nuts"}, {Blocks.PALE_OAK_LOG, Blocks.PALE_OAK_LEAVES, "fig"}};
                for (int i = 0; i < 8; i++) oak(l, o.offset(21 - i * 6, 0, 36), (Block) kinds[i][0], (Block) kinds[i][1], (String) kinds[i][2], 2);
                var shoot = WildFruit.SHOOT.get().defaultBlockState(); l.setBlock(o.offset(-14, 0, 8), shoot, 2); l.setBlock(o.offset(-16, 0, 8), shoot.setValue(WildFruit.Shoot.AGE, 1), 2);
                for (int i = 0; i < 3; i++) { BlockPos q = o.offset(-19 - i * 3, 0, 9); WildFruit.tree(l, q); for (BlockPos b : BlockPos.betweenClosed(q.offset(-1, 0, -1), q.offset(1, 5, 1))) if (l.getBlockState(b).getBlock() instanceof WildFruit.Hanging) l.setBlock(b, l.getBlockState(b).setValue(WildFruit.Hanging.AGE, i), 2); }
                var inv = p.getInventory(); int n = 0; for (String f : List.of("orange", "mango", "lime", "banana", "pine_nuts", "strawberries", "raspberries", "blackberries", "gooseberries", "tomato", "corn", "cucumber", "bell_pepper", "eggplant", "lettuce", "banana_shoot", "tomato_seeds", "corn_seeds", "cucumber_seeds", "bell_pepper_seeds", "eggplant_seeds", "lettuce_seeds")) inv.setItem(9 + n++, new ItemStack(Flintfall.item(f), 16));
            });
            w.getServer().runCommand("seasons set midsummer"); w.getServer().runOnServer(s -> { ServerPlayer p = s.overworld().players().getFirst(); p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(s.overworld(), o.getX(), o.getY() + 1, o.getZ() + 20, java.util.Set.of(), 0, 0, true); }); c.waitTicks(400); c.runOnClient(mc -> mc.options.hideGui = true);
            // The trees get fruit by themselves while somebody is near: these are green, those from above are ripe.
            w.getServer().runOnServer(s -> { int n = 0; for (BlockPos q : BlockPos.betweenClosed(o.offset(-26, 0, 20), o.offset(26, 4, 40))) { BlockState b = s.overworld().getBlockState(q); if (b.getBlock() instanceof WildFruit.Hanging && b.getValue(WildFruit.Hanging.AGE) == 1) n++; } if (n <= 5) throw new AssertionError("no tree got fruit by itself"); System.out.println("[T] by themselves " + n); });
            stand(w, c, 2.5, 3.2, -1, 0, 28, "garden_veg"); stand(w, c, -7.5, 2.6, 0, 0, 25, "garden_bushes"); stand(w, c, .5, 1, 14, 0, -5, "garden_oaks"); stand(w, c, -7, .2, 18.5, 0, -8, "garden_apples");
            stand(w, c, 12, 1.5, 28, 0, -12, "garden_trees1"); stand(w, c, -12, 1.5, 28, 0, -12, "garden_trees2"); stand(w, c, -19, 1.6, 1, 0, -4, "garden_bananas");
            w.getServer().runOnServer(s -> s.overworld().players().getFirst().setGameMode(GameType.SURVIVAL)); c.waitTicks(10); c.runOnClient(mc -> mc.options.hideGui = false);
            c.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))); c.waitTicks(20); c.takeScreenshot("garden_items");
        }
    }
    private static void oak(ServerLevel l, BlockPos p, Block log, Block leaf, String fruit, int age) {
        for (int y = 3; y < 7; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (y < 5 && !(Math.abs(x) == 2 && Math.abs(z) == 2) || y >= 5 && Math.abs(x) + Math.abs(z) < 2) l.setBlock(p.offset(x, y, z), leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), 2);
        for (int y = 0; y < 6; y++) l.setBlock(p.above(y), log.defaultBlockState(), 2);
        for (int[] q : new int[][]{{-2, -1}, {1, -2}, {2, 1}, {-1, 0}, {0, 2}}) l.setBlock(p.offset(q[0], 2, q[1]), WildFruit.FRUIT.get(fruit).get().defaultBlockState().setValue(WildFruit.Hanging.AGE, age), 2);
    }
}
