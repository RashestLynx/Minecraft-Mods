package dev.livingseasons.lab;

import com.mojang.serialization.MapCodec;
import dev.livingfurniture.block.StoveBlock;
import dev.livingfurniture.block.StoveEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Things go in, and it works once it is closed. What it can make is in Chemistry. */
public class MachineBlock extends StoveBlock {
	public final Kind kind;

	public MachineBlock(Properties props, Kind kind) {
		super(props, kind.shape);
		this.kind = kind;
	}

	@Override
	protected MapCodec<? extends BaseEntityBlock> codec() {
		return simpleCodec(p -> new MachineBlock(p, kind));
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
		return new MachineEntity(pos, s);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Chemistry.MACHINE, StoveEntity::tick);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity by, ItemStack stack) {
		super.setPlacedBy(level, pos, s, by, stack);
		if (kind == Kind.GAS_WELL && pos.getY() >= 0 && !level.isClientSide() && by instanceof Player p) p.displayClientMessage(Component.translatable("living_seasons.gas_well.high"), true);
	}

	@Override
	public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource random) {
		if (!s.getValue(LIT)) return;
		double x = pos.getX() + 0.2 + random.nextDouble() * 0.6, y = pos.getY() + 1.1, z = pos.getZ() + 0.2 + random.nextDouble() * 0.6;
		switch (kind) {
			case CHEMISTRY_LAB -> {
				level.addParticle(ParticleTypes.BUBBLE_POP, x, y, z, 0, 0.05, 0);
				if (random.nextInt(6) == 0) level.playLocalSound(x, y, z, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.4F, 1.3F, false);
			}
			case NUCLEAR_REACTOR -> {
				level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y + 0.6, z, 0, 0.04, 0);
				if (random.nextInt(8) == 0) level.playLocalSound(x, y, z, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.7F, 0.6F, false);
			}
			case GAS_WELL -> {
				if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.CLOUD, x, y, z, 0, 0.05, 0);
				if (random.nextInt(10) == 0) level.playLocalSound(x, y, z, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.2F, 0.6F, false);
			}
			default -> {
				if (random.nextInt(2) == 0) level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, (random.nextDouble() - 0.5) * 0.4, random.nextDouble() * 0.3, (random.nextDouble() - 0.5) * 0.4);
				if (random.nextInt(10) == 0) level.playLocalSound(x, y, z, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.5F, kind == Kind.PARTICLE_ACCELERATOR ? 1.8F : 1.4F, false);
			}
		}
	}
}
