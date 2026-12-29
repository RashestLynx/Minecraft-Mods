package dev.flintfall;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/** Seeds and berries: they place a block, but go by their own name. */
public class ItemNameBlockItem extends BlockItem {
    public ItemNameBlockItem(Block b, Properties p) { super(b, p); }
}
