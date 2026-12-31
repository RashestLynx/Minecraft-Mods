package dev.livingseasons.arms;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.livingseasons.world.SeasonEngine;
import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Lies there until the one who put it down presses the button. */
public class RemoteBomb extends Block {
	private static final VoxelShape SHAPE = Block.box(2, 0, 4, 14, 7, 12);
	public static final float POWER = 5;

	/** Where one is, and whose. */
	public record Placed(BlockPos at, UUID by) {
		static final Codec<Placed> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("at").forGetter(Placed::at), UUIDUtil.CODEC.fieldOf("by").forGetter(Placed::by)).apply(i, Placed::new));
	}

	private static final AttachmentType<List<Placed>> ALL = AttachmentRegistry.createPersistent(LivingSeasons.id("remote_bombs"), Placed.CODEC.listOf());

	public RemoteBomb(Properties props) {
		super(props);
	}

	static void init() {
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return simpleCodec(RemoteBomb::new);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE;
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity who, ItemStack item) {
		super.setPlacedBy(level, pos, s, who, item);
		if (!(level instanceof ServerLevel server) || who == null) return;
		List<Placed> all = new ArrayList<>(server.getAttachedOrElse(ALL, List.of()));
		all.removeIf(p -> p.at.equals(pos));
		all.add(new Placed(pos.immutable(), who.getUUID()));
		server.setAttached(ALL, List.copyOf(all));
		if (who instanceof Player p) p.displayClientMessage(Component.translatable("living_seasons.remote.placed"), true);
	}

	/** Sets off all that somebody has here, one after the other. Those in land that is asleep wait. */
	public static int press(ServerLevel level, Player who) {
		List<Placed> keep = new ArrayList<>();
		int n = 0;
		for (Placed p : level.getAttachedOrElse(ALL, List.of())) {
			if (!p.by.equals(who.getUUID()) || !level.isLoaded(p.at)) {
				keep.add(p);
				continue;
			}
			if (!level.getBlockState(p.at).is(Arms.REMOTE_BOMB)) continue;
			SeasonEngine.later(1 + 3 * n++, () -> {
				if (!level.getBlockState(p.at).is(Arms.REMOTE_BOMB)) return;
				level.removeBlock(p.at, false);
				level.explode(who.isRemoved() ? null : who, p.at.getX() + 0.5, p.at.getY() + 0.3, p.at.getZ() + 0.5, POWER, Level.ExplosionInteraction.TNT);
			});
		}
		level.setAttached(ALL, List.copyOf(keep));
		return n;
	}

	public static class Detonator extends Item {
		public Detonator(Properties props) {
			super(props);
		}

		@Override
		public InteractionResult use(Level level, Player p, InteractionHand hand) {
			if (level instanceof ServerLevel server) {
				level.playSound(null, p.blockPosition(), SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.PLAYERS, 0.8F, 1.4F);
				if (press(server, p) == 0) p.displayClientMessage(Component.translatable("living_seasons.remote.none"), true);
			}
			p.getCooldowns().addCooldown(p.getItemInHand(hand), 10);
			return InteractionResult.SUCCESS;
		}
	}
}
