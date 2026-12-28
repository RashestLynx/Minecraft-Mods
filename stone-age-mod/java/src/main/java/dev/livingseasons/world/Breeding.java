package dev.livingseasons.world;

import dev.livingdeer.LivingDeer;
import dev.livingseasons.SeasonConfig;
import dev.livingseasons.core.SeasonClock;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Every animal has its own time of year for young. Outside it the food stays in your hand.
 * Pets, horses and reindeer still take what they are given: food tames and heals them as well.
 */
public class Breeding {
	/** First and last month of each stretch, 0 is March. */
	private static final int[] SPRING = {0, 2}, WARM = {0, 6}, NOT_WINTER = {0, 8}, CATTLE = {0, 4}, PIGS = {0, 2, 6, 8}, DEER = {2, 4};

	public static void init() {
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() || player.isSpectator() || !(entity instanceof Animal a) || !breeds(a, player.getItemInHand(hand))) return InteractionResult.PASS;
			if (Winter.harsh() != 0 && Winter.cold(level, a.blockPosition())) {
				player.displayClientMessage(Component.translatable("living_seasons.winter.breed"), true);
				return InteractionResult.FAIL;
			}
			if (inSeason(level, a)) return InteractionResult.PASS;
			player.displayClientMessage(Component.translatable("living_seasons.breeding.not_now", a.getType().getDescription(), when(a.getType())), true);
			return InteractionResult.FAIL;
		});
	}

	/** Whether this one is kept for its young. Pets, horses and reindeer are not. */
	public static boolean farmed(Animal a) {
		return !(a instanceof TamableAnimal) && !(a instanceof AbstractHorse) && !(a instanceof dev.livingdeer.Reindeer);
	}

	/** Whether it is the time for it here and now. */
	public static boolean now(Level level, Animal a) {
		return !(Winter.harsh() != 0 && Winter.cold(level, a.blockPosition())) && inSeason(level, a);
	}

	private static boolean breeds(Animal a, ItemStack food) {
		return !(a instanceof TamableAnimal) && !(a instanceof AbstractHorse) && a.isFood(food) && a.getAge() == 0 && a.canFallInLove();
	}

	/** Deserts, badlands, savannas and jungles have no seasons, so there it is always the time for it. */
	private static boolean inSeason(Level level, Animal a) {
		if (!SeasonConfig.INSTANCE.breedingSeasons || level.dimension() != Level.OVERWORLD || !Seasonal.is(level.getBiome(a.blockPosition()).value())) return true;
		return inSeason(a.getType(), SeasonClock.current.month());
	}

	public static boolean inSeason(EntityType<?> type, int month) {
		int[] m = months(type);
		for (int i = 0; i < m.length; i += 2) if (month >= m[i] && month <= m[i + 1]) return true;
		return false;
	}

	/** "March to May, September to November". */
	public static String when(EntityType<?> type) {
		int[] m = months(type);
		StringBuilder s = new StringBuilder();
		for (int i = 0; i < m.length; i += 2) s.append(i > 0 ? ", " : "").append(SeasonClock.MONTHS[m[i]]).append(" to ").append(SeasonClock.MONTHS[m[i + 1]]);
		return s.toString();
	}

	private static int[] months(EntityType<?> type) {
		if (type == EntityType.SHEEP || type == EntityType.GOAT) return SPRING;
		if (type == EntityType.COW || type == EntityType.MOOSHROOM) return CATTLE;
		if (type == EntityType.PIG) return PIGS;
		if (type == EntityType.CHICKEN || type == EntityType.RABBIT) return WARM;
		if (type == LivingDeer.DEER) return DEER;
		return NOT_WINTER;
	}
}
