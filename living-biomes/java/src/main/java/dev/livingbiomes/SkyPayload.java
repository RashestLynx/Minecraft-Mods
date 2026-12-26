package dev.livingbiomes;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/** Clouds near a player, plus the day and wind. {@code ticks} is how long clouds take to reach these positions. */
public record SkyPayload(boolean active, int day, int windX, int windZ, int ticks, List<Puff> clouds) implements CustomPacketPayload {
    public record Puff(int id, int x, int z, int ground, int level, boolean raining, boolean filling) {}

    public static final Type<SkyPayload> TYPE = new Type<>(LivingBiomes.id("sky"));
    public static final StreamCodec<FriendlyByteBuf, SkyPayload> CODEC = CustomPacketPayload.codec(SkyPayload::write, SkyPayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBoolean(active);
        buf.writeVarInt(day);
        buf.writeByte(windX);
        buf.writeByte(windZ);
        buf.writeVarInt(ticks);
        buf.writeCollection(clouds, (b, p) -> {
            b.writeVarInt(p.id);
            b.writeInt(p.x);
            b.writeInt(p.z);
            b.writeShort(p.ground);
            b.writeByte(p.level | (p.raining ? 16 : 0) | (p.filling ? 32 : 0));
        });
    }

    private static SkyPayload read(FriendlyByteBuf buf) {
        return new SkyPayload(buf.readBoolean(), buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readVarInt(),
            buf.readCollection(ArrayList::new, b -> {
                int id = b.readVarInt(), x = b.readInt(), z = b.readInt(), ground = b.readShort(), f = b.readByte();
                return new Puff(id, x, z, ground, f & 15, (f & 16) != 0, (f & 32) != 0);
            }));
    }

    @Override
    public Type<SkyPayload> type() { return TYPE; }
}
