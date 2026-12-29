package dev.livingseasons.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** How a cut tree tips over: around the edge of its stump, slowly at first and then faster and faster. The same on both sides. */
public record Topple(BlockPos cut, float dx, float dz, int high, float stop) {
	/** Ticks it lies there in one piece before it breaks up. */
	public static final int LIES = 5;

	/** How far it leans at every tick, in radians, until it lies. */
	public float[] swing() {
		double pull = 0.06 / Math.clamp(high, 5, 20), lean = 0.04, speed = 0.01;
		float[] all = new float[400];
		int n = 0;
		while (n < all.length - 1 && lean < stop) {
			all[n++] = (float) lean;
			speed += pull * Math.sin(lean);
			lean += speed;
		}
		all[n++] = stop;
		return java.util.Arrays.copyOf(all, n);
	}

	/** Where something of the tree is once it leans that far. */
	public Vec3 at(double x, double y, double z, double lean) {
		double px = cut.getX() + 0.5 + dx * 0.5, pz = cut.getZ() + 0.5 + dz * 0.5;
		double along = (x - px) * dx + (z - pz) * dz, up = y - cut.getY();
		double far = along * Math.cos(lean) + up * Math.sin(lean) - along;
		return new Vec3(x + dx * far, cut.getY() + up * Math.cos(lean) - along * Math.sin(lean), z + dz * far);
	}

	public Vec3 at(BlockPos p, double lean) {
		return at(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, lean);
	}
}
