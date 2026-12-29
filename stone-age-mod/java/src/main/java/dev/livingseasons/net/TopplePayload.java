package dev.livingseasons.net;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.core.Topple;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** A tree starts to fall. Two numbers for each block: where it stood, and what it is. */
public record TopplePayload(BlockPos cut, float dx, float dz, int high, float stop, List<Integer> blocks) implements CustomPacketPayload {
	public static final Type<TopplePayload> TYPE = new Type<>(LivingSeasons.id("topple"));
	public static final StreamCodec<ByteBuf, TopplePayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, TopplePayload::cut,
		ByteBufCodecs.FLOAT, TopplePayload::dx,
		ByteBufCodecs.FLOAT, TopplePayload::dz,
		ByteBufCodecs.VAR_INT, TopplePayload::high,
		ByteBufCodecs.FLOAT, TopplePayload::stop,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(4096)), TopplePayload::blocks,
		TopplePayload::new);

	public static int pack(BlockPos cut, BlockPos p) {
		return p.getX() - cut.getX() + 32 << 14 | p.getZ() - cut.getZ() + 32 << 8 | p.getY() - cut.getY() + 32;
	}

	public static BlockPos unpack(BlockPos cut, int n) {
		return cut.offset((n >> 14 & 63) - 32, (n & 255) - 32, (n >> 8 & 63) - 32);
	}

	public Topple topple() {
		return new Topple(cut, dx, dz, high, stop);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
