package dev.livingseasons.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.livingseasons.invent.Photos;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.List;

/** What the photo camera sees: the middle of the screen without hands and bars, in the grays that a map knows. */
public final class Shutter {
	private record Gray(byte id, float light) {
	}

	private static List<Gray> grays;
	private static int opens;
	private static boolean hidden;

	private Shutter() {
	}

	static void register() {
		Photos.shutter = () -> {
			if (opens > 0) return;
			hidden = Minecraft.getInstance().options.hideGui;
			Minecraft.getInstance().options.hideGui = true;
			opens = 4;
		};
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (opens == 0 || --opens > 0) return;
			Screenshot.takeScreenshot(mc.getMainRenderTarget(), img -> {
				mc.options.hideGui = hidden;
				try (img) {
					byte[] seen = develop(img);
					if (mc.getConnection() != null && ClientPlayNetworking.canSend(Photos.Taken.TYPE)) ClientPlayNetworking.send(new Photos.Taken(seen));
				}
			});
		});
	}

	private static List<Gray> grays() {
		if (grays != null) return grays;
		List<Gray> all = new ArrayList<>();
		for (int i = 1; i < 64; i++) for (MapColor.Brightness b : MapColor.Brightness.values()) {
			MapColor c = MapColor.byId(i);
			if (c == MapColor.NONE) continue;
			int rgb = c.calculateARGBColor(b), r = rgb >> 16 & 255, g = rgb >> 8 & 255, u = rgb & 255;
			if (Math.max(r, Math.max(g, u)) - Math.min(r, Math.min(g, u)) <= 12) all.add(new Gray(c.getPackedId(b), (r + g + u) / 3F));
		}
		return grays = all;
	}

	/** Dots of two grays make one in between. */
	public static byte[] develop(NativeImage img) {
		int n = Photos.SIZE, side = Math.min(img.getWidth(), img.getHeight()), left = (img.getWidth() - side) / 2, top = (img.getHeight() - side) / 2;
		float[] light = new float[n * n];
		float low = 255, high = 0;
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
			int x0 = left + x * side / n, x1 = Math.max(x0 + 1, left + (x + 1) * side / n), y0 = top + y * side / n, y1 = Math.max(y0 + 1, top + (y + 1) * side / n);
			double sum = 0;
			for (int j = y0; j < y1; j++) for (int i = x0; i < x1; i++) {
				int c = img.getPixel(i, j);
				sum += (c >> 16 & 255) * 0.3 + (c >> 8 & 255) * 0.59 + (c & 255) * 0.11;
			}
			float v = (float) (sum / ((x1 - x0) * (y1 - y0)));
			light[y * n + x] = v;
			low = Math.min(low, v);
			high = Math.max(high, v);
		}
		float wide = Math.max(40, high - low);
		byte[] out = new byte[n * n];
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
			float want = 12 + (light[y * n + x] - low) / wide * 240;
			want += ((x * 2 + y * 3) % 4 - 1.5F) * 1.2F;
			Gray best = grays().getFirst();
			for (Gray g : grays()) if (Math.abs(g.light - want) < Math.abs(best.light - want)) best = g;
			out[y * n + x] = best.id;
		}
		return out;
	}
}
