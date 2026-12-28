package dev.livingseasons.metal;

import com.mojang.serialization.MapCodec;
import dev.livingfurniture.block.StoveBlock;
import dev.livingfurniture.block.StoveEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;

/** Hot enough for every metal there is. What goes in together comes out as a mix, see Metals. */
public class ArcFurnaceBlock extends StoveBlock {
	public ArcFurnaceBlock(Properties props) {
		super(props, Shapes.or(Block.box(0, 0, 1, 16, 15, 16), Block.box(2, 15, 7, 14, 22, 11)));
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return simpleCodec(ArcFurnaceBlock::new);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
		return new ArcFurnaceEntity(pos, s);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Metals.ARC_FURNACES, StoveEntity::tick);
	}

	@Override
	public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource random) {
		if (!s.getValue(LIT)) return;
		double x = pos.getX() + 0.25 + random.nextInt(3) * 0.25, y = pos.getY() + 1, z = pos.getZ() + 0.56;
		if (random.nextInt(6) == 0) level.playLocalSound(x, y, z, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 0.8F, 1.3F, false);
		level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, (random.nextDouble() - 0.5) * 0.6, random.nextDouble() * 0.5, (random.nextDouble() - 0.5) * 0.6);
		if (random.nextInt(2) == 0) level.addParticle(ParticleTypes.SMOKE, x, y + 0.4, z, 0, 0.03, 0);
	}
}
