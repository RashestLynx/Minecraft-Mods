package dev.livingseasons.age;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

/** Two sticks rubbed together. One try in three catches, none in the rain. */
public class FireDrill extends Item {
	public static final float CATCHES = 1 / 3F;

	public FireDrill(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult useOn(UseOnContext c) {
		Level level = c.getLevel();
		Player player = c.getPlayer();
		BlockPos at = c.getClickedPos(), fire = at.relative(c.getClickedFace());
		BlockState s = level.getBlockState(at);
		boolean camp = CampfireBlock.canLight(s);
		if (!camp && !BaseFireBlock.canBePlacedAt(level, fire, c.getHorizontalDirection())) return InteractionResult.FAIL;
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		BlockPos spot = camp ? at : fire;
		boolean wet = level.isRainingAt(spot.above()) || level.isRainingAt(spot), caught = !wet && level.getRandom().nextFloat() < CATCHES;
		if (caught) {
			level.setBlockAndUpdate(spot, camp ? s.setValue(CampfireBlock.LIT, true) : BaseFireBlock.getState(level, fire));
			level.gameEvent(player, camp ? GameEvent.BLOCK_CHANGE : GameEvent.BLOCK_PLACE, spot);
		}
		level.playSound(null, spot, caught ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.8F, caught ? 1 : 1.6F);
		server.sendParticles(ParticleTypes.SMOKE, spot.getX() + 0.5, spot.getY() + 0.4, spot.getZ() + 0.5, caught ? 10 : 4, 0.15, 0.1, 0.15, 0.01);
		if (player != null) {
			if (caught && player instanceof ServerPlayer p && Ages.on()) Ages.reach(p, "fire");
			if (!caught) player.displayClientMessage(Component.translatable(wet ? "living_seasons.drill.wet" : "living_seasons.drill.smoke"), true);
			player.getCooldowns().addCooldown(c.getItemInHand(), 15);
			c.getItemInHand().hurtAndBreak(1, player, c.getHand().asEquipmentSlot());
		}
		return InteractionResult.SUCCESS;
	}
}
