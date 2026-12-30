package dev.livingseasons.net;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.core.SeasonClock;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** sky: everything that is either there or not, one bit each. */
public record SeasonPayload(double year, double perTick, float windX, float windZ, float fog, long food, float rime, int sky, float rain, float cover, float chill, float dust) implements CustomPacketPayload {
	private static final int BLIZZARD = 1, SEVERE = 2, FLURRY = 4, HAIL = 8, HEAT = 16, SAND = 32;
	public static final Type<SeasonPayload> TYPE = new Type<>(LivingSeasons.id("clock"));
	public static final StreamCodec<ByteBuf, SeasonPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.DOUBLE, SeasonPayload::year,
		ByteBufCodecs.DOUBLE, SeasonPayload::perTick,
		ByteBufCodecs.FLOAT, SeasonPayload::windX,
		ByteBufCodecs.FLOAT, SeasonPayload::windZ,
		ByteBufCodecs.FLOAT, SeasonPayload::fog,
		ByteBufCodecs.VAR_LONG, SeasonPayload::food,
		ByteBufCodecs.FLOAT, SeasonPayload::rime,
		ByteBufCodecs.VAR_INT, SeasonPayload::sky,
		ByteBufCodecs.FLOAT, SeasonPayload::rain,
		ByteBufCodecs.FLOAT, SeasonPayload::cover,
		ByteBufCodecs.FLOAT, SeasonPayload::chill,
		ByteBufCodecs.FLOAT, SeasonPayload::dust,
		SeasonPayload::new);

	public static SeasonPayload of(SeasonClock c) {
		int sky = (c.blizzard() ? BLIZZARD : 0) | (c.severe() ? SEVERE : 0) | (c.flurry() ? FLURRY : 0) | (c.hail() ? HAIL : 0) | (c.heatWave() ? HEAT : 0) | (c.sandstorm() ? SAND : 0);
		return new SeasonPayload(c.year(), c.yearPerTick(), c.windX(), c.windZ(), c.fog(), dev.livingseasons.world.Spoilage.now, c.rime(), sky, c.rain(), c.cover(), c.chill(), c.dust());
	}

	private boolean has(int bit) {
		return (sky & bit) != 0;
	}

	public SeasonClock clock() {
		return new SeasonClock(year, perTick, windX, windZ, has(BLIZZARD), has(SEVERE), fog, has(FLURRY), rime, has(HAIL), has(HEAT), has(SAND), rain, cover, chill, dust);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
