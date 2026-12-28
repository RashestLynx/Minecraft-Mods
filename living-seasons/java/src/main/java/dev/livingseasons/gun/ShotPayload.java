package dev.livingseasons.gun;

import dev.livingseasons.LivingSeasons;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Somebody fired, so that everybody near sees the fire at the end of the barrel. */
public record ShotPayload(int who) implements CustomPacketPayload {
	public static final Type<ShotPayload> TYPE = new Type<>(LivingSeasons.id("shot"));
	public static final StreamCodec<ByteBuf, ShotPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, ShotPayload::who, ShotPayload::new);

	public static void register() {
		PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
	}

	/** Whoever fires has seen it already. */
	static void tell(Entity who) {
		for (ServerPlayer p : PlayerLookup.tracking(who)) if (p != who && ServerPlayNetworking.canSend(p, TYPE)) ServerPlayNetworking.send(p, new ShotPayload(who.getId()));
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
