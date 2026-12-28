package dev.livingseasons.item;

import dev.livingseasons.LivingSeasons;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.function.Predicate;

/** Using it switches it on and off. In either hand it lights up what its owner looks at. */
public class Flashlight extends Item {
	/** How far it shines. */
	private static final double REACH = 28;
	private static final int BRIGHT = 14, DIM = 8;

	/** Only there while it is on. */
	public static final DataComponentType<Unit> LIT = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("lit"),
		DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());
	public static final Item FLASHLIGHT = Items.registerItem(ResourceKey.create(Registries.ITEM, LivingSeasons.id("flashlight")), Flashlight::new, new Item.Properties().stacksTo(1));

	public Flashlight(Properties props) {
		super(props);
	}

	public static void init() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(FLASHLIGHT));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack s = player.getItemInHand(hand);
		if (!level.isClientSide()) {
			boolean on = !s.has(LIT);
			if (on) s.set(LIT, Unit.INSTANCE);
			else s.remove(LIT);
			level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.4F, on ? 1.7F : 1.4F);
		}
		return InteractionResult.SUCCESS;
	}

	private static boolean on(LivingEntity e) {
		return e.getMainHandItem().has(LIT) || e.getOffhandItem().has(LIT);
	}

	/** Where its light falls: a little around its owner, the rest where they look and halfway there. */
	public static void shine(LivingEntity e, Predicate<BlockPos> free, Map<BlockPos, Integer> lights) {
		if (!on(e)) return;
		Vec3 eye = e.getEyePosition(), look = e.getViewVector(1);
		var hit = e.level().clip(new ClipContext(eye, eye.add(look.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
		double far = hit.getType() == HitResult.Type.MISS ? REACH : hit.getLocation().distanceTo(eye);
		lights.merge(BlockPos.containing(eye), DIM, Math::max);
		if (far > 12) lights.merge(BlockPos.containing(eye.add(look.scale(far / 2))), DIM, Math::max);
		// Grass, water or snow in front of the wall: the last air before it.
		for (double d = far - 0.2; d > Math.max(0, far - 4); d -= 0.5) {
			BlockPos at = BlockPos.containing(eye.add(look.scale(d)));
			if (!free.test(at)) continue;
			lights.merge(at, BRIGHT, Math::max);
			return;
		}
	}
}
