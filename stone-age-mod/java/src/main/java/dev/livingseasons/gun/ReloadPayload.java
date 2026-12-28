package dev.livingseasons.gun;

import dev.livingseasons.LivingSeasons;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** The player pressed the key that reloads. */
public record ReloadPayload() implements CustomPacketPayload {
	public static final Type<ReloadPayload> TYPE = new Type<>(LivingSeasons.id("reload"));
	public static final StreamCodec<ByteBuf, ReloadPayload> CODEC = StreamCodec.unit(new ReloadPayload());

	public static void register() {
		PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> {
			ItemStack s = context.player().getMainHandItem();
			if (s.getItem() instanceof Gun g) g.reload(context.player(), s);
		});
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
