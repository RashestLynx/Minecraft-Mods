package dev.flintfall;

import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** What the working blocks show: half-chipped stone, food over the fire, hot metal, turning wheels. */
final class Scenes {
    static void register() {
        BlockEntityRenderers.register(Flintfall.WORKPIECE_BE.get(), Draw.of(Scenes::workpiece));
        BlockEntityRenderers.register(Flintfall.KILN_BE.get(), Draw.of(Scenes::kiln));
        BlockEntityRenderers.register(Flintfall.FIREPIT_BE.get(), Draw.of(Scenes::firepit));
        BlockEntityRenderers.register(Flintfall.MOLD_BE.get(), Draw.of(Scenes::mold));
        BlockEntityRenderers.register(Smithing.ANVIL_BE.get(), Draw.of(Scenes::anvil));
        BlockEntityRenderers.register(Homestead.BARREL_BE.get(), Draw.of(Scenes::barrel));
        BlockEntityRenderers.register(Machines.MECH_BE.get(), Draw.of(Scenes::machine, 128, true));
        BlockEntityRenderers.register(Deep.OVEN_BE.get(), Draw.of(Scenes::oven));
        BlockEntityRenderers.register(Homeware.DISPLAY_BE.get(), Draw.of(Scenes::display));
        BlockEntityRenderers.register(Homeware.CRATE_BE.get(), Draw.of(Scenes::crate));
        BlockEntityRenderers.register(Homeware.TROUGH_BE.get(), Draw.of(Scenes::trough));
        BlockEntityRenderers.register(Cellar.PRESS_BE.get(), Draw.of(Scenes::press));
    }

    static void workpiece(ModBlocks.WorkpieceBE be, float pt, Draw d, int light) {
        
        TextureAtlasSprite s = Draw.sprite(switch (be.material) { case "clay" -> "minecraft:block/clay"; case "stone" -> "minecraft:block/stone"; default -> "flint_face"; });
        long want = be.target();
        if (be.isClay()) {
            long[] ls = be.shape().layers();
            for (int y = 0; y < Math.min(be.layer, ls.length); y++) d.cells(s, ls[y], y * 2, 2, 0, 0xffffff, light);
            d.cells(s, be.cells, be.layer * 2, 2, 0, 0xffffff, light);
            d.cells(Draw.sprite("white"), want & ~be.cells, be.layer * 2, .25f, .45f, 0x58d068, light);
        } else {
            d.cells(s, be.cells & want, 0, 1.5f, 0, 0xffffff, light);
            d.cells(s, be.cells & ~want, 0, 1.5f, .1f, 0xffa040, light);
        }
        float t = be.getLevel().getGameTime() % 360 + pt;
        d.item(be.result(), light, .5, (be.isClay() ? be.layer * .125 : 0) + .65 + Mth.sin(t * Mth.TWO_PI / 90) * .03, .5, .4f, false, t * 2);
    }
        static void kiln(ModBlocks.KilnBE be, float pt, Draw d, int light) {
        if (be.getBlockState().getValue(ModBlocks.KILN_STAGE) > 0) return;
        for (int i = 0; i < 4; i++) d.item(be.items.get(i), light, i % 2 == 0 ? .28 : .72, .1, i < 2 ? .28 : .72, .5f, true, 0);
    }
    static void firepit(ModBlocks.FirepitBE be, float pt, Draw d, int light) {
        if (!(be.slot.getItem() instanceof ModItems.Vessel)) { d.item(be.slot, light, .5, .4, .5, .5f, true, 0); return; }
         TextureAtlasSprite clay = Draw.sprite("fired_clay");
        boolean pot = be.slot.is(Flintfall.item("cooking_pot"));
        float a = pot ? 3 : 4.5f, z = 16 - a, top = pot ? 12 : 11;
        d.box(clay, a, 5, a, z, 7, z, 0xffffff, light);
        d.box(clay, a, 7, a, z, top, a + 1, 0xffffff, light); d.box(clay, a, 7, z - 1, z, top, z, 0xffffff, light);
        d.box(clay, a, 7, a + 1, a + 1, top, z - 1, 0xffffff, light); d.box(clay, z - 1, 7, a + 1, z, top, z - 1, 0xffffff, light);
        var m = be.slot.get(Flintfall.MELT.get()); var w = be.slot.get(Flintfall.STEW.get());
        int fill = m != null && m.total() > 0 ? m.molten() ? 0xffb030 : 0xb8683e : w != null && w.count() > 0 ? w.servings() > 0 ? 0xa8642c : 0x5f86b0 : 0;
        if (fill != 0) d.box(Draw.sprite("white"), a + 1, 7, a + 1, z - 1, top - 1.5f, z - 1, fill, m != null && m.molten() ? LightTexture.FULL_BRIGHT : light);
    }
    static void mold(ModBlocks.MoldBE be, float pt, Draw d, int light) {
        if (be.metal.isEmpty()) return;
        boolean hot = be.time < ModBlocks.MoldBE.COOL;
        int c = hot ? 0xffb030 : metalColor(be.metal);
         d.ps.pushPose();  d.ps.translate(1 / 16f, 0, 1 / 16f);  d.ps.scale(.875f, 1, .875f);
        d.cells(Draw.sprite("white"), Patterns.MOLD_SHAPES.get(be.shape()), 2.9f, .3f, 0, c, hot ? LightTexture.FULL_BRIGHT : light);
         d.ps.popPose();
    }
    static int metalColor(String m) { return switch (m) { case "copper" -> 0xd3754a; case "bronze" -> 0xbf933c; case "bismuth_bronze" -> 0xb8a05a; case "black_bronze" -> 0x5a4450; case "brass" -> 0xe0c050; case "silver" -> 0xe4eaf0; case "gold" -> 0xf5c83a; case "electrum" -> 0xeedd90; case "iron" -> 0xc9c9c9; default -> 0x8b98a8; }; }
    static void anvil(Smithing.AnvilBE be, float pt, Draw d, int light) {
        if (be.metal.isEmpty()) return;
        boolean hot = be.isHot();  long want = be.target();
        d.cells(Draw.sprite("white"), be.cells, 10, 1.5f, 0, hot ? 0xff8a28 : metalColor(be.metal), hot ? LightTexture.FULL_BRIGHT : light);
        d.cells(Draw.sprite("white"), want & ~be.cells, 10, .25f, .45f, 0x58d068, light);
        float t = be.getLevel().getGameTime() % 360 + pt;
        d.item(be.result(), light, .5, 1.15 + Mth.sin(t * Mth.TWO_PI / 90) * .03, .5, .4f, false, t * 2);
    }
    static void barrel(Homestead.BarrelBE be, float pt, Draw d, int light) {
        if (!be.fluid.isEmpty()) {
            int c = switch (be.fluid) { case "water" -> 0x3f6fd8; case "brine" -> 0x7fa8b8; case "lime", "milk" -> 0xeef0ea; case "apple_juice", "cider" -> 0xd9a03c; case "berry_juice", "berry_wine" -> 0x8c2440; case "honey_water", "mead" -> 0xe8b24a; case "mash", "ale" -> 0xb07a34; default -> 0x6a3c1c; };
            d.box(Draw.sprite("white"), 3, 12.5f, 3, 13, 13, 13, c, light);
        }
        d.item(be.item, light, .5, be.fluid.isEmpty() ? .25 : .84, .5, .5f, true, 0);
    }
    static void machine(Machines.MechBE be, float pt, Draw d, int light) {
            var st = be.getBlockState(); 
            TextureAtlasSprite log = Draw.sprite("minecraft:block/stripped_oak_log"), dark = Draw.sprite("minecraft:block/spruce_planks");
            float ang = (float) ((be.getLevel().getGameTime() % 72000 + (double) pt) * be.speed * 5 % 360);
            if (light == 0) light = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
             d.ps.pushPose();  d.ps.translate(.5, .5, .5);
            if (st.is(Machines.WHEEL.get())) {
                if (st.getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X)  d.ps.mulPose(Axis.YP.rotationDegrees(90));
                 d.ps.mulPose(Axis.ZP.rotationDegrees(ang));
                 d.ps.pushPose();  d.ps.translate(-.5, -.5, -.5); d.box(log, 6, 6, 0, 10, 10, 16, 0xffffff, light);  d.ps.popPose();
                for (int i = 0; i < 8; i++) {
                     d.ps.pushPose();  d.ps.mulPose(Axis.ZP.rotationDegrees(45 * i));  d.ps.translate(-.5, -.5, -.5);
                    for (float z : new float[]{1, 13}) { d.box(log, 7, 10, z, 9, 26, z + 2, 0xffffff, light); d.box(dark, 0, 25, z, 16, 27, z + 2, 0xffffff, light); }
                    d.box(dark, 7.5f, 21, 0, 8.5f, 31, 16, 0xffffff, light);  d.ps.popPose();
                }
            } else if (st.is(Machines.AXLE.get()) || st.is(Machines.CLUTCH.get())) {
                var ax = st.getValue(BlockStateProperties.AXIS);
                if (ax == Direction.Axis.Y)  d.ps.mulPose(Axis.XP.rotationDegrees(90)); else if (ax == Direction.Axis.X)  d.ps.mulPose(Axis.YP.rotationDegrees(90));
                 d.ps.mulPose(Axis.ZP.rotationDegrees(ang));  d.ps.translate(-.5, -.5, -.5);
                d.box(log, 6, 6, 0, 10, 10, 16, 0xffffff, light); d.box(dark, 5, 5, 7, 11, 11, 9, 0xffffff, light);
            } else if (st.is(Machines.ROTOR.get())) {
                 d.ps.mulPose(Axis.YP.rotationDegrees(-st.getValue(Machines.FACING).toYRot()));  d.ps.mulPose(Axis.ZP.rotationDegrees(ang));
                int sails = st.getValue(Machines.SAILS);
                for (int i = 0; i < 4; i++) {
                     d.ps.pushPose();  d.ps.mulPose(Axis.ZP.rotationDegrees(90 * i));  d.ps.translate(-.5, -.5, -.5);
                    for (int k = 0; k < 4; k++) d.box(log, 7, 10 + k * 14, 9, 9, 24 + k * 14, 11, 0xffffff, light);
                    for (int k = 0; k < 4; k++) d.box(dark, 5, 20 + k * 13, 9.5f, 20, 21 + k * 13, 10.5f, 0xffffff, light);
                    if (i < sails) for (int k = 0; k < 3; k++) d.box(Draw.sprite("linen"), 9, 20 + k * 13, 10, 20, 34 + k * 13, 10.4f, 0xffffff, light);
                     d.ps.popPose();
                }
                 d.ps.translate(-.5, -.5, -.5); d.box(dark, 5, 5, 6, 11, 11, 13, 0xffffff, light); d.box(log, 6, 6, 0, 10, 10, 6, 0xffffff, light);
            } else if (st.is(Machines.HELVE.get())) {
                 d.ps.mulPose(Axis.YP.rotationDegrees(-st.getValue(Machines.FACING).toYRot()));  d.ps.translate(-.5, -.5, -.5);
                float lift = be.speed <= 0 ? 0 : (ang * 1.7f % 360) / 360 * 18;
                 d.ps.translate(.5, .75, .4);  d.ps.mulPose(Axis.XP.rotationDegrees(-lift));  d.ps.translate(-.5, -.75, -.4);
                d.box(log, 7, 11, 0, 9, 13, 14, 0xffffff, light); d.box(log, 7, 11, 14, 9, 13, 26, 0xffffff, light);
                d.box(Draw.sprite("minecraft:block/iron_block"), 5, 8, 21, 11, 15, 27, 0xffffff, light);
            }
             d.ps.popPose();
        }
    static void oven(Deep.OvenBE be, float pt, Draw d, int light) {
        Direction f = be.getBlockState().getValue(Homeware.FACING), side = f.getClockWise();
        for (int i = 0; i < 4; i++) { double u = i % 2 == 0 ? -.16 : .16, in = i < 2 ? .28 : .02; d.item(be.items.get(i), light, .5 + side.getStepX() * u + f.getStepX() * in, .36, .5 + side.getStepZ() * u + f.getStepZ() * in, .3f, true, 0); }
    }
    static void display(Homeware.DisplayBE be, float pt, Draw d, int light) {
        Direction f = be.getBlockState().getValue(Homeware.FACING), side = f.getCounterClockWise(); int k = be.kind(); double back = k == 0 ? -.25 : k == 1 ? -.36 : 0;
        for (int i = 0; i < 4; i++) {
            double u = i % 2 == 0 ? -.24 : .24, y = k == 0 ? (i < 2 ? .28 : .78) : i < 2 ? .26 : .74;
            d.item(be.items.get(i), light, .5 + side.getStepX() * u + f.getStepX() * back, y, .5 + side.getStepZ() * u + f.getStepZ() * back, k == 0 ? .38f : .46f, false, 180 - f.toYRot());
        }
    }
    static void crate(Homeware.CrateBE be, float pt, Draw d, int light) {
        Direction f = be.getBlockState().getValue(Homeware.FACING); int l = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(f));
        d.item(be.kind, l, .5 + f.getStepX() * .51, .5, .5 + f.getStepZ() * .51, .5f, false, 180 - f.toYRot());
    }
    static void trough(Homeware.TroughBE be, float pt, Draw d, int light) {
        if (be.amount == 0) return; 
        if (be.getBlockState().is(Homeware.NEST.get())) for (int i = 0; i < Math.min(5, be.amount); i++) { float x = 5 + i % 3 * 2.4f, z = 6 + i / 3 * 2.6f; d.box(Draw.sprite("white"), x, 3, z, x + 1.8f, 5.4f, z + 1.8f, 0xead9b8, light); }
        else d.box(Draw.sprite("thatch"), 2.5f, 2, 2.5f, 13.5f, 2.5f + be.amount / 64f * 4, 13.5f, 0xffffff, light);
    }
    static void press(Cellar.PressBE be, float pt, Draw d, int light) {
         TextureAtlasSprite log = Draw.sprite("minecraft:block/stripped_oak_log");
        float y = 9 - be.turns; d.box(log, 4, y, 4, 12, y + 1.5f, 12, 0xffffff, light); d.box(log, 7, y + 1, 7, 9, 16, 9, 0xffffff, light);
        if (be.ready > 0) d.box(Draw.sprite("white"), 2.5f, 1.5f, 2.5f, 13.5f, 1.8f + be.ready * .3f, 13.5f, switch (be.juice) { case "berry_juice" -> 0x8c2440; case "honey" -> 0xe8a52a; default -> 0xd9a03c; }, light);
        d.item(be.in, light, .5, .3, .5, .5f, true, 0);
    }
}
