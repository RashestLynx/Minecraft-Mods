package dev.livingseasons.trap;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.List;
import java.util.function.Function;

/** Traps for animals, from a loop of cord for rabbits up to iron jaws for bears. */
public final class AnimalTraps {
	public static final BaitedTrap RABBIT_SNARE = (BaitedTrap) block("rabbit_snare", BaitedTrap.RabbitSnare::new, props(MapColor.WOOD, 0.3F, SoundType.WOOL).noCollision().randomTicks());
	public static final BaitedTrap DEADFALL = (BaitedTrap) block("deadfall", BaitedTrap.Deadfall::new, props(MapColor.STONE, 1.5F, SoundType.STONE).noCollision().randomTicks());
	public static final Block PIT_COVER = block("pit_cover", PitCover::new, props(MapColor.PLANT, 0.3F, SoundType.GRASS));
	public static final BaitedTrap BEAR_TRAP = (BaitedTrap) block("bear_trap", BaitedTrap.BearTrap::new, props(MapColor.METAL, 1.5F, SoundType.METAL).noCollision().randomTicks());
	public static final List<Block> ALL = List.of(RABBIT_SNARE, DEADFALL, PIT_COVER, BEAR_TRAP);

	private AnimalTraps() {
	}

	private static BlockBehaviour.Properties props(MapColor color, float hard, SoundType sound) {
		return BlockBehaviour.Properties.of().mapColor(color).strength(hard).sound(sound).noOcclusion().pushReaction(PushReaction.DESTROY);
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> make, BlockBehaviour.Properties props) {
		Block b = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name)), make, props);
		Items.registerBlock(b);
		return b;
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> ALL.forEach(e::accept));
	}
}
