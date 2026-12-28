package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Shows the season, the temperature, the wind and the time on its screen. Using it switches between °C and °F. */
public class Phone extends Item {
	/** Only there while it shows °F. */
	public static final DataComponentType<Unit> FAHRENHEIT = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("fahrenheit"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());
	public static final Item PHONE = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("phone")), Phone::new, new Item.Properties().stacksTo(1));

	public Phone(Properties props) {
		super(props);
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(PHONE));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack s = player.getItemInHand(hand);
		if (!level.isClientSide()) {
			if (s.has(FAHRENHEIT)) s.remove(FAHRENHEIT);
			else s.set(FAHRENHEIT, Unit.INSTANCE);
			level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.3F, 1.8F);
		}
		return InteractionResult.SUCCESS;
	}
}
