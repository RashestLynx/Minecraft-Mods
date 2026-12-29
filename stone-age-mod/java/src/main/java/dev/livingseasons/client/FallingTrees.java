package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.livingseasons.core.Topple;
import dev.livingseasons.net.TopplePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/** Trees on their way down, drawn from the blocks they stood there with. */
class FallingTrees {
	private record Part(BlockPos at, BlockState state, List<BakedQuad> quads, float r, float g, float b, int light) {
	}

	private static class Tree {
		final ClientLevel level;
		final Topple fall;
		final float[] swing;
		final List<Part> parts;
		int age;

		Tree(ClientLevel level, Topple fall, List<Part> parts) {
			this.level = level;
			this.fall = fall;
			this.parts = parts;
			swing = fall.swing();
		}

		float lean(float partial) {
			int last = swing.length - 1, now = Math.min(age, last);
			return Mth.lerp(partial, swing[now], swing[Math.min(now + 1, last)]);
		}
	}

	private static final List<Tree> TREES = new ArrayList<>();

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(TopplePayload.TYPE, (payload, context) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.level != null) TREES.add(new Tree(mc.level, payload.topple(), parts(mc, payload)));
		});
		WorldRenderEvents.BEFORE_ENTITIES.register(context -> {
			if (TREES.isEmpty()) return;
			Minecraft mc = Minecraft.getInstance();
			Vec3 eye = mc.gameRenderer.getMainCamera().position();
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			PoseStack ps = context.matrices();
			for (Tree t : TREES) {
				if (t.level != mc.level) continue;
				Topple f = t.fall;
				double px = f.cut().getX() + 0.5 + f.dx() * 0.5, pz = f.cut().getZ() + 0.5 + f.dz() * 0.5;
				ps.pushPose();
				ps.translate(px - eye.x, f.cut().getY() - eye.y, pz - eye.z);
				ps.mulPose(new Quaternionf().rotationAxis(t.lean(partial), f.dz(), 0, -f.dx()));
				context.commandQueue().submitCustomGeometry(ps, RenderTypes.cutoutMovingBlock(), (pose, to) -> {
					PoseStack in = new PoseStack();
					in.last().set(pose);
					for (Part p : t.parts) {
						in.pushPose();
						in.translate(p.at.getX() - px, p.at.getY() - f.cut().getY(), p.at.getZ() - pz);
						for (BakedQuad q : p.quads) {
							float shade = q.shade() ? t.level.getShade(q.direction(), true) : 1;
							boolean tint = q.isTinted();
							to.putBulkData(in.last(), q, shade * (tint ? p.r : 1), shade * (tint ? p.g : 1), shade * (tint ? p.b : 1), 1, p.light, OverlayTexture.NO_OVERLAY);
						}
						in.popPose();
					}
				});
				ps.popPose();
			}
		});
	}

	/** Only the faces that can be seen: a big tree has thousands. */
	private static List<Part> parts(Minecraft mc, TopplePayload tree) {
		java.util.Map<BlockPos, BlockState> all = new java.util.LinkedHashMap<>();
		for (int i = 0; i + 1 < tree.blocks().size(); i += 2) all.put(TopplePayload.unpack(tree.cut(), tree.blocks().get(i)), Block.stateById(tree.blocks().get(i + 1)));
		List<Part> out = new ArrayList<>();
		RandomSource random = RandomSource.create();
		all.forEach((p, s) -> {
			if (s.getRenderShape() != RenderShape.MODEL) return;
			List<BakedQuad> quads = new ArrayList<>();
			random.setSeed(s.getSeed(p));
			for (BlockModelPart m : mc.getBlockRenderer().getBlockModel(s).collectParts(random)) {
				for (Direction d : Direction.values()) if (!hidden(s, all.get(p.relative(d)))) quads.addAll(m.getQuads(d));
				quads.addAll(m.getQuads(null));
			}
			if (quads.isEmpty()) return;
			int c = mc.getBlockColors().getColor(s, mc.level, p, 0);
			out.add(new Part(p, s, quads, (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, light(mc.level, p)));
		});
		return out;
	}

	private static boolean hidden(BlockState s, BlockState beside) {
		return beside != null && (beside.canOcclude() || beside.is(s.getBlock()));
	}

	/** Blocks that are still there when this arrives are dark inside, so the brightest side counts. */
	private static int light(ClientLevel level, BlockPos p) {
		int sky = 0, lamp = 0;
		for (Direction d : Direction.values()) {
			int l = LevelRenderer.getLightColor(level, p.relative(d));
			sky = Math.max(sky, l >> 20 & 15);
			lamp = Math.max(lamp, l >> 4 & 15);
		}
		return sky << 20 | lamp << 4;
	}

	static void tick(Minecraft mc, ClientLevel level) {
		TREES.removeIf(t -> {
			if (t.level != level) return true;
			if (++t.age < t.swing.length + Topple.LIES) return false;
			// Not every leaf: that would be more dust than anybody can see through.
			int every = 1 + t.parts.size() / 90, i = 0;
			for (Part p : t.parts) if (i++ % every == 0) {
				BlockPos q = BlockPos.containing(t.fall.at(p.at, t.fall.stop()));
				if (q.closerToCenterThan(mc.gameRenderer.getMainCamera().position(), 48)) level.addDestroyBlockEffect(q, p.state);
			}
			return true;
		});
	}
}
