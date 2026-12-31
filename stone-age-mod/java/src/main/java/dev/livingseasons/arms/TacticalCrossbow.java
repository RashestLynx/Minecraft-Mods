package dev.livingseasons.arms;

import dev.livingseasons.gun.Guns;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.Consumer;

/** A crossbow with wheels: ready in half the time, and its arrows fly faster and straighter. The Gunsmith Table puts a sight on it. */
public class TacticalCrossbow extends CrossbowItem {
	public static final List<String> FITS = List.of("red_dot_sight", "scope", "long_range_scope");
	public static final float FASTER = 0.5F, HARDER = 1.45F;

	public TacticalCrossbow(Properties props) {
		super(props);
	}

	@Override
	public void performShooting(Level level, LivingEntity who, InteractionHand hand, ItemStack s, float power, float stray, LivingEntity target) {
		super.performShooting(level, who, hand, s, power * HARDER, stray * 0.25F, target);
	}

	@Override
	public int getDefaultProjectileRange() {
		return 16;
	}

	@Override
	public void appendHoverText(ItemStack s, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		super.appendHoverText(s, context, display, lines, flag);
		String on = Guns.on(s, "sight");
		if (!on.isEmpty()) lines.accept(Component.literal("+ ").append(Component.translatable("item.living_seasons." + on)).withStyle(ChatFormatting.GREEN));
	}
}
