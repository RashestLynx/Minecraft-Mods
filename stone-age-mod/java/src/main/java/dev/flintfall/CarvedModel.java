package dev.flintfall;

import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A chiseled block: the little cubes that are left, in the look of the block they were cut from. */
record CarvedModel(BlockStateModel plain) implements BlockStateModel {
    static void register() { ModelLoadingPlugin.register(c -> c.modifyBlockModelAfterBake().register((model, at) -> at.state().is(Chisel.CARVED.get()) ? new CarvedModel(model) : model)); }
    static BlockStateModel of(BlockState s) { return Minecraft.getInstance().getBlockRenderer().getBlockModel(s); }

    @Override public void emitQuads(QuadEmitter to, BlockAndTintGetter view, BlockPos pos, BlockState s, RandomSource random, Predicate<Direction> hidden) {
        if (!(view.getBlockEntityRenderData(pos) instanceof Chisel.Look l)) return;
        var src = of(l.src()); var parts = src.collectParts(random); var layer = ItemBlockRenderTypes.getChunkRenderType(l.src());
        for (var dir : Direction.values()) {
            TextureAtlasSprite sp = src.particleIcon();
            for (var p : parts) { var q = p.getQuads(dir); if (!q.isEmpty()) { sp = q.getFirst().sprite(); break; } }
            int ax = dir.getAxis().ordinal(), step = dir.getAxisDirection().getStep();
            for (int k = 0; k < 8; k++) { // merge neighbouring visible faces in each slice into bigger ones
                boolean[][] on = new boolean[8][8];
                for (int a = 0; a < 8; a++) for (int b = 0; b < 8; b++) { int[] c = cell(ax, k, a, b), n = cell(ax, k + step, a, b); on[a][b] = Chisel.at(l.cells(), c[0], c[1], c[2]) && !Chisel.at(l.cells(), n[0], n[1], n[2]); }
                for (int a = 0; a < 8; a++) for (int b = 0; b < 8; b++) {
                    if (!on[a][b]) continue;
                    int b1 = b + 1, a1 = a + 1; while (b1 < 8 && on[a][b1]) b1++;
                    grow: while (a1 < 8) { for (int q = b; q < b1; q++) if (!on[a1][q]) break grow; a1++; }
                    for (int p = a; p < a1; p++) for (int q = b; q < b1; q++) on[p][q] = false;
                    int[] lo = cell(ax, k, a, b), hi = cell(ax, k, a1 - 1, b1 - 1);
                    boolean edge = k == (step > 0 ? 7 : 0); if (edge && hidden.test(dir)) continue;
                    quad(to, dir, lo[0] / 8f, lo[1] / 8f, lo[2] / 8f, (hi[0] + 1) / 8f, (hi[1] + 1) / 8f, (hi[2] + 1) / 8f);
                    to.spriteBake(sp, MutableQuadView.BAKE_LOCK_UV); to.color(-1, -1, -1, -1).renderLayer(layer).cullFace(edge ? dir : null).emit();
                }
            }
        }
    }
    static int[] cell(int ax, int k, int a, int b) { return ax == 0 ? new int[]{k, a, b} : ax == 1 ? new int[]{a, k, b} : new int[]{a, b, k}; }
    static void quad(QuadEmitter to, Direction d, float x0, float y0, float z0, float x1, float y1, float z1) {
        float[] q = switch (d) {
            case UP -> new float[]{x0,y1,z0, x0,y1,z1, x1,y1,z1, x1,y1,z0}; case DOWN -> new float[]{x0,y0,z1, x0,y0,z0, x1,y0,z0, x1,y0,z1};
            case NORTH -> new float[]{x1,y1,z0, x1,y0,z0, x0,y0,z0, x0,y1,z0}; case SOUTH -> new float[]{x0,y1,z1, x0,y0,z1, x1,y0,z1, x1,y1,z1};
            case WEST -> new float[]{x0,y1,z0, x0,y0,z0, x0,y0,z1, x0,y1,z1}; default -> new float[]{x1,y1,z1, x1,y0,z1, x1,y0,z0, x1,y1,z0}; };
        for (int i = 0; i < 4; i++) to.pos(i, q[i * 3], q[i * 3 + 1], q[i * 3 + 2]);
        to.nominalFace(d);
    }
    @Override public void collectParts(RandomSource random, List<BlockModelPart> parts) { of(Blocks.STONE.defaultBlockState()).collectParts(random, parts); }
    @Override public TextureAtlasSprite particleIcon() { return plain.particleIcon(); }
    @Override public TextureAtlasSprite particleSprite(BlockAndTintGetter view, BlockPos pos, BlockState s) { return view.getBlockEntityRenderData(pos) instanceof Chisel.Look l ? of(l.src()).particleIcon() : plain.particleIcon(); }
}
