package dev.livingseasons.camp;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Puts up a whole hut, its door towards whoever builds it. */
public class HutItem extends Item {
	private final HutPost post;

	public HutItem(HutPost post, Properties props) {
		super(props);
		this.post = post;
	}

	@Override
	public InteractionResult useOn(UseOnContext c) {
		if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
		BlockPos at = c.getClickedPos();
		if (!level.getBlockState(at).canBeReplaced()) at = at.above();
		Direction to = c.getHorizontalDirection();
		BlockPos mid = at.relative(to, Camp.RADIUS + 1);
		if (c.getPlayer() != null && !level.mayInteract(c.getPlayer(), mid) || !Camp.fits(level, mid)) {
			if (c.getPlayer() != null) c.getPlayer().displayClientMessage(Component.translatable("living_seasons.camp.no_room"), true);
			return InteractionResult.FAIL;
		}
		Camp.hut(level, mid, to.getOpposite(), post);
		c.getItemInHand().consume(1, c.getPlayer());
		return InteractionResult.SUCCESS_SERVER;
	}
}
