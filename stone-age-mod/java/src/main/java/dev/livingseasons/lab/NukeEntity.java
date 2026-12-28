package dev.livingseasons.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The clock inside a bomb. */
public class NukeEntity extends BlockEntity {
	private static final int[] TIMERS = {30, 60, 120};
	/** Which timer is set, and the ticks left, or -1 while it is not running. */
	private int timer, left = -1;

	public NukeEntity(BlockPos pos, BlockState s) {
		super(Chemistry.BOMB, pos, s);
	}

	public int left() {
		return left;
	}

	public int seconds() {
		return TIMERS[timer];
	}

	public void used(Player p, boolean sneaking) {
		boolean runs = left >= 0;
		if (sneaking) {
			left = runs ? -1 : TIMERS[timer] * 20;
			level.setBlock(worldPosition, getBlockState().setValue(NukeBlock.LIT, !runs), Block.UPDATE_ALL);
			say(p, runs ? Component.translatable("living_seasons.nuke.off") : Component.translatable("living_seasons.nuke.start", TIMERS[timer]));
		} else if (runs) say(p, Component.translatable("living_seasons.nuke.start", left / 20));
		else {
			timer = (timer + 1) % TIMERS.length;
			say(p, Component.translatable("living_seasons.nuke.timer", TIMERS[timer]));
		}
		level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6F, runs ? 0.8F : 1.3F);
		setChanged();
	}

	private static void say(Player p, Component what) {
		p.displayClientMessage(what, true);
	}

	public static void tick(Level world, BlockPos pos, BlockState s, NukeEntity e) {
		if (e.left < 0 || !(world instanceof ServerLevel level)) return;
		e.left--;
		e.setChanged();
		if (e.left <= 0) {
			boolean big = ((NukeBlock) s.getBlock()).hydrogen;
			level.removeBlock(pos, false);
			Nukes.detonate(level, pos, big ? Nukes.HYDROGEN : Nukes.NUKE);
			return;
		}
		// The beeps come closer and closer together.
		if (e.left % (e.left > 200 ? 20 : e.left > 60 ? 10 : 4) == 0) level.playSound(null, pos, SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.BLOCKS, 3, e.left > 200 ? 1.2F : 1.7F);
		if (e.left % 20 == 0) for (var p : level.players())
			if (p.distanceToSqr(pos.getCenter()) < 128 * 128) say(p, Component.translatable("living_seasons.nuke.left", s.getBlock().getName(), e.left / 20));
	}

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.putInt("timer", timer);
		out.putInt("left", left);
	}

	@Override
	protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		timer = Math.clamp(in.getIntOr("timer", 0), 0, TIMERS.length - 1);
		left = in.getIntOr("left", -1);
	}
}
