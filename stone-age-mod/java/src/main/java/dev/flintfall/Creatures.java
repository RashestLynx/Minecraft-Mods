package dev.flintfall;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.animal.polarbear.PolarBearModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.model.monster.spider.SpiderModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;

/** Flintfall's creatures. Textures are laid out in material patches: coat, second coat, eyes, accent. */
final class Creatures {
    static final int[] COAT = {0, 0}, SECOND = {64, 0}, EYE = {96, 0}, ACCENT = {96, 16};
    static ModelLayerLocation layer(String n) { return new ModelLayerLocation(Flintfall.id(n), "main"); }
    /** Adds boxes to one part; every box is {patch, x, y, z, w, h, d}. */
    static PartDefinition part(PartDefinition root, String n, float px, float py, float pz, Object[]... boxes) {
        CubeListBuilder b = CubeListBuilder.create(); for (Object[] q : boxes) { int[] m = (int[]) q[0]; float[] f = (float[]) q[1]; b.texOffs(m[0], m[1]).addBox(f[0], f[1], f[2], f[3], f[4], f[5]); }
        return root.addOrReplaceChild(n, b, PartPose.offset(px, py, pz));
    }
    static Object[] b(int[] m, float... f) { return new Object[]{m, f}; }
    static void legs(PartDefinition r, float x, float y, float z, float w, float h) { for (int i = 0; i < 4; i++) part(r, "leg" + i, i % 2 == 0 ? -x : x, y, i < 2 ? -z : z, b(SECOND, -w / 2, 0, -w / 2, w, h, w)); }
    static LayerDefinition ringtail() {
        var m = new MeshDefinition(); var r = m.getRoot(); legs(r, 1.6f, 20, 3, 2, 4); part(r, "body", 0, 15.5f, 0, b(COAT, -3, 0, -5, 6, 5, 10));
        part(r, "head", 0, 16, -5, b(COAT, -3, -2, -4, 6, 4, 4), b(SECOND, -3.1f, -1, -4.1f, 6.2f, 2, 2), b(ACCENT, -1, 0, -6, 2, 2, 2), b(EYE, -.5f, 0, -6.3f, 1, 1, 1), b(ACCENT, -2, -.7f, -4.4f, 1, 1, 1), b(ACCENT, 1, -.7f, -4.4f, 1, 1, 1), b(COAT, -3, -4, -2, 2, 2, 1), b(COAT, 1, -4, -2, 2, 2, 1));
        part(r, "tail", 0, 17, 5, b(COAT, -1.5f, -1.5f, 0, 3, 3, 2), b(SECOND, -1.6f, -1.6f, 2, 3.2f, 3, 2), b(COAT, -1.5f, -1.5f, 4, 3, 3, 2), b(SECOND, -1.6f, -1.6f, 6, 3.2f, 3, 2), b(COAT, -1, -1, 8, 2, 2, 1)); return LayerDefinition.create(m, 128, 64);
    }
    static LayerDefinition clatterling() {
        var m = new MeshDefinition(); var r = m.getRoot(); for (int i = 0; i < 6; i++) part(r, "leg" + i, i % 2 == 0 ? -3 : 3, 20, -3 + i / 2 * 3, b(SECOND, i % 2 == 0 ? -4 : 0, 0, -.5f, 4, 1, 1), b(SECOND, i % 2 == 0 ? -4.5f : 3.5f, 0, -.5f, 1, 4, 1));
        part(r, "body", 0, 16, 0, b(COAT, -4, 1, -4, 8, 4, 9), b(ACCENT, -4.5f, -.2f, -3, 4, 3, 8), b(ACCENT, .5f, -.2f, -3, 4, 3, 8), b(SECOND, -.5f, -1.5f, -2, 1, 2, 6)); part(r, "head", 0, 19, -4, b(COAT, -2.5f, -2, -3, 5, 4, 3), b(EYE, -2, -1.2f, -3.3f, 1, 1, 1), b(EYE, 1, -1.2f, -3.3f, 1, 1, 1), b(ACCENT, -2, 1, -6, 1, 1, 3), b(ACCENT, 1, 1, -6, 1, 1, 3)); return LayerDefinition.create(m, 128, 64);
    }
    static LayerDefinition watchlight() {
        var m = new MeshDefinition(); var r = m.getRoot(); part(r, "body", 0, 14, 0, b(COAT, -5, -9, -5, 10, 2, 10), b(COAT, -3, -11, -3, 6, 2, 6), b(COAT, -5, 5, -5, 10, 2, 10), b(SECOND, -5, -7, -5, 1, 12, 1), b(SECOND, 4, -7, -5, 1, 12, 1), b(SECOND, -5, -7, 4, 1, 12, 1), b(SECOND, 4, -7, 4, 1, 12, 1), b(EYE, -3, -5, -3, 6, 8, 6));
        for (int i = 0; i < 4; i++) { var p = part(r, "leg" + i, 0, 14, 0, b(ACCENT, -4, -6, -5.6f, 3.5f, 10, 1), b(ACCENT, .5f, -6, -5.6f, 3.5f, 10, 1)); } part(r, "tail", 0, 21, 0, b(SECOND, -.5f, 0, -.5f, 1, 5, 1), b(SECOND, -3.5f, 0, 2.5f, 1, 3, 1), b(SECOND, 2.5f, 0, -3.5f, 1, 4, 1)); return LayerDefinition.create(m, 128, 64);
    }
    static LayerDefinition weaver() {
        var m = new MeshDefinition(); var r = m.getRoot();
        part(r, "body", 0, -4, 0, b(COAT, -4, -8, -2.5f, 8, 12, 5), b(COAT, -5, 4, -3.5f, 10, 7, 7), b(COAT, -6, 11, -4.5f, 12, 6, 9), b(SECOND, -4.5f, 17, -3.5f, 2, 7, 2), b(SECOND, -1, 17, -1, 2, 9, 2), b(SECOND, 2.5f, 17, 1.5f, 2, 6, 2), b(SECOND, 2, 17, -3.5f, 2, 5, 2), b(SECOND, -4, 17, 1.5f, 2, 8, 2), b(ACCENT, -1, -5, -3, 2, 10, 1));
        part(r, "head", 0, -12, 0, b(SECOND, -3, -8, -3, 6, 8, 6), b(COAT, -4, -9, -3.5f, 8, 3, 8), b(COAT, -4, -7, 0, 8, 9, 4), b(EYE, -2, -4.5f, -3.3f, 1, 2, 1), b(EYE, 1, -4.5f, -3.3f, 1, 2, 1), b(ACCENT, -3.5f, -14, -1, 1, 6, 1), b(ACCENT, -.5f, -16, -1, 1, 8, 1), b(ACCENT, 2.5f, -14, -1, 1, 6, 1));
        for (int i = 0; i < 6; i++) { int s = i % 2 == 0 ? -1 : 1; part(r, "leg" + i, s * 4, -11 + i / 2 * 3, 0, b(SECOND, s < 0 ? -9 : 0, -.75f, -.75f, 9, 1.5f, 1.5f), b(SECOND, s < 0 ? -10 : 8.5f, -.75f, -8, 1.5f, 1.5f, 8), b(ACCENT, s < 0 ? -9.8f : 8.8f, -.4f, -11, 1, 1, 3)); }
        return LayerDefinition.create(m, 128, 64);
    }
    static class Model extends EntityModel<LivingEntityRenderState> {
        final String kind; final ModelPart[] legs;
        Model(ModelPart r, String k) { super(r); kind = k; int n = 0; while (r.hasChild("leg" + n)) n++; legs = new ModelPart[n]; for (int i = 0; i < n; i++) legs[i] = r.getChild("leg" + i); }
        @Override public void setupAnim(LivingEntityRenderState e) {
            super.setupAnim(e);
            float a = e.walkAnimationPos, amt = e.walkAnimationSpeed, age = e.ageInTicks, yaw = e.yRot, pitch = e.xRot;
            if (kind.equals("watchlight")) { for (int i = 0; i < 4; i++) legs[i].yRot = Mth.HALF_PI * i + age * .02f; root.getChild("body").yRot = age * .02f; root.getChild("tail").zRot = Mth.sin(age * .08f) * .12f; return; }
            if (kind.equals("pale_weaver")) { var w = root.getChild("head"); w.yRot = yaw * Mth.DEG_TO_RAD; w.xRot = pitch * Mth.DEG_TO_RAD; for (int i = 0; i < 6; i++) { int s = i % 2 == 0 ? -1 : 1; legs[i].zRot = s * ((1 - i / 2) * -.45f + Mth.sin(age * .11f + i * 1.3f) * .22f); legs[i].yRot = s * Mth.cos(age * .09f + i) * .25f; } root.y = Mth.sin(age * .06f) * 1.5f; return; }
            var h = root.getChild("head"); h.yRot = yaw * Mth.DEG_TO_RAD * .8f; h.xRot = pitch * Mth.DEG_TO_RAD * .7f;
            for (int i = 0; i < legs.length; i++) { float s = Mth.cos(a * .6662f + ((i % 4 == 0 || i % 4 == 3) ? 0 : Mth.PI)) * amt; if (legs.length == 6) legs[i].yRot = s * .7f + (1 - i / 2) * (i % 2 == 0 ? -.35f : .35f); else legs[i].xRot = s * 1.1f; }
            if (root.hasChild("tail")) { var t = root.getChild("tail"); t.yRot = Mth.sin(age * .12f) * .25f; if (kind.equals("ringtail")) t.xRot = .35f; }
        }
    }
    static Identifier skin(String n) { return Flintfall.id("textures/entity/" + n + ".png"); }
    static <T extends Mob> void add(EntityType<T> t, String n, float shadow, boolean bright) {
        EntityRendererRegistry.register(t, c -> new MobRenderer<T, LivingEntityRenderState, Model>(c, new Model(c.bakeLayer(layer(n)), n), shadow) {
            @Override public LivingEntityRenderState createRenderState() { return new LivingEntityRenderState(); }
            @Override public Identifier getTextureLocation(LivingEntityRenderState x) { return skin(n); }
            @Override protected int getBlockLightLevel(T x, BlockPos p) { return bright ? 15 : super.getBlockLightLevel(x, p); }
            @Override protected void scale(LivingEntityRenderState x, PoseStack ps) { if (x.isBaby) ps.scale(.55f, .55f, .55f); }
        });
    }
    static class Walking extends HumanoidRenderState { boolean angry; }
    static class Rusty extends HumanoidModel<Walking> {
        Rusty(ModelPart r) { super(r); }
        @Override public void setupAnim(Walking e) {
            super.setupAnim(e);
            // A stooped walk with arms hanging low, reaching out when it attacks.
            body.xRot = .45f; body.z = -5; body.y = 1.4f; head.z = -5; head.y = 1.4f;
            for (var arm : new ModelPart[]{rightArm, leftArm}) { arm.z = -4; arm.y = 3; if (e.angry) arm.xRot = -1.2f + Mth.sin(e.ageInTicks * .15f) * .15f; }
        }
    }
    static <T extends Wilds.Rustwalker> void rusty(EntityType<T> t, String n) {
        EntityRendererRegistry.register(t, c -> new HumanoidMobRenderer<T, Walking, Rusty>(c, new Rusty(c.bakeLayer(ModelLayers.ZOMBIE)), .5f) {
            @Override public Walking createRenderState() { return new Walking(); }
            @Override public void extractRenderState(T e, Walking s, float pt) { super.extractRenderState(e, s, pt); s.angry = e.isAggressive(); }
            @Override public Identifier getTextureLocation(Walking s) { return skin(n); }
        });
    }
    static class TraderState extends HumanoidRenderState { int kind; }
    static class SpearState extends EntityRenderState { float yaw, pitch; final ItemStackRenderState item = new ItemStackRenderState(); }
    static class SpearRenderer extends EntityRenderer<SpearEntity, SpearState> {
        SpearRenderer(EntityRendererProvider.Context c) { super(c); }
        @Override public SpearState createRenderState() { return new SpearState(); }
        @Override public void extractRenderState(SpearEntity e, SpearState s, float pt) {
            super.extractRenderState(e, s, pt); s.yaw = e.getYRot(pt); s.pitch = e.getXRot(pt);
            net.minecraft.client.Minecraft.getInstance().getItemModelResolver().updateForNonLiving(s.item, e.shown(), ItemDisplayContext.NONE, e);
        }
        @Override public void submit(SpearState s, PoseStack ps, SubmitNodeCollector to, CameraRenderState camera) {
            ps.pushPose(); ps.mulPose(Axis.YP.rotationDegrees(s.yaw - 90)); ps.mulPose(Axis.ZP.rotationDegrees(s.pitch - 45)); ps.scale(1.3f, 1.3f, 1.3f);
            s.item.submit(ps, to, s.lightCoords, OverlayTexture.NO_OVERLAY, 0); ps.popPose(); super.submit(s, ps, to, camera);
        }
    }
    static class RiftRenderer extends EntityRenderer<Deep.Rift, EntityRenderState> {
        RiftRenderer(EntityRendererProvider.Context c) { super(c); }
        @Override public EntityRenderState createRenderState() { return new EntityRenderState(); }
        @Override public void submit(EntityRenderState e, PoseStack ps, SubmitNodeCollector to, CameraRenderState camera) {
            float t = e.ageInTicks; ps.pushPose(); ps.translate(0, 1.3 + Mth.sin(t * .05f) * .1, 0); ps.mulPose(camera.orientation);
            for (int k = 0; k < 2; k++) {
                ps.pushPose(); ps.translate(0, 0, k * .05); ps.mulPose(Axis.ZP.rotationDegrees(t * (k == 0 ? 1.5f : -2.3f))); float s = (k == 0 ? 1.4f : 1f) + Mth.sin(t * .11f + k) * .08f;
                float[][] q = {{-s, -s, 0, 1}, {s, -s, 1, 1}, {s, s, 1, 0}, {-s, s, 0, 0}};
                to.submitCustomGeometry(ps, RenderTypes.entityTranslucentEmissive(skin("rift")), (p, v) -> { for (float[] c : q) v.addVertex(p, c[0], c[1], 0).setColor(255, 255, 255, 230).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1); });
                ps.popPose();
            }
            ps.popPose();
        }
    }
    static void register() {
        EntityModelLayerRegistry.registerModelLayer(layer("ringtail"), Creatures::ringtail); EntityModelLayerRegistry.registerModelLayer(layer("clatterling"), Creatures::clatterling);
        EntityModelLayerRegistry.registerModelLayer(layer("watchlight"), Creatures::watchlight); EntityModelLayerRegistry.registerModelLayer(layer("pale_weaver"), Creatures::weaver);
        add(Beasts.RINGTAIL.get(), "ringtail", .3f, false); add(Beasts.CLATTERLING.get(), "clatterling", .35f, false); add(Beasts.WATCHLIGHT.get(), "watchlight", .3f, true); add(Frost.WEAVER.get(), "pale_weaver", .6f, true);
        rusty(Wilds.RUSTWALKER.get(), "rustwalker"); rusty(Story.WARDEN.get(), "rust_warden"); rusty(Deep.SLINGER.get(), "rust_slinger");
        EntityRendererRegistry.register(Story.TRADER.get(), c -> new HumanoidMobRenderer<Story.Trader, TraderState, HumanoidModel<TraderState>>(c, new HumanoidModel<>(c.bakeLayer(ModelLayers.ZOMBIE)), .5f) {
            @Override public TraderState createRenderState() { return new TraderState(); }
            @Override public void extractRenderState(Story.Trader e, TraderState s, float pt) { super.extractRenderState(e, s, pt); s.kind = e.kind(); }
            @Override public Identifier getTextureLocation(TraderState s) { return skin("trader_" + s.kind); }
        });
        EntityRendererRegistry.register(Deep.BEAR.get(), c -> new MobRenderer<Deep.Bear, PolarBearRenderState, PolarBearModel>(c, new PolarBearModel(c.bakeLayer(ModelLayers.POLAR_BEAR)), .9f) {
            @Override public PolarBearRenderState createRenderState() { return new PolarBearRenderState(); }
            @Override public void extractRenderState(Deep.Bear e, PolarBearRenderState s, float pt) { super.extractRenderState(e, s, pt); s.standScale = e.getStandingAnimationScale(pt); }
            @Override protected void scale(PolarBearRenderState s, PoseStack ps) { if (s.isBaby) ps.scale(.55f, .55f, .55f); }
            @Override public Identifier getTextureLocation(PolarBearRenderState s) { return skin("brown_bear"); }
        });
        EntityRendererRegistry.register(Deep.MITE.get(), c -> new MobRenderer<Deep.Mite, LivingEntityRenderState, SpiderModel>(c, new SpiderModel(c.bakeLayer(ModelLayers.SPIDER)), .5f) {
            @Override public LivingEntityRenderState createRenderState() { return new LivingEntityRenderState(); }
            @Override public Identifier getTextureLocation(LivingEntityRenderState s) { return skin("rust_mite"); }
        });
        EntityRendererRegistry.register(Deep.RIFT.get(), RiftRenderer::new); EntityRendererRegistry.register(Flintfall.SPEAR.get(), SpearRenderer::new);
    }
}
