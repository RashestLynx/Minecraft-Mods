package dev.livingseasons.client;

import dev.livingseasons.arms.Down;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.world.entity.Entity;

/** How far over somebody is, for all that draws it. */
public final class Falling {
	public static final RenderStateDataKey<Float> OVER = RenderStateDataKey.create(() -> "living_seasons:over"), SHAKES = RenderStateDataKey.create(() -> "living_seasons:shakes");

	private Falling() {
	}

	public static float over(Entity e, float partial) {
		Down.Fall f = e == null ? null : e.getAttached(Down.FALL);
		return f == null ? 0 : Down.over(f, e.level().getGameTime() + partial);
	}

	public static boolean shakes(Entity e) {
		Down.Fall f = e.getAttached(Down.FALL);
		return f != null && !f.asleep();
	}
}
