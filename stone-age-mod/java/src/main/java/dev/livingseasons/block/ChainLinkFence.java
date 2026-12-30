package dev.livingseasons.block;

import dev.livingseasons.LivingSeasons;
import dev.livingseasons.feral.TrapBlock;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.MapColor;

/** Wire between steel posts. It works like any other fence, and what is behind it can be seen. With a gate, and with barbed wire to go in front of it or on top. */
public final class ChainLinkFence {
	public static final Block BLOCK = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id("chain_link_fence")), FenceBlock::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.CHAIN).noOcclusion());

	private static final WoodType STEEL = new WoodType("living_seasons:steel", BlockSetType.IRON, SoundType.CHAIN, SoundType.CHAIN, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundEvents.IRON_TRAPDOOR_OPEN);
	public static final Block GATE = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id("chain_link_fence_gate")), p -> new FenceGateBlock(STEEL, p),
		BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).noOcclusion());
	public static final Block WIRE = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id("barbed_wire")), TrapBlock.Wire::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1, 6).sound(SoundType.CHAIN).noOcclusion());

	private ChainLinkFence() {
	}

	public static void init() {
		for (Block b : new Block[]{BLOCK, GATE, WIRE}) Items.registerBlock(b);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.BUILDING_BLOCKS).register(e -> e.addAfter(Items.IRON_BARS, BLOCK, GATE, WIRE));
	}
}
