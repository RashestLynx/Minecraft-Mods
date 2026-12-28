package dev.livingseasons.worker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;

/** Puts a worker down where it shall work. Picked up again, it remembers how long it is still paid. */
public class WorkerEgg extends Item {
	public final Job job;

	public WorkerEgg(Job job, Properties p) {
		super(p);
		this.job = job;
	}

	static ItemStack of(Job job, int paid) {
		ItemStack egg = new ItemStack(Workers.EGGS.get(job));
		if (paid > 0) CustomData.update(DataComponents.CUSTOM_DATA, egg, tag -> tag.putInt("paid", paid));
		return egg;
	}

	@Override
	public InteractionResult useOn(UseOnContext c) {
		if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
		BlockPos at = c.getClickedPos();
		if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) at = at.relative(c.getClickedFace());
		Worker w = Workers.WORKER.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (w == null) return InteractionResult.FAIL;
		w.hire(job, at, c.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr("paid", 0));
		w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, c.getRotation() + 180, 0);
		Component name = c.getItemInHand().get(DataComponents.CUSTOM_NAME);
		if (name != null) w.setCustomName(name);
		level.addFreshEntity(w);
		w.playAmbientSound();
		c.getItemInHand().shrink(1);
		level.gameEvent(c.getPlayer(), GameEvent.ENTITY_PLACE, at);
		if (c.getPlayer() != null) c.getPlayer().displayClientMessage(Component.translatable("living_seasons.worker.hello." + job.name), false);
		return InteractionResult.SUCCESS_SERVER;
	}
}
