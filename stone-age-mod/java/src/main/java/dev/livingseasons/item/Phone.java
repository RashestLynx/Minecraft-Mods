package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import java.util.function.Consumer;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Shows the season, the temperature, the wind and the time on its screen. Using it switches between °F and °C. */
public class Phone extends Item {
	/** Only there while it shows °C. */
	public static final DataComponentType<Unit> CELSIUS = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("celsius"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());
	/** On phones from before 1.24.1, which started on °C. It does nothing any more, but without it the game could not read those phones. */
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
			s.remove(FAHRENHEIT);
			if (s.has(CELSIUS)) s.remove(CELSIUS);
			else s.set(CELSIUS, Unit.INSTANCE);
			level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.3F, 1.8F);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack s, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable("living_seasons.phone.switch").withStyle(ChatFormatting.GRAY));
	}
}
