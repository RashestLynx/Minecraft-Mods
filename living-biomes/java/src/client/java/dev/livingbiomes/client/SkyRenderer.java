package dev.livingbiomes.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.livingbiomes.GroundPayload;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Blocky clouds, their rain, and the numbers. */
final class SkyRenderer {
    private static final int NUMBER_RANGE = 96;

    static void render(WorldRenderContext context) {
        if (!Sky.isActive()) return;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = context.matrixStack();
        Camera camera = context.camera();
        Vec3 eye = camera.getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float time = context.world().getGameTime() % 24000 + partial;
        float light = Mth.clamp(context.world().getSkyDarken(partial), 0.25f, 1);

        // RenderType.debugQuads: plain coloured, translucent, visible from both sides.
        VertexConsumer quads = buffers.getBuffer(RenderType.debugQuads());
        for (Sky.Puff p : Sky.PUFFS.values()) {
            double x = p.x(partial) - eye.x, y = p.y(partial) - eye.y, z = p.z(partial) - eye.z;
            float r = (float) Math.sqrt(x * x + z * z);
            if (context.frustum() != null && !context.frustum().isVisible(new AABB(
                x + eye.x - 7, p.ground, z + eye.z - 7, x + eye.x + 7, y + eye.y + 10, z + eye.z + 7))) continue;
            float alpha = 0.92f * Mth.clamp((288 - r) / 60, 0, 1);
            // Fly into a cloud and it thins out instead of filling the screen.
            alpha *= Mth.clamp((float) (Math.sqrt(x * x + (y + 3) * (y + 3) + z * z) - 8) / 12, 0, 1);
            if (alpha <= 0) continue;
            pose.pushPose();
            pose.translate(x, y, z);
            Matrix4f m = pose.last().pose();
            if (p.rain > 0) rain(quads, m, p, y + eye.y, time, alpha, light);
            if (p.fill > 0) filling(quads, m, p, y + eye.y, time, alpha, light);
            cloud(quads, m, p.level, alpha, light);
            pose.popPose();
        }
        buffers.endBatch(RenderType.debugQuads());

        if (LivingBiomesClient.numbers) {
            for (Sky.Puff p : Sky.PUFFS.values()) {
                double x = p.x(partial), y = p.y(partial) + 9 + p.level * 0.35, z = p.z(partial);
                if (eye.distanceToSqr(x, y, z) < NUMBER_RANGE * NUMBER_RANGE)
                    text(pose, buffers, camera, Integer.toString(p.level), x, y, z, 0.3f, 0xFFFFFF, 1);
            }
            groundNumbers(pose, buffers, camera);
            for (Sky.Popup p : Sky.POPUPS) {
                float age = (p.age + partial) / Sky.POPUP_TICKS;
                text(pose, buffers, camera, p.text, p.x, p.y + age * 2, p.z, p.text.startsWith("+") ? 0.1f : 0.2f, p.color, 1 - age);
            }
            buffers.endBatch();
        }
    }

    private static void groundNumbers(PoseStack pose, MultiBufferSource buffers, Camera camera) {
        GroundPayload g = Sky.ground;
        if (g == null) return;
        int size = GroundPayload.SIZE;
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int m = g.moisture()[z * size + x];
                if (m == 15) continue;
                text(pose, buffers, camera, Integer.toString(m), (g.cellX() + x) * 4 + 2, g.height()[z * size + x] + 2.4,
                    (g.cellZ() + z) * 4 + 2, 0.13f, m == 0 ? 0x999999 : 0xFFFFFF, 1);
            }
        }
    }

    /** White when nearly empty, slate blue and taller when full. */
    private static void cloud(VertexConsumer v, Matrix4f m, int level, float alpha, float light) {
        float full = level / 8f;
        float r = Mth.lerp(full, 1f, 0.42f) * light, g = Mth.lerp(full, 1f, 0.50f) * light, b = Mth.lerp(full, 1f, 0.70f) * light;
        float h = 2 + full * 2;
        box(v, m, -6, 0, -4, 6, h, 4, r, g, b, alpha);
        box(v, m, -4, h, -3, 5, h + 1.6f, 3, r, g, b, alpha);
        box(v, m, -1.5f, h + 1.6f, -2, 2.5f, h + 3, 2, r, g, b, alpha);
    }

    private static void rain(VertexConsumer v, Matrix4f m, Sky.Puff p, double cloudY, float time, float alpha, float light) {
        float floor = (float) (p.ground + 1 - cloudY);
        if (floor >= 0) return;
        for (int i = 0; i < 28; i++) {
            float x = ((i * 37) % 100) / 100f * 10 - 5, z = ((i * 61) % 100) / 100f * 7 - 3.5f;
            float length = 5 + i % 4 * 2;
            float top = -((time * 1.6f + i * 13.7f) % -floor);
            streak(v, m, x, z, 0.05f, Math.max(floor, top - length), top, 0.75f * light, 0.85f * light, light, alpha * 0.55f);
        }
    }

    /** Sea water climbing into the cloud. */
    private static void filling(VertexConsumer v, Matrix4f m, Sky.Puff p, double cloudY, float time, float alpha, float light) {
        float floor = (float) (p.ground + 1 - cloudY);
        for (int i = 0; i < 3; i++) {
            float y = floor + (time * 1.2f - i * 5) % -floor;
            if (y < floor || y > -1) continue;
            box(v, m, -0.6f, y, -0.6f, 0.6f, y + 1.2f, 0.6f, 0.2f * light, 0.45f * light, 0.95f * light, alpha);
        }
    }

    private static void streak(VertexConsumer v, Matrix4f m, float x, float z, float w, float y0, float y1, float r, float g, float b, float a) {
        quad(v, m, x - w, y0, z, x + w, y0, z, x + w, y1, z, x - w, y1, z, r, g, b, a);
        quad(v, m, x, y0, z - w, x, y0, z + w, x, y1, z + w, x, y1, z - w, r, g, b, a);
    }

    private static void box(VertexConsumer v, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b, float a) {
        quad(v, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        quad(v, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.7f, g * 0.7f, b * 0.7f, a);
        quad(v, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r * 0.85f, g * 0.85f, b * 0.85f, a);
        quad(v, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.85f, g * 0.85f, b * 0.85f, a);
        quad(v, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.92f, g * 0.92f, b * 0.92f, a);
        quad(v, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r * 0.92f, g * 0.92f, b * 0.92f, a);
    }

    private static void quad(VertexConsumer v, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, float r, float g, float b, float a) {
        v.addVertex(m, ax, ay, az).setColor(r, g, b, a);
        v.addVertex(m, bx, by, bz).setColor(r, g, b, a);
        v.addVertex(m, cx, cy, cz).setColor(r, g, b, a);
        v.addVertex(m, dx, dy, dz).setColor(r, g, b, a);
    }

    private static void text(PoseStack pose, MultiBufferSource buffers, Camera camera, String s, double x, double y, double z,
                             float scale, int rgb, float alpha) {
        int a = (int) (alpha * 255);
        // The font treats near-zero alpha as fully opaque.
        if (a < 8) return;
        Font font = Minecraft.getInstance().font;
        Vec3 eye = camera.getPosition();
        pose.pushPose();
        pose.translate(x - eye.x, y - eye.y, z - eye.z);
        pose.mulPose(camera.rotation());
        pose.scale(scale, -scale, scale);
        font.drawInBatch8xOutline(net.minecraft.network.chat.Component.literal(s).getVisualOrderText(), -font.width(s) / 2f, -4,
            FastColor.ARGB32.color(a, rgb), FastColor.ARGB32.color(a, 0x101010), pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
