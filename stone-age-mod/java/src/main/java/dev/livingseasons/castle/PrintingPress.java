package dev.livingseasons.castle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/** Prints as many copies of a written book as there are books and ink. Copies of copies too, which nobody can do by hand. */
public class PrintingPress extends Facing {
	private static final Map<Direction, VoxelShape> SHAPE = turned(Shapes.or(Block.box(0, 0, 1, 16, 10, 15), Block.box(0, 10, 5.5, 16, 16, 10.5)));

	PrintingPress(Properties p) {
		super(p, PrintingPress::new);
	}

	@Override
	protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
		return SHAPE.get(s.getValue(FACING));
	}

	private static ItemStack find(Player p, Item what) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(what)) return p.getInventory().getItem(i);
		return ItemStack.EMPTY;
	}

	@Override
	protected InteractionResult useItemOn(ItemStack held, BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
		if (!held.is(Items.WRITTEN_BOOK)) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		ItemStack book = find(p, Items.BOOK), ink = find(p, Items.INK_SAC);
		if (!p.hasInfiniteMaterials() && (book.isEmpty() || ink.isEmpty())) p.displayClientMessage(Component.translatable("living_seasons.castle.press_needs"), true);
		else {
			book.consume(1, p);
			ink.consume(1, p);
			ItemStack copy = held.copyWithCount(1);
			if (!p.getInventory().add(copy)) p.drop(copy, false);
			level.playSound(null, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.BLOCKS, 1, 0.8F);
			level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 0.7F);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
		if (!level.isClientSide()) p.displayClientMessage(Component.translatable("living_seasons.castle.press_hold"), true);
		return InteractionResult.SUCCESS;
	}
}
