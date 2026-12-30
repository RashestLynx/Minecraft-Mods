package dev.livingseasons.block;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Wire between steel posts. It works like any other fence, and what is behind it can be seen. */
public final class ChainLinkFence {
	public static final Block BLOCK = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id("chain_link_fence")), FenceBlock::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.CHAIN).noOcclusion());

	private ChainLinkFence() {
	}

	public static void init() {
		Items.registerBlock(BLOCK);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.BUILDING_BLOCKS).register(e -> e.addAfter(Items.IRON_BARS, BLOCK));
	}
}
