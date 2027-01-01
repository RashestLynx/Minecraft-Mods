package dev.livingseasons.invent;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Where a machine stands, kept with the world, so that machines find each other over any distance.
 *
 * @param until until when a generator or a steam engine runs, or a record plays, in game time
 * @param item  what a steam engine melts, or the record that lies on a record player
 * @param count how much of it, or which station a radio plays
 */
public record Spot(BlockPos pos, String kind, Optional<UUID> owner, long until, String item, int count) {
	private static final Codec<Spot> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("pos").forGetter(Spot::pos), Codec.STRING.fieldOf("kind").forGetter(Spot::kind), UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(Spot::owner),
		Codec.LONG.optionalFieldOf("until", 0L).forGetter(Spot::until), Codec.STRING.optionalFieldOf("item", "").forGetter(Spot::item), Codec.INT.optionalFieldOf("count", 0).forGetter(Spot::count)).apply(i, Spot::new));
	private static final AttachmentType<List<Spot>> ALL = AttachmentRegistry.createPersistent(LivingSeasons.id("inventions"), CODEC.listOf());

	static void init() {
	}

	static Spot fresh(BlockPos pos, String kind) {
		return new Spot(pos.immutable(), kind, Optional.empty(), 0, "", 0);
	}

	Spot of(UUID who) {
		return new Spot(pos, kind, Optional.of(who), until, item, count);
	}

	Spot running(long till) {
		return new Spot(pos, kind, owner, till, item, count);
	}

	Spot with(String what, int many) {
		return new Spot(pos, kind, owner, until, what, many);
	}

	public static List<Spot> all(ServerLevel level, String kind) {
		return level.getAttachedOrElse(ALL, List.of()).stream().filter(s -> s.kind.equals(kind)).toList();
	}

	public static @Nullable Spot at(ServerLevel level, BlockPos pos) {
		for (Spot s : level.getAttachedOrElse(ALL, List.of())) if (s.pos.equals(pos)) return s;
		return null;
	}

	/** In place of what was known about that place. */
	static void put(ServerLevel level, Spot spot) {
		List<Spot> all = new ArrayList<>(level.getAttachedOrElse(ALL, List.of()));
		all.removeIf(s -> s.pos.equals(spot.pos));
		all.add(spot);
		level.setAttached(ALL, List.copyOf(all));
	}

	static @Nullable Spot remove(ServerLevel level, BlockPos pos) {
		Spot was = at(level, pos);
		if (was != null) level.setAttached(ALL, level.getAttachedOrElse(ALL, List.of()).stream().filter(s -> !s.pos.equals(pos)).toList());
		return was;
	}
}
