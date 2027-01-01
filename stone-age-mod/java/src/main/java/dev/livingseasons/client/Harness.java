package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.drive.Cart;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.animal.equine.DonkeyModel;
import net.minecraft.client.model.animal.equine.HorseModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EquineRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * What ties horses to a wagon: a collar and straps on each, traces from there to the wagon, and reins from the bit in its
 * mouth, wherever it holds its head, to the hands of who drives. With nobody there the reins lie on the front board.
 */
public class Harness {
	/** On somebody who holds the reins. */
	public static final RenderStateDataKey<Boolean> REINS = RenderStateDataKey.create(() -> "living_seasons:reins");

	/** Where the gear goes, and which straps there are, all as seen from the wagon. */
	record Look(List<Matrix4f> gear, List<Strap> straps) {
	}

	private record Strap(Vector3f from, Vector3f to, float wide, float sag) {
	}

	private static final RenderType LEATHER = RenderTypes.entityCutoutNoCull(LivingSeasons.id("textures/entity/harness_strap.png"));
	private static final RenderType GEAR = RenderTypes.entityCutoutNoCull(LivingSeasons.id("textures/entity/harness.png"));
	private static final int PIECES = 8;

	private final ModelPart gear;
	private final HorseModel horse;
	private final DonkeyModel donkey, mule;

	Harness(EntityRendererProvider.Context c) {
		gear = c.bakeLayer(VehicleClient.HARNESS);
		horse = new HorseModel(c.bakeLayer(ModelLayers.HORSE));
		donkey = new DonkeyModel(c.bakeLayer(ModelLayers.DONKEY));
		mule = new DonkeyModel(c.bakeLayer(ModelLayers.MULE));
	}

	/** Arms held out, a little to the middle. */
	public static void pose(PlayerModel m) {
		m.rightArm.xRot = m.leftArm.xRot = -1.05F;
		m.rightArm.yRot = -0.2F;
		m.leftArm.yRot = 0.2F;
		m.rightArm.zRot = m.leftArm.zRot = 0;
	}

	private static Vector3f at(PoseStack ps, float x, float y, float z) {
		return ps.last().pose().transformPosition(new Vector3f(x / 16, y / 16, z / 16));
	}

	/** Where a living thing is drawn, seen from the wagon. */
	private static PoseStack place(VehicleClient.State s, LivingEntityRenderState l, float size) {
		PoseStack ps = new PoseStack();
		ps.translate(l.x - s.x, l.y - s.y, l.z - s.z);
		ps.mulPose(Axis.YP.rotationDegrees(180 - l.bodyRot));
		ps.scale(-size, -size, size);
		ps.translate(0, -1.501F, 0);
		return ps;
	}

	/** The left and the right hand of whoever drives. */
	private static Vector3f @Nullable [] hands(Cart c, VehicleClient.State s, float partial) {
		if (!(c.getFirstPassenger() instanceof AbstractClientPlayer p)) return null;
		var r = Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(p);
		AvatarRenderState l = r.createRenderState(p, partial);
		PlayerModel m = r.getModel();
		m.setupAnim(l);
		PoseStack ps = place(s, l, l.scale * 0.9375F);
		m.root().translateAndRotate(ps);
		Vector3f[] both = new Vector3f[2];
		for (int i = 0; i < 2; i++) {
			ps.pushPose();
			(i == 0 ? m.leftArm : m.rightArm).translateAndRotate(ps);
			both[i] = at(ps, i == 0 ? 1 : -1, 9.5F, 0);
			ps.popPose();
		}
		return both;
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	Look look(Cart c, VehicleClient.State s, float partial) {
		Look look = new Look(new ArrayList<>(), new ArrayList<>());
		PoseStack wagon = new PoseStack();
		VehicleClient.Drawn.place(s, wagon);
		Vector3f[] hands = c.isWagon() ? hands(c, s, partial) : null;
		for (int n = 0; n < c.needs(); n++) {
			AbstractHorse h = c.puller(n);
			if (h == null || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(h) instanceof LivingEntityRenderer r) || !(r.createRenderState(h, partial) instanceof EquineRenderState l)) continue;
			EntityModel m = h.getType() == EntityType.HORSE ? horse : h.getType() == EntityType.MULE ? mule : donkey;
			m.setupAnim(l);
			PoseStack ps = place(s, l, l.scale);
			m.root().translateAndRotate(ps);
			look.gear.add(new Matrix4f(ps.last().pose()));
			for (int i = 0; i < 2; i++) {
				int side = i == 0 ? 1 : -1;
				look.straps.add(new Strap(at(ps, side * 7.5F, 7, -12), c.isWagon() ? at(wagon, (n == 0 ? 12 : -12) + side * 7, 11, c.isChariot() ? -9 : -22) : at(wagon, side * 9, 12, -13), 0.05F, 0.04F));
				// Who rides it has reins of their own.
				if (h.isVehicle()) continue;
				ps.pushPose();
				m.root().getChild("head_parts").translateAndRotate(ps);
				Vector3f bit = at(ps, side * 2.5F, -8, -6);
				ps.popPose();
				look.straps.add(new Strap(bit, hands != null ? hands[i] : c.isChariot() ? at(wagon, side * 4, -1, -8) : c.isWagon() ? at(wagon, side * 4, 3, -19) : at(ps, side * 5, 1, -12), 0.018F, c.isWagon() ? 0.18F : 0.06F));
			}
		}
		return look;
	}

	void submit(Look look, PoseStack ps, SubmitNodeCollector to, int light) {
		for (Matrix4f at : look.gear) {
			ps.pushPose();
			ps.mulPose(at);
			to.submitModelPart(gear, ps, GEAR, light, OverlayTexture.NO_OVERLAY, null);
			ps.popPose();
		}
		to.submitCustomGeometry(ps, LEATHER, (pose, out) -> {
			for (Strap s : look.straps) draw(s, pose, out, light);
		});
	}

	/** A strap with four sides that hangs through a little. */
	private static void draw(Strap s, PoseStack.Pose pose, VertexConsumer out, int light) {
		Vector3f way = new Vector3f(s.to).sub(s.from);
		if (way.lengthSquared() < 1e-4) return;
		Vector3f side = new Vector3f(way).cross(0, 1, 0);
		if (side.lengthSquared() < 1e-5) side.set(1, 0, 0);
		side.normalize();
		Vector3f up = new Vector3f(side).cross(way).normalize();
		Vector3f[] corners = new Vector3f[4];
		for (int i = 0; i < 4; i++) corners[i] = new Vector3f(side).mul(i == 0 || i == 3 ? -s.wide : s.wide).add(new Vector3f(up).mul(i < 2 ? s.wide : -s.wide));
		for (int k = 0; k < PIECES; k++) {
			Vector3f a = along(s, way, k), b = along(s, way, k + 1);
			for (int i = 0; i < 4; i++) {
				Vector3f p = corners[i], q = corners[(i + 1) % 4], face = i == 0 ? up : i == 1 ? side : i == 2 ? new Vector3f(up).negate() : new Vector3f(side).negate();
				point(pose, out, a, p, face, 0, k, light);
				point(pose, out, a, q, face, 1, k, light);
				point(pose, out, b, q, face, 1, k + 1, light);
				point(pose, out, b, p, face, 0, k + 1, light);
			}
		}
	}

	private static Vector3f along(Strap s, Vector3f way, int k) {
		float t = (float) k / PIECES;
		return new Vector3f(way).mul(t).add(s.from).sub(0, s.sag * 4 * t * (1 - t), 0);
	}

	private static void point(PoseStack.Pose pose, VertexConsumer out, Vector3f at, Vector3f off, Vector3f face, int u, int v, int light) {
		out.addVertex(pose, at.x + off.x, at.y + off.y, at.z + off.z).setColor(-1).setUv(u, (float) v / PIECES).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, face.x, face.y, face.z);
	}
}
