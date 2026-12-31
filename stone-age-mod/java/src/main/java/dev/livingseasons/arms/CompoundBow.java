package dev.livingseasons.arms;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import org.jspecify.annotations.Nullable;

/** Its wheels store more than a bent stick does: the arrow is half as fast again, and goes where it is aimed. */
public class CompoundBow extends BowItem {
	public static final float FASTER = 1.5F;

	public CompoundBow(Properties props) {
		super(props);
	}

	@Override
	protected void shootProjectile(LivingEntity who, Projectile arrow, int i, float power, float stray, float angle, @Nullable LivingEntity at) {
		super.shootProjectile(who, arrow, i, power * FASTER, stray * 0.2F, angle, at);
	}

	@Override
	public int getDefaultProjectileRange() {
		return 24;
	}
}
