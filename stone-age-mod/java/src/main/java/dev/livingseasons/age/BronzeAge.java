package dev.livingseasons.age;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** Tools of bronze, and what a farm needs: a sickle, a quern and a pot to keep food in. The pot itself is one of the cold boxes, see ModBlocks. */
public class BronzeAge {
	/** Between stone and iron. */
	private static final ToolMaterial BRONZE = new ToolMaterial(BlockTags.INCORRECT_FOR_STONE_TOOL, 230, 5.5F, 1.5F, 14, TagKey.create(Registries.ITEM, LivingSeasons.id("repairs/bronze")));

	public static final Item PICKAXE = StoneAge.item("bronze_pickaxe", Item::new, new Item.Properties().pickaxe(BRONZE, 1, -2.8F));
	public static final Item AXE = StoneAge.item("bronze_axe", p -> new AxeItem(BRONZE, 6.5F, -3.1F, p), new Item.Properties());
	public static final Item SHOVEL = StoneAge.item("bronze_shovel", p -> new ShovelItem(BRONZE, 1.5F, -3, p), new Item.Properties());
	public static final Item HOE = StoneAge.item("bronze_hoe", p -> new HoeItem(BRONZE, -1.5F, -1.5F, p), new Item.Properties());
	public static final Item SWORD = StoneAge.item("bronze_sword", Item::new, new Item.Properties().sword(BRONZE, 3, -2.4F));
	public static final Item SICKLE = StoneAge.item("bronze_sickle", Item::new, new Item.Properties().sword(BRONZE, 1, -2));
	public static final Item FLOUR = StoneAge.item("flour", Item::new, new Item.Properties());
	public static final Item RAW_POT = StoneAge.item("raw_storage_pot", Item::new, new Item.Properties());

	public static final Block QUERN = Blocks.register(ResourceKey.create(Registries.BLOCK, LivingSeasons.id("quern")), QuernBlock::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2, 6).sound(SoundType.STONE).noOcclusion());

	private static boolean ripe(BlockState s) {
		return s.getBlock() instanceof CropBlock c ? c.isMaxAge(s) : s.is(Blocks.NETHER_WART) && s.getValue(NetherWartBlock.AGE) == 3;
	}

	public static void init() {
		Items.registerBlock(QUERN);
		// One ripe plant cut with a sickle, and all the ripe ones around it fall, too.
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, s, be) -> {
			ItemStack held = player.getMainHandItem();
			if (level.isClientSide() || !held.is(SICKLE) || !ripe(s)) return;
			int cut = 1;
			for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1)))
				if (ripe(level.getBlockState(p)) && level.destroyBlock(p, !player.isCreative(), player)) cut++;
			held.hurtAndBreak(cut, player, EquipmentSlot.MAINHAND);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> {
			for (Item i : new Item[]{SHOVEL, PICKAXE, AXE, HOE, SICKLE}) e.accept(i);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(e -> e.accept(SWORD));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(e -> {
			e.accept(FLOUR);
			e.accept(RAW_POT);
		});
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> e.accept(QUERN));
	}
}
