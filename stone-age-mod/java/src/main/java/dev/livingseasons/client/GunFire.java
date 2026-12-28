package dev.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import dev.livingseasons.LivingSeasons;
import dev.livingseasons.gun.Gun;
import dev.livingseasons.gun.Guns;
import dev.livingseasons.gun.ShotPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** The fire at the end of a barrel and the gun jumping back in the hand. */
public class GunFire {
	/** Milliseconds the fire shows, and until the gun is back in its place. */
	private static final long FLASH = 70, KICK = 160;
	private static final Map<Integer, Long> SHOTS = new HashMap<>();

	public static void register() {
		FireModel.register();
		RangeSelectItemModelProperties.ID_MAPPER.put(LivingSeasons.id("gun_fire"), Fire.MAP_CODEC);
		Gun.fired = who -> shot(who.getId());
		ClientPlayNetworking.registerGlobalReceiver(ShotPayload.TYPE, (payload, context) -> shot(payload.who()));
	}

	public static void shot(int who) {
		if (SHOTS.size() > 200) SHOTS.clear();
		SHOTS.put(who, Util.getMillis());
	}

	private static long since(Entity who) {
		return Util.getMillis() - SHOTS.getOrDefault(who.getId(), -100000L);
	}

	/** From 1 right after a shot down to 0. */
	public static float kick(Entity who) {
		float f = 1 - since(who) / (float) KICK;
		return f <= 0 ? 0 : f * f;
	}

	/** Pushes the gun back into the hand and its barrel up. */
	public static void push(PoseStack pose, Entity who, ItemStack gun) {
		float k = kick(who);
		if (k <= 0) return;
		float heavy = Math.min(2, 0.3F + Gun.kick(gun, null) * 0.7F);
		pose.translate(0, 0.03F * k * heavy, 0.16F * k * heavy);
		pose.mulPose(Axis.XP.rotationDegrees(5 * k * heavy));
	}

	/** 1 while there is fire. A suppressor hides it. */
	public record Fire() implements RangeSelectItemModelProperty {
		public static final MapCodec<Fire> MAP_CODEC = MapCodec.unit(new Fire());

		@Override
		public float get(ItemStack gun, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
			Entity who = owner == null ? null : owner.asLivingEntity();
			if (who == null || since(who) > FLASH || Guns.on(gun, "muzzle").equals("suppressor")) return 0;
			return 1;
		}

		@Override
		public MapCodec<Fire> type() {
			return MAP_CODEC;
		}
	}
}
