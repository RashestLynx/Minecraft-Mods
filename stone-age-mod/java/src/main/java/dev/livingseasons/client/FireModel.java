package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.mixin.client.SpecialModelRenderersAccessor;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/** Fire that shines by itself: a star across the end of the barrel and three flames along it. In the space of the gun's picture, 16 pixels to 1. */
public record FireModel(float x, float y, float wide, float length) implements NoDataSpecialModelRenderer {
	private static final Identifier STAR = LivingSeasons.id("textures/item/gun_fire_star.png"), FLAME = LivingSeasons.id("textures/item/gun_fire_flame.png");

	public static void register() {
		SpecialModelRenderersAccessor.livingSeasons$types().put(LivingSeasons.id("gun_fire"), Unbaked.CODEC);
	}

	public record Unbaked(float x, float y, float wide, float length) implements SpecialModelRenderer.Unbaked {
		static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.FLOAT.fieldOf("x").forGetter(Unbaked::x), Codec.FLOAT.fieldOf("y").forGetter(Unbaked::y),
			Codec.FLOAT.fieldOf("wide").forGetter(Unbaked::wide), Codec.FLOAT.fieldOf("length").forGetter(Unbaked::length)).apply(i, Unbaked::new));

		@Override
		public SpecialModelRenderer<?> bake(BakingContext context) {
			return new FireModel(x / 16, y / 16, wide / 16, length / 16);
		}

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}
	}

	@Override
	public void getExtents(Consumer<Vector3fc> out) {
		for (int i = 0; i < 8; i++) out.accept(new Vector3f(x + (i & 1) * length, y + ((i & 2) - 1) * wide / 2, 0.5F + ((i & 4) / 2 - 1) * wide / 2));
	}

	@Override
	public void submit(ItemDisplayContext context, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
		pose.pushPose();
		pose.translate(x, y, 0.5F);
		// Never the same twice.
		pose.mulPose(Axis.XP.rotationDegrees(Util.getMillis() / 40 * 47 % 360));
		float w = wide / 2, tall = length * 0.3F;
		quad(pose, out, STAR, new float[][]{{0.03F, w, -w}, {0.03F, -w, -w}, {0.03F, -w, w}, {0.03F, w, w}});
		for (int i = 0; i < 3; i++) {
			quad(pose, out, FLAME, new float[][]{{0, tall, 0}, {0, -tall, 0}, {length, -tall, 0}, {length, tall, 0}});
			pose.mulPose(Axis.XP.rotationDegrees(60));
		}
		pose.popPose();
	}

	/** Seen from both sides. */
	private static void quad(PoseStack pose, SubmitNodeCollector out, Identifier texture, float[][] at) {
		out.submitCustomGeometry(pose, RenderTypes.text(texture), (p, b) -> {
			for (int i : new int[]{0, 1, 2, 3, 3, 2, 1, 0}) b.addVertex(p, at[i][0], at[i][1], at[i][2]).setColor(-1).setUv(i > 1 ? 1 : 0, i == 1 || i == 2 ? 1 : 0).setLight(LightTexture.FULL_BRIGHT);
		});
	}
}
