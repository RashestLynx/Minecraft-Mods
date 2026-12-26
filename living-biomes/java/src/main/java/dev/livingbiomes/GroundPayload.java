package dev.livingbiomes;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Moisture of the cells around a player, for the floating numbers. 15 means water or unknown. */
public record GroundPayload(int cellX, int cellZ, byte[] moisture, short[] height) implements CustomPacketPayload {
    public static final int RADIUS = 8, SIZE = RADIUS * 2 + 1;

    public static final Type<GroundPayload> TYPE = new Type<>(LivingBiomes.id("ground"));
    public static final StreamCodec<FriendlyByteBuf, GroundPayload> CODEC = CustomPacketPayload.codec(GroundPayload::write, GroundPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeInt(cellX);
        buf.writeInt(cellZ);
        buf.writeBytes(moisture);
        for (short h : height) buf.writeShort(h);
    }

    private static GroundPayload read(FriendlyByteBuf buf) {
        int x = buf.readInt(), z = buf.readInt();
        byte[] m = new byte[SIZE * SIZE];
        buf.readBytes(m);
        short[] h = new short[SIZE * SIZE];
        for (int i = 0; i < h.length; i++) h[i] = buf.readShort();
        return new GroundPayload(x, z, m, h);
    }

    @Override
    public Type<GroundPayload> type() { return TYPE; }
}
