package dev.livingseasons.world;

import dev.livingseasons.core.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Hail hurts whoever is out in it without a helmet, and beats down crops. A roof keeps it off, and so does glass. */
public class Hail {
	/** It never takes the last two hearts. */
	private static final float SPARES = 4;

	/** Is this out in the open, where it rains? */
	public static boolean falls(ServerLevel level, BlockPos at) {
		return SeasonClock.current.hail() && level.isRaining() && level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) <= at.getY()
			&& level.getBiome(at).value().getPrecipitationAt(at, level.getSeaLevel()) == Biome.Precipitation.RAIN;
	}

	static void tick(ServerLevel level) {
		if (!SeasonClock.current.hail()) return;
		for (ServerPlayer p : level.players()) if (p.tickCount % 40 == 0) pelt(level, p);
	}

	public static void pelt(ServerLevel level, ServerPlayer p) {
		if (p.isCreative() || p.isSpectator() || !falls(level, BlockPos.containing(p.getEyePosition()))) return;
		var helmet = p.getItemBySlot(EquipmentSlot.HEAD);
		if (!helmet.isEmpty()) {
			if (level.random.nextInt(3) == 0) helmet.hurtAndBreak(1, p, EquipmentSlot.HEAD);
		} else if (p.getHealth() > SPARES) p.hurtServer(level, level.damageSources().generic(), 1);
	}

	/** One column of every chunk now and then: by the end most crops in the open have lost a stage. */
	static void chunk(ServerLevel level, LevelChunk chunk) {
		if (!SeasonClock.current.hail() || level.random.nextInt(8) != 0) return;
		int x = chunk.getPos().getMinBlockX() + level.random.nextInt(16), z = chunk.getPos().getMinBlockZ() + level.random.nextInt(16);
		beat(level, new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1, z));
	}

	public static void beat(ServerLevel level, BlockPos p) {
		BlockState s = level.getBlockState(p);
		if (s.getBlock() instanceof CropBlock crop && crop.getAge(s) > 0 && falls(level, p)) level.setBlock(p, crop.getStateForAge(crop.getAge(s) - 1), Block.UPDATE_CLIENTS);
	}
}
