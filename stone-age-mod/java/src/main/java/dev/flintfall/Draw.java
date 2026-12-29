package dev.flintfall;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Notes down the boxes and items a block shows, so they can be drawn a moment later. */
public final class Draw {
    public final PoseStack ps = new PoseStack();
    record Face(float[] at, int color, int light, float nx, float ny, float nz) {}
    record Shown(ItemStackRenderState item, PoseStack.Pose pose, int light) {}
    final List<Face> faces = new ArrayList<>();
    final List<Shown> items = new ArrayList<>();
    final BlockEntity be;
    Draw(BlockEntity be) { this.be = be; }

    static TextureAtlasSprite sprite(Identifier r) { return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS).getSprite(r); }
    static TextureAtlasSprite sprite(String r) { return sprite(r.contains(":") ? Identifier.parse(r) : Flintfall.id("block/" + r)); }

    /** A box measured in sixteenths of a block. */
    void box(TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, int light) {
        float k = 1 / 16f;
        float[][] f = {
            {0,1,0, x0,y1,z0, x0,y1,z1, x1,y1,z1, x1,y1,z0}, {0,-1,0, x0,y0,z1, x0,y0,z0, x1,y0,z0, x1,y0,z1},
            {0,0,-1, x1,y1,z0, x1,y0,z0, x0,y0,z0, x0,y1,z0}, {0,0,1, x0,y1,z1, x0,y0,z1, x1,y0,z1, x1,y1,z1},
            {-1,0,0, x0,y1,z0, x0,y0,z0, x0,y0,z1, x0,y1,z1}, {1,0,0, x1,y1,z1, x1,y0,z1, x1,y0,z0, x1,y1,z0}};
        Vector3f p = new Vector3f();
        for (float[] q : f) {
            float shade = q[1] > 0 ? 1 : q[1] < 0 ? .5f : q[2] != 0 ? .8f : .6f;
            int c = 0xff000000 | (int) ((rgb >> 16 & 255) * shade) << 16 | (int) ((rgb >> 8 & 255) * shade) << 8 | (int) ((rgb & 255) * shade);
            float[] at = new float[20];
            for (int i = 0; i < 4; i++) {
                float x = q[3 + i * 3], y = q[4 + i * 3], z = q[5 + i * 3], u = q[0] != 0 ? z : x, w = q[1] != 0 ? z : 16 - y;
                ps.last().pose().transformPosition(x * k, y * k, z * k, p);
                at[i * 5] = p.x; at[i * 5 + 1] = p.y; at[i * 5 + 2] = p.z;
                at[i * 5 + 3] = s.getU(Mth.clamp(u * k, .004f, .996f)); at[i * 5 + 4] = s.getV(Mth.clamp(w * k, .004f, .996f));
            }
            Vector3f n = ps.last().transformNormal(q[0], q[1], q[2], new Vector3f());
            faces.add(new Face(at, c, light, n.x, n.y, n.z));
        }
    }
    void cells(TextureAtlasSprite s, long m, float y, float h, float inset, int rgb, int light) {
        for (int i = 0; i < 64; i++) if ((m >>> i & 1) != 0) { int x = i % 8 * 2, z = i / 8 * 2; box(s, x + inset, y, z + inset, x + 2 - inset, y + h, z + 2 - inset, rgb, light); }
    }
    void item(ItemStack s, int light, double x, double y, double z, float scale, boolean flat, float spin) {
        if (s.isEmpty()) return;
        ps.pushPose(); ps.translate(x, y, z);
        if (spin != 0) ps.mulPose(Axis.YP.rotationDegrees(spin));
        if (flat) ps.mulPose(Axis.XP.rotationDegrees(90));
        ps.scale(scale, scale, scale);
        var r = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(r, s, ItemDisplayContext.FIXED, be.getLevel(), null, 0);
        items.add(new Shown(r, ps.last().copy(), light));
        ps.popPose();
    }

    interface Scene<T extends BlockEntity> { void draw(T be, float pt, Draw d, int light); }
    static class State extends BlockEntityRenderState { Draw d; }

    static <T extends BlockEntity> BlockEntityRendererProvider<T, State> of(Scene<T> scene) { return of(scene, 64, false); }
    static <T extends BlockEntity> BlockEntityRendererProvider<T, State> of(Scene<T> scene, int far, boolean big) {
        return c -> new BlockEntityRenderer<T, State>() {
            @Override public State createRenderState() { return new State(); }
            @Override public void extractRenderState(T be, State to, float pt, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay cracks) {
                BlockEntityRenderer.super.extractRenderState(be, to, pt, camera, cracks);
                to.d = new Draw(be);
                if (be.getLevel() != null) scene.draw(be, pt, to.d, to.lightCoords);
            }
            @Override public void submit(State at, PoseStack ps, SubmitNodeCollector to, CameraRenderState camera) {
                Draw d = at.d; if (d == null) return;
                if (!d.faces.isEmpty()) to.submitCustomGeometry(ps, RenderTypes.cutoutMovingBlock(), (p, v) -> {
                    for (Face f : d.faces) for (int i = 0; i < 4; i++) {
                        float[] a = f.at; int k = i * 5;
                        v.addVertex(p, a[k], a[k + 1], a[k + 2]).setColor(f.color).setUv(a[k + 3], a[k + 4]).setLight(f.light).setNormal(p, f.nx, f.ny, f.nz);
                    }
                });
                for (Shown s : d.items) {
                    ps.pushPose(); ps.mulPose(s.pose.pose());
                    s.item.submit(ps, to, s.light, OverlayTexture.NO_OVERLAY, 0);
                    ps.popPose();
                }
            }
            @Override public boolean shouldRenderOffScreen() { return big; }
            @Override public int getViewDistance() { return far; }
        };
    }
}
