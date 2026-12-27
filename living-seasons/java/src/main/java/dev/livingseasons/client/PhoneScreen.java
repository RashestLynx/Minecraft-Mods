package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.core.SeasonClock;
import dev.livingseasons.core.Thermometer;
import dev.livingseasons.item.Phone;
import dev.livingseasons.mixin.client.SpecialModelRenderersAccessor;
import dev.livingseasons.world.Seasonal;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/** The phone in your hand. The top left corner of its screen always shows the season, how warm it is and where the wind blows. */
public class PhoneScreen implements SpecialModelRenderer<PhoneScreen.Reading> {
	/** The phone in pixels of its own, and its thickness. */
	private static final int W = 120, H = 228, DEEP = 9;
	private static final float PIXEL = 1F / H;
	/** Where the dial sits on the pictures of the screen, and how big it is. */
	private static final int DIAL_X = 9, DIAL_Y = 10, DIAL = 32;
	private static final int EDGE = 0xFF1A1C24;
	private static final int[] COLORS = {0xFF7EDC5A, 0xFFFFD84A, 0xFFFF8A3C, 0xFF9FE4F6};
	private static final Identifier BACK = texture("back"), MARK = texture("mark"), ARROW = texture("arrow");

	public record Reading(int month, int turn, int day, int part, int wind, Component line, String time, Component date, Component coming) {
	}

	/** The air around you as the thermometer has it: that takes a moment to follow. */
	private static double degrees = Double.NaN;

	private static Identifier texture(String name) {
		return LivingSeasons.id("textures/item/phone_" + name + ".png");
	}

	public static void register() {
		SpecialModelRenderersAccessor.livingSeasons$types().put(LivingSeasons.id("phone"), Unbaked.CODEC);
	}

	public record Unbaked() implements SpecialModelRenderer.Unbaked {
		static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

		@Override
		public SpecialModelRenderer<?> bake(BakingContext context) {
			return new PhoneScreen();
		}

		@Override
		public MapCodec<Unbaked> type() {
			return CODEC;
		}
	}

	// ---------------------------------------------------------------- what it measures

	private static boolean seasons(ClientLevel level, BlockPos at) {
		return level.dimension() == Level.OVERWORLD && Seasonal.is(level.getBiome(at).value());
	}

	public static void tick(Minecraft mc, ClientLevel level) {
		if (mc.player == null) return;
		Vec3 at = mc.player.position();
		BlockPos p = mc.player.blockPosition();
		SeasonClock clock = SeasonClock.current;
		boolean snowy = !clock.freezing(p.getY()) && !clock.flurry() && level.getBiome(p).value().getPrecipitationAt(p, level.getSeaLevel()) == Biome.Precipitation.SNOW;
		boolean roof = !level.canSeeSky(BlockPos.containing(mc.player.getEyePosition()));
		double t = Thermometer.outside(clock, at.y, snowy, level.getDayTime(), level.getRainLevel(1));
		// Walls keep out some of the cold and some of the heat.
		if (roof) t += (12 - t) * 0.25;
		t += Hearths.warmth(level, at, roof);
		if (roof) t = Math.min(t, 28);
		degrees = Double.isNaN(degrees) || Math.abs(t - degrees) > 40 ? t : Mth.lerp(0.03, degrees, t);
	}

	/** The sun comes up at six. */
	private static String time(long dayTime) {
		long minutes = Math.floorMod(dayTime + 6000, 24000L) * 60 / 1000 / 10 * 10;
		return String.format(java.util.Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
	}

	/** Which way the wind blows as you see it, in sixteenths of a turn clockwise from straight ahead. */
	private static int wind(Minecraft mc) {
		SeasonClock c = SeasonClock.current;
		double to = Math.toDegrees(Math.atan2(-c.windX(), c.windZ()));
		return Math.floorMod(Math.round((float) (to - mc.player.getYRot()) / 22.5F), 16);
	}

	@Override
	public Reading extractArgument(ItemStack stack) {
		SeasonClock clock = SeasonClock.current;
		double year = SeasonClock.wrap(clock.year());
		int turn = (int) (year * 12);
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return null;
		Component line;
		if (!seasons(mc.level, mc.player.blockPosition())) line = Component.translatable(mc.level.dimension() == Level.OVERWORLD ? "living_seasons.phone.warm" : "living_seasons.phone.elsewhere").withStyle(ChatFormatting.GRAY);
		else {
			boolean f = stack.has(Phone.FAHRENHEIT);
			double t = Double.isNaN(degrees) ? 0 : degrees;
			line = Component.literal((f ? Thermometer.fahrenheit(t) : Math.round(t)) + (f ? "°F" : "°C")).withStyle(s -> s.withColor(Math.round(t) < 0 ? 0x9FE4F6 : 0xFFFFFF));
		}
		return new Reading(clock.month(), turn, clock.dayOfSeason(), Math.min(68, clock.dayOfSeason() * 69 / 92), wind(mc), line, time(mc.level.getDayTime()), Component.literal(clock.date()), coming(clock));
	}

	/** How long until the ground freezes, or thaws, in the valley. Null in between. */
	private static Component coming(SeasonClock clock) {
		double y = SeasonClock.wrap(clock.year()), left = clock.dormant(66) ? (4.12 - y) % 4 : 2.88 - y;
		if (!clock.dormant(66) && (y < 2.5 || left < 0)) return null;
		return Component.translatable("living_seasons.phone." + (clock.dormant(66) ? "thaw" : "winter"), Math.max(1, Math.round(left / 4 * 365)));
	}

	// ---------------------------------------------------------------- how it looks

	@Override
	public void getExtents(Consumer<Vector3fc> out) {
		float w = W * PIXEL / 2, d = DEEP * PIXEL / 2;
		for (int i = 0; i < 8; i++) out.accept(new Vector3f(0.5F + ((i & 1) == 0 ? -w : w), (i & 2) >> 1, 0.5F + ((i & 4) == 0 ? -d : d)));
	}

	@Override
	public void submit(Reading r, ItemDisplayContext context, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
		if (r == null) return;
		pose.pushPose();
		pose.translate(0.5F, 0.5F, 0.5F);
		pose.scale(PIXEL, -PIXEL, PIXEL);
		float x = -W / 2F, y = -H / 2F;
		body(pose, out, light);
		// The screen shines by itself.
		int lit = LightTexture.pack(15, LightTexture.sky(light));
		pose.translate(0, 0, DEEP / 2F);
		quad(pose, out, texture("screen_" + r.month), lit, x, y, W, H, 0, 0, 1, 1, -1);
		pose.translate(0, 0, 0.15F);
		// A year goes once around the dial, clockwise from the top, and a mark shows today.
		double a = (r.turn + 0.5) / 48 * 2 * Math.PI;
		float mx = x + DIAL_X + DIAL / 2F + (float) Math.sin(a) * 13.3F, my = y + DIAL_Y + DIAL / 2F - (float) Math.cos(a) * 13.3F;
		quad(pose, out, MARK, lit, mx - 2.5F, my - 2.5F, 5, 5, 0, 0, 1, 1, -1);
		Font font = Minecraft.getInstance().font;
		int season = r.month / 3;
		float left = x + DIAL_X + DIAL + 4, top = y + DIAL_Y + 3, room = W / 2F - 8 - left;
		Component name = Component.translatable("living_seasons.phone.season." + season).withStyle(s -> s.withColor(COLORS[season] & 0xFFFFFF))
			.append(Component.translatable("living_seasons.phone.day", r.day).withStyle(s -> s.withColor(0xD0D6E0)));
		text(font, name, left, top, 0.9F, room, false, pose, out, lit);
		float wide = text(font, r.line, left, top + 11, 0.9F, room - 11, false, pose, out, lit);
		// The wind, as you see it from where you stand.
		pose.pushPose();
		pose.translate(left + wide + 7, top + 14, 0);
		pose.mulPose(Axis.ZP.rotationDegrees(r.wind * 22.5F));
		quad(pose, out, ARROW, lit, -4, -4, 8, 8, 0, 0, 1, 1, -1);
		pose.popPose();
		// How far the season is, a piece for each month.
		float piece = (room - 2) / 3;
		for (int i = 0; i < 3; i++) {
			float done = Math.clamp(r.part / 23F - i, 0, 1), from = left + i * (piece + 1);
			fill(pose, out, lit, from + piece * done, top + 23, piece * (1 - done), 0xFF10141F);
			fill(pose, out, lit, from, top + 23, piece * done, COLORS[season]);
		}
		// Dark on the pale skies of winter.
		int ink = season == 3 ? 0x2A3A52 : 0xFFFFFF;
		text(font, Component.literal(r.time).withStyle(s -> s.withColor(ink)), 0, y + 72, 3, W - 24, true, pose, out, lit);
		text(font, r.date.copy().withStyle(s -> s.withColor(ink)), 0, y + 100, 1, W - 24, true, pose, out, lit);
		if (r.coming != null) text(font, r.coming.copy().withStyle(s -> s.withColor(ink)), 0, y + 112, 1, W - 24, true, pose, out, lit);
		pose.popPose();
	}

	/** Returns how wide it came out. Longer words in other languages still have to fit. */
	private static float text(Font font, Component c, float x, float y, float size, float room, boolean middle, PoseStack pose, SubmitNodeCollector out, int light) {
		float s = Math.min(size, room / Math.max(1, font.width(c))), wide = font.width(c) * s;
		pose.pushPose();
		pose.translate(middle ? x - wide / 2 : x, y, 0);
		pose.scale(s, s, 1);
		out.submitText(pose, 0, 0, c.getVisualOrderText(), false, Font.DisplayMode.NORMAL, light, -1, 0, 0);
		pose.popPose();
		return wide;
	}

	private static void fill(PoseStack pose, SubmitNodeCollector out, int light, float x, float y, float w, int color) {
		if (w <= 0) return;
		// A white pixel in the middle of the mark.
		quad(pose, out, MARK, light, x, y, w, 2, 0.48F, 0.48F, 0.52F, 0.52F, color);
	}

	private static void quad(PoseStack pose, SubmitNodeCollector out, Identifier texture, int light, float x, float y, float w, float h, float u0, float v0, float u1, float v1, int color) {
		out.submitCustomGeometry(pose, RenderTypes.text(texture), (p, buffer) -> {
			buffer.addVertex(p, x, y, 0).setColor(color).setUv(u0, v0).setLight(light);
			buffer.addVertex(p, x, y + h, 0).setColor(color).setUv(u0, v1).setLight(light);
			buffer.addVertex(p, x + w, y + h, 0).setColor(color).setUv(u1, v1).setLight(light);
			buffer.addVertex(p, x + w, y, 0).setColor(color).setUv(u1, v0).setLight(light);
		});
	}

	/** The back, and the rim around the rounded corners. */
	private static void body(PoseStack pose, SubmitNodeCollector out, int light) {
		pose.pushPose();
		pose.translate(0, 0, -DEEP / 2F);
		pose.mulPose(Axis.YP.rotationDegrees(180));
		quad(pose, out, BACK, light, -W / 2F, -H / 2F, W, H, 0, 0, 1, 1, -1);
		pose.popPose();
		out.submitCustomGeometry(pose, RenderTypes.text(MARK), (p, b) -> {
			float z = DEEP / 2F, px = 0, py = 0;
			int steps = 6;
			for (int i = 0; i <= 4 * (steps + 1); i++) {
				int corner = i / (steps + 1) % 4;
				double a = Math.toRadians(corner * 90 + (i % (steps + 1)) * 90.0 / steps);
				float qx = (corner == 0 || corner == 3 ? 1 : -1) * (W / 2F - 13) + (float) Math.cos(a) * 12.8F;
				float qy = (corner < 2 ? 1 : -1) * (H / 2F - 13) + (float) Math.sin(a) * 12.8F;
				if (i > 0) side(p, b, light, qy < 0 && py < 0 ? 0xFF4A4E58 : EDGE, px, py, qx, qy, z);
				px = qx;
				py = qy;
			}
		});
	}

	/** One piece of the rim, seen from either side. */
	private static void side(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer b, int light, int c, float x0, float y0, float x1, float y1, float z) {
		float[][] at = {{x0, y0, z}, {x0, y0, -z}, {x1, y1, -z}, {x1, y1, z}, {x1, y1, z}, {x1, y1, -z}, {x0, y0, -z}, {x0, y0, z}};
		for (float[] v : at) b.addVertex(p, v[0], v[1], v[2]).setColor(c).setUv(0.5F, 0.5F).setLight(light);
	}
}
